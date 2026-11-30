// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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
import kotlin.math.roundToInt

internal data class AvatarMenuAnchor(
    val userId: Long,
    val displayName: String,
    val isSelf: Boolean,
    val roleHint: String? = null,
    val titleHint: String? = null,
    val avatarBoundsInRoot: Rect,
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
) {
    var displayedAnchor by remember { mutableStateOf<AvatarMenuAnchor?>(null) }
    var inMuteSubmenu by remember { mutableStateOf(false) }

    BackHandler(enabled = anchor != null) {
        if (inMuteSubmenu) {
            inMuteSubmenu = false
        } else {
            onDismiss()
        }
    }

    val scrimAlpha = remember { Animatable(0f) }
    val menuProgress = remember { Animatable(0f) }

    LaunchedEffect(anchor) {
        if (anchor != null) {
            val shouldReset = displayedAnchor == null || displayedAnchor?.userId != anchor.userId
            displayedAnchor = anchor
            inMuteSubmenu = false
            if (shouldReset) {
                scrimAlpha.snapTo(0f)
                menuProgress.snapTo(0f)
            }
            coroutineScope {
                launch { scrimAlpha.animateTo(1f, tween(150)) }
                launch {
                    menuProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 500f),
                    )
                }
            }
        } else if (displayedAnchor != null) {
            coroutineScope {
                launch { scrimAlpha.animateTo(0f, tween(120)) }
                launch { menuProgress.animateTo(0f, tween(110)) }
            }
            inMuteSubmenu = false
            displayedAnchor = null
        }
    }

    val currentAnchor = displayedAnchor ?: return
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

    val density = LocalDensity.current
    val chatColors = LocalChatColors.current
    val dangerColor = if (chatColors.isDark) Color(0xFFFF6B6B) else Color(0xFFE53935)
    val menuPivotX = if (currentAnchor.isSelf) 0.88f else 0.12f
    val dir = remember(currentAnchor.userId) {
        object {
            var menuAbove = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (0.14f * scrimAlpha.value).coerceIn(0f, 0.14f)))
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
                .statusBarsPadding()
                .navigationBarsPadding()
                .onGloballyPositioned { coords ->
                    overlayBoundsInRoot = coords.boundsInRoot()
                },
        ) {
            val marginPx = with(density) { 8.dp.roundToPx() }
            val sidePadPx = with(density) { 12.dp.roundToPx() }
            val gapPx = with(density) { 8.dp.roundToPx() }
            val menuTravelPx = with(density) { 14.dp.toPx() }
            val menuShape = RoundedCornerShape(16.dp)

            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    val menuScrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .width(224.dp)
                            .graphicsLayer {
                                val p = menuProgress.value.coerceAtLeast(0f)
                                val sign = if (dir.menuAbove) 1f else -1f
                                scaleX = 0.78f + 0.22f * p
                                scaleY = 0.58f + 0.42f * p
                                translationY = (1f - p) * menuTravelPx * sign
                                alpha = (p * 1.4f).coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(menuPivotX, if (dir.menuAbove) 1f else 0f)
                            }
                            .dropShadow(
                                shape = menuShape,
                                shadow = Shadow(radius = 16.dp, color = Color.Black, alpha = 0.24f),
                            )
                            .clip(menuShape)
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .border(0.5.dp, MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.65f), menuShape)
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

                val baseBounds = currentAnchor.avatarBoundsInRoot
                val hasOverlayBounds = overlayBoundsInRoot.width > 0f && overlayBoundsInRoot.height > 0f
                val originLeft = if (hasOverlayBounds) overlayBoundsInRoot.left else 0f
                val originTop = if (hasOverlayBounds) overlayBoundsInRoot.top else 0f

                val anchorLeft = (baseBounds.left - originLeft).roundToInt()
                val anchorTop = (baseBounds.top - originTop).roundToInt()
                val anchorRight = (baseBounds.right - originLeft).roundToInt()
                val anchorBottom = (baseBounds.bottom - originTop).roundToInt()

                val safeTop = marginPx
                val safeBottom = (constraints.maxHeight - marginPx).coerceAtLeast(safeTop)
                val spaceBelow = safeBottom - anchorBottom - gapPx
                val spaceAbove = anchorTop - safeTop - gapPx

                val menuY: Int
                val isMenuAbove: Boolean
                when {
                    spaceBelow >= menuH -> {
                        menuY = anchorBottom + gapPx
                        isMenuAbove = false
                    }
                    spaceAbove >= menuH -> {
                        menuY = anchorTop - gapPx - menuH
                        isMenuAbove = true
                    }
                    spaceBelow >= spaceAbove -> {
                        menuY = (anchorBottom + gapPx).coerceIn(safeTop, (safeBottom - menuH).coerceAtLeast(safeTop))
                        isMenuAbove = false
                    }
                    else -> {
                        menuY = (anchorTop - gapPx - menuH).coerceIn(safeTop, (safeBottom - menuH).coerceAtLeast(safeTop))
                        isMenuAbove = true
                    }
                }
                dir.menuAbove = isMenuAbove

                val maxX = (constraints.maxWidth - menuW - sidePadPx).coerceAtLeast(sidePadPx)
                val desiredX = if (currentAnchor.isSelf) anchorRight - menuW else anchorLeft
                val menuX = desiredX.coerceIn(sidePadPx, maxX)

                layout(constraints.maxWidth, constraints.maxHeight) {
                    menuPlaceable.placeRelative(menuX, menuY)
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
