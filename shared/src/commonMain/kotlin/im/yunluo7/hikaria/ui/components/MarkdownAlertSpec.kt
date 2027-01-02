// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.protocol.MarkdownAlertKind
import kotlin.math.max

private val AlertCardShape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 9.dp, bottomEnd = 9.dp)
private val DetailsCardShape = RoundedCornerShape(9.dp)

@Immutable
data class MarkdownAlertVisualStyle(
    val accent: Color,
    val background: Color,
    val border: Color,
    val label: String,
)

fun resolveMarkdownAlertVisualStyle(
    kind: MarkdownAlertKind,
    isDarkSurface: Boolean,
): MarkdownAlertVisualStyle {
    val accent = when (kind) {
        MarkdownAlertKind.NOTE -> if (isDarkSurface) Color(0xFF58A6FF) else Color(0xFF0969DA)
        MarkdownAlertKind.TIP -> if (isDarkSurface) Color(0xFF3FB950) else Color(0xFF1A7F37)
        MarkdownAlertKind.IMPORTANT -> if (isDarkSurface) Color(0xFFA371F7) else Color(0xFF8250DF)
        MarkdownAlertKind.WARNING -> if (isDarkSurface) Color(0xFFD29922) else Color(0xFF9A6700)
        MarkdownAlertKind.CAUTION -> if (isDarkSurface) Color(0xFFF85149) else Color(0xFFCF222E)
    }
    return MarkdownAlertVisualStyle(
        accent = accent,
        background = accent.copy(alpha = if (isDarkSurface) 0.11f else 0.075f),
        border = accent.copy(alpha = if (isDarkSurface) 0.28f else 0.22f),
        label = kind.displayLabel,
    )
}

@Composable
fun MarkdownAlertCard(
    kind: MarkdownAlertKind,
    textColor: Color,
    baseFontSizeSp: Float,
    appFontFamily: FontFamily = FontFamily.Default,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val isDarkSurface = textColor.luminance() > 0.5f
    val visual = resolveMarkdownAlertVisualStyle(kind = kind, isDarkSurface = isDarkSurface)

    Column(
        modifier = modifier
            .widthIn(min = 104.dp)
            .clip(AlertCardShape)
            .background(visual.background)
            .border(0.75.dp, visual.border, AlertCardShape)
            .drawBehind {
                drawRect(
                    color = visual.accent,
                    topLeft = Offset.Zero,
                    size = Size(3.5.dp.toPx(), size.height),
                )
            }
            .padding(start = 13.dp, end = 11.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MarkdownAlertIcon(
                kind = kind,
                color = visual.accent,
                modifier = Modifier.size(15.dp),
            )
            BasicText(
                text = visual.label,
                style = TextStyle(
                    color = visual.accent,
                    fontSize = (baseFontSizeSp * 0.90f).sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFontFamily,
                ),
            )
        }
        content()
    }
}

@Composable
fun MarkdownAlertIcon(
    kind: MarkdownAlertKind,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val iconSizePx = minOf(size.width, size.height)
        if (iconSizePx <= 0f) return@Canvas
        drawMarkdownAlertIcon(
            kind = kind,
            color = color,
            topLeft = Offset(
                x = (size.width - iconSizePx) * 0.5f,
                y = (size.height - iconSizePx) * 0.5f,
            ),
            iconSizePx = iconSizePx,
        )
    }
}

/**
 * Draws a vector alert icon directly on a [DrawScope] so sent [MarkdownAlertCard]s
 * and live composer Canvas decorations share pixel-identical iconography.
 */
fun DrawScope.drawMarkdownAlertIcon(
    kind: MarkdownAlertKind,
    color: Color,
    topLeft: Offset,
    iconSizePx: Float,
) {
    if (iconSizePx <= 0f) return
    translate(left = topLeft.x, top = topLeft.y) {
        val w = iconSizePx
        val h = iconSizePx
        val strokeW = (1.4.dp.toPx() * (iconSizePx / 15.dp.toPx())).coerceIn(1.dp.toPx(), 2.2.dp.toPx())
        val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            MarkdownAlertKind.NOTE -> {
                val r = (minOf(w, h) - strokeW) / 2f
                drawCircle(color = color, radius = r, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawCircle(color = color, radius = w * 0.07f, center = Offset(w * 0.5f, h * 0.30f))
                drawLine(color = color, start = Offset(w * 0.5f, h * 0.45f), end = Offset(w * 0.5f, h * 0.72f), strokeWidth = strokeW, cap = StrokeCap.Round)
            }

            MarkdownAlertKind.TIP -> {
                drawCircle(color = color, radius = w * 0.28f, center = Offset(w * 0.5f, h * 0.38f), style = stroke)
                drawLine(color = color, start = Offset(w * 0.37f, h * 0.76f), end = Offset(w * 0.63f, h * 0.76f), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(color = color, start = Offset(w * 0.41f, h * 0.90f), end = Offset(w * 0.59f, h * 0.90f), strokeWidth = strokeW, cap = StrokeCap.Round)
            }

            MarkdownAlertKind.IMPORTANT -> {
                val path = Path().apply {
                    moveTo(w * 0.16f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.72f)
                    lineTo(w * 0.52f, h * 0.72f)
                    lineTo(w * 0.30f, h * 0.88f)
                    lineTo(w * 0.30f, h * 0.72f)
                    lineTo(w * 0.16f, h * 0.72f)
                    close()
                }
                drawPath(path = path, color = color, style = stroke)
                drawLine(color = color, start = Offset(w * 0.5f, h * 0.30f), end = Offset(w * 0.5f, h * 0.49f), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawCircle(color = color, radius = w * 0.065f, center = Offset(w * 0.5f, h * 0.60f))
            }

            MarkdownAlertKind.WARNING -> {
                val path = Path().apply {
                    moveTo(w * 0.5f, h * 0.12f)
                    lineTo(w * 0.90f, h * 0.86f)
                    lineTo(w * 0.10f, h * 0.86f)
                    close()
                }
                drawPath(path = path, color = color, style = stroke)
                drawLine(color = color, start = Offset(w * 0.5f, h * 0.38f), end = Offset(w * 0.5f, h * 0.61f), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawCircle(color = color, radius = w * 0.065f, center = Offset(w * 0.5f, h * 0.74f))
            }

            MarkdownAlertKind.CAUTION -> {
                val c = 0.28f
                val path = Path().apply {
                    moveTo(w * c, h * 0.10f)
                    lineTo(w * (1f - c), h * 0.10f)
                    lineTo(w * 0.90f, h * c)
                    lineTo(w * 0.90f, h * (1f - c))
                    lineTo(w * (1f - c), h * 0.90f)
                    lineTo(w * c, h * 0.90f)
                    lineTo(w * 0.10f, h * (1f - c))
                    lineTo(w * 0.10f, h * c)
                    close()
                }
                drawPath(path = path, color = color, style = stroke)
                drawLine(color = color, start = Offset(w * 0.5f, h * 0.30f), end = Offset(w * 0.5f, h * 0.57f), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawCircle(color = color, radius = w * 0.065f, center = Offset(w * 0.5f, h * 0.71f))
            }
        }
    }
}

@Composable
fun MarkdownDetailsCard(
    expanded: Boolean,
    interactive: Boolean,
    textColor: Color,
    onToggle: () -> Unit,
    summaryContent: @Composable () -> Unit,
    bodyContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDarkSurface = textColor.luminance() > 0.5f
    val cardBg = textColor.copy(alpha = if (isDarkSurface) 0.045f else 0.03f)
    val headerBg = textColor.copy(alpha = if (isDarkSurface) 0.06f else 0.045f)
    val borderColor = textColor.copy(alpha = 0.14f)
    val headerHeightRef = remember { intArrayOf(0) }

    Layout(
        modifier = modifier
            .widthIn(min = 108.dp)
            .clip(DetailsCardShape)
            .background(cardBg)
            .drawBehind {
                val h = headerHeightRef[0].toFloat()
                if (h > 0f) {
                    drawRect(
                        color = headerBg,
                        topLeft = Offset.Zero,
                        size = Size(size.width, h),
                    )
                    if (expanded) {
                        drawRect(
                            color = borderColor,
                            topLeft = Offset(0f, h),
                            size = Size(size.width, 0.75.dp.toPx()),
                        )
                    }
                }
            }
            .border(0.75.dp, borderColor, DetailsCardShape),
        content = {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(modifier = Modifier.size(10.dp)) {
                    val path = Path().apply {
                        if (expanded) {
                            moveTo(size.width * 0.15f, size.height * 0.30f)
                            lineTo(size.width * 0.85f, size.height * 0.30f)
                            lineTo(size.width * 0.50f, size.height * 0.78f)
                        } else {
                            moveTo(size.width * 0.30f, size.height * 0.15f)
                            lineTo(size.width * 0.78f, size.height * 0.50f)
                            lineTo(size.width * 0.30f, size.height * 0.85f)
                        }
                        close()
                    }
                    drawPath(path = path, color = textColor.copy(alpha = 0.72f))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f, fill = false)) {
                    summaryContent()
                }
            }
            Box(
                modifier = Modifier.then(if (interactive) Modifier.clickable(onClick = onToggle) else Modifier),
            )
            if (expanded) {
                Box(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                ) {
                    bodyContent()
                }
            } else {
                Box(Modifier)
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val headerP = measurables[0].measure(loose)
        val bodyP = measurables[2].measure(loose)
        val cardW = max(headerP.width, if (expanded) bodyP.width else 0)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val hitP = measurables[1].measure(Constraints.fixed(cardW, headerP.height))
        val dividerPx = if (expanded) 0.75.dp.roundToPx().coerceAtLeast(1) else 0
        val totalH = (headerP.height + if (expanded) dividerPx + bodyP.height else 0)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        headerHeightRef[0] = headerP.height
        layout(cardW, totalH) {
            hitP.placeRelative(0, 0)
            headerP.placeRelative(0, 0)
            if (expanded) {
                bodyP.placeRelative(0, headerP.height + dividerPx)
            }
        }
    }
}
