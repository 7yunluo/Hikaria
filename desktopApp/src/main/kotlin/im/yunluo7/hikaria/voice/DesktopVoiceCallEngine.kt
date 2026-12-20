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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.sin

class DesktopVoiceCallEngine : VoiceMediaEngine {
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
    private var currentMuted = false
    @Volatile
    private var currentIceState = "new"
    @Volatile
    private var qualityCallback: ((VoiceCallQuality) -> Unit)? = null
    private val sessionLock = Any()
    private val sessionCounter = AtomicLong(0L)
    @Volatile
    private var activeSessionId = 0L
    @Volatile
    private var activeCallId: String? = null
    private val remoteIceLock = Any()
    private val pendingRemoteIce = ArrayDeque<RTCIceCandidate>()
    @Volatile
    private var remoteDescriptionSet = false

    private fun ensureFactory(): PeerConnectionFactory? {
        factory?.let { return it }
        synchronized(this) {
            factory?.let { return it }
            return try {
                val module = AudioDeviceModule(AudioLayer.kPlatformDefaultAudio)
                val created = PeerConnectionFactory(module)
                adm = module
                factory = created
                created
            } catch (_: Throwable) {
                null
            }
        }
    }

    override fun availableAudioRoutes(): List<VoiceAudioRoute> = listOf(VoiceAudioRoute.DEFAULT)

    override fun refreshDevices(): Pair<List<VoiceAudioDevice>, List<VoiceAudioDevice>> = try {
        val captures = MediaDevices.getAudioCaptureDevices().mapIndexed { idx, d ->
            VoiceAudioDevice(id = d.descriptor, name = d.name, isDefault = idx == 0)
        }
        val renders = MediaDevices.getAudioRenderDevices().mapIndexed { idx, d ->
            VoiceAudioDevice(id = d.descriptor, name = d.name, isDefault = idx == 0)
        }
        captures to renders
    } catch (_: Throwable) {
        emptyList<VoiceAudioDevice>() to emptyList()
    }

    override fun selectInputDevice(id: String) {
        runCatching {
            val module = adm ?: return
            val target = MediaDevices.getAudioCaptureDevices().firstOrNull { it.descriptor == id } ?: return
            module.setRecordingDevice(target)
        }
    }

    override fun selectOutputDevice(id: String) {
        runCatching {
            val module = adm ?: return
            val target = MediaDevices.getAudioRenderDevices().firstOrNull { it.descriptor == id } ?: return
            module.setPlayoutDevice(target)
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
            currentIceState = "new"
        }
        synchronized(remoteIceLock) {
            remoteDescriptionSet = false
            pendingRemoteIce.clear()
        }

        val f = ensureFactory()
        if (f == null) {
            onMediaError("webrtc_native_init_failed")
            return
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

        val pc = try {
            f.createPeerConnection(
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
                        qualityCallback?.invoke(
                            VoiceCallQuality(
                                signalBars = if (state == RTCIceConnectionState.FAILED) 1 else 4,
                                iceState = currentIceState,
                            ),
                        )
                    }
                },
            )
        } catch (t: Throwable) {
            onMediaError(t.message ?: "peer_connection_failed")
            return
        }
        val options = AudioOptions().apply {
            echoCancellation = true
            autoGainControl = true
            noiseSuppression = true
            highpassFilter = true
        }
        val src = f.createAudioSource(options)
        val track = f.createAudioTrack("hikaria-mic", src)
        track.setEnabled(!currentMuted)
        val attached = synchronized(sessionLock) {
            if (activeSessionId != mySessionId) {
                false
            } else {
                peerConnection = pc
                audioSource = src
                localTrack = track
                true
            }
        }
        if (!attached) {
            runCatching { track.dispose() }
            runCatching { src.dispose() }
            runCatching { pc.close() }
            return
        }
        pc.addTrack(track, listOf("hikaria-voice"))

        pc.createOffer(
            RTCOfferOptions(),
            object : CreateSessionDescriptionObserver {
                override fun onSuccess(description: RTCSessionDescription?) {
                    if (activeSessionId != mySessionId || peerConnection !== pc) return
                    if (description == null) {
                        onMediaError("empty_local_offer")
                        return
                    }
                    pc.setLocalDescription(
                        description,
                        object : SetSessionDescriptionObserver {
                            override fun onSuccess() {
                                if (activeSessionId != mySessionId || peerConnection !== pc) return
                                onLocalOffer(description.sdp)
                            }

                            override fun onFailure(error: String?) {
                                if (activeSessionId != mySessionId || peerConnection !== pc) return
                                onMediaError(error ?: "set_local_desc_failed")
                            }
                        },
                    )
                }

                override fun onFailure(error: String?) {
                    if (activeSessionId != mySessionId || peerConnection !== pc) return
                    onMediaError(error ?: "create_offer_failed")
                }
            },
        )

        startStatsPolling(pc, mySessionId)
    }

    override fun applyRemoteAnswer(sdp: String) {
        val pc = peerConnection ?: return
        val mySessionId = activeSessionId
        if (mySessionId == 0L || sdp.isBlank()) return
        synchronized(remoteIceLock) {
            if (activeSessionId != mySessionId || peerConnection !== pc) return
            remoteDescriptionSet = false
        }
        runCatching {
            val desc = RTCSessionDescription(RTCSdpType.ANSWER, sdp)
            pc.setRemoteDescription(
                desc,
                object : SetSessionDescriptionObserver {
                    override fun onSuccess() {
                        val queued = synchronized(remoteIceLock) {
                            if (activeSessionId != mySessionId || peerConnection !== pc) return
                            remoteDescriptionSet = true
                            val copy = pendingRemoteIce.toList()
                            pendingRemoteIce.clear()
                            copy
                        }
                        queued.forEach { queuedCandidate ->
                            if (activeSessionId != mySessionId || peerConnection !== pc) return
                            runCatching { pc.addIceCandidate(queuedCandidate) }
                        }
                    }

                    override fun onFailure(error: String?) {
                        synchronized(remoteIceLock) {
                            if (activeSessionId != mySessionId || peerConnection !== pc) return
                            remoteDescriptionSet = false
                            pendingRemoteIce.clear()
                        }
                    }
                },
            )
        }
    }

    override fun addRemoteIceCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int?) {
        val pc = peerConnection ?: return
        val mySessionId = activeSessionId
        if (mySessionId == 0L) return
        val iceCandidate = RTCIceCandidate(sdpMid.orEmpty(), sdpMLineIndex ?: 0, candidate)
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
        if (activeSessionId == mySessionId && peerConnection === pc) {
            runCatching {
                pc.addIceCandidate(iceCandidate)
            }
        }
    }

    override fun setMuted(muted: Boolean) {
        currentMuted = muted
        runCatching { localTrack?.setEnabled(!muted) }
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
            while (isActive && activeSessionId == sessionId && peerConnection === pc) {
                runCatching {
                    pc.getStats { report ->
                        var rttMs: Int? = null
                        var remoteLvl = 0f
                        var localLvl = 0f
                        for (stat in report.stats.values) {
                            val members = stat.attributes
                            when (stat.type.name) {
                                "CANDIDATE_PAIR", "candidate-pair" -> {
                                    if (members["state"] == "succeeded" && members["nominated"] == true) {
                                        val rttSec = (members["currentRoundTripTime"] as? Number)?.toDouble()
                                        if (rttSec != null) rttMs = (rttSec * 1000.0).toInt()
                                    }
                                }
                                "INBOUND_RTP", "inbound-rtp" -> {
                                    if (members["kind"] == "audio") {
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
                        val bars = when {
                            rttMs == null -> if (currentIceState == "connected" || currentIceState == "completed") 4 else 3
                            rttMs < 90 -> 4
                            rttMs < 200 -> 3
                            rttMs < 400 -> 2
                            else -> 1
                        }
                        if (activeSessionId == sessionId && peerConnection === pc) {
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
            currentIceState = "idle"
        }
        oldStats?.cancel()
        stopTones()
        runCatching { oldTrack?.dispose() }
        runCatching { oldSource?.dispose() }
        runCatching { oldPc?.close() }
        synchronized(remoteIceLock) {
            remoteDescriptionSet = false
            pendingRemoteIce.clear()
        }
    }
}
