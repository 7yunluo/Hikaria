// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.MentionJumpDirection
import im.yunluo7.hikaria.data.MentionJumpTracker
import im.yunluo7.hikaria.data.MessageMentionDetector
import im.yunluo7.hikaria.data.PendingMentionItem
import im.yunluo7.hikaria.data.RoomEntryMentionSeed
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.MessageFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.util.Base64

class MentionJumpTrackerTest {

    private val selfUin = 12345L

    private fun fakeMsg(
        id: String,
        time: Long = 0L,
        roomId: Long = -1001L,
        content: String = id,
        isSelf: Boolean = false,
        system: Boolean = false,
        deleted: Boolean = false,
        mention: MentionType = MentionType.NONE,
    ): Message = Message(
        id = id,
        roomId = roomId,
        senderId = if (isSelf) selfUin else 99999L,
        username = if (isSelf) "我" else "群友",
        content = content,
        timestamp = "12:00",
        time = time,
        isSelf = isSelf,
        system = system,
        deleted = deleted,
        mention = mention,
    )

    private fun encodeGroupId(
        groupId: Long,
        senderId: Long,
        seq: Long,
        random: Long = 0L,
        time: Long = 0L,
        pktnum: Int = 1,
    ): String {
        val buf = ByteBuffer.allocate(21)
        buf.putInt(groupId.toInt())
        buf.putInt(senderId.toInt())
        buf.putInt(seq.toInt())
        buf.putInt(random.toInt())
        buf.putInt(time.toInt())
        buf.put(pktnum.toByte())
        return Base64.getEncoder().encodeToString(buf.array())
    }

    @Test
    fun detectMentionTypeHandlesIcaAtLegacyAtAllAndPriority() {
        assertEquals(MentionType.NONE, MessageFormatter.detectMentionType("", selfUin))
        assertEquals(MentionType.NONE, MessageFormatter.detectMentionType("普通文本 @someone", selfUin))
        assertEquals(MentionType.NONE, MessageFormatter.detectMentionType("<IcaAt qq=54321>@其他</IcaAt>", selfUin))
        assertEquals(MentionType.ME, MessageFormatter.detectMentionType("<IcaAt qq=12345>@我</IcaAt>", selfUin))
        assertEquals(MentionType.ALL, MessageFormatter.detectMentionType("<IcaAt qq=all>@全体成员</IcaAt>", selfUin))
        assertEquals(MentionType.ALL, MessageFormatter.detectMentionType("<IcaAt qq=0>@全体成员</IcaAt>", selfUin))
        assertEquals(MentionType.ALL, MessageFormatter.detectMentionType("<IcaAt qq=1>@全体成员</IcaAt>", selfUin))
        assertEquals(
            MentionType.ME,
            MessageFormatter.detectMentionType("<IcalinguaAt qq=12345>%E6%88%91</IcalinguaAt>", selfUin),
        )
        assertEquals(
            MentionType.ALL,
            MessageFormatter.detectMentionType("<IcalinguaAt qq=all>@all</IcalinguaAt>", selfUin),
        )
        assertEquals(
            MentionType.ME,
            MessageFormatter.detectMentionType("<IcaAt qq=all>@全体成员</IcaAt> <IcaAt qq=12345>@我</IcaAt>", selfUin),
        )
    }

    @Test
    fun messageMentionDetectorFiltersPrivateSelfSystemDeletedAndChecksFallback() {
        assertEquals(
            MentionType.NONE,
            MessageMentionDetector.detectForUser(
                fakeMsg("pm1", roomId = 20001L, mention = MentionType.ME, content = "<IcaAt qq=12345>@我</IcaAt>"),
                selfUin,
            ),
        )
        assertEquals(
            MentionType.NONE,
            MessageMentionDetector.detectForUser(
                fakeMsg("self1", isSelf = true, mention = MentionType.ME, content = "<IcaAt qq=12345>@我</IcaAt>"),
                selfUin,
            ),
        )
        assertEquals(
            MentionType.NONE,
            MessageMentionDetector.detectForUser(
                fakeMsg("sys1", system = true, mention = MentionType.ME),
                selfUin,
            ),
        )
        assertEquals(
            MentionType.NONE,
            MessageMentionDetector.detectForUser(
                fakeMsg("del1", deleted = true, mention = MentionType.ME, content = "<IcaAt qq=12345>@我</IcaAt>"),
                selfUin,
            ),
        )
        assertEquals(
            MentionType.ME,
            MessageMentionDetector.detectForUser(
                fakeMsg("m1", mention = MentionType.NONE, content = "你好 <IcaAt qq=12345>@我</IcaAt>"),
                selfUin,
            ),
        )
        assertEquals(
            MentionType.ALL,
            MessageMentionDetector.detectForUser(
                fakeMsg("m2", mention = MentionType.ALL, content = "通知"),
                selfUin,
            ),
        )
        assertEquals(
            MentionType.ME,
            MessageMentionDetector.detectForUser(
                fakeMsg("m3", mention = MentionType.ALL, content = "<IcaAt qq=12345>@我</IcaAt>"),
                selfUin,
            ),
        )
    }

    @Test
    fun entrySeedsUnloadedAtAndScansOnlyUnreadSliceIgnoringAlreadyReadMentions() {
        val tracker = MentionJumpTracker()
        val messages = listOf(
            fakeMsg("m11", time = 1100L, content = "<IcaAt qq=12345>@我</IcaAt>"), // already read!
            fakeMsg("m12", time = 1200L),
            fakeMsg("m13", time = 1300L),
            fakeMsg("m14", time = 1400L),
            fakeMsg("m15", time = 1500L),
            fakeMsg("m16", time = 1600L), // unread start (unreadCount = 5 -> m16..m20)
            fakeMsg("m17", time = 1700L, content = "<IcaAt qq=all>@全体成员</IcaAt>"),
            fakeMsg("m18", time = 1800L),
            fakeMsg("m19", time = 1900L, mention = MentionType.ME),
            fakeMsg("m20", time = 2000L),
        )
        val seed = RoomEntryMentionSeed(
            mentionType = MentionType.ME,
            atMessageId = "m3-unloaded",
            priorUnreadCount = 5,
            sessionToken = 1L,
        )

        tracker.configureEntry(
            seed = seed,
            unreadAnchorMsgId = "m16",
            displayedMessages = messages,
            selfUin = selfUin,
            allowCaptureBaseline = true,
        )

        assertEquals(3, tracker.remainingCount)
        assertTrue(tracker.hasAnyDirectMe)
        // Unloaded older atMessageId comes first, then m17, then m19 (never m11)
        assertEquals("m3-unloaded", tracker.peekNextTarget()?.messageId)
        assertEquals(
            MentionJumpDirection.ABOVE,
            tracker.resolveDirection(messages, firstVisibleMessageIndex = 8, lastVisibleMessageIndex = 9, hasMoreNewer = false),
        )
        assertEquals("↑ 3 条@我", tracker.formatBannerText(MentionJumpDirection.ABOVE))

        // Step 1: jump to m3-unloaded
        assertTrue(tracker.markConsumed("m3-unloaded"))
        assertEquals("m17", tracker.peekNextTarget()?.messageId)

        // Suppose jumping to m3 shows [m1..m5] and m17 is in newer window
        assertEquals(
            MentionJumpDirection.BELOW,
            tracker.resolveDirection(messages, firstVisibleMessageIndex = 0, lastVisibleMessageIndex = 3, hasMoreNewer = true),
        )
        assertEquals("↓ 2 条@我", tracker.formatBannerText(MentionJumpDirection.BELOW))

        // Step 2: jump to m17
        assertTrue(tracker.markConsumed("m17"))
        assertEquals("m19", tracker.peekNextTarget()?.messageId)
        assertEquals("↑ 有人@我", tracker.formatBannerText(MentionJumpDirection.ABOVE))

        // Step 3: jump to m19
        assertTrue(tracker.markConsumed("m19"))
        assertFalse(tracker.hasPending)
        assertNull(tracker.formatBannerText(MentionJumpDirection.ABOVE))
    }

    @Test
    fun viewportVisibilityConsumesVisibleMentionsAndNeverReAddsThem() {
        val tracker = MentionJumpTracker()
        val messages = (1..10).map { idx ->
            val content = if (idx == 9) "<IcaAt qq=12345>@我</IcaAt>" else "msg-$idx"
            fakeMsg("m$idx", time = idx * 100L, content = content)
        }
        val seed = RoomEntryMentionSeed(
            mentionType = MentionType.ME,
            atMessageId = "m9",
            priorUnreadCount = 3,
            sessionToken = 10L,
        )

        tracker.configureEntry(
            seed = seed,
            unreadAnchorMsgId = "m8",
            displayedMessages = messages,
            selfUin = selfUin,
            allowCaptureBaseline = true,
        )
        assertEquals(1, tracker.remainingCount)

        // Already visible in bottom viewport (indices 7..9 includes m9 at index 8)
        assertTrue(tracker.onViewportUpdated(messages, firstVisibleMessageIndex = 7, lastVisibleMessageIndex = 9))
        assertFalse(tracker.hasPending)

        // Re-running configureEntry for the same session must not revive consumed m9
        tracker.configureEntry(
            seed = seed,
            unreadAnchorMsgId = "m8",
            displayedMessages = messages,
            selfUin = selfUin,
            allowCaptureBaseline = true,
        )
        assertFalse(tracker.hasPending)
    }

    @Test
    fun syncDisplayedMessagesPrunesRecalledMentions() {
        val tracker = MentionJumpTracker()
        val initial = listOf(
            fakeMsg("m1", time = 100L),
            fakeMsg("m2", time = 200L, content = "<IcaAt qq=all>@全体成员</IcaAt>"),
            fakeMsg("m3", time = 300L),
        )
        tracker.configureEntry(
            seed = RoomEntryMentionSeed(MentionType.ALL, "m2", priorUnreadCount = 2, sessionToken = 2L),
            unreadAnchorMsgId = "m2",
            displayedMessages = initial,
            selfUin = selfUin,
            allowCaptureBaseline = true,
        )
        assertEquals(1, tracker.remainingCount)
        assertEquals("↑ @全体", tracker.formatBannerText(MentionJumpDirection.ABOVE))

        val recalled = listOf(
            initial[0],
            initial[1].copy(deleted = true),
            initial[2],
        )
        assertTrue(tracker.syncDisplayedMessages(recalled))
        assertFalse(tracker.hasPending)
    }

    @Test
    fun handlesLiveIncomingDeferredMentionsEquivalentIdsDismissAndFormatting() {
        val tracker = MentionJumpTracker()
        val storedGroupId = encodeGroupId(groupId = 1001L, senderId = 777L, seq = 42L, time = 5000L)
        val minimalGroupId = encodeGroupId(groupId = 1001L, senderId = 0L, seq = 42L, time = 0L)

        val base = listOf(
            fakeMsg("m1", time = 1000L),
            fakeMsg(storedGroupId, time = 5000L, content = "<IcaAt qq=12345>@我</IcaAt>"),
            fakeMsg("m3", time = 6000L),
        )

        tracker.configureEntry(
            seed = RoomEntryMentionSeed(MentionType.ME, minimalGroupId, priorUnreadCount = 2, sessionToken = 3L),
            unreadAnchorMsgId = storedGroupId,
            displayedMessages = base,
            selfUin = selfUin,
            allowCaptureBaseline = true,
        )
        // Deduped via MessageIdMatcher.isEquivalent
        assertEquals(1, tracker.remainingCount)
        assertTrue(tracker.markConsumed(minimalGroupId))
        assertFalse(tracker.hasPending)

        // Incoming at bottom is ignored
        assertFalse(
            tracker.onIncomingMessages(
                listOf(fakeMsg("m4", time = 7000L, content = "<IcaAt qq=12345>@我</IcaAt>")),
                isAtBottom = true,
                selfUin = selfUin,
            ),
        )
        assertFalse(tracker.hasPending)

        // Incoming when scrolled up is queued and resolves BELOW
        assertTrue(
            tracker.onIncomingMessages(
                listOf(fakeMsg("m5", time = 8000L, content = "<IcaAt qq=all>@全体</IcaAt>")),
                isAtBottom = false,
                selfUin = selfUin,
            ),
        )
        assertEquals(
            MentionJumpDirection.BELOW,
            tracker.resolveDirection(base, firstVisibleMessageIndex = 0, lastVisibleMessageIndex = 1, hasMoreNewer = false),
        )
        assertEquals("↓ @全体", tracker.formatBannerText(MentionJumpDirection.BELOW))

        // Deferred incoming mention while in detached window
        assertTrue(
            tracker.syncDeferredIncomingMentions(
                listOf(
                    PendingMentionItem("m6", MentionType.ALL, time = 9000L, fromNewerIncoming = true),
                ),
            ),
        )
        assertEquals("↓ @全体 · 2", tracker.formatBannerText(MentionJumpDirection.BELOW))
        assertEquals("定位@消息中…", tracker.formatBannerText(MentionJumpDirection.ABOVE, isLoading = true))

        // Dismiss prevents same sessionToken from re-seeding, new sessionToken starts fresh
        val sameSeed = RoomEntryMentionSeed(MentionType.ME, "m7", priorUnreadCount = 1, sessionToken = 3L)
        tracker.dismissAll()
        assertFalse(tracker.hasPending)
        tracker.configureEntry(
            seed = sameSeed,
            unreadAnchorMsgId = null,
            displayedMessages = base,
            selfUin = selfUin,
            allowCaptureBaseline = true,
        )
        assertFalse(tracker.hasPending)

        val newSeed = sameSeed.copy(sessionToken = 4L)
        tracker.configureEntry(
            seed = newSeed,
            unreadAnchorMsgId = null,
            displayedMessages = base,
            selfUin = selfUin,
            allowCaptureBaseline = true,
        )
        assertTrue(tracker.hasPending)
        assertEquals("m7", tracker.peekNextTarget()?.messageId)

        // Verify 99+ formatting
        val many = (1..105).map { PendingMentionItem("bulk-$it", MentionType.ME, time = 10000L + it, fromNewerIncoming = true) }
        tracker.syncDeferredIncomingMentions(many)
        assertEquals("↑ 99+ 条@我", tracker.formatBannerText(MentionJumpDirection.ABOVE))
    }
}
