// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.protocol.MermaidDiagram
import im.yunluo7.hikaria.protocol.MermaidDiagramParser
import im.yunluo7.hikaria.protocol.MermaidEdgeArrowHead
import im.yunluo7.hikaria.protocol.MermaidEdgeLineStyle
import im.yunluo7.hikaria.protocol.MermaidFlowShape
import im.yunluo7.hikaria.protocol.MermaidParticipantKind
import im.yunluo7.hikaria.protocol.MermaidSeqArrowKind
import im.yunluo7.hikaria.protocol.MermaidSeqBlockKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val MermaidCardShape = RoundedCornerShape(10.dp)
private val MermaidActionPillShape = RoundedCornerShape(6.dp)
private val MermaidNoticeShape = RoundedCornerShape(7.dp)

@Immutable
private data class MermaidVisualPalette(
    val isDarkSurface: Boolean,
    val cardBackground: Color,
    val headerBackground: Color,
    val cardBorder: Color,
    val badgeText: Color,
    val actionBackground: Color,
    val actionText: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val nodeFill: Color,
    val decisionFill: Color,
    val nodeStroke: Color,
    val subgraphFill: Color,
    val subgraphStroke: Color,
    val subgraphTitleText: Color,
    val edgeStroke: Color,
    val edgeLabelFill: Color,
    val edgeLabelBorder: Color,
    val edgeLabelText: Color,
    val lifelineStroke: Color,
    val activationFill: Color,
    val activationStroke: Color,
    val noteFill: Color,
    val noteBorder: Color,
    val noteText: Color,
    val controlBlockFill: Color,
    val controlBlockBorder: Color,
    val controlTagFill: Color,
    val controlTagText: Color,
    val pieColors: List<Color>,
    val pieSeparator: Color,
)

private fun buildMermaidPalette(
    textColor: Color,
    accentColor: Color,
    surfaceColor: Color,
    borderColor: Color,
    isOutgoing: Boolean,
): MermaidVisualPalette {
    val isDarkSurface = textColor.luminance() > 0.5f
    val resolvedCardBg = when {
        surfaceColor != Color.Unspecified -> surfaceColor
        isOutgoing && isDarkSurface -> Color.Black.copy(alpha = 0.18f)
        isDarkSurface -> Color.Black.copy(alpha = 0.24f)
        else -> textColor.copy(alpha = 0.035f)
    }
    val resolvedBorder = if (borderColor != Color.Unspecified) borderColor else textColor.copy(alpha = 0.14f)
    val resolvedHeaderBg = when {
        isOutgoing && isDarkSurface -> Color.White.copy(alpha = 0.10f)
        isDarkSurface -> textColor.copy(alpha = 0.075f)
        else -> textColor.copy(alpha = 0.055f)
    }

    val pieColors = if (isDarkSurface) {
        listOf(
            Color(0xFF60A5FA),
            Color(0xFF34D399),
            Color(0xFFFBBF24),
            Color(0xFFA78BFA),
            Color(0xFFFB7185),
            Color(0xFF22D3EE),
            Color(0xFFF472B6),
            Color(0xFFA3E635),
        )
    } else {
        listOf(
            Color(0xFF2563EB),
            Color(0xFF059669),
            Color(0xFFD97706),
            Color(0xFF7C3AED),
            Color(0xFFE11D48),
            Color(0xFF0891B2),
            Color(0xFFDB2777),
            Color(0xFF65A30D),
        )
    }

    return when {
        isOutgoing && isDarkSurface -> MermaidVisualPalette(
            isDarkSurface = true,
            cardBackground = resolvedCardBg,
            headerBackground = resolvedHeaderBg,
            cardBorder = resolvedBorder,
            badgeText = textColor.copy(alpha = 0.84f),
            actionBackground = Color.White.copy(alpha = 0.15f),
            actionText = textColor.copy(alpha = 0.94f),
            primaryText = textColor,
            secondaryText = textColor.copy(alpha = 0.78f),
            accent = textColor,
            nodeFill = Color.White.copy(alpha = 0.15f),
            decisionFill = Color.White.copy(alpha = 0.21f),
            nodeStroke = Color.White.copy(alpha = 0.66f),
            subgraphFill = Color.White.copy(alpha = 0.07f),
            subgraphStroke = Color.White.copy(alpha = 0.36f),
            subgraphTitleText = textColor.copy(alpha = 0.90f),
            edgeStroke = Color.White.copy(alpha = 0.86f),
            edgeLabelFill = Color(0xFF141B26).copy(alpha = 0.76f),
            edgeLabelBorder = Color.White.copy(alpha = 0.28f),
            edgeLabelText = Color.White,
            lifelineStroke = Color.White.copy(alpha = 0.40f),
            activationFill = Color.White.copy(alpha = 0.24f),
            activationStroke = Color.White.copy(alpha = 0.78f),
            noteFill = Color(0xFF2D2716).copy(alpha = 0.86f),
            noteBorder = Color(0xFFE8CA72).copy(alpha = 0.78f),
            noteText = Color(0xFFFFF6D6),
            controlBlockFill = Color.White.copy(alpha = 0.065f),
            controlBlockBorder = Color.White.copy(alpha = 0.40f),
            controlTagFill = Color.White.copy(alpha = 0.22f),
            controlTagText = Color.White,
            pieColors = pieColors,
            pieSeparator = Color(0xFF121822).copy(alpha = 0.65f),
        )

        isDarkSurface -> MermaidVisualPalette(
            isDarkSurface = true,
            cardBackground = resolvedCardBg,
            headerBackground = resolvedHeaderBg,
            cardBorder = resolvedBorder,
            badgeText = textColor.copy(alpha = 0.74f),
            actionBackground = textColor.copy(alpha = 0.10f),
            actionText = textColor.copy(alpha = 0.90f),
            primaryText = textColor,
            secondaryText = textColor.copy(alpha = 0.72f),
            accent = accentColor,
            nodeFill = Color(0xFF1F2735),
            decisionFill = Color(0xFF29243C),
            nodeStroke = accentColor.copy(alpha = 0.74f),
            subgraphFill = accentColor.copy(alpha = 0.075f),
            subgraphStroke = accentColor.copy(alpha = 0.38f),
            subgraphTitleText = accentColor.copy(alpha = 0.92f),
            edgeStroke = textColor.copy(alpha = 0.76f),
            edgeLabelFill = Color(0xFF171D28),
            edgeLabelBorder = textColor.copy(alpha = 0.22f),
            edgeLabelText = textColor.copy(alpha = 0.94f),
            lifelineStroke = textColor.copy(alpha = 0.34f),
            activationFill = accentColor.copy(alpha = 0.28f),
            activationStroke = accentColor.copy(alpha = 0.82f),
            noteFill = Color(0xFF39321C),
            noteBorder = Color(0xFFC2A34C),
            noteText = Color(0xFFFFF4CC),
            controlBlockFill = accentColor.copy(alpha = 0.07f),
            controlBlockBorder = accentColor.copy(alpha = 0.42f),
            controlTagFill = accentColor.copy(alpha = 0.24f),
            controlTagText = textColor,
            pieColors = pieColors,
            pieSeparator = Color(0xFF161B24),
        )

        else -> MermaidVisualPalette(
            isDarkSurface = false,
            cardBackground = resolvedCardBg,
            headerBackground = resolvedHeaderBg,
            cardBorder = resolvedBorder,
            badgeText = textColor.copy(alpha = 0.68f),
            actionBackground = textColor.copy(alpha = 0.085f),
            actionText = textColor.copy(alpha = 0.88f),
            primaryText = textColor,
            secondaryText = textColor.copy(alpha = 0.68f),
            accent = accentColor,
            nodeFill = Color(0xFFFFFFFF).copy(alpha = 0.95f),
            decisionFill = Color(0xFFFFFBF0),
            nodeStroke = accentColor.copy(alpha = 0.62f),
            subgraphFill = accentColor.copy(alpha = 0.055f),
            subgraphStroke = accentColor.copy(alpha = 0.32f),
            subgraphTitleText = accentColor,
            edgeStroke = textColor.copy(alpha = 0.68f),
            edgeLabelFill = Color(0xFFFAFBFE),
            edgeLabelBorder = textColor.copy(alpha = 0.16f),
            edgeLabelText = textColor.copy(alpha = 0.92f),
            lifelineStroke = textColor.copy(alpha = 0.30f),
            activationFill = accentColor.copy(alpha = 0.18f),
            activationStroke = accentColor.copy(alpha = 0.72f),
            noteFill = Color(0xFFFFF8DC),
            noteBorder = Color(0xFFD1AE4E),
            noteText = Color(0xFF3E310B),
            controlBlockFill = accentColor.copy(alpha = 0.045f),
            controlBlockBorder = accentColor.copy(alpha = 0.38f),
            controlTagFill = accentColor.copy(alpha = 0.14f),
            controlTagText = accentColor,
            pieColors = pieColors,
            pieSeparator = Color(0xFFFFFFFF),
        )
    }
}

internal fun parseMermaidCssColor(raw: String?): Color? {
    val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    parseTexCssColor(clean)?.let { return it }
    val lower = clean.lowercase()
    if (lower.startsWith("rgb(") && lower.endsWith(")")) {
        val parts = lower.substring(4, lower.length - 1).split(',').map { it.trim() }
        if (parts.size == 3) {
            val r = parts[0].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val g = parts[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val b = parts[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
            return Color(r, g, b)
        }
    }
    if (lower.startsWith("rgba(") && lower.endsWith(")")) {
        val parts = lower.substring(5, lower.length - 1).split(',').map { it.trim() }
        if (parts.size == 4) {
            val r = parts[0].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val g = parts[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val b = parts[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val a = parts[3].toFloatOrNull()?.coerceIn(0f, 1f) ?: return null
            return Color(r / 255f, g / 255f, b / 255f, a)
        }
    }
    return when (lower) {
        "lightblue" -> Color(0xFFADD8E6)
        "lightgreen" -> Color(0xFF90EE90)
        "lightyellow" -> Color(0xFFFFFFE0)
        "lightpink" -> Color(0xFFFFB6C1)
        "lightgray", "lightgrey" -> Color(0xFFD3D3D3)
        "darkgray", "darkgrey" -> Color(0xFFA9A9A9)
        "coral" -> Color(0xFFFF7F50)
        "salmon" -> Color(0xFFFA8072)
        "tomato" -> Color(0xFFFF6347)
        "gold" -> Color(0xFFFFD700)
        "lavender" -> Color(0xFFE6E6FA)
        "crimson" -> Color(0xFFDC143C)
        "indigo" -> Color(0xFF4B0082)
        "skyblue" -> Color(0xFF87CEEB)
        "dodgerblue" -> Color(0xFF1E90FF)
        "forestgreen" -> Color(0xFF228B22)
        "seagreen" -> Color(0xFF2E8B57)
        "lime" -> Color(0xFF32CD32)
        "violet" -> Color(0xFFEE82EE)
        "plum" -> Color(0xFFDDA0DD)
        "khaki" -> Color(0xFFF0E68C)
        "wheat" -> Color(0xFFF5DEB3)
        "beige" -> Color(0xFFF5F5DC)
        "ivory" -> Color(0xFFFFFFF0)
        "transparent" -> Color.Transparent
        else -> null
    }
}

private fun contrastingTextForFill(fill: Color, fallback: Color): Color {
    if (fill.alpha < 0.25f) return fallback
    return if (fill.luminance() > 0.48f) Color(0xFF181C24) else Color(0xFFF8FAFC)
}

/**
 * Renders a Mermaid diagram (flowchart/graph, sequence diagram, state diagram, pie chart)
 * natively on Compose Canvas across Android and Desktop, preserving compact adaptive bubble
 * sizing while allowing wide diagrams to scroll horizontally (or scale-to-fit in static export).
 */
@Composable
fun MarkdownMermaidView(
    source: String,
    textColor: Color,
    accentColor: Color,
    surfaceColor: Color = Color.Unspecified,
    borderColor: Color = Color.Unspecified,
    isOutgoing: Boolean = false,
    baseFontSizeSp: Float = 14f,
    appFontFamily: FontFamily = FontFamily.Default,
    previewMode: Boolean = false,
    staticExportMode: Boolean = false,
    onCopySource: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val diagram = remember(source) { MermaidDiagramParser.parse(source) }
    val palette = remember(textColor, accentColor, surfaceColor, borderColor, isOutgoing) {
        buildMermaidPalette(
            textColor = textColor,
            accentColor = accentColor,
            surfaceColor = surfaceColor,
            borderColor = borderColor,
            isOutgoing = isOutgoing,
        )
    }

    val isRenderable = diagram is MermaidDiagram.Flowchart ||
        diagram is MermaidDiagram.Sequence ||
        diagram is MermaidDiagram.Pie

    var showRawSource by remember(source) { mutableStateOf(false) }
    var copied by remember(source) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val badgeLabel = remember(diagram) {
        when (diagram) {
            is MermaidDiagram.Flowchart -> if (diagram.isStateDiagram) "Mermaid · 状态图" else "Mermaid · 流程图"
            is MermaidDiagram.Sequence -> "Mermaid · 时序图"
            is MermaidDiagram.Pie -> "Mermaid · 饼图"
            is MermaidDiagram.Unsupported -> "Mermaid · ${diagram.diagramType}"
            is MermaidDiagram.ParseError -> "Mermaid"
        }
    }

    val effectiveShowSource = !isRenderable || (!staticExportMode && showRawSource)

    MermaidAdaptiveCardLayout(
        headerBg = palette.headerBackground,
        dividerColor = palette.cardBorder,
        minWidth = 152.dp,
        modifier = modifier
            .clip(MermaidCardShape)
            .background(palette.cardBackground)
            .border(0.8.dp, palette.cardBorder, MermaidCardShape),
        badgeContent = {
            DisableSelection {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    MermaidHeaderIcon(
                        color = palette.badgeText,
                        modifier = Modifier.size(12.dp),
                    )
                    BasicText(
                        text = badgeLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = palette.badgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = appFontFamily,
                        ),
                    )
                }
            }
        },
        actionsContent = {
            if (!staticExportMode) {
                DisableSelection {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isRenderable) {
                            Box(
                                modifier = Modifier
                                    .clip(MermaidActionPillShape)
                                    .background(palette.actionBackground)
                                    .clickable(enabled = !previewMode) {
                                        showRawSource = !showRawSource
                                    }
                                    .padding(horizontal = 8.dp, vertical = 2.5.dp),
                            ) {
                                BasicText(
                                    text = if (showRawSource) "图表" else "源码",
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = palette.actionText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = appFontFamily,
                                    ),
                                )
                            }
                        }
                        if (onCopySource != null) {
                            Box(
                                modifier = Modifier
                                    .clip(MermaidActionPillShape)
                                    .background(palette.actionBackground)
                                    .clickable(enabled = !previewMode) {
                                        onCopySource(source)
                                        copied = true
                                        scope.launch {
                                            delay(1200L)
                                            copied = false
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 2.5.dp),
                            ) {
                                BasicText(
                                    text = if (copied) "已复制" else "复制",
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = palette.actionText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = appFontFamily,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        },
        bodyContent = {
            if (effectiveShowSource) {
                MermaidFallbackSourceBody(
                    diagram = diagram,
                    palette = palette,
                    baseFontSizeSp = baseFontSizeSp,
                    appFontFamily = appFontFamily,
                    staticExportMode = staticExportMode,
                )
            } else {
                val diagramContent: @Composable () -> Unit = {
                    when (diagram) {
                        is MermaidDiagram.Flowchart -> {
                            val layout = remember(diagram, baseFontSizeSp) {
                                MermaidDiagramLayoutEngine.layoutFlowchart(diagram, baseFontSizeSp)
                            }
                            MermaidFlowchartCanvas(
                                layout = layout,
                                palette = palette,
                                baseFontSizeSp = baseFontSizeSp,
                                appFontFamily = appFontFamily,
                            )
                        }

                        is MermaidDiagram.Sequence -> {
                            val layout = remember(diagram, baseFontSizeSp) {
                                MermaidDiagramLayoutEngine.layoutSequence(diagram, baseFontSizeSp)
                            }
                            MermaidSequenceCanvas(
                                layout = layout,
                                palette = palette,
                                baseFontSizeSp = baseFontSizeSp,
                                appFontFamily = appFontFamily,
                            )
                        }

                        is MermaidDiagram.Pie -> {
                            val layout = remember(diagram, baseFontSizeSp) {
                                MermaidDiagramLayoutEngine.layoutPie(diagram, baseFontSizeSp)
                            }
                            MermaidPieCanvas(
                                layout = layout,
                                palette = palette,
                                baseFontSizeSp = baseFontSizeSp,
                                appFontFamily = appFontFamily,
                            )
                        }
                    }
                }

                if (staticExportMode) {
                    FitToWidthMermaidBox(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    ) {
                        diagramContent()
                    }
                } else {
                    val scrollState = rememberScrollState()
                    Box(
                        modifier = Modifier
                            .horizontalScroll(scrollState)
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                    ) {
                        diagramContent()
                    }
                }
            }
        },
    )
}

@Composable
private fun MermaidAdaptiveCardLayout(
    headerBg: Color,
    dividerColor: Color,
    minWidth: Dp = 152.dp,
    headerHorizontalPadding: Dp = 11.dp,
    headerVerticalPadding: Dp = 6.dp,
    headerItemGap: Dp = 14.dp,
    modifier: Modifier = Modifier,
    badgeContent: @Composable () -> Unit,
    actionsContent: @Composable () -> Unit,
    bodyContent: @Composable () -> Unit,
) {
    val headerGeom = remember { intArrayOf(0, 0) }
    Layout(
        modifier = modifier.drawBehind {
            val headerH = headerGeom[0].toFloat()
            val dividerH = headerGeom[1].toFloat()
            if (headerH > 0f) {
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
            Box { badgeContent() }
            Box { actionsContent() }
            Box { bodyContent() }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val actionsP = measurables[1].measure(loose)
        val bodyP = measurables[2].measure(loose)

        val hPadPx = headerHorizontalPadding.roundToPx()
        val vPadPx = headerVerticalPadding.roundToPx()
        val gapPx = headerItemGap.roundToPx()

        val maxBadgeW = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth - hPadPx * 2 - (if (actionsP.width > 0) actionsP.width + gapPx else 0))
                .coerceAtLeast(24)
        } else {
            Constraints.Infinity
        }
        val badgeP = measurables[0].measure(
            Constraints(
                minWidth = 0,
                maxWidth = maxBadgeW,
                minHeight = 0,
                maxHeight = loose.maxHeight,
            ),
        )

        val headerNaturalW = hPadPx * 2 + badgeP.width + if (actionsP.width > 0) gapPx + actionsP.width else 0
        val headerH = max(badgeP.height, actionsP.height) + vPadPx * 2
        val dividerH = 0.75.dp.roundToPx().coerceAtLeast(1)
        val minW = minWidth.roundToPx()

        val cardW = maxOf(headerNaturalW, bodyP.width, minW)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val totalH = (headerH + dividerH + bodyP.height)
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        headerGeom[0] = headerH
        headerGeom[1] = dividerH

        layout(cardW, totalH) {
            badgeP.placeRelative(
                x = hPadPx,
                y = (headerH - badgeP.height) / 2,
            )
            if (actionsP.width > 0) {
                actionsP.placeRelative(
                    x = (cardW - hPadPx - actionsP.width).coerceAtLeast(hPadPx + badgeP.width + 4),
                    y = (headerH - actionsP.height) / 2,
                )
            }
            val bodyX = ((cardW - bodyP.width) / 2).coerceAtLeast(0)
            bodyP.placeRelative(bodyX, headerH + dividerH)
        }
    }
}

@Composable
private fun FitToWidthMermaidBox(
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
            (maxW.toFloat() / naturalW.toFloat()).coerceIn(0.36f, 1f)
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
private fun MermaidHeaderIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Compact 3-node flowchart glyph
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.30f, h * 0.08f),
            size = Size(w * 0.40f, h * 0.28f),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
            style = stroke,
        )
        drawLine(
            color = color,
            start = Offset(w * 0.50f, h * 0.36f),
            end = Offset(w * 0.50f, h * 0.54f),
            strokeWidth = 1.15.dp.toPx(),
        )
        drawLine(
            color = color,
            start = Offset(w * 0.24f, h * 0.54f),
            end = Offset(w * 0.76f, h * 0.54f),
            strokeWidth = 1.15.dp.toPx(),
        )
        drawLine(
            color = color,
            start = Offset(w * 0.24f, h * 0.54f),
            end = Offset(w * 0.24f, h * 0.66f),
            strokeWidth = 1.15.dp.toPx(),
        )
        drawLine(
            color = color,
            start = Offset(w * 0.76f, h * 0.54f),
            end = Offset(w * 0.76f, h * 0.66f),
            strokeWidth = 1.15.dp.toPx(),
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.06f, h * 0.66f),
            size = Size(w * 0.36f, h * 0.26f),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
            style = stroke,
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.58f, h * 0.66f),
            size = Size(w * 0.36f, h * 0.26f),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
            style = stroke,
        )
    }
}

@Composable
private fun MermaidFallbackSourceBody(
    diagram: MermaidDiagram,
    palette: MermaidVisualPalette,
    baseFontSizeSp: Float,
    appFontFamily: FontFamily,
    staticExportMode: Boolean,
) {
    val notice = when (diagram) {
        is MermaidDiagram.Unsupported -> "暂不支持 ${diagram.diagramType} 图表可视化，已展示源码"
        is MermaidDiagram.ParseError -> "${diagram.message}，已展示源码"
        else -> null
    }
    val codeStyle = remember(palette.primaryText, baseFontSizeSp) {
        TextStyle(
            color = palette.primaryText,
            fontFamily = FontFamily.Monospace,
            fontSize = (baseFontSizeSp * 0.85f).sp,
            lineHeight = (baseFontSizeSp * 1.32f).sp,
        )
    }

    Column(
        modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (notice != null) {
            Box(
                modifier = Modifier
                    .clip(MermaidNoticeShape)
                    .background(palette.actionBackground)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                BasicText(
                    text = notice,
                    style = TextStyle(
                        color = palette.secondaryText,
                        fontSize = (baseFontSizeSp * 0.80f).sp,
                        fontFamily = appFontFamily,
                    ),
                )
            }
        }
        val trimmedCode = diagram.rawSource.trim()
        if (staticExportMode) {
            BasicText(
                text = trimmedCode,
                style = codeStyle,
                softWrap = true,
            )
        } else {
            Box(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                BasicText(
                    text = trimmedCode,
                    style = codeStyle,
                    softWrap = false,
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Flowchart / State Diagram Canvas Renderer
// -----------------------------------------------------------------------------

@Composable
private fun MermaidFlowchartCanvas(
    layout: MermaidFlowchartLayout,
    palette: MermaidVisualPalette,
    baseFontSizeSp: Float,
    appFontFamily: FontFamily,
) {
    val textMeasurer = rememberTextMeasurer()
    val nodeFontSp = (baseFontSizeSp * 0.88f).coerceIn(11f, 14.5f)
    val edgeFontSp = (baseFontSizeSp * 0.78f).coerceIn(10f, 13f)
    val titleFontSp = (baseFontSizeSp * 0.98f).coerceIn(12f, 16f)
    val sgTitleFontSp = (baseFontSizeSp * 0.80f).coerceIn(10f, 13f)

    val titleStyle = remember(palette.primaryText, titleFontSp, appFontFamily) {
        TextStyle(
            color = palette.primaryText,
            fontSize = titleFontSp.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = appFontFamily,
            textAlign = TextAlign.Center,
        )
    }
    val sgTitleStyle = remember(palette.subgraphTitleText, sgTitleFontSp, appFontFamily) {
        TextStyle(
            color = palette.subgraphTitleText,
            fontSize = sgTitleFontSp.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = appFontFamily,
        )
    }
    val edgeLabelStyle = remember(palette.edgeLabelText, edgeFontSp, appFontFamily) {
        TextStyle(
            color = palette.edgeLabelText,
            fontSize = edgeFontSp.sp,
            lineHeight = (edgeFontSp * 1.25f).sp,
            fontWeight = FontWeight.Medium,
            fontFamily = appFontFamily,
            textAlign = TextAlign.Center,
        )
    }

    val edgePath = remember { Path() }

    Canvas(
        modifier = Modifier.size(
            width = layout.widthDp.dp,
            height = layout.heightDp.dp,
        ),
    ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val scale = density
        fun Float.toPxF(): Float = this * scale

        val dashedSubgraphEffect = PathEffect.dashPathEffect(floatArrayOf(5f.toPxF(), 4f.toPxF()))
        val dottedEdgeEffect = PathEffect.dashPathEffect(floatArrayOf(5f.toPxF(), 4f.toPxF()))
        val path = edgePath

        // 0. Optional Title
        val title = layout.title
        val titleCenter = layout.titleCenter
        if (title != null && titleCenter != null) {
            drawCenteredMeasuredText(
                textMeasurer = textMeasurer,
                text = title,
                style = titleStyle,
                centerX = titleCenter.x.toPxF(),
                centerY = titleCenter.y.toPxF(),
                maxWidthPx = (size.width - 24f.toPxF()).roundToInt().coerceAtLeast(1),
            )
        }

        // 1. Subgraphs (outer to inner)
        for (sg in layout.subgraphs) {
            val r = sg.rect
            val left = r.left.toPxF()
            val top = r.top.toPxF()
            val w = r.width.toPxF()
            val h = r.height.toPxF()
            val corner = CornerRadius(9f.toPxF())

            val customFill = parseMermaidCssColor(sg.subgraph.style?.fill)
            val customStroke = parseMermaidCssColor(sg.subgraph.style?.stroke)
            val customText = parseMermaidCssColor(sg.subgraph.style?.textColor)

            drawRoundRect(
                color = customFill?.copy(alpha = customFill.alpha.coerceAtMost(0.32f)) ?: palette.subgraphFill,
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = corner,
            )
            drawRoundRect(
                color = customStroke ?: palette.subgraphStroke,
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = corner,
                style = Stroke(
                    width = 1.15f.toPxF(),
                    pathEffect = if (layout.isStateDiagram) null else dashedSubgraphEffect,
                ),
            )
            if (sg.subgraph.title.isNotEmpty()) {
                val style = if (customText != null) sgTitleStyle.copy(color = customText) else sgTitleStyle
                val measured = textMeasurer.measure(
                    text = sg.subgraph.title,
                    style = style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = (w - 18f.toPxF()).roundToInt().coerceAtLeast(1)),
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(left + 10f.toPxF(), top + 6f.toPxF()),
                )
            }
        }

        // 2. Edges (curves + arrowheads; labels drawn in pass 4 so labels stay crisp above lines)
        for (edgeLayout in layout.edges) {
            val edge = edgeLayout.edge
            if (edge.lineStyle == MermaidEdgeLineStyle.INVISIBLE) continue
            val strokeW = when (edge.lineStyle) {
                MermaidEdgeLineStyle.THICK -> 2.6f.toPxF()
                else -> 1.45f.toPxF()
            }
            val effect = if (edge.lineStyle == MermaidEdgeLineStyle.DOTTED) dottedEdgeEffect else null

            for (seg in edgeLayout.segments) {
                path.reset()
                path.moveTo(seg.start.x.toPxF(), seg.start.y.toPxF())
                path.cubicTo(
                    seg.control1.x.toPxF(),
                    seg.control1.y.toPxF(),
                    seg.control2.x.toPxF(),
                    seg.control2.y.toPxF(),
                    seg.end.x.toPxF(),
                    seg.end.y.toPxF(),
                )
                drawPath(
                    path = path,
                    color = palette.edgeStroke,
                    style = Stroke(
                        width = strokeW,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = effect,
                    ),
                )
            }

            val firstSeg = edgeLayout.segments.firstOrNull()
            val lastSeg = edgeLayout.segments.lastOrNull()
            if (firstSeg != null && edge.startHead != MermaidEdgeArrowHead.NONE) {
                drawFlowEdgeHead(
                    tip = Offset(firstSeg.start.x.toPxF(), firstSeg.start.y.toPxF()),
                    angleRad = edgeLayout.startAngleRad,
                    head = edge.startHead,
                    color = palette.edgeStroke,
                    fillBg = palette.nodeFill,
                    scale = scale,
                )
            }
            if (lastSeg != null && edge.endHead != MermaidEdgeArrowHead.NONE) {
                drawFlowEdgeHead(
                    tip = Offset(lastSeg.end.x.toPxF(), lastSeg.end.y.toPxF()),
                    angleRad = edgeLayout.endAngleRad,
                    head = edge.endHead,
                    color = palette.edgeStroke,
                    fillBg = palette.nodeFill,
                    scale = scale,
                )
            }
        }

        // 3. Nodes (shapes + labels)
        for (nodeLayout in layout.nodes) {
            val node = nodeLayout.node
            val r = nodeLayout.rect
            val left = r.left.toPxF()
            val top = r.top.toPxF()
            val w = r.width.toPxF()
            val h = r.height.toPxF()

            val customFill = parseMermaidCssColor(node.style?.fill)
            val customStroke = parseMermaidCssColor(node.style?.stroke)
            val customText = parseMermaidCssColor(node.style?.textColor)

            val defaultFill = when (node.shape) {
                MermaidFlowShape.DIAMOND -> palette.decisionFill
                else -> palette.nodeFill
            }
            val fillColor = customFill ?: defaultFill
            val strokeColor = customStroke ?: palette.nodeStroke
            val labelColor = customText ?: if (customFill != null) {
                contrastingTextForFill(customFill, palette.primaryText)
            } else {
                palette.primaryText
            }
            val strokeWidthPx = (node.style?.strokeWidthDp ?: 1.4f).toPxF()
            val nodeDash = if (node.style?.strokeDashed == true) dottedEdgeEffect else null

            drawFlowNodeShape(
                shape = node.shape,
                left = left,
                top = top,
                width = w,
                height = h,
                fillColor = fillColor,
                strokeColor = strokeColor,
                accentColor = palette.accent,
                strokeWidthPx = strokeWidthPx,
                dashEffect = nodeDash,
                scale = scale,
            )

            if (nodeLayout.wrappedLabel.isNotEmpty() &&
                node.shape != MermaidFlowShape.START_STATE &&
                node.shape != MermaidFlowShape.END_STATE
            ) {
                val innerMaxW = when (node.shape) {
                    MermaidFlowShape.DIAMOND -> (w * 0.72f)
                    MermaidFlowShape.CIRCLE, MermaidFlowShape.DOUBLE_CIRCLE -> (w * 0.78f)
                    MermaidFlowShape.SUBROUTINE -> (w - 22f.toPxF())
                    else -> (w - 10f.toPxF())
                }.roundToInt().coerceAtLeast(1)

                val textStyle = TextStyle(
                    color = labelColor,
                    fontSize = nodeFontSp.sp,
                    lineHeight = (nodeFontSp * 1.28f).sp,
                    fontWeight = if (layout.isStateDiagram) FontWeight.Medium else FontWeight.Normal,
                    fontFamily = appFontFamily,
                    textAlign = TextAlign.Center,
                )
                val centerYOffset = if (node.shape == MermaidFlowShape.CYLINDER) 3.5f.toPxF() else 0f
                drawCenteredMeasuredText(
                    textMeasurer = textMeasurer,
                    text = nodeLayout.wrappedLabel,
                    style = textStyle,
                    centerX = left + w * 0.5f,
                    centerY = top + h * 0.5f + centerYOffset,
                    maxWidthPx = innerMaxW,
                )
            }
        }

        // 4. Edge Labels (drawn on top with crisp pill background)
        for (edgeLayout in layout.edges) {
            val lbl = edgeLayout.wrappedLabel ?: continue
            val lc = edgeLayout.labelCenter ?: continue
            val ls = edgeLayout.labelSize ?: continue
            val cx = lc.x.toPxF()
            val cy = lc.y.toPxF()
            val measured = textMeasurer.measure(
                text = lbl,
                style = edgeLabelStyle,
                constraints = Constraints(maxWidth = (ls.x.toPxF() + 20f.toPxF()).roundToInt().coerceAtLeast(1)),
            )
            val pillW = max(ls.x.toPxF(), measured.size.width + 10f.toPxF())
            val pillH = max(ls.y.toPxF(), measured.size.height + 5f.toPxF())
            val pillLeft = cx - pillW * 0.5f
            val pillTop = cy - pillH * 0.5f
            val corner = CornerRadius(5f.toPxF())
            drawRoundRect(
                color = palette.edgeLabelFill,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = corner,
            )
            drawRoundRect(
                color = palette.edgeLabelBorder,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = corner,
                style = Stroke(width = 0.8f.toPxF()),
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(cx - measured.size.width * 0.5f, cy - measured.size.height * 0.5f),
            )
        }
    }
}

private fun DrawScope.drawFlowNodeShape(
    shape: MermaidFlowShape,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    fillColor: Color,
    strokeColor: Color,
    accentColor: Color,
    strokeWidthPx: Float,
    dashEffect: PathEffect?,
    scale: Float,
) {
    val stroke = Stroke(
        width = strokeWidthPx,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
        pathEffect = dashEffect,
    )
    val right = left + width
    val bottom = top + height
    val cx = left + width * 0.5f
    val cy = top + height * 0.5f

    when (shape) {
        MermaidFlowShape.START_STATE -> {
            drawCircle(
                color = accentColor,
                radius = min(width, height) * 0.45f,
                center = Offset(cx, cy),
            )
        }

        MermaidFlowShape.END_STATE -> {
            val outerR = min(width, height) * 0.46f
            drawCircle(
                color = fillColor,
                radius = outerR,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = accentColor,
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.6f * scale),
            )
            drawCircle(
                color = accentColor,
                radius = outerR * 0.56f,
                center = Offset(cx, cy),
            )
        }

        MermaidFlowShape.RECTANGLE -> {
            val cr = CornerRadius(4.5f * scale)
            drawRoundRect(color = fillColor, topLeft = Offset(left, top), size = Size(width, height), cornerRadius = cr)
            drawRoundRect(color = strokeColor, topLeft = Offset(left, top), size = Size(width, height), cornerRadius = cr, style = stroke)
        }

        MermaidFlowShape.ROUNDED -> {
            val cr = CornerRadius(10f * scale)
            drawRoundRect(color = fillColor, topLeft = Offset(left, top), size = Size(width, height), cornerRadius = cr)
            drawRoundRect(color = strokeColor, topLeft = Offset(left, top), size = Size(width, height), cornerRadius = cr, style = stroke)
        }

        MermaidFlowShape.STADIUM -> {
            val cr = CornerRadius(height * 0.5f)
            drawRoundRect(color = fillColor, topLeft = Offset(left, top), size = Size(width, height), cornerRadius = cr)
            drawRoundRect(color = strokeColor, topLeft = Offset(left, top), size = Size(width, height), cornerRadius = cr, style = stroke)
        }

        MermaidFlowShape.SUBROUTINE -> {
            val cr = CornerRadius(4f * scale)
            drawRoundRect(color = fillColor, topLeft = Offset(left, top), size = Size(width, height), cornerRadius = cr)
            drawRoundRect(color = strokeColor, topLeft = Offset(left, top), size = Size(width, height), cornerRadius = cr, style = stroke)
            val barInset = 8.5f * scale
            drawLine(color = strokeColor, start = Offset(left + barInset, top), end = Offset(left + barInset, bottom), strokeWidth = strokeWidthPx)
            drawLine(color = strokeColor, start = Offset(right - barInset, top), end = Offset(right - barInset, bottom), strokeWidth = strokeWidthPx)
        }

        MermaidFlowShape.CYLINDER -> {
            val ry = (7f * scale).coerceAtMost(height * 0.24f)
            val topOvalRect = Rect(left, top, right, top + ry * 2f)
            val botOvalRect = Rect(left, bottom - ry * 2f, right, bottom)
            val bodyPath = Path().apply {
                moveTo(left, top + ry)
                lineTo(left, bottom - ry)
                arcTo(botOvalRect, 180f, -180f, false)
                lineTo(right, top + ry)
                arcTo(topOvalRect, 0f, -180f, false)
                close()
            }
            drawPath(path = bodyPath, color = fillColor)
            drawPath(path = bodyPath, color = strokeColor, style = stroke)
            // Front half of top ellipse cap
            val capPath = Path().apply {
                arcTo(topOvalRect, 0f, 180f, true)
            }
            drawPath(path = capPath, color = strokeColor, style = stroke)
        }

        MermaidFlowShape.CIRCLE -> {
            val r = min(width, height) * 0.5f
            drawCircle(color = fillColor, radius = r, center = Offset(cx, cy))
            drawCircle(color = strokeColor, radius = r, center = Offset(cx, cy), style = stroke)
        }

        MermaidFlowShape.DOUBLE_CIRCLE -> {
            val outerR = min(width, height) * 0.5f
            val innerR = (outerR - 4.2f * scale).coerceAtLeast(outerR * 0.72f)
            drawCircle(color = fillColor, radius = outerR, center = Offset(cx, cy))
            drawCircle(color = strokeColor, radius = outerR, center = Offset(cx, cy), style = stroke)
            drawCircle(color = strokeColor, radius = innerR, center = Offset(cx, cy), style = stroke)
        }

        MermaidFlowShape.DIAMOND -> {
            val p = Path().apply {
                moveTo(cx, top)
                lineTo(right, cy)
                lineTo(cx, bottom)
                lineTo(left, cy)
                close()
            }
            drawPath(path = p, color = fillColor)
            drawPath(path = p, color = strokeColor, style = stroke)
        }

        MermaidFlowShape.HEXAGON -> {
            val bevel = (12f * scale).coerceAtMost(width * 0.24f)
            val p = Path().apply {
                moveTo(left + bevel, top)
                lineTo(right - bevel, top)
                lineTo(right, cy)
                lineTo(right - bevel, bottom)
                lineTo(left + bevel, bottom)
                lineTo(left, cy)
                close()
            }
            drawPath(path = p, color = fillColor)
            drawPath(path = p, color = strokeColor, style = stroke)
        }

        MermaidFlowShape.PARALLELOGRAM -> {
            val slant = (12f * scale).coerceAtMost(width * 0.22f)
            val p = Path().apply {
                moveTo(left + slant, top)
                lineTo(right, top)
                lineTo(right - slant, bottom)
                lineTo(left, bottom)
                close()
            }
            drawPath(path = p, color = fillColor)
            drawPath(path = p, color = strokeColor, style = stroke)
        }

        MermaidFlowShape.PARALLELOGRAM_ALT -> {
            val slant = (12f * scale).coerceAtMost(width * 0.22f)
            val p = Path().apply {
                moveTo(left, top)
                lineTo(right - slant, top)
                lineTo(right, bottom)
                lineTo(left + slant, bottom)
                close()
            }
            drawPath(path = p, color = fillColor)
            drawPath(path = p, color = strokeColor, style = stroke)
        }

        MermaidFlowShape.TRAPEZOID -> {
            val slant = (12f * scale).coerceAtMost(width * 0.22f)
            val p = Path().apply {
                moveTo(left + slant, top)
                lineTo(right - slant, top)
                lineTo(right, bottom)
                lineTo(left, bottom)
                close()
            }
            drawPath(path = p, color = fillColor)
            drawPath(path = p, color = strokeColor, style = stroke)
        }

        MermaidFlowShape.TRAPEZOID_ALT -> {
            val slant = (12f * scale).coerceAtMost(width * 0.22f)
            val p = Path().apply {
                moveTo(left, top)
                lineTo(right, top)
                lineTo(right - slant, bottom)
                lineTo(left + slant, bottom)
                close()
            }
            drawPath(path = p, color = fillColor)
            drawPath(path = p, color = strokeColor, style = stroke)
        }

        MermaidFlowShape.ASYMMETRIC -> {
            val notch = (12f * scale).coerceAtMost(width * 0.22f)
            val p = Path().apply {
                moveTo(left, top)
                lineTo(right, top)
                lineTo(right, bottom)
                lineTo(left, bottom)
                lineTo(left + notch, cy)
                close()
            }
            drawPath(path = p, color = fillColor)
            drawPath(path = p, color = strokeColor, style = stroke)
        }
    }
}

private fun DrawScope.drawFlowEdgeHead(
    tip: Offset,
    angleRad: Float,
    head: MermaidEdgeArrowHead,
    color: Color,
    fillBg: Color,
    scale: Float,
) {
    when (head) {
        MermaidEdgeArrowHead.NONE -> Unit

        MermaidEdgeArrowHead.ARROW -> {
            drawFilledArrowHead(tip = tip, angleRad = angleRad, color = color, lengthPx = 8.5f * scale, spreadRad = 0.44f)
        }

        MermaidEdgeArrowHead.CIRCLE -> {
            val r = 3.5f * scale
            val c = Offset(
                tip.x - cos(angleRad) * r,
                tip.y - sin(angleRad) * r,
            )
            drawCircle(color = fillBg, radius = r, center = c)
            drawCircle(color = color, radius = r, center = c, style = Stroke(width = 1.45f * scale))
        }

        MermaidEdgeArrowHead.CROSS -> {
            val r = 4f * scale
            val c = Offset(
                tip.x - cos(angleRad) * r,
                tip.y - sin(angleRad) * r,
            )
            val sw = 1.6f * scale
            drawLine(color = color, start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(color = color, start = Offset(c.x - r, c.y + r), end = Offset(c.x + r, c.y - r), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawFilledArrowHead(
    tip: Offset,
    angleRad: Float,
    color: Color,
    lengthPx: Float,
    spreadRad: Float = 0.44f,
) {
    val leftAngle = angleRad + PI.toFloat() - spreadRad
    val rightAngle = angleRad + PI.toFloat() + spreadRad
    val p1 = Offset(tip.x + cos(leftAngle) * lengthPx, tip.y + sin(leftAngle) * lengthPx)
    val p2 = Offset(tip.x + cos(rightAngle) * lengthPx, tip.y + sin(rightAngle) * lengthPx)
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawOpenArrowHead(
    tip: Offset,
    angleRad: Float,
    color: Color,
    lengthPx: Float,
    strokeWidthPx: Float,
    spreadRad: Float = 0.46f,
) {
    val leftAngle = angleRad + PI.toFloat() - spreadRad
    val rightAngle = angleRad + PI.toFloat() + spreadRad
    val p1 = Offset(tip.x + cos(leftAngle) * lengthPx, tip.y + sin(leftAngle) * lengthPx)
    val p2 = Offset(tip.x + cos(rightAngle) * lengthPx, tip.y + sin(rightAngle) * lengthPx)
    drawLine(color = color, start = p1, end = tip, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
    drawLine(color = color, start = p2, end = tip, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
}

// -----------------------------------------------------------------------------
// Sequence Diagram Canvas Renderer
// -----------------------------------------------------------------------------

@Composable
private fun MermaidSequenceCanvas(
    layout: MermaidSequenceLayout,
    palette: MermaidVisualPalette,
    baseFontSizeSp: Float,
    appFontFamily: FontFamily,
) {
    val textMeasurer = rememberTextMeasurer()
    val headerFontSp = (baseFontSizeSp * 0.88f).coerceIn(11f, 14.5f)
    val msgFontSp = (baseFontSizeSp * 0.82f).coerceIn(10f, 13.5f)
    val noteFontSp = (baseFontSizeSp * 0.80f).coerceIn(10f, 13f)
    val titleFontSp = (baseFontSizeSp * 0.98f).coerceIn(12f, 16f)

    val titleStyle = remember(palette.primaryText, titleFontSp, appFontFamily) {
        TextStyle(
            color = palette.primaryText,
            fontSize = titleFontSp.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = appFontFamily,
            textAlign = TextAlign.Center,
        )
    }
    val participantStyle = remember(palette.primaryText, headerFontSp, appFontFamily) {
        TextStyle(
            color = palette.primaryText,
            fontSize = headerFontSp.sp,
            lineHeight = (headerFontSp * 1.24f).sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = appFontFamily,
            textAlign = TextAlign.Center,
        )
    }
    val messageStyle = remember(palette.primaryText, msgFontSp, appFontFamily) {
        TextStyle(
            color = palette.primaryText,
            fontSize = msgFontSp.sp,
            lineHeight = (msgFontSp * 1.25f).sp,
            fontWeight = FontWeight.Normal,
            fontFamily = appFontFamily,
            textAlign = TextAlign.Center,
        )
    }
    val noteStyle = remember(palette.noteText, noteFontSp, appFontFamily) {
        TextStyle(
            color = palette.noteText,
            fontSize = noteFontSp.sp,
            lineHeight = (noteFontSp * 1.26f).sp,
            fontFamily = appFontFamily,
            textAlign = TextAlign.Center,
        )
    }
    val tagStyle = remember(palette.controlTagText, noteFontSp, appFontFamily) {
        TextStyle(
            color = palette.controlTagText,
            fontSize = (noteFontSp * 0.92f).sp,
            fontWeight = FontWeight.Bold,
            fontFamily = appFontFamily,
        )
    }
    val blockCondStyle = remember(palette.secondaryText, noteFontSp, appFontFamily) {
        TextStyle(
            color = palette.secondaryText,
            fontSize = (noteFontSp * 0.94f).sp,
            fontWeight = FontWeight.Medium,
            fontFamily = appFontFamily,
        )
    }

    Canvas(
        modifier = Modifier.size(
            width = layout.widthDp.dp,
            height = layout.heightDp.dp,
        ),
    ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val scale = density
        fun Float.toPxF(): Float = this * scale

        val lifelineDash = PathEffect.dashPathEffect(floatArrayOf(5f.toPxF(), 4.5f.toPxF()))
        val msgDash = PathEffect.dashPathEffect(floatArrayOf(5f.toPxF(), 3.8f.toPxF()))

        // 0. Optional Title
        val title = layout.title
        val titleCenter = layout.titleCenter
        if (title != null && titleCenter != null) {
            drawCenteredMeasuredText(
                textMeasurer = textMeasurer,
                text = title,
                style = titleStyle,
                centerX = titleCenter.x.toPxF(),
                centerY = titleCenter.y.toPxF(),
                maxWidthPx = (size.width - 24f.toPxF()).roundToInt().coerceAtLeast(1),
            )
        }

        // 1. Control Blocks (`rect`, `alt`, `loop`, `opt`, `par`, `critical`, `break`)
        for (block in layout.blocks) {
            val r = block.rect
            val left = r.left.toPxF()
            val top = r.top.toPxF()
            val w = r.width.toPxF()
            val h = r.height.toPxF()
            val corner = CornerRadius(7f.toPxF())

            if (block.kind == MermaidSeqBlockKind.RECT) {
                val parsed = parseMermaidCssColor(block.rectColor)
                val rectFill = parsed?.copy(alpha = if (palette.isDarkSurface) 0.20f else 0.16f)
                    ?: palette.controlBlockFill
                drawRoundRect(
                    color = rectFill,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = corner,
                )
            } else {
                drawRoundRect(
                    color = palette.controlBlockFill,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = palette.controlBlockBorder,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = corner,
                    style = Stroke(width = 1.15f.toPxF()),
                )

                // Classic folded top-left keyword badge (pentagon)
                val tagW = block.tagWidth.toPxF()
                val tagH = block.tagHeight.toPxF()
                val bevel = 7f.toPxF()
                val tagPath = Path().apply {
                    moveTo(left, top)
                    lineTo(left + tagW, top)
                    lineTo(left + tagW, top + tagH - bevel)
                    lineTo(left + tagW - bevel, top + tagH)
                    lineTo(left, top + tagH)
                    close()
                }
                drawPath(path = tagPath, color = palette.controlTagFill)
                drawPath(path = tagPath, color = palette.controlBlockBorder, style = Stroke(width = 1f.toPxF()))

                val kwMeasured = textMeasurer.measure(
                    text = block.kind.name.lowercase(),
                    style = tagStyle,
                    maxLines = 1,
                )
                drawText(
                    textLayoutResult = kwMeasured,
                    topLeft = Offset(
                        left + (tagW - bevel * 0.4f - kwMeasured.size.width) * 0.5f,
                        top + (tagH - kwMeasured.size.height) * 0.5f,
                    ),
                )

                if (block.label.isNotEmpty()) {
                    val condText = "[${block.label}]"
                    val condMeasured = textMeasurer.measure(
                        text = condText,
                        style = blockCondStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        constraints = Constraints(maxWidth = (w - tagW - 14f.toPxF()).roundToInt().coerceAtLeast(1)),
                    )
                    drawText(
                        textLayoutResult = condMeasured,
                        topLeft = Offset(
                            left + tagW + 7f.toPxF(),
                            top + (tagH - condMeasured.size.height) * 0.5f,
                        ),
                    )
                }

                // Dividers (`else`, `and`, `option`)
                for (div in block.dividers) {
                    val divY = div.y.toPxF()
                    drawLine(
                        color = palette.controlBlockBorder,
                        start = Offset(left, divY),
                        end = Offset(left + w, divY),
                        strokeWidth = 1.05f.toPxF(),
                        pathEffect = lifelineDash,
                    )
                    val caption = if (div.label.isNotEmpty()) "[${div.keyword} ${div.label}]" else "[${div.keyword}]"
                    val capMeasured = textMeasurer.measure(
                        text = caption,
                        style = blockCondStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        constraints = Constraints(maxWidth = (w - 16f.toPxF()).roundToInt().coerceAtLeast(1)),
                    )
                    drawText(
                        textLayoutResult = capMeasured,
                        topLeft = Offset(left + 8f.toPxF(), divY + 4f.toPxF()),
                    )
                }
            }
        }

        // 2. Lifelines
        for (p in layout.participants) {
            val x = p.centerX.toPxF()
            drawLine(
                color = palette.lifelineStroke,
                start = Offset(x, p.lifelineTopY.toPxF()),
                end = Offset(x, p.lifelineBottomY.toPxF()),
                strokeWidth = 1.25f.toPxF(),
                pathEffect = lifelineDash,
            )
        }

        // 3. Activation Bars
        for (act in layout.activations) {
            val r = act.rect
            val cr = CornerRadius(2.5f.toPxF())
            drawRoundRect(
                color = palette.activationFill,
                topLeft = Offset(r.left.toPxF(), r.top.toPxF()),
                size = Size(r.width.toPxF(), r.height.toPxF()),
                cornerRadius = cr,
            )
            drawRoundRect(
                color = palette.activationStroke,
                topLeft = Offset(r.left.toPxF(), r.top.toPxF()),
                size = Size(r.width.toPxF(), r.height.toPxF()),
                cornerRadius = cr,
                style = Stroke(width = 1.15f.toPxF()),
            )
        }

        // 4. Participant Headers & Footers
        for (p in layout.participants) {
            drawSeqParticipantBox(
                participant = p.participant,
                rect = p.headerRect,
                palette = palette,
                textStyle = participantStyle,
                textMeasurer = textMeasurer,
                scale = scale,
            )
            drawSeqParticipantBox(
                participant = p.participant,
                rect = p.footerRect,
                palette = palette,
                textStyle = participantStyle,
                textMeasurer = textMeasurer,
                scale = scale,
            )
        }

        // 5. Messages
        for (msg in layout.messages) {
            val isDotted = when (msg.event.arrow) {
                MermaidSeqArrowKind.DOTTED_ARROW,
                MermaidSeqArrowKind.DOTTED_LINE,
                MermaidSeqArrowKind.DOTTED_CROSS,
                MermaidSeqArrowKind.DOTTED_ASYNC,
                MermaidSeqArrowKind.BIDIR_DOTTED,
                -> true
                else -> false
            }
            val lineEffect = if (isDotted) msgDash else null
            val strokeW = 1.5f.toPxF()

            if (msg.isSelfMessage) {
                val x0 = msg.fromX.toPxF()
                val xExt = msg.loopExtendX.toPxF()
                val y0 = msg.y.toPxF()
                val y1 = msg.loopBottomY.toPxF()
                val rad = 6f.toPxF().coerceAtMost((y1 - y0) * 0.35f)
                val loopPath = Path().apply {
                    moveTo(x0, y0)
                    lineTo(xExt - rad, y0)
                    quadraticTo(xExt, y0, xExt, y0 + rad)
                    lineTo(xExt, y1 - rad)
                    quadraticTo(xExt, y1, xExt - rad, y1)
                    lineTo(x0, y1)
                }
                drawPath(
                    path = loopPath,
                    color = palette.edgeStroke,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = lineEffect),
                )
                drawSeqArrowHead(
                    tip = Offset(x0, y1),
                    angleRad = PI.toFloat(),
                    arrow = msg.event.arrow,
                    isStart = false,
                    color = palette.edgeStroke,
                    scale = scale,
                )
                if (msg.displayText.isNotEmpty()) {
                    val leftStyle = messageStyle.copy(textAlign = TextAlign.Start)
                    val measured = textMeasurer.measure(
                        text = msg.displayText,
                        style = leftStyle,
                        constraints = Constraints(maxWidth = (msg.labelSize.x.toPxF() + 24f.toPxF()).roundToInt().coerceAtLeast(1)),
                    )
                    val tx = xExt + 8f.toPxF()
                    val ty = (y0 + y1) * 0.5f - measured.size.height * 0.5f
                    drawText(textLayoutResult = measured, topLeft = Offset(tx, ty))
                }
            } else {
                val fx = msg.fromX.toPxF()
                val tx = msg.toX.toPxF()
                val y = msg.y.toPxF()
                val angle = if (tx >= fx) 0f else PI.toFloat()

                drawLine(
                    color = palette.edgeStroke,
                    start = Offset(fx, y),
                    end = Offset(tx, y),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                    pathEffect = lineEffect,
                )
                drawSeqArrowHead(
                    tip = Offset(tx, y),
                    angleRad = angle,
                    arrow = msg.event.arrow,
                    isStart = false,
                    color = palette.edgeStroke,
                    scale = scale,
                )
                if (msg.event.arrow == MermaidSeqArrowKind.BIDIR_SOLID ||
                    msg.event.arrow == MermaidSeqArrowKind.BIDIR_DOTTED
                ) {
                    drawSeqArrowHead(
                        tip = Offset(fx, y),
                        angleRad = angle + PI.toFloat(),
                        arrow = msg.event.arrow,
                        isStart = true,
                        color = palette.edgeStroke,
                        scale = scale,
                    )
                }

                if (msg.displayText.isNotEmpty()) {
                    val measured = textMeasurer.measure(
                        text = msg.displayText,
                        style = messageStyle,
                        constraints = Constraints(maxWidth = (msg.labelSize.x.toPxF() + 24f.toPxF()).roundToInt().coerceAtLeast(1)),
                    )
                    val cx = msg.labelCenter.x.toPxF()
                    val cy = msg.labelCenter.y.toPxF()
                    val textTopLeft = Offset(
                        cx - measured.size.width * 0.5f,
                        cy - measured.size.height * 0.5f,
                    )
                    // Subtle backing halo keeps text crisp when crossing intermediate lifelines
                    drawRoundRect(
                        color = palette.edgeLabelFill.copy(alpha = 0.72f),
                        topLeft = Offset(textTopLeft.x - 4f.toPxF(), textTopLeft.y - 1.5f.toPxF()),
                        size = Size(measured.size.width + 8f.toPxF(), measured.size.height + 3f.toPxF()),
                        cornerRadius = CornerRadius(4f.toPxF()),
                    )
                    drawText(textLayoutResult = measured, topLeft = textTopLeft)
                }
            }
        }

        // 6. Notes (folded-corner sticky cards)
        for (note in layout.notes) {
            val r = note.rect
            val left = r.left.toPxF()
            val top = r.top.toPxF()
            val w = r.width.toPxF()
            val h = r.height.toPxF()
            val fold = 9f.toPxF().coerceAtMost(min(w, h) * 0.32f)

            val notePath = Path().apply {
                moveTo(left, top)
                lineTo(left + w - fold, top)
                lineTo(left + w, top + fold)
                lineTo(left + w, top + h)
                lineTo(left, top + h)
                close()
            }
            drawPath(path = notePath, color = palette.noteFill)
            drawPath(path = notePath, color = palette.noteBorder, style = Stroke(width = 1.15f.toPxF(), join = StrokeJoin.Round))

            val foldPath = Path().apply {
                moveTo(left + w - fold, top)
                lineTo(left + w - fold, top + fold)
                lineTo(left + w, top + fold)
            }
            drawPath(path = foldPath, color = palette.noteBorder, style = Stroke(width = 1f.toPxF(), join = StrokeJoin.Round))

            if (note.wrappedText.isNotEmpty()) {
                drawCenteredMeasuredText(
                    textMeasurer = textMeasurer,
                    text = note.wrappedText,
                    style = noteStyle,
                    centerX = left + w * 0.5f,
                    centerY = top + h * 0.5f,
                    maxWidthPx = (w - 14f.toPxF()).roundToInt().coerceAtLeast(1),
                )
            }
        }
    }
}

private fun DrawScope.drawSeqParticipantBox(
    participant: im.yunluo7.hikaria.protocol.MermaidParticipant,
    rect: MermaidRect,
    palette: MermaidVisualPalette,
    textStyle: TextStyle,
    textMeasurer: TextMeasurer,
    scale: Float,
) {
    val left = rect.left * scale
    val top = rect.top * scale
    val w = rect.width * scale
    val h = rect.height * scale
    val cx = left + w * 0.5f

    if (participant.kind == MermaidParticipantKind.ACTOR) {
        val headR = 5.5f * scale
        val headCy = top + headR + 2f * scale
        val neckY = headCy + headR
        val hipY = neckY + 11f * scale
        val footY = hipY + 9.5f * scale
        val sw = 1.6f * scale

        drawCircle(color = palette.nodeFill, radius = headR, center = Offset(cx, headCy))
        drawCircle(color = palette.nodeStroke, radius = headR, center = Offset(cx, headCy), style = Stroke(width = sw))
        // Body
        drawLine(color = palette.nodeStroke, start = Offset(cx, neckY), end = Offset(cx, hipY), strokeWidth = sw, cap = StrokeCap.Round)
        // Arms
        drawLine(color = palette.nodeStroke, start = Offset(cx - 9f * scale, neckY + 4f * scale), end = Offset(cx + 9f * scale, neckY + 4f * scale), strokeWidth = sw, cap = StrokeCap.Round)
        // Legs
        drawLine(color = palette.nodeStroke, start = Offset(cx, hipY), end = Offset(cx - 7.5f * scale, footY), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color = palette.nodeStroke, start = Offset(cx, hipY), end = Offset(cx + 7.5f * scale, footY), strokeWidth = sw, cap = StrokeCap.Round)

        drawCenteredMeasuredText(
            textMeasurer = textMeasurer,
            text = participant.alias,
            style = textStyle,
            centerX = cx,
            centerY = footY + (top + h - footY) * 0.55f,
            maxWidthPx = (w + 16f * scale).roundToInt().coerceAtLeast(1),
        )
    } else {
        val cr = CornerRadius(7f * scale)
        drawRoundRect(
            color = palette.nodeFill,
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = cr,
        )
        drawRoundRect(
            color = palette.nodeStroke,
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = cr,
            style = Stroke(width = 1.35f * scale),
        )
        drawCenteredMeasuredText(
            textMeasurer = textMeasurer,
            text = participant.alias,
            style = textStyle,
            centerX = cx,
            centerY = top + h * 0.5f,
            maxWidthPx = (w - 10f * scale).roundToInt().coerceAtLeast(1),
        )
    }
}

private fun DrawScope.drawSeqArrowHead(
    tip: Offset,
    angleRad: Float,
    arrow: MermaidSeqArrowKind,
    isStart: Boolean,
    color: Color,
    scale: Float,
) {
    when (arrow) {
        MermaidSeqArrowKind.SOLID_LINE,
        MermaidSeqArrowKind.DOTTED_LINE,
        -> Unit

        MermaidSeqArrowKind.SOLID_ARROW,
        MermaidSeqArrowKind.DOTTED_ARROW,
        MermaidSeqArrowKind.BIDIR_SOLID,
        MermaidSeqArrowKind.BIDIR_DOTTED,
        -> {
            drawFilledArrowHead(tip = tip, angleRad = angleRad, color = color, lengthPx = 8.5f * scale)
        }

        MermaidSeqArrowKind.SOLID_ASYNC,
        MermaidSeqArrowKind.DOTTED_ASYNC,
        -> {
            if (!isStart) {
                drawOpenArrowHead(
                    tip = tip,
                    angleRad = angleRad,
                    color = color,
                    lengthPx = 8.5f * scale,
                    strokeWidthPx = 1.6f * scale,
                )
            }
        }

        MermaidSeqArrowKind.SOLID_CROSS,
        MermaidSeqArrowKind.DOTTED_CROSS,
        -> {
            if (!isStart) {
                val r = 4.2f * scale
                val cx = tip.x - cos(angleRad) * r
                val cy = tip.y - sin(angleRad) * r
                val sw = 1.7f * scale
                drawLine(color = color, start = Offset(cx - r, cy - r), end = Offset(cx + r, cy + r), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color = color, start = Offset(cx - r, cy + r), end = Offset(cx + r, cy - r), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Pie Chart Canvas Renderer
// -----------------------------------------------------------------------------

@Composable
private fun MermaidPieCanvas(
    layout: MermaidPieLayout,
    palette: MermaidVisualPalette,
    baseFontSizeSp: Float,
    appFontFamily: FontFamily,
) {
    val textMeasurer = rememberTextMeasurer()
    val titleFontSp = (baseFontSizeSp * 0.96f).coerceIn(12f, 16f)
    val legendFontSp = (baseFontSizeSp * 0.83f).coerceIn(10.5f, 13.5f)
    val slicePctFontSp = (baseFontSizeSp * 0.76f).coerceIn(9.5f, 12.5f)

    val titleStyle = remember(palette.primaryText, titleFontSp, appFontFamily) {
        TextStyle(
            color = palette.primaryText,
            fontSize = titleFontSp.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = appFontFamily,
            textAlign = TextAlign.Center,
        )
    }
    val legendStyle = remember(palette.primaryText, legendFontSp, appFontFamily) {
        TextStyle(
            color = palette.primaryText,
            fontSize = legendFontSp.sp,
            fontFamily = appFontFamily,
        )
    }

    Canvas(
        modifier = Modifier.size(
            width = layout.widthDp.dp,
            height = layout.heightDp.dp,
        ),
    ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val scale = density
        fun Float.toPxF(): Float = this * scale

        val title = layout.title
        val titleCenter = layout.titleCenter
        if (title != null && titleCenter != null) {
            drawCenteredMeasuredText(
                textMeasurer = textMeasurer,
                text = title,
                style = titleStyle,
                centerX = titleCenter.x.toPxF(),
                centerY = titleCenter.y.toPxF(),
                maxWidthPx = (size.width - 24f.toPxF()).roundToInt().coerceAtLeast(1),
            )
        }

        val cx = layout.pieCenter.x.toPxF()
        val cy = layout.pieCenter.y.toPxF()
        val r = layout.pieRadius.toPxF()
        val topLeft = Offset(cx - r, cy - r)
        val pieSize = Size(r * 2f, r * 2f)

        for (slice in layout.slices) {
            val color = palette.pieColors[slice.colorIndex % palette.pieColors.size]
            drawArc(
                color = color,
                startAngle = slice.startAngleDeg,
                sweepAngle = slice.sweepAngleDeg,
                useCenter = true,
                topLeft = topLeft,
                size = pieSize,
            )
            if (layout.slices.size > 1) {
                drawArc(
                    color = palette.pieSeparator,
                    startAngle = slice.startAngleDeg,
                    sweepAngle = slice.sweepAngleDeg,
                    useCenter = true,
                    topLeft = topLeft,
                    size = pieSize,
                    style = Stroke(width = 1.2f.toPxF(), join = StrokeJoin.Round),
                )
            }

            if (slice.sweepAngleDeg >= 24f) {
                val labelDist = r * 0.62f
                val lx = cx + cos(slice.midAngleRad) * labelDist
                val ly = cy + sin(slice.midAngleRad) * labelDist
                val pctStyle = TextStyle(
                    color = contrastingTextForFill(color, Color.White),
                    fontSize = slicePctFontSp.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFontFamily,
                    textAlign = TextAlign.Center,
                )
                drawCenteredMeasuredText(
                    textMeasurer = textMeasurer,
                    text = "${slice.percentage.roundToInt()}%",
                    style = pctStyle,
                    centerX = lx,
                    centerY = ly,
                    maxWidthPx = (r * 0.7f).roundToInt().coerceAtLeast(1),
                )
            }

            // Legend dot + text
            drawCircle(
                color = color,
                radius = 4.5f.toPxF(),
                center = Offset(slice.legendDotCenter.x.toPxF(), slice.legendDotCenter.y.toPxF()),
            )
            val legendMeasured = textMeasurer.measure(
                text = slice.legendText,
                style = legendStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(
                    maxWidth = (size.width - slice.legendTextPos.x.toPxF() - 10f.toPxF())
                        .roundToInt()
                        .coerceAtLeast(1),
                ),
            )
            drawText(
                textLayoutResult = legendMeasured,
                topLeft = Offset(
                    slice.legendTextPos.x.toPxF(),
                    slice.legendTextPos.y.toPxF() - legendMeasured.size.height * 0.5f,
                ),
            )
        }
    }
}

private fun DrawScope.drawCenteredMeasuredText(
    textMeasurer: TextMeasurer,
    text: String,
    style: TextStyle,
    centerX: Float,
    centerY: Float,
    maxWidthPx: Int,
) {
    if (text.isEmpty() || maxWidthPx <= 0) return
    val measured = textMeasurer.measure(
        text = text,
        style = style,
        constraints = Constraints(maxWidth = maxWidthPx),
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(
            x = centerX - measured.size.width * 0.5f,
            y = centerY - measured.size.height * 0.5f,
        ),
    )
}
