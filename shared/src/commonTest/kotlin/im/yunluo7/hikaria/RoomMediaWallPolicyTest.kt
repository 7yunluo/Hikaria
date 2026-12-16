// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.ui.media.ROOM_MEDIA_WALL_MAX_CONSECUTIVE_EMPTY_FILTER_PAGES
import im.yunluo7.hikaria.ui.media.ROOM_MEDIA_WALL_MAX_CONSECUTIVE_ZERO_NEW_PAGES
import im.yunluo7.hikaria.ui.media.ROOM_MEDIA_WALL_PAGE_SIZE
import im.yunluo7.hikaria.ui.media.RoomMediaGridEntry
import im.yunluo7.hikaria.ui.media.RoomMediaWallPaginationState
import im.yunluo7.hikaria.ui.media.buildRoomMediaGridEntries
import im.yunluo7.hikaria.ui.media.computeRoomMediaWallLayout
import im.yunluo7.hikaria.ui.media.formatRoomMediaTileDate
import im.yunluo7.hikaria.ui.media.isAnimatedMediaFile
import im.yunluo7.hikaria.ui.media.mergeRoomMediaMessages
import im.yunluo7.hikaria.ui.media.normalizeRoomMediaEpochMs
import im.yunluo7.hikaria.ui.media.reduceRoomMediaWallPageSuccess
import im.yunluo7.hikaria.ui.media.shouldAutoLoadNextRoomMediaPage
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoomMediaWallPolicyTest {

    private fun imageMessage(
        id: String,
        time: Long,
        url: String = "https://example.com/$id.jpg",
        type: String = "image/jpeg",
        isFace: Boolean = false,
    ): Message = Message(
        id = id,
        roomId = 10001L,
        senderId = 20002L,
        username = "测试用户",
        content = "",
        timestamp = "12:00",
        time = time,
        files = listOf(
            MessageFile(
                url = url,
                type = type,
                name = "$id.jpg",
                isFace = isFace,
            ),
        ),
    )

    @Test
    fun adaptiveColumnsGrowMonotonicallyWithDeviceWidth() {
        var prevPhotoCols = 0
        var prevStickerCols = 0
        for (width in 240..3000) {
            val photoLayout = computeRoomMediaWallLayout(width.toFloat(), isStickerMode = false)
            val stickerLayout = computeRoomMediaWallLayout(width.toFloat(), isStickerMode = true)
            assertTrue(
                photoLayout.columns >= prevPhotoCols,
                "Photo columns dropped at width=$width: $prevPhotoCols -> ${photoLayout.columns}",
            )
            assertTrue(
                stickerLayout.columns >= prevStickerCols,
                "Sticker columns dropped at width=$width: $prevStickerCols -> ${stickerLayout.columns}",
            )
            assertTrue(stickerLayout.columns >= photoLayout.columns)
            assertTrue(photoLayout.prefetchAheadItems >= 12)
            assertTrue(stickerLayout.prefetchAheadItems >= 12)
            prevPhotoCols = photoLayout.columns
            prevStickerCols = stickerLayout.columns
        }

        val phone360 = computeRoomMediaWallLayout(360f, isStickerMode = false)
        assertEquals(3, phone360.columns)
        assertFalse(phone360.isWideHeader)

        val phone412 = computeRoomMediaWallLayout(412f, isStickerMode = false)
        assertEquals(4, phone412.columns)

        val tablet840 = computeRoomMediaWallLayout(840f, isStickerMode = false)
        assertTrue(tablet840.columns in 6..7)
        assertTrue(tablet840.isWideHeader)

        val desktop1920 = computeRoomMediaWallLayout(1920f, isStickerMode = false)
        assertTrue(desktop1920.columns >= 10)

        val invalid = computeRoomMediaWallLayout(Float.NaN, isStickerMode = false)
        assertEquals(3, invalid.columns)
    }

    @Test
    fun mergesFetchedAndFallbackMessagesNewestFirstWithMixedTimeUnits() {
        val fetchedNewer = imageMessage("m-new", time = 1_765_000_000_000L, url = "https://example.com/fresh.jpg")
        val fallbackDuplicate = imageMessage("m-new", time = 1_765_000_000L, url = "https://example.com/stale.jpg")
        val fallbackOlderSeconds = imageMessage("m-mid", time = 1_764_000_000L)
        val fallbackNonImage = Message(
            id = "m-text",
            roomId = 10001L,
            senderId = 20002L,
            username = "测试用户",
            content = "纯文本",
            timestamp = "12:00",
            time = 1_766_000_000_000L,
            files = emptyList(),
        )
        val fetchedOldest = imageMessage("m-old", time = 1_763_000_000_000L)

        val merged = mergeRoomMediaMessages(
            fetchedMessages = listOf(fetchedOldest, fetchedNewer),
            fallbackMessages = listOf(fallbackDuplicate, fallbackOlderSeconds, fallbackNonImage),
        )
        assertEquals(listOf("m-new", "m-mid", "m-old"), merged.map { it.id })
        assertEquals("https://example.com/fresh.jpg", merged.first().files.first().url)
        assertEquals(1_764_000_000_000L, normalizeRoomMediaEpochMs(1_764_000_000L))
    }

    @Test
    fun paginationAdvancesServerOffsetAndStopsOnDuplicatesOrEnd() {
        val page1 = (0 until ROOM_MEDIA_WALL_PAGE_SIZE).map { idx ->
            imageMessage("p1-$idx", time = 1_765_000_000_000L - idx * 1000L)
        }
        var state = reduceRoomMediaWallPageSuccess(
            previous = RoomMediaWallPaginationState(),
            fetchedPage = page1,
            reset = true,
            countMatchingItems = { 1 },
        )
        assertEquals(ROOM_MEDIA_WALL_PAGE_SIZE, state.nextServerOffset)
        assertTrue(state.hasMore)
        assertTrue(state.hasCompletedInitialLoad)
        assertEquals(ROOM_MEDIA_WALL_PAGE_SIZE, state.fetchedMessages.size)

        // Page 2 with 2 overlapping IDs still advances server offset by full batch size.
        val page2 = listOf(page1[18], page1[19]) + (0 until ROOM_MEDIA_WALL_PAGE_SIZE - 2).map { idx ->
            imageMessage("p2-$idx", time = 1_764_000_000_000L - idx * 1000L)
        }
        state = reduceRoomMediaWallPageSuccess(
            previous = state,
            fetchedPage = page2,
            reset = false,
            countMatchingItems = { 1 },
        )
        assertEquals(ROOM_MEDIA_WALL_PAGE_SIZE * 2, state.nextServerOffset)
        assertEquals(ROOM_MEDIA_WALL_PAGE_SIZE * 2 - 2, state.fetchedMessages.size)
        assertTrue(state.hasMore)

        // Repeated duplicate-only pages stop pagination to prevent infinite loops.
        repeat(ROOM_MEDIA_WALL_MAX_CONSECUTIVE_ZERO_NEW_PAGES) {
            state = reduceRoomMediaWallPageSuccess(
                previous = state,
                fetchedPage = page2,
                reset = false,
                countMatchingItems = { 1 },
            )
        }
        assertFalse(state.hasMore)
    }

    @Test
    fun emptyFilteredPagesPauseAutoFillAfterThresholdAndResumeOnReset() {
        var state = RoomMediaWallPaginationState()
        repeat(ROOM_MEDIA_WALL_MAX_CONSECUTIVE_EMPTY_FILTER_PAGES) { pageIdx ->
            val stickersOnlyPage = (0 until ROOM_MEDIA_WALL_PAGE_SIZE).map { idx ->
                imageMessage("s-$pageIdx-$idx", time = 1_765_000_000_000L - (pageIdx * 100 + idx) * 1000L, isFace = true)
            }
            state = reduceRoomMediaWallPageSuccess(
                previous = state,
                fetchedPage = stickersOnlyPage,
                reset = pageIdx == 0,
                countMatchingItems = { 0 },
            )
        }
        assertTrue(state.hasMore)
        assertTrue(state.isAutoFillPaused)
        assertFalse(
            shouldAutoLoadNextRoomMediaPage(
                hasCompletedInitialLoad = state.hasCompletedInitialLoad,
                isLoading = false,
                hasMore = state.hasMore,
                hasError = false,
                autoFillPaused = state.isAutoFillPaused,
                visibleMediaCount = 0,
                totalGridItemsCount = 0,
                lastVisibleGridItemIndex = -1,
                canScrollForward = false,
                prefetchAheadItems = 12,
            ),
        )

        val resumed = state.resetAutoFillPause()
        assertFalse(resumed.isAutoFillPaused)
        assertTrue(
            shouldAutoLoadNextRoomMediaPage(
                hasCompletedInitialLoad = resumed.hasCompletedInitialLoad,
                isLoading = false,
                hasMore = resumed.hasMore,
                hasError = false,
                autoFillPaused = resumed.isAutoFillPaused,
                visibleMediaCount = 0,
                totalGridItemsCount = 0,
                lastVisibleGridItemIndex = -1,
                canScrollForward = false,
                prefetchAheadItems = 12,
            ),
        )
    }

    @Test
    fun autoLoadTriggerHandlesUnderfillPrefetchAndGuards() {
        // Blocked before initial load completes
        assertFalse(
            shouldAutoLoadNextRoomMediaPage(
                hasCompletedInitialLoad = false,
                isLoading = false,
                hasMore = true,
                hasError = false,
                autoFillPaused = false,
                visibleMediaCount = 10,
                totalGridItemsCount = 12,
                lastVisibleGridItemIndex = 11,
                canScrollForward = false,
                prefetchAheadItems = 12,
            ),
        )
        // Blocked on error so user must tap retry rather than looping
        assertFalse(
            shouldAutoLoadNextRoomMediaPage(
                hasCompletedInitialLoad = true,
                isLoading = false,
                hasMore = true,
                hasError = true,
                autoFillPaused = false,
                visibleMediaCount = 10,
                totalGridItemsCount = 12,
                lastVisibleGridItemIndex = 11,
                canScrollForward = false,
                prefetchAheadItems = 12,
            ),
        )
        // Wide viewport underfill triggers auto-load even before scrolling
        assertTrue(
            shouldAutoLoadNextRoomMediaPage(
                hasCompletedInitialLoad = true,
                isLoading = false,
                hasMore = true,
                hasError = false,
                autoFillPaused = false,
                visibleMediaCount = 20,
                totalGridItemsCount = 22,
                lastVisibleGridItemIndex = 21,
                canScrollForward = false,
                prefetchAheadItems = 18,
            ),
        )
        // Scroll far from bottom does not trigger
        assertFalse(
            shouldAutoLoadNextRoomMediaPage(
                hasCompletedInitialLoad = true,
                isLoading = false,
                hasMore = true,
                hasError = false,
                autoFillPaused = false,
                visibleMediaCount = 80,
                totalGridItemsCount = 84,
                lastVisibleGridItemIndex = 20,
                canScrollForward = true,
                prefetchAheadItems = 18,
            ),
        )
        // Scroll entering prefetch threshold triggers seamlessly
        assertTrue(
            shouldAutoLoadNextRoomMediaPage(
                hasCompletedInitialLoad = true,
                isLoading = false,
                hasMore = true,
                hasError = false,
                autoFillPaused = false,
                visibleMediaCount = 80,
                totalGridItemsCount = 84,
                lastVisibleGridItemIndex = 66,
                canScrollForward = true,
                prefetchAheadItems = 18,
            ),
        )
    }

    @Test
    fun groupsMediaIntoMonthlySectionsWithUniqueKeys() {
        val dec15 = 1_797_336_000_000L // 2026-12-15T12:00:00Z
        val dec01 = 1_796_126_400_000L // 2026-12-01T12:00:00Z
        val nov10 = 1_794_312_000_000L // 2026-11-10T12:00:00Z
        val items = listOf(
            "a" to dec15,
            "b" to dec01,
            "c" to nov10,
            "d" to 0L,
        )

        val entries = buildRoomMediaGridEntries(
            items = items,
            timeSelector = { it.second },
            itemKeySelector = { idx, item -> "item-${item.first}-$idx" },
            zoneId = ZoneOffset.UTC,
        )

        val headers = entries.filterIsInstance<RoomMediaGridEntry.Header<Pair<String, Long>>>()
        assertEquals(listOf("2026年12月", "2026年11月", "更早"), headers.map { it.title })
        assertEquals(listOf(2, 1, 1), headers.map { it.itemCount })
        assertEquals(entries.size, entries.map { it.key }.toSet().size)
    }

    @Test
    fun detectsAnimatedMediaAndFormatsTileDates() {
        MediaVisualMetaCache.clear()
        val gifFile = MessageFile(url = "https://example.com/a.gif", type = "image/gif", name = "a.gif")
        val jpgFile = MessageFile(url = "https://example.com/b.jpg", type = "image/jpeg", name = "b.jpg")
        assertTrue(isAnimatedMediaFile(gifFile))
        assertFalse(isAnimatedMediaFile(jpgFile))

        MediaVisualMetaCache.put("cached-anim", jpgFile.url, DecodedMediaMeta(320, 320, isAnimated = true, isSticker = true))
        assertTrue(isAnimatedMediaFile(jpgFile, "cached-anim"))
        MediaVisualMetaCache.clear()

        val nowDec2026 = 1_797_336_000_000L // 2026-12-15T12:00:00Z
        val sameYear = 1_796_126_400_000L   // 2026-12-01T12:00:00Z
        val prevYear = 1_733_054_400_000L   // 2024-12-01T12:00:00Z
        assertEquals("12-01 12:00", formatRoomMediaTileDate(sameYear, "", nowEpochMs = nowDec2026, zoneId = ZoneOffset.UTC))
        assertEquals("2024-12-01", formatRoomMediaTileDate(prevYear, "", nowEpochMs = nowDec2026, zoneId = ZoneOffset.UTC))
        assertEquals("昨天", formatRoomMediaTileDate(0L, "昨天", nowEpochMs = nowDec2026, zoneId = ZoneOffset.UTC))
    }

    @Test
    fun mergingFetchedAndFallbackPreservesStickerFlagsAndDimensions() {
        val fetchedFromBridge = Message(
            id = "m-self-sticker",
            roomId = -1001L,
            senderId = 100L,
            username = "我",
            content = "",
            timestamp = "12:00",
            time = 1_765_000_000_000L,
            isSelf = true,
            files = listOf(
                MessageFile(
                    type = "image/jpeg",
                    url = "https://example.com/fresh-url.png",
                    isFace = false,
                    picSubType = null,
                    width = null,
                    height = null,
                ),
            ),
        )
        val localReconciled = fetchedFromBridge.copy(
            files = listOf(
                MessageFile(
                    type = "image/png",
                    url = "https://example.com/old-url.png",
                    isFace = true,
                    picSubType = MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER,
                    width = 320,
                    height = 240,
                    summary = "[动画表情]",
                ),
            ),
        )

        val mergedForWall = mergeRoomMediaMessages(
            fetchedMessages = listOf(fetchedFromBridge),
            fallbackMessages = listOf(localReconciled),
        )
        val wallFile = mergedForWall.single().files.single()
        assertEquals("https://example.com/fresh-url.png", wallFile.url)
        assertTrue(wallFile.isFace)
        assertEquals(MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER, wallFile.picSubType)
        assertEquals(320, wallFile.width)
        assertEquals(240, wallFile.height)
        assertEquals("[动画表情]", wallFile.summary)

        val dedupedWindow = MessageWindowReducer.sortAndDedupe(listOf(localReconciled, fetchedFromBridge))
        val windowFile = dedupedWindow.single().files.single()
        assertEquals("https://example.com/fresh-url.png", windowFile.url)
        assertTrue(windowFile.isFace)
        assertEquals(MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER, windowFile.picSubType)
        assertEquals(320, windowFile.width)
        assertEquals(240, windowFile.height)
    }
}
