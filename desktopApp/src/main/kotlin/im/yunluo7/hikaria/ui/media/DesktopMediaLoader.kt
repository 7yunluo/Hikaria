// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.compose.AsyncImage
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.crossfade
import im.yunluo7.hikaria.data.ApngBlendOp
import im.yunluo7.hikaria.data.ApngCodec
import im.yunluo7.hikaria.data.ApngDisposeOp
import im.yunluo7.hikaria.data.ApngFileStream
import im.yunluo7.hikaria.data.ApngFrameMeta
import im.yunluo7.hikaria.data.ApngStream
import im.yunluo7.hikaria.data.GifInspectStatus
import im.yunluo7.hikaria.data.GifStreamSanitizer
import im.yunluo7.hikaria.data.ImageContainerInspector
import im.yunluo7.hikaria.data.ImageContainerKind
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.readBoundedBytesOrThrow
import im.yunluo7.hikaria.platform.DesktopAudioDecoder
import im.yunluo7.hikaria.platform.DesktopHibernationSignal
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.DesktopVideoPosterManager
import im.yunluo7.hikaria.platform.LocalWindowDeepHibernating
import im.yunluo7.hikaria.platform.LocalWindowHibernating
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.ui.chat.LocalChatScrollMotion
import im.yunluo7.hikaria.ui.chat.trimMarkdownUiCaches
import im.yunluo7.hikaria.ui.chat.trimRichTextSegmentCache
import im.yunluo7.hikaria.ui.chat.trimRoomPreviewTextCache
import im.yunluo7.hikaria.ui.components.clearAiAvatarBitmapCache
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import org.jetbrains.skia.AnimationFrameInfo
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Graphics
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Image
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.CRC32
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

const val DEFAULT_STATIC_MAX_DIMENSION_PX = 960
const val DEFAULT_ANIMATED_MAX_DIMENSION_PX = 480
const val DEFAULT_ANIMATED_MAX_FRAMES = 90
const val DEFAULT_ANIMATED_MAX_TOTAL_BYTES = 12L * 1024L * 1024L

internal const val STREAMING_TINY_FAST_PATH_MAX_BYTES = 512L * 1024L
internal const val ANIMATION_IDLE_RELEASE_DEBOUNCE_MS = 1_500L

private const val ANIM_FRAME_GRID_MS = 16L
private val DECODE_DIMENSION_BUCKETS = intArrayOf(
    48, 64, 96, 128, 192, 256, 320, 384, 512, 640, 768, 960, 1280, 1600, 1920, 2560,
)
private val QQ_FACE_DECODE_BUCKETS = intArrayOf(32, 48, 64, 96, 128)

@OptIn(ExperimentalCoroutinesApi::class)
internal val staticDecodeDispatcher = Dispatchers.IO.limitedParallelism(
    Runtime.getRuntime().availableProcessors().coerceIn(2, 4),
)

@OptIn(ExperimentalCoroutinesApi::class)
internal val animatedStreamDispatcher = Dispatchers.IO.limitedParallelism(2)

// Backward-compatible alias for static image/tile/Skottie decoders (isolated from animated streams).
internal val mediaDecodeDispatcher = staticDecodeDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
internal val mediaFileIoDispatcher = Dispatchers.IO.limitedParallelism(8)

internal val mediaDecodeScope = CoroutineScope(SupervisorJob() + staticDecodeDispatcher)
private val animatedStreamScope = CoroutineScope(SupervisorJob() + animatedStreamDispatcher)
private val mediaFileIoScope = CoroutineScope(SupervisorJob() + mediaFileIoDispatcher)

internal const val TINY_STATIC_PRESERVE_MAX_DIM_PX = 96
internal const val TINY_STATIC_PRESERVE_MAX_BYTES =
    TINY_STATIC_PRESERVE_MAX_DIM_PX.toLong() * TINY_STATIC_PRESERVE_MAX_DIM_PX.toLong() * 4L

internal val STREAMING_ANIMATION_SAMPLING_MODE: SamplingMode =
    FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

internal fun selectAnimationScaleSamplingMode(
    srcWidth: Int,
    srcHeight: Int,
    targetWidth: Int,
    targetHeight: Int,
): SamplingMode {
    val downscaleX = if (targetWidth > 0) srcWidth.toFloat() / targetWidth.toFloat() else 1f
    val downscaleY = if (targetHeight > 0) srcHeight.toFloat() / targetHeight.toFloat() else 1f
    return if (maxOf(downscaleX, downscaleY) > 2f) {
        SamplingMode.MITCHELL
    } else {
        SamplingMode.LINEAR
    }
}

val LocalMediaCache = staticCompositionLocalOf<MediaCacheManager?> { null }
val LocalDesktopImageLoader = staticCompositionLocalOf<ImageLoader?> { null }
val LocalLoadOriginalImagesByDefault = compositionLocalOf { true }

internal fun quantizeDecodeDimensionPx(
    targetDp: Float,
    density: Float,
    minPx: Int = 64,
    maxPx: Int = DEFAULT_STATIC_MAX_DIMENSION_PX,
): Int {
    val safeMin = minPx.coerceAtLeast(16)
    val safeMax = maxPx.coerceAtLeast(safeMin)
    if (!targetDp.isFinite() || targetDp <= 0f || !density.isFinite() || density <= 0f) {
        return safeMax
    }
    val required = ceil((targetDp * density).toDouble()).toInt().coerceIn(safeMin, safeMax)
    for (bucket in DECODE_DIMENSION_BUCKETS) {
        if (bucket >= required) {
            return bucket.coerceAtMost(safeMax)
        }
    }
    return safeMax
}

internal fun quantizeQqFaceDimensionPx(
    targetDp: Float,
    density: Float,
): Int {
    if (!targetDp.isFinite() || targetDp <= 0f || !density.isFinite() || density <= 0f) {
        return 128
    }
    val required = ceil((targetDp * density).toDouble()).toInt().coerceIn(32, 128)
    for (bucket in QQ_FACE_DECODE_BUCKETS) {
        if (bucket >= required) return bucket
    }
    return 128
}

private fun packQqFaceCacheKey(faceId: Int, targetSizePx: Int): Long =
    (faceId.toLong() shl 16) or (targetSizePx.toLong() and 0xFFFFL)

internal object DesktopMediaDecodeClock {
    private val counter = AtomicLong(0L)
    private val writeLock = Any()
    private val versionState: MutableLongState = mutableLongStateOf(0L)

    val version: Long
        get() = versionState.longValue

    fun bump() {
        counter.incrementAndGet()
        synchronized(writeLock) {
            val latest = counter.get()
            if (latest <= versionState.longValue) return
            val applied = runCatching {
                Snapshot.withMutableSnapshot {
                    if (latest > versionState.longValue) {
                        versionState.longValue = latest
                    }
                }
            }.isSuccess
            if (!applied && latest > versionState.longValue) {
                runCatching { versionState.longValue = latest }
            }
        }
    }
}

internal fun computeAlignedFrameDelayMs(
    durationMs: Long,
    nowMs: Long,
    gridMs: Long = ANIM_FRAME_GRID_MS,
): Long {
    val safeGrid = gridMs.coerceAtLeast(ANIM_FRAME_GRID_MS)
    val safeDur = durationMs.coerceAtLeast(20L)
    val targetMs = nowMs + safeDur
    val snappedMs = ((targetMs + safeGrid / 2L) / safeGrid) * safeGrid
    return (snappedMs - nowMs).coerceAtLeast(safeGrid)
}

internal class ByteBudgetLruCache<K, V>(
    private val maxBytes: Long,
    private val maxEntries: Int,
    private val sizeOf: (V) -> Long,
) {
    private val map = LinkedHashMap<K, V>(64, 0.75f, true)
    private var totalBytes: Long = 0L

    @Synchronized
    fun get(key: K): V? = map[key]

    @Synchronized
    fun put(key: K, value: V) {
        val old = map.remove(key)
        if (old != null) {
            totalBytes -= sizeOf(old).coerceAtLeast(0L)
        }
        val bytes = sizeOf(value).coerceAtLeast(0L)
        if (bytes > maxBytes || maxEntries <= 0) {
            return
        }
        map[key] = value
        totalBytes += bytes
        evictIfNeeded(maxBytes, maxEntries)
    }

    @Synchronized
    fun remove(key: K): V? {
        val removed = map.remove(key)
        if (removed != null) {
            totalBytes -= sizeOf(removed).coerceAtLeast(0L)
            if (totalBytes < 0L) totalBytes = 0L
        }
        return removed
    }

    @Synchronized
    fun removeIf(predicate: (K, V) -> Boolean): Int {
        var removed = 0
        val it = map.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (predicate(entry.key, entry.value)) {
                totalBytes -= sizeOf(entry.value).coerceAtLeast(0L)
                it.remove()
                removed++
            }
        }
        if (totalBytes < 0L) totalBytes = 0L
        return removed
    }

    @Synchronized
    fun trimToBytes(targetBytes: Long) {
        evictIfNeeded(targetBytes.coerceAtLeast(0L), maxEntries)
    }

    @Synchronized
    fun trimToBytesEvictingLargeFirst(
        targetBytes: Long,
        smallEntryMaxBytes: Long,
    ) {
        val safeTarget = targetBytes.coerceAtLeast(0L)
        val itLarge = map.entries.iterator()
        while (itLarge.hasNext()) {
            val entry = itLarge.next()
            val bytes = sizeOf(entry.value).coerceAtLeast(0L)
            if (bytes > smallEntryMaxBytes) {
                totalBytes -= bytes
                itLarge.remove()
            }
        }
        if (totalBytes < 0L) totalBytes = 0L
        evictIfNeeded(safeTarget, maxEntries)
    }

    @Synchronized
    fun clear() {
        map.clear()
        totalBytes = 0L
    }

    @Synchronized
    fun currentBytes(): Long = totalBytes

    @Synchronized
    fun size(): Int = map.size

    private fun evictIfNeeded(byteLimit: Long, entryLimit: Int) {
        val it = map.entries.iterator()
        while ((totalBytes > byteLimit || map.size > entryLimit) && it.hasNext()) {
            val eldest = it.next()
            totalBytes -= sizeOf(eldest.value).coerceAtLeast(0L)
            it.remove()
        }
        if (totalBytes < 0L) totalBytes = 0L
    }
}

internal class SingleFlightGroup<K : Any, V>(
    private val scope: CoroutineScope,
) {
    private class Flight<V>(
        val deferred: Deferred<V>,
        var waiters: Int = 0,
    )

    private val lock = Any()
    private val inFlight = HashMap<K, Flight<V>>()

    suspend fun execute(key: K, block: suspend () -> V): V {
        val flight = synchronized(lock) {
            val existing = inFlight[key]
            if (existing != null && !existing.deferred.isCancelled) {
                existing.waiters += 1
                existing
            } else {
                lateinit var created: Flight<V>
                val deferred = scope.async(start = CoroutineStart.LAZY) {
                    try {
                        block()
                    } finally {
                        synchronized(lock) {
                            if (inFlight[key] === created) {
                                inFlight.remove(key)
                            }
                        }
                    }
                }
                created = Flight(deferred = deferred, waiters = 1)
                inFlight[key] = created
                created
            }
        }
        flight.deferred.start()
        try {
            return flight.deferred.await()
        } finally {
            val toCancel: Deferred<V>? = synchronized(lock) {
                flight.waiters -= 1
                if (flight.waiters <= 0 && !flight.deferred.isCompleted) {
                    if (inFlight[key] === flight) {
                        inFlight.remove(key)
                    }
                    flight.deferred
                } else {
                    null
                }
            }
            toCancel?.cancel()
        }
    }
}

private data class ResolvedLocalFileInfo(
    val file: File,
    val filePath: String,
    val fileLength: Long,
    val lastModifiedMs: Long,
)

private val resolvedFileIndex = ByteBudgetLruCache<String, ResolvedLocalFileInfo>(
    maxBytes = 2048L,
    maxEntries = 2048,
) { 1L }

private val staticOnlyFileCache = ByteBudgetLruCache<String, Boolean>(
    maxBytes = 2048L,
    maxEntries = 2048,
) { 1L }

private val staticDecodeFlights = SingleFlightGroup<String, DecodedStaticImage?>(mediaDecodeScope)
private val animDecodeFlights = SingleFlightGroup<String, Pair<DecodedAnimationFrames?, DecodedStaticImage?>?>(animatedStreamScope)
private val bundledFaceFlights = SingleFlightGroup<Long, ImageBitmap?>(mediaDecodeScope)
private val bundledFaceAnimFlights = SingleFlightGroup<Long, DecodedAnimationFrames?>(animatedStreamScope)
private val localFileResolveFlights = SingleFlightGroup<String, ResolvedLocalFileInfo?>(mediaFileIoScope)

internal data class DecodedStreamFrame(
    val image: SkiaImage,
    val delayMs: Long,
    val frameIndex: Int,
)

/**
 * UI-thread-owned 2-frame display ring buffer for streaming [SkiaImage] playback.
 *
 * Keeps frame `N` (currently drawn) and frame `N-1` (in-flight GPU submit margin), closing frame
 * `N-2` strictly on the UI thread after swapping it out of the draw slot.
 */
internal class StreamingDisplayRingBuffer {
    val frameVersion: MutableLongState = mutableLongStateOf(0L)
    var currentImage: SkiaImage? = null
        private set
    private var previousImage: SkiaImage? = null
    internal var closedCount: Long = 0L
        private set

    fun liveSlotCount(): Int {
        var count = 0
        if (currentImage != null) count++
        if (previousImage != null && previousImage !== currentImage) count++
        return count
    }

    fun swapOnUiThread(next: SkiaImage) {
        val toClose = previousImage
        previousImage = currentImage
        currentImage = next
        frameVersion.longValue += 1L
        if (toClose != null && toClose !== next && toClose !== currentImage && toClose !== previousImage) {
            runCatching { toClose.close() }
            closedCount += 1L
        }
    }

    fun clearOnUiThread() {
        val prev = previousImage
        val curr = currentImage
        previousImage = null
        currentImage = null
        frameVersion.longValue += 1L
        if (prev != null) {
            runCatching { prev.close() }
            closedCount += 1L
        }
        if (curr != null && curr !== prev) {
            runCatching { curr.close() }
            closedCount += 1L
        }
    }
}

private class StreamingAnimationPainter(
    private val displayBuffer: StreamingDisplayRingBuffer,
    private val fallbackBitmap: ImageBitmap?,
    intrinsicWidth: Int,
    intrinsicHeight: Int,
) : Painter() {
    private var painterAlpha: Float = 1f
    private var painterColorFilter: ColorFilter? = null

    override val intrinsicSize: Size = Size(
        intrinsicWidth.coerceAtLeast(1).toFloat(),
        intrinsicHeight.coerceAtLeast(1).toFloat(),
    )

    override fun applyAlpha(alpha: Float): Boolean {
        painterAlpha = alpha
        return true
    }

    override fun applyColorFilter(colorFilter: ColorFilter?): Boolean {
        painterColorFilter = colorFilter
        return true
    }

    override fun DrawScope.onDraw() {
        @Suppress("UNUSED_VARIABLE")
        val ver = displayBuffer.frameVersion.longValue
        val img = displayBuffer.currentImage
        if (img != null && !img.isClosed) {
            val srcRect = Rect.makeWH(img.width.toFloat(), img.height.toFloat())
            val dstRect = Rect.makeWH(size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            drawIntoCanvas { composeCanvas ->
                if (painterAlpha >= 0.999f && painterColorFilter == null) {
                    composeCanvas.skiaCanvas.drawImageRect(
                        image = img,
                        src = srcRect,
                        dst = dstRect,
                        samplingMode = STREAMING_ANIMATION_SAMPLING_MODE,
                        paint = null,
                        strict = false,
                    )
                } else {
                    Paint().use { skPaint ->
                        skPaint.setAlphaf(painterAlpha.coerceIn(0f, 1f))
                        skPaint.colorFilter = painterColorFilter?.asSkiaColorFilter()
                        try {
                            composeCanvas.skiaCanvas.drawImageRect(
                                image = img,
                                src = srcRect,
                                dst = dstRect,
                                samplingMode = STREAMING_ANIMATION_SAMPLING_MODE,
                                paint = skPaint,
                                strict = false,
                            )
                        } finally {
                            skPaint.colorFilter = null
                        }
                    }
                }
            }
            return
        }
        val fallback = fallbackBitmap ?: return
        val dstW = size.width.roundToInt().coerceAtLeast(1)
        val dstH = size.height.roundToInt().coerceAtLeast(1)
        drawImage(
            image = fallback,
            dstSize = IntSize(dstW, dstH),
            alpha = painterAlpha,
            colorFilter = painterColorFilter,
            filterQuality = FilterQuality.Medium,
        )
    }
}

/**
 * Streaming animated decoder for GIF, animated WebP, and APNG that avoids materializing all N
 * frames into native memory. Retains only compressed source data + 1 working canvas [Bitmap]
 * (+ 1 optional backup [Bitmap] only when `requiredFrame` / `ApngDisposeOp.PREVIOUS` needs it)
 * + optional 1 scaled scratch [Bitmap].
 *
 * [close] is non-blocking and thread-safe: if [decodeFrame] is concurrently running, native
 * resources are released automatically when the active decode finishes.
 */
internal class DesktopAnimatedMediaStream private constructor(
    val originalWidth: Int,
    val originalHeight: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val frameCount: Int,
    val durationsMs: LongArray,
    private val backend: StreamBackend,
) : AutoCloseable {

    val estimatedFullSequenceBytes: Long
        get() = frameCount.toLong() * targetWidth.toLong() * targetHeight.toLong() * 4L

    private val lock = Any()
    private var closed = false
    private var inDecode = false
    private val nativeReleased = AtomicBoolean(false)

    val isClosed: Boolean
        get() = synchronized(lock) { closed }

    val effectiveFrameCount: Int
        get() = synchronized(lock) { if (closed) 0 else backend.effectiveFrameCount }

    fun durationForFrame(index: Int): Long {
        if (durationsMs.isEmpty()) return 100L
        val safeIdx = ((index % durationsMs.size) + durationsMs.size) % durationsMs.size
        return durationsMs[safeIdx].coerceAtLeast(20L)
    }

    fun decodeFrame(index: Int): DecodedStreamFrame? {
        synchronized(lock) {
            if (closed) return null
            inDecode = true
        }
        var result: DecodedStreamFrame? = null
        try {
            result = backend.decodeFrame(index)
        } catch (_: Throwable) {
            result?.image?.let { runCatching { it.close() } }
            result = null
        } finally {
            val shouldCleanupNow: Boolean
            synchronized(lock) {
                inDecode = false
                shouldCleanupNow = closed
            }
            if (shouldCleanupNow) {
                result?.image?.let { runCatching { it.close() } }
                result = null
                releaseNativeOnce()
            }
        }
        return result
    }

    override fun close() {
        val cleanupNow: Boolean
        synchronized(lock) {
            if (closed) return
            closed = true
            cleanupNow = !inDecode
        }
        if (cleanupNow) {
            releaseNativeOnce()
        }
    }

    private fun releaseNativeOnce() {
        if (nativeReleased.compareAndSet(false, true)) {
            runCatching { backend.closeNative() }
        }
    }

    private interface StreamBackend {
        val effectiveFrameCount: Int
        fun decodeFrame(index: Int): DecodedStreamFrame?
        fun closeNative()
    }

    private class SkiaCodecBackend(
        private val data: Data,
        private val codec: Codec,
        private val frameInfos: Array<AnimationFrameInfo>,
        private val durationsMs: LongArray,
        private val lastNeededBy: IntArray,
        private val srcWidth: Int,
        private val srcHeight: Int,
        private val targetWidth: Int,
        private val targetHeight: Int,
    ) : StreamBackend {
        private val decodeInfo = ImageInfo.makeN32Premul(srcWidth, srcHeight)
        private val workBmp = Bitmap().apply {
            allocPixels(decodeInfo)
            erase(0)
        }
        private var backupBmp: Bitmap? = null
        private var backupFrameIndex: Int = -1
        private var currentWorkFrameIndex: Int = -1
        private var scaledBmp: Bitmap? = if (targetWidth != srcWidth || targetHeight != srcHeight) {
            Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(targetWidth, targetHeight)) }
        } else {
            null
        }
        private var reusablePaint: Paint? = null

        @Volatile
        override var effectiveFrameCount: Int = frameInfos.size

        private fun ensurePaint(): Paint = reusablePaint ?: Paint().also { reusablePaint = it }

        private fun saveWorkBmpToBackup(frameIndex: Int) {
            val backup = backupBmp ?: Bitmap().apply { allocPixels(decodeInfo) }.also { backupBmp = it }
            copyBitmapPixels(workBmp, backup, ensurePaint())
            backupFrameIndex = frameIndex
        }

        private fun maybeSaveBackupFor(frameIndex: Int) {
            if (lastNeededBy[frameIndex] > frameIndex + 1 && backupFrameIndex != frameIndex) {
                saveWorkBmpToBackup(frameIndex)
            }
        }

        private fun decodeIntoWorkBmp(targetIdx: Int): Boolean {
            if (currentWorkFrameIndex == targetIdx) return true
            val req = frameInfos[targetIdx].requiredFrame
            if (req !in 0 until targetIdx) {
                workBmp.erase(0)
                val ok = runCatching { codec.readPixels(workBmp, targetIdx) }.isSuccess
                if (!ok) {
                    currentWorkFrameIndex = -1
                    return false
                }
                currentWorkFrameIndex = targetIdx
                maybeSaveBackupFor(targetIdx)
                return true
            }
            if (currentWorkFrameIndex == req) {
                if (lastNeededBy[req] > targetIdx && backupFrameIndex != req) {
                    saveWorkBmpToBackup(req)
                }
                val ok = runCatching { codec.readPixels(workBmp, targetIdx, req) }.isSuccess
                if (!ok) {
                    currentWorkFrameIndex = -1
                    return false
                }
                currentWorkFrameIndex = targetIdx
                maybeSaveBackupFor(targetIdx)
                return true
            }
            if (backupFrameIndex == req && backupBmp != null) {
                copyBitmapPixels(backupBmp!!, workBmp, ensurePaint())
                currentWorkFrameIndex = req
                val ok = runCatching { codec.readPixels(workBmp, targetIdx, req) }.isSuccess
                if (!ok) {
                    currentWorkFrameIndex = -1
                    return false
                }
                currentWorkFrameIndex = targetIdx
                maybeSaveBackupFor(targetIdx)
                return true
            }
            val chain = IntArray(targetIdx + 1)
            var chainLen = 0
            var cursor = req
            while (cursor in 0 until targetIdx && cursor != currentWorkFrameIndex && cursor != backupFrameIndex) {
                chain[chainLen++] = cursor
                val parent = frameInfos[cursor].requiredFrame
                if (parent !in 0 until cursor) break
                cursor = parent
            }
            if (cursor == backupFrameIndex && backupBmp != null && cursor != currentWorkFrameIndex) {
                copyBitmapPixels(backupBmp!!, workBmp, ensurePaint())
                currentWorkFrameIndex = cursor
            }
            for (k in chainLen - 1 downTo 0) {
                val stepIdx = chain[k]
                val stepReq = frameInfos[stepIdx].requiredFrame
                val ok = if (stepReq in 0 until stepIdx && currentWorkFrameIndex == stepReq) {
                    runCatching { codec.readPixels(workBmp, stepIdx, stepReq) }.isSuccess
                } else {
                    workBmp.erase(0)
                    runCatching { codec.readPixels(workBmp, stepIdx) }.isSuccess
                }
                if (!ok) {
                    currentWorkFrameIndex = -1
                    return false
                }
                currentWorkFrameIndex = stepIdx
            }
            val finalOk = if (currentWorkFrameIndex == req) {
                if (lastNeededBy[req] > targetIdx && backupFrameIndex != req) {
                    saveWorkBmpToBackup(req)
                }
                runCatching { codec.readPixels(workBmp, targetIdx, req) }.isSuccess
            } else {
                workBmp.erase(0)
                runCatching { codec.readPixels(workBmp, targetIdx) }.isSuccess
            }
            if (!finalOk) {
                currentWorkFrameIndex = -1
                return false
            }
            currentWorkFrameIndex = targetIdx
            maybeSaveBackupFor(targetIdx)
            return true
        }

        private fun snapshotWorkBmpToSkiaImage(): SkiaImage =
            snapshotBitmapToSkiaImage(
                src = workBmp,
                srcWidth = srcWidth,
                srcHeight = srcHeight,
                targetW = targetWidth,
                targetH = targetHeight,
                scaledScratch = scaledBmp,
                reusablePaint = ensurePaint(),
            )

        override fun decodeFrame(index: Int): DecodedStreamFrame? {
            val count = effectiveFrameCount
            if (count <= 0) return null
            val safeIdx = ((index % count) + count) % count
            if (!decodeIntoWorkBmp(safeIdx)) {
                if (safeIdx > 1) {
                    effectiveFrameCount = safeIdx
                    if (!decodeIntoWorkBmp(0)) return null
                    return DecodedStreamFrame(
                        image = snapshotWorkBmpToSkiaImage(),
                        delayMs = durationsMs[0],
                        frameIndex = 0,
                    )
                }
                return null
            }
            return DecodedStreamFrame(
                image = snapshotWorkBmpToSkiaImage(),
                delayMs = durationsMs[safeIdx],
                frameIndex = safeIdx,
            )
        }

        override fun closeNative() {
            runCatching { reusablePaint?.close() }
            reusablePaint = null
            runCatching { scaledBmp?.close() }
            scaledBmp = null
            runCatching { backupBmp?.close() }
            backupBmp = null
            runCatching { workBmp.close() }
            runCatching { codec.close() }
            runCatching { data.close() }
        }
    }

    private interface ApngSource : AutoCloseable {
        val canvasWidth: Int
        val canvasHeight: Int
        val frameCount: Int
        val maxFramePngBytes: Int
        fun frameMeta(index: Int): ApngFrameMeta
        fun framePngSize(index: Int): Int
        fun writeFramePng(index: Int, dst: ByteArray, crc: CRC32): Int
    }

    private class MemoryApngSource(private val stream: ApngStream) : ApngSource {
        override val canvasWidth: Int get() = stream.canvasWidth
        override val canvasHeight: Int get() = stream.canvasHeight
        override val frameCount: Int get() = stream.frameCount
        override val maxFramePngBytes: Int get() = stream.maxFramePngBytes
        override fun frameMeta(index: Int): ApngFrameMeta = stream.frameMeta(index)
        override fun framePngSize(index: Int): Int = stream.framePngSize(index)
        override fun writeFramePng(index: Int, dst: ByteArray, crc: CRC32): Int =
            stream.writeFramePng(index = index, dst = dst, crc = crc)
        override fun close() = Unit
    }

    private class FileApngSource(private val stream: ApngFileStream) : ApngSource {
        override val canvasWidth: Int get() = stream.canvasWidth
        override val canvasHeight: Int get() = stream.canvasHeight
        override val frameCount: Int get() = stream.frameCount
        override val maxFramePngBytes: Int get() = stream.maxFramePngBytes
        override fun frameMeta(index: Int): ApngFrameMeta = stream.frameMeta(index)
        override fun framePngSize(index: Int): Int = stream.framePngSize(index)
        override fun writeFramePng(index: Int, dst: ByteArray, crc: CRC32): Int =
            stream.writeFramePng(index = index, dst = dst, crc = crc)
        override fun close() {
            runCatching { stream.close() }
        }
    }

    private class ApngStreamBackend(
        private val apngSource: ApngSource,
        private val durationsMs: LongArray,
        private val targetWidth: Int,
        private val targetHeight: Int,
    ) : StreamBackend {
        private val canvasWidth = apngSource.canvasWidth
        private val canvasHeight = apngSource.canvasHeight
        private val canvasInfo = ImageInfo.makeN32Premul(canvasWidth, canvasHeight)
        private val canvasBmp = Bitmap().apply {
            allocPixels(canvasInfo)
            erase(0)
        }
        private val canvas = SkiaCanvas(canvasBmp)
        private val srcPaint = Paint().apply { blendMode = BlendMode.SRC }
        private val overPaint = Paint().apply { blendMode = BlendMode.SRC_OVER }
        private val scalePaint = Paint()
        private var previousBackup: Bitmap? = null
        private var subFrameBmp: Bitmap? = null
        private var scaledBmp: Bitmap? = if (targetWidth != canvasWidth || targetHeight != canvasHeight) {
            Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(targetWidth, targetHeight)) }
        } else {
            null
        }
        private var pngScratch = ByteArray(apngSource.maxFramePngBytes.coerceAtLeast(64))
        private val crc = CRC32()
        private var nextExpectedIndex: Int = 0

        override val effectiveFrameCount: Int = apngSource.frameCount

        private fun obtainSubFrameBitmap(width: Int, height: Int): Bitmap {
            val existing = subFrameBmp
            if (existing != null && existing.width == width && existing.height == height) {
                existing.erase(0)
                return existing
            }
            existing?.close()
            return Bitmap().apply {
                allocPixels(ImageInfo.makeN32Premul(width, height))
                erase(0)
            }.also { subFrameBmp = it }
        }

        private fun renderSingleApngStep(index: Int, takeSnapshot: Boolean): SkiaImage? {
            val meta = apngSource.frameMeta(index)
            if (meta.disposeOp == ApngDisposeOp.PREVIOUS) {
                val backup = previousBackup ?: Bitmap().apply { allocPixels(canvasInfo) }.also { previousBackup = it }
                copyBitmapPixels(canvasBmp, backup, srcPaint)
            }
            val required = apngSource.framePngSize(index)
            if (pngScratch.size < required) {
                pngScratch = ByteArray(required)
            }
            val written = apngSource.writeFramePng(index = index, dst = pngScratch, crc = crc)
            val decodedSub = runCatching {
                Data.makeFromBytes(pngScratch, 0, written).use { data ->
                    Codec.makeFromData(data).use { subCodec ->
                        val sw = subCodec.width
                        val sh = subCodec.height
                        if (sw <= 0 || sh <= 0) return@use false
                        val subBmp = obtainSubFrameBitmap(sw, sh)
                        subCodec.readPixels(subBmp)
                        SkiaImage.makeFromBitmap(subBmp).use { subImg ->
                            val fx = meta.xOffset.toFloat()
                            val fy = meta.yOffset.toFloat()
                            val fw = meta.width.toFloat()
                            val fh = meta.height.toFloat()
                            val dstRect = Rect.makeXYWH(fx, fy, fw, fh)
                            val srcRect = Rect.makeWH(subImg.width.toFloat(), subImg.height.toFloat())
                            if (meta.blendOp == ApngBlendOp.SOURCE) {
                                canvas.save()
                                canvas.clipRect(dstRect)
                                canvas.clear(0)
                                canvas.drawImageRect(
                                    image = subImg,
                                    src = srcRect,
                                    dst = dstRect,
                                    samplingMode = SamplingMode.LINEAR,
                                    paint = srcPaint,
                                    strict = false,
                                )
                                canvas.restore()
                            } else {
                                canvas.drawImageRect(
                                    image = subImg,
                                    src = srcRect,
                                    dst = dstRect,
                                    samplingMode = SamplingMode.LINEAR,
                                    paint = overPaint,
                                    strict = false,
                                )
                            }
                        }
                        true
                    }
                }
            }.getOrDefault(false)

            val snapshot = if (takeSnapshot && decodedSub) {
                snapshotBitmapToSkiaImage(
                    src = canvasBmp,
                    srcWidth = canvasWidth,
                    srcHeight = canvasHeight,
                    targetW = targetWidth,
                    targetH = targetHeight,
                    scaledScratch = scaledBmp,
                    reusablePaint = scalePaint,
                )
            } else {
                null
            }

            when (meta.disposeOp) {
                ApngDisposeOp.NONE -> Unit
                ApngDisposeOp.BACKGROUND -> {
                    canvas.save()
                    canvas.clipRect(
                        Rect.makeXYWH(
                            meta.xOffset.toFloat(),
                            meta.yOffset.toFloat(),
                            meta.width.toFloat(),
                            meta.height.toFloat(),
                        ),
                    )
                    canvas.clear(0)
                    canvas.restore()
                }
                ApngDisposeOp.PREVIOUS -> {
                    val saved = previousBackup
                    if (saved != null) {
                        copyBitmapPixels(saved, canvasBmp, srcPaint)
                    }
                }
            }
            return snapshot
        }

        override fun decodeFrame(index: Int): DecodedStreamFrame? {
            val count = effectiveFrameCount
            if (count <= 0) return null
            val safeIdx = ((index % count) + count) % count
            if (safeIdx == 0) {
                canvasBmp.erase(0)
                nextExpectedIndex = 0
            } else if (safeIdx < nextExpectedIndex) {
                canvasBmp.erase(0)
                nextExpectedIndex = 0
            }
            while (nextExpectedIndex < safeIdx) {
                renderSingleApngStep(nextExpectedIndex, takeSnapshot = false)
                nextExpectedIndex += 1
            }
            val img = renderSingleApngStep(safeIdx, takeSnapshot = true) ?: return null
            nextExpectedIndex = (safeIdx + 1) % count
            return DecodedStreamFrame(
                image = img,
                delayMs = durationsMs[safeIdx],
                frameIndex = safeIdx,
            )
        }

        override fun closeNative() {
            runCatching { canvas.close() }
            runCatching { srcPaint.close() }
            runCatching { overPaint.close() }
            runCatching { scalePaint.close() }
            runCatching { previousBackup?.close() }
            previousBackup = null
            runCatching { subFrameBmp?.close() }
            subFrameBmp = null
            runCatching { scaledBmp?.close() }
            scaledBmp = null
            runCatching { canvasBmp.close() }
            runCatching { apngSource.close() }
        }
    }

    companion object {
        private val gifRepairTempSeq = AtomicLong(0L)
        /**
         * Opens a streaming animated decoder directly from a local [file]:
         * - APNG uses `:shared`'s [ApngCodec.parseStream] (`ApngFileStream` via `FileChannel`,
         *   zero compressed `ByteArray` retained in JVM heap).
         * - GIF inspects/repairs via streaming 16 KB [GifStreamSanitizer.inspectFile] /
         *   [GifStreamSanitizer.repairFileTo] (zero duplicate original+repaired `ByteArray` peak
         *   and instant exit on static 1-frame or unrepairable GIFs).
         */
        fun openFile(
            file: File,
            maxFrames: Int = DEFAULT_ANIMATED_MAX_FRAMES,
            maxDimensionPx: Int = DEFAULT_ANIMATED_MAX_DIMENSION_PX,
        ): DesktopAnimatedMediaStream? {
            if (!file.exists() || !file.isFile || file.length() <= 0L) return null
            val kind = ImageContainerInspector.inspectFile(file)
            return when (kind) {
                ImageContainerKind.APNG -> openApngFile(
                    file = file,
                    maxFrames = maxFrames,
                    maxDimensionPx = maxDimensionPx,
                )
                ImageContainerKind.GIF -> openGifFile(
                    file = file,
                    maxFrames = maxFrames,
                    maxDimensionPx = maxDimensionPx,
                )
                ImageContainerKind.ANIMATED_WEBP,
                ImageContainerKind.STATIC_WEBP,
                -> {
                    val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
                    openSkiaCodec(bytes, maxFrames = maxFrames, maxDimensionPx = maxDimensionPx)
                }
                else -> null
            }
        }

        fun open(
            bytes: ByteArray,
            maxFrames: Int = DEFAULT_ANIMATED_MAX_FRAMES,
            maxDimensionPx: Int = DEFAULT_ANIMATED_MAX_DIMENSION_PX,
        ): DesktopAnimatedMediaStream? {
            val kind = ImageContainerInspector.inspectBytes(bytes)
            if (kind == ImageContainerKind.APNG) {
                return openApng(bytes, maxFrames = maxFrames, maxDimensionPx = maxDimensionPx)
            }
            if (kind != ImageContainerKind.GIF &&
                kind != ImageContainerKind.ANIMATED_WEBP &&
                kind != ImageContainerKind.STATIC_WEBP
            ) {
                return null
            }
            openSkiaCodec(bytes, maxFrames = maxFrames, maxDimensionPx = maxDimensionPx)?.let { return it }
            if (kind == ImageContainerKind.GIF) {
                val repaired = GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(bytes)
                if (repaired != null) {
                    return openSkiaCodec(repaired, maxFrames = maxFrames, maxDimensionPx = maxDimensionPx)
                }
            }
            return null
        }

        private fun openGifFile(
            file: File,
            maxFrames: Int,
            maxDimensionPx: Int,
        ): DesktopAnimatedMediaStream? {
            val inspect = runCatching { GifStreamSanitizer.inspectFile(file) }.getOrNull()
            if (inspect != null) {
                when (inspect.status) {
                    GifInspectStatus.NOT_GIF,
                    GifInspectStatus.UNREPAIRABLE,
                    -> return null
                    GifInspectStatus.VALID -> {
                        if (inspect.completeFrames <= 1) return null
                        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
                        return openSkiaCodec(bytes, maxFrames = maxFrames, maxDimensionPx = maxDimensionPx)
                    }
                    GifInspectStatus.NEEDS_REPAIR -> {
                        if (inspect.completeFrames <= 1) return null
                        val tmpDir = File(System.getProperty("java.io.tmpdir"), "hikaria_gif_repair")
                        val tmpFile = File(tmpDir, "gif_${System.nanoTime()}_${gifRepairTempSeq.incrementAndGet()}.gif")
                        return try {
                            val repaired = runCatching {
                                GifStreamSanitizer.repairFileTo(file, tmpFile, inspect)
                            }.getOrDefault(false)
                            if (repaired && tmpFile.exists() && tmpFile.length() > 0L) {
                                val repairedBytes = runCatching { tmpFile.readBytes() }.getOrNull() ?: return null
                                openSkiaCodec(repairedBytes, maxFrames = maxFrames, maxDimensionPx = maxDimensionPx)
                            } else {
                                null
                            }
                        } finally {
                            runCatching { tmpFile.delete() }
                        }
                    }
                }
            }
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
            return open(bytes, maxFrames = maxFrames, maxDimensionPx = maxDimensionPx)
        }

        private fun openApngFile(
            file: File,
            maxFrames: Int,
            maxDimensionPx: Int,
        ): DesktopAnimatedMediaStream? = runCatching {
            val fileStream = ApngCodec.parseStream(file, maxFrames = maxFrames) ?: return@runCatching null
            var transferred = false
            try {
                if (fileStream.frameCount <= 1) return@runCatching null
                val source = FileApngSource(fileStream)
                val (targetW, targetH) = computeDownsampledSize(
                    source.canvasWidth,
                    source.canvasHeight,
                    maxDimensionPx,
                )
                val durations = LongArray(source.frameCount) { idx ->
                    source.frameMeta(idx).delayMs.coerceAtLeast(20L)
                }
                val backend = ApngStreamBackend(
                    apngSource = source,
                    durationsMs = durations,
                    targetWidth = targetW,
                    targetHeight = targetH,
                )
                transferred = true
                DesktopAnimatedMediaStream(
                    originalWidth = source.canvasWidth,
                    originalHeight = source.canvasHeight,
                    targetWidth = targetW,
                    targetHeight = targetH,
                    frameCount = source.frameCount,
                    durationsMs = durations,
                    backend = backend,
                )
            } finally {
                if (!transferred) {
                    runCatching { fileStream.close() }
                }
            }
        }.getOrNull()

        private fun openApng(
            bytes: ByteArray,
            maxFrames: Int,
            maxDimensionPx: Int,
        ): DesktopAnimatedMediaStream? = runCatching {
            val apngStream = ApngCodec.parseStream(bytes, maxFrames = maxFrames) ?: return@runCatching null
            if (apngStream.frameCount <= 1) return@runCatching null
            val source = MemoryApngSource(apngStream)
            val (targetW, targetH) = computeDownsampledSize(
                source.canvasWidth,
                source.canvasHeight,
                maxDimensionPx,
            )
            val durations = LongArray(source.frameCount) { idx ->
                source.frameMeta(idx).delayMs.coerceAtLeast(20L)
            }
            val backend = ApngStreamBackend(
                apngSource = source,
                durationsMs = durations,
                targetWidth = targetW,
                targetHeight = targetH,
            )
            DesktopAnimatedMediaStream(
                originalWidth = source.canvasWidth,
                originalHeight = source.canvasHeight,
                targetWidth = targetW,
                targetHeight = targetH,
                frameCount = source.frameCount,
                durationsMs = durations,
                backend = backend,
            )
        }.getOrNull()

        private fun openSkiaCodec(
            bytes: ByteArray,
            maxFrames: Int,
            maxDimensionPx: Int,
        ): DesktopAnimatedMediaStream? = runCatching {
            val data = Data.makeFromBytes(bytes)
            var codec: Codec? = null
            var transferred = false
            try {
                val createdCodec = Codec.makeFromData(data)
                codec = createdCodec
                val count = createdCodec.frameCount
                if (count <= 1) return@runCatching null
                val limit = count.coerceAtMost(maxFrames)
                val srcInfo = createdCodec.imageInfo
                if (srcInfo.width <= 0 || srcInfo.height <= 0) return@runCatching null
                val (targetW, targetH) = computeDownsampledSize(srcInfo.width, srcInfo.height, maxDimensionPx)
                val frameInfos = Array(limit) { createdCodec.getFrameInfo(it) }
                val durations = LongArray(limit) { idx ->
                    val d = frameInfos[idx].duration.toLong()
                    if (d < 20L) 100L else d
                }
                val lastNeededBy = IntArray(limit) { it }
                for (i in 0 until limit) {
                    val req = frameInfos[i].requiredFrame
                    if (req in 0 until i) {
                        lastNeededBy[req] = maxOf(lastNeededBy[req], i)
                    }
                }
                val backend = SkiaCodecBackend(
                    data = data,
                    codec = createdCodec,
                    frameInfos = frameInfos,
                    durationsMs = durations,
                    lastNeededBy = lastNeededBy,
                    srcWidth = srcInfo.width,
                    srcHeight = srcInfo.height,
                    targetWidth = targetW,
                    targetHeight = targetH,
                )
                transferred = true
                DesktopAnimatedMediaStream(
                    originalWidth = srcInfo.width,
                    originalHeight = srcInfo.height,
                    targetWidth = targetW,
                    targetHeight = targetH,
                    frameCount = limit,
                    durationsMs = durations,
                    backend = backend,
                )
            } finally {
                if (!transferred) {
                    runCatching { codec?.close() }
                    runCatching { data.close() }
                }
            }
        }.getOrNull()
    }
}

private class AnimatedFramesPainter(
    private val frames: List<ImageBitmap>,
    private val frameIndexState: State<Int>,
) : Painter() {
    private val firstFrame = frames.first()
    private var painterAlpha: Float = 1f
    private var painterColorFilter: ColorFilter? = null

    override val intrinsicSize: Size = Size(firstFrame.width.toFloat(), firstFrame.height.toFloat())

    override fun applyAlpha(alpha: Float): Boolean {
        painterAlpha = alpha
        return true
    }

    override fun applyColorFilter(colorFilter: ColorFilter?): Boolean {
        painterColorFilter = colorFilter
        return true
    }

    override fun DrawScope.onDraw() {
        val idx = frameIndexState.value.coerceIn(0, frames.lastIndex)
        val bmp = frames[idx]
        val dstW = size.width.roundToInt().coerceAtLeast(1)
        val dstH = size.height.roundToInt().coerceAtLeast(1)
        drawImage(
            image = bmp,
            dstSize = IntSize(dstW, dstH),
            alpha = painterAlpha,
            colorFilter = painterColorFilter,
            filterQuality = FilterQuality.Medium,
        )
    }
}

object DesktopImageLoaderHolder {
    private val httpClientInitialized = AtomicBoolean(false)
    private val httpClient: OkHttpClient by lazy {
        httpClientInitialized.set(true)
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val reqBuilder = req.newBuilder()
                var modified = false
                if (req.header("User-Agent") == null) {
                    reqBuilder.header("User-Agent", MediaCacheManager.BROWSER_USER_AGENT)
                    modified = true
                }
                if (req.header("Referer") == null) {
                    QqImageUrlPolicy.resolveImageReferer(req.url.toString())?.let { referer ->
                        reqBuilder.header("Referer", referer)
                        modified = true
                    }
                }
                chain.proceed(if (modified) reqBuilder.build() else req)
            }
            .build()
    }

    @Volatile
    private var defaultCacheRootDir: File? = null

    @Volatile
    private var cachedLoader: ImageLoader? = null

    fun registerCacheRootDir(cacheRootDir: File) {
        defaultCacheRootDir = cacheRootDir
        if (dataUriCachePrunedOnStartup.compareAndSet(false, true)) {
            mediaFileIoScope.launch {
                runCatching { pruneDataUriImageCacheDir() }
            }
        }
    }

    internal fun getOrCreateIfConfigured(): ImageLoader? {
        cachedLoader?.let { return it }
        val root = defaultCacheRootDir ?: return null
        return getOrCreate(root)
    }

    fun getOrCreate(cacheRootDir: File): ImageLoader {
        defaultCacheRootDir = cacheRootDir
        cachedLoader?.let { return it }
        return synchronized(this) {
            cachedLoader ?: ImageLoader.Builder(PlatformContext.INSTANCE)
                .components {
                    add(OkHttpNetworkFetcherFactory(callFactory = { httpClient }))
                }
                .memoryCache {
                    MemoryCache.Builder()
                        .maxSizeBytes(16L * 1024L * 1024L)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(cacheRootDir, "image_cache").toOkioPath())
                        .maxSizeBytes(256L * 1024L * 1024L)
                        .build()
                }
                .crossfade(false)
                .build()
                .also { cachedLoader = it }
        }
    }

    fun trimMemory(
        aggressive: Boolean = false,
        deepHibernation: Boolean = false,
    ) {
        val isDeep = deepHibernation
        val isTier1 = aggressive && !isDeep
        if (aggressive || isDeep) {
            animatedFramesCache.clear()
            bundledFaceAnimCache.clear()
        } else {
            animatedFramesCache.trimToBytes(4L * 1024L * 1024L)
        }
        trimDesktopLottieCache(aggressive = isDeep)
        DesktopVideoPosterManager.trimMemory(aggressive = isDeep)
        DesktopAudioDecoder.trimMemory(aggressive = aggressive || isDeep)
        trimMarkdownUiCaches(aggressive = isDeep)
        trimRichTextSegmentCache(aggressive = isDeep)
        trimRoomPreviewTextCache(aggressive = isDeep)
        when {
            isDeep -> {
                // Tier 2 deep hibernation (after 3 min hidden/minimized): evict heavy photos while
                // preserving up to 2 MiB of tiny <=96px avatars & QQ faces for zero restore flash.
                staticBitmapCache.trimToBytesEvictingLargeFirst(
                    targetBytes = 2L * 1024L * 1024L,
                    smallEntryMaxBytes = TINY_STATIC_PRESERVE_MAX_BYTES,
                )
                bundledFaceCache.trimToBytesEvictingLargeFirst(
                    targetBytes = 1L * 1024L * 1024L,
                    smallEntryMaxBytes = TINY_STATIC_PRESERVE_MAX_BYTES,
                )
                resolvedFileIndex.clear()
                staticOnlyFileCache.clear()
                clearAiAvatarBitmapCache()
                mediaFileIoScope.launch {
                    runCatching {
                        pruneDataUriImageCacheDir(
                            deleteAll = false,
                            maxAgeMs = 10L * 60L * 1000L,
                            maxTotalBytes = 8L * 1024L * 1024L,
                        )
                    }
                }
            }
            isTier1 -> {
                // Tier 1 immediate minimize/tray: keep 12 MiB static viewport & 4 MiB QQ faces warm
                // so Frame-1 restore never flashes blank!
                staticBitmapCache.trimToBytes(12L * 1024L * 1024L)
                bundledFaceCache.trimToBytes(4L * 1024L * 1024L)
            }
            else -> {
                // Foreground moderate trim: preserve smooth HiDPI scroll-back window (16 MiB).
                staticBitmapCache.trimToBytes(16L * 1024L * 1024L)
                bundledFaceCache.trimToBytes(4L * 1024L * 1024L)
            }
        }
        cachedLoader?.let { loader ->
            runCatching { loader.memoryCache?.clear() }
        }
        if (httpClientInitialized.get()) {
            mediaFileIoScope.launch {
                runCatching { httpClient.connectionPool.evictAll() }
            }
        }
        // Only purge Skia's global font strike cache on Tier 2 deep hibernation so short minimizes
        // and foreground trims NEVER force CJK glyph re-rasterization jank!
        runCatching {
            if (isDeep) {
                Graphics.purgeAllCaches()
            } else {
                Graphics.purgeResourceCache()
            }
        }
    }

    fun clearAll() {
        staticBitmapCache.clear()
        animatedFramesCache.clear()
        bundledFaceCache.clear()
        bundledFaceAnimCache.clear()
        resolvedFileIndex.clear()
        staticOnlyFileCache.clear()
        clearAiAvatarBitmapCache()
        clearDesktopLottieCache()
        DesktopVideoPosterManager.clear()
        DesktopAudioDecoder.clearCache()
        trimMarkdownUiCaches(aggressive = true)
        trimRichTextSegmentCache(aggressive = true)
        trimRoomPreviewTextCache(aggressive = true)
        cachedLoader?.let { loader ->
            runCatching { loader.memoryCache?.clear() }
            runCatching { loader.diskCache?.clear() }
        }
        if (httpClientInitialized.get()) {
            mediaFileIoScope.launch {
                runCatching { httpClient.connectionPool.evictAll() }
            }
        }
        mediaFileIoScope.launch {
            runCatching { pruneDataUriImageCacheDir(deleteAll = true) }
        }
        runCatching { Graphics.purgeAllCaches() }
    }

    fun evictCacheKeys(cacheKeys: Set<String>) {
        if (cacheKeys.isEmpty()) return
        val normalizedKeys = LinkedHashSet<String>(cacheKeys.size * 3)
        for (raw in cacheKeys) {
            val key = raw.trim()
            if (key.isEmpty()) continue
            normalizedKeys.add(key)
            val base = key.removeSuffix(":thumb720").removeSuffix(":vposter")
            if (base.isNotEmpty() && base != key) {
                normalizedKeys.add(base)
            } else if (base == key) {
                normalizedKeys.add(MediaCacheKey.thumbnailKeyFor(key))
                normalizedKeys.add(MediaCacheKey.videoPosterKeyFor(key))
            }
        }
        if (normalizedKeys.isEmpty()) return

        val evictedFilePaths = HashSet<String>(normalizedKeys.size)
        resolvedFileIndex.removeIf { logicalKey, info ->
            val keyPart = logicalKey.substringBefore('|')
            val matched = keyPart in normalizedKeys ||
                (info.file.name.length >= 9 && normalizedKeys.any { key ->
                    MediaCacheKey.matchesOwnedLocalFileName(key, info.file.name)
                })
            if (matched) {
                evictedFilePaths.add(info.filePath)
            }
            matched
        }

        fun matchesEvictedFile(decodedKey: String): Boolean {
            val pathPart = decodedKey.substringBefore('@')
            if (pathPart.isEmpty()) return false
            if (pathPart in evictedFilePaths) return true
            val fileName = pathPart.substringAfterLast('/').substringAfterLast('\\')
            if (fileName.length < 9) return false
            return normalizedKeys.any { key -> MediaCacheKey.matchesOwnedLocalFileName(key, fileName) }
        }

        staticBitmapCache.removeIf { decodedKey, _ -> matchesEvictedFile(decodedKey) }
        animatedFramesCache.removeIf { decodedKey, _ -> matchesEvictedFile(decodedKey) }
        staticOnlyFileCache.removeIf { stampKey, _ -> matchesEvictedFile(stampKey) }

        cachedLoader?.memoryCache?.let { memCache ->
            runCatching {
                val keysToRemove = memCache.keys.filter { memKey ->
                    val rawKey = memKey.key
                    normalizedKeys.any { k ->
                        rawKey == k ||
                            rawKey.startsWith("${k}_") ||
                            rawKey.startsWith("$k:") ||
                            rawKey.startsWith("$k@")
                    }
                }
                for (memKey in keysToRemove) {
                    memCache.remove(memKey)
                }
            }
        }
    }

    internal fun currentStaticBitmapCacheBytes(): Long = staticBitmapCache.currentBytes()
    internal fun currentAnimatedFramesCacheBytes(): Long = animatedFramesCache.currentBytes()
    internal fun currentBundledFaceCacheBytes(): Long = bundledFaceCache.currentBytes()
    internal fun isCoilLoaderInitialized(): Boolean = cachedLoader != null

    internal fun downloadRemoteImageBytes(
        url: String,
        maxBytes: Long = 28L * 1024L * 1024L,
    ): Pair<ByteArray, String>? = runCatching {
        val req = okhttp3.Request.Builder()
            .url(url)
            .get()
            .build()
        httpClient.newCall(req).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            val body = response.body ?: return@runCatching null
            val bytes = body.byteStream().use { stream ->
                readBoundedBytesOrThrow(stream, maxBytes, "图片体积超过限制")
            }
            if (bytes.isEmpty()) return@runCatching null
            if (ImageContainerInspector.inspectBytes(bytes) == ImageContainerKind.UNKNOWN) {
                return@runCatching null
            }
            val contentType = response.header("Content-Type")
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase(Locale.US)
                .orEmpty()
            val resolvedMime = ImageContainerInspector.sniffMimeType(bytes)
                ?: contentType.takeIf { it.startsWith("image/") }
                ?: "image/png"
            bytes to resolvedMime
        }
    }.getOrNull()
}

private val bundledFaceCache = ByteBudgetLruCache<Long, ImageBitmap>(
    maxBytes = 8L * 1024L * 1024L,
    maxEntries = 192,
) { it.width.toLong() * it.height.toLong() * 4L }

private val bundledFaceAnimCache = ByteBudgetLruCache<Long, DecodedAnimationFrames>(
    maxBytes = 2L * 1024L * 1024L,
    maxEntries = 24,
) { it.byteSize }

private val bundledStaticOnlyFaceIds = ConcurrentHashMap.newKeySet<Int>()

fun loadBundledQqFaceBytes(faceId: Int): ByteArray? {
    val resourceName = String.format(Locale.US, "/qq_faces/%03d.webp", faceId)
    return DesktopImageLoaderHolder::class.java.getResourceAsStream(resourceName)?.use { it.readBytes() }
}

fun peekBundledQqFaceBitmap(faceId: Int, targetSizePx: Int = 128): ImageBitmap? {
    val safeTarget = targetSizePx.coerceIn(32, 128)
    return bundledFaceCache.get(packQqFaceCacheKey(faceId, safeTarget))
}

fun loadBundledQqFaceBitmap(faceId: Int, targetSizePx: Int = 128): ImageBitmap? {
    val safeTarget = targetSizePx.coerceIn(32, 128)
    val key = packQqFaceCacheKey(faceId, safeTarget)
    bundledFaceCache.get(key)?.let { return it }
    val bytes = loadBundledQqFaceBytes(faceId) ?: return null
    val bmp = if (safeTarget >= 128) {
        runCatching {
            SkiaImage.makeFromEncoded(bytes).use { it.toComposeImageBitmap() }
        }.getOrNull()
    } else {
        decodeSkiaStaticImage(bytes, safeTarget)?.bitmap
    } ?: return null
    bundledFaceCache.put(key, bmp)
    return bmp
}

internal suspend fun loadBundledQqFaceBitmapAsync(faceId: Int, targetSizePx: Int = 128): ImageBitmap? {
    val safeTarget = targetSizePx.coerceIn(32, 128)
    val key = packQqFaceCacheKey(faceId, safeTarget)
    bundledFaceCache.get(key)?.let { return it }
    return bundledFaceFlights.execute(key) {
        bundledFaceCache.get(key) ?: loadBundledQqFaceBitmap(faceId, safeTarget)
    }
}

suspend fun prewarmBundledQqFaceBitmaps(faceIds: Collection<Int>, targetSizePx: Int = 128) {
    if (faceIds.isEmpty()) return
    val safeTarget = targetSizePx.coerceIn(32, 128)
    withContext(mediaDecodeDispatcher) {
        for (faceId in faceIds) {
            if (bundledFaceCache.get(packQqFaceCacheKey(faceId, safeTarget)) == null) {
                loadBundledQqFaceBitmap(faceId, safeTarget)
            }
        }
    }
}

internal fun loadBundledQqFaceAnimation(faceId: Int, targetSizePx: Int = 128): DecodedAnimationFrames? {
    val safeTarget = targetSizePx.coerceIn(32, 128)
    val key = packQqFaceCacheKey(faceId, safeTarget)
    bundledFaceAnimCache.get(key)?.let { return it }
    if (faceId in bundledStaticOnlyFaceIds) return null
    val bytes = loadBundledQqFaceBytes(faceId) ?: return null
    val anim = decodeAnimatedFramesIfNeeded(
        bytes = bytes,
        maxFrames = 180,
        maxDimensionPx = safeTarget,
        maxTotalBytes = 8L * 1024L * 1024L,
    )
    if (anim != null && anim.frames.size > 1) {
        if (anim.byteSize <= STREAMING_TINY_FAST_PATH_MAX_BYTES) {
            bundledFaceAnimCache.put(key, anim)
        }
        if (bundledFaceCache.get(key) == null && anim.frames.isNotEmpty()) {
            bundledFaceCache.put(key, anim.frames.first())
        }
        return anim
    }
    bundledStaticOnlyFaceIds.add(faceId)
    return null
}

private suspend fun loadBundledQqFaceTinyAnimationAsync(
    faceId: Int,
    targetSizePx: Int,
): DecodedAnimationFrames? {
    val safeTarget = targetSizePx.coerceIn(32, 128)
    val key = packQqFaceCacheKey(faceId, safeTarget)
    bundledFaceAnimCache.get(key)?.let { return it }
    if (faceId in bundledStaticOnlyFaceIds) return null
    return bundledFaceAnimFlights.execute(key) {
        bundledFaceAnimCache.get(key)?.let { return@execute it }
        val bytes = loadBundledQqFaceBytes(faceId) ?: return@execute null
        val anim = decodeAnimatedFramesIfNeeded(
            bytes = bytes,
            maxFrames = 180,
            maxDimensionPx = safeTarget,
            maxTotalBytes = STREAMING_TINY_FAST_PATH_MAX_BYTES,
        )
        if (anim != null && anim.frames.size > 1 && anim.byteSize <= STREAMING_TINY_FAST_PATH_MAX_BYTES) {
            bundledFaceAnimCache.put(key, anim)
            if (bundledFaceCache.get(key) == null && anim.frames.isNotEmpty()) {
                bundledFaceCache.put(key, anim.frames.first())
            }
            anim
        } else {
            null
        }
    }
}

@Composable
fun BundledQqFace(
    faceId: Int,
    contentDescription: String?,
    animated: Boolean = true,
    targetSizeDp: Dp = Dp.Unspecified,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val targetSizePx = remember(targetSizeDp, density) {
        if (targetSizeDp.isSpecified) {
            quantizeQqFaceDimensionPx(targetSizeDp.value, density)
        } else {
            128
        }
    }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val isHibernating = LocalWindowHibernating.current
    val isDeepHibernating = LocalWindowDeepHibernating.current
    val hibernationEpoch = DesktopHibernationSignal.epoch.longValue
    val scrollMotion = LocalChatScrollMotion.current
    var isVisibleOnScreen by remember { mutableStateOf(true) }
    var animPlaybackAllowed by remember { mutableStateOf(!isHibernating && windowFocused && isVisibleOnScreen) }

    LaunchedEffect(animated, isHibernating, windowFocused, isVisibleOnScreen) {
        if (!animated || isHibernating) {
            animPlaybackAllowed = false
        } else if (windowFocused && isVisibleOnScreen) {
            animPlaybackAllowed = true
        } else {
            delay(ANIMATION_IDLE_RELEASE_DEBOUNCE_MS)
            animPlaybackAllowed = false
        }
    }

    val isTinyFace = targetSizePx <= TINY_STATIC_PRESERVE_MAX_DIM_PX
    var staticBmp by remember(faceId, targetSizePx) {
        mutableStateOf(
            if (isDeepHibernating && !isTinyFace) null else peekBundledQqFaceBitmap(faceId, targetSizePx),
        )
    }
    var tinyAnimFrames by remember(faceId, targetSizePx, animated) {
        mutableStateOf(
            if (animated && !isHibernating) {
                bundledFaceAnimCache.get(packQqFaceCacheKey(faceId, targetSizePx))
            } else {
                null
            },
        )
    }
    val displayBuffer = remember(faceId, targetSizePx) { StreamingDisplayRingBuffer() }
    var streamingActive by remember(faceId, targetSizePx) { mutableStateOf(false) }
    var evictedWhileOffscreen by remember(faceId, targetSizePx) { mutableStateOf(false) }

    DisposableEffect(displayBuffer) {
        onDispose {
            displayBuffer.clearOnUiThread()
        }
    }

    LaunchedEffect(isHibernating, isDeepHibernating, isVisibleOnScreen) {
        if (!isHibernating && !isDeepHibernating && isVisibleOnScreen && evictedWhileOffscreen) {
            evictedWhileOffscreen = false
        }
    }

    LaunchedEffect(isHibernating, isDeepHibernating, hibernationEpoch) {
        if (isDeepHibernating) {
            tinyAnimFrames = null
            streamingActive = false
            displayBuffer.clearOnUiThread()
            if (!isVisibleOnScreen || !isTinyFace) {
                staticBmp = null
                evictedWhileOffscreen = true
            }
        } else if (isHibernating) {
            // Tier 1: release animated stream immediately, keep visible static QQ face warm for zero-flash restore.
            tinyAnimFrames = null
            streamingActive = false
            displayBuffer.clearOnUiThread()
            if (!isVisibleOnScreen) {
                staticBmp = null
                evictedWhileOffscreen = true
            }
        } else if (hibernationEpoch > 0L && !isVisibleOnScreen) {
            tinyAnimFrames = null
            streamingActive = false
            displayBuffer.clearOnUiThread()
            staticBmp = null
            evictedWhileOffscreen = true
        }
    }

    LaunchedEffect(faceId, targetSizePx, isHibernating, isDeepHibernating, isVisibleOnScreen, evictedWhileOffscreen) {
        if (isHibernating || isDeepHibernating) return@LaunchedEffect
        if (evictedWhileOffscreen && !isVisibleOnScreen) return@LaunchedEffect
        if (staticBmp == null) {
            val loaded = loadBundledQqFaceBitmapAsync(faceId, targetSizePx)
            if (loaded != null) {
                staticBmp = loaded
                DesktopMediaDecodeClock.bump()
            }
        }
    }

    LaunchedEffect(faceId, targetSizePx, animated, animPlaybackAllowed, isHibernating, scrollMotion) {
        if (!animated || !animPlaybackAllowed || isHibernating || faceId in bundledStaticOnlyFaceIds) {
            tinyAnimFrames = null
            if (streamingActive) {
                streamingActive = false
                displayBuffer.clearOnUiThread()
            }
            return@LaunchedEffect
        }
        val cacheKey = packQqFaceCacheKey(faceId, targetSizePx)
        bundledFaceAnimCache.get(cacheKey)?.let { cached ->
            tinyAnimFrames = cached
            if (streamingActive) {
                streamingActive = false
                displayBuffer.clearOnUiThread()
            }
            if (staticBmp == null && cached.frames.isNotEmpty()) {
                staticBmp = cached.frames.first()
                DesktopMediaDecodeClock.bump()
            }
            return@LaunchedEffect
        }

        scrollMotion?.awaitSettled()
        if (!isActive || !animPlaybackAllowed || isHibernating) return@LaunchedEffect

        val streamRef = AtomicReference<DesktopAnimatedMediaStream?>(null)
        val pendingFrameRef = AtomicReference<SkiaImage?>(null)
        try {
            val stream = withContext(animatedStreamDispatcher) {
                val bytes = loadBundledQqFaceBytes(faceId) ?: return@withContext null
                val opened = DesktopAnimatedMediaStream.open(
                    bytes = bytes,
                    maxFrames = 180,
                    maxDimensionPx = targetSizePx,
                ) ?: return@withContext null
                if (!isActive) {
                    opened.close()
                    return@withContext null
                }
                streamRef.getAndSet(opened)?.let { prev ->
                    if (prev !== opened) prev.close()
                }
                opened
            }
            if (stream == null) {
                if (isActive) {
                    bundledStaticOnlyFaceIds.add(faceId)
                }
                return@LaunchedEffect
            }

            if (stream.estimatedFullSequenceBytes <= STREAMING_TINY_FAST_PATH_MAX_BYTES) {
                streamRef.getAndSet(null)?.close()
                val tiny = loadBundledQqFaceTinyAnimationAsync(faceId, targetSizePx)
                if (tiny != null && isActive && animPlaybackAllowed && !isHibernating) {
                    tinyAnimFrames = tiny
                    if (staticBmp == null && tiny.frames.isNotEmpty()) {
                        staticBmp = tiny.frames.first()
                    }
                }
                return@LaunchedEffect
            }

            streamingActive = true
            var frameIdx = 0
            while (isActive && animPlaybackAllowed && !isHibernating) {
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                    if (!isActive || !animPlaybackAllowed || isHibernating) break
                }
                val count = stream.effectiveFrameCount
                if (count <= 1) break
                val dur = withContext(animatedStreamDispatcher) {
                    val decoded = stream.decodeFrame(frameIdx) ?: return@withContext null
                    if (!isActive) {
                        runCatching { decoded.image.close() }
                        return@withContext null
                    }
                    val stale = pendingFrameRef.getAndSet(decoded.image)
                    if (stale != null && stale !== decoded.image) {
                        runCatching { stale.close() }
                    }
                    decoded.delayMs
                } ?: break
                val readyImg = pendingFrameRef.getAndSet(null)
                if (readyImg != null) {
                    displayBuffer.swapOnUiThread(readyImg)
                }
                val nowMs = System.nanoTime() / 1_000_000L
                delay(computeAlignedFrameDelayMs(dur, nowMs))
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                }
                val nextCount = stream.effectiveFrameCount
                if (nextCount <= 1) break
                frameIdx = (frameIdx + 1) % nextCount
            }
        } finally {
            pendingFrameRef.getAndSet(null)?.let { runCatching { it.close() } }
            streamRef.getAndSet(null)?.close()
            streamingActive = false
            displayBuffer.clearOnUiThread()
        }
    }

    val visibilityModifier = modifier.onLayoutRectChanged(
        throttleMillis = 120L,
        debounceMillis = 120L,
    ) { bounds ->
        val visible = bounds.fractionVisibleInWindow() > 0f
        if (isVisibleOnScreen != visible) {
            isVisibleOnScreen = visible
        }
    }

    val activeTinyAnim = tinyAnimFrames
    if (animated && activeTinyAnim != null && activeTinyAnim.frames.size > 1 && animPlaybackAllowed) {
        val frameIdxState = remember(activeTinyAnim) { mutableIntStateOf(0) }
        val painter = remember(activeTinyAnim) { AnimatedFramesPainter(activeTinyAnim.frames, frameIdxState) }
        val shouldPlay = windowFocused && isVisibleOnScreen && !isHibernating
        LaunchedEffect(activeTinyAnim, shouldPlay, scrollMotion) {
            if (!shouldPlay) return@LaunchedEffect
            while (isActive) {
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                }
                val dur = activeTinyAnim.durationsMs.getOrElse(frameIdxState.intValue) { 60L }
                val nowMs = System.nanoTime() / 1_000_000L
                delay(computeAlignedFrameDelayMs(dur, nowMs))
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                }
                frameIdxState.intValue = (frameIdxState.intValue + 1) % activeTinyAnim.frames.size
            }
        }
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = visibilityModifier,
        )
    } else if (animated && streamingActive) {
        val painter = remember(displayBuffer, staticBmp, targetSizePx) {
            StreamingAnimationPainter(
                displayBuffer = displayBuffer,
                fallbackBitmap = staticBmp,
                intrinsicWidth = staticBmp?.width ?: targetSizePx,
                intrinsicHeight = staticBmp?.height ?: targetSizePx,
            )
        }
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = visibilityModifier,
        )
    } else if (staticBmp != null) {
        Image(
            bitmap = staticBmp!!,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.Medium,
            modifier = visibilityModifier,
        )
    } else {
        Box(modifier = visibilityModifier)
    }
}

internal data class DecodedStaticImage(
    val bitmap: ImageBitmap,
    val originalWidth: Int,
    val originalHeight: Int,
    val isAnimated: Boolean = false,
) {
    val byteSize: Long
        get() = bitmap.width.toLong() * bitmap.height.toLong() * 4L
}

internal data class DecodedAnimationFrames(
    val width: Int,
    val height: Int,
    val frames: List<ImageBitmap>,
    val durationsMs: List<Long>,
    val byteSize: Long = frames.sumOf { it.width.toLong() * it.height.toLong() * 4L },
)

internal data class DecodedMediaReport(
    val width: Int,
    val height: Int,
    val isAnimated: Boolean,
)

internal fun resolveDecodedMediaReport(
    activeAnim: DecodedAnimationFrames?,
    activeStatic: DecodedStaticImage?,
): DecodedMediaReport? {
    if (activeAnim != null && activeAnim.width > 0 && activeAnim.height > 0) {
        return DecodedMediaReport(
            width = activeAnim.width,
            height = activeAnim.height,
            isAnimated = true,
        )
    }
    if (activeStatic != null && activeStatic.originalWidth > 0 && activeStatic.originalHeight > 0) {
        return DecodedMediaReport(
            width = activeStatic.originalWidth,
            height = activeStatic.originalHeight,
            isAnimated = activeStatic.isAnimated,
        )
    }
    return null
}

internal fun buildDecodedMediaCacheKey(
    filePath: String,
    fileLength: Long,
    lastModifiedMs: Long,
    maxDimensionPx: Int,
): String = "$filePath@$fileLength@$lastModifiedMs@$maxDimensionPx"

internal const val STATIC_BITMAP_CACHE_MAX_BYTES = 40L * 1024L * 1024L
internal const val ANIMATED_FRAMES_CACHE_MAX_BYTES = 8L * 1024L * 1024L

private val staticBitmapCache = ByteBudgetLruCache<String, DecodedStaticImage>(
    maxBytes = STATIC_BITMAP_CACHE_MAX_BYTES,
    maxEntries = 240,
) { it.byteSize }

private val animatedFramesCache = ByteBudgetLruCache<String, DecodedAnimationFrames>(
    maxBytes = ANIMATED_FRAMES_CACHE_MAX_BYTES,
    maxEntries = 36,
) { it.byteSize }

internal suspend fun loadCachedLocalStaticBitmap(
    filePath: String,
    maxDimensionPx: Int,
): ImageBitmap? {
    if (filePath.isBlank()) return null
    val info = withContext(mediaFileIoDispatcher) {
        val file = File(filePath)
        if (!file.exists() || !file.isFile) return@withContext null
        val len = file.length()
        if (len <= 0L) return@withContext null
        ResolvedLocalFileInfo(file, file.absolutePath, len, file.lastModified())
    } ?: return null
    val cacheKey = buildDecodedMediaCacheKey(info.filePath, info.fileLength, info.lastModifiedMs, maxDimensionPx)
    staticBitmapCache.get(cacheKey)?.let { return it.bitmap }
    val decoded = staticDecodeFlights.execute(cacheKey) {
        staticBitmapCache.get(cacheKey)?.let { return@execute it }
        val bytes = runCatching { info.file.readBytes() }.getOrNull() ?: return@execute null
        decodeStaticOrFirstFrame(bytes, maxDimensionPx)?.also { staticBitmapCache.put(cacheKey, it) }
    }
    return decoded?.bitmap
}

internal fun detectImageExtension(bytes: ByteArray): String =
    ImageContainerInspector.inspectBytes(bytes).canonicalExtension.ifEmpty { "png" }

internal fun computeDownsampledSize(
    width: Int,
    height: Int,
    maxDimensionPx: Int,
): Pair<Int, Int> {
    if (width <= 0 || height <= 0 || maxDimensionPx <= 0) {
        return width.coerceAtLeast(1) to height.coerceAtLeast(1)
    }
    if (width <= maxDimensionPx && height <= maxDimensionPx) {
        return width to height
    }
    val maxPixels = maxDimensionPx.toDouble() * maxDimensionPx.toDouble()
    val hardMaxEdge = (maxDimensionPx * 2).coerceAtMost(4096)
    val areaScale = sqrt(maxPixels / (width.toDouble() * height.toDouble()))
    val edgeScale = hardMaxEdge.toDouble() / maxOf(width, height).toDouble()
    val scale = minOf(1.0, areaScale, edgeScale)
    return (width * scale).roundToInt().coerceAtLeast(1) to
        (height * scale).roundToInt().coerceAtLeast(1)
}

internal fun decodeStaticOrFirstFrame(
    bytes: ByteArray,
    maxDimensionPx: Int = DEFAULT_STATIC_MAX_DIMENSION_PX,
): DecodedStaticImage? {
    decodeSkiaStaticImage(bytes, maxDimensionPx)?.let { return it }
    if (ImageContainerInspector.isGifHeader(bytes, bytes.size)) {
        val repaired = GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(bytes)
        if (repaired != null) {
            decodeSkiaStaticImage(repaired, maxDimensionPx)?.let { return it }
        }
        decodeFirstFrameViaSkiaCodec(repaired ?: bytes, maxDimensionPx)?.let { return it }
        if (repaired != null) {
            decodeFirstFrameViaSkiaCodec(bytes, maxDimensionPx)?.let { return it }
        }
    }
    return null
}

private fun decodeSkiaStaticImage(
    bytes: ByteArray,
    maxDimensionPx: Int,
): DecodedStaticImage? = runCatching {
    SkiaImage.makeFromEncoded(bytes).use { img ->
        val origW = img.width
        val origH = img.height
        if (origW <= 0 || origH <= 0) return@use null
        val (targetW, targetH) = computeDownsampledSize(origW, origH, maxDimensionPx)
        val bitmap = if (targetW == origW && targetH == origH) {
            img.toComposeImageBitmap()
        } else {
            val dstBmp = Bitmap()
            var transferred = false
            try {
                dstBmp.allocPixels(ImageInfo.makeN32Premul(targetW, targetH))
                dstBmp.erase(0)
                val scaledDirectly = dstBmp.peekPixels()?.use { dstPixmap ->
                    img.scalePixels(dstPixmap, SamplingMode.MITCHELL, false)
                } == true
                if (scaledDirectly) {
                    dstBmp.notifyPixelsChanged()
                } else {
                    SkiaCanvas(dstBmp).use { canvas ->
                        Paint().use { paint ->
                            canvas.drawImageRect(
                                image = img,
                                src = Rect.makeWH(origW.toFloat(), origH.toFloat()),
                                dst = Rect.makeWH(targetW.toFloat(), targetH.toFloat()),
                                samplingMode = SamplingMode.MITCHELL,
                                paint = paint,
                                strict = false,
                            )
                        }
                    }
                }
                dstBmp.setImmutable()
                transferred = true
                dstBmp.asComposeImageBitmap()
            } finally {
                if (!transferred) {
                    dstBmp.close()
                }
            }
        }
        DecodedStaticImage(
            bitmap = bitmap,
            originalWidth = origW,
            originalHeight = origH,
            isAnimated = ImageContainerInspector.isAnimatedImageBytes(bytes),
        )
    }
}.getOrNull()

private fun decodeFirstFrameViaSkiaCodec(
    bytes: ByteArray,
    maxDimensionPx: Int,
): DecodedStaticImage? = runCatching {
    Data.makeFromBytes(bytes).use { data ->
        Codec.makeFromData(data).use { codec ->
            val srcInfo = codec.imageInfo
            if (srcInfo.width <= 0 || srcInfo.height <= 0) return@use null
            val decodeInfo = ImageInfo.makeN32Premul(srcInfo.width, srcInfo.height)
            val (targetW, targetH) = computeDownsampledSize(srcInfo.width, srcInfo.height, maxDimensionPx)
            val bmp = Bitmap()
            var transferred = false
            try {
                bmp.allocPixels(decodeInfo)
                bmp.erase(0)
                codec.readPixels(bmp, 0)
                val frameBitmap = if (targetW == srcInfo.width && targetH == srcInfo.height) {
                    bmp.setImmutable()
                    transferred = true
                    bmp.asComposeImageBitmap()
                } else {
                    bitmapToFrameImageBitmap(
                        src = bmp,
                        srcWidth = srcInfo.width,
                        srcHeight = srcInfo.height,
                        targetW = targetW,
                        targetH = targetH,
                    )
                }
                DecodedStaticImage(
                    bitmap = frameBitmap,
                    originalWidth = srcInfo.width,
                    originalHeight = srcInfo.height,
                    isAnimated = true,
                )
            } finally {
                if (!transferred) {
                    bmp.close()
                }
            }
        }
    }
}.getOrNull()

internal fun decodeAnimatedFramesIfNeeded(
    bytes: ByteArray,
    maxFrames: Int = DEFAULT_ANIMATED_MAX_FRAMES,
    maxDimensionPx: Int = DEFAULT_ANIMATED_MAX_DIMENSION_PX,
    maxTotalBytes: Long = DEFAULT_ANIMATED_MAX_TOTAL_BYTES,
): DecodedAnimationFrames? {
    val kind = ImageContainerInspector.inspectBytes(bytes)
    if (kind == ImageContainerKind.APNG) {
        return decodeApngAnimationFrames(
            bytes = bytes,
            maxFrames = maxFrames,
            maxDimensionPx = maxDimensionPx,
            maxTotalBytes = maxTotalBytes,
        )
    }
    if (kind != ImageContainerKind.GIF &&
        kind != ImageContainerKind.ANIMATED_WEBP &&
        kind != ImageContainerKind.STATIC_WEBP
    ) {
        return null
    }
    val direct = decodeSkiaAnimationFrames(
        bytes = bytes,
        maxFrames = maxFrames,
        maxDimensionPx = maxDimensionPx,
        maxTotalBytes = maxTotalBytes,
    )
    if (direct != null) return direct
    if (kind == ImageContainerKind.GIF) {
        val repaired = GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(bytes)
        if (repaired != null) {
            return decodeSkiaAnimationFrames(
                bytes = repaired,
                maxFrames = maxFrames,
                maxDimensionPx = maxDimensionPx,
                maxTotalBytes = maxTotalBytes,
            )
        }
    }
    return null
}

private fun computeAnimatedTargetDimensions(
    width: Int,
    height: Int,
    frameCount: Int,
    maxDimensionPx: Int,
    maxTotalBytes: Long,
): Pair<Int, Int> {
    var (targetW, targetH) = computeDownsampledSize(width, height, maxDimensionPx)
    val estimatedBytes = frameCount.toLong() * targetW.toLong() * targetH.toLong() * 4L
    if (maxTotalBytes > 0L && estimatedBytes > maxTotalBytes) {
        val extraScale = sqrt(
            maxTotalBytes.toDouble() / (frameCount.toDouble() * targetW.toDouble() * targetH.toDouble() * 4.0),
        )
        targetW = (targetW * extraScale).roundToInt().coerceAtLeast(16)
        targetH = (targetH * extraScale).roundToInt().coerceAtLeast(16)
    }
    return targetW to targetH
}

private fun copyBitmapPixels(
    src: Bitmap,
    dst: Bitmap,
    reusablePaint: Paint? = null,
) {
    val copiedDirectly = src.peekPixels()?.use { srcPx ->
        dst.peekPixels()?.use { dstPx ->
            srcPx.readPixels(dstPx)
        }
    } == true
    if (copiedDirectly) {
        dst.notifyPixelsChanged()
        return
    }
    SkiaImage.makeFromBitmap(src).use { srcImg ->
        SkiaCanvas(dst).use { canvas ->
            val paint = reusablePaint ?: Paint()
            val prevBlend = paint.blendMode
            paint.blendMode = BlendMode.SRC
            try {
                canvas.drawImage(srcImg, 0f, 0f, paint)
            } finally {
                if (reusablePaint == null) {
                    paint.close()
                } else {
                    paint.blendMode = prevBlend
                }
            }
        }
    }
}

private fun snapshotBitmapToSkiaImage(
    src: Bitmap,
    srcWidth: Int,
    srcHeight: Int,
    targetW: Int,
    targetH: Int,
    scaledScratch: Bitmap? = null,
    reusablePaint: Paint? = null,
): SkiaImage {
    if (targetW == srcWidth && targetH == srcHeight) {
        // src is mutable, so SkiaImage.makeFromBitmap makes an independent immutable pixel copy.
        return SkiaImage.makeFromBitmap(src)
    }
    val dst = scaledScratch ?: Bitmap().apply {
        allocPixels(ImageInfo.makeN32Premul(targetW, targetH))
    }
    val sampling = selectAnimationScaleSamplingMode(srcWidth, srcHeight, targetW, targetH)
    try {
        dst.erase(0)
        val scaledDirectly = src.peekPixels()?.use { srcPx ->
            dst.peekPixels()?.use { dstPx ->
                srcPx.scalePixels(dstPx, sampling)
            }
        } == true
        if (scaledDirectly) {
            dst.notifyPixelsChanged()
        } else {
            SkiaImage.makeFromBitmap(src).use { frameSrc ->
                SkiaCanvas(dst).use { canvas ->
                    val paint = reusablePaint ?: Paint()
                    try {
                        canvas.drawImageRect(
                            image = frameSrc,
                            src = Rect.makeWH(srcWidth.toFloat(), srcHeight.toFloat()),
                            dst = Rect.makeWH(targetW.toFloat(), targetH.toFloat()),
                            samplingMode = sampling,
                            paint = paint,
                            strict = false,
                        )
                    } finally {
                        if (reusablePaint == null) paint.close()
                    }
                }
            }
        }
        return SkiaImage.makeFromBitmap(dst)
    } finally {
        if (scaledScratch == null) {
            dst.close()
        }
    }
}

private fun bitmapToFrameImageBitmap(
    src: Bitmap,
    srcWidth: Int,
    srcHeight: Int,
    targetW: Int,
    targetH: Int,
    reusablePaint: Paint? = null,
): ImageBitmap {
    val outBmp = Bitmap()
    var transferred = false
    try {
        if (targetW == srcWidth && targetH == srcHeight) {
            outBmp.allocPixels(src.imageInfo)
            copyBitmapPixels(src, outBmp, reusablePaint)
        } else {
            outBmp.allocPixels(ImageInfo.makeN32Premul(targetW, targetH))
            outBmp.erase(0)
            val sampling = selectAnimationScaleSamplingMode(srcWidth, srcHeight, targetW, targetH)
            val scaledDirectly = src.peekPixels()?.use { srcPx ->
                outBmp.peekPixels()?.use { dstPx ->
                    srcPx.scalePixels(dstPx, sampling)
                }
            } == true
            if (scaledDirectly) {
                outBmp.notifyPixelsChanged()
            } else {
                SkiaImage.makeFromBitmap(src).use { frameSrc ->
                    SkiaCanvas(outBmp).use { canvas ->
                        val paint = reusablePaint ?: Paint()
                        try {
                            canvas.drawImageRect(
                                image = frameSrc,
                                src = Rect.makeWH(srcWidth.toFloat(), srcHeight.toFloat()),
                                dst = Rect.makeWH(targetW.toFloat(), targetH.toFloat()),
                                samplingMode = sampling,
                                paint = paint,
                                strict = false,
                            )
                        } finally {
                            if (reusablePaint == null) paint.close()
                        }
                    }
                }
            }
        }
        outBmp.setImmutable()
        transferred = true
        return outBmp.asComposeImageBitmap()
    } finally {
        if (!transferred) {
            outBmp.close()
        }
    }
}

private fun decodeSkiaAnimationFrames(
    bytes: ByteArray,
    maxFrames: Int,
    maxDimensionPx: Int,
    maxTotalBytes: Long,
): DecodedAnimationFrames? = runCatching {
    Data.makeFromBytes(bytes).use { data ->
        Codec.makeFromData(data).use { codec ->
            val count = codec.frameCount
            if (count <= 1) return@use null
            val limit = count.coerceAtMost(maxFrames)
            val srcInfo = codec.imageInfo
            if (srcInfo.width <= 0 || srcInfo.height <= 0) return@use null
            // Allocate N32 + PREMUL instead of codec.imageInfo (which is OPAQUE whenever
            // frame 0 is opaque) so later transparent/delta frames never fail readPixels().
            val decodeInfo = ImageInfo.makeN32Premul(srcInfo.width, srcInfo.height)
            val (targetW, targetH) = computeAnimatedTargetDimensions(
                width = srcInfo.width,
                height = srcInfo.height,
                frameCount = limit,
                maxDimensionPx = maxDimensionPx,
                maxTotalBytes = maxTotalBytes,
            )
            val unscaled = targetW == srcInfo.width && targetH == srcInfo.height

            val frameInfos = Array(limit) { codec.getFrameInfo(it) }
            val lastNeededBy = IntArray(limit) { it }
            for (i in 0 until limit) {
                val req = frameInfos[i].requiredFrame
                if (req in 0 until i) {
                    lastNeededBy[req] = maxOf(lastNeededBy[req], i)
                }
            }

            val frames = ArrayList<ImageBitmap>(limit)
            val durations = ArrayList<Long>(limit)
            val rawBitmaps = arrayOfNulls<Bitmap>(limit)
            val recycledBitmaps = ArrayDeque<Bitmap>(2)
            val reusablePaint = Paint()
            try {
                for (i in 0 until limit) {
                    val frameInfo = frameInfos[i]
                    val req = frameInfo.requiredFrame
                    val canReusePriorInPlace = req in 0 until i && lastNeededBy[req] == i && rawBitmaps[req] != null
                    val prior = if (!canReusePriorInPlace && req in 0 until i) rawBitmaps[req] else null
                    val bmp = when {
                        canReusePriorInPlace -> {
                            val reused = rawBitmaps[req]!!
                            rawBitmaps[req] = null
                            reused
                        }
                        prior != null -> {
                            val dst = recycledBitmaps.removeLastOrNull() ?: Bitmap().apply { allocPixels(decodeInfo) }
                            copyBitmapPixels(prior, dst, reusablePaint)
                            dst
                        }
                        else -> recycledBitmaps.removeLastOrNull() ?: Bitmap().apply { allocPixels(decodeInfo) }
                    }
                    rawBitmaps[i] = bmp

                    val decodedOk = runCatching {
                        if (canReusePriorInPlace || prior != null) {
                            codec.readPixels(bmp, i, req)
                        } else {
                            bmp.erase(0)
                            codec.readPixels(bmp, i)
                        }
                    }.isSuccess
                    if (!decodedOk) {
                        rawBitmaps[i]?.close()
                        rawBitmaps[i] = null
                        break
                    }

                    if (unscaled && lastNeededBy[i] == i) {
                        bmp.setImmutable()
                        rawBitmaps[i] = null
                        frames.add(bmp.asComposeImageBitmap())
                    } else {
                        frames.add(
                            bitmapToFrameImageBitmap(
                                src = bmp,
                                srcWidth = srcInfo.width,
                                srcHeight = srcInfo.height,
                                targetW = targetW,
                                targetH = targetH,
                                reusablePaint = reusablePaint,
                            ),
                        )
                    }
                    val dur = frameInfo.duration.toLong().let { d ->
                        if (d < 20L) 100L else d
                    }
                    durations.add(dur)
                    for (j in 0..i) {
                        val doneBmp = rawBitmaps[j]
                        if (doneBmp != null && lastNeededBy[j] <= i) {
                            rawBitmaps[j] = null
                            if (recycledBitmaps.size < 2) {
                                recycledBitmaps.addLast(doneBmp)
                            } else {
                                doneBmp.close()
                            }
                        }
                    }
                }
            } finally {
                reusablePaint.close()
                rawBitmaps.forEach { it?.close() }
                recycledBitmaps.forEach { it.close() }
            }
            if (frames.size <= 1) null else DecodedAnimationFrames(srcInfo.width, srcInfo.height, frames, durations)
        }
    }
}.getOrNull()

private fun decodeApngAnimationFrames(
    bytes: ByteArray,
    maxFrames: Int,
    maxDimensionPx: Int,
    maxTotalBytes: Long,
): DecodedAnimationFrames? = runCatching {
    val stream = ApngCodec.parseStream(bytes, maxFrames = maxFrames) ?: return@runCatching null
    val canvasW = stream.canvasWidth
    val canvasH = stream.canvasHeight
    val (targetW, targetH) = computeAnimatedTargetDimensions(
        width = canvasW,
        height = canvasH,
        frameCount = stream.frameCount,
        maxDimensionPx = maxDimensionPx,
        maxTotalBytes = maxTotalBytes,
    )
    val canvasInfo = ImageInfo.makeN32Premul(canvasW, canvasH)
    val canvasBmp = Bitmap().apply {
        allocPixels(canvasInfo)
        erase(0)
    }
    var previousBackup: Bitmap? = null
    var subFrameBmp: Bitmap? = null
    val frames = ArrayList<ImageBitmap>(stream.frameCount)
    val durations = ArrayList<Long>(stream.frameCount)
    val srcPaint = Paint().apply { blendMode = BlendMode.SRC }
    val overPaint = Paint().apply { blendMode = BlendMode.SRC_OVER }
    val scalePaint = Paint()
    val canvas = SkiaCanvas(canvasBmp)
    var pngScratch = ByteArray(stream.maxFramePngBytes.coerceAtLeast(64))
    val crc = CRC32()
    try {
        for (i in 0 until stream.frameCount) {
            val frame = stream.frameMeta(i)
            if (frame.disposeOp == ApngDisposeOp.PREVIOUS) {
                val backup = previousBackup ?: Bitmap().apply { allocPixels(canvasInfo) }.also { previousBackup = it }
                copyBitmapPixels(canvasBmp, backup, srcPaint)
            }
            val needed = stream.framePngSize(i)
            if (pngScratch.size < needed) {
                pngScratch = ByteArray(needed)
            }
            val written = stream.writeFramePng(index = i, dst = pngScratch, crc = crc)
            val drew = runCatching {
                Data.makeFromBytes(pngScratch, 0, written).use { data ->
                    Codec.makeFromData(data).use { subCodec ->
                        val sw = subCodec.width
                        val sh = subCodec.height
                        if (sw <= 0 || sh <= 0) return@use false
                        val subBmp = subFrameBmp?.takeIf { it.width == sw && it.height == sh }
                            ?: Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(sw, sh)) }.also {
                                subFrameBmp?.close()
                                subFrameBmp = it
                            }
                        subBmp.erase(0)
                        subCodec.readPixels(subBmp)
                        SkiaImage.makeFromBitmap(subBmp).use { subImg ->
                            val fx = frame.xOffset.toFloat()
                            val fy = frame.yOffset.toFloat()
                            val fw = frame.width.toFloat()
                            val fh = frame.height.toFloat()
                            val dstRect = Rect.makeXYWH(fx, fy, fw, fh)
                            val srcRect = Rect.makeWH(subImg.width.toFloat(), subImg.height.toFloat())
                            if (frame.blendOp == ApngBlendOp.SOURCE) {
                                canvas.save()
                                canvas.clipRect(dstRect)
                                canvas.clear(0)
                                canvas.drawImageRect(
                                    image = subImg,
                                    src = srcRect,
                                    dst = dstRect,
                                    samplingMode = SamplingMode.LINEAR,
                                    paint = srcPaint,
                                    strict = false,
                                )
                                canvas.restore()
                            } else {
                                canvas.drawImageRect(
                                    image = subImg,
                                    src = srcRect,
                                    dst = dstRect,
                                    samplingMode = SamplingMode.LINEAR,
                                    paint = overPaint,
                                    strict = false,
                                )
                            }
                        }
                        true
                    }
                }
            }.getOrDefault(false)
            if (!drew) continue
            frames.add(bitmapToFrameImageBitmap(canvasBmp, canvasW, canvasH, targetW, targetH, scalePaint))
            durations.add(frame.delayMs)

            when (frame.disposeOp) {
                ApngDisposeOp.NONE -> Unit
                ApngDisposeOp.BACKGROUND -> {
                    canvas.save()
                    canvas.clipRect(
                        Rect.makeXYWH(
                            frame.xOffset.toFloat(),
                            frame.yOffset.toFloat(),
                            frame.width.toFloat(),
                            frame.height.toFloat(),
                        ),
                    )
                    canvas.clear(0)
                    canvas.restore()
                }
                ApngDisposeOp.PREVIOUS -> {
                    val saved = previousBackup
                    if (saved != null) {
                        copyBitmapPixels(saved, canvasBmp, srcPaint)
                    }
                }
            }
        }
    } finally {
        canvas.close()
        srcPaint.close()
        overPaint.close()
        scalePaint.close()
        subFrameBmp?.close()
        previousBackup?.close()
        canvasBmp.close()
    }
    if (frames.size <= 1) null else DecodedAnimationFrames(canvasW, canvasH, frames, durations)
}.getOrNull()

private fun peekMayBeAnimated(file: File): Boolean =
    ImageContainerInspector.inspectFile(file).mayBeAnimated

@Composable
private fun DefaultMediaErrorBox(
    compact: Boolean,
    onRetry: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clickable(onClick = onRetry)
            .padding(6.dp),
    ) {
        Icon(
            imageVector = MiuixIcons.Image,
            contentDescription = "重新加载",
            tint = liuli.onGlassSecondary.copy(alpha = 0.72f),
            modifier = Modifier.size(if (compact) 18.dp else 24.dp),
        )
        if (!compact) {
            Text(
                text = "点击重试",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary.copy(alpha = 0.85f),
                maxLines = 1,
            )
        }
    }
}

private val dataUriCachePrunedOnStartup = AtomicBoolean(false)

private val dataUriImageCacheDir: File by lazy {
    File(System.getProperty("java.io.tmpdir"), "hikaria_data_images").apply { mkdirs() }
}

private fun existingDataUriImageCacheDirOrNull(): File? {
    val dir = File(System.getProperty("java.io.tmpdir"), "hikaria_data_images")
    return dir.takeIf { it.exists() && it.isDirectory }
}

internal fun pruneDataUriImageCacheDir(
    deleteAll: Boolean = false,
    maxAgeMs: Long = 24L * 60L * 60L * 1000L,
    maxTotalBytes: Long = 32L * 1024L * 1024L,
    dirOverride: File? = null,
): Int {
    val dir = dirOverride ?: existingDataUriImageCacheDirOrNull() ?: return 0
    if (!dir.exists() || !dir.isDirectory) return 0
    val files = dir.listFiles()?.filter { it.isFile } ?: return 0
    if (files.isEmpty()) return 0
    var deletedCount = 0
    if (deleteAll) {
        for (f in files) {
            if (runCatching { f.delete() }.getOrDefault(false)) deletedCount++
        }
        return deletedCount
    }
    val nowMs = System.currentTimeMillis()
    val survivors = ArrayList<File>(files.size)
    var totalBytes = 0L
    for (f in files) {
        val ageMs = nowMs - f.lastModified()
        if (ageMs > maxAgeMs) {
            if (runCatching { f.delete() }.getOrDefault(false)) deletedCount++
        } else {
            survivors.add(f)
            totalBytes += f.length().coerceAtLeast(0L)
        }
    }
    if (totalBytes > maxTotalBytes && survivors.isNotEmpty()) {
        survivors.sortBy { it.lastModified() }
        for (f in survivors) {
            if (totalBytes <= maxTotalBytes) break
            val len = f.length().coerceAtLeast(0L)
            if (runCatching { f.delete() }.getOrDefault(false)) {
                totalBytes -= len
                deletedCount++
            }
        }
    }
    return deletedCount
}

internal fun resolveLocalMediaFile(url: String): File? {
    if (url.startsWith("data:image/", ignoreCase = true)) {
        val commaIdx = url.indexOf(',')
        if (commaIdx <= 0 || commaIdx >= url.lastIndex) return null
        val header = url.substring(5, commaIdx).lowercase(Locale.ROOT)
        if (!header.contains(";base64")) return null
        val ext = when {
            header.startsWith("image/png") -> "png"
            header.startsWith("image/webp") -> "webp"
            header.startsWith("image/gif") -> "gif"
            else -> "jpg"
        }
        val b64 = url.substring(commaIdx + 1).trim()
        if (b64.isEmpty()) return null
        val hash = runCatching {
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(b64.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(32)
        }.getOrNull() ?: return null
        val target = File(dataUriImageCacheDir, "img_$hash.$ext")
        if (target.exists() && target.isFile && target.length() > 0L) return target
        val decoded = runCatching { java.util.Base64.getMimeDecoder().decode(b64) }.getOrNull()
            ?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching {
            dataUriImageCacheDir.mkdirs()
            val tmp = File(dataUriImageCacheDir, "img_${hash}_${System.nanoTime()}.tmp")
            tmp.writeBytes(decoded)
            if (!tmp.renameTo(target) && !target.exists()) {
                target.writeBytes(decoded)
            }
            tmp.delete()
            target.takeIf { it.exists() && it.length() > 0L }
        }.getOrNull()
    }
    if (!url.startsWith("file:/", ignoreCase = true)) return null
    if (url.startsWith("file://", ignoreCase = true)) {
        val rawPath = url.substring("file://".length)
        File(rawPath).takeIf { it.exists() && it.isFile && it.length() > 0L }?.let { return it }
    }
    return DesktopPlatform.fileUriToPath(url)
        ?.let(::File)
        ?.takeIf { it.exists() && it.isFile && it.length() > 0L }
}

private fun toResolvedFileInfo(file: File?): ResolvedLocalFileInfo? {
    if (file == null) return null
    val len = file.length()
    if (len <= 0L) return null
    return ResolvedLocalFileInfo(
        file = file,
        filePath = file.absolutePath,
        fileLength = len,
        lastModifiedMs = file.lastModified(),
    )
}

@Composable
fun CachedMediaImage(
    cacheKey: String,
    roomId: Long,
    messageId: String,
    category: MediaCacheCategory,
    url: String,
    suggestedName: String? = null,
    mimeType: String = "image/jpeg",
    preferThumbnail: Boolean = false,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
    animated: Boolean = true,
    refreshToken: Long = 0L,
    maxDimensionPx: Int = DEFAULT_STATIC_MAX_DIMENSION_PX,
    maxAnimatedFrames: Int = DEFAULT_ANIMATED_MAX_FRAMES,
    maxAnimatedTotalBytes: Long = DEFAULT_ANIMATED_MAX_TOTAL_BYTES,
    animationTickGridMs: Long = ANIM_FRAME_GRID_MS,
    showLoadingSpinner: Boolean = true,
    spinnerSize: Dp = 40.dp,
    onDecoded: ((width: Int, height: Int, isAnimated: Boolean) -> Unit)? = null,
    onError: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    placeholder: (@Composable BoxScope.() -> Unit)? = null,
    errorContent: (@Composable BoxScope.(retry: () -> Unit) -> Unit)? = null,
) {
    val mediaCache = LocalMediaCache.current
    val imageLoader = LocalDesktopImageLoader.current
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val isHibernating = LocalWindowHibernating.current
    val isDeepHibernating = LocalWindowDeepHibernating.current
    val hibernationEpoch = DesktopHibernationSignal.epoch.longValue
    val scrollMotion = LocalChatScrollMotion.current
    var isVisibleOnScreen by remember { mutableStateOf(true) }
    var animPlaybackAllowed by remember { mutableStateOf(!isHibernating && windowFocused && isVisibleOnScreen) }
    var hadRenderedOnce by remember(cacheKey, url, refreshToken) { mutableStateOf(false) }

    LaunchedEffect(animated, isHibernating, windowFocused, isVisibleOnScreen) {
        if (!animated || isHibernating) {
            animPlaybackAllowed = false
        } else if (windowFocused && isVisibleOnScreen) {
            animPlaybackAllowed = true
        } else {
            delay(ANIMATION_IDLE_RELEASE_DEBOUNCE_MS)
            animPlaybackAllowed = false
        }
    }
    val currentOnError by rememberUpdatedState(onError)
    val effectiveUseThumb = remember(preferThumbnail, url, category, mimeType, suggestedName) {
        preferThumbnail && QqImageUrlPolicy.shouldUseThumbnail(
            url = url,
            category = category,
            mimeType = mimeType,
            fileName = suggestedName,
            loadOriginalByDefault = false,
        )
    }
    val logicalKey = remember(cacheKey, url, effectiveUseThumb, refreshToken) {
        "$cacheKey|$url|$effectiveUseThumb|$refreshToken"
    }
    var localRetryNonce by remember(cacheKey, url, refreshToken) { mutableIntStateOf(0) }
    var downloadProgress by remember(logicalKey, localRetryNonce) {
        mutableStateOf<Float?>(null)
    }
    var loadFailed by remember(logicalKey, localRetryNonce) {
        mutableStateOf(false)
    }
    var corruptRetryUsed by remember(logicalKey) { mutableStateOf(false) }

    // Pure in-memory O(1) lookup on UI thread: zero disk syscalls during composition.
    var localFileInfo by remember(logicalKey, localRetryNonce) {
        mutableStateOf(
            if (localRetryNonce == 0) resolvedFileIndex.get(logicalKey) else null,
        )
    }

    LaunchedEffect(logicalKey, localRetryNonce, mediaCache) {
        if (localFileInfo != null) return@LaunchedEffect
        if (url.isBlank()) {
            loadFailed = true
            return@LaunchedEffect
        }
        val isFileUri = url.startsWith("file:/", ignoreCase = true) ||
            url.startsWith("data:image/", ignoreCase = true)
        if (!isFileUri && mediaCache == null) return@LaunchedEffect

        val resolved = localFileResolveFlights.execute("$logicalKey@$localRetryNonce") {
            if (localRetryNonce == 0) {
                resolvedFileIndex.get(logicalKey)?.let { return@execute it }
            }
            val diskFile = if (isFileUri) {
                resolveLocalMediaFile(url)
            } else {
                mediaCache?.getCachedOriginalFile(cacheKey, url, touchAccess = false)
                    ?: if (effectiveUseThumb) mediaCache?.getCachedThumbnailFile(cacheKey, url, touchAccess = false) else null
            }
            toResolvedFileInfo(diskFile)?.also { resolvedFileIndex.put(logicalKey, it) }
        }
        if (resolved != null) {
            localFileInfo = resolved
            return@LaunchedEffect
        }
        if (isFileUri || mediaCache == null) {
            loadFailed = true
            currentOnError?.invoke()
            return@LaunchedEffect
        }
        downloadProgress = 0f
        var lastReportedProg = -1f
        val downloadedInfo = withContext(mediaFileIoDispatcher) {
            val downloadedFile = mediaCache.downloadAndCache(
                cacheKey = cacheKey,
                roomId = roomId,
                messageId = messageId,
                category = category,
                url = url,
                suggestedName = suggestedName,
                mimeType = mimeType,
                preferThumbnail = effectiveUseThumb,
                onProgress = { ratio ->
                    if (ratio >= 0.999f || lastReportedProg < 0f || abs(ratio - lastReportedProg) >= 0.02f) {
                        lastReportedProg = ratio
                        downloadProgress = ratio
                    }
                },
            ).getOrNull()
            toResolvedFileInfo(downloadedFile)?.also { resolvedFileIndex.put(logicalKey, it) }
        }
        if (downloadedInfo != null) {
            localFileInfo = downloadedInfo
        } else {
            downloadProgress = null
            loadFailed = true
            currentOnError?.invoke()
        }
    }

    val filePath = localFileInfo?.filePath
    val fileStampKey = localFileInfo?.let { "${it.filePath}@${it.fileLength}@${it.lastModifiedMs}" }
    val staticCacheKey = localFileInfo?.let {
        buildDecodedMediaCacheKey(it.filePath, it.fileLength, it.lastModifiedMs, maxDimensionPx)
    }
    val animMaxDim = maxDimensionPx.coerceAtMost(DEFAULT_ANIMATED_MAX_DIMENSION_PX)
    val animCacheKey = localFileInfo?.let {
        val baseKey = buildDecodedMediaCacheKey(it.filePath, it.fileLength, it.lastModifiedMs, animMaxDim)
        if (maxAnimatedFrames == DEFAULT_ANIMATED_MAX_FRAMES &&
            maxAnimatedTotalBytes == DEFAULT_ANIMATED_MAX_TOTAL_BYTES
        ) {
            baseKey
        } else {
            "$baseKey@f$maxAnimatedFrames@b$maxAnimatedTotalBytes"
        }
    }

    var decodedAnimKey by remember(cacheKey, url, animated, maxAnimatedFrames, maxAnimatedTotalBytes) {
        mutableStateOf<String?>(null)
    }
    var decodedStaticKey by remember(cacheKey, url) { mutableStateOf<String?>(null) }

    var animFrames by remember(cacheKey, url, animated, maxAnimatedFrames, maxAnimatedTotalBytes) {
        mutableStateOf(
            if (animated && !isHibernating && animCacheKey != null) {
                animatedFramesCache.get(animCacheKey)?.also { decodedAnimKey = animCacheKey }
            } else {
                null
            },
        )
    }
    val isTinyRequestedStatic = maxDimensionPx <= TINY_STATIC_PRESERVE_MAX_DIM_PX
    var staticImage by remember(cacheKey, url) {
        mutableStateOf(
            if (!isDeepHibernating || isTinyRequestedStatic) {
                staticCacheKey?.let { staticBitmapCache.get(it)?.also { decodedStaticKey = staticCacheKey } }
            } else {
                null
            },
        )
    }
    val streamDisplayBuffer = remember(cacheKey, url, animated, animMaxDim) { StreamingDisplayRingBuffer() }
    var streamingActive by remember(cacheKey, url, animated, animMaxDim) { mutableStateOf(false) }
    var streamingMeta by remember(cacheKey, url, animated, animMaxDim) { mutableStateOf<DecodedMediaReport?>(null) }
    var evictedWhileOffscreen by remember(cacheKey, url) { mutableStateOf(false) }

    DisposableEffect(streamDisplayBuffer) {
        onDispose {
            streamDisplayBuffer.clearOnUiThread()
        }
    }

    LaunchedEffect(isHibernating, isDeepHibernating, isVisibleOnScreen) {
        if (!isHibernating && !isDeepHibernating && isVisibleOnScreen && evictedWhileOffscreen) {
            evictedWhileOffscreen = false
        }
    }

    LaunchedEffect(isHibernating, isDeepHibernating, hibernationEpoch) {
        val currentStaticIsTiny = staticImage?.bitmap?.let {
            it.width <= TINY_STATIC_PRESERVE_MAX_DIM_PX && it.height <= TINY_STATIC_PRESERVE_MAX_DIM_PX
        } ?: isTinyRequestedStatic
        if (isDeepHibernating) {
            animFrames = null
            decodedAnimKey = null
            streamingActive = false
            streamDisplayBuffer.clearOnUiThread()
            if (!isVisibleOnScreen || !currentStaticIsTiny) {
                staticImage = null
                decodedStaticKey = null
                evictedWhileOffscreen = true
            }
        } else if (isHibernating) {
            // Tier 1 minimize/tray: stop & release animated streams immediately, drop off-screen items,
            // and keep visible staticImage alive so Frame-1 restore has zero blank flash!
            animFrames = null
            decodedAnimKey = null
            streamingActive = false
            streamDisplayBuffer.clearOnUiThread()
            if (!isVisibleOnScreen) {
                staticImage = null
                decodedStaticKey = null
                evictedWhileOffscreen = true
            }
        } else if (hibernationEpoch > 0L && !isVisibleOnScreen) {
            animFrames = null
            decodedAnimKey = null
            streamingActive = false
            streamDisplayBuffer.clearOnUiThread()
            staticImage = null
            decodedStaticKey = null
            evictedWhileOffscreen = true
        }
    }

    LaunchedEffect(
        fileStampKey,
        maxDimensionPx,
        localRetryNonce,
        isHibernating,
        isDeepHibernating,
        isVisibleOnScreen,
        evictedWhileOffscreen,
    ) {
        if (isHibernating || isDeepHibernating) return@LaunchedEffect
        if (evictedWhileOffscreen && !isVisibleOnScreen) return@LaunchedEffect
        val info = localFileInfo ?: return@LaunchedEffect
        val file = info.file
        val sKey = staticCacheKey ?: return@LaunchedEffect
        val stampKey = fileStampKey ?: return@LaunchedEffect
        if (decodedStaticKey == sKey && staticImage != null) {
            hadRenderedOnce = true
            return@LaunchedEffect
        }
        val cachedStatic = staticBitmapCache.get(sKey)
        if (cachedStatic != null) {
            val changed = staticImage !== cachedStatic || decodedStaticKey != sKey
            staticImage = cachedStatic
            decodedStaticKey = sKey
            hadRenderedOnce = true
            if (changed) {
                DesktopMediaDecodeClock.bump()
            }
            return@LaunchedEffect
        }
        val img = staticDecodeFlights.execute(sKey) {
            staticBitmapCache.get(sKey)?.let { return@execute it }
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@execute null
            decodeStaticOrFirstFrame(bytes, maxDimensionPx)?.also { decodedStatic ->
                staticBitmapCache.put(sKey, decodedStatic)
                if (!decodedStatic.isAnimated) {
                    staticOnlyFileCache.put(stampKey, true)
                }
            }
        }
        if (img != null) {
            staticImage = img
            decodedStaticKey = sKey
            hadRenderedOnce = true
            DesktopMediaDecodeClock.bump()
            return@LaunchedEffect
        }
        resolvedFileIndex.remove(logicalKey)
        if (!corruptRetryUsed && !url.startsWith("file://") && !url.startsWith("data:", ignoreCase = true) && url.isNotBlank() && mediaCache != null) {
            corruptRetryUsed = true
            withContext(mediaFileIoDispatcher) {
                val keyToInvalidate = if (effectiveUseThumb && !mediaCache.hasCachedOriginal(cacheKey, url)) {
                    MediaCacheKey.thumbnailKeyFor(cacheKey)
                } else {
                    cacheKey
                }
                mediaCache.invalidateCacheEntry(keyToInvalidate)
            }
            localFileInfo = null
            downloadProgress = 0f
            localRetryNonce += 1
        } else {
            loadFailed = true
            currentOnError?.invoke()
        }
    }

    LaunchedEffect(
        fileStampKey,
        animated,
        animPlaybackAllowed,
        isHibernating,
        animMaxDim,
        maxAnimatedFrames,
        maxAnimatedTotalBytes,
        animationTickGridMs,
        scrollMotion,
    ) {
        if (!animated || !animPlaybackAllowed || isHibernating) {
            animFrames = null
            decodedAnimKey = null
            if (streamingActive) {
                streamingActive = false
                streamDisplayBuffer.clearOnUiThread()
            }
            return@LaunchedEffect
        }
        val info = localFileInfo ?: return@LaunchedEffect
        val file = info.file
        val aKey = animCacheKey ?: return@LaunchedEffect
        val stampKey = fileStampKey ?: return@LaunchedEffect
        if (staticOnlyFileCache.get(stampKey) == true) return@LaunchedEffect

        animatedFramesCache.get(aKey)?.let { cachedTiny ->
            val changed = animFrames !== cachedTiny || decodedAnimKey != aKey
            animFrames = cachedTiny
            decodedAnimKey = aKey
            if (streamingActive) {
                streamingActive = false
                streamDisplayBuffer.clearOnUiThread()
            }
            if (changed) {
                DesktopMediaDecodeClock.bump()
            }
            return@LaunchedEffect
        }

        val currentStatic = staticImage
        if (currentStatic != null && !currentStatic.isAnimated) {
            val mayBeAnimated = withContext(mediaFileIoDispatcher) { peekMayBeAnimated(file) }
            if (!mayBeAnimated) {
                staticOnlyFileCache.put(stampKey, true)
                return@LaunchedEffect
            }
        }

        scrollMotion?.awaitSettled()
        if (!isActive || !animPlaybackAllowed || isHibernating) return@LaunchedEffect

        val streamRef = AtomicReference<DesktopAnimatedMediaStream?>(null)
        val pendingFrameRef = AtomicReference<SkiaImage?>(null)
        try {
            val stream = withContext(animatedStreamDispatcher) {
                if (!peekMayBeAnimated(file)) return@withContext null
                val opened = DesktopAnimatedMediaStream.openFile(
                    file = file,
                    maxFrames = maxAnimatedFrames,
                    maxDimensionPx = animMaxDim,
                ) ?: return@withContext null
                if (!isActive) {
                    opened.close()
                    return@withContext null
                }
                streamRef.getAndSet(opened)?.let { prev ->
                    if (prev !== opened) prev.close()
                }
                opened
            }
            if (stream == null) {
                if (isActive) {
                    staticOnlyFileCache.put(stampKey, true)
                }
                return@LaunchedEffect
            }

            if (stream.estimatedFullSequenceBytes <= STREAMING_TINY_FAST_PATH_MAX_BYTES) {
                streamRef.getAndSet(null)?.close()
                val tinyDecoded = animDecodeFlights.execute("$aKey|tiny") {
                    animatedFramesCache.get(aKey)?.let { return@execute it to null }
                    val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@execute null
                    val anim = decodeAnimatedFramesIfNeeded(
                        bytes = bytes,
                        maxFrames = maxAnimatedFrames,
                        maxDimensionPx = animMaxDim,
                        maxTotalBytes = minOf(maxAnimatedTotalBytes, STREAMING_TINY_FAST_PATH_MAX_BYTES),
                    )
                    if (anim != null && anim.byteSize <= STREAMING_TINY_FAST_PATH_MAX_BYTES) {
                        animatedFramesCache.put(aKey, anim)
                        anim to null
                    } else {
                        null
                    }
                }?.first
                if (tinyDecoded != null && isActive && animPlaybackAllowed && !isHibernating) {
                    animFrames = tinyDecoded
                    decodedAnimKey = aKey
                    DesktopMediaDecodeClock.bump()
                }
                return@LaunchedEffect
            }

            streamingMeta = DecodedMediaReport(
                width = stream.originalWidth,
                height = stream.originalHeight,
                isAnimated = true,
            )
            val gridMs = animationTickGridMs.coerceAtLeast(ANIM_FRAME_GRID_MS)
            streamingActive = true
            var bumpedFirstStreamingFrame = false
            var frameIdx = 0
            while (isActive && animPlaybackAllowed && !isHibernating) {
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                    if (!isActive || !animPlaybackAllowed || isHibernating) break
                }
                val count = stream.effectiveFrameCount
                if (count <= 1) break
                val dur = withContext(animatedStreamDispatcher) {
                    val decoded = stream.decodeFrame(frameIdx) ?: return@withContext null
                    if (!isActive) {
                        runCatching { decoded.image.close() }
                        return@withContext null
                    }
                    val stale = pendingFrameRef.getAndSet(decoded.image)
                    if (stale != null && stale !== decoded.image) {
                        runCatching { stale.close() }
                    }
                    decoded.delayMs
                } ?: break
                val readyImg = pendingFrameRef.getAndSet(null)
                if (readyImg != null) {
                    streamDisplayBuffer.swapOnUiThread(readyImg)
                    hadRenderedOnce = true
                    if (!bumpedFirstStreamingFrame && staticImage == null) {
                        bumpedFirstStreamingFrame = true
                        DesktopMediaDecodeClock.bump()
                    }
                }
                val safeDur = dur.coerceAtLeast(20L)
                val nowMs = System.nanoTime() / 1_000_000L
                val sleepMs = computeAlignedFrameDelayMs(safeDur, nowMs, gridMs)
                val beforeNs = System.nanoTime()
                delay(sleepMs)
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                }
                val nextCount = stream.effectiveFrameCount
                if (nextCount <= 1) break
                if (gridMs <= ANIM_FRAME_GRID_MS) {
                    frameIdx = (frameIdx + 1) % nextCount
                } else {
                    val elapsedMs = ((System.nanoTime() - beforeNs) / 1_000_000L).coerceAtLeast(safeDur)
                    var rem = elapsedMs
                    var idx = frameIdx
                    var steps = 0
                    val maxSteps = nextCount.coerceAtMost(8)
                    while (steps < maxSteps) {
                        val curDur = stream.durationForFrame(idx)
                        if (steps > 0 && rem < curDur) break
                        rem -= curDur
                        idx = (idx + 1) % nextCount
                        steps += 1
                        if (rem <= 0L) break
                    }
                    frameIdx = idx
                }
            }
        } finally {
            pendingFrameRef.getAndSet(null)?.let { runCatching { it.close() } }
            streamRef.getAndSet(null)?.close()
            streamingActive = false
            streamDisplayBuffer.clearOnUiThread()
        }
    }

    val activeAnim = animFrames
    val activeStatic = staticImage
    val activeStreamMeta = streamingMeta
    val currentOnDecoded by rememberUpdatedState(onDecoded)
    LaunchedEffect(cacheKey, url, activeAnim, activeStatic, activeStreamMeta) {
        val report = activeStreamMeta ?: resolveDecodedMediaReport(activeAnim, activeStatic)
        report?.let {
            currentOnDecoded?.invoke(it.width, it.height, it.isAnimated)
        }
    }

    val visibilityModifier = modifier.onLayoutRectChanged(
        throttleMillis = 120L,
        debounceMillis = 120L,
    ) { bounds ->
        val visible = bounds.fractionVisibleInWindow() > 0f
        if (isVisibleOnScreen != visible) {
            isVisibleOnScreen = visible
        }
    }

    if (activeAnim != null && activeAnim.frames.isNotEmpty() && animPlaybackAllowed) {
        val frameIdxState = remember(activeAnim) { mutableIntStateOf(0) }
        val painter = remember(activeAnim) { AnimatedFramesPainter(activeAnim.frames, frameIdxState) }
        val shouldPlay = animated && windowFocused && isVisibleOnScreen && !isHibernating && activeAnim.frames.size > 1
        LaunchedEffect(activeAnim, shouldPlay, scrollMotion, animationTickGridMs) {
            if (!shouldPlay) return@LaunchedEffect
            val gridMs = animationTickGridMs.coerceAtLeast(ANIM_FRAME_GRID_MS)
            while (isActive) {
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                }
                val dur = activeAnim.durationsMs.getOrElse(frameIdxState.intValue) { 100L }.coerceAtLeast(20L)
                val nowMs = System.nanoTime() / 1_000_000L
                val sleepMs = computeAlignedFrameDelayMs(dur, nowMs, gridMs)
                val beforeNs = System.nanoTime()
                delay(sleepMs)
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                }
                if (gridMs <= ANIM_FRAME_GRID_MS) {
                    frameIdxState.intValue = (frameIdxState.intValue + 1) % activeAnim.frames.size
                } else {
                    val elapsedMs = ((System.nanoTime() - beforeNs) / 1_000_000L).coerceAtLeast(dur)
                    var rem = elapsedMs
                    var idx = frameIdxState.intValue
                    var steps = 0
                    val maxSteps = activeAnim.frames.size.coerceAtMost(8)
                    while (steps < maxSteps) {
                        val curDur = activeAnim.durationsMs.getOrElse(idx) { 100L }.coerceAtLeast(20L)
                        if (steps > 0 && rem < curDur) break
                        rem -= curDur
                        idx = (idx + 1) % activeAnim.frames.size
                        steps += 1
                        if (rem <= 0L) break
                    }
                    frameIdxState.intValue = idx
                }
            }
        }
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = visibilityModifier,
        )
    } else if (animated && streamingActive) {
        val intrinsicW = activeStatic?.bitmap?.width ?: activeStreamMeta?.width ?: 1
        val intrinsicH = activeStatic?.bitmap?.height ?: activeStreamMeta?.height ?: 1
        val painter = remember(streamDisplayBuffer, activeStatic, intrinsicW, intrinsicH) {
            StreamingAnimationPainter(
                displayBuffer = streamDisplayBuffer,
                fallbackBitmap = activeStatic?.bitmap,
                intrinsicWidth = intrinsicW,
                intrinsicHeight = intrinsicH,
            )
        }
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = visibilityModifier,
        )
    } else if (activeStatic != null) {
        Image(
            bitmap = activeStatic.bitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            filterQuality = FilterQuality.Medium,
            modifier = visibilityModifier,
        )
    } else if (mediaCache == null && url.isNotBlank() && !url.startsWith("data:", ignoreCase = true)) {
        val fallbackLoader = imageLoader ?: remember { DesktopImageLoaderHolder.getOrCreateIfConfigured() }
        if (fallbackLoader != null) {
        var coilLoading by remember(url, refreshToken, localRetryNonce) { mutableStateOf(true) }
        var coilFailed by remember(url, refreshToken, localRetryNonce) { mutableStateOf(false) }
        val coilRequest = remember(url, cacheKey, refreshToken, localRetryNonce, maxDimensionPx) {
            ImageRequest.Builder(PlatformContext.INSTANCE)
                .data(url)
                .size(maxDimensionPx)
                .memoryCacheKey("${cacheKey}_${refreshToken}_${localRetryNonce}_$maxDimensionPx")
                .build()
        }
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            if (!coilFailed) {
                AsyncImage(
                    model = coilRequest,
                    imageLoader = fallbackLoader,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    onLoading = { coilLoading = true },
                    onSuccess = { coilLoading = false },
                    onError = {
                        coilLoading = false
                        coilFailed = true
                        currentOnError?.invoke()
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (coilFailed) {
                if (errorContent != null) {
                    errorContent { localRetryNonce += 1 }
                } else if (placeholder != null) {
                    placeholder()
                } else {
                    DefaultMediaErrorBox(
                        compact = spinnerSize <= 28.dp,
                        onRetry = { localRetryNonce += 1 },
                    )
                }
            } else if (coilLoading) {
                if (placeholder != null) {
                    placeholder()
                } else if (showLoadingSpinner) {
                    MediaLoadingSpinner(size = spinnerSize)
                }
            }
        }
        } else {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                if (placeholder != null) {
                    placeholder()
                } else if (showLoadingSpinner) {
                    MediaLoadingSpinner(size = spinnerSize)
                }
            }
        }
    } else if (loadFailed) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            if (errorContent != null) {
                errorContent { localRetryNonce += 1 }
            } else if (placeholder != null) {
                placeholder()
            } else {
                DefaultMediaErrorBox(
                    compact = spinnerSize <= 28.dp,
                    onRetry = { localRetryNonce += 1 },
                )
            }
        }
    } else {
        Box(modifier = visibilityModifier, contentAlignment = Alignment.Center) {
            if (placeholder != null) {
                placeholder()
            } else if (showLoadingSpinner && !(hadRenderedOnce && localFileInfo != null)) {
                MediaLoadingSpinner(
                    progress = downloadProgress,
                    size = spinnerSize,
                )
            }
        }
    }
}
