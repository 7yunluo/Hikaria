// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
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
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import im.yunluo7.hikaria.data.ByteBudgetLruCache
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.LocalMentionDisplayLookup
import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.protocol.MarkdownCodeHighlighter
import im.yunluo7.hikaria.protocol.MarkdownCodeTokenKind
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.ui.components.MarkdownAlertCard
import im.yunluo7.hikaria.ui.components.MarkdownBlocksLayout
import im.yunluo7.hikaria.ui.components.MarkdownCompactCodeCardLayout
import im.yunluo7.hikaria.ui.components.MarkdownDetailsCard
import im.yunluo7.hikaria.ui.components.MarkdownDisplayMathView
import im.yunluo7.hikaria.ui.components.MarkdownMermaidView
import im.yunluo7.hikaria.ui.components.appendTexNodesToAnnotatedString
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.components.markdownStretchToSiblingWidth
import im.yunluo7.hikaria.ui.components.parseTexCssColor
import im.yunluo7.hikaria.protocol.MarkdownInline
import im.yunluo7.hikaria.protocol.MarkdownTableAlignment
import im.yunluo7.hikaria.protocol.MarkdownTableLayoutMath
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.sanitizeChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.LocalAppFontFamily
import im.yunluo7.hikaria.ui.theme.LocalChatFontSizeSp
import im.yunluo7.hikaria.ui.theme.LocalChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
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

private val MarkdownBoldStyle = SpanStyle(fontWeight = FontWeight.Bold)
private val MarkdownBoldUnderlineStyle = SpanStyle(
    fontWeight = FontWeight.Bold,
    textDecoration = TextDecoration.Underline,
)
private val MarkdownUnderlineStyle = SpanStyle(textDecoration = TextDecoration.Underline)
private val MarkdownItalicStyle = SpanStyle(fontStyle = FontStyle.Italic)
private val MarkdownBoldItalicStyle = SpanStyle(
    fontWeight = FontWeight.Bold,
    fontStyle = FontStyle.Italic,
)
private val MarkdownStrikethroughStyle = SpanStyle(textDecoration = TextDecoration.LineThrough)

/**
 * Indicates that the enclosing message row is currently streaming incremental AI Markdown output
 * so [MarkdownMessageContent] bypasses both `:shared` `MessageMarkdownParser` cache and UI
 * `markdownBlocksCache` instead of evicting settled room Markdown ASTs.
 */
internal val LocalMarkdownMessageStreaming = compositionLocalOf { false }

private data class MarkdownParseCacheKey(
    val content: String,
    val options: ChatTextDisplayOptions,
)

private val markdownBlocksCache = ByteBudgetLruCache<MarkdownParseCacheKey, List<MarkdownBlock>>(
    maxBytes = 256L,
    minEntries = 0,
    sizeOf = { _, _ -> 1L },
    maxEntries = 256,
)

internal fun trimMarkdownBlocksCache(aggressive: Boolean) {
    if (aggressive) {
        markdownBlocksCache.clear()
    } else {
        markdownBlocksCache.trimToBytes(64L)
    }
}

internal fun hasMarkdownBlocksCacheEntryForTest(
    content: String,
    options: ChatTextDisplayOptions = ChatTextDisplayOptions(),
): Boolean = markdownBlocksCache.containsKey(MarkdownParseCacheKey(content, options))

internal fun markdownBlocksCacheSizeForTest(): Int = markdownBlocksCache.size()

internal fun parseAndProcessMarkdownCached(
    content: String,
    options: ChatTextDisplayOptions,
    isStreaming: Boolean = false,
): List<MarkdownBlock> {
    if (isStreaming || content.length > 16_384) {
        return MessageTextPostProcessor.processMarkdownBlocks(
            MessageMarkdownParser.parse(content, cacheResult = !isStreaming),
            options,
        )
    }
    val key = MarkdownParseCacheKey(content, options)
    markdownBlocksCache.get(key)?.let { return it }
    val computed = MessageTextPostProcessor.processMarkdownBlocks(
        MessageMarkdownParser.parse(content, cacheResult = true),
        options,
    )
    markdownBlocksCache.put(key, computed)
    return computed
}

@Composable
internal fun MarkdownMessageContent(
    content: String,
    textColor: Color,
    linkColor: Color? = null,
    isOutgoing: Boolean = false,
    baseFontSizeSpOverride: Float? = null,
    previewMode: Boolean = false,
    staticExportMode: Boolean = false,
    isStreaming: Boolean = false,
    focusedForTextSelection: Boolean = false,
    focusedTextSelectionHost: FocusedMessageTextSelectionHost? = null,
    selectionKey: Any = content,
    selectionColors: TextSelectionColors = LocalTextSelectionColors.current,
    onLinkClick: (String) -> Unit = {},
    onImageClick: (url: String, alt: String) -> Unit = { _, _ -> },
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val textOptions = LocalChatTextDisplayOptions.current
    val effectiveStreaming = isStreaming || LocalMarkdownMessageStreaming.current
    val blocks = remember(content, textOptions, effectiveStreaming) {
        parseAndProcessMarkdownCached(content, textOptions, isStreaming = effectiveStreaming)
    }
    val hasPlaceholderMention = remember(blocks) {
        blocksHavePlaceholderMention(blocks)
    }
    val mentionLookup = if (hasPlaceholderMention) {
        LocalMentionDisplayLookup.current
    } else {
        MentionDisplayLookup.Empty
    }
    val chatFontSizeSp = baseFontSizeSpOverride ?: LocalChatFontSizeSp.current
    val effectiveLinkColor = linkColor ?: if (textColor == MiuixTheme.colorScheme.onPrimary) {
        textColor
    } else {
        MiuixTheme.colorScheme.primary
    }
    val effectivePreview = previewMode || staticExportMode
    val disableInteractions = effectivePreview || focusedForTextSelection
    var revealedSpoilers by remember(content) { mutableStateOf(emptySet<String>()) }
    val onRevealSpoiler: (String) -> Unit = remember(content) {
        { key -> revealedSpoilers = revealedSpoilers + key }
    }

    FocusedSelectableTextHost(
        enabled = focusedForTextSelection && !effectivePreview && focusedTextSelectionHost != null,
        selectionHost = focusedTextSelectionHost,
        selectionKey = selectionKey,
        selectionColors = selectionColors,
        modifier = modifier,
    ) {
        MarkdownBlockColumn(
            blocks = blocks,
            textColor = textColor,
            linkColor = effectiveLinkColor,
            isOutgoing = isOutgoing,
            mentionLookup = mentionLookup,
            baseFontSizeSp = chatFontSizeSp,
            previewMode = disableInteractions,
            staticExportMode = staticExportMode,
            revealedSpoilers = revealedSpoilers,
            onRevealSpoiler = onRevealSpoiler,
            onLinkClick = onLinkClick,
            onImageClick = onImageClick,
            onLongClick = onLongClick,
        )
    }
}

@Composable
private fun MarkdownBlockColumn(
    blocks: List<MarkdownBlock>,
    textColor: Color,
    linkColor: Color,
    isOutgoing: Boolean = false,
    mentionLookup: MentionDisplayLookup,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    staticExportMode: Boolean,
    revealedSpoilers: Set<String>,
    onRevealSpoiler: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onImageClick: (url: String, alt: String) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val linkClickForwarder: (String) -> Unit = remember { { url -> currentOnLinkClick(url) } }
    val appFontFamily = LocalAppFontFamily.current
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
                    val annotated = remember(headingLines, textColor, linkColor, mentionLookup, baseFontSizeSp, previewMode, revealedSpoilers) {
                        buildInlineAnnotatedString(
                            lines = headingLines,
                            textColor = textColor,
                            linkColor = linkColor,
                            mentionLookup = mentionLookup,
                            baseFontSizeSp = baseFontSizeSp * scale,
                            previewMode = previewMode,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = linkClickForwarder,
                        )
                    }
                    val headingInlineFaces = rememberMarkdownInlineFaces(
                        lines = headingLines,
                        faceSizeSp = baseFontSizeSp * scale * 1.36f,
                    )
                    val headingWeight = if (block.level <= 2) FontWeight.Bold else FontWeight.SemiBold
                    val headingStyle = remember(textColor, fontSize, lineHeight, headingWeight, appFontFamily) {
                        TextStyle(
                            color = textColor,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            fontWeight = headingWeight,
                            fontFamily = appFontFamily,
                        )
                    }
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
                            style = headingStyle,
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
                        baseFontSizeSp = baseFontSizeSp,
                        previewMode = previewMode,
                        staticExportMode = staticExportMode,
                        revealedSpoilers = revealedSpoilers,
                        onRevealSpoiler = onRevealSpoiler,
                        onLinkClick = onLinkClick,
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
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
                            staticExportMode = staticExportMode,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = onLinkClick,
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
                                baseFontSizeSp = baseFontSizeSp,
                                previewMode = previewMode,
                                staticExportMode = staticExportMode,
                                revealedSpoilers = revealedSpoilers,
                                onRevealSpoiler = onRevealSpoiler,
                                onLinkClick = onLinkClick,
                                onImageClick = onImageClick,
                                onLongClick = onLongClick,
                            )
                        }
                    }
                }

                is MarkdownBlock.Details -> {
                    var expanded by remember(block) { mutableStateOf(block.initiallyOpen) }
                    val summaryLines = remember(block.summary) { listOf(block.summary) }
                    val summaryAnnotated = remember(summaryLines, textColor, linkColor, mentionLookup, baseFontSizeSp, previewMode, revealedSpoilers) {
                        buildInlineAnnotatedString(
                            lines = summaryLines,
                            textColor = textColor,
                            linkColor = linkColor,
                            mentionLookup = mentionLookup,
                            baseFontSizeSp = baseFontSizeSp * 0.96f,
                            previewMode = previewMode,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = linkClickForwarder,
                        )
                    }
                    val summaryFaces = rememberMarkdownInlineFaces(
                        lines = summaryLines,
                        faceSizeSp = baseFontSizeSp * 1.38f,
                    )
                    val summaryStyle = remember(textColor, baseFontSizeSp, appFontFamily) {
                        TextStyle(
                            color = textColor,
                            fontSize = (baseFontSizeSp * 0.96f).sp,
                            lineHeight = (baseFontSizeSp * 1.38f).sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = appFontFamily,
                        )
                    }
                    MarkdownDetailsCard(
                        expanded = staticExportMode || expanded,
                        interactive = !previewMode,
                        textColor = textColor,
                        onToggle = { expanded = !expanded },
                        summaryContent = {
                            MarkdownRichText(
                                text = summaryAnnotated,
                                style = summaryStyle,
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
                                    baseFontSizeSp = baseFontSizeSp * 0.96f,
                                    previewMode = previewMode,
                                    staticExportMode = staticExportMode,
                                    revealedSpoilers = revealedSpoilers,
                                    onRevealSpoiler = onRevealSpoiler,
                                    onLinkClick = onLinkClick,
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
                        baseFontSizeSp = baseFontSizeSp,
                        previewMode = previewMode,
                        staticExportMode = staticExportMode,
                        revealedSpoilers = revealedSpoilers,
                        onRevealSpoiler = onRevealSpoiler,
                        onLinkClick = onLinkClick,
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
                    val context = LocalContext.current
                    val onCopyMermaidSource: ((String) -> Unit)? = if (staticExportMode) {
                        null
                    } else {
                        remember(context) {
                            { rawSource ->
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(ClipData.newPlainText("mermaid", rawSource))
                            }
                        }
                    }
                    MarkdownMermaidView(
                        source = block.code,
                        textColor = textColor,
                        accentColor = linkColor,
                        isOutgoing = isOutgoing,
                        baseFontSizeSp = baseFontSizeSp,
                        appFontFamily = appFontFamily,
                        previewMode = previewMode,
                        staticExportMode = staticExportMode,
                        onCopySource = onCopyMermaidSource,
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
                        baseFontSizeSp = baseFontSizeSp,
                        previewMode = previewMode,
                        staticExportMode = staticExportMode,
                        revealedSpoilers = revealedSpoilers,
                        onRevealSpoiler = onRevealSpoiler,
                        onLinkClick = onLinkClick,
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
                                        baseFontSizeSp = fnSizeSp,
                                        previewMode = previewMode,
                                        staticExportMode = staticExportMode,
                                        revealedSpoilers = revealedSpoilers,
                                        onRevealSpoiler = onRevealSpoiler,
                                        onLinkClick = onLinkClick,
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
    baseFontSizeSp: Float,
    previewMode: Boolean,
    staticExportMode: Boolean,
    revealedSpoilers: Set<String>,
    onRevealSpoiler: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onImageClick: (url: String, alt: String) -> Unit,
    onLongClick: () -> Unit,
) {
    val parts = remember(lines) { splitParagraphParts(lines) }
    val lineHeightSp = baseFontSizeSp * 1.48f
    val appFontFamily = LocalAppFontFamily.current
    val paragraphStyle = remember(textColor, baseFontSizeSp, lineHeightSp, appFontFamily) {
        TextStyle(
            color = textColor,
            fontSize = baseFontSizeSp.sp,
            lineHeight = lineHeightSp.sp,
            fontFamily = appFontFamily,
        )
    }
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
                        staticExportMode = staticExportMode,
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
                    val annotated = remember(part.lines, textColor, linkColor, mentionLookup, baseFontSizeSp, previewMode, revealedSpoilers) {
                        buildInlineAnnotatedString(
                            lines = part.lines,
                            textColor = textColor,
                            linkColor = linkColor,
                            mentionLookup = mentionLookup,
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = linkClickForwarder,
                        )
                    }
                    val inlineFaces = rememberMarkdownInlineFaces(
                        lines = part.lines,
                        faceSizeSp = lineHeightSp,
                    )
                    MarkdownRichText(
                        text = annotated,
                        style = paragraphStyle,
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
    staticExportMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val mediaScale = sanitizeChatMediaPreviewScale(LocalChatMediaPreviewScale.current)
    val minWidthDp = (120f * mediaScale).coerceAtLeast(72f)
    val maxWidthDp = 260f * mediaScale
    val minHeightWithAspectDp = (56f * mediaScale).coerceAtLeast(36f)
    val maxHeightWithAspectDp = 280f * mediaScale
    val minHeightFallbackDp = (96f * mediaScale).coerceAtLeast(56f)
    val maxHeightFallbackDp = 240f * mediaScale
    val maxWidthPx = with(density) { maxWidthDp.dp.roundToPx().coerceIn(1, 1280) }
    val maxHeightPx = with(density) {
        (if (image.widthPx != null && image.heightPx != null) maxHeightWithAspectDp else maxHeightFallbackDp)
            .dp
            .roundToPx()
            .coerceIn(1, 1280)
    }
    var failed by remember(image.url) { mutableStateOf(false) }
    var isLoading by remember(image.url) { mutableStateOf(false) }
    var retryNonce by remember(image.url) { mutableIntStateOf(0) }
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
        .combinedClickable(
            enabled = !previewMode,
            onClick = {
                if (failed) {
                    failed = false
                    isLoading = true
                    retryNonce += 1
                } else {
                    onClick()
                }
            },
            onLongClick = onLongClick,
        )

    Box(
        modifier = boxModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (!failed) {
            val isRemoteHttp = image.url.startsWith("http://", ignoreCase = true) ||
                image.url.startsWith("https://", ignoreCase = true)
            val requestData: Any = remember(image.url, isRemoteHttp) {
                if (isRemoteHttp) {
                    CachedMediaImage(
                        cacheKey = MediaCacheKey.forUrl(image.url),
                        roomId = 0L,
                        messageId = "",
                        category = MediaCacheCategory.PHOTOS,
                        url = image.url,
                    )
                } else {
                    image.url
                }
            }
            val request = remember(context, requestData, retryNonce, maxWidthPx, maxHeightPx, staticExportMode) {
                ImageRequest.Builder(context)
                    .data(requestData)
                    .size(maxWidthPx, maxHeightPx)
                    .precision(Precision.INEXACT)
                    .crossfade(!staticExportMode)
                    .apply {
                        if (retryNonce > 0) {
                            memoryCacheKeyExtra("retry", retryNonce.toString())
                        }
                    }
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = image.alt.ifBlank { "图片" },
                contentScale = if (aspect != null) ContentScale.Crop else ContentScale.Fit,
                onLoading = { isLoading = true },
                onSuccess = { isLoading = false },
                onError = {
                    isLoading = false
                    failed = true
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(),
            )
            if (isLoading) {
                MediaLoadingSpinner(size = 36.dp)
            }
        } else {
            DisableSelection {
                Text(
                    text = image.alt.ifBlank { "[图片加载失败，点击重试]" },
                    fontSize = 12.sp,
                    color = placeholderFg,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun MarkdownBulletListBlock(
    list: MarkdownBlock.BulletList,
    textColor: Color,
    linkColor: Color,
    mentionLookup: MentionDisplayLookup,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    staticExportMode: Boolean,
    revealedSpoilers: Set<String>,
    onRevealSpoiler: (String) -> Unit,
    onLinkClick: (String) -> Unit,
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
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
                            staticExportMode = staticExportMode,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = onLinkClick,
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
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
                            staticExportMode = staticExportMode,
                            revealedSpoilers = revealedSpoilers,
                            onRevealSpoiler = onRevealSpoiler,
                            onLinkClick = onLinkClick,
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
    val context = LocalContext.current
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

    val codeTextStyle = remember(textColor, baseFontSizeSp) {
        TextStyle(
            color = textColor,
            fontFamily = FontFamily.Monospace,
            fontSize = (baseFontSizeSp * 0.86f).sp,
            lineHeight = (baseFontSizeSp * 1.32f).sp,
        )
    }

    MarkdownCompactCodeCardLayout(
        showHeader = showHeader,
        headerBg = headerBg,
        dividerColor = borderColor,
        modifier = Modifier
            .clip(MarkdownCodeShape)
            .background(bodyBg)
            .border(0.8.dp, borderColor, MarkdownCodeShape),
        languageLabel = {
            DisableSelection {
                Text(
                    text = block.language.ifBlank { "text" },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor.copy(alpha = 0.68f),
                    fontFamily = FontFamily.Monospace,
                )
            }
        },
        copyAction = {
            if (!staticExportMode) {
                DisableSelection {
                    Box(
                        modifier = Modifier
                            .clip(MarkdownPillShape)
                            .background(textColor.copy(alpha = 0.09f))
                            .clickable(enabled = !previewMode) {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(ClipData.newPlainText("code", block.code))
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
                Box(
                    modifier = Modifier
                        .horizontalScrollbar(codeScrollState, compact = true)
                        .horizontalScroll(codeScrollState)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    BasicText(
                        text = highlightedCode,
                        style = codeTextStyle,
                    )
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
    val appFontFamily = LocalAppFontFamily.current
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
        Box(
            modifier = Modifier
                .horizontalScrollbar(mathScrollState, compact = true)
                .horizontalScroll(mathScrollState)
                .padding(vertical = 3.dp),
        ) {
            MarkdownDisplayMathView(
                nodes = block.nodes,
                textColor = textColor,
                baseFontSizeSp = baseFontSizeSp,
                appFontFamily = appFontFamily,
                fitToWidth = false,
            )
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
    baseFontSizeSp: Float,
    previewMode: Boolean,
    staticExportMode: Boolean,
    revealedSpoilers: Set<String>,
    onRevealSpoiler: (String) -> Unit,
    onLinkClick: (String) -> Unit,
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
    val appFontFamily = LocalAppFontFamily.current

    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val linkClickForwarder: (String) -> Unit = remember { { url -> currentOnLinkClick(url) } }
    val tableScrollState = rememberScrollState()
    val density = LocalDensity.current
    val dividerPx = with(density) { 0.75.dp.roundToPx().coerceAtLeast(1) }
    val headerDividerPx = with(density) { 1.dp.roundToPx().coerceAtLeast(1) }
    val borderStrokePx = with(density) { 0.85.dp.roundToPx().coerceAtLeast(1) }
    val minColPx = with(density) { 48.dp.roundToPx() }
    val softMinColPx = with(density) { 88.dp.roundToPx() }
    val maxScrollColPx = with(density) { 260.dp.roundToPx() }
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
            with(density) { 320.dp.roundToPx() }
        }
        val availableInnerPx = (availableTotalPx - dividerPx * (columnCount - 1) - borderStrokePx * 2)
            .coerceAtLeast(minColPx)

        Box(
            modifier = if (staticExportMode) {
                Modifier
            } else {
                Modifier
                    .horizontalScrollbar(tableScrollState, compact = true)
                    .horizontalScroll(tableScrollState)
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

                        val headerH = rows[0].toFloat()
                        drawRect(
                            color = headerBg,
                            topLeft = Offset.Zero,
                            size = Size(size.width, headerH),
                        )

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
                            val annotated = remember(cellLines, textColor, linkColor, mentionLookup, cellFontSizeSp, previewMode, revealedSpoilers) {
                                buildInlineAnnotatedString(
                                    lines = cellLines,
                                    textColor = textColor,
                                    linkColor = linkColor,
                                    mentionLookup = mentionLookup,
                                    baseFontSizeSp = cellFontSizeSp,
                                    previewMode = previewMode,
                                    revealedSpoilers = revealedSpoilers,
                                    onRevealSpoiler = onRevealSpoiler,
                                    onLinkClick = linkClickForwarder,
                                )
                            }
                            val cellInlineFaces = rememberMarkdownInlineFaces(
                                lines = cellLines,
                                faceSizeSp = cellFontSizeSp * 1.42f,
                            )
                            val cellStyle = remember(textColor, cellFontSize, cellLineHeight, isHeader, textAlign, appFontFamily) {
                                TextStyle(
                                    color = textColor,
                                    fontSize = cellFontSize,
                                    lineHeight = cellLineHeight,
                                    fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
                                    textAlign = textAlign,
                                    fontFamily = appFontFamily,
                                )
                            }
                            Box(
                                modifier = Modifier.padding(
                                    horizontal = 10.dp,
                                    vertical = if (isHeader) 8.dp else 7.dp,
                                ),
                                contentAlignment = boxAlign,
                            ) {
                                MarkdownRichText(
                                    text = annotated,
                                    style = cellStyle,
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
                // Subtle speckled dot pattern to clearly signal masked spoiler text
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

private class InlineStyleCache(
    val textColor: Color,
    val linkColor: Color,
    val baseFontSizeSp: Float,
) {
    val codeSpanStyle: SpanStyle by lazy(LazyThreadSafetyMode.NONE) {
        SpanStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = (baseFontSizeSp * 0.87f).sp,
        )
    }
    val codePadStyle: SpanStyle by lazy(LazyThreadSafetyMode.NONE) {
        SpanStyle(
            fontSize = (baseFontSizeSp * 0.42f).sp,
        )
    }
    val kbdSpanStyle: SpanStyle by lazy(LazyThreadSafetyMode.NONE) {
        SpanStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = (baseFontSizeSp * 0.83f).sp,
            fontWeight = FontWeight.Medium,
        )
    }
    val subSpanStyle: SpanStyle by lazy(LazyThreadSafetyMode.NONE) {
        SpanStyle(
            fontSize = (baseFontSizeSp * 0.75f).sp,
            baselineShift = BaselineShift(-0.22f),
        )
    }
    val supSpanStyle: SpanStyle by lazy(LazyThreadSafetyMode.NONE) {
        SpanStyle(
            fontSize = (baseFontSizeSp * 0.75f).sp,
            baselineShift = BaselineShift(0.32f),
        )
    }
    val footnoteSpanStyle: SpanStyle by lazy(LazyThreadSafetyMode.NONE) {
        SpanStyle(
            color = linkColor,
            fontSize = (baseFontSizeSp * 0.72f).sp,
            fontWeight = FontWeight.Medium,
            baselineShift = BaselineShift(0.35f),
        )
    }
    val spoilerHiddenStyle: SpanStyle by lazy(LazyThreadSafetyMode.NONE) {
        SpanStyle(color = Color.Transparent)
    }
    val spoilerHiddenLinkStyles: TextLinkStyles by lazy(LazyThreadSafetyMode.NONE) {
        TextLinkStyles(style = spoilerHiddenStyle)
    }
    val linkSpanStyle: SpanStyle by lazy(LazyThreadSafetyMode.NONE) {
        SpanStyle(
            color = linkColor,
            textDecoration = TextDecoration.Underline,
        )
    }
    val linkTextStyles: TextLinkStyles by lazy(LazyThreadSafetyMode.NONE) {
        TextLinkStyles(style = linkSpanStyle)
    }
    val mentionSpanStyle: SpanStyle by lazy(LazyThreadSafetyMode.NONE) {
        SpanStyle(
            color = linkColor,
            fontWeight = FontWeight.Medium,
        )
    }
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
            is MarkdownInline.Italic -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.BoldItalic -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.Strikethrough -> if (inlinesHavePlaceholderMention(inline.children)) return true
            is MarkdownInline.Underline -> if (inlinesHavePlaceholderMention(inline.children)) return true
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
                is MarkdownInline.Italic -> visit(inline.children)
                is MarkdownInline.BoldItalic -> visit(inline.children)
                is MarkdownInline.Strikethrough -> visit(inline.children)
                is MarkdownInline.Underline -> visit(inline.children)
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
private fun rememberMarkdownInlineFaces(
    lines: List<List<MarkdownInline>>,
    faceSizeSp: Float,
): Map<String, InlineTextContent> {
    val faces = remember(lines) { collectInlineFaces(lines) }
    if (faces.isEmpty()) return emptyMap()
    val context = LocalContext.current
    val facePx = with(LocalDensity.current) { faceSizeSp.sp.roundToPx().coerceAtLeast(1) }
    return remember(faces, context, facePx, faceSizeSp) {
        buildMap {
            faces.forEach { face ->
                val uri = QqFaceCatalog.assetUri(face.id) ?: return@forEach
                val key = "face_${face.id}"
                if (!containsKey(key)) {
                    val req = ImageRequest.Builder(context)
                        .data(uri)
                        .size(facePx, facePx)
                        .scale(Scale.FIT)
                        .precision(Precision.INEXACT)
                        .crossfade(false)
                        .build()
                    put(
                        key,
                        InlineTextContent(
                            Placeholder(
                                width = faceSizeSp.sp,
                                height = faceSizeSp.sp,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                            ),
                        ) {
                            AsyncImage(
                                model = req,
                                contentDescription = face.label,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        },
                    )
                }
            }
        }
    }
}

private fun buildInlineAnnotatedString(
    lines: List<List<MarkdownInline>>,
    textColor: Color,
    linkColor: Color,
    mentionLookup: MentionDisplayLookup,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    revealedSpoilers: Set<String> = emptySet(),
    onRevealSpoiler: (String) -> Unit = {},
    onLinkClick: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    val styles = InlineStyleCache(textColor, linkColor, baseFontSizeSp)
    val spoilerCounter = intArrayOf(0)
    for (idx in lines.indices) {
        if (idx > 0) append('\n')
        appendInlines(
            inlines = lines[idx],
            styles = styles,
            mentionLookup = mentionLookup,
            previewMode = previewMode,
            revealedSpoilers = revealedSpoilers,
            onRevealSpoiler = onRevealSpoiler,
            spoilerCounter = spoilerCounter,
            onLinkClick = onLinkClick,
        )
    }
}

private fun AnnotatedString.Builder.appendInlines(
    inlines: List<MarkdownInline>,
    styles: InlineStyleCache,
    mentionLookup: MentionDisplayLookup,
    previewMode: Boolean,
    revealedSpoilers: Set<String>,
    onRevealSpoiler: (String) -> Unit,
    spoilerCounter: IntArray,
    onLinkClick: (String) -> Unit,
) {
    for (i in inlines.indices) {
        when (val inline = inlines[i]) {
            is MarkdownInline.Text -> append(inline.text)

            is MarkdownInline.Code -> {
                if (inline.code.isNotEmpty()) {
                    val startIdx = length
                    withStyle(styles.codePadStyle) { append("\u00A0") }
                    withStyle(styles.codeSpanStyle) { append(inline.code) }
                    withStyle(styles.codePadStyle) { append("\u00A0") }
                    addStringAnnotation(INLINE_CODE_ANNOTATION_TAG, "", startIdx, length)
                }
            }

            is MarkdownInline.KeyboardKey -> {
                if (inline.text.isNotEmpty()) {
                    val startIdx = length
                    withStyle(styles.codePadStyle) { append("\u00A0") }
                    withStyle(styles.kbdSpanStyle) { append(inline.text) }
                    withStyle(styles.codePadStyle) { append("\u00A0") }
                    addStringAnnotation(INLINE_KBD_ANNOTATION_TAG, "", startIdx, length)
                }
            }

            is MarkdownInline.Bold -> withStyle(MarkdownBoldStyle) {
                appendInlines(inline.children, styles, mentionLookup, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
            }

            is MarkdownInline.BoldUnderline -> withStyle(MarkdownBoldUnderlineStyle) {
                appendInlines(inline.children, styles, mentionLookup, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
            }

            is MarkdownInline.Underline -> withStyle(MarkdownUnderlineStyle) {
                appendInlines(inline.children, styles, mentionLookup, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
            }

            is MarkdownInline.Italic -> withStyle(MarkdownItalicStyle) {
                appendInlines(inline.children, styles, mentionLookup, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
            }

            is MarkdownInline.BoldItalic -> withStyle(MarkdownBoldItalicStyle) {
                appendInlines(inline.children, styles, mentionLookup, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
            }

            is MarkdownInline.Strikethrough -> withStyle(MarkdownStrikethroughStyle) {
                appendInlines(inline.children, styles, mentionLookup, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
            }

            is MarkdownInline.Highlight -> {
                val startIdx = length
                appendInlines(inline.children, styles, mentionLookup, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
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
                    appendInlines(inline.children, styles, mentionLookup, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
                    if (length > startIdx) {
                        addStringAnnotation(INLINE_SPOILER_REVEALED_TAG, spoilerKey, startIdx, length)
                    }
                } else if (previewMode) {
                    withStyle(styles.spoilerHiddenStyle) {
                        appendInlines(inline.children, styles, mentionLookup, true, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
                    }
                    if (length > startIdx) {
                        addStringAnnotation(INLINE_SPOILER_MASKED_TAG, spoilerKey, startIdx, length)
                    }
                } else {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = spoilerKey,
                            styles = styles.spoilerHiddenLinkStyles,
                            linkInteractionListener = { onRevealSpoiler(spoilerKey) },
                        ),
                    ) {
                        appendInlines(inline.children, styles, mentionLookup, true, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
                    }
                    if (length > startIdx) {
                        addStringAnnotation(INLINE_SPOILER_MASKED_TAG, spoilerKey, startIdx, length)
                    }
                }
            }

            is MarkdownInline.Subscript -> withStyle(styles.subSpanStyle) {
                appendInlines(inline.children, styles, mentionLookup, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
            }

            is MarkdownInline.Superscript -> withStyle(styles.supSpanStyle) {
                appendInlines(inline.children, styles, mentionLookup, previewMode, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
            }

            is MarkdownInline.FootnoteRef -> withStyle(styles.footnoteSpanStyle) {
                append("[${inline.displayIndex}]")
            }

            MarkdownInline.LineBreak -> append('\n')

            is MarkdownInline.Link -> {
                if (previewMode) {
                    withStyle(styles.linkSpanStyle) {
                        appendInlines(inline.label, styles, mentionLookup, true, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
                    }
                } else {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = inline.url,
                            styles = styles.linkTextStyles,
                            linkInteractionListener = { onLinkClick(inline.url) },
                        ),
                    ) {
                        appendInlines(inline.label, styles, mentionLookup, false, revealedSpoilers, onRevealSpoiler, spoilerCounter, onLinkClick)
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
                    defaultColor = styles.textColor,
                    baseFontSizeSp = styles.baseFontSizeSp,
                )
            }

            is MarkdownInline.Mention -> {
                val resolvedDisplay = if (mentionLookup.isEmpty) {
                    inline.display
                } else {
                    MessageFormatter.resolveMentionDisplay(inline.qq, inline.display, mentionLookup::resolve)
                }
                withStyle(styles.mentionSpanStyle) {
                    append(resolvedDisplay)
                }
            }

            is MarkdownInline.Face -> {
                if (QqFaceCatalog.assetUri(inline.id) != null) {
                    appendInlineContent("face_${inline.id}", "[${inline.label}]")
                } else {
                    append("[${inline.label}]")
                }
            }
        }
    }
}

internal fun parseCssColor(raw: String): Color? = parseTexCssColor(raw)
