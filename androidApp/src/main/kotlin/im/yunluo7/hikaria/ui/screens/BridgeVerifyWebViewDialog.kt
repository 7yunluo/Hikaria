// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.LoginVerifyQrClient
import im.yunluo7.hikaria.ui.components.GlassCard
import im.yunluo7.hikaria.ui.components.GroupDivider
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SliderCaptchaDialog(
    url: String,
    onVerified: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var submitted by remember(url) { mutableStateOf(false) }
    var showManualFallback by remember { mutableStateOf(false) }
    var manualTicket by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            val existing = webViewRef
            webViewRef = null
            destroyWebViewSafely(existing)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.82f),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "安全滑块验证",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "拖动完成滑块后将自动提交登录",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                    TextButton(
                        text = if (showManualFallback) "隐藏手动" else "手动填票",
                        onClick = { showManualFallback = !showManualFallback },
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(text = "取消", onClick = onDismiss)
                }
                GroupDivider()

                if (showManualFallback) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextField(
                            value = manualTicket,
                            onValueChange = { manualTicket = it },
                            modifier = Modifier.weight(1f),
                            label = "ticket 或 ticket,randstr",
                            useLabelAsPlaceholder = true,
                            singleLine = true,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            text = "提交",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                if (!submitted && manualTicket.isNotBlank()) {
                                    submitted = true
                                    onVerified(manualTicket.trim())
                                }
                            },
                        )
                    }
                    GroupDivider()
                }

                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(MiuixTheme.colorScheme.surface),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.apply {
                                javaScriptEnabled = true
                                javaScriptCanOpenWindowsAutomatically = true
                                domStorageEnabled = true
                                userAgentString = LoginVerifyQrClient.buildQqWebViewUserAgent(userAgentString)
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                useWideViewPort = true
                                loadWithOverviewMode = true
                            }
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                private fun tryHandleCallback(rawUrl: String): Boolean {
                                    if (!rawUrl.startsWith("jsbridge:", ignoreCase = true)) return false
                                    val ticket = BridgeJsonMapper.parseSliderCaptchaCallback(rawUrl)
                                    if (ticket != null && !submitted) {
                                        submitted = true
                                        post { onVerified(ticket) }
                                    }
                                    return true
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val target = request?.url?.toString() ?: return false
                                    return tryHandleCallback(target)
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): WebResourceResponse? {
                                    val target = request?.url?.toString() ?: return null
                                    if (target.startsWith("jsbridge:", ignoreCase = true)) {
                                        tryHandleCallback(target)
                                        return WebResourceResponse("text/plain", "utf-8", null)
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }
                            }
                            loadUrl(url)
                            webViewRef = this
                        }
                    },
                    onRelease = { view ->
                        if (webViewRef === view) {
                            webViewRef = null
                        }
                        destroyWebViewSafely(view)
                    },
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DeviceVerifyDialog(
    title: String,
    subtitle: String,
    url: String,
    deviceJson: String? = null,
    completeButtonText: String = "验证完成，继续登录",
    onComplete: () -> Unit,
    onDismiss: () -> Unit = onComplete,
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            val existing = webViewRef
            webViewRef = null
            destroyWebViewSafely(existing)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                    TextButton(text = "关闭", onClick = onDismiss)
                }
                GroupDivider()

                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(MiuixTheme.colorScheme.surface),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.apply {
                                javaScriptEnabled = true
                                javaScriptCanOpenWindowsAutomatically = true
                                domStorageEnabled = true
                                userAgentString = LoginVerifyQrClient.buildQqWebViewUserAgent(userAgentString)
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                useWideViewPort = true
                                loadWithOverviewMode = true
                            }
                            webChromeClient = WebChromeClient()
                            val injectJs = deviceJson?.takeIf { it.isNotBlank() }
                                ?.let(LoginVerifyQrClient::buildDeviceInfoInjectionScript)
                                .orEmpty()
                            webViewClient = object : WebViewClient() {
                                override fun onPageCommitVisible(view: WebView?, visibleUrl: String?) {
                                    super.onPageCommitVisible(view, visibleUrl)
                                    if (injectJs.isNotEmpty()) {
                                        view?.evaluateJavascript(injectJs, null)
                                    }
                                }

                                override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                                    super.onPageFinished(view, finishedUrl)
                                    if (injectJs.isNotEmpty()) {
                                        view?.evaluateJavascript(injectJs, null)
                                    }
                                }
                            }
                            loadUrl(url)
                            webViewRef = this
                        }
                    },
                    onRelease = { view ->
                        if (webViewRef === view) {
                            webViewRef = null
                        }
                        destroyWebViewSafely(view)
                    },
                )

                GroupDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        text = completeButtonText,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = onComplete,
                    )
                }
            }
        }
    }
}
