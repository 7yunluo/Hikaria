// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.ui.chat.DesktopMessageMenuAnchor
import im.yunluo7.hikaria.ui.chat.DesktopMessageRow
import im.yunluo7.hikaria.ui.chat.DesktopMessageContextMenu
import im.yunluo7.hikaria.ui.chat.DesktopVideoViewerTarget
import im.yunluo7.hikaria.ui.chat.MessageDayLabelFormatter
import im.yunluo7.hikaria.ui.chat.resolveCachedMessageFile
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.media.detectImageExtension
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceBytes
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import java.io.File

internal fun normalizeForwardMessages(
    messages: List<Message>,
    resId: String,
): List<Message> {
    if (messages.isEmpty()) return emptyList()
    val seenIds = HashSet<String>(messages.size)
    return messages.mapIndexed { idx, msg ->
        if (msg.id.isNotBlank() && seenIds.add(msg.id)) {
            msg
        } else {
            var candidate = "fwd_${resId}_${idx}_${msg.time}_${msg.senderId}"
            while (!seenIds.add(candidate)) {
                candidate = "${candidate}_$idx"
            }
            msg.copy(id = candidate)
        }
    }
}

internal fun buildForwardGalleryUrls(
    messages: List<Message>,
    targetMessage: Message,
    tappedFile: MessageFile,
): Pair<List<String>, Int> {
    val urls = mutableListOf<String>()
    var targetIdx = -1
    for (m in messages) {
        for (f in m.files) {
            if (!f.isImage || f.url.isBlank()) continue
            val isTarget = m.id == targetMessage.id &&
                f.fid == tappedFile.fid &&
                f.url == tappedFile.url &&
                f.order == tappedFile.order
            if (isTarget && targetIdx < 0) {
                targetIdx = urls.size
            }
            urls.add(f.url)
        }
    }
    return when {
        urls.isNotEmpty() && targetIdx >= 0 -> urls to targetIdx
        tappedFile.url.isNotBlank() -> listOf(tappedFile.url) to 0
        else -> emptyList<String>() to 0
    }
}

@Composable
fun ForwardMessagesDialog(
    initialCard: ForwardCardInfo,
    store: AppStore,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onDismiss: () -> Unit,
    onOpenVideoViewer: (DesktopVideoViewerTarget) -> Unit = {},
    onOpenForwardTargets: (List<Message>) -> Unit = {},
) {
    val liuli = LocalLiuliPalette.current
    val mediaCache = LocalMediaCache.current
    val scope = rememberCoroutineScope()

    var stack by remember(initialCard) { mutableStateOf(listOf(initialCard)) }
    val currentCard = stack.last()

    var resolvedResId by remember(currentCard) { mutableStateOf(currentCard.resId) }
    var loading by remember(currentCard) { mutableStateOf(true) }
    var errorMsg by remember(currentCard) { mutableStateOf<String?>(null) }
    var messages by remember(currentCard) { mutableStateOf<List<Message>>(emptyList()) }
    var menuAnchor by remember(currentCard) { mutableStateOf<DesktopMessageMenuAnchor?>(null) }
    var rawMarkdownMessageIds by remember(currentCard) { mutableStateOf<Set<String>>(emptySet()) }
    var viewingCardSource by remember { mutableStateOf<String?>(null) }
    var pendingSaveStickerTarget by remember { mutableStateOf<Triple<String, String?, File?>?>(null) }
    var preferPrependOnSave by remember { mutableStateOf(true) }

    LaunchedEffect(currentCard) {
        loading = true
        errorMsg = null
        messages = emptyList()
        resolvedResId = currentCard.resId
        menuAnchor = null

        val primary = store.fetchForwardMessages(currentCard.resId, currentCard.fileName)
        val primaryList = primary.getOrNull()
        val needsFallback = primary.isFailure ||
            primaryList.isNullOrEmpty() ||
            MessageFormatter.isForwardErrorResult(primaryList)

        if (!needsFallback) {
            loading = false
            messages = normalizeForwardMessages(primaryList.orEmpty(), currentCard.resId)
        } else {
            val hasNestedFallback = currentCard.fallbackResId.isNotBlank() &&
                (currentCard.fallbackResId != currentCard.resId || currentCard.fileName != "MultiMsg")
            val hasTopXmlFallback = !hasNestedFallback &&
                currentCard.fileName == "MultiMsg" &&
                currentCard.nestedFileName.isNotBlank() &&
                currentCard.nestedFileName != "MultiMsg"

            when {
                hasNestedFallback -> {
                    val fb = store.fetchForwardMessages(currentCard.fallbackResId, "MultiMsg")
                    val fbList = fb.getOrNull()
                    loading = false
                    if (fb.isSuccess && !fbList.isNullOrEmpty() && !MessageFormatter.isForwardErrorResult(fbList)) {
                        resolvedResId = currentCard.fallbackResId
                        messages = normalizeForwardMessages(fbList, currentCard.fallbackResId)
                    } else {
                        errorMsg = fb.exceptionOrNull()?.message ?: "合并转发消息加载失败"
                    }
                }
                hasTopXmlFallback -> {
                    val fb = store.fetchForwardMessages(currentCard.resId, currentCard.nestedFileName)
                    val fbList = fb.getOrNull()
                    loading = false
                    if (fb.isSuccess && !fbList.isNullOrEmpty() && !MessageFormatter.isForwardErrorResult(fbList)) {
                        messages = normalizeForwardMessages(fbList, currentCard.resId)
                    } else {
                        errorMsg = fb.exceptionOrNull()?.message ?: "合并转发消息加载失败"
                    }
                }
                else -> {
                    loading = false
                    errorMsg = primary.exceptionOrNull()?.message ?: "合并转发消息为空或已过期"
                }
            }
        }
    }

    val messagesById = remember(messages) { messages.associateBy { it.id } }
    val listState = rememberLazyListState()

    LaunchedEffect(currentCard) {
        listState.scrollToItem(0)
    }

    val effectiveCurrentCard = remember(currentCard, resolvedResId) {
        currentCard.copy(resId = resolvedResId)
    }
    val currentForwardSummaryState = store.aiForwardSummaryStateFor(effectiveCurrentCard)

    DesktopModalDialog(
        title = currentCard.title.ifBlank { "聊天记录" },
        subtitle = if (stack.size > 1) "嵌套第 ${stack.size} 层 · ${currentCard.footer}" else currentCard.footer,
        onDismiss = {
            when {
                menuAnchor != null -> menuAnchor = null
                stack.size > 1 -> stack = stack.dropLast(1)
                else -> onDismiss()
            }
        },
        width = 680.dp,
        maxHeight = 760.dp,
        headerActions = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DesktopForwardAiHeaderButton(
                    isBusy = currentForwardSummaryState?.isRunning == true,
                    hasSummary = currentForwardSummaryState?.hasContent == true,
                    onClick = {
                        menuAnchor = null
                        store.openAiForwardSummaryDialog(
                            card = effectiveCurrentCard,
                            sourceRoomId = store.selectedRoomId ?: 0L,
                            autoStart = true,
                        )
                    },
                )
                if (stack.size > 1) {
                    TextButton(
                        text = "返回上一层",
                        onClick = {
                            menuAnchor = null
                            stack = stack.dropLast(1)
                        },
                    )
                }
            }
        },
        overlay = {
            DesktopMessageContextMenu(
                anchor = menuAnchor,
                isGroup = true,
                antiRecallEnabled = store.prefsState.antiRecallEnabled,
                canSetMessageReaction = false,
                readOnlyMode = true,
                onDismiss = { menuAnchor = null },
                onReact = { _, _ -> menuAnchor = null },
                onReply = { menuAnchor = null },
                onRepeat = { menuAnchor = null },
                onSummarizeForward = { nested ->
                    menuAnchor = null
                    val resolvedNested = MessageFormatter.resolveNestedForwardCard(
                        parent = effectiveCurrentCard,
                        nested = nested,
                    )
                    store.openAiForwardSummaryDialog(
                        card = resolvedNested,
                        sourceRoomId = store.selectedRoomId ?: 0L,
                        autoStart = true,
                    )
                },
                onCopy = { _, text ->
                    menuAnchor = null
                    if (DesktopPlatform.copyTextToClipboard(text)) {
                        store.emitLocalToast("已复制消息文本")
                    }
                },
                onCopySelectedText = { text ->
                    menuAnchor = null
                    if (DesktopPlatform.copyTextToClipboard(text)) {
                        store.emitLocalToast("已复制选中文本")
                    }
                },
                markdownEnabled = store.prefsState.markdownEnabled,
                isShowingRawMarkdown = { msg -> msg.id in rawMarkdownMessageIds },
                onToggleRawMarkdown = { msg ->
                    rawMarkdownMessageIds = if (msg.id in rawMarkdownMessageIds) {
                        rawMarkdownMessageIds - msg.id
                    } else {
                        rawMarkdownMessageIds + msg.id
                    }
                    menuAnchor = null
                },
                onCopyImage = { msg ->
                    menuAnchor = null
                    val firstImg = msg.files.firstOrNull { it.isImage && it.url.isNotBlank() }
                    if (firstImg != null) {
                        val isSticker = msg.files.isNotEmpty() &&
                            msg.files.all { it.isImage && MessageVisualClassifier.isDeclaredSticker(it) }
                        scope.launch {
                            val bytes = withContext(Dispatchers.IO) {
                                if (firstImg.url.startsWith("file://")) {
                                    val path = DesktopPlatform.fileUriToPath(firstImg.url)
                                        ?: firstImg.url.removePrefix("file://")
                                    File(path).takeIf { it.exists() && it.isFile }?.readBytes()
                                } else {
                                    val key = MediaCacheKey.forMessageFile(msg.roomId, msg.id, firstImg)
                                    val cached = mediaCache?.getCachedFile(key, touchAccess = true)
                                    val resolved = cached ?: mediaCache?.downloadAndCache(
                                        cacheKey = key,
                                        roomId = msg.roomId,
                                        messageId = msg.id,
                                        category = if (isSticker) MediaCacheCategory.STICKERS else MediaCacheCategory.PHOTOS,
                                        url = firstImg.url,
                                        suggestedName = firstImg.name,
                                        mimeType = firstImg.type,
                                    )?.getOrNull()
                                    if (resolved != null && resolved.exists()) {
                                        resolved.readBytes()
                                    } else {
                                        null
                                    }
                                }
                            }
                            val copied = bytes != null && withContext(Dispatchers.IO) {
                                DesktopPlatform.copyImageToClipboard(bytes)
                            }
                            if (copied) {
                                store.emitLocalToast(if (isSticker) "已复制表情到剪贴板" else "已复制图片到剪贴板")
                            } else {
                                store.emitLocalToast(if (isSticker) "复制表情失败" else "复制图片失败")
                            }
                        }
                    } else {
                        val faceId = (MessageFormatter.parseStandaloneFaceContent(msg.content) as? StandaloneFaceContent.Faces)
                            ?.faces
                            ?.singleOrNull()
                            ?.id
                        if (faceId != null) {
                            scope.launch {
                                val copied = withContext(Dispatchers.IO) {
                                    val bytes = loadBundledQqFaceBytes(faceId) ?: return@withContext false
                                    DesktopPlatform.copyImageToClipboard(bytes)
                                }
                                if (copied) {
                                    store.emitLocalToast("已复制表情到剪贴板")
                                } else {
                                    store.emitLocalToast("复制表情失败")
                                }
                            }
                        }
                    }
                },
                onSaveImage = { msg ->
                    menuAnchor = null
                    val firstImg = msg.files.firstOrNull { it.isImage && it.url.isNotBlank() } ?: return@DesktopMessageContextMenu
                    scope.launch {
                        val key = MediaCacheKey.forMessageFile(msg.roomId, msg.id, firstImg)
                        val bytes = withContext(Dispatchers.IO) {
                            val file = mediaCache?.downloadAndCache(
                                cacheKey = key,
                                roomId = msg.roomId,
                                messageId = msg.id,
                                category = MediaCacheCategory.PHOTOS,
                                url = firstImg.url,
                                suggestedName = firstImg.name,
                                mimeType = firstImg.type,
                            )?.getOrNull()
                            if (file != null && file.exists()) file.readBytes() else null
                        }
                        if (bytes != null) {
                            val rawName = firstImg.name?.takeIf { it.isNotBlank() }
                            val defaultName = if (rawName != null && rawName.contains('.')) {
                                rawName
                            } else {
                                val ext = detectImageExtension(bytes)
                                "${rawName ?: "hikaria_${System.currentTimeMillis()}"}.$ext"
                            }
                            withContext(Dispatchers.IO) { DesktopPlatform.saveBytesToFile(defaultName, bytes) }
                                .onSuccess { saved -> store.emitLocalToast("已保存至 ${saved.name}") }
                        } else {
                            store.emitLocalToast("下载图片失败")
                        }
                    }
                },
                onSaveToLocalStickers = { msg ->
                    menuAnchor = null
                    val firstImg = msg.files.firstOrNull { it.isImage && it.url.isNotBlank() } ?: return@DesktopMessageContextMenu
                    val key = MediaCacheKey.forMessageFile(msg.roomId, msg.id, firstImg)
                    scope.launch {
                        val cached = withContext(Dispatchers.IO) { mediaCache?.getCachedFile(key, touchAccess = false) }
                        pendingSaveStickerTarget = Triple(firstImg.url, firstImg.name, cached)
                    }
                },
                onOpenFile = { msg, file ->
                    menuAnchor = null
                    store.downloadAndOpenFile(msg.roomId, msg.id, file) { localFile, _ ->
                        if (!DesktopPlatform.openFileWithSystem(localFile)) {
                            DesktopPlatform.openDirectoryInFileManager(localFile)
                        }
                    }
                },
                onSaveFileAs = { msg, file ->
                    menuAnchor = null
                    store.downloadAndOpenFile(msg.roomId, msg.id, file) { localFile, _ ->
                        scope.launch {
                            val defaultName = file.name?.takeIf { it.isNotBlank() } ?: localFile.name
                            withContext(Dispatchers.IO) {
                                DesktopPlatform.saveFileToDestination(defaultName, localFile)
                            }.onSuccess { saved ->
                                store.emitLocalToast("已保存至 ${saved.name}")
                            }.onFailure { err ->
                                val m = err.message.orEmpty()
                                if (!m.contains("取消")) {
                                    store.emitLocalToast("保存文件失败: ${m.ifBlank { "未知错误" }}")
                                }
                            }
                        }
                    }
                },
                onRevealFileInFolder = { msg, file ->
                    menuAnchor = null
                    scope.launch {
                        val cached = withContext(Dispatchers.IO) {
                            resolveCachedMessageFile(mediaCache, msg.roomId, msg.id, file)?.takeIf { it.exists() }
                        }
                        if (cached != null) {
                            withContext(Dispatchers.IO) { DesktopPlatform.openDirectoryInFileManager(cached) }
                        } else {
                            store.emitLocalToast("文件尚未缓存到本地")
                        }
                    }
                },
                onCopyFileName = { file ->
                    menuAnchor = null
                    val fileName = file.name.orEmpty()
                    if (fileName.isNotBlank() && DesktopPlatform.copyTextToClipboard(fileName)) {
                        store.emitLocalToast("已复制文件名")
                    }
                },
                onCopyFileLink = { msg, file ->
                    menuAnchor = null
                    store.resolveFileDownloadUrl(msg.roomId, msg.id, file) { resolvedUrl ->
                        if (DesktopPlatform.copyTextToClipboard(resolvedUrl)) {
                            store.emitLocalToast("已复制文件链接")
                        }
                    }
                },
                isFileCached = { msg, file ->
                    resolveCachedMessageFile(mediaCache, msg.roomId, msg.id, file) != null
                },
                onPlayVideoInternal = { msg ->
                    menuAnchor = null
                    val firstVid = msg.files.firstOrNull { it.isVideo } ?: return@DesktopMessageContextMenu
                    onOpenVideoViewer(DesktopVideoViewerTarget(msg.roomId, msg.id, firstVid))
                },
                onPlayVideoExternal = { msg ->
                    menuAnchor = null
                    val firstVid = msg.files.firstOrNull { it.isVideo } ?: return@DesktopMessageContextMenu
                    scope.launch {
                        store.resolveAndCacheVideoFile(msg.roomId, msg.id, firstVid)
                            .onSuccess { localFile ->
                                if (!DesktopPlatform.openFileWithSystem(localFile)) {
                                    DesktopPlatform.openDirectoryInFileManager(localFile)
                                }
                            }
                            .onFailure { err ->
                                store.emitLocalToast(err.message ?: "无法打开视频")
                            }
                    }
                },
                onSaveVideo = { msg ->
                    menuAnchor = null
                    val firstVid = msg.files.firstOrNull { it.isVideo } ?: return@DesktopMessageContextMenu
                    scope.launch {
                        store.resolveAndCacheVideoFile(msg.roomId, msg.id, firstVid)
                            .onSuccess { localFile ->
                                val rawName = firstVid.name?.takeIf { it.isNotBlank() } ?: localFile.name
                                val defaultName = OutgoingMediaPolicy.ensureVideoFileName(rawName, firstVid.type)
                                withContext(Dispatchers.IO) {
                                    DesktopPlatform.saveFileToDestination(defaultName, localFile)
                                }.onSuccess { saved ->
                                    store.emitLocalToast("已保存至 ${saved.name}")
                                }.onFailure { err ->
                                    val m = err.message.orEmpty()
                                    if (!m.contains("取消")) {
                                        store.emitLocalToast("保存视频失败: ${m.ifBlank { "未知错误" }}")
                                    }
                                }
                            }
                            .onFailure { err ->
                                store.emitLocalToast(err.message ?: "下载视频失败")
                            }
                    }
                },
                onRevealVideoInFolder = { msg ->
                    menuAnchor = null
                    val firstVid = msg.files.firstOrNull { it.isVideo } ?: return@DesktopMessageContextMenu
                    val cached = mediaCache?.getCachedFileForMessageFile(
                        roomId = msg.roomId,
                        messageId = msg.id,
                        file = firstVid,
                        resolvedUrl = firstVid.url,
                        touchAccess = false,
                    )
                    if (cached != null && cached.exists()) {
                        DesktopPlatform.openDirectoryInFileManager(cached)
                    } else {
                        store.emitLocalToast("视频尚未缓存到本地")
                    }
                },
                isVideoCached = { msg ->
                    val firstVid = msg.files.firstOrNull { it.isVideo }
                    if (firstVid == null) {
                        false
                    } else {
                        mediaCache?.getCachedFileForMessageFile(
                            roomId = msg.roomId,
                            messageId = msg.id,
                            file = firstVid,
                            resolvedUrl = firstVid.url,
                            touchAccess = false,
                        )?.exists() == true
                    }
                },
                onForward = { msg ->
                    menuAnchor = null
                    onOpenForwardTargets(listOf(msg))
                },
                onMultiSelect = { menuAnchor = null },
                onFilterBySender = { menuAnchor = null },
                onViewCardSource = { msg ->
                    menuAnchor = null
                    viewingCardSource = msg.code
                },
                onRecall = { menuAnchor = null },
                onRetryPending = { menuAnchor = null },
                onDeletePending = { menuAnchor = null },
            )
        },
    ) {
        when {
            loading -> {
                Box(
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("正在拉取合并转发消息…", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            errorMsg != null -> {
                Box(
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(errorMsg.orEmpty(), fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            messages.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("暂无聊天记录内容", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            else -> {
                val chatShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .height(560.dp)
                        .clip(chatShape)
                        .background(liuli.surfaceCardSubtle)
                        .border(0.5.dp, liuli.hairline, chatShape),
                ) {
                    val currentMessages = messages
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 10.dp),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        items(
                            count = currentMessages.size,
                            key = { idx -> currentMessages[idx].id },
                            contentType = { idx ->
                                val m = currentMessages[idx]
                                when {
                                    m.system -> "fwd_system"
                                    m.files.any { it.isImage } -> "fwd_image"
                                    m.files.any { it.isVideo } -> "fwd_video"
                                    m.files.any { it.isAudio } -> "fwd_audio"
                                    m.files.isNotEmpty() -> "fwd_file"
                                    else -> "fwd_text"
                                }
                            },
                        ) { idx ->
                            val msg = currentMessages[idx]
                            val prev = currentMessages.getOrNull(idx - 1)
                            val next = currentMessages.getOrNull(idx + 1)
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

                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (showDate && dateLabel.isNotBlank()) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = dateLabel,
                                            fontSize = 11.sp,
                                            color = liuli.onGlassSecondary,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(liuli.acrylicBase.copy(alpha = if (liuli.hasWallpaper) 0.62f else 0.85f))
                                                .padding(horizontal = 10.dp, vertical = 3.dp),
                                        )
                                    }
                                }

                                DesktopMessageRow(
                                    store = store,
                                    message = msg,
                                    showRawMarkdown = msg.id in rawMarkdownMessageIds,
                                    originalReplyMessage = msg.replyTo?.messageId?.takeIf { it.isNotBlank() }?.let { messagesById[it] },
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
                                    onJumpToMessage = { targetId ->
                                        val targetIdx = messages.indexOfFirst { it.id == targetId }
                                        if (targetIdx >= 0) {
                                            scope.launch { listState.animateScrollToItem(targetIdx) }
                                        }
                                    },
                                    onOpenImageViewer = onOpenImageViewer,
                                    onOpenForward = { nested ->
                                        menuAnchor = null
                                        stack = stack + MessageFormatter.resolveNestedForwardCard(
                                            parent = currentCard.copy(resId = resolvedResId),
                                            nested = nested,
                                        )
                                    },
                                    onOpenForwardTarget = { targetMsg ->
                                        onOpenForwardTargets(listOf(targetMsg))
                                    },
                                    onOpenUserProfile = onOpenUserProfile,
                                    onOpenContextMenu = { menuAnchor = it },
                                    onDoubleClickReply = {},
                                    onViewCardSource = { targetMsg ->
                                        viewingCardSource = targetMsg.code
                                    },
                                    onHandleActionUrl = { _, url ->
                                        DesktopPlatform.openUrlInBrowser(url)
                                    },
                                    onPreviewMessageImage = { targetMsg, tappedFile, _ ->
                                        val (urls, startIdx) = buildForwardGalleryUrls(messages, targetMsg, tappedFile)
                                        if (urls.isNotEmpty()) {
                                            onOpenImageViewer(urls, startIdx)
                                        }
                                    },
                                    onOpenVideoViewer = onOpenVideoViewer,
                                )
                            }
                        }
                    }
                    DesktopVerticalScrollbarOverlay(listState = listState)
                }
            }
        }
    }

    viewingCardSource?.let { rawCode ->
        DesktopCardSourceDialog(
            rawCode = rawCode,
            onCopy = { text ->
                if (DesktopPlatform.copyTextToClipboard(text)) {
                    store.emitLocalToast("已复制卡片源码")
                }
            },
            onDismiss = { viewingCardSource = null },
        )
    }

    LaunchedEffect(pendingSaveStickerTarget != null) {
        if (pendingSaveStickerTarget != null) {
            store.refreshLocalStickers()
        }
    }

    pendingSaveStickerTarget?.let { (url, fileNameHint, cachedFile) ->
        DesktopSaveToStickerPackDialog(
            packs = store.localStickerIndex.packs,
            resolveStickerFile = store::resolveLocalStickerFile,
            initialPrepend = preferPrependOnSave,
            onSaveToPack = { packId, prepend ->
                preferPrependOnSave = prepend
                store.saveRemoteImageToLocalStickers(
                    url = url,
                    fileNameHint = fileNameHint,
                    cachedFile = cachedFile,
                    targetPackId = packId,
                    prepend = prepend,
                )
                pendingSaveStickerTarget = null
            },
            onCreateAndSave = { packName, prepend ->
                preferPrependOnSave = prepend
                store.saveRemoteImageToLocalStickers(
                    url = url,
                    fileNameHint = fileNameHint,
                    cachedFile = cachedFile,
                    newPackName = packName,
                    prepend = prepend,
                )
                pendingSaveStickerTarget = null
            },
            onDismiss = { pendingSaveStickerTarget = null },
        )
    }
}
