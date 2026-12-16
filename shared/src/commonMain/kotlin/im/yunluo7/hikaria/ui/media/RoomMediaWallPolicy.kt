// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.media

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

public const val ROOM_MEDIA_WALL_PAGE_SIZE: Int = 20
public const val ROOM_MEDIA_WALL_MAX_CONSECUTIVE_ZERO_NEW_PAGES: Int = 2
public const val ROOM_MEDIA_WALL_MAX_CONSECUTIVE_EMPTY_FILTER_PAGES: Int = 6

@Immutable
public data class RoomMediaWallLayoutMetrics(
    val columns: Int,
    val spacingDp: Float,
    val horizontalPaddingDp: Float,
    val cornerRadiusDp: Float,
    val prefetchAheadItems: Int,
    val isWideHeader: Boolean,
)

@Immutable
public data class RoomMediaWallPaginationState(
    val fetchedMessages: List<Message> = emptyList(),
    val nextServerOffset: Int = 0,
    val hasMore: Boolean = true,
    val hasCompletedInitialLoad: Boolean = false,
    val consecutiveZeroNewPages: Int = 0,
    val consecutiveEmptyFilterPages: Int = 0,
) {
    public val isAutoFillPaused: Boolean
        get() = consecutiveEmptyFilterPages >= ROOM_MEDIA_WALL_MAX_CONSECUTIVE_EMPTY_FILTER_PAGES

    public fun resetAutoFillPause(): RoomMediaWallPaginationState =
        if (consecutiveEmptyFilterPages == 0) this else copy(consecutiveEmptyFilterPages = 0)
}

@Immutable
public sealed interface RoomMediaGridEntry<T> {
    public val key: String

    @Immutable
    public data class Header<T>(
        override val key: String,
        val title: String,
        val itemCount: Int,
    ) : RoomMediaGridEntry<T>

    @Immutable
    public data class Media<T>(
        override val key: String,
        val item: T,
        val mediaIndex: Int,
    ) : RoomMediaGridEntry<T>
}

private val TILE_DATE_SAME_YEAR_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.getDefault())

private val TILE_DATE_OTHER_YEAR_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.getDefault())

/**
 * Computes responsive grid geometry for the conversation media wall from the container width.
 * Column counts grow monotonically with width so resizing or rotating never causes abrupt drops.
 */
public fun computeRoomMediaWallLayout(
    availableWidthDp: Float,
    isStickerMode: Boolean,
): RoomMediaWallLayoutMetrics {
    val safeWidth = if (availableWidthDp.isFinite()) availableWidthDp.coerceAtLeast(240f) else 360f
    val horizontalPadding = when {
        safeWidth >= 1000f -> 16f
        safeWidth >= 600f -> 10f
        else -> 4f
    }
    val spacing = when {
        safeWidth >= 1000f -> 8f
        safeWidth >= 600f -> 5f
        else -> 3f
    }
    val cornerRadius = when {
        safeWidth >= 1000f -> 10f
        safeWidth >= 600f -> 8f
        else -> 6f
    }
    val contentWidth = (safeWidth - horizontalPadding * 2f).coerceAtLeast(200f)
    val columns = if (isStickerMode) {
        val idealTileDp = (76f + ((contentWidth - 360f).coerceAtLeast(0f) * 0.035f)).coerceIn(76f, 128f)
        ((contentWidth + spacing) / (idealTileDp + spacing)).toInt().coerceIn(4, 14)
    } else {
        val idealTileDp = (96f + ((contentWidth - 360f).coerceAtLeast(0f) * 0.045f)).coerceIn(96f, 180f)
        ((contentWidth + spacing) / (idealTileDp + spacing)).toInt().coerceIn(3, 12)
    }
    val prefetchAheadItems = (columns * 3).coerceAtLeast(12)
    return RoomMediaWallLayoutMetrics(
        columns = columns,
        spacingDp = spacing,
        horizontalPaddingDp = horizontalPadding,
        cornerRadiusDp = cornerRadius,
        prefetchAheadItems = prefetchAheadItems,
        isWideHeader = safeWidth >= 600f,
    )
}

public fun normalizeRoomMediaEpochMs(rawTime: Long): Long = when {
    rawTime <= 0L -> 0L
    rawTime < 10_000_000_000L -> rawTime * 1000L
    else -> rawTime
}

/**
 * Merges paginated server/cache messages with in-memory room fallback messages,
 * deduplicating by message ID and sorting strictly newest-first.
 */
public fun mergeRoomMediaMessages(
    fetchedMessages: List<Message>,
    fallbackMessages: List<Message>,
): List<Message> {
    if (fetchedMessages.isEmpty() && fallbackMessages.isEmpty()) return emptyList()
    val byId = LinkedHashMap<String, Message>(fetchedMessages.size + fallbackMessages.size)
    for (msg in fetchedMessages) {
        val prev = byId[msg.id]
        byId[msg.id] = if (prev != null) {
            MessageVisualClassifier.preserveRichFileMetadata(incoming = msg, existing = prev)
        } else {
            msg
        }
    }
    for (msg in fallbackMessages) {
        val existing = byId[msg.id]
        if (existing != null) {
            byId[msg.id] = MessageVisualClassifier.preserveRichFileMetadata(incoming = existing, existing = msg)
        } else if (msg.files.any { it.isImage && it.url.isNotBlank() }) {
            byId[msg.id] = msg
        }
    }
    return byId.values.sortedWith(
        compareByDescending<Message> { normalizeRoomMediaEpochMs(it.time) }
            .thenByDescending { it.id },
    )
}

/**
 * Applies a successful image-history page response to the pagination state.
 * Advances server offset by the raw fetched batch size to avoid overlap stalls,
 * and stops pagination if consecutive pages yield no new unique messages.
 */
public fun reduceRoomMediaWallPageSuccess(
    previous: RoomMediaWallPaginationState,
    fetchedPage: List<Message>,
    reset: Boolean,
    countMatchingItems: (Message) -> Int,
    pageSize: Int = ROOM_MEDIA_WALL_PAGE_SIZE,
): RoomMediaWallPaginationState {
    val baseMessages = if (reset) emptyList() else previous.fetchedMessages
    val existingIds = baseMessages.mapTo(HashSet(baseMessages.size)) { it.id }
    val uniqueAdditions = fetchedPage.filter { it.id.isNotBlank() && existingIds.add(it.id) }
    val combined = if (uniqueAdditions.isEmpty()) {
        baseMessages
    } else {
        ArrayList<Message>(baseMessages.size + uniqueAdditions.size).apply {
            addAll(baseMessages)
            addAll(uniqueAdditions)
        }
    }
    val nextOffset = (if (reset) 0 else previous.nextServerOffset) + fetchedPage.size
    val nextZeroNewPages = when {
        reset -> 0
        uniqueAdditions.isEmpty() && fetchedPage.isNotEmpty() -> previous.consecutiveZeroNewPages + 1
        else -> 0
    }
    val nextHasMore = fetchedPage.size >= pageSize &&
        nextZeroNewPages < ROOM_MEDIA_WALL_MAX_CONSECUTIVE_ZERO_NEW_PAGES

    val addedMatchingCount = uniqueAdditions.sumOf { countMatchingItems(it).coerceAtLeast(0) }
    val nextEmptyFilterPages = when {
        !nextHasMore -> 0
        reset -> if (addedMatchingCount > 0) 0 else 1
        addedMatchingCount > 0 -> 0
        else -> previous.consecutiveEmptyFilterPages + 1
    }

    return RoomMediaWallPaginationState(
        fetchedMessages = combined,
        nextServerOffset = nextOffset,
        hasMore = nextHasMore,
        hasCompletedInitialLoad = true,
        consecutiveZeroNewPages = nextZeroNewPages,
        consecutiveEmptyFilterPages = nextEmptyFilterPages,
    )
}

/**
 * Decides whether the media wall should automatically load the next page.
 * Handles both viewport underfill (wide screens / sparse filtered tabs) and scroll-near-bottom prefetch.
 */
public fun shouldAutoLoadNextRoomMediaPage(
    hasCompletedInitialLoad: Boolean,
    isLoading: Boolean,
    hasMore: Boolean,
    hasError: Boolean,
    autoFillPaused: Boolean,
    visibleMediaCount: Int,
    totalGridItemsCount: Int,
    lastVisibleGridItemIndex: Int,
    canScrollForward: Boolean,
    prefetchAheadItems: Int,
): Boolean {
    if (!hasCompletedInitialLoad || isLoading || !hasMore || hasError || autoFillPaused) {
        return false
    }
    if (visibleMediaCount == 0) {
        return true
    }
    if (totalGridItemsCount <= 0) {
        return false
    }
    if (!canScrollForward) {
        return true
    }
    val thresholdIndex = (totalGridItemsCount - prefetchAheadItems.coerceAtLeast(1)).coerceAtLeast(0)
    return lastVisibleGridItemIndex >= thresholdIndex
}

/**
 * Groups newest-first media items into chronological year-month sections for a single flat LazyVerticalGrid.
 */
public fun <T> buildRoomMediaGridEntries(
    items: List<T>,
    timeSelector: (T) -> Long,
    itemKeySelector: (index: Int, item: T) -> String,
    zoneId: ZoneId = ZoneId.systemDefault(),
): List<RoomMediaGridEntry<T>> {
    if (items.isEmpty()) return emptyList()
    val entries = ArrayList<RoomMediaGridEntry<T>>(items.size + 8)
    var currentBucketKey: String? = null
    var currentBucketTitle = ""
    var currentBucketItems = ArrayList<Pair<Int, T>>()
    var sectionOrdinal = 0

    fun flushBucket() {
        val bucketKey = currentBucketKey ?: return
        if (currentBucketItems.isEmpty()) return
        entries.add(
            RoomMediaGridEntry.Header(
                key = "hdr-$bucketKey-$sectionOrdinal",
                title = currentBucketTitle,
                itemCount = currentBucketItems.size,
            ),
        )
        sectionOrdinal += 1
        for ((mediaIndex, item) in currentBucketItems) {
            entries.add(
                RoomMediaGridEntry.Media(
                    key = itemKeySelector(mediaIndex, item),
                    item = item,
                    mediaIndex = mediaIndex,
                ),
            )
        }
        currentBucketItems = ArrayList()
    }

    for (index in items.indices) {
        val item = items[index]
        val epochMs = normalizeRoomMediaEpochMs(timeSelector(item))
        val (bucketKey, bucketTitle) = if (epochMs > 0L) {
            val zoned = Instant.ofEpochMilli(epochMs).atZone(zoneId)
            val year = zoned.year
            val month = zoned.monthValue
            val key = "%04d-%02d".format(Locale.US, year, month)
            key to "${year}年${month}月"
        } else {
            "unknown" to "更早"
        }
        if (bucketKey != currentBucketKey) {
            flushBucket()
            currentBucketKey = bucketKey
            currentBucketTitle = bucketTitle
        }
        currentBucketItems.add(index to item)
    }
    flushBucket()
    return entries
}

public fun isAnimatedMediaFile(
    file: MessageFile,
    cacheKey: String? = null,
): Boolean {
    val cached = MediaVisualMetaCache.get(cacheKey, file.url)
    if (cached != null) return cached.isAnimated
    if (file.type.equals("image/gif", ignoreCase = true) ||
        file.type.equals("image/apng", ignoreCase = true)
    ) {
        return true
    }
    val lowerName = file.name.orEmpty().lowercase(Locale.ROOT)
    return lowerName.endsWith(".gif") || lowerName.endsWith(".apng")
}

public fun formatRoomMediaTileDate(
    rawTime: Long,
    fallbackDate: String,
    nowEpochMs: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val epochMs = normalizeRoomMediaEpochMs(rawTime)
    if (epochMs <= 0L) return fallbackDate.trim()
    val zoned = Instant.ofEpochMilli(epochMs).atZone(zoneId)
    val nowYear = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).year
    return if (zoned.year == nowYear) {
        zoned.format(TILE_DATE_SAME_YEAR_FORMATTER)
    } else {
        zoned.format(TILE_DATE_OTHER_YEAR_FORMATTER)
    }
}
