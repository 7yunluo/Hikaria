// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ComposerAttachActionKind {
    MENTION,
    IMAGE,
    VIDEO,
    CAMERA,
    PASTE_IMAGE,
    FILE,
    VOICE,
    AI_SUMMARY,
}

@Immutable
data class ComposerAttachAction(
    val kind: ComposerAttachActionKind,
    val label: String,
    val onClick: () -> Unit,
)

@Immutable
data class ComposerAttachBadgeGradient(
    val start: Color,
    val end: Color,
)

private val AttachTileHoverShape = RoundedCornerShape(14.dp)

fun resolveAttachBadgeGradient(kind: ComposerAttachActionKind): ComposerAttachBadgeGradient = when (kind) {
    ComposerAttachActionKind.MENTION -> ComposerAttachBadgeGradient(Color(0xFF6B8AFF), Color(0xFF4F5FEF))
    ComposerAttachActionKind.IMAGE -> ComposerAttachBadgeGradient(Color(0xFF42B8FF), Color(0xFF2563EB))
    ComposerAttachActionKind.VIDEO -> ComposerAttachBadgeGradient(Color(0xFFB36BFF), Color(0xFF7C3AED))
    ComposerAttachActionKind.CAMERA -> ComposerAttachBadgeGradient(Color(0xFFFF7A90), Color(0xFFE11D48))
    ComposerAttachActionKind.PASTE_IMAGE -> ComposerAttachBadgeGradient(Color(0xFF2ED9C3), Color(0xFF0D9488))
    ComposerAttachActionKind.FILE -> ComposerAttachBadgeGradient(Color(0xFFFFAD42), Color(0xFFEA580C))
    ComposerAttachActionKind.VOICE -> ComposerAttachBadgeGradient(Color(0xFF34D399), Color(0xFF059669))
    ComposerAttachActionKind.AI_SUMMARY -> ComposerAttachBadgeGradient(Color(0xFF818CF8), Color(0xFF6D28D9))
}

fun resolveAttachGridColumns(
    itemCount: Int,
    preferredColumns: Int = 3,
): Int {
    if (itemCount <= 0) return 1
    return minOf(itemCount, preferredColumns.coerceAtLeast(1))
}

fun resolveAttachPopoverEndPaddingDp(
    availableWidthDp: Float,
    popoverWidthDp: Float,
    preferredEndPaddingDp: Float,
): Float {
    if (availableWidthDp <= 0f || popoverWidthDp <= 0f) return preferredEndPaddingDp.coerceAtLeast(0f)
    val maxFittingEndPadding = (availableWidthDp - popoverWidthDp).coerceAtLeast(0f)
    return minOf(preferredEndPaddingDp.coerceAtLeast(0f), maxFittingEndPadding)
}

fun resolveAndroidAttachPanelWidthDp(
    availableWidthDp: Float,
    compactBreakpointDp: Float = 420f,
    widePopoverWidthDp: Float = 300f,
): Float {
    val safeAvail = availableWidthDp.coerceAtLeast(0f)
    if (safeAvail <= compactBreakpointDp) return safeAvail
    return minOf(safeAvail, widePopoverWidthDp)
}

object ComposerAttachIcons {
    fun forKind(kind: ComposerAttachActionKind): ImageVector = when (kind) {
        ComposerAttachActionKind.MENTION -> Mention
        ComposerAttachActionKind.IMAGE -> Image
        ComposerAttachActionKind.VIDEO -> Video
        ComposerAttachActionKind.CAMERA -> Camera
        ComposerAttachActionKind.PASTE_IMAGE -> PasteImage
        ComposerAttachActionKind.FILE -> File
        ComposerAttachActionKind.VOICE -> Voice
        ComposerAttachActionKind.AI_SUMMARY -> AiSummary
    }

    val Mention: ImageVector by lazy {
        ImageVector.Builder("AttachMention", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.05f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Inner circle
                moveTo(15.5f, 12f)
                curveTo(15.5f, 13.93f, 13.93f, 15.5f, 12f, 15.5f)
                curveTo(10.07f, 15.5f, 8.5f, 13.93f, 8.5f, 12f)
                curveTo(8.5f, 10.07f, 10.07f, 8.5f, 12f, 8.5f)
                curveTo(13.93f, 8.5f, 15.5f, 10.07f, 15.5f, 12f)
                close()
                // Outer stem and arc
                moveTo(15.5f, 8.8f)
                verticalLineTo(13.1f)
                curveTo(15.5f, 14.7f, 16.65f, 15.8f, 18.0f, 15.8f)
                curveTo(19.55f, 15.8f, 20.5f, 14.35f, 20.5f, 12f)
                curveTo(20.5f, 7.31f, 16.69f, 3.5f, 12f, 3.5f)
                curveTo(7.31f, 3.5f, 3.5f, 7.31f, 3.5f, 12f)
                curveTo(3.5f, 16.69f, 7.31f, 20.5f, 12f, 20.5f)
                curveTo(14.05f, 20.5f, 15.92f, 19.77f, 17.38f, 18.55f)
            }
        }.build()
    }

    val Image: ImageVector by lazy {
        ImageVector.Builder("AttachImage", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Rounded picture frame
                moveTo(5.8f, 4.2f)
                horizontalLineTo(18.2f)
                curveTo(19.64f, 4.2f, 20.8f, 5.36f, 20.8f, 6.8f)
                verticalLineTo(17.2f)
                curveTo(20.8f, 18.64f, 19.64f, 19.8f, 18.2f, 19.8f)
                horizontalLineTo(5.8f)
                curveTo(4.36f, 19.8f, 3.2f, 18.64f, 3.2f, 17.2f)
                verticalLineTo(6.8f)
                curveTo(3.2f, 5.36f, 4.36f, 4.2f, 5.8f, 4.2f)
                close()
                // Mountain contour
                moveTo(4.4f, 17.4f)
                lineTo(9.1f, 12.6f)
                curveTo(9.55f, 12.14f, 10.28f, 12.14f, 10.73f, 12.6f)
                lineTo(13.2f, 15.1f)
                lineTo(15.25f, 13.05f)
                curveTo(15.7f, 12.6f, 16.43f, 12.6f, 16.88f, 13.05f)
                lineTo(19.8f, 16.0f)
            }
            path(fill = SolidColor(Color.White)) {
                // Sun dot
                moveTo(8.5f, 7.6f)
                curveTo(9.38f, 7.6f, 10.1f, 8.32f, 10.1f, 9.2f)
                curveTo(10.1f, 10.08f, 9.38f, 10.8f, 8.5f, 10.8f)
                curveTo(7.62f, 10.8f, 6.9f, 10.08f, 6.9f, 9.2f)
                curveTo(6.9f, 8.32f, 7.62f, 7.6f, 8.5f, 7.6f)
                close()
            }
        }.build()
    }

    val Video: ImageVector by lazy {
        ImageVector.Builder("AttachVideo", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                // Rounded camcorder body
                moveTo(5.2f, 6.2f)
                horizontalLineTo(13.8f)
                curveTo(15.18f, 6.2f, 16.3f, 7.32f, 16.3f, 8.7f)
                verticalLineTo(15.3f)
                curveTo(16.3f, 16.68f, 15.18f, 17.8f, 13.8f, 17.8f)
                horizontalLineTo(5.2f)
                curveTo(3.82f, 17.8f, 2.7f, 16.68f, 2.7f, 15.3f)
                verticalLineTo(8.7f)
                curveTo(2.7f, 7.32f, 3.82f, 6.2f, 5.2f, 6.2f)
                close()
                // Camcorder lens cone
                moveTo(17.2f, 10.15f)
                lineTo(20.6f, 7.75f)
                curveTo(21.15f, 7.36f, 21.9f, 7.76f, 21.9f, 8.43f)
                verticalLineTo(15.57f)
                curveTo(21.9f, 16.24f, 21.15f, 16.64f, 20.6f, 16.25f)
                lineTo(17.2f, 13.85f)
                verticalLineTo(10.15f)
                close()
            }
        }.build()
    }

    val Camera: ImageVector by lazy {
        ImageVector.Builder("AttachCamera", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Camera body with top viewfinder bridge
                moveTo(4.2f, 7.6f)
                horizontalLineTo(7.4f)
                lineTo(8.85f, 5.45f)
                curveTo(9.18f, 4.96f, 9.73f, 4.66f, 10.32f, 4.66f)
                horizontalLineTo(13.68f)
                curveTo(14.27f, 4.66f, 14.82f, 4.96f, 15.15f, 5.45f)
                lineTo(16.6f, 7.6f)
                horizontalLineTo(19.8f)
                curveTo(20.9f, 7.6f, 21.8f, 8.5f, 21.8f, 9.6f)
                verticalLineTo(17.4f)
                curveTo(21.8f, 18.5f, 20.9f, 19.4f, 19.8f, 19.4f)
                horizontalLineTo(4.2f)
                curveTo(3.1f, 19.4f, 2.2f, 18.5f, 2.2f, 17.4f)
                verticalLineTo(9.6f)
                curveTo(2.2f, 8.5f, 3.1f, 7.6f, 4.2f, 7.6f)
                close()
                // Center lens ring
                moveTo(15.4f, 13.4f)
                curveTo(15.4f, 15.28f, 13.88f, 16.8f, 12.0f, 16.8f)
                curveTo(10.12f, 16.8f, 8.6f, 15.28f, 8.6f, 13.4f)
                curveTo(8.6f, 11.52f, 10.12f, 10.0f, 12.0f, 10.0f)
                curveTo(13.88f, 10.0f, 15.4f, 11.52f, 15.4f, 13.4f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                // Flash dot
                moveTo(18.5f, 9.7f)
                curveTo(19.0f, 9.7f, 19.4f, 10.1f, 19.4f, 10.6f)
                curveTo(19.4f, 11.1f, 19.0f, 11.5f, 18.5f, 11.5f)
                curveTo(18.0f, 11.5f, 17.6f, 11.1f, 17.6f, 10.6f)
                curveTo(17.6f, 10.1f, 18.0f, 9.7f, 18.5f, 9.7f)
                close()
            }
        }.build()
    }

    val PasteImage: ImageVector by lazy {
        ImageVector.Builder("AttachPasteImage", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top clipboard clasp
                moveTo(9.2f, 3.5f)
                horizontalLineTo(14.8f)
                curveTo(15.46f, 3.5f, 16.0f, 4.04f, 16.0f, 4.7f)
                verticalLineTo(6.3f)
                curveTo(16.0f, 6.96f, 15.46f, 7.5f, 14.8f, 7.5f)
                horizontalLineTo(9.2f)
                curveTo(8.54f, 7.5f, 8.0f, 6.96f, 8.0f, 6.3f)
                verticalLineTo(4.7f)
                curveTo(8.0f, 4.04f, 8.54f, 3.5f, 9.2f, 3.5f)
                close()
                // Board outline around top clasp
                moveTo(16.0f, 5.4f)
                horizontalLineTo(17.5f)
                curveTo(18.6f, 5.4f, 19.5f, 6.3f, 19.5f, 7.4f)
                verticalLineTo(18.6f)
                curveTo(19.5f, 19.7f, 18.6f, 20.6f, 17.5f, 20.6f)
                horizontalLineTo(6.5f)
                curveTo(5.4f, 20.6f, 4.5f, 19.7f, 4.5f, 18.6f)
                verticalLineTo(7.4f)
                curveTo(4.5f, 6.3f, 5.4f, 5.4f, 6.5f, 5.4f)
                horizontalLineTo(8.0f)
                // Inner mini mountain contour
                moveTo(7.5f, 17.2f)
                lineTo(10.6f, 13.8f)
                curveTo(10.95f, 13.42f, 11.55f, 13.42f, 11.9f, 13.8f)
                lineTo(13.65f, 15.7f)
                lineTo(14.85f, 14.4f)
                curveTo(15.2f, 14.02f, 15.8f, 14.02f, 16.15f, 14.4f)
                lineTo(17.0f, 15.35f)
            }
            path(fill = SolidColor(Color.White)) {
                // Inner mini sun dot
                moveTo(9.8f, 10.0f)
                curveTo(10.46f, 10.0f, 11.0f, 10.54f, 11.0f, 11.2f)
                curveTo(11.0f, 11.86f, 10.46f, 12.4f, 9.8f, 12.4f)
                curveTo(9.14f, 12.4f, 8.6f, 11.86f, 8.6f, 11.2f)
                curveTo(8.6f, 10.54f, 9.14f, 10.0f, 9.8f, 10.0f)
                close()
            }
        }.build()
    }

    val File: ImageVector by lazy {
        ImageVector.Builder("AttachFile", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Document outline with folded corner
                moveTo(6.8f, 3.5f)
                horizontalLineTo(13.6f)
                lineTo(18.8f, 8.7f)
                verticalLineTo(18.5f)
                curveTo(18.8f, 19.6f, 17.9f, 20.5f, 16.8f, 20.5f)
                horizontalLineTo(6.8f)
                curveTo(5.7f, 20.5f, 4.8f, 19.6f, 4.8f, 18.5f)
                verticalLineTo(5.5f)
                curveTo(4.8f, 4.4f, 5.7f, 3.5f, 6.8f, 3.5f)
                close()
                // Folded corner crease
                moveTo(13.5f, 3.8f)
                verticalLineTo(8.7f)
                horizontalLineTo(18.5f)
                // Text lines inside
                moveTo(8.5f, 12.6f)
                horizontalLineTo(15.2f)
                moveTo(8.5f, 16.0f)
                horizontalLineTo(13.0f)
            }
        }.build()
    }

    val Voice: ImageVector by lazy {
        ImageVector.Builder("AttachVoice", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 14.2f)
                curveTo(13.71f, 14.2f, 15.1f, 12.81f, 15.1f, 11.1f)
                verticalLineTo(5.4f)
                curveTo(15.1f, 3.69f, 13.71f, 2.3f, 12f, 2.3f)
                curveTo(10.29f, 2.3f, 8.9f, 3.69f, 8.9f, 5.4f)
                verticalLineTo(11.1f)
                curveTo(8.9f, 12.81f, 10.29f, 14.2f, 12f, 14.2f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(18.6f, 11.1f)
                curveTo(18.6f, 14.75f, 15.65f, 17.7f, 12f, 17.7f)
                curveTo(8.35f, 17.7f, 5.4f, 14.75f, 5.4f, 11.1f)
                moveTo(12f, 17.7f)
                verticalLineTo(21.1f)
                moveTo(8.6f, 21.1f)
                horizontalLineTo(15.4f)
            }
        }.build()
    }

    val AiSummary: ImageVector by lazy {
        ImageVector.Builder("AttachAiSummary", 24.dp, 24.dp, 24f, 24f).apply {
            // Primary 4-point sparkle
            path(fill = SolidColor(Color.White)) {
                moveTo(10.2f, 3.2f)
                lineTo(11.9f, 8.3f)
                lineTo(17.0f, 10.0f)
                lineTo(11.9f, 11.7f)
                lineTo(10.2f, 16.8f)
                lineTo(8.5f, 11.7f)
                lineTo(3.4f, 10.0f)
                lineTo(8.5f, 8.3f)
                close()
            }
            // Secondary accent sparkle
            path(fill = SolidColor(Color.White)) {
                moveTo(18.0f, 13.6f)
                lineTo(18.9f, 16.2f)
                lineTo(21.5f, 17.1f)
                lineTo(18.9f, 18.0f)
                lineTo(18.0f, 20.6f)
                lineTo(17.1f, 18.0f)
                lineTo(14.5f, 17.1f)
                lineTo(17.1f, 16.2f)
                close()
            }
            // Subtle summary lines on bottom-left
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(5.0f, 18.6f)
                horizontalLineTo(11.6f)
                moveTo(5.0f, 15.6f)
                horizontalLineTo(7.4f)
            }
        }.build()
    }
}

@Composable
fun ComposerAttachActionGrid(
    actions: List<ComposerAttachAction>,
    labelColor: Color,
    hoverTileColor: Color,
    columns: Int = 3,
    circleSize: Dp = 46.dp,
    iconSize: Dp = 22.dp,
    labelFontSizeSp: Float = 12f,
    fontFamily: FontFamily? = null,
    horizontalSpacing: Dp = 6.dp,
    verticalSpacing: Dp = 8.dp,
    tileWidth: Dp? = null,
    enableHoverHighlight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val effectiveColumns = resolveAttachGridColumns(actions.size, columns)
    val rows = remember(actions, effectiveColumns) { actions.chunked(effectiveColumns) }
    val effectiveFontFamily = fontFamily ?: im.yunluo7.hikaria.ui.theme.LocalAppFontFamily.current
    val labelStyle = remember(labelColor, labelFontSizeSp, effectiveFontFamily) {
        TextStyle(
            color = labelColor,
            fontSize = labelFontSizeSp.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            fontFamily = effectiveFontFamily,
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = if (tileWidth == null) Modifier.fillMaxWidth() else Modifier,
                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
                verticalAlignment = Alignment.Top,
            ) {
                rowItems.forEach { action ->
                    ComposerAttachCircleTile(
                        action = action,
                        labelStyle = labelStyle,
                        hoverTileColor = hoverTileColor,
                        circleSize = circleSize,
                        iconSize = iconSize,
                        enableHoverHighlight = enableHoverHighlight,
                        modifier = if (tileWidth != null) {
                            Modifier.width(tileWidth)
                        } else {
                            Modifier.weight(1f)
                        },
                    )
                }
                val emptySlots = effectiveColumns - rowItems.size
                repeat(emptySlots) {
                    Spacer(
                        modifier = if (tileWidth != null) {
                            Modifier.width(tileWidth)
                        } else {
                            Modifier.weight(1f)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerAttachCircleTile(
    action: ComposerAttachAction,
    labelStyle: TextStyle,
    hoverTileColor: Color,
    circleSize: Dp,
    iconSize: Dp,
    enableHoverHighlight: Boolean,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val badgeScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.90f
            enableHoverHighlight && isHovered -> 1.06f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 560f),
        label = "attach_tile_scale",
    )
    val gradient = remember(action.kind) { resolveAttachBadgeGradient(action.kind) }
    val badgeBrush = remember(gradient) {
        Brush.verticalGradient(colors = listOf(gradient.start, gradient.end))
    }
    val iconVector = remember(action.kind) { ComposerAttachIcons.forKind(action.kind) }
    val tileBg = if (enableHoverHighlight && (isHovered || isPressed)) {
        hoverTileColor
    } else {
        Color.Transparent
    }

    Column(
        modifier = modifier
            .clip(AttachTileHoverShape)
            .background(tileBg)
            .then(if (enableHoverHighlight) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = action.onClick,
            )
            .padding(horizontal = 4.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .graphicsLayer {
                    scaleX = badgeScale
                    scaleY = badgeScale
                }
                .clip(CircleShape)
                .background(badgeBrush)
                .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = iconVector,
                contentDescription = action.label,
                colorFilter = ColorFilter.tint(Color.White),
                modifier = Modifier.size(iconSize),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        BasicText(
            text = action.label,
            style = labelStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
