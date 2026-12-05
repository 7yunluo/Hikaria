// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher

enum class MentionJumpDirection {
    ABOVE,
    BELOW,
}

@Immutable
data class RoomEntryMentionSeed(
    val mentionType: MentionType,
    val atMessageId: String?,
    val priorUnreadCount: Int,
    val sessionToken: Long,
)

@Immutable
data class PendingMentionItem(
    val messageId: String,
    val mentionType: MentionType,
    val time: Long = 0L,
    val fromNewerIncoming: Boolean = false,
)

object MessageMentionDetector {
    fun detectForUser(message: Message, selfUin: Long): MentionType {
        if (message.roomId >= 0L ||
            message.isSelf ||
            message.system ||
            message.deleted ||
            message.id.isBlank()
        ) {
            return MentionType.NONE
        }
        if (message.mention == MentionType.ME) return MentionType.ME
        val contentMention = MessageFormatter.detectMentionType(message.content, selfUin)
        if (contentMention == MentionType.ME) return MentionType.ME
        if (message.mention == MentionType.ALL || contentMention == MentionType.ALL) {
            return MentionType.ALL
        }
        return MentionType.NONE
    }
}

class MentionJumpTracker {
    private var configuredSessionToken: Long = -1L
    private var seedUnreadCount: Int = 0
    private var unreadTargetMsgId: String? = null
    private var baselineTailMessageId: String? = null
    private val pending = mutableListOf<PendingMentionItem>()
    private val consumedIds = mutableListOf<String>()
    private var dismissedAll: Boolean = false

    val remainingCount: Int get() = pending.size
    val hasPending: Boolean get() = pending.isNotEmpty()
    val isDismissed: Boolean get() = dismissedAll
    val hasAnyDirectMe: Boolean get() = pending.any { it.mentionType == MentionType.ME }

    fun peekNextTarget(): PendingMentionItem? = pending.firstOrNull()

    fun configureEntry(
        seed: RoomEntryMentionSeed?,
        unreadAnchorMsgId: String?,
        displayedMessages: List<Message>,
        selfUin: Long,
        allowCaptureBaseline: Boolean,
    ) {
        if (seed == null) {
            configuredSessionToken = -1L
            seedUnreadCount = 0
            unreadTargetMsgId = null
            baselineTailMessageId = null
            return
        }

        val cleanUnreadAnchor = unreadAnchorMsgId?.takeIf { it.isNotBlank() }
        if (seed.sessionToken != configuredSessionToken) {
            configuredSessionToken = seed.sessionToken
            seedUnreadCount = seed.priorUnreadCount.coerceAtLeast(0)
            unreadTargetMsgId = cleanUnreadAnchor
            baselineTailMessageId = if (allowCaptureBaseline) displayedMessages.lastOrNull()?.id else null
            dismissedAll = false
            consumedIds.clear()
            pending.clear()

            val explicitAtId = seed.atMessageId?.takeIf { it.isNotBlank() }
            if (explicitAtId != null) {
                val explicitType = seed.mentionType.takeIf { it != MentionType.NONE } ?: MentionType.ME
                addOrMergePending(
                    PendingMentionItem(
                        messageId = explicitAtId,
                        mentionType = explicitType,
                        time = 0L,
                        fromNewerIncoming = false,
                    ),
                )
            }
        } else if (!dismissedAll) {
            if (unreadTargetMsgId == null && cleanUnreadAnchor != null) {
                unreadTargetMsgId = cleanUnreadAnchor
            }
            if (baselineTailMessageId == null && allowCaptureBaseline) {
                baselineTailMessageId = displayedMessages.lastOrNull()?.id
            }
        }

        if (!dismissedAll && displayedMessages.isNotEmpty()) {
            enrichAndPruneFromDisplayed(displayedMessages)
            val tailId = baselineTailMessageId
            val tailIdx = if (tailId != null) {
                displayedMessages.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, tailId) }
            } else {
                -1
            }
            val explicitUnreadIdx = unreadTargetMsgId?.let { anchorId ->
                displayedMessages.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, anchorId) }
                    .takeIf { it >= 0 }
            }
            if (seedUnreadCount > 0 && (tailIdx >= 0 || explicitUnreadIdx != null)) {
                val scanStart = when {
                    explicitUnreadIdx != null -> explicitUnreadIdx
                    tailIdx >= 0 -> (tailIdx - seedUnreadCount + 1).coerceAtLeast(0)
                    else -> 0
                }
                val scanEnd = if (tailIdx >= 0) tailIdx else displayedMessages.lastIndex
                if (scanStart <= scanEnd) {
                    for (i in scanStart..scanEnd) {
                        val msg = displayedMessages[i]
                        val detected = MessageMentionDetector.detectForUser(msg, selfUin)
                        if (detected != MentionType.NONE) {
                            addOrMergePending(
                                PendingMentionItem(
                                    messageId = msg.id,
                                    mentionType = detected,
                                    time = msg.time,
                                    fromNewerIncoming = false,
                                ),
                            )
                        }
                    }
                }
            }
            sortPending(displayedMessages)
        }
    }

    fun syncDisplayedMessages(displayedMessages: List<Message>): Boolean {
        if (pending.isEmpty() || displayedMessages.isEmpty()) return false
        val before = pending.toList()
        enrichAndPruneFromDisplayed(displayedMessages)
        sortPending(displayedMessages)
        return pending != before
    }

    fun onIncomingMessages(
        newMessages: List<Message>,
        isAtBottom: Boolean,
        selfUin: Long,
    ): Boolean {
        if (isAtBottom || newMessages.isEmpty()) return false
        var changed = false
        for (msg in newMessages) {
            val detected = MessageMentionDetector.detectForUser(msg, selfUin)
            if (detected != MentionType.NONE && !isConsumed(msg.id)) {
                dismissedAll = false
                if (addOrMergePending(
                        PendingMentionItem(
                            messageId = msg.id,
                            mentionType = detected,
                            time = msg.time,
                            fromNewerIncoming = true,
                        ),
                    )
                ) {
                    changed = true
                }
            }
        }
        if (changed) {
            sortPending(emptyList())
        }
        return changed
    }

    fun syncDeferredIncomingMentions(deferredMentions: List<PendingMentionItem>): Boolean {
        if (deferredMentions.isEmpty()) return false
        var changed = false
        for (item in deferredMentions) {
            if (item.messageId.isBlank() || item.mentionType == MentionType.NONE || isConsumed(item.messageId)) {
                continue
            }
            dismissedAll = false
            if (addOrMergePending(item.copy(fromNewerIncoming = true))) {
                changed = true
            }
        }
        if (changed) {
            sortPending(emptyList())
        }
        return changed
    }

    fun onViewportUpdated(
        displayedMessages: List<Message>,
        firstVisibleMessageIndex: Int,
        lastVisibleMessageIndex: Int,
    ): Boolean {
        if (pending.isEmpty() ||
            displayedMessages.isEmpty() ||
            firstVisibleMessageIndex < 0 ||
            lastVisibleMessageIndex < firstVisibleMessageIndex
        ) {
            return false
        }
        val minVis = firstVisibleMessageIndex.coerceIn(0, displayedMessages.lastIndex)
        val maxVis = lastVisibleMessageIndex.coerceIn(minVis, displayedMessages.lastIndex)
        var changed = false
        val iter = pending.iterator()
        while (iter.hasNext()) {
            val item = iter.next()
            val idx = displayedMessages.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, item.messageId) }
            if (idx >= 0 && (idx in minVis..maxVis || displayedMessages[idx].deleted)) {
                recordConsumedId(item.messageId)
                recordConsumedId(displayedMessages[idx].id)
                iter.remove()
                changed = true
            }
        }
        return changed
    }

    fun markConsumed(messageId: String): Boolean {
        if (messageId.isBlank()) return false
        recordConsumedId(messageId)
        var removed = false
        val iter = pending.iterator()
        while (iter.hasNext()) {
            val item = iter.next()
            if (MessageIdMatcher.isEquivalent(item.messageId, messageId)) {
                recordConsumedId(item.messageId)
                iter.remove()
                removed = true
            }
        }
        return removed
    }

    fun dismissAll() {
        for (item in pending) {
            recordConsumedId(item.messageId)
        }
        pending.clear()
        dismissedAll = true
    }

    fun clear() {
        pending.clear()
        consumedIds.clear()
        configuredSessionToken = -1L
        seedUnreadCount = 0
        unreadTargetMsgId = null
        baselineTailMessageId = null
        dismissedAll = false
    }

    fun resolveDirection(
        displayedMessages: List<Message>,
        firstVisibleMessageIndex: Int,
        lastVisibleMessageIndex: Int,
        @Suppress("UNUSED_PARAMETER") hasMoreNewer: Boolean,
    ): MentionJumpDirection {
        val target = peekNextTarget() ?: return MentionJumpDirection.ABOVE
        if (displayedMessages.isNotEmpty()) {
            val idx = displayedMessages.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, target.messageId) }
            if (idx >= 0) {
                if (firstVisibleMessageIndex >= 0 && idx < firstVisibleMessageIndex) {
                    return MentionJumpDirection.ABOVE
                }
                if (lastVisibleMessageIndex >= 0 && idx > lastVisibleMessageIndex) {
                    return MentionJumpDirection.BELOW
                }
                return MentionJumpDirection.ABOVE
            }
            if (target.fromNewerIncoming) {
                return MentionJumpDirection.BELOW
            }
            if (target.time > 0L) {
                val newestLoadedTime = displayedMessages.last().time
                val oldestLoadedTime = displayedMessages.first().time
                if (newestLoadedTime > 0L && target.time > newestLoadedTime) {
                    return MentionJumpDirection.BELOW
                }
                if (oldestLoadedTime > 0L && target.time < oldestLoadedTime) {
                    return MentionJumpDirection.ABOVE
                }
            }
        }
        if (target.fromNewerIncoming) {
            return MentionJumpDirection.BELOW
        }
        return MentionJumpDirection.ABOVE
    }

    fun formatBannerText(direction: MentionJumpDirection, isLoading: Boolean = false): String? {
        if (isLoading) return "定位@消息中…"
        if (pending.isEmpty()) return null
        val arrow = if (direction == MentionJumpDirection.BELOW) "↓" else "↑"
        val count = pending.size
        val countText = if (count > 99) "99+" else count.toString()
        if (!hasAnyDirectMe) {
            return if (count == 1) "$arrow @全体" else "$arrow @全体 · $countText"
        }
        return if (count == 1) "$arrow 有人@我" else "$arrow $countText 条@我"
    }

    private fun isConsumed(messageId: String): Boolean =
        consumedIds.any { MessageIdMatcher.isEquivalent(it, messageId) }

    private fun recordConsumedId(messageId: String) {
        if (messageId.isBlank()) return
        if (consumedIds.none { MessageIdMatcher.isEquivalent(it, messageId) }) {
            consumedIds.add(messageId)
        }
    }

    private fun mergeMentionType(existing: MentionType, incoming: MentionType): MentionType = when {
        existing == MentionType.ME || incoming == MentionType.ME -> MentionType.ME
        existing == MentionType.ALL || incoming == MentionType.ALL -> MentionType.ALL
        else -> MentionType.NONE
    }

    private fun addOrMergePending(item: PendingMentionItem): Boolean {
        if (item.messageId.isBlank() || item.mentionType == MentionType.NONE || isConsumed(item.messageId)) {
            return false
        }
        val existingIdx = pending.indexOfFirst { MessageIdMatcher.isEquivalent(it.messageId, item.messageId) }
        if (existingIdx < 0) {
            pending.add(item)
            return true
        }
        val existing = pending[existingIdx]
        val mergedType = mergeMentionType(existing.mentionType, item.mentionType)
        val mergedTime = when {
            existing.time > 0L && item.time > 0L -> minOf(existing.time, item.time)
            item.time > 0L -> item.time
            else -> existing.time
        }
        val mergedFromNewer = existing.fromNewerIncoming && item.fromNewerIncoming
        val merged = existing.copy(
            mentionType = mergedType,
            time = mergedTime,
            fromNewerIncoming = mergedFromNewer,
        )
        if (merged != existing) {
            pending[existingIdx] = merged
            return true
        }
        return false
    }

    private fun enrichAndPruneFromDisplayed(displayedMessages: List<Message>) {
        val iter = pending.listIterator()
        while (iter.hasNext()) {
            val item = iter.next()
            val match = displayedMessages.firstOrNull { MessageIdMatcher.isEquivalent(it.id, item.messageId) }
                ?: continue
            if (match.deleted) {
                recordConsumedId(item.messageId)
                recordConsumedId(match.id)
                iter.remove()
                continue
            }
            val mergedType = mergeMentionType(item.mentionType, match.mention)
            val resolvedTime = if (match.time > 0L) match.time else item.time
            val updated = item.copy(
                messageId = match.id,
                mentionType = mergedType,
                time = resolvedTime,
            )
            if (updated != item) {
                iter.set(updated)
            }
        }
    }

    private data class SortKey(
        val tier: Int,
        val timeKey: Long,
        val indexKey: Int,
        val orderKey: Int,
    ) : Comparable<SortKey> {
        override fun compareTo(other: SortKey): Int {
            if (tier != other.tier) return tier.compareTo(other.tier)
            if (timeKey != other.timeKey) return timeKey.compareTo(other.timeKey)
            if (indexKey != other.indexKey) return indexKey.compareTo(other.indexKey)
            return orderKey.compareTo(other.orderKey)
        }
    }

    private fun sortPending(displayedMessages: List<Message>) {
        if (pending.size <= 1) return
        val keyed = pending.mapIndexed { origIdx, item ->
            val dispIdx = if (displayedMessages.isEmpty()) {
                -1
            } else {
                displayedMessages.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, item.messageId) }
            }
            val key = when {
                item.time > 0L -> SortKey(
                    tier = 1,
                    timeKey = item.time,
                    indexKey = when {
                        dispIdx >= 0 -> dispIdx
                        item.fromNewerIncoming -> Int.MAX_VALUE
                        else -> Int.MIN_VALUE
                    },
                    orderKey = origIdx,
                )
                dispIdx >= 0 -> SortKey(
                    tier = 1,
                    timeKey = 0L,
                    indexKey = dispIdx,
                    orderKey = origIdx,
                )
                !item.fromNewerIncoming -> SortKey(
                    tier = 0,
                    timeKey = 0L,
                    indexKey = 0,
                    orderKey = origIdx,
                )
                else -> SortKey(
                    tier = 2,
                    timeKey = 0L,
                    indexKey = 0,
                    orderKey = origIdx,
                )
            }
            key to item
        }
        val sorted = keyed.sortedWith(compareBy { it.first }).map { it.second }
        pending.clear()
        pending.addAll(sorted)
    }
}
