// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.protocol.BridgeProtocolCatalog
import im.yunluo7.hikaria.protocol.LoginVerifyQrClient
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.components.QrCodeCanvas
import im.yunluo7.hikaria.ui.components.QrCodeEncoder
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun BridgeLoginDialog(
    state: BridgeSessionState.NeedSetup,
    onDismiss: () -> Unit,
    onSubmitLogin: (BridgeLoginForm) -> Unit,
    onConfirmQrScanned: () -> Unit,
    onSendSmsCode: () -> Unit,
    onSubmitSms: (String) -> Unit,
    onCompleteNtVerify: () -> Unit,
    onRandomDevice: (String) -> Unit,
) {
    val context = LocalContext.current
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
    var showVerifyWebUrl by remember { mutableStateOf<String?>(null) }
    var guaranteeQrUrl by remember { mutableStateOf<String?>(null) }
    var guaranteeQrLoading by remember { mutableStateOf(false) }
    var guaranteeQrError by remember { mutableStateOf<String?>(null) }
    val dialogScope = rememberCoroutineScope()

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

    LaunchedEffect(smsChallenge?.url) {
        guaranteeQrUrl = null
        guaranteeQrLoading = false
        guaranteeQrError = null
    }

    CenteredDialog(
        show = true,
        title = if (state.disableIdLogin) "初始化 Bifröst 协议端" else "登录 Bifröst QQ",
        summary = when {
            smsChallenge != null -> "需要进行安全验证以继续登录"
            state.disableIdLogin -> "当前 Bifröst 使用外部协议后端（Milky / OneBot），无需输入 QQ 号或密码"
            loginTabIndex == 0 -> "输入 QQ 号后获取二维码，支持本机保存后用 QQ 扫一扫"
            else -> "使用 QQ 号与密码登录（如遇风控将自动弹出验证）"
        },
        onDismissRequest = onDismiss,
        scrollableBody = true,
        footer = {
            if (smsChallenge == null && !state.disableIdLogin) {
                TextButton(
                    text = "换设备",
                    onClick = { onRandomDevice(uin) },
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(text = "稍后", onClick = onDismiss)
            if (smsChallenge == null) {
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
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (smsChallenge != null) {
                if (smsChallenge.isNtVerify) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "请使用手机 QQ 扫一扫下方二维码完成安全验证（建议用另一台常用设备扫码，或复制链接至 QQ 内打开），完成后点击继续。",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .size(216.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .padding(8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            QrCodeCanvas(
                                content = smsChallenge.url,
                                modifier = Modifier.size(200.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            TextButton(
                                text = "复制链接",
                                onClick = {
                                    copyTextToAndroidClipboard(context, smsChallenge.url)
                                    Toast.makeText(context, "已复制验证链接", Toast.LENGTH_SHORT).show()
                                },
                            )
                            TextButton(
                                text = "保存二维码",
                                onClick = {
                                    val bmp = renderQrContentToBitmap(smsChallenge.url)
                                    val ok = bmp != null && saveQrBitmapToGallery(context, bmp)
                                    Toast.makeText(
                                        context,
                                        if (ok) "已保存验证二维码到相册" else "保存二维码失败",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            )
                            TextButton(
                                text = "网页打开",
                                onClick = { showVerifyWebUrl = smsChallenge.url },
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            text = "已完成验证，继续登录",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = onCompleteNtVerify,
                        )
                    }
                } else if (!guaranteeQrUrl.isNullOrBlank()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "请使用手机 QQ 扫一扫下方二维码完成设备锁验证，完成后点击继续登录。",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .size(216.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .padding(8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            QrCodeCanvas(
                                content = guaranteeQrUrl.orEmpty(),
                                modifier = Modifier.size(200.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            TextButton(
                                text = "返回短信验证",
                                onClick = {
                                    guaranteeQrUrl = null
                                    guaranteeQrError = null
                                },
                            )
                            TextButton(
                                text = "已验证，继续登录",
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = onCompleteNtVerify,
                            )
                        }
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
                    TextField(
                        value = smsCode,
                        onValueChange = { smsCode = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = "输入短信验证码",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    if (!guaranteeQrError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = guaranteeQrError.orEmpty(),
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.error,
                        )
                    }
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
                                text = if (guaranteeQrLoading) "获取中…" else "扫码验证",
                                enabled = !guaranteeQrLoading,
                                onClick = {
                                    guaranteeQrLoading = true
                                    guaranteeQrError = null
                                    dialogScope.launch {
                                        val res = LoginVerifyQrClient.createGuaranteeQrCode(
                                            verifyUrl = smsChallenge.url,
                                            fallbackUin = uin,
                                        )
                                        guaranteeQrLoading = false
                                        res.onSuccess { qrUrl ->
                                            guaranteeQrUrl = qrUrl
                                        }.onFailure { err ->
                                            guaranteeQrError = "获取扫码验证二维码失败：${err.message ?: "未知错误"}"
                                        }
                                    }
                                },
                            )
                            TextButton(
                                text = "网页验证",
                                onClick = { showVerifyWebUrl = smsChallenge.url },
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
            } else if (state.disableIdLogin) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "当前 Bifröst 托管外部协议端（Milky / OneBot）。点击下方「初始化并连接协议端」即可建立连接并同步会话数据。",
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
            } else {
                SegmentedSelector(
                    options = listOf("扫码登录", "密码登录"),
                    selectedIndex = loginTabIndex,
                    onSelect = {
                        loginTabIndex = it
                        localError = null
                    },
                )
                if (loginTabIndex == 0 && selectedCategory.id != "android_watch" && selectedCategory.id != "macos") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "提示：Android / iPad 协议建议优先使用「密码登录」；扫码登录需与 Bifröst 同网络且避免相册识图。",
                        fontSize = 11.5.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                TextField(
                    value = uin,
                    onValueChange = {
                        uin = it
                        localError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = "QQ 号",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )

                if (loginTabIndex == 1) {
                    Spacer(modifier = Modifier.height(10.dp))
                    TextField(
                        value = password,
                        onValueChange = {
                            password = it
                            localError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "QQ 密码",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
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
                                text = "正在向 Bifröst 请求登录二维码…",
                                fontSize = 12.5.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    } else if (qrBase64 != null) {
                        val bitmap = remember(qrBase64) { decodeDataUriBitmap(qrBase64) }
                        if (bitmap != null) {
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
                                        bitmap = bitmap.asImageBitmap(),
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
                                        text = "保存二维码到相册",
                                        onClick = {
                                            val ok = saveQrBitmapToGallery(context, bitmap)
                                            Toast.makeText(
                                                context,
                                                if (ok) "已保存到相册，可打开 QQ 扫一扫选择相册图片" else "保存二维码失败",
                                                Toast.LENGTH_SHORT,
                                            ).show()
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
                    AndroidSelectorButton(
                        label = "设备类型",
                        value = selectedCategory.label,
                        onClick = { showCategoryPicker = true },
                        modifier = Modifier.weight(1f),
                    )
                    AndroidSelectorButton(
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
                    TextField(
                        value = customProtocolText,
                        onValueChange = { raw ->
                            customProtocolText = raw
                            localError = null
                            raw.trim().toIntOrNull()?.let { parsed -> protocol = parsed }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "自定义协议号 (-1 或数字如 66)",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    if (protocol == -1) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextField(
                            value = apkInfoText,
                            onValueChange = {
                                apkInfoText = it
                                localError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = "Custom APK Info (JSON)",
                            useLabelAsPlaceholder = true,
                            singleLine = false,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                TextField(
                    value = signApiAddress,
                    onValueChange = { signApiAddress = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "签名服务器地址 (Head Sign API Address)",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = signApiKey,
                    onValueChange = { signApiKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "签名服务器 Key (可选)",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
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
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "高级选项（自动登录 / NT / Tlv544 / WT）",
                        fontSize = 13.sp,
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
                        AndroidSwitchRow(
                            title = "Bifröst 启动时自动登录",
                            subtitle = "Bifröst 重启后自动登录此 QQ",
                            checked = autologin,
                            onCheckedChange = { autologin = it },
                        )
                        AndroidSwitchRow(
                            title = "Use NT's register",
                            subtitle = "使用 NT 上线以支持 QQNT 新特性（推荐开启）",
                            checked = useNT,
                            onCheckedChange = { useNT = it },
                        )
                        AndroidSwitchRow(
                            title = "Use 8.9.50's Tlv544",
                            subtitle = "强制使用 8.9.50 算法计算 Tlv544",
                            checked = forceAlgoT544,
                            onCheckedChange = { forceAlgoT544 = it },
                        )
                        AndroidSwitchRow(
                            title = "Force WT login",
                            subtitle = "强制使用旧版 WT 登录",
                            checked = forceWt,
                            onCheckedChange = { forceWt = it },
                        )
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
        }
    }

    if (showCategoryPicker) {
        AndroidProtocolPickerDialog(
            title = "选择设备类型",
            items = BridgeProtocolCatalog.categories.map { it.id to it.label },
            selectedKey = selectedCategory.id,
            onSelect = { catId ->
                val category = BridgeProtocolCatalog.categories.firstOrNull { it.id == catId }
                    ?: return@AndroidProtocolPickerDialog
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
        AndroidProtocolPickerDialog(
            title = "选择协议版本 (${selectedCategory.label})",
            items = options.map { it.code.toString() to "${it.label} (${it.code})" },
            selectedKey = protocol.toString(),
            onSelect = { codeStr ->
                val code = codeStr.toIntOrNull() ?: return@AndroidProtocolPickerDialog
                protocol = code
                customProtocolText = code.toString()
                localError = null
                showVersionPicker = false
            },
            onDismiss = { showVersionPicker = false },
        )
    }

    showVerifyWebUrl?.let { webUrl ->
        DeviceVerifyDialog(
            title = "安全验证",
            subtitle = "完成网页验证后点击右下角继续登录",
            url = webUrl,
            completeButtonText = "已完成验证，继续登录",
            onComplete = {
                showVerifyWebUrl = null
                onCompleteNtVerify()
            },
            onDismiss = { showVerifyWebUrl = null },
        )
    }
}

@Composable
private fun AndroidSelectorButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surface)
            .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AndroidSwitchRow(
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
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        GlassSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun AndroidProtocolPickerDialog(
    title: String,
    items: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    CenteredDialog(
        show = true,
        title = title,
        onDismissRequest = onDismiss,
        scrollableBody = true,
        footer = {
            TextButton(text = "取消", onClick = onDismiss)
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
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
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = label,
                        fontSize = 13.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                    )
                    if (selected) {
                        Text(
                            text = "当前",
                            fontSize = 11.5.sp,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

private fun decodeDataUriBitmap(dataUri: String): Bitmap? = runCatching {
    val base64Part = dataUri.substringAfter("base64,", dataUri)
    val bytes = Base64.decode(base64Part, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}.getOrNull()

private fun copyTextToAndroidClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("verify_url", text))
}

private fun renderQrContentToBitmap(content: String, targetSizePx: Int = 512): Bitmap? {
    val matrix = QrCodeEncoder.encode(content) ?: return null
    val quietZone = 4
    val totalModules = matrix.size + quietZone * 2
    val modulePx = (targetSizePx / totalModules).coerceAtLeast(2)
    val side = modulePx * totalModules
    val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    canvas.drawColor(AndroidColor.WHITE)
    val paint = AndroidPaint().apply {
        color = AndroidColor.BLACK
        style = AndroidPaint.Style.FILL
        isAntiAlias = false
    }
    for (y in 0 until matrix.size) {
        val top = ((y + quietZone) * modulePx).toFloat()
        for (x in 0 until matrix.size) {
            if (matrix[x, y]) {
                val left = ((x + quietZone) * modulePx).toFloat()
                canvas.drawRect(left, top, left + modulePx, top + modulePx, paint)
            }
        }
    }
    return bmp
}

private fun saveQrBitmapToGallery(context: Context, bitmap: Bitmap): Boolean = runCatching {
    val fileName = "hikaria_qr_${System.currentTimeMillis()}.png"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Hikaria")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    resolver.openOutputStream(uri)?.use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    } ?: return false
    values.clear()
    values.put(MediaStore.Images.Media.IS_PENDING, 0)
    resolver.update(uri, values, null, null)
    true
}.getOrDefault(false)
