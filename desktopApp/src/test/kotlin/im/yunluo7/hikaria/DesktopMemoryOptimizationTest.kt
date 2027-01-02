// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ai.AiAssistantImagePreview
import im.yunluo7.hikaria.ai.AiAssistantMessage
import im.yunluo7.hikaria.ai.AiAssistantMessageRole
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.LocalCacheCodec
import im.yunluo7.hikaria.data.LocalCacheStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheEntry
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.RoomMessageWindow
import im.yunluo7.hikaria.data.offloadOldAiAssistantImagesToDisk
import im.yunluo7.hikaria.data.prepareAiAssistantMessageForRemoteSync
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.CompactLongList
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.model.StickerItem
import im.yunluo7.hikaria.platform.DesktopAudioDecoder
import im.yunluo7.hikaria.platform.DesktopHibernationSignal
import im.yunluo7.hikaria.platform.DesktopMemoryTrimmer
import im.yunluo7.hikaria.platform.LazyImageClipboardTransferable
import im.yunluo7.hikaria.platform.MonotonicFrameTimeRenderDelegate
import im.yunluo7.hikaria.platform.SkikoMonotonicFrameTimeGuard
import im.yunluo7.hikaria.platform.TrayIconRenderer
import im.yunluo7.hikaria.protocol.CompactWaveformList
import im.yunluo7.hikaria.protocol.DecodedPcm
import im.yunluo7.hikaria.protocol.VOICE_SAMPLE_RATE
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import im.yunluo7.hikaria.ui.components.AvatarRefreshState
import im.yunluo7.hikaria.ui.components.clearAiAvatarBitmapCache
import im.yunluo7.hikaria.ui.components.decodeSharedAiAvatarBitmap
import im.yunluo7.hikaria.ui.media.DesktopImageLoaderHolder
import im.yunluo7.hikaria.voice.DesktopVoiceCallEngine
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import org.jetbrains.skiko.SkikoRenderDelegate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

class DesktopMemoryOptimizationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        DesktopMemoryTrimmer.resetForTest()
        DesktopHibernationSignal.resetForTest()
        DesktopAudioDecoder.clearCache()
        TrayIconRenderer.clearCache()
        clearAiAvatarBitmapCache()
        AvatarRefreshState.clear()
    }

    private fun sampleMessage(
        roomId: Long,
        id: String,
        time: Long,
        status: SendStatus = SendStatus.SENT,
    ): Message = Message(
        id = id,
        roomId = roomId,
        senderId = 10001L,
        username = "Alice",
        content = "msg-$id",
        timestamp = "12:00",
        date = "2026-01-01",
        time = time,
        isSelf = status != SendStatus.SENT,
        sendStatus = status,
    )

    private fun encodeSolidPngBytes(width: Int, height: Int, argb: Int): ByteArray =
        Surface.makeRasterN32Premul(width, height).use { surface ->
            surface.canvas.clear(argb)
            surface.makeImageSnapshot().use { snap ->
                snap.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes }
            }
        } ?: error("Failed to encode test PNG")

    private fun encodeSolidPngBase64(width: Int, height: Int, argb: Int): String =
        "data:image/png;base64," + Base64.getEncoder().encodeToString(encodeSolidPngBytes(width, height, argb))

    @Test
    fun appStoreTrimInMemoryCachesProtectsActiveAndPendingRoomsAndCleansDetachedWindows() {
        val dbFile = File(tempFolder.root, "trim_test.db")
        val cacheStore = LocalCacheStore(dbFile)
        val store = AppStore(
            injectedCacheStore = cacheStore,
            mainDispatcher = { it() },
        )
        try {
            val allRoomIds = (1L..16L).map { -1000L - it }
            val rooms = allRoomIds.mapIndexed { idx, rid ->
                Room(roomId = rid, roomName = "Group $idx", utime = 1_000L + idx * 100L)
            }
            val messagesByRoom = LinkedHashMap<Long, List<Message>>()
            val groupMembersByRoom = LinkedHashMap<Long, List<GroupMember>>()
            val activeRoomId = allRoomIds.last()
            val secondRecentRoomId = allRoomIds[allRoomIds.lastIndex - 1]
            for ((idx, rid) in allRoomIds.withIndex()) {
                val list = when (rid) {
                    allRoomIds[0] -> {
                        // Oldest room has a FAILED pending message -> must NEVER be evicted.
                        listOf(
                            sampleMessage(rid, "m-$idx", 1_000L + idx * 100L),
                            sampleMessage(rid, "pending-failed-0", 9_999L, SendStatus.FAILED),
                        )
                    }
                    activeRoomId, secondRecentRoomId -> {
                        // Seed 55 messages to verify active room stays intact while retained
                        // inactive rooms are capped at 40 messages on aggressive trim.
                        (1..55).map { m ->
                            sampleMessage(rid, "m-$idx-$m", 1_000L + idx * 100L + m)
                        }
                    }
                    else -> listOf(sampleMessage(rid, "m-$idx", 1_000L + idx * 100L))
                }
                messagesByRoom[rid] = list
                cacheStore.upsertRoomMessages(rid, list)
                groupMembersByRoom[rid] = listOf(GroupMember(userId = 2000L + idx, nickname = "Member $idx"))
            }

            store.seedStateForTest(
                rooms = rooms,
                messagesByRoom = messagesByRoom,
                groupMembersByRoom = groupMembersByRoom,
            )

            // Simulate detached history window + live tail on an inactive room (idx == 1, oldest non-pending).
            val detachedRoomId = allRoomIds[1]
            store.setWindowStateForTest(
                roomId = detachedRoomId,
                window = RoomMessageWindow(hasMoreNewer = true, deferredIncomingCount = 2),
            )
            store.setLiveTailCacheForTest(
                roomId = detachedRoomId,
                messages = listOf(sampleMessage(detachedRoomId, "tail-1", 50_000L)),
            )

            // Open newest room as active room.
            store.openRoom(activeRoomId)

            // Moderate trim: keeps up to 12 rooms, protects activeRoomId and oldest pending room (idx == 0).
            store.trimInMemoryCaches(aggressive = false)
            assertTrue("Active room must stay in memory", store.messagesByRoom.containsKey(activeRoomId))
            assertTrue("Pending-message room must stay in memory", store.messagesByRoom.containsKey(allRoomIds[0]))
            assertTrue("Inactive rooms should be capped", store.messagesByRoom.size <= 12)
            assertFalse("Oldest detached inactive room should be evicted", store.messagesByRoom.containsKey(detachedRoomId))
            assertFalse(
                "Evicted detached room window state must be cleared atomically",
                store.windowStateFor(detachedRoomId).hasMoreNewer,
            )
            assertTrue(
                "Evicted detached room live tail must be cleared atomically",
                store.liveTailCacheForTest(detachedRoomId).isEmpty(),
            )
            assertTrue("Group members should be capped on moderate trim", store.groupMembersByRoom.size <= 6)
            assertTrue("Active group's members must be preserved", store.groupMembersByRoom.containsKey(activeRoomId))

            // Aggressive trim (minimize/tray): keeps up to 4 recent rooms (+ protected pending),
            // preserves full active room history, and caps retained non-active rooms to 40 msgs.
            store.trimInMemoryCaches(aggressive = true)
            assertTrue(store.messagesByRoom.containsKey(activeRoomId))
            assertTrue(store.messagesByRoom.containsKey(allRoomIds[0]))
            assertTrue(store.messagesByRoom.containsKey(secondRecentRoomId))
            assertTrue("Expected <= 5 rooms (4 recent + pending), got ${store.messagesByRoom.size}", store.messagesByRoom.size <= 5)
            assertEquals("Active room history must remain intact", 55, store.messagesByRoom[activeRoomId]?.size)
            assertEquals(
                "Retained inactive room must be capped at 40 messages on aggressive trim",
                40,
                store.messagesByRoom[secondRecentRoomId]?.size,
            )
            assertEquals(setOf(activeRoomId), store.groupMembersByRoom.keys)

            // Reopening evicted room seamlessly reloads persisted history from SQLite.
            store.openRoom(detachedRoomId)
            val deadline = System.currentTimeMillis() + 3_000L
            while (store.messagesByRoom[detachedRoomId].isNullOrEmpty() && System.currentTimeMillis() < deadline) {
                Thread.sleep(15L)
            }
            assertTrue(
                "Evicted room should reload persisted messages from SQLite on reopen",
                store.messagesByRoom[detachedRoomId]?.any { it.id == "m-1" } == true,
            )
        } finally {
            store.close()
            cacheStore.close()
        }
    }

    @Test
    fun appStoreOpenRoomAwaitsSqliteBeforeNetworkFetchOnEvictedRoom() {
        val dbFile = File(tempFolder.root, "open_room_sqlite_first.db")
        val cacheStore = LocalCacheStore(dbFile)
        val store = AppStore(
            injectedCacheStore = cacheStore,
            mainDispatcher = { it() },
        )
        try {
            val cachedRoomId = -5551L
            val emptyRoomId = -5552L
            cacheStore.upsertRoomMessages(cachedRoomId, listOf(sampleMessage(cachedRoomId, "local-1", 10_000L)))
            val fetchedRooms = java.util.concurrent.CopyOnWriteArrayList<Long>()
            store.openRoomPostDelayMsForTest = 60_000L
            store.initialMessagesLoaderOverrideForTest = { rid -> fetchedRooms.add(rid) }
            store.setSessionStateForTest(
                BridgeSessionState.Connected(
                    account = OnlineAccountInfo(uin = 10001L, nick = "Test"),
                    bridgeVersion = "1.0.0",
                    protocolVersion = "2.26.10",
                    searchCursor = false,
                    historyCursor = false,
                ),
            )
            store.seedStateForTest(
                rooms = listOf(
                    Room(roomId = cachedRoomId, roomName = "Evicted Cached Room", utime = 10_000L),
                    Room(roomId = emptyRoomId, roomName = "Empty Room", utime = 9_000L),
                ),
                messagesByRoom = emptyMap(),
            )

            // Reopening an evicted room with SQLite messages must populate from SQLite without
            // firing an immediate t=0 network fetch.
            store.openRoom(cachedRoomId)
            val deadline = System.currentTimeMillis() + 3_000L
            while (store.messagesByRoom[cachedRoomId].isNullOrEmpty() && System.currentTimeMillis() < deadline) {
                Thread.sleep(10L)
            }
            assertTrue(store.messagesByRoom[cachedRoomId]?.any { it.id == "local-1" } == true)
            assertTrue(
                "Room hydrated from SQLite must not trigger immediate t=0 loadInitialMessages",
                fetchedRooms.isEmpty(),
            )

            // Opening a room truly absent from SQLite must trigger immediate network fetch once SQLite returns empty.
            store.openRoom(emptyRoomId)
            val emptyDeadline = System.currentTimeMillis() + 3_000L
            while (emptyRoomId !in fetchedRooms && System.currentTimeMillis() < emptyDeadline) {
                Thread.sleep(10L)
            }
            assertEquals(listOf(emptyRoomId), fetchedRooms.toList())
        } finally {
            store.close()
            cacheStore.close()
        }
    }

    @Test
    fun desktopAudioDecoderPcmCacheEnforcesStrictByteBudgetAndTrims() {
        DesktopAudioDecoder.clearCache()
        assertEquals(16L * 1024L * 1024L, DesktopAudioDecoder.MAX_CACHE_BYTES)
        assertEquals(6L * 1024L * 1024L, DesktopAudioDecoder.MODERATE_TRIM_BYTES)
        // Each clip = 3,000,000 shorts = 6 MiB; budget = 16 MiB -> max 2 clips retained (12 MiB).
        val clipSamples = 3_000_000
        repeat(4) { idx ->
            DesktopAudioDecoder.putCachedForTest(
                key = "clip-$idx",
                pcm = DecodedPcm(ShortArray(clipSamples), VOICE_SAMPLE_RATE, 125_000L),
            )
        }
        assertTrue(
            "PCM cache must stay within 16 MiB budget (was ${DesktopAudioDecoder.currentCacheBytes()})",
            DesktopAudioDecoder.currentCacheBytes() <= DesktopAudioDecoder.MAX_CACHE_BYTES,
        )
        assertEquals(2, DesktopAudioDecoder.currentCacheSize())

        DesktopAudioDecoder.trimMemory(aggressive = false)
        assertTrue(
            "Moderate trim must stay within 6 MiB budget (was ${DesktopAudioDecoder.currentCacheBytes()})",
            DesktopAudioDecoder.currentCacheBytes() <= DesktopAudioDecoder.MODERATE_TRIM_BYTES,
        )
        assertEquals(1, DesktopAudioDecoder.currentCacheSize())

        DesktopAudioDecoder.trimMemory(aggressive = true)
        assertEquals(0L, DesktopAudioDecoder.currentCacheBytes())
        assertEquals(0, DesktopAudioDecoder.currentCacheSize())
    }

    @Test
    fun desktopMemoryTrimmerThrottlesAggressiveGcHintsAndBumpsHibernationEpoch() {
        DesktopMemoryTrimmer.resetForTest()
        DesktopHibernationSignal.resetForTest()
        var nowMs = 100_000L
        val gcCount = AtomicInteger(0)
        DesktopMemoryTrimmer.clockMsForTest = { nowMs }
        DesktopMemoryTrimmer.gcHintRunnerForTest = { gcCount.incrementAndGet() }

        TrayIconRenderer.renderIcon(size = 32, hasUnread = false)
        assertTrue(TrayIconRenderer.cachedIconCountForTest() >= 1)

        DesktopMemoryTrimmer.trim(store = null, aggressive = false, deepHibernation = false)
        assertEquals("Moderate trim should not schedule GC hint", 0, gcCount.get())
        assertEquals("Moderate trim should not bump hibernation epoch", 0L, DesktopHibernationSignal.epoch.longValue)

        // Tier-1 hibernation (minimize / hide to tray): bumps epoch, keeps tray icon warm, does NOT trigger GC hint.
        DesktopMemoryTrimmer.trim(store = null, aggressive = true, deepHibernation = false)
        assertEquals("Tier-1 hibernation should not schedule GC hint", 0, gcCount.get())
        assertEquals("Tier-1 hibernation must bump hibernation epoch", 1L, DesktopHibernationSignal.epoch.longValue)
        assertTrue("Tier-1 hibernation should keep tray icon warm", TrayIconRenderer.cachedIconCountForTest() >= 1)

        // Tier-2 deep hibernation (after 3 min idle in tray/minimized): clears tray cache & schedules throttled GC hint.
        DesktopMemoryTrimmer.trim(store = null, aggressive = true, deepHibernation = true)
        assertEquals("First Tier-2 deep hibernation should schedule GC hint", 1, gcCount.get())
        assertEquals("Tier-2 deep hibernation must bump hibernation epoch", 2L, DesktopHibernationSignal.epoch.longValue)
        assertEquals("Tier-2 deep hibernation must clear tray icon cache", 0, TrayIconRenderer.cachedIconCountForTest())

        nowMs += 10_000L
        DesktopMemoryTrimmer.trim(store = null, aggressive = true, deepHibernation = true)
        assertEquals("Deep hibernation within 30s cooldown should not re-trigger GC hint", 1, gcCount.get())
        assertEquals(3L, DesktopHibernationSignal.epoch.longValue)

        nowMs += 25_000L
        DesktopMemoryTrimmer.trim(store = null, aggressive = true, deepHibernation = true)
        assertEquals("Deep hibernation after cooldown should trigger GC hint", 2, gcCount.get())

        DesktopMemoryTrimmer.cancelPendingGcHint()
    }

    @Test
    fun avatarRefreshStateColdReadsAllocateZeroAndPerIdVersionsTrackAccurately() {
        AvatarRefreshState.clear()
        for (uid in 1L..5_000L) {
            assertEquals(0L, AvatarRefreshState.versionFor(uid))
        }
        assertEquals("Cold reads must not populate tracked map", 0, AvatarRefreshState.trackedCount())

        AvatarRefreshState.bump(42L)
        assertEquals(1L, AvatarRefreshState.versionFor(42L))
        AvatarRefreshState.bump(42L)
        assertEquals(2L, AvatarRefreshState.versionFor(42L))
        AvatarRefreshState.bump(99L)
        assertEquals(1L, AvatarRefreshState.versionFor(99L))
        assertEquals(2, AvatarRefreshState.trackedCount())

        AvatarRefreshState.clear()
        assertEquals(0L, AvatarRefreshState.versionFor(42L))
        assertEquals(0, AvatarRefreshState.trackedCount())
    }

    @Test
    fun sharedAiAvatarCenterCropsNonSquarePhotosWithoutUpscalingBlurOrPrefixCollision() {
        clearAiAvatarBitmapCache()
        val wideRedPng = encodeSolidPngBase64(width = 400, height = 100, argb = 0xFFFF0000.toInt())
        val wideBluePng = encodeSolidPngBase64(width = 400, height = 100, argb = 0xFF0000FF.toInt())

        // Both PNG data URIs share identical prefix ("data:image/png;base64,iVBORw0K...").
        assertEquals(wideRedPng.take(28), wideBluePng.take(28))

        val redBmp = decodeSharedAiAvatarBitmap(wideRedPng, targetEdgePx = 96)
        val blueBmp = decodeSharedAiAvatarBitmap(wideBluePng, targetEdgePx = 96)
        assertNotNull(redBmp)
        assertNotNull(blueBmp)
        assertEquals("Non-square wide photo must center-crop to exact square width", 96, redBmp!!.width)
        assertEquals("Non-square wide photo must center-crop to exact square height", 96, redBmp.height)
        assertFalse("Distinct PNGs sharing header prefix must not collide in cache", redBmp === blueBmp)
    }

    @Test
    fun mediaCacheManagerBoundedLruCapsHeapAndNeverBlocksUiThreadOnSqlite() {
        val store = LocalCacheStore(File(tempFolder.root, "media_bounded_lru.db"))
        val cacheRoot = File(tempFolder.root, "cache_lru")
        val mgr = MediaCacheManager(cacheRoot, store)
        try {
            val sharedRelPath = "photos/shared_asset.jpg"
            val sharedFile = mgr.resolveLocalFile(sharedRelPath).apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
            }

            // Seed 4,300 entries directly in SQLite (exceeds 4,096 bounded LRU cap) and read through on IO.
            val totalEntries = 4_300
            val now = System.currentTimeMillis()
            for (i in 0 until totalEntries) {
                store.upsertMediaEntry(
                    MediaCacheEntry(
                        cacheKey = "lru-key-$i",
                        roomId = -9000L,
                        messageId = "msg-$i",
                        category = MediaCacheCategory.PHOTOS,
                        localPath = sharedRelPath,
                        fileName = "f$i.jpg",
                        mimeType = "image/jpeg",
                        sourceUrl = "https://example.com/lru/$i.jpg",
                        sizeBytes = sharedFile.length(),
                        createdAt = now + i,
                        lastAccessedAt = now + i,
                    ),
                )
            }

            mgr.isUiThreadProvider = { false }
            for (i in 0 until totalEntries) {
                assertNotNull(mgr.getCachedFile("lru-key-$i", touchAccess = false))
            }
            assertEquals(4_096, mgr.maxMemoryIndexEntriesForTest())
            assertTrue(
                "Bounded memoryIndex must stay <= ${mgr.maxMemoryIndexEntriesForTest()} (was ${mgr.memoryIndexSizeForTest()})",
                mgr.memoryIndexSizeForTest() <= mgr.maxMemoryIndexEntriesForTest(),
            )
            assertTrue(
                "Bounded urlToCacheKey must stay <= ${mgr.maxMemoryIndexEntriesForTest()} (was ${mgr.urlIndexSizeForTest()})",
                mgr.urlIndexSizeForTest() <= mgr.maxMemoryIndexEntriesForTest(),
            )
            assertEquals(
                "Pure photo entries must not occupy non-image message index",
                0,
                mgr.nonImageMessageIndexSizeForTest(),
            )

            // Aggressive trim shrinks bounded LRU to <= 512 entries.
            mgr.trimTransientCaches(aggressive = true)
            assertTrue(
                "Aggressive trim must shrink memoryIndex to <= 512 (was ${mgr.memoryIndexSizeForTest()})",
                mgr.memoryIndexSizeForTest() <= 512,
            )

            // Evicted cold key ("lru-key-0"):
            // - On UI thread: must NOT hit SQLite -> returns null / false cleanly without blocking.
            mgr.isUiThreadProvider = { true }
            assertFalse("UI thread miss must not block on SQLite", mgr.isCached("lru-key-0"))
            assertNull("UI thread getCachedFile miss must return null", mgr.getCachedFile("lru-key-0", touchAccess = false))
            assertNull("UI thread getCachedEntryByUrl miss must return null", mgr.getCachedEntryByUrl("https://example.com/lru/0.jpg"))
            // - On warm key ("lru-key-4299"): hits RAM instantly on UI thread!
            assertTrue("UI thread must hit warm LRU key in O(1)", mgr.isCached("lru-key-4299"))

            // - On IO thread: transparently reads through indexed SQLite and re-populates LRU!
            mgr.isUiThreadProvider = { false }
            assertTrue("IO thread must resolve evicted key via SQLite", mgr.isCached("lru-key-0"))
            assertNotNull(mgr.getCachedFile("lru-key-0", touchAccess = false))
            assertNotNull(mgr.getCachedEntryByUrl("https://example.com/lru/0.jpg"))
        } finally {
            mgr.close()
            store.close()
        }
    }

    @Test
    fun mediaCacheManagerIndexedMessageLookupAndLocalPathRefSafety() {
        val store = LocalCacheStore(File(tempFolder.root, "media_msg_idx.db"))
        val mgr = MediaCacheManager(File(tempFolder.root, "cache_idx"), store)
        try {
            mgr.isUiThreadProvider = { false }
            val roomId = -8888L
            val msgId = "msg-multi-1"
            val f1 = MessageFile(type = "video/mp4", url = "https://example.com/v1.mp4", name = "v1.mp4", fid = "fid1")
            val f2 = MessageFile(type = "application/pdf", url = "https://example.com/d2.pdf", name = "d2.pdf", fid = "fid2")
            val k1 = "msg:$roomId:$msgId:k1"
            val k2 = "msg:$roomId:$msgId:k2"
            val k3 = "msg:$roomId:$msgId:k3"

            val file1 = mgr.putBytes(k1, roomId, msgId, MediaCacheCategory.VIDEOS, byteArrayOf(1, 2, 3), "v1.mp4", "video/mp4")
            assertNotNull(file1)
            assertNotNull(mgr.putBytes(k2, roomId, msgId, MediaCacheCategory.FILES, byteArrayOf(4, 5, 6), "d2.pdf", "application/pdf"))
            assertNotNull(mgr.putBytes(k3, roomId, msgId, MediaCacheCategory.FILES, byteArrayOf(7, 8, 9), "d3.txt", "text/plain"))
            assertEquals("Non-image attachments for one message should share 1 O(1) index slot", 1, mgr.nonImageMessageIndexSizeForTest())

            // Alias k1 -> k1Alias sharing the exact same local_path on disk.
            // Immediately invalidating k1 (without waiting for async DB write) must preserve
            // the shared disk file because memoryIndex holds k1Alias synchronously.
            val k1Alias = "msg:$roomId:$msgId:k1-alias"
            assertTrue(mgr.aliasCachedEntry(k1, k1Alias, roomId, msgId, "https://example.com/v1.mp4"))

            assertNotNull(mgr.getCachedFileForMessageFile(roomId, msgId, f1, resolvedUrl = "", touchAccess = false))
            assertNotNull(mgr.getCachedFileForMessageFile(roomId, msgId, f2, resolvedUrl = "", touchAccess = false))

            // Invalidating k1 must NOT delete disk file while k1Alias still references local_path!
            mgr.invalidateCacheEntry(k1)
            assertNull(mgr.getCachedFile(k1, touchAccess = false))
            assertTrue("Shared local file must survive while alias exists in memory or SQLite", file1!!.exists())

            // Wait briefly for async alias DB write, then invalidate last alias to verify disk cleanup.
            val deadline = System.currentTimeMillis() + 2_000L
            while (store.getMediaEntry(k1Alias) == null && System.currentTimeMillis() < deadline) {
                Thread.sleep(10L)
            }
            mgr.invalidateCacheEntry(k1Alias)
            assertFalse("Local file should be deleted after last reference is removed", file1.exists())

            mgr.invalidateCacheEntry(k3)
            mgr.invalidateCacheEntry(k2)
            assertNull(mgr.getCachedFile(k2, touchAccess = false))
            // getCachedFileForMessageFile(..., f2) auto-aliased k2 -> primaryKey(f2), keeping 1 slot until cleared.
            val f2PrimaryKey = MediaCacheKey.forMessageFile(roomId, msgId, f2)
            assertEquals(1, mgr.nonImageMessageIndexSizeForTest())
            mgr.invalidateCacheEntry(f2PrimaryKey)
            assertEquals("Non-image message index must drop empty slots on removal", 0, mgr.nonImageMessageIndexSizeForTest())
        } finally {
            mgr.close()
            store.close()
        }
    }

    @Test
    fun coilImageLoaderRemainsLazyWhenOnlyCacheRootRegistered() {
        DesktopImageLoaderHolder.registerCacheRootDir(File(tempFolder.root, "coil_lazy"))
        // Should not throw and should work seamlessly whether or not another test initialized Coil earlier.
        DesktopImageLoaderHolder.trimMemory(aggressive = false)
    }

    @Test
    fun localCacheStoreFingerprintHibernationMmapAndRoamingStampsReload() {
        val dbFile = File(tempFolder.root, "fp_hibernation_test.db")
        val store = LocalCacheStore(dbFile)
        try {
            val roomsA = listOf(Room(roomId = 101L, roomName = "One", utime = 100L))
            val roomsB = listOf(Room(roomId = 101L, roomName = "One Updated", utime = 200L))
            store.saveRooms(roomsA)
            store.saveRooms(roomsA) // duplicate fingerprint -> skipped
            assertEquals("One", store.loadSnapshot().rooms.single().roomName)

            val stamps = listOf(StickerItem(url = "https://example.com/s1.webp", thumbnailUrl = "https://example.com/s1_thumb.webp"))
            store.saveRoamingStamps(stamps)
            assertEquals(stamps, store.loadRoamingStamps())

            store.saveRooms(roomsB)
            assertEquals("PRAGMA journal_size_limit must be bounded to 16 MiB", 16_777_216L, store.currentJournalSizeLimitForTest())
            assertTrue("Statement cache should be populated before shrink", store.statementCacheSizeForTest() > 0)

            // URL read paths must merge pending media touches in memory without triggering a blocking write flush.
            val mediaUrl = "https://example.com/read-no-flush.jpg"
            store.upsertMediaEntry(
                MediaCacheEntry(
                    cacheKey = "url-touch-key",
                    roomId = 101L,
                    messageId = "m1",
                    category = MediaCacheCategory.PHOTOS,
                    localPath = "photos/read_no_flush.jpg",
                    fileName = "read_no_flush.jpg",
                    mimeType = "image/jpeg",
                    sourceUrl = mediaUrl,
                    sizeBytes = 128L,
                    createdAt = 1_000L,
                    lastAccessedAt = 1_000L,
                ),
            )
            store.touchMediaEntry("url-touch-key", 9_999L)
            assertEquals(1, store.pendingMediaTouchCountForTest())
            assertEquals(9_999L, store.getMediaEntryByUrl(mediaUrl)?.lastAccessedAt)
            assertEquals(9_999L, store.getNonDerivedMediaEntryByUrl(mediaUrl)?.lastAccessedAt)
            assertEquals("URL lookups must not flush pending touch writes on read path", 1, store.pendingMediaTouchCountForTest())

            // Tier-1 shrink (minimize): PASSIVE checkpoint + shrink_memory, keeps statement cache & mmap warm.
            store.shrinkMemory(aggressive = true, disableMmap = false, clearStatementCache = false)
            assertTrue("Tier-1 shrink must keep prepared statement cache warm", store.statementCacheSizeForTest() > 0)
            assertEquals("Tier-1 shrink must keep 16 MiB mmap_size warm", 16_777_216L, store.currentMmapSizeForTest())

            // Tier-2 deep hibernation shrink: PASSIVE checkpoint + clear statement cache + mmap_size=0.
            store.shrinkMemory(aggressive = true, disableMmap = true, clearStatementCache = true)
            assertEquals("Tier-2 shrink must clear SQLite statement cache", 0, store.statementCacheSizeForTest())
            assertEquals("Tier-2 shrink must disable mmap_size during deep hibernation", 0L, store.currentMmapSizeForTest())

            store.restoreRuntimePragmas()
            assertEquals("Foreground resume must restore 16 MiB mmap_size", 16_777_216L, store.currentMmapSizeForTest())
            assertEquals("One Updated", store.loadSnapshot().rooms.single().roomName)

            // Stale hibernation epoch must NOT disable mmap after foreground resume bumped the epoch.
            val staleEpoch = store.currentMmapPolicyEpoch()
            store.markForegroundMmapDesired()
            store.shrinkMemory(aggressive = true, disableMmap = true, expectedMmapEpoch = staleEpoch)
            assertEquals("Stale hibernation shrink must not override foreground mmap_size", 16_777_216L, store.currentMmapSizeForTest())
        } finally {
            store.close()
        }
        // Fail-safe: ref-check on closed/errored store must return true (never authorize disk deletion).
        assertTrue(store.hasMediaEntryWithLocalPath("photos/any.jpg"))
    }

    @Test
    fun lazyClipboardTransferableDecodesOnDemandAndReleasesPayloadOnLostOwnership() {
        val pngBytes = encodeSolidPngBytes(width = 16, height = 16, argb = 0xFF00AAFF.toInt())
        val decodeCalls = AtomicInteger(0)
        val transferable = LazyImageClipboardTransferable(
            payload = pngBytes,
            mime = "image/png",
            decoder = {
                decodeCalls.incrementAndGet()
                BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
            },
        )
        assertTrue(transferable.hasPayloadForTest())
        assertEquals("Construction must not eagerly decode BufferedImage", 0, decodeCalls.get())

        val rawFlavor = DataFlavor("image/png; class=java.io.InputStream")
        assertTrue(transferable.isDataFlavorSupported(DataFlavor.imageFlavor))
        assertTrue(transferable.isDataFlavorSupported(rawFlavor))

        val stream = transferable.getTransferData(rawFlavor) as java.io.InputStream
        assertEquals(pngBytes.size, stream.readBytes().size)
        assertEquals("Reading raw image stream must not decode BufferedImage", 0, decodeCalls.get())

        val img = transferable.getTransferData(DataFlavor.imageFlavor) as BufferedImage
        assertEquals(16, img.width)
        assertEquals("imageFlavor should decode lazily on demand", 1, decodeCalls.get())

        transferable.lostOwnership(null, transferable)
        assertFalse("lostOwnership must release encoded payload", transferable.hasPayloadForTest())
        try {
            transferable.getTransferData(DataFlavor.imageFlavor)
            fail("Expected IOException after lostOwnership")
        } catch (_: IOException) {
            // expected
        }
    }

    @Test
    fun trayIconRendererBoundsCacheAndDownsamplesNotificationAvatarsViaSkia() {
        TrayIconRenderer.clearCache()
        for (sz in 16..48 step 2) {
            TrayIconRenderer.renderIcon(size = sz, hasUnread = (sz % 4 == 0))
        }
        assertTrue(
            "TrayIconRenderer cache must stay bounded at <= 8 (was ${TrayIconRenderer.cachedIconCountForTest()})",
            TrayIconRenderer.cachedIconCountForTest() <= 8,
        )

        val avatarFile = File(tempFolder.root, "wide_avatar.png")
        avatarFile.writeBytes(encodeSolidPngBytes(width = 512, height = 256, argb = 0xFF3366CC.toInt()))
        val icon = TrayIconRenderer.renderNotificationAvatarIcon(avatarFile.absolutePath, size = 64)
        assertEquals(64, icon.width)
        assertEquals(64, icon.height)

        TrayIconRenderer.clearCache()
        assertEquals(0, TrayIconRenderer.cachedIconCountForTest())
    }

    @Test
    fun desktopVoiceCallEngineIdleDisposalAndReleaseAreSafeWithoutNativeInit() {
        val engine = DesktopVoiceCallEngine()
        assertFalse("Fresh engine must not eagerly initialize WebRTC factory", engine.hasInitializedFactoryForTest())
        assertFalse("Idle disposal on uninitialized engine should be a no-op", engine.disposeFactoryIfIdle())
        engine.release()
        assertTrue(engine.isReleasedForTest())
        // Releasing twice must remain idempotent.
        engine.release()
    }

    @Test
    fun skikoRenderDelegateTracksAndConsumesPendingGpuPurgeFlag() {
        val renderCalls = AtomicInteger(0)
        val inner = object : SkikoRenderDelegate {
            override fun onRender(canvas: org.jetbrains.skia.Canvas, width: Int, height: Int, nanoTime: Long) {
                renderCalls.incrementAndGet()
            }
        }
        val wrapped = SkikoMonotonicFrameTimeGuard.wrapRenderDelegate(inner) as MonotonicFrameTimeRenderDelegate
        assertFalse(wrapped.hasPendingGpuPurgeForTest())
        assertFalse(wrapped.pendingPurgeFontCacheForTest())
        wrapped.requestGpuPurge(purgeFontCache = true)
        assertTrue(wrapped.hasPendingGpuPurgeForTest())
        assertTrue(wrapped.pendingPurgeFontCacheForTest())
        wrapped.cancelGpuPurge()
        assertFalse("cancelGpuPurge must clear unconsumed flag before resume", wrapped.hasPendingGpuPurgeForTest())
        assertFalse("cancelGpuPurge must clear pending font-cache purge flag", wrapped.pendingPurgeFontCacheForTest())

        wrapped.requestGpuPurge(purgeFontCache = false)
        assertTrue(wrapped.hasPendingGpuPurgeForTest())
        assertFalse(wrapped.pendingPurgeFontCacheForTest())

        Surface.makeRasterN32Premul(8, 8).use { surface ->
            wrapped.onRender(surface.canvas, 8, 8, 1_000L)
        }
        assertEquals(1, renderCalls.get())
        assertFalse("Pending GPU purge flag must be consumed during onRender", wrapped.hasPendingGpuPurgeForTest())
    }

    @Test
    fun desktopGradleJvmArgsArePresentAndAcceptedByCurrentJdk25() {
        val candidates = listOf(
            File("build.gradle.kts"),
            File("desktopApp/build.gradle.kts"),
        )
        val gradleFile = candidates.firstOrNull { it.isFile && it.readText().contains("compose.desktop") } ?: return
        val text = gradleFile.readText()
        val match = Regex("""jvmArgs\s*\+=\s*listOf\((.*?)\)""", setOf(RegexOption.DOT_MATCHES_ALL)).find(text)
        assertNotNull("Expected jvmArgs += listOf(...) block in desktopApp/build.gradle.kts", match)
        val flags = Regex("\"([^\"]+)\"").findAll(match!!.groupValues[1]).map { it.groupValues[1] }.toList()
        assertTrue("Expected -XX:MinHeapSize=16m in jvmArgs", "-XX:MinHeapSize=16m" in flags)
        assertTrue("Expected -XX:InitialHeapSize=48m in jvmArgs", "-XX:InitialHeapSize=48m" in flags)
        assertTrue("Expected -XX:ParallelGCThreads=4 in jvmArgs", "-XX:ParallelGCThreads=4" in flags)
        assertTrue("Expected -XX:ConcGCThreads=2 in jvmArgs", "-XX:ConcGCThreads=2" in flags)
        assertTrue("Expected -XX:+UseCompactObjectHeaders in jvmArgs", "-XX:+UseCompactObjectHeaders" in flags)
        assertTrue("Expected -XX:MinHeapFreeRatio=15 in jvmArgs", "-XX:MinHeapFreeRatio=15" in flags)
        assertTrue("Expected -XX:MaxHeapFreeRatio=30 in jvmArgs", "-XX:MaxHeapFreeRatio=30" in flags)
        assertTrue("Expected -XX:G1PeriodicGCInterval=60000 in jvmArgs", "-XX:G1PeriodicGCInterval=60000" in flags)
        assertTrue("Expected -XX:+ExplicitGCInvokesConcurrent in jvmArgs", "-XX:+ExplicitGCInvokesConcurrent" in flags)
        assertTrue("Expected -XX:SoftRefLRUPolicyMSPerMB=50 in jvmArgs", "-XX:SoftRefLRUPolicyMSPerMB=50" in flags)
        assertTrue("Expected -XX:ReservedCodeCacheSize=160m in jvmArgs", "-XX:ReservedCodeCacheSize=160m" in flags)
        assertFalse("Must not include -XX:-ShrinkHeapInSteps (causes Eden GC thrash)", "-XX:-ShrinkHeapInSteps" in flags)

        val javaBin = File(System.getProperty("java.home"), "bin/java" + if (File.separatorChar == '\\') ".exe" else "")
        val proc = ProcessBuilder(listOf(javaBin.absolutePath) + flags + listOf("-version"))
            .redirectErrorStream(true)
            .start()
        val output = proc.inputStream.bufferedReader().readText()
        val exitCode = proc.waitFor()
        assertEquals("Current JDK 25 must accept all desktopApp jvmArgs:\n$output", 0, exitCode)
    }

    @Test
    fun desktopAudioDecoderAnalyzeFileStreamsWavWithoutPopulatingPcmCache() {
        DesktopAudioDecoder.clearCache()
        VoiceMetadataCache.clear()
        val wavFile = File(tempFolder.root, "stream_voice.wav")
        val pcmSamples = ShortArray(VOICE_SAMPLE_RATE) { idx -> ((idx * 97) % 16000 - 8000).toShort() }
        val rawPcm = VoiceWaveformCodec.pcm16ShortsToBytes(pcmSamples)
        wavFile.writeBytes(VoiceWaveformCodec.encodePcm16MonoWav(rawPcm, VOICE_SAMPLE_RATE))

        val analyzed = DesktopAudioDecoder.analyzeFile(
            cacheKey = "voice:stream:1",
            url = "https://example.com/v1.wav",
            file = wavFile,
        )
        assertNotNull(analyzed)
        assertEquals(100, analyzed!!.waveform.size)
        assertTrue(analyzed.waveform is CompactWaveformList)
        assertTrue("Expected ~1000ms duration, got ${analyzed.durationMs}", analyzed.durationMs in 950L..1050L)
        assertEquals("Streaming WAV analysis must not pollute pcmCache", 0, DesktopAudioDecoder.currentCacheSize())
        assertEquals(0L, DesktopAudioDecoder.currentCacheBytes())
    }

    @Test
    fun localCacheStoreHydratesCompactLongAndWaveformListsWithSessionStringInterning() {
        val dbFile = File(tempFolder.root, "compact_hydrate.db")
        val store = LocalCacheStore(dbFile)
        try {
            val roomId = -7777L
            val msgs = (1..4).map { idx ->
                Message(
                    id = "cm-$idx",
                    roomId = roomId,
                    senderId = 10001L,
                    username = "RepeatedUserName",
                    content = "hello $idx",
                    timestamp = "12:34",
                    date = "2026-05-01",
                    time = 10_000L + idx,
                    role = "member",
                    files = listOf(
                        MessageFile(
                            type = "audio/wav",
                            url = "https://example.com/a$idx.wav",
                            waveform = List(32) { it % 31 },
                        ),
                    ),
                    reactions = listOf(
                        MessageReaction(
                            id = "76",
                            type = 1,
                            emoji = "👍",
                            count = 3,
                            isClicked = false,
                            userIds = listOf(101L, 102L, 103L),
                        ),
                    ),
                )
            }
            store.upsertRoomMessages(roomId, msgs)
            val loaded = store.loadRecentMessages(roomId, limit = 10)
            assertEquals(4, loaded.size)
            assertTrue("Reaction userIds should hydrate as CompactLongList", loaded[0].reactions[0].userIds is CompactLongList)
            assertTrue("Voice waveform should hydrate as CompactWaveformList", loaded[0].files[0].waveform is CompactWaveformList)
            assertTrue("Repeated usernames should share String reference via SessionInterner", loaded[0].username === loaded[1].username)
            assertTrue("Repeated dates should share String reference via SessionInterner", loaded[0].date === loaded[1].date)
            assertTrue("Repeated MIME types should share canonical String reference", loaded[0].files[0].type === loaded[1].files[0].type)

            val encodedGroups = LocalCacheCodec.encodeChatGroups(
                listOf(ChatGroup(name = "Pinned", index = 0, rooms = listOf(-1L, -2L, -3L))),
            )
            val decodedGroups = LocalCacheCodec.decodeChatGroups(encodedGroups)
            assertTrue("ChatGroup rooms should hydrate as CompactLongList", decodedGroups[0].rooms is CompactLongList)
        } finally {
            store.close()
        }
    }

    @Test
    fun offloadOldAiAssistantImagesPreservesLatestTwoTurnsAndOffloadsOlderToDisk() {
        val aiCacheDir = File(tempFolder.root, "ai_images")
        val pngBytes = encodeSolidPngBytes(width = 32, height = 32, argb = 0xFF22AA44.toInt())
        val b64 = Base64.getEncoder().encodeToString(pngBytes)
        val messages = (1..4).map { idx ->
            AiAssistantMessage(
                id = "ai-msg-$idx",
                role = AiAssistantMessageRole.USER,
                content = "turn $idx",
                createdAt = 1_000L * idx,
                imagePreviews = listOf(
                    AiAssistantImagePreview(
                        label = "img-$idx",
                        mimeType = "image/png",
                        base64Data = b64,
                        width = 32,
                        height = 32,
                    ),
                ),
            )
        }

        val updates = offloadOldAiAssistantImagesToDisk(messages, aiCacheDir, keepRecentImageTurns = 2)
        assertEquals("Only the 2 older turns should be offloaded", setOf("ai-msg-1", "ai-msg-2"), updates.keys)
        val offloadedImg = updates["ai-msg-1"]!!.single()
        assertEquals("Offloaded base64Data must be cleared from RAM", "", offloadedImg.base64Data)
        assertTrue("Offloaded image must have file:// cachedUri", offloadedImg.cachedUri.startsWith("file:"))
        val offloadedFile = File(java.net.URI(offloadedImg.cachedUri))
        assertTrue("Offloaded file must exist on disk", offloadedFile.isFile)
        assertTrue("Offloaded file bytes must match original PNG bit-for-bit", offloadedFile.readBytes().contentEquals(pngBytes))

        val offloadedMsg = messages[0].copy(imagePreviews = updates["ai-msg-1"]!!)
        val mapped = offloadedMsg.toChatMessage(
            roomId = 900_000_000_000_001L,
            assistantName = "AI",
            selfUin = 123L,
            selfName = "Me",
            resolveImageUrl = { img, _ -> img.preferredDisplayUri.takeIf { it.isNotBlank() } },
        )
        assertEquals(offloadedImg.cachedUri, mapped.files.single().url)

        // Remote Bifröst sync must strip device-local file:// cachedUri and re-hydrate base64Data from disk.
        val synced = prepareAiAssistantMessageForRemoteSync(offloadedMsg)
        val syncedImg = synced.imagePreviews.single()
        assertEquals("Remote sync must strip device-local cachedUri", "", syncedImg.cachedUri)
        assertEquals("Remote sync must re-hydrate full base64Data from disk", b64, syncedImg.base64Data)
    }

    @Test
    fun suspendMediaCacheResolversHitSqliteEvictedEntriesEvenWhenCalledFromUiThread() {
        val dbStore = LocalCacheStore(File(tempFolder.root, "suspend_edt_media.db"))
        val cacheRoot = File(tempFolder.root, "suspend_edt_cache")
        val mgr = MediaCacheManager(cacheRoot, dbStore)
        val appStore = AppStore(
            injectedCacheStore = dbStore,
            injectedMediaCache = mgr,
            mainDispatcher = { it() },
        )
        try {
            mgr.isUiThreadProvider = { false }
            val roomId = -397215933L
            val videoMsgId = "msg-video-evicted"
            val voiceMsgId = "msg-voice-evicted"
            val expiredVideoUrl = "http://127.0.0.1:1/expired-video.mp4"
            val expiredVoiceUrl = "http://127.0.0.1:1/expired-voice.amr"

            val videoFile = MessageFile(
                type = "video/mp4",
                url = expiredVideoUrl,
                name = "clip.mp4",
                fid = "fid_video_1",
            )
            val voiceFile = MessageFile(
                type = "audio/amr",
                url = expiredVoiceUrl,
                name = "voice.amr",
                fid = "fid_voice_1",
            )
            val videoKey = MediaCacheKey.forMessageFile(roomId, videoMsgId, videoFile)
            val voiceKey = MediaCacheKey.forMessageFile(roomId, voiceMsgId, voiceFile)

            val storedVideo = mgr.putBytes(
                cacheKey = videoKey,
                roomId = roomId,
                messageId = videoMsgId,
                category = MediaCacheCategory.VIDEOS,
                bytes = byteArrayOf(0, 0, 0, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()),
                suggestedName = "clip.mp4",
                mimeType = "video/mp4",
                sourceUrl = expiredVideoUrl,
            )
            val storedVoice = mgr.putBytes(
                cacheKey = voiceKey,
                roomId = roomId,
                messageId = voiceMsgId,
                category = MediaCacheCategory.VOICE,
                bytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8),
                suggestedName = "voice.amr",
                mimeType = "audio/amr",
                sourceUrl = expiredVoiceUrl,
            )
            assertNotNull(storedVideo)
            assertNotNull(storedVoice)

            // Push enough newer entries so aggressive trim (<= 512) completely evicts videoKey & voiceKey from RAM LRU.
            val dummyRelPath = "photos/filler.jpg"
            val dummyFile = mgr.resolveLocalFile(dummyRelPath).apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
            }
            val now = System.currentTimeMillis()
            for (i in 0 until 600) {
                dbStore.upsertMediaEntry(
                    MediaCacheEntry(
                        cacheKey = "filler-$i",
                        roomId = -1L,
                        messageId = "fm-$i",
                        category = MediaCacheCategory.PHOTOS,
                        localPath = dummyRelPath,
                        fileName = "filler.jpg",
                        mimeType = "image/jpeg",
                        sourceUrl = "https://example.com/filler/$i.jpg",
                        sizeBytes = dummyFile.length(),
                        createdAt = now + i,
                        lastAccessedAt = now + i,
                    ),
                )
                assertNotNull(mgr.getCachedFile("filler-$i", touchAccess = false))
            }
            mgr.trimTransientCaches(aggressive = true)

            // Simulate Swing EDT caller: synchronous getters MUST return null (0 SQLite on EDT).
            mgr.isUiThreadProvider = { true }
            assertNull("Synchronous EDT lookup must not hit SQLite", mgr.getCachedFile(videoKey, touchAccess = false))
            assertNull("Synchronous EDT lookup must not hit SQLite", mgr.getCachedFileForMessageFile(roomId, videoMsgId, videoFile, touchAccess = false))
            assertNull("Synchronous EDT lookup must not hit SQLite", mgr.getCachedFile(voiceKey, touchAccess = false))

            // Suspend downloadAndCache MUST switch to Dispatchers.IO and hit SQLite without touching the dead URL.
            val dlVideo = runBlocking {
                mgr.downloadAndCache(
                    cacheKey = videoKey,
                    roomId = roomId,
                    messageId = videoMsgId,
                    category = MediaCacheCategory.VIDEOS,
                    url = expiredVideoUrl,
                    suggestedName = "clip.mp4",
                    mimeType = "video/mp4",
                )
            }
            assertTrue("downloadAndCache must hit SQLite cache off-EDT: ${dlVideo.exceptionOrNull()}", dlVideo.isSuccess)
            assertEquals(storedVideo!!.absolutePath, dlVideo.getOrNull()!!.absolutePath)

            // Re-evict from RAM LRU, then test AppStore suspend resolvers with isUiThreadProvider = { true }.
            mgr.isUiThreadProvider = { false }
            for (i in 0 until 600) {
                mgr.getCachedFile("filler-$i", touchAccess = false)
            }
            mgr.trimTransientCaches(aggressive = true)
            mgr.isUiThreadProvider = { true }
            assertNull(mgr.getCachedFile(videoKey, touchAccess = false))
            assertNull(mgr.getCachedFile(voiceKey, touchAccess = false))

            val resolvedVideo = runBlocking {
                appStore.resolveAndCacheVideoFile(roomId = roomId, messageId = videoMsgId, file = videoFile)
            }
            assertTrue(
                "resolveAndCacheVideoFile must hit SQLite cache off-EDT without HTTP 400: ${resolvedVideo.exceptionOrNull()}",
                resolvedVideo.isSuccess,
            )
            assertEquals(storedVideo.absolutePath, resolvedVideo.getOrNull()!!.absolutePath)

            val resolvedVoice = runBlocking {
                appStore.ensureVoiceFileCached(roomId = roomId, messageId = voiceMsgId, file = voiceFile)
            }
            assertNotNull("ensureVoiceFileCached must hit SQLite cache off-EDT", resolvedVoice)
            assertEquals(storedVoice!!.absolutePath, resolvedVoice!!.absolutePath)
        } finally {
            appStore.close()
            mgr.close()
            dbStore.close()
        }
    }
}
