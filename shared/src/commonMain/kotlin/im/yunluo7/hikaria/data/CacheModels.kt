// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class BoundedReadLimitException(message: String) : IllegalStateException(message)

private val SHA256_THREAD_LOCAL: ThreadLocal<MessageDigest> = ThreadLocal.withInitial {
    MessageDigest.getInstance("SHA-256")
}

private const val SHARED_HEX_CHARS = "0123456789abcdef"

private class DirectByteArrayOutputStream(initialSize: Int) : ByteArrayOutputStream(initialSize) {
    fun toByteArrayNoCopyIfExact(): ByteArray =
        if (count == buf.size) buf else buf.copyOf(count)
}

fun readBoundedBytesOrThrow(
    input: InputStream,
    maxBytes: Long,
    tooLargeMessage: String,
): ByteArray {
    val initialCap = minOf(maxBytes.coerceAtLeast(0L), 8192L).toInt().coerceAtLeast(256)
    val out = DirectByteArrayOutputStream(initialCap)
    val buffer = ByteArray(16 * 1024)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        if (read == 0) continue
        total += read
        if (total > maxBytes) throw BoundedReadLimitException(tooLargeMessage)
        out.write(buffer, 0, read)
    }
    return out.toByteArrayNoCopyIfExact()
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
)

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
        return forUrl(file.url.ifBlank { "${file.fid.orEmpty()}:${file.name.orEmpty()}" })
    }

    fun stableUrlIdentity(rawUrl: String): String {
        val url = rawUrl.trim()
        if (url.isEmpty()) return ""
        urlIdentityCache[url]?.let { return it }
        val computed = computeStableUrlIdentity(url)
        if (urlIdentityCache.size >= MAX_URL_IDENTITY_CACHE) {
            urlIdentityCache.clear()
        }
        urlIdentityCache[url] = computed
        return computed
    }

    private fun computeStableUrlIdentity(url: String): String {
        BridgeJsonMapper.extractNtPicParams(url)?.let { params ->
            return "nt:${params.appid}:${params.fileId}"
        }
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return url.substringBefore('#')
        }
        val uri = runCatching { URI(url) }.getOrNull()
            ?: return url.substringBefore('?').substringBefore('#')
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        val authority = uri.rawAuthority?.lowercase(Locale.US).orEmpty()
        val rawPath = uri.rawPath.orEmpty()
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
                if (!isVolatileQueryKey(rawQuery, start, keyEnd)) {
                    keptParts.add(rawQuery.substring(start, end))
                }
            }
            start = end + 1
        }
        return if (keptParts.isEmpty()) {
            "$scheme://$authority$path"
        } else {
            if (keptParts.size > 1) keptParts.sort()
            val sb = StringBuilder(scheme.length + 3 + authority.length + path.length + 1 + rawQuery.length)
            sb.append(scheme).append("://").append(authority).append(path).append('?')
            for (i in keptParts.indices) {
                if (i > 0) sb.append('&')
                sb.append(keptParts[i])
            }
            sb.toString()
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

    private fun matchesLowerAscii(s: String, start: Int, lowerTarget: String): Boolean {
        for (i in lowerTarget.indices) {
            val c = s[start + i]
            val lower = if (c in 'A'..'Z') (c.code + 32).toChar() else c
            if (lower != lowerTarget[i]) return false
        }
        return true
    }

    private fun normalizeLegacyQpicPath(authority: String, rawPath: String): String {
        val atIdx = authority.lastIndexOf('@')
        val hostStart = if (atIdx >= 0) atIdx + 1 else 0
        val colonIdx = authority.indexOf(':', hostStart)
        val hostEnd = if (colonIdx >= 0) colonIdx else authority.length
        val hostLen = hostEnd - hostStart
        val isLegacyQpic = (
            hostLen == 13 &&
                authority.regionMatches(hostStart, "gchat.qpic.cn", 0, 13) &&
                rawPath.startsWith("/gchatpic_new/")
            ) || (
            hostLen == 16 &&
                authority.regionMatches(hostStart, "c2cpicdw.qpic.cn", 0, 16) &&
                rawPath.startsWith("/offpic_new/")
            )
        if (!isLegacyQpic) return rawPath
        return when {
            rawPath.endsWith("/0") -> rawPath.substring(0, rawPath.length - 2) + "/spec"
            rawPath.endsWith("/720") -> rawPath.substring(0, rawPath.length - 4) + "/spec"
            rawPath.endsWith("/198") -> rawPath.substring(0, rawPath.length - 4) + "/spec"
            else -> rawPath
        }
    }

    private const val MAX_URL_IDENTITY_CACHE = 2048
    private val urlIdentityCache = ConcurrentHashMap<String, String>(256)

    fun forAvatar(entityId: Long, url: String): String =
        "avatar:$entityId:${sha256Short(url)}"

    fun forSticker(url: String): String {
        val identity = stableUrlIdentity(url).ifBlank { url.trim() }
        return "sticker:${sha256Short(identity)}"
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
