// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.util.LruCache
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.protocol.MarkdownInline
import im.yunluo7.hikaria.protocol.MarkdownTexNode
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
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
private val MarkdownCodeShape = RoundedCornerShape(8.dp)
private val MarkdownPillShape = RoundedCornerShape(6.dp)
private val MarkdownTableShape = RoundedCornerShape(8.dp)
private val MarkdownQuoteBarShape = RoundedCornerShape(2.dp)

private val MarkdownBoldStyle = SpanStyle(fontWeight = FontWeight.Bold)
private val MarkdownBoldUnderlineStyle = SpanStyle(
    fontWeight = FontWeight.Bold,
    textDecoration = TextDecoration.Underline,
)
private val MarkdownItalicStyle = SpanStyle(fontStyle = FontStyle.Italic)
private val MarkdownBoldItalicStyle = SpanStyle(
    fontWeight = FontWeight.Bold,
    fontStyle = FontStyle.Italic,
)
private val MarkdownStrikethroughStyle = SpanStyle(textDecoration = TextDecoration.LineThrough)

private data class MarkdownParseCacheKey(
    val content: String,
    val options: ChatTextDisplayOptions,
)

private val markdownBlocksCache = object : LruCache<MarkdownParseCacheKey, List<MarkdownBlock>>(256) {}

private fun parseAndProcessMarkdownCached(
    content: String,
    options: ChatTextDisplayOptions,
): List<MarkdownBlock> {
    if (content.length > 16_384) {
        return MessageTextPostProcessor.processMarkdownBlocks(
            MessageMarkdownParser.parse(content),
            options,
        )
    }
    val key = MarkdownParseCacheKey(content, options)
    markdownBlocksCache.get(key)?.let { return it }
    val computed = MessageTextPostProcessor.processMarkdownBlocks(
        MessageMarkdownParser.parse(content),
        options,
    )
    markdownBlocksCache.put(key, computed)
    return computed
}

@Composable
internal fun MarkdownMessageContent(
    content: String,
    textColor: Color,
    previewMode: Boolean = false,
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
    val blocks = remember(content, textOptions) {
        parseAndProcessMarkdownCached(content, textOptions)
    }
    val chatFontSizeSp = LocalChatFontSizeSp.current
    val linkColor = if (textColor == MiuixTheme.colorScheme.onPrimary) {
        textColor
    } else {
        MiuixTheme.colorScheme.primary
    }
    val disableInteractions = previewMode || focusedForTextSelection

    FocusedSelectableTextHost(
        enabled = focusedForTextSelection && !previewMode && focusedTextSelectionHost != null,
        selectionHost = focusedTextSelectionHost,
        selectionKey = selectionKey,
        selectionColors = selectionColors,
        modifier = modifier,
    ) {
        MarkdownBlockColumn(
            blocks = blocks,
            textColor = textColor,
            linkColor = linkColor,
            baseFontSizeSp = chatFontSizeSp,
            previewMode = disableInteractions,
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
                        buildInlineAnnotatedString(
                            lines = listOf(block.inlines),
                            textColor = textColor,
                            linkColor = linkColor,
                            baseFontSizeSp = baseFontSizeSp * scale,
                            previewMode = previewMode,
                            onLinkClick = linkClickForwarder,
                        )
                    }
                    val appFontFamily = LocalAppFontFamily.current
                    val headingStyle = remember(textColor, fontSize, lineHeight, appFontFamily) {
                        TextStyle(
                            color = textColor,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            fontWeight = FontWeight.Bold,
                            fontFamily = appFontFamily,
                        )
                    }
                    BasicText(
                        text = annotated,
                        style = headingStyle,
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
                        onClick = { onImageClick(part.image.url, part.image.alt) },
                        onLongClick = onLongClick,
                    )
                }

                is ParagraphPart.TextLines -> {
                    val annotated = remember(part.lines, textColor, linkColor, baseFontSizeSp, previewMode) {
                        buildInlineAnnotatedString(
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
                        style = paragraphStyle,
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
            val request = remember(context, requestData, retryNonce, maxWidthPx, maxHeightPx) {
                ImageRequest.Builder(context)
                    .data(requestData)
                    .size(maxWidthPx, maxHeightPx)
                    .precision(Precision.INEXACT)
                    .crossfade(true)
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var copied by remember(block.code) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MarkdownCodeShape)
            .background(textColor.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        DisableSelection {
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
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("code", block.code))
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
        }
        Spacer(modifier = Modifier.height(6.dp))
        val codeScrollState = rememberScrollState()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScrollbar(codeScrollState, compact = true)
                .horizontalScroll(codeScrollState),
        ) {
            val codeTextStyle = remember(textColor, baseFontSizeSp) {
                TextStyle(
                    color = textColor,
                    fontFamily = FontFamily.Monospace,
                    fontSize = (baseFontSizeSp * 0.86f).sp,
                    lineHeight = (baseFontSizeSp * 1.24f).sp,
                )
            }
            BasicText(
                text = block.code,
                style = codeTextStyle,
            )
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

    val appFontFamily = LocalAppFontFamily.current
    val mathTextStyle = remember(textColor, baseFontSizeSp, appFontFamily) {
        TextStyle(
            color = textColor,
            fontSize = baseFontSizeSp.sp,
            lineHeight = (baseFontSizeSp * 1.35f).sp,
            fontFamily = appFontFamily,
        )
    }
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
                style = mathTextStyle,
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScrollbar(mathScrollState, compact = true)
                .horizontalScroll(mathScrollState)
                .padding(vertical = 2.dp),
        ) {
            BasicText(
                text = annotated,
                style = mathTextStyle,
            )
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
    val appFontFamily = LocalAppFontFamily.current
    val headerCellStyle = remember(textColor, cellFontSize, cellLineHeight, appFontFamily) {
        TextStyle(
            color = textColor,
            fontSize = cellFontSize,
            lineHeight = cellLineHeight,
            fontWeight = FontWeight.SemiBold,
            fontFamily = appFontFamily,
        )
    }
    val bodyCellStyle = remember(textColor, cellFontSize, cellLineHeight, appFontFamily) {
        TextStyle(
            color = textColor,
            fontSize = cellFontSize,
            lineHeight = cellLineHeight,
            fontFamily = appFontFamily,
        )
    }

    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val linkClickForwarder: (String) -> Unit = remember { { url -> currentOnLinkClick(url) } }
    val tableScrollState = rememberScrollState()
    Box(
        modifier = Modifier
            .horizontalScrollbar(tableScrollState, compact = true)
            .horizontalScroll(tableScrollState),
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
                        buildInlineAnnotatedString(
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
                        style = headerCellStyle,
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
                            buildInlineAnnotatedString(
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
                            style = bodyCellStyle,
                            modifier = Modifier
                                .widthIn(min = 64.dp, max = 180.dp)
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
            }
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
            fontSize = (baseFontSizeSp * 0.88f).sp,
            background = textColor.copy(alpha = 0.10f),
        )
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
}

private fun buildInlineAnnotatedString(
    lines: List<List<MarkdownInline>>,
    textColor: Color,
    linkColor: Color,
    baseFontSizeSp: Float,
    previewMode: Boolean,
    onLinkClick: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    val styles = InlineStyleCache(textColor, linkColor, baseFontSizeSp)
    for (idx in lines.indices) {
        if (idx > 0) append('\n')
        appendInlines(
            inlines = lines[idx],
            styles = styles,
            previewMode = previewMode,
            onLinkClick = onLinkClick,
        )
    }
}

private fun AnnotatedString.Builder.appendInlines(
    inlines: List<MarkdownInline>,
    styles: InlineStyleCache,
    previewMode: Boolean,
    onLinkClick: (String) -> Unit,
) {
    for (i in inlines.indices) {
        when (val inline = inlines[i]) {
            is MarkdownInline.Text -> append(inline.text)

            is MarkdownInline.Code -> withStyle(styles.codeSpanStyle) {
                append(" ")
                append(inline.code)
                append(" ")
            }

            is MarkdownInline.Bold -> withStyle(MarkdownBoldStyle) {
                appendInlines(inline.children, styles, previewMode, onLinkClick)
            }

            is MarkdownInline.BoldUnderline -> withStyle(MarkdownBoldUnderlineStyle) {
                appendInlines(inline.children, styles, previewMode, onLinkClick)
            }

            is MarkdownInline.Italic -> withStyle(MarkdownItalicStyle) {
                appendInlines(inline.children, styles, previewMode, onLinkClick)
            }

            is MarkdownInline.BoldItalic -> withStyle(MarkdownBoldItalicStyle) {
                appendInlines(inline.children, styles, previewMode, onLinkClick)
            }

            is MarkdownInline.Strikethrough -> withStyle(MarkdownStrikethroughStyle) {
                appendInlines(inline.children, styles, previewMode, onLinkClick)
            }

            is MarkdownInline.Link -> {
                if (previewMode) {
                    withStyle(styles.linkSpanStyle) {
                        appendInlines(inline.label, styles, true, onLinkClick)
                    }
                } else {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = inline.url,
                            styles = styles.linkTextStyles,
                            linkInteractionListener = { onLinkClick(inline.url) },
                        ),
                    ) {
                        appendInlines(inline.label, styles, false, onLinkClick)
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
                    defaultColor = styles.textColor,
                    baseFontSizeSp = styles.baseFontSizeSp,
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
