// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.components.computeOverlayParallaxProgress
import im.yunluo7.hikaria.ui.components.computePredictiveBackCardTransform
import im.yunluo7.hikaria.ui.components.computePredictiveBackExitDurationMs
import im.yunluo7.hikaria.ui.components.computeSwipeBackFinishDurationMs
import im.yunluo7.hikaria.ui.components.shouldAbortSwipeBackBeforeLock
import im.yunluo7.hikaria.ui.components.shouldDismissSwipeBack
import im.yunluo7.hikaria.ui.components.shouldLockSwipeBack
import im.yunluo7.hikaria.ui.components.shouldQuickFlingSwipeBack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeBackGestureTest {

    @Test
    fun shouldLockRequiresRightwardHorizontalBiasAndSlop() {
        val lockSlop = 72f
        assertFalse(shouldLockSwipeBack(totalDx = 60f, totalDy = 0f, lockSlopPx = lockSlop))
        assertFalse(shouldLockSwipeBack(totalDx = -80f, totalDy = 0f, lockSlopPx = lockSlop))
        assertFalse(shouldLockSwipeBack(totalDx = 80f, totalDy = 30f, lockSlopPx = lockSlop))
        assertTrue(shouldLockSwipeBack(totalDx = 80f, totalDy = 20f, lockSlopPx = lockSlop))
    }

    @Test
    fun shouldAbortRejectsLeftSwipeAndVerticalScroll() {
        val touchSlop = 24f
        assertTrue(shouldAbortSwipeBackBeforeLock(totalDx = -30f, totalDy = 0f, touchSlopPx = touchSlop))
        assertTrue(shouldAbortSwipeBackBeforeLock(totalDx = 10f, totalDy = 30f, touchSlopPx = touchSlop))
        assertTrue(shouldAbortSwipeBackBeforeLock(totalDx = 30f, totalDy = 30f, touchSlopPx = touchSlop))
        assertFalse(shouldAbortSwipeBackBeforeLock(totalDx = 40f, totalDy = 10f, touchSlopPx = touchSlop))
    }

    @Test
    fun shouldDismissChecksDistanceVelocityAndReverseFlick() {
        val width = 1080f
        val flingDismissVel = 3450f
        val flingCancelVel = 1050f

        assertTrue(
            shouldDismissSwipeBack(
                offsetPx = 360f,
                containerWidthPx = width,
                velocityXPxPerSec = 0f,
                velocityYPxPerSec = 0f,
                flingDismissVelocityPxPerSec = flingDismissVel,
                flingCancelVelocityPxPerSec = flingCancelVel,
            ),
        )

        assertTrue(
            shouldDismissSwipeBack(
                offsetPx = 100f,
                containerWidthPx = width,
                velocityXPxPerSec = 3600f,
                velocityYPxPerSec = 200f,
                flingDismissVelocityPxPerSec = flingDismissVel,
                flingCancelVelocityPxPerSec = flingCancelVel,
            ),
        )

        assertFalse(
            shouldDismissSwipeBack(
                offsetPx = 200f,
                containerWidthPx = width,
                velocityXPxPerSec = 400f,
                velocityYPxPerSec = 0f,
                flingDismissVelocityPxPerSec = flingDismissVel,
                flingCancelVelocityPxPerSec = flingCancelVel,
            ),
        )

        assertFalse(
            shouldDismissSwipeBack(
                offsetPx = 500f,
                containerWidthPx = width,
                velocityXPxPerSec = -1200f,
                velocityYPxPerSec = 0f,
                flingDismissVelocityPxPerSec = flingDismissVel,
                flingCancelVelocityPxPerSec = flingCancelVel,
            ),
        )
    }

    @Test
    fun shouldQuickFlingRequiresRightwardMotionAndPredominantlyHorizontalVelocity() {
        assertTrue(
            shouldQuickFlingSwipeBack(
                totalDx = 40f,
                touchSlopPx = 24f,
                velocityXPxPerSec = 3600f,
                velocityYPxPerSec = 500f,
                flingDismissVelocityPxPerSec = 3450f,
            ),
        )
        assertFalse(
            shouldQuickFlingSwipeBack(
                totalDx = 12f,
                touchSlopPx = 24f,
                velocityXPxPerSec = 3600f,
                velocityYPxPerSec = 0f,
                flingDismissVelocityPxPerSec = 3450f,
            ),
        )
        assertFalse(
            shouldQuickFlingSwipeBack(
                totalDx = 40f,
                touchSlopPx = 24f,
                velocityXPxPerSec = 3600f,
                velocityYPxPerSec = 3800f,
                flingDismissVelocityPxPerSec = 3450f,
            ),
        )
    }

    @Test
    fun finishDurationScalesAndClampsWithinExpectedBounds() {
        assertEquals(200, computeSwipeBackFinishDurationMs(0f, 1000f, dismissing = true))
        assertEquals(100, computeSwipeBackFinishDurationMs(500f, 1000f, dismissing = true))
        assertEquals(50, computeSwipeBackFinishDurationMs(950f, 1000f, dismissing = true))

        assertEquals(120, computeSwipeBackFinishDurationMs(100f, 1000f, dismissing = false))
        assertEquals(160, computeSwipeBackFinishDurationMs(500f, 1000f, dismissing = false))
        assertEquals(320, computeSwipeBackFinishDurationMs(1000f, 1000f, dismissing = false))
    }

    @Test
    fun overlayParallaxDropsImmediatelyWhenSkipExitAnimFollowsSwipeDismiss() {
        assertEquals(
            0f,
            computeOverlayParallaxProgress(
                overlayProgress = 1f,
                isVisible = false,
                skipExitAnim = true,
                backProgress = 0f,
                swipeProgress = 0f,
            ),
            0.0001f,
        )
        assertEquals(
            0.5f,
            computeOverlayParallaxProgress(
                overlayProgress = 1f,
                isVisible = false,
                skipExitAnim = false,
                backProgress = 0f,
                swipeProgress = 0.5f,
            ),
            0.0001f,
        )
        assertEquals(
            0.35f,
            computeOverlayParallaxProgress(
                overlayProgress = 0.7f,
                isVisible = true,
                skipExitAnim = true,
                backProgress = 0.5f,
                swipeProgress = 0f,
            ),
            0.0001f,
        )
    }

    @Test
    fun overlayParallaxSmoothlyDropsDuringPredictiveBackExit() {
        assertEquals(
            0.6f,
            computeOverlayParallaxProgress(
                overlayProgress = 1f,
                isVisible = true,
                skipExitAnim = false,
                backProgress = 0.4f,
                swipeProgress = 0f,
                backExitProgress = 0f,
            ),
            0.0001f,
        )
        assertEquals(
            0.3f,
            computeOverlayParallaxProgress(
                overlayProgress = 1f,
                isVisible = true,
                skipExitAnim = false,
                backProgress = 0.4f,
                swipeProgress = 0f,
                backExitProgress = 0.5f,
            ),
            0.0001f,
        )
        assertEquals(
            0f,
            computeOverlayParallaxProgress(
                overlayProgress = 1f,
                isVisible = true,
                skipExitAnim = false,
                backProgress = 0.4f,
                swipeProgress = 0f,
                backExitProgress = 1f,
            ),
            0.0001f,
        )
    }

    @Test
    fun predictiveBackCardTransformClearsScreenOnCommitForBothEdges() {
        val width = 1080f

        val idle = computePredictiveBackCardTransform(
            widthPx = width,
            dragProgress = 0f,
            isRightEdge = false,
            exitProgress = 0f,
            isExiting = false,
        )
        assertEquals(1f, idle.scale, 0.0001f)
        assertEquals(0f, idle.translationX, 0.0001f)
        assertFalse(idle.clip)

        val leftDrag = computePredictiveBackCardTransform(
            widthPx = width,
            dragProgress = 0.5f,
            isRightEdge = false,
            exitProgress = 0f,
            isExiting = false,
        )
        assertEquals(0.96f, leftDrag.scale, 0.0001f)
        assertEquals(width * 0.06f, leftDrag.translationX, 0.001f)
        assertTrue(leftDrag.clip)

        val rightDrag = computePredictiveBackCardTransform(
            widthPx = width,
            dragProgress = 0.5f,
            isRightEdge = true,
            exitProgress = 0f,
            isExiting = false,
        )
        assertEquals(0.96f, rightDrag.scale, 0.0001f)
        assertEquals(-width * 0.06f, rightDrag.translationX, 0.001f)
        assertTrue(rightDrag.clip)

        val rightExitStart = computePredictiveBackCardTransform(
            widthPx = width,
            dragProgress = 0.5f,
            isRightEdge = true,
            exitProgress = 0f,
            isExiting = true,
        )
        assertEquals(rightDrag.scale, rightExitStart.scale, 0.0001f)
        assertEquals(rightDrag.translationX, rightExitStart.translationX, 0.001f)
        assertTrue(rightExitStart.clip)

        for (isRightEdge in listOf(false, true)) {
            for (drag in listOf(0f, 0.5f, 1f)) {
                val exitEnd = computePredictiveBackCardTransform(
                    widthPx = width,
                    dragProgress = drag,
                    isRightEdge = isRightEdge,
                    exitProgress = 1f,
                    isExiting = true,
                )
                val visualLeftEdge = exitEnd.translationX + width * (1f - exitEnd.scale) * 0.5f
                assertTrue(
                    "Card must be fully off-screen for isRightEdge=$isRightEdge drag=$drag (leftEdge=$visualLeftEdge)",
                    visualLeftEdge >= width,
                )
            }
        }
    }

    @Test
    fun predictiveBackExitDurationIsBoundedAndAccountsForRightEdgeTravel() {
        val leftDuration = computePredictiveBackExitDurationMs(dragProgress = 0.5f, isRightEdge = false)
        val rightDuration = computePredictiveBackExitDurationMs(dragProgress = 0.5f, isRightEdge = true)
        assertTrue(leftDuration in 130..210)
        assertTrue(rightDuration in 130..210)
        assertTrue(rightDuration > leftDuration)

        assertEquals(183, computePredictiveBackExitDurationMs(dragProgress = 0f, isRightEdge = false))
    }
}
