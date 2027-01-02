// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.DetachedReanchorTarget
import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.data.RoomMessageWindow
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.SendStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

        val revealedExact = fakeMsg("exact-recalled", time = t0 * 1000L, content = "内容").copy(deleted = true, reveal = true)
        val unrevealedExact = revealedExact.copy(reveal = false)
        assertTrue(MessageWindowReducer.sortAndDedupe(listOf(revealedExact, unrevealedExact)).single().reveal)

        val revealedDrifted = fakeMsg(idLater, time = (t0 + 1L) * 1000L, content = "内容", isSelf = true).copy(deleted = true, reveal = true)
        val unrevealedDrifted = fakeMsg(idEarlier, time = t0 * 1000L, content = "内容", isSelf = true).copy(deleted = true, reveal = false)
        assertTrue(MessageWindowReducer.sortAndDedupe(listOf(revealedDrifted, unrevealedDrifted)).single().reveal)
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

    private fun encodePrivateId(
        peerId: Long,
        seq: Long,
        random: Long,
        time: Long,
        isSelf: Boolean = true,
    ): String {
        val buf = ByteBuffer.allocate(17)
        buf.putInt(peerId.toInt())
        buf.putInt(seq.toInt())
        buf.putInt(random.toInt())
        buf.putInt(time.toInt())
        buf.put(if (isSelf) 1.toByte() else 0.toByte())
        return Base64.getEncoder().encodeToString(buf.array())
    }

    @Test
    fun prefetchNewerThresholdIsRaisedToTwelve() {
        assertEquals(12, MessageWindowReducer.PREFETCH_NEWER_THRESHOLD)
    }

    @Test
    fun mergeNewerPageCountsLiveTailSnapshotAndDeferredIncomingOnReattach() {
        val current = (1..50).map { idx -> fakeMsg("m-$idx", time = idx * 1000L) }
        val newerPage = (51..70).map { idx -> fakeMsg("m-$idx", time = idx * 1000L) }
        val liveTailSnapshot = (68..90).map { idx -> fakeMsg("m-$idx", time = idx * 1000L) }
        val deferredIncoming = (90..94).map { idx -> fakeMsg("m-$idx", time = idx * 1000L) }

        val merged = MessageWindowReducer.mergeNewerPage(
            current = current,
            newerPage = newerPage,
            deferredIncoming = deferredIncoming,
            liveTailSnapshot = liveTailSnapshot,
            isEndOfNewer = false,
            viewportOldestChronoIndex = 40,
        )
        assertTrue(merged.reachedLiveTail)
        // 51..70 (20) + 71..90 (20) + 91..94 (4) = 44 distinct new messages
        assertEquals(44, merged.addedCount)
        assertEquals(94, merged.messages.size)

        // Empty newerPage with isEndOfNewer=true must still count flushed tail + deferred messages
        val emptyPageFlush = MessageWindowReducer.mergeNewerPage(
            current = current,
            newerPage = emptyList(),
            deferredIncoming = listOf(fakeMsg("m-51", time = 51_000L), fakeMsg("m-52", time = 52_000L)),
            liveTailSnapshot = listOf(fakeMsg("m-50", time = 50_000L), fakeMsg("m-51", time = 51_000L)),
            isEndOfNewer = true,
            viewportOldestChronoIndex = 40,
        )
        assertTrue(emptyPageFlush.reachedLiveTail)
        assertEquals(2, emptyPageFlush.addedCount)
        assertEquals(52, emptyPageFlush.messages.size)
    }

    @Test
    fun applyAroundWindowNonOverlappingLiveTailDoesNotOrphanNewerMessages() {
        val detachedCurrent = (1..20).map { idx -> fakeMsg("m-$idx", time = idx * 1000L) }
        val detachedWindow = RoomMessageWindow(hasMoreOlder = true, hasMoreNewer = true)
        val aroundPage = (50..85).map { idx -> fakeMsg("m-$idx", time = idx * 1000L) }
        val liveTailSnapshot = (80..100).map { idx -> fakeMsg("m-$idx", time = idx * 1000L) }
        val liveTailIds = liveTailSnapshot.mapTo(HashSet()) { it.id }

        // Without liveTailSnapshot passed: live tail is NOT merged, so hasMoreNewer must remain true
        val unmerged = MessageWindowReducer.applyAroundWindow(
            current = detachedCurrent,
            currentWindow = detachedWindow,
            aroundPage = aroundPage,
            targetMessageId = "m-60",
            beforeRequested = 10,
            afterRequested = 25,
            knownLiveTailIds = liveTailIds,
            isAuthoritativeRemote = true,
        )
        assertTrue(unmerged.targetFound)
        assertFalse(unmerged.overlappedExisting)
        assertTrue(unmerged.hasMoreNewer)
        assertEquals("m-85", unmerged.messages.last().id)

        // With liveTailSnapshot passed: live tail IS merged cleanly, so m-86..m-100 are included and hasMoreNewer=false
        val mergedWithTail = MessageWindowReducer.applyAroundWindow(
            current = detachedCurrent,
            currentWindow = detachedWindow,
            aroundPage = aroundPage,
            targetMessageId = "m-60",
            beforeRequested = 10,
            afterRequested = 25,
            knownLiveTailIds = liveTailIds,
            isAuthoritativeRemote = true,
            liveTailSnapshot = liveTailSnapshot,
        )
        assertTrue(mergedWithTail.targetFound)
        assertFalse(mergedWithTail.overlappedExisting)
        assertFalse(mergedWithTail.hasMoreNewer)
        assertEquals("m-50", mergedWithTail.messages.first().id)
        assertEquals("m-100", mergedWithTail.messages.last().id)
        assertEquals(51, mergedWithTail.messages.size)

        // When current overlaps aroundPage AND liveTailSnapshot is provided in detached mode, tail is also merged
        val overlappingCurrent = (40..55).map { idx -> fakeMsg("m-$idx", time = idx * 1000L) }
        val stitchedWithTail = MessageWindowReducer.applyAroundWindow(
            current = overlappingCurrent,
            currentWindow = detachedWindow,
            aroundPage = aroundPage,
            targetMessageId = "m-60",
            beforeRequested = 10,
            afterRequested = 25,
            knownLiveTailIds = liveTailIds,
            isAuthoritativeRemote = true,
            liveTailSnapshot = liveTailSnapshot,
        )
        assertTrue(stitchedWithTail.targetFound)
        assertTrue(stitchedWithTail.overlappedExisting)
        assertFalse(stitchedWithTail.hasMoreNewer)
        assertEquals("m-40", stitchedWithTail.messages.first().id)
        assertEquals("m-100", stitchedWithTail.messages.last().id)
    }

    @Test
    fun equivalentAndDriftedIdsWorkForOverlapReattachAndViewportAnchor() {
        val t0 = 1_795_000_000L
        val privEarlier = encodePrivateId(peerId = 7777L, seq = 500L, random = 999L, time = t0)
        val privDrifted = encodePrivateId(peerId = 7777L, seq = 500L, random = 999L, time = t0 + 2L)
        val privWrappedOld = encodePrivateId(peerId = 7777L, seq = 500L, random = 111L, time = t0 - 864_000L)

        // 1. mergeNewerPage reattaches when newerPage has drifted private ID matching liveTailSnapshot
        val currentPriv = listOf(fakeMsg("p-1", time = (t0 - 10L) * 1000L))
        val reattachPriv = MessageWindowReducer.mergeNewerPage(
            current = currentPriv,
            newerPage = listOf(fakeMsg(privDrifted, time = (t0 + 2L) * 1000L)),
            deferredIncoming = listOf(fakeMsg("p-live", time = (t0 + 20L) * 1000L)),
            liveTailSnapshot = listOf(fakeMsg(privEarlier, time = t0 * 1000L)),
            isEndOfNewer = false,
            viewportOldestChronoIndex = 0,
        )
        assertTrue(reattachPriv.reachedLiveTail)
        assertEquals(2, reattachPriv.addedCount)
        assertEquals(listOf("p-1", privEarlier, "p-live"), reattachPriv.messages.map { it.id })

        // 2. Unrelated private message with wrapped seq far apart in time must NOT falsely reattach
        val noFalseReattach = MessageWindowReducer.mergeNewerPage(
            current = listOf(fakeMsg("p-old", time = (t0 - 900_000L) * 1000L)),
            newerPage = listOf(fakeMsg(privWrappedOld, time = (t0 - 864_000L) * 1000L)),
            deferredIncoming = emptyList(),
            liveTailSnapshot = listOf(fakeMsg(privEarlier, time = t0 * 1000L)),
            isEndOfNewer = false,
            viewportOldestChronoIndex = 0,
        )
        assertFalse(noFalseReattach.reachedLiveTail)

        // 3. applyAroundWindow detects overlapsCurrent & overlapsLiveTail with equivalent group IDs
        val groupReal = encodeGroupId(groupId = 1001L, senderId = 2002L, seq = 80L, time = 8000L)
        val groupMinimal = encodeGroupId(groupId = 1001L, senderId = 0L, seq = 80L, time = 0L)
        val groupTailReal = encodeGroupId(groupId = 1001L, senderId = 2002L, seq = 90L, time = 9000L)
        val groupTailMinimal = encodeGroupId(groupId = 1001L, senderId = 0L, seq = 90L, time = 0L)
        val currentGroup = listOf(fakeMsg(groupReal, time = 8000L))
        val aroundGroup = listOf(
            fakeMsg(encodeGroupId(1001L, 2002L, 79L, time = 7000L), time = 7000L),
            fakeMsg(groupMinimal, time = 8000L),
            fakeMsg(groupTailMinimal, time = 9000L),
        )
        val groupOverlap = MessageWindowReducer.applyAroundWindow(
            current = currentGroup,
            currentWindow = RoomMessageWindow(hasMoreOlder = true, hasMoreNewer = true),
            aroundPage = aroundGroup,
            targetMessageId = groupMinimal,
            beforeRequested = 10,
            afterRequested = 10,
            knownLiveTailIds = setOf(groupTailReal),
            isAuthoritativeRemote = true,
        )
        assertTrue(groupOverlap.targetFound)
        assertTrue(groupOverlap.overlappedExisting)
        assertFalse(groupOverlap.hasMoreNewer)

        // 4. Viewport anchor lookup in mergeNewerPage resolves drifted private anchor ID before trimming:
        //    privDrifted sits at chrono index 125 (>= 120 trim threshold), but canonicalizing to privEarlier
        //    shifts it before b-0..b-9 to chrono index 115 (< 120). Only equivalent anchor lookup prevents trimming.
        val currentWithAnchor = (0..114).map { idx -> fakeMsg("a-$idx", time = (t0 - 200L + idx) * 1000L) } +
            (0..9).map { idx -> fakeMsg("b-$idx", time = (t0 + 1L) * 1000L) } +
            listOf(fakeMsg(privDrifted, time = (t0 + 2L) * 1000L)) +
            (126..279).map { idx -> fakeMsg("a-$idx", time = (t0 + 10L + idx) * 1000L) }
        val newerTrimTest = listOf(fakeMsg(privEarlier, time = t0 * 1000L)) +
            (280..320).map { idx -> fakeMsg("a-$idx", time = (t0 + 10L + idx) * 1000L) }
        val preserved = MessageWindowReducer.mergeNewerPage(
            current = currentWithAnchor,
            newerPage = newerTrimTest,
            deferredIncoming = emptyList(),
            liveTailSnapshot = emptyList(),
            isEndOfNewer = true,
            viewportOldestChronoIndex = 125,
        )
        assertEquals(0, preserved.trimmedOlderCount)
        assertEquals(privEarlier, preserved.messages[115].id)
    }

    @Test
    fun resolveDetachedNewerPageReanchorCoversAllScrollAndChromeCases() {
        val messages = (1..71).map { idx -> fakeMsg("m-$idx", time = idx * 1000L) }
        // Previous window was m-1..m-51; appended 20 newer messages m-52..m-71.
        // With bottomOffset=2: m-51 (chrono 50) -> listIdx = 2 + (71 - 1 - 50) = 22.
        val bottomChromeKeys: Set<Any> = setOf("bottom_anchor", "load_newer")
        val previousTailId = "m-51"

        // 1. Missing previousTailMsgId or empty messages -> null
        assertNull(
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = emptyList(),
                previousTailMsgId = previousTailId,
                currentBottomOffset = 2,
                firstVisibleIndex = 0,
                firstVisibleKey = "bottom_anchor",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = true,
                lastRealAnchorMsgId = null,
                lastRealAnchorScrollOffset = 0,
                hasVisibleItems = true,
            ),
        )
        assertNull(
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = "missing-tail",
                currentBottomOffset = 2,
                firstVisibleIndex = 0,
                firstVisibleKey = "bottom_anchor",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = true,
                lastRealAnchorMsgId = null,
                lastRealAnchorScrollOffset = 0,
                hasVisibleItems = true,
            ),
        )

        // 2. No newer messages appended below previousTailMsgId -> null
        assertNull(
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = "m-71",
                currentBottomOffset = 2,
                firstVisibleIndex = 0,
                firstVisibleKey = "bottom_anchor",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = true,
                lastRealAnchorMsgId = null,
                lastRealAnchorScrollOffset = 0,
                hasVisibleItems = true,
            ),
        )

        // 3. Real pre-existing message already key-reanchored by Compose (firstVisibleIndex >= anchorTailListIdx) -> null (no double-shift!)
        assertNull(
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 2,
                firstVisibleIndex = 30,
                firstVisibleKey = "m-43",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = false,
                lastRealAnchorMsgId = "m-43",
                lastRealAnchorScrollOffset = 42,
                hasVisibleItems = true,
            ),
        )

        // 4. Bottom-chrome anchor hijack ("bottom_anchor" / "load_newer") -> re-anchor to (anchorTailListIdx=22, 0)
        assertEquals(
            DetachedReanchorTarget(listIndex = 22, scrollOffset = 0),
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 2,
                firstVisibleIndex = 1,
                firstVisibleKey = "load_newer",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = true,
                lastRealAnchorMsgId = "m-49",
                lastRealAnchorScrollOffset = 15,
                hasVisibleItems = true,
            ),
        )

        // 5. "load_newer" removed on reachedLiveTail (bottomOffset=1, anchorTailListIdx=21),
        //    Compose fell back to newly appended message at index 1 while wasAnchoredOnBottomChrome=true -> (21, 0)
        assertEquals(
            DetachedReanchorTarget(listIndex = 21, scrollOffset = 0),
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 1,
                firstVisibleIndex = 1,
                firstVisibleKey = "m-71",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = true,
                lastRealAnchorMsgId = "m-51",
                lastRealAnchorScrollOffset = 0,
                hasVisibleItems = true,
            ),
        )

        // 6. !hasVisibleItems cases
        assertEquals(
            DetachedReanchorTarget(listIndex = 22, scrollOffset = 0),
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 2,
                firstVisibleIndex = 1,
                firstVisibleKey = null,
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = false,
                lastRealAnchorMsgId = null,
                lastRealAnchorScrollOffset = 0,
                hasVisibleItems = false,
            ),
        )
        assertEquals(
            DetachedReanchorTarget(listIndex = 22, scrollOffset = 0),
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 2,
                firstVisibleIndex = 10,
                firstVisibleKey = null,
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = true,
                lastRealAnchorMsgId = null,
                lastRealAnchorScrollOffset = 0,
                hasVisibleItems = false,
            ),
        )
        assertNull(
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 2,
                firstVisibleIndex = 10,
                firstVisibleKey = null,
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = false,
                lastRealAnchorMsgId = null,
                lastRealAnchorScrollOffset = 0,
                hasVisibleItems = false,
            ),
        )

        // 7. >100-item append where Compose key-index window overflows and falls back to numeric index 10:
        //    m-43 (chrono 42) in 180-message list with bottomOffset=1 -> restoredListIdx = 1 + (179 - 42) = 138;
        //    previousTail m-51 (chrono 50) -> anchorTailListIdx = 1 + (179 - 50) = 130.
        val largeMessages = (1..180).map { idx -> fakeMsg("m-$idx", time = idx * 1000L) }
        assertEquals(
            DetachedReanchorTarget(listIndex = 138, scrollOffset = 75),
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = largeMessages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 1,
                firstVisibleIndex = 10,
                firstVisibleKey = "m-171",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = false,
                lastRealAnchorMsgId = "m-43",
                lastRealAnchorScrollOffset = 75,
                hasVisibleItems = true,
            ),
        )
        // Negative scroll offset is clamped to 0
        assertEquals(
            DetachedReanchorTarget(listIndex = 138, scrollOffset = 0),
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = largeMessages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 1,
                firstVisibleIndex = 10,
                firstVisibleKey = "m-171",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = false,
                lastRealAnchorMsgId = "m-43",
                lastRealAnchorScrollOffset = -20,
                hasVisibleItems = true,
            ),
        )

        // 8. Genuine 1-item downward scroll past previous tail (firstVisibleIndex == anchorTailListIdx - 1 = 21,
        //    lastRealAnchorMsgId was m-51 at listIdx=22, gap = 1 <= 2) -> null
        assertNull(
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 2,
                firstVisibleIndex = 21,
                firstVisibleKey = "m-52",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = false,
                lastRealAnchorMsgId = "m-51",
                lastRealAnchorScrollOffset = 10,
                hasVisibleItems = true,
            ),
        )
        // But if lastRealAnchor was 4 items above previous tail (m-47 at listIdx=26, gap = 5 > 2), restore it
        assertEquals(
            DetachedReanchorTarget(listIndex = 26, scrollOffset = 33),
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 2,
                firstVisibleIndex = 21,
                firstVisibleKey = "m-52",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = false,
                lastRealAnchorMsgId = "m-47",
                lastRealAnchorScrollOffset = 33,
                hasVisibleItems = true,
            ),
        )

        // 9. No lastRealAnchorMsgId: deep inside appended block -> anchorTailListIdx, 1-item past -> null
        assertEquals(
            DetachedReanchorTarget(listIndex = 22, scrollOffset = 0),
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 2,
                firstVisibleIndex = 5,
                firstVisibleKey = "m-68",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = false,
                lastRealAnchorMsgId = null,
                lastRealAnchorScrollOffset = 0,
                hasVisibleItems = true,
            ),
        )
        assertNull(
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = messages,
                previousTailMsgId = previousTailId,
                currentBottomOffset = 2,
                firstVisibleIndex = 21,
                firstVisibleKey = "m-52",
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = false,
                lastRealAnchorMsgId = null,
                lastRealAnchorScrollOffset = 0,
                hasVisibleItems = true,
            ),
        )

        // 10. Equivalent Base64 group IDs work for both previousTailMsgId and lastRealAnchorMsgId
        val tailStored = encodeGroupId(1001L, 2002L, 51L, time = 51_000L)
        val tailMinimal = encodeGroupId(1001L, 0L, 51L, time = 0L)
        val anchorStored = encodeGroupId(1001L, 2002L, 45L, time = 45_000L)
        val anchorMinimal = encodeGroupId(1001L, 0L, 45L, time = 0L)
        val groupMsgs = (1..71).map { idx ->
            val id = when (idx) {
                45 -> anchorStored
                51 -> tailStored
                else -> encodeGroupId(1001L, 2002L, idx.toLong(), time = idx * 1000L)
            }
            fakeMsg(id, time = idx * 1000L)
        }
        // anchorStored is chrono 44 -> listIdx = 2 + (70 - 44) = 28; tailStored is chrono 50 -> listIdx = 22
        assertEquals(
            DetachedReanchorTarget(listIndex = 28, scrollOffset = 18),
            MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = groupMsgs,
                previousTailMsgId = tailMinimal,
                currentBottomOffset = 2,
                firstVisibleIndex = 4,
                firstVisibleKey = groupMsgs[68].id,
                bottomChromeKeys = bottomChromeKeys,
                wasAnchoredOnBottomChrome = false,
                lastRealAnchorMsgId = anchorMinimal,
                lastRealAnchorScrollOffset = 18,
                hasVisibleItems = true,
            ),
        )
    }
}
