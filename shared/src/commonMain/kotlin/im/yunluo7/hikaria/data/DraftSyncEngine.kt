// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.MessageFormatter
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class DraftReplyRef(
    val messageId: String,
    val content: String = "",
    val senderId: Long = 0L,
    val username: String = "",
) {
    fun toPlaceholderMessage(roomId: Long): Message = Message(
        id = messageId,
        roomId = roomId,
        senderId = senderId,
        username = username,
        content = content,
        timestamp = "",
        time = 0L,
    )

    companion object {
        fun fromMessage(message: Message): DraftReplyRef = DraftReplyRef(
            messageId = message.id,
            content = if (message.deleted) "" else message.content,
            senderId = message.senderId,
            username = message.username,
        )
    }
}

@Immutable
data class ChatDraft(
    val roomId: Long,
    val text: String = "",
    val replyTo: DraftReplyRef? = null,
    val atMentions: List<AtMention> = emptyList(),
    val updatedAt: Long = 0L,
    val deleted: Boolean = false,
) {
    val isEmpty: Boolean
        get() = deleted || (text.isEmpty() && replyTo == null)
}

@Immutable
data class LocalDraftRecord(
    val roomId: Long,
    val text: String = "",
    val replyTo: DraftReplyRef? = null,
    val atMentions: List<AtMention> = emptyList(),
    val updatedAt: Long = 0L,
    val deleted: Boolean = false,
    val dirty: Boolean = false,
    val syncedBridgeKey: String = "",
) {
    val isActive: Boolean
        get() = !deleted && (text.isNotEmpty() || replyTo != null)

    fun toChatDraft(): ChatDraft {
        val active = isActive
        return ChatDraft(
            roomId = roomId,
            text = if (active) text else "",
            replyTo = if (active) replyTo else null,
            atMentions = if (active) atMentions else emptyList(),
            updatedAt = updatedAt,
            deleted = !active,
        )
    }

    fun hasSameContentAs(other: ChatDraft): Boolean {
        val selfDeleted = !isActive
        val otherDeleted = other.isEmpty
        if (selfDeleted != otherDeleted) return false
        if (selfDeleted) return true
        return text == other.text &&
            replyTo == other.replyTo &&
            atMentions == other.atMentions
    }

    fun hasSameContentAs(other: LocalDraftRecord): Boolean {
        if (isActive != other.isActive) return false
        if (!isActive) return true
        return text == other.text &&
            replyTo == other.replyTo &&
            atMentions == other.atMentions
    }
}

@Immutable
data class DraftSyncSnapshot(
    val revision: Long,
    val serverTime: Long,
    val drafts: List<ChatDraft>,
)

@Immutable
data class DraftSyncSetResult(
    val applied: Boolean,
    val revision: Long,
    val record: ChatDraft,
)

@Immutable
data class DraftSyncUpdateEvent(
    val revision: Long,
    val record: ChatDraft? = null,
    val clearedAll: Boolean = false,
    val updatedAt: Long = 0L,
)

@Immutable
data class DraftSyncPlan(
    val applyLocal: Map<Long, LocalDraftRecord>,
    val removeLocalRoomIds: Set<Long>,
    val uploadToRemote: List<ChatDraft>,
)

interface DraftSyncTransport {
    suspend fun fetchAllDrafts(): Result<DraftSyncSnapshot>
    suspend fun pushDraft(draft: ChatDraft, force: Boolean): Result<DraftSyncSetResult>
    suspend fun clearAllDrafts(): Result<Long>
}

const val DRAFT_SYNC_DEBOUNCE_MS: Long = 800L
private const val LOCAL_DRAFT_TOMBSTONE_TTL_MS: Long = 30L * 24L * 60L * 60L * 1000L

object ChatDraftCodec {
    fun normalizeMentions(text: String, mentions: List<AtMention>): List<AtMention> {
        if (text.isEmpty() || mentions.isEmpty()) return emptyList()
        val out = ArrayList<AtMention>(mentions.size)
        val seen = HashSet<String>(mentions.size)
        for (mention in mentions) {
            if (mention.text.isEmpty() || !text.contains(mention.text)) continue
            if (!mention.isAll && (mention.userId == null || mention.userId <= 0L)) continue
            val key = "${if (mention.isAll) "all" else mention.userId}:${mention.text}"
            if (seen.add(key)) {
                out.add(
                    if (mention.isAll) {
                        AtMention(userId = null, text = mention.text, isAll = true)
                    } else {
                        AtMention(userId = mention.userId, text = mention.text, isAll = false)
                    },
                )
            }
        }
        return out
    }

    fun migrateLegacyDrafts(legacy: Map<Long, String>): Map<Long, LocalDraftRecord> {
        if (legacy.isEmpty()) return emptyMap()
        val out = LinkedHashMap<Long, LocalDraftRecord>(legacy.size)
        for ((roomId, text) in legacy) {
            if (roomId == 0L || text.isEmpty()) continue
            out[roomId] = LocalDraftRecord(
                roomId = roomId,
                text = text,
                updatedAt = 0L,
                deleted = false,
                dirty = false,
                syncedBridgeKey = "",
            )
        }
        return out
    }

    fun toPlainDraftTextMap(records: Map<Long, LocalDraftRecord>): Map<Long, String> {
        if (records.isEmpty()) return emptyMap()
        val out = LinkedHashMap<Long, String>()
        for ((roomId, record) in records) {
            if (!record.deleted && record.text.isNotEmpty()) {
                out[roomId] = record.text
            }
        }
        return out
    }

    fun encodeLocalRecords(
        records: Map<Long, LocalDraftRecord>,
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val arr = JSONArray()
        for ((roomId, rec) in records) {
            if (roomId == 0L) continue
            if (!rec.isActive && !rec.dirty) continue
            if (!rec.isActive && rec.updatedAt > 0L && nowMs - rec.updatedAt > LOCAL_DRAFT_TOMBSTONE_TTL_MS) continue
            arr.put(
                JSONObject().apply {
                    put("roomId", roomId)
                    put("text", if (rec.isActive) rec.text else "")
                    if (rec.isActive && rec.replyTo != null) {
                        put("replyTo", encodeReplyRef(rec.replyTo))
                    }
                    if (rec.isActive && rec.atMentions.isNotEmpty()) {
                        put("atMentions", encodeMentions(rec.atMentions))
                    }
                    put("updatedAt", rec.updatedAt)
                    put("deleted", !rec.isActive)
                    put("dirty", rec.dirty)
                    if (rec.syncedBridgeKey.isNotEmpty()) {
                        put("syncedBridgeKey", rec.syncedBridgeKey)
                    }
                },
            )
        }
        return arr.toString()
    }

    fun decodeLocalRecords(json: String): Map<Long, LocalDraftRecord> = runCatching {
        val arr = JSONArray(json)
        val out = LinkedHashMap<Long, LocalDraftRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val roomId = obj.optLong("roomId", 0L)
            if (roomId == 0L) continue
            val text = obj.optString("text", "")
            val replyTo = parseReplyRef(obj.optJSONObject("replyTo"))
            val deleted = obj.optBoolean("deleted", false) || (text.isEmpty() && replyTo == null)
            val dirty = obj.optBoolean("dirty", false)
            if (deleted && !dirty) continue
            val mentions = if (deleted) emptyList() else normalizeMentions(text, parseMentions(obj.optJSONArray("atMentions")))
            out[roomId] = LocalDraftRecord(
                roomId = roomId,
                text = if (deleted) "" else text,
                replyTo = if (deleted) null else replyTo,
                atMentions = mentions,
                updatedAt = obj.optLong("updatedAt", 0L).coerceAtLeast(0L),
                deleted = deleted,
                dirty = dirty,
                syncedBridgeKey = normalizeBridgeSyncKey(obj.optString("syncedBridgeKey", "")),
            )
        }
        out
    }.getOrDefault(emptyMap())

    fun encodePushPayload(draft: ChatDraft, force: Boolean): JSONObject = JSONObject().apply {
        val isDeleted = draft.isEmpty
        put("roomId", draft.roomId)
        put("text", if (isDeleted) "" else draft.text)
        if (!isDeleted && draft.replyTo != null) {
            put("replyTo", encodeReplyRef(draft.replyTo))
        } else {
            put("replyTo", JSONObject.NULL)
        }
        val cleanMentions = if (isDeleted) emptyList() else normalizeMentions(draft.text, draft.atMentions)
        put("atMentions", encodeMentions(cleanMentions))
        if (draft.updatedAt > 0L) {
            put("updatedAt", draft.updatedAt)
        }
        put("deleted", isDeleted)
        put("force", force)
    }

    fun parseChatDraft(obj: JSONObject?): ChatDraft? {
        if (obj == null) return null
        val roomId = obj.optLong("roomId", 0L)
        if (roomId == 0L) return null
        val text = obj.optString("text", "")
        val replyTo = parseReplyRef(obj.optJSONObject("replyTo"))
        val deleted = obj.optBoolean("deleted", false) || (text.isEmpty() && replyTo == null)
        val mentions = if (deleted) emptyList() else normalizeMentions(text, parseMentions(obj.optJSONArray("atMentions")))
        val updatedAt = obj.optLong("updatedAt", 0L).coerceAtLeast(0L)
        return ChatDraft(
            roomId = roomId,
            text = if (deleted) "" else text,
            replyTo = if (deleted) null else replyTo,
            atMentions = mentions,
            updatedAt = updatedAt,
            deleted = deleted,
        )
    }

    fun parseSnapshot(obj: JSONObject): DraftSyncSnapshot {
        val revision = obj.optLong("revision", 0L)
        val serverTime = obj.optLong("serverTime", 0L)
        val arr = obj.optJSONArray("drafts")
        val drafts = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    parseChatDraft(arr.optJSONObject(i))?.let(::add)
                }
            }
        }
        return DraftSyncSnapshot(
            revision = revision,
            serverTime = serverTime,
            drafts = drafts,
        )
    }

    fun parseUpdateEvent(obj: JSONObject?): DraftSyncUpdateEvent? {
        if (obj == null) return null
        val revision = obj.optLong("revision", 0L)
        val clearedAll = obj.optBoolean("clearedAll", false)
        if (clearedAll) {
            return DraftSyncUpdateEvent(
                revision = revision,
                record = null,
                clearedAll = true,
                updatedAt = obj.optLong("updatedAt", 0L).coerceAtLeast(0L),
            )
        }
        val record = parseChatDraft(obj.optJSONObject("record")) ?: return null
        return DraftSyncUpdateEvent(
            revision = revision,
            record = record,
            clearedAll = false,
            updatedAt = record.updatedAt,
        )
    }

    private fun encodeReplyRef(ref: DraftReplyRef): JSONObject = JSONObject().apply {
        put("messageId", ref.messageId)
        if (ref.content.isNotEmpty()) put("content", ref.content)
        if (ref.senderId > 0L) put("senderId", ref.senderId)
        if (ref.username.isNotEmpty()) put("username", ref.username)
    }

    private fun parseReplyRef(obj: JSONObject?): DraftReplyRef? {
        if (obj == null) return null
        val messageId = obj.optString("messageId", "").trim()
        if (messageId.isEmpty()) return null
        return DraftReplyRef(
            messageId = messageId,
            content = obj.optString("content", ""),
            senderId = obj.optLong("senderId", 0L).coerceAtLeast(0L),
            username = obj.optString("username", ""),
        )
    }

    private fun encodeMentions(mentions: List<AtMention>): JSONArray = JSONArray().apply {
        for (mention in mentions) {
            put(
                JSONObject().apply {
                    put("text", mention.text)
                    put("isAll", mention.isAll)
                    if (!mention.isAll && mention.userId != null) {
                        put("userId", mention.userId)
                    }
                },
            )
        }
    }

    private fun parseMentions(arr: JSONArray?): List<AtMention> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val text = item.optString("text", "")
                if (text.isEmpty()) continue
                val isAll = item.optBoolean("isAll", false)
                val userId = if (isAll) null else item.optLong("userId", 0L).takeIf { it > 0L }
                if (!isAll && userId == null) continue
                add(AtMention(userId = userId, text = text, isAll = isAll))
            }
        }
    }
}

fun formatDraftRoomPreviewBody(draft: LocalDraftRecord?): String? {
    if (draft == null || !draft.isActive) return null
    val trimmed = draft.text.trim()
    if (trimmed.isNotEmpty()) {
        return MessageFormatter.toPlainPreviewText(trimmed)
    }
    val reply = draft.replyTo ?: return null
    val sender = reply.username.trim()
    return if (sender.isNotEmpty()) "回复 $sender" else "回复消息"
}

fun reconcileDraftSync(
    localRecords: Map<Long, LocalDraftRecord>,
    remoteDrafts: List<ChatDraft>,
    bridgeKey: String,
): DraftSyncPlan {
    val normalizedKey = normalizeBridgeSyncKey(bridgeKey)
    val remoteByRoom = LinkedHashMap<Long, ChatDraft>(remoteDrafts.size)
    for (draft in remoteDrafts) {
        if (draft.roomId != 0L) {
            remoteByRoom[draft.roomId] = draft
        }
    }

    val applyLocal = LinkedHashMap<Long, LocalDraftRecord>()
    val removeLocalRoomIds = LinkedHashSet<Long>()
    val uploadToRemote = ArrayList<ChatDraft>()

    val allRoomIds = LinkedHashSet<Long>(localRecords.size + remoteByRoom.size).apply {
        addAll(localRecords.keys)
        addAll(remoteByRoom.keys)
    }

    for (roomId in allRoomIds) {
        val local = localRecords[roomId]
        val remote = remoteByRoom[roomId]

        when {
            local == null && remote != null -> {
                if (!remote.isEmpty) {
                    applyLocal[roomId] = remote.toSyncedLocalRecord(normalizedKey)
                }
            }

            local != null && remote == null -> {
                val syncedToThisBridge = normalizedKey.isNotEmpty() && local.syncedBridgeKey == normalizedKey
                if (local.dirty) {
                    if (local.isActive || syncedToThisBridge) {
                        uploadToRemote.add(local.toChatDraft())
                    } else {
                        removeLocalRoomIds.add(roomId)
                    }
                } else if (syncedToThisBridge) {
                    removeLocalRoomIds.add(roomId)
                } else if (local.isActive) {
                    uploadToRemote.add(local.toChatDraft())
                } else {
                    removeLocalRoomIds.add(roomId)
                }
            }

            local != null && remote != null -> {
                val syncedToThisBridge = normalizedKey.isNotEmpty() && local.syncedBridgeKey == normalizedKey
                if (local.hasSameContentAs(remote)) {
                    if (remote.isEmpty) {
                        removeLocalRoomIds.add(roomId)
                    } else {
                        val merged = remote.toSyncedLocalRecord(
                            bridgeKey = normalizedKey,
                            updatedAt = maxOf(local.updatedAt, remote.updatedAt),
                        )
                        if (local != merged) {
                            applyLocal[roomId] = merged
                        }
                    }
                } else if (!local.dirty && syncedToThisBridge) {
                    if (remote.isEmpty) {
                        removeLocalRoomIds.add(roomId)
                    } else {
                        applyLocal[roomId] = remote.toSyncedLocalRecord(normalizedKey)
                    }
                } else if (local.updatedAt > remote.updatedAt) {
                    uploadToRemote.add(local.toChatDraft())
                } else {
                    if (remote.isEmpty) {
                        removeLocalRoomIds.add(roomId)
                    } else {
                        applyLocal[roomId] = remote.toSyncedLocalRecord(normalizedKey)
                    }
                }
            }
        }
    }

    return DraftSyncPlan(
        applyLocal = applyLocal,
        removeLocalRoomIds = removeLocalRoomIds,
        uploadToRemote = uploadToRemote,
    )
}

fun ChatDraft.toSyncedLocalRecord(
    bridgeKey: String,
    updatedAt: Long = this.updatedAt,
): LocalDraftRecord {
    val active = !isEmpty
    return LocalDraftRecord(
        roomId = roomId,
        text = if (active) text else "",
        replyTo = if (active) replyTo else null,
        atMentions = if (active) ChatDraftCodec.normalizeMentions(text, atMentions) else emptyList(),
        updatedAt = updatedAt,
        deleted = !active,
        dirty = false,
        syncedBridgeKey = normalizeBridgeSyncKey(bridgeKey),
    )
}

/**
 * Tracks a draft that was just cleared locally by sending a message so delayed remote draft-sync
 * echoes (e.g., from a pre-send debounced push or minor clock skew between client and Bifröst)
 * cannot resurrect the already-sent text back into the composer.
 */
data class RecentlyClearedDraft(
    val text: String,
    val clearedAtMs: Long,
    val updatedAt: Long,
)

const val POST_SEND_REMOTE_DRAFT_SUPPRESS_MS: Long = 5_000L
const val POST_SEND_IME_ECHO_SUPPRESS_MS: Long = 280L

fun shouldSuppressStaleRemoteDraftAfterSend(
    recentlyCleared: RecentlyClearedDraft?,
    remoteText: String,
    remoteUpdatedAt: Long,
    nowMs: Long,
    suppressWindowMs: Long = POST_SEND_REMOTE_DRAFT_SUPPRESS_MS,
): Boolean {
    if (recentlyCleared == null) return false
    val elapsed = nowMs - recentlyCleared.clearedAtMs
    if (elapsed < 0L || elapsed > suppressWindowMs) return false
    val cleanRemote = remoteText.trim()
    if (cleanRemote.isEmpty()) return false
    val cleanCleared = recentlyCleared.text.trim()
    if (cleanCleared.isNotEmpty() && cleanRemote == cleanCleared) return true
    return remoteUpdatedAt > 0L && recentlyCleared.updatedAt > 0L && remoteUpdatedAt <= recentlyCleared.updatedAt
}

/**
 * Guards against Android IMEs flushing their pre-clear composing buffer back into a freshly
 * cleared composer immediately after Send.
 */
fun shouldSuppressPostSendImeEcho(
    lastSyncedText: String,
    candidateText: String,
    lastSentText: String,
    elapsedSinceSendMs: Long,
    suppressWindowMs: Long = POST_SEND_IME_ECHO_SUPPRESS_MS,
): Boolean {
    if (lastSyncedText.isNotEmpty()) return false
    if (elapsedSinceSendMs < 0L || elapsedSinceSendMs > suppressWindowMs) return false
    val cleanSent = lastSentText.trim()
    val cleanCandidate = candidateText.trim()
    if (cleanSent.isEmpty() || cleanCandidate.isEmpty()) return false
    return cleanCandidate == cleanSent
}
