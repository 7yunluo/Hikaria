// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiBriefingEngine
import im.yunluo7.hikaria.ai.AiBriefingLookbackMode
import im.yunluo7.hikaria.ai.AiBriefingSchedulePolicy
import im.yunluo7.hikaria.ai.AiBriefingScopeMode
import im.yunluo7.hikaria.ai.AiBriefingTask
import im.yunluo7.hikaria.ai.AiMessageJumpRef
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiBriefingEngineTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun epochMs(y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun schedulePolicyTriggersOnTimeRespectsCatchUpAndSkipsCompletedSlot() {
        val task = AiBriefingTask(
            id = "morning",
            title = "AI 早报",
            enabled = true,
            hour = 8,
            minute = 30,
            daysOfWeek = emptyList(),
            catchUpHours = 6,
        )
        // Before 08:30 on 2026-12-31, yesterday's 08:30 is > 6h ago -> no due slot
        assertNull(AiBriefingSchedulePolicy.findDueSlot(task, epochMs(2026, 12, 31, 8, 25), zone))

        // At 08:31 -> due for today
        val due = AiBriefingSchedulePolicy.findDueSlot(task, epochMs(2026, 12, 31, 8, 31), zone)
        assertNotNull(due)
        assertEquals("2026-12-31_08:30", due.slotKey)

        // After marking lastRunSlotKey -> no longer due
        val completed = task.copy(lastRunSlotKey = due.slotKey)
        assertNull(AiBriefingSchedulePolicy.findDueSlot(completed, epochMs(2026, 12, 31, 9, 0), zone))

        // Cross-midnight catch-up: 23:30 task opened at 01:30 next day with catchUpHours=4
        val lateTask = AiBriefingTask(
            id = "late",
            title = "深夜晚报",
            enabled = true,
            hour = 23,
            minute = 30,
            catchUpHours = 4,
        )
        val crossMidnightDue = AiBriefingSchedulePolicy.findDueSlot(lateTask, epochMs(2026, 12, 31, 1, 30), zone)
        assertNotNull(crossMidnightDue)
        assertEquals("2026-12-30_23:30", crossMidnightDue.slotKey)
    }

    @Test
    fun schedulePolicyRespectsWeekdaysAndFormatsSummary() {
        val weekdayTask = AiBriefingTask(
            id = "work",
            hour = 9,
            minute = 0,
            daysOfWeek = listOf(1, 2, 3, 4, 5), // Mon..Fri
            catchUpHours = 2,
        )
        assertEquals("工作日", AiBriefingSchedulePolicy.formatDaysSummary(weekdayTask.daysOfWeek))
        assertEquals("每天", AiBriefingSchedulePolicy.formatDaysSummary(emptyList()))
        assertEquals("周末", AiBriefingSchedulePolicy.formatDaysSummary(listOf(6, 7)))
        assertEquals("周一、周三", AiBriefingSchedulePolicy.formatDaysSummary(listOf(3, 1)))

        // 2026-12-26 is Saturday (6) -> should NOT fire
        assertNull(AiBriefingSchedulePolicy.findDueSlot(weekdayTask, epochMs(2026, 12, 26, 9, 10), zone))
        // 2026-12-28 is Monday (1) -> SHOULD fire
        val monDue = AiBriefingSchedulePolicy.findDueSlot(weekdayTask, epochMs(2026, 12, 28, 9, 10), zone)
        assertNotNull(monDue)
        assertEquals("2026-12-28_09:00", monDue.slotKey)
    }

    @Test
    fun resolveTargetRoomsFiltersPrivacyBlacklistAndVirtualAssistant() {
        val rooms = listOf(
            Room(roomId = AiAssistantIds.PRIMARY_ROOM_ID, roomName = "Hikaria 助手", index = 999, utime = 5000L),
            Room(roomId = -1001L, roomName = "核心群", index = 1, utime = 4000L, notifyMode = RoomNotifyMode.NOTIFY),
            Room(roomId = -1002L, roomName = "隐私群", index = 1, utime = 4500L, notifyMode = RoomNotifyMode.NOTIFY),
            Room(roomId = -1003L, roomName = "静音群", index = 0, utime = 3500L, notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY),
        )
        val pinnedTask = AiBriefingTask(
            id = "t1",
            scopeMode = AiBriefingScopeMode.PINNED_ROOMS,
        )
        val selected = AiBriefingSchedulePolicy.resolveTargetRooms(
            task = pinnedTask,
            allRooms = rooms,
            excludedRoomIds = setOf(-1002L),
            lookbackStartMs = 1000L,
        )
        assertEquals(listOf(-1001L), selected.map { it.roomId })

        val sinceLastTask = AiBriefingTask(
            id = "t2",
            lookbackMode = AiBriefingLookbackMode.SINCE_LAST,
            lastCoveredUntilMs = 10_000L,
        )
        assertEquals(10_000L, AiBriefingSchedulePolicy.computeLookbackStartMs(sinceLastTask, nowMs = 20_000L, zoneId = zone))
    }

    @Test
    fun rewriteBriefingCitationsProducesClickableJumpLinks() {
        val ref1 = AiMessageJumpRef(-10086L, "月之嗦面", "m_101", "月之嗦面 · 花月", "手台到了")
        val known = LinkedHashMap<String, AiMessageJumpRef>()
        val md = AiBriefingEngine.rewriteBriefingCitations(
            rawMarkdown = "- 群里讨论了手台到货 [#1]，大家很开心。",
            globalRefIndex = mapOf(1 to ref1),
            knownJumpRefs = known,
        )
        assertTrue(md.contains("hikaria://jump/-10086/m_101"))
        assertTrue(known.containsKey("-10086:m_101"))
    }
}
