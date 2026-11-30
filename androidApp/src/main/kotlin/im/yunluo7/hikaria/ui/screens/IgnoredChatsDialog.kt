// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

@Composable
fun IgnoredChatsDialog(
    store: AppStore,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(Unit) {
        store.refreshIgnoredChats(showErrorToast = true)
    }

    CenteredDialog(
        show = true,
        title = "已忽略的会话",
        summary = "取消忽略后，下次收到消息或重新添加会话将恢复显示",
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when {
                    store.isLoadingIgnoredChats -> "正在加载…"
                    store.ignoredChats.isEmpty() -> "暂无已忽略会话"
                    else -> "共 ${store.ignoredChats.size} 个"
                },
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
            TextButton(
                text = "刷新",
                enabled = !store.isLoadingIgnoredChats && store.isBridgeConnected,
                onClick = { store.refreshIgnoredChats(showErrorToast = true) },
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (store.ignoredChats.isEmpty() && !store.isLoadingIgnoredChats) {
            Text(
                text = "忽略名单为空",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.padding(vertical = 20.dp),
            )
        } else {
            val ignoredListState = rememberLazyListState()
            LazyColumn(
                state = ignoredListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScrollbar(ignoredListState, compact = true),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(store.ignoredChats, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChatAvatar(
                            id = item.id,
                            name = item.name,
                            isGroup = item.id < 0L,
                            size = 34.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${if (item.id < 0L) "群" else "QQ"} ${abs(item.id)}",
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                        TextButton(
                            text = "取消忽略",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { store.unignoreChat(item.id) },
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                text = "关闭",
                onClick = onDismiss,
            )
        }
    }
}
