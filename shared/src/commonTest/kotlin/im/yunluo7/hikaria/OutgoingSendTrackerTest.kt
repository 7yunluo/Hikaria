// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.OutgoingSendTracker
import im.yunluo7.hikaria.model.Message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutgoingSendTrackerTest {

    private fun msg(
        id: String,
        roomId: Long = -1001L,
        content: String = "hello",
        time: Long = 1_700_000_000_000L,
        isSelf: Boolean = true,
    ): Message = Message(
        id = id,
        roomId = roomId,
        senderId = if (isSelf) 10001L else 20002L,
        username = if (isSelf) "我" else "对方",
        content = content,
        timestamp = "12:00",
        time = time,
        isSelf = isSelf,
    )

    @Test
    fun beginRetryRejectsConcurrentDoubleTapAndFencesStaleAttemptTokens() {
        var now = 1_700_000_100_000L
        val tracker = OutgoingSendTracker(clockMs = { now })
        val roomId = -1001L
        val pendingId = "pending-1"

        val attempt1 = tracker.registerInitial(roomId, pendingId, existingMessages = emptyList())
        assertEquals(1L, attempt1)
        assertTrue(tracker.isCurrentAttempt(pendingId, attempt1))

        // While attempt1 is still in-flight, beginRetry MUST reject concurrent retry
        assertNull(tracker.beginRetry(roomId, pendingId))

        // Dispatch then timeout -> ambiguous failure
        assertTrue(tracker.markDispatched(pendingId, attempt1, nowMs = now))
        assertTrue(tracker.hasDispatchedCurrentAttempt(pendingId))
        now += 15_000L
        assertTrue(tracker.markAmbiguousFailure(pendingId, attempt1, nowMs = now))
        assertTrue(tracker.isDeliveryAmbiguous(pendingId))
        assertFalse(tracker.hasDispatchedCurrentAttempt(pendingId))

        // First retry succeeds and requests server verification; second immediate double-tap is rejected
        val ticket = tracker.beginRetry(roomId, pendingId)
        assertNotNull(ticket)
        assertEquals(2L, ticket!!.attemptToken)
        assertTrue(ticket.needsServerVerification)
        assertNull("Rapid double-tap while retry is in-flight must be rejected", tracker.beginRetry(roomId, pendingId))

        // Stale callbacks from attempt1 are completely ignored
        assertFalse(tracker.isCurrentAttempt(pendingId, attempt1))
        assertFalse(tracker.markLocalFailure(pendingId, attempt1))
        assertFalse(tracker.markAmbiguousFailure(pendingId, attempt1, nowMs = now))
        assertFalse(tracker.markDispatched(pendingId, attempt1, nowMs = now))
        assertTrue(tracker.isCurrentAttempt(pendingId, ticket.attemptToken))
    }

    @Test
    fun localOfflineFailureAndRejectedEmitDoNotMarkDeliveryAmbiguous() {
        var now = 1_700_000_200_000L
        val tracker = OutgoingSendTracker(clockMs = { now })
        val roomId = -2002L

        // Case 1: offline failure before dispatch
        val pOffline = "pending-offline"
        val t1 = tracker.registerInitial(roomId, pOffline, emptyList())
        assertTrue(tracker.markLocalFailure(pOffline, t1))
        assertFalse(tracker.isDeliveryAmbiguous(pOffline))
        assertFalse(
            tracker.canMatchFailedEcho(
                pOffline,
                msg("srv-new-1", roomId = roomId, time = now + 500L),
                isLiveAddMessage = true,
                nowMs = now + 500L,
            ),
        )
        val retryOffline = tracker.beginRetry(roomId, pOffline)
        assertNotNull(retryOffline)
        assertFalse("Offline never-dispatched failure needs no server probe", retryOffline!!.needsServerVerification)

        // Case 2: EventThread rejected emit before reaching wire (both orderings vs markDispatched)
        val pRejected = "pending-rejected"
        val t2 = tracker.registerInitial(roomId, pRejected, emptyList())
        assertTrue(tracker.markDispatched(pRejected, t2, nowMs = now))
        assertTrue(tracker.isDeliveryAmbiguous(pRejected))
        assertTrue(tracker.markRejectedBeforeDispatch(pRejected, t2))
        assertFalse(tracker.isDeliveryAmbiguous(pRejected))
        // Late markDispatched / markAmbiguousFailure for the already-rejected attempt must be ignored
        assertFalse(tracker.markDispatched(pRejected, t2, nowMs = now + 50L))
        assertFalse(tracker.markAmbiguousFailure(pRejected, t2, nowMs = now + 50L))
        assertFalse(tracker.isDeliveryAmbiguous(pRejected))
        val retryRejected = tracker.beginRetry(roomId, pRejected)
        assertNotNull(retryRejected)
        assertFalse(retryRejected!!.needsServerVerification)
    }

    @Test
    fun ambiguousFailedEchoRespectsBaselineSelfIdsClaimedIdsAndFreshnessWindows() {
        var now = 1_700_000_300_000L
        val tracker = OutgoingSendTracker(clockMs = { now })
        val roomId = -3003L
        val oldSelf = msg("srv-old-same-text", roomId = roomId, content = "好的", time = now - 2_000L, isSelf = true)

        val pendingId = "pending-ambig"
        val attempt1 = tracker.registerInitial(roomId, pendingId, existingMessages = listOf(oldSelf))
        assertTrue(tracker.markDispatched(pendingId, attempt1, nowMs = now))
        now += 15_000L
        assertTrue(tracker.markAmbiguousFailure(pendingId, attempt1, nowMs = now))

        // 1. Pre-existing identical message in baselineSelfIds MUST NOT match
        assertFalse(
            tracker.canMatchFailedEcho(pendingId, oldSelf, isLiveAddMessage = false, nowMs = now),
        )

        // 2. Peer (non-self) message and wrong-room message MUST NOT match
        val peerMsg = msg("srv-peer", roomId = roomId, content = "好的", time = now + 1_000L, isSelf = false)
        assertFalse(tracker.canMatchFailedEcho(pendingId, peerMsg, isLiveAddMessage = true, nowMs = now + 1_000L))
        val otherRoomSelf = msg("srv-other-room", roomId = -9999L, content = "好的", time = now + 1_000L, isSelf = true)
        assertFalse(tracker.canMatchFailedEcho(pendingId, otherRoomSelf, isLiveAddMessage = true, nowMs = now + 1_000L))

        // 3. Brand-new self echo within window DOES match (both live and fetched)
        val freshEcho = msg("srv-fresh-1", roomId = roomId, content = "好的", time = now - 10_000L, isSelf = true)
        assertTrue(tracker.canMatchFailedEcho(pendingId, freshEcho, isLiveAddMessage = true, nowMs = now + 1_000L))
        assertTrue(tracker.canMatchFailedEcho(pendingId, freshEcho, isLiveAddMessage = false, nowMs = now + 600_000L))

        // 4. Server ID already claimed by another settled pending message MUST NOT match a second pending item
        tracker.recordClaimedServerMessageId(roomId, freshEcho.id)
        assertFalse(tracker.canMatchFailedEcho(pendingId, freshEcho, isLiveAddMessage = false, nowMs = now + 1_000L))
        assertFalse(tracker.canMatchFailedEcho(pendingId, freshEcho, isLiveAddMessage = true, nowMs = now + 1_000L))

        // 5. Much later message from another device (outside freshness window) MUST NOT match
        val unrelatedLater = msg(
            "srv-other-device",
            roomId = roomId,
            content = "好的",
            time = now + OutgoingSendTracker.AMBIGUOUS_FETCH_ECHO_WINDOW_MS + 60_000L,
            isSelf = true,
        )
        assertFalse(
            tracker.canMatchFailedEcho(
                pendingId,
                unrelatedLater,
                isLiveAddMessage = false,
                nowMs = unrelatedLater.time,
            ),
        )
        assertFalse(
            tracker.canMatchFailedEcho(
                pendingId,
                unrelatedLater,
                isLiveAddMessage = true,
                nowMs = now + OutgoingSendTracker.AMBIGUOUS_LIVE_ECHO_WINDOW_MS + 1_000L,
            ),
        )
    }

    @Test
    fun explicitServerFailureClearsAmbiguityOnCleanAttemptButPreservesAfterPriorTimeout() {
        var now = 1_700_000_400_000L
        val tracker = OutgoingSendTracker(clockMs = { now })
        val roomId = -4004L

        // Clean first attempt gets explicit sendMessageFailed -> deliveryAmbiguous cleared
        val pClean = "pending-clean"
        val t1 = tracker.registerInitial(roomId, pClean, emptyList())
        tracker.markDispatched(pClean, t1, nowMs = now)
        assertTrue(tracker.isDeliveryAmbiguous(pClean))
        assertTrue(tracker.markExplicitServerFailure(pClean))
        assertFalse(tracker.isDeliveryAmbiguous(pClean))
        assertFalse(tracker.beginRetry(roomId, pClean)!!.needsServerVerification)

        // Timed-out attempt1 -> retry attempt2 (not yet dispatched) -> stale sendMessageFailed is ignored
        val pStaleRace = "pending-stale-hash"
        val r1 = tracker.registerInitial(roomId, pStaleRace, emptyList())
        tracker.markDispatched(pStaleRace, r1, nowMs = now)
        now += 15_000L
        tracker.markAmbiguousFailure(pStaleRace, r1, nowMs = now)
        val retryTicket = tracker.beginRetry(roomId, pStaleRace)!!
        assertTrue(tracker.isUndispatchedRetryInFlight(pStaleRace))
        assertFalse(
            "Stale sendMessageFailed while Attempt #2 has not dispatched must be a no-op",
            tracker.markExplicitServerFailure(pStaleRace),
        )
        assertNull(
            "Ignored stale failure must NOT unlock beginRetry while Attempt #2 is still in-flight",
            tracker.beginRetry(roomId, pStaleRace),
        )

        // Once Attempt #2 dispatches, explicit failure still keeps deliveryAmbiguous=true after prior timeout
        tracker.markDispatched(pStaleRace, retryTicket.attemptToken, nowMs = now + 1_000L)
        assertFalse(tracker.isUndispatchedRetryInFlight(pStaleRace))
        assertTrue(tracker.markExplicitServerFailure(pStaleRace))
        assertTrue(
            "After a prior ambiguous timeout, explicit failure must keep deliveryAmbiguous=true to guard stale-hash races",
            tracker.isDeliveryAmbiguous(pStaleRace),
        )
        assertTrue(tracker.beginRetry(roomId, pStaleRace)!!.needsServerVerification)

        // Even if markLocalFailure is called after markDispatched, subsequent retry rejection must NOT wipe ambiguity
        val pDispatchedThenLocal = "pending-dispatched-local"
        val d1 = tracker.registerInitial(roomId, pDispatchedThenLocal, emptyList())
        assertTrue(tracker.markDispatched(pDispatchedThenLocal, d1, nowMs = now))
        assertTrue(tracker.markLocalFailure(pDispatchedThenLocal, d1))
        val d2 = tracker.beginRetry(roomId, pDispatchedThenLocal)!!
        assertTrue(d2.needsServerVerification)
        assertTrue(tracker.markRejectedBeforeDispatch(pDispatchedThenLocal, d2.attemptToken))
        assertTrue(tracker.isDeliveryAmbiguous(pDispatchedThenLocal))
    }

    @Test
    fun roomsWithAmbiguousPendingTracksAndCleansUpRooms() {
        val now = 1_700_000_500_000L
        val tracker = OutgoingSendTracker(clockMs = { now })
        val t1 = tracker.registerInitial(-10L, "pending-a", emptyList())
        val t2 = tracker.registerInitial(-20L, "pending-b", emptyList())
        assertTrue(tracker.roomsWithAmbiguousPending().isEmpty())

        tracker.markDispatched("pending-a", t1, now)
        tracker.markLocalFailure("pending-b", t2)
        assertEquals(setOf(-10L), tracker.roomsWithAmbiguousPending())

        tracker.remove("pending-a")
        assertTrue(tracker.roomsWithAmbiguousPending().isEmpty())
    }

    @Test
    fun markStillInFlightOnBridgeKeepsRetryLockedAndAuthoritativeClientMsgIdClearsAmbiguity() {
        var now = 1_700_000_600_000L
        val tracker = OutgoingSendTracker(clockMs = { now })
        val roomId = -6006L
        val pendingId = "pending-qsign-stall"

        val t1 = tracker.registerInitial(roomId, pendingId, emptyList())
        assertTrue(tracker.markDispatched(pendingId, t1, nowMs = now))
        now += 15_000L
        assertTrue(tracker.markAmbiguousFailure(pendingId, t1, nowMs = now))

        // Retry probe finds Bridge still has this clientMsgId in-flight -> stay locked & dispatched
        val retryTicket = tracker.beginRetry(roomId, pendingId)!!
        assertTrue(retryTicket.needsServerVerification)
        now += 1_000L
        assertTrue(tracker.markStillInFlightOnBridge(pendingId, retryTicket.attemptToken, nowMs = now))
        assertTrue(tracker.hasDispatchedCurrentAttempt(pendingId))
        assertNull("Concurrent retry must be blocked while Bridge still holds message in-flight", tracker.beginRetry(roomId, pendingId))

        // Bridge eventually rejects with authoritative clientMsgId -> unlocks & clears ambiguity cleanly
        assertTrue(tracker.markExplicitServerFailure(pendingId, authoritativeClientMsgId = true))
        assertFalse(tracker.isDeliveryAmbiguous(pendingId))
        val cleanRetry = tracker.beginRetry(roomId, pendingId)
        assertNotNull(cleanRetry)
        assertFalse("Authoritative clientMsgId server failure needs no extra history probe", cleanRetry!!.needsServerVerification)
    }

    @Test
    fun hasDispatchedCurrentAttemptAndHadAmbiguousFailureOrRetryCoverLifecycleAndUntrackedItems() {
        var now = 1_700_000_700_000L
        val tracker = OutgoingSendTracker(clockMs = { now })
        val roomId = -7007L

        // Blank pendingId always returns false for both queries
        assertFalse(tracker.hasDispatchedCurrentAttempt(""))
        assertFalse(tracker.hasDispatchedCurrentAttempt("   "))
        assertFalse(tracker.hadAmbiguousFailureOrRetry(""))
        assertFalse(tracker.hadAmbiguousFailureOrRetry("   "))

        // Legacy untracked pendingId remains backward-compatible for hasDispatchedCurrentAttempt
        assertTrue(tracker.hasDispatchedCurrentAttempt("pending-legacy-untracked"))
        assertFalse(tracker.hadAmbiguousFailureOrRetry("pending-legacy-untracked"))

        // Lifecycle 1: registerInitial -> markDispatched -> markAmbiguousFailure -> beginRetry -> markStillInFlightOnBridge
        val pAmbig = "pending-ambig-lifecycle"
        val t1 = tracker.registerInitial(roomId, pAmbig, emptyList())
        assertFalse(tracker.hasDispatchedCurrentAttempt(pAmbig))
        assertFalse(tracker.hadAmbiguousFailureOrRetry(pAmbig))

        assertTrue(tracker.markDispatched(pAmbig, t1, nowMs = now))
        assertTrue(tracker.hasDispatchedCurrentAttempt(pAmbig))
        assertFalse(tracker.hadAmbiguousFailureOrRetry(pAmbig))

        now += 15_000L
        assertTrue(tracker.markAmbiguousFailure(pAmbig, t1, nowMs = now))
        assertFalse(tracker.hasDispatchedCurrentAttempt(pAmbig))
        assertTrue(tracker.hadAmbiguousFailureOrRetry(pAmbig))

        val retryTicket = tracker.beginRetry(roomId, pAmbig)!!
        assertFalse(
            "Undispatched retry must report hasDispatchedCurrentAttempt=false until dispatched",
            tracker.hasDispatchedCurrentAttempt(pAmbig),
        )
        assertTrue(tracker.hadAmbiguousFailureOrRetry(pAmbig))

        now += 1_000L
        assertTrue(tracker.markStillInFlightOnBridge(pAmbig, retryTicket.attemptToken, nowMs = now))
        assertTrue(tracker.hasDispatchedCurrentAttempt(pAmbig))
        assertTrue(
            "Resuming an in-flight bridge send must preserve hadAmbiguousFailureOrRetry=true",
            tracker.hadAmbiguousFailureOrRetry(pAmbig),
        )

        // Lifecycle 2: clean undispatched local failure -> beginRetry -> markDispatched
        val pCleanRetry = "pending-clean-retry"
        val c1 = tracker.registerInitial(roomId, pCleanRetry, emptyList())
        assertFalse(tracker.hasDispatchedCurrentAttempt(pCleanRetry))
        assertFalse(tracker.hadAmbiguousFailureOrRetry(pCleanRetry))

        assertTrue(tracker.markLocalFailure(pCleanRetry, c1))
        assertFalse(tracker.hasDispatchedCurrentAttempt(pCleanRetry))
        assertFalse(tracker.hadAmbiguousFailureOrRetry(pCleanRetry))

        val c2 = tracker.beginRetry(roomId, pCleanRetry)!!
        assertFalse(tracker.hasDispatchedCurrentAttempt(pCleanRetry))
        assertTrue(
            "Retry attempt (attemptToken > 1) must report hadAmbiguousFailureOrRetry=true",
            tracker.hadAmbiguousFailureOrRetry(pCleanRetry),
        )

        assertTrue(tracker.markDispatched(pCleanRetry, c2.attemptToken, nowMs = now))
        assertTrue(tracker.hasDispatchedCurrentAttempt(pCleanRetry))
        assertTrue(tracker.hadAmbiguousFailureOrRetry(pCleanRetry))
    }
}
