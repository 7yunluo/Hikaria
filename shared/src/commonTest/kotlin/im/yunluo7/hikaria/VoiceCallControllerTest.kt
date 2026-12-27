// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.VoiceCallController
import im.yunluo7.hikaria.data.VoiceLoginQrResult
import im.yunluo7.hikaria.data.VoiceMediaEngine
import im.yunluo7.hikaria.data.VoiceSignalingTransport
import im.yunluo7.hikaria.model.VoiceAudioDevice
import im.yunluo7.hikaria.model.VoiceAudioRoute
import im.yunluo7.hikaria.model.VoiceCallJsonCodec
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.VoiceCallQuality
import im.yunluo7.hikaria.model.VoiceGroupCallStatus
import im.yunluo7.hikaria.model.VoiceGroupParticipant
import im.yunluo7.hikaria.model.VoiceIceServer
import im.yunluo7.hikaria.model.VoiceIncomingCall
import im.yunluo7.hikaria.model.VoiceParticipantsEvent
import im.yunluo7.hikaria.model.VoicePresentationMode
import im.yunluo7.hikaria.model.VoiceSidecarStatus
import im.yunluo7.hikaria.model.VoiceSignalMessage
import im.yunluo7.hikaria.model.VoiceStateEvent
import im.yunluo7.hikaria.model.formatCallDuration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class FakeTransport : VoiceSignalingTransport {
    var dialResult: Result<String> = Result.success("call-100")
    val dialGates = mutableListOf<CompletableDeferred<Result<String>>>()
    var acceptResult: Result<String> = Result.success("call-200")
    var joinGroupResult: Result<String> = Result.success("grp-300")
    var loginQrGate: CompletableDeferred<Pair<Boolean, String?>>? = null
    var loginQrDetailedGate: CompletableDeferred<VoiceLoginQrResult>? = null
    var reloginResult: VoiceLoginQrResult = VoiceLoginQrResult(loggedIn = false, qrBase64 = "relogin-qr")
    var reloginGate: CompletableDeferred<VoiceLoginQrResult>? = null
    val loginQrRefreshCalls = mutableListOf<Boolean>()
    var reloginCallCount = 0
    var leaveGroupGate: CompletableDeferred<Result<Unit>>? = null
    var sentSignals = mutableListOf<VoiceSignalMessage>()
    var lastMuted: Boolean? = null
    var hangupCount = 0
    val hungUpCallIds = mutableListOf<String?>()
    var rejectCount = 0
    @Volatile
    var leaveGroupCount = 0
    val leftGroupCallIds = mutableListOf<String?>()
    var joinedGroupCodes = mutableListOf<Long>()

    override suspend fun getStatus(): VoiceSidecarStatus = VoiceSidecarStatus(enabled = true, connected = true, ntqqLoggedIn = true)
    override suspend fun getIceServers(): List<VoiceIceServer> = listOf(VoiceIceServer(urls = listOf("stun:stun.miwifi.com:3478")))
    override suspend fun getLoginQr(): Pair<Boolean, String?> = loginQrGate?.await() ?: (false to "base64qr")
    override suspend fun getLoginQrDetailed(refresh: Boolean): VoiceLoginQrResult {
        loginQrRefreshCalls.add(refresh)
        val detailed = loginQrDetailedGate
        if (detailed != null) return detailed.await()
        val (loggedIn, qr) = getLoginQr()
        return VoiceLoginQrResult(loggedIn = loggedIn, qrBase64 = qr)
    }
    override suspend fun relogin(): VoiceLoginQrResult {
        reloginCallCount += 1
        return reloginGate?.await() ?: reloginResult
    }
    override suspend fun dial(peerUin: Long): Result<String> =
        if (dialGates.isNotEmpty()) dialGates.removeAt(0).await() else dialResult
    override suspend fun accept(callId: String): Result<String> = acceptResult
    override suspend fun reject(callId: String): Result<Unit> {
        rejectCount += 1
        return Result.success(Unit)
    }
    override suspend fun hangup(callId: String?): Result<Unit> {
        hangupCount += 1
        hungUpCallIds.add(callId)
        return Result.success(Unit)
    }
    override suspend fun setMute(muted: Boolean): Result<Boolean> {
        lastMuted = muted
        return Result.success(muted)
    }
    override suspend fun sendSignal(signal: VoiceSignalMessage): Result<Unit> {
        sentSignals.add(signal)
        return Result.success(Unit)
    }
    override suspend fun joinGroup(groupCode: Long, groupName: String?): Result<String> {
        joinedGroupCodes.add(groupCode)
        return joinGroupResult
    }
    override suspend fun leaveGroup(callId: String?): Result<Unit> {
        leaveGroupCount += 1
        leftGroupCallIds.add(callId)
        return leaveGroupGate?.await() ?: Result.success(Unit)
    }
}

private class FakeMediaEngine : VoiceMediaEngine {
    var startedOffer = false
    var activeCallId: String? = null
    var appliedAnswer: String? = null
    var addedIce = mutableListOf<String>()
    var micMuted = false
    var route = VoiceAudioRoute.DEFAULT
    var ringtonePlaying = false
    var ringbackPlaying = false
    @Volatile
    var stopCount = 0
    val stoppedCallIds = mutableListOf<String>()
    var startOfferHook: (suspend (callId: String, onMediaError: (String) -> Unit) -> Boolean)? = null
    @Volatile
    var stopCalledReentrantly = false
    private val inCallback = ThreadLocal.withInitial { false }
    var autoConnectOnOffer = true
    var preparedCallKind: VoiceCallKind? = null
    var selectedInputId: String? = null
    var selectedOutputId: String? = null
    var fakeInputs: List<VoiceAudioDevice> = emptyList()
    var fakeOutputs: List<VoiceAudioDevice> = emptyList()
    var lastQualityCallback: ((VoiceCallQuality) -> Unit)? = null

    override fun prepareForCall(callKind: VoiceCallKind) {
        preparedCallKind = callKind
    }

    override fun refreshDevices(): Pair<List<VoiceAudioDevice>, List<VoiceAudioDevice>> = fakeInputs to fakeOutputs

    override fun selectInputDevice(id: String) {
        selectedInputId = id
    }

    override fun selectOutputDevice(id: String) {
        selectedOutputId = id
    }

    override suspend fun startOffer(
        callId: String,
        iceServers: List<VoiceIceServer>,
        onLocalOffer: (String) -> Unit,
        onLocalIce: (String, String?, Int?) -> Unit,
        onQualityUpdate: (VoiceCallQuality) -> Unit,
        onMediaError: (String) -> Unit,
    ) {
        startedOffer = true
        lastQualityCallback = onQualityUpdate
        val hook = startOfferHook
        if (hook != null) {
            val proceed = hook(callId) { err ->
                inCallback.set(true)
                try {
                    onMediaError(err)
                } finally {
                    inCallback.set(false)
                }
            }
            if (!proceed) return
        }
        activeCallId = callId
        onLocalOffer("v=0-offer")
        onLocalIce("candidate:1", "0", 0)
        if (autoConnectOnOffer) {
            onQualityUpdate(VoiceCallQuality(signalBars = 4, rttMs = 25, iceState = "connected"))
        }
    }
    override fun applyRemoteAnswer(sdp: String) {
        appliedAnswer = sdp
    }
    override fun addRemoteIceCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int?) {
        addedIce.add(candidate)
    }
    override fun setMuted(muted: Boolean) {
        this.micMuted = muted
    }
    override fun setAudioRoute(route: VoiceAudioRoute) {
        this.route = route
    }
    override fun playRingtone() {
        ringtonePlaying = true
    }
    override fun playRingback() {
        ringbackPlaying = true
    }
    override fun stopTones() {
        ringtonePlaying = false
        ringbackPlaying = false
    }
    override fun stopSession() {
        if (inCallback.get()) stopCalledReentrantly = true
        stopCount += 1
        activeCallId = null
    }
    override fun stopSessionForCall(callId: String) {
        stoppedCallIds.add(callId)
        if (activeCallId == callId) {
            stopSession()
        }
    }
}

private suspend fun awaitCondition(timeoutMs: Long = 2_000L, stepMs: Long = 5L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!predicate() && System.currentTimeMillis() < deadline) {
        delay(stepMs)
    }
}

class VoiceCallControllerTest {
    @Test
    fun jsonCodecParsesAndEncodesVoicePayloads() {
        val status = VoiceCallJsonCodec.parseStatus(
            JSONObject("""{"enabled":true,"connected":true,"ntqqLoggedIn":true,"selfUin":10001,"callState":"active"}"""),
        )
        assertTrue(status.enabled)
        assertEquals(10001L, status.selfUin)
        assertEquals(VoiceCallPhase.ACTIVE, status.callState)

        val ice = VoiceCallJsonCodec.parseIceServers(
            JSONArray("""[{"urls":["stun:stun.miwifi.com:3478"]},{"urls":"turn:host:3478","username":"u","credential":"p"}]"""),
        )
        assertEquals(2, ice.size)
        assertEquals("u", ice[1].username)

        val encoded = VoiceCallJsonCodec.encodeSignal(
            VoiceSignalMessage(callId = "c1", type = "ice", candidate = "cand:1", sdpMid = "0", sdpMLineIndex = 0),
        )
        val decoded = VoiceCallJsonCodec.parseSignal(encoded)
        assertNotNull(decoded)
        assertEquals("cand:1", decoded.candidate)
        assertEquals(0, decoded.sdpMLineIndex)

        val handled = VoiceCallJsonCodec.parseStateEvent(
            JSONObject("""{"callId":"c1","peerUin":123,"state":"connecting","ownerSocketId":"other"}"""),
            selfSocketId = "self",
        )
        assertNotNull(handled)
        assertTrue(handled.handledElsewhere)
    }

    @Test
    fun formatCallDurationFormatsMinutesAndHours() {
        assertEquals("00:00", formatCallDuration(0))
        assertEquals("01:05", formatCallDuration(65))
        assertEquals("1:02:03", formatCallDuration(3723))
    }

    @Test
    fun outgoingCallFlowQueuesIceUntilAnswerAndTogglesFloating() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport()
        val media = FakeMediaEngine()
        var now = 1_000L
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            nowMs = { now },
            endedDismissDelayMs = 20L,
        )

        controller.dial(peerUin = 20002L, peerName = "Tester", avatarUrl = "https://example.com/a.png")
        assertEquals(VoiceCallPhase.DIALING, controller.state.value.phase)
        assertEquals("call-100", controller.state.value.callId)
        assertTrue(media.startedOffer)

        // ICE arriving before answer is buffered and flushed after answer.
        controller.onSignal(VoiceSignalMessage(callId = "call-100", type = "ice", candidate = "cand:early", sdpMid = "0", sdpMLineIndex = 0))
        assertTrue(media.addedIce.isEmpty())

        controller.onSignal(VoiceSignalMessage(callId = "call-100", type = "answer", sdp = "v=0-ans"))
        assertEquals("v=0-ans", media.appliedAnswer)
        assertEquals(listOf("cand:early"), media.addedIce)

        controller.onStateChanged(VoiceStateEvent(callId = "call-100", peerUin = 20002L, peerName = "Tester", state = VoiceCallPhase.ACTIVE, reason = "ok", ownerSocketId = "me"))
        assertEquals(VoiceCallPhase.ACTIVE, controller.state.value.phase)
        assertFalse(media.ringbackPlaying)

        controller.minimizeToFloating()
        assertEquals(VoicePresentationMode.FLOATING, controller.state.value.presentationMode)
        controller.expandFromFloating()
        assertEquals(VoicePresentationMode.FULL, controller.state.value.presentationMode)

        controller.toggleMute()
        assertTrue(media.micMuted)
        assertEquals(true, transport.lastMuted)

        controller.hangup()
        assertEquals(1, transport.hangupCount)
        assertTrue(media.stopCount >= 1)
        awaitCondition { controller.state.value.phase == VoiceCallPhase.IDLE }
        assertEquals(VoiceCallPhase.IDLE, controller.state.value.phase)
        scope.cancel()
    }

    @Test
    fun incomingCallStopsRingingWhenHandledElsewhere() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport()
        val media = FakeMediaEngine()
        val controller = VoiceCallController(scope, transport, media, endedDismissDelayMs = 10L)

        controller.onIncoming(VoiceIncomingCall("call-200", 20002L, "Caller", 10L), null, null)
        assertEquals(VoiceCallPhase.RINGING, controller.state.value.phase)
        assertTrue(media.ringtonePlaying)

        controller.onStateChanged(
            VoiceStateEvent(
                callId = "call-200",
                peerUin = 20002L,
                peerName = "Caller",
                state = VoiceCallPhase.CONNECTING,
                reason = "accepted_by_client",
                ownerSocketId = "other-device",
                handledElsewhere = true,
            ),
        )
        assertFalse(media.ringtonePlaying)
        assertEquals("已在其他设备接听", controller.state.value.statusText)
        awaitCondition { controller.state.value.phase == VoiceCallPhase.IDLE }
        assertEquals(VoiceCallPhase.IDLE, controller.state.value.phase)
        scope.cancel()
    }

    @Test
    fun staleDialResultCannotReplaceANewerCall() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport()
        val firstDial = CompletableDeferred<Result<String>>()
        val secondDial = CompletableDeferred<Result<String>>()
        transport.dialGates += firstDial
        transport.dialGates += secondDial
        val controller = VoiceCallController(scope, transport, FakeMediaEngine(), endedDismissDelayMs = 0L)

        controller.dial(peerUin = 20002L, peerName = "First", avatarUrl = "")
        controller.hangup()
        controller.dial(peerUin = 30003L, peerName = "Second", avatarUrl = "")

        secondDial.complete(Result.success("call-second"))
        delay(10L)
        assertEquals("call-second", controller.state.value.callId)

        firstDial.complete(Result.success("call-first"))
        delay(10L)
        assertEquals("call-second", controller.state.value.callId)
        assertTrue(transport.hungUpCallIds.contains("call-first"))
        scope.cancel()
    }

    @Test
    fun staleStartOfferCannotStopNewerCallMediaSession() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val transport = FakeTransport()
        val media = FakeMediaEngine()
        val firstOfferGate = CompletableDeferred<Unit>()
        media.startOfferHook = { callId, _ ->
            if (callId == "call-first") {
                firstOfferGate.await()
            }
            true
        }
        val controller = VoiceCallController(scope, transport, media, endedDismissDelayMs = 0L)

        transport.dialResult = Result.success("call-first")
        controller.dial(peerUin = 20002L, peerName = "First", avatarUrl = "")
        delay(30L)
        controller.hangup()

        transport.dialResult = Result.success("call-second")
        controller.dial(peerUin = 30003L, peerName = "Second", avatarUrl = "")
        delay(30L)
        assertEquals("call-second", media.activeCallId)

        firstOfferGate.complete(Unit)
        delay(30L)
        assertEquals("call-second", media.activeCallId)
        assertEquals("call-second", controller.state.value.callId)
        scope.cancel()
    }

    @Test
    fun mediaErrorDispatchesStopOffCallbackAndUsesLeaveGroupForGroupCalls() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val transport = FakeTransport()
        val media = FakeMediaEngine()
        media.startOfferHook = { _, onMediaError ->
            onMediaError("sdp_failed")
            false
        }
        val controller = VoiceCallController(scope, transport, media, endedDismissDelayMs = 20L)

        controller.joinGroupCall(groupCode = 888999L, groupName = "Grp", avatarUrl = "")
        awaitCondition(timeoutMs = 2_000L) {
            transport.leaveGroupCount >= 1 && media.stopCount >= 1
        }

        assertFalse(media.stopCalledReentrantly)
        assertEquals(1, transport.leaveGroupCount)
        assertEquals(listOf<String?>("grp-300"), transport.leftGroupCallIds)
        assertEquals(0, transport.hangupCount)
        scope.cancel()
    }

    @Test
    fun idleAndEndedIgnoreMalformedSignalsAndLateActiveEvents() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport()
        val media = FakeMediaEngine()
        val controller = VoiceCallController(scope, transport, media, endedDismissDelayMs = 200L)

        // Malformed empty-callId signal & handledElsewhere while IDLE must be ignored.
        controller.onSignal(VoiceSignalMessage(callId = "", type = "error", error = "boom"))
        assertEquals(null, controller.state.value.errorMessage)
        controller.onStateChanged(
            VoiceStateEvent(callId = "", peerUin = 0L, state = VoiceCallPhase.CONNECTING, handledElsewhere = true),
        )
        assertEquals(VoiceCallPhase.IDLE, controller.state.value.phase)

        // Hang up and verify ENDED dismiss window ignores late ACTIVE and late signals.
        controller.dial(peerUin = 20002L, peerName = "Tester", avatarUrl = "")
        controller.hangup()
        assertEquals(VoiceCallPhase.ENDED, controller.state.value.phase)

        controller.onStateChanged(
            VoiceStateEvent(callId = "call-100", peerUin = 20002L, state = VoiceCallPhase.ACTIVE),
        )
        assertEquals(VoiceCallPhase.ENDED, controller.state.value.phase)

        controller.onSignal(VoiceSignalMessage(callId = "call-100", type = "error", error = "late_err"))
        assertEquals(null, controller.state.value.errorMessage)
        scope.cancel()
    }

    @Test
    fun staleSwitchToGroupCallDoesNotResurrectCancelledSwitch() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val transport = FakeTransport()
        val leaveGate = CompletableDeferred<Result<Unit>>()
        transport.leaveGroupGate = leaveGate
        val media = FakeMediaEngine()
        val controller = VoiceCallController(scope, transport, media, endedDismissDelayMs = 0L)

        controller.joinGroupCall(groupCode = 111L, groupName = "G1", avatarUrl = "")
        delay(30L)
        controller.switchToGroupCall(groupCode = 222L, groupName = "G2", avatarUrl = "")
        delay(20L)

        // Another call interrupts and ends while leaveGroup is still in flight.
        controller.onIncoming(VoiceIncomingCall("call-inc", 999L, "Caller", 10L), null, null)
        controller.reject()
        delay(20L)

        leaveGate.complete(Result.success(Unit))
        delay(40L)

        assertEquals(listOf(111L), transport.joinedGroupCodes)
        assertEquals(VoiceCallPhase.IDLE, controller.state.value.phase)
        scope.cancel()
    }

    @Test
    fun staleQrLoginFailureDoesNotStopNewerCallTones() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val transport = FakeTransport()
        transport.dialResult = Result.failure(IllegalStateException("ntqq_not_logged_in"))
        val qrGate = CompletableDeferred<Pair<Boolean, String?>>()
        transport.loginQrGate = qrGate
        val media = FakeMediaEngine()
        val controller = VoiceCallController(scope, transport, media, endedDismissDelayMs = 0L)

        controller.dial(peerUin = 20002L, peerName = "First", avatarUrl = "")
        delay(30L)
        controller.hangup()
        delay(20L)

        controller.onIncoming(VoiceIncomingCall("call-new", 30003L, "NewCaller", 10L), null, null)
        assertTrue(media.ringtonePlaying)

        qrGate.complete(false to "stale-qr")
        delay(30L)
        assertTrue(media.ringtonePlaying)
        assertEquals(VoiceCallPhase.RINGING, controller.state.value.phase)
        assertEquals(null, controller.state.value.loginQrBase64)
        scope.cancel()
    }

    @Test
    fun groupCallOngoingStatusPersistsAcrossLeaveAndSupportsRejoin() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport()
        val media = FakeMediaEngine()
        val controller = VoiceCallController(scope, transport, media, endedDismissDelayMs = 15L)

        // Ongoing group voice call discovered while idle.
        controller.onGroupCallStatusUpdated(
            VoiceGroupCallStatus(groupCode = 555666777L, active = true, memberCount = 2, mediaType = "audio"),
        )
        assertEquals(VoiceCallPhase.IDLE, controller.state.value.phase)
        assertEquals(2, controller.groupCallStatusFor(555666777L)?.memberCount)

        // Join ongoing group call and receive participant list.
        controller.joinGroupCall(groupCode = 555666777L, groupName = "Sample Group", avatarUrl = "https://example.com/g.png")
        assertEquals(VoiceCallKind.GROUP, controller.state.value.callKind)
        assertEquals(555666777L, controller.state.value.groupCode)
        assertEquals(listOf(555666777L), transport.joinedGroupCodes)

        controller.onStateChanged(
            VoiceStateEvent(
                callId = "grp-300",
                peerUin = 0L,
                state = VoiceCallPhase.ACTIVE,
                callKind = VoiceCallKind.GROUP,
                groupCode = 555666777L,
                groupName = "Sample Group",
            ),
        )
        assertEquals(VoiceCallPhase.ACTIVE, controller.state.value.phase)

        controller.onParticipantsUpdated(
            VoiceParticipantsEvent(
                callId = "grp-300",
                groupCode = 555666777L,
                participants = listOf(
                    VoiceGroupParticipant(uin = 10001L, name = "Self", muted = false, speaking = true, isSelf = true),
                    VoiceGroupParticipant(uin = 20002L, name = "Member", muted = true, speaking = false, isSelf = false),
                ),
            ),
        )
        assertEquals(2, controller.state.value.participants.size)

        // Leave via hangup() delegates to leaveGroup() and MUST keep ongoing group status intact.
        controller.hangup()
        assertEquals(1, transport.leaveGroupCount)
        assertEquals(0, transport.hangupCount)
        awaitCondition { controller.state.value.phase == VoiceCallPhase.IDLE }
        assertEquals(VoiceCallPhase.IDLE, controller.state.value.phase)
        assertEquals(2, controller.groupCallStatusFor(555666777L)?.memberCount)

        // Only explicit inactive/0-member status removes the ongoing group call.
        controller.onGroupCallStatusUpdated(
            VoiceGroupCallStatus(groupCode = 555666777L, active = false, memberCount = 0),
        )
        assertEquals(null, controller.groupCallStatusFor(555666777L))
        scope.cancel()
    }

    @Test
    fun activeSignalingWaitsForWebRtcConnectedBeforeStartingMediaReadyAndTimer() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport()
        val media = FakeMediaEngine().apply { autoConnectOnOffer = false }
        var now = 10_000L
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            nowMs = { now },
            endedDismissDelayMs = 20L,
            mediaConnectTimeoutMs = 0L,
        )

        controller.dial(peerUin = 20002L, peerName = "Tester", avatarUrl = "")
        controller.onStateChanged(
            VoiceStateEvent(callId = "call-100", peerUin = 20002L, peerName = "Tester", state = VoiceCallPhase.ACTIVE),
        )

        assertEquals(VoiceCallPhase.ACTIVE, controller.state.value.phase)
        assertFalse(controller.state.value.isMediaReady)
        assertEquals(0L, controller.state.value.connectedAtMs)
        assertEquals(1, controller.state.value.quality.signalBars)
        assertEquals("对方已接听，正在建立语音媒体…", controller.state.value.statusText)

        now = 12_000L
        media.lastQualityCallback?.invoke(VoiceCallQuality(signalBars = 4, rttMs = 32, iceState = "connected"))
        assertTrue(controller.state.value.isMediaReady)
        assertEquals(12_000L, controller.state.value.connectedAtMs)
        assertEquals("通话中", controller.state.value.statusText)
        assertEquals(32, controller.state.value.quality.rttMs)
        scope.cancel()
    }

    @Test
    fun mediaConnectTimeoutFailsStuckCallAndLeavesGroup() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val transport = FakeTransport()
        val media = FakeMediaEngine().apply { autoConnectOnOffer = false }
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            endedDismissDelayMs = 20L,
            mediaConnectTimeoutMs = 60L,
        )

        controller.joinGroupCall(groupCode = 888999L, groupName = "Grp", avatarUrl = "")
        awaitCondition(timeoutMs = 2_000L) {
            transport.leaveGroupCount >= 1 && controller.state.value.phase == VoiceCallPhase.IDLE
        }

        assertEquals(1, transport.leaveGroupCount)
        assertEquals(listOf<String?>("grp-300"), transport.leftGroupCallIds)
        assertEquals(VoiceCallPhase.IDLE, controller.state.value.phase)
        scope.cancel()
    }

    @Test
    fun refreshAudioDevicesAppliesPreferredDevicesToMediaEngine() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport()
        val media = FakeMediaEngine().apply {
            fakeInputs = listOf(
                VoiceAudioDevice(id = "virtual-mic", name = "PicoStreamingMicrophone", isDefault = false),
                VoiceAudioDevice(id = "real-mic", name = "Senary Audio", isDefault = true),
            )
            fakeOutputs = listOf(
                VoiceAudioDevice(id = "speaker-1", name = "Speakers", isDefault = true),
            )
        }
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            endedDismissDelayMs = 0L,
            mediaConnectTimeoutMs = 0L,
        )

        controller.dial(peerUin = 20002L, peerName = "Tester", avatarUrl = "")
        assertEquals(VoiceCallKind.C2C, media.preparedCallKind)
        assertEquals("real-mic", media.selectedInputId)
        assertEquals("speaker-1", media.selectedOutputId)
        assertEquals("real-mic", controller.state.value.selectedInputId)
        assertEquals("speaker-1", controller.state.value.selectedOutputId)
        scope.cancel()
    }

    @Test
    fun updateSidecarStatusLoggedOutDoesNotAutoShowQrWhileIdle() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport()
        val media = FakeMediaEngine()
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            endedDismissDelayMs = 0L,
            mediaConnectTimeoutMs = 0L,
        )

        val loggedOut = VoiceSidecarStatus(enabled = true, connected = true, ntqqLoggedIn = false)
        controller.updateSidecarStatus(loggedOut)

        assertEquals(false, controller.state.value.loginQrVisible)
        assertNull(controller.state.value.loginQrBase64)
        assertEquals(0, transport.loginQrRefreshCalls.size)
        scope.cancel()
    }

    @Test
    fun dialNotLoggedInShowsQrAndLoginRecoveryFinishesPromptCleanly() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport().apply {
            dialResult = Result.failure(IllegalStateException("ntqq_not_logged_in"))
        }
        val media = FakeMediaEngine()
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            endedDismissDelayMs = 0L,
            mediaConnectTimeoutMs = 0L,
        )

        controller.dial(peerUin = 20003L, peerName = "Caller", avatarUrl = "")
        assertEquals(true, controller.state.value.loginQrVisible)
        assertEquals("base64qr", controller.state.value.loginQrBase64)
        assertEquals(VoiceCallPhase.DIALING, controller.state.value.phase)

        controller.updateSidecarStatus(VoiceSidecarStatus(enabled = true, connected = true, ntqqLoggedIn = true))
        assertEquals(false, controller.state.value.loginQrVisible)
        assertNull(controller.state.value.loginQrBase64)
        assertEquals(VoiceCallPhase.IDLE, controller.state.value.phase)
        scope.cancel()
    }

    @Test
    fun requestLoginQrHandlesMissingQrWithError() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport().apply {
            loginQrGate = CompletableDeferred<Pair<Boolean, String?>>().apply {
                complete(false to null)
            }
        }
        val media = FakeMediaEngine()
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            endedDismissDelayMs = 0L,
            mediaConnectTimeoutMs = 0L,
        )

        controller.requestLoginQr()
        assertEquals(true, controller.state.value.loginQrVisible)
        assertNull(controller.state.value.loginQrBase64)
        assertEquals(false, controller.state.value.loginQrLoading)
        assertTrue(!controller.state.value.loginQrError.isNullOrBlank())
        scope.cancel()
    }

    @Test
    fun requestLoginQrPropagatesServerErrorAndForceRefreshFlag() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport().apply {
            loginQrDetailedGate = CompletableDeferred<VoiceLoginQrResult>().apply {
                complete(VoiceLoginQrResult(loggedIn = false, qrBase64 = null, error = "login_window_not_found"))
            }
        }
        val media = FakeMediaEngine()
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            endedDismissDelayMs = 0L,
            mediaConnectTimeoutMs = 0L,
        )

        controller.requestLoginQr(forceRefresh = true)
        assertEquals(listOf(true), transport.loginQrRefreshCalls)
        assertEquals(true, controller.state.value.loginQrVisible)
        assertTrue(controller.state.value.loginQrError.orEmpty().contains("登录窗口"))
        scope.cancel()
    }

    @Test
    fun dismissQrOverlayIgnoresInFlightResponseAndBridgeDisconnectClearsDialog() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val pendingQr = CompletableDeferred<VoiceLoginQrResult>()
        val transport = FakeTransport().apply {
            loginQrDetailedGate = pendingQr
        }
        val media = FakeMediaEngine()
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            endedDismissDelayMs = 0L,
            mediaConnectTimeoutMs = 0L,
        )

        controller.requestLoginQr()
        assertEquals(true, controller.state.value.loginQrVisible)
        assertEquals(true, controller.state.value.loginQrLoading)

        controller.dismissQrOverlay()
        pendingQr.complete(VoiceLoginQrResult(loggedIn = false, qrBase64 = "late-qr"))
        assertEquals(false, controller.state.value.loginQrVisible)
        assertNull(controller.state.value.loginQrBase64)

        // Bridge disconnect resets dismissed state and hides any open QR popup.
        transport.loginQrDetailedGate = CompletableDeferred<VoiceLoginQrResult>().apply {
            complete(VoiceLoginQrResult(loggedIn = false, qrBase64 = "fresh-qr"))
        }
        controller.requestLoginQr()
        assertEquals(true, controller.state.value.loginQrVisible)
        controller.onBridgeDisconnected()
        assertEquals(false, controller.state.value.loginQrVisible)
        assertNull(controller.state.value.loginQrBase64)
        scope.cancel()
    }

    @Test
    fun reloginSidecarShowsFreshQrAndIgnoresStaleLoggedInHeartbeatWhileInFlight() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val gate = CompletableDeferred<VoiceLoginQrResult>()
        val transport = FakeTransport().apply {
            reloginGate = gate
        }
        val media = FakeMediaEngine()
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            endedDismissDelayMs = 0L,
            mediaConnectTimeoutMs = 0L,
        )

        controller.updateSidecarStatus(
            VoiceSidecarStatus(enabled = true, connected = true, ntqqLoggedIn = true, selfUin = 10001L),
        )
        controller.reloginSidecar(retryDelayMs = 0L, maxPollAttempts = 2)
        assertEquals(true, controller.state.value.loginQrVisible)
        assertEquals(true, controller.state.value.loginQrLoading)

        // A stale heartbeat arriving before relogin finishes must NOT dismiss the relogin QR modal.
        controller.updateSidecarStatus(
            VoiceSidecarStatus(enabled = true, connected = true, ntqqLoggedIn = true, selfUin = 10001L),
        )
        assertEquals(true, controller.state.value.loginQrVisible)

        gate.complete(VoiceLoginQrResult(loggedIn = false, qrBase64 = "fresh-relogin-qr"))
        assertEquals(1, transport.reloginCallCount)
        assertEquals(false, controller.state.value.sidecarStatus.ntqqLoggedIn)
        assertNull(controller.state.value.sidecarStatus.selfUin)
        assertEquals(true, controller.state.value.loginQrVisible)
        assertEquals(false, controller.state.value.loginQrLoading)
        assertEquals("fresh-relogin-qr", controller.state.value.loginQrBase64)
        scope.cancel()
    }

    @Test
    fun reloginSidecarPollsQrWhenRestarting() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val transport = FakeTransport().apply {
            reloginResult = VoiceLoginQrResult(loggedIn = false, qrBase64 = null, restarting = true)
            loginQrDetailedGate = CompletableDeferred<VoiceLoginQrResult>().apply {
                complete(VoiceLoginQrResult(loggedIn = false, qrBase64 = "polled-qr"))
            }
        }
        val media = FakeMediaEngine()
        val controller = VoiceCallController(
            scope = scope,
            transport = transport,
            mediaEngine = media,
            endedDismissDelayMs = 0L,
            mediaConnectTimeoutMs = 0L,
        )

        controller.reloginSidecar(retryDelayMs = 0L, maxPollAttempts = 3)
        assertEquals(true, controller.state.value.loginQrVisible)
        assertEquals(false, controller.state.value.loginQrLoading)
        assertEquals("polled-qr", controller.state.value.loginQrBase64)
        assertTrue(transport.loginQrRefreshCalls.isNotEmpty())
        scope.cancel()
    }
}
