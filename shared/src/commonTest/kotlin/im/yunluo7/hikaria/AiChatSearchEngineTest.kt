// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ai.AiChatSearchEngine
import im.yunluo7.hikaria.ai.AiSearchRelevance
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AiChatSearchEngineTest {

    @Test
    fun parseQueryPlanValidatesRoomIdsDatesAndKeywords() {
        val zone = ZoneId.of("Asia/Shanghai")
        val raw = """
            ```json
            {
              "intent": "找关于用AI给图片染色和改模型的讨论",
              "keywords": ["染色", "改模", "模型", "AI"],
              "broadKeywords": ["上色", "修图", "AI"],
              "roomIds": [-200, -99999],
              "senderHints": ["木苒"],
              "startDate": "2026-12-25",
              "endDate": "2026-12-31"
            }
            ```
        """.trimIndent()
        val plan = AiChatSearchEngine.parseQueryPlan(
            rawResponse = raw,
            originalQuery = "之前给图片染色改模",
            knownRoomIds = setOf(-200L, -300L),
            zoneId = zone,
        )
        assertEquals("找关于用AI给图片染色和改模型的讨论", plan.intent)
        assertEquals(listOf("染色", "改模", "模型", "AI"), plan.keywords)
        assertTrue("上色" in plan.broadKeywords)
        assertTrue("AI" !in plan.broadKeywords)
        assertEquals(listOf(-200L), plan.roomIds)
        assertEquals(listOf("木苒"), plan.senderHints)
        assertEquals(
            ZonedDateTime.of(2026, 12, 25, 0, 0, 0, 0, zone).toInstant().toEpochMilli(),
            plan.startTimeMs,
        )
        assertEquals(
            ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone).toInstant().toEpochMilli() - 1L,
            plan.endTimeMs,
        )
    }

    @Test
    fun clusterLocalMessagesAndRerankMapValidAnchors() {
        val zone = ZoneId.of("Asia/Shanghai")
        val base = ZonedDateTime.of(2026, 12, 30, 16, 10, 0, 0, zone).toInstant().toEpochMilli()
        val rooms = mapOf(
            -100L to Room(roomId = -100L, roomName = "杂谈群"),
            -200L to Room(roomId = -200L, roomName = "月之嗦面"),
        )
        val mNoise = Message("n1", -100L, 1L, "路人", "显卡又涨价了", "16:00", time = base - 600_000L)
        val m1 = Message("m1", -200L, 2L, "木苒", "让ai给我染色看看", "16:10", time = base)
        val m2 = Message("m2", -200L, 2L, "木苒", "谁教我这样改模的", "16:15", time = base + 300_000L)

        val clusters = AiChatSearchEngine.clusterLocalMessages(
            hitsByKeyword = mapOf(
                "显卡" to listOf(mNoise),
                "染色" to listOf(m1),
                "改模" to listOf(m2),
            ),
            roomLookup = rooms,
            nowMs = base + 600_000L,
        )
        assertEquals(2, clusters.size)
        assertEquals(-200L, clusters[0].roomId)

        val rerankInput = AiChatSearchEngine.prepareRerankContext(
            clusters = clusters,
            roomLookup = rooms,
            nowMs = base + 600_000L,
            zoneId = zone,
        )
        assertTrue(rerankInput.promptTranscript.contains("月之嗦面"))
        assertTrue(rerankInput.anchorByIndex.size == 3)

        val rerankJson = """
            {
              "summary": "找到 1 段高度相关的记录。",
              "matches": [
                {
                  "anchorIndex": 1,
                  "relevance": "high",
                  "title": "AI 图片染色与改模讨论",
                  "reason": "木苒先让 AI 给图片染色，随后讨论改模。",
                  "quote": "让ai给我染色看看"
                },
                {
                  "anchorIndex": 2,
                  "relevance": "high",
                  "title": "同一片段重复项应去重",
                  "reason": "同片段",
                  "quote": "谁教我这样改模的"
                },
                {
                  "anchorIndex": 999,
                  "relevance": "low",
                  "title": "越界编号应忽略",
                  "reason": "无效",
                  "quote": "无效"
                }
              ]
            }
        """.trimIndent()
        val outcome = AiChatSearchEngine.parseRerankResult(rerankJson, rerankInput)
        assertEquals(1, outcome.matches.size)
        assertEquals("m1", outcome.matches[0].messageId)
        assertEquals(-200L, outcome.matches[0].roomId)
        assertEquals(AiSearchRelevance.HIGH, outcome.matches[0].relevance)

        // Malformed AI response degrades gracefully to cluster-anchor matches.
        val fallback = AiChatSearchEngine.parseRerankResult("not valid json", rerankInput)
        assertEquals(2, fallback.matches.size)

        // Pinned roomIds produce explicit scoped prompt.
        val pinnedPrompt = AiChatSearchEngine.buildPlanUserPrompt(
            query = "昨天聊的工具",
            rooms = rooms.values.toList(),
            pinnedRoomIds = listOf(-200L),
            nowMs = base + 600_000L,
            zoneId = zone,
        )
        assertTrue(pinnedPrompt.contains("月之嗦面"))
        assertTrue(pinnedPrompt.contains("-200"))
    }
}
