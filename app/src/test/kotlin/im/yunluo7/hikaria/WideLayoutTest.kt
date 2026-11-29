// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.DEFAULT_TWO_PANE_LEFT_RATIO
import im.yunluo7.hikaria.data.MAX_TWO_PANE_LEFT_RATIO
import im.yunluo7.hikaria.data.MIN_TWO_PANE_LEFT_RATIO
import im.yunluo7.hikaria.data.sanitizeTwoPaneLeftRatio
import im.yunluo7.hikaria.ui.components.TWO_PANE_MIN_LEFT_WIDTH
import im.yunluo7.hikaria.ui.components.TWO_PANE_MIN_RIGHT_WIDTH
import im.yunluo7.hikaria.ui.components.applyTwoPaneDragDelta
import im.yunluo7.hikaria.ui.components.clampTwoPaneLeftRatio
import im.yunluo7.hikaria.ui.components.computeTwoPaneRatioBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WideLayoutTest {

    private val eps = 0.0001f

    @Test
    fun sanitizeHandlesRangeAndInvalidValues() {
        assertEquals(DEFAULT_TWO_PANE_LEFT_RATIO, sanitizeTwoPaneLeftRatio(DEFAULT_TWO_PANE_LEFT_RATIO), eps)
        assertEquals(0.4f, sanitizeTwoPaneLeftRatio(0.4f), eps)
        assertEquals(MIN_TWO_PANE_LEFT_RATIO, sanitizeTwoPaneLeftRatio(0.01f), eps)
        assertEquals(MAX_TWO_PANE_LEFT_RATIO, sanitizeTwoPaneLeftRatio(0.99f), eps)
        assertEquals(DEFAULT_TWO_PANE_LEFT_RATIO, sanitizeTwoPaneLeftRatio(Float.NaN), eps)
        assertEquals(DEFAULT_TWO_PANE_LEFT_RATIO, sanitizeTwoPaneLeftRatio(Float.POSITIVE_INFINITY), eps)
        assertEquals(DEFAULT_TWO_PANE_LEFT_RATIO, sanitizeTwoPaneLeftRatio(Float.NEGATIVE_INFINITY), eps)
    }

    @Test
    fun boundsRespectMinimumPaneWidthsAndRatioCaps() {
        val at680 = computeTwoPaneRatioBounds(680f)
        assertEquals(TWO_PANE_MIN_LEFT_WIDTH.value / 680f, at680.start, eps)
        assertEquals(1f - TWO_PANE_MIN_RIGHT_WIDTH.value / 680f, at680.endInclusive, eps)

        val at840 = computeTwoPaneRatioBounds(840f)
        assertEquals(TWO_PANE_MIN_LEFT_WIDTH.value / 840f, at840.start, eps)
        assertEquals(MAX_TWO_PANE_LEFT_RATIO, at840.endInclusive, eps)

        val at1200 = computeTwoPaneRatioBounds(1200f)
        assertEquals(MIN_TWO_PANE_LEFT_RATIO, at1200.start, eps)
        assertEquals(MAX_TWO_PANE_LEFT_RATIO, at1200.endInclusive, eps)
    }

    @Test
    fun narrowDegenerateWidthCollapsesToSinglePoint() {
        val bounds = computeTwoPaneRatioBounds(500f)
        assertEquals(bounds.start, bounds.endInclusive, eps)
        assertTrue(bounds.start in MIN_TWO_PANE_LEFT_RATIO..MAX_TWO_PANE_LEFT_RATIO)
        assertEquals(bounds.start, clampTwoPaneLeftRatio(0.5f, 500f), eps)
    }

    @Test
    fun invalidWidthFallsBackToGlobalRange() {
        listOf(0f, -10f, Float.NaN).forEach { w ->
            val bounds = computeTwoPaneRatioBounds(w)
            assertEquals(MIN_TWO_PANE_LEFT_RATIO, bounds.start, eps)
            assertEquals(MAX_TWO_PANE_LEFT_RATIO, bounds.endInclusive, eps)
        }
    }

    @Test
    fun clampStaysWithinBoundsForNarrowAndWideContainers() {
        val narrow = computeTwoPaneRatioBounds(680f)
        assertEquals(narrow.start, clampTwoPaneLeftRatio(0.1f, 680f), eps)
        assertEquals(narrow.endInclusive, clampTwoPaneLeftRatio(0.9f, 680f), eps)
        val wide = computeTwoPaneRatioBounds(1200f)
        assertEquals(wide.start, clampTwoPaneLeftRatio(0.1f, 1200f), eps)
        assertEquals(wide.endInclusive, clampTwoPaneLeftRatio(0.9f, 1200f), eps)
        assertEquals(0.4f, clampTwoPaneLeftRatio(0.4f, 1200f), eps)
    }

    @Test
    fun dragDeltaMovesAndClampsAtLimits() {
        val width = 1200f
        val bounds = computeTwoPaneRatioBounds(width)
        assertEquals(0.4f + 0.05f, applyTwoPaneDragDelta(0.4f, 60f, width, width), eps)
        assertEquals(0.4f - 0.05f, applyTwoPaneDragDelta(0.4f, -60f, width, width), eps)
        assertEquals(bounds.endInclusive, applyTwoPaneDragDelta(0.4f, 5000f, width, width), eps)
        assertEquals(bounds.start, applyTwoPaneDragDelta(0.4f, -5000f, width, width), eps)

        // 贴到上限后立刻反向拖动应当马上回退，而不是被"积累"的越界位移吞掉
        val atMax = applyTwoPaneDragDelta(0.4f, 5000f, width, width)
        val back = applyTwoPaneDragDelta(atMax, -60f, width, width)
        assertEquals(bounds.endInclusive - 0.05f, back, eps)
    }

    @Test
    fun dragDeltaInvertsInRtlAndIgnoresInvalidInput() {
        val width = 1200f
        assertEquals(0.4f - 0.05f, applyTwoPaneDragDelta(0.4f, 60f, width, width, isRtl = true), eps)
        assertEquals(0.4f + 0.05f, applyTwoPaneDragDelta(0.4f, -60f, width, width, isRtl = true), eps)
        assertEquals(0.4f, applyTwoPaneDragDelta(0.4f, 60f, 0f, width), eps)
        assertEquals(0.4f, applyTwoPaneDragDelta(0.4f, Float.NaN, width, width), eps)
    }
}
