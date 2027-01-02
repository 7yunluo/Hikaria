// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupAlbum
import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupAlbumPage
import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupAlbumPhoto
import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.GroupAlbumPhotoPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Locale

class GroupAlbumClient(
    private val httpClient: OkHttpClient = SharedGroupWebHttpClient.client,
) {
    suspend fun listAlbums(
        groupId: Long,
        cookies: String,
        uin: Long,
        start: Int = 0,
        num: Int = 40,
    ): Result<GroupAlbumPage> = withContext(Dispatchers.IO) {
        val resolvedUin = extractUinFromCookies(cookies, uin)
        val gtk = computeGtkFromCookies(cookies)
        val safeStart = start.coerceAtLeast(0)
        val safeNum = num.coerceIn(1, 100)
        val url = buildString {
            append(LIST_ALBUM_URL)
            append("?g_tk=").append(gtk)
            append("&qunId=").append(groupId)
            append("&qunid=").append(groupId)
            append("&uin=").append(resolvedUin)
            append("&start=").append(safeStart)
            append("&num=").append(safeNum)
            append("&getMemberRole=1&attach_info=")
            append("&format=json&inCharset=utf-8&outCharset=utf-8&platform=qzone&source=qzone&cmd=qunGetAlbumList&needUserInfo=1")
        }
        val body = executeGet(
            url = url,
            cookies = cookies,
            referer = groupAlbumReferer(groupId),
        ).getOrElse { return@withContext Result.failure(it) }
        parseAlbumListResponse(body, safeStart, safeNum)
    }

    suspend fun listPhotos(
        groupId: Long,
        albumId: String,
        cookies: String,
        uin: Long,
        start: Int = 0,
        num: Int = 60,
        attachInfo: String = "",
    ): Result<GroupAlbumPhotoPage> = withContext(Dispatchers.IO) {
        val resolvedUin = extractUinFromCookies(cookies, uin)
        val gtk = computeGtkFromCookies(cookies)
        val safeStart = start.coerceAtLeast(0)
        val safeNum = num.coerceIn(1, 100)
        val encodedAlbumId = urlEncode(albumId)
        val encodedAttach = urlEncode(attachInfo)
        val referer = groupAlbumReferer(groupId)
        val url = buildString {
            append(LIST_PHOTO_URL)
            append("?g_tk=").append(gtk)
            append("&qunId=").append(groupId)
            append("&qunid=").append(groupId)
            append("&albumId=").append(encodedAlbumId)
            append("&albumid=").append(encodedAlbumId)
            append("&uin=").append(resolvedUin)
            append("&start=").append(safeStart)
            append("&num=").append(safeNum)
            append("&attach_info=").append(encodedAttach)
            append("&format=json&inCharset=utf-8&outCharset=utf-8&platform=qzone&source=qzone&cmd=qunGetPhotoList")
        }
        val v2Result = executeGet(
            url = url,
            cookies = cookies,
            referer = referer,
        ).fold(
            onSuccess = { body -> parsePhotoListResponse(body, safeStart, safeNum) },
            onFailure = { Result.failure(it) },
        )
        val v2AuthError = (v2Result.exceptionOrNull() as? GroupWebApiException)?.isAuthError == true
        if (v2AuthError) {
            return@withContext v2Result
        }
        val v2Items = v2Result.getOrNull()?.items
        val needsInqqFallback = v2Result.isFailure ||
            (v2Items != null && safeStart == 0 && v2Items.isEmpty()) ||
            (v2Items != null && v2Items.isNotEmpty() && v2Items.all { it.previewUrl.isBlank() && it.originalUrl.isBlank() })
        if (!needsInqqFallback) {
            return@withContext v2Result
        }
        val inqqResult = fetchPhotosViaInqq(
            groupId = groupId,
            albumId = albumId,
            cookies = cookies,
            resolvedUin = resolvedUin,
            gtk = gtk,
            safeStart = safeStart,
            safeNum = safeNum,
            attachInfo = attachInfo,
        )
        val inqqItems = inqqResult.getOrNull()?.items
        if (inqqResult.isSuccess && (!inqqItems.isNullOrEmpty() || v2Result.isFailure)) {
            inqqResult
        } else if (v2Result.isFailure) {
            inqqResult
        } else {
            v2Result
        }
    }

    private fun fetchPhotosViaInqq(
        groupId: Long,
        albumId: String,
        cookies: String,
        resolvedUin: Long,
        gtk: Long,
        safeStart: Int,
        safeNum: Int,
        attachInfo: String,
    ): Result<GroupAlbumPhotoPage> {
        val encodedAlbumId = urlEncode(albumId)
        val inqqAttach = attachInfo.ifBlank { "start_count=$safeStart" }
        val encodedInqqAttach = urlEncode(inqqAttach)
        val formPayload = buildString {
            append("qunId=").append(groupId)
            append("&albumId=").append(encodedAlbumId)
            append("&uin=").append(resolvedUin)
            append("&start=").append(safeStart)
            append("&num=").append(safeNum)
            append("&getCommentCnt=0&getMemberRole=0")
            append("&hostUin=").append(resolvedUin)
            append("&getalbum=0&platform=qzone&inCharset=utf-8&outCharset=utf-8&source=qzone&cmd=qunGetPhotoList")
            append("&qunid=").append(groupId)
            append("&albumid=").append(encodedAlbumId)
            append("&attach_info=").append(encodedInqqAttach)
        }
        val reqBody = formPayload.toRequestBody(FORM_URLENCODED_MEDIA_TYPE)
        val req = Request.Builder()
            .url("$INQQ_PHOTO_URL?g_tk=$gtk")
            .header("Cookie", cookies)
            .header("Referer", groupAlbumReferer(groupId))
            .header("Origin", "https://h5.qzone.qq.com")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("X-Requested-With", "XMLHttpRequest")
            .post(reqBody)
            .build()
        val body = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val respBody = readBoundedStringOrThrow(
                    body = resp.body,
                    maxBytes = MAX_ALBUM_RESPONSE_BYTES,
                    tooLargeMessage = "群相册响应体过大",
                )
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} ${resp.message}".trim())
                }
                respBody
            }
        }.getOrElse { return Result.failure(it) }
        return parsePhotoListResponse(body, safeStart, safeNum)
    }

    suspend fun createAlbum(
        groupId: Long,
        cookies: String,
        uin: Long,
        name: String,
        description: String = "",
    ): Result<String?> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("相册名称不能为空"))
        }
        val resolvedUin = extractUinFromCookies(cookies, uin)
        val gtk = computeGtkFromCookies(cookies)
        val form = FormBody.Builder()
            .add("qunId", groupId.toString())
            .add("uin", resolvedUin.toString())
            .add("albumname", cleanName)
            .add("albumdesc", description.trim())
            .add("format", "json")
            .add("inCharset", "utf-8")
            .add("outCharset", "utf-8")
            .add("platform", "qzone")
            .add("source", "qzone")
            .build()
        val body = executePost(
            url = "$ADD_ALBUM_URL?g_tk=$gtk",
            cookies = cookies,
            referer = groupAlbumReferer(groupId),
            body = form,
        ).getOrElse { return@withContext Result.failure(it) }
        val unwrapped = unwrapJsonPayload(body)
        val obj = runCatching { JSONObject(unwrapped) }.getOrElse {
            return@withContext Result.failure(IllegalStateException("新建相册响应格式无效"))
        }
        val code = extractStatusCode(obj)
        if (code != 0) {
            val msg = resolveQzoneErrorMessage(obj, code, "新建群相册失败")
            return@withContext Result.failure(
                GroupWebApiException(code, msg, isAuthError = isQzoneAuthError(code, msg)),
            )
        }
        val dataObj = obj.optJSONObject("data")
        val albumId = dataObj?.optString("albumid", "")
            ?.ifBlank { dataObj.optString("id", "") }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        Result.success(albumId)
    }

    suspend fun deletePhoto(
        groupId: Long,
        albumId: String,
        photo: GroupAlbumPhoto,
        cookies: String,
        uin: Long,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val resolvedUin = extractUinFromCookies(cookies, uin)
        val gtk = computeGtkFromCookies(cookies)
        val form = FormBody.Builder()
            .add("qunId", groupId.toString())
            .add("uin", resolvedUin.toString())
            .add("albumId", albumId)
            .add("albumid", albumId)
            .add("lloc", photo.lloc)
            .add("sloc", photo.sloc.ifBlank { photo.lloc })
            .add("format", "json")
            .add("inCharset", "utf-8")
            .add("outCharset", "utf-8")
            .add("platform", "qzone")
            .add("source", "qzone")
            .build()
        val body = executePost(
            url = "$DEL_PHOTO_URL?g_tk=$gtk",
            cookies = cookies,
            referer = groupAlbumReferer(groupId),
            body = form,
        ).getOrElse { return@withContext Result.failure(it) }
        val unwrapped = unwrapJsonPayload(body)
        val obj = runCatching { JSONObject(unwrapped) }.getOrElse {
            return@withContext Result.failure(IllegalStateException("删除照片响应格式无效"))
        }
        val code = extractStatusCode(obj)
        if (code != 0) {
            val msg = resolveQzoneErrorMessage(obj, code, "删除群照片失败")
            return@withContext Result.failure(
                GroupWebApiException(code, msg, isAuthError = isQzoneAuthError(code, msg)),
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
            .header("Origin", "https://h5.qzone.qq.com")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val respBody = readBoundedStringOrThrow(
                    body = resp.body,
                    maxBytes = MAX_ALBUM_RESPONSE_BYTES,
                    tooLargeMessage = "群相册响应体过大",
                )
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} ${resp.message}".trim())
                }
                respBody
            }
        }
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
            .header("Referer", referer)
            .header("Origin", "https://h5.qzone.qq.com")
            .header("User-Agent", USER_AGENT)
            .post(body)
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val respBody = readBoundedStringOrThrow(
                    body = resp.body,
                    maxBytes = MAX_ALBUM_RESPONSE_BYTES,
                    tooLargeMessage = "群相册响应体过大",
                )
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} ${resp.message}".trim())
                }
                respBody
            }
        }
    }

    private data class PhotoVariantEntry(
        val key: String,
        val url: String,
        val width: Int,
        val height: Int,
        val enlargeRate: Int,
    )

    private data class ExtractedPhotoUrls(
        val previewUrl: String,
        val originalUrl: String,
        val maxWidth: Int,
        val maxHeight: Int,
    )

    companion object {
        private const val LIST_ALBUM_URL =
            "https://h5.qzone.qq.com/proxy/domain/u.photo.qzone.qq.com/cgi-bin/upp/qun_list_album_v2"
        private const val LIST_PHOTO_URL =
            "https://h5.qzone.qq.com/proxy/domain/u.photo.qzone.qq.com/cgi-bin/upp/qun_list_photo_v2"
        private const val INQQ_PHOTO_URL =
            "https://h5.qzone.qq.com/groupphoto/inqq"
        private const val ADD_ALBUM_URL =
            "https://h5.qzone.qq.com/proxy/domain/u.photo.qzone.qq.com/cgi-bin/upp/qun_add_album_v2"
        private const val DEL_PHOTO_URL =
            "https://h5.qzone.qq.com/proxy/domain/u.photo.qzone.qq.com/cgi-bin/upp/qun_del_photo_v2"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Hikaria) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36 QQ/9.0.0"

        private const val MAX_ALBUM_RESPONSE_BYTES = 8L * 1024L * 1024L
        private val JSONP_REGEX = Regex("""^[A-Za-z0-9_$.]+\s*\(([\s\S]*)\)\s*;?\s*$""")
        private val FORM_URLENCODED_MEDIA_TYPE = "application/x-www-form-urlencoded; charset=UTF-8".toMediaType()
        private val DATE_TIME_FORMAT_LOCAL = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
        private val DATE_ONLY_FORMAT_LOCAL = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

        private fun groupAlbumReferer(groupId: Long): String =
            "https://h5.qzone.qq.com/groupphoto/index?inqq=1&groupId=$groupId"

        fun computeGtkFromCookies(cookieHeader: String, fallbackBkn: Long = 0L): Long {
            val key = GroupAnnouncementClient.extractCookieValue(cookieHeader, "p_skey")
                ?.takeIf { it.isNotEmpty() }
                ?: GroupAnnouncementClient.extractCookieValue(cookieHeader, "skey")
                    ?.takeIf { it.isNotEmpty() }
            if (key != null) {
                var hash = 5381
                for (ch in key) {
                    hash += (hash shl 5) + ch.code
                }
                return (hash and 0x7fffffff).toLong()
            }
            return fallbackBkn.coerceAtLeast(0L)
        }

        fun extractUinFromCookies(cookieHeader: String, fallbackUin: Long = 0L): Long {
            val raw = GroupAnnouncementClient.extractCookieValue(cookieHeader, "uin")
                ?.takeIf { it.isNotBlank() }
                ?: GroupAnnouncementClient.extractCookieValue(cookieHeader, "p_uin")
                    ?.takeIf { it.isNotBlank() }
            if (raw != null) {
                val stripped = raw.trim().trimStart('o', 'O', '0')
                stripped.toLongOrNull()?.takeIf { it > 0L }?.let { return it }
            }
            return fallbackUin.coerceAtLeast(0L)
        }

        internal fun unwrapJsonPayload(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("{") || trimmed.startsWith("[")) {
                return trimmed
            }
            val match = JSONP_REGEX.matchEntire(trimmed)
            return match?.groupValues?.getOrNull(1)?.trim() ?: trimmed
        }

        internal fun normalizeMediaUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("{") || trimmed.startsWith("[")) return ""
            val unescaped = trimmed.replace("&amp;", "&")
            val withScheme = if (unescaped.startsWith("//")) "https:$unescaped" else unescaped
            return if (withScheme.startsWith("http://", ignoreCase = true) &&
                (withScheme.contains("qq.com", ignoreCase = true) ||
                    withScheme.contains("qpic.cn", ignoreCase = true) ||
                    withScheme.contains("gtimg.cn", ignoreCase = true))
            ) {
                "https://" + withScheme.substring(7)
            } else {
                withScheme
            }
        }

        private fun urlEncode(value: String): String =
            URLEncoder.encode(value, StandardCharsets.UTF_8.name())

        private fun extractStatusCode(obj: JSONObject): Int = when {
            obj.has("code") -> obj.optInt("code", -1)
            obj.has("ret") -> obj.optInt("ret", -1)
            obj.has("ec") -> obj.optInt("ec", -1)
            else -> -1
        }

        private fun parseTimestampSec(obj: JSONObject, vararg keys: String): Long {
            for (key in keys) {
                val raw = obj.opt(key) ?: continue
                when (raw) {
                    is Number -> {
                        val v = raw.toLong()
                        if (v > 0L) {
                            return if (v > 1_000_000_000_000L) v / 1000L else v
                        }
                    }
                    is String -> {
                        val s = raw.trim()
                        if (s.isEmpty() || s == "0") continue
                        s.toLongOrNull()?.let { v ->
                            if (v > 0L) {
                                return if (v > 1_000_000_000_000L) v / 1000L else v
                            }
                        }
                        val parsedMs = runCatching {
                            DATE_TIME_FORMAT_LOCAL.get()?.parse(s)?.time
                        }.getOrNull() ?: runCatching {
                            DATE_ONLY_FORMAT_LOCAL.get()?.parse(s)?.time
                        }.getOrNull()
                        if (parsedMs != null && parsedMs > 0L) {
                            return parsedMs / 1000L
                        }
                    }
                }
            }
            return 0L
        }

        private fun parseVariantEntry(key: String, value: Any?): PhotoVariantEntry? {
            return when (value) {
                is JSONObject -> {
                    val url = normalizeMediaUrl(
                        value.optString("url", "").ifBlank { value.optString("pre", "") },
                    )
                    if (url.isEmpty()) return null
                    PhotoVariantEntry(
                        key = key,
                        url = url,
                        width = value.optInt("width", 0).coerceAtLeast(0),
                        height = value.optInt("height", 0).coerceAtLeast(0),
                        enlargeRate = value.optInt("enlarge_rate", 0),
                    )
                }
                is String -> {
                    val url = normalizeMediaUrl(value)
                    if (url.isEmpty()) null else PhotoVariantEntry(key, url, 0, 0, 0)
                }
                else -> null
            }
        }

        private fun extractPhotoUrlsFromMap(raw: Any?): ExtractedPhotoUrls {
            val entries = when (raw) {
                is JSONObject -> buildList {
                    val keys = raw.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        parseVariantEntry(key, raw.opt(key))?.let(::add)
                    }
                }
                is JSONArray -> buildList {
                    for (i in 0 until raw.length()) {
                        parseVariantEntry(i.toString(), raw.opt(i))?.let(::add)
                    }
                }
                else -> emptyList()
            }
            if (entries.isEmpty()) {
                return ExtractedPhotoUrls("", "", 0, 0)
            }

            val areaComparator = compareBy<PhotoVariantEntry>(
                { it.width.toLong() * it.height.toLong() },
                { it.enlargeRate },
            )
            val sized = entries.filter { it.width > 0 && it.height > 0 }
            val largestSized = sized.maxWithOrNull(areaComparator)
            val originalEntry = entries.firstOrNull { it.key == "0" }
                ?: entries.firstOrNull { it.width == 0 && it.height == 0 }
                ?: largestSized
                ?: entries.first()
            val previewEntry = sized
                .filter { maxOf(it.width, it.height) >= 320 }
                .minWithOrNull(areaComparator)
                ?: largestSized
                ?: originalEntry

            return ExtractedPhotoUrls(
                previewUrl = previewEntry.url,
                originalUrl = originalEntry.url,
                maxWidth = largestSized?.width ?: 0,
                maxHeight = largestSized?.height ?: 0,
            )
        }

        private fun resolveQzoneErrorMessage(obj: JSONObject, code: Int, fallback: String): String {
            val msg = obj.optString("message", "").ifBlank { obj.optString("msg", "") }.trim()
            return msg.ifBlank {
                if (isQzoneAuthError(code, "")) "QQ 空间登录态已失效，请重试" else "$fallback（错误码 $code）"
            }
        }

        private fun isQzoneAuthError(code: Int, message: String): Boolean {
            if (code == -3000 || code == -4009 || code == 100000 || code == -1000 || code == -10000) {
                return true
            }
            val lower = message.lowercase()
            return lower.contains("login") ||
                lower.contains("skey") ||
                message.contains("登录") ||
                message.contains("权限验证失败")
        }

        internal fun parseAlbumListResponse(
            body: String,
            start: Int,
            num: Int,
        ): Result<GroupAlbumPage> {
            val unwrapped = unwrapJsonPayload(body)
            val obj = runCatching { JSONObject(unwrapped) }.getOrElse {
                return Result.failure(IllegalStateException("群相册列表返回格式无效"))
            }
            val code = extractStatusCode(obj)
            if (code != 0) {
                val msg = resolveQzoneErrorMessage(obj, code, "获取群相册失败")
                return Result.failure(
                    GroupWebApiException(code, msg, isAuthError = isQzoneAuthError(code, msg)),
                )
            }
            val data = obj.optJSONObject("data") ?: obj
            val list = data.optJSONArray("albumList")
                ?: data.optJSONArray("album")
                ?: data.optJSONArray("vAlbum")
                ?: data.optJSONArray("albumlist")
                ?: obj.optJSONArray("album")
                ?: JSONArray()
            val items = buildList(list.length()) {
                for (i in 0 until list.length()) {
                    val albumObj = list.optJSONObject(i) ?: continue
                    parseAlbumItem(albumObj)?.let(::add)
                }
            }
            val total = data.optInt("total", items.size).coerceAtLeast(items.size)
            val hasMore = data.optInt("haveMore", 0) == 1 ||
                data.optBoolean("hasMore", false) ||
                (start + items.size < total && items.isNotEmpty())
            val nextStart = if (hasMore) start + items.size else null
            return Result.success(
                GroupAlbumPage(
                    items = items,
                    total = total,
                    nextStart = nextStart,
                    hasMore = hasMore,
                ),
            )
        }

        private fun parseAlbumItem(obj: JSONObject): GroupAlbum? {
            val id = obj.optString("id", "")
                .ifBlank { obj.optString("albumid", "") }
                .ifBlank { obj.optString("albumId", "") }
                .trim()
            if (id.isEmpty()) return null
            val name = GroupAnnouncementClient.decodeAnnouncementText(
                obj.optString("name", "").ifBlank { obj.optString("title", "未命名相册") },
            ).trim().ifBlank { "未命名相册" }
            val desc = GroupAnnouncementClient.decodeAnnouncementText(
                obj.optString("desc", "").ifBlank { obj.optString("description", "") },
            ).trim()
            val photoCount = obj.optInt("picNum", -1).takeIf { it >= 0 }
                ?: obj.optInt("photocnt", -1).takeIf { it >= 0 }
                ?: obj.optInt("photo_cnt", -1).takeIf { it >= 0 }
                ?: obj.optInt("total", -1).takeIf { it >= 0 }
                ?: obj.optInt("pic_num", -1).takeIf { it >= 0 }
                ?: obj.optInt("num", 0)
            val coverObj = obj.optJSONObject("cover")
            val coverFromObj = if (coverObj != null) {
                normalizeMediaUrl(
                    coverObj.optString("url", "")
                        .ifBlank { coverObj.optString("pre", "") }
                        .ifBlank { coverObj.optString("burl", "") }
                        .ifBlank { coverObj.optString("raw", "") },
                ).ifBlank {
                    extractPhotoUrlsFromMap(coverObj.opt("photourl")).previewUrl
                }
            } else {
                ""
            }
            val coverFromString = if (coverObj == null && obj.opt("cover") is String) {
                normalizeMediaUrl(obj.optString("cover", ""))
            } else {
                ""
            }
            val coverUrl = coverFromObj
                .ifBlank { coverFromString }
                .ifBlank {
                    normalizeMediaUrl(
                        obj.optString("coverUrl", "")
                            .ifBlank { obj.optString("cover_url", "") }
                            .ifBlank { obj.optString("pre", "") }
                            .ifBlank { obj.optString("url", "") }
                            .ifBlank { obj.optString("pic", "") },
                    )
                }
                .ifBlank { extractPhotoUrlsFromMap(obj.opt("photourl")).previewUrl }
            val createTimeSec = parseTimestampSec(obj, "createTime", "createtime")
            val modifyTimeSec = parseTimestampSec(obj, "modifyTime", "modifytime", "lastuploadtime", "lastUploadTime")
            val creatorUin = obj.optLong("createuin", 0L).takeIf { it > 0L }
                ?: obj.optLong("creatorUin", 0L)
            val creatorName = GroupAnnouncementClient.decodeAnnouncementText(
                obj.optString("createnickname", "").ifBlank { obj.optString("creatorName", "") },
            ).trim()
            return GroupAlbum(
                id = id,
                name = name,
                description = desc,
                photoCount = photoCount.coerceAtLeast(0),
                coverUrl = coverUrl,
                createTimeSec = createTimeSec,
                modifyTimeSec = modifyTimeSec,
                creatorUin = creatorUin,
                creatorName = creatorName,
            )
        }

        internal fun parsePhotoListResponse(
            body: String,
            start: Int,
            num: Int,
        ): Result<GroupAlbumPhotoPage> {
            val unwrapped = unwrapJsonPayload(body)
            val obj = runCatching { JSONObject(unwrapped) }.getOrElse {
                return Result.failure(IllegalStateException("群相册照片返回格式无效"))
            }
            val code = extractStatusCode(obj)
            if (code != 0) {
                val msg = resolveQzoneErrorMessage(obj, code, "获取相册照片失败")
                return Result.failure(
                    GroupWebApiException(code, msg, isAuthError = isQzoneAuthError(code, msg)),
                )
            }
            val data = obj.optJSONObject("data") ?: obj
            val list = data.optJSONArray("photoList")
                ?: data.optJSONArray("photolist")
                ?: data.optJSONArray("photos")
                ?: data.optJSONArray("photo_list")
                ?: obj.optJSONArray("photolist")
                ?: obj.optJSONArray("photos")
                ?: JSONArray()
            val items = buildList(list.length()) {
                for (i in 0 until list.length()) {
                    val photoObj = list.optJSONObject(i) ?: continue
                    parsePhotoItem(photoObj, i)?.let(::add)
                }
            }
            val total = (data.optInt("total", -1).takeIf { it >= 0 }
                ?: data.optInt("totalInAlbum", -1).takeIf { it >= 0 }
                ?: data.optInt("total_in_album", -1).takeIf { it >= 0 }
                ?: items.size).coerceAtLeast(items.size)
            val attachInfo = data.optString("attach_info", "").trim()
            val hasMore = data.optInt("haveMore", 0) == 1 ||
                data.optBoolean("hasMore", false) ||
                data.optBoolean("has_more", false) ||
                (start + items.size < total && items.isNotEmpty())
            val nextStart = if (hasMore) start + items.size else null
            return Result.success(
                GroupAlbumPhotoPage(
                    items = items,
                    total = total,
                    nextStart = nextStart,
                    attachInfo = attachInfo,
                    hasMore = hasMore,
                ),
            )
        }

        private fun parsePhotoItem(obj: JSONObject, index: Int): GroupAlbumPhoto? {
            val lloc = obj.optString("lloc", "").trim()
            val sloc = obj.optString("sloc", "").trim()
            val fromMap = extractPhotoUrlsFromMap(obj.opt("photourl"))
            val previewUrl = fromMap.previewUrl.ifBlank {
                normalizeMediaUrl(
                    obj.optString("pre", "")
                        .ifBlank { obj.optString("smallUrl", "") }
                        .ifBlank { obj.optString("url", "") }
                        .ifBlank { obj.optString("burl", "") },
                )
            }
            val originalUrl = fromMap.originalUrl.ifBlank {
                normalizeMediaUrl(
                    obj.optString("raw", "")
                        .ifBlank { obj.optString("originUrl", "") }
                        .ifBlank { obj.optString("origin_url", "") }
                        .ifBlank { obj.optString("burl", "") }
                        .ifBlank { obj.optString("url", "") }
                        .ifBlank { previewUrl },
                )
            }
            val finalPreview = previewUrl.ifBlank { originalUrl }
            val finalOriginal = originalUrl.ifBlank { finalPreview }
            if (lloc.isEmpty() && sloc.isEmpty() && finalPreview.isEmpty()) return null

            val uploaderObj = obj.optJSONObject("uploader")
            val uploaderUin = uploaderObj?.optLong("uin", 0L)?.takeIf { it > 0L }
                ?: obj.optLong("uploadUin", 0L).takeIf { it > 0L }
                ?: obj.optLong("uin", 0L)
            val uploaderName = GroupAnnouncementClient.decodeAnnouncementText(
                uploaderObj?.optString("name", "").orEmpty()
                    .ifBlank { obj.optString("uploadNick", "") }
                    .ifBlank { obj.optString("uploadnick", "") }
                    .ifBlank { obj.optString("nick", "") },
            ).trim()

            val videoObj = obj.optJSONObject("video_info")
            val videoDataObj = obj.optJSONObject("videodata")
            val videoUrl = normalizeMediaUrl(
                videoObj?.optString("video_url", "").orEmpty()
                    .ifBlank { videoDataObj?.optString("actionurl", "").orEmpty() }
                    .ifBlank { videoDataObj?.optString("videourl", "").orEmpty() }
                    .ifBlank { videoDataObj?.optString("video_url", "").orEmpty() }
                    .ifBlank { obj.optString("videoUrl", "") }
                    .ifBlank { obj.optString("video_url", "") },
            )
            val isVideo = obj.optBoolean("isVideo", false) ||
                obj.optInt("is_video", 0) == 1 ||
                obj.optInt("phototype", 0) == 2 ||
                (videoDataObj?.optInt("videostatus", 0) ?: 0) > 0 ||
                videoUrl.isNotEmpty()

            val id = lloc.ifBlank { sloc }
                .ifBlank { obj.optString("id", "").trim() }
                .ifBlank { obj.optString("photoid", "").trim() }
                .ifBlank { "${index}_${finalOriginal.hashCode()}" }
            val width = obj.optInt("width", 0).takeIf { it > 0 } ?: fromMap.maxWidth
            val height = obj.optInt("height", 0).takeIf { it > 0 } ?: fromMap.maxHeight
            val uploadTimeSec = parseTimestampSec(obj, "uploadTime", "uploadtime", "phototime", "timestamp")
            return GroupAlbumPhoto(
                id = id,
                lloc = lloc.ifBlank { id },
                sloc = sloc,
                name = GroupAnnouncementClient.decodeAnnouncementText(obj.optString("name", "")).trim(),
                description = GroupAnnouncementClient.decodeAnnouncementText(
                    obj.optString("desc", "").ifBlank { obj.optString("description", "") },
                ).trim(),
                previewUrl = finalPreview,
                originalUrl = finalOriginal,
                width = width,
                height = height,
                uploadTimeSec = uploadTimeSec,
                uploaderUin = uploaderUin,
                uploaderName = uploaderName,
                isVideo = isVideo,
                videoUrl = videoUrl,
            )
        }
    }
}
