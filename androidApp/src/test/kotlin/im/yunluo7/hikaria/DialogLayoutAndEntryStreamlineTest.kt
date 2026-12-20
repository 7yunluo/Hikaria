// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.components.CENTERED_DIALOG_MAX_WIDTH_DP
import im.yunluo7.hikaria.ui.components.CENTERED_DIALOG_MIN_HEIGHT_DP
import im.yunluo7.hikaria.ui.components.CENTERED_DIALOG_MIN_WIDTH_DP
import im.yunluo7.hikaria.ui.components.resolveCenteredDialogMaxHeightDp
import im.yunluo7.hikaria.ui.components.resolveCenteredDialogWidthDp
import im.yunluo7.hikaria.ui.screens.buildGroupProfileTileActions
import im.yunluo7.hikaria.ui.screens.buildRoomInfoGroupTools
import im.yunluo7.hikaria.ui.screens.buildUserProfileTileActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DialogLayoutAndEntryStreamlineTest {
    @Test
    fun `centered dialog bounds clamp cleanly on short phones IME viewports and wide tablets`() {
        // Standard portrait phone (360x640 available inside window insets)
        assertEquals(328f, resolveCenteredDialogWidthDp(360f), 0.01f)
        assertEquals(616f, resolveCenteredDialogMaxHeightDp(640f), 0.01f)

        // Short / IME-open viewport: dialog never exceeds available height
        assertEquals(336f, resolveCenteredDialogMaxHeightDp(360f), 0.01f)
        assertEquals(216f, resolveCenteredDialogMaxHeightDp(240f), 0.01f)
        assertEquals(CENTERED_DIALOG_MIN_HEIGHT_DP, resolveCenteredDialogMaxHeightDp(120f), 0.01f)

        // Narrow split-screen and wide tablet
        assertEquals(CENTERED_DIALOG_MIN_WIDTH_DP, resolveCenteredDialogWidthDp(200f), 0.01f)
        assertEquals(CENTERED_DIALOG_MAX_WIDTH_DP, resolveCenteredDialogWidthDp(900f), 0.01f)
    }

    @Test
    fun `room info group tools keep all 12 group capabilities without profile duplicates`() {
        val tools = buildRoomInfoGroupTools(
            memberCount = 128,
            onOpenMembers = {},
            onOpenAnnouncements = {},
            onOpenFiles = {},
            onOpenManagement = {},
            onOpenEssence = {},
            onOpenAlbum = {},
            onOpenHonor = {},
            onOpenActiveData = {},
            onInviteFriends = {},
            onGroupSign = {},
            onOpenHomework = {},
            onOpenLuckyWord = {},
        )

        assertEquals(
            listOf(
                "群成员",
                "群公告",
                "群文件",
                "群管理",
                "群精华",
                "群相册",
                "群荣誉",
                "活跃数据",
                "邀请好友",
                "群打卡",
                "群作业",
                "幸运字符",
            ),
            tools.map { it.label },
        )
        assertEquals("128", tools.first().badge)

        val zeroMemberTools = buildRoomInfoGroupTools(
            memberCount = 0,
            onOpenMembers = {},
            onOpenAnnouncements = {},
            onOpenFiles = {},
            onOpenManagement = {},
            onOpenEssence = {},
            onOpenAlbum = {},
            onOpenHonor = {},
            onOpenActiveData = {},
            onInviteFriends = {},
            onGroupSign = {},
            onOpenHomework = {},
            onOpenLuckyWord = {},
        )
        assertNull(zeroMemberTools.first().badge)
    }

    @Test
    fun `group profile tile actions stay distinct from room info tools`() {
        val inGroupAdminTiles = buildGroupProfileTileActions(
            isAlreadyInGroupChat = true,
            canEditSelfCard = true,
            canManageGroup = true,
            onOpenGroupChat = {},
            onCopyGroupId = {},
            onEditRemark = {},
            onEditSelfCard = {},
            onEditGroupName = {},
        )
        assertEquals(listOf("复制群号", "群备注", "群名片", "改群名"), inGroupAdminTiles.map { it.label })

        val fromContactsTiles = buildGroupProfileTileActions(
            isAlreadyInGroupChat = false,
            canEditSelfCard = true,
            canManageGroup = false,
            onOpenGroupChat = {},
            onCopyGroupId = {},
            onEditRemark = {},
            onEditSelfCard = {},
            onEditGroupName = {},
        )
        assertEquals(listOf("消息", "复制群号", "群备注", "群名片"), fromContactsTiles.map { it.label })

        val infoLabels = buildRoomInfoGroupTools(
            memberCount = 10,
            onOpenMembers = {},
            onOpenAnnouncements = {},
            onOpenFiles = {},
            onOpenManagement = {},
            onOpenEssence = {},
            onOpenAlbum = {},
            onOpenHonor = {},
            onOpenActiveData = {},
            onInviteFriends = {},
            onGroupSign = {},
            onOpenHomework = {},
            onOpenLuckyWord = {},
        ).map { it.label }.toSet()

        assertTrue(
            "Group profile tiles should not duplicate RoomInfoDialog group tools",
            inGroupAdminTiles.map { it.label }.toSet().intersect(infoLabels).isEmpty(),
        )
    }

    @Test
    fun `user profile tile actions hide message when already in private chat and omit mute toggle`() {
        val inPrivateChatTilesNoVoice = buildUserProfileTileActions(
            isSelf = false,
            hasSelfAccount = true,
            hasSourceGroup = false,
            isAlreadyInPrivateChat = true,
            canEditRemark = true,
            canOpenQzone = true,
            canVoiceCall = false,
            hasMentionInGroup = false,
            hasViewGroupMessages = false,
            onEditSelfProfile = {},
            onStartPrivateChat = {},
            onMentionInGroup = {},
            onPoke = {},
            onViewGroupMessages = {},
            onEditRemark = {},
            onOpenQzone = {},
            onCopyQq = {},
        )
        assertEquals(listOf("拍一拍", "备注", "QQ 空间"), inPrivateChatTilesNoVoice.map { it.label })

        val inPrivateChatTilesWithVoice = buildUserProfileTileActions(
            isSelf = false,
            hasSelfAccount = true,
            hasSourceGroup = false,
            isAlreadyInPrivateChat = true,
            canEditRemark = true,
            canOpenQzone = true,
            canVoiceCall = true,
            hasMentionInGroup = false,
            hasViewGroupMessages = false,
            onEditSelfProfile = {},
            onStartPrivateChat = {},
            onMentionInGroup = {},
            onPoke = {},
            onViewGroupMessages = {},
            onEditRemark = {},
            onOpenQzone = {},
            onVoiceCall = {},
            onCopyQq = {},
        )
        assertEquals(listOf("拍一拍", "备注", "QQ 空间", "语音通话"), inPrivateChatTilesWithVoice.map { it.label })

        val fromContactsTiles = buildUserProfileTileActions(
            isSelf = false,
            hasSelfAccount = true,
            hasSourceGroup = false,
            isAlreadyInPrivateChat = false,
            canEditRemark = true,
            canOpenQzone = true,
            canVoiceCall = true,
            hasMentionInGroup = false,
            hasViewGroupMessages = false,
            onEditSelfProfile = {},
            onStartPrivateChat = {},
            onMentionInGroup = {},
            onPoke = {},
            onViewGroupMessages = {},
            onEditRemark = {},
            onOpenQzone = {},
            onCopyQq = {},
        )
        assertEquals(listOf("消息", "拍一拍", "备注", "QQ 空间"), fromContactsTiles.map { it.label })

        val fromGroupMemberTiles = buildUserProfileTileActions(
            isSelf = false,
            hasSelfAccount = true,
            hasSourceGroup = true,
            isAlreadyInPrivateChat = false,
            canEditRemark = true,
            canOpenQzone = true,
            hasMentionInGroup = true,
            hasViewGroupMessages = true,
            onEditSelfProfile = {},
            onStartPrivateChat = {},
            onMentionInGroup = {},
            onPoke = {},
            onViewGroupMessages = {},
            onEditRemark = {},
            onOpenQzone = {},
            onCopyQq = {},
        )
        assertEquals(listOf("消息", "@TA", "拍一拍", "只看他发言"), fromGroupMemberTiles.map { it.label })
    }
}
