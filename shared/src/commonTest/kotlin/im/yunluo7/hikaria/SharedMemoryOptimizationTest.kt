// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.data.ApngCodec
import im.yunluo7.hikaria.data.BoundedReadLimitException
import im.yunluo7.hikaria.data.ByteBudgetLruCache
import im.yunluo7.hikaria.data.ContactAlphabetIndex
import im.yunluo7.hikaria.data.DownloadedStickerPayload
import im.yunluo7.hikaria.data.GifInspectStatus
import im.yunluo7.hikaria.data.GifStreamSanitizer
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MentionJumpTracker
import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.data.OutgoingSendTracker
import im.yunluo7.hikaria.data.PendingUploadHashTracker
import im.yunluo7.hikaria.data.RoomListSearchEngine
import im.yunluo7.hikaria.data.SharedMemoryCaches
import im.yunluo7.hikaria.data.StickerSyncCoordinator
import im.yunluo7.hikaria.data.StickerSyncFileMeta
import im.yunluo7.hikaria.data.StickerSyncManifest
import im.yunluo7.hikaria.data.StickerSyncTransport
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.data.VoiceCallController
import im.yunluo7.hikaria.data.VoiceMediaEngine
import im.yunluo7.hikaria.data.VoiceSignalingTransport
import im.yunluo7.hikaria.data.readBoundedBytesOrThrow
import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.model.VoiceAudioRoute
import im.yunluo7.hikaria.model.VoiceCallQuality
import im.yunluo7.hikaria.model.VoiceIceServer
import im.yunluo7.hikaria.model.VoiceSidecarStatus
import im.yunluo7.hikaria.model.VoiceSignalMessage
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.BoundedLruCache
import im.yunluo7.hikaria.protocol.BridgeClient
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ChatScreenshotFormatter
import im.yunluo7.hikaria.protocol.CompactWaveformList
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.DecodedPcm
import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.protocol.MediaContentHashCache
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.PanguFormatter
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqReactionCatalog
import im.yunluo7.hikaria.protocol.RecordedVoicePayload
import im.yunluo7.hikaria.protocol.VoiceAnalysisResult
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import im.yunluo7.hikaria.ui.animation.DissolveParticleBatch
import im.yunluo7.hikaria.ui.animation.MessageDissolveController
import io.socket.client.Ack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.CRC32
import java.util.zip.Deflater
import kotlin.coroutines.resume
import kotlin.math.sin

class SharedMemoryOptimizationTest {

    @Test
    fun byteBudgetLruCacheTracksBytesEvictsLruAndSupportsTrimToBytes() {
        val evictedKeys = ArrayList<String>()
        val cache = ByteBudgetLruCache<String, ByteArray>(
            maxBytes = 100L,
            minEntries = 1,
            sizeOf = { _, v -> v.size.toLong() },
            onEvicted = { k, _ -> evictedKeys.add(k) },
        )

        cache.put("a", ByteArray(40))
        cache.put("b", ByteArray(40))
        assertEquals(80L, cache.currentBytes())
        assertEquals(2, cache.size())

        // Touch "a" so "b" becomes least recently used.
        assertNotNull(cache.get("a"))
        cache.put("c", ByteArray(40))
        assertEquals(80L, cache.currentBytes())
        assertNull(cache.get("b"))
        assertNotNull(cache.get("a"))
        assertNotNull(cache.get("c"))
        assertEquals(listOf("b"), evictedKeys)

        // Overwrite updates byte accounting accurately.
        cache.put("a", ByteArray(10))
        assertEquals(50L, cache.currentBytes())

        // Oversized single entry is kept when minEntries = 1.
        cache.put("huge", ByteArray(150))
        assertEquals(1, cache.size())
        assertEquals(150L, cache.currentBytes())
        assertNotNull(cache.get("huge"))

        // trimToBytes(0L) clears all entries strictly.
        cache.trimToBytes(0L)
        assertEquals(0, cache.size())
        assertEquals(0L, cache.currentBytes())

        // Partial trimToBytes preserves MRU entries within target budget.
        cache.put("k1", ByteArray(30))
        cache.put("k2", ByteArray(30))
        cache.put("k3", ByteArray(30))
        cache.trimToBytes(60L)
        assertEquals(2, cache.size())
        assertEquals(60L, cache.currentBytes())
        assertNull(cache.get("k1"))
        assertNotNull(cache.get("k2"))
        assertNotNull(cache.get("k3"))

        cache.clear()
        assertEquals(0, cache.size())
        assertEquals(0L, cache.currentBytes())
    }

    @Test
    fun weightedBoundedLruCacheRotatesOnWeightAndTrimsCleanly() {
        val cache = BoundedLruCache<String, String>(
            maxEntries = 1000,
            maxWeightBytes = 4096L, // generationWeightLimit = 2048
            weightOf = { k, v -> (k.length + v.length).toLong() * 2L },
        )

        // Insert 20 entries of ~256 bytes each -> should rotate well before 500 entries.
        val payload = "x".repeat(120)
        for (i in 0 until 20) {
            cache.put("key_$i", payload)
        }
        assertTrue(
            "Weight budget should bound total entries far below maxEntries (got ${cache.estimatedEntries()})",
            cache.estimatedEntries() <= 18,
        )

        // Oversized single entry exceeding generationWeightLimit is skipped cleanly.
        val huge = "y".repeat(3000)
        cache.put("huge", huge)
        assertNull(cache.get("huge"))

        val beforeTrim = cache.estimatedEntries()
        cache.trim(aggressive = false)
        assertTrue(
            "Moderate trim should drop cold/excess entries ($beforeTrim -> ${cache.estimatedEntries()})",
            cache.estimatedEntries() < beforeTrim,
        )

        cache.trim(aggressive = true)
        assertEquals(0, cache.estimatedEntries())
        assertEquals(0L, cache.estimatedHotWeightBytes())
    }

    @Test
    fun sharedMemoryCachesTrimAndClearAllReclaimDerivedCachesSafely() {
        try {
            // Populate multiple global :shared caches
            for (i in 0 until 25) {
                MessageMarkdownParser.parse("# 标题 $i\n**内容** $i")
                MessageFormatter.tokenizeRichText("测试消息 $i [Face: 14]", tokenizeUnicodeEmoji = true)
                PanguFormatter.spacing("测试Kotlin消息$i")
                ContactAlphabetIndex.computeSortKey("联系人$i")
                MediaCacheKey.stableUrlIdentity("https://gchat.qpic.cn/gchatpic_new/1/2-3-ABCDEF$i/0?term=2")
            }
            MediaVisualMetaCache.put("mk1", "https://example.com/1.png", DecodedMediaMeta(100, 100, false, false))
            MediaContentHashCache.putOriginalMd5("mk1", "https://example.com/1.png", "0123456789abcdef0123456789abcdef")
            VoiceMetadataCache.put("vk1", "https://example.com/1.amr", VoiceAnalysisResult(3200L, listOf(1, 4, 8)))

            assertTrue(MessageMarkdownParser.estimatedCacheEntriesForTest() > 0)
            assertTrue(MessageFormatter.estimatedCacheEntriesForTest() > 0)

            SharedMemoryCaches.trim(aggressive = false)
            SharedMemoryCaches.clearAll()

            assertEquals(0, MessageMarkdownParser.estimatedCacheEntriesForTest())
            assertEquals(0, MessageFormatter.estimatedCacheEntriesForTest())
            assertNull(MediaVisualMetaCache.get("mk1", "https://example.com/1.png"))
            assertNull(MediaContentHashCache.getOriginalMd5("mk1", "https://example.com/1.png"))
            assertNull(VoiceMetadataCache.get("vk1", "https://example.com/1.amr"))

            // Transparent recomputation after clearAll
            assertEquals(2, MessageMarkdownParser.parse("# 标题 1\n**内容** 1").size)
            assertEquals("测试 Kotlin 消息 1", PanguFormatter.spacing("测试Kotlin消息1"))
        } finally {
            SharedMemoryCaches.clearAll()
        }
    }

    @Test
    fun apngCodecParseStreamAndForEachFrameMatchExtractFramesByteForByte() {
        val apng = buildMultiFrameApng(frameCount = 6, ancillarySize = 2048)
        val legacySeq = ApngCodec.extractFrames(apng, maxFrames = 60)
        assertNotNull(legacySeq)
        val seq = legacySeq!!

        val stream = ApngCodec.parseStream(apng, maxFrames = 60)
        assertNotNull(stream)
        assertEquals(seq.canvasWidth, stream!!.canvasWidth)
        assertEquals(seq.canvasHeight, stream.canvasHeight)
        assertEquals(seq.numPlays, stream.numPlays)
        assertEquals(seq.frames.size, stream.frameCount)

        for (i in 0 until stream.frameCount) {
            val extracted = stream.extractFramePng(i)
            assertArrayEquals("Frame $i PNG bytes mismatch", seq.frames[i].pngBytes, extracted)
        }

        // Verify forEachFrame reuses one single scratch ByteArray across all frames with identical bytes.
        var firstBufRef: ByteArray? = null
        var seenHeaderCount = -1
        var seenFrames = 0
        val ok = ApngCodec.forEachFrame(
            bytes = apng,
            maxFrames = 60,
            onHeader = { w, h, plays, count ->
                assertEquals(seq.canvasWidth, w)
                assertEquals(seq.canvasHeight, h)
                assertEquals(seq.numPlays, plays)
                seenHeaderCount = count
            },
            onFrame = { idx, meta, buf, len ->
                if (firstBufRef == null) {
                    firstBufRef = buf
                } else {
                    assertSame("forEachFrame should reuse a single scratch ByteArray", firstBufRef, buf)
                }
                val expected = seq.frames[idx]
                assertEquals(expected.width, meta.width)
                assertEquals(expected.height, meta.height)
                assertEquals(expected.delayMs, meta.delayMs)
                assertEquals(expected.disposeOp, meta.disposeOp)
                assertEquals(expected.blendOp, meta.blendOp)
                assertEquals(expected.pngBytes.size, len)
                assertArrayEquals(expected.pngBytes, buf.copyOf(len))
                seenFrames++
            },
        )
        assertTrue(ok)
        assertEquals(seq.frames.size, seenHeaderCount)
        assertEquals(seq.frames.size, seenFrames)
    }

    @Test
    fun readBoundedBytesOrThrowHandlesChunkedAndExpectedSizePathsAccurately() {
        val sizes = intArrayOf(0, 1, 255, 65_536, 150_000)
        for (sz in sizes) {
            val source = ByteArray(sz) { (it * 31 + 7).toByte() }
            // Unknown expectedBytes (chunked path)
            val chunked = readBoundedBytesOrThrow(ByteArrayInputStream(source), sz.toLong(), "too large")
            assertArrayEquals("chunked mismatch for size=$sz", source, chunked)

            // Exact expectedBytes (1x path)
            val exact = readBoundedBytesOrThrow(
                input = ByteArrayInputStream(source),
                maxBytes = sz.toLong(),
                tooLargeMessage = "too large",
                expectedBytes = sz.toLong(),
            )
            assertArrayEquals("exact mismatch for size=$sz", source, exact)

            // Underestimated expectedBytes fallback
            if (sz > 10) {
                val under = readBoundedBytesOrThrow(
                    input = ByteArrayInputStream(source),
                    maxBytes = sz.toLong(),
                    tooLargeMessage = "too large",
                    expectedBytes = 10L,
                )
                assertArrayEquals("underestimated mismatch for size=$sz", source, under)
            }

            // Overestimated expectedBytes trim
            val over = readBoundedBytesOrThrow(
                input = ByteArrayInputStream(source),
                maxBytes = sz.toLong() + 100L,
                tooLargeMessage = "too large",
                expectedBytes = sz.toLong() + 50L,
            )
            assertArrayEquals("overestimated mismatch for size=$sz", source, over)

            // Boundary overflow throws
            if (sz > 0) {
                try {
                    readBoundedBytesOrThrow(ByteArrayInputStream(source), (sz - 1).toLong(), "limit hit")
                    fail("Expected BoundedReadLimitException for size=$sz")
                } catch (_: BoundedReadLimitException) {
                    // expected
                }
            }
        }
    }

    @Test
    fun streamingMediaUploadBodyMatchesLegacyJsonPayloadByteForByte() {
        val testLengths = intArrayOf(0, 1, 2, 3, 17, 49_151, 49_152, 49_153, 49_154, 130_005)
        for (len in testLengths) {
            val raw = ByteArray(len) { ((it * 73 + 19) and 0xFF).toByte() }
            val mime = "image/png"
            val caption = "caption with \"b64\":\"fake\" and __HIKARIA_STREAM_MEDIA_B64_0__ literal"
            val sentinel = BridgeClient.newStreamingMediaSentinel()
            val template = BridgeJsonMapper.buildSendMessagePayload(
                roomId = -123456L,
                content = caption,
                mediaBase64 = listOf(sentinel to mime),
                originalImage = true,
                clientMsgId = "pending-1",
            )
            val body = BridgeClient.createStreamingMediaJsonBody(
                payloadTemplate = template,
                sentinel = sentinel,
                mediaBytes = raw,
                mimeType = mime,
            )
            assertFalse("Streaming RequestBody must be retry-safe (isOneShot=false)", body.isOneShot())

            val buffer = Buffer()
            body.writeTo(buffer)
            val streamedBytes = buffer.readByteArray()
            assertEquals("contentLength mismatch for len=$len", streamedBytes.size.toLong(), body.contentLength())

            val expectedB64 = Base64.getEncoder().encodeToString(raw)
            val expectedJson = BridgeJsonMapper.buildSendMessagePayload(
                roomId = -123456L,
                content = caption,
                mediaBase64 = listOf("data:$mime;base64,$expectedB64" to mime),
                originalImage = true,
                clientMsgId = "pending-1",
            )
            val streamedJson = JSONObject(String(streamedBytes, StandardCharsets.UTF_8))
            assertEquals(expectedJson.getLong("roomId"), streamedJson.getLong("roomId"))
            assertEquals(expectedJson.getString("content"), streamedJson.getString("content"))
            assertEquals(
                expectedJson.getJSONArray("media").getJSONObject(0).getString("b64"),
                streamedJson.getJSONArray("media").getJSONObject(0).getString("b64"),
            )
        }
    }

    @Test
    fun stickerSyncCoordinatorUsesStreamingTransportMethodsWithoutLegacyByteArrays() = runBlocking {
        val tempRoot = Files.createTempDirectory("hikaria_sticker_stream_test").toFile()
        try {
            val stickersDir = File(tempRoot, "stickers").apply { mkdirs() }
            val baselineFile = File(tempRoot, "baseline.json")
            val localBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)
            File(stickersDir, "local.png").writeBytes(localBytes)
            val remoteBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 9, 8, 7, 6)

            val legacyDownloadCalls = AtomicInteger(0)
            val legacyUploadCalls = AtomicInteger(0)
            val streamDownloadCalls = AtomicInteger(0)
            val streamUploadCalls = AtomicInteger(0)

            val transport = object : StickerSyncTransport {
                override suspend fun requestToken(): Result<String> = Result.success("tok")
                override suspend fun fetchManifest(): Result<StickerSyncManifest> = Result.success(
                    StickerSyncManifest(
                        revision = 1L,
                        files = listOf(StickerSyncFileMeta("remote.png", "deadbeef", remoteBytes.size.toLong(), 1000L)),
                        dirs = emptyList(),
                    ),
                )
                override suspend fun createDirs(dirs: List<String>): Result<Unit> = Result.success(Unit)
                override suspend fun deleteEntries(paths: List<String>, dirs: List<String>): Result<Unit> = Result.success(Unit)
                override suspend fun downloadFile(token: String, relPath: String): Result<DownloadedStickerPayload> {
                    legacyDownloadCalls.incrementAndGet()
                    return Result.success(DownloadedStickerPayload(remoteBytes, 1000L))
                }
                override suspend fun uploadFile(token: String, relPath: String, bytes: ByteArray, mtime: Long): Result<StickerSyncFileMeta> {
                    legacyUploadCalls.incrementAndGet()
                    return Result.success(StickerSyncFileMeta(relPath, "abc", bytes.size.toLong(), mtime))
                }
                override suspend fun downloadFileToFile(
                    token: String,
                    relPath: String,
                    destFile: File,
                    maxBytes: Long,
                ): Result<Pair<String, Long?>> {
                    streamDownloadCalls.incrementAndGet()
                    destFile.writeBytes(remoteBytes)
                    return Result.success("" to 1000L)
                }
                override suspend fun uploadFileFromFile(
                    token: String,
                    relPath: String,
                    file: File,
                    mtime: Long,
                ): Result<StickerSyncFileMeta> {
                    streamUploadCalls.incrementAndGet()
                    assertArrayEquals(localBytes, file.readBytes())
                    return Result.success(StickerSyncFileMeta(relPath, "abc", file.length(), mtime))
                }
            }

            val coordinator = StickerSyncCoordinator(stickersDir, baselineFile)
            val result = coordinator.syncOnce("http://127.0.0.1:6789", transport)
            assertTrue(result.ok)
            assertEquals(1, result.uploaded)
            assertEquals(1, result.downloaded)
            assertEquals(0, legacyDownloadCalls.get())
            assertEquals(0, legacyUploadCalls.get())
            assertEquals(1, streamDownloadCalls.get())
            assertEquals(1, streamUploadCalls.get())
            assertArrayEquals(remoteBytes, File(stickersDir, "remote.png").readBytes())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun selectInactiveRoomsToEvictProtectsActiveAiPendingAndRecency() {
        fun m(id: String, roomId: Long, time: Long, status: SendStatus = SendStatus.SENT) = Message(
            id = id,
            roomId = roomId,
            senderId = 1L,
            username = "u",
            content = "c",
            timestamp = "10:00",
            time = time,
            sendStatus = status,
        )

        val aiRoom = AiAssistantIds.PRIMARY_ROOM_ID
        val messagesByRoom = mapOf(
            1L to listOf(m("m1", 1L, 100L)), // selected
            2L to listOf(m("pending-1", 2L, 50L, SendStatus.SENDING)), // pending SENDING -> protected
            3L to listOf(m("pending-2", 3L, 40L, SendStatus.FAILED)), // pending FAILED -> protected
            aiRoom to listOf(m("ai-1", aiRoom, 30L)), // virtual AI -> protected
            4L to listOf(m("m4", 4L, 500L)), // recent inactive
            5L to listOf(m("m5", 5L, 400L)), // inactive
            6L to listOf(m("m6", 6L, 200L)), // oldest inactive
            7L to listOf(m("m7", 7L, 300L)), // explicitly protected
        )

        val evicted = MessageWindowReducer.selectInactiveRoomsToEvict(
            messagesByRoom = messagesByRoom,
            selectedRoomId = 1L,
            maxRetainedRooms = 6, // 5 protected (1, 2, 3, aiRoom, 7) -> 1 remaining slot -> keep room 4, evict 5 & 6
            roomRecencyOrder = listOf(4L, 5L, 6L),
            protectedRoomIds = setOf(7L),
        )
        assertEquals(setOf(5L, 6L), evicted)
    }

    @Test
    fun voiceCallControllerCloseReleasesMediaEngineAndCapsPendingIce() {
        val releasedCount = AtomicInteger(0)
        val stoppedCount = AtomicInteger(0)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val transport = object : VoiceSignalingTransport {
                override suspend fun getStatus(): VoiceSidecarStatus? = null
                override suspend fun getIceServers(): List<VoiceIceServer> = emptyList()
                override suspend fun getLoginQr(): Pair<Boolean, String?> = false to null
                override suspend fun dial(peerUin: Long): Result<String> = Result.success("call-1")
                override suspend fun accept(callId: String): Result<String> = Result.success(callId)
                override suspend fun reject(callId: String): Result<Unit> = Result.success(Unit)
                override suspend fun hangup(callId: String?): Result<Unit> = Result.success(Unit)
                override suspend fun setMute(muted: Boolean): Result<Boolean> = Result.success(muted)
                override suspend fun sendSignal(signal: VoiceSignalMessage): Result<Unit> = Result.success(Unit)
            }
            val engine = object : VoiceMediaEngine {
                override suspend fun startOffer(
                    callId: String,
                    iceServers: List<VoiceIceServer>,
                    onLocalOffer: (String) -> Unit,
                    onLocalIce: (String, String?, Int?) -> Unit,
                    onQualityUpdate: (VoiceCallQuality) -> Unit,
                    onMediaError: (String) -> Unit,
                ) = Unit
                override fun applyRemoteAnswer(sdp: String) = Unit
                override fun addRemoteIceCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int?) = Unit
                override fun setMuted(muted: Boolean) = Unit
                override fun setAudioRoute(route: VoiceAudioRoute) = Unit
                override fun playRingtone() = Unit
                override fun playRingback() = Unit
                override fun stopTones() = Unit
                override fun stopSession() {
                    stoppedCount.incrementAndGet()
                }
                override fun release() {
                    releasedCount.incrementAndGet()
                }
            }

            val controller = VoiceCallController(scope = scope, transport = transport, mediaEngine = engine)
            controller.updateSidecarStatus(VoiceSidecarStatus(enabled = true, connected = true, ntqqLoggedIn = true))
            controller.dial(peerUin = 10001L, peerName = "Peer", avatarUrl = "")
            for (i in 0 until 200) {
                controller.onSignal(
                    VoiceSignalMessage(
                        callId = "call-1",
                        type = "ice",
                        candidate = "cand-$i",
                    ),
                )
            }
            assertTrue(
                "pendingIce must stay bounded (got ${controller.pendingIceCountForTest()})",
                controller.pendingIceCountForTest() <= VoiceCallController.MAX_PENDING_ICE_CANDIDATES,
            )

            controller.close()
            assertEquals(0, controller.pendingIceCountForTest())
            assertTrue(stoppedCount.get() >= 1)
            assertEquals(1, releasedCount.get())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun trackersEnforceBoundsAndDissolveFromPixelsHandlesSparseRows() {
        val sendTracker = OutgoingSendTracker()
        for (room in 1L..90L) {
            sendTracker.recordClaimedServerMessageId(room, "srv-$room")
        }
        assertTrue(sendTracker.trackedRoomCountForTest() <= 64)
        for (i in 1..180) {
            val pid = "pending-1-$i"
            val tok = sendTracker.registerInitial(1L, pid, emptyList())
            sendTracker.markLocalFailure(pid, tok)
        }
        assertTrue(sendTracker.recordCountForTest() <= 128)

        val mentionTracker = MentionJumpTracker()
        for (i in 1..1300) {
            mentionTracker.markConsumed("msg-$i")
        }
        assertTrue(mentionTracker.consumedCountForTest() <= 1024)

        val hashTracker = PendingUploadHashTracker()
        for (i in 1..300) {
            hashTracker.register("hash-$i", 1L, "pending-$i")
        }
        assertTrue(hashTracker.trackedPendingCountForTest() <= 256)
        hashTracker.clear()
        assertEquals(0, hashTracker.trackedPendingCountForTest())

        // Sparse row: 400x100 transparent row with a small 20x20 opaque bubble at (300, 40)
        val w = 400
        val h = 100
        val pixels = IntArray(w * h)
        for (y in 40 until 60) {
            for (x in 300 until 320) {
                pixels[y * w + x] = 0xFF336699.toInt()
            }
        }
        val batch = DissolveParticleBatch.fromPixels(
            pixels = pixels,
            width = w,
            height = h,
            originX = 10f,
            originY = 20f,
            density = 1f,
            maxParticles = 1000,
            seed = 0.5f,
        )
        assertNotNull(batch)
        assertEquals(400, batch!!.particleCount)

        val dissolveController = MessageDissolveController()
        for (i in 1..100) {
            dissolveController.registerReplacementReveal("k-$i")
        }
        assertTrue(dissolveController.revealingNoticeKeys.size <= 64)
        dissolveController.clear()
        assertTrue(dissolveController.revealingNoticeKeys.isEmpty())
    }

    @Test
    fun byteBudgetLruCachePreservesExistingEntriesOnOversizedPutWhenMinEntriesZero() {
        val evictedKeys = ArrayList<String>()
        val cache = ByteBudgetLruCache<String, ByteArray>(
            maxBytes = 100L,
            minEntries = 0,
            sizeOf = { _, v -> v.size.toLong() },
            onEvicted = { k, _ -> evictedKeys.add(k) },
        )

        cache.put("a", ByteArray(40))
        cache.put("b", ByteArray(40))
        assertEquals(2, cache.size())
        assertEquals(80L, cache.currentBytes())

        // Oversized new key must NOT wipe existing cached entries.
        assertNull(cache.put("huge", ByteArray(150)))
        assertEquals(2, cache.size())
        assertEquals(80L, cache.currentBytes())
        assertNotNull(cache.get("a"))
        assertNotNull(cache.get("b"))
        assertNull(cache.get("huge"))
        assertTrue(evictedKeys.isEmpty())

        // Oversized overwrite of existing key removes only that key and fires onEvicted for the old value.
        assertNotNull(cache.put("a", ByteArray(150)))
        assertEquals(1, cache.size())
        assertEquals(40L, cache.currentBytes())
        assertNull(cache.get("a"))
        assertNotNull(cache.get("b"))
        assertEquals(listOf("a"), evictedKeys)

        // getOrPut with oversized computed value returns it untouched without wiping "b".
        val hugeVal = ByteArray(200)
        val returned = cache.getOrPut("huge2") { hugeVal }
        assertSame(hugeVal, returned)
        assertEquals(1, cache.size())
        assertEquals(40L, cache.currentBytes())
        assertNotNull(cache.get("b"))

        // maxEntries cap evicts LRU even when under byte budget.
        val entryCapped = ByteBudgetLruCache<String, ByteArray>(
            maxBytes = 10_000L,
            minEntries = 0,
            sizeOf = { _, v -> v.size.toLong() },
            maxEntries = 2,
        )
        entryCapped.put("k1", ByteArray(10))
        entryCapped.put("k2", ByteArray(10))
        entryCapped.put("k3", ByteArray(10))
        assertEquals(2, entryCapped.size())
        assertNull(entryCapped.get("k1"))
        assertNotNull(entryCapped.get("k2"))
        assertNotNull(entryCapped.get("k3"))
    }

    @Test
    fun readBoundedStringOrThrowEnforcesLimitAndHandlesBomAndCharset() {
        assertEquals("", readBoundedStringOrThrow(null, 16L))

        val okBody = "hello".toResponseBody("text/plain; charset=utf-8".toMediaType())
        assertEquals("hello", readBoundedStringOrThrow(okBody, 5L, "too big"))

        val overBody = "hello!".toResponseBody("text/plain; charset=utf-8".toMediaType())
        try {
            readBoundedStringOrThrow(overBody, 5L, "too big")
            fail("Expected BoundedReadLimitException")
        } catch (_: BoundedReadLimitException) {
            // expected
        }

        // UTF-8 BOM stripped cleanly like OkHttp ResponseBody.string()
        val utf8Payload = "你好Hikaria".toByteArray(Charsets.UTF_8)
        val withBom = ByteArray(3 + utf8Payload.size).apply {
            this[0] = 0xEF.toByte()
            this[1] = 0xBB.toByte()
            this[2] = 0xBF.toByte()
            System.arraycopy(utf8Payload, 0, this, 3, utf8Payload.size)
        }
        val bomBody = withBom.toResponseBody("application/json".toMediaType())
        assertEquals("你好Hikaria", readBoundedStringOrThrow(bomBody, 128L))

        // Explicit UTF-16BE charset respected
        val utf16Bytes = "Hi!".toByteArray(Charsets.UTF_16BE)
        val utf16Body = utf16Bytes.toResponseBody("text/plain; charset=UTF-16BE".toMediaType())
        assertEquals("Hi!", readBoundedStringOrThrow(utf16Body, 128L))
    }

    @Test
    fun gifStreamSanitizerInspectFileAndRepairFileToMatchByteArraySanitizer() {
        val tempDir = Files.createTempDirectory("hikaria_gif_stream_test").toFile()
        try {
            val validGif = buildMinimalTwoFrameGif()
            val missingTrailerGif = validGif.copyOf(validGif.size - 1)
            val truncatedTrailingFrameGif = missingTrailerGif + byteArrayOf(0x2C, 0x00, 0x00, 0x01)

            val validFile = File(tempDir, "valid.gif").apply { writeBytes(validGif) }
            val missingFile = File(tempDir, "missing.gif").apply { writeBytes(missingTrailerGif) }
            val truncatedFile = File(tempDir, "truncated.gif").apply { writeBytes(truncatedTrailingFrameGif) }
            val notGifFile = File(tempDir, "not.png").apply { writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) }
            val zeroFrameFile = File(tempDir, "zero.gif").apply { writeBytes(validGif.copyOf(19)) }

            val validRes = GifStreamSanitizer.inspectFile(validFile)
            assertEquals(GifInspectStatus.VALID, validRes.status)
            assertEquals(2, validRes.completeFrames)
            assertFalse(GifStreamSanitizer.repairFileTo(validFile, File(tempDir, "valid_out.gif")))

            val missingRes = GifStreamSanitizer.inspectFile(missingFile)
            assertEquals(GifInspectStatus.NEEDS_REPAIR, missingRes.status)
            assertEquals(2, missingRes.completeFrames)

            val repairedOut = File(tempDir, "missing_repaired.gif")
            assertTrue(GifStreamSanitizer.repairFileTo(missingFile, repairedOut))
            assertArrayEquals(
                GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(missingTrailerGif),
                repairedOut.readBytes(),
            )
            assertEquals(GifInspectStatus.VALID, GifStreamSanitizer.inspectFile(repairedOut).status)

            // In-place atomic repair on truncated trailing frame
            val truncRes = GifStreamSanitizer.inspectFile(truncatedFile)
            assertEquals(GifInspectStatus.NEEDS_REPAIR, truncRes.status)
            assertEquals(2, truncRes.completeFrames)
            assertTrue(GifStreamSanitizer.repairFileTo(truncatedFile, truncatedFile, truncRes))
            assertArrayEquals(
                GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(truncatedTrailingFrameGif),
                truncatedFile.readBytes(),
            )
            assertEquals(GifInspectStatus.VALID, GifStreamSanitizer.inspectFile(truncatedFile).status)

            assertEquals(GifInspectStatus.NOT_GIF, GifStreamSanitizer.inspectFile(notGifFile).status)
            assertEquals(GifInspectStatus.UNREPAIRABLE, GifStreamSanitizer.inspectFile(zeroFrameFile).status)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun apngCodecFileStreamAndForEachFrameFileMatchExtractFramesAndCloseCleanly() {
        val tempDir = Files.createTempDirectory("hikaria_apng_file_test").toFile()
        try {
            val apngBytes = buildMultiFrameApng(frameCount = 8, ancillarySize = 4096)
            val apngFile = File(tempDir, "sample.apng").apply { writeBytes(apngBytes) }
            val expectedSeq = ApngCodec.extractFrames(apngBytes, maxFrames = 60)!!

            val fileStream = ApngCodec.parseStream(apngFile, maxFrames = 60)
            assertNotNull(fileStream)
            fileStream!!.use { s ->
                assertEquals(expectedSeq.canvasWidth, s.canvasWidth)
                assertEquals(expectedSeq.canvasHeight, s.canvasHeight)
                assertEquals(expectedSeq.numPlays, s.numPlays)
                assertEquals(expectedSeq.frames.size, s.frameCount)
                for (i in 0 until s.frameCount) {
                    assertArrayEquals("FileStream frame $i mismatch", expectedSeq.frames[i].pngBytes, s.extractFramePng(i))
                }
            }
            // Closed stream must reject further reads cleanly.
            try {
                fileStream.extractFramePng(0)
                fail("Expected IllegalStateException after close()")
            } catch (_: IllegalStateException) {
                // expected
            }

            var firstBufRef: ByteArray? = null
            var seenFrames = 0
            val streamedOk = ApngCodec.forEachFrame(
                file = apngFile,
                maxFrames = 60,
                onFrame = { idx, meta, buf, len ->
                    if (firstBufRef == null) firstBufRef = buf else assertSame(firstBufRef, buf)
                    assertEquals(expectedSeq.frames[idx].delayMs, meta.delayMs)
                    assertArrayEquals(expectedSeq.frames[idx].pngBytes, buf.copyOf(len))
                    seenFrames++
                },
            )
            assertTrue(streamedOk)
            assertEquals(expectedSeq.frames.size, seenFrames)

            // Non-APNG file must return null and close its file descriptor immediately (deletable on Windows).
            val notApngFile = File(tempDir, "not_apng.bin").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9)) }
            assertNull(ApngCodec.parseStream(notApngFile))
            assertTrue("Non-APNG file handle must be closed immediately", notApngFile.delete())
            assertTrue("Closed APNG file handle must be deletable", apngFile.delete())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun voiceWaveformCodecStreamingWavCompactWaveformAndRecordedPayloadMatchExact() {
        val tempDir = Files.createTempDirectory("hikaria_wav_stream_test").toFile()
        try {
            val sampleRate = 24_000
            val frameCounts = intArrayOf(37, 100, 12_345)
            val configs = listOf(16 to 1, 16 to 2, 8 to 1, 8 to 2)
            for (frames in frameCounts) {
                for ((bits, channels) in configs) {
                    val wavBytes = buildSyntheticPcmWav(frames, sampleRate, bits, channels)
                    val wavFile = File(tempDir, "wav_${frames}_${bits}_${channels}.wav").apply { writeBytes(wavBytes) }
                    val legacyPcm = VoiceWaveformCodec.parseWavPcm16(wavBytes)!!
                    val legacyWave = VoiceWaveformCodec.computeWaveformFromPcm16(legacyPcm.samples, barCount = 100)
                    val streamed = VoiceWaveformCodec.analyzeWavFile(wavFile, barCount = 100)
                    assertNotNull(streamed)
                    assertEquals("duration mismatch ($frames,$bits,$channels)", legacyPcm.durationMs, streamed!!.durationMs)
                    assertEquals("waveform mismatch ($frames,$bits,$channels)", legacyWave, streamed.waveform)
                    assertTrue(streamed.waveform is CompactWaveformList)
                    assertEquals(legacyWave.hashCode(), streamed.waveform.hashCode())
                }
            }

            // Direct PCM16 byte waveform matches ShortArray path
            val monoShorts = ShortArray(4096) { i -> (sin(i * 0.05) * 12000.0).toInt().toShort() }
            val monoBytes = VoiceWaveformCodec.pcm16ShortsToBytes(monoShorts)
            assertEquals(
                VoiceWaveformCodec.computeWaveformFromPcm16(monoShorts, barCount = 100),
                VoiceWaveformCodec.computeWaveformFromPcm16Bytes(monoBytes, barCount = 100),
            )

            // CompactWaveformList equality/hashCode parity with standard List<Int>
            val compact = CompactWaveformList(byteArrayOf(0, 5, 17, 31))
            val boxed = listOf(0, 5, 17, 31)
            assertEquals(boxed, compact)
            assertEquals(compact, boxed)
            assertEquals(boxed.hashCode(), compact.hashCode())

            // RecordedVoicePayload drops duplicate ShortArray when backed by valid WAV and decodes on demand
            val validWav = VoiceWaveformCodec.encodePcm16MonoWav(monoBytes, sampleRate)
            val wave = VoiceWaveformCodec.computeWaveformFromPcm16Bytes(monoBytes, barCount = 100)
            val durationMs = (monoShorts.size.toLong() * 1000L) / sampleRate.toLong()
            val payload5 = RecordedVoicePayload(
                wavBytes = validWav,
                mimeType = "audio/wav",
                durationMs = durationMs,
                waveform = wave,
                pcm = DecodedPcm(monoShorts, sampleRate, durationMs),
            )
            val payload4 = RecordedVoicePayload(
                wavBytes = validWav,
                mimeType = "audio/wav",
                durationMs = durationMs,
                waveform = wave,
            )
            assertEquals(payload5, payload4)
            assertEquals(payload5.hashCode(), payload4.hashCode())
            assertArrayEquals(monoShorts, payload4.pcm.samples)
            assertEquals(sampleRate, payload4.pcm.sampleRate)

            // Non-WAV custom bytes still preserve explicit pcm
            val customPcm = DecodedPcm(shortArrayOf(10, -20, 30), 16_000, 1L)
            val rawPayload = RecordedVoicePayload(
                wavBytes = byteArrayOf(1, 2, 3, 4),
                mimeType = "audio/amr",
                durationMs = 1L,
                waveform = compact,
                pcm = customPcm,
            )
            assertEquals(customPcm, rawPayload.pcm)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun lazyCatalogsAndMarkdownTexTablesPreserveExactParity() {
        // QqFaceCatalog bitset + lazy dense arrays
        assertTrue(QqFaceCatalog.hasAsset(14))
        assertFalse(QqFaceCatalog.hasAsset(999))
        assertEquals("file:///android_asset/faces/014.webp", QqFaceCatalog.assetUri(14))
        assertEquals("[微笑]", QqFaceCatalog.formatBracketName(14))
        assertTrue(QqFaceCatalog.isSuperEmoji(319))
        assertTrue(QqFaceCatalog.superEmojiIds.isNotEmpty())

        // QqReactionCatalog lazy lists
        assertEquals(7, QqReactionCatalog.defaultQuickChoices.size)
        assertEquals(QqReactionCatalog.unicodeReactionCodePoints.size, QqReactionCatalog.unicodeChoices.size)
        assertEquals(QqFaceCatalog.superEmojiIds.size, QqReactionCatalog.superEmojiChoices.size)
        assertTrue(QqReactionCatalog.qqFaceChoices.isNotEmpty())

        // AnimatedEmojiCatalog primitive binary search + multi-codepoint map
        assertEquals("1f600", AnimatedEmojiCatalog.resolveCodepoint("\uD83D\uDE00"))
        assertEquals("2764_fe0f", AnimatedEmojiCatalog.resolveCodepoint("\u2764\uFE0F"))
        assertEquals("00a9_fe0f", AnimatedEmojiCatalog.resolveCodepoint("\u00A9\uFE0F\uFE0F"))
        assertEquals("1f44d_1f3fb", AnimatedEmojiCatalog.resolveCodepoint("\uD83D\uDC4D\uD83C\uDFFB"))
        assertEquals("2764_fe0f_200d_1f525", AnimatedEmojiCatalog.resolveCodepoint("\u2764\uFE0F\u200D\uD83D\uDD25"))
        assertEquals("1f602", AnimatedEmojiCatalog.resolveReactionCodepoint("128514", 2))
        assertTrue(AnimatedEmojiCatalog.containsAnimatedEmoji("hi \uD83D\uDD25"))

        // MessageMarkdownParser lazy TeX tables
        val mathBlocks = MessageMarkdownParser.parse("$$\n\\frac{\\alpha + \\beta}{\\sqrt{x^2 + 1}} \\le \\infty\n$$")
        assertEquals(1, mathBlocks.size)
        assertTrue(mathBlocks[0] is MarkdownBlock.DisplayMath)
    }

    @Test
    fun searchMatchersScreenshotAnonymizerAndAlphabetSortKeyPreserveParity() {
        // ContactAlphabetIndex shares primaryKey === compactPinyin for pure ASCII names
        val asciiKey = ContactAlphabetIndex.computeSortKey("Alice")
        assertEquals("alice", asciiKey.primaryKey)
        assertSame(asciiKey.primaryKey, asciiKey.compactPinyin)

        val cjkKey = ContactAlphabetIndex.computeSortKey("张三")
        assertEquals("zhang san", cjkKey.primaryKey)
        assertEquals("zhangsan", cjkKey.compactPinyin)
        assertEquals("zs", cjkKey.initials)

        // UserSearchMatcher two-pass pre-filter preserves cross-source merge semantics
        val contacts = listOf(
            ContactItem(id = 1001L, name = "RealName", remark = "Boss"),
            ContactItem(id = 1002L, name = "Other", remark = ""),
        )
        val members = listOf(
            GroupMember(userId = 1001L, nickname = "Nick1", card = "DevLead"),
            GroupMember(userId = 1003L, nickname = "SoloMember", card = "QA"),
        )
        val byCard = UserSearchMatcher.searchUserCandidates("DevLead", contacts, emptyList(), members)
        assertEquals(1, byCard.size)
        assertEquals(1001L, byCard[0].userId)
        assertEquals("Boss", byCard[0].remark)
        assertEquals("Boss", byCard[0].displayName)
        assertEquals("DevLead", byCard[0].card)

        val byRemark = UserSearchMatcher.searchUserCandidates("Boss", contacts, emptyList(), members)
        assertEquals(1, byRemark.size)
        assertEquals("DevLead", byRemark[0].card)

        // RoomListSearchEngine merges rooms & contacts and groups messages cleanly
        val rooms = listOf(
            Room(roomId = 1001L, roomName = "RealName", utime = 5000L),
            Room(roomId = -2001L, roomName = "Dev Group", utime = 4000L),
        )
        val searchRes = RoomListSearchEngine.search("Boss", rooms, contacts)
        assertEquals(1, searchRes.contacts.size)
        assertEquals(1001L, searchRes.contacts[0].id)
        assertTrue(searchRes.groups.isEmpty())

        val msg = Message(
            id = "m1",
            roomId = -2001L,
            senderId = 1001L,
            username = "RealName",
            content = "hello",
            timestamp = "10:00",
            time = 5000L,
        )
        val grouped = RoomListSearchEngine.groupMessagesByRoom(listOf(msg), rooms, contacts)
        assertEquals(1, grouped.size)
        assertEquals("Dev Group", grouped[0].roomName)

        // ChatScreenshotFormatter pre-filtered system notice anonymization
        val sysMsgHit = Message(
            id = "s1",
            roomId = -2001L,
            senderId = 0L,
            username = "",
            content = "RealName 撤回了一条消息",
            timestamp = "10:01",
            time = 5001L,
            system = true,
        )
        val sysMsgMiss = Message(
            id = "s2",
            roomId = -2001L,
            senderId = 0L,
            username = "",
            content = "全员禁言已开启",
            timestamp = "10:02",
            time = 5002L,
            system = true,
        )
        val shot = ChatScreenshotFormatter.prepare(
            messages = listOf(msg, sysMsgHit, sysMsgMiss),
            allMessagesById = emptyMap(),
            roomName = "Dev Group",
            isGroup = true,
            selfUin = 9999L,
            selfNick = "Me",
            anonymize = true,
            knownMemberNamesByUin = mapOf(
                1001L to listOf("RealName"),
                1002L to listOf("UnusedMemberA"),
                1003L to listOf("UnusedMemberB"),
            ),
        )
        assertFalse(shot.messages[1].content.contains("RealName"))
        assertTrue(shot.messages[1].content.contains("撤回了一条消息"))
        assertEquals("全员禁言已开启", shot.messages[2].content)
    }

    @Test
    fun bridgeClientCreateCancellableAckDropsHandlerOnCancellationAndInvokesAtMostOnce() = runBlocking {
        // 1. Cancelled coroutine drops callback so late Ack.call() is a no-op
        var cancelledAck: Ack? = null
        val cancelledCallbackHits = AtomicInteger(0)
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            suspendCancellableCoroutine<String> { cont ->
                cancelledAck = BridgeClient.createCancellableAck(cont) { args ->
                    cancelledCallbackHits.incrementAndGet()
                    if (cont.isActive) cont.resume(args.firstOrNull()?.toString().orEmpty())
                }
            }
        }
        assertNotNull(cancelledAck)
        job.cancel()
        cancelledAck!!.call("late_reply")
        assertEquals(0, cancelledCallbackHits.get())

        // 2. Normal completion invokes callback once and ignores duplicate ack deliveries
        var normalAck: Ack? = null
        val normalCallbackHits = AtomicInteger(0)
        var resumedValue: String? = null
        val normalJob = launch(start = CoroutineStart.UNDISPATCHED) {
            resumedValue = suspendCancellableCoroutine { cont ->
                normalAck = BridgeClient.createCancellableAck(cont) { args ->
                    normalCallbackHits.incrementAndGet()
                    if (cont.isActive) cont.resume(args.firstOrNull()?.toString().orEmpty())
                }
            }
        }
        assertNotNull(normalAck)
        normalAck!!.call("first")
        normalAck!!.call("duplicate")
        normalJob.join()
        assertEquals("first", resumedValue)
        assertEquals(1, normalCallbackHits.get())
    }

    @Test
    fun wave3StreamingMarkdownNoCacheWarmVoiceTrimAndOffMainHttpEvict() {
        try {
            // 1. MessageMarkdownParser.parse(..., cacheResult = false) skips parseCache insertion & eviction
            SharedMemoryCaches.clearAll()
            val settledSource = "# Settled Heading\n\n**Keep me cached**"
            val settledFirst = MessageMarkdownParser.parse(settledSource)
            assertEquals(1, MessageMarkdownParser.estimatedCacheEntriesForTest())

            val nonCachedSame = MessageMarkdownParser.parse(settledSource, cacheResult = false)
            assertEquals(settledFirst, nonCachedSame)
            for (i in 1..300) {
                val streamingPrefix = "# Streaming\n\n" + "token ".repeat(i % 40 + 1) + "#$i"
                val blocks = MessageMarkdownParser.parse(streamingPrefix, cacheResult = false)
                assertTrue(blocks.isNotEmpty())
            }
            assertEquals(
                "Streaming cacheResult=false parses must not pollute parseCache",
                1,
                MessageMarkdownParser.estimatedCacheEntriesForTest(),
            )
            assertSame(
                "Settled Markdown AST must survive streaming prefixes intact",
                settledFirst,
                MessageMarkdownParser.parse(settledSource),
            )

            // 2. VoiceMetadataCache.trim(aggressive = true) retains hot compact waveforms; clearAll() wipes 100%
            VoiceMetadataCache.clear()
            val sampleWave = CompactWaveformList(ByteArray(100) { ((it % 31) + 1).toByte() })
            for (i in 0 until 180) {
                VoiceMetadataCache.put(
                    cacheKey = "voice_key_$i",
                    url = "https://example.com/voice_$i.amr",
                    result = VoiceAnalysisResult(durationMs = 2000L + i, waveform = sampleWave),
                )
            }
            SharedMemoryCaches.trim(aggressive = true)
            val retainedAfterAggressive = VoiceMetadataCache.estimatedEntriesForTest()
            assertTrue(
                "Aggressive trim should retain hot waveforms (1..${VoiceMetadataCache.AGGRESSIVE_RETAIN_ENTRIES}, got $retainedAfterAggressive)",
                retainedAfterAggressive in 1..VoiceMetadataCache.AGGRESSIVE_RETAIN_ENTRIES,
            )

            // Small active viewport (12 voice bubbles) is retained 100% across aggressive trim
            VoiceMetadataCache.clear()
            for (i in 0 until 12) {
                VoiceMetadataCache.put(
                    cacheKey = "vis_voice_$i",
                    url = "https://example.com/vis_$i.amr",
                    result = VoiceAnalysisResult(durationMs = 3000L + i, waveform = sampleWave),
                )
            }
            SharedMemoryCaches.trim(aggressive = true)
            for (i in 0 until 12) {
                assertNotNull(
                    "Visible hot voice bubble $i must remain cached after aggressive trim",
                    VoiceMetadataCache.get("vis_voice_$i", "https://example.com/vis_$i.amr"),
                )
            }

            // Account switch / clearAll() still clears 100% of VoiceMetadataCache
            SharedMemoryCaches.clearAll()
            assertEquals(0, VoiceMetadataCache.estimatedEntriesForTest())
            assertNull(VoiceMetadataCache.get("vis_voice_0", "https://example.com/vis_0.amr"))

            // 3. Dedicated off-main HTTP idle eviction entrypoint is callable safely
            SharedMemoryCaches.evictIdleHttpConnections()
        } finally {
            SharedMemoryCaches.clearAll()
        }
    }

    private fun buildMinimalTwoFrameGif(): ByteArray {
        val out = ByteArrayOutputStream()
        // Header: GIF89a
        out.write("GIF89a".toByteArray(StandardCharsets.US_ASCII))
        // Logical Screen Descriptor: 1x1, GCT flag = 1, 2 colors (size=0 -> 6 bytes GCT)
        out.write(byteArrayOf(0x01, 0x00, 0x01, 0x00, 0x80.toByte(), 0x00, 0x00))
        // Global Color Table (6 bytes)
        out.write(byteArrayOf(0, 0, 0, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
        // Frame 1 + Frame 2
        repeat(2) {
            // GCE extension (0x21 0xF9 len=4 data[4] term=0)
            out.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x00, 0x0A, 0x00, 0x00, 0x00))
            // Image descriptor (0x2C left=0 top=0 w=1 h=1 packed=0)
            out.write(byteArrayOf(0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0))
            // LZW min code size = 2, sub-block len = 2, 2 data bytes, block terminator = 0
            out.write(byteArrayOf(0x02, 0x02, 0x4C, 0x01, 0x00))
        }
        // Trailer
        out.write(0x3B)
        return out.toByteArray()
    }

    private fun buildSyntheticPcmWav(
        frameCount: Int,
        sampleRate: Int,
        bitsPerSample: Int,
        channels: Int,
    ): ByteArray {
        val bytesPerSample = bitsPerSample / 8
        val blockAlign = bytesPerSample * channels
        val dataSize = frameCount * blockAlign
        val byteRate = sampleRate * blockAlign
        val out = ByteArray(44 + dataSize)
        fun putIntLE(off: Int, v: Int) {
            out[off] = (v and 0xFF).toByte()
            out[off + 1] = ((v ushr 8) and 0xFF).toByte()
            out[off + 2] = ((v ushr 16) and 0xFF).toByte()
            out[off + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        fun putShortLE(off: Int, v: Int) {
            out[off] = (v and 0xFF).toByte()
            out[off + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        "RIFF".toByteArray(StandardCharsets.US_ASCII).copyInto(out, 0)
        putIntLE(4, 36 + dataSize)
        "WAVE".toByteArray(StandardCharsets.US_ASCII).copyInto(out, 8)
        "fmt ".toByteArray(StandardCharsets.US_ASCII).copyInto(out, 12)
        putIntLE(16, 16)
        putShortLE(20, 1)
        putShortLE(22, channels)
        putIntLE(24, sampleRate)
        putIntLE(28, byteRate)
        putShortLE(32, blockAlign)
        putShortLE(34, bitsPerSample)
        "data".toByteArray(StandardCharsets.US_ASCII).copyInto(out, 36)
        putIntLE(40, dataSize)

        var off = 44
        for (i in 0 until frameCount) {
            val env = if ((i / 17) % 3 == 0) 0.0 else 0.7
            val left = (sin(i * 0.13) * env * 18000.0).toInt().coerceIn(-32768, 32767)
            val right = (sin(i * 0.21) * env * 14000.0).toInt().coerceIn(-32768, 32767)
            if (bitsPerSample == 16) {
                putShortLE(off, left)
                off += 2
                if (channels == 2) {
                    putShortLE(off, right)
                    off += 2
                }
            } else {
                out[off++] = (((left shr 8) + 128).coerceIn(0, 255)).toByte()
                if (channels == 2) {
                    out[off++] = (((right shr 8) + 128).coerceIn(0, 255)).toByte()
                }
            }
        }
        return out
    }

    private fun buildMultiFrameApng(frameCount: Int, ancillarySize: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        val ihdr = ByteArray(13).apply {
            this[3] = 2 // width = 2
            this[7] = 2 // height = 2
            this[8] = 8 // bit depth
            this[9] = 6 // RGBA
        }
        writeChunk(out, "IHDR", ihdr)
        writeChunk(out, "iCCP", ByteArray(ancillarySize) { (it and 0x7F).toByte() })
        val actl = ByteArray(8).apply {
            this[3] = frameCount.toByte()
        }
        writeChunk(out, "acTL", actl)

        val zlibPixels = compress2x2Rgba()
        var seq = 0
        for (i in 0 until frameCount) {
            writeChunk(out, "fcTL", buildFctl(seq++, 2, 2, 0, 0, 5, 100, 0, 0))
            if (i == 0) {
                writeChunk(out, "IDAT", zlibPixels)
            } else {
                val fdat = ByteArray(4 + zlibPixels.size)
                val s = seq++
                fdat[0] = ((s ushr 24) and 0xFF).toByte()
                fdat[1] = ((s ushr 16) and 0xFF).toByte()
                fdat[2] = ((s ushr 8) and 0xFF).toByte()
                fdat[3] = (s and 0xFF).toByte()
                System.arraycopy(zlibPixels, 0, fdat, 4, zlibPixels.size)
                writeChunk(out, "fdAT", fdat)
            }
        }
        writeChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun buildFctl(
        seq: Int,
        w: Int,
        h: Int,
        x: Int,
        y: Int,
        delayNum: Int,
        delayDen: Int,
        disposeOp: Int,
        blendOp: Int,
    ): ByteArray {
        val b = ByteArray(26)
        fun putInt(off: Int, v: Int) {
            b[off] = ((v ushr 24) and 0xFF).toByte()
            b[off + 1] = ((v ushr 16) and 0xFF).toByte()
            b[off + 2] = ((v ushr 8) and 0xFF).toByte()
            b[off + 3] = (v and 0xFF).toByte()
        }
        putInt(0, seq)
        putInt(4, w)
        putInt(8, h)
        putInt(12, x)
        putInt(16, y)
        b[20] = ((delayNum ushr 8) and 0xFF).toByte()
        b[21] = (delayNum and 0xFF).toByte()
        b[22] = ((delayDen ushr 8) and 0xFF).toByte()
        b[23] = (delayDen and 0xFF).toByte()
        b[24] = disposeOp.toByte()
        b[25] = blendOp.toByte()
        return b
    }

    private fun compress2x2Rgba(): ByteArray {
        val raw = ByteArray(2 * (1 + 2 * 4)) { 0x40 }
        raw[0] = 0
        raw[9] = 0
        val deflater = Deflater()
        deflater.setInput(raw)
        deflater.finish()
        val buf = ByteArray(128)
        val n = deflater.deflate(buf)
        deflater.end()
        return buf.copyOf(n)
    }

    private fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val len = data.size
        out.write((len ushr 24) and 0xFF)
        out.write((len ushr 16) and 0xFF)
        out.write((len ushr 8) and 0xFF)
        out.write(len and 0xFF)
        val typeBytes = type.toByteArray(StandardCharsets.US_ASCII)
        out.write(typeBytes)
        out.write(data)
        val crc = CRC32()
        crc.update(typeBytes)
        crc.update(data)
        val v = crc.value.toInt()
        out.write((v ushr 24) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
    }
}
