// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.service.KeepAlivePolicy
import im.yunluo7.hikaria.service.NotificationConversationBuffer
import im.yunluo7.hikaria.service.NotifiedImageAttachment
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
        assertEquals("Bifröst 实时在线", connectedOnline.subtitle)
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
        assertEquals("正在连接 Bifröst…", connecting.subtitle)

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

    @Test
    fun conversationShortcutIdAndUriParsingHandleGroupsAndPrivateChats() {
        assertEquals("group_123456", BridgeNotificationManager.conversationShortcutId(-123456L))
        assertEquals("private_987654", BridgeNotificationManager.conversationShortcutId(987654L))

        assertEquals(-123456L, BridgeNotificationManager.parseRoomIdFromShortcutUri("hikaria://room/-123456"))
        assertEquals(987654L, BridgeNotificationManager.parseRoomIdFromShortcutUri("hikaria://room/987654?from=shortcut"))
        assertNull(BridgeNotificationManager.parseRoomIdFromShortcutUri("hikaria://room/0"))
        assertNull(BridgeNotificationManager.parseRoomIdFromShortcutUri("hikaria://system/abc"))
        assertNull(BridgeNotificationManager.parseRoomIdFromShortcutUri("https://example.com/room/123"))
        assertNull(BridgeNotificationManager.parseRoomIdFromShortcutUri(null))
    }

    @Test
    fun extractNotificationMessageContentSplitsCaptionAndImagesAndHandlesPlaceholders() {
        val singleImage = BridgeNotificationManager.extractNotificationMessageContent(
            Message(
                id = "m-img-1",
                roomId = -1L,
                senderId = 10L,
                username = "Alice",
                content = "[Image]",
                timestamp = "12:00",
                time = 1000L,
                files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/a.jpg")),
            ),
        )
        assertEquals("[图片]", singleImage.summaryText)
        assertEquals("", singleImage.captionText)
        assertEquals(1, singleImage.imageFiles.size)

        val sticker = BridgeNotificationManager.extractNotificationMessageContent(
            Message(
                id = "m-stk-1",
                roomId = -1L,
                senderId = 10L,
                username = "Alice",
                content = "[Sticker]",
                timestamp = "12:00",
                time = 1000L,
                files = listOf(MessageFile(type = "image/webp", url = "https://example.com/s.webp", isFace = true)),
            ),
        )
        assertEquals("[表情]", sticker.summaryText)
        assertEquals("", sticker.captionText)
        assertEquals(1, sticker.imageFiles.size)

        val multiImageWithCaption = BridgeNotificationManager.extractNotificationMessageContent(
            Message(
                id = "m-img-multi",
                roomId = -1L,
                senderId = 10L,
                username = "Alice",
                content = "看一下这几张图 [图片]",
                timestamp = "12:01",
                time = 2000L,
                files = listOf(
                    MessageFile(type = "image/png", url = "https://example.com/1.png"),
                    MessageFile(type = "image/png", url = "https://example.com/2.png"),
                    MessageFile(type = "image/png", url = "https://example.com/3.png"),
                    MessageFile(type = "image/png", url = "https://example.com/4.png"),
                ),
            ),
        )
        assertEquals("看一下这几张图 [图片] ×3", multiImageWithCaption.summaryText)
        assertEquals("看一下这几张图", multiImageWithCaption.captionText)
        assertEquals(3, multiImageWithCaption.imageFiles.size)

        val richCardWithCover = BridgeNotificationManager.extractNotificationMessageContent(
            Message(
                id = "m-card-1",
                roomId = -1L,
                senderId = 10L,
                username = "Alice",
                content = "[JSON]",
                code = """{"app":"com.tencent.structmsg","meta":{"news":{"title":"新闻标题","preview":"https://example.com/cover.jpg"}}}""",
                timestamp = "12:02",
                time = 3000L,
                files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/cover.jpg")),
            ),
        )
        assertTrue(richCardWithCover.imageFiles.isEmpty())
        assertTrue(richCardWithCover.summaryText.contains("新闻标题"))

        val voiceMsg = BridgeNotificationManager.extractNotificationMessageContent(
            Message(
                id = "m-voice-1",
                roomId = 100L,
                senderId = 100L,
                username = "Bob",
                content = "",
                timestamp = "12:03",
                time = 4000L,
                files = listOf(MessageFile(type = "audio/amr", url = "https://example.com/v.amr")),
            ),
        )
        assertEquals("[语音]", voiceMsg.summaryText)
        assertTrue(voiceMsg.imageFiles.isEmpty())

        val emptyMsg = BridgeNotificationManager.extractNotificationMessageContent(
            Message(
                id = "m-empty-1",
                roomId = 100L,
                senderId = 100L,
                username = "Bob",
                content = "",
                timestamp = "12:04",
                time = 5000L,
            ),
        )
        assertEquals("[新消息]", emptyMsg.summaryText)

        val customSummaryImage = BridgeNotificationManager.extractNotificationMessageContent(
            Message(
                id = "m-custom-sum",
                roomId = -1L,
                senderId = 10L,
                username = "Alice",
                content = "",
                timestamp = "12:05",
                time = 6000L,
                files = listOf(
                    MessageFile(
                        type = "image/jpeg",
                        url = "https://example.com/cat.jpg",
                        summary = "我是小猫",
                    ),
                ),
            ),
        )
        assertEquals("我是小猫", customSummaryImage.summaryText)
    }

    @Test
    fun sniffImageMimeTypeDetectsHeadersAndFallsBackSafely() {
        assertEquals(
            "image/jpeg",
            BridgeNotificationManager.sniffImageMimeType(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()), 4),
        )
        assertEquals(
            "image/png",
            BridgeNotificationManager.sniffImageMimeType(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A), 6),
        )
        assertEquals(
            "image/gif",
            BridgeNotificationManager.sniffImageMimeType("GIF89a".toByteArray(), 6),
        )
        assertEquals(
            "image/webp",
            BridgeNotificationManager.sniffImageMimeType("RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(), 12),
        )
        assertEquals(
            "image/bmp",
            BridgeNotificationManager.sniffImageMimeType("BM\u0000\u0000".toByteArray(), 4),
        )
        assertEquals(
            "image/avif",
            BridgeNotificationManager.sniffImageMimeType("\u0000\u0000\u0000\u0018ftypavif".toByteArray(), 12),
        )
        assertEquals(
            "image/heif",
            BridgeNotificationManager.sniffImageMimeType("\u0000\u0000\u0000\u0018ftypheic".toByteArray(), 12),
        )
        assertEquals(
            "image/png",
            BridgeNotificationManager.sniffImageMimeType(byteArrayOf(1, 2, 3), 3, "image/png; charset=utf-8"),
        )
        assertEquals(
            "image/jpeg",
            BridgeNotificationManager.sniffImageMimeType(byteArrayOf(1, 2, 3), 3, "application/octet-stream"),
        )
    }

    @Test
    fun buildSyntheticMessageFromBridgeEventPreservesImageUrl() {
        val withImage = BridgeNotificationManager.buildSyntheticMessageFromBridgeEvent(
            BridgeNotifyEvent(
                priority = 3,
                roomId = -55L,
                mention = MentionType.NONE,
                isSelfMsg = false,
                title = "测试群",
                body = "Alice: [图片]",
                imageUrl = "http://10.0.0.2:6789/assets/pic.png",
            ),
            nowMs = 123456L,
        )
        assertEquals("Alice", withImage.username)
        assertEquals("[图片]", withImage.content)
        assertEquals(1, withImage.files.size)
        assertEquals("http://10.0.0.2:6789/assets/pic.png", withImage.files.first().url)

        val withoutImage = BridgeNotificationManager.buildSyntheticMessageFromBridgeEvent(
            BridgeNotifyEvent(
                priority = 4,
                roomId = 88L,
                mention = MentionType.NONE,
                isSelfMsg = false,
                title = "Bob",
                body = "在吗",
                imageUrl = null,
            ),
            nowMs = 123456L,
        )
        assertEquals("Bob", withoutImage.username)
        assertEquals("在吗", withoutImage.content)
        assertTrue(withoutImage.files.isEmpty())
    }

    @Test
    fun conversationBufferUpdateMessageImagesUpdatesInPlaceAndRespectsRemovals() {
        val buffer = NotificationConversationBuffer(maxMessagesPerRoom = 8)
        buffer.append(
            NotifiedMessageEntry(
                messageId = "msg-img-1",
                roomId = -20L,
                senderId = 1001L,
                senderName = "Alice",
                text = "[图片]",
                timestampMs = 1000L,
            ),
        )
        val attachment = listOf(
            NotifiedImageAttachment(
                contentUri = "content://im.yunluo7.hikaria.fileprovider/media_cache/photos/a.jpg",
                mimeType = "image/jpeg",
                fallbackLabel = "[图片]",
            ),
        )
        assertTrue(buffer.updateMessageImages(-20L, "msg-img-1", attachment))
        assertEquals(attachment, buffer.messagesFor(-20L).single().images)
        assertFalse(buffer.updateMessageImages(-20L, "msg-img-1", attachment))
        assertFalse(buffer.updateMessageImages(-20L, "missing", attachment))

        buffer.removeMessage("msg-img-1")
        assertFalse(buffer.updateMessageImages(-20L, "msg-img-1", attachment))
    }
}
