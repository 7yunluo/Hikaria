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
import android.text.TextPaint
import androidx.core.content.FileProvider
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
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

object PhotoEditorRenderer {

    fun decodeEditorBitmap(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = 1440,
    ): Result<Bitmap> = runCatching {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("无法读取选中的图片")
        if (rawBytes.isEmpty()) error("图片文件为空")

        val source = ImageDecoder.createSource(ByteBuffer.wrap(rawBytes))
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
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
        if (decoded.config == Bitmap.Config.ARGB_8888 && decoded.isMutable) {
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
        val window = radius * 2 + 1
        // Horizontal pass: pixels -> temp
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                var aSum = 0
                for (dx in -radius..radius) {
                    val sx = (x + dx).coerceIn(0, w - 1)
                    val c = pixels[rowOffset + sx]
                    aSum += (c ushr 24) and 0xFF
                    rSum += (c ushr 16) and 0xFF
                    gSum += (c ushr 8) and 0xFF
                    bSum += c and 0xFF
                }
                temp[rowOffset + x] =
                    ((aSum / window) shl 24) or
                        ((rSum / window) shl 16) or
                        ((gSum / window) shl 8) or
                        (bSum / window)
            }
        }
        // Vertical pass: temp -> pixels
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                var aSum = 0
                for (dy in -radius..radius) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    val c = temp[sy * w + x]
                    aSum += (c ushr 24) and 0xFF
                    rSum += (c ushr 16) and 0xFF
                    gSum += (c ushr 8) and 0xFF
                    bSum += c and 0xFF
                }
                pixels[rowOffset + x] =
                    ((aSum / window) shl 24) or
                        ((rSum / window) shl 16) or
                        ((gSum / window) shl 8) or
                        (bSum / window)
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
            val k = sharpen * 0.65f
            val outPixels = srcPixels.copyOf()
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val idx = row + x
                    val c = srcPixels[idx]
                    val top = srcPixels[idx - w]
                    val bottom = srcPixels[idx + w]
                    val left = srcPixels[idx - 1]
                    val right = srcPixels[idx + 1]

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
                    outPixels[idx] = (a shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
                }
            }
            return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
        }

        return Bitmap.createBitmap(srcPixels, w, h, Bitmap.Config.ARGB_8888)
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
        val androidMatrix = transform.toAndroidMatrix()

        // 1. Base photo with ColorMatrix adjustments
        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (applyColorMatrix && editState.adjustments.hasEdits) {
            val cm = ColorMatrix(PhotoEditorMath.buildColorMatrixValues(editState.adjustments))
            imagePaint.colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(baseBitmap, androidMatrix, imagePaint)

        // 2. Vignette overlay
        val vignette = editState.adjustments.vignette.coerceIn(0f, 1f)
        if (applyColorMatrix && vignette > 0.005f) {
            val cx = dstWidth * 0.5f
            val cy = dstHeight * 0.5f
            val radius = max(dstWidth, dstHeight) * 0.72f
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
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
            }
            canvas.drawRect(0f, 0f, dstWidth, dstHeight, vignettePaint)
        }

        val scaleFactor = transform.averageScale().coerceAtLeast(0.01f)
        val srcMinEdge = min(srcW, srcH)

        // 3. Isolated paint strokes layer (supports ERASER without punching black holes)
        val allStrokes = if (activeStroke != null) editState.strokes + activeStroke else editState.strokes
        if (allStrokes.isNotEmpty()) {
            val layerId = canvas.saveLayer(0f, 0f, dstWidth, dstHeight, null)
            try {
                allStrokes.forEach { stroke ->
                    drawStroke(
                        canvas = canvas,
                        stroke = stroke,
                        srcW = srcW,
                        srcH = srcH,
                        srcMinEdge = srcMinEdge,
                        scaleFactor = scaleFactor,
                        transform = transform,
                        androidMatrix = androidMatrix,
                        blurredBitmap = blurredBitmap,
                        mosaicBitmap = mosaicBitmap,
                    )
                }
            } finally {
                canvas.restoreToCount(layerId)
            }
        }

        // 4. Shape entities
        if (editState.shapes.isNotEmpty()) {
            editState.shapes.forEach { shape ->
                drawShapeEntity(
                    canvas = canvas,
                    shape = shape,
                    srcW = srcW,
                    srcH = srcH,
                    srcMinEdge = srcMinEdge,
                    scaleFactor = scaleFactor,
                    transform = transform,
                    isSelected = drawSelectionOverlay && shape.id == selectedShapeId,
                )
            }
        }

        // 5. Text entities (always upright in output coordinate space)
        if (editState.texts.isNotEmpty()) {
            editState.texts.forEach { entity ->
                drawTextEntity(
                    canvas = canvas,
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
    }

    private fun drawStroke(
        canvas: Canvas,
        stroke: PhotoStroke,
        srcW: Float,
        srcH: Float,
        srcMinEdge: Float,
        scaleFactor: Float,
        transform: Affine2D,
        androidMatrix: Matrix,
        blurredBitmap: Bitmap?,
        mosaicBitmap: Bitmap?,
    ) {
        val pts = stroke.points
        if (pts.isEmpty()) return
        val mapped = pts.map { p ->
            val (mx, my) = transform.mapPoint(p.x * srcW, p.y * srcH)
            mx to my
        }
        val baseWidth = (srcMinEdge * stroke.widthFraction * scaleFactor).coerceAtLeast(2f)

        val path = Path().apply {
            moveTo(mapped[0].first, mapped[0].second)
            if (mapped.size == 1) {
                lineTo(mapped[0].first + 0.1f, mapped[0].second + 0.1f)
            } else if (mapped.size == 2) {
                lineTo(mapped[1].first, mapped[1].second)
            } else {
                for (i in 1 until mapped.lastIndex) {
                    val midX = (mapped[i].first + mapped[i + 1].first) * 0.5f
                    val midY = (mapped[i].second + mapped[i + 1].second) * 0.5f
                    quadTo(mapped[i].first, mapped[i].second, midX, midY)
                }
                lineTo(mapped.last().first, mapped.last().second)
            }
        }

        when (stroke.brushType) {
            PhotoBrushType.PEN -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = stroke.colorArgb
                    style = Paint.Style.STROKE
                    strokeWidth = baseWidth
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, p)
            }

            PhotoBrushType.MARKER -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = stroke.colorArgb
                    alpha = 115
                    style = Paint.Style.STROKE
                    strokeWidth = baseWidth * 1.4f
                    strokeCap = Paint.Cap.SQUARE
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, p)
            }

            PhotoBrushType.NEON -> {
                val outer1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = stroke.colorArgb
                    alpha = 58
                    style = Paint.Style.STROKE
                    strokeWidth = baseWidth * 2.7f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val outer2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = stroke.colorArgb
                    alpha = 128
                    style = Paint.Style.STROKE
                    strokeWidth = baseWidth * 1.75f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val mid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = stroke.colorArgb
                    alpha = 255
                    style = Paint.Style.STROKE
                    strokeWidth = baseWidth * 1.1f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    alpha = 240
                    style = Paint.Style.STROKE
                    strokeWidth = (baseWidth * 0.48f).coerceAtLeast(1.5f)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, outer1)
                canvas.drawPath(path, outer2)
                canvas.drawPath(path, mid)
                canvas.drawPath(path, core)
            }

            PhotoBrushType.ARROW -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = stroke.colorArgb
                    style = Paint.Style.STROKE
                    strokeWidth = baseWidth
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, p)
                if (mapped.size >= 2) {
                    val tip = mapped.last()
                    // Pick an earlier point with noticeable distance for stable arrowhead direction
                    var tail = mapped[mapped.lastIndex - 1]
                    for (i in mapped.lastIndex - 1 downTo 0) {
                        val dx = tip.first - mapped[i].first
                        val dy = tip.second - mapped[i].second
                        if (sqrt(dx * dx + dy * dy) >= baseWidth * 1.8f || i == 0) {
                            tail = mapped[i]
                            break
                        }
                    }
                    val headLen = (baseWidth * 3.4f).coerceAtLeast(16f)
                    val (leftWing, rightWing) = PhotoEditorMath.computeArrowHeadPoints(
                        tailX = tail.first,
                        tailY = tail.second,
                        tipX = tip.first,
                        tipY = tip.second,
                        headLength = headLen,
                    )
                    val headPath = Path().apply {
                        moveTo(leftWing.x, leftWing.y)
                        lineTo(tip.first, tip.second)
                        lineTo(rightWing.x, rightWing.y)
                    }
                    canvas.drawPath(headPath, p)
                }
            }

            PhotoBrushType.BLUR -> {
                if (blurredBitmap != null && !blurredBitmap.isRecycled) {
                    val shaderMatrix = Matrix().apply {
                        setScale(
                            srcW / blurredBitmap.width.toFloat().coerceAtLeast(1f),
                            srcH / blurredBitmap.height.toFloat().coerceAtLeast(1f),
                        )
                        postConcat(androidMatrix)
                    }
                    val shader = BitmapShader(
                        blurredBitmap,
                        Shader.TileMode.CLAMP,
                        Shader.TileMode.CLAMP,
                    ).apply {
                        setLocalMatrix(shaderMatrix)
                    }
                    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        this.shader = shader
                        style = Paint.Style.STROKE
                        strokeWidth = baseWidth * 1.85f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    canvas.drawPath(path, p)
                }
            }

            PhotoBrushType.MOSAIC -> {
                if (mosaicBitmap != null && !mosaicBitmap.isRecycled) {
                    val shaderMatrix = Matrix().apply {
                        setScale(
                            srcW / mosaicBitmap.width.toFloat().coerceAtLeast(1f),
                            srcH / mosaicBitmap.height.toFloat().coerceAtLeast(1f),
                        )
                        postConcat(androidMatrix)
                    }
                    val shader = BitmapShader(
                        mosaicBitmap,
                        Shader.TileMode.CLAMP,
                        Shader.TileMode.CLAMP,
                    ).apply {
                        setLocalMatrix(shaderMatrix)
                    }
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        isFilterBitmap = false
                        this.shader = shader
                        style = Paint.Style.STROKE
                        strokeWidth = baseWidth * 1.85f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    canvas.drawPath(path, p)
                }
            }

            PhotoBrushType.ERASER -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    style = Paint.Style.STROKE
                    strokeWidth = baseWidth * 1.7f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, p)
            }
        }
    }

    private fun drawShapeEntity(
        canvas: Canvas,
        shape: PhotoShapeEntity,
        srcW: Float,
        srcH: Float,
        srcMinEdge: Float,
        scaleFactor: Float,
        transform: Affine2D,
        isSelected: Boolean,
    ) {
        val (cx, cy) = transform.mapPoint(shape.centerX * srcW, shape.centerY * srcH)
        val w = (shape.widthFraction * srcMinEdge * scaleFactor).coerceAtLeast(12f)
        val h = (shape.heightFraction * srcMinEdge * scaleFactor).coerceAtLeast(12f)
        val strokeW = (shape.strokeWidthFraction * srcMinEdge * scaleFactor).coerceAtLeast(2f)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = shape.colorArgb
            style = if (shape.filled && shape.type != PhotoShapeType.ARROW) Paint.Style.FILL else Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(shape.rotationDegrees)

        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val bounds = RectF(-halfW, -halfH, halfW, halfH)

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
                val arrowPath = Path().apply {
                    moveTo(p1.x, p1.y)
                    lineTo(tipX, 0f)
                    lineTo(p2.x, p2.y)
                }
                canvas.drawPath(arrowPath, paint)
            }

            PhotoShapeType.STAR -> {
                val starPath = buildStarPath(halfW, halfH)
                canvas.drawPath(starPath, paint)
            }

            PhotoShapeType.BUBBLE -> {
                val bubblePath = buildSpeechBubblePath(bounds)
                canvas.drawPath(bubblePath, paint)
            }
        }

        if (isSelected) {
            val pad = strokeW + 8f
            val selBounds = RectF(-halfW - pad, -halfH - pad, halfW + pad, halfH + pad)
            val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
            }
            canvas.drawRoundRect(selBounds, 10f, 10f, selPaint)
            val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            canvas.drawCircle(selBounds.left, selBounds.top, 6f, handlePaint)
            canvas.drawCircle(selBounds.right, selBounds.top, 6f, handlePaint)
            canvas.drawCircle(selBounds.left, selBounds.bottom, 6f, handlePaint)
            canvas.drawCircle(selBounds.right, selBounds.bottom, 6f, handlePaint)
        }

        canvas.restore()
    }

    private fun buildStarPath(halfW: Float, halfH: Float): Path {
        val path = Path()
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
        return path
    }

    private fun buildSpeechBubblePath(bounds: RectF): Path {
        val bodyBottom = bounds.bottom - bounds.height() * 0.2f
        val bodyRect = RectF(bounds.left, bounds.top, bounds.right, bodyBottom)
        val radius = min(bodyRect.width(), bodyRect.height()) * 0.25f
        val tailStartX = bounds.left + bounds.width() * 0.22f
        val tailTipX = bounds.left + bounds.width() * 0.14f
        val tailEndX = bounds.left + bounds.width() * 0.38f

        return Path().apply {
            moveTo(bodyRect.left + radius, bodyRect.top)
            lineTo(bodyRect.right - radius, bodyRect.top)
            quadTo(bodyRect.right, bodyRect.top, bodyRect.right, bodyRect.top + radius)
            lineTo(bodyRect.right, bodyRect.bottom - radius)
            quadTo(bodyRect.right, bodyRect.bottom, bodyRect.right - radius, bodyRect.bottom)
            lineTo(tailEndX, bodyRect.bottom)
            lineTo(tailTipX, bounds.bottom)
            lineTo(tailStartX, bodyRect.bottom)
            lineTo(bodyRect.left + radius, bodyRect.bottom)
            quadTo(bodyRect.left, bodyRect.bottom, bodyRect.left, bodyRect.bottom - radius)
            lineTo(bodyRect.left, bodyRect.top + radius)
            quadTo(bodyRect.left, bodyRect.top, bodyRect.left + radius, bodyRect.top)
            close()
        }
    }

    fun typefaceFor(font: PhotoTextFont): Typeface {
        return when (font) {
            PhotoTextFont.SANS -> Typeface.SANS_SERIF
            PhotoTextFont.BOLD -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            PhotoTextFont.SERIF -> Typeface.SERIF
            PhotoTextFont.MONO -> Typeface.MONOSPACE
            PhotoTextFont.ITALIC -> Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }
    }

    private fun drawTextEntity(
        canvas: Canvas,
        entity: PhotoTextEntity,
        srcW: Float,
        srcH: Float,
        srcMinEdge: Float,
        scaleFactor: Float,
        transform: Affine2D,
        isSelected: Boolean,
    ) {
        val lines = entity.text.split("\n").let { if (it.isEmpty()) listOf("") else it }
        val (cx, cy) = transform.mapPoint(entity.centerX * srcW, entity.centerY * srcH)
        val textSizePx = (srcMinEdge * 0.064f * scaleFactor * entity.scale).coerceIn(10f, 600f)
        val typeface = typefaceFor(entity.font)

        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = textSizePx
            this.typeface = typeface
            color = when (entity.style) {
                PhotoTextStyle.FILLED -> PhotoEditorMath.contrastForegroundFor(entity.colorArgb)
                PhotoTextStyle.SEMI_TRANSPARENT -> Color.WHITE
                PhotoTextStyle.REGULAR, PhotoTextStyle.OUTLINE -> entity.colorArgb
            }
            if (entity.style == PhotoTextStyle.REGULAR) {
                setShadowLayer(textSizePx * 0.08f, 0f, textSizePx * 0.04f, Color.argb(145, 0, 0, 0))
            }
        }

        val strokePaint = TextPaint(fillPaint).apply {
            style = Paint.Style.STROKE
            strokeWidth = (textSizePx * 0.14f).coerceAtLeast(2.5f)
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            color = if (PhotoEditorMath.contrastForegroundFor(entity.colorArgb) == Color.WHITE) {
                Color.argb(235, 16, 18, 22)
            } else {
                Color.argb(235, 255, 255, 255)
            }
            clearShadowLayer()
        }

        val fm = fillPaint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent) * 1.15f
        val lineWidths = lines.map { fillPaint.measureText(it).coerceAtLeast(textSizePx * 0.4f) }
        val maxLineW = lineWidths.maxOrNull() ?: textSizePx
        val totalH = lineHeight * lines.size
        val padH = textSizePx * 0.42f
        val padV = textSizePx * 0.24f

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(entity.rotationDegrees)

        val boxRect = RectF(
            -maxLineW * 0.5f - padH,
            -totalH * 0.5f - padV,
            maxLineW * 0.5f + padH,
            totalH * 0.5f + padV,
        )
        val cornerRadius = textSizePx * 0.34f

        if (entity.style == PhotoTextStyle.FILLED) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = entity.colorArgb
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(boxRect, cornerRadius, cornerRadius, bgPaint)
        } else if (entity.style == PhotoTextStyle.SEMI_TRANSPARENT) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (entity.colorArgb == Color.WHITE) {
                    Color.argb(145, 0, 0, 0)
                } else {
                    Color.argb(
                        165,
                        Color.red(entity.colorArgb) / 3,
                        Color.green(entity.colorArgb) / 3,
                        Color.blue(entity.colorArgb) / 3,
                    )
                }
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(boxRect, cornerRadius, cornerRadius, bgPaint)
        }

        val topY = -totalH * 0.5f
        lines.forEachIndexed { idx, line ->
            val lw = lineWidths[idx]
            val startX = when (entity.align) {
                PhotoTextAlign.LEFT -> -maxLineW * 0.5f
                PhotoTextAlign.CENTER -> -lw * 0.5f
                PhotoTextAlign.RIGHT -> maxLineW * 0.5f - lw
            }
            val baselineY = topY + idx * lineHeight - fm.ascent
            if (entity.style == PhotoTextStyle.OUTLINE) {
                canvas.drawText(line, startX, baselineY, strokePaint)
            }
            canvas.drawText(line, startX, baselineY, fillPaint)
        }

        if (isSelected) {
            val selRect = RectF(
                boxRect.left - 8f,
                boxRect.top - 8f,
                boxRect.right + 8f,
                boxRect.bottom + 8f,
            )
            val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
            }
            canvas.drawRoundRect(selRect, cornerRadius + 4f, cornerRadius + 4f, selPaint)
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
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
                val encodedBytes = ByteArrayOutputStream().use { baos ->
                    if (!outBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)) {
                        error("图片编码失败")
                    }
                    baos.toByteArray()
                }

                val outDir = File(context.cacheDir, "edited_images").apply { mkdirs() }
                val outFile = File(
                    outDir,
                    "edited_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg",
                )
                FileOutputStream(outFile).use { fos ->
                    fos.write(encodedBytes)
                    fos.flush()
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
