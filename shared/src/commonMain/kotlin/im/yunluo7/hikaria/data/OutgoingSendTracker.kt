// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.MessageIdMatcher

/**
 * Ticket returned by [OutgoingSendTracker.beginRetry] when a retry is permitted to proceed.
 */
data class OutgoingRetryTicket(
    val attemptToken: Long,
    val needsServerVerification: Boolean,
)

/**
 * Thread-safe per-pending-message send & retry state machine shared by Desktop and Android.
 *
 * Responsibilities:
 * - Enforces single in-flight execution per `pendingId` (rejects double-tap / concurrent retries).
 * - Assigns monotonic `attemptToken` generations so stale failure/timeout callbacks from an older
 *   attempt can never clobber a newer retry attempt back to FAILED.
 * - Tracks whether an attempt was actually dispatched to the Bridge transport (`deliveryAmbiguous`),
 *   distinguishing definitively unsent local failures from ambiguous timeout/disconnect failures.
 * - Snapshots pre-existing settled self message IDs (`baselineSelfIds`) and tracks server message
 *   IDs already claimed by settled pending items (`claimedServerIdsByRoom`) so ambiguous FAILED
 *   pending messages can safely reconcile against genuine late echoes without ever being falsely
 *   swallowed by older or already-claimed identical messages.
 */
class OutgoingSendTracker(
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private data class Record(
        val roomId: Long,
        var attemptToken: Long,
        var inFlight: Boolean,
        var dispatchedToBridge: Boolean,
        var deliveryAmbiguous: Boolean,
        var hadTimedOutAmbiguousDispatch: Boolean,
        var firstAmbiguousDispatchAtMs: Long,
        var lastAmbiguousDispatchAtMs: Long,
        val baselineSelfIds: Set<String>,
        val baselineServerMaxTimeMs: Long,
    )

    private val lock = Any()
    private val records = LinkedHashMap<String, Record>()
    private val claimedServerIdsByRoom = LinkedHashMap<Long, LinkedHashSet<String>>(16, 0.75f, true)

    fun registerInitial(
        roomId: Long,
        pendingId: String,
        existingMessages: List<Message>,
    ): Long {
        if (pendingId.isBlank()) return 0L
        synchronized(lock) {
            val (baselineSelfIds, baselineMaxTime) = captureBaseline(existingMessages)
            val prev = records[pendingId]
            val nextToken = (prev?.attemptToken ?: 0L) + 1L
            records[pendingId] = Record(
                roomId = roomId,
                attemptToken = nextToken,
                inFlight = true,
                dispatchedToBridge = false,
                deliveryAmbiguous = false,
                hadTimedOutAmbiguousDispatch = false,
                firstAmbiguousDispatchAtMs = 0L,
                lastAmbiguousDispatchAtMs = 0L,
                baselineSelfIds = baselineSelfIds,
                baselineServerMaxTimeMs = baselineMaxTime,
            )
            pruneRecordsLocked(clockMs())
            return nextToken
        }
    }

    fun markDispatched(
        pendingId: String,
        attemptToken: Long,
        nowMs: Long = clockMs(),
    ): Boolean {
        if (pendingId.isBlank() || attemptToken <= 0L) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return false
            if (record.attemptToken != attemptToken || !record.inFlight) return false
            record.dispatchedToBridge = true
            record.deliveryAmbiguous = true
            if (record.firstAmbiguousDispatchAtMs == 0L) {
                record.firstAmbiguousDispatchAtMs = nowMs
            }
            record.lastAmbiguousDispatchAtMs = nowMs
            return true
        }
    }

    fun markRejectedBeforeDispatch(
        pendingId: String,
        attemptToken: Long,
    ): Boolean {
        if (pendingId.isBlank() || attemptToken <= 0L) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return false
            if (record.attemptToken != attemptToken || !record.inFlight) return false
            record.inFlight = false
            record.dispatchedToBridge = false
            if (!record.hadTimedOutAmbiguousDispatch) {
                record.deliveryAmbiguous = false
                record.firstAmbiguousDispatchAtMs = 0L
                record.lastAmbiguousDispatchAtMs = 0L
            }
            return true
        }
    }

    fun markLocalFailure(
        pendingId: String,
        attemptToken: Long,
    ): Boolean {
        if (pendingId.isBlank() || attemptToken <= 0L) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return false
            if (record.attemptToken != attemptToken || !record.inFlight) return false
            if (record.dispatchedToBridge || record.deliveryAmbiguous) {
                record.hadTimedOutAmbiguousDispatch = true
            }
            record.inFlight = false
            record.dispatchedToBridge = false
            return true
        }
    }

    fun markAmbiguousFailure(
        pendingId: String,
        attemptToken: Long,
        nowMs: Long = clockMs(),
    ): Boolean {
        if (pendingId.isBlank() || attemptToken <= 0L) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return false
            if (record.attemptToken != attemptToken || !record.inFlight) return false
            record.inFlight = false
            record.deliveryAmbiguous = true
            record.hadTimedOutAmbiguousDispatch = true
            if (record.firstAmbiguousDispatchAtMs == 0L) {
                record.firstAmbiguousDispatchAtMs = nowMs
            }
            if (record.lastAmbiguousDispatchAtMs == 0L) {
                record.lastAmbiguousDispatchAtMs = nowMs
            }
            return true
        }
    }

    fun markExplicitServerFailure(
        pendingId: String,
        authoritativeClientMsgId: Boolean = false,
    ): Boolean {
        if (pendingId.isBlank()) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return false
            // If a newer attempt is currently in-flight and has not yet dispatched to Bridge
            // (e.g. probing server history or re-uploading media chunks), a sendMessageFailed
            // event cannot belong to this attempt — ignore it so a stale Attempt #1 failure
            // cannot unlock beginRetry or clobber Attempt #2.
            if (record.inFlight && !record.dispatchedToBridge) {
                return false
            }
            record.inFlight = false
            record.dispatchedToBridge = false
            // When the server identifies the exact clientMsgId via sendMessageDedup, its terminal
            // FAILED state is authoritative even if a prior local client timeout fired first.
            // Otherwise (legacy fileHash matching), preserve deliveryAmbiguous after a prior
            // timeout to protect against a stale Attempt #1 failure arriving during Attempt #2.
            if (authoritativeClientMsgId || !record.hadTimedOutAmbiguousDispatch) {
                record.deliveryAmbiguous = false
                record.hadTimedOutAmbiguousDispatch = false
                record.firstAmbiguousDispatchAtMs = 0L
                record.lastAmbiguousDispatchAtMs = 0L
            }
            return true
        }
    }

    fun markStillInFlightOnBridge(
        pendingId: String,
        attemptToken: Long,
        nowMs: Long = clockMs(),
    ): Boolean {
        if (pendingId.isBlank() || attemptToken <= 0L) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return false
            if (record.attemptToken != attemptToken || !record.inFlight) return false
            // Preserve record.hadTimedOutAmbiguousDispatch when resuming an in-flight bridge send.
            record.dispatchedToBridge = true
            record.deliveryAmbiguous = true
            if (record.firstAmbiguousDispatchAtMs == 0L) {
                record.firstAmbiguousDispatchAtMs = nowMs
            }
            record.lastAmbiguousDispatchAtMs = nowMs
            return true
        }
    }

    fun isUndispatchedRetryInFlight(pendingId: String): Boolean {
        if (pendingId.isBlank()) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return false
            return record.attemptToken > 1L && record.inFlight && !record.dispatchedToBridge
        }
    }

    fun beginRetry(
        roomId: Long,
        pendingId: String,
        existingMessages: List<Message> = emptyList(),
    ): OutgoingRetryTicket? {
        if (pendingId.isBlank()) return null
        synchronized(lock) {
            val existing = records[pendingId]
            if (existing == null) {
                val (baselineSelfIds, baselineMaxTime) = captureBaseline(existingMessages)
                val next = Record(
                    roomId = roomId,
                    attemptToken = 1L,
                    inFlight = true,
                    dispatchedToBridge = false,
                    deliveryAmbiguous = false,
                    hadTimedOutAmbiguousDispatch = false,
                    firstAmbiguousDispatchAtMs = 0L,
                    lastAmbiguousDispatchAtMs = 0L,
                    baselineSelfIds = baselineSelfIds,
                    baselineServerMaxTimeMs = baselineMaxTime,
                )
                records[pendingId] = next
                pruneRecordsLocked(clockMs())
                return OutgoingRetryTicket(attemptToken = 1L, needsServerVerification = false)
            }
            if (existing.inFlight) return null
            if (existing.deliveryAmbiguous) {
                existing.hadTimedOutAmbiguousDispatch = true
            }
            existing.attemptToken += 1L
            existing.inFlight = true
            existing.dispatchedToBridge = false
            return OutgoingRetryTicket(
                attemptToken = existing.attemptToken,
                needsServerVerification = existing.deliveryAmbiguous,
            )
        }
    }

    fun isCurrentAttempt(pendingId: String, attemptToken: Long): Boolean {
        if (pendingId.isBlank() || attemptToken <= 0L) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return false
            return record.attemptToken == attemptToken
        }
    }

    fun hasDispatchedCurrentAttempt(pendingId: String): Boolean {
        if (pendingId.isBlank()) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return true
            return record.inFlight && record.dispatchedToBridge
        }
    }

    fun hadAmbiguousFailureOrRetry(pendingId: String): Boolean {
        if (pendingId.isBlank()) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return false
            return record.hadTimedOutAmbiguousDispatch || record.attemptToken > 1L
        }
    }

    fun isDeliveryAmbiguous(pendingId: String): Boolean {
        if (pendingId.isBlank()) return false
        synchronized(lock) {
            return records[pendingId]?.deliveryAmbiguous == true
        }
    }

    fun recordClaimedServerMessageId(roomId: Long, serverMessageId: String) {
        val clean = serverMessageId.trim()
        if (clean.isEmpty() || clean.startsWith("pending-")) return
        synchronized(lock) {
            val set = claimedServerIdsByRoom.getOrPut(roomId) { LinkedHashSet() }
            set.add(clean)
            while (set.size > MAX_CLAIMED_IDS_PER_ROOM) {
                val oldest = set.iterator().next()
                set.remove(oldest)
            }
            while (claimedServerIdsByRoom.size > MAX_TRACKED_ROOMS) {
                val oldestRoom = claimedServerIdsByRoom.keys.iterator().next()
                if (oldestRoom == roomId) break
                claimedServerIdsByRoom.remove(oldestRoom)
            }
        }
    }

    fun canMatchFailedEcho(
        pendingId: String,
        incoming: Message,
        isLiveAddMessage: Boolean,
        nowMs: Long = clockMs(),
    ): Boolean {
        if (pendingId.isBlank() || !incoming.isSelf) return false
        val incomingId = incoming.id.trim()
        if (incomingId.isEmpty() || incomingId.startsWith("pending-")) return false
        synchronized(lock) {
            val record = records[pendingId] ?: return false
            if (incoming.roomId != 0L && record.roomId != incoming.roomId) return false
            if (!record.deliveryAmbiguous) return false
            for (baselineId in record.baselineSelfIds) {
                if (MessageIdMatcher.isDuplicateMessageId(baselineId, incomingId)) {
                    return false
                }
            }
            val claimed = claimedServerIdsByRoom[record.roomId]
            if (claimed != null) {
                for (claimedId in claimed) {
                    if (MessageIdMatcher.isDuplicateMessageId(claimedId, incomingId)) {
                        return false
                    }
                }
            }
            if (record.baselineServerMaxTimeMs > 0L && incoming.time > 0L) {
                if (incoming.time < record.baselineServerMaxTimeMs - SERVER_TIME_SKEW_GRACE_MS) {
                    return false
                }
            }
            if (isLiveAddMessage) {
                val lastDispatch = record.lastAmbiguousDispatchAtMs
                if (lastDispatch > 0L && nowMs - lastDispatch > AMBIGUOUS_LIVE_ECHO_WINDOW_MS) {
                    return false
                }
            } else if (incoming.time > 0L && record.firstAmbiguousDispatchAtMs > 0L) {
                val firstDispatch = record.firstAmbiguousDispatchAtMs
                val lastDispatch = record.lastAmbiguousDispatchAtMs.coerceAtLeast(firstDispatch)
                if (incoming.time < firstDispatch - FETCH_ECHO_PAST_SKEW_MS) {
                    return false
                }
                if (incoming.time > lastDispatch + AMBIGUOUS_FETCH_ECHO_WINDOW_MS) {
                    return false
                }
            }
            return true
        }
    }

    fun roomsWithAmbiguousPending(): Set<Long> = synchronized(lock) {
        val result = LinkedHashSet<Long>()
        for (record in records.values) {
            if (record.deliveryAmbiguous) {
                result.add(record.roomId)
            }
        }
        result
    }

    fun remove(pendingId: String) {
        if (pendingId.isBlank()) return
        synchronized(lock) {
            records.remove(pendingId)
        }
    }

    fun clear() {
        synchronized(lock) {
            records.clear()
            claimedServerIdsByRoom.clear()
        }
    }

    private fun captureBaseline(existingMessages: List<Message>): Pair<Set<String>, Long> {
        if (existingMessages.isEmpty()) return emptySet<String>() to 0L
        val selfIds = HashSet<String>()
        var maxServerTime = 0L
        for (i in existingMessages.indices) {
            val msg = existingMessages[i]
            val id = msg.id
            if (id.isBlank() || id.startsWith("pending-")) continue
            if (msg.time > maxServerTime) {
                maxServerTime = msg.time
            }
            if (msg.isSelf) {
                selfIds.add(id)
            }
        }
        return selfIds to maxServerTime
    }

    private fun pruneRecordsLocked(nowMs: Long) {
        if (records.size <= MAX_TRACKED_RECORDS) return
        val it = records.entries.iterator()
        while (it.hasNext() && records.size > MAX_TRACKED_RECORDS) {
            val record = it.next().value
            if (record.inFlight) continue
            val expiredAmbiguous = !record.deliveryAmbiguous ||
                (record.lastAmbiguousDispatchAtMs > 0L && nowMs - record.lastAmbiguousDispatchAtMs > AMBIGUOUS_FETCH_ECHO_WINDOW_MS)
            if (expiredAmbiguous) {
                it.remove()
            }
        }
        if (records.size > MAX_TRACKED_RECORDS * 2) {
            val fallbackIt = records.entries.iterator()
            while (fallbackIt.hasNext() && records.size > MAX_TRACKED_RECORDS * 2) {
                if (!fallbackIt.next().value.inFlight) {
                    fallbackIt.remove()
                }
            }
        }
    }

    internal fun recordCountForTest(): Int = synchronized(lock) { records.size }

    internal fun trackedRoomCountForTest(): Int = synchronized(lock) { claimedServerIdsByRoom.size }

    companion object {
        const val SERVER_TIME_SKEW_GRACE_MS = 5_000L
        const val FETCH_ECHO_PAST_SKEW_MS = 60_000L
        const val AMBIGUOUS_LIVE_ECHO_WINDOW_MS = 180_000L
        const val AMBIGUOUS_FETCH_ECHO_WINDOW_MS = 300_000L
        private const val MAX_CLAIMED_IDS_PER_ROOM = 128
        private const val MAX_TRACKED_ROOMS = 64
        private const val MAX_TRACKED_RECORDS = 128
    }
}
