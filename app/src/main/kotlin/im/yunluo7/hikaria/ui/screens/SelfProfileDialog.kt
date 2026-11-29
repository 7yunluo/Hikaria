// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.QqWebAppTarget
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SelfProfileDialog(
    store: AppStore,
    account: OnlineAccountInfo,
    onOpenWebApp: ((QqWebAppTarget) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val initialProfile = store.selfProfile
    var nickInput by remember(account.uin) {
        mutableStateOf(initialProfile?.nickname?.ifBlank { account.nick } ?: account.nick)
    }
    var sigInput by remember(account.uin) {
        mutableStateOf(initialProfile?.signature ?: "")
    }
    var syncedNick by remember(account.uin) { mutableStateOf(nickInput) }
    var syncedSig by remember(account.uin) { mutableStateOf(sigInput) }
    var pendingAvatarUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(account.uin) {
        store.loadSelfProfile()
    }

    LaunchedEffect(store.selfProfile) {
        val loaded = store.selfProfile ?: return@LaunchedEffect
        if (nickInput == syncedNick && loaded.nickname.isNotBlank()) {
            nickInput = loaded.nickname
            syncedNick = loaded.nickname
        }
        if (sigInput == syncedSig) {
            sigInput = loaded.signature
            syncedSig = loaded.signature
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pendingAvatarUri = uri
        }
    }

    val busy = store.isUpdatingSelfProfile || store.isUpdatingSelfAvatar

    CenteredDialog(
        show = true,
        title = "个人资料",
        summary = "QQ ${account.uin}",
        onDismissRequest = { if (!busy) onDismiss() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = !store.isUpdatingSelfAvatar) {
                        avatarPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
            ) {
                ChatAvatar(
                    id = account.uin,
                    name = nickInput.ifBlank { account.nick },
                    isGroup = false,
                    size = 76.dp,
                )
            }
            Text(
                text = if (store.isUpdatingSelfAvatar) "正在上传头像…" else "点击更换头像",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.primary,
            )
        }

        TextField(
            value = nickInput,
            onValueChange = { nickInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = "昵称",
            useLabelAsPlaceholder = true,
            singleLine = true,
            enabled = !busy,
        )
        Spacer(modifier = Modifier.height(10.dp))
        TextField(
            value = sigInput,
            onValueChange = { sigInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = if (store.isLoadingSelfProfile && store.selfProfile == null) "个性签名（加载中…）" else "个性签名",
            useLabelAsPlaceholder = true,
            singleLine = false,
            maxLines = 3,
            enabled = !busy,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            if (onOpenWebApp != null && account.uin > 0L) {
                TextButton(
                    text = "QQ 空间",
                    enabled = !busy,
                    onClick = { onOpenWebApp(QqWebAppCatalog.qzoneUser(account.uin, "我的 QQ 空间")) },
                )
                Spacer(modifier = Modifier.weight(1f))
            }
            TextButton(
                text = "取消",
                enabled = !busy,
                onClick = onDismiss,
            )
            TextButton(
                text = if (store.isUpdatingSelfProfile) "保存中…" else "保存",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = !busy && nickInput.trim().isNotEmpty(),
                onClick = {
                    store.updateSelfProfile(nickInput, sigInput) { ok ->
                        if (ok) onDismiss()
                    }
                },
            )
        }
    }

    val cropUri = pendingAvatarUri
    if (cropUri != null) {
        AvatarCropDialog(
            uri = cropUri,
            onDismiss = { pendingAvatarUri = null },
            onConfirm = { croppedBytes ->
                pendingAvatarUri = null
                store.updateSelfAvatarBytes(croppedBytes)
            },
        )
    }
}
