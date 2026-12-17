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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.UserProfile
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.SocialActionPolicy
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
    val context = LocalContext.current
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

    CenteredDialog(
        show = true,
        title = "添加好友",
        summary = if (lockedTarget) {
            "向 ${lookedUpProfile?.primaryName?.ifBlank { initialNameHint.ifBlank { initialUserId.toString() } }}（QQ $initialUserId）发送好友申请"
        } else {
            "输入 QQ 号查询用户并发送好友验证申请"
        },
        onDismissRequest = { if (!isSubmitting) onDismiss() },
    ) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScrollbar(scrollState, compact = true)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!lockedTarget) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextField(
                        value = qqInput,
                        onValueChange = { raw ->
                            qqInput = raw.filter { it.isDigit() }.take(13)
                            errorMessage = null
                            if (lookedUpProfile?.userId?.toString() != qqInput) {
                                lookedUpProfile = null
                                selectedSourceGroupId = 0L
                            }
                        },
                        modifier = Modifier.weight(1f),
                        label = "输入对方 QQ 号",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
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
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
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
                            color = MiuixTheme.colorScheme.onSurface,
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
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (preview.signature.isNotBlank()) {
                            Text(
                                text = preview.signature,
                                fontSize = 11.5.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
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
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = statusTag,
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.primary,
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
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val directSelected = selectedSourceGroupId == 0L
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (directSelected) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.surfaceContainerHigh,
                                )
                                .clickable { selectedSourceGroupId = 0L }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "QQ 号直接添加",
                                fontSize = 11.5.sp,
                                color = if (directSelected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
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
                                    .background(
                                        if (selected) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.surfaceContainerHigh,
                                    )
                                    .clickable { selectedSourceGroupId = gid }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "通过群「$gName」",
                                    fontSize = 11.5.sp,
                                    color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            TextField(
                value = commentInput,
                onValueChange = { commentInput = it.take(SocialActionPolicy.MAX_VERIFY_COMMENT_LENGTH) },
                modifier = Modifier.fillMaxWidth(),
                label = "验证附言（可选，最多 ${SocialActionPolicy.MAX_VERIFY_COMMENT_LENGTH} 字）",
                useLabelAsPlaceholder = true,
                singleLine = false,
            )

            errorMessage?.let { msg ->
                Text(
                    text = msg,
                    fontSize = 12.sp,
                    color = Color(0xFFFF596A),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                            isSubmitting = false
                        }
                    },
                )
            }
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var blockUser by remember(userId) { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    CenteredDialog(
        show = true,
        title = "删除好友？",
        summary = "确定要将「$displayName」（QQ $userId）从好友列表中删除吗？删除后将同时移出好友列表与私聊会话。",
        onDismissRequest = { if (!isSubmitting) onDismiss() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                .clickable(enabled = !isSubmitting) { blockUser = !blockUser }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = "同时拉黑该用户",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = "拉黑后不再接收对方消息与好友申请",
                    fontSize = 11.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
            GlassSwitch(
                checked = blockUser,
                onCheckedChange = { if (!isSubmitting) blockUser = it },
                enabled = !isSubmitting,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
                                Toast.makeText(
                                    context,
                                    err.message ?: "删除好友失败",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        isSubmitting = false
                    }
                },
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
    val context = LocalContext.current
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

    CenteredDialog(
        show = true,
        title = "邀请好友进群",
        summary = "群「$groupName」（群号 $rawGroupId）· 可邀请 ${invitableFriends.size} 位好友",
        onDismissRequest = { if (!isSubmitting) onDismiss() },
    ) {
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = "搜索好友备注 / 昵称 / 拼音 / QQ",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (invitableFriends.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when {
                        totalFriendCount == 0 -> "暂无可邀请的好友"
                        query.isNotBlank() -> "没有匹配的可邀请好友"
                        else -> "你的好友均已在该群聊中"
                    },
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
        } else {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScrollbar(listState, compact = true),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(invitableFriends, key = { it.id }) { friend ->
                    val selected = friend.id in selectedFriendIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else MiuixTheme.colorScheme.surfaceContainerHigh,
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else Color.Transparent,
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
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MiuixTheme.colorScheme.primary
                                    else Color.Transparent,
                                )
                                .border(
                                    width = 1.5.dp,
                                    color = if (selected) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.45f),
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Text(
                                    text = "✓",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MiuixTheme.colorScheme.onPrimary,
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
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "QQ ${friend.id}",
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (selectedFriendIds.isEmpty()) "请选择要邀请的好友" else "已选 ${selectedFriendIds.size} 位好友",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    text = "取消",
                    enabled = !isSubmitting,
                    onClick = onDismiss,
                )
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
                                    Toast.makeText(
                                        context,
                                        err.message ?: "邀请好友进群失败",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            isSubmitting = false
                        }
                    },
                )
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
    val context = LocalContext.current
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

    CenteredDialog(
        show = true,
        title = "邀请「$displayName」进群",
        summary = "选择要邀请加入的群聊（QQ $userId）",
        onDismissRequest = { if (submittingRoomId == null) onDismiss() },
    ) {
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = "搜索群名称 / 群备注 / 群号",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (candidateGroups.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(150.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (query.isBlank()) "暂无可邀请的群聊" else "没有匹配的群聊",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
        } else {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScrollbar(listState, compact = true),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(candidateGroups, key = { it.first.id }) { (group, alreadyInGroup) ->
                    val busyThis = submittingRoomId == group.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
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
                                            Toast.makeText(
                                                context,
                                                err.message ?: "邀请进群失败",
                                                Toast.LENGTH_SHORT,
                                            ).show()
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
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "群号 ${abs(group.id)}" + if (group.memberCount > 0) " · ${group.memberCount} 人" else "",
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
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
                            color = if (alreadyInGroup) MiuixTheme.colorScheme.onBackgroundVariant
                            else MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                text = "关闭",
                enabled = submittingRoomId == null,
                onClick = onDismiss,
            )
        }
    }
}
