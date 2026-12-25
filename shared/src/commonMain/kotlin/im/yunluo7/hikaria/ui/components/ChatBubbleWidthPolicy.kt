// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.min

enum class ChatBubbleWidthProfile {
    MOBILE,
    DESKTOP,
}

/**
 * Responsive message bubble width policy shared across Mobile and Desktop chat views.
 *
 * - On compact mobile viewports (<= 460 dp), preserves a fixed 40 dp breathing margin on the
 *   opposite edge (producing `paneWidth - 80 dp` inner text width when no avatar slot is shown).
 * - On wider foldables, tablets, and desktop chat panes, grows smoothly and monotonically while
 *   expanding opposite-side breathing room up to a comfortable typographic reading ceiling.
 */
object ChatBubbleWidthPolicy {

    const val DEFAULT_FONT_SIZE_SP: Float = 15f
    const val MIN_READABLE_BUBBLE_WIDTH_DP: Float = 160f

    const val MOBILE_COMPACT_BREAKPOINT_DP: Float = 460f
    const val MOBILE_COMPACT_OPPOSITE_MARGIN_DP: Float = 40f
    const val MOBILE_WIDE_OPPOSITE_SLOPE: Float = 0.50f
    const val MOBILE_BASE_MAX_BUBBLE_WIDTH_DP: Float = 480f
    const val MOBILE_MAX_FONT_SCALE: Float = 1.25f
    const val MOBILE_FALLBACK_MAX_WIDTH_DP: Float = 360f

    const val DESKTOP_COMPACT_BREAKPOINT_DP: Float = 440f
    const val DESKTOP_COMPACT_OPPOSITE_MARGIN_DP: Float = 44f
    const val DESKTOP_WIDE_OPPOSITE_SLOPE: Float = 0.50f
    const val DESKTOP_BASE_MAX_BUBBLE_WIDTH_DP: Float = 600f
    const val DESKTOP_MAX_FONT_SCALE: Float = 1.25f
    const val DESKTOP_FALLBACK_MAX_WIDTH_DP: Float = 560f

    const val MEDIA_CAPTION_MIN_WIDTH_DP: Float = 260f

    fun fontScaleForCeiling(
        profile: ChatBubbleWidthProfile,
        fontSizeSp: Float,
    ): Float {
        if (!fontSizeSp.isFinite() || fontSizeSp <= DEFAULT_FONT_SIZE_SP) return 1f
        val maxScale = when (profile) {
            ChatBubbleWidthProfile.MOBILE -> MOBILE_MAX_FONT_SCALE
            ChatBubbleWidthProfile.DESKTOP -> DESKTOP_MAX_FONT_SCALE
        }
        return (fontSizeSp / DEFAULT_FONT_SIZE_SP).coerceIn(1f, maxScale)
    }

    fun fallbackMaxBubbleWidthDp(
        profile: ChatBubbleWidthProfile,
        fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    ): Float {
        val base = when (profile) {
            ChatBubbleWidthProfile.MOBILE -> MOBILE_FALLBACK_MAX_WIDTH_DP
            ChatBubbleWidthProfile.DESKTOP -> DESKTOP_FALLBACK_MAX_WIDTH_DP
        }
        return base * fontScaleForCeiling(profile, fontSizeSp)
    }

    fun computeMaxBubbleWidthDp(
        paneWidthDp: Float,
        profile: ChatBubbleWidthProfile,
        ownSideEdgePaddingDp: Float,
        ownSideOccupiedDp: Float = 0f,
        fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    ): Float {
        if (!paneWidthDp.isFinite() || paneWidthDp <= 0f) {
            return fallbackMaxBubbleWidthDp(profile, fontSizeSp)
        }
        val safeEdgePad = ownSideEdgePaddingDp.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
        val safeOwnOccupied = ownSideOccupiedDp.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f

        val breakpoint: Float
        val compactOppositeMargin: Float
        val wideSlope: Float
        val baseCeiling: Float
        when (profile) {
            ChatBubbleWidthProfile.MOBILE -> {
                breakpoint = MOBILE_COMPACT_BREAKPOINT_DP
                compactOppositeMargin = MOBILE_COMPACT_OPPOSITE_MARGIN_DP
                wideSlope = MOBILE_WIDE_OPPOSITE_SLOPE
                baseCeiling = MOBILE_BASE_MAX_BUBBLE_WIDTH_DP
            }

            ChatBubbleWidthProfile.DESKTOP -> {
                breakpoint = DESKTOP_COMPACT_BREAKPOINT_DP
                compactOppositeMargin = DESKTOP_COMPACT_OPPOSITE_MARGIN_DP
                wideSlope = DESKTOP_WIDE_OPPOSITE_SLOPE
                baseCeiling = DESKTOP_BASE_MAX_BUBBLE_WIDTH_DP
            }
        }

        val extraPaneDp = (paneWidthDp - breakpoint).coerceAtLeast(0f)
        val oppositeMarginDp = compactOppositeMargin + extraPaneDp * wideSlope
        val availableByPaneDp = paneWidthDp - safeEdgePad - safeOwnOccupied - oppositeMarginDp
        val hardRowCapacityDp = (paneWidthDp - safeEdgePad * 2f - safeOwnOccupied).coerceAtLeast(0f)
        val ceilingDp = baseCeiling * fontScaleForCeiling(profile, fontSizeSp)
        val floorDp = min(MIN_READABLE_BUBBLE_WIDTH_DP, hardRowCapacityDp)

        return availableByPaneDp
            .coerceAtMost(ceilingDp)
            .coerceAtLeast(floorDp)
            .coerceAtMost(hardRowCapacityDp)
    }

    /**
     * Bounds the bubble width for `MEDIA_WITH_CAPTION` so flush edge-to-edge photos, albums,
     * and videos do not create a wide empty ledge next to the media on large viewports, while
     * still allowing padded sticker+text bubbles to use the full text bubble width.
     */
    fun computeMediaCaptionMaxWidthPx(
        mediaWidthPx: Int,
        maxBubbleContentWidthPx: Int,
        minCaptionWidthPx: Int,
        allowExpandBeyondMedia: Boolean,
    ): Int {
        val safeMax = maxBubbleContentWidthPx.coerceAtLeast(0)
        if (allowExpandBeyondMedia) return safeMax
        val safeMedia = mediaWidthPx.coerceIn(0, safeMax)
        val safeFloor = minCaptionWidthPx.coerceIn(0, safeMax)
        return maxOf(safeMedia, safeFloor).coerceIn(0, safeMax)
    }
}

fun Modifier.chatBubbleMaxWidth(
    profile: ChatBubbleWidthProfile,
    rowHorizontalPaddingDp: Float,
    ownSideOccupiedDp: Float,
    oppositeSideOccupiedDp: Float,
    fontSizeSp: Float = ChatBubbleWidthPolicy.DEFAULT_FONT_SIZE_SP,
): Modifier = this.then(
    ChatBubbleMaxWidthElement(
        profile = profile,
        rowHorizontalPaddingDp = rowHorizontalPaddingDp,
        ownSideOccupiedDp = ownSideOccupiedDp,
        oppositeSideOccupiedDp = oppositeSideOccupiedDp,
        fontSizeSp = fontSizeSp,
    ),
)

private data class ChatBubbleMaxWidthElement(
    val profile: ChatBubbleWidthProfile,
    val rowHorizontalPaddingDp: Float,
    val ownSideOccupiedDp: Float,
    val oppositeSideOccupiedDp: Float,
    val fontSizeSp: Float,
) : ModifierNodeElement<ChatBubbleMaxWidthNode>() {

    override fun create(): ChatBubbleMaxWidthNode = ChatBubbleMaxWidthNode(
        profile = profile,
        rowHorizontalPaddingDp = rowHorizontalPaddingDp,
        ownSideOccupiedDp = ownSideOccupiedDp,
        oppositeSideOccupiedDp = oppositeSideOccupiedDp,
        fontSizeSp = fontSizeSp,
    )

    override fun update(node: ChatBubbleMaxWidthNode) {
        val changed = node.profile != profile ||
            node.rowHorizontalPaddingDp != rowHorizontalPaddingDp ||
            node.ownSideOccupiedDp != ownSideOccupiedDp ||
            node.oppositeSideOccupiedDp != oppositeSideOccupiedDp ||
            node.fontSizeSp != fontSizeSp
        node.profile = profile
        node.rowHorizontalPaddingDp = rowHorizontalPaddingDp
        node.ownSideOccupiedDp = ownSideOccupiedDp
        node.oppositeSideOccupiedDp = oppositeSideOccupiedDp
        node.fontSizeSp = fontSizeSp
        if (changed) {
            node.invalidateMeasurement()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "chatBubbleMaxWidth"
        properties["profile"] = profile
        properties["rowHorizontalPaddingDp"] = rowHorizontalPaddingDp
        properties["ownSideOccupiedDp"] = ownSideOccupiedDp
        properties["oppositeSideOccupiedDp"] = oppositeSideOccupiedDp
        properties["fontSizeSp"] = fontSizeSp
    }
}

private class ChatBubbleMaxWidthNode(
    var profile: ChatBubbleWidthProfile,
    var rowHorizontalPaddingDp: Float,
    var ownSideOccupiedDp: Float,
    var oppositeSideOccupiedDp: Float,
    var fontSizeSp: Float,
) : LayoutModifierNode, Modifier.Node() {

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val maxWidthPx = if (constraints.hasBoundedWidth) {
            val remainingWidthDp = constraints.maxWidth.toDp().value
            val paneWidthDp = remainingWidthDp +
                rowHorizontalPaddingDp * 2f +
                ownSideOccupiedDp +
                oppositeSideOccupiedDp
            val targetDp = ChatBubbleWidthPolicy.computeMaxBubbleWidthDp(
                paneWidthDp = paneWidthDp,
                profile = profile,
                ownSideEdgePaddingDp = rowHorizontalPaddingDp,
                ownSideOccupiedDp = ownSideOccupiedDp,
                fontSizeSp = fontSizeSp,
            )
            targetDp.dp.roundToPx().coerceIn(constraints.minWidth, constraints.maxWidth)
        } else {
            ChatBubbleWidthPolicy.fallbackMaxBubbleWidthDp(profile, fontSizeSp)
                .dp
                .roundToPx()
                .coerceAtLeast(constraints.minWidth)
        }
        val childConstraints = constraints.copy(
            minWidth = constraints.minWidth.coerceAtMost(maxWidthPx),
            maxWidth = maxWidthPx,
        )
        val placeable = measurable.measure(childConstraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeRelative(0, 0)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int {
        val fallbackPx = ChatBubbleWidthPolicy.fallbackMaxBubbleWidthDp(profile, fontSizeSp).dp.roundToPx()
        return measurable.minIntrinsicWidth(height).coerceAtMost(fallbackPx)
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int {
        val fallbackPx = ChatBubbleWidthPolicy.fallbackMaxBubbleWidthDp(profile, fontSizeSp).dp.roundToPx()
        return measurable.maxIntrinsicWidth(height).coerceAtMost(fallbackPx)
    }
}
