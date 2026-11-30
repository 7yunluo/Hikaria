// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.components.computeAndroidScrollbarThumbGeometry
import im.yunluo7.hikaria.ui.components.estimateAndroidLazyGridMetrics
import im.yunluo7.hikaria.ui.components.estimateAndroidLazyListMetrics
import im.yunluo7.hikaria.ui.components.shouldWakeAndroidScrollbarOnPositionChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidScrollbarTest {

    @Test
    fun thumbGeometryReturnsNullWhenUnscrollableOrInvalidTrack() {
        assertNull(
            computeAndroidScrollbarThumbGeometry(
                viewportSizePx = 500f,
                contentSizePx = 500f,
                scrollOffsetPx = 0f,
                trackStartPx = 0f,
                trackEndPx = 500f,
                minThumbLengthPx = 36f,
            ),
        )
        assertNull(
            computeAndroidScrollbarThumbGeometry(
                viewportSizePx = 500f,
                contentSizePx = 1200f,
                scrollOffsetPx = 0f,
                trackStartPx = 100f,
                trackEndPx = 100f,
                minThumbLengthPx = 36f,
            ),
        )
    }

    @Test
    fun thumbGeometryClampsMinimumAndPositionsTopToBottom() {
        val atTop = computeAndroidScrollbarThumbGeometry(
            viewportSizePx = 400f,
            contentSizePx = 20_000f,
            scrollOffsetPx = 0f,
            trackStartPx = 20f,
            trackEndPx = 380f,
            minThumbLengthPx = 40f,
        )
        assertNotNull(atTop)
        assertEquals(40f, atTop!!.lengthPx, 0.01f)
        assertEquals(20f, atTop.offsetPx, 0.01f)

        val atBottom = computeAndroidScrollbarThumbGeometry(
            viewportSizePx = 400f,
            contentSizePx = 20_000f,
            scrollOffsetPx = 19_600f,
            trackStartPx = 20f,
            trackEndPx = 380f,
            minThumbLengthPx = 40f,
        )
        assertNotNull(atBottom)
        assertEquals(380f - 40f, atBottom!!.offsetPx, 0.01f)
    }

    @Test
    fun thumbGeometryReversesDirectionForReverseLayout() {
        val newestAtBottom = computeAndroidScrollbarThumbGeometry(
            viewportSizePx = 500f,
            contentSizePx = 2000f,
            scrollOffsetPx = 0f,
            trackStartPx = 10f,
            trackEndPx = 410f,
            minThumbLengthPx = 32f,
            reverseLayout = true,
        )
        assertNotNull(newestAtBottom)
        assertEquals(100f, newestAtBottom!!.lengthPx, 0.01f)
        assertEquals(410f - 100f, newestAtBottom.offsetPx, 0.01f)

        val oldestAtTop = computeAndroidScrollbarThumbGeometry(
            viewportSizePx = 500f,
            contentSizePx = 2000f,
            scrollOffsetPx = 1500f,
            trackStartPx = 10f,
            trackEndPx = 410f,
            minThumbLengthPx = 32f,
            reverseLayout = true,
        )
        assertNotNull(oldestAtTop)
        assertEquals(10f, oldestAtTop!!.offsetPx, 0.01f)
    }

    @Test
    fun lazyListAndGridMetricEstimatorsHandleScrollability() {
        assertNull(
            estimateAndroidLazyListMetrics(
                totalItemsCount = 5,
                visibleItemsCount = 5,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                sumOfVisibleItemSizes = 400,
                mainAxisItemSpacing = 4,
                viewportSize = 600,
                beforeContentPadding = 0,
                afterContentPadding = 0,
                canScrollForward = false,
                canScrollBackward = false,
            ),
        )

        val listMetrics = estimateAndroidLazyListMetrics(
            totalItemsCount = 30,
            visibleItemsCount = 6,
            firstVisibleItemIndex = 5,
            firstVisibleItemScrollOffset = 20,
            sumOfVisibleItemSizes = 600,
            mainAxisItemSpacing = 10,
            viewportSize = 600,
            beforeContentPadding = 24,
            afterContentPadding = 24,
            canScrollForward = true,
            canScrollBackward = true,
        )
        assertNotNull(listMetrics)
        assertTrue(listMetrics!!.contentSizePx > listMetrics.viewportSizePx)
        assertEquals(5 * 110f + 20f, listMetrics.scrollOffsetPx, 0.01f)

        assertNull(
            estimateAndroidLazyGridMetrics(
                totalItemsCount = 4,
                visibleItemsCount = 4,
                distinctLinesCount = 2,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                sumOfLineSizes = 200,
                mainAxisItemSpacing = 8,
                viewportSize = 500,
                beforeContentPadding = 0,
                afterContentPadding = 0,
                canScrollForward = false,
                canScrollBackward = false,
            ),
        )

        val gridMetrics = estimateAndroidLazyGridMetrics(
            totalItemsCount = 24,
            visibleItemsCount = 8,
            distinctLinesCount = 2,
            firstVisibleItemIndex = 8,
            firstVisibleItemScrollOffset = 15,
            sumOfLineSizes = 400,
            mainAxisItemSpacing = 10,
            viewportSize = 420,
            beforeContentPadding = 12,
            afterContentPadding = 12,
            canScrollForward = true,
            canScrollBackward = true,
        )
        assertNotNull(gridMetrics)
        assertTrue(gridMetrics!!.contentSizePx > gridMetrics.viewportSizePx)
        assertEquals(2 * 210f + 15f, gridMetrics.scrollOffsetPx, 0.01f)
    }

    @Test
    fun positionChangeWakePolicyRequiresScrollableAndChangedPosition() {
        assertFalse(shouldWakeAndroidScrollbarOnPositionChange(canScroll = false, previousKey = 1L, currentKey = 2L))
        assertFalse(shouldWakeAndroidScrollbarOnPositionChange(canScroll = true, previousKey = 10L, currentKey = 10L))
        assertTrue(shouldWakeAndroidScrollbarOnPositionChange(canScroll = true, previousKey = 10L, currentKey = 11L))
    }
}
