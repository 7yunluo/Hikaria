// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Draws rich block cards and inline pills directly behind `BasicTextField` text glyphs,
 * aligned pixel-for-pixel to [textLayoutResult] and synchronized with vertical [scrollState]
 * so live composer rendering matches Hikaria's sent Markdown bubbles.
 */
fun Modifier.composerMarkdownCanvasDecoration(
    plan: ComposerMarkdownTransformPlan?,
    textLayoutResult: TextLayoutResult?,
    scrollState: ScrollState? = null,
    style: ComposerMarkdownVisualStyle,
): Modifier {
    if (plan == null) return this
    if (plan.blockDecorations.isEmpty() && plan.inlineDecorations.isEmpty()) return this

    return this.drawBehind {
        val layout = textLayoutResult ?: return@drawBehind
        val textLen = layout.layoutInput.text.length
        if (textLen <= 0 || layout.lineCount <= 0) return@drawBehind
        // Guard against transient 1-frame mismatch between TextLayoutResult and transformed plan
        if (textLen != plan.transformedText.length) return@drawBehind
        if (size.width <= 1f || size.height <= 1f) return@drawBehind

        val scrollY = scrollState?.value?.toFloat() ?: 0f
        val isDarkSurface = style.textColor.luminance() > 0.5f

        clipRect {
            translate(top = -scrollY) {
                drawBlockDecorations(
                    decorations = plan.blockDecorations,
                    layout = layout,
                    textLen = textLen,
                    style = style,
                    isDarkSurface = isDarkSurface,
                )
                drawInlineDecorations(
                    decorations = plan.inlineDecorations,
                    layout = layout,
                    textLen = textLen,
                    style = style,
                    isDarkSurface = isDarkSurface,
                )
            }
        }
    }
}

private fun DrawScope.drawBlockDecorations(
    decorations: List<ComposerMarkdownBlockDecoration>,
    layout: TextLayoutResult,
    textLen: Int,
    style: ComposerMarkdownVisualStyle,
    isDarkSurface: Boolean,
) {
    if (decorations.isEmpty()) return

    val fullWidth = size.width
    val maxLineIdx = (layout.lineCount - 1).coerceAtLeast(0)
    val vInsetPx = 0.5.dp.toPx()
    val rightEdgeInsetPx = 0.5.dp.toPx()
    val cardRight = (fullWidth - rightEdgeInsetPx).coerceAtLeast(1f)

    fun safeLine(offset: Int): Int =
        layout.getLineForOffset(offset.coerceIn(0, textLen)).coerceIn(0, maxLineIdx)

    fun verticalBounds(startOffset: Int, endOffset: Int): Pair<Float, Float> {
        val firstLine = safeLine(startOffset)
        val lastOffset = (endOffset - 1).coerceAtLeast(startOffset)
        val lastLine = safeLine(lastOffset)
        val rawTop = layout.getLineTop(firstLine)
        val rawBottom = layout.getLineBottom(lastLine)
        val top = (rawTop + vInsetPx).coerceAtLeast(0f)
        val bottom = (rawBottom - vInsetPx).coerceAtLeast(top + 1f)
        return top to bottom
    }

    for (deco in decorations) {
        when (deco) {
            is ComposerMarkdownBlockDecoration.Alert -> {
                val (top, bottom) = verticalBounds(deco.startOffset, deco.endOffset)
                val visual = resolveMarkdownAlertVisualStyle(kind = deco.kind, isDarkSurface = isDarkSurface)
                val cardPath = roundedRectPath(
                    left = 0f,
                    top = top,
                    right = cardRight,
                    bottom = bottom,
                    topLeftRadius = 4.dp.toPx(),
                    topRightRadius = 9.dp.toPx(),
                    bottomRightRadius = 9.dp.toPx(),
                    bottomLeftRadius = 4.dp.toPx(),
                )
                drawPath(path = cardPath, color = visual.background)
                clipPath(cardPath) {
                    drawRect(
                        color = visual.accent,
                        topLeft = Offset(0f, top),
                        size = Size(3.5.dp.toPx(), bottom - top),
                    )
                }
                drawPath(
                    path = cardPath,
                    color = visual.border,
                    style = Stroke(width = 0.75.dp.toPx()),
                )

                val headerLine = safeLine(deco.headerLineOffset)
                val headerMidY = (layout.getLineTop(headerLine) + layout.getLineBottom(headerLine)) * 0.5f
                val iconSizePx = 15.sp.toPx().coerceIn(13.dp.toPx(), 18.dp.toPx())
                drawMarkdownAlertIcon(
                    kind = deco.kind,
                    color = visual.accent,
                    topLeft = Offset(
                        x = 13.sp.toPx(),
                        y = headerMidY - iconSizePx * 0.5f,
                    ),
                    iconSizePx = iconSizePx,
                )
            }

            is ComposerMarkdownBlockDecoration.BlockQuote -> {
                val (top, bottom) = verticalBounds(deco.startOffset, deco.endOffset)
                val depth = deco.depth.coerceAtLeast(1)
                val leftX = ((depth - 1) * 10).sp.toPx().coerceAtMost(cardRight - 16.dp.toPx()).coerceAtLeast(0f)
                val quoteBarColor = style.accentColor.copy(alpha = 0.55f)
                val quoteBgColor = style.textColor.copy(alpha = 0.045f)
                val cardPath = roundedRectPath(
                    left = leftX,
                    top = top,
                    right = cardRight,
                    bottom = bottom,
                    topLeftRadius = 3.dp.toPx(),
                    topRightRadius = 8.dp.toPx(),
                    bottomRightRadius = 8.dp.toPx(),
                    bottomLeftRadius = 3.dp.toPx(),
                )
                drawPath(path = cardPath, color = quoteBgColor)
                clipPath(cardPath) {
                    drawRect(
                        color = quoteBarColor,
                        topLeft = Offset(leftX, top),
                        size = Size(3.dp.toPx(), bottom - top),
                    )
                }
                if (depth == 1 && (cardRight - leftX) >= 84.dp.toPx() && (bottom - top) >= 18.dp.toPx()) {
                    drawMiniQuoteGlyph(
                        color = style.accentColor.copy(alpha = 0.36f),
                        topRight = Offset(cardRight - 6.dp.toPx(), top + 5.dp.toPx()),
                        glyphSizePx = 8.5.dp.toPx(),
                    )
                }
            }

            is ComposerMarkdownBlockDecoration.Details -> {
                val (top, bottom) = verticalBounds(deco.startOffset, deco.endOffset)
                val cardBg = style.textColor.copy(alpha = if (isDarkSurface) 0.045f else 0.03f)
                val headerBg = style.textColor.copy(alpha = if (isDarkSurface) 0.06f else 0.045f)
                val borderColor = style.textColor.copy(alpha = 0.14f)
                val radiusPx = 9.dp.toPx()
                val cardPath = roundedRectPath(
                    left = 0f,
                    top = top,
                    right = cardRight,
                    bottom = bottom,
                    topLeftRadius = radiusPx,
                    topRightRadius = radiusPx,
                    bottomRightRadius = radiusPx,
                    bottomLeftRadius = radiusPx,
                )
                val summaryFirstLine = safeLine(deco.startOffset)
                val summaryLastLine = safeLine((deco.summaryEndOffset - 1).coerceAtLeast(deco.startOffset))
                val headerBottom = (layout.getLineBottom(summaryLastLine) + 2.dp.toPx()).coerceIn(top + 1f, bottom)

                drawPath(path = cardPath, color = cardBg)
                clipPath(cardPath) {
                    drawRect(
                        color = headerBg,
                        topLeft = Offset(0f, top),
                        size = Size(cardRight, headerBottom - top),
                    )
                    if (headerBottom < bottom - 1.dp.toPx()) {
                        drawRect(
                            color = borderColor,
                            topLeft = Offset(0f, headerBottom),
                            size = Size(cardRight, 0.75.dp.toPx()),
                        )
                    }
                }
                drawPath(
                    path = cardPath,
                    color = borderColor,
                    style = Stroke(width = 0.75.dp.toPx()),
                )

                // Expanded disclosure triangle aligned with summary first line (matches MarkdownDetailsCard)
                val triSize = 9.dp.toPx()
                val triLeft = 10.sp.toPx()
                val triTop = (layout.getLineTop(summaryFirstLine) + layout.getLineBottom(summaryFirstLine) - triSize) * 0.5f
                val triPath = Path().apply {
                    moveTo(triLeft + triSize * 0.15f, triTop + triSize * 0.30f)
                    lineTo(triLeft + triSize * 0.85f, triTop + triSize * 0.30f)
                    lineTo(triLeft + triSize * 0.50f, triTop + triSize * 0.78f)
                    close()
                }
                drawPath(path = triPath, color = style.textColor.copy(alpha = 0.72f))
            }

            is ComposerMarkdownBlockDecoration.CodeBlock -> {
                val (top, bottom) = verticalBounds(deco.startOffset, deco.endOffset)
                val bodyBg = if (isDarkSurface) {
                    Color.Black.copy(alpha = 0.22f)
                } else {
                    style.textColor.copy(alpha = 0.035f)
                }
                val headerBg = if (deco.isMermaid) {
                    style.accentColor.copy(alpha = if (isDarkSurface) 0.12f else 0.08f)
                } else {
                    style.textColor.copy(alpha = if (isDarkSurface) 0.075f else 0.06f)
                }
                val borderColor = if (deco.isMermaid) {
                    style.accentColor.copy(alpha = if (isDarkSurface) 0.34f else 0.26f)
                } else {
                    style.textColor.copy(alpha = 0.14f)
                }
                val radiusPx = 10.dp.toPx()
                val cardPath = roundedRectPath(
                    left = 0f,
                    top = top,
                    right = cardRight,
                    bottom = bottom,
                    topLeftRadius = radiusPx,
                    topRightRadius = radiusPx,
                    bottomRightRadius = radiusPx,
                    bottomLeftRadius = radiusPx,
                )

                drawPath(path = cardPath, color = bodyBg)
                if (deco.hasHeader) {
                    val headerLastLine = safeLine((deco.headerEndOffset - 1).coerceAtLeast(deco.startOffset))
                    val headerBottom = (layout.getLineBottom(headerLastLine) + 2.dp.toPx()).coerceIn(top + 1f, bottom)
                    clipPath(cardPath) {
                        drawRect(
                            color = headerBg,
                            topLeft = Offset(0f, top),
                            size = Size(cardRight, headerBottom - top),
                        )
                        if (headerBottom < bottom - 1.dp.toPx()) {
                            drawRect(
                                color = borderColor,
                                topLeft = Offset(0f, headerBottom),
                                size = Size(cardRight, 0.75.dp.toPx()),
                            )
                        }
                    }
                }
                drawPath(
                    path = cardPath,
                    color = borderColor,
                    style = Stroke(width = 0.8.dp.toPx()),
                )
            }

            is ComposerMarkdownBlockDecoration.DisplayMath -> {
                val (top, bottom) = verticalBounds(deco.startOffset, deco.endOffset)
                val bg = style.accentColor.copy(alpha = if (isDarkSurface) 0.08f else 0.055f)
                val border = style.accentColor.copy(alpha = if (isDarkSurface) 0.24f else 0.18f)
                val bar = style.accentColor.copy(alpha = 0.58f)
                val radiusPx = 8.dp.toPx()
                val cardPath = roundedRectPath(
                    left = 0f,
                    top = top,
                    right = cardRight,
                    bottom = bottom,
                    topLeftRadius = radiusPx,
                    topRightRadius = radiusPx,
                    bottomRightRadius = radiusPx,
                    bottomLeftRadius = radiusPx,
                )
                drawPath(path = cardPath, color = bg)
                clipPath(cardPath) {
                    drawRect(
                        color = bar,
                        topLeft = Offset(0f, top),
                        size = Size(2.5.dp.toPx(), bottom - top),
                    )
                }
                drawPath(
                    path = cardPath,
                    color = border,
                    style = Stroke(width = 0.75.dp.toPx()),
                )
            }

            is ComposerMarkdownBlockDecoration.HeadingUnderline -> {
                val line = safeLine(deco.lineOffset)
                val strokeH = 0.75.dp.toPx()
                val y = (layout.getLineBottom(line) - strokeH).coerceAtLeast(0f)
                drawRect(
                    color = style.textColor.copy(alpha = 0.13f),
                    topLeft = Offset(0f, y),
                    size = Size(fullWidth, strokeH),
                )
            }

            is ComposerMarkdownBlockDecoration.HorizontalRule -> {
                val line = safeLine(deco.lineOffset)
                val ruleH = 0.85.dp.toPx()
                val y = (layout.getLineTop(line) + layout.getLineBottom(line) - ruleH) * 0.5f
                drawRect(
                    color = style.textColor.copy(alpha = 0.16f),
                    topLeft = Offset(0f, y),
                    size = Size(fullWidth, ruleH),
                )
            }

            is ComposerMarkdownBlockDecoration.TaskCheckbox -> {
                val line = safeLine(deco.lineOffset)
                val boxSize = 14.dp.toPx()
                val boxLeft = (deco.indentLevel.coerceAtLeast(0) * 14 + 2).sp.toPx()
                val boxTop = (layout.getLineTop(line) + layout.getLineBottom(line) - boxSize) * 0.5f
                val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                val strokeW = 1.1.dp.toPx()

                if (deco.checked) {
                    drawRoundRect(
                        color = style.accentColor.copy(alpha = 0.85f),
                        topLeft = Offset(boxLeft, boxTop),
                        size = Size(boxSize, boxSize),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        color = style.accentColor,
                        topLeft = Offset(boxLeft, boxTop),
                        size = Size(boxSize, boxSize),
                        cornerRadius = corner,
                        style = Stroke(width = strokeW),
                    )
                    val inset = 2.5.dp.toPx()
                    val inner = (boxSize - inset * 2f).coerceAtLeast(4f)
                    val checkPath = Path().apply {
                        moveTo(boxLeft + inset + inner * 0.14f, boxTop + inset + inner * 0.52f)
                        lineTo(boxLeft + inset + inner * 0.42f, boxTop + inset + inner * 0.78f)
                        lineTo(boxLeft + inset + inner * 0.88f, boxTop + inset + inner * 0.24f)
                    }
                    drawPath(
                        path = checkPath,
                        color = Color.White,
                        style = Stroke(
                            width = 1.6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                } else {
                    drawRoundRect(
                        color = style.textColor.copy(alpha = 0.42f),
                        topLeft = Offset(boxLeft, boxTop),
                        size = Size(boxSize, boxSize),
                        cornerRadius = corner,
                        style = Stroke(width = strokeW),
                    )
                }
            }

            is ComposerMarkdownBlockDecoration.Table -> {
                val (top, bottom) = verticalBounds(deco.startOffset, deco.endOffset)
                val surfaceBg = style.textColor.copy(alpha = if (isDarkSurface) 0.03f else 0.02f)
                val headerBg = style.textColor.copy(alpha = if (isDarkSurface) 0.095f else 0.075f)
                val borderColor = style.textColor.copy(alpha = 0.18f)
                val headerDividerColor = style.textColor.copy(alpha = 0.20f)
                val radiusPx = 8.dp.toPx()
                val cardPath = roundedRectPath(
                    left = 0f,
                    top = top,
                    right = cardRight,
                    bottom = bottom,
                    topLeftRadius = radiusPx,
                    topRightRadius = radiusPx,
                    bottomRightRadius = radiusPx,
                    bottomLeftRadius = radiusPx,
                )
                val headerLastLine = safeLine((deco.headerEndOffset - 1).coerceAtLeast(deco.startOffset))
                val headerBottom = (layout.getLineBottom(headerLastLine) + 1.5.dp.toPx()).coerceIn(top + 1f, bottom)

                drawPath(path = cardPath, color = surfaceBg)
                clipPath(cardPath) {
                    drawRect(
                        color = headerBg,
                        topLeft = Offset(0f, top),
                        size = Size(cardRight, headerBottom - top),
                    )
                    if (headerBottom < bottom - 1.dp.toPx()) {
                        drawRect(
                            color = headerDividerColor,
                            topLeft = Offset(0f, headerBottom),
                            size = Size(cardRight, 1.dp.toPx()),
                        )
                    }
                }
                drawPath(
                    path = cardPath,
                    color = borderColor,
                    style = Stroke(width = 0.8.dp.toPx()),
                )
            }
        }
    }
}

private fun DrawScope.drawInlineDecorations(
    decorations: List<ComposerMarkdownInlineDecoration>,
    layout: TextLayoutResult,
    textLen: Int,
    style: ComposerMarkdownVisualStyle,
    isDarkSurface: Boolean,
) {
    if (decorations.isEmpty()) return

    val pillBg = style.textColor.copy(alpha = if (isDarkSurface) 0.115f else 0.075f)
    val pillBorder = style.textColor.copy(alpha = if (isDarkSurface) 0.15f else 0.11f)
    val kbdBg = style.textColor.copy(alpha = if (isDarkSurface) 0.14f else 0.08f)
    val kbdBorder = style.textColor.copy(alpha = if (isDarkSurface) 0.30f else 0.24f)
    val highlightBg = if (isDarkSurface) Color(0x52FACC15) else Color(0x70FEF08A)
    val spoilerBg = style.textColor.copy(alpha = if (isDarkSurface) 0.20f else 0.16f)
    val spoilerDotColor = style.textColor.copy(alpha = if (isDarkSurface) 0.28f else 0.22f)

    val cornerPx = 4.5.dp.toPx()
    val pillRadius = CornerRadius(cornerPx, cornerPx)
    val highlightRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx())
    val kbdRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    val strokePx = 0.65.dp.toPx()
    val kbdStrokePx = 0.85.dp.toPx()
    val bevelPx = 1.4.dp.toPx()
    val vPadPx = 1.dp.toPx()
    val hPadPx = 1.5.dp.toPx()
    val lineInsetPx = 0.5.dp.toPx()
    val dotStep = 5.5.dp.toPx()
    val dotRadius = 0.9.dp.toPx()

    fun forEachSegment(
        startRaw: Int,
        endRaw: Int,
        drawSegment: (left: Float, top: Float, width: Float, height: Float) -> Unit,
    ) {
        if (startRaw >= endRaw || startRaw >= textLen) return
        val start = startRaw.coerceIn(0, textLen - 1)
        val end = endRaw.coerceIn(start + 1, textLen)
        val firstLine = layout.getLineForOffset(start)
        val lastLine = layout.getLineForOffset((end - 1).coerceAtLeast(start))
        for (line in firstLine..lastLine) {
            val segStart = maxOf(start, layout.getLineStart(line))
            val segEnd = minOf(end, layout.getLineEnd(line, visibleEnd = true))
            if (segEnd <= segStart) continue
            var minLeft = Float.POSITIVE_INFINITY
            var maxRight = Float.NEGATIVE_INFINITY
            var minTop = Float.POSITIVE_INFINITY
            var maxBottom = Float.NEGATIVE_INFINITY
            for (idx in segStart until segEnd) {
                val box = layout.getBoundingBox(idx)
                if (box.right > box.left) {
                    if (box.left < minLeft) minLeft = box.left
                    if (box.right > maxRight) maxRight = box.right
                    if (box.top < minTop) minTop = box.top
                    if (box.bottom > maxBottom) maxBottom = box.bottom
                }
            }
            if (!minLeft.isFinite() || maxRight <= minLeft) continue
            val lineTop = layout.getLineTop(line) + lineInsetPx
            val lineBottom = layout.getLineBottom(line) - lineInsetPx
            val rectTop = (minTop - vPadPx).coerceAtLeast(lineTop)
            val rectBottom = (maxBottom + vPadPx).coerceAtMost(lineBottom)
            val finalTop = if (rectBottom > rectTop) rectTop else lineTop
            val finalBottom = if (rectBottom > rectTop) rectBottom else lineBottom
            val rectLeft = (minLeft - hPadPx).coerceAtLeast(0f)
            val rectRight = (maxRight + hPadPx).coerceAtMost(size.width)
            if (rectRight <= rectLeft) continue
            drawSegment(
                rectLeft,
                finalTop,
                (rectRight - rectLeft).coerceAtLeast(1f),
                (finalBottom - finalTop).coerceAtLeast(1f),
            )
        }
    }

    for (deco in decorations) {
        when (deco) {
            is ComposerMarkdownInlineDecoration.Highlight -> {
                forEachSegment(deco.start, deco.end) { l, t, w, h ->
                    drawRoundRect(
                        color = highlightBg,
                        topLeft = Offset(l, t),
                        size = Size(w, h),
                        cornerRadius = highlightRadius,
                    )
                }
            }

            is ComposerMarkdownInlineDecoration.InlineCode -> {
                forEachSegment(deco.start, deco.end) { l, t, w, h ->
                    drawRoundRect(
                        color = pillBg,
                        topLeft = Offset(l, t),
                        size = Size(w, h),
                        cornerRadius = pillRadius,
                    )
                    drawRoundRect(
                        color = pillBorder,
                        topLeft = Offset(l, t),
                        size = Size(w, h),
                        cornerRadius = pillRadius,
                        style = Stroke(width = strokePx),
                    )
                }
            }

            is ComposerMarkdownInlineDecoration.KeyboardKey -> {
                forEachSegment(deco.start, deco.end) { l, t, w, h ->
                    drawRoundRect(
                        color = kbdBorder,
                        topLeft = Offset(l, t + bevelPx),
                        size = Size(w, h),
                        cornerRadius = kbdRadius,
                    )
                    drawRoundRect(
                        color = kbdBg,
                        topLeft = Offset(l, t),
                        size = Size(w, h),
                        cornerRadius = kbdRadius,
                    )
                    drawRoundRect(
                        color = kbdBorder,
                        topLeft = Offset(l, t),
                        size = Size(w, h),
                        cornerRadius = kbdRadius,
                        style = Stroke(width = kbdStrokePx),
                    )
                }
            }

            is ComposerMarkdownInlineDecoration.Spoiler -> {
                forEachSegment(deco.start, deco.end) { l, t, w, h ->
                    drawRoundRect(
                        color = spoilerBg,
                        topLeft = Offset(l, t),
                        size = Size(w, h),
                        cornerRadius = pillRadius,
                    )
                    var rowIdx = 0
                    var y = t + dotStep * 0.45f
                    while (y < t + h - dotRadius) {
                        var x = l + (if (rowIdx % 2 == 0) dotStep * 0.45f else dotStep * 0.95f)
                        while (x < l + w - dotRadius) {
                            drawCircle(
                                color = spoilerDotColor,
                                radius = dotRadius,
                                center = Offset(x, y),
                            )
                            x += dotStep
                        }
                        y += dotStep * 0.72f
                        rowIdx++
                    }
                }
            }
        }
    }
}

private fun roundedRectPath(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    topLeftRadius: Float,
    topRightRadius: Float,
    bottomRightRadius: Float,
    bottomLeftRadius: Float,
): Path = Path().apply {
    addRoundRect(
        RoundRect(
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            topLeftCornerRadius = CornerRadius(topLeftRadius, topLeftRadius),
            topRightCornerRadius = CornerRadius(topRightRadius, topRightRadius),
            bottomRightCornerRadius = CornerRadius(bottomRightRadius, bottomRightRadius),
            bottomLeftCornerRadius = CornerRadius(bottomLeftRadius, bottomLeftRadius),
        ),
    )
}

private fun DrawScope.drawMiniQuoteGlyph(
    color: Color,
    topRight: Offset,
    glyphSizePx: Float,
) {
    // Two crisp compact quotation marks in the top-right corner of outer blockquotes
    val left = topRight.x - glyphSizePx
    val top = topRight.y
    val markW = glyphSizePx * 0.38f
    val gap = glyphSizePx * 0.24f
    val strokeW = (glyphSizePx * 0.14f).coerceAtLeast(1.dp.toPx())
    for (idx in 0..1) {
        val mx = left + idx * (markW + gap)
        val dotR = markW * 0.45f
        drawCircle(
            color = color,
            radius = dotR,
            center = Offset(mx + dotR, top + glyphSizePx * 0.35f),
        )
        val tail = Path().apply {
            moveTo(mx + dotR * 1.6f, top + glyphSizePx * 0.40f)
            quadraticTo(
                mx + dotR * 1.4f,
                top + glyphSizePx * 0.85f,
                mx + dotR * 0.3f,
                top + glyphSizePx * 0.92f,
            )
        }
        drawPath(
            path = tail,
            color = color,
            style = Stroke(width = strokeW, cap = StrokeCap.Round),
        )
    }
}
