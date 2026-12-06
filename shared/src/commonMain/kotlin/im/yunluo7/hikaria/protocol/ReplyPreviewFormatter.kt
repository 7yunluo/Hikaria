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

    private val MULTILINE_WHITESPACE_REGEX = Regex("""\s+""")

    fun enrich(reply: ReplyPreview, originalMessage: Message?): ReplyPreview {
        if (originalMessage == null) return reply
        if (originalMessage.deleted && !reply.deleted) {
            return reply.copy(
                deleted = true,
                content = "",
                files = emptyList(),
                code = null,
            )
        }
        return reply.copy(
            username = reply.username.ifBlank { originalMessage.username },
            senderId = reply.senderId ?: originalMessage.senderId.takeIf { it != 0L },
            content = reply.content.ifBlank { originalMessage.content },
            files = if (reply.files.isNotEmpty()) reply.files else originalMessage.files,
            code = reply.code?.takeIf { it.isNotBlank() } ?: originalMessage.code,
        )
    }

    fun resolve(reply: ReplyPreview): ReplyDisplayInfo {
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
            val imageFiles = effectiveFiles.filter { it.isImage }
            if (imageFiles.isNotEmpty()) {
                val isSticker = effectiveFiles.all { it.isImage && MessageVisualClassifier.isDeclaredSticker(it) }
                val firstImage = imageFiles.first()
                val customSummary = imageFiles.firstOrNull { !it.summary.isNullOrBlank() }?.summary?.trim()
                    ?.takeIf { it != "[图片]" && it != "[表情]" && it != "[动画表情]" }
                val text = when {
                    plainText.isNotEmpty() -> plainText
                    customSummary != null -> if (imageFiles.size > 1) "$customSummary ×${imageFiles.size}" else customSummary
                    isSticker -> "表情"
                    imageFiles.size > 1 -> "图片 ×${imageFiles.size}"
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

    private fun normalizeSingleLine(raw: String): String =
        raw.replace(MULTILINE_WHITESPACE_REGEX, " ").trim()
}
