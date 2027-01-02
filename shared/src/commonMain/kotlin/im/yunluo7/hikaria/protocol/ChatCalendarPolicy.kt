// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Shared chat date formatting & local-day bucketing helpers used by both Android and Desktop.
 *
 * Rules:
 * - Today -> "今天"
 * - Yesterday -> "昨天"
 * - Same calendar year -> "M月d日"
 * - Other calendar year -> "yyyy年M月d日"
 */
public object ChatDateFormatter {
    public const val MILLIS_PER_DAY: Long = 86_400_000L
    public val WEEKDAY_SHORT_LABELS: List<String> = listOf("一", "二", "三", "四", "五", "六", "日")
    private val WEEKDAY_CN_NAMES: Array<String> = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    private val defaultZone: ZoneId by lazy(LazyThreadSafetyMode.NONE) { ZoneId.systemDefault() }
    private val defaultFixedOffsetMs: Long? by lazy(LazyThreadSafetyMode.NONE) {
        val rules = defaultZone.rules
        if (rules.isFixedOffset) rules.getOffset(Instant.EPOCH).totalSeconds * 1000L else null
    }
    private val defaultLabelCache = BoundedLruCache<Long, String>(512)

    internal fun trimCaches(aggressive: Boolean) {
        defaultLabelCache.trim(aggressive)
    }

    @Volatile
    private var cachedTodayEpochDay: Long = Long.MIN_VALUE

    public fun currentTzOffsetMinutes(
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = defaultZone,
    ): Int {
        val offsetSec = zoneId.rules.getOffset(Instant.ofEpochMilli(nowMs)).totalSeconds
        return offsetSec / 60
    }

    public fun epochDayOf(
        timeMs: Long,
        zoneId: ZoneId = defaultZone,
    ): Long {
        if (zoneId == defaultZone) {
            val fixed = defaultFixedOffsetMs
            if (fixed != null) {
                return Math.floorDiv(timeMs + fixed, MILLIS_PER_DAY)
            }
        }
        val offsetMs = zoneId.rules.getOffset(Instant.ofEpochMilli(timeMs)).totalSeconds * 1000L
        return Math.floorDiv(timeMs + offsetMs, MILLIS_PER_DAY)
    }

    public fun dayBoundsMs(
        epochDay: Long,
        zoneId: ZoneId = defaultZone,
    ): Pair<Long, Long> {
        val date = LocalDate.ofEpochDay(epochDay)
        val startMs = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val nextStartMs = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return startMs to (nextStartMs - 1L).coerceAtLeast(startMs)
    }

    public fun dayKey(
        message: Message,
        zoneId: ZoneId = defaultZone,
    ): Long {
        if (message.time <= 0L) return Long.MIN_VALUE
        return epochDayOf(message.time, zoneId)
    }

    public fun formatLabel(
        message: Message,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = defaultZone,
    ): String = formatChatDayLabel(
        timeMs = message.time,
        fallbackDate = message.date,
        nowMs = nowMs,
        zoneId = zoneId,
    )

    public fun formatChatDayLabel(
        timeMs: Long,
        fallbackDate: String = "",
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = defaultZone,
    ): String {
        if (timeMs <= 0L) return fallbackDate.trim()
        val todayDay = epochDayOf(nowMs, zoneId)
        val msgDay = epochDayOf(timeMs, zoneId)
        if (zoneId == defaultZone) {
            if (cachedTodayEpochDay != todayDay) {
                defaultLabelCache.clear()
                cachedTodayEpochDay = todayDay
            }
            if (msgDay == todayDay) return "今天"
            if (msgDay == todayDay - 1L) return "昨天"
            return defaultLabelCache.getOrPut(msgDay) {
                formatAbsoluteDayLabel(msgDay, todayDay)
            }
        }
        return formatEpochDayLabel(msgDay, todayDay)
    }

    public fun formatEpochDayLabel(
        epochDay: Long,
        todayEpochDay: Long,
    ): String {
        if (epochDay == todayEpochDay) return "今天"
        if (epochDay == todayEpochDay - 1L) return "昨天"
        return formatAbsoluteDayLabel(epochDay, todayEpochDay)
    }

    private fun formatAbsoluteDayLabel(epochDay: Long, todayEpochDay: Long): String {
        val date = LocalDate.ofEpochDay(epochDay)
        val todayYear = LocalDate.ofEpochDay(todayEpochDay).year
        return if (date.year == todayYear) {
            "${date.monthValue}月${date.dayOfMonth}日"
        } else {
            "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
        }
    }

    public fun formatMonthHeader(year: Int, month: Int): String = "${year}年${month}月"

    public fun formatFullDate(epochDay: Long): String {
        val date = LocalDate.ofEpochDay(epochDay)
        return "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
    }

    public fun formatFullDateWithWeekday(epochDay: Long): String {
        val date = LocalDate.ofEpochDay(epochDay)
        val weekday = WEEKDAY_CN_NAMES[(date.dayOfWeek.value - 1).coerceIn(0, 6)]
        return "${date.year}年${date.monthValue}月${date.dayOfMonth}日 $weekday"
    }
}

@Immutable
public data class ChatCalendarDaySummary(
    val epochDay: Long,
    val firstMessageId: String,
    val firstTime: Long,
    val count: Int,
    val previewImageUrl: String? = null,
    val previewMessageId: String? = null,
    val previewFileId: String? = null,
)

@Immutable
public data class ChatCalendarLoadResult(
    val days: List<ChatCalendarDaySummary>,
    val isAuthoritative: Boolean,
    val error: String? = null,
)

public enum class ChatCalendarDayState {
    ACTIVE_WITH_MEDIA,
    ACTIVE_TEXT_ONLY,
    FALLBACK_TAPPABLE,
    DISABLED,
    FUTURE,
}

@Immutable
public data class ChatCalendarDayCell(
    val epochDay: Long,
    val dayOfMonth: Int,
    val state: ChatCalendarDayState,
    val summary: ChatCalendarDaySummary? = null,
    val isToday: Boolean = false,
    val isFocused: Boolean = false,
) {
    public val isClickable: Boolean
        get() = state == ChatCalendarDayState.ACTIVE_WITH_MEDIA ||
            state == ChatCalendarDayState.ACTIVE_TEXT_ONLY ||
            state == ChatCalendarDayState.FALLBACK_TAPPABLE
}

@Immutable
public data class ChatCalendarMonthModel(
    val year: Int,
    val month: Int,
    val headerLabel: String,
    val leadingEmptyCells: Int,
    val days: List<ChatCalendarDayCell>,
    val activeDayCount: Int,
    val totalMessageCount: Int,
) {
    public val key: String get() = "$year-$month"
    public val rowCount: Int get() = (leadingEmptyCells + days.size + 6) / 7
}

public object ChatCalendarPolicy {
    private val MIN_VALID_EPOCH_DAY: Long = LocalDate.of(2000, 1, 1).toEpochDay()
    private const val MAX_GENERATED_MONTHS: Int = 240
    public const val DEFAULT_FALLBACK_MONTHS: Int = 12

    public fun isCalendarPreviewPhoto(file: MessageFile): Boolean {
        if (!file.isImage || file.url.isBlank()) return false
        if (file.isFace) return false
        if (file.picSubType == 1 || file.picSubType == 7) return false
        return true
    }

    public fun pickPreviewImage(files: List<MessageFile>): MessageFile? {
        for (file in files) {
            if (isCalendarPreviewPhoto(file)) return file
        }
        return null
    }

    public fun summarizeMessages(
        messages: List<Message>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<ChatCalendarDaySummary> {
        if (messages.isEmpty()) return emptyList()
        class MutableDay(
            val epochDay: Long,
            var firstMessageId: String,
            var firstTime: Long,
            var count: Int,
            var previewImageUrl: String? = null,
            var previewMessageId: String? = null,
            var previewFileId: String? = null,
            var previewTime: Long = Long.MIN_VALUE,
        )

        val map = HashMap<Long, MutableDay>()
        for (msg in messages) {
            if (msg.deleted || msg.time <= 0L || msg.id.isBlank() || msg.id.startsWith("pending-")) continue
            val day = ChatDateFormatter.epochDayOf(msg.time, zoneId)
            val preview = pickPreviewImage(msg.files)
            val existing = map[day]
            if (existing == null) {
                map[day] = MutableDay(
                    epochDay = day,
                    firstMessageId = msg.id,
                    firstTime = msg.time,
                    count = 1,
                    previewImageUrl = preview?.url,
                    previewMessageId = if (preview != null) msg.id else null,
                    previewFileId = preview?.fid?.takeIf { it.isNotBlank() },
                    previewTime = if (preview != null) msg.time else Long.MIN_VALUE,
                )
            } else {
                existing.count += 1
                if (msg.time < existing.firstTime ||
                    (msg.time == existing.firstTime && msg.id < existing.firstMessageId)
                ) {
                    existing.firstTime = msg.time
                    existing.firstMessageId = msg.id
                }
                if (preview != null && msg.time >= existing.previewTime) {
                    existing.previewImageUrl = preview.url
                    existing.previewMessageId = msg.id
                    existing.previewFileId = preview.fid?.takeIf { it.isNotBlank() }
                    existing.previewTime = msg.time
                }
            }
        }
        return map.values
            .sortedBy { it.epochDay }
            .map { d ->
                ChatCalendarDaySummary(
                    epochDay = d.epochDay,
                    firstMessageId = d.firstMessageId,
                    firstTime = d.firstTime,
                    count = d.count,
                    previewImageUrl = d.previewImageUrl,
                    previewMessageId = d.previewMessageId,
                    previewFileId = d.previewFileId,
                )
            }
    }

    /**
     * Merges a primary day list (e.g. authoritative Bridge calendar) with a secondary list
     * (e.g. local SQLite cache or in-memory live messages).
     */
    public fun mergeDaySummaries(
        primary: List<ChatCalendarDaySummary>,
        secondary: List<ChatCalendarDaySummary>,
        preferPrimaryCounts: Boolean = true,
    ): List<ChatCalendarDaySummary> {
        if (primary.isEmpty()) return secondary.sortedBy { it.epochDay }
        if (secondary.isEmpty()) return primary.sortedBy { it.epochDay }
        val merged = LinkedHashMap<Long, ChatCalendarDaySummary>(primary.size + secondary.size)
        for (item in primary) {
            merged[item.epochDay] = item
        }
        for (extra in secondary) {
            val cur = merged[extra.epochDay]
            if (cur == null) {
                merged[extra.epochDay] = extra
            } else {
                val useExtraFirst = extra.firstMessageId.isNotBlank() && (
                    cur.firstMessageId.isBlank() ||
                        (!preferPrimaryCounts && extra.firstTime > 0L && (cur.firstTime <= 0L || extra.firstTime < cur.firstTime))
                    )
                val firstId = if (useExtraFirst) extra.firstMessageId else cur.firstMessageId
                val firstTime = if (useExtraFirst) extra.firstTime else cur.firstTime
                val count = if (preferPrimaryCounts) maxOf(cur.count, extra.count) else maxOf(cur.count, extra.count)
                val previewUrl = cur.previewImageUrl?.takeIf { it.isNotBlank() }
                    ?: extra.previewImageUrl?.takeIf { it.isNotBlank() }
                val previewMsgId = if (!cur.previewImageUrl.isNullOrBlank()) cur.previewMessageId else extra.previewMessageId
                val previewFid = if (!cur.previewImageUrl.isNullOrBlank()) cur.previewFileId else extra.previewFileId
                merged[extra.epochDay] = ChatCalendarDaySummary(
                    epochDay = cur.epochDay,
                    firstMessageId = firstId,
                    firstTime = firstTime,
                    count = count,
                    previewImageUrl = previewUrl,
                    previewMessageId = previewMsgId,
                    previewFileId = previewFid,
                )
            }
        }
        return merged.values.sortedBy { it.epochDay }
    }

    /**
     * Builds calendar month models ordered **newest month first** (index 0 = latest month),
     * designed for `LazyColumn(reverseLayout = true)` so the current month sits at the bottom
     * and scrolling upward navigates into earlier months.
     */
    public fun buildMonthsDescending(
        daysByEpochDay: Map<Long, ChatCalendarDaySummary>,
        isAuthoritative: Boolean,
        todayEpochDay: Long,
        focusedEpochDay: Long? = null,
        fallbackMinMonths: Int = DEFAULT_FALLBACK_MONTHS,
    ): List<ChatCalendarMonthModel> {
        val todayDate = LocalDate.ofEpochDay(todayEpochDay)
        val latestMonth = YearMonth.from(todayDate)
        val validActiveDays = daysByEpochDay.keys.filter { it >= MIN_VALID_EPOCH_DAY && it <= todayEpochDay }
        val earliestActiveEpochDay = validActiveDays.minOrNull()
        val validFocusedEpochDay = focusedEpochDay?.takeIf { it >= MIN_VALID_EPOCH_DAY && it <= todayEpochDay }

        var earliestMonth = when {
            earliestActiveEpochDay != null -> {
                val minDay = if (validFocusedEpochDay != null) {
                    minOf(earliestActiveEpochDay, validFocusedEpochDay)
                } else {
                    earliestActiveEpochDay
                }
                YearMonth.from(LocalDate.ofEpochDay(minDay))
            }
            validFocusedEpochDay != null -> YearMonth.from(LocalDate.ofEpochDay(validFocusedEpochDay))
            else -> latestMonth
        }

        if (!isAuthoritative) {
            val fallbackFloor = latestMonth.minusMonths((fallbackMinMonths - 1).coerceAtLeast(0).toLong())
            if (fallbackFloor.isBefore(earliestMonth)) {
                earliestMonth = fallbackFloor
            }
        }

        val hardFloor = latestMonth.minusMonths((MAX_GENERATED_MONTHS - 1).toLong())
        if (earliestMonth.isBefore(hardFloor)) {
            earliestMonth = hardFloor
        }
        if (earliestMonth.isAfter(latestMonth)) {
            earliestMonth = latestMonth
        }

        val months = ArrayList<ChatCalendarMonthModel>()
        var cursor = latestMonth
        while (!cursor.isBefore(earliestMonth)) {
            val firstDay = cursor.atDay(1)
            val leadingEmpty = firstDay.dayOfWeek.value - 1 // Monday = 0 .. Sunday = 6
            val length = cursor.lengthOfMonth()
            val cells = ArrayList<ChatCalendarDayCell>(length)
            var activeCount = 0
            var totalMsgs = 0
            for (dayNum in 1..length) {
                val date = cursor.atDay(dayNum)
                val epochDay = date.toEpochDay()
                val summary = daysByEpochDay[epochDay]
                val state = when {
                    epochDay > todayEpochDay -> ChatCalendarDayState.FUTURE
                    summary != null && !summary.previewImageUrl.isNullOrBlank() ->
                        ChatCalendarDayState.ACTIVE_WITH_MEDIA
                    summary != null -> ChatCalendarDayState.ACTIVE_TEXT_ONLY
                    !isAuthoritative -> ChatCalendarDayState.FALLBACK_TAPPABLE
                    else -> ChatCalendarDayState.DISABLED
                }
                if (summary != null && epochDay <= todayEpochDay) {
                    activeCount += 1
                    totalMsgs += summary.count.coerceAtLeast(0)
                }
                cells.add(
                    ChatCalendarDayCell(
                        epochDay = epochDay,
                        dayOfMonth = dayNum,
                        state = state,
                        summary = summary,
                        isToday = epochDay == todayEpochDay,
                        isFocused = validFocusedEpochDay != null && epochDay == validFocusedEpochDay,
                    ),
                )
            }
            months.add(
                ChatCalendarMonthModel(
                    year = cursor.year,
                    month = cursor.monthValue,
                    headerLabel = ChatDateFormatter.formatMonthHeader(cursor.year, cursor.monthValue),
                    leadingEmptyCells = leadingEmpty,
                    days = cells,
                    activeDayCount = activeCount,
                    totalMessageCount = totalMsgs,
                ),
            )
            cursor = cursor.minusMonths(1)
        }
        return months
    }

    public fun availableYears(months: List<ChatCalendarMonthModel>): List<Int> {
        if (months.isEmpty()) return emptyList()
        val years = ArrayList<Int>()
        var lastYear = Int.MIN_VALUE
        for (m in months) {
            if (m.year != lastYear) {
                years.add(m.year)
                lastYear = m.year
            }
        }
        return years
    }

    public fun findMonthIndexForEpochDay(
        months: List<ChatCalendarMonthModel>,
        epochDay: Long,
    ): Int {
        if (months.isEmpty()) return -1
        val date = LocalDate.ofEpochDay(epochDay)
        return months.indexOfFirst { it.year == date.year && it.month == date.monthValue }
    }

    public fun findMonthIndexForYear(
        months: List<ChatCalendarMonthModel>,
        year: Int,
    ): Int = months.indexOfFirst { it.year == year }

    public fun resolveInMemoryDateJumpMessageId(
        messages: List<Message>,
        targetEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String? {
        var bestId: String? = null
        var bestTime = Long.MAX_VALUE
        for (msg in messages) {
            if (msg.deleted || msg.time <= 0L || msg.id.isBlank() || msg.id.startsWith("pending-")) continue
            if (ChatDateFormatter.epochDayOf(msg.time, zoneId) == targetEpochDay) {
                if (msg.time < bestTime || (msg.time == bestTime && (bestId == null || msg.id < bestId))) {
                    bestTime = msg.time
                    bestId = msg.id
                }
            }
        }
        return bestId
    }
}
