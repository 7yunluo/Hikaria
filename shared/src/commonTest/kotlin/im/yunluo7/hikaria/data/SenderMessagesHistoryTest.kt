// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SenderMessagesHistoryTest {
    private fun msg(id: String, time: Long, senderId: Long = 10001L): Message = Message(
        id = id,
        roomId = -123456L,
        senderId = senderId,
        username = "Tester",
        content = "msg-$id",
        timestamp = "12:00",
        time = time,
    )

    @Test
    fun mergePage_sortsOnlineAndOfflinePagesChronologically() {
        // Page 0 returned newest-first (offline SQLite style): times 300, 200
        val page0 = SenderMessagesHistory.mergePage(
            current = SenderMessagesPageState(),
            fetched = listOf(msg("m3", 300L), msg("m2", 200L)),
            reset = true,
            pageSize = 2,
        )
        assertEquals(listOf("m2", "m3"), page0.messages.map { it.id })
        assertEquals(2, page0.fetchedOffset)
        assertTrue(page0.hasMore)

        // Page 1 returned oldest-first within page (Bridge style): times 50, 100
        val page1 = SenderMessagesHistory.mergePage(
            current = page0,
            fetched = listOf(msg("m0", 50L), msg("m1", 100L)),
            reset = false,
            pageSize = 2,
        )
        assertEquals(listOf("m0", "m1", "m2", "m3"), page1.messages.map { it.id })
        assertEquals(4, page1.fetchedOffset)
        assertTrue(page1.hasMore)

        // Page 2 is shorter than pageSize -> no more older messages
        val page2 = SenderMessagesHistory.mergePage(
            current = page1,
            fetched = listOf(msg("m_old", 10L)),
            reset = false,
            pageSize = 2,
        )
        assertEquals(listOf("m_old", "m0", "m1", "m2", "m3"), page2.messages.map { it.id })
        assertEquals(5, page2.fetchedOffset)
        assertFalse(page2.hasMore)
    }

    @Test
    fun mergePage_deduplicatesAndStopsWhenDuplicateOnlyPageReturned() {
        val page0 = SenderMessagesHistory.mergePage(
            current = SenderMessagesPageState(),
            fetched = listOf(msg("m1", 100L), msg("m2", 200L)),
            reset = true,
            pageSize = 2,
        )
        val duplicatePage = SenderMessagesHistory.mergePage(
            current = page0,
            fetched = listOf(msg("m1", 100L), msg("m2", 200L)),
            reset = false,
            pageSize = 2,
        )
        assertEquals(listOf("m1", "m2"), duplicatePage.messages.map { it.id })
        assertFalse(duplicatePage.hasMore)
    }

    @Test
    fun resolveDisplayName_prefersGroupMemberCardThenFallback() {
        val member = GroupMember(
            userId = 10001L,
            nickname = "OriginalNick",
            card = "GroupCard",
        )
        assertEquals(
            "GroupCard",
            SenderMessagesHistory.resolveDisplayName(10001L, "OldName", member, selfUin = 999L, selfNick = "Me"),
        )
        assertEquals(
            "OldName",
            SenderMessagesHistory.resolveDisplayName(10001L, "OldName", null, selfUin = 999L, selfNick = "Me"),
        )
        assertEquals(
            "Me",
            SenderMessagesHistory.resolveDisplayName(999L, "", null, selfUin = 999L, selfNick = "Me"),
        )
        assertEquals(
            "10001",
            SenderMessagesHistory.resolveDisplayName(10001L, "", null, selfUin = 999L, selfNick = "Me"),
        )
    }
}
