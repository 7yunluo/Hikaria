// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GlassCard
import im.yunluo7.hikaria.ui.components.GlassSearchField
import im.yunluo7.hikaria.ui.components.GroupedListRowContainer
import im.yunluo7.hikaria.ui.components.TitleCollapse
import im.yunluo7.hikaria.ui.components.ValueText
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

@Composable
fun ContactsScreen(
    store: AppStore,
    topPadding: Dp,
    bottomSpacer: Dp,
    collapse: TitleCollapse,
    onOpenContact: (ContactItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tabIndex by rememberSaveable { mutableIntStateOf(0) } // 0: 好友, 1: 群聊
    var showRequestsDialog by remember { mutableStateOf(false) }
    var profileTarget by remember { mutableStateOf<UserProfileTarget?>(null) }
    var groupProfileTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
    val pendingRequestCount = store.systemRequests.size
    val q = store.contactQuery.trim().lowercase()
    val filtered = remember(store.contacts, tabIndex, q) {
        store.contacts.filter { item ->
            val matchesType = if (tabIndex == 0) !item.isGroup else item.isGroup
            val matchesQuery = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.id.toString().contains(q) ||
                item.signature.lowercase().contains(q)
            matchesType && matchesQuery
        }
    }
    val grouped = remember(filtered, tabIndex) {
        filtered.groupBy { it.category.ifEmpty { if (tabIndex == 0) "好友" else "群聊" } }
    }

    val contactsListState = rememberLazyListState()
    LazyColumn(
        state = contactsListState,
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(collapse.connection)
            .verticalScrollbar(contactsListState),
        contentPadding = PaddingValues(top = topPadding + 6.dp, bottom = bottomSpacer),
    ) {
        item(key = "contact_search") {
            GlassSearchField(
                query = store.contactQuery,
                onQueryChange = store::updateContactQuery,
                label = "搜索好友、群名或号码",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }

        item(key = "contact_segment") {
            SegmentedSelector(
                options = listOf("好友", "群聊"),
                selectedIndex = tabIndex,
                onSelect = { tabIndex = it },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }

        if (store.isBridgeConnected || pendingRequestCount > 0 || store.contacts.isNotEmpty()) {
            item(key = "system_requests") {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    BasicComponent(
                        title = "验证消息",
                        summary = if (pendingRequestCount > 0) "$pendingRequestCount 条待处理" else "查看好友与加群申请",
                        endActions = {
                            ValueText(if (pendingRequestCount > 0) "$pendingRequestCount" else "查看")
                        },
                        onClick = { showRequestsDialog = true },
                    )
                }
            }
        }

        grouped.forEach { (category, items) ->
            item(key = "cat_header_$category", contentType = "section_header") {
                SmallTitle(text = "$category (${items.size})")
            }
            itemsIndexed(
                items = items,
                key = { _, contact -> "contact_${contact.isGroup}_${contact.id}" },
                contentType = { _, _ -> "contact_row" },
            ) { index, contact ->
                GroupedListRowContainer(
                    isFirst = index == 0,
                    isLast = index == items.lastIndex,
                ) {
                    ContactRow(
                        contact = contact,
                        onClick = { onOpenContact(contact) },
                        onAvatarClick = when {
                            !contact.isGroup && contact.id > 0L -> {
                                {
                                    profileTarget = UserProfileTarget(
                                        userId = contact.id,
                                        nameHint = contact.name,
                                    )
                                }
                            }
                            contact.isGroup && contact.id < 0L -> {
                                {
                                    groupProfileTarget = contact.id to contact.name
                                }
                            }
                            else -> null
                        },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "contact_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "没有找到匹配的联系人",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
            }
        }
    }

    if (showRequestsDialog) {
        SystemRequestsDialog(
            store = store,
            onDismiss = { showRequestsDialog = false },
        )
    }

    profileTarget?.let { target ->
        UserProfileDialog(
            target = target,
            store = store,
            onDismiss = { profileTarget = null },
            onStartPrivateChat = { uid, displayName ->
                profileTarget = null
                store.openPrivateChat(uid, displayName)
            },
        )
    }

    groupProfileTarget?.let { (roomId, groupName) ->
        GroupProfileDialog(
            roomId = roomId,
            nameHint = groupName,
            store = store,
            isAlreadyInGroupChat = false,
            onDismiss = { groupProfileTarget = null },
            onOpenGroupChat = { gid ->
                groupProfileTarget = null
                store.openRoom(gid)
            },
            onOpenUserProfile = { tgt ->
                groupProfileTarget = null
                profileTarget = tgt
            },
        )
    }
}

@Composable
fun SegmentedSelector(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (selected) MiuixTheme.colorScheme.primary
                        else MiuixTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ContactRow(
    contact: ContactItem,
    onClick: () -> Unit,
    onAvatarClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatAvatar(
            id = contact.id,
            name = contact.name,
            isGroup = contact.isGroup,
            size = 44.dp,
            online = contact.online,
            modifier = Modifier
                .clip(CircleShape)
                .then(if (onAvatarClick != null) Modifier.clickable(onClick = onAvatarClick) else Modifier),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = contact.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = abs(contact.id).toString(),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
            val subtitle: String? = if (contact.isGroup) {
                if (contact.memberCount > 0) "${contact.memberCount} 位成员" else "群聊"
            } else {
                contact.signature.ifEmpty {
                    when (contact.online) {
                        true -> "在线"
                        false -> "离线"
                        null -> null
                    }
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
