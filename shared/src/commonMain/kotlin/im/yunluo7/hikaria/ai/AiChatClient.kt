// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ai

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Proxy
import java.util.concurrent.TimeUnit

@Immutable
data class AiConnectionTestResult(
    val ok: Boolean,
    val latencyMs: Long,
    val message: String,
    val replyPreview: String = "",
)

@Immutable
data class AiChatImageAttachment(
    val label: String,
    val mimeType: String,
    val base64Data: String,
    val width: Int = 0,
    val height: Int = 0,
)

enum class AiChatTurnRole {
    SYSTEM,
    USER,
    ASSISTANT,
    TOOL,
}

@Immutable
data class AiToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
    val thoughtSignature: String = "",
)

@Immutable
data class AiToolParameterSchema(
    val name: String,
    val type: String,
    val description: String,
    val required: Boolean = false,
    val enumValues: List<String> = emptyList(),
    val arrayItemType: String? = null,
)

@Immutable
data class AiToolDefinition(
    val name: String,
    val description: String,
    val parameters: List<AiToolParameterSchema>,
)

@Immutable
data class AiChatTurn(
    val role: AiChatTurnRole,
    val text: String = "",
    val images: List<AiChatImageAttachment> = emptyList(),
    val toolCalls: List<AiToolCall> = emptyList(),
    val toolCallId: String = "",
    val toolName: String = "",
)

@Immutable
data class AiAgentTurnResult(
    val text: String,
    val reasoningText: String = "",
    val toolCalls: List<AiToolCall> = emptyList(),
    val finishReason: String = "",
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val durationMs: Long = 0L,
    val generationDurationMs: Long = 0L,
)

class AiToolsUnsupportedException(message: String) : IllegalStateException(message)

class AiChatClient(
    private val client: OkHttpClient = defaultClient(noProxy = false),
    private val localClient: OkHttpClient = defaultClient(noProxy = true),
) {

    suspend fun streamChatCompletion(
        config: AiModelConfig,
        systemPrompt: String,
        userPrompt: String,
        images: List<AiChatImageAttachment> = emptyList(),
        temperature: Double = 0.3,
        maxTokens: Int? = null,
        onDelta: suspend (String) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        val clean = config.sanitized()
        val endpoint = AiEndpointPolicy.resolveStreamChatEndpoint(
            format = clean.apiFormat,
            rawBaseUrl = clean.baseUrl,
            model = clean.model,
        ) ?: return@withContext Result.failure(IllegalArgumentException("AI 配置不完整，请检查 API 地址和模型名称"))

        val payload = buildChatPayload(
            config = clean,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            images = images,
            temperature = temperature,
            maxTokens = maxTokens,
            stream = true,
        )
        val request = buildAuthorizedRequest(
            url = endpoint,
            config = clean,
            bodyJson = payload,
            acceptSse = true,
        )
        val activeClient = selectClient(clean.baseUrl)
        val call = activeClient.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                    return@withContext Result.failure(
                        IllegalStateException(formatHttpError(response.code, errorBody)),
                    )
                }

                val responseBody = response.body
                    ?: return@withContext Result.failure(IllegalStateException("模型返回空响应"))
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val fullText = StringBuilder()
                val reasoningText = StringBuilder()
                var streamError: String? = null
                var finishReason = ""

                if (contentType.contains("text/event-stream")) {
                    BufferedReader(InputStreamReader(responseBody.byteStream(), Charsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            val trimmed = line.trim()
                            if (trimmed.isEmpty() || trimmed.startsWith(":") || trimmed.startsWith("event:")) {
                                continue
                            }
                            if (!trimmed.startsWith("data:")) continue
                            val data = trimmed.removePrefix("data:").trim()
                            if (data.isEmpty() || data == "[DONE]") {
                                if (data == "[DONE]") break
                                continue
                            }
                            val err = extractStreamError(data)
                            if (err.isNotEmpty()) {
                                streamError = err
                            }
                            val reason = extractFinishReason(clean.apiFormat, data)
                            if (reason.isNotEmpty()) {
                                finishReason = reason
                            }
                            val delta = extractStreamDelta(clean.apiFormat, data)
                            if (delta.isNotEmpty()) {
                                fullText.append(delta)
                                onDelta(delta)
                            } else {
                                val rDelta = extractReasoningDelta(clean.apiFormat, data)
                                if (rDelta.isNotEmpty() && reasoningText.length < 4000) {
                                    reasoningText.append(rDelta)
                                }
                            }
                        }
                    }
                } else {
                    val raw = responseBody.string()
                    val parsed = extractNonStreamOrSseText(clean.apiFormat, raw)
                    if (parsed.isNotEmpty()) {
                        fullText.append(parsed)
                        onDelta(parsed)
                    } else {
                        streamError = extractErrorMessage(raw).takeIf { it.isNotEmpty() }
                    }
                }

                val resultText = fullText.toString().trim()
                if (resultText.isEmpty()) {
                    val detail = when {
                        !streamError.isNullOrBlank() -> "模型返回异常：$streamError"
                        reasoningText.isNotEmpty() && (finishReason.equals("length", ignoreCase = true) || finishReason.equals("MAX_TOKENS", ignoreCase = true)) ->
                            "模型思考耗尽了输出长度上限，未能输出正文（请重试或更换非深度思考模型）"
                        reasoningText.isNotEmpty() ->
                            "模型仅输出了思考过程，未返回最终正文内容（可重试或切换常规对话模型）"
                        else -> "模型未返回有效文本内容"
                    }
                    Result.failure(IllegalStateException(detail))
                } else {
                    Result.success(resultText)
                }
            }
        } catch (ce: CancellationException) {
            call.cancel()
            throw ce
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(formatNetworkError(t), t))
        } finally {
            cancelHandle?.dispose()
        }
    }

    suspend fun streamAgentTurn(
        config: AiModelConfig,
        systemPrompt: String,
        turns: List<AiChatTurn>,
        tools: List<AiToolDefinition> = emptyList(),
        temperature: Double = 0.6,
        maxTokens: Int? = null,
        onDelta: suspend (String) -> Unit = {},
        onReasoningDelta: suspend (String) -> Unit = {},
    ): Result<AiAgentTurnResult> = streamAgentTurnInternal(
        config = config,
        systemPrompt = systemPrompt,
        turns = turns,
        tools = tools,
        temperature = temperature,
        maxTokens = maxTokens,
        includeStreamUsage = true,
        onDelta = onDelta,
        onReasoningDelta = onReasoningDelta,
    )

    private suspend fun streamAgentTurnInternal(
        config: AiModelConfig,
        systemPrompt: String,
        turns: List<AiChatTurn>,
        tools: List<AiToolDefinition>,
        temperature: Double,
        maxTokens: Int?,
        includeStreamUsage: Boolean,
        onDelta: suspend (String) -> Unit,
        onReasoningDelta: suspend (String) -> Unit,
    ): Result<AiAgentTurnResult> = withContext(Dispatchers.IO) {
        val clean = config.sanitized()
        val endpoint = AiEndpointPolicy.resolveStreamChatEndpoint(
            format = clean.apiFormat,
            rawBaseUrl = clean.baseUrl,
            model = clean.model,
        ) ?: return@withContext Result.failure(IllegalArgumentException("AI 配置不完整，请检查 API 地址和模型名称"))

        val payload = buildAgentPayload(
            config = clean,
            systemPrompt = systemPrompt,
            turns = turns,
            tools = tools,
            temperature = temperature,
            maxTokens = maxTokens,
            stream = true,
            includeStreamUsage = includeStreamUsage,
        )
        val request = buildAuthorizedRequest(
            url = endpoint,
            config = clean,
            bodyJson = payload,
            acceptSse = true,
        )
        val activeClient = selectClient(clean.baseUrl)
        val call = activeClient.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        val requestStartNanos = System.nanoTime()
        var firstContentNanos = 0L

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                    if (includeStreamUsage &&
                        clean.apiFormat == AiApiFormat.OPENAI_COMPATIBLE &&
                        response.code in 400..422 &&
                        errorBody.contains("stream_options", ignoreCase = true)
                    ) {
                        return@withContext streamAgentTurnInternal(
                            config = config,
                            systemPrompt = systemPrompt,
                            turns = turns,
                            tools = tools,
                            temperature = temperature,
                            maxTokens = maxTokens,
                            includeStreamUsage = false,
                            onDelta = onDelta,
                            onReasoningDelta = onReasoningDelta,
                        )
                    }
                    val formatted = formatHttpError(response.code, errorBody)
                    if (tools.isNotEmpty() && response.code in 400..422 && looksLikeToolsUnsupportedError(errorBody)) {
                        return@withContext Result.failure(AiToolsUnsupportedException(formatted))
                    }
                    return@withContext Result.failure(IllegalStateException(formatted))
                }

                val responseBody = response.body
                    ?: return@withContext Result.failure(IllegalStateException("模型返回空响应"))
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val fullText = StringBuilder()
                val reasoningText = StringBuilder()
                val toolAcc = ToolCallStreamAccumulator()
                val usageAcc = UsageStreamAccumulator()
                var streamError: String? = null
                var finishReason = ""

                if (contentType.contains("text/event-stream")) {
                    BufferedReader(InputStreamReader(responseBody.byteStream(), Charsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            val trimmed = line.trim()
                            if (trimmed.isEmpty() || trimmed.startsWith(":") || trimmed.startsWith("event:")) {
                                continue
                            }
                            if (!trimmed.startsWith("data:")) continue
                            val data = trimmed.removePrefix("data:").trim()
                            if (data.isEmpty() || data == "[DONE]") {
                                if (data == "[DONE]") break
                                continue
                            }
                            val err = extractStreamError(data)
                            if (err.isNotEmpty()) streamError = err
                            val reason = extractFinishReason(clean.apiFormat, data)
                            if (reason.isNotEmpty()) finishReason = reason

                            usageAcc.consumeChunk(clean.apiFormat, data)
                            toolAcc.consumeStreamChunk(clean.apiFormat, data)

                            val delta = extractStreamDelta(clean.apiFormat, data)
                            if (delta.isNotEmpty()) {
                                if (firstContentNanos == 0L) firstContentNanos = System.nanoTime()
                                fullText.append(delta)
                                onDelta(delta)
                            } else {
                                val rDelta = extractReasoningDelta(clean.apiFormat, data)
                                if (rDelta.isNotEmpty()) {
                                    if (firstContentNanos == 0L) firstContentNanos = System.nanoTime()
                                    if (reasoningText.length < 8000) reasoningText.append(rDelta)
                                    onReasoningDelta(rDelta)
                                }
                            }
                        }
                    }
                } else {
                    val raw = responseBody.string()
                    usageAcc.consumeNonStreamOrSseBody(clean.apiFormat, raw)
                    val parsedText = extractNonStreamOrSseText(clean.apiFormat, raw)
                    if (parsedText.isNotEmpty()) {
                        fullText.append(parsedText)
                        onDelta(parsedText)
                    }
                    toolAcc.consumeNonStreamOrSseBody(clean.apiFormat, raw)
                    if (parsedText.isEmpty() && toolAcc.toToolCalls().isEmpty()) {
                        streamError = extractErrorMessage(raw).takeIf { it.isNotEmpty() }
                    }
                }

                val endNanos = System.nanoTime()
                val durationMs = TimeUnit.NANOSECONDS.toMillis(endNanos - requestStartNanos).coerceAtLeast(1L)
                val genDurationMs = if (firstContentNanos > 0L) {
                    TimeUnit.NANOSECONDS.toMillis(endNanos - firstContentNanos).coerceAtLeast(0L)
                } else {
                    durationMs
                }
                val calls = toolAcc.toToolCalls()
                val text = fullText.toString().trim()
                val reasoning = reasoningText.toString().trim()
                if (text.isEmpty() && calls.isEmpty()) {
                    val detail = when {
                        !streamError.isNullOrBlank() -> "模型返回异常：$streamError"
                        reasoning.isNotEmpty() && (finishReason.equals("length", ignoreCase = true) || finishReason.equals("MAX_TOKENS", ignoreCase = true)) ->
                            "模型思考耗尽了输出长度上限，未能输出正文（请重试或切换常规对话模型）"
                        reasoning.isNotEmpty() ->
                            "模型仅输出了思考过程，未返回正文内容（可重试或切换对话模型）"
                        else -> "模型未返回有效文本内容"
                    }
                    Result.failure(IllegalStateException(detail))
                } else {
                    Result.success(
                        AiAgentTurnResult(
                            text = text,
                            reasoningText = reasoning,
                            toolCalls = calls,
                            finishReason = finishReason,
                            inputTokens = usageAcc.inputTokens,
                            outputTokens = usageAcc.outputTokens,
                            durationMs = durationMs,
                            generationDurationMs = genDurationMs,
                        ),
                    )
                }
            }
        } catch (ce: CancellationException) {
            call.cancel()
            throw ce
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(formatNetworkError(t), t))
        } finally {
            cancelHandle?.dispose()
        }
    }

    suspend fun testConnection(config: AiModelConfig): AiConnectionTestResult = withContext(Dispatchers.IO) {
        val clean = config.sanitized()
        if (AiEndpointPolicy.normalizeBaseUrl(clean.baseUrl) == null) {
            return@withContext AiConnectionTestResult(
                ok = false,
                latencyMs = 0L,
                message = "请先填写有效的 API 地址",
            )
        }
        if (clean.model.isBlank()) {
            return@withContext AiConnectionTestResult(
                ok = false,
                latencyMs = 0L,
                message = "请先填写模型名称",
            )
        }
        val endpoint = AiEndpointPolicy.resolveChatEndpoint(
            format = clean.apiFormat,
            rawBaseUrl = clean.baseUrl,
            model = clean.model,
            allowPlaceholderModel = false,
        ) ?: return@withContext AiConnectionTestResult(
            ok = false,
            latencyMs = 0L,
            message = "无法解析请求地址，请检查配置",
        )

        val payload = buildChatPayload(
            config = clean,
            systemPrompt = "You are a connectivity test helper.",
            userPrompt = "Reply with OK.",
            temperature = 0.0,
            maxTokens = 16,
            stream = false,
        )
        val request = buildAuthorizedRequest(
            url = endpoint,
            config = clean,
            bodyJson = payload,
            acceptSse = false,
        )
        val activeClient = selectClient(clean.baseUrl)
        val call = activeClient.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        val startNanos = System.nanoTime()

        try {
            call.execute().use { response ->
                val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos).coerceAtLeast(1L)
                val rawBody = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                if (!response.isSuccessful) {
                    return@withContext AiConnectionTestResult(
                        ok = false,
                        latencyMs = latencyMs,
                        message = formatHttpError(response.code, rawBody),
                    )
                }
                val reply = extractNonStreamOrSseText(clean.apiFormat, rawBody).trim()
                AiConnectionTestResult(
                    ok = true,
                    latencyMs = latencyMs,
                    message = "连接正常 (${latencyMs}ms)",
                    replyPreview = reply.take(40),
                )
            }
        } catch (ce: CancellationException) {
            call.cancel()
            throw ce
        } catch (t: Throwable) {
            val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos).coerceAtLeast(0L)
            AiConnectionTestResult(
                ok = false,
                latencyMs = latencyMs,
                message = formatNetworkError(t),
            )
        } finally {
            cancelHandle?.dispose()
        }
    }

    suspend fun fetchAvailableModels(config: AiModelConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        val clean = config.sanitized()
        val endpoint = AiEndpointPolicy.resolveModelsEndpoint(clean.apiFormat, clean.baseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("请先填写有效的 API 地址"))

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .get()
        applyAuthHeaders(reqBuilder, clean)
        val call = selectClient(clean.baseUrl).newCall(reqBuilder.build())
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }

        try {
            call.execute().use { response ->
                val raw = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(formatHttpError(response.code, raw)))
                }
                val models = parseModelsResponse(clean.apiFormat, raw)
                if (models.isEmpty()) {
                    Result.failure(IllegalStateException("接口未返回可用模型列表，请手动填写模型名称"))
                } else {
                    Result.success(models)
                }
            }
        } catch (ce: CancellationException) {
            call.cancel()
            throw ce
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(formatNetworkError(t), t))
        } finally {
            cancelHandle?.dispose()
        }
    }

    private fun selectClient(baseUrl: String): OkHttpClient =
        if (AiEndpointPolicy.isLocalAddress(baseUrl)) localClient else client

    private fun buildAuthorizedRequest(
        url: String,
        config: AiModelConfig,
        bodyJson: JSONObject,
        acceptSse: Boolean,
    ): Request {
        val builder = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (acceptSse) {
            builder.header("Accept", "text/event-stream, application/json")
        } else {
            builder.header("Accept", "application/json")
        }
        applyAuthHeaders(builder, config)
        return builder.build()
    }

    private fun applyAuthHeaders(builder: Request.Builder, config: AiModelConfig) {
        val key = config.apiKey.trim()
        when (config.apiFormat) {
            AiApiFormat.OPENAI_COMPATIBLE -> {
                if (key.isNotEmpty()) {
                    builder.header("Authorization", "Bearer $key")
                }
            }

            AiApiFormat.ANTHROPIC -> {
                if (key.isNotEmpty()) {
                    builder.header("x-api-key", key)
                }
                builder.header("anthropic-version", ANTHROPIC_VERSION)
            }

            AiApiFormat.GEMINI -> {
                if (key.isNotEmpty()) {
                    builder.header("x-goog-api-key", key)
                }
            }
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val ANTHROPIC_VERSION = "2023-06-01"
        private const val DEFAULT_ANTHROPIC_MAX_TOKENS = 4096

        internal fun buildAgentPayload(
            config: AiModelConfig,
            systemPrompt: String,
            turns: List<AiChatTurn>,
            tools: List<AiToolDefinition> = emptyList(),
            temperature: Double,
            maxTokens: Int?,
            stream: Boolean,
            includeStreamUsage: Boolean = true,
        ): JSONObject = when (config.apiFormat) {
            AiApiFormat.OPENAI_COMPATIBLE -> buildOpenAiAgentPayload(
                config = config,
                systemPrompt = systemPrompt,
                turns = turns,
                tools = tools,
                temperature = temperature,
                maxTokens = maxTokens,
                stream = stream,
                includeStreamUsage = includeStreamUsage,
            )

            AiApiFormat.ANTHROPIC -> buildAnthropicAgentPayload(
                config = config,
                systemPrompt = systemPrompt,
                turns = turns,
                tools = tools,
                temperature = temperature,
                maxTokens = maxTokens,
                stream = stream,
            )

            AiApiFormat.GEMINI -> buildGeminiAgentPayload(
                config = config,
                systemPrompt = systemPrompt,
                turns = turns,
                tools = tools,
                temperature = temperature,
                maxTokens = maxTokens,
            )
        }

        private fun buildToolParametersJson(params: List<AiToolParameterSchema>): JSONObject {
            val props = JSONObject()
            val required = JSONArray()
            params.forEach { p ->
                props.put(
                    p.name,
                    JSONObject().apply {
                        put("type", p.type)
                        put("description", p.description)
                        if (p.enumValues.isNotEmpty()) {
                            put("enum", JSONArray().apply { p.enumValues.forEach { put(it) } })
                        }
                        if (p.type == "array") {
                            put("items", JSONObject().put("type", p.arrayItemType ?: "string"))
                        }
                    },
                )
                if (p.required) required.put(p.name)
            }
            return JSONObject().apply {
                put("type", "object")
                put("properties", props)
                if (required.length() > 0) {
                    put("required", required)
                }
            }
        }

        private fun buildOpenAiAgentPayload(
            config: AiModelConfig,
            systemPrompt: String,
            turns: List<AiChatTurn>,
            tools: List<AiToolDefinition>,
            temperature: Double,
            maxTokens: Int?,
            stream: Boolean,
            includeStreamUsage: Boolean = true,
        ): JSONObject = JSONObject().apply {
            put("model", config.model)
            val messages = JSONArray()
            if (systemPrompt.isNotBlank()) {
                messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
            }
            turns.forEach { turn ->
                when (turn.role) {
                    AiChatTurnRole.SYSTEM -> {
                        if (turn.text.isNotBlank()) {
                            messages.put(JSONObject().put("role", "system").put("content", turn.text))
                        }
                    }

                    AiChatTurnRole.USER -> {
                        val obj = JSONObject().put("role", "user")
                        if (turn.images.isEmpty()) {
                            obj.put("content", turn.text)
                        } else {
                            obj.put(
                                "content",
                                JSONArray().apply {
                                    if (turn.text.isNotBlank()) {
                                        put(JSONObject().put("type", "text").put("text", turn.text))
                                    }
                                    turn.images.forEach { img ->
                                        if (img.label.isNotBlank()) {
                                            put(JSONObject().put("type", "text").put("text", img.label))
                                        }
                                        put(
                                            JSONObject()
                                                .put("type", "image_url")
                                                .put(
                                                    "image_url",
                                                    JSONObject()
                                                        .put("url", "data:${img.mimeType};base64,${img.base64Data}")
                                                        .put("detail", "auto"),
                                                ),
                                        )
                                    }
                                },
                            )
                        }
                        messages.put(obj)
                    }

                    AiChatTurnRole.ASSISTANT -> {
                        val obj = JSONObject().put("role", "assistant")
                        if (turn.text.isNotEmpty() || turn.toolCalls.isEmpty()) {
                            obj.put("content", turn.text)
                        } else {
                            obj.put("content", JSONObject.NULL)
                        }
                        if (turn.toolCalls.isNotEmpty()) {
                            obj.put(
                                "tool_calls",
                                JSONArray().apply {
                                    turn.toolCalls.forEach { tc ->
                                        put(
                                            JSONObject()
                                                .put("id", tc.id)
                                                .put("type", "function")
                                                .put(
                                                    "function",
                                                    JSONObject()
                                                        .put("name", tc.name)
                                                        .put("arguments", tc.argumentsJson.ifBlank { "{}" }),
                                                ),
                                        )
                                    }
                                },
                            )
                        }
                        messages.put(obj)
                    }

                    AiChatTurnRole.TOOL -> {
                        messages.put(
                            JSONObject()
                                .put("role", "tool")
                                .put("tool_call_id", turn.toolCallId)
                                .put("content", turn.text),
                        )
                    }
                }
            }
            put("messages", messages)
            if (tools.isNotEmpty()) {
                put(
                    "tools",
                    JSONArray().apply {
                        tools.forEach { t ->
                            put(
                                JSONObject()
                                    .put("type", "function")
                                    .put(
                                        "function",
                                        JSONObject()
                                            .put("name", t.name)
                                            .put("description", t.description)
                                            .put("parameters", buildToolParametersJson(t.parameters)),
                                    ),
                            )
                        }
                    },
                )
                put("tool_choice", "auto")
            }
            put("stream", stream)
            if (stream && includeStreamUsage) {
                put("stream_options", JSONObject().put("include_usage", true))
            }
            put("temperature", temperature)
            if (maxTokens != null && maxTokens > 0) {
                put("max_tokens", maxTokens)
            }
        }

        private fun buildAnthropicAgentPayload(
            config: AiModelConfig,
            systemPrompt: String,
            turns: List<AiChatTurn>,
            tools: List<AiToolDefinition>,
            temperature: Double,
            maxTokens: Int?,
            stream: Boolean,
        ): JSONObject = JSONObject().apply {
            put("model", config.model)
            put("max_tokens", maxTokens?.takeIf { it > 0 } ?: DEFAULT_ANTHROPIC_MAX_TOKENS)
            if (systemPrompt.isNotBlank()) {
                put("system", systemPrompt)
            }
            val messages = JSONArray()
            var idx = 0
            while (idx < turns.size) {
                val turn = turns[idx]
                when (turn.role) {
                    AiChatTurnRole.SYSTEM -> idx++
                    AiChatTurnRole.USER -> {
                        val contentBlocks = JSONArray()
                        while (idx < turns.size && turns[idx].role == AiChatTurnRole.USER) {
                            val u = turns[idx]
                            if (u.text.isNotBlank()) {
                                contentBlocks.put(JSONObject().put("type", "text").put("text", u.text))
                            }
                            u.images.forEach { img ->
                                if (img.label.isNotBlank()) {
                                    contentBlocks.put(JSONObject().put("type", "text").put("text", img.label))
                                }
                                contentBlocks.put(
                                    JSONObject()
                                        .put("type", "image")
                                        .put(
                                            "source",
                                            JSONObject()
                                                .put("type", "base64")
                                                .put("media_type", img.mimeType)
                                                .put("data", img.base64Data),
                                        ),
                                )
                            }
                            idx++
                        }
                        if (contentBlocks.length() > 0) {
                            messages.put(JSONObject().put("role", "user").put("content", contentBlocks))
                        }
                    }

                    AiChatTurnRole.ASSISTANT -> {
                        val contentBlocks = JSONArray()
                        if (turn.text.isNotBlank()) {
                            contentBlocks.put(JSONObject().put("type", "text").put("text", turn.text))
                        }
                        turn.toolCalls.forEach { tc ->
                            val inputObj = runCatching { JSONObject(tc.argumentsJson.ifBlank { "{}" }) }
                                .getOrElse { JSONObject() }
                            contentBlocks.put(
                                JSONObject()
                                    .put("type", "tool_use")
                                    .put("id", tc.id)
                                    .put("name", tc.name)
                                    .put("input", inputObj),
                            )
                        }
                        if (contentBlocks.length() > 0) {
                            messages.put(JSONObject().put("role", "assistant").put("content", contentBlocks))
                        }
                        idx++
                    }

                    AiChatTurnRole.TOOL -> {
                        val resultBlocks = JSONArray()
                        while (idx < turns.size && turns[idx].role == AiChatTurnRole.TOOL) {
                            val t = turns[idx]
                            resultBlocks.put(
                                JSONObject()
                                    .put("type", "tool_result")
                                    .put("tool_use_id", t.toolCallId)
                                    .put("content", t.text),
                            )
                            idx++
                        }
                        // 若紧随工具结果之后存在用户插话引导，合并入同一条 user 消息以满足 Anthropic 严格交替角色要求
                        while (idx < turns.size && turns[idx].role == AiChatTurnRole.USER) {
                            val u = turns[idx]
                            if (u.text.isNotBlank()) {
                                resultBlocks.put(JSONObject().put("type", "text").put("text", u.text))
                            }
                            u.images.forEach { img ->
                                if (img.label.isNotBlank()) {
                                    resultBlocks.put(JSONObject().put("type", "text").put("text", img.label))
                                }
                                resultBlocks.put(
                                    JSONObject()
                                        .put("type", "image")
                                        .put(
                                            "source",
                                            JSONObject()
                                                .put("type", "base64")
                                                .put("media_type", img.mimeType)
                                                .put("data", img.base64Data),
                                        ),
                                )
                            }
                            idx++
                        }
                        messages.put(JSONObject().put("role", "user").put("content", resultBlocks))
                    }
                }
            }
            put("messages", messages)
            if (tools.isNotEmpty()) {
                put(
                    "tools",
                    JSONArray().apply {
                        tools.forEach { t ->
                            put(
                                JSONObject()
                                    .put("name", t.name)
                                    .put("description", t.description)
                                    .put("input_schema", buildToolParametersJson(t.parameters)),
                            )
                        }
                    },
                )
            }
            put("stream", stream)
            put("temperature", temperature)
        }

        private fun buildGeminiAgentPayload(
            config: AiModelConfig,
            systemPrompt: String,
            turns: List<AiChatTurn>,
            tools: List<AiToolDefinition>,
            temperature: Double,
            maxTokens: Int?,
        ): JSONObject = JSONObject().apply {
            if (systemPrompt.isNotBlank()) {
                put(
                    "system_instruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))),
                )
            }
            val contents = JSONArray()
            var idx = 0
            while (idx < turns.size) {
                val turn = turns[idx]
                when (turn.role) {
                    AiChatTurnRole.SYSTEM -> idx++
                    AiChatTurnRole.USER -> {
                        val parts = JSONArray()
                        while (idx < turns.size && turns[idx].role == AiChatTurnRole.USER) {
                            val u = turns[idx]
                            if (u.text.isNotBlank()) {
                                parts.put(JSONObject().put("text", u.text))
                            }
                            u.images.forEach { img ->
                                if (img.label.isNotBlank()) {
                                    parts.put(JSONObject().put("text", img.label))
                                }
                                parts.put(
                                    JSONObject().put(
                                        "inline_data",
                                        JSONObject().put("mime_type", img.mimeType).put("data", img.base64Data),
                                    ),
                                )
                            }
                            idx++
                        }
                        if (parts.length() > 0) {
                            contents.put(JSONObject().put("role", "user").put("parts", parts))
                        }
                    }

                    AiChatTurnRole.ASSISTANT -> {
                        val parts = JSONArray()
                        if (turn.text.isNotBlank()) {
                            parts.put(JSONObject().put("text", turn.text))
                        }
                        turn.toolCalls.forEach { tc ->
                            val argsObj = runCatching { JSONObject(tc.argumentsJson.ifBlank { "{}" }) }
                                .getOrElse { JSONObject() }
                            val partObj = JSONObject().put(
                                "functionCall",
                                JSONObject().put("name", tc.name).put("args", argsObj),
                            )
                            if (tc.thoughtSignature.isNotBlank()) {
                                partObj.put("thoughtSignature", tc.thoughtSignature)
                            }
                            parts.put(partObj)
                        }
                        if (parts.length() > 0) {
                            contents.put(JSONObject().put("role", "model").put("parts", parts))
                        }
                        idx++
                    }

                    AiChatTurnRole.TOOL -> {
                        val parts = JSONArray()
                        while (idx < turns.size && turns[idx].role == AiChatTurnRole.TOOL) {
                            val t = turns[idx]
                            val respObj = runCatching { JSONObject(t.text) }
                                .getOrElse { JSONObject().put("result", t.text) }
                            parts.put(
                                JSONObject().put(
                                    "functionResponse",
                                    JSONObject().put("name", t.toolName).put("response", respObj),
                                ),
                            )
                            idx++
                        }
                        // 合并紧随工具结果后的用户插话引导，确保 Gemini user/model 角色交替
                        while (idx < turns.size && turns[idx].role == AiChatTurnRole.USER) {
                            val u = turns[idx]
                            if (u.text.isNotBlank()) {
                                parts.put(JSONObject().put("text", u.text))
                            }
                            u.images.forEach { img ->
                                if (img.label.isNotBlank()) {
                                    parts.put(JSONObject().put("text", img.label))
                                }
                                parts.put(
                                    JSONObject().put(
                                        "inline_data",
                                        JSONObject().put("mime_type", img.mimeType).put("data", img.base64Data),
                                    ),
                                )
                            }
                            idx++
                        }
                        contents.put(JSONObject().put("role", "user").put("parts", parts))
                    }
                }
            }
            put("contents", contents)
            if (tools.isNotEmpty()) {
                val decls = JSONArray()
                tools.forEach { t ->
                    decls.put(
                        JSONObject()
                            .put("name", t.name)
                            .put("description", t.description)
                            .put("parameters", buildToolParametersJson(t.parameters)),
                    )
                }
                put("tools", JSONArray().put(JSONObject().put("functionDeclarations", decls)))
            }
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", temperature)
                    if (maxTokens != null && maxTokens > 0) {
                        put("maxOutputTokens", maxTokens)
                    }
                },
            )
        }

        internal fun looksLikeToolsUnsupportedError(errorBody: String): Boolean {
            val lower = errorBody.lowercase()
            return lower.contains("tool") ||
                lower.contains("function_call") ||
                lower.contains("function call") ||
                lower.contains("tool_choice") ||
                lower.contains("functiondeclarations")
        }

        internal class ToolCallStreamAccumulator {
            private class Entry(
                var id: String = "",
                var name: String = "",
                val args: StringBuilder = StringBuilder(),
                var thoughtSignature: String = "",
            )

            private val indexed = LinkedHashMap<Int, Entry>()
            private val sequential = ArrayList<AiToolCall>()

            fun consumeStreamChunk(format: AiApiFormat, dataJson: String) {
                val obj = runCatching { JSONObject(dataJson) }.getOrNull() ?: return
                when (format) {
                    AiApiFormat.OPENAI_COMPATIBLE -> {
                        val choices = obj.optJSONArray("choices") ?: return
                        if (choices.length() == 0) return
                        val choice = choices.optJSONObject(0) ?: return
                        val deltaCalls = choice.optJSONObject("delta")?.optJSONArray("tool_calls")
                            ?: choice.optJSONObject("message")?.optJSONArray("tool_calls")
                            ?: return
                        for (i in 0 until deltaCalls.length()) {
                            val item = deltaCalls.optJSONObject(i) ?: continue
                            val idx = item.optInt("index", i)
                            val entry = indexed.getOrPut(idx) { Entry() }
                            val id = optSafeString(item, "id")
                            if (id.isNotEmpty()) entry.id = id
                            val fn = item.optJSONObject("function")
                            if (fn != null) {
                                val name = optSafeString(fn, "name")
                                if (name.isNotEmpty()) entry.name += name
                                val args = optSafeString(fn, "arguments")
                                if (args.isNotEmpty()) entry.args.append(args)
                            }
                        }
                    }

                    AiApiFormat.ANTHROPIC -> {
                        val type = optSafeString(obj, "type")
                        if (type == "content_block_start") {
                            val idx = obj.optInt("index", indexed.size)
                            val block = obj.optJSONObject("content_block") ?: return
                            if (optSafeString(block, "type") == "tool_use") {
                                val entry = indexed.getOrPut(idx) { Entry() }
                                entry.id = optSafeString(block, "id")
                                entry.name = optSafeString(block, "name")
                            }
                        } else if (type == "content_block_delta") {
                            val idx = obj.optInt("index", 0)
                            val delta = obj.optJSONObject("delta") ?: return
                            if (optSafeString(delta, "type") == "input_json_delta") {
                                val partial = optSafeString(delta, "partial_json")
                                if (partial.isNotEmpty()) {
                                    indexed[idx]?.args?.append(partial)
                                }
                            }
                        }
                    }

                    AiApiFormat.GEMINI -> {
                        val candidates = obj.optJSONArray("candidates") ?: return
                        if (candidates.length() == 0) return
                        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                            ?: return
                        for (i in 0 until parts.length()) {
                            val part = parts.optJSONObject(i) ?: continue
                            val fc = part.optJSONObject("functionCall") ?: continue
                            val name = optSafeString(fc, "name").trim()
                            if (name.isEmpty()) continue
                            val argsStr = fc.optJSONObject("args")?.toString() ?: "{}"
                            val sig = optSafeString(part, "thoughtSignature")
                            sequential.add(
                                AiToolCall(
                                    id = "gemini_call_${sequential.size + 1}",
                                    name = name,
                                    argumentsJson = argsStr,
                                    thoughtSignature = sig,
                                ),
                            )
                        }
                    }
                }
            }

            fun consumeNonStreamOrSseBody(format: AiApiFormat, rawBody: String) {
                val trimmed = rawBody.trim()
                if (trimmed.isEmpty()) return
                if (trimmed.startsWith("data:") || trimmed.contains("\ndata:")) {
                    trimmed.lineSequence().forEach { line ->
                        val t = line.trim()
                        if (t.startsWith("data:")) {
                            val data = t.removePrefix("data:").trim()
                            if (data.isNotEmpty() && data != "[DONE]") {
                                consumeStreamChunk(format, data)
                            }
                        }
                    }
                    return
                }
                if (trimmed.startsWith("[")) {
                    val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { consumeNonStreamObject(format, it) }
                    }
                    return
                }
                val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return
                consumeNonStreamObject(format, obj)
            }

            private fun consumeNonStreamObject(format: AiApiFormat, obj: JSONObject) {
                when (format) {
                    AiApiFormat.OPENAI_COMPATIBLE -> consumeStreamChunk(format, obj.toString())
                    AiApiFormat.ANTHROPIC -> {
                        val content = obj.optJSONArray("content") ?: return
                        for (i in 0 until content.length()) {
                            val part = content.optJSONObject(i) ?: continue
                            if (optSafeString(part, "type") == "tool_use") {
                                val name = optSafeString(part, "name").trim()
                                if (name.isEmpty()) continue
                                val id = optSafeString(part, "id").ifEmpty { "anth_call_${sequential.size + 1}" }
                                val args = part.optJSONObject("input")?.toString() ?: "{}"
                                sequential.add(AiToolCall(id = id, name = name, argumentsJson = args))
                            }
                        }
                    }
                    AiApiFormat.GEMINI -> consumeStreamChunk(format, obj.toString())
                }
            }

            fun toToolCalls(): List<AiToolCall> {
                val out = ArrayList<AiToolCall>(indexed.size + sequential.size)
                indexed.entries.sortedBy { it.key }.forEachIndexed { idx, (_, entry) ->
                    val cleanName = entry.name.trim()
                    if (cleanName.isNotEmpty()) {
                        out.add(
                            AiToolCall(
                                id = entry.id.ifBlank { "call_${idx + 1}" },
                                name = cleanName,
                                argumentsJson = entry.args.toString().trim().ifEmpty { "{}" },
                                thoughtSignature = entry.thoughtSignature,
                            ),
                        )
                    }
                }
                out.addAll(sequential)
                return out
            }
        }

        internal fun buildChatPayload(
            config: AiModelConfig,
            systemPrompt: String,
            userPrompt: String,
            images: List<AiChatImageAttachment> = emptyList(),
            temperature: Double,
            maxTokens: Int?,
            stream: Boolean,
        ): JSONObject = when (config.apiFormat) {
            AiApiFormat.OPENAI_COMPATIBLE -> JSONObject().apply {
                put("model", config.model)
                put(
                    "messages",
                    JSONArray().apply {
                        if (systemPrompt.isNotBlank()) {
                            put(
                                JSONObject().apply {
                                    put("role", "system")
                                    put("content", systemPrompt)
                                },
                            )
                        }
                        put(
                            JSONObject().apply {
                                put("role", "user")
                                if (images.isEmpty()) {
                                    put("content", userPrompt)
                                } else {
                                    put(
                                        "content",
                                        JSONArray().apply {
                                            put(
                                                JSONObject().apply {
                                                    put("type", "text")
                                                    put("text", userPrompt)
                                                },
                                            )
                                            images.forEach { image ->
                                                if (image.label.isNotBlank()) {
                                                    put(
                                                        JSONObject().apply {
                                                            put("type", "text")
                                                            put("text", image.label)
                                                        },
                                                    )
                                                }
                                                put(
                                                    JSONObject().apply {
                                                        put("type", "image_url")
                                                        put(
                                                            "image_url",
                                                            JSONObject().apply {
                                                                put("url", "data:${image.mimeType};base64,${image.base64Data}")
                                                                put("detail", "auto")
                                                            },
                                                        )
                                                    },
                                                )
                                            }
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
                put("stream", stream)
                put("temperature", temperature)
                if (maxTokens != null && maxTokens > 0) {
                    put("max_tokens", maxTokens)
                }
            }

            AiApiFormat.ANTHROPIC -> JSONObject().apply {
                put("model", config.model)
                put("max_tokens", maxTokens?.takeIf { it > 0 } ?: DEFAULT_ANTHROPIC_MAX_TOKENS)
                if (systemPrompt.isNotBlank()) {
                    put("system", systemPrompt)
                }
                put(
                    "messages",
                    JSONArray().apply {
                        put(
                            JSONObject().apply {
                                put("role", "user")
                                if (images.isEmpty()) {
                                    put("content", userPrompt)
                                } else {
                                    put(
                                        "content",
                                        JSONArray().apply {
                                            put(
                                                JSONObject().apply {
                                                    put("type", "text")
                                                    put("text", userPrompt)
                                                },
                                            )
                                            images.forEach { image ->
                                                if (image.label.isNotBlank()) {
                                                    put(
                                                        JSONObject().apply {
                                                            put("type", "text")
                                                            put("text", image.label)
                                                        },
                                                    )
                                                }
                                                put(
                                                    JSONObject().apply {
                                                        put("type", "image")
                                                        put(
                                                            "source",
                                                            JSONObject().apply {
                                                                put("type", "base64")
                                                                put("media_type", image.mimeType)
                                                                put("data", image.base64Data)
                                                            },
                                                        )
                                                    },
                                                )
                                            }
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
                put("stream", stream)
                put("temperature", temperature)
            }

            AiApiFormat.GEMINI -> JSONObject().apply {
                if (systemPrompt.isNotBlank()) {
                    put(
                        "system_instruction",
                        JSONObject().apply {
                            put(
                                "parts",
                                JSONArray().apply {
                                    put(JSONObject().put("text", systemPrompt))
                                },
                            )
                        },
                    )
                }
                put(
                    "contents",
                    JSONArray().apply {
                        put(
                            JSONObject().apply {
                                put("role", "user")
                                put(
                                    "parts",
                                    JSONArray().apply {
                                        put(JSONObject().put("text", userPrompt))
                                        images.forEach { image ->
                                            if (image.label.isNotBlank()) {
                                                put(JSONObject().put("text", image.label))
                                            }
                                            put(
                                                JSONObject().put(
                                                    "inline_data",
                                                    JSONObject().apply {
                                                        put("mime_type", image.mimeType)
                                                        put("data", image.base64Data)
                                                    },
                                                ),
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    },
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("temperature", temperature)
                        if (maxTokens != null && maxTokens > 0) {
                            put("maxOutputTokens", maxTokens)
                        }
                    },
                )
            }
        }

        internal class UsageStreamAccumulator {
            var inputTokens: Int = 0
                private set
            var outputTokens: Int = 0
                private set

            fun consumeChunk(format: AiApiFormat, dataJson: String) {
                val obj = runCatching { JSONObject(dataJson) }.getOrNull() ?: return
                consumeObject(format, obj)
            }

            fun consumeNonStreamOrSseBody(format: AiApiFormat, raw: String) {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) return
                val direct = runCatching { JSONObject(trimmed) }.getOrNull()
                if (direct != null) {
                    consumeObject(format, direct)
                    return
                }
                trimmed.lineSequence().forEach { line ->
                    val t = line.trim()
                    if (t.startsWith("data:")) {
                        val payload = t.removePrefix("data:").trim()
                        if (payload.isNotEmpty() && payload != "[DONE]") {
                            consumeChunk(format, payload)
                        }
                    }
                }
            }

            private fun consumeObject(format: AiApiFormat, obj: JSONObject) {
                when (format) {
                    AiApiFormat.OPENAI_COMPATIBLE -> {
                        val usage = obj.optJSONObject("usage") ?: return
                        val prompt = usage.optInt("prompt_tokens", 0)
                            .takeIf { it > 0 } ?: usage.optInt("input_tokens", 0)
                        val completion = usage.optInt("completion_tokens", 0)
                            .takeIf { it > 0 } ?: usage.optInt("output_tokens", 0)
                        if (prompt > 0) inputTokens = maxOf(inputTokens, prompt)
                        if (completion > 0) outputTokens = maxOf(outputTokens, completion)
                    }

                    AiApiFormat.ANTHROPIC -> {
                        val msgUsage = obj.optJSONObject("message")?.optJSONObject("usage")
                        if (msgUsage != null) {
                            val totalIn = msgUsage.optInt("input_tokens", 0).coerceAtLeast(0) +
                                msgUsage.optInt("cache_read_input_tokens", 0).coerceAtLeast(0) +
                                msgUsage.optInt("cache_creation_input_tokens", 0).coerceAtLeast(0)
                            if (totalIn > 0) inputTokens = maxOf(inputTokens, totalIn)
                            val out = msgUsage.optInt("output_tokens", 0)
                            if (out > 0) outputTokens = maxOf(outputTokens, out)
                        }
                        val topUsage = obj.optJSONObject("usage")
                        if (topUsage != null) {
                            val totalIn = topUsage.optInt("input_tokens", 0).coerceAtLeast(0) +
                                topUsage.optInt("cache_read_input_tokens", 0).coerceAtLeast(0) +
                                topUsage.optInt("cache_creation_input_tokens", 0).coerceAtLeast(0)
                            if (totalIn > 0) inputTokens = maxOf(inputTokens, totalIn)
                            val out = topUsage.optInt("output_tokens", 0)
                            if (out > 0) outputTokens = maxOf(outputTokens, out)
                        }
                    }

                    AiApiFormat.GEMINI -> {
                        val meta = obj.optJSONObject("usageMetadata") ?: return
                        val prompt = meta.optInt("promptTokenCount", 0)
                        val candidates = meta.optInt("candidatesTokenCount", 0).coerceAtLeast(0)
                        val thoughts = meta.optInt("thoughtsTokenCount", 0).coerceAtLeast(0)
                        val totalOut = candidates + thoughts
                        if (prompt > 0) inputTokens = maxOf(inputTokens, prompt)
                        if (totalOut > 0) outputTokens = maxOf(outputTokens, totalOut)
                    }
                }
            }
        }

        internal fun extractStreamDelta(format: AiApiFormat, dataJson: String): String {
            val obj = runCatching { JSONObject(dataJson) }.getOrNull() ?: return ""
            return when (format) {
                AiApiFormat.OPENAI_COMPATIBLE -> {
                    val choices = obj.optJSONArray("choices") ?: return ""
                    if (choices.length() == 0) return ""
                    val choice = choices.optJSONObject(0) ?: return ""
                    val delta = choice.optJSONObject("delta")
                    if (delta != null) {
                        extractOpenAiContent(delta.opt("content")).ifEmpty {
                            optSafeString(delta, "text")
                        }
                    } else {
                        val message = choice.optJSONObject("message")
                        extractOpenAiContent(message?.opt("content")).ifEmpty {
                            optSafeString(choice, "text")
                        }
                    }
                }

                AiApiFormat.ANTHROPIC -> {
                    val type = optSafeString(obj, "type")
                    if (type == "content_block_delta") {
                        val delta = obj.optJSONObject("delta") ?: return ""
                        if (optSafeString(delta, "type") == "text_delta" || delta.has("text")) {
                            return optSafeString(delta, "text")
                        }
                    }
                    ""
                }

                AiApiFormat.GEMINI -> extractGeminiCandidateText(obj)
            }
        }

        internal fun extractReasoningDelta(format: AiApiFormat, dataJson: String): String {
            val obj = runCatching { JSONObject(dataJson) }.getOrNull() ?: return ""
            return when (format) {
                AiApiFormat.OPENAI_COMPATIBLE -> {
                    val choices = obj.optJSONArray("choices") ?: return ""
                    if (choices.length() == 0) return ""
                    val choice = choices.optJSONObject(0) ?: return ""
                    val delta = choice.optJSONObject("delta") ?: choice.optJSONObject("message") ?: return ""
                    optSafeString(delta, "reasoning_content").ifEmpty { optSafeString(delta, "reasoning") }
                }

                AiApiFormat.ANTHROPIC -> {
                    val delta = obj.optJSONObject("delta") ?: return ""
                    optSafeString(delta, "thinking")
                }

                AiApiFormat.GEMINI -> {
                    val candidates = obj.optJSONArray("candidates") ?: return ""
                    if (candidates.length() == 0) return ""
                    val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                        ?: return ""
                    buildString {
                        for (i in 0 until parts.length()) {
                            val part = parts.optJSONObject(i) ?: continue
                            if (part.optBoolean("thought", false)) {
                                append(optSafeString(part, "text"))
                            }
                        }
                    }
                }
            }
        }

        internal fun extractFinishReason(format: AiApiFormat, dataJson: String): String {
            val obj = runCatching { JSONObject(dataJson) }.getOrNull() ?: return ""
            return when (format) {
                AiApiFormat.OPENAI_COMPATIBLE -> {
                    val choices = obj.optJSONArray("choices") ?: return ""
                    if (choices.length() == 0) "" else optSafeString(choices.optJSONObject(0), "finish_reason")
                }

                AiApiFormat.ANTHROPIC -> {
                    optSafeString(obj.optJSONObject("delta"), "stop_reason")
                        .ifEmpty { optSafeString(obj, "stop_reason") }
                }

                AiApiFormat.GEMINI -> {
                    val candidates = obj.optJSONArray("candidates") ?: return ""
                    if (candidates.length() == 0) "" else optSafeString(candidates.optJSONObject(0), "finishReason")
                }
            }
        }

        internal fun extractStreamError(dataJson: String): String {
            val obj = runCatching { JSONObject(dataJson) }.getOrNull() ?: return ""
            if (!obj.has("error") || obj.isNull("error")) return ""
            val errObj = obj.optJSONObject("error")
            if (errObj != null) {
                return optSafeString(errObj, "message").trim().ifEmpty { errObj.toString().take(160) }
            }
            return optSafeString(obj, "error").trim().take(160)
        }

        internal fun extractNonStreamOrSseText(format: AiApiFormat, rawBody: String): String {
            val trimmed = rawBody.trim()
            if (trimmed.isEmpty()) return ""
            if (trimmed.startsWith("data:") || trimmed.contains("\ndata:")) {
                val sb = StringBuilder()
                trimmed.lineSequence().forEach { line ->
                    val t = line.trim()
                    if (t.startsWith("data:")) {
                        val data = t.removePrefix("data:").trim()
                        if (data.isNotEmpty() && data != "[DONE]") {
                            sb.append(extractStreamDelta(format, data))
                        }
                    }
                }
                return sb.toString()
            }
            if (trimmed.startsWith("[")) {
                val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return ""
                val sb = StringBuilder()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    sb.append(extractNonStreamObject(format, item))
                }
                return sb.toString()
            }
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return ""
            return extractNonStreamObject(format, obj)
        }

        private fun extractNonStreamObject(format: AiApiFormat, obj: JSONObject): String = when (format) {
            AiApiFormat.OPENAI_COMPATIBLE -> {
                val choices = obj.optJSONArray("choices")
                if (choices == null || choices.length() == 0) {
                    ""
                } else {
                    val first = choices.optJSONObject(0)
                    val msg = first?.optJSONObject("message")
                    val fromMsg = extractOpenAiContent(msg?.opt("content"))
                    fromMsg.ifEmpty { extractOpenAiContent(first?.optJSONObject("delta")?.opt("content")) }
                }
            }

            AiApiFormat.ANTHROPIC -> {
                val content = obj.optJSONArray("content") ?: return ""
                val sb = StringBuilder()
                for (i in 0 until content.length()) {
                    val part = content.optJSONObject(i) ?: continue
                    if (optSafeString(part, "type") == "text" || part.has("text")) {
                        sb.append(optSafeString(part, "text"))
                    }
                }
                sb.toString()
            }

            AiApiFormat.GEMINI -> extractGeminiCandidateText(obj)
        }

        private fun extractGeminiCandidateText(obj: JSONObject): String {
            val candidates = obj.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                sb.append(optSafeString(part, "text"))
            }
            return sb.toString()
        }

        private fun extractOpenAiContent(raw: Any?): String {
            if (raw == null || raw === JSONObject.NULL) return ""
            return when (raw) {
                is String -> raw
                is JSONArray -> buildString {
                    for (i in 0 until raw.length()) {
                        val item = raw.opt(i)
                        if (item is String) {
                            append(item)
                        } else if (item is JSONObject) {
                            append(optSafeString(item, "text"))
                        }
                    }
                }
                else -> ""
            }
        }

        internal fun parseModelsResponse(format: AiApiFormat, rawBody: String): List<String> {
            val obj = runCatching { JSONObject(rawBody.trim()) }.getOrNull() ?: return emptyList()
            val out = LinkedHashSet<String>()
            when (format) {
                AiApiFormat.OPENAI_COMPATIBLE,
                AiApiFormat.ANTHROPIC,
                -> {
                    val data = obj.optJSONArray("data")
                    if (data != null) {
                        for (i in 0 until data.length()) {
                            val id = optSafeString(data.optJSONObject(i), "id").trim()
                            if (id.isNotEmpty()) out.add(id)
                        }
                    }
                }

                AiApiFormat.GEMINI -> {
                    val models = obj.optJSONArray("models")
                    if (models != null) {
                        for (i in 0 until models.length()) {
                            val item = models.optJSONObject(i) ?: continue
                            val name = optSafeString(item, "name").trim().removePrefix("models/")
                            if (name.isNotEmpty()) out.add(name)
                        }
                    }
                }
            }
            return out.sortedWith(String.CASE_INSENSITIVE_ORDER)
        }

        internal fun formatHttpError(code: Int, rawBody: String): String {
            val providerMsg = extractErrorMessage(rawBody)
            val prefix = when (code) {
                400 -> "请求参数错误 (HTTP 400)"
                401 -> "认证失败，请检查 API Key (HTTP 401)"
                403 -> "无权限访问该接口或模型 (HTTP 403)"
                404 -> "接口路径或模型不存在 (HTTP 404)"
                429 -> "请求过于频繁或额度不足 (HTTP 429)"
                in 500..599 -> "AI 服务端异常 (HTTP $code)"
                else -> "请求失败 (HTTP $code)"
            }
            return if (providerMsg.isNotEmpty()) "$prefix：$providerMsg" else prefix
        }

        private fun extractErrorMessage(rawBody: String): String {
            val trimmed = rawBody.trim()
            if (trimmed.isEmpty()) return ""
            val obj = runCatching { JSONObject(trimmed) }.getOrNull()
            if (obj != null) {
                val errObj = obj.optJSONObject("error")
                val nested = optSafeString(errObj, "message").trim()
                if (nested.isNotEmpty()) return nested.take(180)
                val directErr = optSafeString(obj, "error").trim()
                if (directErr.isNotEmpty() && !directErr.startsWith("{")) return directErr.take(180)
                val directMsg = optSafeString(obj, "message").trim()
                if (directMsg.isNotEmpty()) return directMsg.take(180)
            }
            return trimmed.replace(Regex("\\s+"), " ").take(140)
        }

        private fun formatNetworkError(t: Throwable): String {
            val msg = t.message?.trim().orEmpty()
            return if (msg.isNotEmpty()) "网络请求失败：$msg" else "网络请求失败 (${t.javaClass.simpleName})"
        }

        private fun optSafeString(obj: JSONObject?, key: String): String {
            if (obj == null || !obj.has(key) || obj.isNull(key)) return ""
            val raw = obj.opt(key) ?: return ""
            if (raw === JSONObject.NULL) return ""
            return raw as? String ?: ""
        }

        private fun defaultClient(noProxy: Boolean): OkHttpClient = OkHttpClient.Builder()
            .apply {
                if (noProxy) {
                    proxy(Proxy.NO_PROXY)
                }
                connectTimeout(15, TimeUnit.SECONDS)
                writeTimeout(60, TimeUnit.SECONDS)
                readTimeout(120, TimeUnit.SECONDS)
            }
            .build()
    }
}
