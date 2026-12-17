// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ExperimentalFoundationApi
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
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.components.buildGroupMuteMenuItems
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.RemoveContact
import top.yukonga.miuix.kmp.icon.extended.Tune
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class MemberFilterMode(val label: String) {
    ALL("全部"),
    ADMINS("管理员"),
    MUTED("禁言中"),
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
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
    val liuli = LocalLiuliPalette.current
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
    var filterMode by remember(room.roomId) { mutableStateOf(MemberFilterMode.ALL) }
    var managingMember by remember(room.roomId) { mutableStateOf<GroupMember?>(null) }
    var customMuteMember by remember(room.roomId) { mutableStateOf<GroupMember?>(null) }
    var showRenameGroupDialog by remember(room.roomId) { mutableStateOf(false) }
    var groupNameInput by remember(room.roomId) { mutableStateOf(room.roomName) }
    var isSubmittingGroupRename by remember(room.roomId) { mutableStateOf(false) }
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
                    MemberFilterMode.ALL -> true
                    MemberFilterMode.ADMINS -> GroupRoleRank.from(m.role).rank >= GroupRoleRank.ADMIN.rank
                    MemberFilterMode.MUTED -> m.isMuted(nowMs)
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

    DesktopModalDialog(
        title = "群管理 · ${room.roomName}",
        subtitle = "群号 $rawGroupId · 我的身份：${selfRole.label}",
        onDismiss = onDismiss,
        width = 680.dp,
        maxHeight = 720.dp,
        headerActions = {
            TextButton(
                text = "刷新成员",
                onClick = { store.loadGroupMembersIfNeeded(room.roomId, force = true) },
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(liuli.surfaceCard)
                .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "群设置与快捷操作",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = liuli.onGlassSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ManagementChip("邀请好友", accent = true) {
                    showInviteFriendsDialog = true
                }
                ManagementChip("修改我的群名片") {
                    val selfMember = members.firstOrNull { it.userId == selfUin }
                    selfCardInput = selfMember?.card.orEmpty()
                    showSelfCardDialog = true
                }
                ManagementChip("群公告") {
                    onDismiss()
                    onOpenAnnouncements()
                }
                ManagementChip("群精华") {
                    onDismiss()
                    onOpenEssence()
                }
                ManagementChip("群相册") {
                    onDismiss()
                    onOpenAlbum()
                }
                ManagementChip("群荣誉") {
                    onDismiss()
                    onOpenHonor()
                }
                ManagementChip("活跃数据") {
                    onDismiss()
                    onOpenActiveData()
                }
                if (canManageGroup) {
                    ManagementChip("修改群名称") {
                        groupNameInput = room.roomName
                        showRenameGroupDialog = true
                    }
                    ManagementChip(
                        label = if (isTogglingWholeMute) "处理中…" else "开启全员禁言",
                        enabled = !isTogglingWholeMute,
                    ) {
                        isTogglingWholeMute = true
                        scope.launch {
                            store.setGroupWholeMute(room.roomId, true)
                                .onFailure { store.emitLocalToast(it.message ?: "开启全员禁言失败") }
                            isTogglingWholeMute = false
                        }
                    }
                    ManagementChip(
                        label = "关闭全员禁言",
                        enabled = !isTogglingWholeMute,
                    ) {
                        isTogglingWholeMute = true
                        scope.launch {
                            store.setGroupWholeMute(room.roomId, false)
                                .onFailure { store.emitLocalToast(it.message ?: "关闭全员禁言失败") }
                            isTogglingWholeMute = false
                        }
                    }
                }
                ManagementChip(
                    label = if (selfRole == GroupRoleRank.OWNER) "解散本群" else "退出群聊",
                    destructive = true,
                ) {
                    showLeaveOrDismissDialog = true
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "成员列表（共 ${members.size} 人 · 管理员 $adminCount 人 · 禁言中 $mutedCount 人）",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = liuli.onGlassSecondary,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DesktopSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "搜索成员备注 / 群名片 / 昵称 / QQ",
                modifier = Modifier.weight(1f),
            )
            MemberFilterMode.entries.forEach { mode ->
                val selected = filterMode == mode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) liuli.brand else liuli.hoverOverlay)
                        .clickable { filterMode = mode }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) liuli.onBrand else liuli.onGlass,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filteredMembers.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                Text("暂无符合条件的群成员", fontSize = 13.sp, color = liuli.onGlassSecondary)
            }
        } else {
            val membersListState = rememberLazyListState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
            ) {
                LazyColumn(
                    state = membersListState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                items(filteredMembers, key = { it.userId }) { member ->
                    val targetRole = GroupRoleRank.from(member.role)
                    val canManageMember = GroupManagementPolicy.canManageAnyMemberAction(
                        selfRole = selfRole,
                        selfUin = selfUin,
                        targetUin = member.userId,
                        targetRole = targetRole,
                    )
                    val badge = resolveSenderBadge(
                        member.role,
                        member.title,
                        hideCustomTitle = store.prefsState.removeGroupEmotes,
                    )
                    val isMuted = member.isMuted(nowMs)

                    val menuItems = buildList {
                        add(
                            LiuliContextMenuItem("查看资料", icon = MiuixIcons.ContactsCircle) {
                                onOpenUserProfile(
                                    UserProfileTarget(
                                        userId = member.userId,
                                        nameHint = member.displayName,
                                        sourceGroupId = room.roomId,
                                        roleHint = member.role,
                                        titleHint = member.title,
                                    ),
                                )
                            },
                        )
                        if (canManageMember) {
                            add(
                                LiuliContextMenuItem("管理成员…", icon = MiuixIcons.Tune) {
                                    managingMember = member
                                },
                            )
                        }
                        if (GroupManagementPolicy.canMuteMember(selfRole, selfUin, member.userId, targetRole)) {
                            addAll(
                                buildGroupMuteMenuItems(
                                    isMuted = isMuted,
                                    dividerBefore = true,
                                    onMuteDuration = { sec ->
                                        scope.launch {
                                            store.muteGroupMember(room.roomId, member.userId, sec)
                                                .onFailure { store.emitLocalToast(it.message ?: "禁言失败") }
                                        }
                                    },
                                    onCustomMute = { customMuteMember = member },
                                    onUnmute = {
                                        scope.launch {
                                            store.muteGroupMember(room.roomId, member.userId, 0)
                                                .onFailure { store.emitLocalToast(it.message ?: "解除禁言失败") }
                                        }
                                    },
                                ),
                            )
                        }
                        if (GroupManagementPolicy.canKickMember(selfRole, selfUin, member.userId, targetRole)) {
                            add(
                                LiuliContextMenuItem("移出群聊…", icon = MiuixIcons.RemoveContact, isDanger = true) {
                                    managingMember = member
                                },
                            )
                        }
                    }

                    ContextMenuArea(items = { menuItems }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(liuli.surfaceCard)
                                .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ChatAvatar(
                                id = member.userId,
                                name = member.displayName,
                                isGroup = false,
                                size = 34.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = member.displayName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (badge != null) {
                                        val badgeBg = when (badge.kind) {
                                            SenderBadgeKind.OWNER -> Color(0x33F59E0B)
                                            SenderBadgeKind.ADMIN -> Color(0x3310B981)
                                            SenderBadgeKind.TITLE -> Color(0x338B5CF6)
                                            SenderBadgeKind.ANONYMOUS -> liuli.onGlassSecondary.copy(alpha = 0.22f)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(badgeBg)
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                        ) {
                                            Text(badge.text, fontSize = 10.sp, color = liuli.onGlass)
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
                                    if (memberRemark != null) {
                                        append(" · 备注 $memberRemark")
                                    }
                                    if (member.card.isNotBlank() && member.nickname.isNotBlank() && member.card != member.nickname) {
                                        append(" · 昵称 ${member.nickname}")
                                    }
                                    if (isMuted) {
                                        append(" · 禁言至 ${formatMuteUntil(member.shutupTime)}")
                                    }
                                }
                                Text(
                                    text = sub,
                                    fontSize = 11.sp,
                                    color = liuli.onGlassSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (canManageMember) {
                                ManagementChip(label = "管理", accent = true) {
                                    managingMember = member
                                }
                            }
                        }
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(listState = membersListState)
            }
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

    val customMuteTarget = customMuteMember
    if (customMuteTarget != null) {
        GroupMemberCustomMuteDialog(
            roomId = room.roomId,
            groupName = room.roomName,
            member = customMuteTarget,
            store = store,
            onDismiss = { customMuteMember = null },
        )
    }

    if (showRenameGroupDialog) {
        DesktopModalDialog(
            title = "修改群名称",
            subtitle = room.roomName,
            onDismiss = { if (!isSubmittingGroupRename) showRenameGroupDialog = false },
            width = 400.dp,
            footer = {
                TextButton(
                    text = "取消",
                    enabled = !isSubmittingGroupRename,
                    onClick = { showRenameGroupDialog = false },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = if (isSubmittingGroupRename) "保存中…" else "保存",
                    enabled = !isSubmittingGroupRename && groupNameInput.isNotBlank(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isSubmittingGroupRename = true
                        scope.launch {
                            store.setGroupName(room.roomId, groupNameInput)
                                .onSuccess { showRenameGroupDialog = false }
                                .onFailure { store.emitLocalToast(it.message ?: "修改群名称失败") }
                            isSubmittingGroupRename = false
                        }
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = groupNameInput,
                onValueChange = { groupNameInput = it },
                placeholder = "输入新群名称",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showSelfCardDialog) {
        DesktopModalDialog(
            title = "修改我的群名片",
            subtitle = room.roomName,
            onDismiss = { if (!isSubmittingSelfCard) showSelfCardDialog = false },
            width = 400.dp,
            footer = {
                TextButton(
                    text = "取消",
                    enabled = !isSubmittingSelfCard,
                    onClick = { showSelfCardDialog = false },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "清空",
                    enabled = !isSubmittingSelfCard && selfUin > 0L,
                    onClick = {
                        isSubmittingSelfCard = true
                        scope.launch {
                            store.setGroupMemberCard(room.roomId, selfUin, "")
                                .onSuccess { showSelfCardDialog = false }
                                .onFailure { store.emitLocalToast(it.message ?: "清空群名片失败") }
                            isSubmittingSelfCard = false
                        }
                    },
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = if (isSubmittingSelfCard) "保存中…" else "保存",
                    enabled = !isSubmittingSelfCard && selfUin > 0L,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isSubmittingSelfCard = true
                        scope.launch {
                            store.setGroupMemberCard(room.roomId, selfUin, selfCardInput)
                                .onSuccess { showSelfCardDialog = false }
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
                placeholder = "输入我在本群的群名片（留空可恢复昵称）",
                modifier = Modifier.fillMaxWidth(),
            )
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
        DesktopModalDialog(
            title = if (isOwner) "解散群聊？" else "退出群聊？",
            subtitle = if (isOwner) {
                "确定要解散「${room.roomName}」（群号 $rawGroupId）吗？此操作不可撤销。"
            } else {
                "确定要退出「${room.roomName}」（群号 $rawGroupId）吗？"
            },
            onDismiss = { if (!isSubmittingLeave) showLeaveOrDismissDialog = false },
            width = 400.dp,
            footer = {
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
                                .onFailure { store.emitLocalToast(it.message ?: "操作失败") }
                            isSubmittingLeave = false
                        }
                    },
                )
            },
        ) {
            Text(
                text = if (isOwner) "群主退群将解散该群，请谨慎确认。" else "退出后将从会话列表中移除该群。",
                fontSize = 13.sp,
                color = liuli.onGlassSecondary,
            )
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
    val liuli = LocalLiuliPalette.current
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

    DesktopModalDialog(
        title = "管理成员 · ${liveMember.displayName}",
        subtitle = "$groupName · QQ ${liveMember.userId}",
        onDismiss = { if (!isBusy) onDismiss() },
        width = 520.dp,
        maxHeight = 680.dp,
        footer = {
            TextButton(text = "关闭", enabled = !isBusy, onClick = onDismiss)
        },
    ) {
        val manageDetailScrollState = rememberScrollState()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(manageDetailScrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(liuli.surfaceCard)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ChatAvatar(
                    id = liveMember.userId,
                    name = liveMember.displayName,
                    isGroup = false,
                    size = 42.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = liveMember.displayName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildString {
                        append(targetRole.label)
                        if (!liveMember.title.isNullOrBlank()) append(" · 头衔「${liveMember.title}」")
                        if (isMuted) append(" · 禁言至 ${formatMuteUntil(liveMember.shutupTime)}")
                    }
                    Text(
                        text = meta,
                        fontSize = 11.sp,
                        color = if (isMuted) Color(0xFFFF596A) else liuli.onGlassSecondary,
                    )
                }
            }

            if (!canEditCard && !canSetTitle && !canSetAdmin && !canMute && !canKick) {
                Text(
                    text = "当前权限无法对该成员执行管理操作",
                    fontSize = 13.sp,
                    color = liuli.onGlassSecondary,
                )
            }

            if (canEditCard) {
                ManageSectionCard("群名片") {
                    DesktopCompactTextField(
                        value = cardInput,
                        onValueChange = { cardInput = it },
                        placeholder = "输入新群名片（留空则恢复默认昵称）",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            text = "清空",
                            enabled = !isBusy,
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    store.setGroupMemberCard(roomId, liveMember.userId, "")
                                        .onSuccess { cardInput = "" }
                                        .onFailure { store.emitLocalToast(it.message ?: "清空群名片失败") }
                                    isBusy = false
                                }
                            },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        TextButton(
                            text = "保存名片",
                            enabled = !isBusy,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    store.setGroupMemberCard(roomId, liveMember.userId, cardInput)
                                        .onFailure { store.emitLocalToast(it.message ?: "修改群名片失败") }
                                    isBusy = false
                                }
                            },
                        )
                    }
                }
            }

            if (canSetTitle) {
                ManageSectionCard("专属头衔（群主专属）") {
                    DesktopCompactTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        placeholder = "输入专属头衔（留空清除头衔）",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            text = "清除头衔",
                            enabled = !isBusy,
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    store.setGroupMemberSpecialTitle(roomId, liveMember.userId, "")
                                        .onSuccess { titleInput = "" }
                                        .onFailure { store.emitLocalToast(it.message ?: "清除头衔失败") }
                                    isBusy = false
                                }
                            },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        TextButton(
                            text = "授予头衔",
                            enabled = !isBusy && titleInput.isNotBlank(),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    store.setGroupMemberSpecialTitle(roomId, liveMember.userId, titleInput)
                                        .onFailure { store.emitLocalToast(it.message ?: "授予头衔失败") }
                                    isBusy = false
                                }
                            },
                        )
                    }
                }
            }

            if (canSetAdmin) {
                val isTargetAdmin = targetRole == GroupRoleRank.ADMIN
                ManageSectionCard("管理员权限（群主专属）") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isTargetAdmin) "当前为群管理员" else "当前为普通群成员",
                            fontSize = 12.sp,
                            color = liuli.onGlassSecondary,
                        )
                        TextButton(
                            text = if (isTargetAdmin) "取消管理员" else "设为管理员",
                            enabled = !isBusy,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    store.setGroupMemberAdmin(roomId, liveMember.userId, !isTargetAdmin)
                                        .onFailure { store.emitLocalToast(it.message ?: "设置管理员失败") }
                                    isBusy = false
                                }
                            },
                        )
                    }
                }
            }

            if (canMute) {
                ManageSectionCard("禁言管理") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GroupManagementPolicy.MUTE_PRESETS.forEach { preset ->
                            ManagementChip(label = preset.label, enabled = !isBusy) {
                                isBusy = true
                                scope.launch {
                                    store.muteGroupMember(roomId, liveMember.userId, preset.durationSec)
                                        .onFailure { store.emitLocalToast(it.message ?: "禁言失败") }
                                    isBusy = false
                                }
                            }
                        }
                        ManagementChip(label = "解除禁言", accent = true, enabled = !isBusy) {
                            isBusy = true
                            scope.launch {
                                store.muteGroupMember(roomId, liveMember.userId, 0)
                                    .onFailure { store.emitLocalToast(it.message ?: "解除禁言失败") }
                                isBusy = false
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DesktopCompactTextField(
                            value = muteDaysInput,
                            onValueChange = { v -> muteDaysInput = v.filter { it.isDigit() }.take(2) },
                            placeholder = "天",
                            modifier = Modifier.weight(1f),
                        )
                        Text("天", fontSize = 12.sp, color = liuli.onGlassSecondary)
                        DesktopCompactTextField(
                            value = muteHoursInput,
                            onValueChange = { v -> muteHoursInput = v.filter { it.isDigit() }.take(2) },
                            placeholder = "时",
                            modifier = Modifier.weight(1f),
                        )
                        Text("时", fontSize = 12.sp, color = liuli.onGlassSecondary)
                        DesktopCompactTextField(
                            value = muteMinutesInput,
                            onValueChange = { v -> muteMinutesInput = v.filter { it.isDigit() }.take(3) },
                            placeholder = "分",
                            modifier = Modifier.weight(1f),
                        )
                        Text("分", fontSize = 12.sp, color = liuli.onGlassSecondary)
                        TextButton(
                            text = "自定义禁言",
                            enabled = !isBusy,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                val sec = GroupManagementPolicy.computeMuteDurationSeconds(
                                    days = muteDaysInput.toIntOrNull() ?: 0,
                                    hours = muteHoursInput.toIntOrNull() ?: 0,
                                    minutes = muteMinutesInput.toIntOrNull() ?: 0,
                                )
                                if (sec <= 0) {
                                    store.emitLocalToast("请输入大于 0 的禁言时长")
                                    return@TextButton
                                }
                                isBusy = true
                                scope.launch {
                                    store.muteGroupMember(roomId, liveMember.userId, sec)
                                        .onFailure { store.emitLocalToast(it.message ?: "禁言失败") }
                                    isBusy = false
                                }
                            },
                        )
                    }
                }
            }

            if (canKick) {
                ManageSectionCard("移出群聊") {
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
                            text = "同时拒绝此人再次加群申请",
                            fontSize = 12.sp,
                            color = liuli.onGlass,
                        )
                        Switch(
                            checked = rejectAddRequest,
                            onCheckedChange = { rejectAddRequest = it },
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        ManagementChip(label = "移出群聊", destructive = true, enabled = !isBusy) {
                            showConfirmKick = true
                        }
                    }
                }
            }
            }
            DesktopVerticalScrollbarOverlay(scrollState = manageDetailScrollState)
        }
    }

    if (showConfirmKick) {
        DesktopModalDialog(
            title = "移出群成员？",
            subtitle = "确定将「${liveMember.displayName} (${liveMember.userId})」移出本群吗？" +
                if (rejectAddRequest) "（同时拒绝再次加群）" else "",
            onDismiss = { if (!isBusy) showConfirmKick = false },
            width = 380.dp,
            footer = {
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
                                .onFailure { store.emitLocalToast(it.message ?: "移出成员失败") }
                            isBusy = false
                        }
                    },
                )
            },
        ) {
            Text(
                text = "移出后该成员将不再接收本群消息。",
                fontSize = 13.sp,
                color = liuli.onGlassSecondary,
            )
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
    val liuli = LocalLiuliPalette.current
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

    DesktopModalDialog(
        title = "自定义禁言时长",
        subtitle = "$groupName · ${liveMember.displayName} (QQ ${liveMember.userId})",
        onDismiss = { if (!isBusy) onDismiss() },
        width = 430.dp,
        maxHeight = 460.dp,
        footer = {
            if (isMuted) {
                TextButton(
                    text = "解除禁言",
                    enabled = !isBusy,
                    onClick = {
                        isBusy = true
                        scope.launch {
                            store.muteGroupMember(roomId, liveMember.userId, 0)
                                .onSuccess { onDismiss() }
                                .onFailure { store.emitLocalToast(it.message ?: "解除禁言失败") }
                            isBusy = false
                        }
                    },
                )
                Spacer(modifier = Modifier.weight(1f))
            }
            TextButton(
                text = "取消",
                enabled = !isBusy,
                onClick = onDismiss,
            )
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
                            .onFailure { store.emitLocalToast(it.message ?: "禁言失败") }
                        isBusy = false
                    }
                },
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isMuted) {
                ManageSectionCard("当前状态") {
                    Text(
                        text = "当前处于禁言状态（至 ${formatMuteUntil(liveMember.shutupTime)}）",
                        fontSize = 12.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
            }

            ManageSectionCard("自定义时长（天 / 时 / 分）") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DesktopCompactTextField(
                        value = daysInput,
                        onValueChange = { v -> daysInput = v.filter { it.isDigit() }.take(2) },
                        placeholder = "0",
                        modifier = Modifier.weight(1f),
                    )
                    Text("天", fontSize = 12.sp, color = liuli.onGlassSecondary)
                    DesktopCompactTextField(
                        value = hoursInput,
                        onValueChange = { v -> hoursInput = v.filter { it.isDigit() }.take(2) },
                        placeholder = "0",
                        modifier = Modifier.weight(1f),
                    )
                    Text("时", fontSize = 12.sp, color = liuli.onGlassSecondary)
                    DesktopCompactTextField(
                        value = minutesInput,
                        onValueChange = { v -> minutesInput = v.filter { it.isDigit() }.take(3) },
                        placeholder = "10",
                        modifier = Modifier.weight(1f),
                    )
                    Text("分", fontSize = 12.sp, color = liuli.onGlassSecondary)
                }
                Text(
                    text = if (previewSec > 0) {
                        "将禁言 ${GroupManagementPolicy.formatMuteDuration(previewSec)}（最长 30 天）"
                    } else {
                        "请输入大于 0 的禁言时长（最长 30 天）"
                    },
                    fontSize = 12.sp,
                    color = if (previewSec > 0) liuli.brand else liuli.onGlassSecondary,
                )
            }

            ManageSectionCard("快速填充预设") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GroupManagementPolicy.MUTE_PRESETS.forEach { preset ->
                        ManagementChip(label = preset.label, enabled = !isBusy) {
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
    }
}

@Composable
private fun ManageSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(liuli.surfaceCard)
            .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = liuli.onGlassSecondary,
        )
        content()
    }
}

@Composable
private fun ManagementChip(
    label: String,
    accent: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val bg = when {
        accent -> liuli.brand.copy(alpha = 0.16f)
        destructive -> Color(0xFFFF596A).copy(alpha = 0.14f)
        else -> liuli.hoverOverlay
    }
    val fg = when {
        accent -> liuli.brand
        destructive -> Color(0xFFFF596A)
        else -> liuli.onGlass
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
