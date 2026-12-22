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
import androidx.compose.ui.graphics.toComposeImageBitmap
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Image as SkiaImage
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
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

    private const val NEGATIVE_RETRY_MS = 30_000L
    private const val MAX_PLAYBACK_EDGE_PX = 1280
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
                if (rawW == 0 || rawH == 0) {
                    val body = vm.groupValues[1]
                    val dm = dimRegex.find(body)
                    if (dm != null) {
                        rawW = dm.groupValues[1].toIntOrNull() ?: 0
                        rawH = dm.groupValues[2].toIntOrNull() ?: 0
                    }
                    fps = fpsRegex.find(body)?.groupValues?.get(1)?.toDoubleOrNull()
                    inVideoStreamSection = true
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
        var hasAudio = false
        for (i in 0 until streams.length()) {
            val stream = streams.optJSONObject(i) ?: continue
            when (stream.optString("codec_type").lowercase(Locale.US)) {
                "video" -> if (videoStream == null) videoStream = stream
                "audio" -> hasAudio = true
            }
        }
        val vs = videoStream ?: return null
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
        val fps = parseFrameRate(vs.optString("avg_frame_rate"))
            ?: parseFrameRate(vs.optString("r_frame_rate"))
            ?: 30.0

        DesktopVideoInfo(
            width = width,
            height = height,
            durationMs = durationMs,
            fps = fps.coerceIn(1.0, 120.0),
            hasAudio = hasAudio,
            fileSizeBytes = sizeBytes,
        )
    }.getOrNull()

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

    internal fun computePlaybackDimensions(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 640 to 360
        val longSide = maxOf(width, height)
        val scale = if (longSide > MAX_PLAYBACK_EDGE_PX) {
            MAX_PLAYBACK_EDGE_PX.toDouble() / longSide.toDouble()
        } else {
            1.0
        }
        val tw = ((width * scale).roundToInt() and 0x7FFFFFFE).coerceAtLeast(2)
        val th = ((height * scale).roundToInt() and 0x7FFFFFFE).coerceAtLeast(2)
        return tw to th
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
    private const val MAX_MEM_ENTRIES = 48
    private const val NEGATIVE_RETRY_MS = 30_000L

    private val lock = Any()
    private val memoryCache = object : LinkedHashMap<String, DesktopVideoPosterResult>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DesktopVideoPosterResult>?): Boolean =
            size > MAX_MEM_ENTRIES
    }
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<DesktopVideoPosterResult?>>()
    private val negativeExpiryMs = ConcurrentHashMap<String, Long>()
    private val remoteSemaphore = Semaphore(2)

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
        return synchronized(lock) { memoryCache[posterKey] }
    }

    suspend fun loadOrExtractPoster(
        mediaCache: MediaCacheManager?,
        roomId: Long,
        messageId: String,
        file: MessageFile,
        localFileOverride: File? = null,
        resolveUrl: (suspend () -> String?)? = null,
    ): DesktopVideoPosterResult? {
        val videoKey = if (localFileOverride != null) {
            MediaCacheKey.forUrl(localFileOverride.toURI().toString())
        } else {
            MediaCacheKey.forMessageFile(roomId, messageId, file)
        }
        val posterKey = MediaCacheKey.videoPosterKeyFor(videoKey)

        synchronized(lock) {
            memoryCache[posterKey]?.takeIf { it.posterFile.exists() }?.let { return it }
        }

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
                val cachedDiskPoster = mediaCache?.getCachedOriginalFile(posterKey, "", touchAccess = true)
                    ?.takeIf { it.exists() && it.length() > 0L }
                if (cachedDiskPoster != null) {
                    val bmp = decodePosterBitmap(cachedDiskPoster)
                    if (bmp != null) {
                        val existingMeta = MediaVisualMetaCache.get(videoKey, file.url)
                        val w = existingMeta?.width ?: file.width?.takeIf { it > 0 } ?: bmp.width
                        val h = existingMeta?.height ?: file.height?.takeIf { it > 0 } ?: bmp.height
                        val dur = existingMeta?.durationMs ?: 0L
                        val res = DesktopVideoPosterResult(cachedDiskPoster, bmp, w, h, dur)
                        synchronized(lock) {
                            memoryCache[posterKey] = res
                        }
                        return@withContext res
                    }
                }

                val localVideo = localFileOverride?.takeIf { it.exists() && it.isFile }
                    ?: mediaCache?.getCachedOriginalFile(videoKey, file.url, touchAccess = false)
                        ?.takeIf { it.exists() && it.length() > 0L }

                val source = if (localVideo != null) {
                    localVideo.absolutePath
                } else {
                    val candidateUrl = file.url.takeIf {
                        it.startsWith("http://", ignoreCase = true) ||
                            it.startsWith("https://", ignoreCase = true)
                    } ?: resolveUrl?.invoke()
                    candidateUrl?.takeIf { it.isNotBlank() }
                } ?: return@withContext null

                val isRemote = source.startsWith("http://", ignoreCase = true) ||
                    source.startsWith("https://", ignoreCase = true)

                suspend fun runExtract(): DesktopVideoPosterResult? {
                    val tempFile = File.createTempFile("hikaria_vposter_", ".jpg")
                    try {
                        val info = DesktopVideoEngine.probeVideo(source)
                        val ok = DesktopVideoEngine.extractPosterJpeg(source, tempFile, maxEdge = 720)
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
                            url = file.url,
                            meta = DecodedMediaMeta(
                                width = w,
                                height = h,
                                isAnimated = false,
                                isSticker = false,
                                durationMs = dur,
                            ),
                        )
                        val res = DesktopVideoPosterResult(persisted, bmp, w, h, dur)
                        synchronized(lock) {
                            memoryCache[posterKey] = res
                        }
                        return res
                    } finally {
                        runCatching { tempFile.delete() }
                    }
                }

                if (isRemote) {
                    remoteSemaphore.withPermit { runExtract() }
                } else {
                    runExtract()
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

class DesktopVideoPlaybackSession(
    private val file: File,
    val info: DesktopVideoInfo,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val controlMutex = Mutex()
    private val renderDims = DesktopVideoEngine.computePlaybackDimensions(info.width, info.height)

    var currentFrame by mutableStateOf<ImageBitmap?>(null)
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
    private var activeVideoProcess: Process? = null

    @Volatile
    private var activeAudioProcess: Process? = null

    @Volatile
    private var activeAudioLine: SourceDataLine? = null

    private var videoJob: Job? = null
    private var audioJob: Job? = null

    @Volatile
    private var generation: Long = 0L

    @Volatile
    private var released = false

    fun start(autoPlay: Boolean = true) {
        scope.launch {
            controlMutex.withLock {
                if (released) return@withLock
                if (autoPlay) {
                    startPipelineLocked(startMs = 0L)
                } else {
                    renderSingleFrameLocked(0L)
                }
            }
        }
    }

    fun play() {
        scope.launch {
            controlMutex.withLock {
                if (released || isPlaying) return@withLock
                val resumeMs = if (isEnded) 0L else positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
                startPipelineLocked(resumeMs)
            }
        }
    }

    fun pause() {
        scope.launch {
            controlMutex.withLock {
                if (released) return@withLock
                stopPipelineLocked()
                isPlaying = false
                isBuffering = false
            }
        }
    }

    fun togglePlayPause() {
        if (isPlaying) pause() else play()
    }

    fun seekTo(targetMs: Long) {
        scope.launch {
            controlMutex.withLock {
                if (released) return@withLock
                val clamped = if (durationMs > 0L) targetMs.coerceIn(0L, durationMs) else targetMs.coerceAtLeast(0L)
                positionMs = clamped
                isEnded = false
                if (isPlaying) {
                    startPipelineLocked(clamped)
                } else {
                    stopPipelineLocked()
                    renderSingleFrameLocked(clamped)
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
                    startPipelineLocked(positionMs)
                }
            }
        }
    }

    fun updateLooping(loop: Boolean) {
        isLooping = loop
    }

    fun release() {
        released = true
        generation++
        destroyProcessesSync()
        videoJob?.cancel()
        audioJob?.cancel()
        videoJob = null
        audioJob = null
        scope.cancel()
    }

    private suspend fun stopPipelineLocked() {
        generation++
        destroyProcessesSync()
        val currentJob = coroutineContext[Job]
        val vJob = videoJob
        val aJob = audioJob
        videoJob = null
        audioJob = null
        if (vJob != null && vJob !== currentJob) {
            runCatching { vJob.cancelAndJoin() }
        }
        if (aJob != null && aJob !== currentJob) {
            runCatching { aJob.cancelAndJoin() }
        }
    }

    private fun destroyProcessesSync() {
        runCatching { activeVideoProcess?.destroyForcibly() }
        runCatching { activeAudioProcess?.destroyForcibly() }
        activeVideoProcess = null
        activeAudioProcess = null
        runCatching {
            activeAudioLine?.stop()
            activeAudioLine?.flush()
            activeAudioLine?.close()
        }
        activeAudioLine = null
    }

    private fun renderSingleFrameLocked(targetMs: Long) {
        val ffmpeg = DesktopVideoEngine.findExecutable("ffmpeg") ?: run {
            playbackError = "未检测到 ffmpeg，无法在内置查看器播放"
            return
        }
        val (rw, rh) = renderDims
        val seekSec = String.format(Locale.US, "%.3f", targetMs.coerceAtLeast(0L) / 1000.0)
        val cmd = listOf(
            ffmpeg,
            "-y",
            "-ss", seekSec,
            "-i", file.absolutePath,
            "-frames:v", "1",
            "-vf", "scale=$rw:$rh:flags=bilinear",
            "-an",
            "-f", "rawvideo",
            "-pix_fmt", "bgra",
            "pipe:1",
        )
        runCatching {
            val p = ProcessBuilder(cmd)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val frameBuf = ByteArray(rw * rh * 4)
            val ok = readFully(p.inputStream, frameBuf)
            p.waitFor(4, TimeUnit.SECONDS)
            p.destroyForcibly()
            if (ok) {
                val imageInfo = ImageInfo(rw, rh, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
                currentFrame = SkiaImage.makeRaster(imageInfo, frameBuf, rw * 4).use { it.toComposeImageBitmap() }
            }
        }
    }

    private suspend fun startPipelineLocked(startMs: Long) {
        stopPipelineLocked()
        val ffmpeg = DesktopVideoEngine.findExecutable("ffmpeg")
        if (ffmpeg == null) {
            playbackError = "未检测到 ffmpeg，无法在内置查看器播放"
            isPlaying = false
            isBuffering = false
            return
        }

        val myGen = ++generation
        val speed = playbackSpeed.coerceIn(0.25f, 4.0f)
        val (rw, rh) = renderDims
        val targetFps = info.fps.coerceIn(15.0, 60.0)
        val seekSec = String.format(Locale.US, "%.3f", startMs.coerceAtLeast(0L) / 1000.0)

        playbackError = null
        isEnded = false
        isPlaying = true
        isBuffering = true
        positionMs = startMs

        val videoCmd = listOf(
            ffmpeg,
            "-y",
            "-ss", seekSec,
            "-i", file.absolutePath,
            "-vf", String.format(Locale.US, "fps=%.3f,scale=%d:%d:flags=bilinear", targetFps, rw, rh),
            "-an",
            "-f", "rawvideo",
            "-pix_fmt", "bgra",
            "pipe:1",
        )
        val videoProc = runCatching {
            ProcessBuilder(videoCmd)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }.getOrElse { err ->
            playbackError = err.message ?: "启动视频解码失败"
            isPlaying = false
            isBuffering = false
            return
        }
        activeVideoProcess = videoProc

        if (info.hasAudio) {
            val atempo = DesktopVideoEngine.clampAtempoFilter(speed)
            val audioCmd = listOf(
                ffmpeg,
                "-y",
                "-ss", seekSec,
                "-i", file.absolutePath,
                "-vn",
                "-af", atempo,
                "-f", "s16le",
                "-ac", "2",
                "-ar", "48000",
                "pipe:1",
            )
            val audioProc = runCatching {
                ProcessBuilder(audioCmd)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
            }.getOrNull()
            activeAudioProcess = audioProc
            if (audioProc != null) {
                audioJob = scope.launch {
                    streamAudioProcess(audioProc, myGen)
                }
            }
        }

        videoJob = scope.launch {
            val frameSize = rw * rh * 4
            val frameBufs = arrayOf(ByteArray(frameSize), ByteArray(frameSize))
            val imageInfo = ImageInfo(rw, rh, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
            var bufIdx = 0
            var frameIndex = 0L
            var wallStartNanos = 0L

            try {
                videoProc.inputStream.use { stream ->
                    while (isActive && generation == myGen && !released) {
                        val buf = frameBufs[bufIdx]
                        if (!readFully(stream, buf)) break
                        bufIdx = 1 - bufIdx

                        if (frameIndex == 0L) {
                            wallStartNanos = System.nanoTime()
                            isBuffering = false
                        }

                        val offsetMediaMs = ((frameIndex.toDouble() * 1000.0) / targetFps)
                        val expectedRealMs = (offsetMediaMs / speed.toDouble())
                        val elapsedRealMs = (System.nanoTime() - wallStartNanos) / 1_000_000.0
                        val sleepMs = (expectedRealMs - elapsedRealMs).roundToLong()
                        if (sleepMs > 2L) {
                            delay(sleepMs.coerceAtMost(250L))
                        }

                        if (!isActive || generation != myGen || released) break

                        val img = SkiaImage.makeRaster(imageInfo, buf, rw * 4).use { it.toComposeImageBitmap() }
                        val mediaPos = startMs + offsetMediaMs.roundToLong()
                        val clampedPos = if (durationMs > 0L) mediaPos.coerceAtMost(durationMs) else mediaPos
                        Snapshot.withMutableSnapshot {
                            currentFrame = img
                            positionMs = clampedPos
                        }
                        frameIndex++
                    }
                }
                val exit = runCatching { videoProc.waitFor() }.getOrDefault(0)
                if (generation == myGen && !released) {
                    if (frameIndex == 0L && exit != 0) {
                        playbackError = "视频解码失败 (exit=$exit)"
                        isPlaying = false
                        isBuffering = false
                    } else if (isLooping) {
                        scope.launch {
                            controlMutex.withLock {
                                if (generation == myGen && !released && isPlaying) {
                                    startPipelineLocked(0L)
                                }
                            }
                        }
                    } else {
                        destroyProcessesSync()
                        if (durationMs > 0L) positionMs = durationMs
                        isPlaying = false
                        isBuffering = false
                        isEnded = true
                    }
                }
            } catch (_: Throwable) {
                if (generation == myGen && !released) {
                    isBuffering = false
                }
            } finally {
                runCatching { videoProc.destroyForcibly() }
            }
        }
    }

    private fun streamAudioProcess(audioProc: Process, expectedGen: Long) {
        val audioFormat = AudioFormat(48000f, 16, 2, true, false)
        val lineInfo = DataLine.Info(SourceDataLine::class.java, audioFormat)
        val line = runCatching {
            (AudioSystem.getLine(lineInfo) as SourceDataLine).apply {
                open(audioFormat, 19_200)
                start()
            }
        }.getOrNull() ?: run {
            runCatching { audioProc.destroyForcibly() }
            return
        }
        activeAudioLine = line

        val frameSize = audioFormat.frameSize.coerceAtLeast(1)
        val aligner = PcmFrameAligner(frameSize)
        val rawBuffer = ByteArray(4096)
        val alignedBuffer = ByteArray(rawBuffer.size + frameSize)
        try {
            audioProc.inputStream.use { input ->
                while (generation == expectedGen && !released) {
                    val read = input.read(rawBuffer)
                    if (read < 0) break
                    if (read == 0) continue
                    val alignedBytes = aligner.alignInto(rawBuffer, read, alignedBuffer)
                    if (alignedBytes <= 0) continue
                    val gain = if (isMuted) 0f else volume.coerceIn(0f, 1f)
                    if (gain <= 0.001f) {
                        alignedBuffer.fill(0, 0, alignedBytes)
                    } else if (gain < 0.999f) {
                        scalePcm16LeInPlace(alignedBuffer, alignedBytes, gain)
                    }
                    line.write(alignedBuffer, 0, alignedBytes)
                }
            }
            if (generation == expectedGen && !released) {
                line.drain()
            }
        } catch (_: Throwable) {
        } finally {
            runCatching {
                line.stop()
                line.flush()
                line.close()
            }
            runCatching { audioProc.destroyForcibly() }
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
