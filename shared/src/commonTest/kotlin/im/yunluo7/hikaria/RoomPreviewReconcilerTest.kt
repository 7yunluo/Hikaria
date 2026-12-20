// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.RoomPreviewReconciler
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RoomPreviewReconcilerTest {
    @Test
    fun reconcilesRoomPreviewWhenMessagesHaveNewerEntry() {
        val room = Room(
            roomId = 10001L,
            roomName = "好友 A",
            utime = 1_700_000_000_000L,
            lastMessage = LastMessage(content = "旧消息", timestamp = "08:00", username = "好友 A", userId = 10001L),
        )
        val older = Message(
            id = "m1",
            roomId = 10001L,
            senderId = 10001L,
            username = "好友 A",
            content = "更早的消息",
            timestamp = "07:50:00",
            time = 1_699_999_400_000L,
        )
        val newer = Message(
            id = "m2",
            roomId = 10001L,
            senderId = 20002L,
            username = "我",
            content = "最新同步到的消息",
            timestamp = "09:15:30",
            time = 1_700_004_530_000L,
            isSelf = true,
        )
        val pending = Message(
            id = "pending-1",
            roomId = 10001L,
            senderId = 20002L,
            username = "我",
            content = "发送中",
            timestamp = "09:16:00",
            time = 1_700_004_560_000L,
            isSelf = true,
        )

        val updated = RoomPreviewReconciler.reconcileRoomWithMessages(room, listOf(older, newer, pending))
        assertEquals(1_700_004_530_000L, updated.utime)
        assertEquals("最新同步到的消息", updated.lastMessage.content)
        assertEquals("09:15", updated.lastMessage.timestamp)
        assertEquals("您", updated.lastMessage.username)
        assertEquals(20002L, updated.lastMessage.userId)
    }

    @Test
    fun keepsExistingRoomUnchangedWhenMessagesAreOlder() {
        val room = Room(
            roomId = -9001L,
            roomName = "测试群",
            utime = 1_700_005_000_000L,
            lastMessage = LastMessage(content = "当前最新", timestamp = "09:20", username = "群友", userId = 30003L),
        )
        val older = Message(
            id = "m-old",
            roomId = -9001L,
            senderId = 30003L,
            username = "群友",
            content = "历史记录",
            timestamp = "09:10:00",
            time = 1_700_004_000_000L,
        )
        val result = RoomPreviewReconciler.reconcileRoomWithMessages(room, listOf(older))
        assertSame(room, result)
    }

    @Test
    fun fillsBlankPreviewWithinSameSecondAndFormatsMediaFallback() {
        val room = Room(
            roomId = 10002L,
            roomName = "好友 B",
            utime = 1_700_000_000_500L,
            lastMessage = LastMessage(content = "", timestamp = "08:00"),
        )
        val imageMsg = Message(
            id = "m-img",
            roomId = 10002L,
            senderId = 10002L,
            username = "好友 B",
            content = "",
            timestamp = "08:00:00",
            time = 1_700_000_000_000L,
            files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/pic.jpg")),
        )
        val updated = RoomPreviewReconciler.reconcileRoomWithMessages(room, listOf(imageMsg))
        assertEquals("[图片]", updated.lastMessage.content)
        assertEquals(1_700_000_000_500L, updated.utime)
        assertEquals("08:00", updated.lastMessage.timestamp)
    }

    @Test
    fun doesNotLeakRecalledContentInRoomPreviewAndNormalizesSecondsTimestamp() {
        val recalled = Message(
            id = "m-del",
            roomId = -9001L,
            senderId = 30003L,
            username = "群友",
            content = "敏感原文内容",
            timestamp = "",
            time = 1_700_005_000L, // seconds epoch
            deleted = true,
        )
        assertEquals("群友 撤回了一条消息", RoomPreviewReconciler.formatMessagePreview(recalled))
        val shortTime = RoomPreviewReconciler.formatShortTimestamp(recalled)
        assertTrue(shortTime.matches(Regex("""^\d{2}:\d{2}$""")))
        assertEquals(
            RoomPreviewReconciler.formatShortTimestamp(recalled.copy(time = 1_700_005_000_000L)),
            shortTime,
        )
    }

    @Test
    fun parsesHistoryProgressAndAckPayloads() {
        val syncJson = JSONObject(
            """
            {
              "active": true,
              "phase": "syncing",
              "reason": "reconnect",
              "completedRooms": 3,
              "totalRooms": 12,
              "syncedMessages": 42,
              "updatedRooms": 4,
              "currentRoomId": -12345,
              "currentRoomName": "测试群"
            }
            """.trimIndent(),
        )
        val sync = BridgeJsonMapper.parseHistorySyncProgress(syncJson)
        assertTrue(sync.active)
        assertEquals("syncing", sync.phase)
        assertEquals("reconnect", sync.reason)
        assertEquals(3, sync.completedRooms)
        assertEquals(12, sync.totalRooms)
        assertEquals(42, sync.syncedMessages)
        assertEquals(4, sync.updatedRooms)
        assertEquals(-12345L, sync.currentRoomId)
        assertEquals("测试群", sync.currentRoomName)

        val roomJson = JSONObject(
            """
            {
              "roomId": 8888,
              "roomName": "好友",
              "active": false,
              "phase": "stopped",
              "fetchedCount": 20,
              "scannedCount": 40,
              "pages": 2
            }
            """.trimIndent(),
        )
        val roomProgress = BridgeJsonMapper.parseRoomHistoryFetchProgress(roomJson)
        assertFalse(roomProgress.active)
        assertEquals(8888L, roomProgress.roomId)
        assertEquals("stopped", roomProgress.phase)
        assertEquals(20, roomProgress.fetchedCount)
        assertEquals(40, roomProgress.scannedCount)
        assertEquals(2, roomProgress.pages)

        val syncAck = BridgeJsonMapper.parseHistorySyncAck(
            JSONObject("""{"ok":true,"totalRooms":5,"updatedRooms":2,"syncedMessages":19,"joinedExisting":true,"stopped":true}"""),
        )
        assertTrue(syncAck.ok)
        assertTrue(syncAck.joinedExisting)
        assertTrue(syncAck.stopped)
        assertEquals(19, syncAck.syncedMessages)

        val roomAck = BridgeJsonMapper.parseRoomHistoryFetchAck(
            JSONObject("""{"ok":false,"roomId":-100,"fetchedCount":0,"scannedCount":0,"stopped":false,"error":"offline"}"""),
        )
        assertFalse(roomAck.ok)
        assertEquals(-100L, roomAck.roomId)
        assertEquals("offline", roomAck.error)
    }
}
