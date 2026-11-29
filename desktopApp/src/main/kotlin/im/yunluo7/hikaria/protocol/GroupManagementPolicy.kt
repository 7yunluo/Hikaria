// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.GroupEssenceMessage
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import java.util.Base64
import kotlin.math.abs

enum class GroupRoleRank(val rank: Int, val label: String) {
    MEMBER(0, "群成员"),
    ADMIN(1, "管理员"),
    OWNER(2, "群主"),
    ;

    companion object {
        fun from(role: String?): GroupRoleRank = when (role?.trim()?.lowercase()) {
            "owner" -> OWNER
            "admin" -> ADMIN
            else -> MEMBER
        }
    }
}

data class MuteDurationPreset(
    val label: String,
    val durationSec: Int,
)

enum class MessageEssenceState {
    ESSENCE,
    NOT_ESSENCE,
    UNKNOWN,
}

data class GroupEssenceIndex(
    val msgSeqs: Set<Long> = emptySet(),
    val messageIds: Set<String> = emptySet(),
    val senderTimePairs: Set<Pair<Long, Long>> = emptySet(),
    val explicitlyRemovedSeqs: Set<Long> = emptySet(),
    val explicitlyRemovedIds: Set<String> = emptySet(),
    val isComplete: Boolean = false,
    val loadedAtMs: Long = 0L,
    val failed: Boolean = false,
)

data class EssenceNoticeUpdate(
    val msgSeq: Long,
    val isSet: Boolean,
)

object GroupManagementPolicy {
    const val MAX_MUTE_DURATION_SEC = 30 * 86400

    val MUTE_PRESETS: List<MuteDurationPreset> = listOf(
        MuteDurationPreset("10 分钟", 600),
        MuteDurationPreset("1 小时", 3600),
        MuteDurationPreset("12 小时", 43200),
        MuteDurationPreset("1 天", 86400),
        MuteDurationPreset("7 天", 604800),
        MuteDurationPreset("30 天", MAX_MUTE_DURATION_SEC),
    )

    fun resolveSelfRole(members: List<GroupMember>, selfUin: Long): GroupRoleRank {
        if (selfUin <= 0L) return GroupRoleRank.MEMBER
        return GroupRoleRank.from(members.firstOrNull { it.userId == selfUin }?.role)
    }

    fun canEditMemberCard(
        selfRole: GroupRoleRank,
        selfUin: Long,
        targetUin: Long,
        targetRole: GroupRoleRank,
    ): Boolean = targetUin > 0L &&
        (targetUin == selfUin || (selfRole.rank >= GroupRoleRank.ADMIN.rank && selfRole.rank > targetRole.rank))

    fun canMuteMember(
        selfRole: GroupRoleRank,
        selfUin: Long,
        targetUin: Long,
        targetRole: GroupRoleRank,
    ): Boolean = targetUin > 0L &&
        targetUin != selfUin &&
        selfRole.rank >= GroupRoleRank.ADMIN.rank &&
        selfRole.rank > targetRole.rank

    fun canKickMember(
        selfRole: GroupRoleRank,
        selfUin: Long,
        targetUin: Long,
        targetRole: GroupRoleRank,
    ): Boolean = canMuteMember(selfRole, selfUin, targetUin, targetRole)

    fun canSetAdmin(
        selfRole: GroupRoleRank,
        selfUin: Long,
        targetUin: Long,
        targetRole: GroupRoleRank,
    ): Boolean = selfRole == GroupRoleRank.OWNER &&
        targetUin > 0L &&
        targetUin != selfUin &&
        targetRole != GroupRoleRank.OWNER

    fun canSetSpecialTitle(
        selfRole: GroupRoleRank,
        targetUin: Long,
    ): Boolean = selfRole == GroupRoleRank.OWNER && targetUin > 0L

    fun canManageGroupSettings(selfRole: GroupRoleRank): Boolean =
        selfRole.rank >= GroupRoleRank.ADMIN.rank

    fun canManageAnyMemberAction(
        selfRole: GroupRoleRank,
        selfUin: Long,
        targetUin: Long,
        targetRole: GroupRoleRank,
    ): Boolean = canEditMemberCard(selfRole, selfUin, targetUin, targetRole) ||
        canMuteMember(selfRole, selfUin, targetUin, targetRole) ||
        canKickMember(selfRole, selfUin, targetUin, targetRole) ||
        canSetAdmin(selfRole, selfUin, targetUin, targetRole) ||
        canSetSpecialTitle(selfRole, targetUin)

    private val SYNTHETIC_NOTICE_PREFIXES = listOf(
        "essence-",
        "mute-",
        "wholemute-",
        "admin-",
        "title-",
        "file-",
        "groupname-",
        "poke-",
        "local-",
        "system-",
        "recall-",
        "notice-",
        "temp-",
    )

    fun canManageEssence(
        isGroup: Boolean,
        message: Message,
        selfRole: GroupRoleRank,
    ): Boolean {
        val trimmedId = message.id.trim()
        if (!isGroup || selfRole.rank < GroupRoleRank.ADMIN.rank) return false
        if (message.deleted || message.system || trimmedId.isEmpty()) return false
        val lower = trimmedId.lowercase()
        if (lower.startsWith("pending-")) return false
        return SYNTHETIC_NOTICE_PREFIXES.none { lower.startsWith(it) }
    }

    private val SYNTHETIC_ESSENCE_ID_REGEX = Regex("^\\d+_\\d+_\\d+_\\d+$")

    private fun readUInt32BE(bytes: ByteArray, off: Int): Long =
        ((bytes[off].toLong() and 0xFFL) shl 24) or
            ((bytes[off + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[off + 2].toLong() and 0xFFL) shl 8) or
            (bytes[off + 3].toLong() and 0xFFL)

    fun extractGroupMessageSeq(messageId: String, roomId: Long? = null): Long? {
        val trimmed = messageId.trim()
        if (trimmed.isEmpty()) return null
        val bytes = runCatching { Base64.getDecoder().decode(trimmed) }.getOrNull() ?: return null
        if (bytes.size != 21) return null
        val decodedGroupId = readUInt32BE(bytes, 0)
        val msgSeq = readUInt32BE(bytes, 8)
        if (roomId != null && roomId < 0L && decodedGroupId != (abs(roomId) and 0xFFFFFFFFL)) return null
        return msgSeq.takeIf { it > 0L }
    }

    fun parseEssenceNoticeMessage(message: Message): EssenceNoticeUpdate? {
        val id = message.id.trim()
        if (!message.system || !id.startsWith("essence-", ignoreCase = true)) return null
        val seq = id.substringAfterLast('-').toLongOrNull()?.takeIf { it > 0L } ?: return null
        val text = message.content
        val isSet = when {
            text.contains("移出") || text.contains("移除") || text.contains("取消") -> false
            text.contains("设为") || text.contains("设置") -> true
            else -> return null
        }
        return EssenceNoticeUpdate(msgSeq = seq, isSet = isSet)
    }

    fun buildEssenceIndex(
        items: List<GroupEssenceMessage>,
        isComplete: Boolean,
        loadedAtMs: Long = System.currentTimeMillis(),
    ): GroupEssenceIndex {
        val seqs = LinkedHashSet<Long>()
        val ids = LinkedHashSet<String>()
        val pairs = LinkedHashSet<Pair<Long, Long>>()
        for (item in items) {
            if (item.msgSeq > 0L) seqs.add(item.msgSeq)
            item.rawMessageId.trim().takeIf { it.isNotEmpty() }?.let { ids.add(it) }
            if (item.senderUin > 0L && item.senderTimeSec > 0L) {
                pairs.add(item.senderUin to item.senderTimeSec)
            }
        }
        return GroupEssenceIndex(
            msgSeqs = seqs,
            messageIds = ids,
            senderTimePairs = pairs,
            isComplete = isComplete,
            loadedAtMs = loadedAtMs,
            failed = false,
        )
    }

    fun applyEssenceMutation(
        existing: GroupEssenceIndex?,
        roomId: Long,
        messageId: String,
        isSet: Boolean,
        msgSeq: Long? = null,
        senderId: Long? = null,
        senderTimeSec: Long? = null,
    ): GroupEssenceIndex {
        val base = existing ?: GroupEssenceIndex()
        val effectiveSeq = msgSeq?.takeIf { it > 0L } ?: extractGroupMessageSeq(messageId, roomId)
        val trimmedId = messageId.trim()
        val lowerId = trimmedId.lowercase()
        val validId = trimmedId.takeIf {
            it.isNotEmpty() &&
                !lowerId.startsWith("pending-") &&
                SYNTHETIC_NOTICE_PREFIXES.none { p -> lowerId.startsWith(p) } &&
                !SYNTHETIC_ESSENCE_ID_REGEX.matches(it)
        }
        val pair = if (senderId != null && senderId > 0L && senderTimeSec != null && senderTimeSec > 0L) {
            senderId to senderTimeSec
        } else {
            null
        }
        var seqs = base.msgSeqs
        var ids = base.messageIds
        var pairs = base.senderTimePairs
        var removedSeqs = base.explicitlyRemovedSeqs
        var removedIds = base.explicitlyRemovedIds
        if (isSet) {
            if (effectiveSeq != null) {
                seqs = seqs + effectiveSeq
                removedSeqs = removedSeqs - effectiveSeq
            }
            if (validId != null) {
                ids = ids + validId
                removedIds = removedIds - validId
            }
            if (pair != null) pairs = pairs + pair
        } else {
            if (effectiveSeq != null) {
                seqs = seqs - effectiveSeq
                removedSeqs = removedSeqs + effectiveSeq
            }
            if (validId != null) {
                ids = ids - validId
                removedIds = removedIds + validId
            }
            if (pair != null) pairs = pairs - pair
        }
        return base.copy(
            msgSeqs = seqs,
            messageIds = ids,
            senderTimePairs = pairs,
            explicitlyRemovedSeqs = removedSeqs,
            explicitlyRemovedIds = removedIds,
        )
    }

    fun resolveMessageEssenceState(
        roomId: Long,
        message: Message,
        index: GroupEssenceIndex?,
    ): MessageEssenceState {
        if (roomId >= 0L) return MessageEssenceState.NOT_ESSENCE
        if (index == null) return MessageEssenceState.UNKNOWN
        val seq = extractGroupMessageSeq(message.id, roomId)
        val trimmedId = message.id.trim()
        val senderTime = if (message.senderId > 0L && message.time > 0L) {
            message.senderId to (message.time / 1000L)
        } else {
            null
        }
        val positive = (seq != null && seq in index.msgSeqs) ||
            (trimmedId.isNotEmpty() && trimmedId in index.messageIds) ||
            (seq == null && index.messageIds.isEmpty() && senderTime != null && senderTime in index.senderTimePairs)
        if (positive) return MessageEssenceState.ESSENCE
        val removed = (seq != null && seq in index.explicitlyRemovedSeqs) ||
            (trimmedId.isNotEmpty() && trimmedId in index.explicitlyRemovedIds)
        if (removed) return MessageEssenceState.NOT_ESSENCE
        if (index.isComplete && !index.failed) {
            return if (seq != null || index.messageIds.isNotEmpty() || index.msgSeqs.isEmpty() || senderTime != null) {
                MessageEssenceState.NOT_ESSENCE
            } else {
                MessageEssenceState.UNKNOWN
            }
        }
        return MessageEssenceState.UNKNOWN
    }

    fun canRecallMessage(
        isGroup: Boolean,
        message: Message,
        selfRole: GroupRoleRank,
        targetRole: GroupRoleRank,
    ): Boolean {
        if (message.deleted || message.system || message.id.startsWith("pending-")) {
            return false
        }
        if (message.isSelf) {
            return true
        }
        return isGroup &&
            selfRole.rank >= GroupRoleRank.ADMIN.rank &&
            selfRole.rank > targetRole.rank
    }

    fun computeMuteDurationSeconds(days: Int, hours: Int, minutes: Int): Int {
        val d = days.coerceAtLeast(0).toLong()
        val h = hours.coerceAtLeast(0).toLong()
        val m = minutes.coerceAtLeast(0).toLong()
        val total = d * 86400L + h * 3600L + m * 60L
        return total.coerceIn(0L, MAX_MUTE_DURATION_SEC.toLong()).toInt()
    }

    fun formatMuteDuration(durationSec: Int): String {
        if (durationSec <= 0) return "解除禁言"
        val days = durationSec / 86400
        val hours = (durationSec % 86400) / 3600
        val minutes = (durationSec % 3600) / 60
        val seconds = durationSec % 60
        val parts = buildList {
            if (days > 0) add("${days} 天")
            if (hours > 0) add("${hours} 小时")
            if (minutes > 0) add("${minutes} 分钟")
            if (seconds > 0 && isEmpty()) add("${seconds} 秒")
        }
        return parts.joinToString(" ").ifBlank { "${durationSec} 秒" }
    }
}
