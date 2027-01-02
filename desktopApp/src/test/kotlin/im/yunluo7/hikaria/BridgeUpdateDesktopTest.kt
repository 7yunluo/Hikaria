// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.BridgePingResult
import im.yunluo7.hikaria.data.BridgeUpdateTracker
import im.yunluo7.hikaria.model.BridgeCurrentVersionInfo
import im.yunluo7.hikaria.model.BridgeDeploymentInfo
import im.yunluo7.hikaria.model.BridgeDeploymentMode
import im.yunluo7.hikaria.model.BridgeServerUpdateInfo
import im.yunluo7.hikaria.model.BridgeSupervisorType
import im.yunluo7.hikaria.model.BridgeUpdateCheckResult
import im.yunluo7.hikaria.model.BridgeUpdateChannel
import im.yunluo7.hikaria.model.BridgeUpdateConfig
import im.yunluo7.hikaria.model.BridgeUpdateJobState
import im.yunluo7.hikaria.model.BridgeUpdatePhase
import im.yunluo7.hikaria.model.BridgeUpdateSourceType
import im.yunluo7.hikaria.model.formatBridgeUpdateInterval
import im.yunluo7.hikaria.ui.dialogs.SERVER_UPDATE_INTERVAL_MINUTES
import im.yunluo7.hikaria.ui.dialogs.buildServerUpdateIntervalOptions
import im.yunluo7.hikaria.ui.dialogs.buildServerUpdateSafetyGuaranteeText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeUpdateDesktopTest {

    private fun awaitCondition(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(10L)
        }
        assertTrue("Condition was not met within ${timeoutMs}ms", predicate())
    }

    private fun sampleUpdateInfo(
        hasUpdate: Boolean = true,
        phase: BridgeUpdatePhase = BridgeUpdatePhase.IDLE,
        active: Boolean = false,
        version: String = "2.1.0",
        shortSha: String = "aaaa111",
        targetVersion: String = "2.2.0",
        targetSha: String = "bbbb222",
        error: String = "",
        deploymentMode: BridgeDeploymentMode = BridgeDeploymentMode.GIT_SOURCE,
        sourceType: BridgeUpdateSourceType = BridgeUpdateSourceType.RELEASE,
        runNumber: Int = 0,
        checkIntervalHours: Int = 1,
        checkIntervalMinutes: Int = 15,
        bundleUrl: String = "",
        bundleSha256: String = "",
    ): BridgeServerUpdateInfo = BridgeServerUpdateInfo(
        current = BridgeCurrentVersionInfo(
            version = version,
            protocolVersion = "2.26.10",
            commitSha = "${shortSha}000000000000000000000000000000000",
            shortSha = shortSha,
            branch = "develop",
            bootId = "boot-$shortSha",
        ),
        deployment = BridgeDeploymentInfo(
            mode = deploymentMode,
            supervisor = BridgeSupervisorType.SYSTEMD_USER,
            supervisorUnit = "hikaria-bifrost.service",
            canSelfUpdate = true,
            repo = "7yunluo/Hikaria-Bifrost",
        ),
        config = BridgeUpdateConfig(
            autoCheckEnabled = true,
            checkIntervalHours = checkIntervalHours,
            checkIntervalMinutes = checkIntervalMinutes,
            allowRemoteApply = true,
        ),
        check = BridgeUpdateCheckResult(
            lastCheckedAt = 1_700_000_000_000L,
            hasUpdate = hasUpdate,
            sourceType = sourceType,
            latestVersion = targetVersion,
            latestCommitSha = "${targetSha}000000000000000000000000000000000",
            latestShortSha = targetSha,
            aheadBy = if (hasUpdate) 3 else 0,
            runNumber = runNumber,
            bundleUrl = bundleUrl,
            bundleSha256 = bundleSha256,
        ),
        job = BridgeUpdateJobState(
            updateId = if (phase == BridgeUpdatePhase.IDLE) "" else "upd-1",
            active = active,
            phase = phase,
            progress = if (active) 65 else if (phase == BridgeUpdatePhase.SUCCEEDED) 100 else 0,
            targetVersion = targetVersion,
            targetCommitSha = "${targetSha}000000000000000000000000000000000",
            previousVersion = version,
            previousCommitSha = "${shortSha}000000000000000000000000000000000",
            error = error,
            logAvailable = phase != BridgeUpdatePhase.IDLE,
        ),
    )

    @Test
    fun serverUpdateCapabilityBadgeAndReconnectPreservation() {
        var nowMs = 5_000_000L
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.serverUpdateClockMs = { nowMs }
            store.serverUpdateReconnectTickIntervalMs = 60_000L

            assertFalse(store.supportsServerUpdate)
            assertFalse(store.hasServerUpdateAvailable)

            // Receive available update info
            val available = sampleUpdateInfo(hasUpdate = true, phase = BridgeUpdatePhase.IDLE, active = false)
            store.handleServerUpdateStatusPush(available)
            assertTrue(store.supportsServerUpdate)
            assertTrue(store.hasServerUpdateAvailable)

            // Update enters restarting phase -> badge hides while in flight
            val restarting = sampleUpdateInfo(
                hasUpdate = true,
                phase = BridgeUpdatePhase.RESTARTING,
                active = true,
            )
            store.handleServerUpdateStatusPush(restarting)
            assertFalse(store.hasServerUpdateAvailable)
            assertTrue(store.serverUpdateState.isUpdateInFlight)

            // Transient disconnect preserves state and enters awaiting-reconnect mode
            store.handleServerUpdateDisconnected()
            assertTrue(store.serverUpdateState.isAwaitingReconnectAfterRestart)
            assertNotNull(store.serverUpdateState.info)
            assertTrue(store.serverUpdateState.shouldPauseEndpointOptimization)
            assertFalse(store.serverUpdateState.reconnectTimedOut)

            // Reconnect timeout flips automatically via periodic ticker after 120s without losing info
            nowMs += BridgeUpdateTracker.DEFAULT_RECONNECT_TIMEOUT_MS + 1_000L
            store.tickServerUpdateReconnectWaitForTest()
            assertTrue(store.serverUpdateState.reconnectTimedOut)
            assertFalse(store.serverUpdateState.shouldPauseEndpointOptimization)

            // Server comes back and capability event triggers fresh fetch -> succeeded reconciliation
            val succeeded = sampleUpdateInfo(
                hasUpdate = false,
                phase = BridgeUpdatePhase.SUCCEEDED,
                active = false,
                version = "2.2.0",
                shortSha = "bbbb222",
            )
            store.fetchServerUpdateInfoOverrideForTest = { Result.success(succeeded) }
            store.handleServerUpdateCapabilityChanged(true)
            awaitCondition {
                !store.serverUpdateState.isAwaitingReconnectAfterRestart &&
                    store.serverUpdateState.info?.job?.phase == BridgeUpdatePhase.SUCCEEDED
            }
            assertFalse(store.hasServerUpdateAvailable)
            assertTrue(store.serverUpdateState.lastActionNotice.contains("2.2.0"))

            // Explicit disconnectBridge clears update tracker state completely
            store.disconnectBridge()
            assertFalse(store.supportsServerUpdate)
            assertNull(store.serverUpdateState.info)
            assertFalse(store.serverUpdateState.isAwaitingReconnectAfterRestart)
        } finally {
            store.close()
        }
    }

    @Test
    fun rollbackStatusOnReconnectSurfacesRollbackOutcome() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.serverUpdateReconnectTickIntervalMs = 60_000L
            store.handleServerUpdateStatusPush(
                sampleUpdateInfo(phase = BridgeUpdatePhase.RESTARTING, active = true),
            )
            store.handleServerUpdateDisconnected()
            assertTrue(store.serverUpdateState.isAwaitingReconnectAfterRestart)

            val rolledBack = sampleUpdateInfo(
                hasUpdate = true,
                phase = BridgeUpdatePhase.ROLLED_BACK,
                active = false,
                error = "healthcheck_timeout",
            )
            store.fetchServerUpdateInfoOverrideForTest = { Result.success(rolledBack) }
            store.handleServerUpdateCapabilityChanged(true)
            awaitCondition {
                !store.serverUpdateState.isAwaitingReconnectAfterRestart &&
                    store.serverUpdateState.info?.job?.phase == BridgeUpdatePhase.ROLLED_BACK
            }
            assertTrue(store.serverUpdateState.lastActionNotice.contains("回滚"))
            assertTrue(store.hasServerUpdateAvailable)

            store.clearServerUpdateFeedback()
            assertEquals("", store.serverUpdateState.lastActionNotice)
            assertEquals("", store.serverUpdateState.transientError)
        } finally {
            store.close()
        }
    }

    @Test
    fun endpointOptimizationAndFailoverPausedDuringServerUpdateRestart() = runBlocking {
        val wan = "https://wan.example.com"
        val lan = "http://192.168.1.10:6789"
        val key = "a".repeat(64)
        var currentResults = mapOf(
            wan to BridgePingResult(true, 10L, "ok"),
            lan to BridgePingResult(false, 0L, "timeout"),
        )
        val connectCalls = mutableListOf<String>()
        var probeCalls = 0
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.serverUpdateReconnectTickIntervalMs = 60_000L
            store.endpointMonitorForegroundIntervalMs = 60_000L
            store.endpointMonitorBackgroundIntervalMs = 60_000L
            store.endpointProbeOverride = { urls ->
                probeCalls++
                urls.associateWith { currentResults[it] ?: BridgePingResult(false, 0L, "miss") }
            }
            store.endpointConnectHandlerForTest = { url -> connectCalls.add(url) }

            store.updateBridgeEndpoints(listOf(wan, lan), pinnedServerUrl = "", privateKey = key, autoConnect = true)
            awaitCondition { store.activeEndpoint == wan }
            store.bridgeConnectedOverrideForTest = true
            val connectsBeforeUpdate = connectCalls.size

            // Enter server update restarting + transient disconnect
            store.handleServerUpdateStatusPush(
                sampleUpdateInfo(phase = BridgeUpdatePhase.RESTARTING, active = true),
            )
            store.handleServerUpdateDisconnected()
            assertTrue(store.serverUpdateState.shouldPauseEndpointOptimization)
            val probesBeforeRestartEval = probeCalls
            val unreachableBeforeRestartEval = store.endpointUnreachable

            // Even if the active endpoint looks unreachable and another endpoint is faster,
            // auto endpoint switch AND probing MUST be paused during restart (no endpointUnreachable pollution).
            currentResults = mapOf(
                wan to BridgePingResult(false, 0L, "restarting"),
                lan to BridgePingResult(true, 5L, "ok"),
            )
            assertFalse(store.reevaluateBridgeEndpoint(force = true, aggressive = true))
            assertEquals(probesBeforeRestartEval, probeCalls)
            assertEquals(unreachableBeforeRestartEval, store.endpointUnreachable)
            assertEquals(wan, store.activeEndpoint)

            // FALLBACK_RECONNECT_ATTEMPTS failover MUST also stay paused during restart.
            store.handleBridgeReconnecting(5)
            assertEquals(wan, store.activeEndpoint)
            assertEquals(connectsBeforeUpdate, connectCalls.size)

            // Once server reconnects and update finishes, endpoint optimization resumes.
            store.handleServerUpdateStatusPush(
                sampleUpdateInfo(hasUpdate = false, phase = BridgeUpdatePhase.SUCCEEDED, active = false),
            )
            assertFalse(store.serverUpdateState.shouldPauseEndpointOptimization)
            assertTrue(store.reevaluateBridgeEndpoint(force = true, aggressive = true))
            assertTrue(probeCalls > probesBeforeRestartEval)
            assertEquals(lan, store.activeEndpoint)
        } finally {
            store.close()
        }
    }

    @Test
    fun periodicReconnectTickerTimesOutAutomaticallyAfter120Seconds() {
        var nowMs = 9_000_000L
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.serverUpdateClockMs = { nowMs }
            store.serverUpdateReconnectTickIntervalMs = 20L

            store.handleServerUpdateStatusPush(
                sampleUpdateInfo(phase = BridgeUpdatePhase.RESTARTING, active = true),
            )
            store.handleServerUpdateDisconnected()
            assertTrue(store.serverUpdateState.isAwaitingReconnectAfterRestart)
            assertFalse(store.serverUpdateState.reconnectTimedOut)

            nowMs += BridgeUpdateTracker.DEFAULT_RECONNECT_TIMEOUT_MS + 500L
            awaitCondition(timeoutMs = 2_000L) { store.serverUpdateState.reconnectTimedOut }
            assertFalse(store.serverUpdateState.shouldPauseEndpointOptimization)
        } finally {
            store.close()
        }
    }

    @Test
    fun inFlightRpcAfterDisconnectBridgeDoesNotClobberResetState() {
        val checkStarted = CompletableDeferred<Unit>()
        val releaseCheck = CompletableDeferred<Unit>()
        val applyStarted = CompletableDeferred<Unit>()
        val releaseApply = CompletableDeferred<Unit>()
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.serverUpdateReconnectTickIntervalMs = 60_000L
            store.handleServerUpdateStatusPush(sampleUpdateInfo(hasUpdate = true))

            store.checkServerUpdateOverrideForTest = {
                checkStarted.complete(Unit)
                withContext(NonCancellable) {
                    releaseCheck.await()
                }
                Result.failure(IllegalStateException("与 Bifröst 的连接已断开"))
            }
            store.applyServerUpdateOverrideForTest = { _, _ ->
                applyStarted.complete(Unit)
                withContext(NonCancellable) {
                    releaseApply.await()
                }
                Result.failure(IllegalStateException("与 Bifröst 的连接已断开"))
            }

            store.checkServerUpdate(force = true)
            runBlocking { checkStarted.await() }
            store.applyServerUpdate(targetCommitSha = "bbbb222")
            runBlocking { applyStarted.await() }

            // Explicit disconnectBridge cancels in-flight RPCs and resets state
            store.disconnectBridge()
            releaseCheck.complete(Unit)
            releaseApply.complete(Unit)
            Thread.sleep(60L)

            assertFalse(store.supportsServerUpdate)
            assertNull(store.serverUpdateState.info)
            assertFalse(store.serverUpdateState.isChecking)
            assertFalse(store.serverUpdateState.isTriggeringApply)
            assertEquals("", store.serverUpdateState.transientError)
            assertEquals("", store.serverUpdateState.lastActionNotice)
        } finally {
            store.close()
        }
    }

    @Test
    fun refreshFailureWhileAwaitingRestartClearsLoadingFlagWithoutError() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.serverUpdateReconnectTickIntervalMs = 60_000L
            store.handleServerUpdateStatusPush(
                sampleUpdateInfo(phase = BridgeUpdatePhase.RESTARTING, active = true),
            )
            store.handleServerUpdateDisconnected()
            assertTrue(store.serverUpdateState.isAwaitingReconnectAfterRestart)

            store.fetchServerUpdateInfoOverrideForTest = {
                Result.failure(IllegalStateException("获取 Bifröst 更新信息超时"))
            }
            store.refreshServerUpdateInfo(isReconnect = true)
            awaitCondition { !store.serverUpdateState.isLoadingInfo }

            assertFalse(store.serverUpdateState.isLoadingInfo)
            assertTrue(store.serverUpdateState.isAwaitingReconnectAfterRestart)
            assertEquals("", store.serverUpdateState.transientError)
        } finally {
            store.close()
        }
    }

    @Test
    fun saveServerUpdateConfigForwardsCheckIntervalMinutesAndUpdatesState() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.serverUpdateReconnectTickIntervalMs = 60_000L
            store.handleServerUpdateStatusPush(
                sampleUpdateInfo(
                    hasUpdate = false,
                    checkIntervalHours = 6,
                    checkIntervalMinutes = 360,
                ),
            )
            assertEquals(360, store.serverUpdateState.info?.config?.effectiveIntervalMinutes)

            var capturedAutoCheck: Boolean? = true
            var capturedHours: Int? = 99
            var capturedMinutes: Int? = null
            var capturedChannel: BridgeUpdateChannel? = BridgeUpdateChannel.BRANCH

            store.saveServerUpdateConfigOverrideForTest = { autoCheck, hours, minutes, channel ->
                capturedAutoCheck = autoCheck
                capturedHours = hours
                capturedMinutes = minutes
                capturedChannel = channel
                Result.success(
                    sampleUpdateInfo(
                        hasUpdate = false,
                        checkIntervalHours = 1,
                        checkIntervalMinutes = minutes ?: 15,
                    ),
                )
            }

            store.saveServerUpdateConfig(checkIntervalMinutes = 15)
            awaitCondition {
                !store.serverUpdateState.isSavingConfig &&
                    store.serverUpdateState.info?.config?.effectiveIntervalMinutes == 15
            }

            assertNull(capturedAutoCheck)
            assertNull(capturedHours)
            assertEquals(15, capturedMinutes)
            assertNull(capturedChannel)
            assertEquals(15, store.serverUpdateState.info?.config?.checkIntervalMinutes)
            assertEquals(15, store.serverUpdateState.info?.config?.effectiveIntervalMinutes)
            assertTrue(store.serverUpdateState.lastActionNotice.contains("已保存"))
        } finally {
            store.close()
        }
    }

    @Test
    fun nightlySourceTypeWithRunNumberAndSettingsOpenRefreshState() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.serverUpdateReconnectTickIntervalMs = 60_000L
            val initial = sampleUpdateInfo(
                hasUpdate = false,
                deploymentMode = BridgeDeploymentMode.PREBUILT_BUNDLE,
                sourceType = BridgeUpdateSourceType.NIGHTLY,
                runNumber = 0,
                checkIntervalMinutes = 15,
            )
            store.handleServerUpdateStatusPush(initial)
            assertFalse(store.hasServerUpdateAvailable)

            val nightlyAvailable = sampleUpdateInfo(
                hasUpdate = true,
                deploymentMode = BridgeDeploymentMode.PREBUILT_BUNDLE,
                sourceType = BridgeUpdateSourceType.NIGHTLY,
                targetVersion = "develop@bbbb222",
                targetSha = "bbbb222",
                runNumber = 142,
                checkIntervalMinutes = 15,
                bundleUrl = "https://github.com/7yunluo/Hikaria-Bifrost/releases/download/nightly/bundle.tar.gz",
                bundleSha256 = "0123456789abcdef".repeat(4),
            )
            store.fetchServerUpdateInfoOverrideForTest = { Result.success(nightlyAvailable) }

            // Re-opening Bifröst settings triggers refresh even when info is already populated.
            store.refreshServerUpdateInfo(isReconnect = false)
            awaitCondition {
                !store.serverUpdateState.isLoadingInfo &&
                    store.serverUpdateState.info?.check?.runNumber == 142
            }

            val loaded = store.serverUpdateState.info
            assertNotNull(loaded)
            assertTrue(store.hasServerUpdateAvailable)
            assertEquals(BridgeUpdateSourceType.NIGHTLY, loaded?.check?.sourceType)
            assertEquals("CI Nightly", loaded?.check?.sourceType?.label)
            assertEquals(142, loaded?.check?.runNumber)
            assertEquals("#142 · develop@bbbb222", loaded?.check?.targetDisplayLabel)
            assertTrue(store.serverUpdateState.statusSummaryText.contains("#142 · develop@bbbb222"))

            // Minute-level interval options & formatting
            assertEquals(listOf(10, 15, 30, 60, 360), SERVER_UPDATE_INTERVAL_MINUTES)
            assertEquals(listOf(10, 15, 30, 60, 360), buildServerUpdateIntervalOptions(15))
            assertEquals(listOf(5, 10, 15, 30, 60, 360), buildServerUpdateIntervalOptions(5))
            assertEquals(listOf(10, 15, 30, 60, 90, 360), buildServerUpdateIntervalOptions(90))
            assertEquals(
                listOf("10 分钟", "15 分钟", "30 分钟", "1 小时", "6 小时"),
                SERVER_UPDATE_INTERVAL_MINUTES.map(::formatBridgeUpdateInterval),
            )

            // Safety guarantee copy adapts for PREBUILT_BUNDLE vs GIT_SOURCE
            val prebuiltCopy = buildServerUpdateSafetyGuaranteeText(BridgeDeploymentMode.PREBUILT_BUNDLE)
            assertTrue(prebuiltCopy.contains("SHA-256"))
            assertTrue(prebuiltCopy.contains("安全解压"))
            assertTrue(prebuiltCopy.contains("--verify-only"))
            assertTrue(prebuiltCopy.contains("备份"))
            assertTrue(prebuiltCopy.contains("自动回滚"))

            val gitSourceCopy = buildServerUpdateSafetyGuaranteeText(BridgeDeploymentMode.GIT_SOURCE)
            assertTrue(gitSourceCopy.contains("隔离工作区"))
            assertTrue(gitSourceCopy.contains("冒烟验证"))
            assertTrue(gitSourceCopy.contains("自动回滚"))
            assertFalse(gitSourceCopy.contains("--verify-only"))
        } finally {
            store.close()
        }
    }
}
