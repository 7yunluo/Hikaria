// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ai

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.data.BridgeHealthClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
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

enum class AiModelSlot(
    val id: String,
    val label: String,
    val description: String,
) {
    CHAT("chat", "AI 助手对话", "日常对话、多轮问答与工具调用（默认主力模型）"),
    SUMMARY("summary", "消息总结", "群聊与私聊消息分块总结"),
    SEARCH("search", "AI 模糊检索", "关键词意图规划与语义精排"),
    BRIEFING("briefing", "定时早报 / 晚报", "跨群增量汇总与定时简报"),
    ;

    companion object {
        fun fromId(raw: String?): AiModelSlot =
            entries.firstOrNull { it.id.equals(raw?.trim().orEmpty(), ignoreCase = true) } ?: CHAT
    }
}

enum class AiWebSearchFormat(
    val id: String,
    val label: String,
    val urlPlaceholder: String,
) {
    TOOLS_SEARCH(
        id = "tools_search",
        label = "v1/tools/search",
        urlPlaceholder = "留空复用上方提供商，或填 https://api.deepseek.com/v1/tools/search",
    ),
    TAVILY(
        id = "tavily",
        label = "Tavily",
        urlPlaceholder = "例如 https://api.tavily.com/search",
    ),
    BOCHA(
        id = "bocha",
        label = "博查",
        urlPlaceholder = "例如 https://api.bochaai.com/v1/web-search",
    ),
    EXA(
        id = "exa",
        label = "Exa",
        urlPlaceholder = "例如 https://api.exa.ai/search",
    ),
    SERPER(
        id = "serper",
        label = "Serper",
        urlPlaceholder = "例如 https://google.serper.dev/search",
    ),
    SEARXNG(
        id = "searxng",
        label = "SearXNG",
        urlPlaceholder = "例如 http://127.0.0.1:8080/search",
    ),
    ;

    companion object {
        fun fromId(raw: String?): AiWebSearchFormat =
            entries.firstOrNull { it.id.equals(raw?.trim().orEmpty(), ignoreCase = true) } ?: TOOLS_SEARCH
    }
}

@Immutable
data class AiWebSearchConfig(
    val enabled: Boolean = false,
    val format: AiWebSearchFormat = AiWebSearchFormat.TOOLS_SEARCH,
    val providerId: String = "",
    val searchEndpointUrl: String = "",
    val fetchEndpointUrl: String = "",
    val apiKey: String = "",
    val maxResults: Int = 8,
    val includeContent: Boolean = false,
) {
    fun sanitized(validProviderIds: Set<String>? = null): AiWebSearchConfig {
        val cleanPid = providerId.trim()
        val effectivePid = if (validProviderIds == null || cleanPid in validProviderIds) cleanPid else ""
        return AiWebSearchConfig(
            enabled = enabled,
            format = format,
            providerId = effectivePid,
            searchEndpointUrl = searchEndpointUrl.trim().trimEnd('/'),
            fetchEndpointUrl = fetchEndpointUrl.trim().trimEnd('/'),
            apiKey = apiKey.trim(),
            maxResults = maxResults.coerceIn(1, 20),
            includeContent = includeContent,
        )
    }

    fun resolvePreviewSearchUrl(
        providers: List<AiProviderConfig>,
        activeChatProviderId: String = "",
    ): String? {
        if (format == AiWebSearchFormat.TOOLS_SEARCH) {
            val matchedProvider = providerId.takeIf { it.isNotBlank() }?.let { pid -> providers.firstOrNull { it.id == pid } }
                ?: searchEndpointUrl.takeIf { it.isBlank() }?.let {
                    activeChatProviderId.takeIf { it.isNotBlank() }?.let { pid -> providers.firstOrNull { it.id == pid } }
                        ?: providers.firstOrNull { it.baseUrl.isNotBlank() }
                }
            val raw = searchEndpointUrl.trim().ifEmpty { matchedProvider?.baseUrl.orEmpty() }
            val base = AiEndpointPolicy.normalizeBaseUrl(raw) ?: return null
            val stripped = base
                .removeSuffix("/chat/completions")
                .removeSuffix("/responses")
                .removeSuffix("/messages")
                .removeSuffix("/models")
                .trimEnd('/')
            return when {
                stripped.endsWith("/tools/search", ignoreCase = true) ||
                    stripped.endsWith("/tools/search_pro", ignoreCase = true) ||
                    stripped.endsWith("/search", ignoreCase = true) -> stripped
                stripped.endsWith("/tools", ignoreCase = true) -> "$stripped/search"
                else -> {
                    val parsed = stripped.toHttpUrlOrNull()
                    val hasPath = parsed != null && parsed.encodedPath.isNotEmpty() && parsed.encodedPath != "/"
                    if (hasPath) "$stripped/tools/search" else "$stripped/v1/tools/search"
                }
            }
        }
        val normalized = AiEndpointPolicy.normalizeBaseUrl(searchEndpointUrl) ?: return null
        if (format == AiWebSearchFormat.SEARXNG) {
            val parsed = normalized.toHttpUrlOrNull()
            val hasPath = parsed != null && parsed.encodedPath.isNotEmpty() && parsed.encodedPath != "/"
            return if (hasPath) normalized else "$normalized/search"
        }
        return normalized
    }

    fun resolvePreviewFetchUrl(
        providers: List<AiProviderConfig>,
        activeChatProviderId: String = "",
    ): String? {
        val explicit = fetchEndpointUrl.trim()
        if (explicit.isNotEmpty()) {
            val base = AiEndpointPolicy.normalizeBaseUrl(explicit) ?: return null
            val stripped = base
                .removeSuffix("/chat/completions")
                .removeSuffix("/responses")
                .removeSuffix("/messages")
                .removeSuffix("/models")
                .trimEnd('/')
            return when {
                stripped.endsWith("/fetch", ignoreCase = true) -> stripped
                stripped.endsWith("/tools", ignoreCase = true) -> "$stripped/fetch"
                else -> {
                    val parsed = stripped.toHttpUrlOrNull()
                    val hasPath = parsed != null && parsed.encodedPath.isNotEmpty() && parsed.encodedPath != "/"
                    if (hasPath) "$stripped/tools/fetch" else "$stripped/v1/tools/fetch"
                }
            }
        }
        val searchUrl = resolvePreviewSearchUrl(providers, activeChatProviderId) ?: return null
        return when {
            searchUrl.endsWith("/tools/search_pro", ignoreCase = true) ->
                searchUrl.dropLast("/tools/search_pro".length) + "/tools/fetch"
            searchUrl.endsWith("/tools/search", ignoreCase = true) ->
                searchUrl.dropLast("/tools/search".length) + "/tools/fetch"
            else -> null
        }
    }
}

@Immutable
data class AiWebSearchTestResult(
    val ok: Boolean,
    val message: String,
    val resolvedSearchUrl: String = "",
    val resolvedFetchUrl: String = "",
    val resultCount: Int = 0,
    val topTitle: String = "",
    val durationMs: Long = 0L,
)

@Immutable
data class AiModelConfig(
    val apiFormat: AiApiFormat = AiApiFormat.OPENAI_COMPATIBLE,
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
) {
    val isConfigured: Boolean
        get() = AiEndpointPolicy.normalizeBaseUrl(baseUrl) != null && model.trim().isNotEmpty()

    val hasAnyField: Boolean
        get() = baseUrl.isNotBlank() || apiKey.isNotBlank() || model.isNotBlank()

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

const val DEFAULT_AI_PROVIDER_ID = "default_provider"
const val DEFAULT_AI_MODEL_PROFILE_ID = "default"

@Immutable
data class AiProviderConfig(
    val id: String = DEFAULT_AI_PROVIDER_ID,
    val name: String = "",
    val apiFormat: AiApiFormat = AiApiFormat.OPENAI_COMPATIBLE,
    val baseUrl: String = "",
    val apiKey: String = "",
) {
    val isConfigured: Boolean
        get() = AiEndpointPolicy.normalizeBaseUrl(baseUrl) != null

    val hasAnyField: Boolean
        get() = name.isNotBlank() || baseUrl.isNotBlank() || apiKey.isNotBlank()

    val displayName: String
        get() = name.trim().ifEmpty { inferAiProviderLabel(baseUrl, apiFormat) }

    fun toModelConfig(model: String = ""): AiModelConfig = AiModelConfig(
        apiFormat = apiFormat,
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        model = model.trim(),
    )

    fun sanitized(fallbackId: String = DEFAULT_AI_PROVIDER_ID): AiProviderConfig {
        val cleanId = id.trim().ifEmpty { fallbackId }
        val cleanUrl = baseUrl.trim().trimEnd('/')
        val cleanKey = apiKey.trim()
        val cleanName = name.trim().ifEmpty { inferAiProviderLabel(cleanUrl, apiFormat) }
        return AiProviderConfig(
            id = cleanId,
            name = cleanName,
            apiFormat = apiFormat,
            baseUrl = cleanUrl,
            apiKey = cleanKey,
        )
    }
}

fun inferAiProviderLabel(
    rawBaseUrl: String,
    apiFormat: AiApiFormat = AiApiFormat.OPENAI_COMPATIBLE,
): String {
    val normalized = AiEndpointPolicy.normalizeBaseUrl(rawBaseUrl)
    val host = normalized?.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
    if (host.isEmpty()) return apiFormat.label
    return when {
        host == "api.openai.com" -> "OpenAI"
        host == "api.anthropic.com" -> "Anthropic"
        host == "generativelanguage.googleapis.com" -> "Google Gemini"
        host == "api.deepseek.com" -> "DeepSeek"
        host == "openrouter.ai" || host.endsWith(".openrouter.ai") -> "OpenRouter"
        host == "api.siliconflow.cn" || host == "api.siliconflow.com" -> "SiliconFlow"
        host == "open.bigmodel.cn" -> "智谱 AI"
        host == "dashscope.aliyuncs.com" -> "阿里云百炼"
        host == "api.moonshot.cn" || host == "api.moonshot.ai" -> "Moonshot"
        host == "api.x.ai" -> "xAI"
        host == "api.groq.com" -> "Groq"
        BridgeHealthClient.isLocalAddress("http://$host") -> "本地接口"
        else -> host
    }
}

@Immutable
data class AiModelProfile(
    val id: String,
    val name: String = "",
    val providerId: String = "",
    val model: String = "",
    val config: AiModelConfig = AiModelConfig(),
) {
    val effectiveModel: String
        get() = model.trim().ifEmpty { config.model.trim() }

    val isConfigured: Boolean
        get() = config.isConfigured

    val displayName: String
        get() = name.trim().ifEmpty { effectiveModel.ifEmpty { "未命名模型" } }

    fun sanitized(
        fallbackId: String = DEFAULT_AI_MODEL_PROFILE_ID,
        resolvedProvider: AiProviderConfig? = null,
    ): AiModelProfile {
        val cleanModel = model.trim().ifEmpty { config.model.trim() }
        val cleanConfig = if (resolvedProvider != null) {
            resolvedProvider.toModelConfig(cleanModel)
        } else {
            config.copy(model = cleanModel).sanitized()
        }
        val cleanId = id.trim().ifEmpty { fallbackId }
        val cleanName = name.trim().ifEmpty { cleanConfig.model.ifEmpty { "默认模型" } }
        return AiModelProfile(
            id = cleanId,
            name = cleanName,
            providerId = resolvedProvider?.id ?: providerId.trim(),
            model = cleanConfig.model,
            config = cleanConfig,
        )
    }
}

@Immutable
data class AiModelSlots(
    val chatProfileId: String = "",
    val summaryProfileId: String = "",
    val searchProfileId: String = "",
    val briefingProfileId: String = "",
) {
    fun profileIdFor(slot: AiModelSlot): String = when (slot) {
        AiModelSlot.CHAT -> chatProfileId
        AiModelSlot.SUMMARY -> summaryProfileId
        AiModelSlot.SEARCH -> searchProfileId
        AiModelSlot.BRIEFING -> briefingProfileId
    }

    fun withSlot(slot: AiModelSlot, profileId: String): AiModelSlots = when (slot) {
        AiModelSlot.CHAT -> copy(chatProfileId = profileId.trim())
        AiModelSlot.SUMMARY -> copy(summaryProfileId = profileId.trim())
        AiModelSlot.SEARCH -> copy(searchProfileId = profileId.trim())
        AiModelSlot.BRIEFING -> copy(briefingProfileId = profileId.trim())
    }

    fun sanitized(validProfileIds: Set<String>): AiModelSlots = AiModelSlots(
        chatProfileId = chatProfileId.trim().takeIf { it in validProfileIds }.orEmpty(),
        summaryProfileId = summaryProfileId.trim().takeIf { it in validProfileIds }.orEmpty(),
        searchProfileId = searchProfileId.trim().takeIf { it in validProfileIds }.orEmpty(),
        briefingProfileId = briefingProfileId.trim().takeIf { it in validProfileIds }.orEmpty(),
    )
}

/**
 * AI 配置容器：服务提供商（API 格式 / 地址 / Key）与模型分离管理，支持 4 个能力槽位，
 * 并保持 [defaultModel] 及 v1/v2 配置结构向后兼容。
 */
@Immutable
data class AiConfig(
    val defaultModel: AiModelConfig = AiModelConfig(),
    val providers: List<AiProviderConfig> = emptyList(),
    val profiles: List<AiModelProfile> = emptyList(),
    val slots: AiModelSlots = AiModelSlots(),
    val webSearch: AiWebSearchConfig = AiWebSearchConfig(),
) {
    val effectiveProfiles: List<AiModelProfile>
        get() = if (profiles.isNotEmpty()) {
            profiles
        } else if (providers.isEmpty() && defaultModel.hasAnyField) {
            listOf(
                AiModelProfile(
                    id = DEFAULT_AI_MODEL_PROFILE_ID,
                    name = defaultModel.model.trim().ifEmpty { "默认模型" },
                    providerId = DEFAULT_AI_PROVIDER_ID,
                    model = defaultModel.model.trim(),
                    config = defaultModel,
                ),
            )
        } else {
            emptyList()
        }

    val effectiveProviders: List<AiProviderConfig>
        get() = if (providers.isNotEmpty()) {
            providers
        } else {
            sanitized().providers
        }

    val isConfigured: Boolean
        get() = resolveProfile(AiModelSlot.CHAT) != null || (providers.isEmpty() && profiles.isEmpty() && defaultModel.isConfigured)

    val hasAnyConfiguredProvider: Boolean
        get() = effectiveProviders.any { it.isConfigured }

    fun providerFor(profile: AiModelProfile): AiProviderConfig? =
        providers.firstOrNull { it.id == profile.providerId }

    fun profilesForProvider(providerId: String): List<AiModelProfile> =
        effectiveProfiles.filter { it.providerId == providerId }

    fun modelDisplayLabel(profile: AiModelProfile): String {
        val base = profile.displayName
        val sameNameCount = effectiveProfiles.count { it.displayName.equals(base, ignoreCase = true) }
        if (sameNameCount <= 1) return base
        val providerName = providerFor(profile)?.displayName.orEmpty()
        return if (providerName.isNotEmpty()) "$base ($providerName)" else base
    }

    fun resolveProfile(
        slot: AiModelSlot,
        overrideProfileId: String? = null,
    ): AiModelProfile? {
        val list = effectiveProfiles
        val cleanOverride = overrideProfileId?.trim().orEmpty()
        if (cleanOverride.isNotEmpty()) {
            list.firstOrNull {
                it.isConfigured &&
                    (it.id.equals(cleanOverride, ignoreCase = true) ||
                        it.displayName.equals(cleanOverride, ignoreCase = true))
            }?.let { return it }
        }
        val slotId = slots.profileIdFor(slot).trim()
        if (slotId.isNotEmpty()) {
            list.firstOrNull { it.id == slotId && it.isConfigured }?.let { return it }
        }
        val chatId = slots.chatProfileId.trim()
        if (chatId.isNotEmpty()) {
            list.firstOrNull { it.id == chatId && it.isConfigured }?.let { return it }
        }
        list.firstOrNull { it.isConfigured }?.let { return it }
        if (providers.isEmpty() && profiles.isEmpty() && defaultModel.isConfigured) {
            return AiModelProfile(
                id = DEFAULT_AI_MODEL_PROFILE_ID,
                name = defaultModel.model.trim().ifEmpty { "默认模型" },
                providerId = DEFAULT_AI_PROVIDER_ID,
                model = defaultModel.model.trim(),
                config = defaultModel,
            )
        }
        return null
    }

    fun resolveModel(
        slot: AiModelSlot,
        overrideProfileId: String? = null,
    ): AiModelConfig = resolveProfile(slot, overrideProfileId)?.config
        ?: if (providers.isEmpty() && profiles.isEmpty()) defaultModel else AiModelConfig()

    fun sanitized(): AiConfig {
        val cleanDefault = defaultModel.sanitized()

        // 1. 整理显式提供商列表并建立索引
        val seenProviderIds = LinkedHashSet<String>()
        val dedupedProviders = ArrayList<AiProviderConfig>()
        val providerById = LinkedHashMap<String, AiProviderConfig>()
        val providerByEndpointKey = LinkedHashMap<Triple<AiApiFormat, String, String>, AiProviderConfig>()

        fun providerEndpointKey(apiFormat: AiApiFormat, baseUrl: String, apiKey: String): Triple<AiApiFormat, String, String> {
            val normUrl = AiEndpointPolicy.normalizeBaseUrl(baseUrl)?.lowercase() ?: baseUrl.trim().trimEnd('/').lowercase()
            return Triple(apiFormat, normUrl, apiKey.trim())
        }

        fun registerProvider(raw: AiProviderConfig, preferredFallbackId: String): AiProviderConfig {
            val baseId = raw.id.trim().ifEmpty { preferredFallbackId }
            var uniqueId = baseId
            var suffix = 2
            while (!seenProviderIds.add(uniqueId)) {
                uniqueId = "${baseId}_$suffix"
                suffix++
            }
            val clean = raw.sanitized(fallbackId = uniqueId).copy(id = uniqueId)
            dedupedProviders.add(clean)
            providerById[clean.id] = clean
            if (clean.baseUrl.isNotEmpty() || clean.apiKey.isNotEmpty()) {
                providerByEndpointKey.putIfAbsent(
                    providerEndpointKey(clean.apiFormat, clean.baseUrl, clean.apiKey),
                    clean,
                )
            }
            return clean
        }

        providers.forEachIndexed { idx, provider ->
            if (!provider.hasAnyField && providers.size > 1) return@forEachIndexed
            registerProvider(
                raw = provider,
                preferredFallbackId = if (idx == 0) DEFAULT_AI_PROVIDER_ID else "provider_${idx + 1}",
            )
        }

        // 2. 收集待整理的模型列表（仅当既无提供商也无模型时才兼容 v1 defaultModel）
        val rawProfiles = if (profiles.isNotEmpty()) {
            profiles
        } else if (dedupedProviders.isEmpty() && cleanDefault.hasAnyField) {
            listOf(
                AiModelProfile(
                    id = DEFAULT_AI_MODEL_PROFILE_ID,
                    name = cleanDefault.model.ifEmpty { "默认模型" },
                    model = cleanDefault.model,
                    config = cleanDefault,
                ),
            )
        } else {
            emptyList()
        }

        // 3. 将每个模型绑定到对应提供商并继承其 API 格式 / 地址 / Key；
        //    对 v1/v2 遗留的平铺模型自动按 (apiFormat, baseUrl, apiKey) 归并到共享提供商。
        val seenProfileIds = LinkedHashSet<String>()
        val dedupedProfiles = ArrayList<AiModelProfile>(rawProfiles.size)
        rawProfiles.forEachIndexed { idx, profile ->
            val baseId = profile.id.trim().ifEmpty {
                if (idx == 0) DEFAULT_AI_MODEL_PROFILE_ID else "model_${idx + 1}"
            }
            var uniqueId = baseId
            var suffix = 2
            while (!seenProfileIds.add(uniqueId)) {
                uniqueId = "${baseId}_$suffix"
                suffix++
            }
            val directProvider = profile.providerId.trim().takeIf { it.isNotEmpty() }?.let { providerById[it] }
            val resolvedProvider = directProvider ?: run {
                val cfg = profile.config.sanitized()
                if (cfg.baseUrl.isNotEmpty() || cfg.apiKey.isNotEmpty()) {
                    val key = providerEndpointKey(cfg.apiFormat, cfg.baseUrl, cfg.apiKey)
                    providerByEndpointKey[key] ?: registerProvider(
                        raw = AiProviderConfig(
                            id = if (dedupedProviders.isEmpty()) DEFAULT_AI_PROVIDER_ID else "provider_${dedupedProviders.size + 1}",
                            name = inferAiProviderLabel(cfg.baseUrl, cfg.apiFormat),
                            apiFormat = cfg.apiFormat,
                            baseUrl = cfg.baseUrl,
                            apiKey = cfg.apiKey,
                        ),
                        preferredFallbackId = if (dedupedProviders.isEmpty()) DEFAULT_AI_PROVIDER_ID else "provider_${dedupedProviders.size + 1}",
                    )
                } else {
                    null
                }
            }
            dedupedProfiles.add(
                profile.sanitized(
                    fallbackId = uniqueId,
                    resolvedProvider = resolvedProvider,
                ),
            )
        }

        val validIds = dedupedProfiles.mapTo(LinkedHashSet()) { it.id }
        var cleanSlots = slots.sanitized(validIds)
        if (cleanSlots.chatProfileId.isEmpty() && dedupedProfiles.isNotEmpty()) {
            val preferredPrimary = dedupedProfiles.firstOrNull { it.isConfigured } ?: dedupedProfiles.first()
            cleanSlots = cleanSlots.copy(chatProfileId = preferredPrimary.id)
        }
        val syncedDefault = dedupedProfiles.firstOrNull { it.id == cleanSlots.chatProfileId }?.config
            ?: dedupedProfiles.firstOrNull { it.isConfigured }?.config
            ?: dedupedProfiles.firstOrNull()?.config
            ?: AiModelConfig()
        val validProviderIds = dedupedProviders.mapTo(LinkedHashSet()) { it.id }
        return AiConfig(
            defaultModel = syncedDefault,
            providers = dedupedProviders,
            profiles = dedupedProfiles,
            slots = cleanSlots,
            webSearch = webSearch.sanitized(validProviderIds),
        )
    }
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
    private const val CURRENT_VERSION = 3
    private const val KEY_VERSION = "version"
    private const val KEY_DEFAULT_MODEL = "defaultModel"
    private const val KEY_PROVIDERS = "providers"
    private const val KEY_PROFILES = "profiles"
    private const val KEY_SLOTS = "slots"
    private const val KEY_ID = "id"
    private const val KEY_NAME = "name"
    private const val KEY_PROVIDER_ID = "providerId"
    private const val KEY_API_FORMAT = "apiFormat"
    private const val KEY_BASE_URL = "baseUrl"
    private const val KEY_API_KEY = "apiKey"
    private const val KEY_MODEL = "model"
    private const val KEY_CONFIG = "config"
    private const val KEY_SLOT_CHAT = "chatProfileId"
    private const val KEY_SLOT_SUMMARY = "summaryProfileId"
    private const val KEY_SLOT_SEARCH = "searchProfileId"
    private const val KEY_SLOT_BRIEFING = "briefingProfileId"
    private const val KEY_WEB_SEARCH = "webSearch"
    private const val KEY_WS_ENABLED = "enabled"
    private const val KEY_WS_FORMAT = "format"
    private const val KEY_WS_SEARCH_URL = "searchEndpointUrl"
    private const val KEY_WS_FETCH_URL = "fetchEndpointUrl"
    private const val KEY_WS_MAX_RESULTS = "maxResults"
    private const val KEY_WS_INCLUDE_CONTENT = "includeContent"

    fun encode(config: AiConfig): JSONObject {
        val clean = config.sanitized()
        return JSONObject().apply {
            put(KEY_VERSION, CURRENT_VERSION)
            put(KEY_DEFAULT_MODEL, encodeModelConfig(clean.defaultModel))
            put(
                KEY_PROVIDERS,
                JSONArray().apply {
                    clean.providers.forEach { provider ->
                        put(
                            JSONObject().apply {
                                put(KEY_ID, provider.id)
                                put(KEY_NAME, provider.name)
                                put(KEY_API_FORMAT, provider.apiFormat.id)
                                put(KEY_BASE_URL, provider.baseUrl)
                                put(KEY_API_KEY, provider.apiKey)
                            },
                        )
                    }
                },
            )
            put(
                KEY_PROFILES,
                JSONArray().apply {
                    clean.profiles.forEach { profile ->
                        put(
                            JSONObject().apply {
                                put(KEY_ID, profile.id)
                                put(KEY_NAME, profile.name)
                                put(KEY_PROVIDER_ID, profile.providerId)
                                put(KEY_MODEL, profile.effectiveModel)
                                put(KEY_API_FORMAT, profile.config.apiFormat.id)
                                put(KEY_BASE_URL, profile.config.baseUrl)
                                put(KEY_API_KEY, profile.config.apiKey)
                                put(KEY_CONFIG, encodeModelConfig(profile.config))
                            },
                        )
                    }
                },
            )
            put(
                KEY_SLOTS,
                JSONObject().apply {
                    put(KEY_SLOT_CHAT, clean.slots.chatProfileId)
                    put(KEY_SLOT_SUMMARY, clean.slots.summaryProfileId)
                    put(KEY_SLOT_SEARCH, clean.slots.searchProfileId)
                    put(KEY_SLOT_BRIEFING, clean.slots.briefingProfileId)
                },
            )
            put(KEY_WEB_SEARCH, encodeWebSearchConfig(clean.webSearch))
        }
    }

    fun decode(obj: JSONObject?): AiConfig {
        if (obj == null) return AiConfig()
        val defaultObj = obj.optJSONObject(KEY_DEFAULT_MODEL) ?: obj
        val defaultModel = decodeModelConfig(defaultObj)
        val providersArr = obj.optJSONArray(KEY_PROVIDERS)
        val providers = if (providersArr != null && providersArr.length() > 0) {
            buildList(providersArr.length()) {
                for (i in 0 until providersArr.length()) {
                    val item = providersArr.optJSONObject(i) ?: continue
                    val id = optCleanString(item, KEY_ID).ifEmpty {
                        if (i == 0) DEFAULT_AI_PROVIDER_ID else "provider_${i + 1}"
                    }
                    val format = AiApiFormat.fromId(optCleanString(item, KEY_API_FORMAT))
                    val baseUrl = optCleanString(item, KEY_BASE_URL)
                    val apiKey = optCleanString(item, KEY_API_KEY)
                    val name = optCleanString(item, KEY_NAME).ifEmpty { inferAiProviderLabel(baseUrl, format) }
                    add(
                        AiProviderConfig(
                            id = id,
                            name = name,
                            apiFormat = format,
                            baseUrl = baseUrl,
                            apiKey = apiKey,
                        ),
                    )
                }
            }
        } else {
            emptyList()
        }
        val profilesArr = obj.optJSONArray(KEY_PROFILES)
        val profiles = if (profilesArr != null && profilesArr.length() > 0) {
            buildList(profilesArr.length()) {
                for (i in 0 until profilesArr.length()) {
                    val item = profilesArr.optJSONObject(i) ?: continue
                    val cfgObj = item.optJSONObject(KEY_CONFIG) ?: item
                    val cfg = decodeModelConfig(cfgObj)
                    val explicitModel = optCleanString(item, KEY_MODEL).ifEmpty { cfg.model }
                    val id = optCleanString(item, KEY_ID).ifEmpty { "model_${i + 1}" }
                    val providerId = optCleanString(item, KEY_PROVIDER_ID)
                    val name = optCleanString(item, KEY_NAME).ifEmpty { explicitModel.ifEmpty { "模型 ${i + 1}" } }
                    add(
                        AiModelProfile(
                            id = id,
                            name = name,
                            providerId = providerId,
                            model = explicitModel,
                            config = cfg.copy(model = explicitModel),
                        ),
                    )
                }
            }
        } else if (providers.isEmpty() && defaultModel.hasAnyField) {
            listOf(
                AiModelProfile(
                    id = DEFAULT_AI_MODEL_PROFILE_ID,
                    name = defaultModel.model.ifEmpty { "默认模型" },
                    model = defaultModel.model,
                    config = defaultModel,
                ),
            )
        } else {
            emptyList()
        }
        val slotsObj = obj.optJSONObject(KEY_SLOTS)
        val slots = if (slotsObj != null) {
            AiModelSlots(
                chatProfileId = optCleanString(slotsObj, KEY_SLOT_CHAT),
                summaryProfileId = optCleanString(slotsObj, KEY_SLOT_SUMMARY),
                searchProfileId = optCleanString(slotsObj, KEY_SLOT_SEARCH),
                briefingProfileId = optCleanString(slotsObj, KEY_SLOT_BRIEFING),
            )
        } else {
            AiModelSlots(chatProfileId = profiles.firstOrNull()?.id.orEmpty())
        }
        val webSearch = decodeWebSearchConfig(obj.optJSONObject(KEY_WEB_SEARCH))
        return AiConfig(
            defaultModel = defaultModel,
            providers = providers,
            profiles = profiles,
            slots = slots,
            webSearch = webSearch,
        ).sanitized()
    }

    fun encodeWebSearchConfig(cfg: AiWebSearchConfig): JSONObject = JSONObject().apply {
        val clean = cfg.sanitized()
        put(KEY_WS_ENABLED, clean.enabled)
        put(KEY_WS_FORMAT, clean.format.id)
        put(KEY_PROVIDER_ID, clean.providerId)
        put(KEY_WS_SEARCH_URL, clean.searchEndpointUrl)
        put(KEY_WS_FETCH_URL, clean.fetchEndpointUrl)
        put(KEY_API_KEY, clean.apiKey)
        put(KEY_WS_MAX_RESULTS, clean.maxResults)
        put(KEY_WS_INCLUDE_CONTENT, clean.includeContent)
    }

    fun decodeWebSearchConfig(obj: JSONObject?): AiWebSearchConfig {
        if (obj == null) return AiWebSearchConfig()
        return AiWebSearchConfig(
            enabled = obj.optBoolean(KEY_WS_ENABLED, false),
            format = AiWebSearchFormat.fromId(optCleanString(obj, KEY_WS_FORMAT)),
            providerId = optCleanString(obj, KEY_PROVIDER_ID),
            searchEndpointUrl = optCleanString(obj, KEY_WS_SEARCH_URL),
            fetchEndpointUrl = optCleanString(obj, KEY_WS_FETCH_URL),
            apiKey = optCleanString(obj, KEY_API_KEY),
            maxResults = obj.optInt(KEY_WS_MAX_RESULTS, 8).coerceIn(1, 20),
            includeContent = obj.optBoolean(KEY_WS_INCLUDE_CONTENT, false),
        ).sanitized()
    }

    fun encodeString(config: AiConfig): String = encode(config).toString()

    fun decodeString(raw: String?): AiConfig {
        if (raw.isNullOrBlank()) return AiConfig()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(AiConfig())
    }

    fun encodeModelConfig(cfg: AiModelConfig): JSONObject = JSONObject().apply {
        val clean = cfg.sanitized()
        put(KEY_API_FORMAT, clean.apiFormat.id)
        put(KEY_BASE_URL, clean.baseUrl)
        put(KEY_API_KEY, clean.apiKey)
        put(KEY_MODEL, clean.model)
    }

    private fun decodeModelConfig(obj: JSONObject): AiModelConfig = AiModelConfig(
        apiFormat = AiApiFormat.fromId(optCleanString(obj, KEY_API_FORMAT)),
        baseUrl = optCleanString(obj, KEY_BASE_URL),
        apiKey = optCleanString(obj, KEY_API_KEY),
        model = optCleanString(obj, KEY_MODEL),
    )

    private fun optCleanString(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) return ""
        return obj.optString(key, "").trim()
    }
}
