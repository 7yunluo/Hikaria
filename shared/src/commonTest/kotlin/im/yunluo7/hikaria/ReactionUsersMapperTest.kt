// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.MessageReactionUser
import im.yunluo7.hikaria.model.MessageReactionUsersResult
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReactionUsersMapperTest {

    @Test
    fun parseReactionsReadsOptionalUserIdsAndDeduplicates() {
        val arr = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("id", "76")
                    put("type", 1)
                    put("count", 3)
                    put("is_clicked", true)
                    put("user_ids", JSONArray(listOf(2001, "2002", 2001, 0, -3, "bad")))
                },
            )
            put(
                JSONObject().apply {
                    put("id", "128514")
                    put("type", 2)
                    put("count", 1)
                    put("is_clicked", false)
                },
            )
        }
        val parsed = BridgeJsonMapper.parseReactions(arr)
        assertEquals(2, parsed.size)
        assertEquals(listOf(2001L, 2002L), parsed[0].userIds)
        assertTrue(parsed[1].userIds.isEmpty())
    }

    @Test
    fun parseMessageReactionUsersResponseSupportsCamelAndSnakeKeys() {
        val json = JSONObject().apply {
            put(
                "users",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("user_id", 2001)
                            put("nick", "Alice")
                            put("card", "CardAlice")
                            put("role", "admin")
                            put("title", "大佬")
                            put("is_self", false)
                        },
                    )
                    put(
                        JSONObject().apply {
                            put("userId", 1000)
                            put("nickname", "Me")
                            put("isSelf", true)
                        },
                    )
                    put(
                        JSONObject().apply {
                            put("userId", 2001)
                            put("nickname", "Duplicate")
                        },
                    )
                },
            )
            put("total_count", 4)
            put("is_complete", false)
            put("source", "partial")
        }
        val result = BridgeJsonMapper.parseMessageReactionUsersResponse(json)
        assertEquals(2, result.users.size)
        assertEquals(2001L, result.users[0].userId)
        assertEquals("CardAlice", result.users[0].displayName)
        assertEquals("admin", result.users[0].role)
        assertEquals("大佬", result.users[0].title)
        assertEquals(1000L, result.users[1].userId)
        assertTrue(result.users[1].isSelf)
        assertEquals(4, result.totalCount)
        assertFalse(result.isComplete)
        assertEquals("partial", result.source)
    }

    @Test
    fun resolveReactionUsersDisplayMergesEnrichesAndOrdersSelfFirst() {
        val reaction = MessageReaction(
            id = "76",
            type = 1,
            emoji = "[赞]",
            count = 4,
            isClicked = true,
            userIds = listOf(2002L, 2003L),
        )
        val remote = MessageReactionUsersResult(
            users = listOf(
                MessageReactionUser(userId = 2001L, nickname = "RemoteAlice"),
                MessageReactionUser(userId = 2002L, nickname = "RemoteBob"),
            ),
            totalCount = 4,
            isComplete = false,
            source = "partial",
        )
        val members = mapOf(
            2001L to GroupMember(userId = 2001L, nickname = "Alice", card = "AliceCard", role = "owner"),
            2003L to GroupMember(userId = 2003L, nickname = "Carol", card = "", role = "member"),
        )
        val display = BridgeJsonMapper.resolveReactionUsersDisplay(
            reaction = reaction,
            remoteResult = remote,
            groupMembersById = members,
            selfUin = 1000L,
            selfNick = "MyNick",
        )
        assertEquals(4, display.totalCount)
        assertEquals(0, display.missingCount)
        assertEquals(listOf(1000L, 2001L, 2002L, 2003L), display.users.map { it.userId })
        assertTrue(display.users[0].isSelf)
        assertEquals("MyNick", display.users[0].displayName)
        assertEquals("AliceCard", display.users[1].displayName)
        assertEquals("owner", display.users[1].role)
        assertEquals("RemoteBob", display.users[2].displayName)
        assertEquals("Carol", display.users[3].displayName)
    }

    @Test
    fun resolveReactionUsersDisplayReportsMissingCountAndUnsupportedFlag() {
        val reaction = MessageReaction(
            id = "128514",
            type = 2,
            emoji = "😂",
            count = 3,
            isClicked = true,
            userIds = emptyList(),
        )
        val display = BridgeJsonMapper.resolveReactionUsersDisplay(
            reaction = reaction,
            remoteResult = MessageReactionUsersResult(unsupportedByServer = true, source = "unsupported"),
            groupMembersById = emptyMap(),
            selfUin = 1000L,
            selfNick = "Me",
        )
        assertEquals(1, display.users.size)
        assertEquals(3, display.totalCount)
        assertEquals(2, display.missingCount)
        assertTrue(display.unsupportedByServer)
    }

    @Test
    fun formatReactionMenuTitleUsesFaceNameWhenAvailable() {
        val qqFace = MessageReaction(id = "76", type = 1, emoji = "[赞]", count = 3, isClicked = false)
        val title = BridgeJsonMapper.formatReactionMenuTitle(qqFace, 3)
        assertTrue(title.endsWith("3 人回应"))
        val unicode = MessageReaction(id = "128514", type = 2, emoji = "😂", count = 5, isClicked = false)
        assertEquals("5 人回应", BridgeJsonMapper.formatReactionMenuTitle(unicode, 5))
    }
}
