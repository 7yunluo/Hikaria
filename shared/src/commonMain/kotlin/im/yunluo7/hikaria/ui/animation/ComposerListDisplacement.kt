// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.animation

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Snapshot of one bottom composer panel/overlay (emoji panel, attach menu, or reply banner)
 * used to synchronize message-list displacement with its open/close animation.
 */
@Immutable
data class ComposerPanelDisplacementSlice(
    val heightPx: Float,
    val progress: Float,
    val isInLayout: Boolean,
    val isSettledOpen: Boolean,
    val syncListWithPanel: Boolean = true,
)

/**
 * Immutable composition-phase snapshot of a [ComposerPanelDisplacementHandle].
 *
 * Capturing this snapshot during composition and passing it to BOTH settled bottom padding AND
 * `graphicsLayer` draw lambdas guarantees they never disagree across `SideEffect` mutations on
 * the same frame (preventing 1-frame double-displacement flickers when closing starts).
 */
@Immutable
data class ComposerPanelDisplacementSnapshot(
    val effectiveHeightDp: Dp,
    val isInLayout: Boolean,
    val isSettledOpen: Boolean,
) {
    val settledBottomDp: Dp
        get() = ComposerListDisplacement.computeSettledDp(effectiveHeightDp, isSettledOpen)
}

/**
 * Shared state holder bridging a [DropletAdhesionState]-driven composer panel/overlay with
 * message-list displacement math across both Android and Desktop.
 */
@Stable
class ComposerPanelDisplacementHandle(
    private val defaultExtraGapDp: Dp = 0.dp,
) {
    var state: DropletAdhesionState? by mutableStateOf(null)
    var layoutHeightDp: Dp by mutableStateOf(0.dp)
    var totalHeightDp: Dp by mutableStateOf(0.dp)
    var extraGapDp: Dp by mutableStateOf(defaultExtraGapDp)

    val isInLayout: Boolean
        get() = state?.isVisible == true

    val isSettledOpen: Boolean
        get() = state?.let { it.isOpen && it.isPanelSettled } == true

    val isAnimating: Boolean
        get() = isInLayout && !isSettledOpen

    val progress: Float
        get() = state?.frame?.p?.coerceIn(0f, 1f) ?: 0f

    /**
     * Current layout height occupied inside its parent composer `Column`, immediately dropping
     * to `0.dp` the frame [isInLayout] becomes `false` so base chrome subtraction never flickers.
     */
    val activeLayoutHeightDp: Dp
        get() = if (isInLayout) layoutHeightDp else 0.dp

    /**
     * Stable full height (including optional gap) used for both settled bottom padding and
     * animated `translationY` so closing never snaps to `0.dp` before animation completes.
     */
    val effectiveHeightDp: Dp
        get() = if (totalHeightDp > 0.dp) totalHeightDp + extraGapDp else 0.dp

    val settledBottomDp: Dp
        get() = ComposerListDisplacement.computeSettledDp(
            panelHeightDp = effectiveHeightDp,
            isSettledOpen = isSettledOpen,
        )

    fun captureCompositionSnapshot(): ComposerPanelDisplacementSnapshot =
        ComposerPanelDisplacementSnapshot(
            effectiveHeightDp = effectiveHeightDp,
            isInLayout = isInLayout,
            isSettledOpen = isSettledOpen,
        )

    fun updateMeasuredHeight(measuredHeightDp: Dp, inColumnSpacingDp: Dp = 0.dp) {
        if (measuredHeightDp > 0.dp) {
            val total = measuredHeightDp + inColumnSpacingDp
            if (layoutHeightDp != total) layoutHeightDp = total
            if (totalHeightDp != total) totalHeightDp = total
        } else if (layoutHeightDp != 0.dp) {
            layoutHeightDp = 0.dp
        }
    }

    fun clearAttachment() {
        state = null
        layoutHeightDp = 0.dp
    }
}

/**
 * Shared math for pushing the message list and bottom floating controls upward in exact lockstep
 * with opening/closing composer panels (emoji panel, `+` attach menu, and reply banner), handing
 * off seamlessly to settled bottom `contentPadding` with zero 1-frame jump.
 */
object ComposerListDisplacement {
    fun computeSliceTranslationPx(slice: ComposerPanelDisplacementSlice): Float {
        if (!slice.isInLayout || slice.isSettledOpen || !slice.syncListWithPanel || slice.heightPx <= 0f) {
            return 0f
        }
        return -(slice.heightPx * slice.progress.coerceIn(0f, 1f))
    }

    fun computeTotalTranslationPx(vararg slices: ComposerPanelDisplacementSlice): Float {
        var total = 0f
        for (i in slices.indices) {
            total += computeSliceTranslationPx(slices[i])
        }
        return total
    }

    fun computeSettledDp(panelHeightDp: Dp, isSettledOpen: Boolean): Dp =
        if (isSettledOpen && panelHeightDp > 0.dp) panelHeightDp else 0.dp

    /**
     * Downward `translationY` (>= 0f) applied to sibling overlays stacked ABOVE an animating
     * full-height panel in the same `Column`, so upper banners glide upward continuously instead
     * of jumping to the full height on Frame 0.
     */
    fun computeUpperChromeCompensationPx(
        panelHeightPx: Float,
        progress: Float,
        isInLayout: Boolean,
        isSettledOpen: Boolean,
    ): Float {
        if (!isInLayout || isSettledOpen || panelHeightPx <= 0f) return 0f
        return panelHeightPx * (1f - progress.coerceIn(0f, 1f))
    }

    /**
     * Computes base composer chrome height by stripping animating/displacing panel layout heights
     * so base padding and bottom edge fades stay stable during open/close animations.
     */
    fun computeBaseChromeDp(
        totalMeasuredDockDp: Dp,
        minChromeDp: Dp,
        displacedFirstDp: Dp = 0.dp,
        displacedSecondDp: Dp = 0.dp,
        displacedThirdDp: Dp = 0.dp,
    ): Dp {
        var remaining = totalMeasuredDockDp
        if (displacedFirstDp > 0.dp) remaining -= displacedFirstDp
        if (displacedSecondDp > 0.dp) remaining -= displacedSecondDp
        if (displacedThirdDp > 0.dp) remaining -= displacedThirdDp
        return remaining.coerceAtLeast(minChromeDp)
    }
}
