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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import im.yunluo7.hikaria.model.GroupAnnouncement
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupProfileDialog(
    roomId: Long,
    nameHint: String = "",
    store: AppStore,
    onOpenGroupChat: (Long) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onOpenGroupManagement: (Long) -> Unit,
    onOpenGroupAnnouncements: (Long) -> Unit,
    onOpenGroupEssence: (Long) -> Unit,
    onOpenGroupAlbum: (Long) -> Unit,
    onOpenGroupFiles: (Long) -> Unit,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val normalizedRoomId = remember(roomId) { if (roomId > 0L) -roomId else roomId }

    var profile by remember(normalizedRoomId, nameHint) {
        mutableStateOf(store.buildInitialGroupProfile(normalizedRoomId, nameHint))
    }
    var latestAnnouncement by remember(normalizedRoomId) { mutableStateOf<GroupAnnouncement?>(null) }

    var showRemarkEditor by remember { mutableStateOf(false) }
    var remarkInput by remember { mutableStateOf("") }
    var showSelfCardEditor by remember { mutableStateOf(false) }
    var selfCardInput by remember { mutableStateOf("") }
    var isSubmittingSelfCard by remember { mutableStateOf(false) }
    var showGroupNameEditor by remember { mutableStateOf(false) }
    var groupNameInput by remember { mutableStateOf("") }
    var isSubmittingGroupName by remember { mutableStateOf(false) }
    var showInviteFriendsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(normalizedRoomId, store.isBridgeConnected) {
        profile = store.loadGroupProfileDetail(normalizedRoomId, nameHint)
        if (store.isBridgeConnected) {
            latestAnnouncement = runCatching {
                store.fetchGroupAnnouncements(normalizedRoomId, startIndex = -1, pageSize = 1)
                    .getOrNull()
                    ?.items
                    ?.firstOrNull()
            }.getOrNull()
        }
    }

    val activeRoom = store.rooms.firstOrNull { it.roomId == profile.roomId }
    val members = store.groupMembersByRoom[profile.roomId].orEmpty()
    val selfUin = store.selfAccount?.uin ?: 0L
    val selfRole = remember(members, selfUin) {
        GroupManagementPolicy.resolveSelfRole(members, selfUin)
    }
    val canManageGroup = GroupManagementPolicy.canManageGroupSettings(selfRole)
    val selfMember = remember(members, selfUin) {
        members.firstOrNull { it.userId == selfUin }
    }
    val ownerMember = remember(members, profile.ownerId) {
        members.firstOrNull { it.role.equals("owner", ignoreCase = true) }
            ?: profile.ownerId.takeIf { it > 0L }?.let { oid -> members.firstOrNull { it.userId == oid } }
    }
    val effectiveOwnerId = ownerMember?.userId ?: profile.ownerId
    val effectiveMemberCount = maxOf(profile.memberCount, activeRoom?.memberCount ?: 0, members.size)
    val adminCount = remember(members) {
        members.count { GroupRoleRank.from(it.role) == GroupRoleRank.ADMIN }
    }
    val displayTitle = activeRoom?.roomName?.takeIf { it.isNotBlank() } ?: profile.primaryName
    val nowMs = System.currentTimeMillis()
    val wholeMuted = profile.isWholeMuted(nowMs)
    val selfMuted = profile.isSelfMuted(nowMs)

    DesktopModalDialog(
        title = displayTitle,
        subtitle = "群号 ${profile.groupId}",
        onDismiss = onDismiss,
        width = 480.dp,
        maxHeight = 620.dp,
    ) {
        val profileScrollState = rememberScrollState()
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(profileScrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            // 群头像与主要信息
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(liuli.surfaceCard)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ChatAvatar(
                    id = profile.roomId,
                    name = displayTitle,
                    isGroup = true,
                    size = 64.dp,
                    onClick = {
                        val orig = profile.originalAvatarUrl
                        if (orig.isNotBlank()) {
                            onOpenImageViewer(listOf(orig), 0)
                        }
                    },
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = displayTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.onGlass,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(liuli.brand.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        ) {
                            Text(selfRole.label, fontSize = 10.sp, color = liuli.brand)
                        }
                        if (wholeMuted) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(liuli.mentionAtMeFg.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            ) {
                                Text("全员禁言", fontSize = 10.sp, color = liuli.mentionAtMeFg)
                            }
                        }
                    }
                    Text(
                        text = "群号 ${profile.groupId} · 点击复制",
                        fontSize = 12.sp,
                        color = liuli.onGlassSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                DesktopPlatformCopyHelper.copyGroupId(profile.groupId, store)
                            }
                            .padding(vertical = 2.dp),
                    )
                    val summaryLine = buildString {
                        if (effectiveMemberCount > 0) {
                            if (profile.maxMemberCount > 0) {
                                append("$effectiveMemberCount / ${profile.maxMemberCount} 人")
                            } else {
                                append("$effectiveMemberCount 人")
                            }
                        } else {
                            append("群聊")
                        }
                        if (activeRoom != null) {
                            append(" · ")
                            append(activeRoom.effectiveNotifyMode.shortLabel)
                        }
                    }
                    Text(
                        text = summaryLine,
                        fontSize = 12.sp,
                        color = liuli.brand,
                    )
                }
            }

            // 详细属性
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(liuli.surfaceCardSubtle)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (profile.groupName.isNotBlank()) {
                    GroupProfileKvRow("群名称", profile.groupName)
                }
                if (profile.remark.isNotBlank()) {
                    GroupProfileKvRow("群备注", profile.remark)
                }
                val memberInfo = buildString {
                    if (effectiveMemberCount > 0) {
                        append(
                            if (profile.maxMemberCount > 0) {
                                "$effectiveMemberCount / ${profile.maxMemberCount} 人"
                            } else {
                                "$effectiveMemberCount 人"
                            },
                        )
                    } else {
                        append("加载中…")
                    }
                    if (adminCount > 0) {
                        append(" · 管理员 $adminCount 人")
                    }
                }
                GroupProfileKvRow("成员人数", memberInfo)
                if (effectiveOwnerId > 0L) {
                    val ownerName = ownerMember?.displayName?.ifBlank { effectiveOwnerId.toString() }
                        ?: effectiveOwnerId.toString()
                    GroupProfileKvRow(
                        label = "群主",
                        value = "$ownerName ($effectiveOwnerId)",
                        clickable = true,
                        onClick = {
                            onOpenUserProfile(
                                UserProfileTarget(
                                    userId = effectiveOwnerId,
                                    nameHint = ownerName,
                                    sourceGroupId = profile.roomId,
                                    roleHint = "owner",
                                ),
                            )
                        },
                    )
                }
                if (selfUin > 0L) {
                    GroupProfileKvRow("我的名片", selfMember?.card?.ifBlank { "未设置" } ?: "未设置")
                }
                if (profile.grade > 0) {
                    GroupProfileKvRow("群等级", "Lv.${profile.grade}")
                }
                if (profile.createTime > 0L) {
                    val createdStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        .format(Date(profile.createTime))
                    GroupProfileKvRow("创建时间", createdStr)
                }
                if (wholeMuted || selfMuted) {
                    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    val muteText = buildList {
                        if (wholeMuted) add("全员禁言中")
                        if (selfMuted) add("我被禁言至 ${fmt.format(Date(profile.shutupTimeMe))}")
                    }.joinToString(" · ")
                    GroupProfileKvRow("禁言状态", muteText)
                }
                val announcement = latestAnnouncement
                if (announcement != null) {
                    val previewText = announcement.text.replace('\n', ' ').trim().ifBlank { "查看群公告" }
                    GroupProfileKvRow(
                        label = "最新公告",
                        value = previewText,
                        maxLines = 2,
                        clickable = true,
                        onClick = {
                            onDismiss()
                            onOpenGroupAnnouncements(profile.roomId)
                        },
                    )
                }
            }

            // 消息提醒方式切换
            if (activeRoom != null) {
                Text("消息提醒", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = liuli.onGlassSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RoomNotifyMode.optionsFor(isGroup = true).forEach { mode ->
                        val selected = activeRoom.effectiveNotifyMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) liuli.brand else liuli.hoverOverlay)
                                .clickable { store.setRoomNotifyMode(profile.roomId, mode) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = mode.shortLabel,
                                fontSize = 12.sp,
                                color = if (selected) liuli.onBrand else liuli.onGlass,
                            )
                        }
                    }
                }
            }

            // 操作区
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = "发消息",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        onOpenGroupChat(profile.roomId)
                        onDismiss()
                    },
                )
                TextButton(
                    text = "邀请好友",
                    onClick = { showInviteFriendsDialog = true },
                )
                TextButton(
                    text = "群打卡",
                    onClick = { store.sendGroupSign(profile.roomId) },
                )
                TextButton(
                    text = "修改备注",
                    onClick = {
                        remarkInput = profile.remark.ifBlank { displayTitle }
                        showRemarkEditor = true
                    },
                )
                if (selfUin > 0L) {
                    TextButton(
                        text = "我的群名片",
                        onClick = {
                            selfCardInput = selfMember?.card.orEmpty()
                            showSelfCardEditor = true
                        },
                    )
                }
                if (canManageGroup) {
                    TextButton(
                        text = "修改群名",
                        onClick = {
                            groupNameInput = profile.groupName.ifBlank { displayTitle }
                            showGroupNameEditor = true
                        },
                    )
                }
                TextButton(
                    text = "群公告",
                    onClick = {
                        onDismiss()
                        onOpenGroupAnnouncements(profile.roomId)
                    },
                )
                TextButton(
                    text = "群文件",
                    onClick = {
                        onDismiss()
                        onOpenGroupFiles(profile.roomId)
                    },
                )
                TextButton(
                    text = "群精华",
                    onClick = {
                        onDismiss()
                        onOpenGroupEssence(profile.roomId)
                    },
                )
                TextButton(
                    text = "群相册",
                    onClick = {
                        onDismiss()
                        onOpenGroupAlbum(profile.roomId)
                    },
                )
                TextButton(
                    text = "群管理",
                    onClick = {
                        onDismiss()
                        onOpenGroupManagement(profile.roomId)
                    },
                )
            }
            }
            DesktopVerticalScrollbarOverlay(scrollState = profileScrollState)
        }
    }

    if (showRemarkEditor) {
        DesktopModalDialog(
            title = "修改群备注",
            onDismiss = { showRemarkEditor = false },
            width = 360.dp,
            footer = {
                TextButton(text = "取消", onClick = { showRemarkEditor = false })
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val nextRemark = remarkInput.trim()
                        store.setRoomRemark(profile.roomId, nextRemark)
                        profile = profile.copy(remark = nextRemark)
                        showRemarkEditor = false
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = remarkInput,
                onValueChange = { remarkInput = it },
                placeholder = "群备注名",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showSelfCardEditor && selfUin > 0L) {
        DesktopModalDialog(
            title = "修改我的群名片",
            onDismiss = { if (!isSubmittingSelfCard) showSelfCardEditor = false },
            width = 360.dp,
            footer = {
                TextButton(
                    text = "取消",
                    enabled = !isSubmittingSelfCard,
                    onClick = { showSelfCardEditor = false },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = if (isSubmittingSelfCard) "保存中…" else "保存",
                    enabled = !isSubmittingSelfCard,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isSubmittingSelfCard = true
                        scope.launch {
                            store.setGroupMemberCard(profile.roomId, selfUin, selfCardInput)
                                .onSuccess { showSelfCardEditor = false }
                                .onFailure { store.emitLocalToast(it.message ?: "修改群名片失败") }
                            isSubmittingSelfCard = false
                        }
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = selfCardInput,
                onValueChange = { selfCardInput = it },
                placeholder = "留空则恢复默认昵称",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showGroupNameEditor) {
        DesktopModalDialog(
            title = "修改群名称",
            onDismiss = { if (!isSubmittingGroupName) showGroupNameEditor = false },
            width = 360.dp,
            footer = {
                TextButton(
                    text = "取消",
                    enabled = !isSubmittingGroupName,
                    onClick = { showGroupNameEditor = false },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = if (isSubmittingGroupName) "保存中…" else "保存",
                    enabled = !isSubmittingGroupName,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val cleanName = groupNameInput.trim()
                        if (cleanName.isEmpty()) {
                            store.emitLocalToast("群名称不能为空")
                            return@TextButton
                        }
                        isSubmittingGroupName = true
                        scope.launch {
                            store.setGroupName(profile.roomId, cleanName)
                                .onSuccess {
                                    profile = profile.copy(groupName = cleanName)
                                    showGroupNameEditor = false
                                }
                                .onFailure { store.emitLocalToast(it.message ?: "修改群名称失败") }
                            isSubmittingGroupName = false
                        }
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = groupNameInput,
                onValueChange = { groupNameInput = it },
                placeholder = "新群名称",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showInviteFriendsDialog) {
        InviteFriendsToGroupDialog(
            roomId = profile.roomId,
            groupName = displayTitle,
            store = store,
            onDismiss = { showInviteFriendsDialog = false },
        )
    }
}

private object DesktopPlatformCopyHelper {
    fun copyGroupId(groupId: Long, store: AppStore) {
        im.yunluo7.hikaria.platform.DesktopPlatform.copyTextToClipboard(groupId.toString())
        store.emitLocalToast("已复制群号：$groupId")
    }
}

@Composable
private fun GroupProfileKvRow(
    label: String,
    value: String,
    maxLines: Int = Int.MAX_VALUE,
    clickable: Boolean = false,
    onClick: () -> Unit = {},
) {
    val liuli = LocalLiuliPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (clickable) {
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onClick)
                        .padding(vertical = 2.dp)
                } else {
                    Modifier
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = liuli.onGlassSecondary,
            modifier = Modifier.width(64.dp),
        )
        Text(
            text = value,
            fontSize = 12.sp,
            color = if (clickable) liuli.brand else liuli.onGlass,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
