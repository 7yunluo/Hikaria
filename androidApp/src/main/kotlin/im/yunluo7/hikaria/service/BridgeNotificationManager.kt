// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.net.Uri
import android.util.LruCache
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.LocusIdCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import im.yunluo7.hikaria.HikariaApplication
import im.yunluo7.hikaria.MainActivity
import im.yunluo7.hikaria.R
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.BridgeHealthClient
import im.yunluo7.hikaria.data.LEGACY_ACCOUNT_ID
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.SharedHttpClients
import im.yunluo7.hikaria.data.isValidAccountId
import im.yunluo7.hikaria.data.readBoundedBytesOrThrow
import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SystemRequest
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

object BridgeNotificationManager {

    const val CHANNEL_STATUS = "hikaria_bridge_status"
    const val CHANNEL_MESSAGES = "hikaria_messages"
    const val CHANNEL_MENTIONS = "hikaria_mentions"
    const val CHANNEL_SYSTEM = "hikaria_system_requests"

    const val STATUS_NOTIFICATION_ID = 1001
    const val TEST_NOTIFICATION_ID = 1998
    const val SUMMARY_NOTIFICATION_ID = 1999

    private const val ROOM_NOTIF_ID_BASE = 100_000
    private const val SYSTEM_REQ_ID_BASE = 300_000
    private const val SERVER_ALERT_ID_BASE = 400_000
    private const val REPLY_FAILED_ID_BASE = 500_000
    private const val REPLY_ACTION_REQ_BASE = 600_000
    private const val READ_ACTION_REQ_BASE = 700_000
    private const val DELETE_ACTION_REQ_BASE = 800_000
    private const val AVATAR_TARGET_PX = 128
    private const val AVATAR_CACHE_MAX_BYTES = 4 * 1024 * 1024
    private const val MAX_AVATAR_DOWNLOAD_BYTES = 2L * 1024L * 1024L
    private const val AVATAR_LOAD_TIMEOUT_MS = 2_000L
    private const val IMAGE_LOAD_TIMEOUT_MS = 3_000L
    private const val IMAGE_BACKGROUND_TIMEOUT_MS = 12_000L
    private const val MAX_IMAGES_PER_MESSAGE = 3
    private const val MAX_NOTIFICATION_IMAGE_BYTES = 4L * 1024L * 1024L
    private const val MAX_NOTIFICATION_IMAGE_DIM_PX = 1024
    private const val SHORTCUT_PUSH_TTL_MS = 10L * 60_000L
    private const val MAX_CACHED_SHORTCUTS = 64

    const val GROUP_KEY_MESSAGES = "im.yunluo7.hikaria.MESSAGES"
    const val EXTRA_ACCOUNT_ID = "extra_account_id"
    const val EXTRA_ROOM_ID = "extra_room_id"
    const val EXTRA_OPEN_SYSTEM_REQUESTS = "extra_open_system_requests"

    private data class RoomNotificationMeta(
        val title: String,
        val isGroup: Boolean,
        val channelId: String,
        val selfName: String = "我",
        val selfUin: Long = 0L,
    )

    internal data class NotificationMessageContent(
        val summaryText: String,
        val captionText: String,
        val imageFiles: List<MessageFile>,
    )

    private data class ShortcutSignature(
        val title: String,
        val isGroup: Boolean,
        val avatarIdentityHash: Int,
        val participantKeys: List<String>,
    )

    private data class CachedShortcut(
        val shortcut: ShortcutInfoCompat,
        val signature: ShortcutSignature,
        val pushedAtMs: Long,
    )

    private val groupEmoteRegex = Regex("""<[$%&][\u0000-\u01ff]{1,4}>""")
    private val trailingImagePlaceholderRegex = Regex("""(?:\s*\[(?:图片|表情|Image|Sticker)])+$""")
    private val conversationBuffer = NotificationConversationBuffer()
    private val roomMetaById = ConcurrentHashMap<AccountRoomKey, RoomNotificationMeta>()
    private val roomNotifyJobs = ConcurrentHashMap<AccountRoomKey, Job>()
    private val pendingImageJobs = ConcurrentHashMap<String, Job>()
    private val pushedShortcuts = ConcurrentHashMap<AccountRoomKey, CachedShortcut>()
    private val canonicalDirPathCache = ConcurrentHashMap<String, String>()
    private val avatarCache = object : LruCache<String, Bitmap>(AVATAR_CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }
    private val notifyScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var channelsInitialized = false

    @Volatile
    private var summaryNotificationActive = false

    fun evictAvatar(url: String) {
        if (url.isBlank()) return
        synchronized(avatarCache) {
            avatarCache.remove(url)
        }
    }

    fun trimAvatarCache(aggressive: Boolean = false) {
        synchronized(avatarCache) {
            runCatching {
                if (aggressive) {
                    avatarCache.evictAll()
                } else {
                    avatarCache.trimToSize(AVATAR_CACHE_MAX_BYTES / 2)
                }
            }
        }
        if (aggressive) {
            pushedShortcuts.clear()
            canonicalDirPathCache.clear()
            val activeKeys = conversationBuffer.activeKeys()
            roomMetaById.keys.removeIf { it !in activeKeys }
        }
    }

    fun shouldNotifyIncomingMessage(
        room: Room?,
        message: Message,
        prefs: AppPreferencesState,
        isForegroundViewingRoom: Boolean,
        messageMention: MentionType? = null,
        effectivePriority: Int? = null,
        effectiveNotifyMode: RoomNotifyMode? = null,
        isAppForeground: Boolean = false,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    ): Boolean {
        if (!prefs.notificationsEnabled || message.isSelf || message.system || message.deleted || isForegroundViewingRoom) {
            return false
        }
        if (isAppForeground && !prefs.notifyWhenAppForegroundOtherRoom) {
            return false
        }
        val isGroup = room?.isGroup ?: (message.roomId < 0L)
        val defaultPriority = if (isGroup) 2 else 4
        val priority = effectivePriority ?: room?.priority ?: defaultPriority
        val rawMention = messageMention
            ?: if (message.mention != MentionType.NONE) message.mention else (room?.effectiveMention ?: MentionType.NONE)
        val mention = if (isGroup) rawMention else MentionType.NONE
        if (notificationMode == NotificationMode.PRIORITY) {
            return priority >= prefs.notifyPriority.coerceIn(1, 5) ||
                mention == MentionType.ME ||
                (mention == MentionType.ALL && !prefs.disableAtAll)
        }
        val notifyMode = (effectiveNotifyMode
            ?: room?.effectiveNotifyMode
            ?: RoomNotifyMode.fromCode(null, isGroup = isGroup, fallbackPriority = priority))
            .normalizeForRoom(isGroup)
        if (notifyMode == RoomNotifyMode.BLOCK) {
            return false
        }
        if (notifyMode == RoomNotifyMode.NOTIFY) {
            return true
        }
        return when (mention) {
            MentionType.ME -> true
            MentionType.ALL -> !prefs.disableAtAll
            MentionType.NONE -> false
        }
    }

    fun selectChannelId(mention: MentionType, disableAtAll: Boolean): String =
        if (mention == MentionType.ME || (mention == MentionType.ALL && !disableAtAll)) {
            CHANNEL_MENTIONS
        } else {
            CHANNEL_MESSAGES
        }

    fun stripGroupEmotes(groupName: String): String = groupName.replace(groupEmoteRegex, "").trim()

    fun ensureChannels(context: Context) {
        if (channelsInitialized) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        synchronized(this) {
            if (channelsInitialized) return
            val statusChannel = NotificationChannel(
                CHANNEL_STATUS,
                "Bifröst 后台连接",
                NotificationManager.IMPORTANCE_MIN,
            ).apply {
                description = "保持与 Bifröst 的实时 WebSocket 连接"
                setShowBadge(false)
            }
            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                "新消息提醒",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "收到 QQ 好友或群聊新消息时通知"
                setShowBadge(true)
                enableVibration(true)
            }
            val mentionChannel = NotificationChannel(
                CHANNEL_MENTIONS,
                "@ 与强提醒",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "收到 @我 或 @全体成员 时优先提醒"
                setShowBadge(true)
                enableVibration(true)
            }
            val systemChannel = NotificationChannel(
                CHANNEL_SYSTEM,
                "验证与系统通知",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "好友/群验证申请与 Bifröst 状态提示"
                setShowBadge(true)
            }
            manager.createNotificationChannels(listOf(statusChannel, msgChannel, mentionChannel, systemChannel))
            channelsInitialized = true
        }
    }

    fun buildStatusNotification(
        context: Context,
        title: String,
        subtitle: String,
        showReconnectAction: Boolean = false,
    ): Notification {
        ensureChannels(context)
        val pendingIntent = buildMainActivityPendingIntent(context, requestCode = 0)
        return NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(pendingIntent)
            .apply {
                if (showReconnectAction) {
                    val reconnectIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                        action = NotificationActionReceiver.ACTION_RECONNECT
                    }
                    val reconnectPendingIntent = PendingIntent.getBroadcast(
                        context,
                        1002,
                        reconnectIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    addAction(
                        NotificationCompat.Action.Builder(
                            R.drawable.ic_notification,
                            "立即重连",
                            reconnectPendingIntent,
                        ).build(),
                    )
                }
            }
            .build()
    }

    fun notifyIncomingMessage(
        context: Context,
        room: Room?,
        message: Message,
        prefs: AppPreferencesState,
        isForegroundViewingRoom: Boolean,
        messageMention: MentionType? = null,
        effectivePriority: Int? = null,
        effectiveNotifyMode: RoomNotifyMode? = null,
        isAppForeground: Boolean = false,
        selfName: String = "我",
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
        selfUin: Long = 0L,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) {
        if (!shouldNotifyIncomingMessage(
                room = room,
                message = message,
                prefs = prefs,
                isForegroundViewingRoom = isForegroundViewingRoom,
                messageMention = messageMention,
                effectivePriority = effectivePriority,
                effectiveNotifyMode = effectiveNotifyMode,
                isAppForeground = isAppForeground,
                notificationMode = notificationMode,
            )
        ) {
            return
        }
        if (!KeepAliveHelper.hasNotificationPermission(context)) return

        val key = AccountRoomKey(accountId, message.roomId)
        val isGroup = room?.isGroup ?: (message.roomId < 0L)
        val rawTitle = room?.roomName?.takeIf { it.isNotBlank() }
            ?: message.roomName?.takeIf { it.isNotBlank() }
            ?: message.username.ifBlank { if (isGroup) "群聊" else "新消息" }
        val cleanTitle = if (isGroup && prefs.removeGroupEmotes) {
            stripGroupEmotes(rawTitle).ifBlank { rawTitle }
        } else {
            rawTitle
        }
        val rawMention = messageMention
            ?: if (message.mention != MentionType.NONE) message.mention else (room?.effectiveMention ?: MentionType.NONE)
        val mention = if (isGroup) rawMention else MentionType.NONE
        val channelId = selectChannelId(mention, prefs.disableAtAll)
        val msgContent = extractNotificationMessageContent(message, prefs.chatTextDisplayOptions)
        val senderName = if (!isGroup) cleanTitle else message.username.ifBlank { cleanTitle }
        val timestampMs = normalizeTimestamp(message.time)
        val effectiveSelfName = selfName.ifBlank { "我" }

        conversationBuffer.append(
            NotifiedMessageEntry(
                messageId = message.id,
                roomId = message.roomId,
                senderId = message.senderId,
                senderName = senderName,
                text = msgContent.summaryText,
                timestampMs = timestampMs,
                isSelf = message.isSelf,
                captionText = msgContent.captionText,
                accountId = accountId,
            ),
        )
        roomMetaById[key] = RoomNotificationMeta(
            title = cleanTitle,
            isGroup = isGroup,
            channelId = channelId,
            selfName = effectiveSelfName,
            selfUin = selfUin,
        )

        val appCtx = context.applicationContext
        if (msgContent.imageFiles.isNotEmpty() && message.id.isNotBlank()) {
            val imgJobKey = "$accountId:${message.roomId}:${message.id}"
            val imageJob = notifyScope.launch {
                val currentImageJob = coroutineContext[Job]
                try {
                    val attachments = withTimeoutOrNull(IMAGE_BACKGROUND_TIMEOUT_MS) {
                        resolveNotificationImages(
                            context = appCtx,
                            roomId = message.roomId,
                            messageId = message.id,
                            files = msgContent.imageFiles,
                        )
                    }.orEmpty()
                    val updated = attachments.isNotEmpty() &&
                        conversationBuffer.updateMessageImages(accountId, message.roomId, message.id, attachments)
                    if (updated && roomNotifyJobs[key]?.isActive != true) {
                        repostRoomNotificationSilently(appCtx, message.roomId, accountId)
                    }
                } finally {
                    if (currentImageJob != null) {
                        pendingImageJobs.remove(imgJobKey, currentImageJob)
                    }
                }
            }
            pendingImageJobs.put(imgJobKey, imageJob)?.cancel()
        }

        val roomAvatarUrl = buildQqAvatarUrl(message.roomId)
        val senderAvatarUrl = if (isGroup && message.senderId != 0L) {
            buildQqAvatarUrl(message.senderId)
        } else {
            roomAvatarUrl
        }
        val selfAvatarUrl = if (selfUin != 0L) buildQqAvatarUrl(selfUin) else ""
        val newJob = notifyScope.launch {
            val currentPostJob = coroutineContext[Job]
            try {
                val roomAvatarDeferred = async { loadCircularAvatar(appCtx, roomAvatarUrl) }
                val senderAvatarDeferred = async {
                    if (senderAvatarUrl == roomAvatarUrl) roomAvatarDeferred.await()
                    else loadCircularAvatar(appCtx, senderAvatarUrl)
                }
                val selfAvatarDeferred = async {
                    when {
                        selfAvatarUrl.isBlank() -> null
                        selfAvatarUrl == roomAvatarUrl -> roomAvatarDeferred.await()
                        selfAvatarUrl == senderAvatarUrl -> senderAvatarDeferred.await()
                        else -> loadCircularAvatar(appCtx, selfAvatarUrl)
                    }
                }
                val roomAvatar = roomAvatarDeferred.await()
                val senderAvatar = senderAvatarDeferred.await()
                selfAvatarDeferred.await()

                val trackedImageMsgIds = msgContent.imageFiles.takeIf { it.isNotEmpty() }?.let { setOf(message.id) }.orEmpty()
                val activeImageJobs = conversationBuffer.messagesFor(accountId, message.roomId)
                    .mapNotNull { pendingImageJobs["$accountId:${message.roomId}:${it.messageId}"] }
                if (activeImageJobs.isNotEmpty()) {
                    withTimeoutOrNull(IMAGE_LOAD_TIMEOUT_MS) {
                        activeImageJobs.forEach { it.join() }
                    }
                }

                val latestMeta = roomMetaById[key]
                val postedSnapshot = postRoomConversationNotification(
                    context = appCtx,
                    accountId = accountId,
                    roomId = message.roomId,
                    roomTitle = latestMeta?.title ?: cleanTitle,
                    isGroup = latestMeta?.isGroup ?: isGroup,
                    channelId = latestMeta?.channelId ?: channelId,
                    selfName = latestMeta?.selfName ?: effectiveSelfName,
                    selfUin = latestMeta?.selfUin ?: selfUin,
                    roomAvatar = roomAvatar,
                    latestSenderId = message.senderId,
                    latestSenderAvatar = senderAvatar,
                    silent = false,
                )
                if (trackedImageMsgIds.isNotEmpty() || activeImageJobs.isNotEmpty()) {
                    val postedWithoutImages = postedSnapshot
                        .filter { it.images.isEmpty() }
                        .map { it.messageId }
                        .toSet()
                    if (postedWithoutImages.isNotEmpty()) {
                        val currentEntries = conversationBuffer.messagesFor(accountId, message.roomId)
                        if (currentEntries.any { it.messageId in postedWithoutImages && it.images.isNotEmpty() }) {
                            repostRoomNotificationSilently(appCtx, message.roomId, accountId)
                        }
                    }
                }
            } finally {
                if (currentPostJob != null) {
                    roomNotifyJobs.remove(key, currentPostJob)
                }
            }
        }
        roomNotifyJobs.put(key, newJob)?.cancel()
    }

    fun notifyFromBridgeEvent(
        context: Context,
        event: BridgeNotifyEvent,
        room: Room?,
        prefs: AppPreferencesState,
        isForegroundViewingRoom: Boolean,
        isAppForeground: Boolean = false,
        selfName: String = "我",
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
        selfUin: Long = 0L,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) {
        val synthetic = buildSyntheticMessageFromBridgeEvent(event)
        notifyIncomingMessage(
            context = context,
            room = room,
            message = synthetic,
            prefs = prefs,
            isForegroundViewingRoom = isForegroundViewingRoom,
            messageMention = event.mention,
            effectivePriority = event.priority,
            effectiveNotifyMode = event.notifyMode,
            isAppForeground = isAppForeground,
            selfName = selfName,
            notificationMode = notificationMode,
            selfUin = selfUin,
            accountId = accountId,
        )
    }

    fun notifySystemRequest(
        context: Context,
        request: SystemRequest,
        prefs: AppPreferencesState,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) {
        if (!prefs.notificationsEnabled || !prefs.notifySystemRequests) return
        if (!KeepAliveHelper.hasNotificationPermission(context)) return
        ensureChannels(context)

        val title = when (request.requestType) {
            "friend" -> "新的好友申请"
            "group" -> if (request.subType == "invite") "群聊邀请" else "入群申请"
            else -> "新的验证消息"
        }
        val who = request.nickname.ifBlank { request.userId.toString() }
        val detail = buildString {
            append(who)
            if (request.groupName.isNotBlank()) {
                append(" · ").append(request.groupName)
            }
            if (request.comment.isNotBlank()) {
                append("：").append(request.comment)
            }
        }
        val notifId = systemRequestNotificationId("${accountId}:${request.flag}")
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("hikaria://system/$accountId/${Uri.encode(request.flag)}")
            putExtra(EXTRA_ACCOUNT_ID, accountId)
            putExtra(EXTRA_OPEN_SYSTEM_REQUESTS, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SYSTEM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setContentIntent(pendingIntent)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun notifyServerAlert(
        context: Context,
        title: String,
        body: String,
        prefs: AppPreferencesState,
    ) {
        if (!prefs.notificationsEnabled || body.isBlank()) return
        if (!KeepAliveHelper.hasNotificationPermission(context)) return
        ensureChannels(context)

        val alertHash = (title + body).hashCode()
        val notifId = SERVER_ALERT_ID_BASE + (alertHash and 0xFFFF)
        val notification = NotificationCompat.Builder(context, CHANNEL_SYSTEM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title.ifBlank { context.getString(R.string.app_name) })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(buildMainActivityPendingIntent(context, notifId, "hikaria://alert/$alertHash"))
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun notifyInlineReplyFailed(
        context: Context,
        roomId: Long,
        roomName: String?,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) {
        if (!KeepAliveHelper.hasNotificationPermission(context)) return
        ensureChannels(context)

        val notifId = replyFailedNotificationIdForRoom(roomId, accountId)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("hikaria://reply-failed/$accountId/$roomId")
            putExtra(EXTRA_ACCOUNT_ID, accountId)
            putExtra(EXTRA_ROOM_ID, roomId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val label = roomName?.takeIf { it.isNotBlank() } ?: "会话"
        val notification = NotificationCompat.Builder(context, CHANNEL_SYSTEM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("快捷回复发送失败")
            .setContentText("$label：Bifröst 连接不可用，点击打开会话重试")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun sendTestNotification(context: Context): Boolean {
        if (!KeepAliveHelper.hasNotificationPermission(context)) return false
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${context.getString(R.string.app_name)} 测试通知")
            .setContentText("通知权限、通道提醒与快捷跳转工作正常")
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(buildMainActivityPendingIntent(context, TEST_NOTIFICATION_ID))
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun handleRecalledMessage(
        context: Context,
        messageId: String,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) {
        val affectedKeys = conversationBuffer.removeMessageForKeys(messageId, accountId = accountId)
        if (affectedKeys.isEmpty()) return
        val appCtx = context.applicationContext
        for (key in affectedKeys) {
            val roomId = key.roomId
            val targetAccountId = key.accountId.ifBlank { accountId }
            pendingImageJobs.remove("$targetAccountId:$roomId:$messageId")?.cancel()
            val remaining = conversationBuffer.messagesFor(targetAccountId, roomId)
            if (remaining.isEmpty()) {
                roomNotifyJobs.remove(key)?.cancel()
                roomMetaById.remove(key)
                runCatching {
                    NotificationManagerCompat.from(appCtx).cancel(notificationIdForRoom(roomId, targetAccountId))
                }
            } else {
                val meta = roomMetaById[key]
                val title = meta?.title ?: if (roomId < 0L) "群聊 ${kotlin.math.abs(roomId)}" else "QQ $roomId"
                val isGroup = meta?.isGroup ?: (roomId < 0L)
                val channelId = meta?.channelId ?: CHANNEL_MESSAGES
                postRoomConversationNotification(
                    context = appCtx,
                    accountId = targetAccountId,
                    roomId = roomId,
                    roomTitle = title,
                    isGroup = isGroup,
                    channelId = channelId,
                    selfName = meta?.selfName ?: "我",
                    selfUin = meta?.selfUin ?: 0L,
                    roomAvatar = getCachedAvatar(buildQqAvatarUrl(roomId)),
                    latestSenderId = 0L,
                    latestSenderAvatar = null,
                    silent = true,
                )
            }
        }
        updateSummaryNotification(appCtx)
    }

    fun repostRoomNotificationSilently(
        context: Context,
        roomId: Long,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) {
        val appCtx = context.applicationContext
        val key = AccountRoomKey(accountId, roomId)
        val remaining = conversationBuffer.messagesFor(accountId, roomId)
        if (remaining.isEmpty()) {
            runCatching {
                NotificationManagerCompat.from(appCtx).cancel(notificationIdForRoom(roomId, accountId))
            }
            return
        }
        val meta = roomMetaById[key]
        val title = meta?.title ?: if (roomId < 0L) "群聊 ${kotlin.math.abs(roomId)}" else "QQ $roomId"
        val isGroup = meta?.isGroup ?: (roomId < 0L)
        val channelId = meta?.channelId ?: CHANNEL_MESSAGES
        postRoomConversationNotification(
            context = appCtx,
            accountId = accountId,
            roomId = roomId,
            roomTitle = title,
            isGroup = isGroup,
            channelId = channelId,
            selfName = meta?.selfName ?: "我",
            selfUin = meta?.selfUin ?: 0L,
            roomAvatar = getCachedAvatar(buildQqAvatarUrl(roomId)),
            latestSenderId = 0L,
            latestSenderAvatar = null,
            silent = true,
        )
    }

    fun handleNotificationDismissed(
        context: Context,
        roomId: Long,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) {
        val key = AccountRoomKey(accountId, roomId)
        roomNotifyJobs.remove(key)?.cancel()
        cancelPendingImageJobsForRoom(accountId, roomId)
        conversationBuffer.clearRoom(accountId, roomId)
        roomMetaById.remove(key)
        updateSummaryNotification(context.applicationContext)
    }

    fun cancelRoomNotification(
        context: Context,
        roomId: Long,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) {
        val key = AccountRoomKey(accountId, roomId)
        roomNotifyJobs.remove(key)?.cancel()
        cancelPendingImageJobsForRoom(accountId, roomId)
        conversationBuffer.clearRoom(accountId, roomId)
        roomMetaById.remove(key)
        runCatching {
            val nm = NotificationManagerCompat.from(context)
            nm.cancel(notificationIdForRoom(roomId, accountId))
            nm.cancel(replyFailedNotificationIdForRoom(roomId, accountId))
        }
        updateSummaryNotification(context)
    }

    fun cancelAllForAccount(context: Context, accountId: String) {
        val jobsIter = roomNotifyJobs.entries.iterator()
        while (jobsIter.hasNext()) {
            val entry = jobsIter.next()
            if (entry.key.accountId == accountId) {
                entry.value.cancel()
                jobsIter.remove()
            }
        }
        val imgPrefix = "$accountId:"
        val imgIter = pendingImageJobs.entries.iterator()
        while (imgIter.hasNext()) {
            val entry = imgIter.next()
            if (entry.key.startsWith(imgPrefix)) {
                entry.value.cancel()
                imgIter.remove()
            }
        }
        val metaRooms = roomMetaById.keys.filter { it.accountId == accountId }.map { it.roomId }
        roomMetaById.keys.removeIf { it.accountId == accountId }
        pushedShortcuts.keys.removeIf { it.accountId == accountId }
        val clearedRooms = conversationBuffer.clearAccount(accountId) + metaRooms
        runCatching {
            val nm = NotificationManagerCompat.from(context)
            clearedRooms.forEach { rid ->
                nm.cancel(notificationIdForRoom(rid, accountId))
                nm.cancel(replyFailedNotificationIdForRoom(rid, accountId))
            }
        }
        updateSummaryNotification(context)
    }

    private fun cancelPendingImageJobsForRoom(accountId: String, roomId: Long) {
        val prefix = "$accountId:$roomId:"
        val iter = pendingImageJobs.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (entry.key.startsWith(prefix)) {
                entry.value.cancel()
                iter.remove()
            }
        }
    }

    private fun postRoomConversationNotification(
        context: Context,
        accountId: String = LEGACY_ACCOUNT_ID,
        roomId: Long,
        roomTitle: String,
        isGroup: Boolean,
        channelId: String,
        selfName: String,
        selfUin: Long,
        roomAvatar: Bitmap?,
        latestSenderId: Long,
        latestSenderAvatar: Bitmap?,
        silent: Boolean = false,
    ): List<NotifiedMessageEntry> {
        if (!KeepAliveHelper.hasNotificationPermission(context)) return emptyList()
        val entries = conversationBuffer.messagesFor(accountId, roomId)
        if (entries.isEmpty()) return emptyList()
        ensureChannels(context)

        val safeTitle = roomTitle.ifBlank { if (isGroup) "群聊" else "会话" }
        val selfAvatar = if (selfUin != 0L) getCachedAvatar(buildQqAvatarUrl(selfUin)) else null
        val selfPerson = Person.Builder()
            .setName(selfName.ifBlank { "我" })
            .setKey("self")
            .apply {
                if (selfAvatar != null) {
                    setIcon(IconCompat.createWithBitmap(selfAvatar))
                }
            }
            .build()
        val style = NotificationCompat.MessagingStyle(selfPerson)
            .setGroupConversation(isGroup)
        if (isGroup) {
            style.setConversationTitle(safeTitle)
        }

        val participants = LinkedHashMap<String, Person>()
        for (entry in entries) {
            val senderBitmap = when {
                entry.senderId == latestSenderId && latestSenderAvatar != null -> latestSenderAvatar
                entry.senderId != 0L -> getCachedAvatar(buildQqAvatarUrl(entry.senderId))
                !isGroup -> roomAvatar
                else -> null
            }
            val personKey = if (entry.senderId != 0L) entry.senderId.toString() else "room-$roomId"
            val person = Person.Builder()
                .setName(entry.senderName.ifBlank { safeTitle })
                .setKey(personKey)
                .apply {
                    if (senderBitmap != null) {
                        setIcon(IconCompat.createWithBitmap(senderBitmap))
                    }
                }
                .build()
            if (!entry.isSelf) {
                participants[personKey] = person
            }
            if (entry.images.isNotEmpty()) {
                if (entry.captionText.isNotBlank()) {
                    style.addMessage(entry.captionText, entry.timestampMs, person)
                }
                for (img in entry.images) {
                    val imgMessage = NotificationCompat.MessagingStyle.Message(
                        img.fallbackLabel,
                        entry.timestampMs,
                        person,
                    ).setData(img.mimeType, Uri.parse(img.contentUri))
                    style.addMessage(imgMessage)
                }
            } else {
                style.addMessage(entry.text, entry.timestampMs, person)
            }
        }

        val lastEntry = entries.last()
        val fallbackText = if (isGroup && lastEntry.senderName.isNotBlank()) {
            "${lastEntry.senderName}: ${lastEntry.text}"
        } else {
            lastEntry.text
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse(buildRoomShortcutUri(roomId, accountId))
            putExtra(EXTRA_ACCOUNT_ID, accountId)
            putExtra(EXTRA_ROOM_ID, roomId)
        }
        val notifId = notificationIdForRoom(roomId, accountId)
        val roomOffset = notifId - ROOM_NOTIF_ID_BASE
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val peerPerson = Person.Builder()
            .setName(safeTitle)
            .setKey("$accountId:$roomId")
            .apply {
                if (roomAvatar != null) {
                    setIcon(IconCompat.createWithBitmap(roomAvatar))
                }
            }
            .build()
        val shortcut = pushConversationShortcut(
            context = context,
            accountId = accountId,
            roomId = roomId,
            title = safeTitle,
            isGroup = isGroup,
            roomAvatar = roomAvatar,
            peerPerson = peerPerson,
            participants = participants.values.toList(),
            intent = intent,
        )

        val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY_TEXT)
            .setLabel("回复 $safeTitle…")
            .build()
        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_INLINE_REPLY
            data = Uri.parse("hikaria://reply/$accountId/$roomId")
            putExtra(EXTRA_ACCOUNT_ID, accountId)
            putExtra(EXTRA_ROOM_ID, roomId)
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            REPLY_ACTION_REQ_BASE + roomOffset,
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val readIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_READ
            data = Uri.parse("hikaria://read/$accountId/$roomId")
            putExtra(EXTRA_ACCOUNT_ID, accountId)
            putExtra(EXTRA_ROOM_ID, roomId)
        }
        val readPendingIntent = PendingIntent.getBroadcast(
            context,
            READ_ACTION_REQ_BASE + roomOffset,
            readIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismissIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_DISMISSED
            data = Uri.parse("hikaria://dismiss/$accountId/$roomId")
            putExtra(EXTRA_ACCOUNT_ID, accountId)
            putExtra(EXTRA_ROOM_ID, roomId)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            DELETE_ACTION_REQ_BASE + roomOffset,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(safeTitle)
            .setContentText(fallbackText)
            .setStyle(style)
            .setWhen(lastEntry.timestampMs)
            .setShowWhen(true)
            .setNumber(entries.size)
            .apply {
                if (shortcut != null) {
                    setShortcutInfo(shortcut)
                    // 关联 Conversation Shortcut 后折叠态左侧已显示会话/群头像，清空 largeIcon 避免右侧重复头像或遮挡图片缩略图
                    setLargeIcon(null as Bitmap?)
                } else if (roomAvatar != null) {
                    setLargeIcon(roomAvatar)
                }
                if (silent) {
                    setSilent(true)
                    setOnlyAlertOnce(true)
                }
            }
            .setGroup(GROUP_KEY_MESSAGES)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setDeleteIntent(dismissPendingIntent)
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_notification,
                    "回复",
                    replyPendingIntent,
                )
                    .addRemoteInput(remoteInput)
                    .setAllowGeneratedReplies(true)
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                    .setShowsUserInterface(false)
                    .build(),
            )
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_notification,
                    "标为已读",
                    readPendingIntent,
                )
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
                    .setShowsUserInterface(false)
                    .build(),
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
        updateSummaryNotification(context)
        return entries
    }

    private fun pushConversationShortcut(
        context: Context,
        accountId: String = LEGACY_ACCOUNT_ID,
        roomId: Long,
        title: String,
        isGroup: Boolean,
        roomAvatar: Bitmap?,
        peerPerson: Person,
        participants: List<Person>,
        intent: Intent,
    ): ShortcutInfoCompat? = runCatching {
        val key = AccountRoomKey(accountId, roomId)
        val participantKeys = if (isGroup && participants.isNotEmpty()) {
            participants.map { it.key.orEmpty() }
        } else {
            emptyList()
        }
        val signature = ShortcutSignature(
            title = title,
            isGroup = isGroup,
            avatarIdentityHash = if (roomAvatar != null) System.identityHashCode(roomAvatar) else 0,
            participantKeys = participantKeys,
        )
        val nowMs = System.currentTimeMillis()
        val cached = pushedShortcuts[key]
        if (cached != null &&
            cached.signature == signature &&
            nowMs - cached.pushedAtMs < SHORTCUT_PUSH_TTL_MS
        ) {
            return@runCatching cached.shortcut
        }
        val shortcutId = conversationShortcutId(roomId, accountId)
        val shortcutIntent = Intent(intent).apply {
            if (action == null) action = Intent.ACTION_VIEW
        }
        val shortcutIcon = roomAvatar?.let { IconCompat.createWithBitmap(it) }
            ?: IconCompat.createWithResource(context, R.mipmap.ic_launcher_round)
        val builder = ShortcutInfoCompat.Builder(context, shortcutId)
            .setLongLived(true)
            .setShortLabel(title)
            .setLongLabel(title)
            .setIntent(shortcutIntent)
            .setIcon(shortcutIcon)
            .setLocusId(LocusIdCompat(shortcutId))
        if (isGroup && participants.isNotEmpty()) {
            builder.setPersons(participants.toTypedArray())
        } else {
            builder.setPerson(peerPerson)
        }
        val shortcut = builder.build()
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        if (pushedShortcuts.size >= MAX_CACHED_SHORTCUTS) {
            val oldestKey = pushedShortcuts.entries.minByOrNull { it.value.pushedAtMs }?.key
            if (oldestKey != null) pushedShortcuts.remove(oldestKey)
        }
        pushedShortcuts[key] = CachedShortcut(shortcut, signature, nowMs)
        shortcut
    }.getOrNull()

    private fun updateSummaryNotification(context: Context) {
        val activeKeys = conversationBuffer.activeKeys()
        if (activeKeys.size < 2) {
            if (summaryNotificationActive) {
                summaryNotificationActive = false
                runCatching { NotificationManagerCompat.from(context).cancel(SUMMARY_NOTIFICATION_ID) }
            }
            return
        }
        if (!KeepAliveHelper.hasNotificationPermission(context)) return

        val nm = NotificationManagerCompat.from(context)
        val inbox = NotificationCompat.InboxStyle()
        var totalMessages = 0
        var activeRooms = 0
        for (key in activeKeys) {
            val rid = key.roomId
            val msgs = conversationBuffer.messagesFor(key.accountId, rid)
            if (msgs.isEmpty()) continue
            activeRooms++
            totalMessages += msgs.size
            val meta = roomMetaById[key]
            val title = meta?.title ?: if (rid < 0L) "群聊 ${kotlin.math.abs(rid)}" else "QQ $rid"
            val last = msgs.last()
            val snippet = if (rid < 0L && last.senderName.isNotBlank()) {
                "${last.senderName}: ${last.text}"
            } else {
                last.text
            }
            inbox.addLine("$title: $snippet")
        }
        if (activeRooms < 2 || totalMessages == 0) {
            if (summaryNotificationActive) {
                summaryNotificationActive = false
                runCatching { nm.cancel(SUMMARY_NOTIFICATION_ID) }
            }
            return
        }

        val summaryLine = "$activeRooms 个会话 · $totalMessages 条新消息"
        inbox.setSummaryText(summaryLine)
        val summaryNotification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(summaryLine)
            .setStyle(inbox)
            .setGroup(GROUP_KEY_MESSAGES)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(buildMainActivityPendingIntent(context, SUMMARY_NOTIFICATION_ID))
            .build()
        runCatching {
            nm.notify(SUMMARY_NOTIFICATION_ID, summaryNotification)
            summaryNotificationActive = true
        }
    }

    private fun buildMainActivityPendingIntent(
        context: Context,
        requestCode: Int,
        dataUri: String? = null,
    ): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!dataUri.isNullOrBlank()) {
                data = Uri.parse(dataUri)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun getCachedAvatar(url: String): Bitmap? {
        if (url.isBlank()) return null
        return synchronized(avatarCache) { avatarCache.get(url) }
    }

    private suspend fun loadCircularAvatar(context: Context, url: String): Bitmap? {
        if (url.isBlank()) return null
        getCachedAvatar(url)?.let { return it }
        val app = context.applicationContext as? HikariaApplication
        return withTimeoutOrNull(AVATAR_LOAD_TIMEOUT_MS) {
            runCatching {
                val circular = if (app != null && !app.isImageLoaderCreated) {
                    // Avoid cold-booting Coil's ImageLoader + MemoryCache in headless FGS mode.
                    loadCircularAvatarHeadless(url)
                } else {
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .size(AVATAR_TARGET_PX, AVATAR_TARGET_PX)
                        .precision(Precision.EXACT)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .allowHardware(false)
                        .build()
                    val result = context.imageLoader.execute(request)
                    val raw = (result as? SuccessResult)?.image?.toBitmap() ?: return@runCatching null
                    toCircularBitmap(raw, AVATAR_TARGET_PX)
                } ?: return@runCatching null
                synchronized(avatarCache) { avatarCache.put(url, circular) }
                circular
            }.getOrNull()
        }
    }

    private suspend fun loadCircularAvatarHeadless(url: String): Bitmap? = withContext(Dispatchers.IO) {
        val client = if (BridgeHealthClient.isLocalAddress(url)) {
            SharedHttpClients.localMediaClient
        } else {
            SharedHttpClients.mediaClient
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", MediaCacheManager.BROWSER_USER_AGENT)
            .get()
        QqImageUrlPolicy.resolveImageReferer(url)?.let { referer ->
            reqBuilder.header("Referer", referer)
        }
        val bytes = client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val body = resp.body ?: return@withContext null
            readBoundedBytesOrThrow(
                input = body.byteStream(),
                maxBytes = MAX_AVATAR_DOWNLOAD_BYTES,
                tooLargeMessage = "通知头像超出大小限制",
                expectedBytes = body.contentLength(),
            )
        }
        if (bytes.isEmpty()) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return@withContext null
        var sampleSize = 1
        val minSide = minOf(rawW, rawH)
        while (minSide / (sampleSize * 2) >= AVATAR_TARGET_PX) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        ) ?: return@withContext null
        try {
            toCircularBitmap(decoded, AVATAR_TARGET_PX)
        } finally {
            decoded.recycle()
        }
    }

    private suspend fun resolveNotificationImages(
        context: Context,
        roomId: Long,
        messageId: String,
        files: List<MessageFile>,
    ): List<NotifiedImageAttachment> {
        val mediaCache = (context.applicationContext as? HikariaApplication)?.mediaCacheManager ?: return emptyList()
        return coroutineScope {
            files.take(MAX_IMAGES_PER_MESSAGE)
                .map { file ->
                    async {
                        resolveSingleNotificationImage(
                            context = context,
                            mediaCache = mediaCache,
                            roomId = roomId,
                            messageId = messageId,
                            file = file,
                        )
                    }
                }
                .awaitAll()
                .filterNotNull()
        }
    }

    private suspend fun resolveSingleNotificationImage(
        context: Context,
        mediaCache: MediaCacheManager,
        roomId: Long,
        messageId: String,
        file: MessageFile,
    ): NotifiedImageAttachment? {
        val url = file.url.trim()
        if (url.isBlank()) return null
        val cacheKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        val localFile = when {
            url.startsWith("file://", ignoreCase = true) -> {
                Uri.parse(url).path?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
            }
            MediaCacheManager.isInlineDataUri(url) -> {
                mediaCache.materializeInlineDataUri(
                    cacheKey = cacheKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = MediaCacheKey.categoryForFile(file),
                    dataUri = url,
                    suggestedName = file.name,
                    fallbackMimeType = file.type.ifBlank { "image/jpeg" },
                )
            }
            else -> {
                mediaCache.getCachedThumbnailFile(cacheKey, url, touchAccess = true)
                    ?: mediaCache.getCachedOriginalFile(cacheKey, url, touchAccess = true)
                    ?: mediaCache.downloadAndCache(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = messageId,
                        category = MediaCacheKey.categoryForFile(file),
                        url = url,
                        suggestedName = file.name,
                        mimeType = file.type,
                        preferThumbnail = true,
                    ).getOrNull()
            }
        } ?: return null

        if (!localFile.isFile || localFile.length() <= 0L) return null
        val head = ByteArray(32)
        val readLen = runCatching {
            localFile.inputStream().use { it.read(head) }
        }.getOrDefault(0)
        if (MediaCacheManager.isLikelyInvalidImageBytes(head, readLen)) {
            return null
        }

        var mimeType = sniffImageMimeType(head, readLen, file.type)
        var shareableFile = localFile
        if (mimeType != "image/gif" && localFile.length() > MAX_NOTIFICATION_IMAGE_BYTES) {
            val scaledBytes = downscaleImageToJpegBytes(localFile, MAX_NOTIFICATION_IMAGE_DIM_PX)
            if (scaledBytes != null) {
                val cachedScaled = mediaCache.putBytes(
                    cacheKey = "notif_img:$cacheKey",
                    roomId = roomId,
                    messageId = messageId,
                    category = MediaCacheCategory.OTHER,
                    bytes = scaledBytes,
                    suggestedName = "preview.jpg",
                    mimeType = "image/jpeg",
                )
                if (cachedScaled != null) {
                    shareableFile = cachedScaled
                    mimeType = "image/jpeg"
                }
            }
        }
        if (!isFileUnderDir(shareableFile, mediaCache.mediaRootDir)) {
            shareableFile = mediaCache.putFile(
                cacheKey = "notif_img:$cacheKey",
                roomId = roomId,
                messageId = messageId,
                category = MediaCacheCategory.OTHER,
                sourceFile = shareableFile,
                suggestedName = file.name,
                mimeType = mimeType,
                sourceUrl = url,
            ) ?: return null
        }

        val contentUri = runCatching { mediaCache.getFileProviderUri(shareableFile) }.getOrNull() ?: return null
        // SystemUI 跨进程渲染通知图片缩略图时需要读取权限
        runCatching {
            context.grantUriPermission("com.android.systemui", contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val fallbackLabel = MessageFormatter.formatImageFilePreview(file)
        return NotifiedImageAttachment(
            contentUri = contentUri.toString(),
            mimeType = mimeType,
            fallbackLabel = fallbackLabel,
        )
    }

    private fun isFileUnderDir(file: File, dir: File): Boolean = runCatching {
        val dirPath = canonicalDirPathCache.computeIfAbsent(dir.path) {
            val canonical = dir.canonicalFile.path
            if (canonical.endsWith(File.separator)) canonical else "$canonical${File.separator}"
        }
        val filePath = file.canonicalFile.path
        filePath.startsWith(dirPath)
    }.getOrDefault(false)

    private fun downscaleImageToJpegBytes(file: File, maxDimPx: Int): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return@runCatching null

        var sampleSize = 1
        val maxSide = maxOf(rawW, rawH)
        while (maxSide / (sampleSize * 2) >= maxDimPx) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@runCatching null
        val finalBitmap = if (maxOf(decoded.width, decoded.height) > maxDimPx) {
            val scale = maxDimPx.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        try {
            ByteArrayOutputStream().use { out ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)) return@runCatching null
                out.toByteArray()
            }
        } finally {
            finalBitmap.recycle()
        }
    }.getOrNull()

    private fun toCircularBitmap(source: Bitmap, targetSize: Int = AVATAR_TARGET_PX): Bitmap {
        val cropSize = minOf(source.width, source.height).coerceAtLeast(1)
        val outSize = minOf(cropSize, targetSize).coerceAtLeast(1)
        val output = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val radius = outSize / 2f
        canvas.drawCircle(radius, radius, radius, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val left = (source.width - cropSize) / 2
        val top = (source.height - cropSize) / 2
        val srcRect = Rect(left, top, left + cropSize, top + cropSize)
        val dstRect = Rect(0, 0, outSize, outSize)
        canvas.drawBitmap(source, srcRect, dstRect, paint)
        return output
    }

    private fun normalizeTimestamp(rawTime: Long): Long = when {
        rawTime <= 0L -> System.currentTimeMillis()
        rawTime < 10_000_000_000L -> rawTime * 1000L
        else -> rawTime
    }

    internal fun buildNotificationBody(
        message: Message,
        textOptions: im.yunluo7.hikaria.protocol.ChatTextDisplayOptions = im.yunluo7.hikaria.protocol.ChatTextDisplayOptions(),
    ): String = extractNotificationMessageContent(message, textOptions).summaryText

    internal fun conversationShortcutId(roomId: Long, accountId: String = LEGACY_ACCOUNT_ID): String {
        val base = if (roomId < 0L) "group_${-roomId}" else "private_$roomId"
        return if (accountId == LEGACY_ACCOUNT_ID) base else "${accountId}_$base"
    }

    internal fun buildRoomShortcutUri(roomId: Long, accountId: String = LEGACY_ACCOUNT_ID): String =
        "hikaria://account/$accountId/room/$roomId"

    internal fun parseShortcutUri(uriString: String?): Pair<String?, Long>? {
        val raw = uriString?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val clean = raw.substringBefore('?').substringBefore('#')
        val accountPrefix = "hikaria://account/"
        if (clean.startsWith(accountPrefix)) {
            val rest = clean.substring(accountPrefix.length)
            val segments = rest.split('/')
            if (segments.size >= 3 && segments[1] == "room") {
                val accountId = segments[0].trim()
                val roomId = segments[2].trim().toLongOrNull()?.takeIf { it != 0L } ?: return null
                if (!isValidAccountId(accountId)) return null
                return accountId to roomId
            }
            return null
        }
        val legacyPrefix = "hikaria://room/"
        if (!clean.startsWith(legacyPrefix)) return null
        val idPart = clean.substring(legacyPrefix.length)
            .substringBefore('/')
            .trim()
        val roomId = idPart.toLongOrNull()?.takeIf { it != 0L } ?: return null
        return null to roomId
    }

    internal fun parseRoomIdFromShortcutUri(uriString: String?): Long? =
        parseShortcutUri(uriString)?.second

    internal fun extractNotificationMessageContent(
        message: Message,
        textOptions: im.yunluo7.hikaria.protocol.ChatTextDisplayOptions = im.yunluo7.hikaria.protocol.ChatTextDisplayOptions(),
    ): NotificationMessageContent {
        val plainText = im.yunluo7.hikaria.protocol.MessageTextPostProcessor.processPlainPreviewText(
            MessageFormatter.toPlainPreviewText(
                message.content,
                message.code,
                isMarkdown = message.isMarkdown,
            ),
            textOptions,
        ).trim()
        val richCard = MessageFormatter.parseRichCard(message.content, message.code)
        val filteredFiles = MessageFormatter.filterRedundantCardFiles(message.files, richCard)
        val imageFiles = filteredFiles
            .filter { it.isImage && it.url.isNotBlank() }
            .take(MAX_IMAGES_PER_MESSAGE)

        if (imageFiles.isNotEmpty()) {
            val imageTag = MessageFormatter.formatImageFilesPreview(imageFiles)
            val imageCountTag = if (imageFiles.size > 1) "$imageTag ×${imageFiles.size}" else imageTag
            val cleanCaption = trailingImagePlaceholderRegex.replace(plainText, "").trim()
            return if (cleanCaption.isNotEmpty()) {
                NotificationMessageContent(
                    summaryText = "$cleanCaption $imageCountTag",
                    captionText = cleanCaption,
                    imageFiles = imageFiles,
                )
            } else {
                NotificationMessageContent(
                    summaryText = imageCountTag,
                    captionText = "",
                    imageFiles = imageFiles,
                )
            }
        }

        val summary = if (plainText.isNotBlank()) {
            plainText
        } else {
            val firstFile = filteredFiles.firstOrNull()
            when {
                firstFile == null -> "[新消息]"
                firstFile.isImage -> MessageFormatter.formatImageFilePreview(firstFile)
                firstFile.isAudio -> "[语音]"
                firstFile.isVideo -> "[视频]"
                else -> "[文件] ${firstFile.name.orEmpty()}".trim()
            }
        }
        return NotificationMessageContent(
            summaryText = summary,
            captionText = "",
            imageFiles = emptyList(),
        )
    }

    internal fun sniffImageMimeType(
        header: ByteArray,
        length: Int,
        fallbackMimeType: String = "",
    ): String {
        val n = length.coerceAtMost(header.size)
        if (n >= 3 && header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }
        if (n >= 4 &&
            header[0] == 0x89.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte()
        ) {
            return "image/png"
        }
        if (n >= 4 &&
            header[0] == 'G'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == '8'.code.toByte()
        ) {
            return "image/gif"
        }
        if (n >= 12 &&
            header[0] == 'R'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() &&
            header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() &&
            header[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        if (n >= 2 && header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) {
            return "image/bmp"
        }
        if (n >= 12 &&
            header[4] == 'f'.code.toByte() &&
            header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() &&
            header[7] == 'p'.code.toByte()
        ) {
            val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase(Locale.US)
            when (brand) {
                "avif", "avis" -> return "image/avif"
                "heic", "heix", "mif1", "msf1" -> return "image/heif"
            }
        }
        val cleanFallback = fallbackMimeType.substringBefore(';').trim().lowercase(Locale.US)
        if (cleanFallback.startsWith("image/") && cleanFallback != "image/*") {
            return cleanFallback
        }
        return "image/jpeg"
    }

    internal fun buildSyntheticMessageFromBridgeEvent(
        event: BridgeNotifyEvent,
        nowMs: Long = System.currentTimeMillis(),
    ): Message {
        val isGroup = event.roomId < 0L
        val sepIdx = if (isGroup) event.body.indexOf(": ") else -1
        val senderName = if (sepIdx > 0) event.body.substring(0, sepIdx) else event.title
        val content = if (sepIdx > 0) event.body.substring(sepIdx + 2) else event.body
        val files = event.imageUrl
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { listOf(MessageFile(type = "image/jpeg", url = it)) }
            .orEmpty()
        return Message(
            id = "notify-${event.roomId}-$nowMs",
            roomId = event.roomId,
            senderId = 0L,
            username = senderName,
            content = content,
            timestamp = "",
            time = nowMs,
            isSelf = event.isSelfMsg,
            files = files,
            mention = event.mention,
            roomName = event.title,
        )
    }

    private fun buildNotificationBody(message: Message): String =
        extractNotificationMessageContent(message).summaryText

    internal fun notificationIdForRoom(roomId: Long, accountId: String = LEGACY_ACCOUNT_ID): Int {
        val baseMixed = ((roomId * -0x61C8864680B583EBL) xor (roomId ushr 32))
        val mixed = if (accountId == LEGACY_ACCOUNT_ID) {
            baseMixed.toInt()
        } else {
            (baseMixed xor (accountId.hashCode().toLong() * 0x517cc1b727220a95L)).toInt()
        }
        return ROOM_NOTIF_ID_BASE + (mixed and 0xFFFF)
    }

    internal fun systemRequestNotificationId(flag: String): Int =
        SYSTEM_REQ_ID_BASE + (flag.hashCode() and 0xFFFF)

    internal fun serverAlertNotificationId(title: String, body: String): Int =
        SERVER_ALERT_ID_BASE + ((title + body).hashCode() and 0xFFFF)

    internal fun replyFailedNotificationIdForRoom(
        roomId: Long,
        accountId: String = LEGACY_ACCOUNT_ID,
    ): Int = REPLY_FAILED_ID_BASE + (notificationIdForRoom(roomId, accountId) - ROOM_NOTIF_ID_BASE)
}
