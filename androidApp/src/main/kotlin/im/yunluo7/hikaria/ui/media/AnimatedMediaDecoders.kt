// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import coil3.DrawableImage
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.BitmapFactoryDecoder
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.ImageResult
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.request.bitmapConfig
import coil3.request.maxBitmapSize
import coil3.size.Dimension
import coil3.size.Scale
import coil3.size.ScaleDrawable
import coil3.size.Size
import coil3.transition.CrossfadeTransition
import coil3.transition.Transition
import coil3.transition.TransitionTarget
import im.yunluo7.hikaria.data.ApngBlendOp
import im.yunluo7.hikaria.data.ApngCodec
import im.yunluo7.hikaria.data.ApngDisposeOp
import im.yunluo7.hikaria.data.GifStreamSanitizer
import im.yunluo7.hikaria.data.ImageContainerInspector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.BufferedSource
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val MAX_ANIMATED_SOURCE_BYTES = 28 * 1024 * 1024L
private const val MAX_APNG_FRAMES = 60
private const val MAX_APNG_DIMENSION_PX = 480
private const val MAX_APNG_CANVAS_EDGE = 2048
private const val MAX_APNG_CANVAS_PIXELS = 4_194_304L
private const val MAX_APNG_TOTAL_BYTES = 8L * 1024L * 1024L
private const val MAX_ANIMATED_DECODE_EDGE_PX = 1280
private const val MAX_APNG_CACHE_KIB = 12 * 1024

private val sharedApngMainHandler = Handler(Looper.getMainLooper())
private val apngDecodeSemaphore = Semaphore(3)
private val gifDecodeSemaphore = Semaphore(4)

private data class CachedApngSequence(
    val width: Int,
    val height: Int,
    val frames: List<Bitmap>,
    val durationsMs: List<Long>,
    val numPlays: Int,
    val isSampled: Boolean,
    val sizeKiB: Int,
)

private object ApngFrameSequenceCache {
    private sealed interface InFlightOutcome {
        data class Done(val value: CachedApngSequence?) : InFlightOutcome
        data object Cancelled : InFlightOutcome
    }

    private val cache = object : LruCache<String, CachedApngSequence>(MAX_APNG_CACHE_KIB) {
        override fun sizeOf(key: String, value: CachedApngSequence): Int = value.sizeKiB.coerceAtLeast(1)
    }
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<InFlightOutcome>>()

    fun get(key: String): CachedApngSequence? = cache.get(key)

    fun put(key: String, value: CachedApngSequence) {
        if (value.sizeKiB <= MAX_APNG_CACHE_KIB) {
            cache.put(key, value)
        }
    }

    suspend fun getOrDecode(
        key: String,
        decoder: suspend () -> CachedApngSequence?,
    ): CachedApngSequence? {
        while (true) {
            cache.get(key)?.let { return it }
            val created = CompletableDeferred<InFlightOutcome>()
            val existing = inFlight.putIfAbsent(key, created)
            if (existing != null) {
                when (val outcome = existing.await()) {
                    is InFlightOutcome.Done -> return outcome.value
                    InFlightOutcome.Cancelled -> continue
                }
            }
            return try {
                val decoded = decoder()
                if (decoded != null) {
                    put(key, decoded)
                }
                created.complete(InFlightOutcome.Done(decoded))
                decoded
            } catch (ce: CancellationException) {
                inFlight.remove(key, created)
                created.complete(InFlightOutcome.Cancelled)
                throw ce
            } catch (t: Throwable) {
                created.complete(InFlightOutcome.Done(null))
                throw t
            } finally {
                inFlight.remove(key, created)
            }
        }
    }

    fun trimToHalf() {
        cache.trimToSize(MAX_APNG_CACHE_KIB / 2)
    }

    fun clear() {
        cache.evictAll()
    }
}

internal fun clearApngFrameCache() {
    ApngFrameSequenceCache.clear()
}

internal object AnimatedDrawableLifecycle {
    private val activeApngDrawables = java.util.Collections.newSetFromMap(
        java.util.WeakHashMap<ApngAnimationDrawable, Boolean>(),
    )

    @Volatile
    private var appResumed: Boolean = true

    fun isAppResumed(): Boolean = appResumed

    fun register(drawable: ApngAnimationDrawable) {
        synchronized(activeApngDrawables) {
            activeApngDrawables.add(drawable)
        }
    }

    fun setAppResumed(resumed: Boolean) {
        appResumed = resumed
        if (!resumed) {
            ApngFrameSequenceCache.trimToHalf()
        }
        val snapshot = synchronized(activeApngDrawables) { activeApngDrawables.toList() }
        for (drawable in snapshot) {
            drawable.onAppResumedChanged(resumed)
        }
    }
}

internal object StaticOnlyCrossfadeTransitionFactory : Transition.Factory {
    private val delegate = CrossfadeTransition.Factory()

    override fun create(target: TransitionTarget, result: ImageResult): Transition {
        if (result is SuccessResult && (result.image as? DrawableImage)?.drawable is Animatable) {
            return Transition.Factory.NONE.create(target, result)
        }
        return delegate.create(target, result)
    }
}

internal class ApngDecoder(
    private val source: ImageSource,
    private val options: Options,
) : Decoder {

    override suspend fun decode(): DecodeResult? = withContext(Dispatchers.Default) {
        try {
            val sizeSuffix = buildSizeKeySuffix(options)
            val backingFile = source.fileOrNull()?.toFile()
            val fileCacheKey = if (backingFile != null) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val len = backingFile.length()
                        val mtime = backingFile.lastModified()
                        if (len in 1L..MAX_ANIMATED_SOURCE_BYTES) {
                            "file:${backingFile.absolutePath}|$len|$mtime|$sizeSuffix"
                        } else {
                            null
                        }
                    }.getOrNull()
                }
            } else {
                null
            }

            if (fileCacheKey != null) {
                ApngFrameSequenceCache.get(fileCacheKey)?.let { cached ->
                    return@withContext cached.toDecodeResult()
                }
            }

            val cached = if (fileCacheKey != null) {
                ApngFrameSequenceCache.getOrDecode(fileCacheKey) {
                    val bytes = withContext(Dispatchers.IO) {
                        source.use { readSourceBytesBounded(it, MAX_ANIMATED_SOURCE_BYTES) }
                    } ?: return@getOrDecode null
                    apngDecodeSemaphore.withPermit {
                        decodeApngSequence(bytes, options)
                    }
                }
            } else {
                val bytes = withContext(Dispatchers.IO) {
                    source.use { readSourceBytesBounded(it, MAX_ANIMATED_SOURCE_BYTES) }
                } ?: return@withContext null
                val crc = CRC32().apply { update(bytes) }.value
                val memCacheKey = "mem:${bytes.size}:$crc|$sizeSuffix"
                ApngFrameSequenceCache.getOrDecode(memCacheKey) {
                    apngDecodeSemaphore.withPermit {
                        decodeApngSequence(bytes, options)
                    }
                }
            } ?: return@withContext null

            cached.toDecodeResult()
        } finally {
            runCatching { source.close() }
        }
    }

    private fun CachedApngSequence.toDecodeResult(): DecodeResult {
        val drawable = ApngAnimationDrawable(
            intrinsicWidth = width,
            intrinsicHeight = height,
            frames = frames,
            durationsMs = durationsMs,
            numPlays = numPlays,
        )
        return DecodeResult(
            image = drawable.asImage(shareable = false),
            isSampled = isSampled,
        )
    }

    private suspend fun decodeApngSequence(
        bytes: ByteArray,
        options: Options,
    ): CachedApngSequence? = withContext(Dispatchers.Default) {
        val seq = ApngCodec.extractFrames(bytes, maxFrames = MAX_APNG_FRAMES) ?: return@withContext null

        val canvasW = seq.canvasWidth
        val canvasH = seq.canvasHeight
        if (canvasW <= 0 ||
            canvasH <= 0 ||
            canvasW > MAX_APNG_CANVAS_EDGE ||
            canvasH > MAX_APNG_CANVAS_EDGE ||
            canvasW.toLong() * canvasH.toLong() > MAX_APNG_CANVAS_PIXELS
        ) {
            return@withContext null
        }
        val (targetW, targetH, isSampled) = computeApngTargetSize(canvasW, canvasH, seq.frames.size, options)

        val workCanvasBmp = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888).apply {
            density = Bitmap.DENSITY_NONE
        }
        val workCanvas = Canvas(workCanvasBmp)
        var previousCopy: Bitmap? = null
        val srcPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
        }
        val overPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        val clearPaint = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG)
        val scaleCanvas = Canvas()
        val dstRect = Rect()
        val targetRect = Rect(0, 0, targetW, targetH)
        val outFrames = ArrayList<Bitmap>(seq.frames.size)
        val durations = ArrayList<Long>(seq.frames.size)

        try {
            val decodeOpts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
            }
            for (frame in seq.frames) {
                ensureActive()
                if (frame.disposeOp == ApngDisposeOp.PREVIOUS) {
                    previousCopy?.recycle()
                    previousCopy = workCanvasBmp.copy(Bitmap.Config.ARGB_8888, false)?.apply {
                        density = Bitmap.DENSITY_NONE
                    }
                }

                val subBmp = BitmapFactory.decodeByteArray(frame.pngBytes, 0, frame.pngBytes.size, decodeOpts)
                    ?.apply { density = Bitmap.DENSITY_NONE }
                    ?: continue
                dstRect.set(
                    frame.xOffset,
                    frame.yOffset,
                    frame.xOffset + frame.width,
                    frame.yOffset + frame.height,
                )
                try {
                    if (frame.blendOp == ApngBlendOp.SOURCE) {
                        workCanvas.drawRect(dstRect, clearPaint)
                        workCanvas.drawBitmap(subBmp, null, dstRect, srcPaint)
                    } else {
                        workCanvas.drawBitmap(subBmp, null, dstRect, overPaint)
                    }
                } finally {
                    subBmp.recycle()
                }

                val frameBitmap = if (targetW == canvasW && targetH == canvasH) {
                    workCanvasBmp.copy(Bitmap.Config.ARGB_8888, false)?.apply {
                        density = Bitmap.DENSITY_NONE
                    }
                } else {
                    Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).apply {
                        density = Bitmap.DENSITY_NONE
                        scaleCanvas.setBitmap(this)
                        scaleCanvas.drawBitmap(workCanvasBmp, null, targetRect, scalePaint)
                        scaleCanvas.setBitmap(null)
                    }
                }
                if (frameBitmap != null) {
                    outFrames.add(frameBitmap)
                    durations.add(frame.delayMs)
                }

                when (frame.disposeOp) {
                    ApngDisposeOp.NONE -> Unit
                    ApngDisposeOp.BACKGROUND -> {
                        workCanvas.drawRect(dstRect, clearPaint)
                    }
                    ApngDisposeOp.PREVIOUS -> {
                        val saved = previousCopy
                        if (saved != null) {
                            workCanvas.drawBitmap(saved, 0f, 0f, srcPaint)
                            saved.recycle()
                            previousCopy = null
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            outFrames.forEach { it.recycle() }
            throw t
        } finally {
            scaleCanvas.setBitmap(null)
            previousCopy?.recycle()
            workCanvasBmp.recycle()
        }

        if (outFrames.size <= 1) {
            outFrames.forEach { it.recycle() }
            return@withContext null
        }

        val sizeKiB = ((outFrames.size.toLong() * targetW.toLong() * targetH.toLong() * 4L) / 1024L)
            .toInt()
            .coerceAtLeast(1)
        CachedApngSequence(
            width = targetW,
            height = targetH,
            frames = outFrames,
            durationsMs = durations,
            numPlays = seq.numPlays,
            isSampled = isSampled,
            sizeKiB = sizeKiB,
        )
    }

    class Factory : Decoder.Factory {
        override fun create(
            result: SourceFetchResult,
            options: Options,
            imageLoader: ImageLoader,
        ): Decoder? {
            val buffered = result.source.source()
            if (!peekIsApng(buffered)) return null
            return ApngDecoder(result.source, options)
        }
    }

    companion object {
        private fun buildSizeKeySuffix(options: Options): String {
            val w = (options.size.width as? Dimension.Pixels)?.px ?: -1
            val h = (options.size.height as? Dimension.Pixels)?.px ?: -1
            return "${w}x${h}:${options.scale.ordinal}"
        }

        private fun peekIsApng(source: BufferedSource): Boolean {
            val peek = source.peek()
            if (!peek.request(8L)) return false
            val buf = peek.buffer
            // Fast zero-allocation PNG 8-byte signature check so non-PNG images skip all allocations.
            if (buf[0L] != 0x89.toByte() ||
                buf[1L] != 0x50.toByte() ||
                buf[2L] != 0x4E.toByte() ||
                buf[3L] != 0x47.toByte() ||
                buf[4L] != 0x0D.toByte() ||
                buf[5L] != 0x0A.toByte() ||
                buf[6L] != 0x1A.toByte() ||
                buf[7L] != 0x0A.toByte()
            ) {
                return false
            }
            // Read up to 64 KiB of chunk headers to detect acTL before IDAT.
            peek.request(64L * 1024L)
            val prefixLen = peek.buffer.size.coerceAtMost(64L * 1024L).toInt()
            if (prefixLen < 20) return false
            val prefix = peek.readByteArray(prefixLen.toLong())
            return ImageContainerInspector.isApngBytes(prefix, prefix.size)
        }
    }
}

internal class ApngAnimationDrawable(
    private val intrinsicWidth: Int,
    private val intrinsicHeight: Int,
    private val frames: List<Bitmap>,
    private val durationsMs: List<Long>,
    private val numPlays: Int,
) : Drawable(), Animatable {

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    @Volatile
    private var running = false
    @Volatile
    private var frameIndex = 0
    private var completedLoops = 0

    init {
        AnimatedDrawableLifecycle.register(this)
    }

    private val tickRunnable = Runnable {
        if (!running || frames.size <= 1 || !AnimatedDrawableLifecycle.isAppResumed()) return@Runnable
        val next = frameIndex + 1
        if (next >= frames.size) {
            if (numPlays > 0) {
                completedLoops++
                if (completedLoops >= numPlays) {
                    running = false
                    return@Runnable
                }
            }
            frameIndex = 0
        } else {
            frameIndex = next
        }
        invalidateSelf()
        scheduleNextFrame()
    }

    fun onAppResumedChanged(resumed: Boolean) {
        if (resumed) {
            if (running && isVisible) {
                scheduleNextFrame()
            }
        } else {
            sharedApngMainHandler.removeCallbacks(tickRunnable)
        }
    }

    override fun getIntrinsicWidth(): Int = intrinsicWidth

    override fun getIntrinsicHeight(): Int = intrinsicHeight

    override fun draw(canvas: Canvas) {
        val bmp = frames.getOrNull(frameIndex) ?: return
        if (bmp.isRecycled) return
        canvas.drawBitmap(bmp, null, bounds, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha.coerceIn(0, 255)
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Android API")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        val changed = super.setVisible(visible, restart)
        if (visible) {
            if (restart) {
                frameIndex = 0
                completedLoops = 0
            }
            if (running) {
                scheduleNextFrame()
            }
        } else {
            sharedApngMainHandler.removeCallbacks(tickRunnable)
        }
        return changed
    }

    override fun isRunning(): Boolean = running

    override fun start() {
        if (running || frames.size <= 1) return
        running = true
        frameIndex = 0
        completedLoops = 0
        invalidateSelf()
        scheduleNextFrame()
    }

    override fun stop() {
        running = false
        sharedApngMainHandler.removeCallbacks(tickRunnable)
    }

    private fun scheduleNextFrame() {
        sharedApngMainHandler.removeCallbacks(tickRunnable)
        if (!running || !isVisible || !AnimatedDrawableLifecycle.isAppResumed()) return
        val delay = durationsMs.getOrElse(frameIndex) { 100L }.coerceAtLeast(20L)
        sharedApngMainHandler.postAtTime(tickRunnable, SystemClock.uptimeMillis() + delay)
    }
}

/**
 * Decodes GIFs via Coil's [AnimatedImageDecoder] first and automatically recovers truncated or
 * missing-trailer GIF streams (`Incomplete input` / missing 0x3B) that cause ImageDecoder to fail.
 */
internal class ResilientGifDecoder(
    private val source: ImageSource,
    private val options: Options,
    private val enforceMinimumFrameDelay: Boolean = Build.VERSION.SDK_INT < 34,
) : Decoder {

    override suspend fun decode(): DecodeResult? = gifDecodeSemaphore.withPermit {
        val backingFile = source.fileOrNull()?.toFile()
        if (backingFile != null) {
            val primaryResult = runCatching {
                AnimatedImageDecoder(source, options, enforceMinimumFrameDelay).decode()
            }.getOrNull()
            if (primaryResult != null && primaryResult.image !is coil3.BitmapImage) {
                return@withPermit primaryResult
            }
            val rawBytes = withContext(Dispatchers.IO) {
                runCatching {
                    backingFile.takeIf { it.exists() && it.length() in 1L..MAX_ANIMATED_SOURCE_BYTES }?.readBytes()
                }.getOrNull()
            } ?: return@withPermit primaryResult
            if (primaryResult != null && GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(rawBytes) == null) {
                return@withPermit primaryResult
            }
            return@withPermit decodeResilientFromBytes(rawBytes) ?: primaryResult
        }

        val rawBytes = withContext(Dispatchers.IO) {
            source.use { readSourceBytesBounded(it, MAX_ANIMATED_SOURCE_BYTES) }
        } ?: return@withPermit null
        val memSource = ImageSource(Buffer().write(rawBytes), options.fileSystem)
        val primaryResult = runCatching {
            AnimatedImageDecoder(memSource, options, enforceMinimumFrameDelay).decode()
        }.getOrNull()
        if (primaryResult != null && primaryResult.image !is coil3.BitmapImage) {
            return@withPermit primaryResult
        }
        if (primaryResult != null && GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(rawBytes) == null) {
            return@withPermit primaryResult
        }
        decodeResilientFromBytes(rawBytes) ?: primaryResult
    }

    private suspend fun decodeResilientFromBytes(rawBytes: ByteArray): DecodeResult? {
        val sanitized = GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(rawBytes)
        val candidates = if (sanitized != null) listOf(sanitized, rawBytes) else listOf(rawBytes)
        var staticFallback: DecodeResult? = null

        for (candidate in candidates) {
            val animRes = try {
                val src = ImageSource(Buffer().write(candidate), options.fileSystem)
                AnimatedImageDecoder(src, options, enforceMinimumFrameDelay).decode()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (animRes != null) {
                if (animRes.image !is coil3.BitmapImage) {
                    return animRes
                }
                if (staticFallback == null) {
                    staticFallback = animRes
                }
            }
        }

        for (candidate in candidates) {
            val partialDrawableRes = withContext(Dispatchers.Default) {
                try {
                    var sampled = false
                    val drawable = ImageDecoder.decodeDrawable(
                        ImageDecoder.createSource(ByteBuffer.wrap(candidate)),
                    ) { decoder, info, _ ->
                        decoder.setOnPartialImageListener { true }
                        decoder.allocator = if (options.bitmapConfig == Bitmap.Config.HARDWARE) {
                            ImageDecoder.ALLOCATOR_HARDWARE
                        } else {
                            ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                        val origW = info.size.width
                        val origH = info.size.height
                        if (origW > 0 && origH > 0) {
                            val (dstW, dstH, isSampled) = computeTargetSize(origW, origH, options)
                            if (isSampled) {
                                sampled = true
                                decoder.setTargetSize(dstW, dstH)
                            }
                        }
                    }
                    if (drawable is Animatable) {
                        if (drawable is AnimatedImageDrawable) {
                            drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        }
                        val scaled = ScaleDrawable(drawable, options.scale)
                        DecodeResult(scaled.asImage(shareable = false), isSampled = sampled) to true
                    } else {
                        val staticImg = (drawable as? BitmapDrawable)?.bitmap?.asImage(shareable = true)
                            ?: drawable.asImage(shareable = true)
                        DecodeResult(staticImg, isSampled = sampled) to false
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
            }
            if (partialDrawableRes != null) {
                if (partialDrawableRes.second) {
                    return partialDrawableRes.first
                }
                if (staticFallback == null) {
                    staticFallback = partialDrawableRes.first
                }
            }
        }

        for (candidate in candidates) {
            val movieRes = try {
                val src = ImageSource(Buffer().write(candidate), options.fileSystem)
                GifDecoder(src, options, enforceMinimumFrameDelay).decode()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (movieRes != null) {
                return movieRes
            }
        }

        return staticFallback ?: decodeStaticFallbackFromBytes(candidates, options)
    }

    class Factory(
        private val enforceMinimumFrameDelay: Boolean = Build.VERSION.SDK_INT < 34,
    ) : Decoder.Factory {
        override fun create(
            result: SourceFetchResult,
            options: Options,
            imageLoader: ImageLoader,
        ): Decoder? {
            val peek = result.source.source().peek()
            if (!peek.request(6L)) return null
            val buf = peek.buffer
            // Fast zero-allocation GIF87a / GIF89a header check.
            val b4 = buf[4L]
            if (buf[0L] != 'G'.code.toByte() ||
                buf[1L] != 'I'.code.toByte() ||
                buf[2L] != 'F'.code.toByte() ||
                buf[3L] != '8'.code.toByte() ||
                (b4 != '7'.code.toByte() && b4 != '9'.code.toByte()) ||
                buf[5L] != 'a'.code.toByte()
            ) {
                return null
            }
            return ResilientGifDecoder(result.source, capAnimatedDecodeOptions(options), enforceMinimumFrameDelay)
        }
    }
}

/**
 * Decodes static thumbnails and cover icons via [BitmapFactoryDecoder] first, then falls back to
 * [GifStreamSanitizer] + partial [ImageDecoder]/[BitmapFactory] decoding when a GIF stream is
 * truncated or missing its 0x3B trailer.
 */
internal class ResilientStaticImageDecoder(
    private val result: SourceFetchResult,
    private val options: Options,
    private val imageLoader: ImageLoader,
    private val bitmapFactory: BitmapFactoryDecoder.Factory,
) : Decoder {

    override suspend fun decode(): DecodeResult? {
        val source = result.source
        val backingFile = source.fileOrNull()?.toFile()
        if (backingFile != null) {
            val primary = try {
                bitmapFactory.create(result, options, imageLoader).decode()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (primary != null) {
                return primary
            }
            val rawBytes = withContext(Dispatchers.IO) {
                runCatching {
                    backingFile.takeIf { it.exists() && it.length() in 1L..MAX_ANIMATED_SOURCE_BYTES }?.readBytes()
                }.getOrNull()
            } ?: return null
            return decodeStaticCandidates(rawBytes)
        }

        val rawBytes = withContext(Dispatchers.IO) {
            source.use { readSourceBytesBounded(it, MAX_ANIMATED_SOURCE_BYTES) }
        } ?: return null
        val memResult = SourceFetchResult(
            source = ImageSource(Buffer().write(rawBytes), options.fileSystem),
            mimeType = result.mimeType,
            dataSource = result.dataSource,
        )
        val primary = try {
            bitmapFactory.create(memResult, options, imageLoader).decode()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        if (primary != null) {
            return primary
        }
        return decodeStaticCandidates(rawBytes)
    }

    private suspend fun decodeStaticCandidates(rawBytes: ByteArray): DecodeResult? {
        val sanitized = if (ImageContainerInspector.isGifHeader(rawBytes, rawBytes.size)) {
            GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(rawBytes)
        } else {
            null
        }
        val candidates = if (sanitized != null) listOf(sanitized, rawBytes) else listOf(rawBytes)
        return decodeStaticFallbackFromBytes(candidates, options)
    }

    class Factory : Decoder.Factory {
        override fun create(
            result: SourceFetchResult,
            options: Options,
            imageLoader: ImageLoader,
        ): Decoder = ResilientStaticImageDecoder(result, options, imageLoader, SharedBitmapFactoryDecoderFactory)

        companion object {
            internal val SharedBitmapFactoryDecoderFactory = BitmapFactoryDecoder.Factory()
            internal val SharedFactory = Factory()
        }
    }
}

private suspend fun decodeStaticFallbackFromBytes(
    candidates: List<ByteArray>,
    options: Options,
): DecodeResult? = withContext(Dispatchers.Default) {
    for (candidate in candidates) {
        ensureActive()
        val imageDecoderRes = try {
            var sampled = false
            val bitmap = ImageDecoder.decodeBitmap(
                ImageDecoder.createSource(ByteBuffer.wrap(candidate)),
            ) { decoder, info, _ ->
                decoder.setOnPartialImageListener { true }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val origW = info.size.width
                val origH = info.size.height
                if (origW > 0 && origH > 0) {
                    val (dstW, dstH, isSampled) = computeTargetSize(origW, origH, options)
                    if (isSampled) {
                        sampled = true
                        decoder.setTargetSize(dstW, dstH)
                    }
                }
            }
            DecodeResult(bitmap.asImage(shareable = true), isSampled = sampled)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        if (imageDecoderRes != null) {
            return@withContext imageDecoderRes
        }
    }

    for (candidate in candidates) {
        ensureActive()
        val bitmapFactoryRes = try {
            val boundsOpts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(candidate, 0, candidate.size, boundsOpts)
            val origW = boundsOpts.outWidth
            val origH = boundsOpts.outHeight
            val sampleSize = if (origW > 0 && origH > 0) {
                val (dstW, dstH, _) = computeTargetSize(origW, origH, options)
                computePowerOfTwoSampleSize(origW, origH, dstW, dstH)
            } else {
                1
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeByteArray(candidate, 0, candidate.size, decodeOpts)
                ?: continue
            DecodeResult(
                image = bitmap.asImage(shareable = true),
                isSampled = sampleSize > 1 || (origW > 0 && bitmap.width < origW),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        if (bitmapFactoryRes != null) {
            return@withContext bitmapFactoryRes
        }
    }
    null
}

private fun computePowerOfTwoSampleSize(
    srcWidth: Int,
    srcHeight: Int,
    dstWidth: Int,
    dstHeight: Int,
): Int {
    if (srcWidth <= 0 || srcHeight <= 0 || dstWidth <= 0 || dstHeight <= 0) return 1
    var inSampleSize = 1
    if (srcHeight > dstHeight || srcWidth > dstWidth) {
        val halfHeight = srcHeight / 2
        val halfWidth = srcWidth / 2
        while ((halfHeight / inSampleSize) >= dstHeight && (halfWidth / inSampleSize) >= dstWidth) {
            inSampleSize *= 2
        }
    }
    return inSampleSize.coerceAtLeast(1)
}

private fun capAnimatedDecodeOptions(options: Options): Options {
    val reqW = (options.size.width as? Dimension.Pixels)?.px
    val reqH = (options.size.height as? Dimension.Pixels)?.px
    if (reqW == null || reqH == null) {
        val cappedW = reqW?.coerceAtMost(MAX_ANIMATED_DECODE_EDGE_PX) ?: MAX_ANIMATED_DECODE_EDGE_PX
        val cappedH = reqH?.coerceAtMost(MAX_ANIMATED_DECODE_EDGE_PX) ?: MAX_ANIMATED_DECODE_EDGE_PX
        return options.copy(size = Size(cappedW, cappedH), scale = Scale.FIT)
    }
    val longest = maxOf(reqW, reqH)
    if (longest <= MAX_ANIMATED_DECODE_EDGE_PX) return options
    val ratio = MAX_ANIMATED_DECODE_EDGE_PX.toDouble() / longest.toDouble()
    val cappedW = (reqW * ratio).roundToInt().coerceAtLeast(1)
    val cappedH = (reqH * ratio).roundToInt().coerceAtLeast(1)
    return options.copy(size = Size(cappedW, cappedH))
}

private fun readSourceBytesBounded(source: ImageSource, maxBytes: Long): ByteArray? = runCatching {
    val buffered = source.source()
    val out = Buffer()
    var total = 0L
    while (true) {
        val read = buffered.read(out, 16L * 1024L)
        if (read < 0L) break
        total += read
        if (total > maxBytes) return@runCatching null
    }
    out.readByteArray()
}.getOrNull()

private fun computeTargetSize(
    srcWidth: Int,
    srcHeight: Int,
    options: Options,
): Triple<Int, Int, Boolean> {
    val reqW = (options.size.width as? Dimension.Pixels)?.px ?: srcWidth
    val reqH = (options.size.height as? Dimension.Pixels)?.px ?: srcHeight
    val multiplier = DecodeUtils.computeSizeMultiplier(
        srcWidth = srcWidth,
        srcHeight = srcHeight,
        dstWidth = reqW,
        dstHeight = reqH,
        scale = options.scale,
        maxSize = options.maxBitmapSize,
    ).coerceAtMost(1.0)
    val dstW = (srcWidth * multiplier).roundToInt().coerceAtLeast(1)
    val dstH = (srcHeight * multiplier).roundToInt().coerceAtLeast(1)
    return Triple(dstW, dstH, dstW < srcWidth || dstH < srcHeight)
}

private fun computeApngTargetSize(
    srcWidth: Int,
    srcHeight: Int,
    frameCount: Int,
    options: Options,
): Triple<Int, Int, Boolean> {
    var (dstW, dstH, _) = computeTargetSize(srcWidth, srcHeight, options)
    val longest = maxOf(dstW, dstH)
    if (longest > MAX_APNG_DIMENSION_PX) {
        val ratio = MAX_APNG_DIMENSION_PX.toDouble() / longest.toDouble()
        dstW = (dstW * ratio).roundToInt().coerceAtLeast(16)
        dstH = (dstH * ratio).roundToInt().coerceAtLeast(16)
    }
    val estBytes = frameCount.toLong() * dstW.toLong() * dstH.toLong() * 4L
    if (estBytes > MAX_APNG_TOTAL_BYTES) {
        val ratio = sqrt(MAX_APNG_TOTAL_BYTES.toDouble() / (frameCount.toDouble() * dstW.toDouble() * dstH.toDouble() * 4.0))
        dstW = (dstW * ratio).roundToInt().coerceAtLeast(16)
        dstH = (dstH * ratio).roundToInt().coerceAtLeast(16)
    }
    return Triple(dstW, dstH, dstW < srcWidth || dstH < srcHeight)
}
