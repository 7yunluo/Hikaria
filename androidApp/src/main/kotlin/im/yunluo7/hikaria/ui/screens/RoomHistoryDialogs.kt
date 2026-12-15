// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.theme.LocalShowMessageSeconds
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class RoomMediaWallMode {
    ALL,
    PHOTOS,
    STICKERS,
}

@Composable
fun RoomMediaGalleryDialog(
    roomId: Long,
    store: AppStore,
    initialMode: RoomMediaWallMode = RoomMediaWallMode.ALL,
    fallbackMessages: List<Message> = emptyList(),
    onPreviewMedia: (items: List<GalleryImageItem>, index: Int, isSticker: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val fetchedMessages = remember { mutableStateListOf<Message>() }
    var activeMode by remember(initialMode) { mutableStateOf(initialMode) }
    var isLoading by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }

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
                            RoomMediaWallMode.ALL -> true
                            RoomMediaWallMode.PHOTOS -> !isSticker
                            RoomMediaWallMode.STICKERS -> isSticker
                        }
                    }
                }
                .map { file -> GalleryImageItem(msg, file) }
        }
    }

    val titleText = when (activeMode) {
        RoomMediaWallMode.PHOTOS -> "会话图片墙"
        RoomMediaWallMode.STICKERS -> "最近表情"
        RoomMediaWallMode.ALL -> "会话图片墙"
    }
    val summaryText = when (activeMode) {
        RoomMediaWallMode.PHOTOS -> "共加载 ${mediaItems.size} 张图片"
        RoomMediaWallMode.STICKERS -> "共加载 ${mediaItems.size} 个表情"
        RoomMediaWallMode.ALL -> "共加载 ${mediaItems.size} 项媒体"
    }
    val columns = if (activeMode == RoomMediaWallMode.STICKERS) 4 else 3

    CenteredDialog(
        show = true,
        title = titleText,
        summary = summaryText,
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                RoomMediaWallMode.ALL to "全部",
                RoomMediaWallMode.PHOTOS to "图片",
                RoomMediaWallMode.STICKERS to "表情",
            ).forEach { (modeOption, label) ->
                val selected = activeMode == modeOption
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) MiuixTheme.colorScheme.primaryContainer
                            else MiuixTheme.colorScheme.surfaceContainerHigh,
                        )
                        .clickable { activeMode = modeOption }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        if (errorText != null) {
            Text(
                text = errorText!!,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (mediaItems.isEmpty() && !isLoading) {
            Text(
                text = when (activeMode) {
                    RoomMediaWallMode.STICKERS -> "当前会话暂无历史表情记录"
                    RoomMediaWallMode.PHOTOS -> "当前会话暂无历史图片记录"
                    RoomMediaWallMode.ALL -> "当前会话暂无历史图片记录"
                },
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        } else {
            val mediaGridState = rememberLazyGridState()
            LazyVerticalGrid(
                state = mediaGridState,
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScrollbar(mediaGridState, compact = true),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(
                    mediaItems,
                    key = { idx, item -> "${item.message.id}-${item.file.fid ?: item.file.url}-${item.file.order ?: 0}-$idx" },
                ) { _, item ->
                    val msg = item.message
                    val file = item.file
                    val isSticker = MessageVisualClassifier.isEffectiveSticker(
                        file,
                        MediaCacheKey.forMessageFile(msg.roomId, msg.id, file),
                    )
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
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
                                onPreviewMedia(filtered.ifEmpty { listOf(item) }, targetIdx, isSticker)
                            },
                    ) {
                        var thumbLoading by remember(msg.id, file.url) { mutableStateOf(false) }
                        val loadOriginalByDefault = LocalLoadOriginalImagesByDefault.current
                        val preferThumb = !isSticker && QqImageUrlPolicy.shouldUseThumbnail(
                            url = file.url,
                            category = MediaCacheKey.categoryForFile(file),
                            mimeType = file.type,
                            fileName = file.name,
                            loadOriginalByDefault = loadOriginalByDefault,
                            width = file.width,
                            height = file.height,
                        )
                        AsyncImage(
                            model = CachedMediaImage(
                                cacheKey = MediaCacheKey.forMessageFile(roomId, msg.id, file),
                                roomId = roomId,
                                messageId = msg.id,
                                category = MediaCacheKey.categoryForFile(file),
                                url = file.url,
                                fileName = file.name,
                                mimeType = file.type,
                                preferThumbnail = preferThumb,
                            ),
                            contentDescription = file.name ?: if (isSticker) "表情" else "图片",
                            contentScale = if (isSticker) ContentScale.Fit else ContentScale.Crop,
                            onLoading = { thumbLoading = true },
                            onSuccess = { thumbLoading = false },
                            onError = { thumbLoading = false },
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (isSticker) Modifier.padding(6.dp) else Modifier),
                        )
                        if (thumbLoading) {
                            MediaLoadingSpinner(size = 28.dp, strokeWidth = 2.dp)
                        }
                    }
                }
                if (hasMore) {
                    item(span = { GridItemSpan(columns) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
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
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        }
    }
}

@Composable
fun SenderMessagesDialog(
    roomId: Long,
    senderId: Long,
    senderName: String,
    store: AppStore,
    onLocateMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val messages = remember { mutableStateListOf<Message>() }
    var isLoading by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }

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

    CenteredDialog(
        show = true,
        title = "${senderName.ifBlank { senderId.toString() }} 的发言记录",
        summary = "点击消息可定位到聊天上下文",
        onDismissRequest = onDismiss,
    ) {
        if (errorText != null) {
            Text(
                text = errorText!!,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (messages.isEmpty() && !isLoading) {
            Text(
                text = "暂无该成员的历史发言记录",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        } else {
            val textOptions = LocalChatTextDisplayOptions.current
            val senderListState = rememberLazyListState()
            LazyColumn(
                state = senderListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScrollbar(senderListState, compact = true),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    val preview = MessageTextPostProcessor.processPlainPreviewText(
                        MessageFormatter.toPlainPreviewText(msg.content, msg.code, isMarkdown = msg.isMarkdown),
                        textOptions,
                    ).trim().ifBlank {
                        when {
                            msg.files.any { it.isImage } -> "[图片]"
                            msg.files.any { it.isAudio } -> "[语音]"
                            msg.files.isNotEmpty() -> "[文件]"
                            else -> "[消息]"
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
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
                                color = MiuixTheme.colorScheme.primary,
                            )
                            Text(
                                text = formattedTime,
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = preview,
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface,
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
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        }
    }
}
