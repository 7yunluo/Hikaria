// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.GroupHonorBoard
import im.yunluo7.hikaria.model.GroupHonorCategory
import im.yunluo7.hikaria.model.QqWebAppTarget
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupHonorDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onOpenWebApp: (QqWebAppTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val rawGroupId = abs(roomId)

    var selectedCategory by remember(roomId) { mutableStateOf(GroupHonorCategory.TALKATIVE) }
    val boardCache = remember(roomId) { mutableStateMapOf<GroupHonorCategory, GroupHonorBoard>() }
    var isLoading by remember(roomId) { mutableStateOf(true) }
    var errorText by remember(roomId) { mutableStateOf<String?>(null) }

    suspend fun loadCategory(cat: GroupHonorCategory, force: Boolean) {
        if (!force && boardCache.containsKey(cat)) {
            errorText = null
            isLoading = false
            return
        }
        isLoading = true
        errorText = null
        store.fetchGroupHonor(roomId, cat)
            .onSuccess { boardCache[cat] = it }
            .onFailure { errorText = it.message ?: "获取群荣誉失败" }
        isLoading = false
    }

    LaunchedEffect(roomId, selectedCategory) {
        store.loadGroupMembersIfNeeded(roomId)
        loadCategory(selectedCategory, force = false)
    }

    val currentBoard = boardCache[selectedCategory]

    CenteredDialog(
        show = true,
        title = "群荣誉 · $groupName",
        summary = selectedCategory.subtitle,
        onDismissRequest = onDismiss,
        footer = {
            TextButton(text = "关闭", colors = ButtonDefaults.textButtonColorsPrimary(), onClick = onDismiss)
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                text = "刷新",
                enabled = !isLoading,
                onClick = { scope.launch { loadCategory(selectedCategory, force = true) } },
            )
            TextButton(
                text = "网页版",
                onClick = {
                    onDismiss()
                    onOpenWebApp(QqWebAppCatalog.groupHonor(rawGroupId))
                },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GroupHonorCategory.entries.forEach { cat ->
                val active = selectedCategory == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surfaceContainerHighest)
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = cat.label,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    Text("正在加载${selectedCategory.label}榜单…", fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                }
            }
            errorText != null -> {
                Column(
                    modifier = Modifier.fillMaxWidth().height(190.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(errorText.orEmpty(), fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(
                        text = "重试",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = { scope.launch { loadCategory(selectedCategory, force = true) } },
                    )
                }
            }
            currentBoard == null || (currentBoard.currentTalkative == null && currentBoard.members.isEmpty()) -> {
                Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    Text("暂无「${selectedCategory.label}」荣誉记录", fontSize = 13.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                }
            }
            else -> {
                val honorListState = rememberLazyListState()
                LazyColumn(
                    state = honorListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 420.dp)
                        .verticalScrollbar(honorListState, compact = true),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val talkative = currentBoard.currentTalkative
                    if (talkative != null) {
                        item(key = "current-talkative") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                                    .border(0.8.dp, Color(0xFFF59E0B).copy(alpha = 0.40f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        onOpenUserProfile(
                                            UserProfileTarget(
                                                userId = talkative.userId,
                                                nameHint = talkative.nickname,
                                                sourceGroupId = roomId,
                                            ),
                                        )
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ChatAvatar(
                                    id = talkative.userId,
                                    name = talkative.nickname,
                                    isGroup = false,
                                    size = 42.dp,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("当前龙王", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF59E0B))
                                    Text(
                                        text = talkative.nickname,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (talkative.description.isNotBlank()) {
                                        Text(
                                            text = talkative.description,
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(currentBoard.members, key = { idx, m -> "${m.userId}_$idx" }) { idx, member ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(10.dp))
                                .clickable {
                                    onOpenUserProfile(
                                        UserProfileTarget(
                                            userId = member.userId,
                                            nameHint = member.nickname,
                                            sourceGroupId = roomId,
                                        ),
                                    )
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (idx < 3) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onBackgroundVariant,
                                modifier = Modifier.width(28.dp),
                            )
                            ChatAvatar(id = member.userId, name = member.nickname, isGroup = false, size = 32.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = member.nickname,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "QQ ${member.userId}",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                            }
                            if (member.description.isNotBlank()) {
                                Text(
                                    text = member.description,
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
