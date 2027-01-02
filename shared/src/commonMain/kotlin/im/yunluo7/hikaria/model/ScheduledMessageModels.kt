// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.model

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.protocol.MessageFormatter
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class ScheduledMessageStatus(val wireValue: String) {
    PENDING("pending"),
    SENDING("sending"),
    FAILED("failed"),
    ;

    companion object {
        fun fromWire(raw: String?): ScheduledMessageStatus = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "sending" -> SENDING
            "failed" -> FAILED
            else -> PENDING
        }
    }
}

enum class ScheduledMediaKind(val wireValue: String) {
    IMAGE("image"),
    AUDIO("audio"),
    VIDEO("video"),
    FILE("file"),
    MIXED("mixed"),
    ;

    companion object {
        fun fromWire(raw: String?): ScheduledMediaKind = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "audio" -> AUDIO
            "video" -> VIDEO
            "file" -> FILE
            "mixed" -> MIXED
            else -> IMAGE
        }
    }
}

@Immutable
data class ScheduledMediaSummary(
    val count: Int,
    val kind: ScheduledMediaKind,
    val fileName: String? = null,
    val fileSize: Long = 0L,
    val original: Boolean = false,
)

@Immutable
data class ScheduledReplyRef(
    val messageId: String,
    val content: String = "",
    val senderId: Long? = null,
    val username: String = "",
)

@Immutable
data class ScheduledMessageItem(
    val id: String,
    val roomId: Long,
    val scheduledAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val status: ScheduledMessageStatus,
    val lastError: String? = null,
    val content: String = "",
    val atMentions: List<AtMention> = emptyList(),
    val replyTo: ScheduledReplyRef? = null,
    val mediaSummary: ScheduledMediaSummary? = null,
)

data class ScheduledMessagesSnapshot(
    val revision: Long,
    val serverTime: Long,
    val items: List<ScheduledMessageItem>,
)

sealed class ScheduledMessagesUpdateEvent {
    data class Upsert(
        val revision: Long,
        val item: ScheduledMessageItem,
    ) : ScheduledMessagesUpdateEvent()

    data class Remove(
        val revision: Long,
        val id: String,
        val roomId: Long,
        val reason: String,
    ) : ScheduledMessagesUpdateEvent()
}

@Immutable
data class ScheduleQuickPreset(
    val label: String,
    val scheduledAtMs: Long,
)

object ScheduledMessageCodec {

    val ITEM_COMPARATOR: Comparator<ScheduledMessageItem> =
        compareBy<ScheduledMessageItem>({ it.scheduledAt }, { it.createdAt }, { it.id })

    fun parseItem(obj: JSONObject?): ScheduledMessageItem? {
        if (obj == null) return null
        val id = obj.optString("id", "").trim()
        val roomId = obj.optLong("roomId", 0L)
        val scheduledAt = obj.optLong("scheduledAt", 0L)
        if (id.isEmpty() || roomId == 0L || scheduledAt <= 0L) return null

        val createdAt = obj.optLong("createdAt", scheduledAt).takeIf { it > 0L } ?: scheduledAt
        val updatedAt = obj.optLong("updatedAt", createdAt).takeIf { it > 0L } ?: createdAt
        val status = ScheduledMessageStatus.fromWire(obj.optString("status", "pending"))
        val lastError = if (!obj.has("lastError") || obj.isNull("lastError")) {
            null
        } else {
            obj.optString("lastError", "").trim().takeIf { it.isNotEmpty() }
        }
        val content = if (!obj.has("content") || obj.isNull("content")) "" else obj.optString("content", "")

        val atMentions = parseAtMentions(obj.optJSONArray("at"))
        val replyTo = parseReplyRef(obj.optJSONObject("replyMessage"))
        val mediaSummary = parseMediaSummary(obj.optJSONObject("mediaSummary"))

        return ScheduledMessageItem(
            id = id,
            roomId = roomId,
            scheduledAt = scheduledAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
            status = status,
            lastError = lastError,
            content = content,
            atMentions = atMentions,
            replyTo = replyTo,
            mediaSummary = mediaSummary,
        )
    }

    private fun parseAtMentions(arr: JSONArray?): List<AtMention> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val text = item.optString("text", "")
                if (text.isEmpty()) continue
                val rawId = item.opt("id")
                val isAll = rawId?.toString()?.equals("all", ignoreCase = true) == true ||
                    item.optBoolean("isAll", false)
                val userId = when {
                    isAll -> null
                    rawId is Number -> rawId.toLong().takeIf { it > 0L }
                    rawId is String -> rawId.trim().toLongOrNull()?.takeIf { it > 0L }
                    else -> item.optLong("userId", 0L).takeIf { it > 0L }
                }
                if (isAll || userId != null) {
                    add(AtMention(userId = userId, text = text, isAll = isAll))
                }
            }
        }
    }

    private fun parseReplyRef(obj: JSONObject?): ScheduledReplyRef? {
        if (obj == null) return null
        val msgId = obj.optString("_id", "").trim().ifEmpty { obj.optString("messageId", "").trim() }
        if (msgId.isEmpty()) return null
        val content = if (!obj.has("content") || obj.isNull("content")) "" else obj.optString("content", "")
        val senderId = obj.optLong("senderId", 0L).takeIf { it > 0L }
        val username = if (!obj.has("username") || obj.isNull("username")) "" else obj.optString("username", "")
        return ScheduledReplyRef(
            messageId = msgId,
            content = content,
            senderId = senderId,
            username = username,
        )
    }

    private fun parseMediaSummary(obj: JSONObject?): ScheduledMediaSummary? {
        if (obj == null) return null
        val count = obj.optInt("count", 0)
        if (count <= 0) return null
        val kind = ScheduledMediaKind.fromWire(obj.optString("kind", "image"))
        val fileName = if (!obj.has("fileName") || obj.isNull("fileName")) {
            null
        } else {
            obj.optString("fileName", "").trim().takeIf { it.isNotEmpty() }
        }
        val fileSize = obj.optLong("fileSize", 0L).coerceAtLeast(0L)
        val original = obj.optBoolean("original", false)
        return ScheduledMediaSummary(
            count = count,
            kind = kind,
            fileName = fileName,
            fileSize = fileSize,
            original = original,
        )
    }

    fun parseSnapshot(obj: JSONObject?): ScheduledMessagesSnapshot? {
        if (obj == null) return null
        val revision = obj.optLong("revision", 0L)
        val serverTime = obj.optLong("serverTime", System.currentTimeMillis())
        val arr = obj.optJSONArray("items")
        val items = if (arr != null && arr.length() > 0) {
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    parseItem(arr.optJSONObject(i))?.let(::add)
                }
            }.sortedWith(ITEM_COMPARATOR)
        } else {
            emptyList()
        }
        return ScheduledMessagesSnapshot(
            revision = revision,
            serverTime = serverTime,
            items = items,
        )
    }

    fun parseUpdateEvent(obj: JSONObject?): ScheduledMessagesUpdateEvent? {
        if (obj == null) return null
        val action = obj.optString("action", "").trim()
        val revision = obj.optLong("revision", 0L)
        return when (action) {
            "upsert" -> {
                val item = parseItem(obj.optJSONObject("item")) ?: return null
                ScheduledMessagesUpdateEvent.Upsert(revision = revision, item = item)
            }
            "remove" -> {
                val id = obj.optString("id", "").trim()
                val roomId = obj.optLong("roomId", 0L)
                if (id.isEmpty() || roomId == 0L) return null
                val reason = obj.optString("reason", "cancelled").trim()
                ScheduledMessagesUpdateEvent.Remove(
                    revision = revision,
                    id = id,
                    roomId = roomId,
                    reason = reason,
                )
            }
            else -> null
        }
    }

    fun groupByRoomSorted(items: List<ScheduledMessageItem>): Map<Long, List<ScheduledMessageItem>> {
        if (items.isEmpty()) return emptyMap()
        val grouped = LinkedHashMap<Long, MutableList<ScheduledMessageItem>>()
        for (item in items) {
            grouped.getOrPut(item.roomId) { mutableListOf() }.add(item)
        }
        for (list in grouped.values) {
            list.sortWith(ITEM_COMPARATOR)
        }
        return grouped
    }

    fun applyUpdate(
        currentByRoom: Map<Long, List<ScheduledMessageItem>>,
        event: ScheduledMessagesUpdateEvent,
    ): Map<Long, List<ScheduledMessageItem>> = when (event) {
        is ScheduledMessagesUpdateEvent.Upsert -> {
            val next = LinkedHashMap<Long, List<ScheduledMessageItem>>(currentByRoom.size + 1)
            for ((rId, list) in currentByRoom) {
                if (rId != event.item.roomId) {
                    val cleaned = list.filterNot { it.id == event.item.id }
                    if (cleaned.isNotEmpty()) next[rId] = cleaned
                }
            }
            val roomList = currentByRoom[event.item.roomId]
                .orEmpty()
                .filterNot { it.id == event.item.id }
                .plus(event.item)
                .sortedWith(ITEM_COMPARATOR)
            next[event.item.roomId] = roomList
            next
        }
        is ScheduledMessagesUpdateEvent.Remove -> {
            val existing = currentByRoom[event.roomId]
            if (existing == null || existing.none { it.id == event.id }) {
                // Fallback scan if roomId differed
                val anyContains = currentByRoom.values.any { list -> list.any { it.id == event.id } }
                if (!anyContains) return currentByRoom
                val next = LinkedHashMap<Long, List<ScheduledMessageItem>>(currentByRoom.size)
                for ((rId, list) in currentByRoom) {
                    val filtered = list.filterNot { it.id == event.id }
                    if (filtered.isNotEmpty()) next[rId] = filtered
                }
                next
            } else {
                val filtered = existing.filterNot { it.id == event.id }
                val next = LinkedHashMap(currentByRoom)
                if (filtered.isEmpty()) {
                    next.remove(event.roomId)
                } else {
                    next[event.roomId] = filtered
                }
                next
            }
        }
    }
}

object ScheduledMessageFormatter {
    const val MIN_FUTURE_LEAD_MS: Long = 5_000L
    const val MAX_SCHEDULE_HORIZON_MS: Long = 365L * 24L * 60L * 60L * 1000L

    private val TIME_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val DATE_MD_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.getDefault())
    private val DATE_YMD_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.getDefault())
    private val DATE_MD: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日", Locale.getDefault())
    private val DATE_YMD: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.getDefault())
    private val WHITESPACE_REGEX: Regex = Regex("\\s+")

    fun formatScheduledTime(
        scheduledAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (scheduledAtMs <= 0L) return ""
        val target = Instant.ofEpochMilli(scheduledAtMs).atZone(zoneId)
        val now = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val targetDate = target.toLocalDate()
        val today = now.toLocalDate()
        val hm = target.format(TIME_HM)
        return when (targetDate) {
            today -> "今天 $hm"
            today.plusDays(1) -> "明天 $hm"
            today.plusDays(2) -> "后天 $hm"
            else -> if (target.year == now.year) {
                target.format(DATE_MD_HM)
            } else {
                target.format(DATE_YMD_HM)
            }
        }
    }

    fun formatDateLabel(
        date: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): String = when (date) {
        today -> "今天"
        today.plusDays(1) -> "明天"
        today.plusDays(2) -> "后天"
        else -> if (date.year == today.year) {
            date.format(DATE_MD)
        } else {
            date.format(DATE_YMD)
        }
    }

    fun formatCountdown(
        scheduledAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val diff = scheduledAtMs - nowMs
        if (diff <= 0L) return "即将发送"
        val totalMinutes = (diff + 30_000L) / 60_000L
        if (totalMinutes < 1L) return "不到 1 分钟后"
        if (totalMinutes < 60L) return "${totalMinutes} 分钟后"
        val totalHours = totalMinutes / 60L
        val remMinutes = totalMinutes % 60L
        if (totalHours < 24L) {
            return if (remMinutes == 0L) "${totalHours} 小时后" else "${totalHours} 小时 ${remMinutes} 分钟后"
        }
        val days = totalHours / 24L
        val remHours = totalHours % 24L
        return if (remHours == 0L) "${days} 天后" else "${days} 天 ${remHours} 小时后"
    }

    fun formatPreviewText(item: ScheduledMessageItem): String {
        val media = item.mediaSummary
        val mediaTag = if (media != null) {
            when (media.kind) {
                ScheduledMediaKind.IMAGE -> if (media.count > 1) "[${media.count} 张图片]" else "[图片]"
                ScheduledMediaKind.AUDIO -> "[语音]"
                ScheduledMediaKind.VIDEO -> {
                    val fn = media.fileName
                    if (!fn.isNullOrBlank()) "[视频] $fn" else "[视频]"
                }
                ScheduledMediaKind.FILE -> {
                    val fn = media.fileName
                    if (!fn.isNullOrBlank()) "[文件] $fn" else "[文件]"
                }
                ScheduledMediaKind.MIXED -> "[${media.count} 个附件]"
            }
        } else {
            ""
        }
        val cleanText = MessageFormatter.formatOutgoingWithMentions(item.content, item.atMentions)
            .replace("\r\n", " ")
            .replace('\n', ' ')
            .replace(WHITESPACE_REGEX, " ")
            .trim()

        val body = when {
            mediaTag.isNotEmpty() && cleanText.isNotEmpty() -> "$mediaTag $cleanText"
            mediaTag.isNotEmpty() -> mediaTag
            cleanText.isNotEmpty() -> cleanText
            else -> "[消息]"
        }
        val reply = item.replyTo
        return if (reply != null && reply.username.isNotBlank()) {
            "回复 ${reply.username}: $body"
        } else {
            body
        }
    }

    fun defaultInitialScheduledAt(
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val target = Instant.ofEpochMilli(nowMs + 10L * 60_000L)
            .atZone(zoneId)
            .withSecond(0)
            .withNano(0)
            .plusMinutes(1)
        return target.toInstant().toEpochMilli()
    }

    fun buildQuickPresets(
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<ScheduleQuickPreset> {
        val nowZoned = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val baseMinute = nowZoned.withSecond(0).withNano(0)
        val result = mutableListOf(
            ScheduleQuickPreset("10 分钟后", baseMinute.plusMinutes(10).toInstant().toEpochMilli()),
            ScheduleQuickPreset("30 分钟后", baseMinute.plusMinutes(30).toInstant().toEpochMilli()),
            ScheduleQuickPreset("1 小时后", baseMinute.plusHours(1).toInstant().toEpochMilli()),
        )
        val tonight20 = LocalDateTime.of(nowZoned.toLocalDate(), LocalTime.of(20, 0))
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val tonight22 = LocalDateTime.of(nowZoned.toLocalDate(), LocalTime.of(22, 0))
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        if (tonight20 - nowMs >= 15L * 60_000L) {
            result.add(ScheduleQuickPreset("今晚 20:00", tonight20))
        } else if (tonight22 - nowMs >= 15L * 60_000L) {
            result.add(ScheduleQuickPreset("今晚 22:00", tonight22))
        }
        val tomorrowMorning = LocalDateTime.of(nowZoned.toLocalDate().plusDays(1), LocalTime.of(9, 0))
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        result.add(ScheduleQuickPreset("明天 09:00", tomorrowMorning))
        return result
    }

    fun validateScheduledAt(
        scheduledAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): String? {
        if (scheduledAtMs <= nowMs + MIN_FUTURE_LEAD_MS) {
            return "定时发送时间必须晚于当前时间"
        }
        if (scheduledAtMs > nowMs + MAX_SCHEDULE_HORIZON_MS) {
            return "定时发送时间不能超过 1 年"
        }
        return null
    }
}
