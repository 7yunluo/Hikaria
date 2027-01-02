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
import android.graphics.Rect
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.ChatScreenshotFormatter
import im.yunluo7.hikaria.protocol.ScreenshotSliceSize
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.CompactChatTopBar
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.components.LocalForceDefaultAvatar
import im.yunluo7.hikaria.ui.components.computeMessageGrouping
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.ByteArrayOutputStream
import java.io.File

private const val MAX_CACHED_SCREENSHOT_FILES = 6

@Composable
private fun Modifier.screenshotCaptureBlock(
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

private suspend fun stitchAndroidSlicesToPng(
    slices: List<ImageBitmap>,
    backgroundColorArgb: Int,
    topPaddingPx: Int,
    bottomPaddingPx: Int,
): ByteArray? = withContext(Dispatchers.Default) {
    try {
        val plan = ChatScreenshotFormatter.computeStitchPlan(
            slices = slices.map { ScreenshotSliceSize(it.width, it.height) },
            topPaddingPx = topPaddingPx,
            bottomPaddingPx = bottomPaddingPx,
        ) ?: return@withContext null

        val stitched = Bitmap.createBitmap(plan.outputWidth, plan.outputHeight, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(stitched)
            canvas.drawColor(backgroundColorArgb)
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
                    canvas.drawBitmap(softwareBmp, srcRect, dstRect, null)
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

private suspend fun saveScreenshotPngToGallery(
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

private suspend fun writeScreenshotCacheUri(
    context: Context,
    pngBytes: ByteArray,
    fileName: String,
): Result<Uri> = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.cacheDir, "screenshots").apply { mkdirs() }
        dir.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MAX_CACHED_SCREENSHOT_FILES - 1)
            ?.forEach { old -> runCatching { old.delete() } }

        val target = File(dir, fileName)
        target.writeBytes(pngBytes)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
    }
}

@Composable
fun ChatScreenshotDialog(
    messages: List<Message>,
    allMessagesById: Map<String, Message>,
    room: Room,
    groupMembersById: Map<Long, GroupMember>,
    store: AppStore,
    onDismiss: (exported: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    val parentInsets = WindowInsets.statusBars.union(WindowInsets.navigationBars)

    var anonymize by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var hasExported by remember { mutableStateOf(false) }

    var capturing by remember { mutableStateOf(false) }
    var captureRevision by remember { mutableIntStateOf(0) }
    val captureLayers = remember { LinkedHashMap<String, GraphicsLayer>() }

    val selfAccount = store.selfAccount
    val selfUin = selfAccount?.uin ?: 0L
    val selfNick = selfAccount?.nick.orEmpty()
    val showSelfAvatarInChat = store.prefsState.showSelfAvatarInChat
    val antiRecallEnabled = store.prefsState.antiRecallEnabled

    val senderDisplayNameByUin = remember(groupMembersById) {
        groupMembersById.mapValues { it.value.displayName }
    }
    val knownMemberNamesByUin = remember(groupMembersById, room.roomId, room.roomName, room.isGroup) {
        buildMap<Long, List<String>> {
            for ((uid, member) in groupMembersById) {
                val names = listOf(member.displayName, member.card, member.nickname)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                if (names.isNotEmpty()) {
                    put(uid, names)
                }
            }
            if (!room.isGroup && room.roomId > 0L && room.roomName.isNotBlank()) {
                val existing = get(room.roomId).orEmpty()
                put(room.roomId, (existing + room.roomName.trim()).distinct())
            }
        }
    }

    val model = remember(
        messages,
        allMessagesById,
        room.roomName,
        room.isGroup,
        selfUin,
        selfNick,
        anonymize,
        senderDisplayNameByUin,
        knownMemberNamesByUin,
    ) {
        ChatScreenshotFormatter.prepare(
            messages = messages,
            allMessagesById = allMessagesById,
            roomName = room.roomName,
            isGroup = room.isGroup,
            selfUin = selfUin,
            selfNick = selfNick,
            anonymize = anonymize,
            senderDisplayNameByUin = senderDisplayNameByUin,
            knownMemberNamesByUin = knownMemberNamesByUin,
        )
    }

    val rowMeta = remember(model.messages, antiRecallEnabled) {
        List(model.messages.size) { idx ->
            val msg = model.messages[idx]
            val prev = model.messages.getOrNull(idx - 1)
            val next = model.messages.getOrNull(idx + 1)
            val showDateHeader = prev == null ||
                (if (prev.time > 0L && msg.time > 0L) {
                    MessageDayLabelFormatter.dayKey(prev) != MessageDayLabelFormatter.dayKey(msg)
                } else {
                    MessageDayLabelFormatter.formatLabel(prev) != MessageDayLabelFormatter.formatLabel(msg)
                })
            val nextShowsDateHeader = next != null &&
                (if (msg.time > 0L && next.time > 0L) {
                    MessageDayLabelFormatter.dayKey(msg) != MessageDayLabelFormatter.dayKey(next)
                } else {
                    MessageDayLabelFormatter.formatLabel(msg) != MessageDayLabelFormatter.formatLabel(next)
                })
            val dateLabel = if (showDateHeader) MessageDayLabelFormatter.formatLabel(msg) else ""
            val grouping = computeMessageGrouping(
                prev = prev,
                current = msg,
                next = next,
                isBubble = { m -> !m.system && (!m.deleted || shouldRenderAsRecalledBubble(m, antiRecallEnabled)) },
                showDateHeader = showDateHeader,
                nextShowsDateHeader = nextShowsDateHeader,
            )
            Triple(showDateHeader, dateLabel, grouping)
        }
    }

    val screenshotBg = MiuixTheme.colorScheme.background

    suspend fun captureScreenshotPngBytes(): ByteArray? {
        capturing = true
        captureRevision += 1
        try {
            withFrameNanos { }
            withFrameNanos { }
            withFrameNanos { }

            val orderedKeys = buildList {
                if (model.headerTitle != null) add("header")
                for (i in model.messages.indices) {
                    add("row_$i")
                }
            }
            val slices = orderedKeys.mapNotNull { key ->
                val layer = captureLayers[key] ?: return@mapNotNull null
                runCatching { layer.toImageBitmap() }.getOrNull()?.takeIf { it.width > 0 && it.height > 0 }
            }
            if (slices.isEmpty()) return null

            val topPadPx = if (model.headerTitle == null) with(density) { 12.dp.roundToPx() } else 0
            val bottomPadPx = with(density) { 14.dp.roundToPx() }
            return stitchAndroidSlicesToPng(
                slices = slices,
                backgroundColorArgb = screenshotBg.toArgb(),
                topPaddingPx = topPadPx,
                bottomPaddingPx = bottomPadPx,
            )
        } finally {
            capturing = false
        }
    }

    fun runExportAction(action: suspend (ByteArray, String) -> Unit) {
        if (exporting || model.messages.isEmpty()) return
        exporting = true
        scope.launch {
            try {
                val pngBytes = captureScreenshotPngBytes()
                if (pngBytes == null) {
                    Toast.makeText(context, "生成截图失败，请重试", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val fileName = ChatScreenshotFormatter.buildScreenshotFileName(
                    roomName = room.roomName,
                    anonymize = anonymize,
                    timestampMs = System.currentTimeMillis(),
                )
                action(pngBytes, fileName)
            } catch (err: Throwable) {
                Toast.makeText(context, err.message ?: "生成截图失败", Toast.LENGTH_SHORT).show()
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
            onDismiss(hasExported)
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
                            start = 12.dp,
                            end = 12.dp,
                        ),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val cardShape = RoundedCornerShape(16.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .clip(cardShape)
                            .background(screenshotBg)
                            .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, cardShape),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        val headerTitle = model.headerTitle
                        if (headerTitle != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .screenshotCaptureBlock(
                                        blockKey = "header",
                                        capturing = capturing,
                                        captureRevision = captureRevision,
                                        registry = captureLayers,
                                    )
                                    .background(screenshotBg),
                            ) {
                                Text(
                                    text = headerTitle,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MiuixTheme.colorScheme.dividerLine,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        } else {
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        CompositionLocalProvider(LocalForceDefaultAvatar provides anonymize) {
                            model.messages.forEachIndexed { idx, msg ->
                                val (showDateHeader, dateLabel, grouping) = rowMeta[idx]
                                val showIncomingAvatarSlot = !msg.isSelf
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .screenshotCaptureBlock(
                                            blockKey = "row_$idx",
                                            capturing = capturing,
                                            captureRevision = captureRevision,
                                            registry = captureLayers,
                                        )
                                        .background(screenshotBg)
                                        .padding(horizontal = 12.dp)
                                        .padding(top = if (grouping.sameSenderAsPrev || showDateHeader) 0.dp else 6.dp),
                                ) {
                                    if (showDateHeader && dateLabel.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f))
                                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                                            ) {
                                                Text(
                                                    text = dateLabel,
                                                    fontSize = 11.sp,
                                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                                )
                                            }
                                        }
                                    }

                                    MessageRow(
                                        message = msg,
                                        originalReplyMessage = model.originalReplyByMessageId[msg.id],
                                        isGroup = true,
                                        canSetMessageReaction = false,
                                        showSenderHeader = !msg.isSelf && !grouping.sameSenderAsPrev,
                                        showSenderAvatar = showIncomingAvatarSlot && !grouping.sameSenderAsNext,
                                        showSenderAvatarSlot = showIncomingAvatarSlot,
                                        grouping = grouping,
                                        senderMember = if (anonymize) null else groupMembersById[msg.senderId],
                                        showSelfAvatar = showSelfAvatarInChat && msg.isSelf,
                                        showSelfAvatarImage = showSelfAvatarInChat && msg.isSelf && !grouping.sameSenderAsNext,
                                        antiRecallEnabled = antiRecallEnabled,
                                        showRawMarkdown = store.isMessageShowingRawMarkdown(msg.roomId, msg.id),
                                        selfUin = model.effectiveSelfUin,
                                        selfNick = model.effectiveSelfNick,
                                        isHighlighted = false,
                                        isSearchActive = false,
                                        multiSelectMode = false,
                                        isSelected = false,
                                        canSwipeReply = false,
                                        isListScrolling = { false },
                                        onSwipeReply = {},
                                        onToggleSelect = {},
                                        isVoicePreparing = false,
                                        isVoicePlaying = false,
                                        isVoicePaused = false,
                                        voiceProgress = 0f,
                                        voicePositionMs = 0L,
                                        isVoicePlayed = store.isVoicePlayed(msg.id),
                                        cacheRevision = store.cacheRevision,
                                        fileDownloadProgressFor = { key -> store.fileDownloadProgress[key] },
                                        videoStageProgressFor = { msgId -> store.pendingVideoProgress[msgId] },
                                        onResolveFileUrl = { file, onResolved ->
                                            store.resolveFileDownloadUrl(msg.roomId, msg.id, file, onResolved)
                                        },
                                        isFileCached = { file ->
                                            store.mediaCache?.isCached(MediaCacheKey.forMessageFile(msg.roomId, msg.id, file)) == true
                                        },
                                        onToggleVoice = {},
                                        onSeekVoice = { _, _ -> },
                                        onPrefetchVoice = {},
                                        onPreviewImage = { _, _ -> },
                                        onOpenFile = {},
                                        onOpenForward = {},
                                        onOpenCardUrl = {},
                                        onViewCardSource = {},
                                        onButtonClick = {},
                                        onMarkdownLinkClick = {},
                                        onAutoRenewImage = {},
                                        onAutoRenewReplyImage = {},
                                        onPokeSender = {},
                                        onOpenUserProfile = {},
                                        onMentionSender = { _, _ -> },
                                        onJumpToReply = {},
                                        onToggleReaction = {},
                                        onLongClick = { _, _ -> },
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }

                // 底部操作区：匿名开关 + 导出按钮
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
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !exporting) { anonymize = !anonymize }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "抹除用户信息",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "隐藏会话名，用默认头像与 A/B/C 替代昵称",
                                fontSize = 11.5.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                        GlassSwitch(
                            checked = anonymize,
                            onCheckedChange = { if (!exporting) anonymize = it },
                            enabled = !exporting,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextButton(
                            text = "复制图片",
                            enabled = !exporting,
                            onClick = {
                                runExportAction { pngBytes, fileName ->
                                    val uri = writeScreenshotCacheUri(context, pngBytes, fileName).getOrThrow()
                                    clipboard?.setPrimaryClip(
                                        ClipData.newUri(context.contentResolver, "chat_screenshot", uri),
                                    ) ?: error("无法访问系统剪贴板")
                                    hasExported = true
                                    Toast.makeText(context, "已复制截图到剪贴板", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = "分享",
                            enabled = !exporting,
                            onClick = {
                                runExportAction { pngBytes, fileName ->
                                    val uri = writeScreenshotCacheUri(context, pngBytes, fileName).getOrThrow()
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    hasExported = true
                                    context.startActivity(Intent.createChooser(shareIntent, "分享聊天记录截图"))
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = if (exporting) "生成中…" else "保存相册",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            enabled = !exporting,
                            onClick = {
                                runExportAction { pngBytes, fileName ->
                                    saveScreenshotPngToGallery(context, pngBytes, fileName).getOrThrow()
                                    hasExported = true
                                    Toast.makeText(context, "已保存截图到相册", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1.2f),
                        )
                    }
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
                        text = "生成聊天截图",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "已选 ${model.messages.size} 条消息",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
