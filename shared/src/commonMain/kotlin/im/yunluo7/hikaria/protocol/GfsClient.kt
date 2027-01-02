// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.BridgeHealthClient
import im.yunluo7.hikaria.model.GfsEntry
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.engineio.client.transports.Polling
import io.socket.engineio.client.transports.WebSocket
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.net.Proxy
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

class GfsClient {
    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var baseUrl: String = ""

    val isConnected: Boolean
        get() = socket?.connected() == true

    suspend fun connect(rawServerUrl: String, token: String): Result<Unit> {
        disconnect()
        val normalized = BridgeHealthClient.normalizeServerUrl(rawServerUrl)
            ?: return Result.failure(IllegalArgumentException("Bifröst 服务器地址无效"))
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            return Result.failure(IllegalArgumentException("GFS Token 为空"))
        }

        val endpoint = BridgeClient.resolveSocketEndpoint(normalized)
            ?: return Result.failure(IllegalArgumentException("Bifröst 服务器地址无效"))

        baseUrl = normalized
        val activeHttp = if (BridgeHealthClient.isLocalAddress(normalized)) localHttpClient else defaultHttpClient
        val options = IO.Options().apply {
            path = endpoint.socketPath
            transports = arrayOf(Polling.NAME, WebSocket.NAME)
            upgrade = true
            rememberUpgrade = true
            forceNew = true
            reconnection = false
            timeout = 12_000L
            callFactory = activeHttp
            webSocketFactory = activeHttp
        }

        val s = runCatching { IO.socket(endpoint.origin, options) }.getOrElse { err ->
            return Result.failure(IllegalArgumentException("Bifröst 服务器地址无效", err))
        }
        socket = s

        val outcome = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<Result<Unit>> { cont ->
                val settled = AtomicBoolean(false)
                var onRequireAuth: io.socket.emitter.Emitter.Listener? = null
                var onAuthSucceed: io.socket.emitter.Emitter.Listener? = null
                var onAuthFailed: io.socket.emitter.Emitter.Listener? = null
                var onConnectError: io.socket.emitter.Emitter.Listener? = null
                var onDisconnect: io.socket.emitter.Emitter.Listener? = null

                fun detachHandshakeListeners() {
                    onRequireAuth?.let { s.off("requireAuth", it) }
                    onAuthSucceed?.let { s.off("authSucceed", it) }
                    onAuthFailed?.let { s.off("authFailed", it) }
                    onConnectError?.let { s.off(Socket.EVENT_CONNECT_ERROR, it) }
                    onDisconnect?.let { s.off(Socket.EVENT_DISCONNECT, it) }
                }

                fun finish(result: Result<Unit>) {
                    if (settled.compareAndSet(false, true)) {
                        detachHandshakeListeners()
                        if (cont.isActive) {
                            cont.resume(result)
                        }
                    }
                }

                onRequireAuth = io.socket.emitter.Emitter.Listener {
                    s.emit("auth", cleanToken, "fileMgr")
                }
                onAuthSucceed = io.socket.emitter.Emitter.Listener {
                    finish(Result.success(Unit))
                }
                onAuthFailed = io.socket.emitter.Emitter.Listener {
                    finish(Result.failure(IllegalStateException("群文件鉴权失败")))
                }
                onConnectError = io.socket.emitter.Emitter.Listener { args ->
                    val reason = BridgeClient.formatConnectError(args.firstOrNull())
                    finish(Result.failure(IllegalStateException(reason)))
                }
                onDisconnect = io.socket.emitter.Emitter.Listener {
                    finish(Result.failure(IllegalStateException("群文件服务连接已关闭")))
                }

                s.on("requireAuth", onRequireAuth)
                s.on("authSucceed", onAuthSucceed)
                s.on("authFailed", onAuthFailed)
                s.on(Socket.EVENT_CONNECT_ERROR, onConnectError)
                s.on(Socket.EVENT_DISCONNECT, onDisconnect)

                cont.invokeOnCancellation {
                    detachHandshakeListeners()
                    if (socket === s) {
                        disconnect()
                    } else {
                        s.off()
                        s.disconnect()
                    }
                }
                s.connect()
            }
        } ?: Result.failure(IllegalStateException("连接群文件服务超时"))

        if (outcome.isFailure) {
            if (socket === s) {
                disconnect()
            } else {
                s.off()
                s.disconnect()
            }
        }
        return outcome
    }

    suspend fun ls(fid: String = "/", start: Int = 0): Result<List<GfsEntry>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("群文件连接未就绪"))
        val dirId = fid.ifBlank { "/" }
        val arr = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "ls",
                    dirId,
                    start,
                    Ack { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取群文件列表超时"))
        return Result.success(BridgeJsonMapper.parseGfsEntries(arr))
    }

    suspend fun download(fid: String): Result<Pair<String, String>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("群文件连接未就绪"))
        val resp = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "download",
                    fid,
                    Ack { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取群文件下载链接超时"))

        val rawUrl = resp.optString("url", "").trim()
        val name = resp.optString("name", "")
        if (rawUrl.isBlank() || rawUrl == "error") {
            return Result.failure(IllegalStateException(name.ifBlank { "获取群文件下载链接失败" }))
        }
        val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(rawUrl, baseUrl)
        return Result.success(name to resolvedUrl)
    }

    suspend fun mkdir(name: String): Result<Unit> = emitMutation("mkdir", name)

    suspend fun rename(fid: String, name: String): Result<Unit> = emitMutation("rename", fid, name)

    suspend fun move(fid: String, dirId: String): Result<Unit> = emitMutation("mv", fid, dirId.ifBlank { "/" })

    suspend fun remove(fid: String): Result<Unit> = emitMutation("rm", fid)

    private class AckBox(val value: Any?)

    private suspend fun emitMutation(event: String, vararg args: Any): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("群文件连接未就绪"))
        val ackBox = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<AckBox> { cont ->
                val allArgs = Array<Any>(args.size + 1) { idx ->
                    if (idx < args.size) args[idx] else Ack { ackArgs ->
                        if (cont.isActive) cont.resume(AckBox(ackArgs.firstOrNull()))
                    }
                }
                s.emit(event, *allArgs)
            }
        }
        return parseMutationResult(ackBox)
    }

    private fun parseMutationResult(ackBox: AckBox?): Result<Unit> {
        if (ackBox == null) return Result.failure(IllegalStateException("群文件操作超时"))
        val raw = ackBox.value
        if (raw == null || raw == JSONObject.NULL) return Result.success(Unit)
        if (raw is JSONObject) {
            val err = raw.optString("error", "").takeIf { it.isNotBlank() && it != "null" }
            if (err != null) return Result.failure(IllegalStateException(err))
        }
        if (raw is Boolean && !raw) {
            return Result.failure(IllegalStateException("群文件操作失败"))
        }
        return Result.success(Unit)
    }

    fun disconnect() {
        val current = socket
        socket = null
        current?.off()
        current?.disconnect()
    }

    companion object {
        private val sharedBaseClient: OkHttpClient by lazy {
            SharedHttpClients.baseClient.newBuilder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()
        }

        private val defaultHttpClient: OkHttpClient by lazy { sharedBaseClient }

        private val localHttpClient: OkHttpClient by lazy {
            sharedBaseClient.newBuilder()
                .proxy(Proxy.NO_PROXY)
                .build()
        }
    }
}
