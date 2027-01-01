// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ai.AiApiFormat
import im.yunluo7.hikaria.ai.AiAssistantAgent
import im.yunluo7.hikaria.ai.AiAssistantCodec
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiAssistantMessage
import im.yunluo7.hikaria.ai.AiAssistantMessageRole
import im.yunluo7.hikaria.ai.AiAssistantPersonaPreset
import im.yunluo7.hikaria.ai.AiAssistantProfile
import im.yunluo7.hikaria.ai.DEFAULT_AI_ASSISTANT_PERSONA_PRESETS
import im.yunluo7.hikaria.ai.AiBriefingTask
import im.yunluo7.hikaria.ai.AiChatClient
import im.yunluo7.hikaria.ai.AiChatTurn
import im.yunluo7.hikaria.ai.AiChatTurnRole
import im.yunluo7.hikaria.ai.AiConfig
import im.yunluo7.hikaria.ai.AiConfigCodec
import im.yunluo7.hikaria.ai.AiFollowUpMode
import im.yunluo7.hikaria.ai.AiForwardSummaryEntry
import im.yunluo7.hikaria.ai.AiForwardSummaryKey
import im.yunluo7.hikaria.ai.AiForwardSummaryState
import im.yunluo7.hikaria.ai.AiForwardSummaryTree
import im.yunluo7.hikaria.ai.AiMessageJumpRef
import im.yunluo7.hikaria.ai.AiMessageSummaryEngine
import im.yunluo7.hikaria.ai.AiSummaryTaskPhase
import im.yunluo7.hikaria.ai.AiModelConfig
import im.yunluo7.hikaria.ai.AiModelProfile
import im.yunluo7.hikaria.ai.AiModelSlot
import im.yunluo7.hikaria.ai.AiModelSlots
import im.yunluo7.hikaria.ai.AiProviderConfig
import im.yunluo7.hikaria.ai.AiToolCall
import im.yunluo7.hikaria.ai.AiToolDefinition
import im.yunluo7.hikaria.ai.AiToolParameterSchema
import im.yunluo7.hikaria.ai.AiWebSearchConfig
import im.yunluo7.hikaria.ai.AiWebSearchFormat
import im.yunluo7.hikaria.ai.formatCompactTokenCount
import im.yunluo7.hikaria.ai.formatTokensPerSecond
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiAssistantTest {

    @Test
    fun multiModelConfigMigratesV1AndResolvesSlots() {
        val v1Json = """
            {
              "version": 1,
              "defaultModel": {
                "apiFormat": "openai_compatible",
                "baseUrl": "https://api.example.com/v1",
                "apiKey": "sk-test",
                "model": "deepseek-v4.1-flash"
              }
            }
        """.trimIndent()
        val migrated = AiConfigCodec.decodeString(v1Json)
        assertTrue(migrated.isConfigured)
        assertEquals(1, migrated.profiles.size)
        assertEquals("deepseek-v4.1-flash", migrated.resolveModel(AiModelSlot.CHAT).model)
        assertEquals("deepseek-v4.1-flash", migrated.resolveModel(AiModelSlot.BRIEFING).model)

        val multi = AiConfig(
            profiles = listOf(
                AiModelProfile(
                    id = "main",
                    name = "主力对话",
                    config = AiModelConfig(AiApiFormat.ANTHROPIC, "https://api.anthropic.com/v1", "k1", "claude-sonnet"),
                ),
                AiModelProfile(
                    id = "fast",
                    name = "轻量快模型",
                    config = AiModelConfig(AiApiFormat.OPENAI_COMPATIBLE, "https://api.example.com/v1", "k2", "gpt-4o-mini"),
                ),
            ),
            slots = AiModelSlots(
                chatProfileId = "main",
                summaryProfileId = "fast",
                searchProfileId = "fast",
                briefingProfileId = "",
            ),
        ).sanitized()
        val roundTrip = AiConfigCodec.decodeString(AiConfigCodec.encodeString(multi))
        assertEquals("claude-sonnet", roundTrip.resolveModel(AiModelSlot.CHAT).model)
        assertEquals("gpt-4o-mini", roundTrip.resolveModel(AiModelSlot.SUMMARY).model)
        assertEquals("gpt-4o-mini", roundTrip.resolveModel(AiModelSlot.SEARCH).model)
        // 空槽位应自动回退到主力对话模型
        assertEquals("claude-sonnet", roundTrip.resolveModel(AiModelSlot.BRIEFING).model)
        assertEquals("claude-sonnet", roundTrip.defaultModel.model)
        // v2 平铺模型应自动按端点归并生成对应提供商
        assertEquals(2, roundTrip.providers.size)
        assertTrue(roundTrip.profiles.all { it.providerId.isNotEmpty() })
    }

    @Test
    fun providerModelSeparationPropagatesCredentialsAndGroupsLegacyV2Profiles() {
        // 1. 两个遗留 v2 模型共用相同 API 地址和 Key 时，自动归并到同一提供商
        val legacyV2 = """
            {
              "version": 2,
              "profiles": [
                {
                  "id": "m1",
                  "name": "deepseek-chat",
                  "apiFormat": "openai_compatible",
                  "baseUrl": "https://api.deepseek.com/v1/",
                  "apiKey": "sk-shared",
                  "model": "deepseek-chat"
                },
                {
                  "id": "m2",
                  "name": "deepseek-reasoner",
                  "apiFormat": "openai_compatible",
                  "baseUrl": "https://api.deepseek.com/v1",
                  "apiKey": "sk-shared",
                  "model": "deepseek-reasoner"
                }
              ],
              "slots": { "chatProfileId": "m1", "summaryProfileId": "m2" }
            }
        """.trimIndent()
        val migrated = AiConfigCodec.decodeString(legacyV2)
        assertEquals(1, migrated.providers.size)
        assertEquals("DeepSeek", migrated.providers[0].displayName)
        assertEquals(migrated.providers[0].id, migrated.profiles[0].providerId)
        assertEquals(migrated.providers[0].id, migrated.profiles[1].providerId)

        // 2. 只改一次提供商的 API Key 与地址，旗下所有模型自动继承更新
        val updatedProvider = migrated.providers[0].copy(
            name = "主力中转",
            baseUrl = "https://relay.example.com/v1",
            apiKey = "sk-rotated-key",
        )
        val propagated = migrated.copy(providers = listOf(updatedProvider)).sanitized()
        assertEquals("https://relay.example.com/v1", propagated.resolveModel(AiModelSlot.CHAT).baseUrl)
        assertEquals("sk-rotated-key", propagated.resolveModel(AiModelSlot.CHAT).apiKey)
        assertEquals("https://relay.example.com/v1", propagated.resolveModel(AiModelSlot.SUMMARY).baseUrl)
        assertEquals("sk-rotated-key", propagated.resolveModel(AiModelSlot.SUMMARY).apiKey)

        // 3. 仅添加提供商但尚未添加模型时，提供商应完整保留且不伪造幽灵模型
        val providerOnly = AiConfig(
            providers = listOf(
                AiProviderConfig(
                    id = "p_empty",
                    name = "OpenRouter",
                    apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
                    baseUrl = "https://openrouter.ai/api/v1",
                    apiKey = "sk-or-123",
                ),
            ),
            profiles = emptyList(),
        ).sanitized()
        val roundTrippedEmpty = AiConfigCodec.decodeString(AiConfigCodec.encodeString(providerOnly))
        assertEquals(1, roundTrippedEmpty.providers.size)
        assertTrue(roundTrippedEmpty.profiles.isEmpty())
        assertFalse(roundTrippedEmpty.isConfigured)
        assertTrue(roundTrippedEmpty.hasAnyConfiguredProvider)

        // 4. 不同提供商存在同名模型时，显示名应自动附带提供商区分
        val dupNames = AiConfig(
            providers = listOf(
                AiProviderConfig("p1", "官方", AiApiFormat.OPENAI_COMPATIBLE, "https://api.openai.com/v1", "k1"),
                AiProviderConfig("p2", "中转站", AiApiFormat.OPENAI_COMPATIBLE, "https://relay.example.com/v1", "k2"),
            ),
            profiles = listOf(
                AiModelProfile(id = "m_a", name = "gpt-4o", providerId = "p1", model = "gpt-4o"),
                AiModelProfile(id = "m_b", name = "gpt-4o", providerId = "p2", model = "gpt-4o"),
            ),
        ).sanitized()
        assertEquals("gpt-4o (官方)", dupNames.modelDisplayLabel(dupNames.profiles[0]))
        assertEquals("gpt-4o (中转站)", dupNames.modelDisplayLabel(dupNames.profiles[1]))
    }

    @Test
    fun assistantIdsAndJumpUrlRoundTripSafely() {
        assertTrue(AiAssistantIds.isAiAssistantRoom(AiAssistantIds.PRIMARY_ROOM_ID))
        assertFalse(AiAssistantIds.isAiAssistantRoom(-10086L))
        assertFalse(AiAssistantIds.isAiAssistantRoom(123456789L))
        assertFalse(AiAssistantIds.isAiAssistantRoom(0L))

        val url = AiAssistantIds.buildJumpUrl(-10086L, "msg:123/abc def")
        val parsed = AiAssistantIds.parseJumpUrl(url)
        assertNotNull(parsed)
        assertEquals(-10086L, parsed.first)
        assertEquals("msg:123/abc def", parsed.second)
        assertNull(AiAssistantIds.parseJumpUrl("https://example.com"))
    }

    @Test
    fun contextTurnsRespectLatestDividerAndTokenBudget() {
        val history = listOf(
            AiAssistantMessage(id = "1", role = AiAssistantMessageRole.USER, content = "旧话题1", createdAt = 1L),
            AiAssistantMessage(id = "2", role = AiAssistantMessageRole.ASSISTANT, content = "旧回复1", createdAt = 2L),
            AiAssistantMessage(id = "3", role = AiAssistantMessageRole.DIVIDER, content = "新对话", createdAt = 3L),
            AiAssistantMessage(id = "4", role = AiAssistantMessageRole.USER, content = "新话题A", createdAt = 4L),
            AiAssistantMessage(id = "5", role = AiAssistantMessageRole.ASSISTANT, content = "新回复A", createdAt = 5L),
        )
        val turns = AiAssistantAgent.buildContextTurns(
            historyMessages = history,
            maxContextTokens = 16_000,
            latestUserText = "继续追问",
        )
        assertEquals(3, turns.size)
        assertEquals("新话题A", turns[0].text)
        assertEquals("新回复A", turns[1].text)
        assertEquals("继续追问", turns[2].text)

        // 当历史消息超出 Token 上限时，仅保留最新且能装入预算的消息 + 当前提问
        val bigOld = "这是一段很长的中文聊天内容用于测试上下文窗口截断逻辑。".repeat(60)
        val longHistory = listOf(
            AiAssistantMessage(id = "a", role = AiAssistantMessageRole.USER, content = bigOld, createdAt = 10L),
            AiAssistantMessage(id = "b", role = AiAssistantMessageRole.ASSISTANT, content = "简短总结", createdAt = 11L),
        )
        val trimmed = AiAssistantAgent.buildContextTurns(
            historyMessages = longHistory,
            maxContextTokens = 1_000,
            latestUserText = "最新问题",
            systemPromptTokens = 200,
        )
        assertEquals(2, trimmed.size)
        assertEquals("简短总结", trimmed[0].text)
        assertEquals("最新问题", trimmed[1].text)

        // 连续两条用户消息（插话场景）应合并为一个 USER 轮次以兼容三协议角色交替要求
        val consecutive = AiAssistantAgent.buildContextTurns(
            historyMessages = listOf(
                AiAssistantMessage(id = "u1", role = AiAssistantMessageRole.USER, content = "先看群A", createdAt = 1L),
            ),
            maxContextTokens = 16_000,
            latestUserText = "再看群B",
        )
        assertEquals(1, consecutive.size)
        assertTrue(consecutive[0].text.contains("先看群A"))
        assertTrue(consecutive[0].text.contains("再看群B"))
    }

    @Test
    fun toolCallStreamAccumulatorSupportsAllThreeProtocols() {
        // OpenAI incremental tool_calls
        val openAiAcc = AiChatClient.Companion.ToolCallStreamAccumulator()
        openAiAcc.consumeStreamChunk(
            AiApiFormat.OPENAI_COMPATIBLE,
            """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","function":{"name":"list_chats","arguments":"{\"que"}}]}}]}""",
        )
        openAiAcc.consumeStreamChunk(
            AiApiFormat.OPENAI_COMPATIBLE,
            """{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"ry\":\"手台\"}"}}]}}]}""",
        )
        val openAiCalls = openAiAcc.toToolCalls()
        assertEquals(1, openAiCalls.size)
        assertEquals("call_1", openAiCalls[0].id)
        assertEquals("list_chats", openAiCalls[0].name)
        assertEquals("""{"query":"手台"}""", openAiCalls[0].argumentsJson)

        // Anthropic content_block_start + input_json_delta
        val anthAcc = AiChatClient.Companion.ToolCallStreamAccumulator()
        anthAcc.consumeStreamChunk(
            AiApiFormat.ANTHROPIC,
            """{"type":"content_block_start","index":1,"content_block":{"type":"tool_use","id":"toolu_1","name":"search_chat_history"}}""",
        )
        anthAcc.consumeStreamChunk(
            AiApiFormat.ANTHROPIC,
            """{"type":"content_block_delta","index":1,"delta":{"type":"input_json_delta","partial_json":"{\"query\":\"舞萌\"}"}}""",
        )
        val anthCalls = anthAcc.toToolCalls()
        assertEquals(1, anthCalls.size)
        assertEquals("toolu_1", anthCalls[0].id)
        assertEquals("search_chat_history", anthCalls[0].name)
        assertEquals("""{"query":"舞萌"}""", anthCalls[0].argumentsJson)

        // Gemini functionCall with thoughtSignature
        val geminiAcc = AiChatClient.Companion.ToolCallStreamAccumulator()
        geminiAcc.consumeStreamChunk(
            AiApiFormat.GEMINI,
            """{"candidates":[{"content":{"parts":[{"functionCall":{"name":"summarize_chat","args":{"room_id":-10086}},"thoughtSignature":"sig_abc"}]}}]}""",
        )
        val geminiCalls = geminiAcc.toToolCalls()
        assertEquals(1, geminiCalls.size)
        assertEquals("summarize_chat", geminiCalls[0].name)
        assertEquals("sig_abc", geminiCalls[0].thoughtSignature)
        assertEquals(-10086L, JSONObject(geminiCalls[0].argumentsJson).optLong("room_id"))
    }

    @Test
    fun buildAgentPayloadEncodesToolsForAllThreeFormats() {
        val tools = listOf(
            AiToolDefinition(
                name = "list_chats",
                description = "List chats",
                parameters = listOf(
                    AiToolParameterSchema("query", "string", "search term", required = false),
                ),
            ),
        )
        val turns = listOf(
            AiChatTurn(AiChatTurnRole.USER, text = "查一下群"),
            AiChatTurn(
                AiChatTurnRole.ASSISTANT,
                toolCalls = listOf(AiToolCall("c1", "list_chats", """{"query":"月之嗦面"}""")),
            ),
            AiChatTurn(AiChatTurnRole.TOOL, text = """{"chats":[]}""", toolCallId = "c1", toolName = "list_chats"),
        )
        val openAi = AiChatClient.buildAgentPayload(
            config = AiModelConfig(AiApiFormat.OPENAI_COMPATIBLE, "https://api.openai.com/v1", "k", "gpt-4o"),
            systemPrompt = "sys",
            turns = turns,
            tools = tools,
            temperature = 0.5,
            maxTokens = null,
            stream = true,
        )
        assertEquals(1, openAi.getJSONArray("tools").length())
        assertEquals("tool", openAi.getJSONArray("messages").getJSONObject(3).getString("role"))

        val anthropic = AiChatClient.buildAgentPayload(
            config = AiModelConfig(AiApiFormat.ANTHROPIC, "https://api.anthropic.com/v1", "k", "claude"),
            systemPrompt = "sys",
            turns = turns,
            tools = tools,
            temperature = 0.5,
            maxTokens = null,
            stream = true,
        )
        assertEquals(1, anthropic.getJSONArray("tools").length())
        assertEquals(
            "tool_result",
            anthropic.getJSONArray("messages").getJSONObject(2).getJSONArray("content").getJSONObject(0).getString("type"),
        )

        val gemini = AiChatClient.buildAgentPayload(
            config = AiModelConfig(AiApiFormat.GEMINI, "https://generativelanguage.googleapis.com/v1beta", "k", "gemini-2.5-flash"),
            systemPrompt = "sys",
            turns = turns,
            tools = tools,
            temperature = 0.5,
            maxTokens = null,
            stream = true,
        )
        assertEquals(
            1,
            gemini.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations").length(),
        )

        // 工具结果后紧跟用户插话引导：Anthropic 和 Gemini 应将插话并入同一条 user 消息
        val steeredTurns = turns + AiChatTurn(AiChatTurnRole.USER, text = "顺便看看输入法群")
        val anthSteered = AiChatClient.buildAgentPayload(
            config = AiModelConfig(AiApiFormat.ANTHROPIC, "https://api.anthropic.com/v1", "k", "claude"),
            systemPrompt = "sys",
            turns = steeredTurns,
            tools = tools,
            temperature = 0.5,
            maxTokens = null,
            stream = true,
        )
        assertEquals(3, anthSteered.getJSONArray("messages").length())
        assertEquals(2, anthSteered.getJSONArray("messages").getJSONObject(2).getJSONArray("content").length())

        val geminiSteered = AiChatClient.buildAgentPayload(
            config = AiModelConfig(AiApiFormat.GEMINI, "https://generativelanguage.googleapis.com/v1beta", "k", "gemini-2.5-flash"),
            systemPrompt = "sys",
            turns = steeredTurns,
            tools = tools,
            temperature = 0.5,
            maxTokens = null,
            stream = true,
        )
        assertEquals(3, geminiSteered.getJSONArray("contents").length())
        assertEquals(2, geminiSteered.getJSONArray("contents").getJSONObject(2).getJSONArray("parts").length())
    }

    @Test
    fun syncCodecRoundTripsProfileMessageAndBriefing() {
        assertEquals(1, DEFAULT_AI_ASSISTANT_PERSONA_PRESETS.size)
        val profile = AiAssistantProfile(
            name = "小光",
            temperature = 0.75,
            maxContextTokens = 32_000,
            followUpMode = AiFollowUpMode.STEER,
            customPersonas = listOf(
                AiAssistantPersonaPreset(
                    id = "custom_1",
                    title = "代码搭档",
                    systemPrompt = "你擅长 Kotlin 和 Compose 架构排错",
                    temperature = 0.3,
                    maxContextTokens = 64_000,
                ),
            ),
            excludedRoomIds = listOf(-100L, 200L),
        )
        val decodedProfile = AiAssistantCodec.decodeProfile(AiAssistantCodec.encodeProfile(profile))
        assertNotNull(decodedProfile)
        assertEquals("小光", decodedProfile.name)
        assertEquals(0.75, decodedProfile.temperature)
        assertEquals(32_000, decodedProfile.maxContextTokens)
        assertEquals(AiFollowUpMode.STEER, decodedProfile.followUpMode)
        assertEquals(1, decodedProfile.customPersonas.size)
        assertEquals("代码搭档", decodedProfile.customPersonas[0].title)
        assertEquals(64_000, decodedProfile.customPersonas[0].maxContextTokens)
        assertEquals(listOf(-100L, 200L), decodedProfile.excludedRoomIds)

        val msg = AiAssistantMessage(
            id = "m1",
            role = AiAssistantMessageRole.ASSISTANT,
            content = "找到了 [月之嗦面](hikaria://jump/-10086/abc)",
            jumpRefs = listOf(AiMessageJumpRef(-10086L, "月之嗦面", "abc", "月之嗦面", "手台")),
            inputTokens = 1850,
            outputTokens = 420,
            contextUsedTokens = 2270,
            contextLimitTokens = 16_000,
            tokensPerSecond = 62.4,
        )
        val decodedMsg = AiAssistantCodec.decodeMessage(AiAssistantCodec.encodeMessage(msg))
        assertNotNull(decodedMsg)
        assertEquals(1, decodedMsg.jumpRefs.size)
        assertEquals(1850, decodedMsg.inputTokens)
        assertEquals(420, decodedMsg.outputTokens)
        assertEquals(2270, decodedMsg.contextUsedTokens)
        assertEquals(16_000, decodedMsg.contextLimitTokens)
        assertEquals(62.4, decodedMsg.tokensPerSecond)

        assertEquals("420", formatCompactTokenCount(420))
        assertEquals("2.4k", formatCompactTokenCount(2400))
        assertEquals("16k", formatCompactTokenCount(16_000))
        assertEquals("62.4 t/s", formatTokensPerSecond(62.4))
        assertEquals("142 t/s", formatTokensPerSecond(142.3))

        val openAiUsage = AiChatClient.Companion.UsageStreamAccumulator()
        openAiUsage.consumeChunk(AiApiFormat.OPENAI_COMPATIBLE, """{"usage":{"prompt_tokens":1200,"completion_tokens":345}}""")
        assertEquals(1200, openAiUsage.inputTokens)
        assertEquals(345, openAiUsage.outputTokens)

        val anthUsage = AiChatClient.Companion.UsageStreamAccumulator()
        anthUsage.consumeChunk(AiApiFormat.ANTHROPIC, """{"type":"message_start","message":{"usage":{"input_tokens":800,"cache_read_input_tokens":200}}}""")
        anthUsage.consumeChunk(AiApiFormat.ANTHROPIC, """{"type":"message_delta","usage":{"output_tokens":250}}""")
        assertEquals(1000, anthUsage.inputTokens)
        assertEquals(250, anthUsage.outputTokens)

        val geminiUsage = AiChatClient.Companion.UsageStreamAccumulator()
        geminiUsage.consumeChunk(AiApiFormat.GEMINI, """{"usageMetadata":{"promptTokenCount":900,"candidatesTokenCount":300,"thoughtsTokenCount":120}}""")
        assertEquals(900, geminiUsage.inputTokens)
        assertEquals(420, geminiUsage.outputTokens)

        val task = AiBriefingTask(id = "b1", title = "AI 晚报", hour = 22, minute = 15, daysOfWeek = listOf(1, 3, 5))
        val decodedTask = AiAssistantCodec.decodeBriefingTask(AiAssistantCodec.encodeBriefingTask(task))
        assertNotNull(decodedTask)
        assertEquals("22:15", decodedTask.formattedTime)
        assertEquals(listOf(1, 3, 5), decodedTask.daysOfWeek)
    }

    @Test
    fun workspaceFileAttachmentCodecAndChatCardMapping() {
        val fid = AiAssistantIds.buildWorkspaceFileFid("output/整理报告.docx")
        assertEquals("aiws:output/整理报告.docx", fid)
        assertEquals("output/整理报告.docx", AiAssistantIds.parseWorkspaceFilePath(fid))
        assertNull(AiAssistantIds.parseWorkspaceFilePath("aiws:../escape.txt"))
        assertNull(AiAssistantIds.parseWorkspaceFilePath("regular_qq_fid"))

        val profile = AiAssistantProfile(
            allowWorkspaceFilesTool = false,
            displayStyle = im.yunluo7.hikaria.ai.AiAssistantDisplayStyle.FULLSCREEN,
        )
        val decodedProfile = AiAssistantCodec.decodeProfile(AiAssistantCodec.encodeProfile(profile))
        assertNotNull(decodedProfile)
        assertFalse(decodedProfile.allowWorkspaceFilesTool)
        assertEquals(im.yunluo7.hikaria.ai.AiAssistantDisplayStyle.FULLSCREEN, decodedProfile.displayStyle)

        val msg = AiAssistantMessage(
            id = "ws_m1",
            role = AiAssistantMessageRole.ASSISTANT,
            content = "已整理完成",
            fileAttachments = listOf(
                im.yunluo7.hikaria.ai.AiAssistantFileAttachment(
                    path = "output/report.docx",
                    name = "report.docx",
                    size = 42_500L,
                    mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                ),
                im.yunluo7.hikaria.ai.AiAssistantFileAttachment(
                    path = "output/chart.svg",
                    name = "chart.svg",
                    size = 2_048L,
                    mimeType = "image/svg+xml",
                ),
            ),
        )
        val decoded = AiAssistantCodec.decodeMessage(AiAssistantCodec.encodeMessage(msg))
        assertNotNull(decoded)
        assertEquals(2, decoded.fileAttachments.size)
        assertEquals("output/report.docx", decoded.fileAttachments[0].path)

        val chatMsg = decoded.toChatMessage(
            roomId = AiAssistantIds.PRIMARY_ROOM_ID,
            assistantName = "Hikaria 助手",
            selfUin = 10001L,
            selfName = "我",
        )
        assertEquals(2, chatMsg.files.size)
        assertEquals("aiws:output/report.docx", chatMsg.files[0].fid)
        assertFalse(chatMsg.files[0].isImage)
        // Media MIME attachments must still render as clickable file cards, not broken inline images
        assertEquals("aiws:output/chart.svg", chatMsg.files[1].fid)
        assertFalse(chatMsg.files[1].isImage)

        val roomPreview = profile.toVirtualRoom(
            latestMessage = AiAssistantMessage(
                id = "ws_u1",
                role = AiAssistantMessageRole.USER,
                content = "",
                fileAttachments = listOf(
                    im.yunluo7.hikaria.ai.AiAssistantFileAttachment("inbox/data.xlsx", "data.xlsx", 1024L),
                ),
            ),
            unreadCount = 0,
        )
        assertEquals("[文件] data.xlsx", roomPreview.lastMessage.content)
    }

    @Test
    fun imagePreviewMapsToNativeImageBubbleAndMultiTurnVisionMemory() {
        val sampleB64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val msg = AiAssistantMessage(
            id = "img_u1",
            role = AiAssistantMessageRole.USER,
            content = "这张图里写了什么？",
            imagePreviews = listOf(
                im.yunluo7.hikaria.ai.AiAssistantImagePreview(
                    label = "screenshot.png",
                    mimeType = "image/png",
                    base64Data = sampleB64,
                    width = 1280,
                    height = 720,
                ),
            ),
        )
        val decoded = AiAssistantCodec.decodeMessage(AiAssistantCodec.encodeMessage(msg))
        assertNotNull(decoded)
        assertEquals(1, decoded.imagePreviews.size)
        assertEquals(1280, decoded.imagePreviews[0].width)
        assertEquals(720, decoded.imagePreviews[0].height)

        val chatMsg = decoded.toChatMessage(
            roomId = AiAssistantIds.PRIMARY_ROOM_ID,
            assistantName = "Hikaria 助手",
            selfUin = 10001L,
            selfName = "我",
        )
        assertEquals(1, chatMsg.files.size)
        assertTrue(chatMsg.files[0].isImage)
        assertEquals("data:image/png;base64,$sampleB64", chatMsg.files[0].url)
        assertEquals(1280, chatMsg.files[0].width)
        assertEquals(720, chatMsg.files[0].height)
        assertEquals("这张图里写了什么？", chatMsg.content)

        val roomPreviewWithText = AiAssistantProfile().toVirtualRoom(decoded, unreadCount = 0)
        assertEquals("[图片] 这张图里写了什么？", roomPreviewWithText.lastMessage.content)

        val imageOnlyPreview = AiAssistantProfile().toVirtualRoom(decoded.copy(content = ""), unreadCount = 0)
        assertEquals("[图片]", imageOnlyPreview.lastMessage.content)

        // Multi-turn vision memory keeps prior user image previews
        val turns = AiAssistantAgent.buildContextTurns(
            historyMessages = listOf(
                decoded,
                AiAssistantMessage(id = "img_a1", role = AiAssistantMessageRole.ASSISTANT, content = "图里是一个图表"),
            ),
            maxContextTokens = 16_000,
            latestUserText = "再仔细看看右上角",
        )
        assertEquals(3, turns.size)
        assertEquals(1, turns[0].images.size)
        assertEquals(sampleB64, turns[0].images[0].base64Data)
    }

    @Test
    fun terminalPermissionAndStateCodecRoundTripsCleanly() {
        val profile = AiAssistantProfile(allowWorkspaceShellTool = false)
        val decodedProfile = AiAssistantCodec.decodeProfile(AiAssistantCodec.encodeProfile(profile))
        assertNotNull(decodedProfile)
        assertFalse(decodedProfile!!.allowWorkspaceShellTool)

        val stateJson = JSONObject(
            """
            {
              "assistantId": "primary",
              "shell": "bash",
              "availableTools": ["bash", "python3", "jq", "ffmpeg"],
              "running": false,
              "records": [
                {
                  "id": "term_1",
                  "assistantId": "primary",
                  "command": "ls -la && echo ok",
                  "cwd": "",
                  "shell": "bash",
                  "source": "assistant",
                  "status": "done",
                  "exitCode": 0,
                  "stdout": "ok\n",
                  "stderr": "",
                  "truncated": false,
                  "startedAt": 1000,
                  "finishedAt": 1042,
                  "durationMs": 42
                }
              ]
            }
            """.trimIndent(),
        )
        val decodedState = AiAssistantCodec.decodeTerminalState(stateJson)
        assertEquals("bash", decodedState.shell)
        assertEquals(listOf("bash", "python3", "jq", "ffmpeg"), decodedState.availableTools)
        assertEquals(1, decodedState.records.size)
        assertEquals(0, decodedState.records[0].exitCode)
        assertEquals("ok\n", decodedState.records[0].stdout)
        assertEquals(42L, decodedState.records[0].durationMs)
    }

    @Test
    fun webSearchConfigCodecAndEndpointResolutionRoundTripCleanly() {
        val provider = AiProviderConfig(
            id = "p_relay",
            name = "主力网关",
            apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
            baseUrl = "https://relay.example.com/v1",
            apiKey = "sk-relay",
        )
        val config = AiConfig(
            providers = listOf(provider),
            profiles = listOf(
                AiModelProfile(id = "m1", name = "deepseek", providerId = "p_relay", model = "deepseek-v4.1-flash"),
            ),
            webSearch = AiWebSearchConfig(
                enabled = true,
                format = AiWebSearchFormat.TOOLS_SEARCH,
                providerId = "p_relay",
                maxResults = 12,
                includeContent = true,
            ),
        ).sanitized()
        val roundTripped = AiConfigCodec.decodeString(AiConfigCodec.encodeString(config))
        assertTrue(roundTripped.webSearch.enabled)
        assertEquals(AiWebSearchFormat.TOOLS_SEARCH, roundTripped.webSearch.format)
        assertEquals("p_relay", roundTripped.webSearch.providerId)
        assertEquals(12, roundTripped.webSearch.maxResults)
        assertTrue(roundTripped.webSearch.includeContent)

        // Reuse provider baseUrl ending in /v1 -> derives /v1/tools/search and /v1/tools/fetch
        assertEquals(
            "https://relay.example.com/v1/tools/search",
            roundTripped.webSearch.resolvePreviewSearchUrl(roundTripped.providers, "p_relay"),
        )
        assertEquals(
            "https://relay.example.com/v1/tools/fetch",
            roundTripped.webSearch.resolvePreviewFetchUrl(roundTripped.providers, "p_relay"),
        )

        // Explicit search_pro endpoint derives matching /tools/fetch
        val proConfig = AiWebSearchConfig(
            enabled = true,
            format = AiWebSearchFormat.TOOLS_SEARCH,
            searchEndpointUrl = "https://api.example.com/v1/tools/search_pro",
        )
        assertEquals("https://api.example.com/v1/tools/search_pro", proConfig.resolvePreviewSearchUrl(emptyList()))
        assertEquals("https://api.example.com/v1/tools/fetch", proConfig.resolvePreviewFetchUrl(emptyList()))

        // SearXNG root URL appends /search
        val searx = AiWebSearchConfig(
            enabled = true,
            format = AiWebSearchFormat.SEARXNG,
            searchEndpointUrl = "http://127.0.0.1:8080",
        )
        assertEquals("http://127.0.0.1:8080/search", searx.resolvePreviewSearchUrl(emptyList()))
        assertNull(searx.resolvePreviewFetchUrl(emptyList()))

        // Assistant profile allowWebSearchTool defaults true and round-trips false cleanly
        assertTrue(AiAssistantProfile().allowWebSearchTool)
        val disabledProfile = AiAssistantCodec.decodeProfile(
            AiAssistantCodec.encodeProfile(AiAssistantProfile(allowWebSearchTool = false)),
        )
        assertNotNull(disabledProfile)
        assertFalse(disabledProfile.allowWebSearchTool)
    }

    @Test
    fun forwardSummaryTranscriptAndNoticeStateHandleMultiLevelHierarchy() {
        val tree = AiForwardSummaryTree(
            title = "项目评审记录",
            entries = listOf(
                AiForwardSummaryEntry.Msg(
                    depth = 0,
                    message = im.yunluo7.hikaria.model.Message(
                        id = "f1",
                        roomId = -10086L,
                        senderId = 101L,
                        username = "Alice",
                        content = "先看下面合并转发的需求评审",
                        timestamp = "09:00",
                        time = 1_700_000_000_000L,
                    ),
                ),
                AiForwardSummaryEntry.SectionStart(
                    depth = 1,
                    title = "子讨论",
                    senderName = "Bob",
                    timeMs = 1_700_000_060_000L,
                ),
                AiForwardSummaryEntry.Msg(
                    depth = 1,
                    message = im.yunluo7.hikaria.model.Message(
                        id = "f2",
                        roomId = -10086L,
                        senderId = 102L,
                        username = "Carol",
                        content = "二层结论：支持后台总结与多级嵌套",
                        timestamp = "09:01",
                        time = 1_700_000_120_000L,
                    ),
                ),
                AiForwardSummaryEntry.SectionEnd(depth = 1, title = "子讨论"),
            ),
            messageCount = 2,
            nestedForwardCount = 1,
            maxDepth = 1,
        )
        val prepared = AiMessageSummaryEngine.prepareForwardTranscript(tree)
        assertEquals(2, prepared.refs.size)
        assertTrue(prepared.transcript.contains("[嵌套转发 L1] 《子讨论》"))
        assertTrue(prepared.transcript.contains("二层结论：支持后台总结与多级嵌套"))

        val card = im.yunluo7.hikaria.model.ForwardCardInfo(
            resId = "res_abc",
            fileName = "sub_1",
            title = "项目评审记录",
        )
        val key = AiForwardSummaryKey.of(card)
        assertEquals("res_abc|sub_1", key)
        val state = AiForwardSummaryState(
            summaryKey = key,
            resId = "res_abc",
            fileName = "sub_1",
            title = "项目评审记录",
            phase = AiSummaryTaskPhase.COMPLETED,
            rawMarkdown = "## 总体概览\n测试完成",
            hasUnseenCompletion = true,
            hasRoomListNotice = true,
            updatedAtMs = 12345L,
        )
        assertEquals(card.resId, state.toForwardCard().resId)
        assertEquals(card.fileName, state.toForwardCard().fileName)
        assertTrue(state.shouldShowStatusBanner)
        assertTrue(state.shouldShowRoomListNotice)
        assertEquals(1, AiMessageSummaryEngine.activeForwardSummaryNotices(listOf(state)).size)
    }
}
