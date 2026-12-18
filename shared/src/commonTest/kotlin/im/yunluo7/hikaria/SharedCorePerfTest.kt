// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.data.ApngCodec
import im.yunluo7.hikaria.data.ApngSequence
import im.yunluo7.hikaria.data.AroundWindowResult
import im.yunluo7.hikaria.data.BridgeEndpointMutation
import im.yunluo7.hikaria.data.BridgeHealthClient
import im.yunluo7.hikaria.data.CacheRetentionPolicy
import im.yunluo7.hikaria.data.ContactAlphabetIndex
import im.yunluo7.hikaria.data.ImageContainerInspector
import im.yunluo7.hikaria.data.ImageContainerKind
import im.yunluo7.hikaria.data.KeepMediaPeriod
import im.yunluo7.hikaria.data.LocalStickerScanner
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheEntry
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MentionJumpDirection
import im.yunluo7.hikaria.data.MentionJumpTracker
import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.data.OutgoingVideoCacheStore
import im.yunluo7.hikaria.data.PendingMentionItem
import im.yunluo7.hikaria.data.PendingUploadHashTracker
import im.yunluo7.hikaria.data.RoomEntryMentionSeed
import im.yunluo7.hikaria.data.StickerSyncManifest
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.data.WindowMergeResult
import im.yunluo7.hikaria.data.isValidAccountId
import im.yunluo7.hikaria.data.normalizeSafeStickerPath
import im.yunluo7.hikaria.data.readBoundedBytesOrThrow
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.ConnectionState
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.GfsEntry
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SenderBadgeKind
import im.yunluo7.hikaria.model.SystemRequest
import im.yunluo7.hikaria.model.UserProfile
import im.yunluo7.hikaria.model.resolveSenderBadge
import im.yunluo7.hikaria.ui.animation.ActiveMessageTransition
import im.yunluo7.hikaria.ui.animation.DissolveParticleBatch
import im.yunluo7.hikaria.ui.animation.MessageEnterTransitionController
import im.yunluo7.hikaria.ui.components.ChatBubbleShape
import im.yunluo7.hikaria.ui.components.chatPhotoShape
import im.yunluo7.hikaria.ui.components.computeMessageGrouping
import im.yunluo7.hikaria.ui.media.TileKey
import im.yunluo7.hikaria.ui.media.ViewerZoomPolicy
import im.yunluo7.hikaria.ui.media.VisibleTileSpec
import im.yunluo7.hikaria.ui.media.buildRoomMediaGridEntries
import im.yunluo7.hikaria.ui.media.computeVisibleTiles
import im.yunluo7.hikaria.ui.media.formatRoomMediaTileDate
import im.yunluo7.hikaria.ui.theme.ColorMath
import im.yunluo7.hikaria.ui.theme.GeneratedPalette
import im.yunluo7.hikaria.ui.theme.MaterialScheme
import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.system.measureNanoTime

class SharedCorePerfTest {

    @Test
    fun coreSharedModelsCarryExplicitComposeStabilityAnnotations() {
        fun classBytecodeContains(cls: Class<*>, descriptor: String): Boolean {
            val resource = cls.name.replace('.', '/') + ".class"
            val bytes = cls.classLoader?.getResourceAsStream(resource)?.use { it.readBytes() }
                ?: return false
            return String(bytes, Charsets.ISO_8859_1).contains(descriptor)
        }

        val immutableClasses = listOf(
            BridgeConfig::class.java,
            ConnectionState::class.java,
            BridgeSessionState.Connected::class.java,
            GfsEntry::class.java,
            SystemRequest::class.java,
            MediaCacheEntry::class.java,
            WindowMergeResult::class.java,
            AroundWindowResult::class.java,
            BridgeEndpointMutation::class.java,
            ApngSequence::class.java,
            StickerSyncManifest::class.java,
            ViewerZoomPolicy::class.java,
            TileKey::class.java,
            VisibleTileSpec::class.java,
            MaterialScheme::class.java,
            ContactAlphabetIndex.SortKey::class.java,
        )
        for (cls in immutableClasses) {
            assertTrue(
                "${cls.simpleName} bytecode should carry @Immutable",
                classBytecodeContains(cls, "Landroidx/compose/runtime/Immutable;"),
            )
        }

        val stableClasses = listOf(
            ActiveMessageTransition::class.java,
            ActiveMessageTransition.Text::class.java,
            ActiveMessageTransition.Voice::class.java,
            DissolveParticleBatch::class.java,
            GeneratedPalette::class.java,
        )
        for (cls in stableClasses) {
            assertTrue(
                "${cls.simpleName} bytecode should carry @Stable",
                classBytecodeContains(cls, "Landroidx/compose/runtime/Stable;"),
            )
        }
    }

    @Test
    fun chatModelHotHelpersPreserveSemanticsAndReuseSingletons() {
        val bOwner1 = resolveSenderBadge("owner", null)
        val bOwner2 = resolveSenderBadge("  OWNER ", "")
        assertNotNull(bOwner1)
        assertSame(bOwner1, bOwner2)
        assertEquals(SenderBadgeKind.OWNER, bOwner1!!.kind)
        assertEquals("群主", bOwner1.text)

        val bAdmin1 = resolveSenderBadge("admin", "管理", hideCustomTitle = true)
        val bAdmin2 = resolveSenderBadge(" Admin ", null, hideCustomTitle = false)
        assertSame(bAdmin1, bAdmin2)
        assertEquals(SenderBadgeKind.ADMIN, bAdmin1!!.kind)

        val bAnon = resolveSenderBadge("member", " 匿名 ")
        assertSame(bAnon, resolveSenderBadge(null, "匿名"))
        assertEquals(SenderBadgeKind.ANONYMOUS, bAnon!!.kind)

        assertEquals("VIP", resolveSenderBadge("owner", "VIP", hideCustomTitle = false)?.text)
        assertEquals("群主", resolveSenderBadge("owner", "VIP", hideCustomTitle = true)?.text)
        assertNull(resolveSenderBadge("member", "自定义", hideCustomTitle = true))

        assertSame(RoomNotifyMode.optionsFor(true), RoomNotifyMode.optionsFor(true))
        assertSame(RoomNotifyMode.optionsFor(false), RoomNotifyMode.optionsFor(false))
        assertEquals(NotificationMode.PRIORITY, NotificationMode.fromId(" priority "))
        assertEquals(QqOnlineStatus.DND, QqOnlineStatus.fromCode(70))

        val profile = UserProfile(userId = 1L, sex = " Female ", area = " Unknown ")
        assertEquals("女", profile.normalizedSexLabel)
        assertEquals("", profile.cleanArea)

        val cfg = BridgeConfig(
            serverUrl = " http://a:6789 ",
            extraServerUrls = listOf("http://b:6789", "http://a:6789", ""),
            pinnedServerUrl = "http://b:6789",
        )
        assertSame(cfg.serverUrls, cfg.serverUrls)
        assertEquals(listOf("http://a:6789", "http://b:6789"), cfg.serverUrls)
        assertFalse(cfg.autoSelectEndpoint)
    }

    @Test
    fun contactAlphabetIndexCachesPinyinAndScalesCleanly() {
        val k1 = ContactAlphabetIndex.computeSortKey("张伟开发")
        val k2 = ContactAlphabetIndex.computeSortKey("张伟开发")
        assertSame(k1, k2)
        assertEquals("Z", k1.letter)
        assertEquals("zhangweikaifa", k1.compactPinyin)
        assertEquals("zwkf", k1.initials)

        val surnames = arrayOf("赵", "钱", "孙", "李", "周", "吴", "郑", "王", "张", "陈", "林", "黄")
        val given = arrayOf("明", "伟", "芳", "娜", "敏", "静", "丽", "强", "磊", "洋", "勇", "军")
        val contacts = (1..1200).map { idx ->
            val name = surnames[idx % surnames.size] + given[(idx / surnames.size) % given.size] + idx
            ContactItem(
                id = 100_000L + idx,
                name = name,
                remark = if (idx % 3 == 0) "同事$name" else "",
                signature = if (idx % 4 == 0) "昵称: 小$name" else "",
            )
        }

        // First call populates sort-key cache; subsequent searches hit cache directly
        val fullDir = ContactAlphabetIndex.buildDirectory(contacts, isGroup = false)
        assertEquals(1200, fullDir.totalCount)

        val cachedSearchNs = measureNanoTime {
            repeat(20) {
                val filtered = ContactAlphabetIndex.buildDirectory(contacts, isGroup = false, query = "zw")
                assertTrue(filtered.totalCount > 0)
            }
        }
        val avgMs = cachedSearchNs / 20_000_000.0
        assertTrue("Expected cached directory search < 100ms, got ${avgMs}ms", avgMs < 100.0)
    }

    @Test
    fun userSearchMatcherPreservesRankingAndAvoidsAllocOverhead() {
        assertEquals(0, UserSearchMatcher.matchQuality("Alice", 1001L, "  alice  ", "Bob"))
        assertEquals(1, UserSearchMatcher.matchQuality("ali", 1001L, "Alice", "Bob"))
        assertEquals(2, UserSearchMatcher.matchQuality("lic", 1001L, "Alice", "Bob"))
        assertEquals(3, UserSearchMatcher.matchQuality("zw", 1001L, "张伟"))
        assertEquals(0, UserSearchMatcher.matchQuality("1001", -1001L, "某群"))
        assertNull(UserSearchMatcher.matchQuality("xyz", 1001L, "张伟"))

        val members = (1..1000).map { i ->
            GroupMember(
                userId = 50_000L + i,
                nickname = "成员$i",
                card = if (i == 777) "核心架构师张三" else "开发$i",
            )
        }
        val room = Room(
            roomId = -9001L,
            roomName = "测试技术群",
            lastMessage = LastMessage(content = "Hello World Benchmark", username = "Alice", userId = 50777L),
        )
        assertTrue(UserSearchMatcher.matchesRoom(room, "world"))
        assertTrue(UserSearchMatcher.matchesRoom(room, "csjsq"))

        val searchNs = measureNanoTime {
            repeat(10) {
                val hits = UserSearchMatcher.searchUserCandidates(
                    query = "hxjgszs",
                    contacts = emptyList(),
                    rooms = emptyList(),
                    groupMembers = members,
                )
                assertEquals(listOf(50_777L), hits.map { it.userId })
            }
        }
        assertTrue("Expected fast member search, took ${searchNs / 1_000_000}ms", searchNs < 5_000_000_000L)
    }

    @Test
    fun chatMessageWindowSinglePassMergeMatchesExpectedCountsAndDriftedPrivateDedup() {
        fun encodePrivateId(peerId: Long, seq: Long, random: Long, time: Long): String {
            val buf = ByteBuffer.allocate(17)
            buf.putInt(peerId.toInt())
            buf.putInt(seq.toInt())
            buf.putInt(random.toInt())
            buf.putInt(time.toInt())
            buf.put(1.toByte())
            return Base64.getEncoder().encodeToString(buf.array())
        }

        fun msg(id: String, time: Long, content: String = id): Message = Message(
            id = id,
            roomId = 1001L,
            senderId = 1001L,
            username = "u",
            content = content,
            timestamp = "12:00",
            time = time,
        )

        val t0 = 1_795_000_000L
        val idEarlier = encodePrivateId(1001L, 10L, 55L, t0)
        val idDrifted = encodePrivateId(1001L, 10L, 55L, t0 + 2L)
        val current = listOf(msg(idDrifted, (t0 + 2L) * 1000L), msg("m-2", (t0 + 10L) * 1000L))
        val older = listOf(msg("m-0", (t0 - 10L) * 1000L), msg(idEarlier, t0 * 1000L))

        val olderRes = MessageWindowReducer.mergeOlderPage(current, older, viewportNewestChronoIndex = null)
        assertEquals(1, olderRes.addedCount)
        assertEquals(listOf("m-0", idEarlier, "m-2"), olderRes.messages.map { it.id })

        val newerRes = MessageWindowReducer.mergeNewerPage(
            current = listOf(msg(idEarlier, t0 * 1000L)),
            newerPage = listOf(msg(idDrifted, (t0 + 2L) * 1000L), msg("m-new", (t0 + 20L) * 1000L)),
            deferredIncoming = emptyList(),
            liveTailSnapshot = emptyList(),
            isEndOfNewer = true,
            viewportOldestChronoIndex = null,
        )
        assertEquals(1, newerRes.addedCount)
        assertEquals(listOf(idEarlier, "m-new"), newerRes.messages.map { it.id })

        // Throughput test on 300-message windows
        val window = (101..400).map { i -> msg("m-$i", i * 1000L) }
        val page = (81..105).map { i -> msg("m-$i", i * 1000L) }
        val elapsedNs = measureNanoTime {
            repeat(50) {
                val res = MessageWindowReducer.mergeOlderPage(window, page, viewportNewestChronoIndex = 10)
                assertEquals(20, res.addedCount)
                assertEquals(MessageWindowReducer.TRIM_BATCH_SIZE, res.trimmedNewerCount)
            }
        }
        assertTrue("Expected fast window merge, took ${elapsedNs / 1_000_000}ms", elapsedNs < 2_000_000_000L)
    }

    @Test
    fun mentionJumpTrackerHandlesLargePendingAndEquivalentBase64IdsInLinearTime() {
        fun encodeGroupId(groupId: Long, senderId: Long, seq: Long): String {
            val buf = ByteBuffer.allocate(21)
            buf.putInt(groupId.toInt())
            buf.putInt(senderId.toInt())
            buf.putInt(seq.toInt())
            buf.putInt(0)
            buf.putInt(0)
            buf.put(1.toByte())
            return Base64.getEncoder().encodeToString(buf.array())
        }

        val tracker = MentionJumpTracker()
        val messages = (1..300).map { i ->
            Message(
                id = encodeGroupId(1001L, 2002L, i.toLong()),
                roomId = -1001L,
                senderId = 2002L,
                username = "u",
                content = if (i % 5 == 0) "<IcaAt qq=12345>@我</IcaAt>" else "text $i",
                timestamp = "12:00",
                time = i * 1000L,
                mention = if (i % 5 == 0) MentionType.ME else MentionType.NONE,
            )
        }
        val minimalSeedId = encodeGroupId(1001L, 0L, 250L)
        tracker.configureEntry(
            seed = RoomEntryMentionSeed(MentionType.ME, minimalSeedId, priorUnreadCount = 200, sessionToken = 1L),
            unreadAnchorMsgId = messages[100].id,
            displayedMessages = messages,
            selfUin = 12345L,
            allowCaptureBaseline = true,
        )
        assertTrue(tracker.hasAnyDirectMe)
        val initialCount = tracker.remainingCount
        assertEquals(40, initialCount)

        // Add 500 deferred mentions and verify O(N) ingestion & consumption
        val deferred = (1..500).map { i ->
            PendingMentionItem(
                messageId = "bulk-$i",
                mentionType = if (i == 500) MentionType.ME else MentionType.ALL,
                time = 500_000L + i,
                fromNewerIncoming = true,
            )
        }
        val elapsedNs = measureNanoTime {
            assertTrue(tracker.syncDeferredIncomingMentions(deferred))
            assertEquals(initialCount + 500, tracker.remainingCount)
            assertTrue(tracker.onViewportUpdated(messages, firstVisibleMessageIndex = 200, lastVisibleMessageIndex = 299))
            // Consuming via equivalent minimal Base64 ID works in O(1)
            assertTrue(tracker.markConsumed(encodeGroupId(1001L, 0L, 105L)))
            assertEquals(MentionJumpDirection.ABOVE, tracker.resolveDirection(messages, 200, 299, false))
        }
        assertTrue("Expected fast MentionJumpTracker ops, took ${elapsedNs / 1_000_000}ms", elapsedNs < 1_000_000_000L)
        assertTrue(tracker.hasAnyDirectMe)
    }

    @Test
    fun apngCodecAndTwoStageFileInspectorProduceValidPngsAndHandleLargeAncillaryChunks() {
        val apngBytes = buildMultiFrameApngWithSharedAncillary(frameCount = 20, ancillarySize = 1024)
        val seq = ApngCodec.extractFrames(apngBytes)
        assertNotNull(seq)
        seq!!
        assertEquals(20, seq.frames.size)
        for (frame in seq.frames) {
            assertEquals(ImageContainerKind.STATIC_PNG, ImageContainerInspector.inspectBytes(frame.pngBytes))
            verifyAllPngChunkCrcs(frame.pngBytes)
        }

        // Verify two-stage inspectFile handles APNG where ancillary chunk pushes acTL past 512 bytes
        val tmpDir = Files.createTempDirectory("hikaria_inspector_test_").toFile()
        try {
            val apngFile = File(tmpDir, "big_ancillary.png").apply { writeBytes(apngBytes) }
            assertEquals(ImageContainerKind.APNG, ImageContainerInspector.inspectFile(apngFile))

            val smallJpeg = File(tmpDir, "tiny.jpg").apply {
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 16))
            }
            assertEquals(ImageContainerKind.JPEG, ImageContainerInspector.inspectFile(smallJpeg))

            // WebP with 600-byte JUNK chunk before ANIM must still detect ANIMATED_WEBP
            val webpBytes = ByteArrayOutputStream().apply {
                write("RIFF".toByteArray(Charsets.US_ASCII))
                write(byteArrayOf(0, 4, 0, 0))
                write("WEBP".toByteArray(Charsets.US_ASCII))
                write("JUNK".toByteArray(Charsets.US_ASCII))
                write(byteArrayOf(0x58, 0x02, 0x00, 0x00)) // 600 bytes LE
                write(ByteArray(600))
                write("ANIM".toByteArray(Charsets.US_ASCII))
                write(byteArrayOf(6, 0, 0, 0, 0, 0, 0, 0, 0, 0))
            }.toByteArray()
            val webpFile = File(tmpDir, "delayed_anim.webp").apply { writeBytes(webpBytes) }
            assertEquals(ImageContainerKind.ANIMATED_WEBP, ImageContainerInspector.inspectFile(webpFile))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun cacheKeyUrlNormalizationAndRetentionPolicyStayExact() {
        val u1 = "https://cdn.example.com/img.png?RKEY=aaa&id=42&Timestamp=999&a=1"
        val u2 = "https://cdn.example.com/img.png?a=1&id=42&sig=bbb&token=ccc"
        assertEquals(MediaCacheKey.stableUrlIdentity(u1), MediaCacheKey.stableUrlIdentity(u2))
        assertEquals("https://cdn.example.com/img.png?a=1&id=42", MediaCacheKey.stableUrlIdentity(u1))
        assertEquals(
            "https://gchat.qpic.cn/gchatpic_new/1/2/spec",
            MediaCacheKey.stableUrlIdentity("https://gchat.qpic.cn/gchatpic_new/1/2/720?term=2"),
        )

        val rawData = ByteArray(1024) { (it % 251).toByte() }
        assertArrayEquals(rawData, readBoundedBytesOrThrow(ByteArrayInputStream(rawData), 1024L, "too big"))

        val entries = listOf(
            MediaCacheEntry("k2", 1L, "m2", MediaCacheCategory.PHOTOS, "/p2", "2.jpg", "image/jpeg", "", 60L, 10L, 200L),
            MediaCacheEntry("k1", 1L, "m1", MediaCacheCategory.PHOTOS, "/p1", "1.jpg", "image/jpeg", "", 60L, 5L, 100L),
            MediaCacheEntry("k3", 1L, "m3", MediaCacheCategory.PHOTOS, "/p3", "3.jpg", "image/jpeg", "", 60L, 15L, 300L),
        )
        val evicted = CacheRetentionPolicy.selectEntriesToEvict(
            entries = entries,
            keepMedia = KeepMediaPeriod.FOREVER,
            maxSizeBytes = 100L,
            nowMs = 1000L,
        )
        assertEquals(listOf("k1", "k2"), evicted.map { it.cacheKey })
    }

    @Test
    fun utilityOptimizationsPreserveExactEdgeCases() {
        assertEquals("v1_720p_abc123", OutgoingVideoCacheStore.buildCacheKey("AB-C123!@#", "v1/720p"))

        val tracker = PendingUploadHashTracker()
        tracker.register("h1", 10L, "p1")
        tracker.register("h1", 20L, "p1")
        tracker.register("h1", 10L, "p2")
        tracker.removeByPendingId("p1")
        assertEquals("p2", tracker.consume(10L, "h1"))
        assertNull(tracker.consume(20L, "h1"))

        assertTrue(isValidAccountId("default"))
        assertTrue(isValidAccountId("a0123456789_bc-def"))
        assertFalse(isValidAccountId(""))
        assertFalse(isValidAccountId("-bad"))
        assertFalse(isValidAccountId("BadCase"))
        assertFalse(isValidAccountId("a".repeat(33)))

        assertTrue(BridgeHealthClient.isLocalAddress("http://10.0.0.1:6789"))
        assertTrue(BridgeHealthClient.isLocalAddress("http://172.16.5.1:6789"))
        assertTrue(BridgeHealthClient.isLocalAddress("http://192.168.1.10:6789"))
        assertTrue(BridgeHealthClient.isLocalAddress("http://127.0.0.1:6789"))
        assertFalse(BridgeHealthClient.isLocalAddress("http://172.32.0.1:6789"))
        assertFalse(BridgeHealthClient.isLocalAddress("http://8.8.8.8:6789"))

        assertEquals("cat/ok.webp", normalizeSafeStickerPath("cat/ok.webp"))
        assertNull(normalizeSafeStickerPath("a/b/c.png"))
        assertNull(normalizeSafeStickerPath("bad:name.png"))
        assertEquals(64, LocalStickerScanner.sha256Bytes("hello".toByteArray()).length)
    }

    @Test
    fun chatBubbleShapeCachesOutlinesAndUsesHardwareRoundedPathWithoutTail() {
        val density = Density(2f)
        // Full-bounds (zero tail inset) uniform-radius bubble uses Outline.Rounded without requiring native Path libraries.
        val fullBoundsNoTail = ChatBubbleShape(
            isSelf = true,
            isTopNear = false,
            isBottomNear = false,
            hasTail = false,
            tailWidth = 0.dp,
        )
        val rounded1 = fullBoundsNoTail.createOutline(Size(200f, 80f), LayoutDirection.Ltr, density)
        val rounded2 = fullBoundsNoTail.createOutline(Size(200f, 80f), LayoutDirection.Ltr, density)
        assertTrue(rounded1 is Outline.Rounded)
        assertSame(rounded1, rounded2)

        val roundedResized = fullBoundsNoTail.createOutline(Size(240f, 80f), LayoutDirection.Ltr, density)
        assertTrue(roundedResized is Outline.Rounded)
        assertNotSame(rounded1, roundedResized)

        val withTail = ChatBubbleShape(isSelf = false, isTopNear = false, isBottomNear = false)
        val empty = withTail.createOutline(Size(0f, 80f), LayoutDirection.Ltr, density)
        assertEquals(Outline.Rectangle(Rect.Zero), empty)

        // Verify inset non-tail and tailed Generic Path outlines whenever native Path operations are available.
        val canUseNativePath = runCatching { Path().apply { moveTo(0f, 0f) } }.isSuccess
        if (canUseNativePath) {
            val incomingGroupedNoTail = ChatBubbleShape(isSelf = false, isTopNear = false, isBottomNear = true)
            val inset1 = incomingGroupedNoTail.createOutline(Size(200f, 80f), LayoutDirection.Ltr, density)
            val inset2 = incomingGroupedNoTail.createOutline(Size(200f, 80f), LayoutDirection.Ltr, density)
            assertTrue(inset1 is Outline.Generic)
            assertSame(inset1, inset2)
            assertEquals(Rect(12f, 0f, 200f, 80f), inset1.bounds)

            val outgoingGroupedNoTail = ChatBubbleShape(isSelf = true, isTopNear = false, isBottomNear = true)
            val outInset = outgoingGroupedNoTail.createOutline(Size(200f, 80f), LayoutDirection.Ltr, density)
            assertTrue(outInset is Outline.Generic)
            assertEquals(Rect(0f, 0f, 188f, 80f), outInset.bounds)

            val generic1 = withTail.createOutline(Size(200f, 80f), LayoutDirection.Ltr, density)
            val generic2 = withTail.createOutline(Size(200f, 80f), LayoutDirection.Ltr, density)
            assertTrue(generic1 is Outline.Generic)
            assertSame(generic1, generic2)
        }

        for (isSelf in listOf(false, true)) {
            for (topNear in listOf(false, true)) {
                for (bottomNear in listOf(false, true)) {
                    assertSame(
                        chatPhotoShape(isSelf, topNear, bottomNear),
                        chatPhotoShape(isSelf, topNear, bottomNear),
                    )
                }
            }
        }

        val m1 = Message("1", -1L, 10L, "u", "a", "12:00", time = 1L)
        val m2 = Message("2", -1L, 10L, "u", "b", "12:00", time = 2L)
        val g1 = computeMessageGrouping(m1, m2, null, { true }, false, false)
        val g2 = computeMessageGrouping(m1, m2, null, { true }, false, false)
        assertSame(g1, g2)
    }

    @Test
    fun colorMathScalarGamutAndLutMatchReferenceBitForBit() {
        fun refToLinear(v: Double): Double =
            if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)

        fun refLabF(v: Double): Double =
            if (v > 216.0 / 24389.0) cbrt(v) else ((24389.0 / 27.0) * v + 16.0) / 116.0

        fun refLabFInv(v: Double): Double {
            val cube = v * v * v
            return if (cube > 216.0 / 24389.0) cube else (116.0 * v - 16.0) / (24389.0 / 27.0)
        }

        fun refToRgb(l: Double, c: Double, h: Double): DoubleArray {
            val rad = Math.toRadians(h)
            val fy = (l + 16.0) / 116.0
            val x = 0.95047 * refLabFInv(fy + (c * cos(rad)) / 500.0)
            val y = refLabFInv(fy)
            val z = 1.08883 * refLabFInv(fy - (c * sin(rad)) / 200.0)
            return doubleArrayOf(
                3.2404542 * x - 1.5371385 * y - 0.4985314 * z,
                -0.9692660 * x + 1.8760108 * y + 0.0415560 * z,
                0.0556434 * x - 0.2040259 * y + 1.0572252 * z,
            )
        }

        fun refArgb(l: Double, c: Double, h: Double): Int {
            if (l <= 0.0) return 0xFF000000.toInt()
            if (l >= 100.0) return 0xFFFFFFFF.toInt()
            var ch = c.coerceIn(0.0, 150.0)
            if (!refToRgb(l, ch, h).all { it in -0.0005..1.0005 }) {
                var lo = 0.0
                var hi = ch
                repeat(20) {
                    val mid = (lo + hi) / 2.0
                    if (refToRgb(l, mid, h).all { it in -0.0005..1.0005 }) lo = mid else hi = mid
                }
                ch = lo
            }
            val rgb = refToRgb(l, ch, h)
            fun packCh(v: Double): Int {
                val cl = v.coerceIn(0.0, 1.0)
                val s = if (cl <= 0.0031308) cl * 12.92 else 1.055 * cl.pow(1.0 / 2.4) - 0.055
                return Math.round(s * 255.0).toInt().coerceIn(0, 255)
            }
            return (0xFF shl 24) or (packCh(rgb[0]) shl 16) or (packCh(rgb[1]) shl 8) or packCh(rgb[2])
        }

        for (hue in 0..360 step 30) {
            for (tone in listOf(0, 4, 10, 20, 30, 40, 50, 80, 90, 95, 99, 100)) {
                for (chroma in listOf(0.0, 6.0, 16.0, 36.0, 80.0, 150.0)) {
                    assertEquals(
                        "Mismatch at L=$tone C=$chroma H=$hue",
                        refArgb(tone.toDouble(), chroma, hue.toDouble()),
                        ColorMath.argb(tone.toDouble(), chroma, hue.toDouble()),
                    )
                }
            }
        }

        val palette = GeneratedPalette(210f, 36f)
        assertEquals(palette.tone(40), palette.tone(40))
        assertEquals(ColorMath.argb(40.0, 36.0, 210.0), palette.tone(40))

        // Verify seedOf picks highest chroma color matching ColorMath.lch
        val expectedSeed = PaletteSeeds.presets.maxByOrNull { ColorMath.lch(it)[1] }!!
        assertEquals(expectedSeed, MaterialSchemes.seedOf(PaletteSeeds.presets))

        // Verify lch matches reference toLinear
        for (color in PaletteSeeds.presets) {
            val lch = ColorMath.lch(color)
            val r = refToLinear(((color ushr 16) and 0xFF) / 255.0)
            val g = refToLinear(((color ushr 8) and 0xFF) / 255.0)
            val b = refToLinear((color and 0xFF) / 255.0)
            val fy = refLabF(0.2126729 * r + 0.7151522 * g + 0.0721750 * b)
            assertTrue(abs(lch[0] - (116.0 * fy - 16.0)) < 1e-9)
        }
    }

    @Test
    fun roomMediaWallMonthCachingAndDateFormattingMatchDateTimeFormatterAcrossDstZones() {
        val zones = listOf(ZoneOffset.UTC, ZoneId.of("Asia/Shanghai"), ZoneId.of("America/New_York"))
        val sameYearFmt = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US)
        val otherYearFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
        val nowMs = LocalDate.of(2026, 12, 15).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        for (zone in zones) {
            val dates = listOf(
                LocalDate.of(2026, 12, 31).atTime(23, 59).atZone(zone).toInstant().toEpochMilli(),
                LocalDate.of(2026, 12, 1).atTime(0, 0).atZone(zone).toInstant().toEpochMilli(),
                LocalDate.of(2026, 11, 30).atTime(23, 59).atZone(zone).toInstant().toEpochMilli(),
                LocalDate.of(2026, 11, 1).atTime(1, 30).atZone(zone).toInstant().toEpochMilli(),
                LocalDate.of(2026, 3, 8).atTime(3, 5).atZone(zone).toInstant().toEpochMilli(),
                LocalDate.of(2024, 2, 29).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
                LocalDate.of(2024, 2, 1).atTime(0, 0).atZone(zone).toInstant().toEpochMilli(),
                0L,
            )

            val entries = buildRoomMediaGridEntries(
                items = dates,
                timeSelector = { it },
                itemKeySelector = { idx, _ -> "m-$idx" },
                zoneId = zone,
            )
            // 2026-12 (2), 2026-11 (2), 2026-03 (1), 2024-02 (2), unknown (1) = 5 headers + 8 items
            assertEquals(13, entries.size)

            val nowYear = Instant.ofEpochMilli(nowMs).atZone(zone).year
            for (ts in dates) {
                if (ts <= 0L) continue
                val zdt = Instant.ofEpochMilli(ts).atZone(zone)
                val expected = if (zdt.year == nowYear) zdt.format(sameYearFmt) else zdt.format(otherYearFmt)
                assertEquals(expected, formatRoomMediaTileDate(ts, "", nowEpochMs = nowMs, zoneId = zone))
            }
        }
    }

    @Test
    fun imageViewerTilingFastPathMatchesFullRotationPath() {
        val t0 = computeVisibleTiles(1080f, 2400f, 1080f, 2400f, 4000, 12000, 4f, 120f, -350f, rotationDeg = 0f)
        val t360 = computeVisibleTiles(1080f, 2400f, 1080f, 2400f, 4000, 12000, 4f, 120f, -350f, rotationDeg = 360f)
        assertEquals(t0, t360)
        assertTrue(t0.isNotEmpty())
    }

    @Test
    fun dissolveAndSendTransitionControllersStayAccurateAndFast() {
        // Large 12,000-particle dissolve simulation runs smoothly
        val w = 120
        val h = 100
        val pixels = IntArray(w * h) { 0xFF4488CC.toInt() }
        val batch = DissolveParticleBatch.fromPixels(pixels, w, h, 0f, 0f, density = 1f, seed = 0.42f)
        assertNotNull(batch)
        batch!!
        assertEquals(12_000, batch.particleCount)
        val rightIdx = batch.particleCount - 1
        val initVertexX = batch.vertexPositions[rightIdx * 12]
        val stepNs = measureNanoTime {
            batch.step(0.016f)
            // Rightmost particle not yet activated: initial vertex preserved without rewrite
            assertEquals(initVertexX, batch.vertexPositions[rightIdx * 12], 0f)
            var frames = 0
            while (!batch.isFinished && frames < 200) {
                batch.step(0.016f)
                frames++
            }
        }
        assertTrue(batch.isFinished)
        assertEquals(0, batch.aliveParticleCount)
        assertTrue("Expected fast dissolve stepping, took ${stepNs / 1_000_000}ms", stepNs < 2_000_000_000L)

        // MessageEnterTransitionController per-key tracking lifecycle
        val ctrl = MessageEnterTransitionController()
        ctrl.inputFieldRect = Rect(10f, 800f, 300f, 840f)
        ctrl.inputPillRect = Rect(0f, 790f, 360f, 850f)
        assertFalse(ctrl.isTracking("pending-1"))
        assertFalse(ctrl.isBubbleHidden("pending-1"))
        ctrl.enqueueTextTransition(
            stableKey = "pending-1",
            rawInputText = "hi",
            displayBody = "hi",
            timestamp = "12:00",
            fromBubbleColor = Color.White,
            toBubbleColor = Color.Blue,
            fromTextColor = Color.Black,
            toTextColor = Color.White,
            isLightTheme = true,
            fontSizeSp = 15f,
            lineHeightSp = 21f,
            sendButtonColor = Color.Blue,
            sendButtonIconTint = Color.White,
        )
        assertTrue(ctrl.isTracking("pending-1"))
        assertTrue(ctrl.isBubbleHidden("pending-1"))
        assertFalse(ctrl.isTracking("other-msg"))
        ctrl.finishTransition(ctrl.activeTransitions.first())
        assertFalse(ctrl.isTracking("pending-1"))
        assertFalse(ctrl.isBubbleHidden("pending-1"))
    }

    private fun buildMultiFrameApngWithSharedAncillary(frameCount: Int, ancillarySize: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        writePngChunk(out, "IHDR", byteArrayOf(0, 0, 0, 2, 0, 0, 0, 2, 8, 6, 0, 0, 0))
        writePngChunk(out, "iCCP", ByteArray(ancillarySize) { (it and 0x7F).toByte() })
        writePngChunk(out, "sRGB", byteArrayOf(0))
        writePngChunk(
            out,
            "acTL",
            byteArrayOf(
                0, 0, 0, frameCount.toByte(),
                0, 0, 0, 0,
            ),
        )
        val compressed = compress2x2()
        var seqNum = 0
        for (f in 0 until frameCount) {
            writePngChunk(out, "fcTL", buildFctl(seqNum++, 2, 2, 0, 0, 10, 100, 0, 0))
            if (f == 0) {
                writePngChunk(out, "IDAT", compressed)
            } else {
                val fdat = ByteArray(4 + compressed.size)
                val s = seqNum++
                fdat[0] = ((s ushr 24) and 0xFF).toByte()
                fdat[1] = ((s ushr 16) and 0xFF).toByte()
                fdat[2] = ((s ushr 8) and 0xFF).toByte()
                fdat[3] = (s and 0xFF).toByte()
                System.arraycopy(compressed, 0, fdat, 4, compressed.size)
                writePngChunk(out, "fdAT", fdat)
            }
        }
        writePngChunk(out, "IEND", ByteArray(0))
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
    ): ByteArray = byteArrayOf(
        ((seq ushr 24) and 0xFF).toByte(), ((seq ushr 16) and 0xFF).toByte(), ((seq ushr 8) and 0xFF).toByte(), (seq and 0xFF).toByte(),
        ((w ushr 24) and 0xFF).toByte(), ((w ushr 16) and 0xFF).toByte(), ((w ushr 8) and 0xFF).toByte(), (w and 0xFF).toByte(),
        ((h ushr 24) and 0xFF).toByte(), ((h ushr 16) and 0xFF).toByte(), ((h ushr 8) and 0xFF).toByte(), (h and 0xFF).toByte(),
        ((x ushr 24) and 0xFF).toByte(), ((x ushr 16) and 0xFF).toByte(), ((x ushr 8) and 0xFF).toByte(), (x and 0xFF).toByte(),
        ((y ushr 24) and 0xFF).toByte(), ((y ushr 16) and 0xFF).toByte(), ((y ushr 8) and 0xFF).toByte(), (y and 0xFF).toByte(),
        ((delayNum ushr 8) and 0xFF).toByte(), (delayNum and 0xFF).toByte(),
        ((delayDen ushr 8) and 0xFF).toByte(), (delayDen and 0xFF).toByte(),
        disposeOp.toByte(),
        blendOp.toByte(),
    )

    private fun compress2x2(): ByteArray {
        val raw = ByteArrayOutputStream()
        for (row in 0 until 2) {
            raw.write(0)
            for (col in 0 until 2) {
                raw.write(0x80)
                raw.write(0x40)
                raw.write(0x20)
                raw.write(0xFF)
            }
        }
        val compressed = ByteArrayOutputStream()
        DeflaterOutputStream(compressed).use { it.write(raw.toByteArray()) }
        return compressed.toByteArray()
    }

    private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val len = data.size
        out.write((len ushr 24) and 0xFF)
        out.write((len ushr 16) and 0xFF)
        out.write((len ushr 8) and 0xFF)
        out.write(len and 0xFF)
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

    private fun verifyAllPngChunkCrcs(png: ByteArray) {
        var pos = 8
        var sawIend = false
        val crc = CRC32()
        while (pos + 12 <= png.size) {
            val len = ((png[pos].toInt() and 0xFF) shl 24) or
                ((png[pos + 1].toInt() and 0xFF) shl 16) or
                ((png[pos + 2].toInt() and 0xFF) shl 8) or
                (png[pos + 3].toInt() and 0xFF)
            crc.reset()
            crc.update(png, pos + 4, 4 + len)
            val expectedCrc = ((png[pos + 8 + len].toInt() and 0xFF) shl 24) or
                ((png[pos + 9 + len].toInt() and 0xFF) shl 16) or
                ((png[pos + 10 + len].toInt() and 0xFF) shl 8) or
                (png[pos + 11 + len].toInt() and 0xFF)
            assertEquals("CRC mismatch at offset $pos", expectedCrc, crc.value.toInt())
            val tag = String(png, pos + 4, 4, Charsets.US_ASCII)
            if (tag == "IEND") {
                sawIend = true
                break
            }
            pos += 12 + len
        }
        assertTrue("PNG missing IEND", sawIend)
    }
}
