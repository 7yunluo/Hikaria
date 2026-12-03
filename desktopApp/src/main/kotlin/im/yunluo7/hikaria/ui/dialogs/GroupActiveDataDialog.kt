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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class ActiveSortMode(val label: String) {
    RECENT("最近活跃"),
    INACTIVE("潜水时长"),
    JOIN_TIME("入群最早"),
    LEVEL("群等级"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupActiveDataDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val rawGroupId = abs(roomId)

    var sortMode by remember(roomId) { mutableStateOf(ActiveSortMode.RECENT) }
    var query by remember(roomId) { mutableStateOf("") }

    LaunchedEffect(roomId, store.isBridgeConnected) {
        store.loadGroupMembersIfNeeded(roomId, force = true)
    }

    val members = store.groupMembersByRoom[roomId].orEmpty()
    val friendRemarks = store.friendRemarksByUserId
    val nowMs = System.currentTimeMillis()
    val dayMs = 86_400_000L

    val stats = remember(members, nowMs) {
        val total = members.size
        val activeToday = members.count { normalizeEpochMs(it.lastSentTime) >= nowMs - dayMs }
        val active7d = members.count { normalizeEpochMs(it.lastSentTime) >= nowMs - 7 * dayMs }
        val active30d = members.count { normalizeEpochMs(it.lastSentTime) >= nowMs - 30 * dayMs }
        val silent30d = (total - active30d).coerceAtLeast(0)
        listOf(
            "总成员" to total,
            "24h 活跃" to activeToday,
            "7 天活跃" to active7d,
            "30 天活跃" to active30d,
            "30 天潜水" to silent30d,
        )
    }

    val sortedMembers = remember(members, sortMode, query, friendRemarks) {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            members
        } else {
            members.filter { m ->
                UserSearchMatcher.matchesGroupMember(
                    member = m,
                    query = q,
                    remark = friendRemarks[m.userId].orEmpty(),
                )
            }
        }
        when (sortMode) {
            ActiveSortMode.RECENT -> filtered.sortedByDescending { normalizeEpochMs(it.lastSentTime) }
            ActiveSortMode.INACTIVE -> filtered.sortedWith(
                compareBy<GroupMember> { normalizeEpochMs(it.lastSentTime) }.thenBy { it.displayName.lowercase() },
            )
            ActiveSortMode.JOIN_TIME -> filtered.sortedWith(
                compareBy<GroupMember> {
                    val jt = normalizeEpochMs(it.joinTime)
                    if (jt <= 0L) Long.MAX_VALUE else jt
                },
            )
            ActiveSortMode.LEVEL -> filtered.sortedWith(
                compareByDescending<GroupMember> { it.level.toIntOrNull() ?: 0 }
                    .thenByDescending { normalizeEpochMs(it.lastSentTime) },
            )
        }
    }

    DesktopModalDialog(
        title = "成员活跃数据 · $groupName",
        subtitle = "基于群成员最近发言、入群时间与群等级统计",
        onDismiss = onDismiss,
        width = 660.dp,
        maxHeight = 700.dp,
        headerActions = {
            TextButton(
                text = "刷新",
                onClick = { store.loadGroupMembersIfNeeded(roomId, force = true) },
            )
            TextButton(
                text = "浏览器打开",
                onClick = {
                    DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.groupActiveData(rawGroupId).url)
                    store.emitLocalToast("已在系统浏览器中打开成员活跃数据页面")
                },
            )
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            stats.forEach { (label, count) ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(liuli.surfaceCard)
                        .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = count.toString(),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = liuli.brand,
                    )
                    Text(
                        text = label,
                        fontSize = 10.5.sp,
                        color = liuli.onGlassSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                ActiveSortMode.entries.forEach { mode ->
                    val selected = sortMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) liuli.brand else liuli.hoverOverlay)
                            .clickable { sortMode = mode }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 11.5.sp,
                            color = if (selected) liuli.onBrand else liuli.onGlass,
                        )
                    }
                }
            }
            DesktopSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "搜索成员 / 备注 / QQ",
                modifier = Modifier.width(180.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (sortedMembers.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                Text("暂无成员活跃数据", fontSize = 13.sp, color = liuli.onGlassSecondary)
            }
        } else {
            val activeListState = rememberLazyListState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 450.dp),
            ) {
                LazyColumn(
                    state = activeListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                itemsIndexed(sortedMembers, key = { _, m -> m.userId }) { idx, member ->
                    val lastMs = normalizeEpochMs(member.lastSentTime)
                    val joinMs = normalizeEpochMs(member.joinTime)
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
                                        nameHint = member.displayName,
                                        sourceGroupId = roomId,
                                        roleHint = member.role,
                                        titleHint = member.title,
                                    ),
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "#${idx + 1}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.onGlassSecondary,
                            modifier = Modifier.width(32.dp),
                        )
                        ChatAvatar(
                            id = member.userId,
                            name = member.displayName,
                            isGroup = false,
                            size = 32.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = member.displayName,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (member.level.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0xFF3B82F6).copy(alpha = 0.16f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = "Lv.${member.level}",
                                            fontSize = 10.sp,
                                            color = Color(0xFF3B82F6),
                                        )
                                    }
                                }
                            }
                            val memberRemark = friendRemarks[member.userId]
                                ?.takeIf { it.isNotBlank() && it != member.displayName }
                            val baseLabel = if (joinMs > 0L) {
                                "入群 ${SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(joinMs))}"
                            } else {
                                "QQ ${member.userId}"
                            }
                            val joinLabel = if (memberRemark != null) "备注 $memberRemark · $baseLabel" else baseLabel
                            Text(
                                text = joinLabel,
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = formatRelativeActiveTime(lastMs, nowMs),
                            fontSize = 11.5.sp,
                            color = if (lastMs >= nowMs - 7 * dayMs) liuli.brand else liuli.onGlassSecondary,
                        )
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(listState = activeListState)
            }
        }
    }
}

private fun normalizeEpochMs(raw: Long): Long = when {
    raw <= 0L -> 0L
    raw < 10_000_000_000L -> raw * 1000L
    else -> raw
}

private fun formatRelativeActiveTime(lastMs: Long, nowMs: Long): String {
    if (lastMs <= 0L) return "暂无发言记录"
    val diffSec = ((nowMs - lastMs).coerceAtLeast(0L)) / 1000L
    return when {
        diffSec < 60L -> "刚刚活跃"
        diffSec < 3600L -> "${diffSec / 60L} 分钟前"
        diffSec < 86400L -> "${diffSec / 3600L} 小时前"
        diffSec < 30 * 86400L -> "${diffSec / 86400L} 天前"
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(lastMs))
    }
}
