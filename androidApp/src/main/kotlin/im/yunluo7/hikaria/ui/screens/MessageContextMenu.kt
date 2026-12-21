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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletExpandDirection
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.components.ComposerGlassSurface
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import im.yunluo7.hikaria.data.canReactToMessage
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.MessageEssenceState
import im.yunluo7.hikaria.protocol.MessageFormatter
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Filter
import top.yukonga.miuix.kmp.icon.extended.Forward
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Reply
import top.yukonga.miuix.kmp.icon.extended.SelectAll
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
    val reactionAbove: Boolean,
    val menuAbove: Boolean,
    val reactionPivotX: Float,
    val menuPivotX: Float,
)

internal fun computeAndroidMessageMenuPlacement(
    overlayWidth: Int,
    overlayHeight: Int,
    pressX: Int,
    pressY: Int,
    reactionW: Int,
    reactionH: Int,
    menuW: Int,
    menuH: Int,
    sidePadPx: Int,
    marginPx: Int,
    gapPx: Int,
): AndroidMessageMenuPlacement {
    val safeLeft = sidePadPx
    val maxMenuX = (overlayWidth - menuW - sidePadPx).coerceAtLeast(safeLeft)
    val maxReactionX = (overlayWidth - reactionW - sidePadPx).coerceAtLeast(safeLeft)
    val menuX = (pressX - menuW / 2).coerceIn(safeLeft, maxMenuX)
    val reactionX = if (reactionW > 0) {
        (pressX - reactionW / 2).coerceIn(safeLeft, maxReactionX)
    } else {
        safeLeft
    }

    val safeTop = marginPx
    val safeBottom = (overlayHeight - marginPx).coerceAtLeast(safeTop)
    val maxMenuY = (safeBottom - menuH).coerceAtLeast(safeTop)
    val spaceAbove = pressY - gapPx - safeTop
    val spaceBelow = safeBottom - (pressY + gapPx)

    val reactionY: Int
    val menuY: Int
    val reactionAbove: Boolean
    val menuAbove: Boolean

    if (reactionH <= 0) {
        reactionY = safeTop
        reactionAbove = true
        when {
            spaceBelow >= menuH -> {
                menuY = pressY + gapPx
                menuAbove = false
            }
            spaceAbove >= menuH -> {
                menuY = pressY - gapPx - menuH
                menuAbove = true
            }
            else -> {
                val desired = if (spaceBelow >= spaceAbove) pressY + gapPx else pressY - gapPx - menuH
                menuY = desired.coerceIn(safeTop, maxMenuY)
                menuAbove = (menuY + menuH * 0.5f) < pressY
            }
        }
    } else {
        when {
            // Case 1: 常规 — 表情回应在手指正上方，操作菜单在手指正下方
            spaceAbove >= reactionH && spaceBelow >= menuH -> {
                reactionY = pressY - gapPx - reactionH
                menuY = pressY + gapPx
                reactionAbove = true
                menuAbove = false
            }
            // Case 2: 靠近底部 — 操作菜单在手指正上方，表情回应堆叠在菜单上方
            spaceAbove >= menuH + gapPx + reactionH -> {
                menuY = pressY - gapPx - menuH
                reactionY = menuY - gapPx - reactionH
                reactionAbove = true
                menuAbove = true
            }
            // Case 3: 靠近顶部 — 表情回应在手指正下方，操作菜单堆叠在回应下方
            spaceBelow >= reactionH + gapPx + menuH -> {
                reactionY = pressY + gapPx
                menuY = reactionY + reactionH + gapPx
                reactionAbove = false
                menuAbove = false
            }
            // Case 4: 兜底（矮视口等）— 上下安全区内排布，不互相遮挡
            else -> {
                val minMenuYWithReaction = (safeTop + reactionH + gapPx).coerceAtMost(maxMenuY)
                val desiredMenuY = if (spaceBelow >= spaceAbove) pressY + gapPx else pressY - gapPx - menuH
                menuY = desiredMenuY.coerceIn(minMenuYWithReaction, maxMenuY)
                reactionY = (menuY - gapPx - reactionH).coerceAtLeast(safeTop)
                menuAbove = (menuY + menuH * 0.5f) < pressY
                reactionAbove = (reactionY + reactionH * 0.5f) < pressY
            }
        }
    }

    val menuPivotX = if (menuW > 0) {
        ((pressX - menuX).toFloat() / menuW.toFloat()).coerceIn(0.06f, 0.94f)
    } else {
        0.5f
    }
    val reactionPivotX = if (reactionW > 0) {
        ((pressX - reactionX).toFloat() / reactionW.toFloat()).coerceIn(0.06f, 0.94f)
    } else {
        0.5f
    }

    return AndroidMessageMenuPlacement(
        reactionX = reactionX,
        reactionY = reactionY,
        menuX = menuX,
        menuY = menuY,
        reactionAbove = reactionAbove,
        menuAbove = menuAbove,
        reactionPivotX = reactionPivotX,
        menuPivotX = menuPivotX,
    )
}

internal fun buildClampedFingerAnchorRectInRoot(
    originLeft: Float,
    originTop: Float,
    pressX: Int,
    pressY: Int,
    panelY: Int,
    panelH: Int,
    radiusPx: Float,
    maxVerticalOffsetPx: Float,
): Rect {
    val safeRadius = radiusPx.coerceAtLeast(1f)
    val safeMaxOffset = maxVerticalOffsetPx.coerceAtLeast(0f)
    val minY = panelY.toFloat() - safeMaxOffset
    val maxY = panelY.toFloat() + panelH.coerceAtLeast(0).toFloat() + safeMaxOffset
    val localY = pressY.toFloat().coerceIn(minY, maxY)
    val cx = originLeft + pressX.toFloat()
    val cy = originTop + localY
    return Rect(
        left = cx - safeRadius,
        top = cy - safeRadius,
        right = cx + safeRadius,
        bottom = cy + safeRadius,
    )
}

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
): Boolean = canReactToMessage(
    isGroup = isGroup,
    message = message,
    canSetMessageReaction = canSetMessageReaction,
)

@Composable
internal fun MessageContextMenu(
    anchor: MessageMenuAnchor?,
    isGroup: Boolean,
    canSetMessageReaction: Boolean = true,
    readOnlyMode: Boolean = false,
    recentReactionKeys: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onReact: (Message, ReactionChoice) -> Unit,
    onReply: (Message) -> Unit,
    onRepeat: (Message) -> Unit,
    onCopy: (Message, String) -> Unit,
    onSaveImage: (Message) -> Unit,
    onSaveFileToDownloads: (Message) -> Unit,
    onSaveToLocalStickers: ((Message) -> Unit)? = null,
    onForward: (Message) -> Unit,
    onMultiSelect: (Message) -> Unit,
    onFilterBySender: (Message) -> Unit,
    onLocateMessage: ((Message) -> Unit)? = null,
    onViewCardSource: ((Message) -> Unit)? = null,
    onSetEssence: ((Message, Boolean) -> Unit)? = null,
    onRecall: (Message) -> Unit,
    onDelete: ((Message) -> Unit)? = null,
    selfRole: GroupRoleRank = GroupRoleRank.MEMBER,
    groupMembersById: Map<Long, GroupMember> = emptyMap(),
    resolveEssenceState: (Message) -> MessageEssenceState = { MessageEssenceState.UNKNOWN },
    backdrop: LayerBackdrop? = null,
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

    BackHandler(enabled = anchor != null) {
        if (reactionExpanded) {
            reactionExpanded = false
        } else {
            onDismiss()
        }
    }

    val canReactNow = currentAnchor != null &&
        !readOnlyMode &&
        canShowAndroidMessageReactions(isGroup, currentAnchor.message, canSetMessageReaction)

    val reactionDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null && canReactNow && !reactionExpanded,
        resetKey = anchorKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 16f,
        initialOpen = false,
    )
    val expandedDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null && canReactNow && reactionExpanded,
        resetKey = anchorKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 17f,
        initialOpen = false,
    )
    val menuDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null && !reactionExpanded,
        resetKey = anchorKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 16f,
        initialOpen = false,
    )

    // Read granular boolean isVisible (NOT *.frame.isVisible) to eliminate 120Hz full-tree recomposition!
    val anyVisible = reactionDropletState.isVisible ||
        expandedDropletState.isVisible ||
        menuDropletState.isVisible

    SideEffect {
        if (anchor == null && !anyVisible && sessionCache.displayed != null) {
            reactionExpanded = false
            sessionCache.displayed = null
        }
    }

    val emojiScales = remember { List(QqReactionCatalog.QUICK_BAR_LIMIT) { Animatable(0f) } }
    LaunchedEffect(anchor != null && canReactNow && !reactionExpanded, anchorKey) {
        if (anchor != null && canReactNow && !reactionExpanded) {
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
    val textOptions = LocalChatTextDisplayOptions.current
    val copyText = remember(msg.id, msg.content, msg.code, msg.deleted, msg.recallInfo, msg.isMarkdown, textOptions) {
        MessageTextPostProcessor.processPlainPreviewText(
            MessageFormatter.toPlainPreviewText(
                RecallInfoFormatter.sanitizePreservedBody(msg),
                msg.code,
                isMarkdown = msg.isMarkdown,
            ),
            textOptions,
        ).trim()
    }
    val hasCopyableText = copyText.isNotEmpty()
    val canSaveImage = remember(msg.id, msg.files) {
        msg.files.any { it.isImage && it.url.isNotBlank() }
    }
    val canSaveFileToDownloads = remember(msg.id, msg.files) {
        msg.files.any { !it.isImage }
    }
    val isStickerMessage = remember(msg.id, msg.files) {
        msg.files.isNotEmpty() && msg.files.all { it.isImage && MessageVisualClassifier.isDeclaredSticker(it) }
    }
    val canRepeat = remember(msg.id, msg.content, msg.code, msg.files, msg.deleted, msg.system) {
        BridgeJsonMapper.canRepeatMessage(msg)
    }
    val targetRole = remember(msg.senderId, msg.role, groupMembersById) {
        GroupRoleRank.from(groupMembersById[msg.senderId]?.role ?: msg.role)
    }
    val isPending = msg.isSelf && msg.id.startsWith("pending-") && !msg.deleted
    val canRecall = GroupManagementPolicy.canRecallMessage(isGroup, msg, selfRole, targetRole)
    val isSelf = msg.isSelf
    val canReact = !readOnlyMode && canShowAndroidMessageReactions(isGroup, msg, canSetMessageReaction)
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
            .drawBehind {
                val p = maxOf(
                    menuDropletState.frame.p,
                    reactionDropletState.frame.p,
                    expandedDropletState.frame.p,
                ).coerceIn(0f, 1f)
                val a = (0.14f * p).coerceIn(0f, 0.14f)
                if (a > 0.001f) {
                    drawRect(Color.Black.copy(alpha = a))
                }
            }
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = { if (anchor != null) onDismiss() },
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
            val gapPx = with(density) { 8.dp.roundToPx() }
            val spawnRadiusPx = with(density) { 16.dp.toPx() }
            val maxSpawnOffsetPx = with(density) { 24.dp.toPx() }
            val estMenuWPx = with(density) { 216.dp.roundToPx() }
            val estMenuHPx = with(density) { 308.dp.roundToPx() }
            val estReactionWPx = if (canReact) with(density) { 286.dp.roundToPx() } else 0
            val estReactionHPx = if (canReact) with(density) { 46.dp.roundToPx() } else 0
            val estHasOverlayBounds = overlayBoundsInRoot.width > 0f && overlayBoundsInRoot.height > 0f
            val estOriginLeft = if (estHasOverlayBounds) overlayBoundsInRoot.left else fallbackOriginLeft
            val estOriginTop = if (estHasOverlayBounds) overlayBoundsInRoot.top else fallbackOriginTop
            val initialPlacement = remember(anchorKey) {
                val px = (resolvedPressInRoot.x - estOriginLeft).roundToInt()
                val py = (resolvedPressInRoot.y - estOriginTop).roundToInt()
                computeAndroidMessageMenuPlacement(
                    overlayWidth = overlayMaxWidthPx,
                    overlayHeight = overlayMaxHeightPx,
                    pressX = px,
                    pressY = py,
                    reactionW = estReactionWPx,
                    reactionH = estReactionHPx,
                    menuW = estMenuWPx,
                    menuH = estMenuHPx,
                    sidePadPx = sidePadPx,
                    marginPx = marginPx,
                    gapPx = gapPx,
                )
            }
            var reactionAbove by remember(anchorKey) { mutableStateOf(initialPlacement.reactionAbove) }
            var menuAbove by remember(anchorKey) { mutableStateOf(initialPlacement.menuAbove) }
            var reactionPivotX by remember(anchorKey) { mutableFloatStateOf(initialPlacement.reactionPivotX) }
            var menuPivotX by remember(anchorKey) { mutableFloatStateOf(initialPlacement.menuPivotX) }
            var reactionSpawnAnchorInRoot by remember(anchorKey) {
                val px = (resolvedPressInRoot.x - estOriginLeft).roundToInt()
                val py = (resolvedPressInRoot.y - estOriginTop).roundToInt()
                mutableStateOf(
                    buildClampedFingerAnchorRectInRoot(
                        originLeft = estOriginLeft,
                        originTop = estOriginTop,
                        pressX = px,
                        pressY = py,
                        panelY = initialPlacement.reactionY,
                        panelH = estReactionHPx,
                        radiusPx = spawnRadiusPx,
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
                        panelY = initialPlacement.menuY,
                        panelH = estMenuHPx,
                        radiusPx = spawnRadiusPx,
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
                                        .height(panelHeight),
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
                                modifier = Modifier.width(216.dp),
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
                                MessageMenuRow(
                                    icon = MiuixIcons.Forward,
                                    label = "转发",
                                    onClick = { if (anchor != null) onForward(msg) },
                                )
                                if (!readOnlyMode) {
                                    MessageMenuRow(
                                        icon = MiuixIcons.SelectAll,
                                        label = "多选",
                                        onClick = { if (anchor != null) onMultiSelect(msg) },
                                    )
                                }
                            } else if (!readOnlyMode) {
                                MessageMenuRow(
                                    icon = MiuixIcons.SelectAll,
                                    label = "多选",
                                    onClick = { if (anchor != null) onMultiSelect(msg) },
                                )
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
                            if (!msg.code.isNullOrBlank() && onViewCardSource != null) {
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

                if (quickReactionPlaceable.width > 0 && quickReactionPlaceable.height > 0) {
                    sizeCache.collapsedReactionSize = IntSize(quickReactionPlaceable.width, quickReactionPlaceable.height)
                }
                val collapsedW = if (quickReactionPlaceable.width > 0) quickReactionPlaceable.width else sizeCache.collapsedReactionSize.width
                val collapsedH = if (quickReactionPlaceable.height > 0) quickReactionPlaceable.height else sizeCache.collapsedReactionSize.height

                val menuMaxH = (
                    constraints.maxHeight -
                        marginPx * 2 -
                        if (collapsedH > 0) collapsedH + gapPx else 0
                    ).coerceAtLeast(1)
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

                    val placement = computeAndroidMessageMenuPlacement(
                        overlayWidth = constraints.maxWidth,
                        overlayHeight = constraints.maxHeight,
                        pressX = pressX,
                        pressY = pressY,
                        reactionW = collapsedW,
                        reactionH = collapsedH,
                        menuW = menuW,
                        menuH = menuH,
                        sidePadPx = sidePadPx,
                        marginPx = marginPx,
                        gapPx = gapPx,
                    )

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
                        panelY = placement.reactionY,
                        panelH = collapsedH,
                        radiusPx = spawnRadiusPx,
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
                        panelY = placement.menuY,
                        panelH = menuH,
                        radiusPx = spawnRadiusPx,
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
