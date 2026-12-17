// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.MessageFormatter
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class RoomListTimestampFormatterTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val nowMs = ZonedDateTime.of(2026, 12, 17, 22, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun formatsTodayTimestampsIn24HourAnd12HourModes() {
        val morningMs = ZonedDateTime.of(2026, 12, 17, 3, 12, 0, 0, zone).toInstant().toEpochMilli()
        val midnightMs = ZonedDateTime.of(2026, 12, 17, 0, 5, 0, 0, zone).toInstant().toEpochMilli()
        val noonMs = ZonedDateTime.of(2026, 12, 17, 12, 30, 0, 0, zone).toInstant().toEpochMilli()
        val afternoonMs = ZonedDateTime.of(2026, 12, 17, 15, 12, 0, 0, zone).toInstant().toEpochMilli()
        val eveningMs = ZonedDateTime.of(2026, 12, 17, 21, 39, 0, 0, zone).toInstant().toEpochMilli()

        assertEquals("03:12", MessageFormatter.formatRoomListTimestamp(morningMs, is24Hour = true, nowEpochMs = nowMs, zoneId = zone))
        assertEquals("上午 03:12", MessageFormatter.formatRoomListTimestamp(morningMs, is24Hour = false, nowEpochMs = nowMs, zoneId = zone))

        assertEquals("00:05", MessageFormatter.formatRoomListTimestamp(midnightMs, is24Hour = true, nowEpochMs = nowMs, zoneId = zone))
        assertEquals("上午 12:05", MessageFormatter.formatRoomListTimestamp(midnightMs, is24Hour = false, nowEpochMs = nowMs, zoneId = zone))

        assertEquals("12:30", MessageFormatter.formatRoomListTimestamp(noonMs, is24Hour = true, nowEpochMs = nowMs, zoneId = zone))
        assertEquals("下午 12:30", MessageFormatter.formatRoomListTimestamp(noonMs, is24Hour = false, nowEpochMs = nowMs, zoneId = zone))

        assertEquals("15:12", MessageFormatter.formatRoomListTimestamp(afternoonMs, is24Hour = true, nowEpochMs = nowMs, zoneId = zone))
        assertEquals("下午 03:12", MessageFormatter.formatRoomListTimestamp(afternoonMs, is24Hour = false, nowEpochMs = nowMs, zoneId = zone))

        assertEquals("21:39", MessageFormatter.formatRoomListTimestamp(eveningMs, is24Hour = true, nowEpochMs = nowMs, zoneId = zone))
        assertEquals("下午 09:39", MessageFormatter.formatRoomListTimestamp(eveningMs, is24Hour = false, nowEpochMs = nowMs, zoneId = zone))
    }

    @Test
    fun includesDateForMessagesOutsideToday() {
        val prevDaySameYearMs = ZonedDateTime.of(2026, 12, 10, 13, 54, 0, 0, zone).toInstant().toEpochMilli()
        val prevDaySameYearSec = prevDaySameYearMs / 1000L
        val prevYearMs = ZonedDateTime.of(2025, 12, 10, 13, 54, 0, 0, zone).toInstant().toEpochMilli()

        assertEquals("12-10 13:54", MessageFormatter.formatRoomListTimestamp(prevDaySameYearMs, is24Hour = true, nowEpochMs = nowMs, zoneId = zone))
        assertEquals("12-10 13:54", MessageFormatter.formatRoomListTimestamp(prevDaySameYearSec, is24Hour = true, nowEpochMs = nowMs, zoneId = zone))
        assertEquals("12-10 下午 01:54", MessageFormatter.formatRoomListTimestamp(prevDaySameYearMs, is24Hour = false, nowEpochMs = nowMs, zoneId = zone))

        assertEquals("2025-12-10 13:54", MessageFormatter.formatRoomListTimestamp(prevYearMs, is24Hour = true, nowEpochMs = nowMs, zoneId = zone))
        assertEquals("2025-12-10 下午 01:54", MessageFormatter.formatRoomListTimestamp(prevYearMs, is24Hour = false, nowEpochMs = nowMs, zoneId = zone))
    }

    @Test
    fun handlesRoomOverloadAndMissingUtimeFallback() {
        val roomWithUtime = Room(
            roomId = -100L,
            roomName = "测试群",
            utime = ZonedDateTime.of(2026, 12, 10, 13, 54, 0, 0, zone).toInstant().toEpochMilli(),
            lastMessage = LastMessage(timestamp = "13:54"),
        )
        assertEquals("12-10 13:54", MessageFormatter.formatRoomListTimestamp(roomWithUtime, is24Hour = true, nowEpochMs = nowMs, zoneId = zone))

        val roomWithoutUtime = Room(
            roomId = 100L,
            roomName = "好友",
            utime = 0L,
            lastMessage = LastMessage(timestamp = "15:12"),
        )
        assertEquals("15:12", MessageFormatter.formatRoomListTimestamp(roomWithoutUtime, is24Hour = true, nowEpochMs = nowMs, zoneId = zone))
        assertEquals("下午 03:12", MessageFormatter.formatRoomListTimestamp(roomWithoutUtime, is24Hour = false, nowEpochMs = nowMs, zoneId = zone))

        val emptyRoom = Room(roomId = 101L, roomName = "空", utime = 0L, lastMessage = LastMessage(timestamp = ""))
        assertEquals("", MessageFormatter.formatRoomListTimestamp(emptyRoom, is24Hour = false, nowEpochMs = nowMs, zoneId = zone))
    }
}
