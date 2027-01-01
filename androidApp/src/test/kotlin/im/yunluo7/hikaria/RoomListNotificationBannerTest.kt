// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.ui.screens.RoomBannerDirection
import im.yunluo7.hikaria.ui.screens.RoomListEntry
import im.yunluo7.hikaria.ui.screens.RoomListNotificationBanner
import im.yunluo7.hikaria.ui.screens.RoomListNotificationTracker
import im.yunluo7.hikaria.ui.screens.formatRoomNotificationBannerText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomListNotificationBannerTest {

    private val prefs = AppPreferencesState()

    private fun room(
        id: Long,
        name: String = "room$id",
        unread: Int = 0,
        utime: Long = 0L,
        priority: Int = 3,
        mode: RoomNotifyMode = RoomNotifyMode.NOTIFY,
        mention: MentionType = MentionType.NONE,
    ) = Room(
        roomId = id,
        roomName = name,
        unreadCount = unread,
        priority = priority,
        utime = utime,
        notifyMode = mode,
        mention = mention,
    )

    private fun conv(room: Room): RoomListEntry = RoomListEntry.Conversation(room)

    private fun assistant(vararg rooms: Room): RoomListEntry = RoomListEntry.GroupAssistant(
        rooms = rooms.toList(),
        latestRoom = rooms.maxByOrNull { it.utime },
        totalUnread = rooms.sumOf { it.unreadCount },
        hasMentionMe = rooms.any { it.mention == MentionType.ME },
        hasMentionAll = rooms.any { it.mention == MentionType.ALL },
    )

    private fun readFiller(from: Long, count: Int): List<RoomListEntry> =
        (0 until count).map { conv(room(from + it)) }

    @Test
    fun upBannerPicksNewestThenMentionMeThenLowestIndex() {
        val tracker = RoomListNotificationTracker()
        val entries = listOf(
            conv(room(1, unread = 1, utime = 100)),
            conv(room(2, unread = 2, utime = 300)),
        ) + readFiller(10, 4)
        val banner = tracker.resolve(entries, prefs, 2..5, searchActive = false)
        assertNotNull(banner)
        assertEquals(RoomBannerDirection.UP, banner!!.direction)
        assertEquals("room_2", banner.targetEntryKey)
        assertEquals(2, banner.offscreenRoomCount)
        assertEquals(3, banner.totalUnreadCount)

        val tie = listOf(
            conv(room(-1, unread = 1, utime = 500)),
            conv(room(-2, unread = 1, utime = 500, mention = MentionType.ME)),
            conv(room(-3, unread = 1, utime = 500)),
        ) + readFiller(10, 4)
        assertEquals("room_-2", tracker.resolve(tie, prefs, 3..6, false)!!.targetEntryKey)

        val tie2 = listOf(
            conv(room(-1, unread = 1, utime = 500)),
            conv(room(-3, unread = 1, utime = 500)),
        ) + readFiller(10, 4)
        assertEquals("room_-1", tracker.resolve(tie2, prefs, 2..5, false)!!.targetEntryKey)
    }

    @Test
    fun privateChatMentionIsTreatedAsNormalMessage() {
        val tracker = RoomListNotificationTracker()
        val filler = readFiller(10, 4)
        val dmWithAtFlag = listOf(
            conv(room(1001L, "好友A", unread = 1, utime = 100, mention = MentionType.ME)),
        ) + filler
        val banner = tracker.resolve(dmWithAtFlag, prefs, 1..4, false)
        assertNotNull(banner)
        assertFalse(banner!!.hasMentionMe)
        assertEquals("有新消息", formatRoomNotificationBannerText(banner))

        val mutedDmWithAtFlag = listOf(
            conv(
                room(
                    1002L,
                    "好友B",
                    unread = 1,
                    utime = 100,
                    mode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
                    mention = MentionType.ME,
                ),
            ),
        ) + filler
        assertNull(tracker.resolve(mutedDmWithAtFlag, prefs, 1..4, false))
    }

    @Test
    fun mutedAndBlockedFollowNotificationPolicy() {
        val tracker = RoomListNotificationTracker()
        val filler = readFiller(10, 4)
        val muted = listOf(conv(room(-1, unread = 3, utime = 1, mode = RoomNotifyMode.RECEIVE_NO_NOTIFY))) + filler
        assertNull(tracker.resolve(muted, prefs, 1..4, false))

        val blocked = listOf(
            conv(room(-1, unread = 3, utime = 1, mode = RoomNotifyMode.BLOCK, mention = MentionType.ME)),
        ) + filler
        assertNull(tracker.resolve(blocked, prefs, 1..4, false))

        val mutedAtMe = listOf(
            conv(room(-1, unread = 3, utime = 1, mode = RoomNotifyMode.RECEIVE_NO_NOTIFY, mention = MentionType.ME)),
        ) + filler
        assertTrue(tracker.resolve(mutedAtMe, prefs, 1..4, false)!!.hasMentionMe)

        val mutedAtAll = listOf(
            conv(room(-1, unread = 3, utime = 1, mode = RoomNotifyMode.RECEIVE_NO_NOTIFY, mention = MentionType.ALL)),
        ) + filler
        // @全体成员 不再穿透免打扰，无论 disableAtAll 取值如何均不触发胶囊
        assertNull(tracker.resolve(mutedAtAll, prefs.copy(disableAtAll = true), 1..4, false))
        assertNull(tracker.resolve(mutedAtAll, prefs.copy(disableAtAll = false), 1..4, false))
        assertNotNull(tracker.resolve(mutedAtAll, prefs.copy(includeMutedInUnread = true), 1..4, false))
    }

    @Test
    fun includeMutedAndPriorityModeWorkForBanner() {
        val tracker = RoomListNotificationTracker()
        val filler = readFiller(10, 4)

        // QQ 原生模式：includeMutedInUnread = true 包含免打扰与群助手，仍排除屏蔽群
        val muted = listOf(conv(room(-1, unread = 3, utime = 1, mode = RoomNotifyMode.RECEIVE_NO_NOTIFY))) + filler
        val blocked = listOf(conv(room(-2, unread = 3, utime = 1, mode = RoomNotifyMode.BLOCK, mention = MentionType.ME))) + filler
        val assistantNoMention = listOf(assistant(room(-3, "A", unread = 2, utime = 10, mode = RoomNotifyMode.GROUP_ASSISTANT))) + filler
        assertNotNull(tracker.resolve(muted, prefs.copy(includeMutedInUnread = true), 1..4, false))
        assertNull(tracker.resolve(blocked, prefs.copy(includeMutedInUnread = true), 1..4, false))
        assertNotNull(tracker.resolve(assistantNoMention, prefs.copy(includeMutedInUnread = true), 1..4, false))

        // 优先级模式：低优先级普通未读在 includeMutedInUnread = false 时不提示
        val lowPriority = listOf(conv(room(-10, unread = 2, utime = 100, priority = 2, mode = RoomNotifyMode.NOTIFY))) + filler
        val lowAtMe = listOf(conv(room(-11, unread = 2, utime = 100, priority = 2, mode = RoomNotifyMode.NOTIFY, mention = MentionType.ME))) + filler
        val lowAtAll = listOf(conv(room(-12, unread = 2, utime = 100, priority = 2, mode = RoomNotifyMode.NOTIFY, mention = MentionType.ALL))) + filler
        val priorityPrefs = prefs.copy(notifyPriority = 3, includeMutedInUnread = false)

        assertNull(tracker.resolve(lowPriority, priorityPrefs, 1..4, false, NotificationMode.PRIORITY))
        assertTrue(tracker.resolve(lowAtMe, priorityPrefs, 1..4, false, NotificationMode.PRIORITY)!!.hasMentionMe)
        assertNull(tracker.resolve(lowAtAll, priorityPrefs.copy(disableAtAll = false), 1..4, false, NotificationMode.PRIORITY))
        assertNull(tracker.resolve(lowAtAll, priorityPrefs.copy(disableAtAll = true), 1..4, false, NotificationMode.PRIORITY))
        assertNotNull(tracker.resolve(lowAtAll, priorityPrefs.copy(includeMutedInUnread = true), 1..4, false, NotificationMode.PRIORITY))
        assertNotNull(tracker.resolve(lowPriority, priorityPrefs.copy(includeMutedInUnread = true), 1..4, false, NotificationMode.PRIORITY))
        assertNotNull(tracker.resolve(lowPriority, priorityPrefs.copy(notifyPriority = 2), 1..4, false, NotificationMode.PRIORITY))
    }

    @Test
    fun bannerHidesWhenVisibleAndSwitchesToNextCandidate() {
        val tracker = RoomListNotificationTracker()
        val entries = listOf(
            conv(room(1, unread = 1, utime = 100)),
            conv(room(2, unread = 1, utime = 300)),
        ) + readFiller(10, 4)

        assertEquals("room_2", tracker.resolve(entries, prefs, 2..5, false)!!.targetEntryKey)
        val next = tracker.resolve(entries, prefs, 1..5, false)
        assertEquals("room_1", next!!.targetEntryKey)
        assertEquals(1, next.offscreenRoomCount)
        assertNull(tracker.resolve(entries, prefs, 0..5, false))
    }

    @Test
    fun groupAssistantEntryTriggersOnlyWithMention() {
        val tracker = RoomListNotificationTracker()
        val filler = readFiller(10, 4)
        val withMention = listOf(
            assistant(
                room(-1, "A", unread = 2, utime = 10, mode = RoomNotifyMode.GROUP_ASSISTANT, mention = MentionType.ME),
                room(-2, "B", unread = 5, utime = 20, mode = RoomNotifyMode.GROUP_ASSISTANT),
            ),
        ) + filler
        val banner = tracker.resolve(withMention, prefs, 1..4, false)
        assertNotNull(banner)
        assertEquals("group_assistant_entry", banner!!.targetEntryKey)
        assertEquals("A", banner.targetLabel)
        assertNull(banner.targetRoomId)
        assertEquals(2, banner.totalUnreadCount)

        val noMention = listOf(
            assistant(room(-1, "A", unread = 2, utime = 10, mode = RoomNotifyMode.GROUP_ASSISTANT)),
        ) + filler
        assertNull(tracker.resolve(noMention, prefs, 1..4, false))
    }

    @Test
    fun searchSuppressesBannerWithoutPollutingBaseline() {
        val tracker = RoomListNotificationTracker()
        val top = readFiller(10, 4)
        val initial = top + listOf(conv(room(1, unread = 0, utime = 100)))
        tracker.observe(initial, prefs, 0..2, false)

        // 搜索过滤期间列表变化不应触发或污染基线
        val filtered = listOf(conv(room(1, unread = 1, utime = 200)))
        assertFalse(tracker.observe(filtered, prefs, 0..0, searchActive = true))
        assertNull(tracker.resolve(filtered, prefs, 1..4, searchActive = true))
    }

    @Test
    fun dismissHidesUntilNewMessageArrives() {
        val tracker = RoomListNotificationTracker()
        val filler = readFiller(10, 4)
        val entries = listOf(conv(room(1, unread = 1, utime = 100))) + filler
        val banner = tracker.resolve(entries, prefs, 1..4, false)!!
        tracker.dismiss(banner)
        assertNull(tracker.resolve(entries, prefs, 1..4, false))
        tracker.observe(entries, prefs, 1..4, false)
        assertNull(tracker.resolve(entries, prefs, 1..4, false))

        val updated = listOf(conv(room(1, unread = 2, utime = 200))) + filler
        tracker.observe(updated, prefs, 1..4, false)
        assertNotNull(tracker.resolve(updated, prefs, 1..4, false))
    }

    @Test
    fun downBannerOnlyForMessagesArrivingAfterBaseline() {
        val tracker = RoomListNotificationTracker()
        val top = readFiller(10, 4)
        val initial = top + listOf(conv(room(1, unread = 1, utime = 100)))
        tracker.observe(initial, prefs, 0..2, false)
        assertNull(tracker.resolve(initial, prefs, 0..2, false))

        val updated = top + listOf(conv(room(1, unread = 2, utime = 200)))
        assertTrue(tracker.observe(updated, prefs, 0..2, false))
        val banner = tracker.resolve(updated, prefs, 0..2, false)
        assertNotNull(banner)
        assertEquals(RoomBannerDirection.DOWN, banner!!.direction)
        assertEquals("room_1", banner.targetEntryKey)

        tracker.observe(updated, prefs, 2..4, false)
        assertNull(tracker.resolve(updated, prefs, 2..4, false))
    }

    @Test
    fun formatsBannerTextWithoutArrowOrRoomName() {
        fun banner(
            direction: RoomBannerDirection = RoomBannerDirection.UP,
            count: Int = 1,
            mention: Boolean = false,
        ) = RoomListNotificationBanner(
            targetEntryKey = "room_1",
            targetIndex = 0,
            targetLabel = "月之嘬面",
            targetRoomId = 1L,
            direction = direction,
            offscreenRoomCount = count,
            totalUnreadCount = count,
            hasMentionMe = mention,
            candidateSignatures = emptyMap(),
        )
        assertEquals("有新消息", formatRoomNotificationBannerText(banner()))
        assertEquals("3 个会话有新消息", formatRoomNotificationBannerText(banner(RoomBannerDirection.DOWN, 3)))
        assertEquals("[有人@我] 有新消息", formatRoomNotificationBannerText(banner(mention = true)))
        assertEquals("[有人@我] 2 个会话有新消息", formatRoomNotificationBannerText(banner(count = 2, mention = true)))
        assertFalse(formatRoomNotificationBannerText(banner()).isBlank())
    }
}
