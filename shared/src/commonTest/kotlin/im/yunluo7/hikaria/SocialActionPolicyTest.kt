// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.AddFriendValidation
import im.yunluo7.hikaria.protocol.GroupInviteBatchResult
import im.yunluo7.hikaria.protocol.SocialActionPolicy
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialActionPolicyTest {

    @Test
    fun parseValidQqNumberHandlesValidAndInvalidInputs() {
        assertEquals(10000L, SocialActionPolicy.parseValidQqNumber("10000"))
        assertEquals(1234567890L, SocialActionPolicy.parseValidQqNumber("  1234567890  "))
        assertNull(SocialActionPolicy.parseValidQqNumber(""))
        assertNull(SocialActionPolicy.parseValidQqNumber("9999"))
        assertNull(SocialActionPolicy.parseValidQqNumber("-123456"))
        assertNull(SocialActionPolicy.parseValidQqNumber("12345abc"))
        assertNull(SocialActionPolicy.parseValidQqNumber("99999999999999"))
    }

    @Test
    fun validateAddFriendRequestChecksSelfExistingAndNormalizesGroupAndComment() {
        val selfUin = 100001L
        val friends = setOf(200002L, 300003L)

        assertTrue(
            SocialActionPolicy.validateAddFriendRequest(
                targetUin = 123L,
                selfUin = selfUin,
                existingFriendIds = friends,
            ) is AddFriendValidation.Invalid,
        )
        val selfCheck = SocialActionPolicy.validateAddFriendRequest(
            targetUin = selfUin,
            selfUin = selfUin,
            existingFriendIds = friends,
        )
        assertTrue(selfCheck is AddFriendValidation.Invalid)
        assertTrue((selfCheck as AddFriendValidation.Invalid).reason.contains("自己"))

        val friendCheck = SocialActionPolicy.validateAddFriendRequest(
            targetUin = 200002L,
            selfUin = selfUin,
            existingFriendIds = friends,
        )
        assertTrue(friendCheck is AddFriendValidation.Invalid)
        assertTrue((friendCheck as AddFriendValidation.Invalid).reason.contains("好友"))

        val longComment = "  " + "a".repeat(150) + "  "
        val valid = SocialActionPolicy.validateAddFriendRequest(
            targetUin = 400004L,
            selfUin = selfUin,
            existingFriendIds = friends,
            groupId = -888888L,
            comment = longComment,
        )
        assertTrue(valid is AddFriendValidation.Valid)
        val ok = valid as AddFriendValidation.Valid
        assertEquals(400004L, ok.userId)
        assertEquals(888888L, ok.groupId)
        assertEquals(SocialActionPolicy.MAX_VERIFY_COMMENT_LENGTH, ok.comment.length)
    }

    @Test
    fun resolveSharedGroupCandidatesFindsCachedSharedGroups() {
        val rooms = listOf(
            Room(roomId = -1001L, roomName = "开发交流群"),
            Room(roomId = -1002L, roomName = "测试群"),
            Room(roomId = 55555L, roomName = "私聊会话"),
        )
        val contacts = listOf(
            ContactItem(id = -1003L, name = "通讯录群", isGroup = true),
        )
        val membersByRoom = mapOf(
            -1001L to listOf(GroupMember(userId = 55555L, nickname = "Alice")),
            -1002L to listOf(GroupMember(userId = 66666L, nickname = "Bob")),
            -1003L to listOf(GroupMember(userId = 55555L, nickname = "Alice")),
            55555L to listOf(GroupMember(userId = 55555L, nickname = "Alice")),
        )

        val shared = SocialActionPolicy.resolveSharedGroupCandidates(
            targetUin = 55555L,
            rooms = rooms,
            contacts = contacts,
            groupMembersByRoom = membersByRoom,
        )
        assertEquals(2, shared.size)
        assertEquals(setOf(1001L, 1003L), shared.map { it.groupId }.toSet())
        assertTrue(shared.any { it.groupName == "开发交流群" })
        assertTrue(shared.any { it.groupName == "通讯录群" })
    }

    @Test
    fun filterInvitableFriendsExcludesGroupsSelfAndExistingMembers() {
        val contacts = listOf(
            ContactItem(id = 100001L, name = "我自己", isGroup = false),
            ContactItem(id = 200002L, name = "张三", remark = "老张", isGroup = false),
            ContactItem(id = 300003L, name = "李四", isGroup = false),
            ContactItem(id = 400004L, name = "王五", isGroup = false),
            ContactItem(id = -900001L, name = "技术群", isGroup = true),
        )
        val invitable = SocialActionPolicy.filterInvitableFriends(
            contacts = contacts,
            existingMemberIds = setOf(300003L),
            selfUin = 100001L,
            query = "",
        )
        assertEquals(setOf(200002L, 400004L), invitable.map { it.id }.toSet())

        val filteredByRemark = SocialActionPolicy.filterInvitableFriends(
            contacts = contacts,
            existingMemberIds = setOf(300003L),
            selfUin = 100001L,
            query = "老张",
        )
        assertEquals(listOf(200002L), filteredByRemark.map { it.id })

        val filteredByQq = SocialActionPolicy.filterInvitableFriends(
            contacts = contacts,
            existingMemberIds = setOf(300003L),
            selfUin = 100001L,
            query = "400004",
        )
        assertEquals(listOf(400004L), filteredByQq.map { it.id })
    }

    @Test
    fun filterInvitableGroupsMergesContactsAndRoomsAndMarksExistingMembership() {
        val contacts = listOf(
            ContactItem(id = -2001L, name = "群B", isGroup = true, memberCount = 30),
        )
        val rooms = listOf(
            Room(roomId = -2001L, roomName = "群B", memberCount = 30),
            Room(roomId = -2002L, roomName = "群A", memberCount = 12),
            Room(roomId = 300003L, roomName = "私聊", memberCount = 0),
        )
        val membersByRoom = mapOf(
            -2001L to listOf(GroupMember(userId = 500005L, nickname = "Target")),
        )

        val result = SocialActionPolicy.filterInvitableGroups(
            contacts = contacts,
            rooms = rooms,
            targetUserId = 500005L,
            groupMembersByRoom = membersByRoom,
            query = "",
        )
        assertEquals(2, result.size)
        // Not-in-group comes first
        assertEquals(-2002L, result[0].first.id)
        assertFalse(result[0].second)
        assertEquals(-2001L, result[1].first.id)
        assertTrue(result[1].second)
    }

    @Test
    fun formatBatchInviteSummaryHandlesAllOutcomeCases() {
        val singleOk = SocialActionPolicy.formatBatchInviteSummary(
            GroupInviteBatchResult(succeededIds = listOf(200002L)),
            nameByUserId = mapOf(200002L to "张三"),
        )
        assertEquals("已发送群聊邀请给「张三」", singleOk)

        val multiOk = SocialActionPolicy.formatBatchInviteSummary(
            GroupInviteBatchResult(succeededIds = listOf(200002L, 300003L)),
        )
        assertEquals("已向 2 位好友发送群聊邀请", multiOk)

        val allSkipped = SocialActionPolicy.formatBatchInviteSummary(
            GroupInviteBatchResult(skippedAlreadyInGroupIds = listOf(200002L)),
        )
        assertEquals("该好友已在群聊中", allSkipped)

        val singleFail = SocialActionPolicy.formatBatchInviteSummary(
            GroupInviteBatchResult(failedByUserId = mapOf(200002L to "群人数已满")),
        )
        assertEquals("群人数已满", singleFail)

        val mixed = SocialActionPolicy.formatBatchInviteSummary(
            GroupInviteBatchResult(
                succeededIds = listOf(200002L),
                failedByUserId = mapOf(300003L to "权限不足"),
                skippedAlreadyInGroupIds = listOf(400004L),
            ),
        )
        assertTrue(mixed.contains("已邀请 1 位"))
        assertTrue(mixed.contains("跳过已在群 1 位"))
        assertTrue(mixed.contains("失败 1 位（权限不足）"))
    }

    @Test
    fun parseBridgeActionAckSupportsBridgeOneBotAndBooleanFormats() {
        assertTrue(SocialActionPolicy.parseBridgeActionAck(JSONObject("""{"ok":true}"""), "失败").isSuccess)
        val bridgeFail = SocialActionPolicy.parseBridgeActionAck(
            JSONObject("""{"ok":false,"error":"对方拒绝添加好友"}"""),
            "失败",
        )
        assertTrue(bridgeFail.isFailure)
        assertEquals("对方拒绝添加好友", bridgeFail.exceptionOrNull()?.message)

        val retcodeFail = SocialActionPolicy.parseBridgeActionAck(
            JSONObject("""{"retcode":100,"wording":"群已禁止成员邀请"}"""),
            "失败",
        )
        assertTrue(retcodeFail.isFailure)
        assertEquals("群已禁止成员邀请", retcodeFail.exceptionOrNull()?.message)

        assertTrue(SocialActionPolicy.parseBridgeActionAck(true, "失败").isSuccess)
        assertTrue(SocialActionPolicy.parseBridgeActionAck(false, "默认错误").isFailure)
        assertEquals("默认错误", SocialActionPolicy.parseBridgeActionAck(false, "默认错误").exceptionOrNull()?.message)

        assertTrue(SocialActionPolicy.parseBridgeActionAck("ok", "失败").isSuccess)
        assertTrue(SocialActionPolicy.parseBridgeActionAck("协议端不支持", "失败").isFailure)
        assertTrue(SocialActionPolicy.parseBridgeActionAck(null, "失败").isSuccess)
    }
}
