// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.DecodedPcm
import im.yunluo7.hikaria.protocol.MAX_VOICE_RECORD_MS
import im.yunluo7.hikaria.protocol.MIN_VOICE_RECORD_MS
import im.yunluo7.hikaria.protocol.RecordedVoicePayload
import im.yunluo7.hikaria.protocol.VOICE_SAMPLE_RATE
import im.yunluo7.hikaria.protocol.VoiceAnalysisResult
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.protocol.VoicePlaybackSpeed
import im.yunluo7.hikaria.protocol.VoiceRecordingMode
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import im.yunluo7.hikaria.ui.media.ByteBudgetLruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.TargetDataLine
import javax.swing.SwingUtilities
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin pitch-preserving WSOLA time-stretcher for mono 16-bit PCM.
 */
object PcmTimeStretcher {
    private const val WINDOW_MS = 30
    private const val SEARCH_MS = 6

    fun stretch(
        samples: ShortArray,
        speed: Float,
        sampleRate: Int = VOICE_SAMPLE_RATE,
    ): ShortArray {
        if (samples.isEmpty() || abs(speed - 1.0f) < 0.01f) return samples
        val clampedSpeed = speed.coerceIn(0.5f, 3.0f)
        val frameLen = ((sampleRate * WINDOW_MS) / 1000).coerceAtLeast(64) and 1.inv()
        val hopOut = frameLen / 2
        val searchRadius = ((sampleRate * SEARCH_MS) / 1000).coerceAtLeast(16)
        if (samples.size <= frameLen) {
            val outLen = (samples.size / clampedSpeed).roundToInt().coerceAtLeast(1)
            return ShortArray(outLen) { i ->
                val srcIdx = (i * clampedSpeed).roundToInt().coerceIn(0, samples.lastIndex)
                samples[srcIdx]
            }
        }

        val win = buildHannWindow(frameLen)
        val estOutLen = (samples.size / clampedSpeed).roundToInt().coerceAtLeast(hopOut)
        val out = ShortArray(estOutLen + frameLen)
        var outWrite = 0

        val prevTail = FloatArray(hopOut)
        for (i in 0 until hopOut) {
            prevTail[i] = samples[i].toFloat() * win[hopOut + i]
        }

        var inPos = 0
        while (inPos + frameLen < samples.size) {
            val nominalPos = (inPos + (hopOut * clampedSpeed).roundToInt()).coerceIn(0, samples.size - frameLen)
            val bestPos = findBestOverlapPosition(
                samples = samples,
                prevTail = prevTail,
                nominalPos = nominalPos,
                hopOut = hopOut,
                frameLen = frameLen,
                searchRadius = searchRadius,
            )
            if (outWrite + hopOut > out.size) break
            for (i in 0 until hopOut) {
                val mixed = prevTail[i] + samples[bestPos + i].toFloat() * win[i]
                out[outWrite + i] = mixed.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                prevTail[i] = samples[bestPos + hopOut + i].toFloat() * win[hopOut + i]
            }
            outWrite += hopOut
            inPos += (hopOut * clampedSpeed).roundToInt().coerceAtLeast(1)
        }
        return out.copyOf(outWrite)
    }

    class StreamProcessor(sampleRate: Int = VOICE_SAMPLE_RATE) {
        val frameLen: Int = ((sampleRate * WINDOW_MS) / 1000).coerceAtLeast(64) and 1.inv()
        val hopOut: Int = frameLen / 2
        private val searchRadius: Int = ((sampleRate * SEARCH_MS) / 1000).coerceAtLeast(16)
        private val win: FloatArray = buildHannWindow(frameLen)
        private val prevTail = FloatArray(hopOut)
        private var hasTail = false

        fun reset() {
            prevTail.fill(0f)
            hasTail = false
        }

        /**
         * Reads one output hop of [hopOut] samples starting from [inPos] at [speed],
         * writing 16-bit LE PCM into [outBytes] and returning the next source sample index.
         */
        fun step(
            samples: ShortArray,
            inPos: Int,
            speed: Float,
            outBytes: ByteArray,
        ): Pair<Int, Int> {
            val remaining = samples.size - inPos
            if (remaining <= 0) return 0 to samples.size

            val clampedSpeed = speed.coerceIn(0.5f, 3.0f)
            if (abs(clampedSpeed - 1.0f) < 0.01f) {
                val count = min(hopOut, remaining)
                for (i in 0 until count) {
                    val s = samples[inPos + i].toInt()
                    outBytes[i * 2] = (s and 0xFF).toByte()
                    outBytes[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
                    prevTail[i] = samples[inPos + i].toFloat() * win[hopOut + i]
                }
                hasTail = true
                return (count * 2) to (inPos + count)
            }

            if (remaining <= frameLen) {
                val outSamples = (remaining / clampedSpeed).roundToInt().coerceAtLeast(1).coerceAtMost(hopOut)
                for (i in 0 until outSamples) {
                    val srcIdx = (inPos + (i * clampedSpeed).roundToInt()).coerceIn(0, samples.lastIndex)
                    val s = samples[srcIdx].toInt()
                    outBytes[i * 2] = (s and 0xFF).toByte()
                    outBytes[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
                }
                return (outSamples * 2) to samples.size
            }

            if (!hasTail) {
                val tailStart = (inPos - hopOut).coerceAtLeast(0)
                for (i in 0 until hopOut) {
                    val idx = (tailStart + i).coerceIn(0, samples.lastIndex)
                    prevTail[i] = samples[idx].toFloat() * win[hopOut + i]
                }
                hasTail = true
            }

            val nominalPos = inPos.coerceIn(0, samples.size - frameLen)
            val bestPos = findBestOverlapPosition(
                samples = samples,
                prevTail = prevTail,
                nominalPos = nominalPos,
                hopOut = hopOut,
                frameLen = frameLen,
                searchRadius = searchRadius,
            )

            for (i in 0 until hopOut) {
                val mixed = prevTail[i] + samples[bestPos + i].toFloat() * win[i]
                val s = mixed.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outBytes[i * 2] = (s and 0xFF).toByte()
                outBytes[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
                prevTail[i] = samples[bestPos + hopOut + i].toFloat() * win[hopOut + i]
            }
            val nextInPos = (inPos + (hopOut * clampedSpeed).roundToInt().coerceAtLeast(1))
                .coerceAtMost(samples.size)
            return (hopOut * 2) to nextInPos
        }
    }

    private fun buildHannWindow(frameLen: Int): FloatArray = FloatArray(frameLen) { i ->
        (0.5 * (1.0 - cos((2.0 * PI * i) / frameLen))).toFloat()
    }

    private fun findBestOverlapPosition(
        samples: ShortArray,
        prevTail: FloatArray,
        nominalPos: Int,
        hopOut: Int,
        frameLen: Int,
        searchRadius: Int,
    ): Int {
        val minPos = (nominalPos - searchRadius).coerceAtLeast(0)
        val maxPos = (nominalPos + searchRadius).coerceAtMost(samples.size - frameLen)
        if (minPos >= maxPos) return nominalPos.coerceIn(0, (samples.size - frameLen).coerceAtLeast(0))

        var bestPos = nominalPos.coerceIn(minPos, maxPos)
        var bestScore = Float.NEGATIVE_INFINITY
        var cand = minPos
        while (cand <= maxPos) {
            var corr = 0f
            var i = 0
            while (i < hopOut) {
                corr += prevTail[i] * samples[cand + i]
                i += 2
            }
            if (corr > bestScore) {
                bestScore = corr
                bestPos = cand
            }
            cand += 2
        }
        return bestPos
    }
}

object DesktopAudioDecoder {
    private const val MAX_PCM_BYTES = VOICE_SAMPLE_RATE * 2 * 600 // 10 minutes cap
    private const val MAX_CACHE_ENTRIES = 6
    internal const val MAX_CACHE_BYTES = 16L * 1024L * 1024L
    internal const val MODERATE_TRIM_BYTES = 6L * 1024L * 1024L

    private val pcmCache = ByteBudgetLruCache<String, DecodedPcm>(
        maxBytes = MAX_CACHE_BYTES,
        maxEntries = MAX_CACHE_ENTRIES,
    ) { it.samples.size.toLong() * 2L }

    fun trimMemory(aggressive: Boolean = false) {
        if (aggressive) {
            pcmCache.clear()
        } else {
            pcmCache.trimToBytes(MODERATE_TRIM_BYTES)
        }
    }

    fun clearCache() {
        pcmCache.clear()
    }

    internal fun currentCacheBytes(): Long = pcmCache.currentBytes()

    internal fun currentCacheSize(): Int = pcmCache.size()

    internal fun putCachedForTest(key: String, pcm: DecodedPcm) {
        pcmCache.put(key, pcm)
    }

    fun decodeToPcm(file: File): Result<DecodedPcm> {
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            return Result.failure(IllegalStateException("语音文件不存在"))
        }
        val key = "${file.absolutePath}:${file.lastModified()}:${file.length()}"
        pcmCache.get(key)?.let { return Result.success(it) }

        val result = runCatching {
            val head = ByteArray(12)
            val headRead = file.inputStream().use { it.read(head) }
            val decoded = if (headRead >= 12 && VoiceWaveformCodec.isWavHeader(head)) {
                val wavBytes = file.readBytes()
                val parsed = VoiceWaveformCodec.parseWavPcm16(wavBytes)
                    ?: error("无法解析 WAV 语音文件")
                if (parsed.sampleRate != VOICE_SAMPLE_RATE) {
                    val resampled = VoiceWaveformCodec.resamplePcm16Mono(
                        parsed.samples,
                        fromRate = parsed.sampleRate,
                        toRate = VOICE_SAMPLE_RATE,
                    )
                    DecodedPcm(
                        samples = resampled,
                        sampleRate = VOICE_SAMPLE_RATE,
                        durationMs = (resampled.size.toLong() * 1000L) / VOICE_SAMPLE_RATE,
                    )
                } else {
                    parsed
                }
            } else {
                decodeViaFfmpeg(file)
            }
            pcmCache.put(key, decoded)
            decoded
        }
        return result
    }

    fun analyzeFile(cacheKey: String, url: String, file: File): VoiceAnalysisResult? {
        val existing = VoiceMetadataCache.get(cacheKey, url)
        if (existing != null && existing.durationMs > 0L && existing.waveform.isNotEmpty()) {
            return existing
        }
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null

        // Fast streaming 32 KB path for WAV files: computes 100 waveform bars without
        // file.readBytes(), ShortArray conversion, or polluting pcmCache.
        VoiceWaveformCodec.analyzeWavFile(file, barCount = 100)?.let { analyzed ->
            VoiceMetadataCache.put(cacheKey, url, analyzed)
            return analyzed
        }

        // If playback already decoded this clip into pcmCache, reuse it without spawning ffmpeg.
        val key = "${file.absolutePath}:${file.lastModified()}:${file.length()}"
        pcmCache.get(key)?.let { cachedPcm ->
            val waveform = VoiceWaveformCodec.computeWaveformFromPcm16(cachedPcm.samples)
            val result = VoiceAnalysisResult(durationMs = cachedPcm.durationMs, waveform = waveform)
            VoiceMetadataCache.put(cacheKey, url, result)
            return result
        }

        // Non-WAV fallback: decode PCM bytes via ffmpeg and compute waveform directly from
        // little-endian PCM16 bytes without ShortArray allocation or caching full PCM in pcmCache.
        val pcmBytes = runCatching { decodeViaFfmpegBytes(file) }.getOrNull() ?: return null
        val durationMs = ((pcmBytes.size / 2).toLong() * 1000L) / VOICE_SAMPLE_RATE
        val waveform = VoiceWaveformCodec.computeWaveformFromPcm16Bytes(pcmBytes, barCount = 100)
        val result = VoiceAnalysisResult(durationMs = durationMs, waveform = waveform)
        VoiceMetadataCache.put(cacheKey, url, result)
        return result
    }

    private fun decodeViaFfmpeg(file: File): DecodedPcm {
        val pcmBytes = decodeViaFfmpegBytes(file)
        val shorts = VoiceWaveformCodec.pcm16BytesToShorts(pcmBytes)
        val durationMs = (shorts.size.toLong() * 1000L) / VOICE_SAMPLE_RATE
        return DecodedPcm(samples = shorts, sampleRate = VOICE_SAMPLE_RATE, durationMs = durationMs)
    }

    private fun decodeViaFfmpegBytes(file: File): ByteArray {
        val ffmpeg = findExecutable("ffmpeg")
            ?: error("需要安装 ffmpeg 以解码并绘制语音波形")
        val process = ProcessBuilder(
            ffmpeg,
            "-v",
            "error",
            "-i",
            file.absolutePath,
            "-f",
            "s16le",
            "-ac",
            "1",
            "-ar",
            VOICE_SAMPLE_RATE.toString(),
            "-",
        ).start()

        val maxErrBytes = 16_384
        val out = ByteArrayOutputStream()
        val errOut = ByteArrayOutputStream()
        val capped = AtomicBoolean(false)
        try {
            val errThread = Thread {
                runCatching {
                    val buf = ByteArray(2048)
                    process.errorStream.use { err ->
                        while (true) {
                            val n = err.read(buf)
                            if (n < 0) break
                            if (errOut.size() < maxErrBytes) {
                                errOut.write(buf, 0, min(n, maxErrBytes - errOut.size()))
                            }
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }
            val outThread = Thread {
                runCatching {
                    val buf = ByteArray(8192)
                    process.inputStream.use { input ->
                        while (out.size() < MAX_PCM_BYTES) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            val toWrite = min(n, MAX_PCM_BYTES - out.size())
                            out.write(buf, 0, toWrite)
                        }
                        if (out.size() >= MAX_PCM_BYTES) {
                            capped.set(true)
                            process.destroyForcibly()
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }

            val finished = process.waitFor(20L, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
            }
            runCatching { outThread.join(500L) }
            runCatching { errThread.join(300L) }
            val exit = if (finished) process.exitValue() else -1
            val pcmBytes = out.toByteArray()
            if (!capped.get() && (!finished || exit != 0) && pcmBytes.isEmpty()) {
                val errMsg = errOut.toString(Charsets.UTF_8).trim().ifBlank {
                    if (!finished) "ffmpeg 解码超时" else "ffmpeg 解码失败 (exit=$exit)"
                }
                error(errMsg)
            }
            return pcmBytes
        } finally {
            runCatching { process.destroyForcibly() }
        }
    }

    internal fun findExecutable(bin: String): String? = DesktopVideoEngine.findExecutable(bin)
}

object DesktopVoicePlaybackController {
    var activeMessageId by mutableStateOf<String?>(null)
        private set
    var activeRoomId by mutableStateOf<Long?>(null)
        private set
    var activeSenderName by mutableStateOf("")
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isPaused by mutableStateOf(false)
        private set
    var preparingMessageId by mutableStateOf<String?>(null)
        private set
    var currentPositionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var playbackSpeed by mutableFloatStateOf(1.0f)
        private set
    var isPreviewMode by mutableStateOf(false)
        private set

    var onTrackCompleted: ((roomId: Long, messageId: String) -> Unit)? = null

    private var prepareJob: Job? = null
    private var playThread: Thread? = null
    private var activeLine: SourceDataLine? = null
    private var activeFallbackProcess: Process? = null

    private val pauseLock = ReentrantLock()
    private val pauseCondition = pauseLock.newCondition()
    private val threadStopSignal = AtomicBoolean(false)
    private val threadPausedSignal = AtomicBoolean(false)
    private val seekSampleRequest = AtomicInteger(-1)
    private var activePcm: DecodedPcm? = null
    private var currentSampleIndex = 0

    @Volatile
    private var sessionToken = 0L

    fun initSpeed(speed: Float) {
        playbackSpeed = VoicePlaybackSpeed.fromRate(speed).rate
    }

    fun setSpeed(speed: Float) {
        playbackSpeed = VoicePlaybackSpeed.fromRate(speed).rate
    }

    fun togglePlay(
        roomId: Long,
        message: Message,
        file: MessageFile,
        store: AppStore,
        scope: CoroutineScope,
    ) {
        if (!isPreviewMode && activeMessageId == message.id) {
            if (isPlaying) {
                pause()
            } else if (isPaused) {
                resume()
            }
            return
        }
        if (preparingMessageId == message.id) {
            stop()
            return
        }
        startMessagePlayback(roomId, message, file, startFraction = 0f, store = store, scope = scope)
    }

    fun seekTo(
        roomId: Long,
        message: Message,
        file: MessageFile,
        fraction: Float,
        store: AppStore,
        scope: CoroutineScope,
    ) {
        val clamped = fraction.coerceIn(0f, 1f)
        val pcm = activePcm
        if (!isPreviewMode && activeMessageId == message.id && pcm != null && pcm.samples.isNotEmpty()) {
            val targetSample = (clamped * pcm.samples.size).roundToInt().coerceIn(0, pcm.samples.size)
            currentSampleIndex = targetSample
            seekSampleRequest.set(targetSample)
            pauseLock.withLock { pauseCondition.signalAll() }
            runCatching { activeLine?.flush() }
            val posMs = (targetSample.toLong() * 1000L) / pcm.sampleRate.coerceAtLeast(1)
            currentPositionMs = posMs
            progress = clamped
            return
        }
        startMessagePlayback(roomId, message, file, startFraction = clamped, store = store, scope = scope)
    }

    fun togglePreview(pcm: DecodedPcm) {
        if (isPreviewMode && activePcm === pcm) {
            if (isPlaying) {
                pause()
            } else if (isPaused) {
                resume()
            } else {
                stop()
                startPcmPlayback(
                    messageId = "__preview__",
                    roomId = null,
                    senderName = "录音预览",
                    pcm = pcm,
                    startFraction = 0f,
                    previewMode = true,
                    fallbackFile = null,
                    onError = {},
                )
            }
            return
        }
        stop()
        startPcmPlayback(
            messageId = "__preview__",
            roomId = null,
            senderName = "录音预览",
            pcm = pcm,
            startFraction = 0f,
            previewMode = true,
            fallbackFile = null,
            onError = {},
        )
    }

    fun seekPreview(pcm: DecodedPcm, fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        if (isPreviewMode && activePcm === pcm && pcm.samples.isNotEmpty()) {
            val targetSample = (clamped * pcm.samples.size).roundToInt().coerceIn(0, pcm.samples.size)
            currentSampleIndex = targetSample
            seekSampleRequest.set(targetSample)
            pauseLock.withLock { pauseCondition.signalAll() }
            runCatching { activeLine?.flush() }
            currentPositionMs = (targetSample.toLong() * 1000L) / pcm.sampleRate.coerceAtLeast(1)
            progress = clamped
            return
        }
        stop()
        startPcmPlayback(
            messageId = "__preview__",
            roomId = null,
            senderName = "录音预览",
            pcm = pcm,
            startFraction = clamped,
            previewMode = true,
            fallbackFile = null,
            onError = {},
        )
    }

    private fun startMessagePlayback(
        roomId: Long,
        message: Message,
        file: MessageFile,
        startFraction: Float,
        store: AppStore,
        scope: CoroutineScope,
    ) {
        stop()
        val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
            rawUrl = file.url,
            serverBaseUrl = store.currentBridgeBaseUrl,
            mimeType = file.type,
        )
        if (resolvedUrl.equals("decoding", ignoreCase = true)) {
            store.renewMessage(roomId, message)
            store.emitLocalToast("语音正在解码中，请稍候重试")
            return
        }

        preparingMessageId = message.id
        val myToken = ++sessionToken
        prepareJob = scope.launch {
            val localFile = withContext(Dispatchers.IO) {
                store.ensureVoiceFileCached(roomId, message.id, file)
            }
            if (sessionToken != myToken) return@launch
            if (localFile == null || !localFile.exists()) {
                preparingMessageId = null
                if (resolvedUrl.isBlank()) {
                    store.renewMessage(roomId, message)
                    store.emitLocalToast("正在刷新语音地址…")
                } else {
                    store.emitLocalToast("语音文件下载失败")
                }
                return@launch
            }

            val pcmResult = withContext(Dispatchers.IO) {
                val res = DesktopAudioDecoder.decodeToPcm(localFile)
                res.onSuccess { pcm ->
                    val cacheKey = MediaCacheKey.forMessageFile(roomId, message.id, file)
                    val waveform = VoiceWaveformCodec.computeWaveformFromPcm16(pcm.samples)
                    VoiceMetadataCache.put(
                        cacheKey = cacheKey,
                        url = resolvedUrl,
                        result = VoiceAnalysisResult(pcm.durationMs, waveform),
                    )
                }
                res
            }
            if (sessionToken != myToken) return@launch

            preparingMessageId = null
            store.markVoicePlayed(message.id)

            val pcm = pcmResult.getOrNull()
            if (pcm != null && pcm.samples.isNotEmpty()) {
                startPcmPlayback(
                    messageId = message.id,
                    roomId = roomId,
                    senderName = if (message.isSelf) "我" else message.username.ifBlank { message.senderId.toString() },
                    pcm = pcm,
                    startFraction = startFraction,
                    previewMode = false,
                    fallbackFile = localFile,
                    onError = { err -> store.emitLocalToast(err) },
                )
            } else {
                startExternalFallback(
                    messageId = message.id,
                    roomId = roomId,
                    senderName = if (message.isSelf) "我" else message.username.ifBlank { message.senderId.toString() },
                    file = localFile,
                    fallbackDurationMs = (file.durationSec ?: 0) * 1000L,
                    onError = { err -> store.emitLocalToast(err) },
                )
            }
        }
    }

    fun pause() {
        if (!isPlaying) return
        threadPausedSignal.set(true)
        isPlaying = false
        isPaused = true
        runCatching { activeLine?.flush() }
    }

    fun resume() {
        if (!isPaused || activeMessageId == null) return
        threadPausedSignal.set(false)
        pauseLock.withLock { pauseCondition.signalAll() }
        isPaused = false
        isPlaying = true
    }

    fun stop() {
        sessionToken++
        prepareJob?.cancel()
        prepareJob = null
        threadStopSignal.set(true)
        threadPausedSignal.set(false)
        seekSampleRequest.set(-1)
        pauseLock.withLock { pauseCondition.signalAll() }
        runCatching {
            activeLine?.stop()
            activeLine?.flush()
            activeLine?.close()
        }
        activeLine = null
        runCatching { activeFallbackProcess?.destroyForcibly() }
        activeFallbackProcess = null
        playThread = null
        activePcm = null
        currentSampleIndex = 0
        preparingMessageId = null
        activeMessageId = null
        activeRoomId = null
        activeSenderName = ""
        isPlaying = false
        isPaused = false
        isPreviewMode = false
        currentPositionMs = 0L
        durationMs = 0L
        progress = 0f
    }

    private fun startPcmPlayback(
        messageId: String,
        roomId: Long?,
        senderName: String,
        pcm: DecodedPcm,
        startFraction: Float,
        previewMode: Boolean,
        fallbackFile: File?,
        onError: (String) -> Unit,
    ) {
        val format = AudioFormat(
            pcm.sampleRate.toFloat(),
            16,
            1,
            true,
            false,
        )
        val line = runCatching {
            val info = DataLine.Info(SourceDataLine::class.java, format)
            (AudioSystem.getLine(info) as SourceDataLine).apply {
                open(format, 4096)
                start()
            }
        }.getOrNull()

        if (line == null) {
            if (fallbackFile != null && !previewMode) {
                startExternalFallback(
                    messageId = messageId,
                    roomId = roomId,
                    senderName = senderName,
                    file = fallbackFile,
                    fallbackDurationMs = pcm.durationMs,
                    onError = onError,
                )
            } else {
                onError("未找到可用的桌面音频输出设备")
            }
            return
        }

        val myToken = ++sessionToken
        threadStopSignal.set(false)
        threadPausedSignal.set(false)
        seekSampleRequest.set(-1)
        activeLine = line
        activePcm = pcm
        val startSample = (startFraction.coerceIn(0f, 1f) * pcm.samples.size).roundToInt().coerceIn(0, pcm.samples.size)
        currentSampleIndex = startSample

        activeMessageId = messageId
        activeRoomId = roomId
        activeSenderName = senderName
        isPreviewMode = previewMode
        durationMs = pcm.durationMs.coerceAtLeast(1L)
        currentPositionMs = (startSample.toLong() * 1000L) / pcm.sampleRate.coerceAtLeast(1)
        progress = startFraction.coerceIn(0f, 1f)
        isPlaying = true
        isPaused = false

        val worker = Thread {
            val processor = PcmTimeStretcher.StreamProcessor(pcm.sampleRate)
            val outBytes = ByteArray(processor.hopOut * 2)
            var cursor = startSample
            var lastUiUpdateMs = 0L
            var completedNaturally = false

            try {
                while (!threadStopSignal.get() && sessionToken == myToken) {
                    val seekReq = seekSampleRequest.getAndSet(-1)
                    if (seekReq >= 0) {
                        cursor = seekReq.coerceIn(0, pcm.samples.size)
                        processor.reset()
                    }
                    if (threadPausedSignal.get()) {
                        pauseLock.withLock {
                            while (
                                threadPausedSignal.get() &&
                                !threadStopSignal.get() &&
                                sessionToken == myToken &&
                                seekSampleRequest.get() < 0
                            ) {
                                pauseCondition.await(500L, TimeUnit.MILLISECONDS)
                            }
                        }
                        continue
                    }
                    if (cursor >= pcm.samples.size) {
                        completedNaturally = true
                        break
                    }
                    val (writtenBytes, nextCursor) = processor.step(
                        samples = pcm.samples,
                        inPos = cursor,
                        speed = playbackSpeed,
                        outBytes = outBytes,
                    )
                    cursor = nextCursor
                    currentSampleIndex = cursor
                    if (writtenBytes > 0) {
                        line.write(outBytes, 0, writtenBytes)
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastUiUpdateMs >= 35L || cursor >= pcm.samples.size) {
                        lastUiUpdateMs = now
                        val posMs = (cursor.toLong() * 1000L) / pcm.sampleRate.coerceAtLeast(1)
                        val frac = if (pcm.samples.isNotEmpty()) (cursor.toFloat() / pcm.samples.size).coerceIn(0f, 1f) else 0f
                        postToMain {
                            if (sessionToken == myToken) {
                                currentPositionMs = posMs
                                progress = frac
                            }
                        }
                    }
                }
                if (completedNaturally && !threadStopSignal.get() && sessionToken == myToken) {
                    runCatching { line.drain() }
                }
            } catch (_: Throwable) {
            } finally {
                runCatching {
                    line.stop()
                    line.close()
                }
            }

            if (completedNaturally && !threadStopSignal.get() && sessionToken == myToken) {
                postToMain {
                    if (sessionToken != myToken) return@postToMain
                    val finishedRoom = activeRoomId
                    val finishedMsg = activeMessageId
                    val wasPreview = isPreviewMode
                    stop()
                    if (!wasPreview && finishedRoom != null && finishedMsg != null) {
                        onTrackCompleted?.invoke(finishedRoom, finishedMsg)
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "hikaria-voice-playback"
        }
        playThread = worker
        worker.start()
    }

    private fun startExternalFallback(
        messageId: String,
        roomId: Long?,
        senderName: String,
        file: File,
        fallbackDurationMs: Long,
        onError: (String) -> Unit,
    ) {
        val cmd = resolveExternalAudioCommand(file)
        if (cmd == null) {
            onError("未找到可用的音频播放后端（建议安装 ffmpeg/ffplay 或 mpv）")
            return
        }
        val proc = runCatching {
            ProcessBuilder(cmd)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }.getOrNull()
        if (proc == null) {
            onError("启动语音播放器失败")
            return
        }
        val myToken = ++sessionToken
        activeFallbackProcess = proc
        activeMessageId = messageId
        activeRoomId = roomId
        activeSenderName = senderName
        isPreviewMode = false
        durationMs = fallbackDurationMs
        currentPositionMs = 0L
        progress = 0f
        isPlaying = true
        isPaused = false

        Thread {
            runCatching { proc.waitFor() }
            postToMain {
                if (sessionToken == myToken) {
                    val finishedRoom = activeRoomId
                    val finishedMsg = activeMessageId
                    stop()
                    if (finishedRoom != null && finishedMsg != null) {
                        onTrackCompleted?.invoke(finishedRoom, finishedMsg)
                    }
                }
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    internal fun resolveExternalAudioCommand(
        file: File,
        osName: String = System.getProperty("os.name").orEmpty(),
        findExecutable: (String) -> String? = { DesktopAudioDecoder.findExecutable(it) },
    ): List<String>? {
        val lowerOs = osName.lowercase(Locale.US)
        val isMac = lowerOs.contains("mac") || lowerOs.contains("darwin")
        val candidates = buildList {
            add("ffplay" to listOf("-nodisp", "-autoexit", "-loglevel", "quiet", file.absolutePath))
            add("mpv" to listOf("--no-video", "--really-quiet", file.absolutePath))
            if (!isMac) {
                add("paplay" to listOf(file.absolutePath))
            } else {
                add("afplay" to listOf(file.absolutePath))
            }
        }
        for ((bin, args) in candidates) {
            val resolved = findExecutable(bin) ?: continue
            return listOf(resolved) + args
        }
        return null
    }

    private fun postToMain(block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) {
            block()
        } else {
            SwingUtilities.invokeLater(block)
        }
    }
}

class DesktopVoiceRecorder {
    var mode by mutableStateOf(VoiceRecordingMode.IDLE)
        private set
    val isRecording: Boolean
        get() = mode.isCapturing
    var elapsedMs by mutableLongStateOf(0L)
        private set
    var currentAmplitude by mutableFloatStateOf(0f)
        private set
    var liveAmplitudes by mutableStateOf<List<Float>>(emptyList())
        private set
    var previewPcm by mutableStateOf<DecodedPcm?>(null)
        private set
    var previewWaveform by mutableStateOf<List<Int>>(emptyList())
        private set
    var previewDurationMs by mutableLongStateOf(0L)
        private set

    private val pcmLock = Any()
    private var pcmBuffer = ByteArrayOutputStream()
    private var pcmBufferGeneration = 0L
    private val stopFlag = AtomicBoolean(false)
    private var captureThread: Thread? = null

    @Volatile
    private var activeTargetLine: TargetDataLine? = null

    @Volatile
    private var activeExternalProc: Process? = null

    @Volatile
    private var captureSession = 0L

    fun enterReady() {
        if (DesktopVoicePlaybackController.isPreviewMode) {
            DesktopVoicePlaybackController.stop()
        }
        stopCaptureLoop()
        resetStateTo(VoiceRecordingMode.READY)
    }

    fun discardToReady() {
        if (DesktopVoicePlaybackController.isPreviewMode) {
            DesktopVoicePlaybackController.stop()
        }
        stopCaptureLoop()
        resetStateTo(VoiceRecordingMode.READY)
    }

    fun start(
        initialMode: VoiceRecordingMode = VoiceRecordingMode.HOLD_RECORDING,
        returnToReadyOnFailure: Boolean = false,
    ): Result<Unit> = runCatching {
        if (DesktopVoicePlaybackController.isPreviewMode) {
            DesktopVoicePlaybackController.stop()
        }
        stopCaptureLoop()
        synchronized(pcmLock) {
            pcmBuffer.reset()
            pcmBufferGeneration++
        }
        previewPcm = null
        previewWaveform = emptyList()
        previewDurationMs = 0L
        elapsedMs = 0L
        currentAmplitude = 0f
        liveAmplitudes = emptyList()
        mode = initialMode
        startCaptureLoop().getOrThrow()
    }.onFailure {
        stopCaptureLoop()
        resetStateTo(if (returnToReadyOnFailure) VoiceRecordingMode.READY else VoiceRecordingMode.IDLE)
    }

    fun lock() {
        if (mode == VoiceRecordingMode.HOLD_RECORDING) {
            mode = VoiceRecordingMode.LOCKED
        }
    }

    fun pause() {
        if (mode != VoiceRecordingMode.LOCKED && mode != VoiceRecordingMode.HOLD_RECORDING) return
        stopCaptureLoop()
        val rawPcm = synchronized(pcmLock) { pcmBuffer.toByteArray() }
        val shorts = VoiceWaveformCodec.pcm16BytesToShorts(rawPcm)
        val durMs = (shorts.size.toLong() * 1000L) / VOICE_SAMPLE_RATE
        val wave = VoiceWaveformCodec.computeWaveformFromPcm16(shorts, barCount = 100)
        previewPcm = DecodedPcm(shorts, VOICE_SAMPLE_RATE, durMs)
        previewWaveform = wave
        previewDurationMs = durMs
        elapsedMs = durMs
        currentAmplitude = 0f
        mode = VoiceRecordingMode.PAUSED_PREVIEW
    }

    fun resume(): Result<Unit> {
        if (mode != VoiceRecordingMode.PAUSED_PREVIEW) return Result.success(Unit)
        DesktopVoicePlaybackController.stop()
        previewPcm = null
        mode = VoiceRecordingMode.LOCKED
        return startCaptureLoop().onFailure {
            mode = VoiceRecordingMode.PAUSED_PREVIEW
        }
    }

    fun finishForSend(): Result<RecordedVoicePayload> = runCatching {
        DesktopVoicePlaybackController.stop()
        stopCaptureLoop()
        val rawPcm = synchronized(pcmLock) { pcmBuffer.toByteArray() }
        val sampleCount = rawPcm.size / 2
        val durMs = (sampleCount.toLong() * 1000L) / VOICE_SAMPLE_RATE
        if (durMs < MIN_VOICE_RECORD_MS || sampleCount <= 0) {
            resetStateTo(VoiceRecordingMode.READY)
            error("录音时间太短")
        }
        resetStateTo(VoiceRecordingMode.IDLE)
        val wavBytes = VoiceWaveformCodec.encodePcm16MonoWav(rawPcm, VOICE_SAMPLE_RATE)
        val waveform = VoiceWaveformCodec.computeWaveformFromPcm16Bytes(rawPcm, barCount = 100)
        RecordedVoicePayload(
            wavBytes = wavBytes,
            mimeType = "audio/wav",
            durationMs = durMs,
            waveform = waveform,
        )
    }

    fun cancel() {
        if (DesktopVoicePlaybackController.isPreviewMode) {
            DesktopVoicePlaybackController.stop()
        }
        stopCaptureLoop()
        resetStateTo(VoiceRecordingMode.IDLE)
    }

    private fun resetStateTo(targetMode: VoiceRecordingMode) {
        synchronized(pcmLock) {
            pcmBuffer = ByteArrayOutputStream()
            pcmBufferGeneration++
        }
        previewPcm = null
        previewWaveform = emptyList()
        previewDurationMs = 0L
        elapsedMs = 0L
        currentAmplitude = 0f
        liveAmplitudes = emptyList()
        mode = targetMode
    }

    private fun startCaptureLoop(): Result<Unit> {
        val mySession = ++captureSession
        val myBufferGeneration = synchronized(pcmLock) { pcmBufferGeneration }
        stopFlag.set(false)

        val linePair = openBestTargetDataLine()
        if (linePair != null) {
            val (line, fmt) = linePair
            activeTargetLine = line
            val worker = Thread {
                val chunkFrames = (fmt.sampleRate.toInt() / 25).coerceAtLeast(320)
                val readBuf = ByteArray(chunkFrames * fmt.channels * 2)
                val resampler = VoiceWaveformCodec.StreamingPcm16MonoResampler(fmt.sampleRate.toInt())
                var lastUiPush = 0L
                try {
                    line.start()
                    while (!stopFlag.get() && captureSession == mySession) {
                        val read = line.read(readBuf, 0, readBuf.size)
                        if (read <= 0) continue
                        val mono = VoiceWaveformCodec.decodeRawCapturedChunkToMonoPcm16(
                            rawBytes = readBuf,
                            bytesRead = read,
                            channels = fmt.channels,
                        )
                        val mono24k = resampler.process(mono)
                        if (mono24k.isEmpty()) continue
                        val mono24kBytes = VoiceWaveformCodec.pcm16ShortsToBytes(mono24k)
                        val totalBytes = synchronized(pcmLock) {
                            if (pcmBufferGeneration != myBufferGeneration) -1 else {
                                pcmBuffer.write(mono24kBytes)
                                pcmBuffer.size()
                            }
                        }
                        if (totalBytes < 0) break
                        val totalDurationMs = (totalBytes.toLong() * 1000L) / (VOICE_SAMPLE_RATE * 2L)
                        val amp = VoiceWaveformCodec.computeRmsNormalized(mono24kBytes)
                        val now = System.currentTimeMillis()
                        if (now - lastUiPush >= 35L) {
                            lastUiPush = now
                            postToMain {
                                if (captureSession == mySession && mode.isCapturing) {
                                    elapsedMs = totalDurationMs
                                    currentAmplitude = amp
                                    liveAmplitudes = (liveAmplitudes + amp).takeLast(48)
                                }
                            }
                        }
                        if (totalDurationMs >= MAX_VOICE_RECORD_MS) {
                            postToMain {
                                if (captureSession == mySession &&
                                    (mode == VoiceRecordingMode.HOLD_RECORDING || mode == VoiceRecordingMode.LOCKED)
                                ) {
                                    pause()
                                }
                            }
                            break
                        }
                    }
                } catch (_: Throwable) {
                } finally {
                    val tail = resampler.finish()
                    if (tail.isNotEmpty()) {
                        synchronized(pcmLock) {
                            if (pcmBufferGeneration == myBufferGeneration) {
                                pcmBuffer.write(VoiceWaveformCodec.pcm16ShortsToBytes(tail))
                            }
                        }
                    }
                    runCatching {
                        line.stop()
                        line.close()
                    }
                }
            }.apply {
                isDaemon = true
                name = "hikaria-voice-record"
            }
            captureThread = worker
            worker.start()
            return Result.success(Unit)
        }

        val proc = startExternalCaptureProcess()
            ?: return Result.failure(IllegalStateException("无法打开麦克风（未找到可用音频输入设备或 parecord/ffmpeg）"))
        activeExternalProc = proc
        val worker = Thread {
            val readBuf = ByteArray(1920) // ~40ms at 24kHz mono s16le
            val alignedBuf = ByteArray(readBuf.size + 2)
            val aligner = PcmFrameAligner(2)
            var lastUiPush = 0L
            try {
                val input: InputStream = proc.inputStream
                while (!stopFlag.get() && captureSession == mySession) {
                    val read = input.read(readBuf)
                    if (read <= 0) break
                    val evenRead = aligner.alignInto(readBuf, read, alignedBuf)
                    if (evenRead <= 0) continue
                    val totalBytes = synchronized(pcmLock) {
                        if (pcmBufferGeneration != myBufferGeneration) -1 else {
                            pcmBuffer.write(alignedBuf, 0, evenRead)
                            pcmBuffer.size()
                        }
                    }
                    if (totalBytes < 0) break
                    val totalDurationMs = (totalBytes.toLong() * 1000L) / (VOICE_SAMPLE_RATE * 2L)
                    val amp = VoiceWaveformCodec.computeRmsNormalized(alignedBuf, evenRead)
                    val now = System.currentTimeMillis()
                    if (now - lastUiPush >= 35L) {
                        lastUiPush = now
                        postToMain {
                            if (captureSession == mySession && mode.isCapturing) {
                                elapsedMs = totalDurationMs
                                currentAmplitude = amp
                                liveAmplitudes = (liveAmplitudes + amp).takeLast(48)
                            }
                        }
                    }
                    if (totalDurationMs >= MAX_VOICE_RECORD_MS) {
                        postToMain {
                            if (captureSession == mySession &&
                                (mode == VoiceRecordingMode.HOLD_RECORDING || mode == VoiceRecordingMode.LOCKED)
                            ) {
                                pause()
                            }
                        }
                        break
                    }
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { proc.destroyForcibly() }
            }
        }.apply {
            isDaemon = true
            name = "hikaria-voice-record-ext"
        }
        captureThread = worker
        worker.start()
        return Result.success(Unit)
    }

    private fun stopCaptureLoop() {
        captureSession++
        stopFlag.set(true)
        runCatching {
            activeTargetLine?.stop()
            activeTargetLine?.close()
        }
        activeTargetLine = null
        runCatching { activeExternalProc?.destroyForcibly() }
        activeExternalProc = null
        captureThread?.let { t ->
            if (t !== Thread.currentThread()) {
                runCatching { t.join(250L) }
            }
        }
        captureThread = null
    }

    private fun openBestTargetDataLine(): Pair<TargetDataLine, AudioFormat>? {
        val candidates = listOf(
            AudioFormat(24000f, 16, 1, true, false),
            AudioFormat(16000f, 16, 1, true, false),
            AudioFormat(48000f, 16, 1, true, false),
            AudioFormat(44100f, 16, 1, true, false),
            AudioFormat(48000f, 16, 2, true, false),
            AudioFormat(44100f, 16, 2, true, false),
        )
        for (fmt in candidates) {
            val info = DataLine.Info(TargetDataLine::class.java, fmt)
            if (!AudioSystem.isLineSupported(info)) continue
            val line = runCatching {
                (AudioSystem.getLine(info) as TargetDataLine).apply {
                    open(fmt)
                }
            }.getOrNull()
            if (line != null) return line to fmt
        }
        return null
    }

    internal fun buildExternalCaptureCommand(
        osName: String = System.getProperty("os.name").orEmpty(),
        findExecutable: (String) -> String? = { DesktopAudioDecoder.findExecutable(it) },
    ): List<String>? {
        val lowerOs = osName.lowercase(Locale.US)
        val isMac = lowerOs.contains("mac") || lowerOs.contains("darwin")
        if (isMac) {
            val ffmpeg = findExecutable("ffmpeg") ?: return null
            return listOf(
                ffmpeg,
                "-loglevel",
                "error",
                "-f",
                "avfoundation",
                "-i",
                ":default",
                "-f",
                "s16le",
                "-ac",
                "1",
                "-ar",
                VOICE_SAMPLE_RATE.toString(),
                "-",
            )
        }
        findExecutable("parecord")?.let { bin ->
            return listOf(
                bin,
                "--raw",
                "--rate=$VOICE_SAMPLE_RATE",
                "--channels=1",
                "--format=s16le",
            )
        }
        findExecutable("ffmpeg")?.let { bin ->
            return listOf(
                bin,
                "-loglevel",
                "error",
                "-f",
                "pulse",
                "-i",
                "default",
                "-f",
                "s16le",
                "-ac",
                "1",
                "-ar",
                VOICE_SAMPLE_RATE.toString(),
                "-",
            )
        }
        return null
    }

    private fun startExternalCaptureProcess(): Process? {
        val cmd = buildExternalCaptureCommand() ?: return null
        return runCatching {
            ProcessBuilder(cmd)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }.getOrNull()
    }

    private fun postToMain(block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) {
            block()
        } else {
            SwingUtilities.invokeLater(block)
        }
    }
}
