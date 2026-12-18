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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ContactAlphabetDirectory
import im.yunluo7.hikaria.data.ContactAlphabetIndex
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.ui.components.AlphabetIndexBar
import im.yunluo7.hikaria.ui.components.AlphabetIndexBarColors
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.RemoveContact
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
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var deleteFriendTarget by remember { mutableStateOf<ContactItem?>(null) }
    var inviteFriendTarget by remember { mutableStateOf<ContactItem?>(null) }
    val requests = store.systemRequests

    LaunchedEffect(tabIndex, store.isBridgeConnected) {
        if (tabIndex == 2 && store.isBridgeConnected) {
            store.refreshSystemRequests(showErrorToast = false)
        }
    }

    val directory = remember(store.contacts, tabIndex, store.contactQuery) {
        if (tabIndex >= 2) {
            ContactAlphabetDirectory.EMPTY
        } else {
            ContactAlphabetIndex.buildDirectory(
                contacts = store.contacts,
                isGroup = tabIndex == 1,
                query = store.contactQuery,
            )
        }
    }
    val scope = rememberCoroutineScope()
    val indexColors = remember(liuli) {
        AlphabetIndexBarColors(
            activeTextColor = liuli.onBrand,
            activeBackgroundColor = liuli.brand,
            availableTextColor = liuli.onGlass,
            unavailableTextColor = liuli.onGlassTertiary.copy(alpha = 0.45f),
            hoveredBackgroundColor = liuli.hoverOverlay,
            trackBackgroundColor = liuli.surfaceCardSubtle,
            trackBorderColor = liuli.hairline,
            previewBackgroundColor = liuli.brand,
            previewBorderColor = liuli.onBrand.copy(alpha = 0.22f),
            previewTextColor = liuli.onBrand,
        )
    }

    val (friendCount, groupCount) = remember(store.contacts) {
        var friends = 0
        var groups = 0
        for (c in store.contacts) {
            if (c.isGroup) groups += 1 else friends += 1
        }
        friends to groups
    }

    DesktopModalDialog(
        title = "通讯录",
        subtitle = "好友 $friendCount · 群聊 $groupCount · 待处理申请 ${requests.size}",
        onDismiss = onDismiss,
        width = 600.dp,
        maxHeight = 680.dp,
        headerActions = {
            TextButton(
                text = "添加好友",
                onClick = { showAddFriendDialog = true },
            )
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
                placeholder = "搜索好友、群名、拼音或号码",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (directory.sections.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                    Text("没有符合条件的联系人", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            } else {
                val contactsListState = rememberLazyListState()
                LaunchedEffect(tabIndex, store.contactQuery) {
                    contactsListState.scrollToItem(0)
                }
                val sectionIndexMap = remember(directory) {
                    directory.buildSectionItemIndexMap(headerOffset = 0)
                }
                val activeLetter by remember(directory, contactsListState) {
                    derivedStateOf {
                        directory.resolveActiveLetter(contactsListState.firstVisibleItemIndex, headerOffset = 0)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 450.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        LazyColumn(
                            state = contactsListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            directory.sections.forEach { section ->
                                item(key = "header_${section.letter}", contentType = "section_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = section.letter,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = liuli.brand,
                                        )
                                        Text(
                                            text = "${section.contacts.size}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = liuli.onGlassSecondary,
                                        )
                                    }
                                }
                                items(
                                    items = section.contacts,
                                    key = { "contact_${it.isGroup}_${it.id}" },
                                    contentType = { "contact_row" },
                                ) { contact ->
                                    val rawId = abs(contact.id)
                                    ContextMenuArea(
                                        items = {
                                            buildList {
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
                                                    add(LiuliContextMenuItem("邀请进群…", icon = MiuixIcons.Messages) {
                                                        inviteFriendTarget = contact
                                                    })
                                                    add(
                                                        LiuliContextMenuItem(
                                                            label = "删除好友…",
                                                            icon = MiuixIcons.RemoveContact,
                                                            isDanger = true,
                                                            dividerBefore = true,
                                                        ) {
                                                            deleteFriendTarget = contact
                                                        },
                                                    )
                                                }
                                            }
                                        },
                                    ) {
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

                    AlphabetIndexBar(
                        availableLetters = directory.availableLetters,
                        activeLetter = activeLetter,
                        colors = indexColors,
                        onSelectLetter = { tapped ->
                            val targetLetter = directory.resolveJumpTargetLetter(tapped) ?: return@AlphabetIndexBar
                            val targetIndex = sectionIndexMap[targetLetter] ?: return@AlphabetIndexBar
                            scope.launch { contactsListState.scrollToItem(targetIndex) }
                        },
                        modifier = Modifier.fillMaxHeight(),
                        barWidth = 22.dp,
                        touchWidth = 24.dp,
                        enableHaptics = false,
                    )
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
                    items(requests, key = { it.flag }, contentType = { "system_request" }) { req ->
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

    if (showAddFriendDialog) {
        AddFriendDialog(
            store = store,
            onOpenUserProfile = { tgt ->
                showAddFriendDialog = false
                onOpenUserProfile(tgt)
            },
            onDismiss = { showAddFriendDialog = false },
        )
    }

    deleteFriendTarget?.let { target ->
        DeleteFriendConfirmDialog(
            userId = target.id,
            displayName = target.name,
            store = store,
            onDismiss = { deleteFriendTarget = null },
        )
    }

    inviteFriendTarget?.let { target ->
        InviteFriendToGroupPickerDialog(
            userId = target.id,
            displayName = target.name,
            store = store,
            onDismiss = { inviteFriendTarget = null },
        )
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
