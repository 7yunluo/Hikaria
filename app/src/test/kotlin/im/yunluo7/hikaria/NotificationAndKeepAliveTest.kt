// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.service.KeepAlivePolicy
import im.yunluo7.hikaria.service.NotificationConversationBuffer
import im.yunluo7.hikaria.service.NotifiedMessageEntry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAndKeepAliveTest {

    @Test
    fun keepAlivePolicyResolvesAllSessionStatesAccurately() {
        val account = OnlineAccountInfo(uin = 10001L, nick = "TestBot", online = true)

        val connectedOnline = KeepAlivePolicy.resolveStatus(
            keepAliveEnabled = true,
            hasValidConfig = true,
            manuallyDisconnected = false,
            sessionState = BridgeSessionState.Connected(account = account),
            isNetworkAvailable = true,
        )
        assertTrue(connectedOnline.shouldRunService)
        assertEquals("Hikaria · TestBot", connectedOnline.title)
        assertEquals("Bridge 实时在线", connectedOnline.subtitle)
        assertFalse(connectedOnline.showReconnectAction)

        val localizedOnline = KeepAlivePolicy.resolveStatus(
            keepAliveEnabled = true,
            hasValidConfig = true,
            manuallyDisconnected = false,
            sessionState = BridgeSessionState.Connected(account = account),
            isNetworkAvailable = true,
            appName = "琉光",
        )
        assertEquals("琉光 · TestBot", localizedOnline.title)

        val connectedQqOffline = KeepAlivePolicy.resolveStatus(
            keepAliveEnabled = true,
            hasValidConfig = true,
            manuallyDisconnected = false,
            sessionState = BridgeSessionState.Connected(account = account.copy(online = false)),
            isNetworkAvailable = true,
        )
        assertTrue(connectedQqOffline.shouldRunService)
        assertEquals("QQ 账号离线，等待恢复", connectedQqOffline.subtitle)

        val transientDisconnected = KeepAlivePolicy.resolveStatus(
            keepAliveEnabled = true,
            hasValidConfig = true,
            manuallyDisconnected = false,
            sessionState = BridgeSessionState.Disconnected,
            isNetworkAvailable = true,
        )
        assertTrue(transientDisconnected.shouldRunService)
        assertTrue(transientDisconnected.showReconnectAction)
        assertEquals("连接已断开，正在自动重连…", transientDisconnected.subtitle)

        val networkLost = KeepAlivePolicy.resolveStatus(
            keepAliveEnabled = true,
            hasValidConfig = true,
            manuallyDisconnected = false,
            sessionState = BridgeSessionState.Error("timeout"),
            isNetworkAvailable = false,
        )
        assertTrue(networkLost.shouldRunService)
        assertTrue(networkLost.showReconnectAction)
        assertEquals("网络已断开，等待恢复…", networkLost.subtitle)

        val connecting = KeepAlivePolicy.resolveStatus(
            keepAliveEnabled = true,
            hasValidConfig = true,
            manuallyDisconnected = false,
            sessionState = BridgeSessionState.Connecting,
            isNetworkAvailable = true,
        )
        assertTrue(connecting.shouldRunService)
        assertEquals("正在连接 Bridge…", connecting.subtitle)

        val needSetup = KeepAlivePolicy.resolveStatus(
            keepAliveEnabled = true,
            hasValidConfig = true,
            manuallyDisconnected = false,
            sessionState = BridgeSessionState.NeedSetup(),
            isNetworkAvailable = true,
        )
        assertTrue(needSetup.shouldRunService)
        assertEquals("待登录 QQ", needSetup.subtitle)

        assertFalse(
            KeepAlivePolicy.resolveStatus(
                keepAliveEnabled = true,
                hasValidConfig = true,
                manuallyDisconnected = true,
                sessionState = BridgeSessionState.Connected(account),
            ).shouldRunService,
        )
        assertFalse(
            KeepAlivePolicy.resolveStatus(
                keepAliveEnabled = true,
                hasValidConfig = true,
                manuallyDisconnected = false,
                sessionState = BridgeSessionState.AuthFailed("bad key"),
            ).shouldRunService,
        )
        assertFalse(
            KeepAlivePolicy.resolveStatus(
                keepAliveEnabled = false,
                hasValidConfig = true,
                manuallyDisconnected = false,
                sessionState = BridgeSessionState.Connected(account),
            ).shouldRunService,
        )
        assertFalse(
            KeepAlivePolicy.resolveStatus(
                keepAliveEnabled = true,
                hasValidConfig = false,
                manuallyDisconnected = false,
                sessionState = BridgeSessionState.Disconnected,
            ).shouldRunService,
        )
    }

    @Test
    fun notificationPolicyRespectsMasterSwitchForegroundOtherRoomAndMentionChannel() {
        val mutedGroupWithStaleMe = Room(
            roomId = -1L,
            roomName = "免打扰群",
            priority = 1,
            notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
            mention = MentionType.ME,
        )
        val assistantGroup = Room(
            roomId = -3L,
            roomName = "群助手群",
            priority = 1,
            notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
        )
        val blockedGroup = Room(
            roomId = -4L,
            roomName = "屏蔽群",
            priority = 1,
            notifyMode = RoomNotifyMode.BLOCK,
        )
        val normalGroup = Room(
            roomId = -2L,
            roomName = "正常提醒群",
            priority = 3,
            notifyMode = RoomNotifyMode.NOTIFY,
        )
        val dmNotify = Room(
            roomId = 1001L,
            roomName = "好友A",
            priority = 4,
            notifyMode = RoomNotifyMode.NOTIFY,
        )
        val dmMuted = Room(
            roomId = 1002L,
            roomName = "好友B",
            priority = 1,
            notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
        )
        val msg = Message(
            id = "m1",
            roomId = -2L,
            senderId = 123L,
            username = "Alice",
            content = "hello",
            timestamp = "12:00",
            time = 1000L,
        )

        val disabledPrefs = AppPreferencesState(notificationsEnabled = false)
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = normalGroup,
                message = msg,
                prefs = disabledPrefs,
                isForegroundViewingRoom = false,
                messageMention = MentionType.ME,
            ),
        )

        val suppressForegroundOther = AppPreferencesState(
            notificationsEnabled = true,
            notifyWhenAppForegroundOtherRoom = false,
        )
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = normalGroup,
                message = msg,
                prefs = suppressForegroundOther,
                isForegroundViewingRoom = false,
                isAppForeground = true,
            ),
        )
        assertTrue(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = normalGroup,
                message = msg,
                prefs = suppressForegroundOther,
                isForegroundViewingRoom = false,
                isAppForeground = false,
            ),
        )

        // Explicit messageMention=NONE prevents stale room.mention=ME from triggering false mention alert
        val normalPrefs = AppPreferencesState(notificationsEnabled = true, disableAtAll = true)
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = mutedGroupWithStaleMe,
                message = msg.copy(roomId = -1L),
                prefs = normalPrefs,
                isForegroundViewingRoom = false,
                messageMention = MentionType.NONE,
            ),
        )
        assertTrue(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = mutedGroupWithStaleMe,
                message = msg.copy(roomId = -1L),
                prefs = normalPrefs,
                isForegroundViewingRoom = false,
                messageMention = MentionType.ME,
            ),
        )
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = assistantGroup,
                message = msg.copy(roomId = -3L),
                prefs = normalPrefs,
                isForegroundViewingRoom = false,
                messageMention = MentionType.NONE,
            ),
        )
        assertTrue(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = assistantGroup,
                message = msg.copy(roomId = -3L),
                prefs = normalPrefs,
                isForegroundViewingRoom = false,
                messageMention = MentionType.ME,
            ),
        )
        // Blocked group suppresses everything, including @me and @all
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = blockedGroup,
                message = msg.copy(roomId = -4L),
                prefs = normalPrefs.copy(disableAtAll = false),
                isForegroundViewingRoom = false,
                messageMention = MentionType.ME,
            ),
        )
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = blockedGroup,
                message = msg.copy(roomId = -4L),
                prefs = normalPrefs.copy(disableAtAll = false),
                isForegroundViewingRoom = false,
                messageMention = MentionType.ALL,
            ),
        )
        // Private chat DND
        assertTrue(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = dmNotify,
                message = msg.copy(roomId = 1001L),
                prefs = normalPrefs,
                isForegroundViewingRoom = false,
            ),
        )
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = dmMuted,
                message = msg.copy(roomId = 1002L),
                prefs = normalPrefs,
                isForegroundViewingRoom = false,
            ),
        )
        // Private chat quoted reply (bridge sets at=true) must NOT bypass private chat DND
        assertFalse(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                room = dmMuted,
                message = msg.copy(roomId = 1002L, mention = MentionType.ME),
                prefs = normalPrefs,
                isForegroundViewingRoom = false,
                messageMention = MentionType.ME,
            ),
        )

        assertEquals(
            BridgeNotificationManager.CHANNEL_MENTIONS,
            BridgeNotificationManager.selectChannelId(MentionType.ME, disableAtAll = true),
        )
        assertEquals(
            BridgeNotificationManager.CHANNEL_MENTIONS,
            BridgeNotificationManager.selectChannelId(MentionType.ALL, disableAtAll = false),
        )
        assertEquals(
            BridgeNotificationManager.CHANNEL_MESSAGES,
            BridgeNotificationManager.selectChannelId(MentionType.ALL, disableAtAll = true),
        )
        assertEquals(
            BridgeNotificationManager.CHANNEL_MESSAGES,
            BridgeNotificationManager.selectChannelId(MentionType.NONE, disableAtAll = false),
        )
    }

    @Test
    fun conversationBufferCapsDedupesAndRemovesRecalledMessages() {
        val buffer = NotificationConversationBuffer(maxMessagesPerRoom = 8)
        for (i in 1..10) {
            buffer.append(
                NotifiedMessageEntry(
                    messageId = "msg-$i",
                    roomId = -10L,
                    senderId = 100L + i,
                    senderName = "User$i",
                    text = "body-$i",
                    timestampMs = i * 1000L,
                ),
            )
        }
        val roomMsgs = buffer.messagesFor(-10L)
        assertEquals(8, roomMsgs.size)
        assertEquals("msg-3", roomMsgs.first().messageId)
        assertEquals("msg-10", roomMsgs.last().messageId)

        // Dedupe by messageId replaces in place without growing size
        buffer.append(
            NotifiedMessageEntry(
                messageId = "msg-10",
                roomId = -10L,
                senderId = 110L,
                senderName = "User10",
                text = "edited-10",
                timestampMs = 10_500L,
            ),
        )
        assertEquals(8, buffer.messagesFor(-10L).size)
        assertEquals("edited-10", buffer.messagesFor(-10L).last().text)

        // Second room for summary tracking
        buffer.append(
            NotifiedMessageEntry(
                messageId = "dm-1",
                roomId = 200L,
                senderId = 200L,
                senderName = "Bob",
                text = "ping",
                timestampMs = 20_000L,
            ),
        )
        assertEquals(setOf(-10L, 200L), buffer.activeRoomIds())

        // Recall message removes it and cleans empty room
        val affected = buffer.removeMessage("dm-1")
        assertEquals(setOf(200L), affected)
        assertTrue(buffer.messagesFor(200L).isEmpty())
        assertEquals(setOf(-10L), buffer.activeRoomIds())

        buffer.clearRoom(-10L)
        assertTrue(buffer.activeRoomIds().isEmpty())
    }

    @Test
    fun bridgeJsonMapperParsesNotifyEventAndMessageMentions() {
        val notifyMeJson = JSONObject(
            """
            {
              "priority": 2,
              "roomId": -8888,
              "at": true,
              "isSelfMsg": false,
              "image": "/assets/pic.png",
              "data": {
                "title": "开发群",
                "body": "Alice: @你 看一下"
              }
            }
            """.trimIndent(),
        )
        val parsedMe = BridgeJsonMapper.parseNotifyEvent(notifyMeJson, "http://10.0.0.2:6789/")
        assertNotNull(parsedMe)
        assertEquals(-8888L, parsedMe!!.roomId)
        assertEquals(2, parsedMe.priority)
        assertEquals(MentionType.ME, parsedMe.mention)
        assertFalse(parsedMe.isSelfMsg)
        assertEquals("开发群", parsedMe.title)
        assertEquals("Alice: @你 看一下", parsedMe.body)
        assertEquals("http://10.0.0.2:6789/assets/pic.png", parsedMe.imageUrl)

        val notifyAllJson = JSONObject("""{"roomId": -99, "at": "all", "priority": 9, "notifyMode": 2, "data": {"title": "G", "body": "B"}}""")
        val parsedAll = BridgeJsonMapper.parseNotifyEvent(notifyAllJson, "http://10.0.0.2:6789")
        assertEquals(MentionType.ALL, parsedAll!!.mention)
        assertEquals(5, parsedAll.priority)
        assertEquals(RoomNotifyMode.GROUP_ASSISTANT, parsedAll.notifyMode)

        val invalidNotify = JSONObject("""{"priority": 3}""")
        assertNull(BridgeJsonMapper.parseNotifyEvent(invalidNotify, "http://10.0.0.2:6789"))

        val msgMe = BridgeJsonMapper.parseMessage(
            JSONObject("""{"_id": "1", "senderId": 42, "username": "Alice", "content": "hi", "at": true}"""),
            fallbackRoomId = -10L,
            selfUin = 100L,
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        assertEquals(MentionType.ME, msgMe.mention)

        val msgAll = BridgeJsonMapper.parseMessage(
            JSONObject("""{"_id": "2", "senderId": 42, "username": "Alice", "content": "hi", "at": "all"}"""),
            fallbackRoomId = -10L,
            selfUin = 100L,
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        assertEquals(MentionType.ALL, msgAll.mention)

        val msgNone = BridgeJsonMapper.parseMessage(
            JSONObject("""{"_id": "3", "senderId": 42, "username": "Alice", "content": "hi", "at": false}"""),
            fallbackRoomId = -10L,
            selfUin = 100L,
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        assertEquals(MentionType.NONE, msgNone.mention)
    }

    @Test
    fun appStoreBackgroundRoomUpdateDoesNotAutoClearUnreadUntilForeground() {
        val store = AppStore()
        val roomId = -98241021L
        store.seedStateForTest(
            rooms = listOf(
                Room(roomId = roomId, roomName = "测试群", unreadCount = 1),
            ),
        )

        store.setAppInForeground(true)
        store.openRoom(roomId)
        assertEquals(roomId, store.selectedRoomId)
        assertEquals(0, store.rooms.first { it.roomId == roomId }.unreadCount)

        // Move app to background while the room remains selected
        store.setAppInForeground(false)
        val existingRoom = store.rooms.first { it.roomId == roomId }
        store.applyRoomUpdate(
            existingRoom.copy(unreadCount = 3, mention = MentionType.ME, atMessageId = "msg-unread-1"),
            markRead = true,
        )

        val roomInBg = store.rooms.first { it.roomId == roomId }
        assertEquals(3, roomInBg.unreadCount)
        assertEquals(MentionType.ME, roomInBg.mention)

        // Returning to foreground marks the currently open room as read
        store.setAppInForeground(true)
        val roomInFg = store.rooms.first { it.roomId == roomId }
        assertEquals(0, roomInFg.unreadCount)
        assertEquals(MentionType.NONE, roomInFg.mention)

        // Foreground update while viewing the room clears unread immediately
        store.applyRoomUpdate(
            roomInFg.copy(unreadCount = 1, mention = MentionType.ALL),
            markRead = true,
        )
        val roomAfterFgUpdate = store.rooms.first { it.roomId == roomId }
        assertEquals(0, roomAfterFgUpdate.unreadCount)
        assertEquals(MentionType.NONE, roomAfterFgUpdate.mention)
    }

    @Test
    fun notificationIdsDoNotCollideAcrossRoomSignsAndCategories() {
        // Previously (-N).toInt() xor (N ushr 32) collided on negative/positive room IDs; verify disjoint mixing
        assertFalse(
            BridgeNotificationManager.notificationIdForRoom(-100L) ==
                BridgeNotificationManager.notificationIdForRoom(99L),
        )
        val negativeIds = (-500L..-1L).map { BridgeNotificationManager.notificationIdForRoom(it) }.toSet()
        val positiveIds = (1L..500L).map { BridgeNotificationManager.notificationIdForRoom(it) }.toSet()
        assertTrue(negativeIds.intersect(positiveIds).isEmpty())

        val roomNotifId = BridgeNotificationManager.notificationIdForRoom(-1001L)
        val systemReqId = BridgeNotificationManager.systemRequestNotificationId("flag-1")
        val serverAlertId = BridgeNotificationManager.serverAlertNotificationId("alert", "body")
        val replyFailedId = BridgeNotificationManager.replyFailedNotificationIdForRoom(-1001L)

        val allIds = setOf(roomNotifId, systemReqId, serverAlertId, replyFailedId)
        assertEquals(4, allIds.size)
        assertTrue(roomNotifId in 100_000 until 300_000)
        assertTrue(systemReqId in 300_000 until 400_000)
        assertTrue(serverAlertId in 400_000 until 500_000)
        assertTrue(replyFailedId in 500_000 until 600_000)
    }

    @Test
    fun notificationBodyAppliesBlockedWordsAndPangu() {
        val msg = Message(
            id = "m-body",
            roomId = 1001L,
            senderId = 1001L,
            username = "Alice",
            content = "今天Kotlin可惜真好用",
            timestamp = "12:00",
            time = 1000L,
        )
        assertEquals(
            "今天 Kotlin 真好用",
            BridgeNotificationManager.buildNotificationBody(
                message = msg,
                textOptions = im.yunluo7.hikaria.protocol.ChatTextDisplayOptions(
                    panguEnabled = true,
                    blockedWords = listOf("可惜"),
                ),
            ),
        )
    }
}
