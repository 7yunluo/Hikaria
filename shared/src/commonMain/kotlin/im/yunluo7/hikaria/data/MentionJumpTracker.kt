// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import java.util.Base64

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
    private val pending = ArrayList<PendingMentionItem>()
    private val pendingExactIds = HashSet<String>()
    private var pendingBase64Buckets: HashMap<Long, MutableList<String>>? = null
    private val consumedExactIds = HashSet<String>()
    private var consumedBase64Buckets: HashMap<Long, MutableList<String>>? = null
    private var directMeCount: Int = 0
    private var dismissedAll: Boolean = false

    val remainingCount: Int get() = pending.size
    val hasPending: Boolean get() = pending.isNotEmpty()
    val isDismissed: Boolean get() = dismissedAll
    val hasAnyDirectMe: Boolean get() = directMeCount > 0

    fun peekNextTarget(): PendingMentionItem? = if (pending.isEmpty()) null else pending[0]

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
            consumedExactIds.clear()
            consumedBase64Buckets?.clear()
            clearPendingState()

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
            val index = DisplayedIndex(displayedMessages)
            enrichAndPruneFromDisplayed(displayedMessages, index)
            val tailId = baselineTailMessageId
            val tailIdx = if (tailId != null) index.findIndex(tailId) else -1
            val explicitUnreadIdx = unreadTargetMsgId?.let { anchorId ->
                index.findIndex(anchorId).takeIf { it >= 0 }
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
            sortPending(displayedMessages, index)
        }
    }

    fun syncDisplayedMessages(displayedMessages: List<Message>): Boolean {
        if (pending.isEmpty() || displayedMessages.isEmpty()) return false
        val index = if (pending.size > 2) DisplayedIndex(displayedMessages) else null
        val enriched = enrichAndPruneFromDisplayed(displayedMessages, index)
        val reordered = sortPending(displayedMessages, index)
        return enriched || reordered
    }

    fun onIncomingMessages(
        newMessages: List<Message>,
        isAtBottom: Boolean,
        selfUin: Long,
    ): Boolean {
        if (isAtBottom || newMessages.isEmpty()) return false
        var changed = false
        for (i in newMessages.indices) {
            val msg = newMessages[i]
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
            sortPending(emptyList(), null)
        }
        return changed
    }

    fun syncDeferredIncomingMentions(deferredMentions: List<PendingMentionItem>): Boolean {
        if (deferredMentions.isEmpty()) return false
        var changed = false
        for (i in deferredMentions.indices) {
            val item = deferredMentions[i]
            if (item.messageId.isBlank() || item.mentionType == MentionType.NONE || isConsumed(item.messageId)) {
                continue
            }
            dismissedAll = false
            val normalized = if (item.fromNewerIncoming) item else item.copy(fromNewerIncoming = true)
            if (addOrMergePending(normalized)) {
                changed = true
            }
        }
        if (changed) {
            sortPending(emptyList(), null)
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
        val index = if (pending.size > 2) DisplayedIndex(displayedMessages) else null
        var changed = false
        var i = 0
        while (i < pending.size) {
            val item = pending[i]
            val idx = index?.findIndex(item.messageId) ?: findIndexLinear(displayedMessages, item.messageId)
            if (idx >= 0 && (idx in minVis..maxVis || displayedMessages[idx].deleted)) {
                recordConsumedId(item.messageId)
                recordConsumedId(displayedMessages[idx].id)
                removePendingAt(i)
                changed = true
            } else {
                i++
            }
        }
        return changed
    }

    fun markConsumed(messageId: String): Boolean {
        if (messageId.isBlank()) return false
        recordConsumedId(messageId)
        val bucket = computeEquivalenceBucket(messageId)
        val mightMatch = (messageId in pendingExactIds) ||
            (bucket != NO_BASE64_BUCKET && pendingBase64Buckets?.containsKey(bucket) == true)
        if (!mightMatch) return false
        var removed = false
        var i = 0
        while (i < pending.size) {
            val item = pending[i]
            if (MessageIdMatcher.isEquivalent(item.messageId, messageId)) {
                recordConsumedId(item.messageId)
                removePendingAt(i)
                removed = true
            } else {
                i++
            }
        }
        return removed
    }

    fun dismissAll() {
        for (i in pending.indices) {
            recordConsumedId(pending[i].messageId)
        }
        clearPendingState()
        dismissedAll = true
    }

    fun clear() {
        clearPendingState()
        consumedExactIds.clear()
        consumedBase64Buckets?.clear()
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
            val idx = findIndexLinear(displayedMessages, target.messageId)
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
                val newestLoadedTime = displayedMessages[displayedMessages.lastIndex].time
                val oldestLoadedTime = displayedMessages[0].time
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

    private fun clearPendingState() {
        pending.clear()
        pendingExactIds.clear()
        pendingBase64Buckets?.clear()
        directMeCount = 0
    }

    private fun registerPendingLookup(messageId: String) {
        pendingExactIds.add(messageId)
        val bucket = computeEquivalenceBucket(messageId)
        if (bucket != NO_BASE64_BUCKET) {
            val map = pendingBase64Buckets
                ?: HashMap<Long, MutableList<String>>().also { pendingBase64Buckets = it }
            map.getOrPut(bucket) { ArrayList(2) }.add(messageId)
        }
    }

    private fun unregisterPendingLookup(messageId: String) {
        pendingExactIds.remove(messageId)
        val map = pendingBase64Buckets ?: return
        val bucket = computeEquivalenceBucket(messageId)
        if (bucket != NO_BASE64_BUCKET) {
            val list = map[bucket]
            if (list != null) {
                list.remove(messageId)
                if (list.isEmpty()) map.remove(bucket)
            }
        }
    }

    private fun removePendingAt(index: Int) {
        val removed = pending.removeAt(index)
        if (removed.mentionType == MentionType.ME) {
            directMeCount = (directMeCount - 1).coerceAtLeast(0)
        }
        unregisterPendingLookup(removed.messageId)
    }

    private fun isConsumed(messageId: String): Boolean {
        if (messageId in consumedExactIds) return true
        val map = consumedBase64Buckets ?: return false
        if (map.isEmpty()) return false
        val bucket = computeEquivalenceBucket(messageId)
        if (bucket == NO_BASE64_BUCKET) return false
        val candidates = map[bucket] ?: return false
        for (i in candidates.indices) {
            if (MessageIdMatcher.isEquivalent(candidates[i], messageId)) return true
        }
        return false
    }

    private fun recordConsumedId(messageId: String) {
        if (messageId.isBlank()) return
        if (!consumedExactIds.add(messageId)) return
        val bucket = computeEquivalenceBucket(messageId)
        if (bucket != NO_BASE64_BUCKET) {
            val map = consumedBase64Buckets
                ?: HashMap<Long, MutableList<String>>().also { consumedBase64Buckets = it }
            val list = map.getOrPut(bucket) { ArrayList(2) }
            for (i in list.indices) {
                if (MessageIdMatcher.isEquivalent(list[i], messageId)) return
            }
            list.add(messageId)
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
        val bucket = computeEquivalenceBucket(item.messageId)
        val mightExist = (item.messageId in pendingExactIds) ||
            (bucket != NO_BASE64_BUCKET && pendingBase64Buckets?.containsKey(bucket) == true)
        var existingIdx = -1
        if (mightExist) {
            for (i in pending.indices) {
                if (MessageIdMatcher.isEquivalent(pending[i].messageId, item.messageId)) {
                    existingIdx = i
                    break
                }
            }
        }
        if (existingIdx < 0) {
            pending.add(item)
            if (item.mentionType == MentionType.ME) directMeCount++
            registerPendingLookup(item.messageId)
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
        if (mergedType == existing.mentionType &&
            mergedTime == existing.time &&
            mergedFromNewer == existing.fromNewerIncoming
        ) {
            return false
        }
        if (existing.mentionType != MentionType.ME && mergedType == MentionType.ME) {
            directMeCount++
        }
        pending[existingIdx] = existing.copy(
            mentionType = mergedType,
            time = mergedTime,
            fromNewerIncoming = mergedFromNewer,
        )
        return true
    }

    private fun enrichAndPruneFromDisplayed(
        displayedMessages: List<Message>,
        index: DisplayedIndex?,
    ): Boolean {
        var changed = false
        var i = 0
        while (i < pending.size) {
            val item = pending[i]
            val matchIdx = index?.findIndex(item.messageId) ?: findIndexLinear(displayedMessages, item.messageId)
            if (matchIdx < 0) {
                i++
                continue
            }
            val match = displayedMessages[matchIdx]
            if (match.deleted) {
                recordConsumedId(item.messageId)
                recordConsumedId(match.id)
                removePendingAt(i)
                changed = true
                continue
            }
            val mergedType = mergeMentionType(item.mentionType, match.mention)
            val resolvedTime = if (match.time > 0L) match.time else item.time
            if (match.id != item.messageId || mergedType != item.mentionType || resolvedTime != item.time) {
                if (match.id != item.messageId) {
                    unregisterPendingLookup(item.messageId)
                    registerPendingLookup(match.id)
                }
                if (item.mentionType != MentionType.ME && mergedType == MentionType.ME) {
                    directMeCount++
                }
                pending[i] = item.copy(
                    messageId = match.id,
                    mentionType = mergedType,
                    time = resolvedTime,
                )
                changed = true
            }
            i++
        }
        return changed
    }

    private class SortEntry(
        val tier: Int,
        val timeKey: Long,
        val indexKey: Int,
        val orderKey: Int,
        val item: PendingMentionItem,
    ) : Comparable<SortEntry> {
        override fun compareTo(other: SortEntry): Int {
            if (tier != other.tier) return tier.compareTo(other.tier)
            if (timeKey != other.timeKey) return timeKey.compareTo(other.timeKey)
            if (indexKey != other.indexKey) return indexKey.compareTo(other.indexKey)
            return orderKey.compareTo(other.orderKey)
        }
    }

    private fun sortPending(displayedMessages: List<Message>, index: DisplayedIndex?): Boolean {
        val count = pending.size
        if (count <= 1) return false
        val entries = ArrayList<SortEntry>(count)
        var alreadySorted = true
        var prev: SortEntry? = null
        for (origIdx in 0 until count) {
            val item = pending[origIdx]
            val dispIdx = when {
                displayedMessages.isEmpty() -> -1
                index != null -> index.findIndex(item.messageId)
                else -> findIndexLinear(displayedMessages, item.messageId)
            }
            val entry = when {
                item.time > 0L -> SortEntry(
                    tier = 1,
                    timeKey = item.time,
                    indexKey = when {
                        dispIdx >= 0 -> dispIdx
                        item.fromNewerIncoming -> Int.MAX_VALUE
                        else -> Int.MIN_VALUE
                    },
                    orderKey = origIdx,
                    item = item,
                )
                dispIdx >= 0 -> SortEntry(
                    tier = 1,
                    timeKey = 0L,
                    indexKey = dispIdx,
                    orderKey = origIdx,
                    item = item,
                )
                !item.fromNewerIncoming -> SortEntry(
                    tier = 0,
                    timeKey = 0L,
                    indexKey = 0,
                    orderKey = origIdx,
                    item = item,
                )
                else -> SortEntry(
                    tier = 2,
                    timeKey = 0L,
                    indexKey = 0,
                    orderKey = origIdx,
                    item = item,
                )
            }
            if (alreadySorted && prev != null && prev > entry) {
                alreadySorted = false
            }
            prev = entry
            entries.add(entry)
        }
        if (alreadySorted) return false
        entries.sort()
        var reordered = false
        for (i in 0 until count) {
            val nextItem = entries[i].item
            if (pending[i] !== nextItem) {
                pending[i] = nextItem
                reordered = true
            }
        }
        return reordered
    }

    private class DisplayedIndex(private val messages: List<Message>) {
        private val exactMap = HashMap<String, Int>(messages.size * 2)
        private var base64Buckets: HashMap<Long, MutableList<Int>>? = null

        init {
            for (i in messages.indices) {
                val id = messages[i].id
                if (id.isNotEmpty() && !exactMap.containsKey(id)) {
                    exactMap[id] = i
                }
            }
        }

        private fun ensureBase64Buckets(): HashMap<Long, MutableList<Int>> {
            base64Buckets?.let { return it }
            val buckets = HashMap<Long, MutableList<Int>>()
            for (i in messages.indices) {
                val bucket = computeEquivalenceBucket(messages[i].id)
                if (bucket != NO_BASE64_BUCKET) {
                    buckets.getOrPut(bucket) { ArrayList(2) }.add(i)
                }
            }
            base64Buckets = buckets
            return buckets
        }

        fun findIndex(targetId: String): Int {
            if (targetId.isBlank()) return -1
            exactMap[targetId]?.let { return it }
            val bucket = computeEquivalenceBucket(targetId)
            if (bucket == NO_BASE64_BUCKET) return -1
            val candidates = ensureBase64Buckets()[bucket] ?: return -1
            for (i in candidates.indices) {
                val msgIdx = candidates[i]
                if (MessageIdMatcher.isEquivalent(messages[msgIdx].id, targetId)) {
                    return msgIdx
                }
            }
            return -1
        }
    }

    companion object {
        private const val NO_BASE64_BUCKET = Long.MIN_VALUE

        private fun findIndexLinear(messages: List<Message>, targetId: String): Int {
            if (targetId.isBlank()) return -1
            for (i in messages.indices) {
                if (messages[i].id == targetId) return i
            }
            if (computeEquivalenceBucket(targetId) == NO_BASE64_BUCKET) return -1
            for (i in messages.indices) {
                val id = messages[i].id
                if (id.length in 22..28 && MessageIdMatcher.isEquivalent(id, targetId)) {
                    return i
                }
            }
            return -1
        }

        private fun computeEquivalenceBucket(rawId: String): Long {
            val trimmed = rawId.trim()
            if (trimmed.length !in 22..28 || trimmed.startsWith("pending-")) return NO_BASE64_BUCKET
            val bytes = runCatching { Base64.getDecoder().decode(trimmed) }.getOrNull() ?: return NO_BASE64_BUCKET
            return when (bytes.size) {
                21 -> {
                    val groupId = readUInt32BE(bytes, 0)
                    val seq = readUInt32BE(bytes, 8)
                    val pktnum = bytes[20].toLong() and 0xFFL
                    val h = (1L shl 62) xor (groupId * 0x9E3779B97F4A7C15UL.toLong()) xor (seq shl 8) xor pktnum
                    if (h == NO_BASE64_BUCKET) 1L else h
                }
                17 -> {
                    val peerId = readUInt32BE(bytes, 0)
                    val seq = readUInt32BE(bytes, 4)
                    val h = (2L shl 62) xor (peerId * 0x9E3779B97F4A7C15UL.toLong()) xor seq
                    if (h == NO_BASE64_BUCKET) 2L else h
                }
                else -> NO_BASE64_BUCKET
            }
        }

        private fun readUInt32BE(bytes: ByteArray, offset: Int): Long =
            ((bytes[offset].toLong() and 0xFFL) shl 24) or
                ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
                ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
                (bytes[offset + 3].toLong() and 0xFFL)
    }
}
