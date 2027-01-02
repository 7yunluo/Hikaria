// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import im.yunluo7.hikaria.data.BridgeHealthClient
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.SharedHttpClients
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.MAX_VOICE_RECORD_MS
import im.yunluo7.hikaria.protocol.MIN_VOICE_RECORD_MS
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.protocol.RecordedVoicePayload
import im.yunluo7.hikaria.protocol.VOICE_SAMPLE_RATE
import im.yunluo7.hikaria.protocol.VoiceAnalysisResult
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.protocol.VoicePlaybackSpeed
import im.yunluo7.hikaria.protocol.VoiceRecordingMode
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PushbackInputStream
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException
import kotlin.math.min
import kotlin.math.roundToInt

object AndroidAudioDecoder {
    private const val MAX_ANALYZE_SAMPLES = 240_000
    private const val MAX_COMPRESSED_DECODE_MS = 5_000L
    private const val MAX_TRY_AGAIN_AFTER_EOS = 50
    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()
    private val decodePermits = java.util.concurrent.Semaphore(2)

    fun analyzeFile(cacheKey: String, url: String, file: File): VoiceAnalysisResult? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        val existing = VoiceMetadataCache.get(cacheKey, url)
        if (existing != null && existing.durationMs > 0L && existing.waveform.isNotEmpty()) {
            return existing
        }
        val dedupKey = cacheKey.ifBlank { file.absolutePath }
        if (!inFlightKeys.add(dedupKey)) return null
        var acquired = false
        return try {
            decodePermits.acquire()
            acquired = true
            val result = decodeWaveformAndDuration(file) ?: return null
            VoiceMetadataCache.put(cacheKey, url, result)
            result
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        } finally {
            if (acquired) decodePermits.release()
            inFlightKeys.remove(dedupKey)
        }
    }

    private fun decodeWaveformAndDuration(file: File): VoiceAnalysisResult? {
        val head = ByteArray(12)
        val readHead = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(0)
        if (readHead >= 12 && VoiceWaveformCodec.isWavHeader(head)) {
            return VoiceWaveformCodec.analyzeWavFile(file, barCount = 100) ?: decodeCompressedAudio(file)
        }
        return decodeCompressedAudio(file)
    }

    private fun decodeCompressedAudio(file: File): VoiceAnalysisResult? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIdx = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || trackFormat == null) return null
            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return null
            extractor.selectTrack(audioTrackIdx)

            var durationMs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                (trackFormat.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
            } else {
                0L
            }
            var sampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            } else {
                VOICE_SAMPLE_RATE
            }
            var channelCount = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else {
                1
            }

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(trackFormat, null, null, 0)
                start()
            }

            val estTotalFrames = if (durationMs > 0L) (durationMs * sampleRate) / 1000L else 0L
            val stride = if (estTotalFrames > MAX_ANALYZE_SAMPLES) {
                (estTotalFrames / MAX_ANALYZE_SAMPLES).toInt().coerceAtLeast(1)
            } else {
                1
            }
            val initialCap = min(MAX_ANALYZE_SAMPLES, estTotalFrames.toInt().coerceAtLeast(4096))
            var collected = ShortArray(initialCap)
            var collectedCount = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var totalDecodedFrames = 0L
            var frameIdx = 0L
            var consecutiveTryAgainAfterEos = 0
            val decodeDeadlineMs = System.currentTimeMillis() + MAX_COMPRESSED_DECODE_MS

            while (!outputDone) {
                if (System.currentTimeMillis() > decodeDeadlineMs) break
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (inputDone && ++consecutiveTryAgainAfterEos >= MAX_TRY_AGAIN_AFTER_EOS) {
                            break
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        consecutiveTryAgainAfterEos = 0
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                        }
                    }
                    outIdx >= 0 -> {
                        consecutiveTryAgainAfterEos = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val totalShorts = shortBuf.remaining()
                            val frames = totalShorts / channelCount
                            totalDecodedFrames += frames
                            for (f in 0 until frames) {
                                if (frameIdx % stride == 0L && collectedCount < MAX_ANALYZE_SAMPLES) {
                                    val monoVal = if (channelCount == 1) {
                                        shortBuf.get(f)
                                    } else {
                                        val l = shortBuf.get(f * channelCount).toInt()
                                        val r = shortBuf.get(f * channelCount + 1).toInt()
                                        ((l + r) / 2).toShort()
                                    }
                                    if (collectedCount >= collected.size) {
                                        val nextCap = min(MAX_ANALYZE_SAMPLES, collected.size * 2)
                                        collected = collected.copyOf(nextCap)
                                    }
                                    collected[collectedCount++] = monoVal
                                }
                                frameIdx++
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (durationMs <= 0L && totalDecodedFrames > 0L) {
                durationMs = (totalDecodedFrames * 1000L) / sampleRate.toLong()
            }
            if (collectedCount == 0) return null
            val shorts = if (collectedCount == collected.size) collected else collected.copyOf(collectedCount)
            val waveform = VoiceWaveformCodec.computeWaveformFromPcm16(shorts, barCount = 100)
            VoiceAnalysisResult(durationMs = durationMs, waveform = waveform)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}

@Stable
class VoicePlayerController(context: Context) {
    var activeMessageId by mutableStateOf<String?>(null)
        private set
    var activeRoomId by mutableStateOf<Long?>(null)
        private set
    var activeSenderName by mutableStateOf("")
        private set
    var playingMessageId by mutableStateOf<String?>(null)
        private set
    var preparingMessageId by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isPaused by mutableStateOf(false)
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
    var isEarpieceMode by mutableStateOf(false)
        private set

    var onTrackCompleted: ((roomId: Long, messageId: String) -> Unit)? = null

    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager? by lazy {
        appContext.getSystemService(AudioManager::class.java)
    }
    private val sensorManager: SensorManager? by lazy {
        appContext.getSystemService(SensorManager::class.java)
    }
    private val powerManager: PowerManager? by lazy {
        appContext.getSystemService(PowerManager::class.java)
    }
    private val proximitySensor: Sensor? by lazy {
        sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    }
    @Suppress("DEPRECATION")
    private val proximityWakeLock: PowerManager.WakeLock? by lazy {
        runCatching {
            powerManager?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "hikaria:voice_proximity")
        }.getOrNull()
    }

    private var audioFocusRequest: AudioFocusRequest? = null
    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> stop()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pause()
        }
    }

    private var player: MediaPlayer? = null
    private var prepareJob: Job? = null
    private var tickerJob: Job? = null
    private var activeScope: CoroutineScope? = null
    private var activeDataSource: String? = null
    private var activeOnError: ((String) -> Unit)? = null
    private var proximityRegistered = false
    private var needsSpeakerRebuildOnResume = false

    private val proximityListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val sensor = proximitySensor ?: return
            if (isPreviewMode || activeMessageId == null) return
            if (hasExternalAudioRoute()) return
            val distance = event.values.firstOrNull() ?: return
            val isNear = distance < 5.0f && distance < sensor.maximumRange
            if (isNear && !isEarpieceMode && (isPlaying || isPaused)) {
                switchToEarpiece(near = true)
            } else if (!isNear && isEarpieceMode) {
                switchToEarpiece(near = false)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun initSpeed(speed: Float) {
        playbackSpeed = VoicePlaybackSpeed.fromRate(speed).rate
    }

    fun setSpeed(speed: Float) {
        val next = VoicePlaybackSpeed.fromRate(speed).rate
        playbackSpeed = next
        val mp = player
        if (mp != null && isPlaying) {
            runCatching {
                mp.playbackParams = mp.playbackParams.setSpeed(next)
            }
        }
    }

    fun togglePlay(
        roomId: Long,
        message: Message,
        file: MessageFile,
        mediaCache: MediaCacheManager?,
        scope: CoroutineScope,
        onMarkedPlayed: ((String) -> Unit)? = null,
        onError: (String) -> Unit,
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
        startMessagePlayback(
            roomId = roomId,
            message = message,
            file = file,
            startFraction = 0f,
            mediaCache = mediaCache,
            scope = scope,
            onMarkedPlayed = onMarkedPlayed,
            onError = onError,
        )
    }

    fun seekTo(
        roomId: Long,
        message: Message,
        file: MessageFile,
        fraction: Float,
        mediaCache: MediaCacheManager?,
        scope: CoroutineScope,
        onMarkedPlayed: ((String) -> Unit)? = null,
        onError: (String) -> Unit,
    ) {
        val clamped = fraction.coerceIn(0f, 1f)
        val mp = player
        if (!isPreviewMode && activeMessageId == message.id && mp != null && durationMs > 0L) {
            val targetMs = (clamped * durationMs).roundToInt().coerceIn(0, durationMs.toInt())
            runCatching { mp.seekTo(targetMs) }
            currentPositionMs = targetMs.toLong()
            progress = clamped
            return
        }
        startMessagePlayback(
            roomId = roomId,
            message = message,
            file = file,
            startFraction = clamped,
            mediaCache = mediaCache,
            scope = scope,
            onMarkedPlayed = onMarkedPlayed,
            onError = onError,
        )
    }

    fun togglePreview(
        file: File,
        scope: CoroutineScope,
        onError: (String) -> Unit = {},
    ) {
        if (isPreviewMode && activeMessageId == "__preview__" && activeDataSource == file.absolutePath) {
            if (isPlaying) {
                pause()
            } else if (isPaused) {
                resume()
            }
            return
        }
        startPreviewPlayback(file, startFraction = 0f, scope = scope, onError = onError)
    }

    fun seekPreview(
        file: File,
        fraction: Float,
        scope: CoroutineScope,
        onError: (String) -> Unit = {},
    ) {
        val clamped = fraction.coerceIn(0f, 1f)
        val mp = player
        if (isPreviewMode && activeMessageId == "__preview__" && activeDataSource == file.absolutePath && mp != null && durationMs > 0L) {
            val targetMs = (clamped * durationMs).roundToInt().coerceIn(0, durationMs.toInt())
            runCatching { mp.seekTo(targetMs) }
            currentPositionMs = targetMs.toLong()
            progress = clamped
            return
        }
        startPreviewPlayback(file, startFraction = clamped, scope = scope, onError = onError)
    }

    private fun startPreviewPlayback(
        file: File,
        startFraction: Float,
        scope: CoroutineScope,
        onError: (String) -> Unit,
    ) {
        stop()
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            onError("录音预览文件不存在")
            return
        }
        activeScope = scope
        activeRoomId = null
        activeSenderName = "录音预览"
        isPreviewMode = true
        preparingMessageId = "__preview__"
        startMediaPlayer(
            messageId = "__preview__",
            roomId = null,
            senderName = "录音预览",
            dataSource = file.absolutePath,
            startPositionMs = null,
            startFraction = startFraction,
            previewMode = true,
            useEarpiece = false,
            scope = scope,
            onError = onError,
        )
    }

    private fun startMessagePlayback(
        roomId: Long,
        message: Message,
        file: MessageFile,
        startFraction: Float,
        mediaCache: MediaCacheManager?,
        scope: CoroutineScope,
        onMarkedPlayed: ((String) -> Unit)?,
        onError: (String) -> Unit,
    ) {
        stop()
        val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
            rawUrl = file.url,
            serverBaseUrl = "",
            mimeType = file.type,
        ).ifBlank { file.url.trim() }
        if (resolvedUrl.equals("decoding", ignoreCase = true)) {
            onError("语音正在解码中，请稍候重试")
            return
        }

        val senderName = if (message.isSelf) "我" else message.username.ifBlank { message.senderId.toString() }
        activeScope = scope
        activeRoomId = roomId
        activeSenderName = senderName
        isPreviewMode = false
        preparingMessageId = message.id

        if (mediaCache != null) {
            val cacheKey = MediaCacheKey.forMessageFile(roomId, message.id, file)
            prepareJob = scope.launch {
                val cached = withContext(Dispatchers.IO) {
                    if (resolvedUrl.startsWith("file://", ignoreCase = true)) {
                        val local = File(resolvedUrl.removePrefix("file://"))
                        if (local.exists() && local.isFile && local.length() > 0L) local else null
                    } else {
                        mediaCache.getCachedFile(cacheKey, touchAccess = true)
                    }
                }
                val targetSource: String
                if (cached != null) {
                    targetSource = cached.absolutePath
                } else {
                    val downloaded = mediaCache.downloadAndCache(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = message.id,
                        category = MediaCacheCategory.VOICE,
                        url = resolvedUrl,
                        suggestedName = file.name,
                        mimeType = file.type,
                    )
                    if (preparingMessageId != message.id) return@launch
                    val cachedAfterDownload = downloaded.getOrNull()
                    if (cachedAfterDownload != null) {
                        targetSource = cachedAfterDownload.absolutePath
                    } else if (isDirectPlayableSource(resolvedUrl)) {
                        targetSource = resolvedUrl
                    } else {
                        stop()
                        onError(downloaded.exceptionOrNull()?.message ?: "语音下载失败")
                        return@launch
                    }
                }
                if (preparingMessageId != message.id) return@launch
                if (targetSource.isBlank()) {
                    stop()
                    onError("语音地址为空")
                    return@launch
                }
                val targetFile = File(targetSource)
                withContext(Dispatchers.IO) {
                    if (targetFile.exists() && targetFile.isFile) {
                        AndroidAudioDecoder.analyzeFile(cacheKey, resolvedUrl, targetFile)
                    }
                }
                if (preparingMessageId != message.id) return@launch
                onMarkedPlayed?.invoke(message.id)
                startMediaPlayer(
                    messageId = message.id,
                    roomId = roomId,
                    senderName = senderName,
                    dataSource = targetSource,
                    startPositionMs = null,
                    startFraction = startFraction,
                    previewMode = false,
                    useEarpiece = false,
                    scope = scope,
                    onError = onError,
                )
            }
        } else {
            if (resolvedUrl.isBlank() || !isDirectPlayableSource(resolvedUrl)) {
                stop()
                onError("语音地址无效")
                return
            }
            onMarkedPlayed?.invoke(message.id)
            startMediaPlayer(
                messageId = message.id,
                roomId = roomId,
                senderName = senderName,
                dataSource = resolvedUrl,
                startPositionMs = null,
                startFraction = startFraction,
                previewMode = false,
                useEarpiece = false,
                scope = scope,
                onError = onError,
            )
        }
    }

    private fun isDirectPlayableSource(source: String): Boolean {
        if (source.isBlank()) return false
        if (
            source.startsWith("http://", ignoreCase = true) ||
            source.startsWith("https://", ignoreCase = true) ||
            source.startsWith("content://", ignoreCase = true)
        ) {
            return true
        }
        val localPath = if (source.startsWith("file://", ignoreCase = true)) {
            source.removePrefix("file://")
        } else {
            source
        }
        val f = File(localPath)
        return f.isAbsolute && f.exists() && f.isFile
    }

    private fun startMediaPlayer(
        messageId: String,
        roomId: Long?,
        senderName: String,
        dataSource: String,
        startPositionMs: Int?,
        startFraction: Float,
        previewMode: Boolean,
        useEarpiece: Boolean,
        scope: CoroutineScope,
        onError: (String) -> Unit,
    ) {
        val normalizedSource = if (dataSource.startsWith("file://", ignoreCase = true)) {
            dataSource.removePrefix("file://")
        } else {
            dataSource
        }
        activeDataSource = normalizedSource
        activeOnError = onError

        val mediaPlayer = MediaPlayer()
        player = mediaPlayer
        runCatching {
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(if (useEarpiece) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            requestFocus(audioAttrs)

            mediaPlayer.setAudioAttributes(audioAttrs)
            if (normalizedSource.startsWith("content://", ignoreCase = true)) {
                mediaPlayer.setDataSource(appContext, Uri.parse(normalizedSource))
            } else {
                mediaPlayer.setDataSource(normalizedSource)
            }
            mediaPlayer.setOnPreparedListener { ready ->
                if (player !== ready) return@setOnPreparedListener
                preparingMessageId = null
                activeMessageId = messageId
                activeRoomId = roomId
                activeSenderName = senderName
                isPreviewMode = previewMode
                val dur = ready.duration.toLong().coerceAtLeast(1L)
                durationMs = dur
                val seekTarget = when {
                    startPositionMs != null -> startPositionMs.coerceIn(0, dur.toInt())
                    startFraction > 0.001f -> (startFraction.coerceIn(0f, 1f) * dur).roundToInt().coerceIn(0, dur.toInt())
                    else -> 0
                }
                if (seekTarget > 0) {
                    runCatching { ready.seekTo(seekTarget) }
                }
                currentPositionMs = seekTarget.toLong()
                progress = if (dur > 0L) (seekTarget.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                if (!previewMode && playbackSpeed != 1.0f) {
                    runCatching {
                        ready.playbackParams = ready.playbackParams.setSpeed(playbackSpeed)
                    }
                }
                ready.start()
                playingMessageId = messageId
                isPlaying = true
                isPaused = false
                startTicker(scope)
                if (!previewMode) {
                    registerProximityIfNeeded()
                }
            }
            mediaPlayer.setOnCompletionListener { mp ->
                if (player === mp) {
                    val finishedRoom = activeRoomId
                    val finishedMsg = activeMessageId
                    val wasPreview = isPreviewMode
                    stop()
                    if (!wasPreview && finishedRoom != null && finishedMsg != null) {
                        onTrackCompleted?.invoke(finishedRoom, finishedMsg)
                    }
                }
            }
            mediaPlayer.setOnErrorListener { mp, what, extra ->
                if (player === mp) {
                    stop()
                    onError("语音播放失败 ($what/$extra)")
                }
                true
            }
            mediaPlayer.prepareAsync()
        }.onFailure { err ->
            stop()
            onError(err.message ?: "无法加载语音")
        }
    }

    fun pause() {
        val mp = player ?: return
        if (!isPlaying) return
        runCatching {
            if (mp.isPlaying) mp.pause()
            currentPositionMs = mp.currentPosition.toLong().coerceAtLeast(0L)
            if (durationMs > 0L) {
                progress = (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            }
        }
        tickerJob?.cancel()
        tickerJob = null
        playingMessageId = null
        isPlaying = false
        isPaused = true
    }

    fun resume() {
        val mp = player ?: return
        if (!isPaused || activeMessageId == null) return
        if (needsSpeakerRebuildOnResume && !isEarpieceMode) {
            needsSpeakerRebuildOnResume = false
            val msgId = activeMessageId ?: return
            val source = activeDataSource ?: return
            val scope = activeScope ?: return
            val onErr = activeOnError ?: {}
            val roomId = activeRoomId
            val sender = activeSenderName
            val resumePosMs = currentPositionMs.coerceAtLeast(0L).toInt()
            player = null
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
            startMediaPlayer(
                messageId = msgId,
                roomId = roomId,
                senderName = sender,
                dataSource = source,
                startPositionMs = resumePosMs,
                startFraction = 0f,
                previewMode = isPreviewMode,
                useEarpiece = false,
                scope = scope,
                onError = onErr,
            )
            return
        }
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(if (isEarpieceMode) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        requestFocus(audioAttrs)
        if (!isPreviewMode) {
            runCatching {
                mp.playbackParams = mp.playbackParams.setSpeed(playbackSpeed)
            }
        }
        runCatching { mp.start() }
        playingMessageId = activeMessageId
        isPlaying = true
        isPaused = false
        activeScope?.let { startTicker(it) }
    }

    fun stop() {
        prepareJob?.cancel()
        prepareJob = null
        tickerJob?.cancel()
        tickerJob = null
        preparingMessageId = null
        playingMessageId = null
        activeMessageId = null
        activeRoomId = null
        activeSenderName = ""
        isPlaying = false
        isPaused = false
        isPreviewMode = false
        currentPositionMs = 0L
        durationMs = 0L
        progress = 0f
        activeDataSource = null
        activeOnError = null
        needsSpeakerRebuildOnResume = false
        teardownProximityAndAudioRouting()
        abandonFocus()
        val current = player
        player = null
        if (current != null) {
            runCatching {
                if (current.isPlaying) current.stop()
            }
            runCatching { current.release() }
        }
    }

    fun release() {
        stop()
    }

    private fun startTicker(scope: CoroutineScope) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && isPlaying) {
                val mp = player
                if (mp != null) {
                    val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(currentPositionMs)
                    val dur = durationMs.coerceAtLeast(1L)
                    val clampedPos = pos.coerceIn(0L, dur)
                    val nextProgress = (clampedPos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    if (currentPositionMs != clampedPos) currentPositionMs = clampedPos
                    if (kotlin.math.abs(progress - nextProgress) >= 0.0005f) progress = nextProgress
                }
                delay(40L)
            }
        }
    }

    private fun requestFocus(audioAttrs: AudioAttributes) {
        abandonFocus()
        val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(audioAttrs)
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()
        audioFocusRequest = focusReq
        audioManager?.requestAudioFocus(focusReq)
    }

    private fun abandonFocus() {
        audioFocusRequest?.let { req ->
            audioFocusRequest = null
            runCatching { audioManager?.abandonAudioFocusRequest(req) }
        }
    }

    private fun hasExternalAudioRoute(): Boolean {
        val outputs = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: return false
        return outputs.any { dev ->
            when (dev.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET -> true
                else -> false
            }
        }
    }

    private fun registerProximityIfNeeded() {
        if (proximityRegistered || proximitySensor == null || hasExternalAudioRoute()) return
        val ok = runCatching {
            sensorManager?.registerListener(proximityListener, proximitySensor, SensorManager.SENSOR_DELAY_NORMAL)
        }.getOrNull() == true
        proximityRegistered = ok
    }

    private fun switchToEarpiece(near: Boolean) {
        val msgId = activeMessageId ?: return
        val source = activeDataSource ?: return
        val scope = activeScope ?: return
        val onErr = activeOnError ?: {}
        val roomId = activeRoomId
        val sender = activeSenderName

        if (near) {
            needsSpeakerRebuildOnResume = false
            isEarpieceMode = true
            tickerJob?.cancel()
            tickerJob = null
            isPlaying = false
            playingMessageId = null
            runCatching {
                if (proximityWakeLock?.isHeld == false) {
                    proximityWakeLock?.acquire(10 * 60_000L)
                }
            }
            val am = audioManager
            if (am != null) {
                runCatching {
                    am.mode = AudioManager.MODE_IN_COMMUNICATION
                    val earpiece = am.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                    }
                    if (earpiece != null) {
                        am.setCommunicationDevice(earpiece)
                    }
                }
            }
            val rewindMs = (currentPositionMs - 800L).coerceAtLeast(0L).toInt()
            val oldPlayer = player
            player = null
            if (oldPlayer != null) {
                runCatching {
                    if (oldPlayer.isPlaying) oldPlayer.stop()
                    oldPlayer.release()
                }
            }
            startMediaPlayer(
                messageId = msgId,
                roomId = roomId,
                senderName = sender,
                dataSource = source,
                startPositionMs = rewindMs,
                startFraction = 0f,
                previewMode = false,
                useEarpiece = true,
                scope = scope,
                onError = onErr,
            )
        } else {
            isEarpieceMode = false
            needsSpeakerRebuildOnResume = true
            runCatching {
                if (proximityWakeLock?.isHeld == true) {
                    proximityWakeLock?.release()
                }
            }
            runCatching {
                audioManager?.clearCommunicationDevice()
                audioManager?.mode = AudioManager.MODE_NORMAL
            }
            pause()
        }
    }

    private fun teardownProximityAndAudioRouting() {
        if (proximityRegistered) {
            runCatching { sensorManager?.unregisterListener(proximityListener) }
            proximityRegistered = false
        }
        if (isEarpieceMode) {
            isEarpieceMode = false
            runCatching {
                audioManager?.clearCommunicationDevice()
                audioManager?.mode = AudioManager.MODE_NORMAL
            }
        }
        runCatching {
            if (proximityWakeLock?.isHeld == true) {
                proximityWakeLock?.release()
            }
        }
    }
}

@Stable
class VoiceRecorderController(context: Context) {
    private val appContext: Context = context.applicationContext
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
    var previewFile by mutableStateOf<File?>(null)
        private set
    var previewWaveform by mutableStateOf<List<Int>>(emptyList())
        private set
    var previewDurationMs by mutableLongStateOf(0L)
        private set

    private val mainHandler = Handler(Looper.getMainLooper())
    private val pcmLock = Any()
    private var pcmBuffer = ByteArrayOutputStream()
    private var pcmBufferGeneration = 0L
    private val stopFlag = AtomicBoolean(false)
    private val captureLock = Any()
    private var captureThread: Thread? = null
    private var activeRecord: AudioRecord? = null
    @Volatile
    private var captureSession = 0L

    fun enterReady() {
        stopCaptureLoop()
        resetStateTo(VoiceRecordingMode.READY)
    }

    fun discardToReady() {
        stopCaptureLoop()
        resetStateTo(VoiceRecordingMode.READY)
    }

    fun start(
        initialMode: VoiceRecordingMode = VoiceRecordingMode.HOLD_RECORDING,
        returnToReadyOnFailure: Boolean = false,
    ): Result<Unit> = runCatching {
        stopCaptureLoop()
        synchronized(pcmLock) {
            pcmBuffer = ByteArrayOutputStream()
            pcmBufferGeneration++
        }
        deletePreviewFile()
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
        val sampleCount = rawPcm.size / 2
        val durMs = (sampleCount.toLong() * 1000L) / VOICE_SAMPLE_RATE
        val wave = VoiceWaveformCodec.computeWaveformFromPcm16Bytes(rawPcm, barCount = 100)
        val wavBytes = VoiceWaveformCodec.encodePcm16MonoWav(rawPcm, VOICE_SAMPLE_RATE)
        deletePreviewFile()
        val tempFile = File(appContext.cacheDir, "voice_preview_${System.currentTimeMillis()}.wav").apply {
            writeBytes(wavBytes)
        }
        previewFile = tempFile
        previewWaveform = wave
        previewDurationMs = durMs
        elapsedMs = durMs
        currentAmplitude = 0f
        mode = VoiceRecordingMode.PAUSED_PREVIEW
    }

    fun resume(): Result<Unit> {
        if (mode != VoiceRecordingMode.PAUSED_PREVIEW) return Result.success(Unit)
        deletePreviewFile()
        mode = VoiceRecordingMode.LOCKED
        return startCaptureLoop().onFailure {
            mode = VoiceRecordingMode.PAUSED_PREVIEW
        }
    }

    suspend fun finishForSendSuspend(): Result<RecordedVoicePayload> = withContext(Dispatchers.IO) {
        finishForSend()
    }

    fun finishForSend(): Result<RecordedVoicePayload> = runCatching {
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
        stopCaptureLoop()
        resetStateTo(VoiceRecordingMode.IDLE)
    }

    private fun resetStateTo(targetMode: VoiceRecordingMode) {
        synchronized(pcmLock) {
            pcmBuffer = ByteArrayOutputStream()
            pcmBufferGeneration++
        }
        deletePreviewFile()
        previewWaveform = emptyList()
        previewDurationMs = 0L
        elapsedMs = 0L
        currentAmplitude = 0f
        liveAmplitudes = emptyList()
        mode = targetMode
    }

    private fun deletePreviewFile() {
        val old = previewFile
        previewFile = null
        runCatching { old?.delete() }
    }

    @SuppressLint("MissingPermission")
    private fun startCaptureLoop(): Result<Unit> {
        val mySession = ++captureSession
        val myBufferGeneration = synchronized(pcmLock) { pcmBufferGeneration }
        stopFlag.set(false)

        val candidates = listOf(VOICE_SAMPLE_RATE, 16_000, 44_100, 48_000)
        var chosenRate = 0
        var chosenBufSize = 0
        var chosenRecord: AudioRecord? = null

        for (rate in candidates) {
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) continue
            val bufSize = maxOf(minBuf * 2, (rate / 5) * 2)
            val rec = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize,
                )
            }.getOrNull()
            if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                chosenRate = rate
                chosenBufSize = bufSize
                chosenRecord = rec
                break
            } else {
                runCatching { rec?.release() }
            }
        }

        val record = chosenRecord
            ?: return Result.failure(IllegalStateException("无法初始化麦克风录音"))
        activeRecord = record

        val worker = Thread {
            val readBuf = ByteArray(min(chosenBufSize, (chosenRate / 25) * 2).coerceAtLeast(640))
            val resampler = VoiceWaveformCodec.StreamingPcm16MonoResampler(chosenRate)
            var lastUiPush = 0L
            try {
                record.startRecording()
                while (!stopFlag.get() && captureSession == mySession) {
                    val read = record.read(readBuf, 0, readBuf.size)
                    if (read <= 0) continue
                    val mono = VoiceWaveformCodec.decodeRawCapturedChunkToMonoPcm16(
                        rawBytes = readBuf,
                        bytesRead = read,
                        channels = 1,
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
                        mainHandler.post {
                            if (captureSession == mySession && mode.isCapturing) {
                                elapsedMs = totalDurationMs
                                currentAmplitude = amp
                                val prev = liveAmplitudes
                                val drop = if (prev.size >= 48) prev.size - 47 else 0
                                val next = ArrayList<Float>(prev.size - drop + 1)
                                for (i in drop until prev.size) next.add(prev[i])
                                next.add(amp)
                                liveAmplitudes = next
                            }
                        }
                    }
                    if (totalDurationMs >= MAX_VOICE_RECORD_MS) {
                        mainHandler.post {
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
                runCatching { record.stop() }
                runCatching { record.release() }
            }
        }.apply {
            isDaemon = true
            name = "hikaria-android-voice-record"
        }
        captureThread = worker
        worker.start()
        return Result.success(Unit)
    }

    private fun stopCaptureLoop() {
        val threadToJoin: Thread?
        val recordToStop: AudioRecord?
        synchronized(captureLock) {
            captureSession++
            stopFlag.set(true)
            recordToStop = activeRecord
            activeRecord = null
            threadToJoin = captureThread
            captureThread = null
        }
        runCatching { recordToStop?.stop() }
        if (threadToJoin != null && threadToJoin !== Thread.currentThread()) {
            runCatching { threadToJoin.join(500L) }
        }
        if (threadToJoin == null || !threadToJoin.isAlive) {
            runCatching { recordToStop?.release() }
        }
    }
}

suspend fun saveImageUrlToGallery(
    context: Context,
    url: String,
    suggestedName: String? = null,
    cachedFile: File? = null,
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.applicationContext.contentResolver
        val baseName = suggestedName
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: "hikaria_${System.currentTimeMillis()}"

        fun resolveImageMimeAndExt(contentType: String): Pair<String, String> = when (contentType) {
            "image/png" -> "image/png" to "png"
            "image/webp" -> "image/webp" to "webp"
            "image/gif" -> "image/gif" to "gif"
            else -> "image/jpeg" to "jpg"
        }

        fun writeStreamToGallery(contentType: String, writer: (java.io.OutputStream) -> Unit): String {
            val (mimeType, ext) = resolveImageMimeAndExt(contentType)
            val fileName = "$baseName.$ext"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Hikaria")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("无法创建相册图片记录")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    writer(out)
                } ?: error("无法写入相册图片")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (error: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw error
            }
            return "已保存到相册 Pictures/Hikaria/$fileName"
        }

        val localFile = cachedFile?.takeIf { it.exists() && it.length() > 0L }
        if (localFile != null) {
            val head = ByteArray(16)
            val headLen = localFile.inputStream().use { it.read(head) }.coerceAtLeast(0)
            val contentType = detectImageMime(
                if (headLen == head.size) head else head.copyOf(headLen),
                localFile.extension,
            )
            return@runCatching writeStreamToGallery(contentType) { out ->
                localFile.inputStream().use { input -> input.copyTo(out, 16 * 1024) }
            }
        }

        require(url.isNotBlank()) { "图片地址为空" }
        fun executeRequest(targetUrl: String): Response {
            val client = if (BridgeHealthClient.isLocalAddress(targetUrl)) {
                SharedHttpClients.localMediaClient
            } else {
                SharedHttpClients.mediaClient
            }
            val requestBuilder = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", MediaCacheManager.BROWSER_USER_AGENT)
                .header("Accept", "image/webp,image/apng,image/png,image/jpeg,image/*,*/*;q=0.8")
                .get()
            QqImageUrlPolicy.resolveImageReferer(targetUrl)?.let { referer ->
                requestBuilder.header("Referer", referer)
            }
            return client.newCall(requestBuilder.build()).execute()
        }
        val response = try {
            executeRequest(url)
        } catch (sslErr: SSLException) {
            val fallbackUrl = QqImageUrlPolicy.toHttpFallbackOnSslError(url) ?: throw sslErr
            executeRequest(fallbackUrl)
        }
        response.use { resp ->
            if (!resp.isSuccessful) error("下载图片失败 (HTTP ${resp.code})")
            val body = resp.body ?: error("图片内容为空")
            val headerMime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            PushbackInputStream(body.byteStream(), 16).use { pushback ->
                val head = ByteArray(16)
                var headLen = 0
                while (headLen < head.size) {
                    val n = pushback.read(head, headLen, head.size - headLen)
                    if (n <= 0) break
                    headLen += n
                }
                if (headLen <= 0) error("图片内容为空")
                pushback.unread(head, 0, headLen)
                val sniffedMime = detectImageMime(
                    if (headLen == head.size) head else head.copyOf(headLen),
                    "",
                )
                val resolvedContentType = when (headerMime) {
                    "image/png", "image/webp", "image/gif", "image/jpeg" -> headerMime
                    else -> sniffedMime
                }
                writeStreamToGallery(resolvedContentType) { out ->
                    pushback.copyTo(out, 16 * 1024)
                }
            }
        }
    }
}

suspend fun saveFileToDownloads(
    context: Context,
    file: File,
    suggestedName: String? = null,
    mimeType: String? = null,
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        require(file.exists() && file.isFile && file.length() > 0L) { "文件缓存不存在" }
        val extension = file.extension
            .filter { it.isLetterOrDigit() }
            .lowercase(Locale.US)
            .takeIf { it.isNotBlank() }
        val displayName = suggestedName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            ?.takeIf { it.isNotBlank() && it != "." && it != ".." }
            ?: "hikaria_${System.currentTimeMillis()}${extension?.let { ".${it}" }.orEmpty()}"
        val effectiveMimeType = mimeType
            ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: extension?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
            ?: "application/octet-stream"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, effectiveMimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.applicationContext.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("无法创建下载文件记录")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: error("无法写入下载文件")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
        "已保存到下载文件夹/$displayName"
    }
}

suspend fun saveVideoFileToGallery(
    context: Context,
    file: File,
    suggestedName: String? = null,
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        require(file.exists() && file.length() > 0L) { "视频缓存文件不存在" }
        val ext = suggestedName
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.filter { it.isLetterOrDigit() }
            ?.lowercase(Locale.US)
            ?.ifBlank { file.extension.lowercase(Locale.US) }
            ?.ifBlank { "mp4" }
            ?: file.extension.lowercase(Locale.US).ifBlank { "mp4" }
        val mimeType = when (ext) {
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            else -> "video/mp4"
        }
        val baseName = suggestedName
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: "hikaria_${System.currentTimeMillis()}"
        val fileName = "$baseName.$ext"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, mimeType)
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Hikaria")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("无法创建相册视频记录")
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { input -> input.copyTo(out) }
        } ?: error("无法写入相册视频")
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        "已保存到相册 Movies/Hikaria/$fileName"
    }
}

private fun detectImageMime(bytes: ByteArray, fallbackExt: String): String {
    if (bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte()
    ) {
        return "image/png"
    }
    if (bytes.size >= 6 &&
        bytes[0] == 'G'.code.toByte() &&
        bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte()
    ) {
        return "image/gif"
    }
    if (bytes.size >= 12 &&
        bytes[0] == 'R'.code.toByte() &&
        bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() &&
        bytes[3] == 'F'.code.toByte() &&
        bytes[8] == 'W'.code.toByte() &&
        bytes[9] == 'E'.code.toByte() &&
        bytes[10] == 'B'.code.toByte() &&
        bytes[11] == 'P'.code.toByte()
    ) {
        return "image/webp"
    }
    return when (fallbackExt.lowercase(Locale.US)) {
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        else -> "image/jpeg"
    }
}
