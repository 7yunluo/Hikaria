// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.ZoneId
import java.time.ZonedDateTime
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiForwardSummaryState
import im.yunluo7.hikaria.ai.AiMessageSummaryEngine
import im.yunluo7.hikaria.ai.AiSummaryRoomState
import im.yunluo7.hikaria.ai.AiSummaryTaskPhase
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.RoomListSearchEngine
import im.yunluo7.hikaria.data.RoomListSearchEntry
import im.yunluo7.hikaria.data.RoomListSearchResults
import im.yunluo7.hikaria.data.RoomMessageSearchGroup
import im.yunluo7.hikaria.data.UserSearchCandidate
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.data.formatDraftRoomPreviewBody
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.ConnectionState
import im.yunluo7.hikaria.model.HistorySyncProgress
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageSearchCursor
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SearchTimeRange
import im.yunluo7.hikaria.protocol.CloudHistoryFetchMode
import androidx.compose.runtime.collectAsState
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.voice.VoiceGroupListBadge
import im.yunluo7.hikaria.ui.voice.VoiceRoomsPinnedSection
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.CollapsibleTopBar
import im.yunluo7.hikaria.ui.components.GlassCard
import im.yunluo7.hikaria.ui.components.GlassSearchField
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.GroupedListRowContainer
import im.yunluo7.hikaria.ui.components.NonBlockingPullToRefresh
import im.yunluo7.hikaria.ui.components.TitleCollapse
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Immutable
internal sealed interface RoomListEntry {
    val sortPinned: Boolean
    val sortUtime: Long
    val key: String

    @Immutable
    data class Conversation(val room: Room) : RoomListEntry {
        override val sortPinned: Boolean get() = room.isPinned
        override val sortUtime: Long get() = room.utime
        override val key: String get() = "room_${room.roomId}"
    }

    @Immutable
    data class GroupAssistant(
        val rooms: List<Room>,
        val latestRoom: Room?,
        val totalUnread: Int,
        val hasMentionMe: Boolean,
        val hasMentionAll: Boolean,
    ) : RoomListEntry {
        override val sortPinned: Boolean get() = false
        override val sortUtime: Long get() = latestRoom?.utime ?: 0L
        override val key: String get() = "group_assistant_entry"
    }
}

internal fun computeRoomsEntryStartLazyIndex(
    showQqOfflineBanner: Boolean,
    showHistorySyncBanner: Boolean,
    showVoicePinnedSection: Boolean = false,
    showAiSummaryNoticeBanner: Boolean = false,
): Int = 3 +
    (if (showQqOfflineBanner) 1 else 0) +
    (if (showHistorySyncBanner) 1 else 0) +
    (if (showAiSummaryNoticeBanner) 1 else 0) +
    (if (showVoicePinnedSection) 1 else 0)

internal fun shouldHandleSearchBack(
    searchEnabled: Boolean,
    isSearchActive: Boolean,
    searchFieldFocused: Boolean,
): Boolean = searchEnabled && (isSearchActive || searchFieldFocused)

internal fun buildRoomListEntries(
    rooms: List<Room>,
    assistantRooms: List<Room>,
): List<RoomListEntry> {
    val entries = ArrayList<RoomListEntry>(rooms.size + if (assistantRooms.isNotEmpty()) 1 else 0)
    rooms.forEach { entries.add(RoomListEntry.Conversation(it)) }
    if (assistantRooms.isNotEmpty()) {
        val latest = assistantRooms.maxByOrNull { it.utime }
        val totalUnread = assistantRooms.sumOf { it.unreadCount }
        val hasMentionMe = assistantRooms.any { it.mention == MentionType.ME }
        val hasMentionAll = !hasMentionMe && assistantRooms.any { it.mention == MentionType.ALL }
        entries.add(
            RoomListEntry.GroupAssistant(
                rooms = assistantRooms,
                latestRoom = latest,
                totalUnread = totalUnread,
                hasMentionMe = hasMentionMe,
                hasMentionAll = hasMentionAll,
            ),
        )
    }
    return entries.sortedWith(
        compareByDescending<RoomListEntry> { it.sortPinned }
            .thenByDescending { it.sortUtime },
    )
}

@Immutable
private data class RoomListClockState(
    val is24Hour: Boolean,
    val nowEpochMs: Long,
)

@Composable
private fun rememberRoomListClockState(): RoomListClockState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var clockState by remember(context) {
        mutableStateOf(
            RoomListClockState(
                is24Hour = DateFormat.is24HourFormat(context),
                nowEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    DisposableEffect(context, lifecycleOwner) {
        val refresh = {
            clockState = RoomListClockState(
                is24Hour = DateFormat.is24HourFormat(context),
                nowEpochMs = System.currentTimeMillis(),
            )
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refresh()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(clockState.nowEpochMs) {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        val nextMidnightMs = now.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val delayMs = (nextMidnightMs - System.currentTimeMillis()).coerceAtLeast(1_000L) + 250L
        delay(delayMs)
        clockState = RoomListClockState(
            is24Hour = DateFormat.is24HourFormat(context),
            nowEpochMs = System.currentTimeMillis(),
        )
    }

    return clockState
}

private val BuiltinRoomFilterKeys = setOf("全部", "未读", "群聊", "私聊")
private val DefaultRoomsRefreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", "刷新完成")
private val RoomBadgeTagShape = RoundedCornerShape(6.dp)
private val RoomOptionShape = RoundedCornerShape(10.dp)
private val RoomCandidateContainerShape = RoundedCornerShape(12.dp)
private val RoomCandidateItemShape = RoundedCornerShape(8.dp)

@Composable
fun RoomsScreen(
    store: AppStore,
    topPadding: Dp,
    bottomSpacer: Dp,
    collapse: TitleCollapse,
    selectedRoomId: Long?,
    onOpenRoom: (Long) -> Unit,
    onOpenGroupAssistant: () -> Unit,
    onOpenAiSettings: () -> Unit = {},
    searchEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val clockState = rememberRoomListClockState()
    val notificationMode by remember(store) {
        derivedStateOf { store.effectiveNotificationMode }
    }
    val notifyPriority by remember(store) {
        derivedStateOf { store.prefsState.notifyPriority.coerceIn(1, 5) }
    }
    val disableAtAll by remember(store) {
        derivedStateOf { store.prefsState.disableAtAll }
    }
    val includeMutedInUnread by remember(store) {
        derivedStateOf { store.prefsState.includeMutedInUnread }
    }
    val voiceState = store.voiceCallController?.state?.collectAsState()?.value
    val rooms = remember(
        store.rooms,
        store.contacts,
        store.selectedFilter,
        store.roomQuery,
        store.chatGroups,
        notificationMode,
        notifyPriority,
        disableAtAll,
        includeMutedInUnread,
    ) {
        store.filteredRooms()
    }
    val assistantRooms = remember(
        store.rooms,
        store.selectedFilter,
        store.roomQuery,
        notificationMode,
        notifyPriority,
        disableAtAll,
        includeMutedInUnread,
    ) {
        if (notificationMode == NotificationMode.QQ_NATIVE &&
            store.roomQuery.isBlank() &&
            (store.selectedFilter == "全部" || store.selectedFilter == "未读")
        ) {
            store.groupAssistantRooms()
                .filterNot { it.isPinned }
                .let { list ->
                    if (store.selectedFilter == "未读") {
                        list.filter {
                            it.isCountedAsUnreadIn(
                                mode = notificationMode,
                                notifyPriority = notifyPriority,
                                disableAtAll = disableAtAll,
                                includeMutedInUnread = includeMutedInUnread,
                                requireUnreadCount = false,
                            )
                        }
                    } else {
                        list
                    }
                }
        } else {
            emptyList()
        }
    }
    val entries = remember(rooms, assistantRooms) {
        buildRoomListEntries(rooms, assistantRooms)
    }
    val filters = remember(store.chatGroups) {
        listOf("全部", "未读", "群聊", "私聊") + store.chatGroups.mapNotNull { group ->
            group.name.takeIf { it !in BuiltinRoomFilterKeys }
        }
    }
    var actionRoomId by remember { mutableStateOf<Long?>(null) }
    var showGroupManager by remember { mutableStateOf(false) }
    var selectedSearchMessageGroup by remember { mutableStateOf<RoomMessageSearchGroup?>(null) }
    var selectedSearchRange by remember { mutableStateOf(SearchTimeRange.ALL) }
    var showSenderFilter by remember { mutableStateOf(false) }
    var searchSenderInput by remember { mutableStateOf("") }
    var selectedSearchSender by remember { mutableStateOf<UserSearchCandidate?>(null) }
    var searchFieldFocused by remember { mutableStateOf(false) }
    var searchTriggerSeq by remember { mutableIntStateOf(0) }
    var lastImmediateSeq by remember { mutableIntStateOf(0) }

    val senderFilterExpanded = showSenderFilter || searchSenderInput.isNotBlank()
    val allGroupMembers = remember(senderFilterExpanded, store.groupMembersByRoom) {
        if (!senderFilterExpanded) {
            emptyList()
        } else {
            store.groupMembersByRoom.values.flatten()
        }
    }
    val searchSenderCandidates = remember(
        senderFilterExpanded,
        searchSenderInput,
        selectedSearchSender,
        store.contacts,
        store.rooms,
        allGroupMembers,
    ) {
        if (!senderFilterExpanded || searchSenderInput.isBlank() || selectedSearchSender != null) {
            emptyList()
        } else {
            UserSearchMatcher.searchUserCandidates(
                query = searchSenderInput,
                contacts = store.contacts,
                rooms = store.rooms,
                groupMembers = allGroupMembers,
                limit = 8,
            )
        }
    }
    val resolvedSearchSenderId = remember(
        selectedSearchSender,
        searchSenderInput,
        store.contacts,
        store.rooms,
        allGroupMembers,
    ) {
        selectedSearchSender?.userId ?: if (searchSenderInput.isBlank()) {
            null
        } else {
            UserSearchMatcher.resolveExactOrSingleUserId(
                input = searchSenderInput,
                contacts = store.contacts,
                rooms = store.rooms,
                groupMembers = allGroupMembers,
            )
        }
    }

    val isAiSearchMode = store.aiChatSearchMode
    val isSearchMode = !isAiSearchMode && (
        store.roomQuery.isNotBlank() ||
            selectedSearchRange != SearchTimeRange.ALL ||
            resolvedSearchSenderId != null ||
            searchSenderInput.isNotBlank()
        )
    val isSearchActive = isAiSearchMode ||
        isSearchMode ||
        store.roomQuery.isNotEmpty() ||
        showSenderFilter
    val handleSearchBack = shouldHandleSearchBack(
        searchEnabled = searchEnabled,
        isSearchActive = isSearchActive,
        searchFieldFocused = searchFieldFocused,
    )

    val showQqOfflineBanner by remember(store) {
        derivedStateOf {
            val session = store.sessionState as? BridgeSessionState.Connected
            session != null && !session.account.online
        }
    }
    val showHistorySyncBanner by remember(store) {
        derivedStateOf {
            val p = store.historySyncProgress
            p != null && p.active && p.syncedMessages > 0
        }
    }
    val aiSummaryNotices by remember(store) {
        derivedStateOf {
            AiMessageSummaryEngine.activeRoomListNotices(store.aiSummaryStatesByRoom.values)
        }
    }
    val aiForwardSummaryNotices by remember(store) {
        derivedStateOf {
            AiMessageSummaryEngine.activeForwardSummaryNotices(store.aiForwardSummaryStatesByKey.values)
        }
    }
    val showAiSummaryNoticeBanner = aiSummaryNotices.isNotEmpty() || aiForwardSummaryNotices.isNotEmpty()
    val showVoicePinnedSection = store.supportsVoiceCall && voiceState != null &&
        voiceState.phase != VoiceCallPhase.IDLE && voiceState.phase != VoiceCallPhase.ENDED
    // !isSearchMode && entries.isNotEmpty() 时：search(0), [qq_offline_banner], [history_sync_banner], [ai_summary_notice_banner], filters, [voice_pinned_section], rooms_top_spacer
    val entryStartLazyIndex = computeRoomsEntryStartLazyIndex(
        showQqOfflineBanner = showQqOfflineBanner,
        showHistorySyncBanner = showHistorySyncBanner,
        showVoicePinnedSection = showVoicePinnedSection,
        showAiSummaryNoticeBanner = showAiSummaryNoticeBanner,
    )

    val listState = rememberLazyListState()
    var highlightedEntryKey by remember { mutableStateOf<String?>(null) }
    var highlightSeq by remember { mutableIntStateOf(0) }
    BackHandler(enabled = handleSearchBack) {
        val shouldScrollToTop = (isSearchMode || isAiSearchMode) &&
            (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
        if (isAiSearchMode) {
            store.updateAiChatSearchMode(false)
        }
        store.updateRoomQuery("")
        selectedSearchRange = SearchTimeRange.ALL
        searchSenderInput = ""
        selectedSearchSender = null
        showSenderFilter = false
        searchFieldFocused = false
        store.clearChatListMessageSearch()
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        if (shouldScrollToTop) {
            collapse.reset()
            scope.launch {
                listState.scrollToItem(0)
            }
        }
    }
    LaunchedEffect(highlightSeq) {
        if (highlightSeq > 0) {
            delay(1400L)
            highlightedEntryKey = null
        }
    }

    LaunchedEffect(store.roomQuery, selectedSearchRange, resolvedSearchSenderId, searchTriggerSeq, isAiSearchMode) {
        if (isAiSearchMode) return@LaunchedEffect
        val kw = store.roomQuery.trim()
        val senderId = resolvedSearchSenderId
        val (startTime, endTime) = selectedSearchRange.computeBounds()
        if (kw.isEmpty() && senderId == null && startTime == null) {
            store.clearChatListMessageSearch()
            return@LaunchedEffect
        }
        val isImmediate = searchTriggerSeq != lastImmediateSeq
        lastImmediateSeq = searchTriggerSeq
        if (!isImmediate) {
            delay(300L)
        }
        store.searchChatListMessagesGrouped(
            keyword = kw,
            senderId = senderId,
            startTime = startTime,
            endTime = endTime,
        )
    }

    val onRefreshRooms = remember(store) { { store.syncRoomsAndHistory() } }
    val onLongClickRoom = remember { { roomId: Long -> actionRoomId = roomId } }
    val onHighlightEntry = remember {
        { key: String ->
            highlightedEntryKey = key
            highlightSeq += 1
        }
    }

    val roomListSearchResults = remember(isSearchMode, store.roomQuery, store.rooms, store.contacts) {
        if (!isSearchMode || store.roomQuery.isBlank()) {
            RoomListSearchResults.EMPTY
        } else {
            RoomListSearchEngine.search(
                query = store.roomQuery,
                rooms = store.rooms,
                contacts = store.contacts,
            )
        }
    }
    val searchMessageGroups = if (isSearchMode) store.chatListSearchMessageGroups else emptyList()
    LaunchedEffect(isSearchMode, store.roomQuery, selectedSearchRange, resolvedSearchSenderId) {
        selectedSearchMessageGroup = null
    }
    LaunchedEffect(listState, isSearchMode, store.chatListSearchMessagesHasMore) {
        if (!isSearchMode || !store.chatListSearchMessagesHasMore) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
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

    Box(modifier = modifier.fillMaxSize()) {
    NonBlockingPullToRefresh(
        isRefreshing = store.isRefreshingRooms,
        onRefresh = onRefreshRooms,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPadding),
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        refreshTexts = DefaultRoomsRefreshTexts,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(collapse.connection)
                .verticalScrollbar(listState),
            contentPadding = PaddingValues(top = topPadding + 6.dp, bottom = bottomSpacer),
        ) {
        item(key = "search", contentType = "search") {
            DisposableEffect(Unit) {
                onDispose {
                    searchFieldFocused = false
                }
            }
            GlassSearchField(
                query = store.roomQuery,
                onQueryChange = { next ->
                    store.updateRoomQuery(next)
                    if (next.isEmpty() && (selectedSearchRange != SearchTimeRange.ALL || searchSenderInput.isNotEmpty() || selectedSearchSender != null || showSenderFilter)) {
                        selectedSearchRange = SearchTimeRange.ALL
                        searchSenderInput = ""
                        selectedSearchSender = null
                        showSenderFilter = false
                    }
                },
                onSearch = {
                    if (isAiSearchMode) {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        store.runAiChatSearch(store.roomQuery)
                    } else {
                        searchTriggerSeq++
                    }
                },
                label = if (isAiSearchMode) "模糊描述想找的聊天，点检索" else "搜索联系人、群聊或聊天记录",
                enabled = searchEnabled,
                aiMode = isAiSearchMode,
                aiLoading = store.aiChatSearchState.isRunning,
                onToggleAiMode = { store.toggleAiChatSearchMode() },
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .onFocusChanged { searchFieldFocused = it.hasFocus },
            )
        }

        if (showQqOfflineBanner) {
            item(key = "qq_offline_banner", contentType = "qq_offline_banner") {
                QqOfflineBannerHost(store = store)
            }
        }

        if (showHistorySyncBanner) {
            item(key = "history_sync_banner", contentType = "history_sync_banner") {
                HistorySyncProgressBannerHost(
                    store = store,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        if (showAiSummaryNoticeBanner) {
            item(key = "ai_summary_notice_banner", contentType = "ai_summary_notice_banner") {
                val totalNotices = aiSummaryNotices.size + aiForwardSummaryNotices.size
                val roomNotice = aiSummaryNotices.firstOrNull()
                val fwdNotice = aiForwardSummaryNotices.firstOrNull()
                val showForwardFirst = fwdNotice != null &&
                    (roomNotice == null || fwdNotice.updatedAtMs >= roomNotice.updatedAtMs)
                if (showForwardFirst && fwdNotice != null) {
                    AiForwardSummaryNoticeBanner(
                        notice = fwdNotice,
                        totalNoticeCount = totalNotices,
                        onOpen = {
                            store.dismissAiForwardSummaryRoomListNotice(fwdNotice.summaryKey)
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            store.openAiForwardSummaryDialog(
                                card = fwdNotice.toForwardCard(),
                                sourceRoomId = fwdNotice.sourceRoomId,
                                sourceRoomName = fwdNotice.sourceRoomName,
                                autoStart = false,
                            )
                        },
                        onDismiss = { store.dismissAiForwardSummaryRoomListNotice(fwdNotice.summaryKey) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                } else if (roomNotice != null) {
                    val resolvedRoomName = remember(roomNotice.roomId, roomNotice.roomName, store.rooms) {
                        store.rooms.firstOrNull { it.roomId == roomNotice.roomId }
                            ?.roomName
                            ?.takeIf { it.isNotBlank() }
                            ?: roomNotice.roomName.ifBlank { "会话" }
                    }
                    AiSummaryNoticeBanner(
                        notice = roomNotice,
                        roomName = resolvedRoomName,
                        totalNoticeCount = totalNotices,
                        onOpen = {
                            val alreadySelected = selectedRoomId == roomNotice.roomId
                            store.dismissAiSummaryRoomListNotice(roomNotice.roomId)
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            onOpenRoom(roomNotice.roomId)
                            if (alreadySelected) {
                                store.requestOpenAiSummaryDialog(roomNotice.roomId)
                            }
                        },
                        onDismiss = { store.dismissAiSummaryRoomListNotice(roomNotice.roomId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (isAiSearchMode) {
            androidAiChatSearchItems(
                store = store,
                selectedRoomId = selectedRoomId,
                onOpenAiSettings = {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    onOpenAiSettings()
                },
                onJumpMatch = { match ->
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    store.openRoomAndJumpToMessage(match.roomId, match.messageId, match.roomName)
                },
            )
        } else if (!isSearchMode) {
            item(key = "filters", contentType = "filters") {
                val filtersScrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScrollbar(filtersScrollState, compact = true)
                        .horizontalScroll(filtersScrollState)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filters.forEach { label ->
                        FilterChipPill(
                            label = label,
                            selected = store.selectedFilter == label,
                            onClick = { store.selectFilter(label) },
                        )
                    }
                    FilterChipPill(
                        label = "+ 分组",
                        selected = false,
                        onClick = { showGroupManager = true },
                    )
                }
            }
        } else {
            item(key = "search_filters", contentType = "search_filters") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                ) {
                    val searchFiltersScrollState = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScrollbar(searchFiltersScrollState, compact = true)
                            .horizontalScroll(searchFiltersScrollState)
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SearchTimeRange.entries.forEach { range ->
                            FilterChipPill(
                                label = range.label,
                                selected = selectedSearchRange == range,
                                onClick = { selectedSearchRange = range },
                            )
                        }
                        val senderChipLabel = selectedSearchSender?.let { "发信人: ${it.displayName}" }
                            ?: resolvedSearchSenderId?.let { "发信人: $it" }
                            ?: "按发信人筛选"
                        FilterChipPill(
                            label = senderChipLabel,
                            selected = showSenderFilter || resolvedSearchSenderId != null,
                            onClick = { showSenderFilter = !showSenderFilter },
                        )
                        if (selectedSearchRange != SearchTimeRange.ALL || searchSenderInput.isNotBlank() || selectedSearchSender != null) {
                            FilterChipPill(
                                label = "重置筛选",
                                selected = false,
                                onClick = {
                                    selectedSearchRange = SearchTimeRange.ALL
                                    searchSenderInput = ""
                                    selectedSearchSender = null
                                    showSenderFilter = false
                                },
                            )
                        }
                    }
                    if (showSenderFilter) {
                        TextField(
                            value = searchSenderInput,
                            onValueChange = { next ->
                                searchSenderInput = next
                                selectedSearchSender = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            label = "发送人备注 / 昵称 / QQ 号（可选）",
                            useLabelAsPlaceholder = true,
                            enabled = searchEnabled,
                            singleLine = true,
                        )
                        if (searchSenderCandidates.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .clip(RoomCandidateContainerShape)
                                    .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                    .padding(4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                searchSenderCandidates.forEach { candidate ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoomCandidateItemShape)
                                            .clickable {
                                                selectedSearchSender = candidate
                                                searchSenderInput = candidate.displayName
                                                searchTriggerSeq++
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        ChatAvatar(
                                            id = candidate.userId,
                                            name = candidate.displayName,
                                            isGroup = false,
                                            size = 26.dp,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = candidate.displayName,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MiuixTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = candidate.subtitle,
                                                fontSize = 11.sp,
                                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!isAiSearchMode && showVoicePinnedSection && voiceState != null) {
            item(key = "voice_pinned_section", contentType = "voice_pinned") {
                VoiceRoomsPinnedSection(
                    state = voiceState,
                    resolveRoomName = { rid ->
                        store.rooms.firstOrNull { it.roomId == rid }?.roomName.orEmpty()
                    },
                    onExpandActiveCall = { store.voiceCallController?.expandFromFloating() },
                    avatarContent = { id, name, isGroup ->
                        ChatAvatar(
                            id = id,
                            name = name,
                            isGroup = isGroup,
                            size = 32.dp,
                        )
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }

        if (!isAiSearchMode && !isSearchMode && entries.isNotEmpty()) {
            item(key = "rooms_top_spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.height(4.dp))
            }
            itemsIndexed(
                items = entries,
                key = { _, entry -> entry.key },
                contentType = { _, entry ->
                    when (entry) {
                        is RoomListEntry.Conversation -> "room_row"
                        is RoomListEntry.GroupAssistant -> "group_assistant_row"
                    }
                },
            ) { index, entry ->
                GroupedListRowContainer(
                    isFirst = index == 0,
                    isLast = index == entries.lastIndex,
                ) {
                    when (entry) {
                        is RoomListEntry.Conversation -> {
                            val room = entry.room
                            val draftPreview by remember(room.roomId) {
                                derivedStateOf { formatDraftRoomPreviewBody(store.draftRecordFor(room.roomId)) }
                            }
                            val groupVoiceStatus = if (room.isGroup && room.roomId < 0L) {
                                voiceState?.groupCallStatuses?.get(-room.roomId)?.takeIf { it.active && it.memberCount > 0 }
                            } else {
                                null
                            }
                            val joinedGroupVoice = room.isGroup && room.roomId < 0L &&
                                voiceState?.callKind == VoiceCallKind.GROUP &&
                                voiceState.groupCode == -room.roomId &&
                                voiceState.phase != VoiceCallPhase.IDLE &&
                                voiceState.phase != VoiceCallPhase.ENDED
                            RoomRow(
                                room = room,
                                draftPreview = draftPreview,
                                selected = room.roomId == selectedRoomId,
                                highlighted = highlightedEntryKey == entry.key,
                                notificationMode = notificationMode,
                                notifyPriority = notifyPriority,
                                is24Hour = clockState.is24Hour,
                                nowEpochMs = clockState.nowEpochMs,
                                ongoingVoiceCount = groupVoiceStatus?.memberCount ?: if (joinedGroupVoice) 1 else 0,
                                joinedHereVoice = joinedGroupVoice,
                                onOpenRoom = onOpenRoom,
                                onLongClickRoom = onLongClickRoom,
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
        }

        if (isSearchMode) {
            val activeKw = store.roomQuery.trim()
            val matchedContacts = roomListSearchResults.contacts
            val matchedGroups = roomListSearchResults.groups
            if (matchedContacts.isNotEmpty()) {
                item(key = "search_contacts_title", contentType = "section_header") {
                    SmallTitle(text = "联系人 (${matchedContacts.size})")
                }
                itemsIndexed(
                    items = matchedContacts,
                    key = { _, entry -> entry.key },
                    contentType = { _, _ -> "search_contact_row" },
                ) { index, entry ->
                    GroupedListRowContainer(
                        isFirst = index == 0,
                        isLast = index == matchedContacts.lastIndex,
                    ) {
                        RoomListSearchEntryRow(
                            entry = entry,
                            activeKeyword = activeKw,
                            selected = entry.id == selectedRoomId,
                            onClick = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                val existingRoom = entry.room
                                val contactItem = entry.contact
                                when {
                                    existingRoom != null -> onOpenRoom(existingRoom.roomId)
                                    contactItem != null -> store.openContact(contactItem)
                                }
                            },
                            onLongClick = entry.room?.let { existingRoom ->
                                { onLongClickRoom(existingRoom.roomId) }
                            },
                        )
                    }
                }
            }
            if (matchedGroups.isNotEmpty()) {
                item(key = "search_groups_title", contentType = "section_header") {
                    SmallTitle(text = "群聊 (${matchedGroups.size})")
                }
                itemsIndexed(
                    items = matchedGroups,
                    key = { _, entry -> entry.key },
                    contentType = { _, _ -> "search_group_row" },
                ) { index, entry ->
                    GroupedListRowContainer(
                        isFirst = index == 0,
                        isLast = index == matchedGroups.lastIndex,
                    ) {
                        RoomListSearchEntryRow(
                            entry = entry,
                            activeKeyword = activeKw,
                            selected = entry.id == selectedRoomId,
                            onClick = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                val existingRoom = entry.room
                                val contactItem = entry.contact
                                when {
                                    existingRoom != null -> onOpenRoom(existingRoom.roomId)
                                    contactItem != null -> store.openContact(contactItem)
                                }
                            },
                            onLongClick = entry.room?.let { existingRoom ->
                                { onLongClickRoom(existingRoom.roomId) }
                            },
                        )
                    }
                }
            }
            item(key = "search_messages_title", contentType = "section_header") {
                SmallTitle(
                    text = if (searchMessageGroups.isNotEmpty()) {
                        "聊天记录 (${searchMessageGroups.size} 个会话)"
                    } else {
                        "聊天记录"
                    },
                )
            }
            when {
                store.isChatListSearchingMessages && searchMessageGroups.isEmpty() -> {
                    item(key = "search_messages_loading", contentType = "status_box") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "正在检索聊天记录…",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                }
                searchMessageGroups.isEmpty() -> {
                    item(key = "search_messages_empty", contentType = "status_box") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "未找到匹配的历史消息",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                }
                else -> {
                    itemsIndexed(
                        items = searchMessageGroups,
                        key = { _, group -> group.key },
                        contentType = { _, _ -> "search_message_group_row" },
                    ) { index, group ->
                        GroupedListRowContainer(
                            isFirst = index == 0,
                            isLast = index == searchMessageGroups.lastIndex && !store.isChatListLoadingMoreGroups,
                        ) {
                            RoomSearchMessageGroupRow(
                                group = group,
                                onClick = {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    selectedSearchMessageGroup = group
                                },
                            )
                        }
                    }
                    if (store.isChatListLoadingMoreGroups) {
                        item(key = "search_messages_loading_more", contentType = "status_box") {
                            GroupedListRowContainer(isFirst = false, isLast = true) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "正在加载更多会话记录…",
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (!isAiSearchMode && entries.isEmpty() && !store.isInitialCacheLoading) {
            val isFiltering = store.selectedFilter != "全部"
            item(key = "empty", contentType = "status_box") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isFiltering) "没有匹配的会话" else "暂无会话，请先连接 Bifröst",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
            }
        }
        }
    }

    RoomsNotificationJumpOverlay(
        listState = listState,
        entries = entries,
        entryStartLazyIndex = entryStartLazyIndex,
        isSearchMode = isSearchMode || isAiSearchMode,
        selectedFilter = store.selectedFilter,
        disableAtAll = disableAtAll,
        notificationMode = notificationMode,
        notifyPriority = notifyPriority,
        includeMutedInUnread = includeMutedInUnread,
        onHighlightEntry = onHighlightEntry,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = topPadding + 8.dp, start = 16.dp, end = 16.dp),
    )
    }

    RoomActionDialogHost(
        store = store,
        actionRoomId = actionRoomId,
        notificationMode = notificationMode,
        onDismiss = { actionRoomId = null },
    )

    if (showGroupManager) {
        ChatGroupManagerDialog(
            store = store,
            onDismiss = { showGroupManager = false },
        )
    }

    selectedSearchMessageGroup?.let { group ->
        val (startTime, endTime) = selectedSearchRange.computeBounds()
        RoomSearchMessagesDetailDialog(
            store = store,
            group = group,
            keyword = store.roomQuery.trim(),
            senderId = resolvedSearchSenderId,
            startTime = startTime,
            endTime = endTime,
            onJumpToMessage = { msg ->
                selectedSearchMessageGroup = null
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
                store.openRoomAndJumpToMessage(msg.roomId, msg.id, group.roomName)
            },
            onOpenRoomDirect = {
                selectedSearchMessageGroup = null
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
                onOpenRoom(group.roomId)
            },
            onDismiss = { selectedSearchMessageGroup = null },
        )
    }
}

@Composable
private fun QqOfflineBannerHost(store: AppStore) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE67E22)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Bifröst 上的 QQ 号已掉线",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = store.qqOfflineReason ?: "当前无法收发消息，点击右侧尝试重新登录",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(
                text = if (store.isReLoggingInQq) "重登中…" else "重登 QQ",
                enabled = !store.isReLoggingInQq,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = { store.reLoginQq() },
            )
        }
    }
}

@Composable
private fun HistorySyncProgressBannerHost(
    store: AppStore,
    modifier: Modifier = Modifier,
) {
    val progress = store.historySyncProgress?.takeIf { it.active && it.syncedMessages > 0 } ?: return
    val isStopping by remember(store) {
        derivedStateOf { store.isStoppingHistorySync }
    }
    HistorySyncProgressBanner(
        progress = progress,
        isStopping = isStopping,
        onStop = { store.stopHistorySync() },
        modifier = modifier,
    )
}

@Composable
private fun AiForwardSummaryNoticeBanner(
    notice: AiForwardSummaryState,
    totalNoticeCount: Int,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isFailed = notice.phase == AiSummaryTaskPhase.FAILED
    val accent = if (isFailed) Color(0xFFE53935) else MiuixTheme.colorScheme.primary
    val titleLabel = notice.title.ifBlank { "聊天记录" }
    val titleText = if (isFailed) {
        "转发「$titleLabel」总结失败"
    } else {
        "转发「$titleLabel」总结已完成"
    }
    val detailText = if (isFailed) {
        notice.errorMessage?.ifBlank { null } ?: "点击查看原因"
    } else if (notice.messageCount > 0) {
        buildString {
            append("${notice.messageCount} 条")
            if (notice.nestedForwardCount > 0) append(" · 含 ${notice.nestedForwardCount} 个嵌套转发")
            append(" · 点击查看")
        }
    } else {
        "合并转发总结 · 点击查看"
    }
    GlassCard(
        modifier = modifier.clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isFailed) "!" else "✦",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = titleText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isFailed) accent else MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detailText,
                    fontSize = 11.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (totalNoticeCount > 1) {
                Text(
                    text = "+${totalNoticeCount - 1}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                text = "查看",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "忽略提示",
                    tint = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun AiSummaryNoticeBanner(
    notice: AiSummaryRoomState,
    roomName: String,
    totalNoticeCount: Int,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isFailed = notice.phase == AiSummaryTaskPhase.FAILED
    val accent = if (isFailed) Color(0xFFE53935) else MiuixTheme.colorScheme.primary
    val titleText = if (isFailed) {
        "「$roomName」总结失败"
    } else {
        "「$roomName」消息总结已完成"
    }
    val detailText = if (isFailed) {
        notice.errorMessage?.ifBlank { null } ?: "点击直达聊天查看原因"
    } else if (notice.messageCount > 0) {
        "${notice.range.label} · ${notice.messageCount} 条 · 点击直达聊天"
    } else {
        "${notice.range.label} · 点击直达聊天"
    }
    GlassCard(
        modifier = modifier.clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isFailed) "!" else "✦",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = titleText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isFailed) accent else MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detailText,
                    fontSize = 11.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (totalNoticeCount > 1) {
                Text(
                    text = "+${totalNoticeCount - 1}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                text = "直达",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "忽略提示",
                    tint = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun RoomActionDialogHost(
    store: AppStore,
    actionRoomId: Long?,
    notificationMode: NotificationMode,
    onDismiss: () -> Unit,
) {
    if (actionRoomId == null) return
    val room = remember(actionRoomId, store.rooms) {
        store.rooms.firstOrNull { it.roomId == actionRoomId }
    } ?: return
    if (AiAssistantIds.isAiAssistantRoom(room.roomId)) {
        val muted = store.aiAssistantProfile.muted
        CenteredDialog(
            show = true,
            title = room.roomName,
            summary = if (muted) "内置 AI 助手 · 已开启免打扰" else "内置 AI 助手 · 正常提醒",
            onDismissRequest = onDismiss,
            scrollableBody = true,
            footer = {
                TextButton(
                    text = "关闭",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = onDismiss,
                )
            },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = if (room.isPinned) "取消置顶" else "置顶该会话",
                    onClick = {
                        store.togglePinRoom(room.roomId)
                        onDismiss()
                    },
                )
                if (room.unreadCount > 0) {
                    GroupDivider()
                    BasicComponent(
                        title = "标为已读",
                        onClick = {
                            store.markRoomRead(room.roomId)
                            onDismiss()
                        },
                    )
                }
                GroupDivider()
                BasicComponent(
                    title = if (muted) "取消免打扰" else "开启免打扰",
                    onClick = {
                        store.updateAiAssistantProfile { it.copy(muted = !it.muted) }
                        onDismiss()
                    },
                )
                GroupDivider()
                BasicComponent(
                    title = "开启新对话",
                    summary = "插入上下文分隔线，重新开始新话题",
                    onClick = {
                        store.insertAiAssistantContextDivider()
                        onDismiss()
                    },
                )
                GroupDivider()
                BasicComponent(
                    title = "关闭内置 AI 助手",
                    summary = "隐藏助手入口，可随时在设置中重新开启",
                    onClick = {
                        store.setAiAssistantEnabled(false)
                        onDismiss()
                    },
                )
            }
        }
        return
    }
    val isFetchingCloudHistory by remember(store, room.roomId) {
        derivedStateOf { room.roomId in store.fetchingCloudHistoryRoomIds }
    }
    val isStoppingCloudHistory by remember(store, room.roomId) {
        derivedStateOf { room.roomId in store.stoppingCloudHistoryRoomIds }
    }
    RoomActionDialog(
        room = room,
        chatGroups = store.chatGroups,
        notificationMode = notificationMode,
        onDismiss = onDismiss,
        onTogglePin = {
            store.togglePinRoom(room.roomId)
            onDismiss()
        },
        onToggleRead = {
            if (room.unreadCount > 0 || room.effectiveMention != MentionType.NONE) {
                store.markRoomRead(room.roomId)
            } else {
                store.markRoomUnread(room.roomId)
            }
            onDismiss()
        },
        onSetNotifyMode = { mode ->
            store.setRoomNotifyMode(room.roomId, mode)
        },
        onSetPriority = { priority ->
            store.setRoomPriority(room.roomId, priority)
        },
        onToggleGroup = { groupName ->
            store.toggleRoomInChatGroup(groupName, room.roomId)
        },
        isFetchingCloudHistory = isFetchingCloudHistory,
        isStoppingCloudHistory = isStoppingCloudHistory,
        onFetchCloudHistory = {
            store.fetchRoomCloudHistory(room.roomId, CloudHistoryFetchMode.LATEST)
            onDismiss()
        },
        onStopCloudHistory = {
            store.stopRoomCloudHistory(room.roomId)
            onDismiss()
        },
        onIgnoreRoom = {
            store.ignoreRoom(room.roomId)
            onDismiss()
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BridgeStatusPill(
    sessionState: BridgeSessionState,
    connectionState: ConnectionState,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val chatColors = LocalChatColors.current
    val (dotColor, label) = when (sessionState) {
        is BridgeSessionState.Connected -> {
            if (sessionState.account.online) {
                val nick = sessionState.account.nick
                chatColors.onlineGreen to (if (nick.isNotBlank()) nick else "在线")
            } else {
                Color(0xFFE67E22) to "QQ 已掉线"
            }
        }
        BridgeSessionState.Connecting, is BridgeSessionState.Authenticating -> {
            MiuixTheme.colorScheme.primary to "连接中"
        }
        is BridgeSessionState.NeedSetup -> {
            Color(0xFFE67E22) to "待登录 QQ"
        }
        is BridgeSessionState.AuthFailed, is BridgeSessionState.Error -> {
            chatColors.mentionAccent to "连接异常"
        }
        BridgeSessionState.Disconnected -> when (connectionState) {
            ConnectionState.Idle -> chatColors.offlineGray to "未连接"
            ConnectionState.Testing -> MiuixTheme.colorScheme.primary to "连接中"
            is ConnectionState.Reachable -> chatColors.onlineGreen to if (connectionState.latencyMs > 0) "${connectionState.latencyMs}ms" else "已连接"
            is ConnectionState.Unreachable -> chatColors.mentionAccent to "离线"
        }
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = 112.dp),
        )
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surfaceContainer
    val fg = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun GroupAssistantScreen(
    store: AppStore,
    insets: WindowInsets,
    selectedRoomId: Long?,
    onBack: () -> Unit,
    onOpenRoom: (Long) -> Unit,
    embedded: Boolean = false,
    topPadding: Dp = 0.dp,
    bottomSpacer: Dp = 24.dp,
    compactTopBar: Boolean = false,
    backdropOverride: LayerBackdrop? = null,
    blurActive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val clockState = rememberRoomListClockState()
    val notificationMode by remember(store) {
        derivedStateOf { store.effectiveNotificationMode }
    }
    val notifyPriority by remember(store) {
        derivedStateOf { store.prefsState.notifyPriority.coerceIn(1, 5) }
    }
    val assistantRooms = remember(store.rooms) { store.groupAssistantRooms() }
    val hasUnread = remember(assistantRooms) {
        assistantRooms.any { it.unreadCount > 0 || it.effectiveMention != MentionType.NONE }
    }
    var actionRoomId by remember { mutableStateOf<Long?>(null) }
    val onLongClickRoom = remember { { roomId: Long -> actionRoomId = roomId } }
    val markAllRead: () -> Unit = {
        assistantRooms.forEach { room ->
            if (room.unreadCount > 0 || room.effectiveMention != MentionType.NONE) {
                store.markRoomRead(room.roomId)
            }
        }
    }

    val listContent: @Composable (PaddingValues, TitleCollapse?) -> Unit = { innerPadding, collapse ->
        val assistantListState = rememberLazyListState()
        LazyColumn(
            state = assistantListState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (!embedded) Modifier.windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)) else Modifier)
                .then(if (collapse != null) Modifier.nestedScroll(collapse.connection) else Modifier)
                .verticalScrollbar(assistantListState),
            contentPadding = innerPadding,
        ) {
            if (assistantRooms.isNotEmpty()) {
                item(key = "assistant_count_title", contentType = "section_header") {
                    SmallTitle(text = "共 ${assistantRooms.size} 个群聊")
                }
                itemsIndexed(
                    items = assistantRooms,
                    key = { _, room -> "assistant_page_${room.roomId}" },
                    contentType = { _, _ -> "room_row" },
                ) { index, room ->
                    GroupedListRowContainer(
                        isFirst = index == 0,
                        isLast = index == assistantRooms.lastIndex,
                    ) {
                        val draftPreview by remember(room.roomId) {
                            derivedStateOf { formatDraftRoomPreviewBody(store.draftRecordFor(room.roomId)) }
                        }
                        RoomRow(
                            room = room,
                            draftPreview = draftPreview,
                            selected = room.roomId == selectedRoomId,
                            notificationMode = notificationMode,
                            notifyPriority = notifyPriority,
                            is24Hour = clockState.is24Hour,
                            nowEpochMs = clockState.nowEpochMs,
                            onOpenRoom = onOpenRoom,
                            onLongClickRoom = onLongClickRoom,
                        )
                    }
                }
            } else {
                item(key = "assistant_empty", contentType = "status_box") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "暂无折叠到群助手的群聊",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                }
            }
        }
    }

    if (embedded) {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = topPadding + 4.dp, start = 12.dp, end = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onClick = onBack)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "群助手",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                if (hasUnread) {
                    TextButton(
                        text = "全部已读",
                        onClick = markAllRead,
                    )
                }
            }
            listContent(PaddingValues(bottom = bottomSpacer), null)
        }
    } else {
        val pageBg = MiuixTheme.colorScheme.background
        val blurSupported = LocalBackdropBlurSupported.current
        val effectiveBackdrop = backdropOverride ?: if (blurSupported && blurActive) {
            rememberLayerBackdrop {
                drawRect(pageBg)
                drawContent()
            }
        } else {
            null
        }
        val titleCollapse = remember { TitleCollapse() }
        val bottomInset = insets.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
        Scaffold(
            modifier = modifier.fillMaxSize(),
            contentWindowInsets = insets,
            topBar = {
                CollapsibleTopBar(
                    insets = insets,
                    title = "群助手",
                    collapse = titleCollapse,
                    backdrop = effectiveBackdrop,
                    compact = compactTopBar,
                    navigationIcon = { BackButton(onClick = onBack, backdrop = effectiveBackdrop) },
                    actions = if (hasUnread) {
                        {
                            TextButton(
                                text = "全部已读",
                                onClick = markAllRead,
                            )
                        }
                    } else {
                        null
                    },
                )
            },
            containerColor = pageBg,
        ) { scaffoldPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (effectiveBackdrop != null) Modifier.layerBackdrop(effectiveBackdrop) else Modifier),
            ) {
                listContent(
                    PaddingValues(
                        top = scaffoldPadding.calculateTopPadding() + 6.dp,
                        bottom = maxOf(bottomSpacer, bottomInset + 24.dp),
                    ),
                    titleCollapse,
                )
            }
        }
    }

    RoomActionDialogHost(
        store = store,
        actionRoomId = actionRoomId,
        notificationMode = notificationMode,
        onDismiss = { actionRoomId = null },
    )
}

@Composable
private fun RoomsNotificationJumpOverlay(
    listState: LazyListState,
    entries: List<RoomListEntry>,
    entryStartLazyIndex: Int,
    isSearchMode: Boolean,
    selectedFilter: String,
    disableAtAll: Boolean,
    notificationMode: NotificationMode,
    notifyPriority: Int,
    includeMutedInUnread: Boolean,
    onHighlightEntry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    val visibleEntryRange by remember(listState, entryStartLazyIndex, entries.size, isSearchMode) {
        derivedStateOf {
            if (isSearchMode || entries.isEmpty()) {
                IntRange.EMPTY
            } else {
                val info = listState.layoutInfo
                val contentBottom = (info.viewportEndOffset - info.afterContentPadding).coerceAtLeast(0)
                val endLazyIndex = entryStartLazyIndex + entries.size
                val items = info.visibleItemsInfo
                var firstAny = -1
                var lastAny = -1
                var firstMostly = -1
                var lastMostly = -1
                for (i in items.indices) {
                    val item = items[i]
                    val idx = item.index
                    if (idx < entryStartLazyIndex || idx >= endLazyIndex) continue
                    if (firstAny < 0) firstAny = idx
                    lastAny = idx
                    val top = maxOf(item.offset, 0)
                    val bottom = minOf(item.offset + item.size, contentBottom)
                    if (item.size > 0 && (bottom - top) * 3 >= item.size) {
                        if (firstMostly < 0) firstMostly = idx
                        lastMostly = idx
                    }
                }
                if (firstAny < 0) {
                    IntRange.EMPTY
                } else {
                    val rawFirst = if (firstMostly >= 0) firstMostly else firstAny
                    val rawLast = if (firstMostly >= 0) lastMostly else lastAny
                    val first = (rawFirst - entryStartLazyIndex).coerceIn(0, entries.lastIndex)
                    val last = (rawLast - entryStartLazyIndex).coerceIn(first, entries.lastIndex)
                    first..last
                }
            }
        }
    }
    val notificationTracker = remember(selectedFilter) { RoomListNotificationTracker() }
    var trackerRevision by remember(selectedFilter) { mutableIntStateOf(0) }
    LaunchedEffect(
        entries,
        disableAtAll,
        notificationMode,
        notifyPriority,
        includeMutedInUnread,
        visibleEntryRange,
        isSearchMode,
        notificationTracker,
    ) {
        if (notificationTracker.observe(
                entries = entries,
                disableAtAll = disableAtAll,
                visibleRange = visibleEntryRange,
                searchActive = isSearchMode,
                notificationMode = notificationMode,
                notifyPriority = notifyPriority,
                includeMutedInUnread = includeMutedInUnread,
            )
        ) {
            trackerRevision += 1
        }
    }
    val notificationBanner = remember(
        entries,
        disableAtAll,
        notificationMode,
        notifyPriority,
        includeMutedInUnread,
        visibleEntryRange,
        isSearchMode,
        trackerRevision,
        notificationTracker,
    ) {
        notificationTracker.resolve(
            entries = entries,
            disableAtAll = disableAtAll,
            visibleRange = visibleEntryRange,
            searchActive = isSearchMode,
            notificationMode = notificationMode,
            notifyPriority = notifyPriority,
            includeMutedInUnread = includeMutedInUnread,
        )
    }
    var lastRenderedBanner by remember { mutableStateOf<RoomListNotificationBanner?>(null) }
    LaunchedEffect(notificationBanner) {
        if (notificationBanner != null) lastRenderedBanner = notificationBanner
    }

    AnimatedVisibility(
        visible = notificationBanner != null,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier,
    ) {
        val shownBanner = notificationBanner ?: lastRenderedBanner
        if (shownBanner != null) {
            RoomNotificationJumpPill(
                banner = shownBanner,
                onJump = {
                    if (entries.isNotEmpty()) {
                        val targetEntryIdx = entries.indexOfFirst { it.key == shownBanner.targetEntryKey }
                            .takeIf { it >= 0 } ?: shownBanner.targetIndex.coerceIn(0, entries.lastIndex)
                        onHighlightEntry(shownBanner.targetEntryKey)
                        val lazyIdx = entryStartLazyIndex + targetEntryIdx
                        // 若上方仍有其他未读使胶囊继续保留，额外多向上滚一行避免悬浮胶囊遮挡刚定位到的目标行
                        val scrollIdx = if (
                            shownBanner.direction == RoomBannerDirection.UP &&
                            shownBanner.offscreenRoomCount > 1 &&
                            targetEntryIdx > 0
                        ) {
                            (lazyIdx - 1).coerceAtLeast(entryStartLazyIndex)
                        } else {
                            lazyIdx
                        }
                        coroutineScope.launch {
                            listState.animateScrollToItem(scrollIdx)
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

@Composable
private fun GroupAssistantEntryRow(
    entry: RoomListEntry.GroupAssistant,
    highlighted: Boolean = false,
    is24Hour: Boolean = true,
    nowEpochMs: Long = System.currentTimeMillis(),
    onClick: () -> Unit,
) {
    val chatColors = LocalChatColors.current
    val highlightPrimary = MiuixTheme.colorScheme.primary
    var highlightActivated by remember { mutableStateOf(false) }
    if (highlighted) highlightActivated = true
    val highlightAlphaState = if (highlightActivated) {
        animateFloatAsState(
            targetValue = if (highlighted) 1f else 0f,
            animationSpec = tween(durationMillis = if (highlighted) 180 else 550),
            label = "android_assistant_row_highlight",
        )
    } else {
        null
    }
    val latest = entry.latestRoom
    val totalUnread = entry.totalUnread
    val hasMentionMe = entry.hasMentionMe
    val hasMentionAll = entry.hasMentionAll

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (highlightAlphaState != null) {
                    Modifier.drawBehind {
                        val a = highlightAlphaState.value
                        if (a > 0.01f) {
                            drawRect(highlightPrimary.copy(alpha = 0.16f * a))
                        }
                    }
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Messages,
                contentDescription = "群助手",
                tint = MiuixTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "群助手",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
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
                if (latestTimeText.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = latestTimeText,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val textOptions = LocalChatTextDisplayOptions.current
                val summary = remember(entry.rooms.size, hasMentionMe, hasMentionAll, latest, chatColors, textOptions) {
                    buildAnnotatedString {
                        when {
                            hasMentionMe -> withStyle(
                                SpanStyle(color = chatColors.mentionAccent, fontWeight = FontWeight.SemiBold),
                            ) {
                                append("[有人@我] ")
                            }
                            hasMentionAll -> withStyle(
                                SpanStyle(color = chatColors.mentionAccent, fontWeight = FontWeight.SemiBold),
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
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (totalUnread > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    val badgeBg = if (hasMentionMe) {
                        chatColors.unreadBadge
                    } else {
                        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                    }
                    val badgeFg = if (hasMentionMe) {
                        chatColors.onUnreadBadge
                    } else {
                        MiuixTheme.colorScheme.surface
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (totalUnread > 99) "99+" else totalUnread.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeFg,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinnedPushpinIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(14.dp)
            .drawWithCache {
                val sx = size.width / 24f
                val sy = size.height / 24f
                val path = Path().apply {
                    moveTo(7.5f * sx, 3.5f * sy)
                    lineTo(16.5f * sx, 3.5f * sy)
                    lineTo(16.5f * sx, 6.0f * sy)
                    lineTo(14.8f * sx, 6.0f * sy)
                    lineTo(14.8f * sx, 11.5f * sy)
                    lineTo(18.0f * sx, 14.5f * sy)
                    lineTo(18.0f * sx, 16.2f * sy)
                    lineTo(13.0f * sx, 16.2f * sy)
                    lineTo(12.0f * sx, 22.0f * sy)
                    lineTo(11.0f * sx, 16.2f * sy)
                    lineTo(6.0f * sx, 16.2f * sy)
                    lineTo(6.0f * sx, 14.5f * sy)
                    lineTo(9.2f * sx, 11.5f * sy)
                    lineTo(9.2f * sx, 6.0f * sy)
                    lineTo(7.5f * sx, 6.0f * sy)
                    close()
                }
                val pivot = Offset(size.width / 2f, size.height / 2f)
                onDrawBehind {
                    withTransform({
                        rotate(degrees = 45f, pivot = pivot)
                    }) {
                        drawPath(path = path, color = tint)
                    }
                }
            },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoomRow(
    room: Room,
    draftPreview: String? = null,
    selected: Boolean,
    highlighted: Boolean = false,
    notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    notifyPriority: Int = 3,
    is24Hour: Boolean = true,
    nowEpochMs: Long = System.currentTimeMillis(),
    ongoingVoiceCount: Int = 0,
    joinedHereVoice: Boolean = false,
    onOpenRoom: (Long) -> Unit,
    onLongClickRoom: (Long) -> Unit,
) {
    val isRoomMuted = room.isMutedIn(notificationMode, notifyPriority)
    val isRoomBlocked = room.isBlockedIn(notificationMode)
    val chatColors = LocalChatColors.current
    val highlightPrimary = MiuixTheme.colorScheme.primary
    var highlightActivated by remember { mutableStateOf(false) }
    if (highlighted) highlightActivated = true
    val highlightAlphaState = if (highlightActivated) {
        animateFloatAsState(
            targetValue = if (highlighted) 1f else 0f,
            animationSpec = tween(durationMillis = if (highlighted) 180 else 550),
            label = "android_room_row_highlight",
        )
    } else {
        null
    }
    val baseBg = if (selected) {
        MiuixTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        Color.Transparent
    }
    val roomId = room.roomId
    val onRowClick = remember(roomId, onOpenRoom) { { onOpenRoom(roomId) } }
    val onRowLongClick = remember(roomId, onLongClickRoom) { { onLongClickRoom(roomId) } }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (baseBg != Color.Transparent) Modifier.background(baseBg) else Modifier)
            .then(
                if (highlightAlphaState != null) {
                    Modifier.drawBehind {
                        val a = highlightAlphaState.value
                        if (a > 0.01f) {
                            drawRect(highlightPrimary.copy(alpha = 0.16f * a))
                        }
                    }
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                onClick = onRowClick,
                onLongClick = onRowLongClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatAvatar(
            id = room.roomId,
            name = room.roomName,
            isGroup = room.isGroup,
            size = 48.dp,
            online = room.online,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = room.roomName,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (ongoingVoiceCount > 0 || joinedHereVoice) {
                    Spacer(modifier = Modifier.width(6.dp))
                    VoiceGroupListBadge(
                        memberCount = ongoingVoiceCount.coerceAtLeast(1),
                        joinedHere = joinedHereVoice,
                    )
                }
                if (isRoomBlocked) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoomBadgeTagShape)
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = room.effectiveNotifyMode.shortLabel,
                            fontSize = 10.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                val hasBrightUnread = room.unreadCount > 0 && !isRoomMuted && !isRoomBlocked
                val formattedTime = remember(room.utime, room.lastMessage.timestamp, is24Hour, nowEpochMs) {
                    MessageFormatter.formatRoomListTimestamp(
                        room = room,
                        is24Hour = is24Hour,
                        nowEpochMs = nowEpochMs,
                    )
                }
                Text(
                    text = formattedTime,
                    fontSize = 12.sp,
                    color = if (hasBrightUnread) {
                        chatColors.unreadBadge
                    } else {
                        MiuixTheme.colorScheme.onBackgroundVariant
                    },
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val textOptions = LocalChatTextDisplayOptions.current
                val summary = remember(draftPreview, room.effectiveMention, room.isGroup, room.lastMessage, chatColors, textOptions) {
                    buildAnnotatedString {
                        if (!draftPreview.isNullOrBlank()) {
                            withStyle(SpanStyle(color = chatColors.mentionAccent, fontWeight = FontWeight.SemiBold)) {
                                append("[草稿] ")
                            }
                            append(draftPreview)
                        } else {
                            when (room.effectiveMention) {
                                MentionType.ME -> withStyle(SpanStyle(color = chatColors.mentionAccent, fontWeight = FontWeight.SemiBold)) {
                                    append("[有人@我] ")
                                }
                                MentionType.ALL -> withStyle(SpanStyle(color = chatColors.mentionAccent, fontWeight = FontWeight.SemiBold)) {
                                    append("[@全体成员] ")
                                }
                                MentionType.NONE -> Unit
                            }
                            if (room.isGroup && room.lastMessage.username.isNotBlank()) {
                                append("${MessageFormatter.localizeLastMessageUsername(room.lastMessage.username)}: ")
                            }
                            append(
                                MessageTextPostProcessor.processPlainPreviewText(
                                    MessageFormatter.toPlainPreviewText(room.lastMessage.content),
                                    textOptions,
                                ),
                            )
                        }
                    }
                }
                Text(
                    text = summary,
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (room.isPinned) {
                    Spacer(modifier = Modifier.width(8.dp))
                    PinnedPushpinIcon(
                        tint = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.75f),
                    )
                }
                if (room.unreadCount > 0 && !isRoomBlocked) {
                    Spacer(modifier = Modifier.width(if (room.isPinned) 6.dp else 8.dp))
                    val badgeBg = if (isRoomMuted) {
                        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                    } else {
                        chatColors.unreadBadge
                    }
                    val badgeFg = if (isRoomMuted) {
                        MiuixTheme.colorScheme.surface
                    } else {
                        chatColors.onUnreadBadge
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (room.unreadCount > 99) "99+" else room.unreadCount.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeFg,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RoomNotifyModeSection(
    room: Room,
    onSelectMode: (RoomNotifyMode) -> Unit,
) {
    val activeMode = room.effectiveNotifyMode
    if (room.isGroup) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "群消息设置",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            RoomNotifyMode.optionsFor(isGroup = true).forEach { mode ->
                val selected = activeMode == mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) MiuixTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            else MiuixTheme.colorScheme.surfaceContainerHigh,
                        )
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Icon(
                            imageVector = MiuixIcons.Ok,
                            contentDescription = "已选中",
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "消息免打扰",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = "开启后接收消息但不弹出提醒",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            GlassSwitch(
                checked = room.isMuted,
                onCheckedChange = { muted ->
                    onSelectMode(if (muted) RoomNotifyMode.RECEIVE_NO_NOTIFY else RoomNotifyMode.NOTIFY)
                },
            )
        }
    }
}

@Composable
internal fun RoomPrioritySection(
    room: Room,
    onSelectPriority: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "通知优先级",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            (1..5).forEach { level ->
                val selected = room.priority == level
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.surfaceContainerHigh,
                        )
                        .clickable { onSelectPriority(level) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = level.toString(),
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistorySyncProgressBanner(
    progress: HistorySyncProgress,
    isStopping: Boolean = false,
    onStop: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val fraction = if (progress.totalRooms > 0) {
        (progress.completedRooms.toFloat() / progress.totalRooms.toFloat()).coerceIn(0.04f, 1f)
    } else {
        null
    }
    val titleText = if (progress.reason == "reconnect") {
        "断线重连，正在同步历史消息"
    } else {
        "正在同步近期会话历史"
    }
    val detailText = when {
        progress.phase == "scanning" || progress.totalRooms <= 0 -> "正在扫描会话更新…"
        progress.currentRoomName.isNotBlank() ->
            "已完成 ${progress.completedRooms}/${progress.totalRooms} · 新增 ${progress.syncedMessages} 条 (${progress.currentRoomName})"
        else -> "已完成 ${progress.completedRooms}/${progress.totalRooms} · 新增 ${progress.syncedMessages} 条"
    }
    GlassCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MediaLoadingSpinner(
                    progress = fraction,
                    size = 18.dp,
                    strokeWidth = 2.dp,
                    showBackdrop = false,
                    ringColor = MiuixTheme.colorScheme.primary,
                    trackColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.2f),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = titleText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = detailText,
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isStopping, onClick = onStop),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Close,
                        contentDescription = "停止拉取历史",
                        tint = if (isStopping) {
                            MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.45f)
                        } else {
                            MiuixTheme.colorScheme.onBackgroundVariant
                        },
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            if (fraction != null) {
                val animatedFraction by animateFloatAsState(
                    targetValue = fraction,
                    animationSpec = tween(durationMillis = 180),
                    label = "android_sync_progress",
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedFraction)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoomActionDialog(
    room: Room,
    chatGroups: List<ChatGroup>,
    notificationMode: NotificationMode,
    isFetchingCloudHistory: Boolean = false,
    isStoppingCloudHistory: Boolean = false,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleRead: () -> Unit,
    onSetNotifyMode: (RoomNotifyMode) -> Unit,
    onSetPriority: (Int) -> Unit,
    onToggleGroup: (String) -> Unit,
    onFetchCloudHistory: () -> Unit = {},
    onStopCloudHistory: () -> Unit = {},
    onIgnoreRoom: () -> Unit,
) {
    CenteredDialog(
        show = true,
        title = room.roomName,
        summary = if (notificationMode == NotificationMode.QQ_NATIVE) {
            "当前通知：${room.effectiveNotifyMode.label}"
        } else {
            "当前通知优先级：级别 ${room.priority}"
        },
        onDismissRequest = onDismiss,
        scrollableBody = true,
        footer = {
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = if (room.isPinned) "取消置顶" else "置顶该会话",
                onClick = onTogglePin,
            )
            GroupDivider()
            BasicComponent(
                title = if (room.unreadCount > 0 || room.effectiveMention != MentionType.NONE) "标为已读" else "标为未读",
                onClick = onToggleRead,
            )
            GroupDivider()
            if (notificationMode == NotificationMode.QQ_NATIVE) {
                RoomNotifyModeSection(
                    room = room,
                    onSelectMode = onSetNotifyMode,
                )
            } else {
                RoomPrioritySection(
                    room = room,
                    onSelectPriority = onSetPriority,
                )
            }
            if (chatGroups.isNotEmpty()) {
                GroupDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(
                        text = "加入/移出分组",
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        chatGroups.forEach { group ->
                            val inGroup = room.roomId in group.rooms
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (inGroup) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.surfaceContainerHigh,
                                    )
                                    .clickable { onToggleGroup(group.name) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = group.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (inGroup) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
            GroupDivider()
            BasicComponent(
                title = when {
                    isStoppingCloudHistory -> "正在停止拉取…"
                    isFetchingCloudHistory -> "取消拉取云端历史"
                    else -> "拉取云端历史消息"
                },
                summary = if (isFetchingCloudHistory) {
                    "正在拉取该会话历史记录，点击停止"
                } else {
                    "从 QQ 服务器同步本会话漏收的历史消息"
                },
                onClick = {
                    if (isFetchingCloudHistory) {
                        if (!isStoppingCloudHistory) onStopCloudHistory()
                    } else {
                        onFetchCloudHistory()
                    }
                },
            )
            GroupDivider()
            BasicComponent(
                title = "忽略该会话",
                onClick = onIgnoreRoom,
            )
        }
    }
}

@Composable
private fun RoomNotificationJumpPill(
    banner: RoomListNotificationBanner,
    onJump: () -> Unit,
    onDismiss: () -> Unit,
) {
    val chatColors = LocalChatColors.current
    val accent = if (banner.hasMentionMe) chatColors.mentionAccent else MiuixTheme.colorScheme.primary
    val tintAlpha = if (banner.hasMentionMe) 0.16f else 0.14f
    val bg = accent
        .copy(alpha = tintAlpha)
        .compositeOver(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f))

    Row(
        modifier = Modifier
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, accent.copy(alpha = 0.35f), CircleShape)
            .clickable(onClick = onJump)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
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
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (banner.hasMentionMe) chatColors.mentionAccent else MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (banner.totalUnreadCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (banner.hasMentionMe) chatColors.mentionAccent else chatColors.unreadBadge)
                    .padding(horizontal = 7.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (banner.totalUnreadCount > 99) "99+" else banner.totalUnreadCount.toString(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = chatColors.onUnreadBadge,
                    maxLines = 1,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Close,
                contentDescription = "忽略提示",
                tint = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoomListSearchEntryRow(
    entry: RoomListSearchEntry,
    activeKeyword: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val chatColors = LocalChatColors.current
    val highlightColor = MiuixTheme.colorScheme.primary
    val annotatedTitle = remember(entry.displayName, activeKeyword, highlightColor) {
        buildSearchHighlightedText(entry.displayName, activeKeyword, highlightColor)
    }
    val annotatedSubtitle = remember(entry.subtitle, activeKeyword, highlightColor) {
        buildSearchHighlightedText(entry.subtitle, activeKeyword, highlightColor)
    }
    val rowBg = if (selected) {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatAvatar(
            id = entry.id,
            name = entry.displayName,
            isGroup = entry.isGroup,
            size = 44.dp,
            online = entry.online,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = annotatedTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = annotatedSubtitle,
                    fontSize = 12.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (entry.unreadCount > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(chatColors.unreadBadge)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (entry.unreadCount > 99) "99+" else entry.unreadCount.toString(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = chatColors.onUnreadBadge,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RoomSearchMessageGroupRow(
    group: RoomMessageSearchGroup,
    onClick: () -> Unit,
) {
    val latest = group.latestMessage
    val timeLabel = remember(group.latestTime, latest?.date, latest?.timestamp) {
        formatGlobalSearchTime(group.latestTime, latest?.date.orEmpty(), latest?.timestamp.orEmpty())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatAvatar(
            id = group.roomId,
            name = group.roomName,
            isGroup = group.isGroup,
            size = 44.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = group.roomName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (timeLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = timeLabel,
                        fontSize = 11.5.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = group.formatSummaryText(),
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = MiuixIcons.ChevronForward,
            contentDescription = "查看该会话聊天记录",
            tint = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun RoomSearchMessagesDetailDialog(
    store: AppStore,
    group: RoomMessageSearchGroup,
    keyword: String,
    senderId: Long?,
    startTime: Long?,
    endTime: Long?,
    onJumpToMessage: (Message) -> Unit,
    onOpenRoomDirect: () -> Unit,
    onDismiss: () -> Unit,
) {
    var allMessages by remember(group.roomId, keyword, senderId, startTime, endTime) {
        mutableStateOf(group.messages)
    }
    var visibleLimit by remember(group.roomId, keyword, senderId, startTime, endTime) {
        mutableIntStateOf(30)
    }
    var totalCount by remember(group.roomId, keyword, senderId, startTime, endTime) {
        mutableIntStateOf(group.matchCount)
    }
    var isCountExact by remember(group.roomId, keyword, senderId, startTime, endTime) {
        mutableStateOf(group.isCountExact)
    }
    var isResolvingDetail by remember(group.roomId, keyword, senderId, startTime, endTime) {
        mutableStateOf(true)
    }
    var isLoadingMore by remember(group.roomId, keyword, senderId, startTime, endTime) {
        mutableStateOf(false)
    }
    var hasMoreRemote by remember(group.roomId, keyword, senderId, startTime, endTime) {
        mutableStateOf(false)
    }
    var fetchedOffset by remember(group.roomId, keyword, senderId, startTime, endTime) {
        mutableIntStateOf(0)
    }
    var lastFetchedMessage by remember(group.roomId, keyword, senderId, startTime, endTime) {
        mutableStateOf<Message?>(null)
    }

    LaunchedEffect(group.roomId, keyword, senderId, startTime, endTime) {
        isResolvingDetail = true
        val snapshot = store.resolveRoomSearchMessagesDetail(
            roomId = group.roomId,
            keyword = keyword,
            senderId = senderId,
            startTime = startTime,
            endTime = endTime,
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

    val summaryText = remember(keyword, totalCount, isCountExact, isResolvingDetail) {
        val countPart = when {
            isCountExact -> "共 $totalCount 条相关聊天记录"
            isResolvingDetail -> "正在统计总数…"
            else -> "共 $totalCount+ 条相关聊天记录"
        }
        if (keyword.isNotBlank()) "「$keyword」· $countPart" else countPart
    }

    CenteredDialog(
        show = true,
        title = group.roomName,
        summary = summaryText,
        onDismissRequest = onDismiss,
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
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isResolvingDetail) "正在检索该会话聊天记录…" else "未找到匹配的历史消息",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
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
                                senderId = senderId,
                                startTime = startTime,
                                endTime = endTime,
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
            LazyColumn(
                state = detailListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScrollbar(detailListState, compact = true),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(
                    items = displayedMessages,
                    key = { index, msg ->
                        if (msg.id.isNotBlank()) {
                            "room_search_detail_${msg.roomId}_${msg.id}"
                        } else {
                            "room_search_detail_blank_${index}_${msg.roomId}_${msg.time}"
                        }
                    },
                    contentType = { _, _ -> "room_search_detail_row" },
                ) { index, msg ->
                    if (index > 0) {
                        GroupDivider()
                    }
                    RoomSearchDetailMessageRow(
                        msg = msg,
                        activeKeyword = keyword,
                        onClick = { onJumpToMessage(msg) },
                    )
                }
                if (isLoadingMore || (isResolvingDetail && displayedMessages.isNotEmpty())) {
                    item(key = "room_search_detail_loading_more", contentType = "loading_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "正在加载更多聊天记录…",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomSearchDetailMessageRow(
    msg: Message,
    activeKeyword: String,
    onClick: () -> Unit,
) {
    val textOptions = LocalChatTextDisplayOptions.current
    val previewText = remember(msg.id, msg.content, msg.code, msg.isMarkdown, msg.files, textOptions) {
        MessageTextPostProcessor.processPlainPreviewText(
            MessageFormatter.toPlainPreviewText(msg.content, msg.code, isMarkdown = msg.isMarkdown),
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
    val highlightColor = MiuixTheme.colorScheme.primary
    val annotatedPreview = remember(previewText, activeKeyword, highlightColor) {
        buildSearchHighlightedText(previewText, activeKeyword, highlightColor)
    }
    val timeLabel = remember(msg.time, msg.date, msg.timestamp) {
        formatGlobalSearchTime(msg.time, msg.date, msg.timestamp)
    }
    val senderLabel = msg.username.ifBlank { msg.senderId.toString() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoomCandidateItemShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        ChatAvatar(
            id = msg.senderId,
            name = senderLabel,
            isGroup = false,
            size = 36.dp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = senderLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (timeLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = timeLabel,
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = annotatedPreview,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
