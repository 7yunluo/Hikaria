// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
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
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GlassSwitchPreference
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ChatGroupManagerDialog(
    store: AppStore,
    onDismiss: () -> Unit,
) {
    var editingGroup by remember { mutableStateOf<ChatGroup?>(null) }
    var isCreating by remember { mutableStateOf(false) }

    if (isCreating || editingGroup != null) {
        ChatGroupEditorDialog(
            initialGroup = editingGroup,
            rooms = store.rooms.sortedWith(compareByDescending<Room> { it.isPinned }.thenByDescending { it.utime }),
            contacts = store.contacts,
            onSave = { name, includePersonal, selectedRoomIds ->
                val ok = if (isCreating) {
                    store.createChatGroup(name, includePersonal, selectedRoomIds)
                } else {
                    val original = editingGroup?.name.orEmpty()
                    store.updateChatGroup(original, name, includePersonal, selectedRoomIds)
                }
                if (ok) {
                    isCreating = false
                    editingGroup = null
                }
            },
            onCancel = {
                isCreating = false
                editingGroup = null
            },
        )
        return
    }

    CenteredDialog(
        show = true,
        title = "自定义会话分组",
        summary = "长按消息列表会话也可快捷加入或移出分组",
        onDismissRequest = onDismiss,
    ) {
        if (store.chatGroups.isEmpty()) {
            Text(
                text = "暂无自定义分组，点击下方「新建分组」创建。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.padding(vertical = 18.dp),
            )
        } else {
            val groupsListState = rememberLazyListState()
            LazyColumn(
                state = groupsListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScrollbar(groupsListState, compact = true),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(store.chatGroups, key = { it.name }) { group ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val desc = buildString {
                                append("${group.rooms.size} 个指定会话")
                                if (group.includeAllPersonal) append(" · 含全部私聊")
                            }
                            Text(
                                text = desc,
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                        TextButton(
                            text = "编辑",
                            onClick = { editingGroup = group },
                        )
                        TextButton(
                            text = "删除",
                            onClick = { store.deleteChatGroup(group.name) },
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                text = "+ 新建分组",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = { isCreating = true },
            )
            TextButton(
                text = "完成",
                onClick = onDismiss,
            )
        }
    }
}

@Composable
private fun ChatGroupEditorDialog(
    initialGroup: ChatGroup?,
    rooms: List<Room>,
    contacts: List<ContactItem>,
    onSave: (name: String, includeAllPersonal: Boolean, roomIds: List<Long>) -> Unit,
    onCancel: () -> Unit,
) {
    var name by remember(initialGroup) { mutableStateOf(initialGroup?.name.orEmpty()) }
    var includeAllPersonal by remember(initialGroup) { mutableStateOf(initialGroup?.includeAllPersonal == true) }
    var filterQuery by remember(initialGroup) { mutableStateOf("") }
    val selectedIds = remember(initialGroup) {
        mutableStateListOf<Long>().apply {
            initialGroup?.rooms?.let(::addAll)
        }
    }
    val contactsById = remember(contacts) { UserSearchMatcher.buildContactById(contacts) }
    val filteredRooms = remember(rooms, filterQuery, contactsById) {
        val q = filterQuery.trim().lowercase()
        if (q.isEmpty()) rooms
        else rooms.filter {
            UserSearchMatcher.matchesTarget(
                roomId = it.roomId,
                name = it.roomName,
                query = q,
                contact = contactsById[it.roomId],
            )
        }
    }

    CenteredDialog(
        show = true,
        title = if (initialGroup == null) "新建会话分组" else "编辑分组「${initialGroup.name}」",
        onDismissRequest = onCancel,
    ) {
        TextField(
            value = name,
            onValueChange = { if (it.length <= 20) name = it },
            modifier = Modifier.fillMaxWidth(),
            label = "分组名称",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        GlassSwitchPreference(
            title = "包含所有私聊",
            summary = "自动归入全部好友/私聊会话",
            checked = includeAllPersonal,
            onCheckedChange = { includeAllPersonal = it },
        )
        GroupDivider()
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "包含会话 (${selectedIds.size})",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        TextField(
            value = filterQuery,
            onValueChange = { filterQuery = it },
            modifier = Modifier.fillMaxWidth(),
            label = "筛选会话（备注 / 名称 / 号码）",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(6.dp))
        val editorRoomsListState = rememberLazyListState()
        LazyColumn(
            state = editorRoomsListState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .verticalScrollbar(editorRoomsListState, compact = true),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(filteredRooms, key = { it.roomId }) { room ->
                val checked = room.roomId in selectedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (checked) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                            else MiuixTheme.colorScheme.surfaceContainerHigh,
                        )
                        .clickable {
                            if (checked) selectedIds.remove(room.roomId) else selectedIds.add(room.roomId)
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChatAvatar(
                        id = room.roomId,
                        name = room.roomName,
                        isGroup = room.isGroup,
                        size = 28.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = room.roomName,
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (checked) MiuixTheme.colorScheme.primary
                                else MiuixTheme.colorScheme.surfaceVariant,
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = if (checked) "已选" else "添加",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (checked) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(text = "取消", onClick = onCancel)
            Spacer(modifier = Modifier.width(6.dp))
            TextButton(
                text = "保存",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = name.isNotBlank(),
                onClick = { onSave(name, includeAllPersonal, selectedIds.toList()) },
            )
        }
    }
}
