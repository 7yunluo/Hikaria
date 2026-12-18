// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.sql.DriverManager

class DesktopDataLayerPerfTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun localCacheStoreConfiguresWalPragmasSchemaVersionAndCompositeIndexes() {
        val dbFile = File(tempFolder.root, "perf_pragmas.db")
        val store = LocalCacheStore(dbFile)
        try {
            // 触发连接初始化与表/索引创建
            store.saveRooms(emptyList())
        } finally {
            store.close()
        }

        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeQuery("PRAGMA journal_mode").use { rs ->
                    assertTrue(rs.next())
                    assertEquals("wal", rs.getString(1).lowercase())
                }
                st.executeQuery("PRAGMA user_version").use { rs ->
                    assertTrue(rs.next())
                    assertTrue("Expected user_version >= 3, got ${rs.getInt(1)}", rs.getInt(1) >= 3)
                }

                // 验证热点查询计划均命中复合/部分索引，避免全表扫描与 TEMP B-TREE 排序
                val plans = listOf(
                    "EXPLAIN QUERY PLAN SELECT payload_json FROM messages WHERE room_id = -1001 ORDER BY time DESC, message_id DESC LIMIT 60",
                    "EXPLAIN QUERY PLAN SELECT payload_json FROM messages WHERE room_id = -1001 AND deleted = 0 AND has_image = 1 ORDER BY time DESC LIMIT 60",
                    "EXPLAIN QUERY PLAN SELECT payload_json FROM messages WHERE room_id = -1001 AND deleted = 0 AND sender_id = 42 ORDER BY time DESC LIMIT 60",
                    "EXPLAIN QUERY PLAN SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE source_url = 'https://example.invalid/a.png' ORDER BY last_accessed_at DESC LIMIT 1",
                )
                for (sql in plans) {
                    val details = buildList {
                        st.executeQuery(sql).use { rs ->
                            while (rs.next()) add(rs.getString("detail"))
                        }
                    }.joinToString(" | ")
                    assertTrue("Expected index usage for [$sql], got: $details", details.contains("INDEX", ignoreCase = true))
                    assertFalse(
                        "Unexpected TEMP B-TREE sort for [$sql], got: $details",
                        details.contains("USE TEMP B-TREE", ignoreCase = true),
                    )
                }
            }
        }
    }

    @Test
    fun localCacheStoreBatchedUpsertAndMediaTouchPersistAccurately() {
        val dbFile = File(tempFolder.root, "perf_batch.db")
        val store = LocalCacheStore(dbFile)
        try {
            val batch = LinkedHashMap<Long, List<Message>>()
            for (r in 1..10) {
                val roomId = -10_000L - r
                batch[roomId] = (1..50).map { i ->
                    Message(
                        id = "m_${r}_$i",
                        roomId = roomId,
                        senderId = 100L + (i % 5),
                        username = "User${i % 5}",
                        content = "hello $r-$i",
                        timestamp = "12:00",
                        time = 1_700_000_000_000L + i * 1000L,
                    )
                }
            }

            val t0 = System.nanoTime()
            store.upsertMessagesBatch(batch)
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            println("[DesktopDataLayerPerfTest] upsertMessagesBatch(500 msgs / 10 rooms): %.2f ms".format(elapsedMs))

            assertEquals(50, store.loadRecentMessages(-10_001L, 100).size)
            assertEquals(50, store.loadRecentMessages(-10_010L, 100).size)

            val media = MediaCacheEntry(
                cacheKey = "img_k1",
                roomId = -10_001L,
                messageId = "m_1_1",
                category = MediaCacheCategory.PHOTOS,
                localPath = "photos/pic.png",
                fileName = "pic.png",
                mimeType = "image/png",
                sourceUrl = "https://cdn.example.invalid/pic.png",
                sizeBytes = 2048L,
                createdAt = 1000L,
                lastAccessedAt = 1000L,
            )
            store.upsertMediaEntry(media)
            store.touchMediaEntry("img_k1", 9999L)
            // 内存补丁应立即反映最新访问时间（无需等待 SQLite 刷新）
            assertEquals(9999L, store.getMediaEntry("img_k1")?.lastAccessedAt)
            store.flushPendingMediaTouches()
        } finally {
            store.close()
        }

        // 重开验证延迟刷盘与批量落盘均持久一致
        val reopened = LocalCacheStore(dbFile)
        try {
            assertEquals(9999L, reopened.getMediaEntry("img_k1")?.lastAccessedAt)
            assertEquals(50, reopened.loadRecentMessages(-10_005L, 100).size)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun desktopPreferencesSkipsUnchangedWritesAndMemoizesDisplayOptions() {
        val prefsFile = File(tempFolder.root, "prefs.json")
        val prefs = DesktopPreferences(prefsFile)
        val state = AppPreferencesState(
            chatFontSizeSp = 16f,
            removeGroupEmotes = true,
        )
        assertSame(state.chatTextDisplayOptions, state.chatTextDisplayOptions)

        prefs.save(state)
        assertTrue(prefsFile.isFile)
        val beforeMtime = java.nio.file.Files.getLastModifiedTime(prefsFile.toPath())

        // 等待超过文件系统时间粒度后再以完全相同内容保存，必须跳过磁盘重写
        Thread.sleep(30L)
        prefs.save(state.copy())
        assertEquals(beforeMtime, java.nio.file.Files.getLastModifiedTime(prefsFile.toPath()))

        // 变更后应立即落盘并更新时间戳
        Thread.sleep(30L)
        prefs.save(state.copy(chatFontSizeSp = 18f))
        assertEquals(18f, prefs.load().chatFontSizeSp, 0.001f)
        assertTrue(java.nio.file.Files.getLastModifiedTime(prefsFile.toPath()) > beforeMtime)
    }

    @Test
    fun mediaCacheManagerVerifiedCacheO1RefCountAndZeroAllocSanitize() {
        val dbFile = File(tempFolder.root, "media_perf.db")
        val cacheRoot = File(tempFolder.root, "media_cache")
        val store = LocalCacheStore(dbFile)
        val mgr = MediaCacheManager(cacheRoot, store)
        try {
            val payload = ByteArray(1024) { it.toByte() }
            val f1 = mgr.putBytes(
                cacheKey = "k_shared_1",
                roomId = -1L,
                messageId = "m1",
                category = MediaCacheCategory.PHOTOS,
                sourceUrl = "https://cdn.example.invalid/a.png",
                bytes = payload,
                suggestedName = "a.png",
                mimeType = "image/png",
            )!!
            // 第二个缓存键指向同一本地文件（模拟跨会话/跨 key 复用）
            val relPath = store.getMediaEntry("k_shared_1")!!.localPath
            store.upsertMediaEntry(
                MediaCacheEntry(
                    cacheKey = "k_shared_2",
                    roomId = -2L,
                    messageId = "m2",
                    category = MediaCacheCategory.PHOTOS,
                    localPath = relPath,
                    fileName = "a.png",
                    mimeType = "image/png",
                    sourceUrl = "https://cdn.example.invalid/a_dup.png",
                    sizeBytes = payload.size.toLong(),
                    createdAt = System.currentTimeMillis(),
                    lastAccessedAt = System.currentTimeMillis(),
                ),
            )
            mgr.putBytes(
                cacheKey = "k_room2_only",
                roomId = -2L,
                messageId = "m3",
                category = MediaCacheCategory.PHOTOS,
                sourceUrl = "https://cdn.example.invalid/b.png",
                bytes = ByteArray(512) { 7 },
                suggestedName = "b.png",
                mimeType = "image/png",
            )

            // 热路径查缓存（命中内存索引 + 已校验文件缓存）
            val t0 = System.nanoTime()
            repeat(1000) {
                val hit = mgr.getCachedFile("k_shared_1", touchAccess = false)
                assertNotNull(hit)
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            println("[DesktopDataLayerPerfTest] MediaCacheManager.getCachedFile x1000: %.2f ms".format(elapsedMs))

            // 清理 room -1 时不应删除 k_shared_2 仍在引用的物理文件；清理 room -2 后才释放
            val reopenedMgr = MediaCacheManager(cacheRoot, store)
            try {
                reopenedMgr.clearRoomCache(-1L)
                assertTrue("Shared file must survive while k_shared_2 still references it", f1.exists())
                reopenedMgr.clearRoomCache(-2L)
                assertFalse("Shared file should be deleted once refcount drops to 0", f1.exists())
            } finally {
                reopenedMgr.close()
            }

            // sanitizeMessages 零分配快路径：不含 file:// 失效路径时必须返回同一 List 引用
            val cleanMessages = listOf(
                Message(
                    id = "clean1",
                    roomId = -1L,
                    senderId = 1L,
                    username = "Alice",
                    content = "hi",
                    timestamp = "10:00",
                    time = 1000L,
                    files = listOf(MessageFile(type = "image/png", url = "https://cdn.example.invalid/x.png")),
                ),
            )
            assertSame(cleanMessages, mgr.sanitizeMessages(cleanMessages))
        } finally {
            mgr.close()
            store.close()
        }
    }

    @Test
    fun localStickerLibraryStateOnlyMutationsReuseCachedPacks() {
        val stickersDir = File(tempFolder.root, "stickers").apply { mkdirs() }
        val stateFile = File(tempFolder.root, "sticker_state.json")
        val pngHeader = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        )
        for (p in 1..6) {
            val packDir = File(stickersDir, "pack_$p").apply { mkdirs() }
            for (s in 1..15) {
                File(packDir, "s_${p}_$s.png").writeBytes(pngHeader)
            }
        }

        val lib = LocalStickerLibrary(stickersDir, stateFile)
        val initial = lib.loadIndex()
        assertEquals(6, initial.packs.size)
        assertEquals(90, initial.packs.sumOf { it.stickers.size })

        val t0 = System.nanoTime()
        var latest = initial
        for (faceId in 1..30) {
            latest = lib.recordRecentFace(faceId)
        }
        latest = lib.recordRecentRemoteSticker("https://cdn.example.invalid/s1.png")
        latest = lib.updateLastPanelTab("recent")
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
        println("[DesktopDataLayerPerfTest] LocalStickerLibrary 32 state-only mutations: %.2f ms".format(elapsedMs))

        assertEquals(6, latest.packs.size)
        assertEquals("recent", latest.lastPanelTabKey)
        assertEquals(30, latest.recentFaceIds.first())
        assertEquals(1, latest.recentStickers.size)
    }

    @Test
    fun appStoreO1RoomLookupMemoizedViewsAndDeferredPersistenceFlushOnClose() {
        val prefsFile = File(tempFolder.root, "app_prefs.json")
        val dbFile = File(tempFolder.root, "app_cache.db")
        val prefs = DesktopPreferences(prefsFile)
        val cacheStore = LocalCacheStore(dbFile)
        val store = AppStore(
            prefs = prefs,
            injectedCacheStore = cacheStore,
            mainDispatcher = { it() },
        )

        val generatedRooms = (1..500).map { i ->
            val isGroup = i % 2 == 0
            val id = if (isGroup) -i.toLong() else i.toLong()
            Room(
                roomId = id,
                roomName = "会话 $i",
                unreadCount = if (i % 10 == 0) 2 else 0,
                utime = 1_700_000_000_000L + i * 100L,
                index = if (i <= 3) 1 else 0,
                notifyMode = if (isGroup && i % 20 == 0) RoomNotifyMode.GROUP_ASSISTANT else RoomNotifyMode.NOTIFY,
                lastMessage = LastMessage(content = "msg $i", timestamp = "12:00"),
            )
        }

        store.seedStateForTest(
            rooms = generatedRooms,
            chatGroups = listOf(ChatGroup(name = "工作", index = 0, rooms = listOf(-2L, -4L, -6L))),
        )

        // O(1) roomById 命中
        assertEquals("会话 498", store.roomById(-498L)?.roomName)
        assertNull(store.roomById(999_999L))

        // Memoized filteredRooms / groupAssistantRooms / totalUnreadCount
        // 500 个会话中有 25 个群助手会话折叠在群助手中，主列表应为 475 个
        val firstFiltered = store.filteredRooms()
        val secondFiltered = store.filteredRooms()
        assertSame("filteredRooms() must return cached list when inputs unchanged", firstFiltered, secondFiltered)
        assertEquals(475, firstFiltered.size)
        assertEquals(1, firstFiltered.first().index)

        val firstAssistant = store.groupAssistantRooms()
        val secondAssistant = store.groupAssistantRooms()
        assertSame("groupAssistantRooms() must return cached list when inputs unchanged", firstAssistant, secondAssistant)
        assertEquals(25, firstAssistant.size)

        val unread = store.totalUnreadCount()
        assertEquals(store.totalUnreadCount(), unread)
        assertTrue(unread > 0)

        // 筛选器变化应正确失效并重建结果
        store.selectFilter("工作")
        assertEquals(3, store.filteredRooms().size)
        store.selectFilter("全部")

        // 相同 Room 更新应跳过无意义的 rooms 重分配
        val roomsBeforeNoop = store.rooms
        store.applyRoomUpdate(generatedRooms.first(), markRead = false)
        assertSame("No-op applyRoomUpdate must preserve rooms list reference", roomsBeforeNoop, store.rooms)

        // 异步防抖 prefs 与消息批处理在 close() 时必须完整落盘
        store.setChatFontSizeSp(19f)
        store.applySetMessages(
            roomId = -498L,
            messages = listOf(
                Message(
                    id = "persisted_1",
                    roomId = -498L,
                    senderId = 123L,
                    username = "Bob",
                    content = "flush test",
                    timestamp = "12:34",
                    time = 1_700_000_999_000L,
                ),
            ),
        )
        store.close()

        assertEquals(19f, prefs.load().chatFontSizeSp, 0.001f)
        val reopenedDb = LocalCacheStore(dbFile)
        try {
            val loaded = reopenedDb.loadRecentMessages(-498L, 10)
            assertTrue(loaded.any { it.id == "persisted_1" })
        } finally {
            reopenedDb.close()
        }
    }

    @Test
    fun appStoreConcurrentPersistAndFlushNeverDropsOrReordersUpdates() {
        val prefsFile = File(tempFolder.root, "concurrent_prefs.json")
        val dbFile = File(tempFolder.root, "concurrent_cache.db")
        val prefs = DesktopPreferences(prefsFile)
        val cacheStore = LocalCacheStore(dbFile)
        val store = AppStore(
            prefs = prefs,
            injectedCacheStore = cacheStore,
            mainDispatcher = { it() },
        )
        val roomId = -9001L
        val flushThread = Thread {
            repeat(40) {
                store.flushPendingPersistenceForTest()
                Thread.sleep(5L)
            }
        }
        flushThread.start()
        for (version in 1..60) {
            store.applySetMessages(
                roomId = roomId,
                messages = listOf(
                    Message(
                        id = "hot_msg_1",
                        roomId = roomId,
                        senderId = 77L,
                        username = "Tester",
                        content = "version-$version",
                        timestamp = "12:00",
                        time = 1_700_000_000_000L + version,
                    ),
                    Message(
                        id = "seq_msg_$version",
                        roomId = roomId,
                        senderId = 77L,
                        username = "Tester",
                        content = "seq-$version",
                        timestamp = "12:00",
                        time = 1_700_000_000_000L + version,
                    ),
                ),
            )
            if (version % 10 == 0) Thread.sleep(2L)
        }
        flushThread.join(5_000L)
        // 等待防抖刷新自然落盘（不依赖 close() 兜底，验证期间新增写入不会被丢失调度）
        Thread.sleep(350L)
        val midLoaded = cacheStore.loadRecentMessages(roomId, 100)
        assertEquals("version-60", midLoaded.firstOrNull { it.id == "hot_msg_1" }?.content)
        assertEquals(61, midLoaded.size)
        store.close()
    }
}
