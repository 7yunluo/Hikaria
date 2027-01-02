// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.ui.media.ByteBudgetLruCache
import im.yunluo7.hikaria.ui.media.mediaFileIoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext
import org.jetbrains.skia.Bitmap as SkiaBitmap
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.SamplingMode
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.LockSupport
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class DesktopVideoInfo(
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val fps: Double,
    val hasAudio: Boolean,
    val fileSizeBytes: Long,
) {
    val aspectRatio: Float?
        get() = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else null
}

data class DesktopVideoPosterResult(
    val posterFile: File,
    val bitmap: ImageBitmap,
    val width: Int,
    val height: Int,
    val durationMs: Long,
)

object DesktopVideoEngine {

    internal const val MAX_PLAYBACK_EDGE_PX = 1280
    internal const val FALLBACK_PLAYBACK_EDGE_PX = 720
    internal const val MAX_PLAYBACK_DISPLAY_FPS = 60.0
    internal const val FALLBACK_PLAYBACK_DISPLAY_FPS = 30.0
    private const val MAX_SANE_SOURCE_FPS = 240.0
    private const val NEGATIVE_RETRY_MS = 30_000L
    private val executableCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var customFfmpegPath: String? = null

    fun setCustomFfmpegPath(path: String?) {
        val normalized = path?.trim().orEmpty().ifBlank { null }
        if (customFfmpegPath != normalized) {
            customFfmpegPath = normalized
            executableCache.clear()
        }
    }

    fun getCustomFfmpegPath(): String = customFfmpegPath.orEmpty()

    fun isBundledExecutable(
        resolvedPath: String?,
        appResourcesDir: String? = System.getProperty("compose.application.resources.dir"),
    ): Boolean {
        val candidate = resolvedPath?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val resDir = appResourcesDir?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return runCatching {
            val resPath = File(resDir).canonicalFile.toPath()
            val candidatePath = File(candidate).canonicalFile.toPath()
            candidatePath.startsWith(resPath)
        }.getOrDefault(false)
    }

    private fun defaultSystemDirs(osName: String): List<String> {
        val lowerOs = osName.lowercase(Locale.US)
        val isWindows = lowerOs.contains("win")
        val isMac = lowerOs.contains("mac") || lowerOs.contains("darwin")
        if (isWindows) return emptyList()
        return if (isMac) {
            listOf("/opt/homebrew/bin", "/usr/local/bin", "/opt/local/bin", "/usr/bin", "/usr/sbin")
        } else {
            listOf("/usr/bin", "/usr/local/bin", "/usr/sbin", "/opt/homebrew/bin")
        }
    }

    internal fun findExecutableInPaths(
        bin: String,
        osName: String = System.getProperty("os.name").orEmpty(),
        customPath: String? = customFfmpegPath,
        appResourcesDir: String? = System.getProperty("compose.application.resources.dir"),
        systemDirs: List<String> = defaultSystemDirs(osName),
        extraDirs: List<String> = emptyList(),
        pathLookup: (String) -> String? = { name -> defaultWhichLookup(name, osName) },
    ): String? {
        val lowerOs = osName.lowercase(Locale.US)
        val isWindows = lowerOs.contains("win")
        val namesToTry = if (isWindows && !bin.endsWith(".exe", ignoreCase = true)) {
            listOf("$bin.exe", bin)
        } else {
            listOf(bin)
        }

        val custom = customPath?.trim()?.takeIf { it.isNotEmpty() }
        if (custom != null) {
            val customFile = File(custom)
            if (customFile.isFile && customFile.canExecute()) {
                val baseName = customFile.nameWithoutExtension.lowercase(Locale.US)
                val targetBase = bin.lowercase(Locale.US)
                if (baseName == targetBase) {
                    return customFile.absolutePath
                }
                if (bin == "ffprobe" && baseName == "ffmpeg") {
                    val siblingProbe = File(customFile.parentFile, namesToTry.first())
                    if (siblingProbe.isFile && siblingProbe.canExecute()) {
                        return siblingProbe.absolutePath
                    }
                }
            } else if (customFile.isDirectory) {
                for (name in namesToTry) {
                    val candidate = File(customFile, name)
                    if (candidate.isFile && candidate.canExecute()) {
                        return candidate.absolutePath
                    }
                }
            }
        }

        val dirs = buildList {
            appResourcesDir?.trim()?.takeIf { it.isNotEmpty() }?.let { resDir ->
                add(File(resDir, "bin").absolutePath)
                add(resDir)
            }
            addAll(systemDirs)
            addAll(extraDirs)
        }

        for (dir in dirs) {
            for (name in namesToTry) {
                val candidate = File(dir, name)
                if (candidate.exists() && candidate.isFile && candidate.canExecute()) {
                    return candidate.absolutePath
                }
            }
        }

        for (name in namesToTry) {
            val found = pathLookup(name)
            if (!found.isNullOrBlank()) {
                return found
            }
        }
        return null
    }

    private fun defaultWhichLookup(name: String, osName: String): String? {
        val lowerOs = osName.lowercase(Locale.US)
        val isWindows = lowerOs.contains("win")
        val isMac = lowerOs.contains("mac") || lowerOs.contains("darwin")
        val locatorCmd = if (isWindows) "where" else "which"
        val direct = runCatching {
            val p = ProcessBuilder(locatorCmd, name).start()
            val text = p.inputStream.bufferedReader().readText()
                .lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotBlank() }
            if (p.waitFor(3, TimeUnit.SECONDS) && p.exitValue() == 0 && text != null) text else null
        }.getOrNull()
        if (!direct.isNullOrBlank()) return direct

        if (isMac) {
            val launchctlPath = runCatching {
                val p = ProcessBuilder("launchctl", "getenv", "PATH").start()
                val text = p.inputStream.bufferedReader().readText().trim()
                if (p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0) text else ""
            }.getOrDefault("")
            for (dir in launchctlPath.split(File.pathSeparatorChar)) {
                val clean = dir.trim()
                if (clean.isEmpty()) continue
                val candidate = File(clean, name)
                if (candidate.isFile && candidate.canExecute()) {
                    return candidate.absolutePath
                }
            }
        }
        return null
    }

    fun findExecutable(bin: String): String? {
        executableCache[bin]?.let { cached ->
            if (cached.isNotBlank()) return cached
            return null
        }

        val resolved = findExecutableInPaths(bin = bin)
        executableCache[bin] = resolved.orEmpty()
        return resolved
    }

    fun isFfmpegAvailable(): Boolean = findExecutable("ffmpeg") != null

    fun isFfprobeAvailable(): Boolean = findExecutable("ffprobe") != null

    suspend fun probeVideo(source: String): DesktopVideoInfo? = withContext(Dispatchers.IO) {
        if (source.isBlank()) return@withContext null
        val ffprobe = findExecutable("ffprobe")
        if (ffprobe != null) {
            probeVideoWithFfprobe(ffprobe, source)?.let { return@withContext it }
        }
        val ffmpeg = findExecutable("ffmpeg") ?: return@withContext null
        probeVideoWithFfmpeg(ffmpeg, source)
    }

    private suspend fun probeVideoWithFfprobe(ffprobe: String, source: String): DesktopVideoInfo? {
        var process: Process? = null
        return try {
            val proc = ProcessBuilder(
                ffprobe,
                "-v", "quiet",
                "-print_format", "json",
                "-show_format",
                "-show_streams",
                source,
            )
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            process = proc
            val maxJsonBytes = 2 * 1024 * 1024
            val out = ByteArrayOutputStream()
            val outThread = Thread {
                runCatching {
                    val buf = ByteArray(8192)
                    proc.inputStream.use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            if (out.size() < maxJsonBytes) {
                                val toWrite = minOf(n, maxJsonBytes - out.size())
                                out.write(buf, 0, toWrite)
                            }
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }
            val timeoutMs = if (source.startsWith("http", ignoreCase = true)) 12_000L else 8_000L
            val deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            var finished = false
            while (coroutineContext.isActive) {
                val remainMs = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime())
                if (remainMs <= 0L) break
                if (proc.waitFor(remainMs.coerceAtMost(150L), TimeUnit.MILLISECONDS)) {
                    finished = true
                    break
                }
            }
            if (!finished) {
                proc.destroyForcibly()
                runCatching { outThread.join(300L) }
                return null
            }
            runCatching { outThread.join(500L) }
            val jsonText = out.toString(Charsets.UTF_8)
            if (proc.exitValue() != 0 || jsonText.isBlank()) return null
            val parsed = parseFfprobeJson(jsonText)
            attachLocalFileSize(parsed, source)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { process?.destroyForcibly() }
        }
    }

    private suspend fun probeVideoWithFfmpeg(ffmpeg: String, source: String): DesktopVideoInfo? {
        var process: Process? = null
        return try {
            val proc = ProcessBuilder(
                ffmpeg,
                "-hide_banner",
                "-i",
                source,
            )
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
            process = proc
            val maxBytes = 256 * 1024
            val errBuf = ByteArrayOutputStream()
            val errThread = Thread {
                runCatching {
                    val buf = ByteArray(4096)
                    proc.errorStream.use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            if (errBuf.size() < maxBytes) {
                                val toWrite = minOf(n, maxBytes - errBuf.size())
                                errBuf.write(buf, 0, toWrite)
                            }
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }
            val timeoutMs = if (source.startsWith("http", ignoreCase = true)) 12_000L else 8_000L
            val deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            var finished = false
            while (coroutineContext.isActive) {
                val remainMs = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime())
                if (remainMs <= 0L) break
                if (proc.waitFor(remainMs.coerceAtMost(150L), TimeUnit.MILLISECONDS)) {
                    finished = true
                    break
                }
            }
            if (!finished) {
                proc.destroyForcibly()
                runCatching { errThread.join(300L) }
                return null
            }
            runCatching { errThread.join(500L) }
            // `ffmpeg -i <source>` without an output exits non-zero after printing stream metadata to stderr.
            val stderrText = errBuf.toString(Charsets.UTF_8)
            if (stderrText.isBlank()) return null
            attachLocalFileSize(parseFfmpegProbeStderr(stderrText), source)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { process?.destroyForcibly() }
        }
    }

    private fun attachLocalFileSize(info: DesktopVideoInfo?, source: String): DesktopVideoInfo? {
        if (info != null && info.fileSizeBytes <= 0L && !source.startsWith("http", ignoreCase = true)) {
            val localFile = File(source.removePrefix("file://"))
            if (localFile.exists()) {
                return info.copy(fileSizeBytes = localFile.length())
            }
        }
        return info
    }

    internal fun parseFfmpegProbeStderr(stderrText: String): DesktopVideoInfo? = runCatching {
        if (stderrText.isBlank()) return null
        val durationRegex = Regex("""Duration:\s*(\d+):(\d+):(\d+(?:\.\d+)?)""")
        val videoLineRegex = Regex("""^\s*Stream\s+#\d+:\d+.*:\s*Video:\s*(.+)$""")
        val audioLineRegex = Regex("""^\s*Stream\s+#\d+:\d+.*:\s*Audio:""")
        val dimRegex = Regex("""(?:,\s*|\s)(\d{2,5})x(\d{2,5})(?:\s*\[|\s*,|\s|$)""")
        val fpsRegex = Regex("""(\d+(?:\.\d+)?)\s*(?:fps|tbr)\b""")
        val displayMatrixRotRegex = Regex("""displaymatrix:\s*rotation of\s*([+-]?\d+(?:\.\d+)?)\s*degrees""", RegexOption.IGNORE_CASE)
        val tagRotateRegex = Regex("""^\s*rotate\s*:\s*([+-]?\d+)\s*$""", RegexOption.IGNORE_CASE)

        var durationMs = 0L
        var rawW = 0
        var rawH = 0
        var fps: Double? = null
        var hasAudio = false
        var rotation = 0
        var inVideoStreamSection = false
        var usingAttachedPicFallback = false

        for (line in stderrText.lineSequence()) {
            if (durationMs == 0L) {
                val m = durationRegex.find(line)
                if (m != null) {
                    val h = m.groupValues[1].toLongOrNull() ?: 0L
                    val min = m.groupValues[2].toLongOrNull() ?: 0L
                    val sec = m.groupValues[3].toDoubleOrNull() ?: 0.0
                    durationMs = (((h * 3600L + min * 60L) + sec) * 1000.0).roundToLong().coerceAtLeast(0L)
                }
            }
            val vm = videoLineRegex.find(line)
            if (vm != null) {
                val isAttachedPic = line.contains("(attached pic)", ignoreCase = true)
                val shouldAccept = (rawW == 0 || rawH == 0) || (usingAttachedPicFallback && !isAttachedPic)
                if (shouldAccept) {
                    val body = vm.groupValues[1]
                    val dm = dimRegex.find(body)
                    val parsedW = dm?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val parsedH = dm?.groupValues?.get(2)?.toIntOrNull() ?: 0
                    if (parsedW > 0 && parsedH > 0) {
                        rawW = parsedW
                        rawH = parsedH
                        fps = fpsRegex.find(body)?.groupValues?.get(1)?.toDoubleOrNull()
                        rotation = 0
                        usingAttachedPicFallback = isAttachedPic
                        inVideoStreamSection = true
                    } else {
                        inVideoStreamSection = false
                    }
                } else {
                    inVideoStreamSection = false
                }
                continue
            }
            if (audioLineRegex.containsMatchIn(line)) {
                hasAudio = true
                inVideoStreamSection = false
                continue
            }
            if (line.trimStart().startsWith("Stream #")) {
                inVideoStreamSection = false
                continue
            }
            if (inVideoStreamSection && rotation == 0) {
                displayMatrixRotRegex.find(line)?.groupValues?.get(1)?.toDoubleOrNull()?.let { deg ->
                    if (deg.isFinite() && deg != 0.0) {
                        rotation = normalizeQuarterRotation(deg.roundToInt())
                    }
                }
                if (rotation == 0) {
                    tagRotateRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()?.let { deg ->
                        if (deg != 0) {
                            rotation = normalizeQuarterRotation(deg)
                        }
                    }
                }
            }
        }

        if (rawW <= 0 || rawH <= 0) return null
        val swapDims = ((abs(rotation) % 180) == 90)
        val width = if (swapDims) rawH else rawW
        val height = if (swapDims) rawW else rawH

        DesktopVideoInfo(
            width = width,
            height = height,
            durationMs = durationMs,
            fps = (fps ?: 30.0).coerceIn(1.0, 120.0),
            hasAudio = hasAudio,
            fileSizeBytes = 0L,
        )
    }.getOrNull()

    internal fun parseFfprobeJson(jsonText: String): DesktopVideoInfo? = runCatching {
        val root = JSONObject(jsonText)
        val streams = root.optJSONArray("streams") ?: return null
        var videoStream: JSONObject? = null
        var attachedPicFallback: JSONObject? = null
        var hasAudio = false
        for (i in 0 until streams.length()) {
            val stream = streams.optJSONObject(i) ?: continue
            when (stream.optString("codec_type").lowercase(Locale.US)) {
                "video" -> {
                    val isAttachedPic = stream.optJSONObject("disposition")?.optInt("attached_pic", 0) == 1
                    if (!isAttachedPic) {
                        if (videoStream == null) videoStream = stream
                    } else if (attachedPicFallback == null) {
                        attachedPicFallback = stream
                    }
                }
                "audio" -> hasAudio = true
            }
        }
        val vs = videoStream ?: attachedPicFallback ?: return null
        val rawW = vs.optInt("width", 0)
        val rawH = vs.optInt("height", 0)
        if (rawW <= 0 || rawH <= 0) return null

        val rotation = extractRotationDegrees(vs)
        val swapDims = ((abs(rotation) % 180) == 90)
        val width = if (swapDims) rawH else rawW
        val height = if (swapDims) rawW else rawH

        val format = root.optJSONObject("format")
        val durationSec = parsePositiveDouble(vs.optString("duration"))
            ?: parsePositiveDouble(format?.optString("duration"))
            ?: 0.0
        val durationMs = (durationSec * 1000.0).roundToLong().coerceAtLeast(0L)
        val sizeBytes = format?.optString("size")?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val avgFps = parseFrameRate(vs.optString("avg_frame_rate"))
        val realFps = parseFrameRate(vs.optString("r_frame_rate"))
        val fps = selectSaneFrameRate(avgFps, realFps) ?: 30.0

        DesktopVideoInfo(
            width = width,
            height = height,
            durationMs = durationMs,
            fps = fps.coerceIn(1.0, 120.0),
            hasAudio = hasAudio,
            fileSizeBytes = sizeBytes,
        )
    }.getOrNull()

    private fun selectSaneFrameRate(primary: Double?, secondary: Double?): Double? {
        if (primary != null && primary.isFinite() && primary in 1.0..MAX_SANE_SOURCE_FPS) {
            return primary
        }
        if (secondary != null && secondary.isFinite() && secondary in 1.0..MAX_SANE_SOURCE_FPS) {
            return secondary
        }
        return primary ?: secondary
    }

    private fun extractRotationDegrees(stream: JSONObject): Int {
        val sideData = stream.optJSONArray("side_data_list")
        if (sideData != null) {
            for (i in 0 until sideData.length()) {
                val entry = sideData.optJSONObject(i) ?: continue
                if (entry.has("rotation")) {
                    val rot = entry.optDouble("rotation", 0.0)
                    if (rot.isFinite() && rot != 0.0) {
                        return normalizeQuarterRotation(rot.roundToInt())
                    }
                }
            }
        }
        val tags = stream.optJSONObject("tags")
        val rotateStr = tags?.optString("rotate")?.trim()
        val tagRot = rotateStr?.toIntOrNull()
        if (tagRot != null && tagRot != 0) {
            return normalizeQuarterRotation(tagRot)
        }
        return 0
    }

    private fun normalizeQuarterRotation(deg: Int): Int {
        val mod = ((deg % 360) + 360) % 360
        return when {
            mod in 45 until 135 -> 90
            mod in 135 until 225 -> 180
            mod in 225 until 315 -> 270
            else -> 0
        }
    }

    private fun parsePositiveDouble(raw: String?): Double? {
        val v = raw?.trim()?.toDoubleOrNull() ?: return null
        return if (v.isFinite() && v > 0.0) v else null
    }

    private fun parseFrameRate(raw: String?): Double? {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank() || clean == "0/0") return null
        return if ('/' in clean) {
            val parts = clean.split('/', limit = 2)
            val num = parts.getOrNull(0)?.toDoubleOrNull() ?: return null
            val den = parts.getOrNull(1)?.toDoubleOrNull() ?: return null
            if (den > 0.0 && num > 0.0) num / den else null
        } else {
            parsePositiveDouble(clean)
        }
    }

    suspend fun extractPosterJpeg(
        source: String,
        outputFile: File,
        maxEdge: Int = 720,
    ): Boolean = withContext(Dispatchers.IO) {
        val ffmpeg = findExecutable("ffmpeg") ?: return@withContext false
        if (source.isBlank()) return@withContext false
        outputFile.parentFile?.mkdirs()

        suspend fun runAttempt(seekSec: Double?): Boolean {
            val cmd = mutableListOf(ffmpeg, "-y")
            if (seekSec != null && seekSec > 0.0) {
                cmd += listOf("-ss", String.format(Locale.US, "%.2f", seekSec))
            }
            cmd += listOf(
                "-i", source,
                "-frames:v", "1",
                "-vf", "scale='min($maxEdge,iw)':'min($maxEdge,ih)':force_original_aspect_ratio=decrease",
                "-q:v", "4",
                outputFile.absolutePath,
            )
            return runCatching {
                val p = ProcessBuilder(cmd)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
                val timeoutSec = if (source.startsWith("http", ignoreCase = true)) 12L else 8L
                val ok = p.waitFor(timeoutSec, TimeUnit.SECONDS)
                if (!ok) {
                    p.destroyForcibly()
                    return@runCatching false
                }
                p.exitValue() == 0 && outputFile.exists() && outputFile.length() > 0L
            }.getOrDefault(false)
        }

        if (runAttempt(0.5)) return@withContext true
        runAttempt(null)
    }

    suspend fun compressVideo(
        inputFile: File,
        outputFile: File,
        totalDurationMs: Long = 0L,
        onProgress: (Float) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val ffmpeg = findExecutable("ffmpeg") ?: error("未检测到 ffmpeg，无法压缩视频")
            require(inputFile.exists() && inputFile.isFile) { "视频文件不存在: ${inputFile.absolutePath}" }
            outputFile.parentFile?.mkdirs()
            val probed = probeVideo(inputFile.absolutePath)
            val effectiveDurationMs = totalDurationMs.takeIf { it > 0L } ?: (probed?.durationMs ?: 0L)

            val cmd = mutableListOf(
                ffmpeg,
                "-y",
                "-i", inputFile.absolutePath,
                "-c:v", "libx264",
                "-preset", "veryfast",
                "-crf", "24",
                "-pix_fmt", "yuv420p",
                "-c:a", "aac",
                "-b:a", "96k",
                "-movflags", "+faststart",
                "-progress", "pipe:1",
            )
            if (probed != null && probed.width > 0 && probed.height > 0) {
                val (tw, th) = OutgoingMediaPolicy.computeCompressedVideoDimensions(
                    probed.width,
                    probed.height,
                )
                if (tw > 0 && th > 0 && (tw < probed.width || th < probed.height)) {
                    cmd += listOf("-vf", "scale=$tw:$th")
                }
            }
            cmd += outputFile.absolutePath

            val process = ProcessBuilder(cmd).start()
            val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause != null) {
                    runCatching { process.destroyForcibly() }
                }
            }
            val stderrBuf = StringBuilder()
            val errThread = Thread {
                runCatching {
                    process.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        val lineBuf = CharArray(2048)
                        while (true) {
                            val n = reader.read(lineBuf)
                            if (n < 0) break
                            if (stderrBuf.length < 16_384) {
                                stderrBuf.append(lineBuf, 0, n)
                            }
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }

            try {
                onProgress(0.02f)
                process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val raw = line?.trim() ?: continue
                        if (!isActive) {
                            process.destroyForcibly()
                            throw CancellationException("已取消压缩")
                        }
                        when {
                            raw.startsWith("out_time_us=") && effectiveDurationMs > 0L -> {
                                val us = raw.removePrefix("out_time_us=").toLongOrNull() ?: continue
                                val ratio = (us.toDouble() / (effectiveDurationMs * 1000.0))
                                    .toFloat()
                                    .coerceIn(0.02f, 0.99f)
                                onProgress(ratio)
                            }
                            raw.startsWith("out_time_ms=") && effectiveDurationMs > 0L -> {
                                // ffmpeg historically writes microseconds into out_time_ms; clamp smoothly
                                val rawVal = raw.removePrefix("out_time_ms=").toLongOrNull() ?: continue
                                val asUsRatio = rawVal.toDouble() / (effectiveDurationMs * 1000.0)
                                val ratio = asUsRatio.toFloat().coerceIn(0.02f, 0.99f)
                                onProgress(ratio)
                            }
                            raw == "progress=end" -> onProgress(1f)
                        }
                    }
                }
                if (!isActive) {
                    process.destroyForcibly()
                    throw CancellationException("已取消压缩")
                }
                val exit = process.waitFor()
                runCatching { errThread.join(1000) }
                if (exit != 0 || !outputFile.exists() || outputFile.length() <= 0L) {
                    val tail = stderrBuf.toString().trim().takeLast(240)
                    error(tail.ifBlank { "ffmpeg 视频压缩失败 (exit=$exit)" })
                }
                Result.success(outputFile)
            } catch (ce: CancellationException) {
                runCatching { process.destroyForcibly() }
                runCatching { outputFile.delete() }
                throw ce
            } catch (t: Throwable) {
                runCatching { process.destroyForcibly() }
                runCatching { outputFile.delete() }
                Result.failure(t)
            } finally {
                cancelHandle?.dispose()
            }
        } catch (ce: CancellationException) {
            runCatching { outputFile.delete() }
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    internal fun computePlaybackDimensions(
        width: Int,
        height: Int,
        maxEdgePx: Int = MAX_PLAYBACK_EDGE_PX,
    ): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 640 to 360
        val clampedMaxEdge = maxEdgePx.coerceAtLeast(2)
        val longSide = maxOf(width, height)
        val scale = if (longSide > clampedMaxEdge) {
            clampedMaxEdge.toDouble() / longSide.toDouble()
        } else {
            1.0
        }
        val tw = ((width * scale).roundToInt() and 0x7FFFFFFE).coerceAtLeast(2)
        val th = ((height * scale).roundToInt() and 0x7FFFFFFE).coerceAtLeast(2)
        return tw to th
    }

    internal fun computeEffectivePlaybackFps(
        sourceFps: Double,
        speed: Float,
        maxDisplayFps: Double = MAX_PLAYBACK_DISPLAY_FPS,
    ): Double {
        val safeSpeed = speed.takeIf { it.isFinite() }?.coerceIn(0.25f, 4.0f)?.toDouble() ?: 1.0
        val safeSourceFps = sourceFps.takeIf { it.isFinite() && it > 0.0 }?.coerceIn(15.0, 60.0) ?: 30.0
        val safeMaxDisplay = maxDisplayFps.takeIf { it.isFinite() && it > 0.0 }?.coerceIn(15.0, 60.0)
            ?: MAX_PLAYBACK_DISPLAY_FPS
        val raw = minOf(safeSourceFps, safeMaxDisplay / safeSpeed).coerceAtLeast(1.0)
        // Quantize to 3 decimals so `-vf fps=%.3f` and frame-timestamp math use the exact same rate.
        return ((raw * 1000.0).roundToLong() / 1000.0).coerceAtLeast(1.0)
    }

    internal fun resolveNativeVideoPixelFormat(): Pair<String, ColorType> =
        if (ColorType.N32 == ColorType.RGBA_8888) {
            "rgba" to ColorType.RGBA_8888
        } else {
            "bgra" to ColorType.BGRA_8888
        }

    internal fun createFrameSkiaImage(
        imageInfo: ImageInfo,
        pixels: ByteArray,
        rowBytes: Int,
    ): SkiaImage = SkiaImage.makeRaster(imageInfo, pixels, rowBytes)

    internal fun createFrameImageBitmap(
        imageInfo: ImageInfo,
        pixels: ByteArray,
        rowBytes: Int,
    ): ImageBitmap {
        val bitmap = SkiaBitmap()
        var transferred = false
        try {
            check(bitmap.installPixels(imageInfo, pixels, rowBytes)) {
                "Failed to install video frame pixels (${imageInfo.width}x${imageInfo.height})"
            }
            bitmap.setImmutable()
            transferred = true
            return bitmap.asComposeImageBitmap()
        } finally {
            if (!transferred) {
                bitmap.close()
            }
        }
    }

    internal fun clampAtempoFilter(speed: Float): String {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        if (abs(clamped - 1.0f) < 0.01f) return "atempo=1.0"
        val stages = mutableListOf<Double>()
        var remaining = clamped.toDouble()
        while (remaining < 0.5) {
            stages += 0.5
            remaining /= 0.5
        }
        while (remaining > 2.0) {
            stages += 2.0
            remaining /= 2.0
        }
        stages += remaining.coerceIn(0.5, 2.0)
        return stages.joinToString(",") { stage ->
            String.format(Locale.US, "atempo=%.3f", stage)
        }
    }
}

object DesktopVideoPosterManager {
    internal const val MAX_MEM_ENTRIES = 48
    internal const val MAX_MEM_BYTES = 24L * 1024L * 1024L
    internal const val MODERATE_TRIM_BYTES = 12L * 1024L * 1024L
    private const val NEGATIVE_RETRY_MS = 30_000L

    private val memoryCache = ByteBudgetLruCache<String, DesktopVideoPosterResult>(
        maxBytes = MAX_MEM_BYTES,
        maxEntries = MAX_MEM_ENTRIES,
    ) { it.bitmap.width.toLong() * it.bitmap.height.toLong() * 4L }
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<DesktopVideoPosterResult?>>()
    private val negativeExpiryMs = ConcurrentHashMap<String, Long>()
    private val remoteSemaphore = Semaphore(2)

    fun peekCachedPosterByKey(posterKey: String): DesktopVideoPosterResult? =
        if (posterKey.isBlank()) null else memoryCache.get(posterKey)

    fun trimMemory(aggressive: Boolean = false) {
        if (aggressive) {
            memoryCache.clear()
            negativeExpiryMs.clear()
        } else {
            memoryCache.trimToBytes(MODERATE_TRIM_BYTES)
            val now = System.currentTimeMillis()
            negativeExpiryMs.entries.removeIf { it.value <= now }
        }
    }

    fun clear() {
        memoryCache.clear()
        negativeExpiryMs.clear()
    }

    internal fun currentCacheBytes(): Long = memoryCache.currentBytes()

    internal fun currentCacheSize(): Int = memoryCache.size()

    /**
     * 仅做 O(1) 内存缓存查询，避免在 Compose 重组/绘制路径中触发磁盘 I/O 或同步 JPEG 解码。
     * 磁盘读取与抽帧交由异步的 [loadOrExtractPoster] 在 Dispatchers.IO 执行。
     */
    fun peekCachedPoster(
        mediaCache: MediaCacheManager?,
        roomId: Long,
        messageId: String,
        file: MessageFile,
    ): DesktopVideoPosterResult? {
        val videoKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        val posterKey = MediaCacheKey.videoPosterKeyFor(videoKey)
        return memoryCache.get(posterKey)
    }

    fun aliasCachedPoster(fromVideoKey: String, toVideoKey: String) {
        if (fromVideoKey.isBlank() || toVideoKey.isBlank() || fromVideoKey == toVideoKey) return
        val fromPosterKey = MediaCacheKey.videoPosterKeyFor(fromVideoKey)
        val toPosterKey = MediaCacheKey.videoPosterKeyFor(toVideoKey)
        memoryCache.get(fromPosterKey)?.let { existing ->
            memoryCache.put(toPosterKey, existing)
        }
        negativeExpiryMs.remove(toPosterKey)
    }

    /**
     * Fast-path disk cache reader for already-extracted video poster JPEGs.
     * Runs strictly on [mediaFileIoDispatcher] without invoking ffmpeg or remote network calls,
     * so scrolling video tiles render existing posters immediately without waiting for scroll settle.
     */
    suspend fun loadCachedDiskPosterOnly(
        mediaCache: MediaCacheManager?,
        roomId: Long,
        messageId: String,
        file: MessageFile,
        localFileOverride: File? = null,
    ): DesktopVideoPosterResult? {
        if (mediaCache == null) return null
        val videoKey = if (localFileOverride != null) {
            MediaCacheKey.forUrl(localFileOverride.toURI().toString())
        } else {
            MediaCacheKey.forMessageFile(roomId, messageId, file)
        }
        val posterKey = MediaCacheKey.videoPosterKeyFor(videoKey)
        memoryCache.get(posterKey)?.takeIf { it.posterFile.exists() }?.let { return it }

        return withContext(mediaFileIoDispatcher) {
            val cachedDiskPoster = if (localFileOverride != null) {
                mediaCache.getCachedFile(posterKey, touchAccess = true)
            } else {
                mediaCache.getCachedPosterForMessageVideo(
                    roomId = roomId,
                    messageId = messageId,
                    file = file,
                    touchAccess = true,
                )
            }?.takeIf { it.exists() && it.length() > 0L } ?: return@withContext null
            val bmp = decodePosterBitmap(cachedDiskPoster) ?: return@withContext null
            val existingMeta = MediaVisualMetaCache.get(videoKey, file.url)
            val w = existingMeta?.width ?: file.width?.takeIf { it > 0 } ?: bmp.width
            val h = existingMeta?.height ?: file.height?.takeIf { it > 0 } ?: bmp.height
            val dur = existingMeta?.durationMs ?: 0L
            val res = DesktopVideoPosterResult(cachedDiskPoster, bmp, w, h, dur)
            memoryCache.put(posterKey, res)
            negativeExpiryMs.remove(posterKey)
            res
        }
    }

    suspend fun loadOrExtractPoster(
        mediaCache: MediaCacheManager?,
        roomId: Long,
        messageId: String,
        file: MessageFile,
        localFileOverride: File? = null,
        resolveUrl: (suspend () -> String?)? = null,
        resolveFreshUrl: (suspend (failedUrl: String) -> String?)? = null,
    ): DesktopVideoPosterResult? {
        val videoKey = if (localFileOverride != null) {
            MediaCacheKey.forUrl(localFileOverride.toURI().toString())
        } else {
            MediaCacheKey.forMessageFile(roomId, messageId, file)
        }
        val posterKey = MediaCacheKey.videoPosterKeyFor(videoKey)

        memoryCache.get(posterKey)?.takeIf { it.posterFile.exists() }?.let { return it }

        val existingNeg = negativeExpiryMs[posterKey]
        if (existingNeg != null && existingNeg > System.currentTimeMillis()) {
            return null
        }

        val deferred = CompletableDeferred<DesktopVideoPosterResult?>()
        val prev = inFlight.putIfAbsent(posterKey, deferred)
        if (prev != null) {
            return prev.await()
        }

        try {
            val result = withContext(Dispatchers.IO) {
                val cachedDiskPoster = if (localFileOverride != null) {
                    mediaCache?.getCachedFile(posterKey, touchAccess = true)
                } else {
                    mediaCache?.getCachedPosterForMessageVideo(
                        roomId = roomId,
                        messageId = messageId,
                        file = file,
                        touchAccess = true,
                    )
                }?.takeIf { it.exists() && it.length() > 0L }
                if (cachedDiskPoster != null) {
                    val bmp = decodePosterBitmap(cachedDiskPoster)
                    if (bmp != null) {
                        val existingMeta = MediaVisualMetaCache.get(videoKey, file.url)
                        val w = existingMeta?.width ?: file.width?.takeIf { it > 0 } ?: bmp.width
                        val h = existingMeta?.height ?: file.height?.takeIf { it > 0 } ?: bmp.height
                        val dur = existingMeta?.durationMs ?: 0L
                        val res = DesktopVideoPosterResult(cachedDiskPoster, bmp, w, h, dur)
                        memoryCache.put(posterKey, res)
                        return@withContext res
                    }
                }

                val localVideo = localFileOverride?.takeIf { it.exists() && it.isFile }
                    ?: mediaCache?.getCachedFileForMessageFile(
                        roomId = roomId,
                        messageId = messageId,
                        file = file,
                        resolvedUrl = file.url,
                        touchAccess = false,
                    )?.takeIf { it.exists() && it.length() > 0L }

                val source = if (localVideo != null) {
                    localVideo.absolutePath
                } else {
                    val candidateUrl = file.url.takeIf {
                        (it.startsWith("http://", ignoreCase = true) ||
                            it.startsWith("https://", ignoreCase = true)) &&
                            !im.yunluo7.hikaria.protocol.BridgeJsonMapper.isMissingNtDownloadRkey(it)
                    } ?: resolveUrl?.invoke()
                    candidateUrl?.takeIf { it.isNotBlank() }
                } ?: return@withContext null

                val isRemote = source.startsWith("http://", ignoreCase = true) ||
                    source.startsWith("https://", ignoreCase = true)

                suspend fun runExtract(targetSource: String): DesktopVideoPosterResult? {
                    val tempFile = File.createTempFile("hikaria_vposter_", ".jpg")
                    try {
                        val info = DesktopVideoEngine.probeVideo(targetSource)
                        val ok = DesktopVideoEngine.extractPosterJpeg(targetSource, tempFile, maxEdge = 720)
                        if (!ok) return null
                        val persisted = if (mediaCache != null) {
                            mediaCache.putFile(
                                cacheKey = posterKey,
                                roomId = roomId,
                                messageId = messageId,
                                category = MediaCacheCategory.VIDEOS,
                                sourceFile = tempFile,
                                suggestedName = "${posterKey.hashCode().toUInt()}.jpg",
                                mimeType = "image/jpeg",
                            )
                        } else {
                            tempFile.copyTo(
                                File(System.getProperty("java.io.tmpdir"), "hikaria_vp_${posterKey.hashCode()}.jpg"),
                                overwrite = true,
                            )
                        }
                        val bmp = decodePosterBitmap(persisted) ?: return null
                        val w = info?.width?.takeIf { it > 0 } ?: file.width?.takeIf { it > 0 } ?: bmp.width
                        val h = info?.height?.takeIf { it > 0 } ?: file.height?.takeIf { it > 0 } ?: bmp.height
                        val dur = info?.durationMs ?: 0L
                        MediaVisualMetaCache.put(
                            cacheKey = videoKey,
                            url = if (isRemote) targetSource else file.url,
                            meta = DecodedMediaMeta(
                                width = w,
                                height = h,
                                isAnimated = false,
                                isSticker = false,
                                durationMs = dur,
                            ),
                        )
                        val res = DesktopVideoPosterResult(persisted, bmp, w, h, dur)
                        memoryCache.put(posterKey, res)
                        return res
                    } finally {
                        runCatching { tempFile.delete() }
                    }
                }

                if (isRemote) {
                    val first = remoteSemaphore.withPermit { runExtract(source) }
                    if (first != null) {
                        first
                    } else if (resolveFreshUrl != null) {
                        val freshUrl = runCatching { resolveFreshUrl(source) }
                            .getOrNull()
                            ?.trim()
                            ?.takeIf {
                                (it.startsWith("http://", ignoreCase = true) ||
                                    it.startsWith("https://", ignoreCase = true)) &&
                                    it != source
                            }
                        if (freshUrl != null) {
                            remoteSemaphore.withPermit { runExtract(freshUrl) }
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                } else {
                    runExtract(source)
                }
            }
            if (result == null) {
                negativeExpiryMs[posterKey] = System.currentTimeMillis() + NEGATIVE_RETRY_MS
            } else {
                negativeExpiryMs.remove(posterKey)
            }
            deferred.complete(result)
            return result
        } catch (ce: CancellationException) {
            deferred.complete(null)
            throw ce
        } catch (t: Throwable) {
            negativeExpiryMs[posterKey] = System.currentTimeMillis() + NEGATIVE_RETRY_MS
            deferred.complete(null)
            return null
        } finally {
            inFlight.remove(posterKey, deferred)
        }
    }

    private fun decodePosterBitmap(file: File): ImageBitmap? = runCatching {
        val bytes = file.readBytes()
        if (bytes.isEmpty()) return null
        SkiaImage.makeFromEncoded(bytes).use { it.toComposeImageBitmap() }
    }.getOrNull()
}

internal data class PlaybackQualityTier(
    val maxDisplayFps: Double = DesktopVideoEngine.MAX_PLAYBACK_DISPLAY_FPS,
    val maxEdgePx: Int = DesktopVideoEngine.MAX_PLAYBACK_EDGE_PX,
) {
    fun nextFallbackOrNull(
        sourceFps: Double,
        speed: Float,
        videoWidth: Int,
        videoHeight: Int,
    ): PlaybackQualityTier? {
        if (maxDisplayFps > DesktopVideoEngine.FALLBACK_PLAYBACK_DISPLAY_FPS) {
            val currentFps = DesktopVideoEngine.computeEffectivePlaybackFps(sourceFps, speed, maxDisplayFps)
            val reducedFps = DesktopVideoEngine.computeEffectivePlaybackFps(
                sourceFps,
                speed,
                DesktopVideoEngine.FALLBACK_PLAYBACK_DISPLAY_FPS,
            )
            if (reducedFps < currentFps - 0.5) {
                return copy(maxDisplayFps = DesktopVideoEngine.FALLBACK_PLAYBACK_DISPLAY_FPS)
            }
        }
        if (maxEdgePx > DesktopVideoEngine.FALLBACK_PLAYBACK_EDGE_PX) {
            val curDims = DesktopVideoEngine.computePlaybackDimensions(videoWidth, videoHeight, maxEdgePx)
            val reducedDims = DesktopVideoEngine.computePlaybackDimensions(
                videoWidth,
                videoHeight,
                DesktopVideoEngine.FALLBACK_PLAYBACK_EDGE_PX,
            )
            if (reducedDims.first < curDims.first || reducedDims.second < curDims.second) {
                return copy(
                    maxDisplayFps = minOf(maxDisplayFps, DesktopVideoEngine.FALLBACK_PLAYBACK_DISPLAY_FPS),
                    maxEdgePx = DesktopVideoEngine.FALLBACK_PLAYBACK_EDGE_PX,
                )
            }
        }
        return null
    }
}

internal class VideoPlaybackClock(
    private val sampleRateHz: Double = 48_000.0,
    private val maxAudioStallBeforeWallFallbackMs: Double = 500.0,
) {
    private var started = false
    private var wallStartNanos = 0L
    private var hasAudioLock = false
    private var lastAudioFrames = 0L
    private var lastAudioRealMs = 0.0
    private var lastAudioUpdateNanos = 0L
    private var wallFallbackBaseMs = 0.0
    private var wallFallbackBaseNanos = 0L
    private var lastReturnedRealMs = 0.0

    @Synchronized
    fun start(nowNanos: Long) {
        started = true
        wallStartNanos = nowNanos
        hasAudioLock = false
        lastAudioFrames = 0L
        lastAudioRealMs = 0.0
        lastAudioUpdateNanos = nowNanos
        wallFallbackBaseMs = 0.0
        wallFallbackBaseNanos = nowNanos
        lastReturnedRealMs = 0.0
    }

    @Synchronized
    fun currentRealMs(
        nowNanos: Long,
        audioFramesPlayed: Long? = null,
        audioActive: Boolean = false,
    ): Double {
        if (!started) return 0.0
        val candidate = if (audioActive && audioFramesPlayed != null && audioFramesPlayed > 0L) {
            val rawAudioMs = (audioFramesPlayed.toDouble() * 1000.0) / sampleRateHz
            if (!hasAudioLock || audioFramesPlayed > lastAudioFrames) {
                hasAudioLock = true
                lastAudioFrames = audioFramesPlayed
                lastAudioRealMs = rawAudioMs
                lastAudioUpdateNanos = nowNanos
                wallFallbackBaseMs = maxOf(lastReturnedRealMs, rawAudioMs)
                wallFallbackBaseNanos = nowNanos
                rawAudioMs
            } else {
                val sinceUpdateMs = ((nowNanos - lastAudioUpdateNanos).coerceAtLeast(0L)) / 1_000_000.0
                if (sinceUpdateMs <= maxAudioStallBeforeWallFallbackMs) {
                    val interp = lastAudioRealMs + sinceUpdateMs
                    wallFallbackBaseMs = maxOf(lastReturnedRealMs, interp)
                    wallFallbackBaseNanos = nowNanos
                    interp
                } else {
                    val wallElapsed = ((nowNanos - wallFallbackBaseNanos).coerceAtLeast(0L)) / 1_000_000.0
                    wallFallbackBaseMs + wallElapsed
                }
            }
        } else if (hasAudioLock) {
            val wallElapsed = ((nowNanos - wallFallbackBaseNanos).coerceAtLeast(0L)) / 1_000_000.0
            wallFallbackBaseMs + wallElapsed
        } else {
            val wallMs = ((nowNanos - wallStartNanos).coerceAtLeast(0L)) / 1_000_000.0
            wallFallbackBaseMs = maxOf(lastReturnedRealMs, wallMs)
            wallFallbackBaseNanos = nowNanos
            wallMs
        }

        val monotonic = maxOf(lastReturnedRealMs, candidate)
        lastReturnedRealMs = monotonic
        return monotonic
    }
}

internal sealed class FramePacingDecision {
    data class Drop(val lagMs: Double) : FramePacingDecision()
    data class WaitThenRender(val waitMs: Double) : FramePacingDecision()
    data class RenderNow(val lagMs: Double) : FramePacingDecision()
}

internal class VideoFramePacer(
    effectiveMediaFps: Double,
    speed: Float,
    private val maxConsecutiveDrops: Int = DEFAULT_MAX_CONSECUTIVE_DROPS,
    private val sustainedLagTriggerMs: Double = DEFAULT_SUSTAINED_LAG_TRIGGER_MS,
    private val sustainedLagWindowMs: Double = DEFAULT_SUSTAINED_LAG_WINDOW_MS,
    private val sustainedLagRecoveryMs: Double = DEFAULT_SUSTAINED_LAG_RECOVERY_MS,
) {
    private val displayFps = (effectiveMediaFps * speed.toDouble()).coerceAtLeast(1.0)
    val displayFramePeriodMs: Double = 1000.0 / displayFps
    val lateDropThresholdMs: Double = maxOf(12.0, displayFramePeriodMs * 0.85)

    private var consecutiveDrops = 0
    private var sustainedLagStartRealMs: Double? = null

    var totalRenderedFrames: Long = 0L
        private set
    var totalDroppedFrames: Long = 0L
        private set
    var shouldFallbackAndResync: Boolean = false
        private set

    fun evaluate(
        frameIndex: Long,
        expectedRealMs: Double,
        clockRealMs: Double,
        hasNewerQueuedFrame: Boolean,
    ): FramePacingDecision {
        val deltaMs = expectedRealMs - clockRealMs
        val lagMs = (-deltaMs).coerceAtLeast(0.0)
        updateSustainedLagState(lagMs = lagMs, clockRealMs = clockRealMs)

        val shouldDrop = frameIndex > 0L &&
            consecutiveDrops < maxConsecutiveDrops &&
            (lagMs > lateDropThresholdMs || (hasNewerQueuedFrame && lagMs > displayFramePeriodMs * 0.4))

        return if (shouldDrop) {
            consecutiveDrops++
            totalDroppedFrames++
            FramePacingDecision.Drop(lagMs)
        } else if (deltaMs > 1.0) {
            consecutiveDrops = 0
            totalRenderedFrames++
            FramePacingDecision.WaitThenRender(deltaMs)
        } else {
            consecutiveDrops = 0
            totalRenderedFrames++
            FramePacingDecision.RenderNow(lagMs)
        }
    }

    private fun updateSustainedLagState(lagMs: Double, clockRealMs: Double) {
        if (lagMs >= sustainedLagTriggerMs) {
            val started = sustainedLagStartRealMs
            if (started == null) {
                sustainedLagStartRealMs = clockRealMs
            } else if (clockRealMs - started >= sustainedLagWindowMs) {
                shouldFallbackAndResync = true
            }
        } else if (lagMs < sustainedLagRecoveryMs) {
            sustainedLagStartRealMs = null
        }
    }

    companion object {
        const val DEFAULT_MAX_CONSECUTIVE_DROPS = 8
        const val DEFAULT_SUSTAINED_LAG_TRIGGER_MS = 350.0
        const val DEFAULT_SUSTAINED_LAG_WINDOW_MS = 600.0
        const val DEFAULT_SUSTAINED_LAG_RECOVERY_MS = 120.0
    }
}

private class DecodedVideoFrame(
    val frameIndex: Long,
    val mediaOffsetMs: Double,
    val pixels: ByteArray,
)

/**
 * Lock-free decoder-to-UI double-buffered [SkiaImage] frame ring for video playback.
 *
 * [publishFromDecoder] hands off frames purely via an atomic [pendingImage] swap so the 60fps
 * decoder/pacer thread NEVER blocks waiting on `skiaCanvas.drawImageRect(...)`.
 * [uiDrawLock] synchronizes strictly between UI drawing and [release] so drawn images can never
 * be closed mid-draw. Caps native frame memory at 2–3 slots (~7.4–11 MiB at 720p).
 */
internal class VideoFrameRingBuffer {
    private val uiDrawLock = Any()
    private val pendingImage = AtomicReference<SkiaImage?>(null)
    private val released = AtomicBoolean(false)
    private val closedCount = AtomicLong(0L)
    private var activeDrawImage: SkiaImage? = null
    private var retiredDrawImage: SkiaImage? = null

    fun publishFromDecoder(image: SkiaImage): Boolean {
        if (released.get()) {
            runCatching { image.close() }
            closedCount.incrementAndGet()
            return false
        }
        val displaced = pendingImage.getAndSet(image)
        if (displaced != null && displaced !== image) {
            runCatching { displaced.close() }
            closedCount.incrementAndGet()
        }
        if (released.get()) {
            val drained = pendingImage.getAndSet(null)
            if (drained != null) {
                runCatching { drained.close() }
                closedCount.incrementAndGet()
            }
            return false
        }
        return true
    }

    fun drawCurrentOnUiThread(
        skiaCanvas: SkiaCanvas,
        dstWidth: Float,
        dstHeight: Float,
    ): Boolean {
        if (dstWidth <= 0f || dstHeight <= 0f) return false
        var toClose: SkiaImage? = null
        val drew: Boolean
        synchronized(uiDrawLock) {
            if (released.get()) return false
            val next = pendingImage.getAndSet(null)
            if (next != null && next !== activeDrawImage) {
                val oldRetired = retiredDrawImage
                retiredDrawImage = activeDrawImage
                activeDrawImage = next
                if (oldRetired != null &&
                    oldRetired !== activeDrawImage &&
                    oldRetired !== retiredDrawImage
                ) {
                    toClose = oldRetired
                }
            }
            val img = activeDrawImage
            if (img != null && !img.isClosed) {
                val srcW = img.width.toFloat()
                val srcH = img.height.toFloat()
                if (srcW > 0f && srcH > 0f) {
                    val scale = minOf(dstWidth / srcW, dstHeight / srcH)
                    val fittedW = srcW * scale
                    val fittedH = srcH * scale
                    val left = (dstWidth - fittedW) * 0.5f
                    val top = (dstHeight - fittedH) * 0.5f
                    skiaCanvas.drawImageRect(
                        image = img,
                        src = SkiaRect.makeWH(srcW, srcH),
                        dst = SkiaRect.makeXYWH(left, top, fittedW, fittedH),
                        samplingMode = SamplingMode.LINEAR,
                        paint = null,
                        strict = false,
                    )
                    drew = true
                } else {
                    drew = false
                }
            } else {
                drew = false
            }
        }
        if (toClose != null) {
            runCatching { toClose.close() }
            closedCount.incrementAndGet()
        }
        return drew
    }

    fun peekLatest(): SkiaImage? {
        if (released.get()) return null
        pendingImage.get()?.let { return it }
        return synchronized(uiDrawLock) {
            if (released.get()) null else activeDrawImage
        }
    }

    fun release() {
        released.set(true)
        val toClose = ArrayList<SkiaImage>(3)
        fun collect(img: SkiaImage?) {
            if (img != null && toClose.none { it === img }) {
                toClose.add(img)
            }
        }
        collect(pendingImage.getAndSet(null))
        synchronized(uiDrawLock) {
            collect(activeDrawImage)
            collect(retiredDrawImage)
            activeDrawImage = null
            retiredDrawImage = null
        }
        // Drain any image that raced in right before released.set(true) became visible.
        collect(pendingImage.getAndSet(null))
        var closed = 0L
        for (img in toClose) {
            runCatching { img.close() }
            closed += 1L
        }
        if (closed > 0L) {
            closedCount.addAndGet(closed)
        }
    }

    internal fun liveSlotCount(): Int {
        val pending = pendingImage.get()
        return synchronized(uiDrawLock) {
            var count = 0
            val a = pending
            val b = activeDrawImage
            val c = retiredDrawImage
            if (a != null) count++
            if (b != null && b !== a) count++
            if (c != null && c !== a && c !== b) count++
            count
        }
    }

    internal fun closedFrameCount(): Long = closedCount.get()
}

internal data class CoalescedSeekRequest(
    val targetMs: Long,
    val previewOnly: Boolean,
)

/**
 * Latest-wins coalescer for video scrubbing & seeking.
 *
 * Packs `(targetMs, previewOnly)` into a single [AtomicLong] so rapid drag events never queue
 * N ffmpeg processes; preview seeks are throttled to ~[previewThrottleMs] while full commit seeks
 * immediately wake and preempt any pending throttle window.
 */
internal class VideoSeekCoalescer(
    private val previewThrottleMs: Long = DEFAULT_PREVIEW_THROTTLE_MS,
    private val clockMsProvider: () -> Long = System::currentTimeMillis,
) {
    private val pendingSeekTargetMs = AtomicLong(NO_SEEK)
    private val wakeChannel = Channel<Unit>(Channel.CONFLATED)
    private val lastPreviewDispatchMs = AtomicLong(0L)

    fun submit(targetMs: Long, previewOnly: Boolean) {
        val safeTarget = targetMs.coerceAtLeast(0L) and SEEK_TARGET_MASK
        val packed = if (previewOnly) (safeTarget or SEEK_PREVIEW_FLAG) else safeTarget
        pendingSeekTargetMs.set(packed)
        if (!previewOnly) {
            wakeChannel.trySend(Unit)
        }
    }

    fun clear() {
        pendingSeekTargetMs.set(NO_SEEK)
        wakeChannel.trySend(Unit)
    }

    fun hasPending(): Boolean = pendingSeekTargetMs.get() != NO_SEEK

    fun takeLatestOrNull(): CoalescedSeekRequest? {
        val packed = pendingSeekTargetMs.getAndSet(NO_SEEK)
        if (packed == NO_SEEK) return null
        return CoalescedSeekRequest(
            targetMs = packed and SEEK_TARGET_MASK,
            previewOnly = (packed and SEEK_PREVIEW_FLAG) != 0L,
        )
    }

    suspend fun awaitNextReady(isCancelled: () -> Boolean): CoalescedSeekRequest? {
        while (!isCancelled()) {
            val first = takeLatestOrNull() ?: return null
            if (!first.previewOnly) {
                return first
            }
            val now = clockMsProvider()
            val last = lastPreviewDispatchMs.get()
            val elapsed = if (last == 0L) previewThrottleMs else (now - last)
            if (elapsed >= previewThrottleMs) {
                lastPreviewDispatchMs.set(now)
                return first
            }
            val waitMs = (previewThrottleMs - elapsed).coerceAtLeast(1L)
            // Keep first target parked unless a newer target overwrites it while waiting.
            val packedFirst = (first.targetMs and SEEK_TARGET_MASK) or SEEK_PREVIEW_FLAG
            pendingSeekTargetMs.compareAndSet(NO_SEEK, packedFirst)
            withTimeoutOrNull(waitMs) {
                wakeChannel.receive()
            }
            // Loop immediately to inspect latest target (either full commit or newest drag position).
        }
        return null
    }

    companion object {
        const val NO_SEEK = -1L
        const val DEFAULT_PREVIEW_THROTTLE_MS = 100L
        private const val SEEK_PREVIEW_FLAG = 1L shl 62
        private const val SEEK_TARGET_MASK = SEEK_PREVIEW_FLAG - 1L
    }
}

class DesktopVideoPlaybackSession(
    private val file: File,
    val info: DesktopVideoInfo,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val controlMutex = Mutex()
    private val nativePixelFormat = DesktopVideoEngine.resolveNativeVideoPixelFormat()
    private val frameRing = VideoFrameRingBuffer()
    private val atomicFrameVersion = AtomicLong(0L)

    val currentFrame: SkiaImage?
        get() = frameRing.peekLatest()
    var frameVersion by mutableLongStateOf(0L)
        private set
    var hasFirstFrame by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(info.durationMs.coerceAtLeast(0L))
        private set
    var isMuted by mutableStateOf(false)
        private set
    var volume by mutableFloatStateOf(1.0f)
        private set
    var playbackSpeed by mutableFloatStateOf(1.0f)
        private set
    var isLooping by mutableStateOf(false)
        private set
    var playbackError by mutableStateOf<String?>(null)
        private set
    var isEnded by mutableStateOf(false)
        private set

    @Volatile
    private var precisePositionMs: Long = 0L

    @Volatile
    private var qualityTier = PlaybackQualityTier()

    @Volatile
    private var lastVideoResyncRealMs: Double = -RESYNC_COOLDOWN_MS

    private val activeVideoProcess = AtomicReference<Process?>(null)
    private val activeAudioProcess = AtomicReference<Process?>(null)
    private val activeAudioLine = AtomicReference<SourceDataLine?>(null)

    private var videoReaderJob: Job? = null
    private var videoJob: Job? = null
    private var audioJob: Job? = null

    private val bufferingStateLock = Any()
    private var bufferingDelayJob: Job? = null
    private var activeBufferingToken: AtomicBoolean? = null

    private val seekCoalescer = VideoSeekCoalescer()
    private val seekWorkerRunning = AtomicBoolean(false)
    @Volatile
    private var resumePlayAfterScrub: Boolean? = null

    private val generation = AtomicLong(0L)
    private val videoGeneration = AtomicLong(0L)

    @Volatile
    private var released = false

    private fun clampSeekTargetMs(targetMs: Long): Long =
        if (durationMs > 0L) targetMs.coerceIn(0L, durationMs) else targetMs.coerceAtLeast(0L)

    private fun setBufferingStateSafely(value: Boolean) {
        repeat(4) { attempt ->
            val applied = runCatching {
                Snapshot.withMutableSnapshot {
                    isBuffering = value
                }
            }.isSuccess
            if (applied) return
            if (attempt == 3) {
                runCatching {
                    isBuffering = value
                    Snapshot.sendApplyNotifications()
                }
            }
        }
    }

    private fun clearBufferingSpinner() {
        val jobToCancel: Job?
        synchronized(bufferingStateLock) {
            activeBufferingToken?.set(false)
            activeBufferingToken = null
            jobToCancel = bufferingDelayJob
            bufferingDelayJob = null
            setBufferingStateSafely(false)
        }
        jobToCancel?.cancel()
    }

    private fun preemptActiveProcessesAsync() {
        val oldVideo = activeVideoProcess.getAndSet(null)
        val oldAudio = activeAudioProcess.getAndSet(null)
        val oldLine = activeAudioLine.getAndSet(null)
        if (oldVideo != null || oldAudio != null || oldLine != null) {
            scope.launch {
                runCatching { oldVideo?.destroyForcibly() }
                runCatching { oldAudio?.destroyForcibly() }
                if (oldLine != null) {
                    runCatching {
                        oldLine.stop()
                        oldLine.flush()
                        oldLine.close()
                    }
                }
            }
        }
    }

    fun start(autoPlay: Boolean = true) {
        scope.launch {
            controlMutex.withLock {
                if (released) return@withLock
                if (autoPlay) {
                    startPipelineLocked(startMs = 0L, delayBufferingSpinner = false)
                } else {
                    val myGen = generation.incrementAndGet()
                    renderSingleFrameLocked(targetMs = 0L, expectedGen = myGen)
                }
            }
        }
    }

    fun play() {
        seekCoalescer.clear()
        resumePlayAfterScrub = null
        scope.launch {
            controlMutex.withLock {
                if (released || isPlaying) return@withLock
                val resumeMs = if (isEnded) 0L else precisePositionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
                startPipelineLocked(resumeMs, delayBufferingSpinner = hasFirstFrame)
            }
        }
    }

    fun pause() {
        seekCoalescer.clear()
        resumePlayAfterScrub = null
        scope.launch {
            controlMutex.withLock {
                if (released) return@withLock
                stopPipelineLocked()
                positionMs = precisePositionMs
                isPlaying = false
                clearBufferingSpinner()
            }
        }
    }

    fun togglePlayPause() {
        if (isPlaying) pause() else play()
    }

    /**
     * Video-only throttled preview seek while dragging the progress bar.
     * Preempts any superseded preview ffmpeg off the UI thread and pauses audio cleanly until [seekTo]
     * commits the final position on drag end.
     */
    fun scrubPreviewTo(targetMs: Long) {
        if (released) return
        val clamped = clampSeekTargetMs(targetMs)
        precisePositionMs = clamped
        positionMs = clamped
        isEnded = false
        if (resumePlayAfterScrub == null) {
            resumePlayAfterScrub = isPlaying
        }
        seekCoalescer.submit(targetMs = clamped, previewOnly = true)
        generation.incrementAndGet()
        videoGeneration.incrementAndGet()
        preemptActiveProcessesAsync()
        scheduleCoalescedSeekWorker()
    }

    fun seekTo(targetMs: Long) {
        if (released) return
        val clamped = clampSeekTargetMs(targetMs)
        precisePositionMs = clamped
        positionMs = clamped
        isEnded = false
        seekCoalescer.submit(targetMs = clamped, previewOnly = false)
        generation.incrementAndGet()
        videoGeneration.incrementAndGet()
        preemptActiveProcessesAsync()
        scheduleCoalescedSeekWorker()
    }

    private fun scheduleCoalescedSeekWorker() {
        if (released || !seekWorkerRunning.compareAndSet(false, true)) return
        scope.launch {
            try {
                while (!released) {
                    val req = seekCoalescer.awaitNextReady { released } ?: break
                    controlMutex.withLock {
                        if (released || seekCoalescer.hasPending()) return@withLock
                        val clamped = clampSeekTargetMs(req.targetMs)
                        precisePositionMs = clamped
                        positionMs = clamped
                        isEnded = false
                        if (req.previewOnly) {
                            if (resumePlayAfterScrub == null) {
                                resumePlayAfterScrub = isPlaying
                            }
                            stopPipelineLocked()
                            val myGen = generation.get()
                            isPlaying = false
                            clearBufferingSpinner()
                            renderSingleFrameLocked(targetMs = clamped, expectedGen = myGen)
                        } else {
                            val shouldPlay = resumePlayAfterScrub?.also { resumePlayAfterScrub = null } ?: isPlaying
                            if (shouldPlay) {
                                startPipelineLocked(clamped, delayBufferingSpinner = true)
                            } else {
                                stopPipelineLocked()
                                val myGen = generation.get()
                                clearBufferingSpinner()
                                renderSingleFrameLocked(targetMs = clamped, expectedGen = myGen)
                            }
                        }
                    }
                }
            } finally {
                seekWorkerRunning.set(false)
                if (!released && seekCoalescer.hasPending()) {
                    scheduleCoalescedSeekWorker()
                }
            }
        }
    }

    fun updateMuted(muted: Boolean) {
        isMuted = muted
    }

    fun updateVolume(newVolume: Float) {
        val clamped = newVolume.coerceIn(0f, 1f)
        volume = clamped
        if (clamped > 0f && isMuted) {
            isMuted = false
        }
    }

    fun updatePlaybackSpeed(newSpeed: Float) {
        val clamped = newSpeed.coerceIn(0.25f, 4.0f)
        if (abs(clamped - playbackSpeed) < 0.01f) return
        playbackSpeed = clamped
        scope.launch {
            controlMutex.withLock {
                if (released) return@withLock
                if (isPlaying) {
                    startPipelineLocked(precisePositionMs, delayBufferingSpinner = true)
                }
            }
        }
    }

    fun updateLooping(loop: Boolean) {
        isLooping = loop
    }

    fun drawCurrentFrame(
        skiaCanvas: SkiaCanvas,
        dstWidth: Float,
        dstHeight: Float,
    ): Boolean = frameRing.drawCurrentOnUiThread(skiaCanvas, dstWidth, dstHeight)

    internal fun liveFrameSlotCountForTest(): Int = frameRing.liveSlotCount()

    private fun publishFrameStateSafely(
        version: Long,
        newPositionMs: Long? = null,
        clearFirstFrame: Boolean = false,
    ) {
        repeat(4) { attempt ->
            val applied = runCatching {
                Snapshot.withMutableSnapshot {
                    if (clearFirstFrame) {
                        hasFirstFrame = false
                        frameVersion = 0L
                    } else if (!released) {
                        if (!hasFirstFrame) {
                            hasFirstFrame = true
                        }
                        if (version > frameVersion) {
                            frameVersion = version
                        }
                        if (newPositionMs != null) {
                            positionMs = newPositionMs
                        }
                    }
                }
            }.isSuccess
            if (applied) return
            if (attempt == 3) {
                runCatching {
                    if (clearFirstFrame) {
                        hasFirstFrame = false
                        frameVersion = 0L
                    } else if (!released) {
                        if (!hasFirstFrame) {
                            hasFirstFrame = true
                        }
                        if (version > frameVersion) {
                            frameVersion = version
                        }
                        if (newPositionMs != null) {
                            positionMs = newPositionMs
                        }
                    }
                    Snapshot.sendApplyNotifications()
                }
            }
        }
    }

    fun release() {
        released = true
        seekCoalescer.clear()
        resumePlayAfterScrub = null
        generation.incrementAndGet()
        videoGeneration.incrementAndGet()
        clearBufferingSpinner()
        destroyProcessesSync()
        videoReaderJob?.cancel()
        videoJob?.cancel()
        audioJob?.cancel()
        videoReaderJob = null
        videoJob = null
        audioJob = null
        frameRing.release()
        atomicFrameVersion.set(0L)
        publishFrameStateSafely(version = 0L, clearFirstFrame = true)
        scope.cancel()
    }

    private suspend fun stopPipelineLocked() {
        generation.incrementAndGet()
        videoGeneration.incrementAndGet()
        clearBufferingSpinner()
        destroyProcessesSync()
        val currentJob = coroutineContext[Job]
        val vrJob = videoReaderJob
        val vJob = videoJob
        val aJob = audioJob
        videoReaderJob = null
        videoJob = null
        audioJob = null
        if (vrJob != null && vrJob !== currentJob) {
            runCatching { vrJob.cancelAndJoin() }
        }
        if (vJob != null && vJob !== currentJob) {
            runCatching { vJob.cancelAndJoin() }
        }
        if (aJob != null && aJob !== currentJob) {
            runCatching { aJob.cancelAndJoin() }
        }
    }

    private suspend fun stopVideoOnlyLocked() {
        videoGeneration.incrementAndGet()
        destroyVideoProcessSync()
        val currentJob = coroutineContext[Job]
        val vrJob = videoReaderJob
        val vJob = videoJob
        videoReaderJob = null
        videoJob = null
        if (vrJob != null && vrJob !== currentJob) {
            runCatching { vrJob.cancelAndJoin() }
        }
        if (vJob != null && vJob !== currentJob) {
            runCatching { vJob.cancelAndJoin() }
        }
    }

    private fun destroyVideoProcessSync() {
        activeVideoProcess.getAndSet(null)?.let { proc ->
            runCatching { proc.destroyForcibly() }
        }
    }

    private fun destroyProcessesSync() {
        destroyVideoProcessSync()
        activeAudioProcess.getAndSet(null)?.let { proc ->
            runCatching { proc.destroyForcibly() }
        }
        activeAudioLine.getAndSet(null)?.let { line ->
            runCatching {
                line.stop()
                line.flush()
                line.close()
            }
        }
    }

    private fun renderSingleFrameLocked(targetMs: Long, expectedGen: Long) {
        if (released || generation.get() != expectedGen || seekCoalescer.hasPending()) return
        val ffmpeg = DesktopVideoEngine.findExecutable("ffmpeg") ?: run {
            playbackError = "未检测到 ffmpeg，无法在内置查看器播放"
            return
        }
        val (rw, rh) = DesktopVideoEngine.computePlaybackDimensions(info.width, info.height)
        val (pixFmt, colorType) = nativePixelFormat
        val seekSec = String.format(Locale.US, "%.3f", targetMs.coerceAtLeast(0L) / 1000.0)
        val cmd = listOf(
            ffmpeg,
            "-y",
            "-nostdin",
            "-nostats",
            "-loglevel", "error",
            "-ss", seekSec,
            "-i", file.absolutePath,
            "-frames:v", "1",
            "-vf", "scale=$rw:$rh:flags=bilinear",
            "-an",
            "-f", "rawvideo",
            "-pix_fmt", pixFmt,
            "pipe:1",
        )
        var proc: Process? = null
        try {
            if (released || generation.get() != expectedGen || seekCoalescer.hasPending()) return
            val p = ProcessBuilder(cmd)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            proc = p
            activeVideoProcess.set(p)
            if (released || generation.get() != expectedGen || seekCoalescer.hasPending()) return
            val frameBuf = ByteArray(rw * rh * 4)
            val ok = readFully(p.inputStream, frameBuf)
            if (!ok || released || generation.get() != expectedGen || seekCoalescer.hasPending()) return
            p.waitFor(4, TimeUnit.SECONDS)
            if (!released && generation.get() == expectedGen && !seekCoalescer.hasPending()) {
                val imageInfo = ImageInfo(rw, rh, colorType, ColorAlphaType.OPAQUE)
                val frameImg = DesktopVideoEngine.createFrameSkiaImage(imageInfo, frameBuf, rw * 4)
                if (frameRing.publishFromDecoder(frameImg)) {
                    val ver = atomicFrameVersion.incrementAndGet()
                    publishFrameStateSafely(version = ver)
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { proc?.destroyForcibly() }
            if (proc != null) {
                activeVideoProcess.compareAndSet(proc, null)
            }
        }
    }

    private suspend fun startPipelineLocked(
        startMs: Long,
        delayBufferingSpinner: Boolean = false,
    ) {
        stopPipelineLocked()
        val ffmpeg = DesktopVideoEngine.findExecutable("ffmpeg")
        if (ffmpeg == null) {
            playbackError = "未检测到 ffmpeg，无法在内置查看器播放"
            isPlaying = false
            clearBufferingSpinner()
            return
        }

        val myGen = generation.incrementAndGet()
        val speed = playbackSpeed.coerceIn(0.25f, 4.0f)
        val seekSec = String.format(Locale.US, "%.3f", startMs.coerceAtLeast(0L) / 1000.0)

        playbackError = null
        isEnded = false
        isPlaying = true
        precisePositionMs = startMs
        positionMs = startMs
        lastVideoResyncRealMs = -RESYNC_COOLDOWN_MS

        val playbackClock = VideoPlaybackClock(sampleRateHz = AUDIO_SAMPLE_RATE_HZ.toDouble())
        val firstVideoFrameReady = CompletableDeferred<Unit>()
        val audioPlaybackReady = CompletableDeferred<Unit>()
        val audioRunning = AtomicBoolean(false)
        val audioLineRef = AtomicReference<SourceDataLine?>(null)
        var hasActiveAudio = false

        // During seeks while a previous frame is already visible, delay showing the buffering spinner
        // by 250ms so normal seeks keep the preserved frame clean without flashing a spinner.
        // Serialized under bufferingStateLock so delayed wakeup can never overwrite clearBufferingSpinner().
        val myBufferingToken = AtomicBoolean(true)
        val prevDelayJob: Job?
        val deferSpinner = delayBufferingSpinner && hasFirstFrame
        synchronized(bufferingStateLock) {
            activeBufferingToken?.set(false)
            activeBufferingToken = myBufferingToken
            prevDelayJob = bufferingDelayJob
            bufferingDelayJob = null
            setBufferingStateSafely(!deferSpinner)
        }
        prevDelayJob?.cancel()
        if (deferSpinner) {
            val launchedDelayJob = scope.launch {
                delay(SEEK_BUFFERING_SPINNER_DELAY_MS)
                synchronized(bufferingStateLock) {
                    if (myBufferingToken.get() &&
                        !released &&
                        generation.get() == myGen &&
                        isPlaying &&
                        !firstVideoFrameReady.isCompleted
                    ) {
                        setBufferingStateSafely(true)
                    }
                }
            }
            val cancelImmediately = synchronized(bufferingStateLock) {
                if (activeBufferingToken === myBufferingToken && myBufferingToken.get()) {
                    bufferingDelayJob = launchedDelayJob
                    false
                } else {
                    true
                }
            }
            if (cancelImmediately) {
                launchedDelayJob.cancel()
            }
        }

        if (info.hasAudio) {
            val atempo = DesktopVideoEngine.clampAtempoFilter(speed)
            val audioCmd = listOf(
                ffmpeg,
                "-y",
                "-nostdin",
                "-nostats",
                "-loglevel", "error",
                "-ss", seekSec,
                "-i", file.absolutePath,
                "-vn",
                "-af", atempo,
                "-f", "s16le",
                "-ac", "2",
                "-ar", AUDIO_SAMPLE_RATE_HZ.toString(),
                "pipe:1",
            )
            val audioProc = runCatching {
                ProcessBuilder(audioCmd)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
            }.getOrNull()
            if (audioProc != null) {
                activeAudioProcess.set(audioProc)
                val launchedAudioJob = scope.launch {
                    streamAudioProcess(
                        audioProc = audioProc,
                        expectedGen = myGen,
                        firstVideoFrameReady = firstVideoFrameReady,
                        audioPlaybackReady = audioPlaybackReady,
                        audioRunning = audioRunning,
                        audioLineRef = audioLineRef,
                    )
                }
                audioJob = launchedAudioJob
                if (released || generation.get() != myGen || !scope.isActive) {
                    launchedAudioJob.cancel()
                    if (audioJob === launchedAudioJob) audioJob = null
                    runCatching { audioProc.destroyForcibly() }
                    activeAudioProcess.compareAndSet(audioProc, null)
                    audioPlaybackReady.complete(Unit)
                    return
                }
                hasActiveAudio = true
            } else {
                audioPlaybackReady.complete(Unit)
            }
        } else {
            audioPlaybackReady.complete(Unit)
        }

        val started = launchVideoStreamLocked(
            ffmpeg = ffmpeg,
            myGen = myGen,
            pipelineStartMs = startMs,
            videoStreamStartMediaMs = startMs.toDouble(),
            speed = speed,
            tier = qualityTier,
            isResync = false,
            playbackClock = playbackClock,
            hasActiveAudio = hasActiveAudio,
            firstVideoFrameReady = firstVideoFrameReady,
            audioPlaybackReady = audioPlaybackReady,
            audioRunning = audioRunning,
            audioLineRef = audioLineRef,
        )
        if (!started) {
            firstVideoFrameReady.complete(Unit)
            clearBufferingSpinner()
            destroyProcessesSync()
            audioJob?.cancel()
            audioJob = null
        }
    }

    private fun launchVideoStreamLocked(
        ffmpeg: String,
        myGen: Long,
        pipelineStartMs: Long,
        videoStreamStartMediaMs: Double,
        speed: Float,
        tier: PlaybackQualityTier,
        isResync: Boolean,
        playbackClock: VideoPlaybackClock,
        hasActiveAudio: Boolean,
        firstVideoFrameReady: CompletableDeferred<Unit>,
        audioPlaybackReady: CompletableDeferred<Unit>,
        audioRunning: AtomicBoolean,
        audioLineRef: AtomicReference<SourceDataLine?>,
    ): Boolean {
        val myVideoGen = videoGeneration.incrementAndGet()
        val (rw, rh) = DesktopVideoEngine.computePlaybackDimensions(info.width, info.height, tier.maxEdgePx)
        val effectiveMediaFps = DesktopVideoEngine.computeEffectivePlaybackFps(
            sourceFps = info.fps,
            speed = speed,
            maxDisplayFps = tier.maxDisplayFps,
        )
        val (pixFmt, colorType) = nativePixelFormat
        val seekSec = String.format(Locale.US, "%.3f", videoStreamStartMediaMs.coerceAtLeast(0.0) / 1000.0)
        val videoCmd = listOf(
            ffmpeg,
            "-y",
            "-nostdin",
            "-nostats",
            "-loglevel", "error",
            "-ss", seekSec,
            "-i", file.absolutePath,
            "-vf", String.format(Locale.US, "fps=%.3f,scale=%d:%d:flags=bilinear", effectiveMediaFps, rw, rh),
            "-an",
            "-f", "rawvideo",
            "-pix_fmt", pixFmt,
            "pipe:1",
        )
        val videoProc = runCatching {
            ProcessBuilder(videoCmd)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }.getOrElse { err ->
            if (!isResync) {
                playbackError = err.message ?: "启动视频解码失败"
                isPlaying = false
                clearBufferingSpinner()
            }
            return false
        }
        if (released || generation.get() != myGen || videoGeneration.get() != myVideoGen || !scope.isActive) {
            runCatching { videoProc.destroyForcibly() }
            return false
        }
        activeVideoProcess.set(videoProc)

        val frameSize = rw * rh * 4
        val rowBytes = rw * 4
        val imageInfo = ImageInfo(rw, rh, colorType, ColorAlphaType.OPAQUE)
        val freeBuffers = Channel<ByteArray>(FRAME_BUFFER_POOL_SIZE)
        repeat(FRAME_BUFFER_POOL_SIZE) {
            freeBuffers.trySend(ByteArray(frameSize))
        }
        val readyFrames = Channel<DecodedVideoFrame>(FRAME_BUFFER_POOL_SIZE)
        val decodedFramesCount = AtomicLong(0L)
        val queuedFrameCount = AtomicInteger(0)

        val readerJob = scope.launch {
            var frameIndex = 0L
            var reachedCleanEof = false
            try {
                videoProc.inputStream.use { stream ->
                    while (isActive && generation.get() == myGen && videoGeneration.get() == myVideoGen && !released) {
                        val buf = freeBuffers.receive()
                        if (!readFully(stream, buf)) {
                            freeBuffers.trySend(buf)
                            reachedCleanEof = true
                            break
                        }
                        val mediaOffsetMs = (frameIndex.toDouble() * 1000.0) / effectiveMediaFps
                        decodedFramesCount.incrementAndGet()
                        queuedFrameCount.incrementAndGet()
                        try {
                            readyFrames.send(DecodedVideoFrame(frameIndex, mediaOffsetMs, buf))
                        } catch (t: Throwable) {
                            queuedFrameCount.decrementAndGet()
                            throw t
                        }
                        frameIndex++
                    }
                }
            } catch (_: Throwable) {
            } finally {
                readyFrames.close()
                val aborted = !reachedCleanEof || !isActive || generation.get() != myGen || videoGeneration.get() != myVideoGen || released
                if (aborted) {
                    runCatching { videoProc.destroyForcibly() }
                }
            }
        }
        videoReaderJob = readerJob

        val launchedVideoJob = scope.launch {
            val pacer = VideoFramePacer(effectiveMediaFps = effectiveMediaFps, speed = speed)
            var lastPublishedPosMs = Long.MIN_VALUE
            var requestedFallback = false

            fun currentAudioFrames(): Long? {
                val line = audioLineRef.get() ?: return null
                return runCatching { if (line.isOpen) line.longFramePosition else null }.getOrNull()
            }

            fun sampleClockRealMs(): Double = playbackClock.currentRealMs(
                nowNanos = System.nanoTime(),
                audioFramesPlayed = currentAudioFrames(),
                audioActive = audioRunning.get(),
            )

            fun canTriggerFallback(clockRealMs: Double): Boolean {
                if (!pacer.shouldFallbackAndResync) return false
                if (clockRealMs - lastVideoResyncRealMs < RESYNC_COOLDOWN_MS) return false
                if (durationMs > 0L) {
                    val estMediaMs = pipelineStartMs.toDouble() + clockRealMs * speed.toDouble()
                    if (estMediaMs >= (durationMs - 250L).coerceAtLeast(0L).toDouble()) return false
                }
                return true
            }

            try {
                for (frame in readyFrames) {
                    queuedFrameCount.decrementAndGet()
                    var current: DecodedVideoFrame = frame
                    var pixelsReturned = false
                    try {
                        if (!isActive || generation.get() != myGen || videoGeneration.get() != myVideoGen || released) break

                        if (current.frameIndex == 0L && !isResync) {
                            firstVideoFrameReady.complete(Unit)
                            if (hasActiveAudio) {
                                withTimeoutOrNull(AUDIO_START_SYNC_TIMEOUT_MS) {
                                    audioPlaybackReady.await()
                                }
                            }
                            if (!isActive || generation.get() != myGen || videoGeneration.get() != myVideoGen || released) break
                            playbackClock.start(System.nanoTime())
                            clearBufferingSpinner()
                        }

                        var frameMediaMs = videoStreamStartMediaMs + current.mediaOffsetMs
                        var expectedRealMs = (frameMediaMs - pipelineStartMs.toDouble()) / speed.toDouble()
                        var clockRealMs = sampleClockRealMs()
                        var decision = pacer.evaluate(
                            frameIndex = current.frameIndex,
                            expectedRealMs = expectedRealMs,
                            clockRealMs = clockRealMs,
                            hasNewerQueuedFrame = queuedFrameCount.get() > 0,
                        )

                        // Drop stale frames before allocating or uploading Skia bitmaps so 60fps stays in sync.
                        while (decision is FramePacingDecision.Drop) {
                            if (canTriggerFallback(clockRealMs)) {
                                requestedFallback = true
                                break
                            }
                            val nextQueued = readyFrames.tryReceive().getOrNull() ?: break
                            queuedFrameCount.decrementAndGet()
                            freeBuffers.trySend(current.pixels)
                            current = nextQueued
                            frameMediaMs = videoStreamStartMediaMs + current.mediaOffsetMs
                            expectedRealMs = (frameMediaMs - pipelineStartMs.toDouble()) / speed.toDouble()
                            clockRealMs = sampleClockRealMs()
                            decision = pacer.evaluate(
                                frameIndex = current.frameIndex,
                                expectedRealMs = expectedRealMs,
                                clockRealMs = clockRealMs,
                                hasNewerQueuedFrame = queuedFrameCount.get() > 0,
                            )
                        }

                        if (requestedFallback) break
                        if (decision is FramePacingDecision.Drop) {
                            continue
                        }

                        if (decision is FramePacingDecision.WaitThenRender) {
                            awaitPresentationTime(
                                expectedRealMs = expectedRealMs,
                                playbackClock = playbackClock,
                                audioFramesProvider = { currentAudioFrames() },
                                isAudioActive = { audioRunning.get() },
                                myGen = myGen,
                                myVideoGen = myVideoGen,
                            )
                        }

                        if (!isActive || generation.get() != myGen || videoGeneration.get() != myVideoGen || released) break

                        val img = DesktopVideoEngine.createFrameSkiaImage(imageInfo, current.pixels, rowBytes)
                        // Return raw pixel buffer to the pool immediately after makeRaster copies it.
                        freeBuffers.trySend(current.pixels)
                        pixelsReturned = true
                        if (!frameRing.publishFromDecoder(img)) break
                        val mediaPos = frameMediaMs.roundToLong().coerceAtLeast(0L)
                        val clampedPos = if (durationMs > 0L) mediaPos.coerceAtMost(durationMs) else mediaPos
                        precisePositionMs = clampedPos
                        val shouldPublishPos = current.frameIndex == 0L ||
                            abs(clampedPos - lastPublishedPosMs) >= POSITION_PUBLISH_INTERVAL_MS
                        val ver = atomicFrameVersion.incrementAndGet()
                        publishFrameStateSafely(
                            version = ver,
                            newPositionMs = if (shouldPublishPos) clampedPos else null,
                        )
                        if (shouldPublishPos) {
                            lastPublishedPosMs = clampedPos
                        }

                        if (canTriggerFallback(sampleClockRealMs())) {
                            requestedFallback = true
                            break
                        }
                    } finally {
                        if (!pixelsReturned) {
                            freeBuffers.trySend(current.pixels)
                        }
                    }
                }

                if (requestedFallback && generation.get() == myGen && videoGeneration.get() == myVideoGen && !released) {
                    val currentRealMs = sampleClockRealMs()
                    val resumeMediaMs = (pipelineStartMs.toDouble() + currentRealMs * speed.toDouble())
                        .coerceAtLeast(0.0)
                        .let { if (durationMs > 0L) it.coerceAtMost((durationMs - 100L).coerceAtLeast(0L).toDouble()) else it }
                    lastVideoResyncRealMs = currentRealMs
                    val nextTier = tier.nextFallbackOrNull(info.fps, speed, info.width, info.height) ?: tier
                    qualityTier = nextTier
                    scope.launch {
                        controlMutex.withLock {
                            if (generation.get() == myGen && videoGeneration.get() == myVideoGen && !released && isPlaying) {
                                stopVideoOnlyLocked()
                                launchVideoStreamLocked(
                                    ffmpeg = ffmpeg,
                                    myGen = myGen,
                                    pipelineStartMs = pipelineStartMs,
                                    videoStreamStartMediaMs = resumeMediaMs,
                                    speed = speed,
                                    tier = nextTier,
                                    isResync = true,
                                    playbackClock = playbackClock,
                                    hasActiveAudio = hasActiveAudio,
                                    firstVideoFrameReady = firstVideoFrameReady,
                                    audioPlaybackReady = audioPlaybackReady,
                                    audioRunning = audioRunning,
                                    audioLineRef = audioLineRef,
                                )
                            }
                        }
                    }
                    return@launch
                }

                runCatching { readerJob.join() }
                val exit = runCatching {
                    if (videoProc.waitFor(2, TimeUnit.SECONDS)) videoProc.exitValue() else 0
                }.getOrDefault(0)
                if (generation.get() == myGen && videoGeneration.get() == myVideoGen && !released) {
                    if (decodedFramesCount.get() == 0L && exit != 0 && !isResync) {
                        destroyProcessesSync()
                        playbackError = "视频解码失败 (exit=$exit)"
                        isPlaying = false
                        clearBufferingSpinner()
                    } else if (isLooping) {
                        scope.launch {
                            controlMutex.withLock {
                                if (generation.get() == myGen && !released && isPlaying) {
                                    startPipelineLocked(0L, delayBufferingSpinner = true)
                                }
                            }
                        }
                    } else {
                        destroyProcessesSync()
                        if (durationMs > 0L) {
                            precisePositionMs = durationMs
                            positionMs = durationMs
                        } else {
                            positionMs = precisePositionMs
                        }
                        isPlaying = false
                        clearBufferingSpinner()
                        isEnded = true
                    }
                }
            } catch (_: Throwable) {
                if (generation.get() == myGen && videoGeneration.get() == myVideoGen && !released) {
                    clearBufferingSpinner()
                }
            } finally {
                firstVideoFrameReady.complete(Unit)
                readerJob.cancel()
                readyFrames.close()
                freeBuffers.close()
                runCatching { videoProc.destroyForcibly() }
                activeVideoProcess.compareAndSet(videoProc, null)
            }
        }
        videoJob = launchedVideoJob
        if (released || generation.get() != myGen || videoGeneration.get() != myVideoGen || !scope.isActive) {
            readerJob.cancel()
            launchedVideoJob.cancel()
            if (videoReaderJob === readerJob) videoReaderJob = null
            if (videoJob === launchedVideoJob) videoJob = null
            readyFrames.close()
            freeBuffers.close()
            firstVideoFrameReady.complete(Unit)
            runCatching { videoProc.destroyForcibly() }
            activeVideoProcess.compareAndSet(videoProc, null)
            return false
        }
        return true
    }

    private suspend fun awaitPresentationTime(
        expectedRealMs: Double,
        playbackClock: VideoPlaybackClock,
        audioFramesProvider: () -> Long?,
        isAudioActive: () -> Boolean,
        myGen: Long,
        myVideoGen: Long,
    ) {
        while (coroutineContext.isActive && generation.get() == myGen && videoGeneration.get() == myVideoGen && !released) {
            val nowRealMs = playbackClock.currentRealMs(
                nowNanos = System.nanoTime(),
                audioFramesPlayed = audioFramesProvider(),
                audioActive = isAudioActive(),
            )
            val remainingMs = expectedRealMs - nowRealMs
            if (remainingMs <= 0.5) break
            if (remainingMs > 3.0) {
                val coarseSleepMs = (remainingMs - 2.0).toLong().coerceIn(1L, 100L)
                delay(coarseSleepMs)
            } else {
                val parkNanos = ((remainingMs - 0.25) * 1_000_000.0).toLong().coerceIn(100_000L, 1_500_000L)
                LockSupport.parkNanos(parkNanos)
            }
        }
    }

    private suspend fun streamAudioProcess(
        audioProc: Process,
        expectedGen: Long,
        firstVideoFrameReady: CompletableDeferred<Unit>,
        audioPlaybackReady: CompletableDeferred<Unit>,
        audioRunning: AtomicBoolean,
        audioLineRef: AtomicReference<SourceDataLine?>,
    ) {
        val audioFormat = AudioFormat(AUDIO_SAMPLE_RATE_HZ.toFloat(), 16, 2, true, false)
        val lineInfo = DataLine.Info(SourceDataLine::class.java, audioFormat)
        val line = runCatching {
            (AudioSystem.getLine(lineInfo) as SourceDataLine).apply {
                open(audioFormat, AUDIO_LINE_BUFFER_BYTES)
            }
        }.getOrNull() ?: run {
            audioPlaybackReady.complete(Unit)
            runCatching { audioProc.destroyForcibly() }
            return
        }
        if (!coroutineContext.isActive || generation.get() != expectedGen || released) {
            audioPlaybackReady.complete(Unit)
            runCatching { line.close() }
            runCatching { audioProc.destroyForcibly() }
            return
        }
        activeAudioLine.set(line)
        audioLineRef.set(line)

        val frameSize = audioFormat.frameSize.coerceAtLeast(1)
        val aligner = PcmFrameAligner(frameSize)
        val rawBuffer = ByteArray(4096)
        val alignedBuffer = ByteArray(rawBuffer.size + frameSize)

        fun applyGainAndWrite(alignedBytes: Int) {
            val gain = if (isMuted) 0f else volume.coerceIn(0f, 1f)
            if (gain <= 0.001f) {
                alignedBuffer.fill(0, 0, alignedBytes)
            } else if (gain < 0.999f) {
                scalePcm16LeInPlace(alignedBuffer, alignedBytes, gain)
            }
            line.write(alignedBuffer, 0, alignedBytes)
        }

        try {
            audioProc.inputStream.use { input ->
                // Prefetch the first aligned audio chunk in parallel with video frame 0 decoding.
                var firstChunkBytes = 0
                while (coroutineContext.isActive && generation.get() == expectedGen && !released) {
                    val read = input.read(rawBuffer)
                    if (read < 0) {
                        firstChunkBytes = -1
                        break
                    }
                    if (read == 0) continue
                    val aligned = aligner.alignInto(rawBuffer, read, alignedBuffer)
                    if (aligned > 0) {
                        firstChunkBytes = aligned
                        break
                    }
                }

                audioPlaybackReady.complete(Unit)
                if (firstChunkBytes <= 0 || !coroutineContext.isActive || generation.get() != expectedGen || released) {
                    return
                }

                withTimeoutOrNull(VIDEO_START_SYNC_TIMEOUT_MS) {
                    firstVideoFrameReady.await()
                }
                if (!coroutineContext.isActive || generation.get() != expectedGen || released) {
                    return
                }

                line.start()
                audioRunning.set(true)
                applyGainAndWrite(firstChunkBytes)

                while (coroutineContext.isActive && generation.get() == expectedGen && !released) {
                    val read = input.read(rawBuffer)
                    if (read < 0) break
                    if (read == 0) continue
                    val alignedBytes = aligner.alignInto(rawBuffer, read, alignedBuffer)
                    if (alignedBytes <= 0) continue
                    applyGainAndWrite(alignedBytes)
                }
            }
            if (coroutineContext.isActive && generation.get() == expectedGen && !released) {
                line.drain()
            }
        } catch (_: Throwable) {
        } finally {
            audioRunning.set(false)
            audioLineRef.compareAndSet(line, null)
            audioPlaybackReady.complete(Unit)
            runCatching {
                line.stop()
                line.flush()
                line.close()
            }
            activeAudioLine.compareAndSet(line, null)
            runCatching { audioProc.destroyForcibly() }
            activeAudioProcess.compareAndSet(audioProc, null)
        }
    }

    private fun scalePcm16LeInPlace(buf: ByteArray, length: Int, gain: Float) {
        var i = 0
        while (i + 1 < length) {
            val lo = buf[i].toInt() and 0xFF
            val hi = buf[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val scaled = (sample * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buf[i] = (scaled and 0xFF).toByte()
            buf[i + 1] = ((scaled ushr 8) and 0xFF).toByte()
            i += 2
        }
    }

    private fun readFully(input: InputStream, dst: ByteArray): Boolean {
        var offset = 0
        while (offset < dst.size) {
            val read = input.read(dst, offset, dst.size - offset)
            if (read < 0) return false
            offset += read
        }
        return true
    }

    companion object {
        private const val AUDIO_SAMPLE_RATE_HZ = 48_000
        private const val AUDIO_LINE_BUFFER_BYTES = 19_200
        internal const val FRAME_BUFFER_POOL_SIZE = 4
        internal const val SEEK_BUFFERING_SPINNER_DELAY_MS = 250L
        private const val POSITION_PUBLISH_INTERVAL_MS = 80L
        private const val AUDIO_START_SYNC_TIMEOUT_MS = 600L
        private const val VIDEO_START_SYNC_TIMEOUT_MS = 1_500L
        private const val RESYNC_COOLDOWN_MS = 2_500.0
    }
}

internal class PcmFrameAligner(private val frameSize: Int) {
    init {
        require(frameSize > 0) { "frameSize must be positive: $frameSize" }
    }

    private val carry = ByteArray(frameSize)
    private var carryLen = 0

    fun alignInto(src: ByteArray, bytesRead: Int, output: ByteArray): Int {
        if (bytesRead <= 0) return 0
        if (carryLen > 0) {
            System.arraycopy(carry, 0, output, 0, carryLen)
        }
        System.arraycopy(src, 0, output, carryLen, bytesRead)
        val total = carryLen + bytesRead
        val aligned = (total / frameSize) * frameSize
        val rem = total - aligned
        if (rem > 0) {
            System.arraycopy(output, aligned, carry, 0, rem)
        }
        carryLen = rem
        return aligned
    }
}
