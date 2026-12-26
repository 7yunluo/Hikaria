// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.ui.media.DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.sanitizeChatMediaPreviewScale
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

data class AlbumGridDisplayMetrics(
    val gridWidthDp: Float,
    val twoPhotoRowHeightDp: Float,
    val topFullRowHeightDp: Float,
    val pairRowHeightDp: Float,
)

data class DecodedMediaMeta(
    val width: Int,
    val height: Int,
    val isAnimated: Boolean,
    val isSticker: Boolean,
    val durationMs: Long = 0L,
)

object MediaVisualMetaCache {
    private const val MAX_ENTRIES = 1000
    private val byKey = ConcurrentHashMap<String, DecodedMediaMeta>(128)
    private val byUrl = ConcurrentHashMap<String, DecodedMediaMeta>(128)

    private fun trimIfNeeded(target: ConcurrentHashMap<String, DecodedMediaMeta>) {
        if (target.size <= MAX_ENTRIES) return
        var removed = 0
        val it = target.keys.iterator()
        while (it.hasNext() && removed < 200) {
            it.next()
            it.remove()
            removed++
        }
    }

    fun put(cacheKey: String?, url: String?, meta: DecodedMediaMeta) {
        if (meta.width <= 0 || meta.height <= 0) return
        if (!cacheKey.isNullOrBlank()) {
            trimIfNeeded(byKey)
            byKey[cacheKey] = meta
        }
        if (!url.isNullOrBlank()) {
            trimIfNeeded(byUrl)
            byUrl[url] = meta
        }
    }

    fun get(cacheKey: String?, url: String?): DecodedMediaMeta? {
        if (!cacheKey.isNullOrBlank()) {
            byKey[cacheKey]?.let { return it }
        }
        if (!url.isNullOrBlank()) {
            byUrl[url]?.let { return it }
        }
        return null
    }

    fun alias(fromKey: String?, fromUrl: String?, toKey: String?, toUrl: String?) {
        val existing = get(fromKey, fromUrl) ?: return
        put(toKey, toUrl, existing)
    }

    fun clear() {
        byKey.clear()
        byUrl.clear()
    }
}

object MessageVisualClassifier {

    const val QQ_PIC_SUB_TYPE_NORMAL: Int = 0
    const val QQ_PIC_SUB_TYPE_STICKER: Int = 1

    /**
     * Bitmask of QQ NTQQ `picSubType` / OneBot `sub_type` values that denote stickers / animated faces:
     * 1, 2, 3, 4, 7, 8, 9, 10, 13 (0 = normal photo).
     */
    private const val QQ_STICKER_PIC_SUB_TYPE_MASK: Int =
        (1 shl 1) or (1 shl 2) or (1 shl 3) or (1 shl 4) or
            (1 shl 7) or (1 shl 8) or (1 shl 9) or (1 shl 10) or (1 shl 13)

    private val QQ_STICKER_SUMMARY_MARKERS: Set<String> = hashSetOf(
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

    private val QQ_NORMAL_PHOTO_SUMMARY_MARKERS: Set<String> = hashSetOf(
        "[图片]",
        "[圖片]",
        "[image]",
        "[photo]",
    )

    private val STICKER_URL_MARKERS = arrayOf(
        "gxh.vip.qq.com/club/item/",
        "imgcache.qq.com/club/item/",
        "vip.qq.com/club/item/",
        "/club/item/parcel/",
        "p.qpic.cn/qqshow/",
        "qzonestyle.gtimg.cn/qzone/em/",
    )

    fun isStickerPicSubType(picSubType: Int?): Boolean =
        picSubType != null && picSubType in 1..30 && ((QQ_STICKER_PIC_SUB_TYPE_MASK ushr picSubType) and 1) != 0

    private fun extractNormalizedBracketMarker(summary: String?): String? {
        if (summary == null || summary.length < 4) return null
        var start = 0
        var end = summary.length - 1
        while (start <= end && summary[start].isWhitespace()) start++
        while (end >= start && summary[end].isWhitespace()) end--
        val trimmedLen = end - start + 1
        if (trimmedLen !in 4..10) return null
        if (summary[start] != '[' || summary[end] != ']') return null
        var hasUpperAscii = false
        for (i in (start + 1) until end) {
            val ch = summary[i]
            if (ch in 'A'..'Z') {
                hasUpperAscii = true
                break
            }
        }
        val slice = if (start == 0 && end == summary.lastIndex) summary else summary.substring(start, end + 1)
        return if (hasUpperAscii) slice.lowercase(Locale.ROOT) else slice
    }

    fun isQqStickerSummary(summary: String?): Boolean {
        val marker = extractNormalizedBracketMarker(summary) ?: return false
        return marker in QQ_STICKER_SUMMARY_MARKERS
    }

    fun isQqNormalPhotoSummary(summary: String?): Boolean {
        val marker = extractNormalizedBracketMarker(summary) ?: return false
        return marker in QQ_NORMAL_PHOTO_SUMMARY_MARKERS
    }

    private fun hasStickerUrlMarker(url: String): Boolean {
        if (url.length < 18) return false
        for (marker in STICKER_URL_MARKERS) {
            if (url.contains(marker, ignoreCase = true)) return true
        }
        return false
    }

    // Single-pass classification helper eliminating duplicate URL scans across isDeclaredSticker / isExplicitQqPhoto / isEffectiveSticker.
    // Returns: 1 = declared sticker, -1 = explicit QQ photo, 0 = indeterminate.
    private fun classifyDeclaredState(file: MessageFile): Int {
        if (!file.isImage) return 0
        if (file.isFace) return 1
        if (isStickerPicSubType(file.picSubType)) return 1
        if (isQqStickerSummary(file.summary)) return 1
        if (hasStickerUrlMarker(file.url)) return 1
        if (file.picSubType == QQ_PIC_SUB_TYPE_NORMAL || isQqNormalPhotoSummary(file.summary)) {
            return -1
        }
        val w = file.width?.takeIf { it > 0 }
        val h = file.height?.takeIf { it > 0 }
        val isGif = file.type.equals("image/gif", ignoreCase = true) ||
            file.name?.endsWith(".gif", ignoreCase = true) == true
        if (isGif) {
            return if (w == null || h == null || maxOf(w, h) <= 640) 1 else 0
        }
        val isWebp = file.type.equals("image/webp", ignoreCase = true)
        if (isWebp && w != null && h != null && maxOf(w, h) <= 512) {
            return 1
        }
        return 0
    }

    fun isExplicitQqPhoto(file: MessageFile): Boolean {
        if (!file.isImage || file.isFace) return false
        if (isStickerPicSubType(file.picSubType)) return false
        if (isQqStickerSummary(file.summary)) return false
        if (hasStickerUrlMarker(file.url)) return false
        return file.picSubType == QQ_PIC_SUB_TYPE_NORMAL || isQqNormalPhotoSummary(file.summary)
    }

    fun isDeclaredSticker(file: MessageFile): Boolean = classifyDeclaredState(file) == 1

    fun isEffectiveSticker(file: MessageFile, cacheKey: String? = null): Boolean {
        if (!file.isImage) return false
        return when (classifyDeclaredState(file)) {
            1 -> true
            -1 -> false
            else -> MediaVisualMetaCache.get(cacheKey, file.url)?.isSticker == true
        }
    }

    fun isMessageFileSticker(
        message: Message,
        file: MessageFile,
        cacheKey: String? = null,
    ): Boolean {
        if (!file.isImage) return false
        when (classifyDeclaredState(file)) {
            1 -> return true
            -1 -> return false
        }
        if (MediaVisualMetaCache.get(cacheKey, file.url)?.isSticker == true) return true
        var imageCount = 0
        for (f in message.files) {
            if (f.isImage) {
                imageCount++
                if (imageCount > 1) return false
            }
        }
        return imageCount == 1 && isQqStickerSummary(message.content)
    }

    fun classifyMessageFile(
        file: MessageFile,
        decodedWidth: Int? = null,
        decodedHeight: Int? = null,
        isAnimated: Boolean = false,
    ): ImageVisualKind {
        if (!file.isImage) return ImageVisualKind.PHOTO
        when (classifyDeclaredState(file)) {
            1 -> return ImageVisualKind.STICKER
            -1 -> return ImageVisualKind.PHOTO
        }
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
        var existingNtIds: Array<String?>? = null
        var changed = false
        val mergedFiles = incoming.files.mapIndexed { idx, file ->
            val matchedExisting = findMatchingFile(
                index = idx,
                file = file,
                incomingSize = incoming.files.size,
                existingFiles = existing.files,
                existingNtIdsProvider = {
                    existingNtIds ?: Array(existing.files.size) { i ->
                        BridgeJsonMapper.extractNtFileId(existing.files[i].url)
                    }.also { existingNtIds = it }
                },
            ) ?: return@mapIndexed file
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

    private inline fun findMatchingFile(
        index: Int,
        file: MessageFile,
        incomingSize: Int,
        existingFiles: List<MessageFile>,
        existingNtIdsProvider: () -> Array<String?>,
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
            val ntIds = existingNtIdsProvider()
            for (i in ntIds.indices) {
                if (ntIds[i] == ntId) return existingFiles[i]
            }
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
        previewScale: Float = DEFAULT_CHAT_MEDIA_PREVIEW_SCALE,
    ): MediaDisplaySize {
        val scale = sanitizeChatMediaPreviewScale(previewScale)
        val scaledMaxWidth = maxWidthDp * scale
        val scaledMaxHeight = maxHeightDp * scale
        val scaledMinWidth = (minWidthDp * scale).coerceAtMost(scaledMaxWidth)
        val scaledMinHeight = (minHeightDp * scale).coerceAtMost(scaledMaxHeight)
        if (aspectRatio == null || !aspectRatio.isFinite() || aspectRatio <= 0f) {
            return MediaDisplaySize(220f * scale, 165f * scale, isLongImage = false)
        }
        val isLongImage = aspectRatio < 0.40f || aspectRatio > 2.60f
        val w: Float
        val h: Float
        if (aspectRatio >= 1f) {
            w = scaledMaxWidth
            h = (scaledMaxWidth / aspectRatio).coerceIn(scaledMinHeight, scaledMaxHeight)
        } else {
            h = (scaledMaxWidth / aspectRatio).coerceAtMost(scaledMaxHeight)
            w = (h * aspectRatio).coerceIn(scaledMinWidth, scaledMaxWidth)
        }
        return MediaDisplaySize(widthDp = w, heightDp = h, isLongImage = isLongImage)
    }

    fun computeStickerDisplaySize(
        aspectRatio: Float?,
        maxDimDp: Float = 148f,
        minDimDp: Float = 72f,
        previewScale: Float = DEFAULT_CHAT_MEDIA_PREVIEW_SCALE,
    ): MediaDisplaySize {
        val scale = sanitizeChatMediaPreviewScale(previewScale)
        val scaledMaxDim = maxDimDp * scale
        val scaledMinDim = (minDimDp * scale).coerceAtMost(scaledMaxDim)
        if (aspectRatio == null || !aspectRatio.isFinite() || aspectRatio <= 0f) {
            val fallbackDim = minOf(136f, maxDimDp).coerceAtLeast(minDimDp.coerceAtMost(maxDimDp)) * scale
            return MediaDisplaySize(fallbackDim, fallbackDim, isLongImage = false)
        }
        val clamped = aspectRatio.coerceIn(0.45f, 2.2f)
        val w: Float
        val h: Float
        if (clamped >= 1f) {
            w = scaledMaxDim
            h = (scaledMaxDim / clamped).coerceIn(scaledMinDim, scaledMaxDim)
        } else {
            h = scaledMaxDim
            w = (scaledMaxDim * clamped).coerceIn(scaledMinDim, scaledMaxDim)
        }
        return MediaDisplaySize(widthDp = w, heightDp = h, isLongImage = false)
    }

    fun computeAlbumGridDisplayMetrics(
        previewScale: Float = DEFAULT_CHAT_MEDIA_PREVIEW_SCALE,
    ): AlbumGridDisplayMetrics {
        val scale = sanitizeChatMediaPreviewScale(previewScale)
        return AlbumGridDisplayMetrics(
            gridWidthDp = 260f * scale,
            twoPhotoRowHeightDp = 160f * scale,
            topFullRowHeightDp = 148f * scale,
            pairRowHeightDp = 129f * scale,
        )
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
