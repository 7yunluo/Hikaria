// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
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
import java.io.File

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

class LocalCacheStore(
    context: Context,
    private val dbFileName: String = DB_NAME,
) : SQLiteOpenHelper(
    context.applicationContext,
    dbFileName,
    null,
    DB_VERSION,
) {
    private val appContext: Context = context.applicationContext

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        runCatching { db.enableWriteAheadLogging() }
        runCatching { db.rawQuery("PRAGMA synchronous=NORMAL", null).use { it.moveToFirst() } }
        runCatching { db.rawQuery("PRAGMA busy_timeout=5000", null).use { it.moveToFirst() } }
        runCatching { db.rawQuery("PRAGMA temp_store=MEMORY", null).use { it.moveToFirst() } }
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
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_room_time ON messages(room_id, time DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_room_time_id ON messages(room_id, time DESC, message_id DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_room_sender ON messages(room_id, sender_id, time DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_room_image ON messages(room_id, has_image, time DESC)")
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
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_room ON media_cache_index(room_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_category ON media_cache_index(category)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_lru ON media_cache_index(last_accessed_at ASC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_source_url ON media_cache_index(source_url)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_source_url_lru ON media_cache_index(source_url, last_accessed_at DESC)")
    }

    fun loadSnapshot(): CachedSnapshot = runCatching {
        val db = readableDatabase
        var roomsJson: String? = null
        var groupsJson: String? = null
        var contactsJson: String? = null
        var draftsJson: String? = null
        var stampsJson: String? = null
        db.rawQuery("SELECT k, v FROM kv_cache", null).use { cursor ->
            while (cursor.moveToNext()) {
                when (cursor.getString(0)) {
                    KEY_ROOMS -> roomsJson = cursor.getString(1)
                    KEY_CHAT_GROUPS -> groupsJson = cursor.getString(1)
                    KEY_CONTACTS -> contactsJson = cursor.getString(1)
                    KEY_DRAFTS -> draftsJson = cursor.getString(1)
                    KEY_ROAMING_STAMPS -> stampsJson = cursor.getString(1)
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
                db.rawQuery(
                    "SELECT room_id FROM messages GROUP BY room_id ORDER BY MAX(time) DESC LIMIT ?",
                    arrayOf(INITIAL_HYDRATE_ROOMS.toString()),
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        add(cursor.getLong(0))
                    }
                }
            }
        }

        val messagesMap = LinkedHashMap<Long, List<Message>>()
        for (roomId in roomIdsToHydrate) {
            val msgs = loadRecentMessages(roomId, INITIAL_MEMORY_MESSAGES_PER_ROOM)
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
        val persistable = messages.filter { it.id.isNotBlank() && !it.id.startsWith("pending-") }
        if (persistable.isEmpty()) return
        runCatching {
            val db = writableDatabase
            db.beginTransactionNonExclusive()
            try {
                insertMessagesIntoDb(db, roomId, persistable)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    fun deleteRoomMessages(roomId: Long, messageIds: Collection<String>) {
        val targetIds = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (targetIds.isEmpty()) return
        runCatching {
            val db = writableDatabase
            db.beginTransactionNonExclusive()
            try {
                val exactRemoved = HashSet<String>()
                for (id in targetIds) {
                    val count = db.delete(
                        "messages",
                        "room_id = ? AND message_id = ?",
                        arrayOf(roomId.toString(), id),
                    )
                    if (count > 0) exactRemoved.add(id)
                }
                val unresolved = targetIds.filter { it !in exactRemoved }
                if (unresolved.isNotEmpty()) {
                    val extraIds = mutableListOf<String>()
                    db.rawQuery(
                        "SELECT message_id FROM messages WHERE room_id = ?",
                        arrayOf(roomId.toString()),
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            val candidate = cursor.getString(0) ?: continue
                            if (unresolved.any { MessageIdMatcher.isDuplicateMessageId(candidate, it) }) {
                                extraIds.add(candidate)
                            }
                        }
                    }
                    for (id in extraIds) {
                        db.delete(
                            "messages",
                            "room_id = ? AND message_id = ?",
                            arrayOf(roomId.toString(), id),
                        )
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
                    LocalCacheCodec.decodeMessage(cursor.getString(1))?.let { result[id] = it }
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

    private fun insertMessagesIntoDb(db: SQLiteDatabase, roomId: Long, messages: List<Message>) {
        val imageIds = messages.asSequence()
            .filter { it.id.isNotBlank() && !it.id.startsWith("pending-") && it.files.any { f -> f.isImage } }
            .map { it.id }
            .distinct()
            .toList()
        val existingById = if (imageIds.isNotEmpty()) {
            runCatching { loadExistingMessagesByIds(db, roomId, imageIds) }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
        val mergedMessages = if (existingById.isEmpty()) {
            messages
        } else {
            messages.map { msg ->
                val existing = existingById[msg.id]
                if (existing != null) MessageVisualClassifier.preserveRichFileMetadata(msg, existing) else msg
            }
        }
        val prepared = prepareDbMessages(roomId, mergedMessages)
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
        val db = readableDatabase
        val list = ArrayList<Message>(limit)
        db.rawQuery(
            "SELECT payload_json FROM messages WHERE room_id = ? ORDER BY time DESC, message_id DESC LIMIT ?",
            arrayOf(roomId.toString(), limit.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                LocalCacheCodec.decodeMessage(cursor.getString(0))?.let(list::add)
            }
        }
        list.reverse()
        list
    }.getOrDefault(emptyList())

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
        db.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext() && list.size < limit) {
                val msgId = cursor.getString(0)
                if (msgId in excludeIds) continue
                LocalCacheCodec.decodeMessage(cursor.getString(1))?.let(list::add)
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
        db.rawQuery(
            "SELECT message_id, payload_json FROM messages WHERE room_id = ? AND (time, message_id) > (?, ?) ORDER BY time ASC, message_id ASC LIMIT ?",
            arrayOf(roomId.toString(), afterTime.toString(), afterId, fetchLimit.toString()),
        ).use { cursor ->
            while (cursor.moveToNext() && list.size < limit) {
                val msgId = cursor.getString(0)
                if (msgId in excludeIds) continue
                LocalCacheCodec.decodeMessage(cursor.getString(1))?.let(list::add)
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
            db.rawQuery(sql, args.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    LocalCacheCodec.decodeMessage(cursor.getString(0))?.let(list::add)
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun loadImageMessagesLocal(roomId: Long, offset: Int, limit: Int = 20): List<Message> = runCatching {
        val db = readableDatabase
        val list = ArrayList<Message>(limit)
        db.rawQuery(
            "SELECT payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND has_image = 1 ORDER BY time DESC LIMIT ? OFFSET ?",
            arrayOf(roomId.toString(), limit.toString(), offset.coerceAtLeast(0).toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                LocalCacheCodec.decodeMessage(cursor.getString(0))?.let(list::add)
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
        db.rawQuery(
            "SELECT payload_json FROM messages WHERE room_id = ? AND deleted = 0 AND sender_id = ? ORDER BY time DESC LIMIT ? OFFSET ?",
            arrayOf(roomId.toString(), senderId.toString(), limit.toString(), offset.coerceAtLeast(0).toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                LocalCacheCodec.decodeMessage(cursor.getString(0))?.let(list::add)
            }
        }
        list
    }.getOrDefault(emptyList())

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

    fun touchMediaEntry(cacheKey: String, nowMs: Long) {
        runCatching {
            val values = ContentValues().apply {
                put("last_accessed_at", nowMs)
            }
            writableDatabase.update("media_cache_index", values, "cache_key = ?", arrayOf(cacheKey))
        }
    }

    fun deleteMediaEntries(cacheKeys: Collection<String>) {
        if (cacheKeys.isEmpty()) return
        runCatching {
            val db = writableDatabase
            db.beginTransactionNonExclusive()
            try {
                for (key in cacheKeys) {
                    db.delete("media_cache_index", "cache_key = ?", arrayOf(key))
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

    private fun saveKv(key: String, value: String) {
        runCatching {
            val values = ContentValues().apply {
                put("k", key)
                put("v", value)
                put("updated_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("kv_cache", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    companion object {
        const val DB_NAME = "hikaria_cache.db"
        private const val DB_VERSION = 5
        private const val MAX_MESSAGE_PAYLOAD_LENGTH = 524_288
        private const val KEY_ROOMS = "rooms"
        private const val KEY_CHAT_GROUPS = "chat_groups"
        private const val KEY_CONTACTS = "contacts"
        private const val KEY_DRAFTS = "drafts"
        private const val KEY_ROAMING_STAMPS = "roaming_stamps"
        private const val INITIAL_HYDRATE_ROOMS = 30
        private const val INITIAL_MEMORY_MESSAGES_PER_ROOM = 40
    }
}
