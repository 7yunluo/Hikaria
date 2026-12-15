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

class BoundedReadLimitException(message: String) : IllegalStateException(message)

fun readBoundedBytesOrThrow(
    input: InputStream,
    maxBytes: Long,
    tooLargeMessage: String,
): ByteArray {
    val out = ByteArrayOutputStream()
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
    return out.toByteArray()
}

fun copyBoundedStreamToFile(
    input: InputStream,
    destFile: File,
    maxBytes: Long,
    tooLargeMessage: String,
): Pair<Long, String> {
    destFile.parentFile?.mkdirs()
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    try {
        FileOutputStream(destFile).use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                total += read
                if (total > maxBytes) throw BoundedReadLimitException(tooLargeMessage)
                digest.update(buffer, 0, read)
                output.write(buffer, 0, read)
            }
            output.fd.sync()
        }
    } catch (t: Throwable) {
        runCatching { destFile.delete() }
        throw t
    }
    val hashBytes = digest.digest()
    val hex = StringBuilder(hashBytes.size * 2)
    val chars = "0123456789abcdef"
    for (b in hashBytes) {
        val v = b.toInt() and 0xFF
        hex.append(chars[v ushr 4])
        hex.append(chars[v and 0x0F])
    }
    return total to hex.toString()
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
        fun fromId(id: String?): MediaCacheCategory =
            entries.firstOrNull { it.id == id } ?: OTHER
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
        fun fromId(id: String?): KeepMediaPeriod =
            entries.firstOrNull { it.id == id } ?: ONE_MONTH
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
        fun fromId(id: String?): CacheSizeLimit =
            entries.firstOrNull { it.id == id } ?: GB_1
    }
}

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

    private fun stableUrlIdentity(rawUrl: String): String {
        val url = rawUrl.trim()
        if (url.isEmpty()) return ""
        BridgeJsonMapper.extractNtPicParams(url)?.let { params ->
            return "nt:${params.appid}:${params.fileId}"
        }
        val lower = url.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return url.substringBefore('#')
        }
        val uri = runCatching { URI(url) }.getOrNull()
            ?: return url.substringBefore('?').substringBefore('#')
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        val authority = uri.rawAuthority?.lowercase(Locale.US).orEmpty()
        val rawPath = uri.rawPath.orEmpty()
        val path = normalizeLegacyQpicPath(authority, rawPath)
        val filteredQuery = uri.rawQuery.orEmpty()
            .split('&')
            .filter { part ->
                part.isNotEmpty() && part.substringBefore('=').lowercase(Locale.US) !in VOLATILE_URL_QUERY_KEYS
            }
            .sorted()
            .joinToString("&")
        return if (filteredQuery.isEmpty()) {
            "$scheme://$authority$path"
        } else {
            "$scheme://$authority$path?$filteredQuery"
        }
    }

    private fun normalizeLegacyQpicPath(authority: String, rawPath: String): String {
        val host = authority.substringAfterLast('@').substringBefore(':')
        val isLegacyQpic = (host == "gchat.qpic.cn" && rawPath.startsWith("/gchatpic_new/")) ||
            (host == "c2cpicdw.qpic.cn" && rawPath.startsWith("/offpic_new/"))
        if (!isLegacyQpic) return rawPath
        return LEGACY_QPIC_SPEC_PATH_REGEX.replace(rawPath, "/spec")
    }

    private val LEGACY_QPIC_SPEC_PATH_REGEX = Regex("""/(0|720|198)$""")
    private val VOLATILE_URL_QUERY_KEYS = setOf(
        "rkey", "sig", "sign", "signature", "token", "access_token",
        "t", "ts", "time", "timestamp", "expire", "expires", "expiration",
        "nonce", "rand", "random", "spec", "term",
    )

    fun forAvatar(entityId: Long, url: String): String =
        "avatar:$entityId:${sha256Short(url)}"

    fun forSticker(url: String): String =
        "sticker:${sha256Short(url)}"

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
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.substring(0, length.coerceIn(1, hex.length))
    }

    private const val HEX_CHARS = "0123456789abcdef"
}

object CacheRetentionPolicy {

    fun selectEntriesToEvict(
        entries: List<MediaCacheEntry>,
        keepMedia: KeepMediaPeriod,
        maxSizeBytes: Long?,
        nowMs: Long,
        externalCacheBytes: Long = 0L,
    ): List<MediaCacheEntry> {
        if (entries.isEmpty()) return emptyList()
        val ttlMs = keepMedia.durationMs
        val evictedKeys = LinkedHashSet<String>()
        val evicted = mutableListOf<MediaCacheEntry>()
        val remaining = mutableListOf<MediaCacheEntry>()

        for (entry in entries) {
            val expired = ttlMs != null && (nowMs - entry.lastAccessedAt > ttlMs)
            if (expired) {
                if (evictedKeys.add(entry.cacheKey)) {
                    evicted.add(entry)
                }
            } else {
                remaining.add(entry)
            }
        }

        if (maxSizeBytes != null) {
            var remainingTotal = remaining.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
                externalCacheBytes.coerceAtLeast(0L)
            if (remainingTotal > maxSizeBytes) {
                val target = (maxSizeBytes * 0.9).toLong()
                val sorted = remaining.sortedWith(
                    compareBy<MediaCacheEntry> { it.lastAccessedAt }
                        .thenBy { it.createdAt },
                )
                for (entry in sorted) {
                    if (remainingTotal <= target) break
                    if (evictedKeys.add(entry.cacheKey)) {
                        evicted.add(entry)
                        remainingTotal -= entry.sizeBytes.coerceAtLeast(0L)
                    }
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
