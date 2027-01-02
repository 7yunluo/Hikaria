// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupHonorBoard
import im.yunluo7.hikaria.model.GroupHonorCategory
import im.yunluo7.hikaria.model.GroupHonorMember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

class GroupHonorClient(
    private val httpClient: OkHttpClient = SharedGroupWebHttpClient.client,
) {
    suspend fun fetchHonorCategory(
        groupId: Long,
        cookies: String,
        category: GroupHonorCategory,
    ): Result<GroupHonorBoard> = withContext(Dispatchers.IO) {
        val url = "$HONOR_LIST_URL?gc=$groupId&type=${category.typeCode}"
        val req = Request.Builder()
            .url(url)
            .header("Cookie", cookies)
            .header("Referer", "https://qun.qq.com/interactive/qunhonor?gc=$groupId")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        val html = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = readBoundedStringOrThrow(
                    body = resp.body,
                    maxBytes = MAX_HONOR_HTML_BYTES,
                    tooLargeMessage = "群荣誉页面响应体过大",
                )
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} ${resp.message}".trim())
                }
                body
            }
        }.getOrElse { return@withContext Result.failure(it) }
        parseHonorHtml(html, category)
    }

    companion object {
        private const val MAX_HONOR_HTML_BYTES = 8L * 1024L * 1024L
        private const val HONOR_LIST_URL = "https://qun.qq.com/interactive/honorlist"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Hikaria) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36 QQ/9.0.0"

        internal fun extractInitialStateJson(html: String): String? {
            val marker = "window.__INITIAL_STATE__"
            val markerIdx = html.indexOf(marker)
            if (markerIdx < 0) return null
            val eqIdx = html.indexOf('=', markerIdx + marker.length)
            if (eqIdx < 0) return null
            val startBrace = html.indexOf('{', eqIdx + 1)
            if (startBrace < 0) return null

            var depth = 0
            var inString = false
            var escaped = false
            for (i in startBrace until html.length) {
                val ch = html[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (inString) {
                    when (ch) {
                        '\\' -> escaped = true
                        '"' -> inString = false
                    }
                    continue
                }
                when (ch) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return html.substring(startBrace, i + 1)
                        }
                    }
                }
            }
            return null
        }

        internal fun parseHonorHtml(
            html: String,
            category: GroupHonorCategory,
        ): Result<GroupHonorBoard> {
            val jsonStr = extractInitialStateJson(html)
            if (jsonStr == null) {
                val lower = html.lowercase()
                val looksLikeLogin = lower.contains("ptlogin") ||
                    lower.contains("xui.ptlogin2.qq.com") ||
                    html.contains("登录")
                return Result.failure(
                    GroupWebApiException(
                        code = -1,
                        message = if (looksLikeLogin) "登录态已失效，请确认 Bifröst 在线" else "群荣誉页面暂不可用",
                        isAuthError = looksLikeLogin,
                    ),
                )
            }
            val obj = runCatching { JSONObject(jsonStr) }.getOrElse {
                return Result.failure(IllegalStateException("群荣誉数据解析失败"))
            }
            val currentTalkative = obj.optJSONObject("currentTalkative")?.let { parseMember(it, isCurrent = true) }
            val listArray = when (category) {
                GroupHonorCategory.TALKATIVE -> obj.optJSONArray("talkativeList")
                    ?: obj.optJSONArray("actorList")
                GroupHonorCategory.PERFORMER -> obj.optJSONArray("actorList")
                    ?: obj.optJSONArray("performerList")
                GroupHonorCategory.LEGEND -> obj.optJSONArray("actorList")
                    ?: obj.optJSONArray("legendList")
                GroupHonorCategory.STRONG_NEWBIE -> obj.optJSONArray("actorList")
                    ?: obj.optJSONArray("strongnewbieList")
                GroupHonorCategory.EMOTION -> obj.optJSONArray("actorList")
                    ?: obj.optJSONArray("emotionList")
            } ?: JSONArray()

            val members = buildList(listArray.length()) {
                for (i in 0 until listArray.length()) {
                    val item = listArray.optJSONObject(i) ?: continue
                    parseMember(item, isCurrent = false)?.let(::add)
                }
            }
            return Result.success(
                GroupHonorBoard(
                    category = category,
                    currentTalkative = if (category == GroupHonorCategory.TALKATIVE) currentTalkative else null,
                    members = members,
                ),
            )
        }

        fun parseOnebotHonorJson(
            data: JSONObject,
            category: GroupHonorCategory,
        ): GroupHonorBoard {
            val currentTalkative = if (category == GroupHonorCategory.TALKATIVE) {
                data.optJSONObject("current_talkative")?.let { parseMember(it, isCurrent = true) }
            } else {
                null
            }
            val listArray = when (category) {
                GroupHonorCategory.TALKATIVE -> data.optJSONArray("talkative_list")
                GroupHonorCategory.PERFORMER -> data.optJSONArray("performer_list")
                GroupHonorCategory.LEGEND -> data.optJSONArray("legend_list")
                GroupHonorCategory.STRONG_NEWBIE -> data.optJSONArray("strong_newbie_list")
                GroupHonorCategory.EMOTION -> data.optJSONArray("emotion_list")
            } ?: JSONArray()
            val members = buildList(listArray.length()) {
                for (i in 0 until listArray.length()) {
                    val item = listArray.optJSONObject(i) ?: continue
                    parseMember(item, isCurrent = false)?.let(::add)
                }
            }
            return GroupHonorBoard(
                category = category,
                currentTalkative = currentTalkative,
                members = members,
            )
        }

        private fun parseMember(obj: JSONObject, isCurrent: Boolean): GroupHonorMember? {
            val userId = obj.optLong("uin", 0L).takeIf { it > 0L }
                ?: obj.optLong("user_id", 0L)
            if (userId <= 0L) return null
            val nickname = GroupAnnouncementClient.decodeAnnouncementText(
                obj.optString("name", "").ifBlank { obj.optString("nickname", "") },
            ).trim().ifBlank { userId.toString() }
            val avatar = GroupAlbumClient.normalizeMediaUrl(obj.optString("avatar", ""))
            val dayCount = obj.optInt("day_count", 0).takeIf { it > 0 }
                ?: obj.optInt("dayCount", 0)
            val desc = GroupAnnouncementClient.decodeAnnouncementText(
                obj.optString("desc", "").ifBlank { obj.optString("description", "") },
            ).trim().ifBlank {
                if (dayCount > 0) "连续获得 $dayCount 天" else ""
            }
            return GroupHonorMember(
                userId = userId,
                nickname = nickname,
                avatarUrl = avatar,
                description = desc,
                dayCount = dayCount,
                isCurrent = isCurrent,
            )
        }
    }
}
