// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.BridgeUpdateCodec
import im.yunluo7.hikaria.data.BridgeUpdateTracker
import im.yunluo7.hikaria.model.BridgeCurrentVersionInfo
import im.yunluo7.hikaria.model.BridgeDeploymentInfo
import im.yunluo7.hikaria.model.BridgeDeploymentMode
import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.BridgeServerUpdateApplyResult
import im.yunluo7.hikaria.model.BridgeServerUpdateInfo
import im.yunluo7.hikaria.model.BridgeServerUpdateLog
import im.yunluo7.hikaria.model.BridgeServerUpdateUiState
import im.yunluo7.hikaria.model.BridgeSupervisorType
import im.yunluo7.hikaria.model.BridgeUpdateChannel
import im.yunluo7.hikaria.model.BridgeUpdateCheckResult
import im.yunluo7.hikaria.model.BridgeUpdateCommitItem
import im.yunluo7.hikaria.model.BridgeUpdateConfig
import im.yunluo7.hikaria.model.BridgeUpdateJobState
import im.yunluo7.hikaria.model.BridgeUpdatePhase
import im.yunluo7.hikaria.model.BridgeUpdateSourceType
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.formatBridgeUpdateInterval
import im.yunluo7.hikaria.model.formatBridgeVersionLabel
import im.yunluo7.hikaria.protocol.BridgeCallbacks
import im.yunluo7.hikaria.protocol.BridgeClient
import io.socket.client.Ack
import io.socket.client.IO
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeUpdateTest {

    private fun noopCallbacks(): BridgeCallbacks = object : BridgeCallbacks {
        override fun onConnecting() = Unit
        override fun onAuthenticating(protocolVersion: String) = Unit
        override fun onNeedSetup(savedForm: BridgeLoginForm) = Unit
        override fun onQrCodeReceived(dataUri: String) = Unit
        override fun onSliderCaptcha(url: String) = Unit
        override fun onDeviceVerify(url: String, deviceJson: String) = Unit
        override fun onSmsVerifyRequired(phone: String, url: String) = Unit
        override fun onLoginError(message: String) = Unit
        override fun onOnlineData(
            account: OnlineAccountInfo,
            bridgeVersion: String,
            protocolVersion: String,
            searchCursor: Boolean,
            historyCursor: Boolean,
        ) = Unit
        override fun onSetAllRooms(rooms: List<Room>) = Unit
        override fun onUpdateRoom(room: Room, markRead: Boolean) = Unit
        override fun onSetAllChatGroups(groups: List<ChatGroup>) = Unit
        override fun onAddMessage(roomId: Long, message: Message) = Unit
        override fun onSetMessages(roomId: Long, messages: List<Message>) = Unit
        override fun onDeleteMessage(messageId: String) = Unit
        override fun onRenewMessage(roomId: Long, messageId: String, partialObj: JSONObject) = Unit
        override fun onRenewMessageUrl(messageId: String, url: String) = Unit
        override fun onSyncRead(roomId: Long) = Unit
        override fun onOnlineStateChanged(online: Boolean, offlineReason: String?) = Unit
        override fun onServerNotice(text: String, isError: Boolean) = Unit
        override fun onAuthFailed(reason: String) = Unit
        override fun onConnectionError(reason: String) = Unit
        override fun onDisconnected() = Unit
    }

    private fun sampleUpdateInfoJson(
        phase: String = "idle",
        active: Boolean = false,
        hasUpdate: Boolean = true,
        canSelfUpdate: Boolean = true,
        commitSha: String = "f594207b9d8af81fcafa462b3b157d16646f1b80",
        latestSha: String = "a1b2c3d4e5f60718293a4b5c6d7e8f9012345678",
        bootId: String = "boot-001",
    ): JSONObject = JSONObject().apply {
        put(
            "current",
            JSONObject().apply {
                put("version", "2.26.10")
                put("protocolVersion", "2.26.10")
                put("commitSha", commitSha)
                put("shortSha", commitSha.take(7))
                put("branch", "develop")
                put("buildTime", "2026-04-01T10:00:00Z")
                put("bootId", bootId)
            },
        )
        put(
            "deployment",
            JSONObject().apply {
                put("mode", "git_source")
                put("modeLabel", "Git 源码部署 (systemd)")
                put("supervisor", "systemd_user")
                put("supervisorUnit", "bifrost.service")
                put("canSelfUpdate", canSelfUpdate)
                put("cantUpdateReason", if (canSelfUpdate) "" else "工作区存在未提交改动")
                put("manualUpdateHint", "git pull && pnpm build")
                put("repo", "7yunluo/Hikaria-Bifrost")
                put("platform", "linux/x64")
                put("nodeVersion", "v24.1.0")
            },
        )
        put(
            "config",
            JSONObject().apply {
                put("autoCheckEnabled", true)
                put("checkIntervalHours", 6)
                put("channel", "auto")
                put("allowRemoteApply", true)
            },
        )
        put(
            "check",
            JSONObject().apply {
                put("checking", false)
                put("lastCheckedAt", "2026-04-02T08:30:00Z")
                put("hasUpdate", hasUpdate)
                put("sourceType", "branch")
                put("latestVersion", "2.26.11")
                put("latestCommitSha", latestSha)
                put("latestShortSha", latestSha.take(7))
                put("latestBranch", "develop")
                put("publishedAt", "2026-04-02T08:00:00Z")
                put("releaseUrl", "https://github.com/7yunluo/Hikaria-Bifrost/commit/$latestSha")
                put("releaseNotes", "Bug fixes and stability improvements")
                put(
                    "commits",
                    JSONArray().put(
                        JSONObject().apply {
                            put("sha", latestSha)
                            put("shortSha", latestSha.take(7))
                            put("message", "feat(update): add transactional updater\n\ndetails")
                            put("author", "7yunluo")
                            put("date", "2026-04-02T08:00:00Z")
                            put("url", "https://github.com/7yunluo/Hikaria-Bifrost/commit/$latestSha")
                        },
                    ),
                )
                put("aheadBy", 3)
                put("migrationWarning", "检测到新的 SQLite 迁移脚本 v28")
                put("error", "")
            },
        )
        put(
            "job",
            JSONObject().apply {
                put("updateId", "upd-20260402-01")
                put("active", active)
                put("phase", phase)
                put("progress", if (active) 45 else 0)
                put("message", if (active) "正在隔离环境构建…" else "")
                put("targetVersion", "2.26.11")
                put("targetCommitSha", latestSha)
                put("previousVersion", "2.26.10")
                put("previousCommitSha", commitSha)
                put("startedAt", 1775118600000L)
                put("finishedAt", 0L)
                put("error", "")
                put("rollbackSucceeded", JSONObject.NULL)
                put("logAvailable", true)
            },
        )
    }

    @Test
    fun codecParsesCompleteCanonicalPayloadAndHelpers() {
        val raw = sampleUpdateInfoJson(phase = "staging_build", active = true)
        val info = BridgeUpdateCodec.parseUpdateInfo(raw)
        assertNotNull(info)
        info!!

        assertEquals("2.26.10", info.current.version)
        assertEquals("f594207", info.current.effectiveShortSha)
        assertEquals("v2.26.10 (f594207)", info.current.displayLabel)
        assertEquals("boot-001", info.current.bootId)

        assertEquals(BridgeDeploymentMode.GIT_SOURCE, info.deployment.mode)
        assertEquals("Git 源码部署 (systemd)", info.deployment.effectiveModeLabel)
        assertEquals(BridgeSupervisorType.SYSTEMD_USER, info.deployment.supervisor)
        assertEquals("systemd (用户服务) · bifrost.service", info.deployment.supervisorDisplayLabel)
        assertTrue(info.deployment.canSelfUpdate)

        assertEquals(true, info.config.autoCheckEnabled)
        assertEquals(6, info.config.checkIntervalHours)
        assertEquals(360, info.config.checkIntervalMinutes)
        assertEquals(360, info.config.effectiveIntervalMinutes)
        assertEquals(BridgeUpdateChannel.AUTO, info.config.channel)
        assertTrue(info.config.allowRemoteApply)

        assertTrue(info.check.hasUpdate)
        assertEquals(BridgeUpdateSourceType.BRANCH, info.check.sourceType)
        assertEquals("v2.26.11 (a1b2c3d)", info.check.targetDisplayLabel)
        assertTrue(info.check.lastCheckedAt > 0L)
        assertTrue(info.check.publishedAtMs > 0L)
        assertEquals(3, info.check.aheadBy)
        assertEquals("检测到新的 SQLite 迁移脚本 v28", info.check.migrationWarning)
        assertEquals(1, info.check.commits.size)
        assertEquals("feat(update): add transactional updater", info.check.commits.first().titleLine)
        assertEquals("a1b2c3d", info.check.commits.first().effectiveShortSha)

        assertEquals(BridgeUpdatePhase.STAGING_BUILD, info.job.phase)
        assertTrue(info.job.isInProgress)
        assertFalse(info.job.isRestartWindow)
        assertEquals(0.45f, info.job.progressFraction!!, 0.001f)
        assertNull(info.job.rollbackSucceeded)
        assertTrue(info.job.logAvailable)
        assertFalse("Cannot apply while a job is already in progress", info.canApplyNow)
    }

    @Test
    fun codecHandlesPartialMissingUnknownEnumsAndUnsafeUrlsGracefully() {
        val raw = JSONObject().apply {
            put(
                "current",
                JSONObject().apply {
                    put("version", JSONObject.NULL)
                    put("commitSha", "1234567890abcdef")
                },
            )
            put(
                "deployment",
                JSONObject().apply {
                    put("mode", "future_k8s_mode")
                    put("supervisor", "future_supervisor")
                    put("canSelfUpdate", false)
                },
            )
            put(
                "config",
                JSONObject().apply {
                    put("checkIntervalHours", 9999)
                    put("channel", "nightly_unknown")
                    put("allowRemoteApply", false)
                },
            )
            put(
                "check",
                JSONObject().apply {
                    put("lastCheckedAt", 1775118600L) // epoch seconds
                    put("sourceType", "future_source")
                    put("releaseUrl", "javascript:alert(1)")
                    put("migrationWarning", true)
                    put(
                        "commits",
                        JSONArray().put(
                            JSONObject().apply {
                                put("sha", "abcdef1234567")
                                put("message", "fix: something")
                                put("url", "file:///etc/passwd")
                            },
                        ),
                    )
                },
            )
            put(
                "job",
                JSONObject().apply {
                    put("phase", "mystery_phase")
                    put("progress", 250)
                    put("rollbackSucceeded", "true")
                },
            )
        }

        val info = BridgeUpdateCodec.parseUpdateInfo(raw)!!
        assertEquals("", info.current.version)
        assertEquals("1234567", info.current.effectiveShortSha)
        assertEquals("1234567", info.current.displayLabel)
        assertEquals(BridgeDeploymentMode.UNKNOWN, info.deployment.mode)
        assertEquals(BridgeSupervisorType.UNKNOWN, info.deployment.supervisor)
        assertEquals(168, info.config.checkIntervalHours)
        assertEquals(BridgeUpdateChannel.AUTO, info.config.channel)
        assertEquals(1775118600_000L, info.check.lastCheckedAt)
        assertEquals(BridgeUpdateSourceType.NONE, info.check.sourceType)
        assertEquals("", info.check.releaseUrl)
        assertTrue(info.check.migrationWarning.isNotBlank())
        assertEquals("", info.check.commits.first().url)
        assertEquals(BridgeUpdatePhase.IDLE, info.job.phase)
        assertEquals(100, info.job.progress)
        assertEquals(true, info.job.rollbackSucceeded)
        assertTrue(info.effectiveCantUpdateReason.isNotBlank())
        assertEquals("v1.0.0", formatBridgeVersionLabel("v1.0.0", ""))
        assertEquals("v2.26.10 (f594207)", formatBridgeVersionLabel("2.26.10", "f594207"))
        assertEquals("v2.26.10 (f594207)", formatBridgeVersionLabel("v2.26.10", "f594207"))
        assertEquals("develop@a1b2c3d", formatBridgeVersionLabel("develop@a1b2c3d", "a1b2c3d"))
        assertEquals("develop@a1b2c3d4e5", formatBridgeVersionLabel("develop@a1b2c3d4e5", "a1b2c3d"))
        assertEquals("develop@a1b2c3d", formatBridgeVersionLabel("develop@a1b2c3d", ""))
        assertEquals("develop (a1b2c3d)", formatBridgeVersionLabel("develop", "a1b2c3d"))
        assertEquals("a1b2c3d", formatBridgeVersionLabel("a1b2c3d", "a1b2c3d"))
        assertEquals("a1b2c3d", formatBridgeVersionLabel("", "a1b2c3d"))
    }

    @Test
    fun trackerDoesNotEmitStaleLastActionNoticeOnColdLaunch() {
        val oldSucceededInfo = BridgeUpdateCodec.parseUpdateInfo(
            sampleUpdateInfoJson(phase = "succeeded", active = false, hasUpdate = false),
        )!!
        val oldRolledBackInfo = BridgeUpdateCodec.parseUpdateInfo(
            sampleUpdateInfoJson(phase = "rolled_back", active = false, hasUpdate = true).apply {
                getJSONObject("job").put("error", "old error").put("rollbackSucceeded", true)
            },
        )!!

        // Cold launch via onInfoLoaded -> must NOT fire stale notice
        val coldLoadedTracker = BridgeUpdateTracker()
        coldLoadedTracker.onCapabilityChanged(true)
        val coldLoadedState = coldLoadedTracker.onInfoLoaded(oldSucceededInfo)
        assertEquals("", coldLoadedState.lastActionNotice)
        assertEquals(BridgeUpdatePhase.SUCCEEDED, coldLoadedState.info?.job?.phase)

        // Cold launch via onReconnected (as called on initial capability handshake) -> must NOT fire stale notice
        val coldReconnectTracker = BridgeUpdateTracker()
        coldReconnectTracker.onCapabilityChanged(true)
        val coldReconnectState = coldReconnectTracker.onReconnected(supported = true, freshInfo = oldRolledBackInfo)
        assertEquals("", coldReconnectState.lastActionNotice)
        assertEquals(BridgeUpdatePhase.ROLLED_BACK, coldReconnectState.info?.job?.phase)

        // Subsequent transition to a new terminal updateId DOES emit notice
        val newFailedInfo = BridgeUpdateCodec.parseUpdateInfo(
            sampleUpdateInfoJson(phase = "failed", active = false, hasUpdate = true).apply {
                getJSONObject("job").put("updateId", "upd-new-02").put("error", "preflight failed")
            },
        )!!
        val transitioned = coldReconnectTracker.onServerPushStatus(newFailedInfo)
        assertTrue(transitioned.lastActionNotice.contains("preflight failed"))
    }

    @Test
    fun codecParsesEnvelopesAndBuildsClampedRequestPayloads() {
        val okInfo = BridgeUpdateCodec.parseInfoEnvelope(
            JSONObject().put("ok", true).put("info", sampleUpdateInfoJson()),
        )
        assertTrue(okInfo.isSuccess)
        assertTrue(okInfo.getOrThrow().canApplyNow)

        val errInfo = BridgeUpdateCodec.parseInfoEnvelope(
            JSONObject().put("ok", false).put("error", "GitHub rate limited"),
        )
        assertTrue(errInfo.isFailure)
        assertEquals("GitHub rate limited", errInfo.exceptionOrNull()?.message)

        val okApply = BridgeUpdateCodec.parseApplyEnvelope(
            JSONObject()
                .put("ok", true)
                .put("updateId", "upd-42")
                .put("info", sampleUpdateInfoJson(phase = "preflight", active = true)),
        )
        assertTrue(okApply.isSuccess)
        assertEquals("upd-42", okApply.getOrThrow().updateId)
        assertEquals(BridgeUpdatePhase.PREFLIGHT, okApply.getOrThrow().info?.job?.phase)

        val okLog = BridgeUpdateCodec.parseLogEnvelope(
            JSONObject().put("ok", true).put("updateId", "upd-42").put("log", "line1\nline2"),
        )
        assertTrue(okLog.isSuccess)
        assertEquals("upd-42", okLog.getOrThrow().updateId)
        assertEquals("line1\nline2", okLog.getOrThrow().log)

        val cfgPayload = BridgeUpdateCodec.buildUpdateConfigPayload(
            autoCheckEnabled = false,
            checkIntervalHours = 0,
            channel = BridgeUpdateChannel.BRANCH,
        )
        assertEquals(false, cfgPayload.getBoolean("autoCheckEnabled"))
        assertEquals(1, cfgPayload.getInt("checkIntervalHours"))
        assertEquals("branch", cfgPayload.getString("channel"))

        val logPayload = BridgeUpdateCodec.buildGetLogPayload(updateId = "  upd-42  ", maxLines = 99999)
        assertEquals("upd-42", logPayload.getString("updateId"))
        assertEquals(2000, logPayload.getInt("maxLines"))
    }

    @Test
    fun trackerPreservesStateAcrossRestartAndReconcilesSucceededOutcome() {
        var nowMs = 1_000_000L
        val tracker = BridgeUpdateTracker(clock = { nowMs })

        // 1) Initial load with available update
        tracker.onCapabilityChanged(true)
        val initialInfo = BridgeUpdateCodec.parseUpdateInfo(sampleUpdateInfoJson(hasUpdate = true))!!
        tracker.onInfoLoaded(initialInfo)
        assertTrue(tracker.hasAvailableUpdate)
        assertFalse(tracker.shouldPauseEndpointOptimization)

        // 2) User triggers apply
        tracker.onApplyStarted()
        assertTrue(tracker.isUpdateInFlight)
        assertTrue(tracker.shouldPauseEndpointOptimization)
        assertFalse(tracker.hasAvailableUpdate)

        val restartingInfo = BridgeUpdateCodec.parseUpdateInfo(
            sampleUpdateInfoJson(phase = "restarting", active = true),
        )!!
        tracker.onApplyAccepted(BridgeServerUpdateApplyResult(updateId = "upd-20260402-01", info = restartingInfo))
        assertTrue(tracker.state.info?.job?.isRestartWindow == true)
        assertTrue(tracker.shouldPauseEndpointOptimization)

        // 3) Server shuts down for cutover -> Socket.IO disconnects
        nowMs += 3_000L
        val disconnectedState = tracker.onDisconnected(nowMs)
        assertTrue("Update info must be preserved across restart disconnect", disconnectedState.info != null)
        assertTrue(disconnectedState.isAwaitingReconnectAfterRestart)
        assertEquals(nowMs, disconnectedState.disconnectDuringUpdateSinceMs)
        assertTrue(disconnectedState.isUpdateInFlight)
        assertTrue(disconnectedState.shouldPauseEndpointOptimization)
        assertFalse(disconnectedState.reconnectTimedOut)

        // 4) Server boots new version and client reconnects
        nowMs += 8_000L
        val succeededInfo = BridgeUpdateCodec.parseUpdateInfo(
            sampleUpdateInfoJson(
                phase = "succeeded",
                active = false,
                hasUpdate = false,
                commitSha = "a1b2c3d4e5f60718293a4b5c6d7e8f9012345678",
                bootId = "boot-002",
            ).apply {
                getJSONObject("current").put("version", "2.26.11")
            },
        )!!
        val finalState = tracker.onReconnected(supported = true, freshInfo = succeededInfo)
        assertTrue(finalState.supported)
        assertFalse(finalState.isAwaitingReconnectAfterRestart)
        assertFalse(finalState.isUpdateInFlight)
        assertFalse(finalState.shouldPauseEndpointOptimization)
        assertFalse(finalState.hasAvailableUpdate)
        assertEquals(BridgeUpdatePhase.SUCCEEDED, finalState.info?.job?.phase)
        assertTrue(finalState.lastActionNotice.contains("v2.26.11"))
    }

    @Test
    fun trackerReconcilesAutomaticRollbackAfterFailedRestart() {
        var nowMs = 2_000_000L
        val tracker = BridgeUpdateTracker(clock = { nowMs })
        tracker.onCapabilityChanged(true)

        val restartingInfo = BridgeUpdateCodec.parseUpdateInfo(
            sampleUpdateInfoJson(phase = "restarting", active = true),
        )!!
        tracker.onServerPushStatus(restartingInfo)
        tracker.onDisconnected(nowMs)
        assertTrue(tracker.state.isAwaitingReconnectAfterRestart)
        assertTrue(tracker.shouldPauseEndpointOptimization)

        // Watchdog rolled back to working previous version
        nowMs += 25_000L
        val rolledBackJson = sampleUpdateInfoJson(
            phase = "rolled_back",
            active = false,
            hasUpdate = true,
            bootId = "boot-rollback-003",
        ).apply {
            getJSONObject("job").apply {
                put("error", "新版本健康检查超时")
                put("rollbackSucceeded", true)
            }
        }
        val rolledBackInfo = BridgeUpdateCodec.parseUpdateInfo(rolledBackJson)!!
        val state = tracker.onReconnected(supported = true, freshInfo = rolledBackInfo)

        assertFalse(state.isAwaitingReconnectAfterRestart)
        assertFalse(state.shouldPauseEndpointOptimization)
        assertEquals(BridgeUpdatePhase.ROLLED_BACK, state.info?.job?.phase)
        assertEquals(true, state.info?.job?.rollbackSucceeded)
        assertTrue(state.lastActionNotice.contains("自动回滚"))
        assertTrue(state.lastActionNotice.contains("新版本健康检查超时"))
    }

    @Test
    fun trackerHandlesDisconnectRaceDuringApplyAndTimeoutWithLateRecovery() {
        var nowMs = 5_000_000L
        val tracker = BridgeUpdateTracker(clock = { nowMs })
        tracker.onCapabilityChanged(true)
        tracker.onInfoLoaded(BridgeUpdateCodec.parseUpdateInfo(sampleUpdateInfoJson())!!)

        // Apply triggered, server drops socket before ACK returns
        tracker.onApplyStarted()
        tracker.onDisconnected(nowMs)
        val afterRace = tracker.onApplyFailed("与 Bifröst 的连接已断开")
        assertTrue(afterRace.isAwaitingReconnectAfterRestart)
        assertEquals("", afterRace.transientError)
        assertTrue(afterRace.shouldPauseEndpointOptimization)

        // Before 120s timeout: still paused
        nowMs += BridgeUpdateTracker.DEFAULT_RECONNECT_TIMEOUT_MS - 1_000L
        val beforeTimeout = tracker.onReconnectWaitTick(nowMs)
        assertFalse(beforeTimeout.reconnectTimedOut)
        assertTrue(beforeTimeout.shouldPauseEndpointOptimization)

        // At 120s timeout: flag timeout and unpause endpoint optimization, but keep info visible
        nowMs += 1_000L
        val timedOut = tracker.onReconnectWaitTick(nowMs)
        assertTrue(timedOut.reconnectTimedOut)
        assertTrue(timedOut.isAwaitingReconnectAfterRestart)
        assertFalse(timedOut.shouldPauseEndpointOptimization)
        assertNotNull(timedOut.info)

        // Server recovers late -> reconciles cleanly
        nowMs += 15_000L
        val recoveredInfo = BridgeUpdateCodec.parseUpdateInfo(
            sampleUpdateInfoJson(phase = "succeeded", active = false, hasUpdate = false, bootId = "boot-late"),
        )!!
        val recovered = tracker.onReconnected(supported = true, freshInfo = recoveredInfo)
        assertFalse(recovered.reconnectTimedOut)
        assertFalse(recovered.isAwaitingReconnectAfterRestart)
        assertEquals(BridgeUpdatePhase.SUCCEEDED, recovered.info?.job?.phase)
    }

    @Test
    fun trackerClearsIdleStateOnDisconnectAndHandlesLegacyUnsupportedServer() {
        val tracker = BridgeUpdateTracker()
        tracker.onCapabilityChanged(true)
        tracker.onInfoLoaded(BridgeUpdateCodec.parseUpdateInfo(sampleUpdateInfoJson(hasUpdate = true))!!)
        assertTrue(tracker.hasAvailableUpdate)

        // Idle disconnect clears stale capability & info
        val disconnected = tracker.onDisconnected()
        assertFalse(disconnected.supported)
        assertNull(disconnected.info)
        assertFalse(disconnected.hasAvailableUpdate)
        assertFalse(disconnected.isAwaitingReconnectAfterRestart)

        // Legacy server without serverUpdate capability
        val legacy = tracker.onCapabilityChanged(false)
        assertFalse(legacy.supported)
        assertFalse(legacy.hasAvailableUpdate)
        assertTrue(legacy.statusSummaryText.contains("暂不支持"))
    }

    @Test
    fun bridgeClientServerUpdateRpcsEmitCanonicalEventsAndRespectGuards() = runBlocking {
        val client = BridgeClient(noopCallbacks())
        val socket = IO.socket("http://127.0.0.1:1")
        var fakeConnected = true
        val emittedEvents = mutableListOf<Pair<String, JSONObject>>()

        client.socketConnectedOverrideForTest = { fakeConnected }
        client.volatileEmitExecutorForTest = { it.run() }
        client.volatileEmitHookForTest = { _, event, args ->
            val payload = args.getOrNull(0) as JSONObject
            val ack = args.getOrNull(1) as Ack
            emittedEvents.add(event to payload)
            val response = when (event) {
                "serverUpdate:getInfo",
                "serverUpdate:check",
                "serverUpdate:updateConfig",
                -> JSONObject().put("ok", true).put("info", sampleUpdateInfoJson())

                "serverUpdate:apply" -> JSONObject()
                    .put("ok", true)
                    .put("updateId", "upd-99")
                    .put("info", sampleUpdateInfoJson(phase = "preflight", active = true))

                "serverUpdate:getLog" -> JSONObject()
                    .put("ok", true)
                    .put("updateId", "upd-99")
                    .put("log", "[watchdog] verified /ping ok")

                else -> JSONObject().put("ok", false).put("error", "unexpected event $event")
            }
            ack.call(response)
        }

        // Disconnected guard
        assertTrue(client.fetchServerUpdateInfo().isFailure)

        // Connected + authenticated, but serverUpdate capability = false
        client.setSocketAuthStateForTest(socket, isAuthed = true)
        client.setServerUpdateCapabilityForTest(false)
        assertFalse(client.supportsServerUpdate)
        val unsupported = client.checkServerUpdate(force = true)
        assertTrue(unsupported.isFailure)
        assertTrue(unsupported.exceptionOrNull()?.message.orEmpty().contains("暂不支持"))

        // Enable capability -> test all 5 canonical RPCs
        client.setServerUpdateCapabilityForTest(true)
        assertTrue(client.supportsServerUpdate)

        val infoRes = client.fetchServerUpdateInfo()
        assertTrue(infoRes.isSuccess)
        assertEquals("2.26.10", infoRes.getOrThrow().current.version)

        val checkRes = client.checkServerUpdate(force = false)
        assertTrue(checkRes.isSuccess)

        val configRes = client.saveServerUpdateConfig(
            autoCheckEnabled = false,
            checkIntervalHours = 12,
            channel = BridgeUpdateChannel.RELEASE,
        )
        assertTrue(configRes.isSuccess)

        val minuteConfigRes = client.saveServerUpdateConfig(
            checkIntervalMinutes = 15,
        )
        assertTrue(minuteConfigRes.isSuccess)

        val applyRes = client.applyServerUpdate(
            targetCommitSha = "a1b2c3d4e5f60718293a4b5c6d7e8f9012345678",
            targetVersion = "2.26.11",
        )
        assertTrue(applyRes.isSuccess)
        assertEquals("upd-99", applyRes.getOrThrow().updateId)

        val logRes = client.fetchServerUpdateLog(updateId = "upd-99", maxLines = 150)
        assertTrue(logRes.isSuccess)
        assertEquals("[watchdog] verified /ping ok", logRes.getOrThrow().log)

        assertEquals(
            listOf(
                "serverUpdate:getInfo",
                "serverUpdate:check",
                "serverUpdate:updateConfig",
                "serverUpdate:updateConfig",
                "serverUpdate:apply",
                "serverUpdate:getLog",
            ),
            emittedEvents.map { it.first },
        )
        assertEquals(false, emittedEvents[1].second.getBoolean("force"))
        assertEquals(false, emittedEvents[2].second.getBoolean("autoCheckEnabled"))
        assertEquals(12, emittedEvents[2].second.getInt("checkIntervalHours"))
        assertFalse(emittedEvents[2].second.has("checkIntervalMinutes"))
        assertEquals("release", emittedEvents[2].second.getString("channel"))
        assertEquals(15, emittedEvents[3].second.getInt("checkIntervalMinutes"))
        assertEquals(1, emittedEvents[3].second.getInt("checkIntervalHours"))
        assertEquals("2.26.11", emittedEvents[4].second.getString("targetVersion"))
        assertEquals(150, emittedEvents[5].second.getInt("maxLines"))

        // TOCTOU disconnect before EventThread runs must drop apply cleanly
        val queued = mutableListOf<Runnable>()
        var emitCount = 0
        client.volatileEmitExecutorForTest = { queued.add(it) }
        client.volatileEmitHookForTest = { _, _, _ -> emitCount++ }
        val toctouClient = BridgeClient(noopCallbacks()).apply {
            socketConnectedOverrideForTest = { fakeConnected }
            volatileEmitExecutorForTest = { runnable ->
                fakeConnected = false
                runnable.run()
            }
            volatileEmitHookForTest = { _, _, _ -> emitCount++ }
            setSocketAuthStateForTest(socket, isAuthed = true)
            setServerUpdateCapabilityForTest(true)
        }
        val dropped = toctouClient.applyServerUpdate(targetCommitSha = "a1b2c3d")
        assertTrue(dropped.isFailure)
        assertEquals(0, emitCount)
    }

    @Test
    fun nightlySourceRunNumberAndBundleFieldsParseAndFormatCleanly() {
        assertEquals("auto", BridgeUpdateChannel.AUTO.id)
        assertEquals("自动（每提交 CI 验证）", BridgeUpdateChannel.AUTO.label)
        assertEquals("nightly", BridgeUpdateSourceType.NIGHTLY.id)
        assertEquals("CI Nightly", BridgeUpdateSourceType.NIGHTLY.label)
        assertEquals(BridgeUpdateSourceType.NIGHTLY, BridgeUpdateSourceType.fromId("NIGHTLY"))

        val sha256Upper = "A1B2C3D4E5F60718293A4B5C6D7E8F901234567890ABCDEF1234567890ABCDEF"
        val bundleUrl =
            "https://github.com/7yunluo/Hikaria-Bifrost/releases/download/nightly/hikaria-bifrost-nightly-build.tar.gz"
        val raw = sampleUpdateInfoJson(hasUpdate = true).apply {
            getJSONObject("check").apply {
                put("sourceType", "nightly")
                put("latestVersion", "develop@a1b2c3d")
                put("runNumber", 42)
                put("bundleUrl", bundleUrl)
                put("bundleSha256", sha256Upper)
            }
        }
        val info = BridgeUpdateCodec.parseUpdateInfo(raw)!!
        assertEquals(BridgeUpdateSourceType.NIGHTLY, info.check.sourceType)
        assertEquals(42, info.check.runNumber)
        assertEquals(bundleUrl, info.check.bundleUrl)
        assertEquals(sha256Upper.lowercase(), info.check.bundleSha256)
        assertEquals("#42 · develop@a1b2c3d", info.check.targetDisplayLabel)

        val uiState = BridgeServerUpdateUiState(supported = true, info = info)
        assertTrue(uiState.statusSummaryText.contains("#42 · develop@a1b2c3d"))

        // Unsafe bundleUrl and negative runNumber are sanitized cleanly
        val unsafeRaw = sampleUpdateInfoJson(hasUpdate = true).apply {
            getJSONObject("check").apply {
                put("sourceType", "nightly")
                put("runNumber", -7)
                put("bundleUrl", "javascript:alert(1)")
                put("bundleSha256", JSONObject.NULL)
            }
        }
        val unsafeInfo = BridgeUpdateCodec.parseUpdateInfo(unsafeRaw)!!
        assertEquals(0, unsafeInfo.check.runNumber)
        assertEquals("", unsafeInfo.check.bundleUrl)
        assertEquals("", unsafeInfo.check.bundleSha256)
        assertEquals("v2.26.11 (a1b2c3d)", unsafeInfo.check.targetDisplayLabel)

        // targetDisplayLabel formatting variants with and without runNumber
        assertEquals(
            "#42 · v2.26.11 (abc1234)",
            BridgeUpdateCheckResult(
                latestVersion = "2.26.11",
                latestShortSha = "abc1234",
                runNumber = 42,
            ).targetDisplayLabel,
        )
        assertEquals(
            "#42 · abc1234",
            BridgeUpdateCheckResult(
                latestVersion = "",
                latestShortSha = "abc1234",
                runNumber = 42,
            ).targetDisplayLabel,
        )
        assertEquals(
            "#42",
            BridgeUpdateCheckResult(
                latestVersion = "",
                latestShortSha = "",
                runNumber = 42,
            ).targetDisplayLabel,
        )
        assertEquals(
            "#42 · develop@abc1234",
            BridgeUpdateCheckResult(
                latestVersion = "#42 · develop@abc1234",
                latestShortSha = "abc1234",
                runNumber = 42,
            ).targetDisplayLabel,
        )
        assertEquals(
            "develop@abc1234",
            BridgeUpdateCheckResult(
                latestVersion = "develop@abc1234",
                latestShortSha = "abc1234",
                runNumber = 0,
            ).targetDisplayLabel,
        )
    }

    @Test
    fun checkIntervalMinutesParsingFallbackClampingPayloadAndFormatting() {
        // Model defaults & effectiveIntervalMinutes fallback
        val defaultCfg = BridgeUpdateConfig()
        assertEquals(15, defaultCfg.checkIntervalMinutes)
        assertEquals(1, defaultCfg.checkIntervalHours)
        assertEquals(15, defaultCfg.effectiveIntervalMinutes)
        assertEquals(
            360,
            BridgeUpdateConfig(checkIntervalHours = 6, checkIntervalMinutes = 0).effectiveIntervalMinutes,
        )
        assertEquals(
            60,
            BridgeUpdateConfig(checkIntervalHours = 0, checkIntervalMinutes = 0).effectiveIntervalMinutes,
        )

        // Empty config defaults to 15 minutes / 1 hour
        val emptyCfg = BridgeUpdateCodec.parseUpdateInfo(JSONObject().put("config", JSONObject()))!!.config
        assertEquals(15, emptyCfg.checkIntervalMinutes)
        assertEquals(1, emptyCfg.checkIntervalHours)

        // Explicit checkIntervalMinutes parsed & clamped 5..10080
        val explicitCfg = BridgeUpdateCodec.parseUpdateInfo(
            JSONObject().put(
                "config",
                JSONObject().put("checkIntervalMinutes", 30),
            ),
        )!!.config
        assertEquals(30, explicitCfg.checkIntervalMinutes)
        assertEquals(1, explicitCfg.checkIntervalHours)

        val minClamped = BridgeUpdateCodec.parseUpdateInfo(
            JSONObject().put("config", JSONObject().put("checkIntervalMinutes", 2)),
        )!!.config
        assertEquals(5, minClamped.checkIntervalMinutes)
        assertEquals(1, minClamped.checkIntervalHours)

        val maxClamped = BridgeUpdateCodec.parseUpdateInfo(
            JSONObject().put("config", JSONObject().put("checkIntervalMinutes", 99_999)),
        )!!.config
        assertEquals(10_080, maxClamped.checkIntervalMinutes)
        assertEquals(168, maxClamped.checkIntervalHours)

        // Absent or 0 checkIntervalMinutes falls back to checkIntervalHours * 60 (or 15 when both absent/0)
        val zeroMinFallback = BridgeUpdateCodec.parseUpdateInfo(
            JSONObject().put(
                "config",
                JSONObject().put("checkIntervalMinutes", 0).put("checkIntervalHours", 6),
            ),
        )!!.config
        assertEquals(360, zeroMinFallback.checkIntervalMinutes)
        assertEquals(6, zeroMinFallback.checkIntervalHours)

        val legacyHoursOnly = BridgeUpdateCodec.parseUpdateInfo(
            JSONObject().put("config", JSONObject().put("checkIntervalHours", 12)),
        )!!.config
        assertEquals(720, legacyHoursOnly.checkIntervalMinutes)
        assertEquals(12, legacyHoursOnly.checkIntervalHours)

        val zeroOnly = BridgeUpdateCodec.parseUpdateInfo(
            JSONObject().put("config", JSONObject().put("checkIntervalMinutes", 0)),
        )!!.config
        assertEquals(15, zeroOnly.checkIntervalMinutes)
        assertEquals(1, zeroOnly.checkIntervalHours)

        // Payload encoding with checkIntervalMinutes emits both keys with clamping & ceiling hours
        val p15 = BridgeUpdateCodec.buildUpdateConfigPayload(checkIntervalMinutes = 15)
        assertEquals(15, p15.getInt("checkIntervalMinutes"))
        assertEquals(1, p15.getInt("checkIntervalHours"))

        val pMin = BridgeUpdateCodec.buildUpdateConfigPayload(checkIntervalMinutes = 1)
        assertEquals(5, pMin.getInt("checkIntervalMinutes"))
        assertEquals(1, pMin.getInt("checkIntervalHours"))

        val p61 = BridgeUpdateCodec.buildUpdateConfigPayload(checkIntervalMinutes = 61)
        assertEquals(61, p61.getInt("checkIntervalMinutes"))
        assertEquals(2, p61.getInt("checkIntervalHours"))

        val p360 = BridgeUpdateCodec.buildUpdateConfigPayload(checkIntervalMinutes = 360)
        assertEquals(360, p360.getInt("checkIntervalMinutes"))
        assertEquals(6, p360.getInt("checkIntervalHours"))

        val pMax = BridgeUpdateCodec.buildUpdateConfigPayload(checkIntervalMinutes = 99_999)
        assertEquals(10_080, pMax.getInt("checkIntervalMinutes"))
        assertEquals(168, pMax.getInt("checkIntervalHours"))

        val pPrecedence = BridgeUpdateCodec.buildUpdateConfigPayload(
            checkIntervalHours = 12,
            checkIntervalMinutes = 30,
        )
        assertEquals(30, pPrecedence.getInt("checkIntervalMinutes"))
        assertEquals(1, pPrecedence.getInt("checkIntervalHours"))

        val pLegacyHours = BridgeUpdateCodec.buildUpdateConfigPayload(checkIntervalHours = 12)
        assertFalse(pLegacyHours.has("checkIntervalMinutes"))
        assertEquals(12, pLegacyHours.getInt("checkIntervalHours"))

        // Interval formatter
        assertEquals("1 分钟", formatBridgeUpdateInterval(0))
        assertEquals("5 分钟", formatBridgeUpdateInterval(5))
        assertEquals("15 分钟", formatBridgeUpdateInterval(15))
        assertEquals("30 分钟", formatBridgeUpdateInterval(30))
        assertEquals("1 小时", formatBridgeUpdateInterval(60))
        assertEquals("1 小时 30 分钟", formatBridgeUpdateInterval(90))
        assertEquals("6 小时", formatBridgeUpdateInterval(360))
        assertEquals("12 小时", formatBridgeUpdateInterval(720))
        assertEquals("24 小时", formatBridgeUpdateInterval(1440))
        assertEquals("2 天", formatBridgeUpdateInterval(2880))
        assertEquals("7 天", formatBridgeUpdateInterval(10_080))
    }

    @Test
    fun bridgeUpdateModelsCarryExplicitImmutableAnnotation() {
        fun hasImmutable(cls: Class<*>): Boolean {
            val resource = cls.name.replace('.', '/') + ".class"
            val bytes = cls.classLoader?.getResourceAsStream(resource)?.use { it.readBytes() }
                ?: return false
            return String(bytes, Charsets.ISO_8859_1).contains("Landroidx/compose/runtime/Immutable;")
        }

        val models = listOf(
            BridgeCurrentVersionInfo::class.java,
            BridgeDeploymentInfo::class.java,
            BridgeUpdateConfig::class.java,
            BridgeUpdateCommitItem::class.java,
            BridgeUpdateCheckResult::class.java,
            BridgeUpdateJobState::class.java,
            BridgeServerUpdateInfo::class.java,
            BridgeServerUpdateApplyResult::class.java,
            BridgeServerUpdateLog::class.java,
            BridgeServerUpdateUiState::class.java,
        )
        for (cls in models) {
            assertTrue("${cls.simpleName} must carry @Immutable", hasImmutable(cls))
        }
    }
}
