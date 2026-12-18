// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray

enum class BridgeEndpointStatus {
    GOOD,
    MODERATE,
    SLOW,
    UNREACHABLE,
    PROBING,
    UNKNOWN,
}

@Immutable
data class BridgeEndpointLatencyBadge(
    val status: BridgeEndpointStatus,
    val label: String,
)

@Immutable
data class BridgeEndpointMutation(
    val serverUrls: List<String>,
    val pinnedServerUrl: String,
    val normalizedTarget: String = "",
)

/** 候选 Bridge 地址的校验、增删改、挑选顺序与持久化编解码。 */
object BridgeEndpointPolicy {

    const val MAX_ENDPOINTS = 8
    private const val GOOD_LATENCY_MAX_MS = 99L
    private const val MODERATE_LATENCY_MAX_MS = 299L

    fun normalizeUrl(raw: String): String? = BridgeHealthClient.normalizeServerUrl(raw)

    /** 校验并规范化新增或编辑中的单个 Bridge 地址。 */
    fun validateCandidateUrl(
        raw: String,
        existingUrls: List<String>,
        editingUrl: String? = null,
    ): Result<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("请输入 Bridge 服务器地址"))
        }
        val normalized = normalizeUrl(trimmed)
            ?: return Result.failure(IllegalArgumentException("服务器地址格式无效，请输入有效的 http/https 地址"))
        val editingNorm = editingUrl?.let { normalizeUrl(it) ?: it.trim() }
        val existingNorms = existingUrls.map { normalizeUrl(it) ?: it.trim() }
        val isDuplicate = existingNorms.any { existing ->
            existing == normalized && existing != editingNorm
        }
        if (isDuplicate) {
            return Result.failure(IllegalArgumentException("该地址已在列表中"))
        }
        if (editingUrl == null && existingUrls.size >= MAX_ENDPOINTS) {
            return Result.failure(IllegalArgumentException("最多支持配置 $MAX_ENDPOINTS 个连接地址"))
        }
        return Result.success(normalized)
    }

    fun addEndpoint(
        existingUrls: List<String>,
        pinned: String,
        rawNewUrl: String,
    ): Result<BridgeEndpointMutation> {
        val validated = validateCandidateUrl(rawNewUrl, existingUrls, editingUrl = null)
            .getOrElse { return Result.failure(it) }
        val cleanExisting = existingUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val nextUrls = (cleanExisting + validated).distinct().take(MAX_ENDPOINTS)
        val cleanPinned = pinned.trim().takeIf { it in nextUrls }.orEmpty()
        return Result.success(
            BridgeEndpointMutation(
                serverUrls = nextUrls,
                pinnedServerUrl = cleanPinned,
                normalizedTarget = validated,
            ),
        )
    }

    fun replaceEndpoint(
        existingUrls: List<String>,
        pinned: String,
        oldUrl: String,
        rawNewUrl: String,
    ): Result<BridgeEndpointMutation> {
        val cleanOld = oldUrl.trim()
        val cleanExisting = existingUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val idx = cleanExisting.indexOf(cleanOld)
        if (idx < 0) {
            return Result.failure(IllegalArgumentException("未找到待修改的地址"))
        }
        val validated = validateCandidateUrl(rawNewUrl, cleanExisting, editingUrl = cleanOld)
            .getOrElse { return Result.failure(it) }
        val nextUrls = cleanExisting.toMutableList().apply { set(idx, validated) }.distinct()
        val nextPinned = when {
            pinned.trim() == cleanOld -> validated
            pinned.trim() in nextUrls -> pinned.trim()
            else -> ""
        }
        return Result.success(
            BridgeEndpointMutation(
                serverUrls = nextUrls,
                pinnedServerUrl = nextPinned,
                normalizedTarget = validated,
            ),
        )
    }

    fun removeEndpoint(
        existingUrls: List<String>,
        pinned: String,
        targetUrl: String,
    ): BridgeEndpointMutation? {
        val cleanTarget = targetUrl.trim()
        val cleanExisting = existingUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanExisting.size <= 1 || cleanTarget !in cleanExisting) return null
        val nextUrls = cleanExisting.filter { it != cleanTarget }
        val nextPinned = pinned.trim().takeIf { it != cleanTarget && it in nextUrls }.orEmpty()
        return BridgeEndpointMutation(
            serverUrls = nextUrls,
            pinnedServerUrl = nextPinned,
            normalizedTarget = cleanTarget,
        )
    }

    fun describeLatency(
        url: String,
        latencies: Map<String, Long>,
        unreachable: Set<String>,
        isProbing: Boolean,
    ): BridgeEndpointLatencyBadge {
        val clean = url.trim()
        val normalized = normalizeUrl(clean)
        val latency = latencies[clean] ?: normalized?.let { latencies[it] }
        if (latency != null) {
            val status = when {
                latency <= GOOD_LATENCY_MAX_MS -> BridgeEndpointStatus.GOOD
                latency <= MODERATE_LATENCY_MAX_MS -> BridgeEndpointStatus.MODERATE
                else -> BridgeEndpointStatus.SLOW
            }
            return BridgeEndpointLatencyBadge(status = status, label = "${latency}ms")
        }
        if (clean in unreachable || (normalized != null && normalized in unreachable)) {
            return BridgeEndpointLatencyBadge(status = BridgeEndpointStatus.UNREACHABLE, label = "不可达")
        }
        if (isProbing) {
            return BridgeEndpointLatencyBadge(status = BridgeEndpointStatus.PROBING, label = "测速中…")
        }
        return BridgeEndpointLatencyBadge(status = BridgeEndpointStatus.UNKNOWN, label = "未测速")
    }

    /** 手动指定的地址排最前，其余按延迟升序，不可达的排最后。 */
    fun order(
        endpoints: List<String>,
        latencies: Map<String, Long>,
        unreachable: Set<String>,
        pinned: String? = null,
    ): List<String> {
        val indexed = endpoints.mapIndexed { index, url -> url.trim() to index }
            .filter { it.first.isNotEmpty() }
            .distinctBy { it.first }
        val pinnedUrl = pinned?.trim()?.takeIf { target -> indexed.any { it.first == target } }
        val rest = indexed
            .filter { it.first != pinnedUrl }
            .sortedWith(
                compareBy<Pair<String, Int>> { (url, _) ->
                    when {
                        latencies.containsKey(url) -> 0
                        url in unreachable -> 2
                        else -> 1
                    }
                }
                    .thenBy { (url, _) -> latencies[url] ?: Long.MAX_VALUE }
                    .thenBy { (_, index) -> index },
            )
            .map { it.first }
        return if (pinnedUrl != null) listOf(pinnedUrl) + rest else rest
    }

    fun encodeUrls(urls: List<String>): String {
        val arr = JSONArray()
        urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { arr.put(it) }
        return arr.toString()
    }

    /** 解析地址列表；缺失或损坏时返回空列表，由调用方回退到主地址。 */
    fun decodeUrls(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val len = arr.length()
            val out = ArrayList<String>(len)
            val seen = HashSet<String>(len * 2)
            for (i in 0 until len) {
                val url = arr.optString(i, "").trim()
                if (url.isNotEmpty() && seen.add(url)) out.add(url)
            }
            out
        }.getOrDefault(emptyList())
    }
}
