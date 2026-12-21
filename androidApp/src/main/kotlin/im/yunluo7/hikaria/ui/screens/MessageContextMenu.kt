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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import kotlin.math.roundToInt

private val ExpandedReactionShape = RoundedCornerShape(20.dp)
private val ReactionCapsuleShape = RoundedCornerShape(24.dp)
private val ContextMenuShape = RoundedCornerShape(16.dp)
private val CategoryChipShape = RoundedCornerShape(10.dp)

internal data class MessageMenuAnchor(
    val message: Message,
    val boundsInRoot: Rect,
)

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
    val pivotX = if (isSelf) 0.88f else 0.12f
    val menuPivotX = if (isSelf) 0.90f else 0.10f
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeDrawingInsets = WindowInsets.safeDrawing
    val fallbackOriginLeft = safeDrawingInsets.getLeft(density, layoutDirection).toFloat()
    val fallbackOriginTop = safeDrawingInsets.getTop(density).toFloat()
    val chatColors = LocalChatColors.current

    var reactionAbove by remember(anchorKey) { mutableStateOf(true) }
    var menuAbove by remember(anchorKey) { mutableStateOf(false) }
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
            val marginPx = with(density) { 8.dp.roundToPx() }
            val sidePadPx = with(density) { 12.dp.roundToPx() }
            val gapPx = with(density) { 8.dp.roundToPx() }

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
                                anchorPivotX = pivotX,
                                panelCornerRadius = 24.dp,
                                anchorBelowGap = 0.dp,
                                shadowBleed = 18.dp,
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
                                anchorPivotX = pivotX,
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
                        val menuShape = ContextMenuShape
                        val dangerColor = if (chatColors.isDark) Color(0xFFFF6B6B) else Color(0xFFE53935)
                        DropletAdhesionPanelHost(
                            state = menuDropletState,
                            direction = if (menuAbove) DropletExpandDirection.UP else DropletExpandDirection.DOWN,
                            anchorPivotX = menuPivotX,
                            panelCornerRadius = 16.dp,
                            anchorBelowGap = 0.dp,
                            shadowBleed = 20.dp,
                            includeButtonCap = false,
                            enableBridge = false,
                        ) {
                            ComposerGlassSurface(
                                shape = menuShape,
                                backdrop = backdrop,
                                modifier = Modifier.width(216.dp),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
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
                val menuPlaceable = measurables[2].measure(loose)

                if (quickReactionPlaceable.width > 0 && quickReactionPlaceable.height > 0) {
                    sizeCache.collapsedReactionSize = IntSize(quickReactionPlaceable.width, quickReactionPlaceable.height)
                }
                if (menuPlaceable.width > 0 && menuPlaceable.height > 0) {
                    sizeCache.menuSize = IntSize(menuPlaceable.width, menuPlaceable.height)
                }
                val collapsedW = if (quickReactionPlaceable.width > 0) quickReactionPlaceable.width else sizeCache.collapsedReactionSize.width
                val collapsedH = if (quickReactionPlaceable.height > 0) quickReactionPlaceable.height else sizeCache.collapsedReactionSize.height

                val reactionH = collapsedH
                val menuH = if (menuPlaceable.height > 0) menuPlaceable.height else sizeCache.menuSize.height

                val baseBounds = currentAnchor.boundsInRoot
                val hasOverlayBounds = overlayBoundsInRoot.width > 0f && overlayBoundsInRoot.height > 0f
                val originLeft = if (hasOverlayBounds) overlayBoundsInRoot.left else fallbackOriginLeft
                val originTop = if (hasOverlayBounds) overlayBoundsInRoot.top else fallbackOriginTop

                val anchorLeft = (baseBounds.left - originLeft).roundToInt()
                val anchorRight = (baseBounds.right - originLeft).roundToInt()
                val anchorTop = (baseBounds.top - originTop).roundToInt()
                val anchorBottom = (baseBounds.bottom - originTop).roundToInt()

                val safeTop = marginPx
                val safeBottom = (constraints.maxHeight - marginPx).coerceAtLeast(safeTop)

                val spaceAbove = anchorTop - gapPx - safeTop
                val spaceBelow = safeBottom - (anchorBottom + gapPx)

                val reactionY: Int
                val menuY: Int
                val isReactionAbove: Boolean
                val isMenuAbove: Boolean

                if (reactionH == 0) {
                    reactionY = safeTop
                    isReactionAbove = true
                    when {
                        spaceBelow >= menuH -> {
                            menuY = anchorBottom + gapPx
                            isMenuAbove = false
                        }
                        spaceAbove >= menuH -> {
                            menuY = anchorTop - gapPx - menuH
                            isMenuAbove = true
                        }
                        else -> {
                            menuY = (anchorBottom + gapPx).coerceIn(
                                safeTop,
                                (safeBottom - menuH).coerceAtLeast(safeTop),
                            )
                            isMenuAbove = menuY < anchorTop
                        }
                    }
                } else {
                    when {
                        // Case 1: 常规 — 上方放表情回应，下方放操作菜单，原气泡完整露出在中间
                        spaceAbove >= reactionH && spaceBelow >= menuH -> {
                            reactionY = anchorTop - gapPx - reactionH
                            menuY = anchorBottom + gapPx
                            isReactionAbove = true
                            isMenuAbove = false
                        }
                        // Case 2: 靠近底部 — 反应胶囊和菜单都放到原气泡上方
                        spaceAbove >= reactionH + gapPx + menuH -> {
                            menuY = anchorTop - gapPx - menuH
                            reactionY = menuY - gapPx - reactionH
                            isReactionAbove = true
                            isMenuAbove = true
                        }
                        // Case 3: 靠近顶部 — 反应胶囊和菜单都放到原气泡下方
                        spaceBelow >= reactionH + gapPx + menuH -> {
                            reactionY = anchorBottom + gapPx
                            menuY = reactionY + reactionH + gapPx
                            isReactionAbove = false
                            isMenuAbove = false
                        }
                        // Case 4: 兜底（超高图片等）— 上下安全区内排布，不互相遮挡
                        else -> {
                            val clampReactionY = (anchorTop - gapPx - reactionH).coerceIn(
                                safeTop,
                                (safeBottom - reactionH - gapPx - menuH).coerceAtLeast(safeTop),
                            )
                            val clampedMenuY = (clampReactionY + reactionH + gapPx).coerceIn(
                                safeTop,
                                (safeBottom - menuH).coerceAtLeast(safeTop),
                            )
                            reactionY = (clampedMenuY - gapPx - reactionH).coerceAtLeast(safeTop)
                            menuY = clampedMenuY
                            isReactionAbove = reactionY < anchorTop
                            isMenuAbove = menuY < anchorTop
                        }
                    }
                }

                if (reactionAbove != isReactionAbove) {
                    reactionAbove = isReactionAbove
                }
                if (menuAbove != isMenuAbove) {
                    menuAbove = isMenuAbove
                }

                fun xFor(w: Int): Int {
                    val maxX = (constraints.maxWidth - w - sidePadPx).coerceAtLeast(sidePadPx)
                    val desired = if (isSelf) anchorRight - w else anchorLeft
                    return desired.coerceIn(sidePadPx, maxX)
                }

                val collapsedReactionX = xFor(collapsedW)

                layout(constraints.maxWidth, constraints.maxHeight) {
                    if (quickReactionPlaceable.width > 0 && quickReactionPlaceable.height > 0) {
                        quickReactionPlaceable.placeRelative(collapsedReactionX, reactionY)
                    }
                    if (menuPlaceable.width > 0 && menuPlaceable.height > 0) {
                        menuPlaceable.placeRelative(xFor(menuPlaceable.width), menuY)
                    }
                    if (expandedReactionPlaceable.width > 0 && expandedReactionPlaceable.height > 0) {
                        val expandedBounds = computeAndroidExpandedReactionBounds(
                            overlayWidth = constraints.maxWidth,
                            overlayHeight = constraints.maxHeight,
                            anchorReactionX = collapsedReactionX,
                            anchorReactionY = reactionY,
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
