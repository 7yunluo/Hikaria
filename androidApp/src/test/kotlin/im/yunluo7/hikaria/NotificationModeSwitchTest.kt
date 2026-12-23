// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.service.BridgeNotificationManager
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationModeSwitchTest {

    @Test
    fun defaultPreferencesUsePriority3AndUnsetNotificationMode() {
        val prefs = AppPreferencesState()
        assertNull(prefs.notificationMode)
        assertEquals(3, prefs.notifyPriority)
    }

    @Test
    fun priorityModeFiltersIncomingNotificationsByThreshold() {
        val prefs = AppPreferencesState(
            notificationsEnabled = true,
            notifyPriority = 3,
            disableAtAll = true,
        )
        val lowPriorityGroup = Room(
            roomId = -2001L,
            roomName = "Milky Group",
            priority = 2,
            notifyMode = RoomNotifyMode.NOTIFY,
            lastMessage = LastMessage(content = "hi"),
        )
        val msg = Message(
            id = "m1",
            roomId = -2001L,
            senderId = 1001L,
            username = "Alice",
            content = "hello",
            timestamp = "12:00",
            time = 1000L,
        )

        // priority=2 < 阈值 3 且无 @，即使 notifyMode=NOTIFY 在优先级模式下也不提醒
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = lowPriorityGroup,
                message = msg,
                prefs = prefs,
                isForegroundViewingRoom = false,
                notificationMode = NotificationMode.PRIORITY,
            ),
        )
        // @我 依然提醒
        assertTrue(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = lowPriorityGroup,
                message = msg.copy(mention = MentionType.ME),
                prefs = prefs,
                isForegroundViewingRoom = false,
                notificationMode = NotificationMode.PRIORITY,
            ),
        )
        // disableAtAll = true 时 @全体 不提醒；false 时提醒
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = lowPriorityGroup,
                message = msg.copy(mention = MentionType.ALL),
                prefs = prefs,
                isForegroundViewingRoom = false,
                notificationMode = NotificationMode.PRIORITY,
            ),
        )
        assertTrue(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = lowPriorityGroup,
                message = msg.copy(mention = MentionType.ALL),
                prefs = prefs.copy(disableAtAll = false),
                isForegroundViewingRoom = false,
                notificationMode = NotificationMode.PRIORITY,
            ),
        )
        // priority >= 3 时即使 notifyMode=BLOCK 也按优先级模式提醒
        assertTrue(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = lowPriorityGroup.copy(priority = 3, notifyMode = RoomNotifyMode.BLOCK),
                message = msg,
                prefs = prefs,
                isForegroundViewingRoom = false,
                notificationMode = NotificationMode.PRIORITY,
            ),
        )
    }

    @Test
    fun roomStateHelpersAdaptToNotificationMode() {
        val room = Room(
            roomId = -99L,
            roomName = "Group",
            priority = 4,
            notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
        )
        assertTrue(room.isInGroupAssistantIn(NotificationMode.QQ_NATIVE))
        assertFalse(room.isInGroupAssistantIn(NotificationMode.PRIORITY))
        assertTrue(room.isMutedIn(NotificationMode.QQ_NATIVE, 3))
        assertFalse(room.isMutedIn(NotificationMode.PRIORITY, 3))

        val blocked = room.copy(notifyMode = RoomNotifyMode.BLOCK, priority = 2)
        assertTrue(blocked.isBlockedIn(NotificationMode.QQ_NATIVE))
        assertFalse(blocked.isBlockedIn(NotificationMode.PRIORITY))
        assertTrue(blocked.isMutedIn(NotificationMode.PRIORITY, 3))
    }

    @Test
    fun newMutedGroupAndPrivateChatSuppressNotificationBeforeRoomExistsLocally() {
        val prefs = AppPreferencesState(notificationsEnabled = true)
        val newGroupMsg = Message(
            id = "g1",
            roomId = -8888L,
            senderId = 1001L,
            username = "Member",
            content = "hello",
            timestamp = "12:00",
            time = 1000L,
        )
        val newPrivateMsg = Message(
            id = "p1",
            roomId = 2002L,
            senderId = 2002L,
            username = "Friend",
            content = "hi",
            timestamp = "12:01",
            time = 2000L,
        )

        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = null,
                message = newGroupMsg,
                prefs = prefs,
                isForegroundViewingRoom = false,
                effectivePriority = 1,
                effectiveNotifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
                notificationMode = NotificationMode.QQ_NATIVE,
            ),
        )
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = null,
                message = newGroupMsg,
                prefs = prefs,
                isForegroundViewingRoom = false,
                effectivePriority = 1,
                effectiveNotifyMode = RoomNotifyMode.GROUP_ASSISTANT,
                notificationMode = NotificationMode.QQ_NATIVE,
            ),
        )
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = null,
                message = newPrivateMsg,
                prefs = prefs,
                isForegroundViewingRoom = false,
                effectivePriority = 1,
                effectiveNotifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
                notificationMode = NotificationMode.QQ_NATIVE,
            ),
        )
        assertTrue(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = null,
                message = newPrivateMsg,
                prefs = prefs,
                isForegroundViewingRoom = false,
                effectivePriority = 4,
                effectiveNotifyMode = RoomNotifyMode.NOTIFY,
                notificationMode = NotificationMode.QQ_NATIVE,
            ),
        )
    }

    @Test
    fun parseNotificationSyncResultSupportsBothGroupsAndFriendsAndLegacyPayload() {
        val both = BridgeJsonMapper.parseNotificationSyncResult(
            JSONObject().put("syncedGroups", 3).put("syncedFriends", 2),
        )
        assertEquals(3, both.syncedGroups)
        assertEquals(2, both.syncedFriends)
        assertEquals(5, both.syncedTotal)
        assertEquals("已从 QQ 同步 3 个群聊和 2 个私聊的通知设置", both.toSummaryToast())

        val legacy = BridgeJsonMapper.parseNotificationSyncResult(
            JSONObject().put("syncedGroups", 4),
        )
        assertEquals(4, legacy.syncedGroups)
        assertEquals(0, legacy.syncedFriends)
        assertEquals("已从 QQ 同步 4 个群聊的通知设置", legacy.toSummaryToast())

        val friendOnly = BridgeJsonMapper.parseNotificationSyncResult(
            JSONObject().put("syncedGroups", 0).put("syncedFriends", 1),
        )
        assertEquals("已从 QQ 同步 1 个私聊的通知设置", friendOnly.toSummaryToast())

        val none = BridgeJsonMapper.parseNotificationSyncResult(JSONObject())
        assertEquals("QQ 通知设置已是最新", none.toSummaryToast())
    }
}
