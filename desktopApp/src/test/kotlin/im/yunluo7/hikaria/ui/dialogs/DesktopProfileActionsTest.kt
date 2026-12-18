// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import im.yunluo7.hikaria.ui.components.buildRightPanelActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
