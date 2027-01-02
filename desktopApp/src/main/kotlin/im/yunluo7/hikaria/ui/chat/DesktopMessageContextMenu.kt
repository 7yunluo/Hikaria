// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.canReactToMessage
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ChatQuoteFormatter
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.MessageEssenceState
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqReactionCatalog
import im.yunluo7.hikaria.protocol.ReactionChoice
import im.yunluo7.hikaria.protocol.ReactionPickerCategory
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletExpandDirection
import im.yunluo7.hikaria.protocol.LocalMentionDisplayLookup
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.components.DESKTOP_CONTEXT_MENU_SHAPE
import im.yunluo7.hikaria.ui.components.DesktopContextMenuCustomRow
import im.yunluo7.hikaria.ui.components.DesktopContextMenuDivider
import im.yunluo7.hikaria.ui.components.DesktopContextMenuRow
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.AiGlowEffect
import im.yunluo7.hikaria.ui.components.AiSparkleIcon
import im.yunluo7.hikaria.ui.components.QuoteIcon
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.WithCachedRegionBackdrop
import im.yunluo7.hikaria.ui.menu.MessageFocusController
import im.yunluo7.hikaria.ui.menu.MessageFocusMenuRequest
import im.yunluo7.hikaria.ui.menu.MessageMenuHorizontalAnchorMode
import im.yunluo7.hikaria.ui.menu.MessageMenuPlacementRegion
import im.yunluo7.hikaria.ui.menu.buildClampedPointerAnchorRectInRoot
import im.yunluo7.hikaria.ui.menu.computeMessageFocusMenuPlacement
import im.yunluo7.hikaria.ui.menu.computeMessageMenuMaxHeightBudget
import im.yunluo7.hikaria.ui.media.BundledQqFace
import im.yunluo7.hikaria.ui.media.DesktopAnimatedEmojiView
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Filter
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Forward
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Reply
import top.yukonga.miuix.kmp.icon.extended.SelectAll
import top.yukonga.miuix.kmp.icon.extended.Show
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.Undo
import top.yukonga.miuix.kmp.icon.extended.Unpin
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

data class DesktopMessageMenuAnchor(
    val message: Message,
    val messageBoundsInRoot: Rect,
    val pointerInRoot: Offset,
    val selectedText: String? = null,
    val canSelectAllText: Boolean = false,
    val onSelectAllText: (() -> Unit)? = null,
    val targetAttachmentFile: MessageFile? = null,
)

/**
 * Tracks live root-space hit rects of the active message context menu surfaces so the parent
 * chat container can pass rapid right-clicks directly through to message bubbles behind it while
 * consuming outside left-clicks to dismiss.
 */
internal class DesktopMessageMenuHitBounds {
    var quickReactionRect: Rect? = null
    var expandedReactionRect: Rect? = null
    var actionMenuRect: Rect? = null
    var reactionUsersRect: Rect? = null

    fun contains(pointInRoot: Offset): Boolean =
        quickReactionRect?.contains(pointInRoot) == true ||
            expandedReactionRect?.contains(pointInRoot) == true ||
            actionMenuRect?.contains(pointInRoot) == true ||
            reactionUsersRect?.contains(pointInRoot) == true

    fun clear() {
        quickReactionRect = null
        expandedReactionRect = null
        actionMenuRect = null
        reactionUsersRect = null
    }
}

internal enum class DesktopMessageMenuMode {
    SELECTED_TEXT,
    MESSAGE,
}

internal fun resolveDesktopMessageMenuMode(selectedText: String?): DesktopMessageMenuMode =
    if (!selectedText.isNullOrEmpty()) DesktopMessageMenuMode.SELECTED_TEXT else DesktopMessageMenuMode.MESSAGE

internal fun extractSelectedText(selectedTexts: List<String>): String? =
    selectedTexts
        .takeIf { it.isNotEmpty() }
        ?.joinToString("\n")
        ?.takeIf { it.isNotEmpty() }

internal fun isEntireSelectableTextSelected(
    selectedText: String,
    selectableTexts: List<String>,
): Boolean {
    if (selectedText.isEmpty() || selectableTexts.isEmpty()) return false
    return selectedText == selectableTexts.joinToString("\n")
}

internal fun isPointerInSelectableText(
    pointerInRoot: Offset,
    textBoundsInRoot: Rect?,
    bubbleBoundsInRoot: Rect?,
    tolerancePx: Float,
): Boolean {
    val activeBounds = textBoundsInRoot?.takeIf { it.width > 0f && it.height > 0f }
        ?: bubbleBoundsInRoot?.takeIf { it.width > 0f && it.height > 0f }
        ?: return false
    return activeBounds.inflate(tolerancePx.coerceAtLeast(0f)).contains(pointerInRoot)
}

internal fun MessageFile.isGenericFileAttachment(): Boolean =
    !isImage && !isVideo && !isAudio

internal fun resolveTargetGenericFile(
    message: Message,
    hitAttachmentFile: MessageFile? = null,
): MessageFile? {
    if (message.deleted) return null
    if (hitAttachmentFile != null && hitAttachmentFile.isGenericFileAttachment()) {
        return hitAttachmentFile
    }
    return message.files.firstOrNull { it.isGenericFileAttachment() }
}

internal fun isRedundantFileCopyText(
    copyText: String,
    file: MessageFile,
): Boolean {
    val trimmed = copyText.trim()
    if (trimmed.isEmpty()) return true
    if (trimmed == "[文件]" || trimmed.equals("[File]", ignoreCase = true)) return true
    val fileName = file.name?.trim().orEmpty()
    if (fileName.isNotEmpty()) {
        if (trimmed.equals(fileName, ignoreCase = true)) return true
        if (trimmed.equals("[文件] $fileName", ignoreCase = true)) return true
        if (trimmed.equals("[File] $fileName", ignoreCase = true)) return true
    }
    return false
}

internal fun canCopyFileDownloadLink(
    message: Message,
    file: MessageFile,
): Boolean = file.url.isNotBlank() ||
    !file.fid.isNullOrBlank() ||
    (message.id.isNotBlank() && !message.id.startsWith("pending-"))

internal enum class DesktopGenericFileMenuAction {
    OPEN_OR_DOWNLOAD,
    SAVE_AS,
    REVEAL_IN_FOLDER,
    COPY_FILE_NAME,
    COPY_DOWNLOAD_LINK,
}

internal fun resolveDesktopGenericFileMenuActions(
    message: Message,
    file: MessageFile?,
    isCached: Boolean,
): List<DesktopGenericFileMenuAction> {
    if (message.deleted || file == null || !file.isGenericFileAttachment()) return emptyList()
    return buildList {
        add(DesktopGenericFileMenuAction.OPEN_OR_DOWNLOAD)
        add(DesktopGenericFileMenuAction.SAVE_AS)
        if (isCached) {
            add(DesktopGenericFileMenuAction.REVEAL_IN_FOLDER)
        }
        if (!file.name.isNullOrBlank()) {
            add(DesktopGenericFileMenuAction.COPY_FILE_NAME)
        }
        if (canCopyFileDownloadLink(message, file)) {
            add(DesktopGenericFileMenuAction.COPY_DOWNLOAD_LINK)
        }
    }
}

internal data class DesktopMenuPlacement(
    val reactionX: Int,
    val reactionY: Int,
    val menuX: Int,
    val menuY: Int,
    val menuMaxHeight: Int,
    val reactionAbove: Boolean,
    val menuAbove: Boolean,
    val reactionPivotX: Float,
    val menuPivotX: Float,
    val focusShiftY: Int,
    val pushAbovePx: Int,
    val pushBelowPx: Int,
    val menuRegion: MessageMenuPlacementRegion,
)

internal fun computeDesktopMenuPlacement(
    overlayWidth: Int,
    overlayHeight: Int,
    bubbleLeft: Int,
    bubbleTop: Int,
    bubbleRight: Int,
    bubbleBottom: Int = bubbleTop,
    cursorX: Int,
    cursorY: Int,
    reactionW: Int,
    reactionH: Int,
    menuW: Int,
    menuH: Int,
    isSelf: Boolean,
    sidePadPx: Int,
    marginPx: Int,
    gapPx: Int,
    pushBreathingPx: Int = gapPx,
    minScrollableMenuHeightPx: Int = 180,
    focusSafeTopPx: Int = marginPx,
    focusSafeBottomPx: Int = overlayHeight - marginPx,
    avoidBubble: Boolean = true,
    enableFocusShift: Boolean = true,
): DesktopMenuPlacement {
    val resolved = computeMessageFocusMenuPlacement(
        MessageFocusMenuRequest(
            overlayWidth = overlayWidth,
            overlayHeight = overlayHeight,
            bubbleLeft = bubbleLeft,
            bubbleTop = bubbleTop,
            bubbleRight = bubbleRight,
            bubbleBottom = bubbleBottom,
            pointerX = cursorX,
            pointerY = cursorY,
            reactionW = reactionW,
            reactionH = reactionH,
            menuW = menuW,
            menuH = menuH,
            isSelf = isSelf,
            sidePadPx = sidePadPx,
            marginPx = marginPx,
            gapPx = gapPx,
            pushBreathingPx = pushBreathingPx,
            minScrollableMenuHeightPx = minScrollableMenuHeightPx,
            focusSafeTopPx = focusSafeTopPx,
            focusSafeBottomPx = focusSafeBottomPx,
            horizontalAnchorMode = MessageMenuHorizontalAnchorMode.START_AT_POINTER,
            preferSideForTallOrBottom = true,
            avoidBubble = avoidBubble,
            enableFocusShift = enableFocusShift,
        ),
    )
    return DesktopMenuPlacement(
        reactionX = resolved.reactionX,
        reactionY = resolved.reactionY,
        menuX = resolved.menuX,
        menuY = resolved.menuY,
        menuMaxHeight = resolved.menuMaxHeight,
        reactionAbove = resolved.reactionAbove,
        menuAbove = resolved.menuAbove,
        reactionPivotX = resolved.reactionPivotX,
        menuPivotX = resolved.menuPivotX,
        focusShiftY = resolved.focusShiftY,
        pushAbovePx = resolved.pushAbovePx,
        pushBelowPx = resolved.pushBelowPx,
        menuRegion = resolved.menuRegion,
    )
}

private fun desktopRectsDifferByMoreThan(
    a: Rect?,
    b: Rect,
    thresholdPx: Float,
): Boolean {
    if (a == null) return true
    return kotlin.math.abs(a.left - b.left) > thresholdPx ||
        kotlin.math.abs(a.top - b.top) > thresholdPx ||
        kotlin.math.abs(a.right - b.right) > thresholdPx ||
        kotlin.math.abs(a.bottom - b.bottom) > thresholdPx
}

internal fun shouldDismissMenuOnBackdropPress(
    hasAnchor: Boolean,
    hasUnconsumedChange: Boolean,
): Boolean = hasAnchor && hasUnconsumedChange

internal fun canMentionMessageSender(
    isGroup: Boolean,
    message: Message,
): Boolean = isGroup &&
    !message.isSelf &&
    !message.system &&
    message.senderId > 0L &&
    message.title?.trim() != "匿名"

internal fun resolveMentionTargetFromMessage(
    message: Message,
    groupMembersById: Map<Long, GroupMember>,
): GroupMember = groupMembersById[message.senderId] ?: GroupMember(
    userId = message.senderId,
    nickname = message.username.trim().ifBlank { message.senderId.toString() },
)

internal data class DesktopExpandedReactionBounds(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

internal fun computeDesktopExpandedReactionBounds(
    overlayWidth: Int,
    overlayHeight: Int,
    anchorReactionX: Int,
    anchorReactionY: Int,
    anchorReactionW: Int,
    anchorReactionH: Int,
    expandedW: Int,
    expandedH: Int,
    isSelf: Boolean,
    sidePadPx: Int,
    marginPx: Int,
): DesktopExpandedReactionBounds {
    val maxW = (overlayWidth - sidePadPx * 2).coerceAtLeast(1)
    val maxH = (overlayHeight - marginPx * 2).coerceAtLeast(1)
    val w = expandedW.coerceIn(1, maxW)
    val h = expandedH.coerceIn(1, maxH)
    val maxX = (overlayWidth - w - sidePadPx).coerceAtLeast(sidePadPx)
    val maxY = (overlayHeight - h - marginPx).coerceAtLeast(marginPx)
    val desiredX = if (isSelf && anchorReactionW > 0) {
        anchorReactionX + anchorReactionW - w
    } else {
        anchorReactionX
    }
    val x = desiredX.coerceIn(sidePadPx, maxX)
    val desiredY = if (anchorReactionY + h <= overlayHeight - marginPx) {
        anchorReactionY
    } else if (anchorReactionH > 0) {
        anchorReactionY + anchorReactionH - h
    } else {
        anchorReactionY
    }
    val y = desiredY.coerceIn(marginPx, maxY)
    return DesktopExpandedReactionBounds(x = x, y = y, width = w, height = h)
}

internal enum class DesktopPendingMessageMenuAction {
    CANCEL_SENDING,
    RETRY_FAILED,
    DELETE_FAILED,
}

internal fun resolveDesktopPendingMessageMenuActions(
    message: Message,
    readOnlyMode: Boolean = false,
): List<DesktopPendingMessageMenuAction> {
    if (readOnlyMode || !message.id.startsWith("pending-")) return emptyList()
    return when (message.sendStatus) {
        SendStatus.SENDING -> listOf(DesktopPendingMessageMenuAction.CANCEL_SENDING)
        SendStatus.FAILED -> listOf(
            DesktopPendingMessageMenuAction.RETRY_FAILED,
            DesktopPendingMessageMenuAction.DELETE_FAILED,
        )
        else -> emptyList()
    }
}

internal fun canShowDesktopMessageReactions(
    isGroup: Boolean,
    message: Message,
    canSetMessageReaction: Boolean = true,
    isAiAssistantRoom: Boolean = false,
): Boolean = !isAiAssistantRoom && canReactToMessage(
    isGroup = isGroup,
    message = message,
    canSetMessageReaction = canSetMessageReaction,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DesktopMessageContextMenu(
    anchor: DesktopMessageMenuAnchor?,
    isGroup: Boolean,
    antiRecallEnabled: Boolean,
    canSetMessageReaction: Boolean = true,
    readOnlyMode: Boolean = false,
    isAiAssistantRoom: Boolean = false,
    recentReactionKeys: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onReact: (Message, ReactionChoice) -> Unit,
    onReply: (Message) -> Unit,
    onMention: (Message) -> Unit = {},
    onRepeat: (Message) -> Unit,
    onRegenerateAiMessage: ((Message) -> Unit)? = null,
    onStopAiGeneration: (() -> Unit)? = null,
    onResendAiMessage: ((Message) -> Unit)? = null,
    onCopy: (Message, String) -> Unit,
    onCopySelectedText: (String) -> Unit = {},
    markdownEnabled: Boolean = true,
    isShowingRawMarkdown: (Message) -> Boolean = { false },
    onToggleRawMarkdown: ((Message) -> Unit)? = null,
    onCopyImage: (Message) -> Unit,
    onSaveImage: (Message) -> Unit,
    onSaveToLocalStickers: (Message) -> Unit,
    onOpenFile: (Message, MessageFile) -> Unit = { _, _ -> },
    onSaveFileAs: (Message, MessageFile) -> Unit = { _, _ -> },
    onRevealFileInFolder: (Message, MessageFile) -> Unit = { _, _ -> },
    onCopyFileName: (MessageFile) -> Unit = {},
    onCopyFileLink: (Message, MessageFile) -> Unit = { _, _ -> },
    isFileCached: (Message, MessageFile) -> Boolean = { _, _ -> false },
    onPlayVideoInternal: (Message) -> Unit = {},
    onPlayVideoExternal: (Message) -> Unit = {},
    onSaveVideo: (Message) -> Unit = {},
    onRevealVideoInFolder: (Message) -> Unit = {},
    isVideoCached: (Message) -> Boolean = { false },
    onForward: (Message) -> Unit,
    onSummarizeForward: ((ForwardCardInfo) -> Unit)? = null,
    onQuote: ((Message) -> Unit)? = null,
    onMultiSelect: (Message) -> Unit,
    onFilterBySender: (Message) -> Unit,
    onLocateMessage: ((Message) -> Unit)? = null,
    onViewCardSource: (Message) -> Unit,
    onRecall: (Message) -> Unit,
    onRevealRecalled: ((Message) -> Unit)? = null,
    onDelete: (Message) -> Unit = {},
    onSetEssence: (Message, Boolean) -> Unit = { _, _ -> },
    onRetryPending: (Message) -> Unit,
    onDeletePending: (Message) -> Unit,
    onCancelPending: (Message) -> Unit = onDeletePending,
    selfRole: GroupRoleRank = GroupRoleRank.MEMBER,
    groupMembersById: Map<Long, GroupMember> = emptyMap(),
    resolveEssenceState: (Message) -> MessageEssenceState = { MessageEssenceState.UNKNOWN },
    hitBounds: DesktopMessageMenuHitBounds? = null,
    focusController: MessageFocusController? = null,
    focusSafeTopDp: Dp = 0.dp,
    focusSafeBottomDp: Dp = 0.dp,
) {
    var overlayBoundsInRoot by remember { mutableStateOf(Rect.Zero) }
    val anchorCache = remember { object { var displayed: DesktopMessageMenuAnchor? = null } }
    if (anchor != null) {
        anchorCache.displayed = anchor
    }

    val currentAnchor = anchor ?: anchorCache.displayed
    val anchorKey = remember(
        currentAnchor?.message?.id,
        currentAnchor?.selectedText,
        currentAnchor?.targetAttachmentFile,
        currentAnchor?.pointerInRoot,
    ) {
        currentAnchor?.let {
            val att = it.targetAttachmentFile
            val attKey = if (att != null) "${att.fid}|${att.name}|${att.size}|${att.url}" else ""
            "${it.message.id}|${it.selectedText}|$attKey|${it.pointerInRoot.x.toInt()},${it.pointerInRoot.y.toInt()}"
        }
    }
    var reactionExpanded by remember(anchorKey) { mutableStateOf(false) }
    var selectedCategory by remember(anchorKey) { mutableStateOf(ReactionPickerCategory.ALL) }
    val emojiScales = remember { List(QqReactionCatalog.QUICK_BAR_LIMIT) { Animatable(0f) } }
    val measuredHitRects = remember(anchorKey) {
        object {
            var quick: Rect? = null
            var expanded: Rect? = null
            var menu: Rect? = null
        }
    }
    val canReactNow = currentAnchor != null &&
        resolveDesktopMessageMenuMode(currentAnchor.selectedText) == DesktopMessageMenuMode.MESSAGE &&
        !readOnlyMode &&
        canShowDesktopMessageReactions(isGroup, currentAnchor.message, canSetMessageReaction, isAiAssistantRoom)

    val reactionDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null && canReactNow && !reactionExpanded,
        resetKey = anchorKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 15f,
        initialOpen = false,
    )
    val expandedDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null && canReactNow && reactionExpanded,
        resetKey = anchorKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 16f,
        initialOpen = false,
    )
    val menuDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null && !reactionExpanded,
        resetKey = anchorKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 15f,
        initialOpen = false,
    )

    // Read granular boolean isVisible (NOT *.frame.isVisible) so this 1700-line composable
    // NEVER recomposes at 60-120Hz while droplet springs animate!
    val anyVisible = reactionDropletState.isVisible ||
        expandedDropletState.isVisible ||
        menuDropletState.isVisible

    SideEffect {
        if (anchor == null) {
            hitBounds?.clear()
        } else if (hitBounds != null) {
            hitBounds.quickReactionRect = if (canReactNow && !reactionExpanded) measuredHitRects.quick else null
            hitBounds.expandedReactionRect = if (canReactNow && reactionExpanded) measuredHitRects.expanded else null
            hitBounds.actionMenuRect = if (!reactionExpanded) measuredHitRects.menu else null
        }
        if (anchor == null && !anyVisible && anchorCache.displayed != null) {
            reactionExpanded = false
            anchorCache.displayed = null
        }
    }

    LaunchedEffect(anchor != null && canReactNow && !reactionExpanded, anchorKey) {
        if (anchor != null && canReactNow && !reactionExpanded) {
            emojiScales.forEach { it.snapTo(0.38f) }
            coroutineScope {
                emojiScales.forEachIndexed { idx, anim ->
                    launch {
                        delay(idx * 18L)
                        anim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 520f),
                        )
                    }
                }
            }
        }
    }

    // 始终保持轻量根坐标系锚点追踪，确保首次右键当帧即精确对齐鼠标位置；关闭时无任何拦截开销
    if (currentAnchor == null || !anyVisible) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val nextBounds = coords.boundsInRoot()
                        if (overlayBoundsInRoot != nextBounds) {
                            overlayBoundsInRoot = nextBounds
                        }
                    }
                },
        )
        return
    }
    val msg = currentAnchor.message
    val liuli = LocalLiuliPalette.current
    val density = LocalDensity.current

    val antiRecallPreserved = RecallInfoFormatter.isRecalledContentVisible(msg, antiRecallEnabled)
    val canRevealRecalled = onRevealRecalled != null && RecallInfoFormatter.canRevealRecalledMessage(msg, antiRecallEnabled)
    val textOptions = LocalChatTextDisplayOptions.current
    val mentionLookup = if (MessageFormatter.hasAtMarkup(msg.content)) {
        LocalMentionDisplayLookup.current
    } else {
        MentionDisplayLookup.Empty
    }
    val canToggleRawMarkdown = remember(
        msg.id,
        msg.content,
        msg.code,
        msg.deleted,
        msg.reveal,
        msg.system,
        msg.isMarkdown,
        msg.hikariaMarkdown,
        msg.files,
        antiRecallEnabled,
        markdownEnabled,
        onToggleRawMarkdown,
    ) {
        markdownEnabled &&
            onToggleRawMarkdown != null &&
            MessageMarkdownParser.canRenderMessageAsMarkdown(msg, antiRecallEnabled)
    }
    val showingRawMarkdown = canToggleRawMarkdown && isShowingRawMarkdown(msg)
    val copyText = remember(msg.id, msg.content, msg.code, msg.deleted, msg.recallInfo, msg.isMarkdown, msg.hikariaMarkdown, showingRawMarkdown, textOptions, mentionLookup) {
        val hikariaMd = msg.hikariaMarkdown
        val rawBody = if (showingRawMarkdown && !hikariaMd.isNullOrBlank()) {
            hikariaMd
        } else {
            RecallInfoFormatter.sanitizePreservedBody(msg)
        }
        val resolvedBody = if (mentionLookup.isEmpty) {
            rawBody
        } else {
            MessageFormatter.resolvePlaceholderMentions(rawBody, mentionLookup::resolve)
        }
        MessageTextPostProcessor.processPlainPreviewText(
            MessageFormatter.toPlainPreviewText(
                resolvedBody,
                msg.code,
                isMarkdown = msg.isMarkdown && !showingRawMarkdown,
            ),
            textOptions,
        ).trim()
    }
    val menuMode = resolveDesktopMessageMenuMode(currentAnchor.selectedText)
    val targetGenericFile = remember(msg.id, msg.deleted, msg.files, currentAnchor.targetAttachmentFile) {
        resolveTargetGenericFile(msg, currentAnchor.targetAttachmentFile)
    }
    val targetFileCached = targetGenericFile != null && isFileCached(msg, targetGenericFile)
    val fileActions = remember(msg.id, msg.deleted, targetGenericFile, targetFileCached) {
        resolveDesktopGenericFileMenuActions(msg, targetGenericFile, targetFileCached)
    }
    val hasCopyableText = copyText.isNotEmpty() &&
        (!msg.deleted || antiRecallPreserved) &&
        (targetGenericFile == null || !isRedundantFileCopyText(copyText, targetGenericFile))
    val canSaveImage = remember(msg.id, msg.files, msg.deleted, antiRecallPreserved) {
        (!msg.deleted || antiRecallPreserved) && msg.files.any { it.isImage && it.url.isNotBlank() }
    }
    val isStickerMessage = remember(msg.id, msg.files) {
        msg.files.isNotEmpty() && msg.files.all { it.isImage && MessageVisualClassifier.isDeclaredSticker(it) }
    }
    val standaloneSingleFaceId = remember(msg.id, msg.content, msg.deleted, canSaveImage) {
        if (!canSaveImage && !msg.deleted) {
            (MessageFormatter.parseStandaloneFaceContent(msg.content) as? StandaloneFaceContent.Faces)
                ?.faces
                ?.singleOrNull()
                ?.id
        } else {
            null
        }
    }
    val canCopyImage = canSaveImage || standaloneSingleFaceId != null
    val hasVideoFile = remember(msg.id, msg.files, msg.deleted) {
        !msg.deleted && msg.files.any { it.isVideo }
    }
    val canRevealVideo = hasVideoFile && isVideoCached(msg)
    val canRepeat = remember(msg.id, msg.content, msg.code, msg.files, msg.deleted, msg.system, isAiAssistantRoom) {
        !isAiAssistantRoom && BridgeJsonMapper.canRepeatMessage(msg)
    }
    val pendingActions = remember(msg.id, msg.sendStatus, readOnlyMode, isAiAssistantRoom) {
        if (isAiAssistantRoom) emptyList() else resolveDesktopPendingMessageMenuActions(msg, readOnlyMode)
    }
    val targetRole = remember(msg.senderId, msg.role, groupMembersById) {
        GroupRoleRank.from(groupMembersById[msg.senderId]?.role ?: msg.role)
    }
    val canRecall = !isAiAssistantRoom && GroupManagementPolicy.canRecallMessage(isGroup, msg, selfRole, targetRole)

    val isSelf = msg.isSelf
    val canReact = menuMode == DesktopMessageMenuMode.MESSAGE &&
        !readOnlyMode &&
        canShowDesktopMessageReactions(isGroup, msg, canSetMessageReaction, isAiAssistantRoom)
    LaunchedEffect(canReact) {
        if (!canReact) {
            reactionExpanded = false
        }
    }
    val expandedPivotX = if (isSelf) 0.88f else 0.65f
    val avoidBubble = menuMode == DesktopMessageMenuMode.MESSAGE
    val enableFocusShift = focusController != null && avoidBubble

    var reactionAbove by remember(anchorKey) { mutableStateOf(true) }
    var menuAbove by remember(anchorKey) { mutableStateOf(false) }
    var reactionPivotX by remember(anchorKey) { mutableFloatStateOf(if (isSelf) 0.88f else 0.12f) }
    var menuPivotX by remember(anchorKey) { mutableFloatStateOf(0.15f) }
    var reactionSpawnAnchorInRoot by remember(anchorKey) { mutableStateOf<Rect?>(null) }
    var menuSpawnAnchorInRoot by remember(anchorKey) { mutableStateOf<Rect?>(null) }
    val sizeCache = remember(anchorKey) {
        object {
            var collapsedReactionSize: IntSize = IntSize.Zero
            var menuSize: IntSize = IntSize.Zero
        }
    }
    val quickChoices = remember(recentReactionKeys) {
        QqReactionCatalog.quickChoices(recentReactionKeys)
    }
    val expandedChoices = remember(selectedCategory, recentReactionKeys) {
        QqReactionCatalog.choicesForCategory(selectedCategory, recentReactionKeys)
    }
    val activeReactionKeySet = remember(msg.reactions) {
        if (msg.reactions.isEmpty()) {
            emptySet()
        } else {
            buildSet(msg.reactions.size) {
                for (r in msg.reactions) {
                    if (r.isClicked) add("${r.type}_${r.id}")
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                // Standalone fallback backdrop when no parent hitBounds coordinator is wired
                if (hitBounds == null && anchor != null) {
                    Modifier.onPointerEvent(PointerEventType.Press) { ev ->
                        if (shouldDismissMenuOnBackdropPress(anchor != null, ev.changes.any { !it.isConsumed })) {
                            ev.changes.forEach { it.consume() }
                            onDismiss()
                        }
                    }
                } else {
                    Modifier
                },
            )
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                    if (reactionExpanded) {
                        reactionExpanded = false
                    } else {
                        onDismiss()
                    }
                    true
                } else {
                    false
                }
            },
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val nextBounds = coords.boundsInRoot()
                        if (overlayBoundsInRoot != nextBounds) {
                            overlayBoundsInRoot = nextBounds
                        }
                    }
                },
        ) {
            val overlayMaxWidth = maxWidth
            val overlayMaxHeight = maxHeight
            val marginPx = with(density) { 8.dp.roundToPx() }
            val sidePadPx = with(density) { 10.dp.roundToPx() }
            val gapPx = with(density) { 10.dp.roundToPx() }
            val pushBreathingPx = with(density) { 12.dp.roundToPx() }
            val minScrollableMenuHeightPx = with(density) { 180.dp.roundToPx() }
            val estMenuWPx = with(density) { 204.dp.roundToPx() }
            val focusSafeTopPx = maxOf(marginPx, with(density) { focusSafeTopDp.roundToPx() })
            val focusSafeBottomPadPx = maxOf(marginPx, with(density) { focusSafeBottomDp.roundToPx() })
            val spawnRadiusPx = with(density) { 14.dp.toPx() }
            val maxSpawnOffsetPx = with(density) { 30.dp.toPx() }

            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    // Slot 0: Quick reaction capsule bar (glass water-droplet morph)
                    Box {
                        if (canReact) {
                            val capsuleShape = RoundedCornerShape(22.dp)
                            val quickCoordsRef = remember(anchorKey) { arrayOf<LayoutCoordinates?>(null) }
                            val quickCoordsProvider = remember(quickCoordsRef) { { quickCoordsRef[0] } }
                            WithCachedRegionBackdrop(
                                resetKey = anchorKey,
                                anchorRegionCoordsProvider = quickCoordsProvider,
                            ) {
                                DropletAdhesionPanelHost(
                                    state = reactionDropletState,
                                    direction = if (reactionAbove) DropletExpandDirection.UP else DropletExpandDirection.DOWN,
                                    anchorPivotX = reactionPivotX,
                                    panelCornerRadius = 22.dp,
                                    anchorBelowGap = 0.dp,
                                    shadowBleed = 18.dp,
                                    anchorBoundsInRoot = reactionSpawnAnchorInRoot,
                                    includeButtonCap = false,
                                    enableBridge = false,
                                ) {
                                    GlassPanel(
                                        role = GlassPanelRole.CAPSULE,
                                        elevated = true,
                                        shape = capsuleShape,
                                        modifier = Modifier
                                            .onPlaced { coords ->
                                                if (coords.isAttached) {
                                                    quickCoordsRef[0] = coords
                                                }
                                            }
                                            .onGloballyPositioned { coords ->
                                                if (coords.isAttached) {
                                                    val rect = coords.boundsInRoot()
                                                    measuredHitRects.quick = rect
                                                    if (hitBounds != null && anchor != null && !reactionExpanded) {
                                                        hitBounds.quickReactionRect = rect
                                                    }
                                                }
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .onPointerEvent(PointerEventType.Press) { ev ->
                                                    ev.changes.forEach { it.consume() }
                                                }
                                                .clickable(
                                                    indication = null,
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    onClick = {},
                                                )
                                                .padding(horizontal = 7.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            quickChoices.forEachIndexed { idx, choice ->
                                                val isActive = "${choice.type}_${choice.id}" in activeReactionKeySet
                                                QuickReactionButton(
                                                    choice = choice,
                                                    isActive = isActive,
                                                    scaleAnim = emojiScales.getOrNull(idx),
                                                    onClick = { if (anchor != null) onReact(msg, choice) },
                                                )
                                            }
                                            QuickReactionExpandButton(
                                                scaleAnim = emojiScales.lastOrNull(),
                                                onClick = {
                                                    if (anchor != null) {
                                                        selectedCategory = ReactionPickerCategory.ALL
                                                        reactionExpanded = true
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Slot 1: Expanded reaction emoji picker (glass water-droplet morph)
                    Box {
                        if (canReact) {
                            val expandedShape = RoundedCornerShape(18.dp)
                            val maxGridW = (overlayMaxWidth - 20.dp).coerceAtLeast(220.dp)
                            val panelWidth = minOf(340.dp, maxGridW)
                            val maxGridH = (overlayMaxHeight - 16.dp).coerceAtLeast(180.dp)
                            val panelHeight = minOf(316.dp, maxGridH)
                            val expandedCoordsRef = remember(anchorKey) { arrayOf<LayoutCoordinates?>(null) }
                            val expandedCoordsProvider = remember(expandedCoordsRef) { { expandedCoordsRef[0] } }
                            WithCachedRegionBackdrop(
                                resetKey = anchorKey,
                                anchorRegionCoordsProvider = expandedCoordsProvider,
                            ) {
                                DropletAdhesionPanelHost(
                                    state = expandedDropletState,
                                    direction = if (reactionAbove) DropletExpandDirection.UP else DropletExpandDirection.DOWN,
                                    anchorPivotX = expandedPivotX,
                                    panelCornerRadius = 18.dp,
                                    anchorBelowGap = 0.dp,
                                    shadowBleed = 20.dp,
                                    includeButtonCap = false,
                                    enableBridge = false,
                                ) {
                                    GlassPanel(
                                        role = GlassPanelRole.POPOVER,
                                        elevated = true,
                                        shape = expandedShape,
                                        modifier = Modifier
                                            .width(panelWidth)
                                            .height(panelHeight)
                                            .onPlaced { coords ->
                                                if (coords.isAttached) {
                                                    expandedCoordsRef[0] = coords
                                                }
                                            }
                                            .onGloballyPositioned { coords ->
                                                if (coords.isAttached) {
                                                    val rect = coords.boundsInRoot()
                                                    measuredHitRects.expanded = rect
                                                    if (hitBounds != null && anchor != null && reactionExpanded) {
                                                        hitBounds.expandedReactionRect = rect
                                                    }
                                                }
                                            },
                                    ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .onPointerEvent(PointerEventType.Press) { ev ->
                                                ev.changes.forEach { it.consume() }
                                            }
                                            .clickable(
                                                indication = null,
                                                interactionSource = remember { MutableInteractionSource() },
                                                onClick = {},
                                            )
                                            .padding(top = 8.dp, bottom = 6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ReactionPickerCategory.entries.forEach { cat ->
                                                val active = selectedCategory == cat
                                                var tabHover by remember(cat) { mutableStateOf(false) }
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(
                                                            when {
                                                                active -> liuli.brand.copy(alpha = 0.22f)
                                                                tabHover -> liuli.hoverOverlay
                                                                else -> Color.Transparent
                                                            },
                                                        )
                                                        .onPointerEvent(PointerEventType.Enter) { tabHover = true }
                                                        .onPointerEvent(PointerEventType.Exit) { tabHover = false }
                                                        .clickable { selectedCategory = cat }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                                ) {
                                                    Text(
                                                        text = cat.label,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (active) liuli.brand else liuli.onGlassSecondary,
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.weight(1f))
                                            var collapseHover by remember { mutableStateOf(false) }
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(if (collapseHover) liuli.hoverOverlay else liuli.onGlass.copy(alpha = 0.08f))
                                                    .onPointerEvent(PointerEventType.Enter) { collapseHover = true }
                                                    .onPointerEvent(PointerEventType.Exit) { collapseHover = false }
                                                    .clickable { reactionExpanded = false },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                DesktopChevronIcon(
                                                    pointUp = true,
                                                    tint = liuli.onGlassSecondary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                        val reactionGridState = rememberLazyGridState()
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                        ) {
                                            LazyVerticalGrid(
                                                state = reactionGridState,
                                                columns = GridCells.Fixed(8),
                                                modifier = Modifier.fillMaxSize(),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                items(
                                                    items = expandedChoices,
                                                    key = { it.key },
                                                    contentType = { "reaction_cell" },
                                                ) { choice ->
                                                    val isActive = "${choice.type}_${choice.id}" in activeReactionKeySet
                                                    ReactionGridCell(
                                                        choice = choice,
                                                        isActive = isActive,
                                                        onClick = { if (anchor != null) onReact(msg, choice) },
                                                    )
                                                }
                                            }
                                            DesktopVerticalScrollbarOverlay(gridState = reactionGridState, compact = true)
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }

                    // Slot 2: Action menu (glass water-droplet morph)
                    Box {
                        val menuShape = DESKTOP_CONTEXT_MENU_SHAPE
                        val dangerColor = MiuixTheme.colorScheme.error
                        val menuCoordsRef = remember(anchorKey) { arrayOf<LayoutCoordinates?>(null) }
                        val menuCoordsProvider = remember(menuCoordsRef) { { menuCoordsRef[0] } }
                        WithCachedRegionBackdrop(
                            resetKey = anchorKey,
                            anchorRegionCoordsProvider = menuCoordsProvider,
                        ) {
                        DropletAdhesionPanelHost(
                            state = menuDropletState,
                            direction = if (menuAbove) DropletExpandDirection.UP else DropletExpandDirection.DOWN,
                            anchorPivotX = menuPivotX,
                            panelCornerRadius = 14.dp,
                            anchorBelowGap = 0.dp,
                            shadowBleed = 20.dp,
                            anchorBoundsInRoot = menuSpawnAnchorInRoot,
                            includeButtonCap = false,
                            enableBridge = false,
                        ) {
                            GlassPanel(
                                role = GlassPanelRole.POPOVER,
                                elevated = true,
                                shape = menuShape,
                                modifier = Modifier
                                    .width(204.dp)
                                    .onPlaced { coords ->
                                        if (coords.isAttached) {
                                            menuCoordsRef[0] = coords
                                        }
                                    }
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) {
                                            val rect = coords.boundsInRoot()
                                            measuredHitRects.menu = rect
                                            if (hitBounds != null && anchor != null && !reactionExpanded) {
                                                hitBounds.actionMenuRect = rect
                                            }
                                        }
                                    },
                            ) {
                                val menuScrollState = rememberScrollState()
                                Box {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(menuScrollState)
                                        .onPointerEvent(PointerEventType.Press) { ev ->
                                            ev.changes.forEach { it.consume() }
                                        }
                                        .padding(vertical = 4.dp),
                                ) {
                        if (menuMode == DesktopMessageMenuMode.SELECTED_TEXT) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Copy,
                                label = "复制",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = {
                                    if (anchor != null) {
                                        onCopySelectedText(currentAnchor.selectedText.orEmpty())
                                    }
                                },
                            )
                            if (currentAnchor.canSelectAllText && currentAnchor.onSelectAllText != null) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.SelectAll,
                                    label = "全选",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = {
                                        if (anchor != null) {
                                            currentAnchor.onSelectAllText.invoke()
                                            onDismiss()
                                        }
                                    },
                                )
                            }
                        } else if (msg.system) {
                            if (onLocateMessage != null) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Messages,
                                    label = "定位到聊天上下文",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onLocateMessage(msg) },
                                )
                            }
                            if (hasCopyableText) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Copy,
                                    label = "复制",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onCopy(msg, copyText) },
                                )
                            }
                            if (!readOnlyMode) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.SelectAll,
                                    label = "多选",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onMultiSelect(msg) },
                                )
                                DesktopContextMenuDivider(liuli.hairline)
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Delete,
                                    label = "删除",
                                    textColor = dangerColor,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onDelete(msg) },
                                )
                            }
                        } else {
                            if (targetGenericFile != null && fileActions.isNotEmpty()) {
                                fileActions.forEach { action ->
                                    when (action) {
                                        DesktopGenericFileMenuAction.OPEN_OR_DOWNLOAD -> {
                                            DesktopContextMenuRow(
                                                icon = MiuixIcons.File,
                                                label = if (targetFileCached) "打开文件" else "下载并打开",
                                                textColor = liuli.onGlass,
                                                hoverBg = liuli.hoverOverlay,
                                                onClick = { if (anchor != null) onOpenFile(msg, targetGenericFile) },
                                            )
                                        }
                                        DesktopGenericFileMenuAction.SAVE_AS -> {
                                            DesktopContextMenuRow(
                                                icon = MiuixIcons.Download,
                                                label = "另存为…",
                                                textColor = liuli.onGlass,
                                                hoverBg = liuli.hoverOverlay,
                                                onClick = { if (anchor != null) onSaveFileAs(msg, targetGenericFile) },
                                            )
                                        }
                                        DesktopGenericFileMenuAction.REVEAL_IN_FOLDER -> {
                                            DesktopContextMenuRow(
                                                icon = MiuixIcons.Folder,
                                                label = "在文件夹中显示",
                                                textColor = liuli.onGlass,
                                                hoverBg = liuli.hoverOverlay,
                                                onClick = { if (anchor != null) onRevealFileInFolder(msg, targetGenericFile) },
                                            )
                                        }
                                        DesktopGenericFileMenuAction.COPY_FILE_NAME -> {
                                            DesktopContextMenuRow(
                                                icon = MiuixIcons.Copy,
                                                label = "复制文件名",
                                                textColor = liuli.onGlass,
                                                hoverBg = liuli.hoverOverlay,
                                                onClick = { if (anchor != null) onCopyFileName(targetGenericFile) },
                                            )
                                        }
                                        DesktopGenericFileMenuAction.COPY_DOWNLOAD_LINK -> {
                                            DesktopContextMenuRow(
                                                icon = MiuixIcons.Copy,
                                                label = "复制下载链接",
                                                textColor = liuli.onGlass,
                                                hoverBg = liuli.hoverOverlay,
                                                onClick = { if (anchor != null) onCopyFileLink(msg, targetGenericFile) },
                                            )
                                        }
                                    }
                                }
                                DesktopContextMenuDivider(liuli.hairline)
                            }
                        if (onLocateMessage != null) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Messages,
                                label = "定位到聊天上下文",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onLocateMessage(msg) },
                            )
                        }
                        if (isAiAssistantRoom) {
                            if (!readOnlyMode && !msg.deleted) {
                                if (!msg.isSelf) {
                                    if (msg.sendStatus == SendStatus.SENDING && onStopAiGeneration != null) {
                                        DesktopContextMenuRow(
                                            icon = MiuixIcons.Close,
                                            label = "停止生成",
                                            textColor = dangerColor,
                                            hoverBg = liuli.hoverOverlay,
                                            onClick = { if (anchor != null) onStopAiGeneration() },
                                        )
                                    } else if (msg.sendStatus != SendStatus.SENDING && onRegenerateAiMessage != null) {
                                        DesktopContextMenuRow(
                                            icon = MiuixIcons.Refresh,
                                            label = "重新生成",
                                            textColor = liuli.onGlass,
                                            hoverBg = liuli.hoverOverlay,
                                            onClick = { if (anchor != null) onRegenerateAiMessage(msg) },
                                        )
                                    }
                                } else if (msg.content.isNotBlank() && onResendAiMessage != null) {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Refresh,
                                        label = "再次发送",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onResendAiMessage(msg) },
                                    )
                                }
                            }
                            if (hasCopyableText) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Copy,
                                    label = if (canCopyImage || targetGenericFile != null) "复制文字" else "复制",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onCopy(msg, copyText) },
                                )
                            }
                            val rawMarkdown = msg.content.trim()
                            if (!msg.isSelf && msg.isMarkdown && !msg.deleted && rawMarkdown.isNotEmpty() && rawMarkdown != copyText) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Copy,
                                    label = "复制 Markdown",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onCopy(msg, rawMarkdown) },
                                )
                            }
                            if (canToggleRawMarkdown && msg.sendStatus != SendStatus.SENDING) {
                                DesktopContextMenuRow(
                                    icon = if (showingRawMarkdown) MiuixIcons.Tune else MiuixIcons.Notes,
                                    label = if (showingRawMarkdown) "渲染 Markdown" else "显示原文",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onToggleRawMarkdown?.invoke(msg) },
                                )
                            }
                            if (canCopyImage) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Copy,
                                    label = if (isStickerMessage || standaloneSingleFaceId != null) "复制表情" else "复制图片",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onCopyImage(msg) },
                                )
                            }
                            if (canSaveImage) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Download,
                                    label = if (isStickerMessage) "保存表情" else "保存图片",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onSaveImage(msg) },
                                )
                            }
                            if (!msg.deleted && msg.sendStatus != SendStatus.SENDING) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Forward,
                                    label = "转发",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onForward(msg) },
                                )
                            }
                            if (onQuote != null && msg.sendStatus != SendStatus.SENDING && ChatQuoteFormatter.canQuoteMessage(msg, antiRecallEnabled)) {
                                DesktopContextMenuRow(
                                    icon = QuoteIcon,
                                    label = "Quote",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onQuote(msg) },
                                )
                            }
                            if (!readOnlyMode) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.SelectAll,
                                    label = "多选",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onMultiSelect(msg) },
                                )
                                DesktopContextMenuDivider(liuli.hairline)
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Delete,
                                    label = "删除",
                                    textColor = dangerColor,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onDelete(msg) },
                                )
                            }
                        } else {
                        if (canRevealRecalled) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Show,
                                label = "显示撤回内容",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onRevealRecalled(msg) },
                            )
                        }
                        if (!readOnlyMode && !msg.deleted) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Reply,
                                label = "回复",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onReply(msg) },
                            )
                        }
                        if (!readOnlyMode && canMentionMessageSender(isGroup, msg)) {
                            DesktopContextMenuCustomRow(
                                label = "@TA",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onMention(msg) },
                                iconContent = {
                                    DesktopAtIcon(
                                        tint = liuli.onGlass,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                            )
                        }
                        if (!readOnlyMode && canRepeat) {
                            DesktopContextMenuCustomRow(
                                label = "复读",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onRepeat(msg) },
                                iconContent = {
                                    DesktopPlusOneIcon(
                                        tint = liuli.onGlass,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                            )
                        }
                        if (hasCopyableText) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Copy,
                                label = if (canCopyImage || targetGenericFile != null) "复制文字" else "复制",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onCopy(msg, copyText) },
                            )
                        }
                        if (canToggleRawMarkdown) {
                            DesktopContextMenuRow(
                                icon = if (showingRawMarkdown) MiuixIcons.Tune else MiuixIcons.Notes,
                                label = if (showingRawMarkdown) "渲染 Markdown" else "显示原文",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onToggleRawMarkdown?.invoke(msg) },
                            )
                        }
                        if (canCopyImage) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Copy,
                                label = if (isStickerMessage || standaloneSingleFaceId != null) "复制表情" else "复制图片",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onCopyImage(msg) },
                            )
                        }
                        if (canSaveImage) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Download,
                                label = if (isStickerMessage) "保存表情" else "保存图片",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onSaveImage(msg) },
                            )
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Favorites,
                                label = "存到表情库",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onSaveToLocalStickers(msg) },
                            )
                        }
                        if (hasVideoFile) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Forward,
                                label = "内置查看器播放",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onPlayVideoInternal(msg) },
                            )
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Forward,
                                label = "用外部播放器打开",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onPlayVideoExternal(msg) },
                            )
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Download,
                                label = "保存视频",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onSaveVideo(msg) },
                            )
                            if (canRevealVideo) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.Info,
                                    label = "在文件夹中显示",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onRevealVideoInFolder(msg) },
                                )
                            }
                        }
                        if (!msg.deleted) {
                            val forwardCard = remember(msg.id, msg.content, msg.code) {
                                MessageFormatter.parseForwardCard(msg.content, msg.code)
                            }
                            if (forwardCard != null && onSummarizeForward != null) {
                                DesktopContextMenuRow(
                                    icon = AiSparkleIcon,
                                    label = "AI 总结转发内容",
                                    textColor = AiGlowEffect.AccentViolet,
                                    hoverBg = AiGlowEffect.AccentViolet.copy(alpha = 0.12f),
                                    onClick = { if (anchor != null) onSummarizeForward(forwardCard) },
                                )
                            }
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Forward,
                                label = "转发",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onForward(msg) },
                            )
                            if (onQuote != null && ChatQuoteFormatter.canQuoteMessage(msg, antiRecallEnabled)) {
                                DesktopContextMenuRow(
                                    icon = QuoteIcon,
                                    label = "Quote",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onQuote(msg) },
                                )
                            }
                            if (!readOnlyMode) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.SelectAll,
                                    label = "多选",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onMultiSelect(msg) },
                                )
                            }
                        } else {
                            if (onQuote != null && ChatQuoteFormatter.canQuoteMessage(msg, antiRecallEnabled)) {
                                DesktopContextMenuRow(
                                    icon = QuoteIcon,
                                    label = "Quote",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onQuote(msg) },
                                )
                            }
                            if (!readOnlyMode) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.SelectAll,
                                    label = "多选",
                                    textColor = liuli.onGlass,
                                    hoverBg = liuli.hoverOverlay,
                                    onClick = { if (anchor != null) onMultiSelect(msg) },
                                )
                            }
                        }
                        if (!readOnlyMode && isGroup && msg.senderId > 0L) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Filter,
                                label = "只看TA的发言",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onFilterBySender(msg) },
                            )
                        }
                        if (!readOnlyMode && GroupManagementPolicy.canManageEssence(isGroup, msg, selfRole)) {
                            when (resolveEssenceState(msg)) {
                                MessageEssenceState.ESSENCE -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Unpin,
                                        label = "移出精华",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onSetEssence(msg, false) },
                                    )
                                }
                                MessageEssenceState.NOT_ESSENCE -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Favorites,
                                        label = "设为精华",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onSetEssence(msg, true) },
                                    )
                                }
                                MessageEssenceState.UNKNOWN -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Favorites,
                                        label = "设为精华",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onSetEssence(msg, true) },
                                    )
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Unpin,
                                        label = "移出精华",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onSetEssence(msg, false) },
                                    )
                                }
                            }
                        }
                        if (!msg.code.isNullOrBlank() && (!msg.deleted || antiRecallPreserved)) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Info,
                                label = "查看卡片源码",
                                textColor = liuli.onGlass,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onViewCardSource(msg) },
                            )
                        }
                        val canDeleteMsg = !readOnlyMode && pendingActions.isEmpty()
                        if (!readOnlyMode && (pendingActions.isNotEmpty() || canRecall || canDeleteMsg)) {
                            DesktopContextMenuDivider(liuli.hairline)
                        }
                        pendingActions.forEach { pendingAction ->
                            when (pendingAction) {
                                DesktopPendingMessageMenuAction.CANCEL_SENDING -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Close,
                                        label = "取消发送",
                                        textColor = dangerColor,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onCancelPending(msg) },
                                    )
                                }
                                DesktopPendingMessageMenuAction.RETRY_FAILED -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Refresh,
                                        label = "重新发送",
                                        textColor = liuli.onGlass,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onRetryPending(msg) },
                                    )
                                }
                                DesktopPendingMessageMenuAction.DELETE_FAILED -> {
                                    DesktopContextMenuRow(
                                        icon = MiuixIcons.Delete,
                                        label = "删除失败消息",
                                        textColor = dangerColor,
                                        hoverBg = liuli.hoverOverlay,
                                        onClick = { if (anchor != null) onDeletePending(msg) },
                                    )
                                }
                            }
                        }
                        if (!readOnlyMode && canRecall) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Undo,
                                label = "撤回",
                                textColor = dangerColor,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onRecall(msg) },
                            )
                        }
                        if (canDeleteMsg) {
                            DesktopContextMenuRow(
                                icon = MiuixIcons.Delete,
                                label = "删除",
                                textColor = dangerColor,
                                hoverBg = liuli.hoverOverlay,
                                onClick = { if (anchor != null) onDelete(msg) },
                            )
                        }
                        }
                        }
                        }
                        DesktopVerticalScrollbarOverlay(scrollState = menuScrollState, compact = true)
                        }
                        }
                        }
                        }
                    }
                },
            ) { measurables, constraints ->
                val loose = Constraints(
                    minWidth = 0,
                    maxWidth = (constraints.maxWidth - sidePadPx * 2).coerceAtLeast(1),
                    minHeight = 0,
                    maxHeight = constraints.maxHeight,
                )
                val quickReactionPlaceable = measurables[0].measure(loose)
                val expandedReactionPlaceable = measurables[1].measure(loose)

                val hasOverlayBounds = overlayBoundsInRoot.width > 0f && overlayBoundsInRoot.height > 0f
                val originLeft = if (hasOverlayBounds) overlayBoundsInRoot.left else 0f
                val originTop = if (hasOverlayBounds) overlayBoundsInRoot.top else 0f

                val msgBounds = currentAnchor.messageBoundsInRoot
                val bubbleLeft = (msgBounds.left - originLeft).roundToInt()
                val bubbleTop = (msgBounds.top - originTop).roundToInt()
                val bubbleRight = (msgBounds.right - originLeft).roundToInt()
                val bubbleBottom = (msgBounds.bottom - originTop).roundToInt()
                val cursorX = (currentAnchor.pointerInRoot.x - originLeft).roundToInt()
                val cursorY = (currentAnchor.pointerInRoot.y - originTop).roundToInt()

                if (quickReactionPlaceable.width > 0 && quickReactionPlaceable.height > 0) {
                    sizeCache.collapsedReactionSize = IntSize(quickReactionPlaceable.width, quickReactionPlaceable.height)
                }
                val collapsedW = if (quickReactionPlaceable.width > 0) quickReactionPlaceable.width else sizeCache.collapsedReactionSize.width
                val collapsedH = if (quickReactionPlaceable.height > 0) quickReactionPlaceable.height else sizeCache.collapsedReactionSize.height

                val menuMaxH = computeMessageMenuMaxHeightBudget(
                    overlayWidth = constraints.maxWidth,
                    overlayHeight = constraints.maxHeight,
                    bubbleLeft = bubbleLeft,
                    bubbleTop = bubbleTop,
                    bubbleRight = bubbleRight,
                    bubbleBottom = bubbleBottom,
                    reactionH = collapsedH,
                    estimatedMenuW = estMenuWPx,
                    sidePadPx = sidePadPx,
                    marginPx = marginPx,
                    gapPx = gapPx,
                    minScrollableMenuHeightPx = minScrollableMenuHeightPx,
                    enableFocusShift = enableFocusShift,
                )
                val menuPlaceable = measurables[2].measure(loose.copy(maxHeight = menuMaxH))
                if (menuPlaceable.width > 0 && menuPlaceable.height > 0) {
                    sizeCache.menuSize = IntSize(menuPlaceable.width, menuPlaceable.height)
                }
                val effectiveMenuW = if (menuPlaceable.width > 0) menuPlaceable.width else sizeCache.menuSize.width
                val effectiveMenuH = if (menuPlaceable.height > 0) menuPlaceable.height else sizeCache.menuSize.height

                val placement = computeDesktopMenuPlacement(
                    overlayWidth = constraints.maxWidth,
                    overlayHeight = constraints.maxHeight,
                    bubbleLeft = bubbleLeft,
                    bubbleTop = bubbleTop,
                    bubbleRight = bubbleRight,
                    bubbleBottom = bubbleBottom,
                    cursorX = cursorX,
                    cursorY = cursorY,
                    reactionW = collapsedW,
                    reactionH = collapsedH,
                    menuW = effectiveMenuW,
                    menuH = effectiveMenuH,
                    isSelf = isSelf,
                    sidePadPx = sidePadPx,
                    marginPx = marginPx,
                    gapPx = gapPx,
                    pushBreathingPx = pushBreathingPx,
                    minScrollableMenuHeightPx = minScrollableMenuHeightPx,
                    focusSafeTopPx = focusSafeTopPx,
                    focusSafeBottomPx = (constraints.maxHeight - focusSafeBottomPadPx).coerceAtLeast(focusSafeTopPx),
                    avoidBubble = avoidBubble,
                    enableFocusShift = enableFocusShift,
                )

                if (anchor != null && avoidBubble && focusController != null) {
                    focusController.updateTargets(
                        focusShiftYPx = placement.focusShiftY.toFloat(),
                        pushAbovePx = placement.pushAbovePx.toFloat(),
                        pushBelowPx = placement.pushBelowPx.toFloat(),
                    )
                }

                if (reactionAbove != placement.reactionAbove) {
                    reactionAbove = placement.reactionAbove
                }
                if (menuAbove != placement.menuAbove) {
                    menuAbove = placement.menuAbove
                }
                if (kotlin.math.abs(reactionPivotX - placement.reactionPivotX) > 0.02f) {
                    reactionPivotX = placement.reactionPivotX
                }
                if (kotlin.math.abs(menuPivotX - placement.menuPivotX) > 0.02f) {
                    menuPivotX = placement.menuPivotX
                }
                if (collapsedW > 0 && collapsedH > 0) {
                    val nextReactionAnchor = buildClampedPointerAnchorRectInRoot(
                        originLeft = originLeft,
                        originTop = originTop,
                        pointerX = cursorX,
                        pointerY = cursorY,
                        panelX = placement.reactionX,
                        panelY = placement.reactionY,
                        panelW = collapsedW,
                        panelH = collapsedH,
                        radiusPx = spawnRadiusPx,
                        maxHorizontalOffsetPx = maxSpawnOffsetPx,
                        maxVerticalOffsetPx = maxSpawnOffsetPx,
                    )
                    if (desktopRectsDifferByMoreThan(reactionSpawnAnchorInRoot, nextReactionAnchor, 1f)) {
                        reactionSpawnAnchorInRoot = nextReactionAnchor
                    }
                }
                if (effectiveMenuW > 0 && effectiveMenuH > 0) {
                    val nextMenuAnchor = buildClampedPointerAnchorRectInRoot(
                        originLeft = originLeft,
                        originTop = originTop,
                        pointerX = cursorX,
                        pointerY = cursorY,
                        panelX = placement.menuX,
                        panelY = placement.menuY,
                        panelW = effectiveMenuW,
                        panelH = effectiveMenuH,
                        radiusPx = spawnRadiusPx,
                        maxHorizontalOffsetPx = maxSpawnOffsetPx,
                        maxVerticalOffsetPx = maxSpawnOffsetPx,
                    )
                    if (desktopRectsDifferByMoreThan(menuSpawnAnchorInRoot, nextMenuAnchor, 1f)) {
                        menuSpawnAnchorInRoot = nextMenuAnchor
                    }
                }

                layout(constraints.maxWidth, constraints.maxHeight) {
                    if (quickReactionPlaceable.width > 0 && quickReactionPlaceable.height > 0) {
                        quickReactionPlaceable.placeRelative(placement.reactionX, placement.reactionY)
                    }
                    if (menuPlaceable.width > 0 && menuPlaceable.height > 0) {
                        menuPlaceable.placeRelative(placement.menuX, placement.menuY)
                    }
                    if (expandedReactionPlaceable.width > 0 && expandedReactionPlaceable.height > 0) {
                        val expandedBounds = computeDesktopExpandedReactionBounds(
                            overlayWidth = constraints.maxWidth,
                            overlayHeight = constraints.maxHeight,
                            anchorReactionX = placement.reactionX,
                            anchorReactionY = placement.reactionY,
                            anchorReactionW = collapsedW,
                            anchorReactionH = collapsedH,
                            expandedW = expandedReactionPlaceable.width,
                            expandedH = expandedReactionPlaceable.height,
                            isSelf = isSelf,
                            sidePadPx = sidePadPx,
                            marginPx = marginPx,
                        )
                        expandedReactionPlaceable.placeRelative(expandedBounds.x, expandedBounds.y)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopReactionChoiceContent(
    choice: ReactionChoice,
    faceSizeDp: Int,
    emojiSizeSp: Int,
    animated: Boolean,
    preferAnimatedStaticFrame: Boolean = false,
) {
    val faceId = choice.faceId
    val animatedCodepoint = if (
        faceId == null &&
        (animated || preferAnimatedStaticFrame) &&
        LocalAnimatedEmojiEnabled.current
    ) {
        choice.unicodeEmoji?.let { AnimatedEmojiCatalog.resolveCodepoint(it) }
    } else {
        null
    }
    when {
        faceId != null && faceId in QqFaceCatalog.availableAssetIds -> {
            BundledQqFace(
                faceId = faceId,
                contentDescription = choice.label,
                animated = animated,
                targetSizeDp = faceSizeDp.dp,
                modifier = Modifier.size(faceSizeDp.dp),
            )
        }

        animatedCodepoint != null -> {
            DesktopAnimatedEmojiView(
                codepoint = animatedCodepoint,
                fallbackEmoji = choice.unicodeEmoji ?: choice.displayText,
                fallbackFontSizeSp = emojiSizeSp.toFloat(),
                playing = animated,
                modifier = Modifier.size(faceSizeDp.dp),
            )
        }

        else -> {
            Text(
                text = choice.unicodeEmoji ?: choice.displayText,
                fontSize = emojiSizeSp.sp,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ReactionGridCell(
    choice: ReactionChoice,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember(choice.key) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(38.dp)
            .graphicsLayer {
                val s = if (hovered) 1.14f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(
                when {
                    isActive -> liuli.brand.copy(alpha = 0.22f)
                    hovered -> liuli.hoverOverlay
                    else -> Color.Transparent
                },
            )
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        DesktopReactionChoiceContent(
            choice = choice,
            faceSizeDp = 24,
            emojiSizeSp = 19,
            animated = hovered,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun QuickReactionButton(
    choice: ReactionChoice,
    isActive: Boolean,
    scaleAnim: Animatable<Float, *>?,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember(choice.key) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(34.dp)
            .graphicsLayer {
                val ep = scaleAnim?.value?.coerceAtLeast(0f) ?: 1f
                scaleX = ep * if (hovered) 1.15f else 1f
                scaleY = ep * if (hovered) 1.15f else 1f
                alpha = (ep * 1.25f).coerceIn(0f, 1f)
            }
            .clip(CircleShape)
            .background(
                when {
                    isActive -> liuli.brand.copy(alpha = 0.22f)
                    hovered -> liuli.hoverOverlay
                    else -> Color.Transparent
                },
            )
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        DesktopReactionChoiceContent(
            choice = choice,
            faceSizeDp = 22,
            emojiSizeSp = 18,
            animated = hovered,
            preferAnimatedStaticFrame = true,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun QuickReactionExpandButton(
    scaleAnim: Animatable<Float, *>?,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var expandHovered by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(30.dp)
            .graphicsLayer {
                val expandScale = scaleAnim?.value?.coerceAtLeast(0f) ?: 1f
                scaleX = expandScale * if (expandHovered) 1.10f else 1f
                scaleY = expandScale * if (expandHovered) 1.10f else 1f
                alpha = (expandScale * 1.25f).coerceIn(0f, 1f)
            }
            .clip(CircleShape)
            .background(
                if (expandHovered) {
                    liuli.onGlass.copy(alpha = 0.16f)
                } else {
                    liuli.onGlass.copy(alpha = 0.09f)
                },
            )
            .onPointerEvent(PointerEventType.Enter) { expandHovered = true }
            .onPointerEvent(PointerEventType.Exit) { expandHovered = false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        DesktopChevronIcon(
            pointUp = false,
            tint = liuli.onGlassSecondary,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun DesktopChevronIcon(
    pointUp: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                if (pointUp) {
                    moveTo(0.22f * w, 0.62f * h)
                    lineTo(0.50f * w, 0.34f * h)
                    lineTo(0.78f * w, 0.62f * h)
                } else {
                    moveTo(0.22f * w, 0.38f * h)
                    lineTo(0.50f * w, 0.66f * h)
                    lineTo(0.78f * w, 0.38f * h)
                }
            }
            val stroke = Stroke(
                width = 1.9.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
            onDrawBehind {
                drawPath(
                    path = path,
                    color = tint,
                    style = stroke,
                )
            }
        },
    )
}

@Composable
private fun DesktopPlusOneIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.65.dp.toPx()

        drawLine(
            color = tint,
            start = Offset(0.13f * w, 0.52f * h),
            end = Offset(0.47f * w, 0.52f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(0.30f * w, 0.35f * h),
            end = Offset(0.30f * w, 0.69f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )

        drawLine(
            color = tint,
            start = Offset(0.58f * w, 0.34f * h),
            end = Offset(0.74f * w, 0.22f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(0.74f * w, 0.22f * h),
            end = Offset(0.74f * w, 0.78f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(0.59f * w, 0.78f * h),
            end = Offset(0.88f * w, 0.78f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun DesktopAtIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.55.dp.toPx()
        val strokeStyle = Stroke(width = stroke, cap = StrokeCap.Round)

        drawCircle(
            color = tint,
            radius = 4f / 24f * minOf(w, h),
            center = Offset(12f / 24f * w, 12f / 24f * h),
            style = strokeStyle,
        )
        drawLine(
            color = tint,
            start = Offset(16f / 24f * w, 8.5f / 24f * h),
            end = Offset(16f / 24f * w, 13.5f / 24f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = -180f,
            useCenter = false,
            topLeft = Offset(16f / 24f * w, 11f / 24f * h),
            size = Size(5f / 24f * w, 5f / 24f * h),
            style = strokeStyle,
        )
        drawLine(
            color = tint,
            start = Offset(21f / 24f * w, 13.5f / 24f * h),
            end = Offset(21f / 24f * w, 12f / 24f * h),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = -305f,
            useCenter = false,
            topLeft = Offset(3f / 24f * w, 3f / 24f * h),
            size = Size(18f / 24f * w, 18f / 24f * h),
            style = strokeStyle,
        )
    }
}
