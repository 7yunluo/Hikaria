// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.components.computeOverlayParallaxProgress
import im.yunluo7.hikaria.ui.components.computeSwipeBackFinishDurationMs
import im.yunluo7.hikaria.ui.components.shouldAbortSwipeBackBeforeLock
import im.yunluo7.hikaria.ui.components.shouldDismissSwipeBack
import im.yunluo7.hikaria.ui.components.shouldLockSwipeBack
import im.yunluo7.hikaria.ui.components.shouldQuickFlingSwipeBack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramSwipeBackTest {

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
    fun finishDurationScalesAndClampsWithinTelegramBounds() {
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
}
