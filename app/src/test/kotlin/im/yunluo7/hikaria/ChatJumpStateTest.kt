// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.ui.screens.ChatJumpNavigator
import im.yunluo7.hikaria.ui.screens.ChatJumpOrigin
import im.yunluo7.hikaria.ui.screens.UnreadAboveTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatJumpStateTest {

    private fun fakeMsg(
        id: String,
        isSelf: Boolean = false,
        system: Boolean = false,
        deleted: Boolean = false,
    ) = Message(
        id = id,
        roomId = -1L,
        senderId = 100L,
        username = "User",
        content = id,
        timestamp = "12:00",
        time = 0L,
        isSelf = isSelf,
        system = system,
        deleted = deleted,
    )

    @Test
    fun pushPopRespectsOrderDuplicatesAndCap() {
        val nav = ChatJumpNavigator(maxDepth = 3)
        assertFalse(nav.hasJumpBack)
        assertNull(nav.formatBadgeText())

        nav.pushOrigin(ChatJumpOrigin("m10", 10, 0, wasAtBottom = true))
        nav.pushOrigin(ChatJumpOrigin("m10", 10, 0, wasAtBottom = true)) // duplicate bottom
        assertEquals(1, nav.jumpDepth)
        assertEquals("↩", nav.formatBadgeText())

        nav.pushOrigin(ChatJumpOrigin("m5", 5, 12, wasAtBottom = false))
        nav.pushOrigin(ChatJumpOrigin("m5", 5, 12, wasAtBottom = false)) // duplicate anchor
        assertEquals(2, nav.jumpDepth)
        assertEquals("↩2", nav.formatBadgeText())

        nav.pushOrigin(ChatJumpOrigin("m2", 2, 0, wasAtBottom = false))
        nav.pushOrigin(ChatJumpOrigin("m1", 1, 0, wasAtBottom = false)) // cap=3 evicts m10
        assertEquals(3, nav.jumpDepth)

        assertEquals("m1", nav.popOrigin()?.anchorMessageId)
        assertEquals("m2", nav.popOrigin()?.anchorMessageId)
        assertEquals("m5", nav.popOrigin()?.anchorMessageId)
        assertNull(nav.popOrigin())
        assertFalse(nav.hasJumpBack)
    }

    @Test
    fun tracksUnreadBelowClearsAsViewportAdvancesAndFormatsBadge() {
        val nav = ChatJumpNavigator()
        val existing = (1..5).map { fakeMsg("m$it") }
        val incoming = listOf(
            fakeMsg("m6", isSelf = true),
            fakeMsg("m7", system = true),
            fakeMsg("m8", deleted = true),
            fakeMsg("m9"),
            fakeMsg("m10"),
        )
        val all = existing + incoming

        nav.onIncomingMessages(incoming, isAtBottom = false)
        assertEquals(2, nav.unreadBelowCount)
        assertEquals("2", nav.formatBadgeText())

        // User scrolls down to see m9 (index 8 in 0-based `all`)
        nav.onViewportAdvanced(all, lastVisibleMessageIndex = 8)
        assertEquals(1, nav.unreadBelowCount)
        assertEquals("1", nav.formatBadgeText())

        // User reaches bottom (index 9)
        nav.onViewportAdvanced(all, lastVisibleMessageIndex = 9)
        assertEquals(0, nav.unreadBelowCount)
        assertNull(nav.formatBadgeText())

        // Verify 999+ badge formatting and jump precedence
        val many = (1..1005).map { fakeMsg("x$it") }
        nav.pushOrigin(ChatJumpOrigin("x1", 0, 0, wasAtBottom = false))
        nav.onIncomingMessages(many, isAtBottom = false)
        assertEquals("999+", nav.formatBadgeText())

        nav.clearAll()
        assertFalse(nav.hasJumpBack)
        assertEquals(0, nav.unreadBelowCount)
        assertNull(nav.formatBadgeText())

        // Verify extraUnreadCount (deferred incoming messages while viewing older detached window)
        nav.pushOrigin(ChatJumpOrigin("x1", 0, 0, wasAtBottom = true))
        assertEquals("↩", nav.formatBadgeText(extraUnreadCount = 0))
        assertEquals("3", nav.formatBadgeText(extraUnreadCount = 3))
        assertEquals("999+", nav.formatBadgeText(extraUnreadCount = 1500))
    }

    @Test
    fun unreadAboveTrackerDecrementsInRealTimeAndAutoDismisses() {
        val tracker = UnreadAboveTracker()
        val messages = (1..20).map { fakeMsg("m$it") }
        // 5 unread messages are m16..m20 (indices 15..19); m16 has index 15.
        tracker.configure(
            unreadCount = 5,
            targetMsgId = null,
            displayedMessages = messages,
            allowCaptureBaseline = true,
        )
        assertEquals("m16", tracker.resolveTargetMessageId(messages))

        // At bottom showing m20 only -> first visible index is 19 -> 4 unread above (m16..m19)
        assertEquals(4, tracker.onViewportUpdated(messages, firstVisibleMessageIndex = 19))
        assertEquals("↑ 4 条未读", tracker.formatBannerText(4))

        // Scrolling upward reveals m18 -> 2 unread above (m16..m17)
        assertEquals(2, tracker.onViewportUpdated(messages, firstVisibleMessageIndex = 17))
        assertEquals(2, tracker.onViewportUpdated(messages, firstVisibleMessageIndex = 18)) // monotonic: never climbs back up
        assertFalse(tracker.isDismissed)

        // Scrolling down slightly still keeps 2, scrolling up to m17 leaves 1
        assertEquals(1, tracker.onViewportUpdated(messages, firstVisibleMessageIndex = 16))

        // Reaching m16 clears to 0 and dismisses banner
        assertEquals(0, tracker.onViewportUpdated(messages, firstVisibleMessageIndex = 15))
        assertTrue(tracker.isDismissed)
        assertNull(tracker.formatBannerText(0))
    }

    @Test
    fun unreadAboveTrackerHandlesAlreadyVisibleVirtualTailAndAsyncTargetUpgrade() {
        val tracker = UnreadAboveTracker()
        val smallChat = (1..4).map { fakeMsg("s$it") }
        // All 3 unread messages already visible (firstVisibleIndex = 0 <= anchor 1)
        tracker.configure(
            unreadCount = 3,
            targetMsgId = "s2",
            displayedMessages = smallChat,
            allowCaptureBaseline = true,
        )
        assertEquals(0, tracker.onViewportUpdated(smallChat, firstVisibleMessageIndex = 0))
        assertTrue(tracker.isDismissed)

        // Now test unloaded older unread messages (30 unread, only latest 20 loaded)
        tracker.clear()
        val initialLoaded = (11..30).map { fakeMsg("m$it") }
        tracker.configure(
            unreadCount = 30,
            targetMsgId = null,
            displayedMessages = initialLoaded,
            allowCaptureBaseline = true,
        )
        // Viewing top of loaded window (m11 at index 0) -> anchorIdx is -10 -> 0 - (-10) = 10 unread above!
        assertEquals(10, tracker.onViewportUpdated(initialLoaded, firstVisibleMessageIndex = 0))

        // Older messages m1..m10 prepended AND newer m31 arrives; anchor stays at m1 thanks to baselineTailMessageId
        val fullChat = (1..31).map { fakeMsg("m$it") }
        assertEquals(10, tracker.peekRemaining(fullChat, firstVisibleMessageIndex = 10))
        // Async targetMsgId arrives later -> updates target without reviving dismissed or inflating minRemaining
        tracker.configure(
            unreadCount = 30,
            targetMsgId = "m1",
            displayedMessages = fullChat,
            allowCaptureBaseline = true,
        )
        assertEquals("m1", tracker.resolveTargetMessageId(fullChat))
        assertEquals(5, tracker.onViewportUpdated(fullChat, firstVisibleMessageIndex = 5))
        assertEquals("↑ 999+ 条未读", tracker.formatBannerText(1200))
        assertEquals("定位未读中…", tracker.formatBannerText(5, isLoading = true))
    }
}
