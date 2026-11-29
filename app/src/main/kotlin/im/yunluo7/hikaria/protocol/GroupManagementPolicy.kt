// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message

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
