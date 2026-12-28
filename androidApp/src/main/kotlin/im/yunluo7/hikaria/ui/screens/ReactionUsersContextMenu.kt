// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.MessageReactionUser
import im.yunluo7.hikaria.model.MessageReactionUsersResult
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletExpandDirection
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.ComposerGlassSurface
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.AnimatedEmojiLottie
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class ReactionUsersMenuAnchor(
    val roomId: Long,
    val messageId: String,
    val reaction: MessageReaction,
    val pillBoundsInRoot: Rect,
    val pressPositionInRoot: Offset? = null,
)

@Composable
internal fun ReactionUsersContextMenu(
    anchor: ReactionUsersMenuAnchor?,
    liveMessage: Message?,
    selfUin: Long,
    selfNick: String,
    groupMembersById: Map<Long, GroupMember> = emptyMap(),
    onLoadUsers: suspend (Long, String, MessageReaction) -> MessageReactionUsersResult,
    onSelectUser: (MessageReactionUser) -> Unit,
    onDismiss: () -> Unit,
    backdrop: LayerBackdrop? = null,
) {
    val sessionCache = remember {
        object {
            var displayed: ReactionUsersMenuAnchor? = null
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
            prev.pillBoundsInRoot != anchor.pillBoundsInRoot ||
            prev.pressPositionInRoot != anchor.pressPositionInRoot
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

    BackHandler(enabled = anchor != null) {
        onDismiss()
    }

    val menuDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null,
        resetKey = sessionKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 18f,
        initialOpen = false,
    )
    // Read granular boolean isVisible (NOT menuDropletState.frame) to avoid 120Hz full-tree recomposition.
    val isVisible = menuDropletState.isVisible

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

    SideEffect {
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

    val resolvedPressInRoot = remember(currentAnchor) {
        resolvePressPositionInRoot(currentAnchor.pressPositionInRoot, currentAnchor.pillBoundsInRoot)
    }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeDrawingInsets = WindowInsets.safeDrawing
    val fallbackOriginLeft = safeDrawingInsets.getLeft(density, layoutDirection).toFloat()
    val fallbackOriginTop = safeDrawingInsets.getTop(density).toFloat()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val a = (0.14f * menuDropletState.frame.p.coerceIn(0f, 1f)).coerceIn(0f, 0.14f)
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
            val overlayMaxWidthPx = with(density) { maxWidth.roundToPx() }
            val overlayMaxHeightPx = with(density) { maxHeight.roundToPx() }
            val marginPx = with(density) { 8.dp.roundToPx() }
            val sidePadPx = with(density) { 12.dp.roundToPx() }
            val gapPx = with(density) { 8.dp.roundToPx() }
            val spawnRadiusPx = with(density) { 18.dp.toPx() }
            val maxSpawnOffsetPx = with(density) { 24.dp.toPx() }
            val estMenuWPx = with(density) { 240.dp.roundToPx() }
            val estMenuHPx = with(density) {
                (display.users.size.coerceAtLeast(1) * 44 + 62).coerceIn(112, 360).dp.roundToPx()
            }
            val estHasOverlayBounds = overlayBoundsInRoot.width > 0f && overlayBoundsInRoot.height > 0f
            val estOriginLeft = if (estHasOverlayBounds) overlayBoundsInRoot.left else fallbackOriginLeft
            val estOriginTop = if (estHasOverlayBounds) overlayBoundsInRoot.top else fallbackOriginTop
            val initialPlacement = remember(sessionKey) {
                val px = (resolvedPressInRoot.x - estOriginLeft).roundToInt()
                val py = (resolvedPressInRoot.y - estOriginTop).roundToInt()
                computeAndroidMessageMenuPlacement(
                    overlayWidth = overlayMaxWidthPx,
                    overlayHeight = overlayMaxHeightPx,
                    pressX = px,
                    pressY = py,
                    reactionW = 0,
                    reactionH = 0,
                    menuW = estMenuWPx,
                    menuH = estMenuHPx,
                    sidePadPx = sidePadPx,
                    marginPx = marginPx,
                    gapPx = gapPx,
                )
            }
            var menuAbove by remember(sessionKey) { mutableStateOf(initialPlacement.menuAbove) }
            var menuPivotX by remember(sessionKey) { mutableFloatStateOf(initialPlacement.menuPivotX) }
            var menuSpawnAnchorInRoot by remember(sessionKey) {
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
            val menuShape = RoundedCornerShape(16.dp)

            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    val menuScrollState = rememberScrollState()
                    Box {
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
                                modifier = Modifier.width(240.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            indication = null,
                                            interactionSource = remember { MutableInteractionSource() },
                                            onClick = {},
                                        )
                                        .padding(vertical = 4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        AndroidReactionHeaderIcon(reaction = liveReaction)
                                        Text(
                                            text = headerTitle,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (isLoading) {
                                            Text(
                                                text = "加载中…",
                                                fontSize = 11.sp,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    ReactionUsersMenuDivider()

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
                                                    fontSize = 13.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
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
                                                    fontSize = 13.sp,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = "请更新 Bifröst 服务端",
                                                    fontSize = 11.5.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                )
                                            }
                                        }

                                        !isLoading && display.users.isEmpty() && errorText != null -> {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Text(
                                                    text = "获取回应成员失败",
                                                    fontSize = 13.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(44.dp)
                                                        .clickable { retryTick += 1 }
                                                        .padding(horizontal = 14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(
                                                        imageVector = MiuixIcons.Refresh,
                                                        contentDescription = "重试",
                                                        tint = MiuixTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Text(
                                                        text = "重试",
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MiuixTheme.colorScheme.primary,
                                                    )
                                                }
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
                                                    fontSize = 13.sp,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = "历史或离线期间的回应可能无法获取",
                                                    fontSize = 11.5.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                )
                                            }
                                        }

                                        else -> {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(max = 300.dp)
                                                    .verticalScrollbar(menuScrollState, compact = true)
                                                    .verticalScroll(menuScrollState),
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
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(44.dp)
                                                            .clickable {
                                                                if (anchor != null) {
                                                                    onSelectUser(user)
                                                                }
                                                            }
                                                            .padding(horizontal = 14.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        ChatAvatar(
                                                            id = user.userId,
                                                            name = user.displayName,
                                                            isGroup = false,
                                                            size = 26.dp,
                                                        )
                                                        Spacer(modifier = Modifier.width(10.dp))
                                                        Text(
                                                            text = user.displayName,
                                                            fontSize = 14.5.sp,
                                                            color = MiuixTheme.colorScheme.onSurface,
                                                            fontWeight = FontWeight.Normal,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        if (roleLabel != null) {
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(4.dp))
                                                                    .background(
                                                                        if (user.isSelf) {
                                                                            MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                                        } else {
                                                                            MiuixTheme.colorScheme.surfaceContainerHigh
                                                                        },
                                                                    )
                                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                                            ) {
                                                                Text(
                                                                    text = roleLabel,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Medium,
                                                                    color = if (user.isSelf) {
                                                                        MiuixTheme.colorScheme.primary
                                                                    } else {
                                                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                                                    },
                                                                    maxLines = 1,
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            if (!isLoading && display.missingCount > 0) {
                                                ReactionUsersMenuDivider()
                                                Text(
                                                    text = if (display.unsupportedByServer) {
                                                        "另有 ${display.missingCount} 位成员（更新 Bifröst 后可查看）"
                                                    } else {
                                                        "另有 ${display.missingCount} 位成员（历史/离线回应未记录）"
                                                    },
                                                    fontSize = 11.5.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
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
                val menuW = menuPlaceable.width
                val menuH = menuPlaceable.height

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
                        reactionW = 0,
                        reactionH = 0,
                        menuW = menuW,
                        menuH = menuH,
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

                    if (menuPlaceable.width > 0 && menuPlaceable.height > 0) {
                        menuPlaceable.placeRelative(placement.menuX, placement.menuY)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReactionUsersMenuDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f)),
    )
}

@Composable
private fun AndroidReactionHeaderIcon(reaction: MessageReaction) {
    val context = LocalContext.current
    val facePx = with(LocalDensity.current) { 18.dp.roundToPx().coerceAtLeast(1) }
    val faceUri = QqFaceCatalog.reactionAssetUri(reaction.id, reaction.type)
    val animatedCodepoint = if (faceUri == null && LocalAnimatedEmojiEnabled.current) {
        AnimatedEmojiCatalog.resolveReactionCodepoint(reaction.id, reaction.type, reaction.emoji)
    } else {
        null
    }
    when {
        faceUri != null -> {
            val faceRequest = remember(context, faceUri, facePx) {
                ImageRequest.Builder(context)
                    .data(faceUri)
                    .size(facePx, facePx)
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
                modifier = Modifier.size(18.dp),
            )
        }

        animatedCodepoint != null -> {
            AnimatedEmojiLottie(
                codepoint = animatedCodepoint,
                fallbackEmoji = reaction.emoji,
                fallbackFontSizeSp = 15f,
                maxIterations = 1,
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
