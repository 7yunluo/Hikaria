// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.media.computeViewerZoomPolicy
import im.yunluo7.hikaria.ui.screens.clampSeekTargetMs
import im.yunluo7.hikaria.ui.screens.computeDoubleTapTargetOffset
import im.yunluo7.hikaria.ui.screens.computeDragDismissBackgroundAlpha
import im.yunluo7.hikaria.ui.screens.computeFittedImageSize
import im.yunluo7.hikaria.ui.screens.computePanBounds
import im.yunluo7.hikaria.ui.screens.computePinchTargetOffset
import im.yunluo7.hikaria.ui.screens.formatVideoSpeedLabel
import im.yunluo7.hikaria.ui.screens.nextVideoPlaybackSpeed
import im.yunluo7.hikaria.ui.screens.resolveChromeVisibilityOnScaleChange
import im.yunluo7.hikaria.ui.screens.shouldAbortVerticalDismissDrag
import im.yunluo7.hikaria.ui.screens.shouldDismissOnVerticalDragRelease
import im.yunluo7.hikaria.ui.screens.shouldLockVerticalDismissDrag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageViewerGestureTest {

    @Test
    fun computeFittedImageSizeHandlesLandscapePortraitAndInvalidInputs() {
        val (lw, lh) = computeFittedImageSize(
            containerWidth = 1080f,
            containerHeight = 2400f,
            imageWidth = 1920f,
            imageHeight = 1080f,
        )
        assertEquals(1080f, lw, 0.01f)
        assertEquals(607.5f, lh, 0.01f)

        val (pw, ph) = computeFittedImageSize(
            containerWidth = 1080f,
            containerHeight = 2400f,
            imageWidth = 1080f,
            imageHeight = 3000f,
        )
        assertEquals(864f, pw, 0.01f)
        assertEquals(2400f, ph, 0.01f)

        val (fw, fh) = computeFittedImageSize(
            containerWidth = 1080f,
            containerHeight = 2400f,
            imageWidth = 0f,
            imageHeight = -10f,
        )
        assertEquals(1080f, fw, 0.01f)
        assertEquals(2400f, fh, 0.01f)
    }

    @Test
    fun computePanBoundsMatchesExpectedMinMax() {
        // Fitted landscape image: 1080 x 600 inside 1080 x 2400 container
        val (maxX1, maxY1) = computePanBounds(1080f, 2400f, 1080f, 600f, scale = 1f)
        assertEquals(0f, maxX1, 0.01f)
        assertEquals(0f, maxY1, 0.01f)

        // At 2x zoom: horizontal overflows (2160 > 1080), vertical still fits (1200 < 2400)
        val (maxX2, maxY2) = computePanBounds(1080f, 2400f, 1080f, 600f, scale = 2f)
        assertEquals(540f, maxX2, 0.01f)
        assertEquals(0f, maxY2, 0.01f)

        // At 5x zoom: both axes overflow
        val (maxX5, maxY5) = computePanBounds(1080f, 2400f, 1080f, 600f, scale = 5f)
        assertEquals(2160f, maxX5, 0.01f)
        assertEquals(300f, maxY5, 0.01f)
    }

    @Test
    fun verticalDismissLockAndAbortFollowExpectedThresholds() {
        val threshold = 90f
        val touchSlop = 24f

        // Swipe down and swipe up lock once past threshold with 2x vertical bias
        assertTrue(shouldLockVerticalDismissDrag(totalDx = 10f, totalDy = 95f, thresholdPx = threshold))
        assertTrue(shouldLockVerticalDismissDrag(totalDx = -10f, totalDy = -95f, thresholdPx = threshold))

        // Below threshold or too diagonal fails to lock
        assertFalse(shouldLockVerticalDismissDrag(totalDx = 0f, totalDy = 89f, thresholdPx = threshold))
        assertFalse(shouldLockVerticalDismissDrag(totalDx = 50f, totalDy = 95f, thresholdPx = threshold))

        // Horizontal paging swipe aborts vertical dismiss
        assertTrue(shouldAbortVerticalDismissDrag(totalDx = 30f, totalDy = 10f, touchSlopPx = touchSlop))
        assertTrue(shouldAbortVerticalDismissDrag(totalDx = -30f, totalDy = -10f, touchSlopPx = touchSlop))
        assertFalse(shouldAbortVerticalDismissDrag(totalDx = 10f, totalDy = 30f, touchSlopPx = touchSlop))
        assertFalse(shouldAbortVerticalDismissDrag(totalDx = 15f, totalDy = 5f, touchSlopPx = touchSlop))
    }

    @Test
    fun dragDismissBackgroundAlphaInterpolatesAndClamps() {
        val width = 1000f // maxValue = 250f
        assertEquals(1f, computeDragDismissBackgroundAlpha(0f, width), 0.001f)
        assertEquals(0.675f, computeDragDismissBackgroundAlpha(125f, width), 0.001f)
        assertEquals(0.675f, computeDragDismissBackgroundAlpha(-125f, width), 0.001f)
        assertEquals(0.35f, computeDragDismissBackgroundAlpha(250f, width), 0.001f)
        assertEquals(0.35f, computeDragDismissBackgroundAlpha(600f, width), 0.001f)
    }

    @Test
    fun verticalDragReleaseDismissesByDistanceOrMatchingFling() {
        val height = 2400f // threshold = 400f
        val minFling = 60f

        // Distance > H / 6 dismisses even at zero velocity
        assertTrue(shouldDismissOnVerticalDragRelease(401f, 0f, height, minFling))
        assertTrue(shouldDismissOnVerticalDragRelease(-401f, 0f, height, minFling))

        // Distance <= H / 6 with slow release snaps back
        assertFalse(shouldDismissOnVerticalDragRelease(350f, 300f, height, minFling))

        // Fast fling in same direction with sufficient drag dismisses (including gentle 950px/s fling)
        assertTrue(shouldDismissOnVerticalDragRelease(80f, 1500f, height, minFling))
        assertTrue(shouldDismissOnVerticalDragRelease(-80f, -1500f, height, minFling))
        assertTrue(shouldDismissOnVerticalDragRelease(80f, 950f, height, minFling))

        // Fast fling in opposite direction (pulling back) does not dismiss
        assertFalse(shouldDismissOnVerticalDragRelease(80f, -1500f, height, minFling))

        // Fast fling with tiny drag below minFlingDistance does not dismiss
        assertFalse(shouldDismissOnVerticalDragRelease(30f, 1500f, height, minFling))
    }

    @Test
    fun chromeAutoFadesOutOnZoomInAndRestoresOnZoomOut() {
        // Zooming in hides chrome
        val (showOnZoomIn, zoomedIn) = resolveChromeVisibilityOnScaleChange(
            currentShowChrome = true,
            wasZoomed = false,
            newScale = 1.6f,
        )
        assertFalse(showOnZoomIn)
        assertTrue(zoomedIn)

        // Manual tap toggle while remaining zoomed preserves toggled visibility
        val (showAfterTap, stillZoomed) = resolveChromeVisibilityOnScaleChange(
            currentShowChrome = true,
            wasZoomed = true,
            newScale = 2.4f,
        )
        assertTrue(showAfterTap)
        assertTrue(stillZoomed)

        // Zooming back out to 1x restores chrome
        val (showOnZoomOut, zoomedOut) = resolveChromeVisibilityOnScaleChange(
            currentShowChrome = false,
            wasZoomed = true,
            newScale = 1.0f,
        )
        assertTrue(showOnZoomOut)
        assertFalse(zoomedOut)
    }

    @Test
    fun doubleTapAndPinchTargetOffsetKeepFocalPointAndClampToBounds() {
        // Container 1000 x 2000, image fitted to 1000 x 1000, targetScale = 3.0 -> maxX = 1000, maxY = 500
        val (txCenter, tyCenter) = computeDoubleTapTargetOffset(
            tapX = 500f,
            tapY = 1000f,
            containerWidth = 1000f,
            containerHeight = 2000f,
            currentScale = 1f,
            currentOffsetX = 0f,
            currentOffsetY = 0f,
            targetScale = 3f,
            maxPanX = 1000f,
            maxPanY = 500f,
        )
        assertEquals(0f, txCenter, 0.01f)
        assertEquals(0f, tyCenter, 0.01f)

        // Tap near top-left (200, 700) -> cx = -300, cy = -300 -> target = (600, 600), clamped Y to 500
        val (txCorner, tyCorner) = computeDoubleTapTargetOffset(
            tapX = 200f,
            tapY = 700f,
            containerWidth = 1000f,
            containerHeight = 2000f,
            currentScale = 1f,
            currentOffsetX = 0f,
            currentOffsetY = 0f,
            targetScale = 3f,
            maxPanX = 1000f,
            maxPanY = 500f,
        )
        assertEquals(600f, txCorner, 0.01f)
        assertEquals(500f, tyCorner, 0.01f)

        // Pinch from scale 1 -> 2 around (700, 1000) with pan (20, -10)
        // cx = 200, cy = 0 -> x = (200 + 20) - 200 * 2 = -180, y = -10
        val (px, py) = computePinchTargetOffset(
            centroidX = 700f,
            centroidY = 1000f,
            containerWidth = 1000f,
            containerHeight = 2000f,
            oldScale = 1f,
            newScale = 2f,
            oldOffsetX = 0f,
            oldOffsetY = 0f,
            panDx = 20f,
            panDy = -10f,
            maxPanX = 500f,
            maxPanY = 500f,
        )
        assertEquals(-180f, px, 0.01f)
        assertEquals(-10f, py, 0.01f)
    }

    @Test
    fun adaptiveZoomPolicyPairsWithPanBoundsForLongScreenshots() {
        val policy = computeViewerZoomPolicy(
            stageWidth = 1080f,
            stageHeight = 2400f,
            imageWidth = 1080f,
            imageHeight = 12000f,
        )
        assertEquals(5.0f, policy.doubleTapScale, 0.01f)
        assertEquals(12.5f, policy.maxSettledScale, 0.01f)

        val (fittedW, fittedH) = computeFittedImageSize(1080f, 2400f, 1080f, 12000f)
        val (maxPanX, maxPanY) = computePanBounds(1080f, 2400f, fittedW, fittedH, scale = policy.doubleTapScale)
        assertEquals(0f, maxPanX, 0.01f)
        assertEquals(4800f, maxPanY, 0.01f)
    }

    @Test
    fun videoViewerClampSeekAndSpeedSteppingWorkCorrectly() {
        assertEquals(0L, clampSeekTargetMs(-2_000L, 30_000L))
        assertEquals(15_000L, clampSeekTargetMs(15_000L, 30_000L))
        assertEquals(30_000L, clampSeekTargetMs(45_000L, 30_000L))
        assertEquals(5_000L, clampSeekTargetMs(5_000L, 0L))

        assertEquals(1.25f, nextVideoPlaybackSpeed(1.0f), 0.01f)
        assertEquals(1.5f, nextVideoPlaybackSpeed(1.25f), 0.01f)
        assertEquals(2.0f, nextVideoPlaybackSpeed(1.5f), 0.01f)
        assertEquals(0.5f, nextVideoPlaybackSpeed(2.0f), 0.01f)
        assertEquals(1.0f, nextVideoPlaybackSpeed(0.5f), 0.01f)

        assertEquals("0.5x", formatVideoSpeedLabel(0.5f))
        assertEquals("1x", formatVideoSpeedLabel(1.0f))
        assertEquals("1.25x", formatVideoSpeedLabel(1.25f))
        assertEquals("1.5x", formatVideoSpeedLabel(1.5f))
        assertEquals("2x", formatVideoSpeedLabel(2.0f))
    }
}
