// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import top.yukonga.miuix.kmp.icon.extended.Send
import im.yunluo7.hikaria.ui.animation.ComposerDropletStyle
import im.yunluo7.hikaria.ui.animation.ComposerDropletVisibility
import im.yunluo7.hikaria.ui.animation.ComposerListDisplacement
import im.yunluo7.hikaria.ui.animation.ComposerPanelDisplacementHandle
import im.yunluo7.hikaria.ui.animation.ComposerPanelDisplacementSlice
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletAdhesionState
import im.yunluo7.hikaria.ui.animation.DropletExpandDirection
import im.yunluo7.hikaria.ui.animation.WarmDropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.dropletAnchorButton
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.animation.MessageDissolveController
import im.yunluo7.hikaria.ui.animation.MessageDissolveOverlay
import im.yunluo7.hikaria.ui.animation.MessageSendTransitionSpec
import im.yunluo7.hikaria.ui.animation.MessageEnterTransitionOverlay
import im.yunluo7.hikaria.ui.animation.MessageEnterTransitionController
import im.yunluo7.hikaria.ui.animation.messageDissolveCapture
import im.yunluo7.hikaria.ui.animation.messageDissolveReplacementReveal
import im.yunluo7.hikaria.ui.menu.MessageFocusController
import im.yunluo7.hikaria.ui.menu.rememberMessageFocusController
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onPlaced
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ui.components.AiAssistantEmptyWelcomeCard
import im.yunluo7.hikaria.ui.components.AiAssistantGeneratingBar
import im.yunluo7.hikaria.ui.components.AiAssistantMessageBridge
import im.yunluo7.hikaria.ui.components.HikariaWindowDragArea
import im.yunluo7.hikaria.ui.components.LocalAiAssistantMessageBridge
import im.yunluo7.hikaria.ui.dialogs.AiMessageSummaryDialog
import im.yunluo7.hikaria.ui.dialogs.ChatQuoteDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopAiForwardSummaryStatusPill
import im.yunluo7.hikaria.ui.dialogs.DesktopAiSummaryStatusPill
import im.yunluo7.hikaria.ui.dialogs.ChatScreenshotDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.referentialEqualityPolicy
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
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_ROAMING
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MentionJumpDirection
import im.yunluo7.hikaria.data.MentionJumpTracker
import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.data.MultiSelectRangePolicy
import im.yunluo7.hikaria.data.RoomMessageWindow
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.ScheduledMessageFormatter
import im.yunluo7.hikaria.model.ScheduledMessageItem
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.DesktopVoicePlaybackController
import im.yunluo7.hikaria.protocol.ChatDateFormatter
import im.yunluo7.hikaria.protocol.ChatQuoteFormatter
import im.yunluo7.hikaria.protocol.CloudHistoryFetchMode
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.MediaContentHashCache
import im.yunluo7.hikaria.protocol.MessageEssenceState
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageRepeatPolicy
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.protocol.VoicePlaybackSpeed
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import im.yunluo7.hikaria.protocol.LocalMentionDisplayLookup
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.MultiSelectToHereIcon
import im.yunluo7.hikaria.ui.components.MultiSelectToHereLayoutMetrics
import im.yunluo7.hikaria.ui.components.MultiSelectToHereLineLayout
import im.yunluo7.hikaria.ui.dialogs.DesktopCardSourceDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopChatDateCalendarDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopModalDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopSaveToStickerPackDialog
import im.yunluo7.hikaria.ui.dialogs.ForwardTargetRequest
import com.kyant.backdrop.Backdrop as KyantBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop as rememberKyantCombinedBackdrop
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
import im.yunluo7.hikaria.platform.LocalWindowHibernating
import im.yunluo7.hikaria.ui.media.DesktopMediaDecodeClock
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.media.detectImageExtension
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceBytes
import im.yunluo7.hikaria.ui.media.prewarmBundledQqFaceBitmaps
import im.yunluo7.hikaria.ui.media.quantizeQqFaceDimensionPx
import androidx.compose.runtime.collectAsState
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.ui.voice.VoiceCallIcons
import im.yunluo7.hikaria.ui.voice.VoiceGroupEntrySheet
import im.yunluo7.hikaria.ui.voice.VoiceGroupOngoingBanner
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Sidebar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private val ChatRevealEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
private val ChatRevealAnimSpec = tween<Float>(durationMillis = 220, easing = ChatRevealEasing)
private val ChatMessagePlacementAnimSpec = tween<IntOffset>(
    durationMillis = MessageSendTransitionSpec.LIST_PUSH_DURATION_MS,
    easing = MessageSendTransitionSpec.DefaultInterpolator,
)
private val StickerPanelEnterSpec = tween<Float>(durationMillis = 180, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
private val StickerPanelExitSpec = tween<Float>(durationMillis = 130, easing = CubicBezierEasing(0.4f, 0f, 1f, 1f))
private val StickerPanelTransformOrigin = TransformOrigin(0.15f, 1f)

private val ChatEmptyCardShape = RoundedCornerShape(16.dp)
internal val ChatLoadButtonShape = RoundedCornerShape(8.dp)
private val ChatBannerShape = RoundedCornerShape(12.dp)
internal val ChatJumpButtonShape = RoundedCornerShape(16.dp)
private val ChatCloudPillShape = RoundedCornerShape(14.dp)
private val ChatSelectionBarShape = RoundedCornerShape(14.dp)
internal val ChatHeaderPillShape = RoundedCornerShape(24.dp)
internal val ChatHeaderTitleShape = RoundedCornerShape(18.dp)
private val ChatSearchBarShape = RoundedCornerShape(12.dp)

private data class DesktopViewportTick(
    val newestVis: Int,
    val oldestVis: Int,
    val atBottom: Boolean,
    val total: Int,
    val roomReady: Boolean,
    val isProgrammatic: Boolean,
    val hasMoreNewer: Boolean,
    val shouldLoadOlder: Boolean,
    val shouldLoadNewer: Boolean,
)

private data class FloatingDateSnapshot(
    val label: String,
    val epochDay: Long?,
) {
    companion object {
        val EMPTY = FloatingDateSnapshot("", null)
    }
}

private fun packScrollSample(
    firstVisibleIndex: Int,
    firstVisibleOffset: Int,
    isScrollInProgress: Boolean,
    extraFlag: Boolean = false,
): Long {
    val idxBits = (firstVisibleIndex.toLong() and 0x3FFFFFFFL) shl 32
    val offBits = (firstVisibleOffset.toLong() and 0x3FFFFFFFL) shl 2
    val scrollBit = if (isScrollInProgress) 1L else 0L
    val flagBit = if (extraFlag) 2L else 0L
    return idxBits or offBits or scrollBit or flagBit
}

private val DESKTOP_BOTTOM_CHROME_KEYS: Set<Any> = setOf("bottom_anchor", "load_newer")

private fun computeDesktopBottomOffset(win: RoomMessageWindow): Int =
    1 + if (win.hasMoreNewer || win.isLoadingNewer || win.newerLoadError != null) 1 else 0

private class ChatRoomScrollRefs {
    var activeScrollJob: Job? = null
    var activeScrollToken: Int = 0
    var jumpRequestSeq: Long = 0L
    var previousTailId: String? = null
    var previousTailStableKey: String? = null
    var previousLatestNonSendingId: String? = null
    var wasDetachedWindow by mutableStateOf(false)
    var wasAnchoredOnBottomChrome: Boolean = false
    var lastRealAnchorMsgId: String? = null
    var lastRealAnchorScrollOffset: Int = 0
    var knownMessageIds: Set<String> = emptySet()
    val autoRenewedMsgIds: HashSet<String> = HashSet()
    val autoRenewedReplyMsgIds: HashSet<String> = HashSet()

    fun resetDetachedAnchorTracking() {
        wasAnchoredOnBottomChrome = false
        lastRealAnchorMsgId = null
        lastRealAnchorScrollOffset = 0
    }
}

private data class DesktopMessageItemMeta(
    val stableKey: String,
    val listKey: String,
    val contentType: String,
    val showDate: Boolean,
    val nextShowsDate: Boolean,
    val dateLabel: String,
    val dayKey: Long = Long.MIN_VALUE,
    val dayLabel: String = "",
)

private fun resolveMessageContentType(
    msg: Message,
    markdownEnabled: Boolean = true,
    antiRecallEnabled: Boolean = false,
): String = when {
    msg.system -> "system"
    msg.deleted -> if (shouldRenderAsRecalledBubble(msg, antiRecallEnabled)) "recalled_bubble" else "recalled"
    !msg.code.isNullOrBlank() -> if (msg.isSelf) "self_card" else "other_card"
    msg.files.any { it.isAudio } -> if (msg.isSelf) "self_voice" else "other_voice"
    msg.files.any { it.isVideo } -> if (msg.isSelf) "self_video" else "other_video"
    msg.files.any { it.isImage } -> if (msg.isSelf) "self_image" else "other_image"
    msg.files.isNotEmpty() -> if (msg.isSelf) "self_file" else "other_file"
    markdownEnabled && MessageMarkdownParser.canRenderMessageAsMarkdown(msg, antiRecallEnabled) ->
        if (msg.isSelf) "self_markdown" else "other_markdown"
    msg.isSelf -> "self_text"
    else -> "other_text"
}

private fun formatBlankMessageFallbackBase(msg: Message): String {
    val firstFileHash = msg.files.firstOrNull()?.url?.hashCode() ?: 0
    return "blank_${msg.time}_${msg.senderId}_${msg.content.hashCode()}_$firstFileHash"
}

internal fun resolveDesktopMessageListKeys(
    messages: List<Message>,
    stableKeyProvider: (Message) -> String,
): List<String> {
    if (messages.isEmpty()) return emptyList()
    var blankBaseCounts: HashMap<String, Int>? = null
    return List(messages.size) { i ->
        val msg = messages[i]
        val stableKey = stableKeyProvider(msg)
        if (stableKey.isNotBlank()) {
            stableKey
        } else {
            val base = formatBlankMessageFallbackBase(msg)
            val counts = blankBaseCounts ?: HashMap<String, Int>(4).also { blankBaseCounts = it }
            val occ = counts[base] ?: 0
            counts[base] = occ + 1
            "${base}_$occ"
        }
    }
}

private fun buildDesktopMessageItemMetas(
    messages: List<Message>,
    store: AppStore,
    markdownEnabled: Boolean = true,
    antiRecallEnabled: Boolean = false,
): List<DesktopMessageItemMeta> {
    if (messages.isEmpty()) return emptyList()
    val size = messages.size
    val dayKeys = LongArray(size) { i -> MessageDayLabelFormatter.dayKey(messages[i]) }
    val showDates = BooleanArray(size)
    val labels = arrayOfNulls<String>(size)
    for (i in 0 until size) {
        val msg = messages[i]
        val prev = if (i > 0) messages[i - 1] else null
        val showDate = if (prev == null) {
            true
        } else if (prev.time > 0L && msg.time > 0L) {
            dayKeys[i - 1] != dayKeys[i]
        } else {
            val prevLabel = labels[i - 1] ?: MessageDayLabelFormatter.formatLabel(prev).also { labels[i - 1] = it }
            val currLabel = labels[i] ?: MessageDayLabelFormatter.formatLabel(msg).also { labels[i] = it }
            prevLabel != currLabel
        }
        showDates[i] = showDate
        if (labels[i] == null) {
            labels[i] = if (!showDate && i > 0 && labels[i - 1] != null) {
                labels[i - 1]
            } else {
                MessageDayLabelFormatter.formatLabel(msg)
            }
        }
    }
    var blankBaseCounts: HashMap<String, Int>? = null
    return List(size) { i ->
        val msg = messages[i]
        val stableKey = store.stableMessageKey(msg)
        val listKey = if (stableKey.isNotBlank()) {
            stableKey
        } else {
            val base = formatBlankMessageFallbackBase(msg)
            val counts = blankBaseCounts ?: HashMap<String, Int>(4).also { blankBaseCounts = it }
            val occ = counts[base] ?: 0
            counts[base] = occ + 1
            "${base}_$occ"
        }
        val showDate = showDates[i]
        val nextShowsDate = i + 1 < size && showDates[i + 1]
        val resolvedDayLabel = labels[i].orEmpty()
        DesktopMessageItemMeta(
            stableKey = stableKey,
            listKey = listKey,
            contentType = resolveMessageContentType(msg, markdownEnabled = markdownEnabled, antiRecallEnabled = antiRecallEnabled),
            showDate = showDate,
            nextShowsDate = nextShowsDate,
            dateLabel = if (showDate) resolvedDayLabel else "",
            dayKey = dayKeys[i],
            dayLabel = resolvedDayLabel,
        )
    }
}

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

internal const val STICKER_PANEL_IDLE_UNMOUNT_MS = 120_000L
internal const val STICKER_PANEL_PREWARM_FACE_COUNT = 64
internal const val STICKER_PANEL_PICKER_FACE_DP = 28f

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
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
    externalSenderHistoryRequest: Pair<Long, Pair<Long, String>>? = null,
    onConsumeExternalSenderHistory: (Long) -> Unit = {},
    externalDropTextRequest: ComposerTextInsertRequest? = null,
    onConsumeExternalDropText: (Long) -> Unit = {},
    focusComposerRequest: Long = 0L,
    canAutoFocusComposer: Boolean = true,
    isRightPanelExpanded: Boolean,
    onToggleRightPanel: () -> Unit,
    onToggleWindowMaximize: () -> Unit,
    onRestoreBeforeDrag: () -> Unit = {},
    onOpenGroupProfile: (Long) -> Unit = {},
    onManageGroupMember: (Long, GroupMember) -> Unit = { _, _ -> },
    onCustomMuteGroupMember: (Long, GroupMember) -> Unit = { _, _ -> },
    onOpenMediaGallery: (Long) -> Unit = {},
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onOpenVideoViewer: (DesktopVideoViewerTarget) -> Unit = {},
    onOpenForward: (ForwardCardInfo) -> Unit,
    onOpenForwardTargets: (ForwardTargetRequest) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onOpenAiSettings: () -> Unit = {},
    stickerPanelContent: @Composable (onInsertFace: (String) -> Unit, onBackspace: () -> Unit, onClose: () -> Unit, maxHeightDp: Float, maxWidthDp: Float) -> Unit,
    topSafeInsetDp: Dp = 0.dp,
    bottomSafeInsetDp: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val savedRoomAnchors = remember { HashMap<Long, RoomScrollAnchor>() }
    val messageViewportHeightDpState = remember { mutableFloatStateOf(0f) }
    val messageViewportWidthDpState = remember { mutableFloatStateOf(0f) }
    val titleBarMode by remember(store) {
        derivedStateOf { store.prefsState.titleBarMode }
    }

    if (room == null) {
        Column(modifier = modifier.fillMaxHeight().padding(top = topSafeInsetDp, bottom = bottomSafeInsetDp)) {
            TransparentChatHeader(
                room = null,
                titleBarMode = titleBarMode,
                isRightPanelExpanded = isRightPanelExpanded,
                onToggleMaximize = onToggleWindowMaximize,
                onRestoreBeforeDrag = onRestoreBeforeDrag,
                onOpenRoomProfile = {},
                onToggleSearch = {},
                onToggleRightPanel = onToggleRightPanel,
            )
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                GlassPanel(
                    shape = ChatEmptyCardShape,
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

    val currentRoom by rememberUpdatedState(room)
    val currentShowSessionSearch by rememberUpdatedState(showSessionSearch)
    val currentShowStickerPanel by rememberUpdatedState(showStickerPanel)
    val currentOnMentionMember by rememberUpdatedState(onMentionMember)
    val currentOnOpenForwardTargets by rememberUpdatedState(onOpenForwardTargets)
    val currentOnOpenImageViewer by rememberUpdatedState(onOpenImageViewer)
    val currentOnOpenVideoViewer by rememberUpdatedState(onOpenVideoViewer)
    val currentOnOpenGroupProfile by rememberUpdatedState(onOpenGroupProfile)
    val currentOnOpenUserProfile by rememberUpdatedState(onOpenUserProfile)
    val currentOnSetShowSessionSearch by rememberUpdatedState(onSetShowSessionSearch)
    val currentOnSetShowStickerPanel by rememberUpdatedState(onSetShowStickerPanel)

    // 使用普通 val 快照读取 derivedStateOf.value，避免 Kotlin 属性委托在 LazyColumn 内部
    // derivedStateOf 提前重算时与 messageItemMetas / roomMessagesById 发生长度错位导致越界崩溃。
    val messages = remember(store, room.roomId) {
        derivedStateOf(referentialEqualityPolicy()) { store.messagesFor(room.roomId) }
    }.value
    val roomMessagesById = remember(messages) {
        messages.associateBy { it.id }
    }
    val markdownEnabled = store.prefsState.markdownEnabled
    val antiRecallEnabledForMetas = store.prefsState.antiRecallEnabled
    val messageItemMetas = remember(messages, store, markdownEnabled, antiRecallEnabledForMetas) {
        buildDesktopMessageItemMetas(messages, store, markdownEnabled = markdownEnabled, antiRecallEnabled = antiRecallEnabledForMetas)
    }
    val windowState = remember(store, room.roomId) {
        derivedStateOf { store.windowStateFor(room.roomId) }
    }.value
    val isLoadingHistoryForRoom = remember(store, room.roomId) {
        derivedStateOf { store.loadingHistoryRoomId == room.roomId }
    }.value
    val isFetchingCloudForRoom = remember(store, room.roomId) {
        derivedStateOf { room.roomId in store.fetchingCloudHistoryRoomIds }
    }.value
    val isStoppingCloudForRoom = remember(store, room.roomId) {
        derivedStateOf { room.roomId in store.stoppingCloudHistoryRoomIds }
    }.value
    val mediaCache = LocalMediaCache.current
    val plusOneMessageIdsState = remember(room.roomId) {
        mutableStateOf(
            if (AiAssistantIds.isAiAssistantRoom(room.roomId)) {
                emptySet()
            } else {
                MessageRepeatPolicy.computePlusOneMessageIds(
                    messages = messages,
                    isAtLiveTail = !windowState.hasMoreNewer,
                )
            },
        )
    }
    val groupMembers = remember(store, room.roomId, room.isGroup) {
        derivedStateOf(referentialEqualityPolicy()) { if (room.isGroup) store.groupMembersByRoom[room.roomId] else null }
    }.value
    val selfAccount = remember(store) {
        derivedStateOf { store.selfAccount }
    }.value
    val selfUin = selfAccount?.uin ?: 0L
    val contactsById = remember(store) {
        derivedStateOf(referentialEqualityPolicy()) { store.contactsById }
    }.value
    val rowRenderPrefs = remember(store) {
        derivedStateOf { DesktopChatRowRenderPrefs.fromStore(store) }
    }.value
    val groupMembersById = remember(room.isGroup, groupMembers) {
        if (room.isGroup) {
            groupMembers.orEmpty().associateBy { it.userId }
        } else {
            emptyMap()
        }
    }
    val mentionDisplayLookup = remember(groupMembersById, contactsById, selfAccount) {
        MentionDisplayLookup(
            groupMembersById = groupMembersById,
            contactsById = contactsById,
            selfUin = selfAccount?.uin ?: 0L,
            selfNick = selfAccount?.nick.orEmpty(),
        )
    }
    val selfGroupRole = remember(room.isGroup, groupMembers, selfUin) {
        if (room.isGroup) {
            GroupManagementPolicy.resolveSelfRole(groupMembers.orEmpty(), selfUin)
        } else {
            im.yunluo7.hikaria.protocol.GroupRoleRank.MEMBER
        }
    }
    @OptIn(ExperimentalFoundationApi::class)
    val listState = remember(room.roomId) {
        LazyListState(
            cacheWindow = LazyLayoutCacheWindow(
                aheadFraction = 0.55f,
                behindFraction = 0.40f,
            ),
        )
    }
    val jumpNavigator = remember(room.roomId) { ChatJumpNavigator() }
    val unreadTracker = remember(room.roomId) { UnreadAboveTracker() }
    val mentionTracker = remember(room.roomId) { MentionJumpTracker() }
    val scrollRefs = remember(room.roomId) { ChatRoomScrollRefs() }
    val jumpStateVersionState = remember(room.roomId) { mutableIntStateOf(0) }
    val unreadTrackerVersionState = remember(room.roomId) { mutableIntStateOf(0) }
    val mentionTrackerVersionState = remember(room.roomId) { mutableIntStateOf(0) }
    val isJumpingToMentionState = remember(room.roomId) { mutableStateOf(false) }

    val highlightedMessageIdState = remember(room.roomId) { mutableStateOf<String?>(null) }
    val selectionModeState = remember(room.roomId) { mutableStateOf(false) }
    val selectionMode = selectionModeState.value
    val selectedIdsState = remember(room.roomId) { mutableStateOf<Set<String>>(emptySet()) }
    val insertFaceRequestState = remember(room.roomId) { mutableStateOf<Pair<Long, String>?>(null) }
    val insertSeqState = remember(room.roomId) { mutableIntStateOf(0) }
    val backspaceSeqState = remember(room.roomId) { mutableIntStateOf(0) }
    val replaceDraftRequestState = remember(room.roomId) { mutableStateOf<Pair<Long, String>?>(null) }
    val replaceDraftSeqState = remember(room.roomId) { mutableIntStateOf(0) }
    val reEditRequestState = remember(room.roomId) { mutableStateOf<Pair<Long, Message>?>(null) }
    val reEditSeqState = remember(room.roomId) { mutableIntStateOf(0) }
    val isNavigatingJumpState = remember(room.roomId) { mutableStateOf(false) }
    val readyRoomIdState = remember(room.roomId) { mutableStateOf<Long?>(null) }
    val isProgrammaticScrollingState = remember(room.roomId) { mutableStateOf(false) }
    val menuAnchorState = remember(room.roomId) { mutableStateOf<DesktopMessageMenuAnchor?>(null) }
    val reactionUsersAnchorState = remember(room.roomId) { mutableStateOf<DesktopReactionUsersAnchor?>(null) }
    val messageFocusController = rememberMessageFocusController(resetKey = room.roomId)
    val pendingDeleteMessagesState = remember(room.roomId) { mutableStateOf<List<Message>?>(null) }
    val pendingScreenshotMessagesState = remember(room.roomId) { mutableStateOf<List<Message>?>(null) }
    val pendingQuoteMessagesState = remember(room.roomId) { mutableStateOf<List<Message>?>(null) }
    val showAiSummaryDialogState = remember(room.roomId) { mutableStateOf(false) }
    LaunchedEffect(room.roomId, store.pendingOpenAiSummaryRoomId) {
        if (store.pendingOpenAiSummaryRoomId == room.roomId) {
            showAiSummaryDialogState.value = true
            store.consumePendingOpenAiSummaryRoomId(room.roomId)
        }
    }
    val senderHistoryTargetState = remember(room.roomId) { mutableStateOf<Pair<Long, String>?>(null) }
    LaunchedEffect(externalSenderHistoryRequest?.first) {
        val req = externalSenderHistoryRequest ?: return@LaunchedEffect
        senderHistoryTargetState.value = req.second
        onConsumeExternalSenderHistory(req.first)
    }
    val showDateCalendarState = remember(room.roomId) { mutableStateOf(false) }
    val calendarInitialEpochDayState = remember(room.roomId) { mutableStateOf<Long?>(null) }
    val floatingDateJumpPulseSeqState = remember(room.roomId) { mutableIntStateOf(0) }
    val viewingCardSourceState = remember(room.roomId) { mutableStateOf<String?>(null) }
    val pendingSaveStickerTargetState = remember(room.roomId) { mutableStateOf<Triple<String, String?, java.io.File?>?>(null) }
    val preferPrependOnSaveState = remember { mutableStateOf(true) }

    val messagesState = rememberUpdatedState(messages)
    val messageItemMetasState = rememberUpdatedState(messageItemMetas)
    val windowStateState = rememberUpdatedState(windowState)
    val scrollMotionState = remember(room.roomId) { ChatScrollMotionState() }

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
            if (highlightedMessageIdState.value == resolvedMsg.id) {
                highlightedMessageIdState.value = null
                withFrameNanos { }
            }
            highlightedMessageIdState.value = resolvedMsg.id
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
    val densityState = rememberUpdatedState(density.density)
    DisposableEffect(room.roomId, dissolveController, messageFocusController) {
        val roomDissolveJob = SupervisorJob(scope.coroutineContext[Job])
        val roomDissolveScope = CoroutineScope(scope.coroutineContext + roomDissolveJob)
        val unregister = store.registerMessageRemovalInterceptor(room.roomId) { targetRoomId, targetIds, replacementMessage, commit ->
            val matched = store.messagesFor(targetRoomId).filter { msg ->
                targetIds.any { id -> MessageIdMatcher.isDuplicateMessageId(msg.id, id) }
            }
            if (matched.isEmpty()) {
                return@registerMessageRemovalInterceptor false
            }
            val matchedKeys = matched.map { store.stableMessageKey(it) }.filter { it.isNotBlank() }.distinct()
            val pendingKeys = matchedKeys.filterNot { dissolveController.isDissolving(it) }
            if (pendingKeys.isEmpty()) {
                return@registerMessageRemovalInterceptor matched.size >= targetIds.size
            }
            if (pendingKeys.none { dissolveController.hasVisibleHost(it) }) {
                return@registerMessageRemovalInterceptor false
            }
            val openMenuMsgId = menuAnchorState.value?.message?.id
            if (!openMenuMsgId.isNullOrBlank() &&
                targetIds.any { id -> MessageIdMatcher.isDuplicateMessageId(openMenuMsgId, id) }
            ) {
                menuAnchorState.value = null
                messageFocusController.endFocus()
            }
            val replacementRevealKey = replacementMessage?.let { store.stableMessageKey(it).ifBlank { it.id } }
            roomDissolveScope.launch {
                dissolveController.dissolveAndCommit(
                    stableKeys = pendingKeys,
                    density = densityState.value,
                    beforeCapture = {
                        if (menuAnchorState.value == null &&
                            (messageFocusController.isActive || messageFocusController.progress > 0.01f)
                        ) {
                            withTimeoutOrNull(280L) {
                                snapshotFlow {
                                    !messageFocusController.isActive || messageFocusController.progress < 0.01f
                                }.first { it }
                            }
                        }
                    },
                    replacementRevealKey = replacementRevealKey,
                    onCommitDelete = commit,
                )
            }
            true
        }
        onDispose {
            unregister()
            roomDissolveJob.cancel()
        }
    }
    DisposableEffect(room.roomId) {
        onDispose { transitionController.clearAll() }
    }

    val newestVisibleChronoIndexState = remember(room.roomId) {
        derivedStateOf {
            val msgs = messagesState.value
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            ChatListScrollMath.computeNewestVisibleChronoIndexFromItems(visibleItems, msgs.size, bottomOffsetState.value)
        }
    }

    val oldestVisibleChronoIndexState = remember(room.roomId) {
        derivedStateOf {
            val msgs = messagesState.value
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            ChatListScrollMath.computeOldestVisibleChronoIndexFromItems(visibleItems, msgs.size, bottomOffsetState.value)
        }
    }

    val isAtBottomState = remember(room.roomId) {
        derivedStateOf {
            val msgs = messagesState.value
            val win = windowStateState.value
            ChatListScrollMath.computeIsAtBottom(
                newestVisibleChronoIndex = newestVisibleChronoIndexState.value,
                firstVisibleLazyIndex = listState.firstVisibleItemIndex,
                messageCount = msgs.size,
                bottomOffset = bottomOffsetState.value,
                hasMoreNewer = win.hasMoreNewer,
            )
        }
    }

    val suppressPlacementAnimState = remember(room.roomId) {
        derivedStateOf {
            val win = windowStateState.value
            isProgrammaticScrollingState.value ||
                isNavigatingJumpState.value ||
                win.isJumping ||
                win.isLoadingNewer ||
                win.isLoadingOlder ||
                win.hasMoreNewer ||
                scrollRefs.wasDetachedWindow ||
                listState.isScrollInProgress
        }
    }

    val contentReveal = remember(room.roomId) { Animatable(0f) }

    ChatRoomEffectsHost(
        store = store,
        roomId = room.roomId,
        messages = messages,
        messagesState = messagesState,
        windowState = windowState,
        windowStateState = windowStateState,
        bottomOffset = bottomOffset,
        bottomOffsetState = bottomOffsetState,
        selfUin = selfUin,
        mediaCache = mediaCache,
        listState = listState,
        savedRoomAnchors = savedRoomAnchors,
        scrollRefs = scrollRefs,
        scrollMotionState = scrollMotionState,
        jumpNavigator = jumpNavigator,
        unreadTracker = unreadTracker,
        mentionTracker = mentionTracker,
        jumpStateVersionState = jumpStateVersionState,
        unreadTrackerVersionState = unreadTrackerVersionState,
        mentionTrackerVersionState = mentionTrackerVersionState,
        isJumpingToMentionState = isJumpingToMentionState,
        highlightedMessageIdState = highlightedMessageIdState,
        plusOneMessageIdsState = plusOneMessageIdsState,
        readyRoomIdState = readyRoomIdState,
        isProgrammaticScrollingState = isProgrammaticScrollingState,
        isNavigatingJumpState = isNavigatingJumpState,
        newestVisibleChronoIndexState = newestVisibleChronoIndexState,
        oldestVisibleChronoIndexState = oldestVisibleChronoIndexState,
        isAtBottomState = isAtBottomState,
        contentReveal = contentReveal,
        scrollToTargetAfterWindowUpdate = { targetId, waitForFrame ->
            scrollToTargetAfterWindowUpdate(targetId, waitForFrame = waitForFrame)
        },
    )

    fun jumpToMessage(
        targetId: String,
        pulseFloatingDate: Boolean = false,
    ) {
        if (targetId.isBlank() || isNavigatingJumpState.value) return
        val curMsgs = messagesState.value
        val newestVis = newestVisibleChronoIndexState.value
        val oldestVis = oldestVisibleChronoIndexState.value
        val anchorIdx = when {
            newestVis >= 0 -> newestVis.coerceIn(0, (curMsgs.size - 1).coerceAtLeast(0))
            oldestVis >= 0 -> oldestVis.coerceIn(0, (curMsgs.size - 1).coerceAtLeast(0))
            else -> 0
        }
        jumpNavigator.pushOrigin(
            ChatJumpOrigin(
                anchorMessageId = curMsgs.getOrNull(anchorIdx)?.id,
                firstVisibleIndex = listState.firstVisibleItemIndex,
                firstVisibleOffset = listState.firstVisibleItemScrollOffset,
                wasAtBottom = isAtBottomState.value,
            ),
        )
        jumpStateVersionState.intValue++
        val reqSeq = ++scrollRefs.jumpRequestSeq
        val token = ++scrollRefs.activeScrollToken
        scrollRefs.activeScrollJob?.cancel()
        scrollRefs.resetDetachedAnchorTracking()
        isNavigatingJumpState.value = true
        isProgrammaticScrollingState.value = true
        scrollRefs.activeScrollJob = scope.launch {
            try {
                val currentMsgs = store.messagesFor(room.roomId)
                val localMatch = currentMsgs.firstOrNull { MessageIdMatcher.isEquivalent(it.id, targetId) }
                val jumped = if (localMatch != null) {
                    scrollToTargetAfterWindowUpdate(localMatch.id, waitForFrame = false)
                } else if (store.loadMessagesAround(room.roomId, targetId)) {
                    if (scrollRefs.jumpRequestSeq == reqSeq) {
                        scrollToTargetAfterWindowUpdate(targetId, waitForFrame = true)
                    } else {
                        false
                    }
                } else {
                    store.emitLocalToast("未找到目标消息")
                    false
                }
                if (jumped && pulseFloatingDate) {
                    withFrameNanos { }
                    floatingDateJumpPulseSeqState.intValue += 1
                }
            } finally {
                readyRoomIdState.value = room.roomId
                if (scrollRefs.activeScrollToken == token) {
                    isProgrammaticScrollingState.value = false
                    isNavigatingJumpState.value = false
                }
            }
        }
    }

    fun jumpBackOrBottom() {
        val origin = jumpNavigator.popOrigin()
        jumpStateVersionState.intValue++
        val reqSeq = ++scrollRefs.jumpRequestSeq
        val token = ++scrollRefs.activeScrollToken
        scrollRefs.activeScrollJob?.cancel()
        scrollRefs.resetDetachedAnchorTracking()
        isNavigatingJumpState.value = true
        isProgrammaticScrollingState.value = true
        scrollRefs.activeScrollJob = scope.launch {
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
                            if (scrollRefs.jumpRequestSeq == reqSeq) {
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
                if (scrollRefs.activeScrollToken == token) {
                    isProgrammaticScrollingState.value = false
                    isNavigatingJumpState.value = false
                }
            }
        }
    }

    fun jumpToNextMention() {
        if (isNavigatingJumpState.value || isJumpingToMentionState.value) return
        val target = mentionTracker.peekNextTarget() ?: return
        val curMsgs = messagesState.value
        val newestVis = newestVisibleChronoIndexState.value
        val oldestVis = oldestVisibleChronoIndexState.value
        val anchorIdx = when {
            newestVis >= 0 -> newestVis.coerceIn(0, (curMsgs.size - 1).coerceAtLeast(0))
            oldestVis >= 0 -> oldestVis.coerceIn(0, (curMsgs.size - 1).coerceAtLeast(0))
            else -> 0
        }
        val preOrigin = ChatJumpOrigin(
            anchorMessageId = curMsgs.getOrNull(anchorIdx)?.id,
            firstVisibleIndex = listState.firstVisibleItemIndex,
            firstVisibleOffset = listState.firstVisibleItemScrollOffset,
            wasAtBottom = isAtBottomState.value,
        )
        val reqSeq = ++scrollRefs.jumpRequestSeq
        val token = ++scrollRefs.activeScrollToken
        scrollRefs.activeScrollJob?.cancel()
        scrollRefs.resetDetachedAnchorTracking()
        isJumpingToMentionState.value = true
        isNavigatingJumpState.value = true
        isProgrammaticScrollingState.value = true
        scrollRefs.activeScrollJob = scope.launch {
            try {
                val currentMsgs = store.messagesFor(room.roomId)
                val localMatch = currentMsgs.firstOrNull { MessageIdMatcher.isEquivalent(it.id, target.messageId) }
                if (localMatch != null) {
                    jumpNavigator.pushOrigin(preOrigin)
                    jumpStateVersionState.intValue++
                    mentionTracker.markConsumed(target.messageId)
                    mentionTrackerVersionState.intValue++
                    if (!mentionTracker.hasPending) {
                        store.dismissRoomEntryMention(room.roomId)
                    }
                    scrollToTargetAfterWindowUpdate(localMatch.id, waitForFrame = false)
                } else if (store.loadMessagesAround(room.roomId, target.messageId)) {
                    if (scrollRefs.jumpRequestSeq == reqSeq) {
                        jumpNavigator.pushOrigin(preOrigin)
                        jumpStateVersionState.intValue++
                        mentionTracker.markConsumed(target.messageId)
                        mentionTrackerVersionState.intValue++
                        if (!mentionTracker.hasPending) {
                            store.dismissRoomEntryMention(room.roomId)
                        }
                        scrollToTargetAfterWindowUpdate(target.messageId, waitForFrame = true)
                    }
                } else {
                    mentionTracker.markConsumed(target.messageId)
                    mentionTrackerVersionState.intValue++
                    if (!mentionTracker.hasPending) {
                        store.dismissRoomEntryMention(room.roomId)
                    }
                    store.emitLocalToast("未找到目标@消息")
                }
            } finally {
                readyRoomIdState.value = room.roomId
                if (scrollRefs.activeScrollToken == token) {
                    isProgrammaticScrollingState.value = false
                    isNavigatingJumpState.value = false
                }
                isJumpingToMentionState.value = false
            }
        }
    }

    fun highlightReplyTarget(targetId: String) {
        if (targetId.isBlank()) return
        scrollRefs.jumpRequestSeq++
        val token = ++scrollRefs.activeScrollToken
        scrollRefs.activeScrollJob?.cancel()
        scrollRefs.resetDetachedAnchorTracking()
        isProgrammaticScrollingState.value = true
        scrollRefs.activeScrollJob = scope.launch {
            try {
                scrollToTargetAfterWindowUpdate(targetId, waitForFrame = false)
            } finally {
                if (scrollRefs.activeScrollToken == token) {
                    isProgrammaticScrollingState.value = false
                    isNavigatingJumpState.value = false
                }
            }
        }
    }

    fun startReplyInRoom(msg: Message) {
        val normalized = if (msg.roomId != 0L) msg else msg.copy(roomId = room.roomId)
        store.startReply(normalized)
    }

    fun handleMessageActionUrl(msg: Message, rawUrl: String) {
        if (store.handleAiJumpUrl(rawUrl)) return
        val inlineCmd = MessageFormatter.parseInlineCommandUrl(rawUrl)
        when {
            inlineCmd != null -> {
                if (inlineCmd.reply) {
                    startReplyInRoom(msg)
                }
                replaceDraftSeqState.intValue += 1
                replaceDraftRequestState.value = replaceDraftSeqState.intValue.toLong() to inlineCmd.command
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

    val onMentionMemberFromRow = remember(room.roomId) {
        { target: GroupMember ->
            if (selectionModeState.value) {
                selectionModeState.value = false
                selectedIdsState.value = emptySet()
            }
            currentOnMentionMember(target)
        }
    }
    val onFilterBySenderFromRow = remember(room.roomId) {
        { uid: Long, name: String ->
            senderHistoryTargetState.value = uid to name
        }
    }
    val onRepeatMessageFromRow: (Message) -> Unit = remember(room.roomId, store) {
        { targetMsg: Message ->
            val targetRoomId = targetMsg.roomId.takeIf { it != 0L } ?: room.roomId
            store.repeatMessage(targetRoomId, targetMsg)
        }
    }
    val onToggleSelectById = remember(room.roomId) {
        { msgId: String ->
            val cur = selectedIdsState.value
            selectedIdsState.value = if (msgId in cur) cur - msgId else cur + msgId
        }
    }
    val onEnterSelectionById = remember(room.roomId) {
        { msgId: String ->
            selectionModeState.value = true
            val cur = selectedIdsState.value
            if (msgId !in cur) {
                selectedIdsState.value = cur + msgId
            }
        }
    }
    val onJumpToMessageCallback = remember(room.roomId, store) {
        { targetId: String -> jumpToMessage(targetId) }
    }
    val onOpenDateCalendarCallback = remember(room.roomId) {
        { focusedDay: Long? ->
            calendarInitialEpochDayState.value = focusedDay
            showDateCalendarState.value = true
        }
    }
    val onJumpToCalendarMessageCallback = remember(room.roomId, store) {
        { targetId: String, _: Long ->
            jumpToMessage(targetId, pulseFloatingDate = true)
        }
    }
    val onJumpBackOrBottomCallback = remember(room.roomId, store) {
        { jumpBackOrBottom() }
    }
    val onJumpToNextMentionCallback = remember(room.roomId, store) {
        { jumpToNextMention() }
    }
    val onHighlightReplyTargetCallback = remember(room.roomId, store) {
        { targetId: String -> highlightReplyTarget(targetId) }
    }
    val onOpenForwardTargetFromRow = remember(room.roomId) {
        { msg: Message ->
            currentOnOpenForwardTargets(ForwardTargetRequest(listOf(msg), merged = false))
        }
    }
    val onOpenContextMenuFromRow = remember(room.roomId, messageFocusController) {
        { anchor: DesktopMessageMenuAnchor ->
            reactionUsersAnchorState.value = null
            val inSenderHistory = senderHistoryTargetState.value != null
            val isMessageMode = resolveDesktopMessageMenuMode(anchor.selectedText) == DesktopMessageMenuMode.MESSAGE
            if (!inSenderHistory && isMessageMode) {
                val list = messagesState.value
                val metas = messageItemMetasState.value
                val targetStableKey = store.stableMessageKey(anchor.message).ifBlank { anchor.message.id }
                val chronoIdx = list.indexOfLast { candidate ->
                    val candidateKey = store.stableMessageKey(candidate).ifBlank { candidate.id }
                    candidateKey == targetStableKey || MessageIdMatcher.isEquivalent(candidate.id, anchor.message.id)
                }
                val liveShiftY = if (chronoIdx >= 0) messageFocusController.translationYForItem(chronoIdx) else 0f
                val restingAnchor = if (liveShiftY != 0f) {
                    anchor.copy(
                        messageBoundsInRoot = anchor.messageBoundsInRoot.translate(0f, -liveShiftY),
                        pointerInRoot = Offset(anchor.pointerInRoot.x, anchor.pointerInRoot.y - liveShiftY),
                    )
                } else {
                    anchor
                }
                if (chronoIdx >= 0) {
                    val focusKey = metas.getOrNull(chronoIdx)?.stableKey?.ifBlank { targetStableKey } ?: targetStableKey
                    messageFocusController.beginFocus(focusKey, chronoIdx)
                }
                menuAnchorState.value = restingAnchor
            } else {
                messageFocusController.endFocus()
                menuAnchorState.value = anchor
            }
        }
    }
    val onOpenReactionUsersFromRow = remember(room.roomId, messageFocusController) {
        { anchor: DesktopReactionUsersAnchor ->
            menuAnchorState.value = null
            messageFocusController.endFocus()
            reactionUsersAnchorState.value = anchor
        }
    }

    LaunchedEffect(room.roomId, messageFocusController) {
        snapshotFlow {
            Triple(
                menuAnchorState.value,
                messagesState.value,
                senderHistoryTargetState.value != null,
            )
        }.collect { (anchor, list, inSenderHistory) ->
            if (anchor == null ||
                inSenderHistory ||
                resolveDesktopMessageMenuMode(anchor.selectedText) != DesktopMessageMenuMode.MESSAGE
            ) {
                messageFocusController.endFocus()
            } else {
                val metas = messageItemMetasState.value
                val targetStableKey = store.stableMessageKey(anchor.message).ifBlank { anchor.message.id }
                val chronoIdx = list.indexOfLast { candidate ->
                    val candidateKey = store.stableMessageKey(candidate).ifBlank { candidate.id }
                    candidateKey == targetStableKey || MessageIdMatcher.isEquivalent(candidate.id, anchor.message.id)
                }
                if (chronoIdx >= 0) {
                    val focusKey = metas.getOrNull(chronoIdx)?.stableKey?.ifBlank { targetStableKey } ?: targetStableKey
                    if (!messageFocusController.targetFocused || messageFocusController.focusedMessageKey != focusKey) {
                        messageFocusController.beginFocus(focusKey, chronoIdx)
                    } else {
                        messageFocusController.updateFocusedChronoIndex(chronoIdx)
                    }
                } else {
                    messageFocusController.endFocus()
                }
            }
        }
    }

    LaunchedEffect(room.roomId, listState) {
        snapshotFlow { listState.isScrollInProgress }
            .collect { scrolling ->
                if (scrolling && (menuAnchorState.value != null || reactionUsersAnchorState.value != null)) {
                    menuAnchorState.value = null
                    reactionUsersAnchorState.value = null
                }
            }
    }
    val onDoubleClickReplyFromRow = remember(room.roomId, store) {
        { msg: Message ->
            if (!AiAssistantIds.isAiAssistantRoom(room.roomId)) {
                startReplyInRoom(msg)
            }
        }
    }
    val onAutoRenewImageFromRow = remember(room.roomId, store) {
        { targetMsg: Message ->
            if (targetMsg.id.isNotBlank() && scrollRefs.autoRenewedMsgIds.add(targetMsg.id)) {
                store.renewMessage(room.roomId, targetMsg)
            }
        }
    }
    val onAutoRenewReplyImageFromRow = remember(room.roomId, store) {
        { targetMsg: Message ->
            if (targetMsg.id.isNotBlank() && scrollRefs.autoRenewedReplyMsgIds.add(targetMsg.id)) {
                store.renewReplyImage(room.roomId, targetMsg.id)
            }
        }
    }
    val onViewCardSourceFromRow = remember(room.roomId) {
        { targetMsg: Message -> viewingCardSourceState.value = targetMsg.code }
    }
    val onHandleActionUrlFromRow = remember(room.roomId, store) {
        { msg: Message, rawUrl: String -> handleMessageActionUrl(msg, rawUrl) }
    }
    val onReEditRecalledFromRow = remember(room.roomId) {
        { targetMsg: Message ->
            reEditSeqState.intValue += 1
            reEditRequestState.value = reEditSeqState.intValue.toLong() to targetMsg
        }
    }
    val onPreviewMessageImageFromRow = remember(room.roomId) {
        { targetMsg: Message, tappedFile: MessageFile, isSticker: Boolean ->
            val (urls, idx) = buildRoomGalleryUrls(
                messages = messagesState.value,
                targetMessage = targetMsg,
                tappedFile = tappedFile,
                isSticker = isSticker,
            )
            currentOnOpenImageViewer(urls, idx)
        }
    }
    val onOpenRoomProfileCallback = remember(room.roomId) {
        {
            val curRoom = currentRoom
            if (AiAssistantIds.isAiAssistantRoom(curRoom.roomId)) {
                onToggleRightPanel()
            } else if (!curRoom.isGroup) {
                currentOnOpenUserProfile(
                    UserProfileTarget(
                        userId = curRoom.roomId,
                        nameHint = curRoom.roomName,
                    ),
                )
            } else {
                currentOnOpenGroupProfile(curRoom.roomId)
            }
        }
    }
    val onToggleSessionSearchCallback = remember(room.roomId) {
        { currentOnSetShowSessionSearch(!currentShowSessionSearch) }
    }
    val onCloseSessionSearchCallback = remember(room.roomId, store) {
        {
            currentOnSetShowSessionSearch(false)
            store.clearRemoteSearch()
        }
    }
    val onToggleStickerPanelCallback = remember(room.roomId) {
        { currentOnSetShowStickerPanel(!currentShowStickerPanel) }
    }
    val messagesProviderForComposer = remember(store, room.roomId) {
        { store.messagesFor(room.roomId) }
    }

    var topOverlayHeightDp by remember(topSafeInsetDp) { mutableStateOf(topSafeInsetDp + 54.dp) }
    var bottomOverlayHeightDp by remember(bottomSafeInsetDp) { mutableStateOf(bottomSafeInsetDp + 66.dp) }
    val scheduledMessagesForRoom by remember(store, room.roomId) {
        derivedStateOf { store.scheduledMessagesFor(room.roomId) }
    }
    val editingScheduledMessageState = remember(room.roomId) { mutableStateOf<ScheduledMessageItem?>(null) }
    val stickerDropletState = rememberDropletAdhesionState(
        targetOpen = showStickerPanel,
        resetKey = Unit,
    )
    LaunchedEffect(room.roomId) {
        if (!showStickerPanel) {
            stickerDropletState.snapTo(false)
        }
    }
    val stickerDisplacement = remember { ComposerPanelDisplacementHandle(defaultExtraGapDp = 6.dp) }
    SideEffect {
        if (stickerDisplacement.state !== stickerDropletState) {
            stickerDisplacement.state = stickerDropletState
        }
    }
    val attachDisplacement = remember(room.roomId) { ComposerPanelDisplacementHandle() }
    val replyDisplacement = remember(room.roomId) { ComposerPanelDisplacementHandle() }
    val editResendDisplacement = remember(room.roomId) { ComposerPanelDisplacementHandle() }
    val stickerSnapshot = stickerDisplacement.captureCompositionSnapshot()
    val attachSnapshot = attachDisplacement.captureCompositionSnapshot()
    val replySnapshot = replyDisplacement.captureCompositionSnapshot()
    val editResendSnapshot = editResendDisplacement.captureCompositionSnapshot()
    val composerBaseBottomDp = bottomOverlayHeightDp.coerceAtLeast(bottomSafeInsetDp + 56.dp)
    val composerWithBannersSettledDp = composerBaseBottomDp +
        replySnapshot.settledBottomDp +
        editResendSnapshot.settledBottomDp
    val settledListBottomPaddingDp = composerWithBannersSettledDp +
        stickerSnapshot.settledBottomDp +
        attachSnapshot.settledBottomDp
    val multiSelectToHereReserveDp = if (selectionMode) {
        MultiSelectToHereLayoutMetrics.LIST_EXTRA_BOTTOM_DP
    } else {
        0.dp
    }

    fun androidx.compose.ui.unit.Density.computeComposerBannersTranslationPx(): Float =
        ComposerListDisplacement.computeTotalTranslationPx(
            ComposerPanelDisplacementSlice(
                heightPx = replySnapshot.effectiveHeightDp.toPx(),
                progress = replyDisplacement.progress,
                isInLayout = replySnapshot.isInLayout,
                isSettledOpen = replySnapshot.isSettledOpen,
            ),
            ComposerPanelDisplacementSlice(
                heightPx = editResendSnapshot.effectiveHeightDp.toPx(),
                progress = editResendDisplacement.progress,
                isInLayout = editResendSnapshot.isInLayout,
                isSettledOpen = editResendSnapshot.isSettledOpen,
            ),
        )

    fun androidx.compose.ui.unit.Density.computeAllBottomPanelsListTranslationPx(): Float =
        ComposerListDisplacement.computeTotalTranslationPx(
            ComposerPanelDisplacementSlice(
                heightPx = stickerSnapshot.effectiveHeightDp.toPx(),
                progress = stickerDisplacement.progress,
                isInLayout = stickerSnapshot.isInLayout,
                isSettledOpen = stickerSnapshot.isSettledOpen,
            ),
            ComposerPanelDisplacementSlice(
                heightPx = attachSnapshot.effectiveHeightDp.toPx(),
                progress = attachDisplacement.progress,
                isInLayout = attachSnapshot.isInLayout,
                isSettledOpen = attachSnapshot.isSettledOpen,
            ),
            ComposerPanelDisplacementSlice(
                heightPx = replySnapshot.effectiveHeightDp.toPx(),
                progress = replyDisplacement.progress,
                isInLayout = replySnapshot.isInLayout,
                isSettledOpen = replySnapshot.isSettledOpen,
            ),
            ComposerPanelDisplacementSlice(
                heightPx = editResendSnapshot.effectiveHeightDp.toPx(),
                progress = editResendDisplacement.progress,
                isInLayout = editResendSnapshot.isInLayout,
                isSettledOpen = editResendSnapshot.isSettledOpen,
            ),
        )

    val topFadeHeightDp = topOverlayHeightDp + 12.dp
    val bottomFadeHeightDp = composerBaseBottomDp + 12.dp
    val rootBackdrop = LocalRootBackdrop.current
    val liquidRootBackdrop = LocalLiquidRootBackdrop.current
    val isLiquidMaterial = liuli.materialStyle == GlassMaterialStyle.LIQUID
    val useFrostedGlass = LocalLiquidGlass.current && !isLiquidMaterial && rootBackdrop != null
    val useLiquidGlass = LocalLiquidGlass.current && isLiquidMaterial && liquidRootBackdrop != null
    val chatContentBackdrop = if (useFrostedGlass || useLiquidGlass) rememberSinglePassLayerBackdrop() else null
    val rootSinglePassBackdrop = (rootBackdrop as? SinglePassLayerBackdrop)
        ?: (liquidRootBackdrop as? SinglePassLayerBackdrop)
    val currentRoomIdForBackdropState = rememberUpdatedState(room.roomId)
    val currentTopOverlayHeightDpState = rememberUpdatedState(topOverlayHeightDp)
    val currentBottomOverlayHeightDpState = rememberUpdatedState(bottomOverlayHeightDp)
    val currentSettledBottomPaddingDpState = rememberUpdatedState(settledListBottomPaddingDp)
    val currentHasScheduledBannerState = rememberUpdatedState(scheduledMessagesForRoom.isNotEmpty())
    val currentPanelShiftPxProvider = rememberUpdatedState<() -> Int>({
        with(density) { computeAllBottomPanelsListTranslationPx() }.toInt()
    })
    val chatBackdropRegionSources = remember(
        rootSinglePassBackdrop,
        chatContentBackdrop,
        listState,
        messagesState,
        bottomOffsetState,
        contentReveal,
        selectionModeState,
        selectedIdsState,
        highlightedMessageIdState,
        stickerDisplacement,
        attachDisplacement,
        replyDisplacement,
        editResendDisplacement,
        messageFocusController,
    ) {
        if (rootSinglePassBackdrop != null || chatContentBackdrop != null) {
            GlassBackdropRegionSources(
                first = rootSinglePassBackdrop,
                second = chatContentBackdrop,
                contentKeyProvider = {
                    val list = messagesState.value
                    val last = list.lastOrNull()
                    val visibleItems = listState.layoutInfo.visibleItemsInfo
                    val bottomOff = bottomOffsetState.value
                    val bottomItem = visibleItems.firstOrNull()
                    val bottomChronoIdx = bottomItem?.index?.let {
                        ChatListScrollMath.lazyToChronoIndex(it, list.size, bottomOff)
                    }
                    val bottomMsg = bottomChronoIdx?.let { list.getOrNull(it) }
                    val topItem = visibleItems.lastOrNull()
                    val topChronoIdx = topItem?.index?.let {
                        ChatListScrollMath.lazyToChronoIndex(it, list.size, bottomOff)
                    }
                    val topMsg = topChronoIdx?.let { list.getOrNull(it) }
                    // O(N_visible) rolling content/reactions/deleted hash covering middle-of-viewport
                    // edits behind StickerPanel, context menus, and floating bars (zero allocations).
                    var visibleMessagesHash = 1
                    for (i in 0 until visibleItems.size) {
                        val itemInfo = visibleItems[i]
                        val chronoIdx = ChatListScrollMath.lazyToChronoIndex(itemInfo.index, list.size, bottomOff)
                        val msg = chronoIdx?.let { list.getOrNull(it) }
                        var h = itemInfo.index * 31 + itemInfo.offset
                        h = h * 31 + itemInfo.size
                        if (msg != null) {
                            h = h * 31 + msg.id.hashCode()
                            h = h * 31 + msg.content.hashCode()
                            h = h * 31 + msg.reactions.hashCode()
                            h = h * 31 + if (msg.deleted) 1231 else 1237
                            h = h * 31 + if (msg.reveal) 1231 else 1237
                        }
                        visibleMessagesHash = visibleMessagesHash * 31 + h
                    }
                    val chatRecordedSize = chatContentBackdrop?.recordedSize
                    ChatBackdropRegionSnapshotKey(
                        roomId = currentRoomIdForBackdropState.value,
                        rootVersion = rootSinglePassBackdrop?.staticRecordVersion ?: 0L,
                        chatWidth = chatRecordedSize?.width ?: 0,
                        chatHeight = chatRecordedSize?.height ?: 0,
                        firstVisibleIndex = listState.firstVisibleItemIndex,
                        firstVisibleOffset = listState.firstVisibleItemScrollOffset,
                        visibleItemCount = visibleItems.size,
                        visibleMessagesHash = visibleMessagesHash,
                        bottomMessageId = bottomMsg?.id,
                        bottomMessageContentHash = bottomMsg?.content?.hashCode() ?: 0,
                        bottomMessageReactionsHash = bottomMsg?.reactions?.hashCode() ?: 0,
                        bottomMessageDeleted = bottomMsg?.deleted == true,
                        topVisibleIndex = topItem?.index ?: -1,
                        topVisibleOffset = topItem?.offset ?: 0,
                        topVisibleSize = topItem?.size ?: 0,
                        topVisibleKey = topItem?.key,
                        topMessageId = topMsg?.id,
                        topMessageContentHash = topMsg?.content?.hashCode() ?: 0,
                        topMessageReactionsHash = topMsg?.reactions?.hashCode() ?: 0,
                        topMessageDeleted = topMsg?.deleted == true,
                        messageCount = list.size,
                        lastMessageId = last?.id,
                        lastMessageReactions = last?.reactions,
                        lastMessageContentHash = last?.content?.hashCode() ?: 0,
                        lastMessageDeleted = last?.deleted == true,
                        mediaDecodeVersion = DesktopMediaDecodeClock.version,
                        selectionMode = selectionModeState.value,
                        selectedCount = selectedIdsState.value.size,
                        highlightedMessageId = highlightedMessageIdState.value,
                        topOverlayHeightDp = currentTopOverlayHeightDpState.value.value.toInt(),
                        bottomOverlayHeightDp = currentBottomOverlayHeightDpState.value.value.toInt(),
                        settledBottomPaddingDp = currentSettledBottomPaddingDpState.value.value.toInt(),
                        panelShiftPx = currentPanelShiftPxProvider.value.invoke(),
                        hasScheduledBanner = currentHasScheduledBannerState.value,
                        contentRevealSettled = contentReveal.value >= 0.999f,
                        focusedMessageKey = messageFocusController.focusedMessageKey,
                        isFocusSettled = messageFocusController.isActive && !messageFocusController.isAnimating,
                    )
                },
                bypassCacheProvider = {
                    listState.isScrollInProgress ||
                        contentReveal.value < 0.999f ||
                        stickerDisplacement.isAnimating ||
                        attachDisplacement.isAnimating ||
                        replyDisplacement.isAnimating ||
                        editResendDisplacement.isAnimating ||
                        messageFocusController.isAnimating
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
    val liquidChatOverlayBackdrop: KyantBackdrop? = if (
        useLiquidGlass && chatContentBackdrop != null
    ) {
        rememberKyantCombinedBackdrop(liquidRootBackdrop, chatContentBackdrop)
    } else {
        liquidRootBackdrop
    }

    val menuHitBounds = remember(room.roomId) { DesktopMessageMenuHitBounds() }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .onPlaced {
                transitionController.containerCoords = it
                dissolveController.updateContainerCoords(it)
            }
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { ev ->
                if (menuAnchorState.value == null && reactionUsersAnchorState.value == null) return@onPointerEvent
                val change = ev.changes.firstOrNull() ?: return@onPointerEvent
                val coords = transitionController.containerCoords?.takeIf { it.isAttached }
                val pointerInRoot = coords?.localToRoot(change.position) ?: change.position
                if (menuHitBounds.contains(pointerInRoot)) {
                    return@onPointerEvent
                }
                // 右键点击菜单外部时不消费事件：若点中另一条消息气泡或表情回应可当帧直接弹出新菜单（零延迟），点中空白则收起旧菜单；
                // 左键点击菜单外部时消费事件并收起菜单，避免误触背后的消息链接或图片。
                menuAnchorState.value = null
                reactionUsersAnchorState.value = null
                if (!ev.buttons.isSecondaryPressed) {
                    ev.changes.forEach { it.consume() }
                }
            },
    ) {
        CompositionLocalProvider(LocalMentionDisplayLookup provides mentionDisplayLookup) {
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

        val activeSenderHistory = senderHistoryTargetState.value
        LaunchedEffect(activeSenderHistory) {
            menuAnchorState.value = null
            reactionUsersAnchorState.value = null
        }

        if (activeSenderHistory != null) {
            val (targetSenderId, targetSenderName) = activeSenderHistory
            DesktopSenderMessagesSubView(
                store = store,
                room = room,
                senderId = targetSenderId,
                senderName = targetSenderName,
                rowRenderPrefs = rowRenderPrefs,
                roomMessagesById = roomMessagesById,
                groupMembersById = groupMembersById,
                selfGroupRole = selfGroupRole,
                titleBarMode = titleBarMode,
                isRightPanelExpanded = isRightPanelExpanded,
                topSafeInsetDp = topSafeInsetDp,
                bottomSafeInsetDp = bottomSafeInsetDp,
                hasActiveOverlay = menuAnchorState.value != null ||
                    reactionUsersAnchorState.value != null ||
                    viewingCardSourceState.value != null ||
                    pendingSaveStickerTargetState.value != null,
                onBack = {
                    menuAnchorState.value = null
                    reactionUsersAnchorState.value = null
                    senderHistoryTargetState.value = null
                },
                onLocateMessage = { targetId ->
                    menuAnchorState.value = null
                    reactionUsersAnchorState.value = null
                    senderHistoryTargetState.value = null
                    onJumpToMessageCallback(targetId)
                },
                onToggleRightPanel = onToggleRightPanel,
                onToggleWindowMaximize = onToggleWindowMaximize,
                onRestoreBeforeDrag = onRestoreBeforeDrag,
                onOpenImageViewer = onOpenImageViewer,
                onOpenVideoViewer = onOpenVideoViewer,
                onOpenForward = onOpenForward,
                onOpenForwardTargets = onOpenForwardTargets,
                onOpenUserProfile = onOpenUserProfile,
                onOpenContextMenu = onOpenContextMenuFromRow,
                onOpenReactionUsers = onOpenReactionUsersFromRow,
                onViewCardSource = onViewCardSourceFromRow,
                onHandleActionUrl = onHandleActionUrlFromRow,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
        Box(modifier = Modifier.fillMaxSize()) {
            // 第一层：全铺滚动消息列表（单趟录制完整清晰消息到 chatContentBackdrop，并以分带紧边界 saveLayer 执行边缘淡出）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .chatMessageEdgeFadeAndBackdrop(
                        topFadeHeight = topFadeHeightDp,
                        bottomFadeHeight = bottomFadeHeightDp,
                        backdrop = chatContentBackdrop,
                    )
                    .onPlaced {
                        transitionController.updateListTop(it)
                        dissolveController.updateListTop(it)
                    }
                    .onSizeChanged { size ->
                        val fullDp = with(density) { size.height.toDp().value }
                        val viewport = (fullDp - topOverlayHeightDp.value - composerBaseBottomDp.value).coerceAtLeast(120f)
                        if (kotlin.math.abs(viewport - messageViewportHeightDpState.floatValue) >= 1f) {
                            messageViewportHeightDpState.floatValue = viewport
                        }
                        val fullWidthDp = with(density) { size.width.toDp().value }
                        if (fullWidthDp > 0f && kotlin.math.abs(fullWidthDp - messageViewportWidthDpState.floatValue) >= 0.5f) {
                            messageViewportWidthDpState.floatValue = fullWidthDp
                        }
                    },
            ) {
                val isAiAssistantRoom = AiAssistantIds.isAiAssistantRoom(room.roomId)
                val aiDisplayStyle = if (isAiAssistantRoom) {
                    store.aiAssistantProfile.displayStyle
                } else {
                    im.yunluo7.hikaria.ai.AiAssistantDisplayStyle.BUBBLE
                }
                val aiMessageBridge = if (isAiAssistantRoom) {
                    val statusHint = store.aiAssistantStatusHint
                    val isDark = liuli.isDark
                    val assistantName = store.aiAssistantProfile.name
                    remember(store, statusHint, isDark, aiDisplayStyle, assistantName) {
                        AiAssistantMessageBridge(
                            messageById = store::aiAssistantMessageById,
                            statusHint = statusHint,
                            isDark = isDark,
                            displayStyle = aiDisplayStyle,
                            assistantName = assistantName,
                            onJumpToRef = { targetRoomId, targetMsgId ->
                                store.openRoomAndJumpToMessage(targetRoomId, targetMsgId)
                            },
                            onRegenerate = { msgId -> store.regenerateAiAssistantReply(msgId) },
                            onCopyMarkdown = { md ->
                                DesktopPlatform.copyTextToClipboard(md)
                                store.emitLocalToast("已复制 AI 回复")
                            },
                            onDeleteMessage = { msgId -> store.deleteAiAssistantMessage(msgId) },
                        )
                    }
                } else {
                    null
                }
                CompositionLocalProvider(
                    LocalChatScrollMotion provides scrollMotionState,
                    LocalAiAssistantMessageBridge provides aiMessageBridge,
                ) {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = contentReveal.value
                            val panelShiftY = computeAllBottomPanelsListTranslationPx()
                            alpha = p
                            translationY = 14.dp.toPx() * (1f - p) + panelShiftY
                        },
                    contentPadding = PaddingValues(
                        top = topOverlayHeightDp + 8.dp + (if (scheduledMessagesForRoom.isNotEmpty()) 54.dp else 0.dp),
                        bottom = settledListBottomPaddingDp + 10.dp + multiSelectToHereReserveDp,
                    ),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    item(key = "bottom_anchor", contentType = "bottom_anchor") {
                        Spacer(modifier = Modifier.height(0.dp))
                    }
                    if (isAiAssistantRoom && store.aiAssistantMessages.isEmpty()) {
                        item(key = "ai_welcome", contentType = "ai_welcome") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                AiAssistantEmptyWelcomeCard(
                                    assistantName = store.aiAssistantProfile.name,
                                    subtitle = store.aiAssistantProfile.subtitle,
                                    isConfigured = store.prefsState.aiConfig.isConfigured,
                                    isDark = liuli.isDark,
                                    onOpenAiSettings = onOpenAiSettings,
                                    onPickStarter = { prompt -> store.sendAiAssistantMessage(prompt) },
                                    modifier = Modifier.fillMaxWidth(0.88f),
                                )
                            }
                        }
                    }
                    if (hasLoadNewerRow) {
                        item(key = "load_newer", contentType = "load_newer") {
                            val label = when {
                                windowState.isLoadingNewer -> "正在加载更新消息…"
                                windowState.newerLoadError != null -> "加载更新消息失败，点击重试"
                                else -> "点击加载更新消息"
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        translationY = messageFocusController.translationYForBelowOfFocused()
                                        alpha = messageFocusController.unfocusedAlpha()
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    color = if (windowState.newerLoadError != null) MiuixTheme.colorScheme.error else liuli.brand,
                                    modifier = Modifier
                                        .clip(ChatLoadButtonShape)
                                        .background(liuli.acrylicBase.copy(alpha = 0.65f))
                                        .clickable(enabled = !windowState.isLoadingNewer) {
                                            store.loadNewerMessages(
                                                roomId = room.roomId,
                                                viewportOldestChronoIndex = oldestVisibleChronoIndexState.value.takeIf { it >= 0 },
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
                        key = { revIdx -> messageItemMetas[messages.lastIndex - revIdx].listKey },
                        contentType = { revIdx -> messageItemMetas[messages.lastIndex - revIdx].contentType },
                    ) { revIdx ->
                        val idx = messages.lastIndex - revIdx
                        val msg = messages[idx]
                        val meta = messageItemMetas[idx]
                        val prev = messages.getOrNull(idx - 1)
                        val next = messages.getOrNull(idx + 1)
                        val suppressPlacementAnim = suppressPlacementAnimState.value
                        val isFocusedRow = messageFocusController.isFocusedItem(idx)

                        ChatMessageListItem(
                            store = store,
                            rowRenderPrefs = rowRenderPrefs,
                            message = msg,
                            meta = meta,
                            prevMessage = prev,
                            nextMessage = next,
                            originalReplyMessage = msg.replyTo?.messageId?.takeIf { it.isNotBlank() }?.let { roomMessagesById[it] },
                            senderMember = if (room.isGroup) {
                                val memberUid = msg.senderId.takeIf { it > 0L }
                                    ?: if (msg.isSelf) selfUin else 0L
                                groupMembersById[memberUid]
                            } else null,
                            selfGroupRole = selfGroupRole,
                            isGroup = room.isGroup,
                            selectionMode = selectionMode,
                            highlightedMessageIdState = highlightedMessageIdState,
                            selectedIdsState = selectedIdsState,
                            plusOneMessageIdsState = plusOneMessageIdsState,
                            transitionController = transitionController,
                            focusController = messageFocusController,
                            chronoIndex = idx,
                            isFocusedRow = isFocusedRow,
                            onMentionMember = onMentionMemberFromRow,
                            onFilterBySender = onFilterBySenderFromRow,
                            onManageGroupMember = onManageGroupMember,
                            onCustomMuteMember = onCustomMuteGroupMember,
                            onRepeatMessage = onRepeatMessageFromRow,
                            onToggleSelectById = onToggleSelectById,
                            onEnterSelectionById = onEnterSelectionById,
                            onJumpToMessage = onJumpToMessageCallback,
                            onOpenDateCalendar = onOpenDateCalendarCallback,
                            onOpenImageViewer = onOpenImageViewer,
                            onOpenVideoViewer = onOpenVideoViewer,
                            onOpenForward = onOpenForward,
                            onOpenForwardTarget = onOpenForwardTargetFromRow,
                            onOpenUserProfile = onOpenUserProfile,
                            onOpenContextMenu = onOpenContextMenuFromRow,
                            onOpenReactionUsers = onOpenReactionUsersFromRow,
                            onDoubleClickReply = onDoubleClickReplyFromRow,
                            onAutoRenewImage = onAutoRenewImageFromRow,
                            onAutoRenewReplyImage = onAutoRenewReplyImageFromRow,
                            onViewCardSource = onViewCardSourceFromRow,
                            onHandleActionUrl = onHandleActionUrlFromRow,
                            onReEditRecalled = onReEditRecalledFromRow,
                            onPreviewMessageImage = onPreviewMessageImageFromRow,
                            modifier = Modifier
                                .zIndex(if (isFocusedRow) 10f else 0f)
                                .messageDissolveCapture(
                                    stableKey = meta.stableKey,
                                    controller = dissolveController,
                                )
                                .messageDissolveReplacementReveal(
                                    stableKey = meta.stableKey,
                                    controller = dissolveController,
                                )
                                .animateItem(
                                    fadeInSpec = null,
                                    placementSpec = if (suppressPlacementAnim) null else ChatMessagePlacementAnimSpec,
                                    fadeOutSpec = null,
                                )
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationY = messageFocusController.translationYForItem(idx)
                                    alpha = messageFocusController.alphaForItem(idx)
                                    val s = messageFocusController.scaleForItem(idx)
                                    scaleX = s
                                    scaleY = s
                                },
                        )
                    }

                    if (windowState.isLoadingOlder || isLoadingHistoryForRoom) {
                        item(key = "loading_older", contentType = "loading_older") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        translationY = messageFocusController.translationYForAboveOfFocused()
                                        alpha = messageFocusController.unfocusedAlpha()
                                    }
                                    .padding(vertical = 8.dp),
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
                        item(key = "load_older_btn", contentType = "load_older_btn") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        translationY = messageFocusController.translationYForAboveOfFocused()
                                        alpha = messageFocusController.unfocusedAlpha()
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "点击加载更早消息",
                                    fontSize = 11.sp,
                                    color = liuli.brand,
                                    modifier = Modifier
                                        .clip(ChatLoadButtonShape)
                                        .background(liuli.acrylicBase.copy(alpha = 0.65f))
                                        .clickable {
                                            store.loadOlderMessages(
                                                roomId = room.roomId,
                                                viewportNewestChronoIndex = newestVisibleChronoIndexState.value.takeIf { it >= 0 },
                                            )
                                        }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    } else if (!windowState.isInitialLoading && !isAiAssistantRoom) {
                        item(key = "cloud_backfill_btn", contentType = "cloud_backfill_btn") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isFetchingCloudForRoom) {
                                    Row(
                                        modifier = Modifier
                                            .clip(ChatLoadButtonShape)
                                            .background(liuli.acrylicBase.copy(alpha = 0.65f))
                                            .padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "正在从云端补拉历史…",
                                            fontSize = 11.sp,
                                            color = liuli.onGlassSecondary,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = !isStoppingCloudForRoom) {
                                                    store.stopRoomCloudHistory(room.roomId)
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = MiuixIcons.Close,
                                                contentDescription = "停止拉取历史",
                                                tint = if (isStoppingCloudForRoom) {
                                                    liuli.onGlassSecondary.copy(alpha = 0.45f)
                                                } else {
                                                    liuli.onGlassSecondary
                                                },
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = if (messages.isNotEmpty()) {
                                            "从 QQ 云端补拉更早历史"
                                        } else {
                                            "补拉 QQ 云端历史"
                                        },
                                        fontSize = 11.sp,
                                        color = liuli.brand,
                                        modifier = Modifier
                                            .clip(ChatLoadButtonShape)
                                            .background(liuli.acrylicBase.copy(alpha = 0.65f))
                                            .clickable {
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
                }
                }
            } // 结束消息列表 .layerBackdrop(chatContentBackdrop) 容器

            // 第二层：仅对消息内容本身在顶/底边缘叠加模糊过渡（空白壁纸透明，无矩形边界）
            // 列表静止时复用降采样预烘边缘模糊贴图，彻底消除表情面板动图/悬停重绘时的双倍边缘模糊 FBO 开销。
            if (useFrostedGlass && chatContentBackdrop != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topFadeHeightDp)
                        .chatMessageEdgeBlurOverlay(
                            contentBackdrop = chatContentBackdrop,
                            fromTop = true,
                            contentKeyProvider = chatBackdropRegionSources?.contentKeyProvider,
                            bypassCacheProvider = chatBackdropRegionSources?.bypassCacheProvider,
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
                            contentKeyProvider = chatBackdropRegionSources?.contentKeyProvider,
                            bypassCacheProvider = chatBackdropRegionSources?.bypassCacheProvider,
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
                            contentKeyProvider = chatBackdropRegionSources?.contentKeyProvider,
                            bypassCacheProvider = chatBackdropRegionSources?.bypassCacheProvider,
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
                            contentKeyProvider = chatBackdropRegionSources?.contentKeyProvider,
                            bypassCacheProvider = chatBackdropRegionSources?.bypassCacheProvider,
                        ),
                )
            }

            // 第三层：悬浮控件、顶栏与底栏（置于 .layerBackdrop(chatContentBackdrop) 之外避免递归）
            CompositionLocalProvider(
                LocalBackdrop provides chatOverlayBackdrop,
                LocalLiquidBackdrop provides liquidChatOverlayBackdrop,
                LocalGlassBackdropRegionSources provides chatBackdropRegionSources,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = topOverlayHeightDp,
                            bottom = settledListBottomPaddingDp + multiSelectToHereReserveDp,
                        ),
                ) {
                    DesktopVerticalScrollbarOverlay(
                        listState = listState,
                        reverseLayout = true,
                    )
                }

                // 滚动时顶部居中悬浮日期胶囊（点击打开按日期跳转子界面）
                val scheduledBannerOffsetDp = if (scheduledMessagesForRoom.isNotEmpty()) 54.dp else 0.dp
                WithCachedRegionBackdrop(resetKey = room.roomId) {
                    DesktopChatFloatingDateOverlay(
                        roomId = room.roomId,
                        listState = listState,
                        messageItemMetasState = messageItemMetasState,
                        bottomOffsetState = bottomOffsetState,
                        readyRoomIdState = readyRoomIdState,
                        isProgrammaticScrollingState = isProgrammaticScrollingState,
                        jumpPulseSeqState = floatingDateJumpPulseSeqState,
                        enabled = !selectionMode && !showSessionSearch,
                        onClick = onOpenDateCalendarCallback,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .graphicsLayer {
                                alpha = messageFocusController.unfocusedAlpha(0.32f)
                            }
                            .padding(top = topOverlayHeightDp + scheduledBannerOffsetDp + 10.dp),
                    )
                }

                // 顶部未读定位横幅与 @提及 跳转横幅
                val bannersCoordsRef = remember(room.roomId) { arrayOf<LayoutCoordinates?>(null) }
                val bannersCoordsProvider = remember(bannersCoordsRef) { { bannersCoordsRef[0] } }
                WithCachedRegionBackdrop(
                    resetKey = room.roomId,
                    anchorRegionCoordsProvider = bannersCoordsProvider,
                ) {
                    ChatUnreadAndMentionBannersHost(
                        roomId = room.roomId,
                        isGroup = room.isGroup,
                        store = store,
                        messages = messages,
                        windowState = windowState,
                        unreadTracker = unreadTracker,
                        mentionTracker = mentionTracker,
                        unreadTrackerVersionState = unreadTrackerVersionState,
                        mentionTrackerVersionState = mentionTrackerVersionState,
                        isJumpingToMentionState = isJumpingToMentionState,
                        oldestVisibleChronoIndexState = oldestVisibleChronoIndexState,
                        newestVisibleChronoIndexState = newestVisibleChronoIndexState,
                        onJumpToMessage = onJumpToMessageCallback,
                        onJumpToNextMention = onJumpToNextMentionCallback,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .graphicsLayer {
                                alpha = messageFocusController.unfocusedAlpha(0.32f)
                            }
                            .padding(top = topOverlayHeightDp + scheduledBannerOffsetDp + 10.dp, end = 16.dp)
                            .onPlaced { coords ->
                                bannersCoordsRef[0] = coords.takeIf {
                                    it.isAttached && it.size.width > 0 && it.size.height > 0
                                }
                            },
                    )
                }

                // 右下角回底 / 返回跳转浮钮
                val jumpButtonBottomExtraDp by animateDpAsState(
                    targetValue = if (selectionMode) 48.dp else 10.dp,
                    label = "desktopJumpButtonSelectionOffset",
                )
                WithCachedRegionBackdrop(resetKey = room.roomId) {
                    ChatJumpBottomButtonHost(
                        windowState = windowState,
                        jumpNavigator = jumpNavigator,
                        jumpStateVersionState = jumpStateVersionState,
                        isAtBottomState = isAtBottomState,
                        onClick = onJumpBackOrBottomCallback,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .graphicsLayer {
                                translationY = computeAllBottomPanelsListTranslationPx()
                                alpha = messageFocusController.unfocusedAlpha(0.32f)
                            }
                            .padding(end = 16.dp, bottom = settledListBottomPaddingDp + jumpButtonBottomExtraDp),
                    )
                }

                // 多选模式底部分界线与“选到这里（xx 条）”浮钮
                if (selectionMode) {
                    WithCachedRegionBackdrop(resetKey = room.roomId) {
                        DesktopMultiSelectToHereOverlay(
                            roomId = room.roomId,
                            listState = listState,
                            messagesState = messagesState,
                            selectedIdsState = selectedIdsState,
                            bottomOffsetState = bottomOffsetState,
                            lineFromContainerBottomDp = settledListBottomPaddingDp +
                                MultiSelectToHereLayoutMetrics.DESKTOP_LINE_OFFSET_ABOVE_BAR_DP,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .zIndex(2.5f)
                                .graphicsLayer {
                                    translationY = computeAllBottomPanelsListTranslationPx()
                                    alpha = messageFocusController.unfocusedAlpha(0.32f)
                                }
                                .padding(
                                    bottom = settledListBottomPaddingDp +
                                        MultiSelectToHereLayoutMetrics.DESKTOP_STRIP_GAP_ABOVE_BAR_DP,
                                ),
                        )
                    }
                }

                // 贴纸表情面板浮层：首次打开时按需挂载；关闭超过 120 秒或窗口休眠/最小化时自动卸载释放内存
                val isHibernating = LocalWindowHibernating.current
                // 轻量后台预热常用 64 个表情的量化缩略图（~0.25–1 MiB，与 QqFaceCell/聊天气泡共享缓存键），消除首次打开表情面板卡顿
                LaunchedEffect(density.density, isHibernating) {
                    if (isHibernating) return@LaunchedEffect
                    delay(650L)
                    val pickerFaceTargetPx = quantizeQqFaceDimensionPx(STICKER_PANEL_PICKER_FACE_DP, density.density)
                    val topFaceIds = buildList(STICKER_PANEL_PREWARM_FACE_COUNT) {
                        for (id in QqFaceCatalog.commonPickerIds) {
                            if (size >= STICKER_PANEL_PREWARM_FACE_COUNT) break
                            add(id)
                        }
                        if (size < STICKER_PANEL_PREWARM_FACE_COUNT) {
                            for (id in QqFaceCatalog.superEmojiIds) {
                                if (size >= STICKER_PANEL_PREWARM_FACE_COUNT) break
                                if (id !in this) add(id)
                            }
                        }
                    }
                    prewarmBundledQqFaceBitmaps(topFaceIds, targetSizePx = pickerFaceTargetPx)
                }
                var stickerPanelMountEpoch by remember { mutableIntStateOf(0) }
                var stickerPanelMountedInEpoch by remember(stickerPanelMountEpoch) { mutableStateOf(false) }
                val isStickerPanelActive = stickerDropletState.isVisible || stickerDropletState.isOpen
                LaunchedEffect(isStickerPanelActive, stickerPanelMountEpoch) {
                    if (isStickerPanelActive) {
                        stickerPanelMountedInEpoch = true
                    }
                }
                LaunchedEffect(isStickerPanelActive, isHibernating, stickerPanelMountedInEpoch) {
                    if (isHibernating) {
                        if (currentShowStickerPanel) {
                            currentOnSetShowStickerPanel(false)
                        }
                        if (stickerPanelMountedInEpoch) {
                            stickerPanelMountEpoch += 1
                        }
                    } else if (stickerPanelMountedInEpoch && !isStickerPanelActive) {
                        delay(STICKER_PANEL_IDLE_UNMOUNT_MS)
                        stickerPanelMountEpoch += 1
                    }
                }
                if (!isHibernating) {
                    ChatStickerPanelHost(
                        stickerDropletState = stickerDropletState,
                        resetKey = stickerPanelMountEpoch,
                        prewarm = false,
                        dismissImmediately = isHibernating,
                        messageViewportHeightDpState = messageViewportHeightDpState,
                        messageViewportWidthDpState = messageViewportWidthDpState,
                        insertSeqState = insertSeqState,
                        insertFaceRequestState = insertFaceRequestState,
                        backspaceSeqState = backspaceSeqState,
                        onClose = { currentOnSetShowStickerPanel(false) },
                        onMeasuredHeightPx = { heightPx ->
                            stickerDisplacement.updateMeasuredHeight(with(density) { heightPx.toDp() })
                        },
                        stickerPanelContent = stickerPanelContent,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .zIndex(2f)
                            .graphicsLayer {
                                translationY = computeComposerBannersTranslationPx()
                            }
                            .padding(start = 10.dp, end = 10.dp, bottom = composerWithBannersSettledDp + 6.dp),
                    )
                }

                // 顶部透明标题栏（仅由常驻顶栏驱动 topOverlayHeightDp，避免搜索条水滴展开/收回时
                // 顶部渐隐模糊阴影提前落下或延迟滞留）
                val searchDropletState = rememberDropletAdhesionState(
                    targetOpen = showSessionSearch,
                    resetKey = room.roomId,
                    buttonRadiusDp = 16f,
                )

                val headerCoordsRef = remember(room.roomId) { arrayOf<LayoutCoordinates?>(null) }
                val headerCoordsProvider = remember(headerCoordsRef) { { headerCoordsRef[0] } }
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .zIndex(2f)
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
                        resetKey = room.roomId,
                        anchorRegionCoordsProvider = headerCoordsProvider,
                    ) {
                    val voiceState by store.voiceCallController.state.collectAsState()
                    val groupCodeForVoice = if (room.isGroup && room.roomId < 0L) -room.roomId else 0L
                    val ongoingGroupVoice = if (groupCodeForVoice > 0L) {
                        voiceState.groupCallStatuses[groupCodeForVoice]?.takeIf { it.active && it.memberCount > 0 }
                    } else {
                        null
                    }
                    val joinedThisGroupVoice = groupCodeForVoice > 0L &&
                        voiceState.callKind == VoiceCallKind.GROUP &&
                        voiceState.groupCode == groupCodeForVoice &&
                        voiceState.phase != VoiceCallPhase.IDLE &&
                        voiceState.phase != VoiceCallPhase.ENDED
                    val showGroupVoiceBanner = store.supportsVoiceCall && room.isGroup && ongoingGroupVoice != null && !joinedThisGroupVoice
                    var showGroupVoiceEntrySheet by remember(room.roomId) { mutableStateOf(false) }

                    TransparentChatHeader(
                        room = room,
                        titleBarMode = titleBarMode,
                        isRightPanelExpanded = isRightPanelExpanded,
                        isSearchActive = showSessionSearch,
                        searchDropletState = searchDropletState,
                        onToggleMaximize = onToggleWindowMaximize,
                        onRestoreBeforeDrag = onRestoreBeforeDrag,
                        onOpenRoomProfile = onOpenRoomProfileCallback,
                        onToggleSearch = onToggleSessionSearchCallback,
                        onToggleRightPanel = onToggleRightPanel,
                        showVoiceCallButton = store.supportsVoiceCall && !AiAssistantIds.isAiAssistantRoom(room.roomId),
                        onVoiceCallClick = {
                            if (room.isGroup) {
                                if (joinedThisGroupVoice) {
                                    store.voiceCallController.expandFromFloating()
                                } else {
                                    showGroupVoiceEntrySheet = true
                                }
                            } else {
                                store.startVoiceCall(room.roomId, room.roomName)
                            }
                        },
                    )

                    if (showGroupVoiceBanner) {
                        val bannerCount = maxOf(
                            ongoingGroupVoice?.memberCount ?: 0,
                            if (joinedThisGroupVoice) voiceState.participants.size else 0,
                            1,
                        )
                        VoiceGroupOngoingBanner(
                            memberCount = bannerCount,
                            joinedHere = joinedThisGroupVoice,
                            elapsedSeconds = if (joinedThisGroupVoice) voiceState.elapsedSeconds else 0L,
                            onBannerClick = {
                                if (joinedThisGroupVoice) {
                                    store.voiceCallController.expandFromFloating()
                                } else {
                                    showGroupVoiceEntrySheet = true
                                }
                            },
                            onActionClick = {
                                if (joinedThisGroupVoice) {
                                    store.voiceCallController.expandFromFloating()
                                } else if (voiceState.phase != VoiceCallPhase.IDLE &&
                                    voiceState.phase != VoiceCallPhase.ENDED &&
                                    !joinedThisGroupVoice
                                ) {
                                    showGroupVoiceEntrySheet = true
                                } else {
                                    store.joinGroupVoiceCall(room.roomId, room.roomName)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }

                    if (showGroupVoiceEntrySheet && room.isGroup) {
                        val otherCallName = if (
                            voiceState.phase != VoiceCallPhase.IDLE &&
                            voiceState.phase != VoiceCallPhase.ENDED &&
                            !joinedThisGroupVoice
                        ) {
                            voiceState.peerName.ifBlank {
                                if (voiceState.callKind == VoiceCallKind.GROUP) voiceState.groupCode.toString() else voiceState.peerUin.toString()
                            }
                        } else {
                            null
                        }
                        // Render using a dedicated full-screen Dialog-style overlay above the chat pane.
                        androidx.compose.ui.window.Dialog(
                            onDismissRequest = { showGroupVoiceEntrySheet = false },
                            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                        ) {
                            VoiceGroupEntrySheet(
                                groupName = room.roomName.ifBlank { groupCodeForVoice.toString() },
                                ongoingStatus = ongoingGroupVoice,
                                busyOtherCallName = otherCallName,
                                onConfirm = { startMuted ->
                                    showGroupVoiceEntrySheet = false
                                    if (otherCallName != null) {
                                        store.switchToGroupVoiceCall(room.roomId, room.roomName, startMuted = startMuted)
                                    } else {
                                        store.joinGroupVoiceCall(room.roomId, room.roomName, startMuted = startMuted)
                                    }
                                },
                                onDismiss = { showGroupVoiceEntrySheet = false },
                                groupAvatarContent = {
                                    ChatAvatar(
                                        id = room.roomId,
                                        name = room.roomName,
                                        isGroup = true,
                                        size = 72.dp,
                                    )
                                },
                            )
                        }
                    }
                    }
                }

                // 顶部悬浮条（会话搜索条、语音播放条、云端同步进度条）：独立悬浮于顶栏下方并置于顶栏后一层，
                // 不改变 topOverlayHeightDp，使搜索条水滴从搜索按钮下缘自然钻出并原路收拢回顶栏内部
                val topFloatingBarsCoordsRef = remember(room.roomId) { arrayOf<LayoutCoordinates?>(null) }
                val topFloatingBarsCoordsProvider = remember(topFloatingBarsCoordsRef) { { topFloatingBarsCoordsRef[0] } }
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .zIndex(1f)
                        .padding(top = topOverlayHeightDp)
                        .onPlaced { coords ->
                            if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                                topFloatingBarsCoordsRef[0] = coords
                            }
                        },
                ) {
                    WithCachedRegionBackdrop(
                        resetKey = room.roomId,
                        anchorRegionCoordsProvider = topFloatingBarsCoordsProvider,
                    ) {
                        ChatSessionSearchBarHost(
                            roomId = room.roomId,
                            searchDropletState = searchDropletState,
                            store = store,
                            onJumpToMessage = onJumpToMessageCallback,
                            onClose = onCloseSessionSearchCallback,
                        )

                        ComposerDropletVisibility(
                            visible = scheduledMessagesForRoom.isNotEmpty(),
                            resetKey = room.roomId,
                            style = ComposerDropletStyle.CAPSULE,
                            direction = DropletExpandDirection.DOWN,
                            pivotX = 0.5f,
                            enableBridge = false,
                            panelCornerRadius = 14.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            DesktopScheduledMessagesTopBanner(
                                roomId = room.roomId,
                                items = scheduledMessagesForRoom,
                                onSendNow = { item -> store.sendScheduledMessageNow(item.id, item.roomId) },
                                onEdit = { item -> editingScheduledMessageState.value = item },
                                onCancel = { item -> store.cancelScheduledMessage(item.id, item.roomId) },
                            )
                        }

                        ChatVoicePlaybackTopBarHost(
                            roomId = room.roomId,
                            store = store,
                            onJumpToMessage = onJumpToMessageCallback,
                        )

                        ChatRoomCloudProgressHost(
                            roomId = room.roomId,
                            store = store,
                        )

                        ChatAiSummaryStatusHost(
                            roomId = room.roomId,
                            store = store,
                            isDialogOpen = showAiSummaryDialogState.value,
                            onOpenDialog = { showAiSummaryDialogState.value = true },
                        )
                    }
                }

                // 底部多选操作栏 / 悬浮输入胶囊
                val dragController = LocalDesktopDragController.current
                LaunchedEffect(selectionMode, dragController) {
                    if (selectionMode) {
                        dragController?.updateComposerDropTarget(null, acceptsDrop = false)
                        if (currentShowStickerPanel) {
                            currentOnSetShowStickerPanel(false)
                        }
                    }
                }
                val bottomOverlayCoordsRef = remember(room.roomId) { arrayOf<LayoutCoordinates?>(null) }
                val bottomOverlayCoordsProvider = remember(bottomOverlayCoordsRef) { { bottomOverlayCoordsRef[0] } }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .zIndex(3f)
                        .padding(bottom = bottomSafeInsetDp)
                        .onPlaced { coords ->
                            if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                                bottomOverlayCoordsRef[0] = coords
                            }
                        },
                ) {
                    WithCachedRegionBackdrop(
                        resetKey = room.roomId,
                        anchorRegionCoordsProvider = bottomOverlayCoordsProvider,
                    ) {
                        ChatBottomOverlayHost(
                            store = store,
                            room = room,
                            messagesState = messagesState,
                            messagesProvider = messagesProviderForComposer,
                            pendingAttachments = pendingAttachments,
                            selectionModeState = selectionModeState,
                            selectedIdsState = selectedIdsState,
                            showStickerPanel = showStickerPanel,
                            onToggleStickerPanel = onToggleStickerPanelCallback,
                            stickerDropletState = stickerDropletState,
                            attachDisplacement = attachDisplacement,
                            replyDisplacement = replyDisplacement,
                            editResendDisplacement = editResendDisplacement,
                            insertFaceRequestState = insertFaceRequestState,
                            backspaceSeqState = backspaceSeqState,
                            replaceDraftRequestState = replaceDraftRequestState,
                            externalMentionRequest = externalMentionRequest,
                            onConsumeExternalMention = onConsumeExternalMention,
                            reEditRequestState = reEditRequestState,
                            externalDropTextRequest = externalDropTextRequest,
                            onConsumeExternalDropText = onConsumeExternalDropText,
                            focusComposerRequest = focusComposerRequest,
                            canAutoFocusComposer = canAutoFocusComposer && editingScheduledMessageState.value == null,
                            pendingScreenshotMessagesState = pendingScreenshotMessagesState,
                            pendingQuoteMessagesState = pendingQuoteMessagesState,
                            pendingDeleteMessagesState = pendingDeleteMessagesState,
                            showAiSummaryDialogState = showAiSummaryDialogState,
                            menuAnchorState = menuAnchorState,
                            reactionUsersAnchorState = reactionUsersAnchorState,
                            senderHistoryTargetState = senderHistoryTargetState,
                            viewingCardSourceState = viewingCardSourceState,
                            pendingSaveStickerTargetState = pendingSaveStickerTargetState,
                            onJumpToReply = onJumpToMessageCallback,
                            onHighlightReplyTarget = onHighlightReplyTargetCallback,
                            onOpenForwardTargets = onOpenForwardTargets,
                            onPreviewImages = onOpenImageViewer,
                            onPreviewVideo = onOpenVideoViewer,
                            onOpenAiSummary = { showAiSummaryDialogState.value = true },
                            transitionController = transitionController,
                            onCoreBottomHeightChanged = { coreH ->
                                val total = coreH + bottomSafeInsetDp
                                if (total > 0.dp && total != bottomOverlayHeightDp) {
                                    bottomOverlayHeightDp = total
                                }
                            },
                        )
                    }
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
                    selfUin = selfUin,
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

        // 为消息右键菜单与回应表情栏注入包含真实聊天内容（消息气泡、表情包、图片）的组合 Backdrop，
        // 同时提供局部紧边界快照源，使菜单悬停与水滴动画不再每帧重放整棵消息列表 RenderNode
        CompositionLocalProvider(
            LocalBackdrop provides (if (activeSenderHistory == null) chatOverlayBackdrop else rootBackdrop),
            LocalLiquidBackdrop provides (if (activeSenderHistory == null) liquidChatOverlayBackdrop else liquidRootBackdrop),
            LocalGlassBackdropRegionSources provides (if (activeSenderHistory == null) chatBackdropRegionSources else null),
        ) {
            ChatMessageContextMenuHost(
                store = store,
                roomId = room.roomId,
                isGroup = room.isGroup,
                selfGroupRole = selfGroupRole,
                groupMembersById = groupMembersById,
                mediaCache = mediaCache,
                scope = scope,
                menuAnchorState = menuAnchorState,
                reactionUsersAnchorState = reactionUsersAnchorState,
                roomMessagesById = roomMessagesById,
                menuHitBounds = menuHitBounds,
                focusController = if (activeSenderHistory == null) messageFocusController else null,
                focusSafeTopDp = topFadeHeightDp,
                focusSafeBottomDp = bottomFadeHeightDp,
                selectionModeState = selectionModeState,
                selectedIdsState = selectedIdsState,
                pendingDeleteMessagesState = pendingDeleteMessagesState,
                pendingQuoteMessagesState = pendingQuoteMessagesState,
                senderHistoryTargetState = senderHistoryTargetState,
                viewingCardSourceState = viewingCardSourceState,
                pendingSaveStickerTargetState = pendingSaveStickerTargetState,
                readOnlyMode = activeSenderHistory != null,
                onLocateMessage = if (activeSenderHistory != null) {
                    { msg ->
                        menuAnchorState.value = null
                        reactionUsersAnchorState.value = null
                        senderHistoryTargetState.value = null
                        onJumpToMessageCallback(msg.id)
                    }
                } else {
                    null
                },
                onReply = onDoubleClickReplyFromRow,
                onMentionMember = onMentionMemberFromRow,
                onOpenUserProfile = currentOnOpenUserProfile,
                onOpenVideoViewer = currentOnOpenVideoViewer,
                onOpenForwardTargets = currentOnOpenForwardTargets,
            )
        }

        editingScheduledMessageState.value?.let { editing ->
            val canEditText = isDesktopScheduledItemTextEditable(editing)
            DesktopScheduleSendDialog(
                title = "修改定时消息",
                confirmLabel = "保存修改",
                previewText = if (!canEditText) ScheduledMessageFormatter.formatPreviewText(editing) else null,
                initialScheduledAtMs = editing.scheduledAt,
                editableContent = if (canEditText) editing.content else null,
                allowEmptyContent = editing.mediaSummary != null,
                onDismiss = { editingScheduledMessageState.value = null },
                onConfirm = { newScheduledAtMs, editedText ->
                    editingScheduledMessageState.value = null
                    store.updateScheduledMessage(
                        id = editing.id,
                        scheduledAt = newScheduledAtMs,
                        content = if (canEditText) editedText else null,
                    )
                },
            )
        }

        ChatRoomDialogsHost(
            store = store,
            room = room,
            roomMessagesById = roomMessagesById,
            groupMembersById = groupMembersById,
            dissolveController = dissolveController,
            scope = scope,
            densityPx = density.density,
            selectionModeState = selectionModeState,
            selectedIdsState = selectedIdsState,
            viewingCardSourceState = viewingCardSourceState,
            pendingSaveStickerTargetState = pendingSaveStickerTargetState,
            preferPrependOnSaveState = preferPrependOnSaveState,
            pendingScreenshotMessagesState = pendingScreenshotMessagesState,
            pendingQuoteMessagesState = pendingQuoteMessagesState,
            pendingDeleteMessagesState = pendingDeleteMessagesState,
            showAiSummaryDialogState = showAiSummaryDialogState,
            showDateCalendarState = showDateCalendarState,
            calendarInitialEpochDayState = calendarInitialEpochDayState,
            onJumpToCalendarMessage = onJumpToCalendarMessageCallback,
            onJumpToSummaryMessage = onJumpToMessageCallback,
            onOpenAiSettings = onOpenAiSettings,
        )
        }
    }
}

@Composable
private fun ChatRoomEffectsHost(
    store: AppStore,
    roomId: Long,
    messages: List<Message>,
    messagesState: State<List<Message>>,
    windowState: RoomMessageWindow,
    windowStateState: State<RoomMessageWindow>,
    bottomOffset: Int,
    bottomOffsetState: State<Int>,
    selfUin: Long,
    mediaCache: im.yunluo7.hikaria.data.MediaCacheManager?,
    listState: LazyListState,
    savedRoomAnchors: HashMap<Long, RoomScrollAnchor>,
    scrollRefs: ChatRoomScrollRefs,
    scrollMotionState: ChatScrollMotionState,
    jumpNavigator: ChatJumpNavigator,
    unreadTracker: UnreadAboveTracker,
    mentionTracker: MentionJumpTracker,
    jumpStateVersionState: MutableIntState,
    unreadTrackerVersionState: MutableIntState,
    mentionTrackerVersionState: MutableIntState,
    isJumpingToMentionState: MutableState<Boolean>,
    highlightedMessageIdState: MutableState<String?>,
    plusOneMessageIdsState: MutableState<Set<String>>,
    readyRoomIdState: MutableState<Long?>,
    isProgrammaticScrollingState: MutableState<Boolean>,
    isNavigatingJumpState: MutableState<Boolean>,
    newestVisibleChronoIndexState: State<Int>,
    oldestVisibleChronoIndexState: State<Int>,
    isAtBottomState: State<Boolean>,
    contentReveal: Animatable<Float, *>,
    scrollToTargetAfterWindowUpdate: suspend (String, Boolean) -> Boolean,
) {
    val entryUnread by remember(store, roomId) {
        derivedStateOf { store.roomEntryUnreadByRoom[roomId] }
    }
    val entryMention by remember(store, roomId) {
        derivedStateOf { store.roomEntryMentionByRoom[roomId] }
    }
    val deferredMentions by remember(store, roomId) {
        derivedStateOf { store.deferredMentionsByRoom[roomId].orEmpty() }
    }
    val readyRoomId = readyRoomIdState.value
    val isProgrammaticScrolling = isProgrammaticScrollingState.value

    LaunchedEffect(roomId, messages, windowState.hasMoreNewer) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            if (plusOneMessageIdsState.value.isNotEmpty()) {
                plusOneMessageIdsState.value = emptySet()
            }
            return@LaunchedEffect
        }
        val initial = MessageRepeatPolicy.computePlusOneMessageIds(
            messages = messages,
            isAtLiveTail = !windowState.hasMoreNewer,
        )
        if (plusOneMessageIdsState.value != initial) {
            plusOneMessageIdsState.value = initial
        }
        MediaContentHashCache.revisionFlow.collect {
            val updated = MessageRepeatPolicy.computePlusOneMessageIds(
                messages = messagesState.value,
                isAtLiveTail = !windowStateState.value.hasMoreNewer,
            )
            if (plusOneMessageIdsState.value != updated) {
                plusOneMessageIdsState.value = updated
            }
        }
    }

    val tailImageIndexingTargets = remember(roomId, messages, windowState.hasMoreNewer) {
        if (windowState.hasMoreNewer) {
            emptyList()
        } else {
            MessageRepeatPolicy.tailImageMessagesNeedingHash(messages).flatMap { msg ->
                val roomForMsg = msg.roomId.takeIf { it != 0L } ?: roomId
                msg.files.filter { it.isImage && it.url.isNotBlank() }.map { file ->
                    MediaCacheKey.forMessageFile(roomForMsg, msg.id, file) to file.url
                }
            }
        }
    }
    LaunchedEffect(roomId, tailImageIndexingTargets, mediaCache) {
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

    // 同步未读条横幅状态
    LaunchedEffect(
        roomId,
        entryUnread,
        messages.size,
        readyRoomId,
        windowState.isInitialLoading,
        windowState.hasMoreNewer,
        isProgrammaticScrolling,
    ) {
        val unread = entryUnread
        if (unread != null) {
            unreadTracker.configure(
                unreadCount = unread.first,
                targetMsgId = unread.second,
                displayedMessages = messages,
                allowCaptureBaseline = readyRoomId == roomId &&
                    !windowState.isInitialLoading &&
                    !windowState.hasMoreNewer &&
                    !isProgrammaticScrolling &&
                    messages.isNotEmpty(),
            )
        } else {
            unreadTracker.clear()
        }
        unreadTrackerVersionState.intValue++
    }

    LaunchedEffect(
        roomId,
        entryMention,
        entryUnread,
        messages,
        readyRoomId,
        windowState.isInitialLoading,
        windowState.hasMoreNewer,
        isProgrammaticScrolling,
        selfUin,
    ) {
        val allowBaseline = readyRoomId == roomId &&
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
        val oldestVis = oldestVisibleChronoIndexState.value
        val newestVis = newestVisibleChronoIndexState.value
        if (readyRoomId == roomId &&
            !windowState.isInitialLoading &&
            !windowState.isJumping &&
            !isProgrammaticScrolling &&
            !isNavigatingJumpState.value &&
            !isJumpingToMentionState.value &&
            messages.isNotEmpty() &&
            oldestVis >= 0 &&
            newestVis >= oldestVis
        ) {
            mentionTracker.onViewportUpdated(messages, oldestVis, newestVis)
            if (!mentionTracker.hasPending && entryMention != null) {
                store.dismissRoomEntryMention(roomId)
            }
        }
        mentionTrackerVersionState.intValue++
    }

    LaunchedEffect(roomId, deferredMentions) {
        if (deferredMentions.isNotEmpty() && mentionTracker.syncDeferredIncomingMentions(deferredMentions)) {
            mentionTrackerVersionState.intValue++
        }
    }

    // 打开/切换会话时停在底部或恢复上次阅读锚点
    LaunchedEffect(roomId, messages.isNotEmpty(), windowState.isInitialLoading) {
        if (readyRoomIdState.value == roomId ||
            windowState.isInitialLoading ||
            messages.isEmpty() ||
            store.pendingJumpTarget?.first == roomId ||
            isNavigatingJumpState.value ||
            isProgrammaticScrollingState.value
        ) {
            return@LaunchedEffect
        }
        val saved = savedRoomAnchors[roomId]
        val token = ++scrollRefs.activeScrollToken
        scrollRefs.activeScrollJob?.cancel()
        isProgrammaticScrollingState.value = true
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
            if (scrollRefs.activeScrollToken == token) {
                isProgrammaticScrollingState.value = false
            }
            readyRoomIdState.value = roomId
        }
    }

    val contentReady = readyRoomId == roomId || (!windowState.isInitialLoading && messages.isEmpty())
    LaunchedEffect(roomId, contentReady) {
        if (contentReady) {
            contentReveal.animateTo(
                targetValue = 1f,
                animationSpec = ChatRevealAnimSpec,
            )
        }
    }

    fun refreshViewportAnchorSnapshot(msgs: List<Message>, bOff: Int) {
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        if (msgs.isEmpty() || visibleItems.isEmpty()) return
        val firstIdx = listState.firstVisibleItemIndex
        val exactItem = visibleItems.firstOrNull { it.index == firstIdx }
        if (exactItem != null) {
            if (exactItem.key in DESKTOP_BOTTOM_CHROME_KEYS || exactItem.index < bOff) {
                scrollRefs.wasAnchoredOnBottomChrome = true
            } else {
                scrollRefs.wasAnchoredOnBottomChrome = false
                val chronoIdx = ChatListScrollMath.lazyToChronoIndex(exactItem.index, msgs.size, bOff)
                val anchorMsg = chronoIdx?.let { msgs.getOrNull(it) }
                if (anchorMsg != null && anchorMsg.id.isNotBlank()) {
                    scrollRefs.lastRealAnchorMsgId = anchorMsg.id
                    scrollRefs.lastRealAnchorScrollOffset = listState.firstVisibleItemScrollOffset.coerceAtLeast(0)
                }
            }
        } else if (firstIdx < bOff) {
            scrollRefs.wasAnchoredOnBottomChrome = true
        } else {
            val chronoIdx = ChatListScrollMath.lazyToChronoIndex(firstIdx, msgs.size, bOff)
            val anchorMsg = chronoIdx?.let { msgs.getOrNull(it) }
            if (anchorMsg != null && anchorMsg.id.isNotBlank()) {
                scrollRefs.wasAnchoredOnBottomChrome = false
                scrollRefs.lastRealAnchorMsgId = anchorMsg.id
                scrollRefs.lastRealAnchorScrollOffset = listState.firstVisibleItemScrollOffset.coerceAtLeast(0)
            }
        }
    }

    // 新消息到来时（处于底部或自己发送）保持在最底部；脱离窗口加载更新消息时防止底栏锚点被劫持或越界跳变
    val latestNonSendingId = remember(messages) {
        messages.lastOrNull { !MessageWindowReducer.isActivelySendingPending(it) }?.id
    }
    LaunchedEffect(roomId, messages.lastOrNull()?.id, latestNonSendingId, windowState.hasMoreNewer) {
        val currentIds = messages.mapTo(HashSet(messages.size)) { it.id }
        val newlyAdded = if (scrollRefs.knownMessageIds.isEmpty()) emptyList() else messages.filter { it.id !in scrollRefs.knownMessageIds }
        val newTail = messages.lastOrNull()
        val tailId = newTail?.id
        val tailStableKey = newTail?.let { store.stableMessageKey(it) }
        val prevTailId = scrollRefs.previousTailId
        val wasDetached = scrollRefs.wasDetachedWindow
        val jumpInProgress = isProgrammaticScrollingState.value ||
            isNavigatingJumpState.value ||
            windowState.isJumping ||
            store.pendingJumpTarget?.first == roomId

        if (tailId != null &&
            prevTailId != null &&
            wasDetached &&
            !jumpInProgress &&
            readyRoomIdState.value == roomId &&
            !MessageIdMatcher.isEquivalent(tailId, prevTailId)
        ) {
            withFrameNanos { }
            val latestMsgs = messagesState.value
            val latestWin = store.windowStateFor(roomId)
            val latestBottomOffset = computeDesktopBottomOffset(latestWin)
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            val firstIdx = listState.firstVisibleItemIndex
            val anchorVisItem = visibleItems.firstOrNull { it.index == firstIdx }
            val reanchorTarget = MessageWindowReducer.resolveDetachedNewerPageReanchor(
                messages = latestMsgs,
                previousTailMsgId = prevTailId,
                currentBottomOffset = latestBottomOffset,
                firstVisibleIndex = firstIdx,
                firstVisibleKey = anchorVisItem?.key,
                bottomChromeKeys = DESKTOP_BOTTOM_CHROME_KEYS,
                wasAnchoredOnBottomChrome = scrollRefs.wasAnchoredOnBottomChrome,
                lastRealAnchorMsgId = scrollRefs.lastRealAnchorMsgId,
                lastRealAnchorScrollOffset = scrollRefs.lastRealAnchorScrollOffset,
                hasVisibleItems = visibleItems.isNotEmpty(),
            )
            if (reanchorTarget != null) {
                val token = ++scrollRefs.activeScrollToken
                scrollRefs.activeScrollJob?.cancel()
                isProgrammaticScrollingState.value = true
                try {
                    listState.scrollToItem(reanchorTarget.listIndex, reanchorTarget.scrollOffset)
                } finally {
                    if (scrollRefs.activeScrollToken == token) {
                        isProgrammaticScrollingState.value = false
                    }
                }
            }
            val postMsgs = messagesState.value
            val postWin = store.windowStateFor(roomId)
            val postTail = postMsgs.lastOrNull()
            scrollRefs.previousTailId = postTail?.id
            scrollRefs.previousTailStableKey = postTail?.let { store.stableMessageKey(it) }
            scrollRefs.previousLatestNonSendingId = postMsgs.lastOrNull {
                !MessageWindowReducer.isActivelySendingPending(it)
            }?.id
            scrollRefs.knownMessageIds = postMsgs.mapTo(HashSet(postMsgs.size)) { it.id }
            scrollRefs.wasDetachedWindow = postWin.hasMoreNewer
            refreshViewportAnchorSnapshot(postMsgs, computeDesktopBottomOffset(postWin))
            return@LaunchedEffect
        }

        if (tailId != null && (tailId != prevTailId || latestNonSendingId != scrollRefs.previousLatestNonSendingId)) {
            val wasNull = prevTailId == null
            val isBrandNewSelfTail = newTail.isSelf &&
                tailId != prevTailId &&
                tailStableKey != scrollRefs.previousTailStableKey
            scrollRefs.previousTailId = tailId
            scrollRefs.previousTailStableKey = tailStableKey
            scrollRefs.previousLatestNonSendingId = latestNonSendingId
            if (jumpInProgress) {
                scrollRefs.resetDetachedAnchorTracking()
            } else if (!wasNull &&
                readyRoomIdState.value == roomId &&
                !wasDetached &&
                !windowState.hasMoreNewer
            ) {
                if (isAtBottomState.value || isBrandNewSelfTail) {
                    if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                        val token = ++scrollRefs.activeScrollToken
                        scrollRefs.activeScrollJob?.cancel()
                        isProgrammaticScrollingState.value = true
                        try {
                            listState.scrollToItem(0)
                        } finally {
                            if (scrollRefs.activeScrollToken == token) {
                                isProgrammaticScrollingState.value = false
                            }
                        }
                    }
                } else {
                    val incoming = newlyAdded.ifEmpty { listOf(newTail) }
                    jumpNavigator.onIncomingMessages(incoming, isAtBottom = false)
                    jumpStateVersionState.intValue++
                    if (mentionTracker.onIncomingMessages(incoming, isAtBottom = false, selfUin = store.selfAccount?.uin ?: 0L)) {
                        mentionTrackerVersionState.intValue++
                    }
                }
            }
        } else if (tailId == null) {
            scrollRefs.previousTailId = null
            scrollRefs.previousTailStableKey = null
            scrollRefs.previousLatestNonSendingId = null
            scrollRefs.resetDetachedAnchorTracking()
        }
        scrollRefs.knownMessageIds = currentIds
        scrollRefs.wasDetachedWindow = windowState.hasMoreNewer
        if (tailId != null && !jumpInProgress && readyRoomIdState.value == roomId) {
            refreshViewportAnchorSnapshot(messages, computeDesktopBottomOffset(windowState))
        }
    }

    // 处理从全局搜索或外部打开的跳转目标（仅以 roomId 为 key，避免 consumePendingJumpTarget 触发自身取消）
    LaunchedEffect(roomId) {
        snapshotFlow { store.pendingJumpTarget?.takeIf { it.first == roomId } }
            .filterNotNull()
            .collect {
                val targetId = store.consumePendingJumpTarget(roomId) ?: return@collect
                val reqSeq = ++scrollRefs.jumpRequestSeq
                val token = ++scrollRefs.activeScrollToken
                scrollRefs.activeScrollJob?.cancel()
                scrollRefs.resetDetachedAnchorTracking()
                isNavigatingJumpState.value = true
                isProgrammaticScrollingState.value = true
                try {
                    val localMatch = store.messagesFor(roomId).firstOrNull {
                        MessageIdMatcher.isEquivalent(it.id, targetId)
                    }
                    if (localMatch != null) {
                        scrollToTargetAfterWindowUpdate(localMatch.id, true)
                    } else if (store.loadMessagesAround(roomId, targetId) && scrollRefs.jumpRequestSeq == reqSeq) {
                        withFrameNanos { }
                        scrollToTargetAfterWindowUpdate(targetId, true)
                    } else if (scrollRefs.jumpRequestSeq == reqSeq) {
                        store.emitLocalToast("未能定位该历史消息")
                    }
                } finally {
                    readyRoomIdState.value = roomId
                    if (scrollRefs.activeScrollToken == token) {
                        isProgrammaticScrollingState.value = false
                        isNavigatingJumpState.value = false
                    }
                }
            }
    }

    // 高亮闪烁自动消失
    LaunchedEffect(roomId) {
        snapshotFlow { highlightedMessageIdState.value }
            .distinctUntilChanged()
            .collectLatest { id ->
                if (id != null) {
                    delay(2600L)
                    if (highlightedMessageIdState.value == id) {
                        highlightedMessageIdState.value = null
                    }
                }
            }
    }

    fun saveCurrentRoomAnchor() {
        if (readyRoomIdState.value != roomId || isProgrammaticScrollingState.value) return
        val msgs = messagesState.value
        if (msgs.isEmpty()) return
        val newestVis = newestVisibleChronoIndexState.value
        if (newestVis < 0) return
        val anchorMsg = msgs.getOrNull(newestVis.coerceIn(0, msgs.lastIndex)) ?: return
        savedRoomAnchors[roomId] = RoomScrollAnchor(
            anchorMessageId = anchorMsg.id,
            scrollOffset = listState.firstVisibleItemScrollOffset,
            wasAtBottom = isAtBottomState.value,
        )
    }

    DisposableEffect(roomId, scrollMotionState) {
        onDispose {
            saveCurrentRoomAnchor()
            scrollMotionState.reset()
        }
    }

    // 零重组滚动活跃状态追踪（供动态表情/GIF/视频抽帧让步，并在滚动静置时保存精确像素锚点）
    LaunchedEffect(roomId, listState, scrollMotionState) {
        launch {
            var settledInit = false
            var lastPackedPos = -1L
            snapshotFlow {
                packScrollSample(
                    firstVisibleIndex = listState.firstVisibleItemIndex,
                    firstVisibleOffset = listState.firstVisibleItemScrollOffset,
                    isScrollInProgress = listState.isScrollInProgress,
                )
            }
                .distinctUntilChanged()
                .collect { packed ->
                    val scrolling = (packed and 1L) != 0L
                    val posOnly = packed ushr 2
                    scrollMotionState.onScrollInProgressChanged(scrolling)
                    if (settledInit && posOnly != lastPackedPos) {
                        scrollMotionState.onScrollActivity()
                    }
                    settledInit = true
                    lastPackedPos = posOnly
                    val curMsgs = messagesState.value
                    val curTailId = curMsgs.lastOrNull()?.id
                    val prevTailId = scrollRefs.previousTailId
                    if (readyRoomIdState.value == roomId &&
                        !isProgrammaticScrollingState.value &&
                        !isNavigatingJumpState.value &&
                        !windowStateState.value.isJumping &&
                        curTailId != null &&
                        prevTailId != null &&
                        MessageIdMatcher.isEquivalent(curTailId, prevTailId)
                    ) {
                        refreshViewportAnchorSnapshot(curMsgs, bottomOffsetState.value)
                    }
                }
        }
        var wasScrolling = false
        scrollMotionState.isScrollingFlow.collect { scrolling ->
            if (scrolling) {
                wasScrolling = true
                while (true) {
                    val remaining = scrollMotionState.checkAndComputeRemainingSettleMs()
                    if (remaining <= 0L) break
                    delay(remaining)
                }
            } else if (wasScrolling) {
                wasScrolling = false
                saveCurrentRoomAnchor()
            }
        }
    }

    // 滚动监听：记录阅读锚点 + 自动预加载更早 / 更新消息 + 更新未读计数（仅在可见消息索引变化时触发，不随像素滚动唤醒）
    LaunchedEffect(roomId) {
        var lastTick: DesktopViewportTick? = null
        var lastProcessedMsgs: List<Message>? = null
        snapshotFlow {
            val msgs = messagesState.value
            val win = windowStateState.value
            val roomReady = readyRoomIdState.value == roomId
            val programmatic = isProgrammaticScrollingState.value
            val jumping = win.isJumping || isNavigatingJumpState.value
            val newestVis = newestVisibleChronoIndexState.value
            val oldestVis = oldestVisibleChronoIndexState.value
            if (msgs.isEmpty() || (newestVis < 0 && oldestVis < 0)) {
                null
            } else {
                val atBottom = isAtBottomState.value
                DesktopViewportTick(
                    newestVis = newestVis,
                    oldestVis = oldestVis,
                    atBottom = atBottom,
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
                        savedRoomAnchors[roomId] = RoomScrollAnchor(
                            anchorMessageId = anchorMsg.id,
                            scrollOffset = listState.firstVisibleItemScrollOffset,
                            wasAtBottom = t.atBottom,
                        )
                    }
                    val curTailId = msgs.lastOrNull()?.id
                    val prevTailId = scrollRefs.previousTailId
                    if (!isNavigatingJumpState.value &&
                        !windowStateState.value.isJumping &&
                        curTailId != null &&
                        prevTailId != null &&
                        MessageIdMatcher.isEquivalent(curTailId, prevTailId)
                    ) {
                        refreshViewportAnchorSnapshot(msgs, bottomOffsetState.value)
                    }
                }

                if (t == lastTick && lastProcessedMsgs === msgs) {
                    return@collect
                }
                lastTick = t
                lastProcessedMsgs = msgs

                val beforeUnread = jumpNavigator.unreadBelowCount
                val hadJump = jumpNavigator.hasJumpBack
                if (t.newestVis >= 0) {
                    jumpNavigator.onViewportAdvanced(msgs, t.newestVis)
                }
                if (!t.isProgrammatic && t.atBottom && !t.hasMoreNewer && jumpNavigator.hasJumpBack) {
                    jumpNavigator.clearJumpStack()
                }
                if (jumpNavigator.unreadBelowCount != beforeUnread || jumpNavigator.hasJumpBack != hadJump) {
                    jumpStateVersionState.intValue++
                }
                if (t.oldestVis >= 0) {
                    val wasDismissed = unreadTracker.isDismissed
                    val prevUnread = unreadTracker.peekRemaining(msgs, t.oldestVis)
                    val nextUnread = unreadTracker.onViewportUpdated(msgs, t.oldestVis)
                    if (nextUnread != prevUnread || (!wasDismissed && unreadTracker.isDismissed)) {
                        unreadTrackerVersionState.intValue++
                    }
                    if (t.roomReady && !t.isProgrammatic && !t.hasMoreNewer && nextUnread <= 0 &&
                        store.roomEntryUnreadByRoom.containsKey(roomId)
                    ) {
                        store.dismissRoomUnreadBanner(roomId)
                    }
                }
                if (t.roomReady && !t.isProgrammatic && !isNavigatingJumpState.value && !isJumpingToMentionState.value &&
                    t.oldestVis >= 0 && t.newestVis >= 0
                ) {
                    if (mentionTracker.onViewportUpdated(msgs, t.oldestVis, t.newestVis)) {
                        mentionTrackerVersionState.intValue++
                        if (!mentionTracker.hasPending && store.roomEntryMentionByRoom.containsKey(roomId)) {
                            store.dismissRoomEntryMention(roomId)
                        }
                    }
                }
                if (t.shouldLoadOlder) {
                    store.loadOlderMessages(
                        roomId = roomId,
                        viewportNewestChronoIndex = t.newestVis.takeIf { it >= 0 },
                    )
                }
                if (t.shouldLoadNewer) {
                    store.loadNewerMessages(
                        roomId = roomId,
                        viewportOldestChronoIndex = t.oldestVis.takeIf { it >= 0 },
                    )
                }
            }
    }
}

@Composable
private fun ChatMessageListItem(
    store: AppStore,
    rowRenderPrefs: DesktopChatRowRenderPrefs,
    message: Message,
    meta: DesktopMessageItemMeta,
    prevMessage: Message?,
    nextMessage: Message?,
    originalReplyMessage: Message?,
    senderMember: GroupMember?,
    selfGroupRole: im.yunluo7.hikaria.protocol.GroupRoleRank,
    isGroup: Boolean,
    selectionMode: Boolean,
    highlightedMessageIdState: State<String?>,
    selectedIdsState: State<Set<String>>,
    plusOneMessageIdsState: State<Set<String>>,
    transitionController: MessageEnterTransitionController,
    focusController: MessageFocusController,
    chronoIndex: Int,
    isFocusedRow: Boolean,
    onMentionMember: (GroupMember) -> Unit,
    onFilterBySender: (Long, String) -> Unit,
    onManageGroupMember: (Long, GroupMember) -> Unit,
    onCustomMuteMember: (Long, GroupMember) -> Unit,
    onRepeatMessage: (Message) -> Unit,
    onToggleSelectById: (String) -> Unit,
    onEnterSelectionById: (String) -> Unit,
    onJumpToMessage: (String) -> Unit,
    onOpenDateCalendar: (Long?) -> Unit,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onOpenVideoViewer: (DesktopVideoViewerTarget) -> Unit,
    onOpenForward: (ForwardCardInfo) -> Unit,
    onOpenForwardTarget: (Message) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onOpenContextMenu: (DesktopMessageMenuAnchor) -> Unit,
    onOpenReactionUsers: ((DesktopReactionUsersAnchor) -> Unit)? = null,
    onDoubleClickReply: (Message) -> Unit,
    onAutoRenewImage: (Message) -> Unit,
    onAutoRenewReplyImage: (Message) -> Unit,
    onViewCardSource: (Message) -> Unit,
    onHandleActionUrl: (Message, String) -> Unit,
    onReEditRecalled: (Message) -> Unit,
    onPreviewMessageImage: (Message, MessageFile, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val highlighted by remember(message.id, highlightedMessageIdState) {
        derivedStateOf { highlightedMessageIdState.value == message.id }
    }
    val isSelected by remember(message.id, selectionMode, selectedIdsState) {
        derivedStateOf { selectionMode && message.id in selectedIdsState.value }
    }
    val showPlusOne by remember(message.id, selectionMode, plusOneMessageIdsState) {
        derivedStateOf { !selectionMode && message.id in plusOneMessageIdsState.value }
    }
    val showRawMarkdown by remember(message.roomId, message.id, store) {
        derivedStateOf {
            val effRoomId = message.roomId.takeIf { it != 0L } ?: store.selectedRoomId ?: 0L
            store.isMessageShowingRawMarkdown(effRoomId, message.id)
        }
    }
    val onToggleSelect = remember(message.id, onToggleSelectById) {
        { onToggleSelectById(message.id) }
    }
    val onEnterSelection = remember(message.id, onEnterSelectionById) {
        { onEnterSelectionById(message.id) }
    }

    Column(modifier = modifier) {
        if (meta.showDate && meta.dateLabel.isNotBlank()) {
            DesktopInlineDateDivider(
                label = meta.dateLabel,
                enabled = !selectionMode,
                onClick = {
                    onOpenDateCalendar(meta.dayKey.takeIf { it != Long.MIN_VALUE })
                },
                modifier = if (isFocusedRow) {
                    Modifier.graphicsLayer {
                        translationY = focusController.translationYForAboveOfFocused() -
                            focusController.translationYForItem(chronoIndex)
                        alpha = focusController.unfocusedAlpha()
                    }
                } else {
                    Modifier
                },
            )
        }

        DesktopMessageRow(
            store = store,
            rowPrefs = rowRenderPrefs,
            showRawMarkdown = showRawMarkdown,
            message = message,
            stableKey = meta.stableKey,
            transitionController = transitionController,
            originalReplyMessage = originalReplyMessage,
            senderMember = senderMember,
            selfGroupRole = selfGroupRole,
            onMentionMember = onMentionMember,
            onFilterBySender = onFilterBySender,
            onManageGroupMember = onManageGroupMember,
            onCustomMuteMember = onCustomMuteMember,
            prevMessage = prevMessage,
            nextMessage = nextMessage,
            isGroup = isGroup,
            showDateHeader = meta.showDate,
            nextShowsDateHeader = meta.nextShowsDate,
            highlighted = highlighted,
            selectionMode = selectionMode,
            isSelected = isSelected,
            showPlusOne = showPlusOne,
            onRepeatMessage = onRepeatMessage,
            onToggleSelect = onToggleSelect,
            onEnterSelection = onEnterSelection,
            onJumpToMessage = onJumpToMessage,
            onOpenImageViewer = onOpenImageViewer,
            onOpenVideoViewer = onOpenVideoViewer,
            onOpenForward = onOpenForward,
            onOpenForwardTarget = onOpenForwardTarget,
            onOpenUserProfile = onOpenUserProfile,
            onOpenContextMenu = onOpenContextMenu,
            onOpenReactionUsers = onOpenReactionUsers,
            onDoubleClickReply = onDoubleClickReply,
            onAutoRenewImage = onAutoRenewImage,
            onAutoRenewReplyImage = onAutoRenewReplyImage,
            onViewCardSource = onViewCardSource,
            onHandleActionUrl = onHandleActionUrl,
            onReEditRecalled = onReEditRecalled,
            onPreviewMessageImage = onPreviewMessageImage,
        )
    }
}

@Composable
private fun ChatUnreadAndMentionBannersHost(
    roomId: Long,
    isGroup: Boolean,
    store: AppStore,
    messages: List<Message>,
    windowState: RoomMessageWindow,
    unreadTracker: UnreadAboveTracker,
    mentionTracker: MentionJumpTracker,
    unreadTrackerVersionState: MutableIntState,
    mentionTrackerVersionState: MutableIntState,
    isJumpingToMentionState: State<Boolean>,
    oldestVisibleChronoIndexState: State<Int>,
    newestVisibleChronoIndexState: State<Int>,
    onJumpToMessage: (String) -> Unit,
    onJumpToNextMention: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    var isResolvingUnread by remember(roomId) { mutableStateOf(false) }
    val oldestVis = oldestVisibleChronoIndexState.value
    val newestVis = newestVisibleChronoIndexState.value
    val isJumpingToMention = isJumpingToMentionState.value
    val remainingUnread = unreadTrackerVersionState.intValue.let {
        unreadTracker.peekRemaining(
            messages,
            if (oldestVis >= 0) oldestVis else 0,
        )
    }
    val unreadBannerText = unreadTracker.formatBannerText(remainingUnread, isLoading = isResolvingUnread)
    val mentionDirection = mentionTrackerVersionState.intValue.let {
        mentionTracker.resolveDirection(
            displayedMessages = messages,
            firstVisibleMessageIndex = oldestVis,
            lastVisibleMessageIndex = newestVis,
            hasMoreNewer = windowState.hasMoreNewer,
        )
    }
    val mentionBannerText = if (isGroup) {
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
            modifier = modifier,
        ) {
            if (unreadBannerText != null) {
                GlassPanel(
                    role = GlassPanelRole.CAPSULE,
                    elevated = true,
                    shape = ChatBannerShape,
                    modifier = Modifier.clickable(enabled = !isResolvingUnread) {
                        val entryUnread = store.roomEntryUnreadByRoom[roomId]
                        val explicitId = entryUnread?.second?.takeIf { it.isNotBlank() }
                            ?: unreadTracker.currentTargetMessageId?.takeIf { it.isNotBlank() }
                        val priorUnread = entryUnread?.first ?: 0
                        val nonSystemCount = messages.count { !it.system }
                        val needsRemoteResolve = explicitId == null &&
                            (priorUnread > messages.size || priorUnread > nonSystemCount)
                        if (explicitId != null) {
                            onJumpToMessage(explicitId)
                            unreadTracker.dismiss()
                            unreadTrackerVersionState.intValue++
                            store.dismissRoomUnreadBanner(roomId)
                        } else if (needsRemoteResolve) {
                            if (!store.isBridgeConnected) {
                                store.emitLocalToast("Bifröst 未连接，无法定位更早未读消息")
                                return@clickable
                            }
                            isResolvingUnread = true
                            scope.launch {
                                try {
                                    val remoteResolved = store.roomEntryUnreadByRoom[roomId]?.second?.takeIf { it.isNotBlank() }
                                        ?: store.resolveUnreadTargetMessageId(roomId, priorUnread)?.takeIf { it.isNotBlank() }
                                    val latestMsgs = store.messagesFor(roomId)
                                    val latestNonSystemCount = latestMsgs.count { !it.system }
                                    val resolvedTarget = when {
                                        remoteResolved != null -> remoteResolved
                                        priorUnread <= latestMsgs.size && priorUnread <= latestNonSystemCount ->
                                            unreadTracker.resolveTargetMessageId(latestMsgs)
                                        else -> null
                                    }
                                    if (!resolvedTarget.isNullOrBlank()) {
                                        onJumpToMessage(resolvedTarget)
                                        unreadTracker.dismiss()
                                        unreadTrackerVersionState.intValue++
                                        store.dismissRoomUnreadBanner(roomId)
                                    } else {
                                        store.emitLocalToast("未能定位未读消息起点，请稍后重试")
                                    }
                                } finally {
                                    isResolvingUnread = false
                                }
                            }
                        } else {
                            val localTarget = unreadTracker.resolveTargetMessageId(messages)
                            if (!localTarget.isNullOrBlank()) {
                                onJumpToMessage(localTarget)
                                unreadTracker.dismiss()
                                unreadTrackerVersionState.intValue++
                                store.dismissRoomUnreadBanner(roomId)
                            }
                        }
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
                    shape = ChatBannerShape,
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
                                onJumpToNextMention()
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
                                        mentionTrackerVersionState.intValue++
                                        store.dismissRoomEntryMention(roomId)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopMultiSelectToHereOverlay(
    roomId: Long,
    listState: LazyListState,
    messagesState: State<List<Message>>,
    selectedIdsState: MutableState<Set<String>>,
    bottomOffsetState: State<Int>,
    lineFromContainerBottomDp: Dp,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val density = LocalDensity.current
    val currentLineFromBottomDpState = rememberUpdatedState(lineFromContainerBottomDp)

    val cutoffIndexState = remember(roomId, listState, density) {
        derivedStateOf {
            val messages = messagesState.value
            if (messages.isEmpty()) {
                -1
            } else {
                val lineFromBottomPx = with(density) { currentLineFromBottomDpState.value.roundToPx() }
                MultiSelectRangePolicy.resolveCutoffIndexFromLayout(
                    layoutInfo = listState.layoutInfo,
                    messageCount = messages.size,
                    bottomOffset = bottomOffsetState.value,
                    lineFromContainerBottomPx = lineFromBottomPx,
                    reverseLayout = true,
                )
            }
        }
    }

    val planState = remember(roomId, cutoffIndexState, selectedIdsState) {
        derivedStateOf {
            val selectedIds = selectedIdsState.value
            MultiSelectRangePolicy.resolvePlan(
                messages = messagesState.value,
                cutoffIndex = cutoffIndexState.value,
                selectedIds = selectedIds,
            )
        }
    }

    val plan = planState.value
    var lastCount by remember(roomId) { mutableIntStateOf(0) }
    if (plan != null) {
        lastCount = plan.totalSelectedCountAfterApply
    }

    val accent = liuli.brand
    val lineColor = accent.copy(alpha = if (liuli.isDark) 0.72f else 0.58f)
    val lineBackingColor = if (liuli.isDark) {
        Color.Black.copy(alpha = 0.28f)
    } else {
        Color.White.copy(alpha = 0.65f)
    }

    Box(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = plan != null,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.94f, animationSpec = tween(150)),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.94f, animationSpec = tween(120)),
        ) {
            MultiSelectToHereLineLayout(
                lineColor = lineColor,
                lineBackingColor = lineBackingColor,
                horizontalPadding = 16.dp,
            ) {
                GlassPanel(
                    role = GlassPanelRole.CAPSULE,
                    elevated = true,
                    shape = CircleShape,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .border(
                                width = 0.75.dp,
                                color = accent.copy(alpha = if (liuli.isDark) 0.42f else 0.30f),
                                shape = CircleShape,
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(enabled = plan != null) {
                                val currentPlan = planState.value ?: return@clickable
                                val currentSelected = selectedIdsState.value
                                val idsToAdd = MultiSelectRangePolicy.collectRangeIdsToSelect(
                                    messages = messagesState.value,
                                    anchorIndex = currentPlan.anchorIndex,
                                    cutoffIndex = currentPlan.cutoffIndex,
                                    selectedIds = currentSelected,
                                )
                                if (idsToAdd.isNotEmpty()) {
                                    selectedIdsState.value = currentSelected + idsToAdd
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        MultiSelectToHereIcon(tint = accent)
                        Text(
                            text = MultiSelectRangePolicy.formatSelectToHereLabel(
                                plan?.totalSelectedCountAfterApply ?: lastCount,
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = accent,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatJumpBottomButtonHost(
    windowState: RoomMessageWindow,
    jumpNavigator: ChatJumpNavigator,
    jumpStateVersionState: MutableIntState,
    isAtBottomState: State<Boolean>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val isAtBottom = isAtBottomState.value
    val badgeText = jumpStateVersionState.intValue.let {
        jumpNavigator.formatBadgeText(windowState.deferredIncomingCount)
    }
    if (!isAtBottom || jumpNavigator.hasJumpBack || windowState.hasMoreNewer) {
        GlassPanel(
            role = GlassPanelRole.CAPSULE,
            elevated = true,
            shape = ChatJumpButtonShape,
            modifier = modifier.clickable(onClick = onClick),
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
}

private data class ChatBackdropRegionSnapshotKey(
    val roomId: Long,
    val rootVersion: Long,
    val chatWidth: Int,
    val chatHeight: Int,
    val firstVisibleIndex: Int,
    val firstVisibleOffset: Int,
    val visibleItemCount: Int = 0,
    val visibleMessagesHash: Int = 0,
    val bottomMessageId: String? = null,
    val bottomMessageContentHash: Int = 0,
    val bottomMessageReactionsHash: Int = 0,
    val bottomMessageDeleted: Boolean = false,
    val topVisibleIndex: Int = -1,
    val topVisibleOffset: Int = 0,
    val topVisibleSize: Int = 0,
    val topVisibleKey: Any? = null,
    val topMessageId: String? = null,
    val topMessageContentHash: Int = 0,
    val topMessageReactionsHash: Int = 0,
    val topMessageDeleted: Boolean = false,
    val messageCount: Int,
    val lastMessageId: String?,
    val lastMessageReactions: Any?,
    val lastMessageContentHash: Int,
    val lastMessageDeleted: Boolean,
    val mediaDecodeVersion: Long = 0L,
    val selectionMode: Boolean = false,
    val selectedCount: Int = 0,
    val highlightedMessageId: String? = null,
    val topOverlayHeightDp: Int = 0,
    val bottomOverlayHeightDp: Int = 0,
    val settledBottomPaddingDp: Int = 0,
    val panelShiftPx: Int = 0,
    val hasScheduledBanner: Boolean = false,
    val contentRevealSettled: Boolean = true,
    val focusedMessageKey: String? = null,
    val isFocusSettled: Boolean = false,
)

@Composable
private fun ChatStickerPanelHost(
    stickerDropletState: DropletAdhesionState,
    resetKey: Any?,
    prewarm: Boolean,
    dismissImmediately: Boolean = false,
    messageViewportHeightDpState: MutableFloatState,
    messageViewportWidthDpState: MutableFloatState,
    insertSeqState: MutableIntState,
    insertFaceRequestState: MutableState<Pair<Long, String>?>,
    backspaceSeqState: MutableIntState,
    onClose: () -> Unit,
    onMeasuredHeightPx: ((Int) -> Unit)? = null,
    stickerPanelContent: @Composable (onInsertFace: (String) -> Unit, onBackspace: () -> Unit, onClose: () -> Unit, maxHeightDp: Float, maxWidthDp: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxStickerPanelHeightDp = computeDesktopMaxEmojiPanelHeightDp(messageViewportHeightDpState.floatValue)
    val maxStickerPanelWidthDp = computeDesktopMaxEmojiPanelWidthDp(messageViewportWidthDpState.floatValue)
    val onInsertFace = remember(insertSeqState, insertFaceRequestState) {
        { faceToken: String ->
            insertSeqState.intValue += 1
            insertFaceRequestState.value = insertSeqState.intValue.toLong() to faceToken
        }
    }
    val onBackspace = remember(backspaceSeqState) {
        { backspaceSeqState.intValue += 1 }
    }
    val panelCoordsRef = remember(resetKey) { arrayOf<LayoutCoordinates?>(null) }
    val panelCoordsProvider = remember(panelCoordsRef) { { panelCoordsRef[0] } }
    WithCachedRegionBackdrop(
        resetKey = resetKey,
        anchorRegionCoordsProvider = panelCoordsProvider,
        extraBottomPaddingDp = 48.dp,
    ) {
        WarmDropletAdhesionPanelHost(
            state = stickerDropletState,
            resetKey = resetKey,
            premount = prewarm,
            premeasureOnMount = prewarm,
            dismissImmediately = dismissImmediately,
            anchorPivotX = 0.08f,
            panelCornerRadius = 16.dp,
            anchorBelowGap = 8.dp,
            shadowBleed = 22.dp,
            onMeasuredHeightPx = onMeasuredHeightPx,
            modifier = modifier.onPlaced { coords ->
                if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                    panelCoordsRef[0] = coords
                }
            },
        ) {
            stickerPanelContent(
                onInsertFace,
                onBackspace,
                onClose,
                maxStickerPanelHeightDp,
                maxStickerPanelWidthDp,
            )
        }
    }
}

@Composable
private fun ChatSessionSearchBarHost(
    roomId: Long,
    searchDropletState: DropletAdhesionState,
    store: AppStore,
    onJumpToMessage: (String) -> Unit,
    onClose: () -> Unit,
) {
    var searchQuery by remember(roomId) { mutableStateOf("") }
    var searchCursorIdx by remember(roomId) { mutableIntStateOf(0) }
    DropletAdhesionPanelHost(
        state = searchDropletState,
        direction = DropletExpandDirection.DOWN,
        anchorPivotX = 0.88f,
        panelCornerRadius = 12.dp,
        anchorBelowGap = 6.dp,
        shadowBleed = 18.dp,
        includeButtonCap = false,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        val results = store.remoteSearchResults.orEmpty()
        SessionSearchBar(
            query = searchQuery,
            onQueryChange = { q ->
                searchQuery = q
                searchCursorIdx = 0
                if (q.isNotBlank()) {
                    store.searchMessagesRemote(roomId, q)
                } else {
                    store.clearRemoteSearch()
                }
            },
            results = results,
            currentIndex = searchCursorIdx,
            isSearching = store.isSearchingRemote,
            onStepResult = { delta ->
                val list = store.remoteSearchResults.orEmpty()
                if (list.isNotEmpty()) {
                    val nextIdx = (searchCursorIdx + delta).coerceIn(0, list.lastIndex)
                    searchCursorIdx = nextIdx
                    onJumpToMessage(list[nextIdx].id)
                }
            },
            onClose = onClose,
        )
    }
}

@Composable
private fun ChatVoicePlaybackTopBarHost(
    roomId: Long,
    store: AppStore,
    onJumpToMessage: (String) -> Unit,
) {
    val isVisible by remember {
        derivedStateOf {
            DesktopVoicePlaybackController.activeMessageId != null && !DesktopVoicePlaybackController.isPreviewMode
        }
    }
    ComposerDropletVisibility(
        visible = isVisible,
        resetKey = roomId,
        style = ComposerDropletStyle.CAPSULE,
        direction = DropletExpandDirection.DOWN,
        pivotX = 0.5f,
        enableBridge = false,
        panelCornerRadius = 14.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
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
                    if (targetRoom == roomId) {
                        onJumpToMessage(targetMsg)
                    } else {
                        store.openRoomAndJumpToMessage(targetRoom, targetMsg)
                    }
                }
            },
            onClose = { DesktopVoicePlaybackController.stop() },
        )
    }
}

@Composable
private fun ChatAiSummaryStatusHost(
    roomId: Long,
    store: AppStore,
    isDialogOpen: Boolean,
    onOpenDialog: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    if (AiAssistantIds.isAiAssistantRoom(roomId)) {
        val isGen by remember(store) { derivedStateOf { store.aiAssistantGenerating } }
        val statusHint by remember(store) { derivedStateOf { store.aiAssistantStatusHint } }
        val followUpMode by remember(store) { derivedStateOf { store.aiAssistantProfile.followUpMode } }
        val queuedMessages by remember(store) { derivedStateOf { store.aiAssistantQueuedMessages } }
        val pendingSteerMessages by remember(store) { derivedStateOf { store.aiAssistantPendingSteerMessages } }
        val showBar = isGen || queuedMessages.isNotEmpty() || pendingSteerMessages.isNotEmpty()
        ComposerDropletVisibility(
            visible = showBar,
            resetKey = roomId,
            style = ComposerDropletStyle.CAPSULE,
            direction = DropletExpandDirection.DOWN,
            pivotX = 0.5f,
            enableBridge = false,
            panelCornerRadius = 20.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                AiAssistantGeneratingBar(
                    statusHint = statusHint,
                    isDark = liuli.isDark,
                    onStop = { store.stopAiAssistantGeneration() },
                    isGenerating = isGen,
                    followUpMode = followUpMode,
                    onFollowUpModeChange = { store.setAiAssistantFollowUpMode(it) },
                    queuedMessages = queuedMessages,
                    pendingSteerMessages = pendingSteerMessages,
                    onPromoteQueuedToSteer = { store.promoteQueuedAiAssistantMessageToSteer(it) },
                    onRemoveQueued = { store.removeQueuedAiAssistantMessage(it) },
                    onSendNextQueued = { store.sendNextQueuedAiAssistantMessageNow() },
                    onClearQueued = { store.clearQueuedAiAssistantMessages() },
                )
            }
        }
        return
    }
    val summaryState by remember(store, roomId) {
        derivedStateOf { store.aiSummaryStateFor(roomId) }
    }
    val visible = !isDialogOpen && summaryState?.shouldShowStatusBanner == true
    val forwardSummaryState by remember(store, roomId) {
        derivedStateOf { store.activeBackgroundForwardSummaryForRoom(roomId) }
    }
    val forwardVisible = forwardSummaryState != null
    Column(modifier = Modifier.fillMaxWidth()) {
        ComposerDropletVisibility(
            visible = visible,
            resetKey = roomId,
            style = ComposerDropletStyle.CAPSULE,
            direction = DropletExpandDirection.DOWN,
            pivotX = 0.5f,
            enableBridge = false,
            panelCornerRadius = 18.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            summaryState?.let { state ->
                DesktopAiSummaryStatusPill(
                    state = state,
                    onOpen = onOpenDialog,
                    onStop = { store.stopAiSummary(roomId) },
                    onDismissBanner = { store.dismissAiSummaryBanner(roomId) },
                )
            }
        }
        ComposerDropletVisibility(
            visible = forwardVisible,
            resetKey = forwardSummaryState?.summaryKey ?: roomId,
            style = ComposerDropletStyle.CAPSULE,
            direction = DropletExpandDirection.DOWN,
            pivotX = 0.5f,
            enableBridge = false,
            panelCornerRadius = 18.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            forwardSummaryState?.let { fwdState ->
                DesktopAiForwardSummaryStatusPill(
                    state = fwdState,
                    onOpen = {
                        store.openAiForwardSummaryDialog(
                            card = fwdState.toForwardCard(),
                            sourceRoomId = fwdState.sourceRoomId,
                            sourceRoomName = fwdState.sourceRoomName,
                            autoStart = false,
                        )
                    },
                    onStop = { store.stopAiForwardSummary(fwdState.summaryKey) },
                    onDismissBanner = { store.dismissAiForwardSummaryBanner(fwdState.summaryKey) },
                )
            }
        }
    }
}

@Composable
private fun ChatRoomCloudProgressHost(
    roomId: Long,
    store: AppStore,
) {
    val liuli = LocalLiuliPalette.current
    val activeRoomProgress by remember(store, roomId) {
        derivedStateOf { store.roomHistoryProgressByRoom[roomId] }
    }
    val isStoppingRoomCloud by remember(store, roomId) {
        derivedStateOf { roomId in store.stoppingCloudHistoryRoomIds }
    }
    val isFetchingRoomCloud by remember(store, roomId) {
        derivedStateOf {
            val progress = store.roomHistoryProgressByRoom[roomId]
            (roomId in store.fetchingCloudHistoryRoomIds) ||
                (progress?.active == true && progress.fetchedCount > 0)
        }
    }
    ComposerDropletVisibility(
        visible = isFetchingRoomCloud,
        resetKey = roomId,
        style = ComposerDropletStyle.CAPSULE,
        direction = DropletExpandDirection.DOWN,
        pivotX = 0.5f,
        enableBridge = false,
        panelCornerRadius = 18.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        val progress = activeRoomProgress
        val progressText = if (progress != null && progress.pages > 0) {
            "正在拉取云端历史 · 新增 ${progress.fetchedCount} 条 (第 ${progress.pages} 页)"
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
                shape = ChatCloudPillShape,
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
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
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isStoppingRoomCloud) {
                                store.stopRoomCloudHistory(roomId)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = "停止拉取历史",
                            tint = if (isStoppingRoomCloud) {
                                liuli.onGlassSecondary.copy(alpha = 0.45f)
                            } else {
                                liuli.onGlassSecondary
                            },
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBottomOverlayHost(
    store: AppStore,
    room: Room,
    messagesState: State<List<Message>>,
    messagesProvider: () -> List<Message>,
    pendingAttachments: MutableList<PendingAttachmentItem>,
    selectionModeState: MutableState<Boolean>,
    selectedIdsState: MutableState<Set<String>>,
    showStickerPanel: Boolean,
    onToggleStickerPanel: () -> Unit,
    stickerDropletState: DropletAdhesionState? = null,
    attachDisplacement: ComposerPanelDisplacementHandle? = null,
    replyDisplacement: ComposerPanelDisplacementHandle? = null,
    editResendDisplacement: ComposerPanelDisplacementHandle? = null,
    insertFaceRequestState: MutableState<Pair<Long, String>?>,
    backspaceSeqState: MutableIntState,
    replaceDraftRequestState: MutableState<Pair<Long, String>?>,
    externalMentionRequest: Pair<Long, GroupMember>?,
    onConsumeExternalMention: (Long) -> Unit,
    reEditRequestState: MutableState<Pair<Long, Message>?>,
    externalDropTextRequest: ComposerTextInsertRequest?,
    onConsumeExternalDropText: (Long) -> Unit,
    focusComposerRequest: Long,
    canAutoFocusComposer: Boolean,
    pendingScreenshotMessagesState: MutableState<List<Message>?>,
    pendingQuoteMessagesState: MutableState<List<Message>?>,
    pendingDeleteMessagesState: MutableState<List<Message>?>,
    showAiSummaryDialogState: MutableState<Boolean>,
    menuAnchorState: MutableState<DesktopMessageMenuAnchor?>,
    reactionUsersAnchorState: MutableState<DesktopReactionUsersAnchor?>,
    senderHistoryTargetState: MutableState<Pair<Long, String>?>,
    viewingCardSourceState: MutableState<String?>,
    pendingSaveStickerTargetState: MutableState<Triple<String, String?, java.io.File?>?>,
    onJumpToReply: (String) -> Unit,
    onHighlightReplyTarget: (String) -> Unit,
    onOpenForwardTargets: (ForwardTargetRequest) -> Unit,
    onPreviewImages: (urls: List<String>, initialIndex: Int) -> Unit,
    onPreviewVideo: (DesktopVideoViewerTarget) -> Unit,
    onOpenAiSummary: () -> Unit,
    transitionController: MessageEnterTransitionController,
    onCoreBottomHeightChanged: (Dp) -> Unit = {},
) {
    val liuli = LocalLiuliPalette.current
    val density = LocalDensity.current
    val selectionMode = selectionModeState.value
    if (selectionMode) {
        val selectedIds = selectedIdsState.value
        GlassPanel(
            shape = ChatSelectionBarShape,
            elevated = true,
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { size ->
                    val h = with(density) { size.height.toDp() }
                    if (h > 0.dp) onCoreBottomHeightChanged(h)
                }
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
                            selectionModeState.value = false
                            selectedIdsState.value = emptySet()
                        },
                    )
                    TextButton(
                        text = "生成截图",
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val chosen = messagesState.value.filter { it.id in selectedIdsState.value }
                            if (chosen.isNotEmpty()) {
                                pendingScreenshotMessagesState.value = chosen
                            }
                        },
                    )
                    if (store.prefsState.quoteEnabled) {
                        TextButton(
                            text = "Quote",
                            enabled = selectedIds.isNotEmpty(),
                            onClick = {
                                val chosen = messagesState.value.filter {
                                    it.id in selectedIdsState.value &&
                                        ChatQuoteFormatter.canQuoteMessage(it, store.prefsState.antiRecallEnabled)
                                }
                                if (chosen.isNotEmpty()) {
                                    pendingQuoteMessagesState.value = chosen
                                } else {
                                    store.emitLocalToast("所选消息暂不支持生成 Quote")
                                }
                            },
                        )
                    }
                    TextButton(
                        text = "转发",
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val chosen = messagesState.value.filter { it.id in selectedIdsState.value }
                            if (chosen.isNotEmpty()) {
                                onOpenForwardTargets(ForwardTargetRequest(chosen, merged = false))
                            }
                            selectionModeState.value = false
                            selectedIdsState.value = emptySet()
                        },
                    )
                    TextButton(
                        text = "删除",
                        colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val chosen = messagesState.value.filter { it.id in selectedIdsState.value }
                            if (chosen.isNotEmpty()) {
                                pendingDeleteMessagesState.value = chosen
                            }
                        },
                    )
                    if (!AiAssistantIds.isAiAssistantRoom(room.roomId)) {
                        TextButton(
                            text = "合并转发",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            enabled = selectedIds.isNotEmpty(),
                            onClick = {
                                val chosen = messagesState.value.filter { it.id in selectedIdsState.value }
                                if (chosen.isNotEmpty()) {
                                    onOpenForwardTargets(ForwardTargetRequest(chosen, merged = true))
                                }
                                selectionModeState.value = false
                                selectedIdsState.value = emptySet()
                            },
                        )
                    }
                }
            }
        }
    } else {
        val canAutoFocus by remember(
            canAutoFocusComposer,
            selectionModeState,
            pendingScreenshotMessagesState,
            pendingQuoteMessagesState,
            pendingDeleteMessagesState,
            showAiSummaryDialogState,
            menuAnchorState,
            reactionUsersAnchorState,
            senderHistoryTargetState,
            viewingCardSourceState,
            pendingSaveStickerTargetState,
        ) {
            derivedStateOf {
                canAutoFocusComposer &&
                    !selectionModeState.value &&
                    pendingScreenshotMessagesState.value == null &&
                    pendingQuoteMessagesState.value == null &&
                    pendingDeleteMessagesState.value == null &&
                    !showAiSummaryDialogState.value &&
                    menuAnchorState.value == null &&
                    reactionUsersAnchorState.value == null &&
                    senderHistoryTargetState.value == null &&
                    viewingCardSourceState.value == null &&
                    pendingSaveStickerTargetState.value == null
            }
        }
        val onConsumeExternalInsert = remember(insertFaceRequestState) {
            { seq: Long ->
                if (insertFaceRequestState.value?.first == seq) {
                    insertFaceRequestState.value = null
                }
            }
        }
        val onConsumeExternalBackspace = remember(backspaceSeqState) {
            { seq: Long ->
                if (backspaceSeqState.intValue.toLong() == seq) {
                    backspaceSeqState.intValue = 0
                }
            }
        }
        val onConsumeExternalReplaceDraft = remember(replaceDraftRequestState) {
            { seq: Long ->
                if (replaceDraftRequestState.value?.first == seq) {
                    replaceDraftRequestState.value = null
                }
            }
        }
        val onConsumeExternalReEdit = remember(reEditRequestState) {
            { seq: Long ->
                if (reEditRequestState.value?.first == seq) {
                    reEditRequestState.value = null
                }
            }
        }
        ChatComposer(
            store = store,
            room = room,
            pendingAttachments = pendingAttachments,
            showStickerPanel = showStickerPanel,
            onToggleStickerPanel = onToggleStickerPanel,
            stickerDropletState = stickerDropletState,
            attachDisplacement = attachDisplacement,
            replyDisplacement = replyDisplacement,
            editResendDisplacement = editResendDisplacement,
            externalInsertRequest = insertFaceRequestState.value,
            onConsumeExternalInsert = onConsumeExternalInsert,
            externalBackspaceRequest = backspaceSeqState.intValue.toLong(),
            onConsumeExternalBackspace = onConsumeExternalBackspace,
            externalReplaceDraftRequest = replaceDraftRequestState.value,
            onConsumeExternalReplaceDraft = onConsumeExternalReplaceDraft,
            externalMentionRequest = externalMentionRequest,
            onConsumeExternalMention = onConsumeExternalMention,
            externalReEditRequest = reEditRequestState.value,
            onConsumeExternalReEdit = onConsumeExternalReEdit,
            externalDropTextRequest = externalDropTextRequest,
            onConsumeExternalDropText = onConsumeExternalDropText,
            externalFocusRequest = focusComposerRequest,
            canAutoFocus = canAutoFocus,
            onJumpToReply = onJumpToReply,
            onHighlightReplyTarget = onHighlightReplyTarget,
            onPreviewImages = onPreviewImages,
            onPreviewVideo = onPreviewVideo,
            onOpenAiSummary = onOpenAiSummary,
            transitionController = transitionController,
            onCoreHeightChanged = onCoreBottomHeightChanged,
            modifier = Modifier.padding(horizontal = 10.dp),
            messagesProvider = messagesProvider,
        )
    }
}

@Composable
private fun ChatMessageContextMenuHost(
    store: AppStore,
    roomId: Long,
    isGroup: Boolean,
    selfGroupRole: im.yunluo7.hikaria.protocol.GroupRoleRank,
    groupMembersById: Map<Long, GroupMember>,
    mediaCache: im.yunluo7.hikaria.data.MediaCacheManager?,
    scope: kotlinx.coroutines.CoroutineScope,
    menuAnchorState: MutableState<DesktopMessageMenuAnchor?>,
    reactionUsersAnchorState: MutableState<DesktopReactionUsersAnchor?>,
    roomMessagesById: Map<String, Message>,
    menuHitBounds: DesktopMessageMenuHitBounds? = null,
    focusController: MessageFocusController? = null,
    focusSafeTopDp: Dp = 0.dp,
    focusSafeBottomDp: Dp = 0.dp,
    selectionModeState: MutableState<Boolean>,
    selectedIdsState: MutableState<Set<String>>,
    pendingDeleteMessagesState: MutableState<List<Message>?>,
    pendingQuoteMessagesState: MutableState<List<Message>?>,
    senderHistoryTargetState: MutableState<Pair<Long, String>?>,
    viewingCardSourceState: MutableState<String?>,
    pendingSaveStickerTargetState: MutableState<Triple<String, String?, java.io.File?>?>,
    readOnlyMode: Boolean = false,
    onLocateMessage: ((Message) -> Unit)? = null,
    onReply: (Message) -> Unit,
    onMentionMember: (GroupMember) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onOpenVideoViewer: (DesktopVideoViewerTarget) -> Unit,
    onOpenForwardTargets: (ForwardTargetRequest) -> Unit,
) {
    val menuAnchor = menuAnchorState.value
    val isAiAssistantRoom = AiAssistantIds.isAiAssistantRoom(roomId)
    LaunchedEffect(menuAnchor?.message?.id, roomId, selfGroupRole, isAiAssistantRoom) {
        val anchorMsg = menuAnchor?.message
        if (!isAiAssistantRoom && anchorMsg != null && GroupManagementPolicy.canManageEssence(isGroup, anchorMsg, selfGroupRole)) {
            store.ensureGroupEssenceIndexLoaded(roomId)
        }
    }

    val roomEssenceIndex by remember(store, roomId) {
        derivedStateOf { store.groupEssenceIndexByRoom[roomId] }
    }
    DesktopMessageContextMenu(
        anchor = menuAnchor,
        isGroup = isGroup,
        antiRecallEnabled = store.prefsState.antiRecallEnabled,
        canSetMessageReaction = !readOnlyMode && !isAiAssistantRoom && store.canSetMessageReaction,
        readOnlyMode = readOnlyMode,
        isAiAssistantRoom = isAiAssistantRoom,
        recentReactionKeys = store.prefsState.recentReactionKeys,
        selfRole = selfGroupRole,
        groupMembersById = groupMembersById,
        hitBounds = menuHitBounds,
        focusController = focusController,
        focusSafeTopDp = focusSafeTopDp,
        focusSafeBottomDp = focusSafeBottomDp,
        resolveEssenceState = { msg ->
            GroupManagementPolicy.resolveMessageEssenceState(roomId, msg, roomEssenceIndex)
        },
        onDismiss = { menuAnchorState.value = null },
        onReact = { msg, choice ->
            menuAnchorState.value = null
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            store.toggleReaction(targetRoomId, msg.id, choice)
        },
        onReply = { msg ->
            menuAnchorState.value = null
            onReply(msg)
        },
        onMention = { msg ->
            menuAnchorState.value = null
            onMentionMember(resolveMentionTargetFromMessage(msg, groupMembersById))
        },
        onRepeat = { msg ->
            menuAnchorState.value = null
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            store.repeatMessage(targetRoomId, msg)
        },
        onSummarizeForward = { card ->
            menuAnchorState.value = null
            store.openAiForwardSummaryDialog(
                card = card,
                sourceRoomId = roomId,
                autoStart = true,
            )
        },
        onRegenerateAiMessage = { msg ->
            menuAnchorState.value = null
            store.regenerateAiAssistantReply(msg.id)
        },
        onStopAiGeneration = {
            menuAnchorState.value = null
            store.stopAiAssistantGeneration()
        },
        onResendAiMessage = { msg ->
            menuAnchorState.value = null
            val text = msg.content.trim()
            if (text.isNotEmpty()) {
                store.sendAiAssistantMessage(text)
            }
        },
        onCopy = { _, text ->
            menuAnchorState.value = null
            if (DesktopPlatform.copyTextToClipboard(text)) {
                store.emitLocalToast("已复制消息文本")
            }
        },
        onCopySelectedText = { text ->
            menuAnchorState.value = null
            if (DesktopPlatform.copyTextToClipboard(text)) {
                store.emitLocalToast("已复制选中文本")
            }
        },
        markdownEnabled = store.prefsState.markdownEnabled,
        isShowingRawMarkdown = { msg ->
            store.isMessageShowingRawMarkdown(msg.roomId.takeIf { it != 0L } ?: roomId, msg.id)
        },
        onToggleRawMarkdown = { msg ->
            store.toggleMessageRawMarkdown(msg.roomId.takeIf { it != 0L } ?: roomId, msg.id)
            menuAnchorState.value = null
        },
        onCopyImage = { msg ->
            menuAnchorState.value = null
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
            menuAnchorState.value = null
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
            menuAnchorState.value = null
            val firstImg = msg.files.firstOrNull { it.isImage && it.url.isNotBlank() } ?: return@DesktopMessageContextMenu
            val key = MediaCacheKey.forMessageFile(msg.roomId, msg.id, firstImg)
            val cached = mediaCache?.getCachedFile(key, touchAccess = false)
            pendingSaveStickerTargetState.value = Triple(firstImg.url, firstImg.name, cached)
        },
        onOpenFile = { msg, file ->
            menuAnchorState.value = null
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            store.downloadAndOpenFile(targetRoomId, msg.id, file) { localFile, _ ->
                if (!DesktopPlatform.openFileWithSystem(localFile)) {
                    DesktopPlatform.openDirectoryInFileManager(localFile)
                }
            }
        },
        onSaveFileAs = { msg, file ->
            menuAnchorState.value = null
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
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
            menuAnchorState.value = null
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            val cached = resolveCachedMessageFile(mediaCache, targetRoomId, msg.id, file)
            if (cached != null && cached.exists()) {
                DesktopPlatform.openDirectoryInFileManager(cached)
            } else {
                store.emitLocalToast("文件尚未缓存到本地")
            }
        },
        onCopyFileName = { file ->
            menuAnchorState.value = null
            val fileName = file.name.orEmpty()
            if (fileName.isNotBlank() && DesktopPlatform.copyTextToClipboard(fileName)) {
                store.emitLocalToast("已复制文件名")
            }
        },
        onCopyFileLink = { msg, file ->
            menuAnchorState.value = null
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            store.resolveFileDownloadUrl(targetRoomId, msg.id, file) { resolvedUrl ->
                if (DesktopPlatform.copyTextToClipboard(resolvedUrl)) {
                    store.emitLocalToast("已复制文件链接")
                }
            }
        },
        isFileCached = { msg, file ->
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            resolveCachedMessageFile(mediaCache, targetRoomId, msg.id, file) != null
        },
        onPlayVideoInternal = { msg ->
            menuAnchorState.value = null
            val firstVid = msg.files.firstOrNull { it.isVideo } ?: return@DesktopMessageContextMenu
            onOpenVideoViewer(DesktopVideoViewerTarget(roomId, msg.id, firstVid))
        },
        onPlayVideoExternal = { msg ->
            menuAnchorState.value = null
            val firstVid = msg.files.firstOrNull { it.isVideo } ?: return@DesktopMessageContextMenu
            scope.launch {
                store.resolveAndCacheVideoFile(roomId, msg.id, firstVid)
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
            menuAnchorState.value = null
            val firstVid = msg.files.firstOrNull { it.isVideo } ?: return@DesktopMessageContextMenu
            scope.launch {
                store.resolveAndCacheVideoFile(roomId, msg.id, firstVid)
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
            menuAnchorState.value = null
            val firstVid = msg.files.firstOrNull { it.isVideo } ?: return@DesktopMessageContextMenu
            scope.launch {
                val cached = mediaCache?.getCachedFileForMessageFileOffMain(
                    roomId = roomId,
                    messageId = msg.id,
                    file = firstVid,
                    resolvedUrl = firstVid.url,
                    touchAccess = false,
                )
                if (cached != null && withContext(Dispatchers.IO) { cached.exists() }) {
                    DesktopPlatform.openDirectoryInFileManager(cached)
                } else {
                    store.emitLocalToast("视频尚未缓存到本地")
                }
            }
        },
        isVideoCached = { msg ->
            val firstVid = msg.files.firstOrNull { it.isVideo }
            if (firstVid == null) {
                false
            } else {
                mediaCache?.getCachedFileForMessageFile(
                    roomId = roomId,
                    messageId = msg.id,
                    file = firstVid,
                    resolvedUrl = firstVid.url,
                    touchAccess = false,
                )?.exists() == true
            }
        },
        onForward = { msg ->
            menuAnchorState.value = null
            onOpenForwardTargets(ForwardTargetRequest(listOf(msg), merged = false))
        },
        onQuote = if (store.prefsState.quoteEnabled) {
            { msg ->
                menuAnchorState.value = null
                pendingQuoteMessagesState.value = listOf(msg)
            }
        } else {
            null
        },
        onMultiSelect = { msg ->
            menuAnchorState.value = null
            selectionModeState.value = true
            val cur = selectedIdsState.value
            if (msg.id !in cur) {
                selectedIdsState.value = cur + msg.id
            }
        },
        onFilterBySender = { msg ->
            menuAnchorState.value = null
            senderHistoryTargetState.value = msg.senderId to msg.username
        },
        onLocateMessage = onLocateMessage,
        onViewCardSource = { msg ->
            menuAnchorState.value = null
            viewingCardSourceState.value = msg.code
        },
        onRecall = { msg ->
            menuAnchorState.value = null
            focusController?.endFocus()
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            store.recallMessage(targetRoomId, msg.id)
        },
        onRevealRecalled = if (readOnlyMode) null else { msg ->
            menuAnchorState.value = null
            focusController?.endFocus()
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            store.revealMessage(targetRoomId, msg.id)
        },
        onDelete = { msg ->
            menuAnchorState.value = null
            pendingDeleteMessagesState.value = listOf(msg)
        },
        onSetEssence = { msg, isSet ->
            menuAnchorState.value = null
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            scope.launch {
                store.setGroupEssence(targetRoomId, msg.id, isSet)
            }
        },
        onRetryPending = { msg ->
            menuAnchorState.value = null
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            store.retryPendingMessage(targetRoomId, msg.id)
        },
        onDeletePending = { msg ->
            menuAnchorState.value = null
            focusController?.endFocus()
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            store.recallMessage(targetRoomId, msg.id)
        },
        onCancelPending = { msg ->
            menuAnchorState.value = null
            val targetRoomId = msg.roomId.takeIf { it != 0L } ?: roomId
            store.cancelPendingMessage(targetRoomId, msg.id)
        },
    )

    val reactionUsersAnchor = reactionUsersAnchorState.value
    val reactionUsersLiveMsg = reactionUsersAnchor?.let { a -> roomMessagesById[a.messageId] }
    val desktopSelfUin = store.selfAccount?.uin ?: 0L
    val desktopSelfNick = store.selfAccount?.nick.orEmpty()
    DesktopReactionUsersMenu(
        anchor = reactionUsersAnchor,
        liveMessage = reactionUsersLiveMsg,
        selfUin = desktopSelfUin,
        selfNick = desktopSelfNick,
        groupMembersById = groupMembersById,
        hitBounds = menuHitBounds,
        onLoadUsers = { rid, mid, reaction ->
            store.fetchMessageReactionUsers(rid, mid, reaction)
        },
        onOpenUserProfile = { target ->
            reactionUsersAnchorState.value = null
            onOpenUserProfile(target)
        },
        onDismiss = { reactionUsersAnchorState.value = null },
    )
}

@Composable
private fun ChatRoomDialogsHost(
    store: AppStore,
    room: Room,
    roomMessagesById: Map<String, Message>,
    groupMembersById: Map<Long, GroupMember>,
    dissolveController: MessageDissolveController,
    scope: kotlinx.coroutines.CoroutineScope,
    densityPx: Float,
    selectionModeState: MutableState<Boolean>,
    selectedIdsState: MutableState<Set<String>>,
    viewingCardSourceState: MutableState<String?>,
    pendingSaveStickerTargetState: MutableState<Triple<String, String?, java.io.File?>?>,
    preferPrependOnSaveState: MutableState<Boolean>,
    pendingScreenshotMessagesState: MutableState<List<Message>?>,
    pendingQuoteMessagesState: MutableState<List<Message>?>,
    pendingDeleteMessagesState: MutableState<List<Message>?>,
    showAiSummaryDialogState: MutableState<Boolean>,
    showDateCalendarState: MutableState<Boolean>,
    calendarInitialEpochDayState: MutableState<Long?>,
    onJumpToCalendarMessage: (String, Long) -> Unit,
    onJumpToSummaryMessage: (String) -> Unit,
    onOpenAiSettings: () -> Unit,
) {
    if (showAiSummaryDialogState.value) {
        AiMessageSummaryDialog(
            store = store,
            room = room,
            onJumpToMessage = { targetId ->
                showAiSummaryDialogState.value = false
                onJumpToSummaryMessage(targetId)
            },
            onOpenAiSettings = {
                showAiSummaryDialogState.value = false
                onOpenAiSettings()
            },
            onDismiss = { showAiSummaryDialogState.value = false },
        )
    }

    if (showDateCalendarState.value) {
        DesktopChatDateCalendarDialog(
            roomId = room.roomId,
            roomName = room.roomName,
            initialFocusedEpochDay = calendarInitialEpochDayState.value,
            store = store,
            onJumpToMessage = onJumpToCalendarMessage,
            onDismiss = { showDateCalendarState.value = false },
        )
    }

    viewingCardSourceState.value?.let { rawCode ->
        DesktopCardSourceDialog(
            rawCode = rawCode,
            onCopy = { text ->
                if (DesktopPlatform.copyTextToClipboard(text)) {
                    store.emitLocalToast("已复制卡片源码")
                }
            },
            onDismiss = { viewingCardSourceState.value = null },
        )
    }

    val pendingSaveTarget = pendingSaveStickerTargetState.value
    LaunchedEffect(pendingSaveTarget != null) {
        if (pendingSaveTarget != null) {
            store.refreshLocalStickers()
        }
    }

    pendingSaveTarget?.let { (url, fileNameHint, cachedFile) ->
        DesktopSaveToStickerPackDialog(
            packs = store.localStickerIndex.packs,
            resolveStickerFile = { packId, fileName -> store.resolveLocalStickerFile(packId, fileName) },
            initialPrepend = preferPrependOnSaveState.value,
            onSaveToPack = { packId, prepend ->
                preferPrependOnSaveState.value = prepend
                store.saveRemoteImageToLocalStickers(
                    url = url,
                    fileNameHint = fileNameHint,
                    cachedFile = cachedFile,
                    targetPackId = packId,
                    prepend = prepend,
                )
                pendingSaveStickerTargetState.value = null
            },
            onCreateAndSave = { packName, prepend ->
                preferPrependOnSaveState.value = prepend
                store.saveRemoteImageToLocalStickers(
                    url = url,
                    fileNameHint = fileNameHint,
                    cachedFile = cachedFile,
                    newPackName = packName,
                    prepend = prepend,
                )
                pendingSaveStickerTargetState.value = null
            },
            onDismiss = { pendingSaveStickerTargetState.value = null },
        )
    }

    pendingScreenshotMessagesState.value?.takeIf { it.isNotEmpty() }?.let { chosen ->
        ChatScreenshotDialog(
            room = room,
            messages = chosen,
            allMessagesById = roomMessagesById,
            groupMembersById = groupMembersById,
            store = store,
            onDismiss = { exported ->
                pendingScreenshotMessagesState.value = null
                if (exported) {
                    selectionModeState.value = false
                    selectedIdsState.value = emptySet()
                }
            },
        )
    }

    pendingQuoteMessagesState.value?.takeIf { it.isNotEmpty() }?.let { chosen ->
        ChatQuoteDialog(
            room = room,
            messages = chosen,
            allMessagesById = roomMessagesById,
            groupMembersById = groupMembersById,
            store = store,
            onDismiss = { exported ->
                pendingQuoteMessagesState.value = null
                if (exported) {
                    selectionModeState.value = false
                    selectedIdsState.value = emptySet()
                }
            },
        )
    }

    pendingDeleteMessagesState.value?.let { targets ->
        val count = targets.size
        DesktopModalDialog(
            title = "删除消息",
            subtitle = if (count == 1) {
                "确定删除这条消息吗？删除后将从本地和服务端记录中彻底移除且无法恢复（不会撤回对方已收到的消息）。"
            } else {
                "确定删除选中的 $count 条消息吗？删除后将从本地和服务端记录中彻底移除且无法恢复（不会撤回对方已收到的消息）。"
            },
            onDismiss = { pendingDeleteMessagesState.value = null },
            width = 380.dp,
            footer = {
                TextButton(
                    text = "取消",
                    onClick = { pendingDeleteMessagesState.value = null },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "删除",
                    colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
                    onClick = {
                        pendingDeleteMessagesState.value = null
                        selectionModeState.value = false
                        selectedIdsState.value = emptySet()
                        val targetRoomId = room.roomId
                        val ids = targets.map { it.id }.filter { it.isNotBlank() }.distinct()
                        val keys = targets.map { store.stableMessageKey(it) }.filter { it.isNotBlank() }.distinct()
                        scope.launch {
                            dissolveController.dissolveAndCommit(keys, densityPx) {
                                store.removeMessages(targetRoomId, ids)
                            }
                        }
                    },
                )
            },
        ) {}
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun WindowScope.TransparentChatHeader(
    room: Room?,
    titleBarMode: WindowTitleBarMode,
    isRightPanelExpanded: Boolean,
    isSearchActive: Boolean = false,
    searchDropletState: DropletAdhesionState? = null,
    onToggleMaximize: () -> Unit,
    onRestoreBeforeDrag: () -> Unit,
    onOpenRoomProfile: () -> Unit = {},
    onToggleSearch: () -> Unit,
    onToggleRightPanel: () -> Unit,
    showVoiceCallButton: Boolean = false,
    onVoiceCallClick: () -> Unit = {},
) {
    val liuli = LocalLiuliPalette.current
    val isCustomTitleBar = titleBarMode != WindowTitleBarMode.NATIVE || DesktopPlatform.isMacOs()
    val outerEndPadding = if (titleBarMode == WindowTitleBarMode.PINNED_BUTTONS && !isRightPanelExpanded) 124.dp else 10.dp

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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (room != null) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TransparentChatHeaderTitleButton(
                                room = room,
                                isCustomTitleBar = isCustomTitleBar,
                                onOpenRoomProfile = onOpenRoomProfile,
                                onRestoreBeforeDrag = onRestoreBeforeDrag,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (showVoiceCallButton) {
                                HeaderGhostButton(
                                    icon = VoiceCallIcons.Phone,
                                    contentDescription = "发起语音通话",
                                    onClick = onVoiceCallClick,
                                )
                            }
                            HeaderGhostButton(
                                icon = MiuixIcons.Search,
                                contentDescription = "搜索本会话 (${DesktopPlatform.shortcutLabel("F")})",
                                active = isSearchActive,
                                modifier = if (searchDropletState != null) {
                                    Modifier.dropletAnchorButton(
                                        state = searchDropletState,
                                        direction = DropletExpandDirection.DOWN,
                                    )
                                } else {
                                    Modifier
                                },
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
private fun WindowScope.TransparentChatHeaderTitleButton(
    room: Room,
    isCustomTitleBar: Boolean,
    onOpenRoomProfile: () -> Unit,
    onRestoreBeforeDrag: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    var titleHovered by remember { mutableStateOf(false) }
    HikariaWindowDragArea(
        enabled = isCustomTitleBar,
        onClick = onOpenRoomProfile,
        onRestoreBeforeDrag = onRestoreBeforeDrag,
        modifier = modifier
            .clip(ChatHeaderTitleShape)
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

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun HeaderGhostButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean = false,
    modifier: Modifier = Modifier,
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
        modifier = modifier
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
        shape = ChatSearchBarShape,
        elevated = true,
        modifier = Modifier.fillMaxWidth(),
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
    fun dayKey(message: Message): Long = ChatDateFormatter.dayKey(message)

    fun formatLabel(message: Message): String = ChatDateFormatter.formatLabel(message)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DesktopInlineDateDivider(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val baseAlpha = if (liuli.hasWallpaper) 0.62f else 0.85f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (hovered && enabled) FontWeight.Medium else FontWeight.Normal,
            color = if (hovered && enabled) liuli.onGlass else liuli.onGlassSecondary,
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    if (hovered && enabled) {
                        liuli.acrylicBase.copy(alpha = (baseAlpha + 0.12f).coerceAtMost(0.96f))
                    } else {
                        liuli.acrylicBase.copy(alpha = baseAlpha)
                    },
                )
                .then(
                    if (enabled) {
                        Modifier
                            .border(
                                width = 0.6.dp,
                                color = if (hovered) liuli.brand.copy(alpha = 0.36f) else Color.Transparent,
                                shape = CircleShape,
                            )
                            .pointerHoverIcon(PointerIcon.Hand)
                            .onPointerEvent(PointerEventType.Enter) { hovered = true }
                            .onPointerEvent(PointerEventType.Exit) { hovered = false }
                            .clickable(onClick = onClick)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopChatFloatingDateOverlay(
    roomId: Long,
    listState: LazyListState,
    messageItemMetasState: State<List<DesktopMessageItemMeta>>,
    bottomOffsetState: State<Int>,
    readyRoomIdState: State<Long?>,
    isProgrammaticScrollingState: State<Boolean>,
    jumpPulseSeqState: MutableIntState,
    enabled: Boolean,
    onClick: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    val liuli = LocalLiuliPalette.current
    val currentFloatingInfoState = remember(roomId, listState) {
        derivedStateOf {
            val metas = messageItemMetasState.value
            if (metas.isEmpty()) {
                FloatingDateSnapshot.EMPTY
            } else {
                val topVis = ChatListScrollMath.computeTopVisibleChronoIndexFromLayout(
                    layoutInfo = listState.layoutInfo,
                    messageCount = metas.size,
                    bottomOffset = bottomOffsetState.value,
                )
                val meta = metas.getOrNull(topVis)
                if (meta == null || meta.dayLabel.isBlank()) {
                    FloatingDateSnapshot.EMPTY
                } else {
                    FloatingDateSnapshot(
                        label = meta.dayLabel,
                        epochDay = meta.dayKey.takeIf { it != Long.MIN_VALUE },
                    )
                }
            }
        }
    }
    val currentFloatingInfo = currentFloatingInfoState.value
    val currentLabel = currentFloatingInfo.label
    val currentEpochDay = currentFloatingInfo.epochDay

    var floatingVisible by remember(roomId) { mutableStateOf(false) }
    var isHovered by remember(roomId) { mutableStateOf(false) }

    // 统一在单个 LaunchedEffect 中监听滚动、跳转脉冲与自动隐藏：
    // 滚动期间不写 activitySeq、不取消重建协程、不在组合期读取 isScrollInProgress，实现同日滚动零重组。
    LaunchedEffect(roomId, listState, enabled) {
        var lastActivityNanos = 0L
        var lastHandledJumpSeq = jumpPulseSeqState.intValue

        launch {
            var settledReady = false
            var lastPackedPos = -1L
            snapshotFlow {
                val userReady = readyRoomIdState.value == roomId && !isProgrammaticScrollingState.value
                packScrollSample(
                    firstVisibleIndex = listState.firstVisibleItemIndex,
                    firstVisibleOffset = listState.firstVisibleItemScrollOffset,
                    isScrollInProgress = listState.isScrollInProgress,
                    extraFlag = userReady,
                )
            }
                .distinctUntilChanged()
                .collect { packed ->
                    val userReady = (packed and 2L) != 0L
                    val scrolling = (packed and 1L) != 0L
                    val posOnly = packed ushr 2
                    if (!userReady || currentFloatingInfoState.value.label.isBlank()) {
                        settledReady = false
                        lastPackedPos = posOnly
                        return@collect
                    }
                    val moved = settledReady && posOnly != lastPackedPos
                    settledReady = true
                    lastPackedPos = posOnly
                    if (scrolling || moved) {
                        lastActivityNanos = System.nanoTime()
                        if (!floatingVisible) {
                            floatingVisible = true
                        }
                    }
                }
        }

        launch {
            snapshotFlow { jumpPulseSeqState.intValue }
                .distinctUntilChanged()
                .collect { seq ->
                    if (seq > lastHandledJumpSeq) {
                        lastHandledJumpSeq = seq
                        if (currentFloatingInfoState.value.label.isNotBlank()) {
                            lastActivityNanos = System.nanoTime()
                            if (!floatingVisible) {
                                floatingVisible = true
                            }
                        }
                    }
                }
        }

        snapshotFlow { floatingVisible to isHovered }
            .distinctUntilChanged()
            .collectLatest { (vis, hovered) ->
                if (!vis || hovered) return@collectLatest
                while (true) {
                    if (listState.isScrollInProgress) {
                        delay(150L)
                        continue
                    }
                    val elapsedMs = ((System.nanoTime() - lastActivityNanos).coerceAtLeast(0L)) / 1_000_000L
                    val remaining = 1400L - elapsedMs
                    if (remaining <= 0L) {
                        if (!isHovered && !listState.isScrollInProgress) {
                            floatingVisible = false
                        }
                        break
                    }
                    delay(remaining)
                }
            }
    }

    AnimatedVisibility(
        visible = floatingVisible && currentLabel.isNotBlank(),
        enter = fadeIn(tween(150)) + slideInVertically(tween(150)) { -it / 2 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 2 },
        modifier = modifier,
    ) {
        GlassPanel(
            role = GlassPanelRole.CAPSULE,
            elevated = true,
            shape = CircleShape,
            modifier = Modifier
                .then(
                    if (isHovered) {
                        Modifier.border(0.85.dp, liuli.brand.copy(alpha = 0.45f), CircleShape)
                    } else {
                        Modifier
                    },
                )
                .pointerHoverIcon(PointerIcon.Hand)
                .onPointerEvent(PointerEventType.Enter) { isHovered = true }
                .onPointerEvent(PointerEventType.Exit) { isHovered = false }
                .clickable {
                    floatingVisible = false
                    isHovered = false
                    onClick(currentEpochDay)
                },
        ) {
            Text(
                text = currentLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (isHovered) liuli.brand else liuli.onGlass,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            )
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
                animationSpec = StickerPanelEnterSpec,
            )
        } else if (hasMounted) {
            panelProgress.animateTo(
                targetValue = 0f,
                animationSpec = StickerPanelExitSpec,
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
                            transformOrigin = StickerPanelTransformOrigin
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
