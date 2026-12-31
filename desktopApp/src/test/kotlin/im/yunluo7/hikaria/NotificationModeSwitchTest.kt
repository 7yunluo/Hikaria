// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.DesktopPreferences
import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.platform.DesktopNotificationPolicy
import im.yunluo7.hikaria.platform.DesktopTrayMenuBuilder
import im.yunluo7.hikaria.platform.TrayAction
import im.yunluo7.hikaria.platform.TrayMenuNode
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class NotificationModeSwitchTest {

    @Test
    fun priorityModeFiltersIncomingMessagesAndBridgeEventsByThreshold() {
        val prefs = AppPreferencesState(
            notificationsEnabled = true,
            notifyPriority = 3,
            disableAtAll = true,
            notificationMode = NotificationMode.PRIORITY,
        )
        val groupLowPriority = Room(
            roomId = -1001L,
            roomName = "Milky Group",
            priority = 2,
            notifyMode = RoomNotifyMode.NOTIFY,
        )
        val msg = Message(
            id = "m1",
            roomId = -1001L,
            senderId = 10001L,
            username = "Alice",
            content = "hi",
            timestamp = "10:00",
            time = 1000L,
        )
        // priority=2 < 阈值 3 且无 @，即使 notifyMode=NOTIFY 也不应在优先级模式下弹出
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = groupLowPriority,
                message = msg,
                prefs = prefs,
                isForegroundViewingRoom = false,
                notificationMode = NotificationMode.PRIORITY,
            ),
        )
        // @me 时仍然提醒
        assertTrue(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = groupLowPriority,
                message = msg.copy(mention = MentionType.ME),
                prefs = prefs,
                isForegroundViewingRoom = false,
                notificationMode = NotificationMode.PRIORITY,
            ),
        )
        // priority >= 3 时提醒，即使 notifyMode 是 RECEIVE_NO_NOTIFY
        assertTrue(
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = groupLowPriority.copy(priority = 3, notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY),
                message = msg,
                prefs = prefs,
                isForegroundViewingRoom = false,
                notificationMode = NotificationMode.PRIORITY,
            ),
        )
        // BridgeNotifyEvent 也按 priority 过滤
        assertFalse(
            DesktopNotificationPolicy.shouldNotifyBridgeEvent(
                event = BridgeNotifyEvent(
                    priority = 2,
                    notifyMode = RoomNotifyMode.NOTIFY,
                    roomId = -1001L,
                    mention = MentionType.ALL,
                    isSelfMsg = false,
                    title = "Milky Group",
                    body = "@全体成员",
                ),
                room = groupLowPriority,
                prefs = prefs,
                isForegroundViewingRoom = false,
                notificationMode = NotificationMode.PRIORITY,
            ),
        )
    }

    @Test
    fun trayMenuAndTooltipReflectPriorityMode() {
        val prefs = AppPreferencesState(
            notificationsEnabled = true,
            notifyPriority = 3,
            notificationMode = NotificationMode.PRIORITY,
        )
        val rooms = listOf(
            Room(
                roomId = -1L,
                roomName = "Low Group",
                unreadCount = 5,
                priority = 2,
                notifyMode = RoomNotifyMode.NOTIFY,
                utime = 100L,
                lastMessage = LastMessage(content = "muted"),
            ),
            Room(
                roomId = -2L,
                roomName = "High Group",
                unreadCount = 2,
                priority = 4,
                notifyMode = RoomNotifyMode.BLOCK,
                utime = 200L,
                lastMessage = LastMessage(content = "important"),
            ),
        )
        val snapshot = DesktopTrayMenuBuilder.buildSnapshot(
            accountNick = "Clansty",
            accountUin = 123456L,
            rooms = rooms,
            prefs = prefs,
            isBridgeConnected = true,
            onlineStatus = QqOnlineStatus.ONLINE,
            notificationMode = NotificationMode.PRIORITY,
        )

        assertEquals(2, snapshot.totalUnread)
        assertEquals(listOf("High Group"), snapshot.unreadRooms.map { it.roomName })

        val menu = DesktopTrayMenuBuilder.buildMenu(snapshot)
        val notifySubmenu = menu.filterIsInstance<TrayMenuNode.Submenu>().first { it.label == "通知设置" }
        val prioritySubmenu = notifySubmenu.children.filterIsInstance<TrayMenuNode.Submenu>()
            .firstOrNull { it.label == "通知优先级" }
        assertNotNull(prioritySubmenu)
        val radios = prioritySubmenu!!.children.filterIsInstance<TrayMenuNode.Radio>()
        assertEquals(5, radios.size)
        assertTrue(radios.first { it.label == "3" }.checked)
        assertEquals(TrayAction.SetNotifyPriority(4), radios.first { it.label == "4" }.action)

        val tooltip = DesktopTrayMenuBuilder.buildTooltip(snapshot)
        assertTrue(tooltip.description.contains("通知优先级: 3"))
    }

    @Test
    fun preferencesPersistNotificationModeAndPriorityWithDefault3() {
        val tempFile = Files.createTempFile("hikaria-prefs-", ".json").toFile()
        try {
            tempFile.delete()
            val store = DesktopPreferences(tempFile)
            val initial = store.load()
            assertNull(initial.notificationMode)
            assertEquals(3, initial.notifyPriority)
            assertFalse(initial.includeMutedInUnread)

            store.save(
                initial.copy(
                    notificationMode = NotificationMode.PRIORITY,
                    notifyPriority = 4,
                    includeMutedInUnread = true,
                ),
            )
            val reloaded = store.load()
            assertEquals(NotificationMode.PRIORITY, reloaded.notificationMode)
            assertEquals(4, reloaded.notifyPriority)
            assertTrue(reloaded.includeMutedInUnread)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun roomStateHelpersRespectNotificationMode() {
        val assistantAndBlocked = Room(
            roomId = -99L,
            roomName = "Group",
            priority = 4,
            notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
        )
        assertTrue(assistantAndBlocked.isInGroupAssistantIn(NotificationMode.QQ_NATIVE))
        assertFalse(assistantAndBlocked.isInGroupAssistantIn(NotificationMode.PRIORITY))
        assertTrue(assistantAndBlocked.isMutedIn(NotificationMode.QQ_NATIVE, 3))
        assertFalse(assistantAndBlocked.isMutedIn(NotificationMode.PRIORITY, 3))

        val blocked = assistantAndBlocked.copy(notifyMode = RoomNotifyMode.BLOCK, priority = 2)
        assertTrue(blocked.isBlockedIn(NotificationMode.QQ_NATIVE))
        assertFalse(blocked.isBlockedIn(NotificationMode.PRIORITY))
        assertTrue(blocked.isMutedIn(NotificationMode.PRIORITY, 3))
    }

    @Test
    fun newMutedGroupAndPrivateChatSuppressDesktopNotificationBeforeRoomExistsLocally() {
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
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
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
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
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
            DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = null,
                message = newPrivateMsg,
                prefs = prefs,
                isForegroundViewingRoom = false,
                effectivePriority = 4,
                effectiveNotifyMode = RoomNotifyMode.NOTIFY,
                notificationMode = NotificationMode.QQ_NATIVE,
            ),
        )

        val parsed = BridgeJsonMapper.parseNotificationSyncResult(
            JSONObject().put("syncedGroups", 2).put("syncedFriends", 3),
        )
        assertEquals(5, parsed.syncedTotal)
        assertEquals("已从 QQ 同步 2 个群聊和 3 个私聊的通知设置", parsed.toSummaryToast())
    }
}
