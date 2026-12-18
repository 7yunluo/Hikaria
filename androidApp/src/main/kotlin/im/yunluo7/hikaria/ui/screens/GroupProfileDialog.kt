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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import im.yunluo7.hikaria.model.SenderBadge
import im.yunluo7.hikaria.model.SenderBadgeKind
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.resolveCenteredDialogMaxHeightDp
import im.yunluo7.hikaria.ui.components.resolveCenteredDialogWidthDp
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

internal fun buildGroupProfileTileActions(
    isAlreadyInGroupChat: Boolean,
    canEditSelfCard: Boolean,
    canManageGroup: Boolean,
    onOpenGroupChat: () -> Unit,
    onCopyGroupId: () -> Unit,
    onEditRemark: () -> Unit,
    onEditSelfCard: () -> Unit,
    onEditGroupName: () -> Unit,
): List<ProfileTileAction> = buildList {
    if (!isAlreadyInGroupChat) {
        add(
            ProfileTileAction(
                label = "消息",
                icon = ProfileMessageIcon,
                onClick = onOpenGroupChat,
            ),
        )
    }
    add(
        ProfileTileAction(
            label = "复制群号",
            icon = MiuixIcons.Copy,
            onClick = onCopyGroupId,
        ),
    )
    add(
        ProfileTileAction(
            label = "群备注",
            icon = ProfileEditIcon,
            onClick = onEditRemark,
        ),
    )
    if (canEditSelfCard) {
        add(
            ProfileTileAction(
                label = "群名片",
                icon = ProfileEditIcon,
                onClick = onEditSelfCard,
            ),
        )
    }
    if (isAlreadyInGroupChat && canManageGroup) {
        add(
            ProfileTileAction(
                label = "改群名",
                icon = ProfileEditIcon,
                onClick = onEditGroupName,
            ),
        )
    }
}.take(4)

@Composable
fun GroupProfileDialog(
    roomId: Long,
    nameHint: String = "",
    store: AppStore,
    isAlreadyInGroupChat: Boolean = false,
    onDismiss: () -> Unit,
    onOpenGroupChat: (Long) -> Unit,
    onOpenUserProfile: ((UserProfileTarget) -> Unit)? = null,
    onOpenGroupMembers: (() -> Unit)? = null,
    onOpenGroupAnnouncements: (() -> Unit)? = null,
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
    var showAvatarPreview by remember { mutableStateOf(false) }
    var showRemarkDialog by remember { mutableStateOf(false) }
    var remarkInput by remember { mutableStateOf("") }
    var showSelfCardDialog by remember { mutableStateOf(false) }
    var selfCardInput by remember { mutableStateOf("") }
    var isSubmittingSelfCard by remember { mutableStateOf(false) }
    var showGroupNameDialog by remember { mutableStateOf(false) }
    var groupNameInput by remember { mutableStateOf("") }
    var isSubmittingGroupName by remember { mutableStateOf(false) }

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

    val tileActions = buildGroupProfileTileActions(
        isAlreadyInGroupChat = isAlreadyInGroupChat,
        canEditSelfCard = selfUin > 0L,
        canManageGroup = canManageGroup,
        onOpenGroupChat = { onOpenGroupChat(profile.roomId) },
        onCopyGroupId = { copyWithToast("群号", profile.groupId.toString()) },
        onEditRemark = {
            remarkInput = profile.remark.ifBlank { displayTitle }
            showRemarkDialog = true
        },
        onEditSelfCard = {
            selfCardInput = selfMember?.card.orEmpty()
            showSelfCardDialog = true
        },
        onEditGroupName = {
            groupNameInput = profile.groupName.ifBlank { displayTitle }
            showGroupNameDialog = true
        },
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val availWidth = if (constraints.hasBoundedWidth) maxWidth.value else configuration.screenWidthDp.toFloat()
            val availHeight = if (constraints.hasBoundedHeight) maxHeight.value else configuration.screenHeightDp.toFloat()
            val dialogWidthDp = resolveCenteredDialogWidthDp(availWidth).dp
            val maxHeightDp = resolveCenteredDialogMaxHeightDp(availHeight).dp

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
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HeaderIconCircleButton(
                                    icon = MiuixIcons.Back,
                                    contentDescription = "返回",
                                    onClick = onDismiss,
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
                                    trailingIcon = if (canManageGroup) ProfileEditIcon else null,
                                    onClick = {
                                        if (canManageGroup) {
                                            groupNameInput = profile.groupName.ifBlank { displayTitle }
                                            showGroupNameDialog = true
                                        } else {
                                            copyWithToast("群名称", profile.groupName)
                                        }
                                    },
                                )
                            }
                            GroupDivider()
                            ProfileInfoRow(
                                value = profile.remark.ifBlank { "未设置" },
                                label = "群备注",
                                trailingIcon = ProfileEditIcon,
                                onClick = {
                                    remarkInput = profile.remark.ifBlank { displayTitle }
                                    showRemarkDialog = true
                                },
                            )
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
                                    trailingIcon = ProfileEditIcon,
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
                    }
                }
            }
        }
    }

    if (showRemarkDialog) {
        CenteredDialog(
            show = true,
            title = "修改群备注",
            summary = "群号 ${profile.groupId}",
            onDismissRequest = { showRemarkDialog = false },
            scrollableBody = true,
            footer = {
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
            },
        ) {
            TextField(
                value = remarkInput,
                onValueChange = { remarkInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "输入新的群备注",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
        }
    }

    if (showSelfCardDialog && selfUin > 0L) {
        CenteredDialog(
            show = true,
            title = "修改我的群名片",
            summary = "群号 ${profile.groupId}",
            onDismissRequest = { if (!isSubmittingSelfCard) showSelfCardDialog = false },
            scrollableBody = true,
            footer = {
                TextButton(
                    text = "清空",
                    enabled = !isSubmittingSelfCard,
                    onClick = {
                        isSubmittingSelfCard = true
                        scope.launch {
                            store.setGroupMemberCard(profile.roomId, selfUin, "")
                                .onSuccess { showSelfCardDialog = false }
                                .onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "清空群名片失败",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            isSubmittingSelfCard = false
                        }
                    },
                )
                Spacer(modifier = Modifier.weight(1f))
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
            },
        ) {
            TextField(
                value = selfCardInput,
                onValueChange = { selfCardInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "留空则恢复默认昵称",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
        }
    }

    if (showGroupNameDialog) {
        CenteredDialog(
            show = true,
            title = "修改群名称",
            summary = "群号 ${profile.groupId}",
            onDismissRequest = { if (!isSubmittingGroupName) showGroupNameDialog = false },
            scrollableBody = true,
            footer = {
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
            },
        ) {
            TextField(
                value = groupNameInput,
                onValueChange = { groupNameInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "输入新的群名称",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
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
}
