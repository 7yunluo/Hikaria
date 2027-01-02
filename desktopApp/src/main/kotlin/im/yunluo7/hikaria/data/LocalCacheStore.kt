// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.ai.AiAssistantCodec
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiAssistantSyncSnapshot
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageButton
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.StickerItem
import im.yunluo7.hikaria.protocol.ChatCalendarDaySummary
import im.yunluo7.hikaria.protocol.ChatCalendarPolicy
import im.yunluo7.hikaria.protocol.ChatDateFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet

data class CachedSnapshot(
    val rooms: List<Room> = emptyList(),
    val chatGroups: List<ChatGroup> = emptyList(),
    val contacts: List<ContactItem> = emptyList(),
    val messagesByRoom: Map<Long, List<Message>> = emptyMap(),
    val drafts: Map<Long, String> = emptyMap(),
    val draftRecords: Map<Long, LocalDraftRecord> = emptyMap(),
    val roamingStamps: List<StickerItem> = emptyList(),
)

object LocalCacheCodec {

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
                    put("mention", room.mention.name)
                    room.atMessageId?.let { put("atMessageId", it) }
                    put("memberCount", room.memberCount)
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

    private fun JSONObject.optNullableLong(key: String): Long? {
        val raw = opt(key) ?: return null
        if (raw === JSONObject.NULL) return null
        return when (raw) {
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull()
            else -> null
        }
    }

    private fun JSONObject.optNullableInt(key: String): Int? {
        val raw = opt(key) ?: return null
        if (raw === JSONObject.NULL) return null
        return when (raw) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull()
            else -> null
        }
    }

    private fun JSONObject.optNullableBoolean(key: String): Boolean? {
        val raw = opt(key) ?: return null
        if (raw === JSONObject.NULL) return null
        return when (raw) {
            is Boolean -> raw
            is String -> raw.toBooleanStrictOrNull()
            else -> null
        }
    }

    private fun JSONObject.optNonEmptyString(key: String): String? {
        val raw = opt(key) ?: return null
        if (raw === JSONObject.NULL) return null
        val s = raw as? String ?: raw.toString()
        return s.takeIf { it.isNotEmpty() }
    }

    private fun JSONObject.optNonBlankString(key: String): String? {
        val raw = opt(key) ?: return null
        if (raw === JSONObject.NULL) return null
        val s = raw as? String ?: raw.toString()
        return s.takeIf { it.isNotBlank() }
    }

    fun decodeRooms(json: String): List<Room> = runCatching {
        val arr = JSONArray(json)
        val len = arr.length()
        if (len == 0) return@runCatching emptyList()
        buildList(len) {
            for (i in 0 until len) {
                val obj = arr.optJSONObject(i) ?: continue
                val lastObj = obj.optJSONObject("lastMessage")
                val roomId = obj.optLong("roomId", 0L)
                val isGroup = roomId < 0L
                val mention = if (isGroup) {
                    val mentionName = obj.optString("mention", MentionType.NONE.name)
                    if (mentionName == MentionType.NONE.name) {
                        MentionType.NONE
                    } else {
                        runCatching { MentionType.valueOf(mentionName) }.getOrDefault(MentionType.NONE)
                    }
                } else {
                    MentionType.NONE
                }
                val priority = obj.optInt("priority", 3).coerceIn(1, 5)
                val rawNotifyMode = obj.optNullableInt("notifyMode")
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
                        atMessageId = if (isGroup) obj.optNonEmptyString("atMessageId") else null,
                        lastMessage = LastMessage(
                            content = lastObj?.optString("content", "").orEmpty(),
                            timestamp = lastObj?.optString("timestamp", "").orEmpty(),
                            username = lastObj?.optString("username", "").orEmpty(),
                            userId = lastObj?.optNullableLong("userId"),
                        ),
                        memberCount = obj.optInt("memberCount", 0),
                        online = obj.optNullableBoolean("online"),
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
                val roomIds = buildList {
                    if (roomsArr != null) {
                        for (j in 0 until roomsArr.length()) add(roomsArr.optLong(j))
                    }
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
        buildList(len) {
            for (i in 0 until len) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    ContactItem(
                        id = obj.optLong("id", 0L),
                        name = obj.optString("name", ""),
                        remark = obj.optString("remark", ""),
                        category = obj.optString("category", ""),
                        isGroup = obj.optBoolean("isGroup", false),
                        memberCount = obj.optInt("memberCount", 0),
                        online = obj.optNullableBoolean("online"),
                        signature = obj.optString("signature", ""),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encodeMessage(msg: Message): String = messageToJson(msg).toString()

    fun decodeMessage(json: String): Message? = runCatching {
        jsonToMessage(JSONObject(json))
    }.getOrNull()

    fun encodeMessages(messages: List<Message>): String = JSONArray().apply {
        for (msg in messages) {
            put(messageToJson(msg))
        }
    }.toString()

    fun decodeMessages(json: String): List<Message> = runCatching {
        val arr = JSONArray(json)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(jsonToMessage(obj))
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
        put("isSelf", msg.isSelf)
        msg.role?.let { put("role", it) }
        msg.title?.let { put("title", it) }
        put("deleted", msg.deleted)
        if (msg.reveal) put("reveal", true)
        put("system", msg.system)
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
        put(
            "files",
            JSONArray().apply {
                for (file in msg.files) {
                    put(fileToJson(file))
                }
            },
        )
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
                            put("isClicked", reaction.isClicked)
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
        put("isFace", file.isFace)
        file.picSubType?.let { put("picSubType", it) }
        file.summary?.takeIf { it.isNotBlank() }?.let { put("summary", it) }
        if (file.waveform.isNotEmpty()) {
            put("waveform", JSONArray().apply { file.waveform.forEach { put(it) } })
        }
    }

    private fun jsonToFile(f: JSONObject): MessageFile {
        val waveArr = f.optJSONArray("waveform")
        val waveform = if (waveArr != null && waveArr.length() > 0) {
            List(waveArr.length()) { idx -> waveArr.optInt(idx, 0).coerceIn(0, 31) }
        } else {
            emptyList()
        }
        return MessageFile(
            type = f.optString("type", "application/octet-stream"),
            url = f.optString("url", ""),
            order = f.optNullableInt("order"),
            size = f.optNullableLong("size"),
            name = f.optNonEmptyString("name"),
            fid = f.optNonEmptyString("fid"),
            durationSec = f.optNullableInt("durationSec"),
            width = f.optNullableInt("width"),
            height = f.optNullableInt("height"),
            isFace = f.optBoolean("isFace", false),
            picSubType = f.optNullableInt("picSubType"),
            summary = f.optNonBlankString("summary"),
            waveform = waveform,
        )
    }

    private fun jsonToMessage(obj: JSONObject): Message {
        val replyObj = obj.optJSONObject("replyTo")
        val reply = replyObj?.let {
            val replyFilesArr = it.optJSONArray("files")
            val replyFiles = if (replyFilesArr != null && replyFilesArr.length() > 0) {
                buildList(replyFilesArr.length()) {
                    for (j in 0 until replyFilesArr.length()) {
                        replyFilesArr.optJSONObject(j)?.let { f -> add(jsonToFile(f)) }
                    }
                }
            } else {
                emptyList()
            }
            ReplyPreview(
                messageId = it.optString("messageId", ""),
                username = it.optString("username", ""),
                content = it.optString("content", ""),
                senderId = it.optNullableLong("senderId"),
                files = replyFiles,
                code = it.optNonEmptyString("code"),
                deleted = it.optBoolean("deleted", false),
            )
        }
        val filesArr = obj.optJSONArray("files")
        val files = if (filesArr != null && filesArr.length() > 0) {
            buildList(filesArr.length()) {
                for (j in 0 until filesArr.length()) {
                    filesArr.optJSONObject(j)?.let { f -> add(jsonToFile(f)) }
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
                    val userIds = if (userIdsArr != null && userIdsArr.length() > 0) {
                        val seen = LinkedHashSet<Long>(userIdsArr.length())
                        for (uIdx in 0 until userIdsArr.length()) {
                            val uid = userIdsArr.optLong(uIdx, 0L)
                            if (uid > 0L) seen.add(uid)
                        }
                        if (seen.isEmpty()) emptyList() else seen.toList()
                    } else {
                        emptyList()
                    }
                    add(
                        MessageReaction(
                            id = r.optString("id", ""),
                            type = r.optInt("type", 1),
                            emoji = r.optString("emoji", ""),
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
                    if (rowArr.length() == 0) continue
                    val row = buildList(rowArr.length()) {
                        for (bIdx in 0 until rowArr.length()) {
                            val bObj = rowArr.optJSONObject(bIdx) ?: continue
                            val label = bObj.optString("label", "")
                            val url = bObj.optString("url", "")
                            if (label.isNotEmpty() || url.isNotEmpty()) {
                                add(
                                    MessageButton(
                                        label = label,
                                        visitedLabel = bObj.optNonEmptyString("visitedLabel"),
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
            username = obj.optString("username", ""),
            content = obj.optString("content", ""),
            timestamp = obj.optString("timestamp", ""),
            date = obj.optString("date", ""),
            time = obj.optLong("time", 0L),
            isSelf = obj.optBoolean("isSelf", false),
            role = obj.optNonEmptyString("role"),
            title = obj.optNonEmptyString("title"),
            files = files,
            replyTo = reply,
            reactions = reactions,
            deleted = obj.optBoolean("deleted", false),
            reveal = obj.optBoolean("reveal", false),
            system = obj.optBoolean("system", false),
            recallInfo = obj.optNonEmptyString("recallInfo"),
            code = obj.optNonEmptyString("code"),
            buttonRows = buttonRows,
            isMarkdown = obj.optBoolean("isMarkdown", false),
            hikariaMarkdown = obj.optNonEmptyString("hikariaMarkdown"),
            roomName = obj.optNonEmptyString("roomName"),
            senderAvatarUrl = obj.optNonEmptyString("senderAvatarUrl"),
            mention = if (roomId < 0L) {
                obj.optNonEmptyString("mention")
                    ?.let { raw -> runCatching { MentionType.valueOf(raw) }.getOrNull() }
                    ?: MentionType.NONE
            } else {
                MentionType.NONE
            },
        )
    }
}

class LocalCacheStore(private val dbFile: File) : Closeable {

    private val dbLock = Any()
    private var connection: Connection? = null
    private val statementCache = HashMap<String, PreparedStatement>(16)
    private val pendingMediaTouches = HashMap<String, Long>()
    private var lastMediaTouchFlushMs = 0L
    private val lastSavedKv = HashMap<String, String>(8)
    @Volatile
    private var closed = false

    private fun conn(): Connection = synchronized(dbLock) {
        check(!closed) { "LocalCacheStore is closed" }
        val existing = connection
        if (existing != null && !existing.isClosed) {
            return existing
        }
        clearStatementCacheLocked()
        dbFile.parentFile?.mkdirs()
        val opened = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
        opened.createStatement().use { st ->
            runCatching { st.execute("PRAGMA journal_mode=WAL") }
            runCatching { st.execute("PRAGMA synchronous=NORMAL") }
            runCatching { st.execute("PRAGMA busy_timeout=5000") }
            runCatching { st.execute("PRAGMA temp_store=MEMORY") }
            runCatching { st.execute("PRAGMA cache_size=-16384") }
            runCatching { st.execute("PRAGMA mmap_size=67108864") }
            runCatching { st.execute("PRAGMA wal_autocheckpoint=1000") }
        }
        val currentVersion = runCatching {
            opened.createStatement().use { st ->
                st.executeQuery("PRAGMA user_version").use { rs ->
                    if (rs.next()) rs.getInt(1) else 0
                }
            }
        }.getOrDefault(0)
        if (currentVersion < SCHEMA_VERSION) {
            createV2Tables(opened)
            if (currentVersion == 0) {
                repairOversizedRows(opened)
            }
            runCatching {
                opened.createStatement().use { st ->
                    st.execute("PRAGMA user_version = $SCHEMA_VERSION")
                }
            }
        }
        connection = opened
        opened
    }

    private fun prepareCachedLocked(c: Connection, sql: String): PreparedStatement {
        val cached = statementCache[sql]
        if (cached != null && !cached.isClosed) {
            cached.clearParameters()
            runCatching { cached.clearBatch() }
            return cached
        }
        val prepared = c.prepareStatement(sql)
        statementCache[sql] = prepared
        return prepared
    }

    private fun clearStatementCacheLocked() {
        for (ps in statementCache.values) {
            runCatching { ps.close() }
        }
        statementCache.clear()
    }

    override fun close() {
        synchronized(dbLock) {
            if (closed) return
            runCatching {
                if (connection != null && !connection!!.isClosed) {
                    flushPendingMediaTouchesLocked()
                }
            }
            closed = true
            clearStatementCacheLocked()
            val c = connection
            connection = null
            pendingMediaTouches.clear()
            lastSavedKv.clear()
            if (c != null) {
                runCatching {
                    if (!c.isClosed) {
                        c.createStatement().use { st -> st.execute("PRAGMA optimize") }
                    }
                }
                runCatching { c.close() }
            }
        }
    }

    fun flushPendingMediaTouches() {
        synchronized(dbLock) {
            if (closed) return
            runCatching { flushPendingMediaTouchesLocked() }
        }
    }

    private fun flushPendingMediaTouchesLocked() {
        if (pendingMediaTouches.isEmpty()) return
        val c = connection?.takeIf { !it.isClosed } ?: conn()
        val snapshot = pendingMediaTouches.entries.toList()
        pendingMediaTouches.clear()
        val prevAutoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val ps = prepareCachedLocked(c, SQL_TOUCH_MEDIA)
            for ((key, ts) in snapshot) {
                ps.setLong(1, ts)
                ps.setString(2, key)
                ps.addBatch()
            }
            ps.executeBatch()
            c.commit()
            lastMediaTouchFlushMs = System.currentTimeMillis()
        } catch (t: Throwable) {
            runCatching { c.rollback() }
            for ((key, ts) in snapshot) {
                val cur = pendingMediaTouches[key]
                if (cur == null || ts > cur) pendingMediaTouches[key] = ts
            }
            throw t
        } finally {
            runCatching { c.autoCommit = prevAutoCommit }
        }
    }

    private fun repairOversizedRows(conn: Connection) {
        runCatching {
            conn.createStatement().use { st ->
                st.executeUpdate(
                    "UPDATE media_cache_index SET source_url = '' WHERE length(source_url) > ${MediaCacheManager.MAX_SOURCE_URL_LENGTH} OR lower(source_url) LIKE 'data:%'",
                )
                st.executeUpdate(
                    "DELETE FROM messages WHERE length(payload_json) > $MAX_MESSAGE_PAYLOAD_LENGTH",
                )
            }
        }
    }

    private fun createV2Tables(conn: Connection) {
        conn.createStatement().use { st ->
            st.execute(
                """
                CREATE TABLE IF NOT EXISTS kv_cache (
                    k TEXT PRIMARY KEY,
                    v TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            st.execute(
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
            st.execute("CREATE INDEX IF NOT EXISTS idx_messages_room_time ON messages(room_id, time DESC)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_messages_room_time_id ON messages(room_id, time DESC, message_id DESC)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_messages_room_sender ON messages(room_id, sender_id, time DESC)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_messages_room_active_sender ON messages(room_id, sender_id, time DESC) WHERE deleted = 0")
            st.execute("CREATE INDEX IF NOT EXISTS idx_messages_room_image ON messages(room_id, has_image, time DESC)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_messages_room_active_image ON messages(room_id, time DESC) WHERE deleted = 0 AND has_image = 1")
            st.execute("CREATE INDEX IF NOT EXISTS idx_messages_active_time ON messages(time DESC) WHERE deleted = 0")
            st.execute(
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
            st.execute("CREATE INDEX IF NOT EXISTS idx_media_room ON media_cache_index(room_id)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_media_room_category ON media_cache_index(room_id, category)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_media_category ON media_cache_index(category)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_media_lru ON media_cache_index(last_accessed_at ASC)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_media_source_url ON media_cache_index(source_url)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_media_source_url_lru ON media_cache_index(source_url, last_accessed_at DESC)")
        }
    }

    fun loadSnapshot(): CachedSnapshot = synchronized(dbLock) {
        runCatching {
            val c = conn()
            var roomsJson: String? = null
            var groupsJson: String? = null
            var contactsJson: String? = null
            var draftsJson: String? = null
            var draftRecordsJson: String? = null
            var stampsJson: String? = null
            c.prepareStatement("SELECT k, v FROM kv_cache").use { ps ->
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        val key = rs.getString(1)
                        val value = rs.getString(2)
                        lastSavedKv[key] = value
                        when (key) {
                            KEY_ROOMS -> roomsJson = value
                            KEY_CHAT_GROUPS -> groupsJson = value
                            KEY_CONTACTS -> contactsJson = value
                            KEY_DRAFTS -> draftsJson = value
                            KEY_DRAFT_RECORDS -> draftRecordsJson = value
                            KEY_ROAMING_STAMPS -> stampsJson = value
                        }
                    }
                }
            }
            val rooms = roomsJson?.let(LocalCacheCodec::decodeRooms).orEmpty()
            val roomIdsToHydrate = if (rooms.isNotEmpty()) {
                rooms.sortedWith(compareByDescending<Room> { it.isPinned }.thenByDescending { it.utime })
                    .take(INITIAL_HYDRATE_ROOMS)
                    .map { it.roomId }
            } else {
                buildList {
                    c.prepareStatement(
                        "SELECT room_id FROM messages GROUP BY room_id ORDER BY MAX(time) DESC LIMIT ?",
                    ).use { ps ->
                        ps.setInt(1, INITIAL_HYDRATE_ROOMS)
                        ps.executeQuery().use { rs ->
                            while (rs.next()) {
                                add(rs.getLong(1))
                            }
                        }
                    }
                }
            }

            val messagesMap = LinkedHashMap<Long, List<Message>>()
            for (roomId in roomIdsToHydrate) {
                val msgs = loadRecentMessagesLocked(c, roomId, INITIAL_MEMORY_MESSAGES_PER_ROOM)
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
    }

    fun saveRooms(rooms: List<Room>) {
        saveKv(KEY_ROOMS, LocalCacheCodec.encodeRooms(rooms.filterNot { AiAssistantIds.isAiAssistantRoom(it.roomId) }))
    }

    fun loadAiAssistantSnapshot(): AiAssistantSyncSnapshot? = synchronized(dbLock) {
        runCatching {
            val c = conn()
            c.prepareStatement("SELECT v FROM kv_cache WHERE k = ? LIMIT 1").use { ps ->
                ps.setString(1, KEY_AI_ASSISTANT_SNAPSHOT)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        val raw = rs.getString(1)
                        if (!raw.isNullOrBlank()) AiAssistantCodec.decodeSnapshot(JSONObject(raw)) else null
                    } else {
                        null
                    }
                }
            }
        }.getOrNull()
    }

    fun saveAiAssistantSnapshot(snapshot: AiAssistantSyncSnapshot) {
        saveKv(KEY_AI_ASSISTANT_SNAPSHOT, AiAssistantCodec.encodeSnapshot(snapshot).toString())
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

    fun upsertRoomMessages(roomId: Long, messages: List<Message>) {
        val persistable = messages.filter { it.id.isNotBlank() && !it.id.startsWith("pending-") }
        if (persistable.isEmpty()) return
        synchronized(dbLock) {
            runCatching {
                val c = conn()
                val prevAutoCommit = c.autoCommit
                c.autoCommit = false
                try {
                    insertMessagesIntoDb(c, roomId, persistable)
                    c.commit()
                } catch (t: Throwable) {
                    runCatching { c.rollback() }
                    throw t
                } finally {
                    runCatching { c.autoCommit = prevAutoCommit }
                }
            }
        }
    }

    /** Persists messages across multiple rooms inside a single SQLite transaction. */
    fun upsertMessagesBatch(messagesByRoom: Map<Long, List<Message>>) {
        if (messagesByRoom.isEmpty()) return
        synchronized(dbLock) {
            runCatching {
                val c = conn()
                val prevAutoCommit = c.autoCommit
                c.autoCommit = false
                try {
                    for ((roomId, messages) in messagesByRoom) {
                        if (messages.isEmpty()) continue
                        insertMessagesIntoDb(c, roomId, messages)
                    }
                    c.commit()
                } catch (t: Throwable) {
                    runCatching { c.rollback() }
                    throw t
                } finally {
                    runCatching { c.autoCommit = prevAutoCommit }
                }
            }
        }
    }

    fun deleteRoomMessages(roomId: Long, messageIds: Collection<String>) {
        val targetIds = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (targetIds.isEmpty()) return
        synchronized(dbLock) {
            runCatching {
                val c = conn()
                val prevAutoCommit = c.autoCommit
                c.autoCommit = false
                try {
                    val exactRemoved = HashSet<String>()
                    c.prepareStatement("DELETE FROM messages WHERE room_id = ? AND message_id = ?").use { ps ->
                        for (id in targetIds) {
                            ps.setLong(1, roomId)
                            ps.setString(2, id)
                            if (ps.executeUpdate() > 0) exactRemoved.add(id)
                        }
                    }
                    val unresolved = targetIds.filter { it !in exactRemoved }
                    if (unresolved.isNotEmpty()) {
                        val extraIds = mutableListOf<String>()
                        c.prepareStatement("SELECT message_id FROM messages WHERE room_id = ?").use { ps ->
                            ps.setLong(1, roomId)
                            ps.executeQuery().use { rs ->
                                while (rs.next()) {
                                    val candidate = rs.getString(1) ?: continue
                                    if (unresolved.any { MessageIdMatcher.isDuplicateMessageId(candidate, it) }) {
                                        extraIds.add(candidate)
                                    }
                                }
                            }
                        }
                        if (extraIds.isNotEmpty()) {
                            c.prepareStatement("DELETE FROM messages WHERE room_id = ? AND message_id = ?").use { ps ->
                                for (id in extraIds) {
                                    ps.setLong(1, roomId)
                                    ps.setString(2, id)
                                    ps.addBatch()
                                }
                                ps.executeBatch()
                            }
                        }
                    }
                    c.commit()
                } catch (t: Throwable) {
                    runCatching { c.rollback() }
                    throw t
                } finally {
                    runCatching { c.autoCommit = prevAutoCommit }
                }
            }
        }
    }

    private fun sanitizeMessageForDb(msg: Message): Message {
        val hasBadDirect = msg.files.any {
            MediaCacheManager.isInlineDataUri(it.url) || it.url.length > MediaCacheManager.MAX_SOURCE_URL_LENGTH
        }
        val hasBadReply = msg.replyTo?.files?.any {
            MediaCacheManager.isInlineDataUri(it.url) || it.url.length > MediaCacheManager.MAX_SOURCE_URL_LENGTH
        } == true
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

    private fun loadExistingMessagesByIdsLocked(
        conn: Connection,
        roomId: Long,
        messageIds: List<String>,
    ): Map<String, Message> {
        if (messageIds.isEmpty()) return emptyMap()
        val result = HashMap<String, Message>(messageIds.size)
        for (chunk in messageIds.chunked(200)) {
            val placeholders = chunk.joinToString(",") { "?" }
            conn.prepareStatement(
                "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND message_id IN ($placeholders)",
            ).use { ps ->
                ps.setLong(1, roomId)
                chunk.forEachIndexed { idx, id -> ps.setString(idx + 2, id) }
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        val id = rs.getString(1) ?: continue
                        LocalCacheCodec.decodeMessage(rs.getString(2))?.let { result[id] = it }
                    }
                }
            }
        }
        return result
    }

    fun loadMessagesByIdsLocal(roomId: Long, messageIds: Collection<String>): Map<String, Message> = synchronized(dbLock) {
        val ids = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (ids.isEmpty()) return@synchronized emptyMap()
        runCatching {
            loadExistingMessagesByIdsLocked(conn(), roomId, ids)
        }.getOrDefault(emptyMap())
    }

    private fun insertMessagesIntoDb(conn: Connection, roomId: Long, messages: List<Message>) {
        var imageIds: MutableList<String>? = null
        var seenImageIds: HashSet<String>? = null
        for (msg in messages) {
            if (msg.id.isNotBlank() && !msg.id.startsWith("pending-") && (msg.files.any { it.isImage } || (msg.deleted && !msg.reveal))) {
                val seen = seenImageIds ?: HashSet<String>().also { seenImageIds = it }
                if (seen.add(msg.id)) {
                    (imageIds ?: ArrayList<String>().also { imageIds = it }).add(msg.id)
                }
            }
        }
        val existingById = if (!imageIds.isNullOrEmpty()) {
            runCatching { loadExistingMessagesByIdsLocked(conn, roomId, imageIds) }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
        val ps = prepareCachedLocked(conn, SQL_UPSERT_MESSAGE)
        var batchedCount = 0
        for (rawMsg in messages) {
            if (rawMsg.id.isBlank() || rawMsg.id.startsWith("pending-")) continue
            val existing = existingById[rawMsg.id]
            val enriched = if (existing != null) {
                RecallInfoFormatter.preserveRevealedState(
                    incoming = MessageVisualClassifier.preserveRichFileMetadata(rawMsg, existing),
                    existing = existing,
                )
            } else {
                rawMsg
            }
            val msg = sanitizeMessageForDb(enriched)
            val encodedPayload = LocalCacheCodec.encodeMessage(msg)
            if (encodedPayload.length > MAX_MESSAGE_PAYLOAD_LENGTH) continue
            val effectiveRoomId = if (msg.roomId != 0L) msg.roomId else roomId
            ps.setLong(1, effectiveRoomId)
            ps.setString(2, msg.id)
            ps.setLong(3, msg.senderId)
            ps.setLong(4, msg.time)
            ps.setInt(5, if (msg.deleted) 1 else 0)
            ps.setInt(6, if (msg.files.any { it.isImage }) 1 else 0)
            ps.setString(7, msg.content)
            ps.setString(8, encodedPayload)
            ps.addBatch()
            batchedCount++
        }
        if (batchedCount > 0) {
            ps.executeBatch()
        }
    }

    fun loadRecentMessages(roomId: Long, limit: Int = 60): List<Message> = synchronized(dbLock) {
        runCatching {
            loadRecentMessagesLocked(conn(), roomId, limit)
        }.getOrDefault(emptyList())
    }

    private fun loadRecentMessagesLocked(conn: Connection, roomId: Long, limit: Int): List<Message> {
        val list = ArrayList<Message>(limit.coerceAtLeast(0))
        val ps = prepareCachedLocked(conn, SQL_LOAD_RECENT_MESSAGES)
        ps.setLong(1, roomId)
        ps.setInt(2, limit)
        ps.executeQuery().use { rs ->
            while (rs.next()) {
                LocalCacheCodec.decodeMessage(rs.getString(1))?.let(list::add)
            }
        }
        list.reverse()
        return list
    }

    fun loadMessagesInRange(
        roomId: Long,
        startTimeMs: Long,
        endTimeMs: Long? = null,
    ): List<Message> = synchronized(dbLock) {
        runCatching {
            val conn = conn()
            val list = ArrayList<Message>()
            val ps = if (endTimeMs != null) {
                prepareCachedLocked(conn, SQL_LOAD_MESSAGES_IN_RANGE).apply {
                    setLong(1, roomId)
                    setLong(2, startTimeMs)
                    setLong(3, endTimeMs)
                }
            } else {
                prepareCachedLocked(conn, SQL_LOAD_MESSAGES_SINCE).apply {
                    setLong(1, roomId)
                    setLong(2, startTimeMs)
                }
            }
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    LocalCacheCodec.decodeMessage(rs.getString(1))?.let(list::add)
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun loadMessagesSinceMessageId(
        roomId: Long,
        anchorMessageId: String,
    ): List<Message>? = synchronized(dbLock) {
        if (anchorMessageId.isBlank()) return@synchronized null
        runCatching {
            val conn = conn()
            val anchorTime = prepareCachedLocked(conn, SQL_FIND_MESSAGE_TIME).let { ps ->
                ps.setLong(1, roomId)
                ps.setString(2, anchorMessageId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else null }
            } ?: return@runCatching null
            val list = ArrayList<Message>()
            val ps = prepareCachedLocked(conn, SQL_LOAD_MESSAGES_SINCE)
            ps.setLong(1, roomId)
            ps.setLong(2, anchorTime)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    LocalCacheCodec.decodeMessage(rs.getString(1))?.let(list::add)
                }
            }
            list
        }.getOrNull()
    }

    fun loadMessagesBefore(
        roomId: Long,
        beforeTime: Long,
        excludeIds: Set<String> = emptySet(),
        limit: Int = 40,
        beforeId: String? = null,
    ): List<Message> = synchronized(dbLock) {
        runCatching {
            loadMessagesBeforeLocked(conn(), roomId, beforeTime, excludeIds, limit, beforeId)
        }.getOrDefault(emptyList())
    }

    private fun loadMessagesBeforeLocked(
        conn: Connection,
        roomId: Long,
        beforeTime: Long,
        excludeIds: Set<String>,
        limit: Int,
        beforeId: String?,
    ): List<Message> {
        val fetchLimit = limit + excludeIds.size.coerceAtMost(50)
        val list = ArrayList<Message>(limit)
        if (!beforeId.isNullOrBlank()) {
            val ps = prepareCachedLocked(conn, SQL_LOAD_MESSAGES_BEFORE_WITH_ID)
            ps.setLong(1, roomId)
            ps.setLong(2, beforeTime)
            ps.setLong(3, beforeTime)
            ps.setString(4, beforeId)
            ps.setInt(5, fetchLimit)
            ps.executeQuery().use { rs ->
                while (rs.next() && list.size < limit) {
                    val msgId = rs.getString(1)
                    if (msgId in excludeIds) continue
                    LocalCacheCodec.decodeMessage(rs.getString(2))?.let(list::add)
                }
            }
        } else {
            val ps = prepareCachedLocked(conn, SQL_LOAD_MESSAGES_BEFORE_NO_ID)
            ps.setLong(1, roomId)
            ps.setLong(2, beforeTime)
            ps.setInt(3, fetchLimit)
            ps.executeQuery().use { rs ->
                while (rs.next() && list.size < limit) {
                    val msgId = rs.getString(1)
                    if (msgId in excludeIds) continue
                    LocalCacheCodec.decodeMessage(rs.getString(2))?.let(list::add)
                }
            }
        }
        list.reverse()
        return list
    }

    fun loadMessagesAfter(
        roomId: Long,
        afterTime: Long,
        afterId: String,
        excludeIds: Set<String> = emptySet(),
        limit: Int = 30,
    ): List<Message> = synchronized(dbLock) {
        runCatching {
            loadMessagesAfterLocked(conn(), roomId, afterTime, afterId, excludeIds, limit)
        }.getOrDefault(emptyList())
    }

    private fun loadMessagesAfterLocked(
        conn: Connection,
        roomId: Long,
        afterTime: Long,
        afterId: String,
        excludeIds: Set<String>,
        limit: Int,
    ): List<Message> {
        val fetchLimit = limit + excludeIds.size.coerceAtMost(50)
        val list = ArrayList<Message>(limit)
        val ps = prepareCachedLocked(conn, SQL_LOAD_MESSAGES_AFTER)
        ps.setLong(1, roomId)
        ps.setLong(2, afterTime)
        ps.setLong(3, afterTime)
        ps.setString(4, afterId)
        ps.setInt(5, fetchLimit)
        ps.executeQuery().use { rs ->
            while (rs.next() && list.size < limit) {
                val msgId = rs.getString(1)
                if (msgId in excludeIds) continue
                LocalCacheCodec.decodeMessage(rs.getString(2))?.let(list::add)
            }
        }
        return list
    }

    fun loadMessagesAround(
        roomId: Long,
        messageId: String,
        before: Int = 25,
        after: Int = 25,
    ): List<Message> = synchronized(dbLock) {
        runCatching {
            val c = conn()
            var resolvedId = messageId
            var targetTime = 0L
            var targetMsg: Message? = null
            c.prepareStatement(
                "SELECT time, payload_json FROM messages WHERE room_id = ? AND message_id = ? LIMIT 1",
            ).use { ps ->
                ps.setLong(1, roomId)
                ps.setString(2, messageId)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        targetTime = rs.getLong(1)
                        targetMsg = LocalCacheCodec.decodeMessage(rs.getString(2))
                    }
                }
            }
            if (targetMsg == null && MessageIdMatcher.isBase64MessageId(messageId)) {
                var matchedId: String? = null
                c.prepareStatement(
                    "SELECT message_id FROM messages WHERE room_id = ? ORDER BY time DESC, message_id DESC",
                ).use { ps ->
                    ps.setLong(1, roomId)
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            val candidateId = rs.getString(1) ?: continue
                            if (MessageIdMatcher.isEquivalent(candidateId, messageId)) {
                                matchedId = candidateId
                                break
                            }
                        }
                    }
                }
                if (matchedId != null) {
                    resolvedId = matchedId
                    c.prepareStatement(
                        "SELECT time, payload_json FROM messages WHERE room_id = ? AND message_id = ? LIMIT 1",
                    ).use { ps ->
                        ps.setLong(1, roomId)
                        ps.setString(2, resolvedId)
                        ps.executeQuery().use { rs ->
                            if (rs.next()) {
                                targetTime = rs.getLong(1)
                                targetMsg = LocalCacheCodec.decodeMessage(rs.getString(2))
                            }
                        }
                    }
                }
            }
            val target = targetMsg ?: return@runCatching emptyList()
            val exclude = setOf(resolvedId)
            val older = if (before > 0) {
                loadMessagesBeforeLocked(c, roomId, targetTime, exclude, before, beforeId = resolvedId)
            } else {
                emptyList()
            }
            val newer = if (after > 0) {
                loadMessagesAfterLocked(c, roomId, targetTime, resolvedId, exclude, after)
            } else {
                emptyList()
            }
            ArrayList<Message>(older.size + 1 + newer.size).apply {
                addAll(older)
                add(target)
                addAll(newer)
            }
        }.getOrDefault(emptyList())
    }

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
        return synchronized(dbLock) {
            runCatching {
                val c = conn()
                val clauses = mutableListOf("deleted = 0")
                val bindValues = mutableListOf<Any>()
                if (roomId != 0L) {
                    clauses.add("room_id = ?")
                    bindValues.add(roomId)
                }
                if (clean.isNotEmpty()) {
                    val escaped = clean
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_")
                    clauses.add("content LIKE ? ESCAPE '\\'")
                    bindValues.add("%$escaped%")
                }
                if (senderId != null) {
                    clauses.add("sender_id = ?")
                    bindValues.add(senderId)
                }
                if (startTime != null) {
                    clauses.add("time >= ?")
                    bindValues.add(startTime)
                }
                if (endTime != null) {
                    clauses.add("time <= ?")
                    bindValues.add(endTime)
                }
                bindValues.add(limit.coerceAtLeast(1))
                bindValues.add(offset.coerceAtLeast(0))
                val sql = "SELECT payload_json FROM messages WHERE ${clauses.joinToString(" AND ")} ORDER BY time DESC LIMIT ? OFFSET ?"
                val list = ArrayList<Message>()
                c.prepareStatement(sql).use { ps ->
                    bindValues.forEachIndexed { idx, value ->
                        when (value) {
                            is Long -> ps.setLong(idx + 1, value)
                            is Int -> ps.setInt(idx + 1, value)
                            else -> ps.setString(idx + 1, value.toString())
                        }
                    }
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            LocalCacheCodec.decodeMessage(rs.getString(1))?.let(list::add)
                        }
                    }
                }
                list
            }.getOrDefault(emptyList())
        }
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
        return synchronized(dbLock) {
            runCatching {
                val c = conn()
                val clauses = mutableListOf("deleted = 0")
                val bindValues = mutableListOf<Any>()
                if (clean.isNotEmpty()) {
                    val escaped = clean
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_")
                    clauses.add("content LIKE ? ESCAPE '\\'")
                    bindValues.add("%$escaped%")
                }
                if (senderId != null) {
                    clauses.add("sender_id = ?")
                    bindValues.add(senderId)
                }
                if (startTime != null) {
                    clauses.add("time >= ?")
                    bindValues.add(startTime)
                }
                if (endTime != null) {
                    clauses.add("time <= ?")
                    bindValues.add(endTime)
                }
                val sql = "SELECT room_id, COUNT(*) AS cnt, MAX(time) AS max_time FROM messages " +
                    "WHERE ${clauses.joinToString(" AND ")} GROUP BY room_id ORDER BY max_time DESC"
                val summaries = ArrayList<RoomMessageCountSummary>()
                c.prepareStatement(sql).use { ps ->
                    bindValues.forEachIndexed { idx, value ->
                        when (value) {
                            is Long -> ps.setLong(idx + 1, value)
                            is Int -> ps.setInt(idx + 1, value)
                            else -> ps.setString(idx + 1, value.toString())
                        }
                    }
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            val rid = rs.getLong(1)
                            val cnt = rs.getInt(2)
                            val maxTime = rs.getLong(3)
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
                }
                summaries
            }.getOrDefault(emptyList())
        }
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
        return synchronized(dbLock) {
            runCatching {
                val c = conn()
                val clauses = mutableListOf("deleted = 0", "room_id = ?")
                val bindValues = mutableListOf<Any>(roomId)
                if (clean.isNotEmpty()) {
                    val escaped = clean
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_")
                    clauses.add("content LIKE ? ESCAPE '\\'")
                    bindValues.add("%$escaped%")
                }
                if (senderId != null) {
                    clauses.add("sender_id = ?")
                    bindValues.add(senderId)
                }
                if (startTime != null) {
                    clauses.add("time >= ?")
                    bindValues.add(startTime)
                }
                if (endTime != null) {
                    clauses.add("time <= ?")
                    bindValues.add(endTime)
                }
                val sql = "SELECT COUNT(*) FROM messages WHERE ${clauses.joinToString(" AND ")}"
                c.prepareStatement(sql).use { ps ->
                    bindValues.forEachIndexed { idx, value ->
                        when (value) {
                            is Long -> ps.setLong(idx + 1, value)
                            is Int -> ps.setInt(idx + 1, value)
                            else -> ps.setString(idx + 1, value.toString())
                        }
                    }
                    ps.executeQuery().use { rs ->
                        if (rs.next()) rs.getInt(1) else 0
                    }
                }
            }.getOrDefault(0)
        }
    }

    fun loadImageMessagesLocal(roomId: Long, offset: Int, limit: Int = 20): List<Message> = synchronized(dbLock) {
        runCatching {
            val list = ArrayList<Message>(limit)
            conn().prepareStatement(
                "SELECT payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND has_image = 1 ORDER BY time DESC LIMIT ? OFFSET ?",
            ).use { ps ->
                ps.setLong(1, roomId)
                ps.setInt(2, limit)
                ps.setInt(3, offset.coerceAtLeast(0))
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        LocalCacheCodec.decodeMessage(rs.getString(1))?.let(list::add)
                    }
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun loadMessagesBySenderLocal(
        roomId: Long,
        senderId: Long,
        offset: Int,
        limit: Int = 20,
    ): List<Message> = synchronized(dbLock) {
        runCatching {
            val list = ArrayList<Message>(limit)
            conn().prepareStatement(
                "SELECT payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND sender_id = ? ORDER BY time DESC LIMIT ? OFFSET ?",
            ).use { ps ->
                ps.setLong(1, roomId)
                ps.setLong(2, senderId)
                ps.setInt(3, limit)
                ps.setInt(4, offset.coerceAtLeast(0))
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        LocalCacheCodec.decodeMessage(rs.getString(1))?.let(list::add)
                    }
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun loadMessageCalendarDaysLocal(roomId: Long): List<ChatCalendarDaySummary> = synchronized(dbLock) {
        runCatching {
            val c = conn()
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
            c.prepareStatement(
                "SELECT message_id, time FROM messages WHERE room_id = ? AND deleted = 0 AND time > 0 ORDER BY time ASC, message_id ASC",
            ).use { ps ->
                ps.setLong(1, roomId)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        val msgId = rs.getString(1) ?: continue
                        val time = rs.getLong(2)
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
            }
            if (dayMap.isEmpty()) return@runCatching emptyList()
            c.prepareStatement(
                "SELECT message_id, time, payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND has_image = 1 AND time > 0 ORDER BY time DESC, message_id DESC LIMIT 600",
            ).use { ps ->
                ps.setLong(1, roomId)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        val msgId = rs.getString(1) ?: continue
                        val time = rs.getLong(2)
                        val epochDay = ChatDateFormatter.epochDayOf(time)
                        val day = dayMap[epochDay] ?: continue
                        if (!day.previewImageUrl.isNullOrBlank()) continue
                        val decoded = LocalCacheCodec.decodeMessage(rs.getString(3)) ?: continue
                        val photo = ChatCalendarPolicy.pickPreviewImage(decoded.files) ?: continue
                        day.previewImageUrl = photo.url
                        day.previewMessageId = msgId
                        day.previewFileId = photo.fid?.takeIf { it.isNotBlank() }
                    }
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
    }

    fun findFirstMessageIdInRangeLocal(
        roomId: Long,
        startTimeMs: Long,
        endTimeMs: Long,
    ): String? = synchronized(dbLock) {
        runCatching {
            conn().prepareStatement(
                "SELECT message_id FROM messages WHERE room_id = ? AND deleted = 0 AND time >= ? AND time <= ? ORDER BY time ASC, message_id ASC LIMIT 1",
            ).use { ps ->
                ps.setLong(1, roomId)
                ps.setLong(2, startTimeMs)
                ps.setLong(3, endTimeMs)
                ps.executeQuery().use { rs ->
                    if (rs.next()) rs.getString(1)?.takeIf { it.isNotBlank() } else null
                }
            }
        }.getOrNull()
    }

    fun databaseStats(): DatabaseStats = synchronized(dbLock) {
        runCatching {
            var msgCount = 0
            var roomCount = 0
            conn().prepareStatement("SELECT COUNT(*), COUNT(DISTINCT room_id) FROM messages").use { ps ->
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        msgCount = rs.getInt(1)
                        roomCount = rs.getInt(2)
                    }
                }
            }
            val totalBytes = listOf(
                dbFile,
                File("${dbFile.path}-wal"),
                File("${dbFile.path}-shm"),
            ).sumOf { if (it.exists()) it.length() else 0L }
            DatabaseStats(dbBytes = totalBytes, messageCount = msgCount, roomCount = roomCount)
        }.getOrDefault(DatabaseStats(dbBytes = 0L, messageCount = 0, roomCount = 0))
    }

    fun clearChatDatabase() {
        synchronized(dbLock) {
            runCatching {
                val c = conn()
                lastSavedKv.clear()
                c.createStatement().use { st ->
                    st.executeUpdate("DELETE FROM kv_cache")
                    st.executeUpdate("DELETE FROM messages")
                    runCatching { st.execute("VACUUM") }
                }
            }
        }
    }

    fun clearAll() {
        synchronized(dbLock) {
            runCatching {
                val c = conn()
                lastSavedKv.clear()
                pendingMediaTouches.clear()
                c.createStatement().use { st ->
                    st.executeUpdate("DELETE FROM kv_cache")
                    st.executeUpdate("DELETE FROM messages")
                    st.executeUpdate("DELETE FROM media_cache_index")
                    runCatching { st.execute("VACUUM") }
                }
            }
        }
    }

    fun upsertMediaEntry(entry: MediaCacheEntry) {
        synchronized(dbLock) {
            runCatching {
                pendingMediaTouches.remove(entry.cacheKey)
                val safeSourceUrl = MediaCacheManager.sanitizeSourceUrl(entry.sourceUrl)
                val ps = prepareCachedLocked(conn(), SQL_UPSERT_MEDIA)
                ps.setString(1, entry.cacheKey)
                ps.setLong(2, entry.roomId)
                ps.setString(3, entry.messageId)
                ps.setString(4, entry.category.id)
                ps.setString(5, entry.localPath)
                ps.setString(6, entry.fileName)
                ps.setString(7, entry.mimeType)
                ps.setString(8, safeSourceUrl)
                ps.setLong(9, entry.sizeBytes)
                ps.setLong(10, entry.createdAt)
                ps.setLong(11, entry.lastAccessedAt)
                ps.executeUpdate()
            }
        }
    }

    fun getMediaEntry(cacheKey: String): MediaCacheEntry? = synchronized(dbLock) {
        runCatching {
            val ps = prepareCachedLocked(conn(), SQL_GET_MEDIA_BY_KEY)
            ps.setString(1, cacheKey)
            val entry = ps.executeQuery().use { rs ->
                if (rs.next()) readMediaEntry(rs) else null
            } ?: return@runCatching null
            val pendingTs = pendingMediaTouches[cacheKey]
            if (pendingTs != null && pendingTs > entry.lastAccessedAt) {
                entry.copy(lastAccessedAt = pendingTs)
            } else {
                entry
            }
        }.getOrNull()
    }

    fun getMediaEntryByUrl(url: String): MediaCacheEntry? {
        if (url.isBlank() || MediaCacheManager.isInlineDataUri(url) || url.length > MediaCacheManager.MAX_SOURCE_URL_LENGTH) return null
        return synchronized(dbLock) {
            runCatching {
                flushPendingMediaTouchesLocked()
                val ps = prepareCachedLocked(conn(), SQL_GET_MEDIA_BY_URL)
                ps.setString(1, url)
                ps.executeQuery().use { rs ->
                    if (rs.next()) readMediaEntry(rs) else null
                }
            }.getOrNull()
        }
    }

    fun touchMediaEntry(cacheKey: String, nowMs: Long) {
        synchronized(dbLock) {
            if (closed) return
            val prev = pendingMediaTouches[cacheKey]
            if (prev == null || nowMs > prev) {
                pendingMediaTouches[cacheKey] = nowMs
            }
            val now = System.currentTimeMillis()
            if (pendingMediaTouches.size >= MEDIA_TOUCH_BATCH_THRESHOLD ||
                (lastMediaTouchFlushMs > 0L && now - lastMediaTouchFlushMs >= MEDIA_TOUCH_FLUSH_INTERVAL_MS)
            ) {
                runCatching { flushPendingMediaTouchesLocked() }
            }
        }
    }

    fun deleteMediaEntries(cacheKeys: Collection<String>) {
        if (cacheKeys.isEmpty()) return
        synchronized(dbLock) {
            runCatching {
                for (key in cacheKeys) {
                    pendingMediaTouches.remove(key)
                }
                val c = conn()
                val prevAutoCommit = c.autoCommit
                c.autoCommit = false
                try {
                    val ps = prepareCachedLocked(c, SQL_DELETE_MEDIA_BY_KEY)
                    for (key in cacheKeys) {
                        ps.setString(1, key)
                        ps.addBatch()
                    }
                    ps.executeBatch()
                    c.commit()
                } catch (t: Throwable) {
                    runCatching { c.rollback() }
                    throw t
                } finally {
                    runCatching { c.autoCommit = prevAutoCommit }
                }
            }
        }
    }

    fun listAllMediaEntries(): List<MediaCacheEntry> = synchronized(dbLock) {
        runCatching {
            flushPendingMediaTouchesLocked()
            val list = ArrayList<MediaCacheEntry>()
            val ps = prepareCachedLocked(conn(), SQL_LIST_ALL_MEDIA)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    list.add(readMediaEntry(rs))
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun listMediaEntriesByCategories(categories: Set<MediaCacheCategory>): List<MediaCacheEntry> {
        if (categories.isEmpty()) return emptyList()
        val placeholders = categories.joinToString(",") { "?" }
        val catIds = categories.map { it.id }
        return synchronized(dbLock) {
            runCatching {
                flushPendingMediaTouchesLocked()
                val list = ArrayList<MediaCacheEntry>()
                conn().prepareStatement(
                    "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE category IN ($placeholders)",
                ).use { ps ->
                    catIds.forEachIndexed { idx, id -> ps.setString(idx + 1, id) }
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            list.add(readMediaEntry(rs))
                        }
                    }
                }
                list
            }.getOrDefault(emptyList())
        }
    }

    fun listMediaEntriesByRoom(
        roomId: Long,
        categories: Set<MediaCacheCategory>? = null,
    ): List<MediaCacheEntry> = synchronized(dbLock) {
        runCatching {
            flushPendingMediaTouchesLocked()
            val list = ArrayList<MediaCacheEntry>()
            val c = conn()
            if (categories.isNullOrEmpty()) {
                val ps = prepareCachedLocked(c, SQL_LIST_MEDIA_BY_ROOM)
                ps.setLong(1, roomId)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        list.add(readMediaEntry(rs))
                    }
                }
            } else {
                val placeholders = categories.joinToString(",") { "?" }
                val catIds = categories.map { it.id }
                c.prepareStatement(
                    "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE room_id = ? AND category IN ($placeholders)",
                ).use { ps ->
                    ps.setLong(1, roomId)
                    catIds.forEachIndexed { idx, id -> ps.setString(idx + 2, id) }
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            list.add(readMediaEntry(rs))
                        }
                    }
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun clearAllMediaEntries() {
        synchronized(dbLock) {
            runCatching {
                pendingMediaTouches.clear()
                conn().createStatement().use { st ->
                    st.executeUpdate("DELETE FROM media_cache_index")
                }
            }
        }
    }

    private fun readMediaEntry(rs: ResultSet): MediaCacheEntry = MediaCacheEntry(
        cacheKey = rs.getString(1),
        roomId = rs.getLong(2),
        messageId = rs.getString(3),
        category = MediaCacheCategory.fromId(rs.getString(4)),
        localPath = rs.getString(5),
        fileName = rs.getString(6),
        mimeType = rs.getString(7),
        sourceUrl = rs.getString(8),
        sizeBytes = rs.getLong(9),
        createdAt = rs.getLong(10),
        lastAccessedAt = rs.getLong(11),
    )

    private fun saveKv(key: String, value: String) {
        synchronized(dbLock) {
            if (lastSavedKv[key] == value) return
            runCatching {
                val ps = prepareCachedLocked(conn(), SQL_SAVE_KV)
                ps.setString(1, key)
                ps.setString(2, value)
                ps.setLong(3, System.currentTimeMillis())
                ps.executeUpdate()
                lastSavedKv[key] = value
            }
        }
    }

    private companion object {
        const val SCHEMA_VERSION = 3
        const val MAX_MESSAGE_PAYLOAD_LENGTH = 524_288
        const val MEDIA_TOUCH_BATCH_THRESHOLD = 32
        const val MEDIA_TOUCH_FLUSH_INTERVAL_MS = 5_000L
        const val KEY_ROOMS = "rooms"
        const val KEY_CHAT_GROUPS = "chat_groups"
        const val KEY_CONTACTS = "contacts"
        const val KEY_DRAFTS = "drafts"
        const val KEY_DRAFT_RECORDS = "draft_records"
        const val KEY_ROAMING_STAMPS = "roaming_stamps"
        const val KEY_AI_ASSISTANT_SNAPSHOT = "ai_assistant_snapshot"
        const val INITIAL_HYDRATE_ROOMS = 30
        const val INITIAL_MEMORY_MESSAGES_PER_ROOM = 40

        const val SQL_UPSERT_MESSAGE =
            "INSERT OR REPLACE INTO messages (room_id, message_id, sender_id, time, deleted, has_image, content, payload_json) VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
        const val SQL_LOAD_RECENT_MESSAGES =
            "SELECT payload_json FROM messages WHERE room_id = ? ORDER BY time DESC, message_id DESC LIMIT ?"
        const val SQL_LOAD_MESSAGES_SINCE =
            "SELECT payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND time >= ? ORDER BY time ASC, message_id ASC"
        const val SQL_LOAD_MESSAGES_IN_RANGE =
            "SELECT payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND time >= ? AND time <= ? ORDER BY time ASC, message_id ASC"
        const val SQL_FIND_MESSAGE_TIME =
            "SELECT time FROM messages WHERE room_id = ? AND message_id = ? LIMIT 1"
        const val SQL_LOAD_MESSAGES_BEFORE_WITH_ID =
            "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND (time < ? OR (time = ? AND message_id < ?)) ORDER BY time DESC, message_id DESC LIMIT ?"
        const val SQL_LOAD_MESSAGES_BEFORE_NO_ID =
            "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND time <= ? ORDER BY time DESC, message_id DESC LIMIT ?"
        const val SQL_LOAD_MESSAGES_AFTER =
            "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND (time > ? OR (time = ? AND message_id > ?)) ORDER BY time ASC, message_id ASC LIMIT ?"
        const val SQL_UPSERT_MEDIA =
            "INSERT OR REPLACE INTO media_cache_index (cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
        const val SQL_GET_MEDIA_BY_KEY =
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE cache_key = ? LIMIT 1"
        const val SQL_GET_MEDIA_BY_URL =
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE source_url = ? ORDER BY last_accessed_at DESC LIMIT 1"
        const val SQL_TOUCH_MEDIA =
            "UPDATE media_cache_index SET last_accessed_at = ? WHERE cache_key = ?"
        const val SQL_DELETE_MEDIA_BY_KEY =
            "DELETE FROM media_cache_index WHERE cache_key = ?"
        const val SQL_LIST_ALL_MEDIA =
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index"
        const val SQL_LIST_MEDIA_BY_ROOM =
            "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE room_id = ?"
        const val SQL_SAVE_KV =
            "INSERT OR REPLACE INTO kv_cache (k, v, updated_at) VALUES (?, ?, ?)"
    }
}
