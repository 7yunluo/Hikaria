// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ai.AiApiFormat
import im.yunluo7.hikaria.ai.AiChatClient
import im.yunluo7.hikaria.ai.AiChatImageAttachment
import im.yunluo7.hikaria.ai.AiConfig
import im.yunluo7.hikaria.ai.AiConfigCodec
import im.yunluo7.hikaria.ai.AiEndpointPolicy
import im.yunluo7.hikaria.ai.AiMessageSummaryEngine
import im.yunluo7.hikaria.ai.AiModelConfig
import im.yunluo7.hikaria.ai.AiSummaryBlock
import im.yunluo7.hikaria.ai.AiSummaryDetailLevel
import im.yunluo7.hikaria.ai.AiSummaryInlinePart
import im.yunluo7.hikaria.ai.AiSummaryParser
import im.yunluo7.hikaria.ai.AiSummaryRange
import im.yunluo7.hikaria.ai.AiSummaryRoomState
import im.yunluo7.hikaria.ai.AiSummaryTaskPhase
import im.yunluo7.hikaria.ai.AiSummaryTimeCodec
import im.yunluo7.hikaria.ai.AiSummaryUnreadContext
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.ui.components.AiGlowEffect
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiConfigAndSummaryTest {

    @Test
    fun endpointPolicyResolvesOpenAiAnthropicAndGeminiUrls() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            AiEndpointPolicy.resolveChatEndpoint(AiApiFormat.OPENAI_COMPATIBLE, "https://api.openai.com"),
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            AiEndpointPolicy.resolveChatEndpoint(AiApiFormat.OPENAI_COMPATIBLE, "https://api.openai.com/v1/"),
        )
        assertEquals(
            "https://open.bigmodel.cn/api/paas/v4/chat/completions",
            AiEndpointPolicy.resolveChatEndpoint(AiApiFormat.OPENAI_COMPATIBLE, "https://open.bigmodel.cn/api/paas/v4"),
        )
        assertEquals(
            "https://custom.example/v1/chat/completions",
            AiEndpointPolicy.resolveChatEndpoint(
                AiApiFormat.OPENAI_COMPATIBLE,
                "https://custom.example/v1/chat/completions",
            ),
        )
        assertEquals(
            "http://localhost:11434/v1/chat/completions",
            AiEndpointPolicy.resolveChatEndpoint(AiApiFormat.OPENAI_COMPATIBLE, "localhost:11434/v1"),
        )
        assertTrue(AiEndpointPolicy.isLocalAddress("localhost:11434/v1"))
        assertFalse(AiEndpointPolicy.isLocalAddress("https://api.openai.com/v1"))

        assertEquals(
            "https://api.anthropic.com/v1/messages",
            AiEndpointPolicy.resolveChatEndpoint(AiApiFormat.ANTHROPIC, "https://api.anthropic.com"),
        )
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            AiEndpointPolicy.resolveChatEndpoint(AiApiFormat.ANTHROPIC, "https://api.anthropic.com/v1"),
        )

        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
            AiEndpointPolicy.resolveChatEndpoint(
                AiApiFormat.GEMINI,
                "https://generativelanguage.googleapis.com",
                model = "gemini-2.5-flash",
            ),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse",
            AiEndpointPolicy.resolveStreamChatEndpoint(
                AiApiFormat.GEMINI,
                "https://generativelanguage.googleapis.com/v1beta",
                model = "gemini-2.5-flash",
            ),
        )
        assertNull(
            AiEndpointPolicy.resolveChatEndpoint(
                AiApiFormat.GEMINI,
                "https://generativelanguage.googleapis.com/v1beta",
                model = "",
                allowPlaceholderModel = false,
            ),
        )
    }

    @Test
    fun configCodecRoundTripsAndSanitizes() {
        val original = AiConfig(
            defaultModel = AiModelConfig(
                apiFormat = AiApiFormat.ANTHROPIC,
                baseUrl = "  https://api.anthropic.com/v1  ",
                apiKey = "  sk-ant-test-key  ",
                model = "  claude-sonnet-4-5  ",
            ),
        )
        val encoded = AiConfigCodec.encodeString(original)
        val decoded = AiConfigCodec.decodeString(encoded)
        assertEquals(AiApiFormat.ANTHROPIC, decoded.defaultModel.apiFormat)
        assertEquals("https://api.anthropic.com/v1", decoded.defaultModel.baseUrl)
        assertEquals("sk-ant-test-key", decoded.defaultModel.apiKey)
        assertEquals("claude-sonnet-4-5", decoded.defaultModel.model)
        assertTrue(decoded.isConfigured)
        assertFalse(AiConfig().isConfigured)
    }

    @Test
    fun chatClientExtractsStreamAndNonStreamDeltasAcrossFormats() {
        assertEquals(
            "你好",
            AiChatClient.extractStreamDelta(
                AiApiFormat.OPENAI_COMPATIBLE,
                """{"choices":[{"delta":{"content":"你好","reasoning_content":"思考中"}}]}""",
            ),
        )
        assertEquals(
            "世界",
            AiChatClient.extractStreamDelta(
                AiApiFormat.ANTHROPIC,
                """{"type":"content_block_delta","delta":{"type":"text_delta","text":"世界"}}""",
            ),
        )
        assertEquals(
            "结果",
            AiChatClient.extractStreamDelta(
                AiApiFormat.GEMINI,
                """{"candidates":[{"content":{"parts":[{"thought":true,"text":"internal"},{"text":"结果"}]}}]}""",
            ),
        )
        assertEquals(
            listOf("deepseek-chat", "gpt-4o-mini"),
            AiChatClient.parseModelsResponse(
                AiApiFormat.OPENAI_COMPATIBLE,
                """{"data":[{"id":"gpt-4o-mini"},{"id":"deepseek-chat"},{"id":"gpt-4o-mini"}]}""",
            ),
        )
        assertEquals(
            listOf("gemini-2.5-flash"),
            AiChatClient.parseModelsResponse(
                AiApiFormat.GEMINI,
                """{"models":[{"name":"models/gemini-2.5-flash"}]}""",
            ),
        )
    }

    @Test
    fun summaryEnginePreparesTimeAndUnreadRangesAccurately() {
        val zone = ZoneId.of("Asia/Shanghai")
        // 2026-12-31 is a Thursday; Monday of that week is 2026-12-28.
        val nowMs = ZonedDateTime.of(2026, 12, 31, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
        val lastWeekMs = ZonedDateTime.of(2026, 12, 27, 20, 0, 0, 0, zone).toInstant().toEpochMilli()
        val mondayMs = ZonedDateTime.of(2026, 12, 28, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val yesterdayWithin24hMs = ZonedDateTime.of(2026, 12, 30, 18, 30, 0, 0, zone).toInstant().toEpochMilli()
        val todayMorning1 = ZonedDateTime.of(2026, 12, 31, 9, 15, 0, 0, zone).toInstant().toEpochMilli()
        val todayMorning2 = ZonedDateTime.of(2026, 12, 31, 9, 18, 0, 0, zone).toInstant().toEpochMilli()

        val msgs = listOf(
            Message(
                id = "m-last-week",
                roomId = -100L,
                senderId = 1L,
                username = "张三",
                content = "上周日的消息",
                timestamp = "20:00",
                time = lastWeekMs,
            ),
            Message(
                id = "m-monday",
                roomId = -100L,
                senderId = 1L,
                username = "张三",
                content = "周一排期讨论",
                timestamp = "10:00",
                time = mondayMs,
            ),
            Message(
                id = "m-yesterday",
                roomId = -100L,
                senderId = 1L,
                username = "张三",
                content = "昨晚的消息",
                timestamp = "18:30",
                time = yesterdayWithin24hMs,
            ),
            Message(
                id = "m-sys",
                roomId = -100L,
                senderId = 0L,
                username = "",
                content = "系统提示",
                timestamp = "09:14",
                time = todayMorning1 - 60_000L,
                system = true,
            ),
            Message(
                id = "m-1",
                roomId = -100L,
                senderId = 1L,
                username = "张三",
                content = "下午三点开评审会",
                timestamp = "09:15",
                time = todayMorning1,
            ),
            Message(
                id = "m-2",
                roomId = -100L,
                senderId = 2L,
                username = "李四",
                content = "收到，我带接口文档",
                timestamp = "09:18",
                time = todayMorning2,
                replyTo = ReplyPreview(messageId = "m-1", username = "张三", content = "下午三点开评审会"),
                files = listOf(MessageFile(type = "application/pdf", name = "api-v2.pdf")),
            ),
            Message(
                id = "pending-temp",
                roomId = -100L,
                senderId = 2L,
                username = "李四",
                content = "正在发送中",
                timestamp = "09:19",
                time = todayMorning2 + 10_000L,
            ),
        )

        val todayPrepared = AiMessageSummaryEngine.prepareTranscript(
            roomName = "开发群",
            isGroup = true,
            messages = msgs,
            range = AiSummaryRange.TODAY,
            nowMs = nowMs,
            zoneId = zone,
        )
        assertEquals(listOf("m-1", "m-2"), todayPrepared.refs.map { it.messageId })
        assertTrue(todayPrepared.transcript.contains("[#1] [09:15] 张三: 下午三点开评审会"))
        assertTrue(todayPrepared.transcript.contains("[#2] [09:18] 李四（回复 #1）: 收到，我带接口文档 [文件: api-v2.pdf]"))
        assertFalse(todayPrepared.transcript.contains("系统提示"))
        assertFalse(todayPrepared.transcript.contains("正在发送中"))

        val last24hPrepared = AiMessageSummaryEngine.prepareTranscript(
            roomName = "开发群",
            isGroup = true,
            messages = msgs,
            range = AiSummaryRange.LAST_24_HOURS,
            nowMs = nowMs,
            zoneId = zone,
        )
        assertEquals(listOf("m-yesterday", "m-1", "m-2"), last24hPrepared.refs.map { it.messageId })

        val weekPrepared = AiMessageSummaryEngine.prepareTranscript(
            roomName = "开发群",
            isGroup = true,
            messages = msgs,
            range = AiSummaryRange.THIS_WEEK,
            nowMs = nowMs,
            zoneId = zone,
        )
        assertEquals(listOf("m-monday", "m-yesterday", "m-1", "m-2"), weekPrepared.refs.map { it.messageId })

        val unreadByAnchor = AiMessageSummaryEngine.prepareTranscript(
            roomName = "开发群",
            isGroup = true,
            messages = msgs,
            range = AiSummaryRange.FROM_UNREAD,
            unreadContext = AiSummaryUnreadContext(unreadCount = 2, anchorMessageId = "m-yesterday"),
            nowMs = nowMs,
            zoneId = zone,
        )
        assertEquals(listOf("m-yesterday", "m-1", "m-2"), unreadByAnchor.refs.map { it.messageId })

        val unreadByCount = AiMessageSummaryEngine.prepareTranscript(
            roomName = "开发群",
            isGroup = true,
            messages = msgs,
            range = AiSummaryRange.FROM_UNREAD,
            unreadContext = AiSummaryUnreadContext(unreadCount = 2, anchorMessageId = null),
            nowMs = nowMs,
            zoneId = zone,
        )
        assertEquals(listOf("m-1", "m-2"), unreadByCount.refs.map { it.messageId })

        val unreadEmpty = AiMessageSummaryEngine.prepareTranscript(
            roomName = "开发群",
            isGroup = true,
            messages = msgs,
            range = AiSummaryRange.FROM_UNREAD,
            unreadContext = null,
            nowMs = nowMs,
            zoneId = zone,
        )
        assertTrue(unreadEmpty.refs.isEmpty())
        assertEquals(AiSummaryRange.TODAY, AiMessageSummaryEngine.defaultRange(null))
        assertEquals(
            AiSummaryRange.FROM_UNREAD,
            AiMessageSummaryEngine.defaultRange(AiSummaryUnreadContext(unreadCount = 3)),
        )
    }

    @Test
    fun customTimeCodecHandlesMdHmYearRolloverAndChunkSplittingPreservesAllMessages() {
        val zone = ZoneId.of("Asia/Shanghai")
        val jan1Noon = ZonedDateTime.of(2027, 1, 1, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
        val window = AiSummaryTimeCodec.parseWindow(
            startText = "12-31 22:00",
            endText = "01-01 10:30",
            nowMs = jan1Noon,
            zoneId = zone,
        ).getOrThrow()
        assertEquals(
            ZonedDateTime.of(2026, 12, 31, 22, 0, 0, 0, zone).toInstant().toEpochMilli(),
            window.startEpochMs,
        )
        assertEquals(
            ZonedDateTime.of(2027, 1, 1, 10, 30, 59, 999_000_000, zone).toInstant().toEpochMilli(),
            window.endEpochMs,
        )
        assertTrue(
            AiSummaryTimeCodec.parseWindow("01-01 11:00", "01-01 09:00", jan1Noon, zone).isFailure,
        )

        // Verify zero message dropping & global index preservation across multiple chunks.
        val baseTime = ZonedDateTime.of(2026, 12, 31, 22, 5, 0, 0, zone).toInstant().toEpochMilli()
        val manyMessages = (1..80).map { i ->
            Message(
                id = "m-$i",
                roomId = -200L,
                senderId = i.toLong(),
                username = "成员$i",
                content = "第${i}条消息内容：" + "测试讨论文本".repeat(12),
                timestamp = "22:05",
                time = baseTime + i * 60_000L,
            )
        }
        val prepared = AiMessageSummaryEngine.prepareTranscript(
            roomName = "大群",
            isGroup = true,
            messages = manyMessages,
            range = AiSummaryRange.CUSTOM_TIME,
            customTimeWindow = window,
            nowMs = jan1Noon,
            zoneId = zone,
            chunkMaxChars = 1_800,
        )
        assertEquals(80, prepared.refs.size)
        assertTrue(prepared.chunks.size >= 3)
        assertEquals(80, prepared.chunks.sumOf { it.messageCount })
        assertTrue(prepared.chunks.first().transcript.contains("[#1]"))
        assertTrue(prepared.chunks.last().transcript.contains("[#80]"))
        assertEquals("m-1", prepared.refByIndex[1]?.messageId)
        assertEquals("m-80", prepared.refByIndex[80]?.messageId)
    }

    @Test
    fun summaryParserExtractsKeyAnchorsCollapsesBurstsAndCapsPerBlock() {
        val baseTime = 1_700_000_000_000L
        val prepared = AiMessageSummaryEngine.prepareTranscript(
            roomName = "测试群",
            isGroup = true,
            messages = listOf(
                Message("msg-1", -1L, 1L, "Alice", "确定周五发布", "10:00", time = baseTime),
                Message("msg-2", -1L, 2L, "Bob", "顺便补一下单测", "10:01", time = baseTime + 60_000L),
                Message("msg-3", -1L, 3L, "Carol", "我来负责发版公告", "10:15", time = baseTime + 15 * 60_000L),
                Message("msg-4", -1L, 4L, "Dave", "晚点发群公告", "10:45", time = baseTime + 45 * 60_000L),
            ),
            range = AiSummaryRange.LAST_24_HOURS,
            nowMs = baseTime + 60 * 60_000L,
            zoneId = ZoneId.of("Asia/Shanghai"),
        )

        val markdown = """
            ### 总体概览
            团队确认了发布时间与分工 [#1, #3]。

            ### 主要话题
            - **发布安排**：确认周五发版并补齐单测 [#1] [#2]，随后确认公告负责人 [#3] [#4]，截图见 [图片] 说明，忽略越界 [#99]。
            - **范围引用**：连续讨论只取起点 [#1-#2] 并通知 `Carol` [#3]。
        """.trimIndent()

        val doc = AiSummaryParser.parse(markdown, prepared.refByIndex)
        assertEquals(5, doc.blocks.size)
        assertTrue(doc.blocks[0] is AiSummaryBlock.Heading)
        val overview = doc.blocks[1] as AiSummaryBlock.Paragraph
        assertEquals(listOf("msg-1", "msg-3"), overview.refs.map { it.messageId })

        val firstBullet = doc.blocks[3] as AiSummaryBlock.BulletItem
        // #2 collapsed into burst with #1 (within 1 min & index gap 1), #4 capped by max 2 refs per block.
        assertEquals(listOf("msg-1", "msg-3"), firstBullet.refs.map { it.messageId })
        assertTrue(firstBullet.parts.any { it is AiSummaryInlinePart.Bold && it.text == "发布安排" })
        assertTrue(firstBullet.parts.any { it is AiSummaryInlinePart.Plain && it.text.contains("[图片]") })
        assertFalse(firstBullet.parts.any { it is AiSummaryInlinePart.Plain && it.text.contains("#99") })

        val secondBullet = doc.blocks[4] as AiSummaryBlock.BulletItem
        assertEquals(listOf("msg-1", "msg-3"), secondBullet.refs.map { it.messageId })

        val plainCopy = AiSummaryParser.toPlainCopyText(markdown, prepared.refByIndex)
        assertTrue(plainCopy.contains("Alice"))
        assertFalse(plainCopy.contains("[#1"))
    }

    @Test
    fun activeRoomListNoticesFiltersCompletedAndFailedInLatestOrder() {
        val states = listOf(
            AiSummaryRoomState(
                roomId = -1L,
                roomName = "进行中",
                phase = AiSummaryTaskPhase.STREAMING,
                hasRoomListNotice = true,
                updatedAtMs = 300L,
            ),
            AiSummaryRoomState(
                roomId = -2L,
                roomName = "较早完成",
                phase = AiSummaryTaskPhase.COMPLETED,
                hasUnseenCompletion = true,
                hasRoomListNotice = true,
                updatedAtMs = 100L,
            ),
            AiSummaryRoomState(
                roomId = -3L,
                roomName = "已忽略",
                phase = AiSummaryTaskPhase.COMPLETED,
                hasUnseenCompletion = true,
                hasRoomListNotice = false,
                updatedAtMs = 500L,
            ),
            AiSummaryRoomState(
                roomId = -4L,
                roomName = "最新失败",
                phase = AiSummaryTaskPhase.FAILED,
                hasUnseenCompletion = true,
                hasRoomListNotice = true,
                updatedAtMs = 200L,
            ),
        )
        val active = AiMessageSummaryEngine.activeRoomListNotices(states)
        assertEquals(listOf(-4L, -2L), active.map { it.roomId })
        assertTrue(states[2].shouldShowStatusBanner)
        assertFalse(states[2].shouldShowRoomListNotice)

        val concisePrompt = AiMessageSummaryEngine.buildSystemPrompt(AiSummaryDetailLevel.CONCISE)
        val detailedPrompt = AiMessageSummaryEngine.buildSystemPrompt(AiSummaryDetailLevel.DETAILED)
        assertTrue(concisePrompt.contains("精简"))
        assertTrue(detailedPrompt.contains("详细"))
        assertNotEquals(concisePrompt, detailedPrompt)
    }

    @Test
    fun multimodalPayloadAndImageCandidateExtractionWorkAcrossFormats() {
        val sampleImg = AiChatImageAttachment(
            label = "[图片对应消息 #1，发送者：张三，时间：10:00]",
            mimeType = "image/jpeg",
            base64Data = "AQID",
        )
        val openAiTextOnly = AiChatClient.buildChatPayload(
            config = AiModelConfig(AiApiFormat.OPENAI_COMPATIBLE, "https://api.openai.com", "k", "gpt-4o-mini"),
            systemPrompt = "sys",
            userPrompt = "hello",
            images = emptyList(),
            temperature = 0.3,
            maxTokens = null,
            stream = true,
        )
        assertEquals(
            "hello",
            openAiTextOnly.getJSONArray("messages").getJSONObject(1).getString("content"),
        )

        val openAiVision = AiChatClient.buildChatPayload(
            config = AiModelConfig(AiApiFormat.OPENAI_COMPATIBLE, "https://api.openai.com", "k", "gpt-4o-mini"),
            systemPrompt = "sys",
            userPrompt = "hello",
            images = listOf(sampleImg),
            temperature = 0.3,
            maxTokens = null,
            stream = true,
        )
        val openAiContent = openAiVision.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertEquals(3, openAiContent.length())
        assertEquals("image_url", openAiContent.getJSONObject(2).getString("type"))
        assertEquals(
            "data:image/jpeg;base64,AQID",
            openAiContent.getJSONObject(2).getJSONObject("image_url").getString("url"),
        )

        val anthropicVision = AiChatClient.buildChatPayload(
            config = AiModelConfig(AiApiFormat.ANTHROPIC, "https://api.anthropic.com", "k", "claude-3-7-sonnet"),
            systemPrompt = "sys",
            userPrompt = "hello",
            images = listOf(sampleImg),
            temperature = 0.3,
            maxTokens = 1024,
            stream = true,
        )
        val anthropicContent = anthropicVision.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals(3, anthropicContent.length())
        assertEquals("image", anthropicContent.getJSONObject(2).getString("type"))
        assertEquals("AQID", anthropicContent.getJSONObject(2).getJSONObject("source").getString("data"))

        val geminiVision = AiChatClient.buildChatPayload(
            config = AiModelConfig(AiApiFormat.GEMINI, "https://generativelanguage.googleapis.com", "k", "gemini-2.5-flash"),
            systemPrompt = "sys",
            userPrompt = "hello",
            images = listOf(sampleImg),
            temperature = 0.3,
            maxTokens = null,
            stream = true,
        )
        val geminiParts = geminiVision.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals(3, geminiParts.length())
        assertEquals("image/jpeg", geminiParts.getJSONObject(2).getJSONObject("inline_data").getString("mime_type"))
        assertEquals("AQID", geminiParts.getJSONObject(2).getJSONObject("inline_data").getString("data"))

        val baseTime = 1_700_000_000_000L
        val msgs = (1..20).map { i ->
            Message(
                id = "m-$i",
                roomId = -1L,
                senderId = 1L,
                username = "Alice",
                content = "",
                timestamp = "10:00",
                time = baseTime + i * 60_000L,
                files = listOf(
                    MessageFile(
                        type = if (i % 2 == 0) "image/gif" else "image/png",
                        url = "https://example.com/img-$i.png",
                        picSubType = if (i == 1) 1 else 0,
                    ),
                ),
            )
        }
        val prepared = AiMessageSummaryEngine.prepareTranscript(
            roomName = "测试群",
            isGroup = true,
            messages = msgs,
            range = AiSummaryRange.LAST_24_HOURS,
            nowMs = baseTime + 30 * 60_000L,
            zoneId = ZoneId.of("Asia/Shanghai"),
        )
        // Odd indices 3,5,7,...,19 (9 photos); i=1 skipped as sticker (picSubType=1), even i skipped as gif.
        assertEquals(listOf(3, 5, 7, 9, 11, 13, 15, 17, 19), prepared.imageCandidates.map { it.refIndex })
        val sampled = AiMessageSummaryEngine.selectImageCandidatesForRequest(prepared.imageCandidates, maxCount = 4)
        assertEquals(4, sampled.size)
        assertEquals(3, sampled.first().refIndex)
        assertEquals(19, sampled.last().refIndex)

        // Seamless periodic AI glow color loop continuity check.
        assertEquals(AiGlowEffect.samplePeriodicSpectrum(0f), AiGlowEffect.samplePeriodicSpectrum(1f))
        assertEquals(AiGlowEffect.samplePeriodicSpectrum(0.25f), AiGlowEffect.samplePeriodicSpectrum(1.25f))
        assertEquals(AiGlowEffect.samplePeriodicSpectrum(-0.25f), AiGlowEffect.samplePeriodicSpectrum(0.75f))

        // Reasoning delta, finish_reason, stream error, and keep-alive SSE fallback.
        assertEquals(
            "thinking...",
            AiChatClient.extractReasoningDelta(
                AiApiFormat.OPENAI_COMPATIBLE,
                """{"choices":[{"delta":{"reasoning_content":"thinking..."}}]}""",
            ),
        )
        assertEquals(
            "length",
            AiChatClient.extractFinishReason(
                AiApiFormat.OPENAI_COMPATIBLE,
                """{"choices":[{"delta":{},"finish_reason":"length"}]}""",
            ),
        )
        assertEquals(
            "quota exceeded",
            AiChatClient.extractStreamError("""{"error":{"message":"quota exceeded"}}"""),
        )
        assertEquals(
            "ok",
            AiChatClient.extractNonStreamOrSseText(
                AiApiFormat.OPENAI_COMPATIBLE,
                ": keep-alive\ndata: {\"choices\":[{\"delta\":{\"content\":\"ok\"}}]}\ndata: [DONE]",
            ),
        )
    }
}
