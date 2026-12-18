// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.data.RoomMessageWindow
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.SendStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.util.Base64

class ChatMessageWindowTest {

    private fun fakeMsg(
        id: String,
        time: Long,
        content: String = id,
        isSelf: Boolean = false,
    ): Message = Message(
        id = id,
        roomId = -1001L,
        senderId = if (isSelf) 1000L else 2000L,
        username = if (isSelf) "我" else "群友",
        content = content,
        timestamp = "12:00",
        time = time,
        isSelf = isSelf,
    )

    @Test
    fun sortAndDedupeOrdersDeterministicallyByTimeAndId() {
        val m2a = fakeMsg("b", time = 200L, content = "first")
        val m2b = fakeMsg("a", time = 200L)
        val m2aUpdated = fakeMsg("b", time = 200L, content = "updated")
        val m1 = fakeMsg("c", time = 100L)

        val sorted = MessageWindowReducer.sortAndDedupe(listOf(m2a, m2b, m1, m2aUpdated))
        assertEquals(listOf("c", "a", "b"), sorted.map { it.id })
        assertEquals("updated", sorted.last().content)
    }

    @Test
    fun mergeOlderPagePrependsAndTrimsNewestTailOnlyWhenSafeMarginHolds() {
        val current = (101..380).map { idx ->
            fakeMsg("m-$idx", time = idx.toLong() * 1000L)
        }
        val older = (61..100).map { idx ->
            fakeMsg("m-$idx", time = idx.toLong() * 1000L)
        }

        // Viewport near top (chrono index 5 in current): safe to drop 60 newest messages
        val trimmed = MessageWindowReducer.mergeOlderPage(
            current = current,
            olderPage = older,
            viewportNewestChronoIndex = 5,
        )
        assertEquals(40, trimmed.addedCount)
        assertEquals(MessageWindowReducer.TRIM_BATCH_SIZE, trimmed.trimmedNewerCount)
        assertEquals(260, trimmed.messages.size)
        assertEquals("m-61", trimmed.messages.first().id)
        assertEquals("m-320", trimmed.messages.last().id)

        // Viewport close to tail (chrono index 240 in current): must NOT trim
        val untrimmed = MessageWindowReducer.mergeOlderPage(
            current = current,
            olderPage = older,
            viewportNewestChronoIndex = 240,
        )
        assertEquals(40, untrimmed.addedCount)
        assertEquals(0, untrimmed.trimmedNewerCount)
        assertEquals(320, untrimmed.messages.size)

        // Pending message in tail slice prevents trimming
        val currentWithPending = current.dropLast(1) + fakeMsg("pending-1", time = 380_000L, isSelf = true)
        val protectedPending = MessageWindowReducer.mergeOlderPage(
            current = currentWithPending,
            olderPage = older,
            viewportNewestChronoIndex = 5,
        )
        assertEquals(0, protectedPending.trimmedNewerCount)
        assertTrue(protectedPending.messages.any { it.id == "pending-1" })
    }

    @Test
    fun mergeNewerPageFlushesDeferredAndTrimsOldestOnlyWhenSafeMarginHolds() {
        val current = (1..280).map { idx ->
            fakeMsg("m-$idx", time = idx.toLong() * 1000L)
        }
        val newerPage = (281..320).map { idx ->
            fakeMsg("m-$idx", time = idx.toLong() * 1000L)
        }
        val deferred = listOf(fakeMsg("m-321", time = 321_000L))
        val liveTail = listOf(fakeMsg("m-320", time = 320_000L))

        // Mid-way page (does not overlap liveTail, isEndOfNewer = false)
        val midPage = (281..300).map { idx ->
            fakeMsg("m-$idx", time = idx.toLong() * 1000L)
        }
        val midResult = MessageWindowReducer.mergeNewerPage(
            current = current,
            newerPage = midPage,
            deferredIncoming = deferred,
            liveTailSnapshot = liveTail,
            isEndOfNewer = false,
            viewportOldestChronoIndex = 260,
        )
        assertFalse(midResult.reachedLiveTail)
        assertEquals(20, midResult.addedCount)
        assertEquals(0, midResult.trimmedOlderCount)
        assertFalse(midResult.messages.any { it.id == "m-321" })

        // Overlap with liveTail re-attaches and flushes deferred; viewport at 260 allows trimming oldest 60
        val reattached = MessageWindowReducer.mergeNewerPage(
            current = current,
            newerPage = newerPage,
            deferredIncoming = deferred,
            liveTailSnapshot = liveTail,
            isEndOfNewer = false,
            viewportOldestChronoIndex = 260,
        )
        assertTrue(reattached.reachedLiveTail)
        assertEquals(MessageWindowReducer.TRIM_BATCH_SIZE, reattached.trimmedOlderCount)
        assertEquals("m-61", reattached.messages.first().id)
        assertEquals("m-321", reattached.messages.last().id)

        // End of newer without overlap still re-attaches; viewport at 20 blocks top trim
        val endNoTrim = MessageWindowReducer.mergeNewerPage(
            current = current,
            newerPage = listOf(fakeMsg("m-281", time = 281_000L)),
            deferredIncoming = deferred,
            liveTailSnapshot = emptyList(),
            isEndOfNewer = true,
            viewportOldestChronoIndex = 20,
        )
        assertTrue(endNoTrim.reachedLiveTail)
        assertEquals(0, endNoTrim.trimmedOlderCount)
        assertTrue(endNoTrim.messages.any { it.id == "m-321" })
    }

    @Test
    fun applyAroundWindowStitchesOverlapAndDetachesNonOverlapping() {
        val current = (80..100).map { idx -> fakeMsg("m-$idx", time = idx.toLong() * 1000L) }
        val attachedWin = RoomMessageWindow(hasMoreOlder = true, hasMoreNewer = false)

        // Case 1: Around target overlaps existing window -> stitch & stay attached
        val overlappingAround = (65..85).map { idx -> fakeMsg("m-$idx", time = idx.toLong() * 1000L) }
        val stitched = MessageWindowReducer.applyAroundWindow(
            current = current,
            currentWindow = attachedWin,
            aroundPage = overlappingAround,
            targetMessageId = "m-75",
            beforeRequested = 10,
            afterRequested = 10,
            knownLiveTailIds = setOf("m-100"),
            isAuthoritativeRemote = true,
        )
        assertTrue(stitched.targetFound)
        assertTrue(stitched.overlappedExisting)
        assertFalse(stitched.hasMoreNewer)
        assertTrue(stitched.hasMoreOlder)
        assertEquals((65..100).map { "m-$it" }, stitched.messages.map { it.id })

        // Case 2: Far jump with zero overlap -> replace window cleanly and detach
        val farAround = (1..51).map { idx -> fakeMsg("m-$idx", time = idx.toLong() * 1000L) }
        val detached = MessageWindowReducer.applyAroundWindow(
            current = current,
            currentWindow = attachedWin,
            aroundPage = farAround,
            targetMessageId = "m-26",
            beforeRequested = 25,
            afterRequested = 25,
            knownLiveTailIds = setOf("m-100"),
            isAuthoritativeRemote = true,
        )
        assertTrue(detached.targetFound)
        assertFalse(detached.overlappedExisting)
        assertTrue(detached.hasMoreOlder)
        assertTrue(detached.hasMoreNewer)
        assertEquals(51, detached.messages.size)
        assertEquals("m-1", detached.messages.first().id)
        assertEquals("m-51", detached.messages.last().id)

        // Case 3: Missing target returns targetFound=false without modifying current
        val missing = MessageWindowReducer.applyAroundWindow(
            current = current,
            currentWindow = attachedWin,
            aroundPage = emptyList(),
            targetMessageId = "missing-id",
            beforeRequested = 25,
            afterRequested = 25,
            knownLiveTailIds = setOf("m-100"),
            isAuthoritativeRemote = true,
        )
        assertFalse(missing.targetFound)
        assertEquals(current, missing.messages)
    }

    @Test
    fun reverseLayoutIndexConversionRoundTrips() {
        val count = 20
        for (bottomOffset in listOf(0, 1)) {
            for (chronoIdx in 0 until count) {
                val listIdx = MessageWindowReducer.chronoToListIndex(chronoIdx, count, bottomOffset)
                assertEquals(chronoIdx, MessageWindowReducer.listToChronoIndex(listIdx, count, bottomOffset))
            }
            assertEquals(bottomOffset, MessageWindowReducer.chronoToListIndex(count - 1, count, bottomOffset))
            assertEquals(bottomOffset + count - 1, MessageWindowReducer.chronoToListIndex(0, count, bottomOffset))
        }
    }

    @Test
    fun mergeNewerPagePrefersFresherLiveTailSnapshotOverStalePage() {
        val current = listOf(fakeMsg("m-1", time = 1000L), fakeMsg("m-2", time = 2000L))
        val stalePage = listOf(
            fakeMsg("m-3", time = 3000L, content = "stale"),
            fakeMsg("m-4", time = 4000L, content = "stale-4"),
        )
        val freshLiveTail = listOf(
            fakeMsg("m-3", time = 3000L, content = "recalled-fresh").copy(deleted = true),
            fakeMsg("m-5", time = 5000L, content = "live-5"),
        )
        val merged = MessageWindowReducer.mergeNewerPage(
            current = current,
            newerPage = stalePage,
            deferredIncoming = emptyList(),
            liveTailSnapshot = freshLiveTail,
            isEndOfNewer = true,
            viewportOldestChronoIndex = null,
        )
        assertTrue(merged.reachedLiveTail)
        val m3 = merged.messages.first { it.id == "m-3" }
        assertEquals("recalled-fresh", m3.content)
        assertTrue(m3.deleted)
        assertTrue(merged.messages.any { it.id == "m-5" })
    }

    @Test
    fun applyAroundWindowOverlappingCurrentClearsHasMoreNewerWhenOverlappingLiveTail() {
        val detachedCurrent = (40..60).map { idx -> fakeMsg("m-$idx", time = idx.toLong() * 1000L) }
        val detachedWindow = RoomMessageWindow(hasMoreOlder = true, hasMoreNewer = true)
        val aroundPage = (55..85).map { idx -> fakeMsg("m-$idx", time = idx.toLong() * 1000L) }

        val stitched = MessageWindowReducer.applyAroundWindow(
            current = detachedCurrent,
            currentWindow = detachedWindow,
            aroundPage = aroundPage,
            targetMessageId = "m-70",
            beforeRequested = 15,
            afterRequested = 15,
            knownLiveTailIds = setOf("m-85"),
            isAuthoritativeRemote = true,
        )
        assertTrue(stitched.targetFound)
        assertTrue(stitched.overlappedExisting)
        assertFalse(stitched.hasMoreNewer)
    }

    @Test
    fun applyAroundWindowResolvesEquivalentMilkyReplyMessageId() {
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

        val realTargetId = encodeGroupId(1001L, 2002L, 50L)
        val replyTargetId = encodeGroupId(1001L, 0L, 50L)
        val around = listOf(
            fakeMsg(encodeGroupId(1001L, 2002L, 49L), time = 1000L),
            fakeMsg(realTargetId, time = 2000L, content = "原消息"),
            fakeMsg(encodeGroupId(1001L, 2002L, 51L), time = 3000L),
        )

        val result = MessageWindowReducer.applyAroundWindow(
            current = listOf(fakeMsg(encodeGroupId(1001L, 2002L, 99L), time = 9000L)),
            currentWindow = RoomMessageWindow(hasMoreOlder = true, hasMoreNewer = false),
            aroundPage = around,
            targetMessageId = replyTargetId,
            beforeRequested = 25,
            afterRequested = 25,
            knownLiveTailIds = emptySet(),
            isAuthoritativeRemote = true,
        )
        assertTrue(result.targetFound)
        assertEquals(realTargetId, result.resolvedTargetId)
        assertEquals(3, result.messages.size)
    }

    @Test
    fun sortAndDedupeCollapsesDriftedPrivateMessagesAndPrefersCanonicalRecord() {
        fun encodePrivateId(peerId: Long, seq: Long, random: Long, time: Long, isSelf: Boolean = true): String {
            val buf = ByteBuffer.allocate(17)
            buf.putInt(peerId.toInt())
            buf.putInt(seq.toInt())
            buf.putInt(random.toInt())
            buf.putInt(time.toInt())
            buf.put(if (isSelf) 1.toByte() else 0.toByte())
            return Base64.getEncoder().encodeToString(buf.array())
        }

        val t0 = 1795958282L
        val idEarlier = encodePrivateId(1437933815L, 9897L, 600911420L, t0)
        val idLater = encodePrivateId(1437933815L, 9897L, 600911420L, t0 + 1L)

        // When echo (t0 + 1) arrives first and sync (t0) arrives second, keep earlier t0
        val deduped = MessageWindowReducer.sortAndDedupe(
            listOf(
                fakeMsg(idLater, time = (t0 + 1L) * 1000L, content = "额度锐减中...", isSelf = true),
                fakeMsg(idEarlier, time = t0 * 1000L, content = "额度锐减中...", isSelf = true),
            ),
        )
        assertEquals(listOf(idEarlier), deduped.map { it.id })

        // Broken voice placeholder loses to valid record even if broken has earlier timestamp
        val brokenEarlier = fakeMsg(idEarlier, time = t0 * 1000L, content = "[无法处理的语音]undefined", isSelf = true)
        val validLater = fakeMsg(idLater, time = (t0 + 1L) * 1000L, content = "", isSelf = true)
        val preferredValid = MessageWindowReducer.sortAndDedupe(listOf(brokenEarlier, validLater))
        assertEquals(listOf(idLater), preferredValid.map { it.id })

        // Deleted (recalled) status wins over non-deleted
        val recalledLater = fakeMsg(idLater, time = (t0 + 1L) * 1000L, content = "msg", isSelf = true).copy(deleted = true)
        val activeEarlier = fakeMsg(idEarlier, time = t0 * 1000L, content = "msg", isSelf = true)
        val preferredRecalled = MessageWindowReducer.sortAndDedupe(listOf(activeEarlier, recalledLater))
        assertEquals(listOf(idLater), preferredRecalled.map { it.id })
        assertTrue(preferredRecalled.first().deleted)
    }

    @Test
    fun shouldAnimateScrollJumpRespectsDistanceThresholdAndFlags() {
        assertEquals(20, MessageWindowReducer.ANIMATED_SCROLL_MAX_DISTANCE)
        assertTrue(MessageWindowReducer.shouldAnimateScrollJump(targetListIndex = 20, firstVisibleListIndex = 0))
        assertTrue(
            MessageWindowReducer.shouldAnimateScrollJump(
                targetListIndex = MessageWindowReducer.ANIMATED_SCROLL_MAX_DISTANCE,
                firstVisibleListIndex = 0,
            ),
        )
        assertTrue(
            MessageWindowReducer.shouldAnimateScrollJump(
                targetListIndex = 10,
                firstVisibleListIndex = 10 + MessageWindowReducer.ANIMATED_SCROLL_MAX_DISTANCE,
            ),
        )
        assertFalse(
            MessageWindowReducer.shouldAnimateScrollJump(
                targetListIndex = MessageWindowReducer.ANIMATED_SCROLL_MAX_DISTANCE + 1,
                firstVisibleListIndex = 0,
            ),
        )
        assertFalse(
            MessageWindowReducer.shouldAnimateScrollJump(
                targetListIndex = 0,
                firstVisibleListIndex = MessageWindowReducer.ANIMATED_SCROLL_MAX_DISTANCE + 1,
            ),
        )
        assertFalse(MessageWindowReducer.shouldAnimateScrollJump(targetListIndex = 5, firstVisibleListIndex = 0, animated = false))
        assertFalse(MessageWindowReducer.shouldAnimateScrollJump(targetListIndex = -1, firstVisibleListIndex = 0))
        assertFalse(MessageWindowReducer.shouldAnimateScrollJump(targetListIndex = 5, firstVisibleListIndex = -1))
    }

    @Test
    fun activelySendingPendingMessagesStayAtTailDespiteClockSkewAndNumericPendingSeqOrdersCorrectly() {
        val settled1 = fakeMsg("srv-1", time = 500_000L)
        val settled2 = fakeMsg("srv-2", time = 510_000L)
        val failedOld = fakeMsg("pending-8", time = 505_000L, isSelf = true).copy(sendStatus = SendStatus.FAILED)
        // Simulate client clock 2 minutes behind server clock while sending multiple media items
        val sending9 = fakeMsg("pending-9", time = 380_000L, isSelf = true).copy(sendStatus = SendStatus.SENDING)
        val sending10 = fakeMsg("pending-10", time = 380_000L, isSelf = true).copy(sendStatus = SendStatus.SENDING)

        val sorted = MessageWindowReducer.sortAndDedupe(
            listOf(sending10, settled2, sending9, settled1, failedOld),
        )
        assertEquals(
            listOf("srv-1", "pending-8", "srv-2", "pending-9", "pending-10"),
            sorted.map { it.id },
        )

        val desktopSending9 = fakeMsg("pending-sessA-9", time = 380_000L, isSelf = true).copy(sendStatus = SendStatus.SENDING)
        val desktopSending10 = fakeMsg("pending-sessA-10", time = 380_000L, isSelf = true).copy(sendStatus = SendStatus.SENDING)
        val desktopSorted = MessageWindowReducer.sortAndDedupe(listOf(desktopSending10, settled2, desktopSending9))
        assertEquals(
            listOf("srv-2", "pending-sessA-9", "pending-sessA-10"),
            desktopSorted.map { it.id },
        )
    }

    @Test
    fun messageOrderComparatorIsStrictlyTransitiveAcrossMixedPendingIds() {
        val ids = listOf(
            "pending-1-2",
            "pending-1-10",
            "pending-1-11-0",
            "pending-1-1a",
            "pending-1",
            "pending",
            "pending-10",
            "pending-2",
            "pending-sessA-2",
            "pending-sessA-10",
            "pending-sessA-11-0",
            "srv-1",
        )
        val sample = ids.map { id ->
            fakeMsg(id, time = 1000L, isSelf = true).copy(sendStatus = SendStatus.FAILED)
        }
        val cmp = MessageWindowReducer.MESSAGE_ORDER
        for (a in sample) {
            assertEquals(0, cmp.compare(a, a))
            for (b in sample) {
                val ab = cmp.compare(a, b)
                val ba = cmp.compare(b, a)
                assertEquals(Integer.signum(ab), -Integer.signum(ba))
                for (c in sample) {
                    val bc = cmp.compare(b, c)
                    val ac = cmp.compare(a, c)
                    if (ab < 0 && bc < 0) assertTrue("Transitivity violated: ${a.id} < ${b.id} < ${c.id}", ac < 0)
                    if (ab > 0 && bc > 0) assertTrue("Transitivity violated: ${a.id} > ${b.id} > ${c.id}", ac > 0)
                }
            }
        }
        // Trigger JDK TimSort (>= 32 items)
        val bigList = (0 until 64).map { idx ->
            val id = ids[idx % ids.size] + if (idx >= ids.size) "-$idx" else ""
            fakeMsg(id, time = 1000L, isSelf = true).copy(sendStatus = SendStatus.FAILED)
        }.reversed()
        val sorted = MessageWindowReducer.sortAndDedupe(bigList)
        assertEquals(64, sorted.size)
    }

    @Test
    fun mergeOlderPageCountsNewMessagesAccuratelyWhenCurrentHasDuplicateIds() {
        val olderPage = listOf(fakeMsg("older-a", time = 100L))
        val current = listOf(
            fakeMsg("cur-b", time = 200L),
            fakeMsg("cur-b", time = 200L),
            fakeMsg("cur-c", time = 300L),
            fakeMsg("cur-c", time = 300L),
        )
        val result = MessageWindowReducer.mergeOlderPage(
            current = current,
            olderPage = olderPage,
            viewportNewestChronoIndex = 3,
        )
        assertEquals(1, result.addedCount)
        assertEquals(listOf("older-a", "cur-b", "cur-c"), result.messages.map { it.id })
    }
}
