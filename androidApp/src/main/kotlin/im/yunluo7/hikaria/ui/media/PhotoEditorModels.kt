// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class PhotoEditorTab(val label: String) {
    CROP("裁剪"),
    DRAW("涂鸦"),
    TEXT("文字"),
    ADJUST("调色"),
}

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("自由", null),
    ORIGINAL("原图", null),
    SQUARE_1_1("1:1", 1f),
    RATIO_3_2("3:2", 3f / 2f),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_5_4("5:4", 5f / 4f),
    RATIO_16_9("16:9", 16f / 9f),
}

enum class CropHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    TOP,
    RIGHT,
    BOTTOM,
}

@Immutable
data class NormalizedRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = (right - left).coerceAtLeast(0.001f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.001f)
    val isFull: Boolean
        get() = abs(left) < 0.001f &&
            abs(top) < 0.001f &&
            abs(1f - right) < 0.001f &&
            abs(1f - bottom) < 0.001f

    fun coerced(minSize: Float = 0.08f): NormalizedRect {
        val safeMin = minSize.coerceIn(0.02f, 0.9f)
        var l = left.coerceIn(0f, 1f - safeMin)
        var t = top.coerceIn(0f, 1f - safeMin)
        var r = right.coerceIn(l + safeMin, 1f)
        var b = bottom.coerceIn(t + safeMin, 1f)
        if (r - l < safeMin) {
            l = (r - safeMin).coerceAtLeast(0f)
            r = (l + safeMin).coerceAtMost(1f)
        }
        if (b - t < safeMin) {
            t = (b - safeMin).coerceAtLeast(0f)
            b = (t + safeMin).coerceAtMost(1f)
        }
        return NormalizedRect(l, t, r, b)
    }
}

@Immutable
data class PhotoCropState(
    val cropRect: NormalizedRect = NormalizedRect(),
    val rotationSteps90: Int = 0,
    val straightenDegrees: Float = 0f,
    val mirroredHorizontal: Boolean = false,
    val aspectPreset: CropAspectPreset = CropAspectPreset.FREE,
    val aspectPortrait: Boolean = false,
) {
    val normalizedSteps90: Int get() = ((rotationSteps90 % 4) + 4) % 4

    val hasEdits: Boolean
        get() = !cropRect.isFull ||
            normalizedSteps90 != 0 ||
            abs(straightenDegrees) >= 0.05f ||
            mirroredHorizontal
}

enum class PhotoBrushType(val label: String) {
    PEN("画笔"),
    MARKER("荧光笔"),
    NEON("霓虹"),
    ARROW("箭头"),
    BLUR("模糊"),
    MOSAIC("马赛克"),
    ERASER("橡皮"),
}

@Immutable
data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

@Stable
data class PhotoStroke(
    val id: Long,
    val brushType: PhotoBrushType,
    val colorArgb: Int,
    val widthFraction: Float,
    val points: List<NormalizedPoint>,
)

enum class PhotoShapeType(val label: String) {
    RECTANGLE("矩形"),
    CIRCLE("圆形"),
    ARROW("箭头"),
    STAR("星形"),
    BUBBLE("气泡"),
}

@Immutable
data class PhotoShapeEntity(
    val id: Long,
    val type: PhotoShapeType,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val widthFraction: Float = 0.28f,
    val heightFraction: Float = 0.22f,
    val rotationDegrees: Float = 0f,
    val colorArgb: Int = 0xFFFF453A.toInt(),
    val strokeWidthFraction: Float = 0.012f,
    val filled: Boolean = false,
)

enum class PhotoTextStyle(val label: String) {
    REGULAR("无底"),
    OUTLINE("描边"),
    FILLED("实底"),
    SEMI_TRANSPARENT("半透"),
}

enum class PhotoTextAlign(val label: String) {
    LEFT("左"),
    CENTER("中"),
    RIGHT("右"),
}

enum class PhotoTextFont(val label: String) {
    SANS("默认"),
    BOLD("粗体"),
    SERIF("衬线"),
    MONO("等宽"),
    ITALIC("斜体"),
}

@Immutable
data class PhotoTextEntity(
    val id: Long,
    val text: String,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val scale: Float = 1f,
    val rotationDegrees: Float = 0f,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val style: PhotoTextStyle = PhotoTextStyle.OUTLINE,
    val align: PhotoTextAlign = PhotoTextAlign.CENTER,
    val font: PhotoTextFont = PhotoTextFont.SANS,
)

@Immutable
data class PhotoAdjustmentState(
    val enhance: Float = 0f,
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val fade: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val vignette: Float = 0f,
    val sharpen: Float = 0f,
) {
    val hasEdits: Boolean
        get() = abs(enhance) > 0.005f ||
            abs(exposure) > 0.005f ||
            abs(contrast) > 0.005f ||
            abs(saturation) > 0.005f ||
            abs(warmth) > 0.005f ||
            abs(fade) > 0.005f ||
            abs(highlights) > 0.005f ||
            abs(shadows) > 0.005f ||
            abs(vignette) > 0.005f ||
            abs(sharpen) > 0.005f

    val needsPixelPass: Boolean
        get() = abs(highlights) > 0.005f ||
            abs(shadows) > 0.005f ||
            sharpen > 0.005f
}

enum class PhotoAdjustTool(
    val label: String,
    val min: Float,
    val max: Float,
) {
    ENHANCE("增强", 0f, 1f),
    EXPOSURE("曝光", -1f, 1f),
    CONTRAST("对比度", -1f, 1f),
    SATURATION("饱和度", -1f, 1f),
    WARMTH("暖色调", -1f, 1f),
    FADE("褪色", 0f, 1f),
    HIGHLIGHTS("高光", -1f, 1f),
    SHADOWS("阴影", -1f, 1f),
    VIGNETTE("暗角", 0f, 1f),
    SHARPEN("锐化", 0f, 1f);

    fun get(state: PhotoAdjustmentState): Float = when (this) {
        ENHANCE -> state.enhance
        EXPOSURE -> state.exposure
        CONTRAST -> state.contrast
        SATURATION -> state.saturation
        WARMTH -> state.warmth
        FADE -> state.fade
        HIGHLIGHTS -> state.highlights
        SHADOWS -> state.shadows
        VIGNETTE -> state.vignette
        SHARPEN -> state.sharpen
    }

    fun set(state: PhotoAdjustmentState, value: Float): PhotoAdjustmentState {
        val clamped = value.coerceIn(min, max)
        return when (this) {
            ENHANCE -> state.copy(enhance = clamped)
            EXPOSURE -> state.copy(exposure = clamped)
            CONTRAST -> state.copy(contrast = clamped)
            SATURATION -> state.copy(saturation = clamped)
            WARMTH -> state.copy(warmth = clamped)
            FADE -> state.copy(fade = clamped)
            HIGHLIGHTS -> state.copy(highlights = clamped)
            SHADOWS -> state.copy(shadows = clamped)
            VIGNETTE -> state.copy(vignette = clamped)
            SHARPEN -> state.copy(sharpen = clamped)
        }
    }
}

enum class PhotoFilterPreset(
    val label: String,
    val state: PhotoAdjustmentState,
) {
    ORIGINAL("原图", PhotoAdjustmentState()),
    VIVID("鲜明", PhotoAdjustmentState(enhance = 0.25f, contrast = 0.2f, saturation = 0.35f, sharpen = 0.15f)),
    FILM("胶片", PhotoAdjustmentState(contrast = 0.14f, saturation = -0.15f, fade = 0.35f, warmth = 0.12f, vignette = 0.25f)),
    WARM("暖阳", PhotoAdjustmentState(exposure = 0.12f, warmth = 0.45f, saturation = 0.15f, shadows = 0.12f)),
    COOL("冷调", PhotoAdjustmentState(warmth = -0.45f, contrast = 0.1f, highlights = -0.1f)),
    MONO("黑白", PhotoAdjustmentState(saturation = -1f, contrast = 0.22f, sharpen = 0.15f)),
    VINTAGE("复古", PhotoAdjustmentState(warmth = 0.28f, saturation = -0.28f, fade = 0.4f, vignette = 0.45f)),
}

val PHOTO_EDITOR_PALETTE: List<Int> = listOf(
    0xFFFF453A.toInt(),
    0xFFFF8A00.toInt(),
    0xFFFFD60A.toInt(),
    0xFF34C759.toInt(),
    0xFF63E6E2.toInt(),
    0xFF0A84FF.toInt(),
    0xFFBF5AF2.toInt(),
    0xFF000000.toInt(),
    0xFFFFFFFF.toInt(),
    0xFFD7A07C.toInt(),
    0xFF7FAFFE.toInt(),
    0xFFA58FDB.toInt(),
    0xFFDB95AE.toInt(),
    0xFFBADC9F.toInt(),
)

@Immutable
data class PhotoEditState(
    val crop: PhotoCropState = PhotoCropState(),
    val strokes: List<PhotoStroke> = emptyList(),
    val shapes: List<PhotoShapeEntity> = emptyList(),
    val texts: List<PhotoTextEntity> = emptyList(),
    val adjustments: PhotoAdjustmentState = PhotoAdjustmentState(),
) {
    val hasCropEdits: Boolean get() = crop.hasEdits
    val hasDrawEdits: Boolean get() = strokes.isNotEmpty() || shapes.isNotEmpty()
    val hasTextEdits: Boolean get() = texts.isNotEmpty()
    val hasAdjustEdits: Boolean get() = adjustments.hasEdits

    val hasEdits: Boolean
        get() = hasCropEdits || hasDrawEdits || hasTextEdits || hasAdjustEdits
}

class PhotoEditorUndoStack(
    initialState: PhotoEditState = PhotoEditState(),
    private val maxHistory: Int = 50,
) {
    private val history = mutableListOf(initialState)
    private var index = 0

    val current: PhotoEditState
        get() = history[index]

    val canUndo: Boolean
        get() = index > 0

    val canRedo: Boolean
        get() = index < history.lastIndex

    fun push(state: PhotoEditState): PhotoEditState {
        if (state == history[index]) return state
        while (history.lastIndex > index) {
            history.removeAt(history.lastIndex)
        }
        history.add(state)
        if (history.size > maxHistory) {
            history.removeAt(0)
        }
        index = history.lastIndex
        return current
    }

    fun undo(): PhotoEditState {
        if (canUndo) {
            index--
        }
        return current
    }

    fun redo(): PhotoEditState {
        if (canRedo) {
            index++
        }
        return current
    }

    fun reset(state: PhotoEditState = PhotoEditState()): PhotoEditState {
        history.clear()
        history.add(state)
        index = 0
        return current
    }
}

/**
 * 2D affine matrix representing:
 * x' = a * x + c * y + tx
 * y' = b * x + d * y + ty
 */
@Immutable
data class Affine2D(
    val a: Float = 1f,
    val b: Float = 0f,
    val c: Float = 0f,
    val d: Float = 1f,
    val tx: Float = 0f,
    val ty: Float = 0f,
) {
    fun mapX(x: Float, y: Float): Float = a * x + c * y + tx

    fun mapY(x: Float, y: Float): Float = b * x + d * y + ty

    fun mapPoint(x: Float, y: Float): Pair<Float, Float> {
        return (a * x + c * y + tx) to (b * x + d * y + ty)
    }

    fun invert(): Affine2D? {
        val det = a * d - b * c
        if (abs(det) < 1e-8f) return null
        val invDet = 1f / det
        val na = d * invDet
        val nb = -b * invDet
        val nc = -c * invDet
        val nd = a * invDet
        val ntx = -(na * tx + nc * ty)
        val nty = -(nb * tx + nd * ty)
        return Affine2D(na, nb, nc, nd, ntx, nty)
    }

    fun postTranslate(dx: Float, dy: Float): Affine2D {
        return copy(tx = tx + dx, ty = ty + dy)
    }

    fun postScale(sx: Float, sy: Float): Affine2D {
        return Affine2D(
            a = a * sx,
            b = b * sy,
            c = c * sx,
            d = d * sy,
            tx = tx * sx,
            ty = ty * sy,
        )
    }

    fun postRotateDegrees(degrees: Float): Affine2D {
        if (abs(degrees) < 1e-5f) return this
        val rad = degrees * (PI / 180.0)
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        return Affine2D(
            a = cosA * a - sinA * b,
            b = sinA * a + cosA * b,
            c = cosA * c - sinA * d,
            d = sinA * c + cosA * d,
            tx = cosA * tx - sinA * ty,
            ty = sinA * tx + cosA * ty,
        )
    }

    fun averageScale(): Float {
        val sx = sqrt(a * a + b * b)
        val sy = sqrt(c * c + d * d)
        return (sx + sy) * 0.5f
    }

    companion object {
        val IDENTITY = Affine2D()
    }
}

object PhotoEditorMath {

    fun computeOrientedSize(srcW: Float, srcH: Float, rotationSteps90: Int): Pair<Float, Float> {
        val steps = ((rotationSteps90 % 4) + 4) % 4
        return if (steps % 2 == 1) {
            srcH.coerceAtLeast(1f) to srcW.coerceAtLeast(1f)
        } else {
            srcW.coerceAtLeast(1f) to srcH.coerceAtLeast(1f)
        }
    }

    /**
     * Exact minimum uniform scale so a rectangle rotated by [straightenDegrees]
     * completely covers its unrotated bounding box [orientedW] x [orientedH].
     */
    fun computeStraightenCoverScale(
        orientedW: Float,
        orientedH: Float,
        straightenDegrees: Float,
    ): Float {
        if (abs(straightenDegrees) < 1e-4f || orientedW <= 0f || orientedH <= 0f) return 1f
        val rad = abs(straightenDegrees) * (PI / 180.0)
        val cosA = abs(cos(rad)).toFloat()
        val sinA = abs(sin(rad)).toFloat()
        val scaleW = (orientedW * cosA + orientedH * sinA) / orientedW
        val scaleH = (orientedW * sinA + orientedH * cosA) / orientedH
        return max(1f, max(scaleW, scaleH))
    }

    fun buildSourceToOutputTransform(
        srcW: Float,
        srcH: Float,
        crop: PhotoCropState,
        dstW: Float,
        dstH: Float,
        applyCrop: Boolean = true,
    ): Affine2D {
        val safeSrcW = srcW.coerceAtLeast(1f)
        val safeSrcH = srcH.coerceAtLeast(1f)
        val safeDstW = dstW.coerceAtLeast(1f)
        val safeDstH = dstH.coerceAtLeast(1f)
        val steps = crop.normalizedSteps90
        val (orientedW, orientedH) = computeOrientedSize(safeSrcW, safeSrcH, steps)
        val straightenScale = computeStraightenCoverScale(orientedW, orientedH, crop.straightenDegrees)

        var m = Affine2D.IDENTITY
            .postTranslate(-safeSrcW * 0.5f, -safeSrcH * 0.5f)
            .postRotateDegrees(steps * 90f)
        if (crop.mirroredHorizontal) {
            m = m.postScale(-1f, 1f)
        }
        m = m.postRotateDegrees(crop.straightenDegrees)
            .postScale(straightenScale, straightenScale)
            .postTranslate(orientedW * 0.5f, orientedH * 0.5f)

        return if (applyCrop) {
            val rect = crop.cropRect.coerced()
            val cropW = (rect.width * orientedW).coerceAtLeast(1f)
            val cropH = (rect.height * orientedH).coerceAtLeast(1f)
            m.postTranslate(-rect.left * orientedW, -rect.top * orientedH)
                .postScale(safeDstW / cropW, safeDstH / cropH)
        } else {
            m.postScale(safeDstW / orientedW, safeDstH / orientedH)
        }
    }

    fun computeOutputDimensions(
        srcW: Int,
        srcH: Int,
        crop: PhotoCropState,
        maxEdgePx: Int,
    ): Pair<Int, Int> {
        val (orientedW, orientedH) = computeOrientedSize(
            srcW.coerceAtLeast(1).toFloat(),
            srcH.coerceAtLeast(1).toFloat(),
            crop.normalizedSteps90,
        )
        val rect = crop.cropRect.coerced()
        val rawW = (orientedW * rect.width).coerceAtLeast(1f)
        val rawH = (orientedH * rect.height).coerceAtLeast(1f)
        val longest = max(rawW, rawH)
        val scale = if (maxEdgePx > 0 && longest > maxEdgePx) {
            maxEdgePx.toFloat() / longest
        } else {
            1f
        }
        return (rawW * scale).roundToInt().coerceAtLeast(1) to
            (rawH * scale).roundToInt().coerceAtLeast(1)
    }

    fun resolveLockedAspectRatio(
        preset: CropAspectPreset,
        orientedW: Float,
        orientedH: Float,
        portrait: Boolean,
    ): Float? {
        return when (preset) {
            CropAspectPreset.FREE -> null
            CropAspectPreset.ORIGINAL -> {
                val base = (orientedW / orientedH.coerceAtLeast(1f)).coerceAtLeast(0.05f)
                if (portrait && base > 1f) 1f / base else if (!portrait && base < 1f) 1f / base else base
            }
            else -> {
                val base = preset.ratio ?: return null
                if (base == 1f) 1f else if (portrait) min(base, 1f / base) else max(base, 1f / base)
            }
        }
    }

    fun constrainCropRect(
        rect: NormalizedRect,
        lockedAspect: Float?,
        orientedAspect: Float,
        minSize: Float = 0.08f,
    ): NormalizedRect {
        val base = rect.coerced(minSize)
        if (lockedAspect == null || orientedAspect <= 0f) return base

        // normWidth * orientedAspect / normHeight == lockedAspect  =>  normWidth / normHeight == targetNormAspect
        val targetNormAspect = (lockedAspect / orientedAspect).coerceIn(0.05f, 20f)
        val cx = (base.left + base.right) * 0.5f
        val cy = (base.top + base.bottom) * 0.5f

        var nw = base.width
        var nh = nw / targetNormAspect
        if (nh > base.height) {
            nh = base.height
            nw = nh * targetNormAspect
        }
        if (nw > 1f) {
            nw = 1f
            nh = nw / targetNormAspect
        }
        if (nh > 1f) {
            nh = 1f
            nw = nh * targetNormAspect
        }
        nw = nw.coerceAtLeast(minSize.coerceAtMost(1f))
        nh = nh.coerceAtLeast(minSize.coerceAtMost(1f))

        val halfW = nw * 0.5f
        val halfH = nh * 0.5f
        var l = cx - halfW
        var t = cy - halfH
        var r = cx + halfW
        var b = cy + halfH

        if (l < 0f) {
            r -= l
            l = 0f
        }
        if (r > 1f) {
            l -= (r - 1f)
            r = 1f
        }
        if (t < 0f) {
            b -= t
            t = 0f
        }
        if (b > 1f) {
            t -= (b - 1f)
            b = 1f
        }
        return NormalizedRect(
            left = l.coerceIn(0f, 1f - minSize),
            top = t.coerceIn(0f, 1f - minSize),
            right = r.coerceIn(minSize, 1f),
            bottom = b.coerceIn(minSize, 1f),
        )
    }

    fun resizeCropRect(
        start: NormalizedRect,
        handle: CropHandle,
        dx: Float,
        dy: Float,
        lockedAspect: Float?,
        orientedAspect: Float,
        minSize: Float = 0.08f,
    ): NormalizedRect {
        val safeMin = minSize.coerceIn(0.04f, 0.5f)
        var l = start.left
        var t = start.top
        var r = start.right
        var b = start.bottom

        when (handle) {
            CropHandle.LEFT -> l = (start.left + dx).coerceIn(0f, start.right - safeMin)
            CropHandle.RIGHT -> r = (start.right + dx).coerceIn(start.left + safeMin, 1f)
            CropHandle.TOP -> t = (start.top + dy).coerceIn(0f, start.bottom - safeMin)
            CropHandle.BOTTOM -> b = (start.bottom + dy).coerceIn(start.top + safeMin, 1f)
            CropHandle.TOP_LEFT -> {
                l = (start.left + dx).coerceIn(0f, start.right - safeMin)
                t = (start.top + dy).coerceIn(0f, start.bottom - safeMin)
            }
            CropHandle.TOP_RIGHT -> {
                r = (start.right + dx).coerceIn(start.left + safeMin, 1f)
                t = (start.top + dy).coerceIn(0f, start.bottom - safeMin)
            }
            CropHandle.BOTTOM_LEFT -> {
                l = (start.left + dx).coerceIn(0f, start.right - safeMin)
                b = (start.bottom + dy).coerceIn(start.top + safeMin, 1f)
            }
            CropHandle.BOTTOM_RIGHT -> {
                r = (start.right + dx).coerceIn(start.left + safeMin, 1f)
                b = (start.bottom + dy).coerceAtInBounds(start.top + safeMin, 1f)
            }
        }

        if (lockedAspect == null || orientedAspect <= 0f) {
            return NormalizedRect(l, t, r, b).coerced(safeMin)
        }

        val targetNormAspect = (lockedAspect / orientedAspect).coerceIn(0.05f, 20f)
        val anchorRight = handle == CropHandle.LEFT || handle == CropHandle.TOP_LEFT || handle == CropHandle.BOTTOM_LEFT
        val anchorBottom = handle == CropHandle.TOP || handle == CropHandle.TOP_LEFT || handle == CropHandle.TOP_RIGHT
        val verticalEdge = handle == CropHandle.TOP || handle == CropHandle.BOTTOM

        var nw: Float
        var nh: Float
        if (verticalEdge) {
            nh = (b - t).coerceAtLeast(safeMin)
            nw = nh * targetNormAspect
        } else {
            nw = (r - l).coerceAtLeast(safeMin)
            nh = nw / targetNormAspect
        }

        val maxW = if (anchorRight) start.right else (1f - start.left)
        val maxH = if (anchorBottom) start.bottom else (1f - start.top)
        if (verticalEdge) {
            // Center horizontally for pure top/bottom drag
            val cx = (start.left + start.right) * 0.5f
            val availHalfW = min(cx, 1f - cx)
            if (nw * 0.5f > availHalfW) {
                nw = availHalfW * 2f
                nh = nw / targetNormAspect
            }
            if (nh > maxH) {
                nh = maxH
                nw = nh * targetNormAspect
            }
            l = (cx - nw * 0.5f).coerceIn(0f, 1f - nw)
            r = l + nw
            if (anchorBottom) {
                b = start.bottom
                t = (b - nh).coerceAtLeast(0f)
            } else {
                t = start.top
                b = (t + nh).coerceAtMost(1f)
            }
            return NormalizedRect(l, t, r, b).coerced(safeMin)
        }

        val pureHoriz = handle == CropHandle.LEFT || handle == CropHandle.RIGHT
        if (pureHoriz) {
            val cy = (start.top + start.bottom) * 0.5f
            val availHalfH = min(cy, 1f - cy)
            if (nh * 0.5f > availHalfH) {
                nh = availHalfH * 2f
                nw = nh * targetNormAspect
            }
            if (nw > maxW) {
                nw = maxW
                nh = nw / targetNormAspect
            }
            t = (cy - nh * 0.5f).coerceIn(0f, 1f - nh)
            b = t + nh
            if (anchorRight) {
                r = start.right
                l = (r - nw).coerceAtLeast(0f)
            } else {
                l = start.left
                r = (l + nw).coerceAtMost(1f)
            }
            return NormalizedRect(l, t, r, b).coerced(safeMin)
        }

        if (nw > maxW) {
            nw = maxW
            nh = nw / targetNormAspect
        }
        if (nh > maxH) {
            nh = maxH
            nw = nh * targetNormAspect
        }
        if (anchorRight) {
            r = start.right
            l = (r - nw).coerceAtLeast(0f)
        } else {
            l = start.left
            r = (l + nw).coerceAtMost(1f)
        }
        if (anchorBottom) {
            b = start.bottom
            t = (b - nh).coerceAtLeast(0f)
        } else {
            t = start.top
            b = (t + nh).coerceAtMost(1f)
        }
        return NormalizedRect(l, t, r, b).coerced(safeMin)
    }

    private fun Float.coerceAtInBounds(minV: Float, maxV: Float): Float = this.coerceIn(minV, maxV)

    fun moveCropRect(start: NormalizedRect, dx: Float, dy: Float): NormalizedRect {
        val w = start.width.coerceIn(0.05f, 1f)
        val h = start.height.coerceIn(0.05f, 1f)
        val l = (start.left + dx).coerceIn(0f, 1f - w)
        val t = (start.top + dy).coerceIn(0f, 1f - h)
        return NormalizedRect(l, t, l + w, t + h)
    }

    /**
     * Builds a 4x5 Android ColorMatrix float array (20 floats) combining:
     * enhance, exposure, contrast, saturation, warmth, and fade.
     */
    fun buildColorMatrixValues(adjustments: PhotoAdjustmentState): FloatArray {
        val effContrast = (adjustments.contrast + adjustments.enhance * 0.22f).coerceIn(-1f, 1.4f)
        val effSaturation = (adjustments.saturation + adjustments.enhance * 0.26f).coerceIn(-1f, 1.5f)
        val effExposure = (adjustments.exposure + adjustments.enhance * 0.06f).coerceIn(-1f, 1f)
        val warmth = adjustments.warmth.coerceIn(-1f, 1f)
        val fade = adjustments.fade.coerceIn(0f, 1f)

        // Start with contrast + exposure
        val contrastScale = if (effContrast >= 0f) {
            1f + effContrast * 0.85f
        } else {
            (1f + effContrast * 0.6f).coerceAtLeast(0.25f)
        }
        val exposureMul = 2f.pow(effExposure * 1.15f)
        val scale = contrastScale * exposureMul
        val contrastTranslate = 128f * (1f - contrastScale) * exposureMul

        // Saturation matrix (Rec. 709 luma weights)
        val sat = (1f + effSaturation).coerceAtLeast(0f)
        val invSat = 1f - sat
        val rWeight = 0.213f * invSat
        val gWeight = 0.715f * invSat
        val bWeight = 0.072f * invSat

        val sr = rWeight + sat
        val sg = gWeight
        val sb = bWeight

        val tr = rWeight
        val tg = gWeight + sat
        val tb = bWeight

        val ur = rWeight
        val ug = gWeight
        val ub = bWeight + sat

        // Warmth: shift red/blue balance & slight green shift
        val rGain = (1f + warmth * 0.18f).coerceAtLeast(0.6f)
        val gGain = (1f + warmth * 0.03f).coerceAtLeast(0.8f)
        val bGain = (1f - warmth * 0.18f).coerceAtLeast(0.6f)

        // Fade lifts blacks and slightly softens highlight peak
        val fadeCompress = 1f - fade * 0.16f
        val fadeLift = fade * 34f

        val m00 = sr * scale * rGain * fadeCompress
        val m01 = sg * scale * rGain * fadeCompress
        val m02 = sb * scale * rGain * fadeCompress
        val m04 = contrastTranslate * rGain * fadeCompress + fadeLift

        val m10 = tr * scale * gGain * fadeCompress
        val m11 = tg * scale * gGain * fadeCompress
        val m12 = tb * scale * gGain * fadeCompress
        val m14 = contrastTranslate * gGain * fadeCompress + fadeLift

        val m20 = ur * scale * bGain * fadeCompress
        val m21 = ug * scale * bGain * fadeCompress
        val m22 = ub * scale * bGain * fadeCompress
        val m24 = contrastTranslate * bGain * fadeCompress + fadeLift

        return floatArrayOf(
            m00, m01, m02, 0f, m04,
            m10, m11, m12, 0f, m14,
            m20, m21, m22, 0f, m24,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    /**
     * Builds a 256-entry tone curve LUT [0..255] for Highlights and Shadows.
     * Positive shadows lifts dark regions; negative shadows crushes blacks.
     * Positive highlights boosts bright regions; negative highlights recovers highlights.
     */
    fun buildToneLut(highlights: Float, shadows: Float): IntArray {
        val lut = IntArray(256)
        val s = shadows.coerceIn(-1f, 1f)
        val h = highlights.coerceIn(-1f, 1f)
        for (i in 0..255) {
            val x = i / 255f
            val shadowWeight = (1f - x) * (1f - x)
            val highlightWeight = x * x
            val delta = s * 0.36f * shadowWeight * (0.25f + 0.75f * x * 2f).coerceAtMost(1f) +
                h * 0.36f * highlightWeight * (0.25f + 0.75f * (1f - x) * 2f).coerceAtMost(1f)
            val y = (x + delta).coerceIn(0f, 1f)
            lut[i] = (y * 255f).roundToInt().coerceIn(0, 255)
        }
        return lut
    }

    fun computeArrowHeadPoints(
        tailX: Float,
        tailY: Float,
        tipX: Float,
        tipY: Float,
        headLength: Float,
        headAngleRadians: Double = Math.toRadians(30.0),
    ): Pair<NormalizedPoint, NormalizedPoint> {
        val dx = tipX - tailX
        val dy = tipY - tailY
        val len = sqrt(dx * dx + dy * dy)
        if (len < 1e-4f) {
            return NormalizedPoint(tipX, tipY) to NormalizedPoint(tipX, tipY)
        }
        val baseAngle = kotlin.math.atan2(dy.toDouble(), dx.toDouble())
        val a1 = baseAngle + PI - headAngleRadians
        val a2 = baseAngle + PI + headAngleRadians
        val p1 = NormalizedPoint(
            x = tipX + (headLength * cos(a1)).toFloat(),
            y = tipY + (headLength * sin(a1)).toFloat(),
        )
        val p2 = NormalizedPoint(
            x = tipX + (headLength * cos(a2)).toFloat(),
            y = tipY + (headLength * sin(a2)).toFloat(),
        )
        return p1 to p2
    }

    fun contrastForegroundFor(backgroundArgb: Int): Int {
        val r = (backgroundArgb ushr 16) and 0xFF
        val g = (backgroundArgb ushr 8) and 0xFF
        val b = backgroundArgb and 0xFF
        val luma = 0.299f * r + 0.587f * g + 0.114f * b
        return if (luma > 168f) 0xFF111318.toInt() else 0xFFFFFFFF.toInt()
    }

    fun activeUriCleanupFile(sourceCleanupFile: File?, editedFile: File?): File? {
        return editedFile ?: sourceCleanupFile
    }

    fun unusedSourceCleanupFile(sourceCleanupFile: File?, editedFile: File?): File? {
        return if (editedFile != null && sourceCleanupFile != null && sourceCleanupFile != editedFile) {
            sourceCleanupFile
        } else {
            null
        }
    }

    fun allCleanupFiles(cleanupFile: File?, sourceCleanupFile: File?, editedFile: File?): List<File> {
        return listOfNotNull(cleanupFile, sourceCleanupFile, editedFile).distinct()
    }
}
