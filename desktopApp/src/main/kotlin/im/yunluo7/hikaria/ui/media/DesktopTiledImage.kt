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
internal const val MAX_DESKTOP_RASTER_PIXELS = 64_000_000L
internal const val MAX_DESKTOP_TILE_CACHE_BYTES = 64L * 1024L * 1024L

internal class DesktopTiledImageSession private constructor(
    private val sourceImage: SkiaImage,
    private val rasterBitmap: Bitmap?,
    val nativeWidth: Int,
    val nativeHeight: Int,
    private val maxCacheBytes: Long = MAX_DESKTOP_TILE_CACHE_BYTES,
    private val maxCachedTiles: Int = MAX_CACHED_TILES,
) {
    private val decoderLock = Any()
    private val cacheLock = Any()
    private val tilePaint = Paint()

    @Volatile
    private var closed = false

    private val tileCache = LinkedHashMap<TileKey, ImageBitmap>(64, 0.75f, true)
    private var tileCacheBytes: Long = 0L
    private var pinnedVisibleOrder: List<TileKey> = emptyList()
    private var pinnedVisibleRanks: Map<TileKey, Int> = emptyMap()

    private fun tileByteSize(bitmap: ImageBitmap): Long =
        bitmap.width.toLong() * bitmap.height.toLong() * 4L

    /**
     * Records the current visible tiles ordered from focal center (`index 0`) outward so outer edge
     * tiles can never evict currently visible center tiles when cache capacity is tight.
     */
    fun updateVisibleTilePriority(orderedVisibleKeys: List<TileKey>) {
        synchronized(cacheLock) {
            if (closed) return
            pinnedVisibleOrder = orderedVisibleKeys
            pinnedVisibleRanks = if (orderedVisibleKeys.isEmpty()) {
                emptyMap()
            } else {
                HashMap<TileKey, Int>(orderedVisibleKeys.size * 2).apply {
                    orderedVisibleKeys.forEachIndexed { idx, key -> put(key, idx) }
                }
            }
            // Touch visible cached tiles in reverse order so index 0 (center) stays most-recently-used.
            for (i in orderedVisibleKeys.lastIndex downTo 0) {
                tileCache[orderedVisibleKeys[i]]
            }
        }
    }

    fun getCachedTile(key: TileKey): ImageBitmap? = synchronized(cacheLock) {
        if (closed) null else tileCache[key]
    }

    fun hasCachedTile(key: TileKey): Boolean = synchronized(cacheLock) {
        !closed && tileCache.containsKey(key)
    }

    fun putCachedTile(key: TileKey, bitmap: ImageBitmap) {
        synchronized(cacheLock) {
            if (closed) return
            val bytes = tileByteSize(bitmap).coerceAtLeast(0L)
            if (bytes > maxCacheBytes || maxCachedTiles <= 0) return

            // If inserting an outer tile would force evicting a higher-priority (closer-to-center)
            // visible tile because every cached tile is pinned and closer to center, skip caching
            // the outer tile rather than thrashing focal center tiles.
            val incomingRank = pinnedVisibleRanks[key]
            val old = tileCache.remove(key)
            if (old != null) {
                tileCacheBytes -= tileByteSize(old).coerceAtLeast(0L)
            }
            tileCache[key] = bitmap
            tileCacheBytes += bytes
            evictIfNeededLocked(justInsertedKey = key, incomingRank = incomingRank)
        }
    }

    private fun evictIfNeededLocked(justInsertedKey: TileKey, incomingRank: Int?) {
        while (tileCacheBytes > maxCacheBytes || tileCache.size > maxCachedTiles) {
            // Pass 1: evict eldest off-screen (unpinned) tile first.
            var evicted = false
            val it = tileCache.entries.iterator()
            while (it.hasNext()) {
                val entry = it.next()
                if (entry.key != justInsertedKey && entry.key !in pinnedVisibleRanks) {
                    tileCacheBytes -= tileByteSize(entry.value).coerceAtLeast(0L)
                    it.remove()
                    evicted = true
                    break
                }
            }
            if (evicted) continue

            // Pass 2: all cached tiles are currently visible — evict the outermost (highest rank) tile
            // so focal center tiles (rank 0, 1, ...) are NEVER evicted by perimeter tiles!
            var victimKey: TileKey? = null
            var worstRank = -1
            for (k in tileCache.keys) {
                val rank = pinnedVisibleRanks[k] ?: Int.MAX_VALUE
                if (rank > worstRank) {
                    worstRank = rank
                    victimKey = k
                }
            }
            // If the just-inserted tile itself is the outermost tile, evict it rather than a center tile.
            if (victimKey == null || (incomingRank != null && worstRank < incomingRank)) {
                victimKey = justInsertedKey
            }
            val removed = tileCache.remove(victimKey)
            if (removed != null) {
                tileCacheBytes -= tileByteSize(removed).coerceAtLeast(0L)
            } else {
                break
            }
        }
        if (tileCacheBytes < 0L) tileCacheBytes = 0L
    }

    internal fun currentCacheBytesForTest(): Long = synchronized(cacheLock) { tileCacheBytes }

    internal fun currentCachedTileCountForTest(): Int = synchronized(cacheLock) { tileCache.size }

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
            tileCacheBytes = 0L
            pinnedVisibleOrder = emptyList()
            pinnedVisibleRanks = emptyMap()
        }
    }

    companion object {
        internal const val MAX_CACHED_TILES = 64

        internal fun openForTest(
            file: File,
            maxCacheBytes: Long = MAX_DESKTOP_TILE_CACHE_BYTES,
            maxCachedTiles: Int = MAX_CACHED_TILES,
        ): DesktopTiledImageSession? = openInternal(file, maxCacheBytes, maxCachedTiles)

        fun open(file: File): DesktopTiledImageSession? = openInternal(
            file = file,
            maxCacheBytes = MAX_DESKTOP_TILE_CACHE_BYTES,
            maxCachedTiles = MAX_CACHED_TILES,
        )

        private fun openInternal(
            file: File,
            maxCacheBytes: Long,
            maxCachedTiles: Int,
        ): DesktopTiledImageSession? {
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
                        maxCacheBytes = maxCacheBytes,
                        maxCachedTiles = maxCachedTiles,
                    )
                }
                runCatching { bmp.close() }
            }

            return DesktopTiledImageSession(
                sourceImage = encoded,
                rasterBitmap = null,
                nativeWidth = w,
                nativeHeight = h,
                maxCacheBytes = maxCacheBytes,
                maxCachedTiles = maxCachedTiles,
            )
        }
    }
}
