// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import java.time.Instant
import java.time.ZoneId

object RoomPreviewReconciler {

    private fun isStrictHhMm(s: String): Boolean =
        s.length == 5 &&
            s[0] in '0'..'9' &&
            s[1] in '0'..'9' &&
            s[2] == ':' &&
            s[3] in '0'..'9' &&
            s[4] in '0'..'9'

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
            first.isImage -> {
                if (message.files.size == 1) {
                    MessageFormatter.formatImageFilePreview(first)
                } else {
                    MessageFormatter.formatImageFilesPreview(message.files.filter { it.isImage })
                }
            }
            first.isVideo -> "[视频]"
            first.isAudio -> "[语音]"
            else -> {
                val fileName = first.name.orEmpty().trim()
                if (fileName.isNotEmpty()) "[文件] $fileName" else "[文件]"
            }
        }
    }

    fun formatShortTimestamp(message: Message): String {
        val trimmed = message.timestamp.trim()
        if (trimmed.length >= 5) {
            val candidate = if (trimmed.length == 5) trimmed else trimmed.substring(0, 5)
            if (isStrictHhMm(candidate)) return candidate
        }
        if (message.time > 0L) {
            val epochMs = if (message.time < 10_000_000_000L) message.time * 1000L else message.time
            val zdt = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
            return MessageFormatter.formatHmFast(zdt.hour, zdt.minute)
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
