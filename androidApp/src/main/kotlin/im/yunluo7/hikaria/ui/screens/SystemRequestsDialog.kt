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
import im.yunluo7.hikaria.model.SystemRequest
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SystemRequestsDialog(
    store: AppStore,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(Unit) {
        store.refreshSystemRequests(showErrorToast = true)
    }

    val requests = store.systemRequests

    CenteredDialog(
        show = true,
        title = "验证消息",
        summary = "好友添加请求与群聊邀请/入群审批",
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when {
                    store.isLoadingSystemRequests -> "正在加载验证消息…"
                    requests.isEmpty() -> "当前没有待处理申请"
                    else -> "共 ${requests.size} 条待处理"
                },
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
            TextButton(
                text = "刷新",
                enabled = !store.isLoadingSystemRequests && store.isBridgeConnected,
                onClick = { store.refreshSystemRequests(showErrorToast = true) },
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (requests.isEmpty() && !store.isLoadingSystemRequests) {
            Text(
                text = "暂无待处理的验证消息",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.padding(vertical = 20.dp),
            )
        } else {
            val reqListState = rememberLazyListState()
            LazyColumn(
                state = reqListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScrollbar(reqListState, compact = true),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(requests, key = { it.flag }) { req ->
                    SystemRequestCard(
                        request = req,
                        isHandling = req.flag in store.handlingSystemRequestFlags,
                        onApprove = { store.handleSystemRequest(req, accept = true) },
                        onReject = { store.handleSystemRequest(req, accept = false) },
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        }
    }
}

@Composable
private fun SystemRequestCard(
    request: SystemRequest,
    isHandling: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val isGroupReq = request.requestType == "group"
    val avatarId = if (isGroupReq && request.subType == "invite" && request.groupId > 0L) {
        -request.groupId
    } else {
        request.userId
    }
    val displayTitle = request.nickname.ifBlank { request.userId.toString() }
    val description = when {
        request.requestType == "friend" -> {
            if (request.source.isNotBlank()) "好友申请 · 来源: ${request.source}" else "请求添加你为好友"
        }
        request.subType == "add" -> "申请加入群: ${request.groupName.ifBlank { request.groupId.toString() }}"
        request.subType == "invite" -> "邀请你加入群: ${request.groupName.ifBlank { request.groupId.toString() }}"
        else -> "群系统通知 (${request.groupId})"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChatAvatar(
                id = avatarId,
                name = displayTitle,
                isGroup = isGroupReq && request.subType == "invite",
                size = 38.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$displayTitle (${request.userId})",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (request.comment.isNotBlank()) {
            Text(
                text = "附言: ${request.comment}",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                text = "拒绝",
                enabled = !isHandling,
                onClick = onReject,
            )
            Spacer(modifier = Modifier.width(6.dp))
            TextButton(
                text = if (isHandling) "处理中…" else "同意",
                enabled = !isHandling,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onApprove,
            )
        }
    }
}
