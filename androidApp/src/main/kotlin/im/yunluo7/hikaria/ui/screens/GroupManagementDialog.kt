// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.SenderBadgeKind
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.model.resolveSenderBadge
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class AndroidMemberFilterMode(val label: String) {
    ALL("全部"),
    ADMINS("管理员"),
    MUTED("禁言中"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupManagementDialog(
    room: Room,
    store: AppStore,
    onOpenAnnouncements: () -> Unit,
    onOpenEssence: () -> Unit = {},
    onOpenAlbum: () -> Unit = {},
    onOpenHonor: () -> Unit = {},
    onOpenActiveData: () -> Unit = {},
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rawGroupId = abs(room.roomId)
    val selfUin = store.selfAccount?.uin ?: 0L

    LaunchedEffect(room.roomId, store.isBridgeConnected) {
        store.loadGroupMembersIfNeeded(room.roomId)
    }

    val members = store.groupMembersByRoom[room.roomId].orEmpty()
    val selfRole = remember(members, selfUin) {
        GroupManagementPolicy.resolveSelfRole(members, selfUin)
    }
    val canManageGroup = GroupManagementPolicy.canManageGroupSettings(selfRole)

    var query by remember(room.roomId) { mutableStateOf("") }
    var filterMode by remember(room.roomId) { mutableStateOf(AndroidMemberFilterMode.ALL) }
    var managingMember by remember(room.roomId) { mutableStateOf<GroupMember?>(null) }
    var showRenameGroupDialog by remember(room.roomId) { mutableStateOf(false) }
    var groupNameInput by remember(room.roomId) { mutableStateOf(room.roomName) }
    var isSubmittingRename by remember(room.roomId) { mutableStateOf(false) }
    var showSelfCardDialog by remember(room.roomId) { mutableStateOf(false) }
    var selfCardInput by remember(room.roomId) { mutableStateOf("") }
    var isSubmittingSelfCard by remember(room.roomId) { mutableStateOf(false) }
    var showLeaveOrDismissDialog by remember(room.roomId) { mutableStateOf(false) }
    var isSubmittingLeave by remember(room.roomId) { mutableStateOf(false) }
    var isTogglingWholeMute by remember(room.roomId) { mutableStateOf(false) }
    var showInviteFriendsDialog by remember(room.roomId) { mutableStateOf(false) }

    val friendRemarks = store.friendRemarksByUserId
    val nowMs = System.currentTimeMillis()
    val adminCount = remember(members) {
        members.count { GroupRoleRank.from(it.role).rank >= GroupRoleRank.ADMIN.rank }
    }
    val mutedCount = remember(members, nowMs) {
        members.count { it.isMuted(nowMs) }
    }
    val filteredMembers = remember(members, query, filterMode, nowMs, friendRemarks) {
        val q = query.trim().lowercase()
        members
            .filter { m ->
                val modeMatch = when (filterMode) {
                    AndroidMemberFilterMode.ALL -> true
                    AndroidMemberFilterMode.ADMINS -> GroupRoleRank.from(m.role).rank >= GroupRoleRank.ADMIN.rank
                    AndroidMemberFilterMode.MUTED -> m.isMuted(nowMs)
                }
                val qMatch = q.isEmpty() ||
                    UserSearchMatcher.matchesGroupMember(
                        member = m,
                        query = q,
                        remark = friendRemarks[m.userId].orEmpty(),
                    )
                modeMatch && qMatch
            }
            .sortedWith(
                compareBy<GroupMember>(
                    { -GroupRoleRank.from(it.role).rank },
                    { if (it.isMuted(nowMs)) 0 else 1 },
                    { -it.lastSentTime },
                    { it.displayName.lowercase() },
                ),
            )
    }

    CenteredDialog(
        show = true,
        title = "群管理 · ${room.roomName}",
        summary = "群号 $rawGroupId · 我的身份：${selfRole.label}",
        onDismissRequest = onDismiss,
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AndroidManageChip("邀请好友", accent = true) {
                showInviteFriendsDialog = true
            }
            AndroidManageChip("修改我的名片") {
                val selfMember = members.firstOrNull { it.userId == selfUin }
                selfCardInput = selfMember?.card.orEmpty()
                showSelfCardDialog = true
            }
            AndroidManageChip("群公告") {
                onDismiss()
                onOpenAnnouncements()
            }
            AndroidManageChip("群精华") {
                onDismiss()
                onOpenEssence()
            }
            AndroidManageChip("群相册") {
                onDismiss()
                onOpenAlbum()
            }
            AndroidManageChip("群荣誉") {
                onDismiss()
                onOpenHonor()
            }
            AndroidManageChip("活跃数据") {
                onDismiss()
                onOpenActiveData()
            }
            AndroidManageChip("刷新成员") {
                store.loadGroupMembersIfNeeded(room.roomId, force = true)
            }
            if (canManageGroup) {
                AndroidManageChip("改群名") {
                    groupNameInput = room.roomName
                    showRenameGroupDialog = true
                }
                AndroidManageChip(
                    label = if (isTogglingWholeMute) "处理中…" else "全员禁言",
                    enabled = !isTogglingWholeMute,
                ) {
                    isTogglingWholeMute = true
                    scope.launch {
                        store.setGroupWholeMute(room.roomId, true)
                            .onFailure { Toast.makeText(context, it.message ?: "操作失败", Toast.LENGTH_SHORT).show() }
                        isTogglingWholeMute = false
                    }
                }
                AndroidManageChip(
                    label = "解除全员禁言",
                    enabled = !isTogglingWholeMute,
                ) {
                    isTogglingWholeMute = true
                    scope.launch {
                        store.setGroupWholeMute(room.roomId, false)
                            .onFailure { Toast.makeText(context, it.message ?: "操作失败", Toast.LENGTH_SHORT).show() }
                        isTogglingWholeMute = false
                    }
                }
            }
            AndroidManageChip(
                label = if (selfRole == GroupRoleRank.OWNER) "解散本群" else "退出群聊",
                destructive = true,
            ) {
                showLeaveOrDismissDialog = true
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "共 ${members.size} 人 · 管理员 $adminCount 人 · 禁言中 $mutedCount 人",
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )

        Spacer(modifier = Modifier.height(6.dp))

        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = "搜索成员备注 / 群名片 / 昵称 / QQ",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AndroidMemberFilterMode.entries.forEach { mode ->
                val selected = filterMode == mode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.surfaceContainerHigh,
                        )
                        .clickable { filterMode = mode }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filteredMembers.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = "暂无符合条件的群成员",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
        } else {
            val membersListState = rememberLazyListState()
            LazyColumn(
                state = membersListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScrollbar(membersListState, compact = true),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(filteredMembers, key = { it.userId }) { member ->
                    val targetRole = GroupRoleRank.from(member.role)
                    val canManageMember = GroupManagementPolicy.canManageAnyMemberAction(
                        selfRole = selfRole,
                        selfUin = selfUin,
                        targetUin = member.userId,
                        targetRole = targetRole,
                    )
                    val badge = resolveSenderBadge(member.role, member.title)
                    val isMuted = member.isMuted(nowMs)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .clickable {
                                onOpenUserProfile(
                                    UserProfileTarget(
                                        userId = member.userId,
                                        nameHint = member.displayName,
                                        sourceGroupId = room.roomId,
                                        roleHint = member.role,
                                        titleHint = member.title,
                                    ),
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ChatAvatar(
                            id = member.userId,
                            name = member.displayName,
                            isGroup = false,
                            size = 32.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = member.displayName,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (badge != null) {
                                    val badgeColor = when (badge.kind) {
                                        SenderBadgeKind.OWNER -> Color(0x33F59E0B)
                                        SenderBadgeKind.ADMIN -> Color(0x3310B981)
                                        SenderBadgeKind.TITLE -> Color(0x338B5CF6)
                                        SenderBadgeKind.ANONYMOUS -> MiuixTheme.colorScheme.surfaceContainerHighest
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(badgeColor)
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text(badge.text, fontSize = 10.sp, color = MiuixTheme.colorScheme.onSurface)
                                    }
                                }
                                if (isMuted) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0x28FF596A))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text("禁言中", fontSize = 10.sp, color = Color(0xFFFF596A))
                                    }
                                }
                            }
                            val memberRemark = friendRemarks[member.userId]
                                ?.takeIf { it.isNotBlank() && it != member.displayName }
                            val sub = buildString {
                                append("QQ ${member.userId}")
                                if (memberRemark != null) append(" · 备注 $memberRemark")
                                if (isMuted) append(" · 禁言至 ${formatMuteUntil(member.shutupTime)}")
                            }
                            Text(
                                text = sub,
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (canManageMember) {
                            AndroidManageChip(label = "管理", accent = true) {
                                managingMember = member
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(text = "关闭", onClick = onDismiss)
        }
    }

    val targetMember = managingMember
    if (targetMember != null) {
        GroupMemberManageDialog(
            roomId = room.roomId,
            groupName = room.roomName,
            member = targetMember,
            store = store,
            onDismiss = { managingMember = null },
        )
    }

    if (showRenameGroupDialog) {
        CenteredDialog(
            show = true,
            title = "修改群名称",
            summary = room.roomName,
            onDismissRequest = { if (!isSubmittingRename) showRenameGroupDialog = false },
        ) {
            TextField(
                value = groupNameInput,
                onValueChange = { groupNameInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "输入新群名称",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    text = "取消",
                    enabled = !isSubmittingRename,
                    onClick = { showRenameGroupDialog = false },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = if (isSubmittingRename) "保存中…" else "保存",
                    enabled = !isSubmittingRename && groupNameInput.isNotBlank(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isSubmittingRename = true
                        scope.launch {
                            store.setGroupName(room.roomId, groupNameInput)
                                .onSuccess { showRenameGroupDialog = false }
                                .onFailure { Toast.makeText(context, it.message ?: "修改失败", Toast.LENGTH_SHORT).show() }
                            isSubmittingRename = false
                        }
                    },
                )
            }
        }
    }

    if (showSelfCardDialog) {
        CenteredDialog(
            show = true,
            title = "修改我的群名片",
            summary = room.roomName,
            onDismissRequest = { if (!isSubmittingSelfCard) showSelfCardDialog = false },
        ) {
            TextField(
                value = selfCardInput,
                onValueChange = { selfCardInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "输入新群名片（留空恢复昵称）",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    text = "取消",
                    enabled = !isSubmittingSelfCard,
                    onClick = { showSelfCardDialog = false },
                )
                TextButton(
                    text = "清空",
                    enabled = !isSubmittingSelfCard && selfUin > 0L,
                    onClick = {
                        isSubmittingSelfCard = true
                        scope.launch {
                            store.setGroupMemberCard(room.roomId, selfUin, "")
                                .onSuccess { showSelfCardDialog = false }
                                .onFailure { Toast.makeText(context, it.message ?: "清空失败", Toast.LENGTH_SHORT).show() }
                            isSubmittingSelfCard = false
                        }
                    },
                )
                TextButton(
                    text = if (isSubmittingSelfCard) "保存中…" else "保存",
                    enabled = !isSubmittingSelfCard && selfUin > 0L,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isSubmittingSelfCard = true
                        scope.launch {
                            store.setGroupMemberCard(room.roomId, selfUin, selfCardInput)
                                .onSuccess { showSelfCardDialog = false }
                                .onFailure { Toast.makeText(context, it.message ?: "修改失败", Toast.LENGTH_SHORT).show() }
                            isSubmittingSelfCard = false
                        }
                    },
                )
            }
        }
    }

    if (showInviteFriendsDialog) {
        InviteFriendsToGroupDialog(
            roomId = room.roomId,
            groupName = room.roomName,
            store = store,
            onDismiss = { showInviteFriendsDialog = false },
        )
    }

    if (showLeaveOrDismissDialog) {
        val isOwner = selfRole == GroupRoleRank.OWNER
        CenteredDialog(
            show = true,
            title = if (isOwner) "解散群聊？" else "退出群聊？",
            summary = if (isOwner) {
                "确定要解散「${room.roomName}」（群号 $rawGroupId）吗？此操作不可撤销。"
            } else {
                "确定要退出「${room.roomName}」（群号 $rawGroupId）吗？"
            },
            onDismissRequest = { if (!isSubmittingLeave) showLeaveOrDismissDialog = false },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    text = "取消",
                    enabled = !isSubmittingLeave,
                    onClick = { showLeaveOrDismissDialog = false },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = if (isSubmittingLeave) "处理中…" else if (isOwner) "确定解散" else "确定退群",
                    enabled = !isSubmittingLeave,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isSubmittingLeave = true
                        scope.launch {
                            store.leaveOrDismissGroup(room.roomId, isDismiss = isOwner)
                                .onSuccess {
                                    showLeaveOrDismissDialog = false
                                    onDismiss()
                                }
                                .onFailure { Toast.makeText(context, it.message ?: "操作失败", Toast.LENGTH_SHORT).show() }
                            isSubmittingLeave = false
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupMemberManageDialog(
    roomId: Long,
    groupName: String,
    member: GroupMember,
    store: AppStore,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selfUin = store.selfAccount?.uin ?: 0L
    val members = store.groupMembersByRoom[roomId].orEmpty()
    val liveMember = remember(members, member) {
        members.firstOrNull { it.userId == member.userId } ?: member
    }
    val selfRole = remember(members, selfUin) {
        GroupManagementPolicy.resolveSelfRole(members, selfUin)
    }
    val targetRole = remember(liveMember.role) { GroupRoleRank.from(liveMember.role) }

    val canEditCard = GroupManagementPolicy.canEditMemberCard(selfRole, selfUin, liveMember.userId, targetRole)
    val canSetTitle = GroupManagementPolicy.canSetSpecialTitle(selfRole, liveMember.userId)
    val canSetAdmin = GroupManagementPolicy.canSetAdmin(selfRole, selfUin, liveMember.userId, targetRole)
    val canMute = GroupManagementPolicy.canMuteMember(selfRole, selfUin, liveMember.userId, targetRole)
    val canKick = GroupManagementPolicy.canKickMember(selfRole, selfUin, liveMember.userId, targetRole)

    var cardInput by remember(liveMember.userId, liveMember.card) { mutableStateOf(liveMember.card) }
    var titleInput by remember(liveMember.userId, liveMember.title) { mutableStateOf(liveMember.title.orEmpty()) }
    var muteDaysInput by remember(liveMember.userId) { mutableStateOf("0") }
    var muteHoursInput by remember(liveMember.userId) { mutableStateOf("0") }
    var muteMinutesInput by remember(liveMember.userId) { mutableStateOf("10") }
    var rejectAddRequest by remember(liveMember.userId) { mutableStateOf(false) }
    var showConfirmKick by remember(liveMember.userId) { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }

    val nowMs = System.currentTimeMillis()
    val isMuted = liveMember.isMuted(nowMs)

    CenteredDialog(
        show = true,
        title = "管理成员 · ${liveMember.displayName}",
        summary = "$groupName · QQ ${liveMember.userId} · ${targetRole.label}" +
            (if (!liveMember.title.isNullOrBlank()) " · 头衔「${liveMember.title}」" else "") +
            (if (isMuted) " · 禁言至 ${formatMuteUntil(liveMember.shutupTime)}" else ""),
        onDismissRequest = { if (!isBusy) onDismiss() },
    ) {
        val manageDetailScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .verticalScrollbar(manageDetailScrollState, compact = true)
                .verticalScroll(manageDetailScrollState),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!canEditCard && !canSetTitle && !canSetAdmin && !canMute && !canKick) {
                Text(
                    text = "当前权限无法对该成员执行管理操作",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }

            if (canEditCard) {
                AndroidManageSectionCard("群名片") {
                    TextField(
                        value = cardInput,
                        onValueChange = { cardInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = "输入新群名片（留空恢复昵称）",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(
                            text = "清空",
                            enabled = !isBusy,
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    store.setGroupMemberCard(roomId, liveMember.userId, "")
                                        .onSuccess { cardInput = "" }
                                        .onFailure { Toast.makeText(context, it.message ?: "清空失败", Toast.LENGTH_SHORT).show() }
                                    isBusy = false
                                }
                            },
                        )
                        TextButton(
                            text = "保存名片",
                            enabled = !isBusy,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    store.setGroupMemberCard(roomId, liveMember.userId, cardInput)
                                        .onFailure { Toast.makeText(context, it.message ?: "保存失败", Toast.LENGTH_SHORT).show() }
                                    isBusy = false
                                }
                            },
                        )
                    }
                }
            }

            if (canSetTitle) {
                AndroidManageSectionCard("专属头衔（群主专属）") {
                    TextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = "输入专属头衔",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(
                            text = "清除头衔",
                            enabled = !isBusy,
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    store.setGroupMemberSpecialTitle(roomId, liveMember.userId, "")
                                        .onSuccess { titleInput = "" }
                                        .onFailure { Toast.makeText(context, it.message ?: "清除失败", Toast.LENGTH_SHORT).show() }
                                    isBusy = false
                                }
                            },
                        )
                        TextButton(
                            text = "授予头衔",
                            enabled = !isBusy && titleInput.isNotBlank(),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    store.setGroupMemberSpecialTitle(roomId, liveMember.userId, titleInput)
                                        .onFailure { Toast.makeText(context, it.message ?: "授予失败", Toast.LENGTH_SHORT).show() }
                                    isBusy = false
                                }
                            },
                        )
                    }
                }
            }

            if (canSetAdmin) {
                val isTargetAdmin = targetRole == GroupRoleRank.ADMIN
                AndroidManageSectionCard("管理员权限（群主专属）") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isTargetAdmin) "当前为群管理员" else "当前为普通群成员",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                        TextButton(
                            text = if (isTargetAdmin) "取消管理员" else "设为管理员",
                            enabled = !isBusy,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    store.setGroupMemberAdmin(roomId, liveMember.userId, !isTargetAdmin)
                                        .onFailure { Toast.makeText(context, it.message ?: "设置失败", Toast.LENGTH_SHORT).show() }
                                    isBusy = false
                                }
                            },
                        )
                    }
                }
            }

            if (canMute) {
                AndroidManageSectionCard("禁言管理") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GroupManagementPolicy.MUTE_PRESETS.forEach { preset ->
                            AndroidManageChip(label = preset.label, enabled = !isBusy) {
                                isBusy = true
                                scope.launch {
                                    store.muteGroupMember(roomId, liveMember.userId, preset.durationSec)
                                        .onFailure { Toast.makeText(context, it.message ?: "禁言失败", Toast.LENGTH_SHORT).show() }
                                    isBusy = false
                                }
                            }
                        }
                        AndroidManageChip(label = "解除禁言", accent = true, enabled = !isBusy) {
                            isBusy = true
                            scope.launch {
                                store.muteGroupMember(roomId, liveMember.userId, 0)
                                    .onFailure { Toast.makeText(context, it.message ?: "解除禁言失败", Toast.LENGTH_SHORT).show() }
                                isBusy = false
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TextField(
                            value = muteDaysInput,
                            onValueChange = { v -> muteDaysInput = v.filter { it.isDigit() }.take(2) },
                            modifier = Modifier.weight(1f),
                            label = "天",
                            useLabelAsPlaceholder = false,
                            singleLine = true,
                        )
                        TextField(
                            value = muteHoursInput,
                            onValueChange = { v -> muteHoursInput = v.filter { it.isDigit() }.take(2) },
                            modifier = Modifier.weight(1f),
                            label = "时",
                            useLabelAsPlaceholder = false,
                            singleLine = true,
                        )
                        TextField(
                            value = muteMinutesInput,
                            onValueChange = { v -> muteMinutesInput = v.filter { it.isDigit() }.take(3) },
                            modifier = Modifier.weight(1f),
                            label = "分",
                            useLabelAsPlaceholder = false,
                            singleLine = true,
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(
                            text = "按自定义时长禁言",
                            enabled = !isBusy,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                val sec = GroupManagementPolicy.computeMuteDurationSeconds(
                                    days = muteDaysInput.toIntOrNull() ?: 0,
                                    hours = muteHoursInput.toIntOrNull() ?: 0,
                                    minutes = muteMinutesInput.toIntOrNull() ?: 0,
                                )
                                if (sec <= 0) {
                                    Toast.makeText(context, "请输入大于 0 的禁言时长", Toast.LENGTH_SHORT).show()
                                    return@TextButton
                                }
                                isBusy = true
                                scope.launch {
                                    store.muteGroupMember(roomId, liveMember.userId, sec)
                                        .onFailure { Toast.makeText(context, it.message ?: "禁言失败", Toast.LENGTH_SHORT).show() }
                                    isBusy = false
                                }
                            },
                        )
                    }
                }
            }

            if (canKick) {
                AndroidManageSectionCard("移出群聊") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { rejectAddRequest = !rejectAddRequest }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "拒绝此人再次加群申请",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        GlassSwitch(
                            checked = rejectAddRequest,
                            onCheckedChange = { rejectAddRequest = it },
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        AndroidManageChip(label = "移出群聊", destructive = true, enabled = !isBusy) {
                            showConfirmKick = true
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(text = "关闭", enabled = !isBusy, onClick = onDismiss)
        }
    }

    if (showConfirmKick) {
        CenteredDialog(
            show = true,
            title = "移出群成员？",
            summary = "确定将「${liveMember.displayName} (${liveMember.userId})」移出本群吗？" +
                if (rejectAddRequest) "（同时拒绝再次加群）" else "",
            onDismissRequest = { if (!isBusy) showConfirmKick = false },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    text = "取消",
                    enabled = !isBusy,
                    onClick = { showConfirmKick = false },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = if (isBusy) "处理中…" else "确定移出",
                    enabled = !isBusy,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isBusy = true
                        scope.launch {
                            store.kickGroupMemberWithOption(roomId, liveMember.userId, rejectAddRequest)
                                .onSuccess {
                                    showConfirmKick = false
                                    onDismiss()
                                }
                                .onFailure { Toast.makeText(context, it.message ?: "移出失败", Toast.LENGTH_SHORT).show() }
                            isBusy = false
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupMemberCustomMuteDialog(
    roomId: Long,
    groupName: String,
    member: GroupMember,
    store: AppStore,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val members = store.groupMembersByRoom[roomId].orEmpty()
    val liveMember = remember(members, member) {
        members.firstOrNull { it.userId == member.userId } ?: member
    }
    var daysInput by remember(liveMember.userId) { mutableStateOf("0") }
    var hoursInput by remember(liveMember.userId) { mutableStateOf("0") }
    var minutesInput by remember(liveMember.userId) { mutableStateOf("10") }
    var isBusy by remember { mutableStateOf(false) }

    val nowMs = System.currentTimeMillis()
    val isMuted = liveMember.isMuted(nowMs)
    val previewSec = GroupManagementPolicy.computeMuteDurationSeconds(
        days = daysInput.toIntOrNull() ?: 0,
        hours = hoursInput.toIntOrNull() ?: 0,
        minutes = minutesInput.toIntOrNull() ?: 0,
    )

    CenteredDialog(
        show = true,
        title = "自定义禁言时长",
        summary = "$groupName · ${liveMember.displayName} (QQ ${liveMember.userId})",
        onDismissRequest = { if (!isBusy) onDismiss() },
    ) {
        val customMuteScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScrollbar(customMuteScrollState, compact = true)
                .verticalScroll(customMuteScrollState),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isMuted) {
                AndroidManageSectionCard("当前状态") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "禁言至 ${formatMuteUntil(liveMember.shutupTime)}",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                        AndroidManageChip(label = "解除禁言", accent = true, enabled = !isBusy) {
                            isBusy = true
                            scope.launch {
                                store.muteGroupMember(roomId, liveMember.userId, 0)
                                    .onSuccess { onDismiss() }
                                    .onFailure { Toast.makeText(context, it.message ?: "解除禁言失败", Toast.LENGTH_SHORT).show() }
                                isBusy = false
                            }
                        }
                    }
                }
            }

            AndroidManageSectionCard("自定义时长（天 / 时 / 分）") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TextField(
                        value = daysInput,
                        onValueChange = { v -> daysInput = v.filter { it.isDigit() }.take(2) },
                        modifier = Modifier.weight(1f),
                        label = "天",
                        useLabelAsPlaceholder = false,
                        singleLine = true,
                    )
                    TextField(
                        value = hoursInput,
                        onValueChange = { v -> hoursInput = v.filter { it.isDigit() }.take(2) },
                        modifier = Modifier.weight(1f),
                        label = "时",
                        useLabelAsPlaceholder = false,
                        singleLine = true,
                    )
                    TextField(
                        value = minutesInput,
                        onValueChange = { v -> minutesInput = v.filter { it.isDigit() }.take(3) },
                        modifier = Modifier.weight(1f),
                        label = "分",
                        useLabelAsPlaceholder = false,
                        singleLine = true,
                    )
                }
                Text(
                    text = if (previewSec > 0) {
                        "将禁言 ${GroupManagementPolicy.formatMuteDuration(previewSec)}（最长 30 天）"
                    } else {
                        "请输入大于 0 的禁言时长（最长 30 天）"
                    },
                    fontSize = 12.sp,
                    color = if (previewSec > 0) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onBackgroundVariant
                    },
                )
            }

            AndroidManageSectionCard("快速填充预设") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GroupManagementPolicy.MUTE_PRESETS.forEach { preset ->
                        AndroidManageChip(label = preset.label, enabled = !isBusy) {
                            val totalMin = preset.durationSec / 60
                            val d = totalMin / (24 * 60)
                            val h = (totalMin % (24 * 60)) / 60
                            val m = totalMin % 60
                            daysInput = d.toString()
                            hoursInput = h.toString()
                            minutesInput = m.toString()
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(text = "取消", enabled = !isBusy, onClick = onDismiss)
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                text = if (isBusy) "提交中…" else "确认禁言",
                enabled = !isBusy && previewSec > 0,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    isBusy = true
                    scope.launch {
                        store.muteGroupMember(roomId, liveMember.userId, previewSec)
                            .onSuccess { onDismiss() }
                            .onFailure { Toast.makeText(context, it.message ?: "禁言失败", Toast.LENGTH_SHORT).show() }
                        isBusy = false
                    }
                },
            )
        }
    }
}

@Composable
private fun AndroidManageSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
        content()
    }
}

@Composable
private fun AndroidManageChip(
    label: String,
    accent: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val bg = when {
        accent -> MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
        destructive -> Color(0xFFFF596A).copy(alpha = 0.14f)
        else -> MiuixTheme.colorScheme.surfaceContainerHighest
    }
    val fg = when {
        accent -> MiuixTheme.colorScheme.primary
        destructive -> Color(0xFFFF596A)
        else -> MiuixTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) fg else fg.copy(alpha = 0.45f),
            maxLines = 1,
        )
    }
}

private fun formatMuteUntil(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))
}
