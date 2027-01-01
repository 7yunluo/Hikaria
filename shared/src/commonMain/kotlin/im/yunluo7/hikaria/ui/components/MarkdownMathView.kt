// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.protocol.MarkdownTexAccent
import im.yunluo7.hikaria.protocol.MarkdownTexFontStyle
import im.yunluo7.hikaria.protocol.MarkdownTexMatrixAlignment
import im.yunluo7.hikaria.protocol.MarkdownTexNode
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private val MathPillShape = RoundedCornerShape(6.dp)

private val BIG_SUM_SYMBOLS = hashSetOf("∑", "∏", "∐", "⋃", "⋂", "⨆", "⋁", "⋀", "⨁", "⨂", "⨀")
private val BIG_INTEGRAL_SYMBOLS = hashSetOf("∫", "∬", "∭", "∮")

fun parseTexCssColor(raw: String): Color? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    if (clean.startsWith('#')) {
        val hex = clean.substring(1)
        return when (hex.length) {
            3 -> {
                val r = hex[0].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                val g = hex[1].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                val b = hex[2].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                Color(r, g, b)
            }
            4 -> {
                val r = hex[0].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                val g = hex[1].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                val b = hex[2].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                val a = hex[3].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                Color(r, g, b, a)
            }
            6 -> {
                val rgb = hex.toLongOrNull(16) ?: return null
                Color(0xFF000000L or rgb)
            }
            8 -> {
                // CSS #RRGGBBAA -> ARGB
                val rrggbbaa = hex.toLongOrNull(16) ?: return null
                val rgb = (rrggbbaa ushr 8) and 0xFFFFFFL
                val alpha = rrggbbaa and 0xFFL
                Color((alpha shl 24) or rgb)
            }
            else -> null
        }
    }
    return when (clean.lowercase(Locale.ROOT)) {
        "red" -> Color(0xFFD32F2F)
        "green" -> Color(0xFF2E7D32)
        "blue" -> Color(0xFF1976D2)
        "orange" -> Color(0xFFEF6C00)
        "purple" -> Color(0xFF7B1FA2)
        "gray", "grey" -> Color(0xFF757575)
        "black" -> Color(0xFF000000)
        "white" -> Color(0xFFFFFFFF)
        "yellow" -> Color(0xFFF9A825)
        "cyan" -> Color(0xFF0097A7)
        "magenta" -> Color(0xFFC2185B)
        "pink" -> Color(0xFFE91E63)
        "brown" -> Color(0xFF5D4037)
        "teal" -> Color(0xFF00796B)
        "navy" -> Color(0xFF1A237E)
        else -> null
    }
}

private fun AnnotatedString.Builder.appendMathFormattedText(
    text: String,
    italicizeAsciiVars: Boolean,
) {
    if (!italicizeAsciiVars || text.isEmpty()) {
        append(text)
        return
    }
    var i = 0
    val len = text.length
    while (i < len) {
        val ch = text[i]
        if (ch in 'a'..'z' || ch in 'A'..'Z') {
            val start = i
            while (i < len && (text[i] in 'a'..'z' || text[i] in 'A'..'Z')) i++
            withStyle(SpanStyle(fontStyle = FontStyle.Italic, fontFamily = FontFamily.Serif)) {
                append(text, start, i)
            }
        } else {
            val start = i
            while (i < len && text[i] !in 'a'..'z' && text[i] !in 'A'..'Z') i++
            append(text, start, i)
        }
    }
}

fun AnnotatedString.Builder.appendTexNodesToAnnotatedString(
    nodes: List<MarkdownTexNode>,
    defaultColor: Color,
    baseFontSizeSp: Float,
    italicizeVars: Boolean = true,
) {
    nodes.forEach { node ->
        when (node) {
            is MarkdownTexNode.Text -> {
                appendMathFormattedText(node.text, italicizeAsciiVars = italicizeVars)
            }

            is MarkdownTexNode.Styled -> {
                val fg = node.textColor?.let(::parseTexCssColor)
                val bg = node.backgroundColor?.let(::parseTexCssColor)
                val isBadgeOrColored = fg != null || bg != null
                val resolvedFamily = when (node.fontStyle) {
                    MarkdownTexFontStyle.MONOSPACE -> FontFamily.Monospace
                    MarkdownTexFontStyle.SANS -> FontFamily.SansSerif
                    MarkdownTexFontStyle.UPRIGHT -> FontFamily.Default
                    MarkdownTexFontStyle.DEFAULT -> null
                }
                val style = SpanStyle(
                    color = fg ?: Color.Unspecified,
                    background = bg ?: Color.Unspecified,
                    fontWeight = if (node.bold) FontWeight.Bold else null,
                    fontStyle = when {
                        node.italic -> FontStyle.Italic
                        node.fontStyle != MarkdownTexFontStyle.DEFAULT -> FontStyle.Normal
                        else -> null
                    },
                    textDecoration = if (node.underline) TextDecoration.Underline else null,
                    fontSize = node.sizeScale?.let { (baseFontSizeSp * it).sp } ?: TextUnit.Unspecified,
                    fontFamily = resolvedFamily,
                )
                val effectiveSize = node.sizeScale?.let { baseFontSizeSp * it } ?: baseFontSizeSp
                val childItalicize = italicizeVars &&
                    !isBadgeOrColored &&
                    !node.bold &&
                    node.fontStyle == MarkdownTexFontStyle.DEFAULT
                withStyle(style) {
                    appendTexNodesToAnnotatedString(
                        nodes = node.children,
                        defaultColor = fg ?: defaultColor,
                        baseFontSizeSp = effectiveSize,
                        italicizeVars = childItalicize,
                    )
                }
            }

            is MarkdownTexNode.Fraction -> {
                if (!node.showBar) {
                    append(node.openDelimiter.ifEmpty { "(" })
                    appendTexNodesToAnnotatedString(node.numerator, defaultColor, baseFontSizeSp * 0.92f, italicizeVars)
                    append(", ")
                    appendTexNodesToAnnotatedString(node.denominator, defaultColor, baseFontSizeSp * 0.92f, italicizeVars)
                    append(node.closeDelimiter.ifEmpty { ")" })
                } else {
                    val numPlain = MessageMarkdownParser.texNodesToPlainText(node.numerator).trim()
                    val denPlain = MessageMarkdownParser.texNodesToPlainText(node.denominator).trim()
                    val wrapNum = numPlain.contains(' ') || numPlain.contains('+') || numPlain.contains('-')
                    val wrapDen = denPlain.contains(' ') || denPlain.contains('+') || denPlain.contains('-')
                    if (wrapNum) append('(')
                    appendTexNodesToAnnotatedString(node.numerator, defaultColor, baseFontSizeSp * 0.92f, italicizeVars)
                    if (wrapNum) append(')')
                    append('⁄')
                    if (wrapDen) append('(')
                    appendTexNodesToAnnotatedString(node.denominator, defaultColor, baseFontSizeSp * 0.92f, italicizeVars)
                    if (wrapDen) append(')')
                }
            }

            is MarkdownTexNode.Radical -> {
                node.index?.takeIf { it.isNotEmpty() }?.let { idx ->
                    withStyle(
                        SpanStyle(
                            fontSize = (baseFontSizeSp * 0.68f).sp,
                            baselineShift = BaselineShift(0.35f),
                        ),
                    ) {
                        appendTexNodesToAnnotatedString(idx, defaultColor, baseFontSizeSp * 0.68f, italicizeVars)
                    }
                }
                append("√(")
                appendTexNodesToAnnotatedString(node.radicand, defaultColor, baseFontSizeSp, italicizeVars)
                append(')')
            }

            is MarkdownTexNode.Script -> {
                appendTexNodesToAnnotatedString(node.base, defaultColor, baseFontSizeSp, italicizeVars)
                node.subscript?.takeIf { it.isNotEmpty() }?.let { sub ->
                    withStyle(
                        SpanStyle(
                            fontSize = (baseFontSizeSp * 0.72f).sp,
                            baselineShift = BaselineShift(-0.22f),
                        ),
                    ) {
                        appendTexNodesToAnnotatedString(sub, defaultColor, baseFontSizeSp * 0.72f, italicizeVars)
                    }
                }
                node.superscript?.takeIf { it.isNotEmpty() }?.let { sup ->
                    withStyle(
                        SpanStyle(
                            fontSize = (baseFontSizeSp * 0.72f).sp,
                            baselineShift = BaselineShift(0.32f),
                        ),
                    ) {
                        appendTexNodesToAnnotatedString(sup, defaultColor, baseFontSizeSp * 0.72f, italicizeVars)
                    }
                }
            }

            is MarkdownTexNode.Accent -> {
                val bodyPlain = MessageMarkdownParser.texNodesToPlainText(node.body)
                val combiningChar: Char? = if (bodyPlain.length == 1) {
                    when (node.accent) {
                        MarkdownTexAccent.HAT, MarkdownTexAccent.WIDEHAT -> '\u0302'
                        MarkdownTexAccent.BAR, MarkdownTexAccent.OVERLINE -> '\u0304'
                        MarkdownTexAccent.VEC, MarkdownTexAccent.OVER_RIGHT_ARROW -> '\u20D7'
                        MarkdownTexAccent.TILDE, MarkdownTexAccent.WIDETILDE -> '\u0303'
                        MarkdownTexAccent.DOT -> '\u0307'
                        MarkdownTexAccent.DDOT -> '\u0308'
                        else -> null
                    }
                } else {
                    null
                }
                when (node.accent) {
                    MarkdownTexAccent.UNDERLINE -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                        appendTexNodesToAnnotatedString(node.body, defaultColor, baseFontSizeSp, italicizeVars)
                    }
                    MarkdownTexAccent.CANCEL -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        appendTexNodesToAnnotatedString(node.body, defaultColor, baseFontSizeSp, italicizeVars)
                    }
                    else -> {
                        appendTexNodesToAnnotatedString(node.body, defaultColor, baseFontSizeSp, italicizeVars)
                        if (combiningChar != null) append(combiningChar)
                        node.annotation?.takeIf { it.isNotEmpty() }?.let { note ->
                            withStyle(
                                SpanStyle(
                                    fontSize = (baseFontSizeSp * 0.70f).sp,
                                    baselineShift = BaselineShift(
                                        if (node.accent == MarkdownTexAccent.UNDERSET || node.accent == MarkdownTexAccent.UNDERBRACE) {
                                            -0.24f
                                        } else {
                                            0.32f
                                        },
                                    ),
                                ),
                            ) {
                                appendTexNodesToAnnotatedString(note, defaultColor, baseFontSizeSp * 0.70f, italicizeVars)
                            }
                        }
                    }
                }
            }

            is MarkdownTexNode.Delimited -> {
                append(node.open)
                appendTexNodesToAnnotatedString(node.children, defaultColor, baseFontSizeSp, italicizeVars)
                append(node.close)
            }

            is MarkdownTexNode.Matrix -> {
                append(node.openDelimiter)
                node.rows.forEachIndexed { rIdx, row ->
                    if (rIdx > 0) append("; ")
                    row.forEachIndexed { cIdx, cell ->
                        if (cIdx > 0) append(if (node.alignment == MarkdownTexMatrixAlignment.ALIGNED) " " else ", ")
                        appendTexNodesToAnnotatedString(cell, defaultColor, baseFontSizeSp * 0.92f, italicizeVars)
                    }
                }
                append(node.closeDelimiter)
            }
        }
    }
}

@Immutable
private data class MathRenderStyle(
    val color: Color,
    val fontSizeSp: Float,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val fontStyle: MarkdownTexFontStyle = MarkdownTexFontStyle.DEFAULT,
    val appFontFamily: FontFamily = FontFamily.Default,
    val italicizeAsciiVars: Boolean = true,
)

@Composable
fun MarkdownDisplayMathView(
    nodes: List<MarkdownTexNode>,
    textColor: Color,
    baseFontSizeSp: Float,
    appFontFamily: FontFamily = FontFamily.Default,
    fitToWidth: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (nodes.isEmpty()) return

    // Preserve QQ bot colorbox status badge appearance when the entire DisplayMath is a single colorbox pill.
    val singleStyled = nodes.singleOrNull() as? MarkdownTexNode.Styled
    val pillBgColor = singleStyled?.backgroundColor?.let(::parseTexCssColor)
    if (pillBgColor != null) {
        val annotated = remember(singleStyled, textColor, baseFontSizeSp) {
            buildAnnotatedString {
                appendTexNodesToAnnotatedString(
                    nodes = singleStyled.children,
                    defaultColor = textColor,
                    baseFontSizeSp = baseFontSizeSp,
                    italicizeVars = false,
                )
            }
        }
        Box(
            modifier = modifier
                .clip(MathPillShape)
                .background(pillBgColor)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            BasicText(
                text = annotated,
                style = TextStyle(
                    color = textColor,
                    fontSize = baseFontSizeSp.sp,
                    lineHeight = (baseFontSizeSp * 1.35f).sp,
                    fontFamily = appFontFamily,
                ),
            )
        }
        return
    }

    val rootStyle = remember(textColor, baseFontSizeSp, appFontFamily) {
        MathRenderStyle(
            color = textColor,
            fontSizeSp = baseFontSizeSp * 1.06f,
            appFontFamily = appFontFamily,
            italicizeAsciiVars = true,
        )
    }

    if (fitToWidth) {
        FitToWidthMathBox(modifier = modifier) {
            MathNodeRow(nodes = nodes, style = rootStyle)
        }
    } else {
        Box(modifier = modifier) {
            MathNodeRow(nodes = nodes, style = rootStyle)
        }
    }
}

@Composable
private fun FitToWidthMathBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier,
        content = content,
    ) { measurables, constraints ->
        val unconstrained = Constraints(
            minWidth = 0,
            maxWidth = Constraints.Infinity,
            minHeight = 0,
            maxHeight = Constraints.Infinity,
        )
        val placeables = measurables.map { it.measure(unconstrained) }
        val naturalW = placeables.maxOfOrNull { it.width } ?: 0
        val naturalH = placeables.maxOfOrNull { it.height } ?: 0
        if (naturalW <= 0 || naturalH <= 0) {
            return@Layout layout(0, 0) {}
        }
        val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else naturalW
        val scale = if (naturalW > maxW && maxW > 0) {
            (maxW.toFloat() / naturalW.toFloat()).coerceIn(0.42f, 1f)
        } else {
            1f
        }
        val outW = (naturalW * scale).roundToInt().coerceAtLeast(1)
        val outH = (naturalH * scale).roundToInt().coerceAtLeast(1)
        layout(outW, outH) {
            placeables.forEach { p ->
                if (scale >= 0.995f) {
                    p.placeRelative(0, 0)
                } else {
                    p.placeWithLayer(0, 0) {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                }
            }
        }
    }
}

@Composable
private fun MathNodeRow(
    nodes: List<MarkdownTexNode>,
    style: MathRenderStyle,
) {
    if (nodes.isEmpty()) return
    if (nodes.size == 1) {
        MathNodeItem(node = nodes[0], style = style)
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
    ) {
        nodes.forEach { node ->
            MathNodeItem(node = node, style = style)
        }
    }
}

@Composable
private fun MathNodeItem(
    node: MarkdownTexNode,
    style: MathRenderStyle,
) {
    when (node) {
        is MarkdownTexNode.Text -> {
            MathTextRun(text = node.text, style = style)
        }

        is MarkdownTexNode.Styled -> {
            val fg = node.textColor?.let(::parseTexCssColor) ?: style.color
            val bg = node.backgroundColor?.let(::parseTexCssColor)
            val nextFontStyle = if (node.fontStyle != MarkdownTexFontStyle.DEFAULT) node.fontStyle else style.fontStyle
            val nextScale = node.sizeScale?.let { style.fontSizeSp * it } ?: style.fontSizeSp
            val childStyle = style.copy(
                color = fg,
                fontSizeSp = nextScale.coerceIn(9f, 42f),
                bold = style.bold || node.bold,
                italic = style.italic || node.italic,
                underline = style.underline || node.underline,
                fontStyle = nextFontStyle,
                italicizeAsciiVars = style.italicizeAsciiVars &&
                    bg == null &&
                    node.textColor == null &&
                    !node.bold &&
                    nextFontStyle == MarkdownTexFontStyle.DEFAULT,
            )
            if (bg != null) {
                Box(
                    modifier = Modifier
                        .clip(MathPillShape)
                        .background(bg)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    MathNodeRow(nodes = node.children, style = childStyle)
                }
            } else {
                MathNodeRow(nodes = node.children, style = childStyle)
            }
        }

        is MarkdownTexNode.Fraction -> {
            MathFractionView(node = node, style = style)
        }

        is MarkdownTexNode.Radical -> {
            MathRadicalViewDrawn(node = node, style = style)
        }

        is MarkdownTexNode.Script -> {
            MathScriptView(node = node, style = style)
        }

        is MarkdownTexNode.Accent -> {
            MathAccentView(node = node, style = style)
        }

        is MarkdownTexNode.Delimited -> {
            MathDelimitedLayout(
                open = node.open,
                close = node.close,
                color = style.color,
            ) {
                MathNodeRow(nodes = node.children, style = style)
            }
        }

        is MarkdownTexNode.Matrix -> {
            MathMatrixView(node = node, style = style)
        }
    }
}

@Composable
private fun MathTextRun(
    text: String,
    style: MathRenderStyle,
) {
    if (text.isEmpty()) return
    val trimmed = text.trim()
    val isBigSum = trimmed in BIG_SUM_SYMBOLS
    val isBigIntegral = trimmed in BIG_INTEGRAL_SYMBOLS
    val effectiveSizeSp = when {
        isBigIntegral -> style.fontSizeSp * 1.52f
        isBigSum -> style.fontSizeSp * 1.38f
        else -> style.fontSizeSp
    }
    val baseFamily = when (style.fontStyle) {
        MarkdownTexFontStyle.MONOSPACE -> FontFamily.Monospace
        MarkdownTexFontStyle.SANS -> FontFamily.SansSerif
        MarkdownTexFontStyle.UPRIGHT -> style.appFontFamily
        MarkdownTexFontStyle.DEFAULT -> FontFamily.Serif
    }
    val annotated = remember(text, style.italicizeAsciiVars, style.italic, style.fontStyle, isBigSum, isBigIntegral) {
        buildAnnotatedString {
            if (isBigSum || isBigIntegral) {
                append(trimmed)
            } else {
                appendMathFormattedText(
                    text = text,
                    italicizeAsciiVars = style.italicizeAsciiVars && !style.italic,
                )
            }
        }
    }
    BasicText(
        text = annotated,
        softWrap = false,
        style = TextStyle(
            color = style.color,
            fontSize = effectiveSizeSp.sp,
            lineHeight = (effectiveSizeSp * 1.18f).sp,
            fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (style.italic) FontStyle.Italic else FontStyle.Normal,
            textDecoration = if (style.underline) TextDecoration.Underline else TextDecoration.None,
            fontFamily = baseFamily,
        ),
        modifier = if (isBigSum || isBigIntegral) Modifier.padding(horizontal = 1.5.dp) else Modifier,
    )
}

@Composable
private fun MathFractionView(
    node: MarkdownTexNode.Fraction,
    style: MathRenderStyle,
) {
    val childSize = (style.fontSizeSp * 0.85f).coerceAtLeast(10f)
    val childStyle = style.copy(fontSizeSp = childSize)
    val inner: @Composable () -> Unit = {
        Layout(
            modifier = Modifier
                .padding(horizontal = 2.dp)
                .drawBehind {
                    if (node.showBar) {
                        val barY = size.height / 2f
                        drawLine(
                            color = style.color.copy(alpha = 0.92f),
                            start = Offset(0f, barY),
                            end = Offset(size.width, barY),
                            strokeWidth = 1.15.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                },
            content = {
                Box(modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.5.dp)) {
                    MathNodeRow(nodes = node.numerator, style = childStyle)
                }
                Box(modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.5.dp)) {
                    MathNodeRow(nodes = node.denominator, style = childStyle)
                }
            },
        ) { measurables, constraints ->
            val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val num = measurables[0].measure(childConstraints)
            val den = measurables[1].measure(childConstraints)
            val barThickness = if (node.showBar) 3.dp.roundToPx() else 2.dp.roundToPx()
            val width = max(num.width, den.width).coerceAtLeast(10.dp.roundToPx())
            // Keep the fraction bar aligned to the vertical center so sibling operators (=, +) sit on the bar axis.
            val halfH = max(num.height, den.height) + (barThickness + 1) / 2
            val totalH = halfH * 2
            layout(width, totalH) {
                val barCenter = halfH
                num.placeRelative(
                    x = (width - num.width) / 2,
                    y = barCenter - barThickness / 2 - num.height,
                )
                den.placeRelative(
                    x = (width - den.width) / 2,
                    y = barCenter + (barThickness + 1) / 2,
                )
            }
        }
    }

    if (node.openDelimiter.isNotEmpty() || node.closeDelimiter.isNotEmpty()) {
        MathDelimitedLayout(
            open = node.openDelimiter,
            close = node.closeDelimiter,
            color = style.color,
        ) {
            inner()
        }
    } else {
        inner()
    }
}

@Composable
private fun MathRadicalView(
    node: MarkdownTexNode.Radical,
    style: MathRenderStyle,
) {
    val indexNodes = node.index?.takeIf { it.isNotEmpty() }
    val indexStyle = style.copy(fontSizeSp = (style.fontSizeSp * 0.62f).coerceAtLeast(8.5f))

    Layout(
        modifier = Modifier.padding(horizontal = 1.5.dp),
        content = {
            if (indexNodes != null) {
                MathNodeRow(nodes = indexNodes, style = indexStyle)
            } else {
                Box(Modifier)
            }
            Box(
                modifier = Modifier.padding(start = 2.dp, end = 2.5.dp, top = 3.dp, bottom = 0.5.dp),
            ) {
                MathNodeRow(nodes = node.radicand, style = style)
            }
            Canvas(modifier = Modifier) {
                // Placeholder measured via explicit layout below; drawing happens via parent drawBehind would lack hookX,
                // so we draw in this overlay Canvas sized to the full radical layout!
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val idxPlaceable = measurables[0].measure(loose)
        val radPlaceable = measurables[1].measure(loose)
        val hookWidthPx = 11.dp.roundToPx()
        val extraIndexLeft = if (indexNodes != null) {
            (idxPlaceable.width - hookWidthPx / 2).coerceAtLeast(0)
        } else {
            0
        }
        val radX = extraIndexLeft + hookWidthPx
        val totalW = radX + radPlaceable.width
        val totalH = max(radPlaceable.height, idxPlaceable.height + (radPlaceable.height / 3))
        val radY = totalH - radPlaceable.height

        layout(totalW, totalH) {
            if (indexNodes != null) {
                val idxX = (radX - hookWidthPx * 0.45f - idxPlaceable.width).roundToInt().coerceAtLeast(0)
                val idxY = (radY + radPlaceable.height * 0.48f - idxPlaceable.height - 2.dp.roundToPx()).roundToInt().coerceAtLeast(0)
                idxPlaceable.placeRelative(idxX, idxY)
            }
            radPlaceable.placeRelative(radX, radY)
        }
    }
}

@Composable
private fun MathRadicalViewDrawn(
    node: MarkdownTexNode.Radical,
    style: MathRenderStyle,
) {
    val indexNodes = node.index?.takeIf { it.isNotEmpty() }
    val indexStyle = style.copy(fontSizeSp = (style.fontSizeSp * 0.62f).coerceAtLeast(8.5f))
    val geom = remember { intArrayOf(0, 0, 0) } // [radX, radY, hookWidth]

    Layout(
        modifier = Modifier
            .padding(horizontal = 1.5.dp)
            .drawBehind {
                val radX = geom[0].toFloat()
                val radY = geom[1].toFloat()
                val hookW = geom[2].toFloat()
                if (hookW <= 0f || size.width <= radX) return@drawBehind
                val strokePx = 1.2.dp.toPx()
                val overbarY = radY + 1.2.dp.toPx()
                val bottomY = size.height - 1.dp.toPx()
                val tickStartX = (radX - hookW).coerceAtLeast(0f)
                val tickElbowX = tickStartX + hookW * 0.24f
                val bottomVertexX = tickStartX + hookW * 0.54f
                val midTickY = radY + (bottomY - radY) * 0.58f

                val path = Path().apply {
                    moveTo(tickStartX, midTickY)
                    lineTo(tickElbowX, midTickY - 1.5.dp.toPx())
                    lineTo(bottomVertexX, bottomY)
                    lineTo(radX, overbarY)
                    lineTo(size.width, overbarY)
                }
                drawPath(
                    path = path,
                    color = style.color,
                    style = Stroke(
                        width = strokePx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            },
        content = {
            if (indexNodes != null) {
                MathNodeRow(nodes = indexNodes, style = indexStyle)
            } else {
                Box(Modifier)
            }
            Box(
                modifier = Modifier.padding(start = 2.5.dp, end = 2.5.dp, top = 3.5.dp, bottom = 0.5.dp),
            ) {
                MathNodeRow(nodes = node.radicand, style = style)
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val idxPlaceable = measurables[0].measure(loose)
        val radPlaceable = measurables[1].measure(loose)
        val hookWidthPx = 11.dp.roundToPx()
        val extraIndexLeft = if (indexNodes != null) {
            (idxPlaceable.width - (hookWidthPx * 0.55f).roundToInt()).coerceAtLeast(0)
        } else {
            0
        }
        val radX = extraIndexLeft + hookWidthPx
        val totalW = radX + radPlaceable.width
        val totalH = max(radPlaceable.height, idxPlaceable.height + radPlaceable.height / 2)
        val radY = totalH - radPlaceable.height

        geom[0] = radX
        geom[1] = radY
        geom[2] = hookWidthPx

        layout(totalW, totalH) {
            if (indexNodes != null) {
                val idxX = (radX - hookWidthPx * 0.50f - idxPlaceable.width).roundToInt().coerceAtLeast(0)
                val idxY = (radY + radPlaceable.height * 0.50f - idxPlaceable.height - 2.dp.roundToPx())
                    .roundToInt()
                    .coerceAtLeast(0)
                idxPlaceable.placeRelative(idxX, idxY)
            }
            radPlaceable.placeRelative(radX, radY)
        }
    }
}

@Composable
private fun MathScriptView(
    node: MarkdownTexNode.Script,
    style: MathRenderStyle,
) {
    val scriptSize = (style.fontSizeSp * 0.68f).coerceAtLeast(9f)
    val scriptStyle = style.copy(fontSizeSp = scriptSize)
    val sup = node.superscript?.takeIf { it.isNotEmpty() }
    val sub = node.subscript?.takeIf { it.isNotEmpty() }

    if (node.limitsStyle) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 2.dp),
        ) {
            if (sup != null) {
                MathNodeRow(nodes = sup, style = scriptStyle)
            }
            MathNodeRow(nodes = node.base, style = style)
            if (sub != null) {
                MathNodeRow(nodes = sub, style = scriptStyle)
            }
        }
        return
    }

    Layout(
        content = {
            MathNodeRow(nodes = node.base, style = style)
            if (sup != null) {
                MathNodeRow(nodes = sup, style = scriptStyle)
            } else {
                Box(Modifier)
            }
            if (sub != null) {
                MathNodeRow(nodes = sub, style = scriptStyle)
            } else {
                Box(Modifier)
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val baseP = measurables[0].measure(loose)
        val supP = measurables[1].measure(loose)
        val subP = measurables[2].measure(loose)
        val gapPx = 1.dp.roundToPx()
        val scriptW = max(if (sup != null) supP.width else 0, if (sub != null) subP.width else 0)
        val supOverhang = if (sup != null) (supP.height * 0.42f).roundToInt() else 0
        val subOverhang = if (sub != null) (subP.height * 0.36f).roundToInt() else 0

        val baseTop = supOverhang
        val baseBottom = baseTop + baseP.height

        var supY = if (sup != null) (baseTop - supOverhang).coerceAtLeast(0) else 0
        var subY = if (sub != null) (baseBottom - subP.height + subOverhang) else 0
        if (sup != null && sub != null) {
            val minSubY = supY + supP.height + 1.dp.roundToPx()
            if (subY < minSubY) {
                val overlap = minSubY - subY
                val shiftUp = overlap / 2
                supY = (supY - shiftUp).coerceAtLeast(0)
                subY = supY + supP.height + 1.dp.roundToPx()
            }
        }
        val totalW = baseP.width + if (scriptW > 0) gapPx + scriptW else 0
        val totalH = maxOf(
            baseBottom,
            if (sup != null) supY + supP.height else 0,
            if (sub != null) subY + subP.height else 0,
        ).coerceAtLeast(1)

        layout(totalW, totalH) {
            baseP.placeRelative(0, baseTop)
            val sx = baseP.width + gapPx
            if (sup != null) supP.placeRelative(sx, supY)
            if (sub != null) subP.placeRelative(sx, subY)
        }
    }
}

@Composable
private fun MathAccentView(
    node: MarkdownTexNode.Accent,
    style: MathRenderStyle,
) {
    val noteStyle = style.copy(fontSizeSp = (style.fontSizeSp * 0.66f).coerceAtLeast(9f))
    val note = node.annotation?.takeIf { it.isNotEmpty() }

    when (node.accent) {
        MarkdownTexAccent.CANCEL -> {
            Box(
                modifier = Modifier.drawBehind {
                    drawLine(
                        color = style.color.copy(alpha = 0.85f),
                        start = Offset(0f, size.height * 0.88f),
                        end = Offset(size.width, size.height * 0.12f),
                        strokeWidth = 1.15.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                },
            ) {
                MathNodeRow(nodes = node.body, style = style)
            }
        }

        MarkdownTexAccent.OVERSET -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (note != null) {
                    MathNodeRow(nodes = note, style = noteStyle)
                }
                MathNodeRow(nodes = node.body, style = style)
            }
        }

        MarkdownTexAccent.UNDERSET -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                MathNodeRow(nodes = node.body, style = style)
                if (note != null) {
                    MathNodeRow(nodes = note, style = noteStyle)
                }
            }
        }

        MarkdownTexAccent.OVERBRACE, MarkdownTexAccent.UNDERBRACE -> {
            val isOver = node.accent == MarkdownTexAccent.OVERBRACE
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (isOver && note != null) {
                    MathNodeRow(nodes = note, style = noteStyle)
                }
                Layout(
                    content = {
                        MathNodeRow(nodes = node.body, style = style)
                        Canvas(modifier = Modifier) {
                            drawHorizontalBrace(isOver = isOver, color = style.color)
                        }
                    },
                ) { measurables, constraints ->
                    val loose = constraints.copy(minWidth = 0, minHeight = 0)
                    val bodyP = measurables[0].measure(loose)
                    val braceH = 7.dp.roundToPx()
                    val braceP = measurables[1].measure(
                        Constraints.fixed(bodyP.width.coerceAtLeast(12.dp.roundToPx()), braceH),
                    )
                    val totalW = max(bodyP.width, braceP.width)
                    val totalH = bodyP.height + braceH + 1.dp.roundToPx()
                    layout(totalW, totalH) {
                        if (isOver) {
                            braceP.placeRelative((totalW - braceP.width) / 2, 0)
                            bodyP.placeRelative((totalW - bodyP.width) / 2, braceH + 1.dp.roundToPx())
                        } else {
                            bodyP.placeRelative((totalW - bodyP.width) / 2, 0)
                            braceP.placeRelative((totalW - braceP.width) / 2, bodyP.height + 1.dp.roundToPx())
                        }
                    }
                }
                if (!isOver && note != null) {
                    MathNodeRow(nodes = note, style = noteStyle)
                }
            }
        }

        MarkdownTexAccent.UNDERLINE -> {
            Box(
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .drawBehind {
                        val y = size.height - 0.8.dp.toPx()
                        drawLine(
                            color = style.color,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.05.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    },
            ) {
                MathNodeRow(nodes = node.body, style = style)
            }
        }

        else -> {
            val markHeightDp = when (node.accent) {
                MarkdownTexAccent.BAR, MarkdownTexAccent.OVERLINE -> 3.dp
                MarkdownTexAccent.DOT, MarkdownTexAccent.DDOT -> 4.dp
                else -> 6.dp
            }
            Layout(
                content = {
                    Canvas(modifier = Modifier) {
                        drawOverAccentMark(accent = node.accent, color = style.color)
                    }
                    MathNodeRow(nodes = node.body, style = style)
                },
            ) { measurables, constraints ->
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                val bodyP = measurables[1].measure(loose)
                val markH = markHeightDp.roundToPx()
                val markP = measurables[0].measure(
                    Constraints.fixed(bodyP.width.coerceAtLeast(8.dp.roundToPx()), markH),
                )
                val totalW = max(bodyP.width, markP.width)
                val totalH = markH + bodyP.height
                layout(totalW, totalH) {
                    markP.placeRelative((totalW - markP.width) / 2, 0)
                    bodyP.placeRelative((totalW - bodyP.width) / 2, markH)
                }
            }
        }
    }
}

private fun DrawScope.drawOverAccentMark(
    accent: MarkdownTexAccent,
    color: Color,
) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (accent) {
        MarkdownTexAccent.BAR, MarkdownTexAccent.OVERLINE -> {
            val y = h * 0.55f
            drawLine(color = color, start = Offset(0.5.dp.toPx(), y), end = Offset(w - 0.5.dp.toPx(), y), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        MarkdownTexAccent.HAT, MarkdownTexAccent.WIDEHAT -> {
            val inset = (w * 0.08f).coerceAtMost(3.dp.toPx())
            val path = Path().apply {
                moveTo(inset, h * 0.85f)
                lineTo(w * 0.5f, h * 0.22f)
                lineTo(w - inset, h * 0.85f)
            }
            drawPath(path = path, color = color, style = stroke)
        }
        MarkdownTexAccent.TILDE, MarkdownTexAccent.WIDETILDE -> {
            val inset = (w * 0.08f).coerceAtMost(3.dp.toPx())
            val path = Path().apply {
                moveTo(inset, h * 0.65f)
                cubicTo(w * 0.30f, h * 0.10f, w * 0.70f, h * 1.05f, w - inset, h * 0.45f)
            }
            drawPath(path = path, color = color, style = stroke)
        }
        MarkdownTexAccent.VEC, MarkdownTexAccent.OVER_RIGHT_ARROW -> {
            val y = h * 0.55f
            val left = 0.5.dp.toPx()
            val right = w - 0.5.dp.toPx()
            val head = 2.6.dp.toPx().coerceAtMost(w * 0.35f)
            drawLine(color = color, start = Offset(left, y), end = Offset(right, y), strokeWidth = stroke.width, cap = StrokeCap.Round)
            val path = Path().apply {
                moveTo(right - head, y - head * 0.7f)
                lineTo(right, y)
                lineTo(right - head, y + head * 0.7f)
            }
            drawPath(path = path, color = color, style = stroke)
        }
        MarkdownTexAccent.OVER_LEFT_ARROW -> {
            val y = h * 0.55f
            val left = 0.5.dp.toPx()
            val right = w - 0.5.dp.toPx()
            val head = 2.6.dp.toPx().coerceAtMost(w * 0.35f)
            drawLine(color = color, start = Offset(left, y), end = Offset(right, y), strokeWidth = stroke.width, cap = StrokeCap.Round)
            val path = Path().apply {
                moveTo(left + head, y - head * 0.7f)
                lineTo(left, y)
                lineTo(left + head, y + head * 0.7f)
            }
            drawPath(path = path, color = color, style = stroke)
        }
        MarkdownTexAccent.DOT -> {
            drawCircle(color = color, radius = 1.15.dp.toPx(), center = Offset(w * 0.5f, h * 0.5f))
        }
        MarkdownTexAccent.DDOT -> {
            val dx = 2.2.dp.toPx().coerceAtMost(w * 0.25f)
            val r = 1.05.dp.toPx()
            drawCircle(color = color, radius = r, center = Offset(w * 0.5f - dx, h * 0.5f))
            drawCircle(color = color, radius = r, center = Offset(w * 0.5f + dx, h * 0.5f))
        }
        else -> Unit
    }
}

private fun DrawScope.drawHorizontalBrace(isOver: Boolean, color: Color) {
    val w = size.width
    val h = size.height
    val midX = w * 0.5f
    val tipY = if (isOver) 1.dp.toPx() else h - 1.dp.toPx()
    val endY = if (isOver) h - 1.dp.toPx() else 1.dp.toPx()
    val midY = h * 0.5f
    val path = Path().apply {
        moveTo(1.dp.toPx(), endY)
        cubicTo(1.dp.toPx(), midY, midX * 0.35f, midY, midX - 2.dp.toPx(), midY)
        quadraticTo(midX, midY, midX, tipY)
        quadraticTo(midX, midY, midX + 2.dp.toPx(), midY)
        cubicTo(w - midX * 0.35f, midY, w - 1.dp.toPx(), midY, w - 1.dp.toPx(), endY)
    }
    drawPath(
        path = path,
        color = color.copy(alpha = 0.88f),
        style = Stroke(width = 1.05.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

@Composable
private fun MathDelimitedLayout(
    open: String,
    close: String,
    color: Color,
    content: @Composable () -> Unit,
) {
    val hasOpen = open.isNotEmpty()
    val hasClose = close.isNotEmpty()
    if (!hasOpen && !hasClose) {
        content()
        return
    }
    Layout(
        content = {
            if (hasOpen) {
                Canvas(modifier = Modifier) {
                    drawMathDelimiter(symbol = open, isLeft = true, color = color)
                }
            } else {
                Box(Modifier)
            }
            Box(modifier = Modifier.padding(horizontal = 2.dp)) {
                content()
            }
            if (hasClose) {
                Canvas(modifier = Modifier) {
                    drawMathDelimiter(symbol = close, isLeft = false, color = color)
                }
            } else {
                Box(Modifier)
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val innerP = measurables[1].measure(loose)
        val h = innerP.height.coerceAtLeast(16.dp.roundToPx())
        val delimW = { sym: String ->
            when (sym) {
                "" -> 0
                "|" -> 5.dp.roundToPx()
                "‖" -> 8.dp.roundToPx()
                "{", "}" -> (9.dp.roundToPx() + (h / 24)).coerceAtMost(14.dp.roundToPx())
                else -> (7.dp.roundToPx() + (h / 28)).coerceAtMost(12.dp.roundToPx())
            }
        }
        val leftW = delimW(open)
        val rightW = delimW(close)
        val leftP = measurables[0].measure(Constraints.fixed(leftW, h))
        val rightP = measurables[2].measure(Constraints.fixed(rightW, h))
        val totalW = leftW + innerP.width + rightW
        layout(totalW, h) {
            if (hasOpen) leftP.placeRelative(0, 0)
            innerP.placeRelative(leftW, (h - innerP.height) / 2)
            if (hasClose) rightP.placeRelative(leftW + innerP.width, 0)
        }
    }
}

private fun DrawScope.drawMathDelimiter(
    symbol: String,
    isLeft: Boolean,
    color: Color,
) {
    val w = size.width
    val h = size.height
    val padY = 1.2.dp.toPx()
    val top = padY
    val bottom = h - padY
    val strokeW = (1.25.dp.toPx() + (h / 180f)).coerceAtMost(1.85.dp.toPx())
    val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val xLeft = strokeW
    val xRight = w - strokeW
    val xMid = w * 0.5f

    when (symbol) {
        "(" -> {
            val path = Path().apply {
                moveTo(xRight, top)
                cubicTo(xLeft, top + h * 0.22f, xLeft, bottom - h * 0.22f, xRight, bottom)
            }
            drawPath(path, color, style = stroke)
        }
        ")" -> {
            val path = Path().apply {
                moveTo(xLeft, top)
                cubicTo(xRight, top + h * 0.22f, xRight, bottom - h * 0.22f, xLeft, bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "[" -> {
            val path = Path().apply {
                moveTo(xRight, top)
                lineTo(xLeft + 1.dp.toPx(), top)
                lineTo(xLeft + 1.dp.toPx(), bottom)
                lineTo(xRight, bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "]" -> {
            val path = Path().apply {
                moveTo(xLeft, top)
                lineTo(xRight - 1.dp.toPx(), top)
                lineTo(xRight - 1.dp.toPx(), bottom)
                lineTo(xLeft, bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "⌊" -> {
            val path = Path().apply {
                moveTo(xLeft + 1.dp.toPx(), top)
                lineTo(xLeft + 1.dp.toPx(), bottom)
                lineTo(xRight, bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "⌋" -> {
            val path = Path().apply {
                moveTo(xRight - 1.dp.toPx(), top)
                lineTo(xRight - 1.dp.toPx(), bottom)
                lineTo(xLeft, bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "⌈" -> {
            val path = Path().apply {
                moveTo(xRight, top)
                lineTo(xLeft + 1.dp.toPx(), top)
                lineTo(xLeft + 1.dp.toPx(), bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "⌉" -> {
            val path = Path().apply {
                moveTo(xLeft, top)
                lineTo(xRight - 1.dp.toPx(), top)
                lineTo(xRight - 1.dp.toPx(), bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "{" -> {
            val midY = h * 0.5f
            val path = Path().apply {
                moveTo(xRight, top)
                cubicTo(xMid, top, xMid, midY - 2.dp.toPx(), xLeft, midY)
                cubicTo(xMid, midY + 2.dp.toPx(), xMid, bottom, xRight, bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "}" -> {
            val midY = h * 0.5f
            val path = Path().apply {
                moveTo(xLeft, top)
                cubicTo(xMid, top, xMid, midY - 2.dp.toPx(), xRight, midY)
                cubicTo(xMid, midY + 2.dp.toPx(), xMid, bottom, xLeft, bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "|" -> {
            drawLine(color, Offset(xMid, top), Offset(xMid, bottom), strokeWidth = strokeW, cap = StrokeCap.Round)
        }
        "‖" -> {
            val dx = 1.6.dp.toPx()
            drawLine(color, Offset(xMid - dx, top), Offset(xMid - dx, bottom), strokeWidth = strokeW, cap = StrokeCap.Round)
            drawLine(color, Offset(xMid + dx, top), Offset(xMid + dx, bottom), strokeWidth = strokeW, cap = StrokeCap.Round)
        }
        "⟨", "<" -> {
            val path = Path().apply {
                moveTo(xRight, top)
                lineTo(xLeft, h * 0.5f)
                lineTo(xRight, bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "⟩", ">" -> {
            val path = Path().apply {
                moveTo(xLeft, top)
                lineTo(xRight, h * 0.5f)
                lineTo(xLeft, bottom)
            }
            drawPath(path, color, style = stroke)
        }
        "/" -> {
            drawLine(color, Offset(xRight, top), Offset(xLeft, bottom), strokeWidth = strokeW, cap = StrokeCap.Round)
        }
        "\\" -> {
            drawLine(color, Offset(xLeft, top), Offset(xRight, bottom), strokeWidth = strokeW, cap = StrokeCap.Round)
        }
        else -> {
            val x = if (isLeft) xMid else xMid
            drawLine(color, Offset(x, top), Offset(x, bottom), strokeWidth = strokeW, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun MathMatrixView(
    node: MarkdownTexNode.Matrix,
    style: MathRenderStyle,
) {
    val rowCount = node.rows.size
    if (rowCount == 0) return
    val colCount = node.rows.maxOfOrNull { it.size } ?: 0
    if (colCount == 0) return

    val cellStyle = if (rowCount >= 2 && node.openDelimiter.isNotEmpty() && node.alignment == MarkdownTexMatrixAlignment.CENTER) {
        style.copy(fontSizeSp = (style.fontSizeSp * 0.92f).coerceAtLeast(10f))
    } else {
        style
    }

    val gridContent: @Composable () -> Unit = {
        Layout(
            content = {
                for (r in 0 until rowCount) {
                    val row = node.rows[r]
                    for (c in 0 until colCount) {
                        val cell = row.getOrNull(c).orEmpty()
                        Box {
                            MathNodeRow(nodes = cell, style = cellStyle)
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val placeables = Array(rowCount) { r ->
                Array(colCount) { c ->
                    measurables[r * colCount + c].measure(loose)
                }
            }
            val colWidths = IntArray(colCount) { c ->
                var maxW = 0
                for (r in 0 until rowCount) {
                    if (placeables[r][c].width > maxW) maxW = placeables[r][c].width
                }
                maxW
            }
            val rowHeights = IntArray(rowCount) { r ->
                var maxH = 0
                for (c in 0 until colCount) {
                    if (placeables[r][c].height > maxH) maxH = placeables[r][c].height
                }
                maxH
            }
            val rowGapPx = 5.dp.roundToPx()
            val colGapAt = { c: Int ->
                when (node.alignment) {
                    MarkdownTexMatrixAlignment.ALIGNED -> if (c % 2 == 0) 4.dp.roundToPx() else 14.dp.roundToPx()
                    MarkdownTexMatrixAlignment.LEFT -> 12.dp.roundToPx()
                    MarkdownTexMatrixAlignment.CENTER -> 12.dp.roundToPx()
                }
            }
            var totalW = 0
            for (c in 0 until colCount) {
                totalW += colWidths[c]
                if (c < colCount - 1) totalW += colGapAt(c)
            }
            val totalH = rowHeights.sum() + rowGapPx * (rowCount - 1)

            layout(totalW.coerceAtLeast(1), totalH.coerceAtLeast(1)) {
                var y = 0
                for (r in 0 until rowCount) {
                    val rowH = rowHeights[r]
                    var x = 0
                    for (c in 0 until colCount) {
                        val p = placeables[r][c]
                        val colW = colWidths[c]
                        val cellX = when (node.alignment) {
                            MarkdownTexMatrixAlignment.LEFT -> x
                            MarkdownTexMatrixAlignment.CENTER -> x + (colW - p.width) / 2
                            MarkdownTexMatrixAlignment.ALIGNED -> if (c % 2 == 0) x + (colW - p.width) else x
                        }
                        val cellY = y + (rowH - p.height) / 2
                        p.placeRelative(cellX, cellY)
                        x += colW
                        if (c < colCount - 1) x += colGapAt(c)
                    }
                    y += rowH + rowGapPx
                }
            }
        }
    }

    if (node.openDelimiter.isNotEmpty() || node.closeDelimiter.isNotEmpty()) {
        MathDelimitedLayout(
            open = node.openDelimiter,
            close = node.closeDelimiter,
            color = style.color,
        ) {
            gridContent()
        }
    } else {
        gridContent()
    }
}
