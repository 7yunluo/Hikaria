// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowDragAreaTest {
    @Test
    fun `drag threshold gives clickable regions slightly more slop`() {
        assertEquals(3, windowDragThresholdPx(hasClickAction = false))
        assertEquals(5, windowDragThresholdPx(hasClickAction = true))

        assertFalse(isWindowDragThresholdReached(dx = 4, dy = 4, thresholdPx = windowDragThresholdPx(true)))
        assertTrue(isWindowDragThresholdReached(dx = 5, dy = 0, thresholdPx = windowDragThresholdPx(true)))
        assertTrue(isWindowDragThresholdReached(dx = 0, dy = -3, thresholdPx = windowDragThresholdPx(false)))
    }

    @Test
    fun `click triggers only when drag did not start and pointer released inside bounds`() {
        assertTrue(
            shouldTriggerWindowDragClick(
                dragStarted = false,
                releaseX = 12f,
                releaseY = 8f,
                width = 120,
                height = 36,
            ),
        )
        assertTrue(
            shouldTriggerWindowDragClick(
                dragStarted = false,
                releaseX = null,
                releaseY = null,
                width = 120,
                height = 36,
            ),
        )
        assertFalse(
            shouldTriggerWindowDragClick(
                dragStarted = true,
                releaseX = 12f,
                releaseY = 8f,
                width = 120,
                height = 36,
            ),
        )
        assertFalse(
            shouldTriggerWindowDragClick(
                dragStarted = false,
                releaseX = -1f,
                releaseY = 8f,
                width = 120,
                height = 36,
            ),
        )
        assertFalse(
            shouldTriggerWindowDragClick(
                dragStarted = false,
                releaseX = 121f,
                releaseY = 8f,
                width = 120,
                height = 36,
            ),
        )
    }

    @Test
    fun `double click requires short interval and small pointer delta`() {
        assertTrue(
            isWindowTitleBarDoubleClick(
                prevTimeMs = 1_000L,
                nowMs = 1_250L,
                prevX = 300,
                prevY = 20,
                nowX = 306,
                nowY = 24,
            ),
        )
        assertFalse(
            isWindowTitleBarDoubleClick(
                prevTimeMs = 1_000L,
                nowMs = 1_400L,
                prevX = 300,
                prevY = 20,
                nowX = 300,
                nowY = 20,
            ),
        )
        assertFalse(
            isWindowTitleBarDoubleClick(
                prevTimeMs = 1_000L,
                nowMs = 1_200L,
                prevX = 300,
                prevY = 20,
                nowX = 312,
                nowY = 20,
            ),
        )
    }

    @Test
    fun `native windows drag is enabled only for non-touch pointers on windows`() {
        assertTrue(shouldUseNativeWindowsDrag(isWindowsOs = true, isTouch = false))
        assertFalse(shouldUseNativeWindowsDrag(isWindowsOs = true, isTouch = true))
        assertFalse(shouldUseNativeWindowsDrag(isWindowsOs = false, isTouch = false))
        assertFalse(shouldUseNativeWindowsDrag(isWindowsOs = false, isTouch = true))
    }
}
