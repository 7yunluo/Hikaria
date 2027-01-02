// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.LoginVerifyQrClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

interface DesktopVerifyBrowserSession : Closeable {
    val isActive: Boolean
}

object DesktopLoginVerifyBrowser {
    private val httpClientInitialized = AtomicBoolean(false)
    private val httpClient: OkHttpClient by lazy {
        httpClientInitialized.set(true)
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    fun evictIdleConnections() {
        if (httpClientInitialized.get()) {
            runCatching { httpClient.connectionPool.evictAll() }
        }
    }

    internal enum class VerifyMode {
        SLIDER_CAPTCHA,
        DEVICE_VERIFY,
    }

    fun isSupported(): Boolean = findChromiumExecutable() != null

    fun openSliderCaptcha(
        url: String,
        onTicketCaptured: (String) -> Unit,
        onStatus: (String) -> Unit = {},
        onClosed: () -> Unit = {},
        onError: (String) -> Unit = {},
    ): DesktopVerifyBrowserSession? = launchSession(
        url = url,
        mode = VerifyMode.SLIDER_CAPTCHA,
        deviceJson = null,
        onTicketCaptured = onTicketCaptured,
        onStatus = onStatus,
        onClosed = onClosed,
        onError = onError,
    )

    fun openDeviceVerify(
        url: String,
        deviceJson: String?,
        onStatus: (String) -> Unit = {},
        onClosed: () -> Unit = {},
        onError: (String) -> Unit = {},
    ): DesktopVerifyBrowserSession? = launchSession(
        url = url,
        mode = VerifyMode.DEVICE_VERIFY,
        deviceJson = deviceJson,
        onTicketCaptured = {},
        onStatus = onStatus,
        onClosed = onClosed,
        onError = onError,
    )

    internal fun extractChromeVersion(browserVersionHeader: String?): String {
        val raw = browserVersionHeader?.trim().orEmpty()
        val match = Regex("""(?:Chrome|Edg|Chromium|HeadlessChrome)/(\d+\.\d+\.\d+\.\d+)""").find(raw)
        if (match != null) return match.groupValues[1]
        val loose = Regex("""(\d+\.\d+\.\d+\.\d+)""").find(raw)
        return loose?.groupValues?.get(1) ?: "131.0.0.0"
    }

    internal fun buildUserAgentOverrideParams(chromeVersion: String): JSONObject {
        val normalized = chromeVersion.trim().ifEmpty { "131.0.0.0" }
        val major = normalized.substringBefore('.').ifEmpty { "131" }
        val userAgent = LoginVerifyQrClient.buildDesktopMobileQqUserAgent(normalized)
        return JSONObject().apply {
            put("userAgent", userAgent)
            put("platform", "Linux armv8l")
            put(
                "userAgentMetadata",
                JSONObject().apply {
                    put(
                        "brands",
                        JSONArray().put(
                            JSONObject().apply {
                                put("brand", "Chromium")
                                put("version", major)
                            },
                        ),
                    )
                    put(
                        "fullVersionList",
                        JSONArray().put(
                            JSONObject().apply {
                                put("brand", "Chromium")
                                put("version", normalized)
                            },
                        ),
                    )
                    put("platform", "Android")
                    put("platformVersion", "13.0.0")
                    put("architecture", "arm")
                    put("model", "Pixel 7")
                    put("mobile", true)
                    put("bitness", "64")
                    put("wow64", false)
                },
            )
        }
    }

    internal fun buildDeviceInfoInjectionScript(deviceJson: String): String =
        LoginVerifyQrClient.buildDeviceInfoInjectionScript(deviceJson)

    internal fun extractCaptchaCallbackUrl(method: String, params: JSONObject?): String? {
        if (params == null) return null
        val candidate = when (method) {
            "Page.frameRequestedNavigation",
            "Page.navigatedWithinDocument",
            -> params.optString("url", "")
            "Page.frameNavigated" -> params.optJSONObject("frame")?.optString("url", "").orEmpty()
            "Network.requestWillBeSent" -> params.optJSONObject("request")?.optString("url", "").orEmpty()
            else -> ""
        }
        return candidate.takeIf { it.startsWith("jsbridge:", ignoreCase = true) }
    }

    internal fun findChromiumExecutable(
        osName: String = System.getProperty("os.name").orEmpty(),
        env: Map<String, String> = System.getenv(),
    ): File? {
        val lowerOs = osName.lowercase(Locale.US)
        val candidates = when {
            lowerOs.contains("win") -> buildWindowsCandidates(env)
            lowerOs.contains("mac") || lowerOs.contains("darwin") -> buildMacCandidates(env)
            else -> buildLinuxCandidates(env)
        }
        return candidates.firstOrNull { it.isFile && it.canExecute() }
            ?: candidates.firstOrNull { it.isFile }
    }

    private fun buildWindowsCandidates(env: Map<String, String>): List<File> {
        val programFiles = env["ProgramFiles"].orEmpty().ifBlank { "C:\\Program Files" }
        val programFilesX86 = env["ProgramFiles(x86)"].orEmpty().ifBlank { "C:\\Program Files (x86)" }
        val localAppData = env["LOCALAPPDATA"].orEmpty()
        val list = mutableListOf(
            File(programFilesX86, "Microsoft\\Edge\\Application\\msedge.exe"),
            File(programFiles, "Microsoft\\Edge\\Application\\msedge.exe"),
            File(programFiles, "Google\\Chrome\\Application\\chrome.exe"),
            File(programFilesX86, "Google\\Chrome\\Application\\chrome.exe"),
            File(programFiles, "BraveSoftware\\Brave-Browser\\Application\\brave.exe"),
            File(programFiles, "Chromium\\Application\\chrome.exe"),
        )
        if (localAppData.isNotBlank()) {
            list += File(localAppData, "Microsoft\\Edge\\Application\\msedge.exe")
            list += File(localAppData, "Google\\Chrome\\Application\\chrome.exe")
            list += File(localAppData, "BraveSoftware\\Brave-Browser\\Application\\brave.exe")
            list += File(localAppData, "Chromium\\Application\\chrome.exe")
        }
        return list
    }

    private fun buildMacCandidates(env: Map<String, String>): List<File> {
        val home = env["HOME"].orEmpty()
        val list = mutableListOf(
            File("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"),
            File("/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge"),
            File("/Applications/Brave Browser.app/Contents/MacOS/Brave Browser"),
            File("/Applications/Chromium.app/Contents/MacOS/Chromium"),
        )
        if (home.isNotBlank()) {
            list += File(home, "Applications/Google Chrome.app/Contents/MacOS/Google Chrome")
            list += File(home, "Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge")
        }
        return list
    }

    private fun buildLinuxCandidates(env: Map<String, String>): List<File> {
        val names = listOf(
            "google-chrome",
            "google-chrome-stable",
            "microsoft-edge",
            "microsoft-edge-stable",
            "chromium",
            "chromium-browser",
            "brave-browser",
        )
        val dirs = linkedSetOf<String>()
        env["PATH"].orEmpty()
            .split(File.pathSeparatorChar)
            .filter { it.isNotBlank() }
            .forEach { dirs += it }
        dirs += "/usr/bin"
        dirs += "/usr/local/bin"
        dirs += "/snap/bin"
        return dirs.flatMap { dir -> names.map { name -> File(dir, name) } }
    }

    private fun allocateLoopbackPort(): Int {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { socket ->
            return socket.localPort
        }
    }

    private fun launchSession(
        url: String,
        mode: VerifyMode,
        deviceJson: String?,
        onTicketCaptured: (String) -> Unit,
        onStatus: (String) -> Unit,
        onClosed: () -> Unit,
        onError: (String) -> Unit,
    ): DesktopVerifyBrowserSession? {
        val executable = findChromiumExecutable() ?: return null
        val port = runCatching { allocateLoopbackPort() }.getOrElse {
            onError("无法分配本地调试端口：${it.message}")
            return null
        }
        val profileDir = runCatching {
            Files.createTempDirectory("hikaria-login-verify-").toFile()
        }.getOrElse {
            onError("无法创建临时验证目录：${it.message}")
            return null
        }

        val command = listOf(
            executable.absolutePath,
            "--remote-debugging-port=$port",
            "--remote-allow-origins=*",
            "--user-data-dir=${profileDir.absolutePath}",
            "--no-first-run",
            "--no-default-browser-check",
            "--disable-default-apps",
            "--disable-extensions",
            "--window-size=410,760",
            "--app=about:blank",
        )
        val process = runCatching {
            ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()
        }.getOrElse {
            profileDir.deleteRecursively()
            onError("启动验证浏览器失败：${it.message}")
            return null
        }

        val session = CdpVerifySessionImpl(
            url = url,
            mode = mode,
            deviceJson = deviceJson,
            port = port,
            process = process,
            profileDir = profileDir,
            onTicketCaptured = onTicketCaptured,
            onStatus = onStatus,
            onClosed = onClosed,
            onError = onError,
        )
        session.start()
        return session
    }

    private class CdpVerifySessionImpl(
        private val url: String,
        private val mode: VerifyMode,
        private val deviceJson: String?,
        private val port: Int,
        private val process: Process,
        private val profileDir: File,
        private val onTicketCaptured: (String) -> Unit,
        private val onStatus: (String) -> Unit,
        private val onClosed: () -> Unit,
        private val onError: (String) -> Unit,
    ) : DesktopVerifyBrowserSession {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val nextCmdId = AtomicInteger(1)
        private val pending = ConcurrentHashMap<Int, CompletableDeferred<JSONObject>>()
        private val activeFrameSessions = ConcurrentHashMap.newKeySet<String>()
        private val closed = AtomicBoolean(false)
        private val ticketSubmitted = AtomicBoolean(false)
        @Volatile
        private var webSocket: WebSocket? = null
        @Volatile
        private var userAgentParams: JSONObject = buildUserAgentOverrideParams("131.0.0.0")

        override val isActive: Boolean get() = !closed.get() && process.isAlive

        fun start() {
            // Drain browser stdout/stderr so the child process never blocks on pipe buffers.
            scope.launch {
                runCatching {
                    process.inputStream.bufferedReader().use { reader ->
                        while (reader.readLine() != null && isActive) {
                            // discard
                        }
                    }
                }
            }
            // Watch browser exit to clean up and notify caller.
            scope.launch {
                runCatching { process.waitFor() }
                finish(notifyClosed = !ticketSubmitted.get())
            }
            scope.launch {
                try {
                    onStatus("正在启动模拟移动 QQ 验证窗口…")
                    val target = waitForDebuggerTarget()
                    if (target == null) {
                        onError("未能连接到验证浏览器调试接口，请改用普通浏览器打开或手动填写 Ticket")
                        finish(notifyClosed = true)
                        return@launch
                    }
                    userAgentParams = buildUserAgentOverrideParams(target.chromeVersion)
                    connectAndNavigate(target.wsUrl)
                } catch (e: Exception) {
                    if (!closed.get()) {
                        onError("验证窗口初始化失败：${e.message ?: "未知错误"}")
                        finish(notifyClosed = true)
                    }
                }
            }
        }

        private data class DebuggerTarget(
            val wsUrl: String,
            val chromeVersion: String,
        )

        private suspend fun waitForDebuggerTarget(): DebuggerTarget? {
            val deadline = System.currentTimeMillis() + 8_000L
            var chromeVersion = "131.0.0.0"
            while (System.currentTimeMillis() < deadline && !closed.get() && process.isAlive) {
                runCatching {
                    httpClient.newCall(
                        Request.Builder().url("http://127.0.0.1:$port/json/version").build(),
                    ).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val obj = JSONObject(resp.body?.string().orEmpty().ifBlank { "{}" })
                            chromeVersion = extractChromeVersion(obj.optString("Browser", ""))
                        }
                    }
                }
                val wsUrl = runCatching {
                    httpClient.newCall(
                        Request.Builder().url("http://127.0.0.1:$port/json/list").build(),
                    ).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val arr = JSONArray(resp.body?.string().orEmpty().ifBlank { "[]" })
                        var fallback: String? = null
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            if (item.optString("type") != "page") continue
                            val ws = item.optString("webSocketDebuggerUrl", "")
                            if (ws.isBlank()) continue
                            val targetUrl = item.optString("url", "")
                            if (targetUrl == "about:blank" || targetUrl.isBlank()) return@use ws
                            if (fallback == null) fallback = ws
                        }
                        fallback
                    }
                }.getOrNull()
                if (!wsUrl.isNullOrBlank()) {
                    return DebuggerTarget(wsUrl = wsUrl, chromeVersion = chromeVersion)
                }
                delay(150L)
            }
            return null
        }

        private suspend fun connectAndNavigate(wsUrl: String) {
            val connected = CompletableDeferred<Boolean>()
            val listener = object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    this@CdpVerifySessionImpl.webSocket = webSocket
                    connected.complete(true)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleCdpMessage(text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (!connected.isCompleted) connected.complete(false)
                    finish(notifyClosed = !ticketSubmitted.get())
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (!connected.isCompleted) connected.complete(false)
                    if (!closed.get() && !ticketSubmitted.get()) {
                        finish(notifyClosed = true)
                    }
                }
            }
            httpClient.newWebSocket(Request.Builder().url(wsUrl).build(), listener)
            val ok = withTimeoutOrNull(5_000L) { connected.await() } == true
            if (!ok) {
                onError("无法连接验证窗口通道")
                finish(notifyClosed = true)
                return
            }

            configureTarget(sessionId = null)

            if (mode == VerifyMode.DEVICE_VERIFY) {
                val injectJs = deviceJson?.takeIf { it.isNotBlank() }?.let(::buildDeviceInfoInjectionScript).orEmpty()
                if (injectJs.isNotEmpty()) {
                    sendCommand(
                        method = "Page.addScriptToEvaluateOnNewDocument",
                        params = JSONObject().put("source", injectJs),
                    )
                }
            }

            onStatus(
                if (mode == VerifyMode.SLIDER_CAPTCHA) {
                    "请在弹出的验证窗口中拖动滑块，通过后将自动提交"
                } else {
                    "请在弹出的验证窗口中完成安全验证，完成后关闭窗口或点击下方继续登录"
                },
            )
            sendCommand(
                method = "Page.navigate",
                params = JSONObject().put("url", url),
            )
        }

        private suspend fun configureTarget(sessionId: String?) {
            sendCommand("Page.enable", JSONObject(), sessionId)
            sendCommand("Network.enable", JSONObject(), sessionId)
            sendCommand("Emulation.setUserAgentOverride", userAgentParams, sessionId)
            if (sessionId == null) {
                sendCommand(
                    "Emulation.setDeviceMetricsOverride",
                    JSONObject().apply {
                        put("width", 393)
                        put("height", 851)
                        put("deviceScaleFactor", 2.75)
                        put("mobile", true)
                    },
                    null,
                )
            }
            if (mode == VerifyMode.SLIDER_CAPTCHA) {
                sendCommand(
                    "Emulation.setTouchEmulationEnabled",
                    JSONObject().apply {
                        put("enabled", true)
                        put("maxTouchPoints", 5)
                    },
                    sessionId,
                )
                if (sessionId == null) {
                    sendCommand(
                        "Emulation.setEmitTouchEventsForMouse",
                        JSONObject().apply {
                            put("enabled", true)
                            put("configuration", "mobile")
                        },
                        null,
                    )
                }
                sendCommand(
                    "Target.setAutoAttach",
                    JSONObject().apply {
                        put("autoAttach", true)
                        put("waitForDebuggerOnStart", true)
                        put("flatten", true)
                        put(
                            "filter",
                            JSONArray()
                                .put(JSONObject().put("type", "iframe"))
                                .put(JSONObject().put("type", "worker"))
                                .put(JSONObject().put("exclude", true)),
                        )
                    },
                    sessionId,
                )
            }
        }

        private fun handleCdpMessage(text: String) {
            val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
            if (msg.has("id")) {
                val id = msg.optInt("id", -1)
                pending.remove(id)?.complete(msg)
                return
            }
            val method = msg.optString("method", "")
            val params = msg.optJSONObject("params")
            val eventSessionId = msg.optString("sessionId", "").ifBlank { null }

            when (method) {
                "Target.detachedFromTarget" -> {
                    val detached = params?.optString("sessionId", "").orEmpty()
                    if (detached.isNotEmpty()) activeFrameSessions.remove(detached)
                }
                "Target.attachedToTarget" -> {
                    val childSession = params?.optString("sessionId", "").orEmpty()
                    val targetType = params?.optJSONObject("targetInfo")?.optString("type", "").orEmpty()
                    if (childSession.isEmpty()) return
                    if (targetType == "worker") {
                        scope.launch {
                            sendCommand("Runtime.runIfWaitingForDebugger", JSONObject(), childSession)
                        }
                        return
                    }
                    if (targetType == "iframe") {
                        activeFrameSessions.add(childSession)
                        scope.launch {
                            val resumed = AtomicBoolean(false)
                            suspend fun resumeOnce() {
                                if (resumed.compareAndSet(false, true) && activeFrameSessions.contains(childSession)) {
                                    sendCommand("Runtime.runIfWaitingForDebugger", JSONObject(), childSession)
                                }
                            }
                            val guard = launch {
                                delay(300L)
                                resumeOnce()
                            }
                            try {
                                configureTarget(childSession)
                            } finally {
                                guard.cancel()
                                resumeOnce()
                            }
                        }
                    } else {
                        scope.launch {
                            sendCommand("Runtime.runIfWaitingForDebugger", JSONObject(), childSession)
                        }
                    }
                }
                "Page.loadEventFired" -> {
                    if (mode == VerifyMode.DEVICE_VERIFY && eventSessionId == null && !deviceJson.isNullOrBlank()) {
                        val injectJs = buildDeviceInfoInjectionScript(deviceJson)
                        if (injectJs.isNotEmpty()) {
                            scope.launch {
                                sendCommand(
                                    "Runtime.evaluate",
                                    JSONObject().put("expression", injectJs),
                                    null,
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (mode == VerifyMode.SLIDER_CAPTCHA) {
                        val jsbridgeUrl = extractCaptchaCallbackUrl(method, params) ?: return
                        val ticket = BridgeJsonMapper.parseSliderCaptchaCallback(jsbridgeUrl) ?: return
                        if (ticketSubmitted.compareAndSet(false, true)) {
                            onTicketCaptured(ticket)
                            finish(notifyClosed = false)
                        }
                    }
                }
            }
        }

        private suspend fun sendCommand(
            method: String,
            params: JSONObject = JSONObject(),
            sessionId: String? = null,
        ): JSONObject? {
            val ws = webSocket ?: return null
            if (closed.get()) return null
            val id = nextCmdId.getAndIncrement()
            val deferred = CompletableDeferred<JSONObject>()
            pending[id] = deferred
            val payload = JSONObject().apply {
                put("id", id)
                put("method", method)
                put("params", params)
                if (!sessionId.isNullOrBlank()) {
                    put("sessionId", sessionId)
                }
            }
            if (!ws.send(payload.toString())) {
                pending.remove(id)
                return null
            }
            return withTimeoutOrNull(2_000L) { deferred.await() }.also {
                pending.remove(id)
            }
        }

        private fun finish(notifyClosed: Boolean) {
            if (!closed.compareAndSet(false, true)) return
            pending.values.forEach { it.cancel() }
            pending.clear()
            activeFrameSessions.clear()
            runCatching { webSocket?.close(1000, "done") }
            webSocket = null
            evictIdleConnections()
            runCatching {
                if (process.isAlive) {
                    process.destroy()
                    if (!process.waitFor(1, TimeUnit.SECONDS)) {
                        process.destroyForcibly()
                    }
                }
            }
            scope.launch {
                repeat(3) {
                    delay(400L)
                    if (!profileDir.exists() || runCatching { profileDir.deleteRecursively() }.getOrDefault(false)) {
                        return@repeat
                    }
                }
                scope.cancel()
            }
            if (notifyClosed) {
                onClosed()
            }
        }

        override fun close() {
            finish(notifyClosed = false)
        }
    }
}
