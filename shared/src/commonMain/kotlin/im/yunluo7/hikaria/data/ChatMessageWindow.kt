// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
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

@Immutable
data class DetachedReanchorTarget(
    val listIndex: Int,
    val scrollOffset: Int,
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
    const val PREFETCH_NEWER_THRESHOLD = 12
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
                byId[id] = RecallInfoFormatter.preserveRevealedState(
                    incoming = MessageVisualClassifier.preserveRichFileMetadata(incoming = msg, existing = previous),
                    existing = previous,
                )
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
                        val enrichedWinner = RecallInfoFormatter.preserveRevealedState(
                            incoming = MessageVisualClassifier.preserveRichFileMetadata(
                                incoming = winner,
                                existing = loser,
                            ),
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

    private fun idsMatchForWindow(left: String, right: String): Boolean {
        if (left.isBlank() || right.isBlank()) return false
        if (left == right) return true
        if (MessageIdMatcher.isDuplicateMessageId(left, right)) return true
        // For two full-timestamp private IDs, require isDuplicateMessageId (<= 5s drift + same random)
        // so unrelated private messages with wrapped 16-bit sequences cannot falsely overlap.
        if (MessageIdMatcher.privateDedupSignature(left) != null &&
            MessageIdMatcher.privateDedupSignature(right) != null
        ) {
            return false
        }
        return MessageIdMatcher.isEquivalent(left, right)
    }

    private fun findMessageIndexEquivalent(messages: List<Message>, targetId: String): Int {
        if (targetId.isBlank()) return -1
        for (i in messages.indices) {
            if (messages[i].id == targetId) return i
        }
        if (!MessageIdMatcher.isBase64MessageId(targetId)) return -1
        for (i in messages.indices) {
            val id = messages[i].id
            if (id.isNotBlank() && MessageIdMatcher.isEquivalent(id, targetId)) return i
        }
        return -1
    }

    private fun indexOfMessageId(messages: List<Message>, id: String): Int {
        if (id.isBlank()) return -1
        for (i in messages.indices) {
            if (messages[i].id == id) return i
        }
        if (!MessageIdMatcher.isBase64MessageId(id)) return -1
        for (i in messages.indices) {
            if (idsMatchForWindow(messages[i].id, id)) return i
        }
        return -1
    }

    private fun hasAnyMatchingId(
        candidates: List<Message>,
        exactTargets: Set<String>,
    ): Boolean {
        if (candidates.isEmpty() || exactTargets.isEmpty()) return false
        var candidateHasBase64 = false
        for (i in candidates.indices) {
            val id = candidates[i].id
            if (id.isBlank()) continue
            if (id in exactTargets) return true
            if (!candidateHasBase64 && id.length in 22..28 && !id.startsWith("pending-")) {
                candidateHasBase64 = true
            }
        }
        if (!candidateHasBase64) return false

        var privateByKey: HashMap<String, MutableList<Long>>? = null
        var groupBySeq: HashMap<Long, MutableList<String>>? = null
        var partialTargets: MutableList<String>? = null
        for (targetId in exactTargets) {
            if (targetId.length !in 22..28 || targetId.startsWith("pending-")) continue
            val privSig = MessageIdMatcher.privateDedupSignature(targetId)
            if (privSig != null) {
                val map = privateByKey ?: HashMap<String, MutableList<Long>>().also { privateByKey = it }
                map.getOrPut(privSig.key) { ArrayList(2) }.add(privSig.timeSec)
                continue
            }
            val groupSeq = MessageIdMatcher.extractCachedGroupMessageSeq(targetId)
            if (groupSeq != null) {
                val map = groupBySeq ?: HashMap<Long, MutableList<String>>().also { groupBySeq = it }
                map.getOrPut(groupSeq) { ArrayList(2) }.add(targetId)
                continue
            }
            if (MessageIdMatcher.isBase64MessageId(targetId)) {
                val list = partialTargets ?: ArrayList<String>(2).also { partialTargets = it }
                list.add(targetId)
            }
        }
        if (privateByKey == null && groupBySeq == null && partialTargets == null) {
            return false
        }

        for (i in candidates.indices) {
            val id = candidates[i].id
            if (id.length !in 22..28 || id.startsWith("pending-")) continue
            val privSig = MessageIdMatcher.privateDedupSignature(id)
            if (privSig != null) {
                val times = privateByKey?.get(privSig.key)
                if (times != null) {
                    for (j in times.indices) {
                        if (abs(times[j] - privSig.timeSec) <= MessageIdMatcher.PRIVATE_DEDUP_MAX_TIME_DRIFT_SEC) {
                            return true
                        }
                    }
                }
                val partials = partialTargets
                if (partials != null) {
                    for (j in partials.indices) {
                        if (MessageIdMatcher.isEquivalent(id, partials[j])) return true
                    }
                }
                continue
            }
            val groupSeq = MessageIdMatcher.extractCachedGroupMessageSeq(id)
            if (groupSeq != null) {
                val groupTargets = groupBySeq?.get(groupSeq)
                if (groupTargets != null) {
                    for (j in groupTargets.indices) {
                        if (MessageIdMatcher.isEquivalent(id, groupTargets[j])) return true
                    }
                }
                continue
            }
            if (MessageIdMatcher.isBase64MessageId(id)) {
                val partials = partialTargets
                if (partials != null) {
                    for (j in partials.indices) {
                        if (MessageIdMatcher.isEquivalent(id, partials[j])) return true
                    }
                }
                if (privateByKey != null) {
                    for (targetId in exactTargets) {
                        if (targetId.length in 22..28 &&
                            MessageIdMatcher.privateDedupSignature(targetId) != null &&
                            MessageIdMatcher.isEquivalent(id, targetId)
                        ) {
                            return true
                        }
                    }
                }
            }
        }
        return false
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
            if (hasAnyMatchingId(newerPage, liveTailIds)) {
                reachedLiveTail = true
            }
        }
        if (!reachedLiveTail && newerPage.isNotEmpty() && deferredIncoming.isNotEmpty()) {
            val deferredIds = HashSet<String>(deferredIncoming.size * 2)
            for (i in deferredIncoming.indices) {
                val id = deferredIncoming[i].id
                if (id.isNotBlank()) deferredIds.add(id)
            }
            if (hasAnyMatchingId(newerPage, deferredIds)) {
                reachedLiveTail = true
            }
        }

        val expectedSize = current.size + newerPage.size +
            if (reachedLiveTail) liveTailSnapshot.size + deferredIncoming.size else 0
        val acc = DedupeAccumulator(expectedSize)
        acc.addAll(current)
        var addedCount = acc.addAllCountingNew(newerPage)
        if (reachedLiveTail) {
            addedCount += acc.addAllCountingNew(liveTailSnapshot)
            addedCount += acc.addAllCountingNew(deferredIncoming)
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
        liveTailSnapshot: List<Message> = emptyList(),
    ): AroundWindowResult {
        val sortedAround = sortAndDedupe(aroundPage)
        val targetIdxInAround = findMessageIndexEquivalent(sortedAround, targetMessageId)
        if (targetIdxInAround < 0) {
            val matchedIdxInCurrent = findMessageIndexEquivalent(current, targetMessageId)
            val matchedInCurrent = if (matchedIdxInCurrent >= 0) current[matchedIdxInCurrent] else null
            return AroundWindowResult(
                messages = current,
                targetFound = matchedInCurrent != null,
                overlappedExisting = matchedInCurrent != null,
                hasMoreOlder = currentWindow.hasMoreOlder,
                hasMoreNewer = currentWindow.hasMoreNewer,
                resolvedTargetId = matchedInCurrent?.id,
            )
        }
        var resolvedTargetId = sortedAround[targetIdxInAround].id

        val currentSettledIds = if (current.isNotEmpty() && sortedAround.isNotEmpty()) {
            HashSet<String>(current.size * 2).apply {
                for (i in current.indices) {
                    val id = current[i].id
                    if (id.isNotBlank() && !id.startsWith("pending-")) {
                        add(id)
                    }
                }
            }
        } else {
            emptySet()
        }
        val overlapsCurrent = hasAnyMatchingId(sortedAround, currentSettledIds)

        val snapshotIds = if (liveTailSnapshot.isNotEmpty() && sortedAround.isNotEmpty()) {
            HashSet<String>(liveTailSnapshot.size * 2).apply {
                for (i in liveTailSnapshot.indices) {
                    val id = liveTailSnapshot[i].id
                    if (id.isNotBlank()) add(id)
                }
            }
        } else {
            emptySet()
        }
        val overlapsSnapshot = hasAnyMatchingId(sortedAround, snapshotIds)
        val overlapsLiveTail = overlapsSnapshot || hasAnyMatchingId(sortedAround, knownLiveTailIds)

        if (overlapsCurrent) {
            val mergeSnapshot = overlapsSnapshot && currentWindow.hasMoreNewer
            val acc = DedupeAccumulator(
                current.size + sortedAround.size + if (mergeSnapshot) liveTailSnapshot.size else 0,
            )
            acc.addAll(current)
            acc.addAll(sortedAround)
            if (mergeSnapshot) {
                acc.addAll(liveTailSnapshot)
            }
            val merged = acc.toSortedArrayList()
            val mergedTargetIdx = findMessageIndexEquivalent(merged, resolvedTargetId)
            if (mergedTargetIdx >= 0) {
                resolvedTargetId = merged[mergedTargetIdx].id
            }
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
        if (overlapsSnapshot) {
            val acc = DedupeAccumulator(sortedAround.size + liveTailSnapshot.size)
            acc.addAll(sortedAround)
            acc.addAll(liveTailSnapshot)
            val merged = acc.toSortedArrayList()
            val mergedTargetIdx = findMessageIndexEquivalent(merged, resolvedTargetId)
            if (mergedTargetIdx >= 0) {
                resolvedTargetId = merged[mergedTargetIdx].id
            }
            return AroundWindowResult(
                messages = merged,
                targetFound = true,
                overlappedExisting = false,
                hasMoreOlder = nextHasMoreOlder,
                hasMoreNewer = false,
                resolvedTargetId = resolvedTargetId,
            )
        }
        val nextHasMoreNewer = when {
            overlapsLiveTail -> true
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

    fun resolveDetachedNewerPageReanchor(
        messages: List<Message>,
        previousTailMsgId: String,
        currentBottomOffset: Int,
        firstVisibleIndex: Int,
        firstVisibleKey: Any?,
        bottomChromeKeys: Set<Any>,
        wasAnchoredOnBottomChrome: Boolean,
        lastRealAnchorMsgId: String?,
        lastRealAnchorScrollOffset: Int,
        hasVisibleItems: Boolean,
    ): DetachedReanchorTarget? {
        if (messages.isEmpty() || previousTailMsgId.isBlank()) return null
        val anchorTailChronoIdx = findMessageIndexEquivalent(messages, previousTailMsgId)
        if (anchorTailChronoIdx < 0) return null
        val anchorTailListIdx = chronoToListIndex(anchorTailChronoIdx, messages.size, currentBottomOffset)
        if (anchorTailListIdx <= currentBottomOffset) return null

        if (!hasVisibleItems) {
            return if (firstVisibleIndex < currentBottomOffset || wasAnchoredOnBottomChrome) {
                DetachedReanchorTarget(listIndex = anchorTailListIdx, scrollOffset = 0)
            } else {
                null
            }
        }

        if (firstVisibleKey != null && firstVisibleKey in bottomChromeKeys) {
            return DetachedReanchorTarget(listIndex = anchorTailListIdx, scrollOffset = 0)
        }

        if (firstVisibleIndex < anchorTailListIdx) {
            if (wasAnchoredOnBottomChrome) {
                return DetachedReanchorTarget(listIndex = anchorTailListIdx, scrollOffset = 0)
            }
            if (!lastRealAnchorMsgId.isNullOrBlank()) {
                val restoredChronoIdx = findMessageIndexEquivalent(messages, lastRealAnchorMsgId)
                if (restoredChronoIdx >= 0) {
                    val restoredListIdx = chronoToListIndex(restoredChronoIdx, messages.size, currentBottomOffset)
                    if (restoredListIdx >= anchorTailListIdx) {
                        return if (firstVisibleIndex < anchorTailListIdx - 1 || (restoredListIdx - firstVisibleIndex) > 2) {
                            DetachedReanchorTarget(
                                listIndex = restoredListIdx,
                                scrollOffset = lastRealAnchorScrollOffset.coerceAtLeast(0),
                            )
                        } else {
                            null
                        }
                    }
                }
            }
            return if (firstVisibleIndex < anchorTailListIdx - 1) {
                DetachedReanchorTarget(listIndex = anchorTailListIdx, scrollOffset = 0)
            } else {
                null
            }
        }

        return null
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

    /**
     * Selects inactive room IDs eligible for in-memory eviction so callers (`desktopApp` and
     * `androidApp` `AppStore`s) can atomically prune `messagesByRoom` alongside auxiliary maps
     * (`messageWindowsByRoom`, `liveTailCacheByRoom`, `deferredIncomingByRoom`,
     * `roomMessagesIndexCache`) without risking data loss or detached-window corruption.
     *
     * Strictly protects:
     * - [selectedRoomId] (currently open room)
     * - [protectedRoomIds] (e.g., pinned/active rooms requested by caller)
     * - Virtual AI assistant rooms ([AiAssistantIds.isAiAssistantRoom])
     * - Any room containing an unsent/failed `pending-*` message
     *
     * Rooms not protected are retained up to [maxRetainedRooms] (inclusive of protected rooms)
     * ordered by recency ([roomRecencyOrder], most-recent first; ties broken by latest message
     * timestamp descending, then roomId).
     */
    fun selectInactiveRoomsToEvict(
        messagesByRoom: Map<Long, List<Message>>,
        selectedRoomId: Long?,
        maxRetainedRooms: Int,
        roomRecencyOrder: List<Long> = emptyList(),
        protectedRoomIds: Set<Long> = emptySet(),
    ): Set<Long> {
        val safeMax = maxRetainedRooms.coerceAtLeast(1)
        if (messagesByRoom.size <= safeMax) return emptySet()

        val protected = HashSet<Long>(protectedRoomIds.size + 4)
        if (selectedRoomId != null && selectedRoomId != 0L) {
            protected.add(selectedRoomId)
        }
        protected.addAll(protectedRoomIds)

        val candidates = ArrayList<Long>(messagesByRoom.size)
        for ((roomId, messages) in messagesByRoom) {
            if (roomId in protected || AiAssistantIds.isAiAssistantRoom(roomId)) {
                protected.add(roomId)
                continue
            }
            var hasPending = false
            for (i in messages.indices) {
                val msg = messages[i]
                if (msg.id.startsWith("pending-") && msg.sendStatus != SendStatus.SENT) {
                    hasPending = true
                    break
                }
            }
            if (hasPending) {
                protected.add(roomId)
            } else {
                candidates.add(roomId)
            }
        }

        val remainingBudget = (safeMax - protected.size).coerceAtLeast(0)
        if (candidates.size <= remainingBudget) return emptySet()

        val recencyRank = if (roomRecencyOrder.isNotEmpty()) {
            HashMap<Long, Int>(roomRecencyOrder.size * 2).apply {
                for (i in roomRecencyOrder.indices) {
                    val rid = roomRecencyOrder[i]
                    if (!containsKey(rid)) put(rid, i)
                }
            }
        } else {
            emptyMap()
        }

        fun latestTimeOf(rid: Long): Long {
            val list = messagesByRoom[rid] ?: return 0L
            var maxTime = 0L
            for (i in list.indices) {
                val t = list[i].time
                if (t > maxTime) maxTime = t
            }
            return maxTime
        }

        val latestByRoom = HashMap<Long, Long>(candidates.size * 2)
        for (i in candidates.indices) {
            val rid = candidates[i]
            latestByRoom[rid] = latestTimeOf(rid)
        }

        candidates.sortWith(
            Comparator { a, b ->
                val rankA = recencyRank[a] ?: Int.MAX_VALUE
                val rankB = recencyRank[b] ?: Int.MAX_VALUE
                if (rankA != rankB) return@Comparator rankA.compareTo(rankB)
                val timeCmp = (latestByRoom[b] ?: 0L).compareTo(latestByRoom[a] ?: 0L)
                if (timeCmp != 0) return@Comparator timeCmp
                a.compareTo(b)
            },
        )

        val evict = LinkedHashSet<Long>(candidates.size - remainingBudget)
        for (i in remainingBudget until candidates.size) {
            evict.add(candidates[i])
        }
        return evict
    }
}
