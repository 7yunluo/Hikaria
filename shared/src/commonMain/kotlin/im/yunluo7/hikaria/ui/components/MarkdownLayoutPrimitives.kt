// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max

private object MarkdownSiblingWidthStretchTag : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this
}

/**
 * Marks a divider-only Markdown block (such as [HorizontalRule]) so [MarkdownBlocksLayout]
 * stretches it to match the widest sibling content block instead of forcing the parent
 * chat bubble to expand to its maximum allowed width.
 */
fun Modifier.markdownStretchToSiblingWidth(): Modifier = this.then(MarkdownSiblingWidthStretchTag)

/**
 * Vertical layout for Markdown blocks that wraps its natural content width tightly while
 * allowing divider-only children tagged with [markdownStretchToSiblingWidth] to span the
 * widest sibling block without inflating narrow chat bubbles.
 */
@Composable
fun MarkdownBlocksLayout(
    verticalSpacing: Dp = 7.dp,
    minStretchWidth: Dp = 84.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier,
        content = content,
    ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        }
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val spacingPx = verticalSpacing.roundToPx()
        val placeables = arrayOfNulls<Placeable>(measurables.size)
        var maxContentW = constraints.minWidth

        // Pass 1: measure all regular content blocks with loose width
        for (i in measurables.indices) {
            if (measurables[i].parentData === MarkdownSiblingWidthStretchTag) continue
            val p = measurables[i].measure(loose)
            placeables[i] = p
            if (p.width > maxContentW) maxContentW = p.width
        }

        // Pass 2: measure divider-only blocks to match widest sibling block (without blowing up narrow bubbles)
        val stretchW = maxContentW
            .coerceAtLeast(minStretchWidth.roundToPx())
            .coerceAtMost(constraints.maxWidth)
        for (i in measurables.indices) {
            if (placeables[i] != null) continue
            val p = measurables[i].measure(
                Constraints(
                    minWidth = stretchW,
                    maxWidth = stretchW,
                    minHeight = 0,
                    maxHeight = constraints.maxHeight,
                ),
            )
            placeables[i] = p
            if (p.width > maxContentW) maxContentW = p.width
        }

        val totalW = maxContentW.coerceIn(constraints.minWidth, constraints.maxWidth)
        var totalH = 0
        for (i in placeables.indices) {
            val p = placeables[i] ?: continue
            totalH += p.height
            if (i < placeables.lastIndex) totalH += spacingPx
        }
        val finalH = totalH.coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(totalW, finalH) {
            var y = 0
            for (i in placeables.indices) {
                val p = placeables[i] ?: continue
                p.placeRelative(0, y)
                y += p.height + spacingPx
            }
        }
    }
}

/**
 * Single-pass compact card layout for fenced code blocks: sizes itself to
 * `max(headerNaturalWidth, bodyWidth, minWidth)` clamped to `constraints.maxWidth`,
 * keeping short code snippets compact while letting long code expand and scroll horizontally.
 */
@Composable
fun MarkdownCompactCodeCardLayout(
    showHeader: Boolean,
    headerBg: Color,
    dividerColor: Color,
    minWidth: Dp = 128.dp,
    headerHorizontalPadding: Dp = 12.dp,
    headerVerticalPadding: Dp = 6.dp,
    headerItemGap: Dp = 16.dp,
    modifier: Modifier = Modifier,
    languageLabel: @Composable () -> Unit,
    copyAction: @Composable () -> Unit,
    codeBody: @Composable () -> Unit,
) {
    val headerGeom = remember { intArrayOf(0, 0) } // [headerHeightPx, dividerHeightPx]
    Layout(
        modifier = modifier.drawBehind {
            val headerH = headerGeom[0].toFloat()
            val dividerH = headerGeom[1].toFloat()
            if (showHeader && headerH > 0f) {
                drawRect(
                    color = headerBg,
                    topLeft = Offset.Zero,
                    size = Size(size.width, headerH),
                )
                if (dividerH > 0f) {
                    drawRect(
                        color = dividerColor,
                        topLeft = Offset(0f, headerH),
                        size = Size(size.width, dividerH),
                    )
                }
            }
        },
        content = {
            Box { if (showHeader) languageLabel() }
            Box { if (showHeader) copyAction() }
            Box { codeBody() }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val langP = measurables[0].measure(loose)
        val copyP = measurables[1].measure(loose)
        val bodyP = measurables[2].measure(loose)

        val hPadPx = headerHorizontalPadding.roundToPx()
        val vPadPx = headerVerticalPadding.roundToPx()
        val gapPx = headerItemGap.roundToPx()

        val headerNaturalW = if (showHeader) {
            hPadPx * 2 + langP.width + if (copyP.width > 0) gapPx + copyP.width else 0
        } else {
            0
        }
        val headerH = if (showHeader) {
            max(langP.height, copyP.height) + vPadPx * 2
        } else {
            0
        }
        val dividerH = if (showHeader) 0.75.dp.roundToPx().coerceAtLeast(1) else 0
        val minW = if (showHeader) minWidth.roundToPx() else 0

        val cardW = maxOf(headerNaturalW, bodyP.width, minW)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val totalH = (headerH + dividerH + bodyP.height)
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        headerGeom[0] = headerH
        headerGeom[1] = dividerH

        layout(cardW, totalH) {
            if (showHeader) {
                langP.placeRelative(
                    x = hPadPx,
                    y = (headerH - langP.height) / 2,
                )
                if (copyP.width > 0) {
                    copyP.placeRelative(
                        x = (cardW - hPadPx - copyP.width).coerceAtLeast(hPadPx + langP.width),
                        y = (headerH - copyP.height) / 2,
                    )
                }
            }
            bodyP.placeRelative(0, headerH + dividerH)
        }
    }
}
