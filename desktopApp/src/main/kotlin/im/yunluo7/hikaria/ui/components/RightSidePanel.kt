// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SenderBadgeKind
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.model.resolveSenderBadge
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.dialogs.DesktopModalDialog
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.RemoveContact
import top.yukonga.miuix.kmp.icon.extended.Reply
import top.yukonga.miuix.kmp.icon.extended.Tune
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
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
    onOpenSessionSearch: () -> Unit,
    onOpenMediaGallery: (Long) -> Unit,
    onOpenUserProfile: (UserProfileTarget) -> Unit,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit = { _, _ -> },
    onMentionMember: (GroupMember) -> Unit,
    isUndecorated: Boolean = false,
    onToggleWindowMaximize: () -> Unit = {},
    onRestoreBeforeDrag: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val rawUin = abs(room.roomId)

    var memberQuery by remember(room.roomId) { mutableStateOf("") }
    var showRemarkDialog by remember(room.roomId) { mutableStateOf(false) }
    var remarkInput by remember(room.roomId) { mutableStateOf(room.roomName) }

    LaunchedEffect(room.roomId, room.isGroup, store.isBridgeConnected) {
        if (room.isGroup) {
            store.loadGroupMembersIfNeeded(room.roomId)
        }
    }

    val members = if (room.isGroup) {
        store.groupMembersByRoom[room.roomId].orEmpty()
    } else {
        emptyList()
    }
    val sortedFilteredMembers = remember(members, memberQuery) {
        val q = memberQuery.trim().lowercase()
        members
            .filter { m ->
                q.isEmpty() ||
                    m.displayName.lowercase().contains(q) ||
                    m.nickname.lowercase().contains(q) ||
                    m.userId.toString().contains(q)
            }
            .sortedWith(
                compareBy<GroupMember>(
                    {
                        when (it.role.lowercase()) {
                            "owner" -> 0
                            "admin" -> 1
                            else -> 2
                        }
                    },
                    { -it.lastSentTime },
                    { it.displayName.lowercase() },
                ),
            )
    }

    val selfUin = store.selfAccount?.uin ?: 0L
    val selfRole = remember(members, selfUin) {
        members.firstOrNull { it.userId == selfUin }?.role?.lowercase().orEmpty()
    }
    val canModerate = selfRole == "owner" || selfRole == "admin"

    val sharedGroups = remember(room.roomId, room.isGroup, store.rooms, store.groupMembersByRoom) {
        if (room.isGroup) emptyList()
        else store.rooms.filter { r ->
            r.isGroup && store.groupMembersByRoom[r.roomId]?.any { it.userId == room.roomId } == true
        }
    }

    GlassPanel(
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(14.dp),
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
                        .clip(RoundedCornerShape(12.dp))
                        .background(liuli.surfaceCard)
                        .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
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
                var summaryNameHovered by remember { mutableStateOf(false) }
                HikariaWindowDragArea(
                    enabled = isUndecorated,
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
                    onRestoreBeforeDrag = onRestoreBeforeDrag,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (summaryNameHovered) liuli.onGlass.copy(alpha = 0.08f) else Color.Transparent)
                        .onPointerEvent(PointerEventType.Enter) { summaryNameHovered = true }
                        .onPointerEvent(PointerEventType.Exit) { summaryNameHovered = false }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = room.roomName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = liuli.onGlass,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (room.isGroup) "群号 $rawUin · 点击复制" else "QQ $rawUin · 点击复制",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            DesktopPlatform.copyTextToClipboard(rawUin.toString())
                            store.emitLocalToast("已复制号码：$rawUin")
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 快捷操作芯片
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (room.isGroup) {
                    PanelActionChip("群管理") { onOpenGroupManagement(room.roomId) }
                    PanelActionChip("群公告") { onOpenGroupAnnouncements(room.roomId) }
                    PanelActionChip("群精华") { onOpenGroupEssence(room.roomId) }
                    PanelActionChip("群相册") { onOpenGroupAlbum(room.roomId) }
                    PanelActionChip("群荣誉") { onOpenGroupHonor(room.roomId) }
                    PanelActionChip("活跃数据") { onOpenGroupActiveData(room.roomId) }
                    PanelActionChip("群文件") { onOpenGroupFiles(room.roomId) }
                    PanelActionChip("群打卡") { store.sendGroupSign(room.roomId) }
                    PanelActionChip("群作业") {
                        DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.groupHomework(rawUin).url)
                        store.emitLocalToast("已在浏览器中打开群作业")
                    }
                    PanelActionChip("幸运字符") {
                        DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.groupLuckyWord(rawUin).url)
                        store.emitLocalToast("已在浏览器中打开群幸运字符")
                    }
                } else {
                    PanelActionChip("个人资料") {
                        onOpenUserProfile(UserProfileTarget(userId = room.roomId, nameHint = room.roomName))
                    }
                    PanelActionChip("TA 的空间") {
                        DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.qzoneUser(rawUin).url)
                        store.emitLocalToast("已在浏览器中打开 QQ 空间")
                    }
                    PanelActionChip("拍一拍") { store.sendPoke(room.roomId, room.roomId) }
                }
                PanelActionChip("搜消息") { onOpenSessionSearch() }
                PanelActionChip("图片墙") { onOpenMediaGallery(room.roomId) }
                PanelActionChip(if (room.isPinned) "取消置顶" else "置顶") {
                    store.togglePinRoom(room.roomId)
                }
                if (store.effectiveNotificationMode == NotificationMode.QQ_NATIVE) {
                    PanelActionChip(
                        label = room.effectiveNotifyMode.shortLabel,
                    ) {
                        val next = if (room.effectiveNotifyMode == RoomNotifyMode.NOTIFY) {
                            RoomNotifyMode.RECEIVE_NO_NOTIFY
                        } else {
                            RoomNotifyMode.NOTIFY
                        }
                        store.setRoomNotifyMode(room.roomId, next)
                    }
                } else {
                    val threshold = store.prefsState.notifyPriority.coerceIn(1, 5)
                    val muted = room.priority < threshold
                    PanelActionChip(
                        label = "优先级 ${room.priority}",
                    ) {
                        val nextPriority = if (muted) maxOf(3, threshold) else 1
                        store.setRoomPriority(room.roomId, nextPriority)
                    }
                }
                PanelActionChip("改备注") {
                    remarkInput = room.roomName
                    showRemarkDialog = true
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(liuli.hairline),
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (room.isGroup) {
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
                        text = "刷新",
                        fontSize = 11.sp,
                        color = liuli.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { store.loadGroupMembersIfNeeded(room.roomId, force = true) }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                DesktopSearchField(
                    query = memberQuery,
                    onQueryChange = { memberQuery = it },
                    placeholder = "搜索成员 / QQ",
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
                    items(sortedFilteredMembers, key = { it.userId }) { member ->
                        val badge = resolveSenderBadge(
                            member.role,
                            member.title,
                            hideCustomTitle = store.prefsState.removeGroupEmotes,
                        )
                        val isSelfMember = member.userId == selfUin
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
                            add(LiuliContextMenuItem("@${member.displayName}", icon = MiuixIcons.Reply) { onMentionMember(member) })
                            if (!isSelfMember) {
                                add(
                                    LiuliContextMenuItem("发起私聊", icon = MiuixIcons.Messages) {
                                        store.openPrivateChat(member.userId, member.displayName)
                                    },
                                )
                                add(LiuliContextMenuItem("拍一拍", icon = MiuixIcons.Favorites) { store.sendPoke(room.roomId, member.userId) })
                            }
                            val targetRole = GroupRoleRank.from(member.role)
                            val selfRank = GroupRoleRank.from(selfRole)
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
                                        onManageGroupMember(room.roomId, member)
                                    },
                                )
                            }
                            if (GroupManagementPolicy.canMuteMember(selfRank, selfUin, member.userId, targetRole)) {
                                addAll(
                                    buildGroupMuteMenuItems(
                                        isMuted = member.isMuted(),
                                        dividerBefore = !canManageThisMember,
                                        onMuteDuration = { sec -> store.banGroupMember(room.roomId, member.userId, sec) },
                                        onCustomMute = { onCustomMuteMember(room.roomId, member) },
                                        onUnmute = { store.banGroupMember(room.roomId, member.userId, 0) },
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
                                        onManageGroupMember(room.roomId, member)
                                    },
                                )
                            }
                        }
                        ContextMenuArea(items = { menuItems }) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .combinedClickable(
                                        onClick = {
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
                                Text(
                                    text = member.displayName,
                                    fontSize = 12.sp,
                                    color = liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (badge != null) {
                                    val badgeColor = when (badge.kind) {
                                        SenderBadgeKind.OWNER -> Color(0x33F59E0B)
                                        SenderBadgeKind.ADMIN -> Color(0x3310B981)
                                        SenderBadgeKind.TITLE -> Color(0x338B5CF6)
                                        SenderBadgeKind.ANONYMOUS -> liuli.onGlassSecondary.copy(alpha = 0.22f)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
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
                    }
                    DesktopVerticalScrollbarOverlay(listState = membersListState)
                }
            } else {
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
                        items(sharedGroups, key = { it.roomId }) { grp ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { store.openRoom(grp.roomId) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ChatAvatar(id = grp.roomId, name = grp.roomName, isGroup = true, size = 26.dp)
                                Text(
                                    text = grp.roomName,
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
    }

    if (showRemarkDialog) {
        DesktopModalDialog(
            title = "修改会话备注",
            subtitle = "将同步至会话列表与本地缓存",
            onDismiss = { showRemarkDialog = false },
            width = 380.dp,
            footer = {
                TextButton(text = "取消", onClick = { showRemarkDialog = false })
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        store.setRoomRemark(room.roomId, remarkInput)
                        showRemarkDialog = false
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = remarkInput,
                onValueChange = { remarkInput = it },
                placeholder = "备注名称",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PanelActionChip(
    label: String,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(liuli.hoverOverlay)
            .border(1.dp, liuli.hairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = liuli.onGlass,
            maxLines = 1,
        )
    }
}
