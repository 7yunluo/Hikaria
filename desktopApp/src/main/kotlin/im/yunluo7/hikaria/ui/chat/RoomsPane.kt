// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import im.yunluo7.hikaria.data.AccountProfile
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.RoomListEntry
import im.yunluo7.hikaria.data.buildRoomListEntries
import im.yunluo7.hikaria.data.filterAssistantRoomsForList
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.HistorySyncProgress
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.CloudHistoryFetchMode
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.HikariaWindowDragArea
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.dialogs.buildAccountContextMenuItems
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Blocklist
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Hide
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Pin
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Unpin
import top.yukonga.miuix.kmp.icon.extended.VolumeOff
import top.yukonga.miuix.kmp.icon.extended.VolumeUp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

private val PanelEaseOutQuint = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

@Immutable
private data class DesktopRoomListClockState(
    val is24Hour: Boolean,
    val nowEpochMs: Long,
)

@Composable
private fun rememberDesktopRoomListClockState(): DesktopRoomListClockState {
    var clockState by remember {
        mutableStateOf(
            DesktopRoomListClockState(
                is24Hour = DesktopPlatform.detectJvmLocale24HourFormat(),
                nowEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    LaunchedEffect(Unit) {
        val initial24Hour = withContext(Dispatchers.IO) { DesktopPlatform.detectSystem24HourFormat() }
        if (initial24Hour != clockState.is24Hour) {
            clockState = DesktopRoomListClockState(
                is24Hour = initial24Hour,
                nowEpochMs = System.currentTimeMillis(),
            )
        }
        while (true) {
            val zone = ZoneId.systemDefault()
            val nowMs = System.currentTimeMillis()
            val nowZoned = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zone)
            val nextMidnightMs = nowZoned.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val msUntilMidnight = (nextMidnightMs - nowMs).coerceAtLeast(1_000L) + 250L
            delay(minOf(msUntilMidnight, 60_000L))

            val refreshedMs = System.currentTimeMillis()
            val refreshed24Hour = withContext(Dispatchers.IO) { DesktopPlatform.detectSystem24HourFormat() }
            val currentZone = ZoneId.systemDefault()
            val prevDate = Instant.ofEpochMilli(clockState.nowEpochMs).atZone(currentZone).toLocalDate()
            val nextDate = Instant.ofEpochMilli(refreshedMs).atZone(currentZone).toLocalDate()
            if (refreshed24Hour != clockState.is24Hour || nextDate != prevDate) {
                clockState = DesktopRoomListClockState(
                    is24Hour = refreshed24Hour,
                    nowEpochMs = refreshedMs,
                )
            }
        }
    }

    return clockState
}

@Composable
fun WindowScope.RoomsPane(
    store: AppStore,
    accountRegistry: AccountRegistryState = AccountRegistryState(),
    showGroupAssistant: Boolean,
    onOpenGroupAssistant: () -> Unit,
    onCloseGroupAssistant: () -> Unit,
    onOpenSelfProfile: () -> Unit,
    onOpenBridgeConfig: () -> Unit,
    onOpenGroupManager: () -> Unit,
    onSwitchAccount: (String) -> Unit = {},
    onOpenAddAccount: () -> Unit = {},
    onOpenManageAccounts: () -> Unit = {},
    isUndecorated: Boolean = false,
    onToggleWindowMaximize: () -> Unit = {},
    onRestoreBeforeDrag: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val clockState = rememberDesktopRoomListClockState()
    val filteredRooms = store.filteredRooms()
    val allAssistantRooms = remember(store.rooms) { store.groupAssistantRooms() }
    val assistantRooms = remember(allAssistantRooms, store.selectedFilter, store.roomQuery) {
        filterAssistantRoomsForList(allAssistantRooms, store.selectedFilter, store.roomQuery)
    }
    val entries = remember(filteredRooms, assistantRooms) {
        buildRoomListEntries(filteredRooms, assistantRooms)
    }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val visibleIndexRange by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val items = info.visibleItemsInfo
            if (items.isEmpty()) {
                IntRange.EMPTY
            } else {
                val vpStart = info.viewportStartOffset
                val vpEnd = info.viewportEndOffset
                val mostlyVisible = items.filter { item ->
                    val top = maxOf(item.offset, vpStart)
                    val bottom = minOf(item.offset + item.size, vpEnd)
                    item.size > 0 && (bottom - top) * 3 >= item.size
                }
                if (mostlyVisible.isEmpty()) {
                    items.first().index..items.last().index
                } else {
                    mostlyVisible.first().index..mostlyVisible.last().index
                }
            }
        }
    }
    val notificationTracker = remember(store.selectedFilter) { RoomListNotificationTracker() }
    var trackerRevision by remember(store.selectedFilter) { mutableStateOf(0) }
    LaunchedEffect(entries, store.prefsState, visibleIndexRange, store.roomQuery, notificationTracker) {
        if (notificationTracker.observe(entries, store.prefsState, visibleIndexRange, store.roomQuery.isNotBlank())) {
            trackerRevision += 1
        }
    }
    val notificationBanner = remember(
        entries,
        store.prefsState,
        visibleIndexRange,
        store.roomQuery,
        trackerRevision,
        notificationTracker,
    ) {
        notificationTracker.resolve(entries, store.prefsState, visibleIndexRange, store.roomQuery.isNotBlank())
    }
    var lastRenderedBanner by remember { mutableStateOf<RoomListNotificationBanner?>(null) }
    LaunchedEffect(notificationBanner) {
        if (notificationBanner != null) lastRenderedBanner = notificationBanner
    }
    var highlightedEntryKey by remember { mutableStateOf<String?>(null) }
    var highlightSeq by remember { mutableStateOf(0) }
    LaunchedEffect(highlightSeq) {
        if (highlightSeq > 0) {
            delay(1400L)
            highlightedEntryKey = null
        }
    }

    var remarkTargetRoom by remember { mutableStateOf<Room?>(null) }
    val assistantProgress by animateFloatAsState(
        targetValue = if (showGroupAssistant) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (showGroupAssistant) 220 else 200,
            easing = PanelEaseOutQuint,
        ),
        label = "desktop_group_assistant_transition",
    )

    GlassPanel(
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(14.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = assistantProgress
                        translationX = -24.dp.toPx() * p
                        alpha = (1f - p * 1.35f).coerceIn(0f, 1f)
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
            // 顶部工具条（无叠玻璃，纯透明容器，空白区支持拖动窗口）
            HikariaWindowDragArea(
                enabled = isUndecorated,
                onDoubleClick = onToggleWindowMaximize,
                onRestoreBeforeDrag = onRestoreBeforeDrag,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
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
                        ConnectionBadgeButton(
                            session = store.sessionState,
                            selfAccount = store.selfAccount,
                            activeProfile = accountRegistry.active,
                            isUndecorated = isUndecorated,
                            onRestoreBeforeDrag = onRestoreBeforeDrag,
                            onClick = {
                                when (store.sessionState) {
                                    is BridgeSessionState.NeedSetup -> store.openLoginDialog()
                                    is BridgeSessionState.Connected -> onOpenSelfProfile()
                                    is BridgeSessionState.Connecting,
                                    is BridgeSessionState.Authenticating -> {
                                        if ((store.selfAccount?.uin ?: 0L) > 0L) {
                                            onOpenSelfProfile()
                                        } else {
                                            onOpenBridgeConfig()
                                        }
                                    }
                                    else -> onOpenBridgeConfig()
                                }
                            },
                        )
                    }
                }
                val isSyncingRooms = store.isRefreshingRooms ||
                    (store.historySyncProgress?.let { it.active && it.syncedMessages > 0 } == true)
                HeaderToolIcon(
                    icon = MiuixIcons.Refresh,
                    contentDescription = if (isSyncingRooms) "正在同步消息…" else "同步消息",
                    spinning = isSyncingRooms,
                    onClick = { store.syncRoomsAndHistory() },
                )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            DesktopSearchField(
                query = store.roomQuery,
                onQueryChange = { store.updateRoomQuery(it) },
                placeholder = "搜索会话",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
            )

            val activeSyncProgress = store.historySyncProgress?.takeIf { it.active && it.syncedMessages > 0 }
            AnimatedVisibility(
                visible = activeSyncProgress != null,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
                if (activeSyncProgress != null) {
                    Column {
                        Spacer(modifier = Modifier.height(6.dp))
                        DesktopHistorySyncBanner(progress = activeSyncProgress)
                    }
                }
            }

            if (store.selectedFilter != "全部") {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(liuli.brand.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "分组：${store.selectedFilter}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.brand,
                    )
                    Text(
                        text = "显示全部",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                        modifier = Modifier.clickable { store.selectFilter("全部") },
                    )
                }
            }

            AnimatedVisibility(
                visible = notificationBanner != null,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
                val shownBanner = notificationBanner ?: lastRenderedBanner
                if (shownBanner != null) {
                    Column {
                        Spacer(modifier = Modifier.height(6.dp))
                        RoomNotificationJumpBanner(
                            banner = shownBanner,
                            onJump = {
                                if (entries.isNotEmpty()) {
                                    val idx = entries.indexOfFirst { it.key == shownBanner.targetEntryKey }
                                        .takeIf { it >= 0 } ?: shownBanner.targetIndex
                                    highlightedEntryKey = shownBanner.targetEntryKey
                                    highlightSeq += 1
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(idx.coerceIn(0, entries.lastIndex))
                                    }
                                }
                            },
                            onDismiss = {
                                notificationTracker.dismiss(shownBanner)
                                trackerRevision += 1
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (store.isInitialCacheLoading) "正在加载缓存…" else "暂无匹配会话",
                            fontSize = 13.sp,
                            color = liuli.onGlassSecondary,
                        )
                        if (store.sessionState !is BridgeSessionState.Connected) {
                            TextButton(
                                text = if (store.sessionState is BridgeSessionState.NeedSetup) "登录 QQ" else "配置 Bridge",
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = {
                                    if (store.sessionState is BridgeSessionState.NeedSetup) {
                                        store.openLoginDialog()
                                    } else {
                                        onOpenBridgeConfig()
                                    }
                                },
                            )
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(entries, key = { it.key }) { entry ->
                            when (entry) {
                                is RoomListEntry.Conversation -> {
                                    val room = entry.room
                                    RoomContextMenuRow(
                                        room = room,
                                        store = store,
                                        selected = store.selectedRoomId == room.roomId,
                                        highlighted = highlightedEntryKey == entry.key,
                                        acceptDrop = !showGroupAssistant,
                                        is24Hour = clockState.is24Hour,
                                        nowEpochMs = clockState.nowEpochMs,
                                        onSelect = { store.openRoom(room.roomId) },
                                        onEditRemark = { remarkTargetRoom = room },
                                        onOpenGroupManager = onOpenGroupManager,
                                    )
                                }

                                is RoomListEntry.GroupAssistant -> {
                                    GroupAssistantEntryRow(
                                        entry = entry,
                                        highlighted = highlightedEntryKey == entry.key,
                                        is24Hour = clockState.is24Hour,
                                        nowEpochMs = clockState.nowEpochMs,
                                        onClick = onOpenGroupAssistant,
                                    )
                                }
                            }
                        }
                    }
                    DesktopVerticalScrollbarOverlay(listState = listState)
                }
            }
        }
            }
            if (showGroupAssistant || assistantProgress > 0.001f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = assistantProgress
                            translationX = 48.dp.toPx() * (1f - p)
                            alpha = p
                        }
                        .then(
                            if (showGroupAssistant) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {},
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    GroupAssistantPaneContent(
                        store = store,
                        assistantRooms = allAssistantRooms,
                        is24Hour = clockState.is24Hour,
                        nowEpochMs = clockState.nowEpochMs,
                        onBack = onCloseGroupAssistant,
                        onEditRemark = { remarkTargetRoom = it },
                        onOpenGroupManager = onOpenGroupManager,
                    )
                }
            }
        }
    }

    remarkTargetRoom?.let { target ->
        RenameRoomDialog(
            room = target,
            onDismiss = { remarkTargetRoom = null },
            onConfirm = { newName ->
                store.setRoomRemark(target.roomId, newName)
                remarkTargetRoom = null
            },
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun WindowScope.ConnectionBadgeButton(
    session: BridgeSessionState,
    selfAccount: OnlineAccountInfo?,
    activeProfile: AccountProfile,
    isUndecorated: Boolean = false,
    onRestoreBeforeDrag: () -> Unit = {},
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    var hovered by remember { mutableStateOf(false) }
    val (dotColor, label) = when (session) {
        is BridgeSessionState.Connected -> {
            (if (session.account.online) chatColors.onlineGreen else chatColors.mentionAccent) to
                session.account.nick.ifBlank { session.account.uin.toString() }
        }
        is BridgeSessionState.Connecting,
        is BridgeSessionState.Authenticating -> liuli.brand to "连接中…"
        is BridgeSessionState.NeedSetup -> liuli.brand to "待登录 QQ"
        is BridgeSessionState.AuthFailed -> chatColors.mentionAccent to "鉴权失败"
        is BridgeSessionState.Error -> chatColors.mentionAccent to "连接错误"
        BridgeSessionState.Disconnected -> chatColors.offlineGray to (
            if (activeProfile.label.isNotBlank() || activeProfile.uin > 0L) activeProfile.displayName else "未连接"
        )
    }
    val avatarAccount = when (session) {
        is BridgeSessionState.Connected -> session.account.takeIf { it.uin > 0L }
        is BridgeSessionState.NeedSetup -> null
        else -> selfAccount?.takeIf { it.uin > 0L }
            ?: activeProfile.takeIf { it.uin > 0L }?.let { OnlineAccountInfo(uin = it.uin, nick = it.displayName) }
    }
    val badgeShape = if (avatarAccount != null) CircleShape else RoundedCornerShape(10.dp)
    val badgeBg = if (hovered) liuli.brand.copy(alpha = 0.12f) else liuli.onGlass.copy(alpha = 0.06f)

    HikariaWindowDragArea(
        enabled = isUndecorated,
        onClick = onClick,
        onRestoreBeforeDrag = onRestoreBeforeDrag,
        modifier = Modifier
            .clip(badgeShape)
            .background(badgeBg)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Row(
            modifier = if (avatarAccount != null) {
                Modifier.padding(start = 4.dp, end = 10.dp, top = 3.dp, bottom = 3.dp)
            } else {
                Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (avatarAccount != null) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    ChatAvatar(
                        id = avatarAccount.uin,
                        name = avatarAccount.nick.ifBlank { avatarAccount.uin.toString() },
                        isGroup = false,
                        size = 24.dp,
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(dotColor),
                )
            }
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = liuli.onGlass,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DesktopHistorySyncBanner(
    progress: HistorySyncProgress,
) {
    val liuli = LocalLiuliPalette.current
    val fraction = if (progress.totalRooms > 0) {
        (progress.completedRooms.toFloat() / progress.totalRooms.toFloat()).coerceIn(0.04f, 1f)
    } else {
        null
    }
    val title = if (progress.reason == "reconnect") {
        "断线重连，同步历史中…"
    } else {
        "正在同步近期会话历史…"
    }
    val detail = when {
        progress.phase == "scanning" || progress.totalRooms <= 0 -> "正在扫描会话更新"
        progress.currentRoomName.isNotBlank() ->
            "${progress.completedRooms}/${progress.totalRooms} · 新增 ${progress.syncedMessages} 条 (${progress.currentRoomName})"
        else -> "${progress.completedRooms}/${progress.totalRooms} · 新增 ${progress.syncedMessages} 条"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(liuli.brand.copy(alpha = 0.10f))
            .border(1.dp, liuli.brand.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MediaLoadingSpinner(
                progress = fraction,
                size = 15.dp,
                strokeWidth = 2.dp,
                showBackdrop = false,
                ringColor = liuli.brand,
                trackColor = liuli.brand.copy(alpha = 0.2f),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = liuli.onGlass,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail,
                    fontSize = 10.sp,
                    color = liuli.onGlassSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (fraction != null) {
            val animatedFraction by animateFloatAsState(
                targetValue = fraction,
                animationSpec = tween(durationMillis = 180),
                label = "desktop_sync_progress",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(liuli.brand.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedFraction)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(liuli.brand),
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun HeaderToolIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    spinning: Boolean = false,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val spinAngle = if (spinning) {
        val transition = rememberInfiniteTransition(label = "header_tool_spin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "header_tool_spin_angle",
        )
        angle
    } else {
        0f
    }
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (hovered || spinning) liuli.brand.copy(alpha = 0.12f) else Color.Transparent)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (hovered || spinning) liuli.brand else liuli.onGlassSecondary,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer { rotationZ = spinAngle },
        )
    }
}

@Composable
private fun RoomContextMenuRow(
    room: Room,
    store: AppStore,
    selected: Boolean,
    indented: Boolean = false,
    highlighted: Boolean = false,
    acceptDrop: Boolean = true,
    is24Hour: Boolean = true,
    nowEpochMs: Long = System.currentTimeMillis(),
    onSelect: () -> Unit,
    onEditRemark: () -> Unit,
    onOpenGroupManager: () -> Unit,
) {
    val items = buildList {
        add(
            LiuliContextMenuItem(
                label = if (room.isPinned) "取消置顶" else "置顶会话",
                icon = if (room.isPinned) MiuixIcons.Unpin else MiuixIcons.Pin,
            ) { store.togglePinRoom(room.roomId) },
        )
        if (room.unreadCount > 0) {
            add(LiuliContextMenuItem(label = "标为已读", icon = MiuixIcons.Ok) { store.markRoomRead(room.roomId) })
        } else {
            add(LiuliContextMenuItem(label = "标为未读", icon = MiuixIcons.Messages) { store.markRoomUnread(room.roomId) })
        }
        add(LiuliContextMenuItem(label = "修改备注名", icon = MiuixIcons.Edit) { onEditRemark() })
        add(
            LiuliContextMenuItem(
                label = if (room.roomId in store.fetchingCloudHistoryRoomIds) "正在拉取历史…" else "拉取云端历史消息",
                icon = MiuixIcons.Refresh,
            ) { store.fetchRoomCloudHistory(room.roomId, CloudHistoryFetchMode.LATEST) },
        )
        if (store.effectiveNotificationMode == NotificationMode.QQ_NATIVE) {
            RoomNotifyMode.optionsFor(room.isGroup).forEachIndexed { idx, mode ->
                val modeIcon = when (mode) {
                    RoomNotifyMode.NOTIFY -> MiuixIcons.VolumeUp
                    RoomNotifyMode.RECEIVE_NO_NOTIFY -> MiuixIcons.VolumeOff
                    RoomNotifyMode.GROUP_ASSISTANT -> MiuixIcons.Folder
                    RoomNotifyMode.BLOCK -> MiuixIcons.Blocklist
                }
                add(
                    LiuliContextMenuItem(
                        label = mode.label,
                        icon = modeIcon,
                        isSelected = room.effectiveNotifyMode == mode,
                        dividerBefore = idx == 0,
                    ) { store.setRoomNotifyMode(room.roomId, mode) },
                )
            }
        } else {
            val priorityChildren = (1..5).map { level ->
                LiuliContextMenuItem(
                    label = level.toString(),
                    isSelected = room.priority == level,
                ) { store.setRoomPriority(room.roomId, level) }
            }
            add(
                LiuliContextMenuItem(
                    label = "通知优先级",
                    icon = MiuixIcons.VolumeUp,
                    dividerBefore = true,
                    children = priorityChildren,
                ),
            )
        }
        store.chatGroups.forEachIndexed { idx, group ->
            val manuallyIncluded = room.roomId in group.rooms
            val autoIncluded = group.includeAllPersonal && !room.isGroup
            val label = if (manuallyIncluded) {
                "移出分组「${group.name}」"
            } else {
                "加入分组「${group.name}」"
            }
            add(
                LiuliContextMenuItem(
                    label = label,
                    icon = MiuixIcons.Folder,
                    isSelected = manuallyIncluded || autoIncluded,
                    dividerBefore = idx == 0,
                ) {
                    if (manuallyIncluded || !autoIncluded) {
                        store.toggleRoomInChatGroup(group.name, room.roomId)
                    } else {
                        store.emitLocalToast("「${group.name}」已开启自动包含所有私聊")
                    }
                },
            )
        }
        add(
            LiuliContextMenuItem(
                label = "管理会话分组",
                icon = MiuixIcons.Folder,
                dividerBefore = store.chatGroups.isEmpty(),
            ) { onOpenGroupManager() },
        )
        add(
            LiuliContextMenuItem(
                label = "忽略此会话",
                icon = MiuixIcons.Hide,
                dividerBefore = true,
            ) { store.ignoreRoom(room.roomId) },
        )
        add(
            LiuliContextMenuItem(
                label = "从列表移除",
                icon = MiuixIcons.Delete,
                isDanger = true,
            ) { store.removeRoom(room.roomId) },
        )
    }

    val isRoomMuted = room.isMutedIn(
        mode = store.effectiveNotificationMode,
        notifyPriority = store.prefsState.notifyPriority,
    )

    ContextMenuArea(items = { items }) {
        RoomItemRow(
            room = room,
            selected = selected,
            isMuted = isRoomMuted,
            indented = indented,
            highlighted = highlighted,
            acceptDrop = acceptDrop,
            is24Hour = is24Hour,
            nowEpochMs = nowEpochMs,
            onClick = onSelect,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun RoomItemRow(
    room: Room,
    selected: Boolean,
    isMuted: Boolean,
    indented: Boolean = false,
    highlighted: Boolean = false,
    acceptDrop: Boolean = true,
    is24Hour: Boolean = true,
    nowEpochMs: Long = System.currentTimeMillis(),
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val dragController = LocalDesktopDragController.current
    val isDragTargetHovered = acceptDrop && dragController?.hoveredRoomDropTarget?.roomId == room.roomId
    var hovered by remember { mutableStateOf(false) }
    val highlightAlpha by animateFloatAsState(
        targetValue = if (highlighted) 1f else 0f,
        animationSpec = tween(durationMillis = if (highlighted) 180 else 550),
        label = "room_row_highlight",
    )

    DisposableEffect(dragController, room.roomId, acceptDrop) {
        if (!acceptDrop) {
            dragController?.unregisterRoomDropTarget(room.roomId)
            onDispose {}
        } else {
            onDispose {
                dragController?.unregisterRoomDropTarget(room.roomId)
            }
        }
    }

    val rowBg = when {
        isDragTargetHovered -> liuli.brand.copy(alpha = 0.16f)
        selected -> liuli.selectedContainer
        hovered -> liuli.brand.copy(alpha = 0.08f)
        else -> Color.Transparent
    }
    val primaryText = if (selected) liuli.onSelectedContainer else liuli.onGlass
    val secondaryText = if (selected) liuli.onSelectedContainer.copy(alpha = 0.88f) else liuli.onGlassSecondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (indented) 14.dp else 0.dp)
            .onGloballyPositioned { coords ->
                if (acceptDrop && coords.isAttached) {
                    val label = room.roomName.ifBlank { room.roomId.toString() }
                    dragController?.registerRoomDropTarget(room.roomId, label, coords.boundsInRoot())
                } else {
                    dragController?.unregisterRoomDropTarget(room.roomId)
                }
            }
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .then(
                if (isDragTargetHovered) {
                    Modifier.border(2.dp, liuli.brand, RoundedCornerShape(12.dp))
                } else {
                    Modifier
                },
            )
            .roomRowHighlight(highlightAlpha, liuli.brand, selected)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 选中左指示条 (3×18dp)
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) liuli.onSelectedContainer else Color.Transparent),
        )
        Spacer(modifier = Modifier.width(6.dp))

        ChatAvatar(
            id = room.roomId,
            name = room.roomName,
            isGroup = room.isGroup,
            size = 42.dp,
            online = room.online,
        )

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (room.isPinned) {
                    Text(
                        text = "置顶",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) liuli.onSelectedContainer else liuli.brand,
                    )
                }
                Text(
                    text = room.roomName.ifBlank { room.roomId.toString() },
                    fontSize = 14.sp,
                    fontWeight = if (room.unreadCount > 0 || selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (room.effectiveMention == MentionType.ME) {
                    Text(
                        text = "[有人@我]",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = liuli.mentionAtMeFg,
                    )
                } else if (room.effectiveMention == MentionType.ALL) {
                    Text(
                        text = "[@全体]",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) liuli.onSelectedContainer else liuli.brand,
                    )
                }
                val textOptions = LocalChatTextDisplayOptions.current
                val previewText = buildString {
                    if (room.isGroup && room.lastMessage.username.isNotBlank()) {
                        append("${MessageFormatter.localizeLastMessageUsername(room.lastMessage.username)}: ")
                    }
                    append(
                        MessageTextPostProcessor.processPlainPreviewText(
                            MessageFormatter.localizePreviewPlaceholders(room.lastMessage.content),
                            textOptions,
                        ),
                    )
                }
                Text(
                    text = previewText.ifBlank { " " },
                    fontSize = 12.sp,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Column(horizontalAlignment = Alignment.End) {
            val formattedTime = remember(room.utime, room.lastMessage.timestamp, is24Hour, nowEpochMs) {
                MessageFormatter.formatRoomListTimestamp(
                    room = room,
                    is24Hour = is24Hour,
                    nowEpochMs = nowEpochMs,
                )
            }
            Text(
                text = formattedTime,
                fontSize = 11.sp,
                color = secondaryText,
                maxLines = 1,
            )
            if (room.unreadCount > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                val badgeBg = when {
                    isMuted -> liuli.onGlassTertiary.copy(alpha = 0.72f)
                    room.effectiveMention == MentionType.ME -> chatColors.mentionAccent
                    else -> liuli.brand
                }
                val badgeFg = when {
                    isMuted -> Color.White
                    room.effectiveMention == MentionType.ME -> Color.White
                    else -> liuli.onBrand
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (room.unreadCount > 99) "99+" else room.unreadCount.toString(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupAssistantPaneContent(
    store: AppStore,
    assistantRooms: List<Room>,
    is24Hour: Boolean = true,
    nowEpochMs: Long = System.currentTimeMillis(),
    onBack: () -> Unit,
    onEditRemark: (Room) -> Unit,
    onOpenGroupManager: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val hasUnread = remember(assistantRooms) {
        assistantRooms.any { it.unreadCount > 0 || it.mention != MentionType.NONE }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HeaderToolIcon(
                icon = MiuixIcons.ChevronBackward,
                contentDescription = "返回",
                onClick = onBack,
            )
            Text(
                text = "群助手",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = liuli.onGlass,
                modifier = Modifier.weight(1f),
            )
            if (hasUnread) {
                Text(
                    text = "全部已读",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.brand,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            assistantRooms.forEach { room ->
                                if (room.unreadCount > 0 || room.mention != MentionType.NONE) {
                                    store.markRoomRead(room.roomId)
                                }
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (assistantRooms.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "暂无折叠到群助手的群聊",
                    fontSize = 13.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        } else {
            Text(
                text = "共 ${assistantRooms.size} 个群聊",
                fontSize = 12.sp,
                color = liuli.onGlassSecondary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
            val assistantListState = rememberLazyListState()
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = assistantListState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(assistantRooms, key = { "assistant_page_${it.roomId}" }) { room ->
                        RoomContextMenuRow(
                            room = room,
                            store = store,
                            selected = store.selectedRoomId == room.roomId,
                            acceptDrop = true,
                            is24Hour = is24Hour,
                            nowEpochMs = nowEpochMs,
                            onSelect = { store.openRoom(room.roomId) },
                            onEditRemark = { onEditRemark(room) },
                            onOpenGroupManager = onOpenGroupManager,
                        )
                    }
                }
                DesktopVerticalScrollbarOverlay(listState = assistantListState)
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun GroupAssistantEntryRow(
    entry: RoomListEntry.GroupAssistant,
    highlighted: Boolean = false,
    is24Hour: Boolean = true,
    nowEpochMs: Long = System.currentTimeMillis(),
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    var hovered by remember { mutableStateOf(false) }
    val highlightAlpha by animateFloatAsState(
        targetValue = if (highlighted) 1f else 0f,
        animationSpec = tween(durationMillis = if (highlighted) 180 else 550),
        label = "assistant_row_highlight",
    )
    val latest = entry.latestRoom
    val totalUnread = entry.totalUnread
    val hasMentionMe = entry.hasMentionMe
    val hasMentionAll = entry.hasMentionAll

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (hovered) liuli.brand.copy(alpha = 0.08f) else Color.Transparent)
            .roomRowHighlight(highlightAlpha, liuli.brand, selected = false)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(modifier = Modifier.width(9.dp))

        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(liuli.brand.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Messages,
                contentDescription = "群助手",
                tint = liuli.brand,
                modifier = Modifier.size(20.dp),
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "群助手",
                fontSize = 14.sp,
                fontWeight = if (totalUnread > 0) FontWeight.SemiBold else FontWeight.Medium,
                color = liuli.onGlass,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            val textOptions = LocalChatTextDisplayOptions.current
            val summary = remember(entry.rooms.size, hasMentionMe, hasMentionAll, latest, liuli, chatColors, textOptions) {
                buildAnnotatedString {
                    when {
                        hasMentionMe -> withStyle(
                            SpanStyle(color = liuli.mentionAtMeFg, fontWeight = FontWeight.SemiBold),
                        ) {
                            append("[有人@我] ")
                        }
                        hasMentionAll -> withStyle(
                            SpanStyle(color = liuli.brand, fontWeight = FontWeight.SemiBold),
                        ) {
                            append("[@全体成员] ")
                        }
                    }
                    if (latest != null) {
                        append("${latest.roomName}: ")
                        append(
                            MessageTextPostProcessor.processPlainPreviewText(
                                MessageFormatter.toPlainPreviewText(latest.lastMessage.content),
                                textOptions,
                            ),
                        )
                    } else {
                        append("共 ${entry.rooms.size} 个折叠群聊")
                    }
                }
            }
            Text(
                text = summary,
                fontSize = 12.sp,
                color = liuli.onGlassSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Column(horizontalAlignment = Alignment.End) {
            val latestTimeText = remember(latest?.utime, latest?.lastMessage?.timestamp, is24Hour, nowEpochMs) {
                if (latest == null) {
                    ""
                } else {
                    MessageFormatter.formatRoomListTimestamp(
                        room = latest,
                        is24Hour = is24Hour,
                        nowEpochMs = nowEpochMs,
                    )
                }
            }
            Text(
                text = latestTimeText,
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
                maxLines = 1,
            )
            if (totalUnread > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                val badgeBg = if (hasMentionMe) {
                    chatColors.mentionAccent
                } else {
                    liuli.onGlassTertiary.copy(alpha = 0.72f)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (totalUnread > 99) "99+" else totalUnread.toString(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

private fun Modifier.roomRowHighlight(
    highlightAlpha: Float,
    brand: Color,
    selected: Boolean,
): Modifier {
    if (highlightAlpha <= 0.01f) return this
    val shape = RoundedCornerShape(12.dp)
    return this
        .then(
            if (selected) {
                Modifier
            } else {
                Modifier.background(brand.copy(alpha = 0.12f * highlightAlpha), shape)
            },
        )
        .border(1.5.dp, brand.copy(alpha = 0.72f * highlightAlpha), shape)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun RoomNotificationJumpBanner(
    banner: RoomListNotificationBanner,
    onJump: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    var hovered by remember { mutableStateOf(false) }
    var closeHovered by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val accent = if (banner.hasMentionMe) liuli.mentionAtMeFg else liuli.brand
    // 单层玻璃铁律：外层 GlassPanel 已采样背景，这里仅用合成实色，不再挂 drawBackdrop
    val bg = if (banner.hasMentionMe) {
        liuli.mentionAtMeBg
    } else {
        liuli.brand
            .copy(alpha = if (hovered) 0.26f else 0.18f)
            .compositeOver(liuli.acrylicElevated.copy(alpha = 0.72f))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, accent.copy(alpha = if (hovered) 0.55f else 0.35f), shape)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onJump)
            .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Text(
            text = formatRoomNotificationBannerText(banner),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (banner.hasMentionMe) liuli.mentionAtMeFg else liuli.onGlass,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (banner.totalUnreadCount > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (banner.hasMentionMe) chatColors.mentionAccent else liuli.brand)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (banner.totalUnreadCount > 99) "99+" else banner.totalUnreadCount.toString(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (banner.hasMentionMe) Color.White else liuli.onBrand,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (closeHovered) liuli.onGlass.copy(alpha = 0.12f) else Color.Transparent)
                .onPointerEvent(PointerEventType.Enter) { closeHovered = true }
                .onPointerEvent(PointerEventType.Exit) { closeHovered = false }
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Close,
                contentDescription = "忽略提示",
                tint = if (closeHovered) liuli.onGlass else liuli.onGlassSecondary,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun RenameRoomDialog(
    room: Room,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember(room.roomId) { mutableStateOf(room.roomName) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        GlassPanel(
            elevated = true,
            modifier = Modifier.width(340.dp),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "修改备注名",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LocalLiuliPalette.current.onGlass,
                )
                DesktopCompactTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "备注名称",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    TextButton(text = "取消", onClick = onDismiss)
                    TextButton(
                        text = "保存",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = { onConfirm(value) },
                    )
                }
            }
        }
    }
}
