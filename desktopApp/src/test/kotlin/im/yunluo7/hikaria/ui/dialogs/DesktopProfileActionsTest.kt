// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import im.yunluo7.hikaria.model.UserProfile
import im.yunluo7.hikaria.ui.components.buildRightPanelActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopProfileActionsTest {
    @Test
    fun `group profile hides open chat when already in that group and omits sidebar tools`() {
        val inChatOwner = buildDesktopGroupProfileActions(
            isAlreadyInGroupChat = true,
            hasSelfUin = true,
            canManageGroup = true,
        )
        assertEquals(
            listOf(
                DesktopGroupProfileAction.EDIT_REMARK,
                DesktopGroupProfileAction.EDIT_SELF_CARD,
                DesktopGroupProfileAction.EDIT_GROUP_NAME,
            ),
            inChatOwner,
        )

        val fromContactsMember = buildDesktopGroupProfileActions(
            isAlreadyInGroupChat = false,
            hasSelfUin = true,
            canManageGroup = false,
        )
        assertEquals(
            listOf(
                DesktopGroupProfileAction.OPEN_CHAT,
                DesktopGroupProfileAction.EDIT_REMARK,
                DesktopGroupProfileAction.EDIT_SELF_CARD,
            ),
            fromContactsMember,
        )

        val sidebarLabels = buildRightPanelActions(
            isGroup = true,
            isPinned = false,
            notifyLabel = "正常提醒",
        ).let { it.primary + it.secondary }.map { it.label }.toSet()

        val profileLabels = inChatOwner.map { it.label }.toSet()
        assertTrue(
            "Group profile actions should not overlap right sidebar actions",
            profileLabels.intersect(sidebarLabels).isEmpty(),
        )
    }

    @Test
    fun `user profile hides send message when already in that private chat or viewing self`() {
        assertFalse(shouldShowDesktopUserProfileSendMessage(isSelf = false, isAlreadyInPrivateChat = true))
        assertFalse(shouldShowDesktopUserProfileSendMessage(isSelf = true, isAlreadyInPrivateChat = false))
        assertTrue(shouldShowDesktopUserProfileSendMessage(isSelf = false, isAlreadyInPrivateChat = false))
    }

    @Test
    fun `desktop user profile tile actions match mobile layout with voice call and view sender messages`() {
        val inPrivateNoVoice = buildDesktopUserProfileTileActions(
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
        assertEquals(listOf("拍一拍", "备注", "QQ 空间"), inPrivateNoVoice.map { it.label })

        val inPrivateWithVoice = buildDesktopUserProfileTileActions(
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
        assertEquals(listOf("拍一拍", "备注", "QQ 空间", "语音通话"), inPrivateWithVoice.map { it.label })

        val fromContacts = buildDesktopUserProfileTileActions(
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
        assertEquals(listOf("消息", "拍一拍", "备注", "QQ 空间"), fromContacts.map { it.label })

        val fromGroup = buildDesktopUserProfileTileActions(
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
        assertEquals(listOf("消息", "@TA", "拍一拍", "只看他发言"), fromGroup.map { it.label })
    }

    @Test
    fun `user profile merges birthday age and sex into one row and omits hidden fields`() {
        assertEquals(
            "2000-05-01 · 26岁 · 女" to "生日 · 年龄 · 性别",
            UserProfile(userId = 10001L, birthday = "2000-05-01", age = 26, sex = "female").personalDemographicsRow,
        )
        assertEquals(
            "26岁 · 男" to "年龄 · 性别",
            UserProfile(userId = 10001L, birthday = "  ", age = 26, sex = "male").personalDemographicsRow,
        )
        assertEquals(
            "女" to "性别",
            UserProfile(userId = 10001L, birthday = "", age = 0, sex = "female").personalDemographicsRow,
        )
        assertNull(
            UserProfile(userId = 10001L, birthday = "", age = 0, sex = "unknown").personalDemographicsRow,
        )
    }
}
