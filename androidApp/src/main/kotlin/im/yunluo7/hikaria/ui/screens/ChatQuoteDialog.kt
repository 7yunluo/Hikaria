// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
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
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.CompactChatTopBar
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
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalAppFontFamily
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

private const val MAX_CACHED_QUOTE_FILES = 6
private val QuoteBubbleShape = RoundedCornerShape(QuoteBubbleCornerRadius)
private val QuoteReplyShape = RoundedCornerShape(8.dp)
private val QuoteImageShape = RoundedCornerShape(12.dp)
private val QuoteBubbleBrush = Brush.linearGradient(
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

private suspend fun stitchAndroidQuoteSlicesToPng(
    slices: List<ImageBitmap>,
    outerPaddingPx: Int,
    groupGapPx: Int,
): ByteArray? = withContext(Dispatchers.Default) {
    try {
        val plan = ChatQuoteFormatter.computeTransparentStitchPlan(
            slices = slices.map { QuoteSliceSize(it.width, it.height) },
            outerPaddingPx = outerPaddingPx,
            groupGapPx = groupGapPx,
        ) ?: return@withContext null

        val stitched = Bitmap.createBitmap(plan.outputWidth, plan.outputHeight, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(stitched)
            canvas.drawColor(0, PorterDuff.Mode.CLEAR)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            for (rect in plan.sliceRects) {
                val raw = slices.getOrNull(rect.sourceIndex)?.asAndroidBitmap() ?: continue
                if (raw.isRecycled) continue
                val softwareBmp = if (raw.config == Bitmap.Config.HARDWARE || raw.config == null) {
                    raw.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    raw
                }
                if (softwareBmp == null) continue
                try {
                    val srcRect = Rect(0, 0, softwareBmp.width, softwareBmp.height)
                    val dstRect = Rect(rect.left, rect.top, rect.left + rect.width, rect.top + rect.height)
                    canvas.drawBitmap(softwareBmp, srcRect, dstRect, paint)
                } finally {
                    if (softwareBmp !== raw && !softwareBmp.isRecycled) {
                        softwareBmp.recycle()
                    }
                    // Each slice is a private offscreen capture from GraphicsLayer.toImageBitmap(), never rendered by Compose.
                    if (!raw.isRecycled) {
                        raw.recycle()
                    }
                }
            }
            val out = ByteArrayOutputStream(256 * 1024)
            if (!stitched.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                return@withContext null
            }
            out.toByteArray()
        } finally {
            if (!stitched.isRecycled) stitched.recycle()
        }
    } finally {
        for (slice in slices) {
            runCatching {
                val bmp = slice.asAndroidBitmap()
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }
}

private suspend fun saveQuotePngToGallery(
    context: Context,
    pngBytes: ByteArray,
    fileName: String,
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Hikaria")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("无法创建相册图片记录")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(pngBytes)
            } ?: error("无法写入相册图片")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (err: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw err
        }
        Unit
    }
}

private suspend fun writeQuoteCacheUri(
    context: Context,
    pngBytes: ByteArray,
    fileName: String,
): Result<Uri> = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.cacheDir, "quotes").apply { mkdirs() }
        dir.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MAX_CACHED_QUOTE_FILES - 1)
            ?.forEach { old -> runCatching { old.delete() } }

        val target = File(dir, fileName)
        target.writeBytes(pngBytes)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
    }
}

@Composable
fun ChatQuoteDialog(
    messages: List<Message>,
    allMessagesById: Map<String, Message>,
    room: Room,
    groupMembersById: Map<Long, GroupMember>,
    store: AppStore,
    onDismiss: (exported: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val baseDensity = LocalDensity.current
    val scope = rememberCoroutineScope()
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    val parentInsets = WindowInsets.statusBars.union(WindowInsets.navigationBars)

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
    val textOptions = store.prefsState.chatTextDisplayOptions

    val mentionLookup = remember(groupMembersById, selfUin, selfNick) {
        MentionDisplayLookup(
            groupMembersById = groupMembersById,
            contactsById = emptyMap(),
            selfUin = selfUin,
            selfNick = selfNick,
        )
    }

    val rawMarkdownMessageIds = messages.mapNotNull { msg ->
        msg.id.takeIf { store.isMessageShowingRawMarkdown(msg.roomId, msg.id) }
    }.toSet()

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
            return stitchAndroidQuoteSlicesToPng(
                slices = slices,
                outerPaddingPx = outerPadPx,
                groupGapPx = groupGapPx,
            )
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
                    Toast.makeText(context, "生成 Quote 失败，请重试", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val fileName = ChatQuoteFormatter.buildQuoteFileName(
                    groups = model.groups,
                    timestampMs = System.currentTimeMillis(),
                )
                action(pngBytes, fileName)
            } catch (err: Throwable) {
                Toast.makeText(context, err.message ?: "生成 Quote 失败", Toast.LENGTH_SHORT).show()
            } finally {
                exporting = false
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!exporting) onDismiss(hasExported) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val isDark = LocalChatColors.current.isDark
        DialogSystemBarAppearance(
            darkStatusBar = isDark,
            darkNavigationBar = isDark,
        )

        BackHandler(enabled = !exporting) {
            if (pendingStickerSave != null) {
                pendingStickerSave = null
            } else {
                onDismiss(hasExported)
            }
        }

        val pageBg = MiuixTheme.colorScheme.background
        val blurSupported = LocalBackdropBlurSupported.current
        val backdrop: LayerBackdrop? = if (blurSupported) {
            rememberLayerBackdrop {
                drawRect(pageBg)
                drawContent()
            }
        } else {
            null
        }

        val topInsetPadding = parentInsets.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
        val bottomInsetPadding = parentInsets.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
        val scrollState = rememberScrollState()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.surfaceContainer),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScrollbar(scrollState)
                        .verticalScroll(scrollState)
                        .padding(
                            top = topInsetPadding + 68.dp,
                            bottom = 16.dp,
                            start = 16.dp,
                            end = 16.dp,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val cardShape = RoundedCornerShape(18.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .heightIn(min = 180.dp)
                            .clip(cardShape)
                            .drawBehind { drawTransparencyCheckerboard(isDark = isDark) }
                            .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, cardShape)
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (model.groups.isEmpty()) {
                            Text(
                                text = "当前没有可生成 Quote 的消息",
                                fontSize = 14.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                            ) {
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
                                                AndroidQuoteGroupBlock(
                                                    group = group,
                                                    roomId = room.roomId,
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
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MiuixTheme.colorScheme.surface)
                        .border(0.5.dp, MiuixTheme.colorScheme.dividerLine)
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 10.dp,
                            bottom = bottomInsetPadding + 12.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            text = "复制图片",
                            enabled = !exporting && model.groups.isNotEmpty(),
                            onClick = {
                                runExportAction { pngBytes, fileName ->
                                    val uri = writeQuoteCacheUri(context, pngBytes, fileName).getOrThrow()
                                    clipboard?.setPrimaryClip(
                                        ClipData.newUri(context.contentResolver, "chat_quote", uri),
                                    ) ?: error("无法访问系统剪贴板")
                                    hasExported = true
                                    Toast.makeText(context, "已复制 Quote 到剪贴板", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = "存到表情库",
                            enabled = !exporting && model.groups.isNotEmpty(),
                            onClick = {
                                runExportAction { pngBytes, fileName ->
                                    pendingStickerSave = pngBytes to fileName
                                }
                            },
                            modifier = Modifier.weight(1.1f),
                        )
                        TextButton(
                            text = "保存相册",
                            enabled = !exporting && model.groups.isNotEmpty(),
                            onClick = {
                                runExportAction { pngBytes, fileName ->
                                    saveQuotePngToGallery(context, pngBytes, fileName).getOrThrow()
                                    hasExported = true
                                    Toast.makeText(context, "已保存 Quote 到相册", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = "分享",
                            enabled = !exporting && model.groups.isNotEmpty(),
                            onClick = {
                                runExportAction { pngBytes, fileName ->
                                    val uri = writeQuoteCacheUri(context, pngBytes, fileName).getOrThrow()
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    hasExported = true
                                    context.startActivity(Intent.createChooser(shareIntent, "分享 Quote 图片"))
                                }
                            },
                            modifier = Modifier.weight(0.8f),
                        )
                    }
                    TextButton(
                        text = if (exporting) "生成中…" else "发送到当前会话",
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
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            CompactChatTopBar(
                insets = parentInsets,
                backdrop = backdrop,
                edgeFadeBackdrop = null,
                edgeFadeColor = MiuixTheme.colorScheme.surfaceContainer,
                navigationIcon = {
                    BackButton(
                        onClick = { if (!exporting) onDismiss(hasExported) },
                        backdrop = backdrop,
                    )
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quote",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "已选 ${model.messageCount} 条消息",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            pendingStickerSave?.let { (pngBytes, fileName) ->
                SaveToLocalStickerPackDialog(
                    packs = store.localStickerIndex.packs,
                    resolveLocalStickerFile = { packId, stickerFileName ->
                        store.resolveLocalStickerFile(packId, stickerFileName)
                    },
                    initialPrepend = preferPrependLocalSticker,
                    onSelectPack = { packId, prepend ->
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
                    onCreatePackAndSave = { packName, prepend ->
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
    }
}

@Composable
private fun AndroidQuoteGroupBlock(
    group: QuoteSenderGroup,
    roomId: Long,
    modifier: Modifier = Modifier,
) {
    val nameColor = remember(group.senderId, group.displayName) {
        resolveQuoteSenderNameColor(
            senderId = group.senderId,
            displayName = group.displayName,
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
                AndroidQuoteBubble(
                    group = group,
                    item = item,
                    roomId = roomId,
                    nameColor = nameColor,
                    showHeader = itemIndex == 0,
                )
            }
        }
    }
}

@Composable
private fun AndroidQuoteBubble(
    group: QuoteSenderGroup,
    item: QuoteMessageItem,
    roomId: Long,
    nameColor: Color,
    showHeader: Boolean,
) {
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
            .clip(QuoteBubbleShape)
            .background(QuoteBubbleBrush)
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
                fontFamily = LocalAppFontFamily.current,
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        if (reply != null) {
            AndroidQuoteReplyStrip(reply = reply)
            if (item.imageFiles.isNotEmpty() || item.displayText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
        if (item.imageFiles.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item.imageFiles.forEach { file ->
                    AndroidQuoteImageThumbnail(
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
                    baseFontSizeSpOverride = QuoteBodyFontSizeSp,
                    previewMode = true,
                    staticExportMode = true,
                )
            } else {
                AndroidQuoteRichText(displayBody = item.displayText)
            }
        }
    }
}

@Composable
private fun AndroidQuoteReplyStrip(reply: QuoteReplyBlock) {
    val accentColor = remember(reply.senderId, reply.username) {
        resolveQuoteSenderNameColor(
            senderId = reply.senderId,
            displayName = reply.username,
        )
    }
    Row(
        modifier = Modifier
            .clip(QuoteReplyShape)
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
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
        ) {
            Text(
                text = reply.username,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = LocalAppFontFamily.current,
            )
            Text(
                text = reply.previewText,
                fontSize = 12.sp,
                color = QuoteReplyBodyColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = LocalAppFontFamily.current,
            )
        }
    }
}

@Composable
private fun AndroidQuoteImageThumbnail(
    roomId: Long,
    messageId: String,
    file: MessageFile,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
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
    val decodeW = with(density) { (rawW.takeIf { it > 0 }?.coerceAtMost(600) ?: maxW.dp.roundToPx()).coerceAtLeast(1) }
    val decodeH = with(density) { (rawH.takeIf { it > 0 }?.coerceAtMost(600) ?: maxH.dp.roundToPx()).coerceAtLeast(1) }
    val request = remember(context, roomId, messageId, file.url, file.fid, file.name, file.type, decodeW, decodeH) {
        val cacheKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        val model = CachedMediaImage(
            cacheKey = cacheKey,
            roomId = roomId,
            messageId = messageId,
            category = MediaCacheKey.categoryForFile(file),
            url = file.url,
            fileName = file.name,
            mimeType = file.type,
            preferThumbnail = true,
            probeOriginalForGif = false,
            fileSizeBytes = file.size,
        )
        ImageRequest.Builder(context)
            .data(model)
            .size(decodeW, decodeH)
            .scale(Scale.FIT)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = file.name ?: "图片",
        contentScale = ContentScale.Fit,
        modifier = sizeModifier.clip(QuoteImageShape),
    )
}

@Composable
private fun AndroidQuoteRichText(displayBody: String) {
    val textOptions = LocalChatTextDisplayOptions.current
    val animatedEmojiEnabled = LocalAnimatedEmojiEnabled.current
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
    val richText = remember(segments, mentionLookup) {
        buildAnnotatedString {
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
                    is FormattedSegment.Face -> {
                        if (QqFaceCatalog.assetUri(seg.id) != null) {
                            appendInlineContent("face_${seg.id}", "[${seg.label}]")
                        } else {
                            append("[${seg.label}]")
                        }
                    }
                    is FormattedSegment.UnicodeEmoji -> append(seg.emoji)
                    is FormattedSegment.Link -> withStyle(
                        SpanStyle(
                            color = QuoteMentionLinkColor,
                            textDecoration = TextDecoration.Underline,
                        ),
                    ) {
                        append(seg.url)
                    }
                }
            }
        }
    }
    val context = LocalContext.current
    val faceSizeSp = QuoteBodyLineHeightSp
    val facePx = with(LocalDensity.current) { faceSizeSp.sp.roundToPx().coerceAtLeast(1) }
    val inlineFaces = remember(segments, context, facePx) {
        buildMap<String, InlineTextContent> {
            segments.forEach { seg ->
                if (seg is FormattedSegment.Face) {
                    val uri = QqFaceCatalog.assetUri(seg.id) ?: return@forEach
                    val key = "face_${seg.id}"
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
                                    contentDescription = seg.label,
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
    Text(
        text = richText,
        inlineContent = inlineFaces,
        color = QuoteBodyTextColor,
        fontSize = QuoteBodyFontSizeSp.sp,
        lineHeight = QuoteBodyLineHeightSp.sp,
        fontFamily = LocalAppFontFamily.current,
    )
}
