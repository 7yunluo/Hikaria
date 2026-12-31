// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ai

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.data.BridgeHealthClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.net.URLEncoder

enum class AiApiFormat(
    val id: String,
    val label: String,
    val urlPlaceholder: String,
    val modelPlaceholder: String,
) {
    OPENAI_COMPATIBLE(
        id = "openai_compatible",
        label = "OpenAI 兼容",
        urlPlaceholder = "例如 https://api.openai.com/v1 或 http://localhost:11434/v1",
        modelPlaceholder = "例如 gpt-4o-mini / deepseek-chat / qwen2.5:14b",
    ),
    ANTHROPIC(
        id = "anthropic",
        label = "Anthropic",
        urlPlaceholder = "例如 https://api.anthropic.com/v1",
        modelPlaceholder = "例如 claude-sonnet-4-5",
    ),
    GEMINI(
        id = "gemini",
        label = "Gemini",
        urlPlaceholder = "例如 https://generativelanguage.googleapis.com/v1beta",
        modelPlaceholder = "例如 gemini-2.5-flash",
    ),
    ;

    companion object {
        fun fromId(raw: String?): AiApiFormat {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.id.equals(clean, ignoreCase = true) } ?: OPENAI_COMPATIBLE
        }
    }
}

@Immutable
data class AiModelConfig(
    val apiFormat: AiApiFormat = AiApiFormat.OPENAI_COMPATIBLE,
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
) {
    val isConfigured: Boolean
        get() = AiEndpointPolicy.normalizeBaseUrl(baseUrl) != null && model.trim().isNotEmpty()

    val resolvedChatEndpoint: String?
        get() = AiEndpointPolicy.resolveChatEndpoint(
            format = apiFormat,
            rawBaseUrl = baseUrl,
            model = model,
            allowPlaceholderModel = true,
        )

    fun sanitized(): AiModelConfig = copy(
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        model = model.trim(),
    )
}

/**
 * AI 配置容器：当前仅包含单一默认模型，保留嵌套结构以便后续扩展多模型与能力槽位。
 */
@Immutable
data class AiConfig(
    val defaultModel: AiModelConfig = AiModelConfig(),
) {
    val isConfigured: Boolean
        get() = defaultModel.isConfigured

    fun sanitized(): AiConfig = copy(defaultModel = defaultModel.sanitized())
}

object AiEndpointPolicy {

    fun normalizeBaseUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            looksLikeLocalAuthority(trimmed) -> "http://$trimmed"
            else -> "https://$trimmed"
        }
        val clean = withScheme.trimEnd('/')
        val parsed = clean.takeIf { it.isNotEmpty() }?.toHttpUrlOrNull() ?: return null
        if (parsed.host.isBlank()) return null
        return clean
    }

    fun isLocalAddress(rawUrl: String): Boolean {
        val normalized = normalizeBaseUrl(rawUrl) ?: return false
        return BridgeHealthClient.isLocalAddress(normalized)
    }

    fun resolveChatEndpoint(
        format: AiApiFormat,
        rawBaseUrl: String,
        model: String = "",
        allowPlaceholderModel: Boolean = false,
    ): String? {
        val base = normalizeBaseUrl(rawBaseUrl) ?: return null
        val parsed = base.toHttpUrlOrNull() ?: return null
        val hasPath = parsed.encodedPath.isNotEmpty() && parsed.encodedPath != "/"
        return when (format) {
            AiApiFormat.OPENAI_COMPATIBLE -> {
                when {
                    base.endsWith("/chat/completions", ignoreCase = true) -> base
                    hasPath -> "$base/chat/completions"
                    else -> "$base/v1/chat/completions"
                }
            }

            AiApiFormat.ANTHROPIC -> {
                when {
                    base.endsWith("/messages", ignoreCase = true) -> base
                    hasPath -> "$base/messages"
                    else -> "$base/v1/messages"
                }
            }

            AiApiFormat.GEMINI -> {
                if (base.contains(":generateContent", ignoreCase = true) ||
                    base.contains(":streamGenerateContent", ignoreCase = true)
                ) {
                    return base
                }
                val cleanModel = model.trim().removePrefix("models/")
                val modelSegment = if (cleanModel.isNotEmpty()) {
                    encodePathSegment(cleanModel)
                } else if (allowPlaceholderModel) {
                    "{model}"
                } else {
                    return null
                }
                when {
                    base.endsWith("/models", ignoreCase = true) -> "$base/$modelSegment:generateContent"
                    hasPath -> "$base/models/$modelSegment:generateContent"
                    else -> "$base/v1beta/models/$modelSegment:generateContent"
                }
            }
        }
    }

    fun resolveStreamChatEndpoint(
        format: AiApiFormat,
        rawBaseUrl: String,
        model: String,
    ): String? {
        val standard = resolveChatEndpoint(
            format = format,
            rawBaseUrl = rawBaseUrl,
            model = model,
            allowPlaceholderModel = false,
        ) ?: return null
        if (format != AiApiFormat.GEMINI) return standard
        val streamPath = when {
            standard.contains(":streamGenerateContent", ignoreCase = true) -> standard
            standard.contains(":generateContent", ignoreCase = true) ->
                standard.replace(":generateContent", ":streamGenerateContent", ignoreCase = true)
            else -> standard
        }
        return if (streamPath.contains("alt=sse", ignoreCase = true)) {
            streamPath
        } else {
            val separator = if (streamPath.contains('?')) '&' else '?'
            "$streamPath${separator}alt=sse"
        }
    }

    fun resolveModelsEndpoint(
        format: AiApiFormat,
        rawBaseUrl: String,
    ): String? {
        val base = normalizeBaseUrl(rawBaseUrl) ?: return null
        val parsed = base.toHttpUrlOrNull() ?: return null
        val hasPath = parsed.encodedPath.isNotEmpty() && parsed.encodedPath != "/"
        return when (format) {
            AiApiFormat.OPENAI_COMPATIBLE -> {
                val stripped = if (base.endsWith("/chat/completions", ignoreCase = true)) {
                    base.dropLast("/chat/completions".length).trimEnd('/')
                } else {
                    base
                }
                val strippedParsed = stripped.toHttpUrlOrNull() ?: return null
                val strippedHasPath = strippedParsed.encodedPath.isNotEmpty() && strippedParsed.encodedPath != "/"
                if (strippedHasPath) "$stripped/models" else "$stripped/v1/models"
            }

            AiApiFormat.ANTHROPIC -> {
                val stripped = if (base.endsWith("/messages", ignoreCase = true)) {
                    base.dropLast("/messages".length).trimEnd('/')
                } else {
                    base
                }
                val strippedParsed = stripped.toHttpUrlOrNull() ?: return null
                val strippedHasPath = strippedParsed.encodedPath.isNotEmpty() && strippedParsed.encodedPath != "/"
                if (strippedHasPath) "$stripped/models" else "$stripped/v1/models"
            }

            AiApiFormat.GEMINI -> {
                val modelsIdx = base.indexOf("/models/", ignoreCase = true)
                val stripped = if (modelsIdx >= 0) base.substring(0, modelsIdx) else base
                when {
                    stripped.endsWith("/models", ignoreCase = true) -> stripped
                    hasPath -> "$stripped/models"
                    else -> "$stripped/v1beta/models"
                }
            }
        }
    }

    private fun looksLikeLocalAuthority(raw: String): Boolean {
        val authority = raw.substringBefore('/').substringBefore('?').trim().lowercase()
        val host = if (authority.startsWith("[")) {
            authority.substringAfter('[').substringBefore(']')
        } else {
            authority.substringBefore(':')
        }
        return BridgeHealthClient.isLocalAddress("http://$host")
    }

    private fun encodePathSegment(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
}

object AiConfigCodec {
    private const val CURRENT_VERSION = 1
    private const val KEY_VERSION = "version"
    private const val KEY_DEFAULT_MODEL = "defaultModel"
    private const val KEY_API_FORMAT = "apiFormat"
    private const val KEY_BASE_URL = "baseUrl"
    private const val KEY_API_KEY = "apiKey"
    private const val KEY_MODEL = "model"

    fun encode(config: AiConfig): JSONObject {
        val clean = config.sanitized()
        return JSONObject().apply {
            put(KEY_VERSION, CURRENT_VERSION)
            put(
                KEY_DEFAULT_MODEL,
                JSONObject().apply {
                    put(KEY_API_FORMAT, clean.defaultModel.apiFormat.id)
                    put(KEY_BASE_URL, clean.defaultModel.baseUrl)
                    put(KEY_API_KEY, clean.defaultModel.apiKey)
                    put(KEY_MODEL, clean.defaultModel.model)
                },
            )
        }
    }

    fun decode(obj: JSONObject?): AiConfig {
        if (obj == null) return AiConfig()
        val modelObj = obj.optJSONObject(KEY_DEFAULT_MODEL) ?: obj
        return AiConfig(
            defaultModel = AiModelConfig(
                apiFormat = AiApiFormat.fromId(optCleanString(modelObj, KEY_API_FORMAT)),
                baseUrl = optCleanString(modelObj, KEY_BASE_URL),
                apiKey = optCleanString(modelObj, KEY_API_KEY),
                model = optCleanString(modelObj, KEY_MODEL),
            ),
        ).sanitized()
    }

    fun encodeString(config: AiConfig): String = encode(config).toString()

    fun decodeString(raw: String?): AiConfig {
        if (raw.isNullOrBlank()) return AiConfig()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(AiConfig())
    }

    private fun optCleanString(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) return ""
        return obj.optString(key, "").trim()
    }
}
