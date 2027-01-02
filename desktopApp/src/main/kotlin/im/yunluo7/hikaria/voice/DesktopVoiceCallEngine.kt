// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.voice

import dev.onvoid.webrtc.CreateSessionDescriptionObserver
import dev.onvoid.webrtc.PeerConnectionFactory
import dev.onvoid.webrtc.PeerConnectionObserver
import dev.onvoid.webrtc.RTCConfiguration
import dev.onvoid.webrtc.RTCIceCandidate
import dev.onvoid.webrtc.RTCIceConnectionState
import dev.onvoid.webrtc.RTCIceServer
import dev.onvoid.webrtc.RTCOfferOptions
import dev.onvoid.webrtc.RTCPeerConnection
import dev.onvoid.webrtc.RTCSdpType
import dev.onvoid.webrtc.RTCSessionDescription
import dev.onvoid.webrtc.SetSessionDescriptionObserver
import dev.onvoid.webrtc.media.MediaDevices
import dev.onvoid.webrtc.media.audio.AudioDeviceModule
import dev.onvoid.webrtc.media.audio.AudioLayer
import dev.onvoid.webrtc.media.audio.AudioOptions
import dev.onvoid.webrtc.media.audio.AudioTrack
import dev.onvoid.webrtc.media.audio.AudioTrackSource
import im.yunluo7.hikaria.data.VoiceMediaEngine
import im.yunluo7.hikaria.model.VoiceAudioDevice
import im.yunluo7.hikaria.model.VoiceAudioRoute
import im.yunluo7.hikaria.model.VoiceCallQuality
import im.yunluo7.hikaria.model.VoiceIceServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.sin

class DesktopVoiceCallEngine(
    private val idleFactoryDisposeDelayMs: Long = DEFAULT_IDLE_FACTORY_DISPOSE_DELAY_MS,
) : VoiceMediaEngine {
    companion object {
        internal const val DEFAULT_IDLE_FACTORY_DISPOSE_DELAY_MS = 60_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var adm: AudioDeviceModule? = null

    @Volatile
    private var factory: PeerConnectionFactory? = null

    @Volatile
    private var peerConnection: RTCPeerConnection? = null

    @Volatile
    private var audioSource: AudioTrackSource? = null

    @Volatile
    private var localTrack: AudioTrack? = null

    private var statsJob: Job? = null
    private var toneJob: Job? = null
    private var idleFactoryDisposeJob: Job? = null
    private var currentMuted = false
    @Volatile
    private var currentIceState = "new"
    @Volatile
    private var selectedInputId: String? = null
    @Volatile
    private var selectedOutputId: String? = null
    @Volatile
    private var qualityCallback: ((VoiceCallQuality) -> Unit)? = null
    @Volatile
    private var mediaErrorCallback: ((String) -> Unit)? = null
    private val factoryLock = Any()
    private val sessionLock = Any()
    private var activeOps = 0
    @Volatile
    private var released = false
    private val sessionCounter = AtomicLong(0L)
    @Volatile
    private var activeSessionId = 0L
    @Volatile
    private var activeCallId: String? = null
    private val remoteIceLock = Any()
    private val pendingRemoteIce = ArrayDeque<RTCIceCandidate>()
    @Volatile
    private var remoteDescriptionSet = false

    private fun cancelIdleFactoryDisposeLocked() {
        idleFactoryDisposeJob?.cancel()
        idleFactoryDisposeJob = null
    }

    private fun scheduleIdleFactoryDisposeLocked() {
        if (released || idleFactoryDisposeDelayMs <= 0L) return
        if (factory == null && adm == null) return
        val hasSession = synchronized(sessionLock) {
            peerConnection != null || activeSessionId != 0L || localTrack != null || audioSource != null
        }
        if (hasSession) return
        idleFactoryDisposeJob?.cancel()
        idleFactoryDisposeJob = scope.launch {
            delay(idleFactoryDisposeDelayMs)
            disposeFactoryIfIdle()
        }
    }

    private fun ensureFactory(): PeerConnectionFactory? {
        if (released) return null
        return synchronized(factoryLock) {
            if (released) return@synchronized null
            cancelIdleFactoryDisposeLocked()
            factory?.let { return@synchronized it }
            var module: AudioDeviceModule? = null
            try {
                module = AudioDeviceModule(AudioLayer.kPlatformDefaultAudio)
                val created = PeerConnectionFactory(module)
                adm = module
                factory = created
                created
            } catch (_: Throwable) {
                runCatching { module?.dispose() }
                null
            }
        }
    }

    private fun isLikelyVirtualCaptureDevice(name: String): Boolean {
        val lower = name.lowercase()
        return lower.contains("picostreaming") ||
            lower.contains("pico streaming") ||
            lower.contains("steam streaming") ||
            lower.contains("oculus") ||
            lower.contains("virtual") ||
            lower.contains("vb-audio") ||
            lower.contains("cable output") ||
            lower.contains("stereo mix") ||
            lower.contains("立体声混音") ||
            lower.contains("what u hear")
    }

    private fun applyRecordingDevice(module: AudioDeviceModule, restartIfActive: Boolean) {
        val devices = module.recordingDevices
        if (devices.isEmpty()) return
        val target = selectedInputId?.let { id -> devices.firstOrNull { it.descriptor == id } }
            ?: devices.firstOrNull { !isLikelyVirtualCaptureDevice(it.name) }
            ?: devices.first()
        selectedInputId = target.descriptor
        synchronized(sessionLock) {
            if (restartIfActive && peerConnection != null) {
                runCatching { module.stopRecording() }
                module.setRecordingDevice(target)
                runCatching { module.initRecording() }
                runCatching { module.startRecording() }
            } else {
                runCatching { module.stopRecording() }
                module.setRecordingDevice(target)
            }
        }
    }

    private fun applyPlayoutDevice(module: AudioDeviceModule, restartIfActive: Boolean) {
        val devices = module.playoutDevices
        if (devices.isEmpty()) return
        val target = selectedOutputId?.let { id -> devices.firstOrNull { it.descriptor == id } }
            ?: devices.first()
        selectedOutputId = target.descriptor
        synchronized(sessionLock) {
            if (restartIfActive && peerConnection != null) {
                runCatching { module.stopPlayout() }
                module.setPlayoutDevice(target)
                runCatching { module.initPlayout() }
                runCatching { module.startPlayout() }
            } else {
                runCatching { module.stopPlayout() }
                module.setPlayoutDevice(target)
            }
        }
    }

    override fun availableAudioRoutes(): List<VoiceAudioRoute> = listOf(VoiceAudioRoute.DEFAULT)

    override fun refreshDevices(): Pair<List<VoiceAudioDevice>, List<VoiceAudioDevice>> = try {
        synchronized(factoryLock) {
            if (released) return emptyList<VoiceAudioDevice>() to emptyList()
            activeOps += 1
            try {
                ensureFactory()
                val rawCaptures = adm?.recordingDevices ?: MediaDevices.getAudioCaptureDevices()
                val rawRenders = adm?.playoutDevices ?: MediaDevices.getAudioRenderDevices()
                val preferredCaptureIdx = rawCaptures.indexOfFirst { !isLikelyVirtualCaptureDevice(it.name) }
                    .let { if (it >= 0) it else 0 }
                val captures = rawCaptures.mapIndexed { idx, d ->
                    VoiceAudioDevice(id = d.descriptor, name = d.name, isDefault = idx == preferredCaptureIdx)
                }
                val renders = rawRenders.mapIndexed { idx, d ->
                    VoiceAudioDevice(id = d.descriptor, name = d.name, isDefault = idx == 0)
                }
                scheduleIdleFactoryDisposeLocked()
                captures to renders
            } finally {
                activeOps = (activeOps - 1).coerceAtLeast(0)
            }
        }
    } catch (_: Throwable) {
        emptyList<VoiceAudioDevice>() to emptyList()
    }

    override fun selectInputDevice(id: String) {
        selectedInputId = id
        synchronized(factoryLock) {
            if (released) return
            activeOps += 1
            try {
                ensureFactory()
                runCatching {
                    val module = adm ?: return
                    applyRecordingDevice(module, restartIfActive = true)
                }
                scheduleIdleFactoryDisposeLocked()
            } finally {
                activeOps = (activeOps - 1).coerceAtLeast(0)
            }
        }
    }

    override fun selectOutputDevice(id: String) {
        selectedOutputId = id
        synchronized(factoryLock) {
            if (released) return
            activeOps += 1
            try {
                ensureFactory()
                runCatching {
                    val module = adm ?: return
                    applyPlayoutDevice(module, restartIfActive = true)
                }
                scheduleIdleFactoryDisposeLocked()
            } finally {
                activeOps = (activeOps - 1).coerceAtLeast(0)
            }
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

        val config = RTCConfiguration()
        iceServers.forEach { server ->
            val rtcServer = RTCIceServer().apply {
                urls.addAll(server.urls)
                if (!server.username.isNullOrEmpty()) username = server.username
                if (!server.credential.isNullOrEmpty()) password = server.credential
            }
            config.iceServers.add(rtcServer)
        }

        val pc: RTCPeerConnection
        var setupError: String? = null
        val createdPc: RTCPeerConnection? = synchronized(factoryLock) {
            if (released || activeSessionId != mySessionId) {
                return
            }
            activeOps += 1
            try {
            val f = ensureFactory()
            if (f == null) {
                setupError = "webrtc_native_init_failed"
                return@synchronized null
            }
            adm?.let { module ->
                runCatching { applyRecordingDevice(module, restartIfActive = false) }
                runCatching { applyPlayoutDevice(module, restartIfActive = false) }
            }
            var builtPc: RTCPeerConnection? = null
            var builtSrc: AudioTrackSource? = null
            var builtTrack: AudioTrack? = null
            try {
                builtPc = f.createPeerConnection(
                    config,
                    object : PeerConnectionObserver {
                        override fun onIceCandidate(candidate: RTCIceCandidate?) {
                            if (activeSessionId != mySessionId) return
                            if (candidate != null) {
                                onLocalIce(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex)
                            }
                        }

                        override fun onIceConnectionChange(state: RTCIceConnectionState?) {
                            if (activeSessionId != mySessionId) return
                            currentIceState = state?.name?.lowercase() ?: "unknown"
                            val connected = state == RTCIceConnectionState.CONNECTED || state == RTCIceConnectionState.COMPLETED
                            qualityCallback?.invoke(
                                VoiceCallQuality(
                                    signalBars = if (connected) 2 else 1,
                                    iceState = currentIceState,
                                ),
                            )
                        }
                    },
                )
                val options = AudioOptions().apply {
                    echoCancellation = true
                    autoGainControl = true
                    noiseSuppression = true
                    highpassFilter = true
                }
                builtSrc = f.createAudioSource(options)
                builtTrack = f.createAudioTrack("hikaria-mic", builtSrc)
                builtTrack.setEnabled(!currentMuted)
                val attached = synchronized(sessionLock) {
                    if (released || activeSessionId != mySessionId) {
                        false
                    } else {
                        peerConnection = builtPc
                        audioSource = builtSrc
                        localTrack = builtTrack
                        true
                    }
                }
                if (!attached) {
                    runCatching { builtTrack.dispose() }
                    runCatching { builtSrc.dispose() }
                    runCatching { builtPc.close() }
                    return@synchronized null
                }
                builtPc.addTrack(builtTrack, listOf("hikaria-voice"))
                val targetPc = builtPc
                targetPc.createOffer(
                    RTCOfferOptions(),
                    object : CreateSessionDescriptionObserver {
                        override fun onSuccess(description: RTCSessionDescription?) {
                            if (released || activeSessionId != mySessionId || peerConnection !== targetPc) return
                            if (description == null) {
                                onMediaError("empty_local_offer")
                                return
                            }
                            targetPc.setLocalDescription(
                                description,
                                object : SetSessionDescriptionObserver {
                                    override fun onSuccess() {
                                        if (released || activeSessionId != mySessionId || peerConnection !== targetPc) return
                                        onLocalOffer(description.sdp)
                                    }

                                    override fun onFailure(error: String?) {
                                        if (released || activeSessionId != mySessionId || peerConnection !== targetPc) return
                                        onMediaError(error ?: "set_local_desc_failed")
                                    }
                                },
                            )
                        }

                        override fun onFailure(error: String?) {
                            if (released || activeSessionId != mySessionId || peerConnection !== targetPc) return
                            onMediaError(error ?: "create_offer_failed")
                        }
                    },
                )
                targetPc
            } catch (t: Throwable) {
                synchronized(sessionLock) {
                    if (peerConnection === builtPc) peerConnection = null
                    if (audioSource === builtSrc) audioSource = null
                    if (localTrack === builtTrack) localTrack = null
                }
                runCatching { builtTrack?.dispose() }
                runCatching { builtSrc?.dispose() }
                runCatching { builtPc?.close() }
                setupError = t.message ?: "peer_connection_failed"
                null
            }
            } finally {
                activeOps = (activeOps - 1).coerceAtLeast(0)
            }
        }
        if (setupError != null) {
            onMediaError(setupError!!)
            return
        }
        if (createdPc == null) return
        pc = createdPc

        startStatsPolling(pc, mySessionId)
    }

    override fun applyRemoteAnswer(sdp: String) {
        if (sdp.isBlank()) return
        synchronized(factoryLock) {
            if (released) return
            val pc = peerConnection ?: return
            val mySessionId = activeSessionId
            if (mySessionId == 0L) return
            synchronized(remoteIceLock) {
                if (activeSessionId != mySessionId || peerConnection !== pc) return
                remoteDescriptionSet = false
            }
            activeOps += 1
            try {
                runCatching {
                    val desc = RTCSessionDescription(RTCSdpType.ANSWER, sdp)
                    pc.setRemoteDescription(
                        desc,
                        object : SetSessionDescriptionObserver {
                            override fun onSuccess() {
                                val queued = synchronized(remoteIceLock) {
                                    if (released || activeSessionId != mySessionId || peerConnection !== pc) return
                                    remoteDescriptionSet = true
                                    val copy = pendingRemoteIce.toList()
                                    pendingRemoteIce.clear()
                                    copy
                                }
                                if (queued.isNotEmpty()) {
                                    // Replay off the WebRTC signaling thread so acquiring factoryLock can
                                    // never deadlock against stopSession() calling pc.close().
                                    scope.launch {
                                        for (queuedCandidate in queued) {
                                            synchronized(factoryLock) {
                                                if (released || activeSessionId != mySessionId || peerConnection !== pc) {
                                                    return@launch
                                                }
                                                runCatching { pc.addIceCandidate(queuedCandidate) }
                                            }
                                        }
                                    }
                                }
                            }

                            override fun onFailure(error: String?) {
                                val errCb = synchronized(sessionLock) {
                                    if (activeSessionId == mySessionId && peerConnection === pc) mediaErrorCallback else null
                                }
                                synchronized(remoteIceLock) {
                                    if (activeSessionId != mySessionId || peerConnection !== pc) return
                                    remoteDescriptionSet = false
                                    pendingRemoteIce.clear()
                                }
                                if (errCb != null) {
                                    scope.launch { errCb(error ?: "set_remote_desc_failed") }
                                }
                            }
                        },
                    )
                }
            } finally {
                activeOps = (activeOps - 1).coerceAtLeast(0)
            }
        }
    }

    override fun addRemoteIceCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int?) {
        val iceCandidate = RTCIceCandidate(sdpMid.orEmpty(), sdpMLineIndex ?: 0, candidate)
        synchronized(factoryLock) {
            if (released) return
            val pc = peerConnection ?: return
            val mySessionId = activeSessionId
            if (mySessionId == 0L) return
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
            if (shouldQueue) return
            activeOps += 1
            try {
                if (!released && activeSessionId == mySessionId && peerConnection === pc) {
                    runCatching {
                        pc.addIceCandidate(iceCandidate)
                    }
                }
            } finally {
                activeOps = (activeOps - 1).coerceAtLeast(0)
            }
        }
    }

    override fun setMuted(muted: Boolean) {
        currentMuted = muted
        synchronized(factoryLock) {
            if (released) return
            runCatching { localTrack?.setEnabled(!muted) }
        }
    }

    override fun setAudioRoute(route: VoiceAudioRoute) = Unit

    override fun playRingtone() {
        startToneLoop(freqA = 440.0, freqB = 480.0, onMs = 900L, offMs = 1_300L, gain = 0.14)
    }

    override fun playRingback() {
        startToneLoop(freqA = 425.0, freqB = 0.0, onMs = 1_000L, offMs = 2_200L, gain = 0.09)
    }

    private fun startToneLoop(freqA: Double, freqB: Double, onMs: Long, offMs: Long, gain: Double) {
        stopTones()
        toneJob = scope.launch {
            runCatching {
                val sampleRate = 24_000f
                val format = AudioFormat(sampleRate, 16, 1, true, false)
                val line = AudioSystem.getSourceDataLine(format)
                line.open(format)
                line.start()
                try {
                    val sampleCount = (sampleRate * (onMs / 1000.0)).toInt()
                    val buf = ByteArray(sampleCount * 2)
                    for (i in 0 until sampleCount) {
                        val fade = when {
                            i < 480 -> i / 480.0
                            i > sampleCount - 480 -> (sampleCount - i) / 480.0
                            else -> 1.0
                        }
                        val t = i / sampleRate.toDouble()
                        val s = if (freqB > 0.0) {
                            (sin(2.0 * PI * freqA * t) + sin(2.0 * PI * freqB * t)) * 0.5
                        } else {
                            sin(2.0 * PI * freqA * t)
                        }
                        val v = (s * gain * fade * Short.MAX_VALUE).toInt().toShort()
                        buf[i * 2] = (v.toInt() and 0xFF).toByte()
                        buf[i * 2 + 1] = ((v.toInt() shr 8) and 0xFF).toByte()
                    }
                    while (isActive) {
                        line.write(buf, 0, buf.size)
                        delay(offMs)
                    }
                } finally {
                    runCatching { line.stop() }
                    runCatching { line.close() }
                }
            }
        }
    }

    override fun stopTones() {
        toneJob?.cancel()
        toneJob = null
    }

    private fun startStatsPolling(pc: RTCPeerConnection, sessionId: Long) {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive && !released && activeSessionId == sessionId && peerConnection === pc) {
                runCatching {
                    synchronized(factoryLock) {
                        if (released || activeSessionId != sessionId || peerConnection !== pc) {
                            return@synchronized
                        }
                        activeOps += 1
                        try {
                            pc.getStats { report ->
                                if (released || activeSessionId != sessionId || peerConnection !== pc) {
                                    return@getStats
                                }
                                var selectedPairId: String? = null
                                for (stat in report.stats.values) {
                                    if (stat.type.name == "TRANSPORT" || stat.type.name == "transport") {
                                        val pairId = stat.attributes["selectedCandidatePairId"] as? String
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

                                for (stat in report.stats.values) {
                                    val members = stat.attributes
                                    when (stat.type.name) {
                                        "CANDIDATE_PAIR", "candidate-pair" -> {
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
                                        "OUTBOUND_RTP", "outbound-rtp" -> {
                                            if (members["kind"] == "audio") {
                                                txPackets = (members["packetsSent"] as? Number)?.toLong() ?: txPackets
                                            }
                                        }
                                        "INBOUND_RTP", "inbound-rtp" -> {
                                            if (members["kind"] == "audio") {
                                                rxPackets = (members["packetsReceived"] as? Number)?.toLong() ?: rxPackets
                                                val lvl = (members["audioLevel"] as? Number)?.toFloat()
                                                if (lvl != null) remoteLvl = lvl.coerceIn(0f, 1f)
                                            }
                                        }
                                        "MEDIA_SOURCE", "media-source" -> {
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
                                if (!released && activeSessionId == sessionId && peerConnection === pc) {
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
                        } finally {
                            activeOps = (activeOps - 1).coerceAtLeast(0)
                        }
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
        val oldStats: Job?
        val oldTrack: AudioTrack?
        val oldSource: AudioTrackSource?
        val oldPc: RTCPeerConnection?
        synchronized(factoryLock) {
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
            oldStats?.cancel()
            stopTones()
            runCatching {
                oldPc?.senders?.forEach { sender ->
                    runCatching { oldPc.removeTrack(sender) }
                    runCatching { sender.dispose() }
                }
            }
            runCatching { oldPc?.close() }
            runCatching { oldTrack?.dispose() }
            runCatching { oldSource?.dispose() }
            synchronized(remoteIceLock) {
                remoteDescriptionSet = false
                pendingRemoteIce.clear()
            }
            scheduleIdleFactoryDisposeLocked()
        }
    }

    /**
     * Disposes idle native WebRTC [PeerConnectionFactory] and [AudioDeviceModule] instances
     * (and their 4-6 native worker threads) when no call session or native op is active.
     * Subsequent calls transparently recreate the factory on demand.
     */
    fun disposeFactoryIfIdle(): Boolean {
        val oldFactory: PeerConnectionFactory?
        val oldAdm: AudioDeviceModule?
        synchronized(factoryLock) {
            if (released || activeOps > 0) return false
            val hasActiveSession = synchronized(sessionLock) {
                peerConnection != null || activeSessionId != 0L || localTrack != null || audioSource != null
            }
            if (hasActiveSession) return false
            if (factory == null && adm == null) return false
            cancelIdleFactoryDisposeLocked()
            oldFactory = factory
            factory = null
            oldAdm = adm
            adm = null
            runCatching { oldFactory?.dispose() }
            runCatching { oldAdm?.dispose() }
        }
        return true
    }

    internal fun hasInitializedFactoryForTest(): Boolean =
        synchronized(factoryLock) { factory != null || adm != null }

    internal fun isReleasedForTest(): Boolean = released

    override fun release() {
        val oldFactory: PeerConnectionFactory?
        val oldAdm: AudioDeviceModule?
        synchronized(factoryLock) {
            if (released) return
            released = true
            cancelIdleFactoryDisposeLocked()
            stopSession()
            oldFactory = factory
            factory = null
            oldAdm = adm
            adm = null
            runCatching { oldFactory?.dispose() }
            runCatching { oldAdm?.dispose() }
        }
        scope.cancel()
    }
}
