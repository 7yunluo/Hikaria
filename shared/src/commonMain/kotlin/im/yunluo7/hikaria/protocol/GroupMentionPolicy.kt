// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.GroupMember

/**
 * Active `@` mention token extracted before the composer cursor.
 */
data class MentionQueryToken(
    val startIndex: Int,
    val query: String,
)

/**
 * Pure policies for `@` mention query extraction, member filtering/ranking, and cache completeness checks.
 */
object GroupMentionPolicy {
    const val INCOMPLETE_RETRY_COOLDOWN_MS: Long = 15_000L

    fun extractMentionQuery(
        text: String,
        cursorIndex: Int = text.length,
        maxQueryLength: Int = 64,
    ): MentionQueryToken? {
        val safeCursor = cursorIndex.coerceIn(0, text.length)
        val prefix = text.substring(0, safeCursor)
        val atIdx = prefix.lastIndexOf('@')
        if (atIdx < 0) return null
        val query = prefix.substring(atIdx + 1)
        if (
            query.length > maxQueryLength ||
            query.contains('\n') ||
            query.contains('\r') ||
            query.contains(' ') ||
            query.contains('\t')
        ) {
            return null
        }
        return MentionQueryToken(startIndex = atIdx, query = query)
    }

    fun matchesAllMention(rawQuery: String): Boolean {
        val q = rawQuery.trim().lowercase()
        return q.isEmpty() || "all".contains(q) || "全体成员".contains(q)
    }

    fun filterAndSortMembers(
        members: List<GroupMember>,
        rawQuery: String,
        remarkByUserId: Map<Long, String> = emptyMap(),
    ): List<GroupMember> {
        val deduped = dedupeMembers(members)
        if (deduped.isEmpty()) return emptyList()
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) {
            return deduped.sortedWith(
                compareBy<GroupMember>(
                    { roleSortOrder(it.role) },
                    { -it.lastSentTime },
                    { it.displayName.lowercase() },
                    { it.userId },
                ),
            )
        }
        return deduped
            .asSequence()
            .mapNotNull { member ->
                val remark = remarkByUserId[member.userId].orEmpty()
                val quality = matchQuality(member, q, remark) ?: return@mapNotNull null
                quality to member
            }
            .sortedWith(
                compareBy<Pair<Int, GroupMember>>(
                    { it.first },
                    { roleSortOrder(it.second.role) },
                    { -it.second.lastSentTime },
                    { it.second.displayName.lowercase() },
                    { it.second.userId },
                ),
            )
            .map { it.second }
            .toList()
    }

    fun formatMemberSubtitle(member: GroupMember, remark: String = ""): String {
        val cleanRemark = remark.trim()
        val parts = ArrayList<String>(3)
        if (cleanRemark.isNotEmpty() && cleanRemark != member.displayName) {
            parts.add("备注: $cleanRemark")
        }
        if (member.card.isNotBlank() &&
            member.nickname.isNotBlank() &&
            member.card != member.nickname &&
            member.nickname != cleanRemark
        ) {
            parts.add(member.nickname)
        }
        parts.add(member.userId.toString())
        return parts.joinToString(" · ")
    }

    fun shouldFetchGroupMembers(
        cachedMembers: List<GroupMember>?,
        lastFullLoadedAtMs: Long,
        expectedMemberCount: Int,
        nowMs: Long,
        cooldownMs: Long,
        forceIfStale: Boolean,
        force: Boolean,
    ): Boolean {
        if (force) return true
        val hasFullLoad = lastFullLoadedAtMs > 0L && !cachedMembers.isNullOrEmpty()
        if (!hasFullLoad) return true
        if (expectedMemberCount > 0 &&
            cachedMembers != null &&
            cachedMembers.size < expectedMemberCount &&
            (nowMs - lastFullLoadedAtMs >= INCOMPLETE_RETRY_COOLDOWN_MS)
        ) {
            return true
        }
        return forceIfStale && (nowMs - lastFullLoadedAtMs >= cooldownMs)
    }

    fun mergeFetchedMembers(
        existing: List<GroupMember>?,
        fetched: List<GroupMember>,
        expectedMemberCount: Int,
        force: Boolean,
    ): List<GroupMember> {
        val dedupedExisting = dedupeMembers(existing.orEmpty())
        val dedupedFetched = dedupeMembers(fetched)
        if (dedupedFetched.isEmpty()) return dedupedExisting
        val isSuspiciouslyTruncated = !force &&
            dedupedExisting.isNotEmpty() &&
            dedupedExisting.size > dedupedFetched.size + 5 &&
            expectedMemberCount > 0 &&
            dedupedFetched.size < (expectedMemberCount * 9) / 10
        if (!isSuspiciouslyTruncated) {
            return dedupedFetched
        }
        val merged = LinkedHashMap<Long, GroupMember>(dedupedExisting.size + dedupedFetched.size)
        for (member in dedupedExisting) {
            merged[member.userId] = member
        }
        for (member in dedupedFetched) {
            merged[member.userId] = member
        }
        return merged.values.toList()
    }

    fun dedupeMembers(members: List<GroupMember>): List<GroupMember> {
        if (members.isEmpty()) return emptyList()
        val byId = LinkedHashMap<Long, GroupMember>(members.size)
        for (member in members) {
            if (member.userId > 0L) {
                byId[member.userId] = member
            }
        }
        return byId.values.toList()
    }

    private fun matchQuality(member: GroupMember, q: String, remark: String): Int? =
        UserSearchMatcher.matchQuality(
            query = q,
            id = member.userId,
            member.displayName,
            member.card,
            member.nickname,
            remark,
            allowPinyin = true,
        )

    private fun roleSortOrder(role: String): Int = when (role.trim().lowercase()) {
        "owner" -> 0
        "admin" -> 1
        else -> 2
    }
}
