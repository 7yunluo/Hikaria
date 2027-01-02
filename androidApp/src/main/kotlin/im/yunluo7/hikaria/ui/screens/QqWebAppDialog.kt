// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.QqWebAppTarget
import im.yunluo7.hikaria.ui.components.GlassCard
import im.yunluo7.hikaria.ui.components.GroupDivider
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.net.URI
import java.util.Collections
import java.util.WeakHashMap

private const val QQ_DEFAULT_WEBAPP_UA =
    "Mozilla/5.0 (Linux; Android 14; Hikaria; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Version/4.0 Chrome/126.0.0.0 Mobile Safari/537.36 QQ/9.0.0"

private val destroyedWebViews = Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())

internal fun destroyWebViewSafely(webView: WebView?) {
    if (webView == null) return
    val firstDestroy = synchronized(destroyedWebViews) { destroyedWebViews.add(webView) }
    if (!firstDestroy) return
    runCatching {
        webView.stopLoading()
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = null
        webView.loadUrl("about:blank")
        webView.clearHistory()
        webView.onPause()
        webView.removeAllViews()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun QqWebAppDialog(
    target: QqWebAppTarget,
    store: AppStore,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cookiesReady by remember(target.url, target.cookieDomain) { mutableStateOf(false) }
    var cookieError by remember(target.url, target.cookieDomain) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(target.url) { mutableStateOf(0) }
    var canGoBack by remember(target.url) { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    suspend fun prepareCookies() {
        cookiesReady = false
        cookieError = null
        val res = store.fetchCookiesForDomain(target.cookieDomain, forceRefresh = reloadNonce > 0)
        res.onSuccess { rawCookies ->
            injectCookiesIntoManager(target, rawCookies)
            cookiesReady = true
        }.onFailure { err ->
            cookieError = err.message ?: "获取网页登录凭证失败"
        }
    }

    LaunchedEffect(target.url, target.cookieDomain, reloadNonce) {
        prepareCookies()
    }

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
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = target.cookieDomain,
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            maxLines = 1,
                        )
                    }
                    if (canGoBack) {
                        TextButton(
                            text = "返回",
                            onClick = { webViewRef?.goBack() },
                        )
                    }
                    TextButton(
                        text = "刷新",
                        onClick = {
                            val wv = webViewRef
                            if (wv != null && cookiesReady) {
                                wv.reload()
                            } else {
                                reloadNonce += 1
                            }
                        },
                    )
                    TextButton(
                        text = "浏览器",
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target.url)))
                            }.onFailure {
                                Toast.makeText(context, "未找到可用浏览器", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    TextButton(text = "关闭", onClick = onDismiss)
                }
                GroupDivider()

                when {
                    cookieError != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = cookieError.orEmpty(),
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                TextButton(
                                    text = "重试",
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    onClick = { scope.launch { reloadNonce += 1 } },
                                )
                            }
                        }
                    }
                    !cookiesReady -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "正在同步登录凭证…",
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                    else -> {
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
                                        domStorageEnabled = true
                                        userAgentString = target.userAgent ?: QQ_DEFAULT_WEBAPP_UA
                                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                        useWideViewPort = true
                                        loadWithOverviewMode = true
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            canGoBack = view?.canGoBack() == true
                                        }
                                    }
                                    loadUrl(target.url)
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
    }
}

private fun injectCookiesIntoManager(target: QqWebAppTarget, rawCookies: String) {
    val manager = CookieManager.getInstance()
    manager.setAcceptCookie(true)
    val host = runCatching { URI(target.url).host }.getOrNull().orEmpty()
    val origins = linkedSetOf(
        "https://${target.cookieDomain}",
        "https://.${target.cookieDomain}",
    )
    if (host.isNotBlank()) {
        origins.add("https://$host")
    }
    if (target.cookieDomain == "qun.qq.com") {
        origins.add("https://web.qun.qq.com")
        origins.add("https://qun.qq.com")
    } else if (target.cookieDomain == "qzone.qq.com") {
        origins.add("https://h5.qzone.qq.com")
        origins.add("https://user.qzone.qq.com")
        origins.add("https://u.photo.qzone.qq.com")
    }

    val pairs = rawCookies.split(';')
        .map { it.trim() }
        .filter { it.contains('=') }
    for (origin in origins) {
        for (pair in pairs) {
            manager.setCookie(origin, "$pair; Path=/")
        }
    }
    manager.flush()
}
