// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

const val DEFAULT_TILE_SIZE_PX = 512
const val DEFAULT_MAX_VISIBLE_TILES = 48
const val MAX_ADAPTIVE_VIEWER_SCALE = 48f
const val MAX_ADAPTIVE_PINCH_SCALE = 56f
const val LONG_IMAGE_ASPECT_RATIO_THRESHOLD = 2.2f

data class ViewerZoomPolicy(
    val doubleTapScale: Float,
    val maxSettledScale: Float,
    val maxPinchScale: Float,
    val nativePixelScale: Float,
    val fillViewportScale: Float,
)

data class TileKey(
    val sampleSize: Int,
    val col: Int,
    val row: Int,
)

data class TileRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

data class VisibleTileSpec(
    val key: TileKey,
    val srcLeft: Int,
    val srcTop: Int,
    val srcRight: Int,
    val srcBottom: Int,
)

/**
 * Computes adaptive double-tap and maximum zoom scales so long screenshots and ultra-high-resolution
 * images can be zoomed to full legibility (1:1 native pixels or viewport-width fit).
 */
fun computeViewerZoomPolicy(
    stageWidth: Float,
    stageHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
    rotationDeg: Float = 0f,
    baseDoubleTapScale: Float = 3.0f,
    baseMaxScale: Float = 4.0f,
): ViewerZoomPolicy {
    if (stageWidth <= 0f || stageHeight <= 0f || imageWidth <= 0f || imageHeight <= 0f) {
        return ViewerZoomPolicy(
            doubleTapScale = baseDoubleTapScale,
            maxSettledScale = baseMaxScale,
            maxPinchScale = baseMaxScale * 1.125f,
            nativePixelScale = 1f,
            fillViewportScale = 1f,
        )
    }
    val fitRatio = minOf(stageWidth / imageWidth, stageHeight / imageHeight)
    val fittedW = imageWidth * fitRatio
    val fittedH = imageHeight * fitRatio
    val quarterTurns = (((rotationDeg / 90f).roundToInt() % 2) + 2) % 2
    val visualW = if (quarterTurns == 1) fittedH else fittedW
    val visualH = if (quarterTurns == 1) fittedW else fittedH

    val nativeScale = (1f / fitRatio).coerceAtLeast(1f)
    val fillScale = maxOf(stageWidth / visualW, stageHeight / visualH).coerceAtLeast(1f)
    val maxSettledScale = maxOf(
        baseMaxScale,
        nativeScale * 2.5f,
        minOf(fillScale * 2.0f, nativeScale * 3.0f),
    ).coerceAtMost(MAX_ADAPTIVE_VIEWER_SCALE)
    val maxPinchScale = (maxSettledScale * 1.15f).coerceAtMost(MAX_ADAPTIVE_PINCH_SCALE)

    val aspectRatio = maxOf(imageWidth / imageHeight, imageHeight / imageWidth)
    val doubleTapScale = if (aspectRatio < LONG_IMAGE_ASPECT_RATIO_THRESHOLD) {
        baseDoubleTapScale.coerceAtMost(maxSettledScale)
    } else {
        val preferred = if (stageWidth <= stageHeight && fillScale <= nativeScale * 1.5f) {
            fillScale
        } else {
            minOf(fillScale, nativeScale)
        }
        preferred.coerceIn(baseDoubleTapScale, maxSettledScale)
    }

    return ViewerZoomPolicy(
        doubleTapScale = doubleTapScale,
        maxSettledScale = maxSettledScale,
        maxPinchScale = maxPinchScale,
        nativePixelScale = nativeScale,
        fillViewportScale = fillScale,
    )
}

/**
 * Returns true when the base decoded bitmap is smaller than the original image and the current
 * rendered size exceeds the base bitmap resolution by more than 5%.
 */
fun shouldUseTiledDetail(
    renderedWidth: Float,
    renderedHeight: Float,
    baseBitmapWidth: Int,
    baseBitmapHeight: Int,
    nativeWidth: Int,
    nativeHeight: Int,
): Boolean {
    if (renderedWidth <= 0f || renderedHeight <= 0f ||
        baseBitmapWidth <= 0 || baseBitmapHeight <= 0 ||
        nativeWidth <= 0 || nativeHeight <= 0
    ) {
        return false
    }
    if (nativeWidth <= baseBitmapWidth && nativeHeight <= baseBitmapHeight) {
        return false
    }
    return renderedWidth > baseBitmapWidth * 1.05f || renderedHeight > baseBitmapHeight * 1.05f
}

/**
 * Returns the largest power-of-2 sample factor in `{1, 2, 4, 8, 16, 32}` not exceeding
 * [imagePixelsPerScreenPixel], keeping tile decode resolution sharp without excess memory cost.
 */
fun computeTileSampleSize(imagePixelsPerScreenPixel: Float): Int {
    if (imagePixelsPerScreenPixel.isNaN() || imagePixelsPerScreenPixel < 2f) {
        return 1
    }
    var sample = 1
    while (sample < 32 && sample * 2 <= imagePixelsPerScreenPixel) {
        sample *= 2
    }
    return sample
}

/**
 * Computes the list of visible image-space tiles intersecting the viewport, sorted center-first
 * so the focal area sharpens first during pan and zoom.
 */
fun computeVisibleTiles(
    viewportWidth: Float,
    viewportHeight: Float,
    stageWidth: Float,
    stageHeight: Float,
    imageWidth: Int,
    imageHeight: Int,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    rotationDeg: Float = 0f,
    tileSizePx: Int = DEFAULT_TILE_SIZE_PX,
    maxTiles: Int = DEFAULT_MAX_VISIBLE_TILES,
): List<VisibleTileSpec> {
    if (viewportWidth <= 0f || viewportHeight <= 0f ||
        stageWidth <= 0f || stageHeight <= 0f ||
        imageWidth <= 0 || imageHeight <= 0 ||
        scale <= 0f || tileSizePx <= 0 || maxTiles <= 0
    ) {
        return emptyList()
    }

    val fitRatio = minOf(stageWidth / imageWidth.toFloat(), stageHeight / imageHeight.toFloat())
    val renderedW = imageWidth.toFloat() * fitRatio * scale
    val renderedH = imageHeight.toFloat() * fitRatio * scale
    if (renderedW <= 0f || renderedH <= 0f) {
        return emptyList()
    }

    val cx = viewportWidth / 2f + offsetX
    val cy = viewportHeight / 2f + offsetY
    val rad = (rotationDeg * PI / 180.0)
    val cosTheta = cos(rad).toFloat()
    val sinTheta = sin(rad).toFloat()

    var minIx = Float.POSITIVE_INFINITY
    var maxIx = Float.NEGATIVE_INFINITY
    var minIy = Float.POSITIVE_INFINITY
    var maxIy = Float.NEGATIVE_INFINITY

    val cornerXs = floatArrayOf(0f, viewportWidth, viewportWidth, 0f)
    val cornerYs = floatArrayOf(0f, 0f, viewportHeight, viewportHeight)
    for (i in 0 until 4) {
        val dx = cornerXs[i] - cx
        val dy = cornerYs[i] - cy
        val ux = dx * cosTheta + dy * sinTheta
        val uy = -dx * sinTheta + dy * cosTheta
        val ix = (ux / renderedW + 0.5f) * imageWidth.toFloat()
        val iy = (uy / renderedH + 0.5f) * imageHeight.toFloat()
        if (ix < minIx) minIx = ix
        if (ix > maxIx) maxIx = ix
        if (iy < minIy) minIy = iy
        if (iy > maxIy) maxIy = iy
    }

    val visLeft = minIx.coerceIn(0f, imageWidth.toFloat())
    val visTop = minIy.coerceIn(0f, imageHeight.toFloat())
    val visRight = maxIx.coerceIn(0f, imageWidth.toFloat())
    val visBottom = maxIy.coerceIn(0f, imageHeight.toFloat())
    if (visRight <= visLeft || visBottom <= visTop) {
        return emptyList()
    }

    var sampleSize = computeTileSampleSize(imageWidth.toFloat() / renderedW)
    var span = tileSizePx * sampleSize
    var startCol = 0
    var endCol = 0
    var startRow = 0
    var endRow = 0

    while (true) {
        span = tileSizePx * sampleSize
        val maxCol = ((imageWidth - 1) / span).coerceAtLeast(0)
        val maxRow = ((imageHeight - 1) / span).coerceAtLeast(0)
        startCol = floor(visLeft / span).toInt().coerceIn(0, maxCol)
        endCol = (ceil(visRight / span).toInt() - 1).coerceIn(startCol, maxCol)
        startRow = floor(visTop / span).toInt().coerceIn(0, maxRow)
        endRow = (ceil(visBottom / span).toInt() - 1).coerceIn(startRow, maxRow)
        val tileCount = (endCol - startCol + 1).toLong() * (endRow - startRow + 1).toLong()
        if (tileCount <= maxTiles || sampleSize >= 32) {
            break
        }
        sampleSize *= 2
    }

    val centerIx = (visLeft + visRight) * 0.5f
    val centerIy = (visTop + visBottom) * 0.5f
    val specs = ArrayList<VisibleTileSpec>((endCol - startCol + 1) * (endRow - startRow + 1))

    for (row in startRow..endRow) {
        val srcTop = row * span
        val srcBottom = minOf(imageHeight, (row + 1) * span)
        if (srcBottom <= srcTop) continue
        for (col in startCol..endCol) {
            val srcLeft = col * span
            val srcRight = minOf(imageWidth, (col + 1) * span)
            if (srcRight <= srcLeft) continue
            specs.add(
                VisibleTileSpec(
                    key = TileKey(sampleSize = sampleSize, col = col, row = row),
                    srcLeft = srcLeft,
                    srcTop = srcTop,
                    srcRight = srcRight,
                    srcBottom = srcBottom,
                ),
            )
        }
    }

    specs.sortBy { spec ->
        val tcx = (spec.srcLeft + spec.srcRight) * 0.5f - centerIx
        val tcy = (spec.srcTop + spec.srcBottom) * 0.5f - centerIy
        tcx * tcx + tcy * tcy
    }
    return specs
}

/**
 * Returns display dimensions `(width, height)` after applying EXIF orientation.
 */
fun orientedDimensionsForExif(
    rawWidth: Int,
    rawHeight: Int,
    exifOrientation: Int,
): Pair<Int, Int> = when (exifOrientation) {
    5, 6, 7, 8 -> rawHeight to rawWidth
    else -> rawWidth to rawHeight
}

/**
 * Maps a rectangle in EXIF-oriented display coordinates back into raw encoded pixel coordinates
 * suitable for `BitmapRegionDecoder.decodeRegion`.
 */
fun mapOrientedRectToRaw(
    oriented: TileRect,
    rawWidth: Int,
    rawHeight: Int,
    exifOrientation: Int,
): TileRect {
    if (rawWidth <= 0 || rawHeight <= 0) {
        return TileRect(0, 0, 0, 0)
    }
    val l = oriented.left
    val t = oriented.top
    val r = oriented.right
    val b = oriented.bottom
    val (rl, rt, rr, rb) = when (exifOrientation) {
        2 -> intArrayOf(rawWidth - r, t, rawWidth - l, b)
        3 -> intArrayOf(rawWidth - r, rawHeight - b, rawWidth - l, rawHeight - t)
        4 -> intArrayOf(l, rawHeight - b, r, rawHeight - t)
        5 -> intArrayOf(t, l, b, r)
        6 -> intArrayOf(t, rawHeight - r, b, rawHeight - l)
        7 -> intArrayOf(rawWidth - b, rawHeight - r, rawWidth - t, rawHeight - l)
        8 -> intArrayOf(rawWidth - b, l, rawWidth - t, r)
        else -> intArrayOf(l, t, r, b)
    }
    val clampedLeft = rl.coerceIn(0, rawWidth)
    val clampedTop = rt.coerceIn(0, rawHeight)
    val clampedRight = rr.coerceIn(clampedLeft, rawWidth)
    val clampedBottom = rb.coerceIn(clampedTop, rawHeight)
    return TileRect(clampedLeft, clampedTop, clampedRight, clampedBottom)
}
