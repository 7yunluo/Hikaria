// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ai

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Immutable
data class DueBriefingSlot(
    val task: AiBriefingTask,
    val slotKey: String,
    val scheduledAtMs: Long,
)

@Immutable
data class AiBriefingPresetTemplate(
    val id: String,
    val title: String,
    val hour: Int,
    val minute: Int,
    val daysOfWeek: List<Int>,
    val lookbackMode: AiBriefingLookbackMode,
    val detailLevel: AiSummaryDetailLevel,
    val customFocus: String,
)

val DEFAULT_AI_BRIEFING_PRESETS: List<AiBriefingPresetTemplate> = listOf(
    AiBriefingPresetTemplate(
        id = "morning",
        title = "AI 早报",
        hour = 8,
        minute = 30,
        daysOfWeek = emptyList(),
        lookbackMode = AiBriefingLookbackMode.SINCE_LAST,
        detailLevel = AiSummaryDetailLevel.CONCISE,
        customFocus = "汇总昨晚到今早各群重要动态、通知、链接资源和提及我的内容",
    ),
    AiBriefingPresetTemplate(
        id = "evening",
        title = "AI 晚报",
        hour = 22,
        minute = 0,
        daysOfWeek = emptyList(),
        lookbackMode = AiBriefingLookbackMode.SINCE_LAST,
        detailLevel = AiSummaryDetailLevel.CONCISE,
        customFocus = "盘点今天群聊里的核心讨论、重要结论、有趣分享与待办事项",
    ),
    AiBriefingPresetTemplate(
        id = "weekend",
        title = "周末精选",
        hour = 10,
        minute = 0,
        daysOfWeek = listOf(6, 7),
        lookbackMode = AiBriefingLookbackMode.LAST_7D,
        detailLevel = AiSummaryDetailLevel.DETAILED,
        customFocus = "梳理本周精华讨论、干货链接、活动安排与关键决定",
    ),
)

object AiBriefingSchedulePolicy {

    private const val ON_TIME_POLL_GRACE_MS = 5 * 60_000L
    private const val MAX_SINCE_LAST_SPAN_MS = 7L * 24L * 3600_000L
    private const val DEFAULT_FIRST_RUN_SPAN_MS = 24L * 3600_000L
    private val DATE_KEY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    fun buildSlotKey(date: LocalDate, hour: Int, minute: Int): String =
        String.format(Locale.US, "%s_%02d:%02d", date.format(DATE_KEY_FMT), hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun matchesDayOfWeek(daysOfWeek: List<Int>, dayOfWeek: DayOfWeek): Boolean {
        if (daysOfWeek.isEmpty()) return true
        return dayOfWeek.value in daysOfWeek
    }

    /**
     * 查找当前时刻应当触发（含休眠/未启动后的补发窗口）的简报时间槽；
     * 优先检查今天，再检查昨天（处理跨零点的补发窗口）。
     */
    fun findDueSlot(
        task: AiBriefingTask,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): DueBriefingSlot? {
        if (!task.enabled) return null
        val hour = task.hour.coerceIn(0, 23)
        val minute = task.minute.coerceIn(0, 59)
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val maxLagMs = if (task.catchUpHours <= 0) {
            ON_TIME_POLL_GRACE_MS
        } else {
            maxOf(ON_TIME_POLL_GRACE_MS, task.catchUpHours.toLong() * 3600_000L)
        }

        val candidates = listOf(today, today.minusDays(1L))
        for (date in candidates) {
            if (!matchesDayOfWeek(task.daysOfWeek, date.dayOfWeek)) continue
            val slotKey = buildSlotKey(date, hour, minute)
            if (slotKey == task.lastRunSlotKey) continue
            val scheduledAtMs = date.atTime(hour, minute).atZone(zoneId).toInstant().toEpochMilli()
            val lagMs = nowMs - scheduledAtMs
            if (lagMs < 0L) continue
            if (lagMs <= maxLagMs) {
                return DueBriefingSlot(
                    task = task,
                    slotKey = slotKey,
                    scheduledAtMs = scheduledAtMs,
                )
            }
        }
        return null
    }

    fun nextScheduledTimeLabel(
        task: AiBriefingTask,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (!task.enabled) return "已暂停"
        val hour = task.hour.coerceIn(0, 23)
        val minute = task.minute.coerceIn(0, 59)
        val timeText = String.format(Locale.US, "%02d:%02d", hour, minute)
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        for (offset in 0L..7L) {
            val date = today.plusDays(offset)
            if (!matchesDayOfWeek(task.daysOfWeek, date.dayOfWeek)) continue
            val slotKey = buildSlotKey(date, hour, minute)
            val triggerMs = date.atTime(hour, minute).atZone(zoneId).toInstant().toEpochMilli()
            if (triggerMs > nowMs && slotKey != task.lastRunSlotKey) {
                val dayPrefix = when (offset) {
                    0L -> "今天"
                    1L -> "明天"
                    2L -> "后天"
                    else -> weekdayShortLabel(date.dayOfWeek.value)
                }
                return "$dayPrefix $timeText"
            }
        }
        return timeText
    }

    fun computeLookbackStartMs(
        task: AiBriefingTask,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long = when (task.lookbackMode) {
        AiBriefingLookbackMode.SINCE_LAST -> {
            if (task.lastCoveredUntilMs in 1L until nowMs) {
                maxOf(task.lastCoveredUntilMs, nowMs - MAX_SINCE_LAST_SPAN_MS)
            } else {
                nowMs - DEFAULT_FIRST_RUN_SPAN_MS
            }
        }

        AiBriefingLookbackMode.LAST_12H -> nowMs - 12L * 3600_000L
        AiBriefingLookbackMode.LAST_24H -> nowMs - 24L * 3600_000L
        AiBriefingLookbackMode.TODAY -> LocalDate.now(zoneId).atStartOfDay(zoneId).toInstant().toEpochMilli()
        AiBriefingLookbackMode.LAST_7D -> nowMs - 7L * 24L * 3600_000L
    }

    fun resolveTargetRooms(
        task: AiBriefingTask,
        allRooms: List<Room>,
        excludedRoomIds: Set<Long>,
        lookbackStartMs: Long,
    ): List<Room> {
        val visible = allRooms.filter { !AiAssistantIds.isAiAssistantRoom(it.roomId) && it.roomId !in excludedRoomIds }
        return when (task.scopeMode) {
            AiBriefingScopeMode.SELECTED_ROOMS -> {
                val wanted = task.roomIds.toSet()
                if (wanted.isEmpty()) emptyList()
                else visible.filter { it.roomId in wanted }
            }

            AiBriefingScopeMode.PINNED_ROOMS -> visible.filter { it.isPinned }
            AiBriefingScopeMode.UNMUTED_ROOMS -> visible.filter { !it.isMuted && !it.isBlockedGroup }
            AiBriefingScopeMode.ALL_ACTIVE -> visible.filter { !it.isBlockedGroup && it.utime >= lookbackStartMs }
        }
            .sortedByDescending { it.utime }
            .take(MAX_ROOMS_PER_BRIEFING)
    }

    fun formatDaysSummary(daysOfWeek: List<Int>): String {
        val clean = daysOfWeek.filter { it in 1..7 }.distinct().sorted()
        return when {
            clean.isEmpty() || clean.size == 7 -> "每天"
            clean == listOf(1, 2, 3, 4, 5) -> "工作日"
            clean == listOf(6, 7) -> "周末"
            else -> clean.joinToString("、") { weekdayShortLabel(it) }
        }
    }

    fun weekdayShortLabel(isoDay: Int): String = when (isoDay) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> ""
    }

    const val MAX_ROOMS_PER_BRIEFING = 24
}

data class AiBriefingRoomInput(
    val room: Room,
    val messages: List<Message>,
)

@Immutable
data class AiBriefingOutput(
    val title: String,
    val markdown: String,
    val jumpRefs: List<AiMessageJumpRef> = emptyList(),
    val coveredRoomCount: Int = 0,
    val totalMessageCount: Int = 0,
    val skippedQuiet: Boolean = false,
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val tokensPerSecond: Double = 0.0,
)

class AiBriefingEngine(
    private val chatClient: AiChatClient = AiChatClient(),
) {
    private data class PreparedRoomSection(
        val messageCount: Int,
        val sectionText: String,
    )

    suspend fun generateBriefing(
        modelConfig: AiModelConfig,
        task: AiBriefingTask,
        roomInputs: List<AiBriefingRoomInput>,
        lookbackStartMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        onProgress: suspend (String) -> Unit = {},
    ): Result<AiBriefingOutput> {
        val nonEmptyInputs = roomInputs
            .map { input ->
                val filtered = input.messages.filter { !it.deleted && !it.system && it.time in lookbackStartMs..nowMs }
                input.copy(messages = filtered)
            }
            .filter { it.messages.isNotEmpty() }
            .sortedByDescending { it.messages.size }

        val totalMessages = nonEmptyInputs.sumOf { it.messages.size }
        val spanText = "${formatShortTime(lookbackStartMs, zoneId)} ~ ${formatShortTime(nowMs, zoneId)}"

        if (totalMessages == 0) {
            return Result.success(buildQuietBriefingOutput(task, spanText))
        }

        val globalRefIndex = LinkedHashMap<Int, AiMessageJumpRef>()
        val knownJumpRefs = LinkedHashMap<String, AiMessageJumpRef>()
        val roomSections = ArrayList<String>(nonEmptyInputs.size)
        val customWindow = AiSummaryTimeWindow(startEpochMs = lookbackStartMs, endEpochMs = nowMs)
        var nextGlobalIdx = 1

        for ((roomPos, input) in nonEmptyInputs.withIndex()) {
            val room = input.room
            onProgress("正在整理「${room.roomName}」（${roomPos + 1}/${nonEmptyInputs.size}，${input.messages.size} 条）…")
            val (section, consumedGlobalIdx) = buildRoomBriefingSection(
                modelConfig = modelConfig,
                room = room,
                filteredMessages = input.messages,
                customWindow = customWindow,
                task = task,
                nextGlobalIdxStart = nextGlobalIdx,
                globalRefIndex = globalRefIndex,
                knownJumpRefs = knownJumpRefs,
            )
            nextGlobalIdx += consumedGlobalIdx
            if (section != null) {
                roomSections.add(section)
            }
        }

        return synthesizeBriefing(
            modelConfig = modelConfig,
            task = task,
            spanText = spanText,
            totalMessages = totalMessages,
            roomSections = roomSections,
            globalRefIndex = globalRefIndex,
            knownJumpRefs = knownJumpRefs,
            onProgress = onProgress,
        )
    }

    /**
     * Streaming overload that loads and processes strictly one room's messages at a time via
     * [loadRoomInput], allowing each room's raw message list to be garbage-collected before
     * loading the next room (eliminating upfront multi-room peak retention).
     */
    suspend fun generateBriefing(
        modelConfig: AiModelConfig,
        task: AiBriefingTask,
        roomIds: List<Long>,
        loadRoomInput: suspend (Long) -> AiBriefingRoomInput?,
        lookbackStartMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        onProgress: suspend (String) -> Unit = {},
    ): Result<AiBriefingOutput> {
        val spanText = "${formatShortTime(lookbackStartMs, zoneId)} ~ ${formatShortTime(nowMs, zoneId)}"
        if (roomIds.isEmpty()) {
            return Result.success(buildQuietBriefingOutput(task, spanText))
        }

        val globalRefIndex = LinkedHashMap<Int, AiMessageJumpRef>()
        val knownJumpRefs = LinkedHashMap<String, AiMessageJumpRef>()
        val sectionEntries = ArrayList<PreparedRoomSection>(roomIds.size)
        val customWindow = AiSummaryTimeWindow(startEpochMs = lookbackStartMs, endEpochMs = nowMs)
        var nextGlobalIdx = 1
        var totalMessages = 0

        for ((roomPos, roomId) in roomIds.withIndex()) {
            val input = loadRoomInput(roomId) ?: continue
            val filtered = input.messages.filter { !it.deleted && !it.system && it.time in lookbackStartMs..nowMs }
            if (filtered.isEmpty()) continue
            totalMessages += filtered.size
            val room = input.room
            onProgress("正在整理「${room.roomName}」（${roomPos + 1}/${roomIds.size}，${filtered.size} 条）…")
            val (section, consumedGlobalIdx) = buildRoomBriefingSection(
                modelConfig = modelConfig,
                room = room,
                filteredMessages = filtered,
                customWindow = customWindow,
                task = task,
                nextGlobalIdxStart = nextGlobalIdx,
                globalRefIndex = globalRefIndex,
                knownJumpRefs = knownJumpRefs,
            )
            nextGlobalIdx += consumedGlobalIdx
            if (section != null) {
                sectionEntries.add(PreparedRoomSection(messageCount = filtered.size, sectionText = section))
            }
        }

        if (totalMessages == 0) {
            return Result.success(buildQuietBriefingOutput(task, spanText))
        }
        val orderedSections = sectionEntries
            .sortedByDescending { it.messageCount }
            .map { it.sectionText }

        return synthesizeBriefing(
            modelConfig = modelConfig,
            task = task,
            spanText = spanText,
            totalMessages = totalMessages,
            roomSections = orderedSections,
            globalRefIndex = globalRefIndex,
            knownJumpRefs = knownJumpRefs,
            onProgress = onProgress,
        )
    }

    private fun buildQuietBriefingOutput(
        task: AiBriefingTask,
        spanText: String,
    ): AiBriefingOutput = if (task.skipWhenQuiet) {
        AiBriefingOutput(
            title = task.title,
            markdown = "",
            coveredRoomCount = 0,
            totalMessageCount = 0,
            skippedQuiet = true,
        )
    } else {
        AiBriefingOutput(
            title = task.title,
            markdown = "### ${task.title}\n\n> 时段：$spanText\n\n本时段关注的聊天风平浪静，暂无新消息。",
            coveredRoomCount = 0,
            totalMessageCount = 0,
            skippedQuiet = false,
        )
    }

    private suspend fun buildRoomBriefingSection(
        modelConfig: AiModelConfig,
        room: Room,
        filteredMessages: List<Message>,
        customWindow: AiSummaryTimeWindow,
        task: AiBriefingTask,
        nextGlobalIdxStart: Int,
        globalRefIndex: MutableMap<Int, AiMessageJumpRef>,
        knownJumpRefs: MutableMap<String, AiMessageJumpRef>,
    ): Pair<String?, Int> {
        val prepared = AiMessageSummaryEngine.prepareTranscript(
            roomName = room.roomName,
            isGroup = room.isGroup,
            messages = filteredMessages,
            range = AiSummaryRange.CUSTOM_TIME,
            customTimeWindow = customWindow,
        )
        if (prepared.refs.isEmpty()) return null to 0

        // 消息量较大的群先用分块总结压缩，小群直接附原文带全局引用索引
        if (prepared.chunks.size > 1 || prepared.refs.size > COMPACT_ROOM_MESSAGE_THRESHOLD) {
            var consumedIdx = 0
            val roomDigest = compressLargeRoom(
                modelConfig = modelConfig,
                room = room,
                prepared = prepared,
                task = task,
                knownJumpRefs = knownJumpRefs,
            ).getOrElse { err ->
                val tailRefs = prepared.refs.takeLast(60)
                consumedIdx = tailRefs.size
                // 单个大群压缩失败时降级截取最近消息，避免整份简报中断
                buildCompactRoomSection(
                    room = room,
                    refs = tailRefs,
                    nextGlobalIdxStart = nextGlobalIdxStart,
                    globalRefIndex = globalRefIndex,
                    knownJumpRefs = knownJumpRefs,
                ).plus("\n（注：完整分块压缩异常：${err.message?.take(60)}，已取近期记录）")
            }
            val header = "### 会话：${room.roomName}（${if (room.isGroup) "群聊" else "私聊"}，共 ${prepared.refs.size} 条，已预提炼）\n$roomDigest"
            return header to consumedIdx
        }

        val section = buildCompactRoomSection(
            room = room,
            refs = prepared.refs,
            nextGlobalIdxStart = nextGlobalIdxStart,
            globalRefIndex = globalRefIndex,
            knownJumpRefs = knownJumpRefs,
        )
        val header = "### 会话：${room.roomName}（${if (room.isGroup) "群聊" else "私聊"}，共 ${prepared.refs.size} 条）\n$section"
        return header to prepared.refs.size
    }

    private suspend fun synthesizeBriefing(
        modelConfig: AiModelConfig,
        task: AiBriefingTask,
        spanText: String,
        totalMessages: Int,
        roomSections: List<String>,
        globalRefIndex: Map<Int, AiMessageJumpRef>,
        knownJumpRefs: MutableMap<String, AiMessageJumpRef>,
        onProgress: suspend (String) -> Unit,
    ): Result<AiBriefingOutput> {
        if (roomSections.isEmpty()) {
            return Result.success(
                AiBriefingOutput(
                    title = task.title,
                    markdown = "",
                    skippedQuiet = task.skipWhenQuiet,
                ),
            )
        }

        onProgress("正在汇总 ${roomSections.size} 个会话，生成「${task.title}」…")
        val sysPrompt = buildBriefingSystemPrompt(task.detailLevel)
        val userPrompt = buildBriefingUserPrompt(
            task = task,
            spanText = spanText,
            totalRooms = roomSections.size,
            totalMessages = totalMessages,
            roomSections = roomSections,
        )
        val turnRes = chatClient.streamAgentTurn(
            config = modelConfig,
            systemPrompt = sysPrompt,
            turns = listOf(AiChatTurn(role = AiChatTurnRole.USER, text = userPrompt)),
            tools = emptyList(),
            temperature = 0.35,
            maxTokens = null,
            onDelta = {},
        ).getOrElse { err ->
            return Result.failure(err)
        }
        val rawMarkdown = turnRes.text
        val usedInputTokens = if (turnRes.inputTokens > 0) {
            turnRes.inputTokens
        } else {
            AiAssistantAgent.estimateTextTokens(sysPrompt) + AiAssistantAgent.estimateTextTokens(userPrompt) + 12
        }
        val usedOutputTokens = if (turnRes.outputTokens > 0) {
            turnRes.outputTokens
        } else {
            AiAssistantAgent.estimateTextTokens(rawMarkdown) + AiAssistantAgent.estimateTextTokens(turnRes.reasoningText)
        }
        val speedMs = when {
            turnRes.generationDurationMs >= 80L -> turnRes.generationDurationMs
            turnRes.durationMs > 0L -> turnRes.durationMs
            else -> 0L
        }
        val tps = if (usedOutputTokens > 0 && speedMs > 0L) {
            val rawTps = usedOutputTokens.toDouble() / (speedMs.toDouble() / 1000.0)
            kotlin.math.round(rawTps.coerceIn(0.1, 9999.0) * 10.0) / 10.0
        } else {
            0.0
        }

        val linkedMarkdown = rewriteBriefingCitations(
            rawMarkdown = rawMarkdown,
            globalRefIndex = globalRefIndex,
            knownJumpRefs = knownJumpRefs,
        )
        val extractedRefs = AiAssistantAgent.extractJumpRefsFromMarkdown(linkedMarkdown, knownJumpRefs)

        return Result.success(
            AiBriefingOutput(
                title = task.title,
                markdown = linkedMarkdown,
                jumpRefs = extractedRefs,
                coveredRoomCount = roomSections.size,
                totalMessageCount = totalMessages,
                skippedQuiet = false,
                inputTokens = usedInputTokens,
                outputTokens = usedOutputTokens,
                tokensPerSecond = tps,
            ),
        )
    }

    private suspend fun compressLargeRoom(
        modelConfig: AiModelConfig,
        room: Room,
        prepared: AiSummaryPreparedInput,
        task: AiBriefingTask,
        knownJumpRefs: MutableMap<String, AiMessageJumpRef>,
    ): Result<String> = runCatching {
        val prompt = if (prepared.chunks.size <= 1) {
            AiMessageSummaryEngine.buildUserPrompt(prepared = prepared, focusHint = task.customFocus)
        } else {
            val mapSys = AiMessageSummaryEngine.buildChunkMapSystemPrompt(task.detailLevel)
            val mapped = prepared.chunks.map { chunk ->
                val text = chatClient.streamChatCompletion(
                    config = modelConfig,
                    systemPrompt = mapSys,
                    userPrompt = AiMessageSummaryEngine.buildChunkMapUserPrompt(prepared, chunk, task.customFocus),
                    temperature = 0.25,
                    maxTokens = null,
                    onDelta = {},
                ).getOrThrow()
                chunk to text
            }
            AiMessageSummaryEngine.buildMergeReduceUserPrompt(prepared, mapped, task.customFocus, task.detailLevel)
        }
        val rawDigest = chatClient.streamChatCompletion(
            config = modelConfig,
            systemPrompt = AiMessageSummaryEngine.buildSystemPrompt(task.detailLevel),
            userPrompt = prompt,
            temperature = 0.3,
            maxTokens = null,
            onDelta = {},
        ).getOrThrow()

        CITATION_TAG_REGEX.replace(rawDigest) { m ->
            val localIdx = m.groupValues[1].toIntOrNull()
            val ref = localIdx?.let { prepared.refByIndex[it] }
            if (ref != null) {
                val url = AiAssistantIds.buildJumpUrl(room.roomId, ref.messageId)
                knownJumpRefs.putIfAbsent(
                    "${room.roomId}:${ref.messageId}",
                    AiMessageJumpRef(
                        roomId = room.roomId,
                        roomName = room.roomName,
                        messageId = ref.messageId,
                        label = "${room.roomName} · ${ref.senderName}",
                        preview = ref.snippet.take(80),
                    ),
                )
                "[${room.roomName}·${ref.senderName}]($url)"
            } else {
                ""
            }
        }
    }

    private fun buildCompactRoomSection(
        room: Room,
        refs: List<AiSummaryMessageRef>,
        nextGlobalIdxStart: Int,
        globalRefIndex: MutableMap<Int, AiMessageJumpRef>,
        knownJumpRefs: MutableMap<String, AiMessageJumpRef>,
    ): String = buildString {
        var idx = nextGlobalIdxStart
        for (ref in refs) {
            val jumpRef = AiMessageJumpRef(
                roomId = room.roomId,
                roomName = room.roomName,
                messageId = ref.messageId,
                label = "${room.roomName} · ${ref.senderName}",
                preview = ref.snippet.take(80),
            )
            globalRefIndex[idx] = jumpRef
            knownJumpRefs.putIfAbsent("${room.roomId}:${ref.messageId}", jumpRef)
            append("[#").append(idx).append("] ")
            if (ref.timeText.isNotBlank()) append(ref.timeText).append(' ')
            append(ref.senderName).append("：").append(ref.snippet.take(220)).append('\n')
            idx++
        }
    }

    companion object {
        private const val COMPACT_ROOM_MESSAGE_THRESHOLD = 90
        private val SHORT_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US)
        private val CITATION_TAG_REGEX = Regex("\\[#(\\d+)]")

        internal fun rewriteBriefingCitations(
            rawMarkdown: String,
            globalRefIndex: Map<Int, AiMessageJumpRef>,
            knownJumpRefs: MutableMap<String, AiMessageJumpRef>,
        ): String = CITATION_TAG_REGEX.replace(rawMarkdown) { match ->
            val idx = match.groupValues[1].toIntOrNull()
            val ref = idx?.let { globalRefIndex[it] }
            if (ref != null) {
                val url = AiAssistantIds.buildJumpUrl(ref.roomId, ref.messageId)
                knownJumpRefs.putIfAbsent("${ref.roomId}:${ref.messageId}", ref)
                val shortLabel = ref.roomName.take(10).ifBlank { "定位" }
                "[$shortLabel·#$idx]($url)"
            } else {
                match.value
            }
        }

        private fun buildBriefingSystemPrompt(detailLevel: AiSummaryDetailLevel): String {
            val densityRule = if (detailLevel == AiSummaryDetailLevel.DETAILED) {
                "详细模式：按会话与话题充分展开关键过程、不同观点、资源链接与决定，但依然跳过纯水群寒暄。"
            } else {
                "精简模式：高信息密度，每个话题控制在 1~2 句直击结论，过滤纯水群与无意义刷屏。"
            }
            return """
你是 Hikaria 内置 AI 简报编辑官，负责把多路群聊与私聊的增量消息整理成一份易读、克制、有跳转证据的中文 Markdown 简报。
要求：
1. $densityRule
2. 推荐结构：
   - 开头一行摘要（包含简报标题、覆盖时段、活跃会话与消息总数）
   - `## 核心速览`（3~5 条跨群最值得看的重点）
   - `## 分会话动态`（按会话分组，没营养的水群可合并一句话略过）
   - 如有明确的链接资源、活动时间或待办事项，单独补充 `## 链接与待办`
3. 跳转引用规范：
   - 对于原文里的 `[#数字]` 编号，仅在**关键结论/核心发言**后附上对应 `[#数字]`（整份简报精选 4~12 个关键点即可，切勿每句话都贴）。
   - 对于已预提炼段落中现成的 `[名称](hikaria://jump/...)` 链接，如需引用请原样保留，严禁篡改链接地址。
4. 严禁编造输入中不存在的事实、链接或编号。
            """.trimIndent()
        }

        private fun buildBriefingUserPrompt(
            task: AiBriefingTask,
            spanText: String,
            totalRooms: Int,
            totalMessages: Int,
            roomSections: List<String>,
        ): String = buildString {
            append("简报名称：").append(task.title).append('\n')
            append("统计时段：").append(spanText).append('\n')
            append("覆盖会话：").append(totalRooms).append(" 个，共 ").append(totalMessages).append(" 条新消息\n")
            if (task.customFocus.isNotBlank()) {
                append("用户特别关注点：").append(task.customFocus.trim()).append('\n')
            }
            append("\n以下是各会话的消息记录与预提炼内容：\n\n")
            for (section in roomSections) {
                append(section).append("\n\n")
            }
            append("请输出最终的中文 Markdown 简报：")
        }

        private fun formatShortTime(epochMs: Long, zoneId: ZoneId): String =
            Instant.ofEpochMilli(epochMs).atZone(zoneId).format(SHORT_TIME_FMT)
    }
}
