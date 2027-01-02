// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import im.yunluo7.hikaria.ui.components.SafeSelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ui.components.DesktopHorizontalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.MarkdownAlertCard
import im.yunluo7.hikaria.ui.components.MarkdownBlocksLayout
import im.yunluo7.hikaria.ui.components.MarkdownCompactCodeCardLayout
import im.yunluo7.hikaria.ui.components.MarkdownDetailsCard
import im.yunluo7.hikaria.ui.components.MarkdownDisplayMathView
import im.yunluo7.hikaria.ui.components.MarkdownMermaidView
import im.yunluo7.hikaria.ui.components.appendTexNodesToAnnotatedString
import im.yunluo7.hikaria.ui.components.markdownStretchToSiblingWidth
import im.yunluo7.hikaria.ui.components.parseTexCssColor
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.LocalMentionDisplayLookup
import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.protocol.MarkdownCodeHighlighter
import im.yunluo7.hikaria.protocol.MarkdownCodeTokenKind
import im.yunluo7.hikaria.protocol.MarkdownInline
import im.yunluo7.hikaria.protocol.MarkdownTableAlignment
import im.yunluo7.hikaria.protocol.MarkdownTableLayoutMath
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.ui.media.BundledQqFace
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.sanitizeChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalChatFontSizeSp
import im.yunluo7.hikaria.ui.theme.LocalChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliFontFamily
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

private val MarkdownImageShape = RoundedCornerShape(8.dp)
private val MarkdownCodeShape = RoundedCornerShape(10.dp)
private val MarkdownPillShape = RoundedCornerShape(6.dp)
private val MarkdownTableShape = RoundedCornerShape(10.dp)
private val MarkdownQuoteShape = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 8.dp, bottomEnd = 8.dp)
private val MarkdownCheckboxShape = RoundedCornerShape(4.dp)

private const val INLINE_CODE_ANNOTATION_TAG = "md_inline_code"
private const val INLINE_KBD_ANNOTATION_TAG = "md_inline_kbd"
private const val INLINE_HIGHLIGHT_ANNOTATION_TAG = "md_inline_highlight"
private const val INLINE_SPOILER_MASKED_TAG = "md_inline_spoiler_masked"
private const val INLINE_SPOILER_REVEALED_TAG = "md_inline_spoiler_revealed"

private const val MAX_MARKDOWN_BLOCKS_CACHE_ENTRIES = 256
private const val MAX_MARKDOWN_ANNOTATED_CACHE_ENTRIES = 512

private data class MarkdownBlocksCacheKey(
    val content: String,
    val textOptions: ChatTextDisplayOptions,
)

private data class MarkdownAnnotatedCacheKey(
    val lines: List<List<MarkdownInline>>,
    val textColorArgb: ULong,
    val linkColorArgb: ULong,
    val baseFontSizeSp: Float,
    val previewMode: Boolean,
)

private val markdownBlocksCache = object : LinkedHashMap<MarkdownBlocksCacheKey, List<MarkdownBlock>>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<MarkdownBlocksCacheKey, List<MarkdownBlock>>?): Boolean =
        size > MAX_MARKDOWN_BLOCKS_CACHE_ENTRIES
}

private val markdownAnnotatedCache = object : LinkedHashMap<MarkdownAnnotatedCacheKey, AnnotatedString>(128, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<MarkdownAnnotatedCacheKey, AnnotatedString>?): Boolean =
        size > MAX_MARKDOWN_ANNOTATED_CACHE_ENTRIES
}

internal fun trimMarkdownUiCaches(aggressive: Boolean = false) {
    synchronized(markdownBlocksCache) {
        if (aggressive) {
            markdownBlocksCache.clear()
        } else {
            val target = MAX_MARKDOWN_BLOCKS_CACHE_ENTRIES / 4
            val it = markdownBlocksCache.entries.iterator()
            while (markdownBlocksCache.size > target && it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }
    synchronized(markdownAnnotatedCache) {
        if (aggressive) {
            markdownAnnotatedCache.clear()
        } else {
            val target = MAX_MARKDOWN_ANNOTATED_CACHE_ENTRIES / 4
            val it = markdownAnnotatedCache.entries.iterator()
            while (markdownAnnotatedCache.size > target && it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }
}

internal fun parseAndProcessMarkdownBlocksCached(
    content: String,
    textOptions: ChatTextDisplayOptions = ChatTextDisplayOptions(),
    isStreaming: Boolean = false,
): List<MarkdownBlock> {
    if (isStreaming) {
        return MessageTextPostProcessor.processMarkdownBlocks(
            MessageMarkdownParser.parse(content, cacheResult = false),
            textOptions,
        )
    }
    val key = MarkdownBlocksCacheKey(content, textOptions)
    synchronized(markdownBlocksCache) {
        markdownBlocksCache[key]?.let { return it }
    }
    val parsed = MessageTextPostProcessor.processMarkdownBlocks(
        MessageMarkdownParser.parse(content, cacheResult = true),
        textOptions,
    )
    synchronized(markdownBlocksCache) {
        markdownBlocksCache[key] = parsed
    }
    return parsed
}

internal fun markdownBlocksCacheSizeForTest(): Int = synchronized(markdownBlocksCache) { markdownBlocksCache.size }

internal fun markdownAnnotatedCacheSizeForTest(): Int = synchronized(markdownAnnotatedCache) { markdownAnnotatedCache.size }

private fun containsDynamicInline(inlines: List<MarkdownInline>): Boolean {
    for (inline in inlines) {
        when (inline) {
            is MarkdownInline.Link,
            is MarkdownInline.Mention,
            is MarkdownInline.Face,
            is MarkdownInline.Spoiler,
            -> return true
            is MarkdownInline.Bold -> if (containsDynamicInline(inline.children)) return true
            is MarkdownInline.BoldUnderline -> if (containsDynamicInline(inline.children)) return true
            is MarkdownInline.Underline -> if (containsDynamicInline(inline.children)) return true
            is MarkdownInline.Italic -> if (containsDynamicInline(inline.children)) return true
            is MarkdownInline.BoldItalic -> if (containsDynamicInline(inline.children)) return true
            is MarkdownInline.Strikethrough -> if (containsDynamicInline(inline.children)) return true
            is MarkdownInline.Highlight -> if (containsDynamicInline(inline.children)) return true
            is MarkdownInline.Subscript -> if (containsDynamicInline(inline.children)) return true
            is MarkdownInline.Superscript -> if (containsDynamicInline(inline.children)) return true
            else -> Unit
        }
    }
    return false
}

private fun blocksHavePlaceholderMention(blocks: List<MarkdownBlock>): Boolean {
    for (block in blocks) {
        when (block) {
            is MarkdownBlock.Heading -> if (inlinesHavePlaceholderMention(block.inlines)) return true
            is MarkdownBlock.Paragraph -> if (block.lines.any(::inlinesHavePlaceholderMention)) return true
            is MarkdownBlock.BlockQuote -> if (blocksHavePlaceholderMention(block.blocks)) return true
            is MarkdownBlock.Alert -> if (blocksHavePlaceholderMention(block.blocks)) return true
            is MarkdownBlock.Details -> if (inlinesHavePlaceholderMention(block.summary) || blocksHavePlaceholderMention(block.blocks)) return true
            is MarkdownBlock.FootnoteSection -> if (block.items.any { blocksHavePlaceholderMention(it.blocks) }) return true
            is MarkdownBlock.BulletList -> {
                for (item in block.items) {
                    if (item.lines.any(::inlinesHavePlaceholderMention)) return true
                    if (item.nestedLists.any { blocksHavePlaceholderMention(listOf(it)) }) return true
                }
            }
            is MarkdownBlock.Table -> {
                if (block.headers.any(::inlinesHavePlaceholderMention)) return true
                if (block.rows.any { row -> row.any(::inlinesHavePlaceholderMention) }) return true
            }
            else -> Unit
        }
    }
    return false
}

private fun inlinesHavePlaceholderMention(inlines: List<MarkdownInline>): Boolean {
    for (inline in inlines) {
        when (inline) {
            is MarkdownInline.Mention -> if (MessageFormatter.isPlaceholderAtDisplay(inline.display, inline.qq)) return true
            is MarkdownInline.Bold -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.BoldUnderline -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.Underline -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.Italic -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.BoldItalic -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.Strikethrough -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.Highlight -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.Spoiler -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.Subscript -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.Superscript -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.Link -> if (inlinesHavePlaceholderMention(inline.label)) return true
            else -> Unit
        }
    }
    return false
}

private fun collectInlineFaces(lines: List<List<MarkdownInline>>): List<MarkdownInline.Face> {
    var faces: MutableList<MarkdownInline.Face>? = null
    fun visit(inlines: List<MarkdownInline>) {
        for (inline in inlines) {
            when (inline) {
                is MarkdownInline.Face -> {
                    val list = faces ?: ArrayList<MarkdownInline.Face>(2).also { faces = it }
                    list.add(inline)
                }
                is MarkdownInline.Bold -> visit(inline.children)
                is MarkdownInline.BoldUnderline -> visit(inline.children)
                is MarkdownInline.Underline -> visit(inline.children)
                is MarkdownInline.Italic -> visit(inline.children)
                is MarkdownInline.BoldItalic -> visit(inline.children)
                is MarkdownInline.Strikethrough -> visit(inline.children)
                is MarkdownInline.Highlight -> visit(inline.children)
                is MarkdownInline.Spoiler -> visit(inline.children)
                is MarkdownInline.Subscript -> visit(inline.children)
                is MarkdownInline.Superscript -> visit(inline.children)
                is MarkdownInline.Link -> visit(inline.label)
                else -> Unit
            }
        }
    }
    lines.forEach(::visit)
    return faces ?: emptyList()
}

@Composable
private fun rememberDesktopMarkdownInlineFaces(
    lines: List<List<MarkdownInline>>,
    faceSizeSp: Float,
): Map<String, InlineTextContent> {
    val faces = remember(lines) { collectInlineFaces(lines) }
    if (faces.isEmpty()) return emptyMap()
    val animatedFaces = LocalAnimatedEmojiEnabled.current
    return remember(faces, faceSizeSp, animatedFaces) {
        val sizeSp = faceSizeSp.sp
        buildMap {
            faces.forEach { face ->
                if (face.id in QqFaceCatalog.availableAssetIds) {
                    val key = "face_${face.id}"
                    if (!containsKey(key)) {
                        put(
                            key,
                            InlineTextContent(
                                Placeholder(
                                    width = sizeSp,
                                    height = sizeSp,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                                ),
                            ) {
                                BundledQqFace(
                                    faceId = face.id,
                                    contentDescription = face.label,
                                    animated = animatedFaces,
                                    targetSizeDp = with(LocalDensity.current) { sizeSp.toDp() },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

internal fun buildInlineAnnotatedStringCached(
    lines: List<List<MarkdownInline>>,
    textColor: Color,
    linkColor: Color,
    mentionLookup: MentionDisplayLookup,
    selfUin: Long,
    mentionAtMeBg: Color,
    mentionAtMeFg: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    isStreaming: Boolean = false,
    revealedSpoilers: Set<String> = emptySet(),
    onRevealSpoiler: (String) -> Unit = {},
    onLinkClick: (String) -> Unit,
    onClickMention: (Long, String) -> Unit,
): AnnotatedString {
    val hasDynamic = lines.any { containsDynamicInline(it) }
    if (hasDynamic || isStreaming) {
        return buildInlineAnnotatedString(
            lines = lines,
            textColor = textColor,
            linkColor = linkColor,
            mentionLookup = mentionLookup,
            selfUin = selfUin,
            mentionAtMeBg = mentionAtMeBg,
            mentionAtMeFg = mentionAtMeFg,
            baseFontSizeSp = baseFontSizeSp,
            previewMode = previewMode,
            revealedSpoilers = revealedSpoilers,
            onRevealSpoiler = onRevealSpoiler,
            onLinkClick = onLinkClick,
            onClickMention = onClickMention,
        )
    }
    val key = MarkdownAnnotatedCacheKey(
        lines = lines,
        textColorArgb = textColor.value,
        linkColorArgb = linkColor.value,
        baseFontSizeSp = baseFontSizeSp,
        previewMode = previewMode,
    )
    synchronized(markdownAnnotatedCache) {
        markdownAnnotatedCache[key]?.let { return it }
    }
    val built = buildInlineAnnotatedString(
        lines = lines,
        textColor = textColor,
        linkColor = linkColor,
        mentionLookup = mentionLookup,
        selfUin = selfUin,
        mentionAtMeBg = mentionAtMeBg,
        mentionAtMeFg = mentionAtMeFg,
        baseFontSizeSp = baseFontSizeSp,
        previewMode = previewMode,
        revealedSpoilers = revealedSpoilers,
        onRevealSpoiler = onRevealSpoiler,
        onLinkClick = onLinkClick,
        onClickMention = onClickMention,
    )
    synchronized(markdownAnnotatedCache) {
        markdownAnnotatedCache[key] = built
    }
    return built
}

@Composable
internal fun MarkdownMessageContent(
    content: String,
    textColor: Color,
    linkColor: Color? = null,
    selfUin: Long = 0L,
    roomId: Long = 0L,
    baseFontSizeSpOverride: Float? = null,
    onOpenUserProfile: ((UserProfileTarget) -> Unit)? = null,
    previewMode: Boolean = false,
    staticExportMode: Boolean = false,
    isStreaming: Boolean = false,
    selectable: Boolean = !(previewMode || staticExportMode),
    selectionState: SelectionState? = null,
    onSelectionContainerPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onLinkClick: (String) -> Unit = {},
    onImageClick: (url: String, alt: String) -> Unit = { _, _ -> },
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val textOptions = LocalChatTextDisplayOptions.current
    val blocks = remember(content, textOptions, isStreaming) {
        parseAndProcessMarkdownBlocksCached(content, textOptions, isStreaming = isStreaming)
    }
    val hasPlaceholderMention = remember(blocks) {
        blocksHavePlaceholderMention(blocks)
    }
    val mentionLookup = if (hasPlaceholderMention) {
        LocalMentionDisplayLookup.current
    } else {
        MentionDisplayLookup.Empty
    }
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val chatFontSizeSp = baseFontSizeSpOverride ?: LocalChatFontSizeSp.current
    val effectiveLinkColor = linkColor ?: if (textColor == MiuixTheme.colorScheme.onPrimary) {
        textColor
    } else {
        MiuixTheme.colorScheme.primary
    }
    val isOutgoingSurface = !staticExportMode && (
        textColor == MiuixTheme.colorScheme.onPrimary ||
            (textColor == chatColors.onMyBubble && chatColors.onMyBubble != chatColors.onOtherBubble)
    )
    val effectivePreview = previewMode || staticExportMode
    var revealedSpoilers by remember(content) { mutableStateOf(emptySet<String>()) }
    val onRevealSpoiler: (String) -> Unit = remember(content) {
        { key -> revealedSpoilers = revealedSpoilers + key }
    }
    val currentOnOpenUserProfile by rememberUpdatedState(onOpenUserProfile)
    val mentionClickForwarder: (Long, String) -> Unit = remember(roomId) {
        { uid, label ->
            if (uid > 0L) {
                currentOnOpenUserProfile?.invoke(
                    UserProfileTarget(
                        userId = uid,
                        nameHint = label.removePrefix("@"),
                        sourceGroupId = roomId.takeIf { it < 0L },
                    ),
                )
            }
        }
    }

    if (selectable && !effectivePreview) {
        val baseModifier = modifier.then(
            if (onSelectionContainerPositioned != null) {
                Modifier.onPlaced(onSelectionContainerPositioned)
            } else {
                Modifier
            },
        )
        val selectionModifier = baseModifier.desktopSelectedTextDraggable(
            enabled = selectable && !effectivePreview && selectionState != null,
            key = content,
            selectionState = selectionState,
        )
        if (selectionState != null) {
            SafeSelectionContainer(
                state = selectionState,
                modifier = selectionModifier,
            ) {
                MarkdownBlockColumn(
                    blocks = blocks,
                    textColor = textColor,
                    linkColor = effectiveLinkColor,
                    isOutgoing = isOutgoingSurface,
                    mentionLookup = mentionLookup,
                    selfUin = selfUin,
                    mentionAtMeBg = liuli.mentionAtMeBg,
                    mentionAtMeFg = liuli.mentionAtMeFg,
                    baseFontSizeSp = chatFontSizeSp,
                    previewMode = effectivePreview,
                    staticExportMode = staticExportMode,
                    isStreaming = isStreaming,
                    revealedSpoilers = revealedSpoilers,
                    onRevealSpoiler = onRevealSpoiler,
                    onLinkClick = onLinkClick,
                    onClickMention = mentionClickForwarder,
                    onImageClick = onImageClick,
                    onLongClick = onLongClick,
                )
            }
        } else {
            SafeSelectionContainer(modifier = selectionModifier) {
                MarkdownBlockColumn(
                    blocks = blocks,
                    textColor = textColor,
                    linkColor = effectiveLinkColor,
                    isOutgoing = isOutgoingSurface,
                    mentionLookup = mentionLookup,
                    selfUin = selfUin,
                    mentionAtMeBg = liuli.mentionAtMeBg,
                    mentionAtMeFg = liuli.mentionAtMeFg,
                    baseFontSizeSp = chatFontSizeSp,
                    previewMode = effectivePreview,
                    staticExportMode = staticExportMode,
                    isStreaming = isStreaming,
                    revealedSpoilers = revealedSpoilers,
                    onRevealSpoiler = onRevealSpoiler,
                    onLinkClick = onLinkClick,
                    onClickMention = mentionClickForwarder,
                    onImageClick = onImageClick,
                    onLongClick = onLongClick,
                )
            }
        }
    } else {
        MarkdownBlockColumn(
            blocks = blocks,
            textColor = textColor,
            linkColor = effectiveLinkColor,
            isOutgoing = isOutgoingSurface,
            mentionLookup = mentionLookup,
            selfUin = selfUin,
            mentionAtMeBg = liuli.mentionAtMeBg,
            mentionAtMeFg = liuli.mentionAtMeFg,
            baseFontSizeSp = chatFontSizeSp,
            previewMode = effectivePreview,
            staticExportMode = staticExportMode,
            isStreaming = isStreaming,
            revealedSpoilers = revealedSpoilers,
            onRevealSpoiler = onRevealSpoiler,
            onLinkClick = onLinkClick,
            onClickMention = mentionClickForwarder,
            onImageClick = onImageClick,
            onLongClick = onLongClick,
            modifier = modifier,
        )
    }
}

@Composable
private fun MarkdownBlockColumn(
    blocks: List<MarkdownBlock>,
    textColor: Color,
    linkColor: Color,
    isOutgoing: Boolean,
    mentionLookup: MentionDisplayLookup,
    selfUin: Long,
    mentionAtMeBg: Color,
    mentionAtMeFg: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    staticExportMode: Boolean,
    isStreaming: Boolean = false,
    revealedSpoilers: Set<String>,
    onRevealSpoiler: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onClickMention: (Long, String) -> Unit,
    onImageClick: (url: String, alt: String) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val linkClickForwarder: (String) -> Unit = remember { { url -> currentOnLinkClick(url) } }
    val appFontFamily = LocalLiuliFontFamily.current
    MarkdownBlocksLayout(
        verticalSpacing = 7.dp,
        modifier = modifier,
    ) {
        blocks.forEachIndexed { blockIdx, block ->
            when (block) {
                is MarkdownBlock.Spacer -> {
                    Spacer(modifier = Modifier.height(3.dp))
                }

                is MarkdownBlock.HorizontalRule -> {
                    Box(
                        modifier = Modifier
                            .markdownStretchToSiblingWidth()
                            .padding(vertical = 5.dp)
                            .height(0.85.dp)
                            .background(textColor.copy(alpha = 0.16f)),
                    )
                }

                is MarkdownBlock.Heading -> {
                    val scale = when (block.level) {
                        1 -> 1.34f
                        2 -> 1.20f
                        3 -> 1.10f
                        else -> 1.03f
                    }
                    val fontSize = (baseFontSizeSp * scale).sp
                    val lineHeight = (baseFontSizeSp * scale * 1.36f).sp
                    val topPad = when {
                        blockIdx == 0 -> 0.dp
                        block.level <= 2 -> 6.dp
                        else -> 4.dp
                    }
                    val headingLines = remember(block.inlines) { listOf(block.inlines) }
                    val annotated = remember(headingLines, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, isStreaming, revealedSpoilers) {
                        buildInlineAnnotatedStringCached(
                            lines = headingLines,
                            textColor = textColor,
                            linkColor = linkColor,
                            mentionLookup = mentionLookup,
                            selfUin = selfUin,
                            mentionAtMeBg = mentionAtMeBg,
                            mentionAtMeFg = mentionAtMeFg,
                            baseFontSizeSp = baseFontSizeSp * scale,
                            previewMode = previewMode,
                            isStreaming = isStreaming,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = linkClickForwarder,
                            onClickMention = onClickMention,
                        )
                    }
                    val headingInlineFaces = rememberDesktopMarkdownInlineFaces(
                        lines = headingLines,
                        faceSizeSp = baseFontSizeSp * scale * 1.36f,
                    )
                    val h1RuleColor = textColor.copy(alpha = 0.13f)
                    Box(
                        modifier = Modifier
                            .padding(top = topPad)
                            .then(
                                if (block.level == 1) {
                                    Modifier
                                        .padding(bottom = 5.dp)
                                        .drawBehind {
                                            val strokeH = 0.75.dp.toPx()
                                            drawRect(
                                                color = h1RuleColor,
                                                topLeft = Offset(0f, size.height - strokeH),
                                                size = Size(size.width, strokeH),
                                            )
                                        }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        MarkdownRichText(
                            text = annotated,
                            style = TextStyle(
                                color = textColor,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                fontWeight = if (block.level <= 2) FontWeight.Bold else FontWeight.SemiBold,
                                fontFamily = appFontFamily,
                            ),
                            textColor = textColor,
                            inlineContent = headingInlineFaces,
                        )
                    }
                }

                is MarkdownBlock.Paragraph -> {
                    MarkdownParagraphBlock(
                        lines = block.lines,
                        textColor = textColor,
                        linkColor = linkColor,
                        mentionLookup = mentionLookup,
                        selfUin = selfUin,
                        mentionAtMeBg = mentionAtMeBg,
                        mentionAtMeFg = mentionAtMeFg,
                        baseFontSizeSp = baseFontSizeSp,
                        previewMode = previewMode,
                        staticExportMode = staticExportMode,
                        isStreaming = isStreaming,
                        revealedSpoilers = revealedSpoilers,
                        onRevealSpoiler = onRevealSpoiler,
                        onLinkClick = onLinkClick,
                        onClickMention = onClickMention,
                        onImageClick = onImageClick,
                        onLongClick = onLongClick,
                    )
                }

                is MarkdownBlock.BlockQuote -> {
                    val quoteBarColor = linkColor.copy(alpha = 0.55f)
                    val quoteBgColor = textColor.copy(alpha = 0.045f)
                    Box(
                        modifier = Modifier
                            .clip(MarkdownQuoteShape)
                            .background(quoteBgColor)
                            .drawBehind {
                                drawRect(
                                    color = quoteBarColor,
                                    topLeft = Offset.Zero,
                                    size = Size(3.dp.toPx(), size.height),
                                )
                            }
                            .padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    ) {
                        MarkdownBlockColumn(
                            blocks = block.blocks,
                            textColor = textColor.copy(alpha = 0.88f),
                            linkColor = linkColor,
                            isOutgoing = isOutgoing,
                            mentionLookup = mentionLookup,
                            selfUin = selfUin,
                            mentionAtMeBg = mentionAtMeBg,
                            mentionAtMeFg = mentionAtMeFg,
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
                            staticExportMode = staticExportMode,
                            isStreaming = isStreaming,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = onLinkClick,
                            onClickMention = onClickMention,
                            onImageClick = onImageClick,
                            onLongClick = onLongClick,
                        )
                    }
                }

                is MarkdownBlock.Alert -> {
                    MarkdownAlertCard(
                        kind = block.kind,
                        textColor = textColor,
                        baseFontSizeSp = baseFontSizeSp,
                        appFontFamily = appFontFamily,
                    ) {
                        if (block.blocks.isNotEmpty()) {
                            MarkdownBlockColumn(
                                blocks = block.blocks,
                                textColor = textColor.copy(alpha = 0.92f),
                                linkColor = linkColor,
                                isOutgoing = isOutgoing,
                                mentionLookup = mentionLookup,
                                selfUin = selfUin,
                                mentionAtMeBg = mentionAtMeBg,
                                mentionAtMeFg = mentionAtMeFg,
                                baseFontSizeSp = baseFontSizeSp,
                                previewMode = previewMode,
                                staticExportMode = staticExportMode,
                                isStreaming = isStreaming,
                                revealedSpoilers = revealedSpoilers,
                                onRevealSpoiler = onRevealSpoiler,
                                onLinkClick = onLinkClick,
                                onClickMention = onClickMention,
                                onImageClick = onImageClick,
                                onLongClick = onLongClick,
                            )
                        }
                    }
                }

                is MarkdownBlock.Details -> {
                    var expanded by remember(block) { mutableStateOf(block.initiallyOpen) }
                    val summaryLines = remember(block.summary) { listOf(block.summary) }
                    val summaryAnnotated = remember(summaryLines, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, isStreaming, revealedSpoilers) {
                        buildInlineAnnotatedStringCached(
                            lines = summaryLines,
                            textColor = textColor,
                            linkColor = linkColor,
                            mentionLookup = mentionLookup,
                            selfUin = selfUin,
                            mentionAtMeBg = mentionAtMeBg,
                            mentionAtMeFg = mentionAtMeFg,
                            baseFontSizeSp = baseFontSizeSp * 0.96f,
                            previewMode = previewMode,
                            isStreaming = isStreaming,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = linkClickForwarder,
                            onClickMention = onClickMention,
                        )
                    }
                    val summaryFaces = rememberDesktopMarkdownInlineFaces(
                        lines = summaryLines,
                        faceSizeSp = baseFontSizeSp * 1.38f,
                    )
                    MarkdownDetailsCard(
                        expanded = staticExportMode || expanded,
                        interactive = !previewMode,
                        textColor = textColor,
                        onToggle = { expanded = !expanded },
                        summaryContent = {
                            MarkdownRichText(
                                text = summaryAnnotated,
                                style = TextStyle(
                                    color = textColor,
                                    fontSize = (baseFontSizeSp * 0.96f).sp,
                                    lineHeight = (baseFontSizeSp * 1.38f).sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = appFontFamily,
                                ),
                                textColor = textColor,
                                inlineContent = summaryFaces,
                            )
                        },
                        bodyContent = {
                            if (block.blocks.isNotEmpty()) {
                                MarkdownBlockColumn(
                                    blocks = block.blocks,
                                    textColor = textColor.copy(alpha = 0.92f),
                                    linkColor = linkColor,
                                    isOutgoing = isOutgoing,
                                    mentionLookup = mentionLookup,
                                    selfUin = selfUin,
                                    mentionAtMeBg = mentionAtMeBg,
                                    mentionAtMeFg = mentionAtMeFg,
                                    baseFontSizeSp = baseFontSizeSp * 0.96f,
                                    previewMode = previewMode,
                                    staticExportMode = staticExportMode,
                                    isStreaming = isStreaming,
                                    revealedSpoilers = revealedSpoilers,
                                    onRevealSpoiler = onRevealSpoiler,
                                    onLinkClick = onLinkClick,
                                    onClickMention = onClickMention,
                                    onImageClick = onImageClick,
                                    onLongClick = onLongClick,
                                )
                            }
                        },
                    )
                }

                is MarkdownBlock.BulletList -> {
                    MarkdownBulletListBlock(
                        list = block,
                        textColor = textColor,
                        linkColor = linkColor,
                        mentionLookup = mentionLookup,
                        selfUin = selfUin,
                        mentionAtMeBg = mentionAtMeBg,
                        mentionAtMeFg = mentionAtMeFg,
                        baseFontSizeSp = baseFontSizeSp,
                        previewMode = previewMode,
                        staticExportMode = staticExportMode,
                        isStreaming = isStreaming,
                        revealedSpoilers = revealedSpoilers,
                        onRevealSpoiler = onRevealSpoiler,
                        onLinkClick = onLinkClick,
                        onClickMention = onClickMention,
                        onImageClick = onImageClick,
                        onLongClick = onLongClick,
                    )
                }

                is MarkdownBlock.CodeBlock -> {
                    MarkdownCodeBlock(
                        block = block,
                        textColor = textColor,
                        baseFontSizeSp = baseFontSizeSp,
                        previewMode = previewMode,
                        staticExportMode = staticExportMode,
                    )
                }

                is MarkdownBlock.MermaidDiagram -> {
                    MarkdownMermaidView(
                        source = block.code,
                        textColor = textColor,
                        accentColor = linkColor,
                        isOutgoing = isOutgoing,
                        baseFontSizeSp = baseFontSizeSp,
                        appFontFamily = appFontFamily,
                        previewMode = previewMode,
                        staticExportMode = staticExportMode,
                        onCopySource = if (staticExportMode) {
                            null
                        } else {
                            { code -> DesktopPlatform.copyTextToClipboard(code) }
                        },
                    )
                }

                is MarkdownBlock.DisplayMath -> {
                    MarkdownDisplayMathBlock(
                        block = block,
                        textColor = textColor,
                        baseFontSizeSp = baseFontSizeSp,
                        staticExportMode = staticExportMode,
                    )
                }

                is MarkdownBlock.Table -> {
                    MarkdownTableBlock(
                        table = block,
                        textColor = textColor,
                        linkColor = linkColor,
                        mentionLookup = mentionLookup,
                        selfUin = selfUin,
                        mentionAtMeBg = mentionAtMeBg,
                        mentionAtMeFg = mentionAtMeFg,
                        baseFontSizeSp = baseFontSizeSp,
                        previewMode = previewMode,
                        staticExportMode = staticExportMode,
                        isStreaming = isStreaming,
                        revealedSpoilers = revealedSpoilers,
                        onRevealSpoiler = onRevealSpoiler,
                        onLinkClick = onLinkClick,
                        onClickMention = onClickMention,
                    )
                }

                is MarkdownBlock.FootnoteSection -> {
                    val fnSizeSp = baseFontSizeSp * 0.86f
                    val fnColor = textColor.copy(alpha = 0.78f)
                    val fnDividerColor = textColor.copy(alpha = 0.14f)
                    Column(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .drawBehind {
                                drawRect(
                                    color = fnDividerColor,
                                    topLeft = Offset.Zero,
                                    size = Size(size.width, 0.75.dp.toPx()),
                                )
                            }
                            .padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        block.items.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "[${item.displayIndex}]",
                                    fontSize = fnSizeSp.sp,
                                    lineHeight = (fnSizeSp * 1.42f).sp,
                                    fontWeight = FontWeight.Medium,
                                    color = linkColor.copy(alpha = 0.9f),
                                    fontFamily = appFontFamily,
                                )
                                Box(modifier = Modifier.weight(1f, fill = false)) {
                                    MarkdownBlockColumn(
                                        blocks = item.blocks,
                                        textColor = fnColor,
                                        linkColor = linkColor,
                                        isOutgoing = isOutgoing,
                                        mentionLookup = mentionLookup,
                                        selfUin = selfUin,
                                        mentionAtMeBg = mentionAtMeBg,
                                        mentionAtMeFg = mentionAtMeFg,
                                        baseFontSizeSp = fnSizeSp,
                                        previewMode = previewMode,
                                        staticExportMode = staticExportMode,
                                        isStreaming = isStreaming,
                                        revealedSpoilers = revealedSpoilers,
                                        onRevealSpoiler = onRevealSpoiler,
                                        onLinkClick = onLinkClick,
                                        onClickMention = onClickMention,
                                        onImageClick = onImageClick,
                                        onLongClick = onLongClick,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed interface ParagraphPart {
    data class TextLines(val lines: List<List<MarkdownInline>>) : ParagraphPart
    data class ImagePart(val image: MarkdownInline.Image) : ParagraphPart
    data class MathPart(val math: MarkdownInline.InlineMath) : ParagraphPart
}

@Composable
private fun MarkdownParagraphBlock(
    lines: List<List<MarkdownInline>>,
    textColor: Color,
    linkColor: Color,
    mentionLookup: MentionDisplayLookup,
    selfUin: Long,
    mentionAtMeBg: Color,
    mentionAtMeFg: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    staticExportMode: Boolean,
    isStreaming: Boolean = false,
    revealedSpoilers: Set<String>,
    onRevealSpoiler: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onClickMention: (Long, String) -> Unit,
    onImageClick: (url: String, alt: String) -> Unit,
    onLongClick: () -> Unit,
) {
    val parts = remember(lines) { splitParagraphParts(lines) }
    val lineHeightSp = baseFontSizeSp * 1.48f
    val appFontFamily = LocalLiuliFontFamily.current
    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val linkClickForwarder: (String) -> Unit = remember { { url -> currentOnLinkClick(url) } }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        parts.forEach { part ->
            when (part) {
                is ParagraphPart.ImagePart -> {
                    MarkdownImageBlock(
                        image = part.image,
                        placeholderBg = textColor.copy(alpha = 0.08f),
                        placeholderFg = textColor.copy(alpha = 0.7f),
                        previewMode = previewMode,
                        onClick = { onImageClick(part.image.url, part.image.alt) },
                        onLongClick = onLongClick,
                    )
                }

                is ParagraphPart.MathPart -> {
                    MarkdownDisplayMathBlock(
                        block = MarkdownBlock.DisplayMath(part.math.nodes, part.math.rawExpression),
                        textColor = textColor,
                        baseFontSizeSp = baseFontSizeSp,
                        staticExportMode = staticExportMode,
                    )
                }

                is ParagraphPart.TextLines -> {
                    val annotated = remember(part.lines, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, isStreaming, revealedSpoilers) {
                        buildInlineAnnotatedStringCached(
                            lines = part.lines,
                            textColor = textColor,
                            linkColor = linkColor,
                            mentionLookup = mentionLookup,
                            selfUin = selfUin,
                            mentionAtMeBg = mentionAtMeBg,
                            mentionAtMeFg = mentionAtMeFg,
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
                            isStreaming = isStreaming,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = linkClickForwarder,
                            onClickMention = onClickMention,
                        )
                    }
                    val inlineFaces = rememberDesktopMarkdownInlineFaces(
                        lines = part.lines,
                        faceSizeSp = lineHeightSp,
                    )
                    MarkdownRichText(
                        text = annotated,
                        style = TextStyle(
                            color = textColor,
                            fontSize = baseFontSizeSp.sp,
                            lineHeight = lineHeightSp.sp,
                            fontFamily = appFontFamily,
                        ),
                        textColor = textColor,
                        inlineContent = inlineFaces,
                    )
                }
            }
        }
    }
}

private fun splitParagraphParts(lines: List<List<MarkdownInline>>): List<ParagraphPart> {
    val parts = mutableListOf<ParagraphPart>()
    val pendingTextLines = mutableListOf<List<MarkdownInline>>()

    fun flushTextLines() {
        if (pendingTextLines.isNotEmpty()) {
            parts.add(ParagraphPart.TextLines(pendingTextLines.toList()))
            pendingTextLines.clear()
        }
    }

    for (line in lines) {
        val singleMath = line.singleOrNull() as? MarkdownInline.InlineMath
        if (singleMath != null && MessageMarkdownParser.hasStructuralTexNodes(singleMath.nodes)) {
            flushTextLines()
            parts.add(ParagraphPart.MathPart(singleMath))
            continue
        }
        if (line.none { it is MarkdownInline.Image }) {
            pendingTextLines.add(line)
            continue
        }
        val currentRun = mutableListOf<MarkdownInline>()
        for (inline in line) {
            if (inline is MarkdownInline.Image) {
                if (currentRun.isNotEmpty()) {
                    pendingTextLines.add(currentRun.toList())
                    currentRun.clear()
                }
                flushTextLines()
                parts.add(ParagraphPart.ImagePart(inline))
            } else {
                currentRun.add(inline)
            }
        }
        if (currentRun.isNotEmpty()) {
            pendingTextLines.add(currentRun.toList())
        }
    }
    flushTextLines()
    return parts
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MarkdownImageBlock(
    image: MarkdownInline.Image,
    placeholderBg: Color,
    placeholderFg: Color,
    previewMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val mediaScale = sanitizeChatMediaPreviewScale(LocalChatMediaPreviewScale.current)
    val minWidthDp = (120f * mediaScale).coerceAtLeast(72f)
    val maxWidthDp = 340f * mediaScale
    val minHeightWithAspectDp = (56f * mediaScale).coerceAtLeast(36f)
    val maxHeightWithAspectDp = 300f * mediaScale
    val minHeightFallbackDp = (96f * mediaScale).coerceAtLeast(56f)
    val maxHeightFallbackDp = 260f * mediaScale
    val aspect = remember(image.widthPx, image.heightPx) {
        val w = image.widthPx
        val h = image.heightPx
        if (w != null && h != null && w > 0 && h > 0) {
            (w.toFloat() / h.toFloat()).coerceIn(0.45f, 2.4f)
        } else {
            null
        }
    }
    val boxModifier = Modifier
        .widthIn(min = minWidthDp.dp, max = maxWidthDp.dp)
        .then(
            if (aspect != null) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect)
                    .heightIn(min = minHeightWithAspectDp.dp, max = maxHeightWithAspectDp.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeightFallbackDp.dp, max = maxHeightFallbackDp.dp)
            },
        )
        .clip(MarkdownImageShape)
        .background(placeholderBg)
        .desktopInAppDraggable(
            enabled = !previewMode,
            key = image.url,
        ) {
            DesktopDragPayload.RemoteImage(
                url = image.url,
                suggestedName = image.alt.takeIf { it.isNotBlank() },
            )
        }
        .combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            enabled = !previewMode,
            onClick = onClick,
            onLongClick = onLongClick,
        )

    val imageCacheKey = remember(image.url) { MediaCacheKey.forUrl(image.url) }
    val decodeMaxDimPx = with(LocalDensity.current) { (360f * mediaScale).dp.roundToPx() }.coerceIn(256, 1440)
    Box(
        modifier = boxModifier,
        contentAlignment = Alignment.Center,
    ) {
        CachedMediaImage(
            cacheKey = imageCacheKey,
            roomId = 0L,
            messageId = "",
            category = MediaCacheCategory.PHOTOS,
            url = image.url,
            contentDescription = image.alt.ifBlank { "图片" },
            contentScale = if (aspect != null) ContentScale.Crop else ContentScale.Fit,
            maxDimensionPx = decodeMaxDimPx,
            spinnerSize = 36.dp,
            errorContent = { retry ->
                Text(
                    text = image.alt.ifBlank { "[图片加载失败，点击重试]" },
                    fontSize = 12.sp,
                    color = placeholderFg,
                    modifier = Modifier
                        .clickable(enabled = !previewMode) { retry() }
                        .padding(12.dp),
                )
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun MarkdownBulletListBlock(
    list: MarkdownBlock.BulletList,
    textColor: Color,
    linkColor: Color,
    mentionLookup: MentionDisplayLookup,
    selfUin: Long,
    mentionAtMeBg: Color,
    mentionAtMeFg: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    staticExportMode: Boolean,
    isStreaming: Boolean = false,
    revealedSpoilers: Set<String>,
    onRevealSpoiler: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onClickMention: (Long, String) -> Unit,
    onImageClick: (url: String, alt: String) -> Unit,
    onLongClick: () -> Unit,
    depth: Int = 0,
) {
    val unorderedBullet = when (depth) {
        0 -> "•"
        1 -> "◦"
        else -> "▪"
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        list.items.forEachIndexed { idx, item ->
            Row(
                verticalAlignment = Alignment.Top,
            ) {
                if (item.checked != null) {
                    val checked = item.checked == true
                    val boxTopPad = ((baseFontSizeSp * 1.48f - 14f) / 2f).coerceAtLeast(2f).dp
                    Box(
                        modifier = Modifier
                            .padding(top = boxTopPad, end = 7.dp)
                            .size(14.dp)
                            .clip(MarkdownCheckboxShape)
                            .background(if (checked) linkColor.copy(alpha = 0.85f) else Color.Transparent)
                            .border(
                                width = 1.1.dp,
                                color = if (checked) linkColor else textColor.copy(alpha = 0.42f),
                                shape = MarkdownCheckboxShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (checked) {
                            Canvas(modifier = Modifier.size(9.dp)) {
                                val path = Path().apply {
                                    moveTo(size.width * 0.14f, size.height * 0.52f)
                                    lineTo(size.width * 0.42f, size.height * 0.78f)
                                    lineTo(size.width * 0.88f, size.height * 0.24f)
                                }
                                drawPath(
                                    path = path,
                                    color = Color.White,
                                    style = Stroke(
                                        width = 1.6.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round,
                                    ),
                                )
                            }
                        }
                    }
                } else {
                    val marker = if (list.ordered) "${list.startNumber + idx}." else unorderedBullet
                    Text(
                        text = marker,
                        fontSize = baseFontSizeSp.sp,
                        lineHeight = (baseFontSizeSp * 1.48f).sp,
                        fontWeight = if (list.ordered) FontWeight.Medium else FontWeight.SemiBold,
                        color = textColor.copy(alpha = 0.72f),
                        modifier = Modifier.widthIn(min = if (list.ordered) 20.dp else 14.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (item.lines.isNotEmpty()) {
                        MarkdownParagraphBlock(
                            lines = item.lines,
                            textColor = if (item.checked == true) textColor.copy(alpha = 0.72f) else textColor,
                            linkColor = linkColor,
                            mentionLookup = mentionLookup,
                            selfUin = selfUin,
                            mentionAtMeBg = mentionAtMeBg,
                            mentionAtMeFg = mentionAtMeFg,
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
                            staticExportMode = staticExportMode,
                            isStreaming = isStreaming,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = onLinkClick,
                            onClickMention = onClickMention,
                            onImageClick = onImageClick,
                            onLongClick = onLongClick,
                        )
                    }
                    item.nestedLists.forEach { nested ->
                        MarkdownBulletListBlock(
                            list = nested,
                            textColor = textColor,
                            linkColor = linkColor,
                            mentionLookup = mentionLookup,
                            selfUin = selfUin,
                            mentionAtMeBg = mentionAtMeBg,
                            mentionAtMeFg = mentionAtMeFg,
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
                            staticExportMode = staticExportMode,
                            isStreaming = isStreaming,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = onLinkClick,
                            onClickMention = onClickMention,
                            onImageClick = onImageClick,
                            onLongClick = onLongClick,
                            depth = depth + 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownCodeBlock(
    block: MarkdownBlock.CodeBlock,
    textColor: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    staticExportMode: Boolean,
) {
    val scope = rememberCoroutineScope()
    var copied by remember(block.code) { mutableStateOf(false) }
    val isDarkSurface = textColor.luminance() > 0.5f
    val borderColor = textColor.copy(alpha = 0.14f)
    val headerBg = textColor.copy(alpha = if (isDarkSurface) 0.075f else 0.06f)
    val bodyBg = if (isDarkSurface) Color.Black.copy(alpha = 0.22f) else textColor.copy(alpha = 0.035f)
    val highlightedCode = remember(block.code, block.language, isDarkSurface) {
        buildHighlightedCodeAnnotatedString(
            code = block.code,
            language = block.language,
            isDarkSurface = isDarkSurface,
        )
    }
    val showHeader = !staticExportMode || block.language.isNotBlank()

    val codeTextStyle = TextStyle(
        color = textColor,
        fontFamily = FontFamily.Monospace,
        fontSize = (baseFontSizeSp * 0.86f).sp,
        lineHeight = (baseFontSizeSp * 1.32f).sp,
    )

    MarkdownCompactCodeCardLayout(
        showHeader = showHeader,
        headerBg = headerBg,
        dividerColor = borderColor,
        modifier = Modifier
            .clip(MarkdownCodeShape)
            .background(bodyBg)
            .border(0.8.dp, borderColor, MarkdownCodeShape),
        languageLabel = {
            Text(
                text = block.language.ifBlank { "text" },
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = textColor.copy(alpha = 0.68f),
                fontFamily = FontFamily.Monospace,
            )
        },
        copyAction = {
            if (!staticExportMode) {
                Box(
                    modifier = Modifier
                        .clip(MarkdownPillShape)
                        .background(textColor.copy(alpha = 0.09f))
                        .clickable(enabled = !previewMode) {
                            DesktopPlatform.copyTextToClipboard(block.code)
                            copied = true
                            scope.launch {
                                delay(1200L)
                                copied = false
                            }
                        }
                        .padding(horizontal = 9.dp, vertical = 2.5.dp),
                ) {
                    Text(
                        text = if (copied) "已复制" else "复制",
                        fontSize = 11.sp,
                        color = textColor.copy(alpha = 0.88f),
                    )
                }
            }
        },
        codeBody = {
            if (staticExportMode) {
                Box(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                ) {
                    BasicText(
                        text = highlightedCode,
                        style = codeTextStyle,
                        softWrap = true,
                    )
                }
            } else {
                val codeScrollState = rememberScrollState()
                val hasCodeScroll by remember(codeScrollState) { derivedStateOf { codeScrollState.maxValue > 0 } }
                Box {
                    Box(
                        modifier = Modifier
                            .horizontalScroll(codeScrollState)
                            .padding(
                                start = 12.dp,
                                end = 12.dp,
                                top = 9.dp,
                                bottom = if (hasCodeScroll) 13.dp else 9.dp,
                            ),
                    ) {
                        BasicText(
                            text = highlightedCode,
                            style = codeTextStyle,
                        )
                    }
                    DesktopHorizontalScrollbarOverlay(scrollState = codeScrollState, compact = true)
                }
            }
        },
    )
}

@Composable
private fun MarkdownDisplayMathBlock(
    block: MarkdownBlock.DisplayMath,
    textColor: Color,
    baseFontSizeSp: Float,
    staticExportMode: Boolean,
) {
    val appFontFamily = LocalLiuliFontFamily.current
    if (staticExportMode) {
        Box(
            modifier = Modifier.padding(vertical = 3.dp),
        ) {
            MarkdownDisplayMathView(
                nodes = block.nodes,
                textColor = textColor,
                baseFontSizeSp = baseFontSizeSp,
                appFontFamily = appFontFamily,
                fitToWidth = true,
            )
        }
    } else {
        val mathScrollState = rememberScrollState()
        val hasMathScroll by remember(mathScrollState) { derivedStateOf { mathScrollState.maxValue > 0 } }
        Box {
            Box(
                modifier = Modifier
                    .horizontalScroll(mathScrollState)
                    .padding(top = 3.dp, bottom = if (hasMathScroll) 8.dp else 3.dp),
            ) {
                MarkdownDisplayMathView(
                    nodes = block.nodes,
                    textColor = textColor,
                    baseFontSizeSp = baseFontSizeSp,
                    appFontFamily = appFontFamily,
                    fitToWidth = false,
                )
            }
            DesktopHorizontalScrollbarOverlay(scrollState = mathScrollState, compact = true)
        }
    }
}

private class TableGridGeometry {
    var colWidths: IntArray = IntArray(0)
    var rowHeights: IntArray = IntArray(0)
    var dividerPx: Int = 1
    var headerDividerPx: Int = 1
}

@Composable
private fun MarkdownTableBlock(
    table: MarkdownBlock.Table,
    textColor: Color,
    linkColor: Color,
    mentionLookup: MentionDisplayLookup,
    selfUin: Long,
    mentionAtMeBg: Color,
    mentionAtMeFg: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    staticExportMode: Boolean,
    isStreaming: Boolean = false,
    revealedSpoilers: Set<String>,
    onRevealSpoiler: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onClickMention: (Long, String) -> Unit,
) {
    val columnCount = table.headers.size
    if (columnCount <= 0) return

    val isDarkSurface = textColor.luminance() > 0.5f
    val borderColor = textColor.copy(alpha = 0.18f)
    val headerDividerColor = textColor.copy(alpha = 0.20f)
    val rowDividerColor = textColor.copy(alpha = 0.11f)
    val colDividerColor = textColor.copy(alpha = 0.10f)
    val surfaceBg = textColor.copy(alpha = if (isDarkSurface) 0.03f else 0.02f)
    val headerBg = textColor.copy(alpha = if (isDarkSurface) 0.095f else 0.075f)
    val zebraBg = textColor.copy(alpha = if (isDarkSurface) 0.032f else 0.025f)
    val cellFontSizeSp = baseFontSizeSp * 0.92f
    val cellFontSize = cellFontSizeSp.sp
    val cellLineHeight = (cellFontSizeSp * 1.42f).sp

    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val linkClickForwarder: (String) -> Unit = remember { { url -> currentOnLinkClick(url) } }
    val tableScrollState = rememberScrollState()
    val hasTableScroll by remember(tableScrollState) { derivedStateOf { tableScrollState.maxValue > 0 } }
    val density = LocalDensity.current
    val dividerPx = with(density) { 0.75.dp.roundToPx().coerceAtLeast(1) }
    val headerDividerPx = with(density) { 1.dp.roundToPx().coerceAtLeast(1) }
    val borderStrokePx = with(density) { 0.85.dp.roundToPx().coerceAtLeast(1) }
    val minColPx = with(density) { 52.dp.roundToPx() }
    val softMinColPx = with(density) { 104.dp.roundToPx() }
    val maxScrollColPx = with(density) { 360.dp.roundToPx() }
    val geometry = remember { TableGridGeometry() }

    val allRows = remember(table.headers, table.rows) {
        buildList(table.rows.size + 1) {
            add(table.headers)
            addAll(table.rows)
        }
    }
    val rowCount = allRows.size

    BoxWithConstraints {
        val availableTotalPx = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            with(density) { 560.dp.roundToPx() }
        }
        val availableInnerPx = (availableTotalPx - dividerPx * (columnCount - 1) - borderStrokePx * 2)
            .coerceAtLeast(minColPx)

        val appFontFamily = LocalLiuliFontFamily.current
        Box {
            Box(
                modifier = if (staticExportMode) {
                    Modifier
                } else {
                    Modifier
                        .horizontalScroll(tableScrollState)
                        .padding(bottom = if (hasTableScroll) 6.dp else 0.dp)
                },
            ) {
                Layout(
                    modifier = Modifier
                        .clip(MarkdownTableShape)
                        .background(surfaceBg)
                        .drawBehind {
                            val cols = geometry.colWidths
                            val rows = geometry.rowHeights
                            if (cols.isEmpty() || rows.isEmpty()) return@drawBehind
                            val divPx = geometry.dividerPx.toFloat()
                            val headDivPx = geometry.headerDividerPx.toFloat()

                            // Full-width header background
                            val headerH = rows[0].toFloat()
                            drawRect(
                                color = headerBg,
                                topLeft = Offset.Zero,
                                size = Size(size.width, headerH),
                            )

                            // Body row zebra tints and full-width horizontal dividers
                            var y = headerH
                            for (r in 1 until rows.size) {
                                val hDiv = if (r == 1) headDivPx else divPx
                                drawRect(
                                    color = if (r == 1) headerDividerColor else rowDividerColor,
                                    topLeft = Offset(0f, y),
                                    size = Size(size.width, hDiv),
                                )
                                y += hDiv
                                val rowH = rows[r].toFloat()
                                if (r % 2 == 0) {
                                    drawRect(
                                        color = zebraBg,
                                        topLeft = Offset(0f, y),
                                        size = Size(size.width, rowH),
                                    )
                                }
                                y += rowH
                            }

                            // Full-height vertical column dividers
                            var x = 0f
                            for (c in 0 until cols.size - 1) {
                                x += cols[c].toFloat()
                                drawRect(
                                    color = colDividerColor,
                                    topLeft = Offset(x, 0f),
                                    size = Size(divPx, size.height),
                                )
                                x += divPx
                            }
                        }
                        .border(0.85.dp, borderColor, MarkdownTableShape),
                    content = {
                        allRows.forEachIndexed { rowIdx, rowCells ->
                            val isHeader = rowIdx == 0
                            for (colIdx in 0 until columnCount) {
                                val cell = rowCells.getOrNull(colIdx).orEmpty()
                                val align = table.alignments.getOrNull(colIdx) ?: MarkdownTableAlignment.LEFT
                                val boxAlign = when (align) {
                                    MarkdownTableAlignment.CENTER -> Alignment.Center
                                    MarkdownTableAlignment.RIGHT -> Alignment.CenterEnd
                                    MarkdownTableAlignment.LEFT -> Alignment.CenterStart
                                }
                                val textAlign = when (align) {
                                    MarkdownTableAlignment.CENTER -> TextAlign.Center
                                    MarkdownTableAlignment.RIGHT -> TextAlign.End
                                    MarkdownTableAlignment.LEFT -> TextAlign.Start
                                }
                                val cellLines = remember(cell) { listOf(cell) }
                                val annotated = remember(cellLines, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, cellFontSizeSp, previewMode, isStreaming, revealedSpoilers) {
                                    buildInlineAnnotatedStringCached(
                                        lines = cellLines,
                                        textColor = textColor,
                                        linkColor = linkColor,
                                        mentionLookup = mentionLookup,
                                        selfUin = selfUin,
                                        mentionAtMeBg = mentionAtMeBg,
                                        mentionAtMeFg = mentionAtMeFg,
                                        baseFontSizeSp = cellFontSizeSp,
                                        previewMode = previewMode,
                                        isStreaming = isStreaming,
                                        revealedSpoilers = revealedSpoilers,
                                        onRevealSpoiler = onRevealSpoiler,
                                        onLinkClick = linkClickForwarder,
                                        onClickMention = onClickMention,
                                    )
                                }
                                val cellInlineFaces = rememberDesktopMarkdownInlineFaces(
                                    lines = cellLines,
                                    faceSizeSp = cellFontSizeSp * 1.42f,
                                )
                                Box(
                                    modifier = Modifier.padding(
                                        horizontal = if (staticExportMode) 9.dp else 12.dp,
                                        vertical = if (isHeader) 8.dp else 7.dp,
                                    ),
                                    contentAlignment = boxAlign,
                                ) {
                                    MarkdownRichText(
                                        text = annotated,
                                        style = TextStyle(
                                            color = textColor,
                                            fontSize = cellFontSize,
                                            lineHeight = cellLineHeight,
                                            fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
                                            textAlign = textAlign,
                                            fontFamily = appFontFamily,
                                        ),
                                        textColor = textColor,
                                        inlineContent = cellInlineFaces,
                                    )
                                }
                            }
                        }
                    },
                ) { measurables, _ ->
                    val naturalColW = IntArray(columnCount)
                    for (r in 0 until rowCount) {
                        for (c in 0 until columnCount) {
                            val idx = r * columnCount + c
                            val w = measurables[idx].maxIntrinsicWidth(Constraints.Infinity) + 4
                            if (w > naturalColW[c]) naturalColW[c] = w
                        }
                    }

                    val colWidths = MarkdownTableLayoutMath.computeColumnWidths(
                        naturalWidthsPx = naturalColW,
                        availableInnerWidthPx = availableInnerPx,
                        minColumnWidthPx = minColPx,
                        softMinColumnWidthPx = softMinColPx,
                        maxScrollColumnWidthPx = maxScrollColPx,
                    )

                    val placeables = Array(rowCount) { r ->
                        Array(columnCount) { c ->
                            val colW = colWidths[c].coerceAtLeast(1)
                            measurables[r * columnCount + c].measure(
                                Constraints(
                                    minWidth = colW,
                                    maxWidth = colW,
                                    minHeight = 0,
                                    maxHeight = Constraints.Infinity,
                                ),
                            )
                        }
                    }

                    val rowHeights = IntArray(rowCount) { r ->
                        var maxH = 0
                        for (c in 0 until columnCount) {
                            val h = placeables[r][c].height
                            if (h > maxH) maxH = h
                        }
                        maxH
                    }

                    val totalW = colWidths.sum() + dividerPx * (columnCount - 1)
                    val totalH = rowHeights.sum() + if (rowCount > 1) {
                        headerDividerPx + dividerPx * (rowCount - 2)
                    } else {
                        0
                    }

                    geometry.colWidths = colWidths
                    geometry.rowHeights = rowHeights
                    geometry.dividerPx = dividerPx
                    geometry.headerDividerPx = headerDividerPx

                    layout(totalW.coerceAtLeast(1), totalH.coerceAtLeast(1)) {
                        var y = 0
                        for (r in 0 until rowCount) {
                            var x = 0
                            val rowH = rowHeights[r]
                            for (c in 0 until columnCount) {
                                val p = placeables[r][c]
                                val cellY = if (r == 0) y + (rowH - p.height) / 2 else y
                                p.placeRelative(x, cellY)
                                x += colWidths[c] + dividerPx
                            }
                            y += rowH + if (r == 0) headerDividerPx else dividerPx
                        }
                    }
                }
            }
            if (!staticExportMode) {
                DesktopHorizontalScrollbarOverlay(scrollState = tableScrollState, compact = true)
            }
        }
    }
}

@Composable
private fun MarkdownRichText(
    text: AnnotatedString,
    style: TextStyle,
    textColor: Color,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    val codeRanges = remember(text) {
        text.getStringAnnotations(INLINE_CODE_ANNOTATION_TAG, 0, text.length)
    }
    val kbdRanges = remember(text) {
        text.getStringAnnotations(INLINE_KBD_ANNOTATION_TAG, 0, text.length)
    }
    val highlightRanges = remember(text) {
        text.getStringAnnotations(INLINE_HIGHLIGHT_ANNOTATION_TAG, 0, text.length)
    }
    val spoilerMaskedRanges = remember(text) {
        text.getStringAnnotations(INLINE_SPOILER_MASKED_TAG, 0, text.length)
    }
    val spoilerRevealedRanges = remember(text) {
        text.getStringAnnotations(INLINE_SPOILER_REVEALED_TAG, 0, text.length)
    }
    if (codeRanges.isEmpty() &&
        kbdRanges.isEmpty() &&
        highlightRanges.isEmpty() &&
        spoilerMaskedRanges.isEmpty() &&
        spoilerRevealedRanges.isEmpty()
    ) {
        BasicText(
            text = text,
            style = style,
            inlineContent = inlineContent,
            modifier = modifier,
        )
        return
    }
    val isDarkSurface = textColor.luminance() > 0.5f
    val pillBg = textColor.copy(alpha = if (isDarkSurface) 0.115f else 0.075f)
    val pillBorder = textColor.copy(alpha = if (isDarkSurface) 0.15f else 0.11f)
    val kbdBg = textColor.copy(alpha = if (isDarkSurface) 0.14f else 0.08f)
    val kbdBorder = textColor.copy(alpha = if (isDarkSurface) 0.30f else 0.24f)
    val highlightBg = if (isDarkSurface) Color(0x52FACC15) else Color(0x70FEF08A)
    val spoilerMaskedBg = textColor.copy(alpha = if (isDarkSurface) 0.26f else 0.22f)
    val spoilerDotColor = textColor.copy(alpha = if (isDarkSurface) 0.42f else 0.34f)
    val spoilerRevealedBg = textColor.copy(alpha = if (isDarkSurface) 0.10f else 0.07f)
    var textLayoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }

    BasicText(
        text = text,
        style = style,
        inlineContent = inlineContent,
        onTextLayout = { textLayoutResult = it },
        modifier = modifier.drawBehind {
            val layout = textLayoutResult ?: return@drawBehind
            val textLen = text.length
            if (textLen <= 0 || layout.layoutInput.text.length != textLen) return@drawBehind
            val cornerPx = 4.5.dp.toPx()
            val strokePx = 0.65.dp.toPx()
            val vPadPx = 1.dp.toPx()
            val lineInsetPx = 0.5.dp.toPx()
            val radius = CornerRadius(cornerPx, cornerPx)

            fun forEachVisualSegment(
                annotations: List<AnnotatedString.Range<String>>,
                drawSegment: (left: Float, top: Float, width: Float, height: Float) -> Unit,
            ) {
                for (ann in annotations) {
                    val start = ann.start.coerceIn(0, textLen - 1)
                    val end = ann.end.coerceIn(start + 1, textLen)
                    val firstLine = layout.getLineForOffset(start)
                    val lastLine = layout.getLineForOffset((end - 1).coerceAtLeast(start))
                    for (line in firstLine..lastLine) {
                        val segStart = maxOf(start, layout.getLineStart(line))
                        val segEnd = minOf(end, layout.getLineEnd(line, visibleEnd = true))
                        if (segEnd <= segStart) continue
                        var minLeft = Float.POSITIVE_INFINITY
                        var maxRight = Float.NEGATIVE_INFINITY
                        var minTop = Float.POSITIVE_INFINITY
                        var maxBottom = Float.NEGATIVE_INFINITY
                        for (idx in segStart until segEnd) {
                            val box = layout.getBoundingBox(idx)
                            if (box.right > box.left) {
                                if (box.left < minLeft) minLeft = box.left
                                if (box.right > maxRight) maxRight = box.right
                                if (box.top < minTop) minTop = box.top
                                if (box.bottom > maxBottom) maxBottom = box.bottom
                            }
                        }
                        if (!minLeft.isFinite() || maxRight <= minLeft) continue
                        val lineTop = layout.getLineTop(line) + lineInsetPx
                        val lineBottom = layout.getLineBottom(line) - lineInsetPx
                        val rectTop = (minTop - vPadPx).coerceAtLeast(lineTop)
                        val rectBottom = (maxBottom + vPadPx).coerceAtMost(lineBottom)
                        val finalTop = if (rectBottom > rectTop) rectTop else lineTop
                        val finalBottom = if (rectBottom > rectTop) rectBottom else lineBottom
                        drawSegment(minLeft, finalTop, maxRight - minLeft, (finalBottom - finalTop).coerceAtLeast(1f))
                    }
                }
            }

            forEachVisualSegment(highlightRanges) { l, t, w, h ->
                drawRoundRect(
                    color = highlightBg,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx()),
                )
            }

            forEachVisualSegment(codeRanges) { l, t, w, h ->
                drawRoundRect(
                    color = pillBg,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    cornerRadius = radius,
                )
                drawRoundRect(
                    color = pillBorder,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    cornerRadius = radius,
                    style = Stroke(width = strokePx),
                )
            }

            forEachVisualSegment(kbdRanges) { l, t, w, h ->
                val kbdRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                val bevelPx = 1.4.dp.toPx()
                drawRoundRect(
                    color = kbdBorder,
                    topLeft = Offset(l, t + bevelPx),
                    size = Size(w, h),
                    cornerRadius = kbdRadius,
                )
                drawRoundRect(
                    color = kbdBg,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    cornerRadius = kbdRadius,
                )
                drawRoundRect(
                    color = kbdBorder,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    cornerRadius = kbdRadius,
                    style = Stroke(width = 0.85.dp.toPx()),
                )
            }

            forEachVisualSegment(spoilerRevealedRanges) { l, t, w, h ->
                drawRoundRect(
                    color = spoilerRevealedBg,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    cornerRadius = radius,
                )
            }

            forEachVisualSegment(spoilerMaskedRanges) { l, t, w, h ->
                drawRoundRect(
                    color = spoilerMaskedBg,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    cornerRadius = radius,
                )
                val step = 5.5.dp.toPx()
                val dotRadius = 0.9.dp.toPx()
                var rowIdx = 0
                var y = t + step * 0.45f
                while (y < t + h - dotRadius) {
                    var x = l + (if (rowIdx % 2 == 0) step * 0.45f else step * 0.95f)
                    while (x < l + w - dotRadius) {
                        drawCircle(color = spoilerDotColor, radius = dotRadius, center = Offset(x, y))
                        x += step
                    }
                    y += step * 0.72f
                    rowIdx++
                }
            }
        },
    )
}

private fun buildHighlightedCodeAnnotatedString(
    code: String,
    language: String,
    isDarkSurface: Boolean,
): AnnotatedString {
    val tokens = MarkdownCodeHighlighter.tokenize(code, language)
    if (tokens.isEmpty()) return AnnotatedString(code)
    val keywordColor = if (isDarkSurface) Color(0xFF7DD3FC) else Color(0xFF2563EB)
    val stringColor = if (isDarkSurface) Color(0xFF86EFAC) else Color(0xFF15803D)
    val commentColor = if (isDarkSurface) Color(0xFF94A3B8) else Color(0xFF64748B)
    val numberColor = if (isDarkSurface) Color(0xFFFCD34D) else Color(0xFFB45309)
    val typeColor = if (isDarkSurface) Color(0xFFC4B5FD) else Color(0xFF7C3AED)
    val propertyColor = if (isDarkSurface) Color(0xFF67E8F9) else Color(0xFF0F766E)
    return buildAnnotatedString {
        append(code)
        for (token in tokens) {
            val style = when (token.kind) {
                MarkdownCodeTokenKind.KEYWORD -> SpanStyle(color = keywordColor, fontWeight = FontWeight.Medium)
                MarkdownCodeTokenKind.STRING -> SpanStyle(color = stringColor)
                MarkdownCodeTokenKind.COMMENT -> SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)
                MarkdownCodeTokenKind.NUMBER -> SpanStyle(color = numberColor)
                MarkdownCodeTokenKind.TYPE_OR_ANNOTATION -> SpanStyle(color = typeColor)
                MarkdownCodeTokenKind.PROPERTY -> SpanStyle(color = propertyColor)
            }
            addStyle(style, token.start, token.end)
        }
    }
}

private fun buildInlineAnnotatedString(
    lines: List<List<MarkdownInline>>,
    textColor: Color,
    linkColor: Color,
    mentionLookup: MentionDisplayLookup,
    selfUin: Long,
    mentionAtMeBg: Color,
    mentionAtMeFg: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    revealedSpoilers: Set<String> = emptySet(),
    onRevealSpoiler: (String) -> Unit = {},
    onLinkClick: (String) -> Unit,
    onClickMention: (Long, String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    val spoilerCounter = intArrayOf(0)
    lines.forEachIndexed { idx, line ->
        if (idx > 0) append('\n')
        appendInlines(
            inlines = line,
            textColor = textColor,
            linkColor = linkColor,
            mentionLookup = mentionLookup,
            selfUin = selfUin,
            mentionAtMeBg = mentionAtMeBg,
            mentionAtMeFg = mentionAtMeFg,
            baseFontSizeSp = baseFontSizeSp,
            previewMode = previewMode,
            revealedSpoilers = revealedSpoilers,
            onRevealSpoiler = onRevealSpoiler,
            spoilerCounter = spoilerCounter,
            onLinkClick = onLinkClick,
            onClickMention = onClickMention,
        )
    }
}

private fun AnnotatedString.Builder.appendInlines(
    inlines: List<MarkdownInline>,
    textColor: Color,
    linkColor: Color,
    mentionLookup: MentionDisplayLookup,
    selfUin: Long,
    mentionAtMeBg: Color,
    mentionAtMeFg: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    revealedSpoilers: Set<String>,
    onRevealSpoiler: (String) -> Unit,
    spoilerCounter: IntArray,
    onLinkClick: (String) -> Unit,
    onClickMention: (Long, String) -> Unit,
) {
    inlines.forEachIndexed { idx, inline ->
        when (inline) {
            is MarkdownInline.Text -> append(inline.text)

            is MarkdownInline.Code -> {
                if (inline.code.isNotEmpty()) {
                    val startIdx = length
                    val padStyle = SpanStyle(fontSize = (baseFontSizeSp * 0.42f).sp)
                    withStyle(padStyle) { append("\u00A0") }
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = (baseFontSizeSp * 0.87f).sp,
                        ),
                    ) {
                        append(inline.code)
                    }
                    withStyle(padStyle) { append("\u00A0") }
                    addStringAnnotation(INLINE_CODE_ANNOTATION_TAG, "", startIdx, length)
                }
            }

            is MarkdownInline.KeyboardKey -> {
                if (inline.text.isNotEmpty()) {
                    val startIdx = length
                    val padStyle = SpanStyle(fontSize = (baseFontSizeSp * 0.42f).sp)
                    withStyle(padStyle) { append("\u00A0") }
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = (baseFontSizeSp * 0.83f).sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    ) {
                        append(inline.text)
                    }
                    withStyle(padStyle) { append("\u00A0") }
                    addStringAnnotation(INLINE_KBD_ANNOTATION_TAG, "", startIdx, length)
                }
            }

            is MarkdownInline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
            }

            is MarkdownInline.BoldUnderline -> withStyle(
                SpanStyle(
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline,
                ),
            ) {
                appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
            }

            is MarkdownInline.Underline -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
            }

            is MarkdownInline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
            }

            is MarkdownInline.BoldItalic -> withStyle(
                SpanStyle(
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                ),
            ) {
                appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
            }

            is MarkdownInline.Strikethrough -> withStyle(
                SpanStyle(textDecoration = TextDecoration.LineThrough),
            ) {
                appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
            }

            is MarkdownInline.Highlight -> {
                val startIdx = length
                appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
                if (length > startIdx) {
                    addStringAnnotation(INLINE_HIGHLIGHT_ANNOTATION_TAG, "", startIdx, length)
                }
            }

            is MarkdownInline.Spoiler -> {
                val spoilerId = spoilerCounter[0]++
                val spoilerKey = "sp_${spoilerId}_${inline.children.hashCode()}"
                val isRevealed = spoilerKey in revealedSpoilers
                val startIdx = length
                if (isRevealed) {
                    appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
                    if (length > startIdx) {
                        addStringAnnotation(INLINE_SPOILER_REVEALED_TAG, spoilerKey, startIdx, length)
                    }
                } else if (previewMode) {
                    withStyle(SpanStyle(color = Color.Transparent)) {
                        appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, true, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
                    }
                    if (length > startIdx) {
                        addStringAnnotation(INLINE_SPOILER_MASKED_TAG, spoilerKey, startIdx, length)
                    }
                } else {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = spoilerKey,
                            styles = TextLinkStyles(style = SpanStyle(color = Color.Transparent)),
                            linkInteractionListener = { onRevealSpoiler(spoilerKey) },
                        ),
                    ) {
                        appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, true, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
                    }
                    if (length > startIdx) {
                        addStringAnnotation(INLINE_SPOILER_MASKED_TAG, spoilerKey, startIdx, length)
                    }
                }
            }

            is MarkdownInline.Subscript -> withStyle(
                SpanStyle(
                    fontSize = (baseFontSizeSp * 0.75f).sp,
                    baselineShift = BaselineShift(-0.22f),
                ),
            ) {
                appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
            }

            is MarkdownInline.Superscript -> withStyle(
                SpanStyle(
                    fontSize = (baseFontSizeSp * 0.75f).sp,
                    baselineShift = BaselineShift(0.32f),
                ),
            ) {
                appendInlines(inline.children, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
            }

            is MarkdownInline.FootnoteRef -> withStyle(
                SpanStyle(
                    color = linkColor,
                    fontSize = (baseFontSizeSp * 0.72f).sp,
                    fontWeight = FontWeight.Medium,
                    baselineShift = BaselineShift(0.35f),
                ),
            ) {
                append("[${inline.displayIndex}]")
            }

            MarkdownInline.LineBreak -> append('\n')

            is MarkdownInline.Link -> {
                val linkStyle = SpanStyle(
                    color = linkColor,
                    textDecoration = TextDecoration.Underline,
                )
                if (previewMode) {
                    withStyle(linkStyle) {
                        appendInlines(inline.label, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, true, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
                    }
                } else {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = inline.url,
                            styles = TextLinkStyles(style = linkStyle),
                            linkInteractionListener = { onLinkClick(inline.url) },
                        ),
                    ) {
                        appendInlines(inline.label, textColor, linkColor, mentionLookup, selfUin, mentionAtMeBg, mentionAtMeFg, baseFontSizeSp, false, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick, onClickMention)
                    }
                }
            }

            is MarkdownInline.Image -> {
                val alt = inline.alt.trim()
                append(if (alt.isNotEmpty() && !alt.equals("img", ignoreCase = true)) "[$alt]" else "[图片]")
            }

            is MarkdownInline.InlineMath -> {
                appendTexNodesToAnnotatedString(
                    nodes = inline.nodes,
                    defaultColor = textColor,
                    baseFontSizeSp = baseFontSizeSp,
                )
            }

            is MarkdownInline.Mention -> {
                val resolvedDisplay = if (mentionLookup.isEmpty) {
                    inline.display
                } else {
                    MessageFormatter.resolveMentionDisplay(inline.qq, inline.display, mentionLookup::resolve)
                }
                val isMe = inline.qq == 0L || (selfUin > 0L && inline.qq == selfUin)
                val mentionStyle = if (isMe) {
                    SpanStyle(
                        color = mentionAtMeFg,
                        background = mentionAtMeBg,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    SpanStyle(
                        color = linkColor,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (previewMode || inline.qq <= 0L) {
                    withStyle(mentionStyle) {
                        append(resolvedDisplay)
                    }
                } else {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "md_mention_${idx}_${inline.qq}",
                            styles = TextLinkStyles(style = mentionStyle),
                            linkInteractionListener = { onClickMention(inline.qq, resolvedDisplay) },
                        ),
                    ) {
                        append(resolvedDisplay)
                    }
                }
            }

            is MarkdownInline.Face -> {
                if (inline.id in QqFaceCatalog.availableAssetIds) {
                    appendInlineContent("face_${inline.id}", "[${inline.label}]")
                } else {
                    withStyle(SpanStyle(color = textColor.copy(alpha = 0.85f))) {
                        append("[${inline.label}]")
                    }
                }
            }
        }
    }
}

internal fun parseCssColor(raw: String): Color? = parseTexCssColor(raw)
