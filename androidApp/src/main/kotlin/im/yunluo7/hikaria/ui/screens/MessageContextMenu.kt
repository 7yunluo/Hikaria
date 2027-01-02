// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuDropdownProvider
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import im.yunluo7.hikaria.ui.components.SafeSelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletExpandDirection
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.components.AiGlowEffect
import im.yunluo7.hikaria.ui.components.AiSparkleIcon
import im.yunluo7.hikaria.ui.components.ComposerGlassSurface
import im.yunluo7.hikaria.ui.components.QuoteIcon
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.menu.MessageFocusController
import im.yunluo7.hikaria.ui.menu.MessageFocusMenuRequest
import im.yunluo7.hikaria.ui.menu.MessageMenuHorizontalAnchorMode
import im.yunluo7.hikaria.ui.menu.MessageMenuPlacementRegion
import im.yunluo7.hikaria.ui.menu.buildClampedPointerAnchorRectInRoot
import im.yunluo7.hikaria.ui.menu.computeMessageFocusMenuPlacement
import im.yunluo7.hikaria.ui.menu.computeMessageMenuMaxHeightBudget
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import im.yunluo7.hikaria.data.canReactToMessage
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.ChatQuoteFormatter
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.LocalMentionDisplayLookup
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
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
import im.yunluo7.hikaria.ui.media.AnimatedEmojiLottie
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Filter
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
import kotlin.math.abs
import kotlin.math.roundToInt

private val ExpandedReactionShape = RoundedCornerShape(20.dp)
private val ReactionCapsuleShape = RoundedCornerShape(24.dp)
private val ContextMenuShape = RoundedCornerShape(16.dp)
private val CategoryChipShape = RoundedCornerShape(10.dp)

internal data class MessageMenuAnchor(
    val message: Message,
    val boundsInRoot: Rect,
    val pressPositionInRoot: Offset? = null,
)

/**
 * Tracks root-space bounds of active Android message menu surfaces so the parent chat container
 * can route touches cleanly between menu surfaces, selectable text inside the focused bubble,
 * and outside dismissal without intercepting secondary long-presses on the focused message.
 */
internal class AndroidMessageMenuHitBounds {
    var quickReactionRect: Rect? = null
    var expandedReactionRect: Rect? = null
    var actionMenuRect: Rect? = null
    var selectionActionBarRect: Rect? = null
    var isReactionExpanded: Boolean = false

    fun contains(pointInRoot: Offset): Boolean =
        if (isReactionExpanded) {
            expandedReactionRect?.contains(pointInRoot) == true
        } else {
            quickReactionRect?.contains(pointInRoot) == true ||
                actionMenuRect?.contains(pointInRoot) == true ||
                selectionActionBarRect?.contains(pointInRoot) == true
        }

    fun clear() {
        quickReactionRect = null
        expandedReactionRect = null
        actionMenuRect = null
        selectionActionBarRect = null
        isReactionExpanded = false
    }
}

internal fun extractAndroidSelectedText(selectedTexts: List<String>): String? =
    selectedTexts
        .takeIf { it.isNotEmpty() }
        ?.joinToString("\n")
        ?.takeIf { it.isNotEmpty() }

internal fun isEntireAndroidSelectableTextSelected(
    selectedText: String,
    selectableTexts: List<String>,
): Boolean {
    if (selectedText.isEmpty() || selectableTexts.isEmpty()) return false
    return selectedText == selectableTexts.joinToString("\n")
}

internal fun isPointerInFocusedSelectableArea(
    pointerInRoot: Offset,
    selectableTextBoundsInRoot: Rect?,
    focusedBubbleBoundsInRoot: Rect?,
    textTolerancePx: Float,
    bubbleFallbackTolerancePx: Float,
): Boolean {
    val textBounds = selectableTextBoundsInRoot?.takeIf { it.width > 0f && it.height > 0f }
    if (textBounds != null) {
        return textBounds.inflate(textTolerancePx.coerceAtLeast(0f)).contains(pointerInRoot)
    }
    val bubbleBounds = focusedBubbleBoundsInRoot?.takeIf { it.width > 0f && it.height > 0f }
        ?: return false
    return bubbleBounds.inflate(bubbleFallbackTolerancePx.coerceAtLeast(0f)).contains(pointerInRoot)
}

internal enum class FocusedOverlayTouchAction {
    PASS_TO_MENU,
    PASS_TO_FOCUSED_TEXT,
    CONSUME_AND_DISMISS,
}

internal fun resolveFocusedOverlayTouchAction(
    pointerInRoot: Offset,
    isReactionExpanded: Boolean,
    hitsMenuSurface: Boolean,
    hasSelectableFocusedText: Boolean,
    selectableTextBoundsInRoot: Rect?,
    focusedBubbleBoundsInRoot: Rect?,
    textTolerancePx: Float,
    bubbleFallbackTolerancePx: Float,
): FocusedOverlayTouchAction {
    if (hitsMenuSurface) return FocusedOverlayTouchAction.PASS_TO_MENU
    if (!isReactionExpanded && hasSelectableFocusedText && isPointerInFocusedSelectableArea(
            pointerInRoot = pointerInRoot,
            selectableTextBoundsInRoot = selectableTextBoundsInRoot,
            focusedBubbleBoundsInRoot = focusedBubbleBoundsInRoot,
            textTolerancePx = textTolerancePx,
            bubbleFallbackTolerancePx = bubbleFallbackTolerancePx,
        )
    ) {
        return FocusedOverlayTouchAction.PASS_TO_FOCUSED_TEXT
    }
    return FocusedOverlayTouchAction.CONSUME_AND_DISMISS
}

internal data class AndroidTextSelectionBarPlacement(
    val x: Int,
    val y: Int,
    val aboveBubble: Boolean,
    val pivotX: Float,
)

internal fun computeAndroidTextSelectionBarPlacement(
    overlayWidth: Int,
    overlayHeight: Int,
    effectiveBubbleLeft: Int,
    effectiveBubbleTop: Int,
    effectiveBubbleRight: Int,
    effectiveBubbleBottom: Int,
    barW: Int,
    barH: Int,
    sidePadPx: Int,
    marginPx: Int,
    gapPx: Int,
    handleClearancePx: Int,
): AndroidTextSelectionBarPlacement {
    val safeLeft = sidePadPx.coerceAtLeast(0)
    val safeRight = (overlayWidth - safeLeft).coerceAtLeast(safeLeft)
    val safeTop = marginPx.coerceAtLeast(0)
    val safeBottom = (overlayHeight - safeTop).coerceAtLeast(safeTop)
    val maxX = (safeRight - barW).coerceAtLeast(safeLeft)
    val maxY = (safeBottom - barH).coerceAtLeast(safeTop)

    val hasBubbleX = effectiveBubbleRight > effectiveBubbleLeft
    val bubbleCenterX = if (hasBubbleX) {
        (effectiveBubbleLeft + effectiveBubbleRight) / 2
    } else {
        overlayWidth / 2
    }
    val x = (bubbleCenterX - barW / 2).coerceIn(safeLeft, maxX)

    val desiredAboveY = effectiveBubbleTop - gapPx - barH
    val desiredBelowY = effectiveBubbleBottom + gapPx + handleClearancePx
    val y: Int
    val aboveBubble: Boolean
    when {
        desiredAboveY >= safeTop -> {
            y = desiredAboveY.coerceAtMost(maxY)
            aboveBubble = true
        }
        desiredBelowY + barH <= safeBottom -> {
            y = desiredBelowY.coerceIn(safeTop, maxY)
            aboveBubble = false
        }
        else -> {
            y = safeTop
            aboveBubble = true
        }
    }
    val pivotX = if (barW > 0) {
        ((bubbleCenterX - x).toFloat() / barW.toFloat()).coerceIn(0.12f, 0.88f)
    } else {
        0.5f
    }
    return AndroidTextSelectionBarPlacement(
        x = x,
        y = y,
        aboveBubble = aboveBubble,
        pivotX = pivotX,
    )
}

/**
 * Coordinates partial text selection inside the currently focused message bubble on Android.
 * Each focused message mounts its own local [SelectionState] and binds it here while active,
 * guaranteeing that a [SelectionState] instance is never shared across two [SelectionContainer]s.
 */
@Stable
internal class FocusedMessageTextSelectionHost {
    var activeSelectionState: SelectionState? by mutableStateOf(null)
        private set

    var focusedBubbleCoords: LayoutCoordinates? = null
    var selectableTextCoords: LayoutCoordinates? = null

    val selectedText: String?
        get() = activeSelectionState
            ?.selectedTexts
            ?.map { it.text }
            ?.let(::extractAndroidSelectedText)

    val hasSelection: Boolean
        get() = !selectedText.isNullOrEmpty()

    val canSelectAll: Boolean
        get() {
            val state = activeSelectionState ?: return false
            val selected = selectedText ?: return false
            return !isEntireAndroidSelectableTextSelected(
                selectedText = selected,
                selectableTexts = state.getSelectableTexts().map { it.text },
            )
        }

    fun attach(state: SelectionState) {
        activeSelectionState = state
    }

    fun detach(state: SelectionState) {
        if (activeSelectionState === state) {
            state.clear()
            activeSelectionState = null
            selectableTextCoords = null
        }
    }

    fun selectAll() {
        activeSelectionState?.selectAll()
    }

    fun clearSelection() {
        activeSelectionState?.clear()
    }

    fun clearBounds() {
        focusedBubbleCoords = null
        selectableTextCoords = null
    }

    fun currentFocusedBubbleBoundsInRoot(): Rect? =
        focusedBubbleCoords?.takeIf { it.isAttached }?.boundsInRoot()

    fun currentSelectableTextBoundsInRoot(): Rect? =
        selectableTextCoords?.takeIf { it.isAttached }?.boundsInRoot()
}

private object NoOpAndroidTextToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) = Unit

    override fun hide() = Unit
}

private object NoOpAndroidTextContextMenuProvider : TextContextMenuProvider {
    override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
        // Keep the coroutine suspended until Compose cancels it on selection hide,
        // avoiding duplicate native floating toolbars over Hikaria's glass selection bar.
        awaitCancellation()
    }
}

@Composable
internal fun FocusedSelectableTextHost(
    enabled: Boolean,
    selectionHost: FocusedMessageTextSelectionHost?,
    selectionKey: Any,
    selectionColors: TextSelectionColors,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled || selectionHost == null) {
        if (modifier === Modifier) {
            content()
        } else {
            Box(modifier = modifier) { content() }
        }
        return
    }
    val selectionState = remember(selectionKey) { SelectionState() }
    DisposableEffect(selectionHost, selectionState) {
        selectionHost.attach(selectionState)
        onDispose {
            selectionHost.detach(selectionState)
        }
    }
    Box(
        modifier = modifier.onPlaced { coords ->
            if (coords.isAttached) {
                selectionHost.selectableTextCoords = coords
            }
        },
    ) {
        CompositionLocalProvider(
            LocalTextSelectionColors provides selectionColors,
            LocalTextToolbar provides NoOpAndroidTextToolbar,
            LocalTextContextMenuToolbarProvider provides NoOpAndroidTextContextMenuProvider,
            LocalTextContextMenuDropdownProvider provides NoOpAndroidTextContextMenuProvider,
        ) {
            SafeSelectionContainer(state = selectionState) {
                content()
            }
        }
    }
}

internal class PressPositionTracker(
    var coords: LayoutCoordinates? = null,
    var lastPressInRoot: Offset? = null,
)

internal fun Modifier.trackPressPositionInRoot(tracker: PressPositionTracker): Modifier = this
    .onPlaced { tracker.coords = it }
    .pointerInput(tracker) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press || event.type == PointerEventType.Move) {
                    val active = event.changes.firstOrNull { it.pressed } ?: continue
                    val coords = tracker.coords?.takeIf { it.isAttached } ?: continue
                    tracker.lastPressInRoot = coords.localToRoot(active.position)
                }
            }
        }
    }

internal fun resolvePressPositionInRoot(
    pressInRoot: Offset?,
    boundsInRoot: Rect,
    tolerancePx: Float = 64f,
): Offset {
    if (pressInRoot != null &&
        pressInRoot.isSpecified &&
        pressInRoot.x.isFinite() &&
        pressInRoot.y.isFinite()
    ) {
        val hasBounds = boundsInRoot.width > 0f && boundsInRoot.height > 0f
        if (!hasBounds || boundsInRoot.inflate(tolerancePx.coerceAtLeast(0f)).contains(pressInRoot)) {
            return pressInRoot
        }
    }
    return boundsInRoot.center
}

internal data class AndroidMessageMenuPlacement(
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

internal fun computeAndroidMessageMenuPlacement(
    overlayWidth: Int,
    overlayHeight: Int,
    bubbleLeft: Int = 0,
    bubbleTop: Int = 0,
    bubbleRight: Int = 0,
    bubbleBottom: Int = 0,
    pressX: Int,
    pressY: Int,
    reactionW: Int,
    reactionH: Int,
    menuW: Int,
    menuH: Int,
    isSelf: Boolean = false,
    sidePadPx: Int,
    marginPx: Int,
    gapPx: Int,
    pushBreathingPx: Int = gapPx,
    minScrollableMenuHeightPx: Int = 180,
    focusSafeTopPx: Int = marginPx,
    focusSafeBottomPx: Int = overlayHeight - marginPx,
    enableFocusShift: Boolean = true,
): AndroidMessageMenuPlacement {
    val resolved = computeMessageFocusMenuPlacement(
        MessageFocusMenuRequest(
            overlayWidth = overlayWidth,
            overlayHeight = overlayHeight,
            bubbleLeft = bubbleLeft,
            bubbleTop = bubbleTop,
            bubbleRight = bubbleRight,
            bubbleBottom = bubbleBottom,
            pointerX = pressX,
            pointerY = pressY,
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
            horizontalAnchorMode = MessageMenuHorizontalAnchorMode.CENTER_ON_POINTER,
            preferSideForTallOrBottom = false,
            enableFocusShift = enableFocusShift,
        ),
    )
    return AndroidMessageMenuPlacement(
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

internal fun buildClampedFingerAnchorRectInRoot(
    originLeft: Float,
    originTop: Float,
    pressX: Int,
    pressY: Int,
    panelX: Int = pressX,
    panelY: Int,
    panelW: Int = 0,
    panelH: Int,
    radiusPx: Float,
    maxHorizontalOffsetPx: Float = 0f,
    maxVerticalOffsetPx: Float,
): Rect = buildClampedPointerAnchorRectInRoot(
    originLeft = originLeft,
    originTop = originTop,
    pointerX = pressX,
    pointerY = pressY,
    panelX = panelX,
    panelY = panelY,
    panelW = panelW,
    panelH = panelH,
    radiusPx = radiusPx,
    maxHorizontalOffsetPx = maxHorizontalOffsetPx,
    maxVerticalOffsetPx = maxVerticalOffsetPx,
)

internal fun rectsDifferByMoreThan(
    a: Rect?,
    b: Rect,
    thresholdPx: Float,
): Boolean {
    if (a == null) return true
    return abs(a.left - b.left) > thresholdPx ||
        abs(a.top - b.top) > thresholdPx ||
        abs(a.right - b.right) > thresholdPx ||
        abs(a.bottom - b.bottom) > thresholdPx
}

internal data class AndroidExpandedReactionBounds(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

internal fun computeAndroidExpandedReactionBounds(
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
): AndroidExpandedReactionBounds {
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
    return AndroidExpandedReactionBounds(x = x, y = y, width = w, height = h)
}

internal fun canShowAndroidMessageReactions(
    isGroup: Boolean,
    message: Message,
    canSetMessageReaction: Boolean = true,
    isAiAssistantRoom: Boolean = false,
): Boolean = !isAiAssistantRoom && canReactToMessage(
    isGroup = isGroup,
    message = message,
    canSetMessageReaction = canSetMessageReaction,
)

@Composable
internal fun MessageContextMenu(
    anchor: MessageMenuAnchor?,
    isGroup: Boolean,
    antiRecallEnabled: Boolean = false,
    markdownEnabled: Boolean = true,
    canSetMessageReaction: Boolean = true,
    readOnlyMode: Boolean = false,
    isAiAssistantRoom: Boolean = false,
    recentReactionKeys: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onReact: (Message, ReactionChoice) -> Unit,
    onReply: (Message) -> Unit,
    onRepeat: (Message) -> Unit,
    onRegenerateAiMessage: ((Message) -> Unit)? = null,
    onStopAiGeneration: (() -> Unit)? = null,
    onResendAiMessage: ((Message) -> Unit)? = null,
    onCopy: (Message, String) -> Unit,
    onCopySelectedText: ((String) -> Unit)? = null,
    isShowingRawMarkdown: (Message) -> Boolean = { false },
    onToggleRawMarkdown: ((Message) -> Unit)? = null,
    onSaveImage: (Message) -> Unit,
    onSaveFileToDownloads: (Message) -> Unit,
    onSaveToLocalStickers: ((Message) -> Unit)? = null,
    onForward: (Message) -> Unit,
    onSummarizeForward: ((ForwardCardInfo) -> Unit)? = null,
    onQuote: ((Message) -> Unit)? = null,
    onMultiSelect: (Message) -> Unit,
    onFilterBySender: (Message) -> Unit,
    onLocateMessage: ((Message) -> Unit)? = null,
    onViewCardSource: ((Message) -> Unit)? = null,
    onSetEssence: ((Message, Boolean) -> Unit)? = null,
    onRevealRecalled: ((Message) -> Unit)? = null,
    onRecall: (Message) -> Unit,
    onDelete: ((Message) -> Unit)? = null,
    selfRole: GroupRoleRank = GroupRoleRank.MEMBER,
    groupMembersById: Map<Long, GroupMember> = emptyMap(),
    resolveEssenceState: (Message) -> MessageEssenceState = { MessageEssenceState.UNKNOWN },
    backdrop: LayerBackdrop? = null,
    hitBounds: AndroidMessageMenuHitBounds? = null,
    textSelectionHost: FocusedMessageTextSelectionHost? = null,
    focusController: MessageFocusController? = null,
    focusSafeTopDp: Dp = 0.dp,
    focusSafeBottomDp: Dp = 0.dp,
) {
    val sessionCache = remember {
        object {
            var displayed: MessageMenuAnchor? = null
            var sessionSeq: Int = 0
            var wasOpen: Boolean = false
        }
    }
    if (anchor != null) {
        val prev = sessionCache.displayed
        // Do NOT reset session when a pending-* message transitions to its real server ID mid-open!
        val isPendingPromotion = prev != null &&
            prev.message.isSelf &&
            anchor.message.isSelf &&
            prev.message.id.startsWith("pending-") &&
            !anchor.message.id.startsWith("pending-") &&
            kotlin.math.abs(prev.boundsInRoot.top - anchor.boundsInRoot.top) < 24f
        val isNewSession = !sessionCache.wasOpen ||
            prev == null ||
            (prev.message.id != anchor.message.id && !isPendingPromotion)
        sessionCache.displayed = anchor
        if (isNewSession) {
            sessionCache.sessionSeq += 1
        }
        sessionCache.wasOpen = true
    } else {
        sessionCache.wasOpen = false
    }

    val currentAnchor = anchor ?: sessionCache.displayed
    val anchorKey = sessionCache.sessionSeq
    var reactionExpanded by remember(anchorKey) { mutableStateOf(false) }
    var selectedCategory by remember(anchorKey) { mutableStateOf(ReactionPickerCategory.ALL) }

    val activeSelectedText by remember(textSelectionHost) {
        derivedStateOf { textSelectionHost?.selectedText }
    }
    val canSelectAllText by remember(textSelectionHost) {
        derivedStateOf { textSelectionHost?.canSelectAll == true }
    }
    val isSelectingText = anchor != null && !activeSelectedText.isNullOrEmpty()
    val displayedSelectionCache = remember(anchorKey) {
        object {
            var lastSelectedText: String = ""
            var lastCanSelectAll: Boolean = false
        }
    }
    if (!activeSelectedText.isNullOrEmpty()) {
        displayedSelectionCache.lastSelectedText = activeSelectedText!!
        displayedSelectionCache.lastCanSelectAll = canSelectAllText
    }
    LaunchedEffect(isSelectingText) {
        if (isSelectingText && reactionExpanded) {
            reactionExpanded = false
        }
    }

    BackHandler(enabled = anchor != null) {
        when {
            isSelectingText -> textSelectionHost?.clearSelection()
            reactionExpanded -> reactionExpanded = false
            else -> onDismiss()
        }
    }

    val canReactNow = currentAnchor != null &&
        !readOnlyMode &&
        canShowAndroidMessageReactions(isGroup, currentAnchor.message, canSetMessageReaction, isAiAssistantRoom)

    val reactionDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null && canReactNow && !reactionExpanded && !isSelectingText,
        resetKey = anchorKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 16f,
        initialOpen = false,
    )
    val expandedDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null && canReactNow && reactionExpanded && !isSelectingText,
        resetKey = anchorKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 17f,
        initialOpen = false,
    )
    val menuDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null && !reactionExpanded && !isSelectingText,
        resetKey = anchorKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 16f,
        initialOpen = false,
    )
    val selectionBarDropletState = rememberDropletAdhesionState(
        targetOpen = isSelectingText,
        resetKey = anchorKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 16f,
        initialOpen = false,
    )

    // Read granular boolean isVisible (NOT *.frame.isVisible) to eliminate 120Hz full-tree recomposition!
    val anyVisible = reactionDropletState.isVisible ||
        expandedDropletState.isVisible ||
        menuDropletState.isVisible ||
        selectionBarDropletState.isVisible

    val measuredHitRects = remember(anchorKey) {
        object {
            var quickReaction: Rect? = null
            var expandedReaction: Rect? = null
            var actionMenu: Rect? = null
            var selectionBar: Rect? = null
        }
    }

    SideEffect {
        if (hitBounds != null) {
            hitBounds.isReactionExpanded = anchor != null && reactionExpanded && !isSelectingText
            when {
                anchor == null -> hitBounds.clear()
                isSelectingText -> {
                    hitBounds.quickReactionRect = null
                    hitBounds.expandedReactionRect = null
                    hitBounds.actionMenuRect = null
                    hitBounds.selectionActionBarRect = measuredHitRects.selectionBar
                }
                reactionExpanded -> {
                    hitBounds.quickReactionRect = null
                    hitBounds.actionMenuRect = null
                    hitBounds.selectionActionBarRect = null
                    hitBounds.expandedReactionRect = measuredHitRects.expandedReaction
                }
                else -> {
                    hitBounds.expandedReactionRect = null
                    hitBounds.selectionActionBarRect = null
                    hitBounds.quickReactionRect = if (canReactNow) measuredHitRects.quickReaction else null
                    hitBounds.actionMenuRect = measuredHitRects.actionMenu
                }
            }
        }
        if (anchor == null && !anyVisible && sessionCache.displayed != null) {
            reactionExpanded = false
            sessionCache.displayed = null
        }
    }

    DisposableEffect(hitBounds) {
        onDispose {
            hitBounds?.clear()
        }
    }

    val emojiScales = remember { List(QqReactionCatalog.QUICK_BAR_LIMIT) { Animatable(0f) } }
    LaunchedEffect(anchor != null && canReactNow && !reactionExpanded && !isSelectingText, anchorKey) {
        if (anchor != null && canReactNow && !reactionExpanded && !isSelectingText) {
            emojiScales.forEach { it.snapTo(0.38f) }
            coroutineScope {
                emojiScales.forEachIndexed { idx, anim ->
                    launch {
                        delay(idx * 20L)
                        anim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = 0.54f,
                                stiffness = 500f,
                            ),
                        )
                    }
                }
            }
        }
    }

    if (currentAnchor == null || !anyVisible) return
    val msg = currentAnchor.message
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
        markdownEnabled && onToggleRawMarkdown != null && MessageMarkdownParser.canRenderMessageAsMarkdown(msg, antiRecallEnabled)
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
    val hasCopyableText = copyText.isNotEmpty() && (!msg.deleted || antiRecallPreserved)
    val canSaveImage = remember(msg.id, msg.files, msg.deleted, antiRecallPreserved) {
        (!msg.deleted || antiRecallPreserved) && msg.files.any { it.isImage && it.url.isNotBlank() }
    }
    val canSaveFileToDownloads = remember(msg.id, msg.files, msg.deleted, antiRecallPreserved) {
        (!msg.deleted || antiRecallPreserved) && msg.files.any { !it.isImage }
    }
    val isStickerMessage = remember(msg.id, msg.files) {
        msg.files.isNotEmpty() && msg.files.all { it.isImage && MessageVisualClassifier.isDeclaredSticker(it) }
    }
    val canRepeat = remember(msg.id, msg.content, msg.code, msg.files, msg.deleted, msg.system, isAiAssistantRoom) {
        !isAiAssistantRoom && BridgeJsonMapper.canRepeatMessage(msg)
    }
    val targetRole = remember(msg.senderId, msg.role, groupMembersById) {
        GroupRoleRank.from(groupMembersById[msg.senderId]?.role ?: msg.role)
    }
    val isPending = !isAiAssistantRoom && msg.isSelf && msg.id.startsWith("pending-") && !msg.deleted
    val canRecall = !isAiAssistantRoom && GroupManagementPolicy.canRecallMessage(isGroup, msg, selfRole, targetRole)
    val isSelf = msg.isSelf
    val canReact = !readOnlyMode && canShowAndroidMessageReactions(isGroup, msg, canSetMessageReaction, isAiAssistantRoom)
    LaunchedEffect(canReact) {
        if (!canReact) {
            reactionExpanded = false
        }
    }
    val resolvedPressInRoot = remember(currentAnchor) {
        resolvePressPositionInRoot(currentAnchor.pressPositionInRoot, currentAnchor.boundsInRoot)
    }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeDrawingInsets = WindowInsets.safeDrawing
    val fallbackOriginLeft = safeDrawingInsets.getLeft(density, layoutDirection).toFloat()
    val fallbackOriginTop = safeDrawingInsets.getTop(density).toFloat()
    val chatColors = LocalChatColors.current

    val sizeCache = remember(anchorKey) {
        object {
            var collapsedReactionSize: IntSize = IntSize.Zero
            var menuSize: IntSize = IntSize.Zero
            var selectionBarSize: IntSize = IntSize.Zero
            var lockedFocusShiftY: Int = 0
        }
    }
    val quickChoices = remember(recentReactionKeys) {
        QqReactionCatalog.quickChoices(recentReactionKeys)
    }
    val expandedChoices = remember(selectedCategory, recentReactionKeys) {
        QqReactionCatalog.choicesForCategory(selectedCategory, recentReactionKeys)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                // When focusController is active, ChatScreen renders the spotlight dim scrim behind
                // the message list so the focused bubble stays 100% crisp and unobstructed.
                if (focusController == null) {
                    Modifier.drawBehind {
                        val p = maxOf(
                            menuDropletState.frame.p,
                            reactionDropletState.frame.p,
                            expandedDropletState.frame.p,
                            selectionBarDropletState.frame.p,
                        ).coerceIn(0f, 1f)
                        val a = (0.14f * p).coerceIn(0f, 0.14f)
                        if (a > 0.001f) {
                            drawRect(Color.Black.copy(alpha = a))
                        }
                    }
                } else {
                    Modifier
                },
            )
            .then(
                // When hitBounds is provided, the parent chat container handles outside-tap dismissal
                // and lets touches over the focused message flow into its SelectionContainer.
                if (hitBounds == null) {
                    Modifier.clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = { if (anchor != null) onDismiss() },
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        var overlayBoundsInRoot by remember { mutableStateOf(Rect.Zero) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val next = coords.boundsInRoot()
                        if (overlayBoundsInRoot != next) {
                            overlayBoundsInRoot = next
                        }
                    }
                },
        ) {
            val overlayMaxWidth = maxWidth
            val overlayMaxHeight = maxHeight
            val overlayMaxWidthPx = with(density) { overlayMaxWidth.roundToPx() }
            val overlayMaxHeightPx = with(density) { overlayMaxHeight.roundToPx() }
            val marginPx = with(density) { 8.dp.roundToPx() }
            val sidePadPx = with(density) { 12.dp.roundToPx() }
            val gapPx = with(density) { 10.dp.roundToPx() }
            val handleClearancePx = with(density) { 42.dp.roundToPx() }
            val pushBreathingPx = with(density) { 12.dp.roundToPx() }
            val minScrollableMenuHeightPx = with(density) { 184.dp.roundToPx() }
            val focusSafeTopPx = maxOf(marginPx, with(density) { focusSafeTopDp.roundToPx() })
            val focusSafeBottomPx = (overlayMaxHeightPx - maxOf(marginPx, with(density) { focusSafeBottomDp.roundToPx() }))
                .coerceAtLeast(focusSafeTopPx)
            val spawnRadiusPx = with(density) { 16.dp.toPx() }
            val maxSpawnOffsetPx = with(density) { 28.dp.toPx() }
            val estMenuWPx = with(density) { 216.dp.roundToPx() }
            val estMenuHPx = with(density) { 308.dp.roundToPx() }
            val estReactionWPx = if (canReact) with(density) { 286.dp.roundToPx() } else 0
            val estReactionHPx = if (canReact) with(density) { 46.dp.roundToPx() } else 0
            val estHasOverlayBounds = overlayBoundsInRoot.width > 0f && overlayBoundsInRoot.height > 0f
            val estOriginLeft = if (estHasOverlayBounds) overlayBoundsInRoot.left else fallbackOriginLeft
            val estOriginTop = if (estHasOverlayBounds) overlayBoundsInRoot.top else fallbackOriginTop
            val enableFocusShift = focusController != null
            val initialPlacement = remember(anchorKey) {
                val px = (resolvedPressInRoot.x - estOriginLeft).roundToInt()
                val py = (resolvedPressInRoot.y - estOriginTop).roundToInt()
                val msgBounds = currentAnchor.boundsInRoot
                computeAndroidMessageMenuPlacement(
                    overlayWidth = overlayMaxWidthPx,
                    overlayHeight = overlayMaxHeightPx,
                    bubbleLeft = (msgBounds.left - estOriginLeft).roundToInt(),
                    bubbleTop = (msgBounds.top - estOriginTop).roundToInt(),
                    bubbleRight = (msgBounds.right - estOriginLeft).roundToInt(),
                    bubbleBottom = (msgBounds.bottom - estOriginTop).roundToInt(),
                    pressX = px,
                    pressY = py,
                    reactionW = estReactionWPx,
                    reactionH = estReactionHPx,
                    menuW = estMenuWPx,
                    menuH = estMenuHPx,
                    isSelf = isSelf,
                    sidePadPx = sidePadPx,
                    marginPx = marginPx,
                    gapPx = gapPx,
                    pushBreathingPx = pushBreathingPx,
                    minScrollableMenuHeightPx = minScrollableMenuHeightPx,
                    focusSafeTopPx = focusSafeTopPx,
                    focusSafeBottomPx = focusSafeBottomPx,
                    enableFocusShift = enableFocusShift,
                )
            }
            var reactionAbove by remember(anchorKey) { mutableStateOf(initialPlacement.reactionAbove) }
            var menuAbove by remember(anchorKey) { mutableStateOf(initialPlacement.menuAbove) }
            var reactionPivotX by remember(anchorKey) { mutableFloatStateOf(initialPlacement.reactionPivotX) }
            var menuPivotX by remember(anchorKey) { mutableFloatStateOf(initialPlacement.menuPivotX) }
            var selectionBarAbove by remember(anchorKey) { mutableStateOf(true) }
            var selectionBarPivotX by remember(anchorKey) { mutableFloatStateOf(0.5f) }
            var reactionSpawnAnchorInRoot by remember(anchorKey) {
                val px = (resolvedPressInRoot.x - estOriginLeft).roundToInt()
                val py = (resolvedPressInRoot.y - estOriginTop).roundToInt()
                mutableStateOf(
                    buildClampedFingerAnchorRectInRoot(
                        originLeft = estOriginLeft,
                        originTop = estOriginTop,
                        pressX = px,
                        pressY = py,
                        panelX = initialPlacement.reactionX,
                        panelY = initialPlacement.reactionY,
                        panelW = estReactionWPx,
                        panelH = estReactionHPx,
                        radiusPx = spawnRadiusPx,
                        maxHorizontalOffsetPx = maxSpawnOffsetPx,
                        maxVerticalOffsetPx = maxSpawnOffsetPx,
                    ),
                )
            }
            var menuSpawnAnchorInRoot by remember(anchorKey) {
                val px = (resolvedPressInRoot.x - estOriginLeft).roundToInt()
                val py = (resolvedPressInRoot.y - estOriginTop).roundToInt()
                mutableStateOf(
                    buildClampedFingerAnchorRectInRoot(
                        originLeft = estOriginLeft,
                        originTop = estOriginTop,
                        pressX = px,
                        pressY = py,
                        panelX = initialPlacement.menuX,
                        panelY = initialPlacement.menuY,
                        panelW = estMenuWPx,
                        panelH = initialPlacement.menuMaxHeight.coerceAtMost(estMenuHPx),
                        radiusPx = spawnRadiusPx,
                        maxHorizontalOffsetPx = maxSpawnOffsetPx,
                        maxVerticalOffsetPx = maxSpawnOffsetPx,
                    ),
                )
            }

            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    // Slot 0: Quick reaction capsule bar (glass water-droplet morph)
                    Box {
                        if (canReact) {
                            val capsuleShape = ReactionCapsuleShape
                            DropletAdhesionPanelHost(
                                state = reactionDropletState,
                                direction = if (reactionAbove) DropletExpandDirection.UP else DropletExpandDirection.DOWN,
                                anchorPivotX = reactionPivotX,
                                panelCornerRadius = 24.dp,
                                anchorBelowGap = 0.dp,
                                shadowBleed = 18.dp,
                                anchorBoundsInRoot = reactionSpawnAnchorInRoot,
                                includeButtonCap = false,
                                enableBridge = false,
                            ) {
                                ComposerGlassSurface(
                                    shape = capsuleShape,
                                    backdrop = backdrop,
                                    modifier = Modifier.onGloballyPositioned { coords ->
                                        if (coords.isAttached) {
                                            val rect = coords.boundsInRoot()
                                            measuredHitRects.quickReaction = rect
                                            if (hitBounds != null && anchor != null && !reactionExpanded && !isSelectingText) {
                                                hitBounds.quickReactionRect = rect
                                            }
                                        }
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clickable(
                                                indication = null,
                                                interactionSource = remember { MutableInteractionSource() },
                                                onClick = {},
                                            )
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        quickChoices.forEachIndexed { idx, choice ->
                                            val isActive = msg.reactions.any {
                                                it.id == choice.id && it.type == choice.type && it.isClicked
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .graphicsLayer {
                                                        val ep = emojiScales.getOrNull(idx)?.value?.coerceAtLeast(0f) ?: 1f
                                                        scaleX = ep
                                                        scaleY = ep
                                                        alpha = (ep * 1.25f).coerceIn(0f, 1f)
                                                    }
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isActive) MiuixTheme.colorScheme.primary.copy(alpha = 0.20f)
                                                        else Color.Transparent,
                                                    )
                                                    .clickable { if (anchor != null) onReact(msg, choice) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                AndroidReactionChoiceContent(
                                                    choice = choice,
                                                    faceSizeDp = 22,
                                                    emojiSizeSp = 19,
                                                )
                                            }
                                        }
                                        val lastEmojiAnim = emojiScales.lastOrNull()
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .graphicsLayer {
                                                    val expandScale = lastEmojiAnim?.value?.coerceAtLeast(0f) ?: 1f
                                                    scaleX = expandScale
                                                    scaleY = expandScale
                                                    alpha = (expandScale * 1.25f).coerceIn(0f, 1f)
                                                }
                                                .clip(CircleShape)
                                                .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.60f))
                                                .clickable {
                                                    if (anchor != null) {
                                                        selectedCategory = ReactionPickerCategory.ALL
                                                        reactionExpanded = true
                                                    }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            AndroidChevronIcon(
                                                pointUp = false,
                                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                modifier = Modifier.size(16.dp),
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
                            val expandedShape = ExpandedReactionShape
                            val maxGridW = (overlayMaxWidth - 24.dp).coerceAtLeast(220.dp)
                            val panelWidth = minOf(344.dp, maxGridW)
                            val maxGridH = (overlayMaxHeight - 32.dp).coerceAtLeast(180.dp)
                            val panelHeight = minOf(340.dp, maxGridH)
                            DropletAdhesionPanelHost(
                                state = expandedDropletState,
                                direction = if (reactionAbove) DropletExpandDirection.UP else DropletExpandDirection.DOWN,
                                anchorPivotX = reactionPivotX,
                                panelCornerRadius = 20.dp,
                                anchorBelowGap = 0.dp,
                                shadowBleed = 20.dp,
                                includeButtonCap = false,
                                enableBridge = false,
                            ) {
                                ComposerGlassSurface(
                                    shape = expandedShape,
                                    backdrop = backdrop,
                                    modifier = Modifier
                                        .width(panelWidth)
                                        .height(panelHeight)
                                        .onGloballyPositioned { coords ->
                                            if (coords.isAttached) {
                                                val rect = coords.boundsInRoot()
                                                measuredHitRects.expandedReaction = rect
                                                if (hitBounds != null && anchor != null && reactionExpanded && !isSelectingText) {
                                                    hitBounds.expandedReactionRect = rect
                                                }
                                            }
                                        },
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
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
                                                .padding(horizontal = 10.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ReactionPickerCategory.entries.forEach { cat ->
                                                val active = selectedCategory == cat
                                                Box(
                                                    modifier = Modifier
                                                        .clip(CategoryChipShape)
                                                        .background(
                                                            if (active) MiuixTheme.colorScheme.primary.copy(alpha = 0.20f)
                                                            else Color.Transparent,
                                                        )
                                                        .clickable { selectedCategory = cat }
                                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                                ) {
                                                    Text(
                                                        text = cat.label,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (active) {
                                                            MiuixTheme.colorScheme.primary
                                                        } else {
                                                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                                                        },
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.weight(1f))
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                                    .clickable { reactionExpanded = false },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                AndroidChevronIcon(
                                                    pointUp = true,
                                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                        }
                                        val reactionGridState = rememberLazyGridState()
                                        LazyVerticalGrid(
                                            state = reactionGridState,
                                            columns = GridCells.Fixed(8),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .verticalScrollbar(reactionGridState, compact = true),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            items(expandedChoices, key = { it.key }, contentType = { "reaction_choice" }) { choice ->
                                                val isActive = msg.reactions.any {
                                                    it.id == choice.id && it.type == choice.type && it.isClicked
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(38.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isActive) MiuixTheme.colorScheme.primary.copy(alpha = 0.20f)
                                                            else Color.Transparent,
                                                        )
                                                        .clickable { if (anchor != null) onReact(msg, choice) },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    AndroidReactionChoiceContent(
                                                        choice = choice,
                                                        faceSizeDp = 24,
                                                        emojiSizeSp = 20,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Slot 2: Action menu (glass water-droplet morph)
                    Box {
                        val menuScrollState = rememberScrollState()
                        val menuShape = ContextMenuShape
                        val dangerColor = if (chatColors.isDark) Color(0xFFFF6B6B) else Color(0xFFE53935)
                        DropletAdhesionPanelHost(
                            state = menuDropletState,
                            direction = if (menuAbove) DropletExpandDirection.UP else DropletExpandDirection.DOWN,
                            anchorPivotX = menuPivotX,
                            panelCornerRadius = 16.dp,
                            anchorBelowGap = 0.dp,
                            shadowBleed = 20.dp,
                            anchorBoundsInRoot = menuSpawnAnchorInRoot,
                            includeButtonCap = false,
                            enableBridge = false,
                        ) {
                            ComposerGlassSurface(
                                shape = menuShape,
                                backdrop = backdrop,
                                modifier = Modifier
                                    .width(216.dp)
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) {
                                            val rect = coords.boundsInRoot()
                                            measuredHitRects.actionMenu = rect
                                            if (hitBounds != null && anchor != null && !reactionExpanded && !isSelectingText) {
                                                hitBounds.actionMenuRect = rect
                                            }
                                        }
                                    },
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScrollbar(menuScrollState, compact = true)
                                        .verticalScroll(menuScrollState),
                                ) {
                        if (msg.system) {
                            if (onLocateMessage != null) {
                                MessageMenuRow(
                                    icon = MiuixIcons.Messages,
                                    label = "定位到聊天上下文",
                                    onClick = { if (anchor != null) onLocateMessage(msg) },
                                )
                            }
                            if (hasCopyableText) {
                                MessageMenuRow(
                                    icon = MiuixIcons.Copy,
                                    label = "复制",
                                    onClick = { if (anchor != null) onCopy(msg, copyText) },
                                )
                            }
                            if (!readOnlyMode) {
                                MessageMenuRow(
                                    icon = MiuixIcons.SelectAll,
                                    label = "多选",
                                    onClick = { if (anchor != null) onMultiSelect(msg) },
                                )
                                if (onDelete != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f)),
                                    )
                                    MessageMenuRow(
                                        icon = MiuixIcons.Delete,
                                        label = "删除",
                                        tint = dangerColor,
                                        onClick = { if (anchor != null) onDelete(msg) },
                                    )
                                }
                            }
                        } else {
                            if (onLocateMessage != null) {
                                MessageMenuRow(
                                    icon = MiuixIcons.Messages,
                                    label = "定位到聊天上下文",
                                    onClick = { if (anchor != null) onLocateMessage(msg) },
                                )
                            }
                            if (isAiAssistantRoom) {
                                if (!readOnlyMode && !msg.deleted) {
                                    if (!msg.isSelf) {
                                        if (msg.sendStatus == SendStatus.SENDING && onStopAiGeneration != null) {
                                            MessageMenuRow(
                                                icon = MiuixIcons.Close,
                                                label = "停止生成",
                                                tint = dangerColor,
                                                onClick = { if (anchor != null) onStopAiGeneration() },
                                            )
                                        } else if (msg.sendStatus != SendStatus.SENDING && onRegenerateAiMessage != null) {
                                            MessageMenuRow(
                                                icon = MiuixIcons.Refresh,
                                                label = "重新生成",
                                                onClick = { if (anchor != null) onRegenerateAiMessage(msg) },
                                            )
                                        }
                                    } else if (msg.content.isNotBlank() && onResendAiMessage != null) {
                                        MessageMenuRow(
                                            icon = MiuixIcons.Refresh,
                                            label = "再次发送",
                                            onClick = { if (anchor != null) onResendAiMessage(msg) },
                                        )
                                    }
                                }
                                if (hasCopyableText) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.Copy,
                                        label = "复制",
                                        onClick = { if (anchor != null) onCopy(msg, copyText) },
                                    )
                                }
                                val rawMarkdown = msg.content.trim()
                                if (!msg.isSelf && msg.isMarkdown && !msg.deleted && rawMarkdown.isNotEmpty() && rawMarkdown != copyText) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.Copy,
                                        label = "复制 Markdown",
                                        onClick = { if (anchor != null) onCopy(msg, rawMarkdown) },
                                    )
                                }
                                if (canToggleRawMarkdown && msg.sendStatus != SendStatus.SENDING) {
                                    MessageMenuRow(
                                        icon = if (showingRawMarkdown) MiuixIcons.Tune else MiuixIcons.Notes,
                                        label = if (showingRawMarkdown) "渲染 Markdown" else "显示原文",
                                        onClick = { if (anchor != null) onToggleRawMarkdown?.invoke(msg) },
                                    )
                                }
                                if (canSaveImage) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.Download,
                                        label = if (isStickerMessage) "保存表情" else "保存图片",
                                        onClick = { if (anchor != null) onSaveImage(msg) },
                                    )
                                }
                                if (canSaveFileToDownloads) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.Download,
                                        label = "保存到下载文件夹",
                                        onClick = { if (anchor != null) onSaveFileToDownloads(msg) },
                                    )
                                }
                                if (!msg.deleted && msg.sendStatus != SendStatus.SENDING) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.Forward,
                                        label = "转发",
                                        onClick = { if (anchor != null) onForward(msg) },
                                    )
                                }
                                if (onQuote != null && msg.sendStatus != SendStatus.SENDING && ChatQuoteFormatter.canQuoteMessage(msg, antiRecallEnabled)) {
                                    MessageMenuRow(
                                        icon = QuoteIcon,
                                        label = "Quote",
                                        onClick = { if (anchor != null) onQuote(msg) },
                                    )
                                }
                                if (!readOnlyMode) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.SelectAll,
                                        label = "多选",
                                        onClick = { if (anchor != null) onMultiSelect(msg) },
                                    )
                                    if (onDelete != null) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(0.5.dp)
                                                .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f)),
                                        )
                                        MessageMenuRow(
                                            icon = MiuixIcons.Delete,
                                            label = "删除",
                                            tint = dangerColor,
                                            onClick = { if (anchor != null) onDelete(msg) },
                                        )
                                    }
                                }
                            } else {
                            if (canRevealRecalled) {
                                MessageMenuRow(
                                    icon = MiuixIcons.Show,
                                    label = "显示撤回内容",
                                    onClick = { if (anchor != null) onRevealRecalled(msg) },
                                )
                            }
                            if (!readOnlyMode && !msg.deleted) {
                                MessageMenuRow(
                                    icon = MiuixIcons.Reply,
                                    label = "回复",
                                    onClick = { if (anchor != null) onReply(msg) },
                                )
                            }
                            if (!readOnlyMode && canRepeat) {
                                MessageMenuCustomRow(
                                    label = "复读",
                                    onClick = { if (anchor != null) onRepeat(msg) },
                                    iconContent = {
                                        PlusOneIcon(
                                            tint = MiuixTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                )
                            }
                            if (hasCopyableText) {
                                MessageMenuRow(
                                    icon = MiuixIcons.Copy,
                                    label = "复制",
                                    onClick = { if (anchor != null) onCopy(msg, copyText) },
                                )
                            }
                            if (canToggleRawMarkdown) {
                                MessageMenuRow(
                                    icon = if (showingRawMarkdown) MiuixIcons.Tune else MiuixIcons.Notes,
                                    label = if (showingRawMarkdown) "渲染 Markdown" else "显示原文",
                                    onClick = { if (anchor != null) onToggleRawMarkdown?.invoke(msg) },
                                )
                            }
                            if (canSaveImage) {
                                MessageMenuRow(
                                    icon = MiuixIcons.Download,
                                    label = if (isStickerMessage) "保存表情" else "保存图片",
                                    onClick = { if (anchor != null) onSaveImage(msg) },
                                )
                                if (onSaveToLocalStickers != null) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.Favorites,
                                        label = "存到表情库",
                                        onClick = { if (anchor != null) onSaveToLocalStickers(msg) },
                                    )
                                }
                            }
                            if (canSaveFileToDownloads) {
                                MessageMenuRow(
                                    icon = MiuixIcons.Download,
                                    label = "保存到下载文件夹",
                                    onClick = { if (anchor != null) onSaveFileToDownloads(msg) },
                                )
                            }
                            if (!msg.deleted) {
                                val forwardCard = remember(msg.id, msg.content, msg.code) {
                                    MessageFormatter.parseForwardCard(msg.content, msg.code)
                                }
                                if (forwardCard != null && onSummarizeForward != null) {
                                    MessageMenuRow(
                                        icon = AiSparkleIcon,
                                        label = "AI 总结转发内容",
                                        tint = AiGlowEffect.AccentViolet,
                                        onClick = { if (anchor != null) onSummarizeForward(forwardCard) },
                                    )
                                }
                                MessageMenuRow(
                                    icon = MiuixIcons.Forward,
                                    label = "转发",
                                    onClick = { if (anchor != null) onForward(msg) },
                                )
                                if (onQuote != null && ChatQuoteFormatter.canQuoteMessage(msg, antiRecallEnabled)) {
                                    MessageMenuRow(
                                        icon = QuoteIcon,
                                        label = "Quote",
                                        onClick = { if (anchor != null) onQuote(msg) },
                                    )
                                }
                                if (!readOnlyMode) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.SelectAll,
                                        label = "多选",
                                        onClick = { if (anchor != null) onMultiSelect(msg) },
                                    )
                                }
                            } else {
                                if (onQuote != null && ChatQuoteFormatter.canQuoteMessage(msg, antiRecallEnabled)) {
                                    MessageMenuRow(
                                        icon = QuoteIcon,
                                        label = "Quote",
                                        onClick = { if (anchor != null) onQuote(msg) },
                                    )
                                }
                                if (!readOnlyMode) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.SelectAll,
                                        label = "多选",
                                        onClick = { if (anchor != null) onMultiSelect(msg) },
                                    )
                                }
                            }
                            if (!readOnlyMode && isGroup && msg.senderId > 0L) {
                                MessageMenuRow(
                                    icon = MiuixIcons.Filter,
                                    label = "只看TA的发言",
                                    onClick = { if (anchor != null) onFilterBySender(msg) },
                                )
                            }
                            if (!readOnlyMode && onSetEssence != null && GroupManagementPolicy.canManageEssence(isGroup, msg, selfRole)) {
                                when (resolveEssenceState(msg)) {
                                    MessageEssenceState.ESSENCE -> {
                                        MessageMenuRow(
                                            icon = MiuixIcons.Unpin,
                                            label = "移出精华",
                                            onClick = { if (anchor != null) onSetEssence(msg, false) },
                                        )
                                    }
                                    MessageEssenceState.NOT_ESSENCE -> {
                                        MessageMenuRow(
                                            icon = MiuixIcons.Favorites,
                                            label = "设为精华",
                                            onClick = { if (anchor != null) onSetEssence(msg, true) },
                                        )
                                    }
                                    MessageEssenceState.UNKNOWN -> {
                                        MessageMenuRow(
                                            icon = MiuixIcons.Favorites,
                                            label = "设为精华",
                                            onClick = { if (anchor != null) onSetEssence(msg, true) },
                                        )
                                        MessageMenuRow(
                                            icon = MiuixIcons.Unpin,
                                            label = "移出精华",
                                            onClick = { if (anchor != null) onSetEssence(msg, false) },
                                        )
                                    }
                                }
                            }
                            if (!msg.code.isNullOrBlank() && (!msg.deleted || antiRecallPreserved) && onViewCardSource != null) {
                                MessageMenuRow(
                                    icon = MiuixIcons.Info,
                                    label = "查看卡片源码",
                                    onClick = { if (anchor != null) onViewCardSource(msg) },
                                )
                            }
                            val canDeleteMsg = !readOnlyMode && !isPending && onDelete != null
                            if (!readOnlyMode && (canRecall || isPending || canDeleteMsg)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(0.5.dp)
                                        .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f)),
                                )
                                if (canRecall || isPending) {
                                    MessageMenuRow(
                                        icon = if (isPending) MiuixIcons.Delete else MiuixIcons.Undo,
                                        label = if (isPending) "删除失败消息" else "撤回",
                                        tint = dangerColor,
                                        onClick = { if (anchor != null) onRecall(msg) },
                                    )
                                }
                                if (canDeleteMsg) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.Delete,
                                        label = "删除",
                                        tint = dangerColor,
                                        onClick = { if (anchor != null) onDelete(msg) },
                                    )
                                }
                            }
                            }
                        }
                        }
                        }
                        }
                    }

                    // Slot 3: Focused partial text-selection glass capsule (Copy / Select All)
                    Box {
                        if (textSelectionHost != null && selectionBarDropletState.isVisible) {
                            val showSelectAll = if (isSelectingText) canSelectAllText else displayedSelectionCache.lastCanSelectAll
                            DropletAdhesionPanelHost(
                                state = selectionBarDropletState,
                                direction = if (selectionBarAbove) DropletExpandDirection.UP else DropletExpandDirection.DOWN,
                                anchorPivotX = selectionBarPivotX,
                                panelCornerRadius = 24.dp,
                                anchorBelowGap = 0.dp,
                                shadowBleed = 18.dp,
                                includeButtonCap = false,
                                enableBridge = false,
                            ) {
                                ComposerGlassSurface(
                                    shape = ReactionCapsuleShape,
                                    backdrop = backdrop,
                                    modifier = Modifier.onGloballyPositioned { coords ->
                                        if (coords.isAttached) {
                                            val rect = coords.boundsInRoot()
                                            measuredHitRects.selectionBar = rect
                                            if (hitBounds != null && isSelectingText) {
                                                hitBounds.selectionActionBarRect = rect
                                            }
                                        }
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable {
                                                    val textToCopy = activeSelectedText
                                                        ?.takeIf { it.isNotEmpty() }
                                                        ?: displayedSelectionCache.lastSelectedText
                                                    if (anchor != null && textToCopy.isNotEmpty()) {
                                                        if (onCopySelectedText != null) {
                                                            onCopySelectedText(textToCopy)
                                                        } else {
                                                            onCopy(msg, textToCopy)
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = MiuixIcons.Copy,
                                                contentDescription = "复制",
                                                tint = MiuixTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(17.dp),
                                            )
                                            Text(
                                                text = "复制",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MiuixTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                            )
                                        }
                                        if (showSelectAll) {
                                            Box(
                                                modifier = Modifier
                                                    .width(0.75.dp)
                                                    .height(18.dp)
                                                    .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f)),
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        if (anchor != null) {
                                                            textSelectionHost.selectAll()
                                                        }
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = MiuixIcons.SelectAll,
                                                    contentDescription = "全选",
                                                    tint = MiuixTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(17.dp),
                                                )
                                                Text(
                                                    text = "全选",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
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
                val selectionBarPlaceable = measurables[3].measure(loose)
                if (selectionBarPlaceable.width > 0 && selectionBarPlaceable.height > 0) {
                    sizeCache.selectionBarSize = IntSize(selectionBarPlaceable.width, selectionBarPlaceable.height)
                }

                if (quickReactionPlaceable.width > 0 && quickReactionPlaceable.height > 0) {
                    sizeCache.collapsedReactionSize = IntSize(quickReactionPlaceable.width, quickReactionPlaceable.height)
                }
                val collapsedW = if (quickReactionPlaceable.width > 0) quickReactionPlaceable.width else sizeCache.collapsedReactionSize.width
                val collapsedH = if (quickReactionPlaceable.height > 0) quickReactionPlaceable.height else sizeCache.collapsedReactionSize.height

                val hasOverlayBoundsMeasure = overlayBoundsInRoot.width > 0f && overlayBoundsInRoot.height > 0f
                val measureOriginLeft = if (hasOverlayBoundsMeasure) overlayBoundsInRoot.left else fallbackOriginLeft
                val measureOriginTop = if (hasOverlayBoundsMeasure) overlayBoundsInRoot.top else fallbackOriginTop
                val measureBounds = currentAnchor.boundsInRoot
                val menuMaxH = computeMessageMenuMaxHeightBudget(
                    overlayWidth = constraints.maxWidth,
                    overlayHeight = constraints.maxHeight,
                    bubbleLeft = (measureBounds.left - measureOriginLeft).roundToInt(),
                    bubbleTop = (measureBounds.top - measureOriginTop).roundToInt(),
                    bubbleRight = (measureBounds.right - measureOriginLeft).roundToInt(),
                    bubbleBottom = (measureBounds.bottom - measureOriginTop).roundToInt(),
                    reactionH = collapsedH,
                    estimatedMenuW = estMenuWPx,
                    sidePadPx = sidePadPx,
                    marginPx = marginPx,
                    gapPx = gapPx,
                    minScrollableMenuHeightPx = minScrollableMenuHeightPx,
                    enableFocusShift = enableFocusShift,
                )
                val menuLoose = loose.copy(maxHeight = menuMaxH)
                val menuPlaceable = measurables[2].measure(menuLoose)
                if (menuPlaceable.width > 0 && menuPlaceable.height > 0) {
                    sizeCache.menuSize = IntSize(menuPlaceable.width, menuPlaceable.height)
                }

                val menuW = if (menuPlaceable.width > 0) menuPlaceable.width else sizeCache.menuSize.width
                val menuH = if (menuPlaceable.height > 0) menuPlaceable.height else sizeCache.menuSize.height

                layout(constraints.maxWidth, constraints.maxHeight) {
                    val liveOrigin = coordinates?.takeIf { it.isAttached }?.positionInRoot()
                    val hasOverlayBounds = overlayBoundsInRoot.width > 0f && overlayBoundsInRoot.height > 0f
                    val originLeft = liveOrigin?.x ?: if (hasOverlayBounds) overlayBoundsInRoot.left else fallbackOriginLeft
                    val originTop = liveOrigin?.y ?: if (hasOverlayBounds) overlayBoundsInRoot.top else fallbackOriginTop
                    val pressX = (resolvedPressInRoot.x - originLeft).roundToInt()
                    val pressY = (resolvedPressInRoot.y - originTop).roundToInt()
                    val msgBounds = currentAnchor.boundsInRoot
                    val bubbleLeft = (msgBounds.left - originLeft).roundToInt()
                    val bubbleTop = (msgBounds.top - originTop).roundToInt()
                    val bubbleRight = (msgBounds.right - originLeft).roundToInt()
                    val bubbleBottom = (msgBounds.bottom - originTop).roundToInt()

                    val placement = computeAndroidMessageMenuPlacement(
                        overlayWidth = constraints.maxWidth,
                        overlayHeight = constraints.maxHeight,
                        bubbleLeft = bubbleLeft,
                        bubbleTop = bubbleTop,
                        bubbleRight = bubbleRight,
                        bubbleBottom = bubbleBottom,
                        pressX = pressX,
                        pressY = pressY,
                        reactionW = collapsedW,
                        reactionH = collapsedH,
                        menuW = menuW,
                        menuH = menuH,
                        isSelf = isSelf,
                        sidePadPx = sidePadPx,
                        marginPx = marginPx,
                        gapPx = gapPx,
                        pushBreathingPx = pushBreathingPx,
                        minScrollableMenuHeightPx = minScrollableMenuHeightPx,
                        focusSafeTopPx = focusSafeTopPx,
                        focusSafeBottomPx = (constraints.maxHeight - maxOf(marginPx, with(density) { focusSafeBottomDp.roundToPx() }))
                            .coerceAtLeast(focusSafeTopPx),
                        enableFocusShift = enableFocusShift,
                    )

                    if (anchor != null && !isSelectingText) {
                        sizeCache.lockedFocusShiftY = placement.focusShiftY
                        focusController?.updateTargets(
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
                    if (abs(reactionPivotX - placement.reactionPivotX) > 0.02f) {
                        reactionPivotX = placement.reactionPivotX
                    }
                    if (abs(menuPivotX - placement.menuPivotX) > 0.02f) {
                        menuPivotX = placement.menuPivotX
                    }
                    val nextReactionAnchor = buildClampedFingerAnchorRectInRoot(
                        originLeft = originLeft,
                        originTop = originTop,
                        pressX = pressX,
                        pressY = pressY,
                        panelX = placement.reactionX,
                        panelY = placement.reactionY,
                        panelW = collapsedW,
                        panelH = collapsedH,
                        radiusPx = spawnRadiusPx,
                        maxHorizontalOffsetPx = maxSpawnOffsetPx,
                        maxVerticalOffsetPx = maxSpawnOffsetPx,
                    )
                    if (rectsDifferByMoreThan(reactionSpawnAnchorInRoot, nextReactionAnchor, 1f)) {
                        reactionSpawnAnchorInRoot = nextReactionAnchor
                    }
                    val nextMenuAnchor = buildClampedFingerAnchorRectInRoot(
                        originLeft = originLeft,
                        originTop = originTop,
                        pressX = pressX,
                        pressY = pressY,
                        panelX = placement.menuX,
                        panelY = placement.menuY,
                        panelW = menuW,
                        panelH = menuH,
                        radiusPx = spawnRadiusPx,
                        maxHorizontalOffsetPx = maxSpawnOffsetPx,
                        maxVerticalOffsetPx = maxSpawnOffsetPx,
                    )
                    if (rectsDifferByMoreThan(menuSpawnAnchorInRoot, nextMenuAnchor, 1f)) {
                        menuSpawnAnchorInRoot = nextMenuAnchor
                    }

                    if (quickReactionPlaceable.width > 0 && quickReactionPlaceable.height > 0) {
                        quickReactionPlaceable.placeRelative(placement.reactionX, placement.reactionY)
                    }
                    if (menuPlaceable.width > 0 && menuPlaceable.height > 0) {
                        menuPlaceable.placeRelative(placement.menuX, placement.menuY)
                    }
                    if (expandedReactionPlaceable.width > 0 && expandedReactionPlaceable.height > 0) {
                        val expandedBounds = computeAndroidExpandedReactionBounds(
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
                    if (selectionBarPlaceable.width > 0 && selectionBarPlaceable.height > 0) {
                        val lockedShiftY = if (isSelectingText) sizeCache.lockedFocusShiftY else placement.focusShiftY
                        val barPlacement = computeAndroidTextSelectionBarPlacement(
                            overlayWidth = constraints.maxWidth,
                            overlayHeight = constraints.maxHeight,
                            effectiveBubbleLeft = bubbleLeft,
                            effectiveBubbleTop = bubbleTop + lockedShiftY,
                            effectiveBubbleRight = bubbleRight,
                            effectiveBubbleBottom = bubbleBottom + lockedShiftY,
                            barW = selectionBarPlaceable.width,
                            barH = selectionBarPlaceable.height,
                            sidePadPx = sidePadPx,
                            marginPx = marginPx,
                            gapPx = gapPx,
                            handleClearancePx = handleClearancePx,
                        )
                        if (selectionBarAbove != barPlacement.aboveBubble) {
                            selectionBarAbove = barPlacement.aboveBubble
                        }
                        if (abs(selectionBarPivotX - barPlacement.pivotX) > 0.02f) {
                            selectionBarPivotX = barPlacement.pivotX
                        }
                        selectionBarPlaceable.placeRelative(barPlacement.x, barPlacement.y)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color = MiuixTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    MessageMenuCustomRow(
        label = label,
        tint = tint,
        onClick = onClick,
        iconContent = {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        },
    )
}

@Composable
private fun MessageMenuCustomRow(
    label: String,
    tint: Color = MiuixTheme.colorScheme.onSurface,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        iconContent()
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 14.5.sp,
            color = tint,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AndroidReactionChoiceContent(
    choice: ReactionChoice,
    faceSizeDp: Int,
    emojiSizeSp: Int,
) {
    val faceUri = choice.faceId?.let { QqFaceCatalog.assetUri(it) }
    val animatedCodepoint = if (faceUri == null && LocalAnimatedEmojiEnabled.current) {
        choice.unicodeEmoji?.let { AnimatedEmojiCatalog.resolveCodepoint(it) }
    } else {
        null
    }
    when {
        faceUri != null -> {
            val context = LocalContext.current
            val density = LocalDensity.current
            val sizePx = with(density) { faceSizeDp.dp.roundToPx().coerceAtLeast(1) }
            val request = remember(context, faceUri, sizePx) {
                ImageRequest.Builder(context)
                    .data(faceUri)
                    .size(sizePx, sizePx)
                    .precision(Precision.INEXACT)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = choice.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(faceSizeDp.dp),
            )
        }

        animatedCodepoint != null -> {
            AnimatedEmojiLottie(
                codepoint = animatedCodepoint,
                fallbackEmoji = choice.unicodeEmoji ?: choice.displayText,
                fallbackFontSizeSp = emojiSizeSp.toFloat(),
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

@Composable
private fun AndroidChevronIcon(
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
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
            onDrawBehind {
                drawPath(path = path, color = tint, style = stroke)
            }
        },
    )
}

@Composable
private fun PlusOneIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.75.dp.toPx()

        // Plus sign on the left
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

        // Digit "1" on the right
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
