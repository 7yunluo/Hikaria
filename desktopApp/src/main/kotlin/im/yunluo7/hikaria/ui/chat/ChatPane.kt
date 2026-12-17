// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import top.yukonga.miuix.kmp.icon.extended.Send
import im.yunluo7.hikaria.ui.animation.MessageDissolveController
import im.yunluo7.hikaria.ui.animation.MessageDissolveOverlay
import im.yunluo7.hikaria.ui.animation.MessageSendTransitionSpec
import im.yunluo7.hikaria.ui.animation.MessageEnterTransitionOverlay
import im.yunluo7.hikaria.ui.animation.MessageEnterTransitionController
import im.yunluo7.hikaria.ui.animation.messageDissolveCapture
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import im.yunluo7.hikaria.ui.components.HikariaWindowDragArea
import im.yunluo7.hikaria.ui.dialogs.ChatScreenshotDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MentionJumpDirection
import im.yunluo7.hikaria.data.MentionJumpTracker
import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.data.RoomMessageWindow
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.DesktopVoicePlaybackController
import im.yunluo7.hikaria.protocol.CloudHistoryFetchMode
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.MediaContentHashCache
import im.yunluo7.hikaria.protocol.MessageEssenceState
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageRepeatPolicy
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.protocol.VoicePlaybackSpeed
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.dialogs.DesktopCardSourceDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopModalDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopSaveToStickerPackDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopSenderMessagesDialog
import im.yunluo7.hikaria.ui.dialogs.ForwardTargetRequest
import com.kyant.backdrop.Backdrop as KyantBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop as rememberKyantCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.CombinedBackdrop
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.LocalBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeFadeMask
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.liquid.liquidChatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.media.detectImageExtension
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceBytes
import im.yunluo7.hikaria.ui.media.prewarmBundledQqFaceBitmaps
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Sidebar
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private val ChatRevealEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

private data class DesktopViewportTick(
    val newestVis: Int,
    val oldestVis: Int,
    val atBottom: Boolean,
    val firstOffset: Int,
    val total: Int,
    val roomReady: Boolean,
    val isProgrammatic: Boolean,
    val hasMoreNewer: Boolean,
    val shouldLoadOlder: Boolean,
    val shouldLoadNewer: Boolean,
)

internal fun buildRoomGalleryUrls(
    messages: List<Message>,
    targetMessage: Message,
    tappedFile: MessageFile,
    isSticker: Boolean,
): Pair<List<String>, Int> {
    val urls = mutableListOf<String>()
    var targetIdx = -1
    for (m in messages) {
        if (m.deleted && m.id != targetMessage.id) continue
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
                if (isTarget && targetIdx < 0) {
                    targetIdx = urls.size
                }
                urls.add(f.url)
            }
        }
    }
    return if (urls.isNotEmpty() && targetIdx >= 0) {
        urls to targetIdx
    } else {
        listOf(tappedFile.url) to 0
    }
}

private val desktopQqFacesPrewarmed = AtomicBoolean(false)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WindowScope.ChatPane(
    store: AppStore,
    room: Room?,
    pendingAttachments: MutableList<PendingAttachmentItem>,
    showSessionSearch: Boolean,
    onSetShowSessionSearch: (Boolean) -> Unit,
    showStickerPanel: Boolean,
    onSetShowStickerPanel: (Boolean) -> Unit,
    externalMentionRequest: Pair<Long, GroupMember>? = null,
    onMentionMember: (GroupMember) -> Unit = {},
    onConsumeExternalMention: (Long) -> Unit = {},
    externalDropTextRequest: ComposerTextInsertRequest? = null,
    onConsumeExternalDropText: (Long) -> Unit = {},
    focusComposerRequest: Long = 0L,
    canAutoFocusComposer: Boolean = true,
    isRightPanelExpanded: Boolean,
    onToggleRightPanel: () -> Unit,
    onToggleWindowMaximize: () -> Unit,
    onRestoreBeforeDrag: () -> Unit = {},
    onOpenGroupProfile: (Long) -> Unit = {},
    onOpenGroupManagement: (Long) -> Unit = {},
    onManageGroupMember: (Long, GroupMember) -> Unit = { _, _ -> },
    onCustomMuteGroupMember: (Long, GroupMember) -> Unit = { _, _ -> },
    onOpenGroupAnnouncements: (Long) -> Unit = {},
    onOpenGroupEssence: (Long) -> Unit = {},
    onOpenGroupAlbum: (Long) -> Unit = {},
    onOpenGroupFiles: (Long) -> Unit,
    onOpenMediaGallery: (Long) -> Unit = {},
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onOpenVideoViewer: (DesktopVideoViewerTarget) -> Unit = {},
    onOpenForward: (ForwardCardInfo) -> Unit,
    onOpenForwardTargets: (ForwardTargetRequest) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    stickerPanelContent: @Composable (onInsertFace: (String) -> Unit, onBackspace: () -> Unit, onClose: () -> Unit, maxHeightDp: Float, maxWidthDp: Float) -> Unit,
    topSafeInsetDp: Dp = 0.dp,
    bottomSafeInsetDp: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val savedRoomAnchors = remember { mutableStateMapOf<Long, RoomScrollAnchor>() }
    var messageViewportHeightDp by remember { mutableFloatStateOf(0f) }
    var messageViewportWidthDp by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        if (desktopQqFacesPrewarmed.compareAndSet(false, true)) {
            delay(300L)
            prewarmBundledQqFaceBitmaps(
                QqFaceCatalog.prewarmPickerFaceIds(store.localStickerIndex.recentFaceIds),
            )
        }
    }

    if (room == null) {
        Column(modifier = modifier.fillMaxHeight().padding(top = topSafeInsetDp, bottom = bottomSafeInsetDp)) {
            TransparentChatHeader(
                room = null,
                titleBarMode = store.prefsState.titleBarMode,
                isRightPanelExpanded = isRightPanelExpanded,
                onToggleMaximize = onToggleWindowMaximize,
                onRestoreBeforeDrag = onRestoreBeforeDrag,
                onOpenRoomProfile = {},
                onToggleSearch = {},
                onOpenGroupManagement = {},
                onOpenGroupAnnouncements = {},
                onOpenGroupEssence = {},
                onOpenGroupAlbum = {},
                onOpenGroupFiles = {},
                onToggleRightPanel = onToggleRightPanel,
            )
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                GlassPanel(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Hikaria 琉光",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = liuli.onGlass,
                        )
                        Text(
                            text = "从左侧选择一个会话开始聊天，或按 ${DesktopPlatform.shortcutLabel("F", shift = true)} 全局搜索",
                            fontSize = 13.sp,
                            color = liuli.onGlassSecondary,
                        )
                    }
                }
            }
        }
        return
    }

    val messages = store.messagesFor(room.roomId)
    val roomMessagesById = remember(messages) {
        messages.associateBy { it.id }
    }
    val windowState = store.windowStateFor(room.roomId)
    val mediaCache = LocalMediaCache.current
    val mediaHashRevision by MediaContentHashCache.revisionFlow.collectAsState()
    val plusOneMessageIds = remember(messages, windowState.hasMoreNewer, mediaHashRevision) {
        MessageRepeatPolicy.computePlusOneMessageIds(
            messages = messages,
            isAtLiveTail = !windowState.hasMoreNewer,
        )
    }
    val tailImageIndexingTargets = remember(messages, windowState.hasMoreNewer) {
        if (windowState.hasMoreNewer) {
            emptyList()
        } else {
            MessageRepeatPolicy.tailImageMessagesNeedingHash(messages).flatMap { msg ->
                val roomForMsg = msg.roomId.takeIf { it != 0L } ?: room.roomId
                msg.files.filter { it.isImage && it.url.isNotBlank() }.map { file ->
                    MediaCacheKey.forMessageFile(roomForMsg, msg.id, file) to file.url
                }
            }
        }
    }
    LaunchedEffect(room.roomId, tailImageIndexingTargets, mediaCache) {
        val mgr = mediaCache ?: return@LaunchedEffect
        if (tailImageIndexingTargets.isEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            for ((cacheKey, url) in tailImageIndexingTargets) {
                if (!MediaContentHashCache.hasOriginalMd5(cacheKey, url)) {
                    mgr.ensureImageContentHashIndexed(cacheKey, url)
                }
            }
        }
    }
    val groupMembers = store.groupMembersByRoom[room.roomId]
    val groupMembersById = remember(room.isGroup, groupMembers) {
        if (room.isGroup) {
            groupMembers.orEmpty().associateBy { it.userId }
        } else {
            emptyMap()
        }
    }
    val selfGroupRole = remember(room.isGroup, groupMembers, store.selfAccount?.uin) {
        if (room.isGroup) {
            GroupManagementPolicy.resolveSelfRole(groupMembers.orEmpty(), store.selfAccount?.uin ?: 0L)
        } else {
            im.yunluo7.hikaria.protocol.GroupRoleRank.MEMBER
        }
    }
    val roomEssenceIndex = store.groupEssenceIndexByRoom[room.roomId]
    val listState = remember(room.roomId) { LazyListState() }
    val jumpNavigator = remember(room.roomId) { ChatJumpNavigator() }
    val unreadTracker = remember(room.roomId) { UnreadAboveTracker() }
    val mentionTracker = remember(room.roomId) { MentionJumpTracker() }
    var jumpStateVersion by remember(room.roomId) { mutableIntStateOf(0) }
    var unreadTrackerVersion by remember(room.roomId) { mutableIntStateOf(0) }
    var mentionTrackerVersion by remember(room.roomId) { mutableIntStateOf(0) }
    var isJumpingToMention by remember(room.roomId) { mutableStateOf(false) }

    var highlightedMessageId by remember(room.roomId) { mutableStateOf<String?>(null) }
    var selectionMode by remember(room.roomId) { mutableStateOf(false) }
    val selectedIds = remember(room.roomId) { mutableStateListOf<String>() }
    var searchQuery by remember(room.roomId) { mutableStateOf("") }
    var searchCursorIdx by remember(room.roomId) { mutableIntStateOf(0) }
    var insertFaceRequest by remember(room.roomId) { mutableStateOf<Pair<Long, String>?>(null) }
    var insertSeq by remember(room.roomId) { mutableIntStateOf(0) }
    var backspaceSeq by remember(room.roomId) { mutableIntStateOf(0) }
    var replaceDraftRequest by remember(room.roomId) { mutableStateOf<Pair<Long, String>?>(null) }
    var replaceDraftSeq by remember(room.roomId) { mutableIntStateOf(0) }
    var reEditRequest by remember(room.roomId) { mutableStateOf<Pair<Long, Message>?>(null) }
    var reEditSeq by remember(room.roomId) { mutableIntStateOf(0) }
    var isNavigatingJump by remember(room.roomId) { mutableStateOf(false) }
    var readyRoomId by remember(room.roomId) { mutableStateOf<Long?>(null) }
    var isProgrammaticScrolling by remember(room.roomId) { mutableStateOf(false) }
    var activeScrollJob by remember(room.roomId) { mutableStateOf<Job?>(null) }
    var activeScrollToken by remember(room.roomId) { mutableIntStateOf(0) }
    var jumpRequestSeq by remember(room.roomId) { mutableLongStateOf(0L) }
    var menuAnchor by remember(room.roomId) { mutableStateOf<DesktopMessageMenuAnchor?>(null) }
    var pendingDeleteMessages by remember(room.roomId) { mutableStateOf<List<Message>?>(null) }
    var pendingScreenshotMessages by remember(room.roomId) { mutableStateOf<List<Message>?>(null) }
    var senderHistoryTarget by remember(room.roomId) { mutableStateOf<Pair<Long, String>?>(null) }
    var viewingCardSource by remember(room.roomId) { mutableStateOf<String?>(null) }
    var pendingSaveStickerTarget by remember(room.roomId) { mutableStateOf<Triple<String, String?, java.io.File?>?>(null) }
    var preferPrependOnSave by remember { mutableStateOf(true) }
    val autoRenewedMsgIds = remember(room.roomId) { mutableStateListOf<String>() }
    val autoRenewedReplyMsgIds = remember(room.roomId) { mutableStateListOf<String>() }

    val messagesState = rememberUpdatedState(messages)

    fun computeDesktopBottomOffset(win: RoomMessageWindow): Int =
        1 + if (win.hasMoreNewer || win.isLoadingNewer || win.newerLoadError != null) 1 else 0

    val hasLoadNewerRow = windowState.hasMoreNewer || windowState.isLoadingNewer || windowState.newerLoadError != null
    val bottomOffset = computeDesktopBottomOffset(windowState)
    val bottomOffsetState = rememberUpdatedState(bottomOffset)

    suspend fun scrollToLazyIndexDistanceAware(
        lazyIdx: Int,
        animated: Boolean,
        centerInViewport: Boolean,
    ) {
        if (listState.layoutInfo.viewportSize.height == 0) {
            withFrameNanos { }
        }
        val centerOffset = if (centerInViewport) {
            -(listState.layoutInfo.viewportSize.height / 3).coerceAtLeast(0)
        } else {
            0
        }
        val boundedLazyIdx = lazyIdx.coerceAtLeast(0)
        if (MessageWindowReducer.shouldAnimateScrollJump(boundedLazyIdx, listState.firstVisibleItemIndex, animated)) {
            listState.animateScrollToItem(boundedLazyIdx, centerOffset)
        } else {
            listState.scrollToItem(boundedLazyIdx, centerOffset)
        }
    }

    suspend fun scrollToTargetAfterWindowUpdate(
        targetId: String,
        waitForFrame: Boolean,
        animated: Boolean = true,
        highlight: Boolean = true,
    ): Boolean {
        if (waitForFrame) {
            withFrameNanos { }
        }
        val currentMsgs = store.messagesFor(room.roomId)
        val idx = currentMsgs.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, targetId) }
        if (idx < 0) return false
        val resolvedMsg = currentMsgs[idx]
        val bOff = computeDesktopBottomOffset(store.windowStateFor(room.roomId))
        val lazyIdx = ChatListScrollMath.chronoToLazyIndex(idx, currentMsgs.size, bOff)
        if (highlight) {
            highlightedMessageId = resolvedMsg.id
        }
        scrollToLazyIndexDistanceAware(
            lazyIdx = lazyIdx,
            animated = animated,
            centerInViewport = true,
        )
        return true
    }

    suspend fun returnToLatestAndScrollBottom(animatedWhenAlreadyLatest: Boolean) {
        val wasDetached = store.windowStateFor(room.roomId).hasMoreNewer
        if (wasDetached) {
            store.returnToLatest(room.roomId)
            withFrameNanos { }
        }
        if (store.messagesFor(room.roomId).isNotEmpty()) {
            scrollToLazyIndexDistanceAware(
                lazyIdx = 0,
                animated = !wasDetached && animatedWhenAlreadyLatest,
                centerInViewport = false,
            )
        }
    }
    val transitionController = remember(room.roomId) { MessageEnterTransitionController() }
    val dissolveController = remember(room.roomId) { MessageDissolveController() }
    DisposableEffect(room.roomId) {
        onDispose { transitionController.clearAll() }
    }

    val newestVisibleChronoIndex by remember(room.roomId) {
        derivedStateOf {
            val msgs = messagesState.value
            val indices = listState.layoutInfo.visibleItemsInfo.map { it.index }
            ChatListScrollMath.computeNewestVisibleChronoIndex(indices, msgs.size, bottomOffsetState.value)
        }
    }

    val oldestVisibleChronoIndex by remember(room.roomId) {
        derivedStateOf {
            val msgs = messagesState.value
            val indices = listState.layoutInfo.visibleItemsInfo.map { it.index }
            ChatListScrollMath.computeOldestVisibleChronoIndex(indices, msgs.size, bottomOffsetState.value)
        }
    }

    val isAtBottom by remember(room.roomId) {
        derivedStateOf {
            val msgs = messagesState.value
            val win = store.windowStateFor(room.roomId)
            ChatListScrollMath.computeIsAtBottom(
                newestVisibleChronoIndex = newestVisibleChronoIndex,
                firstVisibleLazyIndex = listState.firstVisibleItemIndex,
                messageCount = msgs.size,
                bottomOffset = bottomOffsetState.value,
                hasMoreNewer = win.hasMoreNewer,
            )
        }
    }

    // 同步未读条横幅状态
    val entryUnread = store.roomEntryUnreadByRoom[room.roomId]
    val entryMention = store.roomEntryMentionByRoom[room.roomId]
    val deferredMentions = store.deferredMentionsByRoom[room.roomId].orEmpty()
    val selfUin = store.selfAccount?.uin ?: 0L
    LaunchedEffect(
        room.roomId,
        entryUnread,
        messages.size,
        readyRoomId,
        windowState.isInitialLoading,
        windowState.hasMoreNewer,
        isProgrammaticScrolling,
    ) {
        if (entryUnread != null) {
            unreadTracker.configure(
                unreadCount = entryUnread.first,
                targetMsgId = entryUnread.second,
                displayedMessages = messages,
                allowCaptureBaseline = readyRoomId == room.roomId &&
                    !windowState.isInitialLoading &&
                    !windowState.hasMoreNewer &&
                    !isProgrammaticScrolling &&
                    messages.isNotEmpty(),
            )
        } else {
            unreadTracker.clear()
        }
        unreadTrackerVersion++
    }

    LaunchedEffect(
        room.roomId,
        entryMention,
        entryUnread,
        messages,
        readyRoomId,
        windowState.isInitialLoading,
        windowState.hasMoreNewer,
        isProgrammaticScrolling,
        selfUin,
    ) {
        val allowBaseline = readyRoomId == room.roomId &&
            !windowState.isInitialLoading &&
            !windowState.hasMoreNewer &&
            !isProgrammaticScrolling &&
            messages.isNotEmpty()
        mentionTracker.configureEntry(
            seed = entryMention,
            unreadAnchorMsgId = entryUnread?.second,
            displayedMessages = messages,
            selfUin = selfUin,
            allowCaptureBaseline = allowBaseline,
        )
        mentionTracker.syncDisplayedMessages(messages)
        if (readyRoomId == room.roomId &&
            !windowState.isInitialLoading &&
            !windowState.isJumping &&
            !isProgrammaticScrolling &&
            !isNavigatingJump &&
            !isJumpingToMention &&
            messages.isNotEmpty() &&
            oldestVisibleChronoIndex >= 0 &&
            newestVisibleChronoIndex >= oldestVisibleChronoIndex
        ) {
            mentionTracker.onViewportUpdated(messages, oldestVisibleChronoIndex, newestVisibleChronoIndex)
            if (!mentionTracker.hasPending && entryMention != null) {
                store.dismissRoomEntryMention(room.roomId)
            }
        }
        mentionTrackerVersion++
    }

    LaunchedEffect(room.roomId, deferredMentions) {
        if (deferredMentions.isNotEmpty() && mentionTracker.syncDeferredIncomingMentions(deferredMentions)) {
            mentionTrackerVersion++
        }
    }

    // 打开/切换会话时停在底部或恢复上次阅读锚点
    LaunchedEffect(room.roomId, messages.isNotEmpty(), windowState.isInitialLoading) {
        if (readyRoomId == room.roomId ||
            windowState.isInitialLoading ||
            messages.isEmpty() ||
            store.pendingJumpTarget?.first == room.roomId ||
            isNavigatingJump ||
            isProgrammaticScrolling
        ) {
            return@LaunchedEffect
        }
        val saved = savedRoomAnchors[room.roomId]
        val token = ++activeScrollToken
        activeScrollJob?.cancel()
        isProgrammaticScrolling = true
        try {
            if (saved != null && !saved.wasAtBottom) {
                val chronoIdx = messages.indexOfFirst { it.id == saved.anchorMessageId }
                if (chronoIdx >= 0) {
                    val targetLazy = ChatListScrollMath.chronoToLazyIndex(chronoIdx, messages.size, bottomOffset)
                    listState.scrollToItem(targetLazy, saved.scrollOffset)
                } else {
                    listState.scrollToItem(0)
                }
            } else {
                listState.scrollToItem(0)
            }
        } finally {
            if (activeScrollToken == token) {
                isProgrammaticScrolling = false
            }
            readyRoomId = room.roomId
        }
    }

    val contentReveal = remember(room.roomId) { Animatable(0f) }
    val contentReady = readyRoomId == room.roomId || (!windowState.isInitialLoading && messages.isEmpty())
    LaunchedEffect(room.roomId, contentReady) {
        if (contentReady) {
            contentReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = ChatRevealEasing),
            )
        }
    }

    // 新消息到来时（处于底部或自己发送）保持在最底部
    var previousTailId by remember(room.roomId) { mutableStateOf<String?>(null) }
    var previousTailStableKey by remember(room.roomId) { mutableStateOf<String?>(null) }
    var previousLatestNonSendingId by remember(room.roomId) { mutableStateOf<String?>(null) }
    var wasDetachedWindow by remember(room.roomId) { mutableStateOf(false) }
    var knownMessageIds by remember(room.roomId) { mutableStateOf<Set<String>>(emptySet()) }
    val latestNonSendingId = messages.lastOrNull { !MessageWindowReducer.isActivelySendingPending(it) }?.id
    LaunchedEffect(room.roomId, messages.lastOrNull()?.id, latestNonSendingId, windowState.hasMoreNewer) {
        val currentIds = messages.mapTo(HashSet(messages.size)) { it.id }
        val newlyAdded = if (knownMessageIds.isEmpty()) emptyList() else messages.filter { it.id !in knownMessageIds }
        val newTail = messages.lastOrNull()
        val tailId = newTail?.id
        val tailStableKey = newTail?.let(store::stableMessageKey)
        if (tailId != null && (tailId != previousTailId || latestNonSendingId != previousLatestNonSendingId)) {
            val wasNull = previousTailId == null
            val isBrandNewSelfTail = newTail.isSelf &&
                tailId != previousTailId &&
                tailStableKey != previousTailStableKey
            previousTailId = tailId
            previousTailStableKey = tailStableKey
            previousLatestNonSendingId = latestNonSendingId
            val jumpInProgress = isProgrammaticScrolling ||
                isNavigatingJump ||
                windowState.isJumping ||
                store.pendingJumpTarget?.first == room.roomId
            if (!wasNull &&
                readyRoomId == room.roomId &&
                !jumpInProgress &&
                !wasDetachedWindow &&
                !windowState.hasMoreNewer
            ) {
                if (isAtBottom || isBrandNewSelfTail) {
                    val token = ++activeScrollToken
                    activeScrollJob?.cancel()
                    isProgrammaticScrolling = true
                    try {
                        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                            listState.scrollToItem(0)
                        }
                    } finally {
                        if (activeScrollToken == token) {
                            isProgrammaticScrolling = false
                        }
                    }
                } else {
                    val incoming = newlyAdded.ifEmpty { listOf(newTail) }
                    jumpNavigator.onIncomingMessages(incoming, isAtBottom = false)
                    jumpStateVersion++
                    if (mentionTracker.onIncomingMessages(incoming, isAtBottom = false, selfUin = store.selfAccount?.uin ?: 0L)) {
                        mentionTrackerVersion++
                    }
                }
            }
        } else if (tailId == null) {
            previousTailId = null
            previousTailStableKey = null
            previousLatestNonSendingId = null
        }
        knownMessageIds = currentIds
        wasDetachedWindow = windowState.hasMoreNewer
    }

    // 处理从全局搜索或外部打开的跳转目标
    LaunchedEffect(room.roomId, store.pendingJumpTarget) {
        val targetId = store.consumePendingJumpTarget(room.roomId) ?: return@LaunchedEffect
        val reqSeq = ++jumpRequestSeq
        val token = ++activeScrollToken
        activeScrollJob?.cancel()
        isNavigatingJump = true
        isProgrammaticScrolling = true
        try {
            val localMatch = store.messagesFor(room.roomId).firstOrNull {
                MessageIdMatcher.isEquivalent(it.id, targetId)
            }
            if (localMatch != null) {
                scrollToTargetAfterWindowUpdate(localMatch.id, waitForFrame = false)
            } else if (store.loadMessagesAround(room.roomId, targetId) && jumpRequestSeq == reqSeq) {
                scrollToTargetAfterWindowUpdate(targetId, waitForFrame = true)
            }
        } finally {
            readyRoomId = room.roomId
            if (activeScrollToken == token) {
                isProgrammaticScrolling = false
                isNavigatingJump = false
            }
        }
    }

    // 高亮闪烁自动消失
    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(2000L)
            highlightedMessageId = null
        }
    }

    // 滚动监听：记录阅读锚点 + 自动预加载更早 / 更新消息 + 更新未读计数
    LaunchedEffect(room.roomId) {
        snapshotFlow {
            val msgs = messagesState.value
            val win = store.windowStateFor(room.roomId)
            val bOff = bottomOffsetState.value
            val roomReady = readyRoomId == room.roomId
            val programmatic = isProgrammaticScrolling
            val jumping = win.isJumping || isNavigatingJump
            if (msgs.isEmpty() || listState.layoutInfo.visibleItemsInfo.isEmpty()) {
                null
            } else {
                val visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index }
                val newestVis = ChatListScrollMath.computeNewestVisibleChronoIndex(visibleIndices, msgs.size, bOff)
                val oldestVis = ChatListScrollMath.computeOldestVisibleChronoIndex(visibleIndices, msgs.size, bOff)
                val atBottom = ChatListScrollMath.computeIsAtBottom(
                    newestVisibleChronoIndex = newestVis,
                    firstVisibleLazyIndex = listState.firstVisibleItemIndex,
                    messageCount = msgs.size,
                    bottomOffset = bOff,
                    hasMoreNewer = win.hasMoreNewer,
                )
                DesktopViewportTick(
                    newestVis = newestVis,
                    oldestVis = oldestVis,
                    atBottom = atBottom,
                    firstOffset = listState.firstVisibleItemScrollOffset,
                    total = msgs.size,
                    roomReady = roomReady,
                    isProgrammatic = programmatic,
                    hasMoreNewer = win.hasMoreNewer,
                    shouldLoadOlder = ChatListScrollMath.shouldPrefetchOlder(
                        roomReady = roomReady,
                        isProgrammaticScrolling = programmatic,
                        isInitialLoading = win.isInitialLoading,
                        isLoadingOlder = win.isLoadingOlder,
                        isJumping = jumping,
                        hasMoreOlder = win.hasMoreOlder,
                        olderLoadError = win.olderLoadError,
                        oldestVisibleChronoIndex = oldestVis,
                        messageCount = msgs.size,
                    ),
                    shouldLoadNewer = ChatListScrollMath.shouldPrefetchNewer(
                        roomReady = roomReady,
                        isProgrammaticScrolling = programmatic,
                        isInitialLoading = win.isInitialLoading,
                        isLoadingNewer = win.isLoadingNewer,
                        isJumping = jumping,
                        hasMoreNewer = win.hasMoreNewer,
                        newerLoadError = win.newerLoadError,
                        newestVisibleChronoIndex = newestVis,
                        messageCount = msgs.size,
                    ),
                )
            }
        }
            .distinctUntilChanged()
            .collect { tick ->
                val t = tick ?: return@collect
                val msgs = messagesState.value
                if (msgs.size != t.total) return@collect

                if (t.roomReady && !t.isProgrammatic && t.newestVis >= 0) {
                    val anchorMsg = msgs.getOrNull(t.newestVis.coerceIn(0, msgs.lastIndex))
                    if (anchorMsg != null) {
                        savedRoomAnchors[room.roomId] = RoomScrollAnchor(
                            anchorMessageId = anchorMsg.id,
                            scrollOffset = t.firstOffset,
                            wasAtBottom = t.atBottom,
                        )
                    }
                }

                val beforeUnread = jumpNavigator.unreadBelowCount
                val hadJump = jumpNavigator.hasJumpBack
                if (t.newestVis >= 0) {
                    jumpNavigator.onViewportAdvanced(msgs, t.newestVis)
                }
                if (!t.isProgrammatic && t.atBottom && !t.hasMoreNewer && jumpNavigator.hasJumpBack) {
                    jumpNavigator.clearJumpStack()
                }
                if (jumpNavigator.unreadBelowCount != beforeUnread || jumpNavigator.hasJumpBack != hadJump) {
                    jumpStateVersion++
                }
                if (t.oldestVis >= 0) {
                    val prevUnread = unreadTracker.peekRemaining(msgs, t.oldestVis)
                    val nextUnread = unreadTracker.onViewportUpdated(msgs, t.oldestVis)
                    if (nextUnread != prevUnread || nextUnread <= 0) {
                        unreadTrackerVersion++
                    }
                    if (t.roomReady && !t.isProgrammatic && !t.hasMoreNewer && nextUnread <= 0 &&
                        store.roomEntryUnreadByRoom.containsKey(room.roomId)
                    ) {
                        store.dismissRoomUnreadBanner(room.roomId)
                    }
                }
                if (t.roomReady && !t.isProgrammatic && !isNavigatingJump && !isJumpingToMention &&
                    t.oldestVis >= 0 && t.newestVis >= 0
                ) {
                    if (mentionTracker.onViewportUpdated(msgs, t.oldestVis, t.newestVis)) {
                        mentionTrackerVersion++
                        if (!mentionTracker.hasPending && store.roomEntryMentionByRoom.containsKey(room.roomId)) {
                            store.dismissRoomEntryMention(room.roomId)
                        }
                    }
                }
                if (t.shouldLoadOlder) {
                    store.loadOlderMessages(
                        roomId = room.roomId,
                        viewportNewestChronoIndex = t.newestVis.takeIf { it >= 0 },
                    )
                }
                if (t.shouldLoadNewer) {
                    store.loadNewerMessages(
                        roomId = room.roomId,
                        viewportOldestChronoIndex = t.oldestVis.takeIf { it >= 0 },
                    )
                }
            }
    }

    fun jumpToMessage(targetId: String) {
        if (targetId.isBlank() || isNavigatingJump) return
        val anchorIdx = when {
            newestVisibleChronoIndex >= 0 -> newestVisibleChronoIndex.coerceIn(0, (messages.size - 1).coerceAtLeast(0))
            oldestVisibleChronoIndex >= 0 -> oldestVisibleChronoIndex.coerceIn(0, (messages.size - 1).coerceAtLeast(0))
            else -> 0
        }
        jumpNavigator.pushOrigin(
            ChatJumpOrigin(
                anchorMessageId = messages.getOrNull(anchorIdx)?.id,
                firstVisibleIndex = listState.firstVisibleItemIndex,
                firstVisibleOffset = listState.firstVisibleItemScrollOffset,
                wasAtBottom = isAtBottom,
            ),
        )
        jumpStateVersion++
        val reqSeq = ++jumpRequestSeq
        val token = ++activeScrollToken
        activeScrollJob?.cancel()
        isNavigatingJump = true
        isProgrammaticScrolling = true
        activeScrollJob = scope.launch {
            try {
                val currentMsgs = store.messagesFor(room.roomId)
                val localMatch = currentMsgs.firstOrNull { MessageIdMatcher.isEquivalent(it.id, targetId) }
                if (localMatch != null) {
                    scrollToTargetAfterWindowUpdate(localMatch.id, waitForFrame = false)
                } else if (store.loadMessagesAround(room.roomId, targetId)) {
                    if (jumpRequestSeq == reqSeq) {
                        scrollToTargetAfterWindowUpdate(targetId, waitForFrame = true)
                    }
                } else {
                    store.emitLocalToast("未找到目标消息")
                }
            } finally {
                if (activeScrollToken == token) {
                    isProgrammaticScrolling = false
                    isNavigatingJump = false
                }
            }
        }
    }

    fun jumpBackOrBottom() {
        val origin = jumpNavigator.popOrigin()
        jumpStateVersion++
        val reqSeq = ++jumpRequestSeq
        val token = ++activeScrollToken
        activeScrollJob?.cancel()
        isNavigatingJump = true
        isProgrammaticScrolling = true
        activeScrollJob = scope.launch {
            try {
                if (origin != null) {
                    if (origin.wasAtBottom) {
                        returnToLatestAndScrollBottom(animatedWhenAlreadyLatest = false)
                    } else if (!origin.anchorMessageId.isNullOrBlank()) {
                        val currentMsgs = store.messagesFor(room.roomId)
                        val localMatch = currentMsgs.firstOrNull {
                            MessageIdMatcher.isEquivalent(it.id, origin.anchorMessageId)
                        }
                        if (localMatch != null) {
                            scrollToTargetAfterWindowUpdate(localMatch.id, waitForFrame = false, highlight = false)
                        } else if (store.loadMessagesAround(room.roomId, origin.anchorMessageId)) {
                            if (jumpRequestSeq == reqSeq) {
                                val jumped = scrollToTargetAfterWindowUpdate(
                                    origin.anchorMessageId,
                                    waitForFrame = true,
                                    highlight = false,
                                )
                                if (!jumped) {
                                    returnToLatestAndScrollBottom(animatedWhenAlreadyLatest = false)
                                }
                            }
                        } else {
                            returnToLatestAndScrollBottom(animatedWhenAlreadyLatest = false)
                        }
                    } else {
                        returnToLatestAndScrollBottom(animatedWhenAlreadyLatest = true)
                    }
                } else {
                    returnToLatestAndScrollBottom(animatedWhenAlreadyLatest = true)
                }
            } finally {
                if (activeScrollToken == token) {
                    isProgrammaticScrolling = false
                    isNavigatingJump = false
                }
            }
        }
    }

    fun jumpToNextMention() {
        if (isNavigatingJump || isJumpingToMention) return
        val target = mentionTracker.peekNextTarget() ?: return
        val anchorIdx = when {
            newestVisibleChronoIndex >= 0 -> newestVisibleChronoIndex.coerceIn(0, (messages.size - 1).coerceAtLeast(0))
            oldestVisibleChronoIndex >= 0 -> oldestVisibleChronoIndex.coerceIn(0, (messages.size - 1).coerceAtLeast(0))
            else -> 0
        }
        val preOrigin = ChatJumpOrigin(
            anchorMessageId = messages.getOrNull(anchorIdx)?.id,
            firstVisibleIndex = listState.firstVisibleItemIndex,
            firstVisibleOffset = listState.firstVisibleItemScrollOffset,
            wasAtBottom = isAtBottom,
        )
        val reqSeq = ++jumpRequestSeq
        val token = ++activeScrollToken
        activeScrollJob?.cancel()
        isJumpingToMention = true
        isNavigatingJump = true
        isProgrammaticScrolling = true
        activeScrollJob = scope.launch {
            try {
                val currentMsgs = store.messagesFor(room.roomId)
                val localMatch = currentMsgs.firstOrNull { MessageIdMatcher.isEquivalent(it.id, target.messageId) }
                if (localMatch != null) {
                    jumpNavigator.pushOrigin(preOrigin)
                    jumpStateVersion++
                    mentionTracker.markConsumed(target.messageId)
                    mentionTrackerVersion++
                    if (!mentionTracker.hasPending) {
                        store.dismissRoomEntryMention(room.roomId)
                    }
                    scrollToTargetAfterWindowUpdate(localMatch.id, waitForFrame = false)
                } else if (store.loadMessagesAround(room.roomId, target.messageId)) {
                    if (jumpRequestSeq == reqSeq) {
                        jumpNavigator.pushOrigin(preOrigin)
                        jumpStateVersion++
                        mentionTracker.markConsumed(target.messageId)
                        mentionTrackerVersion++
                        if (!mentionTracker.hasPending) {
                            store.dismissRoomEntryMention(room.roomId)
                        }
                        scrollToTargetAfterWindowUpdate(target.messageId, waitForFrame = true)
                    }
                } else {
                    mentionTracker.markConsumed(target.messageId)
                    mentionTrackerVersion++
                    if (!mentionTracker.hasPending) {
                        store.dismissRoomEntryMention(room.roomId)
                    }
                    store.emitLocalToast("未找到目标@消息")
                }
            } finally {
                if (activeScrollToken == token) {
                    isProgrammaticScrolling = false
                    isNavigatingJump = false
                }
                isJumpingToMention = false
            }
        }
    }

    fun highlightReplyTarget(targetId: String) {
        if (targetId.isBlank()) return
        jumpRequestSeq++
        val token = ++activeScrollToken
        activeScrollJob?.cancel()
        isProgrammaticScrolling = true
        activeScrollJob = scope.launch {
            try {
                scrollToTargetAfterWindowUpdate(targetId, waitForFrame = false)
            } finally {
                if (activeScrollToken == token) {
                    isProgrammaticScrolling = false
                    isNavigatingJump = false
                }
            }
        }
    }

    fun startReplyInRoom(msg: Message) {
        val normalized = if (msg.roomId != 0L) msg else msg.copy(roomId = room.roomId)
        store.startReply(normalized)
    }

    fun handleMessageActionUrl(msg: Message, rawUrl: String) {
        val inlineCmd = MessageFormatter.parseInlineCommandUrl(rawUrl)
        when {
            inlineCmd != null -> {
                if (inlineCmd.reply) {
                    startReplyInRoom(msg)
                }
                replaceDraftSeq += 1
                replaceDraftRequest = replaceDraftSeq.toLong() to inlineCmd.command
                store.updateDraft(room.roomId, inlineCmd.command)
                store.emitLocalToast("已填入命令")
            }
            MessageFormatter.isExternalHttpUrl(rawUrl) -> {
                DesktopPlatform.openUrlInBrowser(rawUrl)
            }
            else -> {
                store.emitLocalToast("该按钮暂不支持在桌面端直接触发")
            }
        }
    }

    var topOverlayHeightDp by remember(topSafeInsetDp) { mutableStateOf(topSafeInsetDp + 54.dp) }
    var bottomOverlayHeightDp by remember(bottomSafeInsetDp) { mutableStateOf(bottomSafeInsetDp + 66.dp) }
    val topFadeHeightDp = topOverlayHeightDp + 12.dp
    val bottomFadeHeightDp = bottomOverlayHeightDp + 12.dp
    val rootBackdrop = LocalRootBackdrop.current
    val liquidRootBackdrop = LocalLiquidRootBackdrop.current
    val isLiquidMaterial = liuli.materialStyle == GlassMaterialStyle.LIQUID
    val useFrostedGlass = LocalLiquidGlass.current && !isLiquidMaterial && rootBackdrop != null
    val useLiquidGlass = LocalLiquidGlass.current && isLiquidMaterial && liquidRootBackdrop != null
    val chatContentBackdrop = if (useFrostedGlass) rememberLayerBackdrop() else null
    val liquidChatContentBackdrop = if (useLiquidGlass) rememberKyantLayerBackdrop() else null
    val chatOverlayBackdrop: Backdrop? = remember(rootBackdrop, chatContentBackdrop, useFrostedGlass) {
        if (useFrostedGlass && chatContentBackdrop != null) {
            CombinedBackdrop(rootBackdrop, chatContentBackdrop)
        } else {
            rootBackdrop
        }
    }
    val liquidChatOverlayBackdrop: KyantBackdrop? = if (
        useLiquidGlass && liquidChatContentBackdrop != null
    ) {
        rememberKyantCombinedBackdrop(liquidRootBackdrop, liquidChatContentBackdrop)
    } else {
        liquidRootBackdrop
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .onGloballyPositioned {
                transitionController.containerCoords = it
                dissolveController.updateContainerCoords(it)
            },
    ) {
        DisposableEffect(room.roomId, messagesState) {
            DesktopVoicePlaybackController.onTrackCompleted = { completedRoomId, completedMsgId ->
                val roomMsgs = if (completedRoomId == room.roomId) {
                    messagesState.value
                } else {
                    store.messagesFor(completedRoomId)
                }
                val next = VoiceWaveformCodec.findNextVoiceMessage(roomMsgs, completedMsgId)
                if (next != null) {
                    DesktopVoicePlaybackController.togglePlay(
                        roomId = completedRoomId,
                        message = next.first,
                        file = next.second,
                        store = store,
                        scope = scope,
                    )
                }
            }
            onDispose {
                DesktopVoicePlaybackController.onTrackCompleted = null
            }
        }

        val activeVoiceId = DesktopVoicePlaybackController.activeMessageId

        Box(modifier = Modifier.fillMaxSize()) {
            // 第一层：全铺滚动消息列表（外层对屏幕显示应用消息边缘淡出，内层由 chatContentBackdrop 捕获完整清晰消息供浮层采样）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .chatMessageEdgeFadeMask(
                        topFadeHeight = topFadeHeightDp,
                        bottomFadeHeight = bottomFadeHeightDp,
                    )
                    .then(
                        when {
                            useFrostedGlass && chatContentBackdrop != null -> Modifier.layerBackdrop(chatContentBackdrop)
                            useLiquidGlass && liquidChatContentBackdrop != null -> Modifier.kyantLayerBackdrop(liquidChatContentBackdrop)
                            else -> Modifier
                        },
                    )
                    .onGloballyPositioned {
                        transitionController.updateListTop(it)
                        dissolveController.updateListTop(it)
                    }
                    .onSizeChanged { size ->
                        val fullDp = with(density) { size.height.toDp().value }
                        val viewport = (fullDp - topOverlayHeightDp.value - bottomOverlayHeightDp.value).coerceAtLeast(120f)
                        if (kotlin.math.abs(viewport - messageViewportHeightDp) >= 1f) {
                            messageViewportHeightDp = viewport
                        }
                        val fullWidthDp = with(density) { size.width.toDp().value }
                        if (fullWidthDp > 0f && kotlin.math.abs(fullWidthDp - messageViewportWidthDp) >= 0.5f) {
                            messageViewportWidthDp = fullWidthDp
                        }
                    },
            ) {
                val suppressPlacementAnim = isProgrammaticScrolling ||
                    isNavigatingJump ||
                    windowState.isJumping
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = contentReveal.value
                            alpha = p
                            translationY = 14.dp.toPx() * (1f - p)
                        },
                    contentPadding = PaddingValues(top = topOverlayHeightDp + 8.dp, bottom = bottomOverlayHeightDp + 10.dp),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                item(key = "bottom_anchor", contentType = "bottom_anchor") {
                    Spacer(modifier = Modifier.height(0.dp))
                }
                if (hasLoadNewerRow) {
                    item(key = "load_newer") {
                        val label = when {
                            windowState.isLoadingNewer -> "正在加载更新消息…"
                            windowState.newerLoadError != null -> "加载更新消息失败，点击重试"
                            else -> "点击加载更新消息"
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = if (windowState.newerLoadError != null) MiuixTheme.colorScheme.error else liuli.brand,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(liuli.acrylicBase.copy(alpha = 0.65f))
                                    .clickable(enabled = !windowState.isLoadingNewer) {
                                        store.loadNewerMessages(
                                            roomId = room.roomId,
                                            viewportOldestChronoIndex = oldestVisibleChronoIndex.takeIf { it >= 0 },
                                            forceRetry = true,
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                items(
                    count = messages.size,
                    key = { revIdx ->
                        val msg = messages[messages.lastIndex - revIdx]
                        store.stableMessageKey(msg).ifBlank { "${msg.time}_${msg.senderId}_$revIdx" }
                    },
                ) { revIdx ->
                    val idx = messages.lastIndex - revIdx
                    val msg = messages[idx]
                    val prev = messages.getOrNull(idx - 1)
                    val next = messages.getOrNull(idx + 1)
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
                    val stableKey = store.stableMessageKey(msg)

                    Column(
                        modifier = Modifier
                            .messageDissolveCapture(
                                stableKey = stableKey,
                                controller = dissolveController,
                            )
                            .animateItem(
                                fadeInSpec = null,
                                placementSpec = if (suppressPlacementAnim) {
                                    null
                                } else {
                                    tween(
                                        durationMillis = MessageSendTransitionSpec.LIST_PUSH_DURATION_MS,
                                        easing = MessageSendTransitionSpec.DefaultInterpolator,
                                    )
                                },
                                fadeOutSpec = null,
                            )
                            .fillMaxWidth(),
                    ) {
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
                            stableKey = stableKey,
                            transitionController = transitionController,
                            originalReplyMessage = msg.replyTo?.messageId?.takeIf { it.isNotBlank() }?.let { roomMessagesById[it] },
                            senderMember = if (room.isGroup) {
                                val memberUid = msg.senderId.takeIf { it > 0L }
                                    ?: if (msg.isSelf) store.selfAccount?.uin ?: 0L else 0L
                                groupMembersById[memberUid]
                            } else null,
                            selfGroupRole = selfGroupRole,
                            onMentionMember = { target ->
                                if (selectionMode) {
                                    selectionMode = false
                                    selectedIds.clear()
                                }
                                onMentionMember(target)
                            },
                            onFilterBySender = { uid, name ->
                                senderHistoryTarget = uid to name
                            },
                            onManageGroupMember = onManageGroupMember,
                            onCustomMuteMember = onCustomMuteGroupMember,
                            prevMessage = prev,
                            nextMessage = next,
                            isGroup = room.isGroup,
                            showDateHeader = showDate,
                            nextShowsDateHeader = nextShowsDate,
                            highlighted = highlightedMessageId == msg.id,
                            selectionMode = selectionMode,
                            isSelected = msg.id in selectedIds,
                            showPlusOne = !selectionMode && msg.id in plusOneMessageIds,
                            onRepeatMessage = { targetMsg ->
                                val targetRoomId = targetMsg.roomId.takeIf { it != 0L } ?: room.roomId
                                store.repeatMessage(targetRoomId, targetMsg)
                            },
                            onToggleSelect = {
                                if (msg.id in selectedIds) selectedIds.remove(msg.id)
                                else selectedIds.add(msg.id)
                            },
                            onEnterSelection = {
                                selectionMode = true
                                if (msg.id !in selectedIds) selectedIds.add(msg.id)
                            },
                            onJumpToMessage = { jumpToMessage(it) },
                            onOpenImageViewer = onOpenImageViewer,
                            onOpenVideoViewer = onOpenVideoViewer,
                            onOpenForward = onOpenForward,
                            onOpenForwardTarget = { onOpenForwardTargets(ForwardTargetRequest(listOf(it), merged = false)) },
                            onOpenUserProfile = onOpenUserProfile,
                            onOpenContextMenu = { menuAnchor = it },
                            onDoubleClickReply = { startReplyInRoom(it) },
                            onAutoRenewImage = { targetMsg ->
                                if (targetMsg.id.isNotBlank() && targetMsg.id !in autoRenewedMsgIds) {
                                    autoRenewedMsgIds.add(targetMsg.id)
                                    store.renewMessage(room.roomId, targetMsg)
                                }
                            },
                            onAutoRenewReplyImage = { targetMsg ->
                                if (targetMsg.id.isNotBlank() && targetMsg.id !in autoRenewedReplyMsgIds) {
                                    autoRenewedReplyMsgIds.add(targetMsg.id)
                                    store.renewReplyImage(room.roomId, targetMsg.id)
                                }
                            },
                            onViewCardSource = { targetMsg ->
                                viewingCardSource = targetMsg.code
                            },
                            onHandleActionUrl = { msg, rawUrl -> handleMessageActionUrl(msg, rawUrl) },
                            onReEditRecalled = { targetMsg ->
                                reEditSeq += 1
                                reEditRequest = reEditSeq.toLong() to targetMsg
                            },
                            onPreviewMessageImage = { targetMsg, tappedFile, isSticker ->
                                val (urls, idx) = buildRoomGalleryUrls(
                                    messages = messages,
                                    targetMessage = targetMsg,
                                    tappedFile = tappedFile,
                                    isSticker = isSticker,
                                )
                                onOpenImageViewer(urls, idx)
                            },
                        )
                    }
                }

                if (windowState.isLoadingOlder || store.loadingHistoryRoomId == room.roomId) {
                    item(key = "loading_older") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "正在加载更早消息…",
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                    }
                } else if (windowState.hasMoreOlder && messages.isNotEmpty()) {
                    item(key = "load_older_btn") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "点击加载更早消息",
                                fontSize = 11.sp,
                                color = liuli.brand,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(liuli.acrylicBase.copy(alpha = 0.65f))
                                    .clickable {
                                        store.loadOlderMessages(
                                            roomId = room.roomId,
                                            viewportNewestChronoIndex = newestVisibleChronoIndex.takeIf { it >= 0 },
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                } else if (!windowState.isInitialLoading) {
                    val isFetchingCloud = room.roomId in store.fetchingCloudHistoryRoomIds
                    item(key = "cloud_backfill_btn") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = when {
                                    isFetchingCloud -> "正在从云端补拉历史…"
                                    messages.isNotEmpty() -> "从 QQ 云端补拉更早历史"
                                    else -> "补拉 QQ 云端历史"
                                },
                                fontSize = 11.sp,
                                color = if (isFetchingCloud) liuli.onGlassSecondary else liuli.brand,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(liuli.acrylicBase.copy(alpha = 0.65f))
                                    .clickable(enabled = !isFetchingCloud) {
                                        store.fetchRoomCloudHistory(
                                            roomId = room.roomId,
                                            mode = if (messages.isNotEmpty()) {
                                                CloudHistoryFetchMode.OLDER_FROM_EARLIEST
                                            } else {
                                                CloudHistoryFetchMode.LATEST
                                            },
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            } // 结束消息列表 .layerBackdrop(chatContentBackdrop) 容器

            // 第二层：仅对消息内容本身在顶/底边缘叠加模糊过渡（空白壁纸透明，无矩形边界）
            if (useFrostedGlass && chatContentBackdrop != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topFadeHeightDp)
                        .chatMessageEdgeBlurOverlay(
                            contentBackdrop = chatContentBackdrop,
                            fromTop = true,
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
                        ),
                )
            } else if (useLiquidGlass && liquidChatContentBackdrop != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topFadeHeightDp)
                        .liquidChatMessageEdgeBlurOverlay(
                            contentBackdrop = liquidChatContentBackdrop,
                            fromTop = true,
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(bottomFadeHeightDp)
                        .liquidChatMessageEdgeBlurOverlay(
                            contentBackdrop = liquidChatContentBackdrop,
                            fromTop = false,
                        ),
                )
            }

            // 第三层：悬浮控件、顶栏与底栏（置于 .layerBackdrop(chatContentBackdrop) 之外避免递归）
            CompositionLocalProvider(
                LocalBackdrop provides chatOverlayBackdrop,
                LocalLiquidBackdrop provides liquidChatOverlayBackdrop,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topOverlayHeightDp, bottom = bottomOverlayHeightDp),
                ) {
                    DesktopVerticalScrollbarOverlay(
                        listState = listState,
                        reverseLayout = true,
                    )
                }

                // 顶部未读定位横幅与 @提及 跳转横幅
                val remainingUnread = unreadTrackerVersion.let {
                    unreadTracker.peekRemaining(
                        messages,
                        if (oldestVisibleChronoIndex >= 0) oldestVisibleChronoIndex else 0,
                    )
                }
                val unreadBannerText = unreadTracker.formatBannerText(remainingUnread)
                val mentionDirection = mentionTrackerVersion.let {
                    mentionTracker.resolveDirection(
                        displayedMessages = messages,
                        firstVisibleMessageIndex = oldestVisibleChronoIndex,
                        lastVisibleMessageIndex = newestVisibleChronoIndex,
                        hasMoreNewer = windowState.hasMoreNewer,
                    )
                }
                val mentionBannerText = if (room.isGroup) {
                    mentionTracker.formatBannerText(
                        direction = mentionDirection,
                        isLoading = isJumpingToMention,
                    )
                } else {
                    null
                }
                if (unreadBannerText != null || mentionBannerText != null) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = topOverlayHeightDp + 10.dp, end = 16.dp),
                    ) {
                        if (unreadBannerText != null) {
                            GlassPanel(
                                role = GlassPanelRole.CAPSULE,
                                elevated = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.clickable {
                                    unreadTracker.resolveTargetMessageId(messages)?.let { tid ->
                                        jumpToMessage(tid)
                                    }
                                    unreadTracker.dismiss()
                                    unreadTrackerVersion++
                                    store.dismissRoomUnreadBanner(room.roomId)
                                },
                            ) {
                                Text(
                                    text = unreadBannerText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = liuli.brand,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }

                        if (mentionBannerText != null) {
                            val mentionAccentColor = if (mentionTracker.hasAnyDirectMe) {
                                liuli.mentionAtMeFg
                            } else {
                                liuli.brand
                            }
                            GlassPanel(
                                role = GlassPanelRole.CAPSULE,
                                elevated = true,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        start = 12.dp,
                                        end = if (isJumpingToMention) 12.dp else 6.dp,
                                        top = 5.dp,
                                        bottom = 5.dp,
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = mentionBannerText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = mentionAccentColor,
                                        modifier = Modifier.clickable(enabled = !isJumpingToMention) {
                                            jumpToNextMention()
                                        },
                                    )
                                    if (!isJumpingToMention) {
                                        Text(
                                            text = "×",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = liuli.onGlassSecondary,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable {
                                                    mentionTracker.dismissAll()
                                                    mentionTrackerVersion++
                                                    store.dismissRoomEntryMention(room.roomId)
                                                }
                                                .padding(horizontal = 4.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 右下角回底 / 返回跳转浮钮
                val badgeText = jumpStateVersion.let {
                    jumpNavigator.formatBadgeText(windowState.deferredIncomingCount)
                }
                if (!isAtBottom || jumpNavigator.hasJumpBack || windowState.hasMoreNewer) {
                    GlassPanel(
                        role = GlassPanelRole.CAPSULE,
                        elevated = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = bottomOverlayHeightDp + 10.dp)
                            .clickable { jumpBackOrBottom() },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = when {
                                    jumpNavigator.jumpDepth > 1 -> "↩ 返回 (${jumpNavigator.jumpDepth})"
                                    jumpNavigator.hasJumpBack -> "↩ 返回"
                                    else -> "↓ 回到底部"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = liuli.onGlass,
                            )
                            if (badgeText != null && !badgeText.startsWith("↩")) {
                                Text(
                                    text = badgeText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = liuli.brand,
                                )
                            }
                        }
                    }
                }

                // 贴纸表情面板浮层
                val maxStickerPanelHeightDp = computeDesktopMaxEmojiPanelHeightDp(messageViewportHeightDp)
                val maxStickerPanelWidthDp = computeDesktopMaxEmojiPanelWidthDp(messageViewportWidthDp)
                WarmAnimatedDesktopStickerPanelHost(
                    visible = showStickerPanel,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, end = 10.dp, bottom = bottomOverlayHeightDp + 6.dp),
                ) {
                    stickerPanelContent(
                        { faceToken ->
                            insertSeq += 1
                            insertFaceRequest = insertSeq.toLong() to faceToken
                        },
                        { backspaceSeq += 1 },
                        { onSetShowStickerPanel(false) },
                        maxStickerPanelHeightDp,
                        maxStickerPanelWidthDp,
                    )
                }

                // 顶部透明标题栏、会话搜索条与语音播放条
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            val h = with(density) { size.height.toDp() }
                            if (h > 0.dp) topOverlayHeightDp = h
                        }
                        .padding(top = topSafeInsetDp),
                ) {
                    TransparentChatHeader(
                        room = room,
                        titleBarMode = store.prefsState.titleBarMode,
                        isRightPanelExpanded = isRightPanelExpanded,
                        onToggleMaximize = onToggleWindowMaximize,
                        onRestoreBeforeDrag = onRestoreBeforeDrag,
                        onOpenRoomProfile = {
                            if (!room.isGroup) {
                                onOpenUserProfile(
                                    UserProfileTarget(
                                        userId = room.roomId,
                                        nameHint = room.roomName,
                                    ),
                                )
                            } else {
                                onOpenGroupProfile(room.roomId)
                            }
                        },
                        onToggleSearch = { onSetShowSessionSearch(!showSessionSearch) },
                        onOpenGroupManagement = { onOpenGroupManagement(room.roomId) },
                        onOpenGroupAnnouncements = { onOpenGroupAnnouncements(room.roomId) },
                        onOpenGroupEssence = { onOpenGroupEssence(room.roomId) },
                        onOpenGroupAlbum = { onOpenGroupAlbum(room.roomId) },
                        onOpenGroupFiles = { onOpenGroupFiles(room.roomId) },
                        onToggleRightPanel = onToggleRightPanel,
                    )

                    AnimatedVisibility(visible = showSessionSearch) {
                        SessionSearchBar(
                            query = searchQuery,
                            onQueryChange = { q ->
                                searchQuery = q
                                searchCursorIdx = 0
                                if (q.isNotBlank()) {
                                    store.searchMessagesRemote(room.roomId, q)
                                } else {
                                    store.clearRemoteSearch()
                                }
                            },
                            results = store.remoteSearchResults.orEmpty(),
                            currentIndex = searchCursorIdx,
                            isSearching = store.isSearchingRemote,
                            onStepResult = { delta ->
                                val list = store.remoteSearchResults.orEmpty()
                                if (list.isNotEmpty()) {
                                    val nextIdx = (searchCursorIdx + delta).coerceIn(0, list.lastIndex)
                                    searchCursorIdx = nextIdx
                                    jumpToMessage(list[nextIdx].id)
                                }
                            },
                            onClose = {
                                onSetShowSessionSearch(false)
                                store.clearRemoteSearch()
                            },
                        )
                    }

                    AnimatedVisibility(visible = activeVoiceId != null && !DesktopVoicePlaybackController.isPreviewMode) {
                        VoicePlaybackTopBar(
                            senderName = DesktopVoicePlaybackController.activeSenderName,
                            isPlaying = DesktopVoicePlaybackController.isPlaying,
                            currentPositionMs = DesktopVoicePlaybackController.currentPositionMs,
                            durationMs = DesktopVoicePlaybackController.durationMs,
                            progress = DesktopVoicePlaybackController.progress,
                            playbackSpeed = DesktopVoicePlaybackController.playbackSpeed,
                            onTogglePlayPause = {
                                if (DesktopVoicePlaybackController.isPlaying) {
                                    DesktopVoicePlaybackController.pause()
                                } else {
                                    DesktopVoicePlaybackController.resume()
                                }
                            },
                            onCycleSpeed = {
                                val nextSpeed = VoicePlaybackSpeed.fromRate(DesktopVoicePlaybackController.playbackSpeed).next().rate
                                DesktopVoicePlaybackController.setSpeed(nextSpeed)
                                store.setVoicePlaybackSpeed(nextSpeed)
                            },
                            onJumpToMessage = {
                                val targetRoom = DesktopVoicePlaybackController.activeRoomId
                                val targetMsg = DesktopVoicePlaybackController.activeMessageId
                                if (targetRoom != null && targetMsg != null) {
                                    if (targetRoom == room.roomId) {
                                        jumpToMessage(targetMsg)
                                    } else {
                                        store.openRoomAndJumpToMessage(targetRoom, targetMsg)
                                    }
                                }
                            },
                            onClose = { DesktopVoicePlaybackController.stop() },
                        )
                    }

                    val activeRoomProgress = store.roomHistoryProgressByRoom[room.roomId]
                    val isFetchingRoomCloud = if (store.supportsBridgeHistorySyncProgress) {
                        activeRoomProgress?.active == true && activeRoomProgress.fetchedCount > 0
                    } else {
                        room.roomId in store.fetchingCloudHistoryRoomIds
                    }
                    AnimatedVisibility(visible = isFetchingRoomCloud) {
                        val progressText = if (activeRoomProgress != null && activeRoomProgress.pages > 0) {
                            "正在拉取云端历史 · 新增 ${activeRoomProgress.fetchedCount} 条 (第 ${activeRoomProgress.pages} 页)"
                        } else {
                            "正在拉取云端历史…"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            GlassPanel(
                                role = GlassPanelRole.CAPSULE,
                                elevated = true,
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MediaLoadingSpinner(
                                        size = 15.dp,
                                        strokeWidth = 2.dp,
                                        showBackdrop = false,
                                        ringColor = liuli.brand,
                                        trackColor = liuli.brand.copy(alpha = 0.2f),
                                    )
                                    Text(
                                        text = progressText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (store.supportsBridgeHistorySyncProgress) {
                                        Text(
                                            text = "停止",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = liuli.brand,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { store.stopRoomCloudHistory(room.roomId) }
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 底部多选操作栏 / 悬浮输入胶囊
                val dragController = LocalDesktopDragController.current
                LaunchedEffect(selectionMode, dragController) {
                    if (selectionMode) {
                        dragController?.updateComposerDropTarget(null, acceptsDrop = false)
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            val h = with(density) { size.height.toDp() }
                            if (h > 0.dp) bottomOverlayHeightDp = h
                        }
                        .padding(bottom = bottomSafeInsetDp),
                ) {
                    if (selectionMode) {
                        GlassPanel(
                            shape = RoundedCornerShape(14.dp),
                            elevated = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "已选择 ${selectedIds.size} 条消息",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = liuli.onGlass,
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    TextButton(
                                        text = "取消",
                                        onClick = {
                                            selectionMode = false
                                            selectedIds.clear()
                                        },
                                    )
                                    TextButton(
                                        text = "生成截图",
                                        enabled = selectedIds.isNotEmpty(),
                                        onClick = {
                                            val chosen = messages.filter { it.id in selectedIds }
                                            if (chosen.isNotEmpty()) {
                                                pendingScreenshotMessages = chosen
                                            }
                                        },
                                    )
                                    TextButton(
                                        text = "转发",
                                        enabled = selectedIds.isNotEmpty(),
                                        onClick = {
                                            val chosen = messages.filter { it.id in selectedIds }
                                            if (chosen.isNotEmpty()) {
                                                onOpenForwardTargets(ForwardTargetRequest(chosen, merged = false))
                                            }
                                            selectionMode = false
                                            selectedIds.clear()
                                        },
                                    )
                                    TextButton(
                                        text = "删除",
                                        colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
                                        enabled = selectedIds.isNotEmpty(),
                                        onClick = {
                                            val chosen = messages.filter { it.id in selectedIds }
                                            if (chosen.isNotEmpty()) {
                                                pendingDeleteMessages = chosen
                                            }
                                        },
                                    )
                                    TextButton(
                                        text = "合并转发",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        enabled = selectedIds.isNotEmpty(),
                                        onClick = {
                                            val chosen = messages.filter { it.id in selectedIds }
                                            if (chosen.isNotEmpty()) {
                                                onOpenForwardTargets(ForwardTargetRequest(chosen, merged = true))
                                            }
                                            selectionMode = false
                                            selectedIds.clear()
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        ChatComposer(
                            store = store,
                            room = room,
                            messages = messages,
                            pendingAttachments = pendingAttachments,
                            showStickerPanel = showStickerPanel,
                            onToggleStickerPanel = { onSetShowStickerPanel(!showStickerPanel) },
                            externalInsertRequest = insertFaceRequest,
                            onConsumeExternalInsert = { seq ->
                                if (insertFaceRequest?.first == seq) {
                                    insertFaceRequest = null
                                }
                            },
                            externalBackspaceRequest = backspaceSeq.toLong(),
                            onConsumeExternalBackspace = { seq ->
                                if (backspaceSeq.toLong() == seq) {
                                    backspaceSeq = 0
                                }
                            },
                            externalReplaceDraftRequest = replaceDraftRequest,
                            onConsumeExternalReplaceDraft = { seq ->
                                if (replaceDraftRequest?.first == seq) {
                                    replaceDraftRequest = null
                                }
                            },
                            externalMentionRequest = externalMentionRequest,
                            onConsumeExternalMention = onConsumeExternalMention,
                            externalReEditRequest = reEditRequest,
                            onConsumeExternalReEdit = { seq ->
                                if (reEditRequest?.first == seq) {
                                    reEditRequest = null
                                }
                            },
                            externalDropTextRequest = externalDropTextRequest,
                            onConsumeExternalDropText = onConsumeExternalDropText,
                            externalFocusRequest = focusComposerRequest,
                            canAutoFocus = canAutoFocusComposer &&
                                !selectionMode &&
                                pendingScreenshotMessages == null &&
                                pendingDeleteMessages == null &&
                                menuAnchor == null &&
                                senderHistoryTarget == null &&
                                viewingCardSource == null &&
                                pendingSaveStickerTarget == null,
                            onJumpToReply = { jumpToMessage(it) },
                            onHighlightReplyTarget = { highlightReplyTarget(it) },
                            onPreviewImages = onOpenImageViewer,
                            onPreviewVideo = onOpenVideoViewer,
                            transitionController = transitionController,
                            modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = 4.dp),
                        )
                    }
                }
            }
        }

        MessageEnterTransitionOverlay(
            controller = transitionController,
            fontFamily = im.yunluo7.hikaria.ui.theme.LocalLiuliFontFamily.current,
            targetTextContent = { body, color ->
                DesktopRichMessageText(
                    displayBody = body,
                    textColor = color,
                    linkColor = color,
                    selfUin = store.selfAccount?.uin ?: 0L,
                    roomId = room.roomId,
                    selectionMode = true,
                    onToggleSelect = {},
                    onOpenLink = {},
                    onOpenUserProfile = {},
                )
            },
            sendIconContent = { tint ->
                Icon(
                    imageVector = MiuixIcons.Send,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            },
        )

        MessageDissolveOverlay(controller = dissolveController)

        LaunchedEffect(menuAnchor?.message?.id, room.roomId, selfGroupRole) {
            val anchorMsg = menuAnchor?.message
            if (anchorMsg != null && GroupManagementPolicy.canManageEssence(room.isGroup, anchorMsg, selfGroupRole)) {
                store.ensureGroupEssenceIndexLoaded(room.roomId)
            }
        }

        DesktopMessageContextMenu(
            anchor = menuAnchor,
            isGroup = room.isGroup,
            antiRecallEnabled = store.prefsState.antiRecallEnabled,
            canSetMessageReaction = store.canSetMessageReaction,
            recentReactionKeys = store.prefsState.recentReactionKeys,
            selfRole = selfGroupRole,
            groupMembersById = groupMembersById,
            resolveEssenceState = { msg ->
                GroupManagementPolicy.resolveMessageEssenceState(room.roomId, msg, roomEssenceIndex)
            },
            onDismiss = { menuAnchor = null },
            onReact = { msg, choice ->
                menuAnchor = null
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                store.toggleReaction(targetRoomId, msg.id, choice)
            },
            onReply = { msg ->
                menuAnchor = null
                startReplyInRoom(msg)
            },
            onMention = { msg ->
                menuAnchor = null
                if (selectionMode) {
                    selectionMode = false
                    selectedIds.clear()
                }
                onMentionMember(resolveMentionTargetFromMessage(msg, groupMembersById))
            },
            onRepeat = { msg ->
                menuAnchor = null
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                store.repeatMessage(targetRoomId, msg)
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
            onCopyImage = { msg ->
                menuAnchor = null
                val firstImg = msg.files.firstOrNull { it.isImage && it.url.isNotBlank() }
                if (firstImg != null) {
                    val isSticker = msg.files.isNotEmpty() &&
                        msg.files.all { it.isImage && MessageVisualClassifier.isDeclaredSticker(it) }
                    scope.launch {
                        val bytes = if (firstImg.url.startsWith("file://")) {
                            withContext(Dispatchers.IO) {
                                val path = DesktopPlatform.fileUriToPath(firstImg.url)
                                    ?: firstImg.url.removePrefix("file://")
                                java.io.File(path).takeIf { it.exists() && it.isFile }?.readBytes()
                            }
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
                                withContext(Dispatchers.IO) { resolved.readBytes() }
                            } else {
                                null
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
                    val file = mediaCache?.downloadAndCache(
                        cacheKey = key,
                        roomId = msg.roomId,
                        messageId = msg.id,
                        category = MediaCacheCategory.PHOTOS,
                        url = firstImg.url,
                        suggestedName = firstImg.name,
                        mimeType = firstImg.type,
                    )?.getOrNull()
                    if (file != null && file.exists()) {
                        val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                        val rawName = firstImg.name?.takeIf { it.isNotBlank() }
                        val defaultName = if (rawName != null && rawName.contains('.')) {
                            rawName
                        } else {
                            val ext = detectImageExtension(bytes)
                            "${rawName ?: "hikaria_${System.currentTimeMillis()}"}.$ext"
                        }
                        DesktopPlatform.saveBytesToFile(defaultName, bytes)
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
                val cached = mediaCache?.getCachedFile(key, touchAccess = false)
                pendingSaveStickerTarget = Triple(firstImg.url, firstImg.name, cached)
            },
            onOpenFile = { msg, file ->
                menuAnchor = null
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                store.downloadAndOpenFile(targetRoomId, msg.id, file) { localFile, _ ->
                    if (!DesktopPlatform.openFileWithSystem(localFile)) {
                        DesktopPlatform.openDirectoryInFileManager(localFile)
                    }
                }
            },
            onSaveFileAs = { msg, file ->
                menuAnchor = null
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                store.downloadAndOpenFile(targetRoomId, msg.id, file) { localFile, _ ->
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
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                val cached = resolveCachedMessageFile(mediaCache, targetRoomId, msg.id, file)
                if (cached != null && cached.exists()) {
                    DesktopPlatform.openDirectoryInFileManager(cached)
                } else {
                    store.emitLocalToast("文件尚未缓存到本地")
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
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                store.resolveFileDownloadUrl(targetRoomId, msg.id, file) { resolvedUrl ->
                    if (DesktopPlatform.copyTextToClipboard(resolvedUrl)) {
                        store.emitLocalToast("已复制文件链接")
                    }
                }
            },
            isFileCached = { msg, file ->
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                resolveCachedMessageFile(mediaCache, targetRoomId, msg.id, file) != null
            },
            onPlayVideoInternal = { msg ->
                menuAnchor = null
                val firstVid = msg.files.firstOrNull { it.isVideo } ?: return@DesktopMessageContextMenu
                onOpenVideoViewer(DesktopVideoViewerTarget(room.roomId, msg.id, firstVid))
            },
            onPlayVideoExternal = { msg ->
                menuAnchor = null
                val firstVid = msg.files.firstOrNull { it.isVideo } ?: return@DesktopMessageContextMenu
                scope.launch {
                    store.resolveAndCacheVideoFile(room.roomId, msg.id, firstVid)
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
                    store.resolveAndCacheVideoFile(room.roomId, msg.id, firstVid)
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
                val key = MediaCacheKey.forMessageFile(room.roomId, msg.id, firstVid)
                val cached = mediaCache?.getCachedOriginalFile(key, firstVid.url, touchAccess = false)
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
                    val key = MediaCacheKey.forMessageFile(room.roomId, msg.id, firstVid)
                    mediaCache?.getCachedOriginalFile(key, firstVid.url, touchAccess = false)?.exists() == true
                }
            },
            onForward = { msg ->
                menuAnchor = null
                onOpenForwardTargets(ForwardTargetRequest(listOf(msg), merged = false))
            },
            onMultiSelect = { msg ->
                menuAnchor = null
                selectionMode = true
                if (msg.id !in selectedIds) selectedIds.add(msg.id)
            },
            onFilterBySender = { msg ->
                menuAnchor = null
                senderHistoryTarget = msg.senderId to msg.username
            },
            onViewCardSource = { msg ->
                menuAnchor = null
                viewingCardSource = msg.code
            },
            onRecall = { msg ->
                menuAnchor = null
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                store.recallMessage(targetRoomId, msg.id)
            },
            onDelete = { msg ->
                menuAnchor = null
                pendingDeleteMessages = listOf(msg)
            },
            onSetEssence = { msg, isSet ->
                menuAnchor = null
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                scope.launch {
                    store.setGroupEssence(targetRoomId, msg.id, isSet)
                }
            },
            onRetryPending = { msg ->
                menuAnchor = null
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                store.retryPendingMessage(targetRoomId, msg.id)
            },
            onDeletePending = { msg ->
                menuAnchor = null
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                store.deletePendingMessage(targetRoomId, msg.id)
            },
            onCancelPending = { msg ->
                menuAnchor = null
                val targetRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                store.cancelPendingMessage(targetRoomId, msg.id)
            },
        )

        senderHistoryTarget?.let { (senderId, senderName) ->
            DesktopSenderMessagesDialog(
                roomId = room.roomId,
                senderId = senderId,
                senderName = senderName,
                store = store,
                onLocateMessage = { jumpToMessage(it) },
                onDismiss = { senderHistoryTarget = null },
            )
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

        pendingScreenshotMessages?.takeIf { it.isNotEmpty() }?.let { chosen ->
            ChatScreenshotDialog(
                room = room,
                messages = chosen,
                allMessagesById = roomMessagesById,
                groupMembersById = groupMembersById,
                store = store,
                onDismiss = { exported ->
                    pendingScreenshotMessages = null
                    if (exported) {
                        selectionMode = false
                        selectedIds.clear()
                    }
                },
            )
        }

        pendingDeleteMessages?.let { targets ->
            val count = targets.size
            DesktopModalDialog(
                title = "删除消息",
                subtitle = if (count == 1) {
                    "确定删除这条消息吗？删除后将从本地和服务端记录中彻底移除且无法恢复（不会撤回对方已收到的消息）。"
                } else {
                    "确定删除选中的 $count 条消息吗？删除后将从本地和服务端记录中彻底移除且无法恢复（不会撤回对方已收到的消息）。"
                },
                onDismiss = { pendingDeleteMessages = null },
                width = 380.dp,
                footer = {
                    TextButton(
                        text = "取消",
                        onClick = { pendingDeleteMessages = null },
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        text = "删除",
                        colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
                        onClick = {
                            pendingDeleteMessages = null
                            selectionMode = false
                            selectedIds.clear()
                            val ids = targets.map { it.id }.filter { it.isNotBlank() }.distinct()
                            val keys = targets.map { store.stableMessageKey(it) }.filter { it.isNotBlank() }.distinct()
                            val densityPx = density.density
                            scope.launch {
                                dissolveController.dissolveAndCommit(keys, densityPx) {
                                    store.removeMessages(room.roomId, ids)
                                }
                            }
                        },
                    )
                },
            ) {}
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun WindowScope.TransparentChatHeader(
    room: Room?,
    titleBarMode: WindowTitleBarMode,
    isRightPanelExpanded: Boolean,
    onToggleMaximize: () -> Unit,
    onRestoreBeforeDrag: () -> Unit,
    onOpenRoomProfile: () -> Unit = {},
    onToggleSearch: () -> Unit,
    onOpenGroupManagement: () -> Unit,
    onOpenGroupAnnouncements: () -> Unit,
    onOpenGroupEssence: () -> Unit,
    onOpenGroupAlbum: () -> Unit,
    onOpenGroupFiles: () -> Unit,
    onToggleRightPanel: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val isCustomTitleBar = titleBarMode != WindowTitleBarMode.NATIVE || DesktopPlatform.isMacOs()
    val pillShape = RoundedCornerShape(24.dp)
    val outerEndPadding = if (titleBarMode == WindowTitleBarMode.PINNED_BUTTONS && !isRightPanelExpanded) 124.dp else 10.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = outerEndPadding, top = 4.dp, bottom = 4.dp),
    ) {
        GlassPanel(
            role = GlassPanelRole.CAPSULE,
            shape = pillShape,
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (room != null) {
                        var titleHovered by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HikariaWindowDragArea(
                                enabled = isCustomTitleBar,
                                onClick = onOpenRoomProfile,
                                onRestoreBeforeDrag = onRestoreBeforeDrag,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (titleHovered) liuli.onGlass.copy(alpha = 0.08f) else Color.Transparent)
                                    .onPointerEvent(PointerEventType.Enter) { titleHovered = true }
                                    .onPointerEvent(PointerEventType.Exit) { titleHovered = false }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(start = 2.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ChatAvatar(
                                        id = room.roomId,
                                        name = room.roomName,
                                        isGroup = room.isGroup,
                                        size = 34.dp,
                                        online = room.online,
                                    )
                                    Spacer(modifier = Modifier.width(9.dp))
                                    Column {
                                        Text(
                                            text = room.roomName.ifBlank { room.roomId.toString() },
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = liuli.onGlass,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sub = if (room.isGroup) {
                                            if (room.memberCount > 0) "${room.memberCount} 名成员" else "群聊"
                                        } else {
                                            when (room.online) {
                                                true -> "在线"
                                                false -> "离线"
                                                null -> "私聊"
                                            }
                                        }
                                        Text(
                                            text = sub,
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
                            if (room.isGroup) {
                                HeaderGhostButton(
                                    icon = MiuixIcons.Tune,
                                    contentDescription = "群管理",
                                    onClick = onOpenGroupManagement,
                                )
                                HeaderGhostButton(
                                    icon = MiuixIcons.Info,
                                    contentDescription = "群公告",
                                    onClick = onOpenGroupAnnouncements,
                                )
                                HeaderGhostButton(
                                    icon = MiuixIcons.Favorites,
                                    contentDescription = "群精华",
                                    onClick = onOpenGroupEssence,
                                )
                                HeaderGhostButton(
                                    icon = MiuixIcons.Image,
                                    contentDescription = "群相册",
                                    onClick = onOpenGroupAlbum,
                                )
                                HeaderGhostButton(
                                    icon = MiuixIcons.Folder,
                                    contentDescription = "群文件",
                                    onClick = onOpenGroupFiles,
                                )
                            }
                            HeaderGhostButton(
                                icon = MiuixIcons.Search,
                                contentDescription = "搜索本会话 (${DesktopPlatform.shortcutLabel("F")})",
                                onClick = onToggleSearch,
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
                    } else {
                        Text(
                            text = "Hikaria 琉光",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.onGlass,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun HeaderGhostButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val bg = when {
        active -> liuli.brand.copy(alpha = 0.20f)
        hovered -> liuli.brand.copy(alpha = 0.14f)
        else -> liuli.onGlass.copy(alpha = if (liuli.isDark) 0.08f else 0.06f)
    }
    val borderColor = if (active || hovered) liuli.brand.copy(alpha = 0.35f) else liuli.hairline
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(bg)
            .border(0.6.dp, borderColor, CircleShape)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active || hovered) liuli.brand else liuli.onGlass,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun SessionSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<Message>,
    currentIndex: Int,
    isSearching: Boolean,
    onStepResult: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    GlassPanel(
        shape = RoundedCornerShape(12.dp),
        elevated = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DesktopSearchField(
                query = query,
                onQueryChange = onQueryChange,
                placeholder = "搜索本会话聊天记录…",
                autoFocus = true,
                modifier = Modifier.weight(1f),
            )
            val statusText = when {
                isSearching -> "搜索中…"
                query.isBlank() -> ""
                results.isEmpty() -> "0 条"
                else -> "${currentIndex + 1}/${results.size}"
            }
            if (statusText.isNotEmpty()) {
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    color = liuli.onGlassSecondary,
                )
            }
            if (results.isNotEmpty()) {
                TextButton(text = "上一条", onClick = { onStepResult(-1) })
                TextButton(text = "下一条", onClick = { onStepResult(1) })
            }
            Icon(
                imageVector = MiuixIcons.Close,
                contentDescription = "关闭搜索",
                tint = liuli.onGlassSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onClose),
            )
        }
    }
}

internal object MessageDayLabelFormatter {
    private const val MILLIS_PER_DAY = 86_400_000L
    private val sameYearFormatter = DateTimeFormatter.ofPattern("M月d日", Locale.getDefault())
    private val otherYearFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.getDefault())
    private val labelCache = ConcurrentHashMap<Long, String>()

    private val systemZone: ZoneId by lazy(LazyThreadSafetyMode.NONE) { ZoneId.systemDefault() }

    @Volatile
    private var cachedTodayEpochDay: Long = Long.MIN_VALUE

    private fun epochDayFor(timeMs: Long): Long {
        val tzOffset = systemZone.rules.getOffset(Instant.ofEpochMilli(timeMs)).totalSeconds * 1000L
        return Math.floorDiv(timeMs + tzOffset, MILLIS_PER_DAY)
    }

    fun dayKey(message: Message): Long {
        if (message.time <= 0L) return Long.MIN_VALUE
        return epochDayFor(message.time)
    }

    fun formatLabel(message: Message): String {
        if (message.time <= 0L) return message.date.trim()
        val nowMs = System.currentTimeMillis()
        val todayDay = epochDayFor(nowMs)
        if (cachedTodayEpochDay != todayDay) {
            labelCache.clear()
            cachedTodayEpochDay = todayDay
        }
        val msgDay = epochDayFor(message.time)
        if (msgDay == todayDay) return "今天"
        if (msgDay == todayDay - 1L) return "昨天"
        return labelCache.getOrPut(msgDay) {
            val zone = ZoneId.systemDefault()
            val msgDate = Instant.ofEpochMilli(message.time).atZone(zone).toLocalDate()
            val nowYear = Instant.ofEpochMilli(nowMs).atZone(zone).year
            val formatter = if (msgDate.year == nowYear) sameYearFormatter else otherYearFormatter
            msgDate.format(formatter)
        }
    }
}

@Composable
private fun WarmAnimatedDesktopStickerPanelHost(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var hasMounted by remember { mutableStateOf(visible) }
    var isInLayout by remember { mutableStateOf(visible) }
    val panelProgress = remember { Animatable(if (visible) 1f else 0f) }
    val effectiveMounted = hasMounted || visible
    val effectiveInLayout = isInLayout || visible

    SideEffect {
        if (visible && !hasMounted) {
            hasMounted = true
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            isInLayout = true
            withFrameNanos { }
            panelProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 180, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
            )
        } else if (hasMounted) {
            panelProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 130, easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)),
            )
            isInLayout = false
        }
    }

    if (effectiveMounted) {
        Layout(
            modifier = modifier,
            content = {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            val p = panelProgress.value
                            alpha = p
                            translationY = 12.dp.toPx() * (1f - p)
                            val scale = 0.97f + 0.03f * p
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.15f, 1f)
                        }
                        .then(
                            if (visible) {
                                Modifier
                            } else {
                                // 面板退场动画期间拦截指针事件，避免误触正在淡出的面板
                                Modifier.pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            },
                        ),
                ) {
                    content()
                }
            },
        ) { measurables, constraints ->
            if (!effectiveInLayout) {
                layout(0, 0) {}
            } else {
                val measurable = measurables.firstOrNull()
                if (measurable == null) {
                    layout(0, 0) {}
                } else {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                }
            }
        }
    }
}
