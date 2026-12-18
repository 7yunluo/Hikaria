// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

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
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupHonorDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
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
            .onSuccess { board ->
                boardCache[cat] = board
            }
            .onFailure { err ->
                errorText = err.message ?: "获取群荣誉失败"
            }
        isLoading = false
    }

    LaunchedEffect(roomId, selectedCategory) {
        store.loadGroupMembersIfNeeded(roomId)
        loadCategory(selectedCategory, force = false)
    }

    val currentBoard = boardCache[selectedCategory]

    DesktopModalDialog(
        title = "群荣誉 · $groupName",
        subtitle = selectedCategory.subtitle,
        onDismiss = onDismiss,
        width = 600.dp,
        maxHeight = 680.dp,
        headerActions = {
            TextButton(
                text = "刷新",
                enabled = !isLoading,
                onClick = { scope.launch { loadCategory(selectedCategory, force = true) } },
            )
            TextButton(
                text = "浏览器打开",
                onClick = {
                    DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.groupHonor(rawGroupId).url)
                    store.emitLocalToast("已在系统浏览器中打开群荣誉页面")
                },
            )
        },
    ) {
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
                        .background(if (active) liuli.brand else liuli.hoverOverlay)
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = cat.label,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) liuli.onBrand else liuli.onGlass,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                    Text("正在加载${selectedCategory.label}榜单…", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            errorText != null -> {
                Column(
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(errorText.orEmpty(), fontSize = 13.sp, color = liuli.onGlassSecondary)
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(
                        text = "重试",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = { scope.launch { loadCategory(selectedCategory, force = true) } },
                    )
                }
            }
            currentBoard == null || (currentBoard.currentTalkative == null && currentBoard.members.isEmpty()) -> {
                Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    Text("暂无「${selectedCategory.label}」荣誉记录", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            else -> {
                val honorListState = rememberLazyListState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 490.dp),
                ) {
                    LazyColumn(
                        state = honorListState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                    val talkative = currentBoard.currentTalkative
                    if (talkative != null) {
                        item(key = "current-talkative", contentType = "honor_talkative") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.40f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        onOpenUserProfile(
                                            UserProfileTarget(
                                                userId = talkative.userId,
                                                nameHint = talkative.nickname,
                                                sourceGroupId = roomId,
                                            ),
                                        )
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ChatAvatar(
                                    id = talkative.userId,
                                    name = talkative.nickname,
                                    isGroup = false,
                                    size = 44.dp,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "当前龙王",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFF59E0B),
                                    )
                                    Text(
                                        text = talkative.nickname,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (talkative.description.isNotBlank()) {
                                        Text(
                                            text = talkative.description,
                                            fontSize = 12.sp,
                                            color = liuli.onGlassSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(
                        items = currentBoard.members,
                        key = { idx, m -> "${m.userId}_$idx" },
                        contentType = { _, _ -> "honor_member" },
                    ) { idx, member ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(liuli.surfaceCard)
                                .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                                .clickable {
                                    onOpenUserProfile(
                                        UserProfileTarget(
                                            userId = member.userId,
                                            nameHint = member.nickname,
                                            sourceGroupId = roomId,
                                        ),
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (idx < 3) liuli.brand else liuli.onGlassSecondary,
                                modifier = Modifier.width(28.dp),
                            )
                            ChatAvatar(
                                id = member.userId,
                                name = member.nickname,
                                isGroup = false,
                                size = 34.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = member.nickname,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "QQ ${member.userId}",
                                    fontSize = 11.sp,
                                    color = liuli.onGlassSecondary,
                                )
                            }
                            if (member.description.isNotBlank()) {
                                Text(
                                    text = member.description,
                                    fontSize = 11.5.sp,
                                    color = liuli.brand,
                                )
                            }
                        }
                    }
                }
                DesktopVerticalScrollbarOverlay(listState = honorListState)
            }
        }
    }
    }
}
