// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.BoundedLruCache
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.estimateStringBytes
import okhttp3.ResponseBody
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URI
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.Locale

class BoundedReadLimitException(message: String) : IllegalStateException(message)

private val SHA256_THREAD_LOCAL: ThreadLocal<MessageDigest> = ThreadLocal.withInitial {
    MessageDigest.getInstance("SHA-256")
}

private const val SHARED_HEX_CHARS = "0123456789abcdef"

private const val BOUNDED_READ_CHUNK_SIZE = 64 * 1024

/**
 * Reads all bytes from [input] up to [maxBytes], throwing [BoundedReadLimitException] if exceeded.
 *
 * - When [expectedBytes] is within `1..maxBytes`, allocates an exact-sized target buffer for 1×
 *   peak heap usage (seamlessly falling back to chunked accumulation if the stream exceeds the hint).
 * - Otherwise accumulates fixed 64 KB chunks and copies once into an exact-sized output array,
 *   avoiding `ByteArrayOutputStream`'s 2× doubling humongous allocations on large payloads.
 */
@JvmOverloads
fun readBoundedBytesOrThrow(
    input: InputStream,
    maxBytes: Long,
    tooLargeMessage: String,
    expectedBytes: Long = -1L,
): ByteArray {
    val safeMax = maxBytes.coerceAtLeast(0L)
    if (safeMax == 0L) {
        val probe = ByteArray(1)
        val read = input.read(probe)
        if (read > 0) throw BoundedReadLimitException(tooLargeMessage)
        return ByteArray(0)
    }

    // Fast 1× path when exact stream size is known and within safeMax.
    if (expectedBytes in 1L..minOf(safeMax, Int.MAX_VALUE.toLong())) {
        val hintSize = expectedBytes.toInt()
        val exactBuf = ByteArray(hintSize)
        var filled = 0
        while (filled < hintSize) {
            val read = input.read(exactBuf, filled, hintSize - filled)
            if (read < 0) {
                return if (filled == hintSize) exactBuf else exactBuf.copyOf(filled)
            }
            if (read == 0) continue
            filled += read
        }
        // Check whether stream actually ended at expectedBytes.
        val extraProbe = ByteArray(minOf(BOUNDED_READ_CHUNK_SIZE.toLong(), safeMax - filled + 1L).toInt().coerceAtLeast(1))
        val extraRead = input.read(extraProbe)
        if (extraRead < 0) return exactBuf
        var total = filled.toLong() + extraRead.toLong()
        if (total > safeMax) throw BoundedReadLimitException(tooLargeMessage)
        val chunks = ArrayList<ByteArray>(4)
        chunks.add(exactBuf)
        var currentChunk = extraProbe
        var currentChunkFilled = extraRead
        if (currentChunkFilled == currentChunk.size) {
            chunks.add(currentChunk)
            currentChunk = ByteArray(BOUNDED_READ_CHUNK_SIZE)
            currentChunkFilled = 0
        }
        return finishChunkedBoundedRead(input, safeMax, tooLargeMessage, chunks, currentChunk, currentChunkFilled, total)
    }

    val firstChunkSize = minOf(safeMax, BOUNDED_READ_CHUNK_SIZE.toLong()).toInt().coerceAtLeast(256)
    val chunks = ArrayList<ByteArray>(4)
    val currentChunk = ByteArray(firstChunkSize)
    return finishChunkedBoundedRead(input, safeMax, tooLargeMessage, chunks, currentChunk, 0, 0L)
}

private fun finishChunkedBoundedRead(
    input: InputStream,
    maxBytes: Long,
    tooLargeMessage: String,
    chunks: ArrayList<ByteArray>,
    initialChunk: ByteArray,
    initialFilled: Int,
    initialTotal: Long,
): ByteArray {
    var currentChunk = initialChunk
    var currentFilled = initialFilled
    var total = initialTotal

    while (true) {
        val space = currentChunk.size - currentFilled
        val read = input.read(currentChunk, currentFilled, space)
        if (read < 0) break
        if (read == 0) continue
        total += read
        if (total > maxBytes) throw BoundedReadLimitException(tooLargeMessage)
        currentFilled += read
        if (currentFilled == currentChunk.size) {
            chunks.add(currentChunk)
            val remainingAllowed = maxBytes - total
            val nextSize = if (remainingAllowed <= 0L) {
                1 // Probe 1 extra byte to detect overflow without over-allocating.
            } else {
                minOf(remainingAllowed, BOUNDED_READ_CHUNK_SIZE.toLong()).toInt().coerceAtLeast(1)
            }
            currentChunk = ByteArray(nextSize)
            currentFilled = 0
        }
    }

    if (total == 0L) return ByteArray(0)
    if (chunks.isEmpty()) {
        return if (currentFilled == currentChunk.size) currentChunk else currentChunk.copyOf(currentFilled)
    }
    if (chunks.size == 1 && currentFilled == 0) {
        return chunks[0]
    }
    val out = ByteArray(total.toInt())
    var offset = 0
    for (i in chunks.indices) {
        val block = chunks[i]
        System.arraycopy(block, 0, out, offset, block.size)
        offset += block.size
        chunks[i] = EMPTY_BYTE_ARRAY
    }
    if (currentFilled > 0) {
        System.arraycopy(currentChunk, 0, out, offset, currentFilled)
    }
    return out
}

private val EMPTY_BYTE_ARRAY = ByteArray(0)

/**
 * Reads an OkHttp [ResponseBody] as text with a strict [maxBytes] cap, throwing
 * [BoundedReadLimitException] if either the declared `Content-Length` or streamed bytes exceed
 * [maxBytes]. Respects BOMs and the response `Content-Type` charset identically to
 * `ResponseBody.string()`.
 */
@JvmOverloads
fun readBoundedStringOrThrow(
    body: ResponseBody?,
    maxBytes: Long,
    tooLargeMessage: String = "响应体超过大小限制",
    defaultCharset: Charset = Charsets.UTF_8,
): String {
    if (body == null) return ""
    val safeMax = maxBytes.coerceAtLeast(0L)
    val declaredLen = body.contentLength()
    if (declaredLen > safeMax) {
        runCatching { body.close() }
        throw BoundedReadLimitException(tooLargeMessage)
    }
    val bytes = body.byteStream().use { stream ->
        readBoundedBytesOrThrow(
            input = stream,
            maxBytes = safeMax,
            tooLargeMessage = tooLargeMessage,
            expectedBytes = declaredLen,
        )
    }
    if (bytes.isEmpty()) return ""
    val fallbackCharset = body.contentType()?.charset(defaultCharset) ?: defaultCharset
    return decodeStringRespectingBom(bytes, fallbackCharset)
}

private fun decodeStringRespectingBom(bytes: ByteArray, fallbackCharset: Charset): String {
    val len = bytes.size
    if (len >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()
    ) {
        return String(bytes, 3, len - 3, Charsets.UTF_8)
    }
    if (len >= 4) {
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        if (b0 == 0x00 && b1 == 0x00 && b2 == 0xFE && b3 == 0xFF) {
            return String(bytes, 4, len - 4, Charsets.UTF_32BE)
        }
        if (b0 == 0xFF && b1 == 0xFE && b2 == 0x00 && b3 == 0x00) {
            return String(bytes, 4, len - 4, Charsets.UTF_32LE)
        }
    }
    if (len >= 2) {
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        if (b0 == 0xFE && b1 == 0xFF) {
            return String(bytes, 2, len - 2, Charsets.UTF_16BE)
        }
        if (b0 == 0xFF && b1 == 0xFE) {
            return String(bytes, 2, len - 2, Charsets.UTF_16LE)
        }
    }
    return String(bytes, fallbackCharset)
}

fun copyBoundedStreamToFile(
    input: InputStream,
    destFile: File,
    maxBytes: Long,
    tooLargeMessage: String,
): Pair<Long, String> = copyStreamToFileInternal(
    input = input,
    destFile = destFile,
    maxBytes = maxBytes,
    tooLargeMessage = tooLargeMessage,
    onBytesCopied = null,
)

fun copyStreamToFileWithSha256(
    input: InputStream,
    destFile: File,
    onBytesCopied: ((Long) -> Unit)? = null,
): Pair<Long, String> = copyStreamToFileInternal(
    input = input,
    destFile = destFile,
    maxBytes = null,
    tooLargeMessage = "",
    onBytesCopied = onBytesCopied,
)

private fun copyStreamToFileInternal(
    input: InputStream,
    destFile: File,
    maxBytes: Long?,
    tooLargeMessage: String,
    onBytesCopied: ((Long) -> Unit)?,
): Pair<Long, String> {
    destFile.parentFile?.mkdirs()
    val digest = SHA256_THREAD_LOCAL.get() ?: MessageDigest.getInstance("SHA-256")
    digest.reset()
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    try {
        FileOutputStream(destFile).use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                total += read
                if (maxBytes != null && total > maxBytes) throw BoundedReadLimitException(tooLargeMessage)
                digest.update(buffer, 0, read)
                output.write(buffer, 0, read)
                onBytesCopied?.invoke(total)
            }
            output.fd.sync()
        }
    } catch (t: Throwable) {
        digest.reset()
        runCatching { destFile.delete() }
        throw t
    }
    val hashBytes = digest.digest()
    val hexChars = CharArray(hashBytes.size * 2)
    for (i in hashBytes.indices) {
        val v = hashBytes[i].toInt() and 0xFF
        hexChars[i * 2] = SHARED_HEX_CHARS[v ushr 4]
        hexChars[i * 2 + 1] = SHARED_HEX_CHARS[v and 0x0F]
    }
    return total to String(hexChars)
}

enum class MediaCacheCategory(
    val id: String,
    val dirName: String,
    val label: String,
    val colorArgb: Long,
) {
    PHOTOS("photos", "photos", "图片", 0xFF3B82F6),
    VIDEOS("videos", "videos", "视频", 0xFF8B5CF6),
    FILES("files", "files", "文件", 0xFF10B981),
    VOICE("voice", "voice", "语音", 0xFFF59E0B),
    STICKERS("stickers", "stickers", "表情", 0xFFEC4899),
    AVATARS("avatars", "avatars", "头像", 0xFF06B6D4),
    OTHER("other", "other", "其他缓存", 0xFF64748B),
    ;

    companion object {
        fun fromId(id: String?): MediaCacheCategory = when (id) {
            "photos" -> PHOTOS
            "videos" -> VIDEOS
            "files" -> FILES
            "voice" -> VOICE
            "stickers" -> STICKERS
            "avatars" -> AVATARS
            "other" -> OTHER
            else -> OTHER
        }
    }
}

enum class KeepMediaPeriod(
    val id: String,
    val label: String,
    val durationMs: Long?,
) {
    ONE_DAY("1d", "1 天", 1L * 24 * 3600_000L),
    THREE_DAYS("3d", "3 天", 3L * 24 * 3600_000L),
    ONE_WEEK("1w", "1 周", 7L * 24 * 3600_000L),
    ONE_MONTH("1m", "1 个月", 30L * 24 * 3600_000L),
    FOREVER("forever", "永久", null),
    ;

    companion object {
        fun fromId(id: String?): KeepMediaPeriod = when (id) {
            "1d" -> ONE_DAY
            "3d" -> THREE_DAYS
            "1w" -> ONE_WEEK
            "1m" -> ONE_MONTH
            "forever" -> FOREVER
            else -> ONE_MONTH
        }
    }
}

enum class CacheSizeLimit(
    val id: String,
    val label: String,
    val maxBytes: Long?,
) {
    MB_256("256m", "256 MB", 256L * 1024 * 1024),
    MB_512("512m", "512 MB", 512L * 1024 * 1024),
    GB_1("1g", "1 GB", 1024L * 1024 * 1024),
    GB_2("2g", "2 GB", 2L * 1024 * 1024 * 1024),
    GB_5("5g", "5 GB", 5L * 1024 * 1024 * 1024),
    UNLIMITED("unlimited", "无限制", null),
    ;

    companion object {
        fun fromId(id: String?): CacheSizeLimit = when (id) {
            "256m" -> MB_256
            "512m" -> MB_512
            "1g" -> GB_1
            "2g" -> GB_2
            "5g" -> GB_5
            "unlimited" -> UNLIMITED
            else -> GB_1
        }
    }
}

@Immutable
data class MediaCacheEntry(
    val cacheKey: String,
    val roomId: Long,
    val messageId: String,
    val category: MediaCacheCategory,
    val localPath: String,
    val fileName: String,
    val mimeType: String,
    val sourceUrl: String,
    val sizeBytes: Long,
    val createdAt: Long,
    val lastAccessedAt: Long,
)

@Immutable
data class RemoteImageProbeInfo(
    val identity: String,
    val isGif: Boolean,
    val contentLengthBytes: Long? = null,
    val exceedsAutoDownloadGifLimit: Boolean = false,
    val updatedAtMs: Long = 0L,
) {
    fun exceedsAutoDownloadGifLimitFor(maxBytes: Long?): Boolean {
        if (!isGif || maxBytes == null) return false
        val knownLen = contentLengthBytes
        if (knownLen != null && knownLen > 0L) {
            return knownLen > maxBytes
        }
        return exceedsAutoDownloadGifLimit
    }
}

@Immutable
data class CategoryStorageInfo(
    val category: MediaCacheCategory,
    val bytes: Long,
    val fileCount: Int,
)

@Immutable
data class RoomStorageUsage(
    val roomId: Long,
    val roomName: String,
    val isGroup: Boolean,
    val totalBytes: Long,
    val fileCount: Int,
    val byCategory: Map<MediaCacheCategory, CategoryStorageInfo>,
)

@Immutable
data class DatabaseStats(
    val dbBytes: Long,
    val messageCount: Int,
    val roomCount: Int,
)

@Immutable
data class StorageUsageSummary(
    val totalMediaBytes: Long,
    val byCategory: Map<MediaCacheCategory, CategoryStorageInfo>,
    val byRoom: List<RoomStorageUsage>,
    val databaseStats: DatabaseStats,
    val computedAtMs: Long,
)

object MediaCacheKey {

    fun forMessageFile(roomId: Long, messageId: String, file: MessageFile): String {
        if (roomId != 0L && messageId.isNotBlank()) {
            val suffix = file.fid?.takeIf { it.isNotBlank() }?.let { "fid_${sha256Short(it)}" }
                ?: run {
                    val urlIdentity = stableUrlIdentity(file.url)
                    val urlTag = urlIdentity.takeIf { it.isNotBlank() }?.let { "src_${sha256Short(it)}" }
                    val base = file.order?.let { "ord_$it" }
                        ?: file.name?.takeIf { it.isNotBlank() }?.let { "name_${sha256Short(it)}" }
                        ?: urlTag
                    when {
                        base != null && urlTag != null && base != urlTag -> "${base}_$urlTag"
                        base != null -> base
                        else -> "url_${sha256Short(file.url)}"
                    }
                }
            return "msg:$roomId:$messageId:$suffix"
        }
        val fallbackSource = file.url.takeIf { it.isNotBlank() }
            ?: file.fid?.takeIf { it.isNotBlank() }?.let { "$it:${file.name.orEmpty()}" }
            ?: messageId.takeIf { it.isNotBlank() }?.let { "msg0:$it:${file.order ?: 0}:${file.name.orEmpty()}" }
            ?: "${file.fid.orEmpty()}:${file.name.orEmpty()}"
        return forUrl(fallbackSource)
    }

    fun strictUrlIdentity(rawUrl: String): String {
        val url = rawUrl.trim()
        if (url.isEmpty()) return ""
        return strictUrlIdentityCache.getOrPut(url) {
            computeStrictUrlIdentity(url)
        }
    }

    fun stableUrlIdentity(rawUrl: String): String {
        val url = rawUrl.trim()
        if (url.isEmpty()) return ""
        return urlIdentityCache.getOrPut(url) {
            computeStableUrlIdentity(url)
        }
    }

    private fun computeStrictUrlIdentity(url: String): String {
        extractCanonicalNtDownloadIdentity(url)?.let { return it }
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return url.substringBefore('#')
        }
        val uri = runCatching { URI(url) }.getOrNull()
            ?: return url.substringBefore('#')
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        val authority = uri.rawAuthority?.lowercase(Locale.US).orEmpty()
        val rawPath = uri.rawPath.orEmpty()
        if (!isLegacyQpicAuthorityAndPath(authority, rawPath)) {
            return url.substringBefore('#')
        }
        val path = normalizeLegacyQpicPath(authority, rawPath)
        val rawQuery = uri.rawQuery
        if (rawQuery.isNullOrEmpty()) {
            return "$scheme://$authority$path"
        }
        val keptParts = ArrayList<String>(4)
        var start = 0
        val qLen = rawQuery.length
        while (start < qLen) {
            var end = rawQuery.indexOf('&', start)
            if (end < 0) end = qLen
            if (end > start) {
                val eq = rawQuery.indexOf('=', start)
                val keyEnd = if (eq in start until end) eq else end
                if (!isLegacyQpicVolatileQueryKey(rawQuery, start, keyEnd)) {
                    keptParts.add(rawQuery.substring(start, end))
                }
            }
            start = end + 1
        }
        return buildNormalizedUrl(scheme, authority, path, keptParts, rawQuery.length)
    }

    private fun computeStableUrlIdentity(url: String): String {
        extractCanonicalNtDownloadIdentity(url)?.let { return it }
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return url.substringBefore('#')
        }
        val uri = runCatching { URI(url) }.getOrNull()
            ?: return url.substringBefore('#')
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        val authority = uri.rawAuthority?.lowercase(Locale.US).orEmpty()
        val rawPath = uri.rawPath.orEmpty()
        val isLegacyQpic = isLegacyQpicAuthorityAndPath(authority, rawPath)
        if (!isLegacyQpic && isQqMediaAuthority(authority)) {
            // QQ/Tencent media URLs without an explicit `fileid=` or legacy qpic hash path
            // (e.g. NT short video `appid=1415`/`1413` or rkey-only download links) encode the
            // per-file resource identity inside `rkey`/query params and must not strip them.
            return url.substringBefore('#')
        }
        val path = if (isLegacyQpic) normalizeLegacyQpicPath(authority, rawPath) else rawPath
        val rawQuery = uri.rawQuery
        if (rawQuery.isNullOrEmpty()) {
            return "$scheme://$authority$path"
        }
        val keptParts = ArrayList<String>(4)
        var start = 0
        val qLen = rawQuery.length
        while (start < qLen) {
            var end = rawQuery.indexOf('&', start)
            if (end < 0) end = qLen
            if (end > start) {
                val eq = rawQuery.indexOf('=', start)
                val keyEnd = if (eq in start until end) eq else end
                if (!isVolatileQueryKey(rawQuery, start, keyEnd)) {
                    keptParts.add(rawQuery.substring(start, end))
                }
            }
            start = end + 1
        }
        if (keptParts.isEmpty() && !isLegacyQpic && isGenericMediaEndpointPath(path)) {
            return url.substringBefore('#')
        }
        return buildNormalizedUrl(scheme, authority, path, keptParts, rawQuery.length)
    }

    private fun buildNormalizedUrl(
        scheme: String,
        authority: String,
        path: String,
        keptParts: ArrayList<String>,
        rawQueryLen: Int,
    ): String {
        if (keptParts.isEmpty()) {
            return "$scheme://$authority$path"
        }
        if (keptParts.size > 1) keptParts.sort()
        val sb = StringBuilder(scheme.length + 3 + authority.length + path.length + 1 + rawQueryLen)
        sb.append(scheme).append("://").append(authority).append(path).append('?')
        for (i in keptParts.indices) {
            if (i > 0) sb.append('&')
            sb.append(keptParts[i])
        }
        return sb.toString()
    }

    private fun extractCanonicalNtDownloadIdentity(url: String): String? {
        val params = BridgeJsonMapper.extractNtDownloadParams(url)
            ?: extractC2cNtDownloadParams(url)
            ?: return null
        val qIdx = url.indexOf('?')
        if (qIdx < 0 || qIdx + 1 >= url.length) {
            return "nt:${params.appid}:${params.fileId}"
        }
        val hashIdx = url.indexOf('#', qIdx + 1)
        val queryEnd = if (hashIdx >= 0) hashIdx else url.length
        var format: String? = null
        var orgfmt: String? = null
        var cursor = qIdx + 1
        while (cursor < queryEnd) {
            val amp = url.indexOf('&', cursor)
            val pairEnd = if (amp in 0 until queryEnd) amp else queryEnd
            val eq = url.indexOf('=', cursor)
            if (eq in (cursor + 1) until pairEnd) {
                val keyLen = eq - cursor
                if (format == null && keyLen == 6 && url.regionMatches(cursor, "format", 0, 6, ignoreCase = true)) {
                    format = url.substring(eq + 1, pairEnd).trim().takeIf { it.isNotEmpty() }
                } else if (orgfmt == null && keyLen == 6 && url.regionMatches(cursor, "orgfmt", 0, 6, ignoreCase = true)) {
                    orgfmt = url.substring(eq + 1, pairEnd).trim().takeIf { it.isNotEmpty() }
                }
                if (format != null && orgfmt != null) break
            }
            cursor = pairEnd + 1
        }
        return if (format == null && orgfmt == null) {
            "nt:${params.appid}:${params.fileId}"
        } else {
            "nt:${params.appid}:${params.fileId}:fmt=${format.orEmpty()}:orgfmt=${orgfmt.orEmpty()}"
        }
    }

    private fun extractC2cNtDownloadParams(url: String): BridgeJsonMapper.NtPicUrlParams? {
        if (!url.startsWith("https://c2cpicdw.qpic.cn/download", ignoreCase = true) &&
            !url.startsWith("http://c2cpicdw.qpic.cn/download", ignoreCase = true)
        ) {
            return null
        }
        val fileId = BridgeJsonMapper.extractNtFileId(url)?.takeIf { it.isNotBlank() } ?: return null
        val qIdx = url.indexOf('?')
        val hashIdx = if (qIdx >= 0) url.indexOf('#', qIdx + 1) else -1
        val queryEnd = if (hashIdx >= 0) hashIdx else url.length
        var appId: String? = null
        var cursor = qIdx + 1
        while (qIdx >= 0 && cursor < queryEnd) {
            val amp = url.indexOf('&', cursor)
            val pairEnd = if (amp in 0 until queryEnd) amp else queryEnd
            val eq = url.indexOf('=', cursor)
            if (eq in (cursor + 1) until pairEnd &&
                eq - cursor == 5 &&
                url.regionMatches(cursor, "appid", 0, 5, ignoreCase = true)
            ) {
                appId = url.substring(eq + 1, pairEnd).trim().takeIf { it.isNotEmpty() }
                break
            }
            cursor = pairEnd + 1
        }
        return BridgeJsonMapper.NtPicUrlParams(fileId = fileId, appid = appId ?: "1406")
    }

    private fun isLegacyQpicVolatileQueryKey(query: String, start: Int, end: Int): Boolean {
        val len = end - start
        return when (len) {
            4 -> matchesLowerAscii(query, start, "term")
            9 -> matchesLowerAscii(query, start, "is_origin")
            else -> false
        }
    }

    private fun isVolatileQueryKey(query: String, start: Int, end: Int): Boolean {
        val len = end - start
        if (len <= 0 || len > 12) return false
        return when (len) {
            1 -> matchesLowerAscii(query, start, "t")
            2 -> matchesLowerAscii(query, start, "ts")
            3 -> matchesLowerAscii(query, start, "sig")
            4 -> matchesLowerAscii(query, start, "rkey") ||
                matchesLowerAscii(query, start, "sign") ||
                matchesLowerAscii(query, start, "time") ||
                matchesLowerAscii(query, start, "rand") ||
                matchesLowerAscii(query, start, "spec") ||
                matchesLowerAscii(query, start, "term")
            5 -> matchesLowerAscii(query, start, "token") ||
                matchesLowerAscii(query, start, "nonce")
            6 -> matchesLowerAscii(query, start, "expire") ||
                matchesLowerAscii(query, start, "random")
            7 -> matchesLowerAscii(query, start, "expires")
            9 -> matchesLowerAscii(query, start, "signature") ||
                matchesLowerAscii(query, start, "timestamp")
            10 -> matchesLowerAscii(query, start, "expiration")
            12 -> matchesLowerAscii(query, start, "access_token")
            else -> false
        }
    }

    private fun extractAuthorityHost(authority: String): String {
        val atIdx = authority.lastIndexOf('@')
        val hostStart = if (atIdx >= 0) atIdx + 1 else 0
        val colonIdx = authority.indexOf(':', hostStart)
        val hostEnd = if (colonIdx >= 0) colonIdx else authority.length
        return authority.substring(hostStart, hostEnd)
    }

    private fun isQqMediaAuthority(authority: String): Boolean {
        val host = extractAuthorityHost(authority)
        return host == "qq.com" ||
            host.endsWith(".qq.com") ||
            host == "qq.com.cn" ||
            host.endsWith(".qq.com.cn") ||
            host == "qpic.cn" ||
            host.endsWith(".qpic.cn") ||
            host == "gtimg.cn" ||
            host.endsWith(".gtimg.cn")
    }

    private fun isGenericMediaEndpointPath(path: String): Boolean {
        val clean = path.trimEnd('/').lowercase(Locale.US)
        return clean.isEmpty() ||
            clean == "/download" ||
            clean == "/get" ||
            clean == "/file" ||
            clean == "/media" ||
            clean == "/video" ||
            clean == "/image" ||
            clean == "/img" ||
            clean == "/pic" ||
            clean.endsWith("/download") ||
            clean.endsWith("/stddownload_common_file")
    }

    private fun isLegacyQpicAuthorityAndPath(authority: String, rawPath: String): Boolean {
        val atIdx = authority.lastIndexOf('@')
        val hostStart = if (atIdx >= 0) atIdx + 1 else 0
        val colonIdx = authority.indexOf(':', hostStart)
        val hostEnd = if (colonIdx >= 0) colonIdx else authority.length
        val hostLen = hostEnd - hostStart
        return (
            hostLen == 13 &&
                authority.regionMatches(hostStart, "gchat.qpic.cn", 0, 13) &&
                rawPath.startsWith("/gchatpic_new/")
            ) || (
            hostLen == 16 &&
                authority.regionMatches(hostStart, "c2cpicdw.qpic.cn", 0, 16) &&
                rawPath.startsWith("/offpic_new/")
            )
    }

    private fun matchesLowerAscii(s: String, start: Int, lowerTarget: String): Boolean {
        for (i in lowerTarget.indices) {
            val c = s[start + i]
            val lower = if (c in 'A'..'Z') (c.code + 32).toChar() else c
            if (lower != lowerTarget[i]) return false
        }
        return true
    }

    private fun normalizeLegacyQpicPath(authority: String, rawPath: String): String {
        if (!isLegacyQpicAuthorityAndPath(authority, rawPath)) return rawPath
        return when {
            rawPath.endsWith("/0") -> rawPath.substring(0, rawPath.length - 2) + "/spec"
            rawPath.endsWith("/720") -> rawPath.substring(0, rawPath.length - 4) + "/spec"
            rawPath.endsWith("/198") -> rawPath.substring(0, rawPath.length - 4) + "/spec"
            else -> rawPath
        }
    }

    private const val MAX_URL_IDENTITY_CACHE = 1024
    private const val MAX_URL_IDENTITY_CACHE_BYTES = 512L * 1024L
    private val urlIdentityCache = BoundedLruCache<String, String>(
        maxEntries = MAX_URL_IDENTITY_CACHE,
        maxWeightBytes = MAX_URL_IDENTITY_CACHE_BYTES,
        weightOf = { k, v -> 64L + estimateStringBytes(k) + estimateStringBytes(v) },
    )
    private val strictUrlIdentityCache = BoundedLruCache<String, String>(
        maxEntries = MAX_URL_IDENTITY_CACHE,
        maxWeightBytes = MAX_URL_IDENTITY_CACHE_BYTES,
        weightOf = { k, v -> 64L + estimateStringBytes(k) + estimateStringBytes(v) },
    )

    internal fun trimCaches(aggressive: Boolean) {
        urlIdentityCache.trim(aggressive)
        strictUrlIdentityCache.trim(aggressive)
    }

    fun forAvatar(entityId: Long, url: String): String =
        "avatar:$entityId:${sha256Short(url)}"

    fun forSticker(url: String): String {
        val identity = strictUrlIdentity(url).ifBlank { url.trim() }
        return "sticker:${sha256Short(identity)}"
    }

    fun matchesOwnedLocalFileName(cacheKey: String, localPath: String): Boolean {
        if (cacheKey.isBlank() || localPath.isBlank()) return false
        val fileName = localPath.substringAfterLast('/').substringAfterLast('\\')
        if (fileName.length < 9) return false
        val hash20 = sha256Short(cacheKey, 20)
        return fileName.startsWith("${hash20.take(8)}_", ignoreCase = true) ||
            fileName.startsWith("$hash20.", ignoreCase = true)
    }

    fun isCanonicalQqImageUrl(rawUrl: String): Boolean {
        val url = rawUrl.trim()
        if (url.isEmpty()) return false
        if (extractCanonicalNtDownloadIdentity(url) != null) return true
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return false
        }
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val authority = uri.rawAuthority?.lowercase(Locale.US).orEmpty()
        val rawPath = uri.rawPath.orEmpty()
        return isLegacyQpicAuthorityAndPath(authority, rawPath)
    }

    /**
     * Identifies `media_cache_index` rows that were aliased or overwritten onto another entry's
     * `localPath` (e.g. legacy query-parameter stripping or cross-session unowned pending-path
     * reuse).
     *
     * Owned rows (and their underlying disk files) are preserved while conflicting or poisoned
     * aliases are returned for index deletion. When multiple non-pending rows collide on an
     * unowned `localPath`, all colliding rows (plus any derived `:vposter`) are returned because
     * the oldest row's disk bytes are the ones overwritten.
     */
    fun selectPoisonedAliasKeys(entries: List<MediaCacheEntry>): List<String> {
        if (entries.isEmpty()) return emptyList()
        val allKeys = entries.mapTo(HashSet(entries.size)) { it.cacheKey }
        val byLocalPath = LinkedHashMap<String, MutableList<MediaCacheEntry>>(entries.size)
        for (entry in entries) {
            if (entry.localPath.isNotBlank()) {
                byLocalPath.getOrPut(entry.localPath) { ArrayList(2) }.add(entry)
            }
        }
        val poisoned = LinkedHashSet<String>()

        fun markPoisoned(entry: MediaCacheEntry) {
            poisoned.add(entry.cacheKey)
            if (!entry.cacheKey.endsWith(":vposter")) {
                val posterKey = videoPosterKeyFor(entry.cacheKey)
                if (posterKey in allKeys) {
                    poisoned.add(posterKey)
                }
            }
        }

        fun hasConflictingSizeBytes(left: MediaCacheEntry, right: MediaCacheEntry): Boolean =
            left.sizeBytes > 0L && right.sizeBytes > 0L && left.sizeBytes != right.sizeBytes

        fun isSameMessage(left: MediaCacheEntry, right: MediaCacheEntry): Boolean =
            left.roomId == right.roomId &&
                left.messageId.isNotBlank() &&
                (left.messageId == right.messageId ||
                    MessageIdMatcher.isDuplicateMessageId(left.messageId, right.messageId))

        fun isImageCategory(category: MediaCacheCategory): Boolean =
            category == MediaCacheCategory.PHOTOS || category == MediaCacheCategory.STICKERS

        fun couldHaveBeenPoisonedByLegacyQueryStripping(url: String): Boolean {
            val clean = url.trim()
            if (clean.isEmpty()) return false
            if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
                return false
            }
            if (isCanonicalQqImageUrl(clean)) return false
            return clean.indexOf('?') >= 0
        }

        fun isSafeImageAliasPair(
            owner: MediaCacheEntry,
            alias: MediaCacheEntry,
            ownerOwnsLocalPath: Boolean,
        ): Boolean {
            if (hasConflictingSizeBytes(owner, alias)) return false
            val cleanOwner = owner.sourceUrl.trim()
            val cleanAlias = alias.sourceUrl.trim()
            if (cleanOwner.isEmpty() && cleanAlias.isEmpty()) return ownerOwnsLocalPath
            if (cleanOwner.isEmpty() || cleanAlias.isEmpty()) return false
            val ownerStrict = strictUrlIdentity(cleanOwner)
            val aliasStrict = strictUrlIdentity(cleanAlias)
            if (ownerStrict.isNotEmpty() && ownerStrict == aliasStrict) return true
            // Two distinct canonical QQ image URLs (both with explicit NT fileid or legacy qpic path)
            // are only safe when the owner actually owns the disk filename and sizes do not conflict
            // (intentional repeat/forward aliasing of identical image bytes).
            return ownerOwnsLocalPath &&
                isCanonicalQqImageUrl(cleanOwner) &&
                isCanonicalQqImageUrl(cleanAlias)
        }

        for ((_, group) in byLocalPath) {
            if (group.size == 1) {
                val entry = group[0]
                if (!entry.cacheKey.endsWith(":vposter") &&
                    !matchesOwnedLocalFileName(entry.cacheKey, entry.localPath) &&
                    couldHaveBeenPoisonedByLegacyQueryStripping(entry.sourceUrl)
                ) {
                    markPoisoned(entry)
                }
                continue
            }

            val nonPendingGroup = group.filterNot { isPendingCacheKey(it.cacheKey) }
            val ownedNonPending = nonPendingGroup
                .filter { matchesOwnedLocalFileName(it.cacheKey, it.localPath) }
                .minWithOrNull(compareBy<MediaCacheEntry>({ it.createdAt }, { it.cacheKey }))

            if (ownedNonPending != null) {
                val ownerIsImage = isImageCategory(ownedNonPending.category)
                for (entry in group) {
                    if (entry === ownedNonPending) continue
                    if (isPendingCacheKey(entry.cacheKey)) {
                        markPoisoned(entry)
                        continue
                    }
                    if (hasConflictingSizeBytes(ownedNonPending, entry)) {
                        markPoisoned(entry)
                        continue
                    }
                    if (entry.category != ownedNonPending.category) {
                        markPoisoned(entry)
                        continue
                    }
                    if (isSameMessage(ownedNonPending, entry)) {
                        continue
                    }
                    if (!ownerIsImage) {
                        val cleanOwner = ownedNonPending.sourceUrl.trim()
                        val cleanEntry = entry.sourceUrl.trim()
                        val sameExactUrl = (cleanOwner.isEmpty() && cleanEntry.isEmpty()) ||
                            (cleanOwner.isNotEmpty() && cleanOwner == cleanEntry)
                        if (!sameExactUrl) {
                            markPoisoned(entry)
                        }
                    } else if (!isSafeImageAliasPair(ownedNonPending, entry, ownerOwnsLocalPath = true)) {
                        markPoisoned(entry)
                    }
                }
                continue
            }

            if (nonPendingGroup.isEmpty()) {
                val ownedPending = group
                    .filter { matchesOwnedLocalFileName(it.cacheKey, it.localPath) }
                    .minWithOrNull(compareBy<MediaCacheEntry>({ it.createdAt }, { it.cacheKey }))
                for (entry in group) {
                    if (entry !== ownedPending) {
                        markPoisoned(entry)
                    }
                }
                continue
            }

            // group.size > 1 and NO non-pending row owns localPath.
            // Any pending row sharing this localPath is always marked poisoned once non-pending rows exist.
            val pendingGroup = group.filter { isPendingCacheKey(it.cacheKey) }
            for (pending in pendingGroup) {
                markPoisoned(pending)
            }

            // If a pending row in this group conflicts with non-pending rows (category, positive size,
            // or non-zero room mismatch), the pending write may have overwritten the settled file.
            val pendingConflictsWithNonPending = pendingGroup.any { pending ->
                nonPendingGroup.any { settled ->
                    pending.category != settled.category ||
                        hasConflictingSizeBytes(pending, settled)
                } || (pending.roomId != 0L && nonPendingGroup.none { it.roomId == 0L || it.roomId == pending.roomId })
            }
            if (pendingConflictsWithNonPending) {
                for (entry in nonPendingGroup) {
                    markPoisoned(entry)
                }
                continue
            }

            val pendingOwnsPath = pendingGroup.any { matchesOwnedLocalFileName(it.cacheKey, it.localPath) }
            if (nonPendingGroup.size == 1) {
                val single = nonPendingGroup[0]
                if (!pendingOwnsPath &&
                    !single.cacheKey.endsWith(":vposter") &&
                    couldHaveBeenPoisonedByLegacyQueryStripping(single.sourceUrl)
                ) {
                    markPoisoned(single)
                }
                continue
            }

            // Multiple non-pending rows share an unowned localPath. Do NOT blindly promote
            // minWith(createdAt) when rows collide: under cross-session pending-path reuse,
            // the oldest row's disk file is the exact one overwritten.
            val anchor = nonPendingGroup.minWith(compareBy<MediaCacheEntry>({ it.createdAt }, { it.cacheKey }))
            val hasDistinctCategories = nonPendingGroup.any { it.category != anchor.category }
            var firstPositiveSize = 0L
            var hasConflictingSizes = false
            for (entry in nonPendingGroup) {
                if (entry.sizeBytes > 0L) {
                    if (firstPositiveSize == 0L) {
                        firstPositiveSize = entry.sizeBytes
                    } else if (entry.sizeBytes != firstPositiveSize) {
                        hasConflictingSizes = true
                        break
                    }
                }
            }
            if (hasDistinctCategories || hasConflictingSizes) {
                for (entry in nonPendingGroup) {
                    markPoisoned(entry)
                }
                continue
            }

            val isImage = isImageCategory(anchor.category)
            val allSameMessage = nonPendingGroup.all { isSameMessage(anchor, it) }
            if (allSameMessage) {
                if (isImage) {
                    val distinctStableImageIds = HashSet<String>(2)
                    for (entry in nonPendingGroup) {
                        val clean = entry.sourceUrl.trim()
                        if (clean.isNotEmpty() && !couldHaveBeenPoisonedByLegacyQueryStripping(clean)) {
                            val strict = strictUrlIdentity(clean)
                            if (strict.isNotEmpty()) {
                                distinctStableImageIds.add(strict)
                            }
                        }
                    }
                    if (distinctStableImageIds.size > 1) {
                        for (entry in nonPendingGroup) {
                            markPoisoned(entry)
                        }
                    }
                }
                continue
            }

            val allShareCompatibleUrl = if (isImage) {
                nonPendingGroup.all { entry ->
                    entry === anchor || isSafeImageAliasPair(anchor, entry, ownerOwnsLocalPath = false)
                }
            } else {
                val anchorClean = anchor.sourceUrl.trim()
                anchorClean.isNotEmpty() && nonPendingGroup.all { it.sourceUrl.trim() == anchorClean }
            }

            val safeUnownedGroup = allShareCompatibleUrl &&
                (pendingOwnsPath || !couldHaveBeenPoisonedByLegacyQueryStripping(anchor.sourceUrl))

            if (!safeUnownedGroup) {
                for (entry in nonPendingGroup) {
                    markPoisoned(entry)
                }
            }
        }
        return poisoned.toList()
    }

    private val VIDEO_FILE_EXTENSIONS = setOf(
        "mp4",
        "m4v",
        "mov",
        "mkv",
        "webm",
        "3gp",
        "avi",
        "flv",
        "wmv",
        "mpeg",
        "mpg",
        "ogv",
    )

    fun isLikelyVideoFileName(fileName: String?): Boolean {
        val ext = fileName?.trim()?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return ext.isNotEmpty() && ext in VIDEO_FILE_EXTENSIONS
    }

    fun isLikelyVideoAttachment(mimeType: String?, fileName: String?): Boolean {
        val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        return cleanMime.startsWith("video/") || isLikelyVideoFileName(fileName)
    }

    fun isPendingCacheKey(cacheKey: String): Boolean =
        cacheKey.startsWith("pending_img:") ||
            cacheKey.startsWith("pending_voice:") ||
            cacheKey.startsWith("pending_video:") ||
            cacheKey.startsWith("pending_vid:") ||
            cacheKey.startsWith("pending_file:")

    fun selectMatchingMessageMediaEntry(
        entries: Collection<MediaCacheEntry>,
        roomId: Long,
        messageId: String,
        file: MessageFile,
    ): MediaCacheEntry? {
        if (roomId == 0L || messageId.isBlank() || entries.isEmpty() || file.isImage) return null
        val cleanName = file.name?.trim()?.takeIf { it.isNotEmpty() }
        val expectedSize = file.size?.takeIf { it > 0L }
        val fileLooksLikeVideo = file.isVideo || isLikelyVideoFileName(cleanName)
        val candidates = ArrayList<MediaCacheEntry>(4)
        for (entry in entries) {
            if (entry.roomId != roomId) continue
            if (entry.messageId != messageId &&
                (entry.messageId.isBlank() || !MessageIdMatcher.isDuplicateMessageId(entry.messageId, messageId))
            ) {
                continue
            }
            if (entry.sizeBytes <= 0L || entry.localPath.isBlank()) continue
            if (entry.cacheKey.endsWith(":thumb720") || entry.cacheKey.endsWith(":vposter")) continue
            val entryCleanName = entry.fileName.trim()
            val exactNameMatch = cleanName != null && entryCleanName.equals(cleanName, ignoreCase = true)
            val categoryCompatible = when {
                file.isVideo -> entry.category == MediaCacheCategory.VIDEOS ||
                    (entry.category == MediaCacheCategory.FILES &&
                        (entry.mimeType.startsWith("video/", ignoreCase = true) ||
                            isLikelyVideoFileName(entryCleanName) ||
                            exactNameMatch))
                file.isAudio -> entry.category == MediaCacheCategory.VOICE
                else -> entry.category == MediaCacheCategory.FILES ||
                    (entry.category == MediaCacheCategory.VIDEOS &&
                        (fileLooksLikeVideo ||
                            exactNameMatch ||
                            (expectedSize != null && entry.sizeBytes == expectedSize &&
                                (cleanName == null || entryCleanName.isEmpty()))))
            }
            if (categoryCompatible) {
                candidates.add(entry)
            }
        }
        if (candidates.isEmpty()) return null

        fun pickUnambiguous(list: List<MediaCacheEntry>): MediaCacheEntry? {
            if (list.isEmpty()) return null
            val firstPath = list[0].localPath
            for (i in 1 until list.size) {
                if (list[i].localPath != firstPath) return null
            }
            return list.maxWithOrNull(
                compareBy<MediaCacheEntry>(
                    { !isPendingCacheKey(it.cacheKey) },
                    { it.lastAccessedAt },
                    { it.createdAt },
                ),
            )
        }

        if (cleanName != null) {
            val byName = candidates.filter { it.fileName.trim().equals(cleanName, ignoreCase = true) }
            if (expectedSize != null) {
                pickUnambiguous(byName.filter { it.sizeBytes == expectedSize })?.let { return it }
            }
            pickUnambiguous(byName)?.let { return it }
        }
        val nameCompatibleCandidates = if (fileLooksLikeVideo || file.isAudio) {
            candidates
        } else {
            candidates.filter { entry ->
                val entryName = entry.fileName.trim()
                cleanName == null || entryName.isEmpty() || entryName.equals(cleanName, ignoreCase = true)
            }
        }
        if (expectedSize != null) {
            pickUnambiguous(nameCompatibleCandidates.filter { it.sizeBytes == expectedSize })?.let { return it }
        }
        return pickUnambiguous(nameCompatibleCandidates)
    }

    fun selectMatchingMessageVideoPosterEntry(
        entries: Collection<MediaCacheEntry>,
        roomId: Long,
        messageId: String,
        file: MessageFile,
    ): MediaCacheEntry? {
        if (roomId == 0L || messageId.isBlank() || entries.isEmpty() || !file.isVideo) return null
        val candidates = ArrayList<MediaCacheEntry>(2)
        for (entry in entries) {
            if (entry.roomId != roomId) continue
            if (entry.messageId != messageId &&
                (entry.messageId.isBlank() || !MessageIdMatcher.isDuplicateMessageId(entry.messageId, messageId))
            ) {
                continue
            }
            if (entry.sizeBytes <= 0L || entry.localPath.isBlank()) continue
            if (!entry.cacheKey.endsWith(":vposter")) continue
            candidates.add(entry)
        }
        if (candidates.isEmpty()) return null
        val firstPath = candidates[0].localPath
        for (i in 1 until candidates.size) {
            if (candidates[i].localPath != firstPath) return null
        }
        return candidates.maxWithOrNull(
            compareBy<MediaCacheEntry>(
                { !isPendingCacheKey(it.cacheKey) },
                { it.lastAccessedAt },
                { it.createdAt },
            ),
        )
    }

    fun forUrl(url: String): String =
        "url:${sha256Short(url)}"

    fun thumbnailKeyFor(originalKey: String): String =
        "$originalKey:thumb720"

    fun videoPosterKeyFor(originalKey: String): String =
        "$originalKey:vposter"

    fun categoryForFile(file: MessageFile): MediaCacheCategory = when {
        file.isImage && MessageVisualClassifier.isDeclaredSticker(file) -> MediaCacheCategory.STICKERS
        file.isImage -> MediaCacheCategory.PHOTOS
        file.isVideo -> MediaCacheCategory.VIDEOS
        file.isAudio -> MediaCacheCategory.VOICE
        else -> MediaCacheCategory.FILES
    }

    fun buildLocalFileName(
        cacheKey: String,
        suggestedName: String?,
        mimeType: String,
        url: String,
    ): String {
        val hash20 = sha256Short(cacheKey, 20)
        val cleanSuggested = suggestedName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            .orEmpty()

        val extFromName = cleanSuggested
            .substringAfterLast('.', missingDelimiterValue = "")
            .filter { it.isLetterOrDigit() }
            .lowercase(Locale.US)
            .take(10)

        val ext = extFromName.ifEmpty {
            extFromMime(mimeType).ifEmpty {
                extFromUrl(url).ifEmpty { "bin" }
            }
        }

        val rawStem = if (cleanSuggested.contains('.')) {
            cleanSuggested.substringBeforeLast('.')
        } else {
            cleanSuggested
        }
        val safeStem = sanitizeStem(rawStem)
        return if (safeStem.isNotEmpty()) {
            "${hash20.take(8)}_$safeStem.$ext"
        } else {
            "$hash20.$ext"
        }
    }

    private fun sanitizeStem(raw: String): String {
        val normalized = raw.replace("..", "_")
        val sb = StringBuilder(40)
        for (ch in normalized) {
            if (sb.length >= 40) break
            when {
                ch == '/' || ch == '\\' || ch.code < 32 || ch == '\u007F' -> Unit
                ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == '.' || ch == ' ' -> {
                    sb.append(if (ch == ' ') '_' else ch)
                }
                ch.code >= 128 && !Character.isISOControl(ch) -> sb.append(ch)
                else -> sb.append('_')
            }
        }
        return sb.toString().trim('_', '.')
    }

    private fun extFromMime(mimeType: String): String {
        val clean = mimeType.substringBefore(';').trim().lowercase(Locale.US)
        return when (clean) {
            "image/png", "image/apng" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/jpeg", "image/jpg" -> "jpg"
            "image/bmp" -> "bmp"
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            "video/x-matroska" -> "mkv"
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/mp4", "audio/m4a", "audio/aac" -> "m4a"
            "audio/amr" -> "amr"
            "audio/ogg", "audio/opus" -> "ogg"
            "audio/wav", "audio/x-wav" -> "wav"
            "application/pdf" -> "pdf"
            "application/zip" -> "zip"
            "text/plain" -> "txt"
            else -> ""
        }
    }

    fun replaceFileExtension(fileName: String, newExtension: String): String {
        val cleanExt = newExtension.trim().trimStart('.').lowercase(Locale.US)
        if (cleanExt.isEmpty()) return fileName
        val currentExt = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.US)
        if (currentExt == cleanExt) return fileName
        if (currentExt == "jpeg" && cleanExt == "jpg") return fileName
        val stem = if (fileName.contains('.')) fileName.substringBeforeLast('.') else fileName
        return "$stem.$cleanExt"
    }

    private fun extFromUrl(url: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        val lastSegment = path.substringAfterLast('/', "")
        val rawExt = lastSegment.substringAfterLast('.', missingDelimiterValue = "")
        return rawExt.filter { it.isLetterOrDigit() }.lowercase(Locale.US).take(10)
    }

    private fun sha256Short(input: String, length: Int = 16): String {
        val md = SHA256_THREAD_LOCAL.get() ?: MessageDigest.getInstance("SHA-256")
        md.reset()
        val digest = md.digest(input.toByteArray(Charsets.UTF_8))
        val clampedLen = length.coerceIn(1, digest.size * 2)
        val chars = CharArray(clampedLen)
        var pos = 0
        var byteIdx = 0
        while (pos < clampedLen) {
            val v = digest[byteIdx++].toInt() and 0xFF
            chars[pos++] = HEX_CHARS[v ushr 4]
            if (pos < clampedLen) {
                chars[pos++] = HEX_CHARS[v and 0x0F]
            }
        }
        return String(chars)
    }

    private const val HEX_CHARS = "0123456789abcdef"
}

object CacheRetentionPolicy {

    private val EVICTION_ORDER = Comparator<MediaCacheEntry> { a, b ->
        val accessCmp = a.lastAccessedAt.compareTo(b.lastAccessedAt)
        if (accessCmp != 0) accessCmp else a.createdAt.compareTo(b.createdAt)
    }

    fun selectEntriesToEvict(
        entries: List<MediaCacheEntry>,
        keepMedia: KeepMediaPeriod,
        maxSizeBytes: Long?,
        nowMs: Long,
        externalCacheBytes: Long = 0L,
    ): List<MediaCacheEntry> {
        if (entries.isEmpty()) return emptyList()
        val ttlMs = keepMedia.durationMs
        val evictedKeys = HashSet<String>()
        val evicted = ArrayList<MediaCacheEntry>()
        val remaining = ArrayList<MediaCacheEntry>(entries.size)
        var remainingTotal = externalCacheBytes.coerceAtLeast(0L)

        for (i in entries.indices) {
            val entry = entries[i]
            val expired = ttlMs != null && (nowMs - entry.lastAccessedAt > ttlMs)
            if (expired) {
                if (evictedKeys.add(entry.cacheKey)) {
                    evicted.add(entry)
                }
            } else {
                remaining.add(entry)
                remainingTotal += entry.sizeBytes.coerceAtLeast(0L)
            }
        }

        if (maxSizeBytes != null && remainingTotal > maxSizeBytes) {
            val target = (maxSizeBytes * 0.9).toLong()
            remaining.sortWith(EVICTION_ORDER)
            for (i in remaining.indices) {
                if (remainingTotal <= target) break
                val entry = remaining[i]
                if (evictedKeys.add(entry.cacheKey)) {
                    evicted.add(entry)
                    remainingTotal -= entry.sizeBytes.coerceAtLeast(0L)
                }
            }
        }
        return evicted
    }
}

fun formatStorageSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe < 1024L -> "$safe B"
        safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
        safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
    }
}
