// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.VoiceAudioDevice
import im.yunluo7.hikaria.model.VoiceAudioRoute
import im.yunluo7.hikaria.model.VoiceCallDirection
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.VoiceCallQuality
import im.yunluo7.hikaria.model.VoiceCallUiState
import im.yunluo7.hikaria.model.VoiceGroupCallStatus
import im.yunluo7.hikaria.model.VoiceIceServer
import im.yunluo7.hikaria.model.VoiceIncomingCall
import im.yunluo7.hikaria.model.VoiceParticipantsEvent
import im.yunluo7.hikaria.model.VoicePresentationMode
import im.yunluo7.hikaria.model.VoiceSidecarStatus
import im.yunluo7.hikaria.model.VoiceSignalMessage
import im.yunluo7.hikaria.model.VoiceStateEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

interface VoiceSignalingTransport {
    suspend fun getStatus(): VoiceSidecarStatus?
    suspend fun getIceServers(): List<VoiceIceServer>
    suspend fun getLoginQr(): Pair<Boolean, String?>
    suspend fun dial(peerUin: Long): Result<String>
    suspend fun accept(callId: String): Result<String>
    suspend fun reject(callId: String): Result<Unit>
    suspend fun hangup(callId: String?): Result<Unit>
    suspend fun setMute(muted: Boolean): Result<Boolean>
    suspend fun sendSignal(signal: VoiceSignalMessage): Result<Unit>
    suspend fun getGroupStatuses(): List<VoiceGroupCallStatus> = emptyList()
    suspend fun joinGroup(groupCode: Long, groupName: String?): Result<String> =
        Result.failure(UnsupportedOperationException("group_voice_unsupported"))
    suspend fun leaveGroup(callId: String?): Result<Unit> = hangup(callId)
}

interface VoiceMediaEngine {
    suspend fun startOffer(
        callId: String,
        iceServers: List<VoiceIceServer>,
        onLocalOffer: (String) -> Unit,
        onLocalIce: (candidate: String, sdpMid: String?, sdpMLineIndex: Int?) -> Unit,
        onQualityUpdate: (VoiceCallQuality) -> Unit,
        onMediaError: (String) -> Unit,
    )

    fun applyRemoteAnswer(sdp: String)
    fun addRemoteIceCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int?)
    fun setMuted(muted: Boolean)
    fun setAudioRoute(route: VoiceAudioRoute)
    fun selectInputDevice(id: String) = Unit
    fun selectOutputDevice(id: String) = Unit
    fun refreshDevices(): Pair<List<VoiceAudioDevice>, List<VoiceAudioDevice>> = emptyList<VoiceAudioDevice>() to emptyList()
    fun availableAudioRoutes(): List<VoiceAudioRoute> = listOf(VoiceAudioRoute.EARPIECE, VoiceAudioRoute.SPEAKER)
    fun playRingtone()
    fun playRingback()
    fun stopTones()
    fun stopSession()
}

class VoiceCallController(
    private val scope: CoroutineScope,
    private val transport: VoiceSignalingTransport,
    private val mediaEngine: VoiceMediaEngine,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val endedDismissDelayMs: Long = 1_200L,
) {
    private val _state = MutableStateFlow(VoiceCallUiState())
    val state: StateFlow<VoiceCallUiState> = _state.asStateFlow()

    private var timerJob: Job? = null
    private var dismissJob: Job? = null
    private var activeMediaCallId: String? = null
    private val pendingIce = ArrayList<VoiceSignalMessage>()
    private var remoteAnswerApplied = false

    fun updateSidecarStatus(status: VoiceSidecarStatus) {
        _state.update { current ->
            val nextGroups = if (status.groupCallStatuses.isNotEmpty() || !status.ntqqLoggedIn) {
                status.groupCallStatuses.filter { it.active && it.memberCount > 0 }.associateBy { it.groupCode }
            } else {
                current.groupCallStatuses
            }
            current.copy(sidecarStatus = status, groupCallStatuses = nextGroups)
        }
    }

    fun refreshStatus() {
        scope.launch {
            val status = transport.getStatus() ?: return@launch
            updateSidecarStatus(status)
        }
    }

    fun refreshGroupStatuses() {
        scope.launch {
            val statuses = transport.getGroupStatuses()
            onGroupStatusesSync(statuses)
        }
    }

    fun onGroupStatusesSync(statuses: List<VoiceGroupCallStatus>) {
        val nextMap = statuses.filter { it.active && it.memberCount > 0 }.associateBy { it.groupCode }
        _state.update { it.copy(groupCallStatuses = nextMap) }
    }

    fun onGroupCallStatusUpdated(status: VoiceGroupCallStatus) {
        if (status.groupCode <= 0L) return
        _state.update { current ->
            val nextMap = current.groupCallStatuses.toMutableMap()
            if (status.active && status.memberCount > 0) {
                nextMap[status.groupCode] = status
            } else {
                nextMap.remove(status.groupCode)
            }
            current.copy(groupCallStatuses = nextMap)
        }
    }

    fun onParticipantsUpdated(event: VoiceParticipantsEvent) {
        _state.update { current ->
            if (current.callKind != VoiceCallKind.GROUP || current.phase == VoiceCallPhase.IDLE) {
                return@update current
            }
            if (event.groupCode > 0L && current.groupCode > 0L && event.groupCode != current.groupCode) {
                return@update current
            }
            current.copy(participants = event.participants)
        }
    }

    fun groupCallStatusFor(groupCode: Long): VoiceGroupCallStatus? =
        _state.value.groupCallStatuses[groupCode]?.takeIf { it.active && it.memberCount > 0 }

    fun refreshAudioDevices() {
        val (inputs, outputs) = mediaEngine.refreshDevices()
        val routes = mediaEngine.availableAudioRoutes()
        _state.update {
            it.copy(
                inputDevices = inputs,
                outputDevices = outputs,
                availableRoutes = routes,
                selectedInputId = it.selectedInputId ?: inputs.firstOrNull { d -> d.isDefault }?.id ?: inputs.firstOrNull()?.id,
                selectedOutputId = it.selectedOutputId ?: outputs.firstOrNull { d -> d.isDefault }?.id ?: outputs.firstOrNull()?.id,
            )
        }
    }

    fun dial(peerUin: Long, peerName: String, avatarUrl: String) {
        if (peerUin <= 0L) return
        if (_state.value.phase != VoiceCallPhase.IDLE && _state.value.phase != VoiceCallPhase.ENDED) {
            expandFromFloating()
            return
        }
        dismissJob?.cancel()
        refreshAudioDevices()
        _state.value = VoiceCallUiState(
            phase = VoiceCallPhase.DIALING,
            callKind = VoiceCallKind.C2C,
            direction = VoiceCallDirection.OUTGOING,
            peerUin = peerUin,
            peerName = peerName.ifBlank { peerUin.toString() },
            avatarUrl = avatarUrl,
            presentationMode = VoicePresentationMode.FULL,
            statusText = "正在呼叫…",
            availableRoutes = mediaEngine.availableAudioRoutes(),
            inputDevices = _state.value.inputDevices,
            outputDevices = _state.value.outputDevices,
            selectedInputId = _state.value.selectedInputId,
            selectedOutputId = _state.value.selectedOutputId,
            sidecarStatus = _state.value.sidecarStatus,
            groupCallStatuses = _state.value.groupCallStatuses,
        )
        mediaEngine.playRingback()

        scope.launch {
            val result = transport.dial(peerUin)
            if (result.isFailure) {
                val errMsg = result.exceptionOrNull()?.message ?: "dial_failed"
                if (errMsg.contains("ntqq_not_logged_in")) {
                    val (_, qr) = transport.getLoginQr()
                    _state.update {
                        it.copy(
                            statusText = "语音 Sidecar 需要扫码登录",
                            errorMessage = errMsg,
                            loginQrBase64 = qr,
                        )
                    }
                    mediaEngine.stopTones()
                    return@launch
                }
                finishCallLocally("呼叫失败: ${friendlyError(errMsg)}")
                return@launch
            }
            val callId = result.getOrThrow()
            _state.update {
                if (it.phase == VoiceCallPhase.IDLE || it.phase == VoiceCallPhase.ENDED) it
                else it.copy(callId = callId, statusText = "等待对方接听…")
            }
            startMedia(callId)
        }
    }

    fun joinGroupCall(groupCode: Long, groupName: String, avatarUrl: String, startMuted: Boolean = false) {
        if (groupCode <= 0L) return
        val current = _state.value
        if (current.phase != VoiceCallPhase.IDLE && current.phase != VoiceCallPhase.ENDED) {
            if (current.callKind == VoiceCallKind.GROUP && current.groupCode == groupCode) {
                expandFromFloating()
            }
            return
        }
        dismissJob?.cancel()
        refreshAudioDevices()
        val ongoing = current.groupCallStatuses[groupCode]
        val initialStatus = if (ongoing != null && ongoing.active) "正在加入群语音…" else "正在发起群语音…"
        _state.value = VoiceCallUiState(
            phase = VoiceCallPhase.CONNECTING,
            callKind = VoiceCallKind.GROUP,
            direction = VoiceCallDirection.OUTGOING,
            peerUin = groupCode,
            groupCode = groupCode,
            peerName = groupName.ifBlank { groupCode.toString() },
            avatarUrl = avatarUrl,
            muted = startMuted,
            presentationMode = VoicePresentationMode.FULL,
            statusText = initialStatus,
            availableRoutes = mediaEngine.availableAudioRoutes(),
            inputDevices = _state.value.inputDevices,
            outputDevices = _state.value.outputDevices,
            selectedInputId = _state.value.selectedInputId,
            selectedOutputId = _state.value.selectedOutputId,
            sidecarStatus = _state.value.sidecarStatus,
            groupCallStatuses = _state.value.groupCallStatuses,
        )
        if (startMuted) {
            mediaEngine.setMuted(true)
        }

        scope.launch {
            val result = transport.joinGroup(groupCode, groupName)
            if (result.isFailure) {
                val errMsg = result.exceptionOrNull()?.message ?: "group_join_failed"
                if (errMsg.contains("ntqq_not_logged_in")) {
                    val (_, qr) = transport.getLoginQr()
                    _state.update {
                        it.copy(
                            statusText = "语音 Sidecar 需要扫码登录",
                            errorMessage = errMsg,
                            loginQrBase64 = qr,
                        )
                    }
                    return@launch
                }
                finishCallLocally("加入群语音失败: ${friendlyError(errMsg)}")
                return@launch
            }
            val callId = result.getOrThrow()
            _state.update {
                if (it.phase == VoiceCallPhase.IDLE || it.phase == VoiceCallPhase.ENDED) it
                else it.copy(callId = callId)
            }
            if (startMuted) {
                transport.setMute(true)
            }
            startMedia(callId)
        }
    }

    fun switchToGroupCall(groupCode: Long, groupName: String, avatarUrl: String, startMuted: Boolean = false) {
        if (groupCode <= 0L) return
        val current = _state.value
        if (current.phase == VoiceCallPhase.IDLE || current.phase == VoiceCallPhase.ENDED) {
            joinGroupCall(groupCode, groupName, avatarUrl, startMuted)
            return
        }
        if (current.callKind == VoiceCallKind.GROUP && current.groupCode == groupCode) {
            expandFromFloating()
            return
        }
        val prevCallId = current.callId.takeIf { it.isNotEmpty() }
        val prevIsGroup = current.callKind == VoiceCallKind.GROUP
        mediaEngine.stopTones()
        mediaEngine.stopSession()
        timerJob?.cancel()
        timerJob = null
        activeMediaCallId = null
        remoteAnswerApplied = false
        pendingIce.clear()
        dismissJob?.cancel()
        _state.update { it.copy(phase = VoiceCallPhase.IDLE, callId = "", participants = emptyList()) }
        scope.launch {
            if (prevCallId != null) {
                transport.sendSignal(VoiceSignalMessage(callId = prevCallId, type = "close"))
            }
            if (prevIsGroup) {
                transport.leaveGroup(prevCallId)
            } else {
                transport.hangup(prevCallId)
            }
            joinGroupCall(groupCode, groupName, avatarUrl, startMuted)
        }
    }

    fun leaveGroupCall() {
        val current = _state.value
        if (current.phase == VoiceCallPhase.IDLE) return
        val callId = current.callId.takeIf { it.isNotEmpty() }
        mediaEngine.stopTones()
        if (callId != null) {
            scope.launch {
                transport.sendSignal(VoiceSignalMessage(callId = callId, type = "close"))
            }
        }
        scope.launch {
            transport.leaveGroup(callId)
        }
        // Only exit local participation; keep groupCallStatuses intact so ongoing rooms remain joinable.
        finishCallLocally("已退出群语音")
    }

    fun onIncoming(incoming: VoiceIncomingCall, resolvedName: String?, resolvedAvatar: String?) {
        if (_state.value.phase != VoiceCallPhase.IDLE && _state.value.phase != VoiceCallPhase.ENDED) {
            return
        }
        dismissJob?.cancel()
        refreshAudioDevices()
        val displayName = resolvedName?.takeIf { it.isNotBlank() }
            ?: incoming.peerName?.takeIf { it.isNotBlank() }
            ?: incoming.peerUin.toString()
        _state.value = VoiceCallUiState(
            phase = VoiceCallPhase.RINGING,
            callKind = VoiceCallKind.C2C,
            direction = VoiceCallDirection.INCOMING,
            callId = incoming.callId,
            peerUin = incoming.peerUin,
            peerName = displayName,
            avatarUrl = resolvedAvatar.orEmpty(),
            presentationMode = VoicePresentationMode.FULL,
            statusText = "语音来电",
            availableRoutes = mediaEngine.availableAudioRoutes(),
            inputDevices = _state.value.inputDevices,
            outputDevices = _state.value.outputDevices,
            selectedInputId = _state.value.selectedInputId,
            selectedOutputId = _state.value.selectedOutputId,
            sidecarStatus = _state.value.sidecarStatus,
            groupCallStatuses = _state.value.groupCallStatuses,
        )
        mediaEngine.playRingtone()
    }

    fun accept() {
        val current = _state.value
        if (current.phase != VoiceCallPhase.RINGING) return
        mediaEngine.stopTones()
        _state.update {
            it.copy(
                phase = VoiceCallPhase.CONNECTING,
                presentationMode = if (it.presentationMode == VoicePresentationMode.FLOATING) {
                    VoicePresentationMode.FLOATING
                } else {
                    VoicePresentationMode.FULL
                },
                statusText = "正在接通…",
            )
        }
        scope.launch {
            val result = transport.accept(current.callId)
            if (result.isFailure) {
                val err = result.exceptionOrNull()?.message ?: "accept_failed"
                finishCallLocally(if (err == "already_handled") "已在其他设备接听" else "接听失败: ${friendlyError(err)}")
                return@launch
            }
            val acceptedId = result.getOrNull().orEmpty().ifEmpty { current.callId }
            _state.update { it.copy(callId = acceptedId) }
            startMedia(acceptedId)
        }
    }

    fun reject() {
        val current = _state.value
        if (current.phase != VoiceCallPhase.RINGING) return
        mediaEngine.stopTones()
        scope.launch {
            transport.reject(current.callId)
        }
        finishCallLocally("已拒接")
    }

    fun hangup() {
        val current = _state.value
        if (current.phase == VoiceCallPhase.IDLE) return
        if (current.callKind == VoiceCallKind.GROUP) {
            leaveGroupCall()
            return
        }
        val callId = current.callId.takeIf { it.isNotEmpty() }
        mediaEngine.stopTones()
        if (callId != null) {
            scope.launch {
                transport.sendSignal(VoiceSignalMessage(callId = callId, type = "close"))
            }
        }
        scope.launch {
            transport.hangup(callId)
        }
        finishCallLocally("通话已结束")
    }

    fun toggleMute() {
        setMuted(!_state.value.muted)
    }

    fun setMuted(muted: Boolean) {
        if (_state.value.muted == muted) return
        mediaEngine.setMuted(muted)
        _state.update { it.copy(muted = muted) }
        scope.launch {
            transport.setMute(muted)
        }
    }

    fun setAudioRoute(route: VoiceAudioRoute) {
        mediaEngine.setAudioRoute(route)
        _state.update { it.copy(audioRoute = route) }
    }

    fun cycleAudioRoute() {
        val routes = _state.value.availableRoutes.ifEmpty { listOf(VoiceAudioRoute.EARPIECE, VoiceAudioRoute.SPEAKER) }
        val idx = routes.indexOf(_state.value.audioRoute)
        val next = routes[(idx + 1).mod(routes.size)]
        setAudioRoute(next)
    }

    fun selectInputDevice(id: String) {
        mediaEngine.selectInputDevice(id)
        _state.update { it.copy(selectedInputId = id) }
    }

    fun selectOutputDevice(id: String) {
        mediaEngine.selectOutputDevice(id)
        _state.update { it.copy(selectedOutputId = id) }
    }

    fun minimizeToFloating() {
        if (_state.value.phase == VoiceCallPhase.IDLE || _state.value.phase == VoiceCallPhase.ENDED) return
        _state.update { it.copy(presentationMode = VoicePresentationMode.FLOATING) }
    }

    fun expandFromFloating() {
        if (_state.value.phase == VoiceCallPhase.IDLE) return
        _state.update { it.copy(presentationMode = VoicePresentationMode.FULL) }
    }

    fun dismissQrOverlay() {
        _state.update { it.copy(loginQrBase64 = null) }
        if (_state.value.phase == VoiceCallPhase.DIALING && _state.value.callId.isEmpty()) {
            finishCallLocally("已取消")
        }
    }

    fun onStateChanged(event: VoiceStateEvent) {
        val current = _state.value
        if (event.handledElsewhere) {
            if (current.callId.isEmpty() || current.callId == event.callId) {
                finishCallLocally("已在其他设备接听")
            }
            return
        }
        when (event.state) {
            VoiceCallPhase.CONNECTING -> {
                if (current.phase == VoiceCallPhase.DIALING || current.phase == VoiceCallPhase.RINGING) {
                    _state.update {
                        it.copy(
                            callId = event.callId.ifEmpty { it.callId },
                            phase = VoiceCallPhase.CONNECTING,
                            statusText = "正在建立语音通道…",
                        )
                    }
                }
            }
            VoiceCallPhase.ACTIVE -> {
                if (current.phase == VoiceCallPhase.IDLE) return
                mediaEngine.stopTones()
                val connectedMs = if (current.connectedAtMs > 0L) current.connectedAtMs else nowMs()
                val isGroup = event.callKind == VoiceCallKind.GROUP || current.callKind == VoiceCallKind.GROUP
                _state.update {
                    it.copy(
                        callId = event.callId.ifEmpty { it.callId },
                        callKind = if (isGroup) VoiceCallKind.GROUP else it.callKind,
                        groupCode = if (event.groupCode > 0L) event.groupCode else it.groupCode,
                        phase = VoiceCallPhase.ACTIVE,
                        connectedAtMs = connectedMs,
                        statusText = if (isGroup) "群语音中" else "通话中",
                    )
                }
                startTimerIfNeeded(connectedMs)
            }
            VoiceCallPhase.ENDED, VoiceCallPhase.IDLE -> {
                if (current.phase != VoiceCallPhase.IDLE && current.phase != VoiceCallPhase.ENDED) {
                    finishCallLocally(friendlyEndReason(event.reason))
                }
            }
            else -> Unit
        }
    }

    fun onSignal(signal: VoiceSignalMessage) {
        if (signal.callId.isNotEmpty() && _state.value.callId.isNotEmpty() && signal.callId != _state.value.callId) {
            return
        }
        when (signal.type) {
            "answer" -> {
                val sdp = signal.sdp ?: return
                remoteAnswerApplied = true
                mediaEngine.applyRemoteAnswer(sdp)
                val queued = ArrayList(pendingIce)
                pendingIce.clear()
                queued.forEach {
                    val cand = it.candidate ?: return@forEach
                    mediaEngine.addRemoteIceCandidate(cand, it.sdpMid, it.sdpMLineIndex)
                }
            }
            "ice" -> {
                val cand = signal.candidate ?: return
                if (remoteAnswerApplied) {
                    mediaEngine.addRemoteIceCandidate(cand, signal.sdpMid, signal.sdpMLineIndex)
                } else {
                    pendingIce.add(signal)
                }
            }
            "state" -> {
                val ice = signal.iceConnectionState
                if (!ice.isNullOrEmpty()) {
                    _state.update { it.copy(quality = it.quality.copy(iceState = ice)) }
                }
            }
            "error" -> {
                val err = signal.error ?: "media_error"
                _state.update { it.copy(errorMessage = err) }
            }
        }
    }

    fun onBridgeDisconnected() {
        _state.update { it.copy(sidecarStatus = it.sidecarStatus.copy(connected = false)) }
        if (_state.value.phase != VoiceCallPhase.IDLE && _state.value.phase != VoiceCallPhase.ENDED) {
            _state.update { it.copy(statusText = "信令重连中…") }
        }
    }

    private suspend fun startMedia(callId: String) {
        if (activeMediaCallId == callId) return
        activeMediaCallId = callId
        remoteAnswerApplied = false
        pendingIce.clear()
        val iceServers = transport.getIceServers()
        mediaEngine.startOffer(
            callId = callId,
            iceServers = iceServers,
            onLocalOffer = { sdp ->
                scope.launch {
                    transport.sendSignal(VoiceSignalMessage(callId = callId, type = "offer", sdp = sdp))
                }
            },
            onLocalIce = { cand, sdpMid, sdpMLineIndex ->
                scope.launch {
                    transport.sendSignal(
                        VoiceSignalMessage(
                            callId = callId,
                            type = "ice",
                            candidate = cand,
                            sdpMid = sdpMid,
                            sdpMLineIndex = sdpMLineIndex,
                        ),
                    )
                }
            },
            onQualityUpdate = { quality ->
                _state.update {
                    if (it.callId == callId || activeMediaCallId == callId) {
                        it.copy(quality = quality)
                    } else {
                        it
                    }
                }
            },
            onMediaError = { err ->
                _state.update { it.copy(errorMessage = err) }
            },
        )
    }

    private fun startTimerIfNeeded(connectedAtMs: Long) {
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            while (isActive && _state.value.phase == VoiceCallPhase.ACTIVE) {
                val secs = ((nowMs() - connectedAtMs) / 1000L).coerceAtLeast(0L)
                _state.update { it.copy(elapsedSeconds = secs) }
                delay(500L)
            }
        }
    }

    private fun finishCallLocally(statusText: String) {
        timerJob?.cancel()
        timerJob = null
        activeMediaCallId = null
        remoteAnswerApplied = false
        pendingIce.clear()
        mediaEngine.stopTones()
        mediaEngine.stopSession()

        _state.update {
            it.copy(
                phase = VoiceCallPhase.ENDED,
                statusText = statusText,
                muted = false,
                quality = it.quality.copy(remoteAudioLevel = 0f, localAudioLevel = 0f),
            )
        }
        dismissJob?.cancel()
        dismissJob = scope.launch {
            if (endedDismissDelayMs > 0L) {
                delay(endedDismissDelayMs)
            }
            _state.update { prev ->
                if (prev.phase == VoiceCallPhase.ENDED) {
                    VoiceCallUiState(
                        sidecarStatus = prev.sidecarStatus,
                        availableRoutes = prev.availableRoutes,
                        inputDevices = prev.inputDevices,
                        outputDevices = prev.outputDevices,
                        selectedInputId = prev.selectedInputId,
                        selectedOutputId = prev.selectedOutputId,
                        groupCallStatuses = prev.groupCallStatuses,
                    )
                } else {
                    prev
                }
            }
        }
    }

    private fun friendlyError(code: String): String = when {
        code.contains("busy") -> "当前正在通话中"
        code.contains("buddy_not_found") -> "未在语音侧找到该好友"
        code.contains("voice_disabled") -> "服务端未启用语音通话"
        code.contains("sidecar") -> "语音服务离线"
        code.contains("already_handled") -> "已在其他设备处理"
        else -> code
    }

    private fun friendlyEndReason(reason: String?): String = when (reason) {
        "local_hangup" -> "通话已结束"
        "local_leave" -> "已退出群语音"
        "local_reject" -> "已拒接"
        "dial_timeout" -> "对方无人接听"
        "group_join_timeout" -> "加入群语音超时"
        "client_disconnected" -> "连接中断，已退出"
        "s2c_action_14", "sso_logout", "av_window_closing", "call_info_cleared" -> "对方已挂断"
        else -> "通话已结束"
    }
}
