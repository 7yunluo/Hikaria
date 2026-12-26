// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ui.components.chatPhotoShape
import kotlin.math.roundToInt

const val DEFAULT_CHAT_MEDIA_PREVIEW_SCALE: Float = 1.0f
const val MIN_CHAT_MEDIA_PREVIEW_SCALE: Float = 0.50f
const val MAX_CHAT_MEDIA_PREVIEW_SCALE: Float = 1.50f
const val CHAT_MEDIA_PREVIEW_SCALE_STEP: Float = 0.05f
const val CHAT_MEDIA_PREVIEW_SCALE_STEPS: Int = 19

fun sanitizeChatMediaPreviewScale(scale: Float): Float =
    if (scale.isFinite()) {
        scale.coerceIn(MIN_CHAT_MEDIA_PREVIEW_SCALE, MAX_CHAT_MEDIA_PREVIEW_SCALE)
    } else {
        DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
    }

fun snapChatMediaPreviewScale(scale: Float): Float {
    if (!scale.isFinite()) return DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
    val snapped = (scale * 20f).roundToInt() / 20f
    return snapped.coerceIn(MIN_CHAT_MEDIA_PREVIEW_SCALE, MAX_CHAT_MEDIA_PREVIEW_SCALE)
}

fun formatChatMediaPreviewScalePercent(scale: Float): Int =
    (sanitizeChatMediaPreviewScale(scale) * 100f).roundToInt()

/**
 * Resolves pixel dimensions for a chat photo/sticker while preserving its aspect ratio
 * whenever available width or height constraints are tighter than the scaled target size.
 */
fun resolveConstrainedMediaSizePx(
    targetWidthPx: Int,
    targetHeightPx: Int,
    minWidthPx: Int,
    maxWidthPx: Int,
    minHeightPx: Int,
    maxHeightPx: Int,
): Pair<Int, Int> {
    val safeTargetW = targetWidthPx.coerceAtLeast(1)
    val safeTargetH = targetHeightPx.coerceAtLeast(1)
    val widthScale = if (maxWidthPx != Constraints.Infinity && maxWidthPx > 0 && safeTargetW > maxWidthPx) {
        maxWidthPx.toFloat() / safeTargetW.toFloat()
    } else {
        1f
    }
    val heightScale = if (maxHeightPx != Constraints.Infinity && maxHeightPx > 0 && safeTargetH > maxHeightPx) {
        maxHeightPx.toFloat() / safeTargetH.toFloat()
    } else {
        1f
    }
    val downscale = minOf(widthScale, heightScale)
    val scaledW = (safeTargetW * downscale).roundToInt().coerceAtLeast(1)
    val scaledH = (safeTargetH * downscale).roundToInt().coerceAtLeast(1)
    val effectiveMinW = minWidthPx.coerceAtMost(maxWidthPx)
    val effectiveMinH = minHeightPx.coerceAtMost(maxHeightPx)
    return scaledW.coerceIn(effectiveMinW, maxWidthPx) to scaledH.coerceIn(effectiveMinH, maxHeightPx)
}

/**
 * Sizes a chat photo or sticker to [targetWidthDp] × [targetHeightDp], scaling both edges down
 * proportionally if the parent bubble constraint is narrower so scaled-up media never distorts
 * or letterboxes on compact viewports.
 */
fun Modifier.chatMediaDisplaySize(
    targetWidthDp: Float,
    targetHeightDp: Float,
): Modifier = this.then(
    ChatMediaDisplaySizeElement(
        targetWidthDp = targetWidthDp,
        targetHeightDp = targetHeightDp,
    ),
)

private data class ChatMediaDisplaySizeElement(
    val targetWidthDp: Float,
    val targetHeightDp: Float,
) : ModifierNodeElement<ChatMediaDisplaySizeNode>() {

    override fun create(): ChatMediaDisplaySizeNode = ChatMediaDisplaySizeNode(
        targetWidthDp = targetWidthDp,
        targetHeightDp = targetHeightDp,
    )

    override fun update(node: ChatMediaDisplaySizeNode) {
        val changed = node.targetWidthDp != targetWidthDp || node.targetHeightDp != targetHeightDp
        node.targetWidthDp = targetWidthDp
        node.targetHeightDp = targetHeightDp
        if (changed) {
            node.invalidateMeasurement()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "chatMediaDisplaySize"
        properties["targetWidthDp"] = targetWidthDp
        properties["targetHeightDp"] = targetHeightDp
    }
}

private class ChatMediaDisplaySizeNode(
    var targetWidthDp: Float,
    var targetHeightDp: Float,
) : LayoutModifierNode, Modifier.Node() {

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val targetW = targetWidthDp.dp.roundToPx().coerceAtLeast(1)
        val targetH = targetHeightDp.dp.roundToPx().coerceAtLeast(1)
        val (w, h) = resolveConstrainedMediaSizePx(
            targetWidthPx = targetW,
            targetHeightPx = targetH,
            minWidthPx = constraints.minWidth,
            maxWidthPx = constraints.maxWidth,
            minHeightPx = constraints.minHeight,
            maxHeightPx = constraints.maxHeight,
        )
        val placeable = measurable.measure(Constraints.fixed(w, h))
        return layout(placeable.width, placeable.height) {
            placeable.placeRelative(0, 0)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = targetWidthDp.dp.roundToPx().coerceAtLeast(1)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = targetWidthDp.dp.roundToPx().coerceAtLeast(1)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = targetHeightDp.dp.roundToPx().coerceAtLeast(1)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = targetHeightDp.dp.roundToPx().coerceAtLeast(1)
}

/**
 * Compact live preview stage rendered inside Chat Settings showing a sample incoming photo and
 * a sample outgoing sticker scaling proportionally with [previewScale] inside a fixed-height
 * container so dragging the slider never shifts layout vertically.
 */
@Composable
fun ChatMediaPreviewSampleContent(
    previewScale: Float,
    showMessageSeconds: Boolean,
    isDark: Boolean,
    basePhotoWidthDp: Float = 104f,
    basePhotoHeightDp: Float = 78f,
    baseStickerSizeDp: Float = 64f,
    modifier: Modifier = Modifier,
) {
    val scale = sanitizeChatMediaPreviewScale(previewScale)
    val photoW = basePhotoWidthDp * scale
    val photoH = basePhotoHeightDp * scale
    val stickerSize = baseStickerSizeDp * scale
    val photoShape = remember {
        chatPhotoShape(isSelf = false, isTopNear = false, isBottomNear = false)
    }
    val photoBorderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
    val timestampText = if (showMessageSeconds) "17:22:33" else "17:22"
    val stickerTimestampText = if (showMessageSeconds) "17:22:34" else "17:22"

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(
            modifier = Modifier
                .size(photoW.dp, photoH.dp)
                .clip(photoShape)
                .border(0.6.dp, photoBorderColor, photoShape),
        ) {
            SampleLandscapePhotoCanvas(
                isDark = isDark,
                modifier = Modifier.fillMaxSize(),
            )
            if (photoW >= 68f) {
                SamplePreviewPill(
                    text = "图片",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 5.dp, top = 5.dp),
                )
            }
            if (photoW >= 78f) {
                SamplePreviewPill(
                    text = timestampText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 5.dp, bottom = 5.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .size(stickerSize.dp)
                .clip(RoundedCornerShape(10.dp)),
        ) {
            SampleStickerCanvas(
                isDark = isDark,
                modifier = Modifier.fillMaxSize(),
            )
            if (stickerSize >= 56f) {
                SamplePreviewPill(
                    text = stickerTimestampText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SamplePreviewPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
    ) {
        BasicText(
            text = text,
            maxLines = 1,
            style = TextStyle(
                color = Color.White,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun SampleLandscapePhotoCanvas(
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val skyColors = if (isDark) {
            listOf(Color(0xFF1F3557), Color(0xFF426796), Color(0xFF8AA8C7))
        } else {
            listOf(Color(0xFF5FA8F5), Color(0xFF9CD0FF), Color(0xFFF6DEC2))
        }
        drawRect(brush = Brush.verticalGradient(colors = skyColors))

        val sunCenter = Offset(w * 0.72f, h * 0.28f)
        val sunRadius = minOf(w, h) * 0.14f
        drawCircle(
            color = Color(0xFFFFE7A8).copy(alpha = if (isDark) 0.28f else 0.45f),
            radius = sunRadius * 1.9f,
            center = sunCenter,
        )
        drawCircle(
            color = if (isDark) Color(0xFFFFE29A) else Color(0xFFFFF5CC),
            radius = sunRadius,
            center = sunCenter,
        )

        val cloudColor = Color.White.copy(alpha = if (isDark) 0.22f else 0.58f)
        drawRoundRect(
            color = cloudColor,
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.28f, h * 0.11f),
            cornerRadius = CornerRadius(h * 0.06f, h * 0.06f),
        )

        val farHill = Path().apply {
            moveTo(0f, h * 0.72f)
            lineTo(w * 0.28f, h * 0.48f)
            lineTo(w * 0.56f, h * 0.67f)
            lineTo(w * 0.80f, h * 0.52f)
            lineTo(w, h * 0.68f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = farHill,
            color = if (isDark) Color(0xFF2B4666) else Color(0xFF5C8DC4),
        )

        val nearHill = Path().apply {
            moveTo(0f, h * 0.84f)
            lineTo(w * 0.34f, h * 0.64f)
            lineTo(w * 0.68f, h * 0.82f)
            lineTo(w, h * 0.72f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = nearHill,
            color = if (isDark) Color(0xFF1A2D45) else Color(0xFF396596),
        )
    }
}

@Composable
private fun SampleStickerCanvas(
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.50f
        val cy = h * 0.53f
        val r = minOf(w, h) * 0.38f
        val outlineColor = if (isDark) Color(0xFF4F3824) else Color(0xFF6B4B2A)
        val strokeW = (minOf(w, h) * 0.036f).coerceAtLeast(1.2f)

        val leftEar = Path().apply {
            moveTo(cx - r * 0.72f, cy - r * 0.36f)
            lineTo(cx - r * 0.78f, cy - r * 1.06f)
            lineTo(cx - r * 0.18f, cy - r * 0.74f)
            close()
        }
        val rightEar = Path().apply {
            moveTo(cx + r * 0.72f, cy - r * 0.36f)
            lineTo(cx + r * 0.78f, cy - r * 1.06f)
            lineTo(cx + r * 0.18f, cy - r * 0.74f)
            close()
        }
        val bodyBrush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF0B8), Color(0xFFFFD36B)),
            center = Offset(cx - r * 0.18f, cy - r * 0.22f),
            radius = r * 1.35f,
        )
        drawPath(leftEar, brush = bodyBrush)
        drawPath(rightEar, brush = bodyBrush)
        drawPath(leftEar, color = outlineColor, style = Stroke(width = strokeW))
        drawPath(rightEar, color = outlineColor, style = Stroke(width = strokeW))

        val earInner = Color(0xFFFF9DB0)
        drawCircle(earInner, radius = r * 0.15f, center = Offset(cx - r * 0.54f, cy - r * 0.72f))
        drawCircle(earInner, radius = r * 0.15f, center = Offset(cx + r * 0.54f, cy - r * 0.72f))

        drawCircle(brush = bodyBrush, radius = r, center = Offset(cx, cy))
        drawCircle(color = outlineColor, radius = r, center = Offset(cx, cy), style = Stroke(width = strokeW))

        val cheekColor = Color(0xFFFF889E).copy(alpha = 0.55f)
        drawOval(
            color = cheekColor,
            topLeft = Offset(cx - r * 0.74f, cy + r * 0.04f),
            size = Size(r * 0.32f, r * 0.20f),
        )
        drawOval(
            color = cheekColor,
            topLeft = Offset(cx + r * 0.42f, cy + r * 0.04f),
            size = Size(r * 0.32f, r * 0.20f),
        )

        val eyeR = r * 0.11f
        drawCircle(outlineColor, radius = eyeR, center = Offset(cx - r * 0.34f, cy - r * 0.10f))
        drawCircle(outlineColor, radius = eyeR, center = Offset(cx + r * 0.34f, cy - r * 0.10f))
        drawCircle(Color.White, radius = eyeR * 0.36f, center = Offset(cx - r * 0.37f, cy - r * 0.14f))
        drawCircle(Color.White, radius = eyeR * 0.36f, center = Offset(cx + r * 0.31f, cy - r * 0.14f))

        val smile = Path().apply {
            moveTo(cx - r * 0.20f, cy + r * 0.16f)
            quadraticTo(cx, cy + r * 0.38f, cx + r * 0.20f, cy + r * 0.16f)
        }
        drawPath(
            path = smile,
            color = outlineColor,
            style = Stroke(width = strokeW, cap = StrokeCap.Round),
        )

        val starCx = w * 0.86f
        val starCy = h * 0.18f
        val starR = minOf(w, h) * 0.085f
        val starColor = Color(0xFFFFD84D)
        drawLine(
            color = starColor,
            start = Offset(starCx - starR, starCy),
            end = Offset(starCx + starR, starCy),
            strokeWidth = strokeW,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = starColor,
            start = Offset(starCx, starCy - starR),
            end = Offset(starCx, starCy + starR),
            strokeWidth = strokeW,
            cap = StrokeCap.Round,
        )
    }
}
