// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.TrayState
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.DesktopNotificationHook
import im.yunluo7.hikaria.data.LEGACY_ACCOUNT_ID
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SystemRequest
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.platform.macos.MacOsNotificationBackend
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.LineEvent
import javax.swing.SwingUtilities

object DesktopNotificationPolicy {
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

    fun shouldNotifyBridgeEvent(
        event: BridgeNotifyEvent,
        room: Room?,
        prefs: AppPreferencesState,
        isForegroundViewingRoom: Boolean,
        isAppForeground: Boolean = false,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    ): Boolean {
        if (!prefs.notificationsEnabled || event.isSelfMsg || isForegroundViewingRoom) {
            return false
        }
        if (isAppForeground && !prefs.notifyWhenAppForegroundOtherRoom) {
            return false
        }
        val isGroup = room?.isGroup ?: (event.roomId < 0L)
        val mention = if (isGroup) event.mention else MentionType.NONE
        if (notificationMode == NotificationMode.PRIORITY) {
            return event.priority >= prefs.notifyPriority.coerceIn(1, 5) ||
                mention == MentionType.ME ||
                (mention == MentionType.ALL && !prefs.disableAtAll)
        }
        val notifyMode = (event.notifyMode
            ?: room?.effectiveNotifyMode
            ?: RoomNotifyMode.fromCode(null, isGroup = isGroup, fallbackPriority = event.priority))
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

    fun shouldIncludeRoomInTray(
        room: Room,
        prefs: AppPreferencesState,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    ): Boolean {
        if (room.unreadCount <= 0) return false
        val mention = room.effectiveMention
        if (notificationMode == NotificationMode.PRIORITY) {
            return room.priority >= prefs.notifyPriority.coerceIn(1, 5) ||
                mention == MentionType.ME ||
                (mention == MentionType.ALL && !prefs.disableAtAll)
        }
        return when (room.effectiveNotifyMode) {
            RoomNotifyMode.BLOCK -> false
            RoomNotifyMode.NOTIFY -> true
            RoomNotifyMode.RECEIVE_NO_NOTIFY, RoomNotifyMode.GROUP_ASSISTANT -> when (mention) {
                MentionType.ME -> true
                MentionType.ALL -> !prefs.disableAtAll
                MentionType.NONE -> false
            }
        }
    }
}

internal sealed interface FreedesktopNotificationSignal {
    data class ActionInvoked(val id: Long, val actionKey: String) : FreedesktopNotificationSignal
    data class NotificationReplied(val id: Long, val replyText: String) : FreedesktopNotificationSignal
    data class NotificationClosed(val id: Long, val reason: Int) : FreedesktopNotificationSignal
}

internal object FreedesktopNotificationCodec {

    private val RETURN_ID_REGEX = Regex("""\(\s*(?:uint32\s+)?(\d+)\s*,?\s*\)""")
    private val ACTION_SIGNAL_REGEX = Regex(
        """org\.freedesktop\.Notifications\.ActionInvoked\s*\(\s*(?:uint32\s+)?(\d+)\s*,\s*'(.*)'\s*\)\s*$""",
    )
    private val REPLY_SIGNAL_REGEX = Regex(
        """org\.freedesktop\.Notifications\.NotificationReplied\s*\(\s*(?:uint32\s+)?(\d+)\s*,\s*'(.*)'\s*\)\s*$""",
    )
    private val CLOSED_SIGNAL_REGEX = Regex(
        """org\.freedesktop\.Notifications\.NotificationClosed\s*\(\s*(?:uint32\s+)?(\d+)\s*,\s*(?:uint32\s+)?(\d+)\s*\)\s*$""",
    )

    fun encodeGVariantString(value: String): String = buildString(value.length + 4) {
        append('\'')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '\'' -> append("\\'")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append("\\u%04x".format(Locale.US, ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
        append('\'')
    }

    fun unescapeGVariantString(raw: String): String = buildString(raw.length) {
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                val next = raw[i + 1]
                when (next) {
                    '\\' -> {
                        append('\\')
                        i += 2
                    }
                    '\'' -> {
                        append('\'')
                        i += 2
                    }
                    '"' -> {
                        append('"')
                        i += 2
                    }
                    'n' -> {
                        append('\n')
                        i += 2
                    }
                    'r' -> {
                        append('\r')
                        i += 2
                    }
                    't' -> {
                        append('\t')
                        i += 2
                    }
                    'u' -> {
                        val hex = raw.substring(i + 2, minOf(raw.length, i + 6))
                        val cp = hex.toIntOrNull(16)
                        if (cp != null && hex.length == 4) {
                            append(cp.toChar())
                            i += 6
                        } else {
                            append(next)
                            i += 2
                        }
                    }
                    else -> {
                        append(next)
                        i += 2
                    }
                }
            } else {
                append(ch)
                i++
            }
        }
    }

    fun buildNotifyCommandArgs(
        appName: String,
        iconPath: String,
        summary: String,
        body: String,
        actions: List<Pair<String, String>>,
        category: String = "im.received",
        desktopEntry: String = "hikaria",
        urgency: Int = 1,
        replyPlaceholder: String? = null,
        replySubmitLabel: String? = null,
        imageUrlUri: String? = null,
        timeoutMs: Int = 5000,
    ): List<String> {
        val actionsArg = if (actions.isEmpty()) {
            "@as []"
        } else {
            actions.flatMap { (id, label) ->
                listOf(encodeGVariantString(id), encodeGVariantString(label))
            }.joinToString(prefix = "[", postfix = "]", separator = ", ")
        }

        val hintPairs = buildList {
            if (category.isNotBlank()) {
                add("${encodeGVariantString("category")}: <${encodeGVariantString(category)}>")
            }
            if (desktopEntry.isNotBlank()) {
                add("${encodeGVariantString("desktop-entry")}: <${encodeGVariantString(desktopEntry)}>")
            }
            add("${encodeGVariantString("urgency")}: <byte ${urgency.coerceIn(0, 2)}>")
            if (!replyPlaceholder.isNullOrBlank()) {
                add("${encodeGVariantString("x-kde-reply-placeholder-text")}: <${encodeGVariantString(replyPlaceholder)}>")
            }
            if (!replySubmitLabel.isNullOrBlank()) {
                add("${encodeGVariantString("x-kde-reply-submit-button-text")}: <${encodeGVariantString(replySubmitLabel)}>")
            }
            if (!imageUrlUri.isNullOrBlank()) {
                add("${encodeGVariantString("x-kde-urls")}: <[${encodeGVariantString(imageUrlUri)}]>")
            }
        }
        val hintsArg = hintPairs.joinToString(prefix = "{", postfix = "}", separator = ", ")

        return listOf(
            "gdbus",
            "call",
            "--session",
            "--dest",
            "org.freedesktop.Notifications",
            "--object-path",
            "/org/freedesktop/Notifications",
            "--method",
            "org.freedesktop.Notifications.Notify",
            encodeGVariantString(appName),
            "0",
            encodeGVariantString(iconPath),
            encodeGVariantString(summary),
            encodeGVariantString(body),
            actionsArg,
            hintsArg,
            timeoutMs.toString(),
        )
    }

    fun parseNotifyReturnId(stdout: String): Long? =
        RETURN_ID_REGEX.find(stdout)?.groupValues?.getOrNull(1)?.toLongOrNull()

    fun parseMonitorSignalLine(line: String): FreedesktopNotificationSignal? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null

        REPLY_SIGNAL_REGEX.find(trimmed)?.let { m ->
            val id = m.groupValues[1].toLongOrNull() ?: return null
            val reply = unescapeGVariantString(m.groupValues[2])
            return FreedesktopNotificationSignal.NotificationReplied(id = id, replyText = reply)
        }

        ACTION_SIGNAL_REGEX.find(trimmed)?.let { m ->
            val id = m.groupValues[1].toLongOrNull() ?: return null
            val actionKey = unescapeGVariantString(m.groupValues[2])
            return FreedesktopNotificationSignal.ActionInvoked(id = id, actionKey = actionKey)
        }

        CLOSED_SIGNAL_REGEX.find(trimmed)?.let { m ->
            val id = m.groupValues[1].toLongOrNull() ?: return null
            val reason = m.groupValues[2].toIntOrNull() ?: 0
            return FreedesktopNotificationSignal.NotificationClosed(id = id, reason = reason)
        }

        return null
    }
}

class DesktopNotificationService(
    private val trayStateProvider: () -> TrayState? = { null },
    private val trayNotificationSender: ((Long, String, String, String?) -> Unit)? = null,
    private val isWindowFocusedProvider: () -> Boolean = { true },
    private val onPermissionChanged: (Boolean) -> Unit = {},
    private val onMacBackgroundRoomNotification: (Long) -> Unit = {},
) : DesktopNotificationHook {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeNotifRooms = ConcurrentHashMap<Long, Pair<String, Long>>()
    private val lastNotifAccountByRoom = ConcurrentHashMap<Long, String>()

    @Volatile
    private var mediaCacheProvider: () -> MediaCacheManager? = { null }

    @Volatile
    private var onOpenRoom: (String, Long) -> Unit = { _, _ -> }

    @Volatile
    private var onMarkRoomRead: (String, Long) -> Unit = { _, _ -> }

    @Volatile
    private var onReplyRoom: (String, Long, String) -> Unit = { _, _, _ -> }

    @Volatile
    private var monitorProcess: Process? = null

    @Volatile
    private var monitorStarted = false

    private val isLinux: Boolean by lazy {
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        os.contains("linux") || os.contains("nix")
    }

    private val isMac: Boolean by lazy {
        DesktopPlatform.isMacOs()
    }

    private val hasGdbus: Boolean by lazy {
        if (!isLinux) false else runCatching {
            ProcessBuilder("which", "gdbus").start().waitFor() == 0
        }.getOrDefault(false)
    }

    private val hasNotifySend: Boolean by lazy {
        if (!isLinux) false else runCatching {
            ProcessBuilder("which", "notify-send").start().waitFor() == 0
        }.getOrDefault(false)
    }

    private val supportsInlineReply: Boolean by lazy {
        if (!hasGdbus) false else runCatching {
            val proc = ProcessBuilder(
                "gdbus",
                "call",
                "--session",
                "--dest",
                "org.freedesktop.Notifications",
                "--object-path",
                "/org/freedesktop/Notifications",
                "--method",
                "org.freedesktop.Notifications.GetCapabilities",
            ).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            proc.waitFor() == 0 && out.contains("inline-reply")
        }.getOrDefault(false)
    }

    fun bindRuntimeHandlers(
        mediaCacheProvider: () -> MediaCacheManager?,
        onOpenRoom: (String, Long) -> Unit,
        onMarkRoomRead: (String, Long) -> Unit,
        onReplyRoom: (String, Long, String) -> Unit,
    ) {
        this.mediaCacheProvider = mediaCacheProvider
        this.onOpenRoom = onOpenRoom
        this.onMarkRoomRead = onMarkRoomRead
        this.onReplyRoom = onReplyRoom
        if (isMac) {
            MacOsNotificationBackend.init(
                onOpenRoom = { roomId ->
                    val accId = lastNotifAccountByRoom[roomId] ?: LEGACY_ACCOUNT_ID
                    onOpenRoom(accId, roomId)
                },
                onMarkRoomRead = { roomId ->
                    val accId = lastNotifAccountByRoom[roomId] ?: LEGACY_ACCOUNT_ID
                    onMarkRoomRead(accId, roomId)
                },
                onReplyRoom = { roomId, reply ->
                    val accId = lastNotifAccountByRoom[roomId] ?: LEGACY_ACCOUNT_ID
                    onReplyRoom(accId, roomId, reply)
                },
                onPermissionChanged = onPermissionChanged,
            )
        } else {
            ensureMonitorRunning()
        }
    }

    fun requestPermissionIfSupported() {
        if (isMac) {
            MacOsNotificationBackend.requestAuthorizationIfNeeded()
        }
    }

    private fun ensureMonitorRunning() {
        if (!hasGdbus || monitorStarted) return
        synchronized(this) {
            if (monitorStarted) return
            monitorStarted = true
            scope.launch {
                val proc = runCatching {
                    ProcessBuilder(
                        "gdbus",
                        "monitor",
                        "--session",
                        "--dest",
                        "org.freedesktop.Notifications",
                        "--object-path",
                        "/org/freedesktop/Notifications",
                    ).redirectErrorStream(true).start()
                }.getOrNull() ?: return@launch
                monitorProcess = proc
                runCatching {
                    proc.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            handleSignalLine(line)
                        }
                    }
                }
            }
        }
    }

    private fun handleSignalLine(line: String) {
        when (val sig = FreedesktopNotificationCodec.parseMonitorSignalLine(line)) {
            is FreedesktopNotificationSignal.ActionInvoked -> {
                val (accountId, roomId) = activeNotifRooms[sig.id] ?: return
                when (sig.actionKey) {
                    "default" -> SwingUtilities.invokeLater { onOpenRoom(accountId, roomId) }
                    "read" -> SwingUtilities.invokeLater { onMarkRoomRead(accountId, roomId) }
                }
            }

            is FreedesktopNotificationSignal.NotificationReplied -> {
                val (accountId, roomId) = activeNotifRooms[sig.id] ?: return
                val reply = sig.replyText.trim()
                if (reply.isNotEmpty()) {
                    SwingUtilities.invokeLater { onReplyRoom(accountId, roomId, reply) }
                }
            }

            is FreedesktopNotificationSignal.NotificationClosed -> {
                activeNotifRooms.remove(sig.id)
            }

            null -> Unit
        }
    }

    override fun onIncomingMessage(
        room: Room?,
        message: Message,
        prefs: AppPreferencesState,
        isForegroundViewingRoom: Boolean,
        messageMention: MentionType,
        effectivePriority: Int?,
        effectiveNotifyMode: RoomNotifyMode?,
        isAppForeground: Boolean,
        selfName: String,
        notificationMode: NotificationMode,
        accountId: String,
    ) {
        val focused = isWindowFocusedProvider()
        val effectiveViewing = focused && isForegroundViewingRoom
        if (!DesktopNotificationPolicy.shouldNotifyIncomingMessage(
                room = room,
                message = message,
                prefs = prefs,
                isForegroundViewingRoom = effectiveViewing,
                messageMention = messageMention,
                effectivePriority = effectivePriority,
                effectiveNotifyMode = effectiveNotifyMode,
                isAppForeground = focused && isAppForeground,
                notificationMode = notificationMode,
            )
        ) {
            return
        }
        val title = room?.roomName?.ifBlank { null } ?: message.username.ifBlank { "Hikaria 琉光" }
        val plain = MessageTextPostProcessor.processPlainPreviewText(
            MessageFormatter.toPlainPreviewText(message.content, message.code, message.isMarkdown),
            prefs.chatTextDisplayOptions,
        )
            .ifBlank {
                when {
                    message.files.any { it.isImage } -> MessageFormatter.formatImageFilesPreview(
                        message.files.filter { it.isImage },
                    )
                    message.files.any { it.isAudio } -> "[语音]"
                    message.files.any { it.isVideo } -> "[视频]"
                    message.files.isNotEmpty() -> "[文件]"
                    else -> "新消息"
                }
            }
        val body = if (room?.isGroup == true && message.username.isNotBlank()) {
            "${message.username}: $plain"
        } else {
            plain
        }
        val imageUrl = message.files.firstOrNull { it.isImage && it.url.isNotBlank() }?.url
        val targetRoomId = room?.roomId ?: message.roomId
        dispatchRoomNotification(
            accountId = accountId,
            roomId = targetRoomId,
            messageId = message.id,
            title = title,
            body = body,
            previewImageUrl = imageUrl,
        )
    }

    override fun onBridgeNotifyEvent(
        event: BridgeNotifyEvent,
        room: Room?,
        prefs: AppPreferencesState,
        isForegroundViewingRoom: Boolean,
        isAppForeground: Boolean,
        selfName: String,
        notificationMode: NotificationMode,
        accountId: String,
    ) {
        val focused = isWindowFocusedProvider()
        if (!DesktopNotificationPolicy.shouldNotifyBridgeEvent(
                event = event,
                room = room,
                prefs = prefs,
                isForegroundViewingRoom = focused && isForegroundViewingRoom,
                isAppForeground = focused && isAppForeground,
                notificationMode = notificationMode,
            )
        ) {
            return
        }
        val summary = room?.roomName?.ifBlank { null } ?: event.title.ifBlank { "Hikaria 琉光" }
        val body = MessageTextPostProcessor.processPlainPreviewText(event.body, prefs.chatTextDisplayOptions)
        dispatchRoomNotification(
            accountId = accountId,
            roomId = event.roomId,
            messageId = null,
            title = summary,
            body = body,
            previewImageUrl = event.imageUrl,
        )
    }

    override fun onRecalledMessage(messageId: String) {
        if (isMac) {
            MacOsNotificationBackend.cancelByMessageId(messageId)
        }
    }

    override fun onCancelRoomNotification(roomId: Long, accountId: String) {
        if (isMac) {
            MacOsNotificationBackend.cancelByRoomId(roomId)
        }
    }

    override fun onSystemRequest(request: SystemRequest, prefs: AppPreferencesState) {
        if (!prefs.notificationsEnabled || !prefs.notifySystemRequests) return
        val title = if (request.requestType == "group") "群验证请求" else "好友验证请求"
        val body = "${request.nickname.ifBlank { request.userId.toString() }} ${request.comment}".trim()
        dispatchSimpleNotification(title, body)
    }

    override fun onServerAlert(title: String, message: String, prefs: AppPreferencesState) {
        if (!prefs.notificationsEnabled) return
        dispatchSimpleNotification(title.ifBlank { "Hikaria 琉光" }, message)
    }

    private fun dispatchRoomNotification(
        accountId: String,
        roomId: Long,
        messageId: String?,
        title: String,
        body: String,
        previewImageUrl: String? = null,
    ) {
        val cleanTitle = title.take(80)
        val cleanBody = body.take(240)
        if (cleanBody.isBlank()) return
        if (roomId != 0L) {
            lastNotifAccountByRoom[roomId] = accountId
        }

        if (isMac) {
            scope.launch {
                val avatarPath = resolveAvatarFilePath(roomId)
                val previewImagePath = previewImageUrl?.let { resolvePreviewImagePath(it) }
                MacOsNotificationBackend.sendRoomNotification(
                    roomId = roomId,
                    messageId = messageId,
                    title = cleanTitle,
                    body = cleanBody,
                    avatarPath = avatarPath,
                    previewImagePath = previewImagePath,
                )
                if (!isWindowFocusedProvider()) {
                    onMacBackgroundRoomNotification(roomId)
                }
            }
            return
        }

        if (hasGdbus) {
            ensureMonitorRunning()
            scope.launch {
                val iconPath = resolveAvatarFilePath(roomId) ?: "hikaria"
                val imageUri = previewImageUrl?.let { resolvePreviewImageUri(roomId, it) }
                val actions = buildList {
                    add("default" to "")
                    add("read" to "标为已读")
                    if (supportsInlineReply) {
                        add("inline-reply" to "回复...")
                    }
                }
                val cmd = FreedesktopNotificationCodec.buildNotifyCommandArgs(
                    appName = "Hikaria 琉光",
                    iconPath = iconPath,
                    summary = cleanTitle,
                    body = cleanBody,
                    actions = actions,
                    category = "im.received",
                    desktopEntry = "hikaria",
                    urgency = 1,
                    replyPlaceholder = "发送到 $cleanTitle",
                    replySubmitLabel = "发送",
                    imageUrlUri = imageUri,
                    timeoutMs = 5000,
                )
                val notifId = runCatching {
                    val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
                    val out = proc.inputStream.bufferedReader().readText()
                    if (proc.waitFor() == 0) {
                        FreedesktopNotificationCodec.parseNotifyReturnId(out)
                    } else {
                        null
                    }
                }.getOrNull()
                if (notifId != null && notifId > 0L) {
                    if (roomId != 0L) {
                        activeNotifRooms[notifId] = accountId to roomId
                    }
                } else {
                    dispatchNotifySendFallback(accountId, roomId, cleanTitle, cleanBody, iconPath)
                }
            }
            return
        }

        if (hasNotifySend) {
            scope.launch {
                val iconPath = resolveAvatarFilePath(roomId) ?: "hikaria"
                dispatchNotifySendFallback(accountId, roomId, cleanTitle, cleanBody, iconPath)
            }
            return
        }

        if (trayNotificationSender != null) {
            scope.launch {
                val iconPath = resolveAvatarFilePath(roomId)
                dispatchTrayFallback(cleanTitle, cleanBody, roomId, iconPath)
            }
            return
        }

        dispatchTrayFallback(cleanTitle, cleanBody, roomId)
    }

    private fun dispatchSimpleNotification(title: String, body: String) {
        val cleanTitle = title.take(80)
        val cleanBody = body.take(240)
        if (cleanBody.isBlank()) return

        if (isMac) {
            scope.launch {
                MacOsNotificationBackend.sendSimpleNotification(cleanTitle, cleanBody)
            }
            return
        }

        if (hasGdbus) {
            scope.launch {
                val cmd = FreedesktopNotificationCodec.buildNotifyCommandArgs(
                    appName = "Hikaria 琉光",
                    iconPath = "hikaria",
                    summary = cleanTitle,
                    body = cleanBody,
                    actions = listOf("default" to ""),
                    category = "im.received",
                    desktopEntry = "hikaria",
                    urgency = 1,
                    timeoutMs = 5000,
                )
                runCatching {
                    ProcessBuilder(cmd)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                }
            }
            return
        }
        if (hasNotifySend) {
            scope.launch {
                runCatching {
                    ProcessBuilder(
                        listOf(
                            "notify-send",
                            "-a",
                            "Hikaria 琉光",
                            "-i",
                            "hikaria",
                            "-c",
                            "im.received",
                            "-t",
                            "5000",
                            cleanTitle,
                            cleanBody,
                        ),
                    )
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                }
            }
            return
        }
        dispatchTrayFallback(cleanTitle, cleanBody)
    }

    private fun dispatchNotifySendFallback(
        accountId: String,
        roomId: Long,
        title: String,
        body: String,
        iconPath: String,
    ) {
        if (!hasNotifySend) {
            dispatchTrayFallback(title, body, roomId, iconPath.takeIf { it != "hikaria" })
            return
        }
        runCatching {
            val cmd = listOf(
                "notify-send",
                "-a",
                "Hikaria 琉光",
                "-i",
                iconPath,
                "-c",
                "im.received",
                "-t",
                "5000",
                "-h",
                "string:desktop-entry:hikaria",
                "-A",
                "default=打开",
                "-A",
                "read=标为已读",
                title,
                body,
            )
            val proc = ProcessBuilder(cmd)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val chosen = proc.inputStream.bufferedReader().readText().trim()
            proc.waitFor()
            when (chosen) {
                "read" -> if (roomId != 0L) SwingUtilities.invokeLater { onMarkRoomRead(accountId, roomId) }
                "default" -> if (roomId != 0L) SwingUtilities.invokeLater { onOpenRoom(accountId, roomId) }
            }
        }
    }

    private fun dispatchTrayFallback(
        title: String,
        body: String,
        roomId: Long = 0L,
        iconPath: String? = null,
    ) {
        trayNotificationSender?.let { sender ->
            runCatching { sender(roomId, title, body, iconPath) }
            return
        }
        runCatching {
            trayStateProvider()?.sendNotification(
                Notification(
                    title = title,
                    message = body,
                    type = Notification.Type.Info,
                ),
            )
        }
    }

    private suspend fun resolveAvatarFilePath(roomId: Long): String? {
        if (roomId == 0L) return null
        val cacheMgr = mediaCacheProvider() ?: return null
        val url = buildQqAvatarUrl(roomId, original = true)
        if (url.isBlank()) return null
        val key = MediaCacheKey.forAvatar(roomId, url)
        cacheMgr.getCachedFile(key, touchAccess = false)?.takeIf { it.exists() && it.length() > 0L }?.let {
            return it.absolutePath
        }
        val fetched = withTimeoutOrNull(2500L) {
            cacheMgr.downloadAndCache(
                cacheKey = key,
                roomId = roomId,
                messageId = "notif_avatar_$roomId",
                category = MediaCacheCategory.AVATARS,
                url = url,
                mimeType = "image/jpeg",
            ).getOrNull()
        }
        return fetched?.takeIf { it.exists() && it.length() > 0L }?.absolutePath
    }

    private fun resolvePreviewImageUri(roomId: Long, imageUrl: String): String? {
        val file = resolvePreviewImagePath(imageUrl)?.let(::File) ?: return null
        return file.toURI().toString()
    }

    private fun resolvePreviewImagePath(imageUrl: String): String? {
        val cacheMgr = mediaCacheProvider() ?: return null
        val file = cacheMgr.getCachedFileByUrl(imageUrl, touchAccess = false)
            ?: cacheMgr.getCachedFile(MediaCacheKey.forUrl(imageUrl), touchAccess = false)
            ?: return null
        return if (file.exists() && file.length() > 0L) file.absolutePath else null
    }

    fun close() {
        runCatching { monitorProcess?.destroyForcibly() }
        monitorProcess = null
        activeNotifRooms.clear()
        lastNotifAccountByRoom.clear()
        if (isMac) {
            MacOsNotificationBackend.close()
        }
        scope.cancel()
    }
}

object DesktopVoicePlayer {
    var playingMessageId by mutableStateOf<String?>(null)
        private set

    private var activeClip: Clip? = null
    private var activeProcess: Process? = null

    fun togglePlay(messageId: String, audioFile: File, onError: (String) -> Unit = {}) {
        if (playingMessageId == messageId) {
            stop()
            return
        }
        stop()
        if (!audioFile.exists() || !audioFile.isFile) {
            onError("语音文件尚未下载完成")
            return
        }
        playingMessageId = messageId

        // 优先尝试 JVM AudioSystem（WAV/AIFF/AU），失败则探测系统音频播放器（ffplay/mpv/paplay）
        val clipStarted = runCatching {
            AudioSystem.getAudioInputStream(audioFile).use { stream ->
                val clip = AudioSystem.getClip()
                try {
                    clip.open(stream)
                    clip.addLineListener { event ->
                        if (event.type == LineEvent.Type.STOP) {
                            clip.close()
                            if (playingMessageId == messageId) {
                                playingMessageId = null
                            }
                        }
                    }
                    activeClip = clip
                    clip.start()
                    true
                } catch (t: Throwable) {
                    runCatching { clip.close() }
                    throw t
                }
            }
        }.getOrDefault(false)

        if (clipStarted) return

        val cmd = resolveExternalAudioCommand(audioFile)
        if (cmd == null) {
            playingMessageId = null
            onError("未找到可用的音频播放后端（建议安装 ffmpeg/ffplay 或 mpv）")
            return
        }

        val proc = runCatching {
            ProcessBuilder(cmd)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }.getOrNull()
        if (proc == null) {
            playingMessageId = null
            onError("启动语音播放器失败")
            return
        }
        activeProcess = proc
        Thread {
            runCatching { proc.waitFor() }
            if (playingMessageId == messageId) {
                playingMessageId = null
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        DesktopVoicePlaybackController.stop()
        playingMessageId = null
        runCatching {
            activeClip?.stop()
            activeClip?.close()
        }
        activeClip = null
        runCatching { activeProcess?.destroyForcibly() }
        activeProcess = null
    }

    private fun resolveExternalAudioCommand(file: File): List<String>? {
        val isMac = DesktopPlatform.isMacOs()
        val candidates = buildList {
            add("ffplay" to listOf("-nodisp", "-autoexit", "-loglevel", "quiet", file.absolutePath))
            add("mpv" to listOf("--no-video", "--really-quiet", file.absolutePath))
            if (!isMac) {
                add("paplay" to listOf(file.absolutePath))
            } else {
                add("afplay" to listOf(file.absolutePath))
            }
        }
        for ((bin, args) in candidates) {
            val resolved = DesktopVideoEngine.findExecutable(bin) ?: continue
            return listOf(resolved) + args
        }
        return null
    }
}
