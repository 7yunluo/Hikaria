// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.MultiSelectRangePolicy
import im.yunluo7.hikaria.data.VisibleMessageMetric
import im.yunluo7.hikaria.model.Message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiSelectRangePolicyTest {

    private fun fakeMessages(count: Int): List<Message> =
        (0 until count).map { idx ->
            Message(
                id = "m$idx",
                roomId = -1001L,
                senderId = 1000L + idx,
                username = "用户$idx",
                content = "内容 $idx",
                timestamp = "12:00",
                time = 1_700_000_000_000L + idx * 1000L,
            )
        }

    @Test
    fun formatLabel_matchesExpectedChineseCopy() {
        assertEquals("选到这里（12 条）", MultiSelectRangePolicy.formatSelectToHereLabel(12))
        assertEquals("选到这里（2 条）", MultiSelectRangePolicy.formatSelectToHereLabel(2))
    }

    @Test
    fun resolvePlan_singleCheckedAnchorDownToBottom() {
        val messages = fakeMessages(10)
        val selected = setOf("m3")

        val plan = MultiSelectRangePolicy.resolvePlan(
            messages = messages,
            cutoffIndex = 9,
            selectedIds = selected,
        )

        assertNotNull(plan)
        assertEquals(3, plan!!.anchorIndex)
        assertEquals(9, plan.cutoffIndex)
        assertEquals(6, plan.newlyAddedCount)
        assertEquals(7, plan.totalSelectedCountAfterApply)

        val toAdd = MultiSelectRangePolicy.collectRangeIdsToSelect(
            messages = messages,
            anchorIndex = plan.anchorIndex,
            cutoffIndex = plan.cutoffIndex,
            selectedIds = selected,
        )
        assertEquals(listOf("m4", "m5", "m6", "m7", "m8", "m9"), toAdd)

        val afterSelected = selected + toAdd
        assertEquals(plan.totalSelectedCountAfterApply, afterSelected.size)
        assertNull(
            MultiSelectRangePolicy.resolvePlan(
                messages = messages,
                cutoffIndex = 9,
                selectedIds = afterSelected,
            ),
        )
    }

    @Test
    fun resolvePlan_usesNearestCheckedMessageAboveCutoff() {
        val messages = fakeMessages(15)
        // User checked m1, skipped m2..m6, checked m7, and scrolled down to m11.
        val selected = setOf("m1", "m7")

        val plan = MultiSelectRangePolicy.resolvePlan(
            messages = messages,
            cutoffIndex = 11,
            selectedIds = selected,
        )

        assertNotNull(plan)
        assertEquals(7, plan!!.anchorIndex)
        assertEquals(11, plan.cutoffIndex)
        assertEquals(4, plan.newlyAddedCount)
        assertEquals(6, plan.totalSelectedCountAfterApply)

        val toAdd = MultiSelectRangePolicy.collectRangeIdsToSelect(
            messages = messages,
            anchorIndex = plan.anchorIndex,
            cutoffIndex = plan.cutoffIndex,
            selectedIds = selected,
        )
        assertEquals(listOf("m8", "m9", "m10", "m11"), toAdd)
    }

    @Test
    fun resolvePlan_extendingContiguousBlockAddsOnlyNewTail() {
        val messages = fakeMessages(12)
        // User already selected m2..m6 (5 messages), then scrolled down to m9.
        val selected = (2..6).map { "m$it" }.toSet()

        val plan = MultiSelectRangePolicy.resolvePlan(
            messages = messages,
            cutoffIndex = 9,
            selectedIds = selected,
        )

        assertNotNull(plan)
        assertEquals(6, plan!!.anchorIndex)
        assertEquals(9, plan.cutoffIndex)
        assertEquals(3, plan.newlyAddedCount)
        assertEquals(8, plan.totalSelectedCountAfterApply)
    }

    @Test
    fun resolvePlan_hiddenWhenCutoffItselfIsSelectedOrNoAnchorAbove() {
        val messages = fakeMessages(10)

        // Cutoff message itself is already selected
        assertNull(
            MultiSelectRangePolicy.resolvePlan(
                messages = messages,
                cutoffIndex = 5,
                selectedIds = setOf("m2", "m5"),
            ),
        )

        // Checked message is below the cutoff line
        assertNull(
            MultiSelectRangePolicy.resolvePlan(
                messages = messages,
                cutoffIndex = 4,
                selectedIds = setOf("m7"),
            ),
        )

        // No messages selected
        assertNull(
            MultiSelectRangePolicy.resolvePlan(
                messages = messages,
                cutoffIndex = 9,
                selectedIds = emptySet(),
            ),
        )

        // Anchor above exists while another checked message is below cutoff -> still selects downward from upper anchor
        val plan = MultiSelectRangePolicy.resolvePlan(
            messages = messages,
            cutoffIndex = 5,
            selectedIds = setOf("m2", "m8"),
        )
        assertNotNull(plan)
        assertEquals(2, plan!!.anchorIndex)
        assertEquals(5, plan.cutoffIndex)
        assertEquals(3, plan.newlyAddedCount)
        assertEquals(5, plan.totalSelectedCountAfterApply)
    }

    @Test
    fun resolvePlan_ignoresBlankAndDeduplicatesDuplicateIds() {
        val messages = listOf(
            Message(id = "m0", roomId = 1L, senderId = 1L, username = "u", content = "0", timestamp = "12:00", time = 1L),
            Message(id = "", roomId = 1L, senderId = 1L, username = "u", content = "blank", timestamp = "12:00", time = 2L),
            Message(id = "m1", roomId = 1L, senderId = 1L, username = "u", content = "1", timestamp = "12:00", time = 3L),
            Message(id = "m1", roomId = 1L, senderId = 1L, username = "u", content = "dup", timestamp = "12:00", time = 4L),
            Message(id = "m2", roomId = 1L, senderId = 1L, username = "u", content = "2", timestamp = "12:00", time = 5L),
        )

        val plan = MultiSelectRangePolicy.resolvePlan(
            messages = messages,
            cutoffIndex = 4,
            selectedIds = setOf("m0"),
        )

        assertNotNull(plan)
        assertEquals(2, plan!!.newlyAddedCount)
        assertEquals(3, plan.totalSelectedCountAfterApply)
        assertEquals(
            listOf("m1", "m2"),
            MultiSelectRangePolicy.collectRangeIdsToSelect(messages, plan.anchorIndex, plan.cutoffIndex, setOf("m0")),
        )
    }

    @Test
    fun resolveCutoffReversed_handlesAtBottomAndMidScrollBoundaries() {
        // Container height = 800px, bottom contentPadding = 120px, indicator line = 90px from bottom.
        // lineThresholdOffset = 90 - 120 = -30px.
        // 10 messages (chrono 0..9), bottomOffset = 1 (lazyIndex 0 is bottom_anchor, lazyIndex 1 is chrono 9).
        val atBottomItems = listOf(
            VisibleMessageMetric(lazyIndex = 0, offset = 0, size = 0), // bottom_anchor
            VisibleMessageMetric(lazyIndex = 1, offset = 0, size = 80), // chrono 9 (completely above line)
            VisibleMessageMetric(lazyIndex = 2, offset = 84, size = 80), // chrono 8
        )
        assertEquals(
            9,
            MultiSelectRangePolicy.resolveCutoffIndexReversed(
                visibleItems = atBottomItems,
                messageCount = 10,
                bottomOffset = 1,
                beforeContentPadding = 120,
                viewportHeightPx = 800,
                lineFromContainerBottomPx = 90,
            ),
        )

        // Scrolled up:
        // lazyIndex 3 (chrono 7): offset = -100, size = 80 -> topEdge = -20 -> 10px above -30 (< 40px half) -> NOT framed
        // lazyIndex 4 (chrono 6): offset = -16, size = 80 -> offset >= -30 -> framed!
        val midScrollItems = listOf(
            VisibleMessageMetric(lazyIndex = 2, offset = -184, size = 80), // chrono 8 (entirely below line)
            VisibleMessageMetric(lazyIndex = 3, offset = -100, size = 80), // chrono 7 (only 10px above line)
            VisibleMessageMetric(lazyIndex = 4, offset = -16, size = 80), // chrono 6 (completely above line)
            VisibleMessageMetric(lazyIndex = 5, offset = 68, size = 80), // chrono 5
        )
        assertEquals(
            6,
            MultiSelectRangePolicy.resolveCutoffIndexReversed(
                visibleItems = midScrollItems,
                messageCount = 10,
                bottomOffset = 1,
                beforeContentPadding = 120,
                viewportHeightPx = 800,
                lineFromContainerBottomPx = 90,
            ),
        )

        // Exact 50% straddling: offset = -70, size = 80 -> topEdge = 10 -> 40px above -30 (>= 40px half) -> framed!
        val halfStraddleItems = listOf(
            VisibleMessageMetric(lazyIndex = 3, offset = -70, size = 80), // chrono 7 (exactly 50% above line)
            VisibleMessageMetric(lazyIndex = 4, offset = 14, size = 80), // chrono 6
        )
        assertEquals(
            7,
            MultiSelectRangePolicy.resolveCutoffIndexReversed(
                visibleItems = halfStraddleItems,
                messageCount = 10,
                bottomOffset = 1,
                beforeContentPadding = 120,
                viewportHeightPx = 800,
                lineFromContainerBottomPx = 90,
            ),
        )
    }

    @Test
    fun resolveCutoffReversed_skipsLoadNewerAndHandlesOversizedMessage() {
        // bottomOffset = 2 (bottom_anchor + load_newer), 5 messages (lazyIndex 2..6 -> chrono 4..0)
        // viewportHeight = 600, lineFromBottom = 100 -> viewportAboveLine = 500, required cap = 250
        // beforeContentPadding = 120 -> lineThresholdOffset = -20
        val items = listOf(
            VisibleMessageMetric(lazyIndex = 0, offset = -10, size = 0), // bottom_anchor
            VisibleMessageMetric(lazyIndex = 1, offset = 0, size = 40), // load_newer
            // Monster message (height 900px) with 280px visible above line (-20): topEdge = 260, offset = -640
            VisibleMessageMetric(lazyIndex = 2, offset = -640, size = 900), // chrono 4
        )
        assertEquals(
            4,
            MultiSelectRangePolicy.resolveCutoffIndexReversed(
                visibleItems = items,
                messageCount = 5,
                bottomOffset = 2,
                beforeContentPadding = 120,
                viewportHeightPx = 600,
                lineFromContainerBottomPx = 100,
            ),
        )

        // Same monster message with only 200px above line (< 250px cap): not framed yet
        assertFalse(
            MultiSelectRangePolicy.isItemAboveCutoffReversed(
                offset = -720,
                size = 900,
                lineThresholdOffset = -20,
                viewportAboveLinePx = 500,
            ),
        )
        assertTrue(
            MultiSelectRangePolicy.isItemAboveCutoffReversed(
                offset = -670,
                size = 900,
                lineThresholdOffset = -20,
                viewportAboveLinePx = 500,
            ),
        )
    }

    @Test
    fun resolveCutoffNormal_handlesSearchListLayout() {
        // reverseLayout = false, viewportHeight = 800, topPadding = 80 -> viewportEndOffset = 720
        // lineFromBottom = 100 -> lineThresholdOffset = 620
        val items = listOf(
            VisibleMessageMetric(lazyIndex = 0, offset = 400, size = 100), // 400..500 (above)
            VisibleMessageMetric(lazyIndex = 1, offset = 510, size = 100), // 510..610 (above)
            VisibleMessageMetric(lazyIndex = 2, offset = 600, size = 100), // 600..700 (only 20px above -> NOT framed)
            VisibleMessageMetric(lazyIndex = 3, offset = 710, size = 100), // 710..810 (below)
        )
        assertEquals(
            1,
            MultiSelectRangePolicy.resolveCutoffIndexNormal(
                visibleItems = items,
                messageCount = 10,
                viewportEndOffset = 720,
                viewportHeightPx = 800,
                lineFromContainerBottomPx = 100,
            ),
        )

        // When item 2 moves up so 50px is above lineThresholdOffset (620): offset = 570..670 -> framed!
        val shifted = listOf(
            VisibleMessageMetric(lazyIndex = 1, offset = 460, size = 100),
            VisibleMessageMetric(lazyIndex = 2, offset = 570, size = 100),
            VisibleMessageMetric(lazyIndex = 3, offset = 680, size = 100),
        )
        assertEquals(
            2,
            MultiSelectRangePolicy.resolveCutoffIndexNormal(
                visibleItems = shifted,
                messageCount = 10,
                viewportEndOffset = 720,
                viewportHeightPx = 800,
                lineFromContainerBottomPx = 100,
            ),
        )
    }
}
