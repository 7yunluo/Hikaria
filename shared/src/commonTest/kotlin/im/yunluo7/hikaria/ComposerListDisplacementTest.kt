// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.ui.animation.ComposerListDisplacement
import im.yunluo7.hikaria.ui.animation.ComposerPanelDisplacementHandle
import im.yunluo7.hikaria.ui.animation.ComposerPanelDisplacementSlice
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComposerListDisplacementTest {

    @Test
    fun singlePanelHandoffBetweenTranslationAndSettledPaddingHasZeroJump() {
        val heightDp = 180.dp
        val heightPx = 360f // density = 2f

        // Closed
        assertEquals(0.dp, ComposerListDisplacement.computeSettledDp(heightDp, isSettledOpen = false))
        assertEquals(
            0f,
            ComposerListDisplacement.computeSliceTranslationPx(
                ComposerPanelDisplacementSlice(
                    heightPx = heightPx,
                    progress = 0f,
                    isInLayout = false,
                    isSettledOpen = false,
                ),
            ),
            0.01f,
        )

        // Mid-open (p = 0.5)
        assertEquals(
            -180f,
            ComposerListDisplacement.computeSliceTranslationPx(
                ComposerPanelDisplacementSlice(
                    heightPx = heightPx,
                    progress = 0.5f,
                    isInLayout = true,
                    isSettledOpen = false,
                ),
            ),
            0.01f,
        )

        // Just before settle (p = 1.0, not settled yet): total visual shift = -360px
        val beforeSettleVisualShiftPx =
            -ComposerListDisplacement.computeSettledDp(heightDp, isSettledOpen = false).value * 2f +
                ComposerListDisplacement.computeSliceTranslationPx(
                    ComposerPanelDisplacementSlice(
                        heightPx = heightPx,
                        progress = 1f,
                        isInLayout = true,
                        isSettledOpen = false,
                    ),
                )
        // Immediately after settle: padding = 180dp (-360px), translationY = 0px -> identical -360px
        val afterSettleVisualShiftPx =
            -ComposerListDisplacement.computeSettledDp(heightDp, isSettledOpen = true).value * 2f +
                ComposerListDisplacement.computeSliceTranslationPx(
                    ComposerPanelDisplacementSlice(
                        heightPx = heightPx,
                        progress = 1f,
                        isInLayout = true,
                        isSettledOpen = true,
                    ),
                )
        assertEquals(-360f, beforeSettleVisualShiftPx, 0.01f)
        assertEquals(beforeSettleVisualShiftPx, afterSettleVisualShiftPx, 0.01f)
    }

    @Test
    fun multiplePanelsCombineAdditivelyAcrossCrossfadeAndReplyOverlay() {
        // Emoji (320px) closing at p=0.4 while Attach (180px) opens at p=0.6 and Reply (58px) opens at p=0.5
        val totalShift = ComposerListDisplacement.computeTotalTranslationPx(
            ComposerPanelDisplacementSlice(heightPx = 320f, progress = 0.4f, isInLayout = true, isSettledOpen = false),
            ComposerPanelDisplacementSlice(heightPx = 180f, progress = 0.6f, isInLayout = true, isSettledOpen = false),
            ComposerPanelDisplacementSlice(heightPx = 58f, progress = 0.5f, isInLayout = true, isSettledOpen = false),
        )
        assertEquals(-(128f + 108f + 29f), totalShift, 0.01f)

        // Settled panels contribute 0 to translationY while animating sibling still shifts smoothly
        val partialShift = ComposerListDisplacement.computeTotalTranslationPx(
            ComposerPanelDisplacementSlice(heightPx = 320f, progress = 1f, isInLayout = true, isSettledOpen = true),
            ComposerPanelDisplacementSlice(heightPx = 58f, progress = 0.5f, isInLayout = true, isSettledOpen = false),
        )
        assertEquals(-29f, partialShift, 0.01f)
    }

    @Test
    fun baseChromeSubtractionAndUpperChromeCompensationPreventFrameZeroJumps() {
        // Total dock grew from 64dp to 64 + 180 (attach) + 58 (reply) = 302dp
        val chrome = ComposerListDisplacement.computeBaseChromeDp(
            totalMeasuredDockDp = 302.dp,
            minChromeDp = 56.dp,
            0.dp,
            180.dp,
            58.dp,
        )
        assertEquals(64.dp, chrome)

        // Clamped safely to minimum chrome height
        assertEquals(
            56.dp,
            ComposerListDisplacement.computeBaseChromeDp(
                totalMeasuredDockDp = 40.dp,
                minChromeDp = 56.dp,
                20.dp,
            ),
        )

        // Upper chrome starts compensated down by full panel height at p=0, lands at 0 at p=1 / settled
        assertEquals(180f, ComposerListDisplacement.computeUpperChromeCompensationPx(180f, 0f, true, false), 0.01f)
        assertEquals(90f, ComposerListDisplacement.computeUpperChromeCompensationPx(180f, 0.5f, true, false), 0.01f)
        assertEquals(0f, ComposerListDisplacement.computeUpperChromeCompensationPx(180f, 1f, true, false), 0.01f)
        assertEquals(0f, ComposerListDisplacement.computeUpperChromeCompensationPx(180f, 0.5f, true, true), 0.01f)
        assertEquals(0f, ComposerListDisplacement.computeUpperChromeCompensationPx(180f, 0.5f, false, false), 0.01f)
    }

    @Test
    fun displacementHandleTracksDropletLifecycleAndPreservesCloseHeight() {
        val state = DropletAdhesionState(
            config = DropletAdhesionConfig.InputBarOverlay,
            initialOpen = false,
            initialDropletEnabled = true,
        )
        val handle = ComposerPanelDisplacementHandle(defaultExtraGapDp = 6.dp)
        handle.state = state

        assertFalse(handle.isInLayout)
        assertFalse(handle.isSettledOpen)
        assertFalse(handle.isAnimating)
        assertEquals(0.dp, handle.activeLayoutHeightDp)
        assertEquals(0.dp, handle.settledBottomDp)

        // Start opening
        state.setTarget(true)
        handle.updateMeasuredHeight(measuredHeightDp = 52.dp, inColumnSpacingDp = 6.dp)
        assertTrue(handle.isInLayout)
        assertFalse(handle.isSettledOpen)
        assertTrue(handle.isAnimating)
        assertEquals(58.dp, handle.activeLayoutHeightDp)
        assertEquals(64.dp, handle.effectiveHeightDp) // 58 + 6 extra gap
        assertEquals(0.dp, handle.settledBottomDp)

        // Settle open
        state.snapTo(true)
        assertTrue(handle.isInLayout)
        assertTrue(handle.isSettledOpen)
        assertFalse(handle.isAnimating)
        assertEquals(64.dp, handle.settledBottomDp)

        // Start closing: settledBottomDp drops immediately while effectiveHeightDp stays cached for glide-down
        state.setTarget(false)
        assertTrue(handle.isInLayout)
        assertFalse(handle.isSettledOpen)
        assertTrue(handle.isAnimating)
        assertEquals(0.dp, handle.settledBottomDp)
        assertEquals(64.dp, handle.effectiveHeightDp)
        assertEquals(1f, handle.progress, 0.01f)

        // Finish closing: activeLayoutHeightDp drops to 0.dp immediately on !isInLayout
        state.snapTo(false)
        assertFalse(handle.isInLayout)
        assertFalse(handle.isSettledOpen)
        assertFalse(handle.isAnimating)
        assertEquals(0.dp, handle.activeLayoutHeightDp)
        assertEquals(0.dp, handle.settledBottomDp)
        assertEquals(64.dp, handle.effectiveHeightDp) // cached for next open
    }

    @Test
    fun compositionSnapshotPreventsDoubleDisplacementAcrossSideEffectCloseStart() {
        val state = DropletAdhesionState(
            config = DropletAdhesionConfig.Default,
            initialOpen = true,
            initialDropletEnabled = true,
        )
        val handle = ComposerPanelDisplacementHandle()
        handle.state = state
        handle.updateMeasuredHeight(180.dp)

        // Frame 0 composition captures settled-open snapshot BEFORE SideEffect runs setTarget(false)
        val frame0Snapshot = handle.captureCompositionSnapshot()
        assertTrue(frame0Snapshot.isSettledOpen)
        assertEquals(180.dp, frame0Snapshot.settledBottomDp)

        // Frame 0 SideEffect starts closing while frame.p is still 1.0f
        state.setTarget(false)
        assertFalse(handle.isSettledOpen)
        assertEquals(1f, handle.progress, 0.01f)

        // Frame 0 draw reads frame0Snapshot (NOT mutated handle.isSettledOpen) -> 0f translation -> NO double shift!
        val frame0TranslationPx = ComposerListDisplacement.computeSliceTranslationPx(
            ComposerPanelDisplacementSlice(
                heightPx = frame0Snapshot.effectiveHeightDp.value * 2f,
                progress = handle.progress,
                isInLayout = frame0Snapshot.isInLayout,
                isSettledOpen = frame0Snapshot.isSettledOpen,
            ),
        )
        assertEquals(0f, frame0TranslationPx, 0.01f)

        // Frame 1 composition captures closing snapshot: settledBottomDp=0, translationPx=-360px -> continuous!
        val frame1Snapshot = handle.captureCompositionSnapshot()
        assertFalse(frame1Snapshot.isSettledOpen)
        assertTrue(frame1Snapshot.isInLayout)
        assertEquals(0.dp, frame1Snapshot.settledBottomDp)
        val frame1TranslationPx = ComposerListDisplacement.computeSliceTranslationPx(
            ComposerPanelDisplacementSlice(
                heightPx = frame1Snapshot.effectiveHeightDp.value * 2f,
                progress = handle.progress,
                isInLayout = frame1Snapshot.isInLayout,
                isSettledOpen = frame1Snapshot.isSettledOpen,
            ),
        )
        assertEquals(-360f, frame1TranslationPx, 0.01f)
    }
}
