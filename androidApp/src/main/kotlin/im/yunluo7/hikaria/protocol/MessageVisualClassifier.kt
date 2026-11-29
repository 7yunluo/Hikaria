// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.MessageFile
import java.util.concurrent.ConcurrentHashMap

enum class ImageVisualKind {
    PHOTO,
    STICKER,
}

data class MediaDisplaySize(
    val widthDp: Float,
    val heightDp: Float,
    val isLongImage: Boolean,
)

data class DecodedMediaMeta(
    val width: Int,
    val height: Int,
    val isAnimated: Boolean,
    val isSticker: Boolean,
    val durationMs: Long = 0L,
)

object MediaVisualMetaCache {
    private const val MAX_ENTRIES = 2000
    private val map = ConcurrentHashMap<String, DecodedMediaMeta>()

    fun put(cacheKey: String?, url: String?, meta: DecodedMediaMeta) {
        if (meta.width <= 0 || meta.height <= 0) return
        if (map.size > MAX_ENTRIES) {
            var removed = 0
            val it = map.keys.iterator()
            while (it.hasNext() && removed < 400) {
                it.next()
                it.remove()
                removed++
            }
        }
        cacheKey?.takeIf { it.isNotBlank() }?.let { map["k:$it"] = meta }
        url?.takeIf { it.isNotBlank() }?.let { map["u:$it"] = meta }
    }

    fun get(cacheKey: String?, url: String?): DecodedMediaMeta? {
        cacheKey?.takeIf { it.isNotBlank() }?.let { k ->
            map["k:$k"]?.let { return it }
        }
        url?.takeIf { it.isNotBlank() }?.let { u ->
            map["u:$u"]?.let { return it }
        }
        return null
    }

    fun alias(fromKey: String?, fromUrl: String?, toKey: String?, toUrl: String?) {
        val existing = get(fromKey, fromUrl) ?: return
        put(toKey, toUrl, existing)
    }

    fun clear() {
        map.clear()
    }
}

object MessageVisualClassifier {

    private val STICKER_URL_MARKERS = listOf(
        "gxh.vip.qq.com/club/item/",
        "imgcache.qq.com/club/item/",
        "vip.qq.com/club/item/",
        "/club/item/parcel/",
        "p.qpic.cn/qqshow/",
    )

    fun isDeclaredSticker(file: MessageFile): Boolean {
        if (!file.isImage) return false
        if (file.isFace) return true
        val lowerUrl = file.url.lowercase()
        if (STICKER_URL_MARKERS.any { lowerUrl.contains(it) }) {
            return true
        }
        val w = file.width?.takeIf { it > 0 }
        val h = file.height?.takeIf { it > 0 }
        val isGif = file.type.equals("image/gif", ignoreCase = true) ||
            file.name?.endsWith(".gif", ignoreCase = true) == true
        if (isGif) {
            return w == null || h == null || maxOf(w, h) <= 640
        }
        val isWebp = file.type.equals("image/webp", ignoreCase = true)
        if (isWebp && w != null && h != null && maxOf(w, h) <= 512) {
            return true
        }
        return false
    }

    fun isEffectiveSticker(file: MessageFile, cacheKey: String? = null): Boolean {
        if (!file.isImage) return false
        if (isDeclaredSticker(file)) return true
        return MediaVisualMetaCache.get(cacheKey, file.url)?.isSticker == true
    }

    fun classifyMessageFile(
        file: MessageFile,
        decodedWidth: Int? = null,
        decodedHeight: Int? = null,
        isAnimated: Boolean = false,
    ): ImageVisualKind {
        if (!file.isImage) return ImageVisualKind.PHOTO
        if (isDeclaredSticker(file)) return ImageVisualKind.STICKER
        val w = decodedWidth?.takeIf { it > 0 } ?: file.width?.takeIf { it > 0 }
        val h = decodedHeight?.takeIf { it > 0 } ?: file.height?.takeIf { it > 0 }
        if (isAnimated) {
            return if (w == null || h == null || maxOf(w, h) <= 640) {
                ImageVisualKind.STICKER
            } else {
                ImageVisualKind.PHOTO
            }
        }
        return ImageVisualKind.PHOTO
    }

    fun computePhotoDisplaySize(
        aspectRatio: Float?,
        maxWidthDp: Float = 260f,
        maxHeightDp: Float = 310f,
        minWidthDp: Float = 88f,
        minHeightDp: Float = 52f,
    ): MediaDisplaySize {
        if (aspectRatio == null || !aspectRatio.isFinite() || aspectRatio <= 0f) {
            return MediaDisplaySize(220f, 165f, isLongImage = false)
        }
        val isLongImage = aspectRatio < 0.40f || aspectRatio > 2.60f
        val w: Float
        val h: Float
        if (aspectRatio >= 1f) {
            w = maxWidthDp
            h = (maxWidthDp / aspectRatio).coerceIn(minHeightDp, maxHeightDp)
        } else {
            h = (maxWidthDp / aspectRatio).coerceAtMost(maxHeightDp)
            w = (h * aspectRatio).coerceIn(minWidthDp, maxWidthDp)
        }
        return MediaDisplaySize(widthDp = w, heightDp = h, isLongImage = isLongImage)
    }

    fun computeStickerDisplaySize(
        aspectRatio: Float?,
        maxDimDp: Float = 148f,
        minDimDp: Float = 72f,
    ): MediaDisplaySize {
        if (aspectRatio == null || !aspectRatio.isFinite() || aspectRatio <= 0f) {
            return MediaDisplaySize(136f, 136f, isLongImage = false)
        }
        val clamped = aspectRatio.coerceIn(0.45f, 2.2f)
        val w: Float
        val h: Float
        if (clamped >= 1f) {
            w = maxDimDp
            h = (maxDimDp / clamped).coerceIn(minDimDp, maxDimDp)
        } else {
            h = maxDimDp
            w = (maxDimDp * clamped).coerceIn(minDimDp, maxDimDp)
        }
        return MediaDisplaySize(widthDp = w, heightDp = h, isLongImage = false)
    }

    fun computeVideoDisplaySize(
        aspectRatio: Float?,
        maxWidthDp: Float = 260f,
        maxHeightDp: Float = 320f,
        minWidthDp: Float = 148f,
        minHeightDp: Float = 110f,
    ): MediaDisplaySize {
        if (aspectRatio == null || !aspectRatio.isFinite() || aspectRatio <= 0f) {
            return MediaDisplaySize(240f, 150f, isLongImage = false)
        }
        val clamped = aspectRatio.coerceIn(0.42f, 2.2f)
        val w: Float
        val h: Float
        if (clamped >= 1f) {
            w = maxWidthDp
            h = (maxWidthDp / clamped).coerceIn(minHeightDp, maxHeightDp)
        } else {
            h = (maxWidthDp / clamped).coerceAtMost(maxHeightDp)
            w = (h * clamped).coerceIn(minWidthDp, maxWidthDp)
        }
        return MediaDisplaySize(widthDp = w, heightDp = h, isLongImage = false)
    }
}
