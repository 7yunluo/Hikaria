// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.model

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.data.BridgeEndpointPolicy

enum class MentionType {
    NONE,
    ME,
    ALL,
}

enum class NotificationMode(
    val id: String,
    val label: String,
) {
    QQ_NATIVE("qq_native", "QQ 原生通知"),
    PRIORITY("priority", "通知优先级"),
    ;

    companion object {
        fun fromId(id: String?): NotificationMode? {
            val clean = id?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return when (clean) {
                "qq_native" -> QQ_NATIVE
                "priority" -> PRIORITY
                else -> null
            }
        }
    }
}

enum class RoomNotifyMode(
    val code: Int,
    val label: String,
    val shortLabel: String,
) {
    NOTIFY(1, "允许消息提醒", "正常提醒"),
    RECEIVE_NO_NOTIFY(4, "接收消息但不提醒", "免打扰"),
    GROUP_ASSISTANT(2, "收进群助手且不提醒", "群助手"),
    BLOCK(3, "屏蔽群消息", "已屏蔽"),
    ;

    val isMuted: Boolean get() = this != NOTIFY
    val isInGroupAssistant: Boolean get() = this == GROUP_ASSISTANT
    val isBlocked: Boolean get() = this == BLOCK

    fun normalizeForRoom(isGroup: Boolean): RoomNotifyMode =
        if (!isGroup && (this == GROUP_ASSISTANT || this == BLOCK)) RECEIVE_NO_NOTIFY else this

    fun toLegacyPriority(isGroup: Boolean): Int =
        if (this == NOTIFY) (if (isGroup) 3 else 4) else 1

    companion object {
        private val GROUP_OPTIONS: List<RoomNotifyMode> =
            listOf(NOTIFY, RECEIVE_NO_NOTIFY, GROUP_ASSISTANT, BLOCK)
        private val PRIVATE_OPTIONS: List<RoomNotifyMode> =
            listOf(NOTIFY, RECEIVE_NO_NOTIFY)

        fun optionsFor(isGroup: Boolean): List<RoomNotifyMode> =
            if (isGroup) GROUP_OPTIONS else PRIVATE_OPTIONS

        fun fromCode(
            code: Int?,
            isGroup: Boolean,
            fallbackPriority: Int = if (isGroup) 2 else 4,
        ): RoomNotifyMode {
            val raw = when (code) {
                1 -> NOTIFY
                2 -> GROUP_ASSISTANT
                3 -> BLOCK
                4 -> RECEIVE_NO_NOTIFY
                else -> if (fallbackPriority <= 1) RECEIVE_NO_NOTIFY else NOTIFY
            }
            return raw.normalizeForRoom(isGroup)
        }
    }
}

@Immutable
data class MessageSearchCursor(
    val time: Long,
    val id: String,
    val roomId: Long,
    val offset: Int,
)

enum class SearchTimeRange(val label: String, val durationMs: Long?) {
    ALL("全部时间", null),
    LAST_7_DAYS("近 7 天", 7L * 24 * 3600_000L),
    LAST_30_DAYS("近 30 天", 30L * 24 * 3600_000L),
    LAST_180_DAYS("近半年", 180L * 24 * 3600_000L),
    ;

    fun computeBounds(nowMs: Long = System.currentTimeMillis()): Pair<Long?, Long?> {
        val d = durationMs ?: return null to null
        return (nowMs - d) to nowMs
    }
}

@Immutable
data class LastMessage(
    val content: String = "",
    val timestamp: String = "",
    val username: String = "",
    val userId: Long? = null,
)

@Immutable
data class Room(
    val roomId: Long,
    val roomName: String,
    val index: Int = 0, // > 0 表示置顶
    val unreadCount: Int = 0,
    val priority: Int = 3, // 1..5
    val notifyMode: RoomNotifyMode = RoomNotifyMode.NOTIFY,
    val utime: Long = 0L,
    val mention: MentionType = MentionType.NONE,
    val atMessageId: String? = null,
    val lastMessage: LastMessage = LastMessage(),
    val memberCount: Int = 0,
    val online: Boolean? = null,
) {
    @Transient
    private var cachedAvatarUrl: String? = null

    val isGroup: Boolean get() = roomId < 0
    val isPinned: Boolean get() = index > 0
    val avatarUrl: String
        get() = cachedAvatarUrl ?: buildQqAvatarUrl(roomId).also { cachedAvatarUrl = it }
    val effectiveMention: MentionType get() = if (isGroup) mention else MentionType.NONE
    val effectiveNotifyMode: RoomNotifyMode get() = notifyMode.normalizeForRoom(isGroup)
    val isMuted: Boolean get() = effectiveNotifyMode.isMuted
    val isInGroupAssistant: Boolean get() = isGroup && effectiveNotifyMode.isInGroupAssistant
    val isBlockedGroup: Boolean get() = isGroup && effectiveNotifyMode.isBlocked

    fun isMutedIn(mode: NotificationMode, notifyPriority: Int): Boolean = when (mode) {
        NotificationMode.QQ_NATIVE -> isMuted
        NotificationMode.PRIORITY -> priority < notifyPriority.coerceIn(1, 5)
    }

    fun isBlockedIn(mode: NotificationMode): Boolean = mode == NotificationMode.QQ_NATIVE && isBlockedGroup

    fun isInGroupAssistantIn(mode: NotificationMode): Boolean = mode == NotificationMode.QQ_NATIVE && isInGroupAssistant

    fun isNotifiableUnreadIn(
        mode: NotificationMode,
        notifyPriority: Int,
        requireUnreadCount: Boolean = true,
    ): Boolean {
        if (isBlockedIn(mode)) return false
        // 未读与强提醒筛选器仅保留 @我 穿透免打扰，@全体成员 不再视为强提醒
        val hasStrongMention = effectiveMention == MentionType.ME
        if (requireUnreadCount) {
            if (unreadCount <= 0) return false
        } else if (unreadCount <= 0 && !hasStrongMention) {
            return false
        }
        return if (!isMutedIn(mode, notifyPriority)) true else hasStrongMention
    }

    fun isCountedAsUnreadIn(
        mode: NotificationMode,
        notifyPriority: Int,
        includeMutedInUnread: Boolean,
        requireUnreadCount: Boolean = true,
    ): Boolean {
        if (isBlockedIn(mode)) return false
        return if (includeMutedInUnread) {
            if (requireUnreadCount) unreadCount > 0 else (unreadCount > 0 || effectiveMention != MentionType.NONE)
        } else {
            isNotifiableUnreadIn(mode, notifyPriority, requireUnreadCount)
        }
    }
}

@Immutable
data class ChatGroup(
    val name: String,
    val index: Int,
    val rooms: List<Long>,
    val includeAllPersonal: Boolean = false,
)

@Immutable
data class IgnoredChat(
    val id: Long,
    val name: String,
)

@Immutable
data class GfsEntry(
    val fid: String,
    val pid: String = "/",
    val name: String,
    val isDir: Boolean = false,
    val size: Long = 0L,
    val createTime: Long = 0L,
    val modifyTime: Long = 0L,
    val downloadTimes: Int = 0,
    val userId: Long = 0L,
    val userName: String = "",
    val fileCount: Int = 0,
)

@Immutable
data class GroupAnnouncementImage(
    val id: String,
    val width: Int = 0,
    val height: Int = 0,
) {
    val previewUrl: String get() = "https://gdynamic.qpic.cn/gdynamic/$id/628"
    val originalUrl: String get() = "https://gdynamic.qpic.cn/gdynamic/$id/0"
}

@Immutable
data class GroupAnnouncementSettings(
    val isShowEditCard: Boolean = false,
    val tipWindowType: Int = 1,
    val confirmRequired: Boolean = true,
)

@Immutable
data class GroupAnnouncement(
    val fid: String,
    val senderUin: Long,
    val senderName: String = "",
    val publishTimeSec: Long = 0L,
    val text: String = "",
    val images: List<GroupAnnouncementImage> = emptyList(),
    val pinned: Boolean = false,
    val isNewMemberNotice: Boolean = false,
    val type: Int = 1,
    val readCount: Int = 0,
    val isRead: Boolean = false,
    val settings: GroupAnnouncementSettings = GroupAnnouncementSettings(),
)

@Immutable
data class GroupAnnouncementPage(
    val items: List<GroupAnnouncement>,
    val nextIndex: Int?,
    val hasMore: Boolean,
    val canEdit: Boolean,
    val role: Int = 1,
)

@Immutable
data class GroupAnnouncementDraft(
    val fid: String? = null,
    val text: String,
    val pinned: Boolean = false,
    val isNewMemberNotice: Boolean = false,
    val settings: GroupAnnouncementSettings = GroupAnnouncementSettings(),
    val existingImage: GroupAnnouncementImage? = null,
    val removedExistingImage: Boolean = false,
    val newImageBytes: ByteArray? = null,
    val newImageName: String? = null,
    val newImageWidth: Int = 0,
    val newImageHeight: Int = 0,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GroupAnnouncementDraft) return false
        return fid == other.fid &&
            text == other.text &&
            pinned == other.pinned &&
            isNewMemberNotice == other.isNewMemberNotice &&
            settings == other.settings &&
            existingImage == other.existingImage &&
            removedExistingImage == other.removedExistingImage &&
            ((newImageBytes == null && other.newImageBytes == null) ||
                (newImageBytes != null && other.newImageBytes != null && newImageBytes.contentEquals(other.newImageBytes))) &&
            newImageName == other.newImageName &&
            newImageWidth == other.newImageWidth &&
            newImageHeight == other.newImageHeight
    }

    override fun hashCode(): Int {
        var result = fid?.hashCode() ?: 0
        result = 31 * result + text.hashCode()
        result = 31 * result + pinned.hashCode()
        result = 31 * result + isNewMemberNotice.hashCode()
        result = 31 * result + settings.hashCode()
        result = 31 * result + (existingImage?.hashCode() ?: 0)
        result = 31 * result + removedExistingImage.hashCode()
        result = 31 * result + (newImageBytes?.contentHashCode() ?: 0)
        result = 31 * result + (newImageName?.hashCode() ?: 0)
        result = 31 * result + newImageWidth
        result = 31 * result + newImageHeight
        return result
    }
}

enum class GroupEssenceSegmentKind {
    TEXT,
    FACE,
    IMAGE,
    SHARE,
    VIDEO,
    FILE,
    UNKNOWN,
}

@Immutable
data class GroupEssenceSegment(
    val kind: GroupEssenceSegmentKind,
    val text: String = "",
    val faceId: Int? = null,
    val imageUrl: String = "",
    val url: String = "",
    val title: String = "",
    val summary: String = "",
)

@Immutable
data class GroupEssenceMessage(
    val id: String,
    val msgSeq: Long,
    val msgRandom: Long = 0L,
    val senderUin: Long = 0L,
    val senderNick: String = "",
    val senderTimeSec: Long = 0L,
    val addDigestUin: Long = 0L,
    val addDigestNick: String = "",
    val addDigestTimeSec: Long = 0L,
    val segments: List<GroupEssenceSegment> = emptyList(),
    val canRemove: Boolean = false,
    val rawMessageId: String = "",
)

@Immutable
data class GroupEssencePage(
    val items: List<GroupEssenceMessage>,
    val nextPageStart: Int?,
    val hasMore: Boolean,
    val canManage: Boolean = false,
)

@Immutable
data class GroupAlbum(
    val id: String,
    val name: String,
    val description: String = "",
    val photoCount: Int = 0,
    val coverUrl: String = "",
    val createTimeSec: Long = 0L,
    val modifyTimeSec: Long = 0L,
    val creatorUin: Long = 0L,
    val creatorName: String = "",
)

@Immutable
data class GroupAlbumPage(
    val items: List<GroupAlbum>,
    val total: Int = 0,
    val nextStart: Int? = null,
    val hasMore: Boolean = false,
)

@Immutable
data class GroupAlbumPhoto(
    val id: String,
    val lloc: String,
    val sloc: String = "",
    val name: String = "",
    val description: String = "",
    val previewUrl: String = "",
    val originalUrl: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val uploadTimeSec: Long = 0L,
    val uploaderUin: Long = 0L,
    val uploaderName: String = "",
    val isVideo: Boolean = false,
    val videoUrl: String = "",
)

@Immutable
data class GroupAlbumPhotoPage(
    val items: List<GroupAlbumPhoto>,
    val total: Int = 0,
    val nextStart: Int? = null,
    val attachInfo: String = "",
    val hasMore: Boolean = false,
)

enum class GroupHonorCategory(
    val typeCode: Int,
    val label: String,
    val subtitle: String,
) {
    TALKATIVE(1, "龙王", "群聊发言最活跃成员"),
    PERFORMER(2, "群聊之火", "近期持续活跃发言"),
    LEGEND(3, "群聊炽焰", "长期高活跃核心成员"),
    STRONG_NEWBIE(4, "冒尖小春笋", "近期表现突出的新成员"),
    EMOTION(5, "快乐源泉", "表情包与互动达人"),
}

@Immutable
data class GroupHonorMember(
    val userId: Long,
    val nickname: String,
    val avatarUrl: String = "",
    val description: String = "",
    val dayCount: Int = 0,
    val isCurrent: Boolean = false,
)

@Immutable
data class GroupHonorBoard(
    val category: GroupHonorCategory,
    val currentTalkative: GroupHonorMember? = null,
    val members: List<GroupHonorMember> = emptyList(),
)

@Immutable
data class QqWebAppTarget(
    val title: String,
    val url: String,
    val cookieDomain: String,
    val userAgent: String? = null,
)

@Immutable
data class MessageFile(
    val type: String,
    val url: String = "",
    val order: Int? = null,
    val size: Long? = null,
    val name: String? = null,
    val fid: String? = null,
    val durationSec: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val isFace: Boolean = false,
    val picSubType: Int? = null,
    val summary: String? = null,
    val waveform: List<Int> = emptyList(),
) {
    val isImage: Boolean get() = type.startsWith("image/")
    val isAudio: Boolean get() = type.startsWith("audio/")
    val isVideo: Boolean get() = type.startsWith("video/")
}

@Immutable
data class MessageReaction(
    val id: String,
    val type: Int = 1,
    val emoji: String,
    val count: Int,
    val isClicked: Boolean,
    val userIds: List<Long> = emptyList(),
)

@Immutable
data class MessageReactionUser(
    val userId: Long,
    val nickname: String = "",
    val card: String = "",
    val role: String? = null,
    val title: String? = null,
    val isSelf: Boolean = false,
) {
    val displayName: String
        get() = card.ifBlank { nickname.ifBlank { userId.toString() } }
}

@Immutable
data class MessageReactionUsersResult(
    val users: List<MessageReactionUser> = emptyList(),
    val totalCount: Int = 0,
    val isComplete: Boolean = false,
    val source: String = "cache",
    val unsupportedByServer: Boolean = false,
    val error: String? = null,
)

@Immutable
data class MessageReactionUsersDisplay(
    val users: List<MessageReactionUser> = emptyList(),
    val totalCount: Int = 0,
    val missingCount: Int = 0,
    val unsupportedByServer: Boolean = false,
    val error: String? = null,
)

@Immutable
data class ReplyPreview(
    val messageId: String,
    val username: String,
    val content: String,
    val senderId: Long? = null,
    val files: List<MessageFile> = emptyList(),
    val code: String? = null,
    val deleted: Boolean = false,
) {
    companion object {
        fun fromMessage(message: Message): ReplyPreview = ReplyPreview(
            messageId = message.id,
            username = message.username,
            content = if (message.deleted) "" else message.content,
            senderId = message.senderId.takeIf { it != 0L },
            files = if (message.deleted) emptyList() else message.files,
            code = if (message.deleted) null else message.code,
            deleted = message.deleted,
        )
    }
}

enum class SendStatus {
    SENT,
    SENDING,
    FAILED,
}

@Immutable
data class MessageButton(
    val label: String,
    val visitedLabel: String? = null,
    val url: String = "",
)

@Immutable
data class RichCardInfo(
    val appLabel: String,
    val title: String,
    val desc: String = "",
    val previewUrl: String? = null,
    val jumpUrl: String? = null,
    val iconUrl: String? = null,
    val sourceTag: String? = null,
)

@Immutable
data class InlineCommandAction(
    val command: String,
    val reply: Boolean = false,
)

/** QQ 服务端对合并转发中隐私屏蔽发送者返回的固定占位 UIN。 */
const val QQ_FORWARD_MASKED_SENDER_ID: Long = 1094950020L

/** 判断 senderId 是否为真实有效的 QQ 发送者（排除 0/负数及合并转发脱敏占位号）。 */
fun isRealQqSenderId(senderId: Long): Boolean =
    senderId > 0L && senderId != QQ_FORWARD_MASKED_SENDER_ID

@Immutable
data class Message(
    val id: String,
    val roomId: Long,
    val senderId: Long,
    val username: String,
    val content: String,
    val timestamp: String,
    val date: String = "今天",
    val time: Long,
    val isSelf: Boolean = false,
    val role: String? = null, // "owner" / "admin" / "member"
    val title: String? = null, // QQ group special title or "匿名"
    val files: List<MessageFile> = emptyList(),
    val replyTo: ReplyPreview? = null,
    val reactions: List<MessageReaction> = emptyList(),
    val deleted: Boolean = false,
    val reveal: Boolean = false,
    val system: Boolean = false,
    val recallInfo: String? = null,
    val code: String? = null,
    val sendStatus: SendStatus = SendStatus.SENT,
    val buttonRows: List<List<MessageButton>> = emptyList(),
    val isMarkdown: Boolean = false,
    val hikariaMarkdown: String? = null,
    val roomName: String? = null,
    val mention: MentionType = MentionType.NONE,
    val senderAvatarUrl: String? = null,
    val clientMsgId: String? = null,
) {
    val hasRealSenderId: Boolean
        get() = isRealQqSenderId(senderId)

    fun resolveSenderAvatarUrl(fallbackUserId: Long = 0L): String {
        val explicit = senderAvatarUrl?.trim().orEmpty()
        if (explicit.isNotEmpty()) return explicit
        val targetId = if (hasRealSenderId) senderId else fallbackUserId
        return buildQqAvatarUrl(targetId)
    }

    /** 用于昵称配色与兜底头像调色板，避免合并转发脱敏占位号全部显示成同一种颜色。 */
    val senderVisualId: Long
        get() {
            if (hasRealSenderId) return senderId
            val cleanName = username.trim()
            val cleanAvatar = senderAvatarUrl?.trim().orEmpty()
            if (cleanName.isEmpty() && cleanAvatar.isEmpty()) return 0L
            var hash = -3750763034362895579L
            for (ch in cleanName) {
                hash = (hash xor ch.code.toLong()) * 1099511628211L
            }
            hash = (hash xor 0x1FL) * 1099511628211L
            for (ch in cleanAvatar) {
                hash = (hash xor ch.code.toLong()) * 1099511628211L
            }
            val positive = hash and Long.MAX_VALUE
            return if (positive == 0L) 1L else positive
        }
}

@Immutable
data class NotificationSyncResult(
    val syncedGroups: Int = 0,
    val syncedFriends: Int = 0,
) {
    val syncedTotal: Int get() = syncedGroups + syncedFriends

    fun toSummaryToast(): String = when {
        syncedGroups > 0 && syncedFriends > 0 ->
            "已从 QQ 同步 $syncedGroups 个群聊和 $syncedFriends 个私聊的通知设置"
        syncedGroups > 0 ->
            "已从 QQ 同步 $syncedGroups 个群聊的通知设置"
        syncedFriends > 0 ->
            "已从 QQ 同步 $syncedFriends 个私聊的通知设置"
        else ->
            "QQ 通知设置已是最新"
    }
}

@Immutable
data class BridgeNotifyEvent(
    val priority: Int,
    val notifyMode: RoomNotifyMode? = null,
    val roomId: Long,
    val mention: MentionType,
    val isSelfMsg: Boolean,
    val title: String,
    val body: String,
    val imageUrl: String? = null,
)

@Immutable
data class StickerItem(
    val url: String,
    val thumbnailUrl: String = url,
)

@Immutable
data class ForwardCardInfo(
    val resId: String,
    val fileName: String = "MultiMsg",
    val nestedFileName: String = "",
    val fallbackResId: String = "",
    val title: String,
    val previewLines: List<String> = emptyList(),
    val footer: String = "聊天记录",
)

@Immutable
data class ContactItem(
    val id: Long, // > 0 好友 QQ， < 0 群号取负
    val name: String,
    val remark: String = "",
    val category: String = "",
    val isGroup: Boolean = false,
    val memberCount: Int = 0,
    val online: Boolean? = null,
    val signature: String = "",
) {
    @Transient
    private var cachedAvatarUrl: String? = null

    val avatarUrl: String
        get() = cachedAvatarUrl ?: buildQqAvatarUrl(id).also { cachedAvatarUrl = it }
}

@Immutable
data class GroupMember(
    val userId: Long,
    val nickname: String,
    val card: String = "",
    val role: String = "member",
    val title: String? = null,
    val sex: String = "",
    val age: Int = 0,
    val area: String = "",
    val level: String = "",
    val joinTime: Long = 0L,
    val lastSentTime: Long = 0L,
    val shutupTime: Long = 0L,
) {
    val displayName: String
        get() = card.ifBlank { nickname.ifBlank { userId.toString() } }

    fun isMuted(nowMs: Long = System.currentTimeMillis()): Boolean = shutupTime > nowMs
}

@Immutable
data class UserProfileTarget(
    val userId: Long,
    val nameHint: String = "",
    val sourceGroupId: Long? = null,
    val roleHint: String? = null,
    val titleHint: String? = null,
)

@Immutable
data class UserProfile(
    val userId: Long,
    val nickname: String = "",
    val remark: String = "",
    val card: String = "",
    val sex: String = "",
    val age: Int = 0,
    val birthday: String = "",
    val area: String = "",
    val signature: String = "",
    val level: String = "",
    val role: String? = null,
    val title: String? = null,
    val joinTime: Long = 0L,
    val lastSentTime: Long = 0L,
    val shutupTime: Long = 0L,
    val online: Boolean? = null,
    val isFriend: Boolean = false,
    val isSelf: Boolean = false,
    val sourceGroupId: Long? = null,
    val sourceGroupName: String? = null,
    val isLoading: Boolean = false,
) {
    val primaryName: String
        get() = remark.ifBlank { card.ifBlank { nickname.ifBlank { userId.toString() } } }

    val normalizedSexLabel: String?
        get() {
            val trimmed = sex.trim()
            return when {
                trimmed.equals("male", ignoreCase = true) -> "男"
                trimmed.equals("female", ignoreCase = true) -> "女"
                else -> null
            }
        }

    val personalDemographicsRow: Pair<String, String>?
        get() {
            val parts = buildList(3) {
                val cleanBirthday = birthday.trim()
                if (cleanBirthday.isNotEmpty()) add("生日" to cleanBirthday)
                if (age > 0) add("年龄" to "${age}岁")
                normalizedSexLabel?.let { add("性别" to it) }
            }
            if (parts.isEmpty()) return null
            val value = parts.joinToString(" · ") { it.second }
            val label = parts.joinToString(" · ") { it.first }
            return value to label
        }

    val cleanArea: String
        get() {
            val trimmed = area.trim()
            return if (
                trimmed.isEmpty() ||
                trimmed.equals("unknown", ignoreCase = true) ||
                trimmed.equals("null", ignoreCase = true)
            ) {
                ""
            } else {
                trimmed
            }
        }

    @Transient
    private var cachedAvatarUrl: String? = null

    @Transient
    private var cachedOriginalAvatarUrl: String? = null

    val avatarUrl: String
        get() = cachedAvatarUrl ?: buildQqAvatarUrl(userId, original = false).also { cachedAvatarUrl = it }

    val originalAvatarUrl: String
        get() = cachedOriginalAvatarUrl ?: buildQqAvatarUrl(userId, original = true).also { cachedOriginalAvatarUrl = it }

    fun isMutedInGroup(nowMs: Long = System.currentTimeMillis()): Boolean = shutupTime > nowMs
}

@Immutable
data class GroupProfile(
    val roomId: Long,
    val groupId: Long,
    val groupName: String = "",
    val remark: String = "",
    val memberCount: Int = 0,
    val maxMemberCount: Int = 0,
    val activeMemberCount: Int = 0,
    val ownerId: Long = 0L,
    val grade: Int = 0,
    val createTime: Long = 0L,
    val shutupTimeWhole: Long = 0L,
    val shutupTimeMe: Long = 0L,
    val isLoading: Boolean = false,
) {
    val primaryName: String
        get() = remark.ifBlank { groupName.ifBlank { groupId.toString() } }

    @Transient
    private var cachedAvatarUrl: String? = null

    @Transient
    private var cachedOriginalAvatarUrl: String? = null

    val avatarUrl: String
        get() = cachedAvatarUrl ?: buildQqAvatarUrl(roomId, original = false).also { cachedAvatarUrl = it }

    val originalAvatarUrl: String
        get() = cachedOriginalAvatarUrl ?: buildQqAvatarUrl(roomId, original = true).also { cachedOriginalAvatarUrl = it }

    fun isWholeMuted(nowMs: Long = System.currentTimeMillis()): Boolean = shutupTimeWhole > nowMs

    fun isSelfMuted(nowMs: Long = System.currentTimeMillis()): Boolean = shutupTimeMe > nowMs
}

enum class SenderBadgeKind {
    OWNER,
    ADMIN,
    TITLE,
    ANONYMOUS,
}

@Immutable
data class SenderBadge(
    val text: String,
    val kind: SenderBadgeKind,
)

private val BADGE_OWNER = SenderBadge(text = "群主", kind = SenderBadgeKind.OWNER)
private val BADGE_ADMIN = SenderBadge(text = "管理员", kind = SenderBadgeKind.ADMIN)
private val BADGE_ANONYMOUS = SenderBadge(text = "匿名", kind = SenderBadgeKind.ANONYMOUS)

private fun equalsTrimmedAsciiIgnoreCase(raw: String, target: String): Boolean {
    var start = 0
    var end = raw.length
    while (start < end && raw[start] <= ' ') start++
    while (end > start && raw[end - 1] <= ' ') end--
    val len = end - start
    if (len != target.length) return false
    for (i in 0 until len) {
        val c = raw[start + i]
        val lower = if (c in 'A'..'Z') (c.code + 32).toChar() else c
        if (lower != target[i]) return false
    }
    return true
}

fun resolveSenderBadge(
    role: String?,
    title: String?,
    hideCustomTitle: Boolean = false,
): SenderBadge? {
    val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanTitle == "匿名") {
        return BADGE_ANONYMOUS
    }
    if (role != null) {
        if (role == "owner" || equalsTrimmedAsciiIgnoreCase(role, "owner")) {
            return if (hideCustomTitle || cleanTitle == null || cleanTitle == "群主") {
                BADGE_OWNER
            } else {
                SenderBadge(text = cleanTitle, kind = SenderBadgeKind.OWNER)
            }
        }
        if (role == "admin" || equalsTrimmedAsciiIgnoreCase(role, "admin")) {
            return if (hideCustomTitle || cleanTitle == null || cleanTitle == "管理员") {
                BADGE_ADMIN
            } else {
                SenderBadge(text = cleanTitle, kind = SenderBadgeKind.ADMIN)
            }
        }
    }
    return if (hideCustomTitle || cleanTitle == null) {
        null
    } else {
        SenderBadge(text = cleanTitle, kind = SenderBadgeKind.TITLE)
    }
}

@Immutable
data class AtMention(
    val userId: Long?,
    val text: String,
    val isAll: Boolean = false,
)

@Immutable
data class FileUploadProgress(
    val roomId: Long,
    val fileName: String,
    val progress: Float,
)

@Immutable
data class BridgeConfig(
    val serverUrl: String = DEFAULT_BRIDGE_URL,
    val privateKey: String = "",
    val extraServerUrls: List<String> = emptyList(),
    val pinnedServerUrl: String = "",
) {
    /** 全部候选 Bridge 地址，排在最前的是主地址。 */
    val serverUrls: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val result = ArrayList<String>(1 + extraServerUrls.size)
        val main = serverUrl.trim()
        if (main.isNotEmpty()) {
            result.add(main)
        }
        for (i in extraServerUrls.indices) {
            if (result.size >= BridgeEndpointPolicy.MAX_ENDPOINTS) break
            val url = extraServerUrls[i].trim()
            if (url.isNotEmpty() && !result.contains(url)) {
                result.add(url)
            }
        }
        if (result.isEmpty()) DEFAULT_SERVER_URLS else result
    }

    /** 是否按延迟自动挑选地址。 */
    val autoSelectEndpoint: Boolean
        get() {
            val pinned = pinnedServerUrl.trim()
            return pinned.isEmpty() || !serverUrls.contains(pinned)
        }

    companion object {
        const val DEFAULT_BRIDGE_URL = "http://127.0.0.1:6789"
        const val PROTOCOL_VERSION = "2.26.10"
        private val DEFAULT_SERVER_URLS: List<String> = listOf(DEFAULT_BRIDGE_URL)
    }
}

@Immutable
data class OnlineAccountInfo(
    val uin: Long,
    val nick: String,
    val online: Boolean = true,
    val bkn: Long = 0L,
    val canSearchEmoticons: Boolean = false,
    val canSetMessageReaction: Boolean = false,
    val sysInfo: String = "",
)

@Immutable
data class SelfProfile(
    val uin: Long,
    val nickname: String,
    val signature: String = "",
)

@Immutable
data class BridgeLoginForm(
    val username: String = "",
    val password: String = "",
    val protocol: Int = 64, // 64 = Android Pad 9.2.0 (免签名 API)
    val autologin: Boolean = true,
    val onlineStatus: Int = 11, // Online
    val storageType: String = "sqlite",
    val mdbConnStr: String = "",
    val useNT: Boolean = true,
    val signAPIAddress: String? = null,
    val signAPIKey: String? = null,
    val forceAlgoT544: Boolean? = null,
    val forceWt: Boolean? = null,
    val apkInfo: String? = null,
    val rdsHost: String? = null,
    val sqlHost: String? = null,
    val sqlUsername: String? = null,
    val sqlPassword: String? = null,
    val sqlDatabase: String? = null,
)

@Immutable
data class SliderCaptchaChallenge(
    val url: String,
)

@Immutable
data class DeviceVerifyChallenge(
    val url: String,
    val deviceJson: String,
)

@Immutable
data class SmsVerifyChallenge(
    val phone: String = "",
    val url: String = "",
) {
    val isNtVerify: Boolean get() = url.contains("&is_nt=1") || url.contains("?is_nt=1")
}

@Immutable
data class SystemRequest(
    val flag: String,
    val requestType: String, // "friend" | "group"
    val subType: String = "", // "add" | "invite" | "single"
    val userId: Long = 0L,
    val nickname: String = "",
    val groupId: Long = 0L,
    val groupName: String = "",
    val source: String = "",
    val comment: String = "",
    val time: Long = 0L,
)

enum class QqOnlineStatus(val code: Int, val label: String) {
    ONLINE(11, "在线"),
    Q_ME(60, "Q我吧"),
    AWAY(31, "离开"),
    BUSY(50, "忙碌"),
    DND(70, "请勿打扰"),
    INVISIBLE(41, "隐身"),
    ;

    companion object {
        fun fromCode(code: Int): QqOnlineStatus = when (code) {
            11 -> ONLINE
            60 -> Q_ME
            31 -> AWAY
            50 -> BUSY
            70 -> DND
            41 -> INVISIBLE
            else -> ONLINE
        }
    }
}

@Immutable
sealed interface BridgeSessionState {
    @Immutable
    data object Disconnected : BridgeSessionState

    @Immutable
    data object Connecting : BridgeSessionState

    @Immutable
    data class Authenticating(val protocolVersion: String) : BridgeSessionState

    @Immutable
    data class NeedSetup(
        val savedForm: BridgeLoginForm = BridgeLoginForm(),
        val qrCodeBase64: String? = null,
        val sliderChallenge: SliderCaptchaChallenge? = null,
        val deviceVerifyChallenge: DeviceVerifyChallenge? = null,
        val smsChallenge: SmsVerifyChallenge? = null,
        val errorMessage: String? = null,
        val isSubmitting: Boolean = false,
        val disableIdLogin: Boolean = false,
    ) : BridgeSessionState

    @Immutable
    data class Connected(
        val account: OnlineAccountInfo,
        val bridgeVersion: String = "",
        val protocolVersion: String = BridgeConfig.PROTOCOL_VERSION,
        val searchCursor: Boolean = false,
        val historyCursor: Boolean = false,
        val commitSha: String = "",
        val shortSha: String = "",
        val branch: String = "",
        val deploymentMode: String = "",
    ) : BridgeSessionState

    @Immutable
    data class AuthFailed(val reason: String) : BridgeSessionState

    @Immutable
    data class Error(val reason: String) : BridgeSessionState
}

@Immutable
sealed interface ConnectionState {
    @Immutable
    data object Idle : ConnectionState

    @Immutable
    data object Testing : ConnectionState

    @Immutable
    data class Reachable(val latencyMs: Long, val detail: String) : ConnectionState

    @Immutable
    data class Unreachable(val error: String) : ConnectionState
}

@Immutable
data class HistorySyncProgress(
    val active: Boolean = false,
    val phase: String = "idle",
    val reason: String = "manual",
    val completedRooms: Int = 0,
    val totalRooms: Int = 0,
    val syncedMessages: Int = 0,
    val updatedRooms: Int = 0,
    val currentRoomId: Long = 0L,
    val currentRoomName: String = "",
    val error: String? = null,
)

@Immutable
data class RoomHistoryFetchProgress(
    val roomId: Long,
    val roomName: String = "",
    val active: Boolean = false,
    val phase: String = "fetching",
    val fetchedCount: Int = 0,
    val scannedCount: Int = 0,
    val pages: Int = 0,
    val error: String? = null,
)

@Immutable
data class HistorySyncAck(
    val ok: Boolean,
    val totalRooms: Int = 0,
    val updatedRooms: Int = 0,
    val syncedMessages: Int = 0,
    val joinedExisting: Boolean = false,
    val stopped: Boolean = false,
    val error: String? = null,
)

@Immutable
data class RoomHistoryFetchAck(
    val ok: Boolean,
    val roomId: Long = 0L,
    val fetchedCount: Int = 0,
    val scannedCount: Int = 0,
    val stopped: Boolean = false,
    val error: String? = null,
)

fun buildQqAvatarUrl(roomOrUserId: Long, original: Boolean = false): String {
    if (roomOrUserId == 0L || roomOrUserId == QQ_FORWARD_MASKED_SENDER_ID) return ""
    val size = if (original) "0" else "140"
    return if (roomOrUserId < 0L) {
        val gid = -roomOrUserId
        "https://p.qlogo.cn/gh/$gid/$gid/$size"
    } else {
        "https://q1.qlogo.cn/g?b=qq&nk=$roomOrUserId&s=$size"
    }
}
