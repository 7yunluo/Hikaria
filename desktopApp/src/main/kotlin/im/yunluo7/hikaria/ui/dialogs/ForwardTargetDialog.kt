// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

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
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ContactAlphabetIndex
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close

data class ForwardTargetRequest(
    val messages: List<Message>,
    val merged: Boolean = false,
)

private data class ForwardTargetEntry(
    val roomId: Long,
    val name: String,
    val isGroup: Boolean,
    val subtitle: String,
)

@Composable
fun ForwardTargetDialog(
    messages: List<Message>,
    sourceRoomId: Long,
    store: AppStore,
    initialMerged: Boolean = false,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val allowMergedForward = !AiAssistantIds.isAiAssistantRoom(sourceRoomId)
    var query by remember { mutableStateOf("") }
    var mergedMode by remember(messages, initialMerged, allowMergedForward) {
        mutableStateOf(allowMergedForward && initialMerged)
    }
    val selectedTargets = remember { mutableStateListOf<ForwardTargetEntry>() }
    val selectedIds = selectedTargets.map { it.roomId }.toSet()

    fun toggleTarget(target: ForwardTargetEntry) {
        val idx = selectedTargets.indexOfFirst { it.roomId == target.roomId }
        if (idx >= 0) selectedTargets.removeAt(idx) else selectedTargets.add(target)
    }

    val allTargets = remember(store.rooms, store.contacts, sourceRoomId) {
        val seen = HashSet<Long>()
        buildList {
            store.rooms.sortedWith(compareByDescending<im.yunluo7.hikaria.model.Room> { it.isPinned }.thenByDescending { it.utime })
                .forEach { r ->
                    if (!AiAssistantIds.isAiAssistantRoom(r.roomId) && seen.add(r.roomId)) {
                        add(
                            ForwardTargetEntry(
                                roomId = r.roomId,
                                name = r.roomName,
                                isGroup = r.isGroup,
                                subtitle = when {
                                    r.roomId == sourceRoomId -> "当前会话"
                                    r.isGroup -> "群聊"
                                    else -> "最近私聊"
                                },
                            ),
                        )
                    }
                }
            ContactAlphabetIndex.sortContacts(store.contacts).forEach { c ->
                if (!AiAssistantIds.isAiAssistantRoom(c.id) && seen.add(c.id)) {
                    add(
                        ForwardTargetEntry(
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

    val contactsById = store.contactsById
    val filtered = remember(allTargets, query, contactsById) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) allTargets
        else allTargets.filter {
            UserSearchMatcher.matchesTarget(
                roomId = it.roomId,
                name = it.name,
                query = q,
                contact = contactsById[it.roomId],
            )
        }
    }

    val textOptions = LocalChatTextDisplayOptions.current
    val summaryText = remember(messages, mergedMode, textOptions) {
        if (messages.size == 1 && !mergedMode) {
            val m = messages.first()
            val plain = MessageTextPostProcessor.processPlainPreviewText(
                MessageFormatter.toPlainPreviewText(m.content, m.code, m.isMarkdown),
                textOptions,
            ).trim()
            MessageFormatter.formatForwardDialogPreview(m, plain, maxLength = 64)
        } else if (mergedMode) {
            "合并转发 ${messages.size} 条消息"
        } else {
            "逐条转发 ${messages.size} 条消息"
        }
    }

    val confirmLabel = if (mergedMode) "合并转发" else "转发"

    DesktopModalDialog(
        title = if (mergedMode) "合并转发给…" else "转发给…",
        subtitle = summaryText,
        onDismiss = onDismiss,
        width = 480.dp,
        maxHeight = 620.dp,
        footer = {
            if (selectedTargets.isNotEmpty()) {
                Text(
                    text = "已选 ${selectedTargets.size} 个会话",
                    fontSize = 12.sp,
                    color = liuli.onGlassSecondary,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            TextButton(text = "取消", onClick = onDismiss)
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                text = if (selectedTargets.isEmpty()) confirmLabel else "$confirmLabel (${selectedTargets.size})",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = selectedTargets.isNotEmpty(),
                onClick = {
                    val targetPairs = selectedTargets.map { it.roomId to it.name }
                    if (targetPairs.isEmpty()) return@TextButton
                    if (mergedMode) {
                        store.forwardMessagesMergedToRooms(messages, sourceRoomId, targetPairs)
                    } else if (messages.size == 1) {
                        store.forwardMessageToRooms(messages.first(), targetPairs)
                    } else {
                        store.forwardMessagesIndividuallyToRooms(messages, targetPairs)
                    }
                    onDismiss()
                },
            )
        },
    ) {
        DesktopSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "搜索会话或联系人",
            modifier = Modifier.fillMaxWidth(),
        )
        if (allowMergedForward && (messages.size > 1 || initialMerged)) {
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
                    Text(
                        text = "合并转发",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlass,
                    )
                    Text(
                        text = if (mergedMode) "将 ${messages.size} 条消息打包为一条聊天记录卡片" else "按顺序逐条转发",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
                Switch(checked = mergedMode, onCheckedChange = { mergedMode = it })
            }
        }

        if (selectedTargets.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(selectedTargets, key = { it.roomId }, contentType = { "selected_chip" }) { picked ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(liuli.selectedContainer)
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
                            color = liuli.onSelectedContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 120.dp),
                        )
                        Icon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = "移除 ${picked.name}",
                            tint = liuli.onSelectedContainer,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                if (selectedTargets.size > 1) {
                    item(key = "clear_all_targets", contentType = "clear_chip") {
                        Text(
                            text = "清空",
                            fontSize = 12.sp,
                            color = liuli.onGlassSecondary,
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
            Box(
                modifier = Modifier.fillMaxWidth().height(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("没有匹配的会话或联系人", fontSize = 13.sp, color = liuli.onGlassSecondary)
            }
        } else {
            val targetListState = rememberLazyListState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 350.dp),
            ) {
                LazyColumn(
                    state = targetListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { it.roomId }, contentType = { "target_row" }) { target ->
                        val checked = target.roomId in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (checked) liuli.selectedContainer else liuli.surfaceCardSubtle)
                                .clickable { toggleTarget(target) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Checkbox(
                                state = if (checked) ToggleableState.On else ToggleableState.Off,
                                onClick = { toggleTarget(target) },
                            )
                            ChatAvatar(id = target.roomId, name = target.name, isGroup = target.isGroup, size = 34.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (checked) liuli.onSelectedContainer else liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = target.subtitle,
                                    fontSize = 11.sp,
                                    color = if (checked) liuli.onSelectedContainer.copy(alpha = 0.8f) else liuli.onGlassSecondary,
                                )
                            }
                        }
                    }
                }
                DesktopVerticalScrollbarOverlay(listState = targetListState)
            }
        }
    }
}
