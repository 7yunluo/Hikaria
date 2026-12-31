// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ai.AiChatSearchEngine
import im.yunluo7.hikaria.ai.AiChatSearchPhase
import im.yunluo7.hikaria.ai.AiSearchMatchItem
import im.yunluo7.hikaria.ai.AiSearchRelevance
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GlassCard
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val AndroidAiAccentViolet = Color(0xFFA855F7)
private val AndroidAiAccentCyan = Color(0xFF38BDF8)

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.androidAiChatSearchItems(
    store: AppStore,
    selectedRoomId: Long?,
    onOpenAiSettings: () -> Unit,
    onJumpMatch: (AiSearchMatchItem) -> Unit,
) {
    val aiModel = store.prefsState.aiConfig.defaultModel
    val state = store.aiChatSearchState

    if (!aiModel.isConfigured) {
        item(key = "android_ai_search_unconfigured", contentType = "ai_search_card") {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "✦ 尚未配置 AI 接口",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "AI 模糊检索使用你自己的 API 模型来拆解线索并筛选聊天上下文，请先前往「设置 → 更多功能 → AI 配置」完成配置。",
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            text = "前往配置 AI",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            minHeight = 36.dp,
                            onClick = onOpenAiSettings,
                        )
                    }
                }
            }
        }
        return
    }

    item(key = "android_ai_search_scope", contentType = "ai_search_scope") {
        AndroidAiSearchRoomScopeCard(
            store = store,
            selectedRoomId = selectedRoomId,
            enabled = !state.isRunning,
        )
    }

    if (state.phase == AiChatSearchPhase.IDLE) {
        item(key = "android_ai_search_guide", contentType = "ai_search_card") {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "✦ AI 模糊检索模式",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AndroidAiAccentViolet,
                        )
                        Text(
                            text = "· ${aiModel.model}",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "想不起原话也没关系，直接描述大致话题、事件或时间印象，点击搜索或「检索」即可让 AI 在历史记录中帮你定位。",
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "试试这样搜：",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                        AiChatSearchEngine.EXAMPLE_PROMPTS.forEach { example ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                                    .clickable {
                                        store.updateRoomQuery(example)
                                        store.runAiChatSearch(example)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "“$example”",
                                    fontSize = 12.5.sp,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    if (state.isRunning) {
        item(key = "android_ai_search_running", contentType = "ai_search_card") {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MediaLoadingSpinner(
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = AndroidAiAccentViolet,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (state.phase) {
                                    AiChatSearchPhase.PLANNING -> "1/3 正在理解你的模糊描述…"
                                    AiChatSearchPhase.RECALLING -> "2/3 正在高效检索历史对话…"
                                    AiChatSearchPhase.RERANKING -> "3/3 AI 正在阅读上下文精排…"
                                    else -> "AI 检索中…"
                                },
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            if (state.statusDetail.isNotBlank()) {
                                Text(
                                    text = state.statusDetail,
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            text = "停止",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE53935),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFFE53935).copy(alpha = 0.12f))
                                .clickable { store.stopAiChatSearch() }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    if (state.keywords.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.keywords.take(10).forEach { kw ->
                                AndroidAiClueChip(text = kw)
                            }
                        }
                    }
                }
            }
        }
        return
    }

    if (state.phase == AiChatSearchPhase.FAILED) {
        item(key = "android_ai_search_error", contentType = "ai_search_card") {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "AI 检索失败",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE53935),
                    )
                    Text(
                        text = state.errorMessage.orEmpty().ifBlank { "发生未知错误，请稍后重试" },
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            text = "重新检索",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            minHeight = 34.dp,
                            onClick = { store.runAiChatSearch(store.roomQuery.ifBlank { state.query }) },
                        )
                    }
                }
            }
        }
        return
    }

    item(key = "android_ai_search_summary", contentType = "ai_search_card") {
        val borderBrush = Brush.linearGradient(
            listOf(AndroidAiAccentCyan.copy(alpha = 0.45f), AndroidAiAccentViolet.copy(alpha = 0.45f)),
        )
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .border(1.dp, borderBrush, RoundedCornerShape(16.dp)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "✦ AI 检索结果",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AndroidAiAccentViolet,
                    )
                    if (state.searchSourceLabel.isNotBlank()) {
                        Text(
                            text = "${state.searchSourceLabel} · ${state.candidateClusterCount} 段",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                }
                if (state.summary.isNotBlank()) {
                    Text(
                        text = state.summary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
                if (state.keywords.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        state.keywords.take(10).forEach { kw ->
                            AndroidAiClueChip(text = kw)
                        }
                    }
                }
            }
        }
    }

    itemsIndexed(
        items = state.matches,
        key = { idx, item -> "android_ai_match:${item.roomId}:${item.messageId}:$idx" },
        contentType = { _, _ -> "ai_search_match" },
    ) { _, match ->
        AndroidAiSearchMatchCard(
            match = match,
            onClick = { onJumpMatch(match) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AndroidAiSearchRoomScopeCard(
    store: AppStore,
    selectedRoomId: Long?,
    enabled: Boolean,
) {
    val targetIds = store.aiChatSearchTargetRoomIds
    val roomsById = remember(store.rooms) { store.rooms.associateBy { it.roomId } }
    val selectedRooms = remember(targetIds, roomsById) {
        targetIds.mapNotNull { id ->
            roomsById[id] ?: im.yunluo7.hikaria.model.Room(
                roomId = id,
                roomName = if (id < 0L) "群聊 ${kotlin.math.abs(id)}" else "QQ $id",
            )
        }
    }
    val currentRoom = remember(selectedRoomId, roomsById) {
        selectedRoomId?.let { roomsById[it] }
    }
    var pickerExpanded by remember { mutableStateOf(false) }
    var filterText by remember { mutableStateOf("") }
    val pickerRooms = remember(pickerExpanded, filterText, store.rooms, targetIds) {
        if (!pickerExpanded) {
            emptyList()
        } else {
            val kw = filterText.trim()
            store.rooms
                .asSequence()
                .filter { r ->
                    r.roomId != 0L && (
                        kw.isEmpty() ||
                            r.roomName.contains(kw, ignoreCase = true) ||
                            r.roomId.toString().contains(kw) ||
                            kotlin.math.abs(r.roomId).toString().contains(kw)
                        )
                }
                .sortedWith(
                    compareByDescending<im.yunluo7.hikaria.model.Room> { it.roomId in targetIds }
                        .thenByDescending { it.utime },
                )
                .take(50)
                .toList()
        }
    }

    val state = store.aiChatSearchState
    val scopeChangedAfterResult = state.phase == AiChatSearchPhase.COMPLETED &&
        state.targetRoomIds != targetIds &&
        store.roomQuery.isNotBlank()

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (selectedRooms.isEmpty()) "检索范围：全部会话" else "检索范围：已指定 ${selectedRooms.size} 个聊天",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
                if (scopeChangedAfterResult && enabled) {
                    Text(
                        text = "按新范围重搜",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AndroidAiAccentViolet,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AndroidAiAccentViolet.copy(alpha = 0.14f))
                            .clickable { store.runAiChatSearch(store.roomQuery) }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val isAll = selectedRooms.isEmpty()
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (isAll) {
                                AndroidAiAccentViolet.copy(alpha = 0.16f)
                            } else {
                                MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                            },
                        )
                        .border(
                            0.75.dp,
                            if (isAll) AndroidAiAccentViolet.copy(alpha = 0.45f) else MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f),
                            CircleShape,
                        )
                        .clickable(enabled = enabled) {
                            store.clearAiChatSearchTargetRooms()
                            pickerExpanded = false
                        }
                        .padding(horizontal = 10.dp, vertical = 4.5.dp),
                ) {
                    Text(
                        text = "全部",
                        fontSize = 12.sp,
                        fontWeight = if (isAll) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isAll) AndroidAiAccentViolet else MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }

                if (currentRoom != null && currentRoom.roomId !in targetIds) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                            .border(0.75.dp, MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f), CircleShape)
                            .clickable(enabled = enabled) {
                                store.toggleAiChatSearchTargetRoom(currentRoom.roomId)
                            }
                            .padding(horizontal = 10.dp, vertical = 4.5.dp),
                    ) {
                        Text(
                            text = "当前：${currentRoom.roomName.take(8)}${if (currentRoom.roomName.length > 8) "…" else ""}",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }

                selectedRooms.forEach { room ->
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AndroidAiAccentViolet.copy(alpha = 0.15f))
                            .border(0.75.dp, AndroidAiAccentViolet.copy(alpha = 0.45f), CircleShape)
                            .clickable(enabled = enabled) {
                                store.toggleAiChatSearchTargetRoom(room.roomId)
                            }
                            .padding(start = 5.dp, end = 8.dp, top = 3.5.dp, bottom = 3.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ChatAvatar(
                            id = room.roomId,
                            name = room.roomName,
                            isGroup = room.isGroup,
                            size = 18.dp,
                        )
                        Text(
                            text = room.roomName.take(9) + if (room.roomName.length > 9) "…" else "",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = AndroidAiAccentViolet,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = "移除",
                            tint = AndroidAiAccentViolet.copy(alpha = 0.85f),
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (pickerExpanded) {
                                MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                            },
                        )
                        .border(
                            0.75.dp,
                            if (pickerExpanded) MiuixTheme.colorScheme.primary.copy(alpha = 0.45f) else MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f),
                            CircleShape,
                        )
                        .clickable(enabled = enabled) { pickerExpanded = !pickerExpanded }
                        .padding(horizontal = 10.dp, vertical = 4.5.dp),
                ) {
                    Text(
                        text = if (pickerExpanded) "收起列表" else "+ 指定聊天",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (pickerExpanded) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                    )
                }
            }

            AnimatedVisibility(
                visible = pickerExpanded && enabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextField(
                        value = filterText,
                        onValueChange = { filterText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = "筛选群聊或联系人名称…",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (pickerRooms.isEmpty()) {
                            Text(
                                text = "没有匹配的会话",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            )
                        } else {
                            pickerRooms.forEach { room ->
                                val picked = room.roomId in targetIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (picked) AndroidAiAccentViolet.copy(alpha = 0.14f) else Color.Transparent)
                                        .clickable { store.toggleAiChatSearchTargetRoom(room.roomId) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ChatAvatar(
                                        id = room.roomId,
                                        name = room.roomName,
                                        isGroup = room.isGroup,
                                        size = 26.dp,
                                    )
                                    Text(
                                        text = room.roomName.ifBlank { room.roomId.toString() },
                                        fontSize = 13.sp,
                                        fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (picked) AndroidAiAccentViolet else MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (picked) "✓" else if (room.isGroup) "群" else "私聊",
                                        fontSize = 11.5.sp,
                                        fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                                        color = if (picked) AndroidAiAccentViolet else MiuixTheme.colorScheme.onBackgroundVariant,
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "最多可同时指定 6 个聊天",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (targetIds.isNotEmpty()) {
                                Text(
                                    text = "清空",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                    modifier = Modifier.clickable { store.clearAiChatSearchTargetRooms() },
                                )
                            }
                            Text(
                                text = "完成",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AndroidAiAccentViolet,
                                modifier = Modifier.clickable { pickerExpanded = false },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AndroidAiClueChip(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        color = AndroidAiAccentViolet,
        modifier = Modifier
            .clip(CircleShape)
            .background(AndroidAiAccentViolet.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 2.5.dp),
    )
}

@Composable
private fun AndroidAiSearchMatchCard(
    match: AiSearchMatchItem,
    onClick: () -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    val relevanceColor = when (match.relevance) {
        AiSearchRelevance.HIGH -> AndroidAiAccentViolet
        AiSearchRelevance.MEDIUM -> primary
        AiSearchRelevance.LOW -> MiuixTheme.colorScheme.onBackgroundVariant
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChatAvatar(
                    id = match.roomId,
                    name = match.roomName,
                    isGroup = match.isGroup,
                    size = 28.dp,
                )
                Text(
                    text = match.roomName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = match.relevance.label,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = relevanceColor,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(relevanceColor.copy(alpha = 0.13f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            Text(
                text = match.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (match.reason.isNotBlank()) {
                Text(
                    text = match.reason,
                    fontSize = 12.sp,
                    lineHeight = 17.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "↗ ${match.senderName}：${match.quote}",
                    fontSize = 12.sp,
                    color = primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (match.timeText.isNotBlank()) {
                    Text(
                        text = match.timeText,
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
