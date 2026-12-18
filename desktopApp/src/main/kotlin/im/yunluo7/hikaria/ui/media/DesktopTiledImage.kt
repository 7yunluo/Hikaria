// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import im.yunluo7.hikaria.data.ImageContainerInspector
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import java.io.File
import kotlin.math.roundToInt

private const val MAX_DESKTOP_TILED_SOURCE_BYTES = 64L * 1024L * 1024L
private const val MAX_DESKTOP_RASTER_PIXELS = 64_000_000L
private const val MAX_DESKTOP_TILE_CACHE_BYTES = 24L * 1024L * 1024L

internal class DesktopTiledImageSession private constructor(
    private val sourceImage: SkiaImage,
    private val rasterBitmap: Bitmap?,
    val nativeWidth: Int,
    val nativeHeight: Int,
) {
    private val decoderLock = Any()
    private val cacheLock = Any()
    private val tilePaint = Paint()

    @Volatile
    private var closed = false

    private val tileCache = ByteBudgetLruCache<TileKey, ImageBitmap>(
        maxBytes = MAX_DESKTOP_TILE_CACHE_BYTES,
        maxEntries = MAX_CACHED_TILES,
    ) { it.width.toLong() * it.height.toLong() * 4L }

    fun getCachedTile(key: TileKey): ImageBitmap? = synchronized(cacheLock) {
        if (closed) null else tileCache.get(key)
    }

    fun hasCachedTile(key: TileKey): Boolean = synchronized(cacheLock) {
        !closed && tileCache.get(key) != null
    }

    fun putCachedTile(key: TileKey, bitmap: ImageBitmap) {
        synchronized(cacheLock) {
            if (!closed) {
                tileCache.put(key, bitmap)
            }
        }
    }

    fun decodeTile(spec: VisibleTileSpec): ImageBitmap? {
        if (closed) return null
        getCachedTile(spec.key)?.let { return it }

        val srcLeft = spec.srcLeft.coerceIn(0, nativeWidth)
        val srcTop = spec.srcTop.coerceIn(0, nativeHeight)
        val srcRight = spec.srcRight.coerceIn(srcLeft, nativeWidth)
        val srcBottom = spec.srcBottom.coerceIn(srcTop, nativeHeight)
        val srcW = srcRight - srcLeft
        val srcH = srcBottom - srcTop
        if (srcW <= 0 || srcH <= 0) return null

        val sample = spec.key.sampleSize.coerceAtLeast(1)
        val dstW = (srcW.toFloat() / sample.toFloat()).roundToInt().coerceAtLeast(1)
        val dstH = (srcH.toFloat() / sample.toFloat()).roundToInt().coerceAtLeast(1)

        val tileBitmap = synchronized(decoderLock) {
            if (closed) return null
            runCatching {
                val outBmp = Bitmap()
                var transferred = false
                try {
                    outBmp.allocPixels(ImageInfo.makeN32Premul(dstW, dstH))
                    outBmp.erase(0)
                    SkiaCanvas(outBmp).use { canvas ->
                        canvas.drawImageRect(
                            image = sourceImage,
                            src = Rect.makeLTRB(
                                srcLeft.toFloat(),
                                srcTop.toFloat(),
                                srcRight.toFloat(),
                                srcBottom.toFloat(),
                            ),
                            dst = Rect.makeWH(dstW.toFloat(), dstH.toFloat()),
                            samplingMode = if (dstW == srcW && dstH == srcH) {
                                SamplingMode.DEFAULT
                            } else {
                                SamplingMode.MITCHELL
                            },
                            paint = tilePaint,
                            strict = false,
                        )
                    }
                    outBmp.setImmutable()
                    transferred = true
                    outBmp.asComposeImageBitmap()
                } finally {
                    if (!transferred) {
                        outBmp.close()
                    }
                }
            }.getOrNull()
        } ?: return null

        putCachedTile(spec.key, tileBitmap)
        return tileBitmap
    }

    fun close() {
        synchronized(decoderLock) {
            if (closed) return
            closed = true
            runCatching { tilePaint.close() }
            runCatching { sourceImage.close() }
            runCatching { rasterBitmap?.close() }
        }
        synchronized(cacheLock) {
            tileCache.clear()
        }
    }

    companion object {
        private const val MAX_CACHED_TILES = 36

        fun open(file: File): DesktopTiledImageSession? {
            if (!file.exists() || !file.isFile) return null
            val len = file.length()
            if (len !in 1L..MAX_DESKTOP_TILED_SOURCE_BYTES) return null
            if (ImageContainerInspector.inspectFile(file).isAnimated) return null

            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
            val encoded = runCatching { SkiaImage.makeFromEncoded(bytes) }.getOrNull() ?: return null
            val w = encoded.width
            val h = encoded.height
            if (w <= 0 || h <= 0) {
                encoded.close()
                return null
            }

            if (w.toLong() * h.toLong() <= MAX_DESKTOP_RASTER_PIXELS) {
                val bmp = Bitmap()
                val materialized = runCatching {
                    bmp.allocPixels(ImageInfo.makeN32Premul(w, h))
                    if (encoded.readPixels(bmp, 0, 0)) {
                        // Marking immutable before makeFromBitmap shares SkPixelRef with zero copy.
                        bmp.setImmutable()
                        SkiaImage.makeFromBitmap(bmp)
                    } else {
                        null
                    }
                }.getOrNull()
                if (materialized != null) {
                    encoded.close()
                    return DesktopTiledImageSession(
                        sourceImage = materialized,
                        rasterBitmap = bmp,
                        nativeWidth = w,
                        nativeHeight = h,
                    )
                }
                runCatching { bmp.close() }
            }

            return DesktopTiledImageSession(
                sourceImage = encoded,
                rasterBitmap = null,
                nativeWidth = w,
                nativeHeight = h,
            )
        }
    }
}
