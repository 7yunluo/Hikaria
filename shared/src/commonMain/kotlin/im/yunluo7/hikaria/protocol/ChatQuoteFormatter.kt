// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.isRealQqSenderId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Immutable
data class QuoteReplyBlock(
    val username: String,
    val senderId: Long,
    val previewText: String,
)

@Immutable
data class QuoteMessageItem(
    val messageId: String,
    val message: Message,
    val displayText: String,
    val imageFiles: List<MessageFile>,
    val replyBlock: QuoteReplyBlock?,
    val isFallbackLabel: Boolean = false,
    val renderAsMarkdown: Boolean = false,
    val preferWideBubble: Boolean = false,
)

@Immutable
data class QuoteSenderGroup(
    val senderId: Long,
    val displayName: String,
    val avatarUrl: String,
    val isSelf: Boolean,
    val items: List<QuoteMessageItem>,
)

@Immutable
data class ChatQuoteModel(
    val groups: List<QuoteSenderGroup>,
    val messageCount: Int,
)

@Immutable
data class QuoteSliceSize(
    val width: Int,
    val height: Int,
)

@Immutable
data class QuoteSliceRect(
    val sourceIndex: Int,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

@Immutable
data class QuoteStitchPlan(
    val outputWidth: Int,
    val outputHeight: Int,
    val scale: Float,
    val outerPaddingPx: Int,
    val groupGapPx: Int,
    val sliceRects: List<QuoteSliceRect>,
)

object ChatQuoteFormatter {

    const val MAX_IMAGES_PER_BUBBLE = 4
    const val DEFAULT_MIN_EXPORT_WIDTH_PX = 512
    const val DEFAULT_MAX_EXPORT_WIDTH_PX = 1024
    const val DEFAULT_MAX_EXPORT_HEIGHT_PX = 8192
    const val DEFAULT_MAX_EXPORT_PIXELS = 16_000_000L

    private val INVALID_FILENAME_CHARS_REGEX = Regex("""[\\/:*?"<>|\r\n\t]+""")

    fun canQuoteMessage(
        message: Message,
        antiRecallEnabled: Boolean,
    ): Boolean = !message.system && (
        !message.deleted ||
            RecallInfoFormatter.isRecalledContentVisible(message, antiRecallEnabled)
    )

    fun resolveSenderColorSeed(
        senderId: Long,
        displayName: String,
    ): Long {
        if (senderId != 0L) return senderId
        val hash = displayName.trim().hashCode().toLong()
        return if (hash == 0L) 1L else hash
    }

    fun prepare(
        messages: List<Message>,
        allMessagesById: Map<String, Message>,
        groupMembersById: Map<Long, GroupMember> = emptyMap(),
        selfUin: Long = 0L,
        selfNick: String = "",
        antiRecallEnabled: Boolean = false,
        markdownEnabled: Boolean = true,
        rawMarkdownMessageIds: Set<String> = emptySet(),
    ): ChatQuoteModel {
        val seenIds = HashSet<String>(messages.size)
        val eligible = ArrayList<Message>(messages.size)
        for (msg in messages) {
            if (seenIds.add(msg.id) && canQuoteMessage(msg, antiRecallEnabled)) {
                eligible.add(msg)
            }
        }
        if (eligible.isEmpty()) {
            return ChatQuoteModel(groups = emptyList(), messageCount = 0)
        }

        val groups = ArrayList<QuoteSenderGroup>()
        var currentSenderId = 0L
        var currentDisplayName = ""
        var currentAvatarUrl = ""
        var currentIsSelf = false
        var currentItems = ArrayList<QuoteMessageItem>()

        fun flushGroup() {
            if (currentItems.isEmpty()) return
            groups.add(
                QuoteSenderGroup(
                    senderId = currentSenderId,
                    displayName = currentDisplayName,
                    avatarUrl = currentAvatarUrl,
                    isSelf = currentIsSelf,
                    items = currentItems,
                ),
            )
            currentItems = ArrayList()
        }

        for (msg in eligible) {
            val effectiveSenderId = when {
                msg.isSelf && !msg.hasRealSenderId && selfUin > 0L -> selfUin
                isRealQqSenderId(msg.senderId) -> msg.senderId
                else -> 0L
            }
            val memberName = groupMembersById[effectiveSenderId]
                ?.displayName
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val displayName = if (msg.isSelf) {
                memberName
                    ?: msg.username.trim().takeUnless(::isGenericSelfName)
                    ?: selfNick.trim().takeIf { it.isNotEmpty() }
                    ?: "我"
            } else {
                memberName
                    ?: msg.username.trim().takeIf { it.isNotEmpty() }
                    ?: if (effectiveSenderId > 0L) effectiveSenderId.toString() else "未知用户"
            }
            val avatarUrl = msg.resolveSenderAvatarUrl(fallbackUserId = effectiveSenderId)

            val forwardCard = MessageFormatter.parseForwardCard(msg.content, msg.code)
            val richCard = if (forwardCard == null) {
                MessageFormatter.parseRichCard(msg.content, msg.code)
            } else {
                null
            }
            val effectiveFiles = MessageFormatter.filterRedundantCardFiles(msg.files, richCard)
            val imageFiles = effectiveFiles
                .filter { it.isImage && it.url.isNotBlank() }
                .take(MAX_IMAGES_PER_BUBBLE)

            val rawTextBody = when {
                forwardCard != null -> ""
                richCard != null && MessageFormatter.isRedundantCardContent(msg.content, richCard, msg.code) -> ""
                else -> MessageFormatter.stripForwardMarkers(msg.content).trim()
            }
            val effectiveMarkdownBody = if (forwardCard != null) {
                ""
            } else {
                MessageMarkdownParser.resolveEffectiveMarkdownBody(
                    message = msg,
                    displayBody = rawTextBody,
                    antiRecallEnabled = antiRecallEnabled,
                ).trim()
            }
            val canRenderMarkdown = markdownEnabled &&
                msg.id !in rawMarkdownMessageIds &&
                forwardCard == null &&
                MessageMarkdownParser.canRenderMessageAsMarkdown(
                    message = msg,
                    displayBody = rawTextBody,
                    richCard = richCard,
                    antiRecallEnabled = antiRecallEnabled,
                )

            val displayText: String
            val isFallbackLabel: Boolean
            val renderAsMarkdown: Boolean
            val preferWideBubble: Boolean
            if (effectiveMarkdownBody.isBlank() && imageFiles.isEmpty()) {
                isFallbackLabel = true
                renderAsMarkdown = false
                preferWideBubble = false
                val firstAudio = effectiveFiles.firstOrNull { it.isAudio }
                val firstVideo = effectiveFiles.firstOrNull { it.isVideo }
                val firstOtherFile = effectiveFiles.firstOrNull { !it.isImage && !it.isAudio && !it.isVideo }
                displayText = when {
                    forwardCard != null -> {
                        val title = forwardCard.title.trim().ifBlank { "合并转发" }
                        "[聊天记录] $title"
                    }
                    richCard != null -> {
                        val appLabel = richCard.appLabel.trim().ifBlank { "卡片" }
                        val summary = richCard.title.trim().ifBlank { richCard.desc.trim() }
                        "[$appLabel] $summary".trim()
                    }
                    firstAudio != null -> {
                        val duration = firstAudio.durationSec?.takeIf { it > 0 }?.let { " $it\"" }.orEmpty()
                        "[语音$duration]"
                    }
                    firstVideo != null -> "[视频]"
                    firstOtherFile != null -> {
                        val fileName = firstOtherFile.name?.trim()?.takeIf { it.isNotEmpty() } ?: "未命名文件"
                        "[文件] $fileName"
                    }
                    else -> {
                        MessageFormatter.toPlainPreviewText(
                            msg.content,
                            msg.code,
                            isMarkdown = msg.isMarkdown,
                        ).trim().ifBlank { "[消息]" }
                    }
                }
            } else {
                isFallbackLabel = false
                renderAsMarkdown = canRenderMarkdown
                displayText = if (canRenderMarkdown) effectiveMarkdownBody else rawTextBody
                preferWideBubble = canRenderMarkdown && containsWideMarkdownBlock(MessageMarkdownParser.parse(displayText))
            }

            val replyBlock = msg.replyTo?.let { reply ->
                val original = reply.messageId.takeIf { it.isNotBlank() }?.let { replyId ->
                    resolveOriginalMessage(replyId, allMessagesById)
                }
                val enriched = ReplyPreviewFormatter.enrich(reply, original)
                val info = ReplyPreviewFormatter.resolve(enriched)
                val replySenderId = original?.senderId?.takeIf { it != 0L } ?: enriched.senderId ?: 0L
                val replyDisplayName = groupMembersById[replySenderId]
                    ?.displayName
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: info.username
                val rawPreview = info.text.ifBlank { "[消息]" }
                val cleanPreview = if (
                    original?.isMarkdown == true ||
                    !original?.hikariaMarkdown.isNullOrBlank() ||
                    MessageMarkdownParser.hasMarkdownSyntax(rawPreview)
                ) {
                    MessageMarkdownParser.toPlainText(rawPreview)
                        .replace('\n', ' ')
                        .trim()
                        .ifBlank { rawPreview }
                } else {
                    rawPreview
                }
                QuoteReplyBlock(
                    username = replyDisplayName,
                    senderId = replySenderId,
                    previewText = cleanPreview,
                )
            }

            val item = QuoteMessageItem(
                messageId = msg.id,
                message = msg,
                displayText = displayText,
                imageFiles = imageFiles,
                replyBlock = replyBlock,
                isFallbackLabel = isFallbackLabel,
                renderAsMarkdown = renderAsMarkdown,
                preferWideBubble = preferWideBubble,
            )

            val sameSenderAsCurrent = currentItems.isNotEmpty() && (
                (currentSenderId > 0L && effectiveSenderId > 0L && currentSenderId == effectiveSenderId) ||
                    (currentSenderId <= 0L && effectiveSenderId <= 0L &&
                        currentDisplayName == displayName &&
                        currentAvatarUrl == avatarUrl &&
                        currentIsSelf == msg.isSelf)
                )
            if (sameSenderAsCurrent) {
                currentItems.add(item)
            } else {
                flushGroup()
                currentSenderId = effectiveSenderId
                currentDisplayName = displayName
                currentAvatarUrl = avatarUrl
                currentIsSelf = msg.isSelf
                currentItems.add(item)
            }
        }
        flushGroup()

        return ChatQuoteModel(
            groups = groups,
            messageCount = eligible.size,
        )
    }

    fun computeTransparentStitchPlan(
        slices: List<QuoteSliceSize>,
        outerPaddingPx: Int,
        groupGapPx: Int,
        minWidthPx: Int = DEFAULT_MIN_EXPORT_WIDTH_PX,
        maxWidthPx: Int = DEFAULT_MAX_EXPORT_WIDTH_PX,
        maxHeightPx: Int = DEFAULT_MAX_EXPORT_HEIGHT_PX,
        maxTotalPixels: Long = DEFAULT_MAX_EXPORT_PIXELS,
    ): QuoteStitchPlan? {
        val valid = slices.mapIndexedNotNull { index, size ->
            if (size.width > 0 && size.height > 0) index to size else null
        }
        if (valid.isEmpty()) return null

        val cleanPad = outerPaddingPx.coerceAtLeast(0)
        val cleanGap = groupGapPx.coerceAtLeast(0)
        val maxSliceWidth = valid.maxOf { it.second.width }.coerceAtLeast(1)
        val rawSlicesHeight = valid.sumOf { it.second.height.toLong() }
        val totalGapHeight = cleanGap.toLong() * max(0, valid.size - 1)
        val rawWidth = (maxSliceWidth.toLong() + cleanPad.toLong() * 2L).coerceAtLeast(1L)
        val rawHeight = (cleanPad.toLong() * 2L + rawSlicesHeight + totalGapHeight).coerceAtLeast(1L)

        var scale = 1f
        if (minWidthPx > 0 && rawWidth < minWidthPx.toLong()) {
            scale = (minWidthPx.toFloat() / rawWidth.toFloat()).coerceAtMost(2.0f)
        }
        if (maxWidthPx > 0 && rawWidth.toDouble() * scale.toDouble() > maxWidthPx.toDouble()) {
            scale = min(scale.toDouble(), maxWidthPx.toDouble() / rawWidth.toDouble()).toFloat()
        }
        if (maxHeightPx > 0 && rawHeight.toDouble() * scale.toDouble() > maxHeightPx.toDouble()) {
            scale = min(scale.toDouble(), maxHeightPx.toDouble() / rawHeight.toDouble()).toFloat()
        }
        val totalPixels = rawWidth.toDouble() * rawHeight.toDouble()
        if (maxTotalPixels > 0L && totalPixels * scale.toDouble() * scale.toDouble() > maxTotalPixels.toDouble()) {
            val pixelScale = sqrt(maxTotalPixels.toDouble() / totalPixels)
            scale = min(scale.toDouble(), pixelScale).toFloat()
        }
        scale = scale.coerceIn(0.1f, 2.0f)

        val scaledPad = (cleanPad * scale).roundToInt().coerceAtLeast(0)
        val scaledGap = (cleanGap * scale).roundToInt().coerceAtLeast(0)
        val outputWidth = (rawWidth * scale).roundToInt().coerceAtLeast(1)

        var cursorY = scaledPad
        val rects = ArrayList<QuoteSliceRect>(valid.size)
        for ((idx, pair) in valid.withIndex()) {
            val (sourceIndex, size) = pair
            val scaledW = (size.width * scale).roundToInt().coerceIn(1, max(outputWidth - scaledPad, 1))
            val scaledH = (size.height * scale).roundToInt().coerceAtLeast(1)
            rects.add(
                QuoteSliceRect(
                    sourceIndex = sourceIndex,
                    left = scaledPad,
                    top = cursorY,
                    width = scaledW,
                    height = scaledH,
                ),
            )
            cursorY += scaledH
            if (idx < valid.lastIndex) {
                cursorY += scaledGap
            }
        }

        val outputHeight = max(cursorY + scaledPad, 1)
        return QuoteStitchPlan(
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            scale = scale,
            outerPaddingPx = scaledPad,
            groupGapPx = scaledGap,
            sliceRects = rects,
        )
    }

    fun buildQuoteFileName(
        groups: List<QuoteSenderGroup>,
        timestampMs: Long,
    ): String {
        val safeName = groups.firstOrNull()?.displayName.orEmpty()
            .replace(INVALID_FILENAME_CHARS_REGEX, "_")
            .trim()
            .trim('_')
            .take(24)
        return if (safeName.isBlank()) {
            "hikaria_quote_${timestampMs}.png"
        } else {
            "hikaria_quote_${safeName}_${timestampMs}.png"
        }
    }

    private fun containsWideMarkdownBlock(blocks: List<MarkdownBlock>): Boolean {
        for (block in blocks) {
            when (block) {
                is MarkdownBlock.Table,
                is MarkdownBlock.CodeBlock,
                is MarkdownBlock.MermaidDiagram,
                is MarkdownBlock.DisplayMath,
                is MarkdownBlock.Alert,
                is MarkdownBlock.Details,
                -> return true
                is MarkdownBlock.BlockQuote -> if (containsWideMarkdownBlock(block.blocks)) return true
                is MarkdownBlock.Paragraph -> {
                    for (line in block.lines) {
                        val singleMath = line.singleOrNull() as? MarkdownInline.InlineMath
                        if (singleMath != null && MessageMarkdownParser.hasStructuralTexNodes(singleMath.nodes)) {
                            return true
                        }
                    }
                }
                else -> Unit
            }
        }
        return false
    }

    private fun isGenericSelfName(name: String): Boolean =
        name.isBlank() || name == "我" || name.equals("You", ignoreCase = true)

    private fun resolveOriginalMessage(
        replyId: String,
        allMessagesById: Map<String, Message>,
    ): Message? {
        allMessagesById[replyId]?.let { return it }
        if (!MessageIdMatcher.isBase64MessageId(replyId)) return null
        return allMessagesById.values.firstOrNull { MessageIdMatcher.isEquivalent(it.id, replyId) }
    }
}
