// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
import im.yunluo7.hikaria.protocol.MessageFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MentionDisplayResolutionTest {

    @Test
    fun detectsPlaceholderAtDisplays() {
        assertTrue(MessageFormatter.isPlaceholderAtDisplay("@762300446", 762300446L))
        assertTrue(MessageFormatter.isPlaceholderAtDisplay("762300446", 762300446L))
        assertTrue(MessageFormatter.isPlaceholderAtDisplay("@", 762300446L))
        assertTrue(MessageFormatter.isPlaceholderAtDisplay("  ", 762300446L))
        assertTrue(MessageFormatter.isPlaceholderAtDisplay("@all", 0L))
        assertTrue(MessageFormatter.isPlaceholderAtDisplay("@0", 0L))
        assertFalse(MessageFormatter.isPlaceholderAtDisplay("@猫娘", 762300446L))
        assertFalse(MessageFormatter.isPlaceholderAtDisplay("@123456", 762300446L))
        assertFalse(MessageFormatter.isPlaceholderAtDisplay("@全体成员", 0L))
    }

    @Test
    fun resolvesPlaceholderMentionFromGroupCardSelfNickAndFriendRemark() {
        val lookup = MentionDisplayLookup(
            groupMembersById = mapOf(
                762300446L to GroupMember(userId = 762300446L, nickname = "小洛", card = "云洛群名片"),
                10002L to GroupMember(userId = 10002L, nickname = "群昵称", card = ""),
            ),
            contactsById = mapOf(
                10003L to ContactItem(id = 10003L, name = "好友昵称", remark = "好友备注"),
                10004L to ContactItem(id = 10004L, name = "仅好友昵称", remark = ""),
                -10005L to ContactItem(id = -10005L, name = "某群", isGroup = true),
            ),
            selfUin = 20001L,
            selfNick = "我的昵称",
        )

        assertEquals("@云洛群名片", MessageFormatter.resolveMentionDisplay(762300446L, "@762300446", lookup::resolve))
        assertEquals("@群昵称", MessageFormatter.resolveMentionDisplay(10002L, "@10002", lookup::resolve))
        assertEquals("@好友备注", MessageFormatter.resolveMentionDisplay(10003L, "@10003", lookup::resolve))
        assertEquals("@仅好友昵称", MessageFormatter.resolveMentionDisplay(10004L, "@", lookup::resolve))
        assertEquals("@我的昵称", MessageFormatter.resolveMentionDisplay(20001L, "@20001", lookup::resolve))
        assertEquals("@全体成员", MessageFormatter.resolveMentionDisplay(0L, "@all", lookup::resolve))
        // Preserves existing non-placeholder display names
        assertEquals("@旧昵称", MessageFormatter.resolveMentionDisplay(762300446L, "@旧昵称", lookup::resolve))
        // Falls back cleanly when unknown
        assertEquals("@999999", MessageFormatter.resolveMentionDisplay(999999L, "@999999", lookup::resolve))
    }

    @Test
    fun resolvesPlaceholderMentionsInsideIcaAtAndLegacyMarkup() {
        val lookup = MentionDisplayLookup(
            groupMembersById = mapOf(
                762300446L to GroupMember(userId = 762300446L, nickname = "小洛", card = "云洛 & Co"),
            ),
            selfUin = 762300446L,
            selfNick = "小洛",
        )

        val resolvedIca = MessageFormatter.resolvePlaceholderMentions(
            "<IcaAt qq=762300446>@762300446</IcaAt> 就是这样",
            lookup::resolve,
        )
        assertEquals("<IcaAt qq=762300446>@云洛 &amp; Co</IcaAt> 就是这样", resolvedIca)
        assertEquals("@云洛 & Co 就是这样", MessageFormatter.toPlainPreviewText(resolvedIca))

        val resolvedLegacy = MessageFormatter.resolvePlaceholderMentions(
            "<IcalinguaAt qq=762300446>%40762300446</IcalinguaAt> 收到",
            lookup::resolve,
        )
        assertEquals("<IcaAt qq=762300446>@云洛 &amp; Co</IcaAt> 收到", resolvedLegacy)
    }
}
