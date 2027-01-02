// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.CompactLongList
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GfsEntry
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.GroupProfile
import im.yunluo7.hikaria.model.HistorySyncAck
import im.yunluo7.hikaria.model.HistorySyncProgress
import im.yunluo7.hikaria.model.IgnoredChat
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageButton
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.MessageReactionUser
import im.yunluo7.hikaria.model.MessageReactionUsersDisplay
import im.yunluo7.hikaria.model.MessageReactionUsersResult
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.ProtocolStringPool
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomHistoryFetchAck
import im.yunluo7.hikaria.model.RoomHistoryFetchProgress
import im.yunluo7.hikaria.model.NotificationSyncResult
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.StickerItem
import im.yunluo7.hikaria.model.SystemRequest
import im.yunluo7.hikaria.model.UserProfile
import im.yunluo7.hikaria.model.isRealQqSenderId
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

object BridgeJsonMapper {

    fun parseOnlineData(obj: JSONObject): OnlineAccountInfo = OnlineAccountInfo(
        uin = obj.optLong("uin", 0L),
        nick = obj.optCleanString("nick"),
        online = obj.optBoolean("online", true),
        bkn = obj.optLong("bkn", 0L),
        canSearchEmoticons = obj.optBoolean("canSearchEmoticons", false),
        canSetMessageReaction = obj.optBoolean("canSetMessageReaction", false),
        sysInfo = obj.optCleanString("sysInfo"),
    )

    fun parseRoom(obj: JSONObject): Room = parseRoomInternal(obj, interner = null)

    private fun parseRoomInternal(
        obj: JSONObject,
        interner: ProtocolStringPool.SessionInterner?,
    ): Room {
        val lastObj = obj.optJSONObject("lastMessage")
        val lastMsg = if (lastObj != null) {
            val rawTimestamp = lastObj.optNullableString("timestamp").orEmpty()
            val rawUsername = MessageFormatter.localizeLastMessageUsername(
                lastObj.optNullableString("username").orEmpty(),
            )
            LastMessage(
                content = lastObj.optNullableString("content").orEmpty(),
                timestamp = interner?.intern(rawTimestamp) ?: ProtocolStringPool.canonicalStatic(rawTimestamp),
                username = interner?.intern(rawUsername) ?: ProtocolStringPool.canonicalStatic(rawUsername),
                userId = lastObj.optNullableLong("userId"),
            )
        } else {
            LastMessage()
        }
        val roomId = obj.optLong("roomId", 0L)
        val isGroup = roomId < 0L
        val mention = if (isGroup) parseMentionValue(obj.opt("at")) else MentionType.NONE
        val priority = obj.optInt("priority", 3).coerceIn(1, 5)
        val rawNotifyMode = obj.optNullableIntSingle("notifyMode")
        val rawRoomName = obj.optCleanString("roomName")
        return Room(
            roomId = roomId,
            roomName = rawRoomName.ifBlank { roomId.toString() },
            index = obj.optInt("index", 0),
            unreadCount = obj.optInt("unreadCount", 0),
            priority = priority,
            notifyMode = RoomNotifyMode.fromCode(rawNotifyMode, isGroup = isGroup, fallbackPriority = priority),
            utime = obj.optLong("utime", 0L),
            mention = mention,
            atMessageId = if (isGroup) obj.optNullableString("atMessageId") else null,
            lastMessage = lastMsg,
            online = obj.optNullableTruthyBoolean("online"),
        )
    }

    fun parseRoomsArray(arr: JSONArray?): List<Room> {
        if (arr == null || arr.length() == 0) return emptyList()
        val interner = ProtocolStringPool.SessionInterner()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(parseRoomInternal(it, interner)) }
            }
        }
    }

    fun parseChatGroup(obj: JSONObject): ChatGroup {
        val roomsArr = obj.optJSONArray("rooms")
        val roomIds: List<Long> = if (roomsArr == null || roomsArr.length() == 0) {
            emptyList()
        } else {
            val len = roomsArr.length()
            val ids = LongArray(len)
            for (i in 0 until len) {
                ids[i] = roomsArr.optLong(i)
            }
            CompactLongList(ids)
        }
        return ChatGroup(
            name = obj.optString("name", ""),
            index = obj.optInt("index", 0),
            rooms = roomIds,
            includeAllPersonal = obj.optTruthyBoolean("includeAllPersonal", false),
        )
    }

    fun parseChatGroupsArray(arr: JSONArray?): List<ChatGroup> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(parseChatGroup(it)) }
            }
        }
    }

    fun parseMessage(
        obj: JSONObject,
        fallbackRoomId: Long,
        selfUin: Long,
        serverBaseUrl: String,
    ): Message = parseMessageInternal(
        obj = obj,
        fallbackRoomId = fallbackRoomId,
        selfUin = selfUin,
        serverBaseUrl = serverBaseUrl,
        interner = null,
    )

    private fun parseMessageInternal(
        obj: JSONObject,
        fallbackRoomId: Long,
        selfUin: Long,
        serverBaseUrl: String,
        interner: ProtocolStringPool.SessionInterner?,
    ): Message {
        val id = obj.optCleanAnyString("_id")
        val roomId = obj.optNullableLong("roomId") ?: fallbackRoomId
        val senderId = obj.optNullableLong("senderId") ?: 0L
        val username = obj.optCleanString("username")
        val isSelf = (selfUin != 0L && isRealQqSenderId(senderId) && senderId == selfUin) || username == "You"
        val senderAvatarUrl = parseMessageSenderAvatarUrl(obj, serverBaseUrl)

        val rawFiles = parseMessageFilesInternal(obj, serverBaseUrl, interner)
        val replyObj = obj.optJSONObject("replyMessage")
        val replyPreview = replyObj?.let { parseReplyPreview(it, selfUin, serverBaseUrl, interner) }
        val reactions = parseReactionsInternal(obj.optJSONArray("emoji_reactions"), interner)

        val deleted = obj.optTruthyBoolean("deleted", false)
        val reveal = obj.optTruthyBoolean("reveal", false)
        val recallInfo = obj.optNullableString("recallInfo")
        val rawContent = obj.optCleanString("content")

        // Fast path: skip all 10 message-level sticker checks when the message has no image files.
        var imageFileCount = 0
        for (f in rawFiles) {
            if (f.isImage) imageFileCount++
        }
        val files = if (imageFileCount > 0) {
            val msgLevelStickerFlag = obj.optTruthyBoolean("sticker", false) ||
                obj.optTruthyBoolean("isFace", false) ||
                obj.optTruthyBoolean("is_face", false) ||
                obj.optTruthyBoolean("asface", false) ||
                obj.optTruthyBoolean("asFace", false) ||
                obj.optTruthyBoolean("as_face", false) ||
                obj.optTruthyBoolean("isSticker", false) ||
                obj.optTruthyBoolean("is_sticker", false) ||
                MessageVisualClassifier.isQqStickerSummary(obj.optNullableString("summary")) ||
                MessageVisualClassifier.isQqStickerSummary(obj.optNullableString("imageSummary"))
            val singleImageContentSticker = !msgLevelStickerFlag &&
                imageFileCount == 1 &&
                MessageVisualClassifier.isQqStickerSummary(rawContent)
            if (msgLevelStickerFlag || singleImageContentSticker) {
                rawFiles.map { file ->
                    if (file.isImage && !file.isFace && (msgLevelStickerFlag || !MessageVisualClassifier.isExplicitQqPhoto(file))) {
                        file.copy(
                            isFace = true,
                            picSubType = file.picSubType?.takeIf { MessageVisualClassifier.isStickerPicSubType(it) }
                                ?: MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER,
                        )
                    } else {
                        file
                    }
                }
            } else {
                rawFiles
            }
        } else {
            rawFiles
        }

        val resolvedUsername = if (isSelf && (username.isBlank() || username == "You")) {
            ProtocolStringPool.SELF_USERNAME
        } else {
            interner?.intern(username) ?: ProtocolStringPool.canonicalStatic(username)
        }
        val rawTimestamp = obj.optCleanString("timestamp")
        val rawDate = obj.optCleanString("date")
        val rawRole = ProtocolStringPool.canonicalRole(obj.optNullableString("role"))
        val rawTitle = obj.optNullableString("title")?.trim()?.takeIf { it.isNotEmpty() }
        val rawRoomName = obj.optNullableString("_roomName")
        val clientMsgId = obj.optNullableString("clientMsgId")?.trim()?.takeIf { it.isNotEmpty() }
            ?: obj.optNullableString("client_msg_id")?.trim()?.takeIf { it.isNotEmpty() }

        return Message(
            id = id,
            roomId = roomId,
            senderId = senderId,
            username = resolvedUsername,
            content = rawContent,
            timestamp = interner?.intern(rawTimestamp) ?: ProtocolStringPool.canonicalStatic(rawTimestamp),
            date = interner?.intern(rawDate) ?: ProtocolStringPool.canonicalDate(rawDate),
            time = obj.optLong("time", 0L),
            isSelf = isSelf,
            role = interner?.internNullable(rawRole) ?: rawRole,
            title = interner?.internNullable(rawTitle) ?: rawTitle,
            files = files,
            replyTo = replyPreview,
            reactions = reactions,
            deleted = deleted,
            reveal = reveal,
            system = obj.optTruthyBoolean("system", false),
            recallInfo = recallInfo,
            code = obj.optNullableString("code"),
            buttonRows = parseButtonRows(obj.optJSONArray("button_rows")),
            isMarkdown = obj.optTruthyBoolean("markdown", false),
            hikariaMarkdown = parseHikariaMarkdownFromMirai(obj.optJSONObject("mirai")),
            roomName = interner?.internNullable(rawRoomName) ?: rawRoomName,
            mention = if (roomId < 0L) parseMentionValue(obj.opt("at")) else MentionType.NONE,
            senderAvatarUrl = senderAvatarUrl,
            clientMsgId = clientMsgId,
        )
    }

    private fun parseMessageSenderAvatarUrl(obj: JSONObject, serverBaseUrl: String): String? {
        val raw = obj.optNullableString("head_img")
            ?: obj.optJSONObject("mirai")?.optJSONObject("eqq")?.optNullableString("avatarUrl")
            ?: obj.optNullableString("avatar_url")
            ?: obj.optNullableString("avatarUrl")
            ?: (obj.opt("senderId") as? String)?.trim()?.takeIf {
                it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
            }
            ?: return null
        val cleaned = raw.trim().replace("&amp;", "&")
        if (cleaned.isEmpty()) return null
        val withScheme = if (cleaned.startsWith("//")) "https:$cleaned" else cleaned
        val upgraded = if (withScheme.startsWith("http://", ignoreCase = true)) {
            val host = withScheme.substring(7).substringBefore('/').substringBefore('?').substringBefore('#')
                .substringBefore(':').lowercase(Locale.ROOT)
            val isQqDomain = host.contains("qlogo.cn") ||
                host.contains("qpic.cn") ||
                host.contains("qq.com") ||
                host.contains("gtimg.cn")
            if (isQqDomain) "https://" + withScheme.substring(7) else withScheme
        } else {
            withScheme
        }
        val isAbsolute = upgraded.startsWith("http://", ignoreCase = true) ||
            upgraded.startsWith("https://", ignoreCase = true) ||
            upgraded.startsWith("file://", ignoreCase = true) ||
            upgraded.startsWith("content://", ignoreCase = true) ||
            upgraded.startsWith("data:", ignoreCase = true)
        val resolved = if (isAbsolute) upgraded else resolveBridgeAssetUrl(upgraded, serverBaseUrl)
        return resolved.trim().takeIf { it.isNotEmpty() }
    }

    fun parseMentionValue(raw: Any?): MentionType = when {
        raw is String && raw.equals("all", ignoreCase = true) -> MentionType.ALL
        raw == true || (raw is Number && raw.toInt() != 0) -> MentionType.ME
        else -> MentionType.NONE
    }

    fun parseNotificationSyncResult(obj: JSONObject): NotificationSyncResult = NotificationSyncResult(
        syncedGroups = obj.optInt("syncedGroups", 0).coerceAtLeast(0),
        syncedFriends = obj.optInt("syncedFriends", 0).coerceAtLeast(0),
    )

    fun parseNotifyEvent(obj: JSONObject, serverBaseUrl: String): BridgeNotifyEvent? {
        val roomId = obj.optLong("roomId", 0L)
        if (roomId == 0L) return null
        val dataObj = obj.optJSONObject("data")
        val imageUrl = obj.optNullableString("image")
            ?.let { resolveBridgeAssetUrl(it, serverBaseUrl) }
            ?.takeIf { it.isNotBlank() }
        val priority = obj.optInt("priority", 3).coerceIn(1, 5)
        val rawNotifyMode = obj.optNullableIntSingle("notifyMode")
        return BridgeNotifyEvent(
            priority = priority,
            notifyMode = rawNotifyMode?.let {
                RoomNotifyMode.fromCode(it, isGroup = roomId < 0L, fallbackPriority = priority)
            },
            roomId = roomId,
            mention = if (roomId < 0L) parseMentionValue(obj.opt("at")) else MentionType.NONE,
            isSelfMsg = obj.optTruthyBoolean("isSelfMsg", false),
            title = dataObj?.optNullableString("title").orEmpty(),
            body = dataObj?.optNullableString("body").orEmpty(),
            imageUrl = imageUrl,
        )
    }

    private val HIKARIA_MIRAI_KEYS = arrayOf("hikaria", "hikari", "Hikaria", "Hikari")

    fun parseHikariaMarkdownFromMirai(miraiObj: JSONObject?): String? {
        if (miraiObj == null) return null
        for (key in HIKARIA_MIRAI_KEYS) {
            val payload = miraiObj.optJSONObject(key) ?: continue
            val md = payload.optNullableString("markdown")?.takeIf { it.isNotBlank() }
            if (md != null) {
                return md.take(MessageMarkdownParser.HIKARIA_MIRAI_MAX_MARKDOWN_CHARS)
            }
        }
        return null
    }

    private fun parseButtonRows(arr: JSONArray?): List<List<MessageButton>> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val rowArr = arr.optJSONArray(i) ?: continue
                if (rowArr.length() == 0) continue
                val row = buildList(rowArr.length()) {
                    for (j in 0 until rowArr.length()) {
                        val btnObj = rowArr.optJSONObject(j) ?: continue
                        val label = btnObj.optString("label", "").trim()
                        val visitedLabel = btnObj.optNullableString("visited_label")
                        val url = btnObj.optNullableString("url").orEmpty()
                        if (label.isNotEmpty() || url.isNotEmpty()) {
                            add(
                                MessageButton(
                                    label = label.ifBlank { url },
                                    visitedLabel = visitedLabel,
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

    fun parseMessagesArray(
        arr: JSONArray?,
        fallbackRoomId: Long,
        selfUin: Long,
        serverBaseUrl: String,
    ): List<Message> {
        if (arr == null || arr.length() == 0) return emptyList()
        val interner = ProtocolStringPool.SessionInterner()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let {
                    add(parseMessageInternal(it, fallbackRoomId, selfUin, serverBaseUrl, interner))
                }
            }
        }
    }

    fun parseFriend(obj: JSONObject): ContactItem {
        val uin = obj.optNullableLong("uin") ?: obj.optLong("user_id", 0L)
        val remark = obj.optCleanString("remark")
        val nick = obj.optCleanString("nick").ifEmpty {
            obj.optCleanString("nickname").ifEmpty { uin.toString() }
        }
        return ContactItem(
            id = uin,
            name = remark.ifBlank { nick },
            remark = remark,
            category = ProtocolStringPool.CATEGORY_FRIEND,
            isGroup = false,
            signature = if (remark.isNotBlank() && nick.isNotBlank() && remark != nick) "昵称: $nick" else ProtocolStringPool.EMPTY,
            online = obj.optNullableTruthyBoolean("online"),
        )
    }

    fun parseGroup(obj: JSONObject): ContactItem {
        val gid = obj.optLong("group_id", 0L)
        val remark = obj.optCleanString("group_remark")
        val groupName = obj.optCleanString("group_name").ifEmpty { gid.toString() }
        return ContactItem(
            id = if (gid > 0L) -gid else gid,
            name = remark.ifBlank { groupName },
            remark = remark,
            category = ProtocolStringPool.CATEGORY_GROUP,
            isGroup = true,
            memberCount = obj.optInt("member_count", 0),
            signature = if (remark.isNotBlank() && groupName.isNotBlank() && remark != groupName) "群名: $groupName" else ProtocolStringPool.EMPTY,
        )
    }

    fun parseGroupProfile(obj: JSONObject): GroupProfile? {
        val rawGid = kotlin.math.abs(obj.optLong("group_id", 0L))
        if (rawGid <= 0L) return null
        val groupName = cleanProfileField(obj.optCleanString("group_name"))
        val remark = cleanProfileField(obj.optCleanString("group_remark"))
        return GroupProfile(
            roomId = -rawGid,
            groupId = rawGid,
            groupName = groupName,
            remark = remark,
            memberCount = obj.optInt("member_count", 0).coerceAtLeast(0),
            maxMemberCount = obj.optInt("max_member_count", 0).coerceAtLeast(0),
            activeMemberCount = obj.optInt("active_member_count", 0).coerceAtLeast(0),
            ownerId = obj.optLong("owner_id", 0L).coerceAtLeast(0L),
            grade = obj.optInt("grade", 0).coerceAtLeast(0),
            createTime = normalizeEpochMillis(obj.optLong("create_time", 0L)),
            shutupTimeWhole = normalizeEpochMillis(obj.optLong("shutup_time_whole", 0L)),
            shutupTimeMe = normalizeEpochMillis(obj.optLong("shutup_time_me", 0L)),
        )
    }

    private fun cleanProfileField(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.equals("unknown", ignoreCase = true) || trimmed.equals("null", ignoreCase = true)) {
            ""
        } else {
            trimmed
        }
    }

    fun parseGroupMemberCount(obj: JSONObject?): Int = obj?.optInt("member_count", 0) ?: 0

    fun parseGroupMember(obj: JSONObject): GroupMember = parseGroupMemberInternal(obj, interner = null)

    fun parseGroupMembersArray(arr: JSONArray?): List<GroupMember> {
        if (arr == null || arr.length() == 0) return emptyList()
        val interner = ProtocolStringPool.SessionInterner()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(parseGroupMemberInternal(it, interner)) }
            }
        }
    }

    private fun parseGroupMemberInternal(
        obj: JSONObject,
        interner: ProtocolStringPool.SessionInterner?,
    ): GroupMember {
        val rawRole = ProtocolStringPool.canonicalRoleOrDefault(obj.optCleanString("role", ProtocolStringPool.ROLE_MEMBER))
        val rawTitle = obj.optNullableString("title")?.trim()?.takeIf { it.isNotEmpty() }
        val rawSex = ProtocolStringPool.canonicalSex(cleanProfileField(obj.optCleanString("sex")))
        val rawArea = cleanProfileField(obj.optCleanString("area"))
        val rawLevel = ProtocolStringPool.canonicalLevel(
            obj.optCleanAnyString("level").trim().takeUnless { it == "0" }.orEmpty(),
        )
        val rawCard = obj.optCleanString("card")
        return GroupMember(
            userId = obj.optNullableLong("user_id") ?: obj.optLong("uin", 0L),
            nickname = obj.optCleanString("nickname").ifEmpty { obj.optCleanString("nick") },
            card = if (rawCard.isEmpty()) ProtocolStringPool.EMPTY else rawCard,
            role = interner?.intern(rawRole) ?: rawRole,
            title = interner?.internNullable(rawTitle) ?: rawTitle,
            sex = interner?.intern(rawSex) ?: rawSex,
            age = obj.optInt("age", 0).coerceAtLeast(0),
            area = interner?.intern(rawArea) ?: ProtocolStringPool.canonicalStatic(rawArea),
            level = interner?.intern(rawLevel) ?: rawLevel,
            joinTime = normalizeEpochMillis(obj.optLong("join_time", 0L)),
            lastSentTime = normalizeEpochMillis(obj.optLong("last_sent_time", 0L)),
            shutupTime = normalizeEpochMillis(obj.optLong("shutup_time", 0L)),
        )
    }

    fun parseFriendProfile(obj: JSONObject): UserProfile? {
        val userId = obj.optLong("uin", obj.optLong("user_id", 0L))
        if (userId <= 0L) return null
        val nickname = cleanProfileField(obj.optCleanString("nick", obj.optCleanString("nickname")))
        val remark = cleanProfileField(obj.optCleanString("remark"))
        val signature = obj.optNullableString("signature")
            ?: obj.optNullableString("bio")
            ?: obj.optNullableString("sign")
            ?: obj.optNullableString("longNick")
            ?: ""
        return UserProfile(
            userId = userId,
            nickname = nickname,
            remark = remark,
            sex = cleanProfileField(obj.optCleanString("sex")),
            age = obj.optInt("age", 0).coerceAtLeast(0),
            birthday = cleanProfileField(obj.optCleanString("birthday")),
            area = cleanProfileField(obj.optCleanString("area")),
            signature = cleanProfileField(signature),
            online = if (obj.has("online") && !obj.isNull("online")) obj.optTruthyBoolean("online", false) else null,
            isFriend = true,
        )
    }

    fun parseUserProfile(obj: JSONObject): UserProfile? {
        val userId = obj.optLong("uin", obj.optLong("user_id", 0L))
        if (userId <= 0L) return null
        val nickname = cleanProfileField(obj.optCleanString("nick", obj.optCleanString("nickname")))
        val remark = cleanProfileField(obj.optCleanString("remark"))
        val signature = obj.optNullableString("signature")
            ?: obj.optNullableString("bio")
            ?: obj.optNullableString("sign")
            ?: obj.optNullableString("longNick")
            ?: ""
        return UserProfile(
            userId = userId,
            nickname = nickname,
            remark = remark,
            sex = cleanProfileField(obj.optCleanString("sex")),
            age = obj.optInt("age", 0).coerceAtLeast(0),
            birthday = cleanProfileField(obj.optCleanString("birthday")),
            area = cleanProfileField(obj.optCleanString("area")),
            signature = cleanProfileField(signature),
            online = if (obj.has("online") && !obj.isNull("online")) obj.optTruthyBoolean("online", false) else null,
            isFriend = obj.optTruthyBoolean("isFriend", obj.optTruthyBoolean("is_friend", false)),
        )
    }

    fun extractNicknameFromContact(contact: ContactItem): String = when {
        contact.signature.startsWith("昵称: ") -> contact.signature.removePrefix("昵称: ").trim()
        !contact.isGroup && contact.remark.isBlank() -> contact.name
        else -> ""
    }

    fun extractOriginalGroupNameFromContact(contact: ContactItem): String = when {
        !contact.isGroup -> ""
        contact.signature.startsWith("群名: ") -> contact.signature.removePrefix("群名: ").trim()
        contact.remark.isBlank() -> contact.name
        else -> ""
    }

    fun parseRoamingStamps(arr: JSONArray?): List<StickerItem> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val objUrl = arr.optJSONObject(i)?.optCleanString("url")?.trim().orEmpty()
                val rawUrl = objUrl.ifEmpty {
                    val raw = arr.opt(i)
                    if (raw is String) raw.trim() else ""
                }
                if (rawUrl.isNotEmpty()) {
                    add(StickerItem(url = rawUrl, thumbnailUrl = rawUrl))
                }
            }
        }
    }

    fun parseEmoticonSearchPage(obj: JSONObject?): Result<Pair<List<StickerItem>, String>> {
        if (obj == null) return Result.failure(IllegalStateException("搜索表情返回为空"))
        val err = obj.optNullableString("error")
        if (err != null) return Result.failure(IllegalStateException(err))
        val itemsArr = obj.optJSONArray("items")
        val items = if (itemsArr != null && itemsArr.length() > 0) {
            buildList(itemsArr.length()) {
                for (i in 0 until itemsArr.length()) {
                    val itemObj = itemsArr.optJSONObject(i) ?: continue
                    val url = itemObj.optCleanString("url").trim()
                    if (url.isEmpty()) continue
                    val thumb = itemObj.optCleanString("thumbnail").trim().ifEmpty { url }
                    add(StickerItem(url = url, thumbnailUrl = thumb))
                }
            }
        } else {
            emptyList()
        }
        return Result.success(items to obj.optCleanString("nextCursor"))
    }

    fun parseReactions(reactionsArr: JSONArray?): List<MessageReaction> =
        parseReactionsInternal(reactionsArr, interner = null)

    private fun parseReactionsInternal(
        reactionsArr: JSONArray?,
        interner: ProtocolStringPool.SessionInterner?,
    ): List<MessageReaction> {
        if (reactionsArr == null || reactionsArr.length() == 0) return emptyList()
        return buildList(reactionsArr.length()) {
            for (i in 0 until reactionsArr.length()) {
                reactionsArr.optJSONObject(i)?.let { r ->
                    val rawId = r.optCleanString("id")
                    val rId = interner?.intern(rawId) ?: ProtocolStringPool.canonicalStatic(rawId)
                    val rType = r.optInt("type", 1)
                    val userIdsArr = r.optJSONArray("user_ids") ?: r.optJSONArray("userIds")
                    val userIds = parseReactionUserIds(userIdsArr)
                    val rawEmoji = mapReactionDisplay(rId, rType)
                    val emoji = interner?.intern(rawEmoji) ?: ProtocolStringPool.canonicalStatic(rawEmoji)
                    add(
                        MessageReaction(
                            id = rId,
                            type = rType,
                            emoji = emoji,
                            count = r.optInt("count", 1),
                            isClicked = r.optTruthyBoolean("is_clicked", false),
                            userIds = userIds,
                        ),
                    )
                }
            }
        }
    }

    fun parseReactionUserIds(arr: JSONArray?): List<Long> {
        if (arr == null || arr.length() == 0) return emptyList()
        val len = arr.length()
        val buf = LongArray(len)
        var count = 0
        var seenSet: HashSet<Long>? = null
        for (i in 0 until len) {
            val raw = arr.opt(i)
            val id = when (raw) {
                is Number -> raw.toLong()
                is String -> raw.trim().toLongOrNull() ?: 0L
                else -> 0L
            }
            if (id <= 0L) continue
            val isDuplicate = if (seenSet != null) {
                !seenSet.add(id)
            } else if (count < 16) {
                var found = false
                for (j in 0 until count) {
                    if (buf[j] == id) {
                        found = true
                        break
                    }
                }
                found
            } else {
                val set = HashSet<Long>(len)
                for (j in 0 until count) set.add(buf[j])
                seenSet = set
                !set.add(id)
            }
            if (!isDuplicate) {
                buf[count++] = id
            }
        }
        return when {
            count == 0 -> emptyList()
            count == len -> CompactLongList(buf)
            else -> CompactLongList(buf.copyOf(count))
        }
    }

    fun parseMessageReactionUsersResponse(obj: JSONObject?): MessageReactionUsersResult {
        if (obj == null) {
            return MessageReactionUsersResult(source = "partial", error = "获取回应成员返回为空")
        }
        val arr = obj.optJSONArray("users")
        val users = if (arr != null && arr.length() > 0) {
            val seen = HashSet<Long>(arr.length())
            val interner = ProtocolStringPool.SessionInterner()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val uObj = arr.optJSONObject(i) ?: continue
                    val uid = uObj.optNullableLong("userId")
                        ?: uObj.optNullableLong("user_id")
                        ?: continue
                    if (uid <= 0L || !seen.add(uid)) continue
                    val nickname = uObj.optCleanString("nickname").ifBlank { uObj.optCleanString("nick") }.trim()
                    val card = uObj.optCleanString("card").trim()
                    val role = ProtocolStringPool.canonicalRole(
                        uObj.optNullableString("role")?.trim()?.takeIf { it.isNotEmpty() },
                    )
                    val title = interner.internNullable(
                        uObj.optNullableString("title")?.trim()?.takeIf { it.isNotEmpty() },
                    )
                    val isSelf = uObj.optTruthyBoolean("isSelf", uObj.optTruthyBoolean("is_self", false))
                    add(
                        MessageReactionUser(
                            userId = uid,
                            nickname = nickname,
                            card = if (card.isEmpty()) ProtocolStringPool.EMPTY else card,
                            role = role,
                            title = title,
                            isSelf = isSelf,
                        ),
                    )
                }
            }
        } else {
            emptyList()
        }
        val totalCount = (obj.optNullableIntSingle("totalCount")
            ?: obj.optNullableIntSingle("total_count")
            ?: users.size).coerceAtLeast(0)
        val isComplete = obj.optTruthyBoolean(
            "isComplete",
            obj.optTruthyBoolean("is_complete", users.size >= totalCount),
        )
        val source = obj.optCleanString("source").ifBlank { "cache" }
        val error = obj.optNullableString("error")?.trim()?.takeIf { it.isNotEmpty() }
        return MessageReactionUsersResult(
            users = users,
            totalCount = totalCount,
            isComplete = isComplete,
            source = source,
            error = error,
        )
    }

    fun resolveReactionUsersDisplay(
        reaction: MessageReaction,
        remoteResult: MessageReactionUsersResult?,
        groupMembersById: Map<Long, GroupMember>,
        selfUin: Long,
        selfNick: String,
    ): MessageReactionUsersDisplay {
        val byId = LinkedHashMap<Long, MessageReactionUser>()

        fun upsert(
            userId: Long,
            base: MessageReactionUser? = null,
        ) {
            if (userId <= 0L) return
            val existing = byId[userId]
            val member = groupMembersById[userId]
            val isSelf = (selfUin > 0L && userId == selfUin) || base?.isSelf == true || existing?.isSelf == true
            val card = member?.card?.trim().orEmpty()
                .ifBlank { base?.card?.trim().orEmpty() }
                .ifBlank { existing?.card?.trim().orEmpty() }
            val nickname = member?.nickname?.trim().orEmpty()
                .ifBlank { base?.nickname?.trim().orEmpty() }
                .ifBlank { existing?.nickname?.trim().orEmpty() }
                .ifBlank { if (isSelf) selfNick.trim().ifBlank { "我" } else "" }
            val role = member?.role?.trim()?.takeIf { it.isNotEmpty() }
                ?: base?.role?.trim()?.takeIf { it.isNotEmpty() }
                ?: existing?.role
            val title = member?.title?.trim()?.takeIf { it.isNotEmpty() }
                ?: base?.title?.trim()?.takeIf { it.isNotEmpty() }
                ?: existing?.title
            byId[userId] = MessageReactionUser(
                userId = userId,
                nickname = nickname,
                card = card,
                role = role,
                title = title,
                isSelf = isSelf,
            )
        }

        remoteResult?.users?.forEach { upsert(it.userId, it) }
        reaction.userIds.forEach { upsert(it) }
        if (reaction.isClicked && selfUin > 0L) {
            upsert(selfUin)
        }

        val ordered = if (byId.size <= 1) {
            byId.values.toList()
        } else {
            val selfEntries = ArrayList<MessageReactionUser>(1)
            val others = ArrayList<MessageReactionUser>(byId.size)
            for (entry in byId.values) {
                if (entry.isSelf) {
                    selfEntries.add(entry)
                } else {
                    others.add(entry)
                }
            }
            selfEntries + others
        }
        val effectiveTotal = maxOf(reaction.count, remoteResult?.totalCount ?: 0, ordered.size)
        val missingCount = (effectiveTotal - ordered.size).coerceAtLeast(0)
        return MessageReactionUsersDisplay(
            users = ordered,
            totalCount = effectiveTotal,
            missingCount = missingCount,
            unsupportedByServer = remoteResult?.unsupportedByServer == true,
            error = remoteResult?.error,
        )
    }

    fun formatReactionMenuTitle(reaction: MessageReaction, totalCount: Int): String {
        val safeCount = totalCount.coerceAtLeast(0)
        if (reaction.type == 1) {
            val rawDesc = QqFaceCatalog.reactionContentDescription(reaction.id, reaction.type, reaction.emoji)
            val cleanName = rawDesc.trim().removePrefix("[").removeSuffix("]").trim()
            if (cleanName.isNotEmpty() && !cleanName.startsWith("表情") && cleanName != reaction.id) {
                return "$cleanName · $safeCount 人回应"
            }
        }
        return "$safeCount 人回应"
    }

    fun mergeRenewMessage(
        existing: Message,
        partialObj: JSONObject,
        serverBaseUrl: String,
        selfUin: Long = 0L,
    ): Message {
        val nextId = partialObj.optCleanAnyString("_id").ifBlank { existing.id }
        val nextDeleted = if (partialObj.has("deleted")) {
            partialObj.optTruthyBoolean("deleted", existing.deleted)
        } else {
            existing.deleted
        }
        val nextReveal = when {
            partialObj.has("reveal") -> partialObj.optTruthyBoolean("reveal", existing.reveal)
            !existing.deleted && nextDeleted -> false
            else -> existing.reveal
        }
        val nextContent = if (partialObj.has("content") && !partialObj.isNull("content")) {
            partialObj.optCleanString("content", existing.content)
        } else {
            existing.content
        }
        val nextRecall = partialObj.optNullableString("recallInfo") ?: existing.recallInfo
        val nextFiles = if (partialObj.has("files") || partialObj.has("file")) {
            val parsedFiles = parseMessageFiles(partialObj, serverBaseUrl)
            MessageVisualClassifier.preserveRichFileMetadata(
                incoming = existing.copy(files = parsedFiles),
                existing = existing,
            ).files
        } else {
            existing.files
        }
        val nextReactions = if (partialObj.has("emoji_reactions")) {
            parseReactions(partialObj.optJSONArray("emoji_reactions"))
        } else {
            existing.reactions
        }
        val nextIsMarkdown = if (partialObj.has("markdown")) {
            partialObj.optTruthyBoolean("markdown", existing.isMarkdown)
        } else {
            existing.isMarkdown
        }
        val nextHikariaMarkdown = if (partialObj.has("mirai")) {
            parseHikariaMarkdownFromMirai(partialObj.optJSONObject("mirai"))
        } else {
            existing.hikariaMarkdown
        }
        val nextButtonRows = if (partialObj.has("button_rows")) {
            parseButtonRows(partialObj.optJSONArray("button_rows"))
        } else {
            existing.buttonRows
        }
        val nextCode = if (partialObj.has("code")) {
            partialObj.optNullableString("code")
        } else {
            existing.code
        }
        val nextReplyTo = if (partialObj.has("replyMessage")) {
            partialObj.optJSONObject("replyMessage")?.let { parseReplyPreview(it, selfUin, serverBaseUrl) }
        } else {
            existing.replyTo
        }
        val nextSenderAvatarUrl = if (
            partialObj.has("head_img") ||
            partialObj.has("mirai") ||
            partialObj.has("avatar_url") ||
            partialObj.has("avatarUrl")
        ) {
            parseMessageSenderAvatarUrl(partialObj, serverBaseUrl) ?: existing.senderAvatarUrl
        } else {
            existing.senderAvatarUrl
        }
        return existing.copy(
            id = nextId,
            deleted = nextDeleted,
            reveal = nextReveal,
            content = nextContent,
            recallInfo = nextRecall,
            files = nextFiles,
            reactions = nextReactions,
            isMarkdown = nextIsMarkdown,
            hikariaMarkdown = nextHikariaMarkdown,
            buttonRows = nextButtonRows,
            code = nextCode,
            replyTo = nextReplyTo,
            senderAvatarUrl = nextSenderAvatarUrl,
        )
    }

    fun parseSetupAccount(obj: JSONObject?): BridgeLoginForm {
        if (obj == null) return BridgeLoginForm()
        val usernameVal = obj.opt("username")?.toString()?.takeIf { it != "null" && it != "0" }.orEmpty()
        val proto = obj.optInt("protocol", 64).let { if (it == 0) 64 else it }
        return BridgeLoginForm(
            username = usernameVal,
            password = obj.optString("password", ""),
            protocol = proto,
            autologin = obj.optBoolean("autologin", true),
            onlineStatus = obj.optInt("onlineStatus", 11),
            storageType = obj.optString("storageType", "sqlite").ifBlank { "sqlite" },
            mdbConnStr = obj.optString("mdbConnStr", ""),
            useNT = obj.optBoolean("useNT", true),
            signAPIAddress = obj.optPresentString("signAPIAddress"),
            signAPIKey = obj.optPresentString("signAPIKey"),
            forceAlgoT544 = obj.optPresentBoolean("forceAlgoT544"),
            forceWt = obj.optPresentBoolean("forceWt"),
            apkInfo = obj.optPresentString("apkInfo"),
            rdsHost = obj.optPresentString("rdsHost"),
            sqlHost = obj.optPresentString("sqlHost"),
            sqlUsername = obj.optPresentString("sqlUsername"),
            sqlPassword = obj.optPresentString("sqlPassword"),
            sqlDatabase = obj.optPresentString("sqlDatabase"),
        )
    }

    private fun isMd5Hex32(s: String): Boolean {
        if (s.length != 32) return false
        for (i in 0 until 32) {
            val c = s[i]
            if (c !in '0'..'9' && c !in 'a'..'f' && c !in 'A'..'F') return false
        }
        return true
    }

    fun md5LowerHex(input: String): String {
        val digest = ThreadLocalDigests.md5().digest(input.toByteArray(Charsets.UTF_8))
        return Ed25519Auth.bytesToHex(digest)
    }

    fun sha256LowerHex(bytes: ByteArray): String {
        val digest = ThreadLocalDigests.sha256().digest(bytes)
        return Ed25519Auth.bytesToHex(digest)
    }

    fun parseSliderCaptchaCallback(rawUrl: String): String? {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("jsbridge", ignoreCase = true)) return null
        if (!uri.host.equals("captcha", ignoreCase = true)) return null
        if (uri.path != "/onVerifyCAPTCHA") return null

        val query = uri.rawQuery ?: return null
        val encodedP = query.split('&')
            .firstNotNullOfOrNull { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0 && pair.substring(0, eq) == "p") pair.substring(eq + 1) else null
            } ?: return null

        val pJson = runCatching { URLDecoder.decode(encodedP, "UTF-8") }.getOrNull() ?: return null
        val obj = runCatching { JSONObject(pJson) }.getOrNull() ?: return null
        val ticket = obj.optString("ticket", "")
        val randstr = obj.optString("randstr", "")
        if (ticket.isEmpty() || randstr.isEmpty()) return null
        if (obj.has("result") && !obj.isNull("result") && obj.opt("result")?.toString() != "0") return null
        return "$ticket,$randstr"
    }

    const val MAX_CUSTOM_MESSAGE_SUMMARY_LENGTH = 60

    fun sanitizeCustomMessageSummary(raw: String): String =
        raw.replace("\r", "").replace("\n", "").take(MAX_CUSTOM_MESSAGE_SUMMARY_LENGTH)

    private fun normalizeEffectiveImageSummary(raw: String?): String? =
        raw?.let(::sanitizeCustomMessageSummary)?.trim()?.takeIf { it.isNotEmpty() }

    private fun isAudioMime(mimeType: String): Boolean =
        mimeType.startsWith("audio/", ignoreCase = true)

    fun buildSendMessagePayload(
        roomId: Long,
        content: String,
        replyTo: Message? = null,
        mediaBase64: List<Pair<String, String>> = emptyList(),
        mediaUrls: List<Pair<String, String>> = emptyList(),
        sticker: Boolean = false,
        atMentions: List<AtMention> = emptyList(),
        uploadedFile: Triple<String, String, Long>? = null,
        audioFileMeta: Pair<String, Long>? = null,
        uploadedFileName: String? = null,
        asVideo: Boolean = false,
        videoWidth: Int? = null,
        videoHeight: Int? = null,
        videoDurationSec: Int? = null,
        imageSummary: String? = null,
        originalImage: Boolean = false,
        clientMsgId: String? = null,
        hikariaMarkdown: String? = null,
    ): JSONObject = JSONObject().apply {
        put("roomId", roomId)
        put("content", content)
        if (!clientMsgId.isNullOrBlank()) {
            put("clientMsgId", clientMsgId)
        }
        if (!hikariaMarkdown.isNullOrBlank()) {
            put(
                "hikaria",
                JSONObject()
                    .put("v", MessageMarkdownParser.HIKARIA_MIRAI_PROTOCOL_VERSION)
                    .put("markdown", hikariaMarkdown),
            )
        }
        val atArray = JSONArray()
        for (mention in atMentions) {
            atArray.put(
                JSONObject().apply {
                    if (mention.isAll) {
                        put("id", "all")
                    } else if (mention.userId != null) {
                        put("id", mention.userId)
                    }
                    put("text", mention.text)
                },
            )
        }
        put("at", atArray)
        if (sticker) put("sticker", true)
        if (replyTo != null) {
            put(
                "replyMessage",
                JSONObject().apply {
                    put("_id", replyTo.id)
                    put("content", replyTo.content)
                    if (replyTo.senderId != 0L) put("senderId", replyTo.senderId)
                    put("username", replyTo.username)
                },
            )
        }
        val cleanImageSummary = normalizeEffectiveImageSummary(imageSummary)
        if (mediaBase64.isNotEmpty() || mediaUrls.isNotEmpty()) {
            var hasImageMedia = false
            val mediaArr = JSONArray()
            for ((dataUri, mimeType) in mediaBase64) {
                val isNonAudio = !isAudioMime(mimeType)
                val attachSummary = cleanImageSummary != null && isNonAudio
                if (attachSummary) hasImageMedia = true
                mediaArr.put(
                    JSONObject().apply {
                        put("b64", dataUri)
                        put("type", mimeType)
                        if (sticker && isNonAudio) {
                            put("asface", true)
                            put("isFace", true)
                            put("sub_type", MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER)
                            put("picSubType", MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER)
                        } else if (originalImage && isNonAudio) {
                            put("original", true)
                        }
                        if (attachSummary) put("summary", cleanImageSummary)
                    },
                )
            }
            for ((url, mimeType) in mediaUrls) {
                val isNonAudio = !isAudioMime(mimeType)
                val attachSummary = cleanImageSummary != null && isNonAudio
                if (attachSummary) hasImageMedia = true
                mediaArr.put(
                    JSONObject().apply {
                        put("url", url)
                        put("type", mimeType)
                        if (sticker && isNonAudio) {
                            put("asface", true)
                            put("isFace", true)
                            put("sub_type", MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER)
                            put("picSubType", MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER)
                        } else if (originalImage && isNonAudio) {
                            put("original", true)
                        }
                        if (attachSummary) put("summary", cleanImageSummary)
                    },
                )
            }
            put("media", mediaArr)
            if (hasImageMedia && cleanImageSummary != null) {
                put("imageSummary", cleanImageSummary)
            }
        }
        if (uploadedFile != null) {
            val (hash, mimeType, size) = uploadedFile
            put(
                "file",
                JSONObject().apply {
                    put("path", hash)
                    put("type", mimeType)
                    put("size", size)
                    if (!uploadedFileName.isNullOrBlank()) put("name", uploadedFileName)
                    if (asVideo) put("asVideo", true)
                    if (videoWidth != null && videoWidth > 0) put("width", videoWidth)
                    if (videoHeight != null && videoHeight > 0) put("height", videoHeight)
                    if (videoDurationSec != null && videoDurationSec > 0) put("duration", videoDurationSec)
                },
            )
        } else if (audioFileMeta != null) {
            val (mimeType, size) = audioFileMeta
            put(
                "file",
                JSONObject().apply {
                    put("type", mimeType)
                    put("size", size)
                },
            )
        }
    }

    private val FORWARD_PLACEHOLDER_TEXTS = setOf(
        "[视频]",
        "[video]",
        "[文件]",
        "[file]",
        "[语音]",
        "[audio]",
        "[图片]",
        "[image]",
        "[表情]",
        "[动画表情]",
        "[動畫表情]",
        "[sticker]",
    )

    data class ForwardMediaItem(
        val type: String,
        val url: String = "",
        val b64: String? = null,
        val fid: String? = null,
        val order: Int? = null,
    )

    data class ForwardMessagePlan(
        val cardCode: String? = null,
        val cardMessageType: String? = null,
        val forwardCardFallback: ForwardCardInfo? = null,
        val textContent: String = "",
        val images: List<MessageFile> = emptyList(),
        val imageOrders: List<Int?> = emptyList(),
        val isSticker: Boolean = false,
        val audios: List<MessageFile> = emptyList(),
        val videos: List<MessageFile> = emptyList(),
        val documents: List<MessageFile> = emptyList(),
    ) {
        val hasAnyContent: Boolean
            get() = !cardCode.isNullOrBlank() ||
                forwardCardFallback != null ||
                textContent.isNotEmpty() ||
                images.isNotEmpty() ||
                audios.isNotEmpty() ||
                videos.isNotEmpty() ||
                documents.isNotEmpty()

        fun requiresAsyncPreparation(serverBaseUrl: String): Boolean {
            if (forwardCardFallback != null || videos.isNotEmpty() || documents.isNotEmpty()) {
                return true
            }
            if (images.any { img ->
                    val resolved = resolveBridgeAssetUrl(img.url, serverBaseUrl, img.type)
                    resolved.isBlank() ||
                        resolved.startsWith("file://", ignoreCase = true) ||
                        resolved.startsWith("content://", ignoreCase = true)
                }
            ) {
                return true
            }
            if (audios.any { audio ->
                    val resolved = resolveBridgeAssetUrl(audio.url, serverBaseUrl, audio.type)
                    val hasHttp = resolved.startsWith("http://", ignoreCase = true) ||
                        resolved.startsWith("https://", ignoreCase = true)
                    audio.fid.isNullOrBlank() || !hasHttp
                }
            ) {
                return true
            }
            return false
        }
    }

    private fun stripForwardTextAndShiftOrders(
        rawContent: String,
        isMarkdown: Boolean,
        orders: List<Int?>,
    ): Pair<String, List<Int?>> {
        if (rawContent.isEmpty()) return "" to orders
        var working = if (isMarkdown) MessageMarkdownParser.stripMetadataLines(rawContent) else rawContent
        if ("[Forward:" in working || "[NestedForward:" in working) {
            working = MessageFormatter.stripForwardMarkers(working)
        }
        val (atStripped, afterAtOrders) = MessageFormatter.stripAtMarkupWithOrderShift(working, orders)
        val firstNonWs = atStripped.indexOfFirst { !it.isWhitespace() }
        if (firstNonWs < 0) return "" to List(afterAtOrders.size) { null }
        val lastNonWs = atStripped.indexOfLast { !it.isWhitespace() }
        val trimmed = atStripped.substring(firstNonWs, lastNonWs + 1)
        val shiftedOrders = afterAtOrders.map { ord ->
            ord?.let { (it - firstNonWs).coerceIn(0, trimmed.length) }
        }
        return trimmed to shiftedOrders
    }

    fun planForwardMessage(message: Message): ForwardMessagePlan {
        if (message.deleted || message.system) return ForwardMessagePlan()
        val rawCode = message.code?.trim().orEmpty()
        if (rawCode.isNotEmpty()) {
            val isJson = runCatching { JSONObject(rawCode) }.isSuccess
            return if (isJson) {
                ForwardMessagePlan(
                    cardCode = MessageFormatter.normalizeForwardJsonCode(rawCode),
                    cardMessageType = "json",
                )
            } else {
                ForwardMessagePlan(
                    cardCode = rawCode,
                    cardMessageType = "xml",
                )
            }
        }
        val forwardCard = MessageFormatter.parseForwardCard(message.content, message.code)
        if (forwardCard != null) {
            return ForwardMessagePlan(forwardCardFallback = forwardCard)
        }

        val images = message.files.filter { it.isImage }
        val audios = message.files.filter { it.isAudio }
        val videos = message.files.filter { it.isVideo }
        val documents = message.files.filter { !it.isImage && !it.isAudio && !it.isVideo }

        val preferredSourceText = if (
            !message.hikariaMarkdown.isNullOrBlank() &&
            images.none { it.order != null }
        ) {
            message.hikariaMarkdown
        } else {
            message.content
        }
        val (sanitizedText, shiftedOrders) = stripForwardTextAndShiftOrders(
            rawContent = preferredSourceText,
            isMarkdown = message.isMarkdown,
            orders = images.map { it.order },
        )
        val trimmedLower = sanitizedText.trim().lowercase()
        val isPlaceholderOnly = message.files.isNotEmpty() && (
            trimmedLower in FORWARD_PLACEHOLDER_TEXTS ||
                (images.isEmpty() && documents.isNotEmpty() && documents.any {
                    it.name?.trim()?.equals(sanitizedText.trim(), ignoreCase = true) == true
                })
            )
        val effectiveText = when {
            isPlaceholderOnly -> ""
            sanitizedText.isNotBlank() -> sanitizedText
            message.files.isEmpty() -> MessageFormatter.toPlainPreviewText(
                message.content,
                message.code,
                isMarkdown = message.isMarkdown,
            ).trim()
            else -> ""
        }
        val effectiveOrders = if (effectiveText.isEmpty()) List(shiftedOrders.size) { null } else shiftedOrders
        val isSticker = effectiveText.isEmpty() &&
            images.isNotEmpty() &&
            audios.isEmpty() &&
            videos.isEmpty() &&
            documents.isEmpty() &&
            images.all { MessageVisualClassifier.isDeclaredSticker(it) }

        return ForwardMessagePlan(
            textContent = effectiveText,
            images = images,
            imageOrders = effectiveOrders,
            isSticker = isSticker,
            audios = audios,
            videos = videos,
            documents = documents,
        )
    }

    fun buildForwardCopyPayload(
        roomId: Long,
        content: String,
        mediaItems: List<ForwardMediaItem> = emptyList(),
        sticker: Boolean = false,
        messageType: String? = null,
        imageSummary: String? = null,
        clientMsgId: String? = null,
        hikariaMarkdown: String? = null,
    ): JSONObject = JSONObject().apply {
        put("roomId", roomId)
        put("content", content)
        if (!clientMsgId.isNullOrBlank()) {
            put("clientMsgId", clientMsgId)
        }
        if (!hikariaMarkdown.isNullOrBlank() && messageType.isNullOrBlank()) {
            put(
                "hikaria",
                JSONObject()
                    .put("v", MessageMarkdownParser.HIKARIA_MIRAI_PROTOCOL_VERSION)
                    .put("markdown", hikariaMarkdown),
            )
        }
        put("at", JSONArray())
        if (!messageType.isNullOrBlank()) {
            put("messageType", messageType)
            return@apply
        }
        if (sticker) put("sticker", true)
        val cleanImageSummary = normalizeEffectiveImageSummary(imageSummary)
        if (mediaItems.isNotEmpty()) {
            var hasImageMedia = false
            val mediaArr = JSONArray()
            for (item in mediaItems) {
                val isNonAudio = !isAudioMime(item.type)
                val attachSummary = cleanImageSummary != null && isNonAudio
                if (attachSummary) hasImageMedia = true
                mediaArr.put(
                    JSONObject().apply {
                        put("type", item.type)
                        if (item.url.isNotBlank()) put("url", item.url)
                        if (!item.b64.isNullOrBlank()) put("b64", item.b64)
                        if (!item.fid.isNullOrBlank()) put("fid", item.fid)
                        item.order?.let { put("order", it) }
                        if (sticker && isNonAudio) {
                            put("asface", true)
                            put("isFace", true)
                            put("sub_type", MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER)
                            put("picSubType", MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER)
                        }
                        if (attachSummary) put("summary", cleanImageSummary)
                    },
                )
            }
            put("media", mediaArr)
            if (hasImageMedia && cleanImageSummary != null) {
                put("imageSummary", cleanImageSummary)
            }
        }
    }

    fun canRepeatMessage(message: Message): Boolean {
        if (message.deleted || message.system) return false
        if (!message.code.isNullOrBlank()) return true
        if (message.content.isNotBlank()) return true
        if (message.files.any { it.isImage && it.url.isNotBlank() }) return true
        if (message.files.any { it.isAudio && (it.url.isNotBlank() || !it.fid.isNullOrBlank()) }) return true
        return false
    }

    fun buildPlusOnePayload(
        roomId: Long,
        message: Message,
        imageSummary: String? = null,
        clientMsgId: String? = null,
        supportsHikariaPrivateProtocol: Boolean = false,
    ): JSONObject = JSONObject().apply {
        val cleanCode = message.code?.trim().orEmpty()
        val useCardMode = cleanCode.isNotEmpty()
        val hasInlineMidTextOrder = message.files.any { it.isImage && it.order != null }
        val repeatHikariaMarkdown = if (!useCardMode && !hasInlineMidTextOrder) {
            message.hikariaMarkdown?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val sourceContent = when {
            useCardMode -> cleanCode
            repeatHikariaMarkdown != null && supportsHikariaPrivateProtocol -> message.content
            repeatHikariaMarkdown != null -> repeatHikariaMarkdown
            else -> message.content
        }
        val hasAtMarkup = !useCardMode && (
            sourceContent.contains("IcaAt", ignoreCase = true) ||
                sourceContent.contains("IcalinguaAt", ignoreCase = true)
            )
        val (effectiveContent, extractedMentions) = if (hasAtMarkup) {
            MessageFormatter.extractEditableTextAndMentions(sourceContent)
        } else {
            sourceContent to emptyList()
        }
        put("roomId", roomId)
        put("content", effectiveContent)
        if (!clientMsgId.isNullOrBlank()) {
            put("clientMsgId", clientMsgId)
        }
        if (repeatHikariaMarkdown != null && supportsHikariaPrivateProtocol) {
            put(
                "hikaria",
                JSONObject()
                    .put("v", MessageMarkdownParser.HIKARIA_MIRAI_PROTOCOL_VERSION)
                    .put("markdown", repeatHikariaMarkdown),
            )
        }
        val atArray = JSONArray()
        for (mention in extractedMentions) {
            atArray.put(
                JSONObject().apply {
                    if (mention.isAll) {
                        put("id", "all")
                    } else if (mention.userId != null) {
                        put("id", mention.userId)
                    }
                    put("text", mention.text)
                },
            )
        }
        put("at", atArray)
        message.replyTo?.takeIf { it.messageId.isNotBlank() }?.let { reply ->
            put(
                "replyMessage",
                JSONObject().apply {
                    put("_id", reply.messageId)
                    put("content", reply.content)
                    if (reply.senderId != null && reply.senderId != 0L) put("senderId", reply.senderId)
                    put("username", reply.username)
                },
            )
        }
        if (useCardMode) {
            val msgType = if (runCatching { JSONObject(cleanCode) }.isSuccess) "json" else "xml"
            put("messageType", msgType)
            return@apply
        }
        val audio = message.files.firstOrNull { it.isAudio && (it.url.isNotBlank() || !it.fid.isNullOrBlank()) }
        val images = message.files.filter { it.isImage && it.url.isNotBlank() }
        if (audio != null) {
            put(
                "media",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("url", audio.url)
                            put("type", audio.type)
                            audio.fid?.takeIf { it.isNotBlank() }?.let { put("fid", it) }
                        },
                    )
                },
            )
        } else if (images.isNotEmpty()) {
            val cleanImageSummary = normalizeEffectiveImageSummary(imageSummary)
            val isStickerMessage = effectiveContent.isBlank() && images.all { MessageVisualClassifier.isDeclaredSticker(it) }
            val effectiveOrders = if (hasAtMarkup) {
                MessageFormatter.stripAtMarkupWithOrderShift(message.content, images.map { it.order }).second
            } else {
                images.map { it.order }
            }
            put(
                "media",
                JSONArray().apply {
                    for ((idx, img) in images.withIndex()) {
                        val imgIsSticker = isStickerMessage || MessageVisualClassifier.isDeclaredSticker(img)
                        put(
                            JSONObject().apply {
                                put("url", img.url)
                                put("type", img.type)
                                effectiveOrders[idx]?.let { put("order", it) }
                                if (imgIsSticker) {
                                    put("asface", true)
                                    put("isFace", true)
                                    put("sub_type", img.picSubType?.takeIf { MessageVisualClassifier.isStickerPicSubType(it) } ?: MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER)
                                    put("picSubType", img.picSubType?.takeIf { MessageVisualClassifier.isStickerPicSubType(it) } ?: MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER)
                                }
                                if (cleanImageSummary != null) put("summary", cleanImageSummary)
                            },
                        )
                    }
                },
            )
            if (cleanImageSummary != null) {
                put("imageSummary", cleanImageSummary)
            }
            if (isStickerMessage) {
                put("sticker", true)
            }
        }
    }

    fun buildRenewMessagePayload(msg: Message): JSONObject = JSONObject().apply {
        put("_id", msg.id)
        put("senderId", msg.senderId)
        put("username", msg.username)
        put("content", msg.content)
        put("timestamp", msg.timestamp)
        put("date", msg.date)
        put("time", msg.time)
        msg.role?.let { put("role", it) }
        msg.title?.let { put("title", it) }
        val filesArr = JSONArray()
        for (file in msg.files) {
            filesArr.put(
                JSONObject().apply {
                    put("type", file.type)
                    put("url", file.url)
                    file.order?.let { put("order", it) }
                    file.name?.let { put("name", it) }
                    file.fid?.let { put("fid", it) }
                    file.size?.let { put("size", it) }
                    file.width?.let { put("width", it) }
                    file.height?.let { put("height", it) }
                    if (file.isFace) put("isFace", true)
                    file.picSubType?.let { put("picSubType", it) }
                    file.summary?.takeIf { it.isNotBlank() }?.let { put("summary", it) }
                },
            )
        }
        put("files", filesArr)
    }

    fun buildLoginPayload(form: BridgeLoginForm, forceRefreshQr: Boolean = false): JSONObject = JSONObject().apply {
        val numericUin = form.username.trim().toLongOrNull()
        val rawPassword = form.password
        val hashedPassword = when {
            rawPassword.isEmpty() -> ""
            isMd5Hex32(rawPassword) -> rawPassword.lowercase(Locale.ROOT)
            else -> md5LowerHex(rawPassword)
        }
        put("username", numericUin ?: form.username.trim())
        put("password", hashedPassword)
        put("protocol", form.protocol)
        put("autologin", form.autologin)
        put("onlineStatus", form.onlineStatus)
        put("storageType", form.storageType)
        put("mdbConnStr", form.mdbConnStr)
        put("useNT", form.useNT)
        if (forceRefreshQr) {
            put("forceRefreshQr", true)
        }
        form.signAPIAddress?.let { put("signAPIAddress", it) }
        form.signAPIKey?.let { put("signAPIKey", it) }
        form.forceAlgoT544?.let { put("forceAlgoT544", it) }
        form.forceWt?.let { put("forceWt", it) }
        form.apkInfo?.let { put("apkInfo", it) }
        form.rdsHost?.let { put("rdsHost", it) }
        form.sqlHost?.let { put("sqlHost", it) }
        form.sqlUsername?.let { put("sqlUsername", it) }
        form.sqlPassword?.let { put("sqlPassword", it) }
        form.sqlDatabase?.let { put("sqlDatabase", it) }
    }

    fun buildRoomObject(room: Room): JSONObject = JSONObject().apply {
        put("roomId", room.roomId)
        put("roomName", room.roomName)
        put("index", room.index)
        put("unreadCount", room.unreadCount)
        put("priority", room.priority)
        put("notifyMode", room.notifyMode.code)
        put("utime", room.utime)
        put(
            "users",
            JSONArray().apply {
                put(JSONObject().apply { put("_id", 1); put("username", "1") })
                put(JSONObject().apply { put("_id", 2); put("username", "2") })
            },
        )
        put(
            "lastMessage",
            JSONObject().apply {
                put("content", room.lastMessage.content)
                put("timestamp", room.lastMessage.timestamp)
                put("username", room.lastMessage.username)
                room.lastMessage.userId?.let { put("userId", it) }
            },
        )
    }

    private val FAKE_FACE_REGEX = Regex("""\[Face:\s*(\d+)\]""")
    private val FAKE_QLOTTIE_FULL_REGEX = Regex("""^\[QLottie:\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*(\d+))?]$""")

    private fun appendTextAndFaceSegments(segs: JSONArray, text: String) {
        if (text.isEmpty()) return
        var cursor = 0
        for (match in FAKE_FACE_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                val chunk = text.substring(cursor, match.range.first)
                if (chunk.isNotEmpty()) {
                    segs.put(
                        JSONObject().apply {
                            put("type", "text")
                            put("data", JSONObject().apply { put("text", chunk) })
                        },
                    )
                }
            }
            val faceId = match.groupValues.getOrNull(1)?.toIntOrNull()
            if (faceId != null) {
                segs.put(
                    JSONObject().apply {
                        put("type", "face")
                        put("data", JSONObject().apply { put("id", faceId) })
                    },
                )
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            val tail = text.substring(cursor)
            if (tail.isNotEmpty()) {
                segs.put(
                    JSONObject().apply {
                        put("type", "text")
                        put("data", JSONObject().apply { put("text", tail) })
                    },
                )
            }
        }
    }

    private fun resolveFakeImageRef(
        rawUrl: String,
        resolvedLocalImageDataUris: Map<String, String>,
    ): String? {
        val trimmed = rawUrl.trim()
        val dataUri = when {
            trimmed.startsWith("data:", ignoreCase = true) -> trimmed
            else -> resolvedLocalImageDataUris[rawUrl] ?: resolvedLocalImageDataUris[trimmed]
        }
        if (!dataUri.isNullOrBlank()) {
            val idx = dataUri.indexOf("base64,", ignoreCase = true)
            if (idx >= 0) {
                return "base64://" + dataUri.substring(idx + 7)
            }
        }
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        return null
    }

    private fun appendFakeImageSegment(
        segs: JSONArray,
        file: MessageFile,
        resolvedLocalImageDataUris: Map<String, String>,
    ) {
        val imageRef = resolveFakeImageRef(file.url, resolvedLocalImageDataUris)
        if (imageRef != null) {
            segs.put(
                JSONObject().apply {
                    put("type", "image")
                    put(
                        "data",
                        JSONObject().apply {
                            put("file", imageRef)
                            put("type", "image")
                        },
                    )
                },
            )
        } else {
            segs.put(
                JSONObject().apply {
                    put("type", "text")
                    put("data", JSONObject().apply { put("text", "[图片]") })
                },
            )
        }
    }

    fun buildFakeMessagesArray(
        messages: List<Message>,
        resolvedLocalImageDataUris: Map<String, String> = emptyMap(),
    ): JSONArray {
        val sorted = messages.sortedBy { it.time }
        return JSONArray().apply {
            for (msg in sorted) {
                val segs = JSONArray()
                val rawCode = msg.code?.trim().orEmpty()
                if (rawCode.isNotEmpty()) {
                    val isJson = runCatching { JSONObject(rawCode) }.isSuccess
                    if (isJson) {
                        segs.put(
                            JSONObject().apply {
                                put("type", "json")
                                put(
                                    "data",
                                    JSONObject().apply {
                                        put("data", MessageFormatter.normalizeForwardJsonCode(rawCode))
                                    },
                                )
                            },
                        )
                    } else {
                        segs.put(
                            JSONObject().apply {
                                put("type", "xml")
                                put("data", JSONObject().apply { put("data", rawCode) })
                            },
                        )
                    }
                } else {
                    val qLottieMatch = FAKE_QLOTTIE_FULL_REGEX.matchEntire(msg.content.trim())
                    if (qLottieMatch != null) {
                        val packId = qLottieMatch.groupValues[1].toIntOrNull()
                        val faceId = qLottieMatch.groupValues[2].toIntOrNull()
                        val resultId = qLottieMatch.groupValues.getOrNull(3)?.toIntOrNull()
                        if (packId != null && faceId != null) {
                            segs.put(
                                JSONObject().apply {
                                    put("type", "face")
                                    put(
                                        "data",
                                        JSONObject().apply {
                                            put("id", faceId)
                                            put("qlottie", packId.toString())
                                            if (resultId != null) {
                                                put("extra", JSONObject().put("lottieType", 2).put("resultId", resultId).toString())
                                            }
                                        },
                                    )
                                },
                            )
                        }
                    }
                    if (segs.length() == 0) {
                        val plan = planForwardMessage(msg)
                        val text = plan.textContent
                        val hasOrderedImages = text.isNotEmpty() &&
                            plan.images.isNotEmpty() &&
                            plan.imageOrders.size == plan.images.size &&
                            plan.imageOrders.all { it != null && it >= 0 }
                        if (hasOrderedImages) {
                            val ordered = plan.images.mapIndexed { idx, file ->
                                Triple(idx, (plan.imageOrders[idx] ?: 0).coerceIn(0, text.length), file)
                            }.sortedWith(compareBy<Triple<Int, Int, MessageFile>> { it.second }.thenBy { it.first })
                            var cursor = 0
                            for ((_, order, file) in ordered) {
                                if (order > cursor) {
                                    appendTextAndFaceSegments(segs, text.substring(cursor, order))
                                }
                                appendFakeImageSegment(segs, file, resolvedLocalImageDataUris)
                                cursor = order
                            }
                            if (cursor < text.length) {
                                appendTextAndFaceSegments(segs, text.substring(cursor))
                            }
                        } else {
                            if (text.isNotEmpty()) {
                                appendTextAndFaceSegments(segs, text)
                            }
                            for (file in plan.images) {
                                appendFakeImageSegment(segs, file, resolvedLocalImageDataUris)
                            }
                        }
                        for (video in plan.videos) {
                            val label = video.name?.trim()?.takeIf { it.isNotEmpty() }?.let { "[视频] $it" } ?: "[视频]"
                            segs.put(
                                JSONObject().apply {
                                    put("type", "text")
                                    put("data", JSONObject().apply { put("text", label) })
                                },
                            )
                        }
                        for (audio in plan.audios) {
                            val label = audio.durationSec?.takeIf { it > 0 }?.let { "[语音 ${it}″]" } ?: "[语音]"
                            segs.put(
                                JSONObject().apply {
                                    put("type", "text")
                                    put("data", JSONObject().apply { put("text", label) })
                                },
                            )
                        }
                        for (doc in plan.documents) {
                            val label = doc.name?.trim()?.takeIf { it.isNotEmpty() }?.let { "[文件] $it" } ?: "[文件]"
                            segs.put(
                                JSONObject().apply {
                                    put("type", "text")
                                    put("data", JSONObject().apply { put("text", label) })
                                },
                            )
                        }
                    }
                }
                if (segs.length() == 0) {
                    val fallback = MessageFormatter.toPlainPreviewText(msg.content, msg.code, isMarkdown = msg.isMarkdown)
                        .ifBlank { "[消息]" }
                    segs.put(
                        JSONObject().apply {
                            put("type", "text")
                            put("data", JSONObject().apply { put("text", fallback) })
                        },
                    )
                }
                put(
                    JSONObject().apply {
                        put("user_id", if (msg.senderId != 0L) msg.senderId else 10000L)
                        put("nickname", msg.username.ifBlank { msg.senderId.toString() })
                        put("time", (msg.time / 1000L).coerceAtLeast(1L))
                        put("message", segs)
                    },
                )
            }
        }
    }

    fun buildChatGroupObject(group: ChatGroup): JSONObject = JSONObject().apply {
        put("name", group.name)
        put("index", group.index)
        put(
            "rooms",
            JSONArray().apply {
                group.rooms.forEach { put(it) }
            },
        )
        put("includeAllPersonal", group.includeAllPersonal)
    }

    fun parseSystemRequest(obj: JSONObject, fallbackFlag: String = ""): SystemRequest {
        val rawTime = obj.optLong("time", 0L)
        val normalizedTime = if (rawTime in 1L..999_999_999_999L) rawTime * 1000L else rawTime
        val flag = obj.optNullableString("flag") ?: fallbackFlag
        val groupId = obj.optLong("group_id", 0L)
        val explicitType = obj.optNullableString("request_type")
        val inferredType = when {
            explicitType != null -> explicitType
            groupId != 0L || flag.startsWith("milky_group_") -> "group"
            else -> "friend"
        }
        return SystemRequest(
            flag = flag,
            requestType = inferredType,
            subType = obj.optNullableString("sub_type").orEmpty(),
            userId = obj.optLong("user_id", 0L),
            nickname = obj.optNullableString("nickname").orEmpty(),
            groupId = groupId,
            groupName = obj.optNullableString("group_name").orEmpty(),
            source = obj.optNullableString("source").orEmpty(),
            comment = obj.optNullableString("comment").orEmpty(),
            time = normalizedTime,
        )
    }

    fun parseSystemRequestsMap(obj: JSONObject?): List<SystemRequest> {
        if (obj == null || obj.length() == 0) return emptyList()
        val list = ArrayList<SystemRequest>(obj.length())
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val itemObj = obj.optJSONObject(key) ?: continue
            val parsed = parseSystemRequest(itemObj, fallbackFlag = key)
            if (parsed.flag.isNotBlank()) {
                list.add(parsed)
            }
        }
        return list.sortedByDescending { it.time }
    }

    fun parseIgnoredChatsArray(arr: JSONArray?): List<IgnoredChat> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optLong("id", 0L)
                if (id == 0L) continue
                val name = obj.optNullableString("name") ?: id.toString()
                add(IgnoredChat(id = id, name = name))
            }
        }
    }

    fun parseGfsEntries(arr: JSONArray?): List<GfsEntry> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fid = obj.optNullableString("fid") ?: continue
                val name = obj.optNullableString("name") ?: fid
                val rawCreate = obj.optLong("create_time", 0L)
                val rawModify = obj.optLong("modify_time", 0L)
                add(
                    GfsEntry(
                        fid = fid,
                        pid = obj.optNullableString("pid") ?: "/",
                        name = name,
                        isDir = obj.optTruthyBoolean("is_dir", false),
                        size = obj.optLong("size", 0L).coerceAtLeast(0L),
                        createTime = normalizeEpochMillis(rawCreate),
                        modifyTime = normalizeEpochMillis(rawModify),
                        downloadTimes = obj.optInt("download_times", 0).coerceAtLeast(0),
                        userId = obj.optLong("user_id", 0L),
                        userName = obj.optNullableString("user_name").orEmpty(),
                        fileCount = obj.optInt("file_count", 0).coerceAtLeast(0),
                    ),
                )
            }
        }.sortedWith(
            compareByDescending<GfsEntry> { it.isDir }
                .thenByDescending { it.modifyTime }
                .thenBy { it.name.lowercase() },
        )
    }

    private fun normalizeEpochMillis(raw: Long): Long = when {
        raw <= 0L -> 0L
        raw < 10_000_000_000L -> raw * 1000L
        else -> raw
    }

    private fun parseReplyPreview(
        replyObj: JSONObject,
        selfUin: Long,
        serverBaseUrl: String,
        interner: ProtocolStringPool.SessionInterner? = null,
    ): ReplyPreview {
        val messageId = replyObj.optCleanAnyString("_id")
        val senderId = if (replyObj.has("senderId") && !replyObj.isNull("senderId")) replyObj.optLong("senderId") else null
        val rawUsername = replyObj.optNullableString("username").orEmpty()
        val isReplySelf = (selfUin != 0L && senderId == selfUin) || rawUsername == "You"
        val resolvedUsername = when {
            isReplySelf && (rawUsername.isBlank() || rawUsername == "You") -> ProtocolStringPool.SELF_USERNAME
            rawUsername.isNotBlank() -> interner?.intern(rawUsername) ?: ProtocolStringPool.canonicalStatic(rawUsername)
            senderId != null && senderId != 0L -> senderId.toString()
            else -> ProtocolStringPool.EMPTY
        }
        val deleted = replyObj.optTruthyBoolean("deleted", false)
        val files = parseReplyMessageFiles(replyObj, serverBaseUrl, interner)
        if (deleted) {
            // Clear potentially large card/text payloads on recalled replies while keeping legacy
            // parsed file references expected by BridgeJsonMapperTest#parsesRichReplyMessageFilesCodeDeletedAndRefreshesRkeyUrl.
            return ReplyPreview(
                messageId = messageId,
                username = resolvedUsername,
                content = ProtocolStringPool.EMPTY,
                senderId = senderId,
                files = files,
                code = null,
                deleted = true,
            )
        }
        val code = replyObj.optNullableString("code")
        val rawContent = replyObj.optCleanString("content")
        return ReplyPreview(
            messageId = messageId,
            username = resolvedUsername,
            content = rawContent,
            senderId = senderId,
            files = files,
            code = code,
            deleted = false,
        )
    }

    private fun parseReplyMessageFiles(
        replyObj: JSONObject,
        serverBaseUrl: String,
        interner: ProtocolStringPool.SessionInterner? = null,
    ): List<MessageFile> {
        val filesArr = replyObj.optJSONArray("files")
        val legacyFileObj = replyObj.optJSONObject("file")
        if (filesArr == null || filesArr.length() == 0) {
            return if (legacyFileObj != null) {
                listOf(parseMessageFile(legacyFileObj, serverBaseUrl, interner))
            } else {
                emptyList()
            }
        }
        val filesLen = filesArr.length()
        val files = ArrayList<MessageFile>(filesLen)
        for (i in 0 until filesLen) {
            filesArr.optJSONObject(i)?.let { files.add(parseMessageFile(it, serverBaseUrl, interner)) }
        }
        val legacyFile = legacyFileObj?.let { parseMessageFile(it, serverBaseUrl, interner) }
        if (files.isEmpty()) {
            return if (legacyFile != null) listOf(legacyFile) else emptyList()
        }
        if (legacyFile != null && legacyFile.url.isNotBlank()) {
            if (files.size == 1) {
                val first = files[0]
                val sameNtId = extractNtFileId(first.url)?.let { it == extractNtFileId(legacyFile.url) } == true
                if (first.url.isBlank() || (first.url != legacyFile.url && (sameNtId || first.type == legacyFile.type))) {
                    files[0] = first.copy(url = legacyFile.url)
                }
            } else {
                val legacyNtId = extractNtFileId(legacyFile.url)
                if (legacyNtId != null) {
                    for (i in files.indices) {
                        if (extractNtFileId(files[i].url) == legacyNtId && files[i].url != legacyFile.url) {
                            files[i] = files[i].copy(url = legacyFile.url)
                        }
                    }
                } else if (!legacyFile.fid.isNullOrBlank()) {
                    for (i in files.indices) {
                        if (files[i].fid == legacyFile.fid && files[i].url != legacyFile.url) {
                            files[i] = files[i].copy(url = legacyFile.url)
                        }
                    }
                }
            }
        }
        return files
    }

    fun parseMessageFiles(obj: JSONObject, serverBaseUrl: String): List<MessageFile> =
        parseMessageFilesInternal(obj, serverBaseUrl, interner = null)

    private fun parseMessageFilesInternal(
        obj: JSONObject,
        serverBaseUrl: String,
        interner: ProtocolStringPool.SessionInterner?,
    ): List<MessageFile> {
        val filesArr = obj.optJSONArray("files")
        if (filesArr != null && filesArr.length() > 0) {
            val len = filesArr.length()
            val result = ArrayList<MessageFile>(len)
            for (i in 0 until len) {
                filesArr.optJSONObject(i)?.let { result.add(parseMessageFile(it, serverBaseUrl, interner)) }
            }
            return result
        }
        val singleFile = obj.optJSONObject("file") ?: return emptyList()
        return listOf(parseMessageFile(singleFile, serverBaseUrl, interner))
    }

    private val STICKER_SUB_TYPE_NAMES = hashSetOf(
        "sticker",
        "face",
        "bface",
        "mface",
        "emoji",
        "emoticon",
        "animation",
        "animated_emoji",
        "market_face",
        "custom_face",
    )

    private val PIC_SUB_TYPE_KEYS = arrayOf(
        "picSubType",
        "pic_sub_type",
        "pic_subtype",
        "subType",
        "sub_type",
    )

    private val STICKER_FLAG_KEYS = arrayOf(
        "isFace",
        "is_face",
        "asface",
        "asFace",
        "as_face",
        "isSticker",
        "is_sticker",
        "sticker",
        "isEmoji",
        "is_emoji",
        "isEmoticon",
        "is_emoticon",
    )

    private val EMOJI_ID_KEYS = arrayOf(
        "emoji_id",
        "emojiId",
        "emoji_package_id",
        "emojiPackageId",
    )

    private fun JSONObject.hasNonZeroIdField(keys: Array<String>): Boolean {
        for (key in keys) {
            val value = opt(key)
            if (value == null || value === JSONObject.NULL) continue
            val nonZero = when (value) {
                is Number -> value.toLong() != 0L
                is String -> value.trim().let { it.isNotEmpty() && it != "0" && !it.equals("null", ignoreCase = true) }
                else -> false
            }
            if (nonZero) return true
        }
        return false
    }

    private fun parseMessageFile(
        fileObj: JSONObject,
        serverBaseUrl: String,
        interner: ProtocolStringPool.SessionInterner? = null,
    ): MessageFile {
        val rawMime = fileObj.optCleanString("type", ProtocolStringPool.MIME_OCTET_STREAM)
            .ifBlank { ProtocolStringPool.MIME_OCTET_STREAM }
        val mimeType = ProtocolStringPool.canonicalMime(rawMime).let { canonical ->
            if (canonical === rawMime && interner != null) interner.intern(canonical) else canonical
        }
        val rawUrl = fileObj.optCleanString("url")
        val resolvedUrl = resolveBridgeAssetUrl(rawUrl, serverBaseUrl, mimeType)

        // Single pass over PIC_SUB_TYPE_KEYS to resolve both numeric picSubType and string sticker label.
        var parsedPicSubType: Int? = null
        var isStickerLabel = false
        for (key in PIC_SUB_TYPE_KEYS) {
            val value = fileObj.opt(key) ?: continue
            if (value === JSONObject.NULL) continue
            if (parsedPicSubType == null) {
                when (value) {
                    is Number -> parsedPicSubType = value.toInt()
                    is String -> value.trim().toIntOrNull()?.let { parsedPicSubType = it }
                    else -> Unit
                }
            }
            if (!isStickerLabel && value is String) {
                val lower = value.trim().lowercase(Locale.ROOT)
                if (lower.isNotEmpty() && lower in STICKER_SUB_TYPE_NAMES) {
                    isStickerLabel = true
                }
            }
        }

        val rawSummary = (fileObj.optNullableString("summary") ?: fileObj.optNullableString("prompt"))
            ?.let(::sanitizeCustomMessageSummary)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val summary = ProtocolStringPool.canonicalSummary(rawSummary)?.let { canonical ->
            if (canonical === rawSummary && interner != null) interner.intern(canonical) else canonical
        }

        var isFace = isStickerLabel ||
            MessageVisualClassifier.isStickerPicSubType(parsedPicSubType) ||
            MessageVisualClassifier.isQqStickerSummary(summary)
        if (!isFace) {
            for (flagKey in STICKER_FLAG_KEYS) {
                if (fileObj.optTruthyBoolean(flagKey, false)) {
                    isFace = true
                    break
                }
            }
        }
        if (!isFace && fileObj.hasNonZeroIdField(EMOJI_ID_KEYS)) {
            isFace = true
        }

        val effectivePicSubType = when {
            isFace && parsedPicSubType == MessageVisualClassifier.QQ_PIC_SUB_TYPE_NORMAL ->
                MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER
            else -> parsedPicSubType
        }
        return MessageFile(
            type = mimeType,
            url = resolvedUrl,
            order = fileObj.optNullableIntSingle("order"),
            size = fileObj.optNullableLong("size"),
            name = fileObj.optNullableString("name"),
            fid = fileObj.optNullableString("fid"),
            durationSec = (fileObj.optNullableIntSingle("durationSec") ?: fileObj.optNullableIntSingle("duration"))
                ?.takeIf { it > 0 },
            width = fileObj.optNullableIntSingle("width"),
            height = fileObj.optNullableIntSingle("height"),
            isFace = isFace,
            picSubType = effectivePicSubType,
            summary = summary,
        )
    }

    private val AUDIO_RECORD_EXTS = hashSetOf("ogg", "opus", "mp3", "wav", "m4a", "amr", "aac", "silk", "slk")

    fun resolveBridgeAssetUrl(rawUrl: String, serverBaseUrl: String, mimeType: String = ""): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.equals("decoding", ignoreCase = true)) return "decoding"
        if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("data:", ignoreCase = true)
        ) {
            return trimmed
        }
        val base = serverBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return trimmed
        if (trimmed[0] == '/') {
            return "$base$trimmed"
        }
        if (trimmed.startsWith("records/", ignoreCase = true)) {
            return "$base/$trimmed"
        }
        val isBareFilename = !trimmed.contains("://") && !trimmed.contains('/')
        if (isBareFilename) {
            val isAudio = mimeType.startsWith("audio/", ignoreCase = true) ||
                run {
                    val dot = trimmed.lastIndexOf('.')
                    dot >= 0 && dot < trimmed.lastIndex &&
                        trimmed.substring(dot + 1).lowercase(Locale.ROOT) in AUDIO_RECORD_EXTS
                }
            if (isAudio) {
                return "$base/records/$trimmed"
            }
        }
        return trimmed
    }

    data class NtPicUrlParams(
        val fileId: String,
        val appid: String,
    )

    private fun decodeQueryParamValue(rawValue: String): String {
        val decoded = if ('%' in rawValue || '+' in rawValue) {
            runCatching { URLDecoder.decode(rawValue, "UTF-8") }.getOrDefault(rawValue)
        } else {
            rawValue
        }
        return decoded.trim()
    }

    fun isNtImageAppId(appid: String?): Boolean = appid == "1406" || appid == "1407"

    fun isNtVideoAppId(appid: String?): Boolean = appid == "1413" || appid == "1415"

    fun isNtMultimediaDownloadUrl(url: String): Boolean {
        val clean = url.trim()
        if (clean.length < 30) return false
        return clean.startsWith("https://multimedia.nt.qq.com.cn/download", ignoreCase = true) ||
            clean.startsWith("http://multimedia.nt.qq.com.cn/download", ignoreCase = true) ||
            clean.startsWith("https://gchat.qpic.cn/download", ignoreCase = true) ||
            clean.startsWith("http://gchat.qpic.cn/download", ignoreCase = true) ||
            clean.startsWith("https://c2cpicdw.qpic.cn/download", ignoreCase = true) ||
            clean.startsWith("http://c2cpicdw.qpic.cn/download", ignoreCase = true)
    }

    fun extractNtAppId(url: String): String? {
        val clean = url.trim()
        if (!isNtMultimediaDownloadUrl(clean)) return null
        val qIdx = clean.indexOf('?')
        if (qIdx < 0 || qIdx + 1 >= clean.length) return null
        val hashIdx = clean.indexOf('#', qIdx + 1)
        val queryEnd = if (hashIdx >= 0) hashIdx else clean.length
        var cursor = qIdx + 1
        while (cursor < queryEnd) {
            val amp = clean.indexOf('&', cursor)
            val pairEnd = if (amp in 0 until queryEnd) amp else queryEnd
            val eq = clean.indexOf('=', cursor)
            if (eq in (cursor + 1) until pairEnd &&
                eq - cursor == 5 &&
                clean.regionMatches(cursor, "appid", 0, 5, ignoreCase = true)
            ) {
                val decoded = decodeQueryParamValue(clean.substring(eq + 1, pairEnd))
                if (decoded.isNotEmpty()) return decoded
            }
            cursor = pairEnd + 1
        }
        return null
    }

    fun hasNtRkey(url: String): Boolean {
        val clean = url.trim()
        val qIdx = clean.indexOf('?')
        if (qIdx < 0 || qIdx + 1 >= clean.length) return false
        val hashIdx = clean.indexOf('#', qIdx + 1)
        val queryEnd = if (hashIdx >= 0) hashIdx else clean.length
        var cursor = qIdx + 1
        while (cursor < queryEnd) {
            val amp = clean.indexOf('&', cursor)
            val pairEnd = if (amp in 0 until queryEnd) amp else queryEnd
            val eq = clean.indexOf('=', cursor)
            if (eq in (cursor + 1) until pairEnd &&
                eq - cursor == 4 &&
                clean.regionMatches(cursor, "rkey", 0, 4, ignoreCase = true)
            ) {
                val decoded = decodeQueryParamValue(clean.substring(eq + 1, pairEnd))
                if (decoded.isNotEmpty()) return true
            }
            cursor = pairEnd + 1
        }
        return false
    }

    fun isMissingNtDownloadRkey(url: String): Boolean =
        isNtMultimediaDownloadUrl(url) && !hasNtRkey(url)

    fun extractNtDownloadParams(url: String, defaultAppId: String = "1407"): NtPicUrlParams? {
        val clean = url.trim()
        if (clean.length < 30) return null
        val isNtDownload = clean.startsWith("https://multimedia.nt.qq.com.cn/download", ignoreCase = true) ||
            clean.startsWith("http://multimedia.nt.qq.com.cn/download", ignoreCase = true) ||
            clean.startsWith("https://gchat.qpic.cn/download", ignoreCase = true) ||
            clean.startsWith("http://gchat.qpic.cn/download", ignoreCase = true)
        if (!isNtDownload) return null
        val qIdx = clean.indexOf('?')
        if (qIdx < 0 || qIdx + 1 >= clean.length) return null
        val hashIdx = clean.indexOf('#', qIdx + 1)
        val queryEnd = if (hashIdx >= 0) hashIdx else clean.length
        var fileId: String? = null
        var appId: String? = null
        var cursor = qIdx + 1
        while (cursor < queryEnd) {
            val amp = clean.indexOf('&', cursor)
            val pairEnd = if (amp in 0 until queryEnd) amp else queryEnd
            val eq = clean.indexOf('=', cursor)
            if (eq in (cursor + 1) until pairEnd) {
                val keyLen = eq - cursor
                if (fileId == null && keyLen == 6 && clean.regionMatches(cursor, "fileid", 0, 6, ignoreCase = true)) {
                    val decoded = decodeQueryParamValue(clean.substring(eq + 1, pairEnd))
                    if (decoded.isNotEmpty()) fileId = decoded
                } else if (appId == null && keyLen == 5 && clean.regionMatches(cursor, "appid", 0, 5, ignoreCase = true)) {
                    val decoded = decodeQueryParamValue(clean.substring(eq + 1, pairEnd))
                    if (decoded.isNotEmpty()) appId = decoded
                }
                if (fileId != null && appId != null) break
            }
            cursor = pairEnd + 1
        }
        val resolvedFileId = fileId?.takeIf { it.isNotBlank() } ?: return null
        val resolvedAppId = appId?.takeIf { it.isNotBlank() } ?: defaultAppId.ifBlank { "1407" }
        return NtPicUrlParams(fileId = resolvedFileId, appid = resolvedAppId)
    }

    fun extractNtPicParams(url: String, defaultAppId: String = "1407"): NtPicUrlParams? {
        val params = extractNtDownloadParams(url, defaultAppId = defaultAppId) ?: return null
        return if (isNtImageAppId(params.appid)) params else null
    }

    fun extractNtFileId(url: String): String? {
        val clean = url.trim()
        if (clean.isEmpty()) return null
        val qIdx = clean.indexOf('?')
        if (qIdx < 0 || qIdx + 1 >= clean.length) return null
        val hashIdx = clean.indexOf('#', qIdx + 1)
        val queryEnd = if (hashIdx >= 0) hashIdx else clean.length
        var cursor = qIdx + 1
        while (cursor < queryEnd) {
            val amp = clean.indexOf('&', cursor)
            val pairEnd = if (amp in 0 until queryEnd) amp else queryEnd
            val eq = clean.indexOf('=', cursor)
            if (eq in (cursor + 1) until pairEnd &&
                eq - cursor == 6 &&
                clean.regionMatches(cursor, "fileid", 0, 6, ignoreCase = true)
            ) {
                val decoded = decodeQueryParamValue(clean.substring(eq + 1, pairEnd))
                if (decoded.isNotEmpty()) return decoded
            }
            cursor = pairEnd + 1
        }
        return null
    }

    private fun mapReactionDisplay(id: String, type: Int): String {
        if (type == 2) {
            val codePoint = id.toIntOrNull()
            if (codePoint != null && codePoint in 1..0x10FFFF && codePoint !in 0xD800..0xDFFF) {
                return runCatching { String(Character.toChars(codePoint)) }.getOrDefault("[$id]")
            }
        }
        return when (id) {
            "76" -> "👍"
            "66" -> "❤️"
            "175" -> "🎉"
            "181" -> "🔥"
            "63" -> "🌹"
            "128077" -> "👍"
            "10084" -> "❤️"
            "128293" -> "🔥"
            else -> {
                val faceName = if (type == 1) {
                    id.trim().toIntOrNull()?.let { QqFaceCatalog.nameById[it] }
                } else {
                    null
                }
                if (faceName != null) "[$faceName]" else "[$id]"
            }
        }
    }

    fun parseHistorySyncProgress(obj: JSONObject): HistorySyncProgress = HistorySyncProgress(
        active = obj.optTruthyBoolean("active", false),
        phase = obj.optCleanString("phase", "idle").ifBlank { "idle" },
        reason = obj.optCleanString("reason", "manual").ifBlank { "manual" },
        completedRooms = obj.optInt("completedRooms", 0).coerceAtLeast(0),
        totalRooms = obj.optInt("totalRooms", 0).coerceAtLeast(0),
        syncedMessages = obj.optInt("syncedMessages", 0).coerceAtLeast(0),
        updatedRooms = obj.optInt("updatedRooms", 0).coerceAtLeast(0),
        currentRoomId = obj.optLong("currentRoomId", 0L),
        currentRoomName = obj.optCleanString("currentRoomName"),
        error = obj.optNullableString("error"),
    )

    fun parseRoomHistoryFetchProgress(obj: JSONObject): RoomHistoryFetchProgress = RoomHistoryFetchProgress(
        roomId = obj.optLong("roomId", 0L),
        roomName = obj.optCleanString("roomName"),
        active = obj.optTruthyBoolean("active", false),
        phase = obj.optCleanString("phase", "fetching").ifBlank { "fetching" },
        fetchedCount = obj.optInt("fetchedCount", 0).coerceAtLeast(0),
        scannedCount = obj.optInt("scannedCount", 0).coerceAtLeast(0),
        pages = obj.optInt("pages", 0).coerceAtLeast(0),
        error = obj.optNullableString("error"),
    )

    fun parseHistorySyncAck(obj: JSONObject): HistorySyncAck = HistorySyncAck(
        ok = obj.optTruthyBoolean("ok", true),
        totalRooms = obj.optInt("totalRooms", 0).coerceAtLeast(0),
        updatedRooms = obj.optInt("updatedRooms", 0).coerceAtLeast(0),
        syncedMessages = obj.optInt("syncedMessages", 0).coerceAtLeast(0),
        joinedExisting = obj.optTruthyBoolean("joinedExisting", false),
        stopped = obj.optTruthyBoolean("stopped", false),
        error = obj.optNullableString("error"),
    )

    fun parseRoomHistoryFetchAck(obj: JSONObject): RoomHistoryFetchAck = RoomHistoryFetchAck(
        ok = obj.optTruthyBoolean("ok", true),
        roomId = obj.optLong("roomId", 0L),
        fetchedCount = obj.optInt("fetchedCount", 0).coerceAtLeast(0),
        scannedCount = obj.optInt("scannedCount", 0).coerceAtLeast(0),
        stopped = obj.optTruthyBoolean("stopped", false),
        error = obj.optNullableString("error"),
    )

    fun parseMessageCalendarDays(obj: JSONObject?, baseUrl: String): List<ChatCalendarDaySummary> {
        val arr = obj?.optJSONArray("days") ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val epochDay = item.optNullableLong("epochDay") ?: continue
                val firstMessageId = item.optCleanAnyString("firstMessageId").trim()
                if (firstMessageId.isEmpty()) continue
                val firstTime = item.optNullableLong("firstTime") ?: 0L
                val count = (item.optNullableIntSingle("count") ?: 0).coerceAtLeast(1)
                val rawPreviewUrl = item.optNullableString("previewImageUrl")
                val resolvedPreview = rawPreviewUrl?.let { resolveBridgeAssetUrl(it, baseUrl) }?.takeIf { it.isNotBlank() }
                val previewMsgId = item.optNullableString("previewMessageId")
                val previewFileId = item.optNullableString("previewFileId")
                add(
                    ChatCalendarDaySummary(
                        epochDay = epochDay,
                        firstMessageId = firstMessageId,
                        firstTime = firstTime,
                        count = count,
                        previewImageUrl = resolvedPreview,
                        previewMessageId = previewMsgId,
                        previewFileId = previewFileId,
                    ),
                )
            }
        }
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        val value = opt(key) ?: return null
        if (value === JSONObject.NULL) return null
        return when (value) {
            is Number -> value.toLong()
            is String -> value.trim().toLongOrNull() ?: optLong(key)
            else -> optLong(key)
        }
    }

    private fun JSONObject.optNullableIntSingle(key: String): Int? {
        val value = opt(key) ?: return null
        if (value === JSONObject.NULL) return null
        return when (value) {
            is Number -> value.toInt()
            is String -> value.trim().toIntOrNull() ?: optInt(key)
            else -> optInt(key)
        }
    }

    private fun JSONObject.optNullableTruthyBoolean(key: String): Boolean? {
        val value = opt(key) ?: return null
        if (value === JSONObject.NULL) return null
        return when (value) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            is String -> value.equals("true", ignoreCase = true) || value == "1"
            else -> false
        }
    }

    private fun JSONObject.optTruthyBoolean(key: String, default: Boolean = false): Boolean {
        val value = opt(key) ?: return default
        if (value === JSONObject.NULL) return default
        return when (value) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            is String -> value.equals("true", ignoreCase = true) || value == "1"
            else -> default
        }
    }

    private fun JSONObject.optCleanString(key: String, fallback: String = ""): String {
        val value = opt(key) ?: return fallback
        if (value === JSONObject.NULL) return fallback
        return if (value is String) value else value.toString()
    }

    private fun JSONObject.optCleanAnyString(key: String, fallback: String = ""): String {
        val value = opt(key) ?: return fallback
        if (value === JSONObject.NULL) return fallback
        return if (value is String) value else value.toString()
    }

    private fun JSONObject.optNullableString(key: String): String? {
        val value = opt(key) ?: return null
        if (value === JSONObject.NULL) return null
        val s = if (value is String) value else value.toString()
        return s.takeIf { it.isNotEmpty() && it != "null" }
    }

    private fun JSONObject.optPresentString(key: String): String? {
        val value = opt(key) ?: return null
        if (value === JSONObject.NULL) return null
        return if (value is String) value else value.toString()
    }

    private fun JSONObject.optPresentBoolean(key: String): Boolean? {
        val value = opt(key) ?: return null
        if (value === JSONObject.NULL) return null
        return when (value) {
            is Boolean -> value
            is String -> value.equals("true", ignoreCase = true)
            else -> optBoolean(key)
        }
    }
}
