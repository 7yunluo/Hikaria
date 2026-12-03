// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.Room
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UserSearchMatcherTest {

    @Test
    fun buildsRemarkAndContactLookupsIgnoringGroupsAndBlankRemarks() {
        val contacts = listOf(
            ContactItem(id = 1001L, name = "备注甲", remark = " 备注甲 ", signature = "昵称: 原名甲"),
            ContactItem(id = 1002L, name = "无备注好友", remark = "   "),
            ContactItem(id = -2001L, name = "工作群", remark = "常用工作群", isGroup = true),
        )

        val remarks = UserSearchMatcher.buildRemarkByUserId(contacts)
        assertEquals(mapOf(1001L to "备注甲"), remarks)

        val byId = UserSearchMatcher.buildContactById(contacts)
        assertEquals(3, byId.size)
        assertEquals("常用工作群", byId[-2001L]?.remark)
    }

    @Test
    fun matchesGroupMemberByRemarkCardNicknameIdAndPinyin() {
        val member = GroupMember(
            userId = 104857601L,
            nickname = "真实昵称",
            card = "群名片小星",
        )
        assertTrue(UserSearchMatcher.matchesGroupMember(member, "老林", remark = "老林"))
        assertTrue(UserSearchMatcher.matchesGroupMember(member, "laolin", remark = "老林"))
        assertTrue(UserSearchMatcher.matchesGroupMember(member, "ll", remark = "老林"))
        assertTrue(UserSearchMatcher.matchesGroupMember(member, "小星", remark = "老林"))
        assertTrue(UserSearchMatcher.matchesGroupMember(member, "真实", remark = "老林"))
        assertTrue(UserSearchMatcher.matchesGroupMember(member, "10485", remark = "老林"))
        assertFalse(UserSearchMatcher.matchesGroupMember(member, "不存在", remark = "老林"))
    }

    @Test
    fun matchesRoomByNameContactRemarkOriginalNicknameSenderRemarkIdAndPinyin() {
        val friendContact = ContactItem(
            id = 10001L,
            name = "老王",
            remark = "老王",
            signature = "昵称: 真实小王",
        )
        val dmRoom = Room(
            roomId = 10001L,
            roomName = "真实小王",
            lastMessage = LastMessage(content = "早安", username = "真实小王", userId = 10001L),
        )
        assertTrue(UserSearchMatcher.matchesRoom(dmRoom, "老王", contact = friendContact))
        assertTrue(UserSearchMatcher.matchesRoom(dmRoom, "laowang", contact = friendContact))
        assertTrue(UserSearchMatcher.matchesRoom(dmRoom, "lw", contact = friendContact))
        assertTrue(UserSearchMatcher.matchesRoom(dmRoom, "10001", contact = friendContact))
        assertTrue(UserSearchMatcher.matchesRoom(dmRoom, "真实小王", contact = friendContact))

        val groupContact = ContactItem(
            id = -98241L,
            name = "常用群",
            remark = "常用群",
            isGroup = true,
        )
        val groupRoom = Room(
            roomId = -98241L,
            roomName = "原群名称",
            lastMessage = LastMessage(content = "开会", username = "张三", userId = 20002L),
        )
        val remarkMap = mapOf(20002L to "开发老张")
        assertTrue(UserSearchMatcher.matchesRoom(groupRoom, "常用群", contact = groupContact, remarkByUserId = remarkMap))
        assertTrue(UserSearchMatcher.matchesRoom(groupRoom, "98241", contact = groupContact, remarkByUserId = remarkMap))
        assertTrue(UserSearchMatcher.matchesRoom(groupRoom, "开发老张", contact = groupContact, remarkByUserId = remarkMap))
        assertFalse(UserSearchMatcher.matchesRoom(groupRoom, "不匹配", contact = groupContact, remarkByUserId = remarkMap))
    }

    @Test
    fun matchesTargetAndSenderQueryRespectRemarkAndPinyinSettings() {
        val contact = ContactItem(id = 30003L, name = "产品老李", remark = "产品老李", signature = "昵称: 李四")
        assertTrue(UserSearchMatcher.matchesTarget(30003L, "李四", "产品老李", contact))
        assertTrue(UserSearchMatcher.matchesTarget(30003L, "李四", "cpll", contact))
        assertTrue(UserSearchMatcher.matchesTarget(30003L, "李四", "30003", contact))

        val remarks = mapOf(30003L to "产品老李")
        assertTrue(UserSearchMatcher.matchesSenderQuery(30003L, "李四", "产品老李", remarkByUserId = remarks, allowPinyin = false))
        assertTrue(UserSearchMatcher.matchesSenderQuery(30003L, "李四", "30003", remarkByUserId = remarks, allowPinyin = false))
        assertFalse(UserSearchMatcher.matchesSenderQuery(30003L, "李四", "cpll", remarkByUserId = remarks, allowPinyin = false))
    }

    @Test
    fun searchUserCandidatesDeduplicatesMergesAndFormatsSubtitle() {
        val contacts = listOf(
            ContactItem(id = 1001L, name = "老张", remark = "老张", signature = "昵称: 张三"),
            ContactItem(id = 1002L, name = "李四", remark = "", signature = ""),
            ContactItem(id = -888L, name = "某群", remark = "群备注", isGroup = true),
        )
        val rooms = listOf(
            Room(roomId = 1001L, roomName = "张三"),
            Room(roomId = 1003L, roomName = "临时对话"),
        )
        val members = listOf(
            GroupMember(userId = 1001L, nickname = "张三", card = "开发张"),
            GroupMember(userId = 1004L, nickname = "王五", card = "群名片五"),
        )

        val byRemark = UserSearchMatcher.searchUserCandidates("老张", contacts, rooms, members)
        assertEquals(1, byRemark.size)
        assertEquals(1001L, byRemark[0].userId)
        assertEquals("老张", byRemark[0].displayName)
        assertEquals("群名片: 开发张 · 张三 · 1001", byRemark[0].subtitle)

        val byCard = UserSearchMatcher.searchUserCandidates("开发张", contacts, rooms, members)
        assertEquals(listOf(1001L), byCard.map { it.userId })

        val byMemberCard = UserSearchMatcher.searchUserCandidates("群名片五", contacts, rooms, members)
        assertEquals(listOf(1004L), byMemberCard.map { it.userId })
        assertEquals("王五 · 1004", byMemberCard[0].subtitle)

        val byRoomTemp = UserSearchMatcher.searchUserCandidates("临时对话", contacts, rooms, members)
        assertEquals(listOf(1003L), byRoomTemp.map { it.userId })
    }

    @Test
    fun resolveExactOrSingleUserIdHandlesNumericUniqueAndAmbiguousInputs() {
        val contacts = listOf(
            ContactItem(id = 1001L, name = "老林", remark = "老林", signature = "昵称: 林一"),
            ContactItem(id = 1002L, name = "老林哥哥", remark = "老林哥哥", signature = "昵称: 林二"),
            ContactItem(id = 1003L, name = "陈陈", remark = "小陈", signature = "昵称: 陈三"),
        )

        assertEquals(998877L, UserSearchMatcher.resolveExactOrSingleUserId("998877", contacts))
        assertEquals(1003L, UserSearchMatcher.resolveExactOrSingleUserId("小陈", contacts))
        // Exact match "老林" breaks the tie over substring match "老林哥哥"
        assertEquals(1001L, UserSearchMatcher.resolveExactOrSingleUserId("老林", contacts))
        // Ambiguous substring with no exact match returns null
        assertNull(UserSearchMatcher.resolveExactOrSingleUserId("老", contacts))
        assertNull(UserSearchMatcher.resolveExactOrSingleUserId("   ", contacts))
    }
}
