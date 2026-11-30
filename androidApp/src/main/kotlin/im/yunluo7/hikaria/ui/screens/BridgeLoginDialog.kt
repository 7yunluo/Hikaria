// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import kotlinx.coroutines.delay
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
    var uin by remember(state.savedForm.username) { mutableStateOf(state.savedForm.username) }
    var password by remember(state.savedForm.password) { mutableStateOf(state.savedForm.password) }
    var protocol by remember(state.savedForm.protocol) {
        mutableIntStateOf(if (state.savedForm.protocol == 0) 64 else state.savedForm.protocol)
    }
    var autologin by remember { mutableStateOf(true) }
    var loginTabIndex by remember {
        mutableIntStateOf(if (state.savedForm.password.isNotBlank() && state.qrCodeBase64 == null) 1 else 0)
    }
    var smsCode by remember { mutableStateOf("") }
    var smsCountdown by remember { mutableIntStateOf(0) }
    var showVerifyWebUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(smsCountdown) {
        if (smsCountdown > 0) {
            delay(1000L)
            smsCountdown--
        }
    }

    val protocols = remember {
        listOf(
            64 to "Pad 9.2",
            63 to "Phone 9.2",
            30003 to "Watch",
            5 to "iPad",
        )
    }

    val smsChallenge = state.smsChallenge

    CenteredDialog(
        show = true,
        title = "登录 Bridge QQ",
        summary = when {
            smsChallenge != null -> "需要进行安全验证以继续登录"
            loginTabIndex == 0 -> "输入 QQ 号后获取二维码，支持本机保存后用 QQ 扫一扫"
            else -> "使用 QQ 号与密码登录（如遇风控将自动弹出验证）"
        },
        onDismissRequest = onDismiss,
    ) {
        val formScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScrollbar(formScrollState, compact = true)
                .verticalScroll(formScrollState),
        ) {
            if (smsChallenge != null) {
                if (smsChallenge.isNtVerify) {
                    Text(
                        text = "当前登录需要完成 QQ 安全验证，请打开验证页面完成后点击继续。",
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
                            onClick = { showVerifyWebUrl = smsChallenge.url },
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
                    TextField(
                        value = smsCode,
                        onValueChange = { smsCode = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = "输入短信验证码",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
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
            } else {
                SegmentedSelector(
                    options = listOf("扫码登录（推荐）", "密码登录"),
                    selectedIndex = loginTabIndex,
                    onSelect = { loginTabIndex = it },
                )
                Spacer(modifier = Modifier.height(12.dp))

                TextField(
                    value = uin,
                    onValueChange = { uin = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "QQ 号",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )

                if (loginTabIndex == 1) {
                    Spacer(modifier = Modifier.height(10.dp))
                    TextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = "QQ 密码",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                SegmentedSelector(
                    options = protocols.map { it.second },
                    selectedIndex = protocols.indexOfFirst { it.first == protocol }.coerceAtLeast(0),
                    onSelect = { idx -> protocols.getOrNull(idx)?.let { protocol = it.first } },
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .clickable { autologin = !autologin }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Bridge 启动时自动登录",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Bridge 重启后自动登录此 QQ",
                            fontSize = 11.5.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    GlassSwitch(
                        checked = autologin,
                        onCheckedChange = { autologin = it },
                    )
                }

                val qrBase64 = state.qrCodeBase64?.takeIf { it.isNotBlank() }
                if (loginTabIndex == 0 && qrBase64 != null) {
                    val bitmap = remember(qrBase64) { decodeDataUriBitmap(qrBase64) }
                    if (bitmap != null) {
                        Spacer(modifier = Modifier.height(14.dp))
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
                    }
                }
            }

            val errMsg = state.errorMessage?.takeIf { it.isNotBlank() }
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
                if (smsChallenge == null) {
                    TextButton(
                        text = "换设备",
                        onClick = { onRandomDevice(uin) },
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(text = "稍后", onClick = onDismiss)
                    if (smsChallenge == null) {
                        val actionLabel = when {
                            state.isSubmitting -> "处理中…"
                            loginTabIndex == 0 && state.qrCodeBase64 != null -> "刷新二维码"
                            loginTabIndex == 0 -> "获取二维码"
                            else -> "登录"
                        }
                        TextButton(
                            text = actionLabel,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                val nextPassword = if (loginTabIndex == 0) "" else password
                                onSubmitLogin(
                                    state.savedForm.copy(
                                        username = uin.trim(),
                                        password = nextPassword,
                                        protocol = protocol,
                                        autologin = autologin,
                                        useNT = true,
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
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

private fun decodeDataUriBitmap(dataUri: String): Bitmap? = runCatching {
    val base64Part = dataUri.substringAfter("base64,", dataUri)
    val bytes = Base64.decode(base64Part, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}.getOrNull()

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
