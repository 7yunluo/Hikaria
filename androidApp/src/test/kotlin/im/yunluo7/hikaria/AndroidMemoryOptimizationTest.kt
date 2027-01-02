// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import android.content.ComponentCallbacks2
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiAssistantImagePreview
import im.yunluo7.hikaria.ai.AiAssistantMessage
import im.yunluo7.hikaria.ai.AiAssistantMessageRole
import im.yunluo7.hikaria.ai.AiChatSearchPhase
import im.yunluo7.hikaria.ai.AiChatSearchState
import im.yunluo7.hikaria.ai.AiSummaryRoomState
import im.yunluo7.hikaria.ai.AiSummaryTaskPhase
import im.yunluo7.hikaria.ai.AiTerminalState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.CompactMessageKeyIndex
import im.yunluo7.hikaria.data.LocalCacheCodec
import im.yunluo7.hikaria.data.LocalCacheStore
import im.yunluo7.hikaria.data.LocalStickerIndex
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.model.CompactLongList
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.model.StickerItem
import im.yunluo7.hikaria.protocol.CompactWaveformList
import im.yunluo7.hikaria.ui.components.AvatarRefreshState
import im.yunluo7.hikaria.ui.media.PhotoEditorRenderer
import im.yunluo7.hikaria.ui.screens.VIDEO_BACK_BUFFER_MS
import im.yunluo7.hikaria.ui.screens.VIDEO_LOCAL_BUFFER_AFTER_REBUFFER_MS
import im.yunluo7.hikaria.ui.screens.VIDEO_LOCAL_BUFFER_FOR_PLAYBACK_MS
import im.yunluo7.hikaria.ui.screens.VIDEO_LOCAL_MAX_BUFFER_MS
import im.yunluo7.hikaria.ui.screens.VIDEO_LOCAL_MIN_BUFFER_MS
import im.yunluo7.hikaria.ui.screens.VIDEO_RETAIN_BACK_BUFFER_FROM_KEYFRAME
import im.yunluo7.hikaria.ui.screens.VIDEO_STREAMING_BUFFER_AFTER_REBUFFER_MS
import im.yunluo7.hikaria.ui.screens.VIDEO_STREAMING_BUFFER_FOR_PLAYBACK_MS
import im.yunluo7.hikaria.ui.screens.VIDEO_STREAMING_MAX_BUFFER_MS
import im.yunluo7.hikaria.ui.screens.VIDEO_STREAMING_MIN_BUFFER_MS
import im.yunluo7.hikaria.ui.screens.VIDEO_TARGET_BUFFER_BYTES
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.util.Base64
import kotlin.math.roundToInt
import kotlin.random.Random

class AndroidMemoryOptimizationTest {

    @Test
    fun coilMemoryCacheCapRespectsMinMaxAndRatio() {
        val mib = 1024L * 1024L
        assertEquals(8L * mib, resolveCoilMemoryCacheMaxBytes(0L))
        assertEquals(8L * mib, resolveCoilMemoryCacheMaxBytes(32L * mib))
        assertEquals((256L * mib * 0.18).toLong(), resolveCoilMemoryCacheMaxBytes(256L * mib))
        assertEquals(64L * mib, resolveCoilMemoryCacheMaxBytes(512L * mib))
        assertEquals(64L * mib, resolveCoilMemoryCacheMaxBytes(2048L * mib))
    }

    @Suppress("DEPRECATION")
    @Test
    fun trimMemoryTiersCoverForegroundPressureAndBackgroundLevels() {
        assertEquals(MemoryTrimTier.NONE, resolveMemoryTrimTier(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        assertEquals(MemoryTrimTier.MODERATE, resolveMemoryTrimTier(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertEquals(MemoryTrimTier.MODERATE, resolveMemoryTrimTier(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertEquals(MemoryTrimTier.AGGRESSIVE, resolveMemoryTrimTier(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        assertEquals(MemoryTrimTier.AGGRESSIVE, resolveMemoryTrimTier(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
        assertEquals(MemoryTrimTier.AGGRESSIVE, resolveMemoryTrimTier(ComponentCallbacks2.TRIM_MEMORY_MODERATE))
        assertEquals(MemoryTrimTier.AGGRESSIVE, resolveMemoryTrimTier(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
    }

    @Test
    fun avatarRefreshStateDoesNotAllocateEntriesOnColdReadsAndCapsTrackedIds() {
        AvatarRefreshState.clear()
        for (id in 1L..2_000L) {
            assertEquals(0L, AvatarRefreshState.versionFor(id))
        }
        assertEquals(0, AvatarRefreshState.trackedCount())

        AvatarRefreshState.bump(42L)
        AvatarRefreshState.bump(42L)
        assertEquals(2L, AvatarRefreshState.versionFor(42L))
        assertEquals(1, AvatarRefreshState.trackedCount())

        val epochBeforeOverflow = AvatarRefreshState.cacheKeyEpoch()
        for (id in 1_000L..1_700L) {
            AvatarRefreshState.bump(id)
        }
        assertTrue(AvatarRefreshState.trackedCount() <= 512)
        assertTrue("Cache key epoch should advance on LRU eviction", AvatarRefreshState.cacheKeyEpoch() > epochBeforeOverflow)
        val epochBeforeClear = AvatarRefreshState.cacheKeyEpoch()
        AvatarRefreshState.clear()
        assertEquals(0, AvatarRefreshState.trackedCount())
        assertTrue("Cache key epoch should advance on clear", AvatarRefreshState.cacheKeyEpoch() > epochBeforeClear)
    }

    @Test
    fun compactMessageKeyIndexTransitionsCleanlyBetweenSingleAndArrayAndSupportsDuplicates() {
        val index = CompactMessageKeyIndex()
        index.add(100L, "msg-1", "k1")
        assertEquals(1, index.size())
        assertTrue(index.isSingleStringBackingForTest(100L, "msg-1"))

        // Duplicate key add keeps single-String representation
        index.add(100L, "msg-1", "k1")
        assertTrue(index.isSingleStringBackingForTest(100L, "msg-1"))

        // Second key upgrades to compact Array
        index.add(100L, "msg-1", "k2")
        index.add(100L, "msg-1", "k3")
        assertFalse(index.isSingleStringBackingForTest(100L, "msg-1"))
        val collected = mutableListOf<String>()
        index.forEachExact(100L, "msg-1") { collected.add(it) }
        assertEquals(listOf("k1", "k2", "k3"), collected)

        // Removing back down to 1 collapses back to String
        index.remove(100L, "msg-1", "k2")
        index.remove(100L, "msg-1", "k1")
        assertTrue(index.isSingleStringBackingForTest(100L, "msg-1"))
        val remaining = mutableListOf<String>()
        index.forEachExact(100L, "msg-1") { remaining.add(it) }
        assertEquals(listOf("k3"), remaining)

        // Removing last key removes the map entry altogether
        index.remove(100L, "msg-1", "k3")
        assertEquals(0, index.size())
    }

    @Test
    fun photoEditorInPlaceSharpenMatchesReferenceCopyPixelForPixel() {
        val rng = Random(20260417)
        val cases = listOf(
            Triple(3, 3, 0.5f),
            Triple(7, 5, 0.25f),
            Triple(19, 13, 0.7f),
            Triple(64, 48, 1.0f),
            Triple(16, 16, 0.0f),
        )
        for ((w, h, sharpen) in cases) {
            val base = IntArray(w * h) { rng.nextInt() }
            val expected = referenceSharpen(base, w, h, sharpen)
            val actual = base.copyOf()
            PhotoEditorRenderer.applySharpenInPlace(actual, w, h, sharpen)
            assertArrayEquals("Mismatch for ${w}x$h sharpen=$sharpen", expected, actual)
        }
    }

    @Test
    fun trimInMemoryCachesCleansDetachedWindowsAndProtectsPendingAndActiveRooms() {
        val store = AppStore(mainDispatcher = { it() })
        val rooms = (1L..10L).map { idx ->
            Room(
                roomId = -1000L - idx,
                roomName = "群聊 $idx",
                utime = 1_795_000_000_000L + idx * 10_000L,
                lastMessage = LastMessage("msg", "12:00", "u", idx),
            )
        }
        val activeRoomId = rooms.last().roomId // -1010L
        val detachedRoomId = rooms[0].roomId   // -1001L (oldest utime, detached window)
        val pendingRoomId = rooms[1].roomId    // -1002L (old utime, has pending outgoing msg)

        val msgsByRoom = LinkedHashMap<Long, List<Message>>()
        for (room in rooms) {
            val list = (1..60).map { i ->
                Message(
                    id = "m_${room.roomId}_$i",
                    roomId = room.roomId,
                    senderId = 100L + i,
                    username = "user$i",
                    content = "hello $i",
                    timestamp = "12:00",
                    time = 1_795_000_000_000L + i * 1000L,
                )
            }
            msgsByRoom[room.roomId] = if (room.roomId == pendingRoomId) {
                list + Message(
                    id = "pending-999",
                    roomId = pendingRoomId,
                    senderId = 1L,
                    username = "me",
                    content = "unsent",
                    timestamp = "12:01",
                    time = 1_795_000_100_000L,
                    isSelf = true,
                    sendStatus = SendStatus.FAILED,
                )
            } else {
                list
            }
        }
        val membersByRoom = rooms.take(5).associate { room ->
            room.roomId to listOf(GroupMember(userId = 1L, nickname = "n", card = ""))
        }

        store.seedStateForTest(
            rooms = rooms,
            messagesByRoom = msgsByRoom,
            groupMembersByRoom = membersByRoom,
        )
        store.openRoom(activeRoomId)
        store.seedDetachedWindowForTest(
            roomId = detachedRoomId,
            windowMessages = msgsByRoom[detachedRoomId]!!.take(20),
            liveTail = msgsByRoom[detachedRoomId]!!.takeLast(20),
        )
        assertTrue(store.windowStateFor(detachedRoomId).hasMoreNewer)
        assertTrue(store.hasDetachedLiveTailForTest(detachedRoomId))

        store.trimInMemoryCaches(aggressive = true)

        // Active room and pending outgoing room MUST be retained intact
        assertTrue(store.messagesByRoom.containsKey(activeRoomId))
        assertEquals(60, store.messagesByRoom[activeRoomId]!!.size)
        assertTrue(store.messagesByRoom.containsKey(pendingRoomId))
        assertTrue(store.messagesByRoom[pendingRoomId]!!.any { it.id == "pending-999" })

        // Evicted detached room MUST have ALL detached window caches cleaned atomically
        assertFalse(store.messagesByRoom.containsKey(detachedRoomId))
        assertFalse(store.messageWindowsByRoom.containsKey(detachedRoomId))
        assertFalse(store.hasDetachedLiveTailForTest(detachedRoomId))
        assertFalse(store.hasDeferredIncomingForTest(detachedRoomId))
        assertFalse(store.hasRoomIndexCacheForTest(detachedRoomId))

        // Group members trimmed to <= 1 when active room is a group
        assertTrue(store.groupMembersByRoom.size <= 1)

        // Closing room and running aggressive trim drops group members to 0
        store.closeRoom()
        store.trimInMemoryCaches(aggressive = true)
        assertEquals(0, store.groupMembersByRoom.size)
        store.close()
    }

    @Test
    fun openRoomCapsForegroundInMemoryRoomsWhileProtectingActiveAndPending() {
        val store = AppStore(mainDispatcher = { it() })
        val rooms = (1L..20L).map { idx ->
            Room(
                roomId = 200_000L + idx,
                roomName = "好友 $idx",
                utime = 1_795_000_000_000L + idx * 1000L,
            )
        }
        val pendingRoomId = rooms.first().roomId
        val msgsByRoom = rooms.associate { room ->
            val base = listOf(
                Message(
                    id = "m_${room.roomId}",
                    roomId = room.roomId,
                    senderId = room.roomId,
                    username = room.roomName,
                    content = "hi",
                    timestamp = "12:00",
                    time = room.utime,
                ),
            )
            room.roomId to if (room.roomId == pendingRoomId) {
                base + Message(
                    id = "pending-42",
                    roomId = pendingRoomId,
                    senderId = 1L,
                    username = "me",
                    content = "sending",
                    timestamp = "12:01",
                    time = room.utime + 1000L,
                    isSelf = true,
                    sendStatus = SendStatus.SENDING,
                )
            } else {
                base
            }
        }
        store.seedStateForTest(rooms = rooms, messagesByRoom = msgsByRoom)

        val targetActive = rooms.last().roomId
        store.openRoom(targetActive)

        assertTrue("Expected foreground rooms <= 14, got ${store.messagesByRoom.size}", store.messagesByRoom.size <= 14)
        assertTrue(store.messagesByRoom.containsKey(targetActive))
        assertTrue(store.messagesByRoom.containsKey(pendingRoomId))
        store.close()
    }

    @Test
    fun performBackgroundDeepTrimDistinguishesUiBackgroundFromUiDestroyed() {
        val store = AppStore(mainDispatcher = { it() })
        val rooms = (1L..6L).map { idx ->
            Room(
                roomId = -2000L - idx,
                roomName = "群聊 $idx",
                utime = 1_796_000_000_000L + idx * 10_000L,
            )
        }
        val activeRoomId = rooms.last().roomId
        val detachedRoomId = rooms[0].roomId
        val pendingRoomId = rooms[1].roomId

        val msgsByRoom = LinkedHashMap<Long, List<Message>>()
        for (room in rooms) {
            val base = (1..40).map { i ->
                Message(
                    id = "msg_${room.roomId}_$i",
                    roomId = room.roomId,
                    senderId = 10L + i,
                    username = "u$i",
                    content = "body $i",
                    timestamp = "12:00",
                    time = room.utime + i * 100L,
                )
            }
            msgsByRoom[room.roomId] = if (room.roomId == pendingRoomId) {
                base + Message(
                    id = "pending-unsent-1",
                    roomId = pendingRoomId,
                    senderId = 1L,
                    username = "me",
                    content = "unsent",
                    timestamp = "12:01",
                    time = room.utime + 99_999L,
                    isSelf = true,
                    sendStatus = SendStatus.FAILED,
                )
            } else {
                base
            }
        }
        val membersByRoom = rooms.associate { room ->
            room.roomId to listOf(GroupMember(userId = 1L, nickname = "n", card = ""))
        }

        store.seedStateForTest(
            rooms = rooms,
            messagesByRoom = msgsByRoom,
            groupMembersByRoom = membersByRoom,
        )
        store.openRoom(activeRoomId)
        store.seedDetachedWindowForTest(
            roomId = detachedRoomId,
            windowMessages = msgsByRoom[detachedRoomId]!!.take(10),
            liveTail = msgsByRoom[detachedRoomId]!!.takeLast(10),
        )
        store.seedTransientCachesForTest(
            roamingStamps = listOf(StickerItem("https://example.invalid/s1.png")),
            localStickerIndex = LocalStickerIndex(recentFaceIds = listOf(1, 2, 3)),
            aiSummaryStatesByRoom = mapOf(
                rooms[2].roomId to AiSummaryRoomState(
                    roomId = rooms[2].roomId,
                    phase = AiSummaryTaskPhase.COMPLETED,
                    rawMarkdown = "done summary",
                ),
                rooms[3].roomId to AiSummaryRoomState(
                    roomId = rooms[3].roomId,
                    phase = AiSummaryTaskPhase.STREAMING,
                    rawMarkdown = "running summary",
                ),
            ),
            aiChatSearchState = AiChatSearchState(
                query = "old query",
                phase = AiChatSearchPhase.COMPLETED,
                summary = "old summary",
            ),
            aiWorkspaceTerminalState = AiTerminalState(running = false),
        )
        store.setAppInForeground(false)

        // Stage 1: 30s background deep trim (Activity still exists in Recents)
        store.updateRoomQuery("hello")
        store.performBackgroundDeepTrim(uiDestroyed = false)

        assertTrue(store.messagesByRoom.containsKey(activeRoomId))
        assertEquals(40, store.messagesByRoom[activeRoomId]!!.size)
        assertTrue(store.messagesByRoom.containsKey(pendingRoomId))
        assertFalse(store.messagesByRoom.containsKey(detachedRoomId))
        assertFalse(store.hasDetachedLiveTailForTest(detachedRoomId))
        assertEquals(1, store.groupMembersByRoom.size)
        assertTrue(store.groupMembersByRoom.containsKey(activeRoomId))
        assertTrue(store.roamingStamps.isEmpty())
        assertTrue(store.localStickerIndex.recentFaceIds.isEmpty())
        // Active room query stays intact during 30s background switch
        assertEquals("hello", store.roomQuery)
        // Idle AI summary cleared, active streaming AI summary preserved
        assertFalse(store.aiSummaryStatesByRoom.containsKey(rooms[2].roomId))
        assertTrue(store.aiSummaryStatesByRoom.containsKey(rooms[3].roomId))
        assertTrue(store.aiChatSearchState.query.isEmpty())
        assertNull(store.aiWorkspaceTerminalState)

        // Stage 2: UI destroyed / task swiped away while FGS keeps process alive
        store.performBackgroundDeepTrim(uiDestroyed = true)

        assertFalse(store.messagesByRoom.containsKey(activeRoomId))
        assertTrue(store.messagesByRoom.containsKey(pendingRoomId))
        assertEquals(1, store.messagesByRoom.size)
        assertTrue(store.groupMembersByRoom.isEmpty())
        assertTrue(store.aiSummaryStatesByRoom.containsKey(rooms[3].roomId))
        store.close()
    }

    @Test
    fun lazyVoiceCallAndAiClientsStayUninitializedOnColdStartAndTrim() {
        val store = AppStore(mainDispatcher = { it() })
        assertNull(store.initializedVoiceCallController)
        assertFalse(store.isAiChatClientInitializedForTest())

        store.trimInMemoryCaches(aggressive = true)
        store.performBackgroundDeepTrim(uiDestroyed = true)

        assertNull(store.initializedVoiceCallController)
        assertFalse(store.isAiChatClientInitializedForTest())
        store.close()
    }

    @Test
    fun compactMessageKeyIndex20kEntriesStaysWithinAllocationBudget() {
        // Warm up classes/JIT and pre-allocate key strings outside measurement window
        val warmup = CompactMessageKeyIndex()
        for (i in 0 until 500) {
            warmup.add(1L, "w_$i", "k_$i")
        }
        val msgIds = Array(20_000) { "msg_$it" }
        val cacheKeys = Array(20_000) { "cache_$it" }

        val beforeBytes = readCurrentThreadAllocatedBytes()
        val index = CompactMessageKeyIndex()
        for (i in 0 until 20_000) {
            index.add(100L + (i % 50), msgIds[i], cacheKeys[i])
        }
        val afterBytes = readCurrentThreadAllocatedBytes()

        assertEquals(20_000, index.size())
        assertTrue(index.isSingleStringBackingForTest(100L, "msg_0"))
        assertTrue(index.isSingleStringBackingForTest(149L, "msg_19999"))
        if (beforeBytes >= 0L && afterBytes >= beforeBytes) {
            val deltaBytes = afterBytes - beforeBytes
            // Benchmark on JDK 25 measures ~1.61 MiB for 20k compact entries vs ~5.53 MiB legacy sets
            assertTrue(
                "Expected <= 2.4 MiB allocation for 20k CompactMessageKeyIndex entries, got ${deltaBytes / (1024.0 * 1024.0)} MiB",
                deltaBytes <= (2.4 * 1024.0 * 1024.0).toLong(),
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun readCurrentThreadAllocatedBytes(): Long = runCatching {
        val factoryClass = Class.forName("java.lang.management.ManagementFactory")
        val bean = factoryClass.getMethod("getThreadMXBean").invoke(null) ?: return@runCatching -1L
        val sunBeanClass = Class.forName("com.sun.management.ThreadMXBean")
        if (!sunBeanClass.isInstance(bean)) return@runCatching -1L
        val supported = sunBeanClass.getMethod("isThreadAllocatedMemorySupported").invoke(bean) as? Boolean ?: false
        val enabled = sunBeanClass.getMethod("isThreadAllocatedMemoryEnabled").invoke(bean) as? Boolean ?: false
        if (!supported || !enabled) return@runCatching -1L
        val tid = Thread.currentThread().id
        (sunBeanClass.getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType).invoke(bean, tid) as? Long)
            ?: -1L
    }.getOrDefault(-1L)

    @Test
    fun wave2BoundsAndConstantsStayWithinSafeLimits() {
        assertEquals(5_000, LocalCacheStore.MAX_RANGE_MESSAGES)
        assertEquals(1_024, MediaCacheManager.MAX_IN_MEMORY_PROBES)
        assertEquals(256, MediaCacheManager.MAX_PROBES_AFTER_AGGRESSIVE_TRIM)
    }

    @Test
    fun aiAssistantImageDiskOffloadClearsOlderBase64AndKeepsLatestTwoTurns() = runBlocking {
        val tempDir = Files.createTempDirectory("hikaria-ai-img-offload-test").toFile()
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.aiImageCacheDirForTest = tempDir
            val payloads = (1..4).map { idx ->
                val raw = ByteArray(128) { b -> ((idx * 31 + b) and 0xFF).toByte() }
                raw to Base64.getEncoder().encodeToString(raw)
            }
            val seeded = payloads.mapIndexed { idx, (_, b64) ->
                AiAssistantMessage(
                    id = "ai_u_${idx + 1}",
                    role = AiAssistantMessageRole.USER,
                    content = "turn ${idx + 1}",
                    imagePreviews = listOf(
                        AiAssistantImagePreview(
                            label = "img_${idx + 1}.png",
                            mimeType = "image/png",
                            base64Data = b64,
                            width = 64,
                            height = 64,
                        ),
                    ),
                    createdAt = 1_796_000_000_000L + idx * 1_000L,
                    updatedAt = 1_796_000_000_000L + idx * 1_000L,
                )
            }
            store.seedAiAssistantMessagesForTest(seeded)

            val changed = store.offloadAiAssistantImagesNowForTest()
            assertTrue(changed)

            val after = store.aiAssistantMessages
            assertEquals(4, after.size)

            // Turns 1 & 2 (older than latest 2 image turns) MUST have base64Data cleared and valid file:// cachedUri
            for (idx in 0..1) {
                val preview = after[idx].imagePreviews.single()
                assertEquals("", preview.base64Data)
                assertTrue(preview.cachedUri.startsWith("file:"))
                val diskFile = File(URI(preview.cachedUri))
                assertTrue(diskFile.isFile)
                assertArrayEquals(payloads[idx].first, diskFile.readBytes())
            }
            // Turns 3 & 4 (latest 2 image turns) keep base64Data for LLM context AND get file:// cachedUri for Coil
            for (idx in 2..3) {
                val preview = after[idx].imagePreviews.single()
                assertEquals(payloads[idx].second, preview.base64Data)
                assertTrue(preview.cachedUri.startsWith("file:"))
                val diskFile = File(URI(preview.cachedUri))
                assertTrue(diskFile.isFile)
                assertArrayEquals(payloads[idx].first, diskFile.readBytes())
            }

            // Virtual AI room chat messages must emit file:// URIs (zero data: URIs)
            val chatMsgs = store.messagesByRoom[AiAssistantIds.PRIMARY_ROOM_ID].orEmpty()
            assertEquals(4, chatMsgs.size)
            for (msg in chatMsgs) {
                val fileUrl = msg.files.single().url
                assertTrue("Expected file:// URI, got $fileUrl", fileUrl.startsWith("file:"))
            }

            // Remote sync prep strips device-local cachedUri and re-hydrates offloaded base64Data from disk
            val remotePrepared = store.prepareAiMessageForRemoteSync(after[0], reloadOffloadedFromDisk = true)
            assertEquals("", remotePrepared.imagePreviews.single().cachedUri)
            assertEquals(payloads[0].second, remotePrepared.imagePreviews.single().base64Data)
        } finally {
            store.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun localCacheCodecBatchDecodeInternsStringsAndUsesCompactLists() {
        val sampleMsgs = (1..10).map { i ->
            Message(
                id = "m_$i",
                roomId = -999L,
                senderId = 1001L,
                username = "Alice_" + (i % 2),
                content = "payload $i",
                timestamp = "12:00",
                date = "今天",
                time = 1_796_000_000_000L + i * 1000L,
                role = "admin",
                title = "群主头衔",
                files = listOf(
                    MessageFile(
                        type = "audio/wav",
                        url = "https://example.invalid/$i.wav",
                        summary = "[语音]",
                        waveform = List(40) { (it * 3) % 32 },
                    ),
                ),
                reactions = listOf(
                    MessageReaction(
                        id = "76",
                        type = 1,
                        emoji = "👍",
                        count = 3,
                        isClicked = false,
                        userIds = listOf(10L, 20L, 30L, 20L),
                    ),
                ),
            )
        }
        val encoded = LocalCacheCodec.encodeMessages(sampleMsgs)
        val decoded = LocalCacheCodec.decodeMessages(encoded)

        assertEquals(10, decoded.size)
        // SessionInterner deduplicates repeated username, timestamp, date, title, mime, summary
        assertSame(decoded[0].username, decoded[2].username)
        assertSame(decoded[0].timestamp, decoded[1].timestamp)
        assertSame(decoded[0].date, decoded[1].date)
        assertSame(decoded[0].role, decoded[1].role)
        assertSame(decoded[0].title, decoded[1].title)
        assertSame(decoded[0].files[0].type, decoded[1].files[0].type)
        assertSame(decoded[0].files[0].summary, decoded[1].files[0].summary)
        // Compact backing types preserve List equality while eliminating boxed allocations
        assertTrue(decoded[0].files[0].waveform is CompactWaveformList)
        assertEquals(sampleMsgs[0].files[0].waveform, decoded[0].files[0].waveform)
        assertTrue(decoded[0].reactions[0].userIds is CompactLongList)
        assertEquals(listOf(10L, 20L, 30L), decoded[0].reactions[0].userIds)
    }

    @Test
    fun avatarRefreshState16StripesIsolateFirstBumpInvalidation() {
        AvatarRefreshState.clear()
        val before = LongArray(16) { AvatarRefreshState.stripeEpochForTest(it) }
        val targetId = 987_654_321L
        val targetStripe = AvatarRefreshState.stripeIndexForTest(targetId)

        AvatarRefreshState.bump(targetId)

        for (i in 0 until 16) {
            if (i == targetStripe) {
                assertTrue("Expected target stripe $i to advance", AvatarRefreshState.stripeEpochForTest(i) > before[i])
            } else {
                assertEquals("Unrelated stripe $i must not invalidate on single entity bump", before[i], AvatarRefreshState.stripeEpochForTest(i))
            }
        }
        AvatarRefreshState.clear()
    }

    @Test
    fun videoPlayerLoadControlConfigEnablesBackBufferAndSplitLocalThresholds() {
        assertEquals(10_000, VIDEO_STREAMING_MIN_BUFFER_MS)
        assertEquals(30_000, VIDEO_STREAMING_MAX_BUFFER_MS)
        assertEquals(1_000, VIDEO_STREAMING_BUFFER_FOR_PLAYBACK_MS)
        assertEquals(2_000, VIDEO_STREAMING_BUFFER_AFTER_REBUFFER_MS)
        assertEquals(2_000, VIDEO_LOCAL_MIN_BUFFER_MS)
        assertEquals(15_000, VIDEO_LOCAL_MAX_BUFFER_MS)
        assertEquals(500, VIDEO_LOCAL_BUFFER_FOR_PLAYBACK_MS)
        assertEquals(1_000, VIDEO_LOCAL_BUFFER_AFTER_REBUFFER_MS)
        assertEquals(32 * 1024 * 1024, VIDEO_TARGET_BUFFER_BYTES)
        assertEquals(12_000, VIDEO_BACK_BUFFER_MS)
        assertTrue(VIDEO_RETAIN_BACK_BUFFER_FROM_KEYFRAME)
    }

    @Test
    fun twoTierBackgroundTrimPreservesWarmStateAt30sAndActiveTailOnActivityReclaim() {
        val store = AppStore(mainDispatcher = { it() })
        val rooms = (1L..6L).map { idx ->
            Room(
                roomId = -3000L - idx,
                roomName = "群聊 $idx",
                utime = 1_797_000_000_000L + idx * 10_000L,
            )
        }
        val activeRoomId = rooms.last().roomId
        val detachedRoomId = rooms[0].roomId
        val pendingRoomId = rooms[1].roomId

        val msgsByRoom = LinkedHashMap<Long, List<Message>>()
        for (room in rooms) {
            val base = (1..60).map { i ->
                Message(
                    id = "w3_${room.roomId}_$i",
                    roomId = room.roomId,
                    senderId = 10L + i,
                    username = "u$i",
                    content = "body $i",
                    timestamp = "12:00",
                    time = room.utime + i * 100L,
                )
            }
            msgsByRoom[room.roomId] = if (room.roomId == pendingRoomId) {
                base + Message(
                    id = "pending-w3-1",
                    roomId = pendingRoomId,
                    senderId = 1L,
                    username = "me",
                    content = "unsent",
                    timestamp = "12:01",
                    time = room.utime + 99_999L,
                    isSelf = true,
                    sendStatus = SendStatus.FAILED,
                )
            } else {
                base
            }
        }
        val membersByRoom = rooms.associate { room ->
            room.roomId to listOf(GroupMember(userId = 1L, nickname = "n", card = ""))
        }

        store.seedStateForTest(
            rooms = rooms,
            messagesByRoom = msgsByRoom,
            groupMembersByRoom = membersByRoom,
        )
        store.openRoom(activeRoomId)
        store.seedDetachedWindowForTest(
            roomId = detachedRoomId,
            windowMessages = msgsByRoom[detachedRoomId]!!.take(10),
            liveTail = msgsByRoom[detachedRoomId]!!.takeLast(10),
        )
        store.seedTransientCachesForTest(
            roamingStamps = listOf(StickerItem("https://example.invalid/s1.png")),
            localStickerIndex = LocalStickerIndex(recentFaceIds = listOf(1, 2, 3)),
        )
        store.setAppInForeground(false)

        // Tier 1 (30s warm trim): keeps up to 3 rooms (40 msgs inactive, full active) AND preserves stamps/stickers!
        store.performBackgroundWarmTrim()
        assertTrue(store.messagesByRoom.containsKey(activeRoomId))
        assertEquals(60, store.messagesByRoom[activeRoomId]!!.size)
        assertTrue(store.messagesByRoom.containsKey(pendingRoomId))
        assertTrue("Tier 1 warm trim should retain <= 3 rooms, got ${store.messagesByRoom.size}", store.messagesByRoom.size <= 3)
        assertFalse(store.messagesByRoom.containsKey(detachedRoomId))
        assertFalse(store.hasDetachedLiveTailForTest(detachedRoomId))
        assertEquals(1, store.roamingStamps.size)
        assertEquals(listOf(1, 2, 3), store.localStickerIndex.recentFaceIds)

        // Tier 2a (OS Activity reclaim): keeps last 25 messages of active room (~60 KB) + pending room, clears stamps/stickers/members
        store.performBackgroundDeepTrim(uiDestroyed = true, keepActiveRoomTail = true)
        assertTrue(store.messagesByRoom.containsKey(activeRoomId))
        assertEquals(25, store.messagesByRoom[activeRoomId]!!.size)
        assertTrue(store.messagesByRoom.containsKey(pendingRoomId))
        assertEquals(2, store.messagesByRoom.size)
        assertTrue(store.groupMembersByRoom.isEmpty())
        assertTrue(store.roamingStamps.isEmpty())
        assertTrue(store.localStickerIndex.recentFaceIds.isEmpty())

        // Tier 2b (explicit Recents swipe-away via onTaskRemoved): closes room and drops even active room
        store.closeRoom()
        store.performBackgroundDeepTrim(uiDestroyed = true, keepActiveRoomTail = false)
        assertNull(store.selectedRoomId)
        assertFalse(store.messagesByRoom.containsKey(activeRoomId))
        assertTrue(store.messagesByRoom.containsKey(pendingRoomId))
        assertEquals(1, store.messagesByRoom.size)
        store.close()
    }

    private fun referenceSharpen(srcPixels: IntArray, w: Int, h: Int, sharpen: Float): IntArray {
        val outPixels = srcPixels.copyOf()
        if (sharpen <= 0.005f || w < 3 || h < 3) return outPixels
        val k = sharpen * 0.65f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = srcPixels[idx]
                val top = srcPixels[idx - w]
                val bottom = srcPixels[idx + w]
                val left = srcPixels[idx - 1]
                val right = srcPixels[idx + 1]

                val a = (c ushr 24) and 0xFF
                val rC = (c ushr 16) and 0xFF
                val gC = (c ushr 8) and 0xFF
                val bC = c and 0xFF

                val rN = ((top ushr 16) and 0xFF) + ((bottom ushr 16) and 0xFF) +
                    ((left ushr 16) and 0xFF) + ((right ushr 16) and 0xFF)
                val gN = ((top ushr 8) and 0xFF) + ((bottom ushr 8) and 0xFF) +
                    ((left ushr 8) and 0xFF) + ((right ushr 8) and 0xFF)
                val bN = (top and 0xFF) + (bottom and 0xFF) +
                    (left and 0xFF) + (right and 0xFF)

                val rOut = (rC + k * (4f * rC - rN)).roundToInt().coerceIn(0, 255)
                val gOut = (gC + k * (4f * gC - gN)).roundToInt().coerceIn(0, 255)
                val bOut = (bC + k * (4f * bC - bN)).roundToInt().coerceIn(0, 255)
                outPixels[idx] = (a shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
            }
        }
        return outPixels
    }
}
