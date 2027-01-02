// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.Log
import im.yunluo7.hikaria.data.VoiceMediaEngine
import im.yunluo7.hikaria.model.VoiceAudioRoute
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallQuality
import im.yunluo7.hikaria.model.VoiceIceServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.ArrayDeque

class AndroidVoiceCallEngine(
    private val context: Context,
) : VoiceMediaEngine {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile
    private var factory: PeerConnectionFactory? = null

    @Volatile
    private var peerConnection: PeerConnection? = null

    @Volatile
    private var audioSource: AudioSource? = null

    @Volatile
    private var localTrack: AudioTrack? = null

    private var statsJob: Job? = null
    private var ringbackJob: Job? = null
    private var factoryIdleDisposeJob: Job? = null
    private var ringtone: Ringtone? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var audioModeCaptured = false
    private var currentMuted = false
    private var currentRoute = VoiceAudioRoute.EARPIECE
    @Volatile
    private var currentIceState = "new"
    @Volatile
    private var qualityCallback: ((VoiceCallQuality) -> Unit)? = null
    @Volatile
    private var mediaErrorCallback: ((String) -> Unit)? = null
    private val initialized = AtomicBoolean(false)
    private val factoryLock = Any()
    private val sessionLock = Any()
    private var activeTeardowns = 0
    private var activeFactoryOps = 0
    @Volatile
    private var released = false
    private val sessionCounter = AtomicLong(0L)
    @Volatile
    private var activeSessionId = 0L
    @Volatile
    private var activeCallId: String? = null
    private val micPermissionLock = Any()
    private var micPermissionDeferred: CompletableDeferred<Boolean>? = null
    private val remoteIceLock = Any()
    private val pendingRemoteIce = ArrayDeque<IceCandidate>()
    @Volatile
    private var remoteDescriptionSet = false

    override fun notifyMicrophonePermissionResult(granted: Boolean) {
        val waiter = synchronized(micPermissionLock) {
            val d = micPermissionDeferred
            micPermissionDeferred = null
            d
        }
        waiter?.complete(granted)
    }

    private fun acquireFactoryForOp(): PeerConnectionFactory? {
        synchronized(factoryLock) {
            if (released) return null
            factoryIdleDisposeJob?.cancel()
            factoryIdleDisposeJob = null
            val existing = factory
            if (existing != null) {
                activeFactoryOps++
                return existing
            }
            val created = try {
                if (initialized.compareAndSet(false, true)) {
                    PeerConnectionFactory.initialize(
                        PeerConnectionFactory.InitializationOptions.builder(appContext)
                            .setEnableInternalTracer(false)
                            .createInitializationOptions(),
                    )
                }
                val adm = JavaAudioDeviceModule.builder(appContext)
                    .setUseHardwareAcousticEchoCanceler(true)
                    .setUseHardwareNoiseSuppressor(true)
                    .setAudioRecordErrorCallback(
                        object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                            override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                                Log.e("AndroidVoiceCallEngine", "AudioRecord init error: $errorMessage")
                                val cb = mediaErrorCallback ?: return
                                scope.launch { cb("audio_record_error:${errorMessage ?: "init_failed"}") }
                            }

                            override fun onWebRtcAudioRecordStartError(
                                errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                                errorMessage: String?,
                            ) {
                                Log.e("AndroidVoiceCallEngine", "AudioRecord start error ($errorCode): $errorMessage")
                                val cb = mediaErrorCallback ?: return
                                scope.launch { cb("audio_record_error:${errorMessage ?: errorCode?.name ?: "start_failed"}") }
                            }

                            override fun onWebRtcAudioRecordError(errorMessage: String?) {
                                Log.e("AndroidVoiceCallEngine", "AudioRecord runtime error: $errorMessage")
                            }
                        },
                    )
                    .setAudioTrackErrorCallback(
                        object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                            override fun onWebRtcAudioTrackInitError(errorMessage: String?) {
                                Log.e("AndroidVoiceCallEngine", "AudioTrack init error: $errorMessage")
                            }

                            override fun onWebRtcAudioTrackStartError(
                                errorCode: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                                errorMessage: String?,
                            ) {
                                Log.e("AndroidVoiceCallEngine", "AudioTrack start error ($errorCode): $errorMessage")
                            }

                            override fun onWebRtcAudioTrackError(errorMessage: String?) {
                                Log.e("AndroidVoiceCallEngine", "AudioTrack runtime error: $errorMessage")
                            }
                        },
                    )
                    .createAudioDeviceModule()
                val built = PeerConnectionFactory.builder()
                    .setAudioDeviceModule(adm)
                    .createPeerConnectionFactory()
                adm.release()
                factory = built
                built
            } catch (_: Throwable) {
                null
            } ?: return null
            activeFactoryOps++
            return created
        }
    }

    private fun releaseFactoryOp() {
        val deferredFactoryToDispose = synchronized(factoryLock) {
            activeFactoryOps = (activeFactoryOps - 1).coerceAtLeast(0)
            if (released && activeTeardowns == 0 && activeFactoryOps == 0) {
                val f = factory
                factory = null
                f
            } else {
                null
            }
        }
        runCatching { deferredFactoryToDispose?.dispose() }
    }

    override fun prepareForCall(callKind: VoiceCallKind) {
        val routes = availableAudioRoutes()
        currentRoute = when {
            VoiceAudioRoute.BLUETOOTH in routes -> VoiceAudioRoute.BLUETOOTH
            VoiceAudioRoute.WIRED_HEADSET in routes -> VoiceAudioRoute.WIRED_HEADSET
            callKind == VoiceCallKind.GROUP && VoiceAudioRoute.SPEAKER in routes -> VoiceAudioRoute.SPEAKER
            VoiceAudioRoute.EARPIECE in routes -> VoiceAudioRoute.EARPIECE
            else -> routes.firstOrNull() ?: VoiceAudioRoute.SPEAKER
        }
    }

    override fun preferredAudioRoute(): VoiceAudioRoute = currentRoute

    override fun availableAudioRoutes(): List<VoiceAudioRoute> {
        val routes = ArrayList<VoiceAudioRoute>()
        routes.add(VoiceAudioRoute.EARPIECE)
        routes.add(VoiceAudioRoute.SPEAKER)
        val devices = audioManager.availableCommunicationDevices
        if (devices.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }) {
            routes.add(VoiceAudioRoute.WIRED_HEADSET)
        }
        if (devices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }) {
            routes.add(VoiceAudioRoute.BLUETOOTH)
        }
        return routes
    }

    private fun acquireCallAudioFocus() {
        if (!audioModeCaptured) {
            previousAudioMode = audioManager.mode
            audioModeCaptured = true
        }
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener {}
            .build()
        audioFocusRequest = req
        runCatching { audioManager.requestAudioFocus(req) }
        setAudioRoute(currentRoute)
    }

    private fun releaseCallAudioFocus() {
        runCatching { audioManager.clearCommunicationDevice() }
        audioFocusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        audioFocusRequest = null
        if (audioModeCaptured) {
            audioManager.mode = previousAudioMode
            audioModeCaptured = false
        }
    }

    override suspend fun startOffer(
        callId: String,
        iceServers: List<VoiceIceServer>,
        onLocalOffer: (String) -> Unit,
        onLocalIce: (candidate: String, sdpMid: String?, sdpMLineIndex: Int?) -> Unit,
        onQualityUpdate: (VoiceCallQuality) -> Unit,
        onMediaError: (String) -> Unit,
    ) {
        if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            val waiter = CompletableDeferred<Boolean>()
            synchronized(micPermissionLock) {
                micPermissionDeferred?.complete(false)
                micPermissionDeferred = waiter
            }
            val granted = try {
                val deadline = System.currentTimeMillis() + 15_000L
                var resolved = appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                while (!resolved && System.currentTimeMillis() < deadline) {
                    val result = withTimeoutOrNull(100L) { waiter.await() }
                    if (result != null) {
                        resolved = result
                        break
                    }
                    if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        resolved = true
                        break
                    }
                }
                resolved
            } finally {
                synchronized(micPermissionLock) {
                    if (micPermissionDeferred === waiter) {
                        micPermissionDeferred = null
                    }
                }
            }
            if (!granted) {
                onMediaError("microphone_permission_denied")
                return
            }
        }
        stopSession()
        val mySessionId = sessionCounter.incrementAndGet()
        synchronized(sessionLock) {
            activeSessionId = mySessionId
            activeCallId = callId
            qualityCallback = onQualityUpdate
            mediaErrorCallback = onMediaError
            currentIceState = "new"
        }
        synchronized(remoteIceLock) {
            remoteDescriptionSet = false
            pendingRemoteIce.clear()
        }

        val f = acquireFactoryForOp()
        if (f == null) {
            onMediaError("webrtc_init_failed")
            return
        }
        var createdPc: PeerConnection? = null
        var createdSrc: AudioSource? = null
        var createdTrack: AudioTrack? = null
        var attached = false
        try {
            acquireCallAudioFocus()

            val rtcIce = iceServers.map { server ->
                val builder = PeerConnection.IceServer.builder(server.urls)
                server.username?.let { builder.setUsername(it) }
                server.credential?.let { builder.setPassword(it) }
                builder.createIceServer()
            }
            val rtcConfig = PeerConnection.RTCConfiguration(rtcIce).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }

            val pc = f.createPeerConnection(
                rtcConfig,
                object : PeerConnection.Observer {
                    override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                    override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                        if (activeSessionId != mySessionId) return
                        currentIceState = state?.name?.lowercase() ?: "unknown"
                        val connected = state == PeerConnection.IceConnectionState.CONNECTED ||
                            state == PeerConnection.IceConnectionState.COMPLETED
                        qualityCallback?.invoke(
                            VoiceCallQuality(
                                signalBars = if (connected) 2 else 1,
                                iceState = currentIceState,
                            ),
                        )
                    }
                    override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                    override fun onIceCandidate(candidate: IceCandidate?) {
                        if (activeSessionId != mySessionId) return
                        if (candidate != null) {
                            onLocalIce(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex)
                        }
                    }
                    override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                    override fun onAddStream(stream: MediaStream?) = Unit
                    override fun onRemoveStream(stream: MediaStream?) = Unit
                    override fun onDataChannel(dc: DataChannel?) = Unit
                    override fun onRenegotiationNeeded() = Unit
                    override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) = Unit
                    override fun onTrack(transceiver: RtpTransceiver?) = Unit
                },
            )
            if (pc == null) {
                releaseCallAudioFocus()
                onMediaError("peer_connection_failed")
                return
            }
            createdPc = pc
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val src = f.createAudioSource(constraints)
            createdSrc = src
            val track = f.createAudioTrack("hikaria-mic", src).apply {
                setEnabled(!currentMuted)
            }
            createdTrack = track
            pc.addTrack(track, listOf("hikaria-voice"))

            val offerConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
            }
            attached = synchronized(sessionLock) {
                if (activeSessionId != mySessionId || released) {
                    false
                } else {
                    peerConnection = pc
                    audioSource = src
                    localTrack = track
                    pc.createOffer(
                        object : SdpObserver {
                            override fun onCreateSuccess(desc: SessionDescription?) {
                                if (activeSessionId != mySessionId || peerConnection !== pc) return
                                if (desc == null) {
                                    onMediaError("empty_local_offer")
                                    return
                                }
                                pc.setLocalDescription(
                                    object : SdpObserver {
                                        override fun onCreateSuccess(p0: SessionDescription?) = Unit
                                        override fun onSetSuccess() {
                                            if (activeSessionId != mySessionId || peerConnection !== pc) return
                                            onLocalOffer(desc.description)
                                        }
                                        override fun onCreateFailure(err: String?) = Unit
                                        override fun onSetFailure(err: String?) {
                                            if (activeSessionId != mySessionId || peerConnection !== pc) return
                                            onMediaError(err ?: "set_local_desc_failed")
                                        }
                                    },
                                    desc,
                                )
                            }
                            override fun onSetSuccess() = Unit
                            override fun onCreateFailure(err: String?) {
                                if (activeSessionId != mySessionId || peerConnection !== pc) return
                                onMediaError(err ?: "create_offer_failed")
                            }
                            override fun onSetFailure(err: String?) = Unit
                        },
                        offerConstraints,
                    )
                    true
                }
            }
            if (attached) {
                startStatsPolling(pc, mySessionId)
            }
        } catch (t: Throwable) {
            if (!attached) {
                onMediaError(t.message ?: "peer_connection_failed")
            }
        } finally {
            if (!attached) {
                runCatching { createdTrack?.dispose() }
                runCatching { createdSrc?.dispose() }
                runCatching { createdPc?.close() }
                runCatching { createdPc?.dispose() }
                releaseCallAudioFocus()
            }
            releaseFactoryOp()
        }
    }

    override fun applyRemoteAnswer(sdp: String) {
        val pc = peerConnection ?: return
        val mySessionId = activeSessionId
        if (mySessionId == 0L || sdp.isBlank()) return
        synchronized(remoteIceLock) {
            if (activeSessionId != mySessionId || peerConnection !== pc) return
            remoteDescriptionSet = false
        }
        val desc = SessionDescription(SessionDescription.Type.ANSWER, sdp)
        runCatching {
            pc.setRemoteDescription(
                object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) = Unit
                    override fun onSetSuccess() {
                        val queued = synchronized(remoteIceLock) {
                            if (activeSessionId != mySessionId || peerConnection !== pc) return
                            remoteDescriptionSet = true
                            val copy = pendingRemoteIce.toList()
                            pendingRemoteIce.clear()
                            copy
                        }
                        queued.forEach { candidate ->
                            if (activeSessionId != mySessionId || peerConnection !== pc) return
                            runCatching { pc.addIceCandidate(candidate) }
                        }
                    }
                    override fun onCreateFailure(p0: String?) = Unit
                    override fun onSetFailure(p0: String?) {
                        val errCb = synchronized(sessionLock) {
                            if (activeSessionId == mySessionId && peerConnection === pc) mediaErrorCallback else null
                        }
                        synchronized(remoteIceLock) {
                            if (activeSessionId != mySessionId || peerConnection !== pc) return
                            remoteDescriptionSet = false
                            pendingRemoteIce.clear()
                        }
                        if (errCb != null) {
                            scope.launch { errCb(p0 ?: "set_remote_desc_failed") }
                        }
                    }
                },
                desc,
            )
        }
    }

    override fun addRemoteIceCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int?) {
        val pc = peerConnection ?: return
        val mySessionId = activeSessionId
        if (mySessionId == 0L) return
        val iceCandidate = IceCandidate(sdpMid.orEmpty(), sdpMLineIndex ?: 0, candidate)
        val shouldQueue = synchronized(remoteIceLock) {
            if (activeSessionId != mySessionId || peerConnection !== pc) return
            if (remoteDescriptionSet) {
                false
            } else {
                if (pendingRemoteIce.size >= 256) pendingRemoteIce.removeFirst()
                pendingRemoteIce.addLast(iceCandidate)
                true
            }
        }
        if (!shouldQueue && activeSessionId == mySessionId && peerConnection === pc) {
            runCatching { pc.addIceCandidate(iceCandidate) }
        }
    }

    override fun setMuted(muted: Boolean) {
        currentMuted = muted
        localTrack?.setEnabled(!muted)
    }

    override fun setAudioRoute(route: VoiceAudioRoute) {
        currentRoute = route
        val devices = audioManager.availableCommunicationDevices
        val target = when (route) {
            VoiceAudioRoute.SPEAKER -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            VoiceAudioRoute.BLUETOOTH -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
            VoiceAudioRoute.WIRED_HEADSET -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
            VoiceAudioRoute.EARPIECE, VoiceAudioRoute.DEFAULT -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
        }
        if (target != null) {
            runCatching { audioManager.setCommunicationDevice(target) }
        }
    }

    override fun playRingtone() {
        stopTones()
        mainHandler.post {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val rt = RingtoneManager.getRingtone(appContext, uri)
                rt.isLooping = true
                rt.play()
                ringtone = rt
            }
        }
    }

    override fun playRingback() {
        stopTones()
        ringbackJob = scope.launch {
            val tg = runCatching {
                ToneGenerator(AudioManager.STREAM_VOICE_CALL, 45)
            }.getOrNull() ?: return@launch
            try {
                while (isActive) {
                    tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1_000)
                    delay(3_200L)
                }
            } finally {
                runCatching { tg.stopTone() }
                runCatching { tg.release() }
            }
        }
    }

    override fun stopTones() {
        ringbackJob?.cancel()
        ringbackJob = null
        mainHandler.post {
            runCatching { ringtone?.stop() }
            ringtone = null
        }
    }

    private fun startStatsPolling(pc: PeerConnection, sessionId: Long) {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && activeSessionId == sessionId && peerConnection === pc) {
                pc.getStats { report ->
                    var selectedPairId: String? = null
                    for (stat in report.statsMap.values) {
                        if (stat.type == "transport") {
                            val pairId = stat.members["selectedCandidatePairId"] as? String
                            if (!pairId.isNullOrEmpty()) {
                                selectedPairId = pairId
                                break
                            }
                        }
                    }

                    var rttMs: Int? = null
                    var bestPairScore = Long.MIN_VALUE
                    var bestPairRtt: Int? = null
                    var remoteLvl = 0f
                    var localLvl = 0f
                    var txPackets = 0L
                    var rxPackets = 0L
                    val iceConnected = currentIceState == "connected" || currentIceState == "completed"

                    for (stat in report.statsMap.values) {
                        val members = stat.members
                        when (stat.type) {
                            "candidate-pair" -> {
                                val rttSec = (members["currentRoundTripTime"] as? Number)?.toDouble()
                                val candidateRttMs = rttSec?.let { (it * 1000.0).toInt() }
                                if (selectedPairId != null && stat.id == selectedPairId) {
                                    if (iceConnected && candidateRttMs != null) {
                                        rttMs = candidateRttMs
                                    }
                                } else if (selectedPairId == null && members["state"] == "succeeded") {
                                    val writableBonus = if (members["writable"] == true) 1_000_000_000_000L else 0L
                                    val nominatedBonus = if (members["nominated"] == true) 100_000_000_000L else 0L
                                    val bytes = ((members["bytesSent"] as? Number)?.toLong() ?: 0L) +
                                        ((members["bytesReceived"] as? Number)?.toLong() ?: 0L)
                                    val score = writableBonus + nominatedBonus + bytes
                                    if (score > bestPairScore) {
                                        bestPairScore = score
                                        bestPairRtt = candidateRttMs
                                    }
                                }
                            }
                            "outbound-rtp" -> {
                                if (members["kind"] == "audio") {
                                    txPackets = (members["packetsSent"] as? Number)?.toLong() ?: txPackets
                                }
                            }
                            "inbound-rtp" -> {
                                if (members["kind"] == "audio") {
                                    rxPackets = (members["packetsReceived"] as? Number)?.toLong() ?: rxPackets
                                    val lvl = (members["audioLevel"] as? Number)?.toFloat()
                                    if (lvl != null) remoteLvl = lvl.coerceIn(0f, 1f)
                                }
                            }
                            "media-source" -> {
                                if (members["kind"] == "audio") {
                                    val lvl = (members["audioLevel"] as? Number)?.toFloat()
                                    if (lvl != null) localLvl = lvl.coerceIn(0f, 1f)
                                }
                            }
                        }
                    }
                    if (rttMs == null && iceConnected) {
                        rttMs = bestPairRtt
                    }
                    val bars = when {
                        !iceConnected -> 1
                        rttMs == null -> 2
                        rttMs < 90 -> 4
                        rttMs < 200 -> 3
                        rttMs < 400 -> 2
                        else -> 1
                    }
                    if (activeSessionId == sessionId && peerConnection === pc) {
                        qualityCallback?.invoke(
                            VoiceCallQuality(
                                signalBars = bars,
                                rttMs = if (iceConnected) rttMs else null,
                                iceState = currentIceState,
                                remoteAudioLevel = remoteLvl,
                                localAudioLevel = localLvl,
                                txPackets = txPackets,
                                rxPackets = rxPackets,
                            ),
                        )
                    }
                }
                delay(800L)
            }
        }
    }

    override fun stopSessionForCall(callId: String) {
        val matches = synchronized(sessionLock) { activeCallId == callId }
        if (matches) {
            stopSession()
        }
    }

    override fun stopSession() {
        stopSessionInternal(scheduleIdleDispose = true)
    }

    private fun stopSessionInternal(scheduleIdleDispose: Boolean) {
        val oldStats: Job?
        val oldTrack: AudioTrack?
        val oldSource: AudioSource?
        val oldPc: PeerConnection?
        // Consistent lock order: factoryLock -> sessionLock. Increment activeTeardowns before clearing
        // session state so disposeFactoryIfIdle() can never dispose PeerConnectionFactory concurrently.
        synchronized(factoryLock) {
            activeTeardowns++
            synchronized(sessionLock) {
                activeSessionId = 0L
                activeCallId = null
                oldStats = statsJob
                statsJob = null
                oldTrack = localTrack
                localTrack = null
                oldSource = audioSource
                audioSource = null
                oldPc = peerConnection
                peerConnection = null
                qualityCallback = null
                mediaErrorCallback = null
                currentIceState = "idle"
            }
        }
        var deferredFactoryToDispose: PeerConnectionFactory? = null
        try {
            oldStats?.cancel()
            stopTones()
            runCatching { oldPc?.close() }
            runCatching { oldPc?.dispose() }
            runCatching { oldTrack?.dispose() }
            runCatching { oldSource?.dispose() }
            synchronized(remoteIceLock) {
                remoteDescriptionSet = false
                pendingRemoteIce.clear()
            }
            releaseCallAudioFocus()
        } finally {
            synchronized(factoryLock) {
                activeTeardowns = (activeTeardowns - 1).coerceAtLeast(0)
                if (released) {
                    if (activeTeardowns == 0 && activeFactoryOps == 0) {
                        deferredFactoryToDispose = factory
                        factory = null
                    }
                } else if (scheduleIdleDispose && factory != null) {
                    scheduleIdleFactoryDisposeLocked()
                }
            }
        }
        runCatching { deferredFactoryToDispose?.dispose() }
    }

    fun trimMemory(aggressive: Boolean) {
        if (!aggressive) return
        disposeFactoryIfIdle()
    }

    override fun release() {
        synchronized(factoryLock) {
            released = true
            factoryIdleDisposeJob?.cancel()
            factoryIdleDisposeJob = null
        }
        stopSessionInternal(scheduleIdleDispose = false)
        val oldFactory = synchronized(factoryLock) {
            if (activeTeardowns > 0 || activeFactoryOps > 0) {
                null
            } else {
                val f = factory
                factory = null
                f
            }
        }
        runCatching { oldFactory?.dispose() }
        scope.cancel()
    }

    private fun scheduleIdleFactoryDisposeLocked() {
        factoryIdleDisposeJob?.cancel()
        if (released || factory == null) return
        factoryIdleDisposeJob = scope.launch {
            delay(IDLE_FACTORY_DISPOSE_DELAY_MS)
            disposeFactoryIfIdle()
        }
    }

    private fun disposeFactoryIfIdle() {
        val oldFactory = synchronized(factoryLock) {
            if (activeTeardowns > 0 || activeFactoryOps > 0) return
            val hasActiveSession = synchronized(sessionLock) {
                activeSessionId != 0L || peerConnection != null
            }
            if (hasActiveSession) return
            factoryIdleDisposeJob?.cancel()
            factoryIdleDisposeJob = null
            val f = factory ?: return
            factory = null
            f
        }
        runCatching { oldFactory.dispose() }
    }

    private companion object {
        const val IDLE_FACTORY_DISPOSE_DELAY_MS = 60_000L
    }
}
