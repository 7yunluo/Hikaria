// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.VoiceCallController
import im.yunluo7.hikaria.data.VoiceMediaEngine
import im.yunluo7.hikaria.data.VoiceSignalingTransport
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class FakeTransport : VoiceSignalingTransport {
    var dialResult: Result<String> = Result.success("call-100")
    val dialGates = mutableListOf<CompletableDeferred<Result<String>>>()
    var acceptResult: Result<String> = Result.success("call-200")
    var joinGroupResult: Result<String> = Result.success("grp-300")
    var sentSignals = mutableListOf<VoiceSignalMessage>()
    var lastMuted: Boolean? = null
    var hangupCount = 0
    var rejectCount = 0
    var leaveGroupCount = 0
    var joinedGroupCodes = mutableListOf<Long>()

    override suspend fun getStatus(): VoiceSidecarStatus = VoiceSidecarStatus(enabled = true, connected = true, ntqqLoggedIn = true)
    override suspend fun getIceServers(): List<VoiceIceServer> = listOf(VoiceIceServer(urls = listOf("stun:stun.miwifi.com:3478")))
    override suspend fun getLoginQr(): Pair<Boolean, String?> = false to "base64qr"
    override suspend fun dial(peerUin: Long): Result<String> =
        if (dialGates.isNotEmpty()) dialGates.removeAt(0).await() else dialResult
    override suspend fun accept(callId: String): Result<String> = acceptResult
    override suspend fun reject(callId: String): Result<Unit> {
        rejectCount += 1
        return Result.success(Unit)
    }
    override suspend fun hangup(callId: String?): Result<Unit> {
        hangupCount += 1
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
        return Result.success(Unit)
    }
}

private class FakeMediaEngine : VoiceMediaEngine {
    var startedOffer = false
    var appliedAnswer: String? = null
    var addedIce = mutableListOf<String>()
    var micMuted = false
    var route = VoiceAudioRoute.DEFAULT
    var ringtonePlaying = false
    var ringbackPlaying = false
    var stopCount = 0

    override suspend fun startOffer(
        callId: String,
        iceServers: List<VoiceIceServer>,
        onLocalOffer: (String) -> Unit,
        onLocalIce: (String, String?, Int?) -> Unit,
        onQualityUpdate: (VoiceCallQuality) -> Unit,
        onMediaError: (String) -> Unit,
    ) {
        startedOffer = true
        onLocalOffer("v=0-offer")
        onLocalIce("candidate:1", "0", 0)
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
        stopCount += 1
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
        delay(50L)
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
        delay(40L)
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
        delay(40L)
        assertEquals(VoiceCallPhase.IDLE, controller.state.value.phase)
        assertEquals(2, controller.groupCallStatusFor(555666777L)?.memberCount)

        // Only explicit inactive/0-member status removes the ongoing group call.
        controller.onGroupCallStatusUpdated(
            VoiceGroupCallStatus(groupCode = 555666777L, active = false, memberCount = 0),
        )
        assertEquals(null, controller.groupCallStatusFor(555666777L))
        scope.cancel()
    }
}
