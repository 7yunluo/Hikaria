// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import im.yunluo7.hikaria.ai.AiAssistantCodec
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiAssistantSyncSnapshot
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.CompactLongList
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageButton
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.ProtocolStringPool
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.StickerItem
import im.yunluo7.hikaria.protocol.ChatCalendarDaySummary
import im.yunluo7.hikaria.protocol.ChatCalendarPolicy
import im.yunluo7.hikaria.protocol.ChatDateFormatter
import im.yunluo7.hikaria.protocol.CompactWaveformList
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class CachedSnapshot(
    val rooms: List<Room> = emptyList(),
    val chatGroups: List<ChatGroup> = emptyList(),
    val contacts: List<ContactItem> = emptyList(),
    val messagesByRoom: Map<Long, List<Message>> = emptyMap(),
    val drafts: Map<Long, String> = emptyMap(),
    val draftRecords: Map<Long, LocalDraftRecord> = emptyMap(),
    val roamingStamps: List<StickerItem> = emptyList(),
)

data class FastStartupSnapshot(
    val rooms: List<Room> = emptyList(),
    val chatGroups: List<ChatGroup> = emptyList(),
    val drafts: Map<Long, String> = emptyMap(),
    val draftRecords: Map<Long, LocalDraftRecord> = emptyMap(),
)

data class SecondaryStartupSnapshot(
    val contacts: List<ContactItem> = emptyList(),
    val messagesByRoom: Map<Long, List<Message>> = emptyMap(),
    val roamingStamps: List<StickerItem> = emptyList(),
)

object LocalCacheCodec {

    private fun optIntOrNull(obj: JSONObject, key: String): Int? = when (val raw = obj.opt(key)) {
        null, JSONObject.NULL -> null
        is Number -> raw.toInt()
        is String -> raw.toIntOrNull()
        else -> null
    }

    private fun optLongOrNull(obj: JSONObject, key: String): Long? = when (val raw = obj.opt(key)) {
        null, JSONObject.NULL -> null
        is Number -> raw.toLong()
        is String -> raw.toLongOrNull()
        else -> null
    }

    private fun optBooleanOrNull(obj: JSONObject, key: String): Boolean? = when (val raw = obj.opt(key)) {
        null, JSONObject.NULL -> null
        is Boolean -> raw
        is String -> raw.toBooleanStrictOrNull()
        else -> null
    }

    private fun optNonEmptyString(obj: JSONObject, key: String): String? {
        val raw = obj.opt(key)
        if (raw == null || raw === JSONObject.NULL) return null
        val str = raw as? String ?: raw.toString()
        return str.takeIf { it.isNotEmpty() }
    }

    private fun optNonBlankString(obj: JSONObject, key: String): String? {
        val raw = obj.opt(key)
        if (raw == null || raw === JSONObject.NULL) return null
        val str = raw as? String ?: raw.toString()
        return str.takeIf { it.isNotBlank() }
    }

    fun encodeRooms(rooms: List<Room>): String = JSONArray().apply {
        for (room in rooms) {
            put(
                JSONObject().apply {
                    put("roomId", room.roomId)
                    put("roomName", room.roomName)
                    put("index", room.index)
                    put("unreadCount", room.unreadCount)
                    put("priority", room.priority)
                    put("notifyMode", room.notifyMode.code)
                    put("utime", room.utime)
                    if (room.mention != MentionType.NONE) put("mention", room.mention.name)
                    room.atMessageId?.let { put("atMessageId", it) }
                    if (room.memberCount != 0) put("memberCount", room.memberCount)
                    room.online?.let { put("online", it) }
                    put(
                        "lastMessage",
                        JSONObject().apply {
                            put("content", room.lastMessage.content)
                            put("timestamp", room.lastMessage.timestamp)
                            put("username", room.lastMessage.username)
                            room.lastMessage.userId?.let { put("userId", it) }
                        },
                    )
                },
            )
        }
    }.toString()

    fun decodeRooms(json: String): List<Room> = runCatching {
        val arr = JSONArray(json)
        val len = arr.length()
        if (len == 0) return@runCatching emptyList()
        val interner = ProtocolStringPool.SessionInterner()
        buildList(len) {
            for (i in 0 until len) {
                val obj = arr.optJSONObject(i) ?: continue
                val lastObj = obj.optJSONObject("lastMessage")
                val roomId = obj.optLong("roomId", 0L)
                val isGroup = roomId < 0L
                val mention = if (isGroup) {
                    val mentionName = optNonEmptyString(obj, "mention")
                    if (mentionName == null || mentionName == MentionType.NONE.name) {
                        MentionType.NONE
                    } else {
                        runCatching { MentionType.valueOf(mentionName) }.getOrDefault(MentionType.NONE)
                    }
                } else {
                    MentionType.NONE
                }
                val priority = obj.optInt("priority", 3).coerceIn(1, 5)
                val rawNotifyMode = optIntOrNull(obj, "notifyMode")
                add(
                    Room(
                        roomId = roomId,
                        roomName = obj.optString("roomName", ""),
                        index = obj.optInt("index", 0),
                        unreadCount = obj.optInt("unreadCount", 0),
                        priority = priority,
                        notifyMode = RoomNotifyMode.fromCode(rawNotifyMode, isGroup = isGroup, fallbackPriority = priority),
                        utime = obj.optLong("utime", 0L),
                        mention = mention,
                        atMessageId = if (isGroup) optNonEmptyString(obj, "atMessageId") else null,
                        lastMessage = if (lastObj != null) {
                            val rawLastContent = lastObj.optString("content", "")
                            LastMessage(
                                content = ProtocolStringPool.canonicalSummary(rawLastContent) ?: rawLastContent,
                                timestamp = interner.intern(lastObj.optString("timestamp", "")),
                                username = interner.intern(lastObj.optString("username", "")),
                                userId = optLongOrNull(lastObj, "userId"),
                            )
                        } else {
                            LastMessage()
                        },
                        memberCount = obj.optInt("memberCount", 0),
                        online = optBooleanOrNull(obj, "online"),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeChatGroups(groups: List<ChatGroup>): String = JSONArray().apply {
        for (group in groups) {
            put(
                JSONObject().apply {
                    put("name", group.name)
                    put("index", group.index)
                    put("includeAllPersonal", group.includeAllPersonal)
                    put("rooms", JSONArray().apply { group.rooms.forEach { put(it) } })
                },
            )
        }
    }.toString()

    fun decodeChatGroups(json: String): List<ChatGroup> = runCatching {
        val arr = JSONArray(json)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val roomsArr = obj.optJSONArray("rooms")
                val roomIds: List<Long> = if (roomsArr != null && roomsArr.length() > 0) {
                    CompactLongList.wrap(LongArray(roomsArr.length()) { j -> roomsArr.optLong(j) })
                } else {
                    emptyList()
                }
                add(
                    ChatGroup(
                        name = obj.optString("name", ""),
                        index = obj.optInt("index", 0),
                        rooms = roomIds,
                        includeAllPersonal = obj.optBoolean("includeAllPersonal", false),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeContacts(contacts: List<ContactItem>): String = JSONArray().apply {
        for (item in contacts) {
            put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("remark", item.remark)
                    put("category", item.category)
                    put("isGroup", item.isGroup)
                    put("memberCount", item.memberCount)
                    item.online?.let { put("online", it) }
                    put("signature", item.signature)
                },
            )
        }
    }.toString()

    fun decodeContacts(json: String): List<ContactItem> = runCatching {
        val arr = JSONArray(json)
        val len = arr.length()
        if (len == 0) return@runCatching emptyList()
        val interner = ProtocolStringPool.SessionInterner()
        buildList(len) {
            for (i in 0 until len) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    ContactItem(
                        id = obj.optLong("id", 0L),
                        name = obj.optString("name", ""),
                        remark = interner.intern(obj.optString("remark", "")),
                        category = ProtocolStringPool.canonicalCategory(interner.intern(obj.optString("category", ""))),
                        isGroup = obj.optBoolean("isGroup", false),
                        memberCount = obj.optInt("memberCount", 0),
                        online = optBooleanOrNull(obj, "online"),
                        signature = obj.optString("signature", "").ifEmpty { ProtocolStringPool.EMPTY },
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeMessage(msg: Message): String = messageToJson(msg).toString()

    fun decodeMessage(
        json: String,
        interner: ProtocolStringPool.SessionInterner? = null,
    ): Message? = runCatching {
        jsonToMessage(JSONObject(json), interner)
    }.getOrNull()

    fun encodeMessages(messages: List<Message>): String = JSONArray().apply {
        for (msg in messages) {
            put(messageToJson(msg))
        }
    }.toString()

    fun decodeMessages(json: String): List<Message> = runCatching {
        val arr = JSONArray(json)
        val interner = ProtocolStringPool.SessionInterner()
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(jsonToMessage(obj, interner))
            }
        }
    }.getOrDefault(emptyList())

    fun encodeDrafts(drafts: Map<Long, String>): String = JSONObject().apply {
        for ((roomId, text) in drafts) {
            if (text.isNotEmpty()) {
                put(roomId.toString(), text)
            }
        }
    }.toString()

    fun decodeDrafts(json: String): Map<Long, String> = runCatching {
        val obj = JSONObject(json)
        val result = LinkedHashMap<Long, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val roomId = k.toLongOrNull() ?: continue
            val text = obj.optString(k, "")
            if (text.isNotEmpty()) {
                result[roomId] = text
            }
        }
        result
    }.getOrDefault(emptyMap())

    fun encodeStamps(stamps: List<StickerItem>): String = JSONArray().apply {
        for (item in stamps) {
            put(
                JSONObject().apply {
                    put("url", item.url)
                    put("thumbnailUrl", item.thumbnailUrl)
                },
            )
        }
    }.toString()

    fun decodeStamps(json: String): List<StickerItem> = runCatching {
        val arr = JSONArray(json)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url", "")
                if (url.isNotBlank()) {
                    val thumb = obj.optString("thumbnailUrl", "").ifBlank { url }
                    add(StickerItem(url = url, thumbnailUrl = thumb))
                }
            }
        }
    }.getOrDefault(emptyList())

    private fun messageToJson(msg: Message): JSONObject = JSONObject().apply {
        put("id", msg.id)
        put("roomId", msg.roomId)
        put("senderId", msg.senderId)
        put("username", msg.username)
        put("content", msg.content)
        put("timestamp", msg.timestamp)
        put("date", msg.date)
        put("time", msg.time)
        if (msg.isSelf) put("isSelf", true)
        msg.role?.let { put("role", it) }
        msg.title?.let { put("title", it) }
        if (msg.deleted) put("deleted", true)
        if (msg.reveal) put("reveal", true)
        if (msg.system) put("system", true)
        msg.recallInfo?.let { put("recallInfo", it) }
        msg.code?.let { put("code", it) }
        if (msg.isMarkdown) put("isMarkdown", true)
        msg.hikariaMarkdown?.takeIf { it.isNotEmpty() }?.let { put("hikariaMarkdown", it) }
        msg.senderAvatarUrl?.takeIf { it.isNotEmpty() }?.let { put("senderAvatarUrl", it) }
        if (msg.mention != MentionType.NONE) put("mention", msg.mention.name)
        msg.roomName?.let { put("roomName", it) }
        if (msg.buttonRows.isNotEmpty()) {
            put(
                "buttonRows",
                JSONArray().apply {
                    for (row in msg.buttonRows) {
                        put(
                            JSONArray().apply {
                                for (btn in row) {
                                    put(
                                        JSONObject().apply {
                                            put("label", btn.label)
                                            btn.visitedLabel?.let { put("visitedLabel", it) }
                                            put("url", btn.url)
                                        },
                                    )
                                }
                            },
                        )
                    }
                },
            )
        }
        msg.replyTo?.let { reply ->
            put(
                "replyTo",
                JSONObject().apply {
                    put("messageId", reply.messageId)
                    put("username", reply.username)
                    put("content", reply.content)
                    reply.senderId?.let { put("senderId", it) }
                    if (reply.files.isNotEmpty()) {
                        put(
                            "files",
                            JSONArray().apply {
                                for (file in reply.files) {
                                    put(fileToJson(file))
                                }
                            },
                        )
                    }
                    reply.code?.takeIf { it.isNotBlank() }?.let { put("code", it) }
                    if (reply.deleted) put("deleted", true)
                },
            )
        }
        if (msg.files.isNotEmpty()) {
            put(
                "files",
                JSONArray().apply {
                    for (file in msg.files) {
                        put(fileToJson(file))
                    }
                },
            )
        }
        if (msg.reactions.isNotEmpty()) {
            put(
                "reactions",
                JSONArray().apply {
                    for (reaction in msg.reactions) {
                        put(
                            JSONObject().apply {
                                put("id", reaction.id)
                                put("type", reaction.type)
                                put("emoji", reaction.emoji)
                                put("count", reaction.count)
                                if (reaction.isClicked) put("isClicked", true)
                                if (reaction.userIds.isNotEmpty()) {
                                    put(
                                        "userIds",
                                        JSONArray().apply {
                                            for (uid in reaction.userIds) {
                                                if (uid > 0L) put(uid)
                                            }
                                        },
                                    )
                                }
                            },
                        )
                    }
                },
            )
        }
    }

    private fun fileToJson(file: MessageFile): JSONObject = JSONObject().apply {
        put("type", file.type)
        put("url", file.url)
        file.order?.let { put("order", it) }
        file.size?.let { put("size", it) }
        file.name?.let { put("name", it) }
        file.fid?.let { put("fid", it) }
        file.durationSec?.let { put("durationSec", it) }
        file.width?.let { put("width", it) }
        file.height?.let { put("height", it) }
        if (file.isFace) put("isFace", true)
        file.picSubType?.let { put("picSubType", it) }
        file.summary?.takeIf { it.isNotBlank() }?.let { put("summary", it) }
        if (file.waveform.isNotEmpty()) {
            put("waveform", JSONArray().apply { file.waveform.forEach { put(it) } })
        }
    }

    private fun jsonToFile(
        f: JSONObject,
        interner: ProtocolStringPool.SessionInterner? = null,
    ): MessageFile {
        val waveArr = f.optJSONArray("waveform")
        val waveform: List<Int> = if (waveArr != null && waveArr.length() > 0) {
            val len = waveArr.length()
            CompactWaveformList(ByteArray(len) { idx -> waveArr.optInt(idx, 0).coerceIn(0, 31).toByte() })
        } else {
            emptyList()
        }
        val rawType = f.optString("type", ProtocolStringPool.MIME_OCTET_STREAM)
        val canonicalType = ProtocolStringPool.canonicalMime(rawType)
        val rawSummary = optNonBlankString(f, "summary")
        val canonicalSummary = rawSummary?.let { ProtocolStringPool.canonicalSummary(it) ?: interner?.intern(it) ?: it }
        return MessageFile(
            type = if (canonicalType === rawType && interner != null) interner.intern(rawType) else canonicalType,
            url = f.optString("url", ""),
            order = optIntOrNull(f, "order"),
            size = optLongOrNull(f, "size"),
            name = optNonEmptyString(f, "name"),
            fid = optNonEmptyString(f, "fid"),
            durationSec = optIntOrNull(f, "durationSec"),
            width = optIntOrNull(f, "width"),
            height = optIntOrNull(f, "height"),
            isFace = f.optBoolean("isFace", false),
            picSubType = optIntOrNull(f, "picSubType"),
            summary = canonicalSummary,
            waveform = waveform,
        )
    }

    private fun jsonToMessage(
        obj: JSONObject,
        interner: ProtocolStringPool.SessionInterner? = null,
    ): Message {
        fun internStr(s: String): String = interner?.intern(s) ?: ProtocolStringPool.canonicalStatic(s)
        fun internNullable(s: String?): String? = if (s == null) null else internStr(s)

        val replyObj = obj.optJSONObject("replyTo")
        val reply = replyObj?.let {
            val replyFilesArr = it.optJSONArray("files")
            val replyFiles = if (replyFilesArr != null && replyFilesArr.length() > 0) {
                buildList(replyFilesArr.length()) {
                    for (j in 0 until replyFilesArr.length()) {
                        replyFilesArr.optJSONObject(j)?.let { f -> add(jsonToFile(f, interner)) }
                    }
                }
            } else {
                emptyList()
            }
            ReplyPreview(
                messageId = it.optString("messageId", ""),
                username = internStr(it.optString("username", "")),
                content = it.optString("content", ""),
                senderId = optLongOrNull(it, "senderId"),
                files = replyFiles,
                code = optNonEmptyString(it, "code"),
                deleted = it.optBoolean("deleted", false),
            )
        }
        val filesArr = obj.optJSONArray("files")
        val files = if (filesArr != null && filesArr.length() > 0) {
            buildList(filesArr.length()) {
                for (j in 0 until filesArr.length()) {
                    filesArr.optJSONObject(j)?.let { f -> add(jsonToFile(f, interner)) }
                }
            }
        } else {
            emptyList()
        }
        val reactionsArr = obj.optJSONArray("reactions")
        val reactions = if (reactionsArr != null && reactionsArr.length() > 0) {
            buildList(reactionsArr.length()) {
                for (j in 0 until reactionsArr.length()) {
                    val r = reactionsArr.optJSONObject(j) ?: continue
                    val userIdsArr = r.optJSONArray("userIds")
                    val userIds: List<Long> = if (userIdsArr != null && userIdsArr.length() > 0) {
                        val rawLen = userIdsArr.length()
                        val buf = LongArray(rawLen)
                        var count = 0
                        if (rawLen <= 16) {
                            for (uIdx in 0 until rawLen) {
                                val uid = userIdsArr.optLong(uIdx, 0L)
                                if (uid <= 0L) continue
                                var dup = false
                                for (k in 0 until count) {
                                    if (buf[k] == uid) {
                                        dup = true
                                        break
                                    }
                                }
                                if (!dup) buf[count++] = uid
                            }
                        } else {
                            val seen = HashSet<Long>(rawLen * 2)
                            for (uIdx in 0 until rawLen) {
                                val uid = userIdsArr.optLong(uIdx, 0L)
                                if (uid > 0L && seen.add(uid)) {
                                    buf[count++] = uid
                                }
                            }
                        }
                        if (count == 0) emptyList() else CompactLongList.copyOf(buf, count)
                    } else {
                        emptyList()
                    }
                    add(
                        MessageReaction(
                            id = internStr(r.optString("id", "")),
                            type = r.optInt("type", 1),
                            emoji = internStr(r.optString("emoji", "")),
                            count = r.optInt("count", 1),
                            isClicked = r.optBoolean("isClicked", false),
                            userIds = userIds,
                        ),
                    )
                }
            }
        } else {
            emptyList()
        }
        val buttonRowsArr = obj.optJSONArray("buttonRows")
        val buttonRows = if (buttonRowsArr != null && buttonRowsArr.length() > 0) {
            buildList(buttonRowsArr.length()) {
                for (rIdx in 0 until buttonRowsArr.length()) {
                    val rowArr = buttonRowsArr.optJSONArray(rIdx) ?: continue
                    val row = buildList(rowArr.length()) {
                        for (bIdx in 0 until rowArr.length()) {
                            val bObj = rowArr.optJSONObject(bIdx) ?: continue
                            val label = bObj.optString("label", "")
                            val url = bObj.optString("url", "")
                            if (label.isNotEmpty() || url.isNotEmpty()) {
                                add(
                                    MessageButton(
                                        label = label,
                                        visitedLabel = optNonEmptyString(bObj, "visitedLabel"),
                                        url = url,
                                    ),
                                )
                            }
                        }
                    }
                    if (row.isNotEmpty()) add(row)
                }
            }
        } else {
            emptyList()
        }
        val roomId = obj.optLong("roomId", 0L)
        return Message(
            id = obj.optString("id", ""),
            roomId = roomId,
            senderId = obj.optLong("senderId", 0L),
            username = internStr(obj.optString("username", "")),
            content = obj.optString("content", ""),
            timestamp = internStr(obj.optString("timestamp", "")),
            date = ProtocolStringPool.canonicalDate(internStr(obj.optString("date", ""))),
            time = obj.optLong("time", 0L),
            isSelf = obj.optBoolean("isSelf", false),
            role = ProtocolStringPool.canonicalRole(optNonEmptyString(obj, "role")),
            title = internNullable(optNonEmptyString(obj, "title")),
            files = files,
            replyTo = reply,
            reactions = reactions,
            deleted = obj.optBoolean("deleted", false),
            reveal = obj.optBoolean("reveal", false),
            system = obj.optBoolean("system", false),
            recallInfo = optNonEmptyString(obj, "recallInfo"),
            code = optNonEmptyString(obj, "code"),
            buttonRows = buttonRows,
            isMarkdown = obj.optBoolean("isMarkdown", false),
            hikariaMarkdown = optNonEmptyString(obj, "hikariaMarkdown"),
            roomName = internNullable(optNonEmptyString(obj, "roomName")),
            senderAvatarUrl = internNullable(optNonEmptyString(obj, "senderAvatarUrl")),
            mention = if (roomId < 0L) {
                optNonEmptyString(obj, "mention")
                    ?.let { raw ->
                        if (raw == MentionType.NONE.name) MentionType.NONE
                        else runCatching { MentionType.valueOf(raw) }.getOrNull()
                    }
                    ?: MentionType.NONE
            } else {
                MentionType.NONE
            },
        )
    }
}

class LocalCacheStore(
    context: Context,
    private val dbFileName: String = DB_NAME,
    private val mediaRootDirOverride: File? = null,
) : SQLiteOpenHelper(
    context.applicationContext,
    dbFileName,
    null,
    DB_VERSION,
) {
    private val appContext: Context = context.applicationContext

    @Volatile
    private var dbOpened: Boolean = false
    private val memoryPragmaLock = Any()
    private var mmapReleased: Boolean = false
    private val mmapEpoch = AtomicLong(0L)

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        dbOpened = true
        synchronized(memoryPragmaLock) {
            mmapReleased = false
        }
        runCatching { db.enableWriteAheadLogging() }
        runCatching { db.rawQuery("PRAGMA synchronous=NORMAL", null).use { it.moveToFirst() } }
        runCatching { db.rawQuery("PRAGMA busy_timeout=5000", null).use { it.moveToFirst() } }
        runCatching { db.rawQuery("PRAGMA temp_store=MEMORY", null).use { it.moveToFirst() } }
        runCatching { db.rawQuery("PRAGMA cache_size=-4096", null).use { it.moveToFirst() } }
        runCatching { db.rawQuery("PRAGMA mmap_size=$DEFAULT_MMAP_SIZE_BYTES", null).use { it.moveToFirst() } }
        runCatching { db.rawQuery("PRAGMA journal_size_limit=16777216", null).use { it.moveToFirst() } }
        runCatching { db.rawQuery("PRAGMA wal_autocheckpoint=1000", null).use { it.moveToFirst() } }
    }

    fun currentMmapEpoch(): Long = mmapEpoch.get()

    /**
     * Lock-free main-thread-safe epoch bump that invalidates any in-flight
     * `shrinkMemory(releaseMmap = true)` captured during an older background cycle
     * before dispatching [restoreMmapSize] on IO.
     */
    fun markForegroundActive(): Long = mmapEpoch.incrementAndGet()

    /**
     * Releases SQLite's native page cache without closing the database connection.
     * When [releaseMmap] is true (background/headless deep trim) and [expectedMmapEpoch]
     * still matches [mmapEpoch], also checkpoints the WAL passively, unmaps `mmap_size`,
     * and invokes [SQLiteDatabase.releaseMemory].
     */
    fun shrinkMemory(
        releaseMmap: Boolean = false,
        expectedMmapEpoch: Long? = null,
    ) {
        synchronized(memoryPragmaLock) {
            if (!dbOpened) return
            val shouldReleaseMmap = releaseMmap &&
                (expectedMmapEpoch == null || expectedMmapEpoch == mmapEpoch.get())
            runCatching {
                val db = writableDatabase
                db.rawQuery("PRAGMA shrink_memory", null).use { it.moveToFirst() }
                if (shouldReleaseMmap) {
                    db.rawQuery("PRAGMA wal_checkpoint(PASSIVE)", null).use { it.moveToFirst() }
                    if (expectedMmapEpoch == null || expectedMmapEpoch == mmapEpoch.get()) {
                        db.rawQuery("PRAGMA mmap_size=0", null).use { it.moveToFirst() }
                        SQLiteDatabase.releaseMemory()
                        mmapReleased = true
                    }
                }
            }
        }
    }

    /**
     * Restores the read mmap window after a background deep trim when the UI returns.
     * Synchronized under [memoryPragmaLock] on IO so a concurrently running [shrinkMemory]
     * cannot leave `mmap_size=0` active in foreground, and does not advance [mmapEpoch]
     * beyond [markForegroundActive] so a subsequent background cycle is not suppressed.
     */
    fun restoreMmapSize(expectedMmapEpoch: Long? = null) {
        synchronized(memoryPragmaLock) {
            if (!dbOpened || !mmapReleased) return
            if (expectedMmapEpoch != null && expectedMmapEpoch != mmapEpoch.get()) return
            runCatching {
                writableDatabase.rawQuery("PRAGMA mmap_size=$DEFAULT_MMAP_SIZE_BYTES", null).use { it.moveToFirst() }
                mmapReleased = false
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        createV2Tables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createV2Tables(db)
            runCatching {
                val toMigrate = mutableListOf<Pair<Long, List<Message>>>()
                db.rawQuery("SELECT room_id, messages_json FROM room_messages", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val roomId = cursor.getLong(0)
                        val decoded = LocalCacheCodec.decodeMessages(cursor.getString(1))
                        if (decoded.isNotEmpty()) {
                            toMigrate.add(roomId to decoded)
                        }
                    }
                }
                if (toMigrate.isNotEmpty()) {
                    db.beginTransactionNonExclusive()
                    try {
                        for ((roomId, list) in toMigrate) {
                            insertMessagesIntoDb(db, roomId, list)
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                }
                db.execSQL("DROP TABLE IF EXISTS room_messages")
            }
        }
        if (oldVersion < 3) {
            runCatching { repairOversizedRows(db) }
        }
        if (oldVersion < 4) {
            runCatching { db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_source_url ON media_cache_index(source_url)") }
        }
        if (oldVersion < 5) {
            runCatching {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_room_time_id ON messages(room_id, time DESC, message_id DESC)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_source_url_lru ON media_cache_index(source_url, last_accessed_at DESC)")
            }
        }
        if (oldVersion < 6) {
            runCatching {
                // Drop prefix-redundant indexes covered by composite/partial indexes to reduce write amplification
                db.execSQL("DROP INDEX IF EXISTS idx_messages_room_time")
                db.execSQL("DROP INDEX IF EXISTS idx_messages_room_sender")
                db.execSQL("DROP INDEX IF EXISTS idx_messages_room_image")
                db.execSQL("DROP INDEX IF EXISTS idx_media_room")
                db.execSQL("DROP INDEX IF EXISTS idx_media_source_url")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_room_sender_active ON messages(room_id, sender_id, time DESC) WHERE deleted = 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_room_image_active ON messages(room_id, time DESC) WHERE deleted = 0 AND has_image = 1")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_time_active ON messages(time DESC) WHERE deleted = 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_room_category ON media_cache_index(room_id, category)")
            }
        }
        if (oldVersion < 7) {
            runCatching { createMediaProbeTable(db) }
        }
        if (oldVersion < 8) {
            runCatching { repairPoisonedMediaAliases(db) }
        }
        if (oldVersion < 9) {
            runCatching { repairMediaCacheV9(db) }
        }
    }

    private fun resolveMediaRootDir(): File? {
        if (mediaRootDirOverride != null) return mediaRootDirOverride
        return runCatching {
            if (dbFileName == DB_NAME) {
                File(appContext.cacheDir, "media_cache")
            } else if (dbFileName.startsWith("hikaria_cache_") && dbFileName.endsWith(".db")) {
                val accountId = dbFileName.removePrefix("hikaria_cache_").removeSuffix(".db")
                if (isValidAccountId(accountId)) {
                    AndroidAccountPaths(appContext, accountId).mediaCacheDir
                } else {
                    File(appContext.cacheDir, "media_cache")
                }
            } else {
                File(appContext.cacheDir, "media_cache")
            }
        }.getOrNull()
    }

    private fun repairMediaCacheV9(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_local_path ON media_cache_index(local_path)")
        val entries = ArrayList<MediaCacheEntry>()
        db.rawQuery(
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                entries.add(readMediaEntry(cursor))
            }
        }
        if (entries.isEmpty()) return
        val mediaRootDir = resolveMediaRootDir()
        val plan = planMediaCacheV9Repair(entries, mediaRootDir)
        if (plan.keysToDelete.isNotEmpty()) {
            for (chunk in plan.keysToDelete.chunked(200)) {
                val placeholders = chunk.joinToString(",") { "?" }
                db.delete("media_cache_index", "cache_key IN ($placeholders)", chunk.toTypedArray())
            }
        }
        deleteUnreferencedRepairFiles(mediaRootDir, plan.unreferencedPathsToDelete)
    }

    private fun repairPoisonedMediaAliases(db: SQLiteDatabase) {
        val entries = ArrayList<MediaCacheEntry>()
        db.rawQuery(
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                entries.add(readMediaEntry(cursor))
            }
        }
        val poisonedKeys = MediaCacheKey.selectPoisonedAliasKeys(entries)
        if (poisonedKeys.isNotEmpty()) {
            for (chunk in poisonedKeys.chunked(200)) {
                val placeholders = chunk.joinToString(",") { "?" }
                db.delete("media_cache_index", "cache_key IN ($placeholders)", chunk.toTypedArray())
            }
        }
        // Clear probe rows indexed under legacy volatile-query stripping so probes rebuild under strictUrlIdentity.
        db.delete("media_probe_cache", null, null)
    }

    private fun createMediaProbeTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_probe_cache (
                identity TEXT PRIMARY KEY,
                is_gif INTEGER NOT NULL DEFAULT 0,
                content_length INTEGER NOT NULL DEFAULT -1,
                exceeds_limit INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_probe_updated_at ON media_probe_cache(updated_at ASC)")
    }

    private fun repairOversizedRows(db: SQLiteDatabase) {
        db.execSQL(
            "UPDATE media_cache_index SET source_url = '' WHERE length(source_url) > ${MediaCacheManager.MAX_SOURCE_URL_LENGTH} OR lower(source_url) LIKE 'data:%'",
        )
        db.execSQL(
            "DELETE FROM messages WHERE length(payload_json) > $MAX_MESSAGE_PAYLOAD_LENGTH",
        )
    }

    private fun createV2Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS kv_cache (
                k TEXT PRIMARY KEY,
                v TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS messages (
                room_id INTEGER NOT NULL,
                message_id TEXT NOT NULL,
                sender_id INTEGER NOT NULL,
                time INTEGER NOT NULL,
                deleted INTEGER NOT NULL DEFAULT 0,
                has_image INTEGER NOT NULL DEFAULT 0,
                content TEXT NOT NULL,
                payload_json TEXT NOT NULL,
                PRIMARY KEY (room_id, message_id)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_room_time_id ON messages(room_id, time DESC, message_id DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_room_sender_active ON messages(room_id, sender_id, time DESC) WHERE deleted = 0")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_room_image_active ON messages(room_id, time DESC) WHERE deleted = 0 AND has_image = 1")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_time_active ON messages(time DESC) WHERE deleted = 0")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_cache_index (
                cache_key TEXT PRIMARY KEY,
                room_id INTEGER NOT NULL DEFAULT 0,
                message_id TEXT NOT NULL DEFAULT '',
                category TEXT NOT NULL,
                local_path TEXT NOT NULL,
                file_name TEXT NOT NULL DEFAULT '',
                mime_type TEXT NOT NULL DEFAULT '',
                source_url TEXT NOT NULL DEFAULT '',
                size_bytes INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                last_accessed_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_room_category ON media_cache_index(room_id, category)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_category ON media_cache_index(category)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_lru ON media_cache_index(last_accessed_at ASC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_source_url_lru ON media_cache_index(source_url, last_accessed_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_local_path ON media_cache_index(local_path)")
        createMediaProbeTable(db)
    }

    fun loadFastStartupSnapshot(): FastStartupSnapshot = runCatching {
        val db = readableDatabase
        var roomsJson: String? = null
        var groupsJson: String? = null
        var draftsJson: String? = null
        var draftRecordsJson: String? = null
        db.rawQuery(
            "SELECT k, v FROM kv_cache WHERE k IN (?, ?, ?, ?)",
            arrayOf(KEY_ROOMS, KEY_CHAT_GROUPS, KEY_DRAFTS, KEY_DRAFT_RECORDS),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                when (cursor.getString(0)) {
                    KEY_ROOMS -> roomsJson = cursor.getString(1)
                    KEY_CHAT_GROUPS -> groupsJson = cursor.getString(1)
                    KEY_DRAFTS -> draftsJson = cursor.getString(1)
                    KEY_DRAFT_RECORDS -> draftRecordsJson = cursor.getString(1)
                }
            }
        }
        val legacyDrafts = draftsJson?.let(LocalCacheCodec::decodeDrafts).orEmpty()
        val draftRecords = if (draftRecordsJson != null) {
            ChatDraftCodec.decodeLocalRecords(draftRecordsJson)
        } else {
            ChatDraftCodec.migrateLegacyDrafts(legacyDrafts)
        }
        val drafts = if (draftRecordsJson != null) {
            ChatDraftCodec.toPlainDraftTextMap(draftRecords)
        } else {
            legacyDrafts
        }
        FastStartupSnapshot(
            rooms = roomsJson?.let(LocalCacheCodec::decodeRooms).orEmpty(),
            chatGroups = groupsJson?.let(LocalCacheCodec::decodeChatGroups).orEmpty(),
            drafts = drafts,
            draftRecords = draftRecords,
        )
    }.getOrDefault(FastStartupSnapshot())

    fun loadContacts(): List<ContactItem> = runCatching {
        readableDatabase.rawQuery(
            "SELECT v FROM kv_cache WHERE k = ? LIMIT 1",
            arrayOf(KEY_CONTACTS),
        ).use { cursor ->
            if (cursor.moveToFirst()) LocalCacheCodec.decodeContacts(cursor.getString(0)) else emptyList()
        }
    }.getOrDefault(emptyList())

    fun loadRoamingStamps(): List<StickerItem> = runCatching {
        readableDatabase.rawQuery(
            "SELECT v FROM kv_cache WHERE k = ? LIMIT 1",
            arrayOf(KEY_ROAMING_STAMPS),
        ).use { cursor ->
            if (cursor.moveToFirst()) LocalCacheCodec.decodeStamps(cursor.getString(0)) else emptyList()
        }
    }.getOrDefault(emptyList())

    fun loadSecondaryStartupSnapshot(
        rooms: List<Room>,
        priorityRoomId: Long? = null,
        includeContacts: Boolean = true,
        includeMessages: Boolean = true,
        includeStamps: Boolean = true,
    ): SecondaryStartupSnapshot = runCatching {
        val db = readableDatabase
        var contactsJson: String? = null
        var stampsJson: String? = null
        if (includeContacts || includeStamps) {
            val keys = buildList(2) {
                if (includeContacts) add(KEY_CONTACTS)
                if (includeStamps) add(KEY_ROAMING_STAMPS)
            }
            val placeholders = keys.joinToString(",") { "?" }
            db.rawQuery(
                "SELECT k, v FROM kv_cache WHERE k IN ($placeholders)",
                keys.toTypedArray(),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    when (cursor.getString(0)) {
                        KEY_CONTACTS -> contactsJson = cursor.getString(1)
                        KEY_ROAMING_STAMPS -> stampsJson = cursor.getString(1)
                    }
                }
            }
        }
        val messagesMap = if (includeMessages) {
            val roomIdsToHydrate = selectRoomIdsToHydrate(db, rooms, priorityRoomId, INITIAL_HYDRATE_ROOMS)
            LinkedHashMap<Long, List<Message>>(roomIdsToHydrate.size).apply {
                for (roomId in roomIdsToHydrate) {
                    val msgs = loadRecentMessagesFromDb(db, roomId, INITIAL_MEMORY_MESSAGES_PER_ROOM)
                    if (msgs.isNotEmpty()) {
                        put(roomId, msgs)
                    }
                }
            }
        } else {
            emptyMap()
        }
        SecondaryStartupSnapshot(
            contacts = contactsJson?.let(LocalCacheCodec::decodeContacts).orEmpty(),
            messagesByRoom = messagesMap,
            roamingStamps = stampsJson?.let(LocalCacheCodec::decodeStamps).orEmpty(),
        )
    }.getOrDefault(SecondaryStartupSnapshot())

    private fun selectRoomIdsToHydrate(
        db: SQLiteDatabase,
        rooms: List<Room>,
        priorityRoomId: Long?,
        limit: Int,
    ): List<Long> {
        val result = ArrayList<Long>(limit)
        val seen = HashSet<Long>(limit * 2)
        if (priorityRoomId != null && priorityRoomId != 0L && seen.add(priorityRoomId)) {
            result.add(priorityRoomId)
        }
        if (rooms.isNotEmpty()) {
            val remaining = limit - result.size
            if (remaining > 0) {
                rooms.sortedWith(compareByDescending<Room> { it.isPinned }.thenByDescending { it.utime })
                    .forEach { room ->
                        if (result.size < limit && seen.add(room.roomId)) {
                            result.add(room.roomId)
                        }
                    }
            }
        } else if (result.size < limit) {
            db.rawQuery(
                "SELECT room_id FROM messages GROUP BY room_id ORDER BY MAX(time) DESC LIMIT ?",
                arrayOf(limit.toString()),
            ).use { cursor ->
                while (cursor.moveToNext() && result.size < limit) {
                    val rid = cursor.getLong(0)
                    if (seen.add(rid)) result.add(rid)
                }
            }
        }
        return result
    }

    fun loadSnapshot(): CachedSnapshot = runCatching {
        val db = readableDatabase
        var roomsJson: String? = null
        var groupsJson: String? = null
        var contactsJson: String? = null
        var draftsJson: String? = null
        var draftRecordsJson: String? = null
        var stampsJson: String? = null
        db.rawQuery("SELECT k, v FROM kv_cache", null).use { cursor ->
            while (cursor.moveToNext()) {
                when (cursor.getString(0)) {
                    KEY_ROOMS -> roomsJson = cursor.getString(1)
                    KEY_CHAT_GROUPS -> groupsJson = cursor.getString(1)
                    KEY_CONTACTS -> contactsJson = cursor.getString(1)
                    KEY_DRAFTS -> draftsJson = cursor.getString(1)
                    KEY_DRAFT_RECORDS -> draftRecordsJson = cursor.getString(1)
                    KEY_ROAMING_STAMPS -> stampsJson = cursor.getString(1)
                }
            }
        }
        val rooms = roomsJson?.let(LocalCacheCodec::decodeRooms).orEmpty()
        val roomIdsToHydrate = selectRoomIdsToHydrate(db, rooms, priorityRoomId = null, limit = INITIAL_HYDRATE_ROOMS)

        val messagesMap = LinkedHashMap<Long, List<Message>>(roomIdsToHydrate.size)
        for (roomId in roomIdsToHydrate) {
            val msgs = loadRecentMessagesFromDb(db, roomId, INITIAL_MEMORY_MESSAGES_PER_ROOM)
            if (msgs.isNotEmpty()) {
                messagesMap[roomId] = msgs
            }
        }
        val legacyDrafts = draftsJson?.let(LocalCacheCodec::decodeDrafts).orEmpty()
        val draftRecords = if (draftRecordsJson != null) {
            ChatDraftCodec.decodeLocalRecords(draftRecordsJson)
        } else {
            ChatDraftCodec.migrateLegacyDrafts(legacyDrafts)
        }
        val drafts = if (draftRecordsJson != null) {
            ChatDraftCodec.toPlainDraftTextMap(draftRecords)
        } else {
            legacyDrafts
        }
        CachedSnapshot(
            rooms = rooms,
            chatGroups = groupsJson?.let(LocalCacheCodec::decodeChatGroups).orEmpty(),
            contacts = contactsJson?.let(LocalCacheCodec::decodeContacts).orEmpty(),
            messagesByRoom = messagesMap,
            drafts = drafts,
            draftRecords = draftRecords,
            roamingStamps = stampsJson?.let(LocalCacheCodec::decodeStamps).orEmpty(),
        )
    }.getOrDefault(CachedSnapshot())

    fun saveRooms(rooms: List<Room>) {
        saveKv(KEY_ROOMS, LocalCacheCodec.encodeRooms(rooms.filterNot { AiAssistantIds.isAiAssistantRoom(it.roomId) }))
    }

    fun saveChatGroups(groups: List<ChatGroup>) {
        saveKv(KEY_CHAT_GROUPS, LocalCacheCodec.encodeChatGroups(groups))
    }

    fun saveContacts(contacts: List<ContactItem>) {
        saveKv(KEY_CONTACTS, LocalCacheCodec.encodeContacts(contacts))
    }

    fun saveDrafts(drafts: Map<Long, String>) {
        saveKv(KEY_DRAFTS, LocalCacheCodec.encodeDrafts(drafts))
    }

    fun saveDraftRecords(records: Map<Long, LocalDraftRecord>) {
        saveKv(KEY_DRAFT_RECORDS, ChatDraftCodec.encodeLocalRecords(records))
        saveKv(KEY_DRAFTS, LocalCacheCodec.encodeDrafts(ChatDraftCodec.toPlainDraftTextMap(records)))
    }

    fun saveRoamingStamps(stamps: List<StickerItem>) {
        saveKv(KEY_ROAMING_STAMPS, LocalCacheCodec.encodeStamps(stamps))
    }

    fun saveRoomMessages(roomId: Long, messages: List<Message>) {
        upsertRoomMessages(roomId, messages)
    }

    private class PreparedDbMessage(
        val roomId: Long,
        val messageId: String,
        val senderId: Long,
        val time: Long,
        val deleted: Int,
        val hasImage: Int,
        val content: String,
        val payloadJson: String,
    )

    private fun prepareDbMessages(roomId: Long, messages: List<Message>): List<PreparedDbMessage> {
        if (messages.isEmpty()) return emptyList()
        val prepared = ArrayList<PreparedDbMessage>(messages.size)
        for (rawMsg in messages) {
            if (rawMsg.id.isBlank() || rawMsg.id.startsWith("pending-")) continue
            val msg = sanitizeMessageForDb(rawMsg)
            val encodedPayload = LocalCacheCodec.encodeMessage(msg)
            if (encodedPayload.length > MAX_MESSAGE_PAYLOAD_LENGTH) continue
            val effectiveRoomId = if (msg.roomId != 0L) msg.roomId else roomId
            prepared.add(
                PreparedDbMessage(
                    roomId = effectiveRoomId,
                    messageId = msg.id,
                    senderId = msg.senderId,
                    time = msg.time,
                    deleted = if (msg.deleted) 1 else 0,
                    hasImage = if (msg.files.any { it.isImage }) 1 else 0,
                    content = msg.content,
                    payloadJson = encodedPayload,
                ),
            )
        }
        return prepared
    }

    fun upsertRoomMessages(roomId: Long, messages: List<Message>) {
        if (messages.isEmpty()) return
        upsertMessagesBatch(mapOf(roomId to messages))
    }

    fun upsertMessagesBatch(messagesByRoom: Map<Long, List<Message>>) {
        if (messagesByRoom.isEmpty()) return
        runCatching {
            val readDb = readableDatabase
            val allPrepared = ArrayList<PreparedDbMessage>()
            for ((roomId, messages) in messagesByRoom) {
                if (messages.isEmpty()) continue
                val prepared = prepareMergedDbMessages(readDb, roomId, messages)
                if (prepared.isNotEmpty()) {
                    allPrepared.addAll(prepared)
                }
            }
            if (allPrepared.isEmpty()) return
            val writeDb = writableDatabase
            writeDb.beginTransactionNonExclusive()
            try {
                insertPreparedMessagesIntoDb(writeDb, allPrepared)
                writeDb.setTransactionSuccessful()
            } finally {
                writeDb.endTransaction()
            }
        }
    }

    fun deleteRoomMessages(roomId: Long, messageIds: Collection<String>) {
        val targetIds = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (targetIds.isEmpty()) return
        runCatching {
            val db = writableDatabase
            val roomIdStr = roomId.toString()
            db.beginTransactionNonExclusive()
            try {
                val exactRemoved = HashSet<String>(targetIds.size)
                val needsFallbackCandidate = targetIds.any { MessageIdMatcher.privateDedupSignature(it) != null }
                if (!needsFallbackCandidate && targetIds.size > 1) {
                    for (chunk in targetIds.chunked(200)) {
                        val placeholders = chunk.joinToString(",") { "?" }
                        val args = Array(chunk.size + 1) { idx ->
                            if (idx == 0) roomIdStr else chunk[idx - 1]
                        }
                        db.delete("messages", "room_id = ? AND message_id IN ($placeholders)", args)
                    }
                } else {
                    val deleteStmt = db.compileStatement("DELETE FROM messages WHERE room_id = ? AND message_id = ?")
                    try {
                        for (id in targetIds) {
                            deleteStmt.clearBindings()
                            deleteStmt.bindLong(1, roomId)
                            deleteStmt.bindString(2, id)
                            if (deleteStmt.executeUpdateDelete() > 0) {
                                exactRemoved.add(id)
                            }
                        }
                        val unresolvedPrivate = targetIds.filter {
                            it !in exactRemoved && MessageIdMatcher.privateDedupSignature(it) != null
                        }
                        if (unresolvedPrivate.isNotEmpty()) {
                            val extraIds = mutableListOf<String>()
                            db.rawQuery(
                                "SELECT message_id FROM messages WHERE room_id = ?",
                                arrayOf(roomIdStr),
                            ).use { cursor ->
                                while (cursor.moveToNext()) {
                                    val candidate = cursor.getString(0) ?: continue
                                    if (unresolvedPrivate.any { MessageIdMatcher.isDuplicateMessageId(candidate, it) }) {
                                        extraIds.add(candidate)
                                    }
                                }
                            }
                            for (id in extraIds) {
                                deleteStmt.clearBindings()
                                deleteStmt.bindLong(1, roomId)
                                deleteStmt.bindString(2, id)
                                deleteStmt.executeUpdateDelete()
                            }
                        }
                    } finally {
                        deleteStmt.close()
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun sanitizeMessageForDb(msg: Message): Message {
        val hasBadDirect = msg.files.any { MediaCacheManager.isInlineDataUri(it.url) || it.url.length > MediaCacheManager.MAX_SOURCE_URL_LENGTH }
        val hasBadReply = msg.replyTo?.files?.any { MediaCacheManager.isInlineDataUri(it.url) || it.url.length > MediaCacheManager.MAX_SOURCE_URL_LENGTH } == true
        if (!hasBadDirect && !hasBadReply) return msg
        return msg.copy(
            files = if (hasBadDirect) {
                msg.files.map { f ->
                    val safe = MediaCacheManager.sanitizeSourceUrl(f.url)
                    if (safe == f.url) f else f.copy(url = safe)
                }
            } else {
                msg.files
            },
            replyTo = msg.replyTo?.let { reply ->
                if (hasBadReply) {
                    reply.copy(
                        files = reply.files.map { f ->
                            val safe = MediaCacheManager.sanitizeSourceUrl(f.url)
                            if (safe == f.url) f else f.copy(url = safe)
                        },
                    )
                } else {
                    reply
                }
            },
        )
    }

    private fun loadExistingMessagesByIds(
        db: SQLiteDatabase,
        roomId: Long,
        messageIds: List<String>,
    ): Map<String, Message> {
        if (messageIds.isEmpty()) return emptyMap()
        val result = HashMap<String, Message>(messageIds.size)
        val interner = ProtocolStringPool.SessionInterner()
        for (chunk in messageIds.chunked(200)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = Array(chunk.size + 1) { idx ->
                if (idx == 0) roomId.toString() else chunk[idx - 1]
            }
            db.rawQuery(
                "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND message_id IN ($placeholders)",
                args,
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    LocalCacheCodec.decodeMessage(cursor.getString(1), interner)?.let { result[id] = it }
                }
            }
        }
        return result
    }

    fun loadMessagesByIdsLocal(roomId: Long, messageIds: Collection<String>): Map<String, Message> {
        val ids = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (ids.isEmpty()) return emptyMap()
        return runCatching {
            loadExistingMessagesByIds(readableDatabase, roomId, ids)
        }.getOrDefault(emptyMap())
    }

    private fun prepareMergedDbMessages(
        db: SQLiteDatabase,
        roomId: Long,
        messages: List<Message>,
    ): List<PreparedDbMessage> {
        var imageIds: MutableList<String>? = null
        var seenImageIds: HashSet<String>? = null
        var hasPersistable = false
        for (msg in messages) {
            if (msg.id.isBlank() || msg.id.startsWith("pending-")) continue
            hasPersistable = true
            if (msg.files.any { it.isImage } || (msg.deleted && !msg.reveal)) {
                val seen = seenImageIds ?: HashSet<String>().also { seenImageIds = it }
                if (seen.add(msg.id)) {
                    (imageIds ?: ArrayList<String>().also { imageIds = it }).add(msg.id)
                }
            }
        }
        if (!hasPersistable) return emptyList()
        val idsToLookup = imageIds
        val existingById = if (!idsToLookup.isNullOrEmpty()) {
            runCatching { loadExistingMessagesByIds(db, roomId, idsToLookup) }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
        val mergedMessages = if (existingById.isEmpty()) {
            messages
        } else {
            messages.map { msg ->
                val existing = existingById[msg.id]
                if (existing != null) {
                    RecallInfoFormatter.preserveRevealedState(
                        incoming = MessageVisualClassifier.preserveRichFileMetadata(msg, existing),
                        existing = existing,
                    )
                } else {
                    msg
                }
            }
        }
        return prepareDbMessages(roomId, mergedMessages)
    }

    private fun insertMessagesIntoDb(db: SQLiteDatabase, roomId: Long, messages: List<Message>) {
        val prepared = prepareMergedDbMessages(db, roomId, messages)
        if (prepared.isEmpty()) return
        insertPreparedMessagesIntoDb(db, prepared)
    }

    private fun insertPreparedMessagesIntoDb(db: SQLiteDatabase, prepared: List<PreparedDbMessage>) {
        val stmt = db.compileStatement(
            "INSERT OR REPLACE INTO messages(room_id, message_id, sender_id, time, deleted, has_image, content, payload_json) VALUES(?, ?, ?, ?, ?, ?, ?, ?)",
        )
        try {
            for (row in prepared) {
                stmt.clearBindings()
                stmt.bindLong(1, row.roomId)
                stmt.bindString(2, row.messageId)
                stmt.bindLong(3, row.senderId)
                stmt.bindLong(4, row.time)
                stmt.bindLong(5, row.deleted.toLong())
                stmt.bindLong(6, row.hasImage.toLong())
                stmt.bindString(7, row.content)
                stmt.bindString(8, row.payloadJson)
                stmt.executeInsert()
            }
        } finally {
            stmt.close()
        }
    }

    fun loadRecentMessages(roomId: Long, limit: Int = 60): List<Message> = runCatching {
        loadRecentMessagesFromDb(readableDatabase, roomId, limit)
    }.getOrDefault(emptyList())

    private fun loadRecentMessagesFromDb(db: SQLiteDatabase, roomId: Long, limit: Int): List<Message> {
        val list = ArrayList<Message>(limit)
        val interner = ProtocolStringPool.SessionInterner()
        db.rawQuery(
            "SELECT payload_json FROM messages WHERE room_id = ? ORDER BY time DESC, message_id DESC LIMIT ?",
            arrayOf(roomId.toString(), limit.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                LocalCacheCodec.decodeMessage(cursor.getString(0), interner)?.let(list::add)
            }
        }
        list.reverse()
        return list
    }

    fun loadMessagesInRange(
        roomId: Long,
        startTimeMs: Long,
        endTimeMs: Long? = null,
        maxRows: Int = MAX_RANGE_MESSAGES,
    ): List<Message> = runCatching {
        val db = readableDatabase
        val safeLimit = maxRows.coerceAtLeast(1)
        val list = ArrayList<Message>(minOf(safeLimit, 256))
        val interner = ProtocolStringPool.SessionInterner()
        val cursor = if (endTimeMs != null) {
            db.rawQuery(
                "SELECT payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND time >= ? AND time <= ? ORDER BY time ASC, message_id ASC LIMIT ?",
                arrayOf(roomId.toString(), startTimeMs.toString(), endTimeMs.toString(), safeLimit.toString()),
            )
        } else {
            db.rawQuery(
                "SELECT payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND time >= ? ORDER BY time ASC, message_id ASC LIMIT ?",
                arrayOf(roomId.toString(), startTimeMs.toString(), safeLimit.toString()),
            )
        }
        cursor.use { c ->
            while (c.moveToNext()) {
                LocalCacheCodec.decodeMessage(c.getString(0), interner)?.let(list::add)
            }
        }
        list
    }.getOrDefault(emptyList())

    fun loadMessagesSinceMessageId(
        roomId: Long,
        anchorMessageId: String,
    ): List<Message>? = runCatching {
        if (anchorMessageId.isBlank()) return@runCatching null
        val db = readableDatabase
        val anchorTime = db.rawQuery(
            "SELECT time FROM messages WHERE room_id = ? AND message_id = ? LIMIT 1",
            arrayOf(roomId.toString(), anchorMessageId),
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else null } ?: return@runCatching null
        loadMessagesInRange(roomId, anchorTime, null)
    }.getOrNull()

    fun loadMessagesBefore(
        roomId: Long,
        beforeTime: Long,
        excludeIds: Set<String> = emptySet(),
        limit: Int = 40,
        beforeId: String? = null,
    ): List<Message> = runCatching {
        val db = readableDatabase
        val fetchLimit = limit + excludeIds.size.coerceAtMost(50)
        val list = ArrayList<Message>(limit)
        val (sql, args) = if (!beforeId.isNullOrBlank()) {
            "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND (time, message_id) < (?, ?) ORDER BY time DESC, message_id DESC LIMIT ?" to
                arrayOf(roomId.toString(), beforeTime.toString(), beforeId, fetchLimit.toString())
        } else {
            "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND time <= ? ORDER BY time DESC, message_id DESC LIMIT ?" to
                arrayOf(roomId.toString(), beforeTime.toString(), fetchLimit.toString())
        }
        val interner = ProtocolStringPool.SessionInterner()
        db.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext() && list.size < limit) {
                val msgId = cursor.getString(0)
                if (msgId in excludeIds) continue
                LocalCacheCodec.decodeMessage(cursor.getString(1), interner)?.let(list::add)
            }
        }
        list.reverse()
        list
    }.getOrDefault(emptyList())

    fun loadMessagesAfter(
        roomId: Long,
        afterTime: Long,
        afterId: String,
        excludeIds: Set<String> = emptySet(),
        limit: Int = 30,
    ): List<Message> = runCatching {
        val db = readableDatabase
        val fetchLimit = limit + excludeIds.size.coerceAtMost(50)
        val list = ArrayList<Message>(limit)
        val interner = ProtocolStringPool.SessionInterner()
        db.rawQuery(
            "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND (time, message_id) > (?, ?) ORDER BY time ASC, message_id ASC LIMIT ?",
            arrayOf(roomId.toString(), afterTime.toString(), afterId, fetchLimit.toString()),
        ).use { cursor ->
            while (cursor.moveToNext() && list.size < limit) {
                val msgId = cursor.getString(0)
                if (msgId in excludeIds) continue
                LocalCacheCodec.decodeMessage(cursor.getString(1), interner)?.let(list::add)
            }
        }
        list
    }.getOrDefault(emptyList())

    fun loadMessagesAround(
        roomId: Long,
        messageId: String,
        before: Int = 25,
        after: Int = 25,
    ): List<Message> = runCatching {
        val db = readableDatabase
        var resolvedId = messageId
        var targetTime = 0L
        var targetMsg: Message? = null
        db.rawQuery(
            "SELECT time, payload_json FROM messages WHERE room_id = ? AND message_id = ? LIMIT 1",
            arrayOf(roomId.toString(), messageId),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                targetTime = cursor.getLong(0)
                targetMsg = LocalCacheCodec.decodeMessage(cursor.getString(1))
            }
        }
        if (targetMsg == null && MessageIdMatcher.isBase64MessageId(messageId)) {
            // 离线回退时，回复预览里的 Milky ID 可能和本地缓存的真实消息 ID 在发送者/isSelf 上不一致
            var matchedId: String? = null
            db.rawQuery(
                "SELECT message_id FROM messages WHERE room_id = ? ORDER BY time DESC, message_id DESC",
                arrayOf(roomId.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val candidateId = cursor.getString(0)
                    if (MessageIdMatcher.isEquivalent(candidateId, messageId)) {
                        matchedId = candidateId
                        break
                    }
                }
            }
            if (matchedId != null) {
                resolvedId = matchedId
                db.rawQuery(
                    "SELECT time, payload_json FROM messages WHERE room_id = ? AND message_id = ? LIMIT 1",
                    arrayOf(roomId.toString(), resolvedId),
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        targetTime = cursor.getLong(0)
                        targetMsg = LocalCacheCodec.decodeMessage(cursor.getString(1))
                    }
                }
            }
        }
        val target = targetMsg ?: return@runCatching emptyList()
        val exclude = setOf(resolvedId)
        val older = if (before > 0) {
            loadMessagesBefore(roomId, targetTime, exclude, before, beforeId = resolvedId)
        } else {
            emptyList()
        }
        val newer = if (after > 0) {
            loadMessagesAfter(roomId, targetTime, resolvedId, exclude, after)
        } else {
            emptyList()
        }
        ArrayList<Message>(older.size + 1 + newer.size).apply {
            addAll(older)
            add(target)
            addAll(newer)
        }
    }.getOrDefault(emptyList())

    fun searchMessagesLocal(
        roomId: Long,
        keyword: String,
        senderId: Long? = null,
        startTime: Long? = null,
        endTime: Long? = null,
        limit: Int = 50,
        offset: Int = 0,
    ): List<Message> {
        val clean = keyword.trim()
        if (clean.isEmpty() && senderId == null && startTime == null && endTime == null) {
            return emptyList()
        }
        return runCatching {
            val db = readableDatabase
            val clauses = mutableListOf("deleted = 0")
            val args = mutableListOf<String>()
            if (roomId != 0L) {
                clauses.add("room_id = ?")
                args.add(roomId.toString())
            }
            if (clean.isNotEmpty()) {
                val escaped = clean
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_")
                clauses.add("content LIKE ? ESCAPE '\\'")
                args.add("%$escaped%")
            }
            if (senderId != null) {
                clauses.add("sender_id = ?")
                args.add(senderId.toString())
            }
            if (startTime != null) {
                clauses.add("time >= ?")
                args.add(startTime.toString())
            }
            if (endTime != null) {
                clauses.add("time <= ?")
                args.add(endTime.toString())
            }
            args.add(limit.coerceAtLeast(1).toString())
            args.add(offset.coerceAtLeast(0).toString())
            val sql = "SELECT payload_json FROM messages WHERE ${clauses.joinToString(" AND ")} ORDER BY time DESC LIMIT ? OFFSET ?"
            val list = ArrayList<Message>()
            val interner = ProtocolStringPool.SessionInterner()
            db.rawQuery(sql, args.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    LocalCacheCodec.decodeMessage(cursor.getString(0), interner)?.let(list::add)
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun searchMessageRoomSummariesLocal(
        keyword: String,
        senderId: Long? = null,
        startTime: Long? = null,
        endTime: Long? = null,
    ): List<RoomMessageCountSummary> {
        val clean = keyword.trim()
        if (clean.isEmpty() && senderId == null && startTime == null && endTime == null) {
            return emptyList()
        }
        return runCatching {
            val db = readableDatabase
            val clauses = mutableListOf("deleted = 0")
            val args = mutableListOf<String>()
            if (clean.isNotEmpty()) {
                val escaped = clean
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_")
                clauses.add("content LIKE ? ESCAPE '\\'")
                args.add("%$escaped%")
            }
            if (senderId != null) {
                clauses.add("sender_id = ?")
                args.add(senderId.toString())
            }
            if (startTime != null) {
                clauses.add("time >= ?")
                args.add(startTime.toString())
            }
            if (endTime != null) {
                clauses.add("time <= ?")
                args.add(endTime.toString())
            }
            val sql = "SELECT room_id, COUNT(*) AS cnt, MAX(time) AS max_time FROM messages " +
                "WHERE ${clauses.joinToString(" AND ")} GROUP BY room_id ORDER BY max_time DESC"
            val summaries = ArrayList<RoomMessageCountSummary>()
            db.rawQuery(sql, args.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    val rid = cursor.getLong(0)
                    val cnt = cursor.getInt(1)
                    val maxTime = cursor.getLong(2)
                    if (cnt > 0) {
                        summaries.add(
                            RoomMessageCountSummary(
                                roomId = rid,
                                totalCount = cnt,
                                latestTime = maxTime,
                                isExact = true,
                            ),
                        )
                    }
                }
            }
            summaries
        }.getOrDefault(emptyList())
    }

    fun countMessagesLocal(
        roomId: Long,
        keyword: String,
        senderId: Long? = null,
        startTime: Long? = null,
        endTime: Long? = null,
    ): Int {
        val clean = keyword.trim()
        if (roomId == 0L || (clean.isEmpty() && senderId == null && startTime == null && endTime == null)) {
            return 0
        }
        return runCatching {
            val db = readableDatabase
            val clauses = mutableListOf("deleted = 0", "room_id = ?")
            val args = mutableListOf(roomId.toString())
            if (clean.isNotEmpty()) {
                val escaped = clean
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_")
                clauses.add("content LIKE ? ESCAPE '\\'")
                args.add("%$escaped%")
            }
            if (senderId != null) {
                clauses.add("sender_id = ?")
                args.add(senderId.toString())
            }
            if (startTime != null) {
                clauses.add("time >= ?")
                args.add(startTime.toString())
            }
            if (endTime != null) {
                clauses.add("time <= ?")
                args.add(endTime.toString())
            }
            val sql = "SELECT COUNT(*) FROM messages WHERE ${clauses.joinToString(" AND ")}"
            db.rawQuery(sql, args.toTypedArray()).use { cursor ->
                if (cursor.moveToNext()) cursor.getInt(0) else 0
            }
        }.getOrDefault(0)
    }

    fun loadImageMessagesLocal(roomId: Long, offset: Int, limit: Int = 20): List<Message> = runCatching {
        val db = readableDatabase
        val list = ArrayList<Message>(limit)
        val interner = ProtocolStringPool.SessionInterner()
        db.rawQuery(
            "SELECT payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND has_image = 1 ORDER BY time DESC LIMIT ? OFFSET ?",
            arrayOf(roomId.toString(), limit.toString(), offset.coerceAtLeast(0).toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                LocalCacheCodec.decodeMessage(cursor.getString(0), interner)?.let(list::add)
            }
        }
        list
    }.getOrDefault(emptyList())

    fun loadMessagesBySenderLocal(
        roomId: Long,
        senderId: Long,
        offset: Int,
        limit: Int = 20,
    ): List<Message> = runCatching {
        val db = readableDatabase
        val list = ArrayList<Message>(limit)
        val interner = ProtocolStringPool.SessionInterner()
        db.rawQuery(
            "SELECT payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND sender_id = ? ORDER BY time DESC LIMIT ? OFFSET ?",
            arrayOf(roomId.toString(), senderId.toString(), limit.toString(), offset.coerceAtLeast(0).toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                LocalCacheCodec.decodeMessage(cursor.getString(0), interner)?.let(list::add)
            }
        }
        list
    }.getOrDefault(emptyList())

    fun loadMessageCalendarDaysLocal(roomId: Long): List<ChatCalendarDaySummary> = runCatching {
        val db = readableDatabase
        class MutableLocalDay(
            val epochDay: Long,
            var firstMessageId: String,
            var firstTime: Long,
            var count: Int,
            var previewImageUrl: String? = null,
            var previewMessageId: String? = null,
            var previewFileId: String? = null,
        )

        val dayMap = LinkedHashMap<Long, MutableLocalDay>()
        db.rawQuery(
            "SELECT message_id, time FROM messages WHERE room_id = ? AND deleted = 0 AND time > 0 ORDER BY time ASC, message_id ASC",
            arrayOf(roomId.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val msgId = cursor.getString(0) ?: continue
                val time = cursor.getLong(1)
                if (time <= 0L || msgId.isBlank()) continue
                val epochDay = ChatDateFormatter.epochDayOf(time)
                val existing = dayMap[epochDay]
                if (existing == null) {
                    dayMap[epochDay] = MutableLocalDay(
                        epochDay = epochDay,
                        firstMessageId = msgId,
                        firstTime = time,
                        count = 1,
                    )
                } else {
                    existing.count += 1
                }
            }
        }
        if (dayMap.isEmpty()) return@runCatching emptyList()
        db.rawQuery(
            "SELECT message_id, time, payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND has_image = 1 AND time > 0 ORDER BY time DESC, message_id DESC LIMIT 600",
            arrayOf(roomId.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val msgId = cursor.getString(0) ?: continue
                val time = cursor.getLong(1)
                val epochDay = ChatDateFormatter.epochDayOf(time)
                val day = dayMap[epochDay] ?: continue
                if (!day.previewImageUrl.isNullOrBlank()) continue
                val decoded = LocalCacheCodec.decodeMessage(cursor.getString(2)) ?: continue
                val photo = ChatCalendarPolicy.pickPreviewImage(decoded.files) ?: continue
                day.previewImageUrl = photo.url
                day.previewMessageId = msgId
                day.previewFileId = photo.fid?.takeIf { it.isNotBlank() }
            }
        }
        dayMap.values
            .sortedBy { it.epochDay }
            .map { d ->
                ChatCalendarDaySummary(
                    epochDay = d.epochDay,
                    firstMessageId = d.firstMessageId,
                    firstTime = d.firstTime,
                    count = d.count,
                    previewImageUrl = d.previewImageUrl,
                    previewMessageId = d.previewMessageId,
                    previewFileId = d.previewFileId,
                )
            }
    }.getOrDefault(emptyList())

    fun findFirstMessageIdInRangeLocal(
        roomId: Long,
        startTimeMs: Long,
        endTimeMs: Long,
    ): String? = runCatching {
        readableDatabase.rawQuery(
            "SELECT message_id FROM messages WHERE room_id = ? AND deleted = 0 AND time >= ? AND time <= ? ORDER BY time ASC, message_id ASC LIMIT 1",
            arrayOf(roomId.toString(), startTimeMs.toString(), endTimeMs.toString()),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull()

    fun databaseStats(): DatabaseStats = runCatching {
        var msgCount = 0
        var roomCount = 0
        readableDatabase.rawQuery("SELECT COUNT(*), COUNT(DISTINCT room_id) FROM messages", null).use { cursor ->
            if (cursor.moveToFirst()) {
                msgCount = cursor.getInt(0)
                roomCount = cursor.getInt(1)
            }
        }
        val dbFile = appContext.getDatabasePath(dbFileName)
        val totalBytes = listOf(
            dbFile,
            File("${dbFile.path}-wal"),
            File("${dbFile.path}-shm"),
        ).sumOf { if (it.exists()) it.length() else 0L }
        DatabaseStats(dbBytes = totalBytes, messageCount = msgCount, roomCount = roomCount)
    }.getOrDefault(DatabaseStats(dbBytes = 0L, messageCount = 0, roomCount = 0))

    fun clearChatDatabase() {
        runCatching {
            val db = writableDatabase
            db.delete("kv_cache", null, null)
            db.delete("messages", null, null)
            runCatching { db.execSQL("VACUUM") }
        }
    }

    fun clearAll() {
        runCatching {
            val db = writableDatabase
            db.delete("kv_cache", null, null)
            db.delete("messages", null, null)
            db.delete("media_cache_index", null, null)
            db.delete("media_probe_cache", null, null)
            runCatching { db.execSQL("VACUUM") }
        }
    }

    fun upsertMediaEntry(entry: MediaCacheEntry) {
        runCatching {
            val safeSourceUrl = MediaCacheManager.sanitizeSourceUrl(entry.sourceUrl)
            val values = ContentValues().apply {
                put("cache_key", entry.cacheKey)
                put("room_id", entry.roomId)
                put("message_id", entry.messageId)
                put("category", entry.category.id)
                put("local_path", entry.localPath)
                put("file_name", entry.fileName)
                put("mime_type", entry.mimeType)
                put("source_url", safeSourceUrl)
                put("size_bytes", entry.sizeBytes)
                put("created_at", entry.createdAt)
                put("last_accessed_at", entry.lastAccessedAt)
            }
            writableDatabase.insertWithOnConflict("media_cache_index", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun getMediaEntry(cacheKey: String): MediaCacheEntry? = runCatching {
        readableDatabase.rawQuery(
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE cache_key = ? LIMIT 1",
            arrayOf(cacheKey),
        ).use { cursor ->
            if (cursor.moveToFirst()) readMediaEntry(cursor) else null
        }
    }.getOrNull()

    fun getMediaEntryByUrl(url: String): MediaCacheEntry? {
        if (url.isBlank() || MediaCacheManager.isInlineDataUri(url) || url.length > MediaCacheManager.MAX_SOURCE_URL_LENGTH) return null
        return runCatching {
            readableDatabase.rawQuery(
                "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE source_url = ? ORDER BY last_accessed_at DESC LIMIT 1",
                arrayOf(url),
            ).use { cursor ->
                if (cursor.moveToFirst()) readMediaEntry(cursor) else null
            }
        }.getOrNull()
    }

    fun getNonDerivedMediaEntryByUrl(url: String): MediaCacheEntry? {
        if (url.isBlank() || MediaCacheManager.isInlineDataUri(url) || url.length > MediaCacheManager.MAX_SOURCE_URL_LENGTH) return null
        return runCatching {
            readableDatabase.rawQuery(
                SQL_GET_NON_DERIVED_MEDIA_BY_URL,
                arrayOf(url),
            ).use { cursor ->
                if (cursor.moveToFirst()) readMediaEntry(cursor) else null
            }
        }.getOrNull()
    }

    fun hasOtherMediaEntryForLocalPath(localPath: String, excludeCacheKey: String? = null): Boolean {
        if (localPath.isBlank()) return false
        return runCatching {
            val cursor = if (excludeCacheKey.isNullOrBlank()) {
                readableDatabase.rawQuery(
                    SQL_HAS_MEDIA_FOR_LOCAL_PATH,
                    arrayOf(localPath),
                )
            } else {
                readableDatabase.rawQuery(
                    SQL_HAS_OTHER_MEDIA_FOR_LOCAL_PATH,
                    arrayOf(localPath, excludeCacheKey),
                )
            }
            cursor.use { it.moveToFirst() }
        }.getOrDefault(false)
    }

    fun listMediaEntriesByLocalPath(localPath: String): List<MediaCacheEntry> {
        if (localPath.isBlank()) return emptyList()
        return runCatching {
            val list = ArrayList<MediaCacheEntry>(2)
            readableDatabase.rawQuery(
                SQL_LIST_MEDIA_BY_LOCAL_PATH,
                arrayOf(localPath),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(readMediaEntry(cursor))
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun touchMediaEntry(cacheKey: String, nowMs: Long) {
        runCatching {
            val values = ContentValues(1).apply {
                put("last_accessed_at", nowMs)
            }
            writableDatabase.update("media_cache_index", values, "cache_key = ?", arrayOf(cacheKey))
        }
    }

    fun touchMediaEntriesBatch(touches: Map<String, Long>) {
        if (touches.isEmpty()) return
        if (touches.size == 1) {
            val entry = touches.entries.first()
            touchMediaEntry(entry.key, entry.value)
            return
        }
        runCatching {
            val db = writableDatabase
            db.beginTransactionNonExclusive()
            try {
                val stmt = db.compileStatement("UPDATE media_cache_index SET last_accessed_at = ? WHERE cache_key = ?")
                try {
                    for ((key, ts) in touches) {
                        stmt.clearBindings()
                        stmt.bindLong(1, ts)
                        stmt.bindString(2, key)
                        stmt.executeUpdateDelete()
                    }
                } finally {
                    stmt.close()
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    fun deleteMediaEntries(cacheKeys: Collection<String>) {
        if (cacheKeys.isEmpty()) return
        val keyList = if (cacheKeys is List<String>) cacheKeys else cacheKeys.toList()
        runCatching {
            val db = writableDatabase
            db.beginTransactionNonExclusive()
            try {
                for (chunk in keyList.chunked(200)) {
                    val placeholders = chunk.joinToString(",") { "?" }
                    db.delete("media_cache_index", "cache_key IN ($placeholders)", chunk.toTypedArray())
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    fun listAllMediaEntries(): List<MediaCacheEntry> = runCatching {
        val list = ArrayList<MediaCacheEntry>()
        readableDatabase.rawQuery(
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(readMediaEntry(cursor))
            }
        }
        list
    }.getOrDefault(emptyList())

    fun listMediaEntriesByCategories(categories: Set<MediaCacheCategory>): List<MediaCacheEntry> {
        if (categories.isEmpty()) return emptyList()
        val placeholders = categories.joinToString(",") { "?" }
        val args = categories.map { it.id }.toTypedArray()
        return runCatching {
            val list = ArrayList<MediaCacheEntry>()
            readableDatabase.rawQuery(
                "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE category IN ($placeholders)",
                args,
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(readMediaEntry(cursor))
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun listMediaEntriesByRoom(
        roomId: Long,
        categories: Set<MediaCacheCategory>? = null,
    ): List<MediaCacheEntry> = runCatching {
        val list = ArrayList<MediaCacheEntry>()
        val (sql, args) = if (categories.isNullOrEmpty()) {
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE room_id = ?" to
                arrayOf(roomId.toString())
        } else {
            val placeholders = categories.joinToString(",") { "?" }
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE room_id = ? AND category IN ($placeholders)" to
                (listOf(roomId.toString()) + categories.map { it.id }).toTypedArray()
        }
        readableDatabase.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(readMediaEntry(cursor))
            }
        }
        list
    }.getOrDefault(emptyList())

    fun clearAllMediaEntries() {
        runCatching {
            writableDatabase.delete("media_cache_index", null, null)
            writableDatabase.delete("media_probe_cache", null, null)
        }
    }

    fun upsertMediaProbe(info: RemoteImageProbeInfo) {
        if (info.identity.isBlank()) return
        runCatching {
            val values = ContentValues(5).apply {
                put("identity", info.identity)
                put("is_gif", if (info.isGif) 1 else 0)
                put("content_length", info.contentLengthBytes ?: -1L)
                put("exceeds_limit", if (info.exceedsAutoDownloadGifLimit) 1 else 0)
                put("updated_at", info.updatedAtMs)
            }
            writableDatabase.insertWithOnConflict("media_probe_cache", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun getMediaProbe(identity: String): RemoteImageProbeInfo? {
        if (identity.isBlank()) return null
        return runCatching {
            readableDatabase.rawQuery(
                "SELECT identity, is_gif, content_length, exceeds_limit, updated_at FROM media_probe_cache WHERE identity = ? LIMIT 1",
                arrayOf(identity),
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    val rawLen = cursor.getLong(2)
                    RemoteImageProbeInfo(
                        identity = cursor.getString(0),
                        isGif = cursor.getInt(1) != 0,
                        contentLengthBytes = rawLen.takeIf { it > 0L },
                        exceedsAutoDownloadGifLimit = cursor.getInt(3) != 0,
                        updatedAtMs = cursor.getLong(4),
                    )
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    fun listAllMediaProbes(limit: Int = MAX_MEDIA_PROBE_ROWS): List<RemoteImageProbeInfo> = runCatching {
        val list = ArrayList<RemoteImageProbeInfo>()
        readableDatabase.rawQuery(
            "SELECT identity, is_gif, content_length, exceeds_limit, updated_at FROM media_probe_cache ORDER BY updated_at DESC LIMIT ?",
            arrayOf(limit.coerceAtLeast(1).toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val rawLen = cursor.getLong(2)
                list.add(
                    RemoteImageProbeInfo(
                        identity = cursor.getString(0),
                        isGif = cursor.getInt(1) != 0,
                        contentLengthBytes = rawLen.takeIf { it > 0L },
                        exceedsAutoDownloadGifLimit = cursor.getInt(3) != 0,
                        updatedAtMs = cursor.getLong(4),
                    ),
                )
            }
        }
        list
    }.getOrDefault(emptyList())

    fun pruneMediaProbesIfNeeded(maxRows: Int = MAX_MEDIA_PROBE_ROWS) {
        runCatching {
            writableDatabase.execSQL(
                """
                DELETE FROM media_probe_cache
                WHERE identity NOT IN (
                    SELECT identity FROM media_probe_cache ORDER BY updated_at DESC LIMIT ?
                )
                """.trimIndent(),
                arrayOf(maxRows.coerceAtLeast(100)),
            )
        }
    }

    fun clearAllMediaProbes() {
        runCatching {
            writableDatabase.delete("media_probe_cache", null, null)
        }
    }

    private fun readMediaEntry(cursor: Cursor): MediaCacheEntry = MediaCacheEntry(
        cacheKey = cursor.getString(0),
        roomId = cursor.getLong(1),
        messageId = cursor.getString(2),
        category = MediaCacheCategory.fromId(cursor.getString(3)),
        localPath = cursor.getString(4),
        fileName = cursor.getString(5),
        mimeType = cursor.getString(6),
        sourceUrl = cursor.getString(7),
        sizeBytes = cursor.getLong(8),
        createdAt = cursor.getLong(9),
        lastAccessedAt = cursor.getLong(10),
    )

    fun flushCloseBatch(
        rooms: List<Room>?,
        drafts: Map<Long, String>?,
        messagesByRoom: Map<Long, List<Message>>,
        draftRecords: Map<Long, LocalDraftRecord>? = null,
    ) {
        runCatching {
            val kvEntries = LinkedHashMap<String, String>(3)
            if (!rooms.isNullOrEmpty()) {
                kvEntries[KEY_ROOMS] = LocalCacheCodec.encodeRooms(rooms.filterNot { AiAssistantIds.isAiAssistantRoom(it.roomId) })
            }
            if (draftRecords != null) {
                kvEntries[KEY_DRAFT_RECORDS] = ChatDraftCodec.encodeLocalRecords(draftRecords)
                kvEntries[KEY_DRAFTS] = LocalCacheCodec.encodeDrafts(ChatDraftCodec.toPlainDraftTextMap(draftRecords))
            } else if (!drafts.isNullOrEmpty()) {
                kvEntries[KEY_DRAFTS] = LocalCacheCodec.encodeDrafts(drafts)
            }
            val readDb = readableDatabase
            val allPrepared = ArrayList<PreparedDbMessage>()
            for ((roomId, batch) in messagesByRoom) {
                if (batch.isEmpty()) continue
                val prepared = prepareMergedDbMessages(readDb, roomId, batch)
                if (prepared.isNotEmpty()) allPrepared.addAll(prepared)
            }
            if (kvEntries.isEmpty() && allPrepared.isEmpty()) return
            val db = writableDatabase
            val now = System.currentTimeMillis()
            db.beginTransactionNonExclusive()
            try {
                if (kvEntries.isNotEmpty()) {
                    val kvStmt = db.compileStatement(
                        "INSERT OR REPLACE INTO kv_cache(k, v, updated_at) VALUES(?, ?, ?)",
                    )
                    try {
                        for ((k, v) in kvEntries) {
                            kvStmt.clearBindings()
                            kvStmt.bindString(1, k)
                            kvStmt.bindString(2, v)
                            kvStmt.bindLong(3, now)
                            kvStmt.executeInsert()
                        }
                    } finally {
                        kvStmt.close()
                    }
                }
                if (allPrepared.isNotEmpty()) {
                    insertPreparedMessagesIntoDb(db, allPrepared)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    fun loadAiAssistantSnapshot(): AiAssistantSyncSnapshot? = runCatching {
        readableDatabase.rawQuery(
            "SELECT v FROM kv_cache WHERE k = ? LIMIT 1",
            arrayOf(KEY_AI_ASSISTANT_SNAPSHOT),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val raw = cursor.getString(0)
                if (!raw.isNullOrBlank()) AiAssistantCodec.decodeSnapshot(JSONObject(raw)) else null
            } else {
                null
            }
        }
    }.getOrNull()

    fun saveAiAssistantSnapshot(snapshot: AiAssistantSyncSnapshot) {
        saveKv(KEY_AI_ASSISTANT_SNAPSHOT, AiAssistantCodec.encodeSnapshot(snapshot).toString())
    }

    private fun saveKv(key: String, value: String) {
        runCatching {
            val values = ContentValues(3).apply {
                put("k", key)
                put("v", value)
                put("updated_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("kv_cache", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    companion object {
        const val DB_NAME = "hikaria_cache.db"
        internal const val DB_VERSION = 9
        private const val DEFAULT_MMAP_SIZE_BYTES = 8L * 1024L * 1024L
        internal const val MAX_RANGE_MESSAGES = 5_000
        private const val MAX_MEDIA_PROBE_ROWS = 4096
        private const val MAX_MESSAGE_PAYLOAD_LENGTH = 524_288
        private const val KEY_ROOMS = "rooms"
        private const val KEY_CHAT_GROUPS = "chat_groups"
        private const val KEY_CONTACTS = "contacts"
        private const val KEY_DRAFTS = "drafts"
        private const val KEY_DRAFT_RECORDS = "draft_records"
        private const val KEY_ROAMING_STAMPS = "roaming_stamps"
        private const val KEY_AI_ASSISTANT_SNAPSHOT = "ai_assistant_snapshot"
        private const val INITIAL_HYDRATE_ROOMS = 8
        private const val INITIAL_MEMORY_MESSAGES_PER_ROOM = 30
        internal const val SQL_GET_NON_DERIVED_MEDIA_BY_URL =
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at " +
                "FROM media_cache_index " +
                "WHERE source_url = ? AND cache_key NOT LIKE '%:thumb720' AND cache_key NOT LIKE '%:vposter' " +
                "ORDER BY last_accessed_at DESC LIMIT 1"
        internal const val SQL_HAS_MEDIA_FOR_LOCAL_PATH =
            "SELECT 1 FROM media_cache_index WHERE local_path = ? LIMIT 1"
        internal const val SQL_HAS_OTHER_MEDIA_FOR_LOCAL_PATH =
            "SELECT 1 FROM media_cache_index WHERE local_path = ? AND cache_key != ? LIMIT 1"
        internal const val SQL_LIST_MEDIA_BY_LOCAL_PATH =
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at " +
                "FROM media_cache_index WHERE local_path = ?"

        internal fun planMediaCacheV9Repair(
            entries: List<MediaCacheEntry>,
            mediaRootDir: File?,
        ): MediaCacheRepairPlan {
            if (entries.isEmpty()) {
                return MediaCacheRepairPlan(emptySet(), emptySet())
            }
            val keysToDelete = LinkedHashSet<String>()

            // (a) Delete all orphaned pending_* rows.
            for (entry in entries) {
                if (MediaCacheKey.isPendingCacheKey(entry.cacheKey)) {
                    keysToDelete.add(entry.cacheKey)
                }
            }

            // (b) Delete any row whose disk file is missing/empty or has a sizeBytes mismatch.
            val diskSizeCache = HashMap<String, Long>()
            for (entry in entries) {
                if (entry.cacheKey in keysToDelete) continue
                if (entry.localPath.isBlank()) {
                    keysToDelete.add(entry.cacheKey)
                    continue
                }
                if (mediaRootDir != null) {
                    val actualSize = diskSizeCache.getOrPut(entry.localPath) {
                        val file = File(mediaRootDir, entry.localPath)
                        if (file.exists() && file.isFile) file.length() else -1L
                    }
                    if (actualSize <= 0L || (entry.sizeBytes > 0L && actualSize != entry.sizeBytes)) {
                        keysToDelete.add(entry.cacheKey)
                    }
                }
            }

            val remainingAfterB = entries.filter { it.cacheKey !in keysToDelete }

            // (c) Run shared poisoned alias detector on remaining rows.
            if (remainingAfterB.isNotEmpty()) {
                keysToDelete.addAll(MediaCacheKey.selectPoisonedAliasKeys(remainingAfterB))
            }

            val remainingAfterC = remainingAfterB.filter { it.cacheKey !in keysToDelete }
            val remainingByKey = remainingAfterC.associateBy { it.cacheKey }

            // (d) Self-heal already-poisoned HTTP-backed msg:* rows whose localPath is unowned
            // by ANY remaining row in the table (catches both same-size overwrites and single-row
            // mis-aliases without touching legitimate owned rows or local-only entries).
            val byLocalPath = LinkedHashMap<String, MutableList<MediaCacheEntry>>()
            for (entry in remainingAfterC) {
                byLocalPath.getOrPut(entry.localPath) { ArrayList(2) }.add(entry)
            }
            for ((localPath, group) in byLocalPath) {
                if (group.none { MediaCacheKey.matchesOwnedLocalFileName(it.cacheKey, localPath) }) {
                    for (entry in group) {
                        if (isHttpBackedMessageCacheEntry(entry)) {
                            keysToDelete.add(entry.cacheKey)
                            if (!entry.cacheKey.endsWith(":vposter")) {
                                val posterKey = MediaCacheKey.videoPosterKeyFor(entry.cacheKey)
                                val posterEntry = remainingByKey[posterKey]
                                if (posterEntry != null &&
                                    !MediaCacheKey.matchesOwnedLocalFileName(posterEntry.cacheKey, posterEntry.localPath)
                                ) {
                                    keysToDelete.add(posterKey)
                                }
                            }
                        }
                    }
                }
            }

            val survivingPaths = HashSet<String>()
            for (entry in entries) {
                if (entry.cacheKey !in keysToDelete && entry.localPath.isNotBlank()) {
                    survivingPaths.add(entry.localPath)
                }
            }
            val unreferencedPaths = LinkedHashSet<String>()
            for (entry in entries) {
                if (entry.cacheKey in keysToDelete &&
                    entry.localPath.isNotBlank() &&
                    entry.localPath !in survivingPaths
                ) {
                    unreferencedPaths.add(entry.localPath)
                }
            }
            return MediaCacheRepairPlan(
                keysToDelete = keysToDelete,
                unreferencedPathsToDelete = unreferencedPaths,
            )
        }

        internal fun deleteUnreferencedRepairFiles(
            mediaRootDir: File?,
            unreferencedPaths: Collection<String>,
        ): Int {
            if (mediaRootDir == null || unreferencedPaths.isEmpty()) return 0
            var deleted = 0
            for (relPath in unreferencedPaths) {
                if (relPath.isBlank()) continue
                val file = File(mediaRootDir, relPath)
                if (file.exists() && file.isFile && runCatching { file.delete() }.getOrDefault(false)) {
                    deleted++
                }
            }
            return deleted
        }

        private fun isHttpBackedMessageCacheEntry(entry: MediaCacheEntry): Boolean {
            if (!entry.cacheKey.startsWith("msg:")) return false
            val url = entry.sourceUrl.trim()
            return url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
        }
    }
}

internal data class MediaCacheRepairPlan(
    val keysToDelete: Set<String>,
    val unreferencedPathsToDelete: Set<String>,
)
