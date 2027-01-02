// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ai

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

@Immutable
data class AiSearchClusterCandidate(
    val roomId: Long,
    val roomName: String,
    val anchorMessageId: String,
    val anchorTime: Long,
    val score: Double,
    val matchedKeywords: List<String>,
    val hitMessageIds: List<String>,
    val messages: List<Message>,
)

@Immutable
data class AiMultiSearchBatchResult(
    val indexReady: Boolean,
    val totalHits: Int,
    val elapsedMs: Long,
    val clusters: List<AiSearchClusterCandidate>,
    val sourceLabel: String = "Bifröst 全文索引",
)

enum class AiChatSearchPhase {
    IDLE,
    PLANNING,
    RECALLING,
    RERANKING,
    COMPLETED,
    FAILED,
}

enum class AiSearchRelevance(
    val label: String,
) {
    HIGH("高度相关"),
    MEDIUM("相关"),
    LOW("可能相关"),
}

@Immutable
data class AiSearchQueryPlan(
    val intent: String,
    val keywords: List<String>,
    val broadKeywords: List<String> = emptyList(),
    val roomIds: List<Long> = emptyList(),
    val senderHints: List<String> = emptyList(),
    val startTimeMs: Long? = null,
    val endTimeMs: Long? = null,
)

@Immutable
data class AiSearchAnchorRef(
    val index: Int,
    val clusterIndex: Int,
    val roomId: Long,
    val roomName: String,
    val isGroup: Boolean,
    val messageId: String,
    val senderName: String,
    val timeMs: Long,
    val timeText: String,
    val snippet: String,
    val matchedKeywords: List<String>,
)

@Immutable
data class AiSearchRerankInput(
    val promptTranscript: String,
    val anchorByIndex: Map<Int, AiSearchAnchorRef>,
    val clusterDefaultAnchorByIdx: Map<Int, AiSearchAnchorRef>,
)

@Immutable
data class AiSearchMatchItem(
    val roomId: Long,
    val roomName: String,
    val isGroup: Boolean,
    val messageId: String,
    val senderName: String,
    val timeMs: Long,
    val timeText: String,
    val title: String,
    val reason: String,
    val quote: String,
    val relevance: AiSearchRelevance,
    val matchedKeywords: List<String> = emptyList(),
)

@Immutable
data class AiSearchRerankOutcome(
    val summary: String,
    val matches: List<AiSearchMatchItem>,
)

@Immutable
data class AiChatSearchState(
    val query: String = "",
    val phase: AiChatSearchPhase = AiChatSearchPhase.IDLE,
    val statusDetail: String = "",
    val intent: String = "",
    val keywords: List<String> = emptyList(),
    val summary: String = "",
    val matches: List<AiSearchMatchItem> = emptyList(),
    val candidateClusterCount: Int = 0,
    val totalHitCount: Int = 0,
    val targetRoomIds: List<Long> = emptyList(),
    val searchSourceLabel: String = "",
    val errorMessage: String? = null,
) {
    val isRunning: Boolean
        get() = phase == AiChatSearchPhase.PLANNING ||
            phase == AiChatSearchPhase.RECALLING ||
            phase == AiChatSearchPhase.RERANKING
}

object AiChatSearchEngine {

    private const val CLUSTER_GAP_MS = 15L * 60_000L
    private const val CLUSTER_MAX_SPAN_MS = 45L * 60_000L
    private const val MAX_CLUSTER_MESSAGES = 12
    private const val MAX_RERANK_TRANSCRIPT_CHARS = 28_000
    private const val MAX_SINGLE_MESSAGE_CHARS = 280
    private const val MAX_SNIPPET_CHARS = 80

    private val FMT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
    private val FMT_MD_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.getDefault())
    private val FMT_YMD_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())
    private val LATIN_TOKEN_REGEX: Regex = Regex("[A-Za-z0-9_+#.-]{2,20}")
    private val CJK_SEGMENT_REGEX: Regex = Regex("[\\u4E00-\\u9FFF]{2,}")
    private val WHITESPACE_REGEX: Regex = Regex("\\s+")

    private val STOP_WORDS = setOf(
        "一下", "那个", "这个", "之前", "以前", "好像", "记得", "聊过", "聊的", "说过", "说的",
        "关于", "有关", "什么", "怎么", "哪里", "谁发", "一段", "聊天", "记录", "群里", "里面",
        "有没有", "找一下", "帮我", "找找", "搜索", "查找", "就是", "然后", "或者", "以及", "一个",
        "事情", "话题", "问题", "内容", "消息", "大家", "我们", "你们", "他们",
    )

    val EXAMPLE_PROMPTS: List<String> = listOf(
        "最近谁分享过好用的工具或链接",
        "之前讨论过的某个决定、计划或待办",
        "找一段关于报错、配置或技术方案的讨论",
    )

    fun buildPlanSystemPrompt(): String = """
你是聊天记录模糊检索引擎的查询规划器。用户只记得模糊的话题、事件、印象或时间线索，不记得原文措辞。
请把用户的自然语言描述拆解成适合全文倒排索引召回的 JSON 检索计划。

严格输出单个 JSON 对象（不要任何解释文字、不要 Markdown 代码块），字段如下：
{
  "intent": "一句话概括用户要找的内容",
  "keywords": ["6到12个高区分度短关键词，优先2~4字中文词或英文词/缩写，覆盖同义词、口语说法、上下位词、核心实体"],
  "broadKeywords": ["4到6个更宽泛的2字词根或口语近义词，用于首轮无命中时的兜底召回"],
  "roomIds": [仅当用户明确提到会话列表中的某个群聊或联系人时填对应数字ID，否则填[]],
  "senderHints": ["仅当用户明确提到谁说的（昵称/备注/称呼）时填写，否则填[]"],
  "startDate": "仅当用户提到明确时间范围时填 YYYY-MM-DD，否则填 null",
  "endDate": "仅当用户提到明确时间范围时填 YYYY-MM-DD，否则填 null"
}

拆词原则：
1. 绝对不要把整句长问句当成关键词；每个关键词尽量简短（2~4字或单个英文词），确保能在口语化聊天中命中原文。
2. 例如用户搜「之前给图片染色和改模型的事」，应拆成 ["染色", "上色", "改模", "模型", "修图", "AI", "图"]，而不是 ["给图片染色"]。
3. 严禁编造不在会话列表中的 roomId。
4. 尽量简短思考后直接输出 JSON，不要输出多余说明。
""".trimIndent()

    fun buildPlanUserPrompt(
        query: String,
        rooms: List<Room>,
        pinnedRoomIds: List<Long> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = buildString {
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        append("当前时间：").append(nowZdt.format(FMT_YMD_HM)).append("（").append(nowZdt.dayOfWeek.name).append("）\n")
        append("用户模糊搜索描述：").append(query.trim()).append('\n')
        if (pinnedRoomIds.isNotEmpty()) {
            val roomById = rooms.associateBy { it.roomId }
            val pinnedLabels = pinnedRoomIds.map { rid ->
                val name = roomById[rid]?.roomName?.takeIf { it.isNotBlank() } ?: rid.toString()
                "$rid: $name"
            }
            append("用户已手动限定只在以下会话中检索（请将 roomIds 直接设为这些 ID，专注拆解关键词与时间/发言人线索）：\n")
            pinnedLabels.forEach { append("- ").append(it).append('\n') }
        } else {
            val recentRooms = rooms
                .asSequence()
                .filter { it.roomId != 0L && it.roomName.isNotBlank() }
                .sortedByDescending { it.utime }
                .take(60)
                .toList()
            if (recentRooms.isNotEmpty()) {
                append("\n用户近期会话列表（仅供识别用户是否指定了某个聊天）：\n")
                recentRooms.forEach { room ->
                    val kind = if (room.isGroup) "群" else "私聊"
                    append(room.roomId).append(": ").append(room.roomName.replace('\n', ' ').take(32))
                    append(" (").append(kind).append(")\n")
                }
            }
        }
    }

    fun parseQueryPlan(
        rawResponse: String,
        originalQuery: String,
        knownRoomIds: Set<Long>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): AiSearchQueryPlan {
        val obj = extractJsonObject(rawResponse)
        val intent = optCleanString(obj, "intent").ifBlank { originalQuery.trim() }
        val rawKeywords = readStringArray(obj, "keywords", 14)
        val rawBroad = readStringArray(obj, "broadKeywords", 8)
        val fallbackTerms = extractFallbackTerms(originalQuery)

        val keywords = mergeUniqueKeywords(
            primary = rawKeywords,
            fallback = if (rawKeywords.size < 3) fallbackTerms else emptyList(),
            maxCount = 14,
        ).ifEmpty { fallbackTerms.take(8) }

        val broadKeywords = mergeUniqueKeywords(
            primary = rawBroad,
            fallback = fallbackTerms,
            maxCount = 8,
        ).filterNot { b -> keywords.any { it.equals(b, ignoreCase = true) } }

        val roomIds = ArrayList<Long>()
        val roomArr = obj?.optJSONArray("roomIds")
        if (roomArr != null) {
            for (i in 0 until roomArr.length()) {
                val id = roomArr.optLong(i, 0L)
                if (id != 0L && (knownRoomIds.isEmpty() || id in knownRoomIds) && id !in roomIds) {
                    roomIds.add(id)
                }
            }
        }

        val senderHints = readStringArray(obj, "senderHints", 4)
        val startTimeMs = parseDateBound(optCleanString(obj, "startDate"), isEnd = false, zoneId = zoneId)
        val endTimeMs = parseDateBound(optCleanString(obj, "endDate"), isEnd = true, zoneId = zoneId)
        val (safeStart, safeEnd) = if (startTimeMs != null && endTimeMs != null && endTimeMs < startTimeMs) {
            endTimeMs to startTimeMs
        } else {
            startTimeMs to endTimeMs
        }

        return AiSearchQueryPlan(
            intent = intent,
            keywords = keywords,
            broadKeywords = broadKeywords,
            roomIds = roomIds,
            senderHints = senderHints,
            startTimeMs = safeStart,
            endTimeMs = safeEnd,
        )
    }

    fun extractFallbackTerms(query: String): List<String> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val seen = HashSet<String>()
        fun addTerm(raw: String) {
            val t = raw.trim()
            if (t.length < 2 || t.length > 24) return
            if (t in STOP_WORDS) return
            val key = t.lowercase(Locale.ROOT)
            if (seen.add(key)) out.add(t)
        }

        // Extract Latin/numeric tokens first (e.g. RTX, AI, Docker, B23).
        LATIN_TOKEN_REGEX.findAll(clean).forEach { m ->
            addTerm(m.value)
        }

        // Split CJK runs by punctuation/whitespace and take short meaningful chunks / bigrams.
        val cjkSegments = CJK_SEGMENT_REGEX.findAll(clean).map { it.value }.toList()
        for (seg in cjkSegments) {
            if (seg.length <= 4) {
                addTerm(seg)
            } else {
                var i = 0
                while (i + 2 <= seg.length && out.size < 12) {
                    val piece = seg.substring(i, minOf(i + 2, seg.length))
                    addTerm(piece)
                    i += 2
                }
                if (seg.length >= 3 && out.size < 12) {
                    addTerm(seg.takeLast(2))
                }
            }
        }
        if (out.isEmpty() && clean.length <= 16) {
            out.add(clean)
        }
        return out.take(10)
    }

    fun prepareRerankContext(
        clusters: List<AiSearchClusterCandidate>,
        roomLookup: Map<Long, Room>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): AiSearchRerankInput {
        val anchorByIndex = LinkedHashMap<Int, AiSearchAnchorRef>()
        val clusterDefaultAnchorByIdx = LinkedHashMap<Int, AiSearchAnchorRef>()
        val sb = StringBuilder()
        var nextIndex = 1
        val currentYear = Instant.ofEpochMilli(nowMs).atZone(zoneId).year

        for ((clusterIdx, cluster) in clusters.withIndex()) {
            val room = roomLookup[cluster.roomId]
            val resolvedRoomName = room?.roomName?.takeIf { it.isNotBlank() }
                ?: cluster.roomName.takeIf { it.isNotBlank() }
                ?: if (cluster.roomId < 0L) "群聊 ${abs(cluster.roomId)}" else "QQ ${cluster.roomId}"
            val isGroup = room?.isGroup ?: (cluster.roomId < 0L)
            val chatKind = if (isGroup) "群聊" else "私聊"
            val ordered = MessageWindowReducer.sortAndDedupe(cluster.messages)
                .filter { !it.deleted && !it.system && it.id.isNotBlank() }
            if (ordered.isEmpty()) continue

            val hitIds = cluster.hitMessageIds.toSet()
            val header = buildString {
                append("=== 候选片段 C").append(clusterIdx + 1)
                append(" | 会话：").append(resolvedRoomName).append("（").append(chatKind).append("）")
                if (cluster.matchedKeywords.isNotEmpty()) {
                    append(" | 命中线索：").append(cluster.matchedKeywords.joinToString("、"))
                }
                append(" ===\n")
            }
            if (sb.length + header.length > MAX_RERANK_TRANSCRIPT_CHARS && sb.isNotEmpty()) {
                break
            }
            sb.append(header)

            var defaultAnchor: AiSearchAnchorRef? = null
            for (msg in ordered) {
                val index = nextIndex
                val sender = resolveSenderLabel(msg)
                val timeText = formatMessageTime(msg, currentYear, zoneId)
                val body = formatMessageBody(msg)
                val isDirectHit = msg.id in hitIds || msg.id == cluster.anchorMessageId
                val hitMark = if (isDirectHit) " ★" else ""
                val line = "[#$index] [$timeText] $sender: $body$hitMark\n"
                if (sb.length + line.length > MAX_RERANK_TRANSCRIPT_CHARS && nextIndex > 1) {
                    break
                }
                sb.append(line)
                val ref = AiSearchAnchorRef(
                    index = index,
                    clusterIndex = clusterIdx,
                    roomId = cluster.roomId,
                    roomName = resolvedRoomName,
                    isGroup = isGroup,
                    messageId = msg.id,
                    senderName = sender,
                    timeMs = msg.time,
                    timeText = timeText,
                    snippet = buildSnippet(msg, body),
                    matchedKeywords = cluster.matchedKeywords,
                )
                anchorByIndex[index] = ref
                if (msg.id == cluster.anchorMessageId || defaultAnchor == null) {
                    defaultAnchor = ref
                }
                nextIndex++
            }
            if (defaultAnchor != null) {
                clusterDefaultAnchorByIdx[clusterIdx] = defaultAnchor
            }
            sb.append('\n')
        }

        return AiSearchRerankInput(
            promptTranscript = sb.toString().trim(),
            anchorByIndex = anchorByIndex,
            clusterDefaultAnchorByIdx = clusterDefaultAnchorByIdx,
        )
    }

    fun buildRerankSystemPrompt(): String = """
你是聊天记录语义精排助手。用户用模糊的记忆描述想找一段聊天记录，系统已经通过关键词初步召回了若干段带上下文的候选聊天片段。
请仔细阅读每段候选对话的上下文，判断哪些片段真正符合用户的意图，剔除仅仅碰巧包含关键词的无关内容，并按相关度从高到低排序。

严格输出单个 JSON 对象（不要任何解释文字、不要 Markdown 代码块），字段如下：
{
  "summary": "1~2 句话说明检索结果概览；若候选片段均不相关，也请如实说明",
  "matches": [
    {
      "anchorIndex": 12,
      "relevance": "high 或 medium 或 low",
      "title": "8~20字的简短事件/话题标题",
      "reason": "1 句话说明为什么这段聊天符合用户的模糊描述",
      "quote": "摘录该段中最具辨识度的一句原文（不超过40字）"
    }
  ]
}

要求：
1. anchorIndex 必须是候选片段中真实存在的整数编号（例如 [#12] 就填 12），严禁编造编号。
2. 每个真正相关的对话片段只保留 1 条最核心的跳转结果（不要把同一段聊天拆成多条重复结果），最多返回 8 条。
3. 优先选择话题发起点或核心信息所在的消息作为 anchorIndex。
4. 如果所有候选片段都明显与用户描述无关，matches 返回空数组 []。
""".trimIndent()

    fun buildRerankUserPrompt(
        originalQuery: String,
        plan: AiSearchQueryPlan,
        rerankInput: AiSearchRerankInput,
    ): String = buildString {
        append("用户原始描述：").append(originalQuery.trim()).append('\n')
        if (plan.intent.isNotBlank() && plan.intent != originalQuery.trim()) {
            append("理解意图：").append(plan.intent).append('\n')
        }
        if (plan.keywords.isNotEmpty()) {
            append("召回线索：").append(plan.keywords.joinToString("、")).append('\n')
        }
        append("\n候选聊天片段如下（★ 标注为关键词直接命中消息）：\n\n")
        append(rerankInput.promptTranscript)
    }

    fun parseRerankResult(
        rawResponse: String,
        rerankInput: AiSearchRerankInput,
    ): AiSearchRerankOutcome {
        val obj = extractJsonObject(rawResponse)
        if (obj == null) {
            return buildFallbackMatches(rerankInput, "AI 返回格式异常，已按关键词匹配度展示最相关候选片段。")
        }

        val summary = optCleanString(obj, "summary")
        val matchesArr = obj.optJSONArray("matches")
        val out = ArrayList<AiSearchMatchItem>()
        val seenClusterIndices = HashSet<Int>()
        val seenMessageKeys = HashSet<String>()

        if (matchesArr != null) {
            for (i in 0 until matchesArr.length()) {
                val item = matchesArr.optJSONObject(i) ?: continue
                val rawAnchor = item.opt("anchorIndex")
                val anchorIdx = when (rawAnchor) {
                    is Number -> rawAnchor.toInt()
                    is String -> rawAnchor.trim().removePrefix("#").toIntOrNull()
                    else -> null
                } ?: continue
                val ref = rerankInput.anchorByIndex[anchorIdx] ?: continue
                if (!seenClusterIndices.add(ref.clusterIndex)) continue
                val msgKey = "${ref.roomId}:${ref.messageId}"
                if (!seenMessageKeys.add(msgKey)) continue

                val relevance = when (optCleanString(item, "relevance").lowercase(Locale.ROOT)) {
                    "high", "高", "高度相关" -> AiSearchRelevance.HIGH
                    "low", "低", "可能相关" -> AiSearchRelevance.LOW
                    else -> AiSearchRelevance.MEDIUM
                }
                val title = optCleanString(item, "title").ifBlank { ref.snippet.take(22) }
                val reason = optCleanString(item, "reason")
                val quote = optCleanString(item, "quote").ifBlank { ref.snippet }

                out.add(
                    AiSearchMatchItem(
                        roomId = ref.roomId,
                        roomName = ref.roomName,
                        isGroup = ref.isGroup,
                        messageId = ref.messageId,
                        senderName = ref.senderName,
                        timeMs = ref.timeMs,
                        timeText = ref.timeText,
                        title = title,
                        reason = reason,
                        quote = quote,
                        relevance = relevance,
                        matchedKeywords = ref.matchedKeywords,
                    ),
                )
                if (out.size >= 8) break
            }
        }

        val finalSummary = summary.ifBlank {
            if (out.isNotEmpty()) "找到 ${out.size} 段相关聊天记录，点击可直接定位原消息。" else "未找到与描述高度匹配的聊天记录，可换个说法或补充时间/群聊线索试试。"
        }
        return AiSearchRerankOutcome(summary = finalSummary, matches = out)
    }

    fun clusterLocalMessages(
        hitsByKeyword: Map<String, List<Message>>,
        roomLookup: Map<Long, Room>,
        maxClusters: Int = 16,
        nowMs: Long = System.currentTimeMillis(),
    ): List<AiSearchClusterCandidate> {
        data class LocalHit(
            val roomId: Long,
            val message: Message,
            val matchedKeywords: LinkedHashSet<String>,
        )

        val allKeywords = hitsByKeyword.keys.filter { it.isNotBlank() }
        val lowerKeywords = allKeywords.map { it to it.lowercase(Locale.ROOT) }
        val hitMap = LinkedHashMap<String, LocalHit>()

        for ((kw, messages) in hitsByKeyword) {
            for (msg in messages) {
                if (msg.deleted || msg.system || msg.roomId == 0L || msg.id.isBlank()) continue
                val key = "${msg.roomId}:${msg.id}"
                val existing = hitMap[key]
                if (existing != null) {
                    if (kw.isNotBlank()) existing.matchedKeywords.add(kw)
                } else {
                    val matched = LinkedHashSet<String>()
                    if (kw.isNotBlank()) matched.add(kw)
                    val lowerText = (msg.content + " " + msg.username + " " + (msg.replyTo?.content.orEmpty()))
                        .lowercase(Locale.ROOT)
                    for ((rawKw, lowerKw) in lowerKeywords) {
                        if (lowerText.contains(lowerKw)) matched.add(rawKw)
                    }
                    hitMap[key] = LocalHit(msg.roomId, msg, matched)
                }
            }
        }

        if (hitMap.isEmpty()) return emptyList()

        val byRoom = hitMap.values.groupBy { it.roomId }
        val out = ArrayList<AiSearchClusterCandidate>()

        for ((roomId, hits) in byRoom) {
            val sorted = hits.sortedWith(compareBy<LocalHit> { it.message.time }.thenBy { it.message.id })
            val bucket = ArrayList<LocalHit>()
            fun flush() {
                if (bucket.isEmpty()) return
                val kwSet = LinkedHashSet<String>()
                var anchor = bucket[0]
                var anchorScore = -1.0
                for (h in bucket) {
                    kwSet.addAll(h.matchedKeywords)
                    val s = h.matchedKeywords.sumOf { keywordWeight(it) }
                    if (s > anchorScore) {
                        anchorScore = s
                        anchor = h
                    }
                }
                val kwScore = kwSet.sumOf { keywordWeight(it) }
                val multiBonus = if (kwSet.size >= 2) (kwSet.size - 1) * 3.5 else 0.0
                val densityBonus = minOf(bucket.size, 6) * 0.4
                val latestTime = bucket.last().message.time
                val ageDays = if (latestTime > 0L) ((nowMs - latestTime).coerceAtLeast(0L) / 86_400_000.0) else 365.0
                val recencyBonus = 0.8 / (1.0 + ageDays / 30.0)
                val score = kwScore + multiBonus + densityBonus + recencyBonus
                val roomName = roomLookup[roomId]?.roomName.orEmpty()
                out.add(
                    AiSearchClusterCandidate(
                        roomId = roomId,
                        roomName = roomName,
                        anchorMessageId = anchor.message.id,
                        anchorTime = anchor.message.time,
                        score = score,
                        matchedKeywords = kwSet.toList(),
                        hitMessageIds = bucket.map { it.message.id },
                        messages = bucket.map { it.message }.take(MAX_CLUSTER_MESSAGES),
                    ),
                )
                bucket.clear()
            }

            for (h in sorted) {
                if (bucket.isEmpty()) {
                    bucket.add(h)
                } else {
                    val gapOk = abs(h.message.time - bucket.last().message.time) <= CLUSTER_GAP_MS
                    val spanOk = abs(h.message.time - bucket.first().message.time) <= CLUSTER_MAX_SPAN_MS
                    if (gapOk && spanOk) {
                        bucket.add(h)
                    } else {
                        flush()
                        bucket.add(h)
                    }
                }
            }
            flush()
        }

        return out
            .sortedWith(compareByDescending<AiSearchClusterCandidate> { it.score }.thenByDescending { it.anchorTime })
            .take(maxClusters.coerceAtLeast(1))
    }

    private fun buildFallbackMatches(
        rerankInput: AiSearchRerankInput,
        summary: String,
    ): AiSearchRerankOutcome {
        val matches = rerankInput.clusterDefaultAnchorByIdx.values
            .take(5)
            .map { ref ->
                AiSearchMatchItem(
                    roomId = ref.roomId,
                    roomName = ref.roomName,
                    isGroup = ref.isGroup,
                    messageId = ref.messageId,
                    senderName = ref.senderName,
                    timeMs = ref.timeMs,
                    timeText = ref.timeText,
                    title = ref.matchedKeywords.take(3).joinToString(" / ").ifBlank { "候选对话片段" },
                    reason = if (ref.matchedKeywords.isNotEmpty()) {
                        "命中关键词：${ref.matchedKeywords.joinToString("、")}"
                    } else {
                        "与搜索条件相关"
                    },
                    quote = ref.snippet,
                    relevance = AiSearchRelevance.MEDIUM,
                    matchedKeywords = ref.matchedKeywords,
                )
            }
        return AiSearchRerankOutcome(summary = summary, matches = matches)
    }

    private fun keywordWeight(keyword: String): Double {
        val len = keyword.length
        if (len <= 1) return 0.55
        return 1.0 + minOf(len - 1, 7) * 0.16
    }

    private fun mergeUniqueKeywords(
        primary: List<String>,
        fallback: List<String>,
        maxCount: Int,
    ): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>(maxCount)
        fun addAll(source: List<String>) {
            for (raw in source) {
                val clean = raw.trim().replace(WHITESPACE_REGEX, " ")
                if (clean.isEmpty() || clean.length > 32) continue
                val key = clean.lowercase(Locale.ROOT)
                if (seen.add(key)) {
                    out.add(clean)
                    if (out.size >= maxCount) return
                }
            }
        }
        addAll(primary)
        if (out.size < maxCount) addAll(fallback)
        return out
    }

    private fun extractJsonObject(raw: String): JSONObject? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val cleaned = trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        runCatching { return JSONObject(cleaned) }

        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return runCatching { JSONObject(cleaned.substring(firstBrace, lastBrace + 1)) }.getOrNull()
        }
        return null
    }

    private fun optCleanString(obj: JSONObject?, key: String): String {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return ""
        val raw = obj.opt(key) ?: return ""
        if (raw === JSONObject.NULL) return ""
        return (raw as? String)?.trim().orEmpty()
    }

    private fun readStringArray(obj: JSONObject?, key: String, maxCount: Int): List<String> {
        val arr = obj?.optJSONArray(key) ?: return emptyList()
        val out = ArrayList<String>(minOf(arr.length(), maxCount))
        for (i in 0 until arr.length()) {
            val raw = arr.opt(i)
            if (raw == null || raw === JSONObject.NULL) continue
            val s = raw.toString().trim()
            if (s.isNotEmpty() && !s.equals("null", ignoreCase = true)) {
                out.add(s)
                if (out.size >= maxCount) break
            }
        }
        return out
    }

    private fun parseDateBound(raw: String, isEnd: Boolean, zoneId: ZoneId): Long? {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.equals("null", ignoreCase = true)) return null
        val date = runCatching { LocalDate.parse(clean.take(10), FMT_DATE) }.getOrNull() ?: return null
        return if (isEnd) {
            date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        } else {
            date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        }
    }

    private fun formatMessageTime(msg: Message, currentYear: Int, zoneId: ZoneId): String {
        if (msg.time > 0L) {
            val zdt = Instant.ofEpochMilli(msg.time).atZone(zoneId)
            return if (zdt.year == currentYear) zdt.format(FMT_MD_HM) else zdt.format(FMT_YMD_HM)
        }
        return msg.timestamp.trim().ifEmpty { "--:--" }
    }

    private fun resolveSenderLabel(msg: Message): String {
        val clean = msg.username.replace('\n', ' ').replace('\r', ' ').trim()
        return clean.ifEmpty { if (msg.senderId != 0L) msg.senderId.toString() else "成员" }
    }

    private fun formatMessageBody(msg: Message): String {
        val parts = ArrayList<String>(2)
        val forwardCard = MessageFormatter.parseForwardCard(msg.content, msg.code)
        val richCard = if (forwardCard == null) MessageFormatter.parseRichCard(msg.content, msg.code) else null
        val plain = MessageFormatter.toPlainPreviewText(msg.content, msg.code)
            .trim()
            .replace(WHITESPACE_REGEX, " ")
        if (plain.isNotEmpty()) {
            parts.add(if (plain.length <= MAX_SINGLE_MESSAGE_CHARS) plain else plain.take(MAX_SINGLE_MESSAGE_CHARS - 1) + "…")
        }
        if (forwardCard != null && plain != forwardCard.title) {
            parts.add("[合并转发: ${forwardCard.title}]")
        } else if (richCard != null) {
            val title = richCard.title.take(40)
            parts.add("[${richCard.appLabel.ifBlank { "卡片" }}: $title]")
        }
        val effectiveFiles = MessageFormatter.filterRedundantCardFiles(msg.files, richCard)
        if (effectiveFiles.isNotEmpty()) {
            var photos = 0
            var stickers = 0
            for (f in effectiveFiles) {
                when {
                    f.isImage -> if (MessageVisualClassifier.isDeclaredSticker(f)) stickers++ else photos++
                    f.isVideo -> parts.add("[视频]")
                    f.isAudio -> parts.add("[语音]")
                    else -> parts.add(f.name?.takeIf { it.isNotBlank() }?.let { "[文件: $it]" } ?: "[文件]")
                }
            }
            if (photos > 0) parts.add(if (photos > 1) "[图片×$photos]" else "[图片]")
            if (stickers > 0) parts.add("[表情]")
        }
        return parts.joinToString(" ").ifBlank { "[消息]" }
    }

    private fun buildSnippet(msg: Message, body: String): String {
        val resolved = ReplyPreviewFormatter.resolve(ReplyPreview.fromMessage(msg)).text.trim()
        val chosen = if (resolved.isNotBlank() && resolved != "[消息]") resolved else body
        val clean = chosen.replace(WHITESPACE_REGEX, " ").trim()
        return if (clean.length <= MAX_SNIPPET_CHARS) clean else clean.take(MAX_SNIPPET_CHARS - 1) + "…"
    }
}
