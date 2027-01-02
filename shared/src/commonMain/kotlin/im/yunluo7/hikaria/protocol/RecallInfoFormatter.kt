// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.Message
import org.json.JSONObject

data class ParsedRecallInfo(
    val operatorName: String?,
    val operatorQq: String?,
    val timeMs: Long?,
    val rawPlainText: String?,
)

object RecallInfoFormatter {

    private val parseCache = NullableBoundedLruCache<String, ParsedRecallInfo>(
        maxEntries = 256,
        maxWeightBytes = 256L * 1024L,
        weightOf = { k, _ -> 96L + estimateStringBytes(k) },
    )

    internal fun trimCaches(aggressive: Boolean) {
        parseCache.trim(aggressive)
    }

    private fun isAllDigits(s: String, start: Int = 0, end: Int = s.length): Boolean {
        if (start >= end) return false
        for (i in start until end) {
            if (s[i] !in '0'..'9') return false
        }
        return true
    }

    fun parse(raw: String?): ParsedRecallInfo? {
        if (raw.isNullOrEmpty()) return null
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.length <= 512) {
            return parseCache.getOrPut(trimmed) { parseUncached(trimmed) }
        }
        return parseUncached(trimmed)
    }

    private fun parseUncached(trimmed: String): ParsedRecallInfo {
        if (trimmed[0] == '{') {
            return try {
                val obj = JSONObject(trimmed)
                val operatorRaw = obj.optString("operator_id", "")
                    .trim()
                    .takeUnless { it.isEmpty() || it.equals("null", ignoreCase = true) }
                val timeMs = obj.optLong("time", 0L).takeIf { it > 0L }
                var operatorName: String? = null
                var operatorQq: String? = null
                if (operatorRaw != null) {
                    val lastParen = if (operatorRaw.endsWith(')')) operatorRaw.lastIndexOf('(') else -1
                    when {
                        lastParen > 0 && isAllDigits(operatorRaw, lastParen + 1, operatorRaw.length - 1) -> {
                            operatorName = operatorRaw.substring(0, lastParen).trim().takeIf { it.isNotEmpty() }
                            operatorQq = operatorRaw.substring(lastParen + 1, operatorRaw.length - 1)
                        }
                        isAllDigits(operatorRaw) -> {
                            operatorQq = operatorRaw
                        }
                        else -> {
                            operatorName = operatorRaw
                        }
                    }
                }
                ParsedRecallInfo(
                    operatorName = operatorName,
                    operatorQq = operatorQq,
                    timeMs = timeMs,
                    rawPlainText = null,
                )
            } catch (_: Throwable) {
                ParsedRecallInfo(null, null, null, null)
            }
        }
        return ParsedRecallInfo(null, null, null, rawPlainText = trimmed)
    }

    fun isRawRecallInfoJson(text: String?): Boolean {
        if (text.isNullOrEmpty()) return false
        val trimmed = text.trim()
        if (trimmed.length < 2 || trimmed[0] != '{' || trimmed[trimmed.lastIndex] != '}') return false
        if ("operator_id" !in trimmed && "\"time\"" !in trimmed) return false
        return try {
            val obj = JSONObject(trimmed)
            obj.has("operator_id") || (obj.has("time") && obj.length() <= 3)
        } catch (_: Throwable) {
            false
        }
    }

    fun isFallbackRecallContent(content: String, recallInfo: String?): Boolean {
        val trimmed = content.trim()
        return trimmed.isEmpty() ||
            trimmed == "消息已撤回" ||
            trimmed == "你撤回了一条消息" ||
            (!recallInfo.isNullOrBlank() && trimmed == recallInfo.trim()) ||
            isRawRecallInfoJson(trimmed)
    }

    fun hasPreservedContent(message: Message): Boolean =
        !isFallbackRecallContent(message.content, message.recallInfo) ||
            message.files.isNotEmpty() ||
            !message.code.isNullOrBlank() ||
            message.replyTo != null

    fun isRecalledContentVisible(message: Message, antiRecallEnabled: Boolean): Boolean =
        message.deleted &&
            !message.system &&
            (antiRecallEnabled || message.reveal) &&
            hasPreservedContent(message)

    fun canRevealRecalledMessage(message: Message, antiRecallEnabled: Boolean): Boolean =
        message.deleted &&
            !message.system &&
            !antiRecallEnabled &&
            !message.reveal &&
            hasPreservedContent(message)

    // 防止旧版桥接或过期快照覆盖本地已展开的单条撤回状态；新撤回消息 existing.deleted 为 false，不会被误置为 true。
    fun preserveRevealedState(incoming: Message, existing: Message): Message =
        if (incoming.deleted && !incoming.reveal && existing.deleted && existing.reveal) {
            incoming.copy(reveal = true)
        } else {
            incoming
        }

    fun sanitizePreservedBody(message: Message): String =
        if (message.deleted && isFallbackRecallContent(message.content, message.recallInfo)) {
            ""
        } else {
            message.content
        }

    fun formatRecallNotice(message: Message, selfUin: Long = 0L): String {
        val parsed = parse(message.recallInfo)
        if (parsed?.rawPlainText != null) return parsed.rawPlainText

        val operatorName = parsed?.operatorName?.takeIf { it.isNotBlank() }
        val operatorQq = parsed?.operatorQq?.takeIf { it.isNotBlank() }
        val isOperatorSelf = operatorQq != null &&
            selfUin > 0L &&
            operatorQq == selfUin.toString()
        val operatorLabel = when {
            isOperatorSelf -> "你"
            operatorName != null -> operatorName
            operatorQq != null &&
                message.senderId > 0L &&
                operatorQq == message.senderId.toString() &&
                message.username.isNotBlank() -> message.username
            operatorQq != null -> operatorQq
            else -> null
        }

        if (operatorLabel != null) {
            val recalledOther = operatorQq != null &&
                message.senderId > 0L &&
                operatorQq != message.senderId.toString()
            return if (recalledOther && message.username.isNotBlank()) {
                if (isOperatorSelf) {
                    "你撤回了 ${message.username} 的一条消息"
                } else {
                    "$operatorLabel 撤回了 ${message.username} 的一条消息"
                }
            } else {
                if (isOperatorSelf) {
                    "你撤回了一条消息"
                } else {
                    "$operatorLabel 撤回了一条消息"
                }
            }
        }

        return when {
            message.isSelf -> "你撤回了一条消息"
            message.username.isNotBlank() -> "${message.username} 撤回了一条消息"
            else -> "消息已撤回"
        }
    }

    fun formatAntiRecallBadge(message: Message, selfUin: Long = 0L): String {
        val parsed = parse(message.recallInfo)
        if (parsed != null && parsed.rawPlainText == null) {
            val recalledOther = parsed.operatorQq != null &&
                message.senderId > 0L &&
                parsed.operatorQq != message.senderId.toString()
            if (recalledOther) {
                val isOperatorSelf = selfUin > 0L && parsed.operatorQq == selfUin.toString()
                val operatorLabel = if (isOperatorSelf) "你" else (parsed.operatorName ?: parsed.operatorQq)
                if (!operatorLabel.isNullOrBlank()) {
                    return "此消息已被 $operatorLabel 撤回"
                }
            }
        }
        return "此消息已撤回"
    }

    fun canReEditRecalledMessage(message: Message, selfUin: Long = 0L): Boolean {
        if (!message.deleted || message.system) return false
        val isOwnMessage = message.isSelf || (selfUin > 0L && message.senderId == selfUin)
        if (!isOwnMessage) return false
        val parsed = parse(message.recallInfo)
        if (parsed != null && parsed.rawPlainText == null && !parsed.operatorQq.isNullOrBlank()) {
            val operatorMatchesSelf = (selfUin > 0L && parsed.operatorQq == selfUin.toString()) ||
                (message.senderId > 0L && parsed.operatorQq == message.senderId.toString())
            if (!operatorMatchesSelf) return false
        }
        return sanitizePreservedBody(message).isNotBlank()
    }

    fun canReEditOriginalMessage(message: Message, selfUin: Long = 0L): Boolean {
        if (message.system) return false
        val isOwnMessage = message.isSelf || (selfUin > 0L && message.senderId == selfUin)
        if (!isOwnMessage) return false
        return sanitizePreservedBody(message).isNotBlank()
    }

    fun buildSelfRecallNoticeMessage(
        roomId: Long,
        original: Message,
        selfUin: Long = 0L,
    ): Message {
        val isOwn = original.isSelf || (selfUin > 0L && original.senderId == selfUin)
        val targetName = original.username.trim()
            .ifBlank { original.senderId.takeIf { it > 0L }?.toString().orEmpty() }
        val noticeText = if (isOwn || targetName.isBlank()) {
            "你撤回了一条消息"
        } else {
            "你撤回了 $targetName 的一条消息"
        }
        val digest = java.security.MessageDigest.getInstance("SHA-1")
            .digest("$roomId:${original.id}".toByteArray(Charsets.UTF_8))
        val hex = buildString(16) {
            for (i in 0 until 8) {
                val b = digest[i].toInt() and 0xFF
                append("0123456789abcdef"[b ushr 4])
                append("0123456789abcdef"[b and 0x0F])
            }
        }
        return Message(
            id = "recall-$roomId-$hex",
            roomId = roomId,
            senderId = selfUin,
            username = "",
            content = noticeText,
            timestamp = original.timestamp,
            date = original.date,
            time = original.time,
            isSelf = false,
            system = true,
            deleted = false,
        )
    }

    fun isRecalledBySelf(
        message: Message,
        recallInfo: String? = message.recallInfo,
        selfUin: Long = 0L,
    ): Boolean {
        if (message.system) return false
        val parsed = parse(recallInfo) ?: return false
        if (parsed.rawPlainText != null) {
            return parsed.rawPlainText == "你撤回了一条消息" ||
                parsed.rawPlainText.startsWith("你撤回了")
        }
        val operatorQq = parsed.operatorQq
        if (operatorQq.isNullOrBlank()) return false
        if (selfUin > 0L) {
            return operatorQq == selfUin.toString()
        }
        return message.isSelf && message.senderId > 0L && operatorQq == message.senderId.toString()
    }
}
