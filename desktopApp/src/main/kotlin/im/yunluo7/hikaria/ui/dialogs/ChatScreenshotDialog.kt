// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.ChatScreenshotFormatter
import im.yunluo7.hikaria.protocol.ScreenshotSliceSize
import im.yunluo7.hikaria.ui.chat.DesktopMessageRow
import im.yunluo7.hikaria.ui.chat.MessageDayLabelFormatter
import im.yunluo7.hikaria.ui.chat.shouldRenderAsRecalledBubble
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.LocalForceDefaultAvatar
import im.yunluo7.hikaria.ui.components.computeMessageGrouping
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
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
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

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

internal fun stitchScreenshotBitmapsToPng(
    slices: List<ImageBitmap>,
    backgroundColorArgb: Int,
    topPaddingPx: Int,
    bottomPaddingPx: Int,
): ByteArray? {
    val plan = ChatScreenshotFormatter.computeStitchPlan(
        slices = slices.map { ScreenshotSliceSize(it.width, it.height) },
        topPaddingPx = topPaddingPx,
        bottomPaddingPx = bottomPaddingPx,
    ) ?: return null

    return Surface.makeRasterN32Premul(plan.outputWidth, plan.outputHeight).use { surface ->
        val canvas = surface.canvas
        canvas.clear(backgroundColorArgb)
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
fun ChatScreenshotDialog(
    room: Room,
    messages: List<Message>,
    allMessagesById: Map<String, Message>,
    groupMembersById: Map<Long, GroupMember>,
    store: AppStore,
    onDismiss: (exported: Boolean) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var anonymize by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var hasExported by remember { mutableStateOf(false) }

    var capturing by remember { mutableStateOf(false) }
    var captureRevision by remember { mutableIntStateOf(0) }
    val captureLayers = remember { LinkedHashMap<String, GraphicsLayer>() }

    val selfAccount = store.selfAccount
    val selfUin = selfAccount?.uin ?: 0L
    val selfNick = selfAccount?.nick.orEmpty()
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
            val showDate = prev == null ||
                (if (prev.time > 0L && msg.time > 0L) {
                    MessageDayLabelFormatter.dayKey(prev) != MessageDayLabelFormatter.dayKey(msg)
                } else {
                    MessageDayLabelFormatter.formatLabel(prev) != MessageDayLabelFormatter.formatLabel(msg)
                })
            val nextShowsDate = next != null &&
                (if (msg.time > 0L && next.time > 0L) {
                    MessageDayLabelFormatter.dayKey(msg) != MessageDayLabelFormatter.dayKey(next)
                } else {
                    MessageDayLabelFormatter.formatLabel(msg) != MessageDayLabelFormatter.formatLabel(next)
                })
            val dateLabel = if (showDate) MessageDayLabelFormatter.formatLabel(msg) else ""
            val grouping = computeMessageGrouping(
                prev = prev,
                current = msg,
                next = next,
                isBubble = { m -> !m.system && (!m.deleted || shouldRenderAsRecalledBubble(m, antiRecallEnabled)) },
                showDateHeader = showDate,
                nextShowsDateHeader = nextShowsDate,
            )
            Triple(showDate, dateLabel, grouping)
        }
    }

    // 导出截图始终采用无壁纸、实底不透明气泡配色
    val screenshotBg = MiuixTheme.colorScheme.background
    val surfaceContainer = MiuixTheme.colorScheme.surfaceContainer
    val screenshotLiuli = remember(liuli, screenshotBg, surfaceContainer) {
        liuli.copy(
            hasWallpaper = false,
            bubbleClear = false,
            selfBubble = liuli.selfBubble.copy(alpha = 1f),
            otherBubble = liuli.otherBubble.copy(alpha = 1f),
            acrylicBase = surfaceContainer,
            surfaceCardSubtle = screenshotBg,
        )
    }
    val screenshotChatColors = remember(chatColors, screenshotLiuli) {
        chatColors.copy(
            myBubble = screenshotLiuli.selfBubble,
            onMyBubble = screenshotLiuli.onSelfBubble,
            otherBubble = screenshotLiuli.otherBubble,
            onOtherBubble = screenshotLiuli.onOtherBubble,
            cardBackground = screenshotLiuli.acrylicBase,
        )
    }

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
            val bgArgb = screenshotBg.toArgb()
            return try {
                withContext(Dispatchers.Default) {
                    stitchScreenshotBitmapsToPng(
                        slices = slices,
                        backgroundColorArgb = bgArgb,
                        topPaddingPx = topPadPx,
                        bottomPaddingPx = bottomPadPx,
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
        if (exporting || model.messages.isEmpty()) return
        exporting = true
        scope.launch {
            try {
                val pngBytes = captureScreenshotPngBytes()
                if (pngBytes == null) {
                    store.emitLocalToast("生成截图失败，请重试")
                    return@launch
                }
                val fileName = ChatScreenshotFormatter.buildScreenshotFileName(
                    roomName = room.roomName,
                    anonymize = anonymize,
                    timestampMs = System.currentTimeMillis(),
                )
                action(pngBytes, fileName)
            } catch (err: Throwable) {
                store.emitLocalToast(err.message ?: "生成截图失败")
            } finally {
                exporting = false
            }
        }
    }

    val scrollState = rememberScrollState()

    DesktopModalDialog(
        title = "生成聊天截图",
        subtitle = "已选择 ${model.messages.size} 条消息",
        onDismiss = { if (!exporting) onDismiss(hasExported) },
        width = 580.dp,
        maxHeight = 760.dp,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(enabled = !exporting) { anonymize = !anonymize }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Switch(
                        checked = anonymize,
                        onCheckedChange = { if (!exporting) anonymize = it },
                    )
                    Column {
                        Text(
                            text = "抹除用户信息",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = liuli.onGlass,
                        )
                        Text(
                            text = "隐藏会话名，用默认头像与 A/B/C 替代",
                            fontSize = 11.sp,
                            color = liuli.onGlassSecondary,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        text = "取消",
                        enabled = !exporting,
                        onClick = { onDismiss(hasExported) },
                    )
                    TextButton(
                        text = "复制图片",
                        enabled = !exporting,
                        onClick = {
                            runExportAction { pngBytes, _ ->
                                val copied = withContext(Dispatchers.IO) {
                                    DesktopPlatform.copyImageToClipboard(pngBytes)
                                }
                                if (copied) {
                                    hasExported = true
                                    store.emitLocalToast("已复制截图到剪贴板")
                                } else {
                                    store.emitLocalToast("复制截图到剪贴板失败")
                                }
                            }
                        },
                    )
                    TextButton(
                        text = if (exporting) "生成中…" else "保存图片",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        enabled = !exporting,
                        onClick = {
                            runExportAction { pngBytes, fileName ->
                                withContext(Dispatchers.IO) {
                                    DesktopPlatform.saveBytesToFile(fileName, pngBytes)
                                }.onSuccess { saved ->
                                    hasExported = true
                                    store.emitLocalToast("已保存截图至 ${saved.name}")
                                }.onFailure { err ->
                                    val msg = err.message.orEmpty()
                                    if (!msg.contains("取消")) {
                                        store.emitLocalToast("保存截图失败: ${msg.ifBlank { "未知错误" }}")
                                    }
                                }
                            }
                        },
                    )
                }
            }
        },
    ) {
        val chatShape = RoundedCornerShape(14.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 540.dp)
                .clip(chatShape)
                .background(screenshotBg)
                .border(0.5.dp, liuli.hairline, chatShape),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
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
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = screenshotLiuli.onGlass,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(screenshotLiuli.hairline),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                }

                CompositionLocalProvider(
                    LocalLiuliPalette provides screenshotLiuli,
                    LocalChatColors provides screenshotChatColors,
                    LocalForceDefaultAvatar provides anonymize,
                ) {
                    model.messages.forEachIndexed { idx, msg ->
                        val (showDate, dateLabel, _) = rowMeta[idx]
                        val prev = model.messages.getOrNull(idx - 1)
                        val next = model.messages.getOrNull(idx + 1)
                        val nextShowsDate = next != null &&
                            (if (msg.time > 0L && next.time > 0L) {
                                MessageDayLabelFormatter.dayKey(msg) != MessageDayLabelFormatter.dayKey(next)
                            } else {
                                MessageDayLabelFormatter.formatLabel(msg) != MessageDayLabelFormatter.formatLabel(next)
                            })

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .screenshotCaptureBlock(
                                    blockKey = "row_$idx",
                                    capturing = capturing,
                                    captureRevision = captureRevision,
                                    registry = captureLayers,
                                )
                                .background(screenshotBg),
                        ) {
                            if (showDate && dateLabel.isNotBlank()) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = dateLabel,
                                        fontSize = 11.sp,
                                        color = screenshotLiuli.onGlassSecondary,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(screenshotLiuli.acrylicBase.copy(alpha = 0.85f))
                                            .padding(horizontal = 10.dp, vertical = 3.dp),
                                    )
                                }
                            }

                            DesktopMessageRow(
                                store = store,
                                message = msg,
                                showRawMarkdown = store.isMessageShowingRawMarkdown(msg.roomId, msg.id),
                                originalReplyMessage = model.originalReplyByMessageId[msg.id],
                                prevMessage = prev,
                                nextMessage = next,
                                isGroup = true,
                                showDateHeader = showDate,
                                nextShowsDateHeader = nextShowsDate,
                                highlighted = false,
                                selectionMode = false,
                                isSelected = false,
                                onToggleSelect = {},
                                onEnterSelection = {},
                                onJumpToMessage = {},
                                onOpenImageViewer = { _, _ -> },
                                onOpenForward = {},
                                onOpenForwardTarget = {},
                                onOpenUserProfile = {},
                                onOpenContextMenu = {},
                                onDoubleClickReply = {},
                                senderMember = if (anonymize) null else groupMembersById[msg.senderId],
                                showPlusOne = false,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
            DesktopVerticalScrollbarOverlay(scrollState = scrollState)
        }
    }
}
