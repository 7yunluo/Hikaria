// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.protocol.SharedHttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Proxy
import java.util.concurrent.TimeUnit

@Immutable
data class BridgePingResult(
    val ok: Boolean,
    val latencyMs: Long,
    val message: String,
)

class BridgeHealthClient(
    private val client: OkHttpClient = defaultClient(noProxy = false),
    private val localClient: OkHttpClient = defaultClient(noProxy = true),
) {

    suspend fun ping(rawServerUrl: String): BridgePingResult = withContext(Dispatchers.IO) {
        val baseUrl = normalizeServerUrl(rawServerUrl)
            ?: return@withContext BridgePingResult(
                ok = false,
                latencyMs = 0L,
                message = if (rawServerUrl.isBlank()) "服务器地址不能为空" else "服务器地址无效",
            )
        val targetUrl = "$baseUrl/ping"
        val activeClient = if (isLocalAddress(baseUrl)) localClient else client
        val startNanos = System.nanoTime()
        runCatching {
            val request = Request.Builder()
                .url(targetUrl)
                .get()
                .build()
            activeClient.newCall(request).execute().use { response ->
                val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos).coerceAtLeast(1L)
                val body = readBoundedStringOrThrow(
                    body = response.body,
                    maxBytes = MAX_PING_RESPONSE_BYTES,
                    tooLargeMessage = "Ping 响应体过大",
                )
                if (!response.isSuccessful) {
                    BridgePingResult(
                        ok = false,
                        latencyMs = latencyMs,
                        message = "HTTP ${response.code}",
                    )
                } else if (isPongResponse(body)) {
                    BridgePingResult(
                        ok = true,
                        latencyMs = latencyMs,
                        message = "Bifröst 响应正常 (${latencyMs}ms)",
                    )
                } else {
                    BridgePingResult(
                        ok = false,
                        latencyMs = latencyMs,
                        message = "响应格式异常: ${body.take(80)}",
                    )
                }
            }
        }.getOrElse { error ->
            val latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos).coerceAtLeast(0L)
            BridgePingResult(
                ok = false,
                latencyMs = latencyMs,
                message = error.message ?: error.javaClass.simpleName,
            )
        }
    }

    /** 并发探测全部候选地址，返回每个地址的 /ping 结果。 */
    suspend fun pingAll(rawServerUrls: List<String>): Map<String, BridgePingResult> = coroutineScope {
        val targets = rawServerUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        targets
            .map { raw -> async { raw to ping(raw) } }
            .awaitAll()
            .toMap()
    }

    companion object {
        private const val MAX_PING_RESPONSE_BYTES = 256L * 1024L
        private val DATA_PONG_REGEX = Regex(""""data"\s*:\s*"pong"""")
        private val STATUS_SUCCESS_REGEX = Regex(""""status"\s*:\s*"success"""")

        fun normalizeServerUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val withScheme = when {
                trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("ws://", ignoreCase = true) -> "http://" + trimmed.substring("ws://".length)
                trimmed.startsWith("wss://", ignoreCase = true) -> "https://" + trimmed.substring("wss://".length)
                else -> "http://$trimmed"
            }
            var clean = withScheme.trimEnd('/')
            while (true) {
                clean = when {
                    clean.endsWith("/ping", ignoreCase = true) -> clean.dropLast("/ping".length).trimEnd('/')
                    clean.endsWith("/socket.io", ignoreCase = true) -> clean.dropLast("/socket.io".length).trimEnd('/')
                    else -> break
                }
            }
            val parsed = clean.takeIf { it.isNotEmpty() }?.toHttpUrlOrNull() ?: return null
            if (parsed.host.isBlank()) return null
            return clean
        }

        fun isLocalAddress(rawServerUrl: String): Boolean {
            val normalized = normalizeServerUrl(rawServerUrl) ?: return false
            val host = normalized.toHttpUrlOrNull()?.host ?: return false
            return isPrivateHost(host)
        }

        fun isLoopbackAddress(rawServerUrl: String): Boolean {
            val normalized = normalizeServerUrl(rawServerUrl) ?: return false
            val host = normalized.toHttpUrlOrNull()?.host ?: return false
            return isLoopbackHost(host)
        }

        /**
         * 判断地址是否属于局域网网段（需要 Android 17+ `ACCESS_LOCAL_NETWORK` 权限）。
         * 同设备回环地址（`127.0.0.0/8`、`localhost`、`::1`）不经局域网接口转发，豁免该权限。
         */
        fun requiresLocalNetworkPermissionAddress(rawServerUrl: String): Boolean {
            val normalized = normalizeServerUrl(rawServerUrl) ?: return false
            val host = normalized.toHttpUrlOrNull()?.host ?: return false
            return isPrivateHost(host) && !isLoopbackHost(host)
        }

        private fun isLoopbackHost(host: String): Boolean {
            val value = host.trim().lowercase().removePrefix("[").removeSuffix("]").trimEnd('.')
            if (value == "localhost" || value == "::1" || value == "0:0:0:0:0:0:0:1") {
                return true
            }
            val octets = parseIpv4FirstTwoOctets(value)
            return octets >= 0 && (octets ushr 8) == 127
        }

        private fun isPrivateHost(host: String): Boolean {
            val value = host.trim().lowercase().removePrefix("[").removeSuffix("]").trimEnd('.')
            if (value == "localhost" || value == "::1" || value == "0:0:0:0:0:0:0:1" ||
                value.endsWith(".local") || value.endsWith(".home.arpa")
            ) {
                return true
            }
            if (value == "10.0.2.2") return true
            if (value.contains(':')) {
                return value.startsWith("fc") || value.startsWith("fd") || value.startsWith("fe80")
            }
            val octets = parseIpv4FirstTwoOctets(value)
            if (octets < 0) return false
            val octet0 = octets ushr 8
            val octet1 = octets and 0xFF
            return octet0 == 10 ||
                (octet0 == 172 && octet1 in 16..31) ||
                (octet0 == 192 && octet1 == 168) ||
                (octet0 == 169 && octet1 == 254) ||
                octet0 == 127
        }

        private fun parseIpv4FirstTwoOctets(value: String): Int {
            var octet0 = 0
            var octet1 = 0
            var current = 0
            var digits = 0
            var partIndex = 0
            for (i in value.indices) {
                val ch = value[i]
                if (ch == '.') {
                    if (digits == 0 || current > 255 || partIndex >= 3) return -1
                    if (partIndex == 0) octet0 = current else if (partIndex == 1) octet1 = current
                    partIndex++
                    current = 0
                    digits = 0
                } else if (ch in '0'..'9') {
                    current = current * 10 + (ch - '0')
                    if (current > 255) return -1
                    digits++
                } else {
                    return -1
                }
            }
            if (partIndex != 3 || digits == 0 || current > 255) return -1
            return (octet0 shl 8) or octet1
        }

        fun isPongResponse(body: String): Boolean {
            if (body.isBlank()) return false
            return DATA_PONG_REGEX.containsMatchIn(body) && STATUS_SUCCESS_REGEX.containsMatchIn(body)
        }

        private val sharedDefaultClient: OkHttpClient by lazy {
            SharedHttpClients.baseClient.newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .callTimeout(8, TimeUnit.SECONDS)
                .build()
        }

        private val sharedLocalClient: OkHttpClient by lazy {
            SharedHttpClients.baseNoProxyClient.newBuilder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2500, TimeUnit.MILLISECONDS)
                .callTimeout(3500, TimeUnit.MILLISECONDS)
                .build()
        }

        private fun defaultClient(noProxy: Boolean): OkHttpClient =
            if (noProxy) sharedLocalClient else sharedDefaultClient
    }
}
