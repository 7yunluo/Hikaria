// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.protocol.CloudHistoryFetchMode
import im.yunluo7.hikaria.model.SenderBadgeKind
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.model.resolveSenderBadge
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupMentionPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.dialogs.AddFriendDialog
import im.yunluo7.hikaria.ui.dialogs.InviteFriendsToGroupDialog
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.RemoveContact
import top.yukonga.miuix.kmp.icon.extended.Reply
import top.yukonga.miuix.kmp.icon.extended.Tune
import kotlin.math.abs

private val RightPanelIslandShape = RoundedCornerShape(14.dp)
private val RightPanelSummaryCardShape = RoundedCornerShape(12.dp)
private val RightPanelPillShape = RoundedCornerShape(6.dp)
private val RightPanelRowShape = RoundedCornerShape(8.dp)
private val RightPanelBadgeShape = RoundedCornerShape(5.dp)

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun WindowScope.RightSidePanel(
    store: AppStore,
    room: Room,
    onOpenGroupProfile: (Long) -> Unit = {},
    onOpenGroupManagement: (Long) -> Unit = {},
    onManageGroupMember: (Long, GroupMember) -> Unit = { _, _ -> },
    onCustomMuteMember: (Long, GroupMember) -> Unit = { _, _ -> },
    onOpenGroupAnnouncements: (Long) -> Unit = {},
    onOpenGroupEssence: (Long) -> Unit = {},
    onOpenGroupAlbum: (Long) -> Unit = {},
    onOpenGroupHonor: (Long) -> Unit = {},
    onOpenGroupActiveData: (Long) -> Unit = {},
    onOpenGroupFiles: (Long) -> Unit,
    onOpenMediaGallery: (Long) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onMentionMember: (GroupMember) -> Unit,
    onOpenAiSettings: () -> Unit = {},
    isUndecorated: Boolean = false,
    onToggleWindowMaximize: () -> Unit = {},
    onRestoreBeforeDrag: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (AiAssistantIds.isAiAssistantRoom(room.roomId)) {
        DesktopAiAssistantSidePanel(
            store = store,
            onOpenAiSettings = onOpenAiSettings,
            isUndecorated = isUndecorated,
            onToggleWindowMaximize = onToggleWindowMaximize,
            onRestoreBeforeDrag = onRestoreBeforeDrag,
            modifier = modifier,
        )
        return
    }
    val liuli = LocalLiuliPalette.current
    val rawUin = abs(room.roomId)

    var moreActionsExpanded by remember(room.roomId) { mutableStateOf(false) }
    var showInviteFriendsDialog by remember(room.roomId) { mutableStateOf(false) }
    var addFriendMemberTarget by remember(room.roomId) { mutableStateOf<GroupMember?>(null) }

    val isBridgeConnected by remember(store) { derivedStateOf { store.isBridgeConnected } }
    LaunchedEffect(room.roomId, room.isGroup, isBridgeConnected) {
        if (room.isGroup) {
            store.loadGroupMembersIfNeeded(room.roomId)
        }
    }

    val isFetchingCloudHistory by remember(store, room.roomId) {
        derivedStateOf { room.roomId in store.fetchingCloudHistoryRoomIds }
    }
    val isStoppingCloudHistory by remember(store, room.roomId) {
        derivedStateOf { room.roomId in store.stoppingCloudHistoryRoomIds }
    }
    val effectiveNotifyMode by remember(store) {
        derivedStateOf { store.effectiveNotificationMode }
    }
    val notifyPriorityThreshold by remember(store) {
        derivedStateOf { store.prefsState.notifyPriority.coerceIn(1, 5) }
    }

    GlassPanel(
        modifier = modifier.fillMaxHeight(),
        shape = RightPanelIslandShape,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            // 顶部摘要卡片（顶部空白区支持拖动窗口）
            HikariaWindowDragArea(
                enabled = isUndecorated,
                onDoubleClick = onToggleWindowMaximize,
                onRestoreBeforeDrag = onRestoreBeforeDrag,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RightPanelSummaryCardShape)
                        .background(liuli.surfaceCard)
                        .border(1.dp, liuli.hairline, RightPanelSummaryCardShape)
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ChatAvatar(
                        id = room.roomId,
                        name = room.roomName,
                        isGroup = room.isGroup,
                        size = 54.dp,
                        onClick = {
                            if (!room.isGroup) {
                                onOpenUserProfile(
                                    UserProfileTarget(
                                        userId = room.roomId,
                                        nameHint = room.roomName,
                                    ),
                                )
                            } else {
                                onOpenGroupProfile(room.roomId)
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    RightPanelSummaryNameButton(
                        roomName = room.roomName,
                        isUndecorated = isUndecorated,
                        onRestoreBeforeDrag = onRestoreBeforeDrag,
                        onClick = {
                            if (!room.isGroup) {
                                onOpenUserProfile(
                                    UserProfileTarget(
                                        userId = room.roomId,
                                        nameHint = room.roomName,
                                    ),
                                )
                            } else {
                                onOpenGroupProfile(room.roomId)
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = if (room.isGroup) "群号 $rawUin · 点击复制" else "QQ $rawUin · 点击复制",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                        modifier = Modifier
                            .clip(RightPanelPillShape)
                            .clickable {
                                DesktopPlatform.copyTextToClipboard(rawUin.toString())
                                store.emitLocalToast("已复制号码：$rawUin")
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 快捷操作芯片（常用操作常驻，其余默认折叠并支持展开）
            val notifyLabel = if (effectiveNotifyMode == NotificationMode.QQ_NATIVE) {
                room.effectiveNotifyMode.shortLabel
            } else {
                "优先级 ${room.priority}"
            }
            val actionGroups = remember(
                room.roomId,
                room.isGroup,
                room.isPinned,
                room.effectiveNotifyMode,
                room.priority,
                effectiveNotifyMode,
                notifyPriorityThreshold,
                notifyLabel,
                isFetchingCloudHistory,
                isStoppingCloudHistory,
            ) {
                val onToggleNotify: () -> Unit = if (effectiveNotifyMode == NotificationMode.QQ_NATIVE) {
                    {
                        val next = if (room.effectiveNotifyMode == RoomNotifyMode.NOTIFY) {
                            RoomNotifyMode.RECEIVE_NO_NOTIFY
                        } else {
                            RoomNotifyMode.NOTIFY
                        }
                        store.setRoomNotifyMode(room.roomId, next)
                    }
                } else {
                    val muted = room.priority < notifyPriorityThreshold
                    {
                        val nextPriority = if (muted) maxOf(3, notifyPriorityThreshold) else 1
                        store.setRoomPriority(room.roomId, nextPriority)
                    }
                }
                buildRightPanelActions(
                    isGroup = room.isGroup,
                    isPinned = room.isPinned,
                    notifyLabel = notifyLabel,
                    onOpenGroupManagement = { onOpenGroupManagement(room.roomId) },
                    onOpenGroupAnnouncements = { onOpenGroupAnnouncements(room.roomId) },
                    onOpenGroupFiles = { onOpenGroupFiles(room.roomId) },
                    onOpenGroupEssence = { onOpenGroupEssence(room.roomId) },
                    onOpenGroupAlbum = { onOpenGroupAlbum(room.roomId) },
                    onOpenGroupHonor = { onOpenGroupHonor(room.roomId) },
                    onOpenGroupActiveData = { onOpenGroupActiveData(room.roomId) },
                    onSendGroupSign = { store.sendGroupSign(room.roomId) },
                    onOpenGroupHomework = {
                        DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.groupHomework(rawUin).url)
                        store.emitLocalToast("已在浏览器中打开群作业")
                    },
                    onOpenGroupLuckyWord = {
                        DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.groupLuckyWord(rawUin).url)
                        store.emitLocalToast("已在浏览器中打开群幸运字符")
                    },
                    onOpenMediaGallery = { onOpenMediaGallery(room.roomId) },
                    isFetchingCloudHistory = isFetchingCloudHistory,
                    isStoppingCloudHistory = isStoppingCloudHistory,
                    onFetchCloudHistory = {
                        store.fetchRoomCloudHistory(room.roomId, CloudHistoryFetchMode.LATEST)
                    },
                    onStopCloudHistory = {
                        store.stopRoomCloudHistory(room.roomId)
                    },
                    onTogglePin = { store.togglePinRoom(room.roomId) },
                    onToggleNotify = onToggleNotify,
                )
            }

            RightSidePanelActionSection(
                actionGroups = actionGroups,
                moreActionsExpanded = moreActionsExpanded,
                onToggleMoreActions = { moreActionsExpanded = !moreActionsExpanded },
            )

            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(liuli.hairline),
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (room.isGroup) {
                RightPanelGroupMembersSection(
                    store = store,
                    roomId = room.roomId,
                    onOpenUserProfile = onOpenUserProfile,
                    onMentionMember = onMentionMember,
                    onManageGroupMember = onManageGroupMember,
                    onCustomMuteMember = onCustomMuteMember,
                    onOpenInviteFriends = { showInviteFriendsDialog = true },
                    onAddFriendTarget = { addFriendMemberTarget = it },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            } else {
                RightPanelSharedGroupsSection(
                    store = store,
                    targetUserId = room.roomId,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }

    if (showInviteFriendsDialog && room.isGroup) {
        InviteFriendsToGroupDialog(
            roomId = room.roomId,
            groupName = room.roomName,
            store = store,
            onDismiss = { showInviteFriendsDialog = false },
        )
    }

    addFriendMemberTarget?.let { member ->
        AddFriendDialog(
            store = store,
            initialUserId = member.userId,
            initialGroupId = room.roomId,
            initialNameHint = member.displayName,
            onDismiss = { addFriendMemberTarget = null },
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun WindowScope.RightPanelSummaryNameButton(
    roomName: String,
    isUndecorated: Boolean,
    onRestoreBeforeDrag: () -> Unit,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var summaryNameHovered by remember { mutableStateOf(false) }
    HikariaWindowDragArea(
        enabled = isUndecorated,
        onClick = onClick,
        onRestoreBeforeDrag = onRestoreBeforeDrag,
        modifier = Modifier
            .clip(RightPanelPillShape)
            .background(if (summaryNameHovered) liuli.onGlass.copy(alpha = 0.08f) else Color.Transparent)
            .onPointerEvent(PointerEventType.Enter) { summaryNameHovered = true }
            .onPointerEvent(PointerEventType.Exit) { summaryNameHovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = roomName,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = liuli.onGlass,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RightPanelGroupMembersSection(
    store: AppStore,
    roomId: Long,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onMentionMember: (GroupMember) -> Unit,
    onManageGroupMember: (Long, GroupMember) -> Unit,
    onCustomMuteMember: (Long, GroupMember) -> Unit,
    onOpenInviteFriends: () -> Unit,
    onAddFriendTarget: (GroupMember) -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    var memberQuery by remember(roomId) { mutableStateOf("") }
    val members by remember(store, roomId) {
        derivedStateOf { store.groupMembersByRoom[roomId].orEmpty() }
    }
    val friendRemarks by remember(store) {
        derivedStateOf { store.friendRemarksByUserId }
    }
    val hideCustomTitle by remember(store) {
        derivedStateOf { store.prefsState.removeGroupEmotes }
    }
    val selfUin by remember(store) {
        derivedStateOf { store.selfAccount?.uin ?: 0L }
    }
    val selfRank = remember(members, selfUin) {
        val role = members.firstOrNull { it.userId == selfUin }?.role?.lowercase().orEmpty()
        GroupRoleRank.from(role)
    }
    val sortedFilteredMembers = remember(members, memberQuery, friendRemarks) {
        GroupMentionPolicy.filterAndSortMembers(
            members = members,
            rawQuery = memberQuery,
            remarkByUserId = friendRemarks,
        )
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "群成员 (${members.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = liuli.onGlassSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "邀请",
                fontSize = 11.sp,
                color = liuli.brand,
                modifier = Modifier
                    .clip(RightPanelPillShape)
                    .clickable(onClick = onOpenInviteFriends)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            Text(
                text = "刷新",
                fontSize = 11.sp,
                color = liuli.brand,
                modifier = Modifier
                    .clip(RightPanelPillShape)
                    .clickable { store.loadGroupMembersIfNeeded(roomId, force = true) }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        DesktopSearchField(
            query = memberQuery,
            onQueryChange = { memberQuery = it },
            placeholder = "搜索成员 / 备注 / QQ",
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(6.dp))

        val membersListState = rememberLazyListState()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            LazyColumn(
                state = membersListState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(
                    items = sortedFilteredMembers,
                    key = { it.userId },
                    contentType = { "group_member" },
                ) { member ->
                    RightPanelGroupMemberRow(
                        store = store,
                        roomId = roomId,
                        member = member,
                        memberRemark = friendRemarks[member.userId]?.takeIf { it.isNotBlank() && it != member.displayName },
                        hideCustomTitle = hideCustomTitle,
                        selfUin = selfUin,
                        selfRank = selfRank,
                        onOpenUserProfile = onOpenUserProfile,
                        onMentionMember = onMentionMember,
                        onManageGroupMember = onManageGroupMember,
                        onCustomMuteMember = onCustomMuteMember,
                        onAddFriendTarget = onAddFriendTarget,
                    )
                }
            }
            DesktopVerticalScrollbarOverlay(listState = membersListState)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RightPanelGroupMemberRow(
    store: AppStore,
    roomId: Long,
    member: GroupMember,
    memberRemark: String?,
    hideCustomTitle: Boolean,
    selfUin: Long,
    selfRank: GroupRoleRank,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onMentionMember: (GroupMember) -> Unit,
    onManageGroupMember: (Long, GroupMember) -> Unit,
    onCustomMuteMember: (Long, GroupMember) -> Unit,
    onAddFriendTarget: (GroupMember) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val badge = remember(member.role, member.title, hideCustomTitle) {
        resolveSenderBadge(
            member.role,
            member.title,
            hideCustomTitle = hideCustomTitle,
        )
    }
    val isSelfMember = member.userId == selfUin

    ContextMenuArea(
        items = {
            buildList {
                add(
                    LiuliContextMenuItem("查看资料", icon = MiuixIcons.ContactsCircle) {
                        onOpenUserProfile(
                            UserProfileTarget(
                                userId = member.userId,
                                nameHint = member.displayName,
                                sourceGroupId = roomId,
                                roleHint = member.role,
                                titleHint = member.title,
                            ),
                        )
                    },
                )
                add(LiuliContextMenuItem("@${member.displayName}", icon = MiuixIcons.Reply) { onMentionMember(member) })
                if (!isSelfMember) {
                    add(
                        LiuliContextMenuItem("发起私聊", icon = MiuixIcons.Messages) {
                            store.openPrivateChat(member.userId, member.displayName)
                        },
                    )
                    val isFriendMember = store.contactsById[member.userId]?.let { !it.isGroup } == true
                    if (!isFriendMember) {
                        add(
                            LiuliContextMenuItem("添加好友…", icon = MiuixIcons.ContactsCircle) {
                                onAddFriendTarget(member)
                            },
                        )
                    }
                    add(LiuliContextMenuItem("拍一拍", icon = MiuixIcons.Favorites) { store.sendPoke(roomId, member.userId) })
                }
                val targetRole = GroupRoleRank.from(member.role)
                val canManageThisMember = GroupManagementPolicy.canManageAnyMemberAction(
                    selfRole = selfRank,
                    selfUin = selfUin,
                    targetUin = member.userId,
                    targetRole = targetRole,
                )
                if (canManageThisMember) {
                    add(
                        LiuliContextMenuItem(
                            label = if (isSelfMember) "修改我的群名片/头衔" else "管理成员…",
                            icon = MiuixIcons.Tune,
                            dividerBefore = true,
                        ) {
                            onManageGroupMember(roomId, member)
                        },
                    )
                }
                if (GroupManagementPolicy.canMuteMember(selfRank, selfUin, member.userId, targetRole)) {
                    addAll(
                        buildGroupMuteMenuItems(
                            isMuted = member.isMuted(),
                            dividerBefore = !canManageThisMember,
                            onMuteDuration = { sec -> store.banGroupMember(roomId, member.userId, sec) },
                            onCustomMute = { onCustomMuteMember(roomId, member) },
                            onUnmute = { store.banGroupMember(roomId, member.userId, 0) },
                        ),
                    )
                }
                if (GroupManagementPolicy.canKickMember(selfRank, selfUin, member.userId, targetRole)) {
                    add(
                        LiuliContextMenuItem(
                            label = "移出群聊…",
                            icon = MiuixIcons.RemoveContact,
                            isDanger = true,
                        ) {
                            onManageGroupMember(roomId, member)
                        },
                    )
                }
            }
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RightPanelRowShape)
                .combinedClickable(
                    onClick = {
                        onOpenUserProfile(
                            UserProfileTarget(
                                userId = member.userId,
                                nameHint = member.displayName,
                                sourceGroupId = roomId,
                                roleHint = member.role,
                                titleHint = member.title,
                            ),
                        )
                    },
                    onDoubleClick = {
                        if (!isSelfMember) {
                            store.openPrivateChat(member.userId, member.displayName)
                        }
                    },
                )
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChatAvatar(
                id = member.userId,
                name = member.displayName,
                isGroup = false,
                size = 26.dp,
            )
            if (memberRemark != null) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = member.displayName,
                        fontSize = 12.sp,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "备注: $memberRemark",
                        fontSize = 10.sp,
                        color = liuli.onGlassSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    text = member.displayName,
                    fontSize = 12.sp,
                    color = liuli.onGlass,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (badge != null) {
                val badgeColor = when (badge.kind) {
                    SenderBadgeKind.OWNER -> Color(0x33F59E0B)
                    SenderBadgeKind.ADMIN -> Color(0x3310B981)
                    SenderBadgeKind.TITLE -> Color(0x338B5CF6)
                    SenderBadgeKind.ANONYMOUS -> liuli.onGlassSecondary.copy(alpha = 0.22f)
                }
                Box(
                    modifier = Modifier
                        .clip(RightPanelBadgeShape)
                        .background(badgeColor)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = badge.text,
                        fontSize = 10.sp,
                        color = liuli.onGlass,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun RightPanelSharedGroupsSection(
    store: AppStore,
    targetUserId: Long,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val sharedGroups by remember(store, targetUserId) {
        derivedStateOf {
            val membersMap = store.groupMembersByRoom
            store.rooms.mapNotNull { r ->
                if (r.isGroup && membersMap[r.roomId]?.any { it.userId == targetUserId } == true) {
                    r.roomId to r.roomName
                } else {
                    null
                }
            }
        }
    }

    Column(modifier = modifier) {
        Text(
            text = "共同群聊 (${sharedGroups.size})",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = liuli.onGlassSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        if (sharedGroups.isEmpty()) {
            Text(
                text = "暂无已缓存的共同群聊记录",
                fontSize = 12.sp,
                color = liuli.onGlassSecondary,
            )
        } else {
            val sharedGroupsListState = rememberLazyListState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                LazyColumn(
                    state = sharedGroupsListState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(
                        items = sharedGroups,
                        key = { it.first },
                        contentType = { "shared_group" },
                    ) { (grpId, grpName) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RightPanelRowShape)
                                .clickable { store.openRoom(grpId) }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ChatAvatar(id = grpId, name = grpName, isGroup = true, size = 26.dp)
                            Text(
                                text = grpName,
                                fontSize = 12.sp,
                                color = liuli.onGlass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                DesktopVerticalScrollbarOverlay(listState = sharedGroupsListState)
            }
        }
    }
}

internal data class PanelActionSpec(
    val label: String,
    val onClick: () -> Unit,
)

internal data class PartitionedPanelActions(
    val primary: List<PanelActionSpec>,
    val secondary: List<PanelActionSpec>,
)

internal fun buildRightPanelActions(
    isGroup: Boolean,
    isPinned: Boolean,
    notifyLabel: String,
    onOpenGroupManagement: () -> Unit = {},
    onOpenGroupAnnouncements: () -> Unit = {},
    onOpenGroupFiles: () -> Unit = {},
    onOpenGroupEssence: () -> Unit = {},
    onOpenGroupAlbum: () -> Unit = {},
    onOpenGroupHonor: () -> Unit = {},
    onOpenGroupActiveData: () -> Unit = {},
    onSendGroupSign: () -> Unit = {},
    onOpenGroupHomework: () -> Unit = {},
    onOpenGroupLuckyWord: () -> Unit = {},
    onOpenMediaGallery: () -> Unit = {},
    isFetchingCloudHistory: Boolean = false,
    isStoppingCloudHistory: Boolean = false,
    onFetchCloudHistory: () -> Unit = {},
    onStopCloudHistory: () -> Unit = {},
    onTogglePin: () -> Unit = {},
    onToggleNotify: () -> Unit = {},
): PartitionedPanelActions {
    val fetchHistoryLabel = when {
        isStoppingCloudHistory -> "停止中…"
        isFetchingCloudHistory -> "取消拉取"
        else -> "拉取历史"
    }
    val fetchHistoryAction: () -> Unit = if (isFetchingCloudHistory) {
        { if (!isStoppingCloudHistory) onStopCloudHistory() }
    } else {
        onFetchCloudHistory
    }
    val pinLabel = if (isPinned) "取消置顶" else "置顶"
    val primary = if (isGroup) {
        listOf(
            PanelActionSpec("群管理", onOpenGroupManagement),
            PanelActionSpec("群公告", onOpenGroupAnnouncements),
            PanelActionSpec("群文件", onOpenGroupFiles),
        )
    } else {
        listOf(
            PanelActionSpec("图片墙", onOpenMediaGallery),
            PanelActionSpec(fetchHistoryLabel, fetchHistoryAction),
            PanelActionSpec(pinLabel, onTogglePin),
            PanelActionSpec(notifyLabel, onToggleNotify),
        )
    }
    val secondary = if (isGroup) {
        listOf(
            PanelActionSpec("群精华", onOpenGroupEssence),
            PanelActionSpec("群相册", onOpenGroupAlbum),
            PanelActionSpec("群荣誉", onOpenGroupHonor),
            PanelActionSpec("活跃数据", onOpenGroupActiveData),
            PanelActionSpec("群打卡", onSendGroupSign),
            PanelActionSpec("群作业", onOpenGroupHomework),
            PanelActionSpec("幸运字符", onOpenGroupLuckyWord),
            PanelActionSpec("图片墙", onOpenMediaGallery),
            PanelActionSpec(fetchHistoryLabel, fetchHistoryAction),
            PanelActionSpec(pinLabel, onTogglePin),
            PanelActionSpec(notifyLabel, onToggleNotify),
        )
    } else {
        emptyList()
    }
    return PartitionedPanelActions(primary = primary, secondary = secondary)
}

internal data class StretchedActionItem(
    val index: Int,
    val widthPx: Int,
)

internal fun computePromotedPrimaryCount(
    primaryWidths: List<Int>,
    secondaryWidths: List<Int>,
    maxWidthPx: Int,
    spacingPx: Int,
): Int {
    if (maxWidthPx <= 0 || secondaryWidths.isEmpty()) return 0
    var currentWidth = if (primaryWidths.isEmpty()) {
        0
    } else {
        primaryWidths.sum() + spacingPx * (primaryWidths.size - 1)
    }
    if (primaryWidths.isNotEmpty() && currentWidth > maxWidthPx) return 0

    var promoted = 0
    for (w in secondaryWidths) {
        val nextWidth = if (currentWidth == 0 && primaryWidths.isEmpty() && promoted == 0) {
            w
        } else {
            currentWidth + spacingPx + w
        }
        if (nextWidth <= maxWidthPx) {
            currentWidth = nextWidth
            promoted += 1
        } else {
            break
        }
    }
    return promoted
}

internal fun layoutStretchedActionRows(
    naturalWidths: List<Int>,
    maxWidthPx: Int,
    spacingPx: Int,
): List<List<StretchedActionItem>> {
    if (naturalWidths.isEmpty()) return emptyList()
    if (maxWidthPx <= 0) {
        return listOf(naturalWidths.mapIndexed { idx, w -> StretchedActionItem(idx, w) })
    }

    val rawRows = mutableListOf<MutableList<Int>>()
    var currentRow = mutableListOf<Int>()
    var currentWidth = 0
    for (idx in naturalWidths.indices) {
        val w = naturalWidths[idx]
        if (currentRow.isEmpty()) {
            currentRow.add(idx)
            currentWidth = w
        } else if (currentWidth + spacingPx + w <= maxWidthPx) {
            currentRow.add(idx)
            currentWidth += spacingPx + w
        } else {
            rawRows.add(currentRow)
            currentRow = mutableListOf(idx)
            currentWidth = w
        }
    }
    if (currentRow.isNotEmpty()) {
        rawRows.add(currentRow)
    }

    return rawRows.map { rowIndices ->
        val count = rowIndices.size
        val availableForItems = (maxWidthPx - spacingPx * (count - 1)).coerceAtLeast(1)
        val naturalSum = rowIndices.sumOf { naturalWidths[it] }
        if (naturalSum <= availableForItems) {
            val extra = availableForItems - naturalSum
            val baseExtra = extra / count
            val remainder = extra % count
            rowIndices.mapIndexed { pos, actionIdx ->
                val targetWidth = naturalWidths[actionIdx] + baseExtra + if (pos < remainder) 1 else 0
                StretchedActionItem(index = actionIdx, widthPx = targetWidth)
            }
        } else {
            rowIndices.map { actionIdx ->
                StretchedActionItem(
                    index = actionIdx,
                    widthPx = naturalWidths[actionIdx].coerceAtMost(availableForItems),
                )
            }
        }
    }
}

@Composable
private fun RightSidePanelActionSection(
    actionGroups: PartitionedPanelActions,
    moreActionsExpanded: Boolean,
    onToggleMoreActions: () -> Unit,
) {
    val allItems = actionGroups.primary + actionGroups.secondary

    SubcomposeLayout(modifier = Modifier.fillMaxWidth()) { constraints ->
        val maxWidthPx = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
        val spacingPx = 6.dp.roundToPx()

        val naturalWidths = subcompose("measure") {
            allItems.forEach { action ->
                PanelActionChip(label = action.label, onClick = {})
            }
        }.map { measurable ->
            measurable.measure(Constraints(minWidth = 0, maxWidth = Constraints.Infinity)).width
        }

        val basePrimaryCount = actionGroups.primary.size
        val basePrimaryWidths = naturalWidths.take(basePrimaryCount)
        val baseSecondaryWidths = naturalWidths.drop(basePrimaryCount)
        val promotedCount = computePromotedPrimaryCount(
            primaryWidths = basePrimaryWidths,
            secondaryWidths = baseSecondaryWidths,
            maxWidthPx = maxWidthPx,
            spacingPx = spacingPx,
        )

        val visiblePrimaryCount = basePrimaryCount + promotedCount
        val visiblePrimary = allItems.take(visiblePrimaryCount)
        val visiblePrimaryWidths = naturalWidths.take(visiblePrimaryCount)
        val remainingSecondary = allItems.drop(visiblePrimaryCount)
        val remainingSecondaryWidths = naturalWidths.drop(visiblePrimaryCount)

        val contentPlaceables = subcompose("content") {
            Column(modifier = Modifier.fillMaxWidth()) {
                StretchedActionRows(
                    actions = visiblePrimary,
                    naturalWidthsPx = visiblePrimaryWidths,
                    maxWidthPx = maxWidthPx,
                    spacingPx = spacingPx,
                )

                if (remainingSecondary.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    MoreActionsToggleRow(
                        expanded = moreActionsExpanded,
                        secondaryCount = remainingSecondary.size,
                        onToggle = onToggleMoreActions,
                    )
                    AnimatedVisibility(
                        visible = moreActionsExpanded,
                        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            StretchedActionRows(
                                actions = remainingSecondary,
                                naturalWidthsPx = remainingSecondaryWidths,
                                maxWidthPx = maxWidthPx,
                                spacingPx = spacingPx,
                            )
                        }
                    }
                }
            }
        }.map { it.measure(constraints) }

        val layoutWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            contentPlaceables.maxOfOrNull { it.width } ?: 0
        }
        val layoutHeight = contentPlaceables.maxOfOrNull { it.height } ?: 0
        layout(layoutWidth, layoutHeight) {
            contentPlaceables.forEach { it.placeRelative(0, 0) }
        }
    }
}

@Composable
private fun StretchedActionRows(
    actions: List<PanelActionSpec>,
    naturalWidthsPx: List<Int>,
    maxWidthPx: Int,
    spacingPx: Int,
) {
    val rows = remember(naturalWidthsPx, maxWidthPx, spacingPx) {
        layoutStretchedActionRows(
            naturalWidths = naturalWidthsPx,
            maxWidthPx = maxWidthPx,
            spacingPx = spacingPx,
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rowItems.forEach { item ->
                    val action = actions[item.index]
                    PanelActionChip(
                        label = action.label,
                        onClick = action.onClick,
                        modifier = if (maxWidthPx > 0) {
                            Modifier.weight(item.widthPx.coerceAtLeast(1).toFloat())
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun MoreActionsToggleRow(
    expanded: Boolean,
    secondaryCount: Int,
    onToggle: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var hovered by remember { mutableStateOf(false) }
    val chevronRotationState = animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        label = "moreActionsChevron",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RightPanelRowShape)
            .background(if (hovered) liuli.hoverOverlay else Color.Transparent)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "更多功能 ($secondaryCount)",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = liuli.onGlassSecondary,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (expanded) "收起" else "展开",
                fontSize = 11.sp,
                color = if (hovered || expanded) liuli.brand else liuli.onGlassSecondary,
            )
            Icon(
                imageVector = MiuixIcons.ChevronForward,
                contentDescription = if (expanded) "收起更多功能" else "展开更多功能",
                tint = if (hovered || expanded) liuli.brand else liuli.onGlassSecondary,
                modifier = Modifier
                    .size(12.dp)
                    .graphicsLayer { rotationZ = chevronRotationState.value },
            )
        }
    }
}

@Composable
private fun PanelActionChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = modifier
            .clip(RightPanelRowShape)
            .background(liuli.hoverOverlay)
            .border(1.dp, liuli.hairline, RightPanelRowShape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = liuli.onGlass,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
