// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperPresets
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.ComposerDraftResult
import im.yunluo7.hikaria.data.LocalCacheCodec
import im.yunluo7.hikaria.data.LocalStickerLibrary
import im.yunluo7.hikaria.data.handleComposerDraftChange
import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageButton
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.service.BridgeForegroundService
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.service.KeepAliveStatus
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class AndroidDataPerfTest {

    @Test
    fun appStoreRoomLookupAndMemoizedQueriesMaintainIdentityAndInvalidateCorrectly() {
        val store = AppStore()
        val roomCount = 500
        val rooms = (1..roomCount).map { idx ->
            val isGroup = idx % 2 == 0
            val roomId = if (isGroup) -100_000L - idx else 100_000L + idx
            Room(
                roomId = roomId,
                roomName = if (isGroup) "群聊 $idx" else "好友 $idx",
                index = if (idx <= 5) 1 else 0,
                unreadCount = if (idx % 10 == 0) 2 else 0,
                priority = if (idx % 20 == 0) 1 else 4,
                notifyMode = when {
                    isGroup && idx % 20 == 0 -> RoomNotifyMode.GROUP_ASSISTANT
                    else -> RoomNotifyMode.NOTIFY
                },
                utime = 1_795_000_000_000L + idx * 1_000L,
                lastMessage = LastMessage("消息 $idx", "12:00", "用户 $idx", 10_000L + idx),
            )
        }
        val groupRoomIds = rooms.take(40).map { it.roomId }
        val chatGroups = listOf(ChatGroup(name = "开发分组", index = 0, rooms = groupRoomIds))
        store.seedStateForTest(
            rooms = rooms,
            chatGroups = chatGroups,
            lastKnownAccount = OnlineAccountInfo(uin = 123456L, nick = "测试号"),
        )

        // O(1) roomById accuracy across all 500 rooms
        for (room in rooms) {
            assertSame(room, store.roomById(room.roomId))
        }
        assertNull(store.roomById(9_999_999L))

        // Memoized filteredRooms returns exact same instance on repeated reads
        val filtered1 = store.filteredRooms()
        val filtered2 = store.filteredRooms()
        assertSame(filtered1, filtered2)
        assertEquals(filtered1.firstOrNull()?.roomId, store.firstFilteredRoomId())

        // Memoized groupAssistantRooms returns exact same instance on repeated reads
        val assistants1 = store.groupAssistantRooms()
        val assistants2 = store.groupAssistantRooms()
        assertSame(assistants1, assistants2)
        assertTrue(assistants1.isNotEmpty())

        // Memoized unread counts（默认不统计免打扰/群助手会话）
        val expectedUnread = rooms.sumOf { room ->
            if (room.isCountedAsUnreadIn(
                    mode = store.effectiveNotificationMode,
                    notifyPriority = store.prefsState.notifyPriority,
                    disableAtAll = store.prefsState.disableAtAll,
                    includeMutedInUnread = store.prefsState.includeMutedInUnread,
                    requireUnreadCount = true,
                )
            ) {
                room.unreadCount
            } else {
                0
            }
        }
        assertEquals(expectedUnread, store.totalUnreadCount())
        assertEquals(store.totalUnreadCount(), store.totalUnreadCount())
        val initialSessions = store.notifyUnreadSessionCount()
        assertTrue(initialSessions > 0)

        // ChatGroup filter uses O(1) HashSet membership and caches result
        store.selectFilter("开发分组")
        val groupFiltered1 = store.filteredRooms()
        val groupFiltered2 = store.filteredRooms()
        assertSame(groupFiltered1, groupFiltered2)
        assertNotSame(filtered1, groupFiltered1)
        assertTrue(groupFiltered1.all { it.roomId in groupRoomIds })
        store.selectFilter("全部")

        // Mutation invalidates memoized caches properly
        val unreadRoom = rooms.first { it.unreadCount > 0 && it.effectiveNotifyMode == RoomNotifyMode.NOTIFY }
        store.markRoomRead(unreadRoom.roomId)
        assertEquals(0, store.roomById(unreadRoom.roomId)?.unreadCount)
        assertEquals(expectedUnread - unreadRoom.unreadCount, store.totalUnreadCount())
        val filteredAfterRead = store.filteredRooms()
        assertNotSame(filtered1, filteredAfterRead)

        // Benchmark 2,000 O(1) lookups + 200 memoized filteredRooms calls
        val startNs = System.nanoTime()
        repeat(2_000) { i ->
            store.roomById(rooms[i % roomCount].roomId)
        }
        repeat(200) {
            store.filteredRooms()
            store.totalUnreadCount()
            store.groupAssistantRooms()
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        println("AndroidDataPerfTest: 500 rooms (2000 lookups + 200 memoized queries) in %.2f ms".format(elapsedMs))
        store.close()
    }

    @Test
    fun appStoreNoOpGuardsAndSingleMessageMutationsAvoidRedundantStateWrites() {
        val store = AppStore()
        val roomId = -888_001L
        val messages = (1..300).map { i ->
            Message(
                id = "msg-$i",
                roomId = roomId,
                senderId = if (i == 150) 123456L else 9000L + i,
                username = "User $i",
                content = "Message content #$i",
                timestamp = "12:00",
                time = 1_795_000_000_000L + i * 100L,
                isSelf = i == 150,
                files = if (i == 150) {
                    listOf(MessageFile(type = "image/png", url = "https://example.com/150.png", fid = "fid-150"))
                } else {
                    emptyList()
                },
            )
        }
        val room = Room(
            roomId = roomId,
            roomName = "测试大群",
            utime = messages.last().time,
            lastMessage = LastMessage("Message content #300", "12:00", "User 300", 9300L),
        )
        store.seedStateForTest(
            rooms = listOf(room),
            messagesByRoom = mapOf(roomId to messages),
            lastKnownAccount = OnlineAccountInfo(uin = 123456L, nick = "Self"),
        )

        // Draft no-op guards
        val emptyDraftsRef = store.draftByRoom
        store.updateDraft(roomId, "")
        assertSame(emptyDraftsRef, store.draftByRoom)
        store.updateDraft(roomId, "draft text")
        val setDraftsRef = store.draftByRoom
        store.updateDraft(roomId, "draft text")
        assertSame(setDraftsRef, store.draftByRoom)

        // Identical room update no-op guard
        val roomsRef = store.rooms
        store.applyRoomUpdate(room, markRead = false)
        assertSame(roomsRef, store.rooms)

        // No-op recall on non-existent message preserves list reference
        val listBefore = store.messagesFor(roomId)
        store.recallMessage(roomId, "non-existent-id")
        assertSame(listBefore, store.messagesFor(roomId))

        // O(1) reaction toggle + markMessageFileAsSticker + recall on message #150
        store.toggleReaction(roomId, "msg-150", "👍")
        val afterReaction = store.messagesFor(roomId)[149]
        assertEquals(1, afterReaction.reactions.size)
        assertTrue(afterReaction.reactions[0].isClicked)

        val targetFile = afterReaction.files.first()
        store.markMessageFileAsSticker(roomId, afterReaction, targetFile, decodedWidth = 240, decodedHeight = 240)
        val afterSticker = store.messagesFor(roomId)[149]
        assertTrue(afterSticker.files.first().isFace)
        assertEquals(240, afterSticker.files.first().width)

        store.recallMessage(roomId, "msg-150")
        assertEquals(300, store.messagesFor(roomId).size)
        val recallNotice = store.messagesFor(roomId)[149]
        assertTrue(recallNotice.id.startsWith("recall-"))
        assertTrue(recallNotice.system)
        assertFalse(recallNotice.deleted)
        assertEquals("你撤回了一条消息", recallNotice.content)
        assertTrue(recallNotice.files.isEmpty())
        assertTrue(recallNotice.reactions.isEmpty())
        assertTrue(store.messagesFor(roomId).none { it.id == "msg-150" })
        assertEquals("msg-150", store.reEditableRecalledMessageFor(recallNotice.id)?.id)

        // Removing latest message updates room preview to previous message
        store.applyRemoveMessages(roomId, listOf("msg-300"))
        assertEquals(299, store.messagesFor(roomId).size)
        assertEquals("Message content #299", store.roomById(roomId)?.lastMessage?.content)
        store.close()
    }

    @Test
    fun localCacheCodecCompactEncodingRoundTripsAndDecodesLegacyPayload() {
        val minimal = Message(
            id = "m-min-1",
            roomId = 10001L,
            senderId = 10001L,
            username = "Alice",
            content = "Hello compact cache",
            timestamp = "09:15",
            time = 1_795_000_000_000L,
        )
        val minimalJson = LocalCacheCodec.encodeMessage(minimal)
        val minimalObj = JSONObject(minimalJson)
        // Default false booleans and empty arrays are omitted
        assertFalse(minimalObj.has("isSelf"))
        assertFalse(minimalObj.has("deleted"))
        assertFalse(minimalObj.has("system"))
        assertFalse(minimalObj.has("isMarkdown"))
        assertFalse(minimalObj.has("files"))
        assertFalse(minimalObj.has("reactions"))
        assertFalse(minimalObj.has("buttons"))

        val decodedMinimal = LocalCacheCodec.decodeMessage(minimalJson)
        assertEquals(minimal, decodedMinimal)

        val rich = Message(
            id = "m-rich-1",
            roomId = -20002L,
            senderId = 10002L,
            username = "Bob",
            content = "**Bold** reply",
            timestamp = "09:16",
            time = 1_795_000_060_000L,
            isSelf = true,
            isMarkdown = true,
            title = "管理员",
            role = "admin",
            recallInfo = "Bob 撤回了一条消息",
            sendStatus = SendStatus.SENT,
            mention = MentionType.ME,
            files = listOf(
                MessageFile(
                    fid = "f-1",
                    type = "image/webp",
                    url = "https://example.com/sticker.webp",
                    size = 4096L,
                    name = "sticker.webp",
                    width = 320,
                    height = 320,
                    isFace = true,
                    picSubType = 1,
                    summary = "[动画表情]",
                ),
            ),
            reactions = listOf(MessageReaction(id = "76", type = 1, emoji = "👍", count = 3, isClicked = true)),
            replyTo = ReplyPreview(
                messageId = "m-min-1",
                username = "Alice",
                content = "Hello compact cache",
                senderId = 10001L,
            ),
            buttonRows = listOf(listOf(MessageButton(label = "Click", visitedLabel = "Clicked", url = "https://example.com"))),
        )
        val decodedRich = LocalCacheCodec.decodeMessage(LocalCacheCodec.encodeMessage(rich))
        assertEquals(rich, decodedRich)

        // Legacy JSON with explicit defaults, stringified numbers, and JSONObject.NULL
        val legacyJson = """
            {
              "id": "legacy-1",
              "roomId": "10001",
              "senderId": 10001,
              "username": "LegacyUser",
              "content": "legacy text",
              "timestamp": "08:00",
              "time": "1795000000000",
              "isSelf": false,
              "deleted": false,
              "system": false,
              "code": null,
              "files": [
                {"type": "image/jpeg", "url": "https://example.com/a.jpg", "width": "800", "height": null, "isFace": "false"}
              ],
              "reactions": []
            }
        """.trimIndent()
        val decodedLegacy = LocalCacheCodec.decodeMessage(legacyJson)
        assertEquals("legacy-1", decodedLegacy?.id)
        assertEquals(10001L, decodedLegacy?.roomId)
        assertEquals(800, decodedLegacy?.files?.firstOrNull()?.width)
        assertNull(decodedLegacy?.files?.firstOrNull()?.height)
        assertEquals(false, decodedLegacy?.files?.firstOrNull()?.isFace)

        // Throughput benchmark: 1,000 encode + decode cycles
        val startNs = System.nanoTime()
        repeat(1_000) {
            val encoded = LocalCacheCodec.encodeMessage(rich)
            LocalCacheCodec.decodeMessage(encoded)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        println("AndroidDataPerfTest: LocalCacheCodec 1000 rich encode+decode in %.2f ms".format(elapsedMs))
    }

    @Test
    fun localStickerLibraryCachesPacksAcrossStateMutationsAndInvalidatesOnWrite() {
        val tempDir = Files.createTempDirectory("sticker_perf_test_").toFile()
        try {
            val rootDir = File(tempDir, "stickers").apply { mkdirs() }
            val stateFile = File(tempDir, "state.json")
            val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)

            for (p in 1..5) {
                val packDir = File(rootDir, "pack_$p").apply { mkdirs() }
                for (s in 1..60) {
                    val fileName = if (p == 1 && s == 1) "magic_no_ext" else "sticker_$s.png"
                    File(packDir, fileName).writeBytes(pngHeader)
                }
            }

            val lib = LocalStickerLibrary(rootDir, stateFile)
            val initial = lib.loadIndex()
            assertEquals(5, initial.packs.size)
            assertEquals(300, initial.packs.sumOf { it.stickers.size })
            val pack1 = initial.packs.first { it.id == "pack_1" }
            val magicEntry = pack1.stickers.first { it.fileName == "magic_no_ext" }
            assertEquals("image/png", magicEntry.mimeType)

            // State-only mutations reuse cached packs without re-scanning 300 files on disk
            val startNs = System.nanoTime()
            val afterFace = lib.recordRecentFace(178)
            val afterRemote = lib.recordRecentRemoteSticker("https://example.com/s1.png", "https://example.com/s1.png")
            val afterLocal = lib.recordRecentLocalSticker("pack_1", magicEntry)
            val afterTab = lib.updateLastPanelTab("pack_2")
            val afterMove = lib.movePack("pack_5", -1)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
            println("AndroidDataPerfTest: LocalStickerLibrary 5 state mutations across 300 stickers in %.2f ms".format(elapsedMs))

            assertEquals(1, afterFace.recentFaceIds.size)
            assertEquals(1, afterRemote.recentStickers.size)
            assertEquals(2, afterLocal.recentStickers.size)
            assertEquals("pack_2", afterTab.lastPanelTabKey)
            assertEquals("pack_5", afterMove.packs[3].id)
            assertEquals(300, afterMove.packs.sumOf { it.stickers.size })

            // File write invalidates cached packs and reflects new sticker immediately
            val (afterSave, savedEntry) = lib.saveBytesToPack(
                bytes = pngHeader,
                fileNameHint = "fresh.png",
                mimeType = "image/png",
                targetPackId = "pack_1",
            )
            assertEquals(301, afterSave.packs.sumOf { it.stickers.size })
            assertTrue(afterSave.packs.first { it.id == "pack_1" }.stickers.any { it.fileName == savedEntry.fileName })

            val afterDelete = lib.deleteSticker("pack_1", savedEntry.fileName)
            assertEquals(300, afterDelete.packs.sumOf { it.stickers.size })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun preferencesAndWallpaperOptimizationsPreserveExactBehavior() {
        val prefs = AppPreferencesState(
            composerPlaceholder = "  自定义占位  ",
            customMessageSummaryEnabled = true,
            customMessageSummary = "  [贴纸]  ",
        )
        assertSame(prefs.chatTextDisplayOptions, prefs.chatTextDisplayOptions)
        assertSame(prefs.effectiveComposerPlaceholder, prefs.effectiveComposerPlaceholder)
        assertSame(prefs.effectiveCustomMessageSummary, prefs.effectiveCustomMessageSummary)
        assertEquals("自定义占位", prefs.effectiveComposerPlaceholder)
        assertEquals("[贴纸]", prefs.effectiveCustomMessageSummary)
        assertNull(AppPreferencesState(customMessageSummaryEnabled = false, customMessageSummary = "x").effectiveCustomMessageSummary)

        for (preset in ChatWallpaperPresets.all) {
            assertEquals(preset.name, ChatWallpaperPresets.displayName(preset.wallpaper))
        }
        assertEquals("跟随主题", ChatWallpaperPresets.displayName(ChatWallpaper(type = ChatWallpaperType.DEFAULT)))
        assertEquals(
            "纯色背景",
            ChatWallpaperPresets.displayName(ChatWallpaper(type = ChatWallpaperType.SOLID, presetId = "unknown-id")),
        )

        assertEquals(ComposerDraftResult.Update("hello"), handleComposerDraftChange("", "hello", enterToSend = false))
        assertEquals(ComposerDraftResult.Update("hello!"), handleComposerDraftChange("hello", "hello!", enterToSend = true))
        assertEquals(ComposerDraftResult.Send, handleComposerDraftChange("hello", "hello\n", enterToSend = true))
        assertEquals(ComposerDraftResult.Send, handleComposerDraftChange("hello", "he\nllo", enterToSend = true))
        assertEquals(ComposerDraftResult.Ignore, handleComposerDraftChange("   ", "   \n", enterToSend = true))
        assertEquals(
            ComposerDraftResult.Send,
            handleComposerDraftChange("", "\n", enterToSend = true, hasPendingAttachments = true),
        )
        assertEquals(ComposerDraftResult.Update("hell"), handleComposerDraftChange("hello", "hell", enterToSend = true))
    }

    @Test
    fun serviceStatusDeduplicationAndAvatarTrimAreSafe() {
        val status = KeepAliveStatus(
            shouldRunService = true,
            title = "Hikaria",
            subtitle = "已连接",
            showReconnectAction = false,
        )
        assertFalse(BridgeForegroundService.shouldSkipStatusNotificationUpdate(status))
        BridgeNotificationManager.trimAvatarCache(aggressive = false)
        BridgeNotificationManager.trimAvatarCache(aggressive = true)
    }

    @Test
    fun outOfOrderIncomingMessageDoesNotCorruptRoomMessagesIndexCache() {
        val store = AppStore()
        val roomId = -777_001L
        val m1 = Message(
            id = "msg-1",
            roomId = roomId,
            senderId = 1001L,
            username = "Alice",
            content = "first",
            timestamp = "10:01",
            time = 1_795_000_001_000L,
        )
        val m3 = Message(
            id = "msg-3",
            roomId = roomId,
            senderId = 123456L,
            username = "Self",
            content = "third",
            timestamp = "10:03",
            time = 1_795_000_003_000L,
            isSelf = true,
        )
        val m4 = Message(
            id = "msg-4",
            roomId = roomId,
            senderId = 1002L,
            username = "Bob",
            content = "fourth",
            timestamp = "10:04",
            time = 1_795_000_004_000L,
        )
        val room = Room(
            roomId = roomId,
            roomName = "乱序测试群",
            utime = m4.time,
            lastMessage = LastMessage("fourth", "10:04", "Bob", 1002L),
        )
        store.seedStateForTest(
            rooms = listOf(room),
            messagesByRoom = mapOf(roomId to listOf(m1, m3, m4)),
            lastKnownAccount = OnlineAccountInfo(uin = 123456L, nick = "Self"),
        )

        // Warm roomMessagesIndexCache for [m1, m3, m4]
        store.toggleReaction(roomId, "msg-3", "👍")
        assertEquals(1, store.messagesFor(roomId).first { it.id == "msg-3" }.reactions.size)

        // Insert out-of-order message m2 (time between m1 and m3) -> shifts m3 and m4 to indices 2 and 3
        val m2 = Message(
            id = "msg-2",
            roomId = roomId,
            senderId = 1003L,
            username = "Carol",
            content = "second-out-of-order",
            timestamp = "10:02",
            time = 1_795_000_002_000L,
        )
        store.handleIncomingMessage(roomId, m2)
        assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), store.messagesFor(roomId).map { it.id })

        // Subsequent mutations MUST target the exact messages, never shifted neighbors
        store.toggleReaction(roomId, "msg-2", "❤️")
        store.toggleReaction(roomId, "msg-4", "🔥")
        store.recallMessage(roomId, "msg-3")

        val afterMutations = store.messagesFor(roomId).associateBy { it.id }
        assertTrue(afterMutations["msg-1"]!!.reactions.isEmpty())
        assertFalse(afterMutations["msg-1"]!!.deleted)
        assertEquals(listOf("❤️"), afterMutations["msg-2"]!!.reactions.map { it.emoji })
        assertFalse(afterMutations["msg-2"]!!.deleted)
        assertNull(afterMutations["msg-3"])
        val recallNotice3 = store.messagesFor(roomId).single { it.system && it.id.startsWith("recall-") }
        assertEquals("你撤回了一条消息", recallNotice3.content)
        assertEquals("msg-3", store.reEditableRecalledMessageFor(recallNotice3.id)?.id)
        assertEquals(listOf("🔥"), afterMutations["msg-4"]!!.reactions.map { it.emoji })
        assertFalse(afterMutations["msg-4"]!!.deleted)

        // Also test out-of-order server message arriving behind an optimistic pending-* tail
        val pendingTail = Message(
            id = "pending-9999",
            roomId = roomId,
            senderId = 123456L,
            username = "Self",
            content = "sending",
            timestamp = "10:06",
            time = 1_795_000_006_000L,
            isSelf = true,
            sendStatus = SendStatus.SENDING,
        )
        store.handleIncomingMessage(roomId, pendingTail)
        val m5EarlierThanPending = Message(
            id = "msg-5",
            roomId = roomId,
            senderId = 1004L,
            username = "Dave",
            content = "fifth-before-pending",
            timestamp = "10:05",
            time = 1_795_000_005_000L,
        )
        store.handleIncomingMessage(roomId, m5EarlierThanPending)
        assertEquals(
            listOf("msg-1", "msg-2", recallNotice3.id, "msg-4", "msg-5", "pending-9999"),
            store.messagesFor(roomId).map { it.id },
        )
        store.applyDeleteMessage("msg-5")
        val afterDelete = store.messagesFor(roomId).associateBy { it.id }
        assertTrue(afterDelete["msg-5"]!!.deleted)
        assertFalse(afterDelete["pending-9999"]!!.deleted)
        assertFalse(afterDelete["msg-4"]!!.deleted)
        store.close()
    }

    @Test
    fun unifiedBridgeEventQueuePreservesStrictFifoAcrossInterleavedUpdatesAndNotifies() {
        val store = AppStore()
        val roomId = -700_001L
        val baseRoom = Room(
            roomId = roomId,
            roomName = "FIFO 测试群",
            unreadCount = 0,
            utime = 1_795_000_000_000L,
            lastMessage = LastMessage("init", "10:00", "Init", 1000L),
        )
        store.seedStateForTest(
            rooms = listOf(baseRoom),
            lastKnownAccount = OnlineAccountInfo(uin = 123456L, nick = "Self"),
        )

        // 1. UpdateRoom(unread=1) -> SyncRead -> UpdateRoom(unread=2) must preserve unread=2
        store.enqueueBridgeEventsForTest(
            listOf(
                AppStore.QueuedBridgeEvent.UpdateRoom(baseRoom.copy(unreadCount = 1), markRead = false),
                AppStore.QueuedBridgeEvent.Action { store.applySyncRead(roomId) },
                AppStore.QueuedBridgeEvent.UpdateRoom(baseRoom.copy(unreadCount = 2), markRead = false),
            ),
        )
        store.drainPendingBridgeEvents()
        assertEquals(2, store.roomById(roomId)?.unreadCount)

        // 2. Coalesced UpdateRoom(3) -> UpdateRoom(5) -> SyncRead must end at unread=0
        store.enqueueBridgeEventsForTest(
            listOf(
                AppStore.QueuedBridgeEvent.UpdateRoom(baseRoom.copy(unreadCount = 3), markRead = false),
                AppStore.QueuedBridgeEvent.UpdateRoom(baseRoom.copy(unreadCount = 5), markRead = false),
                AppStore.QueuedBridgeEvent.Action { store.applySyncRead(roomId) },
            ),
        )
        store.drainPendingBridgeEvents()
        assertEquals(0, store.roomById(roomId)?.unreadCount)

        // 3. Interleaved NotifyEvent(e1) -> AddMessage(m1) -> NotifyEvent(e2) -> AddMessage(m2)
        // must process each NotifyEvent right before its paired AddMessage (0 stranded notifies)
        val e1 = BridgeNotifyEvent(
            priority = 4,
            roomId = roomId,
            mention = MentionType.ME,
            isSelfMsg = false,
            title = "FIFO 测试群",
            body = "Alice: @Self hi 1",
        )
        val m1 = Message(
            id = "fifo-m1",
            roomId = roomId,
            senderId = 2001L,
            username = "Alice",
            content = "@Self hi 1",
            timestamp = "10:01",
            time = 1_795_000_001_000L,
        )
        val e2 = BridgeNotifyEvent(
            priority = 4,
            roomId = roomId,
            mention = MentionType.ALL,
            isSelfMsg = false,
            title = "FIFO 测试群",
            body = "Bob: @all hi 2",
        )
        val m2 = Message(
            id = "fifo-m2",
            roomId = roomId,
            senderId = 2002L,
            username = "Bob",
            content = "@all hi 2",
            timestamp = "10:02",
            time = 1_795_000_002_000L,
        )
        store.enqueueBridgeEventsForTest(
            listOf(
                AppStore.QueuedBridgeEvent.NotifyEvent(e1),
                AppStore.QueuedBridgeEvent.AddMessage(roomId, m1),
                AppStore.QueuedBridgeEvent.NotifyEvent(e2),
                AppStore.QueuedBridgeEvent.AddMessage(roomId, m2),
            ),
        )
        store.drainPendingBridgeEvents()
        assertEquals(listOf("fifo-m1", "fifo-m2"), store.messagesFor(roomId).map { it.id })
        assertEquals(0, store.pendingNotifyCountForTest(roomId))

        // 4. AddMessage(m3) -> Barrier(SetMessages + DeleteMessage(m3)) -> AddMessage(m4):
        // barrier MUST observe m3 already flushed and m4 NOT yet applied
        val m0 = Message(
            id = "fifo-m0",
            roomId = roomId,
            senderId = 2000L,
            username = "Snapshot",
            content = "snapshot",
            timestamp = "10:00",
            time = 1_795_000_000_500L,
        )
        val m3 = Message(
            id = "fifo-m3",
            roomId = roomId,
            senderId = 2003L,
            username = "Carol",
            content = "before-barrier",
            timestamp = "10:03",
            time = 1_795_000_003_000L,
        )
        val m4 = Message(
            id = "fifo-m4",
            roomId = roomId,
            senderId = 2004L,
            username = "Dave",
            content = "after-barrier",
            timestamp = "10:04",
            time = 1_795_000_004_000L,
        )
        var barrierObservedM3 = false
        var barrierObservedM4 = true
        store.enqueueBridgeEventsForTest(
            listOf(
                AppStore.QueuedBridgeEvent.AddMessage(roomId, m3),
                AppStore.QueuedBridgeEvent.Action {
                    val currentIds = store.messagesFor(roomId).map { it.id }
                    barrierObservedM3 = "fifo-m3" in currentIds
                    barrierObservedM4 = "fifo-m4" in currentIds
                    store.applySetMessages(roomId, listOf(m0))
                    store.applyDeleteMessage("fifo-m3")
                },
                AppStore.QueuedBridgeEvent.AddMessage(roomId, m4),
            ),
        )
        store.drainPendingBridgeEvents()
        assertTrue(barrierObservedM3)
        assertFalse(barrierObservedM4)
        val finalById = store.messagesFor(roomId).associateBy { it.id }
        assertEquals(listOf("fifo-m0", "fifo-m1", "fifo-m2", "fifo-m3", "fifo-m4"), finalById.keys.toList())
        assertTrue(finalById["fifo-m3"]!!.deleted)
        assertFalse(finalById["fifo-m4"]!!.deleted)
        store.close()
    }
}
