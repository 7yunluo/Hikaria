// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

data class GuaranteeLoginInfo(
    val sig: String,
    val uin: String,
)

object LoginVerifyQrClient {
    private const val GUARANTEE_API_URL =
        "https://accounts.qq.com/safe/verify/proxy/domain/oidb.tim.qq.com/v3/oidbinterface/oidb_0xc9e_8"
    private const val FALLBACK_QQ_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36 QQ/8.9.50.10650"

    private const val MAX_GUARANTEE_RESPONSE_BYTES = 2L * 1024L * 1024L
    private val QQ_UA_TOKEN_REGEX = Regex("""\bQQ/\d""")
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val defaultClient: OkHttpClient by lazy {
        SharedHttpClients.baseClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun buildQqWebViewUserAgent(defaultUserAgent: String?, qqVersion: String = "8.9.50.10650"): String {
        val base = defaultUserAgent?.trim().orEmpty()
        if (base.isEmpty()) return FALLBACK_QQ_MOBILE_UA
        if (QQ_UA_TOKEN_REGEX.containsMatchIn(base)) return base
        return "$base QQ/$qqVersion"
    }

    fun buildDesktopMobileQqUserAgent(chromeVersion: String, qqVersion: String = "8.9.50.10650"): String {
        val normalizedChrome = chromeVersion.trim().ifEmpty { "131.0.0.0" }
        return "Mozilla/5.0 (Linux; Android 13; Pixel 7; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/$normalizedChrome Mobile Safari/537.36 QQ/$qqVersion"
    }

    fun buildDeviceInfoInjectionScript(deviceJson: String): String {
        val normalized = runCatching { JSONObject(deviceJson).toString() }.getOrNull() ?: return ""
        return """
            (function() {
                var info = $normalized;
                function applyInfo() {
                    try {
                        if (window.__INITIAL_STATE__ && typeof window.__INITIAL_STATE__ === 'object') {
                            window.__INITIAL_STATE__.deviceInfo = info;
                            return true;
                        }
                    } catch (e) {}
                    return false;
                }
                if (!applyInfo()) {
                    var attempts = 0;
                    var timer = setInterval(function() {
                        attempts++;
                        if (applyInfo() || attempts >= 60) {
                            clearInterval(timer);
                        }
                    }, 100);
                    window.addEventListener('DOMContentLoaded', applyInfo);
                    window.addEventListener('load', applyInfo);
                }
            })();
        """.trimIndent()
    }

    fun decodeGuaranteeValue(value: String): String = runCatching {
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
    }.getOrDefault(value)

    fun parseGuaranteeLoginInfo(verifyUrl: String, fallbackUin: String? = null): GuaranteeLoginInfo {
        val normalized = verifyUrl.trim().replace("&amp;", "&")
        if (normalized.isEmpty()) throw IllegalArgumentException("验证地址无效")
        val uri = runCatching { URI(normalized) }.getOrNull()
            ?: throw IllegalArgumentException("验证地址无效")
        val params = parseQueryParams(uri.rawQuery.orEmpty())
        val rawSig = params["sig"].orEmpty().ifEmpty { params["login_sig"].orEmpty() }
        val sig = decodeGuaranteeValue(rawSig).trim()
        val uin = params["uin"].orEmpty().ifBlank { fallbackUin?.trim().orEmpty() }
        if (sig.isEmpty()) throw IllegalArgumentException("验证地址缺少登录签名")
        if (uin.isEmpty()) throw IllegalArgumentException("验证地址缺少账号")
        return GuaranteeLoginInfo(sig = sig, uin = uin)
    }

    fun buildGuaranteeQrUrl(strUrl: String, uin: String): String {
        val trimmed = strUrl.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        val decoded = decodeGuaranteeValue(trimmed)
        if (decoded.startsWith("http://", ignoreCase = true) || decoded.startsWith("https://", ignoreCase = true)) {
            return decoded
        }
        val enc = { v: String -> URLEncoder.encode(v, StandardCharsets.UTF_8.name()) }
        return "https://accounts.qq.com/safe/scanresult?" +
            "_wv=3&_wwv=1" +
            "&str_url=${enc(decoded)}" +
            "&envfrom=double-check" +
            "&verify_id=undefined" +
            "&verify_scene=undefined" +
            "&uin=${enc(uin)}"
    }

    suspend fun createGuaranteeQrCode(
        verifyUrl: String,
        fallbackUin: String? = null,
        client: OkHttpClient = defaultClient,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val info = parseGuaranteeLoginInfo(verifyUrl, fallbackUin)
            val encodedUid = URLEncoder.encode(info.uin, StandardCharsets.UTF_8.name())
            val endpoint = "$GUARANTEE_API_URL?uid=$encodedUid&getqrcode=1&sdkappid=39998&actype=2"
            val payload = JSONObject().apply {
                put("str_dev_auth_token", info.sig)
                put("uint32_flag", 1)
            }.toString()
            val request = Request.Builder()
                .url(endpoint)
                .header("Qname-Service", "1104449:131072")
                .header("Qname-Space", "Production")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().use { resp ->
                val rawBody = readBoundedStringOrThrow(
                    body = resp.body,
                    maxBytes = MAX_GUARANTEE_RESPONSE_BYTES,
                    tooLargeMessage = "登录验证响应体过大",
                )
                if (!resp.isSuccessful) {
                    throw IllegalStateException("CreateGuarantee HTTP ${resp.code}")
                }
                val json = JSONObject(rawBody.ifBlank { "{}" })
                val errCodeRaw = json.opt("ErrorCode")
                val errCode = when (errCodeRaw) {
                    is Number -> errCodeRaw.toInt()
                    is String -> errCodeRaw.trim().toIntOrNull() ?: -1
                    null, JSONObject.NULL -> 0
                    else -> -1
                }
                if (errCode != 0) {
                    val errInfo = json.optString("ErrorInfo", "").trim()
                    throw IllegalStateException(errInfo.ifEmpty { "CreateGuarantee 请求失败 ($errCode)" })
                }
                val rawStrUrl = json.optString("str_url", "").trim()
                val qrUrl = buildGuaranteeQrUrl(rawStrUrl, info.uin)
                if (qrUrl.isEmpty()) {
                    throw IllegalStateException("CreateGuarantee 未返回二维码地址")
                }
                qrUrl
            }
        }
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val key = decodeGuaranteeValue(pair.substring(0, eq))
                val value = pair.substring(eq + 1)
                result[key] = value
            }
        }
        return result
    }
}
