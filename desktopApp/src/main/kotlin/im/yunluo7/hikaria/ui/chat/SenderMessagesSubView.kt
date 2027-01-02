// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import com.kyant.backdrop.Backdrop as KyantBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop as rememberKyantCombinedBackdrop
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.SenderMessagesHistory
import im.yunluo7.hikaria.data.SenderMessagesPageState
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.HikariaWindowDragArea
import im.yunluo7.hikaria.ui.dialogs.ForwardTargetRequest
import im.yunluo7.hikaria.ui.dialogs.buildForwardGalleryUrls
import im.yunluo7.hikaria.ui.liquid.CombinedBackdrop
import im.yunluo7.hikaria.ui.liquid.GlassBackdropRegionSources
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.LocalBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalGlassBackdropRegionSources
import im.yunluo7.hikaria.ui.liquid.LocalLiquidBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.SinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.WithCachedRegionBackdrop
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeFadeAndBackdrop
import im.yunluo7.hikaria.ui.liquid.liquidChatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.rememberSinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.media.DesktopMediaDecodeClock
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Sidebar
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SenderSubViewRevealEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private data class SenderBackdropRegionSnapshotKey(
    val roomId: Long,
    val senderId: Long,
    val rootVersion: Long,
    val chatWidth: Int,
    val chatHeight: Int,
    val firstVisibleIndex: Int,
    val firstVisibleOffset: Int,
    val visibleItemCount: Int,
    val bottomVisibleIndex: Int,
    val bottomVisibleOffset: Int,
    val bottomVisibleSize: Int,
    val topVisibleIndex: Int,
    val topVisibleOffset: Int,
    val topVisibleSize: Int,
    val visibleMessagesHash: Int,
    val messageCount: Int,
    val mediaDecodeVersion: Long,
    val topOverlayHeightDp: Int,
    val isLoading: Boolean,
    val contentRevealSettled: Boolean,
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun WindowScope.DesktopSenderMessagesSubView(
    store: AppStore,
    room: Room,
    senderId: Long,
    senderName: String,
    rowRenderPrefs: DesktopChatRowRenderPrefs,
    roomMessagesById: Map<String, Message>,
    groupMembersById: Map<Long, GroupMember>,
    selfGroupRole: GroupRoleRank,
    titleBarMode: WindowTitleBarMode,
    isRightPanelExpanded: Boolean,
    topSafeInsetDp: Dp,
    bottomSafeInsetDp: Dp,
    hasActiveOverlay: Boolean,
    onBack: () -> Unit,
    onLocateMessage: (String) -> Unit,
    onToggleRightPanel: () -> Unit,
    onToggleWindowMaximize: () -> Unit,
    onRestoreBeforeDrag: () -> Unit,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onOpenVideoViewer: (DesktopVideoViewerTarget) -> Unit,
    onOpenForward: (ForwardCardInfo) -> Unit,
    onOpenForwardTargets: (ForwardTargetRequest) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onOpenContextMenu: (DesktopMessageMenuAnchor) -> Unit,
    onOpenReactionUsers: ((DesktopReactionUsersAnchor) -> Unit)? = null,
    onViewCardSource: (Message) -> Unit,
    onHandleActionUrl: (Message, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    val selfUin = rowRenderPrefs.selfUin
    val selfNick = rowRenderPrefs.selfNick
    val isSelfTarget = selfUin > 0L && senderId == selfUin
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

    val listState = rememberLazyListState()
    val contentReveal = remember(room.roomId, senderId) { Animatable(0f) }

    LaunchedEffect(room.roomId, senderId) {
        contentReveal.snapTo(0f)
        contentReveal.animateTo(1f, tween(220, easing = SenderSubViewRevealEasing))
    }

    LaunchedEffect(room.roomId, senderId, hasActiveOverlay) {
        if (!hasActiveOverlay) {
            runCatching { focusRequester.requestFocus() }
        }
    }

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

    LaunchedEffect(room.roomId, senderId, listState) {
        snapshotFlow {
            val total = pageState.messages.size
            val visible = listState.layoutInfo.visibleItemsInfo
            if (total == 0 || visible.isEmpty() || !pageState.hasMore || isLoading || errorText != null) {
                false
            } else {
                val maxVisibleIndex = visible.maxOf { it.index }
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

    var topOverlayHeightDp by remember(topSafeInsetDp) { mutableStateOf(topSafeInsetDp + 54.dp) }
    val bottomFadeHeightDp = bottomSafeInsetDp + 18.dp
    val topFadeHeightDp = topOverlayHeightDp + 12.dp

    val rootBackdrop = LocalRootBackdrop.current
    val liquidRootBackdrop = LocalLiquidRootBackdrop.current
    val rootSinglePassBackdrop = (rootBackdrop as? SinglePassLayerBackdrop)
        ?: (liquidRootBackdrop as? SinglePassLayerBackdrop)
    val isLiquidMaterial = liuli.materialStyle == GlassMaterialStyle.LIQUID
    val useFrostedGlass = LocalLiquidGlass.current && !isLiquidMaterial && rootBackdrop != null
    val useLiquidGlass = LocalLiquidGlass.current && isLiquidMaterial && liquidRootBackdrop != null
    val chatContentBackdrop = if (useFrostedGlass || useLiquidGlass) rememberSinglePassLayerBackdrop() else null
    val messagesState = rememberUpdatedState(messages)
    val isLoadingState = rememberUpdatedState(isLoading)
    val topOverlayHeightDpState = rememberUpdatedState(topOverlayHeightDp)
    val senderBackdropRegionSources = remember(
        room.roomId,
        senderId,
        rootSinglePassBackdrop,
        chatContentBackdrop,
        listState,
        contentReveal,
    ) {
        if (rootSinglePassBackdrop != null || chatContentBackdrop != null) {
            GlassBackdropRegionSources(
                first = rootSinglePassBackdrop,
                second = chatContentBackdrop,
                contentKeyProvider = {
                    val list = messagesState.value
                    val visibleItems = listState.layoutInfo.visibleItemsInfo
                    val bottomItem = visibleItems.firstOrNull()
                    val topItem = visibleItems.lastOrNull()
                    var visibleHash = 1
                    for (i in visibleItems.indices) {
                        val revIdx = visibleItems[i].index - 1
                        if (revIdx in 0..list.lastIndex) {
                            val msg = list[list.lastIndex - revIdx]
                            visibleHash = 31 * visibleHash + msg.id.hashCode()
                            visibleHash = 31 * visibleHash + msg.content.hashCode()
                            visibleHash = 31 * visibleHash + msg.reactions.hashCode()
                            visibleHash = 31 * visibleHash + if (msg.deleted) 1 else 0
                        }
                    }
                    val chatRecordedSize = chatContentBackdrop?.recordedSize
                    SenderBackdropRegionSnapshotKey(
                        roomId = room.roomId,
                        senderId = senderId,
                        rootVersion = rootSinglePassBackdrop?.staticRecordVersion ?: 0L,
                        chatWidth = chatRecordedSize?.width ?: 0,
                        chatHeight = chatRecordedSize?.height ?: 0,
                        firstVisibleIndex = listState.firstVisibleItemIndex,
                        firstVisibleOffset = listState.firstVisibleItemScrollOffset,
                        visibleItemCount = visibleItems.size,
                        bottomVisibleIndex = bottomItem?.index ?: -1,
                        bottomVisibleOffset = bottomItem?.offset ?: 0,
                        bottomVisibleSize = bottomItem?.size ?: 0,
                        topVisibleIndex = topItem?.index ?: -1,
                        topVisibleOffset = topItem?.offset ?: 0,
                        topVisibleSize = topItem?.size ?: 0,
                        visibleMessagesHash = visibleHash,
                        messageCount = list.size,
                        mediaDecodeVersion = DesktopMediaDecodeClock.version,
                        topOverlayHeightDp = topOverlayHeightDpState.value.value.toInt(),
                        isLoading = isLoadingState.value,
                        contentRevealSettled = contentReveal.value >= 0.999f,
                    )
                },
                bypassCacheProvider = {
                    listState.isScrollInProgress || contentReveal.value < 0.999f
                },
            )
        } else {
            null
        }
    }
    val chatOverlayBackdrop: Backdrop? = remember(rootBackdrop, chatContentBackdrop, useFrostedGlass) {
        if (useFrostedGlass && chatContentBackdrop != null) {
            CombinedBackdrop(rootBackdrop, chatContentBackdrop)
        } else {
            rootBackdrop
        }
    }
    val liquidChatOverlayBackdrop: KyantBackdrop? = if (useLiquidGlass && chatContentBackdrop != null) {
        rememberKyantCombinedBackdrop(liquidRootBackdrop, chatContentBackdrop)
    } else {
        liquidRootBackdrop
    }

    val dateMeta = remember(messages) {
        val size = messages.size
        val dayKeys = LongArray(size) { i ->
            val m = messages[i]
            if (m.time > 0L) MessageDayLabelFormatter.dayKey(m) else Long.MIN_VALUE
        }
        val fallbackLabels = arrayOfNulls<String>(size)
        fun fallbackLabelAt(i: Int): String =
            fallbackLabels[i] ?: MessageDayLabelFormatter.formatLabel(messages[i]).also { fallbackLabels[i] = it }

        List(size) { idx ->
            val msg = messages[idx]
            val curKey = dayKeys[idx]
            val showDate = idx == 0 ||
                (if (dayKeys[idx - 1] != Long.MIN_VALUE && curKey != Long.MIN_VALUE) {
                    dayKeys[idx - 1] != curKey
                } else {
                    fallbackLabelAt(idx - 1) != fallbackLabelAt(idx)
                })
            val nextShowsDate = idx + 1 < size &&
                (if (curKey != Long.MIN_VALUE && dayKeys[idx + 1] != Long.MIN_VALUE) {
                    curKey != dayKeys[idx + 1]
                } else {
                    fallbackLabelAt(idx) != fallbackLabelAt(idx + 1)
                })
            val dateLabel = if (showDate) {
                fallbackLabels[idx] ?: MessageDayLabelFormatter.formatLabel(msg)
            } else {
                ""
            }
            Triple(showDate, nextShowsDate, dateLabel)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape && !hasActiveOverlay) {
                    onBack()
                    true
                } else {
                    false
                }
            },
    ) {
        // Layer 1: Full-height scrollable message list with edge fade & backdrop capture
        Box(
            modifier = Modifier
                .fillMaxSize()
                .chatMessageEdgeFadeAndBackdrop(
                    topFadeHeight = topFadeHeightDp,
                    bottomFadeHeight = bottomFadeHeightDp,
                    backdrop = chatContentBackdrop,
                ),
        ) {
            when {
                isLoading && messages.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topOverlayHeightDp, bottom = bottomSafeInsetDp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "正在加载发言记录…",
                            fontSize = 13.sp,
                            color = liuli.onGlassSecondary,
                        )
                    }
                }

                messages.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topOverlayHeightDp, bottom = bottomSafeInsetDp, start = 24.dp, end = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = errorText ?: "暂无该成员的历史发言记录",
                                fontSize = 13.sp,
                                color = liuli.onGlassSecondary,
                            )
                            if (errorText != null) {
                                Text(
                                    text = "重新加载",
                                    fontSize = 12.sp,
                                    color = liuli.brand,
                                    modifier = Modifier
                                        .clip(ChatLoadButtonShape)
                                        .background(liuli.acrylicBase.copy(alpha = 0.65f))
                                        .clickable { scope.launch { loadPage(reset = true) } }
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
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
                            .graphicsLayer {
                                val p = contentReveal.value
                                alpha = p
                                translationX = 18.dp.toPx() * (1f - p)
                            },
                        contentPadding = PaddingValues(
                            top = topOverlayHeightDp + 8.dp,
                            bottom = bottomSafeInsetDp + 16.dp,
                        ),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        item(key = "sender_bottom_anchor", contentType = "bottom_anchor") {
                            Spacer(modifier = Modifier.height(0.dp))
                        }

                        items(
                            count = messages.size,
                            key = { revIdx ->
                                val idx = messages.lastIndex - revIdx
                                val msg = messages[idx]
                                store.stableMessageKey(msg).ifBlank {
                                    "sender_blank_${idx}_${msg.time}_${msg.senderId}"
                                }
                            },
                            contentType = { revIdx ->
                                val m = messages[messages.lastIndex - revIdx]
                                when {
                                    m.system -> "sender_system"
                                    m.files.any { it.isImage } -> "sender_image"
                                    m.files.any { it.isVideo } -> "sender_video"
                                    m.files.any { it.isAudio } -> "sender_audio"
                                    m.files.isNotEmpty() -> "sender_file"
                                    else -> "sender_text"
                                }
                            },
                        ) { revIdx ->
                            val idx = messages.lastIndex - revIdx
                            val msg = messages[idx]
                            val prev = messages.getOrNull(idx - 1)
                            val next = messages.getOrNull(idx + 1)
                            val (showDate, nextShowsDate, dateLabel) = dateMeta[idx]
                            val effRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                            val replyTarget = msg.replyTo?.messageId?.takeIf { it.isNotBlank() }?.let { rid ->
                                roomMessagesById[rid] ?: senderMessagesById[rid]
                            }
                            val memberForRow = if (room.isGroup) {
                                val memberUid = msg.senderId.takeIf { it > 0L }
                                    ?: if (msg.isSelf) selfUin else senderId
                                groupMembersById[memberUid]
                            } else {
                                null
                            }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (showDate && dateLabel.isNotBlank()) {
                                    DesktopInlineDateDivider(
                                        label = dateLabel,
                                        enabled = false,
                                        onClick = {},
                                    )
                                }

                                DesktopMessageRow(
                                    store = store,
                                    rowPrefs = rowRenderPrefs,
                                    showRawMarkdown = store.isMessageShowingRawMarkdown(effRoomId, msg.id),
                                    message = msg,
                                    stableKey = store.stableMessageKey(msg),
                                    originalReplyMessage = replyTarget,
                                    senderMember = memberForRow,
                                    selfGroupRole = selfGroupRole,
                                    prevMessage = prev,
                                    nextMessage = next,
                                    isGroup = room.isGroup,
                                    showDateHeader = showDate,
                                    nextShowsDateHeader = nextShowsDate,
                                    highlighted = false,
                                    selectionMode = false,
                                    isSelected = false,
                                    onToggleSelect = {},
                                    onEnterSelection = {},
                                    onJumpToMessage = { targetId ->
                                        val localIdx = messages.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, targetId) }
                                        if (localIdx >= 0) {
                                            val targetRevIdx = 1 + (messages.lastIndex - localIdx)
                                            scope.launch { listState.animateScrollToItem(targetRevIdx) }
                                        } else if (targetId.isNotBlank()) {
                                            onBack()
                                            onLocateMessage(targetId)
                                        }
                                    },
                                    onOpenImageViewer = onOpenImageViewer,
                                    onOpenVideoViewer = onOpenVideoViewer,
                                    onOpenForward = onOpenForward,
                                    onOpenForwardTarget = { targetMsg ->
                                        onOpenForwardTargets(ForwardTargetRequest(listOf(targetMsg), merged = false))
                                    },
                                    onOpenUserProfile = onOpenUserProfile,
                                    onOpenContextMenu = onOpenContextMenu,
                                    onOpenReactionUsers = onOpenReactionUsers,
                                    onDoubleClickReply = {},
                                    onAutoRenewImage = { targetMsg ->
                                        store.renewMessage(effRoomId, targetMsg)
                                    },
                                    onAutoRenewReplyImage = {
                                        replyTarget?.let { store.renewMessage(effRoomId, it) }
                                    },
                                    onViewCardSource = onViewCardSource,
                                    onHandleActionUrl = onHandleActionUrl,
                                    onPreviewMessageImage = { targetMsg, tappedFile, _ ->
                                        val (urls, startIdx) = buildForwardGalleryUrls(messages, targetMsg, tappedFile)
                                        if (urls.isNotEmpty()) {
                                            onOpenImageViewer(urls, startIdx)
                                        }
                                    },
                                )
                            }
                        }

                        item(key = "sender_load_older_footer", contentType = "loading_older") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    isLoading -> {
                                        Text(
                                            text = "正在加载更早发言…",
                                            fontSize = 11.sp,
                                            color = liuli.onGlassSecondary,
                                        )
                                    }

                                    errorText != null -> {
                                        Text(
                                            text = "${errorText!!}，点击重试",
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.error,
                                            modifier = Modifier
                                                .clip(ChatLoadButtonShape)
                                                .background(liuli.acrylicBase.copy(alpha = 0.65f))
                                                .clickable { scope.launch { loadPage(reset = false) } }
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }

                                    pageState.hasMore -> {
                                        Text(
                                            text = "点击加载更早发言",
                                            fontSize = 11.sp,
                                            color = liuli.brand,
                                            modifier = Modifier
                                                .clip(ChatLoadButtonShape)
                                                .background(liuli.acrylicBase.copy(alpha = 0.65f))
                                                .clickable { scope.launch { loadPage(reset = false) } }
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }

                                    else -> {
                                        Text(
                                            text = "— 已加载全部 ${messages.size} 条发言 —",
                                            fontSize = 11.sp,
                                            color = liuli.onGlassSecondary.copy(alpha = 0.78f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Layer 2: Edge blur overlays matching ChatPane
        if (useFrostedGlass && chatContentBackdrop != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topFadeHeightDp)
                    .chatMessageEdgeBlurOverlay(
                        contentBackdrop = chatContentBackdrop,
                        fromTop = true,
                        contentKeyProvider = senderBackdropRegionSources?.contentKeyProvider,
                        bypassCacheProvider = senderBackdropRegionSources?.bypassCacheProvider,
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomFadeHeightDp)
                    .chatMessageEdgeBlurOverlay(
                        contentBackdrop = chatContentBackdrop,
                        fromTop = false,
                        contentKeyProvider = senderBackdropRegionSources?.contentKeyProvider,
                        bypassCacheProvider = senderBackdropRegionSources?.bypassCacheProvider,
                    ),
            )
        } else if (useLiquidGlass && chatContentBackdrop != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topFadeHeightDp)
                    .liquidChatMessageEdgeBlurOverlay(
                        contentBackdrop = chatContentBackdrop,
                        fromTop = true,
                        contentKeyProvider = senderBackdropRegionSources?.contentKeyProvider,
                        bypassCacheProvider = senderBackdropRegionSources?.bypassCacheProvider,
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomFadeHeightDp)
                    .liquidChatMessageEdgeBlurOverlay(
                        contentBackdrop = chatContentBackdrop,
                        fromTop = false,
                        contentKeyProvider = senderBackdropRegionSources?.contentKeyProvider,
                        bypassCacheProvider = senderBackdropRegionSources?.bypassCacheProvider,
                    ),
            )
        }

        // Layer 3: Floating scrollbar, jump-to-bottom pill, and glass top header
        CompositionLocalProvider(
            LocalBackdrop provides chatOverlayBackdrop,
            LocalLiquidBackdrop provides liquidChatOverlayBackdrop,
            LocalGlassBackdropRegionSources provides senderBackdropRegionSources,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topOverlayHeightDp, bottom = bottomSafeInsetDp),
            ) {
                DesktopVerticalScrollbarOverlay(
                    listState = listState,
                    reverseLayout = true,
                )
            }

            val jumpCoordsRef = remember(room.roomId, senderId) { arrayOf<LayoutCoordinates?>(null) }
            val jumpCoordsProvider = remember(jumpCoordsRef) { { jumpCoordsRef[0] } }
            AnimatedVisibility(
                visible = showScrollToBottom && messages.isNotEmpty(),
                enter = fadeIn() + scaleIn(initialScale = 0.88f),
                exit = fadeOut() + scaleOut(targetScale = 0.88f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = bottomSafeInsetDp + 14.dp)
                    .onPlaced { coords ->
                        if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                            jumpCoordsRef[0] = coords
                        }
                    },
            ) {
                WithCachedRegionBackdrop(
                    resetKey = room.roomId to senderId,
                    anchorRegionCoordsProvider = jumpCoordsProvider,
                ) {
                    GlassPanel(
                        role = GlassPanelRole.CAPSULE,
                        elevated = true,
                        shape = ChatJumpButtonShape,
                        modifier = Modifier
                            .clickable { scope.launch { listState.animateScrollToItem(0) } }
                            .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "↓ 回到底部",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = liuli.onGlass,
                            )
                        }
                    }
                }
            }

            val headerCoordsRef = remember(room.roomId, senderId) { arrayOf<LayoutCoordinates?>(null) }
            val headerCoordsProvider = remember(headerCoordsRef) { { headerCoordsRef[0] } }
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onPlaced { coords ->
                        if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                            headerCoordsRef[0] = coords
                        }
                    }
                    .onSizeChanged { size ->
                        val h = with(density) { size.height.toDp() }
                        if (h > 0.dp && h != topOverlayHeightDp) topOverlayHeightDp = h
                    }
                    .padding(top = topSafeInsetDp),
            ) {
                WithCachedRegionBackdrop(
                    resetKey = room.roomId to senderId,
                    anchorRegionCoordsProvider = headerCoordsProvider,
                ) {
                    SenderMessagesHeaderBar(
                        senderId = senderId,
                        senderName = resolvedSenderName,
                        subtitle = subtitleText,
                        isLoading = isLoading,
                        titleBarMode = titleBarMode,
                        isRightPanelExpanded = isRightPanelExpanded,
                        onBack = onBack,
                        onOpenSenderProfile = {
                            onOpenUserProfile(
                                UserProfileTarget(
                                    userId = senderId,
                                    nameHint = resolvedSenderName,
                                    sourceGroupId = if (room.isGroup) -room.roomId else null,
                                    roleHint = targetMember?.role,
                                    titleHint = targetMember?.title,
                                ),
                            )
                        },
                        onRefresh = {
                            if (!isLoading) {
                                scope.launch {
                                    loadPage(reset = true)
                                    listState.scrollToItem(0)
                                }
                            }
                        },
                        onToggleRightPanel = onToggleRightPanel,
                        onToggleMaximize = onToggleWindowMaximize,
                        onRestoreBeforeDrag = onRestoreBeforeDrag,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun WindowScope.SenderMessagesHeaderBar(
    senderId: Long,
    senderName: String,
    subtitle: String,
    isLoading: Boolean,
    titleBarMode: WindowTitleBarMode,
    isRightPanelExpanded: Boolean,
    onBack: () -> Unit,
    onOpenSenderProfile: () -> Unit,
    onRefresh: () -> Unit,
    onToggleRightPanel: () -> Unit,
    onToggleMaximize: () -> Unit,
    onRestoreBeforeDrag: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val isCustomTitleBar = titleBarMode != WindowTitleBarMode.NATIVE || DesktopPlatform.isMacOs()
    val outerEndPadding = if (titleBarMode == WindowTitleBarMode.PINNED_BUTTONS && !isRightPanelExpanded) 124.dp else 10.dp
    var titleHovered by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = outerEndPadding, top = 4.dp, bottom = 4.dp),
    ) {
        GlassPanel(
            role = GlassPanelRole.CAPSULE,
            shape = ChatHeaderPillShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
        ) {
            HikariaWindowDragArea(
                enabled = isCustomTitleBar,
                onDoubleClick = onToggleMaximize,
                onRestoreBeforeDrag = onRestoreBeforeDrag,
                modifier = Modifier
                    .fillMaxSize()
                    .let { base ->
                        if (!isCustomTitleBar) {
                            base.combinedClickable(onClick = {}, onDoubleClick = onToggleMaximize)
                        } else {
                            base
                        }
                    },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HeaderGhostButton(
                        icon = MiuixIcons.ChevronBackward,
                        contentDescription = "返回聊天 (Esc)",
                        onClick = onBack,
                    )

                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HikariaWindowDragArea(
                            enabled = isCustomTitleBar,
                            onClick = onOpenSenderProfile,
                            onRestoreBeforeDrag = onRestoreBeforeDrag,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(ChatHeaderTitleShape)
                                .background(if (titleHovered) liuli.onGlass.copy(alpha = 0.08f) else Color.Transparent)
                                .onPointerEvent(PointerEventType.Enter) { titleHovered = true }
                                .onPointerEvent(PointerEventType.Exit) { titleHovered = false }
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(start = 2.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ChatAvatar(
                                    id = senderId,
                                    name = senderName,
                                    isGroup = false,
                                    size = 34.dp,
                                )
                                Spacer(modifier = Modifier.width(9.dp))
                                Column {
                                    Text(
                                        text = senderName,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = subtitle,
                                        fontSize = 11.sp,
                                        color = liuli.onGlassSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeaderGhostButton(
                            icon = MiuixIcons.Refresh,
                            contentDescription = if (isLoading) "正在刷新…" else "刷新发言记录",
                            onClick = onRefresh,
                        )
                        HeaderGhostButton(
                            icon = MiuixIcons.Sidebar,
                            contentDescription = if (isRightPanelExpanded) {
                                "折叠右侧栏 (${DesktopPlatform.shortcutLabel("\\")})"
                            } else {
                                "展开右侧栏 (${DesktopPlatform.shortcutLabel("\\")})"
                            },
                            active = isRightPanelExpanded,
                            onClick = onToggleRightPanel,
                        )
                    }
                }
            }
        }
    }
}
