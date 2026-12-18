// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.ui.chat.ChatListScrollMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatListScrollMathTest {

    @Test
    fun chronoAndLazyIndexRoundTripWithAndWithoutBottomOffset() {
        val count = 10
        for (bottomOffset in listOf(0, 1)) {
            for (chrono in 0 until count) {
                val lazy = ChatListScrollMath.chronoToLazyIndex(chrono, count, bottomOffset)
                assertEquals(chrono, ChatListScrollMath.lazyToChronoIndex(lazy, count, bottomOffset))
            }
            assertEquals(bottomOffset + count - 1, ChatListScrollMath.chronoToLazyIndex(0, count, bottomOffset))
            assertEquals(bottomOffset, ChatListScrollMath.chronoToLazyIndex(count - 1, count, bottomOffset))
        }
        assertNull(ChatListScrollMath.lazyToChronoIndex(0, count, bottomOffset = 1))
        assertNull(ChatListScrollMath.lazyToChronoIndex(count + 1, count, bottomOffset = 1))
    }

    @Test
    fun computesVisibleChronoBoundsIgnoringLoaders() {
        // count = 20, bottomOffset = 1 -> chrono 19 is at lazy 1, chrono 16 is at lazy 4, lazy 0 is newer loader, lazy 21 is older loader
        val visible = listOf(0, 1, 2, 3, 4, 21)
        assertEquals(19, ChatListScrollMath.computeNewestVisibleChronoIndex(visible, messageCount = 20, bottomOffset = 1))
        assertEquals(16, ChatListScrollMath.computeOldestVisibleChronoIndex(visible, messageCount = 20, bottomOffset = 1))
        assertEquals(-1, ChatListScrollMath.computeNewestVisibleChronoIndex(emptyList(), messageCount = 20, bottomOffset = 0))
        assertEquals(-1, ChatListScrollMath.computeOldestVisibleChronoIndex(listOf(0), messageCount = 20, bottomOffset = 1))
    }

    @Test
    fun computeIsAtBottomRespectsHasMoreNewerAndPosition() {
        assertTrue(
            ChatListScrollMath.computeIsAtBottom(
                newestVisibleChronoIndex = 19,
                firstVisibleLazyIndex = 0,
                messageCount = 20,
                bottomOffset = 0,
                hasMoreNewer = false,
            ),
        )
        assertFalse(
            ChatListScrollMath.computeIsAtBottom(
                newestVisibleChronoIndex = 19,
                firstVisibleLazyIndex = 0,
                messageCount = 20,
                bottomOffset = 0,
                hasMoreNewer = true,
            ),
        )
        assertFalse(
            ChatListScrollMath.computeIsAtBottom(
                newestVisibleChronoIndex = 15,
                firstVisibleLazyIndex = 4,
                messageCount = 20,
                bottomOffset = 0,
                hasMoreNewer = false,
            ),
        )
    }

    @Test
    fun prefetchOlderGuardsAgainstUnreadyAndProgrammaticScrollStates() {
        // Must NOT trigger before roomReady
        assertFalse(
            ChatListScrollMath.shouldPrefetchOlder(
                roomReady = false,
                isProgrammaticScrolling = false,
                isInitialLoading = false,
                isLoadingOlder = false,
                isJumping = false,
                hasMoreOlder = true,
                olderLoadError = null,
                oldestVisibleChronoIndex = 0,
                messageCount = 30,
            ),
        )
        // Must NOT trigger during programmatic scroll or initial loading
        assertFalse(
            ChatListScrollMath.shouldPrefetchOlder(
                roomReady = true,
                isProgrammaticScrolling = true,
                isInitialLoading = false,
                isLoadingOlder = false,
                isJumping = false,
                hasMoreOlder = true,
                olderLoadError = null,
                oldestVisibleChronoIndex = 0,
                messageCount = 30,
            ),
        )
        // Must NOT trigger while viewport is still at the bottom (oldest visible index > threshold)
        assertFalse(
            ChatListScrollMath.shouldPrefetchOlder(
                roomReady = true,
                isProgrammaticScrolling = false,
                isInitialLoading = false,
                isLoadingOlder = false,
                isJumping = false,
                hasMoreOlder = true,
                olderLoadError = null,
                oldestVisibleChronoIndex = MessageWindowReducer.PREFETCH_OLDER_THRESHOLD + 5,
                messageCount = 30,
            ),
        )
        // Triggers once ready and scrolled near oldest loaded messages
        assertTrue(
            ChatListScrollMath.shouldPrefetchOlder(
                roomReady = true,
                isProgrammaticScrolling = false,
                isInitialLoading = false,
                isLoadingOlder = false,
                isJumping = false,
                hasMoreOlder = true,
                olderLoadError = null,
                oldestVisibleChronoIndex = 3,
                messageCount = 30,
            ),
        )
    }

    @Test
    fun prefetchNewerSuppressesDuringProgrammaticScrollOrJumpAndTriggersNearNewest() {
        assertFalse(
            ChatListScrollMath.shouldPrefetchNewer(
                roomReady = true,
                isProgrammaticScrolling = true,
                isInitialLoading = false,
                isLoadingNewer = false,
                isJumping = false,
                hasMoreNewer = true,
                newerLoadError = null,
                newestVisibleChronoIndex = 29,
                messageCount = 30,
            ),
        )
        assertFalse(
            ChatListScrollMath.shouldPrefetchNewer(
                roomReady = true,
                isProgrammaticScrolling = false,
                isInitialLoading = false,
                isLoadingNewer = false,
                isJumping = true,
                hasMoreNewer = true,
                newerLoadError = null,
                newestVisibleChronoIndex = 29,
                messageCount = 30,
            ),
        )
        assertTrue(
            ChatListScrollMath.shouldPrefetchNewer(
                roomReady = true,
                isProgrammaticScrolling = false,
                isInitialLoading = false,
                isLoadingNewer = false,
                isJumping = false,
                hasMoreNewer = true,
                newerLoadError = null,
                newestVisibleChronoIndex = 25,
                messageCount = 30,
            ),
        )
    }

    @Test
    fun computeTopVisibleChronoIndexSkipsItemMostlyBehindTopOverlay() {
        // messageCount = 10, bottomOffset = 1 => lazy 1 = chrono 9 (newest), lazy 4 = chrono 6, lazy 5 = chrono 5 (mostly clipped past viewportEnd=500)
        val metrics = listOf(
            Triple(0, 0, 1), // bottom anchor
            Triple(1, 20, 120),
            Triple(2, 140, 120),
            Triple(3, 260, 120),
            Triple(4, 380, 120), // mid = 440 <= 500 -> visible
            Triple(5, 490, 120), // mid = 550 > 500 -> mostly clipped behind top bar
        )
        assertEquals(
            6,
            ChatListScrollMath.computeTopVisibleChronoIndex(
                visibleItemMetrics = metrics,
                viewportEndOffset = 500,
                messageCount = 10,
                bottomOffset = 1,
            ),
        )
        // Falls back to topmost message item when all items exceed viewportEnd
        assertEquals(
            5,
            ChatListScrollMath.computeTopVisibleChronoIndex(
                visibleItemMetrics = listOf(Triple(5, 490, 120)),
                viewportEndOffset = 500,
                messageCount = 10,
                bottomOffset = 1,
            ),
        )
    }
}
