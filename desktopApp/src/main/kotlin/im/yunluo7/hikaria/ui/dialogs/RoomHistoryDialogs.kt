// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.LocalStickerPack
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopHorizontalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.LocalShowMessageSeconds
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

enum class DesktopRoomMediaWallMode {
    ALL,
    PHOTOS,
    STICKERS,
}

private data class DesktopGalleryImageItem(
    val message: Message,
    val file: MessageFile,
)

@Composable
fun DesktopRoomMediaGalleryDialog(
    roomId: Long,
    store: AppStore,
    fallbackMessages: List<Message> = emptyList(),
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val fetchedMessages = remember(roomId) { mutableStateListOf<Message>() }
    var activeMode by remember(roomId) { mutableStateOf(DesktopRoomMediaWallMode.ALL) }
    var isLoading by remember(roomId) { mutableStateOf(false) }
    var hasMore by remember(roomId) { mutableStateOf(true) }
    var errorText by remember(roomId) { mutableStateOf<String?>(null) }

    suspend fun loadPage(offset: Int, reset: Boolean) {
        if (isLoading) return
        isLoading = true
        errorText = null
        val res = store.fetchRoomImageMessages(roomId, offset)
        isLoading = false
        res.onSuccess { fetched ->
            if (reset) fetchedMessages.clear()
            val existing = fetchedMessages.mapTo(HashSet()) { it.id }
            fetchedMessages.addAll(fetched.filterNot { it.id in existing })
            hasMore = fetched.size >= 20
        }.onFailure { err ->
            errorText = err.message ?: "加载图片记录失败"
        }
    }

    LaunchedEffect(roomId) {
        loadPage(offset = 0, reset = true)
    }

    val mergedMessages = remember(fetchedMessages.size, fallbackMessages) {
        val byId = LinkedHashMap<String, Message>()
        fetchedMessages.forEach { byId[it.id] = it }
        fallbackMessages.forEach { msg ->
            if (msg.id !in byId && msg.files.any { it.isImage && it.url.isNotBlank() }) {
                byId[msg.id] = msg
            }
        }
        byId.values.sortedByDescending { it.time }
    }

    val mediaItems = remember(mergedMessages, activeMode) {
        mergedMessages.flatMap { msg ->
            msg.files
                .filter { file ->
                    if (!file.isImage || file.url.isBlank()) {
                        false
                    } else {
                        val isSticker = MessageVisualClassifier.isEffectiveSticker(
                            file,
                            MediaCacheKey.forMessageFile(msg.roomId, msg.id, file),
                        )
                        when (activeMode) {
                            DesktopRoomMediaWallMode.ALL -> true
                            DesktopRoomMediaWallMode.PHOTOS -> !isSticker
                            DesktopRoomMediaWallMode.STICKERS -> isSticker
                        }
                    }
                }
                .map { file -> DesktopGalleryImageItem(msg, file) }
        }
    }

    val summaryText = when (activeMode) {
        DesktopRoomMediaWallMode.PHOTOS -> "共加载 ${mediaItems.size} 张图片"
        DesktopRoomMediaWallMode.STICKERS -> "共加载 ${mediaItems.size} 个表情"
        DesktopRoomMediaWallMode.ALL -> "共加载 ${mediaItems.size} 项媒体"
    }
    val columns = if (activeMode == DesktopRoomMediaWallMode.STICKERS) 5 else 4

    DesktopModalDialog(
        title = "会话图片墙",
        subtitle = summaryText,
        onDismiss = onDismiss,
        width = 560.dp,
        maxHeight = 620.dp,
        footer = {
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                DesktopRoomMediaWallMode.ALL to "全部",
                DesktopRoomMediaWallMode.PHOTOS to "图片",
                DesktopRoomMediaWallMode.STICKERS to "表情",
            ).forEach { (modeOption, label) ->
                val selected = activeMode == modeOption
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) liuli.brand else liuli.hoverOverlay)
                        .clickable { activeMode = modeOption }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) liuli.onBrand else liuli.onGlass,
                    )
                }
            }
        }
        if (errorText != null) {
            Text(
                text = errorText!!,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (mediaItems.isEmpty() && !isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when (activeMode) {
                        DesktopRoomMediaWallMode.STICKERS -> "当前会话暂无历史表情记录"
                        DesktopRoomMediaWallMode.PHOTOS,
                        DesktopRoomMediaWallMode.ALL -> "当前会话暂无历史图片记录"
                    },
                    fontSize = 13.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        } else {
            val mediaGridState = rememberLazyGridState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
            ) {
                LazyVerticalGrid(
                    state = mediaGridState,
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                itemsIndexed(
                    items = mediaItems,
                    key = { idx, item -> "${item.message.id}-${item.file.fid ?: item.file.url}-${item.file.order ?: 0}-$idx" },
                ) { _, item ->
                    val msg = item.message
                    val file = item.file
                    val cacheKey = MediaCacheKey.forMessageFile(msg.roomId, msg.id, file)
                    val isSticker = MessageVisualClassifier.isEffectiveSticker(file, cacheKey)
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(liuli.surfaceCardSubtle)
                            .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp))
                            .clickable {
                                val filtered = mediaItems.filter {
                                    MessageVisualClassifier.isEffectiveSticker(
                                        it.file,
                                        MediaCacheKey.forMessageFile(it.message.roomId, it.message.id, it.file),
                                    ) == isSticker
                                }
                                val targetIdx = filtered.indexOfFirst {
                                    it.message.id == msg.id &&
                                        it.file.fid == file.fid &&
                                        it.file.url == file.url &&
                                        it.file.order == file.order
                                }.coerceAtLeast(0)
                                val urls = (if (filtered.isNotEmpty()) filtered else listOf(item)).map { it.file.url }
                                onOpenImageViewer(urls, targetIdx)
                            },
                    ) {
                        CachedMediaImage(
                            cacheKey = cacheKey,
                            roomId = msg.roomId,
                            messageId = msg.id,
                            category = MediaCacheKey.categoryForFile(file),
                            url = file.url,
                            suggestedName = file.name,
                            mimeType = file.type,
                            preferThumbnail = !isSticker && QqImageUrlPolicy.shouldUseThumbnail(
                                url = file.url,
                                category = MediaCacheKey.categoryForFile(file),
                                mimeType = file.type,
                                fileName = file.name,
                                loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current,
                                width = file.width,
                                height = file.height,
                            ),
                            contentDescription = file.name ?: if (isSticker) "表情" else "图片",
                            contentScale = if (isSticker) ContentScale.Fit else ContentScale.Crop,
                            animated = false,
                            maxDimensionPx = 320,
                            spinnerSize = 24.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (isSticker) Modifier.padding(6.dp) else Modifier),
                        )
                    }
                }
                if (hasMore) {
                    item(span = { GridItemSpan(columns) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            TextButton(
                                text = if (isLoading) "加载中…" else "加载更多",
                                enabled = !isLoading,
                                onClick = {
                                    scope.launch { loadPage(offset = fetchedMessages.size, reset = false) }
                                },
                            )
                        }
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(gridState = mediaGridState)
            }
        }
    }
}

@Composable
fun DesktopSenderMessagesDialog(
    roomId: Long,
    senderId: Long,
    senderName: String,
    store: AppStore,
    onLocateMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val messages = remember(roomId, senderId) { mutableStateListOf<Message>() }
    var isLoading by remember(roomId, senderId) { mutableStateOf(false) }
    var hasMore by remember(roomId, senderId) { mutableStateOf(true) }
    var errorText by remember(roomId, senderId) { mutableStateOf<String?>(null) }

    suspend fun loadPage(offset: Int, reset: Boolean) {
        if (isLoading) return
        isLoading = true
        errorText = null
        val res = store.fetchRoomMessagesBySender(roomId, senderId, offset)
        isLoading = false
        res.onSuccess { fetched ->
            if (reset) messages.clear()
            val existing = messages.mapTo(HashSet()) { it.id }
            messages.addAll(fetched.filterNot { it.id in existing })
            hasMore = fetched.size >= 20
        }.onFailure { err ->
            errorText = err.message ?: "查询发言记录失败"
        }
    }

    LaunchedEffect(roomId, senderId) {
        loadPage(offset = 0, reset = true)
    }

    DesktopModalDialog(
        title = "${senderName.ifBlank { senderId.toString() }} 的发言记录",
        subtitle = "点击消息可定位到聊天上下文",
        onDismiss = onDismiss,
        width = 500.dp,
        maxHeight = 580.dp,
        footer = {
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        },
    ) {
        if (errorText != null) {
            Text(
                text = errorText!!,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (messages.isEmpty() && !isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "暂无该成员的历史发言记录",
                    fontSize = 13.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        } else {
            val senderListState = rememberLazyListState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
            ) {
                LazyColumn(
                    state = senderListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                items(messages, key = { it.id }) { msg ->
                    val textOptions = LocalChatTextDisplayOptions.current
                    val preview = MessageTextPostProcessor.processPlainPreviewText(
                        MessageFormatter.toPlainPreviewText(msg.content, msg.code, isMarkdown = msg.isMarkdown),
                        textOptions,
                    )
                        .trim()
                        .ifBlank {
                            when {
                                msg.files.any { it.isImage } -> MessageFormatter.formatImageFilesPreview(
                                    msg.files.filter { it.isImage },
                                )
                                msg.files.any { it.isAudio } -> "[语音]"
                                msg.files.isNotEmpty() -> "[文件]"
                                else -> "[消息]"
                            }
                        }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(liuli.surfaceCardSubtle)
                            .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp))
                            .clickable {
                                onLocateMessage(msg.id)
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        val showSeconds = LocalShowMessageSeconds.current
                        val formattedTime = MessageFormatter.formatMessageTimestamp(msg, showSeconds)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = msg.date.ifBlank { formattedTime },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = liuli.brand,
                            )
                            Text(
                                text = formattedTime,
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = preview,
                            fontSize = 13.sp,
                            color = liuli.onGlass,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (hasMore) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            TextButton(
                                text = if (isLoading) "加载中…" else "加载更早发言",
                                enabled = !isLoading,
                                onClick = {
                                    scope.launch { loadPage(offset = messages.size, reset = false) }
                                },
                            )
                        }
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(listState = senderListState)
            }
        }
    }
}

@Composable
fun DesktopCardSourceDialog(
    rawCode: String,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val pretty = remember(rawCode) { MessageFormatter.formatCardSourcePretty(rawCode) }
    DesktopModalDialog(
        title = "卡片源码",
        subtitle = "JSON / XML 原始内容",
        onDismiss = onDismiss,
        width = 560.dp,
        maxHeight = 600.dp,
        footer = {
            TextButton(
                text = "复制源码",
                onClick = { onCopy(pretty) },
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        },
    ) {
        val vScrollState = rememberScrollState()
        val hScrollState = rememberScrollState()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp, max = 440.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(liuli.surfaceCardSubtle)
                .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(vScrollState)
                    .horizontalScroll(hScrollState)
                    .padding(12.dp),
            ) {
                Text(
                    text = pretty,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = liuli.onGlass,
                )
            }
            DesktopVerticalScrollbarOverlay(scrollState = vScrollState, compact = true)
            DesktopHorizontalScrollbarOverlay(scrollState = hScrollState, compact = true)
        }
    }
}

@Composable
fun DesktopSaveToStickerPackDialog(
    packs: List<LocalStickerPack>,
    resolveStickerFile: (String, String) -> File?,
    initialPrepend: Boolean = true,
    onSaveToPack: (packId: String, prepend: Boolean) -> Unit,
    onCreateAndSave: (packName: String, prepend: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var prependToHead by remember { mutableStateOf(initialPrepend) }
    var showCreateNewPack by remember(packs.isEmpty()) { mutableStateOf(packs.isEmpty()) }
    var newPackNameInput by remember { mutableStateOf("") }

    DesktopModalDialog(
        title = "存到表情库",
        subtitle = "选择要保存到的本地表情包合集",
        onDismiss = onDismiss,
        width = 420.dp,
        maxHeight = 560.dp,
        footer = {
            if (showCreateNewPack) {
                if (packs.isNotEmpty()) {
                    TextButton(text = "返回选择", onClick = { showCreateNewPack = false })
                    Spacer(modifier = Modifier.width(8.dp))
                }
                TextButton(text = "取消", onClick = onDismiss)
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "新建并保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { onCreateAndSave(newPackNameInput.trim().ifEmpty { "默认收藏" }, prependToHead) },
                )
            } else {
                TextButton(text = "新建表情包", onClick = { showCreateNewPack = true })
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(text = "取消", onClick = onDismiss)
            }
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(liuli.surfaceCardSubtle)
                .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp))
                .clickable { prependToHead = !prependToHead }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "存到头部",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlass,
                )
                Text(
                    text = "开启后新加的表情会排在合集最前面",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
            }
            Text(
                text = if (prependToHead) "已开启" else "已关闭",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (prependToHead) liuli.brand else liuli.onGlassSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (prependToHead) liuli.brand.copy(alpha = 0.14f) else liuli.hoverOverlay)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (showCreateNewPack) {
            DesktopCompactTextField(
                value = newPackNameInput,
                onValueChange = { newPackNameInput = it },
                placeholder = "新表情包名称（默认：默认收藏）",
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            val packListState = rememberLazyListState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
            ) {
                LazyColumn(
                    state = packListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                items(packs, key = { it.id }) { pack ->
                    val coverFile = pack.stickers.firstOrNull()?.let { first ->
                        resolveStickerFile(pack.id, first.fileName)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(liuli.surfaceCardSubtle)
                            .border(0.5.dp, liuli.hairline, RoundedCornerShape(10.dp))
                            .clickable { onSaveToPack(pack.id, prependToHead) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(liuli.hoverOverlay),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (coverFile != null && coverFile.exists()) {
                                CachedMediaImage(
                                    cacheKey = "pack_cover_${pack.id}_${coverFile.name}",
                                    roomId = 0L,
                                    messageId = "",
                                    category = MediaCacheCategory.STICKERS,
                                    url = "file://${coverFile.absolutePath}",
                                    contentScale = ContentScale.Fit,
                                    animated = false,
                                    maxDimensionPx = 96,
                                    showLoadingSpinner = false,
                                    modifier = Modifier.fillMaxSize().padding(3.dp),
                                )
                            } else {
                                Text(
                                    text = pack.name.take(1).ifBlank { "包" },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = liuli.brand,
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pack.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = liuli.onGlass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${pack.stickers.size} 张表情",
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(listState = packListState)
            }
        }
    }
}
