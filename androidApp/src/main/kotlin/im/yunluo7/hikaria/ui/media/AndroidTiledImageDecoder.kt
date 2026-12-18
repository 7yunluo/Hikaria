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

internal class AndroidTiledImageSession private constructor(
    private val decoder: BitmapRegionDecoder,
    val rawWidth: Int,
    val rawHeight: Int,
    val nativeWidth: Int,
    val nativeHeight: Int,
    private val exifOrientation: Int,
) {
    private val decoderLock = Any()
    private val cacheLock = Any()
    private val reusableRegionRect = Rect()

    @Volatile
    private var closed = false

    private val tileCache = object : LinkedHashMap<TileKey, ImageBitmap>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TileKey, ImageBitmap>?): Boolean {
            return size > MAX_CACHED_TILES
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
            if (!closed) {
                tileCache[key] = bitmap
            }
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
        synchronized(cacheLock) {
            tileCache.clear()
        }
    }

    companion object {
        private const val MAX_CACHED_TILES = 36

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
