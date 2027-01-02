// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.ChatQuoteFormatter
import im.yunluo7.hikaria.protocol.FormattedSegment
import im.yunluo7.hikaria.protocol.LocalMentionDisplayLookup
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QuoteMessageItem
import im.yunluo7.hikaria.protocol.QuoteReplyBlock
import im.yunluo7.hikaria.protocol.QuoteSenderGroup
import im.yunluo7.hikaria.protocol.QuoteSliceSize
import im.yunluo7.hikaria.ui.chat.MarkdownMessageContent
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.QuoteAvatarBubbleGap
import im.yunluo7.hikaria.ui.components.QuoteAvatarSize
import im.yunluo7.hikaria.ui.components.QuoteAvatarTopOffset
import im.yunluo7.hikaria.ui.components.QuoteBodyFontSizeSp
import im.yunluo7.hikaria.ui.components.QuoteBodyLineHeightSp
import im.yunluo7.hikaria.ui.components.QuoteBodyTextColor
import im.yunluo7.hikaria.ui.components.QuoteBubbleCornerRadius
import im.yunluo7.hikaria.ui.components.QuoteBubbleGradientEnd
import im.yunluo7.hikaria.ui.components.QuoteBubbleGradientMid
import im.yunluo7.hikaria.ui.components.QuoteBubbleGradientStart
import im.yunluo7.hikaria.ui.components.QuoteBubbleHorizontalPadding
import im.yunluo7.hikaria.ui.components.QuoteBubbleMaxWidth
import im.yunluo7.hikaria.ui.components.QuoteBubbleMinWidth
import im.yunluo7.hikaria.ui.components.QuoteMarkdownBubbleMaxWidth
import im.yunluo7.hikaria.ui.components.QuoteMarkdownWideBubbleMaxWidth
import im.yunluo7.hikaria.ui.components.QuoteBubbleVerticalPaddingContinuation
import im.yunluo7.hikaria.ui.components.QuoteBubbleVerticalPaddingFirst
import im.yunluo7.hikaria.ui.components.QuoteExportOuterPaddingDp
import im.yunluo7.hikaria.ui.components.QuoteMentionLinkColor
import im.yunluo7.hikaria.ui.components.QuoteNameFontSizeSp
import im.yunluo7.hikaria.ui.components.QuoteReplyBodyColor
import im.yunluo7.hikaria.ui.components.QuoteReplySurfaceColor
import im.yunluo7.hikaria.ui.components.QuoteSameSenderBubbleGap
import im.yunluo7.hikaria.ui.components.QuoteScaledCaptureContainer
import im.yunluo7.hikaria.ui.components.QuoteSenderGroupGap
import im.yunluo7.hikaria.ui.components.drawTransparencyCheckerboard
import im.yunluo7.hikaria.ui.components.resolveQuoteSenderNameColor
import im.yunluo7.hikaria.ui.media.BundledQqFace
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliFontFamily
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.SenderNameColorMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

private val DesktopQuoteBubbleShape = RoundedCornerShape(QuoteBubbleCornerRadius)
private val DesktopQuoteReplyShape = RoundedCornerShape(8.dp)
private val DesktopQuoteImageShape = RoundedCornerShape(12.dp)
private val DesktopQuoteBubbleBrush = Brush.linearGradient(
    colors = listOf(
        QuoteBubbleGradientStart,
        QuoteBubbleGradientMid,
        QuoteBubbleGradientEnd,
    ),
)

@Composable
private fun Modifier.quoteCaptureBlock(
    blockKey: String,
    capturing: Boolean,
    captureRevision: Int,
    registry: MutableMap<String, GraphicsLayer>,
): Modifier {
    if (!capturing) return this
    val layer = rememberGraphicsLayer()
    DisposableEffect(blockKey, layer, registry) {
        registry[blockKey] = layer
        onDispose {
            if (registry[blockKey] === layer) {
                registry.remove(blockKey)
            }
        }
    }
    return this.drawWithContent {
        @Suppress("UNUSED_VARIABLE")
        val rev = captureRevision
        layer.record {
            this@drawWithContent.drawContent()
        }
        drawLayer(layer)
    }
}

internal fun stitchDesktopQuoteSlicesToPng(
    slices: List<ImageBitmap>,
    outerPaddingPx: Int,
    groupGapPx: Int,
): ByteArray? {
    val plan = ChatQuoteFormatter.computeTransparentStitchPlan(
        slices = slices.map { QuoteSliceSize(it.width, it.height) },
        outerPaddingPx = outerPaddingPx,
        groupGapPx = groupGapPx,
    ) ?: return null

    return Surface.makeRasterN32Premul(plan.outputWidth, plan.outputHeight).use { surface ->
        val canvas = surface.canvas
        canvas.clear(0)
        Paint().use { paint ->
            for (rect in plan.sliceRects) {
                val slice = slices.getOrNull(rect.sourceIndex) ?: continue
                val skiaBitmap = slice.asSkiaBitmap()
                if (skiaBitmap.width <= 0 || skiaBitmap.height <= 0) continue
                SkiaImage.makeFromBitmap(skiaBitmap).use { img ->
                    canvas.drawImageRect(
                        image = img,
                        src = Rect.makeWH(skiaBitmap.width.toFloat(), skiaBitmap.height.toFloat()),
                        dst = Rect.makeXYWH(
                            rect.left.toFloat(),
                            rect.top.toFloat(),
                            rect.width.toFloat(),
                            rect.height.toFloat(),
                        ),
                        samplingMode = SamplingMode.MITCHELL,
                        paint = paint,
                        strict = false,
                    )
                }
            }
        }
        surface.makeImageSnapshot().use { snapshot ->
            snapshot.encodeToData(EncodedImageFormat.PNG)?.use { data -> data.bytes }
        }
    }
}

@Composable
fun ChatQuoteDialog(
    room: Room,
    messages: List<Message>,
    allMessagesById: Map<String, Message>,
    groupMembersById: Map<Long, GroupMember>,
    store: AppStore,
    onDismiss: (exported: Boolean) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val baseDensity = LocalDensity.current
    val scope = rememberCoroutineScope()

    var exporting by remember { mutableStateOf(false) }
    var hasExported by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var captureRevision by remember { mutableIntStateOf(0) }
    val captureLayers = remember { LinkedHashMap<String, GraphicsLayer>() }

    var pendingStickerSave by remember { mutableStateOf<Pair<ByteArray, String>?>(null) }
    var preferPrependLocalSticker by remember { mutableStateOf(true) }

    val selfAccount = store.selfAccount
    val selfUin = selfAccount?.uin ?: 0L
    val selfNick = selfAccount?.nick.orEmpty()
    val antiRecallEnabled = store.prefsState.antiRecallEnabled
    val markdownEnabled = store.prefsState.markdownEnabled
    val senderNameColorMode = store.prefsState.senderNameColorMode
    val textOptions = store.prefsState.chatTextDisplayOptions
    val rawMarkdownMessageIds = messages.mapNotNull { msg ->
        msg.id.takeIf { store.isMessageShowingRawMarkdown(msg.roomId, msg.id) }
    }.toSet()

    val preferredNameColor = when (senderNameColorMode) {
        SenderNameColorMode.ANDROID_SEVEN_COLOR -> null
        SenderNameColorMode.LIULI_TERTIARY -> liuli.tertiary
    }

    val mentionLookup = remember(groupMembersById, selfUin, selfNick) {
        MentionDisplayLookup(
            groupMembersById = groupMembersById,
            contactsById = emptyMap(),
            selfUin = selfUin,
            selfNick = selfNick,
        )
    }

    val model = remember(
        messages,
        allMessagesById,
        groupMembersById,
        selfUin,
        selfNick,
        antiRecallEnabled,
        markdownEnabled,
        rawMarkdownMessageIds,
    ) {
        ChatQuoteFormatter.prepare(
            messages = messages,
            allMessagesById = allMessagesById,
            groupMembersById = groupMembersById,
            selfUin = selfUin,
            selfNick = selfNick,
            antiRecallEnabled = antiRecallEnabled,
            markdownEnabled = markdownEnabled,
            rawMarkdownMessageIds = rawMarkdownMessageIds,
        )
    }

    val captureScale = remember(baseDensity.density) {
        (2.5f / baseDensity.density).coerceIn(1f, 3f)
    }
    val captureDensity = remember(baseDensity.density, captureScale) {
        Density(density = baseDensity.density * captureScale, fontScale = 1f)
    }

    LaunchedEffect(pendingStickerSave != null) {
        if (pendingStickerSave != null) {
            store.refreshLocalStickers()
        }
    }

    suspend fun captureQuotePngBytes(): ByteArray? {
        if (model.groups.isEmpty()) return null
        capturing = true
        captureRevision += 1
        try {
            withFrameNanos { }
            withFrameNanos { }
            withFrameNanos { }

            val orderedKeys = model.groups.indices.map { "group_$it" }
            val slices = orderedKeys.mapNotNull { key ->
                val layer = captureLayers[key] ?: return@mapNotNull null
                runCatching { layer.toImageBitmap() }.getOrNull()?.takeIf { it.width > 0 && it.height > 0 }
            }
            if (slices.isEmpty()) return null

            val outerPadPx = with(captureDensity) { QuoteExportOuterPaddingDp.roundToPx() }
            val groupGapPx = with(captureDensity) { QuoteSenderGroupGap.roundToPx() }
            return try {
                withContext(Dispatchers.Default) {
                    stitchDesktopQuoteSlicesToPng(
                        slices = slices,
                        outerPaddingPx = outerPadPx,
                        groupGapPx = groupGapPx,
                    )
                }
            } finally {
                slices.forEach { slice ->
                    runCatching { slice.asSkiaBitmap().close() }
                }
            }
        } finally {
            capturing = false
        }
    }

    fun runExportAction(action: suspend (ByteArray, String) -> Unit) {
        if (exporting || model.groups.isEmpty()) return
        exporting = true
        scope.launch {
            try {
                val pngBytes = captureQuotePngBytes()
                if (pngBytes == null) {
                    store.emitLocalToast("生成 Quote 失败，请重试")
                    return@launch
                }
                val fileName = ChatQuoteFormatter.buildQuoteFileName(
                    groups = model.groups,
                    timestampMs = System.currentTimeMillis(),
                )
                action(pngBytes, fileName)
            } catch (err: Throwable) {
                store.emitLocalToast(err.message ?: "生成 Quote 失败")
            } finally {
                exporting = false
            }
        }
    }

    val scrollState = rememberScrollState()

    DesktopModalDialog(
        title = "生成 Quote 图片",
        subtitle = "已选择 ${model.messageCount} 条消息",
        onDismiss = { if (!exporting) onDismiss(hasExported) },
        width = 560.dp,
        maxHeight = 740.dp,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    text = "取消",
                    enabled = !exporting,
                    onClick = { onDismiss(hasExported) },
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        text = "复制图片",
                        enabled = !exporting && model.groups.isNotEmpty(),
                        onClick = {
                            runExportAction { pngBytes, _ ->
                                val copied = withContext(Dispatchers.IO) {
                                    DesktopPlatform.copyImageToClipboard(pngBytes)
                                }
                                if (copied) {
                                    hasExported = true
                                    store.emitLocalToast("已复制 Quote 到剪贴板")
                                } else {
                                    store.emitLocalToast("复制 Quote 到剪贴板失败")
                                }
                            }
                        },
                    )
                    TextButton(
                        text = "保存图片",
                        enabled = !exporting && model.groups.isNotEmpty(),
                        onClick = {
                            runExportAction { pngBytes, fileName ->
                                withContext(Dispatchers.IO) {
                                    DesktopPlatform.saveBytesToFile(fileName, pngBytes)
                                }.onSuccess { saved ->
                                    hasExported = true
                                    store.emitLocalToast("已保存 Quote 至 ${saved.name}")
                                }.onFailure { err ->
                                    val msg = err.message.orEmpty()
                                    if (!msg.contains("取消")) {
                                        store.emitLocalToast("保存 Quote 失败: ${msg.ifBlank { "未知错误" }}")
                                    }
                                }
                            }
                        },
                    )
                    TextButton(
                        text = "存到表情库",
                        enabled = !exporting && model.groups.isNotEmpty(),
                        onClick = {
                            runExportAction { pngBytes, fileName ->
                                pendingStickerSave = pngBytes to fileName
                            }
                        },
                    )
                    TextButton(
                        text = if (exporting) "生成中…" else "发送",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        enabled = !exporting && model.groups.isNotEmpty(),
                        onClick = {
                            runExportAction { pngBytes, _ ->
                                store.sendImage(
                                    roomId = room.roomId,
                                    imageBytes = pngBytes,
                                    mimeType = "image/png",
                                    asSticker = true,
                                )
                                hasExported = true
                                onDismiss(true)
                            }
                        },
                    )
                }
            }
        },
    ) {
        val previewShape = RoundedCornerShape(14.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = 200.dp, max = 520.dp)
                .clip(previewShape)
                .drawBehind { drawTransparencyCheckerboard(isDark = liuli.isDark) }
                .border(0.5.dp, liuli.hairline, previewShape),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (model.groups.isEmpty()) {
                    Text(
                        text = "当前没有可生成 Quote 的消息",
                        fontSize = 13.sp,
                        color = liuli.onGlassSecondary,
                    )
                } else {
                    QuoteScaledCaptureContainer(captureScale = captureScale) {
                        CompositionLocalProvider(
                            LocalAnimatedEmojiEnabled provides false,
                            LocalMentionDisplayLookup provides mentionLookup,
                            LocalChatTextDisplayOptions provides textOptions,
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(QuoteSenderGroupGap),
                            ) {
                                model.groups.forEachIndexed { index, group ->
                                    DesktopQuoteGroupBlock(
                                        group = group,
                                        roomId = room.roomId,
                                        preferredNameColor = preferredNameColor,
                                        modifier = Modifier.quoteCaptureBlock(
                                            blockKey = "group_$index",
                                            capturing = capturing,
                                            captureRevision = captureRevision,
                                            registry = captureLayers,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            DesktopVerticalScrollbarOverlay(scrollState = scrollState, compact = true)
        }
    }

    pendingStickerSave?.let { (pngBytes, fileName) ->
        DesktopSaveToStickerPackDialog(
            packs = store.localStickerIndex.packs,
            resolveStickerFile = { packId, stickerFileName ->
                store.resolveLocalStickerFile(packId, stickerFileName)
            },
            initialPrepend = preferPrependLocalSticker,
            onSaveToPack = { packId, prepend ->
                preferPrependLocalSticker = prepend
                pendingStickerSave = null
                store.saveImageToLocalStickers(
                    bytes = pngBytes,
                    fileNameHint = fileName,
                    mimeType = "image/png",
                    targetPackId = packId,
                    prepend = prepend,
                )
                hasExported = true
            },
            onCreateAndSave = { packName, prepend ->
                preferPrependLocalSticker = prepend
                pendingStickerSave = null
                store.saveImageToLocalStickers(
                    bytes = pngBytes,
                    fileNameHint = fileName,
                    mimeType = "image/png",
                    newPackName = packName,
                    prepend = prepend,
                )
                hasExported = true
            },
            onDismiss = { pendingStickerSave = null },
        )
    }
}

@Composable
private fun DesktopQuoteGroupBlock(
    group: QuoteSenderGroup,
    roomId: Long,
    preferredNameColor: Color?,
    modifier: Modifier = Modifier,
) {
    val nameColor = remember(group.senderId, group.displayName, preferredNameColor) {
        resolveQuoteSenderNameColor(
            senderId = group.senderId,
            displayName = group.displayName,
            preferredColor = preferredNameColor,
        )
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Top,
    ) {
        ChatAvatar(
            id = group.senderId,
            name = group.displayName,
            isGroup = false,
            size = QuoteAvatarSize,
            avatarUrl = group.avatarUrl.takeIf { it.isNotBlank() },
            modifier = Modifier.padding(top = QuoteAvatarTopOffset),
        )
        Spacer(modifier = Modifier.width(QuoteAvatarBubbleGap))
        Column(
            verticalArrangement = Arrangement.spacedBy(QuoteSameSenderBubbleGap),
        ) {
            group.items.forEachIndexed { itemIndex, item ->
                DesktopQuoteBubble(
                    group = group,
                    item = item,
                    roomId = roomId,
                    nameColor = nameColor,
                    preferredNameColor = preferredNameColor,
                    showHeader = itemIndex == 0,
                )
            }
        }
    }
}

@Composable
private fun DesktopQuoteBubble(
    group: QuoteSenderGroup,
    item: QuoteMessageItem,
    roomId: Long,
    nameColor: Color,
    preferredNameColor: Color?,
    showHeader: Boolean,
) {
    val fontFamily = LocalLiuliFontFamily.current
    val verticalPad = if (showHeader) QuoteBubbleVerticalPaddingFirst else QuoteBubbleVerticalPaddingContinuation
    val reply = item.replyBlock
    val bubbleMaxWidth = when {
        item.preferWideBubble -> QuoteMarkdownWideBubbleMaxWidth
        item.renderAsMarkdown -> QuoteMarkdownBubbleMaxWidth
        else -> QuoteBubbleMaxWidth
    }
    Column(
        modifier = Modifier
            .widthIn(min = QuoteBubbleMinWidth, max = bubbleMaxWidth)
            .clip(DesktopQuoteBubbleShape)
            .background(DesktopQuoteBubbleBrush)
            .padding(horizontal = QuoteBubbleHorizontalPadding, vertical = verticalPad),
    ) {
        if (showHeader) {
            Text(
                text = group.displayName,
                fontSize = QuoteNameFontSizeSp.sp,
                fontWeight = FontWeight.Bold,
                color = nameColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = fontFamily,
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        if (reply != null) {
            DesktopQuoteReplyStrip(
                reply = reply,
                preferredNameColor = preferredNameColor,
            )
            if (item.imageFiles.isNotEmpty() || item.displayText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
        if (item.imageFiles.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item.imageFiles.forEach { file ->
                    DesktopQuoteImageThumbnail(
                        roomId = roomId,
                        messageId = item.messageId,
                        file = file,
                    )
                }
            }
            if (item.displayText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
        if (item.displayText.isNotEmpty()) {
            if (item.renderAsMarkdown) {
                MarkdownMessageContent(
                    content = item.displayText,
                    textColor = QuoteBodyTextColor,
                    linkColor = QuoteMentionLinkColor,
                    selfUin = 0L,
                    roomId = roomId,
                    baseFontSizeSpOverride = QuoteBodyFontSizeSp,
                    previewMode = true,
                    staticExportMode = true,
                    selectable = false,
                )
            } else {
                DesktopQuoteRichText(displayBody = item.displayText)
            }
        }
    }
}

@Composable
private fun DesktopQuoteReplyStrip(
    reply: QuoteReplyBlock,
    preferredNameColor: Color?,
) {
    val fontFamily = LocalLiuliFontFamily.current
    val accentColor = remember(reply.senderId, reply.username, preferredNameColor) {
        resolveQuoteSenderNameColor(
            senderId = reply.senderId,
            displayName = reply.username,
            preferredColor = preferredNameColor,
        )
    }
    Row(
        modifier = Modifier
            .clip(DesktopQuoteReplyShape)
            .background(QuoteReplySurfaceColor)
            .padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(2.5.dp)
                .height(34.dp)
                .background(accentColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Text(
                text = reply.username,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = fontFamily,
            )
            Text(
                text = reply.previewText,
                fontSize = 12.sp,
                color = QuoteReplyBodyColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = fontFamily,
            )
        }
    }
}

@Composable
private fun DesktopQuoteImageThumbnail(
    roomId: Long,
    messageId: String,
    file: MessageFile,
) {
    val maxW = 220f
    val maxH = 180f
    val rawW = file.width ?: 0
    val rawH = file.height ?: 0
    val sizeModifier = if (rawW > 0 && rawH > 0) {
        val ratio = minOf(maxW / rawW.toFloat(), maxH / rawH.toFloat(), 1f)
        val wDp = (rawW * ratio).coerceIn(56f, maxW).dp
        val hDp = (rawH * ratio).coerceIn(56f, maxH).dp
        Modifier.size(width = wDp, height = hDp)
    } else {
        Modifier.widthIn(min = 96.dp, max = maxW.dp).heightIn(max = maxH.dp)
    }
    val cacheKey = remember(roomId, messageId, file.url, file.fid, file.order) {
        MediaCacheKey.forMessageFile(roomId, messageId, file)
    }
    CachedMediaImage(
        cacheKey = cacheKey,
        roomId = roomId,
        messageId = messageId,
        category = MediaCacheKey.categoryForFile(file),
        url = file.url,
        suggestedName = file.name,
        mimeType = file.type,
        preferThumbnail = true,
        contentDescription = file.name ?: "图片",
        contentScale = ContentScale.Fit,
        animated = false,
        maxDimensionPx = 512,
        showLoadingSpinner = false,
        modifier = sizeModifier.clip(DesktopQuoteImageShape),
    )
}

@Composable
private fun DesktopQuoteRichText(displayBody: String) {
    val textOptions = LocalChatTextDisplayOptions.current
    val animatedEmojiEnabled = LocalAnimatedEmojiEnabled.current
    val fontFamily = LocalLiuliFontFamily.current
    val segments = remember(displayBody, textOptions, animatedEmojiEnabled) {
        MessageTextPostProcessor.processRichSegments(
            MessageFormatter.tokenizeRichText(
                content = displayBody,
                tokenizeUnicodeEmoji = animatedEmojiEnabled,
            ),
            textOptions,
        )
    }
    val hasPlaceholderMention = remember(segments) {
        segments.any { it is FormattedSegment.Mention && MessageFormatter.isPlaceholderAtDisplay(it.display, it.qq) }
    }
    val mentionLookup = if (hasPlaceholderMention) LocalMentionDisplayLookup.current else MentionDisplayLookup.Empty
    val (annotated, inlineContent) = remember(segments, mentionLookup) {
        val inlineMap = HashMap<String, InlineTextContent>()
        val faceSizeSp = QuoteBodyLineHeightSp.sp
        val text = buildAnnotatedString {
            segments.forEach { seg ->
                when (seg) {
                    is FormattedSegment.Plain -> append(seg.text)
                    is FormattedSegment.Mention -> withStyle(
                        SpanStyle(color = QuoteMentionLinkColor, fontWeight = FontWeight.Medium),
                    ) {
                        val resolvedDisplay = if (mentionLookup.isEmpty) {
                            seg.display
                        } else {
                            MessageFormatter.resolveMentionDisplay(seg.qq, seg.display, mentionLookup::resolve)
                        }
                        append(resolvedDisplay)
                    }
                    is FormattedSegment.Link -> withStyle(
                        SpanStyle(
                            color = QuoteMentionLinkColor,
                            textDecoration = TextDecoration.Underline,
                        ),
                    ) {
                        append(seg.url)
                    }
                    is FormattedSegment.UnicodeEmoji -> append(seg.emoji)
                    is FormattedSegment.Face -> {
                        if (seg.id in QqFaceCatalog.availableAssetIds) {
                            val key = "face_${seg.id}"
                            if (!inlineMap.containsKey(key)) {
                                inlineMap[key] = InlineTextContent(
                                    Placeholder(
                                        width = faceSizeSp,
                                        height = faceSizeSp,
                                        placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                                    ),
                                ) {
                                    BundledQqFace(
                                        faceId = seg.id,
                                        contentDescription = seg.label,
                                        animated = false,
                                        targetSizeDp = with(LocalDensity.current) { faceSizeSp.toDp() },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            appendInlineContent(key, "[${seg.label}]")
                        } else {
                            append("[${seg.label}]")
                        }
                    }
                }
            }
        }
        text to inlineMap
    }
    BasicText(
        text = annotated,
        inlineContent = inlineContent,
        style = TextStyle(
            color = QuoteBodyTextColor,
            fontSize = QuoteBodyFontSizeSp.sp,
            lineHeight = QuoteBodyLineHeightSp.sp,
            fontFamily = fontFamily,
        ),
    )
}
