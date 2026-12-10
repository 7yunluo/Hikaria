// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import org.json.JSONArray

/** 候选 Bridge 地址的挑选顺序与持久化编解码。 */
object BridgeEndpointPolicy {

    const val MAX_ENDPOINTS = 8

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
            val out = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val url = arr.optString(i, "").trim()
                if (url.isNotEmpty() && url !in out) out.add(url)
            }
            out
        }.getOrDefault(emptyList())
    }
}
