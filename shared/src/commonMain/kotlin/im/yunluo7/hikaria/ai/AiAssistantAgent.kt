// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ai

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class AiToolSummaryOutput(
    val roomId: Long,
    val roomName: String,
    val messageCount: Int,
    val rangeLabel: String,
    val summaryMarkdown: String,
    val jumpRefs: List<AiMessageJumpRef> = emptyList(),
)

data class AiToolSearchOutput(
    val query: String,
    val hits: List<AiSearchMatchItem>,
    val note: String = "",
)

interface AiAssistantToolHost {
    fun listVisibleRooms(excludedRoomIds: Set<Long>): List<Room>

    suspend fun loadRoomMessages(
        roomId: Long,
        startTimeMs: Long?,
        endTimeMs: Long?,
        limit: Int,
    ): List<Message>

    suspend fun summarizeRoom(
        roomId: Long,
        rangePreset: String,
        startTimeMs: Long?,
        endTimeMs: Long?,
        focus: String,
        detailLevel: AiSummaryDetailLevel,
    ): Result<AiToolSummaryOutput>

    suspend fun searchHistory(
        query: String,
        roomIds: List<Long>,
    ): Result<AiToolSearchOutput>

    suspend fun loadMessageContext(
        roomId: Long,
        messageId: String,
        before: Int,
        after: Int,
    ): List<Message>
}

data class AiAssistantRunResult(
    val text: String,
    val reasoningText: String,
    val toolTraces: List<AiToolTraceItem>,
    val jumpRefs: List<AiMessageJumpRef>,
    val modelLabel: String,
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val contextUsedTokens: Int = 0,
    val contextLimitTokens: Int = DEFAULT_AI_CONTEXT_TOKENS,
    val tokensPerSecond: Double = 0.0,
)

class AiAssistantAgent(
    private val chatClient: AiChatClient = AiChatClient(),
) {
    suspend fun runConversation(
        modelConfig: AiModelConfig,
        profile: AiAssistantProfile,
        historyMessages: List<AiAssistantMessage>,
        userText: String,
        userImages: List<AiChatImageAttachment> = emptyList(),
        toolHost: AiAssistantToolHost? = null,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        onTextUpdate: suspend (String) -> Unit = {},
        onReasoningUpdate: suspend (String) -> Unit = {},
        onToolTracesUpdate: suspend (List<AiToolTraceItem>) -> Unit = {},
        drainSteerMessages: () -> List<AiPendingFollowUp> = { emptyList() },
        onSteerInjected: suspend (List<AiPendingFollowUp>) -> Unit = {},
        onPhaseChanged: suspend (executingTools: Boolean) -> Unit = {},
    ): Result<AiAssistantRunResult> {
        val cleanProfile = profile.sanitized()
        val enabledTools = if (toolHost != null) buildEnabledTools(cleanProfile) else emptyList()
        val systemPrompt = buildSystemPrompt(
            profile = cleanProfile,
            hasTools = enabledTools.isNotEmpty(),
            nowMs = nowMs,
            zoneId = zoneId,
        )
        val turns = buildContextTurns(
            historyMessages = historyMessages,
            maxContextTokens = cleanProfile.maxContextTokens,
            latestUserText = userText,
            latestUserImages = userImages,
            systemPromptTokens = estimateTextTokens(systemPrompt),
        ).toMutableList()

        val allToolTraces = ArrayList<AiToolTraceItem>()
        val collectedJumpRefs = LinkedHashMap<String, AiMessageJumpRef>()
        val accumulatedReasoning = StringBuilder()
        val textCoalescer = StreamingTextCoalescer(emit = onTextUpdate)
        val reasoningCoalescer = StreamingTextCoalescer(emit = onReasoningUpdate)
        var toolsAllowedThisRun = enabledTools.isNotEmpty()
        var finalText = ""
        var totalInputTokens = 0
        var totalOutputTokens = 0
        var lastRoundInputTokens = 0
        var lastRoundOutputTokens = 0
        var lastRoundGenDurationMs = 0L
        var lastRoundTotalDurationMs = 0L
        val systemPromptEstimatedTokens = estimateTextTokens(systemPrompt)

        for (round in 0 until MAX_TOOL_ROUNDS) {
            if (round > 0) {
                pruneSupersededToolTurns(turns)
            }
            val preSteer = drainSteerMessages()
            if (preSteer.isNotEmpty()) {
                onSteerInjected(preSteer)
                preSteer.forEach { item ->
                    turns.add(
                        AiChatTurn(
                            role = AiChatTurnRole.USER,
                            text = item.text.ifBlank { "请分析我补充发送的图片" },
                            images = item.images,
                        ),
                    )
                }
            }
            onPhaseChanged(false)
            val activeTools = if (toolsAllowedThisRun) enabledTools else emptyList()
            val roundStreamText = StringBuilder()
            textCoalescer.resetForNextRound()
            val turnResult = chatClient.streamAgentTurn(
                config = modelConfig,
                systemPrompt = systemPrompt,
                turns = turns,
                tools = activeTools,
                temperature = cleanProfile.temperature,
                maxTokens = null,
                onDelta = { delta ->
                    roundStreamText.append(delta)
                    textCoalescer.onAppend(roundStreamText)
                },
                onReasoningDelta = { rDelta ->
                    if (accumulatedReasoning.length < 8000) {
                        val rem = 8000 - accumulatedReasoning.length
                        accumulatedReasoning.append(if (rDelta.length <= rem) rDelta else rDelta.substring(0, rem))
                        reasoningCoalescer.onAppend(accumulatedReasoning)
                    }
                },
            )

            if (turnResult.isFailure) {
                val ex = turnResult.exceptionOrNull()
                if (ex is AiToolsUnsupportedException && toolsAllowedThisRun) {
                    // 当前模型或代理不支持原生 tools 参数，自动降级为纯文本多轮对话重试一次
                    toolsAllowedThisRun = false
                    continue
                }
                textCoalescer.flush(roundStreamText)
                reasoningCoalescer.flush(accumulatedReasoning)
                return Result.failure(ex ?: IllegalStateException("AI 对话请求失败"))
            }

            reasoningCoalescer.flush(accumulatedReasoning)
            val output = turnResult.getOrThrow()
            val roundIn = if (output.inputTokens > 0) {
                output.inputTokens
            } else {
                systemPromptEstimatedTokens + turns.sumOf { estimateTurnTokens(it) }
            }
            val roundOut = if (output.outputTokens > 0) {
                output.outputTokens
            } else {
                estimateTextTokens(output.text) +
                    estimateTextTokens(output.reasoningText) +
                    output.toolCalls.sumOf { estimateTextTokens(it.name) + estimateTextTokens(it.argumentsJson) + 12 }
            }
            totalInputTokens += roundIn
            totalOutputTokens += roundOut
            lastRoundInputTokens = roundIn
            lastRoundOutputTokens = roundOut
            lastRoundGenDurationMs = output.generationDurationMs
            lastRoundTotalDurationMs = output.durationMs

            if (output.toolCalls.isEmpty() || toolHost == null) {
                textCoalescer.flush(roundStreamText)
                val roundText = output.text.ifBlank { roundStreamText.toString().trim() }
                val tailSteer = drainSteerMessages()
                if (tailSteer.isNotEmpty() && round < MAX_TOOL_ROUNDS - 1) {
                    if (roundText.isNotBlank()) {
                        turns.add(AiChatTurn(role = AiChatTurnRole.ASSISTANT, text = roundText))
                    }
                    onSteerInjected(tailSteer)
                    tailSteer.forEach { item ->
                        turns.add(
                            AiChatTurn(
                                role = AiChatTurnRole.USER,
                                text = item.text.ifBlank { "请分析我补充发送的图片" },
                                images = item.images,
                            ),
                        )
                    }
                    textCoalescer.clearAndEmitEmpty()
                    continue
                }
                finalText = roundText
                break
            }

            // 记录助手工具调用轮次
            turns.add(
                AiChatTurn(
                    role = AiChatTurnRole.ASSISTANT,
                    text = output.text,
                    toolCalls = output.toolCalls,
                ),
            )

            // 清空本轮过渡文本，等待最终回答流式输出
            if (roundStreamText.isNotEmpty()) {
                textCoalescer.clearAndEmitEmpty()
            }

            onPhaseChanged(true)
            val excludedIds = cleanProfile.excludedRoomIds.toSet()
            for (call in output.toolCalls) {
                val traceId = "trace_${allToolTraces.size + 1}_${call.id.take(16)}"
                val label = describeToolCall(call.name, call.argumentsJson)
                val runningTrace = AiToolTraceItem(
                    id = traceId,
                    toolName = call.name,
                    label = label,
                    status = AiToolTraceStatus.RUNNING,
                    summary = "正在执行…",
                    durationMs = 0L,
                )
                allToolTraces.add(runningTrace)
                val traceIndex = allToolTraces.lastIndex
                onToolTracesUpdate(allToolTraces.toList())

                val startMs = System.currentTimeMillis()
                val execResult = runCatching {
                    executeToolCall(
                        call = call,
                        profile = cleanProfile,
                        excludedRoomIds = excludedIds,
                        host = toolHost,
                        nowMs = nowMs,
                        zoneId = zoneId,
                        collectedJumpRefs = collectedJumpRefs,
                    )
                }
                val durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                if (execResult.isSuccess) {
                    val outcome = execResult.getOrThrow()
                    allToolTraces[traceIndex] = runningTrace.copy(
                        status = AiToolTraceStatus.DONE,
                        summary = outcome.shortSummary,
                        durationMs = durationMs,
                    )
                    turns.add(
                        AiChatTurn(
                            role = AiChatTurnRole.TOOL,
                            text = outcome.payloadJson,
                            toolCallId = call.id,
                            toolName = call.name,
                        ),
                    )
                } else {
                    val errMsg = execResult.exceptionOrNull()?.message?.take(180) ?: "执行失败"
                    allToolTraces[traceIndex] = runningTrace.copy(
                        status = AiToolTraceStatus.ERROR,
                        summary = errMsg,
                        durationMs = durationMs,
                    )
                    turns.add(
                        AiChatTurn(
                            role = AiChatTurnRole.TOOL,
                            text = JSONObject().put("error", errMsg).toString(),
                            toolCallId = call.id,
                            toolName = call.name,
                        ),
                    )
                }
                onToolTracesUpdate(allToolTraces.toList())
            }
            // 工具批次完成后立即检查用户插话引导，带着已有工具结果进入下一轮思考
            val midSteer = drainSteerMessages()
            if (midSteer.isNotEmpty()) {
                onSteerInjected(midSteer)
                midSteer.forEach { item ->
                    turns.add(
                        AiChatTurn(
                            role = AiChatTurnRole.USER,
                            text = item.text.ifBlank { "请分析我补充发送的图片" },
                            images = item.images,
                        ),
                    )
                }
            }
            onPhaseChanged(false)
        }

        if (finalText.isBlank()) {
            // 达到最大工具轮次仍未收敛时，禁用工具再做一次最终总结输出
            pruneSupersededToolTurns(turns)
            val finalStream = StringBuilder()
            textCoalescer.resetForNextRound()
            val wrapUp = chatClient.streamAgentTurn(
                config = modelConfig,
                systemPrompt = systemPrompt,
                turns = turns + AiChatTurn(
                    role = AiChatTurnRole.USER,
                    text = "请基于以上已获取的工具结果，直接给出清晰完整的最终回答。",
                ),
                tools = emptyList(),
                temperature = cleanProfile.temperature,
                maxTokens = null,
                onDelta = { d ->
                    finalStream.append(d)
                    textCoalescer.onAppend(finalStream)
                },
            )
            textCoalescer.flush(finalStream)
            if (wrapUp.isFailure) {
                return Result.failure(wrapUp.exceptionOrNull() ?: IllegalStateException("AI 生成最终回复失败"))
            }
            val wrapOut = wrapUp.getOrThrow()
            finalText = wrapOut.text.ifBlank { finalStream.toString().trim() }
            val wrapIn = if (wrapOut.inputTokens > 0) {
                wrapOut.inputTokens
            } else {
                systemPromptEstimatedTokens + turns.sumOf { estimateTurnTokens(it) } + 24
            }
            val wrapOutTokens = if (wrapOut.outputTokens > 0) {
                wrapOut.outputTokens
            } else {
                estimateTextTokens(finalText) + estimateTextTokens(wrapOut.reasoningText)
            }
            totalInputTokens += wrapIn
            totalOutputTokens += wrapOutTokens
            lastRoundInputTokens = wrapIn
            lastRoundOutputTokens = wrapOutTokens
            lastRoundGenDurationMs = wrapOut.generationDurationMs
            lastRoundTotalDurationMs = wrapOut.durationMs
        }

        val effectiveSpeedMs = when {
            lastRoundGenDurationMs >= 80L -> lastRoundGenDurationMs
            lastRoundTotalDurationMs > 0L -> lastRoundTotalDurationMs
            else -> 0L
        }
        val tps = if (lastRoundOutputTokens > 0 && effectiveSpeedMs > 0L) {
            val rawTps = lastRoundOutputTokens.toDouble() / (effectiveSpeedMs.toDouble() / 1000.0)
            kotlin.math.round(rawTps.coerceIn(0.1, 9999.0) * 10.0) / 10.0
        } else {
            0.0
        }
        val contextUsed = (lastRoundInputTokens + lastRoundOutputTokens).coerceAtLeast(0)

        val extractedLinks = extractJumpRefsFromMarkdown(finalText, collectedJumpRefs)
        return Result.success(
            AiAssistantRunResult(
                text = finalText,
                reasoningText = accumulatedReasoning.toString().trim(),
                toolTraces = allToolTraces.toList(),
                jumpRefs = extractedLinks,
                modelLabel = modelConfig.model,
                inputTokens = totalInputTokens,
                outputTokens = totalOutputTokens,
                contextUsedTokens = contextUsed,
                contextLimitTokens = cleanProfile.maxContextTokens,
                tokensPerSecond = tps,
            ),
        )
    }

    private data class ToolExecOutcome(
        val shortSummary: String,
        val payloadJson: String,
    )

    private suspend fun executeToolCall(
        call: AiToolCall,
        profile: AiAssistantProfile,
        excludedRoomIds: Set<Long>,
        host: AiAssistantToolHost,
        nowMs: Long,
        zoneId: ZoneId,
        collectedJumpRefs: MutableMap<String, AiMessageJumpRef>,
    ): ToolExecOutcome {
        val args = runCatching { JSONObject(call.argumentsJson.ifBlank { "{}" }) }.getOrElse { JSONObject() }
        val visibleRooms = host.listVisibleRooms(excludedRoomIds)
        val visibleRoomById = visibleRooms.associateBy { it.roomId }

        return when (call.name) {
            TOOL_LIST_CHATS -> {
                if (!profile.allowListChatsTool) throw IllegalStateException("用户已关闭「查看会话列表」工具权限")
                val query = args.optString("query", "").trim().lowercase(Locale.ROOT)
                val onlyUnread = args.optBoolean("only_unread", false)
                val limit = args.optInt("limit", 30).coerceIn(1, 80)
                val filtered = visibleRooms.filter { r ->
                    val matchQuery = query.isEmpty() ||
                        r.roomName.lowercase(Locale.ROOT).contains(query) ||
                        r.roomId.toString().contains(query)
                    val matchUnread = !onlyUnread || r.unreadCount > 0
                    matchQuery && matchUnread
                }.take(limit)
                val arr = JSONArray()
                filtered.forEach { r ->
                    arr.put(
                        JSONObject().apply {
                            put("roomId", r.roomId)
                            put("roomName", r.roomName)
                            put("type", if (r.isGroup) "group" else "private")
                            put("unreadCount", r.unreadCount)
                            put("pinned", r.isPinned)
                            if (r.lastMessage.content.isNotBlank()) {
                                put("lastPreview", r.lastMessage.content.take(80))
                            }
                            if (r.utime > 0L) {
                                put("lastActive", formatDateTime(r.utime, zoneId))
                            }
                        },
                    )
                }
                ToolExecOutcome(
                    shortSummary = "已获取 ${filtered.size} 个会话",
                    payloadJson = JSONObject().put("totalVisible", visibleRooms.size).put("chats", arr).toString(),
                )
            }

            TOOL_GET_CHAT_MESSAGES -> {
                if (!profile.allowReadMessagesTool) throw IllegalStateException("用户已关闭「读取聊天消息」工具权限")
                val room = resolveTargetRoom(args, visibleRooms, visibleRoomById)
                    ?: throw IllegalArgumentException("未找到匹配的可见会话，请先调用 list_chats 确认 room_id")
                val limit = args.optInt("limit", 60).coerceIn(5, 160)
                val rangePreset = args.optString("time_range", "recent").trim().lowercase(Locale.ROOT)
                val (startMs, endMs) = resolveTimeBounds(rangePreset, args, nowMs, zoneId)
                val messages = host.loadRoomMessages(room.roomId, startMs, endMs, limit)
                val arr = JSONArray()
                messages.takeLast(limit).forEach { msg ->
                    val jumpUrl = AiAssistantIds.buildJumpUrl(room.roomId, msg.id)
                    collectedJumpRefs.putIfAbsent(
                        "${room.roomId}:${msg.id}",
                        AiMessageJumpRef(
                            roomId = room.roomId,
                            roomName = room.roomName,
                            messageId = msg.id,
                            label = "${room.roomName} · ${msg.username}",
                            preview = msg.content.replace(WHITESPACE_REGEX, " ").trim().take(80),
                        ),
                    )
                    arr.put(
                        JSONObject().apply {
                            put("messageId", msg.id)
                            put("sender", msg.username)
                            put("time", formatDateTime(msg.time, zoneId))
                            put("content", msg.content.take(400))
                            put("jumpUrl", jumpUrl)
                        },
                    )
                }
                ToolExecOutcome(
                    shortSummary = "已读取「${room.roomName}」${arr.length()} 条消息",
                    payloadJson = JSONObject()
                        .put("roomId", room.roomId)
                        .put("roomName", room.roomName)
                        .put("count", arr.length())
                        .put("messages", arr)
                        .toString(),
                )
            }

            TOOL_SUMMARIZE_CHAT -> {
                if (!profile.allowSummarizeTool) throw IllegalStateException("用户已关闭「总结聊天」工具权限")
                val room = resolveTargetRoom(args, visibleRooms, visibleRoomById)
                    ?: throw IllegalArgumentException("未找到要总结的可见会话，请先调用 list_chats 确认 room_id")
                val rangePreset = args.optString("time_range", "last_24h").trim().lowercase(Locale.ROOT)
                val (startMs, endMs) = resolveTimeBounds(rangePreset, args, nowMs, zoneId)
                val focus = args.optString("focus", "").trim()
                val detail = if (args.optString("detail_level", "concise").equals("detailed", ignoreCase = true)) {
                    AiSummaryDetailLevel.DETAILED
                } else {
                    AiSummaryDetailLevel.CONCISE
                }
                val summaryRes = host.summarizeRoom(
                    roomId = room.roomId,
                    rangePreset = rangePreset,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    focus = focus,
                    detailLevel = detail,
                ).getOrThrow()
                summaryRes.jumpRefs.forEach { ref ->
                    collectedJumpRefs.putIfAbsent("${ref.roomId}:${ref.messageId}", ref)
                }
                ToolExecOutcome(
                    shortSummary = "已总结「${summaryRes.roomName}」${summaryRes.messageCount} 条消息",
                    payloadJson = JSONObject()
                        .put("roomId", summaryRes.roomId)
                        .put("roomName", summaryRes.roomName)
                        .put("rangeLabel", summaryRes.rangeLabel)
                        .put("messageCount", summaryRes.messageCount)
                        .put("summaryMarkdown", summaryRes.summaryMarkdown)
                        .toString(),
                )
            }

            TOOL_SEARCH_CHAT_HISTORY -> {
                if (!profile.allowSearchHistoryTool) throw IllegalStateException("用户已关闭「检索聊天记录」工具权限")
                val query = args.optString("query", "").trim()
                if (query.isEmpty()) throw IllegalArgumentException("缺少检索关键词或描述 query")
                val requestedRoomIds = buildList {
                    val arr = args.optJSONArray("room_ids")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val rid = arr.optLong(i, 0L)
                            if (rid != 0L && rid in visibleRoomById) add(rid)
                        }
                    }
                    val singleId = args.optLong("room_id", 0L)
                    if (singleId != 0L && singleId in visibleRoomById) add(singleId)
                }.distinct()
                val searchRes = host.searchHistory(query = query, roomIds = requestedRoomIds).getOrThrow()
                val hitsArr = JSONArray()
                searchRes.hits.forEach { hit ->
                    if (hit.roomId in excludedRoomIds) return@forEach
                    val jumpUrl = AiAssistantIds.buildJumpUrl(hit.roomId, hit.messageId)
                    collectedJumpRefs.putIfAbsent(
                        "${hit.roomId}:${hit.messageId}",
                        AiMessageJumpRef(
                            roomId = hit.roomId,
                            roomName = hit.roomName,
                            messageId = hit.messageId,
                            label = "${hit.roomName} · ${hit.senderName}",
                            preview = hit.quote.ifBlank { hit.title }.take(80),
                        ),
                    )
                    hitsArr.put(
                        JSONObject().apply {
                            put("roomId", hit.roomId)
                            put("roomName", hit.roomName)
                            put("messageId", hit.messageId)
                            put("sender", hit.senderName)
                            put("time", hit.timeText)
                            put("title", hit.title)
                            put("reason", hit.reason)
                            put("excerpt", hit.quote)
                            put("jumpUrl", jumpUrl)
                        },
                    )
                }
                ToolExecOutcome(
                    shortSummary = "命中 ${hitsArr.length()} 条相关聊天记录",
                    payloadJson = JSONObject()
                        .put("query", query)
                        .put("note", searchRes.note)
                        .put("hits", hitsArr)
                        .toString(),
                )
            }

            TOOL_GET_MESSAGE_CONTEXT -> {
                if (!profile.allowReadMessagesTool) throw IllegalStateException("用户已关闭「读取聊天消息」工具权限")
                val roomId = args.optLong("room_id", 0L)
                val messageId = args.optString("message_id", "").trim()
                val room = visibleRoomById[roomId]
                    ?: throw IllegalArgumentException("无效或被隐私排除的 room_id: $roomId")
                if (messageId.isEmpty()) throw IllegalArgumentException("缺少 message_id")
                val before = args.optInt("before", 8).coerceIn(1, 25)
                val after = args.optInt("after", 8).coerceIn(1, 25)
                val list = host.loadMessageContext(roomId, messageId, before, after)
                val arr = JSONArray()
                list.forEach { msg ->
                    val jumpUrl = AiAssistantIds.buildJumpUrl(roomId, msg.id)
                    collectedJumpRefs.putIfAbsent(
                        "$roomId:${msg.id}",
                        AiMessageJumpRef(
                            roomId = roomId,
                            roomName = room.roomName,
                            messageId = msg.id,
                            label = "${room.roomName} · ${msg.username}",
                            preview = msg.content.replace(WHITESPACE_REGEX, " ").trim().take(80),
                        ),
                    )
                    arr.put(
                        JSONObject().apply {
                            put("messageId", msg.id)
                            put("sender", msg.username)
                            put("time", formatDateTime(msg.time, zoneId))
                            put("content", msg.content.take(400))
                            put("jumpUrl", jumpUrl)
                        },
                    )
                }
                ToolExecOutcome(
                    shortSummary = "已展开「${room.roomName}」上下文 ${arr.length()} 条",
                    payloadJson = JSONObject()
                        .put("roomId", roomId)
                        .put("roomName", room.roomName)
                        .put("messages", arr)
                        .toString(),
                )
            }

            else -> throw IllegalArgumentException("未知工具：$call.name")
        }
    }

    private fun resolveTargetRoom(
        args: JSONObject,
        visibleRooms: List<Room>,
        visibleRoomById: Map<Long, Room>,
    ): Room? {
        val roomId = args.optLong("room_id", 0L)
        if (roomId != 0L) {
            visibleRoomById[roomId]?.let { return it }
        }
        val roomName = args.optString("room_name", "").trim()
        if (roomName.isNotEmpty()) {
            val lower = roomName.lowercase(Locale.ROOT)
            visibleRooms.firstOrNull { it.roomName.equals(roomName, ignoreCase = true) }?.let { return it }
            visibleRooms.firstOrNull { it.roomName.lowercase(Locale.ROOT).contains(lower) }?.let { return it }
        }
        return null
    }

    private fun resolveTimeBounds(
        rangePreset: String,
        args: JSONObject,
        nowMs: Long,
        zoneId: ZoneId,
    ): Pair<Long?, Long?> {
        val explicitStart = args.optLong("start_time_ms", 0L).takeIf { it > 0L }
        val explicitEnd = args.optLong("end_time_ms", 0L).takeIf { it > 0L }
        if (explicitStart != null || explicitEnd != null) {
            return explicitStart to (explicitEnd ?: nowMs)
        }
        return when (rangePreset) {
            "today" -> {
                val start = LocalDate.now(zoneId).atStartOfDay(zoneId).toInstant().toEpochMilli()
                start to nowMs
            }
            "last_12h" -> (nowMs - 12L * 3600_000L) to nowMs
            "last_24h" -> (nowMs - 24L * 3600_000L) to nowMs
            "this_week", "last_7d" -> (nowMs - 7L * 24L * 3600_000L) to nowMs
            "unread" -> null to nowMs
            else -> null to nowMs
        }
    }

    companion object {
        const val MAX_TOOL_ROUNDS = 6
        const val TOOL_LIST_CHATS = "list_chats"
        const val TOOL_GET_CHAT_MESSAGES = "get_chat_messages"
        const val TOOL_SUMMARIZE_CHAT = "summarize_chat"
        const val TOOL_SEARCH_CHAT_HISTORY = "search_chat_history"
        const val TOOL_GET_MESSAGE_CONTEXT = "get_message_context"

        private val DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
        private val SYSTEM_PROMPT_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm (EEE)", Locale.CHINA)
        private val JUMP_LINK_REGEX = Regex("\\[([^\\]]+)]\\((hikaria://jump/[^)]+)\\)")
        private val WHITESPACE_REGEX = Regex("\\s+")

        internal const val STREAM_UPDATE_MIN_INTERVAL_NS: Long = 24_000_000L // ~42 Hz smooth streaming
        internal const val STREAM_UPDATE_MIN_CHAR_DELTA: Int = 24
        internal const val RECENT_FULL_TOOL_TURNS: Int = 3
        internal const val PRUNED_TOOL_TURN_MAX_CHARS: Int = 1_200

        internal class StreamingTextCoalescer(
            private val minIntervalNs: Long = STREAM_UPDATE_MIN_INTERVAL_NS,
            private val minCharDelta: Int = STREAM_UPDATE_MIN_CHAR_DELTA,
            private val nanoClock: () -> Long = System::nanoTime,
            private val emit: suspend (String) -> Unit,
        ) {
            private var lastEmitNanos: Long = 0L
            private var lastEmittedLength: Int = -1
            private var hasPending: Boolean = false

            suspend fun onAppend(buffer: StringBuilder) {
                hasPending = true
                val now = nanoClock()
                val charDelta = buffer.length - lastEmittedLength
                val shouldEmit = lastEmittedLength < 0 ||
                    charDelta >= minCharDelta ||
                    (now - lastEmitNanos) >= minIntervalNs
                if (shouldEmit) {
                    flush(buffer, now)
                }
            }

            suspend fun flush(buffer: StringBuilder, nowNanos: Long = nanoClock()) {
                if (!hasPending) return
                hasPending = false
                lastEmitNanos = nowNanos
                lastEmittedLength = buffer.length
                emit(buffer.toString())
            }

            suspend fun clearAndEmitEmpty() {
                hasPending = false
                lastEmitNanos = nanoClock()
                lastEmittedLength = 0
                emit("")
            }

            fun resetForNextRound() {
                hasPending = false
                lastEmitNanos = 0L
                lastEmittedLength = -1
            }
        }

        /**
         * Compacts superseded verbose raw tool JSON payloads in older turns beyond the most
         * recent [keepRecentToolTurns] tool results, keeping valid compact JSON metadata so
         * OpenAI, Anthropic, and Gemini serializers remain 100% valid while shedding old heap/token bloat.
         */
        internal fun pruneSupersededToolTurns(
            turns: MutableList<AiChatTurn>,
            keepRecentToolTurns: Int = RECENT_FULL_TOOL_TURNS,
            maxPrunedChars: Int = PRUNED_TOOL_TURN_MAX_CHARS,
        ): Int {
            var remainingKeep = keepRecentToolTurns.coerceAtLeast(0)
            var prunedCount = 0
            for (i in turns.lastIndex downTo 0) {
                val turn = turns[i]
                if (turn.role != AiChatTurnRole.TOOL) continue
                if (remainingKeep > 0) {
                    remainingKeep--
                    continue
                }
                if (turn.text.length <= maxPrunedChars) continue
                val compacted = compactToolPayloadJson(turn.toolName, turn.text, maxPrunedChars)
                if (compacted.length < turn.text.length) {
                    turns[i] = turn.copy(text = compacted)
                    prunedCount++
                }
            }
            return prunedCount
        }

        private fun compactToolPayloadJson(toolName: String, rawJson: String, maxChars: Int): String {
            val parsed = runCatching { JSONObject(rawJson) }.getOrNull()
            val out = JSONObject()
            if (toolName.isNotBlank()) out.put("tool", toolName)
            out.put("compacted", true)
            out.put("originalChars", rawJson.length)
            if (parsed != null) {
                if (parsed.has("roomId")) out.put("roomId", parsed.opt("roomId"))
                if (parsed.has("roomName")) out.put("roomName", parsed.optString("roomName", "").take(64))
                if (parsed.has("count")) out.put("count", parsed.optInt("count", 0))
                if (parsed.has("totalVisible")) out.put("totalVisible", parsed.optInt("totalVisible", 0))
                if (parsed.has("query")) out.put("query", parsed.optString("query", "").take(80))
                if (parsed.has("rangeLabel")) out.put("rangeLabel", parsed.optString("rangeLabel", "").take(64))
                if (parsed.has("error")) out.put("error", parsed.optString("error", "").take(180))
                val summaryMd = parsed.optString("summaryMarkdown", "")
                if (summaryMd.isNotBlank()) {
                    out.put("summaryPreview", summaryMd.take((maxChars / 2).coerceAtLeast(240)))
                }
                parsed.optJSONArray("messages")?.let { out.put("omittedMessages", it.length()) }
                parsed.optJSONArray("chats")?.let { out.put("omittedChats", it.length()) }
                parsed.optJSONArray("hits")?.let { out.put("omittedHits", it.length()) }
            } else {
                out.put("preview", rawJson.take((maxChars / 2).coerceAtLeast(240)))
            }
            return out.toString()
        }

        fun buildEnabledTools(profile: AiAssistantProfile): List<AiToolDefinition> = buildList {
            if (profile.allowListChatsTool) {
                add(
                    AiToolDefinition(
                        name = TOOL_LIST_CHATS,
                        description = "列出用户的 QQ 群聊与私聊会话列表（含 roomId、名称、未读数、最后活跃时间），用于定位目标会话。",
                        parameters = listOf(
                            AiToolParameterSchema("query", "string", "可选：按会话名称模糊过滤"),
                            AiToolParameterSchema("only_unread", "boolean", "可选：是否只列出有未读消息的会话"),
                            AiToolParameterSchema("limit", "integer", "可选：返回数量上限，默认 30"),
                        ),
                    ),
                )
            }
            if (profile.allowReadMessagesTool) {
                add(
                    AiToolDefinition(
                        name = TOOL_GET_CHAT_MESSAGES,
                        description = "读取指定群聊或私聊的近期消息原文，每条消息附带可跳转 jumpUrl。",
                        parameters = listOf(
                            AiToolParameterSchema("room_id", "integer", "会话数字 ID（群聊为负数，私聊为正数）"),
                            AiToolParameterSchema("room_name", "string", "若未提供 room_id，可按会话名称匹配"),
                            AiToolParameterSchema(
                                "time_range",
                                "string",
                                "时间范围预设：recent / today / last_12h / last_24h / last_7d",
                                enumValues = listOf("recent", "today", "last_12h", "last_24h", "last_7d"),
                            ),
                            AiToolParameterSchema("limit", "integer", "最多读取条数，默认 60，上限 160"),
                        ),
                    ),
                )
            }
            if (profile.allowSummarizeTool) {
                add(
                    AiToolDefinition(
                        name = TOOL_SUMMARIZE_CHAT,
                        description = "对指定群聊或私聊进行结构化消息总结（自动处理大消息量分块），并返回带可跳转链接的总结。",
                        parameters = listOf(
                            AiToolParameterSchema("room_id", "integer", "会话数字 ID（群聊为负数，私聊为正数）"),
                            AiToolParameterSchema("room_name", "string", "若未提供 room_id，可按会话名称匹配"),
                            AiToolParameterSchema(
                                "time_range",
                                "string",
                                "总结时间范围：unread / today / last_24h / this_week",
                                enumValues = listOf("unread", "today", "last_24h", "this_week"),
                            ),
                            AiToolParameterSchema("focus", "string", "可选：用户的特别关注点"),
                            AiToolParameterSchema(
                                "detail_level",
                                "string",
                                "总结详略程度：concise 或 detailed",
                                enumValues = listOf("concise", "detailed"),
                            ),
                        ),
                    ),
                )
            }
            if (profile.allowSearchHistoryTool) {
                add(
                    AiToolDefinition(
                        name = TOOL_SEARCH_CHAT_HISTORY,
                        description = "在全部或指定聊天记录中按模糊话题、事件、关键词进行语义搜索，返回匹配的消息片段与 jumpUrl。",
                        parameters = listOf(
                            AiToolParameterSchema("query", "string", "要检索的模糊描述、事件或关键词", required = true),
                            AiToolParameterSchema(
                                "room_ids",
                                "array",
                                "可选：限定检索的会话 roomId 列表",
                                arrayItemType = "integer",
                            ),
                        ),
                    ),
                )
            }
            if (profile.allowReadMessagesTool) {
                add(
                    AiToolDefinition(
                        name = TOOL_GET_MESSAGE_CONTEXT,
                        description = "展开某条已定位消息的前后若干条对话上下文。",
                        parameters = listOf(
                            AiToolParameterSchema("room_id", "integer", "会话 roomId", required = true),
                            AiToolParameterSchema("message_id", "string", "锚点消息 messageId", required = true),
                            AiToolParameterSchema("before", "integer", "向前读取条数，默认 8"),
                            AiToolParameterSchema("after", "integer", "向后读取条数，默认 8"),
                        ),
                    ),
                )
            }
        }

        fun buildSystemPrompt(
            profile: AiAssistantProfile,
            hasTools: Boolean,
            nowMs: Long = System.currentTimeMillis(),
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): String = buildString {
            val nowText = Instant.ofEpochMilli(nowMs).atZone(zoneId)
                .format(SYSTEM_PROMPT_TIME_FMT)
            append("你的名字是「").append(profile.name).append("」。当前本地时间：").append(nowText).append("。\n")
            if (profile.systemPrompt.isNotBlank()) {
                append("\n").append(profile.systemPrompt.trim()).append("\n")
            }
            if (hasTools) {
                append(
                    """

你可以使用内置只读工具访问用户的 Hikaria 聊天记录（绝不能也不会代发任何 QQ 消息）：
- 当用户询问某个群/好友聊了什么、要总结聊天、或模糊查找历史消息时，请主动调用对应工具查证后再回答，不要凭空猜测。
- 不确定群聊的 room_id 时，先调用 list_chats 查找。
- 当你在最终回复中提及具体聊天记录或关键结论时，使用工具返回的 jumpUrl 生成可点击 Markdown 链接，例如 [群名·关键点](hikaria://jump/-123456/msgId)，仅保留关键节点链接，避免每句话都堆满链接。
- 使用清晰易读的中文 Markdown 回复。
                    """.trimIndent(),
                )
            }
        }

        /**
         * 轻量跨语言 Token 估算（兼容中英文混排、标点与代码）：
         * CJK/全角字符按约 1.1 token/字，ASCII 等字符按约 0.30 token/字符估算。
         */
        fun estimateTextTokens(text: String): Int {
            if (text.isEmpty()) return 0
            var cjk = 0
            var other = 0
            for (ch in text) {
                if (ch.code >= 0x2E80) {
                    cjk += 1
                } else {
                    other += 1
                }
            }
            return kotlin.math.ceil(cjk * 1.1 + other * 0.30).toInt().coerceAtLeast(1)
        }

        private fun estimateTurnTokens(turn: AiChatTurn): Int =
            6 + estimateTextTokens(turn.text) + turn.images.size * 512

        fun buildContextTurns(
            historyMessages: List<AiAssistantMessage>,
            maxContextTokens: Int,
            latestUserText: String,
            latestUserImages: List<AiChatImageAttachment> = emptyList(),
            systemPromptTokens: Int = 0,
        ): List<AiChatTurn> {
            val clean = historyMessages.filter { !it.deleted && !it.isStreaming }
            val lastDividerIdx = clean.indexOfLast { it.role == AiAssistantMessageRole.DIVIDER }
            val afterDivider = if (lastDividerIdx >= 0) clean.subList(lastDividerIdx + 1, clean.size) else clean

            val latestTurn = AiChatTurn(
                role = AiChatTurnRole.USER,
                text = latestUserText,
                images = latestUserImages,
            )
            val totalBudget = maxContextTokens.coerceIn(MIN_AI_CONTEXT_TOKENS, MAX_AI_CONTEXT_TOKENS)
            val reservedTokens = systemPromptTokens.coerceAtLeast(0) + estimateTurnTokens(latestTurn)
            val historyBudget = (totalBudget - reservedTokens).coerceAtLeast(0)

            val selectedReversed = ArrayList<AiChatTurn>()
            var usedHistoryTokens = 0
            var remainingHistoryImages = (4 - latestUserImages.size).coerceAtLeast(0)
            for (i in afterDivider.lastIndex downTo 0) {
                val msg = afterDivider[i]
                val candidate = when (msg.role) {
                    AiAssistantMessageRole.USER -> {
                        if (msg.content.isNotBlank() || msg.imagePreviews.isNotEmpty()) {
                            val histImages = if (msg.imagePreviews.isNotEmpty() && remainingHistoryImages > 0) {
                                val take = msg.imagePreviews
                                    .asSequence()
                                    .filter { it.base64Data.isNotBlank() }
                                    .take(remainingHistoryImages)
                                    .map { p ->
                                        AiChatImageAttachment(
                                            label = p.label,
                                            mimeType = p.mimeType,
                                            base64Data = p.base64Data,
                                            width = p.width,
                                            height = p.height,
                                        )
                                    }
                                    .toList()
                                remainingHistoryImages -= take.size
                                take
                            } else {
                                emptyList()
                            }
                            val text = msg.content.ifBlank {
                                if (msg.imagePreviews.isNotEmpty() && histImages.isEmpty()) {
                                    "[用户曾发送 ${msg.imagePreviews.size} 张图片]"
                                } else {
                                    ""
                                }
                            }
                            AiChatTurn(
                                role = AiChatTurnRole.USER,
                                text = text,
                                images = histImages,
                            )
                        } else {
                            null
                        }
                    }

                    AiAssistantMessageRole.ASSISTANT,
                    AiAssistantMessageRole.BRIEFING,
                    -> {
                        if (msg.content.isNotBlank()) {
                            AiChatTurn(
                                role = AiChatTurnRole.ASSISTANT,
                                text = msg.content.take(12_000),
                            )
                        } else {
                            null
                        }
                    }

                    AiAssistantMessageRole.DIVIDER -> null
                } ?: continue

                val turnCost = estimateTurnTokens(candidate)
                if (usedHistoryTokens + turnCost > historyBudget) {
                    break
                }
                usedHistoryTokens += turnCost
                selectedReversed.add(candidate)
            }

            selectedReversed.reverse()
            selectedReversed.add(latestTurn)
            // 合并连续的 USER 轮次（如用户先插话再追问时），确保 OpenAI / Anthropic / Gemini 全部兼容
            val coalesced = ArrayList<AiChatTurn>(selectedReversed.size)
            for (turn in selectedReversed) {
                val prev = coalesced.lastOrNull()
                if (prev != null && prev.role == AiChatTurnRole.USER && turn.role == AiChatTurnRole.USER) {
                    val mergedText = buildString {
                        if (prev.text.isNotBlank()) append(prev.text)
                        if (prev.text.isNotBlank() && turn.text.isNotBlank()) append("\n\n")
                        if (turn.text.isNotBlank()) append(turn.text)
                    }
                    coalesced[coalesced.lastIndex] = prev.copy(
                        text = mergedText,
                        images = prev.images + turn.images,
                    )
                } else {
                    coalesced.add(turn)
                }
            }
            return coalesced
        }

        fun describeToolCall(name: String, argumentsJson: String): String {
            val args = runCatching { JSONObject(argumentsJson.ifBlank { "{}" }) }.getOrNull()
            return when (name) {
                TOOL_LIST_CHATS -> {
                    val q = args?.optString("query", "")?.trim().orEmpty()
                    if (q.isNotEmpty()) "查找会话「$q」" else "查看会话列表"
                }
                TOOL_GET_CHAT_MESSAGES -> {
                    val roomName = args?.optString("room_name", "")?.trim().orEmpty()
                    if (roomName.isNotEmpty()) "读取「$roomName」消息" else "读取聊天记录"
                }
                TOOL_SUMMARIZE_CHAT -> {
                    val roomName = args?.optString("room_name", "")?.trim().orEmpty()
                    if (roomName.isNotEmpty()) "总结「$roomName」" else "总结指定聊天"
                }
                TOOL_SEARCH_CHAT_HISTORY -> {
                    val q = args?.optString("query", "")?.trim().orEmpty()
                    if (q.isNotEmpty()) "检索「${q.take(20)}」" else "检索聊天记录"
                }
                TOOL_GET_MESSAGE_CONTEXT -> "展开消息上下文"
                else -> "调用工具 $name"
            }
        }

        fun extractJumpRefsFromMarkdown(
            markdown: String,
            knownRefs: Map<String, AiMessageJumpRef>,
        ): List<AiMessageJumpRef> {
            val out = LinkedHashMap<String, AiMessageJumpRef>()
            JUMP_LINK_REGEX.findAll(markdown).forEach { match ->
                val label = match.groupValues[1].trim()
                val url = match.groupValues[2].trim()
                val parsed = AiAssistantIds.parseJumpUrl(url) ?: return@forEach
                val key = "${parsed.first}:${parsed.second}"
                val existing = knownRefs[key]
                out[key] = existing?.copy(label = label.ifBlank { existing.label }) ?: AiMessageJumpRef(
                    roomId = parsed.first,
                    messageId = parsed.second,
                    label = label.ifBlank { "定位消息" },
                )
            }
            return out.values.take(20).toList()
        }

        private fun formatDateTime(timeMs: Long, zoneId: ZoneId): String =
            Instant.ofEpochMilli(timeMs).atZone(zoneId).format(DATE_TIME_FMT)
    }
}
