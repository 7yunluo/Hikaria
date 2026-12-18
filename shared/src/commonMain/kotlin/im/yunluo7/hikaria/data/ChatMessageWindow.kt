// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import kotlin.math.abs

@Immutable
data class RoomMessageWindow(
    val hasMoreOlder: Boolean = true,
    val hasMoreNewer: Boolean = false,
    val isLoadingOlder: Boolean = false,
    val isLoadingNewer: Boolean = false,
    val isInitialLoading: Boolean = false,
    val isJumping: Boolean = false,
    val olderLoadError: String? = null,
    val newerLoadError: String? = null,
    val generation: Long = 0L,
    val deferredIncomingCount: Int = 0,
)

@Immutable
data class WindowMergeResult(
    val messages: List<Message>,
    val addedCount: Int,
    val trimmedOlderCount: Int = 0,
    val trimmedNewerCount: Int = 0,
    val reachedLiveTail: Boolean = false,
)

@Immutable
data class AroundWindowResult(
    val messages: List<Message>,
    val targetFound: Boolean,
    val overlappedExisting: Boolean,
    val hasMoreOlder: Boolean,
    val hasMoreNewer: Boolean,
    val resolvedTargetId: String? = null,
)

object MessageWindowReducer {
    const val BRIDGE_PAGE_SIZE = 20
    const val LOCAL_PAGE_SIZE = 30
    const val JUMP_AROUND_BEFORE = 25
    const val JUMP_AROUND_AFTER = 25
    const val MAX_WINDOW_MESSAGES = 300
    const val TRIM_BATCH_SIZE = 60
    const val MIN_TRIM_SAFE_MARGIN = 60
    const val PREFETCH_OLDER_THRESHOLD = 10
    const val PREFETCH_NEWER_THRESHOLD = 8
    const val ANIMATED_SCROLL_MAX_DISTANCE = 20

    fun isActivelySendingPending(msg: Message): Boolean =
        msg.sendStatus == SendStatus.SENDING && msg.id.startsWith("pending-")

    /**
     * Returns the index of the final '-' in a valid `pending-...-<digits>` ID,
     * or -1 if [id] does not have a trailing non-negative numeric pending sequence.
     */
    private fun pendingPrefixDashIndex(id: String): Int {
        if (!id.startsWith("pending-")) return -1
        val dash = id.lastIndexOf('-')
        if (dash <= 0 || dash == id.lastIndex) return -1
        var acc = 0L
        for (i in (dash + 1) until id.length) {
            val ch = id[i]
            if (ch !in '0'..'9') return -1
            val digit = (ch - '0').toLong()
            if (acc > (Long.MAX_VALUE - digit) / 10L) return -1
            acc = acc * 10L + digit
        }
        return dash
    }

    private fun parseTrailingNonNegativeLong(id: String, start: Int): Long {
        var acc = 0L
        for (i in start until id.length) {
            acc = acc * 10L + (id[i] - '0').toLong()
        }
        return acc
    }

    private fun comparePrefix(a: String, aLen: Int, b: String, bLen: Int): Int {
        val minLen = minOf(aLen, bLen)
        for (i in 0 until minLen) {
            val ca = a[i]
            val cb = b[i]
            if (ca != cb) return ca - cb
        }
        return aLen - bLen
    }

    val MESSAGE_ORDER: Comparator<Message> = Comparator { a, b ->
        val aSending = isActivelySendingPending(a)
        val bSending = isActivelySendingPending(b)
        if (aSending != bSending) {
            return@Comparator if (aSending) 1 else -1
        }
        val timeCmp = a.time.compareTo(b.time)
        if (timeCmp != 0) return@Comparator timeCmp
        val aId = a.id
        val bId = b.id
        val aDash = pendingPrefixDashIndex(aId)
        val bDash = pendingPrefixDashIndex(bId)
        val aPrefixLen = if (aDash > 0) aDash else aId.length
        val bPrefixLen = if (bDash > 0) bDash else bId.length
        val prefixCmp = comparePrefix(aId, aPrefixLen, bId, bPrefixLen)
        if (prefixCmp != 0) return@Comparator prefixCmp
        val aHasParts = aDash > 0
        val bHasParts = bDash > 0
        if (aHasParts != bHasParts) {
            return@Comparator if (aHasParts) 1 else -1
        }
        if (aHasParts) {
            val seqCmp = parseTrailingNonNegativeLong(aId, aDash + 1)
                .compareTo(parseTrailingNonNegativeLong(bId, bDash + 1))
            if (seqCmp != 0) return@Comparator seqCmp
        }
        aId.compareTo(bId)
    }

    private fun isBrokenVoicePlaceholder(msg: Message): Boolean =
        msg.files.isEmpty() && msg.content.startsWith("[无法处理的语音]")

    fun chooseCanonicalDuplicate(existing: Message, incoming: Message): Message {
        if (existing.deleted != incoming.deleted) {
            return if (incoming.deleted) incoming else existing
        }
        val existingBroken = isBrokenVoicePlaceholder(existing)
        val incomingBroken = isBrokenVoicePlaceholder(incoming)
        if (existingBroken != incomingBroken) {
            return if (existingBroken) incoming else existing
        }
        if (existing.files.isEmpty() != incoming.files.isEmpty()) {
            return if (incoming.files.isNotEmpty()) incoming else existing
        }
        if (existing.time != incoming.time) {
            return if (incoming.time < existing.time) incoming else existing
        }
        return existing
    }

    private class PrivateKeySlot(
        var id: String,
        var timeSec: Long,
    )

    private class DedupeAccumulator(expectedSize: Int) {
        val byId = LinkedHashMap<String, Message>(maxOf(expectedSize * 2, 16))
        var byPrivateKey: HashMap<String, MutableList<PrivateKeySlot>>? = null
        var blankIdMessages: MutableList<Message>? = null

        /**
         * Adds [msg] to the accumulator. Returns `true` if [msg] had a non-blank ID and did not
         * match any previously added entry (neither exact ID nor drifted private-message key).
         */
        fun add(msg: Message): Boolean {
            val id = msg.id
            if (id.isBlank()) {
                val blanks = blankIdMessages ?: ArrayList<Message>(4).also { blankIdMessages = it }
                blanks.add(msg)
                return false
            }
            val previous = byId[id]
            if (previous != null) {
                byId[id] = MessageVisualClassifier.preserveRichFileMetadata(incoming = msg, existing = previous)
                return false
            }
            val sig = MessageIdMatcher.privateDedupSignature(id)
            if (sig != null) {
                val privateMap = byPrivateKey
                    ?: HashMap<String, MutableList<PrivateKeySlot>>().also { byPrivateKey = it }
                val slots = privateMap.getOrPut(sig.key) { ArrayList(2) }
                var matchIdx = -1
                for (i in slots.indices) {
                    if (abs(slots[i].timeSec - sig.timeSec) <= MessageIdMatcher.PRIVATE_DEDUP_MAX_TIME_DRIFT_SEC) {
                        matchIdx = i
                        break
                    }
                }
                if (matchIdx >= 0) {
                    val slot = slots[matchIdx]
                    val existingId = slot.id
                    val existingMsg = byId[existingId]
                    if (existingMsg != null) {
                        val winner = chooseCanonicalDuplicate(existingMsg, msg)
                        val loser = if (winner === existingMsg) msg else existingMsg
                        val enrichedWinner = MessageVisualClassifier.preserveRichFileMetadata(
                            incoming = winner,
                            existing = loser,
                        )
                        if (winner !== existingMsg) {
                            byId.remove(existingId)
                            byId[enrichedWinner.id] = enrichedWinner
                            slot.id = enrichedWinner.id
                            slot.timeSec = sig.timeSec
                        } else if (enrichedWinner !== existingMsg) {
                            byId[existingId] = enrichedWinner
                        }
                        return false
                    }
                }
                slots.add(PrivateKeySlot(id = id, timeSec = sig.timeSec))
            }
            byId[id] = msg
            return true
        }

        fun addAll(messages: List<Message>) {
            for (i in messages.indices) {
                add(messages[i])
            }
        }

        fun addAllCountingNew(messages: List<Message>): Int {
            var added = 0
            for (i in messages.indices) {
                if (add(messages[i])) added++
            }
            return added
        }

        fun toSortedArrayList(): ArrayList<Message> {
            val blanks = blankIdMessages
            val total = byId.size + (blanks?.size ?: 0)
            val combined = ArrayList<Message>(total)
            combined.addAll(byId.values)
            if (blanks != null) {
                combined.addAll(blanks)
            }
            if (combined.size > 1 && !isAlreadySorted(combined)) {
                combined.sortWith(MESSAGE_ORDER)
            }
            return combined
        }
    }

    private fun isAlreadySorted(messages: List<Message>): Boolean {
        for (i in 1 until messages.size) {
            if (MESSAGE_ORDER.compare(messages[i - 1], messages[i]) > 0) {
                return false
            }
        }
        return true
    }

    private fun countDistinctNewMessages(
        current: List<Message>,
        incoming: List<Message>,
    ): Int {
        if (incoming.isEmpty()) return 0
        val seenIds = HashSet<String>((current.size + incoming.size) * 2)
        var seenPrivateByKey: HashMap<String, MutableList<Long>>? = null
        fun register(id: String) {
            seenIds.add(id)
            val sig = MessageIdMatcher.privateDedupSignature(id) ?: return
            val map = seenPrivateByKey ?: HashMap<String, MutableList<Long>>().also { seenPrivateByKey = it }
            map.getOrPut(sig.key) { ArrayList(2) }.add(sig.timeSec)
        }
        for (i in current.indices) {
            val id = current[i].id
            if (id.isNotBlank()) register(id)
        }
        var added = 0
        for (i in incoming.indices) {
            val id = incoming[i].id
            if (id.isBlank() || id in seenIds) continue
            val sig = MessageIdMatcher.privateDedupSignature(id)
            if (sig != null) {
                val existingTimes = seenPrivateByKey?.get(sig.key)
                if (existingTimes != null) {
                    var matched = false
                    for (j in existingTimes.indices) {
                        if (abs(existingTimes[j] - sig.timeSec) <= MessageIdMatcher.PRIVATE_DEDUP_MAX_TIME_DRIFT_SEC) {
                            matched = true
                            break
                        }
                    }
                    if (matched) continue
                }
            }
            register(id)
            added++
        }
        return added
    }

    fun sortAndDedupe(messages: List<Message>): List<Message> {
        if (messages.isEmpty()) return emptyList()
        if (messages.size == 1) return messages
        val acc = DedupeAccumulator(messages.size)
        acc.addAll(messages)
        return acc.toSortedArrayList()
    }

    private fun indexOfMessageId(messages: List<Message>, id: String): Int {
        for (i in messages.indices) {
            if (messages[i].id == id) return i
        }
        return -1
    }

    private fun hasNoPendingInRange(messages: List<Message>, fromIndex: Int, toExclusive: Int): Boolean {
        for (i in fromIndex until toExclusive) {
            if (messages[i].id.startsWith("pending-")) return false
        }
        return true
    }

    fun mergeOlderPage(
        current: List<Message>,
        olderPage: List<Message>,
        viewportNewestChronoIndex: Int?,
    ): WindowMergeResult {
        if (olderPage.isEmpty()) {
            return WindowMergeResult(messages = sortAndDedupe(current), addedCount = 0)
        }
        val acc = DedupeAccumulator(olderPage.size + current.size)
        acc.addAll(olderPage)
        val olderUniqueCount = acc.byId.size
        val olderHasPrivate = acc.byPrivateKey != null
        var currentMatchedOlderExact = 0
        var currentHasPrivate = false
        var matchedOlderIds: HashSet<String>? = null
        if (!olderHasPrivate) {
            for (i in current.indices) {
                val id = current[i].id
                if (id.isNotBlank() && acc.byId.containsKey(id)) {
                    val seen = matchedOlderIds ?: HashSet<String>(minOf(olderUniqueCount, 32) * 2).also {
                        matchedOlderIds = it
                    }
                    if (seen.add(id)) {
                        currentMatchedOlderExact++
                    }
                }
            }
            acc.addAll(current)
            if (acc.byPrivateKey != null) currentHasPrivate = true
        } else {
            acc.addAll(current)
            currentHasPrivate = true
        }
        val addedCount = if (!olderHasPrivate && !currentHasPrivate && acc.blankIdMessages == null) {
            (olderUniqueCount - currentMatchedOlderExact).coerceAtLeast(0)
        } else {
            countDistinctNewMessages(current, olderPage)
        }

        val merged = acc.toSortedArrayList()
        if (merged.size <= MAX_WINDOW_MESSAGES || viewportNewestChronoIndex == null) {
            return WindowMergeResult(messages = merged, addedCount = addedCount)
        }

        val anchorId = current.getOrNull(viewportNewestChronoIndex)?.id
        val shiftedViewportIdx = if (!anchorId.isNullOrBlank()) {
            val found = indexOfMessageId(merged, anchorId)
            if (found >= 0) found else (viewportNewestChronoIndex + addedCount).coerceIn(0, merged.lastIndex)
        } else {
            (viewportNewestChronoIndex + addedCount).coerceIn(0, merged.lastIndex)
        }

        val remainingAfterViewport = merged.lastIndex - shiftedViewportIdx
        val canTrim = remainingAfterViewport >= MIN_TRIM_SAFE_MARGIN + TRIM_BATCH_SIZE &&
            merged.size > TRIM_BATCH_SIZE &&
            hasNoPendingInRange(merged, merged.size - TRIM_BATCH_SIZE, merged.size)

        return if (canTrim) {
            merged.subList(merged.size - TRIM_BATCH_SIZE, merged.size).clear()
            WindowMergeResult(
                messages = merged,
                addedCount = addedCount,
                trimmedNewerCount = TRIM_BATCH_SIZE,
            )
        } else {
            WindowMergeResult(messages = merged, addedCount = addedCount)
        }
    }

    fun mergeNewerPage(
        current: List<Message>,
        newerPage: List<Message>,
        deferredIncoming: List<Message>,
        liveTailSnapshot: List<Message>,
        isEndOfNewer: Boolean,
        viewportOldestChronoIndex: Int?,
    ): WindowMergeResult {
        var reachedLiveTail = isEndOfNewer
        if (!reachedLiveTail && newerPage.isNotEmpty() && liveTailSnapshot.isNotEmpty()) {
            val liveTailIds = HashSet<String>(liveTailSnapshot.size * 2)
            for (i in liveTailSnapshot.indices) {
                val id = liveTailSnapshot[i].id
                if (id.isNotBlank()) liveTailIds.add(id)
            }
            if (liveTailIds.isNotEmpty()) {
                for (i in newerPage.indices) {
                    if (newerPage[i].id in liveTailIds) {
                        reachedLiveTail = true
                        break
                    }
                }
            }
        }
        if (!reachedLiveTail && newerPage.isNotEmpty() && deferredIncoming.isNotEmpty()) {
            val deferredIds = HashSet<String>(deferredIncoming.size * 2)
            for (i in deferredIncoming.indices) {
                val id = deferredIncoming[i].id
                if (id.isNotBlank()) deferredIds.add(id)
            }
            if (deferredIds.isNotEmpty()) {
                for (i in newerPage.indices) {
                    if (newerPage[i].id in deferredIds) {
                        reachedLiveTail = true
                        break
                    }
                }
            }
        }

        val expectedSize = current.size + newerPage.size +
            if (reachedLiveTail) liveTailSnapshot.size + deferredIncoming.size else 0
        val acc = DedupeAccumulator(expectedSize)
        acc.addAll(current)
        val addedCount = acc.addAllCountingNew(newerPage)
        if (reachedLiveTail) {
            acc.addAll(liveTailSnapshot)
            acc.addAll(deferredIncoming)
        }
        val merged = acc.toSortedArrayList()

        if (merged.size <= MAX_WINDOW_MESSAGES || viewportOldestChronoIndex == null) {
            return WindowMergeResult(
                messages = merged,
                addedCount = addedCount,
                reachedLiveTail = reachedLiveTail,
            )
        }

        val anchorId = current.getOrNull(viewportOldestChronoIndex)?.id
        val shiftedViewportIdx = if (!anchorId.isNullOrBlank()) {
            val found = indexOfMessageId(merged, anchorId)
            if (found >= 0) found else viewportOldestChronoIndex.coerceIn(0, merged.lastIndex)
        } else {
            viewportOldestChronoIndex.coerceIn(0, merged.lastIndex)
        }

        val canTrim = shiftedViewportIdx >= MIN_TRIM_SAFE_MARGIN + TRIM_BATCH_SIZE &&
            merged.size > TRIM_BATCH_SIZE &&
            hasNoPendingInRange(merged, 0, TRIM_BATCH_SIZE)

        return if (canTrim) {
            val trimmed = ArrayList<Message>(merged.size - TRIM_BATCH_SIZE)
            for (i in TRIM_BATCH_SIZE until merged.size) {
                trimmed.add(merged[i])
            }
            WindowMergeResult(
                messages = trimmed,
                addedCount = addedCount,
                trimmedOlderCount = TRIM_BATCH_SIZE,
                reachedLiveTail = reachedLiveTail,
            )
        } else {
            WindowMergeResult(
                messages = merged,
                addedCount = addedCount,
                reachedLiveTail = reachedLiveTail,
            )
        }
    }

    fun applyAroundWindow(
        current: List<Message>,
        currentWindow: RoomMessageWindow,
        aroundPage: List<Message>,
        targetMessageId: String,
        beforeRequested: Int,
        afterRequested: Int,
        knownLiveTailIds: Set<String>,
        isAuthoritativeRemote: Boolean,
    ): AroundWindowResult {
        val sortedAround = sortAndDedupe(aroundPage)
        var targetIdxInAround = -1
        for (i in sortedAround.indices) {
            if (MessageIdMatcher.isEquivalent(sortedAround[i].id, targetMessageId)) {
                targetIdxInAround = i
                break
            }
        }
        if (targetIdxInAround < 0) {
            var matchedInCurrent: Message? = null
            for (i in current.indices) {
                val msg = current[i]
                if (MessageIdMatcher.isEquivalent(msg.id, targetMessageId)) {
                    matchedInCurrent = msg
                    break
                }
            }
            return AroundWindowResult(
                messages = current,
                targetFound = matchedInCurrent != null,
                overlappedExisting = matchedInCurrent != null,
                hasMoreOlder = currentWindow.hasMoreOlder,
                hasMoreNewer = currentWindow.hasMoreNewer,
                resolvedTargetId = matchedInCurrent?.id,
            )
        }
        val resolvedTargetId = sortedAround[targetIdxInAround].id

        var overlapsCurrent = false
        if (current.isNotEmpty() && sortedAround.isNotEmpty()) {
            val currentSettledIds = HashSet<String>(current.size * 2)
            for (i in current.indices) {
                val id = current[i].id
                if (id.isNotBlank() && !id.startsWith("pending-")) {
                    currentSettledIds.add(id)
                }
            }
            if (currentSettledIds.isNotEmpty()) {
                for (i in sortedAround.indices) {
                    if (sortedAround[i].id in currentSettledIds) {
                        overlapsCurrent = true
                        break
                    }
                }
            }
        }

        var overlapsLiveTail = false
        if (knownLiveTailIds.isNotEmpty()) {
            for (i in sortedAround.indices) {
                if (sortedAround[i].id in knownLiveTailIds) {
                    overlapsLiveTail = true
                    break
                }
            }
        }

        if (overlapsCurrent) {
            val acc = DedupeAccumulator(current.size + sortedAround.size)
            acc.addAll(current)
            acc.addAll(sortedAround)
            val merged = acc.toSortedArrayList()
            var currentEarliest: Message? = null
            for (i in current.indices) {
                if (!current[i].id.startsWith("pending-")) {
                    currentEarliest = current[i]
                    break
                }
            }
            var currentLatest: Message? = null
            for (i in current.lastIndex downTo 0) {
                if (!current[i].id.startsWith("pending-")) {
                    currentLatest = current[i]
                    break
                }
            }
            val extendedOlder = currentEarliest == null ||
                MESSAGE_ORDER.compare(sortedAround[0], currentEarliest) < 0
            val extendedNewer = currentLatest == null ||
                MESSAGE_ORDER.compare(sortedAround[sortedAround.lastIndex], currentLatest) > 0
            val afterCount = sortedAround.lastIndex - targetIdxInAround
            val nextHasMoreOlder = if (extendedOlder) {
                if (isAuthoritativeRemote) targetIdxInAround >= beforeRequested else true
            } else {
                currentWindow.hasMoreOlder
            }
            val nextHasMoreNewer = when {
                !currentWindow.hasMoreNewer -> false
                overlapsLiveTail -> false
                extendedNewer && isAuthoritativeRemote && afterCount < afterRequested -> false
                else -> currentWindow.hasMoreNewer
            }
            return AroundWindowResult(
                messages = merged,
                targetFound = true,
                overlappedExisting = true,
                hasMoreOlder = nextHasMoreOlder,
                hasMoreNewer = nextHasMoreNewer,
                resolvedTargetId = resolvedTargetId,
            )
        }

        val beforeCount = targetIdxInAround
        val afterCount = sortedAround.lastIndex - targetIdxInAround
        val nextHasMoreOlder = if (isAuthoritativeRemote) beforeCount >= beforeRequested else true
        val nextHasMoreNewer = when {
            overlapsLiveTail -> false
            isAuthoritativeRemote -> afterCount >= afterRequested
            else -> true
        }
        return AroundWindowResult(
            messages = sortedAround,
            targetFound = true,
            overlappedExisting = false,
            hasMoreOlder = nextHasMoreOlder,
            hasMoreNewer = nextHasMoreNewer,
            resolvedTargetId = resolvedTargetId,
        )
    }

    fun chronoToListIndex(chronoIdx: Int, messageCount: Int, bottomOffset: Int): Int =
        bottomOffset + (messageCount - 1 - chronoIdx)

    fun listToChronoIndex(listIdx: Int, messageCount: Int, bottomOffset: Int): Int =
        (messageCount - 1) - (listIdx - bottomOffset)

    fun shouldAnimateScrollJump(
        targetListIndex: Int,
        firstVisibleListIndex: Int,
        animated: Boolean = true,
        maxAnimatedDistance: Int = ANIMATED_SCROLL_MAX_DISTANCE,
    ): Boolean {
        if (!animated || targetListIndex < 0 || firstVisibleListIndex < 0) return false
        return abs(targetListIndex - firstVisibleListIndex) <= maxAnimatedDistance
    }
}
