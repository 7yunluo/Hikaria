// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview

enum class ReplyMediaKind {
    NONE,
    IMAGE,
    STICKER,
    VIDEO,
    AUDIO,
    FILE,
    FORWARD,
    CARD,
    FACE,
}

@Immutable
data class ReplyDisplayInfo(
    val username: String,
    val text: String,
    val mediaKind: ReplyMediaKind = ReplyMediaKind.NONE,
    val thumbnailFile: MessageFile? = null,
    val thumbnailUrl: String? = null,
    val isStickerThumbnail: Boolean = false,
) {
    val hasThumbnail: Boolean get() = mediaKind != ReplyMediaKind.NONE
}

object ReplyPreviewFormatter {

    private val resolveCache = BoundedLruCache<ReplyPreview, ReplyDisplayInfo>(
        maxEntries = 256,
        maxWeightBytes = 512L * 1024L,
        weightOf = { k, v ->
            160L + estimateStringBytes(k.content) + estimateStringBytes(k.code) +
                estimateStringBytes(v.text) + k.files.size.toLong() * 192L
        },
    )

    internal fun trimCaches(aggressive: Boolean) {
        resolveCache.trim(aggressive)
    }

    fun enrich(reply: ReplyPreview, originalMessage: Message?): ReplyPreview {
        if (originalMessage == null) return reply
        if (originalMessage.deleted || reply.deleted) {
            if (reply.deleted && reply.content.isEmpty() && reply.files.isEmpty() && reply.code == null) {
                return reply
            }
            return reply.copy(
                deleted = true,
                content = "",
                files = emptyList(),
                code = null,
            )
        }
        val resolvedUsername = when {
            reply.username.isBlank() -> originalMessage.username
            reply.username == originalMessage.username -> originalMessage.username
            else -> reply.username
        }
        val resolvedSenderId = reply.senderId ?: originalMessage.senderId.takeIf { it != 0L }
        val resolvedContent = when {
            reply.content.isBlank() -> originalMessage.content
            reply.content == originalMessage.content -> originalMessage.content
            else -> reply.content
        }
        val resolvedFiles = when {
            reply.files.isEmpty() -> originalMessage.files
            reply.files == originalMessage.files -> originalMessage.files
            else -> reply.files
        }
        val replyCode = reply.code?.takeIf { it.isNotBlank() }
        val origCode = originalMessage.code
        val resolvedCode = when {
            replyCode == null -> origCode
            origCode != null && replyCode == origCode -> origCode
            else -> replyCode
        }
        if (resolvedUsername === reply.username &&
            resolvedSenderId == reply.senderId &&
            resolvedContent === reply.content &&
            resolvedFiles === reply.files &&
            resolvedCode === reply.code
        ) {
            return reply
        }
        return reply.copy(
            username = resolvedUsername,
            senderId = resolvedSenderId,
            content = resolvedContent,
            files = resolvedFiles,
            code = resolvedCode,
        )
    }

    fun resolve(reply: ReplyPreview): ReplyDisplayInfo {
        if (reply.content.length <= 2048 && (reply.code == null || reply.code.length <= 4096)) {
            return resolveCache.getOrPut(reply) { resolveUncached(reply) }
        }
        return resolveUncached(reply)
    }

    private fun resolveUncached(reply: ReplyPreview): ReplyDisplayInfo {
        val displayUsername = reply.username.trim().ifBlank {
            reply.senderId?.takeIf { it != 0L }?.toString() ?: "未知用户"
        }
        if (reply.deleted) {
            return ReplyDisplayInfo(
                username = displayUsername,
                text = "原消息已撤回",
                mediaKind = ReplyMediaKind.NONE,
            )
        }

        val forwardCard = MessageFormatter.parseForwardCard(reply.content, reply.code)
        val richCard = if (forwardCard == null) {
            MessageFormatter.parseRichCard(reply.content, reply.code)
        } else {
            null
        }
        val plainText = normalizeSingleLine(MessageFormatter.toPlainPreviewText(reply.content, reply.code))
        val effectiveFiles = MessageFormatter.filterRedundantCardFiles(reply.files, richCard)

        if (effectiveFiles.isNotEmpty()) {
            var firstImage: MessageFile? = null
            var imageCount = 0
            var allImagesAreStickers = true
            var customSummary: String? = null
            for (file in effectiveFiles) {
                if (file.isImage) {
                    if (firstImage == null) firstImage = file
                    imageCount++
                    if (allImagesAreStickers && !MessageVisualClassifier.isDeclaredSticker(file)) {
                        allImagesAreStickers = false
                    }
                    if (customSummary == null && !file.summary.isNullOrBlank()) {
                        val trimmedSummary = file.summary.trim()
                        if (trimmedSummary != "[图片]" && trimmedSummary != "[表情]" && trimmedSummary != "[动画表情]") {
                            customSummary = trimmedSummary
                        }
                    }
                } else {
                    allImagesAreStickers = false
                }
            }
            if (firstImage != null) {
                val isSticker = allImagesAreStickers
                val text = when {
                    plainText.isNotEmpty() -> plainText
                    customSummary != null -> if (imageCount > 1) "$customSummary ×$imageCount" else customSummary
                    isSticker -> "表情"
                    imageCount > 1 -> "图片 ×$imageCount"
                    else -> "图片"
                }
                return ReplyDisplayInfo(
                    username = displayUsername,
                    text = text,
                    mediaKind = if (isSticker) ReplyMediaKind.STICKER else ReplyMediaKind.IMAGE,
                    thumbnailFile = firstImage,
                    isStickerThumbnail = isSticker,
                )
            }

            val videoFile = effectiveFiles.firstOrNull { it.isVideo }
            if (videoFile != null) {
                return ReplyDisplayInfo(
                    username = displayUsername,
                    text = plainText.ifBlank { "视频" },
                    mediaKind = ReplyMediaKind.VIDEO,
                    thumbnailFile = videoFile,
                )
            }

            val audioFile = effectiveFiles.firstOrNull { it.isAudio }
            if (audioFile != null) {
                val dur = audioFile.durationSec?.takeIf { it > 0 }
                val defaultLabel = if (dur != null) "语音 ${dur}″" else "语音"
                return ReplyDisplayInfo(
                    username = displayUsername,
                    text = plainText.ifBlank { defaultLabel },
                    mediaKind = ReplyMediaKind.AUDIO,
                    thumbnailFile = audioFile,
                )
            }

            val firstFile = effectiveFiles.first()
            val fileName = effectiveFiles.firstNotNullOfOrNull { it.name?.trim()?.takeIf { n -> n.isNotEmpty() } }
            val defaultLabel = if (fileName != null) "文件 · $fileName" else "文件"
            return ReplyDisplayInfo(
                username = displayUsername,
                text = plainText.ifBlank { defaultLabel },
                mediaKind = ReplyMediaKind.FILE,
                thumbnailFile = firstFile,
            )
        }

        if (forwardCard != null) {
            return ReplyDisplayInfo(
                username = displayUsername,
                text = plainText.ifBlank { "[${forwardCard.title}]" },
                mediaKind = ReplyMediaKind.FORWARD,
            )
        }

        if (richCard != null) {
            val fallbackTitle = richCard.title.ifBlank { "[${richCard.appLabel}]" }
            return ReplyDisplayInfo(
                username = displayUsername,
                text = plainText.ifBlank { fallbackTitle },
                mediaKind = ReplyMediaKind.CARD,
                thumbnailUrl = richCard.previewUrl,
            )
        }

        val standaloneFace = MessageFormatter.parseStandaloneFaceContent(reply.content)
        val firstFaceId = when (standaloneFace) {
            is StandaloneFaceContent.SuperEmoji -> standaloneFace.faceId
            is StandaloneFaceContent.Faces -> standaloneFace.faces.firstOrNull()?.id
            is StandaloneFaceContent.UnicodeEmojis -> null
            null -> null
        }
        val assetUri = firstFaceId?.let { QqFaceCatalog.assetUri(it) }
        if (assetUri != null) {
            return ReplyDisplayInfo(
                username = displayUsername,
                text = plainText.ifBlank { "[表情]" },
                mediaKind = ReplyMediaKind.FACE,
                thumbnailUrl = assetUri,
                isStickerThumbnail = true,
            )
        }

        return ReplyDisplayInfo(
            username = displayUsername,
            text = plainText.ifBlank { "[消息]" },
            mediaKind = ReplyMediaKind.NONE,
        )
    }

    private fun normalizeSingleLine(raw: String): String {
        val len = raw.length
        if (len == 0) return ""
        var start = 0
        while (start < len && raw[start].isWhitespace()) start++
        if (start == len) return ""
        var end = len - 1
        while (end > start && raw[end].isWhitespace()) end--
        // Fast scan: check if trimmed slice already has no non-space whitespace or consecutive spaces.
        var prevSpace = false
        var needsCollapse = false
        for (i in start..end) {
            val ch = raw[i]
            if (ch == ' ') {
                if (prevSpace) {
                    needsCollapse = true
                    break
                }
                prevSpace = true
            } else if (ch.isWhitespace()) {
                needsCollapse = true
                break
            } else {
                prevSpace = false
            }
        }
        if (!needsCollapse) {
            return if (start == 0 && end == len - 1) raw else raw.substring(start, end + 1)
        }
        val sb = StringBuilder(end - start + 1)
        var inWs = false
        for (i in start..end) {
            val ch = raw[i]
            if (ch.isWhitespace()) {
                if (!inWs) {
                    sb.append(' ')
                    inWs = true
                }
            } else {
                sb.append(ch)
                inWs = false
            }
        }
        return sb.toString()
    }
}
