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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong

data class VoiceLoginQrResult(
    val loggedIn: Boolean,
    val qrBase64: String? = null,
    val error: String? = null,
    val restarting: Boolean = false,
)

interface VoiceSignalingTransport {
    suspend fun getStatus(): VoiceSidecarStatus?
    suspend fun getIceServers(): List<VoiceIceServer>
    suspend fun getLoginQr(): Pair<Boolean, String?>
    suspend fun getLoginQrDetailed(refresh: Boolean = false): VoiceLoginQrResult {
        val (loggedIn, qr) = getLoginQr()
        return VoiceLoginQrResult(loggedIn = loggedIn, qrBase64 = qr)
    }
    suspend fun relogin(): VoiceLoginQrResult =
        VoiceLoginQrResult(loggedIn = false, error = "relogin_unsupported")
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
    fun prepareForCall(callKind: VoiceCallKind) = Unit
    fun preferredAudioRoute(): VoiceAudioRoute = availableAudioRoutes().firstOrNull() ?: VoiceAudioRoute.DEFAULT
    fun playRingtone()
    fun playRingback()
    fun stopTones()
    fun stopSession()
    fun stopSessionForCall(callId: String) = stopSession()
    fun notifyMicrophonePermissionResult(granted: Boolean) = Unit

    /**
     * Releases all persistent native/audio resources (e.g., WebRTC PeerConnectionFactory,
     * AudioDeviceModule, internal coroutine scopes) when the owning controller/store is torn down.
     */
    fun release() = Unit
}

class VoiceCallController(
    private val scope: CoroutineScope,
    private val transport: VoiceSignalingTransport,
    private val mediaEngine: VoiceMediaEngine,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val endedDismissDelayMs: Long = 1_200L,
    private val mediaConnectTimeoutMs: Long = 18_000L,
) {
    private val _state = MutableStateFlow(VoiceCallUiState())
    val state: StateFlow<VoiceCallUiState> = _state.asStateFlow()

    private val stateLock = Any()
    private val attemptCounter = AtomicLong(0L)
    private val qrFetchCounter = AtomicLong(0L)
    private var timerJob: Job? = null
    private var dismissJob: Job? = null
    private var mediaJob: Job? = null
    private var mediaWatchdogJob: Job? = null
    private var iceFailureJob: Job? = null
    private var qrFetchJob: Job? = null
    private var reloginInFlight = false
    private var loginQrPromptDismissed = false
    private var activeMediaCallId: String? = null
    private val pendingIce = ArrayList<VoiceSignalMessage>()
    private var remoteAnswerApplied = false

    private fun beginAttempt(): Long {
        val next = attemptCounter.incrementAndGet()
        val (oldMedia, oldDismiss, oldWatchdog, oldIceFail) = synchronized(stateLock) {
            val m = mediaJob
            mediaJob = null
            val d = dismissJob
            dismissJob = null
            val w = mediaWatchdogJob
            mediaWatchdogJob = null
            val f = iceFailureJob
            iceFailureJob = null
            arrayOf(m, d, w, f)
        }
        oldMedia?.cancel()
        oldDismiss?.cancel()
        oldWatchdog?.cancel()
        oldIceFail?.cancel()
        return next
    }

    private fun invalidateAttempt() {
        attemptCounter.incrementAndGet()
    }

    private fun isCurrentAttempt(id: Long): Boolean = attemptCounter.get() == id

    fun onMicrophonePermissionResult(granted: Boolean) {
        mediaEngine.notifyMicrophonePermissionResult(granted)
    }

    private fun cancelQrFetch(resetDismissed: Boolean? = null) {
        qrFetchCounter.incrementAndGet()
        val oldJob = synchronized(stateLock) {
            if (resetDismissed != null) {
                loginQrPromptDismissed = resetDismissed
            }
            reloginInFlight = false
            val j = qrFetchJob
            qrFetchJob = null
            j
        }
        oldJob?.cancel()
    }

    fun updateSidecarStatus(status: VoiceSidecarStatus) {
        val nextGroups = status.groupCallStatuses
            .filter { it.active && it.memberCount > 0 }
            .associateBy { it.groupCode }
        if (status.ntqqLoggedIn) {
            if (synchronized(stateLock) { reloginInFlight }) {
                _state.update { current ->
                    current.copy(sidecarStatus = status, groupCallStatuses = nextGroups)
                }
                return
            }
            val wasWaitingForQrInCall = _state.value.let { current ->
                (current.loginQrVisible || current.loginQrBase64 != null) &&
                    (current.phase == VoiceCallPhase.DIALING || current.phase == VoiceCallPhase.CONNECTING) &&
                    current.callId.isEmpty()
            }
            cancelQrFetch(resetDismissed = false)
            _state.update { current ->
                current.copy(
                    sidecarStatus = status,
                    groupCallStatuses = nextGroups,
                    loginQrBase64 = null,
                    loginQrVisible = false,
                    loginQrLoading = false,
                    loginQrError = null,
                )
            }
            if (wasWaitingForQrInCall) {
                finishCallLocally("语音 Sidecar 已登录，请重新发起通话")
            }
            return
        }

        if (!status.enabled || !status.connected) {
            cancelQrFetch(resetDismissed = false)
            _state.update { current ->
                current.copy(
                    sidecarStatus = status,
                    groupCallStatuses = nextGroups,
                    loginQrBase64 = null,
                    loginQrVisible = false,
                    loginQrLoading = false,
                    loginQrError = null,
                )
            }
            return
        }

        // Do not auto-pop login QR while idle; only prompt when the user initiates a call.
        _state.update { current ->
            current.copy(sidecarStatus = status, groupCallStatuses = nextGroups)
        }
    }

    fun requestLoginQr(forceRefresh: Boolean = false) {
        val reqId = qrFetchCounter.incrementAndGet()
        val previousJob = synchronized(stateLock) {
            loginQrPromptDismissed = false
            val old = qrFetchJob
            qrFetchJob = null
            old
        }
        previousJob?.cancel()
        _state.update {
            it.copy(
                loginQrVisible = true,
                loginQrLoading = true,
                loginQrError = null,
            )
        }
        val job = scope.launch {
            val result = try {
                Result.success(transport.getLoginQrDetailed(refresh = forceRefresh))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Result.failure(error)
            }
            if (qrFetchCounter.get() != reqId) return@launch
            if (result.isFailure) {
                val msg = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: "未知错误"
                _state.update {
                    if (qrFetchCounter.get() != reqId) it
                    else it.copy(
                        loginQrLoading = false,
                        loginQrError = "获取二维码失败：$msg",
                    )
                }
                return@launch
            }
            val qrResult = result.getOrThrow()
            if (qrResult.loggedIn) {
                _state.update {
                    if (qrFetchCounter.get() != reqId) it
                    else it.copy(
                        loginQrBase64 = null,
                        loginQrVisible = false,
                        loginQrLoading = false,
                        loginQrError = null,
                    )
                }
                refreshStatus()
            } else if (!qrResult.qrBase64.isNullOrBlank()) {
                _state.update {
                    if (qrFetchCounter.get() != reqId) it
                    else it.copy(
                        loginQrBase64 = qrResult.qrBase64,
                        loginQrVisible = true,
                        loginQrLoading = false,
                        loginQrError = null,
                    )
                }
            } else {
                val detail = qrResult.error?.takeIf { it.isNotBlank() }
                _state.update {
                    if (qrFetchCounter.get() != reqId) it
                    else it.copy(
                        loginQrVisible = true,
                        loginQrLoading = false,
                        loginQrError = formatQrError(detail),
                    )
                }
            }
        }
        val shouldCancel = synchronized(stateLock) {
            if (qrFetchCounter.get() != reqId) {
                true
            } else {
                qrFetchJob = job
                false
            }
        }
        if (shouldCancel) {
            job.cancel()
        }
    }

    fun reloginSidecar(retryDelayMs: Long = 1_800L, maxPollAttempts: Int = 6) {
        val currentPhase = _state.value.phase
        if (currentPhase != VoiceCallPhase.IDLE && currentPhase != VoiceCallPhase.ENDED) {
            return
        }
        val reqId = qrFetchCounter.incrementAndGet()
        val previousJob = synchronized(stateLock) {
            loginQrPromptDismissed = false
            reloginInFlight = true
            val old = qrFetchJob
            qrFetchJob = null
            old
        }
        previousJob?.cancel()
        _state.update {
            it.copy(
                loginQrBase64 = null,
                loginQrVisible = true,
                loginQrLoading = true,
                loginQrError = null,
            )
        }
        val job = scope.launch {
            try {
                val result = try {
                    Result.success(transport.relogin())
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    Result.failure(error)
                }
                if (qrFetchCounter.get() != reqId) return@launch
                if (result.isFailure) {
                    val msg = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: "未知错误"
                    _state.update {
                        if (qrFetchCounter.get() != reqId) it
                        else it.copy(
                            loginQrLoading = false,
                            loginQrError = "重新登录失败：$msg",
                        )
                    }
                    return@launch
                }
                val reloginRes = result.getOrThrow()
                if (!reloginRes.error.isNullOrBlank() && reloginRes.qrBase64.isNullOrBlank() && !reloginRes.restarting) {
                    _state.update {
                        if (qrFetchCounter.get() != reqId) it
                        else it.copy(
                            loginQrVisible = true,
                            loginQrLoading = false,
                            loginQrError = formatQrError(reloginRes.error),
                        )
                    }
                    return@launch
                }

                // Sidecar relogin succeeded; reflect logged-out state immediately while presenting fresh QR.
                _state.update {
                    if (qrFetchCounter.get() != reqId) it
                    else it.copy(
                        sidecarStatus = it.sidecarStatus.copy(
                            ntqqLoggedIn = false,
                            selfUin = null,
                            groupCallStatuses = emptyList(),
                        ),
                        groupCallStatuses = emptyMap(),
                    )
                }
                synchronized(stateLock) {
                    if (qrFetchCounter.get() == reqId) {
                        reloginInFlight = false
                    }
                }

                if (!reloginRes.qrBase64.isNullOrBlank()) {
                    _state.update {
                        if (qrFetchCounter.get() != reqId) it
                        else it.copy(
                            loginQrBase64 = reloginRes.qrBase64,
                            loginQrVisible = true,
                            loginQrLoading = false,
                            loginQrError = null,
                        )
                    }
                    return@launch
                }

                // NTQQ is transitioning or restarting into login window; poll for fresh QR.
                var lastError: String? = reloginRes.error
                for (attempt in 0 until maxPollAttempts.coerceAtLeast(1)) {
                    if (qrFetchCounter.get() != reqId) return@launch
                    if (attempt > 0 || reloginRes.restarting) {
                        delay(retryDelayMs.coerceAtLeast(0L))
                    }
                    if (qrFetchCounter.get() != reqId) return@launch
                    val qrResult = try {
                        transport.getLoginQrDetailed(refresh = true)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        VoiceLoginQrResult(loggedIn = false, error = error.message)
                    }
                    if (qrFetchCounter.get() != reqId) return@launch
                    if (qrResult.loggedIn) {
                        _state.update {
                            if (qrFetchCounter.get() != reqId) it
                            else it.copy(
                                loginQrBase64 = null,
                                loginQrVisible = false,
                                loginQrLoading = false,
                                loginQrError = null,
                            )
                        }
                        refreshStatus()
                        return@launch
                    }
                    if (!qrResult.qrBase64.isNullOrBlank()) {
                        _state.update {
                            if (qrFetchCounter.get() != reqId) it
                            else it.copy(
                                loginQrBase64 = qrResult.qrBase64,
                                loginQrVisible = true,
                                loginQrLoading = false,
                                loginQrError = null,
                            )
                        }
                        return@launch
                    }
                    lastError = qrResult.error
                }

                _state.update {
                    if (qrFetchCounter.get() != reqId) it
                    else it.copy(
                        loginQrVisible = true,
                        loginQrLoading = false,
                        loginQrError = formatQrError(lastError),
                    )
                }
            } finally {
                synchronized(stateLock) {
                    if (qrFetchCounter.get() == reqId) {
                        reloginInFlight = false
                    }
                }
            }
        }
        val shouldCancel = synchronized(stateLock) {
            if (qrFetchCounter.get() != reqId) {
                true
            } else {
                qrFetchJob = job
                false
            }
        }
        if (shouldCancel) {
            job.cancel()
        }
    }

    private fun formatQrError(detail: String?): String = when (detail) {
        null, "" -> "暂时无法获取二维码，请点击刷新重试"
        "login_window_not_found" -> "未找到 NTQQ 登录窗口，请稍后点击刷新"
        "qr_not_ready" -> "二维码尚未就绪，请点击刷新重试"
        "voice_disabled" -> "服务端未启用语音通话"
        "call_busy" -> "当前正在通话中，请先结束通话后再重新登录"
        "relogin_unsupported" -> "当前 Bifröst 服务端暂不支持远程重新登录，请更新服务端"
        else -> "暂时无法获取二维码（$detail），请点击刷新重试"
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
            if (event.callId.isNotBlank() && current.callId.isNotBlank() && event.callId != current.callId) {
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

    fun refreshAudioDevices(resetAudioRouteToPreferred: Boolean = false) {
        val (inputs, outputs) = mediaEngine.refreshDevices()
        val routes = mediaEngine.availableAudioRoutes()
        val preferredRoute = mediaEngine.preferredAudioRoute()
        var chosenInput: String? = null
        var chosenOutput: String? = null
        _state.update {
            chosenInput = it.selectedInputId?.takeIf { id -> inputs.any { d -> d.id == id } }
                ?: inputs.firstOrNull { d -> d.isDefault }?.id
                ?: inputs.firstOrNull()?.id
            chosenOutput = it.selectedOutputId?.takeIf { id -> outputs.any { d -> d.id == id } }
                ?: outputs.firstOrNull { d -> d.isDefault }?.id
                ?: outputs.firstOrNull()?.id
            val nextRoute = if (!resetAudioRouteToPreferred && it.audioRoute in routes) {
                it.audioRoute
            } else {
                preferredRoute
            }
            it.copy(
                inputDevices = inputs,
                outputDevices = outputs,
                availableRoutes = routes,
                audioRoute = nextRoute,
                selectedInputId = chosenInput,
                selectedOutputId = chosenOutput,
            )
        }
        chosenInput?.let { mediaEngine.selectInputDevice(it) }
        chosenOutput?.let { mediaEngine.selectOutputDevice(it) }
    }

    fun dial(peerUin: Long, peerName: String, avatarUrl: String) {
        if (peerUin <= 0L) return
        if (_state.value.phase != VoiceCallPhase.IDLE && _state.value.phase != VoiceCallPhase.ENDED) {
            expandFromFloating()
            return
        }
        val attempt = beginAttempt()
        mediaEngine.prepareForCall(VoiceCallKind.C2C)
        mediaEngine.setMuted(false)
        refreshAudioDevices(resetAudioRouteToPreferred = true)
        _state.value = VoiceCallUiState(
            phase = VoiceCallPhase.DIALING,
            callKind = VoiceCallKind.C2C,
            direction = VoiceCallDirection.OUTGOING,
            peerUin = peerUin,
            peerName = peerName.ifBlank { peerUin.toString() },
            avatarUrl = avatarUrl,
            audioRoute = _state.value.audioRoute,
            presentationMode = VoicePresentationMode.FULL,
            statusText = "正在呼叫…",
            availableRoutes = _state.value.availableRoutes.ifEmpty { mediaEngine.availableAudioRoutes() },
            inputDevices = _state.value.inputDevices,
            outputDevices = _state.value.outputDevices,
            selectedInputId = _state.value.selectedInputId,
            selectedOutputId = _state.value.selectedOutputId,
            sidecarStatus = _state.value.sidecarStatus,
            groupCallStatuses = _state.value.groupCallStatuses,
        )
        mediaEngine.playRingback()

        scope.launch {
            val result = try {
                transport.dial(peerUin)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Result.failure<String>(error)
            }
            if (!isCurrentAttempt(attempt)) {
                val staleCallId = result.getOrNull().orEmpty()
                if (staleCallId.isNotBlank()) {
                    runCatching { transport.hangup(staleCallId) }
                }
                return@launch
            }
            if (result.isFailure) {
                val errMsg = result.exceptionOrNull()?.message ?: "dial_failed"
                if (errMsg.contains("ntqq_not_logged_in")) {
                    val qrResult = try {
                        transport.getLoginQrDetailed(refresh = false)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        VoiceLoginQrResult(loggedIn = false, error = error.message)
                    }
                    if (!isCurrentAttempt(attempt)) return@launch
                    _state.update {
                        if (isCurrentAttempt(attempt)) {
                            it.copy(
                                statusText = "语音 Sidecar 需要扫码登录",
                                errorMessage = errMsg,
                                loginQrBase64 = qrResult.qrBase64,
                                loginQrVisible = true,
                                loginQrLoading = false,
                                loginQrError = if (qrResult.qrBase64.isNullOrBlank()) formatQrError(qrResult.error) else null,
                            )
                        } else {
                            it
                        }
                    }
                    if (isCurrentAttempt(attempt)) {
                        mediaEngine.stopTones()
                    }
                    return@launch
                }
                finishCallLocally("呼叫失败: ${friendlyError(errMsg)}")
                return@launch
            }
            val callId = result.getOrThrow()
            if (callId.isBlank()) {
                finishCallLocally("呼叫失败: 服务端未返回通话编号")
                return@launch
            }
            _state.update {
                if (!isCurrentAttempt(attempt) || it.phase == VoiceCallPhase.IDLE || it.phase == VoiceCallPhase.ENDED) it
                else it.copy(callId = callId, statusText = "等待对方接听…")
            }
            if (isCurrentAttempt(attempt)) {
                launchMedia(callId, attempt)
            }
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
        val attempt = beginAttempt()
        mediaEngine.prepareForCall(VoiceCallKind.GROUP)
        mediaEngine.setMuted(startMuted)
        refreshAudioDevices(resetAudioRouteToPreferred = true)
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
            audioRoute = _state.value.audioRoute,
            presentationMode = VoicePresentationMode.FULL,
            statusText = initialStatus,
            availableRoutes = _state.value.availableRoutes.ifEmpty { mediaEngine.availableAudioRoutes() },
            inputDevices = _state.value.inputDevices,
            outputDevices = _state.value.outputDevices,
            selectedInputId = _state.value.selectedInputId,
            selectedOutputId = _state.value.selectedOutputId,
            sidecarStatus = _state.value.sidecarStatus,
            groupCallStatuses = _state.value.groupCallStatuses,
        )

        scope.launch {
            val result = try {
                transport.joinGroup(groupCode, groupName)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Result.failure<String>(error)
            }
            if (!isCurrentAttempt(attempt)) {
                val staleCallId = result.getOrNull().orEmpty()
                if (staleCallId.isNotBlank()) {
                    runCatching { transport.leaveGroup(staleCallId) }
                }
                return@launch
            }
            if (result.isFailure) {
                val errMsg = result.exceptionOrNull()?.message ?: "group_join_failed"
                if (errMsg.contains("ntqq_not_logged_in")) {
                    val qrResult = try {
                        transport.getLoginQrDetailed(refresh = false)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        VoiceLoginQrResult(loggedIn = false, error = error.message)
                    }
                    if (!isCurrentAttempt(attempt)) return@launch
                    _state.update {
                        if (isCurrentAttempt(attempt)) {
                            it.copy(
                                statusText = "语音 Sidecar 需要扫码登录",
                                errorMessage = errMsg,
                                loginQrBase64 = qrResult.qrBase64,
                                loginQrVisible = true,
                                loginQrLoading = false,
                                loginQrError = if (qrResult.qrBase64.isNullOrBlank()) formatQrError(qrResult.error) else null,
                            )
                        } else {
                            it
                        }
                    }
                    return@launch
                }
                finishCallLocally("加入群语音失败: ${friendlyError(errMsg)}")
                return@launch
            }
            val callId = result.getOrThrow()
            if (callId.isBlank()) {
                finishCallLocally("加入群语音失败: 服务端未返回通话编号")
                return@launch
            }
            _state.update {
                if (!isCurrentAttempt(attempt) || it.phase == VoiceCallPhase.IDLE || it.phase == VoiceCallPhase.ENDED) it
                else it.copy(callId = callId)
            }
            if (startMuted && isCurrentAttempt(attempt)) {
                try {
                    transport.setMute(true)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                }
            }
            if (isCurrentAttempt(attempt)) {
                launchMedia(callId, attempt)
            }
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
        val attempt = beginAttempt()
        val prevCallId = current.callId.takeIf { it.isNotEmpty() }
        val prevIsGroup = current.callKind == VoiceCallKind.GROUP
        mediaEngine.stopTones()
        mediaEngine.stopSession()
        val (oldTimer, oldDismiss, oldWatchdog, oldIceFail) = synchronized(stateLock) {
            val t = timerJob
            timerJob = null
            val d = dismissJob
            dismissJob = null
            val w = mediaWatchdogJob
            mediaWatchdogJob = null
            val f = iceFailureJob
            iceFailureJob = null
            activeMediaCallId = null
            remoteAnswerApplied = false
            pendingIce.clear()
            arrayOf(t, d, w, f)
        }
        oldTimer?.cancel()
        oldDismiss?.cancel()
        oldWatchdog?.cancel()
        oldIceFail?.cancel()
        _state.update { it.copy(phase = VoiceCallPhase.IDLE, callId = "", participants = emptyList()) }
        scope.launch {
            if (prevCallId != null) {
                try {
                    transport.sendSignal(VoiceSignalMessage(callId = prevCallId, type = "close"))
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                }
            }
            try {
                if (prevIsGroup) {
                    transport.leaveGroup(prevCallId)
                } else {
                    transport.hangup(prevCallId)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
            }
            if (!isCurrentAttempt(attempt)) return@launch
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
        beginAttempt()
        mediaEngine.prepareForCall(VoiceCallKind.C2C)
        mediaEngine.setMuted(false)
        refreshAudioDevices(resetAudioRouteToPreferred = true)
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
            audioRoute = _state.value.audioRoute,
            presentationMode = VoicePresentationMode.FULL,
            statusText = "语音来电",
            availableRoutes = _state.value.availableRoutes.ifEmpty { mediaEngine.availableAudioRoutes() },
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
        val attempt = attemptCounter.get()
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
            val result = try {
                transport.accept(current.callId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Result.failure<String>(error)
            }
            if (!isCurrentAttempt(attempt)) {
                if (result.isSuccess) {
                    val staleCallId = result.getOrNull().orEmpty().ifEmpty { current.callId }
                    if (staleCallId.isNotBlank()) {
                        runCatching { transport.hangup(staleCallId) }
                    }
                }
                return@launch
            }
            if (result.isFailure) {
                val err = result.exceptionOrNull()?.message ?: "accept_failed"
                finishCallLocally(if (err == "already_handled") "已在其他设备接听" else "接听失败: ${friendlyError(err)}")
                return@launch
            }
            val acceptedId = result.getOrNull().orEmpty().ifEmpty { current.callId }
            if (acceptedId.isBlank()) {
                finishCallLocally("接听失败: 服务端未返回通话编号")
                return@launch
            }
            _state.update {
                if (!isCurrentAttempt(attempt) || it.phase == VoiceCallPhase.IDLE || it.phase == VoiceCallPhase.ENDED) it
                else it.copy(callId = acceptedId)
            }
            if (isCurrentAttempt(attempt)) {
                launchMedia(acceptedId, attempt)
            }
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
        cancelQrFetch(resetDismissed = true)
        _state.update {
            it.copy(
                loginQrBase64 = null,
                loginQrVisible = false,
                loginQrLoading = false,
                loginQrError = null,
            )
        }
        val current = _state.value
        if ((current.phase == VoiceCallPhase.DIALING || current.phase == VoiceCallPhase.CONNECTING) &&
            current.callId.isEmpty()
        ) {
            finishCallLocally("已取消")
        }
    }

    fun onStateChanged(event: VoiceStateEvent) {
        val current = _state.value
        if (event.callId.isNotBlank() && current.callId.isNotBlank() && event.callId != current.callId) {
            return
        }
        if (event.callId.isNotBlank() && current.callId.isBlank()) {
            val samePeer = if (current.callKind == VoiceCallKind.GROUP) {
                current.groupCode > 0L && event.groupCode > 0L && current.groupCode == event.groupCode
            } else {
                current.peerUin > 0L && event.peerUin > 0L && current.peerUin == event.peerUin
            }
            if (!samePeer) return
        }
        if (event.handledElsewhere) {
            if (current.phase != VoiceCallPhase.IDLE &&
                current.phase != VoiceCallPhase.ENDED &&
                (current.callId.isEmpty() || current.callId == event.callId)
            ) {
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
                if (current.phase == VoiceCallPhase.IDLE || current.phase == VoiceCallPhase.ENDED) return
                mediaEngine.stopTones()
                val mediaConnected = _state.value.quality.isMediaConnected
                val connectedMs = if (mediaConnected) {
                    if (current.connectedAtMs > 0L) current.connectedAtMs else nowMs()
                } else {
                    0L
                }
                val isGroup = event.callKind == VoiceCallKind.GROUP || current.callKind == VoiceCallKind.GROUP
                val nextStatus = when {
                    mediaConnected && isGroup -> "群语音中"
                    mediaConnected -> "通话中"
                    isGroup -> "已进入房间，正在连接语音媒体…"
                    else -> "对方已接听，正在建立语音媒体…"
                }
                _state.update {
                    it.copy(
                        callId = event.callId.ifEmpty { it.callId },
                        callKind = if (isGroup) VoiceCallKind.GROUP else it.callKind,
                        groupCode = if (event.groupCode > 0L) event.groupCode else it.groupCode,
                        phase = VoiceCallPhase.ACTIVE,
                        connectedAtMs = connectedMs,
                        elapsedSeconds = if (connectedMs > 0L) it.elapsedSeconds else 0L,
                        statusText = nextStatus,
                    )
                }
                if (connectedMs > 0L) {
                    startTimerIfNeeded(connectedMs)
                }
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
        val current = _state.value
        if (current.phase == VoiceCallPhase.IDLE || current.phase == VoiceCallPhase.ENDED) return
        if (current.callId.isEmpty() || signal.callId != current.callId) return
        when (signal.type) {
            "answer" -> {
                val sdp = signal.sdp ?: return
                val queued = synchronized(stateLock) {
                    remoteAnswerApplied = true
                    val copy = ArrayList(pendingIce)
                    pendingIce.clear()
                    copy
                }
                mediaEngine.applyRemoteAnswer(sdp)
                queued.forEach {
                    val cand = it.candidate ?: return@forEach
                    mediaEngine.addRemoteIceCandidate(cand, it.sdpMid, it.sdpMLineIndex)
                }
            }
            "ice" -> {
                val cand = signal.candidate ?: return
                val applyNow = synchronized(stateLock) {
                    if (remoteAnswerApplied) {
                        true
                    } else {
                        if (pendingIce.size >= MAX_PENDING_ICE_CANDIDATES) {
                            pendingIce.removeAt(0)
                        }
                        pendingIce.add(signal)
                        false
                    }
                }
                if (applyNow) {
                    mediaEngine.addRemoteIceCandidate(cand, signal.sdpMid, signal.sdpMLineIndex)
                }
            }
            "state" -> {
                val ice = signal.iceConnectionState
                if (!ice.isNullOrEmpty()) {
                    val shouldUpdate = !_state.value.quality.isMediaConnected &&
                        ice != "connected" &&
                        ice != "completed"
                    if (shouldUpdate) {
                        _state.update { it.copy(quality = it.quality.copy(iceState = ice)) }
                        if (ice == "failed") {
                            val attempt = attemptCounter.get()
                            scheduleIceFailureCheck(signal.callId, attempt)
                        }
                    }
                }
            }
            "error" -> {
                val err = signal.error ?: "media_error"
                _state.update { it.copy(errorMessage = err) }
            }
        }
    }

    fun onBridgeDisconnected() {
        cancelQrFetch(resetDismissed = false)
        _state.update {
            it.copy(
                sidecarStatus = it.sidecarStatus.copy(connected = false),
                loginQrBase64 = null,
                loginQrVisible = false,
                loginQrLoading = false,
                loginQrError = null,
            )
        }
        if (_state.value.phase != VoiceCallPhase.IDLE && _state.value.phase != VoiceCallPhase.ENDED) {
            _state.update { it.copy(statusText = "信令重连中…") }
        }
    }

    private fun launchMedia(callId: String, attempt: Long) {
        if (!isCurrentAttempt(attempt)) return
        val job = scope.launch {
            startMedia(callId, attempt)
        }
        val shouldCancel = synchronized(stateLock) {
            if (!isCurrentAttempt(attempt)) {
                true
            } else {
                mediaJob?.cancel()
                mediaJob = job
                false
            }
        }
        if (shouldCancel) {
            job.cancel()
        }
    }

    private fun failMediaCallForAttempt(callId: String, attempt: Long, message: String) {
        if (!isCurrentAttempt(attempt)) return
        val isGroup = _state.value.callKind == VoiceCallKind.GROUP
        finishCallLocally(message)
        scope.launch {
            runCatching {
                if (isGroup) {
                    transport.leaveGroup(callId)
                } else {
                    transport.hangup(callId)
                }
            }
        }
    }

    private fun scheduleIceFailureCheck(callId: String, attempt: Long) {
        synchronized(stateLock) {
            if (!isCurrentAttempt(attempt) || iceFailureJob?.isActive == true) return
            iceFailureJob = scope.launch {
                delay(2_000L)
                if (isCurrentAttempt(attempt) &&
                    !_state.value.quality.isMediaConnected &&
                    _state.value.phase != VoiceCallPhase.IDLE &&
                    _state.value.phase != VoiceCallPhase.ENDED
                ) {
                    failMediaCallForAttempt(callId, attempt, "语音媒体连接失败，请检查网络或穿透配置")
                }
            }
        }
    }

    private fun startMediaWatchdog(callId: String, attempt: Long) {
        if (mediaConnectTimeoutMs <= 0L) return
        synchronized(stateLock) {
            if (!isCurrentAttempt(attempt)) return
            mediaWatchdogJob?.cancel()
            mediaWatchdogJob = scope.launch {
                delay(mediaConnectTimeoutMs)
                if (isCurrentAttempt(attempt) &&
                    !_state.value.quality.isMediaConnected &&
                    _state.value.phase != VoiceCallPhase.IDLE &&
                    _state.value.phase != VoiceCallPhase.ENDED
                ) {
                    failMediaCallForAttempt(callId, attempt, "语音媒体连接超时，请检查网络或穿透配置")
                }
            }
        }
    }

    private suspend fun startMedia(callId: String, attempt: Long) {
        val shouldStart = synchronized(stateLock) {
            if (!isCurrentAttempt(attempt) || activeMediaCallId == callId) {
                false
            } else {
                activeMediaCallId = callId
                remoteAnswerApplied = false
                pendingIce.clear()
                true
            }
        }
        if (!shouldStart) return
        val offerSent = CompletableDeferred<Boolean>()
        fun failMediaCall(message: String) = failMediaCallForAttempt(callId, attempt, message)
        try {
            val iceServers = transport.getIceServers()
            if (!isCurrentAttempt(attempt)) return
            mediaEngine.startOffer(
                callId = callId,
                iceServers = iceServers,
                onLocalOffer = { sdp ->
                    scope.launch {
                        if (!isCurrentAttempt(attempt)) {
                            offerSent.complete(false)
                            return@launch
                        }
                        val sent = try {
                            transport.sendSignal(VoiceSignalMessage(callId = callId, type = "offer", sdp = sdp)).isSuccess
                        } catch (error: CancellationException) {
                            offerSent.complete(false)
                            throw error
                        } catch (_: Throwable) {
                            false
                        }
                        offerSent.complete(sent)
                        if (!sent && isCurrentAttempt(attempt)) {
                            failMediaCall("语音信令发送失败")
                        } else if (sent && isCurrentAttempt(attempt) && !_state.value.quality.isMediaConnected) {
                            startMediaWatchdog(callId, attempt)
                        }
                    }
                },
                onLocalIce = { cand, sdpMid, sdpMLineIndex ->
                    scope.launch {
                        val offerWasSent = withTimeoutOrNull(8_000L) { offerSent.await() } ?: false
                        if (!offerWasSent || !isCurrentAttempt(attempt)) return@launch
                        runCatching {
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
                    }
                },
                onQualityUpdate = { quality ->
                    val currentMediaId = synchronized(stateLock) { activeMediaCallId }
                    if (!isCurrentAttempt(attempt) || (_state.value.callId != callId && currentMediaId != callId)) {
                        return@startOffer
                    }
                    var promotedConnectedMs = 0L
                    _state.update { prev ->
                        if (!isCurrentAttempt(attempt) || (prev.callId != callId && currentMediaId != callId)) {
                            return@update prev
                        }
                        val isGroup = prev.callKind == VoiceCallKind.GROUP
                        when {
                            quality.isMediaConnected && prev.phase == VoiceCallPhase.ACTIVE && prev.connectedAtMs == 0L -> {
                                promotedConnectedMs = nowMs()
                                prev.copy(
                                    quality = quality,
                                    connectedAtMs = promotedConnectedMs,
                                    errorMessage = null,
                                    statusText = if (isGroup) "群语音中" else "通话中",
                                )
                            }
                            quality.isMediaConnected && prev.phase == VoiceCallPhase.ACTIVE && prev.statusText == "语音媒体重连中…" -> {
                                prev.copy(
                                    quality = quality,
                                    errorMessage = null,
                                    statusText = if (isGroup) "群语音中" else "通话中",
                                )
                            }
                            quality.iceState == "disconnected" && prev.phase == VoiceCallPhase.ACTIVE -> {
                                prev.copy(quality = quality, statusText = "语音媒体重连中…")
                            }
                            else -> prev.copy(quality = quality)
                        }
                    }
                    if (quality.isMediaConnected) {
                        val (oldWatchdog, oldIceFail) = synchronized(stateLock) {
                            val w = mediaWatchdogJob
                            mediaWatchdogJob = null
                            val f = iceFailureJob
                            iceFailureJob = null
                            w to f
                        }
                        oldWatchdog?.cancel()
                        oldIceFail?.cancel()
                        if (promotedConnectedMs > 0L) {
                            startTimerIfNeeded(promotedConnectedMs)
                        }
                    } else if (quality.iceState == "failed") {
                        scheduleIceFailureCheck(callId, attempt)
                    }
                },
                onMediaError = { err ->
                    offerSent.complete(false)
                    // Dispatch off WebRTC native signaling callbacks before calling stopSession()/dispose().
                    scope.launch {
                        failMediaCall("语音媒体初始化失败: $err")
                    }
                },
            )
            if (!isCurrentAttempt(attempt)) {
                mediaEngine.stopSessionForCall(callId)
            }
        } catch (error: CancellationException) {
            offerSent.complete(false)
            mediaEngine.stopSessionForCall(callId)
            throw error
        } catch (error: Throwable) {
            offerSent.complete(false)
            failMediaCall("语音媒体初始化失败: ${error.message ?: "unknown_error"}")
        }
    }

    private fun startTimerIfNeeded(connectedAtMs: Long) {
        synchronized(stateLock) {
            if (timerJob?.isActive == true) return
            timerJob = scope.launch {
                while (isActive && _state.value.phase == VoiceCallPhase.ACTIVE) {
                    val secs = ((nowMs() - connectedAtMs) / 1000L).coerceAtLeast(0L)
                    _state.update { it.copy(elapsedSeconds = secs) }
                    delay(500L)
                }
            }
        }
    }

    /**
     * Tears down all background jobs, clears queued signaling state, stops any active media
     * session, and releases persistent [VoiceMediaEngine] resources (e.g., on account switch or
     * app shutdown).
     */
    fun close() {
        invalidateAttempt()
        cancelQrFetch(resetDismissed = false)
        val (oldTimer, oldMedia, oldDismiss, oldWatchdog, oldIceFail) = synchronized(stateLock) {
            val t = timerJob
            timerJob = null
            val m = mediaJob
            mediaJob = null
            val d = dismissJob
            dismissJob = null
            val w = mediaWatchdogJob
            mediaWatchdogJob = null
            val f = iceFailureJob
            iceFailureJob = null
            activeMediaCallId = null
            remoteAnswerApplied = false
            pendingIce.clear()
            arrayOf(t, m, d, w, f)
        }
        oldTimer?.cancel()
        oldMedia?.cancel()
        oldDismiss?.cancel()
        oldWatchdog?.cancel()
        oldIceFail?.cancel()
        runCatching { mediaEngine.stopTones() }
        runCatching { mediaEngine.stopSession() }
        runCatching { mediaEngine.release() }
        _state.update { VoiceCallUiState() }
    }

    internal fun pendingIceCountForTest(): Int = synchronized(stateLock) { pendingIce.size }

    private fun finishCallLocally(statusText: String) {
        invalidateAttempt()
        val (oldTimer, oldMedia, oldDismiss, oldWatchdog, oldIceFail) = synchronized(stateLock) {
            val t = timerJob
            timerJob = null
            val m = mediaJob
            mediaJob = null
            val d = dismissJob
            dismissJob = null
            val w = mediaWatchdogJob
            mediaWatchdogJob = null
            val f = iceFailureJob
            iceFailureJob = null
            activeMediaCallId = null
            remoteAnswerApplied = false
            pendingIce.clear()
            arrayOf(t, m, d, w, f)
        }
        oldTimer?.cancel()
        oldMedia?.cancel()
        oldDismiss?.cancel()
        oldWatchdog?.cancel()
        oldIceFail?.cancel()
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
        val newDismiss = scope.launch {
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
        synchronized(stateLock) {
            dismissJob?.cancel()
            dismissJob = newDismiss
        }
    }

    private fun friendlyError(code: String): String = when {
        code.contains("busy") -> "当前正在通话中"
        code.contains("buddy_not_found") -> "未在语音侧找到该好友"
        code.contains("voice_disabled") -> "服务端未启用语音通话"
        code.contains("sidecar") -> "语音服务离线"
        code.contains("already_handled") -> "已在其他设备处理"
        code.contains("group_av_window_not_opened") || code.contains("group_voice_btn_not_found") -> "未能拉起群语音窗口，请稍后重试"
        code.contains("microphone_permission_denied") -> "未授予麦克风权限"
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

    companion object {
        internal const val MAX_PENDING_ICE_CANDIDATES = 128
    }
}
