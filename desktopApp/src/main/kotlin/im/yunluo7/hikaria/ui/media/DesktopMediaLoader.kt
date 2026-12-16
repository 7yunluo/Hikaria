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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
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
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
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
import org.jetbrains.skia.Surface
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Image
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.math.sqrt

const val DEFAULT_STATIC_MAX_DIMENSION_PX = 960
const val DEFAULT_ANIMATED_MAX_DIMENSION_PX = 480
const val DEFAULT_ANIMATED_MAX_FRAMES = 90
const val DEFAULT_ANIMATED_MAX_TOTAL_BYTES = 12L * 1024L * 1024L

val LocalMediaCache = staticCompositionLocalOf<MediaCacheManager?> { null }
val LocalDesktopImageLoader = staticCompositionLocalOf<ImageLoader?> { null }
val LocalLoadOriginalImagesByDefault = compositionLocalOf { true }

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
        } else {
            staticBitmapCache.trimToBytes(12L * 1024L * 1024L)
        }
        cachedLoader?.let { loader ->
            runCatching { loader.memoryCache?.clear() }
        }
    }

    fun clearAll() {
        staticBitmapCache.clear()
        animatedFramesCache.clear()
        bundledFaceAnimCache.clear()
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

private val bundledFaceCache = ConcurrentHashMap<Int, ImageBitmap>()
private val bundledFaceAnimCache = ByteBudgetLruCache<Int, DecodedAnimationFrames>(
    maxBytes = 24L * 1024L * 1024L,
    maxEntries = 48,
) { it.byteSize }
private val bundledStaticOnlyFaceIds = ConcurrentHashMap.newKeySet<Int>()

fun loadBundledQqFaceBytes(faceId: Int): ByteArray? {
    val resourceName = String.format(Locale.US, "/qq_faces/%03d.webp", faceId)
    return DesktopImageLoaderHolder::class.java.getResourceAsStream(resourceName)?.use { it.readBytes() }
}

fun peekBundledQqFaceBitmap(faceId: Int): ImageBitmap? = bundledFaceCache[faceId]

fun loadBundledQqFaceBitmap(faceId: Int): ImageBitmap? {
    bundledFaceCache[faceId]?.let { return it }
    val bytes = loadBundledQqFaceBytes(faceId) ?: return null
    val bmp = runCatching {
        SkiaImage.makeFromEncoded(bytes).use { it.toComposeImageBitmap() }
    }.getOrNull() ?: return null
    bundledFaceCache.putIfAbsent(faceId, bmp)
    return bmp
}

suspend fun prewarmBundledQqFaceBitmaps(faceIds: Collection<Int>) {
    if (faceIds.isEmpty()) return
    withContext(Dispatchers.IO) {
        for (faceId in faceIds) {
            if (!bundledFaceCache.containsKey(faceId)) {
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
        return anim
    }
    bundledStaticOnlyFaceIds.add(faceId)
    return null
}

@Composable
fun BundledQqFace(
    faceId: Int,
    contentDescription: String?,
    animated: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val staticBmp = remember(faceId) { loadBundledQqFaceBitmap(faceId) }
    var animFrames by remember(faceId, animated) {
        mutableStateOf(if (animated) bundledFaceAnimCache.get(faceId) else null)
    }

    LaunchedEffect(faceId, animated) {
        if (!animated || animFrames != null || faceId in bundledStaticOnlyFaceIds) return@LaunchedEffect
        val decoded = withContext(Dispatchers.Default) {
            loadBundledQqFaceAnimation(faceId)
        }
        if (decoded != null) {
            animFrames = decoded
        }
    }

    val activeAnim = animFrames
    if (animated && activeAnim != null && activeAnim.frames.size > 1) {
        var frameIdx by remember(activeAnim) { mutableIntStateOf(0) }
        LaunchedEffect(activeAnim) {
            while (isActive) {
                val dur = activeAnim.durationsMs.getOrElse(frameIdx) { 60L }
                delay(dur)
                frameIdx = (frameIdx + 1) % activeAnim.frames.size
            }
        }
        Image(
            bitmap = activeAnim.frames[frameIdx],
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.Medium,
            modifier = modifier,
        )
    } else if (staticBmp != null) {
        Image(
            bitmap = staticBmp,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.Medium,
            modifier = modifier,
        )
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
    maxEntries = 200,
) { it.byteSize }

private val animatedFramesCache = ByteBudgetLruCache<String, DecodedAnimationFrames>(
    maxBytes = 48L * 1024L * 1024L,
    maxEntries = 36,
) { it.byteSize }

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
            Surface.makeRasterN32Premul(targetW, targetH).use { surface ->
                surface.canvas.clear(0)
                Paint().use { paint ->
                    surface.canvas.drawImageRect(
                        image = img,
                        src = Rect.makeWH(origW.toFloat(), origH.toFloat()),
                        dst = Rect.makeWH(targetW.toFloat(), targetH.toFloat()),
                        samplingMode = SamplingMode.MITCHELL,
                        paint = paint,
                        strict = false,
                    )
                }
                surface.makeImageSnapshot().use { it.toComposeImageBitmap() }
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
            try {
                bmp.allocPixels(decodeInfo)
                bmp.erase(0)
                codec.readPixels(bmp, 0)
                val frameBitmap = bitmapToFrameImageBitmap(
                    src = bmp,
                    srcWidth = srcInfo.width,
                    srcHeight = srcInfo.height,
                    targetW = targetW,
                    targetH = targetH,
                )
                DecodedStaticImage(
                    bitmap = frameBitmap,
                    originalWidth = srcInfo.width,
                    originalHeight = srcInfo.height,
                    isAnimated = true,
                )
            } finally {
                bmp.close()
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

private fun bitmapToFrameImageBitmap(
    src: Bitmap,
    srcWidth: Int,
    srcHeight: Int,
    targetW: Int,
    targetH: Int,
): ImageBitmap {
    return if (targetW == srcWidth && targetH == srcHeight) {
        SkiaImage.makeFromBitmap(src).use { it.toComposeImageBitmap() }
    } else {
        Surface.makeRasterN32Premul(targetW, targetH).use { surface ->
            surface.canvas.clear(0)
            SkiaImage.makeFromBitmap(src).use { frameSrc ->
                Paint().use { paint ->
                    surface.canvas.drawImageRect(
                        image = frameSrc,
                        src = Rect.makeWH(srcWidth.toFloat(), srcHeight.toFloat()),
                        dst = Rect.makeWH(targetW.toFloat(), targetH.toFloat()),
                        samplingMode = SamplingMode.LINEAR,
                        paint = paint,
                        strict = false,
                    )
                }
            }
            surface.makeImageSnapshot().use { it.toComposeImageBitmap() }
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
            try {
                for (i in 0 until limit) {
                    val frameInfo = frameInfos[i]
                    val req = frameInfo.requiredFrame
                    val bmp = Bitmap()
                    bmp.allocPixels(decodeInfo)
                    rawBitmaps[i] = bmp
                    val prior = if (req in 0 until i) rawBitmaps[req] else null
                    val decodedOk = runCatching {
                        bmp.erase(0)
                        if (prior != null) {
                            SkiaCanvas(bmp).use { canvas ->
                                Paint().use { copyPaint ->
                                    copyPaint.blendMode = BlendMode.SRC
                                    SkiaImage.makeFromBitmap(prior).use { priorImg ->
                                        canvas.drawImage(priorImg, 0f, 0f, copyPaint)
                                    }
                                }
                            }
                            codec.readPixels(bmp, i, req)
                        } else {
                            codec.readPixels(bmp, i)
                        }
                    }.isSuccess
                    if (!decodedOk) {
                        rawBitmaps[i]?.close()
                        rawBitmaps[i] = null
                        break
                    }
                    frames.add(bitmapToFrameImageBitmap(bmp, srcInfo.width, srcInfo.height, targetW, targetH))
                    val dur = frameInfo.duration.toLong().let { d ->
                        if (d < 20L) 100L else d
                    }
                    durations.add(dur)
                    for (j in 0..i) {
                        if (lastNeededBy[j] <= i) {
                            rawBitmaps[j]?.close()
                            rawBitmaps[j] = null
                        }
                    }
                }
            } finally {
                rawBitmaps.forEach { it?.close() }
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
    try {
        for (frame in seq.frames) {
            if (frame.disposeOp == ApngDisposeOp.PREVIOUS) {
                previousBackup?.close()
                previousBackup = canvasBmp.makeClone()
            }
            val frameImg = runCatching { SkiaImage.makeFromEncoded(frame.pngBytes) }.getOrNull()
                ?: continue
            frameImg.use { subImg ->
                SkiaCanvas(canvasBmp).use { canvas ->
                    val fx = frame.xOffset.toFloat()
                    val fy = frame.yOffset.toFloat()
                    val fw = frame.width.toFloat()
                    val fh = frame.height.toFloat()
                    if (frame.blendOp == ApngBlendOp.SOURCE) {
                        Paint().use { srcPaint ->
                            srcPaint.blendMode = BlendMode.SRC
                            canvas.save()
                            canvas.clipRect(Rect.makeXYWH(fx, fy, fw, fh))
                            canvas.clear(0)
                            canvas.drawImageRect(
                                image = subImg,
                                src = Rect.makeWH(subImg.width.toFloat(), subImg.height.toFloat()),
                                dst = Rect.makeXYWH(fx, fy, fw, fh),
                                samplingMode = SamplingMode.LINEAR,
                                paint = srcPaint,
                                strict = false,
                            )
                            canvas.restore()
                        }
                    } else {
                        Paint().use { overPaint ->
                            overPaint.blendMode = BlendMode.SRC_OVER
                            canvas.drawImageRect(
                                image = subImg,
                                src = Rect.makeWH(subImg.width.toFloat(), subImg.height.toFloat()),
                                dst = Rect.makeXYWH(fx, fy, fw, fh),
                                samplingMode = SamplingMode.LINEAR,
                                paint = overPaint,
                                strict = false,
                            )
                        }
                    }
                }
            }
            frames.add(bitmapToFrameImageBitmap(canvasBmp, canvasW, canvasH, targetW, targetH))
            durations.add(frame.delayMs)

            when (frame.disposeOp) {
                ApngDisposeOp.NONE -> Unit
                ApngDisposeOp.BACKGROUND -> {
                    SkiaCanvas(canvasBmp).use { canvas ->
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
                }
                ApngDisposeOp.PREVIOUS -> {
                    val saved = previousBackup
                    if (saved != null) {
                        SkiaCanvas(canvasBmp).use { canvas ->
                            canvas.clear(0)
                            Paint().use { copyPaint ->
                                copyPaint.blendMode = BlendMode.SRC
                                SkiaImage.makeFromBitmap(saved).use { savedImg ->
                                    canvas.drawImage(savedImg, 0f, 0f, copyPaint)
                                }
                            }
                        }
                        saved.close()
                        previousBackup = null
                    }
                }
            }
        }
    } finally {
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

internal fun resolveLocalMediaFile(url: String): File? {
    if (!url.startsWith("file:/", ignoreCase = true)) return null
    if (url.startsWith("file://", ignoreCase = true)) {
        val rawPath = url.substring("file://".length)
        File(rawPath).takeIf { it.exists() && it.isFile && it.length() > 0L }?.let { return it }
    }
    return DesktopPlatform.fileUriToPath(url)
        ?.let(::File)
        ?.takeIf { it.exists() && it.isFile && it.length() > 0L }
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
    val effectiveUseThumb = remember(preferThumbnail, url, category, mimeType, suggestedName) {
        preferThumbnail && QqImageUrlPolicy.shouldUseThumbnail(
            url = url,
            category = category,
            mimeType = mimeType,
            fileName = suggestedName,
            loadOriginalByDefault = false,
        )
    }
    var localRetryNonce by remember(cacheKey, url, refreshToken) { mutableIntStateOf(0) }
    var downloadProgress by remember(cacheKey, url, effectiveUseThumb, refreshToken, localRetryNonce) {
        mutableStateOf<Float?>(null)
    }
    var loadFailed by remember(cacheKey, url, effectiveUseThumb, refreshToken, localRetryNonce) {
        mutableStateOf(false)
    }
    var corruptRetryUsed by remember(cacheKey, url, effectiveUseThumb, refreshToken) { mutableStateOf(false) }

    var localFile by remember(cacheKey, url, effectiveUseThumb, refreshToken, localRetryNonce) {
        mutableStateOf(
            when {
                url.startsWith("file:/", ignoreCase = true) -> resolveLocalMediaFile(url)
                mediaCache != null -> mediaCache.getCachedOriginalFile(cacheKey, url, touchAccess = false)
                    ?: if (effectiveUseThumb) mediaCache.getCachedThumbnailFile(cacheKey, url, touchAccess = false) else null
                else -> null
            },
        )
    }

    LaunchedEffect(cacheKey, url, effectiveUseThumb, refreshToken, localRetryNonce) {
        if (localFile != null || mediaCache == null) return@LaunchedEffect
        if (url.isBlank()) {
            loadFailed = true
            return@LaunchedEffect
        }
        if (url.startsWith("file:/", ignoreCase = true)) {
            val resolved = withContext(Dispatchers.IO) {
                resolveLocalMediaFile(url)
            }
            if (resolved != null) {
                localFile = resolved
            } else {
                loadFailed = true
                onError?.invoke()
            }
            return@LaunchedEffect
        }
        downloadProgress = 0f
        val downloaded = withContext(Dispatchers.IO) {
            mediaCache.downloadAndCache(
                cacheKey = cacheKey,
                roomId = roomId,
                messageId = messageId,
                category = category,
                url = url,
                suggestedName = suggestedName,
                mimeType = mimeType,
                preferThumbnail = effectiveUseThumb,
                onProgress = { ratio -> downloadProgress = ratio },
            ).getOrNull()
        }
        if (downloaded != null) {
            localFile = downloaded
        } else {
            downloadProgress = null
            loadFailed = true
            onError?.invoke()
        }
    }

    val filePath = localFile?.absolutePath
    val fileStamp = remember(localFile, refreshToken, localRetryNonce) {
        localFile?.let { it.length() to it.lastModified() }
    }
    val staticCacheKey = if (filePath != null && fileStamp != null) {
        buildDecodedMediaCacheKey(filePath, fileStamp.first, fileStamp.second, maxDimensionPx)
    } else {
        null
    }
    val animMaxDim = maxDimensionPx.coerceAtMost(DEFAULT_ANIMATED_MAX_DIMENSION_PX)
    val animCacheKey = if (filePath != null && fileStamp != null) {
        val baseKey = buildDecodedMediaCacheKey(filePath, fileStamp.first, fileStamp.second, animMaxDim)
        if (maxAnimatedFrames == DEFAULT_ANIMATED_MAX_FRAMES &&
            maxAnimatedTotalBytes == DEFAULT_ANIMATED_MAX_TOTAL_BYTES
        ) {
            baseKey
        } else {
            "$baseKey@f$maxAnimatedFrames@b$maxAnimatedTotalBytes"
        }
    } else {
        null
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
        filePath,
        fileStamp,
        animated,
        maxDimensionPx,
        maxAnimatedFrames,
        maxAnimatedTotalBytes,
        localRetryNonce,
    ) {
        val file = localFile ?: return@LaunchedEffect
        val sKey = staticCacheKey ?: return@LaunchedEffect
        val aKey = animCacheKey ?: return@LaunchedEffect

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
            if (staticImage != null && decodedStaticKey == sKey) {
                val mayBeAnimated = withContext(Dispatchers.IO) { peekMayBeAnimated(file) }
                if (!mayBeAnimated) {
                    return@LaunchedEffect
                }
            }
            val decoded = withContext(Dispatchers.Default) {
                runCatching { file.readBytes() }.getOrNull()?.let { bytes ->
                    val anim = decodeAnimatedFramesIfNeeded(
                        bytes = bytes,
                        maxFrames = maxAnimatedFrames,
                        maxDimensionPx = animMaxDim,
                        maxTotalBytes = maxAnimatedTotalBytes,
                    )
                    if (anim != null) {
                        anim to null
                    } else {
                        null to (staticBitmapCache.get(sKey) ?: decodeStaticOrFirstFrame(bytes, maxDimensionPx))
                    }
                }
            }
            if (decoded != null) {
                decoded.first?.let { anim ->
                    animatedFramesCache.put(aKey, anim)
                    seedStaticFromAnimIfEligible(anim)
                    animFrames = anim
                    decodedAnimKey = aKey
                    return@LaunchedEffect
                }
                decoded.second?.let { img ->
                    staticBitmapCache.put(sKey, img)
                    staticImage = img
                    decodedStaticKey = sKey
                    return@LaunchedEffect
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
            val img = withContext(Dispatchers.Default) {
                runCatching { file.readBytes() }.getOrNull()?.let { bytes ->
                    decodeStaticOrFirstFrame(bytes, maxDimensionPx)
                }
            }
            if (img != null) {
                staticBitmapCache.put(sKey, img)
                staticImage = img
                decodedStaticKey = sKey
                return@LaunchedEffect
            }
        }
        if (decodedAnimKey != aKey && decodedStaticKey != sKey) {
            if (!corruptRetryUsed && !url.startsWith("file://") && url.isNotBlank() && mediaCache != null) {
                corruptRetryUsed = true
                withContext(Dispatchers.IO) {
                    val keyToInvalidate = if (effectiveUseThumb && !mediaCache.hasCachedOriginal(cacheKey, url)) {
                        MediaCacheKey.thumbnailKeyFor(cacheKey)
                    } else {
                        cacheKey
                    }
                    mediaCache.invalidateCacheEntry(keyToInvalidate)
                }
                localFile = null
                downloadProgress = 0f
                localRetryNonce += 1
            } else {
                loadFailed = true
                onError?.invoke()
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
        var frameIdx by remember(activeAnim) { mutableIntStateOf(0) }
        LaunchedEffect(activeAnim) {
            while (isActive) {
                val dur = activeAnim.durationsMs.getOrElse(frameIdx) { 100L }
                delay(dur)
                frameIdx = (frameIdx + 1) % activeAnim.frames.size
            }
        }
        Image(
            bitmap = activeAnim.frames[frameIdx],
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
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
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            if (!coilFailed) {
                AsyncImage(
                    model = ImageRequest.Builder(PlatformContext.INSTANCE)
                        .data(url)
                        .memoryCacheKey("${cacheKey}_${refreshToken}_${localRetryNonce}_$maxDimensionPx")
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    onLoading = { coilLoading = true },
                    onSuccess = { coilLoading = false },
                    onError = {
                        coilLoading = false
                        coilFailed = true
                        onError?.invoke()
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
