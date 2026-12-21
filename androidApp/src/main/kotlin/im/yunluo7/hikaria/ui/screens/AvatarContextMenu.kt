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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletExpandDirection
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.components.ComposerGlassSurface
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Filter
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.MicSlash
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.RemoveContact
import top.yukonga.miuix.kmp.icon.extended.Reply
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.Unlock
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class AvatarMenuAnchor(
    val userId: Long,
    val displayName: String,
    val isSelf: Boolean,
    val roleHint: String? = null,
    val titleHint: String? = null,
    val avatarBoundsInRoot: Rect,
    val pressPositionInRoot: Offset? = null,
)

internal enum class AndroidAvatarMenuAction {
    MENTION,
    VIEW_PROFILE,
    PRIVATE_CHAT,
    POKE,
    FILTER_BY_SENDER,
    COPY_UIN,
    MANAGE_MEMBER,
    MUTE_SUBMENU,
    UNMUTE,
    KICK,
}

internal fun resolveAndroidAvatarMenuActions(
    isGroup: Boolean,
    isSelf: Boolean,
    isAnonymous: Boolean,
    multiSelectMode: Boolean,
    avatarId: Long,
    selfUin: Long,
    selfRole: GroupRoleRank,
    targetRole: GroupRoleRank,
    isTargetMuted: Boolean,
): List<AndroidAvatarMenuAction> {
    if (multiSelectMode || isAnonymous || avatarId <= 0L) return emptyList()
    val effectiveIsSelf = isSelf || (selfUin > 0L && avatarId == selfUin)
    return buildList {
        if (isGroup && !effectiveIsSelf) {
            add(AndroidAvatarMenuAction.MENTION)
        }
        add(AndroidAvatarMenuAction.VIEW_PROFILE)
        if (isGroup && !effectiveIsSelf) {
            add(AndroidAvatarMenuAction.PRIVATE_CHAT)
        }
        add(AndroidAvatarMenuAction.POKE)
        if (isGroup) {
            add(AndroidAvatarMenuAction.FILTER_BY_SENDER)
        }
        add(AndroidAvatarMenuAction.COPY_UIN)
        if (isGroup) {
            if (GroupManagementPolicy.canManageAnyMemberAction(selfRole, selfUin, avatarId, targetRole)) {
                add(AndroidAvatarMenuAction.MANAGE_MEMBER)
            }
            if (GroupManagementPolicy.canMuteMember(selfRole, selfUin, avatarId, targetRole)) {
                add(AndroidAvatarMenuAction.MUTE_SUBMENU)
                if (isTargetMuted) {
                    add(AndroidAvatarMenuAction.UNMUTE)
                }
            }
            if (GroupManagementPolicy.canKickMember(selfRole, selfUin, avatarId, targetRole)) {
                add(AndroidAvatarMenuAction.KICK)
            }
        }
    }
}

@Composable
internal fun AvatarContextMenu(
    anchor: AvatarMenuAnchor?,
    isGroup: Boolean,
    selfUin: Long,
    selfRole: GroupRoleRank = GroupRoleRank.MEMBER,
    groupMembersById: Map<Long, GroupMember> = emptyMap(),
    onDismiss: () -> Unit,
    onMention: (Long, String) -> Unit,
    onViewProfile: (AvatarMenuAnchor, GroupMember?) -> Unit,
    onStartPrivateChat: (Long, String) -> Unit,
    onPoke: (Long) -> Unit,
    onFilterBySender: (Long, String) -> Unit,
    onCopyUin: (Long) -> Unit,
    onManageMember: (GroupMember) -> Unit,
    onMuteDuration: (GroupMember, Int) -> Unit,
    onCustomMute: (GroupMember) -> Unit,
    onUnmute: (GroupMember) -> Unit,
    backdrop: LayerBackdrop? = null,
) {
    val sessionCache = remember {
        object {
            var displayed: AvatarMenuAnchor? = null
            var sessionSeq: Int = 0
            var wasOpen: Boolean = false
        }
    }
    if (anchor != null) {
        val prev = sessionCache.displayed
        val isNewSession = !sessionCache.wasOpen ||
            prev == null ||
            prev.userId != anchor.userId ||
            prev.isSelf != anchor.isSelf ||
            prev.avatarBoundsInRoot != anchor.avatarBoundsInRoot ||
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
    var inMuteSubmenu by remember(sessionKey) { mutableStateOf(false) }

    BackHandler(enabled = anchor != null) {
        if (inMuteSubmenu) {
            inMuteSubmenu = false
        } else {
            onDismiss()
        }
    }

    val menuDropletState = rememberDropletAdhesionState(
        targetOpen = anchor != null,
        resetKey = sessionKey,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 18f,
        initialOpen = false,
    )
    // Read granular boolean isVisible (NOT menuDropletState.frame) to avoid 120Hz full-tree recomposition!
    val isVisible = menuDropletState.isVisible

    SideEffect {
        if (anchor == null && !isVisible && sessionCache.displayed != null) {
            inMuteSubmenu = false
            sessionCache.displayed = null
        }
    }

    if (currentAnchor == null || !isVisible) return
    val liveMember = groupMembersById[currentAnchor.userId]
    val targetMember = remember(currentAnchor, liveMember) {
        liveMember ?: GroupMember(
            userId = currentAnchor.userId,
            nickname = currentAnchor.displayName.trim().ifBlank { currentAnchor.userId.toString() },
            role = currentAnchor.roleHint ?: "member",
            title = currentAnchor.titleHint,
        )
    }
    val targetRole = remember(liveMember?.role, currentAnchor.roleHint) {
        GroupRoleRank.from(liveMember?.role ?: currentAnchor.roleHint)
    }
    val isTargetMuted = liveMember?.isMuted() == true
    val actions = remember(
        isGroup,
        currentAnchor.isSelf,
        currentAnchor.userId,
        selfUin,
        selfRole,
        targetRole,
        isTargetMuted,
    ) {
        resolveAndroidAvatarMenuActions(
            isGroup = isGroup,
            isSelf = currentAnchor.isSelf,
            isAnonymous = false,
            multiSelectMode = false,
            avatarId = currentAnchor.userId,
            selfUin = selfUin,
            selfRole = selfRole,
            targetRole = targetRole,
            isTargetMuted = isTargetMuted,
        )
    }
    if (actions.isEmpty()) return

    val resolvedPressInRoot = remember(currentAnchor) {
        resolvePressPositionInRoot(currentAnchor.pressPositionInRoot, currentAnchor.avatarBoundsInRoot)
    }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeDrawingInsets = WindowInsets.safeDrawing
    val fallbackOriginLeft = safeDrawingInsets.getLeft(density, layoutDirection).toFloat()
    val fallbackOriginTop = safeDrawingInsets.getTop(density).toFloat()
    val chatColors = LocalChatColors.current
    val dangerColor = if (chatColors.isDark) Color(0xFFFF6B6B) else Color(0xFFE53935)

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
            val estMenuWPx = with(density) { 224.dp.roundToPx() }
            val estMenuHPx = with(density) { (actions.size * 44 + 62).coerceIn(140, 460).dp.roundToPx() }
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
                                modifier = Modifier.width(224.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            indication = null,
                                            interactionSource = remember { MutableInteractionSource() },
                                            onClick = {},
                                        )
                                        .verticalScrollbar(menuScrollState, compact = true)
                                        .verticalScroll(menuScrollState)
                                        .padding(vertical = 4.dp),
                                ) {
                        if (!inMuteSubmenu) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = targetMember.displayName,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "QQ ${currentAnchor.userId}",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            AvatarMenuDivider()

                            var drewManageDivider = false
                            actions.forEach { action ->
                                val isManageAction = action == AndroidAvatarMenuAction.MANAGE_MEMBER ||
                                    action == AndroidAvatarMenuAction.MUTE_SUBMENU ||
                                    action == AndroidAvatarMenuAction.UNMUTE ||
                                    action == AndroidAvatarMenuAction.KICK
                                if (isManageAction && !drewManageDivider) {
                                    AvatarMenuDivider()
                                    drewManageDivider = true
                                }
                                when (action) {
                                    AndroidAvatarMenuAction.MENTION -> AvatarMenuRow(
                                        icon = MiuixIcons.Reply,
                                        label = "@TA",
                                        onClick = {
                                            if (anchor != null) {
                                                onMention(currentAnchor.userId, targetMember.displayName)
                                            }
                                        },
                                    )
                                    AndroidAvatarMenuAction.VIEW_PROFILE -> AvatarMenuRow(
                                        icon = MiuixIcons.ContactsCircle,
                                        label = "查看资料",
                                        onClick = {
                                            if (anchor != null) {
                                                onViewProfile(currentAnchor, liveMember)
                                            }
                                        },
                                    )
                                    AndroidAvatarMenuAction.PRIVATE_CHAT -> AvatarMenuRow(
                                        icon = MiuixIcons.Messages,
                                        label = "发起私聊",
                                        onClick = {
                                            if (anchor != null) {
                                                onStartPrivateChat(currentAnchor.userId, targetMember.displayName)
                                            }
                                        },
                                    )
                                    AndroidAvatarMenuAction.POKE -> AvatarMenuRow(
                                        icon = MiuixIcons.Favorites,
                                        label = "拍一拍",
                                        onClick = {
                                            if (anchor != null) {
                                                onPoke(currentAnchor.userId)
                                            }
                                        },
                                    )
                                    AndroidAvatarMenuAction.FILTER_BY_SENDER -> AvatarMenuRow(
                                        icon = MiuixIcons.Filter,
                                        label = if (currentAnchor.isSelf) "只看我的发言" else "只看TA的发言",
                                        onClick = {
                                            if (anchor != null) {
                                                onFilterBySender(currentAnchor.userId, targetMember.displayName)
                                            }
                                        },
                                    )
                                    AndroidAvatarMenuAction.COPY_UIN -> AvatarMenuRow(
                                        icon = MiuixIcons.Copy,
                                        label = "复制 QQ 号",
                                        onClick = {
                                            if (anchor != null) {
                                                onCopyUin(currentAnchor.userId)
                                            }
                                        },
                                    )
                                    AndroidAvatarMenuAction.MANAGE_MEMBER -> AvatarMenuRow(
                                        icon = MiuixIcons.Tune,
                                        label = when {
                                            !currentAnchor.isSelf -> "管理群成员…"
                                            selfRole == GroupRoleRank.OWNER -> "修改我的群名片/头衔"
                                            else -> "修改我的群名片"
                                        },
                                        onClick = {
                                            if (anchor != null) {
                                                onManageMember(targetMember)
                                            }
                                        },
                                    )
                                    AndroidAvatarMenuAction.MUTE_SUBMENU -> AvatarMenuRow(
                                        icon = MiuixIcons.MicSlash,
                                        label = "禁言…",
                                        trailingIcon = MiuixIcons.ChevronForward,
                                        onClick = {
                                            if (anchor != null) {
                                                inMuteSubmenu = true
                                            }
                                        },
                                    )
                                    AndroidAvatarMenuAction.UNMUTE -> AvatarMenuRow(
                                        icon = MiuixIcons.Unlock,
                                        label = "解除禁言",
                                        onClick = {
                                            if (anchor != null) {
                                                onUnmute(targetMember)
                                            }
                                        },
                                    )
                                    AndroidAvatarMenuAction.KICK -> AvatarMenuRow(
                                        icon = MiuixIcons.RemoveContact,
                                        label = "移出群聊…",
                                        tint = dangerColor,
                                        onClick = {
                                            if (anchor != null) {
                                                onManageMember(targetMember)
                                            }
                                        },
                                    )
                                }
                            }
                        } else {
                            AvatarMenuRow(
                                icon = MiuixIcons.ChevronBackward,
                                label = "禁言",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                onClick = { inMuteSubmenu = false },
                            )
                            AvatarMenuDivider()
                            GroupManagementPolicy.MUTE_PRESETS.forEach { preset ->
                                AvatarMenuRow(
                                    icon = MiuixIcons.Recent,
                                    label = preset.label,
                                    onClick = {
                                        if (anchor != null) {
                                            onMuteDuration(targetMember, preset.durationSec)
                                        }
                                    },
                                )
                            }
                            AvatarMenuDivider()
                            AvatarMenuRow(
                                icon = MiuixIcons.Edit,
                                label = "自定义禁言时长…",
                                onClick = {
                                    if (anchor != null) {
                                        onCustomMute(targetMember)
                                    }
                                },
                            )
                            AvatarMenuDivider()
                            AvatarMenuRow(
                                icon = MiuixIcons.Unlock,
                                label = "解除禁言",
                                onClick = {
                                    if (anchor != null) {
                                        onUnmute(targetMember)
                                    }
                                },
                            )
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
private fun AvatarMenuDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f)),
    )
}

@Composable
private fun AvatarMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color = MiuixTheme.colorScheme.onSurface,
    trailingIcon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 14.5.sp,
            color = tint,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
