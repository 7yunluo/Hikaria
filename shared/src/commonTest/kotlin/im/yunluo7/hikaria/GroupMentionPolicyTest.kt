// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.protocol.GroupMentionPolicy
import im.yunluo7.hikaria.protocol.MentionQueryToken
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupMentionPolicyTest {

    private fun member(
        userId: Long,
        nickname: String = "Nick$userId",
        card: String = "",
        role: String = "member",
        lastSentTime: Long = 0L,
    ): GroupMember = GroupMember(
        userId = userId,
        nickname = nickname,
        card = card,
        role = role,
        lastSentTime = lastSentTime,
    )

    @Test
    fun extractMentionQueryHandlesTrailingMidCursorWhitespaceLengthAndMultipleAt() {
        assertEquals(
            MentionQueryToken(startIndex = 0, query = ""),
            GroupMentionPolicy.extractMentionQuery("@"),
        )
        assertEquals(
            MentionQueryToken(startIndex = 3, query = "ali"),
            GroupMentionPolicy.extractMentionQuery("hi @ali"),
        )
        assertEquals(
            MentionQueryToken(startIndex = 3, query = "al"),
            GroupMentionPolicy.extractMentionQuery("hi @alice hello", cursorIndex = 6),
        )
        assertEquals(
            MentionQueryToken(startIndex = 7, query = "bob"),
            GroupMentionPolicy.extractMentionQuery("@alice @bob"),
        )
        assertNull(GroupMentionPolicy.extractMentionQuery("hi @alice "))
        assertNull(GroupMentionPolicy.extractMentionQuery("hi @alice\nbob"))
        assertNull(GroupMentionPolicy.extractMentionQuery("hi @alice\tbob"))
        assertNull(GroupMentionPolicy.extractMentionQuery("hello"))

        val longName = "a".repeat(30)
        assertEquals(
            MentionQueryToken(startIndex = 0, query = longName),
            GroupMentionPolicy.extractMentionQuery("@$longName"),
        )
        val overLimit = "a".repeat(65)
        assertNull(GroupMentionPolicy.extractMentionQuery("@$overLimit"))
    }

    @Test
    fun filterAndSortMembersDoesNotCapLargeGroupsAndMatchesCardNicknameAndUserId() {
        val members = (1L..150L).map { idx ->
            member(
                userId = 100_000L + idx,
                nickname = "User_$idx",
                card = if (idx % 2L == 0L) "Card_$idx" else "",
                role = when (idx) {
                    150L -> "owner"
                    149L -> "admin"
                    else -> "member"
                },
                lastSentTime = idx,
            )
        }

        val all = GroupMentionPolicy.filterAndSortMembers(members, "")
        assertEquals(150, all.size)
        assertEquals(100_150L, all[0].userId) // owner first
        assertEquals(100_149L, all[1].userId) // admin second
        assertEquals(100_148L, all[2].userId) // most recent normal member next

        val byCard = GroupMentionPolicy.filterAndSortMembers(members, "card_120")
        assertEquals(listOf(100_120L), byCard.map { it.userId })

        // Even when a group card is set, searching by QQ nickname still matches.
        val byNicknameDespiteCard = GroupMentionPolicy.filterAndSortMembers(members, "user_120")
        assertEquals(listOf(100_120L), byNicknameDespiteCard.map { it.userId })

        val byQq = GroupMentionPolicy.filterAndSortMembers(members, "100137")
        assertEquals(listOf(100_137L), byQq.map { it.userId })

        val broadMatch = GroupMentionPolicy.filterAndSortMembers(members, "user_")
        assertEquals(150, broadMatch.size)
    }

    @Test
    fun filterAndSortMembersDeduplicatesUserIdsAndRanksExactPrefixSubstring() {
        val members = listOf(
            member(userId = 0L, nickname = "Invalid"),
            member(userId = 10L, nickname = "OldName", lastSentTime = 100L),
            member(userId = 10L, nickname = "SuperBob", lastSentTime = 100L),
            member(userId = 20L, nickname = "Bobby", lastSentTime = 200L),
            member(userId = 30L, nickname = "bob", lastSentTime = 50L),
        )

        val result = GroupMentionPolicy.filterAndSortMembers(members, "BOB")
        assertEquals(listOf(30L, 20L, 10L), result.map { it.userId })
        assertEquals("SuperBob", result.last().nickname)
    }

    @Test
    fun matchesAllMentionAndFormatMemberSubtitleWorkAsExpected() {
        assertTrue(GroupMentionPolicy.matchesAllMention(""))
        assertTrue(GroupMentionPolicy.matchesAllMention("ALL"))
        assertTrue(GroupMentionPolicy.matchesAllMention("全体"))
        assertFalse(GroupMentionPolicy.matchesAllMention("alice"))

        assertEquals(
            "RealNick · 12345",
            GroupMentionPolicy.formatMemberSubtitle(member(userId = 12345L, nickname = "RealNick", card = "GroupCard")),
        )
        assertEquals(
            "12345",
            GroupMentionPolicy.formatMemberSubtitle(member(userId = 12345L, nickname = "Same", card = "Same")),
        )
        assertEquals(
            "12345",
            GroupMentionPolicy.formatMemberSubtitle(member(userId = 12345L, nickname = "OnlyNick", card = "")),
        )
    }

    @Test
    fun shouldFetchGroupMembersPreventsSingleMemberCachePoisoningAndRetriesIncomplete() {
        val singleMember = listOf(member(1001L))
        // Poisoned cache written by profile open has lastFullLoadedAtMs = 0L
        assertTrue(
            GroupMentionPolicy.shouldFetchGroupMembers(
                cachedMembers = singleMember,
                lastFullLoadedAtMs = 0L,
                expectedMemberCount = 200,
                nowMs = 100_000L,
                cooldownMs = 120_000L,
                forceIfStale = false,
                force = false,
            ),
        )

        // Fresh complete cache should skip fetch
        val complete = (1L..50L).map { member(it) }
        assertFalse(
            GroupMentionPolicy.shouldFetchGroupMembers(
                cachedMembers = complete,
                lastFullLoadedAtMs = 95_000L,
                expectedMemberCount = 50,
                nowMs = 100_000L,
                cooldownMs = 120_000L,
                forceIfStale = true,
                force = false,
            ),
        )

        // Incomplete cache retries once INCOMPLETE_RETRY_COOLDOWN_MS elapses
        val incomplete = (1L..30L).map { member(it) }
        assertFalse(
            GroupMentionPolicy.shouldFetchGroupMembers(
                cachedMembers = incomplete,
                lastFullLoadedAtMs = 95_000L,
                expectedMemberCount = 50,
                nowMs = 100_000L,
                cooldownMs = 120_000L,
                forceIfStale = false,
                force = false,
            ),
        )
        assertTrue(
            GroupMentionPolicy.shouldFetchGroupMembers(
                cachedMembers = incomplete,
                lastFullLoadedAtMs = 80_000L,
                expectedMemberCount = 50,
                nowMs = 100_000L,
                cooldownMs = 120_000L,
                forceIfStale = false,
                force = false,
            ),
        )

        // Stale refresh when forceIfStale = true
        assertTrue(
            GroupMentionPolicy.shouldFetchGroupMembers(
                cachedMembers = complete,
                lastFullLoadedAtMs = 10_000L,
                expectedMemberCount = 50,
                nowMs = 150_000L,
                cooldownMs = 120_000L,
                forceIfStale = true,
                force = false,
            ),
        )
    }

    @Test
    fun mergeFetchedMembersAvoidsShrinkingCompleteCacheOnTruncatedFetch() {
        val existing = (1L..100L).map { member(it, nickname = "Old$it") }
        val truncated = (1L..10L).map { member(it, nickname = "New$it") }

        val mergedNonForce = GroupMentionPolicy.mergeFetchedMembers(
            existing = existing,
            fetched = truncated,
            expectedMemberCount = 100,
            force = false,
        )
        assertEquals(100, mergedNonForce.size)
        assertEquals("New1", mergedNonForce.first { it.userId == 1L }.nickname)
        assertEquals("Old99", mergedNonForce.first { it.userId == 99L }.nickname)

        val replacedOnForce = GroupMentionPolicy.mergeFetchedMembers(
            existing = existing,
            fetched = truncated,
            expectedMemberCount = 100,
            force = true,
        )
        assertEquals(10, replacedOnForce.size)
    }

    @Test
    fun filterAndSortMembersMatchesFriendRemarkPinyinAndFormatsSubtitle() {
        val members = listOf(
            member(userId = 101L, nickname = "Alice", card = "研发A"),
            member(userId = 102L, nickname = "Bob", card = "设计B"),
            member(userId = 103L, nickname = "Charlie", card = "老李"),
        )
        val remarks = mapOf(
            101L to "老李头",
            102L to "李哥",
            103L to "老李",
        )

        val exactAndPrefix = GroupMentionPolicy.filterAndSortMembers(members, "老李", remarks)
        assertEquals(listOf(103L, 101L), exactAndPrefix.map { it.userId })

        val byPinyin = GroupMentionPolicy.filterAndSortMembers(members, "lgt", mapOf(101L to "李哥头"))
        assertEquals(listOf(101L), byPinyin.map { it.userId })

        assertEquals(
            "备注: 老李头 · Alice · 101",
            GroupMentionPolicy.formatMemberSubtitle(members[0], "老李头"),
        )
        // When remark matches card/displayName, do not repeat it as "备注: ..."
        assertEquals(
            "Charlie · 103",
            GroupMentionPolicy.formatMemberSubtitle(members[2], "老李"),
        )
    }
}
