// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.SearchTimeRange
import im.yunluo7.hikaria.ui.screens.filterLocalSearchMatches
import im.yunluo7.hikaria.ui.screens.formatSearchMatchCounter
import im.yunluo7.hikaria.ui.screens.resolveSearchMatches
import im.yunluo7.hikaria.ui.screens.stepSearchMatchIndex
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatSearchTest {

    private fun msg(
        id: String,
        senderId: Long,
        username: String,
        content: String,
        time: Long,
    ): Message = Message(
        id = id,
        roomId = 100L,
        senderId = senderId,
        username = username,
        content = content,
        timestamp = "12:00",
        time = time,
    )

    @Test
    fun filterLocalSearchMatchesFiltersCaseInsensitivelyAndOrdersNewestFirst() {
        val now = System.currentTimeMillis()
        val oldTime = now - 20L * 86_400_000L
        val m1 = msg("1", 10L, "Alice", "Hello Android", now - 2_000L)
        val m2 = msg("2", 20L, "Bob", "unrelated", now - 1_000L)
        val m3 = msg("3", 10L, "Alice", "hello hikaria", now)
        val mOld = msg("4", 10L, "Alice", "hello old", oldTime)

        val matches = filterLocalSearchMatches(
            messages = listOf(mOld, m1, m2, m3),
            query = "HELLO",
            senderId = 10L,
            timeRange = SearchTimeRange.LAST_7_DAYS,
        )

        assertEquals(listOf("3", "1"), matches.map { it.id })

        val remarkMatches = filterLocalSearchMatches(
            messages = listOf(m1, m2),
            query = "好友备注甲",
            senderId = null,
            timeRange = SearchTimeRange.ALL,
            remarkByUserId = mapOf(20L to "好友备注甲"),
        )
        assertEquals(listOf("2"), remarkMatches.map { it.id })

        val noPinyinFalsePositive = filterLocalSearchMatches(
            messages = listOf(m1, m2),
            query = "hybzj",
            senderId = null,
            timeRange = SearchTimeRange.ALL,
            remarkByUserId = mapOf(20L to "好友备注甲"),
        )
        assertEquals(emptyList<String>(), noPinyinFalsePositive.map { it.id })
    }

    @Test
    fun resolveSearchMatchesPrefersRemoteAndFallsBackToLocal() {
        val localMsg = msg("local", 1L, "U", "match", System.currentTimeMillis())
        val remoteMsg = msg("remote", 1L, "U", "match", System.currentTimeMillis())

        assertEquals(
            emptyList<Message>(),
            resolveSearchMatches(
                showSearch = false,
                allMessages = listOf(localMsg),
                remoteResults = listOf(remoteMsg),
                query = "match",
                senderId = null,
                timeRange = SearchTimeRange.ALL,
            ),
        )

        assertEquals(
            listOf("remote"),
            resolveSearchMatches(
                showSearch = true,
                allMessages = listOf(localMsg),
                remoteResults = listOf(remoteMsg),
                query = "match",
                senderId = null,
                timeRange = SearchTimeRange.ALL,
            ).map { it.id },
        )

        assertEquals(
            listOf("local"),
            resolveSearchMatches(
                showSearch = true,
                allMessages = listOf(localMsg),
                remoteResults = null,
                query = "match",
                senderId = null,
                timeRange = SearchTimeRange.ALL,
            ).map { it.id },
        )
    }

    @Test
    fun formatSearchMatchCounterFormatsExpectedStates() {
        assertEquals("搜索中…", formatSearchMatchCounter(0, 0, hasMore = false, isSearching = true, hasActiveFilter = true))
        assertEquals("", formatSearchMatchCounter(0, 0, hasMore = false, isSearching = false, hasActiveFilter = false))
        assertEquals("无结果", formatSearchMatchCounter(0, 0, hasMore = false, isSearching = false, hasActiveFilter = true))
        assertEquals("1 / 12", formatSearchMatchCounter(0, 12, hasMore = false, isSearching = false, hasActiveFilter = true))
        assertEquals("3 / 20+", formatSearchMatchCounter(2, 20, hasMore = true, isSearching = false, hasActiveFilter = true))
        assertEquals("5 / 5", formatSearchMatchCounter(9, 5, hasMore = false, isSearching = false, hasActiveFilter = true))
    }

    @Test
    fun stepSearchMatchIndexClampsToBounds() {
        assertEquals(0, stepSearchMatchIndex(0, 0, stepOlder = true))
        assertEquals(1, stepSearchMatchIndex(0, 5, stepOlder = true))
        assertEquals(4, stepSearchMatchIndex(4, 5, stepOlder = true))
        assertEquals(3, stepSearchMatchIndex(4, 5, stepOlder = false))
        assertEquals(0, stepSearchMatchIndex(0, 5, stepOlder = false))
    }
}
