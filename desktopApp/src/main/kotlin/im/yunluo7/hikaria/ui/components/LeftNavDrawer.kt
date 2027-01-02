// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.platform.desktopUpdateController
import im.yunluo7.hikaria.ui.dialogs.buildAccountContextMenuItems
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.SinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.theme.LeftNavMode
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.AddFolder
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Settings

private val LeftNavIslandShape = RoundedCornerShape(14.dp)
private val LeftNavHandleShape = RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)
private val LeftNavHandleBarShape = RoundedCornerShape(2.dp)
private val LeftNavItemShape = RoundedCornerShape(11.dp)
private val BuiltinLeftNavFilterKeys = setOf("全部", "未读", "群聊", "私聊")

@Composable
fun LeftNavPinnedIsland(
    store: AppStore,
    accountRegistry: AccountRegistryState = AccountRegistryState(),
    onOpenSelfProfile: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenGlobalSearch: () -> Unit,
    onOpenGroupManager: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchAccount: (String) -> Unit = {},
    onOpenAddAccount: () -> Unit = {},
    onOpenManageAccounts: () -> Unit = {},
    onFilterSelected: () -> Unit = {},
    hasAvailableUpdateProvider: () -> Boolean = {
        desktopUpdateController.hasAvailableUpdate || store.hasServerUpdateAvailable
    },
    modifier: Modifier = Modifier,
) {
    GlassPanel(
        modifier = modifier
            .width(64.dp)
            .fillMaxHeight(),
        shape = LeftNavIslandShape,
    ) {
        LeftNavColumnContent(
            store = store,
            accountRegistry = accountRegistry,
            onOpenSelfProfile = onOpenSelfProfile,
            onOpenContacts = onOpenContacts,
            onOpenGlobalSearch = onOpenGlobalSearch,
            onOpenGroupManager = onOpenGroupManager,
            onOpenSettings = onOpenSettings,
            onSwitchAccount = onSwitchAccount,
            onOpenAddAccount = onOpenAddAccount,
            onOpenManageAccounts = onOpenManageAccounts,
            onFilterSelected = onFilterSelected,
            hasAvailableUpdateProvider = hasAvailableUpdateProvider,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BoxScope.LeftNavAutoHideOverlay(
    mode: LeftNavMode,
    store: AppStore,
    accountRegistry: AccountRegistryState = AccountRegistryState(),
    onOpenSelfProfile: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenGlobalSearch: () -> Unit,
    onOpenGroupManager: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchAccount: (String) -> Unit = {},
    onOpenAddAccount: () -> Unit = {},
    onOpenManageAccounts: () -> Unit = {},
    onFilterSelected: () -> Unit = {},
    hasAvailableUpdateProvider: () -> Boolean = {
        desktopUpdateController.hasAvailableUpdate || store.hasServerUpdateAvailable
    },
) {
    if (mode != LeftNavMode.AUTO_HIDE) return

    var hoveringEdge by remember { mutableStateOf(false) }
    var hoveringDrawer by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(hoveringEdge, hoveringDrawer) {
        if (hoveringEdge || hoveringDrawer) {
            expanded = true
        } else {
            delay(180L)
            expanded = false
        }
    }

    val drawerOffsetXState = animateDpAsState(
        targetValue = if (expanded) 8.dp else (-74).dp,
        animationSpec = tween(durationMillis = 200),
    )
    val showDrawer by remember {
        derivedStateOf { expanded || drawerOffsetXState.value > (-73.5).dp }
    }
    val hasUnread by remember(store) {
        derivedStateOf { store.totalUnreadCount() > 0 }
    }
    val hasAvailableUpdate by remember(hasAvailableUpdateProvider) {
        derivedStateOf { hasAvailableUpdateProvider() }
    }
    val liuli = LocalLiuliPalette.current
    val rootSinglePassBackdrop = (LocalRootBackdrop.current as? SinglePassLayerBackdrop)
        ?: (LocalLiquidRootBackdrop.current as? SinglePassLayerBackdrop)

    // 左缘极窄感应条 + 磨砂拉手
    Box(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .zIndex(30f)
            .width(18.dp)
            .fillMaxHeight()
            .onPointerEvent(PointerEventType.Enter) { hoveringEdge = true }
            .onPointerEvent(PointerEventType.Exit) { hoveringEdge = false },
        contentAlignment = Alignment.CenterStart,
    ) {
        if (!expanded) {
            GlassPanel(
                shape = LeftNavHandleShape,
                opacityOverride = 0.78f,
                modifier = Modifier
                    .size(width = 12.dp, height = 64.dp)
                    .drawBehind {
                        rootSinglePassBackdrop?.staticRecordVersion
                    },
            ) {
                Column(
                    modifier = Modifier.fillMaxHeight().fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (hasUnread) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(liuli.brand),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 3.dp, height = 26.dp)
                            .clip(LeftNavHandleBarShape)
                            .background(liuli.onGlass.copy(alpha = 0.55f)),
                    )
                    if (hasAvailableUpdate) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(UPDATE_ALERT_BADGE_COLOR),
                        )
                    }
                }
            }
        }
    }

    // 滑出浮岛（展开时提高不透明度至 0.90f 防透字串字；完全收起时不合成离屏模糊层）
    if (showDrawer) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .zIndex(31f)
                .offset { IntOffset(drawerOffsetXState.value.roundToPx(), 0) }
                .padding(vertical = 8.dp)
                .width(68.dp)
                .fillMaxHeight()
                .onPointerEvent(PointerEventType.Enter) { hoveringDrawer = true }
                .onPointerEvent(PointerEventType.Exit) { hoveringDrawer = false },
        ) {
            GlassPanel(
                shape = LeftNavIslandShape,
                opacityOverride = 0.90f,
                elevated = true,
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .drawBehind {
                        // Observe root wallpaper static record version in draw phase only so async
                        // image wallpaper decodes refresh the auto-hide drawer glass immediately.
                        rootSinglePassBackdrop?.staticRecordVersion
                    },
            ) {
                LeftNavColumnContent(
                    store = store,
                    accountRegistry = accountRegistry,
                    onOpenSelfProfile = onOpenSelfProfile,
                    onOpenContacts = onOpenContacts,
                    onOpenGlobalSearch = onOpenGlobalSearch,
                    onOpenGroupManager = onOpenGroupManager,
                    onOpenSettings = onOpenSettings,
                    onSwitchAccount = onSwitchAccount,
                    onOpenAddAccount = onOpenAddAccount,
                    onOpenManageAccounts = onOpenManageAccounts,
                    onFilterSelected = onFilterSelected,
                    hasAvailableUpdateProvider = hasAvailableUpdateProvider,
                )
            }
        }
    }
}

@Composable
private fun LeftNavColumnContent(
    store: AppStore,
    accountRegistry: AccountRegistryState,
    onOpenSelfProfile: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenGlobalSearch: () -> Unit,
    onOpenGroupManager: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onOpenAddAccount: () -> Unit,
    onOpenManageAccounts: () -> Unit,
    onFilterSelected: () -> Unit = {},
    hasAvailableUpdateProvider: () -> Boolean = {
        desktopUpdateController.hasAvailableUpdate || store.hasServerUpdateAvailable
    },
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val self by remember(store) { derivedStateOf { store.selfAccount } }
    val activeProfile = accountRegistry.active
    val isConnected by remember(store) { derivedStateOf { store.sessionState is BridgeSessionState.Connected } }
    val totalUnread by remember(store) { derivedStateOf { store.totalUnreadCount() } }
    val selectedFilter by remember(store) { derivedStateOf { store.selectedFilter } }
    val reqCount by remember(store) { derivedStateOf { store.systemRequests.size } }
    val hasAvailableUpdate by remember(hasAvailableUpdateProvider) {
        derivedStateOf { hasAvailableUpdateProvider() }
    }
    val aiAssistantProfile by remember(store) { derivedStateOf { store.aiAssistantProfile } }
    val aiAssistantSelected by remember(store) {
        derivedStateOf {
            store.aiAssistantProfile.enabled && store.selectedRoomId == store.aiAssistantProfile.roomId
        }
    }
    val aiAssistantUnread by remember(store) { derivedStateOf { store.aiAssistantUnreadCount() } }
    val aiAssistantGenerating by remember(store) { derivedStateOf { store.aiAssistantGenerating } }
    val chatGroups = store.chatGroups

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ContextMenuArea(
            items = {
                buildAccountContextMenuItems(
                    registry = accountRegistry,
                    onSwitchAccount = onSwitchAccount,
                    onOpenAddAccount = onOpenAddAccount,
                    onOpenManageAccounts = onOpenManageAccounts,
                )
            },
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                ChatAvatar(
                    id = self?.uin?.takeIf { it > 0L } ?: activeProfile.uin,
                    name = self?.nick?.ifBlank { activeProfile.displayName } ?: activeProfile.displayName,
                    isGroup = false,
                    size = 40.dp,
                    onClick = onOpenSelfProfile,
                )
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isConnected) chatColors.onlineGreen else chatColors.offlineGray),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(1.dp)
                .background(liuli.hairline),
        )
        Spacer(modifier = Modifier.height(8.dp))

        val filterOptions = remember(chatGroups, totalUnread) {
            buildList {
                add("全部" to "全部")
                add("未读" to if (totalUnread > 0) "未读 $totalUnread" else "未读")
                add("群聊" to "群聊")
                add("私聊" to "私聊")
                chatGroups.forEach { group ->
                    if (group.name !in BuiltinLeftNavFilterKeys) {
                        add(group.name to group.name)
                    }
                }
            }
        }

        val filterScrollState = rememberScrollState()
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(filterScrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                filterOptions.forEach { (filterKey, label) ->
                    val selected = selectedFilter == filterKey
                    FilterNavPill(
                        label = label,
                        shortBadge = filterKey.take(2),
                        selected = selected,
                        badgeCount = if (filterKey == "未读") totalUnread else 0,
                        onClick = {
                            store.selectFilter(filterKey)
                            onFilterSelected()
                        },
                    )
                }

                IconNavAction(
                    icon = MiuixIcons.AddFolder,
                    label = "管理分组",
                    onClick = onOpenGroupManager,
                )
            }
            DesktopVerticalScrollbarOverlay(scrollState = filterScrollState, compact = true)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(1.dp)
                .background(liuli.hairline),
        )
        Spacer(modifier = Modifier.height(8.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (aiAssistantProfile.enabled) {
                AiAssistantNavAction(
                    label = aiAssistantProfile.name,
                    selected = aiAssistantSelected,
                    generating = aiAssistantGenerating,
                    badgeCount = aiAssistantUnread,
                    onClick = {
                        store.openAiAssistantRoom()
                        onFilterSelected()
                    },
                )
            }
            IconNavAction(
                icon = MiuixIcons.Search,
                label = "全局搜索",
                onClick = onOpenGlobalSearch,
            )
            IconNavAction(
                icon = MiuixIcons.Contacts,
                label = "联系人",
                badgeCount = reqCount,
                onClick = onOpenContacts,
            )
            IconNavAction(
                icon = MiuixIcons.Settings,
                label = "设置",
                showUpdateAlert = hasAvailableUpdate,
                onClick = onOpenSettings,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FilterNavPill(
    label: String,
    shortBadge: String,
    selected: Boolean,
    badgeCount: Int = 0,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val bg = when {
        selected -> liuli.selectedContainer
        hovered -> liuli.brand.copy(alpha = 0.12f)
        else -> Color.Transparent
    }
    val fg = if (selected) liuli.onSelectedContainer else liuli.onGlass

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(LeftNavItemShape)
            .background(bg)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = shortBadge,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
            if (badgeCount > 0) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    fontSize = 9.sp,
                    color = if (selected) liuli.onSelectedContainer else liuli.brand,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun IconNavAction(
    icon: ImageVector,
    label: String,
    badgeCount: Int = 0,
    showUpdateAlert: Boolean = false,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val alertScale by animateFloatAsState(
        targetValue = if (showUpdateAlert) 1f else 0f,
        animationSpec = tween(durationMillis = 240),
        label = "settingsUpdateAlertScale",
    )
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(LeftNavItemShape)
            .background(if (hovered) liuli.brand.copy(alpha = 0.12f) else Color.Transparent)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = if (alertScale > 0.001f) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                }
                .drawWithContent {
                    drawContent()
                    if (alertScale > 0.001f) {
                        val radiusPx = 7.5.dp.toPx()
                        val gapPx = 1.33.dp.toPx()
                        val alertCenter = Offset(
                            x = size.width / 2f + 8.5.dp.toPx(),
                            y = size.height / 2f - 8.5.dp.toPx(),
                        )
                        scale(scale = alertScale, pivot = alertCenter) {
                            drawCircle(
                                color = Color.Black,
                                radius = radiusPx + gapPx,
                                center = alertCenter,
                                blendMode = BlendMode.Clear,
                            )
                            drawUpdateAlertBubble(
                                center = alertCenter,
                                radiusPx = radiusPx,
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (showUpdateAlert) "$label（有可用更新）" else label,
                tint = if (hovered) liuli.brand else liuli.onGlassSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        if (!showUpdateAlert && badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(liuli.brand),
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AiAssistantNavAction(
    label: String,
    selected: Boolean,
    generating: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val active = selected || hovered || generating
    val glowAlpha by animateFloatAsState(
        targetValue = when {
            generating -> 0.95f
            selected -> 0.85f
            hovered -> 0.60f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 240),
        label = "aiNavGlowAlpha",
    )
    val bgAlpha by animateFloatAsState(
        targetValue = when {
            selected -> 0.18f
            hovered -> 0.13f
            generating -> 0.12f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 220),
        label = "aiNavBgAlpha",
    )
    val aiPhase by rememberContinuousAiPhase(
        active = active || glowAlpha > 0.01f,
        fast = generating,
        baseCyclesPerSec = 0.24f,
        fastCyclesPerSec = 0.50f,
    )

    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(LeftNavItemShape)
            .background(AiGlowEffect.AccentIndigo.copy(alpha = bgAlpha))
            .drawBehind {
                if (glowAlpha > 0.01f) {
                    val cornerPx = 11.dp.toPx()
                    val strokePx = 1.25.dp.toPx()
                    drawRoundRect(
                        brush = AiGlowEffect.rotatingSweepBrush(
                            phase = aiPhase,
                            center = center,
                            alpha = glowAlpha,
                        ),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = strokePx),
                    )
                }
            }
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .semantics { contentDescription = "打开 AI 助手（$label）" }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AiSparkleIcon(
            modifier = Modifier.size(20.dp),
            brush = if (active || glowAlpha > 0.01f) {
                AiGlowEffect.periodicLinearBrush(
                    phase = aiPhase,
                    width = 24f,
                    height = 24f,
                )
            } else {
                null
            },
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(liuli.brand),
            )
        }
    }
}
