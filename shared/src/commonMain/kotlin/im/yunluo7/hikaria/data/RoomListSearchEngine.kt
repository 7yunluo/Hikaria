// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import kotlin.math.abs

/**
 * A matched contact (private chat) or group entry for the chat-list search bar.
 */
@Immutable
data class RoomListSearchEntry(
    val id: Long,
    val isGroup: Boolean,
    val displayName: String,
    val subtitle: String,
    val online: Boolean? = null,
    val unreadCount: Int = 0,
    val memberCount: Int = 0,
    val room: Room? = null,
    val contact: ContactItem? = null,
) {
    val key: String
        get() = if (isGroup) "search_group_$id" else "search_contact_$id"
}

/**
 * Grouped chat-list search results ordered as: contacts first, then groups
 * (message history is rendered after groups by the caller).
 */
@Immutable
data class RoomListSearchResults(
    val contacts: List<RoomListSearchEntry>,
    val groups: List<RoomListSearchEntry>,
) {
    val isEmpty: Boolean get() = contacts.isEmpty() && groups.isEmpty()
    val totalCount: Int get() = contacts.size + groups.size

    companion object {
        val EMPTY = RoomListSearchResults(
            contacts = emptyList(),
            groups = emptyList(),
        )
    }
}

/**
 * Exact or capped per-room message match summary (from SQL GROUP BY or background room-count scan).
 */
@Immutable
data class RoomMessageCountSummary(
    val roomId: Long,
    val totalCount: Int,
    val latestTime: Long,
    val latestMessage: Message? = null,
    val isExact: Boolean = true,
)

/**
 * Aggregated chat-history search hit for a single conversation (room), shown as a single
 * drill-down entry under the chat history section before opening the room detail view.
 */
@Immutable
data class RoomMessageSearchGroup(
    val roomId: Long,
    val roomName: String,
    val isGroup: Boolean,
    val messages: List<Message>,
    val latestMessage: Message?,
    val latestTime: Long,
    val totalCount: Int = messages.size,
    val isCountExact: Boolean = true,
) {
    val matchCount: Int get() = maxOf(totalCount, messages.size)
    val key: String get() = "search_msg_group_$roomId"

    fun formatSummaryText(): String = if (isCountExact) {
        "找到 $matchCount 条相关聊天记录"
    } else {
        "找到 $matchCount+ 条相关聊天记录"
    }

    fun formatDetailCountText(): String = if (isCountExact) {
        "共 $matchCount 条相关聊天记录"
    } else {
        "已找到 $matchCount+ 条相关聊天记录"
    }
}

/**
 * Snapshot returned when opening or resolving the secondary room chat-history search dialog.
 */
@Immutable
data class RoomSearchDetailSnapshot(
    val messages: List<Message>,
    val totalCount: Int,
    val isCountExact: Boolean,
    val hasMoreRemote: Boolean,
    val fetchedOffset: Int,
    val lastFetchedMessage: Message? = null,
)

/**
 * Shared fuzzy search engine for the chat-list search box across Android and Desktop.
 *
 * Matches contacts and groups (from both recent conversations and the full contact directory)
 * using the same fuzzy matching rules as the contacts list: remark, display name, original
 * nickname / original group name, QQ / group number, full pinyin, pinyin initials, and
 * space-separated multi-token queries.
 */
object RoomListSearchEngine {

    private const val NICKNAME_PREFIX = "昵称: "
    private const val GROUP_NAME_PREFIX = "群名: "

    private class PreparedToken(
        val normalized: String,
        val compactAscii: String?,
        val canMatchId: Boolean,
    ) {
        companion object {
            fun from(raw: String): PreparedToken {
                val q = raw.trim().lowercase()
                if (q.isEmpty()) return EMPTY
                return PreparedToken(
                    normalized = q,
                    compactAscii = ContactAlphabetIndex.extractPureAsciiPinyinQuery(q),
                    canMatchId = ContactAlphabetIndex.canMatchNumericId(q),
                )
            }

            val EMPTY = PreparedToken("", null, false)
        }
    }

    private class ScoredEntry(
        val quality: Int,
        val entry: RoomListSearchEntry,
        val sortKey: ContactAlphabetIndex.SortKey,
    )

    private val SCORED_ENTRY_COMPARATOR = Comparator<ScoredEntry> { a, b ->
        val qualCmp = a.quality.compareTo(b.quality)
        if (qualCmp != 0) return@Comparator qualCmp

        val aRoom = a.entry.room
        val bRoom = b.entry.room
        val aHasRoom = if (aRoom != null) 0 else 1
        val bHasRoom = if (bRoom != null) 0 else 1
        val roomCmp = aHasRoom.compareTo(bHasRoom)
        if (roomCmp != 0) return@Comparator roomCmp

        if (aRoom != null && bRoom != null) {
            val pinCmp = bRoom.isPinned.compareTo(aRoom.isPinned)
            if (pinCmp != 0) return@Comparator pinCmp
            val utimeCmp = bRoom.utime.compareTo(aRoom.utime)
            if (utimeCmp != 0) return@Comparator utimeCmp
        }

        val rankCmp = a.sortKey.letterRank.compareTo(b.sortKey.letterRank)
        if (rankCmp != 0) return@Comparator rankCmp
        val primaryCmp = a.sortKey.primaryKey.compareTo(b.sortKey.primaryKey)
        if (primaryCmp != 0) return@Comparator primaryCmp
        val lowerCmp = ContactAlphabetIndex.compareLowercase(a.entry.displayName, b.entry.displayName)
        if (lowerCmp != 0) return@Comparator lowerCmp
        val absIdCmp = abs(a.entry.id).compareTo(abs(b.entry.id))
        if (absIdCmp != 0) return@Comparator absIdCmp
        a.entry.id.compareTo(b.entry.id)
    }

    fun search(
        query: String,
        rooms: List<Room>,
        contacts: List<ContactItem>,
    ): RoomListSearchResults {
        val fullToken = PreparedToken.from(query)
        if (fullToken.normalized.isEmpty()) return RoomListSearchResults.EMPTY
        if (rooms.isEmpty() && contacts.isEmpty()) return RoomListSearchResults.EMPTY

        val splitTokens = extractExtraTokens(fullToken.normalized)

        val roomsById = if (rooms.isNotEmpty()) {
            LinkedHashMap<Long, Room>(rooms.size).also { map ->
                for (i in rooms.indices) {
                    val room = rooms[i]
                    if (room.roomId != 0L) {
                        map[room.roomId] = room
                    }
                }
            }
        } else {
            emptyMap()
        }
        val contactsById = if (contacts.isNotEmpty()) {
            LinkedHashMap<Long, ContactItem>(contacts.size).also { map ->
                for (i in contacts.indices) {
                    val contact = contacts[i]
                    if (contact.id != 0L) {
                        map[contact.id] = contact
                    }
                }
            }
        } else {
            emptyMap()
        }
        if (roomsById.isEmpty() && contactsById.isEmpty()) return RoomListSearchResults.EMPTY

        val matchedContacts = ArrayList<ScoredEntry>()
        val matchedGroups = ArrayList<ScoredEntry>()

        fun evaluateCandidate(id: Long, room: Room?, contact: ContactItem?) {
            val isGroup = room?.isGroup ?: contact?.isGroup ?: (id < 0L)

            val roomName = room?.roomName?.trim().orEmpty()
            val contactName = contact?.name?.trim().orEmpty()
            val remark = contact?.remark?.trim().orEmpty()
            val contactSignature = contact?.signature
            val originalAlias = if (contact != null && !contactSignature.isNullOrEmpty()) {
                if (isGroup) {
                    BridgeJsonMapper.extractOriginalGroupNameFromContact(contact).trim()
                } else {
                    BridgeJsonMapper.extractNicknameFromContact(contact).trim()
                }
            } else {
                ""
            }
            val extraSignature = if (!contactSignature.isNullOrEmpty()) {
                contactSignature.trim()
                    .takeUnless { it.startsWith(NICKNAME_PREFIX) || it.startsWith(GROUP_NAME_PREFIX) }
                    .orEmpty()
            } else {
                ""
            }

            val quality = evaluateMatchQuality(
                fullToken = fullToken,
                splitTokens = splitTokens,
                id = id,
                n1 = remark,
                n2 = roomName,
                n3 = contactName,
                n4 = originalAlias,
                n5 = extraSignature,
            ) ?: return

            val rawId = abs(id)
            val displayName = remark.ifBlank { roomName }
                .ifBlank { contactName }
                .ifBlank { originalAlias }
                .ifBlank { rawId.toString() }

            val memberCount = if (isGroup) {
                contact?.memberCount?.takeIf { it > 0 } ?: room?.memberCount ?: 0
            } else {
                0
            }

            val subtitle = buildSubtitle(
                isGroup = isGroup,
                rawId = rawId,
                displayName = displayName,
                remark = remark,
                roomName = roomName,
                contactName = contactName,
                originalAlias = originalAlias,
                extraSignature = extraSignature,
                memberCount = memberCount,
            )

            val entry = RoomListSearchEntry(
                id = id,
                isGroup = isGroup,
                displayName = displayName,
                subtitle = subtitle,
                online = if (!isGroup) (contact?.online ?: room?.online) else null,
                unreadCount = room?.unreadCount ?: 0,
                memberCount = memberCount,
                room = room,
                contact = contact,
            )
            val scored = ScoredEntry(
                quality = quality,
                entry = entry,
                sortKey = ContactAlphabetIndex.computeSortKey(displayName),
            )
            if (isGroup) {
                matchedGroups.add(scored)
            } else {
                matchedContacts.add(scored)
            }
        }

        for ((id, room) in roomsById) {
            evaluateCandidate(id, room, contactsById[id])
        }
        for ((id, contact) in contactsById) {
            if (!roomsById.containsKey(id)) {
                evaluateCandidate(id, null, contact)
            }
        }

        if (matchedContacts.isEmpty() && matchedGroups.isEmpty()) {
            return RoomListSearchResults.EMPTY
        }

        if (matchedContacts.size > 1) {
            matchedContacts.sortWith(SCORED_ENTRY_COMPARATOR)
        }
        if (matchedGroups.size > 1) {
            matchedGroups.sortWith(SCORED_ENTRY_COMPARATOR)
        }

        return RoomListSearchResults(
            contacts = if (matchedContacts.isEmpty()) emptyList() else matchedContacts.map { it.entry },
            groups = if (matchedGroups.isEmpty()) emptyList() else matchedGroups.map { it.entry },
        )
    }

    /**
     * Groups matched chat-history messages by conversation ([Message.roomId]), ordered by the
     * most recent matching message in each conversation.
     *
     * When [roomCountOverrides] contains a room (from local SQL `GROUP BY` or room-scoped scan),
     * its count/exactness takes precedence over the partial global page count. Otherwise, counts
     * are marked exact only when [globalExhausted] is `true`.
     */
    fun groupMessagesByRoom(
        messages: List<Message>,
        rooms: List<Room>,
        contacts: List<ContactItem>,
        roomCountOverrides: Map<Long, RoomMessageCountSummary> = emptyMap(),
        globalExhausted: Boolean = true,
    ): List<RoomMessageSearchGroup> {
        if (messages.isEmpty() && roomCountOverrides.isEmpty()) return emptyList()

        val groupedMessages = LinkedHashMap<Long, ArrayList<Message>>()
        val seenMessageIds = HashSet<Pair<Long, String>>(messages.size)
        for (i in messages.indices) {
            val msg = messages[i]
            if (msg.id.isNotBlank() && !seenMessageIds.add(msg.roomId to msg.id)) {
                continue
            }
            val bucket = groupedMessages.getOrPut(msg.roomId) { ArrayList() }
            bucket.add(msg)
        }

        val allRoomIds = LinkedHashSet<Long>(groupedMessages.size + roomCountOverrides.size)
        for (id in groupedMessages.keys) allRoomIds.add(id)
        for (id in roomCountOverrides.keys) allRoomIds.add(id)
        if (allRoomIds.isEmpty()) return emptyList()

        // Index only rooms/contacts actually referenced by matched message groups.
        val roomsById = HashMap<Long, Room>(allRoomIds.size * 2)
        for (i in rooms.indices) {
            val room = rooms[i]
            if (room.roomId != 0L && room.roomId in allRoomIds) {
                roomsById[room.roomId] = room
            }
        }
        val contactsById = HashMap<Long, ContactItem>(allRoomIds.size * 2)
        for (i in contacts.indices) {
            val contact = contacts[i]
            if (contact.id != 0L && contact.id in allRoomIds) {
                contactsById[contact.id] = contact
            }
        }

        val groups = ArrayList<RoomMessageSearchGroup>(allRoomIds.size)
        for (roomId in allRoomIds) {
            val list = groupedMessages[roomId].orEmpty()
            val override = roomCountOverrides[roomId]
            if (list.isEmpty() && (override == null || override.totalCount <= 0)) continue

            val sortedMessages = if (list.size > 1) {
                list.sortedWith(compareByDescending<Message> { it.time })
            } else {
                list
            }
            val latest = sortedMessages.firstOrNull() ?: override?.latestMessage
            val latestTime = maxOf(
                sortedMessages.firstOrNull()?.time ?: 0L,
                override?.latestTime ?: 0L,
            )
            val totalCount = maxOf(override?.totalCount ?: 0, sortedMessages.size)
            val isCountExact = when {
                override != null -> override.isExact
                globalExhausted -> true
                else -> false
            }

            val room = roomsById[roomId]
            val contact = contactsById[roomId]
            val isGroup = room?.isGroup ?: contact?.isGroup ?: (roomId < 0L)
            val msgRoomName = sortedMessages.firstNotNullOfOrNull { m ->
                m.roomName?.trim()?.takeIf { it.isNotEmpty() }
            } ?: override?.latestMessage?.roomName?.trim()?.takeIf { it.isNotEmpty() }
            val resolvedName = contact?.remark?.trim()?.ifBlank { null }
                ?: room?.roomName?.trim()?.ifBlank { null }
                ?: contact?.name?.trim()?.ifBlank { null }
                ?: msgRoomName
                ?: when {
                    roomId == 0L -> "未知会话"
                    roomId < 0L -> "群聊 ${abs(roomId)}"
                    else -> "QQ $roomId"
                }
            groups.add(
                RoomMessageSearchGroup(
                    roomId = roomId,
                    roomName = resolvedName,
                    isGroup = isGroup,
                    messages = sortedMessages,
                    latestMessage = latest,
                    latestTime = latestTime,
                    totalCount = totalCount,
                    isCountExact = isCountExact,
                ),
            )
        }

        if (groups.size > 1) {
            groups.sortWith(
                compareByDescending<RoomMessageSearchGroup> { it.latestTime }
                    .thenByDescending { it.matchCount }
                    .thenBy { abs(it.roomId) }
                    .thenBy { it.roomId },
            )
        }
        return groups
    }

    /**
     * Merges room-scoped message search pages, deduplicating by (roomId, id) when id is non-blank
     * and keeping newest messages first.
     */
    fun mergeRoomMessages(
        primary: List<Message>,
        secondary: List<Message>,
    ): List<Message> {
        if (primary.isEmpty() && secondary.isEmpty()) return emptyList()
        val seen = HashSet<Pair<Long, String>>(primary.size + secondary.size)
        val merged = ArrayList<Message>(primary.size + secondary.size)
        for (i in primary.indices) {
            val msg = primary[i]
            if (msg.id.isBlank() || seen.add(msg.roomId to msg.id)) {
                merged.add(msg)
            }
        }
        for (i in secondary.indices) {
            val msg = secondary[i]
            if (msg.id.isBlank() || seen.add(msg.roomId to msg.id)) {
                merged.add(msg)
            }
        }
        if (merged.size > 1) {
            merged.sortWith(compareByDescending<Message> { it.time })
        }
        return merged
    }

    private fun extractExtraTokens(normalized: String): List<PreparedToken> {
        var hasSpace = false
        for (i in normalized.indices) {
            if (normalized[i].isWhitespace()) {
                hasSpace = true
                break
            }
        }
        if (!hasSpace) return emptyList()
        val parts = normalized.split(' ', '\t', '\u3000').filter { it.isNotBlank() }
        if (parts.size < 2) return emptyList()
        return parts.map { PreparedToken.from(it) }.filter { it.normalized.isNotEmpty() }
    }

    private fun evaluateMatchQuality(
        fullToken: PreparedToken,
        splitTokens: List<PreparedToken>,
        id: Long,
        n1: String,
        n2: String,
        n3: String,
        n4: String,
        n5: String,
    ): Int? {
        val direct = matchTokenQuality(fullToken, id, n1, n2, n3, n4, n5)
        if (direct != null) return direct
        if (splitTokens.size < 2) return null
        for (i in splitTokens.indices) {
            if (matchTokenQuality(splitTokens[i], id, n1, n2, n3, n4, n5) == null) {
                return null
            }
        }
        return 4
    }

    private fun matchTokenQuality(
        token: PreparedToken,
        id: Long,
        n1: String,
        n2: String,
        n3: String,
        n4: String,
        n5: String,
    ): Int? {
        val q = token.normalized
        if (q.isEmpty()) return 0

        var best = 4
        if (token.canMatchId && id != 0L) {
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

        val r5 = matchTrimmedQuality(n5, q)
        if (r5 == 0) return 0
        if (r5 in 1..2 && r5 < best) best = r5

        if (best <= 2) return best

        val compactAscii = token.compactAscii ?: return null
        if (matchesPinyin(n1, compactAscii) ||
            (n2 != n1 && matchesPinyin(n2, compactAscii)) ||
            (n3 != n1 && n3 != n2 && matchesPinyin(n3, compactAscii)) ||
            (n4 != n1 && n4 != n2 && n4 != n3 && matchesPinyin(n4, compactAscii)) ||
            (n5.isNotEmpty() && matchesPinyin(n5, compactAscii))
        ) {
            return 3
        }
        return null
    }

    private fun matchTrimmedQuality(raw: String, normalizedQuery: String): Int {
        if (raw.isEmpty()) return -1
        val len = raw.length
        val qLen = normalizedQuery.length
        if (len < qLen) return -1
        if (raw.regionMatches(0, normalizedQuery, 0, qLen, ignoreCase = true)) {
            return if (len == qLen) 0 else 1
        }
        val maxStart = len - qLen
        val q0 = normalizedQuery[0]
        for (i in 1..maxStart) {
            val ch = raw[i]
            val lowerCh = if (ch in 'A'..'Z') (ch.code + 32).toChar() else ch.lowercaseChar()
            if (lowerCh == q0 && raw.regionMatches(i, normalizedQuery, 0, qLen, ignoreCase = true)) {
                return 2
            }
        }
        return -1
    }

    private fun matchesPinyin(raw: String, compactAscii: String): Boolean {
        if (raw.isEmpty()) return false
        val key = ContactAlphabetIndex.computeSortKey(raw)
        return key.compactPinyin.contains(compactAscii) || key.initials.contains(compactAscii)
    }

    private fun buildSubtitle(
        isGroup: Boolean,
        rawId: Long,
        displayName: String,
        remark: String,
        roomName: String,
        contactName: String,
        originalAlias: String,
        extraSignature: String,
        memberCount: Int,
    ): String {
        val parts = ArrayList<String>(4)
        if (isGroup) {
            if (remark.isNotEmpty() && remark != displayName) {
                parts.add("群备注: $remark")
            }
            if (originalAlias.isNotEmpty() && originalAlias != displayName && originalAlias != remark) {
                parts.add("群名: $originalAlias")
            }
            if (roomName.isNotEmpty() &&
                roomName != displayName &&
                roomName != remark &&
                roomName != originalAlias
            ) {
                parts.add(roomName)
            }
            if (contactName.isNotEmpty() &&
                contactName != displayName &&
                contactName != remark &&
                contactName != originalAlias &&
                contactName != roomName
            ) {
                parts.add(contactName)
            }
            parts.add("群 $rawId")
            if (memberCount > 0) {
                parts.add("$memberCount 人")
            }
        } else {
            if (remark.isNotEmpty() && remark != displayName) {
                parts.add("备注: $remark")
            }
            if (originalAlias.isNotEmpty() && originalAlias != displayName && originalAlias != remark) {
                parts.add("昵称: $originalAlias")
            }
            if (roomName.isNotEmpty() &&
                roomName != displayName &&
                roomName != remark &&
                roomName != originalAlias
            ) {
                parts.add(roomName)
            }
            parts.add("QQ $rawId")
            if (extraSignature.isNotEmpty()) {
                parts.add(extraSignature)
            }
        }
        return parts.joinToString(" · ")
    }
}
