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
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.LruCache
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import im.yunluo7.hikaria.MainActivity
import im.yunluo7.hikaria.R
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SystemRequest
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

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

    const val GROUP_KEY_MESSAGES = "im.yunluo7.hikaria.MESSAGES"
    const val EXTRA_ROOM_ID = "extra_room_id"
    const val EXTRA_OPEN_SYSTEM_REQUESTS = "extra_open_system_requests"

    private data class RoomNotificationMeta(
        val title: String,
        val isGroup: Boolean,
        val channelId: String,
    )

    private val groupEmoteRegex = Regex("""<[$%&][\u0000-\u01ff]{1,4}>""")
    private val conversationBuffer = NotificationConversationBuffer()
    private val roomMetaById = ConcurrentHashMap<Long, RoomNotificationMeta>()
    private val roomNotifyJobs = ConcurrentHashMap<Long, Job>()
    private val avatarCache = object : LruCache<String, Bitmap>(AVATAR_CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }
    private val notifyScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var channelsInitialized = false

    fun evictAvatar(url: String) {
        if (url.isBlank()) return
        synchronized(avatarCache) {
            avatarCache.remove(url)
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
                "Bridge 后台连接",
                NotificationManager.IMPORTANCE_MIN,
            ).apply {
                description = "保持与 Bridge 的实时 WebSocket 连接"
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
                description = "好友/群验证申请与 Bridge 状态提示"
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
        val preview = buildNotificationBody(message, prefs.chatTextDisplayOptions)
        val senderName = if (!isGroup) cleanTitle else message.username.ifBlank { cleanTitle }
        val timestampMs = normalizeTimestamp(message.time)

        conversationBuffer.append(
            NotifiedMessageEntry(
                messageId = message.id,
                roomId = message.roomId,
                senderId = message.senderId,
                senderName = senderName,
                text = preview,
                timestampMs = timestampMs,
                isSelf = message.isSelf,
            ),
        )
        roomMetaById[message.roomId] = RoomNotificationMeta(
            title = cleanTitle,
            isGroup = isGroup,
            channelId = channelId,
        )

        val appCtx = context.applicationContext
        val roomAvatarUrl = buildQqAvatarUrl(message.roomId)
        val senderAvatarUrl = if (isGroup && message.senderId != 0L) {
            buildQqAvatarUrl(message.senderId)
        } else {
            roomAvatarUrl
        }
        val newJob = notifyScope.launch {
            val roomAvatarDeferred = async { loadCircularAvatar(appCtx, roomAvatarUrl) }
            val senderAvatarDeferred = async {
                if (senderAvatarUrl == roomAvatarUrl) roomAvatarDeferred.await()
                else loadCircularAvatar(appCtx, senderAvatarUrl)
            }
            val roomAvatar = roomAvatarDeferred.await()
            val senderAvatar = senderAvatarDeferred.await()
            val latestMeta = roomMetaById[message.roomId]
            postRoomConversationNotification(
                context = appCtx,
                roomId = message.roomId,
                roomTitle = latestMeta?.title ?: cleanTitle,
                isGroup = latestMeta?.isGroup ?: isGroup,
                channelId = latestMeta?.channelId ?: channelId,
                selfName = selfName,
                roomAvatar = roomAvatar,
                latestSenderId = message.senderId,
                latestSenderAvatar = senderAvatar,
                silent = false,
            )
        }
        roomNotifyJobs.put(message.roomId, newJob)?.cancel()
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
    ) {
        val isGroup = event.roomId < 0L
        val sepIdx = if (isGroup) event.body.indexOf(": ") else -1
        val senderName = if (sepIdx > 0) event.body.substring(0, sepIdx) else event.title
        val content = if (sepIdx > 0) event.body.substring(sepIdx + 2) else event.body
        val synthetic = Message(
            id = "notify-${event.roomId}-${System.currentTimeMillis()}",
            roomId = event.roomId,
            senderId = 0L,
            username = senderName,
            content = content,
            timestamp = "",
            time = System.currentTimeMillis(),
            isSelf = event.isSelfMsg,
            mention = if (isGroup) event.mention else MentionType.NONE,
            roomName = event.title,
        )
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
        )
    }

    fun notifySystemRequest(
        context: Context,
        request: SystemRequest,
        prefs: AppPreferencesState,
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
        val notifId = SYSTEM_REQ_ID_BASE + (request.flag.hashCode() and 0xFFFF)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("hikaria://system/${Uri.encode(request.flag)}")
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

    fun notifyInlineReplyFailed(context: Context, roomId: Long, roomName: String?) {
        if (!KeepAliveHelper.hasNotificationPermission(context)) return
        ensureChannels(context)

        val notifId = replyFailedNotificationIdForRoom(roomId)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("hikaria://reply-failed/$roomId")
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
            .setContentText("$label：Bridge 连接不可用，点击打开会话重试")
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

    fun handleRecalledMessage(context: Context, messageId: String) {
        val affectedRooms = conversationBuffer.removeMessage(messageId)
        if (affectedRooms.isEmpty()) return
        val appCtx = context.applicationContext
        for (roomId in affectedRooms) {
            val remaining = conversationBuffer.messagesFor(roomId)
            if (remaining.isEmpty()) {
                roomNotifyJobs.remove(roomId)?.cancel()
                roomMetaById.remove(roomId)
                runCatching {
                    NotificationManagerCompat.from(appCtx).cancel(notificationIdForRoom(roomId))
                }
            } else {
                val meta = roomMetaById[roomId]
                val title = meta?.title ?: if (roomId < 0L) "群聊 ${kotlin.math.abs(roomId)}" else "QQ $roomId"
                val isGroup = meta?.isGroup ?: (roomId < 0L)
                val channelId = meta?.channelId ?: CHANNEL_MESSAGES
                postRoomConversationNotification(
                    context = appCtx,
                    roomId = roomId,
                    roomTitle = title,
                    isGroup = isGroup,
                    channelId = channelId,
                    selfName = "我",
                    roomAvatar = getCachedAvatar(buildQqAvatarUrl(roomId)),
                    latestSenderId = 0L,
                    latestSenderAvatar = null,
                    silent = true,
                )
            }
        }
        updateSummaryNotification(appCtx)
    }

    fun repostRoomNotificationSilently(context: Context, roomId: Long) {
        val appCtx = context.applicationContext
        val remaining = conversationBuffer.messagesFor(roomId)
        if (remaining.isEmpty()) {
            runCatching {
                NotificationManagerCompat.from(appCtx).cancel(notificationIdForRoom(roomId))
            }
            return
        }
        val meta = roomMetaById[roomId]
        val title = meta?.title ?: if (roomId < 0L) "群聊 ${kotlin.math.abs(roomId)}" else "QQ $roomId"
        val isGroup = meta?.isGroup ?: (roomId < 0L)
        val channelId = meta?.channelId ?: CHANNEL_MESSAGES
        postRoomConversationNotification(
            context = appCtx,
            roomId = roomId,
            roomTitle = title,
            isGroup = isGroup,
            channelId = channelId,
            selfName = "我",
            roomAvatar = getCachedAvatar(buildQqAvatarUrl(roomId)),
            latestSenderId = 0L,
            latestSenderAvatar = null,
            silent = true,
        )
    }

    fun handleNotificationDismissed(context: Context, roomId: Long) {
        roomNotifyJobs.remove(roomId)?.cancel()
        conversationBuffer.clearRoom(roomId)
        roomMetaById.remove(roomId)
        updateSummaryNotification(context.applicationContext)
    }

    fun cancelRoomNotification(context: Context, roomId: Long) {
        roomNotifyJobs.remove(roomId)?.cancel()
        conversationBuffer.clearRoom(roomId)
        roomMetaById.remove(roomId)
        runCatching {
            val nm = NotificationManagerCompat.from(context)
            nm.cancel(notificationIdForRoom(roomId))
            nm.cancel(replyFailedNotificationIdForRoom(roomId))
        }
        updateSummaryNotification(context)
    }

    private fun postRoomConversationNotification(
        context: Context,
        roomId: Long,
        roomTitle: String,
        isGroup: Boolean,
        channelId: String,
        selfName: String,
        roomAvatar: Bitmap?,
        latestSenderId: Long,
        latestSenderAvatar: Bitmap?,
        silent: Boolean = false,
    ) {
        if (!KeepAliveHelper.hasNotificationPermission(context)) return
        val entries = conversationBuffer.messagesFor(roomId)
        if (entries.isEmpty()) return
        ensureChannels(context)

        val selfPerson = Person.Builder()
            .setName(selfName.ifBlank { "我" })
            .setKey("self")
            .build()
        val style = NotificationCompat.MessagingStyle(selfPerson)
            .setGroupConversation(isGroup)
        if (isGroup) {
            style.setConversationTitle(roomTitle)
        }
        for (entry in entries) {
            val senderBitmap = when {
                entry.senderId == latestSenderId && latestSenderAvatar != null -> latestSenderAvatar
                entry.senderId != 0L -> getCachedAvatar(buildQqAvatarUrl(entry.senderId))
                !isGroup -> roomAvatar
                else -> null
            }
            val person = Person.Builder()
                .setName(entry.senderName.ifBlank { roomTitle })
                .setKey(if (entry.senderId != 0L) entry.senderId.toString() else "room-$roomId")
                .apply {
                    if (senderBitmap != null) {
                        setIcon(IconCompat.createWithBitmap(senderBitmap))
                    }
                }
                .build()
            style.addMessage(entry.text, entry.timestampMs, person)
        }

        val lastEntry = entries.last()
        val fallbackText = if (isGroup && lastEntry.senderName.isNotBlank()) {
            "${lastEntry.senderName}: ${lastEntry.text}"
        } else {
            lastEntry.text
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("hikaria://room/$roomId")
            putExtra(EXTRA_ROOM_ID, roomId)
        }
        val notifId = notificationIdForRoom(roomId)
        val roomOffset = notifId - ROOM_NOTIF_ID_BASE
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY_TEXT)
            .setLabel("回复 $roomTitle…")
            .build()
        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_INLINE_REPLY
            data = Uri.parse("hikaria://reply/$roomId")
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
            data = Uri.parse("hikaria://read/$roomId")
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
            data = Uri.parse("hikaria://dismiss/$roomId")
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
            .setContentTitle(roomTitle)
            .setContentText(fallbackText)
            .setStyle(style)
            .apply {
                if (roomAvatar != null) {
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
                    .build(),
            )
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_notification,
                    "标为已读",
                    readPendingIntent,
                ).build(),
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
        updateSummaryNotification(context)
    }

    private fun updateSummaryNotification(context: Context) {
        val activeIds = conversationBuffer.activeRoomIds()
        val nm = NotificationManagerCompat.from(context)
        if (activeIds.size < 2) {
            runCatching { nm.cancel(SUMMARY_NOTIFICATION_ID) }
            return
        }
        if (!KeepAliveHelper.hasNotificationPermission(context)) return

        val inbox = NotificationCompat.InboxStyle()
        var totalMessages = 0
        var activeRooms = 0
        for (rid in activeIds) {
            val msgs = conversationBuffer.messagesFor(rid)
            if (msgs.isEmpty()) continue
            activeRooms++
            totalMessages += msgs.size
            val meta = roomMetaById[rid]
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
            runCatching { nm.cancel(SUMMARY_NOTIFICATION_ID) }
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
        return withTimeoutOrNull(1_200L) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(AVATAR_TARGET_PX, AVATAR_TARGET_PX)
                    .precision(Precision.EXACT)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request)
                val drawable = (result as? SuccessResult)?.drawable ?: return@runCatching null
                val raw = drawableToBitmap(drawable, AVATAR_TARGET_PX) ?: return@runCatching null
                val circular = toCircularBitmap(raw, AVATAR_TARGET_PX)
                synchronized(avatarCache) { avatarCache.put(url, circular) }
                circular
            }.getOrNull()
        }
    }

    private fun drawableToBitmap(drawable: Drawable, targetSize: Int): Bitmap? {
        if (drawable is BitmapDrawable) {
            val bmp = drawable.bitmap
            if (bmp != null && !bmp.isRecycled) return bmp
        }
        val w = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(targetSize) ?: targetSize
        val h = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(targetSize) ?: targetSize
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
        return out
    }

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
    ): String {
        val text = im.yunluo7.hikaria.protocol.MessageTextPostProcessor.processPlainPreviewText(
            MessageFormatter.toPlainPreviewText(message.content, message.code, isMarkdown = message.isMarkdown),
            textOptions,
        )
        if (text.isNotBlank()) return text
        val firstFile = message.files.firstOrNull() ?: return "[新消息]"
        return when {
            firstFile.isImage -> if (MessageVisualClassifier.isDeclaredSticker(firstFile)) "[表情]" else "[图片]"
            firstFile.isAudio -> "[语音]"
            firstFile.isVideo -> "[视频]"
            else -> "[文件] ${firstFile.name.orEmpty()}".trim()
        }
    }

    internal fun notificationIdForRoom(roomId: Long): Int {
        val mixed = ((roomId * -0x61C8864680B583EBL) xor (roomId ushr 32)).toInt()
        return ROOM_NOTIF_ID_BASE + (mixed and 0xFFFF)
    }

    internal fun systemRequestNotificationId(flag: String): Int =
        SYSTEM_REQ_ID_BASE + (flag.hashCode() and 0xFFFF)

    internal fun serverAlertNotificationId(title: String, body: String): Int =
        SERVER_ALERT_ID_BASE + ((title + body).hashCode() and 0xFFFF)

    internal fun replyFailedNotificationIdForRoom(roomId: Long): Int =
        REPLY_FAILED_ID_BASE + (notificationIdForRoom(roomId) - ROOM_NOTIF_ID_BASE)
}
