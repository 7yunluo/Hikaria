// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.ui.screens.AndroidAvatarMenuAction
import im.yunluo7.hikaria.ui.screens.canShowAndroidMessageReactions
import im.yunluo7.hikaria.ui.screens.resolveAndroidAvatarMenuActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAvatarMenuTest {

    @Test
    fun avatarMenuActionsForRegularMemberExcludeManagementItems() {
        val actions = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.MEMBER,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = false,
        )

        assertEquals(
            listOf(
                AndroidAvatarMenuAction.MENTION,
                AndroidAvatarMenuAction.VIEW_PROFILE,
                AndroidAvatarMenuAction.PRIVATE_CHAT,
                AndroidAvatarMenuAction.POKE,
                AndroidAvatarMenuAction.FILTER_BY_SENDER,
                AndroidAvatarMenuAction.COPY_UIN,
            ),
            actions,
        )
    }

    @Test
    fun avatarMenuActionsRespectAdminHierarchyAndMuteState() {
        val unmutedMemberActions = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = false,
        )
        assertEquals(
            listOf(
                AndroidAvatarMenuAction.MENTION,
                AndroidAvatarMenuAction.VIEW_PROFILE,
                AndroidAvatarMenuAction.PRIVATE_CHAT,
                AndroidAvatarMenuAction.POKE,
                AndroidAvatarMenuAction.FILTER_BY_SENDER,
                AndroidAvatarMenuAction.COPY_UIN,
                AndroidAvatarMenuAction.MANAGE_MEMBER,
                AndroidAvatarMenuAction.MUTE_SUBMENU,
                AndroidAvatarMenuAction.KICK,
            ),
            unmutedMemberActions,
        )

        val mutedMemberActions = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = true,
        )
        assertTrue(AndroidAvatarMenuAction.MUTE_SUBMENU in mutedMemberActions)
        assertTrue(AndroidAvatarMenuAction.UNMUTE in mutedMemberActions)
        assertTrue(AndroidAvatarMenuAction.MANAGE_MEMBER in mutedMemberActions)
        assertTrue(AndroidAvatarMenuAction.KICK in mutedMemberActions)

        val adminOnAdminActions = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 30003L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.ADMIN,
            isTargetMuted = false,
        )
        assertFalse(AndroidAvatarMenuAction.MANAGE_MEMBER in adminOnAdminActions)
        assertFalse(AndroidAvatarMenuAction.MUTE_SUBMENU in adminOnAdminActions)
        assertFalse(AndroidAvatarMenuAction.KICK in adminOnAdminActions)

        val adminOnOwnerActions = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 40004L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.ADMIN,
            targetRole = GroupRoleRank.OWNER,
            isTargetMuted = false,
        )
        assertFalse(AndroidAvatarMenuAction.MANAGE_MEMBER in adminOnOwnerActions)
    }

    @Test
    fun avatarMenuActionsSupportOwnerTargetAndSelfAvatarInGroup() {
        val ownerOnAdmin = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.OWNER,
            targetRole = GroupRoleRank.ADMIN,
            isTargetMuted = false,
        )
        assertTrue(AndroidAvatarMenuAction.MANAGE_MEMBER in ownerOnAdmin)
        assertTrue(AndroidAvatarMenuAction.MUTE_SUBMENU in ownerOnAdmin)
        assertTrue(AndroidAvatarMenuAction.KICK in ownerOnAdmin)

        val ownerOnSelf = resolveAndroidAvatarMenuActions(
            isGroup = true,
            isSelf = true,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 10001L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.OWNER,
            targetRole = GroupRoleRank.OWNER,
            isTargetMuted = false,
        )
        assertEquals(
            listOf(
                AndroidAvatarMenuAction.VIEW_PROFILE,
                AndroidAvatarMenuAction.POKE,
                AndroidAvatarMenuAction.FILTER_BY_SENDER,
                AndroidAvatarMenuAction.COPY_UIN,
                AndroidAvatarMenuAction.MANAGE_MEMBER,
            ),
            ownerOnSelf,
        )
    }

    @Test
    fun avatarMenuActionsForPrivateChatAndBlockedStates() {
        val privateActions = resolveAndroidAvatarMenuActions(
            isGroup = false,
            isSelf = false,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = 20002L,
            selfUin = 10001L,
            selfRole = GroupRoleRank.MEMBER,
            targetRole = GroupRoleRank.MEMBER,
            isTargetMuted = false,
        )
        assertEquals(
            listOf(
                AndroidAvatarMenuAction.VIEW_PROFILE,
                AndroidAvatarMenuAction.POKE,
                AndroidAvatarMenuAction.COPY_UIN,
            ),
            privateActions,
        )

        assertTrue(
            resolveAndroidAvatarMenuActions(
                isGroup = true,
                isSelf = false,
                isAnonymous = true,
                multiSelectMode = false,
                avatarId = 20002L,
                selfUin = 10001L,
                selfRole = GroupRoleRank.OWNER,
                targetRole = GroupRoleRank.MEMBER,
                isTargetMuted = false,
            ).isEmpty(),
        )
        assertTrue(
            resolveAndroidAvatarMenuActions(
                isGroup = true,
                isSelf = false,
                isAnonymous = false,
                multiSelectMode = true,
                avatarId = 20002L,
                selfUin = 10001L,
                selfRole = GroupRoleRank.OWNER,
                targetRole = GroupRoleRank.MEMBER,
                isTargetMuted = false,
            ).isEmpty(),
        )
    }

    @Test
    fun canShowAndroidMessageReactionsRequiresGroupSupportedAndSentNormalMessage() {
        val baseMsg = Message(
            id = "m-react",
            roomId = -1101652058L,
            senderId = 10001L,
            username = "Alice",
            content = "hi",
            timestamp = "15:40",
            time = 1000L,
            sendStatus = SendStatus.SENT,
        )

        assertTrue(canShowAndroidMessageReactions(isGroup = true, message = baseMsg, canSetMessageReaction = true))
        assertFalse(canShowAndroidMessageReactions(isGroup = false, message = baseMsg, canSetMessageReaction = true))
        assertFalse(canShowAndroidMessageReactions(isGroup = true, message = baseMsg, canSetMessageReaction = false))
        assertFalse(canShowAndroidMessageReactions(isGroup = true, message = baseMsg.copy(deleted = true), canSetMessageReaction = true))
        assertFalse(canShowAndroidMessageReactions(isGroup = true, message = baseMsg.copy(system = true), canSetMessageReaction = true))
        assertFalse(canShowAndroidMessageReactions(isGroup = true, message = baseMsg.copy(sendStatus = SendStatus.SENDING), canSetMessageReaction = true))
        assertFalse(canShowAndroidMessageReactions(isGroup = true, message = baseMsg.copy(sendStatus = SendStatus.FAILED), canSetMessageReaction = true))
    }
}
