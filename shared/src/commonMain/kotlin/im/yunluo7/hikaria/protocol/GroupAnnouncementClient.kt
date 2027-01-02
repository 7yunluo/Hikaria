// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupAnnouncement
import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupAnnouncementDraft
import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupAnnouncementImage
import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupAnnouncementPage
import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupAnnouncementSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class GroupAnnouncementApiException(
    val ec: Int,
    message: String,
) : IllegalStateException(message)

class GroupAnnouncementClient(
    private val httpClient: OkHttpClient = SharedGroupWebHttpClient.client,
) {
    suspend fun listAnnouncements(
        groupId: Long,
        cookies: String,
        bkn: Long,
        startIndex: Int = -1,
        pageSize: Int = 20,
    ): Result<GroupAnnouncementPage> = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("qid", groupId.toString())
            .add("bkn", bkn.toString())
            .add("ft", "23")
            .add("s", startIndex.toString())
            .add("n", pageSize.toString())
            .add("i", "1")
            .add("ni", "1")
            .build()
        val body = executePost(
            url = LIST_URL,
            cookies = cookies,
            referer = INDEX_REFERER,
            body = form,
        ).getOrElse { return@withContext Result.failure(it) }
        parseListResponse(body, startIndex, pageSize)
    }

    suspend fun uploadImage(
        groupId: Long,
        cookies: String,
        bkn: Long,
        fileName: String,
        bytes: ByteArray,
        width: Int,
        height: Int,
    ): Result<GroupAnnouncementImage> = withContext(Dispatchers.IO) {
        if (bytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("图片内容为空"))
        }
        if (bytes.size > MAX_IMAGE_BYTES) {
            return@withContext Result.failure(IllegalArgumentException("图片不能超过 5 MB"))
        }
        val cleanName = fileName.trim().ifBlank { "announce.jpg" }
        val mime = inferImageMimeType(cleanName)
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("pic_up", cleanName, bytes.toRequestBody(mime.toMediaType()))
            .addFormDataPart("m", "0")
            .addFormDataPart("source", "troopNotice")
            .addFormDataPart("bkn", bkn.toString())
            .addFormDataPart("qid", groupId.toString())
            .build()
        val body = executePost(
            url = UPLOAD_IMG_URL,
            cookies = cookies,
            referer = EDIT_REFERER,
            body = multipart,
        ).getOrElse { return@withContext Result.failure(it) }
        parseUploadImageResponse(body, width, height)
    }

    suspend fun saveAnnouncement(
        groupId: Long,
        cookies: String,
        bkn: Long,
        draft: GroupAnnouncementDraft,
        original: GroupAnnouncement? = null,
    ): Result<String?> = withContext(Dispatchers.IO) {
        val normalizedText = draft.text.replace("\r\n", "\n").replace("\r", "\n")
        if (normalizedText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("公告内容不能为空"))
        }
        val finalImage = when {
            draft.newImageBytes != null -> {
                uploadImage(
                    groupId = groupId,
                    cookies = cookies,
                    bkn = bkn,
                    fileName = draft.newImageName ?: "announce.jpg",
                    bytes = draft.newImageBytes,
                    width = draft.newImageWidth,
                    height = draft.newImageHeight,
                ).getOrElse { return@withContext Result.failure(it) }
            }
            !draft.removedExistingImage -> draft.existingImage
            else -> null
        }

        val endpoint = resolveSaveEndpoint(draft, original, normalizedText)
        val settingsJson = JSONObject().apply {
            put("is_show_edit_card", if (draft.settings.isShowEditCard) 1 else 0)
            put("tip_window_type", draft.settings.tipWindowType)
            put("confirm_required", if (draft.settings.confirmRequired) 1 else 0)
        }.toString()

        val formBuilder = FormBody.Builder()
            .add("qid", groupId.toString())
            .add("bkn", bkn.toString())
            .add("text", normalizedText)
            .add("pinned", if (draft.pinned) "1" else "0")
            .add("type", if (draft.isNewMemberNotice) "20" else "1")
            .add("settings", settingsJson)

        if (!draft.fid.isNullOrBlank()) {
            formBuilder.add("fid", draft.fid)
        }
        if (finalImage != null) {
            formBuilder.add("pic", finalImage.id)
            if (finalImage.width > 0) {
                formBuilder.add("imgWidth", finalImage.width.toString())
            }
            if (finalImage.height > 0) {
                formBuilder.add("imgHeight", finalImage.height.toString())
            }
        }

        val body = executePost(
            url = endpoint.url,
            cookies = cookies,
            referer = EDIT_REFERER,
            body = formBuilder.build(),
        ).getOrElse { return@withContext Result.failure(it) }

        val obj = runCatching { JSONObject(body) }.getOrElse {
            return@withContext Result.failure(IllegalStateException("群公告接口返回格式无效"))
        }
        val ec = obj.optInt("ec", -1)
        if (ec != 0) {
            val em = obj.optString("em", "")
            return@withContext Result.failure(GroupAnnouncementApiException(ec, mapErrorCode(ec, em)))
        }
        val newFid = obj.optString("new_fid", "").trim().ifBlank { draft.fid }
        Result.success(newFid)
    }

    suspend fun setPinned(
        groupId: Long,
        cookies: String,
        bkn: Long,
        fid: String,
        pinned: Boolean,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val settingsJson = JSONObject().apply {
            put("set_top", if (pinned) 1 else 0)
        }.toString()
        val form = FormBody.Builder()
            .add("qid", groupId.toString())
            .add("bkn", bkn.toString())
            .add("fid", fid)
            .add("settings", settingsJson)
            .build()
        val body = executePost(
            url = SaveEndpoint.ANNOUNCE_SET.url,
            cookies = cookies,
            referer = INDEX_REFERER,
            body = form,
        ).getOrElse { return@withContext Result.failure(it) }
        parseSimpleEcResponse(body)
    }

    suspend fun deleteAnnouncement(
        groupId: Long,
        cookies: String,
        bkn: Long,
        fid: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("qid", groupId.toString())
            .add("bkn", bkn.toString())
            .add("fid", fid)
            .build()
        val body = executePost(
            url = DEL_FEED_URL,
            cookies = cookies,
            referer = INDEX_REFERER,
            body = form,
        ).getOrElse { return@withContext Result.failure(it) }
        parseSimpleEcResponse(body)
    }

    suspend fun confirmRead(
        groupId: Long,
        cookies: String,
        bkn: Long,
        fid: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("gc", groupId.toString())
            .add("bkn", bkn.toString())
            .add("feed_id", fid)
            .build()
        val body = executePost(
            url = SET_READ_URL,
            cookies = cookies,
            referer = DETAIL_REFERER,
            body = form,
        ).getOrElse { return@withContext Result.failure(it) }
        val obj = runCatching { JSONObject(body) }.getOrElse {
            return@withContext Result.failure(IllegalStateException("确认公告响应格式无效"))
        }
        when {
            obj.has("retcode") -> {
                val retcode = obj.optInt("retcode", -1)
                when (retcode) {
                    0 -> Result.success(Unit)
                    20111 -> Result.failure(GroupAnnouncementApiException(14, "公告已删除"))
                    else -> {
                        val msg = obj.optString("msg", "").ifBlank { mapErrorCode(retcode, obj.optString("em", "")) }
                        Result.failure(GroupAnnouncementApiException(retcode, msg))
                    }
                }
            }
            obj.has("ec") -> {
                val ec = obj.optInt("ec", -1)
                if (ec == 0) Result.success(Unit)
                else Result.failure(GroupAnnouncementApiException(ec, mapErrorCode(ec, obj.optString("em", ""))))
            }
            else -> Result.failure(IllegalStateException("确认公告响应格式无效"))
        }
    }

    private fun parseSimpleEcResponse(body: String): Result<Unit> {
        val obj = runCatching { JSONObject(body) }.getOrElse {
            return Result.failure(IllegalStateException("群公告接口返回格式无效"))
        }
        val ec = obj.optInt("ec", -1)
        if (ec != 0) {
            return Result.failure(GroupAnnouncementApiException(ec, mapErrorCode(ec, obj.optString("em", ""))))
        }
        return Result.success(Unit)
    }

    private fun executePost(
        url: String,
        cookies: String,
        referer: String,
        body: okhttp3.RequestBody,
    ): Result<String> {
        val req = Request.Builder()
            .url(url)
            .header("Cookie", cookies)
            .header("Origin", ORIGIN)
            .header("Referer", referer)
            .header("User-Agent", USER_AGENT)
            .post(body)
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val respBody = readBoundedStringOrThrow(
                    body = resp.body,
                    maxBytes = MAX_ANNOUNCEMENT_RESPONSE_BYTES,
                    tooLargeMessage = "群公告响应体过大",
                )
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} ${resp.message}".trim())
                }
                respBody
            }
        }
    }

    enum class SaveEndpoint(val url: String) {
        ADD_QUN_NOTICE("https://web.qun.qq.com/cgi-bin/announce/add_qun_notice"),
        ADD_QUN_INSTRUCTION("https://web.qun.qq.com/cgi-bin/announce/add_qun_instruction"),
        ANNOUNCE_SET("https://web.qun.qq.com/cgi-bin/announce/announce_set"),
    }

    companion object {
        const val MAX_IMAGE_BYTES = 5 * 1024 * 1024

        private const val ORIGIN = "https://web.qun.qq.com"
        private const val INDEX_REFERER = "https://web.qun.qq.com/mannounce/index.html"
        private const val EDIT_REFERER = "https://web.qun.qq.com/mannounce/edit.html"
        private const val DETAIL_REFERER = "https://web.qun.qq.com/mannounce/detail.html"
        private const val LIST_URL = "https://web.qun.qq.com/cgi-bin/announce/list_announce"
        private const val UPLOAD_IMG_URL = "https://web.qun.qq.com/cgi-bin/announce/upload_img"
        private const val DEL_FEED_URL = "https://web.qun.qq.com/cgi-bin/announce/del_feed"
        private const val SET_READ_URL = "https://qun.qq.com/cgi-bin/qunapp/announce_setread"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Hikaria) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36 QQ/9.0.0"

        private const val MAX_ANNOUNCEMENT_RESPONSE_BYTES = 4L * 1024L * 1024L
        private val BR_TAG_REGEX = Regex("(?i)<br\\s*/?>")
        private val HTML_ENTITY_REGEX = Regex("&(#x[0-9a-fA-F]+|#\\d+|nbsp|quot|apos|lt|gt|amp);")
        private val NBSP_RUN_REGEX = Regex("(&nbsp;)+")

        internal fun extractCookieValue(cookieHeader: String, name: String): String? {
            if (cookieHeader.isBlank() || name.isBlank()) return null
            var caseInsensitiveMatch: String? = null
            for (part in cookieHeader.split(';')) {
                val trimmed = part.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx <= 0) continue
                val key = trimmed.substring(0, eqIdx).trim()
                val value = trimmed.substring(eqIdx + 1).trim()
                if (key == name) return value
                if (caseInsensitiveMatch == null && key.equals(name, ignoreCase = true)) {
                    caseInsensitiveMatch = value
                }
            }
            return caseInsensitiveMatch
        }

        fun computeBknFromCookies(cookieHeader: String, fallbackBkn: Long = 0L): Long {
            val key = extractCookieValue(cookieHeader, "skey")?.takeIf { it.isNotEmpty() }
                ?: extractCookieValue(cookieHeader, "p_skey")?.take(10)?.takeIf { it.isNotEmpty() }
            if (key != null) {
                var hash = 5381
                for (ch in key) {
                    hash += (hash shl 5) + ch.code
                }
                return (hash and 0x7fffffff).toLong()
            }
            return fallbackBkn.coerceAtLeast(0L)
        }

        internal fun decodeAnnouncementText(raw: String): String {
            if (raw.isEmpty()) return ""
            var hasCr = false
            var hasLt = false
            var hasAmp = false
            for (i in 0 until raw.length) {
                when (raw[i]) {
                    '\r' -> hasCr = true
                    '<' -> hasLt = true
                    '&' -> hasAmp = true
                }
            }
            if (!hasCr && !hasLt && !hasAmp) return raw

            var current = raw
            if (hasCr) {
                current = current.replace("\r\n", "\n").replace("\r", "\n")
            }
            if (hasLt) {
                current = current.replace(BR_TAG_REGEX, "\n")
            }
            if (hasAmp) {
                current = HTML_ENTITY_REGEX.replace(current) { match ->
                    val token = match.groupValues[1]
                    when {
                        token == "nbsp" -> " "
                        token == "quot" -> "\""
                        token == "apos" -> "'"
                        token == "lt" -> "<"
                        token == "gt" -> ">"
                        token == "amp" -> "&"
                        token.startsWith("#x", ignoreCase = true) -> {
                            val code = token.substring(2).toIntOrNull(16)
                            when (code) {
                                10 -> "\n"
                                13 -> ""
                                null -> match.value
                                else -> runCatching { String(Character.toChars(code)) }.getOrDefault(match.value)
                            }
                        }
                        token.startsWith("#") -> {
                            val code = token.substring(1).toIntOrNull(10)
                            when (code) {
                                10 -> "\n"
                                13 -> ""
                                null -> match.value
                                else -> runCatching { String(Character.toChars(code)) }.getOrDefault(match.value)
                            }
                        }
                        else -> match.value
                    }
                }
                if ('\r' in current) {
                    current = current.replace("\r\n", "\n").replace("\r", "\n")
                }
            }
            return current
        }

        internal fun mapErrorCode(ec: Int, em: String? = null): String = when (ec) {
            1 -> "登录态已失效，请重新打开或检查 Bifröst 登录状态"
            2 -> "QQ 服务繁忙，请稍后重试"
            3 -> "参数错误"
            4 -> "鉴权校验失败（bkn 错误）"
            5 -> "异常公告"
            9 -> "公告文本过长"
            11 -> "群不存在"
            14 -> "公告不存在或已被删除"
            21 -> "图片过大（上限 5 MB）"
            35 -> "没有权限（仅群主或管理员可操作群公告）"
            36 -> "操作过于频繁，请稍后再试"
            50 -> "公告内容或链接触发安全限制"
            83 -> "已超过置顶公告条数限制"
            else -> {
                val cleaned = em?.replace(NBSP_RUN_REGEX, " ")?.trim().orEmpty()
                if (cleaned.isNotBlank()) cleaned else "操作失败（错误码 $ec）"
            }
        }

        internal fun resolveSaveEndpoint(
            draft: GroupAnnouncementDraft,
            original: GroupAnnouncement?,
            normalizedText: String,
        ): SaveEndpoint {
            if (original == null || draft.fid.isNullOrBlank()) {
                return if (draft.isNewMemberNotice) SaveEndpoint.ADD_QUN_INSTRUCTION else SaveEndpoint.ADD_QUN_NOTICE
            }
            val needNewNotice = normalizedText != original.text ||
                draft.newImageBytes != null ||
                draft.removedExistingImage ||
                draft.isNewMemberNotice != original.isNewMemberNotice ||
                draft.settings.confirmRequired != original.settings.confirmRequired
            return if (needNewNotice) {
                if (draft.isNewMemberNotice) SaveEndpoint.ADD_QUN_INSTRUCTION else SaveEndpoint.ADD_QUN_NOTICE
            } else {
                SaveEndpoint.ANNOUNCE_SET
            }
        }

        internal fun parseListResponse(
            body: String,
            startIndex: Int,
            pageSize: Int,
        ): Result<GroupAnnouncementPage> {
            val obj = runCatching { JSONObject(body) }.getOrElse {
                return Result.failure(IllegalStateException("群公告列表返回格式无效"))
            }
            val ec = obj.optInt("ec", -1)
            if (ec != 0) {
                return Result.failure(GroupAnnouncementApiException(ec, mapErrorCode(ec, obj.optString("em", ""))))
            }

            val role = obj.optInt("role", 1)
            val canEdit = role > 1

            val uiObj = obj.optJSONObject("ui")
            val uiNames = HashMap<String, String>()
            if (uiObj != null) {
                val keys = uiObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val nick = uiObj.optJSONObject(key)?.optString("n", "")?.let(::decodeAnnouncementText)?.trim().orEmpty()
                    if (nick.isNotEmpty()) {
                        uiNames[key] = nick
                    }
                }
            }

            val byFid = LinkedHashMap<String, GroupAnnouncement>()

            fun parseArray(arr: JSONArray?, fromInst: Boolean) {
                if (arr == null) return
                for (i in 0 until arr.length()) {
                    val itemObj = arr.optJSONObject(i) ?: continue
                    val parsed = parseFeedItem(itemObj, uiNames, fromInst) ?: continue
                    if (!byFid.containsKey(parsed.fid)) {
                        byFid[parsed.fid] = parsed
                    }
                }
            }

            if (startIndex < 0) {
                parseArray(obj.optJSONArray("inst"), fromInst = true)
            }
            val feedsArr = obj.optJSONArray("feeds")
            val feedsCount = feedsArr?.length() ?: 0
            parseArray(feedsArr, fromInst = false)

            val sorted = byFid.values.sortedWith(
                compareByDescending<GroupAnnouncement> { it.pinned }
                    .thenByDescending { it.publishTimeSec },
            )
            val sta = obj.optInt("sta", 0)
            val rawNextIndex = obj.optInt("next_index", -1)
            val hasMore = sta == 0 && feedsCount > 0 && rawNextIndex > 0 && rawNextIndex != startIndex
            return Result.success(
                GroupAnnouncementPage(
                    items = sorted,
                    nextIndex = if (hasMore) rawNextIndex else null,
                    hasMore = hasMore,
                    canEdit = canEdit,
                    role = role,
                ),
            )
        }

        private fun parseFeedItem(
            item: JSONObject,
            uiNames: Map<String, String>,
            fromInst: Boolean,
        ): GroupAnnouncement? {
            val fid = item.optString("fid", "").trim()
            if (fid.isEmpty()) return null
            val senderUin = item.optLong("u", 0L)
            val senderName = uiNames[senderUin.toString()].orEmpty()
            val pubt = item.optLong("pubt", 0L)
            val type = item.optInt("type", 1)
            val isNewMemberNotice = type == 20 || fromInst
            val pinned = item.optInt("pinned", 0) == 1
            val readCount = if (item.has("read_num")) item.optInt("read_num", 0) else item.optInt("vn", 0)
            val isRead = item.optInt("is_read", 0) == 1

            val msgObj = item.optJSONObject("msg")
            val rawText = msgObj?.optString("text_face", "").orEmpty()
                .ifBlank { msgObj?.optString("text", "").orEmpty() }
            val text = decodeAnnouncementText(rawText)

            val picsArr = msgObj?.optJSONArray("pics")
            val images = if (picsArr != null) {
                buildList(picsArr.length()) {
                    for (j in 0 until picsArr.length()) {
                        val picObj = picsArr.optJSONObject(j) ?: continue
                        val picId = picObj.optString("id", "").trim()
                        if (picId.isNotEmpty()) {
                            add(
                                GroupAnnouncementImage(
                                    id = picId,
                                    width = picObj.optInt("w", 0),
                                    height = picObj.optInt("h", 0),
                                ),
                            )
                        }
                    }
                }
            } else {
                emptyList()
            }

            val settingsObj = item.optJSONObject("settings")
            val settings = GroupAnnouncementSettings(
                isShowEditCard = settingsObj?.optInt("is_show_edit_card", 0) == 1,
                tipWindowType = settingsObj?.optInt("tip_window_type", 1) ?: 1,
                confirmRequired = (settingsObj?.optInt("confirm_required", 0) ?: 0) > 0,
            )

            return GroupAnnouncement(
                fid = fid,
                senderUin = senderUin,
                senderName = senderName,
                publishTimeSec = pubt,
                text = text,
                images = images,
                pinned = pinned,
                isNewMemberNotice = isNewMemberNotice,
                type = type,
                readCount = readCount,
                isRead = isRead,
                settings = settings,
            )
        }

        internal fun parseUploadImageResponse(
            body: String,
            width: Int,
            height: Int,
        ): Result<GroupAnnouncementImage> {
            val obj = runCatching { JSONObject(body) }.getOrElse {
                return Result.failure(IllegalStateException("图片上传响应格式无效"))
            }
            val ec = obj.optInt("ec", -1)
            if (ec != 0) {
                return Result.failure(GroupAnnouncementApiException(ec, mapErrorCode(ec, obj.optString("em", ""))))
            }
            val rawId = obj.optString("id", "").trim()
            val unescaped = rawId.replace("&quot;", "\"")
            val picId = if (unescaped.startsWith("{")) {
                runCatching { JSONObject(unescaped).optString("id", "").trim() }.getOrDefault("")
            } else {
                unescaped
            }
            if (picId.isBlank()) {
                return Result.failure(IllegalStateException("图片上传成功但未返回图片 ID"))
            }
            return Result.success(GroupAnnouncementImage(id = picId, width = width, height = height))
        }

        private fun inferImageMimeType(fileName: String): String {
            val lower = fileName.lowercase()
            return when {
                lower.endsWith(".png") -> "image/png"
                lower.endsWith(".webp") -> "image/webp"
                lower.endsWith(".gif") -> "image/gif"
                else -> "image/jpeg"
            }
        }
    }
}
