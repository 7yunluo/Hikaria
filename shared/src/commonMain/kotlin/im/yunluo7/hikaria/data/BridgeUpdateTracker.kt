// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import im.yunluo7.hikaria.model.BridgeServerUpdateApplyResult
import im.yunluo7.hikaria.model.BridgeServerUpdateInfo
import im.yunluo7.hikaria.model.BridgeServerUpdateUiState
import im.yunluo7.hikaria.model.BridgeUpdateJobState
import im.yunluo7.hikaria.model.BridgeUpdatePhase
import java.util.Locale

/**
 * Reconnect-resilient state tracker for Bifröst server self-update lifecycle.
 *
 * Key safety invariants:
 * - When Socket.IO disconnects while an update/restart is in flight, the last known
 *   [BridgeServerUpdateInfo] is preserved and [BridgeServerUpdateUiState.isAwaitingReconnectAfterRestart]
 *   becomes `true` so UI feedback stays visible across server restarts.
 * - [shouldPauseEndpointOptimization] remains `true` throughout the update/restart window
 *   (until reconnect or timeout) so multi-endpoint failover does not thrash connections.
 * - Upon reconnect, [onReconnected] reconciles against the server's persisted status to
 *   reliably surface `succeeded`, `rolled_back`, or `failed` outcomes.
 */
class BridgeUpdateTracker(
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    var state: BridgeServerUpdateUiState by mutableStateOf(BridgeServerUpdateUiState())
        private set

    val hasAvailableUpdate: Boolean
        get() = state.hasAvailableUpdate

    val isUpdateInFlight: Boolean
        get() = state.isUpdateInFlight

    val shouldPauseEndpointOptimization: Boolean
        get() = state.shouldPauseEndpointOptimization

    fun onCapabilityChanged(supported: Boolean): BridgeServerUpdateUiState {
        val current = state
        val next = if (supported) {
            current.copy(supported = true)
        } else if (current.isAwaitingReconnectAfterRestart || current.isTriggeringApply) {
            current.copy(
                supported = false,
                isLoadingInfo = false,
                isChecking = false,
                isSavingConfig = false,
                isTriggeringApply = false,
                isAwaitingReconnectAfterRestart = false,
                disconnectDuringUpdateSinceMs = 0L,
                reconnectTimedOut = false,
                lastActionNotice = "服务端已重新连接（当前运行版本不支持远程更新）",
            )
        } else {
            BridgeServerUpdateUiState(supported = false)
        }
        state = next
        return next
    }

    fun onLoadInfoStarted(): BridgeServerUpdateUiState {
        val next = state.copy(
            isLoadingInfo = true,
            transientError = "",
        )
        state = next
        return next
    }

    fun onInfoLoaded(info: BridgeServerUpdateInfo): BridgeServerUpdateUiState {
        if (state.isAwaitingReconnectAfterRestart) {
            return onReconnected(supported = true, freshInfo = info)
        }
        val current = state
        val next = current.copy(
            supported = true,
            info = info,
            isLoadingInfo = false,
            isChecking = info.check.checking,
            isTriggeringApply = if (info.job.isInProgress || info.job.isTerminal) false else current.isTriggeringApply,
            transientError = "",
            lastActionNotice = buildTransitionNotice(
                previous = current,
                freshInfo = info,
                wasAwaitingRestart = false,
            ) ?: current.lastActionNotice,
        )
        state = next
        return next
    }

    fun onLoadInfoFailed(error: String): BridgeServerUpdateUiState {
        val next = state.copy(
            isLoadingInfo = false,
            transientError = error.trim(),
        )
        state = next
        return next
    }

    fun onCheckStarted(): BridgeServerUpdateUiState {
        val next = state.copy(
            isChecking = true,
            transientError = "",
        )
        state = next
        return next
    }

    fun onCheckCompleted(info: BridgeServerUpdateInfo): BridgeServerUpdateUiState {
        val next = state.copy(
            supported = true,
            info = info,
            isLoadingInfo = false,
            isChecking = info.check.checking,
            transientError = "",
        )
        state = next
        return next
    }

    fun onCheckFailed(error: String): BridgeServerUpdateUiState {
        val next = state.copy(
            isChecking = false,
            transientError = error.trim(),
        )
        state = next
        return next
    }

    fun onConfigSaveStarted(): BridgeServerUpdateUiState {
        val next = state.copy(
            isSavingConfig = true,
            transientError = "",
        )
        state = next
        return next
    }

    fun onConfigSaveCompleted(info: BridgeServerUpdateInfo): BridgeServerUpdateUiState {
        val next = state.copy(
            supported = true,
            info = info,
            isSavingConfig = false,
            transientError = "",
            lastActionNotice = "已保存 Bifröst 更新设置",
        )
        state = next
        return next
    }

    fun onConfigSaveFailed(error: String): BridgeServerUpdateUiState {
        val next = state.copy(
            isSavingConfig = false,
            transientError = error.trim(),
        )
        state = next
        return next
    }

    fun onApplyStarted(): BridgeServerUpdateUiState {
        val next = state.copy(
            isTriggeringApply = true,
            transientError = "",
            lastActionNotice = "",
            reconnectTimedOut = false,
        )
        state = next
        return next
    }

    fun onApplyAccepted(result: BridgeServerUpdateApplyResult): BridgeServerUpdateUiState {
        val current = state
        val resolvedInfo = result.info ?: current.info?.let { existing ->
            if (result.updateId.isNotBlank() && !existing.job.isInProgress) {
                existing.copy(
                    job = BridgeUpdateJobState(
                        updateId = result.updateId,
                        active = true,
                        phase = BridgeUpdatePhase.PREFLIGHT,
                        progress = 0,
                        message = BridgeUpdatePhase.PREFLIGHT.label,
                        targetVersion = existing.check.latestVersion,
                        targetCommitSha = existing.check.latestCommitSha,
                        previousVersion = existing.current.version,
                        previousCommitSha = existing.current.commitSha,
                        startedAt = clock(),
                    ),
                )
            } else {
                existing
            }
        }
        val next = current.copy(
            supported = true,
            info = resolvedInfo,
            isTriggeringApply = false,
            transientError = "",
            reconnectTimedOut = false,
        )
        state = next
        return next
    }

    fun onApplyFailed(error: String): BridgeServerUpdateUiState {
        val current = state
        // If Socket.IO already disconnected while waiting for apply ACK (e.g. server entered
        // restarting quickly), stay in awaiting-reconnect state instead of flashing a false error.
        val next = if (current.isAwaitingReconnectAfterRestart) {
            current.copy(isTriggeringApply = false)
        } else {
            current.copy(
                isTriggeringApply = false,
                transientError = error.trim(),
            )
        }
        state = next
        return next
    }

    fun onServerPushStatus(info: BridgeServerUpdateInfo): BridgeServerUpdateUiState {
        val current = state
        val wasAwaiting = current.isAwaitingReconnectAfterRestart
        val stillInProgress = info.job.isInProgress
        val notice = buildTransitionNotice(
            previous = current,
            freshInfo = info,
            wasAwaitingRestart = wasAwaiting,
        )
        val next = current.copy(
            supported = true,
            info = info,
            isLoadingInfo = false,
            isChecking = info.check.checking,
            isTriggeringApply = false,
            isAwaitingReconnectAfterRestart = false,
            disconnectDuringUpdateSinceMs = if (stillInProgress) current.disconnectDuringUpdateSinceMs else 0L,
            reconnectTimedOut = false,
            transientError = "",
            lastActionNotice = notice ?: current.lastActionNotice,
        )
        state = next
        return next
    }

    fun onDisconnected(nowMs: Long = clock()): BridgeServerUpdateUiState {
        val current = state
        val next = if (current.isUpdateInFlight) {
            val sinceMs = current.disconnectDuringUpdateSinceMs.takeIf { it > 0L } ?: nowMs
            current.copy(
                isLoadingInfo = false,
                isChecking = false,
                isSavingConfig = false,
                isTriggeringApply = false,
                isAwaitingReconnectAfterRestart = true,
                disconnectDuringUpdateSinceMs = sinceMs,
                transientError = "",
            )
        } else {
            BridgeServerUpdateUiState(supported = false)
        }
        state = next
        return next
    }

    fun onReconnected(
        supported: Boolean,
        freshInfo: BridgeServerUpdateInfo?,
    ): BridgeServerUpdateUiState {
        val current = state
        val wasAwaiting = current.isAwaitingReconnectAfterRestart ||
            current.isTriggeringApply ||
            (current.info?.job?.isInProgress == true)

        val next = when {
            !supported -> BridgeServerUpdateUiState(
                supported = false,
                lastActionNotice = if (wasAwaiting) {
                    "服务端已重新连接（当前运行版本不支持远程更新）"
                } else {
                    ""
                },
            )

            freshInfo == null -> current.copy(
                supported = true,
                isLoadingInfo = false,
                isChecking = false,
                isSavingConfig = false,
                isTriggeringApply = false,
                isAwaitingReconnectAfterRestart = wasAwaiting,
            )

            freshInfo.job.isInProgress -> current.copy(
                supported = true,
                info = freshInfo,
                isLoadingInfo = false,
                isChecking = freshInfo.check.checking,
                isSavingConfig = false,
                isTriggeringApply = false,
                isAwaitingReconnectAfterRestart = false,
                disconnectDuringUpdateSinceMs = 0L,
                reconnectTimedOut = false,
                transientError = "",
            )

            else -> {
                val notice = buildTransitionNotice(
                    previous = current,
                    freshInfo = freshInfo,
                    wasAwaitingRestart = wasAwaiting,
                )
                current.copy(
                    supported = true,
                    info = freshInfo,
                    isLoadingInfo = false,
                    isChecking = freshInfo.check.checking,
                    isSavingConfig = false,
                    isTriggeringApply = false,
                    isAwaitingReconnectAfterRestart = false,
                    disconnectDuringUpdateSinceMs = 0L,
                    reconnectTimedOut = false,
                    transientError = "",
                    lastActionNotice = notice ?: current.lastActionNotice,
                )
            }
        }
        state = next
        return next
    }

    fun onReconnectWaitTick(
        nowMs: Long = clock(),
        timeoutMs: Long = DEFAULT_RECONNECT_TIMEOUT_MS,
    ): BridgeServerUpdateUiState {
        val current = state
        if (!current.isAwaitingReconnectAfterRestart || current.reconnectTimedOut) {
            return current
        }
        val sinceMs = current.disconnectDuringUpdateSinceMs
        if (sinceMs > 0L && nowMs - sinceMs >= timeoutMs.coerceAtLeast(1_000L)) {
            val next = current.copy(reconnectTimedOut = true)
            state = next
            return next
        }
        return current
    }

    fun clearTransientMessages(): BridgeServerUpdateUiState {
        val next = state.copy(transientError = "", lastActionNotice = "")
        state = next
        return next
    }

    fun reset(): BridgeServerUpdateUiState {
        val next = BridgeServerUpdateUiState()
        state = next
        return next
    }

    private fun buildTransitionNotice(
        previous: BridgeServerUpdateUiState,
        freshInfo: BridgeServerUpdateInfo,
        wasAwaitingRestart: Boolean,
    ): String? {
        val prevInfo = previous.info
        val prevJob = prevInfo?.job
        val freshJob = freshInfo.job
        val wasInFlight = wasAwaitingRestart || previous.isTriggeringApply || (prevJob?.isInProgress == true)
        val isNewTerminalJob = freshJob.isTerminal && (
            wasInFlight ||
                (prevJob != null && (
                    prevJob.phase != freshJob.phase ||
                        (freshJob.updateId.isNotEmpty() && prevJob.updateId != freshJob.updateId)
                    ))
            )

        return when (freshJob.phase) {
            BridgeUpdatePhase.SUCCEEDED -> if (wasInFlight || isNewTerminalJob) {
                val ver = freshInfo.current.displayLabel.ifBlank { freshJob.targetDisplayLabel }
                if (ver.isNotEmpty()) "Bifröst 已更新至 $ver" else "Bifröst 已完成更新并正常运行"
            } else {
                null
            }

            BridgeUpdatePhase.ROLLED_BACK -> if (wasInFlight || isNewTerminalJob) {
                val ver = freshInfo.current.displayLabel.ifBlank { freshJob.previousDisplayLabel }
                val reason = freshJob.error.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
                if (ver.isNotEmpty()) {
                    "更新未通过验证，已自动回滚至 $ver$reason"
                } else {
                    "更新未通过验证，已自动回滚至原版本$reason"
                }
            } else {
                null
            }

            BridgeUpdatePhase.FAILED -> if (wasInFlight || isNewTerminalJob) {
                val reason = freshJob.error.ifBlank { freshJob.message }
                if (reason.isNotBlank()) "更新失败，原版本保持运行：$reason" else "更新失败，原版本保持运行"
            } else {
                null
            }

            BridgeUpdatePhase.IDLE -> if (wasAwaitingRestart) {
                val targetSha = prevJob?.targetCommitSha.orEmpty()
                val freshSha = freshInfo.current.commitSha
                val prevBootId = prevInfo?.current?.bootId.orEmpty()
                val freshBootId = freshInfo.current.bootId
                when {
                    targetSha.isNotEmpty() && freshSha.isNotEmpty() && matchesCommitSha(freshSha, targetSha) -> {
                        val ver = freshInfo.current.displayLabel
                        if (ver.isNotEmpty()) "Bifröst 已更新至 $ver" else "Bifröst 已更新并恢复连接"
                    }

                    prevBootId.isNotEmpty() && freshBootId.isNotEmpty() && prevBootId != freshBootId ->
                        "Bifröst 已重启并恢复连接"

                    else -> "Bifröst 已恢复连接"
                }
            } else {
                null
            }

            else -> null
        }
    }

    companion object {
        const val DEFAULT_RECONNECT_TIMEOUT_MS: Long = 120_000L

        internal fun matchesCommitSha(a: String, b: String): Boolean {
            val left = a.trim().lowercase(Locale.US)
            val right = b.trim().lowercase(Locale.US)
            if (left.isEmpty() || right.isEmpty()) return false
            if (left == right) return true
            val minLen = minOf(left.length, right.length)
            return minLen >= 7 && (left.startsWith(right) || right.startsWith(left))
        }
    }
}
