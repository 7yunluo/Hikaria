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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
import im.yunluo7.hikaria.data.GifStreamSanitizer
import im.yunluo7.hikaria.data.ImageContainerInspector
import im.yunluo7.hikaria.data.ImageContainerKind
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.readBoundedBytesOrThrow
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.DesktopVideoPosterResult
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.ui.chat.LocalChatScrollMotion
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
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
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
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

const val DEFAULT_STATIC_MAX_DIMENSION_PX = 960
const val DEFAULT_ANIMATED_MAX_DIMENSION_PX = 480
const val DEFAULT_ANIMATED_MAX_FRAMES = 90
const val DEFAULT_ANIMATED_MAX_TOTAL_BYTES = 12L * 1024L * 1024L

private const val ANIM_FRAME_GRID_MS = 16L
private val DECODE_DIMENSION_BUCKETS = intArrayOf(
    48, 64, 96, 128, 192, 256, 320, 384, 512, 640, 768, 960, 1280, 1600, 1920, 2560,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal val mediaDecodeDispatcher = Dispatchers.IO.limitedParallelism(
    Runtime.getRuntime().availableProcessors().coerceIn(2, 4),
)

@OptIn(ExperimentalCoroutinesApi::class)
internal val mediaFileIoDispatcher = Dispatchers.IO.limitedParallelism(8)

internal val mediaDecodeScope = CoroutineScope(SupervisorJob() + mediaDecodeDispatcher)
private val mediaFileIoScope = CoroutineScope(SupervisorJob() + mediaFileIoDispatcher)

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

internal object DesktopMediaDecodeClock {
    private val counter = AtomicLong(0L)
    val version: Long get() = counter.get()
    fun bump() {
        counter.incrementAndGet()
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
    fun trimToBytes(targetBytes: Long) {
        evictIfNeeded(targetBytes.coerceAtLeast(0L), maxEntries)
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
private val animDecodeFlights = SingleFlightGroup<String, Pair<DecodedAnimationFrames?, DecodedStaticImage?>?>(mediaDecodeScope)
private val bundledFaceFlights = SingleFlightGroup<Int, ImageBitmap?>(mediaDecodeScope)
private val bundledFaceAnimFlights = SingleFlightGroup<Int, DecodedAnimationFrames?>(mediaDecodeScope)
private val localFileResolveFlights = SingleFlightGroup<String, ResolvedLocalFileInfo?>(mediaFileIoScope)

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
    private val httpClient: OkHttpClient by lazy {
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
    private var cachedLoader: ImageLoader? = null

    fun getOrCreate(cacheRootDir: File): ImageLoader {
        cachedLoader?.let { return it }
        return synchronized(this) {
            cachedLoader ?: ImageLoader.Builder(PlatformContext.INSTANCE)
                .components {
                    add(OkHttpNetworkFetcherFactory(callFactory = { httpClient }))
                }
                .memoryCache {
                    MemoryCache.Builder()
                        .maxSizeBytes(32L * 1024L * 1024L)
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

    fun trimMemory(aggressive: Boolean = false) {
        animatedFramesCache.clear()
        bundledFaceAnimCache.clear()
        clearDesktopLottieCache()
        if (aggressive) {
            staticBitmapCache.clear()
            bundledFaceCache.clear()
            desktopVideoPosterUiCache.clear()
            resolvedFileIndex.clear()
            staticOnlyFileCache.clear()
        } else {
            staticBitmapCache.trimToBytes(12L * 1024L * 1024L)
            bundledFaceCache.trimToBytes(8L * 1024L * 1024L)
            desktopVideoPosterUiCache.trimToBytes(8L * 1024L * 1024L)
        }
        cachedLoader?.let { loader ->
            runCatching { loader.memoryCache?.clear() }
        }
    }

    fun clearAll() {
        staticBitmapCache.clear()
        animatedFramesCache.clear()
        bundledFaceCache.clear()
        bundledFaceAnimCache.clear()
        desktopVideoPosterUiCache.clear()
        resolvedFileIndex.clear()
        staticOnlyFileCache.clear()
        clearDesktopLottieCache()
        cachedLoader?.let { loader ->
            runCatching { loader.memoryCache?.clear() }
            runCatching { loader.diskCache?.clear() }
        }
    }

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

private val bundledFaceCache = ByteBudgetLruCache<Int, ImageBitmap>(
    maxBytes = 24L * 1024L * 1024L,
    maxEntries = 320,
) { it.width.toLong() * it.height.toLong() * 4L }

private val bundledFaceAnimCache = ByteBudgetLruCache<Int, DecodedAnimationFrames>(
    maxBytes = 24L * 1024L * 1024L,
    maxEntries = 48,
) { it.byteSize }

private val bundledStaticOnlyFaceIds = ConcurrentHashMap.newKeySet<Int>()

fun loadBundledQqFaceBytes(faceId: Int): ByteArray? {
    val resourceName = String.format(Locale.US, "/qq_faces/%03d.webp", faceId)
    return DesktopImageLoaderHolder::class.java.getResourceAsStream(resourceName)?.use { it.readBytes() }
}

fun peekBundledQqFaceBitmap(faceId: Int): ImageBitmap? = bundledFaceCache.get(faceId)

fun loadBundledQqFaceBitmap(faceId: Int): ImageBitmap? {
    bundledFaceCache.get(faceId)?.let { return it }
    val bytes = loadBundledQqFaceBytes(faceId) ?: return null
    val bmp = runCatching {
        SkiaImage.makeFromEncoded(bytes).use { it.toComposeImageBitmap() }
    }.getOrNull() ?: return null
    bundledFaceCache.put(faceId, bmp)
    DesktopMediaDecodeClock.bump()
    return bmp
}

internal suspend fun loadBundledQqFaceBitmapAsync(faceId: Int): ImageBitmap? {
    bundledFaceCache.get(faceId)?.let { return it }
    return bundledFaceFlights.execute(faceId) {
        bundledFaceCache.get(faceId) ?: loadBundledQqFaceBitmap(faceId)
    }
}

suspend fun prewarmBundledQqFaceBitmaps(faceIds: Collection<Int>) {
    if (faceIds.isEmpty()) return
    withContext(mediaDecodeDispatcher) {
        for (faceId in faceIds) {
            if (bundledFaceCache.get(faceId) == null) {
                loadBundledQqFaceBitmap(faceId)
            }
        }
    }
}

internal fun loadBundledQqFaceAnimation(faceId: Int): DecodedAnimationFrames? {
    bundledFaceAnimCache.get(faceId)?.let { return it }
    if (faceId in bundledStaticOnlyFaceIds) return null
    val bytes = loadBundledQqFaceBytes(faceId) ?: return null
    val anim = decodeAnimatedFramesIfNeeded(
        bytes = bytes,
        maxFrames = 180,
        maxDimensionPx = 128,
        maxTotalBytes = 8L * 1024L * 1024L,
    )
    if (anim != null && anim.frames.size > 1) {
        bundledFaceAnimCache.put(faceId, anim)
        if (bundledFaceCache.get(faceId) == null && anim.frames.isNotEmpty()) {
            bundledFaceCache.put(faceId, anim.frames.first())
        }
        return anim
    }
    bundledStaticOnlyFaceIds.add(faceId)
    return null
}

private suspend fun loadBundledQqFaceAnimationAsync(faceId: Int): DecodedAnimationFrames? {
    bundledFaceAnimCache.get(faceId)?.let { return it }
    if (faceId in bundledStaticOnlyFaceIds) return null
    return bundledFaceAnimFlights.execute(faceId) {
        loadBundledQqFaceAnimation(faceId)
    }
}

@Composable
fun BundledQqFace(
    faceId: Int,
    contentDescription: String?,
    animated: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val scrollMotion = LocalChatScrollMotion.current
    var isVisibleOnScreen by remember { mutableStateOf(true) }
    var staticBmp by remember(faceId) { mutableStateOf(peekBundledQqFaceBitmap(faceId)) }
    var animFrames by remember(faceId, animated) {
        mutableStateOf(if (animated) bundledFaceAnimCache.get(faceId) else null)
    }

    LaunchedEffect(faceId) {
        if (staticBmp == null) {
            staticBmp = loadBundledQqFaceBitmapAsync(faceId)
        }
    }

    LaunchedEffect(faceId, animated, scrollMotion) {
        if (!animated || animFrames != null || faceId in bundledStaticOnlyFaceIds) return@LaunchedEffect
        scrollMotion?.awaitSettled()
        val decoded = loadBundledQqFaceAnimationAsync(faceId)
        if (decoded != null) {
            animFrames = decoded
            if (staticBmp == null && decoded.frames.isNotEmpty()) {
                staticBmp = decoded.frames.first()
            }
        }
    }

    val activeAnim = animFrames
    if (animated && activeAnim != null && activeAnim.frames.size > 1) {
        val frameIdxState = remember(activeAnim) { mutableIntStateOf(0) }
        val painter = remember(activeAnim) { AnimatedFramesPainter(activeAnim.frames, frameIdxState) }
        val shouldPlay = windowFocused && isVisibleOnScreen
        LaunchedEffect(activeAnim, shouldPlay, scrollMotion) {
            if (!shouldPlay) return@LaunchedEffect
            while (isActive) {
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                }
                val dur = activeAnim.durationsMs.getOrElse(frameIdxState.intValue) { 60L }
                val nowMs = System.nanoTime() / 1_000_000L
                delay(computeAlignedFrameDelayMs(dur, nowMs))
                if (scrollMotion?.isScrollingNow == true) {
                    scrollMotion.awaitSettled()
                }
                frameIdxState.intValue = (frameIdxState.intValue + 1) % activeAnim.frames.size
            }
        }
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier.onLayoutRectChanged(
                throttleMillis = 120L,
                debounceMillis = 120L,
            ) { bounds ->
                val visible = bounds.fractionVisibleInWindow() > 0f
                if (isVisibleOnScreen != visible) {
                    isVisibleOnScreen = visible
                }
            },
        )
    } else if (staticBmp != null) {
        Image(
            bitmap = staticBmp!!,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.Medium,
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier)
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

private val staticBitmapCache = ByteBudgetLruCache<String, DecodedStaticImage>(
    maxBytes = 48L * 1024L * 1024L,
    maxEntries = 240,
) { it.byteSize }

private val animatedFramesCache = ByteBudgetLruCache<String, DecodedAnimationFrames>(
    maxBytes = 40L * 1024L * 1024L,
    maxEntries = 36,
) { it.byteSize }

internal val desktopVideoPosterUiCache = ByteBudgetLruCache<String, DesktopVideoPosterResult>(
    maxBytes = 24L * 1024L * 1024L,
    maxEntries = 48,
) { it.bitmap.width.toLong() * it.bitmap.height.toLong() * 4L }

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
            val scaledDirectly = src.peekPixels()?.use { srcPx ->
                outBmp.peekPixels()?.use { dstPx ->
                    srcPx.scalePixels(dstPx, SamplingMode.LINEAR)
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
                                samplingMode = SamplingMode.LINEAR,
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
    val seq = ApngCodec.extractFrames(bytes, maxFrames = maxFrames) ?: return@runCatching null
    val canvasW = seq.canvasWidth
    val canvasH = seq.canvasHeight
    val (targetW, targetH) = computeAnimatedTargetDimensions(
        width = canvasW,
        height = canvasH,
        frameCount = seq.frames.size,
        maxDimensionPx = maxDimensionPx,
        maxTotalBytes = maxTotalBytes,
    )
    val canvasInfo = ImageInfo.makeN32Premul(canvasW, canvasH)
    val canvasBmp = Bitmap().apply {
        allocPixels(canvasInfo)
        erase(0)
    }
    var previousBackup: Bitmap? = null
    val frames = ArrayList<ImageBitmap>(seq.frames.size)
    val durations = ArrayList<Long>(seq.frames.size)
    val srcPaint = Paint().apply { blendMode = BlendMode.SRC }
    val overPaint = Paint().apply { blendMode = BlendMode.SRC_OVER }
    val scalePaint = Paint()
    val canvas = SkiaCanvas(canvasBmp)
    try {
        for (frame in seq.frames) {
            if (frame.disposeOp == ApngDisposeOp.PREVIOUS) {
                val backup = previousBackup ?: Bitmap().apply { allocPixels(canvasInfo) }.also { previousBackup = it }
                copyBitmapPixels(canvasBmp, backup, srcPaint)
            }
            val frameImg = runCatching { SkiaImage.makeFromEncoded(frame.pngBytes) }.getOrNull()
                ?: continue
            frameImg.use { subImg ->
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

private val dataUriImageCacheDir: File by lazy {
    File(System.getProperty("java.io.tmpdir"), "hikaria_data_images").apply { mkdirs() }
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
    val scrollMotion = LocalChatScrollMotion.current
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
            if (animated && animCacheKey != null) {
                animatedFramesCache.get(animCacheKey)?.also { decodedAnimKey = animCacheKey }
            } else {
                null
            },
        )
    }
    var staticImage by remember(cacheKey, url) {
        mutableStateOf(staticCacheKey?.let { staticBitmapCache.get(it)?.also { decodedStaticKey = staticCacheKey } })
    }

    LaunchedEffect(
        fileStampKey,
        animated,
        maxDimensionPx,
        maxAnimatedFrames,
        maxAnimatedTotalBytes,
        localRetryNonce,
    ) {
        val info = localFileInfo ?: return@LaunchedEffect
        val file = info.file
        val sKey = staticCacheKey ?: return@LaunchedEffect
        val aKey = animCacheKey ?: return@LaunchedEffect
        val stampKey = fileStampKey ?: return@LaunchedEffect

        fun seedStaticFromAnimIfEligible(anim: DecodedAnimationFrames) {
            if (animMaxDim == maxDimensionPx && anim.frames.isNotEmpty()) {
                val seedStatic = staticBitmapCache.get(sKey)?.takeIf { it.isAnimated } ?: DecodedStaticImage(
                    bitmap = anim.frames.first(),
                    originalWidth = anim.width,
                    originalHeight = anim.height,
                    isAnimated = true,
                ).also { staticBitmapCache.put(sKey, it) }
                if (decodedStaticKey != sKey || staticImage?.isAnimated != true) {
                    staticImage = seedStatic
                    decodedStaticKey = sKey
                }
            }
        }

        if (animated && decodedAnimKey == aKey) {
            animFrames?.let(::seedStaticFromAnimIfEligible)
        }

        if (animated && decodedAnimKey != aKey) {
            val cachedAnim = animatedFramesCache.get(aKey)
            if (cachedAnim != null) {
                seedStaticFromAnimIfEligible(cachedAnim)
                animFrames = cachedAnim
                decodedAnimKey = aKey
                return@LaunchedEffect
            }
            if (staticOnlyFileCache.get(stampKey) != true) {
                if (staticImage != null && decodedStaticKey == sKey) {
                    val mayBeAnimated = withContext(mediaFileIoDispatcher) { peekMayBeAnimated(file) }
                    if (!mayBeAnimated) {
                        staticOnlyFileCache.put(stampKey, true)
                        return@LaunchedEffect
                    }
                }
                if (scrollMotion?.isScrollingNow == true) {
                    // 滚动期间先以轻量静态首帧即时显示，避免在高速滚过大量动图时塞满多帧解码队列
                    if (decodedStaticKey != sKey) {
                        val quickStatic = staticBitmapCache.get(sKey) ?: staticDecodeFlights.execute(sKey) {
                            staticBitmapCache.get(sKey)?.let { return@execute it }
                            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@execute null
                            decodeStaticOrFirstFrame(bytes, maxDimensionPx)?.also { decodedStatic ->
                                staticBitmapCache.put(sKey, decodedStatic)
                                if (!decodedStatic.isAnimated) {
                                    staticOnlyFileCache.put(stampKey, true)
                                }
                            }
                        }
                        if (quickStatic != null) {
                            staticImage = quickStatic
                            decodedStaticKey = sKey
                            if (!quickStatic.isAnimated) {
                                return@LaunchedEffect
                            }
                        }
                    }
                    scrollMotion.awaitSettled()
                    if (!isActive || staticOnlyFileCache.get(stampKey) == true) {
                        return@LaunchedEffect
                    }
                    animatedFramesCache.get(aKey)?.let { cachedAfterSettle ->
                        seedStaticFromAnimIfEligible(cachedAfterSettle)
                        animFrames = cachedAfterSettle
                        decodedAnimKey = aKey
                        return@LaunchedEffect
                    }
                }
                val decoded = animDecodeFlights.execute("$aKey|$sKey") {
                    animatedFramesCache.get(aKey)?.let { return@execute it to null }
                    if (staticOnlyFileCache.get(stampKey) == true) {
                        val st = staticBitmapCache.get(sKey)
                        if (st != null) return@execute null to st
                    }
                    val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@execute null
                    val anim = decodeAnimatedFramesIfNeeded(
                        bytes = bytes,
                        maxFrames = maxAnimatedFrames,
                        maxDimensionPx = animMaxDim,
                        maxTotalBytes = maxAnimatedTotalBytes,
                    )
                    if (anim != null) {
                        animatedFramesCache.put(aKey, anim)
                        DesktopMediaDecodeClock.bump()
                        anim to null
                    } else {
                        staticOnlyFileCache.put(stampKey, true)
                        val st = staticBitmapCache.get(sKey)
                            ?: decodeStaticOrFirstFrame(bytes, maxDimensionPx)?.also {
                                staticBitmapCache.put(sKey, it)
                                DesktopMediaDecodeClock.bump()
                            }
                        null to st
                    }
                }
                if (decoded != null) {
                    decoded.first?.let { anim ->
                        seedStaticFromAnimIfEligible(anim)
                        animFrames = anim
                        decodedAnimKey = aKey
                        return@LaunchedEffect
                    }
                    decoded.second?.let { img ->
                        staticImage = img
                        decodedStaticKey = sKey
                        return@LaunchedEffect
                    }
                }
            }
        }
        if (decodedStaticKey != sKey && !(animated && decodedAnimKey == aKey)) {
            val cachedStatic = staticBitmapCache.get(sKey)
            if (cachedStatic != null) {
                staticImage = cachedStatic
                decodedStaticKey = sKey
                return@LaunchedEffect
            }
            val img = staticDecodeFlights.execute(sKey) {
                staticBitmapCache.get(sKey)?.let { return@execute it }
                val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@execute null
                decodeStaticOrFirstFrame(bytes, maxDimensionPx)?.also { decodedStatic ->
                    staticBitmapCache.put(sKey, decodedStatic)
                    DesktopMediaDecodeClock.bump()
                    if (!decodedStatic.isAnimated) {
                        staticOnlyFileCache.put(stampKey, true)
                    }
                }
            }
            if (img != null) {
                staticImage = img
                decodedStaticKey = sKey
                return@LaunchedEffect
            }
        }
        if (decodedAnimKey != aKey && decodedStaticKey != sKey) {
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
    }

    val activeAnim = animFrames
    val activeStatic = staticImage
    val currentOnDecoded by rememberUpdatedState(onDecoded)
    LaunchedEffect(cacheKey, url, activeAnim, activeStatic) {
        resolveDecodedMediaReport(activeAnim, activeStatic)?.let { report ->
            currentOnDecoded?.invoke(report.width, report.height, report.isAnimated)
        }
    }

    if (activeAnim != null && activeAnim.frames.isNotEmpty()) {
        val frameIdxState = remember(activeAnim) { mutableIntStateOf(0) }
        val painter = remember(activeAnim) { AnimatedFramesPainter(activeAnim.frames, frameIdxState) }
        var isVisibleOnScreen by remember { mutableStateOf(true) }
        val shouldPlay = animated && windowFocused && isVisibleOnScreen && activeAnim.frames.size > 1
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
            modifier = modifier.onLayoutRectChanged(
                throttleMillis = 120L,
                debounceMillis = 120L,
            ) { bounds ->
                val visible = bounds.fractionVisibleInWindow() > 0f
                if (isVisibleOnScreen != visible) {
                    isVisibleOnScreen = visible
                }
            },
        )
    } else if (activeStatic != null) {
        Image(
            bitmap = activeStatic.bitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            filterQuality = FilterQuality.Medium,
            modifier = modifier,
        )
    } else if (mediaCache == null && url.isNotBlank() && imageLoader != null && !url.startsWith("data:", ignoreCase = true)) {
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
                    imageLoader = imageLoader,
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
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            if (placeholder != null) {
                placeholder()
            } else if (showLoadingSpinner) {
                MediaLoadingSpinner(
                    progress = downloadProgress,
                    size = spinnerSize,
                )
            }
        }
    }
}
