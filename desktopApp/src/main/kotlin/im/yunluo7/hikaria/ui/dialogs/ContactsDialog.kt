// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.Messages
import kotlin.math.abs

@Composable
fun ContactsDialog(
    store: AppStore,
    onOpenContact: (ContactItem) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var tabIndex by remember { mutableIntStateOf(0) } // 0 好友, 1 群聊, 2 验证消息
    val requests = store.systemRequests

    LaunchedEffect(tabIndex, store.isBridgeConnected) {
        if (tabIndex == 2 && store.isBridgeConnected) {
            store.refreshSystemRequests(showErrorToast = false)
        }
    }

    val q = store.contactQuery.trim().lowercase()
    val filteredContacts = remember(store.contacts, tabIndex, q) {
        if (tabIndex >= 2) emptyList()
        else store.contacts.filter { c ->
            val matchType = if (tabIndex == 0) !c.isGroup else c.isGroup
            val matchQuery = q.isEmpty() ||
                c.name.lowercase().contains(q) ||
                c.remark.lowercase().contains(q) ||
                abs(c.id).toString().contains(q) ||
                c.signature.lowercase().contains(q)
            matchType && matchQuery
        }
    }
    val groupedContacts = remember(filteredContacts, tabIndex) {
        filteredContacts.groupBy {
            it.category.ifBlank { if (tabIndex == 0) "好友" else "群聊" }
        }
    }

    DesktopModalDialog(
        title = "通讯录",
        subtitle = "好友 ${store.contacts.count { !it.isGroup }} · 群聊 ${store.contacts.count { it.isGroup }} · 待处理申请 ${requests.size}",
        onDismiss = onDismiss,
        width = 600.dp,
        maxHeight = 680.dp,
        headerActions = {
            TextButton(
                text = "刷新",
                onClick = {
                    if (tabIndex == 2) store.refreshSystemRequests(showErrorToast = true)
                    else store.refreshContacts()
                },
            )
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ContactTabChip("好友", tabIndex == 0) { tabIndex = 0 }
            ContactTabChip("群聊", tabIndex == 1) { tabIndex = 1 }
            ContactTabChip(
                label = if (requests.isNotEmpty()) "验证消息 (${requests.size})" else "验证消息",
                selected = tabIndex == 2,
            ) { tabIndex = 2 }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (tabIndex < 2) {
            DesktopSearchField(
                query = store.contactQuery,
                onQueryChange = store::updateContactQuery,
                placeholder = "搜索好友、群名或号码",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (filteredContacts.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                    Text("没有符合条件的联系人", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            } else {
                val contactsListState = rememberLazyListState()
                Box(modifier = Modifier.fillMaxWidth().heightIn(max = 450.dp)) {
                    LazyColumn(
                        state = contactsListState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                    groupedContacts.forEach { (category, list) ->
                        item(key = "header_$category") {
                            Text(
                                text = "$category (${list.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = liuli.onGlassSecondary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                        }
                        items(list, key = { "contact_${it.isGroup}_${it.id}" }) { contact ->
                            val rawId = abs(contact.id)
                            val menuItems = buildList {
                                add(LiuliContextMenuItem("打开会话", icon = MiuixIcons.Messages) {
                                    onOpenContact(contact)
                                    onDismiss()
                                })
                                if (!contact.isGroup) {
                                    add(LiuliContextMenuItem("查看资料", icon = MiuixIcons.ContactsCircle) {
                                        onOpenUserProfile(
                                            UserProfileTarget(userId = contact.id, nameHint = contact.name),
                                        )
                                    })
                                }
                            }
                            ContextMenuArea(items = { menuItems }) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(liuli.surfaceCardSubtle)
                                        .clickable {
                                            onOpenContact(contact)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ChatAvatar(
                                        id = contact.id,
                                        name = contact.name,
                                        isGroup = contact.isGroup,
                                        size = 36.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = contact.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = liuli.onGlass,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sub = buildList {
                                            add(if (contact.isGroup) "群 $rawId" else "QQ $rawId")
                                            if (contact.isGroup && contact.memberCount > 0) add("${contact.memberCount} 人")
                                            if (contact.signature.isNotBlank()) add(contact.signature)
                                        }.joinToString(" · ")
                                        Text(
                                            text = sub,
                                            fontSize = 11.sp,
                                            color = liuli.onGlassSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!contact.isGroup) {
                                        Text(
                                            text = "资料",
                                            fontSize = 11.sp,
                                            color = liuli.brand,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    onOpenUserProfile(
                                                        UserProfileTarget(userId = contact.id, nameHint = contact.name),
                                                    )
                                                }
                                                .padding(horizontal = 6.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    }
                    DesktopVerticalScrollbarOverlay(listState = contactsListState)
                }
            }
        } else {
            if (store.isLoadingSystemRequests && requests.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                    Text("正在拉取验证消息…", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            } else if (requests.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                    Text("暂无待处理的好友或加群验证消息", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            } else {
                val requestsListState = rememberLazyListState()
                Box(modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                    LazyColumn(
                        state = requestsListState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                    items(requests, key = { it.flag }) { req ->
                        val handling = req.flag in store.handlingSystemRequestFlags
                        val title = when (req.requestType) {
                            "group" -> "${req.nickname.ifBlank { req.userId.toString() }} 申请加入「${req.groupName.ifBlank { req.groupId.toString() }}」"
                            else -> "${req.nickname.ifBlank { req.userId.toString() }} 请求添加好友"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(liuli.surfaceCard)
                                .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ChatAvatar(
                                id = req.userId,
                                name = req.nickname.ifBlank { req.userId.toString() },
                                isGroup = false,
                                size = 36.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = liuli.onGlass,
                                )
                                val detail = buildList {
                                    add("QQ ${req.userId}")
                                    if (req.source.isNotBlank()) add("来源：${req.source}")
                                    if (req.comment.isNotBlank()) add("附言：${req.comment}")
                                }.joinToString(" · ")
                                Text(
                                    text = detail,
                                    fontSize = 11.sp,
                                    color = liuli.onGlassSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                text = "拒绝",
                                enabled = !handling,
                                onClick = { store.handleSystemRequest(req, accept = false) },
                            )
                            TextButton(
                                text = "同意",
                                enabled = !handling,
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = { store.handleSystemRequest(req, accept = true) },
                            )
                        }
                    }
                }
                DesktopVerticalScrollbarOverlay(listState = requestsListState)
            }
        }
    }
    }
}

@Composable
private fun ContactTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) liuli.brand else liuli.hoverOverlay)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) liuli.onBrand else liuli.onGlass,
        )
    }
}
