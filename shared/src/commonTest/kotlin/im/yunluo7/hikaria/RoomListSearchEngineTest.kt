// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.RoomListSearchEngine
import im.yunluo7.hikaria.data.RoomListSearchResults
import im.yunluo7.hikaria.data.RoomMessageCountSummary
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoomListSearchEngineTest {

    @Test
    fun blankQueryReturnsEmptyResults() {
        val rooms = listOf(Room(roomId = 1001L, roomName = "Alice"))
        val contacts = listOf(ContactItem(id = 1001L, name = "Alice"))
        assertEquals(RoomListSearchResults.EMPTY, RoomListSearchEngine.search("   ", rooms, contacts))
    }

    @Test
    fun searchesContactsAndGroupsAcrossBothRoomsAndContactDirectoryWithDeduplication() {
        val rooms = listOf(
            Room(
                roomId = 10001L,
                roomName = "真实小王",
                utime = 500L,
                unreadCount = 3,
                lastMessage = LastMessage(content = "今晚吃火锅", username = "真实小王", userId = 10001L),
            ),
            Room(
                roomId = 10003L,
                roomName = "临时咨询客户",
                utime = 200L,
                lastMessage = LastMessage(content = "你好", username = "临时咨询客户", userId = 10003L),
            ),
            Room(
                roomId = -98241L,
                roomName = "Hikaria 研发交流群",
                utime = 400L,
                memberCount = 128,
            ),
        )
        val contacts = listOf(
            ContactItem(
                id = 10001L,
                name = "老王",
                remark = "老王",
                signature = "昵称: 真实小王",
                online = true,
            ),
            // Contact with NO existing Room in chat list
            ContactItem(
                id = 104857601L,
                name = "产品老林",
                remark = "产品老林",
                signature = "昵称: 林澈",
                online = false,
            ),
            // Group with NO existing Room in chat list
            BridgeJsonMapper.parseGroup(
                JSONObject(
                    """{"group_id": 667788, "group_name": "周末徒步俱乐部", "group_remark": "徒步群", "member_count": 56}""",
                ),
            ),
            ContactItem(
                id = -98241L,
                name = "研发群",
                remark = "研发群",
                isGroup = true,
                memberCount = 128,
                signature = "群名: Hikaria 研发交流群",
            ),
        )

        // Match contact with NO room by remark, nickname, QQ, full pinyin, initials
        val byRemark = RoomListSearchEngine.search("老林", rooms, contacts)
        assertEquals(listOf(104857601L), byRemark.contacts.map { it.id })
        assertTrue(byRemark.groups.isEmpty())
        assertEquals("产品老林", byRemark.contacts[0].displayName)
        assertEquals("昵称: 林澈 · QQ 104857601", byRemark.contacts[0].subtitle)

        val byNickname = RoomListSearchEngine.search("林澈", rooms, contacts)
        assertEquals(listOf(104857601L), byNickname.contacts.map { it.id })
        assertTrue(byNickname.groups.isEmpty())

        val byQqPartial = RoomListSearchEngine.search("48576", rooms, contacts)
        assertEquals(listOf(104857601L), byQqPartial.contacts.map { it.id })

        val byPinyin = RoomListSearchEngine.search("linche", rooms, contacts)
        assertEquals(listOf(104857601L), byPinyin.contacts.map { it.id })

        val byInitials = RoomListSearchEngine.search("cpll", rooms, contacts)
        assertEquals(listOf(104857601L), byInitials.contacts.map { it.id })

        // Deduplicated contact present in BOTH rooms and contacts retains room metadata + remark display
        val deduped = RoomListSearchEngine.search("老王", rooms, contacts)
        assertEquals(1, deduped.contacts.size)
        assertEquals(10001L, deduped.contacts[0].id)
        assertEquals("老王", deduped.contacts[0].displayName)
        assertEquals(3, deduped.contacts[0].unreadCount)
        assertEquals(true, deduped.contacts[0].online)
        assertTrue(deduped.contacts[0].room != null)
        assertTrue(deduped.contacts[0].contact != null)

        // Room-only temporary private chat is also searchable
        val tempRoom = RoomListSearchEngine.search("临时咨询", rooms, contacts)
        assertEquals(listOf(10003L), tempRoom.contacts.map { it.id })
        assertTrue(tempRoom.groups.isEmpty())

        // Group with NO room matched by original group name, group remark, group ID, and pinyin
        val groupByOrigName = RoomListSearchEngine.search("徒步俱乐部", rooms, contacts)
        assertTrue(groupByOrigName.contacts.isEmpty())
        assertEquals(listOf(-667788L), groupByOrigName.groups.map { it.id })
        assertEquals("徒步群", groupByOrigName.groups[0].displayName)
        assertEquals("群名: 周末徒步俱乐部 · 群 667788 · 56 人", groupByOrigName.groups[0].subtitle)

        val groupById = RoomListSearchEngine.search("6677", rooms, contacts)
        assertEquals(listOf(-667788L), groupById.groups.map { it.id })

        val groupByPinyin = RoomListSearchEngine.search("zmtb", rooms, contacts)
        assertEquals(listOf(-667788L), groupByPinyin.groups.map { it.id })

        // Deduplicated group present in BOTH rooms and contacts
        val dedupedGroup = RoomListSearchEngine.search("hikaria", rooms, contacts)
        assertTrue(dedupedGroup.contacts.isEmpty())
        assertEquals(listOf(-98241L), dedupedGroup.groups.map { it.id })
        assertEquals("研发群", dedupedGroup.groups[0].displayName)
    }

    @Test
    fun doesNotMatchUnrelatedLastMessageOrSyntheticSignaturePrefixes() {
        val rooms = listOf(
            Room(
                roomId = 10001L,
                roomName = "老王",
                lastMessage = LastMessage(content = "明天一起吃火锅", username = "老王", userId = 10001L),
            ),
        )
        val contacts = listOf(
            ContactItem(
                id = 10001L,
                name = "老王",
                remark = "老王",
                signature = "昵称: 真实小王",
            ),
            ContactItem(
                id = -20001L,
                name = "常用群",
                remark = "常用群",
                isGroup = true,
                signature = "群名: 内部讨论",
            ),
        )

        // Message body should NOT cause the contact to appear under Contacts
        val byMessageBody = RoomListSearchEngine.search("火锅", rooms, contacts)
        assertTrue(byMessageBody.contacts.isEmpty())
        assertTrue(byMessageBody.groups.isEmpty())

        // Synthetic "昵称: " / "群名: " labels should NOT cause false-positive matches
        val bySyntheticNickPrefix = RoomListSearchEngine.search("昵称", rooms, contacts)
        assertTrue(bySyntheticNickPrefix.contacts.isEmpty())
        val bySyntheticGroupPrefix = RoomListSearchEngine.search("群名", rooms, contacts)
        assertTrue(bySyntheticGroupPrefix.groups.isEmpty())
    }

    @Test
    fun ranksByMatchQualityThenExistingPinnedRecentRoomThenAlphabetical() {
        val rooms = listOf(
            Room(roomId = 102L, roomName = "小明同学", utime = 100L),
            Room(roomId = 103L, roomName = "小明助手", utime = 300L),
            Room(roomId = 104L, roomName = "小明置顶", utime = 50L, index = 1),
        )
        val contacts = listOf(
            ContactItem(id = 101L, name = "小明"), // exact match (no room) -> quality 0
            ContactItem(id = 102L, name = "小明同学"), // prefix + room -> quality 1
            ContactItem(id = 103L, name = "小明助手"), // prefix + newer room -> quality 1
            ContactItem(id = 104L, name = "小明置顶"), // prefix + pinned room -> quality 1
            ContactItem(id = 105L, name = "小明冷联系人"), // prefix + no room -> quality 1
            ContactItem(id = 106L, name = "大号小明"), // substring -> quality 2
            ContactItem(id = -501L, name = "小明粉丝群", isGroup = true), // group
        )

        val result = RoomListSearchEngine.search("小明", rooms, contacts)
        assertEquals(
            listOf(101L, 104L, 103L, 102L, 105L, 106L),
            result.contacts.map { it.id },
        )
        assertEquals(listOf(-501L), result.groups.map { it.id })
    }

    @Test
    fun supportsMultiTokenSpaceSeparatedFuzzyQueries() {
        val contacts = listOf(
            ContactItem(
                id = 104857601L,
                name = "老林",
                remark = "老林",
                signature = "昵称: 林澈",
            ),
            ContactItem(
                id = 104857602L,
                name = "老林",
                remark = "老林",
                signature = "昵称: 林浩",
            ),
        )

        val narrowed = RoomListSearchEngine.search("老林 601", emptyList(), contacts)
        assertEquals(listOf(104857601L), narrowed.contacts.map { it.id })

        val narrowedByNick = RoomListSearchEngine.search("老林 澈", emptyList(), contacts)
        assertEquals(listOf(104857601L), narrowedByNick.contacts.map { it.id })
    }

    @Test
    fun groupsSearchMessagesByRoomOrderedByLatestMatchAndResolvesRoomNames() {
        val rooms = listOf(
            Room(roomId = -1001L, roomName = "原A群名"),
            Room(roomId = -1002L, roomName = "B 群聊"),
        )
        val contacts = listOf(
            ContactItem(id = -1001L, name = "A 群备注", remark = "A 群备注", isGroup = true),
            ContactItem(id = 2001L, name = "小明", remark = "老明", isGroup = false),
        )
        val messages = listOf(
            Message(id = "m1", senderId = 10L, username = "甲", content = "小猫很可爱", timestamp = "", time = 1000L, roomId = -1001L),
            Message(id = "m2", senderId = 11L, username = "乙", content = "小猫睡觉了", timestamp = "", time = 3000L, roomId = -1002L),
            Message(id = "m3", senderId = 12L, username = "丙", content = "又看到一只小猫", timestamp = "", time = 5000L, roomId = -1001L),
            // Duplicate message id in same room should be deduplicated
            Message(id = "m3", senderId = 12L, username = "丙", content = "又看到一只小猫", timestamp = "", time = 5000L, roomId = -1001L),
            Message(id = "m4", senderId = 2001L, username = "小明", content = "家里养了小猫", timestamp = "", time = 2000L, roomId = 2001L),
        )

        val grouped = RoomListSearchEngine.groupMessagesByRoom(messages, rooms, contacts)
        assertEquals(listOf(-1001L, -1002L, 2001L), grouped.map { it.roomId })
        assertEquals(listOf("A 群备注", "B 群聊", "老明"), grouped.map { it.roomName })
        assertEquals(listOf(2, 1, 1), grouped.map { it.matchCount })
        assertEquals(listOf("m3", "m1"), grouped[0].messages.map { it.id })
        assertEquals(5000L, grouped[0].latestTime)
        assertTrue(grouped[0].isGroup)
        assertTrue(!grouped[2].isGroup)
    }

    @Test
    fun mergesRoomMessagesDeduplicatingByIdAndSortingNewestFirst() {
        val page0 = listOf(
            Message(id = "m3", senderId = 1L, username = "甲", content = "小猫3", timestamp = "", time = 3000L, roomId = -1001L),
            Message(id = "m2", senderId = 1L, username = "甲", content = "小猫2", timestamp = "", time = 2000L, roomId = -1001L),
        )
        val initial = listOf(
            Message(id = "m2", senderId = 1L, username = "甲", content = "小猫2", timestamp = "", time = 2000L, roomId = -1001L),
            Message(id = "m1", senderId = 1L, username = "甲", content = "小猫1", timestamp = "", time = 1000L, roomId = -1001L),
        )

        val merged = RoomListSearchEngine.mergeRoomMessages(page0, initial)
        assertEquals(listOf("m3", "m2", "m1"), merged.map { it.id })
    }

    @Test
    fun respectsExactRoomCountOverridesAndMarksUnexhaustedPartialCountsNonExact() {
        val rooms = listOf(
            Room(roomId = -1001L, roomName = "A 群聊"),
            Room(roomId = -1002L, roomName = "B 群聊"),
        )
        val partialMessages = listOf(
            Message(id = "m1", senderId = 1L, username = "甲", content = "小猫", timestamp = "", time = 2000L, roomId = -1001L),
            Message(id = "m2", senderId = 2L, username = "乙", content = "小猫", timestamp = "", time = 1000L, roomId = -1002L),
        )
        val overrides = mapOf(
            -1001L to RoomMessageCountSummary(
                roomId = -1001L,
                totalCount = 47,
                latestTime = 2000L,
                isExact = true,
            ),
        )

        val grouped = RoomListSearchEngine.groupMessagesByRoom(
            messages = partialMessages,
            rooms = rooms,
            contacts = emptyList(),
            roomCountOverrides = overrides,
            globalExhausted = false,
        )
        assertEquals(listOf(-1001L, -1002L), grouped.map { it.roomId })
        assertEquals(47, grouped[0].matchCount)
        assertTrue(grouped[0].isCountExact)
        assertEquals("找到 47 条相关聊天记录", grouped[0].formatSummaryText())
        assertEquals("共 47 条相关聊天记录", grouped[0].formatDetailCountText())

        assertEquals(1, grouped[1].matchCount)
        assertTrue(!grouped[1].isCountExact)
        assertEquals("找到 1+ 条相关聊天记录", grouped[1].formatSummaryText())
    }
}
