// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.GroupAnnouncement
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SenderBadge
import im.yunluo7.hikaria.model.SenderBadgeKind
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

@Composable
fun GroupProfileDialog(
    roomId: Long,
    nameHint: String = "",
    store: AppStore,
    isAlreadyInGroupChat: Boolean = false,
    onDismiss: () -> Unit,
    onOpenGroupChat: (Long) -> Unit,
    onOpenUserProfile: ((UserProfileTarget) -> Unit)? = null,
    onOpenSearch: (() -> Unit)? = null,
    onOpenGroupMembers: (() -> Unit)? = null,
    onOpenGroupManagement: (() -> Unit)? = null,
    onOpenGroupAnnouncements: (() -> Unit)? = null,
    onOpenGroupEssence: (() -> Unit)? = null,
    onOpenGroupAlbum: (() -> Unit)? = null,
    onOpenGroupHonor: (() -> Unit)? = null,
    onOpenGroupActiveData: (() -> Unit)? = null,
    onOpenGroupFiles: (() -> Unit)? = null,
    onOpenRoomSettings: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val chatColors = LocalChatColors.current
    val scope = rememberCoroutineScope()
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val normalizedRoomId = remember(roomId) { if (roomId > 0L) -roomId else roomId }

    var profile by remember(normalizedRoomId, nameHint) {
        mutableStateOf(store.buildInitialGroupProfile(normalizedRoomId, nameHint))
    }
    var latestAnnouncement by remember(normalizedRoomId) { mutableStateOf<GroupAnnouncement?>(null) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showAvatarPreview by remember { mutableStateOf(false) }
    var showRemarkDialog by remember { mutableStateOf(false) }
    var remarkInput by remember { mutableStateOf("") }
    var showSelfCardDialog by remember { mutableStateOf(false) }
    var selfCardInput by remember { mutableStateOf("") }
    var isSubmittingSelfCard by remember { mutableStateOf(false) }
    var showGroupNameDialog by remember { mutableStateOf(false) }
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

    val effectiveNotificationMode = store.effectiveNotificationMode
    val notifyPriority = store.prefsState.notifyPriority.coerceIn(1, 5)
    val isGroupMuted = activeRoom?.isMutedIn(effectiveNotificationMode, notifyPriority) == true

    fun toggleGroupMute() {
        if (effectiveNotificationMode == NotificationMode.QQ_NATIVE) {
            val nextMode = if (isGroupMuted) RoomNotifyMode.NOTIFY else RoomNotifyMode.RECEIVE_NO_NOTIFY
            store.setRoomNotifyMode(profile.roomId, nextMode)
        } else {
            val nextPriority = if (isGroupMuted) maxOf(4, notifyPriority) else 1
            store.setRoomPriority(profile.roomId, nextPriority)
        }
        Toast.makeText(
            context,
            if (isGroupMuted) "已开启群消息提醒" else "已静音该群聊",
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun copyWithToast(label: String, value: String) {
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "已复制$label：$value", Toast.LENGTH_SHORT).show()
    }

    val headerGradient = remember(profile.roomId, chatColors.isDark) {
        val presetIdx = abs((profile.roomId % PaletteSeeds.presets.size).toInt())
        val seed = PaletteSeeds.presets[presetIdx]
        val lightScheme = MaterialSchemes.tonalSpot(seed, dark = false)
        val darkScheme = MaterialSchemes.tonalSpot(seed, dark = true)
        val baseAccent = Color(lightScheme.primary)
        if (chatColors.isDark) {
            val top = lerp(Color(darkScheme.primaryContainer), Color(0xFF0E1D33), 0.35f)
            val bottom = lerp(baseAccent, Color(0xFF0A1424), 0.45f)
            listOf(top, bottom)
        } else {
            val top = lerp(baseAccent, Color(0xFF64B5F6), 0.28f)
            val bottom = lerp(baseAccent, Color(0xFF1565C0), 0.25f)
            listOf(top, bottom)
        }
    }

    val tileActions = buildList {
        if (!isAlreadyInGroupChat) {
            add(
                ProfileTileAction(
                    label = "消息",
                    icon = ProfileMessageIcon,
                    onClick = { onOpenGroupChat(profile.roomId) },
                ),
            )
        } else if (onOpenSearch != null) {
            add(
                ProfileTileAction(
                    label = "搜索",
                    icon = MiuixIcons.Search,
                    onClick = onOpenSearch,
                ),
            )
        } else {
            add(
                ProfileTileAction(
                    label = "打卡",
                    icon = ProfilePokeIcon,
                    onClick = { store.sendGroupSign(profile.roomId) },
                ),
            )
        }
        if (activeRoom != null) {
            add(
                ProfileTileAction(
                    label = if (isGroupMuted) "取消静音" else "静音",
                    icon = if (isGroupMuted) ProfileBellIcon else ProfileBellOffIcon,
                    onClick = { toggleGroupMute() },
                ),
            )
        } else {
            add(
                ProfileTileAction(
                    label = "复制群号",
                    icon = MiuixIcons.Copy,
                    onClick = { copyWithToast("群号", profile.groupId.toString()) },
                ),
            )
        }
        if (onOpenGroupAnnouncements != null) {
            add(
                ProfileTileAction(
                    label = "公告",
                    icon = MiuixIcons.Info,
                    onClick = onOpenGroupAnnouncements,
                ),
            )
        } else {
            add(
                ProfileTileAction(
                    label = "打卡",
                    icon = ProfilePokeIcon,
                    onClick = { store.sendGroupSign(profile.roomId) },
                ),
            )
        }
        if (onOpenGroupManagement != null) {
            add(
                ProfileTileAction(
                    label = "管理",
                    icon = MiuixIcons.Settings,
                    onClick = onOpenGroupManagement,
                ),
            )
        } else {
            add(
                ProfileTileAction(
                    label = "备注",
                    icon = ProfileEditIcon,
                    onClick = {
                        remarkInput = profile.remark.ifBlank { displayTitle }
                        showRemarkDialog = true
                    },
                ),
            )
        }
    }.take(4)

    val dialogWidthDp = resolveProfileDialogWidthDp(configuration.screenWidthDp).dp
    val maxHeightDp = (configuration.screenHeightDp * 0.86f).coerceAtLeast(360f).dp

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .width(dialogWidthDp)
                .heightIn(max = maxHeightDp)
                .clip(RoundedCornerShape(24.dp))
                .background(MiuixTheme.colorScheme.background),
        ) {
            val profileScrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScrollbar(profileScrollState, compact = true)
                    .verticalScroll(profileScrollState),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(headerGradient))
                        .drawBehind {
                            val patternColor = Color.White.copy(alpha = 0.08f)
                            val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                            val positions = listOf(
                                Offset(size.width * 0.12f, size.height * 0.24f) to 10.dp.toPx(),
                                Offset(size.width * 0.86f, size.height * 0.20f) to 12.dp.toPx(),
                                Offset(size.width * 0.22f, size.height * 0.60f) to 8.dp.toPx(),
                                Offset(size.width * 0.78f, size.height * 0.56f) to 9.dp.toPx(),
                                Offset(size.width * 0.08f, size.height * 0.82f) to 11.dp.toPx(),
                                Offset(size.width * 0.92f, size.height * 0.84f) to 10.dp.toPx(),
                            )
                            positions.forEachIndexed { idx, (center, r) ->
                                if (idx % 2 == 0) {
                                    drawCircle(
                                        color = patternColor,
                                        radius = r,
                                        center = center,
                                        style = stroke,
                                    )
                                } else {
                                    val sparkle = Path().apply {
                                        moveTo(center.x, center.y - r)
                                        lineTo(center.x + r * 0.35f, center.y - r * 0.35f)
                                        lineTo(center.x + r, center.y)
                                        lineTo(center.x + r * 0.35f, center.y + r * 0.35f)
                                        lineTo(center.x, center.y + r)
                                        lineTo(center.x - r * 0.35f, center.y + r * 0.35f)
                                        lineTo(center.x - r, center.y)
                                        lineTo(center.x - r * 0.35f, center.y - r * 0.35f)
                                        close()
                                    }
                                    drawPath(path = sparkle, color = patternColor)
                                }
                            }
                        },
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HeaderIconCircleButton(
                                icon = MiuixIcons.Back,
                                contentDescription = "返回",
                                onClick = onDismiss,
                            )
                            HeaderIconCircleButton(
                                icon = ProfileMoreVertIcon,
                                contentDescription = "更多操作",
                                onClick = { showMoreMenu = true },
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .border(2.dp, Color.White.copy(alpha = 0.38f), CircleShape)
                                .clickable { showAvatarPreview = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            ChatAvatar(
                                id = profile.roomId,
                                name = displayTitle,
                                isGroup = true,
                                size = 88.dp,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val roleBadge = remember(selfRole) {
                            when (selfRole) {
                                GroupRoleRank.OWNER -> SenderBadge("群主", SenderBadgeKind.OWNER)
                                GroupRoleRank.ADMIN -> SenderBadge("管理员", SenderBadgeKind.ADMIN)
                                GroupRoleRank.MEMBER -> null
                            }
                        }

                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        ) {
                            Text(
                                text = displayTitle,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (roleBadge != null) {
                                SenderBadgePill(badge = roleBadge, onDarkSurface = true)
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        val statusText = remember(effectiveMemberCount, profile.maxMemberCount, wholeMuted) {
                            val base = when {
                                effectiveMemberCount > 0 && profile.maxMemberCount > 0 ->
                                    "$effectiveMemberCount / ${profile.maxMemberCount} 位成员"
                                effectiveMemberCount > 0 -> "$effectiveMemberCount 位成员"
                                else -> "QQ 群聊"
                            }
                            if (wholeMuted) "$base · 全员禁言中" else base
                        }

                        Text(
                            text = statusText,
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.86f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(modifier = Modifier.height(3.dp))

                        Text(
                            text = "群号: ${profile.groupId}",
                            fontSize = 12.5.sp,
                            color = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { copyWithToast("群号", profile.groupId.toString()) }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            tileActions.forEach { action ->
                                ProfileHeaderActionTile(
                                    label = action.label,
                                    icon = action.icon,
                                    onClick = action.onClick,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ProfileSectionCard {
                        ProfileInfoRow(
                            value = profile.groupId.toString(),
                            label = "群号",
                            trailingIcon = MiuixIcons.Copy,
                            onClick = { copyWithToast("群号", profile.groupId.toString()) },
                        )
                        if (profile.groupName.isNotBlank()) {
                            GroupDivider()
                            ProfileInfoRow(
                                value = profile.groupName,
                                label = "群名称",
                                onClick = { copyWithToast("群名称", profile.groupName) },
                            )
                        }
                        if (profile.remark.isNotBlank()) {
                            GroupDivider()
                            ProfileInfoRow(
                                value = profile.remark,
                                label = "群备注",
                                onClick = { copyWithToast("群备注", profile.remark) },
                            )
                        }
                        GroupDivider()
                        val memberSummary = buildString {
                            if (effectiveMemberCount > 0) {
                                append(
                                    if (profile.maxMemberCount > 0) {
                                        "$effectiveMemberCount / ${profile.maxMemberCount} 位成员"
                                    } else {
                                        "$effectiveMemberCount 位成员"
                                    },
                                )
                            } else {
                                append("加载中…")
                            }
                            if (adminCount > 0) {
                                append(" · 管理员 $adminCount 人")
                            }
                        }
                        ProfileInfoRow(
                            value = memberSummary,
                            label = "成员人数",
                            onClick = onOpenGroupMembers,
                        )
                        if (effectiveOwnerId > 0L) {
                            val ownerName = ownerMember?.displayName?.ifBlank { effectiveOwnerId.toString() }
                                ?: effectiveOwnerId.toString()
                            GroupDivider()
                            ProfileInfoRow(
                                value = "$ownerName ($effectiveOwnerId)",
                                label = "群主",
                                valueColor = if (onOpenUserProfile != null) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                onClick = onOpenUserProfile?.let { openProfile ->
                                    {
                                        openProfile(
                                            UserProfileTarget(
                                                userId = effectiveOwnerId,
                                                nameHint = ownerName,
                                                sourceGroupId = profile.roomId,
                                                roleHint = "owner",
                                            ),
                                        )
                                    }
                                },
                            )
                        }
                        if (selfUin > 0L) {
                            GroupDivider()
                            ProfileInfoRow(
                                value = selfMember?.card?.ifBlank { "未设置" } ?: "未设置",
                                label = "我的群名片",
                                onClick = {
                                    selfCardInput = selfMember?.card.orEmpty()
                                    showSelfCardDialog = true
                                },
                            )
                        }
                        if (profile.grade > 0) {
                            GroupDivider()
                            ProfileInfoRow(
                                value = "Lv.${profile.grade}",
                                label = "群等级",
                                onClick = null,
                            )
                        }
                        if (profile.createTime > 0L) {
                            GroupDivider()
                            ProfileInfoRow(
                                value = formatProfileDate(profile.createTime),
                                label = "创建时间",
                                onClick = null,
                            )
                        }
                        if (wholeMuted || selfMuted) {
                            GroupDivider()
                            val muteSummary = buildList {
                                if (wholeMuted) add("全员禁言中")
                                if (selfMuted) add("我被禁言至 ${formatProfileDateTime(profile.shutupTimeMe)}")
                            }.joinToString(" · ")
                            ProfileInfoRow(
                                value = muteSummary,
                                label = "禁言状态",
                                valueColor = chatColors.mentionAccent,
                                onClick = null,
                            )
                        }
                        latestAnnouncement?.let { ann ->
                            val previewText = ann.text.replace('\n', ' ').trim().ifBlank { "查看群公告" }
                            GroupDivider()
                            ProfileInfoRow(
                                value = previewText,
                                label = "最新群公告",
                                singleLineValue = false,
                                onClick = onOpenGroupAnnouncements,
                            )
                        }
                        if (profile.isLoading) {
                            GroupDivider()
                            Text(
                                text = "正在获取最新群资料…",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }

                    ProfileSectionCard {
                        var hasRows = false
                        if (!isAlreadyInGroupChat) {
                            hasRows = true
                            BasicComponent(
                                title = "进入群聊",
                                summary = "打开「$displayTitle」的群聊会话",
                                startAction = {
                                    Icon(
                                        imageVector = ProfileMessageIcon,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = { onOpenGroupChat(profile.roomId) },
                            )
                        }
                        if (onOpenGroupMembers != null) {
                            if (hasRows) GroupDivider()
                            hasRows = true
                            BasicComponent(
                                title = "群成员",
                                summary = if (effectiveMemberCount > 0) "共 $effectiveMemberCount 位群成员" else "查看群成员列表",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Messages,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onOpenGroupMembers,
                            )
                        }
                        if (hasRows) GroupDivider()
                        hasRows = true
                        BasicComponent(
                            title = "邀请好友进群",
                            summary = "从好友列表中选择并邀请加入本群",
                            startAction = {
                                Icon(
                                    imageVector = ProfilePokeIcon,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            onClick = { showInviteFriendsDialog = true },
                        )
                        if (onOpenGroupAnnouncements != null) {
                            if (hasRows) GroupDivider()
                            hasRows = true
                            BasicComponent(
                                title = "群公告",
                                summary = "查看与编辑本群公告",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Info,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onOpenGroupAnnouncements,
                            )
                        }
                        if (onOpenGroupFiles != null) {
                            if (hasRows) GroupDivider()
                            hasRows = true
                            BasicComponent(
                                title = "群文件",
                                summary = "浏览、下载与上传群文件",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Info,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onOpenGroupFiles,
                            )
                        }
                        if (onOpenGroupEssence != null) {
                            if (hasRows) GroupDivider()
                            hasRows = true
                            BasicComponent(
                                title = "群精华消息",
                                summary = "查看与管理本群精华消息",
                                startAction = {
                                    Icon(
                                        imageVector = ProfilePokeIcon,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onOpenGroupEssence,
                            )
                        }
                        if (onOpenGroupAlbum != null) {
                            if (hasRows) GroupDivider()
                            hasRows = true
                            BasicComponent(
                                title = "群相册",
                                summary = "浏览与管理群相册照片",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Image,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onOpenGroupAlbum,
                            )
                        }
                        if (onOpenGroupHonor != null) {
                            if (hasRows) GroupDivider()
                            hasRows = true
                            BasicComponent(
                                title = "群荣誉",
                                summary = "龙王、群聊之火、炽焰、春笋与快乐源泉",
                                startAction = {
                                    Icon(
                                        imageVector = ProfilePokeIcon,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onOpenGroupHonor,
                            )
                        }
                        if (onOpenGroupActiveData != null) {
                            if (hasRows) GroupDivider()
                            hasRows = true
                            BasicComponent(
                                title = "活跃数据",
                                summary = "查看群活跃统计与发言排行",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Messages,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onOpenGroupActiveData,
                            )
                        }
                        if (hasRows) GroupDivider()
                        hasRows = true
                        BasicComponent(
                            title = "群打卡",
                            summary = "立即在本群完成每日打卡",
                            startAction = {
                                Icon(
                                    imageVector = ProfilePokeIcon,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            onClick = { store.sendGroupSign(profile.roomId) },
                        )
                        if (onOpenGroupManagement != null) {
                            GroupDivider()
                            BasicComponent(
                                title = "群管理",
                                summary = "群名称、全员禁言与成员权限管理",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Settings,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onOpenGroupManagement,
                            )
                        }
                        if (onOpenRoomSettings != null) {
                            GroupDivider()
                            BasicComponent(
                                title = "会话详情设置",
                                summary = "置顶、提醒模式、聊天背景与图片墙",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Info,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onOpenRoomSettings,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMoreMenu) {
        CenteredDialog(
            show = true,
            title = displayTitle,
            summary = "群号 ${profile.groupId}",
            onDismissRequest = { showMoreMenu = false },
        ) {
            BasicComponent(
                title = "复制群号",
                onClick = {
                    showMoreMenu = false
                    copyWithToast("群号", profile.groupId.toString())
                },
            )
            GroupDivider()
            BasicComponent(
                title = "修改群备注",
                onClick = {
                    showMoreMenu = false
                    remarkInput = profile.remark.ifBlank { displayTitle }
                    showRemarkDialog = true
                },
            )
            if (selfUin > 0L) {
                GroupDivider()
                BasicComponent(
                    title = "修改我的群名片",
                    onClick = {
                        showMoreMenu = false
                        selfCardInput = selfMember?.card.orEmpty()
                        showSelfCardDialog = true
                    },
                )
            }
            if (canManageGroup) {
                GroupDivider()
                BasicComponent(
                    title = "修改群名称",
                    onClick = {
                        showMoreMenu = false
                        groupNameInput = profile.groupName.ifBlank { displayTitle }
                        showGroupNameDialog = true
                    },
                )
            }
            if (activeRoom != null) {
                GroupDivider()
                BasicComponent(
                    title = if (isGroupMuted) "开启群消息提醒" else "静音该群聊",
                    onClick = {
                        showMoreMenu = false
                        toggleGroupMute()
                    },
                )
            }
            GroupDivider()
            BasicComponent(
                title = "邀请好友进群",
                onClick = {
                    showMoreMenu = false
                    showInviteFriendsDialog = true
                },
            )
            if (onOpenGroupManagement != null) {
                GroupDivider()
                BasicComponent(
                    title = "群管理",
                    onClick = {
                        showMoreMenu = false
                        onOpenGroupManagement()
                    },
                )
            }
            if (onOpenRoomSettings != null) {
                GroupDivider()
                BasicComponent(
                    title = "会话详情设置",
                    onClick = {
                        showMoreMenu = false
                        onOpenRoomSettings()
                    },
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    text = "关闭",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { showMoreMenu = false },
                )
            }
        }
    }

    if (showRemarkDialog) {
        CenteredDialog(
            show = true,
            title = "修改群备注",
            summary = "群号 ${profile.groupId}",
            onDismissRequest = { showRemarkDialog = false },
        ) {
            TextField(
                value = remarkInput,
                onValueChange = { remarkInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "输入新的群备注",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(text = "取消", onClick = { showRemarkDialog = false })
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val cleanRemark = remarkInput.trim()
                        store.setRoomRemark(profile.roomId, cleanRemark)
                        profile = profile.copy(remark = cleanRemark)
                        showRemarkDialog = false
                    },
                )
            }
        }
    }

    if (showSelfCardDialog && selfUin > 0L) {
        CenteredDialog(
            show = true,
            title = "修改我的群名片",
            summary = "群号 ${profile.groupId}",
            onDismissRequest = { if (!isSubmittingSelfCard) showSelfCardDialog = false },
        ) {
            TextField(
                value = selfCardInput,
                onValueChange = { selfCardInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "留空则恢复默认昵称",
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
                    text = if (isSubmittingSelfCard) "保存中…" else "保存",
                    enabled = !isSubmittingSelfCard,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        isSubmittingSelfCard = true
                        scope.launch {
                            store.setGroupMemberCard(profile.roomId, selfUin, selfCardInput)
                                .onSuccess { showSelfCardDialog = false }
                                .onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "修改群名片失败",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            isSubmittingSelfCard = false
                        }
                    },
                )
            }
        }
    }

    if (showGroupNameDialog) {
        CenteredDialog(
            show = true,
            title = "修改群名称",
            summary = "群号 ${profile.groupId}",
            onDismissRequest = { if (!isSubmittingGroupName) showGroupNameDialog = false },
        ) {
            TextField(
                value = groupNameInput,
                onValueChange = { groupNameInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "输入新的群名称",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    text = "取消",
                    enabled = !isSubmittingGroupName,
                    onClick = { showGroupNameDialog = false },
                )
                TextButton(
                    text = if (isSubmittingGroupName) "保存中…" else "保存",
                    enabled = !isSubmittingGroupName,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val cleanName = groupNameInput.trim()
                        if (cleanName.isEmpty()) {
                            Toast.makeText(context, "群名称不能为空", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        isSubmittingGroupName = true
                        scope.launch {
                            store.setGroupName(profile.roomId, cleanName)
                                .onSuccess {
                                    profile = profile.copy(groupName = cleanName)
                                    showGroupNameDialog = false
                                }
                                .onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "修改群名称失败",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            isSubmittingGroupName = false
                        }
                    },
                )
            }
        }
    }

    if (showAvatarPreview) {
        FullScreenAvatarDialog(
            userId = profile.roomId,
            displayName = displayTitle,
            originalUrl = profile.originalAvatarUrl,
            onDismiss = { showAvatarPreview = false },
        )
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
