// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.animation.ComposerDropletStyle
import im.yunluo7.hikaria.ui.animation.ComposerDropletVisibility
import im.yunluo7.hikaria.ui.animation.ComposerListDisplacement
import im.yunluo7.hikaria.ui.animation.ComposerPanelDisplacementHandle
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletAdhesionState
import im.yunluo7.hikaria.ui.animation.DropletAnchorBarController
import im.yunluo7.hikaria.ui.animation.dropletAnchorBar
import im.yunluo7.hikaria.ui.animation.dropletAnchorButton
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.animation.rememberDropletAnchorBarController
import im.yunluo7.hikaria.ui.animation.ReplyTransitionSnapshot
import im.yunluo7.hikaria.ui.animation.MessageEnterTransitionController
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.deleteLastComposerToken
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.platform.DesktopExternalDropCodec
import im.yunluo7.hikaria.platform.DesktopInputFocusBridge
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.LocalHostAwtWindow
import im.yunluo7.hikaria.platform.DesktopVideoEngine
import im.yunluo7.hikaria.platform.DesktopVideoPosterManager
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.platform.DesktopVoicePlaybackController
import im.yunluo7.hikaria.platform.DesktopVoiceRecorder
import im.yunluo7.hikaria.platform.macos.MacOsAudioPermission
import im.yunluo7.hikaria.platform.macos.MacOsMicAuthStatus
import im.yunluo7.hikaria.protocol.ComposerFormatAction
import im.yunluo7.hikaria.protocol.GroupMentionPolicy
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import im.yunluo7.hikaria.protocol.VoiceRecordingMode
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.ComposerAttachAction
import im.yunluo7.hikaria.ui.components.ComposerAttachActionGrid
import im.yunluo7.hikaria.ui.components.ComposerAttachActionKind
import im.yunluo7.hikaria.ui.components.ComposerMarkdownBannerState
import im.yunluo7.hikaria.ui.components.ComposerMarkdownDeletionEngine
import im.yunluo7.hikaria.ui.components.ComposerMarkdownEditingEngine
import im.yunluo7.hikaria.ui.components.ComposerMarkdownInputTransformation
import im.yunluo7.hikaria.ui.components.ComposerMarkdownModeBanner
import im.yunluo7.hikaria.ui.components.ComposerMarkdownOutputTransformation
import im.yunluo7.hikaria.ui.components.ComposerMarkdownTransformer
import im.yunluo7.hikaria.ui.components.ComposerMarkdownVisualStyle
import im.yunluo7.hikaria.ui.components.composerMarkdownCanvasDecoration
import im.yunluo7.hikaria.ui.components.DesktopHorizontalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.resolveAttachPopoverEndPaddingDp
import im.yunluo7.hikaria.ui.components.voiceStandbyPressGesture
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.media.decodeStaticOrFirstFrame
import im.yunluo7.hikaria.ui.theme.LocalChatFontSizeSp
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliFontFamily
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Send
import java.io.File
import java.awt.Cursor

@Immutable
data class PendingAttachmentItem(
    val id: String,
    val file: File,
    val mimeType: String,
    val isImage: Boolean,
    val isVideo: Boolean,
    val cleanupTempFile: File? = null,
    val displayName: String? = null,
) {
    val effectiveDisplayName: String
        get() = displayName?.takeIf { it.isNotBlank() } ?: file.name
}

internal fun tryPasteClipboardMediaToAttachments(
    pendingAttachments: MutableList<PendingAttachmentItem>,
): Boolean {
    val clipFiles = DesktopPlatform.readClipboardFiles()
    if (clipFiles.isNotEmpty()) {
        clipFiles.forEach { f ->
            val mime = DesktopPlatform.guessMimeType(f)
            val (isImage, isVideo) = DesktopExternalDropCodec.classifyPendingAttachmentKind(f, mime)
            pendingAttachments.add(
                PendingAttachmentItem(
                    id = "${f.absolutePath}_${System.nanoTime()}",
                    file = f,
                    mimeType = mime,
                    isImage = isImage,
                    isVideo = isVideo,
                ),
            )
        }
        return true
    }

    val payload = DesktopPlatform.readClipboardImage()
    if (payload != null && payload.bytes.isNotEmpty()) {
        val ext = payload.extension.ifBlank { "png" }
        val tmp = runCatching {
            File.createTempFile("hikaria_paste_", ".$ext").apply {
                writeBytes(payload.bytes)
            }
        }.getOrNull()
        if (tmp != null) {
            pendingAttachments.add(
                PendingAttachmentItem(
                    id = "paste_${System.nanoTime()}",
                    file = tmp,
                    mimeType = payload.mimeType,
                    isImage = true,
                    isVideo = false,
                    cleanupTempFile = tmp,
                ),
            )
            return true
        }
    }
    return false
}

internal sealed interface ReplySelectionResult {
    data object NoOp : ReplySelectionResult
    data object Clear : ReplySelectionResult
    data class Select(val message: Message) : ReplySelectionResult
    data class HighlightExisting(val messageId: String) : ReplySelectionResult
}

internal fun findLastEditableOwnMessage(messages: List<Message>): Message? {
    val lastOwn = messages.lastOrNull {
        it.isSelf && !it.system && !it.id.startsWith("pending-")
    } ?: return null
    val imageFiles = lastOwn.files.filter { it.isImage && it.url.isNotBlank() }
    val hasNonImageFile = lastOwn.files.any { !it.isImage }
    if (imageFiles.isEmpty() && hasNonImageFile) return null
    val sanitized = RecallInfoFormatter.sanitizePreservedBody(lastOwn)
    if (imageFiles.isEmpty() && sanitized.isBlank()) return null
    return lastOwn
}

internal fun resolveReplySelectionTarget(
    messages: List<Message>,
    currentReplyId: String?,
    direction: Int,
): ReplySelectionResult {
    if (direction > 0 && currentReplyId == null) return ReplySelectionResult.NoOp
    val eligible = messages.filter { !it.system && !it.deleted }
    if (eligible.isEmpty()) return ReplySelectionResult.NoOp
    if (currentReplyId == null) {
        return ReplySelectionResult.Select(eligible.last())
    }
    val currentIndex = eligible.indexOfFirst { it.id == currentReplyId }
    if (currentIndex == -1) {
        return if (direction < 0) {
            ReplySelectionResult.HighlightExisting(currentReplyId)
        } else {
            ReplySelectionResult.NoOp
        }
    }
    val nextIndex = currentIndex + direction
    return when {
        nextIndex in eligible.indices -> ReplySelectionResult.Select(eligible[nextIndex])
        direction > 0 && currentIndex == eligible.lastIndex -> ReplySelectionResult.Clear
        else -> ReplySelectionResult.NoOp
    }
}

internal fun resolveReplyTargetMessage(
    roomId: Long,
    replyPreview: ReplyPreview,
    roomMessages: List<Message>,
): Message {
    roomMessages.firstOrNull { it.id == replyPreview.messageId }?.let { return it }
    return Message(
        id = replyPreview.messageId,
        roomId = roomId,
        senderId = replyPreview.senderId ?: 0L,
        username = replyPreview.username,
        content = replyPreview.content,
        timestamp = "",
        time = 0L,
        files = replyPreview.files,
        code = replyPreview.code,
        deleted = replyPreview.deleted,
    )
}

internal fun shouldAutoFocusComposer(
    isWindowVisible: Boolean,
    isWindowFocused: Boolean,
    hasSelectedRoom: Boolean,
    hasModalOpen: Boolean,
    showSessionSearch: Boolean,
): Boolean = isWindowVisible &&
    isWindowFocused &&
    hasSelectedRoom &&
    !hasModalOpen &&
    !showSessionSearch

internal fun resolveEffectiveWindowFocused(
    platformWindowFocused: Boolean,
    awtWindowFocused: Boolean,
): Boolean = platformWindowFocused || awtWindowFocused

internal fun shouldInterceptComposerKeyDuringIme(
    hasComposition: Boolean,
    isImeSensitiveKey: Boolean,
): Boolean = !hasComposition || !isImeSensitiveKey

internal fun resolveDesktopComposerFormatShortcut(
    key: Key,
    isPrimaryModifierPressed: Boolean,
    isShiftPressed: Boolean,
    isAltPressed: Boolean,
): ComposerFormatAction? {
    if (!isPrimaryModifierPressed || isAltPressed) return null
    return if (!isShiftPressed) {
        when (key) {
            Key.B -> ComposerFormatAction.BOLD
            Key.I -> ComposerFormatAction.ITALIC
            Key.U -> ComposerFormatAction.UNDERLINE
            Key.K -> ComposerFormatAction.LINK
            else -> null
        }
    } else {
        when (key) {
            Key.X -> ComposerFormatAction.STRIKETHROUGH
            Key.M, Key.E -> ComposerFormatAction.MONOSPACE
            Key.P -> ComposerFormatAction.SPOILER
            Key.Period -> ComposerFormatAction.QUOTE
            Key.N -> ComposerFormatAction.CLEAR_FORMATTING
            else -> null
        }
    }
}

internal fun shouldAutoRefocusComposerOnAllowedReturn(
    previousCanAutoFocus: Boolean,
    currentCanAutoFocus: Boolean,
): Boolean = !previousCanAutoFocus && currentCanAutoFocus

internal fun shouldAutoRefocusComposerAfterVoiceExit(
    previousMode: VoiceRecordingMode,
    currentMode: VoiceRecordingMode,
): Boolean = previousMode != VoiceRecordingMode.IDLE && currentMode == VoiceRecordingMode.IDLE

internal fun applyComposerBackspace(
    text: String,
    selectionStart: Int,
    selectionEnd: Int,
    markdownLiveEnabled: Boolean = false,
): Pair<String, Int> {
    val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
    val end = maxOf(selectionStart, selectionEnd).coerceIn(start, text.length)
    if (end > start) {
        if (markdownLiveEnabled) {
            ComposerMarkdownDeletionEngine.transformDeletion(
                beforeText = text,
                beforeSelectionStart = start,
                beforeSelectionEnd = end,
                deletedStart = start,
                deletedEnd = end,
            )?.let { adjusted ->
                return adjusted.text to adjusted.selectionStart.coerceIn(0, adjusted.text.length)
            }
        }
        return (text.substring(0, start) + text.substring(end)) to start
    }
    if (start == 0) {
        return text to 0
    }
    if (markdownLiveEnabled) {
        ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart(
            text = text,
            caret = start,
        )?.let { adjusted ->
            return adjusted.text to adjusted.selectionStart.coerceIn(0, adjusted.text.length)
        }
    }
    val before = deleteLastComposerToken(text.substring(0, start))
    if (markdownLiveEnabled) {
        ComposerMarkdownDeletionEngine.transformDeletion(
            beforeText = text,
            beforeSelectionStart = start,
            beforeSelectionEnd = start,
            deletedStart = before.length,
            deletedEnd = start,
        )?.let { adjusted ->
            return adjusted.text to adjusted.selectionStart.coerceIn(0, adjusted.text.length)
        }
    }
    return (before + text.substring(start)) to before.length
}

internal fun tryHandleCollapsedBackspaceAtVisualStart(
    textState: TextFieldState,
    composerMarkdownEnabled: Boolean,
    hasComposition: Boolean,
): Boolean {
    if (!composerMarkdownEnabled || hasComposition || !textState.selection.collapsed) return false
    val curText = textState.text.toString()
    val caret = textState.selection.start.coerceIn(0, curText.length)
    if (caret <= 0) return false
    val adjusted = ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart(
        text = curText,
        caret = caret,
    ) ?: return false
    applyComposerDeleteResultToTextFieldState(textState, adjusted)
    return true
}

internal fun applyComposerNewline(
    textState: TextFieldState,
    composerMarkdownEnabled: Boolean,
): Boolean {
    if (!composerMarkdownEnabled || !textState.selection.collapsed) return false
    val curText = textState.text.toString()
    val caret = textState.selection.start.coerceIn(0, curText.length)
    val handled = ComposerMarkdownEditingEngine.handleNewline(curText, caret) ?: return false
    applyComposerEditResultToTextFieldState(textState, handled)
    return true
}

internal fun pastePlainTextIntoTextFieldState(
    textState: TextFieldState,
    rawClipboardText: String,
): String? {
    val normalized = rawClipboardText.replace("\r\n", "\n").replace('\r', '\n')
    if (normalized.isEmpty()) return null
    textState.edit {
        val s = selection.min.coerceIn(0, length)
        val e = selection.max.coerceIn(s, length)
        replace(s, e, normalized)
        selection = TextRange((s + normalized.length).coerceIn(0, length))
    }
    return normalized
}

internal fun buildPendingImageViewerTarget(
    pendingAttachments: List<PendingAttachmentItem>,
    clickedItemId: String,
): Pair<List<String>, Int>? {
    val images = pendingAttachments.filter { it.isImage }
    if (images.isEmpty()) return null
    val initialIndex = images.indexOfFirst { it.id == clickedItemId }.let { idx ->
        if (idx >= 0) idx else 0
    }
    return images.map { "file://${it.file.absolutePath}" } to initialIndex
}

internal fun shouldRemoveLastPendingAttachmentOnBackspace(
    text: String,
    selectionStart: Int,
    selectionEnd: Int,
    hasComposition: Boolean,
    hasPendingAttachments: Boolean,
): Boolean = hasPendingAttachments &&
    !hasComposition &&
    text.isEmpty() &&
    selectionStart == 0 &&
    selectionEnd == 0

internal fun removeLastPendingAttachment(
    pendingAttachments: MutableList<PendingAttachmentItem>,
): PendingAttachmentItem? {
    if (pendingAttachments.isEmpty()) return null
    val removed = pendingAttachments.removeAt(pendingAttachments.lastIndex)
    removed.cleanupTempFile?.delete()
    return removed
}

private val ComposerPillShape = RoundedCornerShape(24.dp)
internal val ComposerOverlayPanelShape = RoundedCornerShape(20.dp)
private val ComposerAttachPopoverShape = RoundedCornerShape(20.dp)
private val ComposerBannerRowShape = RoundedCornerShape(10.dp)
private val ComposerMentionRowShape = RoundedCornerShape(8.dp)
private val ComposerAttachmentThumbShape = RoundedCornerShape(7.dp)
private val ComposerAttachmentBadgeShape = RoundedCornerShape(4.dp)
private val ComposerVoicePreviewPillShape = RoundedCornerShape(17.dp)
private const val DESKTOP_COMPOSER_EXPANSION_TRIGGER_LINES = 3
private const val DESKTOP_COMPOSER_MAX_VISIBLE_LINES = 64
private val DesktopComposerMaxHeight = 320.dp
private val DesktopComposerInputVerticalPadding = 8.dp
private val DesktopComposerHeightHandleHeight = 18.dp
private val DesktopComposerFallbackAvailableHeight = 900.dp
private const val DESKTOP_ATTACH_POPOVER_WIDTH_DP = 248f
private const val DESKTOP_ATTACH_POPOVER_END_PADDING_DP = 54f
private val DESKTOP_ATTACH_POPOVER_SHADOW_BLEED = 24.dp
internal val DESKTOP_COMPOSER_OVERLAY_SHADOW_BLEED = 22.dp
private const val DESKTOP_REPLY_BANNER_LAYOUT_ID = "desktop_composer_reply_banner"
private const val DESKTOP_EDIT_RESEND_BANNER_LAYOUT_ID = "desktop_composer_edit_resend_banner"
private const val DESKTOP_MARKDOWN_BANNER_LAYOUT_ID = "desktop_composer_markdown_banner"

@Composable
fun ChatComposer(
    store: AppStore,
    room: Room,
    messages: List<Message> = emptyList(),
    pendingAttachments: MutableList<PendingAttachmentItem>,
    showStickerPanel: Boolean,
    onToggleStickerPanel: () -> Unit,
    stickerDropletState: DropletAdhesionState? = null,
    attachDisplacement: ComposerPanelDisplacementHandle? = null,
    replyDisplacement: ComposerPanelDisplacementHandle? = null,
    editResendDisplacement: ComposerPanelDisplacementHandle? = null,
    externalInsertRequest: Pair<Long, String>? = null,
    onConsumeExternalInsert: (Long) -> Unit = {},
    externalBackspaceRequest: Long = 0L,
    onConsumeExternalBackspace: (Long) -> Unit = {},
    externalReplaceDraftRequest: Pair<Long, String>? = null,
    onConsumeExternalReplaceDraft: (Long) -> Unit = {},
    externalMentionRequest: Pair<Long, GroupMember>? = null,
    onConsumeExternalMention: (Long) -> Unit = {},
    externalReEditRequest: Pair<Long, Message>? = null,
    onConsumeExternalReEdit: (Long) -> Unit = {},
    externalDropTextRequest: ComposerTextInsertRequest? = null,
    onConsumeExternalDropText: (Long) -> Unit = {},
    externalFocusRequest: Long = 0L,
    canAutoFocus: Boolean = true,
    onJumpToReply: (String) -> Unit = {},
    onHighlightReplyTarget: (String) -> Unit = onJumpToReply,
    onPreviewImages: (urls: List<String>, initialIndex: Int) -> Unit = { _, _ -> },
    onPreviewVideo: (DesktopVideoViewerTarget) -> Unit = {},
    onOpenAiSummary: () -> Unit = {},
    transitionController: MessageEnterTransitionController? = null,
    onCoreHeightChanged: (Dp) -> Unit = {},
    modifier: Modifier = Modifier,
    messagesProvider: (() -> List<Message>)? = null,
) {
    val liuli = LocalLiuliPalette.current
    val sendAnimChatColors = LocalChatColors.current
    val sendAnimTextOptions = LocalChatTextDisplayOptions.current
    val currentMessagesProvider by rememberUpdatedState(messagesProvider)
    val currentMessages by rememberUpdatedState(messages)
    val hasReplyBanner by remember(store, room.roomId) {
        derivedStateOf { store.replyingTo?.roomId == room.roomId }
    }
    LaunchedEffect(hasReplyBanner) {
        if (!hasReplyBanner) transitionController?.clearReplyBannerRect()
    }
    val chatFontSizeSp = LocalChatFontSizeSp.current
    val fontFamily = LocalLiuliFontFamily.current
    val scope = rememberCoroutineScope()
    val mediaCache = LocalMediaCache.current

    val textState = remember(room.roomId) {
        val draft = store.draftFor(room.roomId)
        TextFieldState(initialText = draft, initialSelection = TextRange(draft.length))
    }
    val composerMarkdownSettingEnabled by remember(store) {
        derivedStateOf { store.prefsState.composerMarkdownEnabled }
    }
    var markdownBannerState by remember(room.roomId) {
        mutableStateOf(
            ComposerMarkdownBannerState().onDraftChanged(
                draft = textState.text.toString(),
                settingEnabled = store.prefsState.composerMarkdownEnabled,
            ),
        )
    }
    val effectiveMarkdownEnabled = markdownBannerState.effectiveMarkdownEnabled(composerMarkdownSettingEnabled)
    var lastMarkdownSetting by remember(room.roomId) { mutableStateOf(composerMarkdownSettingEnabled) }
    LaunchedEffect(room.roomId, composerMarkdownSettingEnabled) {
        if (lastMarkdownSetting != composerMarkdownSettingEnabled) {
            lastMarkdownSetting = composerMarkdownSettingEnabled
            markdownBannerState = markdownBannerState.onSettingChanged(
                newSettingEnabled = composerMarkdownSettingEnabled,
                currentDraft = textState.text.toString(),
            )
        }
    }

    LaunchedEffect(room.roomId, textState) {
        snapshotFlow { textState.text.toString() }
            .distinctUntilChanged()
            .collect { currentText ->
                store.updateDraft(room.roomId, currentText)
                markdownBannerState = markdownBannerState.onDraftChanged(
                    draft = currentText,
                    settingEnabled = store.prefsState.composerMarkdownEnabled,
                )
            }
    }

    fun resolveCurrentMessages(): List<Message> = currentMessagesProvider?.invoke() ?: currentMessages

    fun replaceComposerText(nextText: String, cursor: Int = nextText.length) {
        val clamped = cursor.coerceIn(0, nextText.length)
        textState.edit {
            replace(0, length, nextText)
            selection = TextRange(clamped)
        }
    }
    val selectedMentions = remember(room.roomId) {
        mutableStateListOf<AtMention>().apply {
            addAll(store.draftMentionsFor(room.roomId))
        }
    }
    val hostWindow = LocalHostAwtWindow.current
    val externalDraftRevision by remember(store, room.roomId) {
        derivedStateOf { store.externalDraftRevisionFor(room.roomId) }
    }
    LaunchedEffect(room.roomId, externalDraftRevision) {
        if (externalDraftRevision == 0L) return@LaunchedEffect
        val remoteDraft = store.draftFor(room.roomId)
        val currentText = textState.text.toString()
        if (currentText != remoteDraft && (remoteDraft.isEmpty() || textState.composition == null)) {
            if (remoteDraft.isEmpty() && textState.composition != null) {
                DesktopInputFocusBridge.endActiveComposition(hostWindow)
            }
            replaceComposerText(remoteDraft, remoteDraft.length)
        }
        val remoteMentions = store.draftMentionsFor(room.roomId)
        if (selectedMentions.toList() != remoteMentions) {
            selectedMentions.clear()
            selectedMentions.addAll(remoteMentions)
        }
    }
    LaunchedEffect(room.roomId, selectedMentions) {
        snapshotFlow { selectedMentions.toList() }
            .distinctUntilChanged()
            .collect { currentMentions ->
                store.updateDraftMentions(room.roomId, currentMentions)
            }
    }
    var sendOriginalImages by remember { mutableStateOf(false) }
    var sendOriginalVideos by remember { mutableStateOf(false) }
    val ffmpegAvailable = remember { DesktopVideoEngine.isFfmpegAvailable() }
    var showAttachPanel by remember(room.roomId) { mutableStateOf(false) }
    var showScheduleSendDialog by remember(room.roomId) { mutableStateOf(false) }
    var scheduleDialogIsVoice by remember(room.roomId) { mutableStateOf(false) }
    var linkDialogRequest by remember(room.roomId) { mutableStateOf<Pair<Long, Pair<Int, Int>>?>(null) }
    var linkDialogSeq by remember(room.roomId) { mutableLongStateOf(0L) }
    var editAndResendTarget by remember(room.roomId) { mutableStateOf<Message?>(null) }
    var isLoadingEditAttachments by remember(room.roomId) { mutableStateOf(false) }
    var editLoadSeq by remember(room.roomId) { mutableIntStateOf(0) }
    val voiceRecorder = remember(room.roomId) { DesktopVoiceRecorder() }
    val recordingFocusRequester = remember(room.roomId) { FocusRequester() }
    val inputFocusRequester = remember { FocusRequester() }
    var localFocusSeq by remember { mutableIntStateOf(0) }
    var handledLocalFocusSeq by remember { mutableIntStateOf(0) }
    var handledExternalFocusSeq by remember { mutableLongStateOf(0L) }
    var handledBackspaceSeq by remember(room.roomId) { mutableLongStateOf(externalBackspaceRequest) }
    var handledDropTextSeq by remember(room.roomId) { mutableLongStateOf(0L) }
    var isInputFocused by remember { mutableStateOf(false) }
    var inputFieldBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var prevCanAutoFocus by remember { mutableStateOf(canAutoFocus) }
    var prevVoiceMode by remember { mutableStateOf(voiceRecorder.mode) }
    val dragController = LocalDesktopDragController.current
    var composerBoundsInRoot by remember(room.roomId) { mutableStateOf<Rect?>(null) }

    LaunchedEffect(composerBoundsInRoot, voiceRecorder.mode, dragController) {
        dragController?.updateComposerDropTarget(
            boundsInRoot = composerBoundsInRoot,
            acceptsDrop = voiceRecorder.mode == VoiceRecordingMode.IDLE,
        )
    }

    DisposableEffect(room.roomId, dragController) {
        onDispose {
            dragController?.updateComposerDropTarget(null, acceptsDrop = false)
        }
    }

    fun requestComposerFocus() {
        localFocusSeq += 1
    }

    // 切换会话前结束可能残留的原生 IME 组合输入，防止上一个会话的拼音态串入新会话，并立即同步草稿
    DisposableEffect(room.roomId, hostWindow) {
        onDispose {
            DesktopInputFocusBridge.endActiveComposition(hostWindow)
            store.flushPendingDraftSync(room.roomId)
        }
    }

    // 关闭会话内弹窗/右键菜单/多选或退出语音模式后自动恢复输入框焦点
    val effectiveCanAutoFocus = canAutoFocus && !showScheduleSendDialog
    LaunchedEffect(effectiveCanAutoFocus) {
        if (shouldAutoRefocusComposerOnAllowedReturn(prevCanAutoFocus, effectiveCanAutoFocus)) {
            requestComposerFocus()
        }
        prevCanAutoFocus = effectiveCanAutoFocus
    }

    LaunchedEffect(voiceRecorder.mode) {
        if (shouldAutoRefocusComposerAfterVoiceExit(prevVoiceMode, voiceRecorder.mode) && effectiveCanAutoFocus) {
            requestComposerFocus()
        }
        prevVoiceMode = voiceRecorder.mode
    }

    LaunchedEffect(room.roomId, externalFocusRequest, localFocusSeq, voiceRecorder.mode, effectiveCanAutoFocus) {
        if (voiceRecorder.mode != VoiceRecordingMode.IDLE) return@LaunchedEffect
        val hasLocalTrigger = localFocusSeq != handledLocalFocusSeq
        val hasExternalTrigger = effectiveCanAutoFocus && externalFocusRequest != handledExternalFocusSeq
        if (!hasLocalTrigger && !hasExternalTrigger) return@LaunchedEffect
        withFrameNanos { }
        if (voiceRecorder.mode != VoiceRecordingMode.IDLE) return@LaunchedEffect
        if (!hasLocalTrigger && !effectiveCanAutoFocus) return@LaunchedEffect
        if (hasLocalTrigger) {
            handledLocalFocusSeq = localFocusSeq
        }
        if (hasExternalTrigger) {
            handledExternalFocusSeq = externalFocusRequest
        }
        DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, inputFieldBoundsInRoot)
        runCatching { inputFocusRequester.requestFocus() }
        withFrameNanos { }
        if (voiceRecorder.mode != VoiceRecordingMode.IDLE) return@LaunchedEffect
        if (!isInputFocused && (hasLocalTrigger || effectiveCanAutoFocus)) {
            DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, inputFieldBoundsInRoot)
            runCatching { inputFocusRequester.requestFocus() }
            withFrameNanos { }
        }
        DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow, inputFieldBoundsInRoot)
    }

    LaunchedEffect(isInputFocused, textState, hostWindow, effectiveMarkdownEnabled) {
        if (!isInputFocused) return@LaunchedEffect
        snapshotFlow {
            Triple(textState.selection, textState.text.length, textState.composition) to inputFieldBoundsInRoot
        }
            .distinctUntilChanged()
            .collectLatest { (_, bounds) ->
                withFrameNanos { }
                DesktopInputFocusBridge.syncFocusedFieldCaret(hostWindow, bounds)
            }
    }

    LaunchedEffect(room.roomId, store) {
        snapshotFlow {
            val r = store.replyingTo
            (r?.takeIf { it.roomId == room.roomId }?.id) to store.replyFocusSeq
        }
            .distinctUntilChanged()
            .collect { (replyId, _) ->
                if (replyId != null) {
                    requestComposerFocus()
                }
            }
    }

    DisposableEffect(room.roomId) {
        onDispose {
            voiceRecorder.cancel()
        }
    }

    LaunchedEffect(showStickerPanel) {
        if (showStickerPanel) {
            showAttachPanel = false
        }
    }

    LaunchedEffect(voiceRecorder.mode) {
        if (voiceRecorder.mode != VoiceRecordingMode.IDLE) {
            showAttachPanel = false
        }
        if (voiceRecorder.mode == VoiceRecordingMode.READY ||
            voiceRecorder.mode == VoiceRecordingMode.LOCKED ||
            voiceRecorder.mode == VoiceRecordingMode.PAUSED_PREVIEW
        ) {
            runCatching { recordingFocusRequester.requestFocus() }
        }
    }

    fun sendVoiceRecording() {
        if (DesktopVoicePlaybackController.isPreviewMode) {
            DesktopVoicePlaybackController.stop()
        }
        voiceRecorder.finishForSend()
            .onSuccess { payload ->
                val voicePendingId = store.sendVoiceReturningPendingId(
                    roomId = room.roomId,
                    audioBytes = payload.wavBytes,
                    mimeType = payload.mimeType,
                    durationMs = payload.durationMs,
                    waveform = payload.waveform,
                )
                if (voicePendingId != null) {
                    val voiceDark = sendAnimChatColors.myBubble.luminance() < 0.45f
                    transitionController?.enqueueVoiceTransition(
                        stableKey = voicePendingId,
                        fromCircleColor = liuli.brand,
                        toCircleColor = if (voiceDark) Color.White else liuli.brand,
                        toBubbleColor = sendAnimChatColors.myBubble,
                        toBubbleFgColor = sendAnimChatColors.onMyBubble,
                        toIconTint = if (voiceDark) sendAnimChatColors.myBubble.copy(alpha = 1f) else Color.White,
                        fromIconTint = liuli.onBrand,
                        durationText = VoiceWaveformCodec.formatVoiceDuration(payload.durationMs),
                        timestamp = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                            .format(java.util.Date()),
                        waveform = payload.waveform,
                        isLightTheme = !sendAnimChatColors.isDark,
                    )
                }
            }
            .onFailure { err ->
                store.emitLocalToast(err.message ?: "录音失败")
            }
    }

    fun insertAtTrigger() {
        showAttachPanel = false
        val cur = textState.text.toString()
        val sel = textState.selection
        val start = sel.min.coerceIn(0, cur.length)
        val end = sel.max.coerceIn(start, cur.length)
        val next = cur.substring(0, start) + "@" + cur.substring(end)
        replaceComposerText(next, start + 1)
        store.updateDraft(room.roomId, next)
        requestComposerFocus()
    }

    fun pickImages() {
        showAttachPanel = false
        val picked = DesktopPlatform.pickOpenFiles(
            title = "选择要发送的图片",
            multiSelection = true,
            extensions = listOf("png", "jpg", "jpeg", "gif", "webp", "bmp"),
        )
        picked.forEach { f ->
            val mime = DesktopPlatform.guessMimeType(f)
            pendingAttachments.add(
                PendingAttachmentItem(
                    id = "${f.absolutePath}_${System.nanoTime()}",
                    file = f,
                    mimeType = mime,
                    isImage = true,
                    isVideo = false,
                ),
            )
        }
        requestComposerFocus()
    }

    fun pickVideos() {
        showAttachPanel = false
        val picked = DesktopPlatform.pickOpenFiles(
            title = "选择要发送的视频",
            multiSelection = true,
            extensions = listOf("mp4", "mov", "mkv", "webm", "avi", "m4v"),
        )
        picked.forEach { f ->
            val mime = DesktopPlatform.guessMimeType(f)
            pendingAttachments.add(
                PendingAttachmentItem(
                    id = "${f.absolutePath}_${System.nanoTime()}",
                    file = f,
                    mimeType = mime,
                    isImage = false,
                    isVideo = true,
                ),
            )
        }
        requestComposerFocus()
    }

    fun pasteClipboardMedia() {
        showAttachPanel = false
        if (!tryPasteClipboardMediaToAttachments(pendingAttachments)) {
            store.emitLocalToast("剪贴板中没有图片或文件")
        }
        requestComposerFocus()
    }

    fun clearPendingAttachmentsWithCleanup() {
        pendingAttachments.forEach { it.cleanupTempFile?.delete() }
        pendingAttachments.clear()
    }

    fun loadMessageIntoComposer(target: Message, asEditAndResend: Boolean) {
        showAttachPanel = false
        val loadRoomId = room.roomId
        val loadSeq = ++editLoadSeq
        val targetHikariaMd = target.hikariaMarkdown
        val sanitized = if (!targetHikariaMd.isNullOrBlank()) {
            targetHikariaMd
        } else {
            RecallInfoFormatter.sanitizePreservedBody(target)
        }
        val (editableText, restoredMentions) = MessageFormatter.extractEditableTextAndMentions(sanitized)
        replaceComposerText(editableText, editableText.length)
        selectedMentions.clear()
        selectedMentions.addAll(restoredMentions)
        store.updateDraft(room.roomId, editableText)
        editAndResendTarget = if (asEditAndResend && !target.deleted) target else null

        val targetReply = target.replyTo
        if (targetReply != null) {
            store.startReply(resolveReplyTargetMessage(room.roomId, targetReply, resolveCurrentMessages()))
        } else {
            store.startReply(null)
        }

        clearPendingAttachmentsWithCleanup()
        val imageFiles = target.files.filter { it.isImage && it.url.isNotBlank() }
        if (imageFiles.isNotEmpty()) {
            isLoadingEditAttachments = true
            scope.launch {
                try {
                    val loaded = withContext(Dispatchers.IO) {
                        imageFiles.mapNotNull { mf ->
                            val resolvedFile = if (mf.url.startsWith("file://")) {
                                val path = DesktopPlatform.fileUriToPath(mf.url) ?: mf.url.removePrefix("file://")
                                File(path).takeIf { it.exists() && it.isFile }
                            } else {
                                val key = MediaCacheKey.forMessageFile(room.roomId, target.id, mf)
                                mediaCache?.getCachedFile(key, touchAccess = true)
                                    ?: mediaCache?.downloadAndCache(
                                        cacheKey = key,
                                        roomId = room.roomId,
                                        messageId = target.id,
                                        category = MediaCacheCategory.PHOTOS,
                                        url = mf.url,
                                        suggestedName = mf.name,
                                        mimeType = mf.type,
                                    )?.getOrNull()
                            }
                            resolvedFile?.takeIf { it.exists() && it.isFile }?.let { file ->
                                val mime = mf.type.takeIf { it.startsWith("image/") }
                                    ?: DesktopPlatform.guessMimeType(file).ifBlank { "image/jpeg" }
                                PendingAttachmentItem(
                                    id = "edit_${target.id}_${file.absolutePath}_${System.nanoTime()}",
                                    file = file,
                                    mimeType = mime,
                                    isImage = true,
                                    isVideo = false,
                                    cleanupTempFile = null,
                                )
                            }
                        }
                    }
                    if (store.selectedRoomId == loadRoomId && editLoadSeq == loadSeq) {
                        clearPendingAttachmentsWithCleanup()
                        pendingAttachments.addAll(loaded)
                        if (loaded.size < imageFiles.size) {
                            store.emitLocalToast("部分原图片未能加载")
                        }
                        requestComposerFocus()
                    }
                } finally {
                    if (store.selectedRoomId == loadRoomId && editLoadSeq == loadSeq) {
                        isLoadingEditAttachments = false
                    }
                }
            }
        } else {
            isLoadingEditAttachments = false
        }
        requestComposerFocus()
    }

    fun cancelEditAndResend() {
        editLoadSeq += 1
        isLoadingEditAttachments = false
        editAndResendTarget = null
        replaceComposerText("", 0)
        selectedMentions.clear()
        store.updateDraft(room.roomId, "")
        store.startReply(null)
        clearPendingAttachmentsWithCleanup()
        requestComposerFocus()
    }

    fun moveReplySelection(direction: Int) {
        val currentReplyId = store.replyingTo?.takeIf { it.roomId == room.roomId }?.id
        when (val result = resolveReplySelectionTarget(resolveCurrentMessages(), currentReplyId, direction)) {
            ReplySelectionResult.NoOp -> Unit
            ReplySelectionResult.Clear -> store.startReply(null)
            is ReplySelectionResult.Select -> {
                store.startReply(result.message)
                onHighlightReplyTarget(result.message.id)
            }
            is ReplySelectionResult.HighlightExisting -> onHighlightReplyTarget(result.messageId)
        }
        requestComposerFocus()
    }

    fun pickFiles() {
        showAttachPanel = false
        val picked = DesktopPlatform.pickOpenFiles(
            title = "选择要发送的文件",
            multiSelection = true,
        )
        picked.forEach { f ->
            val mime = DesktopPlatform.guessMimeType(f)
            val (isImage, isVideo) = DesktopExternalDropCodec.classifyPendingAttachmentKind(f, mime)
            pendingAttachments.add(
                PendingAttachmentItem(
                    id = "${f.absolutePath}_${System.nanoTime()}",
                    file = f,
                    mimeType = mime,
                    isImage = isImage,
                    isVideo = isVideo,
                ),
            )
        }
        requestComposerFocus()
    }

    fun enterVoiceStandby() {
        showAttachPanel = false
        if (showStickerPanel) {
            onToggleStickerPanel()
        }
        if (!store.isBridgeConnected) {
            store.emitLocalToast("Bifröst 未连接，无法发送语音")
            requestComposerFocus()
            return
        }
        DesktopVoicePlaybackController.stop()
        voiceRecorder.enterReady()
    }

    fun beginVoiceCapture(targetMode: VoiceRecordingMode): Boolean {
        if (!store.isBridgeConnected) {
            store.emitLocalToast("Bifröst 未连接，无法发送语音")
            return false
        }
        if (DesktopPlatform.isMacOs()) {
            when (MacOsAudioPermission.checkStatus()) {
                MacOsMicAuthStatus.NOT_DETERMINED -> {
                    MacOsAudioPermission.requestAccess { granted ->
                        if (granted) {
                            if (targetMode == VoiceRecordingMode.LOCKED) {
                                DesktopVoicePlaybackController.stop()
                                voiceRecorder.start(
                                    initialMode = VoiceRecordingMode.LOCKED,
                                    returnToReadyOnFailure = true,
                                ).onFailure { err ->
                                    store.emitLocalToast(err.message ?: "无法开启录音")
                                }
                            } else {
                                if (voiceRecorder.mode == VoiceRecordingMode.IDLE) {
                                    voiceRecorder.enterReady()
                                }
                                store.emitLocalToast("已获得麦克风权限，点击或长按即可开始录音")
                            }
                        } else {
                            store.emitLocalToast("未获得麦克风权限，请在系统设置 → 隐私与安全性 → 麦克风 中允许 Hikaria")
                            MacOsAudioPermission.openMicrophoneSettings()
                        }
                    }
                    return false
                }
                MacOsMicAuthStatus.DENIED, MacOsMicAuthStatus.RESTRICTED -> {
                    store.emitLocalToast("麦克风权限已被拒绝，正在打开系统设置 → 隐私与安全性 → 麦克风")
                    MacOsAudioPermission.openMicrophoneSettings()
                    return false
                }
                MacOsMicAuthStatus.AUTHORIZED, MacOsMicAuthStatus.UNAVAILABLE -> Unit
            }
        }
        DesktopVoicePlaybackController.stop()
        val res = voiceRecorder.start(
            initialMode = targetMode,
            returnToReadyOnFailure = true,
        )
        res.onFailure { err ->
            store.emitLocalToast(err.message ?: "无法开启录音")
        }
        return res.isSuccess
    }

    // 同步外部插入表情文本
    androidx.compose.runtime.LaunchedEffect(externalInsertRequest) {
        val req = externalInsertRequest ?: return@LaunchedEffect
        val insert = req.second
        if (insert.isEmpty()) {
            onConsumeExternalInsert(req.first)
            return@LaunchedEffect
        }
        val cur = textState.text.toString()
        val sel = textState.selection
        val start = sel.min.coerceIn(0, cur.length)
        val end = sel.max.coerceIn(start, cur.length)
        val next = cur.substring(0, start) + insert + cur.substring(end)
        val nextCursor = start + insert.length
        replaceComposerText(next, nextCursor)
        store.updateDraft(room.roomId, next)
        requestComposerFocus()
        onConsumeExternalInsert(req.first)
    }

    // 同步外部点击表情面板退格
    LaunchedEffect(externalBackspaceRequest, room.roomId) {
        if (externalBackspaceRequest > 0L && externalBackspaceRequest != handledBackspaceSeq) {
            handledBackspaceSeq = externalBackspaceRequest
            val curText = textState.text.toString()
            val curSel = textState.selection
            if (shouldRemoveLastPendingAttachmentOnBackspace(
                    text = curText,
                    selectionStart = curSel.start,
                    selectionEnd = curSel.end,
                    hasComposition = textState.composition != null,
                    hasPendingAttachments = pendingAttachments.isNotEmpty(),
                )
            ) {
                removeLastPendingAttachment(pendingAttachments)
            } else {
                val (nextText, nextCursor) = applyComposerBackspace(
                    text = curText,
                    selectionStart = curSel.start,
                    selectionEnd = curSel.end,
                    markdownLiveEnabled = effectiveMarkdownEnabled,
                )
                replaceComposerText(nextText, nextCursor)
                store.updateDraft(room.roomId, nextText)
            }
            requestComposerFocus()
            onConsumeExternalBackspace(externalBackspaceRequest)
        }
    }

    // 同步外部整段替换为指令文本（mqqapi://aio/inlinecmd）
    androidx.compose.runtime.LaunchedEffect(externalReplaceDraftRequest) {
        val req = externalReplaceDraftRequest ?: return@LaunchedEffect
        val cmd = req.second
        replaceComposerText(cmd, cmd.length)
        selectedMentions.clear()
        store.updateDraft(room.roomId, cmd)
        requestComposerFocus()
        onConsumeExternalReplaceDraft(req.first)
    }

    // 同步外部点击成员 @TA
    androidx.compose.runtime.LaunchedEffect(externalMentionRequest) {
        val req = externalMentionRequest ?: return@LaunchedEffect
        val member = req.second
        val tag = "@${member.displayName}"
        val mentionText = "$tag "
        val cur = textState.text.toString()
        val next = if (cur.isEmpty() || cur.last().isWhitespace()) "$cur$mentionText" else "$cur $mentionText"
        if (selectedMentions.none { it.userId == member.userId && !it.isAll && it.text == tag }) {
            selectedMentions.add(AtMention(userId = member.userId, text = tag, isAll = false))
        }
        replaceComposerText(next, next.length)
        store.updateDraft(room.roomId, next)
        requestComposerFocus()
        onConsumeExternalMention(req.first)
    }

    // 同步点击“重新编辑”已撤回消息
    androidx.compose.runtime.LaunchedEffect(externalReEditRequest) {
        val req = externalReEditRequest ?: return@LaunchedEffect
        loadMessageIntoComposer(req.second, asEditAndResend = false)
        onConsumeExternalReEdit(req.first)
    }

    // 同步拖放插入的文本或表情标记
    LaunchedEffect(externalDropTextRequest, room.roomId) {
        val req = externalDropTextRequest ?: return@LaunchedEffect
        if (req.targetRoomId != 0L && req.targetRoomId != room.roomId) return@LaunchedEffect
        if (req.seq == handledDropTextSeq) return@LaunchedEffect
        handledDropTextSeq = req.seq
        if (req.text.isEmpty()) {
            onConsumeExternalDropText(req.seq)
            return@LaunchedEffect
        }
        val (nextText, nextCursor) = applyComposerTextInsert(
            currentText = textState.text.toString(),
            selectionStart = textState.selection.start,
            selectionEnd = textState.selection.end,
            insertText = req.text,
        )
        req.mentions.forEach { m ->
            if (selectedMentions.none { it.userId == m.userId && it.isAll == m.isAll && it.text == m.text }) {
                selectedMentions.add(m)
            }
        }
        replaceComposerText(nextText, nextCursor)
        store.updateDraft(room.roomId, nextText)
        if (req.requestFocus) {
            requestComposerFocus()
        }
        onConsumeExternalDropText(req.seq)
    }

    fun insertMentionFromPicker(
        userId: Long?,
        displayText: String,
        isAll: Boolean,
        atStartIndex: Int?,
    ) {
        val curText = textState.text.toString()
        val cursor = textState.selection.start.coerceIn(0, curText.length)
        val prefix = curText.substring(0, cursor)
        val atIdx = atStartIndex ?: prefix.lastIndexOf('@')
        if (atIdx < 0 || atIdx > cursor) return
        val tag = if (isAll) "@全体成员" else "@$displayText"
        val after = curText.substring(cursor)
        val nextText = curText.substring(0, atIdx) + "$tag " + after
        val nextCursor = atIdx + tag.length + 1
        replaceComposerText(nextText, nextCursor)
        store.updateDraft(room.roomId, nextText)
        if (selectedMentions.none { it.userId == userId && it.isAll == isAll && it.text == tag }) {
            selectedMentions.add(AtMention(userId = userId, text = tag, isAll = isAll))
        }
        requestComposerFocus()
    }

    fun openScheduleSendPicker(isVoice: Boolean) {
        if (textState.composition != null) {
            DesktopInputFocusBridge.endActiveComposition(hostWindow)
        }
        if (!isVoice && pendingAttachments.isEmpty() && textState.text.isBlank()) return
        if (!store.isBridgeConnected) {
            store.emitLocalToast("Bifröst 未连接，无法定时发送")
            return
        }
        if (!store.supportsBridgeScheduledMessages) {
            store.emitLocalToast("当前 Bifröst 服务端暂不支持定时发送，请更新 Bridge")
            return
        }
        scheduleDialogIsVoice = isVoice
        showScheduleSendDialog = true
    }

    fun dispatchScheduledPayload(scheduledAtMs: Long) {
        if (scheduleDialogIsVoice) {
            if (DesktopVoicePlaybackController.isPreviewMode) {
                DesktopVoicePlaybackController.stop()
            }
            voiceRecorder.finishForSend()
                .onSuccess { payload ->
                    store.scheduleAudioMessage(
                        roomId = room.roomId,
                        audioBytes = payload.wavBytes,
                        mimeType = payload.mimeType,
                        scheduledAt = scheduledAtMs,
                    )
                }
                .onFailure { err ->
                    store.emitLocalToast(err.message ?: "录音失败")
                }
            return
        }

        val rawText = textState.text.toString()
        val text = rawText.trim()
        val activeMentions = selectedMentions.filter { text.contains(it.text) }
        val attachments = pendingAttachments.toList()
        if (attachments.isEmpty() && text.isEmpty()) return

        editAndResendTarget = null
        editLoadSeq += 1
        isLoadingEditAttachments = false

        if (attachments.isNotEmpty()) {
            pendingAttachments.clear()
            val images = attachments.filter { it.isImage }
            val videos = attachments.filter { it.isVideo }
            val others = attachments.filter { !it.isImage && !it.isVideo }
            var captionRemaining = text
            var timeOffsetMs = 0L

            if (images.isNotEmpty()) {
                store.scheduleImageFiles(
                    roomId = room.roomId,
                    files = images.map { it.file },
                    scheduledAt = scheduledAtMs + timeOffsetMs,
                    caption = captionRemaining,
                    mentions = activeMentions,
                    cleanupFiles = images.map { it.cleanupTempFile },
                    sendOriginal = sendOriginalImages,
                )
                timeOffsetMs += images.size * 500L
                captionRemaining = ""
            }
            if (videos.isNotEmpty()) {
                store.scheduleVideoFiles(
                    roomId = room.roomId,
                    files = videos.map { it.file },
                    scheduledAt = scheduledAtMs + timeOffsetMs,
                    caption = captionRemaining,
                    mentions = activeMentions,
                    sendOriginal = sendOriginalVideos || !ffmpegAvailable,
                    displayNames = videos.map { it.displayName },
                )
                timeOffsetMs += (videos.size + if (captionRemaining.isNotEmpty()) 1 else 0) * 500L
                captionRemaining = ""
            }
            if (others.isNotEmpty()) {
                store.scheduleFiles(
                    roomId = room.roomId,
                    files = others.map { it.file to it.mimeType },
                    scheduledAt = scheduledAtMs + timeOffsetMs,
                    displayNames = others.map { it.displayName },
                )
                timeOffsetMs += others.size * 500L
            }
            if (captionRemaining.isNotEmpty()) {
                store.scheduleTextMessage(
                    roomId = room.roomId,
                    rawContent = captionRemaining,
                    scheduledAt = scheduledAtMs + timeOffsetMs,
                    mentions = activeMentions,
                )
            }
            replaceComposerText("", 0)
            selectedMentions.clear()
            store.updateDraft(room.roomId, "")
            requestComposerFocus()
            return
        }

        if (text.isNotEmpty()) {
            store.scheduleTextMessage(
                roomId = room.roomId,
                rawContent = rawText,
                scheduledAt = scheduledAtMs,
                mentions = activeMentions,
            ) { res ->
                if (res.isSuccess) {
                    replaceComposerText("", 0)
                    selectedMentions.clear()
                    requestComposerFocus()
                }
            }
        }
    }

    fun sendCurrentPayload() {
        if (textState.composition != null) {
            DesktopInputFocusBridge.endActiveComposition(hostWindow)
        }
        val rawText = textState.text.toString()
        val text = rawText.trim()
        val activeMentions = selectedMentions.filter { text.contains(it.text) }
        val attachments = pendingAttachments.toList()
        if (attachments.isEmpty() && text.isEmpty()) return
        if (!store.isBridgeConnected) {
            store.emitLocalToast("Bifröst 未连接，无法发送消息")
            requestComposerFocus()
            return
        }

        val resendTarget = editAndResendTarget
        if (resendTarget != null) {
            if (!store.isBridgeConnected) {
                store.emitLocalToast("Bifröst 未连接，无法编辑重发")
                return
            }
            store.recallMessage(room.roomId, resendTarget.id)
            editAndResendTarget = null
        }
        editLoadSeq += 1
        isLoadingEditAttachments = false

        if (attachments.isNotEmpty()) {
            pendingAttachments.clear()
            val images = attachments.filter { it.isImage }
            val videos = attachments.filter { it.isVideo }
            val others = attachments.filter { !it.isImage && !it.isVideo }
            var captionRemaining = text

            if (images.isNotEmpty()) {
                store.sendImageFiles(
                    roomId = room.roomId,
                    files = images.map { it.file },
                    caption = captionRemaining,
                    mentions = activeMentions,
                    cleanupFiles = images.map { it.cleanupTempFile },
                    sendOriginal = sendOriginalImages,
                )
                captionRemaining = ""
            }
            if (videos.isNotEmpty()) {
                store.sendVideoFiles(
                    roomId = room.roomId,
                    files = videos.map { it.file },
                    caption = captionRemaining,
                    mentions = activeMentions,
                    sendOriginal = sendOriginalVideos || !ffmpegAvailable,
                    displayNames = videos.map { it.displayName },
                )
                captionRemaining = ""
            }
            if (others.isNotEmpty()) {
                if (im.yunluo7.hikaria.ai.AiAssistantIds.isAiAssistantRoom(room.roomId)) {
                    store.sendAiAssistantFiles(
                        files = others.map { it.file to it.mimeType },
                        displayNames = others.map { it.displayName },
                        caption = captionRemaining,
                    )
                    captionRemaining = ""
                } else {
                    store.sendFiles(
                        roomId = room.roomId,
                        files = others.map { it.file to it.mimeType },
                        displayNames = others.map { it.displayName },
                    )
                }
            }
            if (captionRemaining.isNotEmpty()) {
                store.sendMessage(room.roomId, captionRemaining, activeMentions)
            }
            replaceComposerText("", 0)
            selectedMentions.clear()
            store.updateDraft(room.roomId, "")
            requestComposerFocus()
            return
        }

        if (text.isNotEmpty()) {
            val replySnapshot = store.replyingTo?.takeIf { it.roomId == room.roomId }?.let { src ->
                val info = ReplyPreviewFormatter.resolve(ReplyPreview.fromMessage(src))
                ReplyTransitionSnapshot(
                    senderName = info.username,
                    previewText = MessageTextPostProcessor.processPlainPreviewText(info.text, sendAnimTextOptions),
                    fromRect = androidx.compose.ui.geometry.Rect.Zero,
                    fromBgColor = liuli.acrylicBase.copy(alpha = liuli.materialOpacity.coerceIn(0.30f, 0.85f)),
                    fromAccentColor = liuli.brand,
                    fromNameColor = liuli.brand,
                    fromTextColor = liuli.onGlassSecondary,
                    toBgColor = sendAnimChatColors.onMyBubble.copy(alpha = 0.08f),
                    toAccentColor = sendAnimChatColors.replyBar,
                    toNameColor = liuli.brand,
                    toTextColor = sendAnimChatColors.onMyBubble.copy(alpha = 0.82f),
                )
            }
            val pendingId = store.sendMessageReturningPendingId(room.roomId, rawText, activeMentions)
            if (pendingId != null) {
                replaceComposerText("", 0)
                selectedMentions.clear()
                if (!pendingId.startsWith("bridge_sent_") && pendingId != "divider") {
                    transitionController?.enqueueTextTransition(
                        stableKey = pendingId,
                        rawInputText = text,
                        displayBody = MessageFormatter.formatOutgoingWithMentions(text, activeMentions),
                        timestamp = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                            .format(java.util.Date()),
                        fromBubbleColor = liuli.acrylicBase,
                        toBubbleColor = sendAnimChatColors.myBubble,
                        fromTextColor = liuli.onGlass,
                        toTextColor = sendAnimChatColors.onMyBubble,
                        isLightTheme = !sendAnimChatColors.isDark,
                        fontSizeSp = chatFontSizeSp,
                        lineHeightSp = chatFontSizeSp * 1.4f,
                        sendButtonColor = liuli.brand,
                        sendButtonIconTint = liuli.onBrand,
                        reply = replySnapshot,
                        animatedEmojiEnabled = store.prefsState.animatedEmojiEnabled,
                    )
                }
                requestComposerFocus()
            }
        }
    }

    val isInAppDragActive by remember(dragController) {
        derivedStateOf { dragController?.activeDrag != null && dragController.canAcceptInAppDrop }
    }
    val isInAppDropHover by remember(dragController) {
        derivedStateOf {
            dragController?.isPointerOverComposer == true &&
                dragController.activeDrag != null &&
                dragController.canAcceptInAppDrop
        }
    }
    val isExternalDragActive by remember(dragController) {
        derivedStateOf { dragController?.externalDragState != null }
    }

    val density = LocalDensity.current
    val pillShape = ComposerPillShape
    val recMode = voiceRecorder.mode
    val inputBarDropletController = rememberDropletAnchorBarController(resetKey = room.roomId)
    LaunchedEffect(showStickerPanel) {
        if (showStickerPanel && showAttachPanel) {
            showAttachPanel = false
        }
    }

    val attachDropletState = rememberDropletAdhesionState(
        targetOpen = showAttachPanel && recMode == VoiceRecordingMode.IDLE,
        resetKey = room.roomId,
        isPlusButton = true,
        dismissImmediately = recMode != VoiceRecordingMode.IDLE,
    )
    SideEffect {
        if (attachDisplacement != null && attachDisplacement.state !== attachDropletState) {
            attachDisplacement.state = attachDropletState
        }
    }
    DisposableEffect(room.roomId, attachDisplacement) {
        onDispose {
            attachDisplacement?.clearAttachment()
        }
    }

    val replySnapshot = replyDisplacement?.captureCompositionSnapshot()

    Column(
        modifier = modifier.fillMaxWidth(),
    ) {
        // 紧凑二级菜单浮层：采用水滴吸附展开/收回物理引擎与连续液桥（zIndex 置于输入栏后一层，
        // 使向下延伸的液桥与按钮帽自然隐藏在真实 + 按钮下方，避免玻璃圆帽遮挡 + 图标）
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(0f)
                .graphicsLayer {
                    translationY = if (replyDisplacement != null && replySnapshot != null) {
                        ComposerListDisplacement.computeUpperChromeCompensationPx(
                            panelHeightPx = replySnapshot.effectiveHeightDp.toPx(),
                            progress = replyDisplacement.progress,
                            isInLayout = replySnapshot.isInLayout,
                            isSettledOpen = replySnapshot.isSettledOpen,
                        )
                    } else {
                        0f
                    }
                }
                .onSizeChanged { size ->
                    attachDisplacement?.updateMeasuredHeight(with(density) { size.height.toDp() })
                },
            contentAlignment = Alignment.BottomEnd,
        ) {
            val availableWidthDp = maxWidth.value.coerceAtLeast(0f)
            val endPadding = resolveAttachPopoverEndPaddingDp(
                availableWidthDp = availableWidthDp,
                popoverWidthDp = DESKTOP_ATTACH_POPOVER_WIDTH_DP,
                preferredEndPaddingDp = DESKTOP_ATTACH_POPOVER_END_PADDING_DP,
            ).dp
            DropletAdhesionPanelHost(
                state = attachDropletState,
                anchorPivotX = 0.84f,
                panelCornerRadius = 20.dp,
                anchorBelowGap = 8.dp,
                shadowBleed = DESKTOP_ATTACH_POPOVER_SHADOW_BLEED,
                dismissImmediately = recMode != VoiceRecordingMode.IDLE,
                modifier = Modifier.padding(end = endPadding, bottom = 2.dp),
            ) {
                val attachActions = remember(room.roomId, room.isGroup, onOpenAiSummary) {
                    buildList {
                        if (room.isGroup) {
                            add(ComposerAttachAction(ComposerAttachActionKind.MENTION, "@ 成员") { insertAtTrigger() })
                        }
                        add(ComposerAttachAction(ComposerAttachActionKind.IMAGE, "图片") { pickImages() })
                        add(ComposerAttachAction(ComposerAttachActionKind.VIDEO, "视频") { pickVideos() })
                        add(ComposerAttachAction(ComposerAttachActionKind.PASTE_IMAGE, "粘贴图片") { pasteClipboardMedia() })
                        add(ComposerAttachAction(ComposerAttachActionKind.FILE, "文件") { pickFiles() })
                        add(ComposerAttachAction(ComposerAttachActionKind.VOICE, "语音") { enterVoiceStandby() })
                        add(
                            ComposerAttachAction(ComposerAttachActionKind.AI_SUMMARY, "消息总结") {
                                showAttachPanel = false
                                onOpenAiSummary()
                            },
                        )
                    }
                }
                GlassPanel(
                    role = GlassPanelRole.POPOVER,
                    shape = ComposerAttachPopoverShape,
                ) {
                    ComposerAttachActionGrid(
                        actions = attachActions,
                        labelColor = liuli.onGlass,
                        hoverTileColor = liuli.onGlass.copy(alpha = 0.09f),
                        columns = 3,
                        circleSize = 44.dp,
                        iconSize = 21.dp,
                        labelFontSizeSp = 11.5f,
                        fontFamily = fontFamily,
                        horizontalSpacing = 6.dp,
                        verticalSpacing = 4.dp,
                        tileWidth = 72.dp,
                        enableHoverHighlight = true,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    )
                }
            }
        }

        val currentOnCoreHeightChanged by rememberUpdatedState(onCoreHeightChanged)
        val coreHeightTrackerPx = remember(room.roomId) { intArrayOf(0, -1) }
        val flushCoreHeight: () -> Unit = {
            val pendingPx = coreHeightTrackerPx[0]
            if (pendingPx > 0 && pendingPx != coreHeightTrackerPx[1]) {
                coreHeightTrackerPx[1] = pendingPx
                currentOnCoreHeightChanged(with(density) { pendingPx.toDp() })
            }
        }
        SideEffect { flushCoreHeight() }

        DesktopComposerCoreColumnLayout(
            spacing = 6.dp,
            verticalPaddingTotal = 14.dp,
            onBaseCoreHeightPxMeasured = { basePx ->
                coreHeightTrackerPx[0] = basePx
            },
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(2f)
                .padding(top = 4.dp, bottom = 10.dp)
                .onPlaced { flushCoreHeight() }
                .onGloballyPositioned { coords ->
                    flushCoreHeight()
                    val bounds = coords.boundsInRoot()
                    if (composerBoundsInRoot != bounds) {
                        composerBoundsInRoot = bounds
                        dragController?.updateComposerDropTarget(
                            boundsInRoot = bounds,
                            acceptsDrop = voiceRecorder.mode == VoiceRecordingMode.IDLE,
                        )
                    }
                },
        ) {
            // @ 提及自动补全浮层（独立隔离，正常打字不触发 ChatComposer 重组）
            if (room.isGroup) {
                ComposerMentionAutocompletePopup(
                    store = store,
                    roomId = room.roomId,
                    textState = textState,
                    inputBarDropletController = inputBarDropletController,
                    onPickMention = { userId, displayText, isAll, atStartIndex ->
                        insertMentionFromPicker(userId, displayText, isAll, atStartIndex)
                    },
                )
            }

            // 上方浮层卡片（编辑重发 / 回复预览 / 待发送附件 / 文件上传进度）从输入框正中心水滴弹出并带动输入框弹性回弹
            ComposerAboveOverlayHost(
                store = store,
                roomId = room.roomId,
                editAndResendTarget = editAndResendTarget,
                pendingAttachments = pendingAttachments,
                sendOriginalImages = sendOriginalImages,
                onToggleSendOriginalImages = { sendOriginalImages = !sendOriginalImages },
                sendOriginalVideos = sendOriginalVideos,
                onToggleSendOriginalVideos = { sendOriginalVideos = !sendOriginalVideos },
                ffmpegAvailable = ffmpegAvailable,
                transitionController = transitionController,
                inputBarDropletController = inputBarDropletController,
                replyDisplacement = replyDisplacement,
                editResendDisplacement = editResendDisplacement,
                onJumpToReply = onJumpToReply,
                onCancelEditAndResend = { cancelEditAndResend() },
                onRequestFocus = { requestComposerFocus() },
                onPreviewImages = onPreviewImages,
                onPreviewVideo = onPreviewVideo,
            )

            if (recMode == VoiceRecordingMode.IDLE) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layoutId(DESKTOP_MARKDOWN_BANNER_LAYOUT_ID),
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
                        accentColor = liuli.brand,
                        titleColor = liuli.onGlass,
                        subtitleColor = liuli.onGlassSecondary,
                        dividerColor = liuli.hairline,
                        expandedShape = ComposerOverlayPanelShape,
                        compactShape = CircleShape,
                        appFontFamily = fontFamily,
                        modifier = Modifier.padding(vertical = 2.dp),
                        surface = { shape, content ->
                            GlassPanel(
                                role = GlassPanelRole.CAPSULE,
                                elevated = true,
                                shape = shape,
                                modifier = Modifier.focusProperties { canFocus = false },
                            ) {
                                content()
                            }
                        },
                    )
                }
            }

            // 对齐安卓版 Hikaria：左侧悬浮胶囊输入框 + 右侧独立圆形发送/语音按钮
            var isHoldGestureActive by remember(room.roomId) { mutableStateOf(false) }
        var holdInCancelZone by remember(room.roomId) { mutableStateOf(false) }
        var holdLockFraction by remember(room.roomId) { mutableFloatStateOf(0f) }
        var showHoldOverlay by remember(room.roomId) { mutableStateOf(false) }
        val exitZoneWidthPx = with(density) { 44.dp.toPx() }

        LaunchedEffect(isHoldGestureActive, room.roomId) {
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
                .zIndex(2f)
                .then(
                    if (recMode != VoiceRecordingMode.IDLE) {
                        Modifier
                            .focusRequester(recordingFocusRequester)
                            .focusable()
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.key) {
                                    Key.Escape -> {
                                        voiceRecorder.cancel()
                                        true
                                    }
                                    Key.Enter, Key.NumPadEnter -> {
                                        if (recMode == VoiceRecordingMode.LOCKED || recMode == VoiceRecordingMode.PAUSED_PREVIEW) {
                                            sendVoiceRecording()
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    Key.Spacebar -> {
                                        when (recMode) {
                                            VoiceRecordingMode.READY -> {
                                                beginVoiceCapture(VoiceRecordingMode.LOCKED)
                                                true
                                            }
                                            VoiceRecordingMode.LOCKED -> {
                                                voiceRecorder.pause()
                                                true
                                            }
                                            VoiceRecordingMode.PAUSED_PREVIEW -> {
                                                voiceRecorder.previewPcm?.let { DesktopVoicePlaybackController.togglePreview(it) }
                                                true
                                            }
                                            else -> false
                                        }
                                    }
                                    else -> false
                                }
                            }
                    } else {
                        Modifier
                    },
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            when (recMode) {
                VoiceRecordingMode.READY,
                VoiceRecordingMode.HOLD_RECORDING -> {
                    GlassPanel(
                        role = GlassPanelRole.CAPSULE,
                        shape = pillShape,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .voiceStandbyPressGesture(
                                        key = room.roomId,
                                        mode = recMode,
                                        shouldIgnoreDown = { pos ->
                                            recMode == VoiceRecordingMode.READY && pos.x < exitZoneWidthPx
                                        },
                                        onBeginHoldCapture = { beginVoiceCapture(VoiceRecordingMode.HOLD_RECORDING) },
                                        onLock = { voiceRecorder.lock() },
                                        onDiscardToReady = { voiceRecorder.discardToReady() },
                                        onSend = { sendVoiceRecording() },
                                        onHoldStateChanged = { active, inCancel, _, lockFrac ->
                                            isHoldGestureActive = active
                                            holdInCancelZone = inCancel
                                            holdLockFraction = lockFrac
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
                                            tint = liuli.brand,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "点击或长按开始录音",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = liuli.onGlass,
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        VoiceRecordingPulseDot()
                                        Text(
                                            text = VoiceWaveformCodec.formatRecordingTimer(voiceRecorder.elapsedMs),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = liuli.onGlass,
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
                                                barColor = liuli.brand,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = "← 取消  ↑ 锁定",
                                                fontSize = 11.sp,
                                                color = liuli.onGlassSecondary,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }

                            if (recMode == VoiceRecordingMode.READY) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 7.dp)
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable { voiceRecorder.cancel() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Close,
                                        contentDescription = "退出录音",
                                        tint = liuli.onGlassSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                VoiceRecordingMode.LOCKED -> {
                    GlassPanel(
                        role = GlassPanelRole.CAPSULE,
                        shape = pillShape,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VoiceRecordingPulseDot()
                            Text(
                                text = VoiceWaveformCodec.formatRecordingTimer(voiceRecorder.elapsedMs),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = liuli.onGlass,
                            )
                            VoiceRecordingLiveWaveform(
                                amplitudes = voiceRecorder.liveAmplitudes,
                                barColor = liuli.brand,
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
                                    .background(liuli.onGlass.copy(alpha = 0.08f))
                                    .clickable { voiceRecorder.pause() },
                                contentAlignment = Alignment.Center,
                            ) {
                                VoicePauseBarsIcon(tint = liuli.onGlass, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }

                VoiceRecordingMode.PAUSED_PREVIEW -> {
                    ComposerVoicePausedPreviewPill(
                        voiceRecorder = voiceRecorder,
                        store = store,
                        pillShape = pillShape,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp),
                    )
                }

                VoiceRecordingMode.IDLE -> {
                    val capsuleBorderModifier = when {
                        isInAppDropHover || isExternalDragActive ->
                            Modifier.border(2.dp, liuli.brand, pillShape)
                        isInAppDragActive ->
                            Modifier.border(1.2.dp, liuli.brand.copy(alpha = 0.50f), pillShape)
                        editAndResendTarget != null ->
                            Modifier.border(1.dp, liuli.brand.copy(alpha = 0.55f), pillShape)
                        else -> Modifier
                    }
                    GlassPanel(
                        role = GlassPanelRole.CAPSULE,
                        shape = pillShape,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp)
                            .onGloballyPositioned { transitionController?.updateInputPillRect(it) }
                        .dropletAnchorBar(inputBarDropletController)
                            .then(capsuleBorderModifier),
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            var inputLayoutLineCount by remember(room.roomId) { mutableIntStateOf(1) }
                            var manualInputHeightDp by remember(room.roomId) { mutableStateOf<Dp?>(null) }
                            val inputLineHeight = with(density) {
                                (chatFontSizeSp * 1.38f).sp.toDp()
                            }
                            val collapsedInputHeight = inputLineHeight * DESKTOP_COMPOSER_EXPANSION_TRIGGER_LINES +
                                DesktopComposerInputVerticalPadding * 2 + 2.dp
                            val availableHeight = maxHeight
                                .takeIf { it.value.isFinite() && it > 0.dp }
                                ?: DesktopComposerFallbackAvailableHeight
                            val isInputExpanded = inputLayoutLineCount > DESKTOP_COMPOSER_EXPANSION_TRIGGER_LINES
                            val expandedTextHeightLimit = (availableHeight - DesktopComposerHeightHandleHeight)
                                .coerceAtLeast(collapsedInputHeight)
                            val defaultExpandedTextHeight = (DesktopComposerMaxHeight - DesktopComposerHeightHandleHeight)
                                .coerceAtLeast(collapsedInputHeight)
                                .coerceAtMost(expandedTextHeightLimit)
                            val inputTextHeight = if (isInputExpanded) {
                                manualInputHeightDp
                                    ?.coerceIn(collapsedInputHeight, expandedTextHeightLimit)
                                    ?: defaultExpandedTextHeight
                            } else {
                                collapsedInputHeight
                            }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                ) {
                                if (isInputExpanded) {
                                    DesktopComposerHeightHandle(
                                        onDragDeltaDp = { deltaDp ->
                                            val startHeight = manualInputHeightDp ?: inputTextHeight
                                            manualInputHeightDp = (startHeight + deltaDp.dp)
                                                .coerceIn(collapsedInputHeight, expandedTextHeightLimit)
                                        },
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                ComposerToggleButton(
                                    active = showStickerPanel,
                                    modifier = if (stickerDropletState != null) {
                                        Modifier.dropletAnchorButton(stickerDropletState)
                                    } else {
                                        Modifier
                                    },
                                    onClick = {
                                        if (showStickerPanel) {
                                            requestComposerFocus()
                                        } else if (showAttachPanel) {
                                            showAttachPanel = false
                                        }
                                        onToggleStickerPanel()
                                    },
                                ) {
                                    val iconModifier = Modifier
                                        .size(21.dp)
                                        .graphicsLayer {
                                            if (stickerDropletState != null) {
                                                val snap = stickerDropletState.frame
                                                val sc = 1f + snap.p.coerceIn(0f, 1f) * 0.05f
                                                scaleX = sc
                                                scaleY = sc
                                                rotationZ = snap.iconAnim.coerceIn(-14f, 14f)
                                            }
                                        }
                                    if (showStickerPanel) {
                                        ComposerKeyboardIcon(
                                            tint = liuli.brand,
                                            modifier = iconModifier,
                                        )
                                    } else {
                                        ComposerSmileyIcon(
                                            tint = liuli.onGlass,
                                            modifier = iconModifier,
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (isInputExpanded && manualInputHeightDp != null) {
                                                Modifier.height(inputTextHeight)
                                            } else {
                                                Modifier.heightIn(min = 38.dp, max = inputTextHeight)
                                            },
                                        )
                                        .pointerInput(Unit) {
                                            detectTapGestures {
                                                if (showAttachPanel) showAttachPanel = false
                                                requestComposerFocus()
                                            }
                                        }
                                        .padding(horizontal = 4.dp, vertical = DesktopComposerInputVerticalPadding),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    ComposerPlaceholderOverlay(
                                        store = store,
                                        textState = textState,
                                        chatFontSizeSp = chatFontSizeSp,
                                    )
                                    val inputTextStyle = remember(liuli.onGlass, chatFontSizeSp, fontFamily) {
                                        TextStyle(
                                            color = liuli.onGlass,
                                            fontSize = chatFontSizeSp.sp,
                                            lineHeight = (chatFontSizeSp * 1.38f).sp,
                                            fontFamily = fontFamily,
                                        )
                                    }
                                    val inputCursorBrush = remember(liuli.brand) { SolidColor(liuli.brand) }
                                    val composerMarkdownStyle = remember(
                                        liuli.onGlass,
                                        liuli.brand,
                                        liuli.onGlassSecondary,
                                        liuli.isDark,
                                        chatFontSizeSp,
                                    ) {
                                        ComposerMarkdownVisualStyle(
                                            textColor = liuli.onGlass,
                                            accentColor = liuli.brand,
                                            secondaryTextColor = liuli.onGlassSecondary,
                                            codeTextColor = liuli.onGlass,
                                            codeBackgroundColor = liuli.onGlass.copy(alpha = if (liuli.isDark) 0.12f else 0.08f),
                                            highlightBackgroundColor = if (liuli.isDark) Color(0x52FACC15) else Color(0x70FEF08A),
                                            spoilerTextColor = liuli.onGlass.copy(alpha = if (liuli.isDark) 0.52f else 0.46f),
                                            spoilerBackgroundColor = liuli.onGlass.copy(alpha = if (liuli.isDark) 0.22f else 0.16f),
                                            quoteTextColor = liuli.onGlass.copy(alpha = 0.80f),
                                            quotePrefixColor = liuli.brand.copy(alpha = 0.78f),
                                            headingColor = liuli.onGlass,
                                            mathColor = liuli.brand,
                                            syntaxMarkerColor = liuli.onGlassSecondary.copy(alpha = 0.50f),
                                            baseFontSizeSp = chatFontSizeSp,
                                        )
                                    }
                                    val currentBannerSettingEnabled by rememberUpdatedState(composerMarkdownSettingEnabled)
                                    DesktopComposerContextMenuHost(
                                        textState = textState,
                                        composerMarkdownEnabled = effectiveMarkdownEnabled,
                                        onSyncDraft = { store.updateDraft(room.roomId, textState.text.toString()) },
                                        onTryPasteMedia = { tryPasteClipboardMediaToAttachments(pendingAttachments) },
                                        onTextPasted = { pasted, fullDraft, forcePlain ->
                                            markdownBannerState = markdownBannerState.onPaste(
                                                pastedText = pasted,
                                                fullDraft = fullDraft,
                                                settingEnabled = currentBannerSettingEnabled,
                                                forcePlainText = forcePlain,
                                            )
                                        },
                                        onRequestFocus = { requestComposerFocus() },
                                        onEndComposition = { DesktopInputFocusBridge.endActiveComposition(hostWindow) },
                                        externalLinkDialogRequest = linkDialogRequest,
                                        onConsumeExternalLinkDialogRequest = { seq ->
                                            if (linkDialogRequest?.first == seq) {
                                                linkDialogRequest = null
                                            }
                                        },
                                    ) {
                                    DesktopComposerMarkdownTextField(
                                        roomId = room.roomId,
                                        textState = textState,
                                        inputTextStyle = inputTextStyle,
                                        inputCursorBrush = inputCursorBrush,
                                        effectiveMarkdownEnabled = effectiveMarkdownEnabled,
                                        composerMarkdownStyle = composerMarkdownStyle,
                                        onMarkdownPasteDetected = { pasted ->
                                            markdownBannerState = markdownBannerState.onPasteDetected(
                                                pastedText = pasted,
                                                settingEnabled = currentBannerSettingEnabled,
                                            )
                                        },
                                        onLineCountChanged = { nextLineCount ->
                                            if (inputLayoutLineCount != nextLineCount) {
                                                inputLayoutLineCount = nextLineCount
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(inputFocusRequester)
                                            .onGloballyPositioned { coords ->
                                                transitionController?.updateInputFieldRect(coords)
                                                val nextBounds = coords.boundsInRoot()
                                                if (inputFieldBoundsInRoot != nextBounds) {
                                                    inputFieldBoundsInRoot = nextBounds
                                                }
                                            }
                                            .graphicsLayer { alpha = transitionController?.composerFieldAlpha ?: 1f }
                                            .onFocusChanged { state ->
                                                isInputFocused = state.isFocused
                                                if (state.isFocused) {
                                                    DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(
                                                        window = hostWindow,
                                                        fallbackFieldRectInRoot = inputFieldBoundsInRoot,
                                                    )
                                                }
                                            }
                                            .onPreviewKeyEvent { event ->
                                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                val hasComposition = textState.composition != null

                                                // Ctrl+Shift+V / Cmd+Shift+V：以纯文本形式粘贴并触发切换横幅
                                                if ((event.isCtrlPressed || event.isMetaPressed) &&
                                                    event.isShiftPressed &&
                                                    !event.isAltPressed &&
                                                    event.key == Key.V
                                                ) {
                                                    if (hasComposition) {
                                                        DesktopInputFocusBridge.endActiveComposition(hostWindow)
                                                    }
                                                    val pasted = readDesktopClipboardText()?.let {
                                                        pastePlainTextIntoTextFieldState(textState, it)
                                                    }
                                                    if (pasted != null) {
                                                        val fullDraft = textState.text.toString()
                                                        store.updateDraft(room.roomId, fullDraft)
                                                        markdownBannerState = markdownBannerState.onPaste(
                                                            pastedText = pasted,
                                                            fullDraft = fullDraft,
                                                            settingEnabled = composerMarkdownSettingEnabled,
                                                            forcePlainText = true,
                                                        )
                                                    }
                                                    requestComposerFocus()
                                                    return@onPreviewKeyEvent true
                                                }

                                                // Ctrl+V / Cmd+V 优先处理剪贴板图片、视频或文件；纯文本模式粘贴 Markdown 时触发横幅
                                                if ((event.isCtrlPressed || event.isMetaPressed) &&
                                                    !event.isShiftPressed &&
                                                    !event.isAltPressed &&
                                                    event.key == Key.V
                                                ) {
                                                    if (tryPasteClipboardMediaToAttachments(pendingAttachments)) {
                                                        requestComposerFocus()
                                                        return@onPreviewKeyEvent true
                                                    }
                                                    if (!effectiveMarkdownEnabled && !hasComposition) {
                                                        val rawClip = readDesktopClipboardText()
                                                        if (!rawClip.isNullOrEmpty()) {
                                                            val normalized = rawClip.replace("\r\n", "\n").replace('\r', '\n')
                                                            markdownBannerState = markdownBannerState.onPasteDetected(
                                                                pastedText = normalized,
                                                                settingEnabled = composerMarkdownSettingEnabled,
                                                            )
                                                        }
                                                    }
                                                }

                                                // Markdown 快捷格式化快捷键（选中文字且无 IME 组合态时生效）
                                                if (!hasComposition && !textState.selection.collapsed) {
                                                    val formatAction = resolveDesktopComposerFormatShortcut(
                                                        key = event.key,
                                                        isPrimaryModifierPressed = event.isCtrlPressed || event.isMetaPressed,
                                                        isShiftPressed = event.isShiftPressed,
                                                        isAltPressed = event.isAltPressed,
                                                    )
                                                    if (formatAction != null) {
                                                        if (formatAction == ComposerFormatAction.LINK) {
                                                            val sel = textState.selection
                                                            linkDialogSeq += 1L
                                                            linkDialogRequest = linkDialogSeq to (sel.min to sel.max)
                                                        } else {
                                                            applyFormatActionToDesktopField(
                                                                textState = textState,
                                                                action = formatAction,
                                                                onSyncDraft = { store.updateDraft(room.roomId, textState.text.toString()) },
                                                                onRequestFocus = { requestComposerFocus() },
                                                                onEndComposition = { DesktopInputFocusBridge.endActiveComposition(hostWindow) },
                                                            )
                                                        }
                                                        return@onPreviewKeyEvent true
                                                    }
                                                }

                                                // 输入框为空且无待定组合文本时，按 Backspace 删除最后一个待发送附件
                                                if (event.key == Key.Backspace &&
                                                    !event.isCtrlPressed &&
                                                    !event.isMetaPressed &&
                                                    !event.isAltPressed &&
                                                    shouldRemoveLastPendingAttachmentOnBackspace(
                                                        text = textState.text.toString(),
                                                        selectionStart = textState.selection.start,
                                                        selectionEnd = textState.selection.end,
                                                        hasComposition = hasComposition,
                                                        hasPendingAttachments = pendingAttachments.isNotEmpty(),
                                                    )
                                                ) {
                                                    removeLastPendingAttachment(pendingAttachments)
                                                    return@onPreviewKeyEvent true
                                                }

                                                // 实时 Markdown 渲染开启时，视觉偏移 0 处（如 "# |Title"、"==|Markdown=="）
                                                // BTF2 默认退格不会触发 InputTransformation，此处原子移除前置隐藏标记
                                                if (event.key == Key.Backspace &&
                                                    !event.isCtrlPressed &&
                                                    !event.isMetaPressed &&
                                                    !event.isAltPressed &&
                                                    tryHandleCollapsedBackspaceAtVisualStart(
                                                        textState = textState,
                                                        composerMarkdownEnabled = effectiveMarkdownEnabled,
                                                        hasComposition = hasComposition,
                                                    )
                                                ) {
                                                    store.updateDraft(room.roomId, textState.text.toString())
                                                    return@onPreviewKeyEvent true
                                                }

                                                val isImeSensitiveKey = event.key == Key.Enter ||
                                                    event.key == Key.NumPadEnter ||
                                                    event.key == Key.Escape ||
                                                    event.key == Key.DirectionUp ||
                                                    event.key == Key.DirectionDown
                                                if (!shouldInterceptComposerKeyDuringIme(hasComposition, isImeSensitiveKey)) {
                                                    return@onPreviewKeyEvent false
                                                }

                                                if (event.key == Key.DirectionUp && !event.isAltPressed) {
                                                    if ((event.isCtrlPressed || event.isMetaPressed) && !event.isShiftPressed) {
                                                        // Ctrl + ↑ 选择上一条消息进行回复
                                                        moveReplySelection(-1)
                                                        return@onPreviewKeyEvent true
                                                    } else if (!event.isCtrlPressed &&
                                                        !event.isMetaPressed &&
                                                        !event.isShiftPressed &&
                                                        textState.text.isEmpty() &&
                                                        pendingAttachments.isEmpty() &&
                                                        !isLoadingEditAttachments
                                                    ) {
                                                        // 空输入框按 ↑ 编辑重发自己上一条消息（对齐 Icalingua++）
                                                        val target = findLastEditableOwnMessage(resolveCurrentMessages())
                                                        if (target != null) {
                                                            loadMessageIntoComposer(target, asEditAndResend = !target.deleted)
                                                            return@onPreviewKeyEvent true
                                                        }
                                                    }
                                                }

                                                if (event.key == Key.DirectionDown &&
                                                    (event.isCtrlPressed || event.isMetaPressed) &&
                                                    !event.isAltPressed &&
                                                    !event.isShiftPressed
                                                ) {
                                                    // Ctrl + ↓ 选择下一条消息进行回复
                                                    moveReplySelection(1)
                                                    return@onPreviewKeyEvent true
                                                }

                                                if (event.key == Key.Escape) {
                                                    when {
                                                        showAttachPanel -> {
                                                            showAttachPanel = false
                                                            return@onPreviewKeyEvent true
                                                        }
                                                        editAndResendTarget != null -> {
                                                            cancelEditAndResend()
                                                            return@onPreviewKeyEvent true
                                                        }
                                                        store.replyingTo?.roomId == room.roomId -> {
                                                            store.startReply(null)
                                                            return@onPreviewKeyEvent true
                                                        }
                                                    }
                                                }

                                                if (event.key == Key.Enter || event.key == Key.NumPadEnter) {
                                                    val shouldSend = if (store.prefsState.enterToSend) {
                                                        !event.isShiftPressed
                                                    } else {
                                                        event.isCtrlPressed || event.isMetaPressed
                                                    }
                                                    if (shouldSend) {
                                                        sendCurrentPayload()
                                                        return@onPreviewKeyEvent true
                                                    }
                                                    if (applyComposerNewline(textState, effectiveMarkdownEnabled)) {
                                                        store.updateDraft(room.roomId, textState.text.toString())
                                                        return@onPreviewKeyEvent true
                                                    }
                                                    if (store.prefsState.enterToSend && event.isShiftPressed) {
                                                        textState.edit {
                                                            val s = selection.min.coerceIn(0, length)
                                                            val e = selection.max.coerceIn(s, length)
                                                            replace(s, e, "\n")
                                                            selection = TextRange(s + 1)
                                                        }
                                                        store.updateDraft(room.roomId, textState.text.toString())
                                                        return@onPreviewKeyEvent true
                                                    }
                                                }
                                                false
                                            },
                                    )
                                    }
                                }

                                val attachIconTint by animateColorAsState(
                                    targetValue = if (showAttachPanel) liuli.brand else liuli.onGlass,
                                    animationSpec = tween(160),
                                    label = "desktop_attach_plus_tint",
                                )
                                ComposerToggleButton(
                                    active = showAttachPanel,
                                    modifier = Modifier.dropletAnchorButton(attachDropletState),
                                    onClick = {
                                        val opening = !showAttachPanel
                                        showAttachPanel = opening
                                        if (opening && showStickerPanel) {
                                            onToggleStickerPanel()
                                        } else if (!opening) {
                                            requestComposerFocus()
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Add,
                                        contentDescription = if (showAttachPanel) "收起更多" else "显示更多",
                                        tint = attachIconTint,
                                        modifier = Modifier
                                            .size(21.dp)
                                            .graphicsLayer { rotationZ = attachDropletState.iconRotationDeg },
                                    )
                                }
                            }
                            }

                            if (isInAppDragActive) {
                                val activePayload = dragController?.activeDrag?.payload
                                val isTextLike = activePayload is DesktopDragPayload.Text || activePayload is DesktopDragPayload.FaceToken
                                val hintShape = RoundedCornerShape(12.dp)
                                GlassPanel(
                                    role = GlassPanelRole.CAPSULE,
                                    elevated = isInAppDropHover,
                                    shape = hintShape,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .border(
                                            width = if (isInAppDropHover) 1.5.dp else 0.75.dp,
                                            color = if (isInAppDropHover) liuli.brand else liuli.brand.copy(alpha = 0.45f),
                                            shape = hintShape,
                                        ),
                                ) {
                                    Text(
                                        text = when {
                                            isInAppDropHover && isTextLike -> "松开插入文字"
                                            isInAppDropHover -> "松开添加到输入框"
                                            else -> "拖到此处添加到输入框"
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isInAppDropHover) liuli.brand else liuli.onGlassSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    )
                                }
                                }
                            }
                        }
                    }
                }
            }

            if (recMode == VoiceRecordingMode.READY || recMode == VoiceRecordingMode.HOLD_RECORDING || isHoldGestureActive) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .onGloballyPositioned { transitionController?.updateSendButtonRect(it) }
                        .voiceStandbyPressGesture(
                            key = room.roomId,
                            mode = recMode,
                            onBeginHoldCapture = { beginVoiceCapture(VoiceRecordingMode.HOLD_RECORDING) },
                            onLock = { voiceRecorder.lock() },
                            onDiscardToReady = { voiceRecorder.discardToReady() },
                            onSend = { sendVoiceRecording() },
                            onHoldStateChanged = { active, inCancel, _, lockFrac ->
                                isHoldGestureActive = active
                                holdInCancelZone = inCancel
                                holdLockFraction = lockFrac
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (recMode == VoiceRecordingMode.HOLD_RECORDING && showHoldOverlay) {
                        VoiceMicHoldOverlay(
                            amplitude = voiceRecorder.currentAmplitude,
                            dragUpFraction = holdLockFraction,
                            cancelHighlight = holdInCancelZone,
                        )
                    } else {
                        GlassPanel(
                            role = GlassPanelRole.CAPSULE,
                            shape = CircleShape,
                            containerColor = liuli.brand,
                            modifier = Modifier.size(46.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                VoiceMicIcon(
                                    tint = liuli.onBrand,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                val isVoiceSend = recMode == VoiceRecordingMode.LOCKED ||
                    recMode == VoiceRecordingMode.PAUSED_PREVIEW
                ComposerSendButtonLeaf(
                    textState = textState,
                    pendingAttachments = pendingAttachments,
                    isVoiceSend = isVoiceSend,
                    transitionController = transitionController,
                    onSend = {
                        if (isVoiceSend) {
                            sendVoiceRecording()
                        } else {
                            sendCurrentPayload()
                            requestComposerFocus()
                        }
                    },
                    onScheduleSend = {
                        openScheduleSendPicker(isVoice = isVoiceSend)
                    },
                )
            }
        }
        }
    }

    if (showScheduleSendDialog) {
        val preview = remember(scheduleDialogIsVoice, pendingAttachments.size, textState.text.toString()) {
            if (scheduleDialogIsVoice) {
                "[语音消息]"
            } else {
                val imgCount = pendingAttachments.count { it.isImage }
                val vidCount = pendingAttachments.count { it.isVideo }
                val fileCount = pendingAttachments.count { !it.isImage && !it.isVideo }
                val prefix = buildString {
                    if (imgCount > 0) append(if (imgCount > 1) "[${imgCount} 张图片]" else "[图片]")
                    if (vidCount > 0) {
                        if (isNotEmpty()) append(" ")
                        append(if (vidCount > 1) "[${vidCount} 个视频]" else "[视频]")
                    }
                    if (fileCount > 0) {
                        if (isNotEmpty()) append(" ")
                        append(if (fileCount > 1) "[${fileCount} 个文件]" else "[文件]")
                    }
                }
                val text = textState.text.toString().trim()
                when {
                    prefix.isNotEmpty() && text.isNotEmpty() -> "$prefix $text"
                    prefix.isNotEmpty() -> prefix
                    else -> text
                }
            }
        }
        DesktopScheduleSendDialog(
            title = "定时发送",
            confirmLabel = "定时发送",
            previewText = preview.ifBlank { null },
            onDismiss = { showScheduleSendDialog = false },
            onConfirm = { scheduledAtMs, _ ->
                showScheduleSendDialog = false
                dispatchScheduledPayload(scheduledAtMs)
            },
        )
    }
}

@Composable
private fun DesktopComposerMarkdownTextField(
    roomId: Long,
    textState: TextFieldState,
    inputTextStyle: TextStyle,
    inputCursorBrush: SolidColor,
    effectiveMarkdownEnabled: Boolean,
    composerMarkdownStyle: ComposerMarkdownVisualStyle,
    onMarkdownPasteDetected: (String) -> Unit,
    onLineCountChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val inputScrollState = rememberScrollState()
    var inputTextLayoutResult by remember(roomId) { mutableStateOf<TextLayoutResult?>(null) }
    val currentOnPasteDetected by rememberUpdatedState(onMarkdownPasteDetected)
    val rawDraftText = if (effectiveMarkdownEnabled) textState.text.toString() else ""
    val cachedMarkdownPlan = remember(rawDraftText, effectiveMarkdownEnabled, composerMarkdownStyle) {
        if (effectiveMarkdownEnabled && rawDraftText.isNotEmpty()) {
            ComposerMarkdownTransformer.buildPlan(rawDraftText, composerMarkdownStyle)
        } else {
            null
        }
    }
    val composerOutputTransformation = remember(effectiveMarkdownEnabled, composerMarkdownStyle) {
        if (effectiveMarkdownEnabled) {
            ComposerMarkdownOutputTransformation(composerMarkdownStyle)
        } else {
            null
        }
    }
    val composerInputTransformation = remember(effectiveMarkdownEnabled, textState) {
        if (effectiveMarkdownEnabled) {
            ComposerMarkdownInputTransformation(
                hasActiveComposition = { textState.composition != null },
                onMarkdownPasteDetected = { pasted -> currentOnPasteDetected(pasted) },
            )
        } else {
            null
        }
    }

    BasicTextField(
        state = textState,
        textStyle = inputTextStyle,
        cursorBrush = inputCursorBrush,
        scrollState = inputScrollState,
        inputTransformation = composerInputTransformation,
        outputTransformation = composerOutputTransformation,
        decorator = TextFieldDecorator { innerTextField ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .composerMarkdownCanvasDecoration(
                        plan = cachedMarkdownPlan,
                        textLayoutResult = inputTextLayoutResult,
                        scrollState = inputScrollState,
                        style = composerMarkdownStyle,
                    ),
            ) {
                innerTextField()
            }
        },
        lineLimits = TextFieldLineLimits.MultiLine(
            maxHeightInLines = DESKTOP_COMPOSER_MAX_VISIBLE_LINES,
        ),
        onTextLayout = { getResult ->
            val layout = getResult()
            if (inputTextLayoutResult !== layout) {
                inputTextLayoutResult = layout
            }
            onLineCountChanged(layout?.lineCount?.coerceAtLeast(1) ?: 1)
        },
        modifier = modifier,
    )
}

@Composable
private fun DesktopComposerCoreColumnLayout(
    spacing: Dp,
    verticalPaddingTotal: Dp,
    onBaseCoreHeightPxMeasured: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier,
    ) { measurables, constraints ->
        val spacingPx = spacing.roundToPx()
        val extraPadPx = verticalPaddingTotal.roundToPx()
        val childConstraints = constraints.copy(minHeight = 0)
        val placeables = ArrayList<androidx.compose.ui.layout.Placeable>(measurables.size)
        var maxWidth = constraints.minWidth
        var totalHeight = 0
        var visibleCount = 0
        var baseHeight = 0
        var baseVisibleCount = 0

        for (i in measurables.indices) {
            val measurable = measurables[i]
            val isDisplacedBanner = measurable.layoutId == DESKTOP_REPLY_BANNER_LAYOUT_ID ||
                measurable.layoutId == DESKTOP_EDIT_RESEND_BANNER_LAYOUT_ID ||
                measurable.layoutId == DESKTOP_MARKDOWN_BANNER_LAYOUT_ID
            val placeable = measurable.measure(childConstraints)
            placeables.add(placeable)
            if (placeable.width > maxWidth) maxWidth = placeable.width
            if (placeable.height > 0) {
                if (visibleCount > 0) totalHeight += spacingPx
                totalHeight += placeable.height
                visibleCount += 1
                if (!isDisplacedBanner) {
                    if (baseVisibleCount > 0) baseHeight += spacingPx
                    baseHeight += placeable.height
                    baseVisibleCount += 1
                }
            }
        }
        onBaseCoreHeightPxMeasured(baseHeight + extraPadPx)

        val layoutW = maxWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        val layoutH = totalHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(layoutW, layoutH) {
            var y = 0
            var placed = 0
            for (i in placeables.indices) {
                val placeable = placeables[i]
                if (placeable.height > 0) {
                    if (placed > 0) y += spacingPx
                    placeable.placeRelative(0, y)
                    y += placeable.height
                    placed += 1
                }
            }
        }
    }
}

@Composable
private fun DesktopComposerHeightHandle(
    onDragDeltaDp: (Float) -> Unit,
) {
    val density = LocalDensity.current
    val liuli = LocalLiuliPalette.current
    val currentOnDrag by rememberUpdatedState(onDragDeltaDp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(DesktopComposerHeightHandleHeight)
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR)))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        val deltaDp = -with(density) { dragAmount.toDp().value }
                        currentOnDrag(deltaDp)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(liuli.onGlassSecondary.copy(alpha = 0.42f)),
        )
    }
}

@Composable
private fun ComposerPlaceholderOverlay(
    store: AppStore,
    textState: TextFieldState,
    chatFontSizeSp: Float,
) {
    val isEmpty by remember(textState) {
        derivedStateOf { textState.text.isEmpty() }
    }
    if (!isEmpty) return
    val liuli = LocalLiuliPalette.current
    val placeholder by remember(store) {
        derivedStateOf { store.prefsState.effectiveComposerPlaceholder }
    }
    Text(
        text = placeholder,
        fontSize = chatFontSizeSp.sp,
        color = liuli.onGlassSecondary.copy(alpha = 0.60f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 2.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun ComposerSendButtonLeaf(
    textState: TextFieldState,
    pendingAttachments: List<PendingAttachmentItem>,
    isVoiceSend: Boolean,
    transitionController: MessageEnterTransitionController?,
    onSend: () -> Unit,
    onScheduleSend: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val canSend by remember(textState, pendingAttachments) {
        derivedStateOf { textState.text.isNotBlank() || pendingAttachments.isNotEmpty() }
    }
    val sendEnabled = isVoiceSend || canSend
    GlassPanel(
        role = GlassPanelRole.CAPSULE,
        shape = CircleShape,
        containerColor = if (sendEnabled) liuli.brand else null,
        modifier = Modifier.size(46.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .onGloballyPositioned { transitionController?.updateSendButtonRect(it) }
                .clip(CircleShape)
                .then(if (sendEnabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .onPointerEvent(PointerEventType.Press) { event ->
                    if (sendEnabled && event.buttons.isSecondaryPressed) {
                        event.changes.forEach { it.consume() }
                        onScheduleSend()
                    }
                }
                .combinedClickable(
                    enabled = sendEnabled,
                    onClick = onSend,
                    onLongClick = onScheduleSend,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Send,
                contentDescription = if (isVoiceSend) "发送语音（长按或右键定时发送）" else "发送（长按或右键定时发送）",
                tint = if (sendEnabled) liuli.onBrand else liuli.onGlassSecondary.copy(alpha = 0.70f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun VoiceRecordingPulseDot() {
    val transition = rememberInfiniteTransition(label = "rec_dot")
    val alphaState = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "rec_dot_alpha",
    )
    Box(
        modifier = Modifier
            .size(9.dp)
            .graphicsLayer { alpha = alphaState.value }
            .clip(CircleShape)
            .background(Color(0xFFEF4444)),
    )
}

@Composable
private fun ComposerVoicePausedPreviewPill(
    voiceRecorder: DesktopVoiceRecorder,
    store: AppStore,
    pillShape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val pcm = voiceRecorder.previewPcm
    val isPreviewPlaying = DesktopVoicePlaybackController.isPreviewMode &&
        DesktopVoicePlaybackController.isPlaying
    val previewProgress = if (DesktopVoicePlaybackController.isPreviewMode) {
        DesktopVoicePlaybackController.progress
    } else {
        0f
    }
    val previewTimeMs = if (DesktopVoicePlaybackController.isPreviewMode &&
        (DesktopVoicePlaybackController.isPlaying || DesktopVoicePlaybackController.isPaused)
    ) {
        DesktopVoicePlaybackController.currentPositionMs
    } else {
        voiceRecorder.previewDurationMs
    }

    GlassPanel(
        role = GlassPanelRole.CAPSULE,
        shape = pillShape,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable { voiceRecorder.discardToReady() },
                contentAlignment = Alignment.Center,
            ) {
                VoiceTrashIcon(tint = Color(0xFFEF4444), modifier = Modifier.size(17.dp))
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(ComposerVoicePreviewPillShape)
                    .background(liuli.brand)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(enabled = pcm != null) {
                            pcm?.let { DesktopVoicePlaybackController.togglePreview(it) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isPreviewPlaying) {
                        VoicePauseBarsIcon(tint = liuli.brand, modifier = Modifier.size(11.dp))
                    } else {
                        VoicePlayTriangleIcon(
                            tint = liuli.brand,
                            modifier = Modifier.padding(start = 1.dp).size(11.dp),
                        )
                    }
                }
                VoiceWaveformSeekBar(
                    waveform = voiceRecorder.previewWaveform,
                    progress = previewProgress,
                    playedColor = Color.White,
                    unplayedColor = Color.White.copy(alpha = 0.42f),
                    enabled = pcm != null,
                    onSeek = { frac ->
                        pcm?.let { DesktopVoicePlaybackController.seekPreview(it, frac) }
                    },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = VoiceWaveformCodec.formatVoiceDuration(previewTimeMs),
                    fontSize = 11.5.sp,
                    color = Color.White,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(liuli.onGlass.copy(alpha = 0.08f))
                    .clickable {
                        voiceRecorder.resume().onFailure { err ->
                            store.emitLocalToast(err.message ?: "无法继续录音")
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                VoiceMicIcon(tint = liuli.brand, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Immutable
private data class DesktopMentionPopupSnapshot(
    val startIndex: Int,
    val filteredMembers: List<GroupMember>,
    val showAllOption: Boolean,
    val isLoadingMembers: Boolean,
)

@Composable
private fun ComposerMentionAutocompletePopup(
    store: AppStore,
    roomId: Long,
    textState: TextFieldState,
    inputBarDropletController: DropletAnchorBarController,
    onPickMention: (userId: Long?, displayText: String, isAll: Boolean, atStartIndex: Int) -> Unit,
) {
    val mentionToken by remember(textState) {
        derivedStateOf {
            val txt = textState.text
            if (txt.indexOf('@') < 0) {
                null
            } else {
                GroupMentionPolicy.extractMentionQuery(txt.toString(), textState.selection.start)
            }
        }
    }
    val activeToken = mentionToken
    val hasActiveToken = activeToken != null

    val isBridgeConnected by remember(store) { derivedStateOf { store.isBridgeConnected } }
    LaunchedEffect(roomId, hasActiveToken, isBridgeConnected) {
        if (hasActiveToken && isBridgeConnected) {
            store.loadGroupMembersIfNeeded(roomId, forceIfStale = true)
        }
    }

    val groupMembers by remember(store, roomId) {
        derivedStateOf { store.groupMembersByRoom[roomId].orEmpty() }
    }
    val friendRemarks by remember(store) {
        derivedStateOf { store.friendRemarksByUserId }
    }
    val isLoadingMembers by remember(store, roomId) {
        derivedStateOf { roomId in store.loadingGroupMemberRoomIds }
    }
    val disableAtAll by remember(store) {
        derivedStateOf { store.prefsState.disableAtAll }
    }
    val filteredMembers = remember(activeToken, groupMembers, friendRemarks) {
        if (activeToken == null) {
            emptyList()
        } else {
            GroupMentionPolicy.filterAndSortMembers(groupMembers, activeToken.query, friendRemarks)
        }
    }
    val showAllOption = activeToken != null && !disableAtAll && GroupMentionPolicy.matchesAllMention(activeToken.query)
    val popupSnapshot = if (activeToken != null && (filteredMembers.isNotEmpty() || showAllOption || isLoadingMembers)) {
        DesktopMentionPopupSnapshot(
            startIndex = activeToken.startIndex,
            filteredMembers = filteredMembers,
            showAllOption = showAllOption,
            isLoadingMembers = isLoadingMembers,
        )
    } else {
        null
    }

    ComposerDropletVisibility(
        targetState = popupSnapshot,
        resetKey = roomId,
        style = ComposerDropletStyle.PANEL,
        pivotX = 0.14f,
        pivotY = 1f,
        shadowBleed = DESKTOP_COMPOSER_OVERLAY_SHADOW_BLEED,
        anchorBarController = inputBarDropletController,
        includeButtonCap = false,
        useExternalAnchorX = false,
        panelCornerRadius = 20.dp,
        modifier = Modifier,
    ) { snapshot ->
        val liuli = LocalLiuliPalette.current
        GlassPanel(
            role = GlassPanelRole.PANEL,
            shape = ComposerOverlayPanelShape,
            modifier = Modifier
                .width(300.dp)
                .heightIn(max = 260.dp),
        ) {
            val mentionListState = rememberLazyListState()
            Box(modifier = Modifier.fillMaxWidth()) {
                LazyColumn(
                    state = mentionListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                ) {
                    if (snapshot.showAllOption) {
                        item(key = "mention_all", contentType = "mention_all") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ComposerMentionRowShape)
                                    .clickable { onPickMention(null, "全体成员", true, snapshot.startIndex) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "@全体成员",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = liuli.brand,
                                )
                            }
                        }
                    }
                    items(
                        items = snapshot.filteredMembers,
                        key = { it.userId },
                        contentType = { "mention_member" },
                    ) { member ->
                        val subtitle = remember(member, friendRemarks) {
                            GroupMentionPolicy.formatMemberSubtitle(
                                member = member,
                                remark = friendRemarks[member.userId].orEmpty(),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ComposerMentionRowShape)
                                .clickable {
                                    onPickMention(member.userId, member.displayName, false, snapshot.startIndex)
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ChatAvatar(
                                id = member.userId,
                                name = member.displayName,
                                isGroup = false,
                                size = 24.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = member.displayName,
                                    fontSize = 13.sp,
                                    color = liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (subtitle.isNotBlank()) {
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
                    if (snapshot.filteredMembers.isEmpty() && snapshot.isLoadingMembers) {
                        item(key = "mention_loading", contentType = "mention_loading") {
                            Text(
                                text = "正在加载群成员...",
                                fontSize = 12.sp,
                                color = liuli.onGlassSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                DesktopVerticalScrollbarOverlay(listState = mentionListState, compact = true)
            }
        }
    }
}

@Composable
private fun ComposerAboveOverlayHost(
    store: AppStore,
    roomId: Long,
    editAndResendTarget: Message?,
    pendingAttachments: MutableList<PendingAttachmentItem>,
    sendOriginalImages: Boolean,
    onToggleSendOriginalImages: () -> Unit,
    sendOriginalVideos: Boolean,
    onToggleSendOriginalVideos: () -> Unit,
    ffmpegAvailable: Boolean,
    transitionController: MessageEnterTransitionController?,
    inputBarDropletController: DropletAnchorBarController,
    replyDisplacement: ComposerPanelDisplacementHandle? = null,
    editResendDisplacement: ComposerPanelDisplacementHandle? = null,
    onJumpToReply: (String) -> Unit,
    onCancelEditAndResend: () -> Unit,
    onRequestFocus: () -> Unit,
    onPreviewImages: (urls: List<String>, initialIndex: Int) -> Unit,
    onPreviewVideo: (DesktopVideoViewerTarget) -> Unit,
) {
    val density = LocalDensity.current
    val replyForRoom by remember(store, roomId) {
        derivedStateOf { store.replyingTo?.takeIf { it.roomId == roomId } }
    }
    val replyDropletState = rememberDropletAdhesionState(
        targetOpen = replyForRoom != null,
        resetKey = roomId,
        config = DropletAdhesionConfig.InputBarOverlay,
        dismissImmediately = transitionController?.hasActiveReplyTransition == true,
    )
    SideEffect {
        if (replyDisplacement != null && replyDisplacement.state !== replyDropletState) {
            replyDisplacement.state = replyDropletState
        }
    }
    DisposableEffect(roomId, replyDisplacement) {
        onDispose {
            replyDisplacement?.clearAttachment()
        }
    }
    val editResendDropletState = rememberDropletAdhesionState(
        targetOpen = editAndResendTarget != null,
        resetKey = roomId,
        config = DropletAdhesionConfig.InputBarOverlay,
    )
    SideEffect {
        if (editResendDisplacement != null && editResendDisplacement.state !== editResendDropletState) {
            editResendDisplacement.state = editResendDropletState
        }
    }
    DisposableEffect(roomId, editResendDisplacement) {
        onDispose {
            editResendDisplacement?.clearAttachment()
        }
    }
    val uploadProgressForRoom by remember(store, roomId) {
        derivedStateOf { store.fileUploadProgress?.takeIf { it.roomId == roomId } }
    }
    val attachmentsSnapshot = pendingAttachments.toList().takeIf { it.isNotEmpty() }
    val liuli = LocalLiuliPalette.current
    val textOptions = LocalChatTextDisplayOptions.current

    ComposerDropletVisibility(
        targetState = uploadProgressForRoom,
        resetKey = roomId,
        style = ComposerDropletStyle.CAPSULE,
        pivotX = 0.5f,
        pivotY = 1f,
        shadowBleed = DESKTOP_COMPOSER_OVERLAY_SHADOW_BLEED,
        anchorBarController = inputBarDropletController,
        includeButtonCap = false,
        panelCornerRadius = 20.dp,
        modifier = Modifier.fillMaxWidth(),
    ) { up ->
        GlassPanel(
            role = GlassPanelRole.PANEL,
            shape = ComposerOverlayPanelShape,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "正在上传：${up.fileName}",
                        fontSize = 12.sp,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${(up.progress * 100).toInt().coerceIn(0, 100)}%",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = liuli.brand,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(liuli.onGlass.copy(alpha = 0.12f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(up.progress.coerceIn(0.02f, 1f))
                            .background(liuli.brand),
                    )
                }
            }
        }
    }

    ComposerDropletVisibility(
        targetState = editAndResendTarget,
        resetKey = roomId,
        style = ComposerDropletStyle.CAPSULE,
        pivotX = 0.5f,
        pivotY = 1f,
        shadowBleed = DESKTOP_COMPOSER_OVERLAY_SHADOW_BLEED,
        anchorBarController = inputBarDropletController,
        includeButtonCap = false,
        panelCornerRadius = 20.dp,
        externalState = editResendDropletState,
        onMeasuredHeightPx = { heightPx ->
            editResendDisplacement?.updateMeasuredHeight(
                measuredHeightDp = with(density) { heightPx.toDp() },
                inColumnSpacingDp = 6.dp,
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .layoutId(DESKTOP_EDIT_RESEND_BANNER_LAYOUT_ID),
    ) { target ->
        val previewText = remember(target.id, target.content, target.files, target.code, textOptions) {
            MessageTextPostProcessor.processPlainPreviewText(
                MessageFormatter.toPlainPreviewText(
                    RecallInfoFormatter.sanitizePreservedBody(target),
                    target.code,
                    isMarkdown = target.isMarkdown,
                ),
                textOptions,
            ).ifBlank {
                val imageFiles = target.files.filter { it.isImage }
                if (imageFiles.isNotEmpty()) {
                    MessageFormatter.formatImageFilesPreview(imageFiles)
                } else {
                    target.content
                }
            }
        }
        GlassPanel(
            role = GlassPanelRole.PANEL,
            shape = ComposerOverlayPanelShape,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onJumpToReply(target.id) }
                    .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                            .background(liuli.brand),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "编辑重发",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.brand,
                        )
                        Text(
                            text = previewText,
                            fontSize = 12.sp,
                            color = liuli.onGlassSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onCancelEditAndResend),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Close,
                        contentDescription = "取消编辑重发",
                        tint = liuli.onGlassSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }

    ComposerDropletVisibility(
        targetState = replyForRoom,
        resetKey = roomId,
        style = ComposerDropletStyle.CAPSULE,
        pivotX = 0.5f,
        pivotY = 1f,
        shadowBleed = DESKTOP_COMPOSER_OVERLAY_SHADOW_BLEED,
        dismissImmediately = transitionController?.hasActiveReplyTransition == true,
        anchorBarController = inputBarDropletController,
        includeButtonCap = false,
        panelCornerRadius = 20.dp,
        externalState = replyDropletState,
        onMeasuredHeightPx = { heightPx ->
            replyDisplacement?.updateMeasuredHeight(
                measuredHeightDp = with(density) { heightPx.toDp() },
                inColumnSpacingDp = 6.dp,
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .layoutId(DESKTOP_REPLY_BANNER_LAYOUT_ID),
    ) { replyMsg ->
        val replyInfo = remember(replyMsg) {
            ReplyPreviewFormatter.resolve(ReplyPreview.fromMessage(replyMsg))
        }
        val replyPreviewText = remember(replyInfo.text, textOptions) {
            MessageTextPostProcessor.processPlainPreviewText(replyInfo.text, textOptions)
        }
        GlassPanel(
            role = GlassPanelRole.PANEL,
            shape = ComposerOverlayPanelShape,
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { transitionController?.updateReplyBannerRect(it) },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { onJumpToReply(replyMsg.id) }
                    .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                            .background(liuli.brand),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "回复 ${replyInfo.username}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.brand,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = replyPreviewText,
                            fontSize = 12.sp,
                            color = liuli.onGlassSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable {
                            store.startReply(null)
                            onRequestFocus()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Close,
                        contentDescription = "取消回复",
                        tint = liuli.onGlassSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }

    ComposerDropletVisibility(
        targetState = attachmentsSnapshot,
        resetKey = roomId,
        style = ComposerDropletStyle.CAPSULE,
        pivotX = 0.5f,
        pivotY = 1f,
        shadowBleed = DESKTOP_COMPOSER_OVERLAY_SHADOW_BLEED,
        anchorBarController = inputBarDropletController,
        includeButtonCap = false,
        panelCornerRadius = 20.dp,
        modifier = Modifier.fillMaxWidth(),
    ) { items ->
        GlassPanel(
            role = GlassPanelRole.PANEL,
            shape = ComposerOverlayPanelShape,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val attachmentsScrollState = rememberScrollState()
                val hasAttachmentsScroll by remember(attachmentsScrollState) {
                    derivedStateOf { attachmentsScrollState.maxValue > 0 }
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(attachmentsScrollState)
                            .padding(bottom = if (hasAttachmentsScroll) 6.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items.forEach { item ->
                            key(item.id) {
                                PendingAttachmentChip(
                                    item = item,
                                    onPreview = {
                                        when {
                                            item.isImage -> {
                                                if (!item.file.exists()) {
                                                    store.emitLocalToast("文件不存在或已被移除")
                                                } else {
                                                    buildPendingImageViewerTarget(
                                                        pendingAttachments = pendingAttachments,
                                                        clickedItemId = item.id,
                                                    )?.let { (urls, initialIdx) ->
                                                        onPreviewImages(urls, initialIdx)
                                                    }
                                                }
                                            }
                                            item.isVideo -> {
                                                if (!item.file.exists()) {
                                                    store.emitLocalToast("文件不存在或已被移除")
                                                } else {
                                                    onPreviewVideo(
                                                        DesktopVideoViewerTarget(
                                                            roomId = roomId,
                                                            messageId = "",
                                                            file = MessageFile(
                                                                type = item.mimeType,
                                                                url = item.file.toURI().toString(),
                                                                size = item.file.length(),
                                                                name = item.effectiveDisplayName,
                                                            ),
                                                            localFileOverride = item.file,
                                                        ),
                                                    )
                                                }
                                            }
                                            else -> {
                                                if (!DesktopPlatform.openFileWithSystem(item.file)) {
                                                    store.emitLocalToast("无法打开文件")
                                                }
                                            }
                                        }
                                    },
                                    onRemove = {
                                        pendingAttachments.remove(item)
                                        item.cleanupTempFile?.delete()
                                        onRequestFocus()
                                    },
                                )
                            }
                        }
                    }
                    DesktopHorizontalScrollbarOverlay(scrollState = attachmentsScrollState, compact = true)
                }
                val hasImageAttachments = items.any { it.isImage }
                val hasVideoAttachments = items.any { it.isVideo }
                if (hasImageAttachments || hasVideoAttachments) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (hasImageAttachments) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.clickable {
                                    onToggleSendOriginalImages()
                                    onRequestFocus()
                                },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(if (sendOriginalImages) liuli.brand else Color.Transparent)
                                        .border(
                                            1.2.dp,
                                            if (sendOriginalImages) liuli.brand else liuli.onGlassSecondary,
                                            CircleShape,
                                        ),
                                )
                                Text(
                                    text = "发送原图（≤28 MB）",
                                    fontSize = 11.sp,
                                    color = liuli.onGlassSecondary,
                                )
                            }
                        }
                        if (hasVideoAttachments) {
                            val effectiveOriginalVideo = sendOriginalVideos || !ffmpegAvailable
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.clickable(
                                    enabled = ffmpegAvailable,
                                    onClick = {
                                        onToggleSendOriginalVideos()
                                        onRequestFocus()
                                    },
                                ),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(if (effectiveOriginalVideo) liuli.brand else Color.Transparent)
                                        .border(
                                            1.2.dp,
                                            if (effectiveOriginalVideo) liuli.brand else liuli.onGlassSecondary,
                                            CircleShape,
                                        ),
                                )
                                Text(
                                    text = if (!ffmpegAvailable) {
                                        "原视频发送（未检测到 ffmpeg，≤100 MB）"
                                    } else if (sendOriginalVideos) {
                                        "发送原视频（≤100 MB）"
                                    } else {
                                        "压缩发送视频（≤500 MB，勾选发原视频）"
                                    },
                                    fontSize = 11.sp,
                                    color = liuli.onGlassSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingAttachmentChip(
    item: PendingAttachmentItem,
    onPreview: () -> Unit,
    onRemove: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val mediaCache = LocalMediaCache.current
    val thumbMaxDimPx = with(LocalDensity.current) { 56.dp.roundToPx() }.coerceIn(96, 256)
    var thumb by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    var fileSizeBytes by remember(item.id) { mutableLongStateOf(0L) }
    var videoDurationMs by remember(item.id) { mutableLongStateOf(0L) }

    LaunchedEffect(item.id, item.isImage, item.isVideo, thumbMaxDimPx) {
        val size = withContext(Dispatchers.IO) {
            runCatching { item.file.length() }.getOrDefault(0L)
        }
        fileSizeBytes = size
        if (item.isImage) {
            val decoded = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = item.file.readBytes()
                    decodeStaticOrFirstFrame(bytes, maxDimensionPx = thumbMaxDimPx)?.bitmap
                }.getOrNull()
            }
            if (decoded != null) {
                thumb = decoded
            }
            return@LaunchedEffect
        }
        if (!item.isVideo) return@LaunchedEffect
        val mf = MessageFile(
            type = item.mimeType,
            url = item.file.toURI().toString(),
            size = size,
            name = item.effectiveDisplayName,
        )
        val poster = DesktopVideoPosterManager.loadOrExtractPoster(
            mediaCache = mediaCache,
            roomId = 0L,
            messageId = "",
            file = mf,
            localFileOverride = item.file,
        )
        if (poster != null) {
            thumb = poster.bitmap
            videoDurationMs = poster.durationMs
        } else {
            val info = DesktopVideoEngine.probeVideo(item.file.absolutePath)
            if (info != null) {
                videoDurationMs = info.durationMs
            }
        }
    }

    Box(
        modifier = Modifier
            .clip(ComposerBannerRowShape)
            .background(liuli.onGlass.copy(alpha = 0.08f))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onPreview)
            .padding(6.dp),
    ) {
        if (thumb != null) {
            val isGif = item.isImage && (
                item.mimeType.equals("image/gif", ignoreCase = true) ||
                    item.file.extension.equals("gif", ignoreCase = true) ||
                    item.effectiveDisplayName.endsWith(".gif", ignoreCase = true)
                )
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(ComposerAttachmentThumbShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = thumb!!,
                    contentDescription = item.effectiveDisplayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (isGif) {
                    Text(
                        text = "GIF",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(2.dp)
                            .clip(ComposerAttachmentBadgeShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                    )
                }
                if (item.isVideo) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        VideoVectorPlayIcon(tint = Color.White, modifier = Modifier.size(10.dp))
                    }
                    if (videoDurationMs > 0L) {
                        Text(
                            text = OutgoingMediaPolicy.formatDurationClock(videoDurationMs),
                            fontSize = 8.5.sp,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(2.dp)
                                .clip(ComposerAttachmentBadgeShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 3.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(end = 14.dp),
            ) {
                if (item.isVideo) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(liuli.brand.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        VideoVectorPlayIcon(tint = liuli.brand, modifier = Modifier.size(10.dp))
                    }
                } else {
                    Icon(
                        imageVector = MiuixIcons.File,
                        contentDescription = null,
                        tint = liuli.brand,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column {
                    Text(
                        text = item.effectiveDisplayName,
                        fontSize = 11.sp,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val metaText = remember(item.isVideo, videoDurationMs, fileSizeBytes) {
                        if (item.isVideo && videoDurationMs > 0L) {
                            "${OutgoingMediaPolicy.formatDurationClock(videoDurationMs)} · ${formatStorageSize(fileSizeBytes)}"
                        } else {
                            formatStorageSize(fileSizeBytes)
                        }
                    }
                    Text(
                        text = metaText,
                        fontSize = 10.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(16.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Close,
                contentDescription = "移除",
                tint = Color.White,
                modifier = Modifier.size(10.dp),
            )
        }
    }
}

@Composable
private fun ComposerToggleButton(
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (active) liuli.brand.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
internal fun ComposerSmileyIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(21.dp),
) {
    Box(
        modifier = modifier.drawWithCache {
            val strokeWidth = size.minDimension * 0.085f
            val r = size.minDimension * 0.38f
            val cx = size.width / 2f
            val cy = size.height / 2f
            val circleStroke = Stroke(width = strokeWidth)
            val smileStroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            val eyeRadius = size.minDimension * 0.07f
            val eyeOffsetX = r * 0.36f
            val eyeOffsetY = r * 0.22f
            val smileWidth = r * 0.92f
            val smileHeight = r * 0.72f
            val smileTopLeft = Offset(cx - smileWidth / 2f, cy - smileHeight * 0.25f)
            val smileSize = Size(smileWidth, smileHeight)
            val leftEye = Offset(cx - eyeOffsetX, cy - eyeOffsetY)
            val rightEye = Offset(cx + eyeOffsetX, cy - eyeOffsetY)
            val center = Offset(cx, cy)
            onDrawBehind {
                drawCircle(color = tint, radius = r, center = center, style = circleStroke)
                drawCircle(color = tint, radius = eyeRadius, center = leftEye)
                drawCircle(color = tint, radius = eyeRadius, center = rightEye)
                drawArc(
                    color = tint,
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = smileTopLeft,
                    size = smileSize,
                    style = smileStroke,
                )
            }
        },
    )
}

@Composable
private fun ComposerKeyboardIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(21.dp),
) {
    Box(
        modifier = modifier.drawWithCache {
            val strokeWidth = size.minDimension * 0.085f
            val left = size.width * 0.10f
            val top = size.height * 0.22f
            val width = size.width * 0.80f
            val height = size.height * 0.56f
            val borderStroke = Stroke(width = strokeWidth)
            val cornerRadius = CornerRadius(size.minDimension * 0.14f, size.minDimension * 0.14f)
            val frameTopLeft = Offset(left, top)
            val frameSize = Size(width, height)
            val keySize = size.minDimension * 0.09f
            val keyRectSize = Size(keySize, keySize)
            val row1Y = top + height * 0.28f
            val row2Y = top + height * 0.52f
            val row1Offsets = Array(4) { i -> Offset(left + width * (0.20f + i * 0.20f) - keySize / 2f, row1Y) }
            val row2Offsets = Array(3) { i -> Offset(left + width * (0.28f + i * 0.22f) - keySize / 2f, row2Y) }
            val spaceStart = Offset(left + width * 0.28f, top + height * 0.78f)
            val spaceEnd = Offset(left + width * 0.72f, top + height * 0.78f)
            onDrawBehind {
                drawRoundRect(
                    color = tint,
                    topLeft = frameTopLeft,
                    size = frameSize,
                    cornerRadius = cornerRadius,
                    style = borderStroke,
                )
                for (pt in row1Offsets) {
                    drawRect(color = tint, topLeft = pt, size = keyRectSize)
                }
                for (pt in row2Offsets) {
                    drawRect(color = tint, topLeft = pt, size = keyRectSize)
                }
                drawLine(
                    color = tint,
                    start = spaceStart,
                    end = spaceEnd,
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
        },
    )
}
