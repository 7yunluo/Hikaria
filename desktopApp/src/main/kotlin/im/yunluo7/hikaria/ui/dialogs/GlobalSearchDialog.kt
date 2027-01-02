// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.UserSearchCandidate
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.SearchTimeRange
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopHorizontalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField

@Composable
fun GlobalSearchDialog(
    store: AppStore,
    initialQuery: String = "",
    onJumpToMessage: (roomId: Long, messageId: String, roomName: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var queryInput by remember { mutableStateOf(initialQuery) }
    var selectedRange by remember { mutableStateOf(SearchTimeRange.ALL) }
    var senderFilterInput by remember { mutableStateOf("") }
    var selectedSender by remember { mutableStateOf<UserSearchCandidate?>(null) }
    var showSenderFilter by remember { mutableStateOf(false) }
    var activeKeyword by remember { mutableStateOf(initialQuery.trim()) }
    var hasSearched by remember { mutableStateOf(false) }

    val allGroupMembers = remember(store.groupMembersByRoom) {
        store.groupMembersByRoom.values.flatten()
    }
    val senderCandidates = remember(
        senderFilterInput,
        selectedSender,
        store.contacts,
        store.rooms,
        allGroupMembers,
    ) {
        if (senderFilterInput.isBlank() || selectedSender != null) {
            emptyList()
        } else {
            UserSearchMatcher.searchUserCandidates(
                query = senderFilterInput,
                contacts = store.contacts,
                rooms = store.rooms,
                groupMembers = allGroupMembers,
                limit = 8,
            )
        }
    }
    val resolvedSenderId = remember(
        selectedSender,
        senderFilterInput,
        store.contacts,
        store.rooms,
        allGroupMembers,
    ) {
        selectedSender?.userId ?: UserSearchMatcher.resolveExactOrSingleUserId(
            input = senderFilterInput,
            contacts = store.contacts,
            rooms = store.rooms,
            groupMembers = allGroupMembers,
        )
    }

    fun triggerSearch(
        loadMore: Boolean,
        showEmptyHint: Boolean = false,
        explicitSenderId: Long? = resolvedSenderId,
    ) {
        val kw = queryInput.trim()
        val (startTime, endTime) = selectedRange.computeBounds()
        if (kw.isEmpty() && explicitSenderId == null && startTime == null) {
            if (showEmptyHint) {
                val hint = if (senderFilterInput.isNotBlank()) {
                    "请从候选列表中选择发送者，或输入完整 QQ 号"
                } else {
                    "请输入关键词、发送者或选择时间范围"
                }
                store.emitLocalToast(hint)
            }
            return
        }
        activeKeyword = kw
        hasSearched = true
        store.searchMessagesGlobal(
            keyword = kw,
            roomId = 0L,
            senderId = explicitSenderId,
            startTime = startTime,
            endTime = endTime,
            loadMore = loadMore,
        )
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank() && !hasSearched) {
            triggerSearch(loadMore = false)
        }
    }

    DisposableEffect(store) {
        onDispose {
            store.clearGlobalSearch()
        }
    }

    val results = store.globalSearchResults
    val roomNameById = remember(store.rooms) {
        store.rooms.associate { it.roomId to it.roomName }
    }

    DesktopModalDialog(
        title = "全局消息搜索",
        subtitle = if (store.isBridgeConnected) "搜索远端与本地已缓存的聊天记录" else "当前离线，仅搜索本地已缓存消息",
        onDismiss = onDismiss,
        width = 620.dp,
        maxHeight = 680.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DesktopSearchField(
                query = queryInput,
                onQueryChange = { queryInput = it },
                placeholder = "输入消息关键词（Enter 搜索）",
                onSubmit = { triggerSearch(loadMore = false, showEmptyHint = true) },
                modifier = Modifier
                    .weight(1f)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                            triggerSearch(loadMore = false, showEmptyHint = true)
                            true
                        } else {
                            false
                        }
                    },
            )
            TextButton(
                text = if (store.isGlobalSearching) "搜索中" else "搜索",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = { triggerSearch(loadMore = false, showEmptyHint = true) },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        val filterScrollState = rememberScrollState()
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(filterScrollState)
                    .padding(bottom = if (filterScrollState.maxValue > 0) 6.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchTimeRange.entries.forEach { range ->
                    val selected = range == selectedRange
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) liuli.brand else liuli.hoverOverlay)
                            .clickable {
                                selectedRange = range
                                triggerSearch(loadMore = false)
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = range.label,
                            fontSize = 11.sp,
                            color = if (selected) liuli.onBrand else liuli.onGlass,
                        )
                    }
                }
                val senderChipActive = showSenderFilter || resolvedSenderId != null
                val senderChipText = selectedSender?.let { "发送者: ${it.displayName}" }
                    ?: resolvedSenderId?.let { "发送者: $it" }
                    ?: "按发送者"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (senderChipActive) liuli.brand.copy(alpha = 0.22f) else liuli.hoverOverlay)
                        .clickable { showSenderFilter = !showSenderFilter }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = senderChipText,
                        fontSize = 11.sp,
                        color = if (senderChipActive) liuli.brand else liuli.onGlass,
                    )
                }
            }
            DesktopHorizontalScrollbarOverlay(scrollState = filterScrollState, compact = true)
        }

        if (showSenderFilter) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DesktopCompactTextField(
                    value = senderFilterInput,
                    onValueChange = { next ->
                        senderFilterInput = next
                        selectedSender = null
                    },
                    placeholder = "输入发送者备注 / 昵称 / QQ 号（留空则不限）",
                    onSubmit = { triggerSearch(loadMore = false, showEmptyHint = true) },
                    modifier = Modifier.weight(1f),
                )
                if (senderFilterInput.isNotBlank() || selectedSender != null) {
                    TextButton(
                        text = "清除",
                        onClick = {
                            senderFilterInput = ""
                            selectedSender = null
                            if (queryInput.isNotBlank() || selectedRange != SearchTimeRange.ALL) {
                                triggerSearch(loadMore = false, explicitSenderId = null)
                            }
                        },
                    )
                }
            }
            if (senderCandidates.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(liuli.surfaceCard)
                        .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    senderCandidates.forEach { candidate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedSender = candidate
                                    senderFilterInput = candidate.displayName
                                    triggerSearch(loadMore = false, explicitSenderId = candidate.userId)
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ChatAvatar(
                                id = candidate.userId,
                                name = candidate.displayName,
                                isGroup = false,
                                size = 24.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = candidate.displayName,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = candidate.subtitle,
                                    fontSize = 10.5.sp,
                                    color = liuli.onGlassSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (results.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when {
                        store.isGlobalSearching -> "正在搜索…"
                        !hasSearched -> "输入关键词或选择时间范围后开始搜索"
                        else -> "未找到匹配的消息"
                    },
                    fontSize = 13.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        } else {
            val resultsListState = rememberLazyListState()
            Box(modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
                LazyColumn(
                    state = resultsListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                items(
                    items = results,
                    key = { "${it.roomId}_${it.id}" },
                    contentType = { "search_result" },
                ) { msg ->
                    val resolvedRoomName = msg.roomName?.takeIf { it.isNotBlank() }
                        ?: roomNameById[msg.roomId]
                        ?: msg.roomId.toString()
                    val textOptions = LocalChatTextDisplayOptions.current
                    val previewText = remember(msg.content, msg.code, msg.isMarkdown, textOptions) {
                        MessageTextPostProcessor.processPlainPreviewText(
                            MessageFormatter.toPlainPreviewText(msg.content, msg.code, msg.isMarkdown),
                            textOptions,
                        ).ifBlank { MessageTextPostProcessor.processPlainPreviewText(msg.content, textOptions) }
                    }
                    val dateLabel = remember(msg.time, msg.timestamp) {
                        if (msg.time > 0L) formatDialogEpochMsMdHm(msg.time)
                        else msg.timestamp
                    }
                    val highlightedPreview = remember(previewText, activeKeyword, liuli.brand, liuli.onGlass) {
                        buildAnnotatedString {
                            if (activeKeyword.isBlank()) {
                                append(previewText)
                            } else {
                                val lower = previewText.lowercase()
                                val q = activeKeyword.lowercase()
                                var cursor = 0
                                while (true) {
                                    val idx = lower.indexOf(q, cursor)
                                    if (idx < 0) break
                                    append(previewText.substring(cursor, idx))
                                    withStyle(
                                        SpanStyle(
                                            color = liuli.brand,
                                            fontWeight = FontWeight.Bold,
                                            background = liuli.brand.copy(alpha = 0.16f),
                                        ),
                                    ) {
                                        append(previewText.substring(idx, idx + q.length))
                                    }
                                    cursor = idx + q.length
                                }
                                if (cursor < previewText.length) append(previewText.substring(cursor))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(liuli.surfaceCardSubtle)
                            .clickable {
                                onJumpToMessage(msg.roomId, msg.id, resolvedRoomName)
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ChatAvatar(
                            id = msg.roomId,
                            name = resolvedRoomName,
                            isGroup = msg.roomId < 0L,
                            size = 34.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "$resolvedRoomName · ${msg.username.ifBlank { msg.senderId.toString() }}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = dateLabel,
                                    fontSize = 11.sp,
                                    color = liuli.onGlassSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = highlightedPreview,
                                fontSize = 12.sp,
                                color = liuli.onGlass,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (store.globalSearchHasMore) {
                    item(key = "load_more", contentType = "footer") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextButton(
                                text = if (store.isGlobalSearching) "加载中…" else "加载更多结果",
                                enabled = !store.isGlobalSearching,
                                onClick = { triggerSearch(loadMore = true) },
                            )
                        }
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(listState = resultsListState)
            }
        }
    }
}
