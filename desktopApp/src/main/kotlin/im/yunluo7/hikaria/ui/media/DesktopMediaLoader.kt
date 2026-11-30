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
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image as SkiaImage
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
    maxBytes = 32L * 1024L * 1024L,
    maxEntries = 12,
) { it.byteSize }

internal fun detectImageExtension(bytes: ByteArray): String {
    if (bytes.size >= 6) {
        val hdr6 = String(bytes, 0, 6, Charsets.US_ASCII)
        if (hdr6 == "GIF87a" || hdr6 == "GIF89a") return "gif"
    }
    if (bytes.size >= 12) {
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val webp = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff == "RIFF" && webp == "WEBP") return "webp"
    }
    if (bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte() &&
        bytes[4] == 0x0D.toByte() &&
        bytes[5] == 0x0A.toByte() &&
        bytes[6] == 0x1A.toByte() &&
        bytes[7] == 0x0A.toByte()
    ) {
        return "png"
    }
    if (bytes.size >= 3 &&
        bytes[0] == 0xFF.toByte() &&
        bytes[1] == 0xD8.toByte() &&
        bytes[2] == 0xFF.toByte()
    ) {
        return "jpg"
    }
    if (bytes.size >= 2 && bytes[0] == 0x42.toByte() && bytes[1] == 0x4D.toByte()) {
        return "bmp"
    }
    return "png"
}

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
        DecodedStaticImage(bitmap = bitmap, originalWidth = origW, originalHeight = origH)
    }
}.getOrNull()

internal fun decodeAnimatedFramesIfNeeded(
    bytes: ByteArray,
    maxFrames: Int = DEFAULT_ANIMATED_MAX_FRAMES,
    maxDimensionPx: Int = DEFAULT_ANIMATED_MAX_DIMENSION_PX,
    maxTotalBytes: Long = DEFAULT_ANIMATED_MAX_TOTAL_BYTES,
): DecodedAnimationFrames? {
    val ext = detectImageExtension(bytes)
    if (ext != "gif" && ext != "webp") return null
    return runCatching {
        Data.makeFromBytes(bytes).use { data ->
            Codec.makeFromData(data).use { codec ->
                val count = codec.frameCount
                if (count <= 1) return@use null
                val limit = count.coerceAtMost(maxFrames)
                val info = codec.imageInfo
                if (info.width <= 0 || info.height <= 0) return@use null
                var (targetW, targetH) = computeDownsampledSize(info.width, info.height, maxDimensionPx)
                val estimatedBytes = limit.toLong() * targetW.toLong() * targetH.toLong() * 4L
                if (maxTotalBytes > 0L && estimatedBytes > maxTotalBytes) {
                    val extraScale = sqrt(
                        maxTotalBytes.toDouble() / (limit.toDouble() * targetW.toDouble() * targetH.toDouble() * 4.0),
                    )
                    targetW = (targetW * extraScale).roundToInt().coerceAtLeast(16)
                    targetH = (targetH * extraScale).roundToInt().coerceAtLeast(16)
                }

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
                        bmp.allocPixels(info)
                        rawBitmaps[i] = bmp
                        val prior = if (req in 0 until i) rawBitmaps[req] else null
                        if (prior != null) {
                            SkiaCanvas(bmp).use { canvas ->
                                SkiaImage.makeFromBitmap(prior).use { priorImg ->
                                    canvas.drawImage(priorImg, 0f, 0f)
                                }
                            }
                            codec.readPixels(bmp, i, req)
                        } else {
                            bmp.erase(0)
                            codec.readPixels(bmp, i)
                        }
                        val frameImg = if (targetW == info.width && targetH == info.height) {
                            SkiaImage.makeFromBitmap(bmp).use { it.toComposeImageBitmap() }
                        } else {
                            Surface.makeRasterN32Premul(targetW, targetH).use { surface ->
                                surface.canvas.clear(0)
                                SkiaImage.makeFromBitmap(bmp).use { frameSrc ->
                                    Paint().use { paint ->
                                        surface.canvas.drawImageRect(
                                            image = frameSrc,
                                            src = Rect.makeWH(info.width.toFloat(), info.height.toFloat()),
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
                        frames.add(frameImg)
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
                if (frames.size <= 1) null else DecodedAnimationFrames(info.width, info.height, frames, durations)
            }
        }
    }.getOrNull()
}

private fun peekFileHeaderExtension(file: File): String? = runCatching {
    val buf = ByteArray(12)
    val n = file.inputStream().use { it.read(buf) }
    if (n <= 0) null else detectImageExtension(if (n == buf.size) buf else buf.copyOf(n))
}.getOrNull()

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
                url.startsWith("file://") -> File(url.removePrefix("file://")).takeIf {
                    it.exists() && it.length() > 0L
                }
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
        if (url.startsWith("file://")) {
            val resolved = withContext(Dispatchers.IO) {
                File(url.removePrefix("file://")).takeIf { it.exists() && it.length() > 0L }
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
        buildDecodedMediaCacheKey(filePath, fileStamp.first, fileStamp.second, animMaxDim)
    } else {
        null
    }

    var decodedAnimKey by remember(cacheKey, url, animated) { mutableStateOf<String?>(null) }
    var decodedStaticKey by remember(cacheKey, url) { mutableStateOf<String?>(null) }

    var animFrames by remember(cacheKey, url, animated) {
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

    LaunchedEffect(filePath, fileStamp, animated, maxDimensionPx, localRetryNonce) {
        val file = localFile ?: return@LaunchedEffect
        val sKey = staticCacheKey ?: return@LaunchedEffect
        val aKey = animCacheKey ?: return@LaunchedEffect

        if (animated && decodedAnimKey != aKey) {
            val cachedAnim = animatedFramesCache.get(aKey)
            if (cachedAnim != null) {
                animFrames = cachedAnim
                decodedAnimKey = aKey
                return@LaunchedEffect
            }
            if (staticImage != null && decodedStaticKey == sKey) {
                val headerExt = withContext(Dispatchers.IO) { peekFileHeaderExtension(file) }
                if (headerExt != "gif" && headerExt != "webp") {
                    return@LaunchedEffect
                }
            }
            val decoded = withContext(Dispatchers.Default) {
                runCatching { file.readBytes() }.getOrNull()?.let { bytes ->
                    val anim = decodeAnimatedFramesIfNeeded(bytes, maxDimensionPx = animMaxDim)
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
        if (activeAnim != null && activeAnim.width > 0 && activeAnim.height > 0) {
            currentOnDecoded?.invoke(activeAnim.width, activeAnim.height, true)
        } else if (activeStatic != null && activeStatic.originalWidth > 0 && activeStatic.originalHeight > 0) {
            currentOnDecoded?.invoke(activeStatic.originalWidth, activeStatic.originalHeight, false)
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
