// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import im.yunluo7.hikaria.data.ImageContainerInspector
import java.io.File

internal data class OriginalImageFileInfo(
    val file: File,
    val rawWidth: Int,
    val rawHeight: Int,
    val nativeWidth: Int,
    val nativeHeight: Int,
    val exifOrientation: Int,
    val isAnimated: Boolean,
)

internal fun inspectOriginalImageFile(file: File): OriginalImageFileInfo? {
    if (!file.exists() || !file.isFile || file.length() <= 0L) return null
    val isAnimated = ImageContainerInspector.inspectFile(file).isAnimated
    val boundsOpts = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }
    BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
    val rawWidth = boundsOpts.outWidth
    val rawHeight = boundsOpts.outHeight
    if (rawWidth <= 0 || rawHeight <= 0) return null

    val exifOrientation = runCatching {
        ExifInterface(file).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val (nativeWidth, nativeHeight) = orientedDimensionsForExif(rawWidth, rawHeight, exifOrientation)
    return OriginalImageFileInfo(
        file = file,
        rawWidth = rawWidth,
        rawHeight = rawHeight,
        nativeWidth = nativeWidth,
        nativeHeight = nativeHeight,
        exifOrientation = exifOrientation,
        isAnimated = isAnimated,
    )
}

/**
 * Thread-safe, byte- and count-budgeted tile cache with center-first eviction protection.
 *
 * `computeVisibleTiles(...)` orders tiles center-first (index 0 = focal center, last index = outer
 * edge). Standard LRU caches invert that order during center-first draws/decodes so outer edge
 * tiles push focal center tiles to the LRU head and evict them first. This cache sizes up to
 * 48 MiB / 48 tiles (covering full QHD+ and tablet viewports at 0 B idle cost once closed) and
 * evicts non-pinned / stale-`sampleSize` / outer-edge tiles strictly before focal center tiles.
 */
internal class TiledBitmapCache<V : Any>(
    val maxBytes: Long = DEFAULT_MAX_TILE_CACHE_BYTES,
    val minEntries: Int = DEFAULT_MIN_CACHED_TILES,
    val maxEntries: Int = DEFAULT_MAX_CACHED_TILES,
    private val sizeOf: (TileKey, V) -> Long,
) {
    private class Entry<V>(
        val value: V,
        val bytes: Long,
        var accessSeq: Long,
    )

    private val lock = Any()
    private val map = LinkedHashMap<TileKey, Entry<V>>(64, 0.75f, false)
    private var totalBytes: Long = 0L
    private var accessCounter: Long = 0L

    private var pinnedRankByKey: HashMap<TileKey, Int>? = null
    private var activeSampleSize: Int = -1
    private val recentCols = IntArray(FOCAL_WINDOW_SIZE)
    private val recentRows = IntArray(FOCAL_WINDOW_SIZE)
    private var recentCount: Int = 0
    private var recentCursor: Int = 0

    fun get(key: TileKey): V? = synchronized(lock) {
        val entry = map[key] ?: return null
        entry.accessSeq = ++accessCounter
        recordFocalSampleLocked(key)
        entry.value
    }

    fun containsKey(key: TileKey): Boolean = synchronized(lock) {
        map.containsKey(key)
    }

    fun size(): Int = synchronized(lock) {
        map.size
    }

    fun currentBytes(): Long = synchronized(lock) {
        totalBytes
    }

    fun keysSnapshot(): Set<TileKey> = synchronized(lock) {
        LinkedHashSet(map.keys)
    }

    /**
     * Marks the current viewport's visible tiles in center-first order (index 0 = focal center) so
     * non-pinned and outer tiles are strictly evicted before inner focal tiles.
     */
    fun pinVisibleKeys(keysInCenterFirstOrder: List<TileKey>) {
        synchronized(lock) {
            if (keysInCenterFirstOrder.isEmpty()) {
                pinnedRankByKey = null
                return
            }
            val ranks = HashMap<TileKey, Int>(keysInCenterFirstOrder.size * 2)
            // Touch in reverse order so index 0 (focal center) gets the newest accessSeq too.
            for (i in keysInCenterFirstOrder.lastIndex downTo 0) {
                val key = keysInCenterFirstOrder[i]
                ranks[key] = i
                map[key]?.let { it.accessSeq = ++accessCounter }
            }
            pinnedRankByKey = ranks
            val center = keysInCenterFirstOrder[0]
            activeSampleSize = center.sampleSize
            recentCols[0] = center.col
            recentRows[0] = center.row
            recentCount = 1
            recentCursor = 1 % FOCAL_WINDOW_SIZE
        }
    }

    fun put(key: TileKey, value: V): V? {
        val entryBytes = sizeOf(key, value).coerceAtLeast(1L)
        synchronized(lock) {
            val prev = map.put(key, Entry(value, entryBytes, ++accessCounter))
            if (prev != null) {
                totalBytes = (totalBytes - prev.bytes).coerceAtLeast(0L)
            }
            totalBytes += entryBytes
            recordFocalSampleLocked(key)
            evictIfNeededLocked(incomingKey = key)
            return prev?.value
        }
    }

    fun clear() {
        synchronized(lock) {
            map.clear()
            totalBytes = 0L
            pinnedRankByKey = null
            activeSampleSize = -1
            recentCount = 0
            recentCursor = 0
        }
    }

    private fun recordFocalSampleLocked(key: TileKey) {
        if (key.sampleSize != activeSampleSize) {
            activeSampleSize = key.sampleSize
            recentCount = 0
            recentCursor = 0
        } else if (recentCount > 0) {
            val (cx, cy) = focalCenterLocked()
            val dc = key.col.toFloat() - cx
            val dr = key.row.toFloat() - cy
            if (dc * dc + dr * dr > PAN_JUMP_RESET_DIST_SQ) {
                recentCount = 0
                recentCursor = 0
            }
        }
        recentCols[recentCursor] = key.col
        recentRows[recentCursor] = key.row
        recentCursor = (recentCursor + 1) % FOCAL_WINDOW_SIZE
        if (recentCount < FOCAL_WINDOW_SIZE) {
            recentCount++
        }
    }

    private fun focalCenterLocked(): Pair<Float, Float> {
        if (recentCount <= 0) return 0f to 0f
        var sumC = 0
        var sumR = 0
        for (i in 0 until recentCount) {
            sumC += recentCols[i]
            sumR += recentRows[i]
        }
        return (sumC.toFloat() / recentCount.toFloat()) to (sumR.toFloat() / recentCount.toFloat())
    }

    private fun evictIfNeededLocked(incomingKey: TileKey) {
        while ((totalBytes > maxBytes || map.size > maxEntries) && map.size > minEntries) {
            val victim = selectVictimLocked(incomingKey) ?: break
            val removed = map.remove(victim) ?: break
            totalBytes = (totalBytes - removed.bytes).coerceAtLeast(0L)
        }
    }

    private fun selectVictimLocked(incomingKey: TileKey): TileKey? {
        val ranks = pinnedRankByKey
        val (centerCol, centerRow) = focalCenterLocked()
        val preferredSampleSize = activeSampleSize
        val allowEvictIncoming = ranks != null && incomingKey !in ranks

        var bestKey: TileKey? = null
        var bestTier = -1
        var bestScore = Double.NEGATIVE_INFINITY
        var bestOldestSeq = Long.MAX_VALUE

        for ((key, entry) in map) {
            if (key == incomingKey && map.size > 1 && !allowEvictIncoming) {
                continue
            }
            val isPinned = ranks != null && key in ranks
            val sameSample = key.sampleSize == preferredSampleSize
            val dc = key.col.toDouble() - centerCol.toDouble()
            val dr = key.row.toDouble() - centerRow.toDouble()
            val distSq = dc * dc + dr * dr

            val tier: Int
            val score: Double
            if (ranks != null) {
                if (!isPinned) {
                    tier = if (!sameSample) 4 else 3
                    score = distSq
                } else {
                    tier = if (!sameSample) 2 else 1
                    score = (ranks[key] ?: Int.MAX_VALUE).toDouble()
                }
            } else {
                tier = if (!sameSample) 4 else 3
                score = distSq
            }

            if (tier > bestTier ||
                (tier == bestTier && score > bestScore) ||
                (tier == bestTier && score == bestScore && entry.accessSeq < bestOldestSeq)
            ) {
                bestKey = key
                bestTier = tier
                bestScore = score
                bestOldestSeq = entry.accessSeq
            }
        }
        return bestKey
    }

    companion object {
        const val DEFAULT_MIN_CACHED_TILES = 12
        const val DEFAULT_MAX_CACHED_TILES = 48
        const val DEFAULT_MAX_TILE_CACHE_BYTES = 48L * 1024L * 1024L
        private const val FOCAL_WINDOW_SIZE = 32
        private const val PAN_JUMP_RESET_DIST_SQ = 36f
    }
}

internal class AndroidTiledImageSession private constructor(
    private val decoder: BitmapRegionDecoder,
    val rawWidth: Int,
    val rawHeight: Int,
    val nativeWidth: Int,
    val nativeHeight: Int,
    private val exifOrientation: Int,
) {
    private val decoderLock = Any()
    private val reusableRegionRect = Rect()

    @Volatile
    private var closed = false

    private val tileCache = TiledBitmapCache<ImageBitmap>(
        maxBytes = MAX_TILE_CACHE_BYTES,
        minEntries = MIN_CACHED_TILES,
        maxEntries = MAX_CACHED_TILES,
        sizeOf = { _, bmp -> (bmp.width.toLong() * bmp.height.toLong() * 4L).coerceAtLeast(1L) },
    )

    fun pinVisibleTiles(specs: List<VisibleTileSpec>) {
        if (!closed) {
            tileCache.pinVisibleKeys(specs.map { it.key })
        }
    }

    fun getCachedTile(key: TileKey): ImageBitmap? =
        if (closed) null else tileCache.get(key)

    fun hasCachedTile(key: TileKey): Boolean =
        !closed && tileCache.containsKey(key)

    fun putCachedTile(key: TileKey, bitmap: ImageBitmap) {
        if (!closed) {
            tileCache.put(key, bitmap)
        }
    }

    fun decodeTile(spec: VisibleTileSpec): ImageBitmap? {
        if (closed) return null
        getCachedTile(spec.key)?.let { return it }

        val rawRect = mapOrientedRectToRaw(
            oriented = TileRect(
                left = spec.srcLeft,
                top = spec.srcTop,
                right = spec.srcRight,
                bottom = spec.srcBottom,
            ),
            rawWidth = rawWidth,
            rawHeight = rawHeight,
            exifOrientation = exifOrientation,
        )
        if (rawRect.right <= rawRect.left || rawRect.bottom <= rawRect.top) {
            return null
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = spec.key.sampleSize.coerceAtLeast(1)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val rawBitmap = synchronized(decoderLock) {
            if (closed) return null
            reusableRegionRect.set(rawRect.left, rawRect.top, rawRect.right, rawRect.bottom)
            runCatching {
                decoder.decodeRegion(reusableRegionRect, decodeOpts)
            }.getOrNull()
        } ?: return null

        val finalBitmap = applyExifOrientationIfNeeded(rawBitmap, exifOrientation)
        val imageBitmap = finalBitmap.asImageBitmap()
        putCachedTile(spec.key, imageBitmap)
        return imageBitmap
    }

    fun close() {
        synchronized(decoderLock) {
            if (closed) return
            closed = true
            runCatching { decoder.recycle() }
        }
        tileCache.clear()
    }

    companion object {
        internal const val MIN_CACHED_TILES = TiledBitmapCache.DEFAULT_MIN_CACHED_TILES
        internal const val MAX_CACHED_TILES = TiledBitmapCache.DEFAULT_MAX_CACHED_TILES
        internal const val MAX_TILE_CACHE_BYTES = TiledBitmapCache.DEFAULT_MAX_TILE_CACHE_BYTES

        fun open(info: OriginalImageFileInfo): AndroidTiledImageSession? {
            if (info.isAnimated || info.rawWidth <= 0 || info.rawHeight <= 0) return null
            val decoder = runCatching {
                ParcelFileDescriptor.open(info.file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    BitmapRegionDecoder.newInstance(pfd)
                }
            }.getOrNull() ?: return null
            return AndroidTiledImageSession(
                decoder = decoder,
                rawWidth = info.rawWidth,
                rawHeight = info.rawHeight,
                nativeWidth = info.nativeWidth,
                nativeHeight = info.nativeHeight,
                exifOrientation = info.exifOrientation,
            )
        }

        private fun applyExifOrientationIfNeeded(bitmap: Bitmap, exifOrientation: Int): Bitmap {
            if (exifOrientation == ExifInterface.ORIENTATION_NORMAL ||
                exifOrientation == ExifInterface.ORIENTATION_UNDEFINED
            ) {
                return bitmap
            }
            val matrix = Matrix()
            when (exifOrientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.setRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.setRotate(-90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
                else -> return bitmap
            }
            val transformed = runCatching {
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }.getOrNull() ?: return bitmap
            if (transformed !== bitmap) {
                bitmap.recycle()
            }
            return transformed
        }
    }
}
