// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ChatCalendarDayState
import im.yunluo7.hikaria.protocol.ChatCalendarDaySummary
import im.yunluo7.hikaria.protocol.ChatCalendarPolicy
import im.yunluo7.hikaria.protocol.ChatDateFormatter
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatCalendarPolicyTest {

    private val shanghaiZone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun msAt(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0, zone: ZoneId = shanghaiZone): Long =
        LocalDate.of(year, month, day).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun sampleMessage(
        id: String,
        time: Long,
        deleted: Boolean = false,
        files: List<MessageFile> = emptyList(),
    ): Message = Message(
        id = id,
        roomId = -1001L,
        senderId = 10001L,
        username = "Alice",
        content = "msg-$id",
        timestamp = "12:00",
        date = "",
        time = time,
        deleted = deleted,
        files = files,
    )

    @Test
    fun `chat date formatter formats today yesterday same year and cross year accurately`() {
        val nowMs = msAt(2026, 12, 18, 16, 30)
        assertEquals("今天", ChatDateFormatter.formatChatDayLabel(msAt(2026, 12, 18, 0, 5), nowMs = nowMs, zoneId = shanghaiZone))
        assertEquals("昨天", ChatDateFormatter.formatChatDayLabel(msAt(2026, 12, 17, 23, 55), nowMs = nowMs, zoneId = shanghaiZone))
        assertEquals("12月16日", ChatDateFormatter.formatChatDayLabel(msAt(2026, 12, 16, 10, 0), nowMs = nowMs, zoneId = shanghaiZone))
        assertEquals("1月1日", ChatDateFormatter.formatChatDayLabel(msAt(2026, 1, 1, 0, 1), nowMs = nowMs, zoneId = shanghaiZone))
        assertEquals("2025年12月31日", ChatDateFormatter.formatChatDayLabel(msAt(2025, 12, 31, 23, 59), nowMs = nowMs, zoneId = shanghaiZone))
        assertEquals("自定义日期", ChatDateFormatter.formatChatDayLabel(0L, fallbackDate = " 自定义日期 ", nowMs = nowMs, zoneId = shanghaiZone))
    }

    @Test
    fun `dayBoundsMs spans exact local midnight boundaries`() {
        val epochDay = LocalDate.of(2026, 12, 18).toEpochDay()
        val (startMs, endMs) = ChatDateFormatter.dayBoundsMs(epochDay, shanghaiZone)
        assertEquals(msAt(2026, 12, 18, 0, 0), startMs)
        assertEquals(msAt(2026, 12, 19, 0, 0) - 1L, endMs)
        assertEquals(epochDay, ChatDateFormatter.epochDayOf(startMs, shanghaiZone))
        assertEquals(epochDay, ChatDateFormatter.epochDayOf(endMs, shanghaiZone))
        assertEquals(epochDay + 1L, ChatDateFormatter.epochDayOf(endMs + 1L, shanghaiZone))
    }

    @Test
    fun `summarizeMessages aggregates counts earliest id and prefers non-sticker photos`() {
        val day1Morning = msAt(2026, 12, 17, 8, 0)
        val day1Photo = msAt(2026, 12, 17, 14, 0)
        val day1Sticker = msAt(2026, 12, 17, 18, 0)
        val day2Only = msAt(2026, 12, 18, 9, 0)
        val msgs = listOf(
            sampleMessage("m-photo", day1Photo, files = listOf(MessageFile("image/jpeg", "https://img/photo.jpg", fid = "f1"))),
            sampleMessage("m-first", day1Morning),
            sampleMessage("m-sticker", day1Sticker, files = listOf(MessageFile("image/gif", "https://img/sticker.gif", picSubType = 1))),
            sampleMessage("m-deleted", msAt(2026, 12, 17, 7, 0), deleted = true),
            sampleMessage("pending-1", msAt(2026, 12, 18, 10, 0)),
            sampleMessage("m-day2", day2Only),
        )

        val summaries = ChatCalendarPolicy.summarizeMessages(msgs, shanghaiZone)
        assertEquals(2, summaries.size)
        val d1 = summaries[0]
        assertEquals(LocalDate.of(2026, 12, 17).toEpochDay(), d1.epochDay)
        assertEquals("m-first", d1.firstMessageId)
        assertEquals(day1Morning, d1.firstTime)
        assertEquals(3, d1.count)
        assertEquals("https://img/photo.jpg", d1.previewImageUrl)
        assertEquals("m-photo", d1.previewMessageId)
        assertEquals("f1", d1.previewFileId)

        val d2 = summaries[1]
        assertEquals(LocalDate.of(2026, 12, 18).toEpochDay(), d2.epochDay)
        assertEquals("m-day2", d2.firstMessageId)
        assertEquals(1, d2.count)
        assertNull(d2.previewImageUrl)
    }

    @Test
    fun `buildMonthsDescending aligns weekdays monday to sunday and classifies day states`() {
        val today = LocalDate.of(2026, 12, 18).toEpochDay()
        val mediaDay = LocalDate.of(2026, 12, 10).toEpochDay()
        val textDay = LocalDate.of(2026, 11, 2).toEpochDay()
        val daysMap = mapOf(
            mediaDay to ChatCalendarDaySummary(mediaDay, "m10", msAt(2026, 12, 10), 5, previewImageUrl = "https://img/10.jpg"),
            textDay to ChatCalendarDaySummary(textDay, "m02", msAt(2026, 11, 2), 2),
        )

        val months = ChatCalendarPolicy.buildMonthsDescending(
            daysByEpochDay = daysMap,
            isAuthoritative = true,
            todayEpochDay = today,
            focusedEpochDay = mediaDay,
        )
        assertEquals(2, months.size)
        // Index 0 = newest month (2026-12), Index 1 = older month (2026-11)
        val dec = months[0]
        assertEquals(2026, dec.year)
        assertEquals(12, dec.month)
        assertEquals("2026年12月", dec.headerLabel)
        // 2026-12-01 is Tuesday -> 1 leading empty cell (Monday = 0)
        assertEquals(1, dec.leadingEmptyCells)
        assertEquals(31, dec.days.size)
        assertEquals(ChatCalendarDayState.ACTIVE_WITH_MEDIA, dec.days[9].state)
        assertTrue(dec.days[9].isFocused)
        assertTrue(dec.days[9].isClickable)
        // 2026-12-18 is today (no messages in authoritative map -> disabled)
        assertTrue(dec.days[17].isToday)
        assertEquals(ChatCalendarDayState.DISABLED, dec.days[17].state)
        assertFalse(dec.days[17].isClickable)
        // 2026-12-19 is future
        assertEquals(ChatCalendarDayState.FUTURE, dec.days[18].state)
        assertFalse(dec.days[18].isClickable)

        val nov = months[1]
        assertEquals(2026, nov.year)
        assertEquals(11, nov.month)
        // 2026-11-01 is Sunday -> 6 leading empty cells
        assertEquals(6, nov.leadingEmptyCells)
        assertEquals(ChatCalendarDayState.ACTIVE_TEXT_ONLY, nov.days[1].state)
        assertTrue(nov.days[1].isClickable)
    }

    @Test
    fun `fallback mode keeps uncached past days tappable and spans fallback minimum months`() {
        val today = LocalDate.of(2026, 12, 18).toEpochDay()
        val months = ChatCalendarPolicy.buildMonthsDescending(
            daysByEpochDay = emptyMap(),
            isAuthoritative = false,
            todayEpochDay = today,
            fallbackMinMonths = 6,
        )
        assertEquals(6, months.size)
        assertEquals(2026, months.first().year)
        assertEquals(12, months.first().month)
        assertEquals(2026, months.last().year)
        assertEquals(7, months.last().month)
        // Past day is tappable in fallback mode; future day is never tappable
        assertEquals(ChatCalendarDayState.FALLBACK_TAPPABLE, months.first().days[17].state)
        assertTrue(months.first().days[17].isClickable)
        assertEquals(ChatCalendarDayState.FUTURE, months.first().days[18].state)
        assertFalse(months.first().days[18].isClickable)
    }

    @Test
    fun `mergeDaySummaries preserves primary counts and enriches missing previews`() {
        val day = LocalDate.of(2026, 12, 18).toEpochDay()
        val merged = ChatCalendarPolicy.mergeDaySummaries(
            primary = listOf(ChatCalendarDaySummary(day, "server-first", 1000L, 12)),
            secondary = listOf(
                ChatCalendarDaySummary(
                    epochDay = day,
                    firstMessageId = "local-first",
                    firstTime = 2000L,
                    count = 4,
                    previewImageUrl = "https://img/local.jpg",
                    previewMessageId = "m-img",
                ),
            ),
            preferPrimaryCounts = true,
        )
        assertEquals(1, merged.size)
        assertEquals("server-first", merged[0].firstMessageId)
        assertEquals(12, merged[0].count)
        assertEquals("https://img/local.jpg", merged[0].previewImageUrl)
        assertEquals("m-img", merged[0].previewMessageId)
    }

    @Test
    fun `resolveInMemoryDateJumpMessageId finds earliest message on target day`() {
        val targetDay = LocalDate.of(2026, 12, 17).toEpochDay()
        val msgs = listOf(
            sampleMessage("m0", msAt(2026, 12, 16, 23, 59)),
            sampleMessage("m2", msAt(2026, 12, 17, 15, 0)),
            sampleMessage("m1", msAt(2026, 12, 17, 8, 30)),
            sampleMessage("m3", msAt(2026, 12, 18, 9, 0)),
        )
        assertEquals("m1", ChatCalendarPolicy.resolveInMemoryDateJumpMessageId(msgs, targetDay, shanghaiZone))
        assertNull(
            ChatCalendarPolicy.resolveInMemoryDateJumpMessageId(
                msgs,
                LocalDate.of(2026, 12, 15).toEpochDay(),
                shanghaiZone,
            ),
        )
    }

    @Test
    fun `bridge json mapper parses calendar response and resolves relative preview urls`() {
        val payload = JSONObject().apply {
            put("roomId", -1001L)
            put("tzOffsetMinutes", 480)
            put(
                "days",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("epochDay", 20805L)
                            put("firstMessageId", "msg-1")
                            put("firstTime", 1797552000000L)
                            put("count", 9)
                            put("previewImageUrl", "/records/pic.jpg")
                            put("previewMessageId", "msg-3")
                            put("previewFileId", "fid-9")
                        },
                    )
                },
            )
        }
        val parsed = BridgeJsonMapper.parseMessageCalendarDays(payload, "https://bridge.example.com/")
        assertEquals(1, parsed.size)
        assertEquals(20805L, parsed[0].epochDay)
        assertEquals("msg-1", parsed[0].firstMessageId)
        assertEquals(9, parsed[0].count)
        assertEquals("https://bridge.example.com/records/pic.jpg", parsed[0].previewImageUrl)
        assertEquals("msg-3", parsed[0].previewMessageId)
        assertEquals("fid-9", parsed[0].previewFileId)
    }

    @Test
    fun `availableYears and findMonthIndex helpers locate years and dates cleanly`() {
        val today = LocalDate.of(2026, 2, 10).toEpochDay()
        val oldDay = LocalDate.of(2024, 11, 5).toEpochDay()
        val months = ChatCalendarPolicy.buildMonthsDescending(
            daysByEpochDay = mapOf(oldDay to ChatCalendarDaySummary(oldDay, "old", msAt(2024, 11, 5, zone = ZoneOffset.UTC), 1)),
            isAuthoritative = true,
            todayEpochDay = today,
        )
        assertEquals(listOf(2026, 2025, 2024), ChatCalendarPolicy.availableYears(months))
        val idxOld = ChatCalendarPolicy.findMonthIndexForEpochDay(months, oldDay)
        assertEquals(months.lastIndex, idxOld)
        val idx2025 = ChatCalendarPolicy.findMonthIndexForYear(months, 2025)
        assertNotNull(months.getOrNull(idx2025))
        assertEquals(2025, months[idx2025].year)
        assertEquals(12, months[idx2025].month)
    }
}
