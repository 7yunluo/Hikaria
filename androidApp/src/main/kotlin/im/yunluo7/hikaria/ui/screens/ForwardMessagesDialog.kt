// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import im.yunluo7.hikaria.ui.components.SafeSelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.CompactChatTopBar
import im.yunluo7.hikaria.ui.components.computeMessageGrouping
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.AndroidAudioDecoder
import im.yunluo7.hikaria.ui.media.VoicePlayerController
import im.yunluo7.hikaria.ui.media.saveFileToDownloads
import im.yunluo7.hikaria.ui.media.saveImageUrlToGallery
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalChatColors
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

internal fun buildForwardGalleryItems(
    messages: List<Message>,
    targetMessage: Message,
    tappedFile: MessageFile,
    isSticker: Boolean,
): Pair<List<GalleryImageItem>, Int> {
    val items = mutableListOf<GalleryImageItem>()
    var idx = -1
    for (m in messages) {
        for (f in m.files) {
            if (!f.isImage || f.url.isBlank()) continue
            val isTarget = m.id == targetMessage.id &&
                f.fid == tappedFile.fid &&
                f.url == tappedFile.url &&
                f.order == tappedFile.order
            val effectiveSticker = MessageVisualClassifier.isEffectiveSticker(
                f,
                MediaCacheKey.forMessageFile(m.roomId, m.id, f),
            )
            if (isTarget || effectiveSticker == isSticker) {
                if (isTarget && idx < 0) idx = items.size
                items.add(GalleryImageItem(m, f))
            }
        }
    }
    return when {
        items.isNotEmpty() && idx >= 0 -> items to idx
        tappedFile.url.isNotBlank() -> listOf(GalleryImageItem(targetMessage, tappedFile)) to 0
        else -> emptyList<GalleryImageItem>() to 0
    }
}

@Composable
fun ForwardMessagesDialog(
    initialCard: ForwardCardInfo,
    store: AppStore,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    val parentInsets = WindowInsets.statusBars
        .union(WindowInsets.navigationBars)

    var stack by remember(initialCard) { mutableStateOf(listOf(initialCard)) }
    val currentCard = stack.last()
    var resolvedResId by remember(currentCard) { mutableStateOf(currentCard.resId) }
    var loading by remember(currentCard) { mutableStateOf(true) }
    var errorMsg by remember(currentCard) { mutableStateOf<String?>(null) }
    var messages by remember(currentCard) { mutableStateOf<List<Message>>(emptyList()) }

    var menuAnchor by remember(currentCard) { mutableStateOf<MessageMenuAnchor?>(null) }
    var rawMarkdownMessageIds by remember(currentCard) { mutableStateOf<Set<String>>(emptySet()) }
    var profileTarget by remember { mutableStateOf<UserProfileTarget?>(null) }
    var galleryState by remember { mutableStateOf<Pair<List<GalleryImageItem>, Int>?>(null) }
    var stickerViewerState by remember { mutableStateOf<Pair<List<GalleryImageItem>, Int>?>(null) }
    var activeVideo by remember { mutableStateOf<Triple<Message, MessageFile, String>?>(null) }
    var forwardMessage by remember { mutableStateOf<Message?>(null) }
    var viewingCardSource by remember { mutableStateOf<String?>(null) }
    var pendingSaveToStickerTarget by remember { mutableStateOf<Pair<Message, MessageFile>?>(null) }
    var preferPrependLocalSticker by remember { mutableStateOf(true) }
    var savingImage by remember { mutableStateOf(false) }

    val voicePlayer = remember(context) {
        VoicePlayerController(context.applicationContext).apply {
            initSpeed(store.prefsState.voicePlaybackSpeed)
        }
    }
    DisposableEffect(voicePlayer) {
        onDispose {
            voicePlayer.release()
        }
    }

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

        if (needsFallback) {
            val hasNestedFallback = currentCard.fallbackResId.isNotBlank() &&
                (currentCard.fallbackResId != currentCard.resId || currentCard.fileName != "MultiMsg")
            val hasTopLevelXmlFallback = !hasNestedFallback &&
                currentCard.fileName == "MultiMsg" &&
                currentCard.nestedFileName.isNotBlank() &&
                currentCard.nestedFileName != "MultiMsg"

            if (hasNestedFallback) {
                val fallback = store.fetchForwardMessages(currentCard.fallbackResId, "MultiMsg")
                val fallbackList = fallback.getOrNull()
                if (fallback.isSuccess && !fallbackList.isNullOrEmpty() && !MessageFormatter.isForwardErrorResult(fallbackList)) {
                    resolvedResId = currentCard.fallbackResId
                    loading = false
                    messages = normalizeForwardMessages(fallbackList, currentCard.fallbackResId)
                    return@LaunchedEffect
                }
            } else if (hasTopLevelXmlFallback) {
                val fallback = store.fetchForwardMessages(currentCard.resId, currentCard.nestedFileName)
                val fallbackList = fallback.getOrNull()
                if (fallback.isSuccess && !fallbackList.isNullOrEmpty() && !MessageFormatter.isForwardErrorResult(fallbackList)) {
                    loading = false
                    messages = normalizeForwardMessages(fallbackList, currentCard.resId)
                    return@LaunchedEffect
                }
            }
        }

        loading = false
        primary
            .onSuccess { list -> messages = normalizeForwardMessages(list, currentCard.resId) }
            .onFailure { err -> errorMsg = err.message ?: "无法读取合并转发消息" }
    }

    fun handleBackNavigation() {
        when {
            viewingCardSource != null -> viewingCardSource = null
            pendingSaveToStickerTarget != null -> pendingSaveToStickerTarget = null
            forwardMessage != null -> forwardMessage = null
            profileTarget != null -> profileTarget = null
            activeVideo != null -> activeVideo = null
            stickerViewerState != null -> stickerViewerState = null
            galleryState != null -> galleryState = null
            menuAnchor != null -> menuAnchor = null
            stack.size > 1 -> stack = stack.dropLast(1)
            else -> onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { handleBackNavigation() },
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

        BackHandler(onBack = { handleBackNavigation() })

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

        val selfAccount = store.selfAccount
        val selfUin = selfAccount?.uin ?: 0L
        val selfNick = selfAccount?.nick.orEmpty()
        val showSelfAvatarInChat = store.prefsState.showSelfAvatarInChat
        val antiRecallEnabled = store.prefsState.antiRecallEnabled

        val topInsetPadding = parentInsets.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
        val bottomInsetPadding = parentInsets.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
        val listTopPadding = topInsetPadding + 68.dp
        val listBottomPadding = bottomInsetPadding + 16.dp

        val messagesById = remember(messages) { messages.associateBy { it.id } }
        val listState = rememberLazyListState()
        LaunchedEffect(currentCard) {
            listState.scrollToItem(0)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBg),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg)
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
            ) {
                when {
                    loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = listTopPadding, bottom = listBottomPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "正在拉取转发消息…",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                    errorMsg != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = listTopPadding, bottom = listBottomPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = errorMsg.orEmpty(),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                    messages.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = listTopPadding, bottom = listBottomPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "暂无可显示的转发内容",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                    else -> {
                            val currentMessages = messages
                            val rowMeta = remember(currentMessages, antiRecallEnabled) {
                                List(currentMessages.size) { idx ->
                                    val msg = currentMessages[idx]
                                    val prev = currentMessages.getOrNull(idx - 1)
                                    val next = currentMessages.getOrNull(idx + 1)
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

                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScrollbar(listState),
                                contentPadding = PaddingValues(
                                    top = listTopPadding,
                                    bottom = listBottomPadding,
                                    start = 12.dp,
                                    end = 12.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                items(
                                    count = currentMessages.size,
                                    key = { idx -> currentMessages[idx].id },
                                    contentType = { idx ->
                                        val m = currentMessages[idx]
                                        if (m.system || (m.deleted && !shouldRenderAsRecalledBubble(m, antiRecallEnabled))) {
                                            "system"
                                        } else {
                                            "message"
                                        }
                                    },
                                ) { idx ->
                                    val msg = currentMessages[idx]
                                    val (showDateHeader, dateLabel, grouping) = rowMeta[idx]
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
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

                                        val showIncomingAvatarSlot = !msg.isSelf
                                        MessageRow(
                                            message = msg,
                                            originalReplyMessage = msg.replyTo?.messageId?.takeIf { it.isNotBlank() }?.let { messagesById[it] },
                                            isGroup = true,
                                            canSetMessageReaction = false,
                                            showSenderHeader = !msg.isSelf && !grouping.sameSenderAsPrev,
                                            showSenderAvatar = showIncomingAvatarSlot && !grouping.sameSenderAsNext,
                                            showSenderAvatarSlot = showIncomingAvatarSlot,
                                            grouping = grouping,
                                            senderMember = null,
                                            showSelfAvatar = showSelfAvatarInChat && msg.isSelf,
                                            showSelfAvatarImage = showSelfAvatarInChat && msg.isSelf && !grouping.sameSenderAsNext,
                                            antiRecallEnabled = antiRecallEnabled,
                                            showRawMarkdown = msg.id in rawMarkdownMessageIds,
                                            selfUin = selfUin,
                                            selfNick = selfNick,
                                            isHighlighted = false,
                                            isSearchActive = false,
                                            multiSelectMode = false,
                                            isSelected = false,
                                            canSwipeReply = false,
                                            isListScrolling = { listState.isScrollInProgress },
                                            onSwipeReply = {},
                                            onToggleSelect = {},
                                            isVoicePreparing = voicePlayer.preparingMessageId == msg.id,
                                            isVoicePlaying = !voicePlayer.isPreviewMode && voicePlayer.activeMessageId == msg.id && voicePlayer.isPlaying,
                                            isVoicePaused = !voicePlayer.isPreviewMode && voicePlayer.activeMessageId == msg.id && voicePlayer.isPaused,
                                            voiceProgress = if (!voicePlayer.isPreviewMode && voicePlayer.activeMessageId == msg.id) voicePlayer.progress else 0f,
                                            voicePositionMs = if (!voicePlayer.isPreviewMode && voicePlayer.activeMessageId == msg.id) voicePlayer.currentPositionMs else 0L,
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
                                            onToggleVoice = { voiceFile ->
                                                val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
                                                    rawUrl = voiceFile.url,
                                                    serverBaseUrl = store.currentBridgeBaseUrl,
                                                    mimeType = voiceFile.type,
                                                )
                                                val resolvedFile = if (resolvedUrl != voiceFile.url) voiceFile.copy(url = resolvedUrl) else voiceFile
                                                val voiceCacheKey = MediaCacheKey.forMessageFile(msg.roomId, msg.id, resolvedFile)
                                                val legacyCacheKey = if (resolvedFile !== voiceFile) {
                                                    MediaCacheKey.forMessageFile(msg.roomId, msg.id, voiceFile)
                                                } else {
                                                    voiceCacheKey
                                                }
                                                val voiceCached = store.mediaCache?.let { cache ->
                                                    cache.isCached(voiceCacheKey) || cache.isCached(legacyCacheKey)
                                                } == true
                                                if (resolvedUrl.isBlank() && !voiceCached) {
                                                    Toast.makeText(context, "语音链接不可用", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    voicePlayer.togglePlay(
                                                        roomId = msg.roomId,
                                                        message = msg,
                                                        file = resolvedFile,
                                                        mediaCache = store.mediaCache,
                                                        scope = scope,
                                                        onMarkedPlayed = { id -> store.markVoicePlayed(id) },
                                                    ) { err ->
                                                        Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            onSeekVoice = { voiceFile, fraction ->
                                                val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
                                                    rawUrl = voiceFile.url,
                                                    serverBaseUrl = store.currentBridgeBaseUrl,
                                                    mimeType = voiceFile.type,
                                                )
                                                val resolvedFile = if (resolvedUrl != voiceFile.url) voiceFile.copy(url = resolvedUrl) else voiceFile
                                                voicePlayer.seekTo(
                                                    roomId = msg.roomId,
                                                    message = msg,
                                                    file = resolvedFile,
                                                    fraction = fraction,
                                                    mediaCache = store.mediaCache,
                                                    scope = scope,
                                                    onMarkedPlayed = { id -> store.markVoicePlayed(id) },
                                                ) { err ->
                                                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            onPrefetchVoice = { voiceFile ->
                                                val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
                                                    rawUrl = voiceFile.url,
                                                    serverBaseUrl = store.currentBridgeBaseUrl,
                                                    mimeType = voiceFile.type,
                                                )
                                                if (resolvedUrl.isBlank() || resolvedUrl.equals("decoding", ignoreCase = true)) {
                                                    return@MessageRow
                                                }
                                                val resolvedFile = if (resolvedUrl != voiceFile.url) voiceFile.copy(url = resolvedUrl) else voiceFile
                                                val cacheKey = MediaCacheKey.forMessageFile(msg.roomId, msg.id, resolvedFile)
                                                val existing = VoiceMetadataCache.get(cacheKey, resolvedUrl)
                                                if (existing != null && existing.waveform.isNotEmpty() && existing.durationMs > 0L) {
                                                    return@MessageRow
                                                }
                                                val resolvedSize = resolvedFile.size
                                                val sizeLimitOk = resolvedSize == null || resolvedSize <= 3L * 1024L * 1024L
                                                if (!sizeLimitOk) return@MessageRow
                                                scope.launch(Dispatchers.IO) {
                                                    val localFile = store.ensureVoiceFileCached(msg.roomId, msg.id, resolvedFile)
                                                    if (localFile != null && localFile.exists()) {
                                                        AndroidAudioDecoder.analyzeFile(cacheKey, resolvedUrl, localFile)
                                                    }
                                                }
                                            },
                                            onPreviewImage = { tappedFile, isSticker ->
                                                val targetState = buildForwardGalleryItems(
                                                    messages = messages,
                                                    targetMessage = msg,
                                                    tappedFile = tappedFile,
                                                    isSticker = isSticker,
                                                )
                                                if (targetState.first.isNotEmpty()) {
                                                    if (isSticker) {
                                                        stickerViewerState = targetState
                                                    } else {
                                                        galleryState = targetState
                                                    }
                                                }
                                            },
                                            onOpenFile = { file ->
                                                if (file.isVideo) {
                                                    val isLocalVideo = file.url.startsWith("file://", ignoreCase = true) ||
                                                        file.url.startsWith("content://", ignoreCase = true)
                                                    val videoCacheKey = MediaCacheKey.forMessageFile(msg.roomId, msg.id, file)
                                                    if (isLocalVideo || store.mediaCache?.isCached(videoCacheKey) == true) {
                                                        activeVideo = Triple(msg, file, file.url)
                                                    } else {
                                                        store.resolveFileDownloadUrl(msg.roomId, msg.id, file) { resolvedUrl ->
                                                            activeVideo = Triple(msg, file, resolvedUrl)
                                                        }
                                                    }
                                                } else {
                                                    store.downloadAndOpenFile(msg.roomId, msg.id, file) { localFile, mimeType ->
                                                        val mediaMgr = store.mediaCache
                                                        if (mediaMgr != null) {
                                                            val effectiveMime = mimeType.takeIf {
                                                                it.isNotBlank() && it != "application/octet-stream"
                                                            } ?: file.name?.let(::guessMimeTypeFromName).orEmpty()
                                                            openLocalFileWithIntent(
                                                                context = context,
                                                                contentUri = mediaMgr.getFileProviderUri(localFile),
                                                                mimeType = effectiveMime,
                                                            )
                                                        }
                                                    }
                                                }
                                            },
                                            onOpenForward = { nested ->
                                                menuAnchor = null
                                                val nextCard = MessageFormatter.resolveNestedForwardCard(
                                                    parent = currentCard.copy(resId = resolvedResId),
                                                    nested = nested,
                                                )
                                                stack = stack + nextCard
                                            },
                                            onOpenCardUrl = { url -> openExternalUrl(context, url) },
                                            onViewCardSource = { viewingCardSource = msg.code },
                                            onButtonClick = { btn ->
                                                if (MessageFormatter.isExternalHttpUrl(btn.url)) {
                                                    openExternalUrl(context, btn.url)
                                                }
                                            },
                                            onMarkdownLinkClick = { url ->
                                                if (MessageFormatter.isExternalHttpUrl(url)) {
                                                    openExternalUrl(context, url)
                                                }
                                            },
                                            onAutoRenewImage = {},
                                            onAutoRenewReplyImage = {},
                                            onPokeSender = {},
                                            onOpenUserProfile = { target -> profileTarget = target },
                                            onMentionSender = { _, _ -> },
                                            onJumpToReply = { replyId ->
                                                val targetIdx = messages.indexOfFirst { it.id == replyId }
                                                if (targetIdx >= 0) {
                                                    scope.launch { listState.animateScrollToItem(targetIdx) }
                                                }
                                            },
                                            onToggleReaction = {},
                                            onLongClick = { bounds, pressInRoot ->
                                                if (!msg.system) {
                                                    val canOpenMenu = !msg.deleted ||
                                                        shouldRenderAsRecalledBubble(msg, antiRecallEnabled)
                                                    if (canOpenMenu) {
                                                        menuAnchor = MessageMenuAnchor(msg, bounds, pressInRoot)
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
            }

            val effectiveCurrentCard = remember(currentCard, resolvedResId) {
                currentCard.copy(resId = resolvedResId)
            }
            val currentForwardSummaryState = store.aiForwardSummaryStateFor(effectiveCurrentCard)

            CompactChatTopBar(
                insets = parentInsets,
                backdrop = backdrop,
                edgeFadeBackdrop = null,
                edgeFadeColor = pageBg,
                navigationIcon = {
                    BackButton(
                        onClick = {
                            if (stack.size > 1) stack = stack.dropLast(1) else onDismiss()
                        },
                        backdrop = backdrop,
                    )
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AndroidForwardAiHeaderButton(
                            isBusy = currentForwardSummaryState?.isRunning == true,
                            hasSummary = currentForwardSummaryState?.hasContent == true,
                            backdrop = backdrop,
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
                                text = "关闭",
                                onClick = onDismiss,
                            )
                        }
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentCard.title.ifBlank { "聊天记录" },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = if (stack.size > 1) {
                        "嵌套转发 · 第 ${stack.size} 层 · ${currentCard.footer}"
                    } else {
                        currentCard.footer
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            MessageContextMenu(
                anchor = menuAnchor,
                isGroup = true,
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
                onCopy = { msg, copyText ->
                    val plain = copyText.ifBlank { msg.content }
                    clipboard?.setPrimaryClip(ClipData.newPlainText("message", plain))
                    Toast.makeText(context, "已复制消息文本", Toast.LENGTH_SHORT).show()
                    menuAnchor = null
                },
                isShowingRawMarkdown = { msg -> msg.id in rawMarkdownMessageIds },
                onToggleRawMarkdown = { msg ->
                    rawMarkdownMessageIds = if (msg.id in rawMarkdownMessageIds) {
                        rawMarkdownMessageIds - msg.id
                    } else {
                        rawMarkdownMessageIds + msg.id
                    }
                    menuAnchor = null
                },
                onSaveImage = { targetMsg ->
                    val targetFile = targetMsg.files.firstOrNull { it.isImage && it.url.isNotBlank() }
                    menuAnchor = null
                    if (targetFile != null) {
                        scope.launch {
                            val key = MediaCacheKey.forMessageFile(targetMsg.roomId, targetMsg.id, targetFile)
                            val cached = store.mediaCache?.downloadAndCache(
                                cacheKey = key,
                                roomId = targetMsg.roomId,
                                messageId = targetMsg.id,
                                category = MediaCacheKey.categoryForFile(targetFile),
                                url = targetFile.url,
                                suggestedName = targetFile.name,
                                mimeType = targetFile.type,
                                preferThumbnail = false,
                            )?.getOrNull() ?: withContext(Dispatchers.IO) {
                                store.mediaCache?.getCachedOriginalFile(key, targetFile.url, touchAccess = false)
                            }
                            val res = saveImageUrlToGallery(context, targetFile.url, targetFile.name, cached)
                            Toast.makeText(
                                context,
                                res.getOrElse { it.message ?: "保存图片失败" },
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
                onSaveFileToDownloads = { targetMsg ->
                    menuAnchor = null
                    targetMsg.files.firstOrNull { !it.isImage }?.let { targetFile ->
                        store.downloadAndOpenFile(targetMsg.roomId, targetMsg.id, targetFile) { localFile, mimeType ->
                            scope.launch {
                                val result = saveFileToDownloads(
                                    context = context,
                                    file = localFile,
                                    suggestedName = targetFile.name,
                                    mimeType = mimeType,
                                )
                                Toast.makeText(
                                    context,
                                    result.getOrElse { it.message ?: "保存文件失败" },
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                },
                onSaveToLocalStickers = { targetMsg ->
                    menuAnchor = null
                    val targetFile = targetMsg.files.firstOrNull { it.isImage && it.url.isNotBlank() }
                    if (targetFile != null) {
                        pendingSaveToStickerTarget = targetMsg to targetFile
                    }
                },
                onForward = { msg ->
                    forwardMessage = msg
                    menuAnchor = null
                },
                onMultiSelect = { menuAnchor = null },
                onFilterBySender = { menuAnchor = null },
                onViewCardSource = { msg ->
                    viewingCardSource = msg.code
                    menuAnchor = null
                },
                onSetEssence = null,
                onRecall = { menuAnchor = null },
            )
        }

        galleryState?.let { (items, startIdx) ->
            FullScreenImageViewer(
                items = items,
                initialIndex = startIdx,
                savingImage = savingImage,
                onRefreshMessage = { targetMsg ->
                    if (targetMsg.roomId > 0L) {
                        store.renewMessage(targetMsg.roomId, targetMsg)
                        Toast.makeText(context, "正在刷新图片链接…", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "合并转发图片暂不支持单独刷新", Toast.LENGTH_SHORT).show()
                    }
                },
                onSaveImage = { targetItem ->
                    savingImage = true
                    scope.launch {
                        val key = MediaCacheKey.forMessageFile(targetItem.message.roomId, targetItem.message.id, targetItem.file)
                        val cached = store.mediaCache?.downloadAndCache(
                            cacheKey = key,
                            roomId = targetItem.message.roomId,
                            messageId = targetItem.message.id,
                            category = MediaCacheKey.categoryForFile(targetItem.file),
                            url = targetItem.file.url,
                            suggestedName = targetItem.file.name,
                            mimeType = targetItem.file.type,
                            preferThumbnail = false,
                        )?.getOrNull() ?: withContext(Dispatchers.IO) {
                            store.mediaCache?.getCachedOriginalFile(key, targetItem.file.url, touchAccess = false)
                        }
                        val res = saveImageUrlToGallery(context, targetItem.file.url, targetItem.file.name, cached)
                        savingImage = false
                        Toast.makeText(
                            context,
                            res.getOrElse { it.message ?: "保存图片失败" },
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                onForward = { targetItem ->
                    forwardMessage = buildSingleMediaForwardMessage(targetItem.message, targetItem.file)
                },
                onOpenPhotoWall = null,
                onDismiss = { galleryState = null },
            )
        }

        stickerViewerState?.let { (items, startIdx) ->
            FullScreenStickerViewer(
                items = items,
                initialIndex = startIdx,
                savingImage = savingImage,
                onRefreshMessage = { targetMsg ->
                    if (targetMsg.roomId > 0L) {
                        store.renewMessage(targetMsg.roomId, targetMsg)
                        Toast.makeText(context, "正在刷新表情链接…", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "合并转发表情暂不支持单独刷新", Toast.LENGTH_SHORT).show()
                    }
                },
                onSaveImage = { targetItem ->
                    savingImage = true
                    scope.launch {
                        val key = MediaCacheKey.forMessageFile(targetItem.message.roomId, targetItem.message.id, targetItem.file)
                        val cached = store.mediaCache?.downloadAndCache(
                            cacheKey = key,
                            roomId = targetItem.message.roomId,
                            messageId = targetItem.message.id,
                            category = MediaCacheKey.categoryForFile(targetItem.file),
                            url = targetItem.file.url,
                            suggestedName = targetItem.file.name,
                            mimeType = targetItem.file.type,
                            preferThumbnail = false,
                        )?.getOrNull() ?: withContext(Dispatchers.IO) {
                            store.mediaCache?.getCachedOriginalFile(key, targetItem.file.url, touchAccess = false)
                        }
                        val res = saveImageUrlToGallery(context, targetItem.file.url, targetItem.file.name, cached)
                        savingImage = false
                        Toast.makeText(
                            context,
                            res.getOrElse { it.message ?: "保存表情失败" },
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                onSaveToLocalStickers = { targetItem ->
                    stickerViewerState = null
                    pendingSaveToStickerTarget = targetItem.message to targetItem.file
                },
                onForward = { targetItem ->
                    forwardMessage = buildSingleMediaForwardMessage(targetItem.message, targetItem.file)
                },
                onOpenRecentStickers = null,
                onDismiss = { stickerViewerState = null },
            )
        }

        activeVideo?.let { (videoMsg, videoFile, videoUrl) ->
            VideoPlayerDialog(
                title = videoFile.name ?: "视频",
                videoUrl = videoUrl,
                roomId = videoMsg.roomId,
                messageId = videoMsg.id,
                file = videoFile,
                mediaCache = store.mediaCache,
                onRefreshUrl = {
                    if (videoMsg.roomId != 0L) {
                        store.renewMessage(videoMsg.roomId, videoMsg)
                    }
                },
                onResolveFreshUrl = { failedUrl ->
                    store.refreshRemoteMediaUrl(
                        roomId = videoMsg.roomId,
                        messageId = videoMsg.id,
                        file = videoFile,
                        previousUrl = failedUrl,
                        persistToMessage = false,
                    )
                },
                onForward = { forwardMessage = buildVideoForwardMessage(videoMsg, videoFile, videoUrl) },
                onDismiss = { activeVideo = null },
            )
        }

        forwardMessage?.let { msg ->
            ForwardTargetDialog(
                message = msg,
                currentRoomId = msg.roomId,
                rooms = store.rooms,
                contacts = store.contacts,
                onConfirmTargets = { targets ->
                    store.forwardMessageToRooms(msg, targets)
                    forwardMessage = null
                },
                onDismiss = { forwardMessage = null },
            )
        }

        LaunchedEffect(pendingSaveToStickerTarget != null) {
            if (pendingSaveToStickerTarget != null) {
                store.refreshLocalStickers()
            }
        }

        pendingSaveToStickerTarget?.let { (targetMsg, targetFile) ->
            SaveToLocalStickerPackDialog(
                packs = store.localStickerIndex.packs,
                resolveLocalStickerFile = { packId, fileName ->
                    store.resolveLocalStickerFile(packId, fileName)
                },
                initialPrepend = preferPrependLocalSticker,
                onSelectPack = { packId, prepend ->
                    preferPrependLocalSticker = prepend
                    pendingSaveToStickerTarget = null
                    scope.launch {
                        val cached = withContext(Dispatchers.IO) {
                            store.mediaCache?.getCachedFile(
                                MediaCacheKey.forMessageFile(targetMsg.roomId, targetMsg.id, targetFile),
                                touchAccess = false,
                            )
                        }
                        store.saveRemoteImageToLocalStickers(
                            url = targetFile.url,
                            fileNameHint = targetFile.name,
                            cachedFile = cached,
                            targetPackId = packId,
                            prepend = prepend,
                        )
                    }
                },
                onCreatePackAndSave = { packName, prepend ->
                    preferPrependLocalSticker = prepend
                    pendingSaveToStickerTarget = null
                    scope.launch {
                        val cached = withContext(Dispatchers.IO) {
                            store.mediaCache?.getCachedFile(
                                MediaCacheKey.forMessageFile(targetMsg.roomId, targetMsg.id, targetFile),
                                touchAccess = false,
                            )
                        }
                        store.saveRemoteImageToLocalStickers(
                            url = targetFile.url,
                            fileNameHint = targetFile.name,
                            cachedFile = cached,
                            newPackName = packName,
                            prepend = prepend,
                        )
                    }
                },
                onDismiss = { pendingSaveToStickerTarget = null },
            )
        }

        viewingCardSource?.let { rawCode ->
            val prettySource = remember(rawCode) { MessageFormatter.formatCardSourcePretty(rawCode) }
            CenteredDialog(
                show = true,
                title = "卡片原始源码",
                summary = "长按文本可选择复制片段，或点击下方一键复制完整内容",
                onDismissRequest = { viewingCardSource = null },
                footer = {
                    TextButton(
                        text = "复制全部",
                        onClick = {
                            clipboard?.setPrimaryClip(ClipData.newPlainText("card_source", prettySource))
                            Toast.makeText(context, "已复制卡片源码", Toast.LENGTH_SHORT).show()
                        },
                    )
                    TextButton(
                        text = "关闭",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = { viewingCardSource = null },
                    )
                },
            ) {
                val cardSourceScrollState = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 100.dp, max = 380.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                        .verticalScrollbar(cardSourceScrollState, compact = true)
                        .verticalScroll(cardSourceScrollState)
                        .padding(10.dp),
                ) {
                    SafeSelectionContainer {
                        Text(
                            text = prettySource,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        profileTarget?.let { target ->
            UserProfileDialog(
                target = target,
                store = store,
                onDismiss = { profileTarget = null },
                onStartPrivateChat = { uid, displayName ->
                    profileTarget = null
                    onDismiss()
                    store.openPrivateChat(uid, displayName)
                },
            )
        }
    }
}
