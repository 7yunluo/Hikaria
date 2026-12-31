// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnreadCountPolicyTest {

    @Test
    fun qqNativePolicyCoversNotifyMutedAssistantBlockedAndMentions() {
        val notifyUnread = Room(roomId = -1L, roomName = "normal", unreadCount = 2, notifyMode = RoomNotifyMode.NOTIFY)
        val notifyRead = notifyUnread.copy(unreadCount = 0)
        val notifyMentionOnly = notifyRead.copy(mention = MentionType.ME)
        val mutedUnread = Room(roomId = -2L, roomName = "muted", unreadCount = 3, notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY)
        val mutedAtMe = mutedUnread.copy(mention = MentionType.ME)
        val mutedAtAll = mutedUnread.copy(mention = MentionType.ALL)
        val mutedAtMeZeroUnread = mutedAtMe.copy(unreadCount = 0)
        val assistantUnread = Room(roomId = -3L, roomName = "assistant", unreadCount = 4, notifyMode = RoomNotifyMode.GROUP_ASSISTANT)
        val assistantAtMe = assistantUnread.copy(mention = MentionType.ME)
        val blockedUnread = Room(roomId = -4L, roomName = "blocked", unreadCount = 5, notifyMode = RoomNotifyMode.BLOCK, mention = MentionType.ME)
        val privateMutedDirtyMention = Room(
            roomId = 1001L,
            roomName = "dm",
            unreadCount = 2,
            notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
            mention = MentionType.ME,
        )

        // includeMutedInUnread = false（默认）：仅通知开启 + 免打扰 @我 / 未屏蔽 @全体
        assertTrue(notifyUnread.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false))
        assertFalse(notifyRead.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false))
        assertFalse(notifyMentionOnly.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false, requireUnreadCount = true))
        assertTrue(notifyMentionOnly.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false, requireUnreadCount = false))
        assertFalse(mutedUnread.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false))
        assertTrue(mutedAtMe.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false))
        assertTrue(mutedAtAll.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false))
        assertFalse(mutedAtAll.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, disableAtAll = true, includeMutedInUnread = false))
        assertFalse(mutedAtMeZeroUnread.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false, requireUnreadCount = true))
        assertTrue(mutedAtMeZeroUnread.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false, requireUnreadCount = false))
        assertFalse(assistantUnread.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false))
        assertTrue(assistantAtMe.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false))
        assertFalse(blockedUnread.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false))
        // 私聊 effectiveMention 恒为 NONE，脏 mention 不绕过免打扰
        assertFalse(privateMutedDirtyMention.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = false))

        // includeMutedInUnread = true：含免打扰/群助手，仍排除屏蔽群
        assertTrue(mutedUnread.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, true, includeMutedInUnread = true))
        assertTrue(mutedAtAll.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, true, includeMutedInUnread = true))
        assertTrue(assistantUnread.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, true, includeMutedInUnread = true))
        assertTrue(privateMutedDirtyMention.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = true))
        assertFalse(blockedUnread.isCountedAsUnreadIn(NotificationMode.QQ_NATIVE, 3, false, includeMutedInUnread = true))
    }

    @Test
    fun priorityPolicyUsesThresholdAndRespectsIncludeMutedToggle() {
        val lowPriority = Room(roomId = -10L, roomName = "low", unreadCount = 2, priority = 2, notifyMode = RoomNotifyMode.NOTIFY)
        val highPriority = Room(roomId = -11L, roomName = "high", unreadCount = 2, priority = 3, notifyMode = RoomNotifyMode.BLOCK)
        val lowAtMe = lowPriority.copy(mention = MentionType.ME)
        val lowAtAll = lowPriority.copy(mention = MentionType.ALL)
        val lowPrivateDirtyMention = Room(
            roomId = 2001L,
            roomName = "dm",
            unreadCount = 2,
            priority = 2,
            notifyMode = RoomNotifyMode.NOTIFY,
            mention = MentionType.ME,
        )

        // 阈值 3，includeMutedInUnread = false
        assertFalse(lowPriority.isCountedAsUnreadIn(NotificationMode.PRIORITY, 3, false, includeMutedInUnread = false))
        assertTrue(highPriority.isCountedAsUnreadIn(NotificationMode.PRIORITY, 3, false, includeMutedInUnread = false))
        assertTrue(lowAtMe.isCountedAsUnreadIn(NotificationMode.PRIORITY, 3, false, includeMutedInUnread = false))
        assertTrue(lowAtAll.isCountedAsUnreadIn(NotificationMode.PRIORITY, 3, false, includeMutedInUnread = false))
        assertFalse(lowAtAll.isCountedAsUnreadIn(NotificationMode.PRIORITY, 3, disableAtAll = true, includeMutedInUnread = false))
        assertFalse(lowPrivateDirtyMention.isCountedAsUnreadIn(NotificationMode.PRIORITY, 3, false, includeMutedInUnread = false))

        // 阈值降到 2 后 lowPriority 变为通知开启
        assertTrue(lowPriority.isCountedAsUnreadIn(NotificationMode.PRIORITY, 2, false, includeMutedInUnread = false))

        // includeMutedInUnread = true 时低优先级未读也计入
        assertTrue(lowPriority.isCountedAsUnreadIn(NotificationMode.PRIORITY, 3, true, includeMutedInUnread = true))
        assertTrue(lowPrivateDirtyMention.isCountedAsUnreadIn(NotificationMode.PRIORITY, 3, true, includeMutedInUnread = true))
        // 阈值钳位到 1..5
        assertFalse(highPriority.isCountedAsUnreadIn(NotificationMode.PRIORITY, 99, false, includeMutedInUnread = false))
        assertTrue(lowPriority.isCountedAsUnreadIn(NotificationMode.PRIORITY, 0, false, includeMutedInUnread = false))
    }
}
