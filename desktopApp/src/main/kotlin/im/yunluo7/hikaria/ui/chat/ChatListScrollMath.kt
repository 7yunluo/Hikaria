// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import im.yunluo7.hikaria.data.MessageWindowReducer

data class RoomScrollAnchor(
    val anchorMessageId: String,
    val scrollOffset: Int,
    val wasAtBottom: Boolean,
)

object ChatListScrollMath {

    fun chronoToLazyIndex(
        chronoIndex: Int,
        messageCount: Int,
        bottomOffset: Int,
    ): Int {
        if (messageCount <= 0) return 0
        return (bottomOffset + (messageCount - 1 - chronoIndex)).coerceAtLeast(bottomOffset)
    }

    fun lazyToChronoIndex(
        lazyIndex: Int,
        messageCount: Int,
        bottomOffset: Int,
    ): Int? {
        val revIdx = lazyIndex - bottomOffset
        return if (revIdx in 0 until messageCount) {
            messageCount - 1 - revIdx
        } else {
            null
        }
    }

    fun computeNewestVisibleChronoIndex(
        visibleLazyIndices: List<Int>,
        messageCount: Int,
        bottomOffset: Int,
    ): Int {
        if (messageCount <= 0 || visibleLazyIndices.isEmpty()) return -1
        var maxChrono = -1
        for (i in visibleLazyIndices.indices) {
            val chrono = lazyToChronoIndex(visibleLazyIndices[i], messageCount, bottomOffset)
            if (chrono != null && chrono > maxChrono) {
                maxChrono = chrono
            }
        }
        return maxChrono
    }

    fun computeOldestVisibleChronoIndex(
        visibleLazyIndices: List<Int>,
        messageCount: Int,
        bottomOffset: Int,
    ): Int {
        if (messageCount <= 0 || visibleLazyIndices.isEmpty()) return -1
        var minChrono = Int.MAX_VALUE
        for (i in visibleLazyIndices.indices) {
            val chrono = lazyToChronoIndex(visibleLazyIndices[i], messageCount, bottomOffset)
            if (chrono != null && chrono < minChrono) {
                minChrono = chrono
            }
        }
        return if (minChrono == Int.MAX_VALUE) -1 else minChrono
    }

    internal fun computeNewestVisibleChronoIndexFromItems(
        visibleItems: List<LazyListItemInfo>,
        messageCount: Int,
        bottomOffset: Int,
    ): Int {
        if (messageCount <= 0 || visibleItems.isEmpty()) return -1
        // LazyListLayoutInfo.visibleItemsInfo 按 index 严格升序排列：
        // 首个落入消息区间的项即为最小 lazyIndex，对应最大 chronoIndex（最新可见消息），均摊 O(1)。
        val maxIdx = bottomOffset + messageCount
        for (i in visibleItems.indices) {
            val idx = visibleItems[i].index
            if (idx in bottomOffset until maxIdx) {
                return messageCount - 1 - (idx - bottomOffset)
            }
        }
        return -1
    }

    internal fun computeOldestVisibleChronoIndexFromItems(
        visibleItems: List<LazyListItemInfo>,
        messageCount: Int,
        bottomOffset: Int,
    ): Int {
        if (messageCount <= 0 || visibleItems.isEmpty()) return -1
        // 反向扫描首个落入消息区间的项即为最大 lazyIndex，对应最小 chronoIndex（最早可见消息），均摊 O(1)。
        val maxIdx = bottomOffset + messageCount
        for (i in visibleItems.lastIndex downTo 0) {
            val idx = visibleItems[i].index
            if (idx in bottomOffset until maxIdx) {
                return messageCount - 1 - (idx - bottomOffset)
            }
        }
        return -1
    }

    /**
     * Resolves the chronological index of the topmost visually readable message in a
     * `reverseLayout = true` LazyColumn, ignoring items scrolled mostly past [viewportEndOffset]
     * behind top floating headers.
     */
    fun computeTopVisibleChronoIndex(
        visibleItemMetrics: List<Triple<Int, Int, Int>>,
        viewportEndOffset: Int,
        messageCount: Int,
        bottomOffset: Int,
    ): Int {
        if (messageCount <= 0 || visibleItemMetrics.isEmpty()) return -1
        val maxIdx = bottomOffset + messageCount
        var lastMsgLazyIdx = -1
        var topContainedLazyIdx = -1
        for (i in visibleItemMetrics.lastIndex downTo 0) {
            val (lazyIdx, offset, size) = visibleItemMetrics[i]
            if (lazyIdx in bottomOffset until maxIdx) {
                if (lastMsgLazyIdx < 0) {
                    lastMsgLazyIdx = lazyIdx
                }
                if (offset + size / 2 <= viewportEndOffset) {
                    topContainedLazyIdx = lazyIdx
                    break
                }
            }
        }
        val chosenLazy = if (topContainedLazyIdx >= 0) topContainedLazyIdx else lastMsgLazyIdx
        return if (chosenLazy >= 0) {
            lazyToChronoIndex(chosenLazy, messageCount, bottomOffset) ?: -1
        } else {
            -1
        }
    }

    internal fun computeTopVisibleChronoIndexFromLayout(
        layoutInfo: LazyListLayoutInfo,
        messageCount: Int,
        bottomOffset: Int,
    ): Int {
        if (messageCount <= 0) return -1
        val items = layoutInfo.visibleItemsInfo
        if (items.isEmpty()) return -1
        val maxIdx = bottomOffset + messageCount
        val viewportEnd = layoutInfo.viewportEndOffset
        var lastMsgLazyIdx = -1
        var topContainedLazyIdx = -1
        for (i in items.lastIndex downTo 0) {
            val item = items[i]
            val lazyIdx = item.index
            if (lazyIdx in bottomOffset until maxIdx) {
                if (lastMsgLazyIdx < 0) {
                    lastMsgLazyIdx = lazyIdx
                }
                if (item.offset + item.size / 2 <= viewportEnd) {
                    topContainedLazyIdx = lazyIdx
                    break
                }
            }
        }
        val chosenLazy = if (topContainedLazyIdx >= 0) topContainedLazyIdx else lastMsgLazyIdx
        return if (chosenLazy >= 0) {
            lazyToChronoIndex(chosenLazy, messageCount, bottomOffset) ?: -1
        } else {
            -1
        }
    }

    fun computeIsAtBottom(
        newestVisibleChronoIndex: Int,
        firstVisibleLazyIndex: Int,
        messageCount: Int,
        bottomOffset: Int,
        hasMoreNewer: Boolean,
    ): Boolean {
        if (hasMoreNewer) return false
        if (messageCount == 0) return true
        return newestVisibleChronoIndex >= messageCount - 1 || firstVisibleLazyIndex <= bottomOffset
    }

    fun shouldPrefetchOlder(
        roomReady: Boolean,
        isProgrammaticScrolling: Boolean,
        isInitialLoading: Boolean,
        isLoadingOlder: Boolean,
        isJumping: Boolean,
        hasMoreOlder: Boolean,
        olderLoadError: String?,
        oldestVisibleChronoIndex: Int,
        messageCount: Int,
        prefetchThreshold: Int = MessageWindowReducer.PREFETCH_OLDER_THRESHOLD,
    ): Boolean =
        roomReady &&
            !isProgrammaticScrolling &&
            !isInitialLoading &&
            !isLoadingOlder &&
            !isJumping &&
            hasMoreOlder &&
            olderLoadError == null &&
            messageCount > 0 &&
            oldestVisibleChronoIndex in 0..prefetchThreshold

    fun shouldPrefetchNewer(
        roomReady: Boolean,
        isProgrammaticScrolling: Boolean,
        isInitialLoading: Boolean,
        isLoadingNewer: Boolean,
        isJumping: Boolean,
        hasMoreNewer: Boolean,
        newerLoadError: String?,
        newestVisibleChronoIndex: Int,
        messageCount: Int,
        prefetchThreshold: Int = MessageWindowReducer.PREFETCH_NEWER_THRESHOLD,
    ): Boolean =
        roomReady &&
            !isProgrammaticScrolling &&
            !isInitialLoading &&
            !isLoadingNewer &&
            !isJumping &&
            hasMoreNewer &&
            newerLoadError == null &&
            messageCount > 0 &&
            newestVisibleChronoIndex >= 0 &&
            (messageCount - 1 - newestVisibleChronoIndex) <= prefetchThreshold
}
