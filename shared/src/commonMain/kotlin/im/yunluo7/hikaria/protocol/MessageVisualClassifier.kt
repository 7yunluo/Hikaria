// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import java.util.Locale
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

    const val QQ_PIC_SUB_TYPE_NORMAL: Int = 0
    const val QQ_PIC_SUB_TYPE_STICKER: Int = 1

    /**
     * QQ NTQQ `picSubType` / OneBot `sub_type` values that denote stickers / animated faces
     * (0 = normal photo; 1 = custom/animated sticker; 2/3/4/7/8/9/10/13 = meme/sticker subtypes).
     */
    private val QQ_STICKER_PIC_SUB_TYPES: Set<Int> = setOf(1, 2, 3, 4, 7, 8, 9, 10, 13)

    private val QQ_STICKER_SUMMARY_MARKERS: Set<String> = setOf(
        "[动画表情]",
        "[動畫表情]",
        "[表情]",
        "[表情包]",
        "[动画表情包]",
        "[動畫表情包]",
        "[贴图]",
        "[貼圖]",
        "[商城表情]",
        "[原创表情]",
        "[原創表情]",
        "[大表情]",
        "[超级表情]",
        "[超級表情]",
        "[魔法表情]",
        "[sticker]",
        "[emoji]",
        "[face]",
        "[bface]",
        "[mface]",
    )

    private val QQ_NORMAL_PHOTO_SUMMARY_MARKERS: Set<String> = setOf(
        "[图片]",
        "[圖片]",
        "[image]",
        "[photo]",
    )

    private val STICKER_URL_MARKERS = listOf(
        "gxh.vip.qq.com/club/item/",
        "imgcache.qq.com/club/item/",
        "vip.qq.com/club/item/",
        "/club/item/parcel/",
        "p.qpic.cn/qqshow/",
        "qzonestyle.gtimg.cn/qzone/em/",
    )

    fun isStickerPicSubType(picSubType: Int?): Boolean =
        picSubType != null && picSubType in QQ_STICKER_PIC_SUB_TYPES

    fun isQqStickerSummary(summary: String?): Boolean {
        val clean = summary?.trim()?.lowercase(Locale.ROOT) ?: return false
        return clean.isNotEmpty() && clean in QQ_STICKER_SUMMARY_MARKERS
    }

    fun isQqNormalPhotoSummary(summary: String?): Boolean {
        val clean = summary?.trim()?.lowercase(Locale.ROOT) ?: return false
        return clean.isNotEmpty() && clean in QQ_NORMAL_PHOTO_SUMMARY_MARKERS
    }

    fun isExplicitQqPhoto(file: MessageFile): Boolean {
        if (!file.isImage) return false
        if (file.isFace) return false
        if (isStickerPicSubType(file.picSubType)) return false
        if (isQqStickerSummary(file.summary)) return false
        val lowerUrl = file.url.lowercase(Locale.ROOT)
        if (STICKER_URL_MARKERS.any { lowerUrl.contains(it) }) return false
        return file.picSubType == QQ_PIC_SUB_TYPE_NORMAL || isQqNormalPhotoSummary(file.summary)
    }

    fun isDeclaredSticker(file: MessageFile): Boolean {
        if (!file.isImage) return false
        if (file.isFace) return true
        if (isStickerPicSubType(file.picSubType)) return true
        if (isQqStickerSummary(file.summary)) return true
        val lowerUrl = file.url.lowercase(Locale.ROOT)
        if (STICKER_URL_MARKERS.any { lowerUrl.contains(it) }) {
            return true
        }
        if (isExplicitQqPhoto(file)) {
            return false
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
        if (isExplicitQqPhoto(file)) return false
        return MediaVisualMetaCache.get(cacheKey, file.url)?.isSticker == true
    }

    fun isMessageFileSticker(
        message: Message,
        file: MessageFile,
        cacheKey: String? = null,
    ): Boolean {
        if (!file.isImage) return false
        if (isEffectiveSticker(file, cacheKey)) return true
        if (isExplicitQqPhoto(file)) return false
        val imageCount = message.files.count { it.isImage }
        return imageCount == 1 && isQqStickerSummary(message.content)
    }

    fun classifyMessageFile(
        file: MessageFile,
        decodedWidth: Int? = null,
        decodedHeight: Int? = null,
        isAnimated: Boolean = false,
    ): ImageVisualKind {
        if (!file.isImage) return ImageVisualKind.PHOTO
        if (isDeclaredSticker(file)) return ImageVisualKind.STICKER
        if (isExplicitQqPhoto(file)) return ImageVisualKind.PHOTO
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

    /**
     * Preserves locally-known rich file metadata (such as QQ sticker flags `isFace`/`picSubType`,
     * summaries, decoded dimensions, durations, and voice waveforms) when a fresher copy of the
     * same message arrives from the bridge without those fields.
     */
    fun preserveRichFileMetadata(incoming: Message, existing: Message): Message {
        if (incoming.files.isEmpty() || existing.files.isEmpty()) return incoming
        var changed = false
        val mergedFiles = incoming.files.mapIndexed { idx, file ->
            val matchedExisting = findMatchingFile(idx, file, incoming.files.size, existing.files)
                ?: return@mapIndexed file
            val mergedIsFace = file.isFace || matchedExisting.isFace
            val mergedPicSubType = when {
                isStickerPicSubType(file.picSubType) -> file.picSubType
                isStickerPicSubType(matchedExisting.picSubType) -> matchedExisting.picSubType
                mergedIsFace -> QQ_PIC_SUB_TYPE_STICKER
                file.picSubType != null -> file.picSubType
                matchedExisting.picSubType != null -> matchedExisting.picSubType
                else -> null
            }
            val mergedSummary = file.summary?.takeIf { it.isNotBlank() } ?: matchedExisting.summary
            val mergedWidth = file.width?.takeIf { it > 0 } ?: matchedExisting.width
            val mergedHeight = file.height?.takeIf { it > 0 } ?: matchedExisting.height
            val mergedDuration = file.durationSec ?: matchedExisting.durationSec
            val mergedWaveform = file.waveform.ifEmpty { matchedExisting.waveform }
            if (mergedIsFace == file.isFace &&
                mergedPicSubType == file.picSubType &&
                mergedSummary == file.summary &&
                mergedWidth == file.width &&
                mergedHeight == file.height &&
                mergedDuration == file.durationSec &&
                mergedWaveform == file.waveform
            ) {
                file
            } else {
                changed = true
                file.copy(
                    isFace = mergedIsFace,
                    picSubType = mergedPicSubType,
                    summary = mergedSummary,
                    width = mergedWidth,
                    height = mergedHeight,
                    durationSec = mergedDuration,
                    waveform = mergedWaveform,
                )
            }
        }
        return if (changed) incoming.copy(files = mergedFiles) else incoming
    }

    private fun findMatchingFile(
        index: Int,
        file: MessageFile,
        incomingSize: Int,
        existingFiles: List<MessageFile>,
    ): MessageFile? {
        if (incomingSize == existingFiles.size) {
            val byIndex = existingFiles.getOrNull(index)
            if (byIndex != null && byIndex.isImage == file.isImage && byIndex.isVideo == file.isVideo && byIndex.isAudio == file.isAudio) {
                return byIndex
            }
        }
        if (!file.fid.isNullOrBlank()) {
            existingFiles.firstOrNull { it.fid == file.fid }?.let { return it }
        }
        val ntId = BridgeJsonMapper.extractNtFileId(file.url)
        if (ntId != null) {
            existingFiles.firstOrNull { BridgeJsonMapper.extractNtFileId(it.url) == ntId }?.let { return it }
        }
        if (file.order != null) {
            existingFiles.firstOrNull { it.order == file.order && it.isImage == file.isImage }?.let { return it }
        }
        if (file.url.isNotBlank()) {
            existingFiles.firstOrNull { it.url == file.url }?.let { return it }
        }
        if (incomingSize == 1 && existingFiles.size == 1 && existingFiles[0].isImage == file.isImage) {
            return existingFiles[0]
        }
        return null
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
