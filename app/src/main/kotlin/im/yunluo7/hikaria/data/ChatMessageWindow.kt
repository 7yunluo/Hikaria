// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.MessageIdMatcher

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

data class WindowMergeResult(
    val messages: List<Message>,
    val addedCount: Int,
    val trimmedOlderCount: Int = 0,
    val trimmedNewerCount: Int = 0,
    val reachedLiveTail: Boolean = false,
)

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

    val MESSAGE_ORDER: Comparator<Message> = compareBy<Message>({ it.time }, { it.id })

    fun sortAndDedupe(messages: List<Message>): List<Message> {
        if (messages.isEmpty()) return emptyList()
        val byId = LinkedHashMap<String, Message>(messages.size)
        val blankIdMessages = mutableListOf<Message>()
        for (msg in messages) {
            if (msg.id.isBlank()) {
                blankIdMessages.add(msg)
            } else {
                byId[msg.id] = msg
            }
        }
        val combined = if (blankIdMessages.isEmpty()) {
            byId.values.toMutableList()
        } else {
            ArrayList<Message>(byId.size + blankIdMessages.size).apply {
                addAll(byId.values)
                addAll(blankIdMessages)
            }
        }
        combined.sortWith(MESSAGE_ORDER)
        return combined
    }

    fun mergeOlderPage(
        current: List<Message>,
        olderPage: List<Message>,
        viewportNewestChronoIndex: Int?,
    ): WindowMergeResult {
        if (olderPage.isEmpty()) {
            return WindowMergeResult(messages = sortAndDedupe(current), addedCount = 0)
        }
        val currentIds = current.asSequence()
            .map { it.id }
            .filter { it.isNotBlank() }
            .toHashSet()
        val addedCount = olderPage.asSequence()
            .map { it.id }
            .filter { it.isNotBlank() && it !in currentIds }
            .distinct()
            .count()

        val merged = sortAndDedupe(olderPage + current)
        if (merged.size <= MAX_WINDOW_MESSAGES || viewportNewestChronoIndex == null) {
            return WindowMergeResult(messages = merged, addedCount = addedCount)
        }

        val anchorId = current.getOrNull(viewportNewestChronoIndex)?.id
        val shiftedViewportIdx = anchorId
            ?.takeIf { it.isNotBlank() }
            ?.let { id -> merged.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 }
            ?: (viewportNewestChronoIndex + addedCount).coerceIn(0, merged.lastIndex)

        val remainingAfterViewport = merged.lastIndex - shiftedViewportIdx
        val canTrim = remainingAfterViewport >= MIN_TRIM_SAFE_MARGIN + TRIM_BATCH_SIZE &&
            merged.size > TRIM_BATCH_SIZE &&
            merged.subList(merged.size - TRIM_BATCH_SIZE, merged.size).none { it.id.startsWith("pending-") }

        return if (canTrim) {
            WindowMergeResult(
                messages = merged.dropLast(TRIM_BATCH_SIZE),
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
        val currentIds = current.asSequence()
            .map { it.id }
            .filter { it.isNotBlank() }
            .toHashSet()
        val addedCount = newerPage.asSequence()
            .map { it.id }
            .filter { it.isNotBlank() && it !in currentIds }
            .distinct()
            .count()

        val liveTailIds = liveTailSnapshot.asSequence()
            .map { it.id }
            .filter { it.isNotBlank() }
            .toHashSet()
        val deferredIds = deferredIncoming.asSequence()
            .map { it.id }
            .filter { it.isNotBlank() }
            .toHashSet()

        val overlapsLiveTail = liveTailIds.isNotEmpty() && newerPage.any { it.id in liveTailIds }
        val overlapsDeferred = deferredIds.isNotEmpty() && newerPage.any { it.id in deferredIds }
        val reachedLiveTail = isEndOfNewer || overlapsLiveTail || overlapsDeferred

        val rawCombined = if (reachedLiveTail) {
            current + newerPage + liveTailSnapshot + deferredIncoming
        } else {
            current + newerPage
        }
        val merged = sortAndDedupe(rawCombined)

        if (merged.size <= MAX_WINDOW_MESSAGES || viewportOldestChronoIndex == null) {
            return WindowMergeResult(
                messages = merged,
                addedCount = addedCount,
                reachedLiveTail = reachedLiveTail,
            )
        }

        val anchorId = current.getOrNull(viewportOldestChronoIndex)?.id
        val shiftedViewportIdx = anchorId
            ?.takeIf { it.isNotBlank() }
            ?.let { id -> merged.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 }
            ?: viewportOldestChronoIndex.coerceIn(0, merged.lastIndex)

        val canTrim = shiftedViewportIdx >= MIN_TRIM_SAFE_MARGIN + TRIM_BATCH_SIZE &&
            merged.size > TRIM_BATCH_SIZE &&
            merged.subList(0, TRIM_BATCH_SIZE).none { it.id.startsWith("pending-") }

        return if (canTrim) {
            WindowMergeResult(
                messages = merged.drop(TRIM_BATCH_SIZE),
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
        val targetIdxInAround = sortedAround.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, targetMessageId) }
        if (targetIdxInAround < 0) {
            val matchedInCurrent = current.firstOrNull { MessageIdMatcher.isEquivalent(it.id, targetMessageId) }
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

        val currentSettledIds = current.asSequence()
            .filterNot { it.id.startsWith("pending-") }
            .map { it.id }
            .filter { it.isNotBlank() }
            .toHashSet()
        val overlapsCurrent = sortedAround.any { it.id in currentSettledIds }

        val overlapsLiveTail = knownLiveTailIds.isNotEmpty() && sortedAround.any { it.id in knownLiveTailIds }
        if (overlapsCurrent) {
            val merged = sortAndDedupe(current + sortedAround)
            val currentEarliest = current.firstOrNull { !it.id.startsWith("pending-") }
            val currentLatest = current.lastOrNull { !it.id.startsWith("pending-") }
            val extendedOlder = currentEarliest == null ||
                MESSAGE_ORDER.compare(sortedAround.first(), currentEarliest) < 0
            val extendedNewer = currentLatest == null ||
                MESSAGE_ORDER.compare(sortedAround.last(), currentLatest) > 0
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
}
