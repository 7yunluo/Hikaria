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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiForwardSummaryState
import im.yunluo7.hikaria.ai.AiMessageSummaryEngine
import im.yunluo7.hikaria.ai.AiSummaryRoomState
import im.yunluo7.hikaria.ai.AiSummaryTaskPhase
import im.yunluo7.hikaria.data.AccountProfile
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.RoomListEntry
import im.yunluo7.hikaria.data.RoomListSearchEngine
import im.yunluo7.hikaria.data.RoomListSearchEntry
import im.yunluo7.hikaria.data.RoomListSearchResults
import im.yunluo7.hikaria.data.RoomMessageSearchGroup
import im.yunluo7.hikaria.data.buildRoomListEntries
import im.yunluo7.hikaria.data.filterAssistantRoomsForList
import im.yunluo7.hikaria.data.formatDraftRoomPreviewBody
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.HistorySyncProgress
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageSearchCursor
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.CloudHistoryFetchMode
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import androidx.compose.runtime.collectAsState
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.voice.VoiceGroupListBadge
import im.yunluo7.hikaria.ui.voice.VoiceRoomsPinnedSection
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.HikariaWindowDragArea
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.dialogs.DesktopModalDialog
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
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val PanelEaseOutQuint = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
private val RoomsPanelShape = RoundedCornerShape(14.dp)
private val RoomRowShape = RoundedCornerShape(12.dp)
private val RoomBadgeShape = RoundedCornerShape(10.dp)
private val RoomHeaderToolShape = RoundedCornerShape(8.dp)
private val RoomSelectionBarShape = RoundedCornerShape(2.dp)
private val RoomConnectionDotShape = RoundedCornerShape(4.dp)

private const val MAX_ROOM_PREVIEW_CACHE_ENTRIES = 512

private data class RoomPreviewCacheKey(
    val isGroup: Boolean,
    val username: String,
    val content: String,
    val textOptions: ChatTextDisplayOptions,
)

private val roomPreviewTextCache = object : LinkedHashMap<RoomPreviewCacheKey, String>(128, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<RoomPreviewCacheKey, String>?): Boolean =
        size > MAX_ROOM_PREVIEW_CACHE_ENTRIES
}

internal fun trimRoomPreviewTextCache(aggressive: Boolean = false) {
    synchronized(roomPreviewTextCache) {
        if (aggressive) {
            roomPreviewTextCache.clear()
        } else {
            val target = MAX_ROOM_PREVIEW_CACHE_ENTRIES / 4
            val it = roomPreviewTextCache.entries.iterator()
            while (roomPreviewTextCache.size > target && it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }
}

private fun formatRoomPreviewTextCached(
    isGroup: Boolean,
    username: String,
    content: String,
    textOptions: ChatTextDisplayOptions,
): String {
    val key = RoomPreviewCacheKey(isGroup, username, content, textOptions)
    synchronized(roomPreviewTextCache) {
        roomPreviewTextCache[key]?.let { return it }
    }
    val built = buildString {
        if (isGroup && username.isNotBlank()) {
            append(MessageFormatter.localizeLastMessageUsername(username))
            append(": ")
        }
        append(
            MessageTextPostProcessor.processPlainPreviewText(
                MessageFormatter.localizePreviewPlaceholders(content),
                textOptions,
            ),
        )
    }.ifBlank { " " }
    synchronized(roomPreviewTextCache) {
        roomPreviewTextCache[key] = built
    }
    return built
}

@Immutable
private data class DesktopRoomListClockState(
    val is24Hour: Boolean,
    val nowEpochMs: Long,
)

private const val SYSTEM_CLOCK_FORMAT_REPROBE_INTERVAL_MS = 10L * 60_000L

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
        var lastFormatProbeMs = System.currentTimeMillis()
        if (initial24Hour != clockState.is24Hour) {
            clockState = DesktopRoomListClockState(
                is24Hour = initial24Hour,
                nowEpochMs = lastFormatProbeMs,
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
            val currentZone = ZoneId.systemDefault()
            val prevDate = Instant.ofEpochMilli(clockState.nowEpochMs).atZone(currentZone).toLocalDate()
            val nextDate = Instant.ofEpochMilli(refreshedMs).atZone(currentZone).toLocalDate()
            val shouldReprobeFormat = nextDate != prevDate ||
                (refreshedMs - lastFormatProbeMs) >= SYSTEM_CLOCK_FORMAT_REPROBE_INTERVAL_MS
            val refreshed24Hour = if (shouldReprobeFormat) {
                lastFormatProbeMs = refreshedMs
                withContext(Dispatchers.IO) { DesktopPlatform.detectSystem24HourFormat() }
            } else {
                clockState.is24Hour
            }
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
    onOpenAiSettings: () -> Unit = {},
    onOpenGroupManager: () -> Unit,
    onSwitchAccount: (String) -> Unit = {},
    onOpenAddAccount: () -> Unit = {},
    onOpenManageAccounts: () -> Unit = {},
    isUndecorated: Boolean = false,
    onToggleWindowMaximize: () -> Unit = {},
    onRestoreBeforeDrag: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val clockState = rememberDesktopRoomListClockState()
    val allAssistantRooms = remember(store) {
        derivedStateOf(referentialEqualityPolicy()) { store.groupAssistantRooms() }
    }.value
    val entries = remember(store) {
        derivedStateOf {
            val filteredRooms = store.filteredRooms()
            val assistantRooms = filterAssistantRoomsForList(
                assistantRooms = store.groupAssistantRooms(),
                selectedFilter = store.selectedFilter,
                roomQuery = store.roomQuery,
                notificationMode = store.effectiveNotificationMode,
                notifyPriority = store.prefsState.notifyPriority,
                includeMutedInUnread = store.prefsState.includeMutedInUnread,
            )
            buildRoomListEntries(filteredRooms, assistantRooms)
        }
    }.value

    val isAiSearchMode by remember(store) {
        derivedStateOf { store.aiChatSearchMode }
    }
    val isSearchMode by remember(store) {
        derivedStateOf { !store.aiChatSearchMode && store.roomQuery.isNotBlank() }
    }
    val roomListSearchResults = remember(store) {
        derivedStateOf {
            if (store.aiChatSearchMode || store.roomQuery.isBlank()) {
                RoomListSearchResults.EMPTY
            } else {
                RoomListSearchEngine.search(
                    query = store.roomQuery,
                    rooms = store.rooms,
                    contacts = store.contacts,
                )
            }
        }
    }.value
    var searchTriggerSeq by remember { mutableStateOf(0) }
    var lastImmediateSearchSeq by remember { mutableStateOf(0) }
    var hadInlineRoomSearch by remember { mutableStateOf(false) }
    LaunchedEffect(store.roomQuery, searchTriggerSeq, isAiSearchMode) {
        if (isAiSearchMode) return@LaunchedEffect
        val kw = store.roomQuery.trim()
        if (kw.isEmpty()) {
            if (hadInlineRoomSearch) {
                hadInlineRoomSearch = false
                store.clearChatListMessageSearch()
            }
            return@LaunchedEffect
        }
        hadInlineRoomSearch = true
        val isImmediate = searchTriggerSeq != lastImmediateSearchSeq
        lastImmediateSearchSeq = searchTriggerSeq
        if (!isImmediate) {
            delay(300L)
        }
        store.searchChatListMessagesGrouped(keyword = kw)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }
            .distinctUntilChanged()
            .collect { (scrolling, firstIndex, firstOffset) ->
                if (!scrolling &&
                    firstIndex == ROOMS_ENTRY_START_LAZY_INDEX &&
                    firstOffset == 0 &&
                    listState.layoutInfo.totalItemsCount > ROOMS_ENTRY_START_LAZY_INDEX
                ) {
                    listState.scrollToItem(0, 0)
                }
            }
    }
    val coroutineScope = rememberCoroutineScope()
    var highlightedEntryKey by remember { mutableStateOf<String?>(null) }
    var highlightSeq by remember { mutableStateOf(0) }
    LaunchedEffect(highlightSeq) {
        if (highlightSeq > 0) {
            delay(1400L)
            highlightedEntryKey = null
        }
    }

    var remarkTargetRoom by remember { mutableStateOf<Room?>(null) }
    val assistantProgressState = animateFloatAsState(
        targetValue = if (showGroupAssistant) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (showGroupAssistant) 220 else 200,
            easing = PanelEaseOutQuint,
        ),
        label = "desktop_group_assistant_transition",
    )
    val showAssistantLayer by remember(showGroupAssistant) {
        derivedStateOf { showGroupAssistant || assistantProgressState.value > 0.001f }
    }

    GlassPanel(
        modifier = modifier.fillMaxHeight(),
        shape = RoomsPanelShape,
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
                        val p = assistantProgressState.value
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
                    RoomsHeaderBar(
                        store = store,
                        accountRegistry = accountRegistry,
                        isUndecorated = isUndecorated,
                        onOpenSelfProfile = onOpenSelfProfile,
                        onOpenBridgeConfig = onOpenBridgeConfig,
                        onSwitchAccount = onSwitchAccount,
                        onOpenAddAccount = onOpenAddAccount,
                        onOpenManageAccounts = onOpenManageAccounts,
                        onToggleWindowMaximize = onToggleWindowMaximize,
                        onRestoreBeforeDrag = onRestoreBeforeDrag,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    RoomsSearchFieldHost(
                        store = store,
                        onSubmit = {
                            if (store.aiChatSearchMode) {
                                store.runAiChatSearch(store.roomQuery)
                            } else {
                                searchTriggerSeq += 1
                            }
                        },
                    )

                    RoomsHistorySyncBannerHost(store = store)

                    RoomsAiSummaryNoticeBannerHost(store = store)

                    if (!isSearchMode && !isAiSearchMode) {
                        RoomsActiveFilterChipHost(store = store)
                    }

                    if (store.supportsVoiceCall) {
                        val pinnedVoiceState by store.voiceCallController.state.collectAsState()
                        val hasActiveLocalVoice = pinnedVoiceState.phase != VoiceCallPhase.IDLE &&
                            pinnedVoiceState.phase != VoiceCallPhase.ENDED
                        if (hasActiveLocalVoice) {
                            VoiceRoomsPinnedSection(
                                state = pinnedVoiceState,
                                resolveRoomName = { rid ->
                                    store.rooms.firstOrNull { it.roomId == rid }?.roomName.orEmpty()
                                },
                                onExpandActiveCall = { store.voiceCallController.expandFromFloating() },
                                avatarContent = { id, name, isGroup ->
                                    ChatAvatar(
                                        id = id,
                                        name = name,
                                        isGroup = isGroup,
                                        size = 32.dp,
                                    )
                                },
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (!isAiSearchMode) {
                            if (isSearchMode) {
                                DesktopRoomsSearchResultsList(
                                    store = store,
                                    searchResults = roomListSearchResults,
                                    activeKeyword = store.roomQuery.trim(),
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (entries.isEmpty()) {
                                RoomsEmptyPlaceholder(
                                    store = store,
                                    onOpenBridgeConfig = onOpenBridgeConfig,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    item(
                                        key = ROOMS_TOP_ANCHOR_KEY,
                                        contentType = ROOMS_TOP_ANCHOR_KEY,
                                    ) {
                                        Spacer(modifier = Modifier.height(0.dp))
                                    }
                                    items(
                                        items = entries,
                                        key = { it.key },
                                        contentType = { entry ->
                                            if (entry is RoomListEntry.GroupAssistant) {
                                                "group_assistant"
                                            } else {
                                                "conversation"
                                            }
                                        },
                                    ) { entry ->
                                        when (entry) {
                                            is RoomListEntry.Conversation -> {
                                                val room = entry.room
                                                val onSelectRoom = remember(store, room.roomId) {
                                                    { store.openRoom(room.roomId) }
                                                }
                                                val onEditRoomRemark = remember(room) {
                                                    { remarkTargetRoom = room }
                                                }
                                                RoomContextMenuRow(
                                                    room = room,
                                                    store = store,
                                                    highlighted = highlightedEntryKey == entry.key,
                                                    acceptDrop = !showGroupAssistant,
                                                    is24Hour = clockState.is24Hour,
                                                    nowEpochMs = clockState.nowEpochMs,
                                                    onSelect = onSelectRoom,
                                                    onEditRemark = onEditRoomRemark,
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

                        androidx.compose.animation.AnimatedVisibility(
                            visible = isAiSearchMode,
                            enter = fadeIn(tween(240)) + slideInVertically(tween(260)) { -16 },
                            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { -12 },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            DesktopAiChatSearchPanel(
                                store = store,
                                onOpenAiSettings = onOpenAiSettings,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        if (!isSearchMode && !isAiSearchMode) {
                            RoomsNotificationBannerOverlay(
                                store = store,
                                entries = entries,
                                listState = listState,
                                onJumpToEntry = { entryKey, targetLazyIdx ->
                                    if (entries.isNotEmpty()) {
                                        highlightedEntryKey = entryKey
                                        highlightSeq += 1
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(targetLazyIdx)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            if (showAssistantLayer) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = assistantProgressState.value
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

@Composable
private fun WindowScope.RoomsHeaderBar(
    store: AppStore,
    accountRegistry: AccountRegistryState,
    isUndecorated: Boolean,
    onOpenSelfProfile: () -> Unit,
    onOpenBridgeConfig: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onOpenAddAccount: () -> Unit,
    onOpenManageAccounts: () -> Unit,
    onToggleWindowMaximize: () -> Unit,
    onRestoreBeforeDrag: () -> Unit,
) {
    val isSyncingRooms by remember(store) {
        derivedStateOf {
            store.isRefreshingRooms ||
                (store.historySyncProgress?.let { it.active && it.syncedMessages > 0 } == true)
        }
    }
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
            HeaderToolIcon(
                icon = MiuixIcons.Refresh,
                contentDescription = if (isSyncingRooms) "正在同步消息…" else "同步消息",
                spinning = isSyncingRooms,
                onClick = { store.syncRoomsAndHistory() },
            )
        }
    }
}

@Composable
private fun RoomsSearchFieldHost(
    store: AppStore,
    onSubmit: () -> Unit = {},
) {
    val query = store.roomQuery
    val aiMode = store.aiChatSearchMode
    val aiLoading = store.aiChatSearchState.isRunning
    val onQueryChange = remember(store) { { next: String -> store.updateRoomQuery(next) } }
    val onToggleAi = remember(store) { { store.toggleAiChatSearchMode() } }
    DesktopSearchField(
        query = query,
        onQueryChange = onQueryChange,
        placeholder = if (aiMode) "模糊描述想找的聊天，回车 AI 检索" else "搜索联系人、群聊或聊天记录",
        onSubmit = onSubmit,
        aiMode = aiMode,
        aiLoading = aiLoading,
        onToggleAiMode = onToggleAi,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    )
}

@Composable
private fun RoomsHistorySyncBannerHost(store: AppStore) {
    val activeSyncProgress by remember(store) {
        derivedStateOf { store.historySyncProgress?.takeIf { it.active && it.syncedMessages > 0 } }
    }
    val isStopping by remember(store) {
        derivedStateOf { store.isStoppingHistorySync }
    }
    AnimatedVisibility(
        visible = activeSyncProgress != null,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
        val progress = activeSyncProgress
        if (progress != null) {
            Column {
                Spacer(modifier = Modifier.height(6.dp))
                DesktopHistorySyncBanner(
                    progress = progress,
                    isStopping = isStopping,
                    onStop = { store.stopHistorySync() },
                )
            }
        }
    }
}

@Composable
private fun RoomsAiSummaryNoticeBannerHost(store: AppStore) {
    val notices by remember(store) {
        derivedStateOf {
            AiMessageSummaryEngine.activeRoomListNotices(store.aiSummaryStatesByRoom.values)
        }
    }
    val forwardNotices by remember(store) {
        derivedStateOf {
            AiMessageSummaryEngine.activeForwardSummaryNotices(store.aiForwardSummaryStatesByKey.values)
        }
    }
    val totalActiveCount = notices.size + forwardNotices.size
    val latestRoomNotice = notices.firstOrNull()
    val latestForwardNotice = forwardNotices.firstOrNull()
    val showForwardFirst = latestForwardNotice != null &&
        (latestRoomNotice == null || latestForwardNotice.updatedAtMs >= latestRoomNotice.updatedAtMs)

    var lastRenderedRoomNotice by remember { mutableStateOf<AiSummaryRoomState?>(null) }
    var lastRenderedForwardNotice by remember { mutableStateOf<AiForwardSummaryState?>(null) }
    var lastRenderedWasForward by remember { mutableStateOf(false) }
    var lastRenderedCount by remember { mutableStateOf(0) }
    LaunchedEffect(latestRoomNotice, latestForwardNotice, totalActiveCount) {
        if (totalActiveCount > 0) {
            lastRenderedRoomNotice = latestRoomNotice
            lastRenderedForwardNotice = latestForwardNotice
            lastRenderedWasForward = showForwardFirst
            lastRenderedCount = totalActiveCount
        }
    }
    AnimatedVisibility(
        visible = totalActiveCount > 0,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
        val displayForward = if (totalActiveCount > 0) showForwardFirst else lastRenderedWasForward
        val totalCount = if (totalActiveCount > 0) totalActiveCount else lastRenderedCount
        if (displayForward) {
            val fwdNotice = latestForwardNotice ?: lastRenderedForwardNotice
            if (fwdNotice != null) {
                Column {
                    Spacer(modifier = Modifier.height(6.dp))
                    DesktopAiForwardSummaryNoticeBanner(
                        notice = fwdNotice,
                        totalNoticeCount = totalCount,
                        onOpen = {
                            store.dismissAiForwardSummaryRoomListNotice(fwdNotice.summaryKey)
                            store.openAiForwardSummaryDialog(
                                card = fwdNotice.toForwardCard(),
                                sourceRoomId = fwdNotice.sourceRoomId,
                                sourceRoomName = fwdNotice.sourceRoomName,
                                autoStart = false,
                            )
                        },
                        onDismiss = { store.dismissAiForwardSummaryRoomListNotice(fwdNotice.summaryKey) },
                    )
                }
            }
        } else {
            val notice = latestRoomNotice ?: lastRenderedRoomNotice
            if (notice != null) {
                val resolvedRoomName = remember(notice.roomId, notice.roomName, store.rooms) {
                    store.rooms.firstOrNull { it.roomId == notice.roomId }
                        ?.roomName
                        ?.takeIf { it.isNotBlank() }
                        ?: notice.roomName.ifBlank { "会话" }
                }
                Column {
                    Spacer(modifier = Modifier.height(6.dp))
                    DesktopAiSummaryNoticeBanner(
                        notice = notice,
                        roomName = resolvedRoomName,
                        totalNoticeCount = totalCount,
                        onOpen = {
                            val alreadySelected = store.selectedRoomId == notice.roomId
                            store.dismissAiSummaryRoomListNotice(notice.roomId)
                            store.openRoom(notice.roomId)
                            if (alreadySelected) {
                                store.requestOpenAiSummaryDialog(notice.roomId)
                            }
                        },
                        onDismiss = { store.dismissAiSummaryRoomListNotice(notice.roomId) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopAiForwardSummaryNoticeBanner(
    notice: AiForwardSummaryState,
    totalNoticeCount: Int,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    var closeHovered by remember { mutableStateOf(false) }
    val isFailed = notice.phase == AiSummaryTaskPhase.FAILED
    val accent = if (isFailed) Color(0xFFE53935) else liuli.brand
    val titleLabel = notice.title.ifBlank { "聊天记录" }
    val title = if (isFailed) {
        "转发「$titleLabel」总结失败"
    } else {
        "转发「$titleLabel」总结已完成"
    }
    val detail = if (isFailed) {
        notice.errorMessage?.ifBlank { null } ?: "点击查看原因"
    } else if (notice.messageCount > 0) {
        buildString {
            append("${notice.messageCount} 条")
            if (notice.nestedForwardCount > 0) append(" · ${notice.nestedForwardCount} 嵌套")
            append(" · 点击查看总结")
        }
    } else {
        "合并转发总结 · 点击查看"
    }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(shape)
            .background(accent.copy(alpha = if (hovered) 0.17f else 0.11f))
            .border(1.dp, accent.copy(alpha = if (hovered) 0.42f else 0.26f), shape)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onOpen)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isFailed) "!" else "✦",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isFailed) accent else liuli.onGlass,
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
        if (totalNoticeCount > 1) {
            Text(
                text = "+${totalNoticeCount - 1}",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        Text(
            text = "查看",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            modifier = Modifier
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
        )
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (closeHovered) liuli.onGlass.copy(alpha = 0.12f) else Color.Transparent)
                .onPointerEvent(PointerEventType.Enter) { closeHovered = true }
                .onPointerEvent(PointerEventType.Exit) { closeHovered = false }
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Close,
                contentDescription = "忽略通知",
                tint = liuli.onGlassSecondary,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopAiSummaryNoticeBanner(
    notice: AiSummaryRoomState,
    roomName: String,
    totalNoticeCount: Int,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    var closeHovered by remember { mutableStateOf(false) }
    val isFailed = notice.phase == AiSummaryTaskPhase.FAILED
    val accent = if (isFailed) Color(0xFFE53935) else liuli.brand
    val title = if (isFailed) {
        "「$roomName」总结失败"
    } else {
        "「$roomName」消息总结已完成"
    }
    val detail = if (isFailed) {
        notice.errorMessage?.ifBlank { null } ?: "点击直达聊天查看原因"
    } else if (notice.messageCount > 0) {
        "${notice.range.label} · ${notice.messageCount} 条 · 点击直达聊天"
    } else {
        "${notice.range.label} · 点击直达聊天"
    }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(shape)
            .background(accent.copy(alpha = if (hovered) 0.17f else 0.11f))
            .border(1.dp, accent.copy(alpha = if (hovered) 0.42f else 0.26f), shape)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onOpen)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isFailed) "!" else "✦",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isFailed) accent else liuli.onGlass,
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
        if (totalNoticeCount > 1) {
            Text(
                text = "+${totalNoticeCount - 1}",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        Text(
            text = "直达",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            modifier = Modifier
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
        )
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
private fun RoomsActiveFilterChipHost(store: AppStore) {
    val selectedFilter = store.selectedFilter
    if (selectedFilter == "全部") return
    val liuli = LocalLiuliPalette.current
    Spacer(modifier = Modifier.height(6.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoomBadgeShape)
            .background(liuli.brand.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "分组：$selectedFilter",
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

@Composable
private fun BoxScope.RoomsNotificationBannerOverlay(
    store: AppStore,
    entries: List<RoomListEntry>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onJumpToEntry: (entryKey: String, targetLazyIndex: Int) -> Unit,
) {
    val visibleEntryRange by remember(listState, entries.size) {
        derivedStateOf {
            val info = listState.layoutInfo
            val items = info.visibleItemsInfo
            computeVisibleRoomEntryRange(
                visibleItemCount = items.size,
                viewportStartOffset = info.viewportStartOffset,
                viewportEndOffset = info.viewportEndOffset,
                entryStartLazyIndex = ROOMS_ENTRY_START_LAZY_INDEX,
                entryCount = entries.size,
                indexAt = { items[it].index },
                offsetAt = { items[it].offset },
                sizeAt = { items[it].size },
            )
        }
    }
    val selectedFilter = store.selectedFilter
    val roomQuery = store.roomQuery
    val prefsState = store.prefsState
    val notificationMode = store.effectiveNotificationMode
    val notificationTracker = remember(store, selectedFilter) { RoomListNotificationTracker() }
    var trackerRevision by remember(store, selectedFilter) { mutableStateOf(0) }
    LaunchedEffect(entries, prefsState, notificationMode, visibleEntryRange, roomQuery, notificationTracker) {
        if (notificationTracker.observe(entries, prefsState, visibleEntryRange, roomQuery.isNotBlank(), notificationMode)) {
            trackerRevision += 1
        }
    }
    val notificationBanner = remember(
        entries,
        prefsState,
        notificationMode,
        visibleEntryRange,
        roomQuery,
        trackerRevision,
        notificationTracker,
    ) {
        notificationTracker.resolve(entries, prefsState, visibleEntryRange, roomQuery.isNotBlank(), notificationMode)
    }
    val topBanner = notificationBanner?.takeIf { it.direction == RoomBannerDirection.UP }
    val bottomBanner = notificationBanner?.takeIf { it.direction == RoomBannerDirection.DOWN }
    var lastTopBanner by remember { mutableStateOf<RoomListNotificationBanner?>(null) }
    var lastBottomBanner by remember { mutableStateOf<RoomListNotificationBanner?>(null) }
    LaunchedEffect(topBanner) {
        if (topBanner != null) lastTopBanner = topBanner
    }
    LaunchedEffect(bottomBanner) {
        if (bottomBanner != null) lastBottomBanner = bottomBanner
    }

    AnimatedVisibility(
        visible = topBanner != null,
        enter = fadeIn(tween(160)) + slideInVertically(tween(180)) { -it / 2 },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 2 },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 6.dp, start = 10.dp, end = 10.dp),
    ) {
        val shownBanner = topBanner ?: lastTopBanner
        if (shownBanner != null) {
            RoomNotificationJumpBanner(
                banner = shownBanner,
                onJump = {
                    if (entries.isNotEmpty()) {
                        val entryIdx = entries.indexOfFirst { it.key == shownBanner.targetEntryKey }
                            .takeIf { it >= 0 } ?: shownBanner.targetIndex
                        val targetLazyIdx = computeRoomBannerJumpLazyIndex(
                            targetEntryIndex = entryIdx,
                            entryCount = entries.size,
                            direction = shownBanner.direction,
                            offscreenRoomCount = shownBanner.offscreenRoomCount,
                            entryStartLazyIndex = ROOMS_ENTRY_START_LAZY_INDEX,
                        )
                        onJumpToEntry(shownBanner.targetEntryKey, targetLazyIdx)
                    }
                },
                onDismiss = {
                    notificationTracker.dismiss(shownBanner)
                    trackerRevision += 1
                },
            )
        }
    }

    AnimatedVisibility(
        visible = bottomBanner != null,
        enter = fadeIn(tween(160)) + slideInVertically(tween(180)) { it / 2 },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 2 },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 8.dp, start = 10.dp, end = 10.dp),
    ) {
        val shownBanner = bottomBanner ?: lastBottomBanner
        if (shownBanner != null) {
            RoomNotificationJumpBanner(
                banner = shownBanner,
                onJump = {
                    if (entries.isNotEmpty()) {
                        val entryIdx = entries.indexOfFirst { it.key == shownBanner.targetEntryKey }
                            .takeIf { it >= 0 } ?: shownBanner.targetIndex
                        val targetLazyIdx = computeRoomBannerJumpLazyIndex(
                            targetEntryIndex = entryIdx,
                            entryCount = entries.size,
                            direction = shownBanner.direction,
                            offscreenRoomCount = shownBanner.offscreenRoomCount,
                            entryStartLazyIndex = ROOMS_ENTRY_START_LAZY_INDEX,
                        )
                        onJumpToEntry(shownBanner.targetEntryKey, targetLazyIdx)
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

@Composable
private fun RoomsEmptyPlaceholder(
    store: AppStore,
    onOpenBridgeConfig: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val isInitialCacheLoading = store.isInitialCacheLoading
    val sessionState = store.sessionState
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (isInitialCacheLoading) "正在加载缓存…" else "暂无匹配会话",
                fontSize = 13.sp,
                color = liuli.onGlassSecondary,
            )
            if (sessionState !is BridgeSessionState.Connected) {
                TextButton(
                    text = if (sessionState is BridgeSessionState.NeedSetup) "登录 QQ" else "配置 Bifröst",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        if (sessionState is BridgeSessionState.NeedSetup) {
                            store.openLoginDialog()
                        } else {
                            onOpenBridgeConfig()
                        }
                    },
                )
            }
        }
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
    val badgeShape = if (avatarAccount != null) CircleShape else RoomBadgeShape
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
                        .clip(RoomConnectionDotShape)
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
    isStopping: Boolean = false,
    onStop: () -> Unit = {},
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
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isStopping, onClick = onStop),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "停止拉取历史",
                    tint = if (isStopping) {
                        liuli.onGlassSecondary.copy(alpha = 0.45f)
                    } else {
                        liuli.onGlassSecondary
                    },
                    modifier = Modifier.size(13.dp),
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
    val spinAngleState: State<Float>? = if (spinning) {
        val transition = rememberInfiniteTransition(label = "header_tool_spin")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "header_tool_spin_angle",
        )
    } else {
        null
    }
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoomHeaderToolShape)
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
                .graphicsLayer { rotationZ = spinAngleState?.value ?: 0f },
        )
    }
}

@Composable
private fun RoomContextMenuRow(
    room: Room,
    store: AppStore,
    indented: Boolean = false,
    highlighted: Boolean = false,
    acceptDrop: Boolean = true,
    is24Hour: Boolean = true,
    nowEpochMs: Long = System.currentTimeMillis(),
    onSelect: () -> Unit,
    onEditRemark: () -> Unit,
    onOpenGroupManager: () -> Unit,
) {
    val selected by remember(store, room.roomId) {
        derivedStateOf { store.selectedRoomId == room.roomId }
    }
    val isRoomMuted by remember(store, room.priority, room.notifyMode, room.isGroup) {
        derivedStateOf {
            room.isMutedIn(
                mode = store.effectiveNotificationMode,
                notifyPriority = store.prefsState.notifyPriority,
            )
        }
    }

    ContextMenuArea(
        items = {
            buildList {
                if (AiAssistantIds.isAiAssistantRoom(room.roomId)) {
                    add(
                        LiuliContextMenuItem(
                            label = if (room.isPinned) "取消置顶" else "置顶会话",
                            icon = if (room.isPinned) MiuixIcons.Unpin else MiuixIcons.Pin,
                        ) { store.togglePinRoom(room.roomId) },
                    )
                    if (room.unreadCount > 0) {
                        add(
                            LiuliContextMenuItem(
                                label = "标为已读",
                                icon = MiuixIcons.Ok,
                            ) { store.markRoomRead(room.roomId) },
                        )
                    }
                    val muted = store.aiAssistantProfile.muted
                    add(
                        LiuliContextMenuItem(
                            label = if (muted) "取消免打扰" else "开启免打扰",
                            icon = if (muted) MiuixIcons.VolumeUp else MiuixIcons.VolumeOff,
                            dividerBefore = true,
                        ) { store.updateAiAssistantProfile { it.copy(muted = !it.muted) } },
                    )
                    add(
                        LiuliContextMenuItem(
                            label = "开启新对话",
                            icon = MiuixIcons.Refresh,
                            dividerBefore = true,
                        ) {
                            store.insertAiAssistantContextDivider()
                            store.emitLocalToast("已开启新对话")
                        },
                    )
                    add(
                        LiuliContextMenuItem(
                            label = "关闭内置 AI 助手",
                            icon = MiuixIcons.Hide,
                            dividerBefore = true,
                            isDanger = true,
                        ) { store.setAiAssistantEnabled(false) },
                    )
                    return@buildList
                }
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
                val isFetchingRoomCloud = room.roomId in store.fetchingCloudHistoryRoomIds
                val isStoppingRoomCloud = room.roomId in store.stoppingCloudHistoryRoomIds
                add(
                    LiuliContextMenuItem(
                        label = when {
                            isStoppingRoomCloud -> "正在停止拉取…"
                            isFetchingRoomCloud -> "取消拉取云端历史"
                            else -> "拉取云端历史消息"
                        },
                        icon = if (isFetchingRoomCloud) MiuixIcons.Close else MiuixIcons.Refresh,
                    ) {
                        if (isFetchingRoomCloud) {
                            if (!isStoppingRoomCloud) store.stopRoomCloudHistory(room.roomId)
                        } else {
                            store.fetchRoomCloudHistory(room.roomId, CloudHistoryFetchMode.LATEST)
                        }
                    },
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
        },
    ) {
        val draftPreview by remember(store, room.roomId) {
            derivedStateOf { formatDraftRoomPreviewBody(store.draftRecordFor(room.roomId)) }
        }
        val voiceState by store.voiceCallController.state.collectAsState()
        val ongoingVoiceCount = if (room.isGroup && room.roomId < 0L) {
            voiceState.groupCallStatuses[-room.roomId]?.takeIf { it.active && it.memberCount > 0 }?.memberCount ?: 0
        } else {
            0
        }
        val joinedHereVoice = room.isGroup && room.roomId < 0L &&
            voiceState.callKind == VoiceCallKind.GROUP &&
            voiceState.groupCode == -room.roomId &&
            voiceState.phase != VoiceCallPhase.IDLE &&
            voiceState.phase != VoiceCallPhase.ENDED
        RoomItemRow(
            room = room,
            draftPreview = draftPreview,
            selected = selected,
            isMuted = isRoomMuted,
            indented = indented,
            highlighted = highlighted,
            acceptDrop = acceptDrop,
            is24Hour = is24Hour,
            nowEpochMs = nowEpochMs,
            ongoingVoiceCount = if (ongoingVoiceCount > 0) ongoingVoiceCount else if (joinedHereVoice) 1 else 0,
            joinedHereVoice = joinedHereVoice,
            onClick = onSelect,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun RoomItemRow(
    room: Room,
    draftPreview: String? = null,
    selected: Boolean,
    isMuted: Boolean,
    indented: Boolean = false,
    highlighted: Boolean = false,
    acceptDrop: Boolean = true,
    is24Hour: Boolean = true,
    nowEpochMs: Long = System.currentTimeMillis(),
    ongoingVoiceCount: Int = 0,
    joinedHereVoice: Boolean = false,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val dragController = LocalDesktopDragController.current
    val isDragTargetHovered by remember(dragController, room.roomId, acceptDrop) {
        derivedStateOf { acceptDrop && dragController?.hoveredRoomDropTarget?.roomId == room.roomId }
    }
    var hovered by remember { mutableStateOf(false) }
    val highlightAlphaState = animateFloatAsState(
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
            .clip(RoomRowShape)
            .background(rowBg)
            .then(
                if (isDragTargetHovered) {
                    Modifier.border(2.dp, liuli.brand, RoomRowShape)
                } else {
                    Modifier
                },
            )
            .roomRowHighlightDraw(highlightAlphaState, liuli.brand, selected)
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
                .clip(RoomSelectionBarShape)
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
                if (ongoingVoiceCount > 0 || joinedHereVoice) {
                    VoiceGroupListBadge(
                        memberCount = ongoingVoiceCount.coerceAtLeast(1),
                        joinedHere = joinedHereVoice,
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!draftPreview.isNullOrBlank()) {
                    Text(
                        text = "[草稿]",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = liuli.mentionAtMeFg,
                    )
                    Text(
                        text = draftPreview,
                        fontSize = 12.sp,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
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
                    val previewText = remember(
                        room.isGroup,
                        room.lastMessage.username,
                        room.lastMessage.content,
                        textOptions,
                    ) {
                        formatRoomPreviewTextCached(
                            isGroup = room.isGroup,
                            username = room.lastMessage.username,
                            content = room.lastMessage.content,
                            textOptions = textOptions,
                        )
                    }
                    Text(
                        text = previewText,
                        fontSize = 12.sp,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
                        .clip(RoomBadgeShape)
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
            LaunchedEffect(assistantListState) {
                snapshotFlow {
                    Triple(
                        assistantListState.isScrollInProgress,
                        assistantListState.firstVisibleItemIndex,
                        assistantListState.firstVisibleItemScrollOffset,
                    )
                }
                    .distinctUntilChanged()
                    .collect { (scrolling, firstIndex, firstOffset) ->
                        if (!scrolling &&
                            firstIndex == ROOMS_ENTRY_START_LAZY_INDEX &&
                            firstOffset == 0 &&
                            assistantListState.layoutInfo.totalItemsCount > ROOMS_ENTRY_START_LAZY_INDEX
                        ) {
                            assistantListState.scrollToItem(0, 0)
                        }
                    }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = assistantListState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item(
                        key = GROUP_ASSISTANT_TOP_ANCHOR_KEY,
                        contentType = GROUP_ASSISTANT_TOP_ANCHOR_KEY,
                    ) {
                        Spacer(modifier = Modifier.height(0.dp))
                    }
                    items(
                        items = assistantRooms,
                        key = { "assistant_page_${it.roomId}" },
                        contentType = { "assistant_conversation" },
                    ) { room ->
                        val onSelectRoom = remember(store, room.roomId) {
                            { store.openRoom(room.roomId) }
                        }
                        val onEditRoomRemark = remember(room) {
                            { onEditRemark(room) }
                        }
                        RoomContextMenuRow(
                            room = room,
                            store = store,
                            acceptDrop = true,
                            is24Hour = is24Hour,
                            nowEpochMs = nowEpochMs,
                            onSelect = onSelectRoom,
                            onEditRemark = onEditRoomRemark,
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
    val highlightAlphaState = animateFloatAsState(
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
            .clip(RoomRowShape)
            .background(if (hovered) liuli.brand.copy(alpha = 0.08f) else Color.Transparent)
            .roomRowHighlightDraw(highlightAlphaState, liuli.brand, selected = false)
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

private fun Modifier.roomRowHighlightDraw(
    highlightAlphaState: State<Float>,
    brand: Color,
    selected: Boolean,
): Modifier = this.drawWithContent {
    val highlightAlpha = highlightAlphaState.value
    if (highlightAlpha > 0.01f && !selected) {
        val radiusPx = 12.dp.toPx()
        drawRoundRect(
            color = brand.copy(alpha = 0.12f * highlightAlpha),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
        )
    }
    drawContent()
    if (highlightAlpha > 0.01f) {
        val strokePx = 1.5.dp.toPx()
        val halfStroke = strokePx * 0.5f
        val radiusPx = (12.dp.toPx() - halfStroke).coerceAtLeast(0f)
        drawRoundRect(
            color = brand.copy(alpha = 0.72f * highlightAlpha),
            topLeft = Offset(halfStroke, halfStroke),
            size = Size(
                width = (size.width - strokePx).coerceAtLeast(0f),
                height = (size.height - strokePx).coerceAtLeast(0f),
            ),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = strokePx),
        )
    }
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
    val shape = CircleShape
    val accent = if (banner.hasMentionMe) liuli.mentionAtMeFg else liuli.brand
    // 单层玻璃铁律：外层 GlassPanel 已采样背景，这里仅用合成实色，不再挂 drawBackdrop
    val bg = if (banner.hasMentionMe) {
        liuli.mentionAtMeBg
            .copy(alpha = if (hovered) 0.98f else 0.94f)
            .compositeOver(liuli.acrylicElevated.copy(alpha = 0.96f))
    } else {
        liuli.brand
            .copy(alpha = if (hovered) 0.24f else 0.16f)
            .compositeOver(liuli.acrylicElevated.copy(alpha = 0.96f))
    }

    Row(
        modifier = Modifier
            .shadow(6.dp, shape)
            .clip(shape)
            .background(bg)
            .border(1.dp, accent.copy(alpha = if (hovered) 0.55f else 0.35f), shape)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onJump)
            .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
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
            modifier = Modifier.weight(1f, fill = false),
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

private val DESKTOP_SEARCH_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/dd HH:mm")

private fun formatDesktopSearchMessageTime(epochMs: Long, date: String, timestamp: String): String {
    if (epochMs > 0L) {
        val normalized = if (epochMs < 10_000_000_000L) epochMs * 1000L else epochMs
        return Instant.ofEpochMilli(normalized)
            .atZone(ZoneId.systemDefault())
            .format(DESKTOP_SEARCH_TIME_FORMATTER)
    }
    return listOf(date, timestamp).filter { it.isNotBlank() }.joinToString(" ")
}

private fun buildDesktopSearchHighlightedText(
    source: String,
    keyword: String,
    highlightColor: Color,
    highlightBackground: Color = Color.Transparent,
): AnnotatedString {
    val cleanKw = keyword.trim()
    if (cleanKw.isEmpty()) return AnnotatedString(source)
    val lowerSrc = source.lowercase()
    val lowerKw = cleanKw.lowercase()
    return buildAnnotatedString {
        var cursor = 0
        while (cursor < source.length) {
            val idx = lowerSrc.indexOf(lowerKw, startIndex = cursor)
            if (idx < 0) {
                append(source.substring(cursor))
                break
            }
            if (idx > cursor) {
                append(source.substring(cursor, idx))
            }
            val end = (idx + cleanKw.length).coerceAtMost(source.length)
            withStyle(
                SpanStyle(
                    color = highlightColor,
                    fontWeight = FontWeight.Bold,
                    background = highlightBackground,
                ),
            ) {
                append(source.substring(idx, end))
            }
            cursor = end
        }
    }
}

@Composable
private fun DesktopRoomsSearchResultsList(
    store: AppStore,
    searchResults: RoomListSearchResults,
    activeKeyword: String,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val searchListState = rememberLazyListState()
    var selectedMessageGroup by remember { mutableStateOf<RoomMessageSearchGroup?>(null) }
    LaunchedEffect(activeKeyword) {
        searchListState.scrollToItem(0)
        selectedMessageGroup = null
    }
    val messageGroups = store.chatListSearchMessageGroups
    val matchedContacts = searchResults.contacts
    val matchedGroups = searchResults.groups

    // 滚动至底部自动加载更多会话分组（无按钮）
    LaunchedEffect(searchListState, store.chatListSearchMessagesHasMore) {
        if (!store.chatListSearchMessagesHasMore) return@LaunchedEffect
        snapshotFlow {
            val info = searchListState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            if (total > 0 && lastVisible >= total - 4) total else -1
        }
            .distinctUntilChanged()
            .collect { triggerTotal ->
                if (triggerTotal > 0) {
                    store.loadMoreChatListMessageGroups()
                }
            }
    }

    Box(modifier = modifier) {
        LazyColumn(
            state = searchListState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (matchedContacts.isNotEmpty()) {
                item(key = "desktop_search_contacts_header", contentType = "search_header") {
                    DesktopSearchSectionHeader(
                        title = "联系人",
                        count = matchedContacts.size,
                    )
                }
                items(
                    items = matchedContacts,
                    key = { it.key },
                    contentType = { "search_contact" },
                ) { entry ->
                    DesktopRoomSearchEntryRow(
                        entry = entry,
                        activeKeyword = activeKeyword,
                        selected = store.selectedRoomId == entry.id,
                        onClick = {
                            val existingRoom = entry.room
                            val contactItem = entry.contact
                            when {
                                existingRoom != null -> store.openRoom(existingRoom.roomId)
                                contactItem != null -> store.openContact(contactItem)
                            }
                        },
                    )
                }
            }

            if (matchedGroups.isNotEmpty()) {
                item(key = "desktop_search_groups_header", contentType = "search_header") {
                    DesktopSearchSectionHeader(
                        title = "群聊",
                        count = matchedGroups.size,
                        topPadding = if (matchedContacts.isNotEmpty()) 8.dp else 2.dp,
                    )
                }
                items(
                    items = matchedGroups,
                    key = { it.key },
                    contentType = { "search_group" },
                ) { entry ->
                    DesktopRoomSearchEntryRow(
                        entry = entry,
                        activeKeyword = activeKeyword,
                        selected = store.selectedRoomId == entry.id,
                        onClick = {
                            val existingRoom = entry.room
                            val contactItem = entry.contact
                            when {
                                existingRoom != null -> store.openRoom(existingRoom.roomId)
                                contactItem != null -> store.openContact(contactItem)
                            }
                        },
                    )
                }
            }

            item(key = "desktop_search_messages_header", contentType = "search_header") {
                DesktopSearchSectionHeader(
                    title = "聊天记录",
                    count = messageGroups.size.takeIf { it > 0 },
                    topPadding = if (matchedContacts.isNotEmpty() || matchedGroups.isNotEmpty()) 8.dp else 2.dp,
                )
            }

            when {
                store.isChatListSearchingMessages && messageGroups.isEmpty() -> {
                    item(key = "desktop_search_messages_loading", contentType = "search_status") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "正在检索聊天记录…",
                                fontSize = 12.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                    }
                }
                messageGroups.isEmpty() -> {
                    item(key = "desktop_search_messages_empty", contentType = "search_status") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "未找到匹配的历史消息",
                                fontSize = 12.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                    }
                }
                else -> {
                    items(
                        items = messageGroups,
                        key = { it.key },
                        contentType = { "search_message_group" },
                    ) { group ->
                        DesktopRoomSearchMessageGroupRow(
                            group = group,
                            onClick = { selectedMessageGroup = group },
                        )
                    }
                    if (store.isChatListLoadingMoreGroups) {
                        item(key = "desktop_search_messages_loading_more", contentType = "search_status") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "正在加载更多会话记录…",
                                    fontSize = 11.5.sp,
                                    color = liuli.onGlassSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
        DesktopVerticalScrollbarOverlay(listState = searchListState)
    }

    selectedMessageGroup?.let { group ->
        DesktopRoomSearchMessagesDetailDialog(
            store = store,
            group = group,
            keyword = activeKeyword,
            onJumpToMessage = { msg ->
                selectedMessageGroup = null
                store.openRoomAndJumpToMessage(msg.roomId, msg.id, group.roomName)
            },
            onOpenRoomDirect = {
                selectedMessageGroup = null
                store.openRoom(group.roomId)
            },
            onDismiss = { selectedMessageGroup = null },
        )
    }
}

@Composable
private fun DesktopSearchSectionHeader(
    title: String,
    count: Int? = null,
    topPadding: androidx.compose.ui.unit.Dp = 2.dp,
) {
    val liuli = LocalLiuliPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = topPadding, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = liuli.onGlassSecondary,
        )
        if (count != null) {
            Text(
                text = count.toString(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = liuli.brand,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopRoomSearchEntryRow(
    entry: RoomListSearchEntry,
    activeKeyword: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    var hovered by remember { mutableStateOf(false) }
    val bgColor = when {
        selected -> liuli.selectedContainer
        hovered -> liuli.hoverOverlay
        else -> Color.Transparent
    }
    val titleColor = if (selected) liuli.onSelectedContainer else liuli.onGlass
    val subtitleColor = if (selected) liuli.onSelectedContainer.copy(alpha = 0.78f) else liuli.onGlassSecondary
    val annotatedTitle = remember(entry.displayName, activeKeyword, liuli.brand) {
        buildDesktopSearchHighlightedText(entry.displayName, activeKeyword, liuli.brand)
    }
    val annotatedSubtitle = remember(entry.subtitle, activeKeyword, liuli.brand) {
        buildDesktopSearchHighlightedText(entry.subtitle, activeKeyword, liuli.brand)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoomRowShape)
            .background(bgColor)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ChatAvatar(
            id = entry.id,
            name = entry.displayName,
            isGroup = entry.isGroup,
            size = 38.dp,
            online = entry.online,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = annotatedTitle,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = annotatedSubtitle,
                    fontSize = 11.5.sp,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (entry.unreadCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(chatColors.unreadBadge)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (entry.unreadCount > 99) "99+" else entry.unreadCount.toString(),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = chatColors.onUnreadBadge,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopRoomSearchMessageGroupRow(
    group: RoomMessageSearchGroup,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val latest = group.latestMessage
    val timeLabel = remember(group.latestTime, latest?.date, latest?.timestamp) {
        formatDesktopSearchMessageTime(group.latestTime, latest?.date.orEmpty(), latest?.timestamp.orEmpty())
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoomRowShape)
            .background(if (hovered) liuli.hoverOverlay else Color.Transparent)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatAvatar(
            id = group.roomId,
            name = group.roomName,
            isGroup = group.isGroup,
            size = 38.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = group.roomName,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlass,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (timeLabel.isNotBlank()) {
                    Text(
                        text = timeLabel,
                        fontSize = 10.5.sp,
                        color = liuli.onGlassSecondary,
                        maxLines = 1,
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = group.formatSummaryText(),
                fontSize = 11.5.sp,
                color = liuli.onGlassSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = MiuixIcons.ChevronForward,
            contentDescription = "查看该会话聊天记录",
            tint = liuli.onGlassSecondary.copy(alpha = 0.72f),
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun DesktopRoomSearchMessagesDetailDialog(
    store: AppStore,
    group: RoomMessageSearchGroup,
    keyword: String,
    onJumpToMessage: (Message) -> Unit,
    onOpenRoomDirect: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var allMessages by remember(group.roomId, keyword) { mutableStateOf(group.messages) }
    var visibleLimit by remember(group.roomId, keyword) { mutableStateOf(30) }
    var totalCount by remember(group.roomId, keyword) { mutableStateOf(group.matchCount) }
    var isCountExact by remember(group.roomId, keyword) { mutableStateOf(group.isCountExact) }
    var isResolvingDetail by remember(group.roomId, keyword) { mutableStateOf(true) }
    var isLoadingMore by remember(group.roomId, keyword) { mutableStateOf(false) }
    var hasMoreRemote by remember(group.roomId, keyword) { mutableStateOf(false) }
    var fetchedOffset by remember(group.roomId, keyword) { mutableStateOf(0) }
    var lastFetchedMessage by remember(group.roomId, keyword) { mutableStateOf<Message?>(null) }

    LaunchedEffect(group.roomId, keyword) {
        isResolvingDetail = true
        val snapshot = store.resolveRoomSearchMessagesDetail(
            roomId = group.roomId,
            keyword = keyword,
            fallbackInitialMessages = group.messages,
        )
        allMessages = snapshot.messages
        totalCount = maxOf(snapshot.totalCount, snapshot.messages.size)
        isCountExact = snapshot.isCountExact
        hasMoreRemote = snapshot.hasMoreRemote
        fetchedOffset = snapshot.fetchedOffset
        lastFetchedMessage = snapshot.lastFetchedMessage
        isResolvingDetail = false
    }

    val displayedMessages = remember(allMessages, visibleLimit) {
        if (allMessages.size <= visibleLimit) allMessages else allMessages.subList(0, visibleLimit)
    }
    val hasMoreLocalChunk = displayedMessages.size < allMessages.size

    val subtitle = remember(keyword, totalCount, isCountExact, isResolvingDetail) {
        val countText = when {
            isCountExact -> "共 $totalCount 条相关聊天记录"
            isResolvingDetail -> "正在统计总数…"
            else -> "共 $totalCount+ 条相关聊天记录"
        }
        if (keyword.isNotBlank()) "关键词「$keyword」· $countText" else countText
    }

    DesktopModalDialog(
        title = group.roomName,
        subtitle = subtitle,
        onDismiss = onDismiss,
        width = 580.dp,
        maxHeight = 640.dp,
        footer = {
            if (store.rooms.any { it.roomId == group.roomId }) {
                TextButton(
                    text = "进入会话",
                    onClick = onOpenRoomDirect,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        },
    ) {
        if (displayedMessages.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isResolvingDetail) "正在检索该会话聊天记录…" else "未找到匹配的历史消息",
                    fontSize = 13.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        } else {
            val detailListState = rememberLazyListState()
            LaunchedEffect(detailListState, hasMoreLocalChunk, hasMoreRemote, isResolvingDetail) {
                snapshotFlow {
                    val info = detailListState.layoutInfo
                    val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                    val total = info.totalItemsCount
                    if (total > 0 && lastVisible >= total - 6) total else -1
                }
                    .distinctUntilChanged()
                    .collect { triggerTotal ->
                        if (triggerTotal < 0) return@collect
                        if (displayedMessages.size < allMessages.size) {
                            visibleLimit += 30
                        } else if (hasMoreRemote && !isLoadingMore && !isResolvingDetail) {
                            isLoadingMore = true
                            val tail = lastFetchedMessage
                            val cursor = tail?.takeIf { it.time != 0L }?.let {
                                MessageSearchCursor(
                                    time = it.time,
                                    id = it.id,
                                    roomId = group.roomId,
                                    offset = fetchedOffset,
                                )
                            }
                            val res = store.fetchRoomSearchMessagesPage(
                                roomId = group.roomId,
                                keyword = keyword,
                                cursor = cursor,
                                offset = fetchedOffset,
                            )
                            res.onSuccess { (page, more) ->
                                val prevSize = allMessages.size
                                val merged = RoomListSearchEngine.mergeRoomMessages(allMessages, page)
                                allMessages = merged
                                visibleLimit = maxOf(visibleLimit + 30, merged.size)
                                fetchedOffset += page.size
                                if (page.isNotEmpty()) {
                                    lastFetchedMessage = page.last()
                                }
                                val exhausted = !more || merged.size == prevSize
                                hasMoreRemote = !exhausted
                                if (exhausted && !isCountExact) {
                                    totalCount = merged.size
                                    isCountExact = true
                                } else if (merged.size > totalCount) {
                                    totalCount = merged.size
                                }
                            }
                            isLoadingMore = false
                        }
                    }
            }
            Box(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                LazyColumn(
                    state = detailListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(
                        items = displayedMessages,
                        key = { index, msg ->
                            if (msg.id.isNotBlank()) {
                                "desktop_room_detail_${msg.roomId}_${msg.id}"
                            } else {
                                "desktop_room_detail_blank_${index}_${msg.roomId}_${msg.time}"
                            }
                        },
                        contentType = { _, _ -> "room_detail_message" },
                    ) { _, msg ->
                        DesktopRoomSearchDetailMessageRow(
                            msg = msg,
                            activeKeyword = keyword,
                            onClick = { onJumpToMessage(msg) },
                        )
                    }
                    if (isLoadingMore || (isResolvingDetail && displayedMessages.isNotEmpty())) {
                        item(key = "desktop_room_detail_loading_more", contentType = "loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "正在加载更多聊天记录…",
                                    fontSize = 11.5.sp,
                                    color = liuli.onGlassSecondary,
                                )
                            }
                        }
                    }
                }
                DesktopVerticalScrollbarOverlay(listState = detailListState)
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopRoomSearchDetailMessageRow(
    msg: Message,
    activeKeyword: String,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val textOptions = LocalChatTextDisplayOptions.current
    var hovered by remember { mutableStateOf(false) }
    val previewText = remember(msg.id, msg.content, msg.code, msg.isMarkdown, msg.files, textOptions) {
        MessageTextPostProcessor.processPlainPreviewText(
            MessageFormatter.toPlainPreviewText(msg.content, msg.code, msg.isMarkdown),
            textOptions,
        ).trim().ifBlank {
            when {
                msg.files.any { it.isImage } -> "[图片]"
                msg.files.any { it.isAudio } -> "[语音]"
                msg.files.any { it.isVideo } -> "[视频]"
                msg.files.isNotEmpty() -> "[文件]"
                else -> "[消息]"
            }
        }
    }
    val highlightedPreview = remember(previewText, activeKeyword, liuli.brand) {
        buildDesktopSearchHighlightedText(
            source = previewText,
            keyword = activeKeyword,
            highlightColor = liuli.brand,
            highlightBackground = liuli.brand.copy(alpha = 0.16f),
        )
    }
    val timeLabel = remember(msg.time, msg.date, msg.timestamp) {
        formatDesktopSearchMessageTime(msg.time, msg.date, msg.timestamp)
    }
    val senderLabel = msg.username.ifBlank { msg.senderId.toString() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (hovered) liuli.hoverOverlay else liuli.surfaceCardSubtle)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        ChatAvatar(
            id = msg.senderId,
            name = senderLabel,
            isGroup = false,
            size = 34.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = senderLabel,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = liuli.onGlass,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (timeLabel.isNotBlank()) {
                    Text(
                        text = timeLabel,
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                        maxLines = 1,
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = highlightedPreview,
                fontSize = 12.5.sp,
                color = liuli.onGlass,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
