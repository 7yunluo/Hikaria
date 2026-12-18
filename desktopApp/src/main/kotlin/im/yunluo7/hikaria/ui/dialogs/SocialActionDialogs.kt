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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import im.yunluo7.hikaria.model.UserProfile
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.SocialActionPolicy
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddFriendDialog(
    store: AppStore,
    initialUserId: Long? = null,
    initialGroupId: Long? = null,
    initialNameHint: String = "",
    onOpenUserProfile: ((UserProfileTarget) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val lockedTargetUin = initialUserId?.takeIf { it > 0L }
    val lockedTarget = lockedTargetUin != null

    var qqInput by remember(initialUserId) {
        mutableStateOf(lockedTargetUin?.toString().orEmpty())
    }
    var commentInput by remember(initialUserId) { mutableStateOf("") }
    var lookedUpProfile by remember(initialUserId) {
        mutableStateOf<UserProfile?>(
            if (lockedTargetUin != null) {
                store.buildInitialUserProfile(
                    UserProfileTarget(
                        userId = lockedTargetUin,
                        nameHint = initialNameHint,
                        sourceGroupId = initialGroupId,
                    ),
                )
            } else {
                null
            },
        )
    }
    var selectedSourceGroupId by remember(initialUserId, initialGroupId) {
        mutableLongStateOf(initialGroupId?.let { abs(it) } ?: 0L)
    }
    var isLookingUp by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val activeTargetUin = lockedTargetUin
        ?: lookedUpProfile?.userId
        ?: SocialActionPolicy.parseValidQqNumber(qqInput)

    val sharedGroups = remember(activeTargetUin, store.rooms, store.contacts, store.groupMembersByRoom) {
        if (activeTargetUin != null && activeTargetUin > 0L) {
            SocialActionPolicy.resolveSharedGroupCandidates(
                targetUin = activeTargetUin,
                rooms = store.rooms,
                contacts = store.contacts,
                groupMembersByRoom = store.groupMembersByRoom,
            )
        } else {
            emptyList()
        }
    }

    LaunchedEffect(initialUserId, initialGroupId, store.isBridgeConnected) {
        if (lockedTargetUin != null && store.isBridgeConnected) {
            lookedUpProfile = store.loadUserProfileDetail(
                UserProfileTarget(
                    userId = lockedTargetUin,
                    nameHint = initialNameHint,
                    sourceGroupId = initialGroupId,
                ),
            )
        }
    }

    LaunchedEffect(sharedGroups, initialGroupId) {
        if (selectedSourceGroupId == 0L && initialGroupId == null && sharedGroups.size == 1) {
            selectedSourceGroupId = sharedGroups.first().groupId
        }
    }

    val selfUin = store.selfAccount?.uin ?: 0L
    val isAlreadyFriend = activeTargetUin != null &&
        (lookedUpProfile?.isFriend == true || store.contacts.any { !it.isGroup && it.id == activeTargetUin })
    val isSelfTarget = activeTargetUin != null && selfUin > 0L && activeTargetUin == selfUin

    DesktopModalDialog(
        title = "添加好友",
        subtitle = if (lockedTarget) {
            "向 ${lookedUpProfile?.primaryName?.ifBlank { initialNameHint.ifBlank { initialUserId.toString() } }}（QQ $initialUserId）发送好友申请"
        } else {
            "输入 QQ 号查找用户并发送好友验证申请"
        },
        onDismiss = { if (!isSubmitting) onDismiss() },
        width = 460.dp,
        maxHeight = 580.dp,
        footer = {
            TextButton(
                text = "取消",
                enabled = !isSubmitting,
                onClick = onDismiss,
            )
            Spacer(modifier = Modifier.width(8.dp))
            if (isAlreadyFriend && activeTargetUin != null) {
                TextButton(
                    text = "发起私聊",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val name = lookedUpProfile?.primaryName ?: activeTargetUin.toString()
                        onDismiss()
                        store.openPrivateChat(activeTargetUin, name)
                    },
                )
            } else {
                TextButton(
                    text = if (isSubmitting) "发送中…" else "发送申请",
                    enabled = !isSubmitting &&
                        activeTargetUin != null &&
                        !isSelfTarget &&
                        store.isBridgeConnected,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val uid = activeTargetUin ?: return@TextButton
                        errorMessage = null
                        isSubmitting = true
                        scope.launch {
                            store.addFriend(
                                userId = uid,
                                groupId = selectedSourceGroupId,
                                comment = commentInput,
                            ).onSuccess {
                                onDismiss()
                            }.onFailure { err ->
                                val msg = err.message ?: "发送好友申请失败"
                                errorMessage = msg
                                store.emitLocalToast(msg)
                            }
                            isSubmitting = false
                        }
                    },
                )
            }
        },
    ) {
        val scrollState = rememberScrollState()
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!lockedTarget) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DesktopCompactTextField(
                            value = qqInput,
                            onValueChange = { raw ->
                                qqInput = raw.filter { it.isDigit() }.take(13)
                                errorMessage = null
                                if (lookedUpProfile?.userId?.toString() != qqInput) {
                                    lookedUpProfile = null
                                    selectedSourceGroupId = 0L
                                }
                            },
                            placeholder = "输入对方 QQ 号",
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = if (isLookingUp) "查询中…" else "查找",
                            enabled = !isLookingUp && !isSubmitting && SocialActionPolicy.parseValidQqNumber(qqInput) != null,
                            onClick = {
                                errorMessage = null
                                isLookingUp = true
                                scope.launch {
                                    store.lookupUserProfileByQq(qqInput)
                                        .onSuccess { prof ->
                                            lookedUpProfile = prof
                                        }
                                        .onFailure { err ->
                                            errorMessage = err.message ?: "查询用户失败"
                                        }
                                    isLookingUp = false
                                }
                            },
                        )
                    }
                }

                val preview = lookedUpProfile
                if (preview != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(liuli.surfaceCard)
                            .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                            .clickable(enabled = onOpenUserProfile != null) {
                                onOpenUserProfile?.invoke(
                                    UserProfileTarget(
                                        userId = preview.userId,
                                        nameHint = preview.primaryName,
                                        sourceGroupId = selectedSourceGroupId.takeIf { it > 0L }?.let { -it },
                                    ),
                                )
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ChatAvatar(
                            id = preview.userId,
                            name = preview.primaryName,
                            isGroup = false,
                            size = 42.dp,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = preview.primaryName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = liuli.onGlass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = buildList {
                                add("QQ ${preview.userId}")
                                preview.normalizedSexLabel?.let { add(it) }
                                if (preview.age > 0) add("${preview.age}岁")
                                if (preview.cleanArea.isNotEmpty()) add(preview.cleanArea)
                            }.joinToString(" · ")
                            Text(
                                text = meta,
                                fontSize = 11.5.sp,
                                color = liuli.onGlassSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (preview.signature.isNotBlank()) {
                                Text(
                                    text = preview.signature,
                                    fontSize = 11.5.sp,
                                    color = liuli.onGlassSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        val statusTag = when {
                            isSelfTarget -> "自己"
                            isAlreadyFriend -> "已是好友"
                            else -> null
                        }
                        if (statusTag != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(liuli.brand.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = statusTag,
                                    fontSize = 11.sp,
                                    color = liuli.brand,
                                )
                            }
                        }
                    }
                }

                if (sharedGroups.isNotEmpty() || (initialGroupId != null && initialGroupId != 0L)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "添加来源",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = liuli.onGlassSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val directSelected = selectedSourceGroupId == 0L
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (directSelected) liuli.brand else liuli.hoverOverlay)
                                    .clickable { selectedSourceGroupId = 0L }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "QQ 号直接添加",
                                    fontSize = 11.5.sp,
                                    color = if (directSelected) liuli.onBrand else liuli.onGlass,
                                )
                            }
                            val allCandidates = buildList {
                                val initRaw = initialGroupId?.let { abs(it) }?.takeIf { it > 0L }
                                if (initRaw != null && sharedGroups.none { it.groupId == initRaw }) {
                                    val gName = store.rooms.firstOrNull { it.roomId == -initRaw }?.roomName
                                        ?: store.contacts.firstOrNull { it.id == -initRaw }?.name
                                        ?: "群 $initRaw"
                                    add(initRaw to gName)
                                }
                                sharedGroups.forEach { add(it.groupId to it.groupName) }
                            }
                            allCandidates.forEach { (gid, gName) ->
                                val selected = selectedSourceGroupId == gid
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) liuli.brand else liuli.hoverOverlay)
                                        .clickable { selectedSourceGroupId = gid }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = "通过群「$gName」",
                                        fontSize = 11.5.sp,
                                        color = if (selected) liuli.onBrand else liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                DesktopCompactTextField(
                    value = commentInput,
                    onValueChange = { commentInput = it.take(SocialActionPolicy.MAX_VERIFY_COMMENT_LENGTH) },
                    placeholder = "验证附言（可选，最多 ${SocialActionPolicy.MAX_VERIFY_COMMENT_LENGTH} 字）",
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )

                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        fontSize = 12.sp,
                        color = Color(0xFFFF596A),
                    )
                }
            }
            DesktopVerticalScrollbarOverlay(scrollState = scrollState)
        }
    }
}

@Composable
fun DeleteFriendConfirmDialog(
    userId: Long,
    displayName: String,
    store: AppStore,
    onDeleted: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    var blockUser by remember(userId) { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    DesktopModalDialog(
        title = "删除好友？",
        subtitle = "QQ $userId · $displayName",
        onDismiss = { if (!isSubmitting) onDismiss() },
        width = 420.dp,
        footer = {
            TextButton(
                text = "取消",
                enabled = !isSubmitting,
                onClick = onDismiss,
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                text = if (isSubmitting) "删除中…" else "确认删除",
                enabled = !isSubmitting && store.isBridgeConnected,
                colors = ButtonDefaults.textButtonColors(
                    color = Color(0x28FF596A),
                    textColor = Color(0xFFFF596A),
                ),
                onClick = {
                    isSubmitting = true
                    scope.launch {
                        store.deleteFriend(userId = userId, block = blockUser)
                            .onSuccess {
                                onDeleted()
                                onDismiss()
                            }
                            .onFailure { err ->
                                store.emitLocalToast(err.message ?: "删除好友失败")
                            }
                        isSubmitting = false
                    }
                },
            )
        },
    ) {
        Text(
            text = "确定要将「$displayName」从好友列表中删除吗？删除后将同时移除本地好友与对应私聊会话。",
            fontSize = 13.sp,
            color = liuli.onGlass,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(liuli.surfaceCardSubtle)
                .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                .clickable(enabled = !isSubmitting) { blockUser = !blockUser }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = "同时拉黑该用户",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlass,
                )
                Text(
                    text = "拉黑后不再接收对方消息与好友申请",
                    fontSize = 11.5.sp,
                    color = liuli.onGlassSecondary,
                )
            }
            Switch(
                checked = blockUser,
                onCheckedChange = { if (!isSubmitting) blockUser = it },
                enabled = !isSubmitting,
            )
        }
    }
}

@Composable
fun InviteFriendsToGroupDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val normalizedRoomId = remember(roomId) { if (roomId > 0L) -roomId else roomId }
    val rawGroupId = abs(normalizedRoomId)
    val selfUin = store.selfAccount?.uin ?: 0L

    LaunchedEffect(normalizedRoomId, store.isBridgeConnected) {
        if (store.isBridgeConnected) {
            store.loadGroupMembersIfNeeded(normalizedRoomId)
        }
    }

    var query by remember(normalizedRoomId) { mutableStateOf("") }
    var selectedFriendIds by remember(normalizedRoomId) { mutableStateOf<Set<Long>>(emptySet()) }
    var isSubmitting by remember { mutableStateOf(false) }

    val existingMemberIds = remember(store.groupMembersByRoom[normalizedRoomId]) {
        store.groupMembersByRoom[normalizedRoomId].orEmpty().map { it.userId }.toSet()
    }
    val totalFriendCount = remember(store.contacts, selfUin) {
        store.contacts.count { !it.isGroup && it.id > 0L && it.id != selfUin }
    }
    val invitableFriends = remember(store.contacts, existingMemberIds, selfUin, query) {
        SocialActionPolicy.filterInvitableFriends(
            contacts = store.contacts,
            existingMemberIds = existingMemberIds,
            selfUin = selfUin,
            query = query,
        )
    }

    DesktopModalDialog(
        title = "邀请好友进群",
        subtitle = "群「$groupName」（群号 $rawGroupId）· 可邀请 ${invitableFriends.size} 位好友",
        onDismiss = { if (!isSubmitting) onDismiss() },
        width = 500.dp,
        maxHeight = 620.dp,
        footer = {
            Text(
                text = if (selectedFriendIds.isEmpty()) "请选择要邀请的好友" else "已选 ${selectedFriendIds.size} 位好友",
                fontSize = 12.sp,
                color = liuli.onGlassSecondary,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = "取消",
                enabled = !isSubmitting,
                onClick = onDismiss,
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                text = if (isSubmitting) "邀请中…" else "发送邀请",
                enabled = !isSubmitting && selectedFriendIds.isNotEmpty() && store.isBridgeConnected,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    isSubmitting = true
                    val targets = selectedFriendIds.toList()
                    scope.launch {
                        store.inviteFriendsToGroup(normalizedRoomId, targets)
                            .onSuccess { batch ->
                                if (batch.hasAnySuccess || batch.failedByUserId.isEmpty()) {
                                    onDismiss()
                                }
                            }
                            .onFailure { err ->
                                store.emitLocalToast(err.message ?: "邀请好友进群失败")
                            }
                        isSubmitting = false
                    }
                },
            )
        },
    ) {
        DesktopSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "搜索好友备注 / 昵称 / 拼音 / QQ",
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (invitableFriends.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(200.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when {
                        totalFriendCount == 0 -> "暂无可邀请的好友"
                        query.isNotBlank() -> "没有匹配的可邀请好友"
                        else -> "你的好友均已在该群聊中"
                    },
                    fontSize = 13.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        } else {
            val listState = rememberLazyListState()
            Box(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    items(invitableFriends, key = { it.id }, contentType = { "invitable_friend" }) { friend ->
                        val selected = friend.id in selectedFriendIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) liuli.brand.copy(alpha = 0.14f)
                                    else liuli.surfaceCardSubtle,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) liuli.brand.copy(alpha = 0.45f) else liuli.hairline,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable(enabled = !isSubmitting) {
                                    selectedFriendIds = if (selected) {
                                        selectedFriendIds - friend.id
                                    } else {
                                        selectedFriendIds + friend.id
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) liuli.brand else Color.Transparent)
                                    .border(
                                        width = 1.5.dp,
                                        color = if (selected) liuli.brand else liuli.onGlassSecondary.copy(alpha = 0.45f),
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Text(
                                        text = "✓",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = liuli.onBrand,
                                    )
                                }
                            }
                            ChatAvatar(
                                id = friend.id,
                                name = friend.name,
                                isGroup = false,
                                size = 34.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = friend.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "QQ ${friend.id}",
                                    fontSize = 11.sp,
                                    color = liuli.onGlassSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                DesktopVerticalScrollbarOverlay(listState = listState)
            }
        }
    }
}

@Composable
fun InviteFriendToGroupPickerDialog(
    userId: Long,
    displayName: String,
    store: AppStore,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    var query by remember(userId) { mutableStateOf("") }
    var submittingRoomId by remember { mutableStateOf<Long?>(null) }

    val candidateGroups = remember(store.contacts, store.rooms, userId, store.groupMembersByRoom, query) {
        SocialActionPolicy.filterInvitableGroups(
            contacts = store.contacts,
            rooms = store.rooms,
            targetUserId = userId,
            groupMembersByRoom = store.groupMembersByRoom,
            query = query,
        )
    }

    DesktopModalDialog(
        title = "邀请「$displayName」进群",
        subtitle = "选择目标群聊（QQ $userId）",
        onDismiss = { if (submittingRoomId == null) onDismiss() },
        width = 480.dp,
        maxHeight = 600.dp,
        footer = {
            TextButton(
                text = "关闭",
                enabled = submittingRoomId == null,
                onClick = onDismiss,
            )
        },
    ) {
        DesktopSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "搜索群名称 / 群备注 / 群号",
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (candidateGroups.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(180.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (query.isBlank()) "暂无可邀请的群聊" else "没有匹配的群聊",
                    fontSize = 13.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        } else {
            val listState = rememberLazyListState()
            Box(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    items(candidateGroups, key = { it.first.id }, contentType = { "candidate_group" }) { (group, alreadyInGroup) ->
                        val busyThis = submittingRoomId == group.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(liuli.surfaceCardSubtle)
                                .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                                .clickable(enabled = !alreadyInGroup && submittingRoomId == null && store.isBridgeConnected) {
                                    submittingRoomId = group.id
                                    scope.launch {
                                        store.inviteFriendsToGroup(group.id, listOf(userId))
                                            .onSuccess { batch ->
                                                if (batch.hasAnySuccess) {
                                                    onDismiss()
                                                }
                                            }
                                            .onFailure { err ->
                                                store.emitLocalToast(err.message ?: "邀请进群失败")
                                            }
                                        submittingRoomId = null
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ChatAvatar(
                                id = group.id,
                                name = group.name,
                                isGroup = true,
                                size = 34.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "群号 ${abs(group.id)}" + if (group.memberCount > 0) " · ${group.memberCount} 人" else "",
                                    fontSize = 11.sp,
                                    color = liuli.onGlassSecondary,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = when {
                                    alreadyInGroup -> "已在群中"
                                    busyThis -> "邀请中…"
                                    else -> "邀请"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (alreadyInGroup) liuli.onGlassSecondary else liuli.brand,
                            )
                        }
                    }
                }
                DesktopVerticalScrollbarOverlay(listState = listState)
            }
        }
    }
}
