// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import kotlin.math.abs

/**
 * Candidate user entry produced when resolving free-text queries (remark, nickname, card, or QQ ID).
 */
@Immutable
data class UserSearchCandidate(
    val userId: Long,
    val displayName: String,
    val remark: String = "",
    val nickname: String = "",
    val card: String = "",
) {
    val subtitle: String
        get() {
            val cleanRemark = remark.trim()
            val cleanCard = card.trim()
            val cleanNick = nickname.trim()
            val parts = ArrayList<String>(4)
            if (cleanRemark.isNotEmpty() && cleanRemark != displayName) {
                parts.add("备注: $cleanRemark")
            }
            if (cleanCard.isNotEmpty() && cleanCard != displayName && cleanCard != cleanRemark) {
                parts.add("群名片: $cleanCard")
            }
            if (cleanNick.isNotEmpty() &&
                cleanNick != displayName &&
                cleanNick != cleanRemark &&
                cleanNick != cleanCard
            ) {
                parts.add(cleanNick)
            }
            parts.add(userId.toString())
            return parts.joinToString(" · ")
        }
}

/**
 * Shared matching utilities for user remarks, nicknames, group cards, IDs, and pinyin queries.
 */
object UserSearchMatcher {

    fun buildRemarkByUserId(contacts: List<ContactItem>): Map<Long, String> {
        if (contacts.isEmpty()) return emptyMap()
        val map = LinkedHashMap<Long, String>(contacts.size)
        for (contact in contacts) {
            if (!contact.isGroup && contact.id > 0L) {
                val cleanRemark = contact.remark.trim()
                if (cleanRemark.isNotEmpty()) {
                    map[contact.id] = cleanRemark
                }
            }
        }
        return map
    }

    fun buildContactById(contacts: List<ContactItem>): Map<Long, ContactItem> {
        if (contacts.isEmpty()) return emptyMap()
        val map = LinkedHashMap<Long, ContactItem>(contacts.size)
        for (contact in contacts) {
            if (contact.id != 0L) {
                map[contact.id] = contact
            }
        }
        return map
    }

    fun matchQuality(
        query: String,
        id: Long? = null,
        vararg names: String?,
        allowPinyin: Boolean = true,
    ): Int? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return 0

        val candidates = ArrayList<String>(names.size + 2)
        if (id != null && id != 0L) {
            candidates.add(id.toString())
            if (id < 0L) {
                candidates.add(abs(id).toString())
            }
        }
        for (raw in names) {
            val clean = raw?.trim()?.lowercase()
            if (!clean.isNullOrEmpty()) {
                candidates.add(clean)
            }
        }

        for (c in candidates) {
            if (c == q) return 0
        }
        for (c in candidates) {
            if (c.startsWith(q)) return 1
        }
        for (c in candidates) {
            if (c.contains(q)) return 2
        }

        if (!allowPinyin) return null
        val compactAscii = q.filter { it in 'a'..'z' }
        val isPureAsciiPinyin = compactAscii.isNotEmpty() && q.all { it in 'a'..'z' || it.isWhitespace() }
        if (!isPureAsciiPinyin) return null

        for (raw in names) {
            val cleanRaw = raw?.trim()
            if (cleanRaw.isNullOrEmpty()) continue
            val key = ContactAlphabetIndex.computeSortKey(cleanRaw)
            if (key.compactPinyin.contains(compactAscii) || key.initials.contains(compactAscii)) {
                return 3
            }
        }
        return null
    }

    fun matches(
        query: String,
        id: Long? = null,
        vararg names: String?,
        allowPinyin: Boolean = true,
    ): Boolean = matchQuality(query, id, *names, allowPinyin = allowPinyin) != null

    fun matchesGroupMember(
        member: GroupMember,
        query: String,
        remark: String = "",
        allowPinyin: Boolean = true,
    ): Boolean = matchQuality(
        query = query,
        id = member.userId,
        member.displayName,
        member.card,
        member.nickname,
        remark,
        allowPinyin = allowPinyin,
    ) != null

    fun matchesRoom(
        room: Room,
        query: String,
        contact: ContactItem? = null,
        remarkByUserId: Map<Long, String> = emptyMap(),
    ): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        if (
            matchQuality(
                query = q,
                id = room.roomId,
                room.roomName,
                contact?.name,
                contact?.remark,
                contact?.let(BridgeJsonMapper::extractNicknameFromContact),
                allowPinyin = true,
            ) != null
        ) {
            return true
        }
        if (room.lastMessage.content.lowercase().contains(q)) return true
        if (room.lastMessage.username.lowercase().contains(q)) return true
        val lastSenderId = room.lastMessage.userId
        if (lastSenderId != null) {
            val senderRemark = remarkByUserId[lastSenderId]?.takeIf { it.isNotBlank() }
            if (senderRemark != null && matches(q, lastSenderId, senderRemark, allowPinyin = false)) {
                return true
            }
        }
        return false
    }

    fun matchesTarget(
        roomId: Long,
        name: String,
        query: String,
        contact: ContactItem? = null,
    ): Boolean = matchQuality(
        query = query,
        id = roomId,
        name,
        contact?.name,
        contact?.remark,
        contact?.let(BridgeJsonMapper::extractNicknameFromContact),
        allowPinyin = true,
    ) != null

    fun matchesSenderQuery(
        senderId: Long,
        senderName: String,
        query: String,
        remarkByUserId: Map<Long, String> = emptyMap(),
        member: GroupMember? = null,
        allowPinyin: Boolean = false,
    ): Boolean = matchQuality(
        query = query,
        id = senderId.takeIf { it > 0L },
        senderName,
        remarkByUserId[senderId],
        member?.displayName,
        member?.card,
        member?.nickname,
        allowPinyin = allowPinyin,
    ) != null

    fun searchUserCandidates(
        query: String,
        contacts: List<ContactItem>,
        rooms: List<Room> = emptyList(),
        groupMembers: List<GroupMember> = emptyList(),
        limit: Int = 20,
    ): List<UserSearchCandidate> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()

        val byId = LinkedHashMap<Long, UserSearchCandidate>()
        for (contact in contacts) {
            if (contact.isGroup || contact.id <= 0L) continue
            val remark = contact.remark.trim()
            val nick = BridgeJsonMapper.extractNicknameFromContact(contact).trim()
            val display = remark.ifBlank { contact.name.trim() }.ifBlank { contact.id.toString() }
            byId[contact.id] = UserSearchCandidate(
                userId = contact.id,
                displayName = display,
                remark = remark,
                nickname = nick,
            )
        }
        for (room in rooms) {
            if (room.isGroup || room.roomId <= 0L) continue
            if (!byId.containsKey(room.roomId)) {
                byId[room.roomId] = UserSearchCandidate(
                    userId = room.roomId,
                    displayName = room.roomName.trim().ifBlank { room.roomId.toString() },
                )
            }
        }
        for (member in groupMembers) {
            if (member.userId <= 0L) continue
            val existing = byId[member.userId]
            val cleanCard = member.card.trim()
            val cleanNick = member.nickname.trim()
            if (existing != null) {
                val mergedNick = existing.nickname.ifBlank { cleanNick }
                val mergedCard = existing.card.ifBlank { cleanCard }
                val mergedDisplay = existing.remark.ifBlank {
                    mergedCard.ifBlank { existing.displayName.ifBlank { mergedNick } }
                }.ifBlank { member.userId.toString() }
                byId[member.userId] = existing.copy(
                    displayName = mergedDisplay,
                    nickname = mergedNick,
                    card = mergedCard,
                )
            } else {
                byId[member.userId] = UserSearchCandidate(
                    userId = member.userId,
                    displayName = member.displayName,
                    nickname = cleanNick,
                    card = cleanCard,
                )
            }
        }

        return byId.values
            .asSequence()
            .mapNotNull { candidate ->
                val quality = matchQuality(
                    query = q,
                    id = candidate.userId,
                    candidate.displayName,
                    candidate.remark,
                    candidate.nickname,
                    candidate.card,
                    allowPinyin = true,
                ) ?: return@mapNotNull null
                quality to candidate
            }
            .sortedWith(
                compareBy<Pair<Int, UserSearchCandidate>>(
                    { it.first },
                    { if (it.second.remark.isNotBlank()) 0 else 1 },
                    { it.second.displayName.lowercase() },
                    { it.second.userId },
                ),
            )
            .map { it.second }
            .take(limit.coerceAtLeast(1))
            .toList()
    }

    fun resolveExactOrSingleUserId(
        input: String,
        contacts: List<ContactItem>,
        rooms: List<Room> = emptyList(),
        groupMembers: List<GroupMember> = emptyList(),
    ): Long? {
        val clean = input.trim()
        if (clean.isEmpty()) return null
        if (clean.all { it.isDigit() }) {
            return clean.toLongOrNull()?.takeIf { it > 0L }
        }
        val candidates = searchUserCandidates(
            query = clean,
            contacts = contacts,
            rooms = rooms,
            groupMembers = groupMembers,
            limit = 8,
        )
        if (candidates.size == 1) {
            return candidates[0].userId
        }
        val exactMatches = candidates.filter { c ->
            matchQuality(
                query = clean,
                id = c.userId,
                c.displayName,
                c.remark,
                c.nickname,
                c.card,
                allowPinyin = false,
            ) == 0
        }
        return if (exactMatches.size == 1) exactMatches[0].userId else null
    }
}
