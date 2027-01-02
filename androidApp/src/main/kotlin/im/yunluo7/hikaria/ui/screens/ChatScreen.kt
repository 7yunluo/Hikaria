// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.then
import im.yunluo7.hikaria.ui.components.SafeSelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import java.io.File
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ChatWallpaperPresets
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.ComposerDraftResult
import im.yunluo7.hikaria.data.DEFAULT_COMPOSER_PLACEHOLDER
import im.yunluo7.hikaria.data.DEFAULT_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.LocalStickerEntry
import im.yunluo7.hikaria.data.LocalStickerPack
import im.yunluo7.hikaria.data.MAX_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.MIN_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MentionJumpDirection
import im.yunluo7.hikaria.data.MentionJumpTracker
import im.yunluo7.hikaria.data.MessageWindowReducer
import im.yunluo7.hikaria.data.RecentStickerEntry
import im.yunluo7.hikaria.data.deleteLastComposerToken
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.data.handleComposerDraftChange
import im.yunluo7.hikaria.data.readBoundedBytesOrThrow
import im.yunluo7.hikaria.data.shouldSuppressPostSendImeEcho
import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.FileUploadProgress
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageButton
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.QqWebAppTarget
import im.yunluo7.hikaria.model.ReplyPreview
import androidx.compose.ui.zIndex
import im.yunluo7.hikaria.ui.animation.ComposerDropletStyle
import im.yunluo7.hikaria.ui.animation.ComposerDropletVisibility
import im.yunluo7.hikaria.ui.animation.ComposerListDisplacement
import im.yunluo7.hikaria.ui.animation.ComposerPanelDisplacementHandle
import im.yunluo7.hikaria.ui.animation.ComposerPanelDisplacementSlice
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletAdhesionState
import im.yunluo7.hikaria.ui.animation.DropletAnchorBarController
import im.yunluo7.hikaria.ui.animation.LocalDropletAnimationEnabled
import im.yunluo7.hikaria.ui.animation.WarmDropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.dropletAnchorBar
import im.yunluo7.hikaria.ui.animation.dropletAnchorButton
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.animation.rememberDropletAnchorBarController
import im.yunluo7.hikaria.ui.animation.MessageDissolveController
import im.yunluo7.hikaria.ui.animation.MessageDissolveOverlay
import im.yunluo7.hikaria.ui.animation.MessageEnterTransitionController
import im.yunluo7.hikaria.ui.animation.MessageEnterTransitionOverlay
import im.yunluo7.hikaria.ui.animation.ReplyTransitionSnapshot
import im.yunluo7.hikaria.ui.animation.MessageSendTransitionSpec
import androidx.compose.runtime.collectAsState
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.ui.voice.VoiceCallIcons
import im.yunluo7.hikaria.ui.voice.VoiceGroupEntrySheet
import im.yunluo7.hikaria.ui.voice.VoiceGroupOngoingBanner
import im.yunluo7.hikaria.ui.animation.isFreshOutgoingMessage
import im.yunluo7.hikaria.ui.animation.messageDissolveCapture
import im.yunluo7.hikaria.ui.animation.messageDissolveReplacementReveal
import im.yunluo7.hikaria.ui.animation.rememberMessageBottomEnterModifier
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.ScheduledMessageFormatter
import im.yunluo7.hikaria.model.ScheduledMessageItem
import im.yunluo7.hikaria.model.SearchTimeRange
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.model.SenderBadge
import im.yunluo7.hikaria.model.SenderBadgeKind
import im.yunluo7.hikaria.model.StickerItem
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.model.resolveSenderBadge
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.CloudHistoryFetchMode
import im.yunluo7.hikaria.protocol.CloudHistoryPolicy
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupMentionPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.MediaContentHashCache
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageEssenceState
import im.yunluo7.hikaria.protocol.ChatDateFormatter
import im.yunluo7.hikaria.protocol.ChatQuoteFormatter
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageRepeatPolicy
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import im.yunluo7.hikaria.protocol.LocalMentionDisplayLookup
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.protocol.VoicePlaybackSpeed
import im.yunluo7.hikaria.protocol.VoiceRecordingMode
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.ChatWallpaperBackground
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ui.components.AiAssistantBubbleFooter
import im.yunluo7.hikaria.ui.components.AiAssistantEmptyWelcomeCard
import im.yunluo7.hikaria.ui.components.AiAssistantGeneratingBar
import im.yunluo7.hikaria.ui.components.AiAssistantMessageBridge
import im.yunluo7.hikaria.ui.components.CompactChatTopBar
import im.yunluo7.hikaria.ui.components.LocalAiAssistantMessageBridge
import im.yunluo7.hikaria.ui.components.ComposerAttachAction
import im.yunluo7.hikaria.ui.components.ComposerAttachActionGrid
import im.yunluo7.hikaria.ui.components.ComposerAttachActionKind
import im.yunluo7.hikaria.ui.components.ComposerGlassSurface
import im.yunluo7.hikaria.ui.components.ComposerMarkdownBannerMode
import im.yunluo7.hikaria.ui.components.ComposerMarkdownBannerState
import im.yunluo7.hikaria.ui.components.ComposerMarkdownDeletionEngine
import im.yunluo7.hikaria.ui.components.ComposerMarkdownEditingEngine
import im.yunluo7.hikaria.ui.components.ComposerMarkdownInputTransformation
import im.yunluo7.hikaria.ui.components.ComposerMarkdownModeBanner
import im.yunluo7.hikaria.ui.components.ComposerMarkdownOutputTransformation
import im.yunluo7.hikaria.ui.components.ComposerMarkdownTransformer
import im.yunluo7.hikaria.ui.components.ComposerMarkdownVisualStyle
import im.yunluo7.hikaria.ui.components.composerMarkdownCanvasDecoration
import im.yunluo7.hikaria.ui.menu.MessageFocusController
import im.yunluo7.hikaria.ui.menu.rememberMessageFocusController
import im.yunluo7.hikaria.ui.components.GlassCard
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.LocalChatWallpaperStyle
import im.yunluo7.hikaria.ui.components.resolveAndroidAttachPanelWidthDp
import im.yunluo7.hikaria.ui.components.resolveAttachPopoverEndPaddingDp
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.components.MessageBubbleGrouping
import im.yunluo7.hikaria.ui.components.CHAT_BUBBLE_TAIL_WIDTH_DP
import im.yunluo7.hikaria.ui.components.ChatBubbleWidthProfile
import im.yunluo7.hikaria.ui.components.chatBubbleMaxWidth
import im.yunluo7.hikaria.ui.components.computeMessageGrouping
import im.yunluo7.hikaria.ui.components.drawSwipeBackEdgeShadow
import im.yunluo7.hikaria.ui.components.rememberChatWallpaperStyle
import im.yunluo7.hikaria.ui.components.rememberSwipeBackState
import im.yunluo7.hikaria.ui.components.swipeBackGesture
import im.yunluo7.hikaria.data.MultiSelectRangePolicy
import im.yunluo7.hikaria.ui.components.MultiSelectToHereIcon
import im.yunluo7.hikaria.ui.components.MultiSelectToHereLayoutMetrics
import im.yunluo7.hikaria.ui.components.MultiSelectToHereLineLayout
import im.yunluo7.hikaria.ui.components.edgeFadeBackground
import im.yunluo7.hikaria.ui.components.glassPillSurface
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.components.voiceStandbyPressGesture
import im.yunluo7.hikaria.ui.media.AndroidAudioDecoder
import im.yunluo7.hikaria.ui.media.AnimatedEmojiLottie
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnail
import im.yunluo7.hikaria.ui.media.PhotoEditorTab
import im.yunluo7.hikaria.ui.media.PickerMediaType
import im.yunluo7.hikaria.ui.media.ResilientStaticImageDecoder
import im.yunluo7.hikaria.ui.media.VoicePlayerController
import im.yunluo7.hikaria.ui.media.VoiceRecorderController
import im.yunluo7.hikaria.ui.media.formatVideoDuration
import im.yunluo7.hikaria.ui.media.resolvePhysicalDecodePx
import im.yunluo7.hikaria.ui.media.saveFileToDownloads
import im.yunluo7.hikaria.ui.media.saveImageUrlToGallery
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalAppFontFamily
import im.yunluo7.hikaria.ui.theme.LocalAnimationsActive
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalWindowVisible
import im.yunluo7.hikaria.ui.theme.LocalCacheRevisionProvider
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalChatFontSizeSp
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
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
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Send
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.hypot


private val ChatRevealEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

internal fun computeEffectiveBottomPaddingDp(
    extraBottomDp: Dp,
    systemInsetBottomDp: Dp,
    minReservedInsetBottomDp: Dp,
): Dp = extraBottomDp + maxOf(systemInsetBottomDp, minReservedInsetBottomDp)

internal fun shouldDeferStickerPanelForIme(
    imeBottomPx: Int,
    navBarBottomPx: Int,
): Boolean = imeBottomPx > navBarBottomPx

internal enum class AndroidEmojiPanelAnimationMode {
    DROPLET_MORPH,
    BOTTOM_SLIDE,
}

internal fun resolveAndroidEmojiPanelAnimationMode(
    dropletAnimationEnabled: Boolean,
): AndroidEmojiPanelAnimationMode = if (dropletAnimationEnabled) {
    AndroidEmojiPanelAnimationMode.DROPLET_MORPH
} else {
    AndroidEmojiPanelAnimationMode.BOTTOM_SLIDE
}

internal fun resolveStickerPanelProgress(
    dropletAnimationEnabled: Boolean,
    dropletProgress: Float,
    slideProgress: Float,
): Float = (if (dropletAnimationEnabled) dropletProgress else slideProgress).coerceIn(0f, 1f)

internal fun computeEmojiPanelSlideTranslationPx(
    panelHeightPx: Float,
    progress: Float,
): Float {
    if (panelHeightPx <= 0f) return 0f
    return panelHeightPx * (1f - progress.coerceIn(0f, 1f))
}

internal fun computeEmojiPanelSlideAlpha(progress: Float): Float =
    (progress.coerceIn(0f, 1f) * 3.5f).coerceIn(0f, 1f)

internal fun computeStickerPanelListTranslationPx(
    panelTotalHeightPx: Float,
    progress: Float,
    isInLayout: Boolean,
    isSettledOpen: Boolean,
    syncListWithPanel: Boolean,
): Float {
    if (!isInLayout || isSettledOpen || !syncListWithPanel || panelTotalHeightPx <= 0f) return 0f
    return -(panelTotalHeightPx * progress.coerceIn(0f, 1f))
}

internal data class StickerPanelBottomSpace(
    val settledBottomDockDp: Dp,
    val holdListSpaceForHandoff: Boolean,
    val reservedHandoffInsetDp: Dp,
)

internal fun resolveStickerPanelBottomSpace(
    composerChromeOnlyDp: Dp,
    stickerPanelTotalHeightDp: Dp,
    navBarBottomDp: Dp,
    isStickerPanelInLayout: Boolean,
    isStickerPanelSettledOpen: Boolean,
    pendingOpenStickerPanel: Boolean,
    pendingImeAfterStickerPanel: Boolean,
    syncListWithStickerPanel: Boolean,
): StickerPanelBottomSpace {
    val settledBottomDockDp = composerChromeOnlyDp +
        if (isStickerPanelSettledOpen) stickerPanelTotalHeightDp else 0.dp
    // Mutual exclusion prevents 1-frame double-count between settled dock and IME handoff reserve.
    val holdListSpaceForHandoff = !isStickerPanelSettledOpen && (
        pendingOpenStickerPanel ||
            pendingImeAfterStickerPanel ||
            (isStickerPanelInLayout && !syncListWithStickerPanel)
        )
    val reservedHandoffInsetDp = if (holdListSpaceForHandoff) {
        stickerPanelTotalHeightDp + navBarBottomDp
    } else {
        0.dp
    }
    return StickerPanelBottomSpace(
        settledBottomDockDp = settledBottomDockDp,
        holdListSpaceForHandoff = holdListSpaceForHandoff,
        reservedHandoffInsetDp = reservedHandoffInsetDp,
    )
}

@Stable
private class InsetsBottomPaddingValues(
    private val top: Dp,
    private val start: Dp,
    private val end: Dp,
    private val extraBottom: Dp,
    private val minInsetsBottom: Dp,
    private val bottomInsets: WindowInsets,
    private val density: Density,
) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp =
        if (layoutDirection == LayoutDirection.Ltr) start else end

    override fun calculateTopPadding(): Dp = top

    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp =
        if (layoutDirection == LayoutDirection.Ltr) end else start

    override fun calculateBottomPadding(): Dp {
        val systemInsetBottomDp = with(density) { bottomInsets.getBottom(this).toDp() }
        return computeEffectiveBottomPaddingDp(
            extraBottomDp = extraBottom,
            systemInsetBottomDp = systemInsetBottomDp,
            minReservedInsetBottomDp = minInsetsBottom,
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is InsetsBottomPaddingValues) return false
        return top == other.top &&
            start == other.start &&
            end == other.end &&
            extraBottom == other.extraBottom &&
            minInsetsBottom == other.minInsetsBottom &&
            bottomInsets == other.bottomInsets &&
            density == other.density
    }

    override fun hashCode(): Int {
        var result = top.hashCode()
        result = 31 * result + start.hashCode()
        result = 31 * result + end.hashCode()
        result = 31 * result + extraBottom.hashCode()
        result = 31 * result + minInsetsBottom.hashCode()
        result = 31 * result + bottomInsets.hashCode()
        result = 31 * result + density.hashCode()
        return result
    }
}

internal fun isPokeNoticeMessage(
    message: Message,
    nowMs: Long,
    lastPokeSentAtMs: Long,
    pokeGraceWindowMs: Long = 5_000L,
): Boolean {
    if (!message.system) return false
    if (message.id.startsWith("poke-")) return true
    if (message.content.contains("拍了拍") ||
        message.content.contains("戳了戳") ||
        message.content.contains("戳一戳")
    ) {
        return true
    }
    return lastPokeSentAtMs > 0L && (nowMs - lastPokeSentAtMs) in 0L..pokeGraceWindowMs
}

@Composable
fun ChatScreen(
    store: AppStore,
    room: Room,
    insets: WindowInsets,
    showBack: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showTopBar: Boolean = true,
    externalTopPadding: Dp = 0.dp,
    onOpenRoomWallpaper: (Long) -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onSwipeBackEnabledChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val navBarInsets = WindowInsets.navigationBars
    val bottomSystemInsets = imeInsets.union(navBarInsets)
    val navBarBottomDp = with(density) { navBarInsets.getBottom(density).toDp() }
    val scope = rememberCoroutineScope()
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    val pageBg = MiuixTheme.colorScheme.background
    val blurSupported = LocalBackdropBlurSupported.current
    val windowVisible = LocalWindowVisible.current
    val voicePlayer = remember(context) {
        VoicePlayerController(context.applicationContext).apply {
            initSpeed(store.prefsState.voicePlaybackSpeed)
        }
    }
    val voiceRecorder = remember(context) { VoiceRecorderController(context) }

    DisposableEffect(voicePlayer, voiceRecorder) {
        onDispose {
            voicePlayer.release()
            voiceRecorder.cancel()
        }
    }

    val showVoicePlayerBar by remember(voicePlayer) {
        derivedStateOf { voicePlayer.activeMessageId != null && !voicePlayer.isPreviewMode }
    }
    val voiceState = if (store.supportsVoiceCall) {
        store.voiceCallController?.state?.collectAsState()?.value
    } else {
        null
    }
    val groupCodeForVoice = if (room.isGroup && room.roomId < 0L) -room.roomId else 0L
    val ongoingGroupVoice = if (groupCodeForVoice > 0L) {
        voiceState?.groupCallStatuses?.get(groupCodeForVoice)?.takeIf { it.active && it.memberCount > 0 }
    } else {
        null
    }
    val joinedThisGroupVoice = groupCodeForVoice > 0L &&
        voiceState != null &&
        voiceState.callKind == VoiceCallKind.GROUP &&
        voiceState.groupCode == groupCodeForVoice &&
        voiceState.phase != VoiceCallPhase.IDLE &&
        voiceState.phase != VoiceCallPhase.ENDED
    val showGroupVoiceBanner = store.supportsVoiceCall && room.isGroup && (ongoingGroupVoice != null || joinedThisGroupVoice)
    var showGroupVoiceEntrySheet by remember(room.roomId) { mutableStateOf(false) }

    val scheduledMessages by remember(store, room.roomId) {
        derivedStateOf { store.scheduledMessagesFor(room.roomId) }
    }
    val showScheduledBanner = scheduledMessages.isNotEmpty()
    var showScheduleSendDialog by remember(room.roomId) { mutableStateOf(false) }
    var scheduleDialogIsVoice by remember(room.roomId) { mutableStateOf(false) }
    var editingScheduledMessage by remember(room.roomId) { mutableStateOf<ScheduledMessageItem?>(null) }

    val topBarInsetPadding = insets.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
    val listTopPadding = (if (showTopBar) topBarInsetPadding + 68.dp else externalTopPadding + 8.dp) +
        (if (showGroupVoiceBanner) 56.dp else 0.dp) +
        (if (showScheduledBanner) 54.dp else 0.dp) +
        (if (showVoicePlayerBar) 44.dp else 0.dp)

    val allMessages = remember(store, room.roomId) {
        derivedStateOf(referentialEqualityPolicy()) { store.messagesFor(room.roomId) }
    }.value
    val roomMessagesById = remember(allMessages) { allMessages.associateBy { it.id } }
    val selfAccount = store.selfAccount
    val showSelfAvatarInChat by remember(store) {
        derivedStateOf { store.prefsState.showSelfAvatarInChat }
    }
    val antiRecallEnabled by remember(store) {
        derivedStateOf { store.prefsState.antiRecallEnabled }
    }
    val markdownEnabled by remember(store) {
        derivedStateOf { store.prefsState.markdownEnabled }
    }
    val quoteEnabled by remember(store) {
        derivedStateOf { store.prefsState.quoteEnabled }
    }
    val effectiveWallpaper by remember(store, room.roomId) {
        derivedStateOf { store.prefsState.effectiveWallpaperFor(room.roomId) }
    }
    val wallpaperStyle = rememberChatWallpaperStyle(effectiveWallpaper)
    val chatFontSizeSp = LocalChatFontSizeSp.current
    var showSearch by remember(room.roomId) { mutableStateOf(false) }
    var searchQuery by remember(room.roomId) { mutableStateOf("") }
    var selectedSearchTimeRange by remember(room.roomId) { mutableStateOf(SearchTimeRange.ALL) }
    var searchSenderId by remember(room.roomId) { mutableStateOf<Long?>(null) }
    var showSearchSenderPicker by remember(room.roomId) { mutableStateOf(false) }
    var showSearchTimeFilter by remember(room.roomId) { mutableStateOf(false) }
    var searchListViewMode by remember(room.roomId) { mutableStateOf(false) }
    var currentSearchMatchIndex by remember(room.roomId) { mutableIntStateOf(0) }
    var lastJumpedSearchMatchId by remember(room.roomId) { mutableStateOf<String?>(null) }
    val searchFocusRequester = remember { FocusRequester() }
    var pendingMentions by remember(room.roomId) { mutableStateOf(store.draftMentionsFor(room.roomId)) }
    val externalDraftRevision by remember(store, room.roomId) {
        derivedStateOf { store.externalDraftRevisionFor(room.roomId) }
    }
    LaunchedEffect(room.roomId, externalDraftRevision) {
        if (externalDraftRevision > 0L) {
            pendingMentions = store.draftMentionsFor(room.roomId)
        }
    }
    LaunchedEffect(room.roomId, pendingMentions) {
        store.updateDraftMentions(room.roomId, pendingMentions)
    }
    var showAttachPanel by remember(room.roomId) { mutableStateOf(false) }
    var showStickerPanel by remember(room.roomId) { mutableStateOf(false) }
    var pendingOpenStickerPanel by remember(room.roomId) { mutableStateOf(false) }
    var pendingImeAfterStickerPanel by remember(room.roomId) { mutableStateOf(false) }
    var dismissStickerPanelImmediately by remember(room.roomId) { mutableStateOf(false) }
    var stickerPanelLayoutHeightDp by remember(room.roomId) { mutableStateOf(0.dp) }
    val dropletAnimationEnabled = LocalDropletAnimationEnabled.current
    val emojiDropletState = rememberDropletAdhesionState(
        targetOpen = showStickerPanel && dropletAnimationEnabled,
        resetKey = room.roomId,
        dismissImmediately = dismissStickerPanelImmediately || !dropletAnimationEnabled,
    )
    val stickerPanelSlideProgress = remember(room.roomId) { Animatable(0f) }
    val attachDisplacement = remember(room.roomId) { ComposerPanelDisplacementHandle() }
    val replyDisplacement = remember(room.roomId) { ComposerPanelDisplacementHandle() }
    var isStickerPanelInLayout by remember(room.roomId) { mutableStateOf(false) }
    var isStickerPanelSettledOpen by remember(room.roomId) { mutableStateOf(false) }
    var syncListWithStickerPanel by remember(room.roomId) { mutableStateOf(true) }
    var showRoomInfo by remember { mutableStateOf(false) }
    var showGroupProfileDialog by remember { mutableStateOf(false) }
    var showGroupMembersDialog by remember { mutableStateOf(false) }
    var showInviteFriendsDialog by remember(room.roomId) { mutableStateOf(false) }
    var showConfirmLeaveGroup by remember { mutableStateOf(false) }
    var showConfirmIgnoreRoom by remember { mutableStateOf(false) }
    var managingMember by remember { mutableStateOf<GroupMember?>(null) }
    var customMuteMember by remember(room.roomId) { mutableStateOf<GroupMember?>(null) }
    var userProfileTarget by remember(room.roomId) { mutableStateOf<UserProfileTarget?>(null) }
    val menuAnchorState = remember(room.roomId) { mutableStateOf<MessageMenuAnchor?>(null) }
    val avatarMenuAnchorState = remember(room.roomId) { mutableStateOf<AvatarMenuAnchor?>(null) }
    val reactionUsersAnchorState = remember(room.roomId) { mutableStateOf<ReactionUsersMenuAnchor?>(null) }
    val messageFocusController = rememberMessageFocusController(resetKey = room.roomId)
    val menuHitBounds = remember(room.roomId) { AndroidMessageMenuHitBounds() }
    val focusedTextSelectionHost = remember(room.roomId) { FocusedMessageTextSelectionHost() }
    var forwardMessage by remember { mutableStateOf<Message?>(null) }
    var pendingMultiForward by remember { mutableStateOf<Pair<List<Message>, Boolean>?>(null) }
    var pendingScreenshotMessages by remember(room.roomId) { mutableStateOf<List<Message>?>(null) }
    var pendingQuoteMessages by remember(room.roomId) { mutableStateOf<List<Message>?>(null) }
    var showAiSummaryDialog by remember(room.roomId) { mutableStateOf(false) }
    LaunchedEffect(room.roomId, store.pendingOpenAiSummaryRoomId) {
        if (store.pendingOpenAiSummaryRoomId == room.roomId) {
            showAiSummaryDialog = true
            store.consumePendingOpenAiSummaryRoomId(room.roomId)
        }
    }
    var multiSelectMode by remember(room.roomId) { mutableStateOf(false) }
    val selectedMessageIds = remember(room.roomId) { mutableStateMapOf<String, Boolean>() }
    var pendingDeleteMessages by remember(room.roomId) { mutableStateOf<List<Message>?>(null) }
    var roomMediaWallMode by remember { mutableStateOf<RoomMediaWallMode?>(null) }
    var showGroupManagementDialog by remember { mutableStateOf(false) }
    var showGroupAnnouncementsDialog by remember { mutableStateOf(false) }
    var showGroupEssenceDialog by remember { mutableStateOf(false) }
    var showGroupAlbumDialog by remember { mutableStateOf(false) }
    var showGroupHonorDialog by remember { mutableStateOf(false) }
    var showGroupActiveDataDialog by remember { mutableStateOf(false) }
    var showGroupFilesDialog by remember { mutableStateOf(false) }
    var activeWebAppTarget by remember { mutableStateOf<QqWebAppTarget?>(null) }
    var senderHistoryTarget by remember(room.roomId) { mutableStateOf<Pair<Long, String>?>(null) }
    var cachedSenderHistoryTarget by remember(room.roomId) { mutableStateOf<Pair<Long, String>?>(null) }
    if (senderHistoryTarget != null) {
        cachedSenderHistoryTarget = senderHistoryTarget
    }
    val senderHistorySwipeState = rememberSwipeBackState()
    var isSenderHistorySettled by remember(room.roomId) { mutableStateOf(false) }
    var skipNextSenderHistoryExitAnim by remember(room.roomId) { mutableStateOf(false) }
    var showDateCalendar by remember(room.roomId) { mutableStateOf(false) }
    var calendarInitialEpochDay by remember(room.roomId) { mutableStateOf<Long?>(null) }
    var floatingDateJumpPulseSeq by remember(room.roomId) { mutableIntStateOf(0) }
    var activeVideo by remember { mutableStateOf<Triple<Message, MessageFile, String>?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var showInAppImagePicker by remember(room.roomId) { mutableStateOf(false) }
    var showInAppVideoPicker by remember(room.roomId) { mutableStateOf(false) }
    var showAppendImagePicker by remember(room.roomId) { mutableStateOf(false) }
    var pendingComposerMedia by remember(room.roomId) { mutableStateOf<List<PendingMediaPreviewItem>>(emptyList()) }
    var showMediaPreviewDialog by remember(room.roomId) { mutableStateOf(false) }
    val chatBackdropActive by remember(room.roomId, blurSupported, windowVisible, senderHistorySwipeState) {
        derivedStateOf {
            isChatScreenBackdropActive(
                blurSupported = blurSupported,
                windowVisible = windowVisible,
                roomMediaWallOpen = roomMediaWallMode != null,
                dateCalendarOpen = showDateCalendar,
                mediaPreviewOpen = showMediaPreviewDialog && pendingComposerMedia.isNotEmpty(),
                senderHistoryOpen = senderHistoryTarget != null,
                senderHistorySettled = isSenderHistorySettled,
                senderHistorySwipeProgress = senderHistorySwipeState.progress,
            )
        }
    }
    val backdrop: LayerBackdrop? = if (chatBackdropActive) {
        rememberLayerBackdrop {
            drawRect(pageBg)
            drawContent()
        }
    } else {
        null
    }
    val wallpaperBackdrop: LayerBackdrop? = if (
        chatBackdropActive &&
        (effectiveWallpaper.type == ChatWallpaperType.IMAGE || effectiveWallpaper.type == ChatWallpaperType.GRADIENT)
    ) {
        rememberLayerBackdrop {
            drawRect(pageBg)
            drawContent()
        }
    } else {
        null
    }
    var mediaPreviewInitialPage by remember(room.roomId) { mutableIntStateOf(0) }
    var sendOriginalImages by remember(room.roomId) { mutableStateOf(false) }
    var sendOriginalVideos by remember(room.roomId) { mutableStateOf(false) }
    var initialPreviewEditorTab by remember(room.roomId) { mutableStateOf<PhotoEditorTab?>(null) }
    var galleryState by remember { mutableStateOf<Pair<List<GalleryImageItem>, Int>?>(null) }
    var stickerViewerState by remember { mutableStateOf<Pair<List<GalleryImageItem>, Int>?>(null) }
    var activeForwardCard by remember { mutableStateOf<ForwardCardInfo?>(null) }
    var viewingCardSource by remember { mutableStateOf<String?>(null) }
    var pendingExternalButtonUrl by remember { mutableStateOf<String?>(null) }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var pendingScrollMessageId by remember(room.roomId) { mutableStateOf<String?>(null) }
    var pendingScrollAnimated by remember(room.roomId) { mutableStateOf(true) }
    var lastPokeSentAtMs by remember(room.roomId) { mutableLongStateOf(0L) }
    var savingImage by remember { mutableStateOf(false) }
    val autoRenewedMsgIds = remember(room.roomId) { mutableStateListOf<String>() }
    val autoRenewedReplyMsgIds = remember(room.roomId) { mutableStateListOf<String>() }

    val composerFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var pendingStickerImportTarget by remember { mutableStateOf<Pair<String?, String?>>(null to null) }
    var pendingSaveToStickerTarget by remember(room.roomId) { mutableStateOf<Pair<Message, MessageFile>?>(null) }
    var preferPrependLocalSticker by remember { mutableStateOf(true) }

    fun exitSearchMode() {
        showSearch = false
        searchQuery = ""
        searchSenderId = null
        selectedSearchTimeRange = SearchTimeRange.ALL
        showSearchTimeFilter = false
        searchListViewMode = false
        currentSearchMatchIndex = 0
        lastJumpedSearchMatchId = null
        highlightedMessageId = null
        store.clearRemoteSearch()
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    LaunchedEffect(highlightedMessageId, showSearch, searchListViewMode) {
        if (highlightedMessageId != null && !(showSearch && !searchListViewMode)) {
            delay(1500L)
            highlightedMessageId = null
        }
    }

    fun closeStickerPanel(immediately: Boolean = false) {
        pendingOpenStickerPanel = false
        dismissStickerPanelImmediately = immediately
        isStickerPanelSettledOpen = false
        if (immediately) {
            syncListWithStickerPanel = false
            isStickerPanelInLayout = false
            emojiDropletState.snapTo(false)
        } else if (showStickerPanel) {
            syncListWithStickerPanel = true
        }
        if (showStickerPanel) {
            showStickerPanel = false
        }
    }

    fun openStickerPanelNow(syncList: Boolean) {
        pendingOpenStickerPanel = false
        pendingImeAfterStickerPanel = false
        dismissStickerPanelImmediately = false
        syncListWithStickerPanel = syncList
        isStickerPanelInLayout = true
        isStickerPanelSettledOpen = false
        showStickerPanel = true
    }

    LaunchedEffect(showSearch) {
        if (showSearch) {
            pendingImeAfterStickerPanel = false
            closeStickerPanel(immediately = true)
            showAttachPanel = false
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    LaunchedEffect(Unit) {
        delay(350L)
        val regPx = with(density) { 28.dp.roundToPx() }
        val supPx = with(density) { 30.dp.roundToPx() }
        QqFaceThumbnailPrewarmer.prewarmIfNeeded(
            context = context,
            regularIconPx = regPx,
            superIconPx = supPx,
            recentFaceIds = store.localStickerIndex.recentFaceIds,
        )
    }

    LaunchedEffect(pendingOpenStickerPanel) {
        if (!pendingOpenStickerPanel) return@LaunchedEffect
        val thresholdPx = with(density) { 64.dp.roundToPx() }
        withTimeoutOrNull(200L) {
            snapshotFlow { imeInsets.getBottom(density) }
                .first { it <= navBarInsets.getBottom(density) + thresholdPx }
        }
        if (pendingOpenStickerPanel) {
            openStickerPanelNow(syncList = false)
        }
    }

    LaunchedEffect(room.roomId, dropletAnimationEnabled, showStickerPanel, dismissStickerPanelImmediately) {
        if (dropletAnimationEnabled) {
            stickerPanelSlideProgress.snapTo(if (showStickerPanel) 1f else 0f)
            if (showStickerPanel) {
                isStickerPanelInLayout = true
                if (isStickerPanelSettledOpen) {
                    emojiDropletState.snapTo(true)
                } else {
                    isStickerPanelSettledOpen = false
                    snapshotFlow { emojiDropletState.isOpen && emojiDropletState.isPanelSettled }
                        .first { it }
                    isStickerPanelSettledOpen = true
                }
            } else {
                isStickerPanelSettledOpen = false
                if (dismissStickerPanelImmediately) {
                    emojiDropletState.snapTo(false)
                    isStickerPanelInLayout = false
                } else if (isStickerPanelInLayout || emojiDropletState.isVisible) {
                    snapshotFlow { !emojiDropletState.isOpen && !emojiDropletState.isVisible }
                        .first { it }
                    isStickerPanelInLayout = false
                }
            }
        } else {
            emojiDropletState.snapTo(false)
            if (showStickerPanel) {
                isStickerPanelInLayout = true
                if (isStickerPanelSettledOpen) {
                    stickerPanelSlideProgress.snapTo(1f)
                } else {
                    isStickerPanelSettledOpen = false
                    if (stickerPanelSlideProgress.value <= 0f) {
                        withFrameNanos { }
                    }
                    stickerPanelSlideProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 280, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
                    )
                    isStickerPanelSettledOpen = true
                }
            } else {
                isStickerPanelSettledOpen = false
                if (dismissStickerPanelImmediately) {
                    stickerPanelSlideProgress.snapTo(0f)
                    isStickerPanelInLayout = false
                } else if (isStickerPanelInLayout || stickerPanelSlideProgress.value > 0f) {
                    stickerPanelSlideProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 220, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)),
                    )
                    isStickerPanelInLayout = false
                }
            }
        }
    }

    LaunchedEffect(pendingImeAfterStickerPanel) {
        if (!pendingImeAfterStickerPanel) return@LaunchedEffect
        val riseThresholdPx = with(density) { 48.dp.roundToPx() }
        withTimeoutOrNull(320L) {
            snapshotFlow { imeInsets.getBottom(density) }
                .first { it >= navBarInsets.getBottom(density) + riseThresholdPx }
        }
        delay(180L)
        pendingImeAfterStickerPanel = false
    }

    LaunchedEffect(showStickerPanel) {
        if (showStickerPanel) {
            delay(300L)
            store.refreshLocalStickers()
        }
    }

    BackHandler(enabled = showSearch) {
        if (showSearchTimeFilter) {
            showSearchTimeFilter = false
        } else {
            exitSearchMode()
        }
    }

    ChatVoiceBackHandler(
        voiceRecorder = voiceRecorder,
        voicePlayer = voicePlayer,
    )

    BackHandler(enabled = showStickerPanel || pendingOpenStickerPanel || showAttachPanel) {
        closeStickerPanel(immediately = false)
        showAttachPanel = false
    }

    LaunchedEffect(room.roomId, onSwipeBackEnabledChanged, voiceRecorder) {
        snapshotFlow {
            !multiSelectMode &&
                !showSearch &&
                senderHistoryTarget == null &&
                voiceRecorder.mode == VoiceRecordingMode.IDLE &&
                menuAnchorState.value == null &&
                avatarMenuAnchorState.value == null &&
                reactionUsersAnchorState.value == null &&
                galleryState == null &&
                stickerViewerState == null
        }
            .distinctUntilChanged()
            .collect { canSwipe ->
                onSwipeBackEnabledChanged(canSwipe)
            }
    }

    val localStickerImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val (targetPackId, newPackName) = pendingStickerImportTarget
        pendingStickerImportTarget = null to null
        if (uris.isNotEmpty()) {
            store.importLocalStickerUris(
                uris = uris,
                targetPackId = targetPackId,
                newPackName = newPackName,
            )
        }
    }

    val localStickerZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val (targetPackId, newPackName) = pendingStickerImportTarget
        pendingStickerImportTarget = null to null
        if (uri != null) {
            store.importLocalStickerZip(
                zipUri = uri,
                targetPackId = targetPackId,
                newPackName = newPackName,
            )
        }
    }

    val localStickerFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val (targetPackId, newPackName) = pendingStickerImportTarget
        pendingStickerImportTarget = null to null
        if (uri != null) {
            store.importLocalStickerFolder(
                treeUri = uri,
                targetPackId = targetPackId,
                newPackName = newPackName,
            )
        }
    }

    fun triggerReply(target: Message) {
        store.startReply(target)
        showAttachPanel = false
        val wasStickerOpen = showStickerPanel
        closeStickerPanel(immediately = wasStickerOpen)
        if (wasStickerOpen) {
            pendingImeAfterStickerPanel = true
        }
        if (voiceRecorder.mode == VoiceRecordingMode.IDLE) {
            scope.launch {
                runCatching { composerFocusRequester.requestFocus() }
                keyboardController?.show()
            }
        }
    }

    fun cleanupRemovedMediaItems(
        previous: List<PendingMediaPreviewItem>,
        next: List<PendingMediaPreviewItem>,
    ) {
        val keptPaths = next.flatMap { it.allCleanupFiles() }
            .map { it.absolutePath }
            .toHashSet()
        val removedFiles = previous.flatMap { it.allCleanupFiles() }
            .filter { it.absolutePath !in keptPaths }
        if (removedFiles.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                removedFiles.forEach { runCatching { it.delete() } }
            }
        }
    }

    fun dispatchMediaAndCaptionSend(
        items: List<PendingMediaPreviewItem>,
        useOriginalImages: Boolean,
        useOriginalVideos: Boolean,
        rawCaption: String,
    ): Boolean {
        if (items.isEmpty()) return false
        if (!store.isBridgeConnected) {
            Toast.makeText(context, "Bifröst 未连接，无法发送媒体", Toast.LENGTH_SHORT).show()
            return false
        }
        val images = items.filter { !it.isVideo }
        val videos = items.filter { it.isVideo }
        val unusedSources = images.mapNotNull { it.unusedSourceCleanupFile() }
        if (unusedSources.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                unusedSources.forEach { runCatching { it.delete() } }
            }
        }

        val cleanCaption = rawCaption.trim()
        val activeMentions = filterActiveMentions(cleanCaption, pendingMentions)
        if (cleanCaption.isNotEmpty()) {
            pendingMentions = emptyList()
        }
        if (rawCaption.isNotEmpty()) {
            store.clearDraftForSentMessage(room.roomId, clearText = true, clearReply = false)
        }

        var remainingCaption = cleanCaption
        if (images.isNotEmpty()) {
            store.sendImageUris(
                roomId = room.roomId,
                uris = images.map { it.uri },
                caption = remainingCaption,
                mentions = activeMentions,
                cleanupFiles = images.map { it.activeUriCleanupFile() },
                sendOriginal = useOriginalImages,
            )
            remainingCaption = ""
        }
        if (videos.isNotEmpty()) {
            store.sendVideoUris(
                roomId = room.roomId,
                uris = videos.map { it.uri },
                caption = remainingCaption,
                mentions = if (remainingCaption.isNotEmpty()) activeMentions else emptyList(),
                sendOriginal = useOriginalVideos,
            )
        }
        return true
    }

    fun appendPendingComposerItems(newItems: List<PendingMediaPreviewItem>): List<PendingMediaPreviewItem> {
        if (newItems.isEmpty()) return pendingComposerMedia
        val existingSourceUris = pendingComposerMedia.map { it.sourceUri }.toHashSet()
        val remainingSlots = (OutgoingMediaPolicy.MAX_PREVIEW_IMAGES - pendingComposerMedia.size).coerceAtLeast(0)
        val deduped = newItems
            .filter { it.sourceUri !in existingSourceUris }
            .take(remainingSlots)
        if (deduped.size < newItems.size && remainingSlots == 0) {
            Toast.makeText(
                context,
                "最多选择 ${OutgoingMediaPolicy.MAX_PREVIEW_IMAGES} 项媒体",
                Toast.LENGTH_SHORT,
            ).show()
        }
        if (deduped.isNotEmpty()) {
            pendingComposerMedia = pendingComposerMedia + deduped
        }
        return pendingComposerMedia
    }

    DisposableEffect(room.roomId) {
        onDispose {
            voicePlayer.stop()
            voiceRecorder.cancel()
            val filesToDelete = buildList {
                pendingCameraFile?.let(::add)
                pendingComposerMedia.forEach { addAll(it.allCleanupFiles()) }
            }
            if (filesToDelete.isNotEmpty()) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    filesToDelete.forEach { runCatching { it.delete() } }
                }
            }
        }
    }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            if (voiceRecorder.mode == VoiceRecordingMode.IDLE) {
                voiceRecorder.enterReady()
            }
            Toast.makeText(context, "已获得麦克风权限，点击或长按即可开始录音", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "未授予麦克风权限，无法录制语音", Toast.LENGTH_SHORT).show()
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = OutgoingMediaPolicy.MAX_PREVIEW_IMAGES),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        showAttachPanel = false
        val picked = uris.distinct().map { uri ->
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            buildPendingMediaPreviewItem(context, uri, isVideo = mime.startsWith("video/", ignoreCase = true))
        }
        appendPendingComposerItems(picked)
    }

    val appendImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = OutgoingMediaPolicy.MAX_PREVIEW_IMAGES),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val picked = uris.distinct().map { uri ->
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            buildPendingMediaPreviewItem(context, uri, isVideo = mime.startsWith("video/", ignoreCase = true))
        }
        appendPendingComposerItems(picked)
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        showAttachPanel = false
        val picked = uris.distinct().take(5).map { uri ->
            buildPendingMediaPreviewItem(context, uri, isVideo = true)
        }
        appendPendingComposerItems(picked)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        val photoFile = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (!success || uri == null) {
            photoFile?.delete()
            return@rememberLauncherForActivityResult
        }
        showAttachPanel = false
        val cameraItem = buildPendingMediaPreviewItem(context, uri, isVideo = false, cleanupFile = photoFile)
        val beforeSize = pendingComposerMedia.size
        val next = appendPendingComposerItems(listOf(cameraItem))
        if (next.size == beforeSize) {
            photoFile?.delete()
            return@rememberLauncherForActivityResult
        }
        initialPreviewEditorTab = null
        mediaPreviewInitialPage = next.lastIndex.coerceAtLeast(0)
        showMediaPreviewDialog = true
    }

    fun launchCamera() {
        if (!store.isBridgeConnected) {
            Toast.makeText(context, "Bifröst 未连接，无法拍照发送", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
            val photoFile = File(cameraDir, "photo_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
            pendingCameraFile = photoFile
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure { err ->
            Toast.makeText(context, err.message ?: "无法启动相机", Toast.LENGTH_SHORT).show()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        showAttachPanel = false
        scope.launch {
            val (fileName, _) = withContext(Dispatchers.IO) {
                queryDisplayNameAndSize(context, uri)
            }
            val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            store.sendFileUri(room.roomId, uri, fileName, mimeType)
        }
    }

    val windowState by remember(store, room.roomId) { derivedStateOf { store.windowStateFor(room.roomId) } }
    val isLoadingHistory = windowState.isLoadingOlder || windowState.isInitialLoading
    val hasMoreHistory = windowState.hasMoreOlder

    LaunchedEffect(room.roomId, store.isBridgeConnected, windowState.isInitialLoading) {
        if (room.isGroup && store.isBridgeConnected && !windowState.isInitialLoading) {
            delay(300L)
            store.loadGroupMembersIfNeeded(room.roomId)
        }
    }

    val searchFriendRemarks = if (showSearch) store.friendRemarksByUserId else emptyMap()
    val groupMembers = remember(store, room.roomId) {
        derivedStateOf(referentialEqualityPolicy()) { store.groupMembersByRoom[room.roomId].orEmpty() }
    }.value
    val groupMembersById = remember(groupMembers) { groupMembers.associateBy { it.userId } }
    val mentionSelfAccount = remember(store) {
        derivedStateOf { store.selfAccount }
    }.value
    val mentionContactsById = remember(store) {
        derivedStateOf(referentialEqualityPolicy()) { store.contactsById }
    }.value
    val mentionDisplayLookup = remember(groupMembersById, mentionContactsById, mentionSelfAccount) {
        MentionDisplayLookup(
            groupMembersById = groupMembersById,
            contactsById = mentionContactsById,
            selfUin = mentionSelfAccount?.uin ?: 0L,
            selfNick = mentionSelfAccount?.nick.orEmpty(),
        )
    }
    val hasAnySearchFilter = searchQuery.isNotBlank() ||
        selectedSearchTimeRange != SearchTimeRange.ALL ||
        searchSenderId != null
    val searchMatches = remember(
        showSearch,
        allMessages,
        store.remoteSearchResults,
        searchQuery,
        selectedSearchTimeRange,
        searchSenderId,
        searchFriendRemarks,
        groupMembersById,
    ) {
        resolveSearchMatches(
            showSearch = showSearch,
            allMessages = allMessages,
            remoteResults = store.remoteSearchResults,
            query = searchQuery,
            senderId = searchSenderId,
            timeRange = selectedSearchTimeRange,
            remarkByUserId = searchFriendRemarks,
            memberByUserId = groupMembersById,
        )
    }
    val showSearchList = showSearch &&
        searchListViewMode &&
        (hasAnySearchFilter || store.remoteSearchResults != null)
    val displayedMessages = if (showSearchList) searchMatches else allMessages

    val listState = remember(room.roomId) { LazyListState() }
    val searchListState = rememberLazyListState()
    var scrolledRoomId by remember { mutableStateOf<Long?>(null) }
    var lastNewestMsgId by remember { mutableStateOf<String?>(null) }
    var lastNewestStableKey by remember { mutableStateOf<String?>(null) }
    var lastNewestNonSendingMsgId by remember { mutableStateOf<String?>(null) }
    var wasDetachedWindow by remember(room.roomId) { mutableStateOf(false) }
    var previousTailMsgId by remember(room.roomId) { mutableStateOf<String?>(null) }
    val isSearchActive = showSearchList
    val isRemoteSearchMode = showSearchList
    val hasLoadNewerRow = !isSearchActive &&
        (windowState.hasMoreNewer || windowState.isLoadingNewer || windowState.newerLoadError != null)
    val hasLoadOlderRow = !isSearchActive &&
        (hasMoreHistory || isLoadingHistory || windowState.olderLoadError != null)
    val showHistoryStartMarker = !isSearchActive && !hasLoadOlderRow && displayedMessages.isNotEmpty()
    val bottomOffset = if (isSearchActive) 0 else computeAndroidBottomOffset(hasLoadNewerRow)
    val detachedAnchorTracker = remember(room.roomId) { DetachedViewportAnchorTracker() }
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
    val displayedMessagesState = rememberUpdatedState(displayedMessages)
    val searchMatchesState = rememberUpdatedState(searchMatches)
    val allMessagesState = rememberUpdatedState(allMessages)
    val pendingMentionsState = rememberUpdatedState(pendingMentions)
    val isRemoteSearchModeState = rememberUpdatedState(isRemoteSearchMode)
    val isSearchActiveState = rememberUpdatedState(isSearchActive)

    val jumpNavigator = remember(room.roomId) { ChatJumpNavigator() }
    val jumpStateVersionState = remember(room.roomId) { mutableIntStateOf(0) }
    var jumpStateVersion by jumpStateVersionState
    var isProgrammaticScrolling by remember(room.roomId) { mutableStateOf(false) }
    var activeScrollJob by remember(room.roomId) { mutableStateOf<Job?>(null) }
    var activeScrollToken by remember(room.roomId) { mutableIntStateOf(0) }
    var activeJumpLoads by remember(room.roomId) { mutableIntStateOf(0) }
    var jumpRequestSeq by remember(room.roomId) { mutableLongStateOf(0L) }
    var knownMessageIds by remember(room.roomId) { mutableStateOf<Set<String>>(emptySet()) }
    val unreadTracker = remember(room.roomId) { UnreadAboveTracker() }
    val unreadTrackerVersionState = remember(room.roomId) { mutableIntStateOf(0) }
    var unreadTrackerVersion by unreadTrackerVersionState
    var isJumpingToUnread by remember(room.roomId) { mutableStateOf(false) }
    val mentionTracker = remember(room.roomId) { MentionJumpTracker() }
    val mentionTrackerVersionState = remember(room.roomId) { mutableIntStateOf(0) }
    var mentionTrackerVersion by mentionTrackerVersionState
    var isJumpingToMention by remember(room.roomId) { mutableStateOf(false) }

    fun captureJumpOrigin(originMessageId: String? = null): ChatJumpOrigin {
        val remoteActive = isRemoteSearchModeState.value
        val searchActive = isSearchActiveState.value
        val msgs = if (remoteActive) allMessagesState.value else displayedMessagesState.value
        val curWin = store.windowStateFor(room.roomId)
        val curBottomOff = if (searchActive) {
            0
        } else {
            computeAndroidBottomOffset(
                curWin.hasMoreNewer || curWin.isLoadingNewer || curWin.newerLoadError != null,
            )
        }
        val atBottomOrigin = if (remoteActive) {
            !curWin.hasMoreNewer && (msgs.isEmpty() || listState.firstVisibleItemIndex <= curBottomOff + 1)
        } else {
            computeIsAtBottom(listState, msgs.size, curBottomOff, curWin.hasMoreNewer)
        }
        val fallbackId = if (msgs.isEmpty()) {
            null
        } else {
            val newestVis = if (remoteActive) -1 else computeNewestVisibleChronoIndex(listState, msgs.size, curBottomOff)
            val idx = if (newestVis >= 0) {
                newestVis.coerceIn(0, msgs.lastIndex)
            } else {
                MessageWindowReducer.listToChronoIndex(listState.firstVisibleItemIndex, msgs.size, curBottomOff)
                    .coerceIn(0, msgs.lastIndex)
            }
            msgs.getOrNull(idx)?.id
        }
        return ChatJumpOrigin(
            anchorMessageId = originMessageId ?: fallbackId,
            firstVisibleIndex = listState.firstVisibleItemIndex,
            firstVisibleOffset = listState.firstVisibleItemScrollOffset,
            wasAtBottom = atBottomOrigin,
        )
    }

    fun recordJumpOrigin(originMessageId: String? = null) {
        jumpNavigator.pushOrigin(captureJumpOrigin(originMessageId))
        jumpStateVersion++
    }

    fun captureDetachedViewportAnchor(msgs: List<Message>, curBottomOffset: Int) {
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        if (msgs.isEmpty() || visibleItems.isEmpty()) {
            detachedAnchorTracker.reset()
            return
        }
        val firstIdx = listState.firstVisibleItemIndex
        val firstOff = listState.firstVisibleItemScrollOffset.coerceAtLeast(0)
        val anchorVis = visibleItems.firstOrNull { it.index == firstIdx }
        if ((anchorVis != null && anchorVis.key in ANDROID_BOTTOM_CHROME_KEYS) || firstIdx < curBottomOffset) {
            detachedAnchorTracker.wasAnchoredOnBottomChrome = true
            val firstReal = visibleItems.firstOrNull {
                it.key !in ANDROID_BOTTOM_CHROME_KEYS &&
                    it.index >= curBottomOffset &&
                    it.index < curBottomOffset + msgs.size
            }
            if (firstReal != null) {
                val chrono = MessageWindowReducer.listToChronoIndex(firstReal.index, msgs.size, curBottomOffset)
                msgs.getOrNull(chrono)?.id?.takeIf { it.isNotBlank() }?.let { id ->
                    detachedAnchorTracker.lastRealAnchorMsgId = id
                    detachedAnchorTracker.lastRealAnchorScrollOffset = 0
                }
            }
        } else {
            detachedAnchorTracker.wasAnchoredOnBottomChrome = false
            val chrono = MessageWindowReducer.listToChronoIndex(firstIdx, msgs.size, curBottomOffset)
            val anchorId = msgs.getOrNull(chrono)?.id?.takeIf { it.isNotBlank() }
            if (anchorId != null) {
                detachedAnchorTracker.lastRealAnchorMsgId = anchorId
                detachedAnchorTracker.lastRealAnchorScrollOffset = firstOff
            }
        }
    }

    fun scrollToMessageById(targetId: String, animated: Boolean = true): Boolean {
        val targetMsg = displayedMessagesState.value.firstOrNull { MessageIdMatcher.isEquivalent(it.id, targetId) }
            ?: return false
        val resolvedTargetId = targetMsg.id
        highlightedMessageId = resolvedTargetId
        detachedAnchorTracker.reset()
        val token = ++activeScrollToken
        activeScrollJob?.cancel()
        isProgrammaticScrolling = true
        activeScrollJob = scope.launch {
            try {
                if (listState.layoutInfo.viewportSize.height == 0) {
                    withFrameNanos { }
                }
                val curMsgs = displayedMessagesState.value
                val curIdx = curMsgs.indexOfFirst { it.id == resolvedTargetId }
                if (curIdx >= 0) {
                    val curBottomOffset = if (isSearchActiveState.value) {
                        0
                    } else {
                        computeAndroidBottomOffset(
                            store.windowStateFor(room.roomId).let {
                                it.hasMoreNewer || it.isLoadingNewer || it.newerLoadError != null
                            },
                        )
                    }
                    val itemIdx = MessageWindowReducer.chronoToListIndex(curIdx, curMsgs.size, curBottomOffset)
                        .coerceAtLeast(0)
                    val centerOffset = -(listState.layoutInfo.viewportSize.height / 3).coerceAtLeast(0)
                    if (MessageWindowReducer.shouldAnimateScrollJump(itemIdx, listState.firstVisibleItemIndex, animated)) {
                        listState.animateScrollToItem(itemIdx, centerOffset)
                    } else {
                        listState.scrollToItem(itemIdx, centerOffset)
                    }
                }
            } finally {
                if (activeScrollToken == token) {
                    isProgrammaticScrolling = false
                }
            }
        }
        return true
    }

    fun scrollToBottomReturningToLatest() {
        detachedAnchorTracker.reset()
        val token = ++activeScrollToken
        activeScrollJob?.cancel()
        isProgrammaticScrolling = true
        activeScrollJob = scope.launch {
            try {
                if (store.windowStateFor(room.roomId).hasMoreNewer) {
                    activeJumpLoads++
                    try {
                        store.returnToLatest(room.roomId)
                        withFrameNanos { }
                    } finally {
                        activeJumpLoads = (activeJumpLoads - 1).coerceAtLeast(0)
                    }
                    listState.scrollToItem(0)
                } else if (MessageWindowReducer.shouldAnimateScrollJump(0, listState.firstVisibleItemIndex, animated = true)) {
                    listState.animateScrollToItem(0)
                } else {
                    listState.scrollToItem(0)
                }
            } finally {
                if (activeScrollToken == token) {
                    isProgrammaticScrolling = false
                }
            }
        }
    }

    suspend fun loadAroundAndScheduleScroll(
        targetId: String,
        beforeSchedule: () -> Unit = {},
        onFailure: suspend () -> Unit = {},
        animated: Boolean = false,
    ): Boolean {
        val reqSeq = ++jumpRequestSeq
        activeJumpLoads++
        detachedAnchorTracker.reset()
        return try {
            val loaded = store.loadMessagesAround(room.roomId, targetId)
            if (loaded) {
                if (jumpRequestSeq == reqSeq) {
                    beforeSchedule()
                    pendingScrollAnimated = animated
                    pendingScrollMessageId = targetId
                }
            } else {
                onFailure()
            }
            loaded
        } finally {
            activeJumpLoads = (activeJumpLoads - 1).coerceAtLeast(0)
        }
    }

    fun jumpToSearchMatch(index: Int) {
        val matches = searchMatchesState.value
        if (matches.isEmpty()) return
        val boundedIndex = index.coerceIn(0, matches.lastIndex)
        currentSearchMatchIndex = boundedIndex
        val target = matches[boundedIndex]
        lastJumpedSearchMatchId = matches.firstOrNull()?.id
        highlightedMessageId = target.id
        if (allMessagesState.value.any { MessageIdMatcher.isEquivalent(it.id, target.id) }) {
            jumpRequestSeq++
            scrollToMessageById(target.id, animated = true)
        } else {
            scope.launch {
                loadAroundAndScheduleScroll(target.id)
            }
        }
        if (boundedIndex >= matches.lastIndex - 2 && store.remoteSearchHasMore && !store.isSearchingRemote) {
            val (st, et) = selectedSearchTimeRange.computeBounds()
            store.searchMessagesRemote(
                roomId = room.roomId,
                keyword = searchQuery,
                senderId = searchSenderId,
                startTime = st,
                endTime = et,
                loadMore = true,
                silentEmptyToast = true,
            )
        }
    }

    LaunchedEffect(showSearch, searchQuery, selectedSearchTimeRange, searchSenderId) {
        if (!showSearch) return@LaunchedEffect
        val activeFilter = searchQuery.isNotBlank() ||
            selectedSearchTimeRange != SearchTimeRange.ALL ||
            searchSenderId != null
        if (!activeFilter) {
            store.clearRemoteSearch()
            currentSearchMatchIndex = 0
            lastJumpedSearchMatchId = null
            highlightedMessageId = null
            return@LaunchedEffect
        }
        delay(350L)
        val (st, et) = selectedSearchTimeRange.computeBounds()
        store.searchMessagesRemote(
            roomId = room.roomId,
            keyword = searchQuery,
            senderId = searchSenderId,
            startTime = st,
            endTime = et,
            loadMore = false,
            silentEmptyToast = true,
        )
    }

    LaunchedEffect(
        showSearch,
        searchListViewMode,
        searchQuery,
        selectedSearchTimeRange,
        searchSenderId,
        searchMatches.firstOrNull()?.id,
    ) {
        if (!showSearch || searchListViewMode) return@LaunchedEffect
        val activeFilter = searchQuery.isNotBlank() ||
            selectedSearchTimeRange != SearchTimeRange.ALL ||
            searchSenderId != null ||
            store.remoteSearchResults != null
        if (!activeFilter) {
            lastJumpedSearchMatchId = null
            return@LaunchedEffect
        }
        val firstMatch = searchMatches.firstOrNull()
        if (firstMatch != null && firstMatch.id != lastJumpedSearchMatchId) {
            lastJumpedSearchMatchId = firstMatch.id
            currentSearchMatchIndex = 0
            jumpToSearchMatch(0)
        } else if (firstMatch == null) {
            lastJumpedSearchMatchId = null
            highlightedMessageId = null
        }
    }

    LaunchedEffect(room.roomId) {
        snapshotFlow { store.pendingJumpTarget?.takeIf { it.first == room.roomId } }
            .filterNotNull()
            .collect {
                val targetId = store.consumePendingJumpTarget(room.roomId) ?: return@collect
                exitSearchMode()
                val curAll = allMessagesState.value
                val exists = curAll.any { MessageIdMatcher.isEquivalent(it.id, targetId) }
                if (exists) {
                    jumpRequestSeq++
                    scrolledRoomId = room.roomId
                    val curTail = curAll.lastOrNull()
                    lastNewestMsgId = curTail?.id
                    lastNewestStableKey = curTail?.let(store::stableMessageKey)
                    lastNewestNonSendingMsgId = curAll.lastOrNull { !MessageWindowReducer.isActivelySendingPending(it) }?.id
                    knownMessageIds = curAll.mapTo(HashSet()) { it.id }
                    wasDetachedWindow = store.windowStateFor(room.roomId).hasMoreNewer
                    previousTailMsgId = curTail?.id
                    detachedAnchorTracker.reset()
                    pendingScrollAnimated = true
                    pendingScrollMessageId = targetId
                } else {
                    loadAroundAndScheduleScroll(
                        targetId = targetId,
                        beforeSchedule = {
                            scrolledRoomId = room.roomId
                            val win = store.windowStateFor(room.roomId)
                            wasDetachedWindow = win.hasMoreNewer
                            val refreshed = store.messagesFor(room.roomId)
                            val refreshedTail = refreshed.lastOrNull()
                            lastNewestMsgId = refreshedTail?.id
                            lastNewestStableKey = refreshedTail?.let(store::stableMessageKey)
                            lastNewestNonSendingMsgId = refreshed.lastOrNull { !MessageWindowReducer.isActivelySendingPending(it) }?.id
                            previousTailMsgId = refreshedTail?.id
                            detachedAnchorTracker.reset()
                            knownMessageIds = refreshed.mapTo(HashSet()) { it.id }
                        },
                        onFailure = {
                            Toast.makeText(context, "未能定位该历史消息", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
    }

    LaunchedEffect(pendingScrollMessageId, isRemoteSearchMode) {
        val targetId = pendingScrollMessageId ?: return@LaunchedEffect
        if (isRemoteSearchMode) return@LaunchedEffect
        snapshotFlow {
            displayedMessagesState.value.any { MessageIdMatcher.isEquivalent(it.id, targetId) }
        }.first { it }
        val token = ++activeScrollToken
        activeScrollJob?.cancel()
        isProgrammaticScrolling = true
        var handedOffToScrollJob = false
        try {
            val useAnimated = pendingScrollAnimated
            withFrameNanos { }
            pendingScrollMessageId = null
            handedOffToScrollJob = scrollToMessageById(targetId, animated = useAnimated)
        } finally {
            if (!handedOffToScrollJob && activeScrollToken == token) {
                isProgrammaticScrolling = false
            }
        }
    }

    LaunchedEffect(
        room.roomId,
        displayedMessages,
        windowState.hasMoreNewer,
        isSearchActive,
        isRemoteSearchMode,
        activeJumpLoads,
    ) {
        if (isRemoteSearchMode || displayedMessages.isEmpty()) return@LaunchedEffect
        val currentIds = displayedMessages.mapTo(HashSet()) { it.id }
        val newest = displayedMessages.last()
        val newestStableKey = store.stableMessageKey(newest)
        val newestNonSendingId = displayedMessages.lastOrNull { !MessageWindowReducer.isActivelySendingPending(it) }?.id
        val windowJumpPending = activeJumpLoads > 0 ||
            pendingScrollMessageId != null ||
            windowState.isJumping ||
            store.pendingJumpTarget?.first == room.roomId
        if (scrolledRoomId != room.roomId &&
            pendingScrollMessageId == null &&
            activeJumpLoads == 0 &&
            store.pendingJumpTarget?.first != room.roomId
        ) {
            val token = ++activeScrollToken
            activeScrollJob?.cancel()
            isProgrammaticScrolling = true
            try {
                listState.scrollToItem(0)
                jumpNavigator.clearAll()
                jumpStateVersion++
            } finally {
                if (activeScrollToken == token) {
                    isProgrammaticScrolling = false
                }
            }
            scrolledRoomId = room.roomId
            lastNewestMsgId = newest.id
            lastNewestStableKey = newestStableKey
            lastNewestNonSendingMsgId = newestNonSendingId
            knownMessageIds = currentIds
            wasDetachedWindow = windowState.hasMoreNewer
            previousTailMsgId = newest.id
            detachedAnchorTracker.reset()
            captureDetachedViewportAnchor(displayedMessages, bottomOffset)
        } else if (scrolledRoomId == room.roomId) {
            val prevTail = previousTailMsgId
            var postMsgs = displayedMessages
            var postWindowState = windowState
            var postBottomOffset = bottomOffset
            if (wasDetachedWindow &&
                !isProgrammaticScrolling &&
                !windowJumpPending &&
                prevTail != null &&
                !MessageIdMatcher.isEquivalent(newest.id, prevTail)
            ) {
                withFrameNanos { }
                postMsgs = displayedMessagesState.value
                postWindowState = store.windowStateFor(room.roomId)
                postBottomOffset = if (isSearchActiveState.value) {
                    0
                } else {
                    computeAndroidBottomOffset(
                        postWindowState.hasMoreNewer ||
                            postWindowState.isLoadingNewer ||
                            postWindowState.newerLoadError != null,
                    )
                }
                if (postMsgs.isNotEmpty() && !isProgrammaticScrolling) {
                    val visibleItems = listState.layoutInfo.visibleItemsInfo
                    val firstIdx = listState.firstVisibleItemIndex
                    val anchorVis = visibleItems.firstOrNull { it.index == firstIdx }
                    val reanchorTarget = MessageWindowReducer.resolveDetachedNewerPageReanchor(
                        messages = postMsgs,
                        previousTailMsgId = prevTail,
                        currentBottomOffset = postBottomOffset,
                        firstVisibleIndex = firstIdx,
                        firstVisibleKey = anchorVis?.key,
                        bottomChromeKeys = ANDROID_BOTTOM_CHROME_KEYS,
                        wasAnchoredOnBottomChrome = detachedAnchorTracker.wasAnchoredOnBottomChrome,
                        lastRealAnchorMsgId = detachedAnchorTracker.lastRealAnchorMsgId,
                        lastRealAnchorScrollOffset = detachedAnchorTracker.lastRealAnchorScrollOffset,
                        hasVisibleItems = visibleItems.isNotEmpty(),
                    )
                    if (reanchorTarget != null) {
                        val token = ++activeScrollToken
                        activeScrollJob?.cancel()
                        isProgrammaticScrolling = true
                        try {
                            listState.scrollToItem(reanchorTarget.listIndex, reanchorTarget.scrollOffset)
                        } finally {
                            if (activeScrollToken == token) {
                                isProgrammaticScrolling = false
                            }
                        }
                    }
                }
            } else if (!isSearchActive &&
                !windowState.hasMoreNewer &&
                !wasDetachedWindow &&
                !windowJumpPending &&
                (newest.id != lastNewestMsgId || newestNonSendingId != lastNewestNonSendingMsgId)
            ) {
                val newlyAdded = displayedMessages.filter { it.id !in knownMessageIds }
                val nowMs = System.currentTimeMillis()
                val isOnlyPokeNotices = newlyAdded.isNotEmpty() &&
                    newlyAdded.all { isPokeNoticeMessage(it, nowMs, lastPokeSentAtMs) }
                val nearBottom = listState.firstVisibleItemIndex <= bottomOffset + 2
                val isBrandNewSelfTail = newest.isSelf &&
                    newest.id != lastNewestMsgId &&
                    newestStableKey != lastNewestStableKey
                if (isOnlyPokeNotices) {
                    if (!isProgrammaticScrolling && listState.firstVisibleItemIndex <= 1 && prevTail != null) {
                        val anchorChrono = displayedMessages.indexOfFirst { MessageIdMatcher.isEquivalent(it.id, prevTail) }
                        if (anchorChrono >= 0) {
                            val token = ++activeScrollToken
                            activeScrollJob?.cancel()
                            isProgrammaticScrolling = true
                            try {
                                val anchorItemIdx = MessageWindowReducer.chronoToListIndex(
                                    chronoIdx = anchorChrono,
                                    messageCount = displayedMessages.size,
                                    bottomOffset = bottomOffset,
                                ).coerceAtLeast(0)
                                listState.scrollToItem(anchorItemIdx, listState.firstVisibleItemScrollOffset)
                            } finally {
                                if (activeScrollToken == token) {
                                    isProgrammaticScrolling = false
                                }
                            }
                        }
                    }
                } else if (!isProgrammaticScrolling && (isBrandNewSelfTail || nearBottom)) {
                    val token = ++activeScrollToken
                    activeScrollJob?.cancel()
                    isProgrammaticScrolling = true
                    try {
                        val atExactBottom = listState.firstVisibleItemIndex == 0 &&
                            listState.firstVisibleItemScrollOffset == 0
                        if (!atExactBottom) {
                            if (isBrandNewSelfTail || newest.isSelf) listState.scrollToItem(0) else listState.animateScrollToItem(0)
                        }
                        jumpNavigator.clearAll()
                        jumpStateVersion++
                    } finally {
                        if (activeScrollToken == token) {
                            isProgrammaticScrolling = false
                        }
                    }
                } else if (newlyAdded.isNotEmpty()) {
                    jumpNavigator.onIncomingMessages(newlyAdded, isAtBottom = false)
                    jumpStateVersion++
                    if (mentionTracker.onIncomingMessages(newlyAdded, isAtBottom = false, selfUin = store.selfAccount?.uin ?: 0L)) {
                        mentionTrackerVersion++
                    }
                }
            }
            val finalNewest = postMsgs.lastOrNull() ?: newest
            knownMessageIds = if (postMsgs === displayedMessages) currentIds else postMsgs.mapTo(HashSet()) { it.id }
            lastNewestMsgId = finalNewest.id
            lastNewestStableKey = store.stableMessageKey(finalNewest)
            lastNewestNonSendingMsgId = postMsgs.lastOrNull { !MessageWindowReducer.isActivelySendingPending(it) }?.id
            wasDetachedWindow = postWindowState.hasMoreNewer
            previousTailMsgId = finalNewest.id
            captureDetachedViewportAnchor(postMsgs, postBottomOffset)
        }
    }

    val contentReveal = remember(room.roomId) { Animatable(0f) }
    val contentReady = scrolledRoomId == room.roomId || (!windowState.isInitialLoading && displayedMessages.isEmpty())
    LaunchedEffect(room.roomId, contentReady) {
        if (contentReady) {
            contentReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = ChatRevealEasing),
            )
        }
    }

    val entryUnread by remember(store, room.roomId) { derivedStateOf { store.roomEntryUnreadByRoom[room.roomId] } }
    val entryUnreadState = rememberUpdatedState(entryUnread)
    val unreadTrackingReady by remember(
        room.roomId,
        scrolledRoomId,
        windowState.isInitialLoading,
        windowState.isJumping,
        windowState.hasMoreNewer,
        isProgrammaticScrolling,
        isSearchActive,
        isRemoteSearchMode,
        displayedMessages,
        lastNewestMsgId,
    ) {
        derivedStateOf {
            !isSearchActive &&
                !isRemoteSearchMode &&
                scrolledRoomId == room.roomId &&
                !windowState.isInitialLoading &&
                !windowState.isJumping &&
                !windowState.hasMoreNewer &&
                !isProgrammaticScrolling &&
                displayedMessages.isNotEmpty() &&
                displayedMessages.lastOrNull()?.id == lastNewestMsgId
        }
    }
    val unreadTrackingReadyState = rememberUpdatedState(unreadTrackingReady)

    LaunchedEffect(entryUnread, displayedMessages, unreadTrackingReady) {
        val currentEntryUnread = entryUnread
        if (currentEntryUnread == null) {
            unreadTracker.clear()
        } else {
            unreadTracker.configure(
                unreadCount = currentEntryUnread.first,
                targetMsgId = currentEntryUnread.second,
                displayedMessages = displayedMessages,
                allowCaptureBaseline = unreadTrackingReady,
            )
        }
        unreadTrackerVersion++
    }

    val entryMention by remember(store, room.roomId) { derivedStateOf { store.roomEntryMentionByRoom[room.roomId] } }
    val entryMentionState = rememberUpdatedState(entryMention)
    val deferredMentions by remember(store, room.roomId) {
        derivedStateOf { store.deferredMentionsByRoom[room.roomId].orEmpty() }
    }
    val selfUin = store.selfAccount?.uin ?: 0L
    val mentionTrackingReady by remember(
        room.roomId,
        scrolledRoomId,
        windowState.isInitialLoading,
        windowState.isJumping,
        isProgrammaticScrolling,
        activeJumpLoads,
        pendingScrollMessageId,
        isSearchActive,
        isRemoteSearchMode,
        displayedMessages,
    ) {
        derivedStateOf {
            !isSearchActive &&
                !isRemoteSearchMode &&
                scrolledRoomId == room.roomId &&
                !windowState.isInitialLoading &&
                !windowState.isJumping &&
                !isProgrammaticScrolling &&
                activeJumpLoads == 0 &&
                pendingScrollMessageId == null &&
                displayedMessages.isNotEmpty()
        }
    }
    val mentionTrackingReadyState = rememberUpdatedState(mentionTrackingReady)

    LaunchedEffect(entryMention, entryUnread, displayedMessages, unreadTrackingReady, mentionTrackingReady, selfUin) {
        mentionTracker.configureEntry(
            seed = entryMention,
            unreadAnchorMsgId = entryUnread?.second,
            displayedMessages = displayedMessages,
            selfUin = selfUin,
            allowCaptureBaseline = unreadTrackingReady,
        )
        mentionTracker.syncDisplayedMessages(displayedMessages)
        if (mentionTrackingReady &&
            !isJumpingToMention &&
            displayedMessages.isNotEmpty() &&
            listState.layoutInfo.visibleItemsInfo.isNotEmpty()
        ) {
            val curBottomOff = if (isSearchActiveState.value) 0 else bottomOffset
            val oldestVis = computeOldestVisibleChronoIndex(listState, displayedMessages.size, curBottomOff)
            val newestVis = computeNewestVisibleChronoIndex(listState, displayedMessages.size, curBottomOff)
            if (oldestVis >= 0 && newestVis >= oldestVis) {
                mentionTracker.onViewportUpdated(displayedMessages, oldestVis, newestVis)
                if (!mentionTracker.hasPending && entryMention != null) {
                    store.dismissRoomEntryMention(room.roomId)
                }
            }
        }
        mentionTrackerVersion++
    }

    LaunchedEffect(deferredMentions) {
        if (deferredMentions.isNotEmpty() && mentionTracker.syncDeferredIncomingMentions(deferredMentions)) {
            mentionTrackerVersion++
        }
    }

    LaunchedEffect(room.roomId, isSearchActive, isRemoteSearchMode) {
        if (isSearchActive || isRemoteSearchMode) return@LaunchedEffect
        snapshotFlow {
            val msgs = displayedMessagesState.value
            val tailId = msgs.lastOrNull()?.id
            val prevTail = previousTailMsgId
            if (msgs.isEmpty() ||
                scrolledRoomId != room.roomId ||
                isProgrammaticScrolling ||
                activeJumpLoads > 0 ||
                pendingScrollMessageId != null ||
                prevTail == null ||
                tailId == null ||
                !MessageIdMatcher.isEquivalent(tailId, prevTail)
            ) {
                null
            } else {
                val visibleItems = listState.layoutInfo.visibleItemsInfo
                if (visibleItems.isEmpty()) {
                    null
                } else {
                    val win = store.windowStateFor(room.roomId)
                    val curBottomOff = computeAndroidBottomOffset(
                        win.hasMoreNewer || win.isLoadingNewer || win.newerLoadError != null,
                    )
                    val firstIdx = listState.firstVisibleItemIndex
                    val firstOff = listState.firstVisibleItemScrollOffset.coerceAtLeast(0)
                    val anchorVis = visibleItems.firstOrNull { it.index == firstIdx }
                    if ((anchorVis != null && anchorVis.key in ANDROID_BOTTOM_CHROME_KEYS) || firstIdx < curBottomOff) {
                        DetachedAnchorSnapshot(
                            onBottomChrome = true,
                            anchorMsgId = null,
                            scrollOffset = 0,
                        )
                    } else {
                        val chrono = MessageWindowReducer.listToChronoIndex(firstIdx, msgs.size, curBottomOff)
                        val anchorId = msgs.getOrNull(chrono)?.id?.takeIf { it.isNotBlank() }
                        DetachedAnchorSnapshot(
                            onBottomChrome = false,
                            anchorMsgId = anchorId,
                            scrollOffset = firstOff,
                        )
                    }
                }
            }
        }
            .distinctUntilChanged()
            .collect { snap ->
                if (snap == null) return@collect
                detachedAnchorTracker.wasAnchoredOnBottomChrome = snap.onBottomChrome
                if (!snap.onBottomChrome && snap.anchorMsgId != null) {
                    detachedAnchorTracker.lastRealAnchorMsgId = snap.anchorMsgId
                    detachedAnchorTracker.lastRealAnchorScrollOffset = snap.scrollOffset
                }
            }
    }

    LaunchedEffect(room.roomId, isSearchActive, isRemoteSearchMode) {
        if (isSearchActive || isRemoteSearchMode) return@LaunchedEffect
        snapshotFlow {
            val msgs = displayedMessagesState.value
            val layoutInfo = listState.layoutInfo
            val total = msgs.size
            if (total == 0 || layoutInfo.visibleItemsInfo.isEmpty()) {
                null
            } else {
                val win = store.windowStateFor(room.roomId)
                val bottomOff = computeAndroidBottomOffset(win.hasMoreNewer || win.isLoadingNewer || win.newerLoadError != null)
                val newestVis = computeNewestVisibleChronoIndex(layoutInfo, total, bottomOff)
                val oldestVis = computeOldestVisibleChronoIndex(layoutInfo, listState.firstVisibleItemIndex, total, bottomOff)
                val atBottom = if (win.hasMoreNewer) {
                    false
                } else {
                    newestVis >= total - 2 && listState.firstVisibleItemIndex <= bottomOff + 1
                }
                val jumpGuardActive = isProgrammaticScrolling ||
                    activeJumpLoads > 0 ||
                    pendingScrollMessageId != null ||
                    win.isJumping ||
                    store.pendingJumpTarget?.first == room.roomId
                val shouldOlder = scrolledRoomId == room.roomId &&
                    !jumpGuardActive &&
                    oldestVis in 0..MessageWindowReducer.PREFETCH_OLDER_THRESHOLD &&
                    win.hasMoreOlder &&
                    !win.isLoadingOlder &&
                    !win.isInitialLoading &&
                    win.olderLoadError == null
                val shouldNewer = scrolledRoomId == room.roomId &&
                    !jumpGuardActive &&
                    newestVis >= 0 &&
                    (total - 1 - newestVis) <= MessageWindowReducer.PREFETCH_NEWER_THRESHOLD &&
                    win.hasMoreNewer &&
                    !win.isLoadingNewer &&
                    win.newerLoadError == null
                ViewportTick(
                    oldestVis = oldestVis,
                    newestVis = newestVis,
                    total = total,
                    atBottom = atBottom,
                    isProgrammatic = isProgrammaticScrolling,
                    hasMoreNewer = win.hasMoreNewer,
                    shouldLoadOlder = shouldOlder,
                    shouldLoadNewer = shouldNewer,
                )
            }
        }
            .distinctUntilChanged()
            .collect { tick ->
                val t = tick ?: return@collect
                val msgs = displayedMessagesState.value
                if (msgs.size != t.total) return@collect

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

                if (unreadTrackingReadyState.value && entryUnreadState.value != null && !isJumpingToUnread) {
                    val prevRemaining = unreadTracker.peekRemaining(msgs, t.oldestVis)
                    val nextRemaining = unreadTracker.onViewportUpdated(msgs, t.oldestVis)
                    if (nextRemaining != prevRemaining || nextRemaining <= 0) {
                        unreadTrackerVersion++
                    }
                    if (nextRemaining <= 0) {
                        store.dismissRoomUnreadBanner(room.roomId)
                    }
                }

                if (mentionTrackingReadyState.value && !isJumpingToMention && t.oldestVis >= 0 && t.newestVis >= 0) {
                    if (mentionTracker.onViewportUpdated(msgs, t.oldestVis, t.newestVis)) {
                        mentionTrackerVersion++
                        if (!mentionTracker.hasPending && entryMentionState.value != null) {
                            store.dismissRoomEntryMention(room.roomId)
                        }
                    }
                }
            }
    }

    fun handleMessageActionUrl(msg: Message, rawUrl: String) {
        if (store.handleAiJumpUrl(rawUrl)) return
        val inlineCmd = MessageFormatter.parseInlineCommandUrl(rawUrl)
        when {
            inlineCmd != null -> {
                if (inlineCmd.reply) {
                    store.startReply(msg)
                }
                store.updateDraft(room.roomId, inlineCmd.command)
                Toast.makeText(context, "已填入命令", Toast.LENGTH_SHORT).show()
                scope.launch {
                    runCatching { composerFocusRequester.requestFocus() }
                    keyboardController?.show()
                }
            }
            MessageFormatter.isExternalHttpUrl(rawUrl) -> {
                pendingExternalButtonUrl = rawUrl
            }
            else -> {
                openExternalUrl(context, rawUrl)
            }
        }
    }

    val rowCallbacks = remember(room.roomId, room.isGroup, context, store, scope, voicePlayer, keyboardController) {
        ChatRowCallbacks(
            isListScrolling = {
                if (isRemoteSearchModeState.value) searchListState.isScrollInProgress else listState.isScrollInProgress
            },
            isMenuOpen = {
                menuAnchorState.value != null ||
                    avatarMenuAnchorState.value != null ||
                    reactionUsersAnchorState.value != null
            },
            isFileCached = { msg, f ->
                store.mediaCache?.peekCachedFileForMessageFile(room.roomId, msg.id, f) != null
            },
            fileDownloadProgressFor = { key -> store.fileDownloadProgress[key] },
            videoStageProgressFor = { msgId -> store.pendingVideoProgress[msgId] },
            fileUploadProgressFor = { msgId -> store.pendingFileProgress[msgId] },
            onResolveFileUrl = { msg, file, onResolved ->
                store.resolveFileDownloadUrl(room.roomId, msg.id, file, onResolved)
            },
            onSwipeReply = { msg ->
                if (!AiAssistantIds.isAiAssistantRoom(room.roomId)) {
                    triggerReply(msg)
                }
            },
            onToggleSelect = { msg ->
                if (selectedMessageIds.containsKey(msg.id)) {
                    selectedMessageIds.remove(msg.id)
                } else {
                    selectedMessageIds[msg.id] = true
                }
            },
            onToggleVoice = { msg, voiceFile ->
                val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
                    rawUrl = voiceFile.url,
                    serverBaseUrl = store.currentBridgeBaseUrl,
                    mimeType = voiceFile.type,
                )
                val resolvedFile = if (resolvedUrl != voiceFile.url) voiceFile.copy(url = resolvedUrl) else voiceFile
                val voiceCacheKey = MediaCacheKey.forMessageFile(room.roomId, msg.id, resolvedFile)
                val legacyCacheKey = if (resolvedFile !== voiceFile) {
                    MediaCacheKey.forMessageFile(room.roomId, msg.id, voiceFile)
                } else {
                    voiceCacheKey
                }
                val voiceCached = store.mediaCache?.let { cache ->
                    cache.isCached(voiceCacheKey) || cache.isCached(legacyCacheKey)
                } == true
                when {
                    resolvedUrl.equals("decoding", ignoreCase = true) -> {
                        store.renewMessage(room.roomId, msg)
                        Toast.makeText(context, "语音正在解码中，请稍候重试", Toast.LENGTH_SHORT).show()
                    }
                    resolvedUrl.isBlank() && !voiceCached -> {
                        store.renewMessage(room.roomId, msg)
                        Toast.makeText(context, "正在刷新语音地址…", Toast.LENGTH_SHORT).show()
                    }
                    else -> {
                        voicePlayer.togglePlay(
                            roomId = room.roomId,
                            message = msg,
                            file = resolvedFile,
                            mediaCache = store.mediaCache,
                            scope = scope,
                            onMarkedPlayed = { id -> store.markVoicePlayed(id) },
                        ) { err ->
                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onSeekVoice = { msg, voiceFile, fraction ->
                val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
                    rawUrl = voiceFile.url,
                    serverBaseUrl = store.currentBridgeBaseUrl,
                    mimeType = voiceFile.type,
                )
                val resolvedFile = if (resolvedUrl != voiceFile.url) voiceFile.copy(url = resolvedUrl) else voiceFile
                voicePlayer.seekTo(
                    roomId = room.roomId,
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
            onPrefetchVoice = { msg, voiceFile ->
                val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
                    rawUrl = voiceFile.url,
                    serverBaseUrl = store.currentBridgeBaseUrl,
                    mimeType = voiceFile.type,
                )
                if (resolvedUrl.isBlank() || resolvedUrl.equals("decoding", ignoreCase = true)) return@ChatRowCallbacks
                val resolvedFile = if (resolvedUrl != voiceFile.url) voiceFile.copy(url = resolvedUrl) else voiceFile
                val cacheKey = MediaCacheKey.forMessageFile(room.roomId, msg.id, resolvedFile)
                val existing = VoiceMetadataCache.get(cacheKey, resolvedUrl)
                if (existing != null && existing.waveform.isNotEmpty() && existing.durationMs > 0L) {
                    return@ChatRowCallbacks
                }
                val resolvedSize = resolvedFile.size
                val sizeLimitOk = resolvedSize == null || resolvedSize <= 3L * 1024L * 1024L
                if (!sizeLimitOk) return@ChatRowCallbacks
                scope.launch(Dispatchers.IO) {
                    val localFile = store.ensureVoiceFileCached(room.roomId, msg.id, resolvedFile)
                    if (localFile != null && localFile.exists()) {
                        AndroidAudioDecoder.analyzeFile(cacheKey, resolvedUrl, localFile)
                    }
                }
            },
            onPreviewImage = { msg, tappedFile, isSticker ->
                val items = mutableListOf<GalleryImageItem>()
                var idx = -1
                for (m in displayedMessagesState.value) {
                    for (f in m.files) {
                        if (!f.isImage) continue
                        val isTarget = m.id == msg.id &&
                            f.fid == tappedFile.fid &&
                            f.url == tappedFile.url &&
                            f.order == tappedFile.order
                        val effectiveSticker = MessageVisualClassifier.isMessageFileSticker(
                            m,
                            f,
                            MediaCacheKey.forMessageFile(m.roomId, m.id, f),
                        )
                        if (isTarget || effectiveSticker == isSticker) {
                            if (isTarget && idx < 0) idx = items.size
                            items.add(GalleryImageItem(m, f))
                        }
                    }
                }
                val targetState = if (items.isNotEmpty() && idx >= 0) {
                    items to idx
                } else {
                    listOf(GalleryImageItem(msg, tappedFile)) to 0
                }
                if (isSticker) {
                    stickerViewerState = targetState
                } else {
                    galleryState = targetState
                }
            },
            onOpenFile = { msg, file ->
                if (file.isVideo) {
                    val isLocalVideo = file.url.startsWith("file://", ignoreCase = true) ||
                        file.url.startsWith("content://", ignoreCase = true)
                    val hasHttpUrl = file.url.startsWith("http://", ignoreCase = true) ||
                        file.url.startsWith("https://", ignoreCase = true)
                    val mediaMgr = store.mediaCache
                    if (isLocalVideo || (hasHttpUrl && mediaMgr?.peekCachedFileForMessageFile(room.roomId, msg.id, file) != null)) {
                        activeVideo = Triple(msg, file, file.url)
                    } else if (mediaMgr != null) {
                        scope.launch {
                            val cachedOnDisk = withContext(Dispatchers.IO) {
                                mediaMgr.getCachedFileForMessageFile(
                                    roomId = room.roomId,
                                    messageId = msg.id,
                                    file = file,
                                    resolvedUrl = file.url,
                                    touchAccess = false,
                                )
                            }
                            if (cachedOnDisk != null) {
                                activeVideo = Triple(msg, file, file.url)
                            } else {
                                store.resolveFileDownloadUrl(room.roomId, msg.id, file) { resolvedUrl ->
                                    activeVideo = Triple(msg, file, resolvedUrl)
                                }
                            }
                        }
                    } else {
                        store.resolveFileDownloadUrl(room.roomId, msg.id, file) { resolvedUrl ->
                            activeVideo = Triple(msg, file, resolvedUrl)
                        }
                    }
                } else {
                    store.downloadAndOpenFile(room.roomId, msg.id, file) { localFile, mimeType ->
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
            onViewCardSource = { msg -> viewingCardSource = msg.code },
            onButtonClick = { msg, btn -> handleMessageActionUrl(msg, btn.url) },
            onMarkdownLinkClick = { msg, url -> handleMessageActionUrl(msg, url) },
            onAutoRenewImage = { msg ->
                if (CloudHistoryPolicy.isValidCloudAnchorMessageId(msg.id) && msg.id !in autoRenewedMsgIds) {
                    autoRenewedMsgIds.add(msg.id)
                    store.renewMessage(room.roomId, msg)
                }
            },
            onAutoRenewReplyImage = { msg ->
                if (CloudHistoryPolicy.isValidCloudAnchorMessageId(msg.id) && msg.id !in autoRenewedReplyMsgIds) {
                    autoRenewedReplyMsgIds.add(msg.id)
                    store.renewReplyImage(room.roomId, msg.id)
                }
            },
            onPokeSender = { senderId ->
                if (!AiAssistantIds.isAiAssistantRoom(room.roomId) &&
                    !AiAssistantIds.isAiAssistantRoom(senderId) &&
                    senderId > 0L
                ) {
                    lastPokeSentAtMs = System.currentTimeMillis()
                    store.sendPoke(room.roomId, senderId)
                }
            },
            onOpenUserProfile = { target ->
                if (AiAssistantIds.isAiAssistantRoom(target.userId)) {
                    showRoomInfo = true
                } else {
                    userProfileTarget = target
                }
            },
            onMentionSender = { senderId, name ->
                if (room.isGroup && senderId > 0L) {
                    val mentionText = "@${name.ifBlank { senderId.toString() }}"
                    store.updateDraft(room.roomId, "${store.draftFor(room.roomId)}$mentionText ")
                    val mention = AtMention(userId = senderId, text = mentionText)
                    val curMentions = pendingMentionsState.value
                    if (curMentions.none { !it.isAll && it.userId == senderId }) {
                        pendingMentions = curMentions + mention
                    }
                }
            },
            onAvatarLongClick = { anchor ->
                reactionUsersAnchorState.value = null
                if (AiAssistantIds.isAiAssistantRoom(room.roomId) || AiAssistantIds.isAiAssistantRoom(anchor.userId)) {
                    if (AiAssistantIds.isAiAssistantRoom(anchor.userId)) {
                        showRoomInfo = true
                    }
                } else {
                    avatarMenuAnchorState.value = anchor
                }
            },
            onReactionLongClick = { anchor ->
                menuAnchorState.value = null
                avatarMenuAnchorState.value = null
                focusedTextSelectionHost.clearSelection()
                messageFocusController.endFocus()
                reactionUsersAnchorState.value = anchor
            },
            onJumpToReply = { msg, replyId ->
                val remoteActive = isRemoteSearchModeState.value
                val curDisplayed = displayedMessagesState.value
                val curAll = allMessagesState.value
                val matchedDisplayed = if (remoteActive) null else curDisplayed.firstOrNull {
                    MessageIdMatcher.isEquivalent(it.id, replyId)
                }
                val matchedAll = if (remoteActive) curAll.firstOrNull {
                    MessageIdMatcher.isEquivalent(it.id, replyId)
                } else {
                    null
                }
                if (matchedDisplayed != null) {
                    jumpRequestSeq++
                    recordJumpOrigin(originMessageId = msg.id)
                    scrollToMessageById(matchedDisplayed.id, animated = true)
                } else if (matchedAll != null) {
                    jumpRequestSeq++
                    val preOrigin = captureJumpOrigin()
                    jumpNavigator.pushOrigin(preOrigin)
                    jumpStateVersion++
                    exitSearchMode()
                    pendingScrollAnimated = true
                    pendingScrollMessageId = matchedAll.id
                } else {
                    val preOrigin = captureJumpOrigin(originMessageId = if (remoteActive) null else msg.id)
                    scope.launch {
                        loadAroundAndScheduleScroll(
                            targetId = replyId,
                            beforeSchedule = {
                                jumpNavigator.pushOrigin(preOrigin)
                                jumpStateVersion++
                                exitSearchMode()
                            },
                            onFailure = {
                                Toast.makeText(context, "未在云端记录中找到原消息", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            },
            onLocateInContext = { msg ->
                val preOrigin = captureJumpOrigin()
                val applyLocateUiState = {
                    jumpNavigator.pushOrigin(preOrigin)
                    jumpStateVersion++
                    val matches = searchMatchesState.value
                    val matchIdx = matches.indexOfFirst { it.id == msg.id }.coerceAtLeast(0)
                    currentSearchMatchIndex = matchIdx
                    lastJumpedSearchMatchId = matches.firstOrNull()?.id
                    searchListViewMode = false
                    highlightedMessageId = msg.id
                }
                val wasRemoteSearch = isRemoteSearchModeState.value
                val existsLocally = allMessagesState.value.any { MessageIdMatcher.isEquivalent(it.id, msg.id) }
                if (existsLocally) {
                    jumpRequestSeq++
                    applyLocateUiState()
                    if (wasRemoteSearch) {
                        pendingScrollAnimated = true
                        pendingScrollMessageId = msg.id
                    } else {
                        scrollToMessageById(msg.id, animated = true)
                    }
                } else {
                    scope.launch {
                        loadAroundAndScheduleScroll(
                            targetId = msg.id,
                            beforeSchedule = applyLocateUiState,
                            onFailure = {
                                Toast.makeText(context, "未能定位该消息上下文", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            },
            onToggleReaction = { msg, reaction ->
                store.toggleReaction(room.roomId, msg.id, reaction)
            },
            onRetryPending = { msg ->
                store.retryPendingMessage(room.roomId, msg.id)
            },
            onRepeatMessage = { msg ->
                store.repeatMessage(room.roomId, msg)
            },
            onReEditRecalled = { msg ->
                val sourceMsg = if (msg.system) store.reEditableRecalledMessageFor(msg.id) ?: msg else msg
                val sanitized = sourceMsg.hikariaMarkdown?.takeIf { it.isNotBlank() }
                    ?: RecallInfoFormatter.sanitizePreservedBody(sourceMsg)
                val (editableText, mentions) = MessageFormatter.extractEditableTextAndMentions(sanitized)
                if (editableText.isNotBlank()) {
                    pendingMentions = mentions
                    store.updateDraft(room.roomId, editableText)
                    val targetReply = sourceMsg.replyTo
                    if (targetReply != null) {
                        val replyTarget = allMessagesState.value.firstOrNull { it.id == targetReply.messageId }
                            ?: Message(
                                id = targetReply.messageId,
                                roomId = room.roomId,
                                senderId = targetReply.senderId ?: 0L,
                                username = targetReply.username,
                                content = targetReply.content,
                                timestamp = "",
                                time = 0L,
                                files = targetReply.files,
                                code = targetReply.code,
                                deleted = targetReply.deleted,
                            )
                        store.startReply(replyTarget)
                    } else {
                        store.startReply(null)
                    }
                    showAttachPanel = false
                    val wasStickerOpen = showStickerPanel
                    closeStickerPanel(immediately = wasStickerOpen)
                    if (wasStickerOpen) {
                        pendingImeAfterStickerPanel = true
                    }
                    if (voiceRecorder.mode == VoiceRecordingMode.IDLE) {
                        scope.launch {
                            runCatching { composerFocusRequester.requestFocus() }
                            keyboardController?.show()
                        }
                    }
                }
            },
            onLongClick = { msg, bounds, pressInRoot ->
                reactionUsersAnchorState.value = null
                val list = displayedMessagesState.value
                val stableKey = store.stableMessageKey(msg).ifBlank { msg.id }
                val chronoIdx = list.indexOfLast { candidate ->
                    val candidateKey = store.stableMessageKey(candidate).ifBlank { candidate.id }
                    candidateKey == stableKey || MessageIdMatcher.isEquivalent(candidate.id, msg.id)
                }
                val liveShiftY = if (chronoIdx >= 0) messageFocusController.translationYForItem(chronoIdx) else 0f
                val restingBounds = if (liveShiftY != 0f) bounds.translate(0f, -liveShiftY) else bounds
                val restingPress = if (liveShiftY != 0f) Offset(pressInRoot.x, pressInRoot.y - liveShiftY) else pressInRoot
                if (chronoIdx >= 0) {
                    messageFocusController.beginFocus(stableKey, chronoIdx)
                }
                menuAnchorState.value = MessageMenuAnchor(
                    message = msg,
                    boundsInRoot = restingBounds,
                    pressPositionInRoot = restingPress,
                )
            },
        )
    }

    LaunchedEffect(room.roomId, messageFocusController, focusedTextSelectionHost, menuHitBounds) {
        snapshotFlow { menuAnchorState.value to displayedMessagesState.value }
            .collect { (anchor, list) ->
                if (anchor == null) {
                    focusedTextSelectionHost.clearSelection()
                    focusedTextSelectionHost.clearBounds()
                    menuHitBounds.clear()
                    messageFocusController.endFocus()
                } else {
                    val stableKey = store.stableMessageKey(anchor.message).ifBlank { anchor.message.id }
                    val chronoIdx = list.indexOfLast { candidate ->
                        val candidateKey = store.stableMessageKey(candidate).ifBlank { candidate.id }
                        candidateKey == stableKey || MessageIdMatcher.isEquivalent(candidate.id, anchor.message.id)
                    }
                    if (chronoIdx >= 0) {
                        if (!messageFocusController.targetFocused || messageFocusController.focusedMessageKey != stableKey) {
                            messageFocusController.beginFocus(stableKey, chronoIdx)
                        } else {
                            messageFocusController.updateFocusedChronoIndex(chronoIdx)
                        }
                    } else {
                        focusedTextSelectionHost.clearSelection()
                        focusedTextSelectionHost.clearBounds()
                        menuHitBounds.clear()
                        messageFocusController.endFocus()
                    }
                }
            }
    }

    val viewConfiguration = LocalViewConfiguration.current
    val dismissInputPanels = {
        pendingImeAfterStickerPanel = false
        closeStickerPanel(immediately = false)
        if (showAttachPanel) showAttachPanel = false
        focusManager.clearFocus()
        keyboardController?.hide()
    }
    val hasActiveInputPanel = {
        showStickerPanel || pendingOpenStickerPanel || showAttachPanel || imeInsets.getBottom(density) > 0
    }
    val hasActiveInputPanelState = rememberUpdatedState(hasActiveInputPanel)
    val dismissInputPanelsState = rememberUpdatedState(dismissInputPanels)
    val dismissOnDownScrollConnection = remember(density) {
        val thresholdPx = with(density) { 12.dp.toPx() }
        var downwardAccumPx = 0f
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y > 0f) {
                        downwardAccumPx += available.y
                        if (downwardAccumPx >= thresholdPx && hasActiveInputPanelState.value()) {
                            downwardAccumPx = 0f
                            dismissInputPanelsState.value()
                        }
                    } else if (available.y < 0f) {
                        downwardAccumPx = 0f
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                downwardAccumPx = 0f
                return Velocity.Zero
            }
        }
    }
    var composerDockHeightDp by remember { mutableStateOf(64.dp) }
    var composerChromeHeightDp by remember { mutableStateOf(64.dp) }
    var chatContainerHeightDp by remember { mutableFloatStateOf(0f) }
    val prefEmojiPanelHeightDp by remember(store) {
        derivedStateOf { store.prefsState.emojiPanelHeightDp }
    }
    var emojiPanelHeightDp by remember { mutableFloatStateOf(prefEmojiPanelHeightDp) }
    LaunchedEffect(prefEmojiPanelHeightDp) {
        emojiPanelHeightDp = prefEmojiPanelHeightDp
    }
    val attachSnapshot = attachDisplacement.captureCompositionSnapshot()
    val replySnapshot = replyDisplacement.captureCompositionSnapshot()
    val composerChromeOnlyDp = if (multiSelectMode || showSearch) {
        composerDockHeightDp.coerceAtLeast(56.dp)
    } else {
        composerChromeHeightDp.coerceAtLeast(56.dp)
    }
    val effectiveMaxEmojiPanelHeightDp = computeEffectiveMaxEmojiPanelHeightDp(
        containerHeightDp = chatContainerHeightDp,
        topReservedDp = listTopPadding.value,
        composerBarDp = composerChromeOnlyDp.value,
        bottomInsetDp = navBarBottomDp.value,
    )
    val clampedEmojiPanelHeightDp = emojiPanelHeightDp.coerceIn(
        MIN_EMOJI_PANEL_HEIGHT_DP,
        effectiveMaxEmojiPanelHeightDp,
    )
    val stickerPanelTotalHeightDp = (clampedEmojiPanelHeightDp + EMOJI_PANEL_BOTTOM_PADDING_DP).dp
    val bottomSpace = resolveStickerPanelBottomSpace(
        composerChromeOnlyDp = composerChromeOnlyDp,
        stickerPanelTotalHeightDp = stickerPanelTotalHeightDp,
        navBarBottomDp = navBarBottomDp,
        isStickerPanelInLayout = isStickerPanelInLayout,
        isStickerPanelSettledOpen = isStickerPanelSettledOpen,
        pendingOpenStickerPanel = pendingOpenStickerPanel,
        pendingImeAfterStickerPanel = pendingImeAfterStickerPanel,
        syncListWithStickerPanel = syncListWithStickerPanel,
    )
    val settledBottomDockDp = bottomSpace.settledBottomDockDp +
        attachSnapshot.settledBottomDp +
        replySnapshot.settledBottomDp
    val holdListSpaceForHandoff = bottomSpace.holdListSpaceForHandoff
    val reservedHandoffInsetDp = bottomSpace.reservedHandoffInsetDp

    fun Density.computeAllComposerPanelsListTranslationPx(): Float =
        ComposerListDisplacement.computeTotalTranslationPx(
            ComposerPanelDisplacementSlice(
                heightPx = stickerPanelTotalHeightDp.toPx(),
                progress = resolveStickerPanelProgress(
                    dropletAnimationEnabled = dropletAnimationEnabled,
                    dropletProgress = emojiDropletState.frame.p,
                    slideProgress = stickerPanelSlideProgress.value,
                ),
                isInLayout = isStickerPanelInLayout,
                isSettledOpen = isStickerPanelSettledOpen,
                syncListWithPanel = syncListWithStickerPanel,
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
        )
    val multiSelectToHereReserveDp = if (multiSelectMode) {
        MultiSelectToHereLayoutMetrics.LIST_EXTRA_BOTTOM_DP
    } else {
        0.dp
    }
    val listContentPadding = remember(
        listTopPadding,
        settledBottomDockDp,
        multiSelectToHereReserveDp,
        reservedHandoffInsetDp,
        bottomSystemInsets,
        density,
    ) {
        InsetsBottomPaddingValues(
            top = listTopPadding,
            start = 12.dp,
            end = 12.dp,
            extraBottom = settledBottomDockDp + 6.dp + multiSelectToHereReserveDp,
            minInsetsBottom = reservedHandoffInsetDp,
            bottomInsets = bottomSystemInsets,
            density = density,
        )
    }

    val rootLayoutCoordsHolder = remember { LayoutCoordsHolder() }
    SideEffect {
        val topPx = with(density) { listTopPadding.toPx() }
        transitionController.listTopY = topPx
        rootLayoutCoordsHolder.coords?.let { dissolveController.updateListTop(it, topPx) }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                val measured = with(density) { size.height.toDp().value }
                if (measured > 0f && abs(measured - chatContainerHeightDp) >= 1f) {
                    chatContainerHeightDp = measured
                }
            }
            .onGloballyPositioned {
                rootLayoutCoordsHolder.coords = it
                transitionController.containerCoords = it
                dissolveController.updateContainerCoords(it)
                dissolveController.updateListTop(it, with(density) { listTopPadding.toPx() })
            }
            .pointerInput(room.roomId, viewConfiguration, menuHitBounds, focusedTextSelectionHost, messageFocusController) {
                val touchSlop = viewConfiguration.touchSlop
                val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
                val textTolerancePx = 14.dp.toPx()
                val bubbleFallbackTolerancePx = 8.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (menuAnchorState.value == null) return@awaitEachGesture
                    val rootCoords = rootLayoutCoordsHolder.coords?.takeIf { it.isAttached }
                    val downInRoot = rootCoords?.localToRoot(down.position) ?: down.position
                    val action = resolveFocusedOverlayTouchAction(
                        pointerInRoot = downInRoot,
                        isReactionExpanded = menuHitBounds.isReactionExpanded,
                        hitsMenuSurface = menuHitBounds.contains(downInRoot),
                        hasSelectableFocusedText = focusedTextSelectionHost.activeSelectionState != null,
                        selectableTextBoundsInRoot = focusedTextSelectionHost.currentSelectableTextBoundsInRoot(),
                        focusedBubbleBoundsInRoot = focusedTextSelectionHost.currentFocusedBubbleBoundsInRoot(),
                        textTolerancePx = textTolerancePx,
                        bubbleFallbackTolerancePx = bubbleFallbackTolerancePx,
                    )
                    when (action) {
                        FocusedOverlayTouchAction.PASS_TO_MENU -> Unit
                        FocusedOverlayTouchAction.CONSUME_AND_DISMISS -> {
                            down.consume()
                            focusedTextSelectionHost.clearSelection()
                            messageFocusController.endFocus()
                            menuAnchorState.value = null
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                                if (event.changes.none { it.pressed }) break
                            }
                        }
                        FocusedOverlayTouchAction.PASS_TO_FOCUSED_TEXT -> {
                            val hadSelectionAtDown = focusedTextSelectionHost.hasSelection
                            val startPos = down.position
                            val startTimeMs = down.uptimeMillis
                            var moved = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > touchSlop) {
                                    moved = true
                                }
                                if (!change.pressed) {
                                    val elapsedMs = change.uptimeMillis - startTimeMs
                                    val hasSelectionNow = focusedTextSelectionHost.hasSelection
                                    if (!hadSelectionAtDown && !hasSelectionNow && !moved && elapsedMs < longPressTimeoutMs) {
                                        messageFocusController.endFocus()
                                        menuAnchorState.value = null
                                    }
                                    break
                                }
                            }
                        }
                    }
                }
            }
            .background(pageBg),
    ) {
        CompositionLocalProvider(LocalMentionDisplayLookup provides mentionDisplayLookup) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(dismissOnDownScrollConnection)
                .pointerInput(room.roomId, viewConfiguration) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val startPos = down.position
                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                if (!moved && hasActiveInputPanelState.value()) {
                                    dismissInputPanelsState.value()
                                }
                                break
                            }
                            val totalDx = change.position.x - startPos.x
                            val totalDy = change.position.y - startPos.y
                            if (hypot(totalDx, totalDy) > touchSlop) {
                                moved = true
                            }
                        }
                    }
                }
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
        ) {
                ChatWallpaperBackground(
                    wallpaper = effectiveWallpaper,
                    fallbackColor = pageBg,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (wallpaperBackdrop != null) Modifier.layerBackdrop(wallpaperBackdrop) else Modifier),
                )

                val cacheRevisionProvider = remember(store) { { store.cacheRevision } }
                CompositionLocalProvider(
                    LocalChatWallpaperStyle provides wallpaperStyle,
                    LocalCacheRevisionProvider provides cacheRevisionProvider,
                ) {
                NonInlineBoxSection {
                if (isRemoteSearchMode) {
                    LazyColumn(
                        state = searchListState,
                        userScrollEnabled = !messageFocusController.isActive,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = computeAllComposerPanelsListTranslationPx()
                            }
                            .verticalScrollbar(searchListState),
                        contentPadding = listContentPadding,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(
                            items = displayedMessages,
                            key = { index, msg ->
                                msg.id.ifBlank { "remote_blank_${index}_${msg.time}_${msg.senderId}" }
                            },
                            contentType = { _, msg ->
                                classifyMessageRowContentType(
                                    message = msg,
                                    antiRecallEnabled = antiRecallEnabled,
                                    showRawMarkdown = !markdownEnabled || store.isMessageShowingRawMarkdown(
                                        msg.roomId.takeIf { it != 0L } ?: room.roomId,
                                        msg.id,
                                    ),
                                )
                            },
                        ) { index, msg ->
                            val isFocusedRow = messageFocusController.isFocusedItem(index)
                            val showIncomingAvatarSlot = (room.isGroup || showSelfAvatarInChat) && !msg.isSelf
                            val isSelected by remember(msg.id) {
                                derivedStateOf { selectedMessageIds.containsKey(msg.id) }
                            }
                            val isHighlighted by remember(msg.id) {
                                derivedStateOf { highlightedMessageId == msg.id }
                            }
                            val effRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                            val showRawMarkdown by remember(effRoomId, msg.id, store, markdownEnabled) {
                                derivedStateOf { !markdownEnabled || store.isMessageShowingRawMarkdown(effRoomId, msg.id) }
                            }
                            val hasAudio = remember(msg.id, msg.files) { msg.files.any { it.isAudio } }
                            val isVoicePreparing by remember(msg.id, hasAudio, voicePlayer) {
                                derivedStateOf { hasAudio && voicePlayer.preparingMessageId == msg.id }
                            }
                            val isThisVoiceActive by remember(msg.id, hasAudio, voicePlayer) {
                                derivedStateOf { hasAudio && !voicePlayer.isPreviewMode && voicePlayer.activeMessageId == msg.id }
                            }
                            val isVoicePlaying = isThisVoiceActive && voicePlayer.isPlaying
                            val isVoicePaused = isThisVoiceActive && voicePlayer.isPaused
                            val voiceProgress = if (isThisVoiceActive) voicePlayer.progress else 0f
                            val voicePositionMs = if (isThisVoiceActive) voicePlayer.currentPositionMs else 0L
                            val isVoicePlayed by remember(msg.id, hasAudio, store) {
                                derivedStateOf { if (hasAudio) store.isVoicePlayed(msg.id) else true }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isFocusedRow) 10f else 0f)
                                    .graphicsLayer {
                                        translationY = messageFocusController.translationYForItem(index)
                                        alpha = messageFocusController.alphaForItem(index)
                                        val s = messageFocusController.scaleForItem(index)
                                        scaleX = s
                                        scaleY = s
                                    },
                            ) {
                            ChatMessageListRow(
                                message = msg,
                                originalReplyMessage = msg.replyTo?.messageId?.takeIf { it.isNotBlank() }?.let { roomMessagesById[it] },
                                isGroup = room.isGroup,
                                canSetMessageReaction = store.canSetMessageReaction,
                                showSenderHeader = room.isGroup && !msg.isSelf,
                                showSenderAvatar = showIncomingAvatarSlot,
                                showSenderAvatarSlot = showIncomingAvatarSlot,
                                grouping = MessageBubbleGrouping(),
                                senderMember = if (room.isGroup) {
                                    val memberUid = msg.senderId.takeIf { it > 0L }
                                        ?: if (msg.isSelf) (selfAccount?.uin ?: 0L) else 0L
                                    groupMembersById[memberUid]
                                } else {
                                    null
                                },
                                showSelfAvatar = showSelfAvatarInChat && msg.isSelf,
                                showSelfAvatarImage = showSelfAvatarInChat && msg.isSelf,
                                antiRecallEnabled = antiRecallEnabled,
                                showRawMarkdown = showRawMarkdown,
                                selfUin = selfAccount?.uin ?: 0L,
                                selfNick = selfAccount?.nick.orEmpty(),
                                isHighlighted = isHighlighted,
                                isSearchActive = isSearchActive,
                                multiSelectMode = multiSelectMode,
                                isSelected = isSelected,
                                canSwipeReply = !AiAssistantIds.isAiAssistantRoom(room.roomId) && canSwipeToReply(
                                    message = msg,
                                    multiSelectMode = multiSelectMode,
                                    isMenuOpen = isFocusedRow,
                                ),
                                isVoicePreparing = isVoicePreparing,
                                isVoicePlaying = isVoicePlaying,
                                isVoicePaused = isVoicePaused,
                                voiceProgress = voiceProgress,
                                voicePositionMs = voicePositionMs,
                                isVoicePlayed = isVoicePlayed,
                                cacheRevision = 0,
                                callbacks = rowCallbacks,
                                isFocusedForTextSelection = isFocusedRow && messageFocusController.targetFocused,
                                focusedTextSelectionHost = if (isFocusedRow) focusedTextSelectionHost else null,
                            )
                            }
                        }
                        if (store.remoteSearchHasMore) {
                            item(key = "remote_search_more", contentType = "remote_search_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                            .clickable(enabled = !store.isSearchingRemote) {
                                                val (st, et) = selectedSearchTimeRange.computeBounds()
                                                store.searchMessagesRemote(
                                                    roomId = room.roomId,
                                                    keyword = searchQuery,
                                                    senderId = searchSenderId,
                                                    startTime = st,
                                                    endTime = et,
                                                    loadMore = true,
                                                )
                                            }
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = if (store.isSearchingRemote) "加载中…" else "加载更多搜索结果",
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val rowMeta = remember(displayedMessages, antiRecallEnabled) {
                        val size = displayedMessages.size
                        val dayKeys = LongArray(size) { i ->
                            val m = displayedMessages[i]
                            if (m.time > 0L) MessageDayLabelFormatter.dayKey(m) else Long.MIN_VALUE
                        }
                        val fallbackLabels = arrayOfNulls<String>(size)
                        fun fallbackLabelAt(i: Int): String {
                            return fallbackLabels[i] ?: MessageDayLabelFormatter.formatLabel(displayedMessages[i]).also {
                                fallbackLabels[i] = it
                            }
                        }
                        List(size) { chronoIdx ->
                            val msg = displayedMessages[chronoIdx]
                            val prev = if (chronoIdx > 0) displayedMessages[chronoIdx - 1] else null
                            val next = if (chronoIdx + 1 < size) displayedMessages[chronoIdx + 1] else null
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
                            MessageRowLayoutMeta(
                                showDateHeader = showDateHeader,
                                dateLabel = dateLabel,
                                grouping = grouping,
                            )
                        }
                    }
                    val hasMoreNewerState = rememberUpdatedState(windowState.hasMoreNewer)
                    val plusOneHashRevisionState = remember(room.roomId) { mutableLongStateOf(0L) }
                    LaunchedEffect(room.roomId, windowState.hasMoreNewer) {
                        if (windowState.hasMoreNewer) return@LaunchedEffect
                        MediaContentHashCache.revisionFlow.collect { rev ->
                            if (plusOneHashRevisionState.longValue != rev) {
                                plusOneHashRevisionState.longValue = rev
                            }
                        }
                    }
                    val plusOneMessageIdsState = remember(room.roomId) {
                        derivedStateOf {
                            if (AiAssistantIds.isAiAssistantRoom(room.roomId)) {
                                return@derivedStateOf emptySet()
                            }
                            val rev = plusOneHashRevisionState.longValue
                            val msgs = displayedMessagesState.value
                            val atLiveTail = !hasMoreNewerState.value
                            if (rev >= 0L) {
                                MessageRepeatPolicy.computePlusOneMessageIds(
                                    messages = msgs,
                                    isAtLiveTail = atLiveTail,
                                )
                            } else {
                                emptySet()
                            }
                        }
                    }
                    val tailImageIndexingTargets = remember(displayedMessages, windowState.hasMoreNewer) {
                        if (windowState.hasMoreNewer) {
                            emptyList()
                        } else {
                            MessageRepeatPolicy.tailImageMessagesNeedingHash(displayedMessages).flatMap { msg ->
                                val roomForMsg = msg.roomId.takeIf { it != 0L } ?: room.roomId
                                msg.files.filter { it.isImage && it.url.isNotBlank() }.map { file ->
                                    MediaCacheKey.forMessageFile(roomForMsg, msg.id, file) to file.url
                                }
                            }
                        }
                    }
                    LaunchedEffect(room.roomId, tailImageIndexingTargets, store.mediaCache) {
                        val mgr = store.mediaCache ?: return@LaunchedEffect
                        if (tailImageIndexingTargets.isEmpty()) return@LaunchedEffect
                        withContext(Dispatchers.IO) {
                            for ((cacheKey, url) in tailImageIndexingTargets) {
                                if (!MediaContentHashCache.hasOriginalMd5(cacheKey, url)) {
                                    mgr.ensureImageContentHashIndexed(cacheKey, url)
                                }
                            }
                        }
                    }
                    val rowKeys = remember(displayedMessages, store) {
                        resolveAndroidMessageListKeys(displayedMessages, store::stableMessageKey)
                    }
                    val suppressPlacementAnim = isProgrammaticScrolling ||
                        activeJumpLoads > 0 ||
                        pendingScrollMessageId != null ||
                        windowState.isJumping ||
                        windowState.isLoadingNewer ||
                        windowState.isLoadingOlder ||
                        windowState.hasMoreNewer ||
                        wasDetachedWindow ||
                        listState.isScrollInProgress
                    val isAiAssistantRoom = AiAssistantIds.isAiAssistantRoom(room.roomId)
                    val isDarkTheme = LocalChatColors.current.isDark
                    val aiDisplayStyle = if (isAiAssistantRoom) {
                        store.aiAssistantProfile.displayStyle
                    } else {
                        im.yunluo7.hikaria.ai.AiAssistantDisplayStyle.BUBBLE
                    }
                    val aiMessageBridge = if (isAiAssistantRoom) {
                        val statusHint = store.aiAssistantStatusHint
                        val assistantName = store.aiAssistantProfile.name
                        remember(store, statusHint, isDarkTheme, aiDisplayStyle, assistantName, clipboard, context) {
                            AiAssistantMessageBridge(
                                messageById = store::aiAssistantMessageById,
                                statusHint = statusHint,
                                isDark = isDarkTheme,
                                displayStyle = aiDisplayStyle,
                                assistantName = assistantName,
                                onJumpToRef = { targetRoomId, targetMsgId ->
                                    store.openRoomAndJumpToMessage(targetRoomId, targetMsgId)
                                },
                                onRegenerate = { msgId -> store.regenerateAiAssistantReply(msgId) },
                                onCopyMarkdown = { md ->
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("ai_reply", md))
                                    Toast.makeText(context, "已复制 AI 回复", Toast.LENGTH_SHORT).show()
                                },
                                onDeleteMessage = { msgId -> store.deleteAiAssistantMessage(msgId) },
                            )
                        }
                    } else {
                        null
                    }
                    CompositionLocalProvider(
                        LocalAiAssistantMessageBridge provides aiMessageBridge,
                    ) {
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        userScrollEnabled = !messageFocusController.isActive,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = contentReveal.value
                                val panelShiftY = computeAllComposerPanelsListTranslationPx()
                                alpha = p
                                translationY = 14.dp.toPx() * (1f - p) + panelShiftY
                            }
                            .verticalScrollbar(listState, reverseLayout = true),
                        contentPadding = listContentPadding,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
                    ) {
                        item(key = "bottom_anchor", contentType = "bottom_anchor") {
                            Spacer(modifier = Modifier.height(0.dp))
                        }
                        if (isAiAssistantRoom && store.aiAssistantMessages.isEmpty()) {
                            item(key = "ai_welcome", contentType = "ai_welcome") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 20.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AiAssistantEmptyWelcomeCard(
                                        assistantName = store.aiAssistantProfile.name,
                                        subtitle = store.aiAssistantProfile.subtitle,
                                        isConfigured = store.prefsState.aiConfig.isConfigured,
                                        isDark = isDarkTheme,
                                        onOpenAiSettings = onOpenAiSettings,
                                        onPickStarter = { prompt -> store.sendAiAssistantMessage(prompt) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        if (hasLoadNewerRow) {
                            item(key = "load_newer", contentType = "loader_newer") {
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
                                    val retryEnabled = !windowState.isLoadingNewer
                                    val label = when {
                                        windowState.isLoadingNewer -> "正在加载更新消息…"
                                        windowState.newerLoadError != null -> "加载更新消息失败，点击重试"
                                        else -> "下滑加载更新消息"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MiuixTheme.colorScheme.surfaceContainer)
                                            .clickable(enabled = retryEnabled) {
                                                store.loadNewerMessages(
                                                    roomId = room.roomId,
                                                    viewportOldestChronoIndex = computeOldestVisibleChronoIndex(
                                                        listState = listState,
                                                        messageCount = displayedMessagesState.value.size,
                                                        bottomOffset = bottomOffset,
                                                    ),
                                                    forceRetry = true,
                                                )
                                            }
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            color = if (windowState.newerLoadError != null) {
                                                MiuixTheme.colorScheme.error
                                            } else {
                                                MiuixTheme.colorScheme.primary
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        items(
                            count = displayedMessages.size,
                            key = { r -> rowKeys[displayedMessages.lastIndex - r] },
                            contentType = { r ->
                                val itemMsg = displayedMessages[displayedMessages.lastIndex - r]
                                classifyMessageRowContentType(
                                    message = itemMsg,
                                    antiRecallEnabled = antiRecallEnabled,
                                    showRawMarkdown = !markdownEnabled || store.isMessageShowingRawMarkdown(
                                        itemMsg.roomId.takeIf { it != 0L } ?: room.roomId,
                                        itemMsg.id,
                                    ),
                                )
                            },
                        ) { r ->
                            val chronoIdx = displayedMessages.lastIndex - r
                            val msg = displayedMessages[chronoIdx]
                            val meta = rowMeta[chronoIdx]
                            val showDateHeader = meta.showDateHeader
                            val dateLabel = meta.dateLabel
                            val grouping = meta.grouping
                            val stableKey = store.stableMessageKey(msg)
                            val isFocusedRow = messageFocusController.isFocusedItem(chronoIdx)
                            Column(
                                modifier = Modifier
                                    .zIndex(if (isFocusedRow) 10f else 0f)
                                    .messageDissolveCapture(
                                        stableKey = stableKey,
                                        controller = dissolveController,
                                    )
                                    .messageDissolveReplacementReveal(
                                        stableKey = stableKey,
                                        controller = dissolveController,
                                    )
                                    .animateItem(
                                        fadeInSpec = null,
                                        placementSpec = if (suppressPlacementAnim) {
                                            null
                                        } else {
                                            MessagePlacementAnimSpec
                                        },
                                        fadeOutSpec = null,
                                    )
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        translationY = messageFocusController.translationYForItem(chronoIdx)
                                        alpha = messageFocusController.alphaForItem(chronoIdx)
                                        val s = messageFocusController.scaleForItem(chronoIdx)
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .padding(top = if (grouping.sameSenderAsPrev || showDateHeader) 0.dp else 6.dp),
                            ) {
                                if (showDateHeader && dateLabel.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (isFocusedRow) {
                                                    Modifier.graphicsLayer {
                                                        translationY = messageFocusController.translationYForAboveOfFocused() -
                                                            messageFocusController.translationYForItem(chronoIdx)
                                                        alpha = messageFocusController.unfocusedAlpha()
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val dividerEpochDay = MessageDayLabelFormatter.dayKey(msg)
                                            .takeIf { it != Long.MIN_VALUE }
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f))
                                                .clickable(enabled = !multiSelectMode && !isSearchActive) {
                                                    calendarInitialEpochDay = dividerEpochDay
                                                    showDateCalendar = true
                                                }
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
                                val showIncomingAvatarSlot = (room.isGroup || showSelfAvatarInChat) && !msg.isSelf
                                val isSelected by remember(msg.id) {
                                    derivedStateOf { selectedMessageIds.containsKey(msg.id) }
                                }
                                val isHighlighted by remember(msg.id) {
                                    derivedStateOf { highlightedMessageId == msg.id }
                                }
                                val hasAudio = remember(msg.id, msg.files) { msg.files.any { it.isAudio } }
                                val isVoicePreparing by remember(msg.id, hasAudio, voicePlayer) {
                                    derivedStateOf { hasAudio && voicePlayer.preparingMessageId == msg.id }
                                }
                                val isThisVoiceActive by remember(msg.id, hasAudio, voicePlayer) {
                                    derivedStateOf { hasAudio && !voicePlayer.isPreviewMode && voicePlayer.activeMessageId == msg.id }
                                }
                                val isVoicePlaying = isThisVoiceActive && voicePlayer.isPlaying
                                val isVoicePaused = isThisVoiceActive && voicePlayer.isPaused
                                val voiceProgress = if (isThisVoiceActive) voicePlayer.progress else 0f
                                val voicePositionMs = if (isThisVoiceActive) voicePlayer.currentPositionMs else 0L
                                val isVoicePlayed by remember(msg.id, hasAudio, store) {
                                    derivedStateOf { if (hasAudio) store.isVoicePlayed(msg.id) else true }
                                }
                                val showPlusOne by remember(msg.id, multiSelectMode, isSearchActive) {
                                    derivedStateOf {
                                        !multiSelectMode && !isSearchActive && msg.id in plusOneMessageIdsState.value
                                    }
                                }
                                val effRoomId = msg.roomId.takeIf { it != 0L } ?: room.roomId
                                val showRawMarkdown by remember(effRoomId, msg.id, store, markdownEnabled) {
                                    derivedStateOf { !markdownEnabled || store.isMessageShowingRawMarkdown(effRoomId, msg.id) }
                                }
                                ChatMessageListRow(
                                    message = msg,
                                    stableKey = stableKey,
                                    pendingCreatedAtMs = store.pendingCreatedAtMs(msg.id),
                                    transitionController = transitionController,
                                    originalReplyMessage = msg.replyTo?.messageId?.takeIf { it.isNotBlank() }?.let { roomMessagesById[it] },
                                    isGroup = room.isGroup,
                                    canSetMessageReaction = store.canSetMessageReaction,
                                    showSenderHeader = room.isGroup && !msg.isSelf && !grouping.sameSenderAsPrev,
                                    showSenderAvatar = showIncomingAvatarSlot && !grouping.sameSenderAsNext,
                                    showSenderAvatarSlot = showIncomingAvatarSlot,
                                    grouping = grouping,
                                    senderMember = if (room.isGroup) {
                                        val memberUid = msg.senderId.takeIf { it > 0L }
                                            ?: if (msg.isSelf) (selfAccount?.uin ?: 0L) else 0L
                                        groupMembersById[memberUid]
                                    } else {
                                        null
                                    },
                                    showSelfAvatar = showSelfAvatarInChat && msg.isSelf,
                                    showSelfAvatarImage = showSelfAvatarInChat && msg.isSelf && !grouping.sameSenderAsNext,
                                    antiRecallEnabled = antiRecallEnabled,
                                    showRawMarkdown = showRawMarkdown,
                                    reEditableOriginal = if (msg.system) store.reEditableRecalledMessageFor(msg.id) else null,
                                    selfUin = selfAccount?.uin ?: 0L,
                                    selfNick = selfAccount?.nick.orEmpty(),
                                    isHighlighted = isHighlighted,
                                    isSearchActive = isSearchActive,
                                    multiSelectMode = multiSelectMode,
                                    isSelected = isSelected,
                                    canSwipeReply = !AiAssistantIds.isAiAssistantRoom(room.roomId) && canSwipeToReply(
                                        message = msg,
                                        multiSelectMode = multiSelectMode,
                                        isMenuOpen = isFocusedRow,
                                    ),
                                    isVoicePreparing = isVoicePreparing,
                                    isVoicePlaying = isVoicePlaying,
                                    isVoicePaused = isVoicePaused,
                                    voiceProgress = voiceProgress,
                                    voicePositionMs = voicePositionMs,
                                    isVoicePlayed = isVoicePlayed,
                                    showPlusOne = showPlusOne,
                                    cacheRevision = 0,
                                    callbacks = rowCallbacks,
                                    isFocusedForTextSelection = isFocusedRow && messageFocusController.targetFocused,
                                    focusedTextSelectionHost = if (isFocusedRow) focusedTextSelectionHost else null,
                                )
                            }
                        }
                        if (hasLoadOlderRow) {
                            item(key = "load_older", contentType = "loader_older") {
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
                                    val retryEnabled = !isLoadingHistory
                                    val label = when {
                                        isLoadingHistory -> "正在加载历史消息…"
                                        windowState.olderLoadError != null -> "加载失败，点击重试"
                                        else -> "加载更早消息"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MiuixTheme.colorScheme.surfaceContainer)
                                            .clickable(enabled = retryEnabled) {
                                                store.loadOlderMessages(
                                                    roomId = room.roomId,
                                                    viewportNewestChronoIndex = computeNewestVisibleChronoIndex(
                                                        listState = listState,
                                                        messageCount = displayedMessagesState.value.size,
                                                        bottomOffset = bottomOffset,
                                                    ).takeIf { it >= 0 },
                                                    forceRetry = true,
                                                )
                                            }
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            color = if (windowState.olderLoadError != null) {
                                                MiuixTheme.colorScheme.error
                                            } else {
                                                MiuixTheme.colorScheme.primary
                                            },
                                        )
                                    }
                                }
                            }
                        } else if (showHistoryStartMarker) {
                            item(key = "history_start", contentType = "history_start") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            translationY = messageFocusController.translationYForAboveOfFocused()
                                            alpha = messageFocusController.unfocusedAlpha()
                                        }
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val hintModifier = if (wallpaperStyle.senderHeaderScrimColor.alpha > 0f) {
                                        Modifier
                                            .clip(CircleShape)
                                            .background(wallpaperStyle.senderHeaderScrimColor)
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    } else {
                                        Modifier
                                    }
                                    Box(modifier = hintModifier) {
                                        Text(
                                            text = "已加载当前全部缓存消息",
                                            fontSize = 11.sp,
                                            color = wallpaperStyle.hintTextColor,
                                        )
                                    }
                                    CloudBackfillActionButton(
                                        store = store,
                                        roomId = room.roomId,
                                        idleText = "从 QQ 云端补拉更早历史",
                                        fetchMode = CloudHistoryFetchMode.OLDER_FROM_EARLIEST,
                                    )
                                }
                            }
                        } else if (!isSearchActive &&
                            !isAiAssistantRoom &&
                            displayedMessages.isEmpty() &&
                            !windowState.isInitialLoading &&
                            !hasLoadOlderRow
                        ) {
                            item(key = "empty_cloud_backfill", contentType = "history_start") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val hintModifier = if (wallpaperStyle.senderHeaderScrimColor.alpha > 0f) {
                                        Modifier
                                            .clip(CircleShape)
                                            .background(wallpaperStyle.senderHeaderScrimColor)
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    } else {
                                        Modifier
                                    }
                                    Box(modifier = hintModifier) {
                                        Text(
                                            text = "暂无本地/服务端消息记录",
                                            fontSize = 12.sp,
                                            color = wallpaperStyle.hintTextColor,
                                        )
                                    }
                                    CloudBackfillActionButton(
                                        store = store,
                                        roomId = room.roomId,
                                        idleText = "补拉 QQ 云端历史",
                                        fetchMode = CloudHistoryFetchMode.LATEST,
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

        // 必须放在 .layerBackdrop(backdrop) 容器之外：ChatFloatingDateOverlay 通过 glassPillSurface -> drawBackdrop 采样 backdrop，同层嵌套会形成 RenderNode 递归环路导致 RenderThread 栈溢出崩溃
        NonInlineBoxSection {
                ChatFloatingDateOverlay(
                    listState = listState,
                    displayedMessagesState = displayedMessagesState,
                    bottomOffset = bottomOffset,
                    enabled = !isRemoteSearchMode && !isSearchActive && !multiSelectMode,
                    topPadding = listTopPadding + 6.dp,
                    backdrop = backdrop,
                    jumpPulseSeq = floatingDateJumpPulseSeq,
                    onClick = { focusedDay ->
                        calendarInitialEpochDay = focusedDay
                        showDateCalendar = true
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            alpha = messageFocusController.unfocusedAlpha(0.32f)
                        },
                )

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .graphicsLayer {
                            alpha = messageFocusController.unfocusedAlpha(0.32f)
                        }
                        .padding(top = listTopPadding + 4.dp, end = 12.dp),
                ) {
                    ChatUnreadAboveBannerOverlay(
                        listState = listState,
                        displayedMessagesState = displayedMessagesState,
                        bottomOffset = bottomOffset,
                        entryUnread = entryUnread,
                        unreadTracker = unreadTracker,
                        unreadTrackerVersionState = unreadTrackerVersionState,
                        unreadTrackingReady = unreadTrackingReady,
                        isJumpingToUnread = isJumpingToUnread,
                        enabled = !isSearchActive && !isRemoteSearchMode && !multiSelectMode,
                        onClick = {
                            val currentUnread = entryUnreadState.value ?: return@ChatUnreadAboveBannerOverlay
                            val preOrigin = captureJumpOrigin()
                            scope.launch {
                                val (unreadNum, targetMsgId) = currentUnread
                                isJumpingToUnread = true
                                try {
                                    var resolvedId = targetMsgId?.takeIf { it.isNotBlank() }
                                        ?: unreadTracker.currentTargetMessageId
                                    val initialMsgs = displayedMessagesState.value
                                    val initialNonSystemCount = initialMsgs.count { !it.system }
                                    if (resolvedId.isNullOrBlank() &&
                                        (unreadNum > initialMsgs.size || unreadNum > initialNonSystemCount)
                                    ) {
                                        resolvedId = store.resolveUnreadTargetMessageId(room.roomId, unreadNum)
                                            ?.takeIf { it.isNotBlank() }
                                            ?: entryUnreadState.value?.second?.takeIf { it.isNotBlank() }
                                            ?: unreadTracker.currentTargetMessageId
                                    }
                                    val curMsgs = displayedMessagesState.value
                                    val exceedsLoaded = unreadNum > curMsgs.size
                                    if (resolvedId.isNullOrBlank() && !exceedsLoaded) {
                                        resolvedId = unreadTracker.resolveTargetMessageId(curMsgs)
                                    }
                                    val dismissUnreadAndPushOrigin = {
                                        jumpNavigator.pushOrigin(preOrigin)
                                        jumpStateVersion++
                                        unreadTracker.dismiss()
                                        unreadTrackerVersion++
                                        store.dismissRoomUnreadBanner(room.roomId)
                                    }
                                    if (!resolvedId.isNullOrBlank()) {
                                        val existsLocally = curMsgs.any { MessageIdMatcher.isEquivalent(it.id, resolvedId) }
                                        if (existsLocally) {
                                            jumpRequestSeq++
                                            dismissUnreadAndPushOrigin()
                                            scrollToMessageById(resolvedId, animated = true)
                                        } else {
                                            loadAroundAndScheduleScroll(
                                                targetId = resolvedId,
                                                beforeSchedule = dismissUnreadAndPushOrigin,
                                                onFailure = {
                                                    val latestMsgs = displayedMessagesState.value
                                                    val fallbackIdx = (unreadTracker.resolveAnchorIndex(latestMsgs) ?: 0)
                                                        .coerceIn(0, latestMsgs.lastIndex.coerceAtLeast(0))
                                                    val fallbackId = latestMsgs.getOrNull(fallbackIdx)?.id
                                                    if (!fallbackId.isNullOrBlank()) {
                                                        if (unreadNum <= latestMsgs.size) {
                                                            dismissUnreadAndPushOrigin()
                                                        } else {
                                                            jumpNavigator.pushOrigin(preOrigin)
                                                            jumpStateVersion++
                                                        }
                                                        scrollToMessageById(fallbackId, animated = true)
                                                    }
                                                },
                                            )
                                        }
                                    } else if (curMsgs.isNotEmpty()) {
                                        jumpRequestSeq++
                                        jumpNavigator.pushOrigin(preOrigin)
                                        jumpStateVersion++
                                        scrollToMessageById(curMsgs.first().id, animated = true)
                                    }
                                } finally {
                                    isJumpingToUnread = false
                                }
                            }
                        },
                        modifier = Modifier,
                    )

                    ChatMentionJumpBannerOverlay(
                        listState = listState,
                        displayedMessagesState = displayedMessagesState,
                        bottomOffset = bottomOffset,
                        hasMoreNewer = windowState.hasMoreNewer,
                        mentionTracker = mentionTracker,
                        mentionTrackerVersionState = mentionTrackerVersionState,
                        isJumpingToMention = isJumpingToMention,
                        enabled = room.isGroup && !isSearchActive && !isRemoteSearchMode && !multiSelectMode,
                        onClick = {
                            val target = mentionTracker.peekNextTarget() ?: return@ChatMentionJumpBannerOverlay
                            if (isJumpingToMention) return@ChatMentionJumpBannerOverlay
                            val preOrigin = captureJumpOrigin()
                            val targetId = target.messageId
                            val curMsgs = displayedMessagesState.value
                            val localMatch = curMsgs.firstOrNull { MessageIdMatcher.isEquivalent(it.id, targetId) }
                            val consumeAndPushOrigin: () -> Unit = {
                                jumpNavigator.pushOrigin(preOrigin)
                                jumpStateVersion++
                                mentionTracker.markConsumed(targetId)
                                mentionTrackerVersion++
                                if (!mentionTracker.hasPending) {
                                    store.dismissRoomEntryMention(room.roomId)
                                }
                            }
                            if (localMatch != null) {
                                jumpRequestSeq++
                                consumeAndPushOrigin()
                                scrollToMessageById(localMatch.id, animated = true)
                            } else {
                                scope.launch {
                                    isJumpingToMention = true
                                    try {
                                        loadAroundAndScheduleScroll(
                                            targetId = targetId,
                                            beforeSchedule = consumeAndPushOrigin,
                                            onFailure = {
                                                mentionTracker.markConsumed(targetId)
                                                mentionTrackerVersion++
                                                if (!mentionTracker.hasPending) {
                                                    store.dismissRoomEntryMention(room.roomId)
                                                }
                                                Toast.makeText(context, "未找到目标@消息", Toast.LENGTH_SHORT).show()
                                            },
                                        )
                                    } finally {
                                        isJumpingToMention = false
                                    }
                                }
                            }
                        },
                        onLongPress = {
                            mentionTracker.dismissAll()
                            mentionTrackerVersion++
                            store.dismissRoomEntryMention(room.roomId)
                        },
                        modifier = Modifier,
                    )
                }
            }

            if (showTopBar) {
                val triggerInChatRemoteSearch = {
                    val (st, et) = selectedSearchTimeRange.computeBounds()
                    store.searchMessagesRemote(
                        roomId = room.roomId,
                        keyword = searchQuery,
                        senderId = searchSenderId,
                        startTime = st,
                        endTime = et,
                        loadMore = false,
                        silentEmptyToast = false,
                    )
                }
                if (showSearch) {
                    val selectedSenderLabel = searchSenderId?.let { uid ->
                        groupMembers.firstOrNull { it.userId == uid }?.displayName
                            ?: searchFriendRemarks[uid]
                            ?: uid.toString()
                    }
                    val selectedTimeRangeLabel = selectedSearchTimeRange
                        .takeIf { it != SearchTimeRange.ALL }
                        ?.label
                    ChatSearchTopBar(
                        insets = insets,
                        backdrop = backdrop,
                        query = searchQuery,
                        onQueryChange = {
                            searchQuery = it
                            if (it.isBlank() && selectedSearchTimeRange == SearchTimeRange.ALL && searchSenderId == null) {
                                store.clearRemoteSearch()
                                searchListViewMode = false
                                currentSearchMatchIndex = 0
                                lastJumpedSearchMatchId = null
                                highlightedMessageId = null
                            }
                        },
                        focusRequester = searchFocusRequester,
                        selectedSenderLabel = selectedSenderLabel,
                        selectedTimeRangeLabel = selectedTimeRangeLabel,
                        hasAnyFilter = hasAnySearchFilter,
                        onClearSender = { searchSenderId = null },
                        onClearTimeRange = { selectedSearchTimeRange = SearchTimeRange.ALL },
                        onClearAll = {
                            searchQuery = ""
                            searchSenderId = null
                            selectedSearchTimeRange = SearchTimeRange.ALL
                            searchListViewMode = false
                            currentSearchMatchIndex = 0
                            lastJumpedSearchMatchId = null
                            highlightedMessageId = null
                            store.clearRemoteSearch()
                        },
                        onSubmitSearch = {
                            triggerInChatRemoteSearch()
                            keyboardController?.hide()
                        },
                        onExitSearch = { exitSearchMode() },
                        edgeFadeBackdrop = wallpaperBackdrop,
                        edgeFadeColor = wallpaperStyle.topEdgeFadeColor,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                } else {
                    val onTopBarTitleClick = remember(room.roomId, room.roomName, room.isGroup) {
                        {
                            if (AiAssistantIds.isAiAssistantRoom(room.roomId)) {
                                showRoomInfo = true
                            } else if (!room.isGroup && room.roomId > 0L) {
                                userProfileTarget = UserProfileTarget(
                                    userId = room.roomId,
                                    nameHint = room.roomName,
                                )
                            } else if (room.isGroup && room.roomId < 0L) {
                                showGroupProfileDialog = true
                            } else {
                                showRoomInfo = true
                            }
                        }
                    }
                    val onTopBarSearchClick = remember(room.roomId) {
                        {
                            showSearch = true
                            pendingImeAfterStickerPanel = false
                            closeStickerPanel(immediately = false)
                            showAttachPanel = false
                            searchListViewMode = false
                            showSearchTimeFilter = false
                        }
                    }
                    val onTopBarInfoClick = remember(room.roomId) {
                        { showRoomInfo = true }
                    }
                    ChatCompactTopBarHost(
                        roomId = room.roomId,
                        roomName = room.roomName,
                        isGroup = room.isGroup,
                        online = room.online,
                        effectiveMemberCount = maxOf(room.memberCount, groupMembers.size),
                        showBack = showBack,
                        onBack = onBack,
                        insets = insets,
                        backdrop = backdrop,
                        wallpaperBackdrop = wallpaperBackdrop,
                        topEdgeFadeColor = wallpaperStyle.topEdgeFadeColor,
                        onTitleClick = onTopBarTitleClick,
                        onSearchClick = onTopBarSearchClick,
                        onInfoClick = onTopBarInfoClick,
                        subtitleOverride = if (AiAssistantIds.isAiAssistantRoom(room.roomId)) {
                            when {
                                store.aiAssistantGenerating -> store.aiAssistantStatusHint.ifBlank { "正在思考…" }
                                store.supportsBridgeAiRuntime -> "✦ Bifröst 服务端运行"
                                else -> store.aiAssistantProfile.subtitle.ifBlank { "内置 AI 助手" }
                            }
                        } else {
                            null
                        },
                        showVoiceCallButton = store.supportsVoiceCall && !AiAssistantIds.isAiAssistantRoom(room.roomId),
                        onVoiceCallClick = {
                            if (room.isGroup) {
                                if (joinedThisGroupVoice) {
                                    store.voiceCallController?.expandFromFloating()
                                } else {
                                    showGroupVoiceEntrySheet = true
                                }
                            } else {
                                store.startVoiceCall(room.roomId, room.roomName)
                            }
                        },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }

            DisposableEffect(room.roomId, displayedMessagesState, voicePlayer) {
                voicePlayer.onTrackCompleted = { completedRoomId, completedMsgId ->
                    val roomMsgs = if (completedRoomId == room.roomId) {
                        displayedMessagesState.value
                    } else {
                        store.messagesFor(completedRoomId)
                    }
                    val next = VoiceWaveformCodec.findNextVoiceMessage(roomMsgs, completedMsgId)
                    if (next != null) {
                        val (nextMsg, nextFile) = next
                        val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
                            rawUrl = nextFile.url,
                            serverBaseUrl = store.currentBridgeBaseUrl,
                            mimeType = nextFile.type,
                        )
                        val resolvedFile = if (resolvedUrl != nextFile.url) nextFile.copy(url = resolvedUrl) else nextFile
                        voicePlayer.togglePlay(
                            roomId = completedRoomId,
                            message = nextMsg,
                            file = resolvedFile,
                            mediaCache = store.mediaCache,
                            scope = scope,
                            onMarkedPlayed = { id -> store.markVoicePlayed(id) },
                        ) { err ->
                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                onDispose {
                    voicePlayer.onTrackCompleted = null
                }
            }

            AnimatedVisibility(
                visible = showGroupVoiceBanner,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = if (showTopBar) topBarInsetPadding + 62.dp else externalTopPadding + 4.dp,
                    ),
            ) {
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
                            store.voiceCallController?.expandFromFloating()
                        } else {
                            showGroupVoiceEntrySheet = true
                        }
                    },
                    onActionClick = {
                        if (joinedThisGroupVoice) {
                            store.voiceCallController?.expandFromFloating()
                        } else if (voiceState != null &&
                            voiceState.phase != VoiceCallPhase.IDLE &&
                            voiceState.phase != VoiceCallPhase.ENDED &&
                            !joinedThisGroupVoice
                        ) {
                            showGroupVoiceEntrySheet = true
                        } else {
                            store.joinGroupVoiceCall(room.roomId, room.roomName)
                        }
                    },
                )
            }

            AnimatedVisibility(
                visible = showScheduledBanner,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(3f)
                    .padding(
                        top = (if (showTopBar) topBarInsetPadding + 64.dp else externalTopPadding + 4.dp) +
                            if (showGroupVoiceBanner) 56.dp else 0.dp,
                    ),
            ) {
                ScheduledMessagesTopBanner(
                    roomId = room.roomId,
                    items = scheduledMessages,
                    backdrop = backdrop,
                    onSendNow = { item -> store.sendScheduledMessageNow(item.id, item.roomId) },
                    onEdit = { item -> editingScheduledMessage = item },
                    onCancel = { item -> store.cancelScheduledMessage(item.id, item.roomId) },
                )
            }

            AnimatedVisibility(
                visible = showVoicePlayerBar,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        top = (if (showTopBar) topBarInsetPadding + 64.dp else externalTopPadding + 4.dp) +
                            (if (showGroupVoiceBanner) 56.dp else 0.dp) +
                            if (showScheduledBanner) 54.dp else 0.dp,
                    ),
            ) {
                VoicePlaybackTopBar(
                    senderName = voicePlayer.activeSenderName,
                    isPlaying = voicePlayer.isPlaying,
                    currentPositionMs = voicePlayer.currentPositionMs,
                    durationMs = voicePlayer.durationMs,
                    progress = voicePlayer.progress,
                    playbackSpeed = voicePlayer.playbackSpeed,
                    isEarpieceMode = voicePlayer.isEarpieceMode,
                    backdrop = backdrop,
                    onTogglePlayPause = {
                        if (voicePlayer.isPlaying) {
                            voicePlayer.pause()
                        } else {
                            voicePlayer.resume()
                        }
                    },
                    onCycleSpeed = {
                        val nextSpeed = VoicePlaybackSpeed.fromRate(voicePlayer.playbackSpeed).next().rate
                        voicePlayer.setSpeed(nextSpeed)
                        store.setVoicePlaybackSpeed(nextSpeed)
                    },
                    onJumpToMessage = {
                        val targetRoom = voicePlayer.activeRoomId
                        val targetMsg = voicePlayer.activeMessageId
                        if (targetRoom != null && targetMsg != null && targetRoom == room.roomId) {
                            scrollToMessageById(targetMsg, animated = true)
                        }
                    },
                    onClose = { voicePlayer.stop() },
                )
            }

            ChatCloudHistoryProgressOverlay(
                store = store,
                roomId = room.roomId,
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        top = (if (showTopBar) topBarInsetPadding + 64.dp else externalTopPadding + 4.dp) +
                            (if (showGroupVoiceBanner) 56.dp else 0.dp) +
                            (if (showScheduledBanner) 54.dp else 0.dp) +
                            if (showVoicePlayerBar) 48.dp else 0.dp,
                    ),
            )

            val isAiRoomForGenBar = AiAssistantIds.isAiAssistantRoom(room.roomId)
            val showAiGenBar = isAiRoomForGenBar && (
                store.aiAssistantGenerating ||
                    store.aiAssistantQueuedMessages.isNotEmpty() ||
                    store.aiAssistantPendingSteerMessages.isNotEmpty()
                )
            AnimatedVisibility(
                visible = showAiGenBar,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(3f)
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = if (showTopBar) topBarInsetPadding + 64.dp else externalTopPadding + 8.dp,
                    ),
            ) {
                AiAssistantGeneratingBar(
                    statusHint = store.aiAssistantStatusHint,
                    isDark = LocalChatColors.current.isDark,
                    onStop = { store.stopAiAssistantGeneration() },
                    isGenerating = store.aiAssistantGenerating,
                    followUpMode = store.aiAssistantProfile.followUpMode,
                    onFollowUpModeChange = { store.setAiAssistantFollowUpMode(it) },
                    queuedMessages = store.aiAssistantQueuedMessages,
                    pendingSteerMessages = store.aiAssistantPendingSteerMessages,
                    onPromoteQueuedToSteer = { store.promoteQueuedAiAssistantMessageToSteer(it) },
                    onRemoveQueued = { store.removeQueuedAiAssistantMessage(it) },
                    onSendNextQueued = { store.sendNextQueuedAiAssistantMessageNow() },
                    onClearQueued = { store.clearQueuedAiAssistantMessages() },
                )
            }

            val aiSummaryState by remember(store, room.roomId) {
                derivedStateOf { store.aiSummaryStateFor(room.roomId) }
            }
            val aiForwardSummaryState by remember(store, room.roomId) {
                derivedStateOf { store.activeBackgroundForwardSummaryForRoom(room.roomId) }
            }
            val showRoomSummaryPill = !showAiSummaryDialog && aiSummaryState?.shouldShowStatusBanner == true
            val showForwardSummaryPill = aiForwardSummaryState != null
            AnimatedVisibility(
                visible = showRoomSummaryPill || showForwardSummaryPill,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(3f)
                    .padding(
                        top = (if (showTopBar) topBarInsetPadding + 64.dp else externalTopPadding + 4.dp) +
                            (if (showGroupVoiceBanner) 56.dp else 0.dp) +
                            (if (showScheduledBanner) 54.dp else 0.dp) +
                            if (showVoicePlayerBar) 48.dp else 0.dp,
                    ),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (showRoomSummaryPill) {
                        aiSummaryState?.let { state ->
                            AndroidAiSummaryStatusPill(
                                state = state,
                                backdrop = backdrop,
                                onOpen = { showAiSummaryDialog = true },
                                onStop = { store.stopAiSummary(room.roomId) },
                                onDismissBanner = { store.dismissAiSummaryBanner(room.roomId) },
                            )
                        }
                    }
                    if (showForwardSummaryPill) {
                        aiForwardSummaryState?.let { fwdState ->
                            AndroidAiForwardSummaryStatusPill(
                                state = fwdState,
                                backdrop = backdrop,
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

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(imeInsets)
                .height(composerChromeOnlyDp + navBarBottomDp + 18.dp)
                .edgeFadeBackground(
                    wallpaperBackdrop = wallpaperBackdrop,
                    edgeColor = wallpaperStyle.bottomEdgeFadeColor,
                    fromTop = false,
                ),
        )

        // 必须放在 .layerBackdrop(backdrop) 容器之外：内部按钮通过 drawBackdrop 采样 backdrop，同层嵌套会形成 RenderNode 递归环路导致 RenderThread 栈溢出崩溃
        NonInlineBoxSection {
            val jumpFabBottomOffsetDp by animateDpAsState(
                targetValue = if (multiSelectMode) 48.dp else 12.dp,
                label = "jumpFabMultiSelectBottomOffset",
            )
            ChatJumpFabOverlay(
                listState = listState,
                displayedMessagesState = displayedMessagesState,
                bottomOffset = bottomOffset,
                hasMoreNewer = windowState.hasMoreNewer,
                deferredIncomingCount = windowState.deferredIncomingCount,
                jumpNavigator = jumpNavigator,
                jumpStateVersionState = jumpStateVersionState,
                isSearchActive = isSearchActive,
                backdrop = backdrop,
                enabled = !showSearch,
                onTap = {
                    val origin = jumpNavigator.popOrigin()
                    jumpStateVersion++
                    if (origin == null || origin.wasAtBottom) {
                        jumpRequestSeq++
                        jumpNavigator.clearAll()
                        jumpStateVersion++
                        scrollToBottomReturningToLatest()
                    } else {
                        val targetId = origin.anchorMessageId
                        val targetMsg = targetId?.let { id ->
                            displayedMessagesState.value.firstOrNull { MessageIdMatcher.isEquivalent(it.id, id) }
                        }
                        if (targetMsg != null) {
                            jumpRequestSeq++
                            scrollToMessageById(targetMsg.id, animated = true)
                        } else if (!targetId.isNullOrBlank()) {
                            scope.launch {
                                loadAroundAndScheduleScroll(
                                    targetId = targetId,
                                    onFailure = { scrollToBottomReturningToLatest() },
                                )
                            }
                        } else {
                            jumpRequestSeq++
                            scrollToBottomReturningToLatest()
                        }
                    }
                },
                onLongPress = {
                    jumpRequestSeq++
                    jumpNavigator.clearAll()
                    jumpStateVersion++
                    scrollToBottomReturningToLatest()
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(bottomSystemInsets)
                    .graphicsLayer {
                        translationY = computeAllComposerPanelsListTranslationPx()
                        alpha = messageFocusController.unfocusedAlpha(0.32f)
                    }
                    .padding(end = 14.dp, bottom = settledBottomDockDp + jumpFabBottomOffsetDp),
            )

            if (multiSelectMode) {
                AndroidMultiSelectToHereOverlay(
                    roomId = room.roomId,
                    listState = if (isRemoteSearchMode) searchListState else listState,
                    reverseLayout = !isRemoteSearchMode,
                    displayedMessagesState = displayedMessagesState,
                    selectedMessageIds = selectedMessageIds,
                    bottomOffset = if (isRemoteSearchMode) 0 else bottomOffset,
                    bottomSystemInsets = bottomSystemInsets,
                    lineOffsetAboveBarDp = settledBottomDockDp + MultiSelectToHereLayoutMetrics.ANDROID_LINE_OFFSET_ABOVE_BAR_DP,
                    backdrop = backdrop,
                    isDarkTheme = LocalChatColors.current.isDark,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(bottomSystemInsets)
                        .graphicsLayer {
                            translationY = computeAllComposerPanelsListTranslationPx()
                            alpha = messageFocusController.unfocusedAlpha(0.32f)
                        }
                        .padding(
                            bottom = settledBottomDockDp + MultiSelectToHereLayoutMetrics.ANDROID_STRIP_GAP_ABOVE_BAR_DP,
                        ),
                )
            }

            if (showSearch && !searchListViewMode && searchMatches.isNotEmpty()) {
                val canStepOlder = currentSearchMatchIndex < searchMatches.lastIndex || store.remoteSearchHasMore
                val canStepNewer = currentSearchMatchIndex > 0
                SearchMatchNavButtons(
                    backdrop = backdrop,
                    canStepOlder = canStepOlder,
                    canStepNewer = canStepNewer,
                    isLoadingMore = store.isSearchingRemote,
                    onStepOlder = {
                        if (currentSearchMatchIndex < searchMatches.lastIndex) {
                            jumpToSearchMatch(
                                stepSearchMatchIndex(currentSearchMatchIndex, searchMatches.size, stepOlder = true),
                            )
                        } else if (store.remoteSearchHasMore && !store.isSearchingRemote) {
                            val (st, et) = selectedSearchTimeRange.computeBounds()
                            store.searchMessagesRemote(
                                roomId = room.roomId,
                                keyword = searchQuery,
                                senderId = searchSenderId,
                                startTime = st,
                                endTime = et,
                                loadMore = true,
                                silentEmptyToast = true,
                            )
                        }
                    },
                    onStepNewer = {
                        jumpToSearchMatch(
                            stepSearchMatchIndex(currentSearchMatchIndex, searchMatches.size, stepOlder = false),
                        )
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(bottomSystemInsets)
                        .graphicsLayer {
                            translationY = computeAllComposerPanelsListTranslationPx()
                        }
                        .padding(end = 14.dp, bottom = settledBottomDockDp + 14.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(bottomSystemInsets)
                .onSizeChanged { size ->
                    val measured = with(density) { size.height.toDp() }
                    if (measured > 0.dp && abs((measured - composerDockHeightDp).value) >= 1f) {
                        composerDockHeightDp = measured
                    }
                },
        ) {
        NonInlineColumnSection {
            if (multiSelectMode) {
                MultiSelectBottomBar(
                    selectedCount = selectedMessageIds.size,
                    backdrop = backdrop,
                    quoteEnabled = quoteEnabled,
                    allowMergedForward = !AiAssistantIds.isAiAssistantRoom(room.roomId),
                    onCopy = {
                        val textOptions = store.prefsState.chatTextDisplayOptions
                        val chosen = allMessages.filter { selectedMessageIds.containsKey(it.id) }
                        val combined = chosen.joinToString("\n") { m ->
                            val body = MessageTextPostProcessor.processPlainPreviewText(
                                MessageFormatter.toPlainPreviewText(
                                    m.content,
                                    m.code,
                                    isMarkdown = m.isMarkdown,
                                ),
                                textOptions,
                            ).trim().ifBlank { "[消息]" }
                            "${m.username}: $body"
                        }
                        if (combined.isNotBlank()) {
                            clipboard?.setPrimaryClip(ClipData.newPlainText("messages", combined))
                            Toast.makeText(context, "已复制 ${chosen.size} 条消息", Toast.LENGTH_SHORT).show()
                        }
                        multiSelectMode = false
                        selectedMessageIds.clear()
                    },
                    onForward = {
                        val chosen = allMessages.filter { selectedMessageIds.containsKey(it.id) }
                        if (chosen.isNotEmpty()) {
                            pendingMultiForward = chosen to false
                        }
                    },
                    onMergedForward = {
                        val chosen = allMessages.filter { selectedMessageIds.containsKey(it.id) }
                        if (chosen.isNotEmpty()) {
                            pendingMultiForward = chosen to true
                        }
                    },
                    onScreenshot = {
                        val chosen = allMessages.filter { selectedMessageIds.containsKey(it.id) }
                        if (chosen.isNotEmpty()) {
                            pendingScreenshotMessages = chosen
                        }
                    },
                    onQuote = {
                        val chosen = allMessages.filter {
                            selectedMessageIds.containsKey(it.id) &&
                                ChatQuoteFormatter.canQuoteMessage(it, antiRecallEnabled)
                        }
                        if (chosen.isNotEmpty()) {
                            pendingQuoteMessages = chosen
                        } else {
                            Toast.makeText(context, "所选消息暂不支持生成 Quote", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDelete = {
                        val chosen = allMessages.filter { selectedMessageIds.containsKey(it.id) }
                        if (chosen.isNotEmpty()) {
                            pendingDeleteMessages = chosen
                        }
                    },
                    onCancel = {
                        multiSelectMode = false
                        selectedMessageIds.clear()
                    },
                )
            } else if (showSearch) {
                val counterText = formatSearchMatchCounter(
                    currentIndex = currentSearchMatchIndex,
                    totalCount = searchMatches.size,
                    hasMore = store.remoteSearchHasMore,
                    isSearching = store.isSearchingRemote,
                    hasActiveFilter = hasAnySearchFilter,
                )
                ChatSearchBottomBar(
                    backdrop = backdrop,
                    isGroup = room.isGroup,
                    selectedTimeRange = selectedSearchTimeRange,
                    showTimeRangeBar = showSearchTimeFilter,
                    onToggleTimeRangeBar = { showSearchTimeFilter = !showSearchTimeFilter },
                    onSelectTimeRange = { range ->
                        selectedSearchTimeRange = range
                        showSearchTimeFilter = false
                        if (range == SearchTimeRange.ALL && searchQuery.isBlank() && searchSenderId == null) {
                            store.clearRemoteSearch()
                            searchListViewMode = false
                            currentSearchMatchIndex = 0
                            lastJumpedSearchMatchId = null
                        }
                    },
                    hasSenderFilter = searchSenderId != null,
                    onOpenSenderPicker = {
                        store.loadGroupMembersIfNeeded(room.roomId)
                        showSearchSenderPicker = true
                    },
                    isRemoteActive = store.remoteSearchResults != null,
                    isSearchingRemote = store.isSearchingRemote,
                    onTriggerRemoteSearch = {
                        if (hasAnySearchFilter) {
                            val (st, et) = selectedSearchTimeRange.computeBounds()
                            store.searchMessagesRemote(
                                roomId = room.roomId,
                                keyword = searchQuery,
                                senderId = searchSenderId,
                                startTime = st,
                                endTime = et,
                                loadMore = false,
                                silentEmptyToast = false,
                            )
                        } else {
                            Toast.makeText(context, "请输入关键词或选择筛选条件", Toast.LENGTH_SHORT).show()
                        }
                    },
                    counterText = counterText,
                    canToggleListMode = searchMatches.isNotEmpty(),
                    isListMode = searchListViewMode,
                    onToggleListMode = {
                        if (searchListViewMode) {
                            searchListViewMode = false
                            jumpToSearchMatch(currentSearchMatchIndex)
                        } else {
                            searchListViewMode = true
                        }
                    },
                    showQuickCloudAction = searchMatches.isEmpty() && hasAnySearchFilter && store.remoteSearchResults == null,
                    resetKey = room.roomId,
                )
            } else {
                val sendAnimColors = LocalChatColors.current
                val sendAnimSurface = MiuixTheme.colorScheme.surfaceContainer
                val sendAnimOnSurface = MiuixTheme.colorScheme.onSurface
                val sendAnimPrimary = MiuixTheme.colorScheme.primary
                val sendAnimOnPrimary = MiuixTheme.colorScheme.onPrimary
                val sendAnimOnVariant = MiuixTheme.colorScheme.onBackgroundVariant
                val dispatchTextSend: () -> Unit = {
                    val currentDraft = store.draftFor(room.roomId)
                    val activeMentions = filterActiveMentions(currentDraft, pendingMentionsState.value)
                    val trimmedDraft = currentDraft.trim()
                    val sendAnimTextOptions = store.prefsState.chatTextDisplayOptions
                    val replySnapshot = store.replyingTo?.takeIf { it.roomId == room.roomId }?.let { src ->
                        val info = ReplyPreviewFormatter.resolve(ReplyPreview.fromMessage(src))
                        val replyFromBg = if (backdrop != null) {
                            if (sendAnimColors.isDark) sendAnimSurface.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.76f)
                        } else {
                            sendAnimSurface
                        }
                        ReplyTransitionSnapshot(
                            senderName = info.username,
                            previewText = MessageTextPostProcessor.processPlainPreviewText(info.text, sendAnimTextOptions),
                            fromRect = Rect.Zero,
                            fromBgColor = replyFromBg,
                            fromAccentColor = sendAnimPrimary,
                            fromNameColor = sendAnimPrimary,
                            fromTextColor = sendAnimOnVariant,
                            toBgColor = sendAnimColors.onMyBubble.copy(alpha = 0.08f),
                            toAccentColor = sendAnimColors.replyBar,
                            toNameColor = sendAnimPrimary,
                            toTextColor = sendAnimColors.onMyBubble.copy(alpha = 0.82f),
                        )
                    }
                    val pendingId = store.sendMessageReturningPendingId(room.roomId, currentDraft, activeMentions)
                    if (pendingId != null) {
                        pendingMentions = emptyList()
                        if (!pendingId.startsWith("bridge_sent_") && pendingId != "divider") {
                            transitionController.enqueueTextTransition(
                                stableKey = pendingId,
                                rawInputText = trimmedDraft,
                                displayBody = MessageFormatter.formatOutgoingWithMentions(trimmedDraft, activeMentions),
                                timestamp = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                                    .format(java.util.Date()),
                                fromBubbleColor = sendAnimSurface,
                                toBubbleColor = sendAnimColors.myBubble,
                                fromTextColor = sendAnimOnSurface,
                                toTextColor = sendAnimColors.onMyBubble,
                                isLightTheme = !sendAnimColors.isDark,
                                fontSizeSp = chatFontSizeSp,
                                lineHeightSp = chatFontSizeSp * 1.4f,
                                sendButtonColor = sendAnimPrimary,
                                sendButtonIconTint = sendAnimOnPrimary,
                                reply = replySnapshot,
                                animatedEmojiEnabled = store.prefsState.animatedEmojiEnabled,
                            )
                        }
                    }
                }
                val dispatchComposerSend: () -> Unit = {
                    if (pendingComposerMedia.isNotEmpty()) {
                        if (
                            dispatchMediaAndCaptionSend(
                                items = pendingComposerMedia,
                                useOriginalImages = sendOriginalImages,
                                useOriginalVideos = sendOriginalVideos,
                                rawCaption = store.draftFor(room.roomId),
                            )
                        ) {
                            pendingComposerMedia = emptyList()
                            sendOriginalImages = false
                            sendOriginalVideos = false
                            showMediaPreviewDialog = false
                            initialPreviewEditorTab = null
                        }
                    } else {
                        dispatchTextSend()
                    }
                }
                ChatComposer(
                    store = store,
                    roomId = room.roomId,
                    isGroup = room.isGroup,
                    groupMembers = groupMembers,
                    backdrop = backdrop,
                    onDraftChange = { nextDraft ->
                        val currentDraft = store.draftFor(room.roomId)
                        when (
                            val result = handleComposerDraftChange(
                                previous = currentDraft,
                                next = nextDraft,
                                enterToSend = store.prefsState.enterToSend,
                                hasPendingAttachments = pendingComposerMedia.isNotEmpty(),
                            )
                        ) {
                            is ComposerDraftResult.Update -> store.updateDraft(room.roomId, result.text)
                            ComposerDraftResult.Send -> dispatchComposerSend()
                            ComposerDraftResult.Ignore -> Unit
                        }
                    },
                    chatFontSizeSp = chatFontSizeSp,
                    onAddPendingMention = { mention ->
                        val curMentions = pendingMentionsState.value
                        if (curMentions.none { it.isAll == mention.isAll && it.userId == mention.userId && it.text == mention.text }) {
                            pendingMentions = curMentions + mention
                        }
                    },
                    onCancelReply = { store.startReply(null) },
                    inputFocusRequester = composerFocusRequester,
                    voiceRecorder = voiceRecorder,
                    voicePlayer = voicePlayer,
                    transitionController = transitionController,
                    onSendVoiceRecord = {
                        scope.launch {
                            voiceRecorder.finishForSendSuspend()
                                .onSuccess { payload ->
                                    val voicePendingId = store.sendVoiceReturningPendingId(
                                        roomId = room.roomId,
                                        audioBytes = payload.wavBytes,
                                        mimeType = payload.mimeType,
                                        durationMs = payload.durationMs,
                                        waveform = payload.waveform,
                                    )
                                    if (voicePendingId != null) {
                                        val voiceDark = sendAnimColors.myBubble.luminance() < 0.45f
                                        transitionController.enqueueVoiceTransition(
                                            stableKey = voicePendingId,
                                            fromCircleColor = sendAnimPrimary,
                                            toCircleColor = if (voiceDark) Color.White else sendAnimPrimary,
                                            toBubbleColor = sendAnimColors.myBubble,
                                            toBubbleFgColor = sendAnimColors.onMyBubble,
                                            toIconTint = if (voiceDark) sendAnimColors.myBubble.copy(alpha = 1f) else Color.White,
                                            fromIconTint = sendAnimOnPrimary,
                                            durationText = VoiceWaveformCodec.formatVoiceDuration(payload.durationMs),
                                            timestamp = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                                                .format(java.util.Date()),
                                            waveform = payload.waveform,
                                            isLightTheme = !sendAnimColors.isDark,
                                        )
                                    }
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: "录音失败", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                    showAttachPanel = showAttachPanel,
                    onToggleAttachPanel = {
                        val opening = !showAttachPanel
                        showAttachPanel = opening
                        if (opening) {
                            pendingImeAfterStickerPanel = false
                            closeStickerPanel(immediately = false)
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    },
                    showStickerPanel = showStickerPanel,
                    premountStickerPanel = pendingOpenStickerPanel,
                    dismissStickerPanelImmediately = dismissStickerPanelImmediately,
                    stickerPanelActiveIndicator = showStickerPanel || pendingOpenStickerPanel,
                    dropletAnimationEnabled = dropletAnimationEnabled,
                    emojiDropletState = emojiDropletState,
                    stickerPanelSlideProgress = stickerPanelSlideProgress,
                    attachDisplacement = attachDisplacement,
                    replyDisplacement = replyDisplacement,
                    isStickerPanelInLayout = isStickerPanelInLayout,
                    isStickerPanelSettledOpen = isStickerPanelSettledOpen,
                    onToggleStickerPanel = {
                        val opening = !showStickerPanel && !pendingOpenStickerPanel
                        if (opening) {
                            showAttachPanel = false
                            pendingImeAfterStickerPanel = false
                            dismissStickerPanelImmediately = false
                            if (shouldDeferStickerPanelForIme(imeInsets.getBottom(density), navBarInsets.getBottom(density))) {
                                syncListWithStickerPanel = false
                                pendingOpenStickerPanel = true
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            } else {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                openStickerPanelNow(syncList = true)
                            }
                        } else {
                            val wasStickerOpen = showStickerPanel
                            closeStickerPanel(immediately = wasStickerOpen)
                            if (wasStickerOpen) {
                                pendingImeAfterStickerPanel = true
                            }
                            composerFocusRequester.requestFocus()
                            keyboardController?.show()
                        }
                    },
                    onCloseStickerPanel = { closeStickerPanel(immediately = false) },
                    onStickerPanelLayoutHeightChanged = { stickerPanelLayoutHeightDp = it },
                    onChromeHeightChanged = { measured ->
                        if (measured > 0.dp && abs((measured - composerChromeHeightDp).value) >= 0.5f) {
                            composerChromeHeightDp = measured
                        }
                    },
                    emojiPanelHeightDp = clampedEmojiPanelHeightDp,
                    minEmojiPanelHeightDp = MIN_EMOJI_PANEL_HEIGHT_DP,
                    maxEmojiPanelHeightDp = effectiveMaxEmojiPanelHeightDp,
                    onResizeEmojiPanelHeightDeltaDp = { deltaDp ->
                        val base = emojiPanelHeightDp.coerceIn(
                            MIN_EMOJI_PANEL_HEIGHT_DP,
                            effectiveMaxEmojiPanelHeightDp,
                        )
                        emojiPanelHeightDp = (base + deltaDp).coerceIn(
                            MIN_EMOJI_PANEL_HEIGHT_DP,
                            effectiveMaxEmojiPanelHeightDp,
                        )
                    },
                    onResizeEmojiPanelHeightFinished = {
                        store.setEmojiPanelHeightDp(emojiPanelHeightDp)
                    },
                    onInputFocused = {
                        val wasStickerOpen = showStickerPanel
                        closeStickerPanel(immediately = wasStickerOpen)
                        if (wasStickerOpen) {
                            pendingImeAfterStickerPanel = true
                        }
                        showAttachPanel = false
                    },
                    onRequestImportLocalImages = { targetPackId, newPackName ->
                        pendingStickerImportTarget = targetPackId to newPackName
                        localStickerImagesLauncher.launch(arrayOf("image/*"))
                    },
                    onRequestImportLocalZip = { targetPackId, newPackName ->
                        pendingStickerImportTarget = targetPackId to newPackName
                        localStickerZipLauncher.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/octet-stream",
                                "*/*",
                            ),
                        )
                    },
                    onRequestImportLocalFolder = { targetPackId, newPackName ->
                        pendingStickerImportTarget = targetPackId to newPackName
                        localStickerFolderLauncher.launch(null)
                    },
                    onSend = dispatchComposerSend,
                    onLongPressSend = {
                        val isVoiceMode = voiceRecorder.mode == VoiceRecordingMode.LOCKED ||
                            voiceRecorder.mode == VoiceRecordingMode.PAUSED_PREVIEW
                        val hasTextOrMedia = pendingComposerMedia.isNotEmpty() || store.draftFor(room.roomId).isNotBlank()
                        if (!isVoiceMode && !hasTextOrMedia) return@ChatComposer
                        if (!store.isBridgeConnected) {
                            Toast.makeText(context, "Bifröst 未连接，无法定时发送", Toast.LENGTH_SHORT).show()
                        } else if (!store.supportsBridgeScheduledMessages) {
                            Toast.makeText(context, "当前 Bifröst 服务端暂不支持定时发送，请更新 Bridge", Toast.LENGTH_SHORT).show()
                        } else {
                            scheduleDialogIsVoice = isVoiceMode
                            showScheduleSendDialog = true
                        }
                    },
                    pendingAttachments = pendingComposerMedia,
                    sendOriginalImages = sendOriginalImages,
                    sendOriginalVideos = sendOriginalVideos,
                    onToggleSendOriginalImages = { sendOriginalImages = !sendOriginalImages },
                    onToggleSendOriginalVideos = { sendOriginalVideos = !sendOriginalVideos },
                    onPreviewPendingAttachment = { idx ->
                        mediaPreviewInitialPage = idx.coerceIn(0, (pendingComposerMedia.size - 1).coerceAtLeast(0))
                        initialPreviewEditorTab = null
                        showMediaPreviewDialog = true
                    },
                    onRemovePendingAttachment = { idx ->
                        if (idx in pendingComposerMedia.indices) {
                            val next = pendingComposerMedia.filterIndexed { i, _ -> i != idx }
                            cleanupRemovedMediaItems(pendingComposerMedia, next)
                            pendingComposerMedia = next
                        }
                    },
                    onClearPendingAttachments = {
                        cleanupRemovedMediaItems(pendingComposerMedia, emptyList())
                        pendingComposerMedia = emptyList()
                        sendOriginalImages = false
                        sendOriginalVideos = false
                        showMediaPreviewDialog = false
                        initialPreviewEditorTab = null
                    },
                    onQuickInsert = { snippet ->
                        store.updateDraft(room.roomId, store.draftFor(room.roomId) + snippet)
                        showAttachPanel = false
                    },
                    onPickImage = {
                        showAttachPanel = false
                        closeStickerPanel(immediately = false)
                        if (store.isBridgeConnected) {
                            showInAppImagePicker = true
                        } else {
                            Toast.makeText(context, "Bifröst 未连接，无法发图", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onPickVideo = {
                        showAttachPanel = false
                        closeStickerPanel(immediately = false)
                        if (store.isBridgeConnected) {
                            showInAppVideoPicker = true
                        } else {
                            Toast.makeText(context, "Bifröst 未连接，无法发视频", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onTakePhoto = {
                        showAttachPanel = false
                        launchCamera()
                    },
                    onPasteImage = {
                        showAttachPanel = false
                        if (!store.isBridgeConnected) {
                            Toast.makeText(context, "Bifröst 未连接，无法粘贴发图", Toast.LENGTH_SHORT).show()
                        } else {
                            val clip = clipboard?.primaryClip
                            val uri = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).uri else null
                            val mime = uri?.let { context.contentResolver.getType(it) }.orEmpty()
                            if (uri != null && mime.startsWith("image/")) {
                                appendPendingComposerItems(
                                    listOf(buildPendingMediaPreviewItem(context, uri, isVideo = false)),
                                )
                            } else {
                                Toast.makeText(context, "剪贴板中没有图片", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onPickFile = {
                        showAttachPanel = false
                        if (store.isBridgeConnected) {
                            filePickerLauncher.launch(arrayOf("*/*"))
                        } else {
                            Toast.makeText(context, "Bifröst 未连接，无法发文件", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onEnterVoiceReady = {
                        showAttachPanel = false
                        pendingImeAfterStickerPanel = false
                        closeStickerPanel(immediately = false)
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (!store.isBridgeConnected) {
                            Toast.makeText(context, "Bifröst 未连接，无法发送语音", Toast.LENGTH_SHORT).show()
                        } else {
                            voicePlayer.stop()
                            voiceRecorder.enterReady()
                        }
                    },
                    onOpenAiSummary = {
                        showAttachPanel = false
                        pendingImeAfterStickerPanel = false
                        closeStickerPanel(immediately = false)
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        showAiSummaryDialog = true
                    },
                    onBeginVoiceCapture = { targetMode ->
                        if (!store.isBridgeConnected) {
                            Toast.makeText(context, "Bifröst 未连接，无法发送语音", Toast.LENGTH_SHORT).show()
                            false
                        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            false
                        } else {
                            voicePlayer.stop()
                            val res = voiceRecorder.start(
                                initialMode = targetMode,
                                returnToReadyOnFailure = true,
                            )
                            res.onFailure { err ->
                                Toast.makeText(context, err.message ?: "无法开启录音", Toast.LENGTH_SHORT).show()
                            }
                            res.isSuccess
                        }
                    },
                )
            }
        }
        }

        MessageEnterTransitionOverlay(
            controller = transitionController,
            fontFamily = im.yunluo7.hikaria.ui.theme.LocalAppFontFamily.current,
            targetTextContent = { body, color ->
                RichMessageText(displayBody = body, textColor = color)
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

        ChatContextMenusHost(
            store = store,
            roomId = room.roomId,
            isGroup = room.isGroup,
            groupMembers = groupMembers,
            groupMembersById = groupMembersById,
            menuAnchorState = menuAnchorState,
            avatarMenuAnchorState = avatarMenuAnchorState,
            reactionUsersAnchorState = reactionUsersAnchorState,
            backdrop = backdrop,
            menuHitBounds = menuHitBounds,
            focusedTextSelectionHost = focusedTextSelectionHost,
            focusController = messageFocusController,
            focusSafeTopDp = if (showTopBar) 56.dp else 0.dp,
            focusSafeBottomDp = composerChromeOnlyDp,
            clipboard = clipboard,
            scope = scope,
            onTriggerReply = { msg -> triggerReply(msg) },
            onRequestSaveToSticker = { targetMsg, targetFile ->
                pendingSaveToStickerTarget = targetMsg to targetFile
            },
            onRequestSaveToDownloads = { targetMsg, targetFile ->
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
            },
            onRequestForward = { msg -> forwardMessage = msg },
            onRequestQuote = if (quoteEnabled) { msg -> pendingQuoteMessages = listOf(msg) } else null,
            onEnterMultiSelect = { msg ->
                pendingImeAfterStickerPanel = false
                closeStickerPanel(immediately = true)
                showAttachPanel = false
                focusManager.clearFocus()
                keyboardController?.hide()
                multiSelectMode = true
                selectedMessageIds.clear()
                selectedMessageIds[msg.id] = true
            },
            onFilterBySender = { uid, name -> senderHistoryTarget = uid to name },
            onViewCardSource = { code -> viewingCardSource = code },
            onRequestDelete = { msg -> pendingDeleteMessages = listOf(msg) },
            onAddPendingMention = { mention ->
                val curMentions = pendingMentionsState.value
                if (curMentions.none { !it.isAll && it.userId == mention.userId }) {
                    pendingMentions = curMentions + mention
                }
            },
            onOpenUserProfile = { target -> userProfileTarget = target },
            onPokeSent = { lastPokeSentAtMs = System.currentTimeMillis() },
            onManageMember = { member -> managingMember = member },
            onCustomMuteMember = { member -> customMuteMember = member },
        )
        }
    }

    NonInlineSection {
        val quickSendFromPicker: (PendingMediaPreviewItem, Boolean) -> Unit = { item, useOriginal ->
            if (!store.isBridgeConnected) {
                Toast.makeText(context, "Bifröst 未连接，无法发送媒体", Toast.LENGTH_SHORT).show()
            } else {
                if (item.isVideo) {
                    store.sendVideoUris(
                        roomId = room.roomId,
                        uris = listOf(item.uri),
                        caption = "",
                        mentions = emptyList(),
                        sendOriginal = useOriginal,
                    )
                } else {
                    store.sendImageUris(
                        roomId = room.roomId,
                        uris = listOf(item.uri),
                        caption = "",
                        mentions = emptyList(),
                        cleanupFiles = listOf(item.activeUriCleanupFile()),
                        sendOriginal = useOriginal,
                    )
                }
                val filtered = pendingComposerMedia.filterNot { it.sourceUri == item.sourceUri }
                if (filtered.size != pendingComposerMedia.size) {
                    pendingComposerMedia = filtered
                }
            }
        }

        if (showScheduleSendDialog) {
            val draftPreview = remember(scheduleDialogIsVoice, pendingComposerMedia, room.roomId) {
                if (scheduleDialogIsVoice) {
                    "[语音消息]"
                } else {
                    val draft = store.draftFor(room.roomId).trim()
                    val imgCount = pendingComposerMedia.count { !it.isVideo }
                    val vidCount = pendingComposerMedia.count { it.isVideo }
                    val prefix = buildString {
                        if (imgCount > 0) append(if (imgCount > 1) "[${imgCount} 张图片]" else "[图片]")
                        if (vidCount > 0) {
                            if (isNotEmpty()) append(" ")
                            append(if (vidCount > 1) "[${vidCount} 个视频]" else "[视频]")
                        }
                    }
                    when {
                        prefix.isNotEmpty() && draft.isNotEmpty() -> "$prefix $draft"
                        prefix.isNotEmpty() -> prefix
                        else -> draft
                    }
                }
            }
            ScheduleSendTimeDialog(
                title = "定时发送",
                confirmLabel = "定时发送",
                previewText = draftPreview.ifBlank { null },
                onDismiss = { showScheduleSendDialog = false },
                onConfirm = { scheduledAtMs, _ ->
                    showScheduleSendDialog = false
                    if (scheduleDialogIsVoice) {
                        if (voicePlayer.isPreviewMode) voicePlayer.stop()
                        scope.launch {
                            voiceRecorder.finishForSendSuspend()
                                .onSuccess { payload ->
                                    store.scheduleAudioMessage(
                                        roomId = room.roomId,
                                        audioBytes = payload.wavBytes,
                                        mimeType = payload.mimeType,
                                        scheduledAt = scheduledAtMs,
                                    )
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: "录音失败", Toast.LENGTH_SHORT).show()
                                }
                        }
                    } else if (pendingComposerMedia.isNotEmpty()) {
                        val items = pendingComposerMedia
                        val useOrigImg = sendOriginalImages
                        val useOrigVid = sendOriginalVideos
                        val images = items.filter { !it.isVideo }
                        val videos = items.filter { it.isVideo }
                        val unusedSources = images.mapNotNull { it.unusedSourceCleanupFile() }
                        if (unusedSources.isNotEmpty()) {
                            scope.launch(Dispatchers.IO) {
                                unusedSources.forEach { runCatching { it.delete() } }
                            }
                        }
                        val cleanCaption = store.draftFor(room.roomId).trim()
                        val activeMentions = filterActiveMentions(cleanCaption, pendingMentionsState.value)
                        pendingComposerMedia = emptyList()
                        sendOriginalImages = false
                        sendOriginalVideos = false
                        showMediaPreviewDialog = false
                        initialPreviewEditorTab = null
                        if (cleanCaption.isNotEmpty()) {
                            pendingMentions = emptyList()
                        }
                        var remainingCaption = cleanCaption
                        if (images.isNotEmpty()) {
                            store.scheduleImageUris(
                                roomId = room.roomId,
                                uris = images.map { it.uri },
                                scheduledAt = scheduledAtMs,
                                caption = remainingCaption,
                                mentions = activeMentions,
                                cleanupFiles = images.map { it.activeUriCleanupFile() },
                                sendOriginal = useOrigImg,
                            )
                            remainingCaption = ""
                        }
                        if (videos.isNotEmpty()) {
                            store.scheduleVideoUris(
                                roomId = room.roomId,
                                uris = videos.map { it.uri },
                                scheduledAt = scheduledAtMs + images.size * 500L,
                                caption = remainingCaption,
                                mentions = if (remainingCaption.isNotEmpty()) activeMentions else emptyList(),
                                sendOriginal = useOrigVid,
                            )
                        }
                    } else {
                        val currentDraft = store.draftFor(room.roomId)
                        val activeMentions = filterActiveMentions(currentDraft, pendingMentionsState.value)
                        store.scheduleTextMessage(
                            roomId = room.roomId,
                            rawContent = currentDraft,
                            scheduledAt = scheduledAtMs,
                            mentions = activeMentions,
                        ) { res ->
                            if (res.isSuccess) {
                                pendingMentions = emptyList()
                            }
                        }
                    }
                },
            )
        }

        editingScheduledMessage?.let { editing ->
            val canEditText = isScheduledItemTextEditable(editing)
            ScheduleSendTimeDialog(
                title = "修改定时消息",
                confirmLabel = "保存修改",
                previewText = if (!canEditText) ScheduledMessageFormatter.formatPreviewText(editing) else null,
                initialScheduledAtMs = editing.scheduledAt,
                editableContent = if (canEditText) editing.content else null,
                allowEmptyContent = editing.mediaSummary != null,
                onDismiss = { editingScheduledMessage = null },
                onConfirm = { newScheduledAtMs, editedText ->
                    editingScheduledMessage = null
                    store.updateScheduledMessage(
                        id = editing.id,
                        scheduledAt = newScheduledAtMs,
                        content = if (canEditText) editedText else null,
                    )
                },
            )
        }

        if (showInAppImagePicker) {
            InAppImagePickerSheet(
                mediaType = PickerMediaType.ALL,
                initialSelectedItems = pendingComposerMedia,
                initialSendOriginalImages = sendOriginalImages,
                initialSendOriginalVideos = sendOriginalVideos,
                onSendSelected = { items, origImg, origVid ->
                    if (
                        dispatchMediaAndCaptionSend(
                            items = items,
                            useOriginalImages = origImg,
                            useOriginalVideos = origVid,
                            rawCaption = store.draftFor(room.roomId),
                        )
                    ) {
                        showInAppImagePicker = false
                        cleanupRemovedMediaItems(pendingComposerMedia, items)
                        pendingComposerMedia = emptyList()
                        sendOriginalImages = false
                        sendOriginalVideos = false
                        showMediaPreviewDialog = false
                        initialPreviewEditorTab = null
                    }
                },
                onQuickSendItem = quickSendFromPicker,
                onMinimizeWithSelected = { items, origImg, origVid ->
                    showInAppImagePicker = false
                    cleanupRemovedMediaItems(pendingComposerMedia, items)
                    pendingComposerMedia = items
                    sendOriginalImages = origImg
                    sendOriginalVideos = origVid
                },
                onPreviewSelected = { items, origImg, origVid ->
                    showInAppImagePicker = false
                    cleanupRemovedMediaItems(pendingComposerMedia, items)
                    pendingComposerMedia = items
                    sendOriginalImages = origImg
                    sendOriginalVideos = origVid
                    mediaPreviewInitialPage = 0
                    initialPreviewEditorTab = null
                    showMediaPreviewDialog = true
                },
                onEditSelected = { items, origImg, origVid ->
                    showInAppImagePicker = false
                    cleanupRemovedMediaItems(pendingComposerMedia, items)
                    pendingComposerMedia = items
                    sendOriginalImages = origImg
                    sendOriginalVideos = origVid
                    mediaPreviewInitialPage = items.indexOfFirst { !it.isVideo }.coerceAtLeast(0)
                    initialPreviewEditorTab = PhotoEditorTab.CROP
                    showMediaPreviewDialog = true
                },
                onTakePhoto = { items, origImg, origVid ->
                    showInAppImagePicker = false
                    cleanupRemovedMediaItems(pendingComposerMedia, items)
                    pendingComposerMedia = items
                    sendOriginalImages = origImg
                    sendOriginalVideos = origVid
                    launchCamera()
                },
                onFallbackSystemPicker = {
                    showInAppImagePicker = false
                    imagePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                    )
                },
                onDismiss = { showInAppImagePicker = false },
            )
        }

        if (showInAppVideoPicker) {
            InAppImagePickerSheet(
                mediaType = PickerMediaType.VIDEOS,
                maxItems = OutgoingMediaPolicy.MAX_PREVIEW_IMAGES,
                initialSelectedItems = pendingComposerMedia,
                initialSendOriginalImages = sendOriginalImages,
                initialSendOriginalVideos = sendOriginalVideos,
                onSendSelected = { items, origImg, origVid ->
                    if (
                        dispatchMediaAndCaptionSend(
                            items = items,
                            useOriginalImages = origImg,
                            useOriginalVideos = origVid,
                            rawCaption = store.draftFor(room.roomId),
                        )
                    ) {
                        showInAppVideoPicker = false
                        cleanupRemovedMediaItems(pendingComposerMedia, items)
                        pendingComposerMedia = emptyList()
                        sendOriginalImages = false
                        sendOriginalVideos = false
                        showMediaPreviewDialog = false
                        initialPreviewEditorTab = null
                    }
                },
                onQuickSendItem = quickSendFromPicker,
                onMinimizeWithSelected = { items, origImg, origVid ->
                    showInAppVideoPicker = false
                    cleanupRemovedMediaItems(pendingComposerMedia, items)
                    pendingComposerMedia = items
                    sendOriginalImages = origImg
                    sendOriginalVideos = origVid
                },
                onPreviewSelected = { items, origImg, origVid ->
                    showInAppVideoPicker = false
                    cleanupRemovedMediaItems(pendingComposerMedia, items)
                    pendingComposerMedia = items
                    sendOriginalImages = origImg
                    sendOriginalVideos = origVid
                    mediaPreviewInitialPage = 0
                    initialPreviewEditorTab = null
                    showMediaPreviewDialog = true
                },
                onTakePhoto = null,
                onFallbackSystemPicker = {
                    showInAppVideoPicker = false
                    videoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                    )
                },
                onDismiss = { showInAppVideoPicker = false },
            )
        }

        if (showMediaPreviewDialog && pendingComposerMedia.isNotEmpty()) {
            MediaSendPreviewDialog(
                items = pendingComposerMedia,
                initialCaption = store.draftFor(room.roomId),
                initialPage = mediaPreviewInitialPage,
                sendOriginalImages = sendOriginalImages,
                sendOriginalVideos = sendOriginalVideos,
                initialEditorTab = initialPreviewEditorTab,
                onCaptionChange = { nextCaption ->
                    store.updateDraft(room.roomId, nextCaption)
                },
                onToggleSendOriginalImages = { sendOriginalImages = it },
                onToggleSendOriginalVideos = { sendOriginalVideos = it },
                onUpdateItemAt = { idx, updatedItem ->
                    if (idx in pendingComposerMedia.indices) {
                        val oldItem = pendingComposerMedia[idx]
                        val oldEdited = oldItem.editedFile
                        if (oldEdited != null && oldEdited != updatedItem.editedFile) {
                            scope.launch(Dispatchers.IO) {
                                runCatching { oldEdited.delete() }
                            }
                        }
                        pendingComposerMedia = pendingComposerMedia.mapIndexed { i, item ->
                            if (i == idx) updatedItem else item
                        }
                    }
                },
                onRemoveAt = { idx ->
                    if (idx in pendingComposerMedia.indices) {
                        val next = pendingComposerMedia.filterIndexed { i, _ -> i != idx }
                        cleanupRemovedMediaItems(pendingComposerMedia, next)
                        pendingComposerMedia = next
                        if (next.isEmpty()) {
                            showMediaPreviewDialog = false
                            sendOriginalImages = false
                            sendOriginalVideos = false
                            initialPreviewEditorTab = null
                        }
                    }
                },
                onAddMoreImages = {
                    showAppendImagePicker = true
                },
                onConfirmSend = { editedCaption ->
                    if (
                        dispatchMediaAndCaptionSend(
                            items = pendingComposerMedia,
                            useOriginalImages = sendOriginalImages,
                            useOriginalVideos = sendOriginalVideos,
                            rawCaption = editedCaption,
                        )
                    ) {
                        pendingComposerMedia = emptyList()
                        sendOriginalImages = false
                        sendOriginalVideos = false
                        showMediaPreviewDialog = false
                        initialPreviewEditorTab = null
                    }
                },
                onDismiss = {
                    showMediaPreviewDialog = false
                    initialPreviewEditorTab = null
                },
            )
        }

        if (showAppendImagePicker) {
            InAppImagePickerSheet(
                mediaType = PickerMediaType.ALL,
                maxItems = (OutgoingMediaPolicy.MAX_PREVIEW_IMAGES - pendingComposerMedia.size).coerceAtLeast(1),
                confirmButtonLabel = "添加",
                showPreviewAndEdit = false,
                enableSwipeUpSend = false,
                onSendSelected = { items, _, _ ->
                    showAppendImagePicker = false
                    appendPendingComposerItems(items)
                },
                onFallbackSystemPicker = {
                    showAppendImagePicker = false
                    appendImagePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                    )
                },
                onDismiss = { showAppendImagePicker = false },
            )
        }

        if (showSearchSenderPicker && room.isGroup) {
            CenteredDialog(
                show = true,
                title = "按群成员筛选",
                summary = "选择要检索的发言成员（支持备注 / 群名片 / 昵称 / QQ）",
                onDismissRequest = { showSearchSenderPicker = false },
                footer = {
                    TextButton(text = "关闭", colors = ButtonDefaults.textButtonColorsPrimary(), onClick = { showSearchSenderPicker = false })
                },
            ) {
                var senderPickerQuery by remember(room.roomId, showSearchSenderPicker) { mutableStateOf("") }
                val pickerFriendRemarks = store.friendRemarksByUserId
                val filteredPickerMembers = remember(groupMembers, senderPickerQuery, pickerFriendRemarks) {
                    GroupMentionPolicy.filterAndSortMembers(groupMembers, senderPickerQuery, pickerFriendRemarks)
                }
                TextField(
                    value = senderPickerQuery,
                    onValueChange = { senderPickerQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "搜索成员备注 / 群名片 / 昵称 / QQ",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(6.dp))
                val senderPickerState = rememberLazyListState()
                LazyColumn(
                    state = senderPickerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 320.dp)
                        .verticalScrollbar(senderPickerState, compact = true),
                ) {
                    if (senderPickerQuery.isBlank()) {
                        item(key = "all_members") {
                            BasicComponent(
                                title = "全部成员",
                                onClick = {
                                    searchSenderId = null
                                    showSearchSenderPicker = false
                                    if (searchQuery.isBlank() && selectedSearchTimeRange == SearchTimeRange.ALL) {
                                        store.clearRemoteSearch()
                                    } else if (store.remoteSearchResults != null) {
                                        val (st, et) = selectedSearchTimeRange.computeBounds()
                                        store.searchMessagesRemote(
                                            roomId = room.roomId,
                                            keyword = searchQuery,
                                            senderId = null,
                                            startTime = st,
                                            endTime = et,
                                            loadMore = false,
                                        )
                                    }
                                },
                            )
                            GroupDivider()
                        }
                    }
                    items(filteredPickerMembers, key = { it.userId }) { member ->
                        BasicComponent(
                            title = member.displayName,
                            summary = GroupMentionPolicy.formatMemberSubtitle(
                                member = member,
                                remark = pickerFriendRemarks[member.userId].orEmpty(),
                            ),
                            onClick = {
                                searchSenderId = member.userId
                                showSearchSenderPicker = false
                                val (st, et) = selectedSearchTimeRange.computeBounds()
                                store.searchMessagesRemote(
                                    roomId = room.roomId,
                                    keyword = searchQuery,
                                    senderId = member.userId,
                                    startTime = st,
                                    endTime = et,
                                    loadMore = false,
                                    silentEmptyToast = true,
                                )
                            },
                        )
                        GroupDivider()
                    }
                }
            }
        }

        pendingMultiForward?.let { (chosen, merged) ->
            val summaryMsg = chosen.first().copy(
                content = when {
                    merged -> "[合并转发] 共 ${chosen.size} 条聊天记录"
                    chosen.size == 1 -> chosen.first().content
                    else -> "[逐条转发] 共 ${chosen.size} 条消息"
                },
                files = if (merged || chosen.size > 1) emptyList() else chosen.first().files,
                code = if (merged || chosen.size > 1) null else chosen.first().code,
            )
            ForwardTargetDialog(
                message = summaryMsg,
                currentRoomId = room.roomId,
                rooms = store.rooms,
                contacts = store.contacts,
                title = if (merged) "合并转发给…" else "转发给…",
                confirmLabel = if (merged) "合并转发" else "转发",
                onConfirmTargets = { targets ->
                    val ok = when {
                        merged -> store.forwardMessagesMergedToRooms(chosen, room.roomId, targets)
                        chosen.size == 1 -> store.forwardMessageToRooms(chosen.first(), targets)
                        else -> store.forwardMessagesIndividuallyToRooms(chosen, targets)
                    }
                    if (ok) {
                        multiSelectMode = false
                        selectedMessageIds.clear()
                    }
                    pendingMultiForward = null
                },
                onDismiss = { pendingMultiForward = null },
            )
        }

        roomMediaWallMode?.let { mode ->
            RoomMediaGalleryDialog(
                roomId = room.roomId,
                store = store,
                initialMode = mode,
                roomName = room.roomName,
                fallbackMessages = allMessages,
                onPreviewMedia = { items, index, isSticker ->
                    if (isSticker) {
                        stickerViewerState = items to index
                    } else {
                        galleryState = items to index
                    }
                },
                onDismiss = { roomMediaWallMode = null },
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

        galleryState?.let { (rawItems, startIdx) ->
            val syncedItems = remember(rawItems, roomMessagesById) {
                rawItems.map { item ->
                    val freshFile = matchFreshGalleryFile(item, roomMessagesById[item.message.id])
                    item.copy(file = freshFile)
                }
            }
            FullScreenImageViewer(
                items = syncedItems,
                initialIndex = startIdx,
                savingImage = savingImage,
                onRefreshMessage = { targetMsg ->
                    store.renewMessage(room.roomId, targetMsg)
                    Toast.makeText(context, "正在刷新图片链接…", Toast.LENGTH_SHORT).show()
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
                onOpenPhotoWall = {
                    galleryState = null
                    roomMediaWallMode = RoomMediaWallMode.PHOTOS
                },
                onDismiss = { galleryState = null },
            )
        }

        stickerViewerState?.let { (rawItems, startIdx) ->
            val syncedItems = remember(rawItems, roomMessagesById) {
                rawItems.map { item ->
                    val freshFile = matchFreshGalleryFile(item, roomMessagesById[item.message.id])
                    item.copy(file = freshFile)
                }
            }
            FullScreenStickerViewer(
                items = syncedItems,
                initialIndex = startIdx,
                savingImage = savingImage,
                onRefreshMessage = { targetMsg ->
                    store.renewMessage(room.roomId, targetMsg)
                    Toast.makeText(context, "正在刷新表情链接…", Toast.LENGTH_SHORT).show()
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
                onOpenRecentStickers = {
                    stickerViewerState = null
                    roomMediaWallMode = RoomMediaWallMode.STICKERS
                },
                onDismiss = { stickerViewerState = null },
            )
        }

        activeForwardCard?.let { card ->
            ForwardMessagesDialog(
                initialCard = card,
                store = store,
                onDismiss = { activeForwardCard = null },
            )
        }

        pendingScreenshotMessages?.takeIf { it.isNotEmpty() }?.let { chosen ->
            ChatScreenshotDialog(
                messages = chosen,
                allMessagesById = roomMessagesById,
                room = room,
                groupMembersById = groupMembersById,
                store = store,
                onDismiss = { exported ->
                    pendingScreenshotMessages = null
                    if (exported) {
                        multiSelectMode = false
                        selectedMessageIds.clear()
                    }
                },
            )
        }

        if (showAiSummaryDialog) {
            AiMessageSummaryDialog(
                store = store,
                room = room,
                onJumpToMessage = { targetId ->
                    showAiSummaryDialog = false
                    val remoteActive = isRemoteSearchModeState.value
                    val curDisplayed = displayedMessagesState.value
                    val curAll = allMessagesState.value
                    val matchedDisplayed = if (remoteActive) null else curDisplayed.firstOrNull {
                        MessageIdMatcher.isEquivalent(it.id, targetId)
                    }
                    val matchedAll = if (remoteActive) curAll.firstOrNull {
                        MessageIdMatcher.isEquivalent(it.id, targetId)
                    } else {
                        null
                    }
                    if (matchedDisplayed != null) {
                        jumpRequestSeq++
                        val preOrigin = captureJumpOrigin()
                        jumpNavigator.pushOrigin(preOrigin)
                        jumpStateVersion++
                        scrollToMessageById(matchedDisplayed.id, animated = true)
                    } else if (matchedAll != null) {
                        jumpRequestSeq++
                        val preOrigin = captureJumpOrigin()
                        jumpNavigator.pushOrigin(preOrigin)
                        jumpStateVersion++
                        exitSearchMode()
                        pendingScrollAnimated = true
                        pendingScrollMessageId = matchedAll.id
                    } else {
                        val preOrigin = captureJumpOrigin()
                        scope.launch {
                            loadAroundAndScheduleScroll(
                                targetId = targetId,
                                beforeSchedule = {
                                    jumpNavigator.pushOrigin(preOrigin)
                                    jumpStateVersion++
                                    exitSearchMode()
                                },
                                onFailure = {
                                    Toast.makeText(context, "未在记录中找到原消息", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }
                },
                onOpenAiSettings = {
                    showAiSummaryDialog = false
                    onOpenAiSettings()
                },
                onDismiss = { showAiSummaryDialog = false },
            )
        }

        pendingQuoteMessages?.takeIf { it.isNotEmpty() }?.let { chosen ->
            ChatQuoteDialog(
                messages = chosen,
                allMessagesById = roomMessagesById,
                room = room,
                groupMembersById = groupMembersById,
                store = store,
                onDismiss = { exported ->
                    pendingQuoteMessages = null
                    if (exported) {
                        multiSelectMode = false
                        selectedMessageIds.clear()
                    }
                },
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
                        text = "复制源码",
                        onClick = {
                            clipboard?.setPrimaryClip(ClipData.newPlainText("card_source", prettySource))
                            Toast.makeText(context, "已复制卡片源码", Toast.LENGTH_SHORT).show()
                            viewingCardSource = null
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

        pendingExternalButtonUrl?.let { targetUrl ->
            CenteredDialog(
                show = true,
                title = "打开外部链接",
                summary = targetUrl,
                onDismissRequest = { pendingExternalButtonUrl = null },
                footer = {
                    TextButton(text = "取消", onClick = { pendingExternalButtonUrl = null })
                    TextButton(
                        text = "打开",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            val url = targetUrl
                            pendingExternalButtonUrl = null
                            openExternalUrl(context, url)
                        },
                    )
                },
            )
        }

        pendingDeleteMessages?.let { targets ->
            val count = targets.size
            CenteredDialog(
                show = true,
                title = "删除消息",
                summary = if (count == 1) {
                    "确定删除这条消息吗？删除后将从本地和服务端记录中彻底移除且无法恢复（不会撤回对方已收到的消息）。"
                } else {
                    "确定删除选中的 $count 条消息吗？删除后将从本地和服务端记录中彻底移除且无法恢复（不会撤回对方已收到的消息）。"
                },
                onDismissRequest = { pendingDeleteMessages = null },
                footer = {
                    TextButton(text = "取消", onClick = { pendingDeleteMessages = null })
                    TextButton(
                        text = "删除",
                        colors = ButtonDefaults.textButtonColors(
                            textColor = MiuixTheme.colorScheme.error,
                        ),
                        onClick = {
                            pendingDeleteMessages = null
                            multiSelectMode = false
                            selectedMessageIds.clear()
                            val targetRoomId = room.roomId
                            val ids = targets.map { it.id }.filter { it.isNotBlank() }.distinct()
                            val keys = targets.map { store.stableMessageKey(it) }.filter { it.isNotBlank() }.distinct()
                            val densityPx = density.density
                            scope.launch {
                                dissolveController.dissolveAndCommit(keys, densityPx) {
                                    store.removeMessages(targetRoomId, ids)
                                }
                            }
                        },
                    )
                },
            )
        }
    }

    NonInlineSection {
        if (showGroupVoiceEntrySheet && room.isGroup) {
            val otherCallName = if (
                voiceState != null &&
                voiceState.phase != VoiceCallPhase.IDLE &&
                voiceState.phase != VoiceCallPhase.ENDED &&
                !joinedThisGroupVoice
            ) {
                voiceState.peerName.ifBlank { if (voiceState.callKind == VoiceCallKind.GROUP) voiceState.groupCode.toString() else voiceState.peerUin.toString() }
            } else {
                null
            }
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
        if (showRoomInfo) {
            if (AiAssistantIds.isAiAssistantRoom(room.roomId)) {
                AndroidAiAssistantInfoDialog(
                    store = store,
                    onDismiss = { showRoomInfo = false },
                    onOpenAiSettings = {
                        showRoomInfo = false
                        onOpenAiSettings()
                    },
                )
            } else {
            val effectiveMemberCount = maxOf(room.memberCount, groupMembers.size)
            val customRoomWallpaper = store.prefsState.roomChatWallpapers[room.roomId]
            val wallpaperSummary = if (customRoomWallpaper != null) {
                "当前会话专属 · ${ChatWallpaperPresets.displayName(customRoomWallpaper)}"
            } else {
                "跟随全局 · ${ChatWallpaperPresets.displayName(store.prefsState.globalChatWallpaper)}"
            }
            val infoSelfUin = (store.sessionState as? BridgeSessionState.Connected)?.account?.uin
                ?: store.selfAccount?.uin
                ?: 0L
            val isOwnerInRoom = room.isGroup &&
                GroupManagementPolicy.resolveSelfRole(groupMembers, infoSelfUin) == GroupRoleRank.OWNER
            val isRoomFetchingCloudHistory by remember(store, room.roomId) {
                derivedStateOf { room.roomId in store.fetchingCloudHistoryRoomIds }
            }
            val isRoomStoppingCloudHistory by remember(store, room.roomId) {
                derivedStateOf { room.roomId in store.stoppingCloudHistoryRoomIds }
            }
            RoomInfoDialog(
                room = room,
                effectiveMemberCount = effectiveMemberCount,
                notificationMode = store.effectiveNotificationMode,
                wallpaperSummary = wallpaperSummary,
                isFetchingCloudHistory = isRoomFetchingCloudHistory,
                isStoppingCloudHistory = isRoomStoppingCloudHistory,
                isGroupOwner = isOwnerInRoom,
                onDismiss = { showRoomInfo = false },
                onOpenProfile = when {
                    room.isGroup && room.roomId < 0L -> {
                        {
                            showRoomInfo = false
                            showGroupProfileDialog = true
                        }
                    }
                    !room.isGroup && room.roomId > 0L -> {
                        {
                            showRoomInfo = false
                            userProfileTarget = UserProfileTarget(
                                userId = room.roomId,
                                nameHint = room.roomName,
                            )
                        }
                    }
                    else -> null
                },
                onTogglePin = { store.togglePinRoom(room.roomId) },
                onSelectNotifyMode = { mode -> store.setRoomNotifyMode(room.roomId, mode) },
                onSelectPriority = { priority -> store.setRoomPriority(room.roomId, priority) },
                onOpenWallpaper = {
                    showRoomInfo = false
                    onOpenRoomWallpaper(room.roomId)
                },
                onOpenMediaWall = {
                    showRoomInfo = false
                    roomMediaWallMode = RoomMediaWallMode.ALL
                },
                onFetchCloudHistory = {
                    showRoomInfo = false
                    store.fetchRoomCloudHistory(
                        roomId = room.roomId,
                        mode = CloudHistoryFetchMode.LATEST,
                    )
                },
                onStopCloudHistory = {
                    showRoomInfo = false
                    store.stopRoomCloudHistory(room.roomId)
                },
                onRemoveFromList = {
                    store.removeRoom(room.roomId)
                    showRoomInfo = false
                },
                onIgnoreRoom = {
                    showRoomInfo = false
                    showConfirmIgnoreRoom = true
                },
                onLeaveOrDismissGroup = {
                    showRoomInfo = false
                    showConfirmLeaveGroup = true
                },
                onOpenGroupMembers = {
                    store.loadGroupMembersIfNeeded(room.roomId)
                    showRoomInfo = false
                    showGroupMembersDialog = true
                },
                onInviteFriends = {
                    store.loadGroupMembersIfNeeded(room.roomId)
                    showRoomInfo = false
                    showInviteFriendsDialog = true
                },
                onOpenGroupManagement = {
                    store.loadGroupMembersIfNeeded(room.roomId)
                    showRoomInfo = false
                    showGroupManagementDialog = true
                },
                onOpenGroupAnnouncements = {
                    showRoomInfo = false
                    showGroupAnnouncementsDialog = true
                },
                onOpenGroupEssence = {
                    showRoomInfo = false
                    showGroupEssenceDialog = true
                },
                onOpenGroupAlbum = {
                    showRoomInfo = false
                    showGroupAlbumDialog = true
                },
                onOpenGroupHonor = {
                    showRoomInfo = false
                    showGroupHonorDialog = true
                },
                onOpenGroupActiveData = {
                    showRoomInfo = false
                    showGroupActiveDataDialog = true
                },
                onOpenGroupFiles = {
                    showRoomInfo = false
                    showGroupFilesDialog = true
                },
                onOpenGroupHomework = {
                    showRoomInfo = false
                    activeWebAppTarget = QqWebAppCatalog.groupHomework(abs(room.roomId))
                },
                onOpenGroupLuckyWord = {
                    showRoomInfo = false
                    activeWebAppTarget = QqWebAppCatalog.groupLuckyWord(abs(room.roomId))
                },
                onGroupSign = {
                    store.sendGroupSign(room.roomId)
                    showRoomInfo = false
                },
            )
            }
        }

        if (showGroupMembersDialog) {
            CenteredDialog(
                show = true,
                title = "群成员",
                summary = "点击成员可直接 @，点击「拍一拍」发送双击头像",
                onDismissRequest = { showGroupMembersDialog = false },
                footer = {
                    TextButton(
                        text = "邀请好友进群",
                        onClick = {
                            showGroupMembersDialog = false
                            showInviteFriendsDialog = true
                        },
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        text = "关闭",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = { showGroupMembersDialog = false },
                    )
                },
            ) {
                if (groupMembers.isEmpty()) {
                    Text(
                        text = "暂无成员数据，请确认已连接 Bifröst",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    var memberDialogQuery by remember(room.roomId, showGroupMembersDialog) { mutableStateOf("") }
                    val dialogFriendRemarks = store.friendRemarksByUserId
                    val filteredDialogMembers = remember(groupMembers, memberDialogQuery, dialogFriendRemarks) {
                        GroupMentionPolicy.filterAndSortMembers(groupMembers, memberDialogQuery, dialogFriendRemarks)
                    }
                    TextField(
                        value = memberDialogQuery,
                        onValueChange = { memberDialogQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = "搜索成员备注 / 群名片 / 昵称 / QQ",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (filteredDialogMembers.isEmpty()) {
                        Text(
                            text = "没有匹配的群成员",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    } else {
                        val memberDialogListState = rememberLazyListState()
                        LazyColumn(
                            state = memberDialogListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = 360.dp)
                                .verticalScrollbar(memberDialogListState, compact = true),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(filteredDialogMembers, key = { it.userId }) { member ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                        .clickable {
                                            val mentionText = "@${member.displayName}"
                                            store.updateDraft(room.roomId, "${store.draftFor(room.roomId)}$mentionText ")
                                            val mention = AtMention(userId = member.userId, text = mentionText)
                                            if (pendingMentions.none { !it.isAll && it.userId == member.userId }) {
                                                pendingMentions = pendingMentions + mention
                                            }
                                            showGroupMembersDialog = false
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ChatAvatar(
                                        id = member.userId,
                                        name = member.displayName,
                                        isGroup = false,
                                        size = 30.dp,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                showGroupMembersDialog = false
                                                userProfileTarget = UserProfileTarget(
                                                    userId = member.userId,
                                                    nameHint = member.displayName,
                                                    sourceGroupId = room.roomId,
                                                    roleHint = member.role,
                                                    titleHint = member.title,
                                                )
                                            },
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        val memberBadge = remember(member.role, member.title) {
                                            resolveSenderBadge(member.role, member.title)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (memberBadge != null) {
                                                SenderBadgePill(badge = memberBadge)
                                                Spacer(modifier = Modifier.width(5.dp))
                                            }
                                            Text(
                                                text = member.displayName,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MiuixTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                        }
                                        Text(
                                            text = GroupMentionPolicy.formatMemberSubtitle(
                                                member = member,
                                                remark = dialogFriendRemarks[member.userId].orEmpty(),
                                            ),
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    ComposerActionChip("拍一拍") {
                                        lastPokeSentAtMs = System.currentTimeMillis()
                                        store.sendGroupPoke(room.roomId, member.userId)
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    ComposerActionChip("发言") {
                                        showGroupMembersDialog = false
                                        senderHistoryTarget = member.userId to member.displayName
                                    }
                                    val selfUin = (store.sessionState as? BridgeSessionState.Connected)?.account?.uin
                                        ?: store.selfAccount?.uin
                                        ?: 0L
                                    val selfRole = GroupManagementPolicy.resolveSelfRole(groupMembers, selfUin)
                                    if (GroupManagementPolicy.canManageAnyMemberAction(
                                            selfRole = selfRole,
                                            selfUin = selfUin,
                                            targetUin = member.userId,
                                            targetRole = GroupRoleRank.from(member.role),
                                        )
                                    ) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        ComposerActionChip("管理") {
                                            managingMember = member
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

    NonInlineSection {
        if (showGroupProfileDialog && room.isGroup) {
            GroupProfileDialog(
                roomId = room.roomId,
                nameHint = room.roomName,
                store = store,
                isAlreadyInGroupChat = true,
                onDismiss = { showGroupProfileDialog = false },
                onOpenGroupChat = { showGroupProfileDialog = false },
                onOpenUserProfile = { tgt ->
                    showGroupProfileDialog = false
                    userProfileTarget = tgt
                },
                onOpenGroupMembers = {
                    store.loadGroupMembersIfNeeded(room.roomId)
                    showGroupProfileDialog = false
                    showGroupMembersDialog = true
                },
                onOpenGroupAnnouncements = {
                    showGroupProfileDialog = false
                    showGroupAnnouncementsDialog = true
                },
            )
        }

        if (showGroupManagementDialog && room.isGroup) {
            GroupManagementDialog(
                room = room,
                store = store,
                onOpenUserProfile = { tgt ->
                    showGroupManagementDialog = false
                    userProfileTarget = tgt
                },
                onDismiss = { showGroupManagementDialog = false },
            )
        }

        if (showInviteFriendsDialog && room.isGroup) {
            InviteFriendsToGroupDialog(
                roomId = room.roomId,
                groupName = room.roomName,
                store = store,
                onDismiss = { showInviteFriendsDialog = false },
            )
        }

        if (showGroupAnnouncementsDialog && room.isGroup) {
            GroupAnnouncementsDialog(
                roomId = room.roomId,
                groupName = room.roomName,
                store = store,
                onPreviewImage = { urls, idx ->
                    val now = System.currentTimeMillis()
                    val items = urls.mapIndexed { i, url ->
                        GalleryImageItem(
                            message = Message(
                                id = "announce-img-$now-$i",
                                roomId = room.roomId,
                                senderId = 0L,
                                username = room.roomName,
                                content = "",
                                timestamp = "",
                                time = now,
                            ),
                            file = MessageFile(
                                type = QqImageUrlPolicy.inferImageMimeFromUrl(url, fallback = "image/jpeg"),
                                url = url,
                            ),
                            autoLoadOriginal = true,
                        )
                    }
                    if (items.isNotEmpty()) {
                        galleryState = items to idx.coerceIn(0, items.lastIndex)
                    }
                },
                onDismiss = { showGroupAnnouncementsDialog = false },
            )
        }

        if (showGroupFilesDialog && room.isGroup) {
            GroupFilesDialog(
                roomId = room.roomId,
                groupName = room.roomName,
                store = store,
                onDismiss = { showGroupFilesDialog = false },
            )
        }

        if (showGroupEssenceDialog && room.isGroup) {
            GroupEssenceDialog(
                roomId = room.roomId,
                groupName = room.roomName,
                store = store,
                onPreviewImage = { urls, idx ->
                    val now = System.currentTimeMillis()
                    val items = urls.mapIndexed { i, url ->
                        GalleryImageItem(
                            message = Message(
                                id = "essence-img-$now-$i",
                                roomId = room.roomId,
                                senderId = 0L,
                                username = room.roomName,
                                content = "",
                                timestamp = "",
                                time = now,
                            ),
                            file = MessageFile(
                                type = QqImageUrlPolicy.inferImageMimeFromUrl(url, fallback = "image/jpeg"),
                                url = url,
                            ),
                            autoLoadOriginal = true,
                        )
                    }
                    if (items.isNotEmpty()) {
                        galleryState = items to idx.coerceIn(0, items.lastIndex)
                    }
                },
                onOpenUserProfile = { tgt ->
                    showGroupEssenceDialog = false
                    userProfileTarget = tgt
                },
                onOpenWebApp = { target -> activeWebAppTarget = target },
                onDismiss = { showGroupEssenceDialog = false },
            )
        }

        if (showGroupAlbumDialog && room.isGroup) {
            GroupAlbumDialog(
                roomId = room.roomId,
                groupName = room.roomName,
                store = store,
                onPreviewImage = { urls, idx ->
                    val now = System.currentTimeMillis()
                    val items = urls.mapIndexed { i, url ->
                        GalleryImageItem(
                            message = Message(
                                id = "album-img-$now-$i",
                                roomId = room.roomId,
                                senderId = 0L,
                                username = room.roomName,
                                content = "",
                                timestamp = "",
                                time = now,
                            ),
                            file = MessageFile(
                                type = QqImageUrlPolicy.inferImageMimeFromUrl(url, fallback = "image/jpeg"),
                                url = url,
                            ),
                            autoLoadOriginal = true,
                        )
                    }
                    if (items.isNotEmpty()) {
                        galleryState = items to idx.coerceIn(0, items.lastIndex)
                    }
                },
                onOpenWebApp = { target -> activeWebAppTarget = target },
                onDismiss = { showGroupAlbumDialog = false },
            )
        }

        if (showGroupHonorDialog && room.isGroup) {
            GroupHonorDialog(
                roomId = room.roomId,
                groupName = room.roomName,
                store = store,
                onOpenUserProfile = { tgt ->
                    showGroupHonorDialog = false
                    userProfileTarget = tgt
                },
                onOpenWebApp = { target -> activeWebAppTarget = target },
                onDismiss = { showGroupHonorDialog = false },
            )
        }

        if (showGroupActiveDataDialog && room.isGroup) {
            GroupActiveDataDialog(
                roomId = room.roomId,
                groupName = room.roomName,
                store = store,
                onOpenUserProfile = { tgt ->
                    showGroupActiveDataDialog = false
                    userProfileTarget = tgt
                },
                onOpenWebApp = { target -> activeWebAppTarget = target },
                onDismiss = { showGroupActiveDataDialog = false },
            )
        }

        activeWebAppTarget?.let { webApp ->
            QqWebAppDialog(
                target = webApp,
                store = store,
                onDismiss = { activeWebAppTarget = null },
            )
        }

        if (showDateCalendar) {
            ChatDateCalendarDialog(
                roomId = room.roomId,
                roomName = room.roomName,
                initialFocusedEpochDay = calendarInitialEpochDay,
                store = store,
                onJumpToMessage = { targetId, _ ->
                    val preOrigin = captureJumpOrigin()
                    val exists = allMessagesState.value.any { MessageIdMatcher.isEquivalent(it.id, targetId) }
                    if (exists) {
                        jumpRequestSeq++
                        jumpNavigator.pushOrigin(preOrigin)
                        jumpStateVersion++
                        exitSearchMode()
                        pendingScrollAnimated = true
                        pendingScrollMessageId = targetId
                        floatingDateJumpPulseSeq++
                    } else {
                        scope.launch {
                            loadAroundAndScheduleScroll(
                                targetId = targetId,
                                beforeSchedule = {
                                    jumpNavigator.pushOrigin(preOrigin)
                                    jumpStateVersion++
                                    exitSearchMode()
                                    floatingDateJumpPulseSeq++
                                },
                                onFailure = {
                                    Toast.makeText(context, "未能定位该日期的消息记录", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }
                },
                onDismiss = { showDateCalendar = false },
            )
        }

        LaunchedEffect(senderHistoryTarget != null) {
            if (senderHistoryTarget != null) {
                skipNextSenderHistoryExitAnim = false
                dismissInputPanels()
                delay(280L)
                isSenderHistorySettled = true
            } else {
                isSenderHistorySettled = false
            }
        }

        AnimatedVisibility(
            visible = senderHistoryTarget != null,
            enter = slideInHorizontally(animationSpec = tween(260, easing = ChatRevealEasing)) { it },
            exit = if (skipNextSenderHistoryExitAnim) {
                ExitTransition.None
            } else {
                slideOutHorizontally(animationSpec = tween(210, easing = CubicBezierEasing(0.2f, 0f, 0.6f, 1f))) { (it * 1.04f).toInt() }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            DisposableEffect(Unit) {
                onDispose {
                    senderHistorySwipeState.reset()
                }
            }
            val activeTarget = senderHistoryTarget ?: cachedSenderHistoryTarget
            if (activeTarget != null) {
                val (targetUid, targetName) = activeTarget
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .swipeBackGesture(
                            state = senderHistorySwipeState,
                            enabled = { senderHistoryTarget != null },
                            onBeginSlide = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            },
                            onDismissComplete = {
                                skipNextSenderHistoryExitAnim = true
                                senderHistoryTarget = null
                            },
                        )
                        .drawBehind {
                            drawSwipeBackEdgeShadow(senderHistorySwipeState.progress)
                        }
                        .graphicsLayer {
                            val swipeP = senderHistorySwipeState.progress.coerceIn(0f, 1f)
                            if (swipeP > 0.001f) {
                                translationX = size.width * swipeP
                            }
                        },
                ) {
                    SenderMessagesSubScreen(
                        room = room,
                        senderId = targetUid,
                        senderName = targetName,
                        store = store,
                        insets = insets,
                        effectiveWallpaper = effectiveWallpaper,
                        roomMessagesById = roomMessagesById,
                        groupMembersById = groupMembersById,
                        onLocateMessage = { targetId ->
                            val preOrigin = captureJumpOrigin()
                            val exists = allMessagesState.value.any { MessageIdMatcher.isEquivalent(it.id, targetId) }
                            if (exists) {
                                jumpRequestSeq++
                                jumpNavigator.pushOrigin(preOrigin)
                                jumpStateVersion++
                                exitSearchMode()
                                pendingScrollAnimated = true
                                pendingScrollMessageId = targetId
                            } else {
                                scope.launch {
                                    loadAroundAndScheduleScroll(
                                        targetId = targetId,
                                        beforeSchedule = {
                                            jumpNavigator.pushOrigin(preOrigin)
                                            jumpStateVersion++
                                            exitSearchMode()
                                        },
                                        onFailure = {
                                            Toast.makeText(context, "未能定位该消息上下文", Toast.LENGTH_SHORT).show()
                                        },
                                    )
                                }
                            }
                        },
                        onDismiss = { senderHistoryTarget = null },
                    )
                }
            }
        }

        activeVideo?.let { (videoMsg, videoFile, videoUrl) ->
            val freshMsg = roomMessagesById[videoMsg.id]
            val effectiveFile = matchFreshGalleryFile(GalleryImageItem(videoMsg, videoFile), freshMsg)
            val effectiveUrl = effectiveFile.url.takeIf { it.isNotBlank() } ?: videoUrl
            val effectiveMsg = freshMsg ?: videoMsg
            VideoPlayerDialog(
                title = effectiveFile.name ?: "视频",
                videoUrl = effectiveUrl,
                roomId = room.roomId,
                messageId = effectiveMsg.id,
                file = effectiveFile,
                mediaCache = store.mediaCache,
                onRefreshUrl = { store.renewMessage(room.roomId, effectiveMsg) },
                onResolveFreshUrl = { failedUrl ->
                    store.refreshRemoteMediaUrl(
                        roomId = room.roomId,
                        messageId = effectiveMsg.id,
                        file = effectiveFile,
                        previousUrl = failedUrl,
                        persistToMessage = false,
                    )
                },
                onForward = { forwardMessage = buildVideoForwardMessage(effectiveMsg, effectiveFile, effectiveUrl) },
                onDismiss = { activeVideo = null },
            )
        }

        if (showConfirmIgnoreRoom) {
            CenteredDialog(
                show = true,
                title = "忽略该会话？",
                summary = "「${room.roomName}」将加入忽略名单，后续可在设置中恢复。",
                onDismissRequest = { showConfirmIgnoreRoom = false },
                footer = {
                    TextButton(text = "取消", onClick = { showConfirmIgnoreRoom = false })
                    TextButton(
                        text = "确定忽略",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            store.ignoreRoom(room.roomId)
                            showConfirmIgnoreRoom = false
                        },
                    )
                },
            )
        }

        if (showConfirmLeaveGroup) {
            val leaveSelfUin = (store.sessionState as? BridgeSessionState.Connected)?.account?.uin
                ?: store.selfAccount?.uin
                ?: 0L
            val isOwner = GroupManagementPolicy.resolveSelfRole(groupMembers, leaveSelfUin) == GroupRoleRank.OWNER
            CenteredDialog(
                show = true,
                title = if (isOwner) "解散群聊？" else "退出群聊？",
                summary = if (isOwner) {
                    "确定解散「${room.roomName}」（群号 ${abs(room.roomId)}）吗？此操作不可撤销。"
                } else {
                    "确定退出「${room.roomName}」（群号 ${abs(room.roomId)}）吗？此操作不可撤销。"
                },
                onDismissRequest = { showConfirmLeaveGroup = false },
                footer = {
                    TextButton(text = "取消", onClick = { showConfirmLeaveGroup = false })
                    TextButton(
                        text = if (isOwner) "确定解散" else "确定退群",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            showConfirmLeaveGroup = false
                            scope.launch {
                                store.leaveOrDismissGroup(room.roomId, isDismiss = isOwner)
                                    .onFailure { Toast.makeText(context, it.message ?: "操作失败", Toast.LENGTH_SHORT).show() }
                            }
                        },
                    )
                },
            )
        }

        managingMember?.let { member ->
            GroupMemberManageDialog(
                roomId = room.roomId,
                groupName = room.roomName,
                member = member,
                store = store,
                onDismiss = { managingMember = null },
            )
        }

        customMuteMember?.let { member ->
            GroupMemberCustomMuteDialog(
                roomId = room.roomId,
                groupName = room.roomName,
                member = member,
                store = store,
                onDismiss = { customMuteMember = null },
            )
        }

        userProfileTarget?.takeUnless { AiAssistantIds.isAiAssistantRoom(it.userId) }?.let { target ->
            val selfUin = (store.sessionState as? BridgeSessionState.Connected)?.account?.uin
                ?: store.selfAccount?.uin
                ?: 0L
            UserProfileDialog(
                target = target,
                store = store,
                isAlreadyInPrivateChat = !room.isGroup && room.roomId == target.userId,
                onDismiss = { userProfileTarget = null },
                onStartPrivateChat = { uid, displayName ->
                    userProfileTarget = null
                    if (room.roomId != uid) {
                        store.openPrivateChat(uid, displayName)
                    }
                },
                onMentionInGroup = if (room.isGroup && target.userId > 0L) {
                    { uid, displayName ->
                        val mentionText = "@${displayName.ifBlank { uid.toString() }}"
                        store.updateDraft(room.roomId, "${store.draftFor(room.roomId)}$mentionText ")
                        val mention = AtMention(userId = uid, text = mentionText)
                        if (pendingMentions.none { !it.isAll && it.userId == uid }) {
                            pendingMentions = pendingMentions + mention
                        }
                        userProfileTarget = null
                    }
                } else {
                    null
                },
                onViewGroupMessages = if (room.isGroup) {
                    { uid, displayName ->
                        userProfileTarget = null
                        senderHistoryTarget = uid to displayName
                    }
                } else {
                    null
                },
                onManageMember = if (room.isGroup && target.userId > 0L) {
                    val selfRole = GroupManagementPolicy.resolveSelfRole(groupMembers, selfUin)
                    val targetMember = groupMembers.firstOrNull { it.userId == target.userId }
                        ?: GroupMember(
                            userId = target.userId,
                            nickname = target.nameHint.ifBlank { target.userId.toString() },
                            role = target.roleHint ?: "member",
                            title = target.titleHint,
                        )
                    val targetRole = GroupRoleRank.from(targetMember.role)
                    if (GroupManagementPolicy.canManageAnyMemberAction(selfRole, selfUin, target.userId, targetRole)) {
                        { _, _ ->
                            userProfileTarget = null
                            managingMember = targetMember
                        }
                    } else null
                } else {
                    null
                },
                onOpenWebApp = { webApp ->
                    userProfileTarget = null
                    activeWebAppTarget = webApp
                },
            )
        }
    }
}

@Stable
private class ChatRowCallbacks(
    val isListScrolling: () -> Boolean,
    val isMenuOpen: () -> Boolean = { false },
    val isFileCached: (Message, MessageFile) -> Boolean,
    val fileDownloadProgressFor: (String) -> Float?,
    val videoStageProgressFor: (String) -> Pair<String, Float>? = { null },
    val fileUploadProgressFor: (String) -> Float? = { null },
    val onResolveFileUrl: (Message, MessageFile, (String) -> Unit) -> Unit = { _, _, _ -> },
    val onSwipeReply: (Message) -> Unit,
    val onToggleSelect: (Message) -> Unit,
    val onToggleVoice: (Message, MessageFile) -> Unit,
    val onSeekVoice: (Message, MessageFile, Float) -> Unit,
    val onPrefetchVoice: (Message, MessageFile) -> Unit,
    val onPreviewImage: (Message, MessageFile, Boolean) -> Unit,
    val onOpenFile: (Message, MessageFile) -> Unit,
    val onOpenForward: (ForwardCardInfo) -> Unit,
    val onOpenCardUrl: (String) -> Unit,
    val onViewCardSource: (Message) -> Unit,
    val onButtonClick: (Message, MessageButton) -> Unit,
    val onMarkdownLinkClick: (Message, String) -> Unit,
    val onAutoRenewImage: (Message) -> Unit,
    val onAutoRenewReplyImage: (Message) -> Unit,
    val onPokeSender: (Long) -> Unit,
    val onOpenUserProfile: (UserProfileTarget) -> Unit,
    val onMentionSender: (Long, String) -> Unit,
    val onAvatarLongClick: (AvatarMenuAnchor) -> Unit = {},
    val onReactionLongClick: (ReactionUsersMenuAnchor) -> Unit = {},
    val onJumpToReply: (Message, String) -> Unit,
    val onLocateInContext: (Message) -> Unit,
    val onToggleReaction: (Message, MessageReaction) -> Unit,
    val onRetryPending: (Message) -> Unit,
    val onRepeatMessage: (Message) -> Unit = {},
    val onReEditRecalled: (Message) -> Unit = {},
    val onLongClick: (Message, Rect, Offset) -> Unit,
)

private class LayoutCoordsHolder(var coords: LayoutCoordinates? = null)

internal fun shouldRenderAsRecalledBubble(message: Message, antiRecallEnabled: Boolean): Boolean =
    RecallInfoFormatter.isRecalledContentVisible(message, antiRecallEnabled)

internal fun classifyMessageRowContentType(
    message: Message,
    antiRecallEnabled: Boolean,
    showRawMarkdown: Boolean = false,
): String {
    if (message.system || (message.deleted && !shouldRenderAsRecalledBubble(message, antiRecallEnabled))) {
        return "system"
    }
    if (!showRawMarkdown && MessageMarkdownParser.canRenderMessageAsMarkdown(message, antiRecallEnabled)) {
        return "markdown"
    }
    if (message.files.isEmpty()) {
        return if (message.replyTo != null) "reply_text" else "text"
    }
    if (message.files.all { it.isAudio }) return "voice"
    if (message.files.all { it.isVideo }) return "video"
    if (message.files.all { it.isImage }) {
        return when {
            message.files.any { MessageVisualClassifier.isDeclaredSticker(it) } -> "sticker"
            message.files.size > 1 -> "album"
            else -> "photo"
        }
    }
    return "file"
}

@Stable
private class BoundMessageRowHandlers(
    var message: Message,
    private val callbacks: ChatRowCallbacks,
) {
    val onSwipeReply: () -> Unit = { callbacks.onSwipeReply(message) }
    val onToggleSelect: () -> Unit = { callbacks.onToggleSelect(message) }
    val onResolveFileUrl: (MessageFile, (String) -> Unit) -> Unit = { file, onResolved ->
        callbacks.onResolveFileUrl(message, file, onResolved)
    }
    val isFileCached: (MessageFile) -> Boolean = { file -> callbacks.isFileCached(message, file) }
    val onToggleVoice: (MessageFile) -> Unit = { voiceFile -> callbacks.onToggleVoice(message, voiceFile) }
    val onSeekVoice: (MessageFile, Float) -> Unit = { voiceFile, frac ->
        callbacks.onSeekVoice(message, voiceFile, frac)
    }
    val onPrefetchVoice: (MessageFile) -> Unit = { voiceFile -> callbacks.onPrefetchVoice(message, voiceFile) }
    val onPreviewImage: (MessageFile, Boolean) -> Unit = { file, isSticker ->
        callbacks.onPreviewImage(message, file, isSticker)
    }
    val onOpenFile: (MessageFile) -> Unit = { file -> callbacks.onOpenFile(message, file) }
    val onViewCardSource: () -> Unit = { callbacks.onViewCardSource(message) }
    val onButtonClick: (MessageButton) -> Unit = { btn -> callbacks.onButtonClick(message, btn) }
    val onMarkdownLinkClick: (String) -> Unit = { url -> callbacks.onMarkdownLinkClick(message, url) }
    val onAutoRenewImage: () -> Unit = { callbacks.onAutoRenewImage(message) }
    val onAutoRenewReplyImage: () -> Unit = { callbacks.onAutoRenewReplyImage(message) }
    val onJumpToReply: (String) -> Unit = { replyId -> callbacks.onJumpToReply(message, replyId) }
    val onLocateInContext: () -> Unit = { callbacks.onLocateInContext(message) }
    val onToggleReaction: (MessageReaction) -> Unit = { reaction -> callbacks.onToggleReaction(message, reaction) }
    val onRetryPending: () -> Unit = { callbacks.onRetryPending(message) }
    val onRepeatMessage: () -> Unit = { callbacks.onRepeatMessage(message) }
    val onReEditRecalled: () -> Unit = { callbacks.onReEditRecalled(message) }
    val onLongClick: (Rect, Offset) -> Unit = { bounds, press -> callbacks.onLongClick(message, bounds, press) }
}

private val MessagePlacementAnimSpec = tween<IntOffset>(
    durationMillis = MessageSendTransitionSpec.LIST_PUSH_DURATION_MS,
    easing = MessageSendTransitionSpec.DefaultInterpolator,
)

private val ChatBadgePillShape = RoundedCornerShape(5.dp)
private val ReEditChipShape = RoundedCornerShape(4.dp)
private val ComposerFloatingWindowShape = RoundedCornerShape(22.dp)
private val ComposerPillShape = RoundedCornerShape(24.dp)
private val ComposerMediaChipShape = RoundedCornerShape(10.dp)
private val ComposerVoicePreviewPillShape = RoundedCornerShape(17.dp)
private val ANDROID_COMPOSER_OVERLAY_SHADOW_BLEED = 16.dp
private const val COMPOSER_EXPANSION_TRIGGER_LINES = 3

@Composable
private fun ChatCompactTopBarHost(
    roomId: Long,
    roomName: String,
    isGroup: Boolean,
    online: Boolean?,
    effectiveMemberCount: Int,
    showBack: Boolean,
    onBack: () -> Unit,
    insets: WindowInsets,
    backdrop: LayerBackdrop?,
    wallpaperBackdrop: LayerBackdrop?,
    topEdgeFadeColor: Color,
    onTitleClick: () -> Unit,
    onSearchClick: () -> Unit,
    onInfoClick: () -> Unit,
    subtitleOverride: String? = null,
    showVoiceCallButton: Boolean = false,
    onVoiceCallClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    CompactChatTopBar(
        insets = insets,
        backdrop = backdrop,
        edgeFadeBackdrop = wallpaperBackdrop,
        edgeFadeColor = topEdgeFadeColor,
        onTitleClick = onTitleClick,
        navigationIcon = if (showBack) {
            { BackButton(onClick = onBack, backdrop = backdrop) }
        } else null,
        actions = {
            if (showVoiceCallButton) {
                IconButton(
                    onClick = onVoiceCallClick,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = VoiceCallIcons.Phone,
                        contentDescription = "语音通话",
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = MiuixIcons.Search,
                    contentDescription = "搜索消息",
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onInfoClick,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = MiuixIcons.Info,
                    contentDescription = "会话详情",
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        modifier = modifier,
    ) {
        ChatAvatar(
            id = roomId,
            name = roomName,
            isGroup = isGroup,
            size = 36.dp,
            online = online,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = roomName,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle: String? = subtitleOverride ?: if (isGroup) {
                if (effectiveMemberCount > 0) "$effectiveMemberCount 位成员" else "群聊"
            } else {
                when (online) {
                    true -> "在线"
                    false -> "离线"
                    null -> null
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ChatCloudHistoryProgressOverlay(
    store: AppStore,
    roomId: Long,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    val activeCloudHistoryProgress by remember(store, roomId) {
        derivedStateOf { store.roomHistoryProgressByRoom[roomId] }
    }
    val isFetchingCloudHistory by remember(store, roomId) {
        derivedStateOf { roomId in store.fetchingCloudHistoryRoomIds }
    }
    val isStoppingCloudHistory by remember(store, roomId) {
        derivedStateOf { roomId in store.stoppingCloudHistoryRoomIds }
    }
    val progress = activeCloudHistoryProgress
    val showCloudHistoryPill = isFetchingCloudHistory || (progress?.active == true && progress.fetchedCount > 0)
    AnimatedVisibility(
        visible = showCloudHistoryPill,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier,
    ) {
        val progressText = if (progress != null && progress.pages > 0) {
            "正在拉取历史 · 新增 ${progress.fetchedCount} 条 (第 ${progress.pages} 页)"
        } else {
            "正在拉取云端历史…"
        }
        Row(
            modifier = Modifier
                .glassPillSurface(
                    shape = CircleShape,
                    backdrop = backdrop,
                )
                .clip(CircleShape)
                .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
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
                text = progressText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isStoppingCloudHistory) {
                        store.stopRoomCloudHistory(roomId)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "停止拉取历史",
                    tint = if (isStoppingCloudHistory) {
                        MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.45f)
                    } else {
                        MiuixTheme.colorScheme.onBackgroundVariant
                    },
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun ChatContextMenusHost(
    store: AppStore,
    roomId: Long,
    isGroup: Boolean,
    groupMembers: List<GroupMember>,
    groupMembersById: Map<Long, GroupMember>,
    menuAnchorState: androidx.compose.runtime.MutableState<MessageMenuAnchor?>,
    avatarMenuAnchorState: androidx.compose.runtime.MutableState<AvatarMenuAnchor?>,
    reactionUsersAnchorState: androidx.compose.runtime.MutableState<ReactionUsersMenuAnchor?>,
    backdrop: LayerBackdrop?,
    menuHitBounds: AndroidMessageMenuHitBounds? = null,
    focusedTextSelectionHost: FocusedMessageTextSelectionHost? = null,
    focusController: MessageFocusController? = null,
    focusSafeTopDp: Dp = 0.dp,
    focusSafeBottomDp: Dp = 0.dp,
    clipboard: ClipboardManager?,
    scope: kotlinx.coroutines.CoroutineScope,
    onTriggerReply: (Message) -> Unit,
    onRequestSaveToSticker: (Message, MessageFile) -> Unit,
    onRequestSaveToDownloads: (Message, MessageFile) -> Unit,
    onRequestForward: (Message) -> Unit,
    onRequestQuote: ((Message) -> Unit)? = null,
    onEnterMultiSelect: (Message) -> Unit,
    onFilterBySender: (Long, String) -> Unit,
    onViewCardSource: (String?) -> Unit,
    onRequestDelete: (Message) -> Unit,
    onAddPendingMention: (AtMention) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onPokeSent: () -> Unit,
    onManageMember: (GroupMember) -> Unit,
    onCustomMuteMember: (GroupMember) -> Unit,
) {
    val menuAnchor = menuAnchorState.value
    val avatarMenuAnchor = avatarMenuAnchorState.value
    val reactionUsersAnchor = reactionUsersAnchorState.value

    val context = LocalContext.current
    val chatSelfUin by remember(store) {
        derivedStateOf {
            (store.sessionState as? BridgeSessionState.Connected)?.account?.uin
                ?: store.selfAccount?.uin
                ?: 0L
        }
    }
    val chatSelfRole = remember(isGroup, groupMembers, chatSelfUin) {
        if (isGroup) GroupManagementPolicy.resolveSelfRole(groupMembers, chatSelfUin)
        else GroupRoleRank.MEMBER
    }
    val roomEssenceIndex by remember(store, roomId) {
        derivedStateOf { store.groupEssenceIndexByRoom[roomId] }
    }
    val recentReactionKeys by remember(store) {
        derivedStateOf { store.prefsState.recentReactionKeys }
    }
    val antiRecallEnabled by remember(store) {
        derivedStateOf { store.prefsState.antiRecallEnabled }
    }
    val markdownEnabled by remember(store) {
        derivedStateOf { store.prefsState.markdownEnabled }
    }
    val isAiAssistantRoom = AiAssistantIds.isAiAssistantRoom(roomId)
    LaunchedEffect(menuAnchor?.message?.id, roomId, chatSelfRole, isAiAssistantRoom) {
        val anchorMsg = menuAnchor?.message
        if (!isAiAssistantRoom && anchorMsg != null && GroupManagementPolicy.canManageEssence(isGroup, anchorMsg, chatSelfRole)) {
            store.ensureGroupEssenceIndexLoaded(roomId)
        }
    }
    MessageContextMenu(
        anchor = menuAnchor,
        isGroup = isGroup,
        antiRecallEnabled = antiRecallEnabled,
        markdownEnabled = markdownEnabled,
        canSetMessageReaction = !isAiAssistantRoom && store.canSetMessageReaction,
        isAiAssistantRoom = isAiAssistantRoom,
        recentReactionKeys = recentReactionKeys,
        selfRole = chatSelfRole,
        groupMembersById = groupMembersById,
        resolveEssenceState = { msg ->
            GroupManagementPolicy.resolveMessageEssenceState(roomId, msg, roomEssenceIndex)
        },
        onDismiss = {
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
        },
        onReact = { msg, choice ->
            store.toggleReaction(roomId, msg.id, choice)
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
        },
        onReply = { msg ->
            onTriggerReply(msg)
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
        },
        onRepeat = { msg ->
            store.repeatMessage(roomId, msg)
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
        },
        onRegenerateAiMessage = { msg ->
            store.regenerateAiAssistantReply(msg.id)
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
        },
        onStopAiGeneration = {
            store.stopAiAssistantGeneration()
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
        },
        onResendAiMessage = { msg ->
            val text = msg.content.trim()
            if (text.isNotEmpty()) {
                store.sendAiAssistantMessage(text)
            }
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
        },
        onCopy = { msg, copyText ->
            val plain = copyText.ifBlank { msg.content }
            clipboard?.setPrimaryClip(ClipData.newPlainText("message", plain))
            Toast.makeText(context, "已复制消息文本", Toast.LENGTH_SHORT).show()
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
        },
        onCopySelectedText = { selectedText ->
            if (selectedText.isNotEmpty()) {
                clipboard?.setPrimaryClip(ClipData.newPlainText("message_selection", selectedText))
                Toast.makeText(context, "已复制选中文本", Toast.LENGTH_SHORT).show()
            }
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
        },
        isShowingRawMarkdown = { msg ->
            store.isMessageShowingRawMarkdown(msg.roomId.takeIf { it != 0L } ?: roomId, msg.id)
        },
        onToggleRawMarkdown = { msg ->
            store.toggleMessageRawMarkdown(msg.roomId.takeIf { it != 0L } ?: roomId, msg.id)
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
        },
        onSaveImage = { targetMsg ->
            val targetFile = targetMsg.files.firstOrNull { it.isImage && it.url.isNotBlank() }
            menuAnchorState.value = null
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
            menuAnchorState.value = null
            targetMsg.files.firstOrNull { !it.isImage }?.let { targetFile ->
                onRequestSaveToDownloads(targetMsg, targetFile)
            }
        },
        onSaveToLocalStickers = { targetMsg ->
            menuAnchorState.value = null
            val targetFile = targetMsg.files.firstOrNull { it.isImage && it.url.isNotBlank() }
            if (targetFile != null) {
                onRequestSaveToSticker(targetMsg, targetFile)
            }
        },
        onForward = { msg ->
            onRequestForward(msg)
            menuAnchorState.value = null
        },
        onSummarizeForward = { card ->
            menuAnchorState.value = null
            focusController?.endFocus()
            store.openAiForwardSummaryDialog(
                card = card,
                sourceRoomId = roomId,
                autoStart = true,
            )
        },
        onQuote = onRequestQuote?.let { handler ->
            { msg ->
                handler(msg)
                focusedTextSelectionHost?.clearSelection()
                focusController?.endFocus()
                menuAnchorState.value = null
            }
        },
        onMultiSelect = { msg ->
            onEnterMultiSelect(msg)
            menuAnchorState.value = null
        },
        onFilterBySender = { msg ->
            onFilterBySender(msg.senderId, msg.username)
            menuAnchorState.value = null
        },
        onViewCardSource = { msg ->
            onViewCardSource(msg.code)
            menuAnchorState.value = null
        },
        onSetEssence = { msg, isSet ->
            menuAnchorState.value = null
            scope.launch {
                store.setGroupEssence(roomId, msg.id, isSet)
            }
        },
        onRecall = { msg ->
            menuAnchorState.value = null
            focusController?.endFocus()
            store.recallMessage(roomId, msg.id)
        },
        onRevealRecalled = { msg ->
            focusedTextSelectionHost?.clearSelection()
            focusController?.endFocus()
            menuAnchorState.value = null
            store.revealMessage(roomId, msg.id)
        },
        onDelete = { msg ->
            onRequestDelete(msg)
            menuAnchorState.value = null
        },
        backdrop = backdrop,
        hitBounds = menuHitBounds,
        textSelectionHost = focusedTextSelectionHost,
        focusController = focusController,
        focusSafeTopDp = focusSafeTopDp,
        focusSafeBottomDp = focusSafeBottomDp,
    )

    AvatarContextMenu(
        anchor = avatarMenuAnchor,
        isGroup = isGroup,
        selfUin = chatSelfUin,
        selfRole = chatSelfRole,
        groupMembersById = groupMembersById,
        backdrop = backdrop,
        onDismiss = { avatarMenuAnchorState.value = null },
        onMention = { uid, displayName ->
            avatarMenuAnchorState.value = null
            if (isGroup && uid > 0L) {
                val mentionText = "@${displayName.ifBlank { uid.toString() }}"
                store.updateDraft(roomId, "${store.draftFor(roomId)}$mentionText ")
                onAddPendingMention(AtMention(userId = uid, text = mentionText))
            }
        },
        onViewProfile = { targetAnchor, member ->
            avatarMenuAnchorState.value = null
            onOpenUserProfile(
                UserProfileTarget(
                    userId = targetAnchor.userId,
                    nameHint = member?.displayName?.takeIf { it.isNotBlank() } ?: targetAnchor.displayName,
                    sourceGroupId = if (isGroup) roomId else null,
                    roleHint = member?.role ?: targetAnchor.roleHint,
                    titleHint = targetAnchor.titleHint?.takeIf { it.isNotBlank() } ?: member?.title,
                ),
            )
        },
        onStartPrivateChat = { uid, displayName ->
            avatarMenuAnchorState.value = null
            if (uid > 0L && roomId != uid) {
                store.openPrivateChat(uid, displayName)
            }
        },
        onPoke = { uid ->
            avatarMenuAnchorState.value = null
            if (uid > 0L) {
                onPokeSent()
                store.sendPoke(roomId, uid)
            }
        },
        onFilterBySender = { uid, displayName ->
            avatarMenuAnchorState.value = null
            if (uid > 0L) {
                onFilterBySender(uid, displayName)
            }
        },
        onCopyUin = { uid ->
            avatarMenuAnchorState.value = null
            clipboard?.setPrimaryClip(ClipData.newPlainText("qq", uid.toString()))
            Toast.makeText(context, "已复制 QQ 号", Toast.LENGTH_SHORT).show()
        },
        onManageMember = { member ->
            avatarMenuAnchorState.value = null
            onManageMember(member)
        },
        onMuteDuration = { member, sec ->
            avatarMenuAnchorState.value = null
            scope.launch {
                store.muteGroupMember(roomId, member.userId, sec)
                    .onFailure { Toast.makeText(context, it.message ?: "禁言失败", Toast.LENGTH_SHORT).show() }
            }
        },
        onCustomMute = { member ->
            avatarMenuAnchorState.value = null
            onCustomMuteMember(member)
        },
        onUnmute = { member ->
            avatarMenuAnchorState.value = null
            scope.launch {
                store.muteGroupMember(roomId, member.userId, 0)
                    .onFailure { Toast.makeText(context, it.message ?: "解除禁言失败", Toast.LENGTH_SHORT).show() }
            }
        },
    )

    val reactionUsersLiveMsg = reactionUsersAnchor?.let { a ->
        store.messagesFor(a.roomId).firstOrNull { it.id == a.messageId }
    }
    val chatSelfNick = (store.sessionState as? BridgeSessionState.Connected)?.account?.nick
        ?: store.selfAccount?.nick
        ?: ""
    ReactionUsersContextMenu(
        anchor = reactionUsersAnchor,
        liveMessage = reactionUsersLiveMsg,
        selfUin = chatSelfUin,
        selfNick = chatSelfNick,
        groupMembersById = groupMembersById,
        backdrop = backdrop,
        onLoadUsers = { rid, mid, reaction ->
            store.fetchMessageReactionUsers(rid, mid, reaction)
        },
        onSelectUser = { user ->
            val targetRoomId = reactionUsersAnchor?.roomId ?: roomId
            reactionUsersAnchorState.value = null
            onOpenUserProfile(
                UserProfileTarget(
                    userId = user.userId,
                    nameHint = user.displayName,
                    sourceGroupId = targetRoomId.takeIf { it < 0L },
                    roleHint = user.role,
                    titleHint = user.title,
                ),
            )
        },
        onDismiss = { reactionUsersAnchorState.value = null },
    )
}

@Composable
private fun ChatVoiceBackHandler(
    voiceRecorder: VoiceRecorderController,
    voicePlayer: VoicePlayerController,
) {
    val active by remember(voiceRecorder) {
        derivedStateOf { voiceRecorder.mode != VoiceRecordingMode.IDLE }
    }
    BackHandler(enabled = active) {
        if (voicePlayer.isPreviewMode) voicePlayer.stop()
        voiceRecorder.cancel()
    }
}

@Composable
private fun CloudBackfillActionButton(
    store: AppStore,
    roomId: Long,
    idleText: String,
    fetchMode: CloudHistoryFetchMode,
) {
    val isFetching by remember(store, roomId) {
        derivedStateOf { roomId in store.fetchingCloudHistoryRoomIds }
    }
    val isStopping by remember(store, roomId) {
        derivedStateOf { roomId in store.stoppingCloudHistoryRoomIds }
    }
    if (isFetching) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "正在从云端补拉历史…",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isStopping) {
                        store.stopRoomCloudHistory(roomId)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "停止拉取历史",
                    tint = if (isStopping) {
                        MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.45f)
                    } else {
                        MiuixTheme.colorScheme.onBackgroundVariant
                    },
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .clickable {
                    store.fetchRoomCloudHistory(
                        roomId = roomId,
                        mode = fetchMode,
                    )
                }
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(
                text = idleText,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ChatMessageListRow(
    message: Message,
    originalReplyMessage: Message? = null,
    isGroup: Boolean,
    canSetMessageReaction: Boolean = true,
    showSenderHeader: Boolean,
    showSenderAvatar: Boolean = showSenderHeader,
    showSenderAvatarSlot: Boolean = isGroup && !message.isSelf,
    grouping: MessageBubbleGrouping = MessageBubbleGrouping(),
    senderMember: GroupMember?,
    showSelfAvatar: Boolean,
    showSelfAvatarImage: Boolean,
    antiRecallEnabled: Boolean = false,
    showRawMarkdown: Boolean = false,
    reEditableOriginal: Message? = null,
    selfUin: Long,
    selfNick: String,
    isHighlighted: Boolean,
    isSearchActive: Boolean,
    multiSelectMode: Boolean,
    isSelected: Boolean,
    canSwipeReply: Boolean,
    isVoicePreparing: Boolean,
    isVoicePlaying: Boolean,
    isVoicePaused: Boolean = false,
    voiceProgress: Float = 0f,
    voicePositionMs: Long = 0L,
    isVoicePlayed: Boolean = true,
    showPlusOne: Boolean = false,
    cacheRevision: Int,
    callbacks: ChatRowCallbacks,
    stableKey: String = message.id,
    pendingCreatedAtMs: Long? = null,
    transitionController: MessageEnterTransitionController? = null,
    isFocusedForTextSelection: Boolean = false,
    focusedTextSelectionHost: FocusedMessageTextSelectionHost? = null,
) {
    val handlers = remember(message.id, callbacks) { BoundMessageRowHandlers(message, callbacks) }
    handlers.message = message
    MessageRow(
        message = message,
        stableKey = stableKey,
        pendingCreatedAtMs = pendingCreatedAtMs,
        transitionController = transitionController,
        isFocusedForTextSelection = isFocusedForTextSelection,
        focusedTextSelectionHost = focusedTextSelectionHost,
        originalReplyMessage = originalReplyMessage,
        isGroup = isGroup,
        canSetMessageReaction = canSetMessageReaction,
        showSenderHeader = showSenderHeader,
        showSenderAvatar = showSenderAvatar,
        showSenderAvatarSlot = showSenderAvatarSlot,
        grouping = grouping,
        senderMember = senderMember,
        showSelfAvatar = showSelfAvatar,
        showSelfAvatarImage = showSelfAvatarImage,
        antiRecallEnabled = antiRecallEnabled,
        showRawMarkdown = showRawMarkdown,
        reEditableOriginal = reEditableOriginal,
        selfUin = selfUin,
        selfNick = selfNick,
        isHighlighted = isHighlighted,
        isSearchActive = isSearchActive,
        multiSelectMode = multiSelectMode,
        isSelected = isSelected,
        canSwipeReply = canSwipeReply,
        isListScrolling = callbacks.isListScrolling,
        isMenuOpen = callbacks.isMenuOpen,
        onSwipeReply = handlers.onSwipeReply,
        onToggleSelect = handlers.onToggleSelect,
        isVoicePreparing = isVoicePreparing,
        isVoicePlaying = isVoicePlaying,
        isVoicePaused = isVoicePaused,
        voiceProgress = voiceProgress,
        voicePositionMs = voicePositionMs,
        isVoicePlayed = isVoicePlayed,
        cacheRevision = cacheRevision,
        fileDownloadProgressFor = callbacks.fileDownloadProgressFor,
        videoStageProgressFor = callbacks.videoStageProgressFor,
        fileUploadProgressFor = callbacks.fileUploadProgressFor,
        onResolveFileUrl = handlers.onResolveFileUrl,
        isFileCached = handlers.isFileCached,
        onToggleVoice = handlers.onToggleVoice,
        onSeekVoice = handlers.onSeekVoice,
        onPrefetchVoice = handlers.onPrefetchVoice,
        onPreviewImage = handlers.onPreviewImage,
        onOpenFile = handlers.onOpenFile,
        onOpenForward = callbacks.onOpenForward,
        onOpenCardUrl = callbacks.onOpenCardUrl,
        onViewCardSource = handlers.onViewCardSource,
        onButtonClick = handlers.onButtonClick,
        onMarkdownLinkClick = handlers.onMarkdownLinkClick,
        onAutoRenewImage = handlers.onAutoRenewImage,
        onAutoRenewReplyImage = handlers.onAutoRenewReplyImage,
        onPokeSender = callbacks.onPokeSender,
        onOpenUserProfile = callbacks.onOpenUserProfile,
        onMentionSender = callbacks.onMentionSender,
        onAvatarLongClick = callbacks.onAvatarLongClick,
        onReactionLongClick = callbacks.onReactionLongClick,
        onJumpToReply = handlers.onJumpToReply,
        onLocateInContext = handlers.onLocateInContext,
        onToggleReaction = handlers.onToggleReaction,
        onRetryPending = handlers.onRetryPending,
        onRepeatMessage = handlers.onRepeatMessage,
        showPlusOne = showPlusOne,
        onReEditRecalled = handlers.onReEditRecalled,
        onLongClick = handlers.onLongClick,
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun MessageRow(
    message: Message,
    originalReplyMessage: Message? = null,
    isGroup: Boolean,
    canSetMessageReaction: Boolean = true,
    showSenderHeader: Boolean,
    showSenderAvatar: Boolean = showSenderHeader,
    showSenderAvatarSlot: Boolean = isGroup && !message.isSelf,
    grouping: MessageBubbleGrouping = MessageBubbleGrouping(),
    senderMember: GroupMember? = null,
    showSelfAvatar: Boolean = false,
    showSelfAvatarImage: Boolean = false,
    antiRecallEnabled: Boolean = false,
    showRawMarkdown: Boolean = false,
    reEditableOriginal: Message? = null,
    selfUin: Long = 0L,
    selfNick: String = "",
    isHighlighted: Boolean,
    isSearchActive: Boolean = false,
    multiSelectMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    isVoicePreparing: Boolean,
    isVoicePlaying: Boolean,
    isVoicePaused: Boolean = false,
    voiceProgress: Float = 0f,
    voicePositionMs: Long = 0L,
    isVoicePlayed: Boolean = true,
    cacheRevision: Int = 0,
    fileDownloadProgressFor: (String) -> Float? = { null },
    videoStageProgressFor: (String) -> Pair<String, Float>? = { null },
    fileUploadProgressFor: (String) -> Float? = { null },
    onResolveFileUrl: (MessageFile, (String) -> Unit) -> Unit = { _, _ -> },
    isFileCached: (MessageFile) -> Boolean = { false },
    onToggleVoice: (MessageFile) -> Unit,
    onSeekVoice: (MessageFile, Float) -> Unit = { _, _ -> },
    onPrefetchVoice: (MessageFile) -> Unit = {},
    onPreviewImage: (MessageFile, Boolean) -> Unit,
    onOpenFile: (MessageFile) -> Unit,
    onOpenForward: (ForwardCardInfo) -> Unit,
    onOpenCardUrl: (String) -> Unit = {},
    onViewCardSource: () -> Unit = {},
    onButtonClick: (MessageButton) -> Unit = {},
    onMarkdownLinkClick: (String) -> Unit = {},
    onAutoRenewImage: () -> Unit,
    onAutoRenewReplyImage: () -> Unit = {},
    onPokeSender: (Long) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit = {},
    onMentionSender: (Long, String) -> Unit,
    onAvatarLongClick: (AvatarMenuAnchor) -> Unit = {},
    onReactionLongClick: (ReactionUsersMenuAnchor) -> Unit = {},
    onJumpToReply: (String) -> Unit,
    onLocateInContext: () -> Unit = {},
    onToggleReaction: (MessageReaction) -> Unit,
    onRetryPending: () -> Unit = {},
    onRepeatMessage: () -> Unit = {},
    showPlusOne: Boolean = false,
    onReEditRecalled: () -> Unit = {},
    onLongClick: (Rect, Offset) -> Unit,
    canSwipeReply: Boolean = false,
    isListScrolling: () -> Boolean = { false },
    isMenuOpen: () -> Boolean = { false },
    onSwipeReply: () -> Unit = {},
    stableKey: String = message.id,
    pendingCreatedAtMs: Long? = null,
    transitionController: MessageEnterTransitionController? = null,
    isFocusedForTextSelection: Boolean = false,
    focusedTextSelectionHost: FocusedMessageTextSelectionHost? = null,
) {
    val haptics = LocalHapticFeedback.current
    val showAsRecalledBubble = shouldRenderAsRecalledBubble(message, antiRecallEnabled)
    val canReEditRecalled = remember(
        message.id,
        message.system,
        message.deleted,
        message.isSelf,
        message.senderId,
        message.content,
        message.recallInfo,
        selfUin,
        reEditableOriginal,
    ) {
        reEditableOriginal != null ||
            (message.deleted && RecallInfoFormatter.canReEditRecalledMessage(message, selfUin))
    }

    if (message.system || (message.deleted && !showAsRecalledBubble)) {
        val pillPressTracker = remember(stableKey) { PressPositionTracker() }
        val systemPillText = remember(message.id, message.deleted, message.content, message.code, message.recallInfo, selfUin) {
            if (message.deleted) {
                RecallInfoFormatter.formatRecallNotice(message, selfUin)
            } else {
                MessageFormatter.toPlainPreviewText(
                    message.content,
                    message.code,
                ).ifBlank { message.content }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (multiSelectMode) Modifier.clickable(onClick = onToggleSelect) else Modifier)
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (multiSelectMode) {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.surfaceContainerHigh,
                        )
                        .border(
                            width = 1.5.dp,
                            color = if (isSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Text(
                            text = "✓",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .trackPressPositionInRoot(pillPressTracker)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f))
                    .then(
                        if (!multiSelectMode) {
                            Modifier.combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val bounds = pillPressTracker.coords?.takeIf { it.isAttached }?.boundsInRoot() ?: Rect.Zero
                                    val pressInRoot = resolvePressPositionInRoot(pillPressTracker.lastPressInRoot, bounds)
                                    onLongClick(bounds, pressInRoot)
                                },
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = systemPillText,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
                if (canReEditRecalled && !multiSelectMode) {
                    Text(
                        text = "重新编辑",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(ReEditChipShape)
                            .clickable(onClick = onReEditRecalled)
                            .padding(horizontal = 2.dp),
                    )
                }
            }
        }
        return
    }

    SwipeToReplyRow(
        messageId = message.id,
        enabled = canSwipeReply,
        isListScrolling = isListScrolling,
        isMenuOpen = isMenuOpen,
        onReply = onSwipeReply,
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (multiSelectMode) Modifier.clickable(onClick = onToggleSelect) else Modifier),
        horizontalArrangement = if (message.isSelf) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (multiSelectMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(end = 8.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) MiuixTheme.colorScheme.primary
                        else MiuixTheme.colorScheme.surfaceContainerHigh,
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (isSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Text(
                        text = "✓",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
        val resolvedSenderName = remember(isGroup, senderMember, message.username, message.senderId) {
            val fallbackName = if (message.hasRealSenderId) message.senderId.toString() else "QQ用户"
            if (isGroup) {
                senderMember?.displayName?.takeIf { it.isNotBlank() }
                    ?: message.username.ifBlank { fallbackName }
            } else {
                message.username.ifBlank { fallbackName }
            }
        }
        val aiBridgeRow = LocalAiAssistantMessageBridge.current
        val aiMsgRow = aiBridgeRow?.messageById?.invoke(message.id)
        val isAiIncoming = aiBridgeRow != null && aiMsgRow != null && !message.isSelf && !message.system
        val isAiFullscreen = aiBridgeRow?.displayStyle == im.yunluo7.hikaria.ai.AiAssistantDisplayStyle.FULLSCREEN
        val isAiFullscreenReply = isAiIncoming && isAiFullscreen
        val isAiFullscreenUser = aiBridgeRow != null && isAiFullscreen && message.isSelf && !message.system

        if (!message.isSelf && !isAiFullscreenReply) {
            if (showSenderAvatarSlot) {
                if (showSenderAvatar) {
                    val realIncomingAvatarId = message.senderId.takeIf { message.hasRealSenderId } ?: message.roomId.takeIf { it > 0L } ?: 0L
                    val visualAvatarId = if (realIncomingAvatarId != 0L) realIncomingAvatarId else message.senderVisualId
                    val incomingAvatarUrl = message.resolveSenderAvatarUrl(fallbackUserId = realIncomingAvatarId)
                    val incomingAvatarPressTracker = remember(stableKey) { PressPositionTracker() }
                    Box(
                        modifier = Modifier
                            .trackPressPositionInRoot(incomingAvatarPressTracker)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    if (multiSelectMode) {
                                        onToggleSelect()
                                    } else if (realIncomingAvatarId > 0L && message.title != "匿名") {
                                        onOpenUserProfile(
                                            UserProfileTarget(
                                                userId = realIncomingAvatarId,
                                                nameHint = resolvedSenderName,
                                                sourceGroupId = if (isGroup) message.roomId else null,
                                                roleHint = message.role ?: senderMember?.role,
                                                titleHint = message.title?.takeIf { it.isNotBlank() }
                                                    ?: senderMember?.title,
                                            ),
                                        )
                                    }
                                },
                                onDoubleClick = {
                                    if (realIncomingAvatarId > 0L && !AiAssistantIds.isAiAssistantRoom(realIncomingAvatarId)) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPokeSender(realIncomingAvatarId)
                                    }
                                },
                                onLongClick = if (!multiSelectMode && realIncomingAvatarId > 0L && !AiAssistantIds.isAiAssistantRoom(realIncomingAvatarId) && message.title != "匿名") {
                                    {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val bounds = incomingAvatarPressTracker.coords
                                            ?.takeIf { it.isAttached }
                                            ?.boundsInRoot()
                                            ?: Rect.Zero
                                        val pressInRoot = resolvePressPositionInRoot(
                                            incomingAvatarPressTracker.lastPressInRoot,
                                            bounds,
                                        )
                                        onAvatarLongClick(
                                            AvatarMenuAnchor(
                                                userId = realIncomingAvatarId,
                                                displayName = resolvedSenderName,
                                                isSelf = false,
                                                roleHint = message.role ?: senderMember?.role,
                                                titleHint = message.title?.takeIf { it.isNotBlank() }
                                                    ?: senderMember?.title,
                                                avatarBoundsInRoot = bounds,
                                                pressPositionInRoot = pressInRoot,
                                            ),
                                        )
                                    }
                                } else {
                                    null
                                },
                            ),
                    ) {
                        val aiBridgeAvatar = LocalAiAssistantMessageBridge.current
                        val aiMsgAvatar = aiBridgeAvatar?.messageById?.invoke(message.id)
                        val avatarBottomPad = if (aiMsgAvatar != null &&
                            !aiMsgAvatar.isStreaming &&
                            aiMsgAvatar.role != im.yunluo7.hikaria.ai.AiAssistantMessageRole.USER &&
                            aiMsgAvatar.role != im.yunluo7.hikaria.ai.AiAssistantMessageRole.DIVIDER
                        ) {
                            if (aiMsgAvatar.jumpRefs.isNotEmpty()) 60.dp else 32.dp
                        } else {
                            0.dp
                        }
                        ChatAvatar(
                            id = visualAvatarId,
                            name = resolvedSenderName,
                            isGroup = false,
                            size = 34.dp,
                            avatarUrl = incomingAvatarUrl.ifBlank { null },
                            modifier = Modifier.padding(bottom = avatarBottomPad),
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(34.dp))
                }
                Spacer(modifier = Modifier.width(4.dp))
            }
        }

        if (showPlusOne && message.isSelf && !multiSelectMode) {
            MessagePlusOneButton(
                onClick = onRepeatMessage,
                modifier = Modifier.padding(bottom = if (message.reactions.isNotEmpty()) 28.dp else 2.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        val hasOwnSideAvatar = (!message.isSelf && showSenderAvatarSlot) || (message.isSelf && showSelfAvatar)
        val hasOwnSideSelection = multiSelectMode && !message.isSelf
        val hasOppositeSelection = multiSelectMode && message.isSelf
        val hasOppositePlusOne = showPlusOne && !multiSelectMode
        val ownSideOccupiedDp = (if (hasOwnSideAvatar) 38f else 0f) +
            (if (hasOwnSideSelection) 30f else 0f)
        val oppositeSideOccupiedDp = (if (hasOppositeSelection) 30f else 0f) +
            (if (hasOppositePlusOne) 34f else 0f)
        val chatFontSizeSp = LocalChatFontSizeSp.current

        val aiBubbleEndSafePaddingDp = when {
            isAiFullscreenReply -> 0.dp
            showSenderAvatarSlot -> 44.dp
            else -> 20.dp
        }

        Column(
            modifier = if (isAiIncoming) {
                Modifier
                    .weight(1f, fill = true)
                    .padding(end = aiBubbleEndSafePaddingDp)
            } else {
                Modifier
                    .weight(1f, fill = false)
                    .chatBubbleMaxWidth(
                        profile = ChatBubbleWidthProfile.MOBILE,
                        rowHorizontalPaddingDp = 12f,
                        ownSideOccupiedDp = ownSideOccupiedDp,
                        oppositeSideOccupiedDp = oppositeSideOccupiedDp,
                        fontSizeSp = chatFontSizeSp,
                    )
            },
            horizontalAlignment = if (message.isSelf) Alignment.End else Alignment.Start,
        ) {
            if (isAiFullscreenUser) {
                val isDarkFs = LocalChatColors.current.isDark
                Row(
                    modifier = Modifier.padding(end = 6.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = resolvedSenderName.ifBlank { "我" },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isDarkFs) Color(0xFFCBD5E1) else Color(0xFF334155),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ChatAvatar(
                        id = selfUin,
                        name = resolvedSenderName.ifBlank { "我" },
                        isGroup = false,
                        size = 24.dp,
                    )
                }
            }
            val sanitizedContent = remember(message.id, message.content, message.deleted, message.recallInfo) {
                RecallInfoFormatter.sanitizePreservedBody(message)
            }
            val forwardCard = remember(message.id, sanitizedContent, message.code) {
                MessageFormatter.parseForwardCard(sanitizedContent, message.code)
            }
            val richCard = remember(message.id, sanitizedContent, message.code, forwardCard) {
                if (forwardCard == null) MessageFormatter.parseRichCard(sanitizedContent, message.code) else null
            }
            val displayBody = remember(sanitizedContent, forwardCard) {
                if (forwardCard != null) MessageFormatter.stripForwardMarkers(sanitizedContent) else sanitizedContent
            }
            val useMarkdownHeaderBadge = remember(
                message.id,
                message.isMarkdown,
                message.hikariaMarkdown,
                message.system,
                message.deleted,
                message.code,
                message.files,
                displayBody,
                richCard,
                showAsRecalledBubble,
                showRawMarkdown,
            ) {
                !showRawMarkdown && MessageMarkdownParser.canRenderMessageAsMarkdown(
                    message = message,
                    displayBody = displayBody,
                    richCard = richCard,
                    antiRecallEnabled = showAsRecalledBubble,
                )
            }
            val bubbleSenderHeader = if (showSenderHeader) {
                val senderBadge = remember(message.role, message.title, senderMember?.role, senderMember?.title) {
                    resolveSenderBadge(
                        role = message.role ?: senderMember?.role,
                        title = message.title?.takeIf { it.isNotBlank() } ?: senderMember?.title,
                    )
                }
                BubbleSenderHeader(
                    name = resolvedSenderName,
                    senderId = message.senderVisualId,
                    badge = senderBadge,
                    isMarkdown = useMarkdownHeaderBadge,
                )
            } else {
                null
            }
            val resolvedReplyTo = remember(message.replyTo, originalReplyMessage) {
                message.replyTo?.let { ReplyPreviewFormatter.enrich(it, originalReplyMessage) }
            }
            val bubblePressTracker = remember(stableKey) { PressPositionTracker() }
            val isTrackingGeometry = transitionController?.isTracking(stableKey) == true
            val bottomEnterModifier = rememberMessageBottomEnterModifier(
                controller = transitionController,
                stableKey = stableKey,
                eligibleByAge = remember(message.id) {
                    isFreshOutgoingMessage(
                        message.id,
                        message.isSelf,
                        pendingCreatedAtMs ?: message.time,
                        System.currentTimeMillis(),
                    )
                },
            )

            val isPendingUpload = message.sendStatus == SendStatus.SENDING || message.id.startsWith("pending-")
            val videoStageProgress by remember(message.id, isPendingUpload, videoStageProgressFor) {
                derivedStateOf { if (isPendingUpload) videoStageProgressFor(message.id) else null }
            }
            val fileUploadProgress by remember(message.id, isPendingUpload, fileUploadProgressFor) {
                derivedStateOf { if (isPendingUpload) fileUploadProgressFor(message.id) else null }
            }
            val onBubbleLongClick = remember(multiSelectMode, bubblePressTracker, haptics, onLongClick) {
                {
                    if (!multiSelectMode) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val bounds = bubblePressTracker.coords?.takeIf { it.isAttached }?.boundsInRoot() ?: Rect.Zero
                        val pressInRoot = resolvePressPositionInRoot(bubblePressTracker.lastPressInRoot, bounds)
                        onLongClick(bounds, pressInRoot)
                    }
                }
            }

            CompositionLocalProvider(LocalMarkdownMessageStreaming provides (aiMsgRow?.isStreaming == true)) {
                MessageVisualContent(
                    message = message,
                    forwardCard = forwardCard,
                    richCard = richCard,
                    displayBody = displayBody,
                    resolvedReplyTo = resolvedReplyTo,
                    isHighlighted = isHighlighted,
                    isRecalled = showAsRecalledBubble,
                    isSearchActive = isSearchActive,
                    multiSelectMode = multiSelectMode,
                    isVoicePreparing = isVoicePreparing,
                    isVoicePlaying = isVoicePlaying,
                    isVoicePaused = isVoicePaused,
                    voiceProgress = voiceProgress,
                    voicePositionMs = voicePositionMs,
                    isVoicePlayed = isVoicePlayed,
                    cacheRevision = cacheRevision,
                    fileDownloadProgressFor = fileDownloadProgressFor,
                    videoStageProgress = videoStageProgress,
                    fileUploadProgress = fileUploadProgress,
                    onResolveFileUrl = onResolveFileUrl,
                    isFileCached = isFileCached,
                    onToggleSelect = onToggleSelect,
                    onLocateInContext = onLocateInContext,
                    onToggleVoice = onToggleVoice,
                    onSeekVoice = onSeekVoice,
                    onPrefetchVoice = onPrefetchVoice,
                    onPreviewImage = onPreviewImage,
                    onOpenFile = onOpenFile,
                    onOpenForward = onOpenForward,
                    onOpenCardUrl = onOpenCardUrl,
                    onViewCardSource = onViewCardSource,
                    onButtonClick = onButtonClick,
                    onMarkdownLinkClick = onMarkdownLinkClick,
                    onAutoRenewImage = onAutoRenewImage,
                    onAutoRenewReplyImage = onAutoRenewReplyImage,
                    onJumpToReply = onJumpToReply,
                    onRetryPending = onRetryPending,
                    onLongClick = onBubbleLongClick,
                    isFocusedForTextSelection = isFocusedForTextSelection,
                    focusedTextSelectionHost = focusedTextSelectionHost,
                    showRawMarkdown = showRawMarkdown,
                    modifier = Modifier
                        .then(bottomEnterModifier)
                        .trackPressPositionInRoot(bubblePressTracker)
                        .then(
                            if (isFocusedForTextSelection && focusedTextSelectionHost != null) {
                                Modifier.onGloballyPositioned { coords ->
                                    if (coords.isAttached) {
                                        focusedTextSelectionHost.focusedBubbleCoords = coords
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (isTrackingGeometry) {
                                Modifier
                                    .graphicsLayer {
                                        alpha = if (transitionController.isBubbleHidden(stableKey)) 0f else 1f
                                    }
                                    .onGloballyPositioned { coords ->
                                        transitionController.relativeRectOf(coords)?.let {
                                            transitionController.reportTargetBubble(stableKey, it, grouping)
                                        }
                                    }
                            } else {
                                Modifier
                            },
                        ),
                    grouping = grouping,
                    senderHeader = bubbleSenderHeader,
                    onTextPositioned = if (isTrackingGeometry) {
                        { coords ->
                            transitionController.relativeRectOf(coords)?.let {
                                transitionController.reportTargetText(stableKey, it)
                            }
                        }
                    } else {
                        null
                    },
                    onReplyPositioned = if (isTrackingGeometry) {
                        { coords ->
                            transitionController.relativeRectOf(coords)?.let {
                                transitionController.reportTargetReply(stableKey, it)
                            }
                        }
                    } else {
                        null
                    },
                    onVoicePlayButtonPositioned = if (isTrackingGeometry) {
                        { coords ->
                            transitionController.relativeRectOf(coords)?.let {
                                transitionController.reportTargetVoicePlayCircle(stableKey, it)
                            }
                        }
                    } else {
                        null
                    },
                )
            }

            val belowBubbleStart = if (message.isSelf) 0.dp else CHAT_BUBBLE_TAIL_WIDTH_DP.dp
            val belowBubbleEnd = if (message.isSelf) CHAT_BUBBLE_TAIL_WIDTH_DP.dp else 0.dp

            val aiBridgeBelow = LocalAiAssistantMessageBridge.current
            val aiMsgBelow = aiBridgeBelow?.messageById?.invoke(message.id)
            if (aiBridgeBelow != null && aiMsgBelow != null && !multiSelectMode) {
                AiAssistantBubbleFooter(
                    aiMsg = aiMsgBelow,
                    isDark = aiBridgeBelow.isDark,
                    onJumpToRef = aiBridgeBelow.onJumpToRef,
                    onRegenerate = aiBridgeBelow.onRegenerate,
                    onCopyMarkdown = aiBridgeBelow.onCopyMarkdown,
                    onDeleteMessage = aiBridgeBelow.onDeleteMessage,
                    borderless = isAiFullscreenReply,
                    modifier = Modifier.padding(
                        start = if (isAiFullscreenReply) 6.dp else belowBubbleStart,
                        end = if (isAiFullscreenReply) 6.dp else belowBubbleEnd,
                        top = if (isAiFullscreenReply) 6.dp else 5.dp,
                    ),
                )
            }

            if (showAsRecalledBubble) {
                val chatColors = LocalChatColors.current
                val recallBadgeText = remember(message.id, message.recallInfo, message.senderId, selfUin) {
                    RecallInfoFormatter.formatAntiRecallBadge(message, selfUin)
                }
                Row(
                    modifier = Modifier.padding(start = belowBubbleStart, end = belowBubbleEnd, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(chatColors.mentionAccent.copy(alpha = if (chatColors.isDark) 0.16f else 0.11f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = recallBadgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = chatColors.mentionAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (canReEditRecalled) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .clickable(onClick = onReEditRecalled)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "重新编辑",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            if (isSearchActive) {
                Box(
                    modifier = Modifier
                        .padding(start = belowBubbleStart, end = belowBubbleEnd, top = 4.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .clickable(onClick = onLocateInContext)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "定位上下文",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }

            if (message.reactions.isNotEmpty()) {
                val reactionContext = LocalContext.current
                val reactionFacePx = with(LocalDensity.current) { 16.dp.roundToPx().coerceAtLeast(1) }
                val canToggleReaction = canShowAndroidMessageReactions(
                    isGroup = isGroup,
                    message = message,
                    canSetMessageReaction = canSetMessageReaction,
                )
                FlowRow(
                    modifier = Modifier.padding(start = belowBubbleStart, end = belowBubbleEnd, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    message.reactions.forEach { reaction ->
                        val activeBg = if (reaction.isClicked) {
                            MiuixTheme.colorScheme.primaryContainer
                        } else {
                            MiuixTheme.colorScheme.surfaceContainer
                        }
                        val activeBorder = if (reaction.isClicked) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.dividerLine
                        }
                        val activeTextColor = if (reaction.isClicked) {
                            MiuixTheme.colorScheme.onPrimaryContainer
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        }
                        val faceUri = QqFaceCatalog.reactionAssetUri(reaction.id, reaction.type)
                        val animatedCodepoint = if (faceUri == null && LocalAnimatedEmojiEnabled.current) {
                            AnimatedEmojiCatalog.resolveReactionCodepoint(reaction.id, reaction.type, reaction.emoji)
                        } else {
                            null
                        }
                        val pillPressTracker = remember(stableKey, reaction.type, reaction.id) {
                            PressPositionTracker()
                        }
                        Row(
                            modifier = Modifier
                                .trackPressPositionInRoot(pillPressTracker)
                                .clip(CircleShape)
                                .background(activeBg)
                                .border(1.dp, activeBorder, CircleShape)
                                .then(
                                    if (multiSelectMode) {
                                        Modifier.clickable { onToggleSelect() }
                                    } else {
                                        Modifier.combinedClickable(
                                            onClick = {
                                                if (canToggleReaction) onToggleReaction(reaction)
                                            },
                                            onLongClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val bounds = pillPressTracker.coords
                                                    ?.takeIf { it.isAttached }
                                                    ?.boundsInRoot()
                                                    ?: Rect.Zero
                                                val pressInRoot = resolvePressPositionInRoot(
                                                    pillPressTracker.lastPressInRoot,
                                                    bounds,
                                                )
                                                onReactionLongClick(
                                                    ReactionUsersMenuAnchor(
                                                        roomId = message.roomId,
                                                        messageId = message.id,
                                                        reaction = reaction,
                                                        pillBoundsInRoot = bounds,
                                                        pressPositionInRoot = pressInRoot,
                                                    ),
                                                )
                                            },
                                        )
                                    },
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when {
                                faceUri != null -> {
                                    val faceRequest = remember(reactionContext, faceUri, reactionFacePx) {
                                        ImageRequest.Builder(reactionContext)
                                            .data(faceUri)
                                            .size(reactionFacePx, reactionFacePx)
                                            .precision(Precision.INEXACT)
                                            .crossfade(false)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = faceRequest,
                                        contentDescription = QqFaceCatalog.reactionContentDescription(
                                            reaction.id,
                                            reaction.type,
                                            reaction.emoji,
                                        ),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(text = reaction.count.toString(), fontSize = 12.sp, color = activeTextColor)
                                }

                                animatedCodepoint != null -> {
                                    AnimatedEmojiLottie(
                                        codepoint = animatedCodepoint,
                                        fallbackEmoji = reaction.emoji,
                                        fallbackFontSizeSp = 12f,
                                        maxIterations = 1,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(text = reaction.count.toString(), fontSize = 12.sp, color = activeTextColor)
                                }

                                else -> {
                                    Text(text = "${reaction.emoji} ${reaction.count}", fontSize = 12.sp, color = activeTextColor)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showPlusOne && !message.isSelf && !multiSelectMode) {
            Spacer(modifier = Modifier.width(6.dp))
            MessagePlusOneButton(
                onClick = onRepeatMessage,
                modifier = Modifier.padding(bottom = if (message.reactions.isNotEmpty()) 28.dp else 2.dp),
            )
        }
        if (message.isSelf && showSelfAvatar && !isAiFullscreenUser) {
            Spacer(modifier = Modifier.width(4.dp))
            if (showSelfAvatarImage) {
                val avatarId = message.senderId.takeIf { it > 0L } ?: selfUin
                val avatarName = message.username
                    .takeIf { it.isNotBlank() && it != "我" && it != "You" }
                    ?: selfNick.takeIf { it.isNotBlank() }
                    ?: message.username.ifBlank { "我" }
                val selfAvatarPressTracker = remember(stableKey) { PressPositionTracker() }
                Box(
                    modifier = Modifier
                        .trackPressPositionInRoot(selfAvatarPressTracker)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = {
                                if (multiSelectMode) {
                                    onToggleSelect()
                                } else if (avatarId > 0L) {
                                    onOpenUserProfile(
                                        UserProfileTarget(
                                            userId = avatarId,
                                            nameHint = avatarName,
                                            sourceGroupId = if (isGroup) message.roomId else null,
                                            roleHint = message.role ?: senderMember?.role,
                                            titleHint = message.title?.takeIf { it.isNotBlank() }
                                                ?: senderMember?.title,
                                        ),
                                    )
                                }
                            },
                            onDoubleClick = {
                                if (avatarId > 0L) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPokeSender(avatarId)
                                }
                            },
                            onLongClick = if (!multiSelectMode && avatarId > 0L) {
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val bounds = selfAvatarPressTracker.coords
                                        ?.takeIf { it.isAttached }
                                        ?.boundsInRoot()
                                        ?: Rect.Zero
                                    val pressInRoot = resolvePressPositionInRoot(
                                        selfAvatarPressTracker.lastPressInRoot,
                                        bounds,
                                    )
                                    onAvatarLongClick(
                                        AvatarMenuAnchor(
                                            userId = avatarId,
                                            displayName = avatarName,
                                            isSelf = true,
                                            roleHint = message.role ?: senderMember?.role,
                                            titleHint = message.title?.takeIf { it.isNotBlank() }
                                                ?: senderMember?.title,
                                            avatarBoundsInRoot = bounds,
                                            pressPositionInRoot = pressInRoot,
                                        ),
                                    )
                                }
                            } else {
                                null
                            },
                        ),
                ) {
                    ChatAvatar(
                        id = avatarId,
                        name = avatarName,
                        isGroup = false,
                        size = 34.dp,
                        avatarUrl = message.resolveSenderAvatarUrl(fallbackUserId = avatarId).ifBlank { null },
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(34.dp))
            }
        }
    }
    }
}

@Composable
private fun MessagePlusOneButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 28.dp, minHeight = 28.dp)
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f))
            .border(0.75.dp, MiuixTheme.colorScheme.dividerLine, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+1",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Immutable
private data class MentionCandidate(
    val mention: AtMention,
    val displayName: String,
    val subtitle: String = "",
)

@Immutable
private data class MentionPopupSnapshot(
    val candidates: List<MentionCandidate>,
    val isLoading: Boolean,
)

internal const val EMOJI_PANEL_IDLE_UNMOUNT_DELAY_MS: Long = 90_000L

internal fun resolveEmojiPanelIdleUnmountDelayMs(
    isHostActive: Boolean,
    hasMounted: Boolean,
    animationsActive: Boolean,
): Long? {
    if (isHostActive || !hasMounted) return null
    return if (!animationsActive) 0L else EMOJI_PANEL_IDLE_UNMOUNT_DELAY_MS
}

internal fun isChatScreenBackdropActive(
    blurSupported: Boolean,
    windowVisible: Boolean,
    roomMediaWallOpen: Boolean,
    dateCalendarOpen: Boolean,
    mediaPreviewOpen: Boolean,
    senderHistoryOpen: Boolean,
    senderHistorySettled: Boolean,
    senderHistorySwipeProgress: Float,
): Boolean {
    if (!blurSupported || !windowVisible) return false
    if (roomMediaWallOpen || dateCalendarOpen || mediaPreviewOpen) return false
    if (senderHistoryOpen && senderHistorySettled && senderHistorySwipeProgress <= 0.001f) return false
    return true
}

@Composable
private fun WarmAnimatedEmojiPanelHost(
    roomId: Long,
    visible: Boolean,
    premount: Boolean = false,
    dismissImmediately: Boolean = false,
    dropletAnimationEnabled: Boolean,
    emojiDropletState: DropletAdhesionState,
    slideProgress: Animatable<Float, *>,
    isInLayout: Boolean,
    isSettledOpen: Boolean,
    onLayoutHeightChanged: (Dp) -> Unit,
    content: @Composable (isVisible: Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val animationsActive = LocalAnimationsActive.current
    val currentOnLayoutHeightChanged by rememberUpdatedState(onLayoutHeightChanged)
    val lastReportedHeightPx = remember(roomId) { intArrayOf(-1) }
    val reportHeightPx: (Int) -> Unit = remember(roomId, density) {
        { heightPx ->
            if (lastReportedHeightPx[0] != heightPx) {
                lastReportedHeightPx[0] = heightPx
                currentOnLayoutHeightChanged(with(density) { heightPx.toDp() })
            }
        }
    }
    val effectiveInLayout = isInLayout || (visible && !dismissImmediately)
    val isDropletMode = resolveAndroidEmojiPanelAnimationMode(dropletAnimationEnabled) ==
        AndroidEmojiPanelAnimationMode.DROPLET_MORPH
    val isHostActive = visible || premount || effectiveInLayout ||
        (isDropletMode && emojiDropletState.isVisible)
    var hasMounted by remember(roomId) { mutableStateOf(isHostActive) }
    var dropletMountEpoch by remember(roomId) { mutableIntStateOf(0) }
    SideEffect {
        if (isHostActive && !hasMounted) {
            hasMounted = true
        }
    }

    DisposableEffect(roomId) {
        onDispose {
            currentOnLayoutHeightChanged(0.dp)
        }
    }

    LaunchedEffect(effectiveInLayout) {
        if (!effectiveInLayout) {
            reportHeightPx(0)
        }
    }

    LaunchedEffect(roomId, isHostActive, hasMounted, animationsActive) {
        val delayMs = resolveEmojiPanelIdleUnmountDelayMs(
            isHostActive = isHostActive,
            hasMounted = hasMounted,
            animationsActive = animationsActive,
        ) ?: return@LaunchedEffect
        if (delayMs > 0L) {
            delay(delayMs)
        }
        hasMounted = false
        dropletMountEpoch += 1
    }

    if (isDropletMode) {
        // 置于 ComposerInputRowSection (.zIndex(2f)) 后一层，使向下液桥与按钮帽自然藏在真实表情按钮下方
        WarmDropletAdhesionPanelHost(
            state = emojiDropletState,
            resetKey = roomId to dropletMountEpoch,
            premount = premount,
            dismissImmediately = dismissImmediately && !visible,
            externalInLayout = effectiveInLayout,
            anchorPivotX = 0.08f,
            panelCornerRadius = 24.dp,
            anchorBelowGap = 8.dp,
            shadowBleed = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(1f),
            onMeasuredHeightPx = reportHeightPx,
            content = content,
        )
        return
    }

    val effectiveMounted = hasMounted || isHostActive

    if (effectiveMounted) {
        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(1f)
                .onSizeChanged { size ->
                    reportHeightPx(if (effectiveInLayout) size.height else 0)
                },
            content = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (!isSettledOpen) {
                                Modifier.drawWithContent {
                                    val bleedPx = 24.dp.toPx()
                                    clipRect(
                                        left = -bleedPx,
                                        top = -bleedPx,
                                        right = size.width + bleedPx,
                                        bottom = size.height,
                                    ) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val p = slideProgress.value.coerceIn(0f, 1f)
                                translationY = computeEmojiPanelSlideTranslationPx(
                                    panelHeightPx = size.height,
                                    progress = p,
                                )
                                alpha = computeEmojiPanelSlideAlpha(progress = p)
                            }
                            .then(
                                if (visible) {
                                    Modifier
                                } else {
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
                        content(visible)
                    }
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

internal fun computeAndroidBottomOffset(hasLoadNewerRow: Boolean): Int =
    1 + if (hasLoadNewerRow) 1 else 0

internal fun resolveAndroidMessageListKeys(
    messages: List<Message>,
    stableKeyProvider: (Message) -> String,
): List<String> {
    if (messages.isEmpty()) return emptyList()
    var blankOccurrenceCounts: HashMap<String, Int>? = null
    return List(messages.size) { chronoIdx ->
        val msg = messages[chronoIdx]
        val stable = stableKeyProvider(msg)
        if (stable.isNotBlank()) {
            stable
        } else {
            val firstFile = msg.files.firstOrNull()
            val firstFileHash = if (firstFile != null) {
                "${firstFile.fid.orEmpty()}|${firstFile.url}|${firstFile.name.orEmpty()}".hashCode()
            } else {
                0
            }
            val base = "blank_${msg.time}_${msg.senderId}_${msg.content.hashCode()}_$firstFileHash"
            val counts = blankOccurrenceCounts ?: HashMap<String, Int>(4).also { blankOccurrenceCounts = it }
            val occurrence = counts[base] ?: 0
            counts[base] = occurrence + 1
            if (occurrence == 0) base else "${base}_$occurrence"
        }
    }
}

@Composable
private fun ChatComposer(
    store: AppStore,
    roomId: Long,
    isGroup: Boolean,
    groupMembers: List<GroupMember>,
    backdrop: LayerBackdrop? = null,
    onDraftChange: (String) -> Unit,
    chatFontSizeSp: Float,
    onAddPendingMention: (AtMention) -> Unit,
    onCancelReply: () -> Unit,
    voiceRecorder: VoiceRecorderController,
    voicePlayer: VoicePlayerController,
    onSendVoiceRecord: () -> Unit,
    transitionController: MessageEnterTransitionController,
    showAttachPanel: Boolean,
    onToggleAttachPanel: () -> Unit,
    showStickerPanel: Boolean,
    premountStickerPanel: Boolean = false,
    dismissStickerPanelImmediately: Boolean = false,
    stickerPanelActiveIndicator: Boolean = showStickerPanel,
    dropletAnimationEnabled: Boolean,
    emojiDropletState: DropletAdhesionState,
    stickerPanelSlideProgress: Animatable<Float, *>,
    attachDisplacement: ComposerPanelDisplacementHandle,
    replyDisplacement: ComposerPanelDisplacementHandle,
    isStickerPanelInLayout: Boolean,
    isStickerPanelSettledOpen: Boolean,
    onToggleStickerPanel: () -> Unit,
    onCloseStickerPanel: () -> Unit,
    onStickerPanelLayoutHeightChanged: (Dp) -> Unit = {},
    onChromeHeightChanged: (Dp) -> Unit = {},
    emojiPanelHeightDp: Float = DEFAULT_EMOJI_PANEL_HEIGHT_DP,
    minEmojiPanelHeightDp: Float = MIN_EMOJI_PANEL_HEIGHT_DP,
    maxEmojiPanelHeightDp: Float = MAX_EMOJI_PANEL_HEIGHT_DP,
    onResizeEmojiPanelHeightDeltaDp: (Float) -> Unit = {},
    onResizeEmojiPanelHeightFinished: () -> Unit = {},
    onInputFocused: () -> Unit,
    onRequestImportLocalImages: (String?, String?) -> Unit,
    onRequestImportLocalZip: (String?, String?) -> Unit,
    onRequestImportLocalFolder: (String?, String?) -> Unit,
    onSend: () -> Unit,
    onLongPressSend: () -> Unit = {},
    pendingAttachments: List<PendingMediaPreviewItem> = emptyList(),
    sendOriginalImages: Boolean = false,
    sendOriginalVideos: Boolean = false,
    onToggleSendOriginalImages: () -> Unit = {},
    onToggleSendOriginalVideos: () -> Unit = {},
    onPreviewPendingAttachment: (Int) -> Unit = {},
    onRemovePendingAttachment: (Int) -> Unit = {},
    onClearPendingAttachments: () -> Unit = {},
    onQuickInsert: (String) -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onTakePhoto: () -> Unit,
    onPasteImage: () -> Unit,
    onPickFile: () -> Unit,
    onEnterVoiceReady: () -> Unit,
    onOpenAiSummary: () -> Unit,
    onBeginVoiceCapture: (VoiceRecordingMode) -> Boolean,
    inputFocusRequester: FocusRequester = remember { FocusRequester() },
) {
    val isVoiceIdleForAttach by remember(voiceRecorder) {
        derivedStateOf { voiceRecorder.mode == VoiceRecordingMode.IDLE }
    }
    val inputBarDropletController = rememberDropletAnchorBarController(resetKey = roomId)
    val attachDropletState = rememberDropletAdhesionState(
        targetOpen = showAttachPanel && isVoiceIdleForAttach,
        resetKey = roomId,
        isPlusButton = true,
        dismissImmediately = !isVoiceIdleForAttach,
    )
    SideEffect {
        if (attachDisplacement.state !== attachDropletState) {
            attachDisplacement.state = attachDropletState
        }
    }
    DisposableEffect(roomId, attachDisplacement) {
        onDispose {
            attachDisplacement.clearAttachment()
        }
    }
    val density = LocalDensity.current
    val currentOnChromeHeightChanged by rememberUpdatedState(onChromeHeightChanged)
    val chromePartHeightsPx = remember(roomId) { intArrayOf(0, 0, 0) }
    val dispatchChromeHeight: () -> Unit = remember(roomId, density) {
        {
            val inputPx = chromePartHeightsPx[2]
            if (inputPx > 0) {
                val totalDp = with(density) { (chromePartHeightsPx[0] + chromePartHeightsPx[1] + inputPx).toDp() } + 16.dp
                currentOnChromeHeightChanged(totalDp)
            }
        }
    }
    val attachSnapshot = attachDisplacement.captureCompositionSnapshot()
    val composerMarkdownSettingEnabled by remember(store) {
        derivedStateOf { store.prefsState.composerMarkdownEnabled }
    }
    val currentDraftForBanner by remember(store, roomId) {
        derivedStateOf { store.draftFor(roomId) }
    }
    var markdownBannerState by remember(roomId) {
        mutableStateOf(
            ComposerMarkdownBannerState().onDraftChanged(
                draft = store.draftFor(roomId),
                settingEnabled = store.prefsState.composerMarkdownEnabled,
            ),
        )
    }
    var lastMarkdownSettingForBanner by remember(roomId) {
        mutableStateOf(composerMarkdownSettingEnabled)
    }
    LaunchedEffect(roomId, composerMarkdownSettingEnabled) {
        if (lastMarkdownSettingForBanner != composerMarkdownSettingEnabled) {
            lastMarkdownSettingForBanner = composerMarkdownSettingEnabled
            markdownBannerState = markdownBannerState.onSettingChanged(
                newSettingEnabled = composerMarkdownSettingEnabled,
                currentDraft = store.draftFor(roomId),
            )
        }
    }
    LaunchedEffect(roomId, currentDraftForBanner) {
        markdownBannerState = markdownBannerState.onDraftChanged(
            draft = currentDraftForBanner,
            settingEnabled = composerMarkdownSettingEnabled,
        )
    }
    val effectiveComposerMarkdownEnabled = markdownBannerState.effectiveMarkdownEnabled(composerMarkdownSettingEnabled)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val stickerCompPx = ComposerListDisplacement.computeUpperChromeCompensationPx(
                        panelHeightPx = (emojiPanelHeightDp + EMOJI_PANEL_BOTTOM_PADDING_DP).dp.toPx(),
                        progress = resolveStickerPanelProgress(
                            dropletAnimationEnabled = dropletAnimationEnabled,
                            dropletProgress = emojiDropletState.frame.p,
                            slideProgress = stickerPanelSlideProgress.value,
                        ),
                        isInLayout = isStickerPanelInLayout,
                        isSettledOpen = isStickerPanelSettledOpen,
                    )
                    val attachCompPx = ComposerListDisplacement.computeUpperChromeCompensationPx(
                        panelHeightPx = attachSnapshot.effectiveHeightDp.toPx(),
                        progress = attachDisplacement.progress,
                        isInLayout = attachSnapshot.isInLayout,
                        isSettledOpen = attachSnapshot.isSettledOpen,
                    )
                    translationY = stickerCompPx + attachCompPx
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        if (chromePartHeightsPx[0] != size.height) {
                            chromePartHeightsPx[0] = size.height
                            dispatchChromeHeight()
                        }
                    },
            ) {
                ComposerUploadProgressSection(
                    store = store,
                    roomId = roomId,
                    backdrop = backdrop,
                    inputBarDropletController = inputBarDropletController,
                )

                ComposerMentionPopupSection(
                    store = store,
                    roomId = roomId,
                    isGroup = isGroup,
                    groupMembers = groupMembers,
                    backdrop = backdrop,
                    inputBarDropletController = inputBarDropletController,
                    onAddPendingMention = onAddPendingMention,
                )
            }

            ComposerReplyBannerSection(
                store = store,
                roomId = roomId,
                backdrop = backdrop,
                transitionController = transitionController,
                inputBarDropletController = inputBarDropletController,
                replyDisplacement = replyDisplacement,
                onCancelReply = onCancelReply,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        if (chromePartHeightsPx[1] != size.height) {
                            chromePartHeightsPx[1] = size.height
                            dispatchChromeHeight()
                        }
                    },
            ) {
                ComposerPendingAttachmentsSection(
                    roomId = roomId,
                    backdrop = backdrop,
                    inputBarDropletController = inputBarDropletController,
                    pendingAttachments = pendingAttachments,
                    sendOriginalImages = sendOriginalImages,
                    sendOriginalVideos = sendOriginalVideos,
                    onToggleSendOriginalImages = onToggleSendOriginalImages,
                    onToggleSendOriginalVideos = onToggleSendOriginalVideos,
                    onPreviewPendingAttachment = onPreviewPendingAttachment,
                    onRemovePendingAttachment = onRemovePendingAttachment,
                    onClearPendingAttachments = onClearPendingAttachments,
                    onPickImage = onPickImage,
                )
            }

            val bannerTitleColor = MiuixTheme.colorScheme.onSurface
            val bannerSubtitleColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
            val bannerAccentColor = MiuixTheme.colorScheme.primary
            val bannerDividerColor = bannerTitleColor.copy(alpha = 0.14f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (markdownBannerState.mode != ComposerMarkdownBannerMode.HIDDEN) 8.dp else 0.dp),
                contentAlignment = Alignment.Center,
            ) {
                ComposerMarkdownModeBanner(
                    state = markdownBannerState,
                    settingEnabled = composerMarkdownSettingEnabled,
                    onToggleMode = {
                        markdownBannerState = markdownBannerState.onToggleMode(composerMarkdownSettingEnabled)
                    },
                    onToastTimeout = {
                        markdownBannerState = markdownBannerState.onToastTimeout()
                    },
                    accentColor = bannerAccentColor,
                    titleColor = bannerTitleColor,
                    subtitleColor = bannerSubtitleColor,
                    dividerColor = bannerDividerColor,
                    appFontFamily = LocalAppFontFamily.current,
                    surface = { shape, content ->
                        Box(
                            modifier = Modifier
                                .focusProperties { canFocus = false }
                                .glassPillSurface(
                                    shape = shape,
                                    backdrop = backdrop,
                                )
                                .clip(shape),
                        ) {
                            content()
                        }
                    },
                )
            }
        }

        ComposerStickerPanelSection(
            store = store,
            roomId = roomId,
            backdrop = backdrop,
            composerMarkdownEnabled = effectiveComposerMarkdownEnabled,
            showStickerPanel = showStickerPanel,
            premountStickerPanel = premountStickerPanel,
            dismissStickerPanelImmediately = dismissStickerPanelImmediately,
            dropletAnimationEnabled = dropletAnimationEnabled,
            emojiDropletState = emojiDropletState,
            stickerPanelSlideProgress = stickerPanelSlideProgress,
            isStickerPanelInLayout = isStickerPanelInLayout,
            isStickerPanelSettledOpen = isStickerPanelSettledOpen,
            onStickerPanelLayoutHeightChanged = onStickerPanelLayoutHeightChanged,
            emojiPanelHeightDp = emojiPanelHeightDp,
            minEmojiPanelHeightDp = minEmojiPanelHeightDp,
            maxEmojiPanelHeightDp = maxEmojiPanelHeightDp,
            onResizeEmojiPanelHeightDeltaDp = onResizeEmojiPanelHeightDeltaDp,
            onResizeEmojiPanelHeightFinished = onResizeEmojiPanelHeightFinished,
            onCloseStickerPanel = onCloseStickerPanel,
            onRequestImportLocalImages = onRequestImportLocalImages,
            onRequestImportLocalZip = onRequestImportLocalZip,
            onRequestImportLocalFolder = onRequestImportLocalFolder,
        )

        ComposerAttachPanelSection(
            attachDropletState = attachDropletState,
            attachDisplacement = attachDisplacement,
            dismissImmediately = !isVoiceIdleForAttach,
            backdrop = backdrop,
            isGroup = isGroup,
            onQuickInsert = onQuickInsert,
            onPickVideo = onPickVideo,
            onTakePhoto = onTakePhoto,
            onPasteImage = onPasteImage,
            onPickFile = onPickFile,
            onEnterVoiceReady = onEnterVoiceReady,
            onOpenAiSummary = onOpenAiSummary,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(2f)
                .onSizeChanged { size ->
                    if (chromePartHeightsPx[2] != size.height) {
                        chromePartHeightsPx[2] = size.height
                        dispatchChromeHeight()
                    }
                },
        ) {
            ComposerInputRowSection(
                store = store,
                roomId = roomId,
                backdrop = backdrop,
                chatFontSizeSp = chatFontSizeSp,
                effectiveComposerMarkdownEnabled = effectiveComposerMarkdownEnabled,
                onMarkdownPasteDetected = { pasted ->
                    markdownBannerState = markdownBannerState.onPasteDetected(
                        pastedText = pasted,
                        settingEnabled = composerMarkdownSettingEnabled,
                    )
                },
                onPasteText = { pastedText, fullDraft ->
                    markdownBannerState = markdownBannerState.onPaste(
                        pastedText = pastedText,
                        fullDraft = fullDraft,
                        settingEnabled = composerMarkdownSettingEnabled,
                        forcePlainText = false,
                    )
                },
                hasPendingAttachments = pendingAttachments.isNotEmpty(),
                showAttachPanel = showAttachPanel,
                stickerPanelActiveIndicator = stickerPanelActiveIndicator,
                emojiDropletState = emojiDropletState,
                attachDropletState = attachDropletState,
                inputFocusRequester = inputFocusRequester,
                voiceRecorder = voiceRecorder,
                voicePlayer = voicePlayer,
                transitionController = transitionController,
                onDraftChange = onDraftChange,
                onSend = onSend,
                onLongPressSend = onLongPressSend,
                onSendVoiceRecord = onSendVoiceRecord,
                onToggleStickerPanel = onToggleStickerPanel,
                onToggleAttachPanel = onToggleAttachPanel,
                onPickImage = onPickImage,
                onInputFocused = onInputFocused,
                onBeginVoiceCapture = onBeginVoiceCapture,
                inputBarDropletController = inputBarDropletController,
            )
        }
    }
}

@Composable
private fun ComposerUploadProgressSection(
    store: AppStore,
    roomId: Long,
    backdrop: LayerBackdrop?,
    inputBarDropletController: DropletAnchorBarController,
) {
    val uploadProgress by remember(store, roomId) {
        derivedStateOf { store.fileUploadProgress?.takeIf { it.roomId == roomId } }
    }
    ComposerDropletVisibility(
        targetState = uploadProgress,
        resetKey = roomId,
        style = ComposerDropletStyle.CAPSULE,
        pivotX = 0.5f,
        pivotY = 1f,
        shadowBleed = ANDROID_COMPOSER_OVERLAY_SHADOW_BLEED,
        anchorBarController = inputBarDropletController,
        includeButtonCap = false,
        panelCornerRadius = 22.dp,
        modifier = Modifier.fillMaxWidth(),
    ) { progress ->
        ComposerGlassSurface(
            shape = ComposerFloatingWindowShape,
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "正在上传：${progress.fileName}",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${(progress.progress * 100).toInt().coerceIn(0, 100)}%",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.progress.coerceIn(0.02f, 1f))
                            .background(MiuixTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerMentionPopupSection(
    store: AppStore,
    roomId: Long,
    isGroup: Boolean,
    groupMembers: List<GroupMember>,
    backdrop: LayerBackdrop?,
    inputBarDropletController: DropletAnchorBarController,
    onAddPendingMention: (AtMention) -> Unit,
) {
    if (!isGroup) return
    val mentionToken by remember(store, roomId) {
        derivedStateOf { GroupMentionPolicy.extractMentionQuery(store.draftFor(roomId)) }
    }
    val hasMentionToken = mentionToken != null
    LaunchedEffect(roomId, hasMentionToken, store.isBridgeConnected) {
        if (hasMentionToken && store.isBridgeConnected) {
            store.loadGroupMembersIfNeeded(roomId, forceIfStale = true)
        }
    }
    val friendRemarks = if (hasMentionToken) store.friendRemarksByUserId else emptyMap()
    val disableAtAll by remember(store, hasMentionToken) {
        derivedStateOf { if (hasMentionToken) store.prefsState.disableAtAll else false }
    }
    val mentionCandidates = remember(mentionToken, groupMembers, friendRemarks, disableAtAll) {
        val token = mentionToken ?: return@remember emptyList()
        buildList {
            val allText = "@全体成员"
            if (!disableAtAll && GroupMentionPolicy.matchesAllMention(token.query)) {
                add(
                    MentionCandidate(
                        mention = AtMention(userId = null, text = allText, isAll = true),
                        displayName = "全体成员",
                        subtitle = "通知所有群成员",
                    ),
                )
            }
            GroupMentionPolicy.filterAndSortMembers(groupMembers, token.query, friendRemarks)
                .forEach { member ->
                    add(
                        MentionCandidate(
                            mention = AtMention(
                                userId = member.userId,
                                text = "@${member.displayName}",
                                isAll = false,
                            ),
                            displayName = member.displayName,
                            subtitle = GroupMentionPolicy.formatMemberSubtitle(
                                member = member,
                                remark = friendRemarks[member.userId].orEmpty(),
                            ),
                        ),
                    )
                }
        }
    }
    val isLoadingMentionCandidates by remember(store, roomId, hasMentionToken, groupMembers.isEmpty()) {
        derivedStateOf {
            hasMentionToken && groupMembers.isEmpty() && (roomId in store.loadingGroupMemberRoomIds)
        }
    }
    val popupSnapshot = if (mentionCandidates.isNotEmpty() || isLoadingMentionCandidates) {
        MentionPopupSnapshot(
            candidates = mentionCandidates,
            isLoading = isLoadingMentionCandidates,
        )
    } else {
        null
    }
    ComposerDropletVisibility(
        targetState = popupSnapshot,
        resetKey = roomId,
        style = ComposerDropletStyle.PANEL,
        pivotX = 0.16f,
        pivotY = 1f,
        shadowBleed = ANDROID_COMPOSER_OVERLAY_SHADOW_BLEED,
        anchorBarController = inputBarDropletController,
        includeButtonCap = false,
        panelCornerRadius = 22.dp,
        modifier = Modifier.fillMaxWidth(),
    ) { snapshot ->
        val mentionListState = rememberLazyListState()
        ComposerGlassSurface(
            shape = ComposerFloatingWindowShape,
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            LazyColumn(
                state = mentionListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScrollbar(mentionListState, compact = true),
            ) {
                itemsIndexed(
                    items = snapshot.candidates,
                    key = { index, item -> item.mention.userId ?: -(index.toLong() + 1L) },
                    contentType = { _, item -> if (item.mention.isAll) "mention_all" else "mention_member" },
                ) { index, candidate ->
                    val member = candidate.mention
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val token = mentionToken ?: return@clickable
                                val currentDraft = store.draftFor(roomId)
                                val safeStart = token.startIndex.coerceIn(0, currentDraft.length)
                                store.updateDraft(roomId, currentDraft.substring(0, safeStart) + member.text + " ")
                                onAddPendingMention(member)
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val memberUserId = member.userId
                        if (member.isAll || memberUserId == null) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "@",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            ChatAvatar(
                                id = memberUserId,
                                name = candidate.displayName,
                                isGroup = false,
                                size = 32.dp,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = candidate.displayName,
                                fontSize = 14.sp,
                                fontWeight = if (member.isAll) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (member.isAll) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (candidate.subtitle.isNotBlank()) {
                                Text(
                                    text = candidate.subtitle,
                                    fontSize = 11.5.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (index < snapshot.candidates.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 56.dp, end = 12.dp),
                            color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.45f),
                        )
                    }
                }
                if (snapshot.candidates.isEmpty() && snapshot.isLoading) {
                    item(key = "mention_loading", contentType = "mention_loading") {
                        Text(
                            text = "正在加载群成员...",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerReplyBannerSection(
    store: AppStore,
    roomId: Long,
    backdrop: LayerBackdrop?,
    transitionController: MessageEnterTransitionController,
    inputBarDropletController: DropletAnchorBarController,
    replyDisplacement: ComposerPanelDisplacementHandle,
    onCancelReply: () -> Unit,
) {
    val density = LocalDensity.current
    val replyTo by remember(store, roomId) {
        derivedStateOf {
            store.replyingTo?.takeIf { it.roomId == roomId }?.let { ReplyPreview.fromMessage(it) }
        }
    }
    val replyDropletState = rememberDropletAdhesionState(
        targetOpen = replyTo != null,
        resetKey = roomId,
        config = DropletAdhesionConfig.InputBarOverlay,
        dismissImmediately = transitionController.hasActiveReplyTransition,
    )
    SideEffect {
        if (replyDisplacement.state !== replyDropletState) {
            replyDisplacement.state = replyDropletState
        }
    }
    DisposableEffect(roomId, replyDisplacement) {
        onDispose {
            replyDisplacement.clearAttachment()
        }
    }
    LaunchedEffect(replyTo == null) {
        if (replyTo == null) transitionController.clearReplyBannerRect()
    }
    ComposerDropletVisibility(
        targetState = replyTo,
        resetKey = roomId,
        style = ComposerDropletStyle.CAPSULE,
        pivotX = 0.5f,
        pivotY = 1f,
        shadowBleed = ANDROID_COMPOSER_OVERLAY_SHADOW_BLEED,
        dismissImmediately = transitionController.hasActiveReplyTransition,
        anchorBarController = inputBarDropletController,
        includeButtonCap = false,
        panelCornerRadius = 22.dp,
        externalState = replyDropletState,
        onMeasuredHeightPx = { heightPx ->
            replyDisplacement.updateMeasuredHeight(with(density) { heightPx.toDp() })
        },
        modifier = Modifier.fillMaxWidth(),
    ) { reply ->
        val cacheRevision = store.cacheRevision
        val textOptions = LocalChatTextDisplayOptions.current
        val displayInfo = remember(reply) { ReplyPreviewFormatter.resolve(reply) }
        val previewText = remember(displayInfo.text, textOptions) {
            MessageTextPostProcessor.processPlainPreviewText(displayInfo.text, textOptions)
        }
        ComposerGlassSurface(
            shape = ComposerFloatingWindowShape,
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .onGloballyPositioned { transitionController.updateReplyBannerRect(it) },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.primary),
                    )
                    if (displayInfo.hasThumbnail) {
                        Spacer(modifier = Modifier.width(8.dp))
                        ReplyThumbnailBox(
                            roomId = roomId,
                            replyMessageId = reply.messageId,
                            displayInfo = displayInfo,
                            cacheRevision = cacheRevision,
                            tintColor = MiuixTheme.colorScheme.onSurface,
                            containerColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                            size = 34.dp,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = "回复 ${displayInfo.username}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = previewText,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onCancelReply) {
                    Icon(
                        imageVector = MiuixIcons.Close,
                        contentDescription = "取消回复",
                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerPendingAttachmentsSection(
    roomId: Long,
    backdrop: LayerBackdrop?,
    inputBarDropletController: DropletAnchorBarController,
    pendingAttachments: List<PendingMediaPreviewItem>,
    sendOriginalImages: Boolean,
    sendOriginalVideos: Boolean,
    onToggleSendOriginalImages: () -> Unit,
    onToggleSendOriginalVideos: () -> Unit,
    onPreviewPendingAttachment: (Int) -> Unit,
    onRemovePendingAttachment: (Int) -> Unit,
    onClearPendingAttachments: () -> Unit,
    onPickImage: () -> Unit,
) {
    ComposerDropletVisibility(
        targetState = pendingAttachments.takeIf { it.isNotEmpty() },
        resetKey = roomId,
        style = ComposerDropletStyle.CAPSULE,
        pivotX = 0.5f,
        pivotY = 1f,
        shadowBleed = ANDROID_COMPOSER_OVERLAY_SHADOW_BLEED,
        anchorBarController = inputBarDropletController,
        includeButtonCap = false,
        panelCornerRadius = 22.dp,
        modifier = Modifier.fillMaxWidth(),
    ) { items ->
        val stripContext = LocalContext.current
        val stripDensity = LocalDensity.current
        val stripThumbPx = resolvePhysicalDecodePx(58f, stripDensity.density)
        val stripRowState = rememberLazyListState()
        val hasStagedImages = remember(items) { items.any { !it.isVideo } }
        val hasStagedVideos = remember(items) { items.any { it.isVideo } }
        val stagedImageBytes = remember(items) {
            items.filter { !it.isVideo }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        }
        val stagedVideoBytes = remember(items) {
            items.filter { it.isVideo }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        }

        ComposerGlassSurface(
            shape = ComposerFloatingWindowShape,
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LazyRow(
                    state = stripRowState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScrollbar(stripRowState, compact = true, bottomPadding = 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(
                        items = items,
                        key = { idx, item -> "${idx}_${item.uri}" },
                        contentType = { _, item -> if (item.isVideo) "pending_video" else "pending_image" },
                    ) { idx, item ->
                        val thumbRequest = remember(stripContext, item.uri, item.isVideo, stripThumbPx) {
                            val data: Any = if (item.isVideo) {
                                LocalVideoThumbnail(item.uri)
                            } else {
                                item.uri
                            }
                            ImageRequest.Builder(stripContext)
                                .data(data)
                                .size(stripThumbPx, stripThumbPx)
                                .scale(Scale.FILL)
                                .precision(Precision.INEXACT)
                                .crossfade(false)
                                .apply {
                                    if (!item.isVideo) {
                                        decoderFactory(ResilientStaticImageDecoder.Factory.SharedFactory)
                                    }
                                }
                                .build()
                        }
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(ComposerMediaChipShape)
                                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                .border(
                                    width = 1.dp,
                                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                                    shape = ComposerMediaChipShape,
                                )
                                .clickable { onPreviewPendingAttachment(idx) },
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = thumbRequest,
                                contentDescription = item.displayName.ifBlank { "待发送媒体" },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (item.isVideo) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.56f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(text = "▶", fontSize = 9.5.sp, color = Color.White)
                                }
                                if (item.durationMs > 0L) {
                                    Text(
                                        text = formatVideoDuration(item.durationMs),
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(3.dp)
                                            .clip(ReEditChipShape)
                                            .background(Color.Black.copy(alpha = 0.64f))
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                    )
                                }
                            } else if (item.isEdited) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.primary),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.66f))
                                    .clickable { onRemovePendingAttachment(idx) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Close,
                                    contentDescription = "移除",
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                        }
                    }

                    if (items.size < OutgoingMediaPolicy.MAX_PREVIEW_IMAGES) {
                        item(key = "add_more_pending_media", contentType = "add_more_pending_media") {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(ComposerMediaChipShape)
                                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                    .border(
                                        width = 1.dp,
                                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                                        shape = ComposerMediaChipShape,
                                    )
                                    .clickable(onClick = onPickImage),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Add,
                                    contentDescription = "继续选择媒体",
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (hasStagedImages) {
                            val imgSizeSuffix = if (sendOriginalImages && stagedImageBytes > 0L) {
                                " · ${formatStorageSize(stagedImageBytes)}"
                            } else {
                                ""
                            }
                            ComposerOriginalToggleChip(
                                label = "原图$imgSizeSuffix",
                                checked = sendOriginalImages,
                                onClick = onToggleSendOriginalImages,
                            )
                        }
                        if (hasStagedVideos) {
                            val vidSizeSuffix = if (sendOriginalVideos && stagedVideoBytes > 0L) {
                                " · ${formatStorageSize(stagedVideoBytes)}"
                            } else {
                                ""
                            }
                            ComposerOriginalToggleChip(
                                label = "原视频$vidSizeSuffix",
                                checked = sendOriginalVideos,
                                onClick = onToggleSendOriginalVideos,
                            )
                        }
                    }

                    Text(
                        text = "清空",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onClearPendingAttachments)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerStickerPanelSection(
    store: AppStore,
    roomId: Long,
    backdrop: LayerBackdrop?,
    composerMarkdownEnabled: Boolean,
    showStickerPanel: Boolean,
    premountStickerPanel: Boolean,
    dismissStickerPanelImmediately: Boolean,
    dropletAnimationEnabled: Boolean,
    emojiDropletState: DropletAdhesionState,
    stickerPanelSlideProgress: Animatable<Float, *>,
    isStickerPanelInLayout: Boolean,
    isStickerPanelSettledOpen: Boolean,
    onStickerPanelLayoutHeightChanged: (Dp) -> Unit,
    emojiPanelHeightDp: Float,
    minEmojiPanelHeightDp: Float,
    maxEmojiPanelHeightDp: Float,
    onResizeEmojiPanelHeightDeltaDp: (Float) -> Unit,
    onResizeEmojiPanelHeightFinished: () -> Unit,
    onCloseStickerPanel: () -> Unit,
    onRequestImportLocalImages: (String?, String?) -> Unit,
    onRequestImportLocalZip: (String?, String?) -> Unit,
    onRequestImportLocalFolder: (String?, String?) -> Unit,
) {
    WarmAnimatedEmojiPanelHost(
        roomId = roomId,
        visible = showStickerPanel,
        premount = premountStickerPanel,
        dismissImmediately = dismissStickerPanelImmediately,
        dropletAnimationEnabled = dropletAnimationEnabled,
        emojiDropletState = emojiDropletState,
        slideProgress = stickerPanelSlideProgress,
        isInLayout = isStickerPanelInLayout,
        isSettledOpen = isStickerPanelSettledOpen,
        onLayoutHeightChanged = onStickerPanelLayoutHeightChanged,
    ) { panelVisible ->
        val isEmojiPanelPinned by remember(store) {
            derivedStateOf { store.prefsState.emojiPanelPinned }
        }
        val stickerIndex = store.localStickerIndex
        val resolveLocalStickerFile = remember(store) {
            { packId: String, fileName: String -> store.resolveLocalStickerFile(packId, fileName) }
        }
        val onTogglePinned = remember(store) { { store.toggleEmojiPanelPinned() } }
        val onEnsureRoamingStampsLoaded = remember(store) { { store.loadRoamingStamps() } }
        val onTabChanged = remember(store) { { tabKey: String -> store.updateLastEmojiPanelTab(tabKey) } }
        val onSelectQqFace = remember(store, roomId) {
            { faceId: Int ->
                store.updateDraft(roomId, "${store.draftFor(roomId)}[Face: $faceId]")
                store.recordRecentQqFace(faceId)
            }
        }
        val onSendSuperEmoji = remember(store, roomId, onCloseStickerPanel) {
            { faceId: Int ->
                val lottieCode = QqFaceCatalog.buildSuperEmojiMessage(faceId)
                if (lottieCode != null && store.sendMessage(roomId, lottieCode)) {
                    store.recordRecentQqFace(faceId)
                    if (shouldAutoCloseEmojiPanelAfterSend(store.prefsState.emojiPanelPinned)) {
                        onCloseStickerPanel()
                    }
                }
            }
        }
        val currentComposerMarkdownEnabled by rememberUpdatedState(composerMarkdownEnabled)
        val onBackspace = remember(store, roomId) {
            {
                store.updateDraft(
                    roomId,
                    applyAndroidComposerPanelBackspace(
                        draft = store.draftFor(roomId),
                        composerMarkdownEnabled = currentComposerMarkdownEnabled,
                    ),
                )
            }
        }
        val onRefreshStamps = remember(store) { { store.loadRoamingStamps(forceRefresh = true) } }
        val onSearchStickers = remember(store) { { query: String -> store.searchStickers(query) } }
        val onSendSticker = remember(store, roomId, onCloseStickerPanel) {
            { sticker: StickerItem ->
                val url = sticker.url.ifBlank { sticker.thumbnailUrl }
                val thumb = sticker.thumbnailUrl.ifBlank { url }
                if (url.isNotBlank() && store.sendSticker(roomId, url, thumb)) {
                    if (shouldAutoCloseEmojiPanelAfterSend(store.prefsState.emojiPanelPinned)) {
                        onCloseStickerPanel()
                    }
                }
            }
        }
        val onSaveRemoteStickerToLocal = remember(store) {
            { sticker: StickerItem, targetPackId: String?, newPackName: String?, prepend: Boolean ->
                val url = sticker.url.ifBlank { sticker.thumbnailUrl }
                store.saveRemoteImageToLocalStickers(
                    url = url,
                    targetPackId = targetPackId,
                    newPackName = newPackName,
                    prepend = prepend,
                )
            }
        }
        val onSendLocalSticker = remember(store, roomId, onCloseStickerPanel) {
            { pack: LocalStickerPack, entry: LocalStickerEntry ->
                if (store.sendLocalSticker(roomId, pack.id, entry)) {
                    if (shouldAutoCloseEmojiPanelAfterSend(store.prefsState.emojiPanelPinned)) {
                        onCloseStickerPanel()
                    }
                }
            }
        }
        val onDeleteLocalSticker = remember(store) {
            { packId: String, stickerId: String -> store.deleteLocalSticker(packId, stickerId) }
        }
        val onRemoveRecentSticker = remember(store) { { key: String -> store.removeRecentSticker(key) } }
        val onClearRecentStickers = remember(store) { { store.clearRecentStickers() } }
        val onRenameLocalPack = remember(store) {
            { packId: String, newName: String -> store.renameLocalStickerPack(packId, newName) }
        }
        val onMoveLocalPack = remember(store) {
            { packId: String, delta: Int -> store.moveLocalStickerPack(packId, delta) }
        }
        val onDeleteLocalPack = remember(store) { { packId: String -> store.deleteLocalStickerPack(packId) } }

        EmojiStickerPanel(
            recentFaceIds = stickerIndex.recentFaceIds,
            recentStickers = stickerIndex.recentStickers,
            roamingStamps = store.roamingStamps,
            isLoadingStamps = store.isLoadingStamps,
            stickerSearchResults = store.stickerSearchResults,
            isSearchingStickers = store.isSearchingStickers,
            localPacks = stickerIndex.packs,
            isImportingLocalStickers = store.isImportingStickers,
            resolveLocalStickerFile = resolveLocalStickerFile,
            initialTabKey = stickerIndex.lastPanelTabKey,
            isVisible = panelVisible,
            backdrop = backdrop,
            panelHeightDp = emojiPanelHeightDp,
            minHeightDp = minEmojiPanelHeightDp,
            maxHeightDp = maxEmojiPanelHeightDp,
            onResizeHeightDeltaDp = onResizeEmojiPanelHeightDeltaDp,
            onResizeHeightFinished = onResizeEmojiPanelHeightFinished,
            isPinned = isEmojiPanelPinned,
            onTogglePinned = onTogglePinned,
            onEnsureRoamingStampsLoaded = onEnsureRoamingStampsLoaded,
            onTabChanged = onTabChanged,
            onSelectQqFace = onSelectQqFace,
            onSendSuperEmoji = onSendSuperEmoji,
            onBackspace = onBackspace,
            onRefreshStamps = onRefreshStamps,
            onSearchStickers = onSearchStickers,
            onSendSticker = onSendSticker,
            onSaveRemoteStickerToLocal = onSaveRemoteStickerToLocal,
            onSendLocalSticker = onSendLocalSticker,
            onDeleteLocalSticker = onDeleteLocalSticker,
            onRemoveRecentSticker = onRemoveRecentSticker,
            onClearRecentStickers = onClearRecentStickers,
            onRequestImportImages = onRequestImportLocalImages,
            onRequestImportZip = onRequestImportLocalZip,
            onRequestImportFolder = onRequestImportLocalFolder,
            onRenameLocalPack = onRenameLocalPack,
            onMoveLocalPack = onMoveLocalPack,
            onDeleteLocalPack = onDeleteLocalPack,
        )
    }
}

private val ComposerAttachPanelShape = RoundedCornerShape(24.dp)

@Composable
private fun ComposerAttachPanelSection(
    attachDropletState: DropletAdhesionState,
    attachDisplacement: ComposerPanelDisplacementHandle,
    dismissImmediately: Boolean = false,
    backdrop: LayerBackdrop?,
    isGroup: Boolean,
    onQuickInsert: (String) -> Unit,
    onPickVideo: () -> Unit,
    onTakePhoto: () -> Unit,
    onPasteImage: () -> Unit,
    onPickFile: () -> Unit,
    onEnterVoiceReady: () -> Unit,
    onOpenAiSummary: () -> Unit,
) {
    val density = LocalDensity.current
    val actions = remember(
        isGroup,
        onQuickInsert,
        onPickVideo,
        onTakePhoto,
        onPasteImage,
        onPickFile,
        onEnterVoiceReady,
        onOpenAiSummary,
    ) {
        buildList {
            if (isGroup) {
                add(ComposerAttachAction(ComposerAttachActionKind.MENTION, "@ 成员") { onQuickInsert("@") })
            }
            add(ComposerAttachAction(ComposerAttachActionKind.VIDEO, "视频", onPickVideo))
            add(ComposerAttachAction(ComposerAttachActionKind.CAMERA, "拍照", onTakePhoto))
            add(ComposerAttachAction(ComposerAttachActionKind.PASTE_IMAGE, "粘贴图片", onPasteImage))
            add(ComposerAttachAction(ComposerAttachActionKind.FILE, "文件", onPickFile))
            add(ComposerAttachAction(ComposerAttachActionKind.VOICE, "语音", onEnterVoiceReady))
            add(ComposerAttachAction(ComposerAttachActionKind.AI_SUMMARY, "消息总结", onOpenAiSummary))
        }
    }
    // 置于 ComposerInputRowSection (.zIndex(2f)) 后一层，使向下液桥与按钮帽自然藏在真实 + 按钮下方
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(1f)
            .onSizeChanged { size ->
                attachDisplacement.updateMeasuredHeight(with(density) { size.height.toDp() })
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        val availableWidthDp = maxWidth.value
        val targetWidthDp = resolveAndroidAttachPanelWidthDp(availableWidthDp)
        val isWidePopover = targetWidthDp < availableWidthDp - 1f
        val endPaddingDp = if (isWidePopover) {
            resolveAttachPopoverEndPaddingDp(
                availableWidthDp = availableWidthDp,
                popoverWidthDp = targetWidthDp,
                preferredEndPaddingDp = 54f,
            )
        } else {
            0f
        }
        val panelModifier = if (isWidePopover) {
            Modifier
                .padding(end = endPaddingDp.dp, bottom = 8.dp)
                .width(targetWidthDp.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        }
        DropletAdhesionPanelHost(
            state = attachDropletState,
            anchorPivotX = if (isWidePopover) 0.84f else 0.82f,
            panelCornerRadius = 24.dp,
            anchorBelowGap = 8.dp,
            shadowBleed = ANDROID_COMPOSER_OVERLAY_SHADOW_BLEED,
            dismissImmediately = dismissImmediately,
            modifier = panelModifier,
        ) {
            ComposerGlassSurface(
                shape = ComposerAttachPanelShape,
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ComposerAttachActionGrid(
                    actions = actions,
                    labelColor = MiuixTheme.colorScheme.onSurface,
                    hoverTileColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    columns = 3,
                    circleSize = 50.dp,
                    iconSize = 24.dp,
                    labelFontSizeSp = 12f,
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 12.dp,
                    tileWidth = null,
                    enableHoverHighlight = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                )
            }
        }
    }
}

@Composable
private fun ComposerRecordingPulseDot() {
    val transition = rememberInfiniteTransition(label = "android_rec_dot")
    val pulseAlphaState = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "android_rec_dot_alpha",
    )
    Box(
        modifier = Modifier
            .size(9.dp)
            .graphicsLayer { alpha = pulseAlphaState.value }
            .clip(CircleShape)
            .background(Color(0xFFEF4444)),
    )
}

@Composable
private fun ComposerHoldRecordingContent(
    voiceRecorder: VoiceRecorderController,
    holdInCancelZone: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ComposerRecordingPulseDot()
        Text(
            text = VoiceWaveformCodec.formatRecordingTimer(voiceRecorder.elapsedMs),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
        if (holdInCancelZone) {
            Spacer(modifier = Modifier.width(4.dp))
            VoiceTrashIcon(
                tint = Color(0xFFEF4444),
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "松开取消录音",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFEF4444),
            )
        } else {
            VoiceRecordingLiveWaveform(
                amplitudes = voiceRecorder.liveAmplitudes,
                barColor = MiuixTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "← 取消  ↑ 锁定",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ComposerLockedRecordingRow(
    voiceRecorder: VoiceRecorderController,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(46.dp)
            .glassPillSurface(
                shape = ComposerPillShape,
                backdrop = backdrop,
            )
            .clip(ComposerPillShape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ComposerRecordingPulseDot()
        Text(
            text = VoiceWaveformCodec.formatRecordingTimer(voiceRecorder.elapsedMs),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
        VoiceRecordingLiveWaveform(
            amplitudes = voiceRecorder.liveAmplitudes,
            barColor = MiuixTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable { voiceRecorder.discardToReady() },
            contentAlignment = Alignment.Center,
        ) {
            VoiceTrashIcon(tint = Color(0xFFEF4444), modifier = Modifier.size(17.dp))
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                .clickable { voiceRecorder.pause() },
            contentAlignment = Alignment.Center,
        ) {
            VoicePauseBarsIcon(tint = MiuixTheme.colorScheme.onSurface, modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
private fun ComposerPausedPreviewRow(
    voiceRecorder: VoiceRecorderController,
    voicePlayer: VoicePlayerController,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val previewFile = voiceRecorder.previewFile
    val isPreviewPlaying = voicePlayer.isPreviewMode && voicePlayer.isPlaying
    val previewProgress = if (voicePlayer.isPreviewMode) voicePlayer.progress else 0f
    val previewTimeMs = if (voicePlayer.isPreviewMode && (voicePlayer.isPlaying || voicePlayer.isPaused)) {
        voicePlayer.currentPositionMs
    } else {
        voiceRecorder.previewDurationMs
    }

    Row(
        modifier = modifier
            .height(46.dp)
            .glassPillSurface(
                shape = ComposerPillShape,
                backdrop = backdrop,
            )
            .clip(ComposerPillShape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable {
                    if (voicePlayer.isPreviewMode) voicePlayer.stop()
                    voiceRecorder.discardToReady()
                },
            contentAlignment = Alignment.Center,
        ) {
            VoiceTrashIcon(tint = Color(0xFFEF4444), modifier = Modifier.size(17.dp))
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .clip(ComposerVoicePreviewPillShape)
                .background(MiuixTheme.colorScheme.primary)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.onPrimary)
                    .clickable(enabled = previewFile != null) {
                        previewFile?.let { f ->
                            voicePlayer.togglePreview(f, scope) { err ->
                                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isPreviewPlaying) {
                    VoicePauseBarsIcon(
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(11.dp),
                    )
                } else {
                    VoicePlayTriangleIcon(
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 1.dp).size(11.dp),
                    )
                }
            }
            VoiceWaveformSeekBar(
                waveform = voiceRecorder.previewWaveform,
                progress = previewProgress,
                playedColor = MiuixTheme.colorScheme.onPrimary,
                unplayedColor = MiuixTheme.colorScheme.onPrimary.copy(alpha = 0.42f),
                enabled = previewFile != null,
                onSeek = { frac ->
                    previewFile?.let { f ->
                        voicePlayer.seekPreview(f, frac, scope) { err ->
                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            )
            Text(
                text = VoiceWaveformCodec.formatVoiceDuration(previewTimeMs),
                fontSize = 11.5.sp,
                color = MiuixTheme.colorScheme.onPrimary,
                maxLines = 1,
            )
        }

        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                .clickable {
                    if (voicePlayer.isPreviewMode) voicePlayer.stop()
                    voiceRecorder.resume().onFailure { err ->
                        Toast.makeText(context, err.message ?: "无法继续录音", Toast.LENGTH_SHORT).show()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            VoiceMicIcon(tint = MiuixTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ComposerDraftTextField(
    store: AppStore,
    roomId: Long,
    chatFontSizeSp: Float,
    effectiveComposerMarkdownEnabled: Boolean,
    onMarkdownPasteDetected: (String) -> Unit,
    onPasteText: (pastedText: String, fullDraft: String) -> Unit,
    hasPendingAttachments: Boolean,
    inputFocusRequester: FocusRequester,
    transitionController: MessageEnterTransitionController,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onInputFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val draft by remember(store, roomId) {
        derivedStateOf { store.draftFor(roomId) }
    }
    val externalDraftRevision by remember(store, roomId) {
        derivedStateOf { store.externalDraftRevisionFor(roomId) }
    }
    val enterToSend by remember(store) {
        derivedStateOf { store.prefsState.enterToSend }
    }
    val composerPlaceholder by remember(store) {
        derivedStateOf { store.prefsState.effectiveComposerPlaceholder }
    }
    val body1 = MiuixTheme.textStyles.body1
    val onSurface = MiuixTheme.colorScheme.onSurface
    val primary = MiuixTheme.colorScheme.primary
    val onBackgroundVariant = MiuixTheme.colorScheme.onBackgroundVariant
    val isDarkTheme = LocalChatColors.current.isDark
    val placeholderColor = onBackgroundVariant.copy(alpha = 0.6f)
    val textStyle = remember(body1, onSurface, chatFontSizeSp) {
        body1.copy(color = onSurface, fontSize = chatFontSizeSp.sp)
    }
    val placeholderStyle = remember(body1, chatFontSizeSp) {
        body1.copy(fontSize = chatFontSizeSp.sp)
    }
    val composerMarkdownStyle = remember(onSurface, primary, onBackgroundVariant, isDarkTheme, chatFontSizeSp) {
        ComposerMarkdownVisualStyle(
            textColor = onSurface,
            accentColor = primary,
            secondaryTextColor = onBackgroundVariant,
            codeTextColor = onSurface,
            codeBackgroundColor = onSurface.copy(alpha = if (isDarkTheme) 0.14f else 0.08f),
            highlightBackgroundColor = if (isDarkTheme) Color(0x52FACC15) else Color(0x70FEF08A),
            spoilerTextColor = onSurface.copy(alpha = if (isDarkTheme) 0.56f else 0.48f),
            spoilerBackgroundColor = onSurface.copy(alpha = if (isDarkTheme) 0.24f else 0.18f),
            quoteTextColor = onSurface.copy(alpha = 0.78f),
            quotePrefixColor = primary.copy(alpha = 0.78f),
            headingColor = onSurface,
            mathColor = primary,
            syntaxMarkerColor = onSurface.copy(alpha = 0.42f),
            baseFontSizeSp = chatFontSizeSp,
        )
    }
    val composerOutputTransformation = remember(effectiveComposerMarkdownEnabled, composerMarkdownStyle) {
        if (effectiveComposerMarkdownEnabled) {
            ComposerMarkdownOutputTransformation(composerMarkdownStyle)
        } else {
            null
        }
    }
    val cursorBrush = remember(primary) { SolidColor(primary) }
    val keyboardOptions = remember(enterToSend) {
        KeyboardOptions(imeAction = if (enterToSend) ImeAction.Send else ImeAction.Default)
    }
    val currentOnDraftChange by rememberUpdatedState(onDraftChange)
    val currentOnSend by rememberUpdatedState(onSend)
    val currentHasPendingAttachments by rememberUpdatedState(hasPendingAttachments)
    val currentEnterToSend by rememberUpdatedState(enterToSend)
    val currentComposerMarkdownEnabled by rememberUpdatedState(effectiveComposerMarkdownEnabled)
    val currentOnMarkdownPasteDetected by rememberUpdatedState(onMarkdownPasteDetected)
    val currentOnPasteText by rememberUpdatedState(onPasteText)

    val textFieldState = remember(roomId) {
        val initial = store.draftFor(roomId)
        TextFieldState(initialText = initial, initialSelection = TextRange(initial.length))
    }
    val textScrollState = rememberScrollState()
    var textLayoutResult by remember(roomId) { mutableStateOf<TextLayoutResult?>(null) }
    val rawFieldText = textFieldState.text.toString()
    val cachedMarkdownPlan = remember(rawFieldText, effectiveComposerMarkdownEnabled, composerMarkdownStyle) {
        if (effectiveComposerMarkdownEnabled && rawFieldText.isNotEmpty()) {
            ComposerMarkdownTransformer.buildPlan(rawFieldText, composerMarkdownStyle)
        } else {
            null
        }
    }
    val composerInputTransformation: InputTransformation? = remember(
        effectiveComposerMarkdownEnabled,
        enterToSend,
        textFieldState,
    ) {
        if (!effectiveComposerMarkdownEnabled) {
            null
        } else {
            val deletionAndPaste = ComposerMarkdownInputTransformation(
                hasActiveComposition = { textFieldState.composition != null },
                onMarkdownPasteDetected = { pasted -> currentOnMarkdownPasteDetected(pasted) },
            )
            if (!enterToSend) {
                deletionAndPaste.then(
                    AndroidSmartNewlineInputTransformation(
                        hasActiveComposition = { textFieldState.composition != null },
                    ),
                )
            } else {
                deletionAndPaste
            }
        }
    }
    val syncState = remember(roomId) {
        object {
            var lastSyncedText: String = store.draftFor(roomId)
        }
    }

    fun triggerSendAndSyncClear() {
        val currentText = textFieldState.text.toString()
        if (currentText != store.draftFor(roomId) && currentText.isNotEmpty()) {
            store.updateDraft(roomId, currentText)
        }
        if (store.draftFor(roomId).isNotBlank() || currentHasPendingAttachments) {
            currentOnSend()
            val afterDraft = store.draftFor(roomId)
            syncState.lastSyncedText = afterDraft
            if (textFieldState.text.toString() != afterDraft) {
                textFieldState.setTextAndPlaceCursorAtEnd(afterDraft)
            }
        }
    }

    LaunchedEffect(roomId, textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .distinctUntilChanged()
            .collect { currentText ->
                if (currentText == syncState.lastSyncedText) return@collect
                val recentlyCleared = store.recentlyClearedDraftFor(roomId)
                if (recentlyCleared != null && shouldSuppressPostSendImeEcho(
                        lastSyncedText = store.draftFor(roomId),
                        candidateText = currentText,
                        lastSentText = recentlyCleared.text,
                        elapsedSinceSendMs = System.currentTimeMillis() - recentlyCleared.clearedAtMs,
                    )
                ) {
                    syncState.lastSyncedText = ""
                    textFieldState.setTextAndPlaceCursorAtEnd("")
                    return@collect
                }
                val prevSyncedText = syncState.lastSyncedText
                if (!currentComposerMarkdownEnabled && textFieldState.composition == null) {
                    val inserted = extractAndroidInsertedSlice(prevSyncedText, currentText)
                    if (inserted != null &&
                        inserted.length >= 2 &&
                        MessageMarkdownParser.hasMarkdownSyntax(inserted)
                    ) {
                        currentOnPasteText(inserted, currentText)
                    }
                }
                currentOnDraftChange(currentText)
                val resolvedDraft = store.draftFor(roomId)
                syncState.lastSyncedText = resolvedDraft
                if (textFieldState.text.toString() != resolvedDraft) {
                    textFieldState.setTextAndPlaceCursorAtEnd(resolvedDraft)
                }
            }
    }

    LaunchedEffect(roomId, draft, externalDraftRevision) {
        val currentText = textFieldState.text.toString()
        if (draft == currentText) {
            syncState.lastSyncedText = draft
            return@LaunchedEffect
        }
        if (draft.isEmpty() || draft != syncState.lastSyncedText) {
            syncState.lastSyncedText = draft
            textFieldState.setTextAndPlaceCursorAtEnd(draft)
        }
    }

    val keyboardActionHandler = remember(store, roomId, textFieldState) {
        KeyboardActionHandler {
            if (currentEnterToSend) {
                triggerSendAndSyncClear()
            }
        }
    }
    BoxWithConstraints(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        val configuration = LocalConfiguration.current
        val availableHeight = maxHeight
            .takeIf { it.value.isFinite() && it > 0.dp }
            ?: configuration.screenHeightDp.dp
        val lineHeight = with(LocalDensity.current) {
            textStyle.lineHeight.takeIf { it.isSp }?.toDp()
                ?: (chatFontSizeSp * 1.38f).sp.toDp()
        }
        val collapsedMaxHeight = lineHeight * COMPOSER_EXPANSION_TRIGGER_LINES + 2.dp
        var layoutLineCount by remember(roomId) { mutableIntStateOf(1) }
        val isExpanded = layoutLineCount > COMPOSER_EXPANSION_TRIGGER_LINES
        val maxTextFieldHeight = if (isExpanded) {
            availableHeight
        } else {
            collapsedMaxHeight
        }
        val isFieldEmpty by remember(textFieldState) {
            derivedStateOf { textFieldState.text.isEmpty() }
        }
        AndroidComposerTextToolbarHost(
            textFieldState = textFieldState,
            composerMarkdownEnabled = effectiveComposerMarkdownEnabled,
            onSyncDraft = { updated ->
                syncState.lastSyncedText = updated
                store.updateDraft(roomId, updated)
            },
            onPasteText = { pastedText, fullDraft ->
                currentOnPasteText(pastedText, fullDraft)
            },
        ) {
            BasicTextField(
                state = textFieldState,
                inputTransformation = composerInputTransformation,
                scrollState = textScrollState,
                lineLimits = TextFieldLineLimits.MultiLine(
                    minHeightInLines = 1,
                    maxHeightInLines = Int.MAX_VALUE,
                ),
                onTextLayout = { getResult ->
                    val layout = getResult()
                    if (textLayoutResult !== layout) {
                        textLayoutResult = layout
                    }
                    val nextLineCount = layout?.lineCount?.coerceAtLeast(1) ?: 1
                    if (layoutLineCount != nextLineCount) {
                        layoutLineCount = nextLineCount
                    }
                },
                textStyle = textStyle,
                cursorBrush = cursorBrush,
                outputTransformation = composerOutputTransformation,
                keyboardOptions = keyboardOptions,
                onKeyboardAction = keyboardActionHandler,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxTextFieldHeight)
                    .focusRequester(inputFocusRequester)
                    .onGloballyPositioned { transitionController.updateInputFieldRect(it) }
                    .graphicsLayer { alpha = transitionController.composerFieldAlpha }
                    .onPreviewKeyEvent { keyEvent ->
                        val isPlainOrShift = !keyEvent.isCtrlPressed &&
                            !keyEvent.isAltPressed &&
                            !keyEvent.isMetaPressed
                        if (keyEvent.type == KeyEventType.KeyDown &&
                            keyEvent.key == Key.Backspace &&
                            isPlainOrShift &&
                            !keyEvent.isShiftPressed &&
                            tryHandleAndroidCollapsedBackspaceAtVisualStart(
                                textFieldState = textFieldState,
                                composerMarkdownEnabled = currentComposerMarkdownEnabled,
                            )
                        ) {
                            val updated = textFieldState.text.toString()
                            syncState.lastSyncedText = updated
                            store.updateDraft(roomId, updated)
                            true
                        } else if (keyEvent.type == KeyEventType.KeyDown &&
                            (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) &&
                            isPlainOrShift &&
                            ((!currentEnterToSend && !keyEvent.isShiftPressed) ||
                                (currentEnterToSend && keyEvent.isShiftPressed)) &&
                            tryHandleAndroidComposerSmartNewline(
                                textFieldState = textFieldState,
                                composerMarkdownEnabled = currentComposerMarkdownEnabled,
                            )
                        ) {
                            val updated = textFieldState.text.toString()
                            syncState.lastSyncedText = updated
                            store.updateDraft(roomId, updated)
                            true
                        } else if (currentEnterToSend &&
                            keyEvent.type == KeyEventType.KeyDown &&
                            (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) &&
                            isPlainOrShift &&
                            !keyEvent.isShiftPressed
                        ) {
                            triggerSendAndSyncClear()
                            true
                        } else {
                            false
                        }
                    }
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused) {
                            onInputFocused()
                        }
                    },
                decorator = TextFieldDecorator { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .composerMarkdownCanvasDecoration(
                                plan = cachedMarkdownPlan,
                                textLayoutResult = textLayoutResult,
                                scrollState = textScrollState,
                                style = composerMarkdownStyle,
                            ),
                    ) {
                        if (isFieldEmpty) {
                            Text(
                                text = composerPlaceholder,
                                style = placeholderStyle,
                                color = placeholderColor,
                            )
                        }
                        inner()
                    }
                },
            )
        }
    }
}

internal fun extractAndroidInsertedSlice(
    before: String,
    after: String,
): String? {
    if (after.length <= before.length) return null
    var prefix = 0
    val minLen = minOf(before.length, after.length)
    while (prefix < minLen && before[prefix] == after[prefix]) {
        prefix++
    }
    var suffix = 0
    val maxSuffix = minLen - prefix
    while (suffix < maxSuffix &&
        before[before.length - 1 - suffix] == after[after.length - 1 - suffix]
    ) {
        suffix++
    }
    val insertedEnd = after.length - suffix
    return if (insertedEnd > prefix) after.substring(prefix, insertedEnd) else null
}

internal fun tryHandleAndroidComposerSmartNewline(
    textFieldState: TextFieldState,
    composerMarkdownEnabled: Boolean,
): Boolean {
    if (!composerMarkdownEnabled) return false
    if (textFieldState.composition != null) return false
    val sel = textFieldState.selection
    if (!sel.collapsed) return false
    val currentText = textFieldState.text.toString()
    val result = ComposerMarkdownEditingEngine.handleNewline(
        text = currentText,
        caret = sel.start,
    ) ?: return false
    var prefixLen = 0
    val minLen = minOf(currentText.length, result.text.length)
    while (prefixLen < minLen && currentText[prefixLen] == result.text[prefixLen]) {
        prefixLen++
    }
    var suffixLen = 0
    val maxSuffix = minLen - prefixLen
    while (suffixLen < maxSuffix &&
        currentText[currentText.length - 1 - suffixLen] == result.text[result.text.length - 1 - suffixLen]
    ) {
        suffixLen++
    }
    textFieldState.edit {
        val replaceEnd = (length - suffixLen).coerceIn(prefixLen, length)
        val replacementEnd = (result.text.length - suffixLen).coerceIn(prefixLen, result.text.length)
        if (prefixLen != replaceEnd || prefixLen != replacementEnd) {
            replace(prefixLen, replaceEnd, result.text.substring(prefixLen, replacementEnd))
        }
        selection = TextRange(
            result.selectionStart.coerceIn(0, length),
            result.selectionEnd.coerceIn(0, length),
        )
    }
    return true
}

@Immutable
private class AndroidSmartNewlineInputTransformation(
    private val hasActiveComposition: () -> Boolean,
) : InputTransformation {

    @OptIn(ExperimentalFoundationApi::class)
    override fun TextFieldBuffer.transformInput() {
        if (hasActiveComposition()) return
        if (changes.changeCount != 1) return
        val origRange = changes.getOriginalRange(0)
        val newRange = changes.getRange(0)
        if (!origRange.collapsed || !originalSelection.collapsed) return
        if (newRange.length != 1 || charAt(newRange.min) != '\n') return
        val beforeText = originalText.toString()
        val result = ComposerMarkdownEditingEngine.handleNewline(
            text = beforeText,
            caret = origRange.min,
        ) ?: return
        val current = asCharSequence().toString()
        if (result.text != current) {
            var prefix = 0
            val minLen = minOf(current.length, result.text.length)
            while (prefix < minLen && current[prefix] == result.text[prefix]) prefix++
            var suffix = 0
            while (suffix < (minLen - prefix) &&
                current[current.length - 1 - suffix] == result.text[result.text.length - 1 - suffix]
            ) {
                suffix++
            }
            replace(
                prefix,
                current.length - suffix,
                result.text.substring(prefix, result.text.length - suffix),
            )
        }
        selection = TextRange(
            result.selectionStart.coerceIn(0, length),
            result.selectionEnd.coerceIn(0, length),
        )
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is AndroidSmartNewlineInputTransformation && hasActiveComposition == other.hasActiveComposition)

    override fun hashCode(): Int = hasActiveComposition.hashCode()
}

internal fun tryHandleAndroidCollapsedBackspaceAtVisualStart(
    textFieldState: TextFieldState,
    composerMarkdownEnabled: Boolean,
): Boolean {
    if (!composerMarkdownEnabled) return false
    if (textFieldState.composition != null) return false
    val sel = textFieldState.selection
    if (!sel.collapsed || sel.start <= 0) return false
    val currentText = textFieldState.text.toString()
    val result = ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart(
        text = currentText,
        caret = sel.start,
    ) ?: return false
    var prefixLen = 0
    val minLen = minOf(currentText.length, result.text.length)
    while (prefixLen < minLen && currentText[prefixLen] == result.text[prefixLen]) {
        prefixLen++
    }
    var suffixLen = 0
    val maxSuffix = minLen - prefixLen
    while (suffixLen < maxSuffix &&
        currentText[currentText.length - 1 - suffixLen] == result.text[result.text.length - 1 - suffixLen]
    ) {
        suffixLen++
    }
    textFieldState.edit {
        val replaceEnd = (length - suffixLen).coerceIn(prefixLen, length)
        val replacementEnd = (result.text.length - suffixLen).coerceIn(prefixLen, result.text.length)
        if (prefixLen != replaceEnd || prefixLen != replacementEnd) {
            replace(prefixLen, replaceEnd, result.text.substring(prefixLen, replacementEnd))
        }
        selection = TextRange(
            result.selectionStart.coerceIn(0, length),
            result.selectionEnd.coerceIn(0, length),
        )
    }
    return true
}

internal fun applyAndroidComposerPanelBackspace(
    draft: String,
    composerMarkdownEnabled: Boolean,
): String {
    if (draft.isEmpty()) return draft
    val afterTokenDelete = deleteLastComposerToken(draft)
    if (!composerMarkdownEnabled || afterTokenDelete.length >= draft.length) {
        return afterTokenDelete
    }
    val transformed = ComposerMarkdownDeletionEngine.transformDeletion(
        beforeText = draft,
        beforeSelectionStart = draft.length,
        beforeSelectionEnd = draft.length,
        deletedStart = afterTokenDelete.length,
        deletedEnd = draft.length,
    )
    return transformed?.text ?: afterTokenDelete
}

@Composable
private fun ComposerHoldMicOverlaySlot(
    voiceRecorder: VoiceRecorderController,
    showOverlay: Boolean,
    dragUpFraction: Float,
    cancelHighlight: Boolean,
    backdrop: LayerBackdrop?,
) {
    if (showOverlay) {
        VoiceMicHoldOverlay(
            amplitude = voiceRecorder.currentAmplitude,
            dragUpFraction = dragUpFraction,
            backdrop = backdrop,
            cancelHighlight = cancelHighlight,
        )
    } else {
        Box(
            modifier = Modifier
                .size(46.dp)
                .glassPillSurface(
                    shape = CircleShape,
                    backdrop = backdrop,
                    accentTint = MiuixTheme.colorScheme.primary.copy(
                        alpha = if (backdrop != null) 0.88f else 1f,
                    ),
                )
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            VoiceMicIcon(
                tint = MiuixTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ComposerSendActionButton(
    store: AppStore,
    roomId: Long,
    isVoiceSend: Boolean,
    hasPendingAttachments: Boolean,
    backdrop: LayerBackdrop?,
    transitionController: MessageEnterTransitionController,
    voicePlayer: VoicePlayerController,
    onSendVoiceRecord: () -> Unit,
    onSend: () -> Unit,
    onLongPressSend: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val hasDraft by remember(store, roomId) {
        derivedStateOf { store.draftFor(roomId).isNotBlank() }
    }
    val sendEnabled = isVoiceSend || hasPendingAttachments || hasDraft
    Box(
        modifier = Modifier
            .size(46.dp)
            .onGloballyPositioned { transitionController.updateSendButtonRect(it) }
            .glassPillSurface(
                shape = CircleShape,
                backdrop = backdrop,
                accentTint = if (sendEnabled) {
                    MiuixTheme.colorScheme.primary.copy(alpha = if (backdrop != null) 0.88f else 1f)
                } else {
                    null
                },
            )
            .clip(CircleShape)
            .combinedClickable(
                enabled = sendEnabled,
                onClick = {
                    if (isVoiceSend) {
                        if (voicePlayer.isPreviewMode) voicePlayer.stop()
                        onSendVoiceRecord()
                    } else {
                        onSend()
                    }
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPressSend()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MiuixIcons.Send,
            contentDescription = if (isVoiceSend) "发送语音" else "发送",
            tint = if (sendEnabled) {
                MiuixTheme.colorScheme.onPrimary
            } else {
                MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.7f)
            },
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ComposerInputRowSection(
    store: AppStore,
    roomId: Long,
    backdrop: LayerBackdrop?,
    chatFontSizeSp: Float,
    effectiveComposerMarkdownEnabled: Boolean,
    onMarkdownPasteDetected: (String) -> Unit,
    onPasteText: (pastedText: String, fullDraft: String) -> Unit,
    hasPendingAttachments: Boolean,
    showAttachPanel: Boolean,
    stickerPanelActiveIndicator: Boolean,
    emojiDropletState: DropletAdhesionState,
    attachDropletState: DropletAdhesionState,
    inputFocusRequester: FocusRequester,
    voiceRecorder: VoiceRecorderController,
    voicePlayer: VoicePlayerController,
    transitionController: MessageEnterTransitionController,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onLongPressSend: () -> Unit,
    onSendVoiceRecord: () -> Unit,
    onToggleStickerPanel: () -> Unit,
    onToggleAttachPanel: () -> Unit,
    onPickImage: () -> Unit,
    onInputFocused: () -> Unit,
    onBeginVoiceCapture: (VoiceRecordingMode) -> Boolean,
    inputBarDropletController: DropletAnchorBarController,
) {
    val recMode = voiceRecorder.mode

    var isHoldGestureActive by remember(roomId) { mutableStateOf(false) }
    var holdInCancelZone by remember(roomId) { mutableStateOf(false) }
    var holdLockFraction by remember(roomId) { mutableFloatStateOf(0f) }
    var showHoldOverlay by remember(roomId) { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val exitZoneWidthPx = with(density) { 44.dp.toPx() }

    LaunchedEffect(isHoldGestureActive, roomId) {
        if (isHoldGestureActive) {
            delay(150L)
            showHoldOverlay = true
        } else {
            showHoldOverlay = false
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(2f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        when (recMode) {
            VoiceRecordingMode.READY,
            VoiceRecordingMode.HOLD_RECORDING -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .glassPillSurface(
                            shape = ComposerPillShape,
                            backdrop = backdrop,
                        )
                        .clip(ComposerPillShape),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .voiceStandbyPressGesture(
                                key = roomId,
                                mode = recMode,
                                shouldIgnoreDown = { pos ->
                                    recMode == VoiceRecordingMode.READY && pos.x < exitZoneWidthPx
                                },
                                onBeginHoldCapture = { onBeginVoiceCapture(VoiceRecordingMode.HOLD_RECORDING) },
                                onLock = { voiceRecorder.lock() },
                                onDiscardToReady = { voiceRecorder.discardToReady() },
                                onSend = {
                                    if (voicePlayer.isPreviewMode) voicePlayer.stop()
                                    onSendVoiceRecord()
                                },
                                onHoldStateChanged = { active, inCancel, _, lockFrac ->
                                    isHoldGestureActive = active
                                    holdInCancelZone = inCancel
                                    holdLockFraction = lockFrac
                                },
                                onLockedByDrag = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (recMode == VoiceRecordingMode.READY) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VoiceMicIcon(
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "点击或长按开始录音",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        } else {
                            ComposerHoldRecordingContent(
                                voiceRecorder = voiceRecorder,
                                holdInCancelZone = holdInCancelZone,
                            )
                        }
                    }

                    if (recMode == VoiceRecordingMode.READY) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 7.dp)
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (voicePlayer.isPreviewMode) voicePlayer.stop()
                                    voiceRecorder.cancel()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Close,
                                contentDescription = "退出录音",
                                tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            VoiceRecordingMode.LOCKED -> {
                ComposerLockedRecordingRow(
                    voiceRecorder = voiceRecorder,
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                )
            }

            VoiceRecordingMode.PAUSED_PREVIEW -> {
                ComposerPausedPreviewRow(
                    voiceRecorder = voiceRecorder,
                    voicePlayer = voicePlayer,
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                )
            }

            VoiceRecordingMode.IDLE -> {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .onGloballyPositioned { transitionController.updateInputPillRect(it) }
                        .dropletAnchorBar(inputBarDropletController)
                        .glassPillSurface(
                            shape = ComposerPillShape,
                            backdrop = backdrop,
                        )
                        .clip(ComposerPillShape)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    IconButton(
                        onClick = onToggleStickerPanel,
                        modifier = Modifier
                            .size(38.dp)
                            .dropletAnchorButton(emojiDropletState),
                    ) {
                        val iconModifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                if (!emojiDropletState.dropletEnabled) {
                                    scaleX = 1f
                                    scaleY = 1f
                                    rotationZ = 0f
                                    return@graphicsLayer
                                }
                                val snap = emojiDropletState.frame
                                val sc = 1f + snap.p.coerceIn(0f, 1f) * 0.05f
                                scaleX = sc
                                scaleY = sc
                                rotationZ = snap.iconAnim.coerceIn(-14f, 14f)
                            }
                        if (stickerPanelActiveIndicator) {
                            ComposerKeyboardIcon(
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = iconModifier,
                            )
                        } else {
                            ComposerSmileyIcon(
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = iconModifier,
                            )
                        }
                    }
                    ComposerDraftTextField(
                        store = store,
                        roomId = roomId,
                        chatFontSizeSp = chatFontSizeSp,
                        effectiveComposerMarkdownEnabled = effectiveComposerMarkdownEnabled,
                        onMarkdownPasteDetected = onMarkdownPasteDetected,
                        onPasteText = onPasteText,
                        hasPendingAttachments = hasPendingAttachments,
                        inputFocusRequester = inputFocusRequester,
                        transitionController = transitionController,
                        onDraftChange = onDraftChange,
                        onSend = onSend,
                        onInputFocused = onInputFocused,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onPickImage,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Image,
                            contentDescription = "相册",
                            tint = if (hasPendingAttachments) {
                                MiuixTheme.colorScheme.primary
                            } else {
                                MiuixTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    val attachIconTint by animateColorAsState(
                        targetValue = if (showAttachPanel) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                        animationSpec = tween(160),
                        label = "android_attach_plus_tint",
                    )
                    IconButton(
                        onClick = onToggleAttachPanel,
                        modifier = Modifier
                            .size(38.dp)
                            .dropletAnchorButton(attachDropletState),
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Add,
                            contentDescription = if (showAttachPanel) "收起更多" else "显示更多",
                            tint = attachIconTint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer { rotationZ = attachDropletState.iconRotationDeg },
                        )
                    }
                }
            }
        }

        if (recMode == VoiceRecordingMode.READY || recMode == VoiceRecordingMode.HOLD_RECORDING || isHoldGestureActive) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .onGloballyPositioned { transitionController.updateSendButtonRect(it) }
                    .voiceStandbyPressGesture(
                        key = roomId,
                        mode = recMode,
                        onBeginHoldCapture = { onBeginVoiceCapture(VoiceRecordingMode.HOLD_RECORDING) },
                        onLock = { voiceRecorder.lock() },
                        onDiscardToReady = { voiceRecorder.discardToReady() },
                        onSend = {
                            if (voicePlayer.isPreviewMode) voicePlayer.stop()
                            onSendVoiceRecord()
                        },
                        onHoldStateChanged = { active, inCancel, _, lockFrac ->
                            isHoldGestureActive = active
                            holdInCancelZone = inCancel
                            holdLockFraction = lockFrac
                        },
                        onLockedByDrag = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                ComposerHoldMicOverlaySlot(
                    voiceRecorder = voiceRecorder,
                    showOverlay = recMode == VoiceRecordingMode.HOLD_RECORDING && showHoldOverlay,
                    dragUpFraction = holdLockFraction,
                    cancelHighlight = holdInCancelZone,
                    backdrop = backdrop,
                )
            }
        } else {
            val isVoiceSend = recMode == VoiceRecordingMode.LOCKED ||
                recMode == VoiceRecordingMode.PAUSED_PREVIEW
            ComposerSendActionButton(
                store = store,
                roomId = roomId,
                isVoiceSend = isVoiceSend,
                hasPendingAttachments = hasPendingAttachments,
                backdrop = backdrop,
                transitionController = transitionController,
                voicePlayer = voicePlayer,
                onSendVoiceRecord = onSendVoiceRecord,
                onSend = onSend,
                onLongPressSend = onLongPressSend,
            )
        }
    }
}

@Composable
private fun ComposerActionChip(
    label: String,
    textColor: Color = MiuixTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = textColor,
        )
    }
}

@Composable
private fun ComposerOriginalToggleChip(
    label: String,
    checked: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (checked) {
                    MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(13.dp)
                .clip(CircleShape)
                .border(
                    width = 1.2.dp,
                    color = if (checked) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    shape = CircleShape,
                )
                .background(if (checked) MiuixTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Text(
                    text = "✓",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onPrimary,
                )
            }
        }
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (checked) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
        )
    }
}

@Composable
private fun AndroidMultiSelectToHereOverlay(
    roomId: Long,
    listState: LazyListState,
    reverseLayout: Boolean,
    displayedMessagesState: State<List<Message>>,
    selectedMessageIds: MutableMap<String, Boolean>,
    bottomOffset: Int,
    bottomSystemInsets: WindowInsets,
    lineOffsetAboveBarDp: Dp,
    backdrop: LayerBackdrop?,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentBottomOffsetState = rememberUpdatedState(bottomOffset)
    val currentLineOffsetAboveBarDpState = rememberUpdatedState(lineOffsetAboveBarDp)

    val cutoffIndexState = remember(roomId, listState, reverseLayout, bottomSystemInsets, density) {
        derivedStateOf {
            val messages = displayedMessagesState.value
            if (messages.isEmpty()) {
                -1
            } else {
                val lineFromBottomPx = bottomSystemInsets.getBottom(density) +
                    with(density) { currentLineOffsetAboveBarDpState.value.roundToPx() }
                MultiSelectRangePolicy.resolveCutoffIndexFromLayout(
                    layoutInfo = listState.layoutInfo,
                    messageCount = messages.size,
                    bottomOffset = currentBottomOffsetState.value,
                    lineFromContainerBottomPx = lineFromBottomPx,
                    reverseLayout = reverseLayout,
                )
            }
        }
    }

    val planState = remember(roomId, cutoffIndexState, selectedMessageIds) {
        derivedStateOf {
            MultiSelectRangePolicy.resolvePlan(
                messages = displayedMessagesState.value,
                cutoffIndex = cutoffIndexState.value,
                currentSelectedCount = selectedMessageIds.size,
                isSelected = { selectedMessageIds.containsKey(it) },
            )
        }
    }

    val plan = planState.value
    var lastCount by remember(roomId) { mutableIntStateOf(0) }
    if (plan != null) {
        lastCount = plan.totalSelectedCountAfterApply
    }

    val accent = MiuixTheme.colorScheme.primary
    val lineColor = accent.copy(alpha = if (isDarkTheme) 0.72f else 0.58f)
    val lineBackingColor = if (isDarkTheme) {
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
            ) {
                val pillShape = CircleShape
                Row(
                    modifier = Modifier
                        .glassPillSurface(
                            shape = pillShape,
                            backdrop = backdrop,
                        )
                        .clip(pillShape)
                        .border(
                            width = 0.75.dp,
                            color = accent.copy(alpha = if (isDarkTheme) 0.42f else 0.30f),
                            shape = pillShape,
                        )
                        .clickable(enabled = plan != null) {
                            val currentPlan = planState.value ?: return@clickable
                            val idsToAdd = MultiSelectRangePolicy.collectRangeIdsToSelect(
                                messages = displayedMessagesState.value,
                                anchorIndex = currentPlan.anchorIndex,
                                cutoffIndex = currentPlan.cutoffIndex,
                                isSelected = { selectedMessageIds.containsKey(it) },
                            )
                            if (idsToAdd.isNotEmpty()) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                for (id in idsToAdd) {
                                    selectedMessageIds[id] = true
                                }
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
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiSelectBottomBar(
    selectedCount: Int,
    backdrop: LayerBackdrop? = null,
    quoteEnabled: Boolean = false,
    allowMergedForward: Boolean = true,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onMergedForward: () -> Unit,
    onScreenshot: () -> Unit,
    onQuote: () -> Unit = {},
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    val pillShape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .glassPillSurface(
                    shape = pillShape,
                    backdrop = backdrop,
                )
                .clip(pillShape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "已选 $selectedCount 条",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            ) {
                ComposerActionChip("截图") {
                    if (selectedCount > 0) onScreenshot()
                }
                if (quoteEnabled) {
                    ComposerActionChip("Quote") {
                        if (selectedCount > 0) onQuote()
                    }
                }
                ComposerActionChip("复制") {
                    if (selectedCount > 0) onCopy()
                }
                ComposerActionChip("转发") {
                    if (selectedCount > 0) onForward()
                }
                if (allowMergedForward) {
                    ComposerActionChip("合并转发") {
                        if (selectedCount > 0) onMergedForward()
                    }
                }
                ComposerActionChip("删除", textColor = MiuixTheme.colorScheme.error) {
                    if (selectedCount > 0) onDelete()
                }
                ComposerActionChip("取消", onClick = onCancel)
            }
        }
    }
}

private fun filterActiveMentions(draft: String, pendingMentions: List<AtMention>): List<AtMention> =
    pendingMentions
        .filter { draft.contains(it.text) }
        .distinctBy { it.isAll to (it.userId ?: 0L) }

internal fun openExternalUrl(context: android.content.Context, rawUrl: String) {
    val clean = rawUrl.trim()
    if (clean.isEmpty()) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean))
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "无法打开链接：$clean", Toast.LENGTH_SHORT).show()
    }
}

internal fun queryDisplayNameAndSize(context: android.content.Context, uri: Uri): Pair<String, Long> {
    var name = "upload_${System.currentTimeMillis()}"
    var size = 0L
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                }
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    size = cursor.getLong(sizeIdx)
                }
            }
        }
    return name to size
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatJumpFab(
    visible: Boolean,
    badgeText: String?,
    pointsUp: Boolean,
    backdrop: LayerBackdrop?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val arrowRotationState = animateFloatAsState(
        targetValue = if (pointsUp) 180f else 0f,
        label = "jumpChevronRotation",
    )
    val chevronColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.9f)

    Box(modifier = modifier) {
        androidx.compose.animation.AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
        ) {
            Box(
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 11.dp)
                        .size(46.dp)
                        .glassPillSurface(
                            shape = CircleShape,
                            backdrop = backdrop,
                        )
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = onTap,
                            onLongClick = onLongPress,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 16.dp, height = 9.dp)
                            .graphicsLayer { rotationZ = arrowRotationState.value }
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

                if (badgeText != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .defaultMinSize(minWidth = 24.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.primary)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private val ANDROID_BOTTOM_CHROME_KEYS: Set<Any> = setOf("bottom_anchor", "load_newer")

private class DetachedViewportAnchorTracker {
    var wasAnchoredOnBottomChrome: Boolean = false
    var lastRealAnchorMsgId: String? = null
    var lastRealAnchorScrollOffset: Int = 0

    fun reset() {
        wasAnchoredOnBottomChrome = false
        lastRealAnchorMsgId = null
        lastRealAnchorScrollOffset = 0
    }
}

private data class DetachedAnchorSnapshot(
    val onBottomChrome: Boolean,
    val anchorMsgId: String?,
    val scrollOffset: Int,
)

private data class MessageRowLayoutMeta(
    val showDateHeader: Boolean,
    val dateLabel: String,
    val grouping: MessageBubbleGrouping,
)

private data class ViewportTick(
    val oldestVis: Int,
    val newestVis: Int,
    val total: Int,
    val atBottom: Boolean,
    val isProgrammatic: Boolean,
    val hasMoreNewer: Boolean,
    val shouldLoadOlder: Boolean,
    val shouldLoadNewer: Boolean,
)

private fun computeNewestVisibleChronoIndex(
    layoutInfo: LazyListLayoutInfo,
    messageCount: Int,
    bottomOffset: Int,
): Int {
    if (messageCount <= 0) return -1
    val maxIdx = bottomOffset + messageCount
    val items = layoutInfo.visibleItemsInfo
    for (i in items.indices) {
        val idx = items[i].index
        if (idx >= bottomOffset && idx < maxIdx) {
            return MessageWindowReducer.listToChronoIndex(idx, messageCount, bottomOffset)
                .coerceIn(0, messageCount - 1)
        }
    }
    return -1
}

private fun computeNewestVisibleChronoIndex(
    listState: LazyListState,
    messageCount: Int,
    bottomOffset: Int,
): Int = computeNewestVisibleChronoIndex(listState.layoutInfo, messageCount, bottomOffset)

private fun computeOldestVisibleChronoIndex(
    layoutInfo: LazyListLayoutInfo,
    firstVisibleItemIndex: Int,
    messageCount: Int,
    bottomOffset: Int,
): Int {
    if (messageCount <= 0) return 0
    val maxIdx = bottomOffset + messageCount
    val items = layoutInfo.visibleItemsInfo
    val viewportEnd = layoutInfo.viewportEndOffset
    var lastMsgItemIdx = -1
    var topFullyContainedIdx = -1
    for (i in items.lastIndex downTo 0) {
        val item = items[i]
        val idx = item.index
        if (idx >= bottomOffset && idx < maxIdx) {
            if (lastMsgItemIdx < 0) {
                lastMsgItemIdx = idx
            }
            if (item.offset + item.size / 2 <= viewportEnd) {
                topFullyContainedIdx = idx
                break
            }
        }
    }
    val chosenIdx = if (topFullyContainedIdx >= 0) topFullyContainedIdx else lastMsgItemIdx
    return if (chosenIdx >= 0) {
        MessageWindowReducer.listToChronoIndex(chosenIdx, messageCount, bottomOffset)
            .coerceIn(0, messageCount - 1)
    } else {
        MessageWindowReducer.listToChronoIndex(firstVisibleItemIndex, messageCount, bottomOffset)
            .coerceIn(0, messageCount - 1)
    }
}

private fun computeOldestVisibleChronoIndex(
    listState: LazyListState,
    messageCount: Int,
    bottomOffset: Int,
): Int = computeOldestVisibleChronoIndex(
    layoutInfo = listState.layoutInfo,
    firstVisibleItemIndex = listState.firstVisibleItemIndex,
    messageCount = messageCount,
    bottomOffset = bottomOffset,
)

private fun computeIsAtBottom(
    listState: LazyListState,
    messageCount: Int,
    bottomOffset: Int,
    hasMoreNewer: Boolean,
): Boolean {
    if (hasMoreNewer) return false
    if (messageCount <= 0) return true
    val newestVis = computeNewestVisibleChronoIndex(listState, messageCount, bottomOffset)
    return newestVis >= messageCount - 2 && listState.firstVisibleItemIndex <= bottomOffset + 1
}

@Composable
private fun ChatFloatingDateOverlay(
    listState: LazyListState,
    displayedMessagesState: State<List<Message>>,
    bottomOffset: Int,
    enabled: Boolean,
    topPadding: Dp,
    backdrop: LayerBackdrop?,
    jumpPulseSeq: Int,
    onClick: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    val currentFloatingInfo by remember(listState, bottomOffset) {
        derivedStateOf {
            val msgs = displayedMessagesState.value
            if (msgs.isEmpty()) {
                "" to null
            } else {
                val oldestVis = computeOldestVisibleChronoIndex(listState, msgs.size, bottomOffset)
                val msg = msgs.getOrNull(oldestVis)
                val label = msg?.let { MessageDayLabelFormatter.formatLabel(it) }.orEmpty()
                val epochDay = msg?.let { MessageDayLabelFormatter.dayKey(it) }?.takeIf { it != Long.MIN_VALUE }
                label to epochDay
            }
        }
    }
    val currentFloatingDate = currentFloatingInfo.first
    val currentFloatingEpochDay = currentFloatingInfo.second
    var floatingDateVisible by remember { mutableStateOf(false) }
    var lastShownJumpSeq by remember { mutableIntStateOf(jumpPulseSeq) }
    LaunchedEffect(listState, enabled) {
        snapshotFlow {
            listState.isScrollInProgress to currentFloatingInfo.first
        }
            .distinctUntilChanged()
            .collectLatest { (scrolling, dateText) ->
                if (dateText.isBlank()) {
                    floatingDateVisible = false
                } else if (scrolling) {
                    floatingDateVisible = true
                } else if (floatingDateVisible) {
                    delay(1400L)
                    floatingDateVisible = false
                }
            }
    }
    LaunchedEffect(jumpPulseSeq, enabled) {
        if (enabled && jumpPulseSeq > lastShownJumpSeq) {
            lastShownJumpSeq = jumpPulseSeq
            withFrameNanos { }
            withFrameNanos { }
            if (currentFloatingInfo.first.isNotBlank()) {
                floatingDateVisible = true
                delay(1400L)
                if (!listState.isScrollInProgress) {
                    floatingDateVisible = false
                }
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = floatingDateVisible && currentFloatingDate.isNotBlank(),
        enter = fadeIn(tween(150)) + slideInVertically(tween(150)) { -it / 2 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 2 },
        modifier = modifier.padding(top = topPadding),
    ) {
        val pillModifier = if (backdrop != null) {
            Modifier
                .glassPillSurface(shape = CircleShape, backdrop = backdrop)
                .clip(CircleShape)
        } else {
            Modifier
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f))
                .border(0.75.dp, MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f), CircleShape)
        }
        Box(
            modifier = pillModifier
                .clickable {
                    floatingDateVisible = false
                    onClick(currentFloatingEpochDay)
                }
                .padding(horizontal = 13.dp, vertical = 5.dp),
        ) {
            Text(
                text = currentFloatingDate,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ChatJumpFabOverlay(
    listState: LazyListState,
    displayedMessagesState: State<List<Message>>,
    bottomOffset: Int,
    hasMoreNewer: Boolean,
    deferredIncomingCount: Int,
    jumpNavigator: ChatJumpNavigator,
    jumpStateVersionState: State<Int>,
    isSearchActive: Boolean,
    backdrop: LayerBackdrop?,
    enabled: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    val jumpStateVersion = jumpStateVersionState.value
    val showJumpButton by remember(
        listState,
        jumpNavigator,
        bottomOffset,
        jumpStateVersion,
        hasMoreNewer,
        deferredIncomingCount,
    ) {
        derivedStateOf {
            val msgs = displayedMessagesState.value
            if (msgs.isEmpty()) {
                false
            } else {
                val atBottom = computeIsAtBottom(listState, msgs.size, bottomOffset, hasMoreNewer)
                !atBottom ||
                    hasMoreNewer ||
                    jumpNavigator.hasJumpBack ||
                    jumpNavigator.unreadBelowCount > 0 ||
                    deferredIncomingCount > 0
            }
        }
    }
    val badgeText = remember(jumpNavigator, jumpStateVersion, isSearchActive, deferredIncomingCount) {
        if (isSearchActive) null else jumpNavigator.formatBadgeText(deferredIncomingCount)
    }
    val peekOrigin = remember(jumpNavigator, jumpStateVersion) { jumpNavigator.peekJumpOrigin() }
    val peekAnchorId = peekOrigin?.takeIf { !it.wasAtBottom }?.anchorMessageId
    val pointsUp by remember(listState, peekAnchorId, bottomOffset) {
        var cachedMsgsRef: List<Message>? = null
        var cachedTargetIdx = -1
        derivedStateOf {
            if (peekAnchorId == null) {
                false
            } else {
                val msgs = displayedMessagesState.value
                if (msgs !== cachedMsgsRef) {
                    cachedMsgsRef = msgs
                    cachedTargetIdx = msgs.indexOfFirst { it.id == peekAnchorId }
                }
                if (cachedTargetIdx >= 0) {
                    val oldestVis = computeOldestVisibleChronoIndex(listState, msgs.size, bottomOffset)
                    cachedTargetIdx < oldestVis
                } else {
                    false
                }
            }
        }
    }
    ChatJumpFab(
        visible = showJumpButton,
        badgeText = badgeText,
        pointsUp = pointsUp,
        backdrop = backdrop,
        onTap = onTap,
        onLongPress = onLongPress,
        modifier = modifier,
    )
}

@Composable
private fun ChatUnreadAboveBannerOverlay(
    listState: LazyListState,
    displayedMessagesState: State<List<Message>>,
    bottomOffset: Int,
    entryUnread: Pair<Int, String?>?,
    unreadTracker: UnreadAboveTracker,
    unreadTrackerVersionState: State<Int>,
    unreadTrackingReady: Boolean,
    isJumpingToUnread: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unreadTrackerVersion = unreadTrackerVersionState.value
    val remainingUnreadAbove by remember(
        listState,
        entryUnread,
        unreadTracker,
        unreadTrackerVersion,
        unreadTrackingReady,
        bottomOffset,
        enabled,
    ) {
        derivedStateOf {
            if (entryUnread == null || !enabled) {
                0
            } else if (!unreadTrackingReady) {
                if (unreadTracker.isDismissed) 0 else entryUnread.first
            } else {
                val msgs = displayedMessagesState.value
                val oldestVis = computeOldestVisibleChronoIndex(listState, msgs.size, bottomOffset)
                unreadTracker.peekRemaining(msgs, oldestVis)
            }
        }
    }
    val showUnreadBanner = (remainingUnreadAbove > 0 || isJumpingToUnread) && entryUnread != null && enabled
    val unreadBannerText = unreadTracker.formatBannerText(
        remainingCount = remainingUnreadAbove,
        isLoading = isJumpingToUnread,
    ).orEmpty()
    var lastUnreadBannerText by remember(unreadTracker) { mutableStateOf("") }
    if (unreadBannerText.isNotEmpty()) {
        lastUnreadBannerText = unreadBannerText
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = showUnreadBanner && unreadBannerText.isNotEmpty(),
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primary)
                .clickable(enabled = !isJumpingToUnread, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = lastUnreadBannerText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onPrimary,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatMentionJumpBannerOverlay(
    listState: LazyListState,
    displayedMessagesState: State<List<Message>>,
    bottomOffset: Int,
    hasMoreNewer: Boolean,
    mentionTracker: MentionJumpTracker,
    mentionTrackerVersionState: State<Int>,
    isJumpingToMention: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mentionTrackerVersion = mentionTrackerVersionState.value
    val hasPendingMentions = enabled && mentionTracker.hasPending
    val direction by remember(
        listState,
        mentionTracker,
        mentionTrackerVersion,
        bottomOffset,
        hasMoreNewer,
        hasPendingMentions,
    ) {
        derivedStateOf {
            if (!hasPendingMentions) {
                MentionJumpDirection.ABOVE
            } else {
                val msgs = displayedMessagesState.value
                val layoutInfo = listState.layoutInfo
                val oldestVis = computeOldestVisibleChronoIndex(
                    layoutInfo = layoutInfo,
                    firstVisibleItemIndex = listState.firstVisibleItemIndex,
                    messageCount = msgs.size,
                    bottomOffset = bottomOffset,
                )
                val newestVis = computeNewestVisibleChronoIndex(layoutInfo, msgs.size, bottomOffset)
                mentionTracker.resolveDirection(
                    displayedMessages = msgs,
                    firstVisibleMessageIndex = oldestVis,
                    lastVisibleMessageIndex = newestVis,
                    hasMoreNewer = hasMoreNewer,
                )
            }
        }
    }
    val bannerText = if (!enabled) {
        null
    } else {
        mentionTracker.formatBannerText(
            direction = direction,
            isLoading = isJumpingToMention,
        )
    }
    val showBanner = bannerText != null && enabled
    var lastBannerText by remember(mentionTracker) { mutableStateOf("") }
    if (!bannerText.isNullOrEmpty()) {
        lastBannerText = bannerText
    }
    val hasDirectMe = mentionTracker.hasAnyDirectMe
    val chatColors = LocalChatColors.current
    val containerColor = if (hasDirectMe) chatColors.mentionAccent else MiuixTheme.colorScheme.primary
    val contentColor = if (hasDirectMe) Color.White else MiuixTheme.colorScheme.onPrimary

    androidx.compose.animation.AnimatedVisibility(
        visible = showBanner && lastBannerText.isNotEmpty(),
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(containerColor)
                .combinedClickable(
                    enabled = !isJumpingToMention,
                    onClick = onClick,
                    onLongClick = onLongPress,
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = lastBannerText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

internal object MessageDayLabelFormatter {
    fun dayKey(message: Message): Long = ChatDateFormatter.dayKey(message)

    fun formatLabel(message: Message): String = ChatDateFormatter.formatLabel(message)
}

private fun matchFreshGalleryFile(item: GalleryImageItem, freshMessage: Message?): MessageFile {
    val target = item.file
    val freshFiles = freshMessage?.files ?: return target
    target.fid?.takeIf { it.isNotBlank() }?.let { fid ->
        freshFiles.firstOrNull { it.fid == fid }?.let { return it }
    }
    if (target.url.isNotBlank()) {
        freshFiles.firstOrNull { it.url == target.url }?.let { return it }
    }
    val originalIndex = item.message.files.indexOf(target)
    if (originalIndex >= 0 && freshFiles.size == item.message.files.size) {
        freshFiles.getOrNull(originalIndex)?.let { return it }
    }
    if (!target.name.isNullOrBlank()) {
        freshFiles.filter { it.name == target.name }.singleOrNull()?.let { return it }
    }
    if (target.order != null) {
        freshFiles.filter { it.order == target.order }.singleOrNull()?.let { return it }
    }
    return target
}

@Composable
internal fun SenderBadgePill(
    badge: SenderBadge,
    onDarkSurface: Boolean = LocalChatColors.current.isDark,
) {
    val (bgColor, fgColor) = when (badge.kind) {
        SenderBadgeKind.OWNER -> if (onDarkSurface) {
            Color(0xFFFFB74D).copy(alpha = 0.22f) to Color(0xFFFFCA7A)
        } else {
            Color(0xFFF5A623).copy(alpha = 0.18f) to Color(0xFFC67100)
        }
        SenderBadgeKind.ADMIN -> if (onDarkSurface) {
            Color(0xFF4DD0C1).copy(alpha = 0.20f) to Color(0xFF70E0D3)
        } else {
            Color(0xFF1DB5A3).copy(alpha = 0.16f) to Color(0xFF0C8577)
        }
        SenderBadgeKind.TITLE -> if (onDarkSurface) {
            Color(0xFFB78AFF).copy(alpha = 0.22f) to Color(0xFFD2B8FF)
        } else {
            Color(0xFF9C5BFF).copy(alpha = 0.15f) to Color(0xFF773AE0)
        }
        SenderBadgeKind.ANONYMOUS -> if (onDarkSurface == LocalChatColors.current.isDark) {
            MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.14f) to
                MiuixTheme.colorScheme.onBackgroundVariant
        } else if (onDarkSurface) {
            Color.White.copy(alpha = 0.16f) to Color.White.copy(alpha = 0.88f)
        } else {
            Color(0xFF1F242D).copy(alpha = 0.12f) to Color(0xFF1F242D).copy(alpha = 0.82f)
        }
    }
    Box(
        modifier = Modifier
            .clip(ChatBadgePillShape)
            .background(bgColor)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = badge.text,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 104.dp),
        )
    }
}

@Composable
internal fun MarkdownBadgePill(
    backgroundColor: Color = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.12f),
    textColor: Color = MiuixTheme.colorScheme.onBackgroundVariant,
) {
    Box(
        modifier = Modifier
            .clip(ChatBadgePillShape)
            .background(backgroundColor)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Markdown",
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}
