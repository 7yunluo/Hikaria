// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.ChatDraft
import im.yunluo7.hikaria.data.ChatDraftCodec
import im.yunluo7.hikaria.data.DraftReplyRef
import im.yunluo7.hikaria.data.LocalDraftRecord
import im.yunluo7.hikaria.data.RecentlyClearedDraft
import im.yunluo7.hikaria.data.formatDraftRoomPreviewBody
import im.yunluo7.hikaria.data.reconcileDraftSync
import im.yunluo7.hikaria.data.shouldSuppressPostSendImeEcho
import im.yunluo7.hikaria.data.shouldSuppressStaleRemoteDraftAfterSend
import im.yunluo7.hikaria.model.AtMention
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DraftSyncEngineTest {

    @Test
    fun localDraftCodecRoundTripsRichDraftsAndTombstones() {
        val records = mapOf(
            -10001L to LocalDraftRecord(
                roomId = -10001L,
                text = "@张三 明天见",
                replyTo = DraftReplyRef(
                    messageId = "msg-42",
                    content = "什么时候出发",
                    senderId = 20002L,
                    username = "张三",
                ),
                atMentions = listOf(
                    AtMention(userId = 20002L, text = "@张三", isAll = false),
                    AtMention(userId = 30003L, text = "@已删除", isAll = false),
                ),
                updatedAt = 1_700_000_000_000L,
                deleted = false,
                dirty = true,
                syncedBridgeKey = "https://bridge.example.com",
            ),
            888L to LocalDraftRecord(
                roomId = 888L,
                text = "",
                replyTo = DraftReplyRef(messageId = "dm-7", content = "你好", senderId = 888L, username = "好友"),
                updatedAt = 1_700_000_005_000L,
                deleted = false,
                dirty = false,
                syncedBridgeKey = "https://bridge.example.com",
            ),
            999L to LocalDraftRecord(
                roomId = 999L,
                text = "",
                updatedAt = 1_700_000_010_000L,
                deleted = true,
                dirty = true,
                syncedBridgeKey = "https://bridge.example.com",
            ),
            1000L to LocalDraftRecord(
                roomId = 1000L,
                text = "",
                updatedAt = 1_700_000_010_000L,
                deleted = true,
                dirty = false,
                syncedBridgeKey = "https://bridge.example.com",
            ),
        )

        val encoded = ChatDraftCodec.encodeLocalRecords(records, nowMs = 1_700_000_020_000L)
        val decoded = ChatDraftCodec.decodeLocalRecords(encoded)

        assertEquals(3, decoded.size)
        val group = decoded[-10001L]
        assertNotNull(group)
        assertEquals("@张三 明天见", group.text)
        assertEquals("msg-42", group.replyTo?.messageId)
        assertEquals(listOf(AtMention(userId = 20002L, text = "@张三", isAll = false)), group.atMentions)
        assertTrue(group.dirty)

        val dm = decoded[888L]
        assertNotNull(dm)
        assertEquals("", dm.text)
        assertEquals("dm-7", dm.replyTo?.messageId)
        assertTrue(dm.isActive)

        val dirtyTombstone = decoded[999L]
        assertNotNull(dirtyTombstone)
        assertTrue(dirtyTombstone.deleted)
        assertTrue(dirtyTombstone.dirty)

        assertNull(decoded[1000L])
        assertEquals(mapOf(-10001L to "@张三 明天见"), ChatDraftCodec.toPlainDraftTextMap(decoded))
    }

    @Test
    fun legacyMigrationAndPreviewFormattingWork() {
        val migrated = ChatDraftCodec.migrateLegacyDrafts(mapOf(-500L to "群草稿", 42L to "私聊草稿"))
        assertEquals(2, migrated.size)
        assertEquals(0L, migrated[-500L]?.updatedAt)
        assertEquals("", migrated[-500L]?.syncedBridgeKey)
        assertFalse(migrated[-500L]!!.dirty)

        assertEquals("群草稿", formatDraftRoomPreviewBody(migrated[-500L]))
        assertEquals(
            "回复 小明",
            formatDraftRoomPreviewBody(
                LocalDraftRecord(
                    roomId = 42L,
                    text = "",
                    replyTo = DraftReplyRef(messageId = "m1", username = "小明"),
                ),
            ),
        )
        assertNull(formatDraftRoomPreviewBody(LocalDraftRecord(roomId = 42L, text = "   ")))
    }

    @Test
    fun bridgeWirePayloadsParseSnapshotAndUpdateEvents() {
        val draft = ChatDraft(
            roomId = -200L,
            text = "@全体成员 集合",
            replyTo = DraftReplyRef(messageId = "m9", content = "通知", senderId = 11L, username = "群主"),
            atMentions = listOf(AtMention(userId = null, text = "@全体成员", isAll = true)),
            updatedAt = 123456789L,
            deleted = false,
        )
        val pushJson = ChatDraftCodec.encodePushPayload(draft, force = true)
        assertTrue(pushJson.getBoolean("force"))
        assertEquals(-200L, pushJson.getLong("roomId"))

        val parsed = ChatDraftCodec.parseChatDraft(pushJson)
        assertEquals(draft, parsed)

        val updateEvent = ChatDraftCodec.parseUpdateEvent(
            JSONObject()
                .put("revision", 7L)
                .put("record", pushJson),
        )
        assertNotNull(updateEvent)
        assertFalse(updateEvent.clearedAll)
        assertEquals(7L, updateEvent.revision)
        assertEquals(draft, updateEvent.record)

        val clearEvent = ChatDraftCodec.parseUpdateEvent(
            JSONObject()
                .put("revision", 8L)
                .put("clearedAll", true)
                .put("updatedAt", 999999L),
        )
        assertNotNull(clearEvent)
        assertTrue(clearEvent.clearedAll)
        assertEquals(8L, clearEvent.revision)
        assertEquals(999999L, clearEvent.updatedAt)
    }

    @Test
    fun reconcileHandlesFirstSyncOfflineEditsTombstonesAndBridgeSwitch() {
        val bridgeUrl = "https://bridge.example.com/"
        val local = mapOf(
            // 1. 首次开启同步的本地已有草稿（远端无记录）-> 上传到远端
            101L to LocalDraftRecord(roomId = 101L, text = "本地已有", updatedAt = 100L, dirty = false, syncedBridgeKey = ""),
            // 2. 曾同步到当前 Bridge、无本地修改，但远端已发送/清空（墓碑）-> 删除本地
            102L to LocalDraftRecord(
                roomId = 102L,
                text = "已同步旧草稿",
                updatedAt = 200L,
                dirty = false,
                syncedBridgeKey = "https://bridge.example.com",
            ),
            // 3. 离线修改晚于远端 -> 上传本地
            103L to LocalDraftRecord(
                roomId = 103L,
                text = "离线新版",
                updatedAt = 500L,
                dirty = true,
                syncedBridgeKey = "https://bridge.example.com",
            ),
            // 4. 离线修改早于远端 -> 覆盖为远端
            104L to LocalDraftRecord(
                roomId = 104L,
                text = "离线旧版",
                updatedAt = 300L,
                dirty = true,
                syncedBridgeKey = "https://bridge.example.com",
            ),
            // 5. 离线清空草稿晚于远端 -> 上传墓碑清空远端
            105L to LocalDraftRecord(
                roomId = 105L,
                text = "",
                updatedAt = 700L,
                deleted = true,
                dirty = true,
                syncedBridgeKey = "https://bridge.example.com",
            ),
            // 6. 曾同步到另一台 Bridge 的草稿，切到新 Bridge（远端为空）-> 上传而非误删
            106L to LocalDraftRecord(
                roomId = 106L,
                text = "旧 Bridge 草稿",
                updatedAt = 250L,
                dirty = false,
                syncedBridgeKey = "https://other.example.com",
            ),
        )
        val remote = listOf(
            // 102 被其他设备清空
            ChatDraft(roomId = 102L, text = "", updatedAt = 400L, deleted = true),
            // 103 远端版本较旧
            ChatDraft(roomId = 103L, text = "远端旧版", updatedAt = 400L, deleted = false),
            // 104 远端版本更新
            ChatDraft(roomId = 104L, text = "远端新版", updatedAt = 600L, deleted = false),
            // 105 远端仍有旧草稿
            ChatDraft(roomId = 105L, text = "待清空远端草稿", updatedAt = 600L, deleted = false),
            // -200 其他设备新建的群聊草稿
            ChatDraft(roomId = -200L, text = "另一台设备的群草稿", updatedAt = 800L, deleted = false),
            // -201 远端墓碑（本地无此房间）-> 忽略
            ChatDraft(roomId = -201L, text = "", updatedAt = 800L, deleted = true),
        )

        val plan = reconcileDraftSync(local, remote, bridgeUrl)

        assertEquals(setOf(102L), plan.removeLocalRoomIds)
        assertEquals(setOf(104L, -200L), plan.applyLocal.keys)
        assertEquals("远端新版", plan.applyLocal[104L]?.text)
        assertEquals("另一台设备的群草稿", plan.applyLocal[-200L]?.text)
        assertEquals("https://bridge.example.com", plan.applyLocal[-200L]?.syncedBridgeKey)

        val uploadByRoom = plan.uploadToRemote.associateBy { it.roomId }
        assertEquals(setOf(101L, 103L, 105L, 106L), uploadByRoom.keys)
        assertEquals("本地已有", uploadByRoom[101L]?.text)
        assertEquals("离线新版", uploadByRoom[103L]?.text)
        assertTrue(uploadByRoom[105L]!!.deleted)
        assertEquals("旧 Bridge 草稿", uploadByRoom[106L]?.text)
    }

    @Test
    fun suppressesStaleRemoteDraftEchoRightAfterSend() {
        val cleared = RecentlyClearedDraft(
            text = "今晚吃什么",
            clearedAtMs = 10_000L,
            updatedAt = 10_000L,
        )

        // Exact same text echoed back shortly after send (even with slight server clock skew ahead)
        assertTrue(
            shouldSuppressStaleRemoteDraftAfterSend(
                recentlyCleared = cleared,
                remoteText = "今晚吃什么",
                remoteUpdatedAt = 10_300L,
                nowMs = 10_400L,
            ),
        )
        // Older remote draft timestamp within window is also dropped
        assertTrue(
            shouldSuppressStaleRemoteDraftAfterSend(
                recentlyCleared = cleared,
                remoteText = "今晚吃",
                remoteUpdatedAt = 9_800L,
                nowMs = 10_500L,
            ),
        )
        // Genuinely newer different draft from another device is allowed
        assertFalse(
            shouldSuppressStaleRemoteDraftAfterSend(
                recentlyCleared = cleared,
                remoteText = "另一台设备新输入的草稿",
                remoteUpdatedAt = 11_000L,
                nowMs = 11_200L,
            ),
        )
        // After suppression window expires, remote drafts apply normally
        assertFalse(
            shouldSuppressStaleRemoteDraftAfterSend(
                recentlyCleared = cleared,
                remoteText = "今晚吃什么",
                remoteUpdatedAt = 16_000L,
                nowMs = 16_000L,
            ),
        )
    }

    @Test
    fun suppressesImmediatePostSendImeGhostCommitButAllowsNormalTyping() {
        assertTrue(
            shouldSuppressPostSendImeEcho(
                lastSyncedText = "",
                candidateText = "明天见",
                lastSentText = "明天见",
                elapsedSinceSendMs = 80L,
            ),
        )
        assertFalse(
            shouldSuppressPostSendImeEcho(
                lastSyncedText = "",
                candidateText = "好的",
                lastSentText = "明天见",
                elapsedSinceSendMs = 80L,
            ),
        )
        assertFalse(
            shouldSuppressPostSendImeEcho(
                lastSyncedText = "",
                candidateText = "明天见",
                lastSentText = "明天见",
                elapsedSinceSendMs = 600L,
            ),
        )
        assertFalse(
            shouldSuppressPostSendImeEcho(
                lastSyncedText = "明",
                candidateText = "明天见",
                lastSentText = "明天见",
                elapsedSinceSendMs = 80L,
            ),
        )
    }
}
