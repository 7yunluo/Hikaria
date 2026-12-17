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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.model.resolveSenderBadge
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserProfileDialog(
    target: UserProfileTarget,
    store: AppStore,
    onStartPrivateChat: (userId: Long, displayName: String) -> Unit,
    onMentionInGroup: ((userId: Long, displayName: String) -> Unit)? = null,
    onManageGroupMember: ((roomId: Long, member: GroupMember) -> Unit)? = null,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()

    var profile by remember(target.userId, target.sourceGroupId) {
        mutableStateOf(store.buildInitialUserProfile(target))
    }
    var showRemarkEditor by remember { mutableStateOf(false) }
    var remarkInput by remember { mutableStateOf("") }
    var showSelfEditor by remember { mutableStateOf(false) }
    var selfNickInput by remember { mutableStateOf("") }
    var selfSigInput by remember { mutableStateOf("") }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var showDeleteFriendDialog by remember { mutableStateOf(false) }
    var showInviteToGroupDialog by remember { mutableStateOf(false) }

    LaunchedEffect(target.userId, target.sourceGroupId, store.isBridgeConnected) {
        profile = store.loadUserProfileDetail(target)
        if (profile.isSelf && store.selfProfile == null && store.isBridgeConnected) {
            store.loadSelfProfile()
        }
    }

    val existingPrivateRoom = store.rooms.firstOrNull { !it.isGroup && it.roomId == profile.userId }
    val canEditRemark = !profile.isSelf && (profile.isFriend || existingPrivateRoom != null)
    val badge = resolveSenderBadge(
        profile.role,
        profile.title,
        hideCustomTitle = store.prefsState.removeGroupEmotes,
    )

    DesktopModalDialog(
        title = if (profile.isSelf) "我的个人资料" else profile.primaryName,
        subtitle = "QQ ${profile.userId}" + (profile.sourceGroupName?.let { " · 来自群「$it」" } ?: ""),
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
            // 头像与主要信息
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
                    id = profile.userId,
                    name = profile.primaryName,
                    isGroup = false,
                    size = 64.dp,
                    onClick = {
                        val orig = buildQqAvatarUrl(profile.userId, original = true)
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
                            text = profile.primaryName,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.onGlass,
                        )
                        if (badge != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(liuli.brand.copy(alpha = 0.18f))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            ) {
                                Text(badge.text, fontSize = 10.sp, color = liuli.brand)
                            }
                        }
                    }
                    Text(
                        text = "QQ ${profile.userId} · 点击复制",
                        fontSize = 12.sp,
                        color = liuli.onGlassSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                DesktopPlatform.copyTextToClipboard(profile.userId.toString())
                                store.emitLocalToast("已复制 QQ：${profile.userId}")
                            }
                            .padding(vertical = 2.dp),
                    )
                    if (profile.isSelf) {
                        Text(
                            text = "当前状态：${store.currentOnlineStatus.label}",
                            fontSize = 12.sp,
                            color = liuli.brand,
                        )
                    }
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
                if (profile.nickname.isNotBlank()) ProfileKvRow("昵称", profile.nickname)
                if (profile.remark.isNotBlank()) ProfileKvRow("备注", profile.remark)
                if (profile.card.isNotBlank()) ProfileKvRow("群名片", profile.card)
                val infoLine = listOfNotNull(
                    profile.normalizedSexLabel,
                    profile.age.takeIf { it > 0 }?.let { "${it}岁" },
                    profile.birthday.takeIf { it.isNotBlank() },
                    profile.area.takeIf { it.isNotBlank() },
                    profile.level.takeIf { it.isNotBlank() }?.let { "Lv.$it" },
                ).joinToString(" · ")
                if (infoLine.isNotBlank()) ProfileKvRow("资料", infoLine)
                val sig = if (profile.isSelf) store.selfProfile?.signature?.ifBlank { profile.signature } ?: profile.signature else profile.signature
                if (sig.isNotBlank()) ProfileKvRow("个性签名", sig)
                if (profile.isMutedInGroup()) {
                    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                        .format(java.util.Date(profile.shutupTime))
                    ProfileKvRow("禁言状态", "禁言至 $fmt")
                }
            }

            // 自己的在线状态切换
            if (profile.isSelf) {
                Text("切换在线状态", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = liuli.onGlassSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QqOnlineStatus.entries.forEach { st ->
                        val selected = store.currentOnlineStatus == st
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) liuli.brand else liuli.hoverOverlay)
                                .clickable { store.setOnlineStatus(st) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = st.label,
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
                if (!profile.isSelf) {
                    if (!profile.isFriend && profile.userId > 0L) {
                        TextButton(
                            text = "添加好友",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { showAddFriendDialog = true },
                        )
                    }
                    TextButton(
                        text = "发消息",
                        colors = if (profile.isFriend) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                        onClick = {
                            onStartPrivateChat(profile.userId, profile.primaryName)
                            onDismiss()
                        },
                    )
                    if (profile.isFriend && profile.userId > 0L) {
                        TextButton(
                            text = "邀请进群",
                            onClick = { showInviteToGroupDialog = true },
                        )
                    }
                    if (onMentionInGroup != null && target.sourceGroupId != null) {
                        TextButton(
                            text = "@TA",
                            onClick = {
                                onMentionInGroup(profile.userId, profile.primaryName)
                                onDismiss()
                            },
                        )
                    }
                    TextButton(
                        text = "拍一拍",
                        onClick = {
                            val targetRoom = target.sourceGroupId ?: profile.userId
                            store.sendPoke(targetRoom, profile.userId)
                        },
                    )
                    if (canEditRemark) {
                        TextButton(
                            text = "修改备注",
                            onClick = {
                                remarkInput = profile.remark.ifBlank { profile.primaryName }
                                showRemarkEditor = true
                            },
                        )
                    }
                    val gid = target.sourceGroupId
                    if (gid != null && gid < 0L && onManageGroupMember != null) {
                        val selfUin = store.selfAccount?.uin ?: 0L
                        val members = store.groupMembersByRoom[gid].orEmpty()
                        val selfRole = GroupManagementPolicy.resolveSelfRole(members, selfUin)
                        val memberObj = members.firstOrNull { it.userId == profile.userId } ?: GroupMember(
                            userId = profile.userId,
                            nickname = profile.nickname.ifBlank { profile.primaryName },
                            card = profile.card,
                            role = profile.role ?: "member",
                            title = profile.title,
                            shutupTime = profile.shutupTime,
                        )
                        val targetRole = GroupRoleRank.from(memberObj.role)
                        if (GroupManagementPolicy.canManageAnyMemberAction(selfRole, selfUin, profile.userId, targetRole)) {
                            TextButton(
                                text = "管理群成员",
                                onClick = {
                                    onDismiss()
                                    onManageGroupMember(gid, memberObj)
                                },
                            )
                        }
                    }
                } else {
                    val gid = target.sourceGroupId
                    if (gid != null && gid < 0L && onManageGroupMember != null) {
                        val members = store.groupMembersByRoom[gid].orEmpty()
                        val selfMember = members.firstOrNull { it.userId == profile.userId } ?: GroupMember(
                            userId = profile.userId,
                            nickname = profile.nickname.ifBlank { profile.primaryName },
                            card = profile.card,
                            role = profile.role ?: "member",
                            title = profile.title,
                        )
                        TextButton(
                            text = "群名片/头衔",
                            onClick = {
                                onDismiss()
                                onManageGroupMember(gid, selfMember)
                            },
                        )
                    }
                    TextButton(
                        text = "编辑昵称与签名",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            selfNickInput = store.selfProfile?.nickname ?: profile.nickname
                            selfSigInput = store.selfProfile?.signature ?: profile.signature
                            showSelfEditor = true
                        },
                    )
                    TextButton(
                        text = if (store.isUpdatingSelfAvatar) "上传中…" else "更换头像",
                        enabled = !store.isUpdatingSelfAvatar,
                        onClick = {
                            val file = DesktopPlatform.pickOpenFiles(
                                title = "选择新头像图片",
                                multiSelection = false,
                                extensions = listOf("png", "jpg", "jpeg", "webp"),
                            ).firstOrNull() ?: return@TextButton
                            scope.launch {
                                val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() }
                                if (bytes == null || bytes.isEmpty()) {
                                    store.emitLocalToast("读取图片失败")
                                } else {
                                    store.updateSelfAvatarBytes(bytes)
                                }
                            }
                        },
                    )
                }
                TextButton(
                    text = "QQ 空间",
                    onClick = {
                        DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.qzoneUser(profile.userId).url)
                        store.emitLocalToast("已在浏览器中打开 QQ 空间")
                    },
                )
                if (!profile.isSelf && profile.isFriend && profile.userId > 0L) {
                    TextButton(
                        text = "删除好友",
                        colors = ButtonDefaults.textButtonColors(
                            color = Color(0x28FF596A),
                            textColor = Color(0xFFFF596A),
                        ),
                        onClick = { showDeleteFriendDialog = true },
                    )
                }
            }
            }
            DesktopVerticalScrollbarOverlay(scrollState = profileScrollState)
        }
    }

    if (showRemarkEditor) {
        DesktopModalDialog(
            title = "修改备注",
            onDismiss = { showRemarkEditor = false },
            width = 360.dp,
            footer = {
                TextButton(text = "取消", onClick = { showRemarkEditor = false })
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        store.setRoomRemark(profile.userId, remarkInput)
                        showRemarkEditor = false
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = remarkInput,
                onValueChange = { remarkInput = it },
                placeholder = "备注名",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showSelfEditor) {
        DesktopModalDialog(
            title = "编辑个人资料",
            onDismiss = { showSelfEditor = false },
            width = 400.dp,
            footer = {
                TextButton(text = "取消", onClick = { showSelfEditor = false })
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = if (store.isUpdatingSelfProfile) "保存中…" else "保存",
                    enabled = !store.isUpdatingSelfProfile,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        store.updateSelfProfile(selfNickInput, selfSigInput) { ok ->
                            if (ok) showSelfEditor = false
                        }
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = selfNickInput,
                onValueChange = { selfNickInput = it },
                placeholder = "昵称",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
            DesktopCompactTextField(
                value = selfSigInput,
                onValueChange = { selfSigInput = it },
                placeholder = "个性签名",
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showAddFriendDialog && !profile.isSelf && profile.userId > 0L) {
        AddFriendDialog(
            store = store,
            initialUserId = profile.userId,
            initialGroupId = target.sourceGroupId,
            initialNameHint = profile.primaryName,
            onDismiss = { showAddFriendDialog = false },
        )
    }

    if (showDeleteFriendDialog && !profile.isSelf && profile.userId > 0L) {
        DeleteFriendConfirmDialog(
            userId = profile.userId,
            displayName = profile.primaryName,
            store = store,
            onDeleted = {
                profile = profile.copy(isFriend = false)
                onDismiss()
            },
            onDismiss = { showDeleteFriendDialog = false },
        )
    }

    if (showInviteToGroupDialog && !profile.isSelf && profile.isFriend && profile.userId > 0L) {
        InviteFriendToGroupPickerDialog(
            userId = profile.userId,
            displayName = profile.primaryName,
            store = store,
            onDismiss = { showInviteToGroupDialog = false },
        )
    }
}

@Composable
private fun ProfileKvRow(label: String, value: String) {
    val liuli = LocalLiuliPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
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
            color = liuli.onGlass,
            modifier = Modifier.weight(1f),
        )
    }
}
