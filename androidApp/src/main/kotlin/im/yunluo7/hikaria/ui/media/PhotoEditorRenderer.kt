// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Looper
import android.text.TextPaint
import androidx.core.content.FileProvider
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class EditedImageExportResult(
    val file: File,
    val uri: Uri,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String,
)

fun Affine2D.toAndroidMatrix(): Matrix {
    return Matrix().apply {
        setValues(
            floatArrayOf(
                a, c, tx,
                b, d, ty,
                0f, 0f, 1f,
            ),
        )
    }
}

fun Affine2D.fillAndroidMatrix(out: Matrix, tmp9: FloatArray) {
    tmp9[0] = a
    tmp9[1] = c
    tmp9[2] = tx
    tmp9[3] = b
    tmp9[4] = d
    tmp9[5] = ty
    tmp9[6] = 0f
    tmp9[7] = 0f
    tmp9[8] = 1f
    out.setValues(tmp9)
}

private class PhotoEditorRenderScratch {
    val androidMatrix = Matrix()
    val shaderMatrix = Matrix()
    val matrixTmp9 = FloatArray(9)

    val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    var lastColorMatrixState: PhotoAdjustmentState? = null
    var cachedColorFilter: ColorMatrixColorFilter? = null

    val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    var lastVignetteW = Float.NaN
    var lastVignetteH = Float.NaN
    var lastVignetteAmount = Float.NaN
    var cachedVignetteShader: RadialGradient? = null

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val blurStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val mosaicStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = false
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    var blurShaderBitmapRef: WeakReference<Bitmap>? = null
    var cachedBlurShader: BitmapShader? = null
    var mosaicShaderBitmapRef: WeakReference<Bitmap>? = null
    var cachedMosaicShader: BitmapShader? = null

    val strokePath = Path()
    val headPath = Path()
    val shapePath = Path()
    var mappedXs = FloatArray(64)
    var mappedYs = FloatArray(64)

    val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    val selectionHandlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    val boundsRect = RectF()
    val selRect = RectF()
    val bodyRect = RectF()
    val boxRect = RectF()

    val textFillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val textStrokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    val fontMetrics = Paint.FontMetrics()
    var lineWidths = FloatArray(8)

    fun ensurePointCapacity(count: Int) {
        if (mappedXs.size < count) {
            val nextSize = max(count, mappedXs.size * 2)
            mappedXs = FloatArray(nextSize)
            mappedYs = FloatArray(nextSize)
        }
    }

    fun ensureLineWidthsCapacity(count: Int) {
        if (lineWidths.size < count) {
            lineWidths = FloatArray(max(count, lineWidths.size * 2))
        }
    }

    fun getColorFilter(adjustments: PhotoAdjustmentState): ColorMatrixColorFilter {
        val existing = cachedColorFilter
        if (existing != null && lastColorMatrixState == adjustments) {
            return existing
        }
        val cm = ColorMatrix(PhotoEditorMath.buildColorMatrixValues(adjustments))
        val created = ColorMatrixColorFilter(cm)
        lastColorMatrixState = adjustments
        cachedColorFilter = created
        return created
    }

    fun getVignetteShader(dstWidth: Float, dstHeight: Float, vignette: Float): RadialGradient {
        val existing = cachedVignetteShader
        if (existing != null &&
            lastVignetteW == dstWidth &&
            lastVignetteH == dstHeight &&
            lastVignetteAmount == vignette
        ) {
            return existing
        }
        val cx = dstWidth * 0.5f
        val cy = dstHeight * 0.5f
        val radius = max(dstWidth, dstHeight) * 0.72f
        val created = RadialGradient(
            cx,
            cy,
            radius.coerceAtLeast(1f),
            intArrayOf(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
                Color.argb((vignette * 195f).roundToInt().coerceIn(0, 220), 0, 0, 0),
            ),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP,
        )
        lastVignetteW = dstWidth
        lastVignetteH = dstHeight
        lastVignetteAmount = vignette
        cachedVignetteShader = created
        return created
    }

    fun getBlurShader(bitmap: Bitmap): BitmapShader {
        val existing = cachedBlurShader
        if (existing != null && blurShaderBitmapRef?.get() === bitmap) {
            return existing
        }
        val created = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        blurShaderBitmapRef = WeakReference(bitmap)
        cachedBlurShader = created
        return created
    }

    fun getMosaicShader(bitmap: Bitmap): BitmapShader {
        val existing = cachedMosaicShader
        if (existing != null && mosaicShaderBitmapRef?.get() === bitmap) {
            return existing
        }
        val created = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        mosaicShaderBitmapRef = WeakReference(bitmap)
        cachedMosaicShader = created
        return created
    }

    fun releaseBitmapCaches() {
        blurStrokePaint.shader = null
        mosaicStrokePaint.shader = null
        vignettePaint.shader = null
        imagePaint.colorFilter = null
        blurShaderBitmapRef = null
        cachedBlurShader = null
        mosaicShaderBitmapRef = null
        cachedMosaicShader = null
        cachedVignetteShader = null
        lastVignetteW = Float.NaN
        lastVignetteH = Float.NaN
        lastVignetteAmount = Float.NaN
        cachedColorFilter = null
        lastColorMatrixState = null
    }
}

object PhotoEditorRenderer {

    private val renderScratchLocal = ThreadLocal<PhotoEditorRenderScratch?>()
    private val boldSansTypeface: Typeface by lazy { Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
    private val italicSansTypeface: Typeface by lazy { Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC) }

    fun clearPreviewScratch(removeThreadLocal: Boolean = false) {
        renderScratchLocal.get()?.releaseBitmapCaches()
        if (removeThreadLocal) {
            renderScratchLocal.remove()
        }
    }

    internal fun hasRenderScratchOnCurrentThreadForTest(): Boolean =
        renderScratchLocal.get() != null

    internal fun isMainLooperThread(): Boolean = runCatching {
        val main = Looper.getMainLooper()
        main != null && Looper.myLooper() === main
    }.getOrDefault(false)

    fun decodeEditorBitmap(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = 1440,
    ): Result<Bitmap> = runCatching {
        val decodeWithSource: (ImageDecoder.Source) -> Bitmap = { source ->
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val longest = maxOf(w, h)
                if (maxEdgePx > 0 && longest > maxEdgePx && w > 0 && h > 0) {
                    val scale = maxEdgePx.toFloat() / longest.toFloat()
                    val targetW = (w * scale).roundToInt().coerceAtLeast(1)
                    val targetH = (h * scale).roundToInt().coerceAtLeast(1)
                    decoder.setTargetSize(targetW, targetH)
                }
            }
        }

        // Prefer zero-copy ContentResolver source so large photos are not buffered twice in JVM heap.
        val decoded = runCatching {
            decodeWithSource(ImageDecoder.createSource(context.contentResolver, uri))
        }.getOrElse {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("无法读取选中的图片")
            if (rawBytes.isEmpty()) error("图片文件为空")
            decodeWithSource(ImageDecoder.createSource(ByteBuffer.wrap(rawBytes)))
        }

        if (decoded.config == Bitmap.Config.ARGB_8888) {
            decoded
        } else {
            decoded.copy(Bitmap.Config.ARGB_8888, false).also {
                if (it !== decoded) decoded.recycle()
            }
        }
    }

    fun createBlurredBitmap(source: Bitmap): Bitmap {
        val longest = maxOf(source.width, source.height).coerceAtLeast(1)
        val targetLongest = (longest / 10).coerceIn(48, 160)
        val scale = targetLongest.toFloat() / longest.toFloat()
        val w = (source.width * scale).roundToInt().coerceAtLeast(16)
        val h = (source.height * scale).roundToInt().coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== source) {
            small.recycle()
        }

        val temp = IntArray(w * h)
        repeat(2) {
            boxBlurPass(pixels, temp, w, h, radius = 4)
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun createMosaicBitmap(source: Bitmap): Bitmap {
        val shortest = minOf(source.width, source.height).coerceAtLeast(1)
        val targetShort = 48
        val scale = (targetShort.toFloat() / shortest.toFloat()).coerceAtMost(1f)
        val w = (source.width * scale).roundToInt().coerceAtLeast(8)
        val h = (source.height * scale).roundToInt().coerceAtLeast(8)
        val scaled = Bitmap.createScaledBitmap(source, w, h, false)
        return if (scaled === source) {
            source.copy(source.config ?: Bitmap.Config.ARGB_8888, false)
        } else {
            scaled
        }
    }

    private fun boxBlurPass(pixels: IntArray, temp: IntArray, w: Int, h: Int, radius: Int) {
        if (w <= 0 || h <= 0) return
        val window = radius * 2 + 1
        val maxX = w - 1
        val maxY = h - 1
        // Horizontal O(W*H) sliding-window pass: pixels -> temp
        for (y in 0 until h) {
            val rowOffset = y * w
            val firstPixel = pixels[rowOffset]
            var aSum = ((firstPixel ushr 24) and 0xFF) * (radius + 1)
            var rSum = ((firstPixel ushr 16) and 0xFF) * (radius + 1)
            var gSum = ((firstPixel ushr 8) and 0xFF) * (radius + 1)
            var bSum = (firstPixel and 0xFF) * (radius + 1)
            for (dx in 1..radius) {
                val c = pixels[rowOffset + min(dx, maxX)]
                aSum += (c ushr 24) and 0xFF
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (x in 0 until w) {
                temp[rowOffset + x] =
                    ((aSum / window) shl 24) or
                        ((rSum / window) shl 16) or
                        ((gSum / window) shl 8) or
                        (bSum / window)
                val leaveC = pixels[rowOffset + max(0, x - radius)]
                val enterC = pixels[rowOffset + min(maxX, x + radius + 1)]
                aSum += ((enterC ushr 24) and 0xFF) - ((leaveC ushr 24) and 0xFF)
                rSum += ((enterC ushr 16) and 0xFF) - ((leaveC ushr 16) and 0xFF)
                gSum += ((enterC ushr 8) and 0xFF) - ((leaveC ushr 8) and 0xFF)
                bSum += (enterC and 0xFF) - (leaveC and 0xFF)
            }
        }
        // Vertical O(W*H) sliding-window pass: temp -> pixels
        for (x in 0 until w) {
            val firstPixel = temp[x]
            var aSum = ((firstPixel ushr 24) and 0xFF) * (radius + 1)
            var rSum = ((firstPixel ushr 16) and 0xFF) * (radius + 1)
            var gSum = ((firstPixel ushr 8) and 0xFF) * (radius + 1)
            var bSum = (firstPixel and 0xFF) * (radius + 1)
            for (dy in 1..radius) {
                val c = temp[min(dy, maxY) * w + x]
                aSum += (c ushr 24) and 0xFF
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (y in 0 until h) {
                pixels[y * w + x] =
                    ((aSum / window) shl 24) or
                        ((rSum / window) shl 16) or
                        ((gSum / window) shl 8) or
                        (bSum / window)
                val leaveC = temp[max(0, y - radius) * w + x]
                val enterC = temp[min(maxY, y + radius + 1) * w + x]
                aSum += ((enterC ushr 24) and 0xFF) - ((leaveC ushr 24) and 0xFF)
                rSum += ((enterC ushr 16) and 0xFF) - ((leaveC ushr 16) and 0xFF)
                gSum += ((enterC ushr 8) and 0xFF) - ((leaveC ushr 8) and 0xFF)
                bSum += (enterC and 0xFF) - (leaveC and 0xFF)
            }
        }
    }

    fun applyPixelAdjustments(
        source: Bitmap,
        adjustments: PhotoAdjustmentState,
    ): Bitmap {
        if (!adjustments.needsPixelPass) {
            return source
        }
        val w = source.width
        val h = source.height
        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        val applyLut = abs(adjustments.highlights) > 0.005f || abs(adjustments.shadows) > 0.005f
        if (applyLut) {
            val lut = PhotoEditorMath.buildToneLut(adjustments.highlights, adjustments.shadows)
            for (i in srcPixels.indices) {
                val c = srcPixels[i]
                val a = (c ushr 24) and 0xFF
                val r = lut[(c ushr 16) and 0xFF]
                val g = lut[(c ushr 8) and 0xFF]
                val b = lut[c and 0xFF]
                srcPixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        val sharpen = adjustments.sharpen.coerceIn(0f, 1f)
        if (sharpen > 0.005f && w >= 3 && h >= 3) {
            applySharpenInPlace(srcPixels, w, h, sharpen)
        }

        return Bitmap.createBitmap(srcPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    internal fun applySharpenInPlace(pixels: IntArray, w: Int, h: Int, sharpen: Float) {
        if (sharpen <= 0.005f || w < 3 || h < 3) return
        val k = sharpen * 0.65f
        var prevRow = IntArray(w)
        var currRow = IntArray(w)
        System.arraycopy(pixels, 0, prevRow, 0, w)
        System.arraycopy(pixels, w, currRow, 0, w)
        for (y in 1 until h - 1) {
            val row = y * w
            val nextRowOffset = (y + 1) * w
            for (x in 1 until w - 1) {
                val c = currRow[x]
                val top = prevRow[x]
                val bottom = pixels[nextRowOffset + x]
                val left = currRow[x - 1]
                val right = currRow[x + 1]

                val a = (c ushr 24) and 0xFF
                val rC = (c ushr 16) and 0xFF
                val gC = (c ushr 8) and 0xFF
                val bC = c and 0xFF

                val rN = ((top ushr 16) and 0xFF) + ((bottom ushr 16) and 0xFF) +
                    ((left ushr 16) and 0xFF) + ((right ushr 16) and 0xFF)
                val gN = ((top ushr 8) and 0xFF) + ((bottom ushr 8) and 0xFF) +
                    ((left ushr 8) and 0xFF) + ((right ushr 8) and 0xFF)
                val bN = (top and 0xFF) + (bottom and 0xFF) +
                    (left and 0xFF) + (right and 0xFF)

                val rOut = (rC + k * (4f * rC - rN)).roundToInt().coerceIn(0, 255)
                val gOut = (gC + k * (4f * gC - gN)).roundToInt().coerceIn(0, 255)
                val bOut = (bC + k * (4f * bC - bN)).roundToInt().coerceIn(0, 255)
                pixels[row + x] = (a shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
            }
            if (y + 1 < h - 1) {
                val tmp = prevRow
                prevRow = currRow
                currRow = tmp
                System.arraycopy(pixels, nextRowOffset, currRow, 0, w)
            }
        }
    }

    fun drawPhotoEditorScene(
        canvas: Canvas,
        baseBitmap: Bitmap,
        blurredBitmap: Bitmap?,
        mosaicBitmap: Bitmap?,
        editState: PhotoEditState,
        dstWidth: Float,
        dstHeight: Float,
        applyCrop: Boolean,
        applyColorMatrix: Boolean,
        activeStroke: PhotoStroke? = null,
        selectedShapeId: Long? = null,
        selectedTextId: Long? = null,
        drawSelectionOverlay: Boolean = false,
    ) {
        if (dstWidth <= 0f || dstHeight <= 0f || baseBitmap.isRecycled) return
        val useThreadLocalScratch = isMainLooperThread()
        val scratch = if (useThreadLocalScratch) {
            renderScratchLocal.get() ?: PhotoEditorRenderScratch().also { renderScratchLocal.set(it) }
        } else {
            PhotoEditorRenderScratch()
        }
        try {
            drawPhotoEditorSceneWithScratch(
                canvas = canvas,
                scratch = scratch,
                baseBitmap = baseBitmap,
                blurredBitmap = blurredBitmap,
                mosaicBitmap = mosaicBitmap,
                editState = editState,
                dstWidth = dstWidth,
                dstHeight = dstHeight,
                applyCrop = applyCrop,
                applyColorMatrix = applyColorMatrix,
                activeStroke = activeStroke,
                selectedShapeId = selectedShapeId,
                selectedTextId = selectedTextId,
                drawSelectionOverlay = drawSelectionOverlay,
            )
        } finally {
            if (!useThreadLocalScratch) {
                scratch.releaseBitmapCaches()
            }
        }
    }

    private fun drawPhotoEditorSceneWithScratch(
        canvas: Canvas,
        scratch: PhotoEditorRenderScratch,
        baseBitmap: Bitmap,
        blurredBitmap: Bitmap?,
        mosaicBitmap: Bitmap?,
        editState: PhotoEditState,
        dstWidth: Float,
        dstHeight: Float,
        applyCrop: Boolean,
        applyColorMatrix: Boolean,
        activeStroke: PhotoStroke?,
        selectedShapeId: Long?,
        selectedTextId: Long?,
        drawSelectionOverlay: Boolean,
    ) {
        val srcW = baseBitmap.width.toFloat().coerceAtLeast(1f)
        val srcH = baseBitmap.height.toFloat().coerceAtLeast(1f)
        val transform = PhotoEditorMath.buildSourceToOutputTransform(
            srcW = srcW,
            srcH = srcH,
            crop = editState.crop,
            dstW = dstWidth,
            dstH = dstHeight,
            applyCrop = applyCrop,
        )
        transform.fillAndroidMatrix(scratch.androidMatrix, scratch.matrixTmp9)
        val androidMatrix = scratch.androidMatrix

        // 1. Base photo with ColorMatrix adjustments
        val imagePaint = scratch.imagePaint
        imagePaint.colorFilter = if (applyColorMatrix && editState.adjustments.hasEdits) {
            scratch.getColorFilter(editState.adjustments)
        } else {
            null
        }
        canvas.drawBitmap(baseBitmap, androidMatrix, imagePaint)

        // 2. Vignette overlay
        val vignette = editState.adjustments.vignette.coerceIn(0f, 1f)
        if (applyColorMatrix && vignette > 0.005f) {
            scratch.vignettePaint.shader = scratch.getVignetteShader(dstWidth, dstHeight, vignette)
            canvas.drawRect(0f, 0f, dstWidth, dstHeight, scratch.vignettePaint)
        }

        val scaleFactor = transform.averageScale().coerceAtLeast(0.01f)
        val srcMinEdge = min(srcW, srcH)

        // 3. Isolated paint strokes layer (supports ERASER without punching black holes)
        val strokes = editState.strokes
        if (strokes.isNotEmpty() || activeStroke != null) {
            val layerId = canvas.saveLayer(0f, 0f, dstWidth, dstHeight, null)
            var blurShaderMatrixReady = false
            var mosaicShaderMatrixReady = false
            try {
                for (i in strokes.indices) {
                    val stroke = strokes[i]
                    if (stroke.brushType == PhotoBrushType.BLUR && !blurShaderMatrixReady &&
                        blurredBitmap != null && !blurredBitmap.isRecycled
                    ) {
                        prepareOverlayBitmapShader(
                            shader = scratch.getBlurShader(blurredBitmap),
                            bitmap = blurredBitmap,
                            srcW = srcW,
                            srcH = srcH,
                            androidMatrix = androidMatrix,
                            shaderMatrix = scratch.shaderMatrix,
                        )
                        blurShaderMatrixReady = true
                    } else if (stroke.brushType == PhotoBrushType.MOSAIC && !mosaicShaderMatrixReady &&
                        mosaicBitmap != null && !mosaicBitmap.isRecycled
                    ) {
                        prepareOverlayBitmapShader(
                            shader = scratch.getMosaicShader(mosaicBitmap),
                            bitmap = mosaicBitmap,
                            srcW = srcW,
                            srcH = srcH,
                            androidMatrix = androidMatrix,
                            shaderMatrix = scratch.shaderMatrix,
                        )
                        mosaicShaderMatrixReady = true
                    }
                    drawStroke(
                        canvas = canvas,
                        scratch = scratch,
                        stroke = stroke,
                        srcW = srcW,
                        srcH = srcH,
                        srcMinEdge = srcMinEdge,
                        scaleFactor = scaleFactor,
                        transform = transform,
                        blurredBitmap = blurredBitmap,
                        mosaicBitmap = mosaicBitmap,
                    )
                }
                if (activeStroke != null) {
                    if (activeStroke.brushType == PhotoBrushType.BLUR && !blurShaderMatrixReady &&
                        blurredBitmap != null && !blurredBitmap.isRecycled
                    ) {
                        prepareOverlayBitmapShader(
                            shader = scratch.getBlurShader(blurredBitmap),
                            bitmap = blurredBitmap,
                            srcW = srcW,
                            srcH = srcH,
                            androidMatrix = androidMatrix,
                            shaderMatrix = scratch.shaderMatrix,
                        )
                    } else if (activeStroke.brushType == PhotoBrushType.MOSAIC && !mosaicShaderMatrixReady &&
                        mosaicBitmap != null && !mosaicBitmap.isRecycled
                    ) {
                        prepareOverlayBitmapShader(
                            shader = scratch.getMosaicShader(mosaicBitmap),
                            bitmap = mosaicBitmap,
                            srcW = srcW,
                            srcH = srcH,
                            androidMatrix = androidMatrix,
                            shaderMatrix = scratch.shaderMatrix,
                        )
                    }
                    drawStroke(
                        canvas = canvas,
                        scratch = scratch,
                        stroke = activeStroke,
                        srcW = srcW,
                        srcH = srcH,
                        srcMinEdge = srcMinEdge,
                        scaleFactor = scaleFactor,
                        transform = transform,
                        blurredBitmap = blurredBitmap,
                        mosaicBitmap = mosaicBitmap,
                    )
                }
            } finally {
                scratch.blurStrokePaint.shader = null
                scratch.mosaicStrokePaint.shader = null
                canvas.restoreToCount(layerId)
            }
        }

        // 4. Shape entities
        val shapes = editState.shapes
        for (i in shapes.indices) {
            val shape = shapes[i]
            drawShapeEntity(
                canvas = canvas,
                scratch = scratch,
                shape = shape,
                srcW = srcW,
                srcH = srcH,
                srcMinEdge = srcMinEdge,
                scaleFactor = scaleFactor,
                transform = transform,
                isSelected = drawSelectionOverlay && shape.id == selectedShapeId,
            )
        }

        // 5. Text entities (always upright in output coordinate space)
        val texts = editState.texts
        for (i in texts.indices) {
            val entity = texts[i]
            drawTextEntity(
                canvas = canvas,
                scratch = scratch,
                entity = entity,
                srcW = srcW,
                srcH = srcH,
                srcMinEdge = srcMinEdge,
                scaleFactor = scaleFactor,
                transform = transform,
                isSelected = drawSelectionOverlay && entity.id == selectedTextId,
            )
        }
    }

    private fun prepareOverlayBitmapShader(
        shader: BitmapShader,
        bitmap: Bitmap,
        srcW: Float,
        srcH: Float,
        androidMatrix: Matrix,
        shaderMatrix: Matrix,
    ) {
        shaderMatrix.setScale(
            srcW / bitmap.width.toFloat().coerceAtLeast(1f),
            srcH / bitmap.height.toFloat().coerceAtLeast(1f),
        )
        shaderMatrix.postConcat(androidMatrix)
        shader.setLocalMatrix(shaderMatrix)
    }

    private fun drawStroke(
        canvas: Canvas,
        scratch: PhotoEditorRenderScratch,
        stroke: PhotoStroke,
        srcW: Float,
        srcH: Float,
        srcMinEdge: Float,
        scaleFactor: Float,
        transform: Affine2D,
        blurredBitmap: Bitmap?,
        mosaicBitmap: Bitmap?,
    ) {
        val pts = stroke.points
        val count = pts.size
        if (count == 0) return
        scratch.ensurePointCapacity(count)
        val xs = scratch.mappedXs
        val ys = scratch.mappedYs
        for (i in 0 until count) {
            val p = pts[i]
            val sx = p.x * srcW
            val sy = p.y * srcH
            xs[i] = transform.mapX(sx, sy)
            ys[i] = transform.mapY(sx, sy)
        }
        val baseWidth = (srcMinEdge * stroke.widthFraction * scaleFactor).coerceAtLeast(2f)

        val path = scratch.strokePath
        path.rewind()
        path.moveTo(xs[0], ys[0])
        if (count == 1) {
            path.lineTo(xs[0] + 0.1f, ys[0] + 0.1f)
        } else if (count == 2) {
            path.lineTo(xs[1], ys[1])
        } else {
            val lastIdx = count - 1
            for (i in 1 until lastIdx) {
                val midX = (xs[i] + xs[i + 1]) * 0.5f
                val midY = (ys[i] + ys[i + 1]) * 0.5f
                path.quadTo(xs[i], ys[i], midX, midY)
            }
            path.lineTo(xs[lastIdx], ys[lastIdx])
        }

        when (stroke.brushType) {
            PhotoBrushType.PEN -> {
                val p = scratch.strokePaint
                p.color = stroke.colorArgb
                p.strokeWidth = baseWidth
                p.strokeCap = Paint.Cap.ROUND
                p.strokeJoin = Paint.Join.ROUND
                canvas.drawPath(path, p)
            }

            PhotoBrushType.MARKER -> {
                val p = scratch.strokePaint
                p.color = stroke.colorArgb
                p.alpha = 115
                p.strokeWidth = baseWidth * 1.4f
                p.strokeCap = Paint.Cap.SQUARE
                p.strokeJoin = Paint.Join.ROUND
                canvas.drawPath(path, p)
            }

            PhotoBrushType.NEON -> {
                val p = scratch.strokePaint
                p.strokeCap = Paint.Cap.ROUND
                p.strokeJoin = Paint.Join.ROUND

                p.color = stroke.colorArgb
                p.alpha = 58
                p.strokeWidth = baseWidth * 2.7f
                canvas.drawPath(path, p)

                p.alpha = 128
                p.strokeWidth = baseWidth * 1.75f
                canvas.drawPath(path, p)

                p.alpha = 255
                p.strokeWidth = baseWidth * 1.1f
                canvas.drawPath(path, p)

                p.color = Color.WHITE
                p.alpha = 240
                p.strokeWidth = (baseWidth * 0.48f).coerceAtLeast(1.5f)
                canvas.drawPath(path, p)
            }

            PhotoBrushType.ARROW -> {
                val p = scratch.strokePaint
                p.color = stroke.colorArgb
                p.strokeWidth = baseWidth
                p.strokeCap = Paint.Cap.ROUND
                p.strokeJoin = Paint.Join.ROUND
                canvas.drawPath(path, p)
                if (count >= 2) {
                    val lastIdx = count - 1
                    val tipX = xs[lastIdx]
                    val tipY = ys[lastIdx]
                    // Pick an earlier point with noticeable distance for stable arrowhead direction
                    var tailX = xs[lastIdx - 1]
                    var tailY = ys[lastIdx - 1]
                    val minDist = baseWidth * 1.8f
                    val minDistSq = minDist * minDist
                    for (i in lastIdx - 1 downTo 0) {
                        val dx = tipX - xs[i]
                        val dy = tipY - ys[i]
                        if (dx * dx + dy * dy >= minDistSq || i == 0) {
                            tailX = xs[i]
                            tailY = ys[i]
                            break
                        }
                    }
                    val headLen = (baseWidth * 3.4f).coerceAtLeast(16f)
                    val (leftWing, rightWing) = PhotoEditorMath.computeArrowHeadPoints(
                        tailX = tailX,
                        tailY = tailY,
                        tipX = tipX,
                        tipY = tipY,
                        headLength = headLen,
                    )
                    val headPath = scratch.headPath
                    headPath.rewind()
                    headPath.moveTo(leftWing.x, leftWing.y)
                    headPath.lineTo(tipX, tipY)
                    headPath.lineTo(rightWing.x, rightWing.y)
                    canvas.drawPath(headPath, p)
                }
            }

            PhotoBrushType.BLUR -> {
                if (blurredBitmap != null && !blurredBitmap.isRecycled) {
                    val p = scratch.blurStrokePaint
                    p.shader = scratch.getBlurShader(blurredBitmap)
                    p.strokeWidth = baseWidth * 1.85f
                    canvas.drawPath(path, p)
                }
            }

            PhotoBrushType.MOSAIC -> {
                if (mosaicBitmap != null && !mosaicBitmap.isRecycled) {
                    val p = scratch.mosaicStrokePaint
                    p.shader = scratch.getMosaicShader(mosaicBitmap)
                    p.strokeWidth = baseWidth * 1.85f
                    canvas.drawPath(path, p)
                }
            }

            PhotoBrushType.ERASER -> {
                val p = scratch.eraserPaint
                p.strokeWidth = baseWidth * 1.7f
                canvas.drawPath(path, p)
            }
        }
    }

    private fun drawShapeEntity(
        canvas: Canvas,
        scratch: PhotoEditorRenderScratch,
        shape: PhotoShapeEntity,
        srcW: Float,
        srcH: Float,
        srcMinEdge: Float,
        scaleFactor: Float,
        transform: Affine2D,
        isSelected: Boolean,
    ) {
        val sx = shape.centerX * srcW
        val sy = shape.centerY * srcH
        val cx = transform.mapX(sx, sy)
        val cy = transform.mapY(sx, sy)
        val w = (shape.widthFraction * srcMinEdge * scaleFactor).coerceAtLeast(12f)
        val h = (shape.heightFraction * srcMinEdge * scaleFactor).coerceAtLeast(12f)
        val strokeW = (shape.strokeWidthFraction * srcMinEdge * scaleFactor).coerceAtLeast(2f)

        val paint = scratch.shapePaint
        paint.color = shape.colorArgb
        paint.style = if (shape.filled && shape.type != PhotoShapeType.ARROW) Paint.Style.FILL else Paint.Style.STROKE
        paint.strokeWidth = strokeW

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(shape.rotationDegrees)

        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val bounds = scratch.boundsRect
        bounds.set(-halfW, -halfH, halfW, halfH)

        when (shape.type) {
            PhotoShapeType.RECTANGLE -> {
                val corner = min(w, h) * 0.08f
                canvas.drawRoundRect(bounds, corner, corner, paint)
            }

            PhotoShapeType.CIRCLE -> {
                canvas.drawOval(bounds, paint)
            }

            PhotoShapeType.ARROW -> {
                val tailX = -halfW
                val tipX = halfW
                canvas.drawLine(tailX, 0f, tipX, 0f, paint)
                val headLen = (min(w, h) * 0.34f).coerceAtLeast(strokeW * 2.5f)
                val (p1, p2) = PhotoEditorMath.computeArrowHeadPoints(tailX, 0f, tipX, 0f, headLen)
                val arrowPath = scratch.shapePath
                arrowPath.rewind()
                arrowPath.moveTo(p1.x, p1.y)
                arrowPath.lineTo(tipX, 0f)
                arrowPath.lineTo(p2.x, p2.y)
                canvas.drawPath(arrowPath, paint)
            }

            PhotoShapeType.STAR -> {
                fillStarPath(scratch.shapePath, halfW, halfH)
                canvas.drawPath(scratch.shapePath, paint)
            }

            PhotoShapeType.BUBBLE -> {
                fillSpeechBubblePath(scratch.shapePath, bounds, scratch.bodyRect)
                canvas.drawPath(scratch.shapePath, paint)
            }
        }

        if (isSelected) {
            val pad = strokeW + 8f
            val selBounds = scratch.selRect
            selBounds.set(-halfW - pad, -halfH - pad, halfW + pad, halfH + pad)
            canvas.drawRoundRect(selBounds, 10f, 10f, scratch.selectionPaint)
            val handlePaint = scratch.selectionHandlePaint
            canvas.drawCircle(selBounds.left, selBounds.top, 6f, handlePaint)
            canvas.drawCircle(selBounds.right, selBounds.top, 6f, handlePaint)
            canvas.drawCircle(selBounds.left, selBounds.bottom, 6f, handlePaint)
            canvas.drawCircle(selBounds.right, selBounds.bottom, 6f, handlePaint)
        }

        canvas.restore()
    }

    private fun fillStarPath(path: Path, halfW: Float, halfH: Float) {
        path.rewind()
        val points = 5
        val startAngle = -PI / 2.0
        for (i in 0 until points * 2) {
            val rScale = if (i % 2 == 0) 1f else 0.42f
            val angle = startAngle + i * (PI / points)
            val x = (cos(angle) * halfW * rScale).toFloat()
            val y = (sin(angle) * halfH * rScale).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun fillSpeechBubblePath(path: Path, bounds: RectF, bodyRect: RectF) {
        val bodyBottom = bounds.bottom - bounds.height() * 0.2f
        bodyRect.set(bounds.left, bounds.top, bounds.right, bodyBottom)
        val radius = min(bodyRect.width(), bodyRect.height()) * 0.25f
        val tailStartX = bounds.left + bounds.width() * 0.22f
        val tailTipX = bounds.left + bounds.width() * 0.14f
        val tailEndX = bounds.left + bounds.width() * 0.38f

        path.rewind()
        path.moveTo(bodyRect.left + radius, bodyRect.top)
        path.lineTo(bodyRect.right - radius, bodyRect.top)
        path.quadTo(bodyRect.right, bodyRect.top, bodyRect.right, bodyRect.top + radius)
        path.lineTo(bodyRect.right, bodyRect.bottom - radius)
        path.quadTo(bodyRect.right, bodyRect.bottom, bodyRect.right - radius, bodyRect.bottom)
        path.lineTo(tailEndX, bodyRect.bottom)
        path.lineTo(tailTipX, bounds.bottom)
        path.lineTo(tailStartX, bodyRect.bottom)
        path.lineTo(bodyRect.left + radius, bodyRect.bottom)
        path.quadTo(bodyRect.left, bodyRect.bottom, bodyRect.left, bodyRect.bottom - radius)
        path.lineTo(bodyRect.left, bodyRect.top + radius)
        path.quadTo(bodyRect.left, bodyRect.top, bodyRect.left + radius, bodyRect.top)
        path.close()
    }

    fun typefaceFor(font: PhotoTextFont): Typeface {
        return when (font) {
            PhotoTextFont.SANS -> Typeface.SANS_SERIF
            PhotoTextFont.BOLD -> boldSansTypeface
            PhotoTextFont.SERIF -> Typeface.SERIF
            PhotoTextFont.MONO -> Typeface.MONOSPACE
            PhotoTextFont.ITALIC -> italicSansTypeface
        }
    }

    private fun drawTextEntity(
        canvas: Canvas,
        scratch: PhotoEditorRenderScratch,
        entity: PhotoTextEntity,
        srcW: Float,
        srcH: Float,
        srcMinEdge: Float,
        scaleFactor: Float,
        transform: Affine2D,
        isSelected: Boolean,
    ) {
        val lines = entity.text.split("\n").let { if (it.isEmpty()) listOf("") else it }
        val sx = entity.centerX * srcW
        val sy = entity.centerY * srcH
        val cx = transform.mapX(sx, sy)
        val cy = transform.mapY(sx, sy)
        val textSizePx = (srcMinEdge * 0.064f * scaleFactor * entity.scale).coerceIn(10f, 600f)
        val typeface = typefaceFor(entity.font)

        val fillPaint = scratch.textFillPaint
        fillPaint.textSize = textSizePx
        fillPaint.typeface = typeface
        fillPaint.color = when (entity.style) {
            PhotoTextStyle.FILLED -> PhotoEditorMath.contrastForegroundFor(entity.colorArgb)
            PhotoTextStyle.SEMI_TRANSPARENT -> Color.WHITE
            PhotoTextStyle.REGULAR, PhotoTextStyle.OUTLINE -> entity.colorArgb
        }
        if (entity.style == PhotoTextStyle.REGULAR) {
            fillPaint.setShadowLayer(textSizePx * 0.08f, 0f, textSizePx * 0.04f, Color.argb(145, 0, 0, 0))
        } else {
            fillPaint.clearShadowLayer()
        }

        if (entity.style == PhotoTextStyle.OUTLINE) {
            val strokePaint = scratch.textStrokePaint
            strokePaint.textSize = textSizePx
            strokePaint.typeface = typeface
            strokePaint.strokeWidth = (textSizePx * 0.14f).coerceAtLeast(2.5f)
            strokePaint.color = if (PhotoEditorMath.contrastForegroundFor(entity.colorArgb) == Color.WHITE) {
                Color.argb(235, 16, 18, 22)
            } else {
                Color.argb(235, 255, 255, 255)
            }
        }

        val fm = scratch.fontMetrics
        fillPaint.getFontMetrics(fm)
        val lineHeight = (fm.descent - fm.ascent) * 1.15f
        val lineCount = lines.size
        scratch.ensureLineWidthsCapacity(lineCount)
        val lineWidths = scratch.lineWidths
        val minLineW = textSizePx * 0.4f
        var maxLineW = 0f
        for (idx in 0 until lineCount) {
            val w = fillPaint.measureText(lines[idx]).coerceAtLeast(minLineW)
            lineWidths[idx] = w
            if (w > maxLineW) maxLineW = w
        }
        if (maxLineW <= 0f) maxLineW = textSizePx
        val totalH = lineHeight * lineCount
        val padH = textSizePx * 0.42f
        val padV = textSizePx * 0.24f

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(entity.rotationDegrees)

        val boxRect = scratch.boxRect
        boxRect.set(
            -maxLineW * 0.5f - padH,
            -totalH * 0.5f - padV,
            maxLineW * 0.5f + padH,
            totalH * 0.5f + padV,
        )
        val cornerRadius = textSizePx * 0.34f

        if (entity.style == PhotoTextStyle.FILLED) {
            scratch.bgPaint.color = entity.colorArgb
            canvas.drawRoundRect(boxRect, cornerRadius, cornerRadius, scratch.bgPaint)
        } else if (entity.style == PhotoTextStyle.SEMI_TRANSPARENT) {
            scratch.bgPaint.color = if (entity.colorArgb == Color.WHITE) {
                Color.argb(145, 0, 0, 0)
            } else {
                Color.argb(
                    165,
                    Color.red(entity.colorArgb) / 3,
                    Color.green(entity.colorArgb) / 3,
                    Color.blue(entity.colorArgb) / 3,
                )
            }
            canvas.drawRoundRect(boxRect, cornerRadius, cornerRadius, scratch.bgPaint)
        }

        val topY = -totalH * 0.5f
        for (idx in 0 until lineCount) {
            val line = lines[idx]
            val lw = lineWidths[idx]
            val startX = when (entity.align) {
                PhotoTextAlign.LEFT -> -maxLineW * 0.5f
                PhotoTextAlign.CENTER -> -lw * 0.5f
                PhotoTextAlign.RIGHT -> maxLineW * 0.5f - lw
            }
            val baselineY = topY + idx * lineHeight - fm.ascent
            if (entity.style == PhotoTextStyle.OUTLINE) {
                canvas.drawText(line, startX, baselineY, scratch.textStrokePaint)
            }
            canvas.drawText(line, startX, baselineY, fillPaint)
        }

        if (isSelected) {
            val selRect = scratch.selRect
            selRect.set(
                boxRect.left - 8f,
                boxRect.top - 8f,
                boxRect.right + 8f,
                boxRect.bottom + 8f,
            )
            canvas.drawRoundRect(selRect, cornerRadius + 4f, cornerRadius + 4f, scratch.selectionPaint)
            val dotPaint = scratch.selectionHandlePaint
            canvas.drawCircle(selRect.left, selRect.top, 6f, dotPaint)
            canvas.drawCircle(selRect.right, selRect.top, 6f, dotPaint)
            canvas.drawCircle(selRect.left, selRect.bottom, 6f, dotPaint)
            canvas.drawCircle(selRect.right, selRect.bottom, 6f, dotPaint)
        }

        canvas.restore()
    }

    suspend fun exportEditedImage(
        context: Context,
        sourceUri: Uri,
        editState: PhotoEditState,
        sendOriginal: Boolean,
    ): Result<EditedImageExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val decodeMaxEdge = if (sendOriginal) 4096 else OutgoingMediaPolicy.MAX_IMAGE_EDGE_PX
            val rawBitmap = decodeEditorBitmap(context, sourceUri, maxEdgePx = decodeMaxEdge).getOrThrow()
            var adjustedBitmap: Bitmap? = null
            var blurredBitmap: Bitmap? = null
            var mosaicBitmap: Bitmap? = null
            var outBitmap: Bitmap? = null
            try {
                adjustedBitmap = if (editState.adjustments.needsPixelPass) {
                    applyPixelAdjustments(rawBitmap, editState.adjustments)
                } else {
                    rawBitmap
                }
                val activeBase = adjustedBitmap
                if (editState.strokes.any { it.brushType == PhotoBrushType.BLUR }) {
                    blurredBitmap = createBlurredBitmap(activeBase)
                }
                if (editState.strokes.any { it.brushType == PhotoBrushType.MOSAIC }) {
                    mosaicBitmap = createMosaicBitmap(activeBase)
                }

                val (outW, outH) = PhotoEditorMath.computeOutputDimensions(
                    srcW = activeBase.width,
                    srcH = activeBase.height,
                    crop = editState.crop,
                    maxEdgePx = decodeMaxEdge,
                )
                outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                val outCanvas = Canvas(outBitmap)
                drawPhotoEditorScene(
                    canvas = outCanvas,
                    baseBitmap = activeBase,
                    blurredBitmap = blurredBitmap,
                    mosaicBitmap = mosaicBitmap,
                    editState = editState,
                    dstWidth = outW.toFloat(),
                    dstHeight = outH.toFloat(),
                    applyCrop = true,
                    applyColorMatrix = true,
                    drawSelectionOverlay = false,
                )

                val quality = if (sendOriginal) 94 else 92
                val outDir = File(context.cacheDir, "edited_images").apply { mkdirs() }
                val outFile = File(
                    outDir,
                    "edited_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg",
                )
                val compressed = BufferedOutputStream(FileOutputStream(outFile), 32 * 1024).use { bos ->
                    outBitmap.compress(Bitmap.CompressFormat.JPEG, quality, bos).also {
                        bos.flush()
                    }
                }
                if (!compressed) {
                    outFile.delete()
                    error("图片编码失败")
                }
                val fileUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile,
                )
                EditedImageExportResult(
                    file = outFile,
                    uri = fileUri,
                    width = outW,
                    height = outH,
                    sizeBytes = outFile.length(),
                    mimeType = "image/jpeg",
                )
            } finally {
                clearPreviewScratch(removeThreadLocal = true)
                if (outBitmap != null && !outBitmap.isRecycled) outBitmap.recycle()
                if (blurredBitmap != null && !blurredBitmap.isRecycled) blurredBitmap.recycle()
                if (mosaicBitmap != null && !mosaicBitmap.isRecycled) mosaicBitmap.recycle()
                if (adjustedBitmap != null && adjustedBitmap !== rawBitmap && !adjustedBitmap.isRecycled) {
                    adjustedBitmap.recycle()
                }
                if (!rawBitmap.isRecycled) rawBitmap.recycle()
            }
        }
    }
}
