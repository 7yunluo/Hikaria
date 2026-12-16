// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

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
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet

data class CachedSnapshot(
    val rooms: List<Room> = emptyList(),
    val chatGroups: List<ChatGroup> = emptyList(),
    val contacts: List<ContactItem> = emptyList(),
    val messagesByRoom: Map<Long, List<Message>> = emptyMap(),
    val drafts: Map<Long, String> = emptyMap(),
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

    fun decodeRooms(json: String): List<Room> = runCatching {
        val arr = JSONArray(json)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val lastObj = obj.optJSONObject("lastMessage")
                val roomId = obj.optLong("roomId", 0L)
                val isGroup = roomId < 0L
                val mentionName = obj.optString("mention", MentionType.NONE.name)
                val mention = if (isGroup) {
                    runCatching { MentionType.valueOf(mentionName) }.getOrDefault(MentionType.NONE)
                } else {
                    MentionType.NONE
                }
                val priority = obj.optInt("priority", 3).coerceIn(1, 5)
                val rawNotifyMode = if (obj.has("notifyMode") && !obj.isNull("notifyMode")) obj.optInt("notifyMode") else null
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
                        atMessageId = if (isGroup) obj.optString("atMessageId", "").takeIf { it.isNotEmpty() } else null,
                        lastMessage = LastMessage(
                            content = lastObj?.optString("content", "").orEmpty(),
                            timestamp = lastObj?.optString("timestamp", "").orEmpty(),
                            username = lastObj?.optString("username", "").orEmpty(),
                            userId = if (lastObj != null && lastObj.has("userId") && !lastObj.isNull("userId")) {
                                lastObj.optLong("userId")
                            } else {
                                null
                            },
                        ),
                        memberCount = obj.optInt("memberCount", 0),
                        online = if (obj.has("online") && !obj.isNull("online")) obj.optBoolean("online") else null,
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
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    ContactItem(
                        id = obj.optLong("id", 0L),
                        name = obj.optString("name", ""),
                        remark = obj.optString("remark", ""),
                        category = obj.optString("category", ""),
                        isGroup = obj.optBoolean("isGroup", false),
                        memberCount = obj.optInt("memberCount", 0),
                        online = if (obj.has("online") && !obj.isNull("online")) obj.optBoolean("online") else null,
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
        put("system", msg.system)
        msg.recallInfo?.let { put("recallInfo", it) }
        msg.code?.let { put("code", it) }
        if (msg.isMarkdown) put("isMarkdown", true)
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
            order = if (f.has("order") && !f.isNull("order")) f.optInt("order") else null,
            size = if (f.has("size") && !f.isNull("size")) f.optLong("size") else null,
            name = f.optString("name", "").takeIf { it.isNotEmpty() },
            fid = f.optString("fid", "").takeIf { it.isNotEmpty() },
            durationSec = if (f.has("durationSec") && !f.isNull("durationSec")) f.optInt("durationSec") else null,
            width = if (f.has("width") && !f.isNull("width")) f.optInt("width") else null,
            height = if (f.has("height") && !f.isNull("height")) f.optInt("height") else null,
            isFace = f.optBoolean("isFace", false),
            picSubType = if (f.has("picSubType") && !f.isNull("picSubType")) f.optInt("picSubType") else null,
            summary = f.optString("summary", "").takeIf { it.isNotBlank() },
            waveform = waveform,
        )
    }

    private fun jsonToMessage(obj: JSONObject): Message {
        val replyObj = obj.optJSONObject("replyTo")
        val reply = replyObj?.let {
            val replyFilesArr = it.optJSONArray("files")
            val replyFiles = buildList {
                if (replyFilesArr != null) {
                    for (j in 0 until replyFilesArr.length()) {
                        replyFilesArr.optJSONObject(j)?.let { f -> add(jsonToFile(f)) }
                    }
                }
            }
            ReplyPreview(
                messageId = it.optString("messageId", ""),
                username = it.optString("username", ""),
                content = it.optString("content", ""),
                senderId = if (it.has("senderId") && !it.isNull("senderId")) it.optLong("senderId") else null,
                files = replyFiles,
                code = it.optString("code", "").takeIf { c -> c.isNotEmpty() },
                deleted = it.optBoolean("deleted", false),
            )
        }
        val filesArr = obj.optJSONArray("files")
        val files = buildList {
            if (filesArr != null) {
                for (j in 0 until filesArr.length()) {
                    filesArr.optJSONObject(j)?.let { f -> add(jsonToFile(f)) }
                }
            }
        }
        val reactionsArr = obj.optJSONArray("reactions")
        val reactions = buildList {
            if (reactionsArr != null) {
                for (j in 0 until reactionsArr.length()) {
                    val r = reactionsArr.optJSONObject(j) ?: continue
                    add(
                        MessageReaction(
                            id = r.optString("id", ""),
                            type = r.optInt("type", 1),
                            emoji = r.optString("emoji", ""),
                            count = r.optInt("count", 1),
                            isClicked = r.optBoolean("isClicked", false),
                        ),
                    )
                }
            }
        }
        val buttonRowsArr = obj.optJSONArray("buttonRows")
        val buttonRows = buildList {
            if (buttonRowsArr != null) {
                for (rIdx in 0 until buttonRowsArr.length()) {
                    val rowArr = buttonRowsArr.optJSONArray(rIdx) ?: continue
                    val row = buildList {
                        for (bIdx in 0 until rowArr.length()) {
                            val bObj = rowArr.optJSONObject(bIdx) ?: continue
                            val label = bObj.optString("label", "")
                            val url = bObj.optString("url", "")
                            if (label.isNotEmpty() || url.isNotEmpty()) {
                                add(
                                    MessageButton(
                                        label = label,
                                        visitedLabel = bObj.optString("visitedLabel", "").takeIf { it.isNotEmpty() },
                                        url = url,
                                    ),
                                )
                            }
                        }
                    }
                    if (row.isNotEmpty()) add(row)
                }
            }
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
            role = obj.optString("role", "").takeIf { it.isNotEmpty() },
            title = obj.optString("title", "").takeIf { it.isNotEmpty() },
            files = files,
            replyTo = reply,
            reactions = reactions,
            deleted = obj.optBoolean("deleted", false),
            system = obj.optBoolean("system", false),
            recallInfo = obj.optString("recallInfo", "").takeIf { it.isNotEmpty() },
            code = obj.optString("code", "").takeIf { it.isNotEmpty() },
            buttonRows = buttonRows,
            isMarkdown = obj.optBoolean("isMarkdown", false),
            roomName = obj.optString("roomName", "").takeIf { it.isNotEmpty() },
            mention = if (roomId < 0L) {
                obj.optString("mention", "")
                    .takeIf { it.isNotEmpty() }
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
    @Volatile
    private var closed = false

    private fun conn(): Connection = synchronized(dbLock) {
        check(!closed) { "LocalCacheStore is closed" }
        val existing = connection
        if (existing != null && !existing.isClosed) {
            return existing
        }
        dbFile.parentFile?.mkdirs()
        val opened = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
        opened.createStatement().use { st ->
            runCatching { st.execute("PRAGMA journal_mode=WAL") }
            runCatching { st.execute("PRAGMA synchronous=NORMAL") }
            runCatching { st.execute("PRAGMA busy_timeout=5000") }
        }
        createV2Tables(opened)
        repairOversizedRows(opened)
        connection = opened
        opened
    }

    override fun close() {
        synchronized(dbLock) {
            closed = true
            runCatching { connection?.close() }
            connection = null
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
            st.execute("CREATE INDEX IF NOT EXISTS idx_messages_room_sender ON messages(room_id, sender_id, time DESC)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_messages_room_image ON messages(room_id, has_image, time DESC)")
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
            st.execute("CREATE INDEX IF NOT EXISTS idx_media_category ON media_cache_index(category)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_media_lru ON media_cache_index(last_accessed_at ASC)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_media_source_url ON media_cache_index(source_url)")
        }
    }

    fun loadSnapshot(): CachedSnapshot = synchronized(dbLock) {
        runCatching {
            val c = conn()
            var roomsJson: String? = null
            var groupsJson: String? = null
            var contactsJson: String? = null
            var draftsJson: String? = null
            var stampsJson: String? = null
            c.prepareStatement("SELECT k, v FROM kv_cache").use { ps ->
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        when (rs.getString(1)) {
                            KEY_ROOMS -> roomsJson = rs.getString(2)
                            KEY_CHAT_GROUPS -> groupsJson = rs.getString(2)
                            KEY_CONTACTS -> contactsJson = rs.getString(2)
                            KEY_DRAFTS -> draftsJson = rs.getString(2)
                            KEY_ROAMING_STAMPS -> stampsJson = rs.getString(2)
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
            CachedSnapshot(
                rooms = rooms,
                chatGroups = groupsJson?.let(LocalCacheCodec::decodeChatGroups).orEmpty(),
                contacts = contactsJson?.let(LocalCacheCodec::decodeContacts).orEmpty(),
                messagesByRoom = messagesMap,
                drafts = draftsJson?.let(LocalCacheCodec::decodeDrafts).orEmpty(),
                roamingStamps = stampsJson?.let(LocalCacheCodec::decodeStamps).orEmpty(),
            )
        }.getOrDefault(CachedSnapshot())
    }

    fun saveRooms(rooms: List<Room>) {
        saveKv(KEY_ROOMS, LocalCacheCodec.encodeRooms(rooms))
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
        val imageIds = messages.asSequence()
            .filter { it.id.isNotBlank() && !it.id.startsWith("pending-") && it.files.any { f -> f.isImage } }
            .map { it.id }
            .distinct()
            .toList()
        val existingById = if (imageIds.isNotEmpty()) {
            runCatching { loadExistingMessagesByIdsLocked(conn, roomId, imageIds) }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
        val sql = """
            INSERT OR REPLACE INTO messages
            (room_id, message_id, sender_id, time, deleted, has_image, content, payload_json)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """.trimIndent()
        conn.prepareStatement(sql).use { ps ->
            for (rawMsg in messages) {
                if (rawMsg.id.isBlank() || rawMsg.id.startsWith("pending-")) continue
                val existing = existingById[rawMsg.id]
                val enriched = if (existing != null) {
                    MessageVisualClassifier.preserveRichFileMetadata(rawMsg, existing)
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
            }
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
        conn.prepareStatement(
            "SELECT payload_json FROM messages WHERE room_id = ? ORDER BY time DESC, message_id DESC LIMIT ?",
        ).use { ps ->
            ps.setLong(1, roomId)
            ps.setInt(2, limit)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    LocalCacheCodec.decodeMessage(rs.getString(1))?.let(list::add)
                }
            }
        }
        list.reverse()
        return list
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
            conn.prepareStatement(
                "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND (time < ? OR (time = ? AND message_id < ?)) ORDER BY time DESC, message_id DESC LIMIT ?",
            ).use { ps ->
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
            }
        } else {
            conn.prepareStatement(
                "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND time <= ? ORDER BY time DESC, message_id DESC LIMIT ?",
            ).use { ps ->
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
        conn.prepareStatement(
            "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND (time > ? OR (time = ? AND message_id > ?)) ORDER BY time ASC, message_id ASC LIMIT ?",
        ).use { ps ->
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
                val safeSourceUrl = MediaCacheManager.sanitizeSourceUrl(entry.sourceUrl)
                val sql = """
                    INSERT OR REPLACE INTO media_cache_index
                    (cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
                conn().prepareStatement(sql).use { ps ->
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
    }

    fun getMediaEntry(cacheKey: String): MediaCacheEntry? = synchronized(dbLock) {
        runCatching {
            conn().prepareStatement(
                "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE cache_key = ? LIMIT 1",
            ).use { ps ->
                ps.setString(1, cacheKey)
                ps.executeQuery().use { rs ->
                    if (rs.next()) readMediaEntry(rs) else null
                }
            }
        }.getOrNull()
    }

    fun getMediaEntryByUrl(url: String): MediaCacheEntry? {
        if (url.isBlank() || MediaCacheManager.isInlineDataUri(url) || url.length > MediaCacheManager.MAX_SOURCE_URL_LENGTH) return null
        return synchronized(dbLock) {
            runCatching {
                conn().prepareStatement(
                    "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE source_url = ? ORDER BY last_accessed_at DESC LIMIT 1",
                ).use { ps ->
                    ps.setString(1, url)
                    ps.executeQuery().use { rs ->
                        if (rs.next()) readMediaEntry(rs) else null
                    }
                }
            }.getOrNull()
        }
    }

    fun touchMediaEntry(cacheKey: String, nowMs: Long) {
        synchronized(dbLock) {
            runCatching {
                conn().prepareStatement(
                    "UPDATE media_cache_index SET last_accessed_at = ? WHERE cache_key = ?",
                ).use { ps ->
                    ps.setLong(1, nowMs)
                    ps.setString(2, cacheKey)
                    ps.executeUpdate()
                }
            }
        }
    }

    fun deleteMediaEntries(cacheKeys: Collection<String>) {
        if (cacheKeys.isEmpty()) return
        synchronized(dbLock) {
            runCatching {
                val c = conn()
                val prevAutoCommit = c.autoCommit
                c.autoCommit = false
                try {
                    c.prepareStatement("DELETE FROM media_cache_index WHERE cache_key = ?").use { ps ->
                        for (key in cacheKeys) {
                            ps.setString(1, key)
                            ps.addBatch()
                        }
                        ps.executeBatch()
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

    fun listAllMediaEntries(): List<MediaCacheEntry> = synchronized(dbLock) {
        runCatching {
            val list = ArrayList<MediaCacheEntry>()
            conn().prepareStatement(
                "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index",
            ).use { ps ->
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        list.add(readMediaEntry(rs))
                    }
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
            val list = ArrayList<MediaCacheEntry>()
            val c = conn()
            if (categories.isNullOrEmpty()) {
                c.prepareStatement(
                    "SELECT cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at FROM media_cache_index WHERE room_id = ?",
                ).use { ps ->
                    ps.setLong(1, roomId)
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            list.add(readMediaEntry(rs))
                        }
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
            runCatching {
                conn().prepareStatement(
                    "INSERT OR REPLACE INTO kv_cache (k, v, updated_at) VALUES (?, ?, ?)",
                ).use { ps ->
                    ps.setString(1, key)
                    ps.setString(2, value)
                    ps.setLong(3, System.currentTimeMillis())
                    ps.executeUpdate()
                }
            }
        }
    }

    private companion object {
        const val MAX_MESSAGE_PAYLOAD_LENGTH = 524_288
        const val KEY_ROOMS = "rooms"
        const val KEY_CHAT_GROUPS = "chat_groups"
        const val KEY_CONTACTS = "contacts"
        const val KEY_DRAFTS = "drafts"
        const val KEY_ROAMING_STAMPS = "roaming_stamps"
        const val INITIAL_HYDRATE_ROOMS = 30
        const val INITIAL_MEMORY_MESSAGES_PER_ROOM = 40
    }
}
