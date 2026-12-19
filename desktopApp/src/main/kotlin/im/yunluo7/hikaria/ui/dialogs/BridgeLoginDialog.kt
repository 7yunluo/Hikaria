// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.BridgeProtocolCatalog
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import kotlinx.coroutines.delay
import org.jetbrains.skia.Image as SkiaImage
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Base64

@Composable
fun BridgeLoginDialog(
    state: BridgeSessionState.NeedSetup,
    onDismiss: () -> Unit,
    onSubmitLogin: (BridgeLoginForm) -> Unit,
    onConfirmQrScanned: () -> Unit,
    onSendSmsCode: () -> Unit,
    onSubmitSms: (String) -> Unit,
    onCompleteNtVerify: () -> Unit,
    onCompleteDeviceVerify: () -> Unit,
    onSubmitSliderTicket: (String) -> Unit,
    onCancelSliderChallenge: () -> Unit,
    onRandomDevice: (String) -> Unit,
    onToast: (String) -> Unit = {},
) {
    val saved = state.savedForm
    var uin by remember(saved.username) { mutableStateOf(saved.username) }
    var password by remember(saved.password) { mutableStateOf(saved.password) }
    val initialProtocol = if (saved.protocol == 0) 64 else saved.protocol
    var protocol by remember(saved.protocol) { mutableIntStateOf(initialProtocol) }
    var selectedCategoryId by remember(saved.protocol) {
        mutableStateOf(BridgeProtocolCatalog.resolveSelection(initialProtocol).category.id)
    }
    var customProtocolText by remember(saved.protocol) {
        mutableStateOf(initialProtocol.toString())
    }
    var signApiAddress by remember(saved.signAPIAddress) { mutableStateOf(saved.signAPIAddress.orEmpty()) }
    var signApiKey by remember(saved.signAPIKey) { mutableStateOf(saved.signAPIKey.orEmpty()) }
    var apkInfoText by remember(saved.apkInfo) { mutableStateOf(saved.apkInfo.orEmpty()) }
    var autologin by remember(saved.autologin) { mutableStateOf(saved.autologin) }
    var useNT by remember(saved.useNT) { mutableStateOf(saved.useNT) }
    var forceAlgoT544 by remember(saved.forceAlgoT544) { mutableStateOf(saved.forceAlgoT544 == true) }
    var forceWt by remember(saved.forceWt) { mutableStateOf(saved.forceWt == true) }
    var showAdvanced by remember(saved.forceAlgoT544, saved.forceWt, saved.useNT) {
        mutableStateOf(saved.forceAlgoT544 == true || saved.forceWt == true || !saved.useNT)
    }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showVersionPicker by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    var loginTabIndex by remember {
        mutableIntStateOf(if (saved.password.isNotBlank() && state.qrCodeBase64 == null) 1 else 0)
    }
    var smsCode by remember { mutableStateOf("") }
    var smsCountdown by remember { mutableIntStateOf(0) }
    var sliderTicket by remember { mutableStateOf("") }

    LaunchedEffect(smsCountdown) {
        if (smsCountdown > 0) {
            delay(1000L)
            smsCountdown--
        }
    }

    LaunchedEffect(state.qrCodeBase64) {
        if (!state.qrCodeBase64.isNullOrBlank()) {
            loginTabIndex = 0
        }
    }

    val selectedCategory = remember(selectedCategoryId) {
        BridgeProtocolCatalog.categories.firstOrNull { it.id == selectedCategoryId }
            ?: BridgeProtocolCatalog.CUSTOM_CATEGORY
    }
    val selectedOption = remember(selectedCategory, protocol) {
        selectedCategory.protocols.firstOrNull { it.code == protocol }
    }
    val isCustomCategory = selectedCategory.id == BridgeProtocolCatalog.CUSTOM_CATEGORY.id

    val smsChallenge = state.smsChallenge
    val sliderChallenge = state.sliderChallenge
    val deviceChallenge = state.deviceVerifyChallenge

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(min = 400.dp, max = 480.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                .padding(20.dp),
        ) {
            Text(
                text = if (state.disableIdLogin) "初始化 Bridge 协议端" else "登录 Bridge QQ",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when {
                    sliderChallenge != null -> "需要进行滑块安全验证"
                    deviceChallenge != null -> "需要进行设备锁安全验证"
                    smsChallenge != null -> "需要进行安全验证以继续登录"
                    state.disableIdLogin -> "当前 Bridge 使用外部协议后端（Milky / OneBot），无需输入 QQ 号或密码"
                    loginTabIndex == 0 -> "输入 QQ 号后获取二维码，支持保存 PNG 后用手机 QQ 扫码"
                    else -> "使用 QQ 号与密码登录（如遇风控将自动弹出验证）"
                },
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(modifier = Modifier.height(14.dp))

            val formScrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(formScrollState),
                ) {
                when {
                    sliderChallenge != null -> {
                        Text(
                            text = "请在浏览器中打开滑块验证链接，完成后粘贴返回的 ticket（或关闭重试）。",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            text = "在浏览器打开滑块验证",
                            onClick = { DesktopPlatform.openUrlInBrowser(sliderChallenge.url) },
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        DesktopCompactTextField(
                            value = sliderTicket,
                            onValueChange = { sliderTicket = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "滑块 Ticket",
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            TextButton(text = "取消", onClick = onCancelSliderChallenge)
                            TextButton(
                                text = "提交 Ticket",
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = { onSubmitSliderTicket(sliderTicket) },
                            )
                        }
                    }

                    deviceChallenge != null -> {
                        Text(
                            text = "当前设备需要安全验证，请在浏览器打开验证页面完成确认后继续登录。",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextButton(
                                text = "打开验证页面",
                                onClick = { DesktopPlatform.openUrlInBrowser(deviceChallenge.url) },
                            )
                            TextButton(
                                text = "已完成验证，继续登录",
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = onCompleteDeviceVerify,
                            )
                        }
                    }

                    smsChallenge != null -> {
                        if (smsChallenge.isNtVerify) {
                            Text(
                                text = "当前登录需要完成 QQ 安全验证，请在浏览器打开验证页面完成后点击继续。",
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TextButton(
                                    text = "打开验证页面",
                                    onClick = { DesktopPlatform.openUrlInBrowser(smsChallenge.url) },
                                )
                                TextButton(
                                    text = "已完成验证，继续登录",
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    onClick = onCompleteNtVerify,
                                )
                            }
                        } else {
                            if (smsChallenge.phone.isNotBlank()) {
                                Text(
                                    text = "绑定手机号：${smsChallenge.phone}",
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                            DesktopCompactTextField(
                                value = smsCode,
                                onValueChange = { smsCode = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = "输入短信验证码",
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TextButton(
                                    text = if (smsCountdown > 0) "重新发送 (${smsCountdown}s)" else "发送短信验证码",
                                    onClick = {
                                        if (smsCountdown == 0) {
                                            smsCountdown = 60
                                            onSendSmsCode()
                                        }
                                    },
                                )
                                if (smsChallenge.url.isNotBlank()) {
                                    TextButton(
                                        text = "网页验证",
                                        onClick = { DesktopPlatform.openUrlInBrowser(smsChallenge.url) },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(
                                    text = "提交验证码",
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    onClick = { onSubmitSms(smsCode) },
                                )
                            }
                        }
                    }

                    state.disableIdLogin -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.surface)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "当前 Bridge 托管外部协议端（Milky / OneBot）。点击下方「初始化并连接协议端」即可建立连接并同步会话数据。",
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            if (state.isSubmitting) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MediaLoadingSpinner(
                                        size = 20.dp,
                                        strokeWidth = 2.dp,
                                        showBackdrop = false,
                                        ringColor = MiuixTheme.colorScheme.primary,
                                        trackColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.2f),
                                    )
                                    Text(
                                        text = "正在连接协议端…",
                                        fontSize = 12.5.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        DesktopSegmentedSelector(
                            options = listOf("扫码登录（推荐）", "密码登录"),
                            selectedIndex = loginTabIndex,
                            onSelect = {
                                loginTabIndex = it
                                localError = null
                            },
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        DesktopCompactTextField(
                            value = uin,
                            onValueChange = {
                                uin = it
                                localError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "QQ 号",
                        )

                        if (loginTabIndex == 1) {
                            Spacer(modifier = Modifier.height(10.dp))
                            DesktopCompactTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    localError = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = "QQ 密码",
                                visualTransformation = PasswordVisualTransformation(),
                            )
                        }

                        val qrBase64 = state.qrCodeBase64?.takeIf { it.isNotBlank() }
                        if (loginTabIndex == 0 && (state.isSubmitting || qrBase64 != null)) {
                            Spacer(modifier = Modifier.height(12.dp))
                            if (state.isSubmitting && qrBase64 == null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MiuixTheme.colorScheme.surface)
                                        .padding(vertical = 20.dp, horizontal = 16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MediaLoadingSpinner(
                                        size = 32.dp,
                                        showBackdrop = false,
                                        ringColor = MiuixTheme.colorScheme.primary,
                                        trackColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.2f),
                                    )
                                    Text(
                                        text = "正在向 Bridge 请求登录二维码…",
                                        fontSize = 12.5.sp,
                                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                                    )
                                }
                            } else if (qrBase64 != null) {
                                val qrBytes = remember(qrBase64) { decodeDataUriBytes(qrBase64) }
                                val bitmap = remember(qrBytes) { qrBytes?.let(::bytesToImageBitmap) }
                                if (bitmap != null && qrBytes != null) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(196.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(Color.White)
                                                .padding(10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Image(
                                                bitmap = bitmap,
                                                contentDescription = "QQ 扫码登录二维码",
                                                modifier = Modifier.size(176.dp),
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "正在自动检测扫码状态（每 5 秒）",
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(
                                                text = "保存二维码",
                                                onClick = {
                                                    DesktopPlatform.saveBytesToFile(
                                                        "hikaria_qr_${System.currentTimeMillis()}.png",
                                                        qrBytes,
                                                    ).onSuccess { savedFile ->
                                                        onToast("已保存二维码至 ${savedFile.absolutePath}")
                                                    }.onFailure { err ->
                                                        if (err.message != "已取消保存") {
                                                            onToast(err.message ?: "保存二维码失败")
                                                        }
                                                    }
                                                },
                                            )
                                            TextButton(
                                                text = "已扫码确认",
                                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                                onClick = onConfirmQrScanned,
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "二维码图片解析失败，请点击下方「刷新二维码」重试",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.error,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "协议与版本",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DesktopSelectorButton(
                                label = "设备类型",
                                value = selectedCategory.label,
                                onClick = { showCategoryPicker = true },
                                modifier = Modifier.weight(1f),
                            )
                            DesktopSelectorButton(
                                label = "协议版本",
                                value = when {
                                    selectedOption != null -> "${selectedOption.label} (${selectedOption.code})"
                                    else -> "自定义 ($protocol)"
                                },
                                onClick = { showVersionPicker = true },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (isCustomCategory) {
                            Spacer(modifier = Modifier.height(8.dp))
                            DesktopCompactTextField(
                                value = customProtocolText,
                                onValueChange = { raw ->
                                    customProtocolText = raw
                                    localError = null
                                    raw.trim().toIntOrNull()?.let { parsed -> protocol = parsed }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = "自定义协议号（-1 为 Custom APK Info，或填数字如 66）",
                            )
                            if (protocol == -1) {
                                Spacer(modifier = Modifier.height(8.dp))
                                DesktopCompactTextField(
                                    value = apkInfoText,
                                    onValueChange = {
                                        apkInfoText = it
                                        localError = null
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = false,
                                    placeholder = """Custom APK Info (JSON)，如 {"id":"com.tencent.mobileqq","version":"9.3.50"}""",
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        DesktopCompactTextField(
                            value = signApiAddress,
                            onValueChange = { signApiAddress = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "签名服务器地址 (Head Sign API Address，可留空)",
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        DesktopCompactTextField(
                            value = signApiKey,
                            onValueChange = { signApiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "签名服务器 Key (Head Sign API Key，可留空)",
                        )

                        if (BridgeProtocolCatalog.likelyNeedsSignApi(protocol) && signApiAddress.isBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "提示：${BridgeProtocolCatalog.describeProtocol(protocol)} 通常需要填写签名服务器地址，否则可能禁止登录或无法发消息。",
                                fontSize = 11.5.sp,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.surface)
                                .clickable { showAdvanced = !showAdvanced }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "高级选项（自动登录 / NT / Tlv544 / WT）",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (showAdvanced) "收起" else "展开",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }

                        if (showAdvanced) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MiuixTheme.colorScheme.surface)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                DesktopSwitchRow(
                                    title = "Bridge 启动时自动登录",
                                    subtitle = "Bridge 重启后自动登录此 QQ",
                                    checked = autologin,
                                    onCheckedChange = { autologin = it },
                                )
                                DesktopSwitchRow(
                                    title = "Use NT's register",
                                    subtitle = "使用 NT 上线以支持 QQNT 新特性（推荐开启）",
                                    checked = useNT,
                                    onCheckedChange = { useNT = it },
                                )
                                DesktopSwitchRow(
                                    title = "Use 8.9.50's Tlv544",
                                    subtitle = "强制使用 8.9.50 算法计算 Tlv544",
                                    checked = forceAlgoT544,
                                    onCheckedChange = { forceAlgoT544 = it },
                                )
                                DesktopSwitchRow(
                                    title = "Force WT login",
                                    subtitle = "强制使用旧版 WT 登录",
                                    checked = forceWt,
                                    onCheckedChange = { forceWt = it },
                                )
                            }
                        }
                    }
                }

                val errMsg = localError ?: state.errorMessage?.takeIf { it.isNotBlank() }
                if (errMsg != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errMsg,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.error,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (smsChallenge == null && sliderChallenge == null && deviceChallenge == null && !state.disableIdLogin) {
                        TextButton(
                            text = "换设备",
                            onClick = { onRandomDevice(uin) },
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(text = "稍后", onClick = onDismiss)
                        if (smsChallenge == null && sliderChallenge == null && deviceChallenge == null) {
                            val actionLabel = when {
                                state.disableIdLogin -> if (state.isSubmitting) "连接中…" else "初始化并连接协议端"
                                state.isSubmitting -> "处理中…"
                                loginTabIndex == 0 && state.qrCodeBase64 != null -> "刷新二维码"
                                loginTabIndex == 0 -> "获取二维码"
                                else -> "登录"
                            }
                            TextButton(
                                text = actionLabel,
                                enabled = !state.isSubmitting,
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = {
                                    if (state.isSubmitting) return@TextButton
                                    if (state.disableIdLogin) {
                                        localError = null
                                        onSubmitLogin(saved.copy(username = "", password = ""))
                                        return@TextButton
                                    }
                                    val parsedUin = uin.trim().toLongOrNull()
                                    if (parsedUin == null || parsedUin <= 0L) {
                                        localError = "请输入有效的纯数字 QQ 号"
                                        return@TextButton
                                    }
                                    val resolvedProtocol = if (isCustomCategory) {
                                        val parsed = customProtocolText.trim().toIntOrNull()
                                        if (parsed == null) {
                                            localError = "自定义协议号必须是整数（如 -1 或 66）"
                                            return@TextButton
                                        }
                                        parsed
                                    } else {
                                        protocol
                                    }
                                    if (resolvedProtocol == -1) {
                                        val jsonErr = BridgeProtocolCatalog.validateApkInfoJson(apkInfoText)
                                        if (jsonErr != null) {
                                            localError = jsonErr
                                            return@TextButton
                                        }
                                    }
                                    if (loginTabIndex == 1 && password.isBlank()) {
                                        localError = "请输入 QQ 密码"
                                        return@TextButton
                                    }
                                    localError = null
                                    val nextPassword = if (loginTabIndex == 0) "" else password
                                    onSubmitLogin(
                                        saved.copy(
                                            username = uin.trim(),
                                            password = nextPassword,
                                            protocol = resolvedProtocol,
                                            autologin = autologin,
                                            useNT = useNT,
                                            signAPIAddress = signApiAddress.trim(),
                                            signAPIKey = signApiKey.trim(),
                                            forceAlgoT544 = forceAlgoT544,
                                            forceWt = forceWt,
                                            apkInfo = if (resolvedProtocol == -1) apkInfoText.trim() else saved.apkInfo.orEmpty(),
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(scrollState = formScrollState)
            }
        }
    }

    if (showCategoryPicker) {
        DesktopProtocolPickerDialog(
            title = "选择设备类型",
            items = BridgeProtocolCatalog.categories.map { it.id to it.label },
            selectedKey = selectedCategory.id,
            onSelect = { catId ->
                val category = BridgeProtocolCatalog.categories.firstOrNull { it.id == catId }
                    ?: return@DesktopProtocolPickerDialog
                selectedCategoryId = category.id
                protocol = category.defaultCode
                customProtocolText = category.defaultCode.toString()
                localError = null
                showCategoryPicker = false
            },
            onDismiss = { showCategoryPicker = false },
        )
    }

    if (showVersionPicker) {
        val options = remember(selectedCategory) {
            if (selectedCategory.protocols.size > 4) selectedCategory.protocols.reversed() else selectedCategory.protocols
        }
        DesktopProtocolPickerDialog(
            title = "选择协议版本 (${selectedCategory.label})",
            items = options.map { it.code.toString() to "${it.label} (${it.code})" },
            selectedKey = protocol.toString(),
            onSelect = { codeStr ->
                val code = codeStr.toIntOrNull() ?: return@DesktopProtocolPickerDialog
                protocol = code
                customProtocolText = code.toString()
                localError = null
                showVersionPicker = false
            },
            onDismiss = { showVersionPicker = false },
        )
    }
}

@Composable
private fun DesktopSelectorButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.surface)
            .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DesktopSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun DesktopProtocolPickerDialog(
    title: String,
    items: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 360.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(10.dp))
            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items.forEach { (key, label) ->
                        val selected = key == selectedKey
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else MiuixTheme.colorScheme.surface,
                                )
                                .clickable { onSelect(key) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                            )
                            if (selected) {
                                Text(
                                    text = "当前",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
                DesktopVerticalScrollbarOverlay(scrollState = scrollState)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(text = "取消", onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun DesktopSegmentedSelector(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (selected) MiuixTheme.colorScheme.primary
                        else MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun decodeDataUriBytes(dataUri: String): ByteArray? = runCatching {
    val base64Part = dataUri.substringAfter("base64,", dataUri)
    Base64.getMimeDecoder().decode(base64Part)
}.getOrNull()

private fun bytesToImageBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
    SkiaImage.makeFromEncoded(bytes).use { it.toComposeImageBitmap() }
}.getOrNull()
