// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.BridgeHealthClient
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme

fun buildAccountContextMenuItems(
    registry: AccountRegistryState,
    onSwitchAccount: (String) -> Unit,
    onOpenAddAccount: () -> Unit,
    onOpenManageAccounts: () -> Unit,
): List<LiuliContextMenuItem> = buildList {
    registry.accounts.forEach { profile ->
        val active = profile.id == registry.activeId
        val suffix = if (profile.uin > 0L && profile.label.isNotBlank()) " (${profile.uin})" else ""
        add(
            LiuliContextMenuItem(
                label = "${profile.displayName}$suffix",
                isSelected = active,
                leadingContent = {
                    if (profile.uin > 0L) {
                        ChatAvatar(
                            id = profile.uin,
                            name = profile.displayName,
                            isGroup = false,
                            size = 20.dp,
                        )
                    } else {
                        val liuli = LocalLiuliPalette.current
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(liuli.brand.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = profile.displayName.take(1).uppercase(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = liuli.brand,
                            )
                        }
                    }
                },
            ) {
                if (!active) onSwitchAccount(profile.id)
            },
        )
    }
    add(
        LiuliContextMenuItem(
            label = "添加账号…",
            icon = MiuixIcons.Add,
            dividerBefore = true,
        ) { onOpenAddAccount() },
    )
    add(
        LiuliContextMenuItem(
            label = "管理账号…",
            icon = MiuixIcons.Settings,
        ) { onOpenManageAccounts() },
    )
}

@Composable
fun AddAccountDialog(
    onDismiss: () -> Unit,
    onAdd: (serverUrl: String, privateKey: String, label: String) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var label by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf(BridgeConfig.DEFAULT_BRIDGE_URL) }
    var privateKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val normalizedKey = remember(privateKey) { Ed25519Auth.normalizePrivateKeyHex(privateKey) }
    val derivedPub = remember(normalizedKey) {
        if (Ed25519Auth.isValidPrivateKeyHex(normalizedKey)) {
            Ed25519Auth.derivePublicKeyHex(normalizedKey)
        } else {
            ""
        }
    }

    DesktopModalDialog(
        title = "添加账号",
        subtitle = "为新的 Bifröst 账号创建独立存储与偏好配置",
        onDismiss = onDismiss,
        width = 460.dp,
        footer = {
            TextButton(
                text = "取消",
                onClick = onDismiss,
                cornerRadius = 10.dp,
                minHeight = 34.dp,
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                textStyle = MiuixTheme.textStyles.button,
            )
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                text = "添加并切换",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                cornerRadius = 10.dp,
                minHeight = 34.dp,
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                textStyle = MiuixTheme.textStyles.button,
                onClick = {
                    val rawUrl = serverUrl.trim()
                    val normalizedUrl = BridgeHealthClient.normalizeServerUrl(rawUrl)
                    val cleanKey = normalizedKey
                    when {
                        rawUrl.isEmpty() -> errorText = "请输入 Bifröst 服务器地址"
                        normalizedUrl == null -> errorText = "Bifröst 服务器地址格式无效"
                        cleanKey.isNotEmpty() && !Ed25519Auth.isValidPrivateKeyHex(cleanKey) -> {
                            errorText = "私钥格式无效，请输入 64 位十六进制 Ed25519 私钥（或留空稍后配置）"
                        }
                        else -> onAdd(normalizedUrl, cleanKey, label)
                    }
                },
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DesktopCompactTextField(
                value = label,
                onValueChange = {
                    label = it
                    errorText = null
                },
                placeholder = "账号备注名（可选，如 小号）",
                modifier = Modifier.fillMaxWidth(),
            )
            DesktopCompactTextField(
                value = serverUrl,
                onValueChange = {
                    serverUrl = it
                    errorText = null
                },
                placeholder = "Bifröst 地址 (http/https)",
                modifier = Modifier.fillMaxWidth(),
            )
            DesktopCompactTextField(
                value = privateKey,
                onValueChange = {
                    privateKey = it
                    errorText = null
                },
                placeholder = "Ed25519 私钥（64 位 Hex，可留空）",
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (showKey) "隐藏私钥" else "显示私钥",
                    fontSize = 12.sp,
                    color = liuli.brand,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { showKey = !showKey }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
                if (derivedPub.isNotBlank()) {
                    Text(
                        text = "公钥：${derivedPub.take(12)}…",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (errorText != null) {
                Text(
                    text = errorText.orEmpty(),
                    fontSize = 12.sp,
                    color = androidx.compose.ui.graphics.Color(0xFFE53935),
                )
            }
        }
    }
}
