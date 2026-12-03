// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.components.ExternalRefreshAction
import im.yunluo7.hikaria.ui.components.NonBlockingPullToRefreshController
import im.yunluo7.hikaria.ui.components.PullToRefreshPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NonBlockingPullToRefreshTest {

    private fun createController(): NonBlockingPullToRefreshController =
        NonBlockingPullToRefreshController(
            triggerThresholdPx = 120f,
            refreshingOffsetPx = 100f,
            maxPullOffsetPx = 300f,
        )

    @Test
    fun pullBelowThresholdDoesNotTriggerRefreshAndResetsToIdle() {
        val controller = createController()

        val consumed = controller.onPostScroll(availableY = 80f, isUserInput = true)
        assertEquals(80f, consumed, 0.01f)
        assertEquals(PullToRefreshPhase.Pulling, controller.phase)
        assertTrue(controller.headerOffsetPx in 1f..119.99f)
        assertTrue(controller.isPullGestureActive)

        val release = controller.finishPullGesture()
        assertNotNull(release)
        assertFalse(release!!.shouldTriggerRefresh)
        assertEquals(0f, release.targetOffsetPx, 0.01f)
        assertEquals(PullToRefreshPhase.Idle, controller.phase)
        assertFalse(controller.isPullGestureActive)
    }

    @Test
    fun pullPastThresholdTriggersRefreshAndConsumesOnlyDownwardFlingVelocity() {
        val controller = createController()
        controller.onPostScroll(availableY = 300f, isUserInput = true)
        assertEquals(PullToRefreshPhase.ThresholdReached, controller.phase)
        assertTrue(controller.headerOffsetPx >= controller.triggerThresholdPx)

        val downwardFling = controller.onPreFling(availableVelocityY = 900f)
        assertEquals(900f, downwardFling.consumedVelocityY, 0.01f)
        val downwardRelease = requireNotNull(downwardFling.releaseResult)
        assertTrue(downwardRelease.shouldTriggerRefresh)
        assertEquals(100f, downwardRelease.targetOffsetPx, 0.01f)
        assertEquals(PullToRefreshPhase.Refreshing, controller.phase)

        // Upward fling velocity at release must never be consumed.
        val controller2 = createController()
        controller2.onPostScroll(availableY = 300f, isUserInput = true)
        assertEquals(PullToRefreshPhase.ThresholdReached, controller2.phase)

        val upwardFling = controller2.onPreFling(availableVelocityY = -800f)
        assertEquals(0f, upwardFling.consumedVelocityY, 0.01f)
        val upwardRelease = requireNotNull(upwardFling.releaseResult)
        assertTrue(upwardRelease.shouldTriggerRefresh)
        assertEquals(PullToRefreshPhase.Refreshing, controller2.phase)
    }

    @Test
    fun reversingDragUpwardDuringPullCollapsesHeaderAndReturnsToIdle() {
        val controller = createController()
        controller.onPostScroll(availableY = 120f, isUserInput = true)
        val pulledOffset = controller.headerOffsetPx
        assertTrue(pulledOffset > 0f)

        // Partial upward drag reduces headerOffsetPx 1:1.
        val halfConsumed = controller.onPreScroll(availableY = -20f)
        assertEquals(-20f, halfConsumed, 0.01f)
        assertEquals(pulledOffset - 20f, controller.headerOffsetPx, 0.01f)
        assertEquals(PullToRefreshPhase.Pulling, controller.phase)

        // Scrolling past remaining offset consumes only remaining headerOffsetPx and passes rest to list.
        val remaining = controller.headerOffsetPx
        val restConsumed = controller.onPreScroll(availableY = -(remaining + 50f))
        assertEquals(-remaining, restConsumed, 0.01f)
        assertEquals(0f, controller.headerOffsetPx, 0.01f)
        assertEquals(PullToRefreshPhase.Idle, controller.phase)
        assertFalse(controller.isPullGestureActive)
        assertEquals(0f, controller.onPreScroll(availableY = -40f), 0.01f)
    }

    @Test
    fun scrollingAndFlingingDuringRefreshingNeverBlocksList() {
        val controller = createController()
        controller.onPostScroll(availableY = 300f, isUserInput = true)
        val release = controller.finishPullGesture()
        assertNotNull(release)
        assertTrue(release!!.shouldTriggerRefresh)
        controller.onExternalRefreshingChanged(true)
        controller.setAnimatedOffset(100f)
        assertEquals(PullToRefreshPhase.Refreshing, controller.phase)

        // Upward scroll collapses header out of view while keeping Refreshing active.
        val partialCollapse = controller.onPreScroll(availableY = -40f)
        assertEquals(-40f, partialCollapse, 0.01f)
        assertEquals(60f, controller.headerOffsetPx, 0.01f)
        assertEquals(PullToRefreshPhase.Refreshing, controller.phase)

        // Remaining upward scroll collapses header to 0 and leaves excess unconsumed for the list.
        val finishCollapse = controller.onPreScroll(availableY = -200f)
        assertEquals(-60f, finishCollapse, 0.01f)
        assertEquals(0f, controller.headerOffsetPx, 0.01f)
        assertEquals(PullToRefreshPhase.Refreshing, controller.phase)

        // Subsequent upward/downward scrolling while scrolled down consumes 0.
        assertEquals(0f, controller.onPreScroll(availableY = -120f), 0.01f)
        assertEquals(0f, controller.onPreScroll(availableY = 120f), 0.01f)
        assertEquals(0f, controller.onPostScroll(availableY = 120f, isUserInput = false), 0.01f)

        // Upward and downward flings during Refreshing NEVER consume velocity.
        assertEquals(0f, controller.onPreFling(-2400f).consumedVelocityY, 0.01f)
        assertEquals(0f, controller.onPreFling(2400f).consumedVelocityY, 0.01f)
    }

    @Test
    fun scrollingBackToTopDuringRefreshingRevealsHeaderCappedAtRefreshingOffset() {
        val controller = createController()
        controller.onPostScroll(availableY = 300f, isUserInput = true)
        controller.finishPullGesture()
        controller.onExternalRefreshingChanged(true)
        controller.setAnimatedOffset(0f)

        // Fling (non-user input) must not pull or re-reveal header.
        assertEquals(0f, controller.onPostScroll(availableY = 80f, isUserInput = false), 0.01f)
        assertEquals(0f, controller.headerOffsetPx, 0.01f)

        // User drag at top re-reveals header up to refreshingOffsetPx without triggering a second refresh.
        val revealed1 = controller.onPostScroll(availableY = 60f, isUserInput = true)
        assertEquals(60f, revealed1, 0.01f)
        assertEquals(60f, controller.headerOffsetPx, 0.01f)

        val revealed2 = controller.onPostScroll(availableY = 100f, isUserInput = true)
        assertEquals(40f, revealed2, 0.01f)
        assertEquals(100f, controller.headerOffsetPx, 0.01f)

        // Extra drag beyond refreshingOffsetPx is not consumed and stays at Refreshing.
        assertEquals(0f, controller.onPostScroll(availableY = 50f, isUserInput = true), 0.01f)
        assertEquals(PullToRefreshPhase.Refreshing, controller.phase)
        assertFalse(controller.isPullGestureActive)
    }

    @Test
    fun refreshCompletionAnimatesWhenVisibleAndCompletesSilentlyWhenScrolledDown() {
        // Case A: Header visible -> RefreshComplete, and scrolling up immediately collapses it.
        val visibleController = createController()
        visibleController.onPostScroll(availableY = 300f, isUserInput = true)
        visibleController.finishPullGesture()
        visibleController.onExternalRefreshingChanged(true)
        visibleController.setAnimatedOffset(100f)

        val action = visibleController.onExternalRefreshingChanged(false)
        assertEquals(ExternalRefreshAction.ShowCompleteAndRetract, action)
        assertEquals(PullToRefreshPhase.RefreshComplete, visibleController.phase)

        // Flings during RefreshComplete never block.
        val fling = visibleController.onPreFling(-1200f)
        assertEquals(0f, fling.consumedVelocityY, 0.01f)
        assertEquals(0f, fling.settleOffsetPx)

        // Upward scroll collapses RefreshComplete immediately back to Idle.
        val consumed = visibleController.onPreScroll(availableY = -150f)
        assertEquals(-100f, consumed, 0.01f)
        assertEquals(0f, visibleController.headerOffsetPx, 0.01f)
        assertEquals(PullToRefreshPhase.Idle, visibleController.phase)

        // Case B: User scrolled down (headerOffsetPx == 0) -> completes silently to Idle.
        val scrolledController = createController()
        scrolledController.onPostScroll(availableY = 300f, isUserInput = true)
        scrolledController.finishPullGesture()
        scrolledController.onExternalRefreshingChanged(true)
        scrolledController.setAnimatedOffset(100f)
        scrolledController.onPreScroll(availableY = -100f)
        assertEquals(0f, scrolledController.headerOffsetPx, 0.01f)

        val silentAction = scrolledController.onExternalRefreshingChanged(false)
        assertEquals(ExternalRefreshAction.None, silentAction)
        assertEquals(PullToRefreshPhase.Idle, scrolledController.phase)
    }

    @Test
    fun cancelOptimisticRefreshRetractsCleanlyToIdle() {
        val controller = createController()
        controller.onPostScroll(availableY = 300f, isUserInput = true)
        val release = controller.finishPullGesture()
        assertNotNull(release)
        assertTrue(release!!.shouldTriggerRefresh)
        assertEquals(PullToRefreshPhase.Refreshing, controller.phase)

        // External refresh stayed false (e.g. offline/unconfigured).
        val target = controller.cancelOptimisticRefresh()
        assertEquals(0f, target)
        assertEquals(PullToRefreshPhase.Idle, controller.phase)

        // When external refresh IS active, cancelOptimisticRefresh is a no-op.
        val activeController = createController()
        activeController.onPostScroll(availableY = 300f, isUserInput = true)
        activeController.finishPullGesture()
        activeController.onExternalRefreshingChanged(true)
        assertNull(activeController.cancelOptimisticRefresh())
        assertEquals(PullToRefreshPhase.Refreshing, activeController.phase)
    }

    @Test
    fun zeroOrNonVerticalScrollConsumesNothing() {
        val controller = createController()
        assertEquals(0f, controller.onPreScroll(availableY = 0f), 0.01f)
        assertEquals(0f, controller.onPreScroll(availableY = 50f), 0.01f)
        assertEquals(0f, controller.onPostScroll(availableY = 0f, isUserInput = true), 0.01f)
        assertEquals(0f, controller.onPostScroll(availableY = -50f, isUserInput = true), 0.01f)
        assertEquals(PullToRefreshPhase.Idle, controller.phase)
        assertEquals(0f, controller.headerOffsetPx, 0.01f)
    }

    @Test
    fun partialUpwardNudgeDuringRefreshCompleteSettlesBackToZeroOnSlowRelease() {
        val controller = createController()
        controller.onPostScroll(availableY = 300f, isUserInput = true)
        controller.finishPullGesture()
        controller.onExternalRefreshingChanged(true)
        controller.setAnimatedOffset(100f)
        controller.onExternalRefreshingChanged(false)
        assertEquals(PullToRefreshPhase.RefreshComplete, controller.phase)

        // Small upward nudge leaves header partially open, followed by a zero/positive velocity release.
        controller.onPreScroll(availableY = -30f)
        assertEquals(70f, controller.headerOffsetPx, 0.01f)
        val preFling = controller.onPreFling(availableVelocityY = 0f)
        assertEquals(0f, preFling.settleOffsetPx)
    }
}
