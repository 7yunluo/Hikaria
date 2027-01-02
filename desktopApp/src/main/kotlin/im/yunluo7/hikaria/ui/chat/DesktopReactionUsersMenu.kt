// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.MessageReactionUsersResult
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletExpandDirection
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DESKTOP_CONTEXT_MENU_SHAPE
import im.yunluo7.hikaria.ui.components.DesktopContextMenuCustomRow
import im.yunluo7.hikaria.ui.components.DesktopContextMenuDivider
import im.yunluo7.hikaria.ui.components.DesktopContextMenuRow
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.WithCachedRegionBackdrop
import im.yunluo7.hikaria.ui.media.BundledQqFace
import im.yunluo7.hikaria.ui.media.DesktopAnimatedEmojiView
import im.yunluo7.hikaria.ui.menu.buildClampedPointerAnchorRectInRoot
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import kotlin.math.abs
import kotlin.math.roundToInt

data class DesktopReactionUsersAnchor(
    val roomId: Long,
    val messageId: String,
    val reaction: MessageReaction,
    val pillBoundsInRoot: Rect,
    val pointerInRoot: Offset,
)

internal fun computeDesktopReactionUsersMenuPlacement(
    overlayWidth: Int,
    overlayHeight: Int,
    pointerX: Int,
    pointerY: Int,
    menuW: Int,
    menuH: Int,
    sidePadPx: Int,
    marginPx: Int,
    gapPx: Int,
): DesktopMenuPlacement = computeDesktopMenuPlacement(
    overlayWidth = overlayWidth,
    overlayHeight = overlayHeight,
    bubbleLeft = pointerX,
    bubbleTop = pointerY,
    bubbleRight = pointerX,
    bubbleBottom = pointerY,
    cursorX = pointerX,
    cursorY = pointerY,
    reactionW = 0,
    reactionH = 0,
    menuW = menuW,
    menuH = menuH,
    isSelf = false,
    sidePadPx = sidePadPx,
    marginPx = marginPx,
    gapPx = gapPx,
    avoidBubble = false,
    enableFocusShift = false,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DesktopReactionUsersMenu(
    anchor: DesktopReactionUsersAnchor?,
    liveMessage: Message?,
    selfUin: Long,
    selfNick: String,
    groupMembersById: Map<Long, GroupMember>,
    hitBounds: DesktopMessageMenuHitBounds? = null,
    onLoadUsers: suspend (Long, String, MessageReaction) -> MessageReactionUsersResult,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val sessionCache = remember {
        object {
            var displayed: DesktopReactionUsersAnchor? = null
            var sessionSeq: Int = 0
            var wasOpen: Boolean = false
        }
    }
    if (anchor != null) {
        val prev = sessionCache.displayed
        val isNewSession = !sessionCache.wasOpen ||
            prev == null ||
            prev.roomId != anchor.roomId ||
            prev.messageId != anchor.messageId ||
            prev.reaction.type != anchor.reaction.type ||
            prev.reaction.id != anchor.reaction.id ||
            prev.pointerInRoot != anchor.pointerInRoot
        sessionCache.displayed = anchor
        if (isNewSession) {
            sessionCache.sessionSeq += 1
        }
        sessionCache.wasOpen = true
    } else {
        sessionCache.wasOpen = false
    }

    val currentAnchor = anchor ?: sessionCache.displayed
    val sessionKey = sessionCache.sessionSeq
    val dropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null,
        resetKey = sessionKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 14f,
        initialOpen = false,
    )
    // Read granular boolean isVisible (NOT dropletState.frame) to avoid 60-120Hz recomposition.
    val isVisible = dropletState.isVisible

    var retryTick by remember(sessionKey) { mutableIntStateOf(0) }
    var isLoading by remember(sessionKey) { mutableStateOf(false) }
    var remoteResult by remember(sessionKey) { mutableStateOf<MessageReactionUsersResult?>(null) }

    LaunchedEffect(anchor != null, sessionKey, retryTick) {
        val active = anchor ?: return@LaunchedEffect
        isLoading = true
        val fetched = onLoadUsers(active.roomId, active.messageId, active.reaction)
        remoteResult = fetched
        isLoading = false
    }

    DisposableEffect(hitBounds) {
        onDispose {
            hitBounds?.reactionUsersRect = null
        }
    }

    SideEffect {
        if (anchor == null) {
            hitBounds?.reactionUsersRect = null
        }
        if (anchor == null && !isVisible && sessionCache.displayed != null) {
            sessionCache.displayed = null
        }
    }

    if (currentAnchor == null || !isVisible) return

    val liveReaction = liveMessage?.reactions?.firstOrNull {
        it.type == currentAnchor.reaction.type && it.id == currentAnchor.reaction.id
    } ?: currentAnchor.reaction
    val display = remember(liveReaction, remoteResult, groupMembersById, selfUin, selfNick) {
        BridgeJsonMapper.resolveReactionUsersDisplay(
            reaction = liveReaction,
            remoteResult = remoteResult,
            groupMembersById = groupMembersById,
            selfUin = selfUin,
            selfNick = selfNick,
        )
    }
    val headerTitle = remember(liveReaction, display.totalCount) {
        BridgeJsonMapper.formatReactionMenuTitle(liveReaction, display.totalCount)
    }

    val liuli = LocalLiuliPalette.current
    val density = LocalDensity.current
    var overlayBoundsInRoot by remember { mutableStateOf(Rect.Zero) }
    var menuAbove by remember(sessionKey) { mutableStateOf(false) }
    var menuPivotX by remember(sessionKey) { mutableFloatStateOf(0.5f) }
    var spawnAnchorInRoot by remember(sessionKey) { mutableStateOf<Rect?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (hitBounds == null && anchor != null) {
                    Modifier.onPointerEvent(PointerEventType.Press) { ev ->
                        if (shouldDismissMenuOnBackdropPress(true, ev.changes.any { !it.isConsumed })) {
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
                    onDismiss()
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
                        val next = coords.boundsInRoot()
                        if (overlayBoundsInRoot != next) {
                            overlayBoundsInRoot = next
                        }
                    }
                },
        ) {
            val marginPx = with(density) { 8.dp.roundToPx() }
            val sidePadPx = with(density) { 10.dp.roundToPx() }
            val gapPx = with(density) { 8.dp.roundToPx() }
            val spawnRadiusPx = with(density) { 14.dp.toPx() }
            val maxSpawnOffsetPx = with(density) { 30.dp.toPx() }
            val menuCoordsRef = remember(sessionKey) { arrayOf<LayoutCoordinates?>(null) }
            val menuCoordsProvider = remember(menuCoordsRef) { { menuCoordsRef[0] } }

            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    WithCachedRegionBackdrop(
                        resetKey = sessionKey,
                        anchorRegionCoordsProvider = menuCoordsProvider,
                    ) {
                        DropletAdhesionPanelHost(
                            state = dropletState,
                            direction = if (menuAbove) DropletExpandDirection.UP else DropletExpandDirection.DOWN,
                            anchorPivotX = menuPivotX,
                            panelCornerRadius = 14.dp,
                            anchorBelowGap = 0.dp,
                            shadowBleed = 20.dp,
                            anchorBoundsInRoot = spawnAnchorInRoot,
                            includeButtonCap = false,
                            enableBridge = false,
                        ) {
                            GlassPanel(
                                role = GlassPanelRole.POPOVER,
                                elevated = true,
                                shape = DESKTOP_CONTEXT_MENU_SHAPE,
                                modifier = Modifier
                                    .width(236.dp)
                                    .onPlaced { coords ->
                                        if (coords.isAttached) {
                                            menuCoordsRef[0] = coords
                                        }
                                    }
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) {
                                            val rect = coords.boundsInRoot()
                                            if (hitBounds != null && anchor != null) {
                                                hitBounds.reactionUsersRect = rect
                                            }
                                        }
                                    },
                            ) {
                                val scrollState = rememberScrollState()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onPointerEvent(PointerEventType.Press) { ev ->
                                            ev.changes.forEach { it.consume() }
                                        }
                                        .padding(vertical = 4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        DesktopReactionIcon(reaction = liveReaction)
                                        Text(
                                            text = headerTitle,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = liuli.onGlass,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (isLoading) {
                                            Text(
                                                text = "加载中…",
                                                fontSize = 11.sp,
                                                color = liuli.onGlassSecondary,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    DesktopContextMenuDivider(liuli.hairline)

                                    val errorText = display.error
                                    when {
                                        isLoading && display.users.isEmpty() -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                Text(
                                                    text = "正在加载回应成员…",
                                                    fontSize = 12.5.sp,
                                                    color = liuli.onGlassSecondary,
                                                )
                                            }
                                        }

                                        !isLoading && display.users.isEmpty() && display.unsupportedByServer -> {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "当前 Bifröst 暂不支持查看回应成员",
                                                    fontSize = 12.5.sp,
                                                    color = liuli.onGlass,
                                                )
                                                Text(
                                                    text = "请更新 Bifröst 服务端",
                                                    fontSize = 11.5.sp,
                                                    color = liuli.onGlassSecondary,
                                                )
                                            }
                                        }

                                        !isLoading && display.users.isEmpty() && errorText != null -> {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Text(
                                                    text = "获取回应成员失败",
                                                    fontSize = 12.5.sp,
                                                    color = liuli.onGlassSecondary,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                                )
                                                DesktopContextMenuRow(
                                                    icon = MiuixIcons.Refresh,
                                                    label = "重试",
                                                    textColor = liuli.brand,
                                                    hoverBg = liuli.hoverOverlay,
                                                    onClick = { retryTick += 1 },
                                                )
                                            }
                                        }

                                        !isLoading && display.users.isEmpty() -> {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "暂无回应成员记录",
                                                    fontSize = 12.5.sp,
                                                    color = liuli.onGlass,
                                                )
                                                Text(
                                                    text = "历史或离线期间的回应可能无法获取",
                                                    fontSize = 11.5.sp,
                                                    color = liuli.onGlassSecondary,
                                                )
                                            }
                                        }

                                        else -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(max = 280.dp),
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .verticalScroll(scrollState),
                                                ) {
                                                    display.users.forEach { user ->
                                                        val roleLabel = when {
                                                            user.isSelf -> "我"
                                                            else -> when (GroupRoleRank.from(user.role)) {
                                                                GroupRoleRank.OWNER -> "群主"
                                                                GroupRoleRank.ADMIN -> "管理员"
                                                                else -> null
                                                            }
                                                        }
                                                        DesktopContextMenuCustomRow(
                                                            label = user.displayName,
                                                            textColor = liuli.onGlass,
                                                            hoverBg = liuli.hoverOverlay,
                                                            onClick = {
                                                                if (anchor != null) {
                                                                    onDismiss()
                                                                    onOpenUserProfile(
                                                                        UserProfileTarget(
                                                                            userId = user.userId,
                                                                            nameHint = user.displayName,
                                                                            sourceGroupId = currentAnchor.roomId.takeIf { it < 0L },
                                                                            roleHint = user.role,
                                                                            titleHint = user.title,
                                                                        ),
                                                                    )
                                                                }
                                                            },
                                                            iconContent = {
                                                                ChatAvatar(
                                                                    id = user.userId,
                                                                    name = user.displayName,
                                                                    isGroup = false,
                                                                    size = 22.dp,
                                                                )
                                                            },
                                                            trailingContent = roleLabel?.let { tag ->
                                                                {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(4.dp))
                                                                            .background(
                                                                                if (user.isSelf) {
                                                                                    liuli.brand.copy(alpha = 0.14f)
                                                                                } else {
                                                                                    liuli.hoverOverlay
                                                                                },
                                                                            )
                                                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                                                    ) {
                                                                        Text(
                                                                            text = tag,
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.Medium,
                                                                            color = if (user.isSelf) {
                                                                                liuli.brand
                                                                            } else {
                                                                                liuli.onGlassSecondary
                                                                            },
                                                                            maxLines = 1,
                                                                        )
                                                                    }
                                                                }
                                                            },
                                                        )
                                                    }
                                                }
                                                DesktopVerticalScrollbarOverlay(
                                                    scrollState = scrollState,
                                                    compact = true,
                                                )
                                            }

                                            if (!isLoading && display.missingCount > 0) {
                                                DesktopContextMenuDivider(liuli.hairline)
                                                Text(
                                                    text = if (display.unsupportedByServer) {
                                                        "另有 ${display.missingCount} 位成员（更新 Bifröst 后可查看）"
                                                    } else {
                                                        "另有 ${display.missingCount} 位成员（历史/离线回应未记录）"
                                                    },
                                                    fontSize = 11.sp,
                                                    color = liuli.onGlassSecondary,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
                val maxMenuH = (constraints.maxHeight - marginPx * 2).coerceAtLeast(1)
                val loose = Constraints(
                    minWidth = 0,
                    maxWidth = (constraints.maxWidth - sidePadPx * 2).coerceAtLeast(1),
                    minHeight = 0,
                    maxHeight = maxMenuH,
                )
                val menuPlaceable = measurables[0].measure(loose)
                val originLeft = if (overlayBoundsInRoot.width > 0f) overlayBoundsInRoot.left else 0f
                val originTop = if (overlayBoundsInRoot.height > 0f) overlayBoundsInRoot.top else 0f
                val pointerX = (currentAnchor.pointerInRoot.x - originLeft).roundToInt()
                val pointerY = (currentAnchor.pointerInRoot.y - originTop).roundToInt()
                val placement = computeDesktopReactionUsersMenuPlacement(
                    overlayWidth = constraints.maxWidth,
                    overlayHeight = constraints.maxHeight,
                    pointerX = pointerX,
                    pointerY = pointerY,
                    menuW = menuPlaceable.width,
                    menuH = menuPlaceable.height,
                    sidePadPx = sidePadPx,
                    marginPx = marginPx,
                    gapPx = gapPx,
                )
                if (menuAbove != placement.menuAbove) {
                    menuAbove = placement.menuAbove
                }
                if (abs(menuPivotX - placement.menuPivotX) > 0.02f) {
                    menuPivotX = placement.menuPivotX
                }
                val nextAnchor = buildClampedPointerAnchorRectInRoot(
                    originLeft = originLeft,
                    originTop = originTop,
                    pointerX = pointerX,
                    pointerY = pointerY,
                    panelX = placement.menuX,
                    panelY = placement.menuY,
                    panelW = menuPlaceable.width,
                    panelH = menuPlaceable.height,
                    radiusPx = spawnRadiusPx,
                    maxHorizontalOffsetPx = maxSpawnOffsetPx,
                    maxVerticalOffsetPx = maxSpawnOffsetPx,
                )
                val prevAnchor = spawnAnchorInRoot
                if (prevAnchor == null ||
                    abs(prevAnchor.left - nextAnchor.left) > 1f ||
                    abs(prevAnchor.top - nextAnchor.top) > 1f ||
                    abs(prevAnchor.right - nextAnchor.right) > 1f ||
                    abs(prevAnchor.bottom - nextAnchor.bottom) > 1f
                ) {
                    spawnAnchorInRoot = nextAnchor
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    if (menuPlaceable.width > 0 && menuPlaceable.height > 0) {
                        menuPlaceable.placeRelative(placement.menuX, placement.menuY)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopReactionIcon(reaction: MessageReaction) {
    val faceId = if (reaction.type == 1) reaction.id.trim().toIntOrNull() else null
    val animatedCodepoint = if (faceId == null && LocalAnimatedEmojiEnabled.current) {
        AnimatedEmojiCatalog.resolveReactionCodepoint(reaction.id, reaction.type, reaction.emoji)
    } else {
        null
    }
    when {
        faceId != null && faceId in QqFaceCatalog.availableAssetIds -> {
            BundledQqFace(
                faceId = faceId,
                contentDescription = QqFaceCatalog.reactionContentDescription(
                    reaction.id,
                    reaction.type,
                    reaction.emoji,
                ),
                animated = true,
                targetSizeDp = 18.dp,
                modifier = Modifier.size(18.dp),
            )
        }

        animatedCodepoint != null -> {
            DesktopAnimatedEmojiView(
                codepoint = animatedCodepoint,
                fallbackEmoji = reaction.emoji,
                fallbackFontSizeSp = 15f,
                modifier = Modifier.size(18.dp),
            )
        }

        else -> {
            Text(
                text = reaction.emoji,
                fontSize = 15.sp,
            )
        }
    }
}
