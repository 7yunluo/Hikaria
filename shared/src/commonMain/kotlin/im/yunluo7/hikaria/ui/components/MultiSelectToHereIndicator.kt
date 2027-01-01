// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object MultiSelectToHereLayoutMetrics {
    /** Total height of the horizontal indicator line + centered pill strip. */
    val STRIP_HEIGHT_DP: Dp = 36.dp

    /** Vertical center of the strip (exact distance of the dashed line above strip bottom). */
    val LINE_CENTER_FROM_STRIP_BOTTOM_DP: Dp = 18.dp

    /** Extra bottom padding reserved on the message list while multi-select is active. */
    val LIST_EXTRA_BOTTOM_DP: Dp = 38.dp

    /** Android strip gap above MultiSelectBottomBar. */
    val ANDROID_STRIP_GAP_ABOVE_BAR_DP: Dp = 2.dp

    /** Desktop strip gap above settledListBottomPaddingDp. */
    val DESKTOP_STRIP_GAP_ABOVE_BAR_DP: Dp = 4.dp

    /** Android dashed line distance above MultiSelectBottomBar (excluding system insets). */
    val ANDROID_LINE_OFFSET_ABOVE_BAR_DP: Dp = ANDROID_STRIP_GAP_ABOVE_BAR_DP + LINE_CENTER_FROM_STRIP_BOTTOM_DP

    /** Desktop dashed line distance above settledListBottomPaddingDp. */
    val DESKTOP_LINE_OFFSET_ABOVE_BAR_DP: Dp = DESKTOP_STRIP_GAP_ABOVE_BAR_DP + LINE_CENTER_FROM_STRIP_BOTTOM_DP
}

/**
 * Shared horizontal dashed boundary line + centered action pill slot for "选到这里（xx 条）".
 *
 * The horizontal dashed line is drawn at the exact vertical center (`STRIP_HEIGHT_DP / 2`) so
 * the visual boundary matches [MultiSelectToHereLayoutMetrics]. Only [pillContent] intercepts
 * clicks; the left and right dashed wings do not consume pointer events.
 */
@Composable
fun MultiSelectToHereLineLayout(
    lineColor: Color,
    lineBackingColor: Color,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 14.dp,
    pillHorizontalGap: Dp = 10.dp,
    pillContent: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MultiSelectToHereLayoutMetrics.STRIP_HEIGHT_DP)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MultiSelectDashedLineWing(
            lineColor = lineColor,
            backingColor = lineBackingColor,
            fadeFromLeft = true,
            modifier = Modifier
                .weight(1f)
                .height(6.dp),
        )
        Spacer(modifier = Modifier.width(pillHorizontalGap))
        pillContent()
        Spacer(modifier = Modifier.width(pillHorizontalGap))
        MultiSelectDashedLineWing(
            lineColor = lineColor,
            backingColor = lineBackingColor,
            fadeFromLeft = false,
            modifier = Modifier
                .weight(1f)
                .height(6.dp),
        )
    }
}

@Composable
private fun MultiSelectDashedLineWing(
    lineColor: Color,
    backingColor: Color,
    fadeFromLeft: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        if (w <= 1f) return@Canvas
        val y = size.height * 0.5f
        val dashLen = 5.dp.toPx()
        val gapLen = 4.dp.toPx()
        val effect = PathEffect.dashPathEffect(floatArrayOf(dashLen, gapLen), phase = 0f)

        val outerAlpha = 0.14f
        val backingBrush = if (fadeFromLeft) {
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to backingColor.copy(alpha = backingColor.alpha * outerAlpha),
                    0.38f to backingColor,
                    1f to backingColor,
                ),
                startX = 0f,
                endX = w,
            )
        } else {
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to backingColor,
                    0.62f to backingColor,
                    1f to backingColor.copy(alpha = backingColor.alpha * outerAlpha),
                ),
                startX = 0f,
                endX = w,
            )
        }
        val lineBrush = if (fadeFromLeft) {
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to lineColor.copy(alpha = lineColor.alpha * outerAlpha),
                    0.38f to lineColor,
                    1f to lineColor,
                ),
                startX = 0f,
                endX = w,
            )
        } else {
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to lineColor,
                    0.62f to lineColor,
                    1f to lineColor.copy(alpha = lineColor.alpha * outerAlpha),
                ),
                startX = 0f,
                endX = w,
            )
        }

        val start = Offset(0f, y)
        val end = Offset(w, y)
        if (backingColor.alpha > 0f) {
            drawLine(
                brush = backingBrush,
                start = start,
                end = end,
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = effect,
            )
        }
        drawLine(
            brush = lineBrush,
            start = start,
            end = end,
            strokeWidth = 1.25.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = effect,
        )
    }
}

/**
 * Minimal downward-to-baseline selection glyph (↓ onto —) rendered identically across platforms.
 */
@Composable
fun MultiSelectToHereIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(13.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 1.55.dp.toPx()
        val cx = w * 0.5f

        // Vertical arrow stem
        drawLine(
            color = tint,
            start = Offset(cx, h * 0.12f),
            end = Offset(cx, h * 0.66f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        // Downward chevron
        val chevron = Path().apply {
            moveTo(w * 0.26f, h * 0.45f)
            lineTo(cx, h * 0.69f)
            lineTo(w * 0.74f, h * 0.45f)
        }
        drawPath(
            path = chevron,
            color = tint,
            style = Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
        // Bottom cutoff baseline
        drawLine(
            color = tint,
            start = Offset(w * 0.18f, h * 0.88f),
            end = Offset(w * 0.82f, h * 0.88f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}
