// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.BridgePingResult
import im.yunluo7.hikaria.model.BridgeCurrentVersionInfo
import im.yunluo7.hikaria.model.BridgeDeploymentInfo
import im.yunluo7.hikaria.model.BridgeDeploymentMode
import im.yunluo7.hikaria.model.BridgeServerUpdateApplyResult
import im.yunluo7.hikaria.model.BridgeServerUpdateInfo
import im.yunluo7.hikaria.model.BridgeServerUpdateLog
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.BridgeSupervisorType
import im.yunluo7.hikaria.model.BridgeUpdateChannel
import im.yunluo7.hikaria.model.BridgeUpdateCheckResult
import im.yunluo7.hikaria.model.BridgeUpdateCommitItem
import im.yunluo7.hikaria.model.BridgeUpdateConfig
import im.yunluo7.hikaria.model.BridgeUpdateJobState
import im.yunluo7.hikaria.model.BridgeUpdatePhase
import im.yunluo7.hikaria.model.BridgeUpdateSourceType
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.formatBridgeUpdateInterval
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class BridgeUpdateAndroidTest {

    private fun awaitCondition(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(15L)
        }
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", predicate())
    }

    private fun sampleUpdateInfo(
        hasUpdate: Boolean = true,
        phase: BridgeUpdatePhase = BridgeUpdatePhase.IDLE,
        active: Boolean = phase.isInProgress,
        deploymentMode: BridgeDeploymentMode = BridgeDeploymentMode.GIT_SOURCE,
        deploymentModeLabel: String = deploymentMode.label,
        currentVersion: String = "2.26.10",
        currentSha: String = "aaaa1111bbbb2222",
        targetVersion: String = "2.27.0",
        targetSha: String = "cccc3333dddd4444",
        sourceType: BridgeUpdateSourceType = BridgeUpdateSourceType.BRANCH,
        runNumber: Int = 0,
        bundleUrl: String = "",
        bundleSha256: String = "",
        autoCheckEnabled: Boolean = true,
        checkIntervalHours: Int = 6,
        checkIntervalMinutes: Int = checkIntervalHours * 60,
        channel: BridgeUpdateChannel = BridgeUpdateChannel.AUTO,
        error: String = "",
        rollbackSucceeded: Boolean? = null,
        logAvailable: Boolean = false,
        updateId: String = "",
    ): BridgeServerUpdateInfo = BridgeServerUpdateInfo(
        current = BridgeCurrentVersionInfo(
            version = currentVersion,
            protocolVersion = "2.26.10",
            commitSha = currentSha,
            shortSha = currentSha.take(7),
            branch = "develop",
            bootId = "boot-$currentSha",
        ),
        deployment = BridgeDeploymentInfo(
            mode = deploymentMode,
            modeLabel = deploymentModeLabel,
            supervisor = BridgeSupervisorType.SYSTEMD_USER,
            supervisorUnit = "hikaria-bifrost.service",
            canSelfUpdate = true,
            repo = "7yunluo/Hikaria-Bifrost",
            platform = "linux/x64",
            nodeVersion = "v24.0.0",
        ),
        config = BridgeUpdateConfig(
            autoCheckEnabled = autoCheckEnabled,
            checkIntervalHours = checkIntervalHours,
            checkIntervalMinutes = checkIntervalMinutes,
            channel = channel,
            allowRemoteApply = true,
        ),
        check = BridgeUpdateCheckResult(
            checking = false,
            lastCheckedAt = 1_700_000_000_000L,
            hasUpdate = hasUpdate,
            sourceType = sourceType,
            latestVersion = targetVersion,
            latestCommitSha = targetSha,
            latestShortSha = targetSha.take(7),
            latestBranch = "develop",
            commits = listOf(
                BridgeUpdateCommitItem(
                    sha = targetSha,
                    shortSha = targetSha.take(7),
                    message = "feat: safer updater",
                    author = "7yunluo",
                ),
            ),
            aheadBy = if (hasUpdate) 3 else 0,
            runNumber = runNumber,
            bundleUrl = bundleUrl,
            bundleSha256 = bundleSha256,
        ),
        job = BridgeUpdateJobState(
            updateId = updateId,
            active = active,
            phase = phase,
            progress = if (active) 65 else if (phase == BridgeUpdatePhase.SUCCEEDED) 100 else 0,
            message = phase.label,
            targetVersion = targetVersion,
            targetCommitSha = targetSha,
            previousVersion = currentVersion,
            previousCommitSha = currentSha,
            error = error,
            rollbackSucceeded = rollbackSucceeded,
            logAvailable = logAvailable,
        ),
    )

    @Test
    fun capabilityAndActionsUpdateBadgeAndServerConfig() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            var savedArgs: List<Any?>? = null
            store.serverUpdateFetchOverride = { Result.success(sampleUpdateInfo(hasUpdate = true)) }
            store.serverUpdateConfigOverride = { auto, hours, minutes, ch ->
                savedArgs = listOf(auto, hours, minutes, ch)
                val resolvedHours = hours ?: minutes?.let { ((it + 59) / 60).coerceAtLeast(1) } ?: 6
                val resolvedMinutes = minutes ?: (resolvedHours * 60)
                Result.success(
                    sampleUpdateInfo(
                        hasUpdate = true,
                        autoCheckEnabled = auto ?: true,
                        checkIntervalHours = resolvedHours,
                        checkIntervalMinutes = resolvedMinutes,
                        channel = ch ?: BridgeUpdateChannel.AUTO,
                    ),
                )
            }
            store.serverUpdateCheckOverride = { _ ->
                Result.success(sampleUpdateInfo(hasUpdate = false))
            }

            assertFalse(store.supportsServerUpdate)
            assertFalse(store.hasServerUpdateAvailable)

            store.handleServerUpdateCapabilityChanged(true)
            awaitCondition { store.serverUpdateState.info != null }

            assertTrue(store.supportsServerUpdate)
            assertTrue(store.hasServerUpdateAvailable)
            assertEquals("v2.26.10 (aaaa111)", store.serverUpdateState.info?.current?.displayLabel)

            store.saveServerUpdateConfig(
                autoCheckEnabled = false,
                checkIntervalHours = 12,
                channel = BridgeUpdateChannel.RELEASE,
            )
            awaitCondition { store.serverUpdateState.info?.config?.checkIntervalHours == 12 }
            assertEquals(listOf<Any?>(false, 12, null, BridgeUpdateChannel.RELEASE), savedArgs)
            assertEquals(false, store.serverUpdateState.info?.config?.autoCheckEnabled)
            assertEquals(BridgeUpdateChannel.RELEASE, store.serverUpdateState.info?.config?.channel)

            store.checkServerUpdate(force = true)
            awaitCondition { store.serverUpdateState.info?.check?.hasUpdate == false }
            assertFalse(store.hasServerUpdateAvailable)
        } finally {
            store.close()
        }
    }

    @Test
    fun saveServerUpdateConfigMinutesAndNightlyRunNumberState() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            var savedArgs: List<Any?>? = null
            var fetchResponse = sampleUpdateInfo(
                hasUpdate = false,
                deploymentMode = BridgeDeploymentMode.PREBUILT_BUNDLE,
                sourceType = BridgeUpdateSourceType.NONE,
                checkIntervalHours = 1,
                checkIntervalMinutes = 30,
            )
            store.serverUpdateFetchOverride = { Result.success(fetchResponse) }
            store.serverUpdateConfigOverride = { auto, hours, minutes, ch ->
                savedArgs = listOf(auto, hours, minutes, ch)
                val resolvedMinutes = minutes ?: ((hours ?: 1) * 60)
                val resolvedHours = hours ?: ((resolvedMinutes + 59) / 60).coerceAtLeast(1)
                Result.success(
                    fetchResponse.copy(
                        config = fetchResponse.config.copy(
                            autoCheckEnabled = auto ?: fetchResponse.config.autoCheckEnabled,
                            checkIntervalHours = resolvedHours,
                            checkIntervalMinutes = resolvedMinutes,
                            channel = ch ?: fetchResponse.config.channel,
                        ),
                    ),
                )
            }

            store.handleServerUpdateCapabilityChanged(true)
            awaitCondition { store.serverUpdateState.info != null }
            assertFalse(store.hasServerUpdateAvailable)
            assertEquals(30, store.serverUpdateState.info?.config?.effectiveIntervalMinutes)

            store.saveServerUpdateConfig(checkIntervalMinutes = 15)
            awaitCondition { store.serverUpdateState.info?.config?.effectiveIntervalMinutes == 15 }
            assertEquals(listOf<Any?>(null, null, 15, null), savedArgs)
            assertEquals(15, store.serverUpdateState.info?.config?.checkIntervalMinutes)
            assertEquals("15 分钟", formatBridgeUpdateInterval(15))

            // Opening settings refreshes info even when info is already loaded, surfacing CI Nightly updates
            fetchResponse = sampleUpdateInfo(
                hasUpdate = true,
                deploymentMode = BridgeDeploymentMode.PREBUILT_BUNDLE,
                sourceType = BridgeUpdateSourceType.NIGHTLY,
                targetVersion = "2.27.0",
                targetSha = "cccc3333dddd4444",
                runNumber = 42,
                bundleUrl = "https://github.com/7yunluo/Hikaria-Bifrost/releases/download/nightly/bundle.tar.gz",
                bundleSha256 = "0".repeat(64),
                checkIntervalHours = 1,
                checkIntervalMinutes = 15,
            )
            store.refreshServerUpdateInfo()
            awaitCondition { store.serverUpdateState.info?.check?.sourceType == BridgeUpdateSourceType.NIGHTLY }

            val info = store.serverUpdateState.info
            assertNotNull(info)
            assertTrue(store.hasServerUpdateAvailable)
            assertEquals(BridgeDeploymentMode.PREBUILT_BUNDLE, info?.deployment?.mode)
            assertEquals(BridgeUpdateSourceType.NIGHTLY, info?.check?.sourceType)
            assertEquals("CI Nightly", info?.check?.sourceType?.label)
            assertEquals(42, info?.check?.runNumber)
            assertEquals("#42 · v2.27.0 (cccc333)", info?.check?.targetDisplayLabel)
            assertTrue(store.serverUpdateState.statusSummaryText.contains("#42 · v2.27.0 (cccc333)"))
            assertTrue(info?.canApplyNow == true)
        } finally {
            store.close()
        }
    }

    @Test
    fun updateStateSurvivesTransientDisconnectAndReconcilesSuccessOnReconnect() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            var fetchResponse = sampleUpdateInfo(hasUpdate = true)
            store.serverUpdateFetchOverride = { Result.success(fetchResponse) }
            store.serverUpdateApplyOverride = { _, _ ->
                Result.success(
                    BridgeServerUpdateApplyResult(
                        updateId = "upd-100",
                        info = sampleUpdateInfo(
                            hasUpdate = true,
                            phase = BridgeUpdatePhase.RESTARTING,
                            active = true,
                            updateId = "upd-100",
                        ),
                    ),
                )
            }

            store.handleServerUpdateCapabilityChanged(true)
            awaitCondition { store.serverUpdateState.info != null }
            assertTrue(store.hasServerUpdateAvailable)

            store.applyServerUpdate(targetCommitSha = "cccc3333dddd4444", targetVersion = "2.27.0")
            awaitCondition { store.serverUpdateState.info?.job?.phase == BridgeUpdatePhase.RESTARTING }
            assertTrue(store.serverUpdateState.isUpdateInFlight)
            assertTrue(store.serverUpdateState.shouldPauseEndpointOptimization)
            assertFalse(store.hasServerUpdateAvailable)

            // Transient disconnect while Bifröst restarts MUST preserve update state
            store.handleServerUpdateDisconnected()
            assertTrue(store.serverUpdateState.isAwaitingReconnectAfterRestart)
            assertTrue(store.serverUpdateState.isUpdateInFlight)
            assertTrue(store.serverUpdateState.shouldPauseEndpointOptimization)
            assertNotNull(store.serverUpdateState.info)

            // Server reconnects on the upgraded version
            fetchResponse = sampleUpdateInfo(
                hasUpdate = false,
                phase = BridgeUpdatePhase.SUCCEEDED,
                active = false,
                currentVersion = "2.27.0",
                currentSha = "cccc3333dddd4444",
                updateId = "upd-100",
                logAvailable = true,
            )
            store.handleServerUpdateCapabilityChanged(true)
            awaitCondition { !store.serverUpdateState.isAwaitingReconnectAfterRestart }

            assertEquals(BridgeUpdatePhase.SUCCEEDED, store.serverUpdateState.info?.job?.phase)
            assertEquals("2.27.0", store.serverUpdateState.info?.current?.version)
            assertFalse(store.serverUpdateState.shouldPauseEndpointOptimization)
            assertTrue(store.serverUpdateState.lastActionNotice.contains("v2.27.0"))
        } finally {
            store.close()
        }
    }

    @Test
    fun updateReconcilesAutomaticRollbackAndLoadsLog() = runBlocking {
        val store = AppStore(mainDispatcher = { it() })
        try {
            var fetchResponse = sampleUpdateInfo(hasUpdate = true)
            store.serverUpdateFetchOverride = { Result.success(fetchResponse) }
            store.serverUpdateApplyOverride = { _, _ ->
                Result.success(
                    BridgeServerUpdateApplyResult(
                        updateId = "upd-rollback",
                        info = sampleUpdateInfo(
                            hasUpdate = true,
                            phase = BridgeUpdatePhase.RESTARTING,
                            active = true,
                            updateId = "upd-rollback",
                        ),
                    ),
                )
            }
            store.serverUpdateLogOverride = { id, maxLines ->
                Result.success(BridgeServerUpdateLog(updateId = id.orEmpty(), log = "line1 ($maxLines)\nrollback ok"))
            }

            store.handleServerUpdateCapabilityChanged(true)
            awaitCondition { store.serverUpdateState.info != null }

            store.applyServerUpdate()
            awaitCondition { store.serverUpdateState.isUpdateInFlight }
            store.handleServerUpdateDisconnected()
            assertTrue(store.serverUpdateState.isAwaitingReconnectAfterRestart)

            fetchResponse = sampleUpdateInfo(
                hasUpdate = true,
                phase = BridgeUpdatePhase.ROLLED_BACK,
                active = false,
                error = "new process failed /ping health check",
                rollbackSucceeded = true,
                logAvailable = true,
                updateId = "upd-rollback",
            )
            store.handleServerUpdateCapabilityChanged(true)
            awaitCondition { store.serverUpdateState.info?.job?.phase == BridgeUpdatePhase.ROLLED_BACK }

            assertFalse(store.serverUpdateState.isAwaitingReconnectAfterRestart)
            assertTrue(store.serverUpdateState.lastActionNotice.contains("回滚"))
            val logRes = store.fetchServerUpdateLog(updateId = "upd-rollback", maxLines = 120)
            assertTrue(logRes.isSuccess)
            assertEquals("upd-rollback", logRes.getOrThrow().updateId)
            assertTrue(logRes.getOrThrow().log.contains("rollback ok"))
        } finally {
            store.close()
        }
    }

    @Test
    fun endpointOptimizationAndFailoverPauseDuringRestartAndResumeAfterTimeout() = runBlocking {
        val wan = "https://wan.example.com"
        val lan = "http://192.168.1.10:6789"
        val key = "a".repeat(64)
        var nowMs = 5_000_000L
        var currentResults = mapOf(
            wan to BridgePingResult(true, 40L, "ok"),
            lan to BridgePingResult(true, 80L, "ok"),
        )
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.endpointClockMs = { nowMs }
            store.serverUpdateClockMs = { nowMs }
            store.serverUpdateReconnectTickIntervalMs = 20L
            store.serverUpdateReconnectTimeoutMs = 1_000L
            store.endpointMonitorForegroundIntervalMs = 60_000L
            store.endpointMonitorBackgroundIntervalMs = 60_000L
            store.endpointProbeOverride = { urls ->
                urls.associateWith { currentResults[it] ?: BridgePingResult(false, 0L, "miss") }
            }
            store.endpointConnectHandlerForTest = {}
            store.updateBridgeEndpoints(listOf(wan, lan), pinnedServerUrl = "", privateKey = key, autoConnect = true)
            awaitCondition { store.activeEndpoint == wan }
            store.bridgeConnectedOverrideForTest = true
            store.setSessionStateForTest(
                BridgeSessionState.Connected(
                    account = OnlineAccountInfo(uin = 10001L, nick = "Test"),
                    bridgeVersion = "2.26.10",
                    protocolVersion = "2.26.10",
                ),
            )

            // Enter active restarting + disconnected update state
            store.handleServerUpdateStatusPush(
                sampleUpdateInfo(
                    hasUpdate = true,
                    phase = BridgeUpdatePhase.RESTARTING,
                    active = true,
                    updateId = "upd-pause",
                ),
            )
            store.handleServerUpdateDisconnected()
            assertTrue(store.serverUpdateState.isAwaitingReconnectAfterRestart)
            assertTrue(store.serverUpdateState.shouldPauseEndpointOptimization)

            // Even if WAN is unreachable and LAN is fast, auto-switch and failover are paused
            currentResults = mapOf(
                wan to BridgePingResult(false, 0L, "restarting"),
                lan to BridgePingResult(true, 4L, "ok"),
            )
            assertFalse(store.reevaluateBridgeEndpoint(force = false, aggressive = false))
            assertEquals(wan, store.activeEndpoint)

            store.handleBridgeReconnecting(attempt = 5)
            assertEquals(wan, store.activeEndpoint)

            // Once reconnect wait times out, endpoint optimization may resume
            nowMs += 2_000L
            awaitCondition { store.serverUpdateState.reconnectTimedOut }
            assertFalse(store.serverUpdateState.shouldPauseEndpointOptimization)

            assertTrue(store.reevaluateBridgeEndpoint(force = true, aggressive = true))
            assertEquals(lan, store.activeEndpoint)
        } finally {
            store.close()
        }
    }

    @Test
    fun explicitDisconnectBridgeResetsServerUpdateState() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.handleServerUpdateStatusPush(
                sampleUpdateInfo(
                    hasUpdate = true,
                    phase = BridgeUpdatePhase.RESTARTING,
                    active = true,
                    updateId = "upd-reset",
                ),
            )
            store.handleServerUpdateDisconnected()
            assertTrue(store.serverUpdateState.isAwaitingReconnectAfterRestart)
            assertNotNull(store.serverUpdateState.info)

            store.disconnectBridge()
            assertFalse(store.supportsServerUpdate)
            assertFalse(store.serverUpdateState.isAwaitingReconnectAfterRestart)
            assertNull(store.serverUpdateState.info)
        } finally {
            store.close()
        }
    }

    @Test
    fun disconnectBridgeDuringInFlightRpcDoesNotClobberStateOrLeaveTransientError() = runBlocking {
        val queuedMain = java.util.concurrent.ConcurrentLinkedQueue<() -> Unit>()
        val store = AppStore(mainDispatcher = { block -> queuedMain.add(block) })
        fun drainMain() {
            while (true) {
                val next = queuedMain.poll() ?: break
                next()
            }
        }
        try {
            val checkStarted = CompletableDeferred<Unit>()
            val checkRelease = CompletableDeferred<Result<BridgeServerUpdateInfo>>()
            val applyStarted = CompletableDeferred<Unit>()
            val applyRelease = CompletableDeferred<Result<BridgeServerUpdateApplyResult>>()
            store.serverUpdateCheckOverride = {
                checkStarted.complete(Unit)
                checkRelease.await()
            }
            store.serverUpdateApplyOverride = { _, _ ->
                applyStarted.complete(Unit)
                applyRelease.await()
            }

            store.checkServerUpdate(force = true)
            drainMain()
            checkStarted.await()

            store.applyServerUpdate()
            drainMain()
            applyStarted.await()

            // Complete both overrides so their onMain callbacks are queued, then disconnect BEFORE draining!
            checkRelease.complete(Result.failure(IllegalStateException("late check error")))
            applyRelease.complete(Result.failure(IllegalStateException("late apply error")))
            awaitCondition { queuedMain.size >= 2 }

            store.disconnectBridge()
            drainMain()

            assertFalse(store.supportsServerUpdate)
            assertNull(store.serverUpdateState.info)
            assertEquals("", store.serverUpdateState.transientError)
            assertFalse(store.serverUpdateState.isChecking)
            assertFalse(store.serverUpdateState.isTriggeringApply)
        } finally {
            store.close()
        }
    }

    @Test
    fun rapidConfigSaveAndDuplicateReconnectRefreshDiscardStaleCallbacks() = runBlocking {
        val queuedMain = java.util.concurrent.ConcurrentLinkedQueue<() -> Unit>()
        val store = AppStore(mainDispatcher = { block -> queuedMain.add(block) })
        fun drainMain() {
            while (true) {
                val next = queuedMain.poll() ?: break
                next()
            }
        }
        try {
            val fetchCalls = AtomicInteger(0)
            val fetchGate = CompletableDeferred<Result<BridgeServerUpdateInfo>>()
            store.serverUpdateFetchOverride = {
                fetchCalls.incrementAndGet()
                fetchGate.await()
            }

            // Two rapid reconnect refreshes must not cancel/duplicate the in-flight reconnect fetch
            store.refreshServerUpdateInfo(isReconnect = true)
            store.refreshServerUpdateInfo(isReconnect = true)
            drainMain()
            awaitCondition { fetchCalls.get() == 1 }
            fetchGate.complete(Result.success(sampleUpdateInfo(checkIntervalHours = 6)))
            awaitCondition { queuedMain.isNotEmpty() }
            drainMain()
            assertEquals(1, fetchCalls.get())
            assertEquals(6, store.serverUpdateState.info?.config?.checkIntervalHours)

            // Superseded saveServerUpdateConfig callback arriving late must not overwrite newer save
            val save1Started = CompletableDeferred<Unit>()
            val save1Gate = CompletableDeferred<Result<BridgeServerUpdateInfo>>()
            val save2Gate = CompletableDeferred<Result<BridgeServerUpdateInfo>>()
            val saveCalls = AtomicInteger(0)
            store.serverUpdateConfigOverride = { _, _, _, _ ->
                if (saveCalls.incrementAndGet() == 1) {
                    save1Started.complete(Unit)
                    save1Gate.await()
                } else {
                    save2Gate.await()
                }
            }

            store.saveServerUpdateConfig(checkIntervalHours = 12)
            drainMain()
            save1Started.await()

            // Supersede with 24h before call 1 finishes
            store.saveServerUpdateConfig(checkIntervalHours = 24)
            drainMain()

            save2Gate.complete(Result.success(sampleUpdateInfo(checkIntervalHours = 24)))
            awaitCondition {
                drainMain()
                store.serverUpdateState.info?.config?.checkIntervalHours == 24
            }

            // Late completion of superseded call 1 (12h) must be ignored
            save1Gate.complete(Result.success(sampleUpdateInfo(checkIntervalHours = 12)))
            Thread.sleep(50L)
            drainMain()
            assertEquals(24, store.serverUpdateState.info?.config?.checkIntervalHours)
        } finally {
            store.close()
        }
    }

    @Test
    fun inFlightEndpointProbeDoesNotMutateLatenciesOrSwitchAfterUpdateStarts() = runBlocking {
        val wan = "https://wan.example.com"
        val lan = "http://192.168.1.10:6789"
        val key = "b".repeat(64)
        val probeStarted = CompletableDeferred<Unit>()
        val probeRelease = CompletableDeferred<Map<String, BridgePingResult>>()
        val probeCount = AtomicInteger(0)

        val store = AppStore(mainDispatcher = { it() })
        try {
            store.endpointMonitorForegroundIntervalMs = 60_000L
            store.endpointMonitorBackgroundIntervalMs = 60_000L
            store.endpointProbeOverride = { urls ->
                if (probeCount.incrementAndGet() == 1) {
                    mapOf(
                        wan to BridgePingResult(true, 40L, "ok"),
                        lan to BridgePingResult(true, 80L, "ok"),
                    )
                } else {
                    probeStarted.complete(Unit)
                    probeRelease.await()
                }
            }
            store.endpointConnectHandlerForTest = {}
            store.updateBridgeEndpoints(listOf(wan, lan), pinnedServerUrl = "", privateKey = key, autoConnect = true)
            awaitCondition { store.activeEndpoint == wan }
            store.bridgeConnectedOverrideForTest = true
            val initialLatencies = store.endpointLatencies

            val evalDeferred = async { store.reevaluateBridgeEndpoint(force = false, aggressive = false) }
            probeStarted.await()

            // Server update begins while endpoint probe is already in flight
            store.handleServerUpdateStatusPush(
                sampleUpdateInfo(
                    hasUpdate = true,
                    phase = BridgeUpdatePhase.RESTARTING,
                    active = true,
                    updateId = "upd-inflight-probe",
                ),
            )
            assertTrue(store.serverUpdateState.shouldPauseEndpointOptimization)

            probeRelease.complete(
                mapOf(
                    wan to BridgePingResult(false, 0L, "restarting"),
                    lan to BridgePingResult(true, 4L, "ok"),
                ),
            )
            assertFalse(evalDeferred.await())
            assertEquals(wan, store.activeEndpoint)
            assertEquals(initialLatencies, store.endpointLatencies)
            assertFalse(wan in store.endpointUnreachable)
        } finally {
            store.close()
        }
    }
}
