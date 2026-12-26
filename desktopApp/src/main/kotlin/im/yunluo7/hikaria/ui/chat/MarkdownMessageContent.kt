// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ui.components.DesktopHorizontalScrollbarOverlay
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.protocol.MarkdownInline
import im.yunluo7.hikaria.protocol.MarkdownTexNode
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.sanitizeChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.LocalChatFontSizeSp
import im.yunluo7.hikaria.ui.theme.LocalChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

private val MarkdownImageShape = RoundedCornerShape(8.dp)
private val MarkdownCodeShape = RoundedCornerShape(8.dp)
private val MarkdownPillShape = RoundedCornerShape(6.dp)
private val MarkdownTableShape = RoundedCornerShape(8.dp)
private val MarkdownQuoteBarShape = RoundedCornerShape(2.dp)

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

private fun parseAndProcessMarkdownBlocksCached(
    content: String,
    textOptions: ChatTextDisplayOptions,
): List<MarkdownBlock> {
    val key = MarkdownBlocksCacheKey(content, textOptions)
    synchronized(markdownBlocksCache) {
        markdownBlocksCache[key]?.let { return it }
    }
    val parsed = MessageTextPostProcessor.processMarkdownBlocks(MessageMarkdownParser.parse(content), textOptions)
    synchronized(markdownBlocksCache) {
        markdownBlocksCache[key] = parsed
    }
    return parsed
}

private fun containsInteractiveLink(inlines: List<MarkdownInline>): Boolean {
    for (inline in inlines) {
        when (inline) {
            is MarkdownInline.Link -> return true
            is MarkdownInline.Bold -> if (containsInteractiveLink(inline.children)) return true
            is MarkdownInline.BoldUnderline -> if (containsInteractiveLink(inline.children)) return true
            is MarkdownInline.Italic -> if (containsInteractiveLink(inline.children)) return true
            is MarkdownInline.BoldItalic -> if (containsInteractiveLink(inline.children)) return true
            is MarkdownInline.Strikethrough -> if (containsInteractiveLink(inline.children)) return true
            else -> Unit
        }
    }
    return false
}

private fun buildInlineAnnotatedStringCached(
    lines: List<List<MarkdownInline>>,
    textColor: Color,
    linkColor: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    onLinkClick: (String) -> Unit,
): AnnotatedString {
    val hasClickableLink = !previewMode && lines.any { containsInteractiveLink(it) }
    if (hasClickableLink) {
        return buildInlineAnnotatedString(
            lines = lines,
            textColor = textColor,
            linkColor = linkColor,
            baseFontSizeSp = baseFontSizeSp,
            previewMode = false,
            onLinkClick = onLinkClick,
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
        baseFontSizeSp = baseFontSizeSp,
        previewMode = previewMode,
        onLinkClick = onLinkClick,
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
    previewMode: Boolean = false,
    selectable: Boolean = !previewMode,
    selectionState: SelectionState? = null,
    onSelectionContainerPositioned: ((LayoutCoordinates) -> Unit)? = null,
    onLinkClick: (String) -> Unit = {},
    onImageClick: (url: String, alt: String) -> Unit = { _, _ -> },
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val textOptions = LocalChatTextDisplayOptions.current
    val blocks = remember(content, textOptions) {
        parseAndProcessMarkdownBlocksCached(content, textOptions)
    }
    val chatFontSizeSp = LocalChatFontSizeSp.current
    val linkColor = if (textColor == MiuixTheme.colorScheme.onPrimary) {
        textColor
    } else {
        MiuixTheme.colorScheme.primary
    }

    if (selectable && !previewMode) {
        val baseModifier = modifier.then(
            if (onSelectionContainerPositioned != null) {
                Modifier.onPlaced(onSelectionContainerPositioned)
            } else {
                Modifier
            },
        )
        val selectionModifier = baseModifier.desktopSelectedTextDraggable(
            enabled = selectable && !previewMode && selectionState != null,
            key = content,
            selectionState = selectionState,
        )
        if (selectionState != null) {
            SelectionContainer(
                state = selectionState,
                modifier = selectionModifier,
            ) {
                MarkdownBlockColumn(
                    blocks = blocks,
                    textColor = textColor,
                    linkColor = linkColor,
                    baseFontSizeSp = chatFontSizeSp,
                    previewMode = previewMode,
                    onLinkClick = onLinkClick,
                    onImageClick = onImageClick,
                    onLongClick = onLongClick,
                )
            }
        } else {
            SelectionContainer(modifier = selectionModifier) {
                MarkdownBlockColumn(
                    blocks = blocks,
                    textColor = textColor,
                    linkColor = linkColor,
                    baseFontSizeSp = chatFontSizeSp,
                    previewMode = previewMode,
                    onLinkClick = onLinkClick,
                    onImageClick = onImageClick,
                    onLongClick = onLongClick,
                )
            }
        }
    } else {
        MarkdownBlockColumn(
            blocks = blocks,
            textColor = textColor,
            linkColor = linkColor,
            baseFontSizeSp = chatFontSizeSp,
            previewMode = previewMode,
            onLinkClick = onLinkClick,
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
    baseFontSizeSp: Float,
    previewMode: Boolean,
    onLinkClick: (String) -> Unit,
    onImageClick: (url: String, alt: String) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val linkClickForwarder: (String) -> Unit = remember { { url -> currentOnLinkClick(url) } }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Spacer -> {
                    Spacer(modifier = Modifier.height(6.dp))
                }

                is MarkdownBlock.HorizontalRule -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .height(1.dp)
                            .background(textColor.copy(alpha = 0.18f)),
                    )
                }

                is MarkdownBlock.Heading -> {
                    val scale = when (block.level) {
                        1 -> 1.32f
                        2 -> 1.18f
                        else -> 1.08f
                    }
                    val fontSize = (baseFontSizeSp * scale).sp
                    val lineHeight = (baseFontSizeSp * scale * 1.32f).sp
                    val annotated = remember(block.inlines, textColor, linkColor, baseFontSizeSp, previewMode) {
                        buildInlineAnnotatedStringCached(
                            lines = listOf(block.inlines),
                            textColor = textColor,
                            linkColor = linkColor,
                            baseFontSizeSp = baseFontSizeSp * scale,
                            previewMode = previewMode,
                            onLinkClick = linkClickForwarder,
                        )
                    }
                    BasicText(
                        text = annotated,
                        style = TextStyle(
                            color = textColor,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    MarkdownParagraphBlock(
                        lines = block.lines,
                        textColor = textColor,
                        linkColor = linkColor,
                        baseFontSizeSp = baseFontSizeSp,
                        previewMode = previewMode,
                        onLinkClick = onLinkClick,
                        onImageClick = onImageClick,
                        onLongClick = onLongClick,
                    )
                }

                is MarkdownBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .height(IntrinsicSize.Min),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(MarkdownQuoteBarShape)
                                .background(textColor.copy(alpha = 0.28f)),
                        )
                        Spacer(modifier = Modifier.width(9.dp))
                        MarkdownBlockColumn(
                            blocks = block.blocks,
                            textColor = textColor.copy(alpha = 0.88f),
                            linkColor = linkColor,
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
                            onLinkClick = onLinkClick,
                            onImageClick = onImageClick,
                            onLongClick = onLongClick,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }

                is MarkdownBlock.BulletList -> {
                    MarkdownBulletListBlock(
                        list = block,
                        textColor = textColor,
                        linkColor = linkColor,
                        baseFontSizeSp = baseFontSizeSp,
                        previewMode = previewMode,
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
                    )
                }

                is MarkdownBlock.DisplayMath -> {
                    MarkdownDisplayMathBlock(
                        block = block,
                        textColor = textColor,
                        baseFontSizeSp = baseFontSizeSp,
                    )
                }

                is MarkdownBlock.Table -> {
                    MarkdownTableBlock(
                        table = block,
                        textColor = textColor,
                        linkColor = linkColor,
                        baseFontSizeSp = baseFontSizeSp,
                        previewMode = previewMode,
                        onLinkClick = onLinkClick,
                    )
                }
            }
        }
    }
}

private sealed interface ParagraphPart {
    data class TextLines(val lines: List<List<MarkdownInline>>) : ParagraphPart
    data class ImagePart(val image: MarkdownInline.Image) : ParagraphPart
}

@Composable
private fun MarkdownParagraphBlock(
    lines: List<List<MarkdownInline>>,
    textColor: Color,
    linkColor: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    onLinkClick: (String) -> Unit,
    onImageClick: (url: String, alt: String) -> Unit,
    onLongClick: () -> Unit,
) {
    val parts = remember(lines) { splitParagraphParts(lines) }
    val lineHeightSp = baseFontSizeSp * 1.42f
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

                is ParagraphPart.TextLines -> {
                    val annotated = remember(part.lines, textColor, linkColor, baseFontSizeSp, previewMode) {
                        buildInlineAnnotatedStringCached(
                            lines = part.lines,
                            textColor = textColor,
                            linkColor = linkColor,
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
                            onLinkClick = linkClickForwarder,
                        )
                    }
                    BasicText(
                        text = annotated,
                        style = TextStyle(
                            color = textColor,
                            fontSize = baseFontSizeSp.sp,
                            lineHeight = lineHeightSp.sp,
                        ),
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
    baseFontSizeSp: Float,
    previewMode: Boolean,
    onLinkClick: (String) -> Unit,
    onImageClick: (url: String, alt: String) -> Unit,
    onLongClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        list.items.forEachIndexed { idx, item ->
            val marker = if (list.ordered) "${list.startNumber + idx}." else "•"
            Row(
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = marker,
                    fontSize = baseFontSizeSp.sp,
                    lineHeight = (baseFontSizeSp * 1.42f).sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor.copy(alpha = 0.78f),
                    modifier = Modifier.widthIn(min = 18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (item.lines.isNotEmpty()) {
                        MarkdownParagraphBlock(
                            lines = item.lines,
                            textColor = textColor,
                            linkColor = linkColor,
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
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
                            baseFontSizeSp = baseFontSizeSp,
                            previewMode = previewMode,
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

@Composable
private fun MarkdownCodeBlock(
    block: MarkdownBlock.CodeBlock,
    textColor: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
) {
    val scope = rememberCoroutineScope()
    var copied by remember(block.code) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MarkdownCodeShape)
            .background(textColor.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = block.language.ifBlank { "code" },
                fontSize = 11.sp,
                color = textColor.copy(alpha = 0.6f),
                fontFamily = FontFamily.Monospace,
            )
            Box(
                modifier = Modifier
                    .clip(MarkdownPillShape)
                    .background(textColor.copy(alpha = 0.10f))
                    .clickable(enabled = !previewMode) {
                        DesktopPlatform.copyTextToClipboard(block.code)
                        copied = true
                        scope.launch {
                            delay(1200L)
                            copied = false
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (copied) "已复制" else "复制",
                    fontSize = 11.sp,
                    color = textColor.copy(alpha = 0.85f),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        val codeScrollState = rememberScrollState()
        val hasCodeScroll by remember(codeScrollState) { derivedStateOf { codeScrollState.maxValue > 0 } }
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(codeScrollState)
                    .padding(bottom = if (hasCodeScroll) 6.dp else 0.dp),
            ) {
                BasicText(
                    text = block.code,
                    style = TextStyle(
                        color = textColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = (baseFontSizeSp * 0.86f).sp,
                        lineHeight = (baseFontSizeSp * 1.24f).sp,
                    ),
                )
            }
            DesktopHorizontalScrollbarOverlay(scrollState = codeScrollState, compact = true)
        }
    }
}

@Composable
private fun MarkdownDisplayMathBlock(
    block: MarkdownBlock.DisplayMath,
    textColor: Color,
    baseFontSizeSp: Float,
) {
    val singleStyled = block.nodes.singleOrNull() as? MarkdownTexNode.Styled
    val pillBgColor = singleStyled?.backgroundColor?.let(::parseCssColor)

    if (pillBgColor != null) {
        val annotated = remember(singleStyled, textColor, baseFontSizeSp) {
            buildAnnotatedString {
                appendTexNodes(
                    nodes = singleStyled.children,
                    defaultColor = textColor,
                    baseFontSizeSp = baseFontSizeSp,
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(MarkdownPillShape)
                .background(pillBgColor)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            BasicText(
                text = annotated,
                style = TextStyle(
                    color = textColor,
                    fontSize = baseFontSizeSp.sp,
                    lineHeight = (baseFontSizeSp * 1.35f).sp,
                ),
            )
        }
    } else {
        val annotated = remember(block.nodes, textColor, baseFontSizeSp) {
            buildAnnotatedString {
                appendTexNodes(
                    nodes = block.nodes,
                    defaultColor = textColor,
                    baseFontSizeSp = baseFontSizeSp,
                )
            }
        }
        val mathScrollState = rememberScrollState()
        val hasMathScroll by remember(mathScrollState) { derivedStateOf { mathScrollState.maxValue > 0 } }
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(mathScrollState)
                    .padding(top = 2.dp, bottom = if (hasMathScroll) 6.dp else 2.dp),
            ) {
                BasicText(
                    text = annotated,
                    style = TextStyle(
                        color = textColor,
                        fontSize = baseFontSizeSp.sp,
                        lineHeight = (baseFontSizeSp * 1.35f).sp,
                    ),
                )
            }
            DesktopHorizontalScrollbarOverlay(scrollState = mathScrollState, compact = true)
        }
    }
}

@Composable
private fun MarkdownTableBlock(
    table: MarkdownBlock.Table,
    textColor: Color,
    linkColor: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    onLinkClick: (String) -> Unit,
) {
    val borderColor = textColor.copy(alpha = 0.18f)
    val headerBg = textColor.copy(alpha = 0.08f)
    val cellFontSize = (baseFontSizeSp * 0.9f).sp
    val cellLineHeight = (baseFontSizeSp * 1.3f).sp

    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val linkClickForwarder: (String) -> Unit = remember { { url -> currentOnLinkClick(url) } }
    val tableScrollState = rememberScrollState()
    val hasTableScroll by remember(tableScrollState) { derivedStateOf { tableScrollState.maxValue > 0 } }
    Box {
        Box(
            modifier = Modifier
                .horizontalScroll(tableScrollState)
                .padding(bottom = if (hasTableScroll) 6.dp else 0.dp),
        ) {
            Column(
            modifier = Modifier
                .clip(MarkdownTableShape)
                .border(0.75.dp, borderColor, MarkdownTableShape),
        ) {
            Row(modifier = Modifier.background(headerBg)) {
                table.headers.forEachIndexed { colIdx, cell ->
                    if (colIdx > 0) {
                        Box(
                            modifier = Modifier
                                .width(0.75.dp)
                                .height(IntrinsicSize.Min)
                                .background(borderColor),
                        )
                    }
                    val annotated = remember(cell, textColor, linkColor, baseFontSizeSp, previewMode) {
                        buildInlineAnnotatedStringCached(
                            lines = listOf(cell),
                            textColor = textColor,
                            linkColor = linkColor,
                            baseFontSizeSp = baseFontSizeSp * 0.9f,
                            previewMode = previewMode,
                            onLinkClick = linkClickForwarder,
                        )
                    }
                    BasicText(
                        text = annotated,
                        style = TextStyle(
                            color = textColor,
                            fontSize = cellFontSize,
                            lineHeight = cellLineHeight,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        modifier = Modifier
                            .widthIn(min = 64.dp, max = 180.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }

            table.rows.forEach { row ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(borderColor),
                )
                Row {
                    row.forEachIndexed { colIdx, cell ->
                        val annotated = remember(cell, textColor, linkColor, baseFontSizeSp, previewMode) {
                            buildInlineAnnotatedStringCached(
                                lines = listOf(cell),
                                textColor = textColor,
                                linkColor = linkColor,
                                baseFontSizeSp = baseFontSizeSp * 0.9f,
                                previewMode = previewMode,
                                onLinkClick = linkClickForwarder,
                            )
                        }
                        BasicText(
                            text = annotated,
                            style = TextStyle(
                                color = textColor,
                                fontSize = cellFontSize,
                                lineHeight = cellLineHeight,
                            ),
                            modifier = Modifier
                                .widthIn(min = 64.dp, max = 180.dp)
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
        }
        DesktopHorizontalScrollbarOverlay(scrollState = tableScrollState, compact = true)
    }
}

private fun buildInlineAnnotatedString(
    lines: List<List<MarkdownInline>>,
    textColor: Color,
    linkColor: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    onLinkClick: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    lines.forEachIndexed { idx, line ->
        if (idx > 0) append('\n')
        appendInlines(
            inlines = line,
            textColor = textColor,
            linkColor = linkColor,
            baseFontSizeSp = baseFontSizeSp,
            previewMode = previewMode,
            onLinkClick = onLinkClick,
        )
    }
}

private fun AnnotatedString.Builder.appendInlines(
    inlines: List<MarkdownInline>,
    textColor: Color,
    linkColor: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    onLinkClick: (String) -> Unit,
) {
    inlines.forEach { inline ->
        when (inline) {
            is MarkdownInline.Text -> append(inline.text)

            is MarkdownInline.Code -> withStyle(
                SpanStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = (baseFontSizeSp * 0.88f).sp,
                    background = textColor.copy(alpha = 0.10f),
                ),
            ) {
                append(" ${inline.code} ")
            }

            is MarkdownInline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                appendInlines(inline.children, textColor, linkColor, baseFontSizeSp, previewMode, onLinkClick)
            }

            is MarkdownInline.BoldUnderline -> withStyle(
                SpanStyle(
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline,
                ),
            ) {
                appendInlines(inline.children, textColor, linkColor, baseFontSizeSp, previewMode, onLinkClick)
            }

            is MarkdownInline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                appendInlines(inline.children, textColor, linkColor, baseFontSizeSp, previewMode, onLinkClick)
            }

            is MarkdownInline.BoldItalic -> withStyle(
                SpanStyle(
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                ),
            ) {
                appendInlines(inline.children, textColor, linkColor, baseFontSizeSp, previewMode, onLinkClick)
            }

            is MarkdownInline.Strikethrough -> withStyle(
                SpanStyle(textDecoration = TextDecoration.LineThrough),
            ) {
                appendInlines(inline.children, textColor, linkColor, baseFontSizeSp, previewMode, onLinkClick)
            }

            is MarkdownInline.Link -> {
                val linkStyle = SpanStyle(
                    color = linkColor,
                    textDecoration = TextDecoration.Underline,
                )
                if (previewMode) {
                    withStyle(linkStyle) {
                        appendInlines(inline.label, textColor, linkColor, baseFontSizeSp, true, onLinkClick)
                    }
                } else {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = inline.url,
                            styles = TextLinkStyles(style = linkStyle),
                            linkInteractionListener = { onLinkClick(inline.url) },
                        ),
                    ) {
                        appendInlines(inline.label, textColor, linkColor, baseFontSizeSp, false, onLinkClick)
                    }
                }
            }

            is MarkdownInline.Image -> {
                val alt = inline.alt.trim()
                append(if (alt.isNotEmpty() && !alt.equals("img", ignoreCase = true)) "[$alt]" else "[图片]")
            }

            is MarkdownInline.InlineMath -> {
                appendTexNodes(
                    nodes = inline.nodes,
                    defaultColor = textColor,
                    baseFontSizeSp = baseFontSizeSp,
                )
            }
        }
    }
}

private fun AnnotatedString.Builder.appendTexNodes(
    nodes: List<MarkdownTexNode>,
    defaultColor: Color,
    baseFontSizeSp: Float,
) {
    nodes.forEach { node ->
        when (node) {
            is MarkdownTexNode.Text -> append(node.text)
            is MarkdownTexNode.Styled -> {
                val fg = node.textColor?.let(::parseCssColor)
                val bg = node.backgroundColor?.let(::parseCssColor)
                val style = SpanStyle(
                    color = fg ?: Color.Unspecified,
                    background = bg ?: Color.Unspecified,
                    fontWeight = if (node.bold) FontWeight.Bold else null,
                    fontStyle = if (node.italic) FontStyle.Italic else null,
                    textDecoration = if (node.underline) TextDecoration.Underline else null,
                    fontSize = node.sizeScale?.let { (baseFontSizeSp * it).sp } ?: androidx.compose.ui.unit.TextUnit.Unspecified,
                )
                val effectiveSize = node.sizeScale?.let { baseFontSizeSp * it } ?: baseFontSizeSp
                withStyle(style) {
                    appendTexNodes(
                        nodes = node.children,
                        defaultColor = fg ?: defaultColor,
                        baseFontSizeSp = effectiveSize,
                    )
                }
            }
        }
    }
}

internal fun parseCssColor(raw: String): Color? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    if (clean.startsWith('#')) {
        val hex = clean.substring(1)
        return when (hex.length) {
            3 -> {
                val r = hex[0].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                val g = hex[1].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                val b = hex[2].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                Color(r, g, b)
            }
            4 -> {
                val r = hex[0].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                val g = hex[1].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                val b = hex[2].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                val a = hex[3].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                Color(r, g, b, a)
            }
            6 -> {
                val rgb = hex.toLongOrNull(16) ?: return null
                Color(0xFF000000L or rgb)
            }
            8 -> {
                // CSS #RRGGBBAA -> Android ARGB
                val rrggbbaa = hex.toLongOrNull(16) ?: return null
                val rgb = (rrggbbaa ushr 8) and 0xFFFFFFL
                val alpha = rrggbbaa and 0xFFL
                Color((alpha shl 24) or rgb)
            }
            else -> null
        }
    }
    return when (clean.lowercase(Locale.ROOT)) {
        "red" -> Color(0xFFD32F2F)
        "green" -> Color(0xFF2E7D32)
        "blue" -> Color(0xFF1976D2)
        "orange" -> Color(0xFFEF6C00)
        "purple" -> Color(0xFF7B1FA2)
        "gray", "grey" -> Color(0xFF757575)
        "black" -> Color(0xFF000000)
        "white" -> Color(0xFFFFFFFF)
        "yellow" -> Color(0xFFF9A825)
        "cyan" -> Color(0xFF0097A7)
        "magenta" -> Color(0xFFC2185B)
        "pink" -> Color(0xFFE91E63)
        "brown" -> Color(0xFF5D4037)
        "teal" -> Color(0xFF00796B)
        "navy" -> Color(0xFF1A237E)
        else -> null
    }
}
