// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.MediaCacheCategory
import java.net.URI
import java.util.Locale

object QqImageUrlPolicy {
    const val THUMBNAIL_SPEC = "720"
    const val ORIGINAL_SPEC = "0"
    const val THUMBNAIL_MAX_SIDE_PX = 720
    const val MAX_AUTO_DOWNLOAD_GIF_BYTES: Long = 5L * 1024L * 1024L

    private val LEGACY_QPIC_SPEC_REGEX = Regex("""/(0|720|198)$""")

    fun effectiveAutoDownloadGifMaxBytes(
        loadOriginalByDefault: Boolean,
        isOnWifi: Boolean,
    ): Long? = if (loadOriginalByDefault || isOnWifi) null else MAX_AUTO_DOWNLOAD_GIF_BYTES

    fun exceedsAutoDownloadGifLimit(
        sizeBytes: Long?,
        maxBytes: Long? = MAX_AUTO_DOWNLOAD_GIF_BYTES,
    ): Boolean = maxBytes != null && sizeBytes != null && sizeBytes > maxBytes

    fun shouldAutoDownloadGifOriginal(
        sizeBytes: Long?,
        maxBytes: Long? = MAX_AUTO_DOWNLOAD_GIF_BYTES,
    ): Boolean = maxBytes == null || sizeBytes == null || sizeBytes <= maxBytes

    fun parseContentRangeTotalLength(contentRange: String?): Long? {
        val raw = contentRange?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val slashIdx = raw.lastIndexOf('/')
        if (slashIdx < 0 || slashIdx >= raw.lastIndex) return null
        val totalStr = raw.substring(slashIdx + 1).trim()
        if (totalStr == "*") return null
        return totalStr.toLongOrNull()?.takeIf { it > 0L }
    }

    fun supportsThumbnailVariant(url: String): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        if (clean.startsWith("file://", ignoreCase = true) ||
            clean.startsWith("content://", ignoreCase = true) ||
            clean.startsWith("data:", ignoreCase = true)
        ) {
            return false
        }
        if (BridgeJsonMapper.extractNtPicParams(clean) != null) {
            return true
        }
        return isLegacyQpicChatImageUrl(clean)
    }

    fun shouldUseThumbnail(
        url: String,
        category: MediaCacheCategory,
        mimeType: String = "",
        fileName: String? = null,
        loadOriginalByDefault: Boolean,
        width: Int? = null,
        height: Int? = null,
        fileSizeBytes: Long? = null,
        maxAutoDownloadGifBytes: Long? = null,
    ): Boolean {
        if (loadOriginalByDefault) return false
        if (maxAutoDownloadGifBytes != null &&
            isLikelyGifHint(url = url, mimeType = mimeType, fileName = fileName) &&
            exceedsAutoDownloadGifLimit(fileSizeBytes, maxAutoDownloadGifBytes)
        ) {
            return supportsThumbnailVariant(url)
        }
        if (category != MediaCacheCategory.PHOTOS) return false
        if (isLikelyAnimatedHint(url = url, mimeType = mimeType, fileName = fileName)) return false
        if (width != null && height != null && width > 0 && height > 0 && maxOf(width, height) <= THUMBNAIL_MAX_SIDE_PX) {
            return false
        }
        return supportsThumbnailVariant(url)
    }

    fun isLikelyGifHint(
        url: String = "",
        mimeType: String = "",
        fileName: String? = null,
    ): Boolean {
        if (mimeType.isNotEmpty()) {
            val semi = mimeType.indexOf(';')
            val cleanMime = (if (semi >= 0) mimeType.substring(0, semi) else mimeType).trim()
            if (cleanMime.equals("image/gif", ignoreCase = true)) {
                return true
            }
        }
        if (!fileName.isNullOrEmpty() && fileName.trim().endsWith(".gif", ignoreCase = true)) {
            return true
        }
        return inferAnimatedFormatFromUrl(url) == "gif"
    }

    fun isLikelyAnimatedHint(
        url: String = "",
        mimeType: String = "",
        fileName: String? = null,
    ): Boolean {
        if (mimeType.isNotEmpty()) {
            val semi = mimeType.indexOf(';')
            val cleanMime = (if (semi >= 0) mimeType.substring(0, semi) else mimeType).trim()
            if (cleanMime.equals("image/gif", ignoreCase = true) ||
                cleanMime.equals("image/webp", ignoreCase = true) ||
                cleanMime.equals("image/apng", ignoreCase = true)
            ) {
                return true
            }
        }
        if (!fileName.isNullOrEmpty()) {
            val trimmedName = fileName.trim()
            if (trimmedName.endsWith(".gif", ignoreCase = true) ||
                trimmedName.endsWith(".webp", ignoreCase = true) ||
                trimmedName.endsWith(".apng", ignoreCase = true)
            ) {
                return true
            }
        }
        return inferAnimatedFormatFromUrl(url) != null
    }

    fun inferImageMimeFromUrl(url: String, fallback: String = "image/jpeg"): String {
        return when (inferAnimatedFormatFromUrl(url)) {
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "apng" -> "image/png"
            else -> {
                val clean = url.trim()
                if (clean.isEmpty()) return fallback
                val pathEnd = minPositive(clean.indexOf('?'), clean.indexOf('#'), clean.length)
                val slashIdx = clean.lastIndexOf('/', pathEnd - 1)
                val dotIdx = clean.lastIndexOf('.', pathEnd - 1)
                if (dotIdx <= slashIdx || dotIdx < 0) return fallback
                val extLen = pathEnd - dotIdx - 1
                when {
                    extLen == 3 && clean.regionMatches(dotIdx + 1, "png", 0, 3, ignoreCase = true) -> "image/png"
                    extLen == 3 && clean.regionMatches(dotIdx + 1, "jpg", 0, 3, ignoreCase = true) -> "image/jpeg"
                    extLen == 4 && clean.regionMatches(dotIdx + 1, "jpeg", 0, 4, ignoreCase = true) -> "image/jpeg"
                    extLen == 3 && clean.regionMatches(dotIdx + 1, "bmp", 0, 3, ignoreCase = true) -> "image/bmp"
                    else -> fallback
                }
            }
        }
    }

    private fun minPositive(a: Int, b: Int, fallback: Int): Int {
        var res = fallback
        if (a in 0 until res) res = a
        if (b in 0 until res) res = b
        return res
    }

    private fun inferAnimatedFormatFromUrl(url: String): String? {
        val clean = url.trim()
        if (clean.isEmpty()) return null
        if (clean.startsWith("data:", ignoreCase = true)) {
            if (clean.startsWith("data:image/gif", ignoreCase = true)) return "gif"
            if (clean.startsWith("data:image/webp", ignoreCase = true)) return "webp"
            if (clean.startsWith("data:image/apng", ignoreCase = true)) return "apng"
        }

        val hashIdx = clean.indexOf('#')
        val endBeforeFrag = if (hashIdx >= 0) hashIdx else clean.length
        val qIdx = clean.indexOf('?')
        val pathEnd = if (qIdx in 0 until endBeforeFrag) qIdx else endBeforeFrag
        val slashIdx = clean.lastIndexOf('/', pathEnd - 1)
        val dotIdx = clean.lastIndexOf('.', pathEnd - 1)
        if (dotIdx > slashIdx && dotIdx >= 0) {
            val extLen = pathEnd - dotIdx - 1
            if (extLen == 3 && clean.regionMatches(dotIdx + 1, "gif", 0, 3, ignoreCase = true)) return "gif"
            if (extLen == 4 && clean.regionMatches(dotIdx + 1, "webp", 0, 4, ignoreCase = true)) return "webp"
            if (extLen == 4 && clean.regionMatches(dotIdx + 1, "apng", 0, 4, ignoreCase = true)) return "apng"
        }
        if (qIdx in 0 until endBeforeFrag) {
            var cursor = qIdx + 1
            while (cursor < endBeforeFrag) {
                val amp = clean.indexOf('&', cursor)
                val pairEnd = if (amp in 0 until endBeforeFrag) amp else endBeforeFrag
                val eq = clean.indexOf('=', cursor)
                if (eq in (cursor + 1) until pairEnd) {
                    val key = clean.substring(cursor, eq).trim()
                    if (key.equals("fmt", ignoreCase = true) ||
                        key.equals("format", ignoreCase = true) ||
                        key.equals("type", ignoreCase = true) ||
                        key.equals("ext", ignoreCase = true) ||
                        key.equals("mime", ignoreCase = true)
                    ) {
                        val value = clean.substring(eq + 1, pairEnd).trim().lowercase(Locale.US)
                        when (value) {
                            "gif", "image/gif", "image%2fgif" -> return "gif"
                            "webp", "image/webp", "image%2fwebp" -> return "webp"
                            "apng", "image/apng", "image%2fapng" -> return "apng"
                        }
                    }
                }
                cursor = pairEnd + 1
            }
        }
        return null
    }

    fun toThumbnailUrl(url: String): String = rewriteSpec(url, THUMBNAIL_SPEC)

    fun toOriginalUrl(url: String): String = rewriteSpec(url, ORIGINAL_SPEC)

    fun resolveImageReferer(url: String): String? {
        val clean = url.trim()
        if (clean.isEmpty()) return null
        if (!clean.contains("qq.com", ignoreCase = true) && !clean.contains("qpic.cn", ignoreCase = true)) {
            return null
        }
        val uri = runCatching { URI(clean) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        val path = uri.rawPath.orEmpty().lowercase(Locale.US)
        val isQzoneCdn = host == "group.store.qq.com" ||
            host == "photo.store.qq.com" ||
            host.endsWith(".photo.store.qq.com") ||
            host == "photo.qzone.qq.com" ||
            host.endsWith(".photo.qzone.qq.com") ||
            (host.endsWith(".qpic.cn") &&
                (path.startsWith("/psc") || path.startsWith("/psb") || path.startsWith("/mrms")))
        return if (isQzoneCdn) "https://h5.qzone.qq.com/" else null
    }

    fun toHttpFallbackOnSslError(url: String): String? {
        val clean = url.trim()
        if (!clean.startsWith("https://", ignoreCase = true)) return null
        if (!clean.contains("qq.com", ignoreCase = true) &&
            !clean.contains("qpic.cn", ignoreCase = true) &&
            !clean.contains("gtimg.cn", ignoreCase = true)
        ) {
            return null
        }
        val uri = runCatching { URI(clean) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        val isQqPhotoHost = host == "photo.store.qq.com" ||
            host.endsWith(".photo.store.qq.com") ||
            host == "group.store.qq.com" ||
            host == "photo.qzone.qq.com" ||
            host.endsWith(".photo.qzone.qq.com") ||
            host == "qpic.cn" ||
            host.endsWith(".qpic.cn") ||
            host == "gtimg.cn" ||
            host.endsWith(".gtimg.cn")
        return if (isQqPhotoHost) "http://" + clean.substring(8) else null
    }

    private fun rewriteSpec(url: String, targetSpec: String): String {
        val clean = url.trim()
        if (clean.isEmpty()) return url
        if (BridgeJsonMapper.extractNtPicParams(clean) != null) {
            return rewriteNtQuerySpec(clean, targetSpec)
        }
        if (isLegacyQpicChatImageUrl(clean)) {
            return rewriteLegacyQpicPathSpec(clean, targetSpec)
        }
        return url
    }

    private fun isLegacyQpicChatImageUrl(url: String): Boolean {
        if (!url.contains("qpic.cn", ignoreCase = true)) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        val path = uri.rawPath ?: return false
        val isSupportedPath = (host == "gchat.qpic.cn" && path.startsWith("/gchatpic_new/")) ||
            (host == "c2cpicdw.qpic.cn" && path.startsWith("/offpic_new/"))
        if (!isSupportedPath) return false
        return LEGACY_QPIC_SPEC_REGEX.containsMatchIn(path)
    }

    private fun rewriteNtQuerySpec(url: String, targetSpec: String): String {
        val hashIdx = url.indexOf('#')
        val withoutFragment = if (hashIdx >= 0) url.substring(0, hashIdx) else url
        val fragment = if (hashIdx >= 0) url.substring(hashIdx) else ""
        val qIdx = withoutFragment.indexOf('?')
        if (qIdx < 0) return url
        val base = withoutFragment.substring(0, qIdx)
        val rawQuery = withoutFragment.substring(qIdx + 1)
        val parts = if (rawQuery.isEmpty()) emptyList() else rawQuery.split('&')
        var replaced = false
        val nextParts = parts.mapNotNull { part ->
            if (part.isEmpty()) return@mapNotNull null
            val eq = part.indexOf('=')
            val key = if (eq >= 0) part.substring(0, eq) else part
            if (key.equals("spec", ignoreCase = true)) {
                if (!replaced) {
                    replaced = true
                    "spec=$targetSpec"
                } else {
                    null
                }
            } else {
                part
            }
        }.toMutableList()
        if (!replaced) {
            nextParts.add("spec=$targetSpec")
        }
        return "$base?${nextParts.joinToString("&")}$fragment"
    }

    private fun rewriteLegacyQpicPathSpec(url: String, targetSpec: String): String {
        val hashIdx = url.indexOf('#')
        val withoutFragment = if (hashIdx >= 0) url.substring(0, hashIdx) else url
        val fragment = if (hashIdx >= 0) url.substring(hashIdx) else ""
        val qIdx = withoutFragment.indexOf('?')
        val pathPart = if (qIdx >= 0) withoutFragment.substring(0, qIdx) else withoutFragment
        val query = if (qIdx >= 0) withoutFragment.substring(qIdx) else ""
        val nextPath = LEGACY_QPIC_SPEC_REGEX.replace(pathPart, "/$targetSpec")
        return "$nextPath$query$fragment"
    }
}
