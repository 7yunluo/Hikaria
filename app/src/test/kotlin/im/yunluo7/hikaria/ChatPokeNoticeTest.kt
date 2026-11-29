// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.ui.screens.isPokeNoticeMessage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPokeNoticeTest {

    private fun notice(
        id: String = "sys-1",
        content: String = "系统消息",
        system: Boolean = true,
    ): Message = Message(
        id = id,
        roomId = -1000L,
        senderId = 1001L,
        username = "",
        content = content,
        timestamp = "14:40",
        time = 1_700_000_000_000L,
        system = system,
    )

    @Test
    fun pokeIdAndKeywordsAlwaysMatchForSystemNotices() {
        assertTrue(isPokeNoticeMessage(notice(id = "poke-1700000000000-1-2", content = "custom"), nowMs = 10_000L, lastPokeSentAtMs = 0L))
        assertTrue(isPokeNoticeMessage(notice(content = "你拍了拍自己"), nowMs = 10_000L, lastPokeSentAtMs = 0L))
        assertTrue(isPokeNoticeMessage(notice(content = "张三戳了戳你"), nowMs = 10_000L, lastPokeSentAtMs = 0L))
        assertTrue(isPokeNoticeMessage(notice(content = "李四戳一戳王五"), nowMs = 10_000L, lastPokeSentAtMs = 0L))
    }

    @Test
    fun customActionSystemNoticeMatchesWithinGraceWindowOnly() {
        val msg = notice(id = "1700000001234", content = "你摸了摸自己")
        assertTrue(isPokeNoticeMessage(msg, nowMs = 12_000L, lastPokeSentAtMs = 10_000L))
        assertFalse(isPokeNoticeMessage(msg, nowMs = 16_000L, lastPokeSentAtMs = 10_000L))
        assertFalse(isPokeNoticeMessage(msg, nowMs = 12_000L, lastPokeSentAtMs = 0L))
    }

    @Test
    fun nonSystemMessagesNeverMatchAsPokeNotice() {
        val normal = notice(id = "poke-1", content = "你拍了拍自己", system = false)
        assertFalse(isPokeNoticeMessage(normal, nowMs = 12_000L, lastPokeSentAtMs = 10_000L))
    }
}
