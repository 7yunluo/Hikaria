// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupManagementPolicyTest {

    private val selfUin = 10000L
    private val otherMemberUin = 20000L

    private fun msg(
        id: String = "msg-1",
        isSelf: Boolean = false,
        role: String? = "member",
        deleted: Boolean = false,
        system: Boolean = false,
    ) = Message(
        id = id,
        roomId = -999L,
        senderId = if (isSelf) selfUin else otherMemberUin,
        username = "User",
        content = "hello",
        timestamp = "12:00",
        time = 1_700_000_000_000L,
        isSelf = isSelf,
        role = role,
        deleted = deleted,
        system = system,
    )

    @Test
    fun ownerCanManageEveryoneAndSettings() {
        assertTrue(GroupManagementPolicy.canManageGroupSettings(GroupRoleRank.OWNER))
        assertTrue(GroupManagementPolicy.canEditMemberCard(GroupRoleRank.OWNER, selfUin, selfUin, GroupRoleRank.OWNER))
        assertTrue(GroupManagementPolicy.canEditMemberCard(GroupRoleRank.OWNER, selfUin, otherMemberUin, GroupRoleRank.ADMIN))
        assertTrue(GroupManagementPolicy.canMuteMember(GroupRoleRank.OWNER, selfUin, otherMemberUin, GroupRoleRank.ADMIN))
        assertTrue(GroupManagementPolicy.canKickMember(GroupRoleRank.OWNER, selfUin, otherMemberUin, GroupRoleRank.MEMBER))
        assertTrue(GroupManagementPolicy.canSetAdmin(GroupRoleRank.OWNER, selfUin, otherMemberUin, GroupRoleRank.MEMBER))
        assertTrue(GroupManagementPolicy.canSetAdmin(GroupRoleRank.OWNER, selfUin, otherMemberUin, GroupRoleRank.ADMIN))
        assertFalse(GroupManagementPolicy.canSetAdmin(GroupRoleRank.OWNER, selfUin, selfUin, GroupRoleRank.OWNER))
        assertTrue(GroupManagementPolicy.canSetSpecialTitle(GroupRoleRank.OWNER, selfUin))
        assertTrue(GroupManagementPolicy.canSetSpecialTitle(GroupRoleRank.OWNER, otherMemberUin))
    }

    @Test
    fun adminCanOnlyModerateOrdinaryMembersAndEditOwnCard() {
        assertTrue(GroupManagementPolicy.canManageGroupSettings(GroupRoleRank.ADMIN))
        assertTrue(GroupManagementPolicy.canEditMemberCard(GroupRoleRank.ADMIN, selfUin, selfUin, GroupRoleRank.ADMIN))
        assertTrue(GroupManagementPolicy.canEditMemberCard(GroupRoleRank.ADMIN, selfUin, otherMemberUin, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canEditMemberCard(GroupRoleRank.ADMIN, selfUin, otherMemberUin, GroupRoleRank.ADMIN))
        assertFalse(GroupManagementPolicy.canEditMemberCard(GroupRoleRank.ADMIN, selfUin, otherMemberUin, GroupRoleRank.OWNER))

        assertTrue(GroupManagementPolicy.canMuteMember(GroupRoleRank.ADMIN, selfUin, otherMemberUin, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canMuteMember(GroupRoleRank.ADMIN, selfUin, otherMemberUin, GroupRoleRank.ADMIN))
        assertFalse(GroupManagementPolicy.canMuteMember(GroupRoleRank.ADMIN, selfUin, otherMemberUin, GroupRoleRank.OWNER))
        assertFalse(GroupManagementPolicy.canMuteMember(GroupRoleRank.ADMIN, selfUin, selfUin, GroupRoleRank.ADMIN))

        assertFalse(GroupManagementPolicy.canSetAdmin(GroupRoleRank.ADMIN, selfUin, otherMemberUin, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canSetSpecialTitle(GroupRoleRank.ADMIN, otherMemberUin))
    }

    @Test
    fun ordinaryMemberCanOnlyEditSelfCard() {
        assertFalse(GroupManagementPolicy.canManageGroupSettings(GroupRoleRank.MEMBER))
        assertTrue(GroupManagementPolicy.canEditMemberCard(GroupRoleRank.MEMBER, selfUin, selfUin, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canEditMemberCard(GroupRoleRank.MEMBER, selfUin, otherMemberUin, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canMuteMember(GroupRoleRank.MEMBER, selfUin, otherMemberUin, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canKickMember(GroupRoleRank.MEMBER, selfUin, otherMemberUin, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canManageAnyMemberAction(GroupRoleRank.MEMBER, selfUin, otherMemberUin, GroupRoleRank.MEMBER))
    }

    @Test
    fun canRecallMessageRespectsRoleHierarchyAndState() {
        assertTrue(GroupManagementPolicy.canRecallMessage(isGroup = true, msg(isSelf = true), GroupRoleRank.MEMBER, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canRecallMessage(isGroup = true, msg(isSelf = false), GroupRoleRank.MEMBER, GroupRoleRank.MEMBER))

        assertTrue(GroupManagementPolicy.canRecallMessage(isGroup = true, msg(isSelf = false), GroupRoleRank.ADMIN, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canRecallMessage(isGroup = true, msg(isSelf = false), GroupRoleRank.ADMIN, GroupRoleRank.ADMIN))
        assertFalse(GroupManagementPolicy.canRecallMessage(isGroup = true, msg(isSelf = false), GroupRoleRank.ADMIN, GroupRoleRank.OWNER))

        assertTrue(GroupManagementPolicy.canRecallMessage(isGroup = true, msg(isSelf = false), GroupRoleRank.OWNER, GroupRoleRank.ADMIN))
        assertFalse(GroupManagementPolicy.canRecallMessage(isGroup = false, msg(isSelf = false), GroupRoleRank.OWNER, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canRecallMessage(isGroup = true, msg(isSelf = true, deleted = true), GroupRoleRank.OWNER, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canRecallMessage(isGroup = true, msg(id = "pending-1", isSelf = true), GroupRoleRank.OWNER, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canRecallMessage(isGroup = true, msg(isSelf = false, system = true), GroupRoleRank.OWNER, GroupRoleRank.MEMBER))
    }

    @Test
    fun muteDurationComputationAndFormattingAndIsMuted() {
        assertEquals(600, GroupManagementPolicy.computeMuteDurationSeconds(0, 0, 10))
        assertEquals(90060, GroupManagementPolicy.computeMuteDurationSeconds(1, 1, 1))
        assertEquals(0, GroupManagementPolicy.computeMuteDurationSeconds(-3, -1, 0))
        assertEquals(GroupManagementPolicy.MAX_MUTE_DURATION_SEC, GroupManagementPolicy.computeMuteDurationSeconds(99, 0, 0))

        assertEquals("解除禁言", GroupManagementPolicy.formatMuteDuration(0))
        assertEquals("10 分钟", GroupManagementPolicy.formatMuteDuration(600))
        assertEquals("1 小时 30 分钟", GroupManagementPolicy.formatMuteDuration(5400))
        assertEquals("3 天", GroupManagementPolicy.formatMuteDuration(3 * 86400))

        val now = 1_700_000_000_000L
        assertTrue(GroupMember(userId = 1L, nickname = "A", shutupTime = now + 60_000L).isMuted(now))
        assertFalse(GroupMember(userId = 1L, nickname = "A", shutupTime = now - 1L).isMuted(now))
        assertFalse(GroupMember(userId = 1L, nickname = "A", shutupTime = 0L).isMuted(now))
    }
}
