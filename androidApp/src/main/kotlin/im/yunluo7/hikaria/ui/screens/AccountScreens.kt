// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.BridgeHealthClient
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
fun AccountContextMenu(
    anchorBoundsInRoot: Rect?,
    registry: AccountRegistryState,
    onSwitchAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
    onManageAccounts: () -> Unit,
    onDismiss: () -> Unit,
) {
    var displayedBounds by remember { mutableStateOf<Rect?>(null) }

    BackHandler(enabled = anchorBoundsInRoot != null) {
        onDismiss()
    }

    val scrimAlpha = remember { Animatable(0f) }
    val menuProgress = remember { Animatable(0f) }

    LaunchedEffect(anchorBoundsInRoot) {
        if (anchorBoundsInRoot != null) {
            val shouldReset = displayedBounds == null
            displayedBounds = anchorBoundsInRoot
            if (shouldReset) {
                scrimAlpha.snapTo(0f)
                menuProgress.snapTo(0f)
            }
            coroutineScope {
                launch { scrimAlpha.animateTo(1f, tween(150)) }
                launch {
                    menuProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 500f),
                    )
                }
            }
        } else if (displayedBounds != null) {
            coroutineScope {
                launch { scrimAlpha.animateTo(0f, tween(120)) }
                launch { menuProgress.animateTo(0f, tween(110)) }
            }
            displayedBounds = null
        }
    }

    val currentBounds = displayedBounds ?: return
    val density = LocalDensity.current
    val dir = remember {
        object {
            var menuAbove = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (0.14f * scrimAlpha.value).coerceIn(0f, 0.14f)))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = { if (anchorBoundsInRoot != null) onDismiss() },
            ),
    ) {
        var overlayBoundsInRoot by remember { mutableStateOf(Rect.Zero) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .onGloballyPositioned { coords ->
                    overlayBoundsInRoot = coords.boundsInRoot()
                },
        ) {
            val marginPx = with(density) { 8.dp.roundToPx() }
            val sidePadPx = with(density) { 12.dp.roundToPx() }
            val gapPx = with(density) { 8.dp.roundToPx() }
            val menuTravelPx = with(density) { 14.dp.toPx() }
            val menuShape = RoundedCornerShape(16.dp)

            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    val menuScrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .width(224.dp)
                            .graphicsLayer {
                                val p = menuProgress.value.coerceAtLeast(0f)
                                val sign = if (dir.menuAbove) 1f else -1f
                                scaleX = 0.78f + 0.22f * p
                                scaleY = 0.58f + 0.42f * p
                                translationY = (1f - p) * menuTravelPx * sign
                                alpha = (p * 1.4f).coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(0.88f, if (dir.menuAbove) 1f else 0f)
                            }
                            .dropShadow(
                                shape = menuShape,
                                shadow = Shadow(radius = 16.dp, color = Color.Black, alpha = 0.24f),
                            )
                            .clip(menuShape)
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .border(0.5.dp, MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.65f), menuShape)
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = {},
                            )
                            .verticalScrollbar(menuScrollState, compact = true)
                            .verticalScroll(menuScrollState)
                            .padding(vertical = 4.dp),
                    ) {
                        registry.accounts.forEach { profile ->
                            val isActive = profile.id == registry.activeId
                            val suffix = if (profile.uin > 0L && profile.label.isNotBlank()) " (${profile.uin})" else ""
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clickable {
                                        if (anchorBoundsInRoot != null) {
                                            onDismiss()
                                            if (!isActive) onSwitchAccount(profile.id)
                                        }
                                    }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier.size(22.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (profile.uin > 0L) {
                                        ChatAvatar(
                                            id = profile.uin,
                                            name = profile.displayName,
                                            isGroup = false,
                                            size = 22.dp,
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = profile.displayName.take(1).uppercase(),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MiuixTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "${profile.displayName}$suffix",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isActive) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = MiuixIcons.Ok,
                                        contentDescription = "当前账号",
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f)),
                        )

                        AccountMenuActionRow(
                            icon = MiuixIcons.Add,
                            label = "添加账号…",
                            onClick = {
                                if (anchorBoundsInRoot != null) {
                                    onDismiss()
                                    onAddAccount()
                                }
                            },
                        )
                        AccountMenuActionRow(
                            icon = MiuixIcons.Settings,
                            label = "管理账号…",
                            onClick = {
                                if (anchorBoundsInRoot != null) {
                                    onDismiss()
                                    onManageAccounts()
                                }
                            },
                        )
                    }
                },
            ) { measurables, constraints ->
                val maxMenuH = (constraints.maxHeight - marginPx * 2).coerceAtLeast(1)
                val loose = Constraints(
                    minWidth = 0,
                    maxWidth = (constraints.maxWidth - sidePadPx * 2).coerceAtLeast(1),
                    minHeight = 0,
                    maxHeight = maxMenuH,
                )
                val menuPlaceable = measurables[0].measure(loose)
                val menuW = menuPlaceable.width
                val menuH = menuPlaceable.height

                val safeTop = marginPx
                val safeBottom = (constraints.maxHeight - marginPx).coerceAtLeast(safeTop)

                val anchorTop: Int
                val anchorRight: Int
                val anchorBottom: Int
                if (currentBounds.width > 0f && currentBounds.height > 0f) {
                    val hasOverlayBounds = overlayBoundsInRoot.width > 0f && overlayBoundsInRoot.height > 0f
                    val originLeft = if (hasOverlayBounds) overlayBoundsInRoot.left else 0f
                    val originTop = if (hasOverlayBounds) overlayBoundsInRoot.top else 0f
                    anchorTop = (currentBounds.top - originTop).roundToInt()
                    anchorRight = (currentBounds.right - originLeft).roundToInt()
                    anchorBottom = (currentBounds.bottom - originTop).roundToInt()
                } else {
                    anchorTop = safeTop
                    anchorRight = constraints.maxWidth - sidePadPx
                    anchorBottom = safeTop
                }

                val spaceBelow = safeBottom - anchorBottom - gapPx
                val spaceAbove = anchorTop - safeTop - gapPx

                val menuY: Int
                val isMenuAbove: Boolean
                when {
                    spaceBelow >= menuH -> {
                        menuY = anchorBottom + gapPx
                        isMenuAbove = false
                    }
                    spaceAbove >= menuH -> {
                        menuY = anchorTop - gapPx - menuH
                        isMenuAbove = true
                    }
                    spaceBelow >= spaceAbove -> {
                        menuY = (anchorBottom + gapPx).coerceIn(safeTop, (safeBottom - menuH).coerceAtLeast(safeTop))
                        isMenuAbove = false
                    }
                    else -> {
                        menuY = (anchorTop - gapPx - menuH).coerceIn(safeTop, (safeBottom - menuH).coerceAtLeast(safeTop))
                        isMenuAbove = true
                    }
                }
                dir.menuAbove = isMenuAbove

                val maxX = (constraints.maxWidth - menuW - sidePadPx).coerceAtLeast(sidePadPx)
                val menuX = (anchorRight - menuW).coerceIn(sidePadPx, maxX)

                layout(constraints.maxWidth, constraints.maxHeight) {
                    menuPlaceable.placeRelative(menuX, menuY)
                }
            }
        }
    }
}

@Composable
private fun AccountMenuActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Normal,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun AddAccountDialog(
    onDismiss: () -> Unit,
    onAdd: (serverUrl: String, privateKey: String, label: String) -> Unit,
) {
    var labelInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf(BridgeConfig.DEFAULT_BRIDGE_URL) }
    var keyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val normalizedKey = remember(keyInput) { Ed25519Auth.normalizePrivateKeyHex(keyInput) }
    val derivedPub = remember(normalizedKey) {
        if (Ed25519Auth.isValidPrivateKeyHex(normalizedKey)) {
            Ed25519Auth.derivePublicKeyHex(normalizedKey)
        } else {
            ""
        }
    }

    CenteredDialog(
        show = true,
        title = "添加账号",
        summary = "每个账号将使用独立的本地存储与 Bifröst 凭证",
        onDismissRequest = onDismiss,
        scrollableBody = true,
        footer = {
            TextButton(text = "取消", onClick = onDismiss)
            TextButton(
                text = "添加并切换",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    val rawUrl = urlInput.trim()
                    val normalizedUrl = BridgeHealthClient.normalizeServerUrl(rawUrl)
                    val cleanKey = normalizedKey
                    when {
                        rawUrl.isEmpty() -> errorText = "请输入 Bifröst 服务器地址"
                        normalizedUrl == null -> errorText = "Bifröst 服务器地址格式无效"
                        cleanKey.isNotEmpty() && !Ed25519Auth.isValidPrivateKeyHex(cleanKey) -> {
                            errorText = "私钥格式无效，请输入 64 位十六进制 Ed25519 私钥"
                        }
                        else -> onAdd(normalizedUrl, cleanKey, labelInput)
                    }
                },
            )
        },
    ) {
        TextField(
            value = labelInput,
            onValueChange = {
                labelInput = it
                errorText = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = "账号备注名（可选，如 小号）",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(10.dp))
        TextField(
            value = urlInput,
            onValueChange = {
                urlInput = it
                errorText = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = "Bifröst 服务器地址 (http/https)",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(10.dp))
        TextField(
            value = keyInput,
            onValueChange = {
                keyInput = it
                errorText = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = "Ed25519 私钥（64 位 hex，可留空）",
            useLabelAsPlaceholder = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (showKey) "隐藏私钥" else "显示私钥",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { showKey = !showKey }
                    .padding(vertical = 2.dp, horizontal = 4.dp),
            )
            if (derivedPub.isNotBlank()) {
                Text(
                    text = "公钥：${derivedPub.take(10)}…",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        if (errorText != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = errorText.orEmpty(),
                fontSize = 12.sp,
                color = Color(0xFFE53935),
            )
        }
    }
}
