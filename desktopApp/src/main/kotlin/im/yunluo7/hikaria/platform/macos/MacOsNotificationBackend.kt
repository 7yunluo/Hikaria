// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform.macos

import im.yunluo7.hikaria.platform.DesktopVideoEngine
import org.json.JSONArray
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

object MacOsNotificationBackend {
    private const val MESSAGE_CATEGORY_ID = "HIKARIA_MESSAGE_CATEGORY"
    private const val SIMPLE_CATEGORY_ID = "HIKARIA_SIMPLE_CATEGORY"

    private val initialized = AtomicBoolean(false)
    private val authRequested = AtomicBoolean(false)
    private val messageIdToNotifId = ConcurrentHashMap<String, String>()

    @Volatile
    private var onOpenRoom: (Long) -> Unit = {}

    @Volatile
    private var onMarkRoomRead: (Long) -> Unit = {}

    @Volatile
    private var onReplyRoom: (Long, String) -> Unit = { _, _ -> }

    @Volatile
    private var onPermissionChanged: (Boolean) -> Unit = {}

    internal fun buildMessageNotificationId(messageId: String): String =
        if (messageId.isBlank()) "msg_${System.nanoTime()}" else "msg_$messageId"

    internal fun buildRoomThreadId(roomId: Long): String =
        if (roomId != 0L) "room_$roomId" else ""

    internal fun escapeAppleScriptString(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n', '\r' -> append(' ')
                '\t' -> append(' ')
                else -> append(ch)
            }
        }
    }

    internal fun buildOsascriptNotificationCommand(title: String, body: String): List<String> {
        val escTitle = escapeAppleScriptString(title)
        val escBody = escapeAppleScriptString(body)
        val script = "display notification \"$escBody\" with title \"$escTitle\""
        return listOf("osascript", "-e", script)
    }

    fun init(
        onOpenRoom: (Long) -> Unit,
        onMarkRoomRead: (Long) -> Unit,
        onReplyRoom: (Long, String) -> Unit,
        onPermissionChanged: (Boolean) -> Unit,
    ) {
        this.onOpenRoom = onOpenRoom
        this.onMarkRoomRead = onMarkRoomRead
        this.onReplyRoom = onReplyRoom
        this.onPermissionChanged = onPermissionChanged

        if (!MacOsNativeBridge.isAvailable() || !MacOsNativeBridge.hasBundleIdentifier()) return
        if (!initialized.compareAndSet(false, true)) return

        val ok = MacOsNativeBridge.notifInit(
            onAction = { roomId, actionKind ->
                handleNativeAction(roomId, actionKind)
            },
            onReply = { roomId, reply ->
                handleNativeReply(roomId, reply)
            },
            onAuthChanged = { granted ->
                handleNativeAuthChanged(granted)
            },
        )
        if (!ok) {
            initialized.set(false)
        }
    }

    internal fun handleNativeAction(roomId: Long, actionKind: Int) {
        when (actionKind) {
            0 -> SwingUtilities.invokeLater {
                this.onOpenRoom(roomId)
            }
            1 -> if (roomId != 0L) {
                SwingUtilities.invokeLater { this.onMarkRoomRead(roomId) }
            }
        }
    }

    internal fun handleNativeReply(roomId: Long, reply: String) {
        val clean = reply.trim()
        if (roomId != 0L && clean.isNotEmpty()) {
            SwingUtilities.invokeLater { this.onReplyRoom(roomId, clean) }
        }
    }

    internal fun handleNativeAuthChanged(granted: Boolean) {
        SwingUtilities.invokeLater { this.onPermissionChanged(granted) }
    }

    fun requestAuthorizationIfNeeded() {
        if (!MacOsNativeBridge.isAvailable() || !MacOsNativeBridge.hasBundleIdentifier()) return
        if (authRequested.compareAndSet(false, true)) {
            MacOsNativeBridge.notifRequestAuth()
        }
    }

    fun sendRoomNotification(
        roomId: Long,
        messageId: String?,
        title: String,
        body: String,
        avatarPath: String?,
        previewImagePath: String?,
    ) {
        if (MacOsNativeBridge.isAvailable() && MacOsNativeBridge.hasBundleIdentifier()) {
            requestAuthorizationIfNeeded()
            val notifId = if (!messageId.isNullOrBlank()) {
                buildMessageNotificationId(messageId).also { messageIdToNotifId[messageId] = it }
            } else {
                "room_${roomId}_${System.nanoTime()}"
            }
            val threadId = buildRoomThreadId(roomId)
            val attachments = JSONArray().apply {
                previewImagePath
                    ?.takeIf { it.isNotBlank() && File(it).isFile }
                    ?.let(::put)
                avatarPath
                    ?.takeIf { it.isNotBlank() && File(it).isFile }
                    ?.let(::put)
            }.toString()

            val sent = MacOsNativeBridge.notifSend(
                id = notifId,
                threadId = threadId,
                roomId = roomId,
                title = title,
                body = body,
                category = MESSAGE_CATEGORY_ID,
                attachmentsJson = attachments,
            )
            if (sent) return
        }

        sendNonBundleFallback(title, body, roomId)
    }

    fun sendSimpleNotification(title: String, body: String) {
        if (MacOsNativeBridge.isAvailable() && MacOsNativeBridge.hasBundleIdentifier()) {
            requestAuthorizationIfNeeded()
            val notifId = "simple_${System.nanoTime()}"
            val sent = MacOsNativeBridge.notifSend(
                id = notifId,
                threadId = "",
                roomId = 0L,
                title = title,
                body = body,
                category = SIMPLE_CATEGORY_ID,
                attachmentsJson = "[]",
            )
            if (sent) return
        }

        sendNonBundleFallback(title, body, roomId = 0L)
    }

    fun cancelByMessageId(messageId: String) {
        if (messageId.isBlank()) return
        val notifId = messageIdToNotifId.remove(messageId) ?: buildMessageNotificationId(messageId)
        if (MacOsNativeBridge.isAvailable() && MacOsNativeBridge.hasBundleIdentifier()) {
            MacOsNativeBridge.notifRemoveById(notifId)
        }
    }

    fun cancelByRoomId(roomId: Long) {
        if (roomId == 0L) return
        val threadId = buildRoomThreadId(roomId)
        if (MacOsNativeBridge.isAvailable() && MacOsNativeBridge.hasBundleIdentifier() && threadId.isNotEmpty()) {
            MacOsNativeBridge.notifRemoveByThread(threadId)
        }
    }

    fun close() {
        messageIdToNotifId.clear()
        initialized.set(false)
        authRequested.set(false)
    }

    private fun sendNonBundleFallback(title: String, body: String, roomId: Long) {
        val terminalNotifier = DesktopVideoEngine.findExecutable("terminal-notifier")
        if (terminalNotifier != null) {
            val ok = runCatching {
                val cmd = buildList {
                    add(terminalNotifier)
                    add("-title")
                    add(title)
                    add("-message")
                    add(body)
                    if (roomId != 0L) {
                        add("-group")
                        add("hikaria_room_$roomId")
                    }
                }
                ProcessBuilder(cmd).start().waitFor() == 0
            }.getOrDefault(false)
            if (ok) return
        }

        runCatching {
            ProcessBuilder(buildOsascriptNotificationCommand(title, body)).start()
        }
    }
}
