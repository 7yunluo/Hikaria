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

    private class PreparedQuery(
        val normalized: String,
        val compactAscii: String?,
        val canMatchId: Boolean,
    ) {
        companion object {
            fun from(raw: String): PreparedQuery {
                val q = raw.trim().lowercase()
                if (q.isEmpty()) return EMPTY
                return PreparedQuery(
                    normalized = q,
                    compactAscii = ContactAlphabetIndex.extractPureAsciiPinyinQuery(q),
                    canMatchId = ContactAlphabetIndex.canMatchNumericId(q),
                )
            }

            val EMPTY = PreparedQuery("", null, false)
        }
    }

    private fun matchTrimmedQuality(raw: String?, normalizedQuery: String): Int {
        if (raw.isNullOrEmpty()) return -1
        var start = 0
        var end = raw.length
        while (start < end && raw[start].isWhitespace()) start++
        while (end > start && raw[end - 1].isWhitespace()) end--
        val len = end - start
        val qLen = normalizedQuery.length
        if (len < qLen) return -1
        if (raw.regionMatches(start, normalizedQuery, 0, qLen, ignoreCase = true)) {
            return if (len == qLen) 0 else 1
        }
        val maxStart = end - qLen
        val q0 = normalizedQuery[0]
        for (i in (start + 1)..maxStart) {
            val ch = raw[i]
            val lowerCh = if (ch in 'A'..'Z') (ch.code + 32).toChar() else ch.lowercaseChar()
            if (lowerCh == q0 && raw.regionMatches(i, normalizedQuery, 0, qLen, ignoreCase = true)) {
                return 2
            }
        }
        return -1
    }

    private fun matchesPinyin(raw: String?, compactAscii: String): Boolean {
        if (raw.isNullOrBlank()) return false
        val key = ContactAlphabetIndex.computeSortKey(raw.trim())
        return key.compactPinyin.contains(compactAscii) || key.initials.contains(compactAscii)
    }

    private fun matchQualityPrepared(
        prepared: PreparedQuery,
        id: Long?,
        names: Array<out String?>,
        allowPinyin: Boolean,
    ): Int? {
        val q = prepared.normalized
        if (q.isEmpty()) return 0

        var best = 4
        if (prepared.canMatchId && id != null && id != 0L) {
            val idStr = id.toString()
            val q1 = matchTrimmedQuality(idStr, q)
            if (q1 == 0) return 0
            if (q1 in 1..2 && q1 < best) best = q1
            if (id < 0L) {
                val absStr = abs(id).toString()
                val q2 = matchTrimmedQuality(absStr, q)
                if (q2 == 0) return 0
                if (q2 in 1..2 && q2 < best) best = q2
            }
        }

        for (i in names.indices) {
            val qual = matchTrimmedQuality(names[i], q)
            if (qual == 0) return 0
            if (qual in 1..2 && qual < best) best = qual
        }
        if (best <= 2) return best

        if (!allowPinyin) return null
        val compactAscii = prepared.compactAscii ?: return null
        for (i in names.indices) {
            if (matchesPinyin(names[i], compactAscii)) {
                return 3
            }
        }
        return null
    }

    private fun matchQualityPrepared4(
        prepared: PreparedQuery,
        id: Long,
        n1: String?,
        n2: String?,
        n3: String?,
        n4: String?,
        allowPinyin: Boolean,
    ): Int? {
        val q = prepared.normalized
        if (q.isEmpty()) return 0

        var best = 4
        if (prepared.canMatchId && id != 0L) {
            val q1 = matchTrimmedQuality(id.toString(), q)
            if (q1 == 0) return 0
            if (q1 in 1..2 && q1 < best) best = q1
            if (id < 0L) {
                val q2 = matchTrimmedQuality(abs(id).toString(), q)
                if (q2 == 0) return 0
                if (q2 in 1..2 && q2 < best) best = q2
            }
        }

        val r1 = matchTrimmedQuality(n1, q)
        if (r1 == 0) return 0
        if (r1 in 1..2 && r1 < best) best = r1

        val r2 = matchTrimmedQuality(n2, q)
        if (r2 == 0) return 0
        if (r2 in 1..2 && r2 < best) best = r2

        val r3 = matchTrimmedQuality(n3, q)
        if (r3 == 0) return 0
        if (r3 in 1..2 && r3 < best) best = r3

        val r4 = matchTrimmedQuality(n4, q)
        if (r4 == 0) return 0
        if (r4 in 1..2 && r4 < best) best = r4

        if (best <= 2) return best
        if (!allowPinyin) return null
        val compactAscii = prepared.compactAscii ?: return null
        if (matchesPinyin(n1, compactAscii) ||
            matchesPinyin(n2, compactAscii) ||
            matchesPinyin(n3, compactAscii) ||
            matchesPinyin(n4, compactAscii)
        ) {
            return 3
        }
        return null
    }

    private fun matchesId(id: Long?, q: String, canMatchId: Boolean): Boolean {
        if (!canMatchId || id == null || id == 0L) return false
        if (id.toString().contains(q)) return true
        return id < 0L && abs(id).toString().contains(q)
    }

    fun matchQuality(
        query: String,
        id: Long? = null,
        vararg names: String?,
        allowPinyin: Boolean = true,
    ): Int? {
        val prepared = PreparedQuery.from(query)
        return matchQualityPrepared(prepared, id, names, allowPinyin)
    }

    fun matches(
        query: String,
        id: Long? = null,
        vararg names: String?,
        allowPinyin: Boolean = true,
    ): Boolean {
        val prepared = PreparedQuery.from(query)
        val q = prepared.normalized
        if (q.isEmpty()) return true
        if (matchesId(id, q, prepared.canMatchId)) return true
        for (i in names.indices) {
            if (matchTrimmedQuality(names[i], q) >= 0) return true
        }
        if (!allowPinyin) return false
        val compactAscii = prepared.compactAscii ?: return false
        for (i in names.indices) {
            if (matchesPinyin(names[i], compactAscii)) return true
        }
        return false
    }

    fun matchesGroupMember(
        member: GroupMember,
        query: String,
        remark: String = "",
        allowPinyin: Boolean = true,
    ): Boolean {
        val prepared = PreparedQuery.from(query)
        val q = prepared.normalized
        if (q.isEmpty()) return true
        if (matchesId(member.userId, q, prepared.canMatchId)) return true
        val displayName = member.displayName
        if (matchTrimmedQuality(displayName, q) >= 0 ||
            matchTrimmedQuality(member.card, q) >= 0 ||
            matchTrimmedQuality(member.nickname, q) >= 0 ||
            matchTrimmedQuality(remark, q) >= 0
        ) {
            return true
        }
        if (!allowPinyin) return false
        val compactAscii = prepared.compactAscii ?: return false
        return matchesPinyin(displayName, compactAscii) ||
            (member.card != displayName && matchesPinyin(member.card, compactAscii)) ||
            (member.nickname != displayName && matchesPinyin(member.nickname, compactAscii)) ||
            matchesPinyin(remark, compactAscii)
    }

    fun matchesRoom(
        room: Room,
        query: String,
        contact: ContactItem? = null,
        remarkByUserId: Map<Long, String> = emptyMap(),
    ): Boolean {
        val prepared = PreparedQuery.from(query)
        val q = prepared.normalized
        if (q.isEmpty()) return true
        if (matchesId(room.roomId, q, prepared.canMatchId)) return true
        if (matchTrimmedQuality(room.roomName, q) >= 0) return true
        if (contact != null) {
            if (matchTrimmedQuality(contact.name, q) >= 0 || matchTrimmedQuality(contact.remark, q) >= 0) {
                return true
            }
        }
        if (room.lastMessage.content.contains(q, ignoreCase = true)) return true
        if (room.lastMessage.username.contains(q, ignoreCase = true)) return true
        val contactNick = contact?.let(BridgeJsonMapper::extractNicknameFromContact)
        if (matchTrimmedQuality(contactNick, q) >= 0) return true
        val lastSenderId = room.lastMessage.userId
        if (lastSenderId != null) {
            val senderRemark = remarkByUserId[lastSenderId]?.takeIf { it.isNotBlank() }
            if (senderRemark != null &&
                (matchesId(lastSenderId, q, prepared.canMatchId) || matchTrimmedQuality(senderRemark, q) >= 0)
            ) {
                return true
            }
        }
        val compactAscii = prepared.compactAscii ?: return false
        return matchesPinyin(room.roomName, compactAscii) ||
            matchesPinyin(contact?.name, compactAscii) ||
            matchesPinyin(contact?.remark, compactAscii) ||
            matchesPinyin(contactNick, compactAscii)
    }

    fun matchesTarget(
        roomId: Long,
        name: String,
        query: String,
        contact: ContactItem? = null,
    ): Boolean {
        val prepared = PreparedQuery.from(query)
        val q = prepared.normalized
        if (q.isEmpty()) return true
        if (matchesId(roomId, q, prepared.canMatchId)) return true
        if (matchTrimmedQuality(name, q) >= 0) return true
        if (contact != null) {
            if (matchTrimmedQuality(contact.name, q) >= 0 || matchTrimmedQuality(contact.remark, q) >= 0) {
                return true
            }
        }
        val contactNick = contact?.let(BridgeJsonMapper::extractNicknameFromContact)
        if (matchTrimmedQuality(contactNick, q) >= 0) return true
        val compactAscii = prepared.compactAscii ?: return false
        return matchesPinyin(name, compactAscii) ||
            matchesPinyin(contact?.name, compactAscii) ||
            matchesPinyin(contact?.remark, compactAscii) ||
            matchesPinyin(contactNick, compactAscii)
    }

    fun matchesSenderQuery(
        senderId: Long,
        senderName: String,
        query: String,
        remarkByUserId: Map<Long, String> = emptyMap(),
        member: GroupMember? = null,
        allowPinyin: Boolean = false,
    ): Boolean {
        val prepared = PreparedQuery.from(query)
        val q = prepared.normalized
        if (q.isEmpty()) return true
        if (senderId > 0L && matchesId(senderId, q, prepared.canMatchId)) return true
        val remark = remarkByUserId[senderId]
        val memberDisplay = member?.displayName
        if (matchTrimmedQuality(senderName, q) >= 0 ||
            matchTrimmedQuality(remark, q) >= 0 ||
            matchTrimmedQuality(memberDisplay, q) >= 0 ||
            matchTrimmedQuality(member?.card, q) >= 0 ||
            matchTrimmedQuality(member?.nickname, q) >= 0
        ) {
            return true
        }
        if (!allowPinyin) return false
        val compactAscii = prepared.compactAscii ?: return false
        return matchesPinyin(senderName, compactAscii) ||
            matchesPinyin(remark, compactAscii) ||
            matchesPinyin(memberDisplay, compactAscii) ||
            matchesPinyin(member?.card, compactAscii) ||
            matchesPinyin(member?.nickname, compactAscii)
    }

    private class ScoredCandidate(
        val quality: Int,
        val candidate: UserSearchCandidate,
    )

    private val SCORED_CANDIDATE_ORDER = Comparator<ScoredCandidate> { a, b ->
        val qualCmp = a.quality.compareTo(b.quality)
        if (qualCmp != 0) return@Comparator qualCmp
        val aHasRemark = if (a.candidate.remark.isNotBlank()) 0 else 1
        val bHasRemark = if (b.candidate.remark.isNotBlank()) 0 else 1
        val remarkCmp = aHasRemark.compareTo(bHasRemark)
        if (remarkCmp != 0) return@Comparator remarkCmp
        val nameCmp = ContactAlphabetIndex.compareLowercase(a.candidate.displayName, b.candidate.displayName)
        if (nameCmp != 0) return@Comparator nameCmp
        a.candidate.userId.compareTo(b.candidate.userId)
    }

    fun searchUserCandidates(
        query: String,
        contacts: List<ContactItem>,
        rooms: List<Room> = emptyList(),
        groupMembers: List<GroupMember> = emptyList(),
        limit: Int = 20,
    ): List<UserSearchCandidate> {
        val prepared = PreparedQuery.from(query)
        if (prepared.normalized.isEmpty()) return emptyList()

        // Pass 1: Pre-filter raw records before allocating any UserSearchCandidate objects or
        // building a full-directory LinkedHashMap. Because every merged candidate field comes
        // from one of these raw records, collecting matching user IDs first preserves exact
        // cross-source merge semantics with near-zero allocation on non-matching entries.
        var matchedIds: HashSet<Long>? = null
        fun markMatched(id: Long) {
            val set = matchedIds ?: HashSet<Long>(32).also { matchedIds = it }
            set.add(id)
        }

        for (i in contacts.indices) {
            val contact = contacts[i]
            if (contact.isGroup || contact.id <= 0L) continue
            if (matchedIds?.contains(contact.id) == true) continue
            val directHit = matchQualityPrepared4(
                prepared = prepared,
                id = contact.id,
                n1 = contact.remark,
                n2 = contact.name,
                n3 = null,
                n4 = null,
                allowPinyin = true,
            ) != null
            if (directHit) {
                markMatched(contact.id)
            } else if (contact.signature.isNotEmpty()) {
                val nick = BridgeJsonMapper.extractNicknameFromContact(contact)
                if (nick.isNotEmpty() && matchQualityPrepared4(
                        prepared = prepared,
                        id = 0L,
                        n1 = nick,
                        n2 = null,
                        n3 = null,
                        n4 = null,
                        allowPinyin = true,
                    ) != null
                ) {
                    markMatched(contact.id)
                }
            }
        }
        for (i in rooms.indices) {
            val room = rooms[i]
            if (room.isGroup || room.roomId <= 0L) continue
            if (matchedIds?.contains(room.roomId) == true) continue
            if (matchQualityPrepared4(
                    prepared = prepared,
                    id = room.roomId,
                    n1 = room.roomName,
                    n2 = null,
                    n3 = null,
                    n4 = null,
                    allowPinyin = true,
                ) != null
            ) {
                markMatched(room.roomId)
            }
        }
        for (i in groupMembers.indices) {
            val member = groupMembers[i]
            if (member.userId <= 0L) continue
            if (matchedIds?.contains(member.userId) == true) continue
            if (matchQualityPrepared4(
                    prepared = prepared,
                    id = member.userId,
                    n1 = member.displayName,
                    n2 = member.card,
                    n3 = member.nickname,
                    n4 = null,
                    allowPinyin = true,
                ) != null
            ) {
                markMatched(member.userId)
            }
        }

        val hits = matchedIds ?: return emptyList()

        // Pass 2: Materialize and merge UserSearchCandidate ONLY for matched user IDs.
        val byId = LinkedHashMap<Long, UserSearchCandidate>(hits.size * 2)
        for (i in contacts.indices) {
            val contact = contacts[i]
            if (contact.isGroup || contact.id <= 0L || contact.id !in hits) continue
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
        for (i in rooms.indices) {
            val room = rooms[i]
            if (room.isGroup || room.roomId <= 0L || room.roomId !in hits) continue
            if (!byId.containsKey(room.roomId)) {
                byId[room.roomId] = UserSearchCandidate(
                    userId = room.roomId,
                    displayName = room.roomName.trim().ifBlank { room.roomId.toString() },
                )
            }
        }
        for (i in groupMembers.indices) {
            val member = groupMembers[i]
            if (member.userId <= 0L || member.userId !in hits) continue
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

        val scored = ArrayList<ScoredCandidate>(byId.size)
        for (candidate in byId.values) {
            val quality = matchQualityPrepared4(
                prepared = prepared,
                id = candidate.userId,
                n1 = candidate.displayName,
                n2 = candidate.remark,
                n3 = candidate.nickname,
                n4 = candidate.card,
                allowPinyin = true,
            ) ?: continue
            scored.add(ScoredCandidate(quality, candidate))
        }
        if (scored.isEmpty()) return emptyList()
        if (scored.size > 1) {
            scored.sortWith(SCORED_CANDIDATE_ORDER)
        }
        val outCount = minOf(scored.size, limit.coerceAtLeast(1))
        val out = ArrayList<UserSearchCandidate>(outCount)
        for (i in 0 until outCount) {
            out.add(scored[i].candidate)
        }
        return out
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
        val prepared = PreparedQuery.from(clean)
        var exactUserId: Long? = null
        var exactCount = 0
        for (i in candidates.indices) {
            val c = candidates[i]
            val q = matchQualityPrepared4(
                prepared = prepared,
                id = c.userId,
                n1 = c.displayName,
                n2 = c.remark,
                n3 = c.nickname,
                n4 = c.card,
                allowPinyin = false,
            )
            if (q == 0) {
                exactUserId = c.userId
                exactCount++
                if (exactCount > 1) return null
            }
        }
        return if (exactCount == 1) exactUserId else null
    }
}
