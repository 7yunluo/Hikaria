// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.protocol.ChatQuoteFormatter
import kotlin.math.ceil
import kotlin.math.roundToInt

val QuoteBubbleGradientStart = Color(0xFF352D42)
val QuoteBubbleGradientMid = Color(0xFF2E2739)
val QuoteBubbleGradientEnd = Color(0xFF251E2E)
val QuoteBodyTextColor = Color(0xFFFFFFFF)
val QuoteMentionLinkColor = Color(0xFF7BB8FF)
val QuoteReplySurfaceColor = Color(0x16FFFFFF)
val QuoteReplyBodyColor = Color(0xCCFFFFFF)

val QuoteAvatarSize = 44.dp
val QuoteAvatarTopOffset = 4.dp
val QuoteAvatarBubbleGap = 10.dp
val QuoteBubbleCornerRadius = 22.dp
val QuoteBubbleMinWidth = 64.dp
val QuoteBubbleMaxWidth = 280.dp
val QuoteMarkdownBubbleMaxWidth = 320.dp
val QuoteMarkdownWideBubbleMaxWidth = 360.dp
val QuoteBubbleHorizontalPadding = 16.dp
val QuoteBubbleVerticalPaddingFirst = 11.dp
val QuoteBubbleVerticalPaddingContinuation = 10.dp
val QuoteSameSenderBubbleGap = 4.dp
val QuoteSenderGroupGap = 10.dp

const val QuoteNameFontSizeSp = 15f
const val QuoteBodyFontSizeSp = 16f
const val QuoteBodyLineHeightSp = 22f

val QuoteExportOuterPaddingDp = 6.dp

private val CheckerboardDarkA = Color(0xFF20222A)
private val CheckerboardDarkB = Color(0xFF2A2D37)
private val CheckerboardLightA = Color(0xFFF0F2F6)
private val CheckerboardLightB = Color(0xFFE1E5ED)

fun resolveQuoteSenderNameColor(
    senderId: Long,
    displayName: String,
    preferredColor: Color? = null,
): Color {
    if (preferredColor != null && preferredColor.luminance() >= 0.22f) {
        return preferredColor
    }
    return chatSenderNameColor(
        senderId = ChatQuoteFormatter.resolveSenderColorSeed(senderId, displayName),
        isDark = true,
    )
}

val QuoteIcon: ImageVector by lazy {
    ImageVector.Builder("QuoteIcon", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.White)) {
            // Left opening quotation mark
            moveTo(9.4f, 6.2f)
            curveTo(6.1f, 7.2f, 4.1f, 9.7f, 4.1f, 13.4f)
            verticalLineTo(17.4f)
            curveTo(4.1f, 18.1f, 4.7f, 18.7f, 5.4f, 18.7f)
            horizontalLineTo(9.1f)
            curveTo(9.8f, 18.7f, 10.4f, 18.1f, 10.4f, 17.4f)
            verticalLineTo(13.2f)
            curveTo(10.4f, 12.5f, 9.8f, 11.9f, 9.1f, 11.9f)
            horizontalLineTo(7.1f)
            curveTo(7.3f, 10.2f, 8.2f, 9.0f, 9.9f, 8.3f)
            curveTo(10.4f, 8.1f, 10.6f, 7.5f, 10.4f, 6.9f)
            curveTo(10.2f, 6.4f, 9.9f, 6.0f, 9.4f, 6.2f)
            close()
            // Right opening quotation mark
            moveTo(18.4f, 6.2f)
            curveTo(15.1f, 7.2f, 13.1f, 9.7f, 13.1f, 13.4f)
            verticalLineTo(17.4f)
            curveTo(13.1f, 18.1f, 13.7f, 18.7f, 14.4f, 18.7f)
            horizontalLineTo(18.1f)
            curveTo(18.8f, 18.7f, 19.4f, 18.1f, 19.4f, 17.4f)
            verticalLineTo(13.2f)
            curveTo(19.4f, 12.5f, 18.8f, 11.9f, 18.1f, 11.9f)
            horizontalLineTo(16.1f)
            curveTo(16.3f, 10.2f, 17.2f, 9.0f, 18.9f, 8.3f)
            curveTo(19.4f, 8.1f, 19.6f, 7.5f, 19.4f, 6.9f)
            curveTo(19.2f, 6.4f, 18.9f, 6.0f, 18.4f, 6.2f)
            close()
        }
    }.build()
}

val AiSparkleIcon: ImageVector by lazy {
    ImageVector.Builder("AiSparkleIcon", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.White)) {
            // Primary 4-point star
            moveTo(11f, 2.8f)
            curveTo(11.3f, 7.6f, 13.4f, 9.7f, 18.2f, 10f)
            curveTo(13.4f, 10.3f, 11.3f, 12.4f, 11f, 17.2f)
            curveTo(10.7f, 12.4f, 8.6f, 10.3f, 3.8f, 10f)
            curveTo(8.6f, 9.7f, 10.7f, 7.6f, 11f, 2.8f)
            close()
            // Secondary accent sparkle (bottom-right)
            moveTo(17.8f, 14.5f)
            curveTo(18f, 16.5f, 18.9f, 17.4f, 20.9f, 17.6f)
            curveTo(18.9f, 17.8f, 18f, 18.7f, 17.8f, 20.7f)
            curveTo(17.6f, 18.7f, 16.7f, 17.8f, 14.7f, 17.6f)
            curveTo(16.7f, 17.4f, 17.6f, 16.5f, 17.8f, 14.5f)
            close()
        }
    }.build()
}

fun DrawScope.drawTransparencyCheckerboard(
    isDark: Boolean,
    tileSizeDp: Dp = 10.dp,
) {
    val tilePx = tileSizeDp.toPx().coerceAtLeast(2f)
    val colorA = if (isDark) CheckerboardDarkA else CheckerboardLightA
    val colorB = if (isDark) CheckerboardDarkB else CheckerboardLightB
    drawRect(color = colorA)
    val cols = ceil(size.width / tilePx).toInt()
    val rows = ceil(size.height / tilePx).toInt()
    for (row in 0 until rows) {
        val top = row * tilePx
        val h = (size.height - top).coerceAtMost(tilePx)
        val startCol = row and 1
        var col = startCol
        while (col < cols) {
            val left = col * tilePx
            val w = (size.width - left).coerceAtMost(tilePx)
            drawRect(
                color = colorB,
                topLeft = Offset(left, top),
                size = Size(w, h),
            )
            col += 2
        }
    }
}

@Composable
fun QuoteScaledCaptureContainer(
    captureScale: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (captureScale <= 1.01f) {
        Box(modifier = modifier) {
            content()
        }
        return
    }
    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density * captureScale,
        fontScale = 1f,
    )
    Layout(
        modifier = modifier,
        content = {
            CompositionLocalProvider(LocalDensity provides scaledDensity) {
                content()
            }
        },
    ) { measurables, constraints ->
        val childMaxWidth = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth * captureScale).roundToInt().coerceAtLeast(1)
        } else {
            Constraints.Infinity
        }
        val childConstraints = Constraints(
            minWidth = 0,
            maxWidth = childMaxWidth,
            minHeight = 0,
            maxHeight = Constraints.Infinity,
        )
        val placeables = measurables.map { it.measure(childConstraints) }
        val maxChildW = placeables.maxOfOrNull { it.width } ?: 0
        val maxChildH = placeables.maxOfOrNull { it.height } ?: 0
        val outW = (maxChildW / captureScale).roundToInt().coerceAtLeast(1)
        val outH = (maxChildH / captureScale).roundToInt().coerceAtLeast(1)
        val invScale = 1f / captureScale
        layout(outW, outH) {
            placeables.forEach { placeable ->
                placeable.placeWithLayer(0, 0) {
                    scaleX = invScale
                    scaleY = invScale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}
