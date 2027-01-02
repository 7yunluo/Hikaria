// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.ApngBlendOp
import im.yunluo7.hikaria.data.ApngCodec
import im.yunluo7.hikaria.data.ApngDisposeOp
import im.yunluo7.hikaria.data.ApngFrameMeta
import im.yunluo7.hikaria.data.GifInspectStatus
import im.yunluo7.hikaria.data.GifStreamSanitizer
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.ui.media.AndroidTiledImageSession
import im.yunluo7.hikaria.ui.media.LocalGalleryImage
import im.yunluo7.hikaria.ui.media.MAX_APNG_CACHE_KIB
import im.yunluo7.hikaria.ui.media.PhotoEditorRenderer
import im.yunluo7.hikaria.ui.media.TileKey
import im.yunluo7.hikaria.ui.media.TiledBitmapCache
import im.yunluo7.hikaria.ui.media.buildGallerySnapshot
import im.yunluo7.hikaria.ui.media.internGalleryMimeType
import im.yunluo7.hikaria.ui.media.nextGifRepairTempFile
import im.yunluo7.hikaria.ui.media.resolveAnimatedMediaEffectiveActive
import im.yunluo7.hikaria.ui.media.resolveGridTilePhysicalPx
import im.yunluo7.hikaria.ui.media.resolvePhysicalDecodePx
import im.yunluo7.hikaria.ui.media.shouldReleaseAnimatedDrawableOnLifecycleStop
import im.yunluo7.hikaria.ui.screens.EMOJI_PANEL_IDLE_UNMOUNT_DELAY_MS
import im.yunluo7.hikaria.ui.screens.hasMarkdownBlocksCacheEntryForTest
import im.yunluo7.hikaria.ui.screens.isChatScreenBackdropActive
import im.yunluo7.hikaria.ui.screens.markdownBlocksCacheSizeForTest
import im.yunluo7.hikaria.ui.screens.parseAndProcessMarkdownCached
import im.yunluo7.hikaria.ui.screens.resolveEmojiPanelIdleUnmountDelayMs
import im.yunluo7.hikaria.ui.screens.trimMarkdownBlocksCache
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.util.zip.CRC32

class AndroidUiMediaMemoryTest {

    @Test
    fun streamingGifInspectCatchesTruncatedPayloadEndingIn0x3BAndStaysBoundedOn4MiB() {
        val dir = Files.createTempDirectory("hikaria-gif-inspect-wave3-test").toFile()
        try {
            val validBytes = minimalGifBytes(withTrailer = true)
            val validFile = File(dir, "valid.gif").apply { writeBytes(validBytes) }
            val validInspect = GifStreamSanitizer.inspectFile(validFile)
            assertEquals(GifInspectStatus.VALID, validInspect.status)
            assertEquals(1, validInspect.completeFrames)

            // Truncated multi-frame GIF whose incomplete second frame happens to end with 0x3B
            // (defeating a naive 1-byte tail peek). Streaming inspectFile must detect NEEDS_REPAIR.
            val truncatedWith0x3B = minimalGifBytes(withTrailer = false) +
                byteArrayOf(0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x3B)
            assertEquals(0x3B.toByte(), truncatedWith0x3B.last())
            val truncatedFile = File(dir, "truncated-ends-3b.gif").apply { writeBytes(truncatedWith0x3B) }
            val truncatedInspect = GifStreamSanitizer.inspectFile(truncatedFile)
            assertEquals(GifInspectStatus.NEEDS_REPAIR, truncatedInspect.status)
            assertEquals(1, truncatedInspect.completeFrames)

            val temp1 = nextGifRepairTempFile(dir)
            val temp2 = nextGifRepairTempFile(dir)
            assertFalse("Temp repair file paths must be unique", temp1.absolutePath == temp2.absolutePath)
            temp1.parentFile?.mkdirs()

            val repaired = GifStreamSanitizer.repairFileTo(
                source = truncatedFile,
                dest = temp1,
                precomputedInspect = truncatedInspect,
            )
            assertTrue(repaired)
            assertTrue(temp1.isFile)
            assertEquals(GifInspectStatus.VALID, GifStreamSanitizer.inspectFile(temp1).status)
            val expectedBytes = GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(truncatedWith0x3B)
            assertNotNull(expectedBytes)
            assertArrayEquals(expectedBytes, temp1.readBytes())

            // Streaming inspectFile on a 4 MiB valid GIF must stay bounded (< 64 KiB heap alloc).
            val largeGif = File(dir, "large-4mib.gif")
            writeLargeValidGif(largeGif, payloadSubBlocks = 16_500)
            assertTrue(largeGif.length() > 4L * 1024L * 1024L)
            assertEquals(GifInspectStatus.VALID, GifStreamSanitizer.inspectFile(largeGif).status)
            val allocBefore = currentThreadAllocatedBytesOrNull()
            val largeInspect = GifStreamSanitizer.inspectFile(largeGif)
            val allocAfter = currentThreadAllocatedBytesOrNull()
            assertEquals(GifInspectStatus.VALID, largeInspect.status)
            assertEquals(1, largeInspect.completeFrames)
            if (allocBefore != null && allocAfter != null) {
                val delta = allocAfter - allocBefore
                assertTrue(
                    "Expected streaming inspectFile on 4 MiB GIF to allocate < 64 KiB, got $delta bytes",
                    delta < 64L * 1024L,
                )
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun streamingMarkdownBypassesCachesAndPreservesSettledRoomMarkdown() {
        trimMarkdownBlocksCache(aggressive = true)
        val options = ChatTextDisplayOptions()
        val settled = List(12) { idx ->
            "# Settled Heading $idx\n\nParagraph with **bold** and `code_$idx`."
        }
        settled.forEach { content ->
            val blocks = parseAndProcessMarkdownCached(content, options, isStreaming = false)
            assertTrue(blocks.isNotEmpty())
            assertTrue(hasMarkdownBlocksCacheEntryForTest(content, options))
        }
        assertEquals(settled.size, markdownBlocksCacheSizeForTest())

        // Simulate 160 progressive AI streaming ticks; none may enter or evict markdownBlocksCache.
        val builder = StringBuilder()
        for (tick in 1..160) {
            builder.append("Token segment $tick with *italic* text. ")
            val prefix = builder.toString()
            val streamedBlocks = parseAndProcessMarkdownCached(prefix, options, isStreaming = true)
            assertTrue(streamedBlocks.isNotEmpty())
            assertFalse(
                "Streaming prefix must not enter markdownBlocksCache",
                hasMarkdownBlocksCacheEntryForTest(prefix, options),
            )
        }
        assertEquals(settled.size, markdownBlocksCacheSizeForTest())
        settled.forEach { content ->
            assertTrue(
                "Settled room Markdown must not be evicted by AI streaming",
                hasMarkdownBlocksCacheEntryForTest(content, options),
            )
        }

        // Once streaming finishes (isStreaming = false), the finalized message caches normally.
        val finalized = builder.toString()
        parseAndProcessMarkdownCached(finalized, options, isStreaming = false)
        assertTrue(hasMarkdownBlocksCacheEntryForTest(finalized, options))
        assertEquals(settled.size + 1, markdownBlocksCacheSizeForTest())
        trimMarkdownBlocksCache(aggressive = true)
    }

    @Test
    fun androidTiledCacheBudgetSupports48MiBQhdViewportsAndProtectsCenterTilesFromEdgeEviction() {
        assertEquals(48L * 1024L * 1024L, AndroidTiledImageSession.MAX_TILE_CACHE_BYTES)
        assertEquals(48, AndroidTiledImageSession.MAX_CACHED_TILES)

        val oneMiB = 512L * 512L * 4L
        // 1. Full QHD+ (32 tiles = 32 MiB) & tablet (30 tiles) fit in default 48 MiB budget with 0 evictions.
        val qhdCache = TiledBitmapCache<String>(sizeOf = { _, _ -> oneMiB })
        val qhdTiles = buildCenterFirstGridKeys(sampleSize = 1, cols = 0 until 4, rows = 0 until 8)
        assertEquals(32, qhdTiles.size)
        qhdTiles.forEach { key -> qhdCache.put(key, "tile-$key") }
        assertEquals(32, qhdCache.size())
        assertEquals(32L * oneMiB, qhdCache.currentBytes())
        qhdTiles.forEach { key -> assertTrue(qhdCache.containsKey(key)) }

        // 2. Under overflow (25 tiles center-first around (2,2) into 16-tile budget),
        //    outer edge tiles must NOT evict the focal center tiles.
        val tightCache = TiledBitmapCache<String>(
            maxBytes = 16L * oneMiB,
            minEntries = 12,
            maxEntries = 16,
            sizeOf = { _, _ -> oneMiB },
        )
        // Seed stale sampleSize=2 tiles first to verify stale zoom levels are evicted before sampleSize=1.
        val staleKey = TileKey(sampleSize = 2, col = 2, row = 2)
        tightCache.put(staleKey, "stale")

        val grid5x5 = buildCenterFirstGridKeys(sampleSize = 1, cols = 0 until 5, rows = 0 until 5)
        val focalCenter = grid5x5.first()
        assertEquals(TileKey(sampleSize = 1, col = 2, row = 2), focalCenter)
        grid5x5.forEach { key -> tightCache.put(key, "tile-$key") }

        assertEquals(16, tightCache.size())
        assertFalse("Stale sampleSize tile must be evicted first", tightCache.containsKey(staleKey))
        // Focal center and its immediate 4-neighbors must remain cached after all outer tiles load.
        assertTrue("Focal center tile must survive outer-edge overflow", tightCache.containsKey(focalCenter))
        assertTrue(tightCache.containsKey(TileKey(1, 2, 1)))
        assertTrue(tightCache.containsKey(TileKey(1, 2, 3)))
        assertTrue(tightCache.containsKey(TileKey(1, 1, 2)))
        assertTrue(tightCache.containsKey(TileKey(1, 3, 2)))

        // 3. Explicit pinVisibleKeys protects pinned center tiles even when non-pinned tiles arrive.
        val pinnedRegion = grid5x5.take(12)
        tightCache.pinVisibleKeys(pinnedRegion)
        for (i in 0 until 10) {
            tightCache.put(TileKey(sampleSize = 1, col = 20 + i, row = 20), "offscreen-$i")
        }
        pinnedRegion.forEach { key ->
            assertTrue("Pinned visible tile $key must survive non-pinned insertions", tightCache.containsKey(key))
        }

        // 4. Unpinned sudden pan shifts focal window to new region and evicts old off-screen tiles.
        tightCache.pinVisibleKeys(emptyList())
        val pannedGrid = buildCenterFirstGridKeys(sampleSize = 1, cols = 30 until 34, rows = 30 until 34)
        pannedGrid.forEach { key -> tightCache.put(key, "panned-$key") }
        assertTrue("New panned focal center must be retained", tightCache.containsKey(pannedGrid.first()))
        assertFalse("Old far-away focal center should be evicted after pan", tightCache.containsKey(focalCenter))
    }

    @Test
    fun animatedMediaRetainsDrawableAcrossOnStopAndApngCacheBudgetIs20MiB() {
        assertFalse(shouldReleaseAnimatedDrawableOnLifecycleStop())
        assertTrue(resolveAnimatedMediaEffectiveActive(animationsActive = true, isActive = true, lifecycleStarted = true))
        assertFalse(resolveAnimatedMediaEffectiveActive(animationsActive = true, isActive = true, lifecycleStarted = false))
        assertFalse(resolveAnimatedMediaEffectiveActive(animationsActive = false, isActive = true, lifecycleStarted = true))
        assertFalse(resolveAnimatedMediaEffectiveActive(animationsActive = true, isActive = false, lifecycleStarted = true))
        assertEquals(20 * 1024, MAX_APNG_CACHE_KIB)
    }

    @Test
    fun apngForEachFrameFromFileMatchesExtractFramesByteForByteAndReusesSingleBuffer() {
        val dir = Files.createTempDirectory("hikaria-apng-file-stream-test").toFile()
        try {
            val apngBytes = buildSyntheticApng(canvasWidth = 4, canvasHeight = 4, numPlays = 2)
            val apngFile = File(dir, "sample.apng").apply { writeBytes(apngBytes) }
            val expectedSeq = ApngCodec.extractFrames(apngBytes, maxFrames = 60)!!

            val streamedMetas = ArrayList<ApngFrameMeta>()
            val streamedPngs = ArrayList<ByteArray>()
            var firstBuf: ByteArray? = null
            var headerFrames = -1

            val parsed = ApngCodec.forEachFrame(
                file = apngFile,
                maxFrames = 60,
                onHeader = { w, h, plays, frameCount ->
                    assertEquals(expectedSeq.canvasWidth, w)
                    assertEquals(expectedSeq.canvasHeight, h)
                    assertEquals(expectedSeq.numPlays, plays)
                    headerFrames = frameCount
                },
                onFrame = { idx, meta, pngBytes, pngLength ->
                    assertEquals(streamedMetas.size, idx)
                    if (firstBuf == null) {
                        firstBuf = pngBytes
                    } else {
                        assertSame("File-backed APNG must reuse single PNG scratch buffer", firstBuf, pngBytes)
                    }
                    streamedMetas.add(meta)
                    streamedPngs.add(pngBytes.copyOf(pngLength))
                },
            )
            assertTrue(parsed)
            assertEquals(expectedSeq.frames.size, headerFrames)
            for (i in expectedSeq.frames.indices) {
                assertArrayEquals(expectedSeq.frames[i].pngBytes, streamedPngs[i])
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun apngForEachFrameMatchesExtractFramesByteForByteAndReusesSingleScratchBuffer() {
        val apngBytes = buildSyntheticApng(canvasWidth = 4, canvasHeight = 4, numPlays = 2)
        val expectedSeq = ApngCodec.extractFrames(apngBytes, maxFrames = 60)
        assertNotNull("Synthetic APNG must parse cleanly", expectedSeq)
        expectedSeq!!
        assertEquals(4, expectedSeq.canvasWidth)
        assertEquals(4, expectedSeq.canvasHeight)
        assertEquals(2, expectedSeq.numPlays)
        assertEquals(3, expectedSeq.frames.size)

        var headerCanvasW = -1
        var headerCanvasH = -1
        var headerPlays = -1
        var headerCount = -1
        val streamedMetas = ArrayList<ApngFrameMeta>()
        val streamedPngs = ArrayList<ByteArray>()
        var firstBufferRef: ByteArray? = null

        val parsed = ApngCodec.forEachFrame(
            bytes = apngBytes,
            maxFrames = 60,
            onHeader = { w, h, plays, frameCount ->
                headerCanvasW = w
                headerCanvasH = h
                headerPlays = plays
                headerCount = frameCount
            },
            onFrame = { index, meta, pngBytes, pngLength ->
                assertEquals(streamedMetas.size, index)
                if (firstBufferRef == null) {
                    firstBufferRef = pngBytes
                } else {
                    assertSame("Expected single reusable PNG scratch buffer across frames", firstBufferRef, pngBytes)
                }
                streamedMetas.add(meta)
                streamedPngs.add(pngBytes.copyOf(pngLength))
            },
        )

        assertTrue(parsed)
        assertEquals(expectedSeq.canvasWidth, headerCanvasW)
        assertEquals(expectedSeq.canvasHeight, headerCanvasH)
        assertEquals(expectedSeq.numPlays, headerPlays)
        assertEquals(expectedSeq.frames.size, headerCount)
        assertEquals(expectedSeq.frames.size, streamedMetas.size)

        for (i in expectedSeq.frames.indices) {
            val exp = expectedSeq.frames[i]
            val meta = streamedMetas[i]
            assertEquals(exp.width, meta.width)
            assertEquals(exp.height, meta.height)
            assertEquals(exp.xOffset, meta.xOffset)
            assertEquals(exp.yOffset, meta.yOffset)
            assertEquals(exp.delayMs, meta.delayMs)
            assertEquals(exp.disposeOp, meta.disposeOp)
            assertEquals(exp.blendOp, meta.blendOp)
            assertArrayEquals("Frame $i standalone PNG bytes mismatch", exp.pngBytes, streamedPngs[i])
            assertEquals(8.toByte(), streamedPngs[i][24])
            assertEquals(6.toByte(), streamedPngs[i][25])
        }

        var called = false
        assertFalse(
            ApngCodec.forEachFrame(
                bytes = byteArrayOf(1, 2, 3, 4),
                onHeader = { _, _, _, _ -> called = true },
                onFrame = { _, _, _, _ -> called = true },
            ),
        )
        assertFalse(called)
    }

    @Test
    fun internGalleryMimeTypeDeduplicatesCommonAndExtraMimeStrings() {
        val jpeg1 = internGalleryMimeType(String("image/jpeg".toCharArray()), "image/jpeg")
        val jpeg2 = internGalleryMimeType(String(" image/jpeg ".toCharArray()), "image/jpeg")
        assertSame(jpeg1, jpeg2)
        assertEquals("image/jpeg", jpeg1)

        val png1 = internGalleryMimeType(String("image/png".toCharArray()), "image/jpeg")
        val png2 = internGalleryMimeType(String("image/png".toCharArray()), "image/jpeg")
        assertSame(png1, png2)

        val mp4 = internGalleryMimeType(String("video/mp4".toCharArray()), "video/mp4")
        val mp4Default = internGalleryMimeType("   ", "video/mp4")
        assertSame(mp4, mp4Default)

        val extraCache = HashMap<String, String>()
        val raw1 = internGalleryMimeType(String("image/x-adobe-dng".toCharArray()), "image/jpeg", extraCache)
        val raw2 = internGalleryMimeType(String("image/x-adobe-dng".toCharArray()), "image/jpeg", extraCache)
        assertSame(raw1, raw2)
        assertEquals("image/x-adobe-dng", raw1)
    }

    @Test
    fun gallerySnapshotDefersFullKeyMapAndResolvesSelectionsWithExactParity() {
        val items = (1..500).map { idx ->
            val bucket = if (idx % 2 == 0) 10L else 20L
            LocalGalleryImage(
                id = idx.toLong(),
                uriString = "content://media/external/images/media/$idx",
                displayName = "IMG_$idx.jpg",
                sizeBytes = 1024L * idx,
                mimeType = "image/jpeg",
                bucketId = bucket,
                bucketName = if (bucket == 10L) "Camera" else "Screenshots",
                dateAddedSec = 1_700_000_000L + idx,
                width = 1080,
                height = 1920,
            )
        }

        val snapshot = buildGallerySnapshot(items, allAlbumName = "全部媒体")
        assertFalse(
            "buildGallerySnapshot must not eagerly allocate mediaByKey HashMap",
            snapshot.isMediaByKeyMaterializedForTest(),
        )
        assertEquals(500, snapshot.allMedia.size)
        assertEquals(250, snapshot.mediaByBucket[10L]?.size)
        assertEquals(250, snapshot.mediaByBucket[20L]?.size)

        assertTrue(snapshot.resolveMediaByKeys(emptyList()).isEmpty())
        val targetKeys = listOf(
            items[0].uriString,
            items[249].uriString,
            items[499].uriString,
            "content://media/external/images/media/999999",
        )
        val resolved = snapshot.resolveMediaByKeys(targetKeys)
        assertEquals(3, resolved.size)
        assertEquals(items[0], resolved[items[0].uriString])
        assertEquals(items[249], resolved[items[249].uriString])
        assertEquals(items[499], resolved[items[499].uriString])
        assertEquals(items[123], snapshot.findMediaByKey(items[123].uriString))
        assertNull(snapshot.findMediaByKey("content://missing"))
        assertFalse(
            "resolveMediaByKeys/findMediaByKey must not trigger full mediaByKey allocation",
            snapshot.isMediaByKeyMaterializedForTest(),
        )

        assertEquals(items[249], snapshot.mediaByKey[items[249].uriString])
        assertTrue(snapshot.isMediaByKeyMaterializedForTest())
        assertEquals(resolved, snapshot.resolveMediaByKeys(targetKeys))
        assertEquals(items[123], snapshot.findMediaByKey(items[123].uriString))
    }

    @Test
    fun physicalPixelSizingHelpersPreserveFullDisplayResolutionAndHandleEdges() {
        assertEquals(132, resolvePhysicalDecodePx(44f, 3.0f))
        assertEquals(174, resolvePhysicalDecodePx(58f, 3.0f))
        assertEquals(232, resolvePhysicalDecodePx(58f, 4.0f))
        assertEquals(308, resolvePhysicalDecodePx(112f, 2.75f))
        assertEquals(60, resolvePhysicalDecodePx(20f, 3.0f))
        assertEquals(1, resolvePhysicalDecodePx(0f, 3.0f))
        assertEquals(1, resolvePhysicalDecodePx(Float.NaN, 3.0f))
        assertEquals(16, resolvePhysicalDecodePx(-5f, 3.0f, minPx = 16))

        assertEquals(
            344,
            resolveGridTilePhysicalPx(
                availableWidthDp = 360f,
                columns = 3,
                horizontalPaddingDp = 2f,
                spacingDp = 6f,
                density = 3.0f,
            ),
        )
        assertEquals(
            648,
            resolveGridTilePhysicalPx(
                availableWidthDp = 444f,
                columns = 2,
                horizontalPaddingDp = 2f,
                spacingDp = 8f,
                density = 3.0f,
            ),
        )
        assertEquals(1, resolveGridTilePhysicalPx(Float.NaN, 0, -1f, -1f, 3.0f))
    }

    @Test
    fun chatBackdropGatedOnStartedVisibilityAndEmojiPanelUses90sIdleDelay() {
        // Active while window is STARTED (visible), including split-screen / translucent dialogs / VideoPlayerDialog.
        assertTrue(
            isChatScreenBackdropActive(
                blurSupported = true,
                windowVisible = true,
                roomMediaWallOpen = false,
                dateCalendarOpen = false,
                mediaPreviewOpen = false,
                senderHistoryOpen = false,
                senderHistorySettled = false,
                senderHistorySwipeProgress = 0f,
            ),
        )
        // Only releases on true background ON_STOP (windowVisible = false).
        assertFalse(
            isChatScreenBackdropActive(
                blurSupported = true,
                windowVisible = false,
                roomMediaWallOpen = false,
                dateCalendarOpen = false,
                mediaPreviewOpen = false,
                senderHistoryOpen = false,
                senderHistorySettled = false,
                senderHistorySwipeProgress = 0f,
            ),
        )
        // Opaque full-screen overlays still release both full-screen GPU backdrops.
        assertFalse(
            isChatScreenBackdropActive(
                blurSupported = true,
                windowVisible = true,
                roomMediaWallOpen = true,
                dateCalendarOpen = false,
                mediaPreviewOpen = false,
                senderHistoryOpen = false,
                senderHistorySettled = false,
                senderHistorySwipeProgress = 0f,
            ),
        )
        // While senderHistory is still sliding in, keep backdrop active so transition never flashes.
        assertTrue(
            isChatScreenBackdropActive(
                blurSupported = true,
                windowVisible = true,
                roomMediaWallOpen = false,
                dateCalendarOpen = false,
                mediaPreviewOpen = false,
                senderHistoryOpen = true,
                senderHistorySettled = false,
                senderHistorySwipeProgress = 0f,
            ),
        )
        // Once settled and opaque, release backdrop.
        assertFalse(
            isChatScreenBackdropActive(
                blurSupported = true,
                windowVisible = true,
                roomMediaWallOpen = false,
                dateCalendarOpen = false,
                mediaPreviewOpen = false,
                senderHistoryOpen = true,
                senderHistorySettled = true,
                senderHistorySwipeProgress = 0f,
            ),
        )
        // As soon as swipe-back reveals ChatScreen underneath, restore backdrop immediately.
        assertTrue(
            isChatScreenBackdropActive(
                blurSupported = true,
                windowVisible = true,
                roomMediaWallOpen = false,
                dateCalendarOpen = false,
                mediaPreviewOpen = false,
                senderHistoryOpen = true,
                senderHistorySettled = true,
                senderHistorySwipeProgress = 0.02f,
            ),
        )

        // Emoji panel idle unmount policy: 90s foreground idle, 0ms immediate when !animationsActive.
        assertEquals(90_000L, EMOJI_PANEL_IDLE_UNMOUNT_DELAY_MS)
        assertNull(resolveEmojiPanelIdleUnmountDelayMs(isHostActive = true, hasMounted = true, animationsActive = true))
        assertNull(resolveEmojiPanelIdleUnmountDelayMs(isHostActive = true, hasMounted = true, animationsActive = false))
        assertNull(resolveEmojiPanelIdleUnmountDelayMs(isHostActive = false, hasMounted = false, animationsActive = false))
        assertEquals(
            0L,
            resolveEmojiPanelIdleUnmountDelayMs(isHostActive = false, hasMounted = true, animationsActive = false),
        )
        assertEquals(
            EMOJI_PANEL_IDLE_UNMOUNT_DELAY_MS,
            resolveEmojiPanelIdleUnmountDelayMs(isHostActive = false, hasMounted = true, animationsActive = true),
        )
    }

    @Test
    fun photoEditorClearPreviewScratchDoesNotAllocateThreadLocalOnCleanThread() {
        PhotoEditorRenderer.clearPreviewScratch(removeThreadLocal = false)
        assertFalse(PhotoEditorRenderer.hasRenderScratchOnCurrentThreadForTest())
        PhotoEditorRenderer.clearPreviewScratch(removeThreadLocal = true)
        assertFalse(PhotoEditorRenderer.hasRenderScratchOnCurrentThreadForTest())
    }

    private fun currentThreadAllocatedBytesOrNull(): Long? = runCatching {
        val bean = ManagementFactory.getThreadMXBean()
        val m = bean.javaClass.getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        @Suppress("DEPRECATION")
        m.invoke(bean, Thread.currentThread().id) as? Long
    }.getOrNull()

    private fun buildCenterFirstGridKeys(
        sampleSize: Int,
        cols: IntRange,
        rows: IntRange,
    ): List<TileKey> {
        val centerCol = (cols.first + cols.last) / 2.0
        val centerRow = (rows.first + rows.last) / 2.0
        val list = ArrayList<TileKey>()
        for (r in rows) {
            for (c in cols) {
                list.add(TileKey(sampleSize = sampleSize, col = c, row = r))
            }
        }
        list.sortWith(
            compareBy<TileKey> {
                val dc = it.col - centerCol
                val dr = it.row - centerRow
                dc * dc + dr * dr
            }.thenBy { it.row }.thenBy { it.col },
        )
        return list
    }

    private fun writeLargeValidGif(file: File, payloadSubBlocks: Int) {
        val subBlock = ByteArray(256).apply {
            this[0] = 255.toByte()
        }
        FileOutputStream(file).use { out ->
            out.write(
                byteArrayOf(
                    'G'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(),
                    '8'.code.toByte(), '9'.code.toByte(), 'a'.code.toByte(),
                    1, 0, 1, 0,
                    0x80.toByte(), 0, 0,
                    0, 0, 0, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
                    0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0,
                    2,
                ),
            )
            repeat(payloadSubBlocks) {
                out.write(subBlock)
            }
            out.write(0) // sub-block terminator
            out.write(0x3B) // GIF trailer
        }
    }

    private fun minimalGifBytes(withTrailer: Boolean): ByteArray {
        val base = byteArrayOf(
            'G'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(),
            '8'.code.toByte(), '9'.code.toByte(), 'a'.code.toByte(),
            1, 0, 1, 0,
            0x80.toByte(), 0, 0,
            0, 0, 0, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0,
            2, 2, 0x4C, 1, 0,
        )
        return if (withTrailer) base + byteArrayOf(0x3B) else base
    }

    private fun buildSyntheticApng(canvasWidth: Int, canvasHeight: Int, numPlays: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        writeChunk(
            out,
            "IHDR",
            ByteArrayOutputStream().apply {
                DataOutputStream(this).apply {
                    writeInt(canvasWidth)
                    writeInt(canvasHeight)
                    writeByte(8)
                    writeByte(6)
                    writeByte(0)
                    writeByte(0)
                    writeByte(0)
                }
            }.toByteArray(),
        )
        writeChunk(out, "sRGB", byteArrayOf(0))
        writeChunk(
            out,
            "acTL",
            ByteArrayOutputStream().apply {
                DataOutputStream(this).apply {
                    writeInt(3)
                    writeInt(numPlays)
                }
            }.toByteArray(),
        )
        writeChunk(out, "fcTL", buildFctl(0, canvasWidth, canvasHeight, 0, 0, 100, 1000, ApngDisposeOp.NONE, ApngBlendOp.SOURCE))
        writeChunk(out, "IDAT", byteArrayOf(0x78, 0x01, 0x63, 0x60, 0x00, 0x00, 0x00, 0x02, 0x00, 0x01))
        writeChunk(out, "fcTL", buildFctl(1, 2, 2, 1, 1, 60, 1000, ApngDisposeOp.BACKGROUND, ApngBlendOp.OVER))
        writeChunk(out, "fdAT", buildFdat(2, byteArrayOf(0x78, 0x01, 0x63, 0x64, 0x00, 0x00, 0x00, 0x03, 0x00, 0x02)))
        writeChunk(out, "fcTL", buildFctl(3, 3, 2, 0, 2, 80, 1000, ApngDisposeOp.PREVIOUS, ApngBlendOp.SOURCE))
        writeChunk(out, "fdAT", buildFdat(4, byteArrayOf(0x78, 0x01, 0x63, 0x62, 0x00, 0x00, 0x00, 0x04, 0x00, 0x03)))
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
        disposeOp: ApngDisposeOp,
        blendOp: ApngBlendOp,
    ): ByteArray = ByteArrayOutputStream().apply {
        DataOutputStream(this).apply {
            writeInt(seq)
            writeInt(w)
            writeInt(h)
            writeInt(x)
            writeInt(y)
            writeShort(delayNum)
            writeShort(delayDen)
            writeByte(disposeOp.code)
            writeByte(blendOp.code)
        }
    }.toByteArray()

    private fun buildFdat(seq: Int, payload: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        DataOutputStream(this).apply {
            writeInt(seq)
            write(payload)
        }
    }.toByteArray()

    private fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val dos = DataOutputStream(out)
        dos.writeInt(data.size)
        out.write(typeBytes)
        out.write(data)
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        dos.writeInt(crc)
    }
}
