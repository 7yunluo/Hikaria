// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import im.yunluo7.hikaria.ui.components.SafeSelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.SenderMessagesHistory
import im.yunluo7.hikaria.data.SenderMessagesPageState
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.ChatWallpaperBackground
import im.yunluo7.hikaria.ui.components.CompactChatTopBar
import im.yunluo7.hikaria.ui.components.LocalChatWallpaperStyle
import im.yunluo7.hikaria.ui.components.computeMessageGrouping
import im.yunluo7.hikaria.ui.components.glassPillSurface
import im.yunluo7.hikaria.ui.components.rememberChatWallpaperStyle
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.AndroidAudioDecoder
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.VoicePlayerController
import im.yunluo7.hikaria.ui.media.saveFileToDownloads
import im.yunluo7.hikaria.ui.media.saveImageUrlToGallery
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalCacheRevisionProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SenderMessagesSubScreen(
    room: Room,
    senderId: Long,
    senderName: String,
    store: AppStore,
    insets: WindowInsets,
    effectiveWallpaper: ChatWallpaper,
    roomMessagesById: Map<String, Message>,
    groupMembersById: Map<Long, GroupMember>,
    onLocateMessage: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }

    val pageBg = MiuixTheme.colorScheme.background
    val blurSupported = LocalBackdropBlurSupported.current
    val wallpaperStyle = rememberChatWallpaperStyle(effectiveWallpaper)
    val backdrop: LayerBackdrop? = if (blurSupported) {
        rememberLayerBackdrop {
            drawRect(pageBg)
            drawContent()
        }
    } else {
        null
    }
    val wallpaperBackdrop: LayerBackdrop? = if (
        blurSupported &&
        (effectiveWallpaper.type == ChatWallpaperType.IMAGE || effectiveWallpaper.type == ChatWallpaperType.GRADIENT)
    ) {
        rememberLayerBackdrop {
            drawRect(pageBg)
            drawContent()
        }
    } else {
        null
    }

    val selfAccount = (store.sessionState as? BridgeSessionState.Connected)?.account ?: store.selfAccount
    val selfUin = selfAccount?.uin ?: 0L
    val selfNick = selfAccount?.nick.orEmpty()
    val isSelfTarget = selfUin > 0L && senderId == selfUin
    val showSelfAvatarInChat by remember(store) { derivedStateOf { store.prefsState.showSelfAvatarInChat } }
    val antiRecallEnabled by remember(store) { derivedStateOf { store.prefsState.antiRecallEnabled } }
    val targetMember = if (room.isGroup) groupMembersById[senderId] else null
    val resolvedSenderName = remember(senderId, senderName, targetMember, selfUin, selfNick) {
        SenderMessagesHistory.resolveDisplayName(
            senderId = senderId,
            senderName = senderName,
            member = targetMember,
            selfUin = selfUin,
            selfNick = selfNick,
        )
    }

    var pageState by remember(room.roomId, senderId) { mutableStateOf(SenderMessagesPageState()) }
    var isLoading by remember(room.roomId, senderId) { mutableStateOf(false) }
    var isInitialLoad by remember(room.roomId, senderId) { mutableStateOf(true) }
    var errorText by remember(room.roomId, senderId) { mutableStateOf<String?>(null) }

    var menuAnchor by remember(room.roomId, senderId) { mutableStateOf<MessageMenuAnchor?>(null) }
    var reactionUsersAnchor by remember(room.roomId, senderId) { mutableStateOf<ReactionUsersMenuAnchor?>(null) }
    var profileTarget by remember { mutableStateOf<UserProfileTarget?>(null) }
    var galleryState by remember { mutableStateOf<Pair<List<GalleryImageItem>, Int>?>(null) }
    var stickerViewerState by remember { mutableStateOf<Pair<List<GalleryImageItem>, Int>?>(null) }
    var activeVideo by remember { mutableStateOf<Triple<Message, MessageFile, String>?>(null) }
    var activeForwardCard by remember { mutableStateOf<ForwardCardInfo?>(null) }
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
        onDispose { voicePlayer.release() }
    }

    val listState = rememberLazyListState()

    suspend fun loadPage(reset: Boolean) {
        if (isLoading) return
        val offset = if (reset) 0 else pageState.fetchedOffset
        isLoading = true
        errorText = null
        val res = store.fetchRoomMessagesBySender(room.roomId, senderId, offset)
        isLoading = false
        isInitialLoad = false
        res.onSuccess { fetched ->
            pageState = SenderMessagesHistory.mergePage(
                current = pageState,
                fetched = fetched,
                reset = reset,
            )
        }.onFailure { err ->
            errorText = err.message ?: "查询发言记录失败"
        }
    }

    LaunchedEffect(room.roomId, senderId) {
        loadPage(reset = true)
    }

    val messages = pageState.messages
    val senderMessagesById = remember(messages) { messages.associateBy { it.id } }

    // Scroll near oldest loaded item -> automatically fetch earlier messages
    LaunchedEffect(room.roomId, senderId, listState) {
        snapshotFlow {
            val total = pageState.messages.size
            val visible = listState.layoutInfo.visibleItemsInfo
            if (total == 0 || visible.isEmpty() || !pageState.hasMore || isLoading || errorText != null) {
                false
            } else {
                val maxVisibleIndex = visible.maxOf { it.index }
                // Index 0 is bottom_anchor; messages occupy 1..total (newest..oldest)
                maxVisibleIndex >= (total - 4).coerceAtLeast(1)
            }
        }
            .distinctUntilChanged()
            .collect { shouldLoadOlder ->
                if (shouldLoadOlder) {
                    loadPage(reset = false)
                }
            }
    }

    fun handleBack() {
        when {
            viewingCardSource != null -> viewingCardSource = null
            pendingSaveToStickerTarget != null -> pendingSaveToStickerTarget = null
            forwardMessage != null -> forwardMessage = null
            activeForwardCard != null -> activeForwardCard = null
            profileTarget != null -> profileTarget = null
            activeVideo != null -> activeVideo = null
            stickerViewerState != null -> stickerViewerState = null
            galleryState != null -> galleryState = null
            reactionUsersAnchor != null -> reactionUsersAnchor = null
            menuAnchor != null -> menuAnchor = null
            else -> onDismiss()
        }
    }

    BackHandler(onBack = { handleBack() })

    val topInsetPadding = insets.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
    val bottomInsetPadding = insets.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
    val listTopPadding = topInsetPadding + 68.dp
    val listBottomPadding = bottomInsetPadding + 16.dp
    val showScrollToBottom by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }

    val subtitleText = remember(isSelfTarget, messages.size, isInitialLoad, isLoading, pageState.hasMore, room.roomName) {
        SenderMessagesHistory.formatSubtitle(
            isSelf = isSelfTarget,
            messageCount = messages.size,
            isInitialLoading = isInitialLoad || (isLoading && messages.isEmpty()),
            hasMore = pageState.hasMore,
            roomName = room.roomName,
        )
    }

    val rowMeta = remember(messages, antiRecallEnabled) {
        val size = messages.size
        val dayKeys = LongArray(size) { i ->
            val m = messages[i]
            if (m.time > 0L) MessageDayLabelFormatter.dayKey(m) else Long.MIN_VALUE
        }
        val fallbackLabels = arrayOfNulls<String>(size)
        fun fallbackLabelAt(i: Int): String {
            return fallbackLabels[i] ?: MessageDayLabelFormatter.formatLabel(messages[i]).also {
                fallbackLabels[i] = it
            }
        }
        List(size) { chronoIdx ->
            val msg = messages[chronoIdx]
            val prev = if (chronoIdx > 0) messages[chronoIdx - 1] else null
            val next = if (chronoIdx + 1 < size) messages[chronoIdx + 1] else null
            val curKey = dayKeys[chronoIdx]
            val showDateHeader = prev == null ||
                (if (dayKeys[chronoIdx - 1] != Long.MIN_VALUE && curKey != Long.MIN_VALUE) {
                    dayKeys[chronoIdx - 1] != curKey
                } else {
                    fallbackLabelAt(chronoIdx - 1) != fallbackLabelAt(chronoIdx)
                })
            val nextShowsDateHeader = next != null &&
                (if (curKey != Long.MIN_VALUE && dayKeys[chronoIdx + 1] != Long.MIN_VALUE) {
                    curKey != dayKeys[chronoIdx + 1]
                } else {
                    fallbackLabelAt(chronoIdx) != fallbackLabelAt(chronoIdx + 1)
                })
            val dateLabel = if (showDateHeader) {
                fallbackLabels[chronoIdx] ?: MessageDayLabelFormatter.formatLabel(msg)
            } else {
                ""
            }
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

    val cacheRevisionProvider = remember(store) { { store.cacheRevision } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg)
            .clickable(enabled = false, onClick = {}),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
        ) {
            ChatWallpaperBackground(
                wallpaper = effectiveWallpaper,
                fallbackColor = pageBg,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (wallpaperBackdrop != null) Modifier.layerBackdrop(wallpaperBackdrop) else Modifier),
            )

            CompositionLocalProvider(
                LocalChatWallpaperStyle provides wallpaperStyle,
                LocalCacheRevisionProvider provides cacheRevisionProvider,
            ) {
                when {
                    isLoading && messages.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = listTopPadding, bottom = listBottomPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                MediaLoadingSpinner(
                                    size = 24.dp,
                                    strokeWidth = 2.5.dp,
                                    showBackdrop = false,
                                    ringColor = MiuixTheme.colorScheme.primary,
                                    trackColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.2f),
                                )
                                Text(
                                    text = "正在加载发言记录…",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                            }
                        }
                    }

                    messages.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = listTopPadding, bottom = listBottomPadding, start = 24.dp, end = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = errorText ?: "暂无该成员的历史发言记录",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                                if (errorText != null) {
                                    TextButton(
                                        text = "重新加载",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        onClick = { scope.launch { loadPage(reset = true) } },
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScrollbar(listState, reverseLayout = true),
                            contentPadding = PaddingValues(
                                top = listTopPadding,
                                bottom = listBottomPadding,
                                start = 12.dp,
                                end = 12.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
                        ) {
                            item(key = "sender_bottom_anchor", contentType = "bottom_anchor") {
                                Spacer(modifier = Modifier.height(0.dp))
                            }

                            items(
                                count = messages.size,
                                key = { r ->
                                    val chronoIdx = messages.lastIndex - r
                                    val msg = messages[chronoIdx]
                                    store.stableMessageKey(msg).ifBlank {
                                        "sender_blank_${chronoIdx}_${msg.time}_${msg.senderId}"
                                    }
                                },
                                contentType = { r ->
                                    val itemMsg = messages[messages.lastIndex - r]
                                    val itemRoomId = itemMsg.roomId.takeIf { it != 0L } ?: room.roomId
                                    classifyMessageRowContentType(
                                        message = itemMsg,
                                        antiRecallEnabled = antiRecallEnabled,
                                        showRawMarkdown = store.isMessageShowingRawMarkdown(itemRoomId, itemMsg.id),
                                    )
                                },
                            ) { r ->
                                val chronoIdx = messages.lastIndex - r
                                val msg = messages[chronoIdx]
                                val (showDateHeader, dateLabel, grouping) = rowMeta[chronoIdx]
                                val effRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                                val replyTarget = msg.replyTo?.messageId?.takeIf { it.isNotBlank() }?.let { rid ->
                                    roomMessagesById[rid] ?: senderMessagesById[rid]
                                }
                                val showIncomingAvatarSlot = (room.isGroup || showSelfAvatarInChat) && !msg.isSelf
                                val memberForRow = if (room.isGroup) {
                                    val memberUid = msg.senderId.takeIf { it > 0L }
                                        ?: if (msg.isSelf) selfUin else senderId
                                    groupMembersById[memberUid]
                                } else {
                                    null
                                }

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

                                    MessageRow(
                                        message = msg,
                                        originalReplyMessage = replyTarget,
                                        isGroup = room.isGroup,
                                        canSetMessageReaction = false,
                                        showSenderHeader = room.isGroup && !msg.isSelf && !grouping.sameSenderAsPrev,
                                        showSenderAvatar = showIncomingAvatarSlot && !grouping.sameSenderAsNext,
                                        showSenderAvatarSlot = showIncomingAvatarSlot,
                                        grouping = grouping,
                                        senderMember = memberForRow,
                                        showSelfAvatar = showSelfAvatarInChat && msg.isSelf,
                                        showSelfAvatarImage = showSelfAvatarInChat && msg.isSelf && !grouping.sameSenderAsNext,
                                        antiRecallEnabled = antiRecallEnabled,
                                        showRawMarkdown = store.isMessageShowingRawMarkdown(effRoomId, msg.id),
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
                                        isVoicePlaying = !voicePlayer.isPreviewMode &&
                                            voicePlayer.activeMessageId == msg.id &&
                                            voicePlayer.isPlaying,
                                        isVoicePaused = !voicePlayer.isPreviewMode &&
                                            voicePlayer.activeMessageId == msg.id &&
                                            voicePlayer.isPaused,
                                        voiceProgress = if (!voicePlayer.isPreviewMode && voicePlayer.activeMessageId == msg.id) {
                                            voicePlayer.progress
                                        } else {
                                            0f
                                        },
                                        voicePositionMs = if (!voicePlayer.isPreviewMode && voicePlayer.activeMessageId == msg.id) {
                                            voicePlayer.currentPositionMs
                                        } else {
                                            0L
                                        },
                                        isVoicePlayed = store.isVoicePlayed(msg.id),
                                        cacheRevision = store.cacheRevision,
                                        fileDownloadProgressFor = { key -> store.fileDownloadProgress[key] },
                                        videoStageProgressFor = { msgId -> store.pendingVideoProgress[msgId] },
                                        onResolveFileUrl = { file, onResolved ->
                                            store.resolveFileDownloadUrl(effRoomId, msg.id, file, onResolved)
                                        },
                                        isFileCached = { file ->
                                            store.mediaCache?.peekCachedFileForMessageFile(effRoomId, msg.id, file) != null
                                        },
                                        onToggleVoice = { voiceFile ->
                                            val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
                                                rawUrl = voiceFile.url,
                                                serverBaseUrl = store.currentBridgeBaseUrl,
                                                mimeType = voiceFile.type,
                                            )
                                            val resolvedFile = if (resolvedUrl != voiceFile.url) {
                                                voiceFile.copy(url = resolvedUrl)
                                            } else {
                                                voiceFile
                                            }
                                            val voiceCacheKey = MediaCacheKey.forMessageFile(effRoomId, msg.id, resolvedFile)
                                            val legacyCacheKey = if (resolvedFile !== voiceFile) {
                                                MediaCacheKey.forMessageFile(effRoomId, msg.id, voiceFile)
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
                                                    roomId = effRoomId,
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
                                            val resolvedFile = if (resolvedUrl != voiceFile.url) {
                                                voiceFile.copy(url = resolvedUrl)
                                            } else {
                                                voiceFile
                                            }
                                            voicePlayer.seekTo(
                                                roomId = effRoomId,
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
                                            val resolvedFile = if (resolvedUrl != voiceFile.url) {
                                                voiceFile.copy(url = resolvedUrl)
                                            } else {
                                                voiceFile
                                            }
                                            val cacheKey = MediaCacheKey.forMessageFile(effRoomId, msg.id, resolvedFile)
                                            val existing = VoiceMetadataCache.get(cacheKey, resolvedUrl)
                                            if (existing != null && existing.waveform.isNotEmpty() && existing.durationMs > 0L) {
                                                return@MessageRow
                                            }
                                            val resolvedSize = resolvedFile.size
                                            if (resolvedSize != null && resolvedSize > 3L * 1024L * 1024L) {
                                                return@MessageRow
                                            }
                                            scope.launch(Dispatchers.IO) {
                                                val localFile = store.ensureVoiceFileCached(effRoomId, msg.id, resolvedFile)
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
                                                val hasHttpUrl = file.url.startsWith("http://", ignoreCase = true) ||
                                                    file.url.startsWith("https://", ignoreCase = true)
                                                val mediaMgr = store.mediaCache
                                                if (isLocalVideo || (hasHttpUrl && mediaMgr?.peekCachedFileForMessageFile(effRoomId, msg.id, file) != null)) {
                                                    activeVideo = Triple(msg, file, file.url)
                                                } else if (mediaMgr != null) {
                                                    scope.launch {
                                                        val cachedOnDisk = withContext(Dispatchers.IO) {
                                                            mediaMgr.getCachedFileForMessageFile(
                                                                roomId = effRoomId,
                                                                messageId = msg.id,
                                                                file = file,
                                                                resolvedUrl = file.url,
                                                                touchAccess = false,
                                                            )
                                                        }
                                                        if (cachedOnDisk != null) {
                                                            activeVideo = Triple(msg, file, file.url)
                                                        } else {
                                                            store.resolveFileDownloadUrl(effRoomId, msg.id, file) { resolvedUrl ->
                                                                activeVideo = Triple(msg, file, resolvedUrl)
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    store.resolveFileDownloadUrl(effRoomId, msg.id, file) { resolvedUrl ->
                                                        activeVideo = Triple(msg, file, resolvedUrl)
                                                    }
                                                }
                                            } else {
                                                store.downloadAndOpenFile(effRoomId, msg.id, file) { localFile, mimeType ->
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
                                        onOpenForward = { card -> activeForwardCard = card },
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
                                        onAutoRenewImage = { store.renewMessage(effRoomId, msg) },
                                        onAutoRenewReplyImage = {
                                            replyTarget?.let { store.renewMessage(effRoomId, it) }
                                        },
                                        onPokeSender = {},
                                        onOpenUserProfile = { target -> profileTarget = target },
                                        onMentionSender = { _, _ -> },
                                        onJumpToReply = { replyId ->
                                            val localIdx = messages.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, replyId) }
                                            if (localIdx >= 0) {
                                                val revIdx = 1 + (messages.lastIndex - localIdx)
                                                scope.launch { listState.animateScrollToItem(revIdx) }
                                            } else if (replyId.isNotBlank()) {
                                                onDismiss()
                                                onLocateMessage(replyId)
                                            }
                                        },
                                        onToggleReaction = {},
                                        onReactionLongClick = { anchor ->
                                            menuAnchor = null
                                            reactionUsersAnchor = anchor
                                        },
                                        onLongClick = { bounds, pressInRoot ->
                                            val canOpenMenu = msg.system || !msg.deleted ||
                                                shouldRenderAsRecalledBubble(msg, antiRecallEnabled)
                                            if (canOpenMenu) {
                                                menuAnchor = MessageMenuAnchor(msg, bounds, pressInRoot)
                                            }
                                        },
                                    )
                                }
                            }

                            item(key = "sender_load_older_footer", contentType = "loader_older") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        isLoading -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                MediaLoadingSpinner(
                                                    size = 16.dp,
                                                    strokeWidth = 2.dp,
                                                    showBackdrop = false,
                                                    ringColor = MiuixTheme.colorScheme.primary,
                                                    trackColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.2f),
                                                )
                                                Text(
                                                    text = "正在加载更早发言…",
                                                    fontSize = 12.sp,
                                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                                )
                                            }
                                        }

                                        errorText != null -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                                                    .clickable { scope.launch { loadPage(reset = false) } }
                                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                            ) {
                                                Text(
                                                    text = "${errorText!!}，点击重试",
                                                    fontSize = 12.sp,
                                                    color = MiuixTheme.colorScheme.error,
                                                )
                                            }
                                        }

                                        pageState.hasMore -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                                                    .clickable { scope.launch { loadPage(reset = false) } }
                                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                            ) {
                                                Text(
                                                    text = "加载更早发言",
                                                    fontSize = 12.sp,
                                                    color = MiuixTheme.colorScheme.primary,
                                                )
                                            }
                                        }

                                        else -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f))
                                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                                            ) {
                                                Text(
                                                    text = "— 已加载全部 ${messages.size} 条发言 —",
                                                    fontSize = 11.sp,
                                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Scroll-to-bottom button (placed outside .layerBackdrop container, matching ChatJumpFab)
        AnimatedVisibility(
            visible = showScrollToBottom && messages.isNotEmpty(),
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom))
                .padding(end = 14.dp, bottom = 18.dp),
        ) {
            val chevronColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.9f)
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .glassPillSurface(
                        shape = CircleShape,
                        backdrop = backdrop,
                    )
                    .clip(CircleShape)
                    .clickable {
                        scope.launch { listState.animateScrollToItem(0) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 16.dp, height = 9.dp)
                        .drawWithCache {
                            val stroke = Stroke(
                                width = 2.2.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            )
                            val path = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width / 2f, size.height)
                                lineTo(size.width, 0f)
                            }
                            onDrawBehind {
                                drawPath(
                                    path = path,
                                    color = chevronColor,
                                    style = stroke,
                                )
                            }
                        },
                )
            }
        }

        CompactChatTopBar(
            insets = insets,
            backdrop = backdrop,
            edgeFadeBackdrop = wallpaperBackdrop,
            edgeFadeColor = wallpaperStyle.topEdgeFadeColor,
            onTitleClick = {
                profileTarget = UserProfileTarget(
                    userId = senderId,
                    nameHint = resolvedSenderName,
                    sourceGroupId = if (room.isGroup) -room.roomId else null,
                    roleHint = targetMember?.role,
                    titleHint = targetMember?.title,
                )
            },
            navigationIcon = {
                BackButton(
                    onClick = onDismiss,
                    backdrop = backdrop,
                )
            },
            actions = {
                IconButton(
                    onClick = {
                        if (!isLoading) {
                            scope.launch {
                                loadPage(reset = true)
                                listState.scrollToItem(0)
                            }
                        }
                    },
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Refresh,
                        contentDescription = "刷新",
                        tint = if (isLoading) {
                            MiuixTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(19.dp),
                    )
                }
            },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ChatAvatar(
                id = senderId,
                name = resolvedSenderName,
                isGroup = false,
                size = 36.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = resolvedSenderName,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitleText,
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        MessageContextMenu(
            anchor = menuAnchor,
            isGroup = room.isGroup,
            canSetMessageReaction = false,
            readOnlyMode = true,
            onDismiss = { menuAnchor = null },
            onReact = { _, _ -> menuAnchor = null },
            onReply = { menuAnchor = null },
            onRepeat = { menuAnchor = null },
            onCopy = { msg, copyText ->
                val plain = copyText.ifBlank { msg.content }
                clipboard?.setPrimaryClip(ClipData.newPlainText("message", plain))
                Toast.makeText(context, "已复制消息文本", Toast.LENGTH_SHORT).show()
                menuAnchor = null
            },
            isShowingRawMarkdown = { msg ->
                store.isMessageShowingRawMarkdown(msg.roomId.takeIf { it != 0L } ?: room.roomId, msg.id)
            },
            onToggleRawMarkdown = { msg ->
                store.toggleMessageRawMarkdown(msg.roomId.takeIf { it != 0L } ?: room.roomId, msg.id)
                menuAnchor = null
            },
            onSaveImage = { targetMsg ->
                val targetFile = targetMsg.files.firstOrNull { it.isImage && it.url.isNotBlank() }
                val effRoomId = targetMsg.roomId.takeIf { it != 0L } ?: room.roomId
                menuAnchor = null
                if (targetFile != null) {
                    scope.launch {
                        val key = MediaCacheKey.forMessageFile(effRoomId, targetMsg.id, targetFile)
                        val cached = store.mediaCache?.downloadAndCache(
                            cacheKey = key,
                            roomId = effRoomId,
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
                val effRoomId = targetMsg.roomId.takeIf { it != 0L } ?: room.roomId
                menuAnchor = null
                targetMsg.files.firstOrNull { !it.isImage }?.let { targetFile ->
                    store.downloadAndOpenFile(effRoomId, targetMsg.id, targetFile) { localFile, mimeType ->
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
            onSummarizeForward = { card ->
                menuAnchor = null
                store.openAiForwardSummaryDialog(
                    card = card,
                    sourceRoomId = room.roomId,
                    sourceRoomName = room.roomName,
                    autoStart = true,
                )
            },
            onMultiSelect = { menuAnchor = null },
            onFilterBySender = { menuAnchor = null },
            onLocateMessage = { msg ->
                menuAnchor = null
                onDismiss()
                onLocateMessage(msg.id)
            },
            onViewCardSource = { msg ->
                viewingCardSource = msg.code
                menuAnchor = null
            },
            onSetEssence = null,
            onRecall = { menuAnchor = null },
        )

        ReactionUsersContextMenu(
            anchor = reactionUsersAnchor,
            liveMessage = reactionUsersAnchor?.let { a -> senderMessagesById[a.messageId] },
            selfUin = selfUin,
            selfNick = selfNick,
            groupMembersById = groupMembersById,
            backdrop = backdrop,
            onLoadUsers = { rid, mid, reaction ->
                store.fetchMessageReactionUsers(rid, mid, reaction)
            },
            onSelectUser = { user ->
                val targetRoomId = reactionUsersAnchor?.roomId ?: room.roomId
                reactionUsersAnchor = null
                profileTarget = UserProfileTarget(
                    userId = user.userId,
                    nameHint = user.displayName,
                    sourceGroupId = targetRoomId.takeIf { it < 0L },
                    roleHint = user.role,
                    titleHint = user.title,
                )
            },
            onDismiss = { reactionUsersAnchor = null },
        )

        galleryState?.let { (items, startIdx) ->
            FullScreenImageViewer(
                items = items,
                initialIndex = startIdx,
                savingImage = savingImage,
                onRefreshMessage = { targetMsg ->
                    val effRoomId = targetMsg.roomId.takeIf { it != 0L } ?: room.roomId
                    store.renewMessage(effRoomId, targetMsg)
                    Toast.makeText(context, "正在刷新图片链接…", Toast.LENGTH_SHORT).show()
                },
                onSaveImage = { targetItem ->
                    val effRoomId = targetItem.message.roomId.takeIf { it != 0L } ?: room.roomId
                    savingImage = true
                    scope.launch {
                        val key = MediaCacheKey.forMessageFile(effRoomId, targetItem.message.id, targetItem.file)
                        val cached = store.mediaCache?.downloadAndCache(
                            cacheKey = key,
                            roomId = effRoomId,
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
                    val effRoomId = targetMsg.roomId.takeIf { it != 0L } ?: room.roomId
                    store.renewMessage(effRoomId, targetMsg)
                    Toast.makeText(context, "正在刷新表情链接…", Toast.LENGTH_SHORT).show()
                },
                onSaveImage = { targetItem ->
                    val effRoomId = targetItem.message.roomId.takeIf { it != 0L } ?: room.roomId
                    savingImage = true
                    scope.launch {
                        val key = MediaCacheKey.forMessageFile(effRoomId, targetItem.message.id, targetItem.file)
                        val cached = store.mediaCache?.downloadAndCache(
                            cacheKey = key,
                            roomId = effRoomId,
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
            val effRoomId = videoMsg.roomId.takeIf { it != 0L } ?: room.roomId
            VideoPlayerDialog(
                title = videoFile.name ?: "视频",
                videoUrl = videoUrl,
                roomId = effRoomId,
                messageId = videoMsg.id,
                file = videoFile,
                mediaCache = store.mediaCache,
                onRefreshUrl = { store.renewMessage(effRoomId, videoMsg) },
                onResolveFreshUrl = { failedUrl ->
                    store.refreshRemoteMediaUrl(
                        roomId = effRoomId,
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

        activeForwardCard?.let { card ->
            ForwardMessagesDialog(
                initialCard = card,
                store = store,
                onDismiss = { activeForwardCard = null },
            )
        }

        forwardMessage?.let { msg ->
            ForwardTargetDialog(
                message = msg,
                currentRoomId = room.roomId,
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
            val effRoomId = targetMsg.roomId.takeIf { it != 0L } ?: room.roomId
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
                                MediaCacheKey.forMessageFile(effRoomId, targetMsg.id, targetFile),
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
                                MediaCacheKey.forMessageFile(effRoomId, targetMsg.id, targetFile),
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
