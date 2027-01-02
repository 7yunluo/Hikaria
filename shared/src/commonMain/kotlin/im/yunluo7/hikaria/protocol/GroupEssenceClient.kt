// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupEssenceMessage
import im.yunluo7.hikaria.model.GroupEssencePage
import im.yunluo7.hikaria.model.GroupEssenceSegment
import im.yunluo7.hikaria.model.GroupEssenceSegmentKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

class GroupEssenceClient(
    private val httpClient: OkHttpClient = SharedGroupWebHttpClient.client,
) {
    suspend fun listEssenceMessages(
        groupId: Long,
        cookies: String,
        bkn: Long,
        pageStart: Int = 0,
        pageLimit: Int = 20,
    ): Result<GroupEssencePage> = withContext(Dispatchers.IO) {
        val safeLimit = pageLimit.coerceIn(1, 50)
        val safeStart = pageStart.coerceAtLeast(0)
        val url = "$DIGEST_LIST_URL?bkn=$bkn&group_code=$groupId&page_start=$safeStart&page_limit=$safeLimit"
        val body = executeGet(
            url = url,
            cookies = cookies,
            referer = "https://qun.qq.com/essence/index?gc=$groupId",
        ).getOrElse { return@withContext Result.failure(it) }
        parseDigestListResponse(body, safeStart, safeLimit)
    }

    suspend fun cancelDigest(
        groupId: Long,
        cookies: String,
        bkn: Long,
        msgSeq: Long,
        msgRandom: Long,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val url = "$CANCEL_DIGEST_URL?bkn=$bkn&group_code=$groupId&msg_seq=$msgSeq&msg_random=$msgRandom"
        val body = executeGet(
            url = url,
            cookies = cookies,
            referer = "https://qun.qq.com/essence/index?gc=$groupId",
        ).getOrElse { return@withContext Result.failure(it) }
        val obj = runCatching { JSONObject(body) }.getOrElse {
            return@withContext Result.failure(IllegalStateException("取消精华响应格式无效"))
        }
        val retcode = resolveRetcode(obj)
        if (retcode != 0) {
            val msg = resolveErrorMessage(obj, retcode)
            return@withContext Result.failure(
                GroupWebApiException(retcode, msg, isAuthError = isAuthFailure(retcode, msg)),
            )
        }
        Result.success(Unit)
    }

    private fun executeGet(
        url: String,
        cookies: String,
        referer: String,
    ): Result<String> {
        val req = Request.Builder()
            .url(url)
            .header("Cookie", cookies)
            .header("Referer", referer)
            .header("Origin", "https://qun.qq.com")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val respBody = readBoundedStringOrThrow(
                    body = resp.body,
                    maxBytes = MAX_ESSENCE_RESPONSE_BYTES,
                    tooLargeMessage = "群精华响应体过大",
                )
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} ${resp.message}".trim())
                }
                respBody
            }
        }
    }

    companion object {
        private const val MAX_ESSENCE_RESPONSE_BYTES = 8L * 1024L * 1024L
        private const val DIGEST_LIST_URL = "https://qun.qq.com/cgi-bin/group_digest/digest_list"
        private const val CANCEL_DIGEST_URL = "https://qun.qq.com/cgi-bin/group_digest/cancel_digest"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Hikaria) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36 QQ/9.0.0"

        internal fun normalizeUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("http://", ignoreCase = true) &&
                (trimmed.contains("qpic.cn", ignoreCase = true) ||
                    trimmed.contains("qq.com", ignoreCase = true) ||
                    trimmed.contains("gtimg.cn", ignoreCase = true))
            ) {
                "https://" + trimmed.substring(7)
            } else {
                trimmed
            }
        }

        private fun resolveRetcode(obj: JSONObject): Int = when {
            obj.has("retcode") -> obj.optInt("retcode", -1)
            obj.has("ec") -> obj.optInt("ec", -1)
            obj.has("code") -> obj.optInt("code", -1)
            else -> -1
        }

        private fun resolveErrorMessage(obj: JSONObject, code: Int): String {
            val raw = obj.optString("retmsg", "")
                .ifBlank { obj.optString("msg", "") }
                .ifBlank { obj.optString("em", "") }
                .ifBlank { obj.optString("message", "") }
                .trim()
            return raw.ifBlank {
                when (code) {
                    1, 4, -1000, 100000 -> "登录态已失效，请确认 Bifröst 在线"
                    11 -> "群不存在"
                    else -> "获取群精华失败（错误码 $code）"
                }
            }
        }

        private fun isAuthFailure(code: Int, message: String): Boolean {
            if (code == 1 || code == 4 || code == -1 || code == -1000 || code == 100000) {
                return true
            }
            val lower = message.lowercase()
            return lower.contains("login") ||
                lower.contains("skey") ||
                lower.contains("bkn") ||
                message.contains("登录") ||
                message.contains("未登录")
        }

        internal fun parseDigestListResponse(
            body: String,
            pageStart: Int,
            pageLimit: Int,
        ): Result<GroupEssencePage> {
            val trimmed = body.trim()
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalStateException("群精华接口返回空响应"))
            }
            val obj = runCatching { JSONObject(trimmed) }.getOrElse {
                return Result.failure(IllegalStateException("群精华接口返回格式无效"))
            }
            val retcode = resolveRetcode(obj)
            if (retcode != 0) {
                val msg = resolveErrorMessage(obj, retcode)
                return Result.failure(
                    GroupWebApiException(retcode, msg, isAuthError = isAuthFailure(retcode, msg)),
                )
            }

            val data = obj.optJSONObject("data") ?: obj
            val list = data.optJSONArray("msg_list")
                ?: data.optJSONArray("digest_list")
                ?: JSONArray()
            val items = parseMessageArray(list)
            val hasExplicitEnd = data.has("is_end")
            val isEnd = if (hasExplicitEnd) {
                data.optBoolean("is_end", true) || data.optInt("is_end", 0) == 1
            } else {
                items.size < pageLimit
            }
            val hasMore = !isEnd && items.isNotEmpty()
            val nextPageStart = if (hasMore) pageStart + 1 else null
            return Result.success(
                GroupEssencePage(
                    items = items,
                    nextPageStart = nextPageStart,
                    hasMore = hasMore,
                    canManage = items.any { it.canRemove },
                ),
            )
        }

        fun parseBridgeEssenceResponse(
            messages: JSONArray,
            isEnd: Boolean,
            pageIndex: Int,
            pageSize: Int,
        ): GroupEssencePage {
            val items = parseMessageArray(messages)
            val hasMore = !isEnd && items.size >= pageSize.coerceAtLeast(1)
            return GroupEssencePage(
                items = items,
                nextPageStart = if (hasMore) pageIndex + 1 else null,
                hasMore = hasMore,
                canManage = items.any { it.canRemove },
            )
        }

        private fun parseMessageArray(array: JSONArray): List<GroupEssenceMessage> =
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    parseEssenceItem(obj, i)?.let(::add)
                }
            }

        private fun parseEssenceItem(item: JSONObject, index: Int): GroupEssenceMessage? {
            val msgSeq = item.optLong("msg_seq", 0L).takeIf { it > 0L }
                ?: item.optLong("message_seq", 0L).takeIf { it > 0L }
                ?: item.optLong("seq", 0L)
            val msgRandom = item.optLong("msg_random", 0L)
            val senderUin = item.optLong("sender_uin", 0L).takeIf { it > 0L }
                ?: item.optLong("sender_id", 0L).takeIf { it > 0L }
                ?: item.optLong("user_id", 0L)
            val senderNick = GroupAnnouncementClient.decodeAnnouncementText(
                item.optString("sender_nick", "").ifBlank { item.optString("sender_name", "") },
            ).trim()
            val senderTimeSec = item.optLong("sender_time", 0L).takeIf { it > 0L }
                ?: item.optLong("msg_time", 0L)
            val addDigestUin = item.optLong("add_digest_uin", 0L).takeIf { it > 0L }
                ?: item.optLong("operator_id", 0L).takeIf { it > 0L }
                ?: item.optLong("operator_uin", 0L)
            val addDigestNick = GroupAnnouncementClient.decodeAnnouncementText(
                item.optString("add_digest_nick", "").ifBlank { item.optString("operator_name", "") }
                    .ifBlank { item.optString("operator_nick", "") },
            ).trim()
            val addDigestTimeSec = item.optLong("add_digest_time", 0L).takeIf { it > 0L }
                ?: item.optLong("operator_time", 0L)
            val canRemove = item.optBoolean("can_be_removed", false) || item.optInt("can_be_removed", 0) == 1

            val contentArr = item.optJSONArray("msg_content")
                ?: item.optJSONArray("segments")
                ?: item.optJSONArray("content")
                ?: JSONArray()
            val segments = buildList(contentArr.length()) {
                for (j in 0 until contentArr.length()) {
                    val segObj = contentArr.optJSONObject(j) ?: continue
                    parseSegment(segObj)?.let(::add)
                }
            }

            val rawMessageId = item.optString("msg_id", "")
                .ifBlank { item.optString("message_id", "") }
                .trim()
            val id = rawMessageId.ifBlank { "${msgSeq}_${msgRandom}_${senderTimeSec}_$index" }

            return GroupEssenceMessage(
                id = id,
                msgSeq = msgSeq,
                msgRandom = msgRandom,
                senderUin = senderUin,
                senderNick = senderNick,
                senderTimeSec = senderTimeSec,
                addDigestUin = addDigestUin,
                addDigestNick = addDigestNick,
                addDigestTimeSec = addDigestTimeSec,
                segments = segments,
                canRemove = canRemove,
                rawMessageId = rawMessageId,
            )
        }

        private fun parseSegment(seg: JSONObject): GroupEssenceSegment? {
            if (seg.has("msg_type")) {
                val msgType = seg.optInt("msg_type", -1)
                return when (msgType) {
                    1 -> {
                        val text = GroupAnnouncementClient.decodeAnnouncementText(seg.optString("text", ""))
                        if (text.isEmpty()) null else GroupEssenceSegment(GroupEssenceSegmentKind.TEXT, text = text)
                    }
                    2 -> {
                        val faceIdx = seg.optInt("face_index", -1).takeIf { it >= 0 }
                        val faceText = GroupAnnouncementClient.decodeAnnouncementText(seg.optString("face_text", ""))
                        GroupEssenceSegment(
                            kind = GroupEssenceSegmentKind.FACE,
                            text = faceText,
                            faceId = faceIdx,
                        )
                    }
                    3 -> {
                        val imgUrl = normalizeUrl(
                            seg.optString("image_url", "").ifBlank { seg.optString("url", "") },
                        )
                        if (imgUrl.isBlank()) null else GroupEssenceSegment(GroupEssenceSegmentKind.IMAGE, imageUrl = imgUrl)
                    }
                    4 -> {
                        val title = GroupAnnouncementClient.decodeAnnouncementText(
                            seg.optString("share_title", "").ifBlank { seg.optString("title", "") },
                        )
                        val url = normalizeUrl(seg.optString("share_url", "").ifBlank { seg.optString("url", "") })
                        val summary = GroupAnnouncementClient.decodeAnnouncementText(
                            seg.optString("share_summary", "").ifBlank { seg.optString("summary", "") },
                        )
                        val img = normalizeUrl(
                            seg.optString("share_image", "").ifBlank { seg.optString("image_url", "") },
                        )
                        GroupEssenceSegment(
                            kind = GroupEssenceSegmentKind.SHARE,
                            title = title.ifBlank { url.ifBlank { "分享卡片" } },
                            url = url,
                            summary = summary,
                            imageUrl = img,
                        )
                    }
                    5 -> {
                        val videoUrl = normalizeUrl(
                            seg.optString("video_url", "").ifBlank { seg.optString("url", "") },
                        )
                        val coverUrl = normalizeUrl(
                            seg.optString("image_url", "").ifBlank { seg.optString("video_cover", "") },
                        )
                        val title = GroupAnnouncementClient.decodeAnnouncementText(
                            seg.optString("text", "").ifBlank { "群视频" },
                        )
                        GroupEssenceSegment(
                            kind = GroupEssenceSegmentKind.VIDEO,
                            title = title,
                            url = videoUrl,
                            imageUrl = coverUrl,
                        )
                    }
                    else -> {
                        val fallbackText = GroupAnnouncementClient.decodeAnnouncementText(seg.optString("text", ""))
                        if (fallbackText.isNotBlank()) {
                            GroupEssenceSegment(GroupEssenceSegmentKind.TEXT, text = fallbackText)
                        } else {
                            GroupEssenceSegment(GroupEssenceSegmentKind.UNKNOWN, text = "[暂不支持的消息片段]")
                        }
                    }
                }
            }

            // Milky / OneBot segment fallback
            val segType = seg.optString("type", "").trim().lowercase()
            val data = seg.optJSONObject("data") ?: seg
            return when (segType) {
                "text" -> {
                    val text = data.optString("text", "")
                    if (text.isEmpty()) null else GroupEssenceSegment(GroupEssenceSegmentKind.TEXT, text = text)
                }
                "face" -> {
                    val faceId = data.optInt("face_id", -1).takeIf { it >= 0 }
                        ?: data.optString("id", "").toIntOrNull()
                    GroupEssenceSegment(GroupEssenceSegmentKind.FACE, faceId = faceId)
                }
                "image" -> {
                    val url = normalizeUrl(
                        data.optString("temp_url", "")
                            .ifBlank { data.optString("url", "") }
                            .ifBlank { data.optString("file", "") },
                    )
                    if (url.startsWith("http", ignoreCase = true)) {
                        GroupEssenceSegment(GroupEssenceSegmentKind.IMAGE, imageUrl = url)
                    } else {
                        GroupEssenceSegment(GroupEssenceSegmentKind.TEXT, text = "[图片]")
                    }
                }
                "mention", "at" -> {
                    val name = data.optString("name", "").ifBlank { data.optString("qq", "") }
                        .ifBlank { data.optLong("user_id", 0L).takeIf { it > 0L }?.toString().orEmpty() }
                    GroupEssenceSegment(
                        GroupEssenceSegmentKind.TEXT,
                        text = if (name.isNotBlank()) "@$name " else "@某人 ",
                    )
                }
                "video" -> {
                    val url = normalizeUrl(data.optString("temp_url", "").ifBlank { data.optString("url", "") })
                    GroupEssenceSegment(GroupEssenceSegmentKind.VIDEO, title = "视频", url = url)
                }
                "file" -> {
                    val name = data.optString("file_name", "").ifBlank { data.optString("name", "群文件") }
                    GroupEssenceSegment(GroupEssenceSegmentKind.FILE, title = name)
                }
                "reply" -> GroupEssenceSegment(GroupEssenceSegmentKind.TEXT, text = "[回复消息] ")
                "json", "light_app" -> GroupEssenceSegment(GroupEssenceSegmentKind.SHARE, title = "[卡片消息]")
                else -> GroupEssenceSegment(GroupEssenceSegmentKind.UNKNOWN, text = "[$segType]")
            }
        }
    }
}
