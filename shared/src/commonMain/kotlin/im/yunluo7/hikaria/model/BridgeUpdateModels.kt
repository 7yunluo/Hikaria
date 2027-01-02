// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.model

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val BRIDGE_UPDATE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())

fun formatBridgeVersionLabel(version: String, shortSha: String): String {
    val rawVersion = version.trim()
    val cleanSha = shortSha.trim().take(7)
    if (rawVersion.isEmpty()) return cleanSha
    if (rawVersion.contains('@')) {
        val afterAt = rawVersion.substringAfterLast('@').trim()
        val alreadyContainsSha = cleanSha.isEmpty() ||
            afterAt.equals(cleanSha, ignoreCase = true) ||
            (cleanSha.length >= 7 && afterAt.startsWith(cleanSha, ignoreCase = true)) ||
            (afterAt.length >= 7 && cleanSha.startsWith(afterAt, ignoreCase = true))
        return if (alreadyContainsSha) rawVersion else "$rawVersion ($cleanSha)"
    }
    val strippedV = if (rawVersion.length >= 2 &&
        (rawVersion[0] == 'v' || rawVersion[0] == 'V') &&
        rawVersion[1].isDigit()
    ) {
        rawVersion.substring(1)
    } else {
        rawVersion
    }
    val formattedVersion = if (strippedV.firstOrNull()?.isDigit() == true) {
        "v$strippedV"
    } else {
        rawVersion
    }
    if (cleanSha.isEmpty()) return formattedVersion
    if (formattedVersion.equals(cleanSha, ignoreCase = true) ||
        formattedVersion.endsWith("($cleanSha)", ignoreCase = true)
    ) {
        return formattedVersion
    }
    return "$formattedVersion ($cleanSha)"
}

fun formatBridgeUpdateEpochMillis(
    epochMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    if (epochMillis <= 0L) return ""
    return Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(BRIDGE_UPDATE_TIME_FORMATTER)
}

fun formatBridgeUpdateInterval(minutes: Int): String {
    val safeMinutes = minutes.coerceAtLeast(1)
    return when {
        safeMinutes < 60 -> "$safeMinutes 分钟"
        safeMinutes > 1440 && safeMinutes % 1440 == 0 -> "${safeMinutes / 1440} 天"
        safeMinutes % 60 == 0 -> "${safeMinutes / 60} 小时"
        else -> "${safeMinutes / 60} 小时 ${safeMinutes % 60} 分钟"
    }
}

enum class BridgeDeploymentMode(
    val id: String,
    val label: String,
) {
    GIT_SOURCE("git_source", "Git 源码部署"),
    DOCKER("docker", "Docker 容器部署"),
    LLBOT_PLUGIN("llbot_plugin", "LLBot 插件部署"),
    PREBUILT_BUNDLE("prebuilt_bundle", "预编译产物部署"),
    DEV_TS_NODE("dev_ts_node", "开发模式 (ts-node)"),
    UNKNOWN("unknown", "未知部署方式"),
    ;

    companion object {
        fun fromId(raw: String?): BridgeDeploymentMode {
            val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.id == clean } ?: UNKNOWN
        }
    }
}

enum class BridgeSupervisorType(
    val id: String,
    val label: String,
) {
    SYSTEMD_USER("systemd_user", "systemd (用户服务)"),
    SYSTEMD_SYSTEM("systemd_system", "systemd (系统服务)"),
    PM2("pm2", "PM2"),
    LAUNCHD("launchd", "launchd"),
    SCREEN("screen", "screen"),
    TMUX("tmux", "tmux"),
    STANDALONE("standalone", "独立进程"),
    DOCKER("docker", "Docker"),
    LLBOT("llbot", "LLBot"),
    UNKNOWN("unknown", "未知进程管理"),
    ;

    companion object {
        fun fromId(raw: String?): BridgeSupervisorType {
            val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.id == clean } ?: UNKNOWN
        }
    }
}

enum class BridgeUpdateChannel(
    val id: String,
    val label: String,
) {
    AUTO("auto", "自动（每提交 CI 验证）"),
    RELEASE("release", "仅 GitHub Release"),
    BRANCH("branch", "跟踪开发分支"),
    ;

    companion object {
        fun fromId(raw: String?): BridgeUpdateChannel {
            val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.id == clean } ?: AUTO
        }
    }
}

enum class BridgeUpdateSourceType(
    val id: String,
    val label: String,
) {
    NIGHTLY("nightly", "CI Nightly"),
    RELEASE("release", "GitHub Release"),
    BRANCH("branch", "Git 分支提交"),
    NONE("none", "无"),
    ;

    companion object {
        fun fromId(raw: String?): BridgeUpdateSourceType {
            val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.id == clean } ?: NONE
        }
    }
}

enum class BridgeUpdatePhase(
    val id: String,
    val label: String,
) {
    IDLE("idle", "空闲"),
    PREFLIGHT("preflight", "更新前安全检查"),
    FETCHING("fetching", "拉取远程代码"),
    STAGING_BUILD("staging_build", "隔离环境构建"),
    SMOKE_TEST("smoke_test", "新版本冒烟验证"),
    BACKING_UP("backing_up", "备份当前版本与数据"),
    RESTARTING("restarting", "切换版本并重启服务"),
    VERIFYING("verifying", "验证新版本健康状态"),
    SUCCEEDED("succeeded", "更新成功"),
    FAILED("failed", "更新失败（原版本未受影响）"),
    ROLLED_BACK("rolled_back", "已自动回滚至原版本"),
    ;

    val isInProgress: Boolean
        get() = when (this) {
            PREFLIGHT,
            FETCHING,
            STAGING_BUILD,
            SMOKE_TEST,
            BACKING_UP,
            RESTARTING,
            VERIFYING,
            -> true

            IDLE,
            SUCCEEDED,
            FAILED,
            ROLLED_BACK,
            -> false
        }

    val isRestartWindow: Boolean
        get() = this == RESTARTING || this == VERIFYING

    val isTerminal: Boolean
        get() = this == SUCCEEDED || this == FAILED || this == ROLLED_BACK

    companion object {
        fun fromId(raw: String?): BridgeUpdatePhase {
            val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.id == clean } ?: IDLE
        }
    }
}

@Immutable
data class BridgeCurrentVersionInfo(
    val version: String = "",
    val protocolVersion: String = "",
    val commitSha: String = "",
    val shortSha: String = "",
    val branch: String = "",
    val buildTime: String = "",
    val bootId: String = "",
) {
    val effectiveShortSha: String
        get() = shortSha.trim().ifEmpty { commitSha.trim().take(7) }

    val displayLabel: String
        get() = formatBridgeVersionLabel(version, effectiveShortSha)
}

@Immutable
data class BridgeDeploymentInfo(
    val mode: BridgeDeploymentMode = BridgeDeploymentMode.UNKNOWN,
    val modeLabel: String = "",
    val supervisor: BridgeSupervisorType = BridgeSupervisorType.UNKNOWN,
    val supervisorUnit: String = "",
    val canSelfUpdate: Boolean = false,
    val cantUpdateReason: String = "",
    val manualUpdateHint: String = "",
    val repo: String = "",
    val platform: String = "",
    val nodeVersion: String = "",
) {
    val effectiveModeLabel: String
        get() = modeLabel.trim().ifEmpty { mode.label }

    val supervisorDisplayLabel: String
        get() {
            val unit = supervisorUnit.trim()
            return if (unit.isNotEmpty()) "${supervisor.label} · $unit" else supervisor.label
        }
}

@Immutable
data class BridgeUpdateConfig(
    val autoCheckEnabled: Boolean = true,
    val checkIntervalHours: Int = 1,
    val checkIntervalMinutes: Int = 15,
    val channel: BridgeUpdateChannel = BridgeUpdateChannel.AUTO,
    val allowRemoteApply: Boolean = true,
) {
    val effectiveIntervalMinutes: Int
        get() = if (checkIntervalMinutes > 0) {
            checkIntervalMinutes
        } else {
            checkIntervalHours.coerceAtLeast(1) * 60
        }
}

@Immutable
data class BridgeUpdateCommitItem(
    val sha: String = "",
    val shortSha: String = "",
    val message: String = "",
    val author: String = "",
    val date: String = "",
    val url: String = "",
) {
    val effectiveShortSha: String
        get() = shortSha.trim().ifEmpty { sha.trim().take(7) }

    val titleLine: String
        get() = message.trim().lineSequence().firstOrNull()?.trim().orEmpty()
}

@Immutable
data class BridgeUpdateCheckResult(
    val checking: Boolean = false,
    val lastCheckedAt: Long = 0L,
    val hasUpdate: Boolean = false,
    val sourceType: BridgeUpdateSourceType = BridgeUpdateSourceType.NONE,
    val latestVersion: String = "",
    val latestCommitSha: String = "",
    val latestShortSha: String = "",
    val latestBranch: String = "",
    val publishedAt: String = "",
    val publishedAtMs: Long = 0L,
    val releaseUrl: String = "",
    val releaseNotes: String = "",
    val commits: List<BridgeUpdateCommitItem> = emptyList(),
    val aheadBy: Int? = null,
    val migrationWarning: String = "",
    val error: String = "",
    val runNumber: Int = 0,
    val bundleUrl: String = "",
    val bundleSha256: String = "",
) {
    val effectiveLatestShortSha: String
        get() = latestShortSha.trim().ifEmpty { latestCommitSha.trim().take(7) }

    val targetDisplayLabel: String
        get() {
            val base = formatBridgeVersionLabel(latestVersion, effectiveLatestShortSha)
            if (runNumber <= 0) return base
            val runTag = "#$runNumber"
            if (base.isEmpty()) return runTag
            if (base == runTag || base.startsWith("$runTag ") || base.startsWith("$runTag·")) {
                return base
            }
            return "$runTag · $base"
        }
}

@Immutable
data class BridgeUpdateJobState(
    val updateId: String = "",
    val active: Boolean = false,
    val phase: BridgeUpdatePhase = BridgeUpdatePhase.IDLE,
    val progress: Int = 0,
    val message: String = "",
    val targetVersion: String = "",
    val targetCommitSha: String = "",
    val previousVersion: String = "",
    val previousCommitSha: String = "",
    val startedAt: Long = 0L,
    val finishedAt: Long = 0L,
    val error: String = "",
    val rollbackSucceeded: Boolean? = null,
    val logAvailable: Boolean = false,
) {
    val isInProgress: Boolean
        get() = active || phase.isInProgress

    val isRestartWindow: Boolean
        get() = phase.isRestartWindow

    val isTerminal: Boolean
        get() = !active && phase.isTerminal

    val progressFraction: Float?
        get() = if (progress in 1..100) progress / 100f else null

    val targetDisplayLabel: String
        get() = formatBridgeVersionLabel(targetVersion, targetCommitSha.trim().take(7))

    val previousDisplayLabel: String
        get() = formatBridgeVersionLabel(previousVersion, previousCommitSha.trim().take(7))
}

@Immutable
data class BridgeServerUpdateInfo(
    val current: BridgeCurrentVersionInfo = BridgeCurrentVersionInfo(),
    val deployment: BridgeDeploymentInfo = BridgeDeploymentInfo(),
    val config: BridgeUpdateConfig = BridgeUpdateConfig(),
    val check: BridgeUpdateCheckResult = BridgeUpdateCheckResult(),
    val job: BridgeUpdateJobState = BridgeUpdateJobState(),
) {
    val isJobInProgress: Boolean
        get() = job.isInProgress

    val canApplyNow: Boolean
        get() = deployment.canSelfUpdate &&
            config.allowRemoteApply &&
            check.hasUpdate &&
            !job.isInProgress

    val effectiveCantUpdateReason: String
        get() = when {
            deployment.cantUpdateReason.isNotBlank() -> deployment.cantUpdateReason
            !config.allowRemoteApply -> "服务端已通过配置禁用远程一键更新"
            !deployment.canSelfUpdate -> "当前部署方式（${deployment.effectiveModeLabel}）不支持在线自更新"
            else -> ""
        }
}

@Immutable
data class BridgeServerUpdateApplyResult(
    val updateId: String = "",
    val info: BridgeServerUpdateInfo? = null,
)

@Immutable
data class BridgeServerUpdateLog(
    val updateId: String = "",
    val log: String = "",
)

@Immutable
data class BridgeServerUpdateUiState(
    val supported: Boolean = false,
    val info: BridgeServerUpdateInfo? = null,
    val isLoadingInfo: Boolean = false,
    val isChecking: Boolean = false,
    val isSavingConfig: Boolean = false,
    val isTriggeringApply: Boolean = false,
    val isAwaitingReconnectAfterRestart: Boolean = false,
    val disconnectDuringUpdateSinceMs: Long = 0L,
    val reconnectTimedOut: Boolean = false,
    val transientError: String = "",
    val lastActionNotice: String = "",
) {
    val isUpdateInFlight: Boolean
        get() = isTriggeringApply ||
            isAwaitingReconnectAfterRestart ||
            (info?.job?.isInProgress == true)

    val shouldPauseEndpointOptimization: Boolean
        get() = isUpdateInFlight && !reconnectTimedOut

    val hasAvailableUpdate: Boolean
        get() = supported && info?.check?.hasUpdate == true && !isUpdateInFlight

    val isCheckingEffective: Boolean
        get() = isChecking || (info?.check?.checking == true)

    val effectivePhase: BridgeUpdatePhase
        get() = when {
            isAwaitingReconnectAfterRestart -> BridgeUpdatePhase.VERIFYING
            isTriggeringApply && (info?.job?.phase == null || info.job.phase == BridgeUpdatePhase.IDLE) ->
                BridgeUpdatePhase.PREFLIGHT

            else -> info?.job?.phase ?: BridgeUpdatePhase.IDLE
        }

    val statusSummaryText: String
        get() {
            val currentInfo = info
            val job = currentInfo?.job
            return when {
                isAwaitingReconnectAfterRestart && reconnectTimedOut ->
                    "等待 Bifröst 重启超时，若新版本启动异常服务端将自动回滚，请稍后重试连接"

                isAwaitingReconnectAfterRestart ->
                    "Bifröst 正在切换版本并重启验证健康状态，请稍候…"

                isTriggeringApply ->
                    "正在向 Bifröst 下发更新指令…"

                job != null && job.isInProgress ->
                    job.message.ifBlank { job.phase.label }

                !supported && currentInfo == null ->
                    "当前连接的 Bifröst 服务端暂不支持远程更新"

                isLoadingInfo && currentInfo == null ->
                    "正在获取 Bifröst 版本与部署信息…"

                isCheckingEffective ->
                    "正在检查 GitHub 最新版本…"

                job?.phase == BridgeUpdatePhase.ROLLED_BACK ->
                    job.message.ifBlank {
                        val reason = job.error.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()
                        "更新未通过验证，已自动回滚至原版本$reason"
                    }

                job?.phase == BridgeUpdatePhase.FAILED ->
                    job.error.ifBlank { job.message.ifBlank { BridgeUpdatePhase.FAILED.label } }

                currentInfo?.check?.error?.isNotBlank() == true ->
                    "检查更新失败：${currentInfo.check.error}"

                currentInfo?.check?.hasUpdate == true -> {
                    val target = currentInfo.check.targetDisplayLabel
                    val ahead = currentInfo.check.aheadBy?.takeIf { it > 0 }?.let { " · 领先 $it 个提交" }.orEmpty()
                    if (target.isNotEmpty()) "发现新版本 $target$ahead" else "发现可用服务端更新$ahead"
                }

                currentInfo != null && currentInfo.check.lastCheckedAt > 0L -> {
                    val currentLabel = currentInfo.current.displayLabel
                    if (currentLabel.isNotEmpty()) "已是最新 · $currentLabel" else "已是最新版本"
                }

                currentInfo != null -> {
                    val currentLabel = currentInfo.current.displayLabel
                    if (currentLabel.isNotEmpty()) "当前版本 $currentLabel" else "点击检查服务端更新"
                }

                transientError.isNotBlank() -> transientError
                else -> "点击检查服务端更新"
            }
        }
}
