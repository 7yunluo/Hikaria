// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.data.ContactAlphabetIndex
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class ForwardTargetItem(
    val roomId: Long,
    val name: String,
    val isGroup: Boolean,
    val subtitle: String,
)

@Composable
fun ForwardTargetDialog(
    message: Message,
    currentRoomId: Long,
    rooms: List<Room>,
    contacts: List<ContactItem>,
    title: String = "转发给…",
    confirmLabel: String = "转发",
    onConfirmTargets: (List<Pair<Long, String>>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val selectedTargets = remember { mutableStateListOf<ForwardTargetItem>() }
    val selectedIds = selectedTargets.map { it.roomId }.toSet()

    fun toggleTarget(target: ForwardTargetItem) {
        val idx = selectedTargets.indexOfFirst { it.roomId == target.roomId }
        if (idx >= 0) selectedTargets.removeAt(idx) else selectedTargets.add(target)
    }

    val targets = remember(rooms, contacts, currentRoomId) {
        val seen = HashSet<Long>()
        buildList {
            rooms.sortedWith(compareByDescending<Room> { it.isPinned }.thenByDescending { it.utime })
                .forEach { r ->
                    if (!AiAssistantIds.isAiAssistantRoom(r.roomId) && seen.add(r.roomId)) {
                        add(
                            ForwardTargetItem(
                                roomId = r.roomId,
                                name = r.roomName,
                                isGroup = r.isGroup,
                                subtitle = if (r.roomId == currentRoomId) "当前会话" else if (r.isGroup) "群聊" else "最近私聊",
                            ),
                        )
                    }
                }
            ContactAlphabetIndex.sortContacts(contacts).forEach { c ->
                if (!AiAssistantIds.isAiAssistantRoom(c.id) && seen.add(c.id)) {
                    add(
                        ForwardTargetItem(
                            roomId = c.id,
                            name = c.name,
                            isGroup = c.isGroup,
                            subtitle = if (c.isGroup) "群聊 · ${c.memberCount}人" else "好友",
                        ),
                    )
                }
            }
        }
    }

    val contactsById = remember(contacts) { UserSearchMatcher.buildContactById(contacts) }
    val filtered = remember(targets, query, contactsById) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) targets
        else targets.filter {
            UserSearchMatcher.matchesTarget(
                roomId = it.roomId,
                name = it.name,
                query = q,
                contact = contactsById[it.roomId],
            )
        }
    }

    val textOptions = LocalChatTextDisplayOptions.current
    val previewText = remember(message.id, message.content, message.files, message.code, message.isMarkdown, textOptions) {
        val plain = MessageTextPostProcessor.processPlainPreviewText(
            MessageFormatter.toPlainPreviewText(message.content, message.code, isMarkdown = message.isMarkdown),
            textOptions,
        ).trim()
        MessageFormatter.formatForwardDialogPreview(message, plain, maxLength = 60)
    }

    CenteredDialog(
        show = true,
        title = title,
        summary = previewText,
        onDismissRequest = onDismiss,
        footer = {
            if (selectedTargets.isNotEmpty()) {
                Text(
                    text = "已选 ${selectedTargets.size} 个",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            TextButton(
                text = "取消",
                onClick = onDismiss,
            )
            TextButton(
                text = if (selectedTargets.isEmpty()) confirmLabel else "$confirmLabel (${selectedTargets.size})",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = selectedTargets.isNotEmpty(),
                onClick = {
                    if (selectedTargets.isNotEmpty()) {
                        onConfirmTargets(selectedTargets.map { it.roomId to it.name })
                    }
                },
            )
        },
    ) {
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = "搜索会话或联系人",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )
        if (selectedTargets.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(selectedTargets, key = { it.roomId }) { picked ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .clickable { selectedTargets.removeAll { it.roomId == picked.roomId } }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ChatAvatar(
                            id = picked.roomId,
                            name = picked.name,
                            isGroup = picked.isGroup,
                            size = 18.dp,
                        )
                        Text(
                            text = picked.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 110.dp),
                        )
                        Icon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = "移除 ${picked.name}",
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                if (selectedTargets.size > 1) {
                    item(key = "clear_all_targets") {
                        Text(
                            text = "清空",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { selectedTargets.clear() }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (filtered.isEmpty()) {
            Text(
                text = "没有匹配的会话或联系人",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.padding(vertical = 18.dp),
            )
        } else {
            val targetListState = rememberLazyListState()
            LazyColumn(
                state = targetListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 360.dp)
                    .verticalScrollbar(targetListState, compact = true),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(filtered, key = { it.roomId }) { target ->
                    val checked = target.roomId in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (checked) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else MiuixTheme.colorScheme.surfaceContainerHigh,
                            )
                            .clickable { toggleTarget(target) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            state = if (checked) ToggleableState.On else ToggleableState.Off,
                            onClick = { toggleTarget(target) },
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        ChatAvatar(
                            id = target.roomId,
                            name = target.name,
                            isGroup = target.isGroup,
                            size = 34.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = target.subtitle,
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
