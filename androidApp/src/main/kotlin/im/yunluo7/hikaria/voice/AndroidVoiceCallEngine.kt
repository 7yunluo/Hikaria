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
import im.yunluo7.hikaria.data.VoiceMediaEngine
import im.yunluo7.hikaria.model.VoiceAudioRoute
import im.yunluo7.hikaria.model.VoiceCallQuality
import im.yunluo7.hikaria.model.VoiceIceServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
    private var ringtone: Ringtone? = null
    private var toneGenerator: ToneGenerator? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var audioModeCaptured = false
    private var currentMuted = false
    private var currentRoute = VoiceAudioRoute.EARPIECE
    private var currentIceState = "new"
    private var qualityCallback: ((VoiceCallQuality) -> Unit)? = null
    private val initialized = AtomicBoolean(false)
    private val remoteIceLock = Any()
    private val pendingRemoteIce = ArrayDeque<IceCandidate>()
    @Volatile
    private var remoteDescriptionSet = false

    private fun ensureFactory(): PeerConnectionFactory? {
        factory?.let { return it }
        synchronized(this) {
            factory?.let { return it }
            return try {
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
                    .createAudioDeviceModule()
                val created = PeerConnectionFactory.builder()
                    .setAudioDeviceModule(adm)
                    .createPeerConnectionFactory()
                adm.release()
                factory = created
                created
            } catch (_: Throwable) {
                null
            }
        }
    }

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
            val deadline = System.currentTimeMillis() + 15_000L
            while (
                appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED &&
                System.currentTimeMillis() < deadline
            ) {
                delay(100L)
            }
            if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                onMediaError("microphone_permission_denied")
                return
            }
        }
        stopSession()
        qualityCallback = onQualityUpdate
        currentIceState = "new"
        remoteDescriptionSet = false

        val f = ensureFactory()
        if (f == null) {
            onMediaError("webrtc_init_failed")
            return
        }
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
                    currentIceState = state?.name?.lowercase() ?: "unknown"
                    qualityCallback?.invoke(
                        VoiceCallQuality(
                            signalBars = if (state == PeerConnection.IceConnectionState.FAILED) 1 else 4,
                            iceState = currentIceState,
                        ),
                    )
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidate(candidate: IceCandidate?) {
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
            onMediaError("peer_connection_failed")
            releaseCallAudioFocus()
            return
        }
        peerConnection = pc

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val src = f.createAudioSource(constraints)
        val track = f.createAudioTrack("hikaria-mic", src).apply {
            setEnabled(!currentMuted)
        }
        audioSource = src
        localTrack = track
        pc.addTrack(track, listOf("hikaria-voice"))

        val offerConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(
            object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (desc == null) {
                        onMediaError("empty_local_offer")
                        return
                    }
                    pc.setLocalDescription(
                        object : SdpObserver {
                            override fun onCreateSuccess(p0: SessionDescription?) = Unit
                            override fun onSetSuccess() {
                                onLocalOffer(desc.description)
                            }
                            override fun onCreateFailure(err: String?) = Unit
                            override fun onSetFailure(err: String?) {
                                onMediaError(err ?: "set_local_desc_failed")
                            }
                        },
                        desc,
                    )
                }
                override fun onSetSuccess() = Unit
                override fun onCreateFailure(err: String?) {
                    onMediaError(err ?: "create_offer_failed")
                }
                override fun onSetFailure(err: String?) = Unit
            },
            offerConstraints,
        )

        startStatsPolling(pc)
    }

    override fun applyRemoteAnswer(sdp: String) {
        val pc = peerConnection ?: return
        if (sdp.isBlank()) return
        remoteDescriptionSet = false
        val desc = SessionDescription(SessionDescription.Type.ANSWER, sdp)
        pc.setRemoteDescription(
            object : SdpObserver {
                override fun onCreateSuccess(p0: SessionDescription?) = Unit
                override fun onSetSuccess() {
                    val queued = synchronized(remoteIceLock) {
                        remoteDescriptionSet = true
                        val copy = pendingRemoteIce.toList()
                        pendingRemoteIce.clear()
                        copy
                    }
                    queued.forEach { candidate ->
                        runCatching { pc.addIceCandidate(candidate) }
                    }
                }
                override fun onCreateFailure(p0: String?) = Unit
                override fun onSetFailure(p0: String?) {
                    synchronized(remoteIceLock) {
                        remoteDescriptionSet = false
                        pendingRemoteIce.clear()
                    }
                }
            },
            desc,
        )
    }

    override fun addRemoteIceCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int?) {
        val pc = peerConnection ?: return
        val iceCandidate = IceCandidate(sdpMid.orEmpty(), sdpMLineIndex ?: 0, candidate)
        val shouldQueue = synchronized(remoteIceLock) {
            if (remoteDescriptionSet) {
                false
            } else {
                if (pendingRemoteIce.size >= 256) pendingRemoteIce.removeFirst()
                pendingRemoteIce.addLast(iceCandidate)
                true
            }
        }
        if (!shouldQueue) runCatching { pc.addIceCandidate(iceCandidate) }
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
                val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 45)
                toneGenerator = tg
                tg
            }.getOrNull() ?: return@launch
            try {
                while (isActive) {
                    tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1_000)
                    delay(3_200L)
                }
            } finally {
                runCatching { tg.release() }
                if (toneGenerator === tg) toneGenerator = null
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
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }

    private fun startStatsPolling(pc: PeerConnection) {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && peerConnection === pc) {
                pc.getStats { report ->
                    var rttMs: Int? = null
                    var remoteLvl = 0f
                    var localLvl = 0f
                    for (stat in report.statsMap.values) {
                        val members = stat.members
                        when (stat.type) {
                            "candidate-pair" -> {
                                if (members["state"] == "succeeded" && members["nominated"] == true) {
                                    val rttSec = (members["currentRoundTripTime"] as? Number)?.toDouble()
                                    if (rttSec != null) rttMs = (rttSec * 1000.0).toInt()
                                }
                            }
                            "inbound-rtp" -> {
                                if (members["kind"] == "audio") {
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
                    val bars = when {
                        rttMs == null -> if (currentIceState == "connected" || currentIceState == "completed") 4 else 3
                        rttMs < 90 -> 4
                        rttMs < 200 -> 3
                        rttMs < 400 -> 2
                        else -> 1
                    }
                    if (peerConnection === pc) {
                        qualityCallback?.invoke(
                            VoiceCallQuality(
                                signalBars = bars,
                                rttMs = rttMs,
                                iceState = currentIceState,
                                remoteAudioLevel = remoteLvl,
                                localAudioLevel = localLvl,
                            ),
                        )
                    }
                }
                delay(800L)
            }
        }
    }

    override fun stopSession() {
        statsJob?.cancel()
        statsJob = null
        stopTones()
        runCatching { localTrack?.dispose() }
        localTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        synchronized(remoteIceLock) {
            remoteDescriptionSet = false
            pendingRemoteIce.clear()
        }
        qualityCallback = null
        currentIceState = "idle"
        releaseCallAudioFocus()
    }
}
