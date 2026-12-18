// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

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
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField

@Composable
fun ChatGroupManagerDialog(
    store: AppStore,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var editingGroup by remember { mutableStateOf<ChatGroup?>(null) }
    var isCreating by remember { mutableStateOf(false) }

    if (isCreating || editingGroup != null) {
        val initial = editingGroup
        var nameInput by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
        var includeAllPersonal by remember(initial) { mutableStateOf(initial?.includeAllPersonal == true) }
        var filterQuery by remember(initial) { mutableStateOf("") }
        val selectedRoomIds = remember(initial) {
            mutableStateListOf<Long>().apply {
                addAll(initial?.rooms.orEmpty())
            }
        }

        val allRooms = remember(store.rooms) {
            store.rooms.sortedWith(compareByDescending<Room> { it.isPinned }.thenByDescending { it.utime })
        }
        val contactsById = store.contactsById
        val filteredRooms = remember(allRooms, filterQuery, contactsById) {
            val q = filterQuery.trim().lowercase()
            if (q.isEmpty()) allRooms
            else allRooms.filter {
                UserSearchMatcher.matchesTarget(
                    roomId = it.roomId,
                    name = it.roomName,
                    query = q,
                    contact = contactsById[it.roomId],
                )
            }
        }

        DesktopModalDialog(
            title = if (isCreating) "新建会话分组" else "编辑分组 · ${initial?.name}",
            subtitle = "配置分组名称、私聊纳入规则与包含的会话",
            onDismiss = {
                isCreating = false
                editingGroup = null
            },
            width = 540.dp,
            maxHeight = 640.dp,
            footer = {
                TextButton(
                    text = "取消",
                    onClick = {
                        isCreating = false
                        editingGroup = null
                    },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val ok = if (isCreating) {
                            store.createChatGroup(nameInput, includeAllPersonal, selectedRoomIds.toList())
                        } else {
                            store.updateChatGroup(
                                originalName = initial?.name.orEmpty(),
                                newName = nameInput,
                                includeAllPersonal = includeAllPersonal,
                                roomIds = selectedRoomIds.toList(),
                            )
                        }
                        if (ok) {
                            isCreating = false
                            editingGroup = null
                        }
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                placeholder = "分组名称",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(liuli.surfaceCard)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("自动包含所有私聊会话", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = liuli.onGlass)
                    Text("开启后所有好友私聊都会显示在该分组中", fontSize = 11.sp, color = liuli.onGlassSecondary)
                }
                Switch(checked = includeAllPersonal, onCheckedChange = { includeAllPersonal = it })
            }
            Spacer(modifier = Modifier.height(8.dp))
            DesktopSearchField(
                query = filterQuery,
                onQueryChange = { filterQuery = it },
                placeholder = "筛选会话（已选 ${selectedRoomIds.size} 个）",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            val roomsListState = rememberLazyListState()
            Box(modifier = Modifier.fillMaxWidth().heightIn(max = 310.dp)) {
                LazyColumn(
                    state = roomsListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                items(filteredRooms, key = { it.roomId }, contentType = { "group_room_row" }) { room ->
                    val checked = room.roomId in selectedRoomIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(liuli.surfaceCardSubtle)
                            .clickable {
                                if (checked) selectedRoomIds.remove(room.roomId)
                                else selectedRoomIds.add(room.roomId)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(
                            state = if (checked) ToggleableState.On else ToggleableState.Off,
                            onClick = {
                                if (checked) selectedRoomIds.remove(room.roomId)
                                else selectedRoomIds.add(room.roomId)
                            },
                        )
                        ChatAvatar(id = room.roomId, name = room.roomName, isGroup = room.isGroup, size = 28.dp)
                        Text(
                            text = room.roomName,
                            fontSize = 12.sp,
                            color = liuli.onGlass,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (room.isGroup) "群聊" else "私聊",
                            fontSize = 11.sp,
                            color = liuli.onGlassSecondary,
                        )
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(listState = roomsListState)
            }
        }
        return
    }

    DesktopModalDialog(
        title = "自定义会话分组",
        subtitle = "右键会话列表条目也可快捷加入或移出分组",
        onDismiss = onDismiss,
        width = 500.dp,
        maxHeight = 580.dp,
        footer = {
            TextButton(text = "关闭", onClick = onDismiss)
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                text = "新建分组",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = { isCreating = true },
            )
        },
    ) {
        if (store.chatGroups.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                Text("暂无自定义分组，点击「新建分组」创建", fontSize = 13.sp, color = liuli.onGlassSecondary)
            }
        } else {
            val groupsListState = rememberLazyListState()
            Box(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                LazyColumn(
                    state = groupsListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                items(store.chatGroups, key = { it.name }, contentType = { "chat_group_row" }) { group ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(liuli.surfaceCard)
                            .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = liuli.onGlass,
                            )
                            val meta = buildString {
                                append("${group.rooms.size} 个指定会话")
                                if (group.includeAllPersonal) append(" · 含全部私聊")
                            }
                            Text(text = meta, fontSize = 11.sp, color = liuli.onGlassSecondary)
                        }
                        TextButton(text = "编辑", onClick = { editingGroup = group })
                        Spacer(modifier = Modifier.width(4.dp))
                        TextButton(
                            text = "删除",
                            onClick = { store.deleteChatGroup(group.name) },
                        )
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(listState = groupsListState)
            }
        }
    }
}
