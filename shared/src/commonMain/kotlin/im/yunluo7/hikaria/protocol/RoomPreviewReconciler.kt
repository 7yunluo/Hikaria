// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object RoomPreviewReconciler {
    private val hhmmRegex = Regex("""^\d{2}:\d{2}$""")

    fun formatMessagePreview(message: Message): String {
        if (message.deleted) {
            return RecallInfoFormatter.formatRecallNotice(message)
        }
        val textPreview = MessageFormatter.toPlainPreviewText(
            message.content,
            message.code,
            isMarkdown = message.isMarkdown,
        ).trim()
        if (textPreview.isNotBlank()) return textPreview
        val first = message.files.firstOrNull() ?: return ""
        return when {
            first.isImage -> MessageFormatter.formatImageFilesPreview(message.files.filter { it.isImage })
            first.isVideo -> "[视频]"
            first.isAudio -> "[语音]"
            else -> {
                val fileName = first.name.orEmpty().trim()
                if (fileName.isNotEmpty()) "[文件] $fileName" else "[文件]"
            }
        }
    }

    fun formatShortTimestamp(message: Message): String {
        val candidate = message.timestamp.trim().take(5)
        if (hhmmRegex.matches(candidate)) return candidate
        if (message.time > 0L) {
            val epochMs = if (message.time < 10_000_000_000L) message.time * 1000L else message.time
            return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
        }
        return ""
    }

    fun reconcileRoomWithMessages(room: Room, messages: List<Message>): Room {
        if (messages.isEmpty()) return room
        var latest: Message? = null
        for (msg in messages) {
            if (msg.id.startsWith("pending-") || msg.time <= 0L) continue
            val current = latest
            if (current == null ||
                msg.time > current.time ||
                (msg.time == current.time && current.deleted && !msg.deleted)
            ) {
                latest = msg
            }
        }
        val latestMsg = latest ?: return room
        val preview = formatMessagePreview(latestMsg)
        val sameSecondBlankFill =
            (latestMsg.time / 1000L == room.utime / 1000L) &&
                room.lastMessage.content.isBlank() &&
                preview.isNotBlank()
        if (latestMsg.time <= room.utime && !sameSecondBlankFill) {
            return room
        }
        val nextTimestamp = formatShortTimestamp(latestMsg).ifBlank { room.lastMessage.timestamp }
        val nextUsername = when {
            latestMsg.system -> ""
            latestMsg.isSelf -> "您"
            else -> MessageFormatter.localizeLastMessageUsername(latestMsg.username)
        }
        return room.copy(
            utime = maxOf(room.utime, latestMsg.time),
            lastMessage = room.lastMessage.copy(
                content = preview,
                timestamp = nextTimestamp,
                username = nextUsername,
                userId = latestMsg.senderId.takeIf { it != 0L } ?: room.lastMessage.userId,
            ),
        )
    }
}
