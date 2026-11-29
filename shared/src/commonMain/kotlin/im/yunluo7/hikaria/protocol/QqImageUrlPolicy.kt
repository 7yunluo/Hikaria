// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.MediaCacheCategory
import java.net.URI
import java.util.Locale

object QqImageUrlPolicy {
    const val THUMBNAIL_SPEC = "720"
    const val ORIGINAL_SPEC = "0"

    private val LEGACY_QPIC_SPEC_REGEX = Regex("""/(0|720|198)$""")

    fun supportsThumbnailVariant(url: String): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        val lower = clean.lowercase(Locale.US)
        if (lower.startsWith("file://") ||
            lower.startsWith("content://") ||
            lower.startsWith("data:")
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
    ): Boolean {
        if (loadOriginalByDefault) return false
        if (category != MediaCacheCategory.PHOTOS) return false
        if (mimeType.equals("image/gif", ignoreCase = true)) return false
        if (fileName?.endsWith(".gif", ignoreCase = true) == true) return false
        return supportsThumbnailVariant(url)
    }

    fun toThumbnailUrl(url: String): String = rewriteSpec(url, THUMBNAIL_SPEC)

    fun toOriginalUrl(url: String): String = rewriteSpec(url, ORIGINAL_SPEC)

    fun resolveImageReferer(url: String): String? {
        val clean = url.trim()
        if (clean.isEmpty()) return null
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
