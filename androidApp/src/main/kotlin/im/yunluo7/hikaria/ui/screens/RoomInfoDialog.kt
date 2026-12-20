// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GlassCard
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.resolveCenteredDialogMaxHeightDp
import im.yunluo7.hikaria.ui.components.resolveCenteredDialogWidthDp
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.AddCircle
import top.yukonga.miuix.kmp.icon.extended.Album
import top.yukonga.miuix.kmp.icon.extended.Background
import top.yukonga.miuix.kmp.icon.extended.Blocklist
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.CloudFill
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Hide
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Pin
import top.yukonga.miuix.kmp.icon.extended.Promotions
import top.yukonga.miuix.kmp.icon.extended.RemoveContact
import top.yukonga.miuix.kmp.icon.extended.Sort
import top.yukonga.miuix.kmp.icon.extended.Tasks
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

internal data class RoomInfoToolEntry(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val badge: String? = null,
    val accentTint: Boolean = false,
    val onClick: () -> Unit,
)

internal fun buildRoomInfoGroupTools(
    memberCount: Int,
    onOpenMembers: () -> Unit,
    onOpenAnnouncements: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenManagement: () -> Unit,
    onOpenEssence: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenHonor: () -> Unit,
    onOpenActiveData: () -> Unit,
    onInviteFriends: () -> Unit,
    onGroupSign: () -> Unit,
    onOpenHomework: () -> Unit,
    onOpenLuckyWord: () -> Unit,
): List<RoomInfoToolEntry> = listOf(
    RoomInfoToolEntry(
        id = "members",
        label = "群成员",
        icon = MiuixIcons.Contacts,
        badge = memberCount.takeIf { it > 0 }?.toString(),
        accentTint = true,
        onClick = onOpenMembers,
    ),
    RoomInfoToolEntry(
        id = "announcements",
        label = "群公告",
        icon = MiuixIcons.Notes,
        accentTint = true,
        onClick = onOpenAnnouncements,
    ),
    RoomInfoToolEntry(
        id = "files",
        label = "群文件",
        icon = MiuixIcons.Folder,
        accentTint = true,
        onClick = onOpenFiles,
    ),
    RoomInfoToolEntry(
        id = "management",
        label = "群管理",
        icon = MiuixIcons.Tune,
        accentTint = true,
        onClick = onOpenManagement,
    ),
    RoomInfoToolEntry(
        id = "essence",
        label = "群精华",
        icon = MiuixIcons.Favorites,
        onClick = onOpenEssence,
    ),
    RoomInfoToolEntry(
        id = "album",
        label = "群相册",
        icon = MiuixIcons.Album,
        onClick = onOpenAlbum,
    ),
    RoomInfoToolEntry(
        id = "honor",
        label = "群荣誉",
        icon = MiuixIcons.Promotions,
        onClick = onOpenHonor,
    ),
    RoomInfoToolEntry(
        id = "active_data",
        label = "活跃数据",
        icon = MiuixIcons.Sort,
        onClick = onOpenActiveData,
    ),
    RoomInfoToolEntry(
        id = "invite",
        label = "邀请好友",
        icon = MiuixIcons.AddCircle,
        onClick = onInviteFriends,
    ),
    RoomInfoToolEntry(
        id = "sign",
        label = "群打卡",
        icon = MiuixIcons.Ok,
        onClick = onGroupSign,
    ),
    RoomInfoToolEntry(
        id = "homework",
        label = "群作业",
        icon = MiuixIcons.Tasks,
        onClick = onOpenHomework,
    ),
    RoomInfoToolEntry(
        id = "lucky_word",
        label = "幸运字符",
        icon = MiuixIcons.Layers,
        onClick = onOpenLuckyWord,
    ),
)

@Composable
fun RoomInfoDialog(
    room: Room,
    effectiveMemberCount: Int,
    notificationMode: NotificationMode,
    wallpaperSummary: String,
    isFetchingCloudHistory: Boolean,
    isStoppingCloudHistory: Boolean = false,
    isGroupOwner: Boolean,
    onDismiss: () -> Unit,
    onOpenProfile: (() -> Unit)? = null,
    onTogglePin: () -> Unit,
    onSelectNotifyMode: (RoomNotifyMode) -> Unit,
    onSelectPriority: (Int) -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenMediaWall: () -> Unit,
    onFetchCloudHistory: () -> Unit,
    onStopCloudHistory: () -> Unit = {},
    onRemoveFromList: () -> Unit,
    onIgnoreRoom: () -> Unit,
    onLeaveOrDismissGroup: () -> Unit = {},
    onOpenGroupMembers: () -> Unit = {},
    onInviteFriends: () -> Unit = {},
    onOpenGroupManagement: () -> Unit = {},
    onOpenGroupAnnouncements: () -> Unit = {},
    onOpenGroupEssence: () -> Unit = {},
    onOpenGroupAlbum: () -> Unit = {},
    onOpenGroupHonor: () -> Unit = {},
    onOpenGroupActiveData: () -> Unit = {},
    onOpenGroupFiles: () -> Unit = {},
    onOpenGroupHomework: () -> Unit = {},
    onOpenGroupLuckyWord: () -> Unit = {},
    onGroupSign: () -> Unit = {},
) {
    val configuration = LocalConfiguration.current
    val dangerColor = Color(0xFFFF596A)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
        ) {
            val availableWidth = if (constraints.hasBoundedWidth) {
                maxWidth.value
            } else {
                configuration.screenWidthDp.toFloat()
            }
            val availableHeight = if (constraints.hasBoundedHeight) {
                maxHeight.value
            } else {
                configuration.screenHeightDp.toFloat()
            }
            val cardWidth = resolveCenteredDialogWidthDp(availableWidth).dp
            val cardMaxHeight = resolveCenteredDialogMaxHeightDp(availableHeight).dp

            GlassCard(
                modifier = Modifier
                    .width(cardWidth)
                    .heightIn(max = cardMaxHeight),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 顶部固定会话摘要头（点击跳转个人/群资料卡）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (onOpenProfile != null) {
                                    Modifier.clickable(onClick = onOpenProfile)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ChatAvatar(
                            id = room.roomId,
                            name = room.roomName,
                            isGroup = room.isGroup,
                            size = 44.dp,
                            online = if (room.isGroup) null else room.online,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = room.roomName,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val subtitle = if (room.isGroup) {
                                val countSuffix = if (effectiveMemberCount > 0) " · $effectiveMemberCount 位成员" else ""
                                "群号 ${abs(room.roomId)}$countSuffix"
                            } else {
                                val onlineSuffix = when (room.online) {
                                    true -> " · 在线"
                                    false -> " · 离线"
                                    null -> ""
                                }
                                "QQ ${room.roomId}$onlineSuffix"
                            }
                            Text(
                                text = subtitle,
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (onOpenProfile != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "资料",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                                Icon(
                                    imageVector = MiuixIcons.ChevronForward,
                                    contentDescription = "查看资料",
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.fillMaxWidth())

                    // 中部可滚动分组内容
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScrollbar(scrollState, compact = true)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (room.isGroup) {
                            val groupTools = buildRoomInfoGroupTools(
                                memberCount = effectiveMemberCount,
                                onOpenMembers = onOpenGroupMembers,
                                onOpenAnnouncements = onOpenGroupAnnouncements,
                                onOpenFiles = onOpenGroupFiles,
                                onOpenManagement = onOpenGroupManagement,
                                onOpenEssence = onOpenGroupEssence,
                                onOpenAlbum = onOpenGroupAlbum,
                                onOpenHonor = onOpenGroupHonor,
                                onOpenActiveData = onOpenGroupActiveData,
                                onInviteFriends = onInviteFriends,
                                onGroupSign = onGroupSign,
                                onOpenHomework = onOpenGroupHomework,
                                onOpenLuckyWord = onOpenGroupLuckyWord,
                            )
                            RoomInfoSectionLabel("群工具")
                            RoomInfoSectionCard(paddingHorizontal = 8.dp, paddingVertical = 10.dp) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    groupTools.chunked(4).forEach { rowTools ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            rowTools.forEach { tool ->
                                                RoomInfoToolTile(
                                                    entry = tool,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            repeat(4 - rowTools.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        RoomInfoSectionLabel("会话内容")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RoomInfoQuickCard(
                                icon = MiuixIcons.Image,
                                title = "图片墙",
                                subtitle = "历史图片与表情",
                                onClick = onOpenMediaWall,
                                modifier = Modifier.weight(1f),
                            )
                            RoomInfoQuickCard(
                                icon = MiuixIcons.CloudFill,
                                title = when {
                                    isStoppingCloudHistory -> "停止中…"
                                    isFetchingCloudHistory -> "取消拉取"
                                    else -> "补拉历史"
                                },
                                subtitle = when {
                                    isStoppingCloudHistory -> "等待当前页完成"
                                    isFetchingCloudHistory -> "点击停止拉取历史"
                                    else -> "同步云端消息"
                                },
                                onClick = {
                                    if (isFetchingCloudHistory) {
                                        if (!isStoppingCloudHistory) onStopCloudHistory()
                                    } else {
                                        onFetchCloudHistory()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        RoomInfoSectionLabel("提醒与外观")
                        RoomInfoSectionCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onTogglePin)
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Pin,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "置顶会话",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                GlassSwitch(
                                    checked = room.isPinned,
                                    onCheckedChange = { onTogglePin() },
                                )
                            }
                            GroupDivider()
                            if (notificationMode == NotificationMode.QQ_NATIVE) {
                                if (room.isGroup) {
                                    CompactGroupNotifyModePicker(
                                        activeMode = room.effectiveNotifyMode,
                                        onSelectMode = onSelectNotifyMode,
                                    )
                                } else {
                                    RoomNotifyModeSection(
                                        room = room,
                                        onSelectMode = onSelectNotifyMode,
                                    )
                                }
                            } else {
                                RoomPrioritySection(
                                    room = room,
                                    onSelectPriority = onSelectPriority,
                                )
                            }
                            GroupDivider()
                            BasicComponent(
                                title = "聊天背景",
                                summary = wallpaperSummary,
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Background,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                endActions = {
                                    Icon(
                                        imageVector = MiuixIcons.ChevronForward,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                onClick = onOpenWallpaper,
                            )
                        }

                        RoomInfoSectionLabel("会话管理")
                        RoomInfoSectionCard {
                            BasicComponent(
                                title = "移出会话列表",
                                summary = "仅从消息列表隐藏，收到新消息时会恢复",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Hide,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onRemoveFromList,
                            )
                            GroupDivider()
                            BasicComponent(
                                title = "忽略该会话",
                                summary = "隐藏并不再提醒，可在设置「已忽略的会话」中恢复",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Blocklist,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = onIgnoreRoom,
                            )
                            if (room.isGroup) {
                                GroupDivider()
                                BasicComponent(
                                    title = if (isGroupOwner) "解散本群" else "退出群聊",
                                    summary = if (isGroupOwner) "解散该群并从会话列表移除" else "退出该群并从会话列表移除",
                                    titleColor = BasicComponentDefaults.titleColor(color = dangerColor),
                                    startAction = {
                                        Icon(
                                            imageVector = MiuixIcons.RemoveContact,
                                            contentDescription = null,
                                            tint = dangerColor,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    onClick = onLeaveOrDismissGroup,
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.fillMaxWidth())

                    // 底部固定操作栏（绝不因屏幕高度不足被裁切）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            text = "关闭",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = onDismiss,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomInfoSectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun RoomInfoSectionCard(
    paddingHorizontal: androidx.compose.ui.unit.Dp = 0.dp,
    paddingVertical: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = paddingHorizontal, vertical = paddingVertical),
        content = content,
    )
}

@Composable
private fun RoomInfoToolTile(
    entry: RoomInfoToolEntry,
    modifier: Modifier = Modifier,
) {
    val primary = MiuixTheme.colorScheme.primary
    val badgeBg = if (entry.accentTint) {
        primary.copy(alpha = 0.14f)
    } else {
        MiuixTheme.colorScheme.surfaceContainerHighest
    }
    val iconTint = if (entry.accentTint) primary else MiuixTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = entry.onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = entry.icon,
                    contentDescription = entry.label,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (!entry.badge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(primary)
                        .padding(horizontal = 4.dp, vertical = 0.5.dp),
                ) {
                    Text(
                        text = entry.badge,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
        Text(
            text = entry.label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RoomInfoQuickCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactGroupNotifyModePicker(
    activeMode: RoomNotifyMode,
    onSelectMode: (RoomNotifyMode) -> Unit,
) {
    val options = RoomNotifyMode.optionsFor(isGroup = true)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "群消息提醒",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.chunked(2).forEach { rowModes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowModes.forEach { mode ->
                        val selected = activeMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else MiuixTheme.colorScheme.surfaceContainer,
                                )
                                .border(
                                    width = if (selected) 1.dp else 0.5.dp,
                                    color = if (selected) {
                                        MiuixTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    } else {
                                        MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable { onSelectMode(mode) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = mode.shortLabel,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (rowModes.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
