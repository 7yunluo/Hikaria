// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ai.AiChatSearchEngine
import im.yunluo7.hikaria.ai.AiChatSearchPhase
import im.yunluo7.hikaria.ai.AiSearchMatchItem
import im.yunluo7.hikaria.ai.AiSearchRelevance
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close

private val AiAccentViolet = Color(0xFFA855F7)
private val AiAccentCyan = Color(0xFF38BDF8)
private val AiCardShape = RoundedCornerShape(12.dp)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopAiChatSearchPanel(
    store: AppStore,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val aiModel = store.prefsState.aiConfig.defaultModel
    val state = store.aiChatSearchState
    val listState = rememberLazyListState()
    val aiBorderBrush = remember {
        Brush.linearGradient(listOf(AiAccentCyan.copy(alpha = 0.45f), AiAccentViolet.copy(alpha = 0.45f)))
    }

    Box(modifier = modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!aiModel.isConfigured) {
                item(key = "ai_search_unconfigured") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AiCardShape)
                            .background(liuli.surfaceCard)
                            .border(1.dp, aiBorderBrush, AiCardShape)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "✦ 尚未配置 AI 接口",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.onGlass,
                        )
                        Text(
                            text = "AI 模糊检索使用你自己的 API 模型来拆解线索并筛选聊天上下文，请先前往「设置 → 更多功能 → AI 配置」完成配置。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = liuli.onGlassSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                text = "前往配置 AI",
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                cornerRadius = 9.dp,
                                minHeight = 32.dp,
                                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                                onClick = onOpenAiSettings,
                            )
                        }
                    }
                }
                return@LazyColumn
            }

            item(key = "ai_search_scope") {
                DesktopAiSearchRoomScopeCard(
                    store = store,
                    enabled = !state.isRunning,
                )
            }

            if (state.phase == AiChatSearchPhase.IDLE) {
                item(key = "ai_search_guide") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AiCardShape)
                            .background(AiAccentViolet.copy(alpha = 0.08f))
                            .border(1.dp, aiBorderBrush, AiCardShape)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "✦ AI 模糊检索模式",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AiAccentViolet,
                            )
                            Text(
                                text = "· ${aiModel.model}",
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "忘记原话也没关系，直接描述大致话题、事件、人物或时间印象，按回车由 AI 拆解线索并在全库历史中精准定位。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = liuli.onGlassSecondary,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = "试试这样搜：",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = liuli.onGlassSecondary,
                            )
                            AiChatSearchEngine.EXAMPLE_PROMPTS.forEach { example ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(liuli.surfaceCard)
                                        .border(0.75.dp, liuli.hairline, RoundedCornerShape(8.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable {
                                            store.updateRoomQuery(example)
                                            store.runAiChatSearch(example)
                                        }
                                        .padding(horizontal = 9.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = "“$example”",
                                        fontSize = 11.5.sp,
                                        color = liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                return@LazyColumn
            }

            if (state.isRunning) {
                item(key = "ai_search_running") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AiCardShape)
                            .background(AiAccentViolet.copy(alpha = 0.09f))
                            .border(1.dp, aiBorderBrush, AiCardShape)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MediaLoadingSpinner(
                                size = 16.dp,
                                strokeWidth = 2.dp,
                                showBackdrop = false,
                                ringColor = AiAccentViolet,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (state.phase) {
                                        AiChatSearchPhase.PLANNING -> "1/3 正在理解你的模糊描述…"
                                        AiChatSearchPhase.RECALLING -> "2/3 正在高效检索历史对话…"
                                        AiChatSearchPhase.RERANKING -> "3/3 AI 正在阅读上下文精排…"
                                        else -> "AI 检索中…"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = liuli.onGlass,
                                )
                                if (state.statusDetail.isNotBlank()) {
                                    Text(
                                        text = state.statusDetail,
                                        fontSize = 11.sp,
                                        color = liuli.onGlassSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Text(
                                text = "停止",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFE53935),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFFE53935).copy(alpha = 0.12f))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { store.stopAiChatSearch() }
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        if (state.keywords.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                state.keywords.take(10).forEach { kw ->
                                    AiClueChip(text = kw)
                                }
                            }
                        }
                    }
                }
                return@LazyColumn
            }

            if (state.phase == AiChatSearchPhase.FAILED) {
                item(key = "ai_search_error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AiCardShape)
                            .background(Color(0xFFE53935).copy(alpha = 0.10f))
                            .border(1.dp, Color(0xFFE53935).copy(alpha = 0.30f), AiCardShape)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "AI 检索失败",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFE53935),
                        )
                        Text(
                            text = state.errorMessage.orEmpty().ifBlank { "发生未知错误，请稍后重试" },
                            fontSize = 11.5.sp,
                            lineHeight = 16.5.sp,
                            color = liuli.onGlass,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            TextButton(
                                text = "重新检索",
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                cornerRadius = 8.dp,
                                minHeight = 30.dp,
                                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                onClick = { store.runAiChatSearch(store.roomQuery.ifBlank { state.query }) },
                            )
                        }
                    }
                }
                return@LazyColumn
            }

            // COMPLETED state
            item(key = "ai_search_summary") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AiCardShape)
                        .background(AiAccentViolet.copy(alpha = 0.08f))
                        .border(1.dp, aiBorderBrush, AiCardShape)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "✦ AI 检索结果",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AiAccentViolet,
                        )
                        if (state.searchSourceLabel.isNotBlank()) {
                            Text(
                                text = "${state.searchSourceLabel} · ${state.candidateClusterCount} 段",
                                fontSize = 10.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                    }
                    if (state.summary.isNotBlank()) {
                        Text(
                            text = state.summary,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = liuli.onGlass,
                        )
                    }
                    if (state.keywords.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            state.keywords.take(10).forEach { kw ->
                                AiClueChip(text = kw)
                            }
                        }
                    }
                }
            }

            itemsIndexed(
                items = state.matches,
                key = { idx, item -> "${item.roomId}:${item.messageId}:$idx" },
                contentType = { _, _ -> "ai_search_match" },
            ) { _, match ->
                DesktopAiSearchMatchCard(
                    match = match,
                    onClick = {
                        store.openRoomAndJumpToMessage(match.roomId, match.messageId, match.roomName)
                    },
                )
            }
        }
        DesktopVerticalScrollbarOverlay(listState = listState, compact = true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopAiSearchRoomScopeCard(
    store: AppStore,
    enabled: Boolean,
) {
    val liuli = LocalLiuliPalette.current
    val targetIds = store.aiChatSearchTargetRoomIds
    val roomsById = remember(store.rooms) { store.rooms.associateBy { it.roomId } }
    val selectedRooms = remember(targetIds, roomsById) {
        targetIds.mapNotNull { id ->
            roomsById[id] ?: Room(roomId = id, roomName = if (id < 0L) "群聊 ${kotlin.math.abs(id)}" else "QQ $id")
        }
    }
    val currentRoom = remember(store.selectedRoomId, roomsById) {
        store.selectedRoomId?.let { roomsById[it] }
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
                    compareByDescending<Room> { it.roomId in targetIds }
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AiCardShape)
            .background(liuli.surfaceCard)
            .border(1.dp, liuli.hairline, AiCardShape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (selectedRooms.isEmpty()) "检索范围：全部会话" else "检索范围：已指定 ${selectedRooms.size} 个聊天",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = liuli.onGlassSecondary,
            )
            if (scopeChangedAfterResult && enabled) {
                Text(
                    text = "按新范围重搜",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AiAccentViolet,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(AiAccentViolet.copy(alpha = 0.14f))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { store.runAiChatSearch(store.roomQuery) }
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val isAll = selectedRooms.isEmpty()
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isAll) AiAccentViolet.copy(alpha = 0.16f) else liuli.surfaceCardSubtle)
                    .border(
                        0.75.dp,
                        if (isAll) AiAccentViolet.copy(alpha = 0.45f) else liuli.hairline,
                        CircleShape,
                    )
                    .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                    .clickable(enabled = enabled) {
                        store.clearAiChatSearchTargetRooms()
                        pickerExpanded = false
                    }
                    .padding(horizontal = 8.dp, vertical = 3.5.dp),
            ) {
                Text(
                    text = "全部",
                    fontSize = 11.sp,
                    fontWeight = if (isAll) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isAll) AiAccentViolet else liuli.onGlassSecondary,
                )
            }

            if (currentRoom != null && currentRoom.roomId !in targetIds) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(liuli.surfaceCardSubtle)
                        .border(0.75.dp, liuli.hairline, CircleShape)
                        .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                        .clickable(enabled = enabled) {
                            store.toggleAiChatSearchTargetRoom(currentRoom.roomId)
                        }
                        .padding(horizontal = 8.dp, vertical = 3.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "当前：${currentRoom.roomName.take(8)}${if (currentRoom.roomName.length > 8) "…" else ""}",
                        fontSize = 11.sp,
                        color = liuli.onGlass,
                        maxLines = 1,
                    )
                }
            }

            selectedRooms.forEach { room ->
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(AiAccentViolet.copy(alpha = 0.15f))
                        .border(0.75.dp, AiAccentViolet.copy(alpha = 0.45f), CircleShape)
                        .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                        .clickable(enabled = enabled) {
                            store.toggleAiChatSearchTargetRoom(room.roomId)
                        }
                        .padding(start = 4.dp, end = 6.dp, top = 2.5.dp, bottom = 2.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ChatAvatar(
                        id = room.roomId,
                        name = room.roomName,
                        isGroup = room.isGroup,
                        size = 16.dp,
                    )
                    Text(
                        text = room.roomName.take(9) + if (room.roomName.length > 9) "…" else "",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = AiAccentViolet,
                        maxLines = 1,
                    )
                    Icon(
                        imageVector = MiuixIcons.Close,
                        contentDescription = "移除",
                        tint = AiAccentViolet.copy(alpha = 0.85f),
                        modifier = Modifier.size(11.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (pickerExpanded) liuli.selectedContainer else liuli.surfaceCardSubtle)
                    .border(
                        0.75.dp,
                        if (pickerExpanded) liuli.brand.copy(alpha = 0.45f) else liuli.hairline,
                        CircleShape,
                    )
                    .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                    .clickable(enabled = enabled) { pickerExpanded = !pickerExpanded }
                    .padding(horizontal = 8.dp, vertical = 3.5.dp),
            ) {
                Text(
                    text = if (pickerExpanded) "收起列表" else "+ 指定聊天",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (pickerExpanded) liuli.brand else liuli.onGlass,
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
                    .clip(RoundedCornerShape(9.dp))
                    .background(liuli.surfaceCardSubtle)
                    .border(0.75.dp, liuli.hairline, RoundedCornerShape(9.dp))
                    .padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DesktopCompactTextField(
                    value = filterText,
                    onValueChange = { filterText = it },
                    placeholder = "筛选群聊或联系人名称…",
                    modifier = Modifier.fillMaxWidth(),
                )
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 176.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (pickerRooms.isEmpty()) {
                        Text(
                            text = "没有匹配的会话",
                            fontSize = 11.sp,
                            color = liuli.onGlassSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        )
                    } else {
                        pickerRooms.forEach { room ->
                            val picked = room.roomId in targetIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (picked) AiAccentViolet.copy(alpha = 0.14f) else Color.Transparent)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { store.toggleAiChatSearchTargetRoom(room.roomId) }
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                ChatAvatar(
                                    id = room.roomId,
                                    name = room.roomName,
                                    isGroup = room.isGroup,
                                    size = 22.dp,
                                )
                                Text(
                                    text = room.roomName.ifBlank { room.roomId.toString() },
                                    fontSize = 11.5.sp,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (picked) AiAccentViolet else liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (picked) "✓" else if (room.isGroup) "群" else "私聊",
                                    fontSize = 10.5.sp,
                                    fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                                    color = if (picked) AiAccentViolet else liuli.onGlassSecondary,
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
                        fontSize = 10.sp,
                        color = liuli.onGlassSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (targetIds.isNotEmpty()) {
                            Text(
                                text = "清空",
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                                modifier = Modifier
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { store.clearAiChatSearchTargetRooms() },
                            )
                        }
                        Text(
                            text = "完成",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AiAccentViolet,
                            modifier = Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { pickerExpanded = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiClueChip(text: String) {
    Text(
        text = text,
        fontSize = 10.sp,
        color = AiAccentViolet,
        modifier = Modifier
            .clip(CircleShape)
            .background(AiAccentViolet.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopAiSearchMatchCard(
    match: AiSearchMatchItem,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val relevanceColor = when (match.relevance) {
        AiSearchRelevance.HIGH -> AiAccentViolet
        AiSearchRelevance.MEDIUM -> liuli.brand
        AiSearchRelevance.LOW -> liuli.onGlassSecondary
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AiCardShape)
            .background(if (hovered) liuli.hoverOverlay else liuli.surfaceCard)
            .border(
                1.dp,
                if (hovered) AiAccentViolet.copy(alpha = 0.42f) else liuli.hairline,
                AiCardShape,
            )
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            ChatAvatar(
                id = match.roomId,
                name = match.roomName,
                isGroup = match.isGroup,
                size = 24.dp,
            )
            Text(
                text = match.roomName,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = liuli.onGlass,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = match.relevance.label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = relevanceColor,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(relevanceColor.copy(alpha = 0.13f))
                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
            )
        }
        Text(
            text = match.title,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = liuli.onGlass,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (match.reason.isNotBlank()) {
            Text(
                text = match.reason,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = liuli.onGlassSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(liuli.surfaceCardSubtle)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "↗ ${match.senderName}：${match.quote}",
                fontSize = 11.sp,
                color = liuli.brand,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (match.timeText.isNotBlank()) {
                Text(
                    text = match.timeText,
                    fontSize = 10.sp,
                    color = liuli.onGlassSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
