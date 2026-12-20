// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class RightSidePanelActionsTest {
    @Test
    fun `group room keeps only management announcements and files always visible`() {
        val partitioned = buildRightPanelActions(
            isGroup = true,
            isPinned = true,
            notifyLabel = "正常提醒",
        )

        assertEquals(
            listOf("群管理", "群公告", "群文件"),
            partitioned.primary.map { it.label },
        )
        assertEquals(
            listOf(
                "群精华",
                "群相册",
                "群荣誉",
                "活跃数据",
                "群打卡",
                "群作业",
                "幸运字符",
                "图片墙",
                "拉取历史",
                "取消置顶",
                "正常提醒",
            ),
            partitioned.secondary.map { it.label },
        )
    }

    @Test
    fun `private room keeps only session actions without duplicating profile entries`() {
        val partitioned = buildRightPanelActions(
            isGroup = false,
            isPinned = false,
            notifyLabel = "优先级 3",
        )

        assertEquals(
            listOf("图片墙", "拉取历史", "置顶", "优先级 3"),
            partitioned.primary.map { it.label },
        )
        assertEquals(emptyList<String>(), partitioned.secondary.map { it.label })
    }

    @Test
    fun `promotes leading folded items only while they fit on the primary row`() {
        val primary = listOf(50, 50, 50)
        val secondary = listOf(50, 50, 64, 50)
        val spacing = 6

        // 3 primary fit (162 <= 210), 4th needs 218 > 210
        assertEquals(0, computePromotedPrimaryCount(primary, secondary, maxWidthPx = 210, spacingPx = spacing))

        // 4th fits (218 <= 220), 5th needs 274 > 220
        assertEquals(1, computePromotedPrimaryCount(primary, secondary, maxWidthPx = 220, spacingPx = spacing))

        // 4th & 5th fit (274 <= 280), 6th needs 344 > 280
        assertEquals(2, computePromotedPrimaryCount(primary, secondary, maxWidthPx = 280, spacingPx = spacing))

        // Should stop at the first non-fitting folded item instead of skipping ahead
        val stopBeforeWide = listOf(90, 40)
        assertEquals(0, computePromotedPrimaryCount(primary, stopBeforeWide, maxWidthPx = 220, spacingPx = spacing))
    }

    @Test
    fun `stretched action rows fill full row width without rounding drift`() {
        val rows = layoutStretchedActionRows(
            naturalWidths = listOf(50, 50, 50, 65, 50, 50, 70),
            maxWidthPx = 200,
            spacingPx = 6,
        )

        // Row 0: [50, 50, 50] -> sum 150 + 12 = 162 <= 200; adding 65 would be 233 > 200
        // Row 1: [65, 50, 50] -> sum 165 + 12 = 177 <= 200; adding 70 would be 253 > 200
        // Row 2: [70] -> single chip stretches to full 200
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4, 5), listOf(6)), rows.map { r -> r.map { it.index } })

        rows.forEach { row ->
            val totalWidth = row.sumOf { it.widthPx } + 6 * (row.size - 1)
            assertEquals(200, totalWidth)
        }
        assertEquals(listOf(63, 63, 62), rows[0].map { it.widthPx })
        assertEquals(listOf(73, 58, 57), rows[1].map { it.widthPx })
        assertEquals(listOf(200), rows[2].map { it.widthPx })
    }

    @Test
    fun `handles narrow bounds without exceeding available width`() {
        assertEquals(0, computePromotedPrimaryCount(listOf(80, 80, 80), listOf(50), maxWidthPx = 180, spacingPx = 6))

        val rows = layoutStretchedActionRows(
            naturalWidths = listOf(240),
            maxWidthPx = 180,
            spacingPx = 6,
        )
        assertEquals(listOf(listOf(StretchedActionItem(index = 0, widthPx = 180))), rows)
    }

    @Test
    fun `cloud history action switches to cancel and stopping states while fetching`() {
        var fetchCalls = 0
        var stopCalls = 0

        val fetching = buildRightPanelActions(
            isGroup = false,
            isPinned = false,
            notifyLabel = "正常提醒",
            isFetchingCloudHistory = true,
            isStoppingCloudHistory = false,
            onFetchCloudHistory = { fetchCalls += 1 },
            onStopCloudHistory = { stopCalls += 1 },
        )
        val cancelAction = fetching.primary.first { it.label == "取消拉取" }
        cancelAction.onClick()
        assertEquals(0, fetchCalls)
        assertEquals(1, stopCalls)

        val stopping = buildRightPanelActions(
            isGroup = true,
            isPinned = false,
            notifyLabel = "正常提醒",
            isFetchingCloudHistory = true,
            isStoppingCloudHistory = true,
            onFetchCloudHistory = { fetchCalls += 1 },
            onStopCloudHistory = { stopCalls += 1 },
        )
        val stoppingAction = stopping.secondary.first { it.label == "停止中…" }
        stoppingAction.onClick()
        assertEquals(0, fetchCalls)
        assertEquals(1, stopCalls)
    }
}
