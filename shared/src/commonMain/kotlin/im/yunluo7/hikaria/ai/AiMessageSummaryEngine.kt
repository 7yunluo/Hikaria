// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ai

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class AiSummaryRange(
    val label: String,
) {
    FROM_UNREAD("从未读开始"),
    TODAY("当天"),
    LAST_24_HOURS("近 24 小时"),
    THIS_WEEK("本周"),
    CUSTOM_TIME("自选时间"),
}

enum class AiSummaryDetailLevel(
    val label: String,
) {
    CONCISE("精简"),
    DETAILED("详细"),
}

@Immutable
data class AiSummaryTimeWindow(
    val startEpochMs: Long,
    val endEpochMs: Long,
) {
    val isValid: Boolean get() = startEpochMs > 0L && endEpochMs >= startEpochMs
}

@Immutable
data class AiSummaryUnreadContext(
    val unreadCount: Int,
    val anchorMessageId: String? = null,
) {
    val hasUnread: Boolean get() = unreadCount > 0
}

@Immutable
data class AiSummaryLoadedSource(
    val messages: List<Message>,
    val unreadContext: AiSummaryUnreadContext? = null,
    val customTimeWindow: AiSummaryTimeWindow? = null,
)

@Immutable
data class AiSummaryMessageRef(
    val index: Int,
    val messageId: String,
    val senderName: String,
    val timeText: String,
    val snippet: String,
    val timeMs: Long,
)

@Immutable
data class AiSummaryImageCandidate(
    val refIndex: Int,
    val roomId: Long,
    val messageId: String,
    val senderName: String,
    val timeText: String,
    val file: MessageFile,
    val imageOrderInMessage: Int,
)

@Immutable
data class AiSummaryChunk(
    val chunkIndex: Int,
    val totalChunks: Int,
    val transcript: String,
    val messageCount: Int,
    val timeSpanLabel: String,
    val imageCandidates: List<AiSummaryImageCandidate> = emptyList(),
)

@Immutable
class AiSummaryPreparedInput(
    val roomName: String,
    val isGroup: Boolean,
    val range: AiSummaryRange,
    val refs: List<AiSummaryMessageRef>,
    val refByIndex: Map<Int, AiSummaryMessageRef>,
    val chunks: List<AiSummaryChunk>,
    transcript: String = "",
    val timeSpanLabel: String,
    val totalCandidates: Int,
    val imageCandidates: List<AiSummaryImageCandidate> = emptyList(),
) {
    private val explicitTranscript: String = transcript

    @Transient
    private var cachedTranscript: String? = if (transcript.isNotEmpty()) transcript else null

    /**
     * Full transcript text. When [chunks] has multiple entries and no explicit transcript was
     * pre-materialized, computes and caches the joined transcript lazily on first read to avoid
     * doubling transcript heap during multi-chunk summarization.
     */
    val transcript: String
        get() {
            cachedTranscript?.let { return it }
            val computed = when (chunks.size) {
                0 -> ""
                1 -> chunks[0].transcript
                else -> buildString(chunks.sumOf { it.transcript.length + 1 }) {
                    for (i in chunks.indices) {
                        if (i > 0) append('\n')
                        append(chunks[i].transcript)
                    }
                }
            }
            cachedTranscript = computed
            return computed
        }

    internal val hasMaterializedTranscript: Boolean
        get() = cachedTranscript != null

    fun copy(
        roomName: String = this.roomName,
        isGroup: Boolean = this.isGroup,
        range: AiSummaryRange = this.range,
        refs: List<AiSummaryMessageRef> = this.refs,
        refByIndex: Map<Int, AiSummaryMessageRef> = this.refByIndex,
        chunks: List<AiSummaryChunk> = this.chunks,
        transcript: String = this.explicitTranscript,
        timeSpanLabel: String = this.timeSpanLabel,
        totalCandidates: Int = this.totalCandidates,
        imageCandidates: List<AiSummaryImageCandidate> = this.imageCandidates,
    ): AiSummaryPreparedInput = AiSummaryPreparedInput(
        roomName = roomName,
        isGroup = isGroup,
        range = range,
        refs = refs,
        refByIndex = refByIndex,
        chunks = chunks,
        transcript = transcript,
        timeSpanLabel = timeSpanLabel,
        totalCandidates = totalCandidates,
        imageCandidates = imageCandidates,
    )

    operator fun component1(): String = roomName
    operator fun component2(): Boolean = isGroup
    operator fun component3(): AiSummaryRange = range
    operator fun component4(): List<AiSummaryMessageRef> = refs
    operator fun component5(): Map<Int, AiSummaryMessageRef> = refByIndex
    operator fun component6(): List<AiSummaryChunk> = chunks
    operator fun component7(): String = transcript
    operator fun component8(): String = timeSpanLabel
    operator fun component9(): Int = totalCandidates
    operator fun component10(): List<AiSummaryImageCandidate> = imageCandidates

    private fun computeTranscriptHashWithoutAllocation(): Int {
        if (explicitTranscript.isNotEmpty()) return explicitTranscript.hashCode()
        return when (chunks.size) {
            0 -> 0
            1 -> chunks[0].transcript.hashCode()
            else -> {
                var h = 0
                for (i in chunks.indices) {
                    if (i > 0) h = 31 * h + '\n'.code
                    val t = chunks[i].transcript
                    for (j in t.indices) {
                        h = 31 * h + t[j].code
                    }
                }
                h
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiSummaryPreparedInput) return false
        if (roomName != other.roomName ||
            isGroup != other.isGroup ||
            range != other.range ||
            refs != other.refs ||
            refByIndex != other.refByIndex ||
            chunks != other.chunks ||
            timeSpanLabel != other.timeSpanLabel ||
            totalCandidates != other.totalCandidates ||
            imageCandidates != other.imageCandidates
        ) {
            return false
        }
        if (explicitTranscript.isEmpty() && other.explicitTranscript.isEmpty()) return true
        if (explicitTranscript == other.explicitTranscript) return true
        return transcript == other.transcript
    }

    override fun hashCode(): Int {
        var result = roomName.hashCode()
        result = 31 * result + isGroup.hashCode()
        result = 31 * result + range.hashCode()
        result = 31 * result + refs.hashCode()
        result = 31 * result + refByIndex.hashCode()
        result = 31 * result + chunks.hashCode()
        result = 31 * result + computeTranscriptHashWithoutAllocation()
        result = 31 * result + timeSpanLabel.hashCode()
        result = 31 * result + totalCandidates
        result = 31 * result + imageCandidates.hashCode()
        return result
    }

    override fun toString(): String =
        "AiSummaryPreparedInput(roomName=$roomName, isGroup=$isGroup, range=$range, refs=${refs.size}, chunks=${chunks.size}, timeSpanLabel=$timeSpanLabel, totalCandidates=$totalCandidates)"
}

enum class AiSummaryTaskPhase {
    IDLE,
    COLLECTING,
    STREAMING,
    COMPLETED,
    STOPPED,
    FAILED,
}

@Immutable
data class AiSummaryRoomState(
    val roomId: Long,
    val roomName: String = "",
    val range: AiSummaryRange = AiSummaryRange.TODAY,
    val detailLevel: AiSummaryDetailLevel = AiSummaryDetailLevel.CONCISE,
    val includeImages: Boolean = false,
    val focusHint: String = "",
    val customStartText: String = "",
    val customEndText: String = "",
    val modelName: String = "",
    val phase: AiSummaryTaskPhase = AiSummaryTaskPhase.IDLE,
    val statusDetail: String = "",
    val rawMarkdown: String = "",
    val refByIndex: Map<Int, AiSummaryMessageRef> = emptyMap(),
    val messageCount: Int = 0,
    val attachedImageCount: Int = 0,
    val timeSpanLabel: String = "",
    val errorMessage: String? = null,
    val hasUnseenCompletion: Boolean = false,
    val hasRoomListNotice: Boolean = false,
    val updatedAtMs: Long = 0L,
) {
    val isRunning: Boolean
        get() = phase == AiSummaryTaskPhase.COLLECTING || phase == AiSummaryTaskPhase.STREAMING

    val hasContent: Boolean
        get() = rawMarkdown.isNotBlank()

    val shouldShowStatusBanner: Boolean
        get() = isRunning || (hasUnseenCompletion && (phase == AiSummaryTaskPhase.COMPLETED || phase == AiSummaryTaskPhase.FAILED))

    val shouldShowRoomListNotice: Boolean
        get() = hasRoomListNotice && (phase == AiSummaryTaskPhase.COMPLETED || phase == AiSummaryTaskPhase.FAILED)
}

object AiForwardSummaryKey {
    fun of(resId: String, fileName: String = "MultiMsg"): String {
        val cleanRes = resId.trim()
        val cleanFile = fileName.trim().ifEmpty { "MultiMsg" }
        return "$cleanRes|$cleanFile"
    }

    fun of(card: ForwardCardInfo): String = of(card.resId, card.fileName)
}

@Immutable
data class AiForwardSummaryState(
    val summaryKey: String,
    val resId: String,
    val fileName: String = "MultiMsg",
    val nestedFileName: String = "",
    val fallbackResId: String = "",
    val title: String = "聊天记录",
    val sourceRoomId: Long = 0L,
    val sourceRoomName: String = "",
    val detailLevel: AiSummaryDetailLevel = AiSummaryDetailLevel.CONCISE,
    val includeImages: Boolean = false,
    val focusHint: String = "",
    val modelName: String = "",
    val phase: AiSummaryTaskPhase = AiSummaryTaskPhase.IDLE,
    val statusDetail: String = "",
    val rawMarkdown: String = "",
    val messageCount: Int = 0,
    val nestedForwardCount: Int = 0,
    val maxDepth: Int = 0,
    val attachedImageCount: Int = 0,
    val timeSpanLabel: String = "",
    val errorMessage: String? = null,
    val hasUnseenCompletion: Boolean = false,
    val hasRoomListNotice: Boolean = false,
    val updatedAtMs: Long = 0L,
) {
    val isRunning: Boolean
        get() = phase == AiSummaryTaskPhase.COLLECTING || phase == AiSummaryTaskPhase.STREAMING

    val hasContent: Boolean
        get() = rawMarkdown.isNotBlank()

    val shouldShowStatusBanner: Boolean
        get() = isRunning || (hasUnseenCompletion && (phase == AiSummaryTaskPhase.COMPLETED || phase == AiSummaryTaskPhase.FAILED))

    val shouldShowRoomListNotice: Boolean
        get() = hasRoomListNotice && (phase == AiSummaryTaskPhase.COMPLETED || phase == AiSummaryTaskPhase.FAILED)

    fun toForwardCard(): ForwardCardInfo = ForwardCardInfo(
        resId = resId,
        fileName = fileName.ifBlank { "MultiMsg" },
        nestedFileName = nestedFileName,
        fallbackResId = fallbackResId,
        title = title.ifBlank { "聊天记录" },
    )
}

@Immutable
data class AiForwardSummaryRequest(
    val card: ForwardCardInfo,
    val sourceRoomId: Long = 0L,
    val sourceRoomName: String = "",
    val autoStart: Boolean = false,
)

sealed interface AiForwardSummaryEntry {
    val depth: Int

    data class SectionStart(
        override val depth: Int,
        val title: String,
        val senderName: String,
        val timeMs: Long,
    ) : AiForwardSummaryEntry

    data class SectionEnd(
        override val depth: Int,
        val title: String,
    ) : AiForwardSummaryEntry

    data class Msg(
        override val depth: Int,
        val message: Message,
    ) : AiForwardSummaryEntry

    data class UnexpandedForward(
        override val depth: Int,
        val title: String,
        val senderName: String,
        val timeMs: Long,
        val reason: String,
    ) : AiForwardSummaryEntry
}

data class AiForwardSummaryTree(
    val title: String,
    val entries: List<AiForwardSummaryEntry>,
    val messageCount: Int,
    val nestedForwardCount: Int,
    val maxDepth: Int,
)

sealed interface AiSummaryInlinePart {
    @Immutable
    data class Plain(val text: String) : AiSummaryInlinePart

    @Immutable
    data class Bold(val text: String) : AiSummaryInlinePart

    @Immutable
    data class Code(val text: String) : AiSummaryInlinePart

    @Immutable
    data class Citation(val ref: AiSummaryMessageRef) : AiSummaryInlinePart
}

sealed interface AiSummaryBlock {
    @Immutable
    data class Heading(
        val level: Int,
        val text: String,
    ) : AiSummaryBlock

    @Immutable
    data class BulletItem(
        val parts: List<AiSummaryInlinePart>,
        val refs: List<AiSummaryMessageRef>,
        val indentLevel: Int = 0,
    ) : AiSummaryBlock

    @Immutable
    data class Paragraph(
        val parts: List<AiSummaryInlinePart>,
        val refs: List<AiSummaryMessageRef>,
    ) : AiSummaryBlock
}

@Immutable
data class AiSummaryDocument(
    val blocks: List<AiSummaryBlock>,
    val referencedRefs: List<AiSummaryMessageRef>,
)

object AiSummaryTimeCodec {
    private val FMT_MD_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.getDefault())
    private val FULL_DATE_TIME_REGEX = Regex(
        """^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})\s+(\d{1,2})[:：](\d{1,2})(?:[:：](\d{1,2}))?$""",
    )
    private val MONTH_DAY_TIME_REGEX = Regex(
        """^(\d{1,2})[-/.](\d{1,2})\s+(\d{1,2})[:：](\d{1,2})(?:[:：](\d{1,2}))?$""",
    )
    private val TIME_ONLY_REGEX = Regex("""^(\d{1,2})[:：](\d{1,2})(?:[:：](\d{1,2}))?$""")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun formatInput(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = Instant.ofEpochMilli(epochMs).atZone(zoneId).format(FMT_MD_HM)

    fun defaultCustomRangeTexts(
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Pair<String, String> {
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val startZdt = nowZdt.toLocalDate().atStartOfDay(zoneId)
        return startZdt.format(FMT_MD_HM) to nowZdt.format(FMT_MD_HM)
    }

    fun shiftFormattedTime(
        rawText: String,
        deltaMinutes: Long,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val baseMs = parseTimestamp(rawText, isEndBoundary = false, nowMs = nowMs, zoneId = zoneId) ?: nowMs
        return formatInput(baseMs + deltaMinutes * 60_000L, zoneId)
    }

    fun parseWindow(
        startText: String,
        endText: String,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Result<AiSummaryTimeWindow> {
        val startMs = parseTimestamp(startText, isEndBoundary = false, nowMs = nowMs, zoneId = zoneId)
            ?: return Result.failure(IllegalArgumentException("开始时间格式无效，请使用 MM-dd HH:mm（例如 12-30 09:00）"))
        val endMs = parseTimestamp(endText, isEndBoundary = true, nowMs = nowMs, zoneId = zoneId)
            ?: return Result.failure(IllegalArgumentException("结束时间格式无效，请使用 MM-dd HH:mm（例如 12-31 18:00）"))
        if (endMs < startMs) {
            return Result.failure(IllegalArgumentException("结束时间不能早于开始时间"))
        }
        return Result.success(AiSummaryTimeWindow(startEpochMs = startMs, endEpochMs = endMs))
    }

    internal fun parseTimestamp(
        raw: String,
        isEndBoundary: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        val trimmed = raw.trim().replace(WHITESPACE_REGEX, " ")
        if (trimmed.isEmpty()) return null
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)

        FULL_DATE_TIME_REGEX.matchEntire(trimmed)?.let { m ->
            val year = m.groupValues[1].toIntOrNull() ?: return null
            val month = m.groupValues[2].toIntOrNull() ?: return null
            val day = m.groupValues[3].toIntOrNull() ?: return null
            val hour = m.groupValues[4].toIntOrNull() ?: return null
            val minute = m.groupValues[5].toIntOrNull() ?: return null
            val hasSec = m.groupValues[6].isNotEmpty()
            val sec = if (hasSec) (m.groupValues[6].toIntOrNull() ?: return null) else if (isEndBoundary) 59 else 0
            val nano = if (!hasSec && isEndBoundary) 999_000_000 else 0
            return toEpochMsOrNull(year, month, day, hour, minute, sec, nano, zoneId)
        }

        MONTH_DAY_TIME_REGEX.matchEntire(trimmed)?.let { m ->
            val month = m.groupValues[1].toIntOrNull() ?: return null
            val day = m.groupValues[2].toIntOrNull() ?: return null
            val hour = m.groupValues[3].toIntOrNull() ?: return null
            val minute = m.groupValues[4].toIntOrNull() ?: return null
            val hasSec = m.groupValues[5].isNotEmpty()
            val sec = if (hasSec) (m.groupValues[5].toIntOrNull() ?: return null) else if (isEndBoundary) 59 else 0
            val nano = if (!hasSec && isEndBoundary) 999_000_000 else 0
            val thisYear = nowZdt.year
            val candidate = toEpochMsOrNull(thisYear, month, day, hour, minute, sec, nano, zoneId)
            // If omitting year near New Year produces a timestamp > 24h in the future, infer previous year.
            if (candidate != null && candidate <= nowMs + 24L * 3600_000L) {
                return candidate
            }
            val prevYearCandidate = toEpochMsOrNull(thisYear - 1, month, day, hour, minute, sec, nano, zoneId)
            return prevYearCandidate ?: candidate
        }

        TIME_ONLY_REGEX.matchEntire(trimmed)?.let { m ->
            val hour = m.groupValues[1].toIntOrNull() ?: return null
            val minute = m.groupValues[2].toIntOrNull() ?: return null
            val hasSec = m.groupValues[3].isNotEmpty()
            val sec = if (hasSec) (m.groupValues[3].toIntOrNull() ?: return null) else if (isEndBoundary) 59 else 0
            val nano = if (!hasSec && isEndBoundary) 999_000_000 else 0
            return toEpochMsOrNull(nowZdt.year, nowZdt.monthValue, nowZdt.dayOfMonth, hour, minute, sec, nano, zoneId)
        }

        return null
    }

    private fun toEpochMsOrNull(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int,
        nano: Int,
        zoneId: ZoneId,
    ): Long? = runCatching {
        LocalDateTime.of(year, month, day, hour, minute, second, nano)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
    }.getOrNull()
}

object AiMessageSummaryEngine {

    const val MAX_IMAGES_SINGLE_PASS: Int = 12
    const val MAX_IMAGES_PER_CHUNK: Int = 8
    const val MAX_IMAGE_PAYLOAD_BYTES_PER_REQUEST: Int = 2_400_000

    private const val DEFAULT_CHUNK_MAX_CHARS = 42_000
    private const val MAX_SINGLE_MESSAGE_CHARS = 600
    private const val MAX_SNIPPET_CHARS = 72

    private val FMT_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val FMT_MD: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd", Locale.getDefault())
    private val FMT_MD_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.getDefault())
    private val WHITESPACE_REGEX: Regex = Regex("\\s+")

    fun defaultRange(unreadContext: AiSummaryUnreadContext?): AiSummaryRange =
        if (unreadContext?.hasUnread == true) AiSummaryRange.FROM_UNREAD else AiSummaryRange.TODAY

    fun activeRoomListNotices(states: Collection<AiSummaryRoomState>): List<AiSummaryRoomState> =
        states
            .filter { it.shouldShowRoomListNotice }
            .sortedByDescending { it.updatedAtMs }

    fun activeForwardSummaryNotices(states: Collection<AiForwardSummaryState>): List<AiForwardSummaryState> =
        states
            .filter { it.shouldShowRoomListNotice }
            .sortedByDescending { it.updatedAtMs }

    fun prepareForwardTranscript(
        tree: AiForwardSummaryTree,
        chunkMaxChars: Int = DEFAULT_CHUNK_MAX_CHARS,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): AiSummaryPreparedInput {
        val refs = ArrayList<AiSummaryMessageRef>()
        val refByIndex = LinkedHashMap<Int, AiSummaryMessageRef>()
        val allImageCandidates = ArrayList<AiSummaryImageCandidate>()
        data class ForwardLine(
            val refIndex: Int,
            val text: String,
            val timeMs: Long,
            val images: List<AiSummaryImageCandidate>,
        )
        val lines = ArrayList<ForwardLine>()
        var idx = 1

        fun fmtShortEpoch(raw: Long): String {
            val ms = if (raw in 1L..9_999_999_999L) raw * 1000L else raw
            if (ms <= 0L) return ""
            return Instant.ofEpochMilli(ms).atZone(zoneId).format(FMT_MD_HM)
        }

        for (entry in tree.entries) {
            val indent = if (entry.depth > 0) "  ".repeat(entry.depth.coerceAtMost(6)) else ""
            when (entry) {
                is AiForwardSummaryEntry.SectionStart -> {
                    val tStr = fmtShortEpoch(entry.timeMs).let { if (it.isNotEmpty()) " $it" else "" }
                    lines.add(
                        ForwardLine(
                            refIndex = 0,
                            text = "${indent}━━ [嵌套转发 L${entry.depth}] 《${entry.title}》（由 ${entry.senderName}$tStr 转发）━━",
                            timeMs = entry.timeMs,
                            images = emptyList(),
                        ),
                    )
                }

                is AiForwardSummaryEntry.SectionEnd -> {
                    lines.add(
                        ForwardLine(
                            refIndex = 0,
                            text = "${indent}━━ [嵌套转发 L${entry.depth} 结束] ━━",
                            timeMs = 0L,
                            images = emptyList(),
                        ),
                    )
                }

                is AiForwardSummaryEntry.UnexpandedForward -> {
                    val tStr = fmtShortEpoch(entry.timeMs).let { if (it.isNotEmpty()) "$it " else "" }
                    lines.add(
                        ForwardLine(
                            refIndex = 0,
                            text = "${indent}$tStr${entry.senderName}: [嵌套转发 《${entry.title}》 · ${entry.reason}]",
                            timeMs = entry.timeMs,
                            images = emptyList(),
                        ),
                    )
                }

                is AiForwardSummaryEntry.Msg -> {
                    val msg = entry.message
                    if (msg.deleted || msg.system) continue
                    val body = formatMessageBodyForPrompt(msg)
                    if (body.isBlank()) continue
                    val sender = resolveSenderLabel(msg)
                    val timeMs = if (msg.time in 1L..9_999_999_999L) msg.time * 1000L else msg.time
                    val timeText = fmtShortEpoch(timeMs).ifEmpty { msg.timestamp.trim() }
                    val snippet = buildMessageSnippet(msg, body)
                    val ref = AiSummaryMessageRef(
                        index = idx,
                        messageId = msg.id.ifBlank { "fwd_$idx" },
                        senderName = sender,
                        timeText = timeText,
                        snippet = snippet,
                        timeMs = timeMs,
                    )
                    refs.add(ref)
                    refByIndex[idx] = ref

                    val msgImages = collectNonStickerImages(msg, idx, sender, timeText)
                    allImageCandidates.addAll(msgImages)

                    lines.add(
                        ForwardLine(
                            refIndex = idx,
                            text = "${indent}[#$idx] ${if (timeText.isNotEmpty()) "$timeText " else ""}$sender: $body",
                            timeMs = timeMs,
                            images = msgImages,
                        ),
                    )
                    idx++
                }
            }
        }

        val validTimes = refs.mapNotNull { it.timeMs.takeIf { t -> t > 0L } }
        val timeSpanLabel = if (validTimes.isNotEmpty()) {
            "${fmtShortEpoch(validTimes.min())} ~ ${fmtShortEpoch(validTimes.max())}"
        } else {
            ""
        }

        val safeChunkLimit = chunkMaxChars.coerceAtLeast(4_000)
        val rawChunks = ArrayList<List<ForwardLine>>()
        var cur = ArrayList<ForwardLine>()
        var curChars = 0
        for (line in lines) {
            val len = line.text.length + 1
            if (cur.isNotEmpty() && curChars + len > safeChunkLimit) {
                rawChunks.add(cur)
                cur = ArrayList()
                curChars = 0
            }
            cur.add(line)
            curChars += len
        }
        if (cur.isNotEmpty()) rawChunks.add(cur)

        val chunks = rawChunks.mapIndexed { ci, chunkLines ->
            val ts = chunkLines.mapNotNull { it.timeMs.takeIf { t -> t > 0L } }
            val span = if (ts.isNotEmpty()) {
                "${fmtShortEpoch(ts.min())} ~ ${fmtShortEpoch(ts.max())}"
            } else {
                ""
            }
            AiSummaryChunk(
                chunkIndex = ci + 1,
                totalChunks = rawChunks.size,
                transcript = chunkLines.joinToString("\n") { it.text },
                messageCount = chunkLines.count { it.refIndex > 0 },
                timeSpanLabel = span,
                imageCandidates = chunkLines.flatMap { it.images },
            )
        }

        return AiSummaryPreparedInput(
            roomName = tree.title.ifBlank { "聊天记录" },
            isGroup = true,
            range = AiSummaryRange.TODAY,
            refs = refs,
            refByIndex = refByIndex,
            chunks = chunks,
            transcript = "",
            timeSpanLabel = timeSpanLabel,
            totalCandidates = tree.messageCount,
            imageCandidates = allImageCandidates,
        )
    }

    fun buildForwardSystemPrompt(
        detailLevel: AiSummaryDetailLevel = AiSummaryDetailLevel.CONCISE,
        nestedForwardCount: Int = 0,
        maxDepth: Int = 0,
    ): String {
        val densityRule = if (detailLevel == AiSummaryDetailLevel.DETAILED) {
            "详细模式：充分梳理各方发言脉络、核心论据、嵌套转发中的关键上下文、资源链接与最终结论，跳过纯水群寒暄。"
        } else {
            "精简模式：高度凝练，每个要点用 1~2 句直击核心结论与关键信息，过滤无意义寒暄。"
        }
        val hierarchyRule = if (nestedForwardCount > 0) {
            "输入包含 $nestedForwardCount 个多级嵌套合并转发（最深 $maxDepth 层，已用缩进和「━━ [嵌套转发 Lx] ━━」标明层级），请理清外层讨论与内层转发内容的因果/引用关系，不要混淆层级。"
        } else {
            "输入是一条合并转发的聊天记录，请客观准确地提炼讨论主线。"
        }
        return listOf(
            "你是 Hikaria 的合并转发记录总结助手，请将给定合并转发内容整理为清晰易读的中文 Markdown 总结。",
            "1. $densityRule",
            "2. $hierarchyRule",
            "3. 推荐结构：`## 总体概览`、`## 主要内容`（按话题或脉络分点）、如有明确结论/待办/资源补充 `## 结论与链接`。",
            "4. 正文中不要输出 `[#编号]` 样式的标签，也不要编造输入中未出现的事实。",
        ).joinToString("\n")
    }

    fun buildForwardUserPrompt(
        tree: AiForwardSummaryTree,
        prepared: AiSummaryPreparedInput,
        focusHint: String = "",
        attachedImageCount: Int = 0,
    ): String {
        val nestedLabel = if (tree.nestedForwardCount > 0) {
            "，包含 ${tree.nestedForwardCount} 个嵌套转发（共 ${tree.maxDepth + 1} 层）"
        } else {
            ""
        }
        return buildString {
            append("合并转发标题：").append(tree.title.ifBlank { "聊天记录" }).append('\n')
            if (prepared.timeSpanLabel.isNotBlank()) {
                append("记录时间范围：").append(prepared.timeSpanLabel).append('\n')
            }
            append("共 ").append(prepared.refs.size).append(" 条消息").append(nestedLabel)
            if (attachedImageCount > 0) {
                append("，附带 ").append(attachedImageCount).append(" 张图片")
            }
            append('\n')
            if (focusHint.isNotBlank()) {
                append("特别关注点：").append(focusHint.trim()).append('\n')
            }
            append('\n')
            if (prepared.chunks.isNotEmpty()) {
                for (i in prepared.chunks.indices) {
                    if (i > 0) append('\n')
                    append(prepared.chunks[i].transcript)
                }
            } else {
                append(prepared.transcript)
            }
        }
    }

    fun selectImageCandidatesForRequest(
        candidates: List<AiSummaryImageCandidate>,
        maxCount: Int = MAX_IMAGES_SINGLE_PASS,
    ): List<AiSummaryImageCandidate> {
        if (maxCount <= 0 || candidates.isEmpty()) return emptyList()
        if (candidates.size <= maxCount) return candidates
        if (maxCount == 1) return listOf(candidates.last())
        val selected = ArrayList<AiSummaryImageCandidate>(maxCount)
        val lastIdx = candidates.lastIndex
        var prevIdx = -1
        for (i in 0 until maxCount) {
            val targetIdx = ((i.toLong() * lastIdx.toLong()) / (maxCount - 1L)).toInt()
                .coerceIn(0, lastIdx)
            val actualIdx = if (targetIdx <= prevIdx) (prevIdx + 1).coerceAtMost(lastIdx) else targetIdx
            selected.add(candidates[actualIdx])
            prevIdx = actualIdx
        }
        return selected
    }

    fun buildImageAttachmentLabel(candidate: AiSummaryImageCandidate): String =
        "[图片对应消息 #${candidate.refIndex}，发送者：${candidate.senderName}，时间：${candidate.timeText}]"

    fun emptyHint(range: AiSummaryRange, hasUnread: Boolean): String = when (range) {
        AiSummaryRange.FROM_UNREAD -> if (!hasUnread) {
            "进入当前会话时没有未读消息，可切换为「当天」「近 24 小时」「本周」或「自选时间」"
        } else {
            "未读范围内暂无可供总结的消息"
        }

        AiSummaryRange.TODAY -> "当前会话当天暂无可供总结的消息"
        AiSummaryRange.LAST_24_HOURS -> "当前会话近 24 小时内暂无可供总结的消息"
        AiSummaryRange.THIS_WEEK -> "当前会话本周暂无可供总结的消息"
        AiSummaryRange.CUSTOM_TIME -> "所选时间段内暂无可供总结的消息"
    }

    fun startOfTodayEpochMs(
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        return today.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun startOfThisWeekEpochMs(
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return monday.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun computeCutoffEpochMs(
        range: AiSummaryRange,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        customTimeWindow: AiSummaryTimeWindow? = null,
    ): Long? = when (range) {
        AiSummaryRange.FROM_UNREAD -> null
        AiSummaryRange.TODAY -> startOfTodayEpochMs(nowMs, zoneId)
        AiSummaryRange.LAST_24_HOURS -> nowMs - 24L * 3600_000L
        AiSummaryRange.THIS_WEEK -> startOfThisWeekEpochMs(nowMs, zoneId)
        AiSummaryRange.CUSTOM_TIME -> customTimeWindow?.startEpochMs
    }

    fun prepareTranscript(
        roomName: String,
        isGroup: Boolean,
        messages: List<Message>,
        range: AiSummaryRange,
        unreadContext: AiSummaryUnreadContext? = null,
        customTimeWindow: AiSummaryTimeWindow? = null,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        chunkMaxChars: Int = DEFAULT_CHUNK_MAX_CHARS,
    ): AiSummaryPreparedInput {
        val eligible = MessageWindowReducer.sortAndDedupe(messages)
            .filter { msg ->
                !msg.system &&
                    !msg.deleted &&
                    msg.id.isNotBlank() &&
                    !msg.id.startsWith("pending-")
            }

        val ranged = when (range) {
            AiSummaryRange.FROM_UNREAD -> {
                if (unreadContext == null || !unreadContext.hasUnread) {
                    emptyList()
                } else {
                    val anchorId = unreadContext.anchorMessageId?.trim().orEmpty()
                    val anchorIdx = if (anchorId.isNotEmpty()) {
                        eligible.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, anchorId) }
                    } else {
                        -1
                    }
                    if (anchorIdx >= 0) {
                        eligible.subList(anchorIdx, eligible.size)
                    } else {
                        eligible.takeLast(unreadContext.unreadCount.coerceAtLeast(1))
                    }
                }
            }

            AiSummaryRange.TODAY,
            AiSummaryRange.LAST_24_HOURS,
            AiSummaryRange.THIS_WEEK,
            -> {
                val cutoffMs = computeCutoffEpochMs(range, nowMs, zoneId) ?: Long.MIN_VALUE
                eligible.filter { it.time >= cutoffMs }
            }

            AiSummaryRange.CUSTOM_TIME -> {
                val window = customTimeWindow?.takeIf { it.isValid }
                if (window == null) {
                    emptyList()
                } else {
                    eligible.filter { it.time in window.startEpochMs..window.endEpochMs }
                }
            }
        }

        if (ranged.isEmpty()) {
            return AiSummaryPreparedInput(
                roomName = roomName,
                isGroup = isGroup,
                range = range,
                refs = emptyList(),
                refByIndex = emptyMap(),
                chunks = emptyList(),
                transcript = "",
                timeSpanLabel = "",
                totalCandidates = 0,
            )
        }

        val spansMultipleDays = computeSpansMultipleDays(ranged, zoneId)
        val refs = ArrayList<AiSummaryMessageRef>(ranged.size)
        val refByIndex = LinkedHashMap<Int, AiSummaryMessageRef>(ranged.size)
        val idToIndex = HashMap<String, Int>(ranged.size)
        val formattedLines = ArrayList<String>(ranged.size)
        val imagesByMessagePos = ArrayList<List<AiSummaryImageCandidate>>(ranged.size)
        val allImageCandidates = ArrayList<AiSummaryImageCandidate>()

        for (i in ranged.indices) {
            val index = i + 1
            val msg = ranged[i]
            val body = formatMessageBodyForPrompt(msg)
            val snippet = buildMessageSnippet(msg, body)
            val sender = resolveSenderLabel(msg)
            val timeLabel = formatMessageTime(msg, spansMultipleDays, zoneId)
            val replyRefIndex = msg.replyTo?.messageId?.let { targetId ->
                findMatchingIndex(idToIndex, targetId)
            }
            val replyHint = buildReplyHint(msg, replyRefIndex)
            val ref = AiSummaryMessageRef(
                index = index,
                messageId = msg.id,
                senderName = sender,
                timeText = timeLabel,
                snippet = snippet,
                timeMs = msg.time,
            )
            refs.add(ref)
            refByIndex[index] = ref
            idToIndex[msg.id] = index
            formattedLines.add("[#$index] [$timeLabel] $sender$replyHint: $body")

            val msgImages = collectNonStickerImages(
                msg = msg,
                refIndex = index,
                senderName = sender,
                timeText = timeLabel,
            )
            imagesByMessagePos.add(msgImages)
            if (msgImages.isNotEmpty()) {
                allImageCandidates.addAll(msgImages)
            }
        }

        val safeChunkLimit = chunkMaxChars.coerceAtLeast(1_500)
        val rawChunks = ArrayList<Pair<Int, Int>>()
        var chunkStart = 0
        var chunkChars = 0
        for (i in formattedLines.indices) {
            val lineLen = formattedLines[i].length + 1
            if (i > chunkStart && chunkChars + lineLen > safeChunkLimit) {
                rawChunks.add(chunkStart to i)
                chunkStart = i
                chunkChars = lineLen
            } else {
                chunkChars += lineLen
            }
        }
        rawChunks.add(chunkStart to formattedLines.size)

        val totalChunks = rawChunks.size
        val chunks = rawChunks.mapIndexed { idx, (start, endExclusive) ->
            val sb = StringBuilder()
            val chunkImages = ArrayList<AiSummaryImageCandidate>()
            for (lineIdx in start until endExclusive) {
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(formattedLines[lineIdx])
                val posImages = imagesByMessagePos[lineIdx]
                if (posImages.isNotEmpty()) {
                    chunkImages.addAll(posImages)
                }
            }
            val span = buildTimeSpanLabel(ranged[start], ranged[endExclusive - 1], nowMs, zoneId)
            AiSummaryChunk(
                chunkIndex = idx + 1,
                totalChunks = totalChunks,
                transcript = sb.toString(),
                messageCount = endExclusive - start,
                timeSpanLabel = span,
                imageCandidates = chunkImages,
            )
        }

        // Leave explicit transcript empty so single-chunk returns chunks[0].transcript directly
        // and multi-chunk computes the concatenated transcript lazily only if accessed.
        val timeSpanLabel = buildTimeSpanLabel(ranged.first(), ranged.last(), nowMs, zoneId)
        return AiSummaryPreparedInput(
            roomName = roomName,
            isGroup = isGroup,
            range = range,
            refs = refs,
            refByIndex = refByIndex,
            chunks = chunks,
            transcript = "",
            timeSpanLabel = timeSpanLabel,
            totalCandidates = ranged.size,
            imageCandidates = allImageCandidates,
        )
    }

    fun buildSystemPrompt(
        detailLevel: AiSummaryDetailLevel = AiSummaryDetailLevel.CONCISE,
    ): String = when (detailLevel) {
        AiSummaryDetailLevel.CONCISE -> """
你是一名嵌入在聊天客户端中的消息总结助手。请阅读提供的聊天记录，输出简明扼要、高信息密度的精简中文总结，方便用户快速扫完重点。

格式与引用要求（务必严格遵守）：
1. 每条消息前面都有唯一编号，例如 [#12]。
2. 仅在最关键的讨论起点或核心结论处标注 [#编号]，方便用户点击直接跳转回原消息。
3. 严格控制篇幅与引用数量（宁简勿繁、宁少勿滥）：
   - 聚焦最核心的 2~5 个话题，合并零碎闲聊，略去重复发言与次要细节；
   - 每个独立话题单独成条，每条控制在 1~2 句话以内；
   - 每条最多标注 1~2 个最具代表性的起点锚点（例如话题发起或最终拍板的那一条）；
   - 严禁把同一段连续讨论的相邻消息逐条列出来（例如不要写 [#10] [#11] [#12] 或 [#73, #74, #76]，只保留最先提起的那一条 [#10] 或 [#73] 即可）；
   - 「总体概览」一般无需标注编号；
   - 只能引用聊天记录中真实存在的 [#编号]，严禁编造编号，也不要输出原始消息 ID。
4. 推荐按以下 Markdown 结构组织（若某项无内容可省略）：
   ### 总体概览
   用 1~2 句话概括这段聊天的核心内容。

   ### 主要话题
   - **话题标题**：一两句话点出讨论重点与结果 [#12]
   - ...

   ### 关键结论与待办
   - 明确的决定、时间节点、链接/文件或待办事项 [#21]
5. 不要输出多余开场白或客套话，直接给出总结内容；如果聊天主要是日常闲聊或表情包刷屏，也请如实简短概括。
""".trimIndent()

        AiSummaryDetailLevel.DETAILED -> """
你是一名嵌入在聊天客户端中的消息总结助手。请阅读提供的聊天记录，输出结构清晰、细节完整、条理分明的中文详细总结，方便用户完整回溯讨论的来龙去脉。

格式与引用要求（务必严格遵守）：
1. 每条消息前面都有唯一编号，例如 [#12]。
2. 在关键讨论起点、重要转折或核心结论处标注 [#编号]，方便用户点击直接跳转回原消息。
3. 细节完整但引用克制：
   - 尽量覆盖全部有实质内容的话题，保留主要参与者的关键观点、分歧理由、具体数据/参数、工具或链接名称、时间节点以及讨论演变与最终结果；
   - 每个独立话题单独成条，复杂话题可使用缩进子要点分层展开；
   - 引用锚点仍需精选（每条或每个子要点最多标注 1~2 个关键节点，严禁把连续讨论的相邻编号逐条列成 [#10] [#11] [#12]，只保留起点或结论锚点即可）；
   - 「总体概览」一般无需标注编号；
   - 只能引用聊天记录中真实存在的 [#编号]，严禁编造编号，也不要输出原始消息 ID。
4. 推荐按以下 Markdown 结构组织（若某项无内容可省略）：
   ### 总体概览
   用 2~3 句话概括这段聊天的背景、主要议题与整体走势。

   ### 话题详述
   - **话题标题**：交代起因与核心讨论脉络 [#12]
     - 关键观点、分歧细节、数据/资源或补充进展 [#25]
   - ...

   ### 关键结论、待办与资源整理
   - 明确的决定、责任人、时间节点、链接/文件/工具清单 [#38]
5. 不要输出多余开场白或客套话，直接给出总结内容；如果聊天主要是日常闲聊或表情包刷屏，也请如实说明主要聊了哪些日常话题。
""".trimIndent()
    }

    fun buildChunkMapSystemPrompt(
        detailLevel: AiSummaryDetailLevel = AiSummaryDetailLevel.CONCISE,
    ): String = when (detailLevel) {
        AiSummaryDetailLevel.CONCISE -> """
你是一名聊天记录分段整理助手。当前收到的是完整聊天记录的其中一个时间切片，请将其提炼为精简的中文要点，供下一步汇总成精简总结。

要求：
1. 仅保留本段最核心的话题、结论、待办与关键资源，省略寒暄、刷屏与次要细节；
2. 每个话题仅保留 1~2 个最具代表性的原始起点编号（如 [#12]），严禁连续罗列相邻编号，严禁修改或编造编号；
3. 输出简洁直接，不要客套话。
""".trimIndent()

        AiSummaryDetailLevel.DETAILED -> """
你是一名聊天记录分段整理助手。当前收到的是完整聊天记录的其中一个时间切片，请将其整理为详实的中文要点，供下一步汇总成完整详细的最终总结。

要求：
1. 按话题完整记录本段所有实质讨论，保留主要参与者的观点、争议、关键数据/参数、链接/文件名称、时间节点与阶段性结果，不要过度删减有效信息；
2. 每个话题/子要点保留 1~2 个最具代表性的原始起点或结论编号（如 [#12]），严禁连续罗列相邻编号，严禁修改或编造编号；
3. 条理清晰直接，不要客套话。
""".trimIndent()
    }

    fun buildUserPrompt(
        prepared: AiSummaryPreparedInput,
        focusHint: String = "",
        attachedImageCount: Int = 0,
    ): String = buildString {
        val chatKind = if (prepared.isGroup) "群聊" else "私聊"
        append("会话名称：").append(prepared.roomName.ifBlank { "当前会话" }).append("（").append(chatKind).append("）\n")
        append("消息数量：共 ").append(prepared.refs.size).append(" 条")
        if (prepared.timeSpanLabel.isNotBlank()) {
            append("（").append(prepared.timeSpanLabel).append("）")
        }
        append('\n')
        if (attachedImageCount > 0) {
            append("附图说明：已随本消息附带 ")
            append(attachedImageCount)
            append(" 张聊天图片（每张图片前均标有对应的 [#编号]），请结合图片中的文字、截图、公告、报错或画面信息融入总结，引用图片内容时可标注对应的 [#编号]。\n")
        }
        val cleanFocus = focusHint.trim()
        if (cleanFocus.isNotEmpty()) {
            append("用户特别关注：").append(cleanFocus).append('\n')
        }
        append("\n聊天记录如下：\n")
        append(prepared.chunks.firstOrNull()?.transcript ?: prepared.transcript)
    }

    fun buildChunkMapUserPrompt(
        prepared: AiSummaryPreparedInput,
        chunk: AiSummaryChunk,
        focusHint: String = "",
        attachedImageCount: Int = 0,
    ): String = buildString {
        val chatKind = if (prepared.isGroup) "群聊" else "私聊"
        append("会话名称：").append(prepared.roomName.ifBlank { "当前会话" }).append("（").append(chatKind).append("）\n")
        append("分段信息：第 ").append(chunk.chunkIndex).append(" / ").append(chunk.totalChunks).append(" 段，")
        append("本段共 ").append(chunk.messageCount).append(" 条消息")
        if (chunk.timeSpanLabel.isNotBlank()) {
            append("（").append(chunk.timeSpanLabel).append("）")
        }
        append('\n')
        if (attachedImageCount > 0) {
            append("附图说明：已随本段附带 ")
            append(attachedImageCount)
            append(" 张聊天图片（每张图片前均标有对应的 [#编号]），请把图片中的关键文字、截图、公告或画面信息整理进要点，并保留对应的 [#编号]。\n")
        }
        val cleanFocus = focusHint.trim()
        if (cleanFocus.isNotEmpty()) {
            append("用户特别关注：").append(cleanFocus).append('\n')
        }
        append("\n本段聊天记录如下：\n")
        append(chunk.transcript)
    }

    fun buildMergeReduceUserPrompt(
        prepared: AiSummaryPreparedInput,
        chunkSummaries: List<Pair<AiSummaryChunk, String>>,
        focusHint: String = "",
        detailLevel: AiSummaryDetailLevel = AiSummaryDetailLevel.CONCISE,
    ): String = buildString {
        val chatKind = if (prepared.isGroup) "群聊" else "私聊"
        append("会话名称：").append(prepared.roomName.ifBlank { "当前会话" }).append("（").append(chatKind).append("）\n")
        append("完整范围：共 ").append(prepared.refs.size).append(" 条消息")
        if (prepared.timeSpanLabel.isNotBlank()) {
            append("（").append(prepared.timeSpanLabel).append("）")
        }
        append("，已按时间拆分为 ").append(chunkSummaries.size).append(" 段整理。\n")
        append("详略要求：").append(detailLevel.label).append('\n')
        val cleanFocus = focusHint.trim()
        if (cleanFocus.isNotEmpty()) {
            append("用户特别关注：").append(cleanFocus).append('\n')
        }
        val mergeInstruction = when (detailLevel) {
            AiSummaryDetailLevel.CONCISE ->
                "\n请将以下各段要点去重并提炼为一份精简干练的最终总结，保留最关键的原始 [#编号]（每条最多 1~2 个，严禁编造新编号）：\n"
            AiSummaryDetailLevel.DETAILED ->
                "\n请将以下各段详细要点去重并整合为一份完整详实的最终总结，充分保留各话题的讨论脉络、主要观点、关键数据与资源清单，并保留各段中出现的关键原始 [#编号]（每条最多 1~2 个，严禁编造新编号）：\n"
        }
        append(mergeInstruction)
        chunkSummaries.forEach { (chunk, summary) ->
            append("\n--- 第 ").append(chunk.chunkIndex).append("/").append(chunk.totalChunks).append(" 段")
            if (chunk.timeSpanLabel.isNotBlank()) {
                append("（").append(chunk.timeSpanLabel).append("，").append(chunk.messageCount).append(" 条）")
            }
            append(" ---\n")
            append(summary.trim()).append('\n')
        }
    }

    private fun computeSpansMultipleDays(messages: List<Message>, zoneId: ZoneId): Boolean {
        var firstDay: LocalDate? = null
        for (m in messages) {
            if (m.time <= 0L) continue
            val day = Instant.ofEpochMilli(m.time).atZone(zoneId).toLocalDate()
            if (firstDay == null) {
                firstDay = day
            } else if (firstDay != day) {
                return true
            }
        }
        return false
    }

    private fun formatMessageTime(msg: Message, includeDate: Boolean, zoneId: ZoneId): String {
        if (msg.time > 0L) {
            val zdt = Instant.ofEpochMilli(msg.time).atZone(zoneId)
            return if (includeDate) zdt.format(FMT_MD_HM) else zdt.format(FMT_HM)
        }
        return msg.timestamp.trim().ifEmpty { "--:--" }
    }

    private fun buildTimeSpanLabel(
        first: Message,
        last: Message,
        nowMs: Long,
        zoneId: ZoneId,
    ): String {
        if (first.time <= 0L || last.time <= 0L) return ""
        val firstZdt = Instant.ofEpochMilli(first.time).atZone(zoneId)
        val lastZdt = Instant.ofEpochMilli(last.time).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        return if (firstZdt.toLocalDate() == lastZdt.toLocalDate()) {
            val dayPrefix = when (firstZdt.toLocalDate()) {
                today -> "今天"
                today.minusDays(1) -> "昨天"
                else -> firstZdt.format(FMT_MD)
            }
            "$dayPrefix ${firstZdt.format(FMT_HM)} ~ ${lastZdt.format(FMT_HM)}"
        } else {
            "${firstZdt.format(FMT_MD_HM)} ~ ${lastZdt.format(FMT_MD_HM)}"
        }
    }

    private fun resolveSenderLabel(msg: Message): String {
        val clean = msg.username.replace('\n', ' ').replace('\r', ' ').trim()
        return clean.ifEmpty {
            if (msg.senderId != 0L) msg.senderId.toString() else "未知成员"
        }
    }

    private fun buildReplyHint(msg: Message, matchedRefIndex: Int?): String {
        val reply = msg.replyTo ?: return ""
        if (matchedRefIndex != null) {
            return "（回复 #$matchedRefIndex）"
        }
        val replyAuthor = reply.username.trim().ifEmpty { "原消息" }
        val replyPreview = ReplyPreviewFormatter.resolve(reply).text.take(28)
        return if (replyPreview.isNotBlank()) {
            "（回复 $replyAuthor：$replyPreview）"
        } else {
            "（回复 $replyAuthor）"
        }
    }

    private fun findMatchingIndex(idToIndex: Map<String, Int>, targetId: String): Int? {
        idToIndex[targetId]?.let { return it }
        for ((knownId, index) in idToIndex) {
            if (MessageIdMatcher.isEquivalent(knownId, targetId)) {
                return index
            }
        }
        return null
    }

    private fun formatMessageBodyForPrompt(msg: Message): String {
        val parts = ArrayList<String>(3)
        val forwardCard = MessageFormatter.parseForwardCard(msg.content, msg.code)
        val richCard = if (forwardCard == null) {
            MessageFormatter.parseRichCard(msg.content, msg.code)
        } else {
            null
        }
        val plainText = collapseWhitespace(MessageFormatter.toPlainPreviewText(msg.content, msg.code))
        if (plainText.isNotEmpty()) {
            parts.add(truncateText(plainText, MAX_SINGLE_MESSAGE_CHARS))
        }

        if (forwardCard != null) {
            val preview = forwardCard.previewLines.take(3).joinToString(" / ") { collapseWhitespace(it) }
            val label = if (preview.isNotEmpty()) {
                "[合并转发: ${forwardCard.title} | $preview]"
            } else {
                "[合并转发: ${forwardCard.title}]"
            }
            if (plainText != forwardCard.title) parts.add(label)
        } else if (richCard != null) {
            val desc = collapseWhitespace(richCard.desc).take(60)
            val cardLabel = buildString {
                append('[').append(richCard.appLabel.ifBlank { "卡片" })
                if (richCard.title.isNotBlank()) append(": ").append(richCard.title)
                if (desc.isNotBlank()) append(" - ").append(desc)
                append(']')
            }
            parts.add(cardLabel)
        }

        val effectiveFiles = MessageFormatter.filterRedundantCardFiles(msg.files, richCard)
        if (effectiveFiles.isNotEmpty()) {
            val mediaLabels = ArrayList<String>(effectiveFiles.size)
            var imageCount = 0
            var stickerCount = 0
            for (file in effectiveFiles) {
                when {
                    file.isImage -> {
                        if (MessageVisualClassifier.isDeclaredSticker(file)) {
                            stickerCount++
                        } else {
                            imageCount++
                        }
                    }

                    file.isVideo -> mediaLabels.add("[视频]")
                    file.isAudio -> {
                        val sec = file.durationSec?.takeIf { it > 0 }
                        mediaLabels.add(if (sec != null) "[语音 ${sec}s]" else "[语音]")
                    }

                    else -> {
                        val fileName = file.name?.trim().orEmpty()
                        mediaLabels.add(if (fileName.isNotEmpty()) "[文件: $fileName]" else "[文件]")
                    }
                }
            }
            if (imageCount > 0) mediaLabels.add(if (imageCount > 1) "[图片×$imageCount]" else "[图片]")
            if (stickerCount > 0) mediaLabels.add(if (stickerCount > 1) "[表情×$stickerCount]" else "[表情]")
            parts.addAll(mediaLabels)
        }

        return parts.joinToString(" ").ifBlank { "[消息]" }
    }

    private fun collectNonStickerImages(
        msg: Message,
        refIndex: Int,
        senderName: String,
        timeText: String,
    ): List<AiSummaryImageCandidate> {
        if (msg.files.isEmpty()) return emptyList()
        val forwardCard = MessageFormatter.parseForwardCard(msg.content, msg.code)
        val richCard = if (forwardCard == null) {
            MessageFormatter.parseRichCard(msg.content, msg.code)
        } else {
            null
        }
        val effectiveFiles = MessageFormatter.filterRedundantCardFiles(msg.files, richCard)
        if (effectiveFiles.isEmpty()) return emptyList()
        val result = ArrayList<AiSummaryImageCandidate>(effectiveFiles.size)
        var imageOrder = 0
        for (file in effectiveFiles) {
            if (!file.isImage) continue
            if (MessageVisualClassifier.isMessageFileSticker(msg, file)) continue
            val isGif = file.type.equals("image/gif", ignoreCase = true) ||
                file.name?.endsWith(".gif", ignoreCase = true) == true
            if (isGif) continue
            val cleanUrl = file.url.trim()
            if (cleanUrl.isEmpty() || cleanUrl.equals("decoding", ignoreCase = true)) continue
            result.add(
                AiSummaryImageCandidate(
                    refIndex = refIndex,
                    roomId = msg.roomId,
                    messageId = msg.id,
                    senderName = senderName,
                    timeText = timeText,
                    file = file,
                    imageOrderInMessage = imageOrder,
                ),
            )
            imageOrder++
        }
        return result
    }

    private fun buildMessageSnippet(msg: Message, promptBody: String): String {
        val resolved = ReplyPreviewFormatter.resolve(ReplyPreview.fromMessage(msg)).text.trim()
        val chosen = if (resolved.isNotBlank() && resolved != "[消息]") resolved else promptBody
        return truncateText(collapseWhitespace(chosen), MAX_SNIPPET_CHARS)
    }

    private fun collapseWhitespace(raw: String): String =
        raw.trim().replace(WHITESPACE_REGEX, " ")

    private fun truncateText(raw: String, maxLen: Int): String =
        if (raw.length <= maxLen) raw else raw.take((maxLen - 1).coerceAtLeast(1)) + "…"
}

object AiSummaryParser {
    private const val MAX_REFS_PER_BLOCK = 2
    private const val BURST_INDEX_GAP = 6
    private const val BURST_TIME_WINDOW_MS = 3L * 60_000L

    private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+?)\s*#*\s*$""")
    private val HEADING_PREFIX_REGEX = Regex("""^#{1,6}\s+""", RegexOption.MULTILINE)
    private val BOLD_INLINE_REGEX = Regex("""\*\*([^*]+)\*\*""")
    private val BULLET_REGEX = Regex("""^(\s*)(?:[-*•+]|(\d+)[.)])\s+(.+)$""")
    private val CITATION_BRACKET_REGEX = Regex(
        """[\[【]\s*#\s*\d+(?:\s*(?:[-~～—–]\s*#?\s*\d+|[,，、;；]\s*#?\s*\d+))*\s*[\]】]""",
    )
    private val CITATION_RANGE_OR_SINGLE_REGEX = Regex("""#?\s*(\d+)(?:\s*[-~～—–]\s*#?\s*(\d+))?""")
    private val INLINE_TOKEN_REGEX = Regex(
        """(\[\[?[^\[\]]*\]\]?|\*\*[^*\n]+\*\*|`[^`\n]+`|[\[【]\s*#\s*\d+(?:\s*(?:[-~～—–]\s*#?\s*\d+|[,，、;；]\s*#?\s*\d+))*\s*[\]】])""",
    )

    fun parse(
        rawMarkdown: String,
        refByIndex: Map<Int, AiSummaryMessageRef>,
    ): AiSummaryDocument {
        if (rawMarkdown.isBlank()) {
            return AiSummaryDocument(emptyList(), emptyList())
        }

        val blocks = ArrayList<AiSummaryBlock>()
        val allRefs = LinkedHashMap<Int, AiSummaryMessageRef>()
        val paragraphLines = ArrayList<String>()

        fun flushParagraph() {
            if (paragraphLines.isEmpty()) return
            val joined = paragraphLines.joinToString("\n").trim()
            paragraphLines.clear()
            if (joined.isEmpty()) return
            val (parts, refs) = parseInline(joined, refByIndex)
            refs.forEach { allRefs[it.index] = it }
            blocks.add(AiSummaryBlock.Paragraph(parts = parts, refs = refs))
        }

        rawMarkdown.replace("\r\n", "\n").split('\n').forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                flushParagraph()
                return@forEach
            }
            if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
                flushParagraph()
                return@forEach
            }
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                flushParagraph()
                val level = headingMatch.groupValues[1].length
                val title = headingMatch.groupValues[2]
                    .replace(BOLD_INLINE_REGEX, "$1")
                    .trim()
                if (title.isNotEmpty()) {
                    blocks.add(AiSummaryBlock.Heading(level = level, text = title))
                }
                return@forEach
            }
            val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
            if (bulletMatch != null) {
                flushParagraph()
                val indentSpaces = bulletMatch.groupValues[1].replace("\t", "  ").length
                val indentLevel = (indentSpaces / 2).coerceIn(0, 2)
                val body = bulletMatch.groupValues[3].trim()
                val (parts, refs) = parseInline(body, refByIndex)
                refs.forEach { allRefs[it.index] = it }
                blocks.add(AiSummaryBlock.BulletItem(parts = parts, refs = refs, indentLevel = indentLevel))
                return@forEach
            }
            paragraphLines.add(trimmed)
        }
        flushParagraph()

        return AiSummaryDocument(
            blocks = blocks,
            referencedRefs = allRefs.values.toList(),
        )
    }

    fun toPlainCopyText(
        rawMarkdown: String,
        refByIndex: Map<Int, AiSummaryMessageRef>,
    ): String {
        if (rawMarkdown.isBlank()) return ""
        return CITATION_BRACKET_REGEX.replace(rawMarkdown) { match ->
            val refs = resolveBracketCitations(match.value, refByIndex)
            if (refs.isEmpty()) {
                ""
            } else {
                refs.joinToString("、", prefix = "（", postfix = "）") { ref ->
                    "${ref.senderName} ${ref.timeText}"
                }
            }
        }.replace(HEADING_PREFIX_REGEX, "")
            .replace(BOLD_INLINE_REGEX, "$1")
            .trim()
    }

    internal fun parseInline(
        text: String,
        refByIndex: Map<Int, AiSummaryMessageRef>,
    ): Pair<List<AiSummaryInlinePart>, List<AiSummaryMessageRef>> {
        val parts = ArrayList<AiSummaryInlinePart>()
        val keptRefs = LinkedHashMap<Int, AiSummaryMessageRef>()
        var cursor = 0
        var lastTokenWasCitation = false

        fun appendPlain(value: String) {
            if (value.isEmpty()) return
            val last = parts.lastOrNull()
            if (last is AiSummaryInlinePart.Plain) {
                parts[parts.lastIndex] = AiSummaryInlinePart.Plain(last.text + value)
            } else {
                parts.add(AiSummaryInlinePart.Plain(value))
            }
        }

        fun trimTrailingSpaceIfCitationCluster() {
            val last = parts.lastOrNull() as? AiSummaryInlinePart.Plain ?: return
            val trimmed = last.text.trimEnd(' ', '\t')
            if (trimmed.isEmpty()) {
                parts.removeAt(parts.lastIndex)
            } else if (trimmed.length != last.text.length) {
                parts[parts.lastIndex] = AiSummaryInlinePart.Plain(trimmed)
            }
        }

        fun isCollapsedIntoExisting(candidate: AiSummaryMessageRef): Boolean {
            if (candidate.index in keptRefs) return true
            for (existing in keptRefs.values) {
                val indexGap = kotlin.math.abs(candidate.index - existing.index)
                if (indexGap <= BURST_INDEX_GAP) {
                    val hasBothTimes = candidate.timeMs > 0L && existing.timeMs > 0L
                    if (!hasBothTimes || kotlin.math.abs(candidate.timeMs - existing.timeMs) <= BURST_TIME_WINDOW_MS) {
                        return true
                    }
                }
            }
            return false
        }

        for (match in INLINE_TOKEN_REGEX.findAll(text)) {
            val between = if (match.range.first > cursor) {
                text.substring(cursor, match.range.first)
            } else {
                ""
            }
            val token = match.value
            val isCitationToken = CITATION_BRACKET_REGEX.matches(token)

            if (isCitationToken && lastTokenWasCitation && between.isBlank()) {
                // Consecutive citation cluster like "[#10] [#11] [#12]": avoid accumulating extra spaces.
            } else if (between.isNotEmpty()) {
                appendPlain(between)
            }

            when {
                isCitationToken -> {
                    val resolved = resolveBracketCitations(token, refByIndex)
                    val emitted = ArrayList<AiSummaryMessageRef>(2)
                    for (ref in resolved) {
                        if (keptRefs.size >= MAX_REFS_PER_BLOCK) break
                        if (isCollapsedIntoExisting(ref)) continue
                        keptRefs[ref.index] = ref
                        emitted.add(ref)
                    }
                    if (emitted.isNotEmpty()) {
                        trimTrailingSpaceIfCitationCluster()
                        emitted.forEach { ref ->
                            parts.add(AiSummaryInlinePart.Citation(ref))
                        }
                    } else if (!lastTokenWasCitation) {
                        trimTrailingSpaceIfCitationCluster()
                    }
                    lastTokenWasCitation = true
                }

                token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                    val inner = token.substring(2, token.length - 2)
                    parts.add(AiSummaryInlinePart.Bold(inner))
                    lastTokenWasCitation = false
                }

                token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                    parts.add(AiSummaryInlinePart.Code(token.substring(1, token.length - 1)))
                    lastTokenWasCitation = false
                }

                else -> {
                    appendPlain(token)
                    lastTokenWasCitation = false
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            appendPlain(text.substring(cursor))
        }
        return parts to keptRefs.values.toList()
    }

    internal fun resolveBracketCitations(
        bracketToken: String,
        refByIndex: Map<Int, AiSummaryMessageRef>,
    ): List<AiSummaryMessageRef> {
        val inner = bracketToken.trim().trimStart('[', '【').trimEnd(']', '】')
        val out = LinkedHashMap<Int, AiSummaryMessageRef>()
        for (m in CITATION_RANGE_OR_SINGLE_REGEX.findAll(inner)) {
            val start = m.groupValues[1].toIntOrNull() ?: continue
            refByIndex[start]?.let { out[start] = it }
        }
        return out.values.toList()
    }
}
