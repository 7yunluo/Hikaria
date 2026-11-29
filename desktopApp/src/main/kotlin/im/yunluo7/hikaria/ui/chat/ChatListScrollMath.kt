// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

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
        return visibleLazyIndices
            .mapNotNull { lazyToChronoIndex(it, messageCount, bottomOffset) }
            .maxOrNull() ?: -1
    }

    fun computeOldestVisibleChronoIndex(
        visibleLazyIndices: List<Int>,
        messageCount: Int,
        bottomOffset: Int,
    ): Int {
        if (messageCount <= 0 || visibleLazyIndices.isEmpty()) return -1
        return visibleLazyIndices
            .mapNotNull { lazyToChronoIndex(it, messageCount, bottomOffset) }
            .minOrNull() ?: -1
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
