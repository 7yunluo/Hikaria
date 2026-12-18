// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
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
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.SearchTimeRange
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun GlobalSearchDialog(
    store: AppStore,
    initialQuery: String = "",
    onJumpToMessage: (roomId: Long, messageId: String, roomName: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var queryInput by remember { mutableStateOf(initialQuery) }
    var selectedRange by remember { mutableStateOf(SearchTimeRange.ALL) }
    var showSenderFilter by remember { mutableStateOf(false) }
    var senderFilterInput by remember { mutableStateOf("") }
    var selectedSender by remember { mutableStateOf<UserSearchCandidate?>(null) }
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

    fun triggerSearch(loadMore: Boolean, explicitSenderId: Long? = resolvedSenderId) {
        val kw = queryInput.trim()
        val (startTime, endTime) = selectedRange.computeBounds()
        if (kw.isEmpty() && explicitSenderId == null && startTime == null) return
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

    val results = store.globalSearchResults

    CenteredDialog(
        show = true,
        title = "全局消息搜索",
        summary = "跨全部群聊与私聊检索历史记录，点击结果定位上下文",
        onDismissRequest = onDismiss,
        footer = {
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextField(
                value = queryInput,
                onValueChange = { queryInput = it },
                modifier = Modifier.weight(1f),
                label = "输入消息关键词…",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            val canSearch = queryInput.isNotBlank() ||
                selectedRange != SearchTimeRange.ALL ||
                resolvedSenderId != null
            TextButton(
                text = if (store.isGlobalSearching) "搜索中" else "搜索",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = canSearch && !store.isGlobalSearching,
                onClick = { triggerSearch(loadMore = false) },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        val filterScrollState = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScrollbar(filterScrollState, compact = true, bottomPadding = 0.dp)
                .horizontalScroll(filterScrollState),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SearchTimeRange.entries.forEach { range ->
                val selected = range == selectedRange
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.surfaceContainerHigh,
                        )
                        .clickable {
                            selectedRange = range
                            if (queryInput.isNotBlank() || range != SearchTimeRange.ALL || resolvedSenderId != null) {
                                triggerSearch(loadMore = false)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = range.label,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
            val senderChipActive = showSenderFilter || resolvedSenderId != null
            val senderChipText = selectedSender?.let { "发信人: ${it.displayName}" }
                ?: resolvedSenderId?.let { "发信人: $it" }
                ?: "按发信人筛选"
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (senderChipActive) {
                            MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MiuixTheme.colorScheme.surfaceContainerHigh
                        },
                    )
                    .clickable { showSenderFilter = !showSenderFilter }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = senderChipText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (senderChipActive) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurface
                    },
                )
            }
        }

        if (showSenderFilter) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TextField(
                    value = senderFilterInput,
                    onValueChange = { next ->
                        senderFilterInput = next
                        selectedSender = null
                    },
                    modifier = Modifier.weight(1f),
                    label = "发送人备注 / 昵称 / QQ 号（可选）",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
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
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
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

        Spacer(modifier = Modifier.height(8.dp))

        if (store.isGlobalSearching && results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "正在全局检索历史消息…",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
        } else if (results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (hasSearched) "未找到符合条件的消息" else "输入关键词或选择时间范围后点击「搜索」",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
        } else {
            Text(
                text = "已加载 ${results.size} 条匹配消息",
                fontSize = 11.5.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            val resultsListState = rememberLazyListState()
            LazyColumn(
                state = resultsListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 380.dp)
                    .verticalScrollbar(resultsListState, compact = true),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(
                    items = results,
                    key = { index, msg ->
                        if (msg.id.isNotBlank()) {
                            "${msg.roomId}:${msg.id}"
                        } else {
                            "blank:${index}:${msg.roomId}:${msg.time}"
                        }
                    },
                ) { _, msg ->
                    val roomLabel = remember(msg.roomId, msg.roomName, store.rooms, store.contacts) {
                        resolveSearchRoomLabel(msg, store.rooms, store.contacts)
                    }
                    GlobalSearchMessageRow(
                        msg = msg,
                        roomLabel = roomLabel,
                        activeKeyword = activeKeyword,
                        onClick = {
                            onJumpToMessage(msg.roomId, msg.id, msg.roomName ?: roomLabel)
                        },
                    )
                }
                if (store.globalSearchHasMore) {
                    item(key = "global_search_load_more") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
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
        }
    }
}

@Composable
internal fun GlobalSearchMessageRow(
    msg: Message,
    roomLabel: String,
    activeKeyword: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textOptions = LocalChatTextDisplayOptions.current
    val previewText = remember(msg.id, msg.content, msg.code, msg.isMarkdown, textOptions) {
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        ChatAvatar(
            id = msg.senderId,
            name = msg.username.ifBlank { msg.senderId.toString() },
            isGroup = false,
            size = 38.dp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = msg.username.ifBlank { msg.senderId.toString() },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = roomLabel,
                        fontSize = 10.5.sp,
                        color = MiuixTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = timeLabel,
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = annotatedPreview,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun resolveSearchRoomLabel(
    msg: Message,
    rooms: List<Room>,
    contacts: List<ContactItem>,
): String {
    msg.roomName?.takeIf { it.isNotBlank() }?.let { return it }
    rooms.firstOrNull { it.roomId == msg.roomId }?.roomName?.takeIf { it.isNotBlank() }?.let { return it }
    contacts.firstOrNull { it.id == msg.roomId }?.name?.takeIf { it.isNotBlank() }?.let { return it }
    if (msg.roomId == 0L) return "未知会话"
    return if (msg.roomId < 0L) "群聊 ${abs(msg.roomId)}" else "QQ ${msg.roomId}"
}

internal fun formatGlobalSearchTime(epochMs: Long, date: String, timestamp: String): String {
    if (epochMs > 0L) {
        val normalized = if (epochMs < 10_000_000_000L) epochMs * 1000L else epochMs
        return SimpleDateFormat("MM/dd HH:mm", Locale.CHINA).format(Date(normalized))
    }
    return listOf(date, timestamp).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "" }
}

internal fun buildSearchHighlightedText(
    source: String,
    keyword: String,
    highlightColor: Color,
): AnnotatedString {
    val cleanKw = keyword.trim()
    if (cleanKw.isEmpty()) return AnnotatedString(source)
    return buildAnnotatedString {
        var cursor = 0
        val lowerSrc = source.lowercase()
        val lowerKw = cleanKw.lowercase()
        while (cursor < source.length) {
            val matchIdx = lowerSrc.indexOf(lowerKw, startIndex = cursor)
            if (matchIdx < 0) {
                append(source.substring(cursor))
                break
            }
            if (matchIdx > cursor) {
                append(source.substring(cursor, matchIdx))
            }
            val endIdx = (matchIdx + cleanKw.length).coerceAtMost(source.length)
            withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) {
                append(source.substring(matchIdx, endIdx))
            }
            cursor = endIdx
        }
    }
}
