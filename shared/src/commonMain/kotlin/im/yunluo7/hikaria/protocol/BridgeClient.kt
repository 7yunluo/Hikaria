// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.ai.AiAssistantCodec
import im.yunluo7.hikaria.ai.AiAssistantFileAttachment
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiAssistantMessage
import im.yunluo7.hikaria.ai.AiAssistantProfile
import im.yunluo7.hikaria.ai.AiAssistantRuntimeNotification
import im.yunluo7.hikaria.ai.AiAssistantRuntimeStateSnapshot
import im.yunluo7.hikaria.ai.AiAssistantSyncEvent
import im.yunluo7.hikaria.ai.AiAssistantSyncSnapshot
import im.yunluo7.hikaria.ai.AiTerminalCommandRecord
import im.yunluo7.hikaria.ai.AiTerminalState
import im.yunluo7.hikaria.ai.AiWebSearchConfig
import im.yunluo7.hikaria.ai.AiWebSearchTestResult
import im.yunluo7.hikaria.ai.AiWorkspaceSummary
import im.yunluo7.hikaria.ai.AiWorkspaceUpdateEvent
import im.yunluo7.hikaria.ai.AiBriefingClaimResult
import im.yunluo7.hikaria.ai.AiBriefingTask
import im.yunluo7.hikaria.ai.AiChatImageAttachment
import im.yunluo7.hikaria.ai.AiChatSearchPhase
import im.yunluo7.hikaria.ai.AiConfig
import im.yunluo7.hikaria.ai.AiConfigCodec
import im.yunluo7.hikaria.ai.AiConnectionTestResult
import im.yunluo7.hikaria.ai.AiModelConfig
import im.yunluo7.hikaria.ai.AiPendingFollowUp
import im.yunluo7.hikaria.ai.AiSearchMatchItem
import im.yunluo7.hikaria.ai.AiSearchRelevance
import im.yunluo7.hikaria.ai.AiServerSearchProgress
import im.yunluo7.hikaria.ai.AiForwardSummaryKey
import im.yunluo7.hikaria.ai.AiForwardSummaryState
import im.yunluo7.hikaria.ai.AiSummaryDetailLevel
import im.yunluo7.hikaria.ai.AiSummaryMessageRef
import im.yunluo7.hikaria.ai.AiSummaryRange
import im.yunluo7.hikaria.ai.AiSummaryRoomState
import im.yunluo7.hikaria.ai.AiSummaryTaskPhase
import im.yunluo7.hikaria.ai.AiMultiSearchBatchResult
import im.yunluo7.hikaria.ai.AiSearchClusterCandidate
import im.yunluo7.hikaria.data.BridgeHealthClient
import im.yunluo7.hikaria.data.BridgeUpdateCodec
import im.yunluo7.hikaria.data.ChatDraft
import im.yunluo7.hikaria.data.ChatDraftCodec
import im.yunluo7.hikaria.data.DownloadedStickerPayload
import im.yunluo7.hikaria.data.DraftSyncSetResult
import im.yunluo7.hikaria.data.DraftSyncSnapshot
import im.yunluo7.hikaria.data.DraftSyncTransport
import im.yunluo7.hikaria.data.DraftSyncUpdateEvent
import im.yunluo7.hikaria.data.StickerSyncFileMeta
import im.yunluo7.hikaria.data.StickerSyncManifest
import im.yunluo7.hikaria.data.StickerSyncTransport
import im.yunluo7.hikaria.data.VoiceLoginQrResult
import im.yunluo7.hikaria.data.VoiceSignalingTransport
import im.yunluo7.hikaria.data.computeGroupFileCommitTimeoutMs
import im.yunluo7.hikaria.data.copyBoundedStreamToFile
import im.yunluo7.hikaria.data.readBoundedBytesOrThrow
import im.yunluo7.hikaria.data.readBoundedStringOrThrow
import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.VoiceCallJsonCodec
import im.yunluo7.hikaria.model.VoiceGroupCallStatus
import im.yunluo7.hikaria.model.VoiceIceServer
import im.yunluo7.hikaria.model.VoiceIncomingCall
import im.yunluo7.hikaria.model.VoiceParticipantsEvent
import im.yunluo7.hikaria.model.VoiceSidecarStatus
import im.yunluo7.hikaria.model.VoiceSignalMessage
import im.yunluo7.hikaria.model.VoiceStateEvent
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.BridgeServerUpdateApplyResult
import im.yunluo7.hikaria.model.BridgeServerUpdateInfo
import im.yunluo7.hikaria.model.BridgeServerUpdateLog
import im.yunluo7.hikaria.model.BridgeUpdateChannel
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.GroupProfile
import im.yunluo7.hikaria.model.HistorySyncAck
import im.yunluo7.hikaria.model.HistorySyncProgress
import im.yunluo7.hikaria.model.IgnoredChat
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageReactionUsersResult
import im.yunluo7.hikaria.model.MessageSearchCursor
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomHistoryFetchAck
import im.yunluo7.hikaria.model.RoomHistoryFetchProgress
import im.yunluo7.hikaria.model.ScheduledMessageCodec
import im.yunluo7.hikaria.model.ScheduledMessageItem
import im.yunluo7.hikaria.model.ScheduledMessagesSnapshot
import im.yunluo7.hikaria.model.ScheduledMessagesUpdateEvent
import im.yunluo7.hikaria.model.SelfProfile
import im.yunluo7.hikaria.model.StickerItem
import im.yunluo7.hikaria.model.SystemRequest
import im.yunluo7.hikaria.model.UserProfile
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Manager
import io.socket.client.Socket
import io.socket.emitter.Emitter
import io.socket.engineio.client.EngineIOException
import io.socket.engineio.client.transports.Polling
import io.socket.engineio.client.transports.WebSocket
import io.socket.thread.EventThread
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.Proxy
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class BridgeSocketEndpoint(
    val origin: String,
    val socketPath: String,
)

data class HandleRequestAck(
    val ok: Boolean,
    val error: String? = null,
)

enum class BridgeSendAckStatus {
    ACCEPTED,
    IN_FLIGHT,
    ALREADY_SENT,
    FAILED,
    UNKNOWN,
}

data class BridgeSendAck(
    val ok: Boolean,
    val status: BridgeSendAckStatus,
    val clientMsgId: String? = null,
    val messageId: String? = null,
    val startedAt: Long = 0L,
    val error: String? = null,
)

enum class BridgeSendStatus {
    UNKNOWN,
    IN_FLIGHT,
    SENT,
    FAILED,
}

data class BridgeSendStatusResult(
    val status: BridgeSendStatus,
    val clientMsgId: String? = null,
    val roomId: Long = 0L,
    val messageId: String? = null,
    val startedAt: Long = 0L,
    val completedAt: Long = 0L,
    val error: String? = null,
)

internal data class ParsedSendMessageConfirmed(
    val clientMsgId: String,
    val roomId: Long,
    val messageId: String,
)

interface BridgeCallbacks {
    fun onConnecting()
    fun onSocketConnected() = Unit
    fun onAuthenticating(protocolVersion: String)
    fun onAuthSucceeded(disableIdLogin: Boolean?) = Unit
    fun onNeedSetup(savedForm: BridgeLoginForm)
    fun onQrCodeReceived(dataUri: String)
    fun onSliderCaptcha(url: String)
    fun onDeviceVerify(url: String, deviceJson: String)
    fun onSmsVerifyRequired(phone: String, url: String)
    fun onLoginError(message: String)
    fun onOnlineData(
        account: OnlineAccountInfo,
        bridgeVersion: String,
        protocolVersion: String,
        searchCursor: Boolean,
        historyCursor: Boolean,
    )
    fun onSetAllRooms(rooms: List<Room>)
    fun onUpdateRoom(room: Room, markRead: Boolean)
    fun onSetAllChatGroups(groups: List<ChatGroup>)
    fun onAddMessage(roomId: Long, message: Message)
    fun onSetMessages(roomId: Long, messages: List<Message>)
    fun onDeleteMessage(messageId: String)
    fun onRemoveMessages(
        roomId: Long,
        messageIds: List<String>,
        replacementMessage: Message? = null,
    ) = Unit
    fun onRenewMessage(roomId: Long, messageId: String, partialObj: JSONObject)
    fun onRenewMessageUrl(messageId: String, url: String)
    fun onSyncRead(roomId: Long)
    fun onOnlineStateChanged(online: Boolean, offlineReason: String?)
    fun onServerNotice(text: String, isError: Boolean)
    fun onSendMessageFailed(roomId: Long, fileHash: String?, error: String, clientMsgId: String? = null) = Unit
    fun onSendMessageConfirmed(clientMsgId: String, roomId: Long, messageId: String) = Unit
    fun onSendMessageDedupCapabilityChanged(supported: Boolean) = Unit
    fun onSystemRequestReceived(request: SystemRequest) = Unit
    fun onNotifyEvent(event: BridgeNotifyEvent) = Unit
    fun onNotifyMessage(title: String, message: String) = Unit
    fun onNotificationCapabilitiesChanged(supportsNotifyMode: Boolean, supportsNotificationSync: Boolean) = Unit
    fun onReconnecting(attempt: Int) = Unit
    fun onHistorySyncCapabilityChanged(supported: Boolean) = Unit
    fun onHistorySyncProgress(progress: HistorySyncProgress) = Unit
    fun onRoomHistoryProgress(progress: RoomHistoryFetchProgress) = Unit
    fun onStickerSyncCapabilityChanged(supported: Boolean) = Unit
    fun onStickerSyncUpdated(revision: Long) = Unit
    fun onDraftSyncCapabilityChanged(supported: Boolean) = Unit
    fun onDraftSyncUpdated(event: DraftSyncUpdateEvent) = Unit
    fun onScheduledMessagesCapabilityChanged(supported: Boolean) = Unit
    fun onScheduledMessagesUpdated(event: ScheduledMessagesUpdateEvent) = Unit
    fun onAiAssistantSyncCapabilityChanged(supported: Boolean) = Unit
    fun onAiAssistantSyncUpdated(event: AiAssistantSyncEvent) = Unit
    fun onAiRuntimeCapabilityChanged(supported: Boolean) = Unit
    fun onAiWorkspaceCapabilityChanged(supported: Boolean) = Unit
    fun onAiWorkspaceUpdated(event: AiWorkspaceUpdateEvent) = Unit
    fun onAiWorkspaceTerminalCapabilityChanged(supported: Boolean) = Unit
    fun onAiWorkspaceTerminalUpdated(state: AiTerminalState) = Unit
    fun onAiConfigUpdated(config: AiConfig) = Unit
    fun onAiAssistantRuntimeStateUpdated(state: AiAssistantRuntimeStateSnapshot) = Unit
    fun onAiAssistantNotificationReceived(notification: AiAssistantRuntimeNotification) = Unit
    fun onAiSummaryStateUpdated(state: AiSummaryRoomState) = Unit
    fun onAiForwardSummaryStateUpdated(state: AiForwardSummaryState) = Unit
    fun onAiSearchProgressUpdated(progress: AiServerSearchProgress) = Unit
    fun onVoiceCallCapabilityChanged(supported: Boolean) = Unit
    fun onVoiceStatusUpdated(status: VoiceSidecarStatus) = Unit
    fun onVoiceIncomingCall(incoming: VoiceIncomingCall) = Unit
    fun onVoiceStateChanged(event: VoiceStateEvent) = Unit
    fun onVoiceSignalReceived(signal: VoiceSignalMessage) = Unit
    fun onVoiceGroupStatusesUpdated(statuses: List<VoiceGroupCallStatus>) = Unit
    fun onVoiceGroupCallStatusUpdated(status: VoiceGroupCallStatus) = Unit
    fun onVoiceParticipantsUpdated(event: VoiceParticipantsEvent) = Unit
    fun onServerUpdateCapabilityChanged(supported: Boolean) = Unit
    fun onServerUpdateStatus(info: BridgeServerUpdateInfo) = Unit
    fun onAuthFailed(reason: String)
    fun onConnectionError(reason: String)
    fun onDisconnected()
}

class BridgeClient(
    private val callbacks: BridgeCallbacks,
) {
    private val baseHttpClient: OkHttpClient = SharedHttpClients.baseClient.newBuilder()
        .retryOnConnectionFailure(true)
        .build()

    private val httpClient: OkHttpClient = buildSocketHttpClient(noProxy = false)
    private val localHttpClient: OkHttpClient = buildSocketHttpClient(noProxy = true)

    // Non-idempotent media upload POSTs disable retryOnConnectionFailure, so they must never
    // reuse idle keep-alive sockets (neither from baseHttpClient's Socket.IO polling pool nor
    // from prior uploads). OkHttp 4.x skips socket liveness probing for connections idle < 10s,
    // which collides with Node.js's 5s default keepAliveTimeout and surfaces "unexpected end of stream".
    private val uploadConnectionPool: ConnectionPool = ConnectionPool(0, 1, TimeUnit.SECONDS)

    private val uploadHttpClient: OkHttpClient = buildUploadHttpClient(noProxy = false)
    private val localUploadHttpClient: OkHttpClient = buildUploadHttpClient(noProxy = true)

    private val stickerSyncHttpClient: OkHttpClient = buildStickerSyncHttpClient(noProxy = false)
    private val localStickerSyncHttpClient: OkHttpClient = buildStickerSyncHttpClient(noProxy = true)

    private fun buildSocketHttpClient(noProxy: Boolean): OkHttpClient = baseHttpClient.newBuilder()
        .apply { if (noProxy) proxy(Proxy.NO_PROXY) }
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .build()

    private fun buildUploadHttpClient(noProxy: Boolean): OkHttpClient = baseHttpClient.newBuilder()
        .apply { if (noProxy) proxy(Proxy.NO_PROXY) }
        .connectionPool(uploadConnectionPool)
        .retryOnConnectionFailure(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .build()

    private fun buildStickerSyncHttpClient(noProxy: Boolean): OkHttpClient = baseHttpClient.newBuilder()
        .apply { if (noProxy) proxy(Proxy.NO_PROXY) }
        .retryOnConnectionFailure(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .build()

    internal fun buildMediaUploadPostRequest(url: String, jsonBody: String): Request =
        buildMediaUploadPostRequest(url = url, body = jsonBody.toRequestBody(JSON_MEDIA_TYPE))

    internal fun buildMediaUploadPostRequest(url: String, body: RequestBody): Request = Request.Builder()
        .url(url)
        .header("Connection", "close")
        .post(body)
        .build()

    internal fun uploadRetryOnConnectionFailureForTest(): Boolean =
        uploadHttpClient.retryOnConnectionFailure || localUploadHttpClient.retryOnConnectionFailure

    internal fun uploadClientsShareBaseConnectionPoolForTest(): Boolean =
        uploadHttpClient.connectionPool === baseHttpClient.connectionPool ||
            localUploadHttpClient.connectionPool === baseHttpClient.connectionPool

    internal fun stickerSyncRetryOnConnectionFailureForTest(): Boolean =
        stickerSyncHttpClient.retryOnConnectionFailure && localStickerSyncHttpClient.retryOnConnectionFailure

    internal fun baseHttpClientForTest(): OkHttpClient = baseHttpClient

    internal fun uploadHttpClientForTest(local: Boolean = true): OkHttpClient =
        if (local) localUploadHttpClient else uploadHttpClient

    // Strict-FIFO single-lane dispatcher offloading heavy Socket.IO JSON parsing off Engine.IO's EventThread
    // without allocating dedicated per-instance OS threads or breaking event ordering guarantees.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val inboundDispatcher = Dispatchers.Default.limitedParallelism(1)

    private val sessionGeneration = AtomicLong(0L)

    private inline fun dispatchInbound(
        expectedSocket: Socket,
        expectedGen: Long,
        crossinline block: () -> Unit,
    ) {
        inboundDispatcher.dispatch(
            EmptyCoroutineContext,
            Runnable {
                if (socket === expectedSocket && sessionGeneration.get() == expectedGen) {
                    block()
                }
            },
        )
    }

    private inline fun dispatchInboundTerminal(crossinline block: () -> Unit) {
        inboundDispatcher.dispatch(
            EmptyCoroutineContext,
            Runnable { block() },
        )
    }

    private val socketLock = Any()

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var reconnectAttemptListener: Emitter.Listener? = null

    @Volatile
    private var baseUrl: String = ""

    @Volatile
    private var selfUin: Long = 0L

    @Volatile
    private var bridgeVersion: String = ""

    @Volatile
    private var bridgeCommitSha: String = ""

    @Volatile
    private var bridgeShortSha: String = ""

    @Volatile
    private var bridgeBranch: String = ""

    @Volatile
    private var bridgeDeploymentMode: String = ""

    @Volatile
    var messageSanitizer: ((Message) -> Message)? = null

    private fun sanitizeIncoming(message: Message): Message =
        messageSanitizer?.invoke(message) ?: message

    private fun sanitizeIncoming(messages: List<Message>): List<Message> {
        val sanitizer = messageSanitizer ?: return messages
        return if (messages.isEmpty()) messages else messages.map(sanitizer)
    }

    @Volatile
    private var protocolVersion: String = BridgeConfig.PROTOCOL_VERSION

    @Volatile
    private var searchCursor: Boolean = false

    @Volatile
    private var multiKeywordSearch: Boolean = false

    fun supportsMultiKeywordSearch(): Boolean = multiKeywordSearch

    @Volatile
    private var historyCursor: Boolean = false

    @Volatile
    private var voiceCall: Boolean = false

    fun supportsVoiceCall(): Boolean = voiceCall

    @Volatile
    private var stickerSync: Boolean = false

    @Volatile
    private var draftSync: Boolean = false

    @Volatile
    private var scheduledMessages: Boolean = false

    @Volatile
    private var aiAssistantSync: Boolean = false

    @Volatile
    private var aiRuntime: Boolean = false

    @Volatile
    private var aiWorkspace: Boolean = false

    @Volatile
    private var aiWorkspaceTerminal: Boolean = false

    @Volatile
    private var supportsNotifyMode: Boolean = false

    @Volatile
    private var supportsNotificationSync: Boolean = false

    @Volatile
    private var supportsHistorySyncProgress: Boolean = false

    @Volatile
    private var supportsAccountConfig: Boolean = false

    @Volatile
    private var supportsMessageCalendar: Boolean = false

    @Volatile
    private var supportsMessageReactionUsers: Boolean = false

    @Volatile
    private var supportsSendMessageDedup: Boolean = false

    @Volatile
    private var supportsHikariaPrivateProtocol: Boolean = false

    @Volatile
    private var serverUpdate: Boolean = false

    @Volatile
    private var authenticated: Boolean = false

    private val connectionEpoch = AtomicLong(0L)

    internal var volatileEmitExecutorForTest: ((Runnable) -> Unit)? = null
    internal var volatileEmitHookForTest: ((Socket, String, Array<out Any?>) -> Unit)? = null
    internal var socketConnectedOverrideForTest: ((Socket) -> Boolean)? = null

    private fun isSocketConnected(s: Socket): Boolean =
        socketConnectedOverrideForTest?.invoke(s) ?: s.connected()

    val currentBaseUrl: String get() = baseUrl
    val currentSelfUin: Long get() = selfUin
    val currentBridgeVersion: String get() = bridgeVersion
    val currentBridgeCommitSha: String get() = bridgeCommitSha
    val currentBridgeShortSha: String get() = bridgeShortSha
    val currentBridgeBranch: String get() = bridgeBranch
    val currentBridgeDeploymentMode: String get() = bridgeDeploymentMode
    val isConnected: Boolean get() = socket?.let(::isSocketConnected) == true
    val isAuthenticated: Boolean get() = authenticated && isConnected
    val currentConnectionEpoch: Long get() = connectionEpoch.get()
    val hasActiveSocket: Boolean get() = socket != null
    val supportsStickerSync: Boolean get() = stickerSync && isConnected
    val supportsDraftSync: Boolean get() = draftSync && isConnected
    val supportsScheduledMessages: Boolean get() = scheduledMessages && isConnected
    val supportsAiAssistantSync: Boolean get() = aiAssistantSync && isConnected
    val supportsAiRuntime: Boolean get() = aiRuntime && isConnected
    val supportsAiWorkspace: Boolean get() = aiWorkspace && isConnected
    val supportsAiWorkspaceTerminal: Boolean get() = aiWorkspaceTerminal && isConnected
    val supportsHistorySyncProgressCapability: Boolean get() = supportsHistorySyncProgress && isConnected
    val supportsMessageCalendarCapability: Boolean get() = supportsMessageCalendar && isConnected
    val supportsMessageReactionUsersCapability: Boolean get() = supportsMessageReactionUsers && isConnected
    val supportsSendMessageDedupCapability: Boolean get() = supportsSendMessageDedup && isConnected
    val supportsHikariaPrivateProtocolCapability: Boolean get() = supportsHikariaPrivateProtocol && isConnected
    val supportsServerUpdate: Boolean get() = serverUpdate && isConnected

    internal fun setSocketAuthStateForTest(targetSocket: Socket?, isAuthed: Boolean) {
        socket = targetSocket
        authenticated = isAuthed
        if (isAuthed) {
            connectionEpoch.incrementAndGet()
        }
    }

    internal fun setSendMessageDedupForTest(supported: Boolean) {
        supportsSendMessageDedup = supported
    }

    internal fun setHikariaPrivateProtocolForTest(supported: Boolean) {
        supportsHikariaPrivateProtocol = supported
    }

    internal fun setServerUpdateCapabilityForTest(supported: Boolean) {
        serverUpdate = supported
    }

    internal fun registerSocketListenersForTest(targetSocket: Socket) {
        val gen = sessionGeneration.incrementAndGet()
        socket = targetSocket
        registerSocketListeners(targetSocket, "0".repeat(64), gen)
    }

    /**
     * Emits a non-idempotent event ONLY if the socket is still the active authenticated session
     * on Socket.IO's own [EventThread]. Because [EventThread.exec] executes [Socket.emit]
     * synchronously when already on EventThread while `s.connected() == true`, the packet can
     * never silently land in `Socket.sendBuffer` and replay after a future reconnect.
     */
    private fun emitVolatileIfAuthenticated(
        event: String,
        vararg args: Any?,
        expectedSocket: Socket? = null,
        onBeforeEmit: (() -> Unit)? = null,
        onRejected: (() -> Unit)? = null,
    ): Boolean {
        val s = expectedSocket ?: socket ?: return false
        val gen = sessionGeneration.get()
        val epoch = connectionEpoch.get()
        if (socket !== s || !authenticated || !isSocketConnected(s)) return false
        val executor = volatileEmitExecutorForTest ?: EventThread::exec
        executor.invoke(
            Runnable {
                if (
                    socket === s &&
                    sessionGeneration.get() == gen &&
                    connectionEpoch.get() == epoch &&
                    authenticated &&
                    isSocketConnected(s)
                ) {
                    onBeforeEmit?.invoke()
                    val hook = volatileEmitHookForTest
                    if (hook != null) {
                        hook.invoke(s, event, args)
                    } else {
                        s.emit(event, *args)
                    }
                } else {
                    onRejected?.invoke()
                }
            },
        )
        return true
    }

    private suspend fun emitVolatileIfAuthenticatedSuspend(
        event: String,
        vararg args: Any?,
        expectedSocket: Socket? = null,
        onBeforeEmit: (() -> Unit)? = null,
    ): Boolean {
        val s = expectedSocket ?: socket ?: return false
        val gen = sessionGeneration.get()
        val epoch = connectionEpoch.get()
        if (socket !== s || !authenticated || !isSocketConnected(s)) return false
        val executor = volatileEmitExecutorForTest ?: EventThread::exec
        return suspendCancellableCoroutine { cont ->
            executor.invoke(
                Runnable {
                    if (!cont.isActive) return@Runnable
                    if (
                        socket === s &&
                        sessionGeneration.get() == gen &&
                        connectionEpoch.get() == epoch &&
                        authenticated &&
                        isSocketConnected(s)
                    ) {
                        onBeforeEmit?.invoke()
                        val hook = volatileEmitHookForTest
                        if (hook != null) {
                            hook.invoke(s, event, args)
                        } else {
                            s.emit(event, *args)
                        }
                        if (cont.isActive) cont.resume(true)
                    } else {
                        if (cont.isActive) cont.resume(false)
                    }
                },
            )
        }
    }

    fun reconnectIfDisconnected() {
        val current = socket ?: return
        if (!current.connected()) {
            current.connect()
        }
    }

    fun setBackgroundMode(background: Boolean) {
        val current = socket ?: return
        current.io()?.reconnectionDelayMax(if (background) 30_000L else 10_000L)
    }

    fun connect(rawServerUrl: String, privateKeyHex: String) {
        val normalized = BridgeHealthClient.normalizeServerUrl(rawServerUrl)
        if (normalized == null) {
            disconnect()
            callbacks.onConnectionError("服务器地址无效")
            return
        }
        val cleanKey = Ed25519Auth.normalizePrivateKeyHex(privateKeyHex)
        if (!Ed25519Auth.isValidPrivateKeyHex(cleanKey)) {
            disconnect()
            callbacks.onAuthFailed("Ed25519 私钥格式无效（需要 64 位 hex）")
            return
        }
        val endpoint = resolveSocketEndpoint(normalized)
        if (endpoint == null) {
            disconnect()
            callbacks.onConnectionError("服务器地址无效")
            return
        }

        val activeSocket: Socket? = synchronized(socketLock) {
            disconnectLocked()
            baseUrl = normalized
            val activeHttp = if (BridgeHealthClient.isLocalAddress(normalized)) localHttpClient else httpClient
            val options = IO.Options().apply {
                path = endpoint.socketPath
                transports = arrayOf(Polling.NAME, WebSocket.NAME)
                upgrade = true
                rememberUpgrade = true
                forceNew = true
                reconnection = true
                reconnectionAttempts = Int.MAX_VALUE
                reconnectionDelay = 1200L
                reconnectionDelayMax = 10000L
                timeout = 10000L
                callFactory = activeHttp
                webSocketFactory = activeHttp
            }

            val created = runCatching { IO.socket(endpoint.origin, options) }.getOrNull()
            if (created == null) {
                baseUrl = ""
                null
            } else {
                val gen = sessionGeneration.incrementAndGet()
                socket = created
                registerSocketListeners(created, cleanKey, gen)
                created
            }
        }
        if (activeSocket == null) {
            callbacks.onConnectionError("服务器地址无效")
            return
        }
        callbacks.onConnecting()
        activeSocket.connect()
    }

    fun disconnect() {
        synchronized(socketLock) {
            disconnectLocked()
        }
    }

    /**
     * Evicts idle HTTP connections held by this client's pools (safe to call while connected or
     * in background/idle memory trim).
     */
    fun evictIdleConnections() {
        runCatching { baseHttpClient.connectionPool.evictAll() }
        runCatching { uploadConnectionPool.evictAll() }
    }

    /**
     * Disconnects the active Socket.IO session and evicts idle HTTP connections. Call when
     * tearing down a [BridgeClient] (e.g., account switch or app shutdown).
     */
    fun close() {
        disconnect()
        evictIdleConnections()
    }

    private fun disconnectLocked() {
        val current = socket
        val listener = reconnectAttemptListener
        sessionGeneration.incrementAndGet()
        authenticated = false
        socket = null
        reconnectAttemptListener = null
        selfUin = 0L
        multiKeywordSearch = false
        stickerSync = false
        draftSync = false
        scheduledMessages = false
        aiAssistantSync = false
        aiRuntime = false
        aiWorkspace = false
        aiWorkspaceTerminal = false
        supportsNotifyMode = false
        supportsNotificationSync = false
        supportsHistorySyncProgress = false
        supportsAccountConfig = false
        supportsMessageCalendar = false
        supportsMessageReactionUsers = false
        supportsSendMessageDedup = false
        supportsHikariaPrivateProtocol = false
        serverUpdate = false
        bridgeCommitSha = ""
        bridgeShortSha = ""
        bridgeBranch = ""
        bridgeDeploymentMode = ""
        if (current != null && listener != null) {
            current.io()?.off(Manager.EVENT_RECONNECT_ATTEMPT, listener)
        }
        current?.off()
        current?.disconnect()
    }

    private fun registerSocketListeners(s: Socket, privateKeyHex: String, gen: Long) {
        val attemptListener = Emitter.Listener { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@Listener
            val attempt = (args.firstOrNull() as? Number)?.toInt() ?: 1
            dispatchInbound(s, gen) { callbacks.onReconnecting(attempt) }
        }
        reconnectAttemptListener = attemptListener
        s.io()?.on(Manager.EVENT_RECONNECT_ATTEMPT, attemptListener)

        s.on(Socket.EVENT_CONNECT) {
            if (socket !== s || sessionGeneration.get() != gen) return@on
            authenticated = false
            dispatchInbound(s, gen) { callbacks.onSocketConnected() }
        }

        s.on(Socket.EVENT_CONNECT_ERROR) { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            authenticated = false
            val reason = formatConnectError(args.firstOrNull())
            dispatchInbound(s, gen) { callbacks.onConnectionError(reason) }
        }

        s.on(Socket.EVENT_DISCONNECT) {
            if (socket !== s || sessionGeneration.get() != gen) return@on
            authenticated = false
            dispatchInbound(s, gen) { callbacks.onDisconnected() }
        }

        s.on("requireAuth") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            authenticated = false
            val salt = args.getOrNull(0)?.toString().orEmpty()
            val verObj = args.getOrNull(1) as? JSONObject
            val nextBridgeVersion = verObj?.optString("version", "").orEmpty()
            val nextProtocolVersion = verObj?.optString("protocolVersion", BridgeConfig.PROTOCOL_VERSION)
                .orEmpty()
                .ifBlank { BridgeConfig.PROTOCOL_VERSION }
            val nextCommitSha = verObj?.optCleanHeaderString("commitSha").orEmpty()
            val nextShortSha = verObj?.optCleanHeaderString("shortSha").orEmpty().ifEmpty { nextCommitSha.take(7) }
            val nextBranch = verObj?.optCleanHeaderString("branch").orEmpty()
            val nextDeploymentMode = verObj?.optCleanHeaderString("deploymentMode").orEmpty()
            bridgeVersion = nextBridgeVersion
            protocolVersion = nextProtocolVersion
            bridgeCommitSha = nextCommitSha
            bridgeShortSha = nextShortSha
            bridgeBranch = nextBranch
            bridgeDeploymentMode = nextDeploymentMode
            dispatchInbound(s, gen) {
                callbacks.onAuthenticating(nextProtocolVersion)
                runCatching {
                    Ed25519Auth.signChallengeHex(salt, privateKeyHex)
                }.onSuccess { signatureHex ->
                    if (socket === s && sessionGeneration.get() == gen) {
                        s.emit("auth", signatureHex, "main", true)
                    }
                }.onFailure { err ->
                    synchronized(socketLock) {
                        if (socket === s) disconnectLocked()
                    }
                    callbacks.onAuthFailed(err.message ?: "挑战签名失败")
                }
            }
        }

        s.on("authSucceed") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            authenticated = true
            connectionEpoch.incrementAndGet()
            val cap = args.firstOrNull() as? JSONObject
            val nextSearchCursor = cap?.optBoolean("searchCursor", false) == true
            val nextMultiKeywordSearch = cap?.optBoolean("multiKeywordSearch", false) == true
            val nextHistoryCursor = cap?.optBoolean("historyCursor", false) == true
            val nextStickerSync = cap?.optBoolean("stickerSync", false) == true
            val nextDraftSync = cap?.optBoolean("draftSync", false) == true
            val nextScheduledMessages = cap?.optBoolean("scheduledMessages", false) == true
            val nextAiAssistantSync = cap?.optBoolean("aiAssistantSync", false) == true
            val nextAiRuntime = cap?.optBoolean("aiRuntime", false) == true
            val nextAiWorkspace = cap?.optBoolean("aiWorkspace", false) == true
            val nextAiWorkspaceTerminal = cap?.optBoolean("aiWorkspaceTerminal", false) == true
            val nextNotifyMode = cap?.optBoolean("notifyMode", false) == true
            val nextNotificationSync = cap?.optBoolean("syncNotificationSettings", false) == true
            val nextHistorySyncProgress = cap?.optBoolean("historySyncProgress", false) == true
            val nextAccountConfig = cap?.optBoolean("accountConfig", false) == true
            val nextMessageCalendar = cap?.optBoolean("messageCalendar", false) == true
            val nextMessageReactionUsers = cap?.optBoolean("messageReactionUsers", false) == true
            val nextSendMessageDedup = cap?.optBoolean("sendMessageDedup", false) == true
            val nextHikariaPrivateProtocol = cap?.optBoolean("hikariaPrivateProtocol", false) == true
            val nextVoiceCall = cap?.optBoolean("voiceCall", false) == true
            val nextServerUpdate = cap?.optBoolean("serverUpdate", false) == true
            val disableIdLogin = if (cap?.has("disabledFeatures") == true) {
                val features = cap.optJSONArray("disabledFeatures")
                var disabled = false
                if (features != null) {
                    for (i in 0 until features.length()) {
                        if (features.optString(i, "").equals("IdLogin", ignoreCase = true)) {
                            disabled = true
                            break
                        }
                    }
                }
                disabled
            } else {
                null
            }
            searchCursor = nextSearchCursor
            multiKeywordSearch = nextMultiKeywordSearch
            historyCursor = nextHistoryCursor
            stickerSync = nextStickerSync
            draftSync = nextDraftSync
            scheduledMessages = nextScheduledMessages
            aiAssistantSync = nextAiAssistantSync
            aiRuntime = nextAiRuntime
            aiWorkspace = nextAiWorkspace
            aiWorkspaceTerminal = nextAiWorkspaceTerminal
            supportsNotifyMode = nextNotifyMode
            supportsNotificationSync = nextNotificationSync
            supportsHistorySyncProgress = nextHistorySyncProgress
            supportsAccountConfig = nextAccountConfig
            supportsMessageCalendar = nextMessageCalendar
            supportsMessageReactionUsers = nextMessageReactionUsers
            supportsSendMessageDedup = nextSendMessageDedup
            supportsHikariaPrivateProtocol = nextHikariaPrivateProtocol
            voiceCall = nextVoiceCall
            serverUpdate = nextServerUpdate
            dispatchInbound(s, gen) {
                callbacks.onAuthSucceeded(disableIdLogin)
                callbacks.onSendMessageDedupCapabilityChanged(nextSendMessageDedup)
                callbacks.onStickerSyncCapabilityChanged(nextStickerSync)
                callbacks.onDraftSyncCapabilityChanged(nextDraftSync)
                callbacks.onScheduledMessagesCapabilityChanged(nextScheduledMessages)
                callbacks.onAiAssistantSyncCapabilityChanged(nextAiAssistantSync)
                callbacks.onAiRuntimeCapabilityChanged(nextAiRuntime)
                callbacks.onAiWorkspaceCapabilityChanged(nextAiWorkspace)
                callbacks.onAiWorkspaceTerminalCapabilityChanged(nextAiWorkspaceTerminal)
                callbacks.onNotificationCapabilitiesChanged(nextNotifyMode, nextNotificationSync)
                callbacks.onHistorySyncCapabilityChanged(nextHistorySyncProgress)
                callbacks.onVoiceCallCapabilityChanged(nextVoiceCall)
                callbacks.onServerUpdateCapabilityChanged(nextServerUpdate)
            }
        }

        s.on("authFailed") {
            if (socket !== s || sessionGeneration.get() != gen) return@on
            synchronized(socketLock) {
                if (socket === s) disconnectLocked()
            }
            dispatchInboundTerminal {
                callbacks.onAuthFailed("Ed25519 鉴权失败，请检查私钥与服务端公钥是否匹配")
            }
        }

        s.on("requestSetup") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val accountObj = args.firstOrNull() as? JSONObject
            dispatchInbound(s, gen) {
                callbacks.onNeedSetup(BridgeJsonMapper.parseSetupAccount(accountObj))
            }
        }

        s.on("login-qrcodeLogin") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val raw = args.firstOrNull()
            val url = if (raw == null || raw == JSONObject.NULL) "" else raw.toString().trim()
            if (url.isNotBlank() && !url.equals("null", ignoreCase = true)) {
                dispatchInbound(s, gen) { callbacks.onQrCodeReceived(url) }
            }
        }

        s.on("login-smsCodeVerify") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val dev = args.firstOrNull() as? JSONObject
            val phone = dev?.optString("phone", "").orEmpty()
            val url = dev?.optString("url", "").orEmpty()
            dispatchInbound(s, gen) { callbacks.onSmsVerifyRequired(phone, url) }
        }

        s.on("login-error") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val msg = args.firstOrNull()?.toString().orEmpty().ifBlank { "登录失败" }
            dispatchInbound(s, gen) { callbacks.onLoginError(msg) }
        }

        s.on("login-slider") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val url = args.firstOrNull()?.toString().orEmpty()
            if (url.isNotBlank()) {
                dispatchInbound(s, gen) { callbacks.onSliderCaptcha(url) }
            }
        }

        s.on("login-verify") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                val url = obj.optString("url", "")
                val deviceJson = obj.optJSONObject("device")?.toString() ?: "{}"
                if (url.isNotBlank()) callbacks.onDeviceVerify(url, deviceJson)
            }
        }

        s.on("onlineData") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            val uinImmediate = obj.optLong("uin", 0L)
            selfUin = uinImmediate
            val snapBridgeVersion = bridgeVersion
            val snapProtocolVersion = protocolVersion
            val snapSearchCursor = searchCursor
            val snapHistoryCursor = historyCursor
            dispatchInbound(s, gen) {
                val account = BridgeJsonMapper.parseOnlineData(obj)
                selfUin = account.uin
                callbacks.onOnlineData(
                    account = account,
                    bridgeVersion = snapBridgeVersion,
                    protocolVersion = snapProtocolVersion,
                    searchCursor = snapSearchCursor,
                    historyCursor = snapHistoryCursor,
                )
            }
        }

        s.on("setAllRooms") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val arr = args.firstOrNull() as? JSONArray
            dispatchInbound(s, gen) {
                callbacks.onSetAllRooms(BridgeJsonMapper.parseRoomsArray(arr))
            }
        }

        s.on("updateRoom") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.getOrNull(0) as? JSONObject ?: return@on
            val markRead = args.getOrNull(1) as? Boolean ?: true
            dispatchInbound(s, gen) {
                callbacks.onUpdateRoom(BridgeJsonMapper.parseRoom(obj), markRead)
            }
        }

        s.on("setAllChatGroups") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val arr = args.firstOrNull() as? JSONArray
            dispatchInbound(s, gen) {
                callbacks.onSetAllChatGroups(BridgeJsonMapper.parseChatGroupsArray(arr))
            }
        }

        s.on("addMessage") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            val snapBaseUrl = baseUrl
            dispatchInbound(s, gen) {
                val roomId = obj.optLong("roomId", 0L)
                val msgObj = obj.optJSONObject("message") ?: return@dispatchInbound
                val message = sanitizeIncoming(BridgeJsonMapper.parseMessage(msgObj, roomId, selfUin, snapBaseUrl))
                callbacks.onAddMessage(roomId, message)
            }
        }

        s.on("setMessages") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            val snapBaseUrl = baseUrl
            dispatchInbound(s, gen) {
                val roomId = obj.optLong("roomId", 0L)
                val arr = obj.optJSONArray("messages")
                val messages = sanitizeIncoming(BridgeJsonMapper.parseMessagesArray(arr, roomId, selfUin, snapBaseUrl))
                callbacks.onSetMessages(roomId, messages)
            }
        }

        s.on("deleteMessage") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val msgId = args.firstOrNull()?.takeUnless { it == JSONObject.NULL }?.toString() ?: return@on
            dispatchInbound(s, gen) { callbacks.onDeleteMessage(msgId) }
        }

        s.on("removeMessages") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            val snapBaseUrl = baseUrl
            dispatchInbound(s, gen) {
                val roomId = obj.optLong("roomId", 0L)
                val arr = obj.optJSONArray("messageIds") ?: return@dispatchInbound
                val ids = buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val raw = arr.opt(i)
                        if (raw != null && raw != JSONObject.NULL) {
                            val sId = raw.toString()
                            if (sId.isNotEmpty()) add(sId)
                        }
                    }
                }
                val replacementMessage = obj.optJSONObject("replacementMessage")?.let {
                    sanitizeIncoming(listOf(BridgeJsonMapper.parseMessage(it, roomId, selfUin, snapBaseUrl))).firstOrNull()
                }
                if (ids.isNotEmpty()) {
                    callbacks.onRemoveMessages(roomId, ids, replacementMessage)
                }
            }
        }

        s.on("renewMessage") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                val roomId = obj.optLong("roomId", 0L)
                val rawId = obj.opt("messageId")
                val msgId = if (rawId == null || rawId == JSONObject.NULL) return@dispatchInbound else rawId.toString()
                val partial = obj.optJSONObject("message") ?: return@dispatchInbound
                callbacks.onRenewMessage(roomId, msgId, partial)
            }
        }

        s.on("renewMessageURL") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            val snapBaseUrl = baseUrl
            dispatchInbound(s, gen) {
                val rawId = obj.opt("messageId")
                val msgId = if (rawId == null || rawId == JSONObject.NULL) return@dispatchInbound else rawId.toString()
                val rawUrl = if (!obj.has("URL") || obj.isNull("URL")) "" else obj.optString("URL", "")
                val url = BridgeJsonMapper.resolveBridgeAssetUrl(rawUrl, snapBaseUrl)
                if (url.isNotBlank()) callbacks.onRenewMessageUrl(msgId, url)
            }
        }

        s.on("syncRead") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val roomId = (args.firstOrNull() as? Number)?.toLong()
                ?: args.firstOrNull()?.toString()?.toLongOrNull()
                ?: return@on
            dispatchInbound(s, gen) { callbacks.onSyncRead(roomId) }
        }

        s.on("setOnline") {
            if (socket !== s || sessionGeneration.get() != gen) return@on
            dispatchInbound(s, gen) { callbacks.onOnlineStateChanged(true, null) }
        }

        s.on("setOffline") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val reason = args.firstOrNull()?.takeUnless { it == JSONObject.NULL }?.toString()
            dispatchInbound(s, gen) { callbacks.onOnlineStateChanged(false, reason) }
        }

        s.on("message") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val text = args.firstOrNull()?.takeUnless { it == JSONObject.NULL }?.toString()?.takeIf { it.isNotBlank() }
                ?: return@on
            dispatchInbound(s, gen) { callbacks.onServerNotice(text, isError = false) }
        }

        s.on("messageSuccess") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val text = args.firstOrNull()?.takeUnless { it == JSONObject.NULL }?.toString()?.takeIf { it.isNotBlank() }
                ?: return@on
            dispatchInbound(s, gen) { callbacks.onServerNotice(text, isError = false) }
        }

        s.on("messageError") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val text = args.firstOrNull()?.takeUnless { it == JSONObject.NULL }?.toString()?.takeIf { it.isNotBlank() }
                ?: return@on
            dispatchInbound(s, gen) { callbacks.onServerNotice(text, isError = true) }
        }

        s.on("sendMessageFailed") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                val roomId = obj.optLong("roomId", 0L)
                if (roomId == 0L) return@dispatchInbound
                val fileHash = obj.optString("fileHash", "").takeIf { it.isNotBlank() && it != "null" }
                val clientMsgId = obj.optString("clientMsgId", "").takeIf { it.isNotBlank() && it != "null" }
                val error = obj.optString("error", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                callbacks.onSendMessageFailed(roomId, fileHash, error, clientMsgId)
            }
        }

        s.on("sendMessageConfirmed") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                val parsed = parseSendMessageConfirmed(obj) ?: return@dispatchInbound
                callbacks.onSendMessageConfirmed(parsed.clientMsgId, parsed.roomId, parsed.messageId)
            }
        }

        s.on("notifyError") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val firstArg = args.firstOrNull()
            dispatchInbound(s, gen) {
                val obj = firstArg as? JSONObject
                val msg = obj?.let { if (!it.has("message") || it.isNull("message")) "" else it.optString("message", "") }
                    .orEmpty()
                    .ifBlank { firstArg?.takeUnless { it == JSONObject.NULL }?.toString().orEmpty() }
                if (msg.isNotBlank()) callbacks.onServerNotice(msg, isError = true)
            }
        }

        s.on("notify") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            val snapBaseUrl = baseUrl
            dispatchInbound(s, gen) {
                val event = BridgeJsonMapper.parseNotifyEvent(obj, snapBaseUrl) ?: return@dispatchInbound
                callbacks.onNotifyEvent(event)
            }
        }

        s.on("notifyMessage") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                val title = if (!obj.has("title") || obj.isNull("title")) "" else obj.optString("title", "")
                val message = if (!obj.has("message") || obj.isNull("message")) "" else obj.optString("message", "")
                if (message.isNotBlank()) callbacks.onNotifyMessage(title, message)
            }
        }

        s.on("fatal") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val msg = args.firstOrNull()?.takeUnless { it == JSONObject.NULL }?.toString()
                .orEmpty()
                .ifBlank { "服务端发生致命错误" }
            dispatchInbound(s, gen) { callbacks.onConnectionError(msg) }
        }

        s.on("sendAddRequest") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                val req = BridgeJsonMapper.parseSystemRequest(obj)
                if (req.flag.isNotBlank()) {
                    callbacks.onSystemRequestReceived(req)
                }
            }
        }

        s.on("stickerSyncUpdated") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject
            val rev = obj?.optLong("revision", 0L) ?: 0L
            dispatchInbound(s, gen) { callbacks.onStickerSyncUpdated(rev) }
        }

        s.on("draftSyncUpdated") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                ChatDraftCodec.parseUpdateEvent(obj)?.let { event ->
                    callbacks.onDraftSyncUpdated(event)
                }
            }
        }

        s.on("scheduledMessagesUpdated") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                ScheduledMessageCodec.parseUpdateEvent(obj)?.let { event ->
                    callbacks.onScheduledMessagesUpdated(event)
                }
            }
        }

        s.on("aiAssistantUpdated") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                AiAssistantCodec.decodeSyncEvent(obj)?.let { event ->
                    callbacks.onAiAssistantSyncUpdated(event)
                }
            }
        }

        s.on("aiConfigUpdated") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                callbacks.onAiConfigUpdated(AiConfigCodec.decode(obj))
            }
        }

        s.on("aiWorkspaceUpdated") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                callbacks.onAiWorkspaceUpdated(
                    AiWorkspaceUpdateEvent(
                        assistantId = obj.optString("assistantId", AiAssistantIds.PRIMARY_ASSISTANT_ID)
                            .trim().ifEmpty { AiAssistantIds.PRIMARY_ASSISTANT_ID },
                        revision = obj.optLong("revision", 0L),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                    ),
                )
            }
        }

        s.on("aiWorkspaceTerminalUpdated") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                callbacks.onAiWorkspaceTerminalUpdated(AiAssistantCodec.decodeTerminalState(obj))
            }
        }

        s.on("aiAssistantRuntimeState") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                callbacks.onAiAssistantRuntimeStateUpdated(parseAiRuntimeState(obj))
            }
        }

        s.on("aiAssistantNotification") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                callbacks.onAiAssistantNotificationReceived(
                    AiAssistantRuntimeNotification(
                        assistantId = obj.optString("assistantId", "primary"),
                        roomId = obj.optLong("roomId", 900_000_000_000_001L),
                        messageId = obj.optString("messageId", ""),
                        title = obj.optString("title", "Hikaria 助手"),
                        preview = obj.optString("preview", ""),
                        briefingTaskId = obj.optString("briefingTaskId", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    ),
                )
            }
        }

        s.on("aiSummaryUpdated") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                parseAiServerSummaryState(obj)?.let { st ->
                    callbacks.onAiSummaryStateUpdated(st)
                }
            }
        }

        s.on("aiForwardSummaryUpdated") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                parseAiServerForwardSummaryState(obj)?.let { st ->
                    callbacks.onAiForwardSummaryStateUpdated(st)
                }
            }
        }

        s.on("aiSearchProgress") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                parseAiServerSearchProgress(obj)?.let { prog ->
                    callbacks.onAiSearchProgressUpdated(prog)
                }
            }
        }

        s.on("historySyncProgress") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                callbacks.onHistorySyncProgress(BridgeJsonMapper.parseHistorySyncProgress(obj))
            }
        }

        s.on("roomHistoryProgress") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                val progress = BridgeJsonMapper.parseRoomHistoryFetchProgress(obj)
                if (progress.roomId != 0L) {
                    callbacks.onRoomHistoryProgress(progress)
                }
            }
        }

        s.on("voice:status") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                callbacks.onVoiceStatusUpdated(VoiceCallJsonCodec.parseStatus(obj))
            }
        }

        s.on("voice:incoming") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                VoiceCallJsonCodec.parseIncoming(obj)?.let { incoming ->
                    callbacks.onVoiceIncomingCall(incoming)
                }
            }
        }

        s.on("voice:stateChanged") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                VoiceCallJsonCodec.parseStateEvent(obj, s.id())?.let { evt ->
                    callbacks.onVoiceStateChanged(evt)
                }
            }
        }

        s.on("voice:webrtcSignal") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                VoiceCallJsonCodec.parseSignal(obj)?.let { signal ->
                    callbacks.onVoiceSignalReceived(signal)
                }
            }
        }

        s.on("voice:groupStatuses") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                val list = VoiceCallJsonCodec.parseGroupCallStatuses(obj.optJSONArray("statuses"))
                callbacks.onVoiceGroupStatusesUpdated(list)
            }
        }

        s.on("voice:groupCallStatus") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                VoiceCallJsonCodec.parseGroupCallStatus(obj)?.let { status ->
                    callbacks.onVoiceGroupCallStatusUpdated(status)
                }
            }
        }

        s.on("voice:participants") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                VoiceCallJsonCodec.parseParticipantsEvent(obj)?.let { evt ->
                    callbacks.onVoiceParticipantsUpdated(evt)
                }
            }
        }

        s.on("serverUpdate:status") { args ->
            if (socket !== s || sessionGeneration.get() != gen) return@on
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            dispatchInbound(s, gen) {
                BridgeUpdateCodec.parseUpdateInfo(obj)?.let { info ->
                    callbacks.onServerUpdateStatus(info)
                }
            }
        }
    }

    suspend fun fetchMessages(
        roomId: Long,
        beforeTime: Long? = null,
        beforeId: String? = null,
        afterTime: Long? = null,
        afterId: String? = null,
        timeoutMs: Long = 20_000L,
    ): Result<List<Message>> {
        val s = socket?.takeIf { authenticated && it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val options = JSONObject().apply {
            if (beforeTime != null && !beforeId.isNullOrBlank()) {
                put(
                    "before",
                    JSONObject().apply {
                        put("time", beforeTime)
                        put("id", beforeId)
                    },
                )
            } else if (afterTime != null && !afterId.isNullOrBlank()) {
                put(
                    "after",
                    JSONObject().apply {
                        put("time", afterTime)
                        put("id", afterId)
                    },
                )
            }
        }
        val ackArgs = withTimeoutOrNull(timeoutMs.coerceAtLeast(1_000L)) {
            suspendCancellableCoroutine<Array<Any?>> { cont ->
                s.emit(
                    "fetchMessages",
                    roomId,
                    options,
                    createCancellableAck(cont) { args ->
                        if (cont.isActive) {
                            cont.resume(args)
                        }
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取消息超时"))
        val response = ackArgs.firstOrNull() as? JSONArray
            ?: return Result.failure(IllegalStateException("拉取消息失败：Bifröst 返回数据无效"))

        return Result.success(
            withContext(Dispatchers.IO) {
                sanitizeIncoming(BridgeJsonMapper.parseMessagesArray(response, roomId, selfUin, baseUrl))
            },
        )
    }

    suspend fun fetchFriends(): List<ContactItem> {
        val s = socket?.takeIf { it.connected() } ?: return emptyList()
        val arr = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "getFriendsFallback",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return emptyList()
        return withContext(Dispatchers.Default) {
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(BridgeJsonMapper.parseFriend(it)) }
                }
            }
        }
    }

    suspend fun fetchGroups(): List<ContactItem> {
        val s = socket?.takeIf { it.connected() } ?: return emptyList()
        val arr = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "getGroups",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return emptyList()
        return withContext(Dispatchers.Default) {
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(BridgeJsonMapper.parseGroup(it)) }
                }
            }
        }
    }

    private fun buildSendMessageAckCallback(onAck: ((BridgeSendAck) -> Unit)?): Ack? {
        if (onAck == null || !supportsSendMessageDedup) return null
        return Ack { ackArgs ->
            val parsed = parseBridgeSendAck(ackArgs.firstOrNull() as? JSONObject)
            if (parsed != null) {
                onAck(parsed)
            }
        }
    }

    suspend fun querySendMessageStatus(
        clientMsgId: String,
        timeoutMs: Long = 6_000L,
    ): Result<BridgeSendStatusResult> {
        val cleanId = clientMsgId.trim()
        if (cleanId.isEmpty()) {
            return Result.success(BridgeSendStatusResult(status = BridgeSendStatus.UNKNOWN))
        }
        val s = socket?.takeIf { authenticated && isSocketConnected(it) }
            ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val respObj = withTimeoutOrNull(timeoutMs.coerceAtLeast(1_000L)) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getSendMessageStatus",
                    cleanId,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) {
                            cont.resume(ackArgs.firstOrNull() as? JSONObject)
                        }
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("查询发送状态超时"))
        return Result.success(parseBridgeSendStatusResult(respObj, fallbackClientMsgId = cleanId))
    }

    fun sendTextMessage(
        roomId: Long,
        content: String,
        replyTo: Message?,
        atMentions: List<AtMention> = emptyList(),
        clientMsgId: String? = null,
        hikariaMarkdown: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onRejected: (() -> Unit)? = null,
    ): Boolean {
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = roomId,
            content = content,
            replyTo = replyTo,
            atMentions = atMentions,
            clientMsgId = clientMsgId,
            hikariaMarkdown = hikariaMarkdown,
        )
        val ack = buildSendMessageAckCallback(onAck)
        return if (ack != null) {
            emitVolatileIfAuthenticated("sendMessage", payload, ack, onRejected = onRejected)
        } else {
            emitVolatileIfAuthenticated("sendMessage", payload, onRejected = onRejected)
        }
    }

    suspend fun sendImageMessage(
        roomId: Long,
        imageBytes: ByteArray,
        mimeType: String,
        caption: String,
        replyTo: Message?,
        atMentions: List<AtMention> = emptyList(),
        sticker: Boolean = false,
        imageSummary: String? = null,
        original: Boolean = false,
        clientMsgId: String? = null,
        hikariaMarkdown: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onFileHashReady: ((String) -> Unit)? = null,
        onHttpPostStarted: (() -> Unit)? = null,
    ): Result<Unit> = sendMediaViaHttp(
        roomId = roomId,
        bytes = imageBytes,
        mimeType = mimeType,
        caption = caption,
        replyTo = replyTo,
        atMentions = atMentions,
        sticker = sticker,
        imageSummary = imageSummary,
        original = original,
        clientMsgId = clientMsgId,
        hikariaMarkdown = hikariaMarkdown,
        onAck = onAck,
        onFileHashReady = onFileHashReady,
        onHttpPostStarted = onHttpPostStarted,
        tooLargeMessage = if (sticker) "表情过大，无法发送" else "图片过大，无法发送",
        timeoutMessage = if (sticker) "获取表情上传 Token 超时" else "获取图片上传 Token 超时",
    )

    suspend fun sendAudioMessage(
        roomId: Long,
        audioBytes: ByteArray,
        mimeType: String,
        replyTo: Message?,
        clientMsgId: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onFileHashReady: ((String) -> Unit)? = null,
        onHttpPostStarted: (() -> Unit)? = null,
    ): Result<Unit> = sendMediaViaHttp(
        roomId = roomId,
        bytes = audioBytes,
        mimeType = mimeType,
        caption = "",
        replyTo = replyTo,
        atMentions = emptyList(),
        sticker = false,
        imageSummary = null,
        original = false,
        clientMsgId = clientMsgId,
        onAck = onAck,
        onFileHashReady = onFileHashReady,
        onHttpPostStarted = onHttpPostStarted,
        tooLargeMessage = "语音过大，无法发送",
        timeoutMessage = "获取语音上传 Token 超时",
    )

    private suspend fun sendMediaViaHttp(
        roomId: Long,
        bytes: ByteArray,
        mimeType: String,
        caption: String,
        replyTo: Message?,
        atMentions: List<AtMention>,
        sticker: Boolean = false,
        imageSummary: String? = null,
        original: Boolean = false,
        clientMsgId: String? = null,
        hikariaMarkdown: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onFileHashReady: ((String) -> Unit)? = null,
        onHttpPostStarted: (() -> Unit)? = null,
        tooLargeMessage: String,
        timeoutMessage: String,
    ): Result<Unit> {
        val s = socket?.takeIf { authenticated && it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val token = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                s.emit(
                    "requestToken",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull()?.toString())
                    },
                )
            }
        }?.takeIf { it.isNotBlank() } ?: return Result.failure(IllegalStateException(timeoutMessage))

        return withContext(Dispatchers.IO) {
            try {
                currentCoroutineContext().ensureActive()
                onFileHashReady?.let { callback ->
                    callback(BridgeJsonMapper.sha256LowerHex(bytes))
                }
                val sentinel = newStreamingMediaSentinel()
                val payload = BridgeJsonMapper.buildSendMessagePayload(
                    roomId = roomId,
                    content = caption,
                    replyTo = replyTo,
                    mediaBase64 = listOf(sentinel to mimeType),
                    sticker = sticker,
                    atMentions = atMentions,
                    audioFileMeta = if (mimeType.startsWith("audio/", ignoreCase = true)) {
                        mimeType to bytes.size.toLong()
                    } else {
                        null
                    },
                    imageSummary = imageSummary,
                    originalImage = original,
                    clientMsgId = clientMsgId,
                    hikariaMarkdown = hikariaMarkdown,
                )
                val requestBody = createStreamingMediaJsonBody(
                    payloadTemplate = payload,
                    sentinel = sentinel,
                    mediaBytes = bytes,
                    mimeType = mimeType,
                )
                val request = buildMediaUploadPostRequest(
                    url = "${baseUrl.trimEnd('/')}/api/$token/sendMessage",
                    body = requestBody,
                )
                val activeUpload = if (BridgeHealthClient.isLocalAddress(baseUrl)) localUploadHttpClient else uploadHttpClient
                currentCoroutineContext().ensureActive()
                val call = activeUpload.newCall(request)
                onHttpPostStarted?.invoke()
                val response = suspendCancellableCoroutine<Response> { cont ->
                    cont.invokeOnCancellation { call.cancel() }
                    call.enqueue(
                        object : Callback {
                            override fun onFailure(call: Call, e: IOException) {
                                if (cont.isActive) cont.resumeWithException(e)
                            }

                            override fun onResponse(call: Call, response: Response) {
                                if (cont.isActive) {
                                    cont.resume(response)
                                } else {
                                    response.close()
                                }
                            }
                        },
                    )
                }
                response.use { res ->
                    if (!res.isSuccessful) {
                        val msg = if (res.code == 413) tooLargeMessage else "HTTP ${res.code}"
                        throw IllegalStateException(msg)
                    }
                    if (onAck != null) {
                        val bodyText = runCatching {
                            readBoundedStringOrThrow(
                                body = res.body,
                                maxBytes = MAX_HTTP_JSON_RESPONSE_BYTES,
                                tooLargeMessage = "消息发送回执过大",
                            )
                        }.getOrNull()?.trim().orEmpty()
                        if (bodyText.startsWith("{")) {
                            val parsed = runCatching { parseBridgeSendAck(JSONObject(bodyText)) }.getOrNull()
                            if (parsed != null) {
                                onAck(parsed)
                            }
                        }
                    }
                }
                Result.success(Unit)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    private suspend fun waitForSocketConnected(maxWaitMs: Long = 15_000L): Socket? {
        socket?.takeIf { authenticated && it.connected() }?.let { return it }
        if (socket == null) return null
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            val current = socket ?: return null
            if (authenticated && current.connected()) return current
            delay(250L)
        }
        return socket?.takeIf { authenticated && it.connected() }
    }

    private suspend fun requestUploadInit(
        s: Socket,
        fileName: String,
        fileHash: String,
        totalSize: Long,
    ): Pair<Boolean, Set<Long>>? {
        val initResp = withTimeoutOrNull(20_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "requestUpload",
                    fileName,
                    fileHash,
                    totalSize,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return null
        val allSuccess = initResp.optBoolean("allSuccess", false)
        val uploadedOffsets = HashSet<Long>()
        initResp.optJSONArray("uploaded")?.let { arr ->
            for (i in 0 until arr.length()) {
                uploadedOffsets.add(arr.optLong(i))
            }
        }
        return allSuccess to uploadedOffsets
    }

    private suspend fun computeFileSha256Hex(file: File): String = withContext(Dispatchers.IO) {
        val digest = ThreadLocalDigests.sha256()
        val buffer = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) digest.update(buffer, 0, read)
            }
        }
        Ed25519Auth.bytesToHex(digest.digest())
    }

    private suspend fun uploadFileToBridge(
        fileName: String,
        file: File,
        onProgress: (Float) -> Unit,
        onCacheHit: (() -> Unit)? = null,
        precomputedSha256: String? = null,
    ): Result<String> {
        if (!file.exists() || !file.isFile) {
            return Result.failure(IllegalStateException("待上传文件不存在"))
        }
        val totalSize = file.length()
        if (totalSize <= 0L) {
            return Result.failure(IllegalStateException("待上传文件为空"))
        }
        val initialSocket = waitForSocketConnected(10_000L)
            ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val fileHash = precomputedSha256?.takeIf { it.length == 64 } ?: computeFileSha256Hex(file)
        val chunkSize = 512 * 1024

        val initialInit = requestUploadInit(initialSocket, fileName, fileHash, totalSize)
            ?: return Result.failure(IllegalStateException("请求文件上传超时"))

        var allSuccess = initialInit.first
        val uploadedOffsets = HashSet(initialInit.second)
        if (!allSuccess) {
            val retryBackoffsMs = longArrayOf(600L, 1500L, 3000L, 5000L)
            var offset = 0L
            var rewindCount = 0
            // Reuse one 512 KB chunk buffer on the happy path (attempt == 0 && ackOk) instead of
            // allocating a fresh humongous ByteArray per chunk. Never mutate a buffer after a
            // timeout/retry in case Engine.IO still holds a reference to it in flight.
            var reusableChunkBuf: ByteArray? = null
            // Reuse one open RandomAccessFile handle across all chunks instead of open()/close() per 512KB chunk.
            val raf = withContext(Dispatchers.IO) { RandomAccessFile(file, "r") }
            try {
                while (offset < totalSize) {
                    currentCoroutineContext().ensureActive()
                    val end = minOf(offset + chunkSize.toLong(), totalSize)
                    val len = (end - offset).toInt()
                    var rewound = false
                    if (offset !in uploadedOffsets) {
                        val borrowedBuf = if (len == chunkSize) {
                            reusableChunkBuf.also { reusableChunkBuf = null } ?: ByteArray(chunkSize)
                        } else {
                            ByteArray(len)
                        }
                        val (chunk, chunkHash) = withContext(Dispatchers.IO) {
                            raf.seek(offset)
                            raf.readFully(borrowedBuf, 0, len)
                            borrowedBuf to BridgeJsonMapper.sha256LowerHex(borrowedBuf)
                        }
                        var uploaded = false
                        var needReinit = false
                        for (attempt in 0..4) {
                            currentCoroutineContext().ensureActive()
                            val activeSocket = waitForSocketConnected(15_000L)
                                ?: return Result.failure(IllegalStateException("上传中断：Bifröst 连接已断开"))
                            if (needReinit) {
                                val refreshed = requestUploadInit(activeSocket, fileName, fileHash, totalSize)
                                if (refreshed != null) {
                                    allSuccess = refreshed.first
                                    uploadedOffsets.clear()
                                    uploadedOffsets.addAll(refreshed.second)
                                    val missingEarlierChunk = !allSuccess &&
                                        (0L until offset step chunkSize.toLong()).any { it !in uploadedOffsets }
                                    if (missingEarlierChunk) {
                                        rewound = true
                                        break
                                    }
                                    if (allSuccess || offset in uploadedOffsets) {
                                        uploaded = true
                                        break
                                    }
                                }
                            }
                            val ackOk = withTimeoutOrNull(45_000L) {
                                suspendCancellableCoroutine<Boolean> { cont ->
                                    activeSocket.emit(
                                        "uploadFile",
                                        fileHash,
                                        offset,
                                        chunk,
                                        chunkHash,
                                        createCancellableAck(cont) { ackArgs ->
                                            val ok = ackArgs.firstOrNull() as? Boolean ?: false
                                            if (cont.isActive) cont.resume(ok)
                                        },
                                    )
                                }
                            } == true
                            if (ackOk) {
                                if (attempt == 0 && chunk.size == chunkSize) {
                                    reusableChunkBuf = chunk
                                }
                                uploadedOffsets.add(offset)
                                uploaded = true
                                break
                            }
                            needReinit = true
                            if (attempt < retryBackoffsMs.size) {
                                delay(retryBackoffsMs[attempt])
                            }
                        }
                        if (rewound) {
                            rewindCount++
                            if (rewindCount >= 3) {
                                return Result.failure(IllegalStateException("上传状态多次重置，请重试"))
                            }
                            offset = 0L
                            continue
                        }
                        if (allSuccess) {
                            onProgress(1f)
                            onCacheHit?.invoke()
                            break
                        }
                        if (!uploaded) {
                            return Result.failure(IllegalStateException("分片上传失败（offset=$offset）"))
                        }
                    }
                    onProgress((end.toDouble() / totalSize.toDouble()).toFloat().coerceIn(0f, 1f))
                    offset = end
                }
            } finally {
                runCatching { raf.close() }
            }
        } else {
            onProgress(1f)
            onCacheHit?.invoke()
        }
        return Result.success(fileHash)
    }

    suspend fun sendChunkedFileMessage(
        roomId: Long,
        fileName: String,
        file: File,
        mimeType: String = "application/octet-stream",
        onFileHashReady: ((String) -> Unit)? = null,
        asVideo: Boolean = false,
        videoWidth: Int? = null,
        videoHeight: Int? = null,
        videoDurationSec: Int? = null,
        clientMsgId: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onCacheHit: (() -> Unit)? = null,
        onSendMessageDispatched: (() -> Unit)? = null,
        onProgress: (Float) -> Unit,
    ): Result<Unit> {
        val totalSize = file.length()
        val fileHash = uploadFileToBridge(fileName, file, onProgress, onCacheHit).getOrElse {
            return Result.failure(it)
        }
        currentCoroutineContext().ensureActive()
        val activeSocket = waitForSocketConnected(10_000L)
            ?: return Result.failure(IllegalStateException("Bifröst 连接已断开"))
        val effectiveMime = mimeType.ifBlank { "application/octet-stream" }
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = roomId,
            content = "",
            uploadedFile = Triple(fileHash, effectiveMime, totalSize),
            uploadedFileName = fileName,
            asVideo = asVideo,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            videoDurationSec = videoDurationSec,
            clientMsgId = clientMsgId,
        )
        onFileHashReady?.invoke(fileHash)
        val ack = buildSendMessageAckCallback(onAck)
        val emitted = if (ack != null) {
            emitVolatileIfAuthenticatedSuspend(
                "sendMessage",
                payload,
                ack,
                expectedSocket = activeSocket,
                onBeforeEmit = onSendMessageDispatched,
            )
        } else {
            emitVolatileIfAuthenticatedSuspend(
                "sendMessage",
                payload,
                expectedSocket = activeSocket,
                onBeforeEmit = onSendMessageDispatched,
            )
        }
        if (!emitted) {
            return Result.failure(IllegalStateException("Bifröst 连接已断开"))
        }
        return Result.success(Unit)
    }

    suspend fun uploadFileForForward(
        fileName: String,
        file: File,
        onProgress: (Float) -> Unit = {},
    ): Result<String> = uploadFileToBridge(fileName, file, onProgress, null)

    fun emitUploadedFileMessage(
        targetRoomId: Long,
        fileHash: String,
        fileName: String,
        fileSize: Long,
        mimeType: String = "application/octet-stream",
        asVideo: Boolean = false,
        videoWidth: Int? = null,
        videoHeight: Int? = null,
        videoDurationSec: Int? = null,
    ): Boolean {
        val effectiveMime = mimeType.ifBlank { "application/octet-stream" }
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = targetRoomId,
            content = "",
            uploadedFile = Triple(fileHash, effectiveMime, fileSize),
            uploadedFileName = fileName,
            asVideo = asVideo,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            videoDurationSec = videoDurationSec,
        )
        return emitVolatileIfAuthenticated("sendMessage", payload)
    }

    private suspend fun uploadBytesToBridge(
        fileName: String,
        fileBytes: ByteArray,
        onProgress: (Float) -> Unit,
        onCacheHit: (() -> Unit)? = null,
    ): Result<String> {
        val s = socket?.takeIf { authenticated && it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val totalSize = fileBytes.size.toLong()
        val fileHash = withContext(Dispatchers.Default) { BridgeJsonMapper.sha256LowerHex(fileBytes) }
        val chunkSize = 512 * 1024

        val initResp = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "requestUpload",
                    fileName,
                    fileHash,
                    totalSize,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("请求文件上传超时"))

        val allSuccess = initResp.optBoolean("allSuccess", false)
        if (!allSuccess && fileBytes.isNotEmpty()) {
            val uploadedOffsets = HashSet<Int>()
            initResp.optJSONArray("uploaded")?.let { arr ->
                for (i in 0 until arr.length()) {
                    uploadedOffsets.add(arr.optInt(i))
                }
            }

            var offset = 0
            while (offset < fileBytes.size) {
                val end = minOf(offset + chunkSize, fileBytes.size)
                if (offset !in uploadedOffsets) {
                    val (chunk, chunkHash) = if (offset == 0 && end == fileBytes.size) {
                        fileBytes to fileHash
                    } else {
                        withContext(Dispatchers.Default) {
                            val slice = fileBytes.copyOfRange(offset, end)
                            slice to BridgeJsonMapper.sha256LowerHex(slice)
                        }
                    }
                    var uploaded = false
                    for (attempt in 0..2) {
                        currentCoroutineContext().ensureActive()
                        val activeSocket = socket?.takeIf { authenticated && it.connected() }
                            ?: return Result.failure(IllegalStateException("上传中断：Bifröst 连接已断开"))
                        val ackOk = withTimeoutOrNull(20_000L) {
                            suspendCancellableCoroutine<Boolean> { cont ->
                                activeSocket.emit(
                                    "uploadFile",
                                    fileHash,
                                    offset,
                                    chunk,
                                    chunkHash,
                                    createCancellableAck(cont) { ackArgs ->
                                        val ok = ackArgs.firstOrNull() as? Boolean ?: false
                                        if (cont.isActive) cont.resume(ok)
                                    },
                                )
                            }
                        } == true
                        if (ackOk) {
                            uploaded = true
                            break
                        }
                    }
                    if (!uploaded) {
                        return Result.failure(IllegalStateException("分片上传失败（offset=$offset）"))
                    }
                }
                onProgress(end.toFloat() / fileBytes.size.toFloat())
                offset = end
            }
        } else {
            onProgress(1f)
            if (allSuccess) onCacheHit?.invoke()
        }
        return Result.success(fileHash)
    }

    suspend fun sendChunkedFileMessage(
        roomId: Long,
        fileName: String,
        fileBytes: ByteArray,
        mimeType: String = "application/octet-stream",
        onFileHashReady: ((String) -> Unit)? = null,
        asVideo: Boolean = false,
        videoWidth: Int? = null,
        videoHeight: Int? = null,
        videoDurationSec: Int? = null,
        clientMsgId: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onCacheHit: (() -> Unit)? = null,
        onSendMessageDispatched: (() -> Unit)? = null,
        onProgress: (Float) -> Unit,
    ): Result<Unit> {
        val totalSize = fileBytes.size.toLong()
        val fileHash = uploadBytesToBridge(fileName, fileBytes, onProgress, onCacheHit).getOrElse {
            return Result.failure(it)
        }
        currentCoroutineContext().ensureActive()
        val activeSocket = socket?.takeIf { authenticated && it.connected() }
            ?: return Result.failure(IllegalStateException("Bifröst 连接已断开"))
        val effectiveMime = mimeType.ifBlank { "application/octet-stream" }
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = roomId,
            content = "",
            uploadedFile = Triple(fileHash, effectiveMime, totalSize),
            uploadedFileName = fileName,
            asVideo = asVideo,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            videoDurationSec = videoDurationSec,
            clientMsgId = clientMsgId,
        )
        onFileHashReady?.invoke(fileHash)
        val ack = buildSendMessageAckCallback(onAck)
        val emitted = if (ack != null) {
            emitVolatileIfAuthenticatedSuspend(
                "sendMessage",
                payload,
                ack,
                expectedSocket = activeSocket,
                onBeforeEmit = onSendMessageDispatched,
            )
        } else {
            emitVolatileIfAuthenticatedSuspend(
                "sendMessage",
                payload,
                expectedSocket = activeSocket,
                onBeforeEmit = onSendMessageDispatched,
            )
        }
        if (!emitted) {
            return Result.failure(IllegalStateException("Bifröst 连接已断开"))
        }
        return Result.success(Unit)
    }

    suspend fun requestGfsToken(groupId: Long): Result<String> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val token = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                s.emit(
                    "requestGfsToken",
                    groupId,
                    createCancellableAck(cont) { ackArgs ->
                        val raw = ackArgs.firstOrNull()
                        val str = if (raw == null || raw == JSONObject.NULL) "" else raw.toString()
                        if (cont.isActive) cont.resume(str)
                    },
                )
            }
        }?.trim().orEmpty()
        if (token.isBlank()) {
            return Result.failure(IllegalStateException("获取群文件鉴权 Token 超时或失败"))
        }
        return Result.success(token)
    }

    suspend fun uploadGroupFile(
        groupId: Long,
        pid: String,
        fileName: String,
        file: File,
        precomputedSha256: String? = null,
        onCommitStart: (() -> Unit)? = null,
        onProgress: (Float) -> Unit,
    ): Result<Unit> {
        val fileHash = uploadFileToBridge(
            fileName = fileName,
            file = file,
            onProgress = onProgress,
            precomputedSha256 = precomputedSha256,
        ).getOrElse {
            return Result.failure(it)
        }
        currentCoroutineContext().ensureActive()
        val activeSocket = waitForSocketConnected(15_000L)
            ?: return Result.failure(IllegalStateException("Bifröst 连接已断开"))
        val targetPid = pid.ifBlank { "/" }
        onCommitStart?.invoke()
        val commitTimeoutMs = computeGroupFileCommitTimeoutMs(file.length())
        val resp = withTimeoutOrNull(commitTimeoutMs) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                activeSocket.emit(
                    "uploadGroupFile",
                    fileHash,
                    groupId,
                    targetPid,
                    fileName,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("群文件上传超时"))
        if (resp.optBoolean("ok", false)) {
            return Result.success(Unit)
        }
        val err = resp.optString("error", "").takeIf { it.isNotBlank() && it != "null" } ?: "群文件上传失败"
        return Result.failure(IllegalStateException(err))
    }

    suspend fun fetchGroupMembers(groupId: Long): List<GroupMember> {
        val s = socket?.takeIf { it.connected() } ?: return emptyList()
        val arr = withTimeoutOrNull(30_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "getGroupMembers",
                    groupId,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return emptyList()
        return withContext(Dispatchers.Default) {
            val parsed = buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(BridgeJsonMapper.parseGroupMember(it)) }
                }
            }
            GroupMentionPolicy.dedupeMembers(parsed)
        }
    }

    suspend fun fetchGroupFileUrl(groupId: Long, fid: String): Result<String> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val resp = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getGroupFileMeta",
                    groupId,
                    fid,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取群文件地址超时"))
        val url = BridgeJsonMapper.resolveBridgeAssetUrl(resp.optString("url", ""), baseUrl)
        if (url.isBlank() || url == "error") {
            val errName = resp.optString("name", "").ifBlank { "获取群文件下载链接失败" }
            return Result.failure(IllegalStateException(errName))
        }
        return Result.success(url)
    }

    suspend fun fetchPrivateFileUrl(fileId: String): Result<String> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val cleanId = fileId.trim()
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("私聊文件 ID 为空"))
        val rawUrl = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                s.emit(
                    "getPrivateFileUrl",
                    cleanId,
                    createCancellableAck(cont) { ackArgs ->
                        val raw = ackArgs.firstOrNull()
                        val resolved = when (raw) {
                            is JSONObject -> raw.optString("url", "")
                            null, JSONObject.NULL -> ""
                            else -> raw.toString()
                        }
                        if (cont.isActive) cont.resume(resolved)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取私聊文件地址超时"))
        val url = BridgeJsonMapper.resolveBridgeAssetUrl(rawUrl.trim(), baseUrl)
        if (url.isBlank() || url == "error" || url == "null") {
            return Result.failure(IllegalStateException("获取私聊文件下载链接失败"))
        }
        return Result.success(url)
    }

    suspend fun fetchMsgNewUrl(messageId: String): Result<String> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val cleanId = messageId.trim()
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("消息 ID 为空"))
        val rawUrl = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                s.emit(
                    "getMsgNewURL",
                    cleanId,
                    createCancellableAck(cont) { ackArgs ->
                        val raw = ackArgs.firstOrNull()
                        val value = if (raw == null || raw == JSONObject.NULL) "" else raw.toString()
                        if (cont.isActive) cont.resume(value)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("刷新消息直链超时"))
        val url = BridgeJsonMapper.resolveBridgeAssetUrl(rawUrl.trim(), baseUrl)
        if (url.isBlank() || url == "error" || url == "null") {
            return Result.failure(IllegalStateException("未获取到有效直链"))
        }
        return Result.success(url)
    }

    suspend fun fetchNtPicUrl(fileId: String, appid: String = "1407"): Result<String> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val cleanId = fileId.trim()
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("NT fileId 为空"))
        val effectiveAppId = appid.trim().ifBlank { "1407" }
        val rawUrl = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                s.emit(
                    "getNTPicURLbyFileid",
                    cleanId,
                    effectiveAppId,
                    createCancellableAck(cont) { ackArgs ->
                        val raw = ackArgs.firstOrNull()
                        val value = if (raw == null || raw == JSONObject.NULL) "" else raw.toString()
                        if (cont.isActive) cont.resume(value)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("刷新 NT 图片直链超时"))
        val url = BridgeJsonMapper.resolveBridgeAssetUrl(rawUrl.trim(), baseUrl)
        if (url.isBlank() || url == "error" || url == "null") {
            return Result.failure(IllegalStateException("未获取到有效 NT 图片链接"))
        }
        return Result.success(url)
    }

    suspend fun searchMessagesRemote(
        roomId: Long,
        keyword: String,
        cursor: MessageSearchCursor? = null,
        offset: Int = 0,
        senderId: Long? = null,
        startTime: Long? = null,
        endTime: Long? = null,
    ): Result<List<Message>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val paginationArg: Any = if (cursor != null && cursor.time != 0L && cursor.roomId != 0L) {
            JSONObject().apply {
                put("time", cursor.time)
                put("id", cursor.id)
                put("roomId", cursor.roomId)
                put("offset", cursor.offset)
            }
        } else {
            offset.coerceAtLeast(0)
        }
        val arr = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "searchMessages",
                    roomId,
                    keyword,
                    paginationArg,
                    senderId ?: JSONObject.NULL,
                    startTime ?: JSONObject.NULL,
                    endTime ?: JSONObject.NULL,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("云端搜索超时"))
        return Result.success(
            withContext(Dispatchers.Default) {
                sanitizeIncoming(BridgeJsonMapper.parseMessagesArray(arr, roomId, selfUin, baseUrl))
            },
        )
    }

    suspend fun searchMessagesMulti(
        keywords: List<String>,
        roomIds: List<Long> = emptyList(),
        senderIds: List<Long> = emptyList(),
        startTime: Long? = null,
        endTime: Long? = null,
        perKeywordLimit: Int = 40,
        maxClusters: Int = 16,
        contextBefore: Int = 3,
        contextAfter: Int = 3,
    ): Result<AiMultiSearchBatchResult> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val payload = JSONObject().apply {
            put("keywords", JSONArray().apply { keywords.forEach { put(it) } })
            if (roomIds.isNotEmpty()) {
                put("roomIds", JSONArray().apply { roomIds.forEach { put(it) } })
            }
            if (senderIds.isNotEmpty()) {
                put("senderIds", JSONArray().apply { senderIds.forEach { put(it) } })
            }
            if (startTime != null && startTime > 0L) put("startTime", startTime)
            if (endTime != null && endTime > 0L) put("endTime", endTime)
            put("perKeywordLimit", perKeywordLimit)
            put("maxClusters", maxClusters)
            put("contextBefore", contextBefore)
            put("contextAfter", contextAfter)
        }
        val obj = withTimeoutOrNull(18_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "searchMessagesMulti",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("云端多线索检索超时"))

        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "云端检索失败" }
            return Result.failure(IllegalStateException(err))
        }

        val parsed = withContext(Dispatchers.Default) {
            val indexReady = obj.optBoolean("indexReady", false)
            val totalHits = obj.optInt("totalHits", 0)
            val elapsedMs = obj.optLong("elapsedMs", 0L)
            val clustersArr = obj.optJSONArray("clusters") ?: JSONArray()
            val clusters = ArrayList<AiSearchClusterCandidate>(clustersArr.length())
            for (i in 0 until clustersArr.length()) {
                val cObj = clustersArr.optJSONObject(i) ?: continue
                val cRoomId = cObj.optLong("roomId", 0L)
                if (cRoomId == 0L) continue
                val cRoomName = cObj.optString("roomName", "")
                val anchorId = cObj.optString("anchorMessageId", "")
                val anchorTime = cObj.optLong("anchorTime", 0L)
                val score = cObj.optDouble("score", 0.0)
                val matchedKws = ArrayList<String>()
                cObj.optJSONArray("matchedKeywords")?.let { arr ->
                    for (k in 0 until arr.length()) {
                        val sKw = arr.optString(k, "").trim()
                        if (sKw.isNotEmpty()) matchedKws.add(sKw)
                    }
                }
                val hitIds = ArrayList<String>()
                cObj.optJSONArray("hitMessageIds")?.let { arr ->
                    for (k in 0 until arr.length()) {
                        val id = arr.optString(k, "").trim()
                        if (id.isNotEmpty()) hitIds.add(id)
                    }
                }
                val msgArr = cObj.optJSONArray("messages")
                val msgs = if (msgArr != null) {
                    sanitizeIncoming(BridgeJsonMapper.parseMessagesArray(msgArr, cRoomId, selfUin, baseUrl))
                } else {
                    emptyList()
                }
                if (msgs.isEmpty()) continue
                clusters.add(
                    AiSearchClusterCandidate(
                        roomId = cRoomId,
                        roomName = cRoomName,
                        anchorMessageId = anchorId.ifBlank { msgs.first().id },
                        anchorTime = anchorTime.takeIf { it > 0L } ?: msgs.first().time,
                        score = score,
                        matchedKeywords = matchedKws,
                        hitMessageIds = hitIds,
                        messages = msgs,
                    ),
                )
            }
            AiMultiSearchBatchResult(
                indexReady = indexReady,
                totalHits = totalHits,
                elapsedMs = elapsedMs,
                clusters = clusters,
                sourceLabel = if (indexReady) "Bifröst 全文索引" else "Bifröst 云端库",
            )
        }
        return Result.success(parsed)
    }

    fun requestRenewMessage(roomId: Long, message: Message) {
        val s = socket?.takeIf { it.connected() } ?: return
        s.emit("renewMessage", roomId, message.id, BridgeJsonMapper.buildRenewMessagePayload(message))
    }

    suspend fun fetchForwardMessages(resId: String, fileName: String = "MultiMsg"): Result<List<Message>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val cleanName = fileName.ifBlank { "MultiMsg" }
        val arr = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "getForwardMsg",
                    resId,
                    cleanName,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取合并转发消息超时"))
        return Result.success(
            withContext(Dispatchers.IO) {
                sanitizeIncoming(BridgeJsonMapper.parseMessagesArray(arr, 0L, selfUin, baseUrl))
            },
        )
    }

    suspend fun fetchRoamingStamps(noCache: Boolean = false): Result<List<StickerItem>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val arr = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "getRoamingStamp",
                    noCache,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取收藏表情超时"))
        return Result.success(
            withContext(Dispatchers.Default) {
                BridgeJsonMapper.parseRoamingStamps(arr)
            },
        )
    }

    suspend fun searchEmoticons(keyword: String, cursor: String = ""): Result<Pair<List<StickerItem>, String>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val resp = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "searchEmoticons",
                    keyword,
                    cursor,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("搜索表情超时"))
        return BridgeJsonMapper.parseEmoticonSearchPage(resp)
    }

    fun sendStickerMessage(
        roomId: Long,
        stickerUrl: String,
        replyTo: Message?,
        imageSummary: String? = null,
        clientMsgId: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onRejected: (() -> Unit)? = null,
    ): Boolean {
        val inferredMime = QqImageUrlPolicy.inferImageMimeFromUrl(stickerUrl, fallback = "image/png")
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = roomId,
            content = "",
            replyTo = replyTo,
            mediaUrls = listOf(stickerUrl to inferredMime),
            sticker = true,
            imageSummary = imageSummary,
            clientMsgId = clientMsgId,
        )
        val ack = buildSendMessageAckCallback(onAck)
        return if (ack != null) {
            emitVolatileIfAuthenticated("sendMessage", payload, ack, onRejected = onRejected)
        } else {
            emitVolatileIfAuthenticated("sendMessage", payload, onRejected = onRejected)
        }
    }

    fun reportRead(messageId: String) {
        if (messageId.isBlank()) return
        socket?.takeIf { it.connected() }?.emit("reportRead", messageId)
    }

    fun clearRoomUnread(roomId: Long) {
        val s = socket?.takeIf { it.connected() } ?: return
        val changes = JSONObject().apply {
            put("unreadCount", 0)
            put("at", false)
            put("atMessageId", JSONObject.NULL)
        }
        s.emit("updateRoom", roomId, changes)
    }

    fun markRoomUnread(roomId: Long, unreadCount: Int) {
        val s = socket?.takeIf { it.connected() } ?: return
        val changes = JSONObject().apply {
            put("unreadCount", unreadCount.coerceAtLeast(1))
            put("at", false)
            put("atMessageId", JSONObject.NULL)
        }
        s.emit("updateRoom", roomId, changes)
    }

    fun pinRoom(roomId: Long, pin: Boolean) {
        socket?.takeIf { it.connected() }?.emit("pinRoom", roomId, pin)
    }

    fun setRoomPriority(roomId: Long, priority: Int) {
        socket?.takeIf { it.connected() }?.emit("setRoomPriority", roomId, priority.coerceIn(1, 5))
    }

    fun setRoomNotifyMode(roomId: Long, mode: im.yunluo7.hikaria.model.RoomNotifyMode) {
        val normalized = mode.normalizeForRoom(roomId < 0L)
        socket?.takeIf { it.connected() }?.emit("setRoomNotifyMode", roomId, normalized.code)
    }

    suspend fun syncNotificationSettings(): Result<im.yunluo7.hikaria.model.NotificationSyncResult> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "syncNotificationSettings",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("同步 QQ 通知设置超时"))
        return if (obj.optBoolean("ok", false)) {
            Result.success(BridgeJsonMapper.parseNotificationSyncResult(obj))
        } else {
            Result.failure(IllegalStateException(obj.optString("error").ifBlank { "同步 QQ 通知设置失败" }))
        }
    }

    fun sendGroupPoke(groupId: Long, userId: Long) {
        socket?.takeIf { it.connected() }?.emit("sendGroupPoke", groupId, userId)
    }

    fun sendButtonCallback(groupId: Long, msgSeq: Long, appid: Long, id: String, data: String) {
        socket?.takeIf { it.connected() }?.emit("sendButtonCallback", groupId, msgSeq, appid, id, data)
    }

    fun sendGroupSign(groupId: Long) {
        socket?.takeIf { it.connected() }?.emit("sendGroupSign", groupId)
    }

    fun setGroupNick(groupId: Long, nick: String) {
        socket?.takeIf { it.connected() }?.emit("setGroupNick", groupId, nick)
    }

    fun removeChat(roomId: Long) {
        socket?.takeIf { it.connected() }?.emit("removeChat", roomId)
    }

    suspend fun fetchGroupMemberCount(groupId: Long): Int? {
        val s = socket?.takeIf { it.connected() } ?: return null
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getGroup",
                    groupId,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        }
        return BridgeJsonMapper.parseGroupMemberCount(obj).takeIf { it > 0 }
    }

    suspend fun fetchFriendInfo(userId: Long): ContactItem? {
        val s = socket?.takeIf { it.connected() } ?: return null
        if (userId <= 0L) return null
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getFriend",
                    userId,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return null
        val parsed = BridgeJsonMapper.parseFriend(obj)
        return parsed.takeIf { it.id != 0L }
    }

    suspend fun fetchUserProfile(userId: Long): UserProfile? {
        val s = socket?.takeIf { it.connected() } ?: return null
        if (userId <= 0L) return null
        val obj = withTimeoutOrNull(6_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getUserProfile",
                    userId,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return null
        return BridgeJsonMapper.parseUserProfile(obj)
    }

    suspend fun fetchFriendProfile(userId: Long): UserProfile? {
        val s = socket?.takeIf { it.connected() } ?: return null
        if (userId <= 0L) return null
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getFriend",
                    userId,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return null
        return BridgeJsonMapper.parseFriendProfile(obj)
    }

    suspend fun fetchGroupMemberInfo(
        groupId: Long,
        userId: Long,
        noCache: Boolean = false,
    ): GroupMember? {
        val s = socket?.takeIf { it.connected() } ?: return null
        val gid = kotlin.math.abs(groupId)
        if (gid == 0L || userId <= 0L) return null
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getGroupMemberInfo",
                    gid,
                    userId,
                    noCache,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return null
        val parsed = BridgeJsonMapper.parseGroupMember(obj)
        return parsed.takeIf { it.userId > 0L }
    }

    suspend fun fetchGroupInfo(groupId: Long): ContactItem? {
        val s = socket?.takeIf { it.connected() } ?: return null
        val gid = kotlin.math.abs(groupId)
        if (gid == 0L) return null
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getGroup",
                    gid,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return null
        val parsed = BridgeJsonMapper.parseGroup(obj)
        return parsed.takeIf { it.id != 0L }
    }

    suspend fun fetchGroupProfile(groupId: Long): GroupProfile? {
        val s = socket?.takeIf { it.connected() } ?: return null
        val gid = kotlin.math.abs(groupId)
        if (gid == 0L) return null
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getGroup",
                    gid,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return null
        return BridgeJsonMapper.parseGroupProfile(obj)
    }

    fun fetch7DaysHistory() {
        socket?.takeIf { it.connected() }?.emit("fetch7DaysHistory")
    }

    suspend fun fetch7DaysHistoryWithAck(
        priorityRoomId: Long? = null,
        reason: String = "manual",
        timeoutMs: Long = 120_000L,
    ): Result<HistorySyncAck> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val opts = JSONObject().apply {
            if (priorityRoomId != null && priorityRoomId != 0L) put("priorityRoomId", priorityRoomId)
            if (reason.isNotBlank()) put("reason", reason)
        }
        val obj = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "fetch7DaysHistory",
                    opts,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("同步近期历史消息超时"))
        return Result.success(BridgeJsonMapper.parseHistorySyncAck(obj))
    }

    fun fetchHistory(messageId: String, roomId: Long, currentLoadedMessagesCount: Int): Boolean {
        val s = socket?.takeIf { it.connected() } ?: return false
        if (roomId == 0L || messageId.isBlank()) return false
        s.emit("fetchHistory", messageId, roomId, currentLoadedMessagesCount.coerceAtLeast(0))
        return true
    }

    suspend fun fetchHistoryWithAck(
        messageId: String,
        roomId: Long,
        currentLoadedMessagesCount: Int,
        timeoutMs: Long = 120_000L,
    ): Result<RoomHistoryFetchAck> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (roomId == 0L || messageId.isBlank()) {
            return Result.failure(IllegalArgumentException("无效的历史消息锚点"))
        }
        val obj = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "fetchHistory",
                    messageId,
                    roomId,
                    currentLoadedMessagesCount.coerceAtLeast(0),
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取云端历史消息超时"))
        return Result.success(BridgeJsonMapper.parseRoomHistoryFetchAck(obj))
    }

    fun stopHistorySync(): Boolean {
        val s = socket?.takeIf { it.connected() } ?: return false
        s.emit("stopHistorySync")
        return true
    }

    fun stopFetchingHistory(roomId: Long? = null): Boolean {
        val s = socket?.takeIf { it.connected() } ?: return false
        if (roomId != null && roomId != 0L) {
            s.emit("stopFetchingHistory", roomId)
        } else {
            s.emit("stopFetchingHistory")
        }
        return true
    }

    suspend fun fetchMessagesAround(
        roomId: Long,
        messageId: String,
        before: Int = 25,
        after: Int = 25,
    ): Result<List<Message>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val arr = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "fetchMessagesAround",
                    roomId,
                    messageId,
                    before,
                    after,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("定位云端上下文超时"))
        return Result.success(
            withContext(Dispatchers.IO) {
                sanitizeIncoming(BridgeJsonMapper.parseMessagesArray(arr, roomId, selfUin, baseUrl))
            },
        )
    }

    suspend fun fetchMessageCalendar(
        roomId: Long,
        tzOffsetMinutes: Int = ChatDateFormatter.currentTzOffsetMinutes(),
    ): Result<List<ChatCalendarDaySummary>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!supportsMessageCalendar) {
            return Result.failure(UnsupportedOperationException("当前 Bifröst 不支持按日期日历索引"))
        }
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "fetchMessageCalendar",
                    roomId,
                    tzOffsetMinutes,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("加载日期索引超时"))
        return Result.success(
            withContext(Dispatchers.Default) {
                BridgeJsonMapper.parseMessageCalendarDays(obj, baseUrl)
            },
        )
    }

    /**
     * Fetches the earliest messages starting at or after [startTimeInclusiveMs] using the standard
     * `fetchMessages` cursor API with an empty sentinel id. Used as a backward-compatible
     * fallback when jumping to a date on Bridges without `messageCalendar` capability.
     */
    suspend fun fetchMessagesStartingAt(
        roomId: Long,
        startTimeInclusiveMs: Long,
    ): Result<List<Message>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val options = JSONObject().apply {
            put(
                "after",
                JSONObject().apply {
                    put("time", (startTimeInclusiveMs - 1L).coerceAtLeast(0L))
                    put("id", "")
                },
            )
        }
        val ackArgs = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<Array<Any?>> { cont ->
                s.emit(
                    "fetchMessages",
                    roomId,
                    options,
                    createCancellableAck(cont) { args ->
                        if (cont.isActive) cont.resume(args)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("按日期定位消息超时"))
        val response = ackArgs.firstOrNull() as? JSONArray
            ?: return Result.failure(IllegalStateException("按日期定位消息失败：Bifröst 返回数据无效"))
        return Result.success(
            withContext(Dispatchers.IO) {
                sanitizeIncoming(BridgeJsonMapper.parseMessagesArray(response, roomId, selfUin, baseUrl))
            },
        )
    }

    suspend fun fetchRoom(roomId: Long): Room? {
        val s = socket?.takeIf { it.connected() } ?: return null
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getRoom",
                    roomId,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return null
        return BridgeJsonMapper.parseRoom(obj)
    }

    suspend fun fetchSystemRequests(): Result<List<SystemRequest>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val obj = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getSystemMsg",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取验证消息超时"))
        return Result.success(BridgeJsonMapper.parseSystemRequestsMap(obj))
    }

    suspend fun handleSystemRequest(requestType: String, flag: String, accept: Boolean): HandleRequestAck? {
        val s = socket?.takeIf { it.connected() } ?: return HandleRequestAck(ok = false, error = "Bifröst 未连接")
        return withTimeoutOrNull(3_000L) {
            suspendCancellableCoroutine<HandleRequestAck?> { cont ->
                s.emit(
                    "handleRequest",
                    requestType,
                    flag,
                    accept,
                    createCancellableAck(cont) { ackArgs ->
                        val obj = ackArgs.firstOrNull() as? JSONObject
                        val parsed = if (obj != null) {
                            HandleRequestAck(
                                ok = obj.optBoolean("ok", true),
                                error = obj.optString("error", "").takeIf { it.isNotBlank() && it != "null" },
                            )
                        } else {
                            null
                        }
                        if (cont.isActive) cont.resume(parsed)
                    },
                )
            }
        }
    }

    fun setOnlineStatus(statusCode: Int) {
        socket?.takeIf { it.connected() }?.emit("setOnlineStatus", statusCode)
    }

    fun addChatGroup(group: ChatGroup) {
        socket?.takeIf { it.connected() }?.emit("addChatGroup", BridgeJsonMapper.buildChatGroupObject(group))
    }

    fun updateChatGroup(originalName: String, group: ChatGroup) {
        socket?.takeIf { it.connected() }?.emit("updateChatGroup", originalName, BridgeJsonMapper.buildChatGroupObject(group))
    }

    fun removeChatGroup(name: String) {
        socket?.takeIf { it.connected() }?.emit("removeChatGroup", name)
    }

    fun sendForwardCopy(
        targetRoomId: Long,
        content: String,
        mediaItems: List<BridgeJsonMapper.ForwardMediaItem>,
        sticker: Boolean = false,
        messageType: String? = null,
        imageSummary: String? = null,
    ): Boolean {
        val outgoingMd = if (messageType.isNullOrBlank()) {
            MessageMarkdownParser.buildOutgoingHikariaMarkdown(
                rawContent = content,
                supportsPrivateProtocol = supportsHikariaPrivateProtocolCapability,
                hasInlineMidTextMedia = mediaItems.any { it.order != null },
            )
        } else {
            null
        }
        val payload = BridgeJsonMapper.buildForwardCopyPayload(
            roomId = targetRoomId,
            content = outgoingMd?.fallbackContent ?: content,
            mediaItems = mediaItems,
            sticker = sticker,
            messageType = messageType,
            imageSummary = imageSummary,
            hikariaMarkdown = outgoingMd?.hikariaMarkdown,
        )
        return emitVolatileIfAuthenticated("sendMessage", payload)
    }

    fun sendForwardCopy(
        targetRoomId: Long,
        content: String,
        mediaUrls: List<Pair<String, String>> = emptyList(),
        imageSummary: String? = null,
    ): Boolean = sendForwardCopy(
        targetRoomId = targetRoomId,
        content = content,
        mediaItems = mediaUrls.map { (url, type) ->
            BridgeJsonMapper.ForwardMediaItem(type = type, url = url)
        },
        sticker = false,
        messageType = null,
        imageSummary = imageSummary,
    )

    fun sendPlusOneMessage(
        roomId: Long,
        message: Message,
        imageSummary: String? = null,
        clientMsgId: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onRejected: (() -> Unit)? = null,
    ): Boolean {
        val payload = BridgeJsonMapper.buildPlusOnePayload(
            roomId,
            message,
            imageSummary = imageSummary,
            clientMsgId = clientMsgId,
            supportsHikariaPrivateProtocol = supportsHikariaPrivateProtocolCapability,
        )
        val ack = buildSendMessageAckCallback(onAck)
        return if (ack != null) {
            emitVolatileIfAuthenticated("sendMessage", payload, ack, onRejected = onRejected)
        } else {
            emitVolatileIfAuthenticated("sendMessage", payload, onRejected = onRejected)
        }
    }

    suspend fun resolveUnreadTargetMessageId(roomId: Long, unreadCount: Int): String? {
        val s = socket?.takeIf { it.connected() } ?: return null
        return withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                s.emit(
                    "resolveUnreadTargetMessageId",
                    roomId,
                    unreadCount,
                    createCancellableAck(cont) { ackArgs ->
                        val raw = ackArgs.firstOrNull()
                        val msgId = if (raw == null || raw == JSONObject.NULL) null else raw.toString().takeIf { it.isNotBlank() }
                        if (cont.isActive) cont.resume(msgId)
                    },
                )
            }
        }
    }

    suspend fun markMessageUnread(roomId: Long, messageId: String): Int {
        val s = socket?.takeIf { it.connected() } ?: return 0
        return withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<Int> { cont ->
                s.emit(
                    "markMessageUnread",
                    roomId,
                    messageId,
                    createCancellableAck(cont) { ackArgs ->
                        val raw = ackArgs.firstOrNull()
                        val count = when {
                            raw is Number -> raw.toInt()
                            raw is String -> raw.toIntOrNull() ?: 0
                            else -> 0
                        }.coerceAtLeast(0)
                        if (cont.isActive) cont.resume(count)
                    },
                )
            }
        } ?: 0
    }

    fun makeForward(
        messages: List<Message>,
        isTargetDm: Boolean,
        originGroupId: Long?,
        targetRoomId: Long,
        resolvedLocalImageDataUris: Map<String, String> = emptyMap(),
    ): Boolean {
        val s = socket?.takeIf { it.connected() } ?: return false
        val fakes = BridgeJsonMapper.buildFakeMessagesArray(messages, resolvedLocalImageDataUris)
        s.emit("makeForward", fakes, isTargetDm, originGroupId ?: JSONObject.NULL, targetRoomId)
        return true
    }

    suspend fun fetchImageMessages(roomId: Long, offset: Int = 0): Result<List<Message>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val arr = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "fetchImageMessages",
                    roomId,
                    offset,
                    JSONObject.NULL,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("加载会话图片超时"))
        return Result.success(
            withContext(Dispatchers.IO) {
                sanitizeIncoming(BridgeJsonMapper.parseMessagesArray(arr, roomId, selfUin, baseUrl))
            },
        )
    }

    suspend fun fetchMessagesBySender(
        roomId: Long,
        senderId: Long,
        offset: Int = 0,
    ): Result<List<Message>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val arr = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "fetchMessagesBySender",
                    roomId,
                    senderId,
                    offset,
                    JSONObject.NULL,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("按发送者查询超时"))
        return Result.success(
            withContext(Dispatchers.IO) {
                sanitizeIncoming(BridgeJsonMapper.parseMessagesArray(arr, roomId, selfUin, baseUrl))
            },
        )
    }

    fun setFriendRemark(uin: Long, remark: String) {
        socket?.takeIf { it.connected() }?.emit("setFriendRemark", uin, remark)
    }

    fun setGroupRemark(groupId: Long, remark: String) {
        socket?.takeIf { it.connected() }?.emit("setGroupRemark", groupId, remark)
    }

    fun setGroupBan(groupId: Long, userId: Long, durationSec: Int) {
        socket?.takeIf { it.connected() }?.emit("setGroupBan", groupId, userId, durationSec)
    }

    fun setGroupKick(groupId: Long, userId: Long) {
        socket?.takeIf { it.connected() }?.emit("setGroupKick", groupId, userId)
    }

    fun setGroupLeave(groupId: Long) {
        socket?.takeIf { it.connected() }?.emit("setGroupLeave", groupId)
    }

    private fun parseActionAck(raw: Any?, fallbackError: String): Result<Unit> =
        SocialActionPolicy.parseBridgeActionAck(raw, fallbackError)

    suspend fun setGroupBanAsync(groupId: Long, userId: Long, durationSec: Int): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val ack = withTimeoutOrNull(3_500L) {
            suspendCancellableCoroutine<Any?> { cont ->
                s.emit(
                    "setGroupBan",
                    groupId,
                    userId,
                    durationSec,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull())
                    },
                )
            }
        } ?: return Result.success(Unit)
        return parseActionAck(ack, if (durationSec <= 0) "解除禁言失败" else "禁言操作失败")
    }

    suspend fun setGroupKickAsync(
        groupId: Long,
        userId: Long,
        rejectAddRequest: Boolean = false,
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val ack = withTimeoutOrNull(3_500L) {
            suspendCancellableCoroutine<Any?> { cont ->
                s.emit(
                    "setGroupKick",
                    groupId,
                    userId,
                    rejectAddRequest,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull())
                    },
                )
            }
        } ?: return Result.success(Unit)
        return parseActionAck(ack, "移出群成员失败")
    }

    suspend fun setGroupLeaveAsync(groupId: Long, isDismiss: Boolean = false): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val ack = withTimeoutOrNull(3_500L) {
            suspendCancellableCoroutine<Any?> { cont ->
                s.emit(
                    "setGroupLeave",
                    groupId,
                    isDismiss,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull())
                    },
                )
            }
        } ?: return Result.success(Unit)
        return parseActionAck(ack, if (isDismiss) "解散群聊失败" else "退出群聊失败")
    }

    suspend fun setGroupCard(groupId: Long, userId: Long, card: String): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val ack = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<Any?> { cont ->
                s.emit(
                    "setGroupCard",
                    groupId,
                    userId,
                    card,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull())
                    },
                )
            }
        }
        if (ack == null) {
            if (userId == selfUin) {
                setGroupNick(groupId, card)
                return Result.success(Unit)
            }
            return Result.failure(IllegalStateException("Bifröst 未响应修改群名片请求，请确认已更新 Bifröst"))
        }
        return parseActionAck(ack, "修改群名片失败")
    }

    suspend fun setGroupAdmin(groupId: Long, userId: Long, enable: Boolean): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val ack = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<Any?> { cont ->
                s.emit(
                    "setGroupAdmin",
                    groupId,
                    userId,
                    enable,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull())
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("Bifröst 未响应设置管理员请求，请确认已更新 Bifröst"))
        return parseActionAck(ack, if (enable) "设为管理员失败" else "取消管理员失败")
    }

    suspend fun setGroupSpecialTitle(
        groupId: Long,
        userId: Long,
        title: String,
        duration: Int = -1,
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val ack = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<Any?> { cont ->
                s.emit(
                    "setGroupSpecialTitle",
                    groupId,
                    userId,
                    title,
                    duration,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull())
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("Bifröst 未响应设置专属头衔请求，请确认已更新 Bifröst"))
        return parseActionAck(ack, "设置专属头衔失败")
    }

    suspend fun setGroupName(groupId: Long, name: String): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val ack = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<Any?> { cont ->
                s.emit(
                    "setGroupName",
                    groupId,
                    name,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull())
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("Bifröst 未响应修改群名称请求，请确认已更新 Bifröst"))
        return parseActionAck(ack, "修改群名称失败")
    }

    /**
     * 发送好友添加申请。
     * Socket.IO 事件：`addFriend(groupId, userId, comment, ack)`
     * - `groupId`：来源群号（正数），`0` 表示通过 QQ 号直接添加
     * - `userId`：目标 QQ 号
     * - `comment`：验证附言
     * - `ack`：`{ ok: boolean, error?: string }`
     */
    suspend fun addFriend(
        userId: Long,
        groupId: Long = 0L,
        comment: String = "",
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (userId <= 0L) return Result.failure(IllegalArgumentException("无效的目标 QQ 号"))
        val normalizedGroupId = if (groupId != 0L) kotlin.math.abs(groupId) else 0L
        val cleanComment = SocialActionPolicy.normalizeVerifyComment(comment)
        val ack = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<Any?> { cont ->
                s.emit(
                    "addFriend",
                    normalizedGroupId,
                    userId,
                    cleanComment,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull())
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("Bifröst 未响应添加好友请求，请确认已更新 Bifröst"))
        return parseActionAck(ack, "发送好友申请失败")
    }

    /**
     * 删除指定好友。
     * Socket.IO 事件：`deleteFriend(userId, block, ack)`
     * - `userId`：好友 QQ 号
     * - `block`：是否同时拉黑（屏蔽该用户）
     * - `ack`：`{ ok: boolean, error?: string }`
     */
    suspend fun deleteFriend(
        userId: Long,
        block: Boolean = false,
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (userId <= 0L) return Result.failure(IllegalArgumentException("无效的好友 QQ 号"))
        val ack = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<Any?> { cont ->
                s.emit(
                    "deleteFriend",
                    userId,
                    block,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull())
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("Bifröst 未响应删除好友请求，请确认已更新 Bifröst"))
        return parseActionAck(ack, "删除好友失败")
    }

    /**
     * 邀请单个好友加入指定群聊。
     * Socket.IO 事件：`inviteFriend(groupId, userId, ack)`
     * - `groupId`：目标群号（正数）
     * - `userId`：受邀好友 QQ 号
     * - `ack`：`{ ok: boolean, error?: string }`
     */
    suspend fun inviteFriendToGroup(
        groupId: Long,
        userId: Long,
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val rawGroupId = kotlin.math.abs(groupId)
        if (rawGroupId <= 0L || userId <= 0L) {
            return Result.failure(IllegalArgumentException("无效的群号或好友 QQ 号"))
        }
        val ack = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<Any?> { cont ->
                s.emit(
                    "inviteFriend",
                    rawGroupId,
                    userId,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull())
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("Bifröst 未响应邀请好友进群请求，请确认已更新 Bifröst"))
        return parseActionAck(ack, "邀请好友进群失败")
    }

    fun ignoreChat(id: Long, name: String) {
        val payload = JSONObject().apply {
            put("id", id)
            put("name", name)
        }
        socket?.takeIf { it.connected() }?.emit("ignoreChat", payload)
    }

    suspend fun fetchIgnoredChats(): Result<List<IgnoredChat>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val arr = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "getIgnoredChats",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取忽略名单超时"))
        return Result.success(BridgeJsonMapper.parseIgnoredChatsArray(arr))
    }

    fun removeIgnoredChat(roomId: Long) {
        socket?.takeIf { it.connected() }?.emit("removeIgnoredChat", roomId)
    }

    fun deleteMessage(roomId: Long, messageId: String) {
        socket?.takeIf { it.connected() }?.emit("deleteMessage", roomId, messageId)
    }

    fun revealMessage(roomId: Long, messageId: String) {
        socket?.takeIf { it.connected() }?.emit("revealMessage", roomId, messageId)
    }

    suspend fun removeMessages(roomId: Long, messageIds: List<String>): Result<List<String>> {
        val normalizedIds = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (normalizedIds.isEmpty()) return Result.success(emptyList())
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val payload = JSONObject().apply {
            put("roomId", roomId)
            put("messageIds", JSONArray(normalizedIds))
        }
        val ack = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<AckResult<JSONObject?>> { cont ->
                s.emit(
                    "removeMessages",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        val obj = ackArgs.firstOrNull() as? JSONObject
                        if (cont.isActive) cont.resume(AckResult(obj))
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("删除消息超时"))
        val obj = ack.value ?: return Result.failure(IllegalStateException("Bifröst 未返回删除结果"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error").ifBlank { "删除消息失败" }))
        }
        val arr = obj.optJSONArray("removedIds")
        val removed = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val v = arr.opt(i)?.takeUnless { it == JSONObject.NULL }?.toString()
                    if (!v.isNullOrBlank()) add(v)
                }
            }
        }
        return Result.success(removed)
    }

    fun addRoom(room: Room) {
        socket?.takeIf { it.connected() }?.emit("addRoom", BridgeJsonMapper.buildRoomObject(room))
    }

    private class AckResult<T>(val value: T)

    suspend fun setMessageReaction(
        roomId: Long,
        messageId: String,
        reactionId: String,
        reactionType: Int,
        set: Boolean,
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val payload = JSONObject().apply {
            put("roomId", roomId)
            put("messageId", messageId)
            put("id", reactionId)
            put("type", reactionType)
            put("set", set)
        }
        val ack = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<AckResult<String?>> { cont ->
                s.emit(
                    "setMessageReaction",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        val raw = ackArgs.firstOrNull()
                        val msg = if (raw == null || raw == JSONObject.NULL) null else raw.toString()
                        if (cont.isActive) cont.resume(AckResult(msg))
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("操作超时"))
        return if (ack.value == null) Result.success(Unit) else Result.failure(IllegalStateException(ack.value))
    }

    suspend fun getMessageReactionUsers(
        roomId: Long,
        messageId: String,
        reactionId: String,
        reactionType: Int,
    ): Result<MessageReactionUsersResult> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!supportsMessageReactionUsers) {
            return Result.success(
                MessageReactionUsersResult(
                    unsupportedByServer = true,
                    source = "unsupported",
                ),
            )
        }
        val payload = JSONObject().apply {
            put("roomId", roomId)
            put("messageId", messageId)
            put("id", reactionId)
            put("type", reactionType)
        }
        val ack = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<AckResult<JSONObject?>> { cont ->
                s.emit(
                    "getMessageReactionUsers",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        val raw = ackArgs.firstOrNull() as? JSONObject
                        if (cont.isActive) cont.resume(AckResult(raw))
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取回应成员超时"))
        return Result.success(BridgeJsonMapper.parseMessageReactionUsersResponse(ack.value))
    }

    fun submitLogin(form: BridgeLoginForm, forceRefreshQr: Boolean = false): Boolean {
        val activeSocket = socket?.takeIf { it.connected() } ?: return false
        activeSocket.emit("login", BridgeJsonMapper.buildLoginPayload(form, forceRefreshQr = forceRefreshQr))
        return true
    }

    suspend fun fetchDisabledFeatures(): Set<String> {
        val s = socket?.takeIf { it.connected() } ?: return emptySet()
        val arr = withTimeoutOrNull(5_000L) {
            suspendCancellableCoroutine<JSONArray?> { cont ->
                s.emit(
                    "getDisabledFeatures",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONArray)
                    },
                )
            }
        } ?: return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                val feature = arr.optString(i, "").trim()
                if (feature.isNotEmpty()) add(feature)
            }
        }
    }

    suspend fun fetchAccountConfig(): BridgeLoginForm? {
        val s = socket?.takeIf { it.connected() } ?: return null
        if (!supportsAccountConfig) return null
        val obj = withTimeoutOrNull(5_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getAccountConfig",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return null
        return BridgeJsonMapper.parseSetupAccount(obj)
    }

    fun submitSliderTicket(ticket: String): Boolean {
        val activeSocket = socket?.takeIf { it.connected() } ?: return false
        activeSocket.emit("login-slider-ticket", ticket.trim())
        return true
    }

    fun submitVerifyReLogin(): Boolean {
        val activeSocket = socket?.takeIf { it.connected() } ?: return false
        activeSocket.emit("login-verify-reLogin")
        return true
    }

    fun requestSmsCode(): Boolean {
        val activeSocket = socket?.takeIf { it.connected() } ?: return false
        activeSocket.emit("submitSmsCode", "sendSmsCode")
        return true
    }

    fun submitSmsCode(code: String): Boolean {
        val activeSocket = socket?.takeIf { it.connected() } ?: return false
        activeSocket.emit("submitSmsCode", code.trim())
        return true
    }

    fun randomDevice(uin: Long) {
        socket?.takeIf { it.connected() }?.emit("randomDevice", uin)
    }

    fun reLogin(): Boolean {
        val activeSocket = socket?.takeIf { it.connected() } ?: return false
        activeSocket.emit("reLogin")
        return true
    }

    suspend fun fetchSelfProfile(): Result<SelfProfile> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getSelfProfile",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取个人资料超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "获取个人资料失败" }
            return Result.failure(IllegalStateException(err))
        }
        val profileObj = obj.optJSONObject("profile")
            ?: return Result.failure(IllegalStateException("Bifröst 返回资料格式无效"))
        return Result.success(
            SelfProfile(
                uin = profileObj.optLong("uin", selfUin),
                nickname = profileObj.optString("nickname", ""),
                signature = profileObj.optString("signature", ""),
            ),
        )
    }

    private suspend fun emitSelfProfileAction(
        event: String,
        arg: String,
        timeoutMs: Long,
        timeoutMessage: String,
        fallbackError: String,
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val obj = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    event,
                    arg,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException(timeoutMessage))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { fallbackError }
            return Result.failure(IllegalStateException(err))
        }
        return Result.success(Unit)
    }

    suspend fun setSelfNickname(nickname: String): Result<Unit> = emitSelfProfileAction(
        event = "setSelfNickname",
        arg = nickname,
        timeoutMs = 15_000L,
        timeoutMessage = "修改昵称超时",
        fallbackError = "修改昵称失败",
    )

    suspend fun setSelfSignature(signature: String): Result<Unit> = emitSelfProfileAction(
        event = "setSelfSignature",
        arg = signature,
        timeoutMs = 15_000L,
        timeoutMessage = "修改个性签名超时",
        fallbackError = "修改个性签名失败",
    )

    suspend fun fetchCookies(domain: String = "qun.qq.com"): Result<String> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val rawCookies = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                s.emit(
                    "getCookies",
                    domain,
                    createCancellableAck(cont) { ackArgs ->
                        val raw = ackArgs.firstOrNull()
                        val str = when (raw) {
                            is JSONObject -> raw.optString("cookies", "")
                            null, JSONObject.NULL -> ""
                            else -> raw.toString()
                        }
                        if (cont.isActive) cont.resume(str)
                    },
                )
            }
        }?.trim().orEmpty()
        if (rawCookies.isBlank()) {
            return Result.failure(IllegalStateException("未能获取 $domain 登录凭证，请确认协议端在线"))
        }
        return Result.success(rawCookies)
    }

    suspend fun setSelfAvatar(
        fileName: String,
        imageBytes: ByteArray,
        onProgress: (Float) -> Unit = {},
    ): Result<Unit> {
        val fileHash = uploadBytesToBridge(fileName, imageBytes, onProgress).getOrElse {
            return Result.failure(it)
        }
        return emitSelfProfileAction(
            event = "setSelfAvatar",
            arg = fileHash,
            timeoutMs = 30_000L,
            timeoutMessage = "设置头像超时",
            fallbackError = "设置头像失败",
        )
    }

    suspend fun setGroupEssence(
        groupId: Long,
        messageId: String,
        isSet: Boolean,
        msgSeq: Long? = null,
        msgRandom: Long? = null,
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val rawGroupId = kotlin.math.abs(groupId)
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                val ack = createCancellableAck(cont) { ackArgs ->
                    if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                }
                if (msgSeq != null && msgSeq > 0L) {
                    s.emit("setGroupEssence", rawGroupId, messageId, isSet, msgSeq, msgRandom ?: 0L, ack)
                } else {
                    s.emit("setGroupEssence", rawGroupId, messageId, isSet, ack)
                }
            }
        } ?: return Result.failure(IllegalStateException("操作精华消息超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank {
                if (isSet) "设置精华消息失败" else "移出精华消息失败"
            }
            return Result.failure(IllegalStateException(err))
        }
        return Result.success(Unit)
    }

    suspend fun fetchGroupEssenceMessages(
        groupId: Long,
        pageIndex: Int = 0,
        pageSize: Int = 20,
    ): Result<Pair<JSONArray, Boolean>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val rawGroupId = kotlin.math.abs(groupId)
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getGroupEssenceMessages",
                    rawGroupId,
                    pageIndex,
                    pageSize,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取群精华消息超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "获取群精华消息失败" }
            return Result.failure(IllegalStateException(err))
        }
        val messages = obj.optJSONArray("messages") ?: JSONArray()
        val isEnd = obj.optBoolean("isEnd", true)
        return Result.success(messages to isEnd)
    }

    suspend fun fetchGroupHonorInfo(
        groupId: Long,
        type: String = "all",
    ): Result<JSONObject> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val rawGroupId = kotlin.math.abs(groupId)
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "getGroupHonorInfo",
                    rawGroupId,
                    type,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取群荣誉信息超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "获取群荣誉信息失败" }
            return Result.failure(IllegalStateException(err))
        }
        val data = obj.optJSONObject("data")
            ?: return Result.failure(IllegalStateException("群荣誉返回数据无效"))
        return Result.success(data)
    }

    fun stickerSyncTransport(): StickerSyncTransport = object : StickerSyncTransport {
        override suspend fun requestToken(): Result<String> = requestStickerSyncToken()
        override suspend fun fetchManifest(): Result<StickerSyncManifest> = fetchStickerSyncManifest()
        override suspend fun createDirs(dirs: List<String>): Result<Unit> = createRemoteStickerDirs(dirs)
        override suspend fun deleteEntries(paths: List<String>, dirs: List<String>): Result<Unit> =
            deleteRemoteStickers(paths, dirs)
        override suspend fun downloadFile(token: String, relPath: String): Result<DownloadedStickerPayload> =
            downloadStickerFile(token, relPath)
        override suspend fun uploadFile(
            token: String,
            relPath: String,
            bytes: ByteArray,
            mtime: Long,
        ): Result<StickerSyncFileMeta> = uploadStickerFile(token, relPath, bytes, mtime)
        override suspend fun downloadFileToFile(
            token: String,
            relPath: String,
            destFile: File,
            maxBytes: Long,
        ): Result<Pair<String, Long?>> = downloadStickerFileToFile(token, relPath, destFile, maxBytes)
        override suspend fun uploadFileFromFile(
            token: String,
            relPath: String,
            file: File,
            mtime: Long,
        ): Result<StickerSyncFileMeta> = uploadStickerFileFromFile(token, relPath, file, mtime)
    }

    suspend fun requestStickerSyncToken(): Result<String> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "stickerSync:requestToken",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取表情同步凭证超时"))
        val token = obj.optString("token", "").trim()
        if (!obj.optBoolean("ok", false) || token.isEmpty()) {
            val err = obj.optString("error", "").ifBlank { "获取表情同步凭证失败" }
            return Result.failure(IllegalStateException(err))
        }
        return Result.success(token)
    }

    suspend fun fetchStickerSyncManifest(): Result<StickerSyncManifest> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val obj = withTimeoutOrNull(30_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "stickerSync:manifest",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取远端表情清单超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "获取远端表情清单失败" }
            return Result.failure(IllegalStateException(err))
        }
        val revision = obj.optLong("revision", 0L)
        val filesArr = obj.optJSONArray("files")
        val files = buildList {
            if (filesArr != null) {
                for (i in 0 until filesArr.length()) {
                    val item = filesArr.optJSONObject(i) ?: continue
                    val p = item.optString("path", "").trim()
                    val sha = item.optString("sha256", "").trim()
                    if (p.isNotEmpty() && sha.isNotEmpty()) {
                        add(
                            StickerSyncFileMeta(
                                path = p,
                                sha256 = sha,
                                size = item.optLong("size", 0L),
                                mtime = item.optLong("mtime", 0L),
                            ),
                        )
                    }
                }
            }
        }
        val dirsArr = obj.optJSONArray("dirs")
        val dirs = buildList {
            if (dirsArr != null) {
                for (i in 0 until dirsArr.length()) {
                    val d = dirsArr.optString(i, "").trim()
                    if (d.isNotEmpty()) add(d)
                }
            }
        }
        return Result.success(StickerSyncManifest(revision = revision, files = files, dirs = dirs))
    }

    suspend fun createRemoteStickerDirs(dirs: List<String>): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val payload = JSONObject().put("dirs", JSONArray(dirs))
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "stickerSync:mkdir",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("创建远端表情目录超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "").ifBlank { "创建远端表情目录失败" }))
        }
        return Result.success(Unit)
    }

    suspend fun deleteRemoteStickers(paths: List<String>, dirs: List<String>): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        val payload = JSONObject()
            .put("paths", JSONArray(paths))
            .put("dirs", JSONArray(dirs))
        val obj = withTimeoutOrNull(20_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "stickerSync:delete",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("删除远端表情超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "").ifBlank { "删除远端表情失败" }))
        }
        return Result.success(Unit)
    }

    suspend fun downloadStickerFile(token: String, relPath: String): Result<DownloadedStickerPayload> =
        withContext(Dispatchers.IO) {
            val base = baseUrl.trimEnd('/')
            val httpUrl = "$base/api/sticker-sync/file".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("path", relPath)
                ?.build()
                ?: return@withContext Result.failure(IllegalStateException("Bifröst 地址无效"))
            val client = if (BridgeHealthClient.isLocalAddress(base)) localStickerSyncHttpClient else stickerSyncHttpClient
            val req = Request.Builder()
                .url(httpUrl)
                .header("X-Sticker-Token", token)
                .get()
                .build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("下载表情失败 (HTTP ${resp.code})")
                    }
                    val respBody = resp.body ?: error("响应内容为空")
                    val bytes = readBoundedBytesOrThrow(
                        input = respBody.byteStream(),
                        maxBytes = STICKER_SYNC_MAX_FILE_BYTES,
                        tooLargeMessage = "表情文件超过 15 MB 限制",
                        expectedBytes = respBody.contentLength(),
                    )
                    val mtime = resp.header("X-Sticker-Mtime")?.toLongOrNull()
                    DownloadedStickerPayload(bytes = bytes, mtime = mtime)
                }
            }
        }

    suspend fun downloadStickerFileToFile(
        token: String,
        relPath: String,
        destFile: File,
        maxBytes: Long = STICKER_SYNC_MAX_FILE_BYTES,
    ): Result<Pair<String, Long?>> = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        val httpUrl = "$base/api/sticker-sync/file".toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("path", relPath)
            ?.build()
            ?: return@withContext Result.failure(IllegalStateException("Bifröst 地址无效"))
        val client = if (BridgeHealthClient.isLocalAddress(base)) localStickerSyncHttpClient else stickerSyncHttpClient
        val req = Request.Builder()
            .url(httpUrl)
            .header("X-Sticker-Token", token)
            .get()
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("下载表情失败 (HTTP ${resp.code})")
                }
                val respBody = resp.body ?: error("响应内容为空")
                val (_, sha256) = copyBoundedStreamToFile(
                    input = respBody.byteStream(),
                    destFile = destFile,
                    maxBytes = maxBytes,
                    tooLargeMessage = "表情文件超过大小限制",
                )
                val mtime = resp.header("X-Sticker-Mtime")?.toLongOrNull()
                sha256 to mtime
            }
        }
    }

    suspend fun uploadStickerFile(
        token: String,
        relPath: String,
        bytes: ByteArray,
        mtime: Long,
    ): Result<StickerSyncFileMeta> = uploadStickerBody(
        token = token,
        relPath = relPath,
        body = bytes.toRequestBody(OCTET_STREAM_MEDIA_TYPE),
        fallbackSize = bytes.size.toLong(),
        mtime = mtime,
    )

    suspend fun uploadStickerFileFromFile(
        token: String,
        relPath: String,
        file: File,
        mtime: Long,
    ): Result<StickerSyncFileMeta> = uploadStickerBody(
        token = token,
        relPath = relPath,
        body = file.asRequestBody(OCTET_STREAM_MEDIA_TYPE),
        fallbackSize = file.length(),
        mtime = mtime,
    )

    private suspend fun uploadStickerBody(
        token: String,
        relPath: String,
        body: RequestBody,
        fallbackSize: Long,
        mtime: Long,
    ): Result<StickerSyncFileMeta> = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        val httpUrl = "$base/api/sticker-sync/file".toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("path", relPath)
            ?.addQueryParameter("mtime", mtime.toString())
            ?.build()
            ?: return@withContext Result.failure(IllegalStateException("Bifröst 地址无效"))
        val client = if (BridgeHealthClient.isLocalAddress(base)) localStickerSyncHttpClient else stickerSyncHttpClient
        val req = Request.Builder()
            .url(httpUrl)
            .header("X-Sticker-Token", token)
            .put(body)
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                val rawBody = readBoundedStringOrThrow(
                    body = resp.body,
                    maxBytes = MAX_HTTP_JSON_RESPONSE_BYTES,
                    tooLargeMessage = "上传表情响应体过大",
                )
                if (!resp.isSuccessful) {
                    val err = runCatching { JSONObject(rawBody).optString("error", "") }.getOrDefault("")
                    error(err.ifBlank { "上传表情失败 (HTTP ${resp.code})" })
                }
                val root = JSONObject(rawBody)
                if (!root.optBoolean("ok", false)) {
                    error(root.optString("error", "").ifBlank { "上传表情失败" })
                }
                val fileObj = root.optJSONObject("file") ?: error("服务端未返回文件信息")
                StickerSyncFileMeta(
                    path = fileObj.optString("path", relPath),
                    sha256 = fileObj.optString("sha256", ""),
                    size = fileObj.optLong("size", fallbackSize),
                    mtime = fileObj.optLong("mtime", mtime),
                )
            }
        }
    }

    fun asDraftSyncTransport(): DraftSyncTransport = object : DraftSyncTransport {
        override suspend fun fetchAllDrafts(): Result<DraftSyncSnapshot> = this@BridgeClient.fetchAllDrafts()
        override suspend fun pushDraft(draft: ChatDraft, force: Boolean): Result<DraftSyncSetResult> =
            this@BridgeClient.pushDraft(draft, force)
        override suspend fun clearAllDrafts(): Result<Long> = this@BridgeClient.clearAllDrafts()
    }

    suspend fun fetchAllDrafts(): Result<DraftSyncSnapshot> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!draftSync) return Result.failure(IllegalStateException("当前 Bifröst 不支持草稿同步"))
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "draftSync:getAll",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取云端草稿超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "获取云端草稿失败" }
            return Result.failure(IllegalStateException(err))
        }
        return Result.success(ChatDraftCodec.parseSnapshot(obj))
    }

    suspend fun pushDraft(draft: ChatDraft, force: Boolean = true): Result<DraftSyncSetResult> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!draftSync) return Result.failure(IllegalStateException("当前 Bifröst 不支持草稿同步"))
        val payload = ChatDraftCodec.encodePushPayload(draft, force)
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "draftSync:set",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("同步草稿超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "同步草稿失败" }
            return Result.failure(IllegalStateException(err))
        }
        val record = ChatDraftCodec.parseChatDraft(obj.optJSONObject("record"))
            ?: return Result.failure(IllegalStateException("服务端未返回草稿记录"))
        return Result.success(
            DraftSyncSetResult(
                applied = obj.optBoolean("applied", false),
                revision = obj.optLong("revision", 0L),
                record = record,
            ),
        )
    }

    /** 关闭连接前的尽力发送，避免因退出过程取消协程导致最后一次草稿丢失。 */
    fun pushDraftBestEffort(draft: ChatDraft, force: Boolean = true): Boolean {
        val s = socket?.takeIf { it.connected() } ?: return false
        if (!draftSync) return false
        return runCatching {
            s.emit("draftSync:set", ChatDraftCodec.encodePushPayload(draft, force))
            true
        }.getOrDefault(false)
    }

    suspend fun clearAllDrafts(): Result<Long> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!draftSync) return Result.failure(IllegalStateException("当前 Bifröst 不支持草稿同步"))
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "draftSync:clearAll",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("清空云端草稿超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "清空云端草稿失败" }
            return Result.failure(IllegalStateException(err))
        }
        return Result.success(obj.optLong("updatedAt", System.currentTimeMillis()))
    }

    suspend fun fetchAiAssistantSnapshot(): Result<AiAssistantSyncSnapshot> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiAssistantSync) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 助手同步"))
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantGetSnapshot",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取 AI 助手同步数据超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "拉取 AI 助手同步数据失败")))
        }
        return Result.success(AiAssistantCodec.decodeSnapshot(obj))
    }

    suspend fun upsertAiAssistantProfile(profile: AiAssistantProfile): Result<AiAssistantProfile> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiAssistantSync) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 助手同步"))
        val payload = AiAssistantCodec.encodeProfile(profile)
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantUpsertProfile",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("同步 AI 助手人设超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "同步 AI 助手人设失败")))
        }
        val returned = AiAssistantCodec.decodeProfile(obj.optJSONObject("profile")) ?: profile
        return Result.success(returned)
    }

    suspend fun upsertAiAssistantMessage(message: AiAssistantMessage): Result<AiAssistantMessage> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiAssistantSync) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 助手同步"))
        val payload = AiAssistantCodec.encodeMessage(message)
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantUpsertMessage",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("同步 AI 助手消息超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "同步 AI 助手消息失败")))
        }
        val returned = AiAssistantCodec.decodeMessage(obj.optJSONObject("message")) ?: message
        return Result.success(returned)
    }

    suspend fun deleteAiAssistantMessages(
        assistantId: String,
        messageIds: List<String> = emptyList(),
        clearAll: Boolean = false,
    ): Result<Int> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiAssistantSync) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 助手同步"))
        val payload = JSONObject().apply {
            put("assistantId", assistantId)
            put("clearAll", clearAll)
            put("messageIds", JSONArray().apply { messageIds.forEach { put(it) } })
        }
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantDeleteMessages",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("删除云端 AI 助手消息超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "删除云端 AI 助手消息失败")))
        }
        return Result.success(obj.optInt("deletedCount", 0))
    }

    suspend fun upsertAiBriefingTask(task: AiBriefingTask): Result<AiBriefingTask> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiAssistantSync) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 助手同步"))
        val payload = AiAssistantCodec.encodeBriefingTask(task)
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantUpsertBriefingTask",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("同步定时简报配置超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "同步定时简报配置失败")))
        }
        return Result.success(AiAssistantCodec.decodeBriefingTask(obj.optJSONObject("task")) ?: task)
    }

    suspend fun deleteAiBriefingTask(taskId: String): Result<Boolean> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiAssistantSync) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 助手同步"))
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantDeleteBriefingTask",
                    taskId,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("删除定时简报超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "删除定时简报失败")))
        }
        return Result.success(obj.optBoolean("removed", false))
    }

    suspend fun claimAiBriefingRun(
        taskId: String,
        slotKey: String,
        deviceId: String,
        leaseMs: Long = 10 * 60_000L,
    ): Result<AiBriefingClaimResult> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiAssistantSync) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 助手同步"))
        val payload = JSONObject().apply {
            put("taskId", taskId)
            put("slotKey", slotKey)
            put("deviceId", deviceId)
            put("leaseMs", leaseMs)
        }
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantClaimBriefingRun",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("申请简报执行锁超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "申请简报执行锁失败")))
        }
        return Result.success(
            AiBriefingClaimResult(
                granted = obj.optBoolean("granted", false),
                ownerDeviceId = obj.optString("ownerDeviceId", ""),
                completed = obj.optBoolean("completed", false),
            ),
        )
    }

    suspend fun finishAiBriefingRun(
        taskId: String,
        slotKey: String,
        deviceId: String,
        status: String,
        coveredUntilMs: Long = 0L,
        error: String = "",
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiAssistantSync) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 助手同步"))
        val payload = JSONObject().apply {
            put("taskId", taskId)
            put("slotKey", slotKey)
            put("deviceId", deviceId)
            put("status", status)
            put("coveredUntilMs", coveredUntilMs)
            put("error", error)
        }
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantFinishBriefingRun",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("上报简报执行状态超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "上报简报执行状态失败")))
        }
        return Result.success(Unit)
    }

    // =========================================================================
    // Bifröst 服务端 AI 运行时 RPC（BYOK 配置 / 助手 Agent / 简报 / 房间总结 / 模糊检索）
    // =========================================================================

    suspend fun fetchBridgeAiConfig(): Result<AiConfig> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val obj = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiConfigGet",
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取服务端 AI 配置超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "拉取服务端 AI 配置失败")))
        }
        return Result.success(AiConfigCodec.decode(obj.optJSONObject("config")))
    }

    suspend fun saveBridgeAiConfig(config: AiConfig): Result<AiConfig> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val payload = AiConfigCodec.encode(config)
        val obj = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiConfigSave",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("保存服务端 AI 配置超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "保存服务端 AI 配置失败")))
        }
        return Result.success(AiConfigCodec.decode(obj.optJSONObject("config")))
    }

    suspend fun testBridgeAiModelConfig(modelConfig: AiModelConfig): AiConnectionTestResult {
        val s = socket?.takeIf { it.connected() }
            ?: return AiConnectionTestResult(ok = false, latencyMs = 0L, message = "Bifröst 未连接")
        if (!aiRuntime) {
            return AiConnectionTestResult(ok = false, latencyMs = 0L, message = "当前 Bifröst 暂不支持服务端 AI 运行时")
        }
        val payload = AiConfigCodec.encodeModelConfig(modelConfig)
        val obj = withTimeoutOrNull(35_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiConfigTest",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return AiConnectionTestResult(ok = false, latencyMs = 0L, message = "Bifröst 连通性测试超时")
        return AiConnectionTestResult(
            ok = obj.optBoolean("ok", false),
            latencyMs = obj.optLong("latencyMs", 0L),
            message = obj.optString("message", if (obj.optBoolean("ok", false)) "连接正常" else "连接失败"),
            replyPreview = obj.optString("replyPreview", ""),
        )
    }

    suspend fun fetchBridgeAiModels(modelConfig: AiModelConfig): Result<List<String>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val payload = AiConfigCodec.encodeModelConfig(modelConfig)
        val obj = withTimeoutOrNull(30_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiConfigFetchModels",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取模型列表超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "获取模型列表失败")))
        }
        val arr = obj.optJSONArray("models")
        val list = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val m = arr.optString(i, "").trim()
                    if (m.isNotEmpty()) add(m)
                }
            }
        }
        return Result.success(list)
    }

    suspend fun testBridgeAiWebSearch(
        webSearch: AiWebSearchConfig,
        query: String = "",
    ): AiWebSearchTestResult {
        val s = socket?.takeIf { it.connected() }
            ?: return AiWebSearchTestResult(ok = false, message = "Bifröst 未连接")
        if (!aiRuntime) {
            return AiWebSearchTestResult(ok = false, message = "当前 Bifröst 暂不支持服务端 AI 联网搜索")
        }
        val payload = JSONObject().apply {
            put("webSearch", AiConfigCodec.encodeWebSearchConfig(webSearch))
            if (query.isNotBlank()) put("query", query.trim())
        }
        val obj = withTimeoutOrNull(30_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiWebSearchTest",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return AiWebSearchTestResult(ok = false, message = "联网搜索连通性测试超时")
        return AiWebSearchTestResult(
            ok = obj.optBoolean("ok", false),
            message = obj.optString("message", if (obj.optBoolean("ok", false)) "连接正常" else "测试失败"),
            resolvedSearchUrl = obj.optString("resolvedSearchUrl", ""),
            resolvedFetchUrl = obj.optString("resolvedFetchUrl", ""),
            resultCount = obj.optInt("resultCount", 0),
            topTitle = obj.optString("topTitle", ""),
            durationMs = obj.optLong("durationMs", 0L),
        )
    }

    suspend fun fetchAiAssistantRuntimeState(): Result<AiAssistantRuntimeStateSnapshot> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantRuntimeGetState",
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取 AI 运行状态超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "获取 AI 运行状态失败")))
        }
        return Result.success(parseAiRuntimeState(obj.optJSONObject("state") ?: JSONObject()))
    }

    suspend fun sendAiAssistantRuntimeMessage(
        text: String,
        images: List<AiChatImageAttachment> = emptyList(),
        files: List<AiAssistantFileAttachment> = emptyList(),
    ): Result<String> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val payload = JSONObject().apply {
            put("text", text)
            if (images.isNotEmpty()) {
                put(
                    "images",
                    JSONArray().apply {
                        images.take(6).forEach { img ->
                            put(
                                JSONObject().apply {
                                    put("label", img.label)
                                    put("mimeType", img.mimeType)
                                    put("base64Data", img.base64Data)
                                    if (img.width > 0) put("width", img.width)
                                    if (img.height > 0) put("height", img.height)
                                },
                            )
                        }
                    },
                )
            }
            if (files.isNotEmpty()) {
                put("files", AiAssistantCodec.encodeFileAttachments(files))
            }
        }
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantSend",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("发送 AI 消息超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "发送 AI 消息失败")))
        }
        return Result.success(obj.optString("id", ""))
    }

    suspend fun uploadAiWorkspaceFile(
        assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
        fileName: String,
        bytes: ByteArray,
        mimeType: String = "application/octet-stream",
        dir: String = "inbox",
    ): Result<AiAssistantFileAttachment> = uploadAiWorkspaceRequestBody(
        assistantId = assistantId,
        fileName = fileName,
        body = bytes.toRequestBody(OCTET_STREAM_MEDIA_TYPE),
        mimeType = mimeType,
        dir = dir,
    )

    /**
     * Streams a local [file] directly to the AI workspace upload endpoint without reading it into
     * a full-file [ByteArray] in heap memory.
     */
    suspend fun uploadAiWorkspaceFile(
        assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
        fileName: String,
        file: File,
        mimeType: String = "application/octet-stream",
        dir: String = "inbox",
    ): Result<AiAssistantFileAttachment> {
        if (!file.exists() || !file.isFile) {
            return Result.failure(IllegalStateException("待上传文件不存在"))
        }
        return uploadAiWorkspaceRequestBody(
            assistantId = assistantId,
            fileName = fileName,
            body = file.asRequestBody(OCTET_STREAM_MEDIA_TYPE),
            mimeType = mimeType,
            dir = dir,
        )
    }

    private suspend fun uploadAiWorkspaceRequestBody(
        assistantId: String,
        fileName: String,
        body: RequestBody,
        mimeType: String,
        dir: String,
    ): Result<AiAssistantFileAttachment> {
        val s = socket?.takeIf { authenticated && it.connected() }
            ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiWorkspace) {
            return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 工作区文件功能，请升级 Bifröst"))
        }
        val token = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                s.emit(
                    "requestToken",
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull()?.toString()) },
                )
            }
        }?.takeIf { it.isNotBlank() } ?: return Result.failure(IllegalStateException("获取工作区上传凭证超时"))

        val base = baseUrl.trimEnd('/')
        val uploadUrl = "$base/api/$token/aiWorkspace/upload".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("assistantId", assistantId.ifBlank { AiAssistantIds.PRIMARY_ASSISTANT_ID })
            ?.addQueryParameter("fileName", fileName.ifBlank { "upload.bin" })
            ?.addQueryParameter("dir", dir.ifBlank { "inbox" })
            ?.addQueryParameter("mimeType", mimeType.ifBlank { "application/octet-stream" })
            ?.build()
            ?: return Result.failure(IllegalStateException("无效的 Bifröst 地址"))

        return withContext(Dispatchers.IO) {
            try {
                currentCoroutineContext().ensureActive()
                val request = Request.Builder()
                    .url(uploadUrl)
                    .post(body)
                    .header("Connection", "close")
                    .build()
                val activeUpload = if (BridgeHealthClient.isLocalAddress(baseUrl)) localUploadHttpClient else uploadHttpClient
                val call = activeUpload.newCall(request)
                val response = suspendCancellableCoroutine<Response> { cont ->
                    cont.invokeOnCancellation { call.cancel() }
                    call.enqueue(
                        object : Callback {
                            override fun onFailure(call: Call, e: IOException) {
                                if (cont.isActive) cont.resumeWithException(e)
                            }

                            override fun onResponse(call: Call, response: Response) {
                                if (cont.isActive) cont.resume(response) else response.close()
                            }
                        },
                    )
                }
                response.use { res ->
                    val rawBody = readBoundedStringOrThrow(
                        body = res.body,
                        maxBytes = MAX_HTTP_JSON_RESPONSE_BYTES,
                        tooLargeMessage = "AI 工作区上传响应体过大",
                    )
                    val parsed = runCatching { JSONObject(rawBody) }.getOrNull()
                    if (!res.isSuccessful || parsed?.optBoolean("ok", false) != true) {
                        val errMsg = parsed?.optString("error", "")?.takeIf { it.isNotBlank() }
                            ?: if (res.code == 413) "文件超过 25 MB 限制" else "上传失败（HTTP ${res.code}）"
                        throw IllegalStateException(errMsg)
                    }
                    val fileObj = parsed.optJSONObject("file")
                    val attachment = AiAssistantCodec.decodeFileAttachment(fileObj)
                        ?: throw IllegalStateException("服务端未返回有效的文件元数据")
                    Result.success(attachment)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun listAiWorkspaceFiles(
        assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
        dir: String = "",
    ): Result<AiWorkspaceSummary> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiWorkspace) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 工作区"))
        val payload = JSONObject().apply {
            put("assistantId", assistantId.ifBlank { AiAssistantIds.PRIMARY_ASSISTANT_ID })
            if (dir.isNotBlank()) put("dir", dir)
        }
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiWorkspaceList",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取 AI 工作区文件列表超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "拉取工作区文件失败")))
        }
        return Result.success(AiAssistantCodec.decodeWorkspaceSummary(obj))
    }

    suspend fun deleteAiWorkspaceFile(
        assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
        path: String,
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiWorkspace) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 工作区"))
        val payload = JSONObject().apply {
            put("assistantId", assistantId.ifBlank { AiAssistantIds.PRIMARY_ASSISTANT_ID })
            put("path", path)
        }
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiWorkspaceDelete",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("删除工作区文件超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "删除工作区文件失败")))
        }
        return Result.success(Unit)
    }

    suspend fun clearAiWorkspace(
        assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    ): Result<Int> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiWorkspace) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 工作区"))
        val payload = JSONObject().put("assistantId", assistantId.ifBlank { AiAssistantIds.PRIMARY_ASSISTANT_ID })
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiWorkspaceClear",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("清空工作区超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "清空工作区失败")))
        }
        return Result.success(obj.optInt("clearedFiles", 0))
    }

    suspend fun getAiWorkspaceDownloadUrl(
        assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
        path: String,
    ): Result<String> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiWorkspace) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持 AI 工作区"))
        val payload = JSONObject().apply {
            put("assistantId", assistantId.ifBlank { AiAssistantIds.PRIMARY_ASSISTANT_ID })
            put("path", path)
        }
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiWorkspaceGetDownloadUrl",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("获取工作区文件下载链接超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "获取工作区文件下载链接失败")))
        }
        val downloadPath = obj.optString("downloadPath", "").trim()
        if (downloadPath.isEmpty()) {
            return Result.failure(IllegalStateException("服务端未返回有效下载链接"))
        }
        val fullUrl = if (downloadPath.startsWith("http://", ignoreCase = true) ||
            downloadPath.startsWith("https://", ignoreCase = true)
        ) {
            downloadPath
        } else {
            "${baseUrl.trimEnd('/')}/${downloadPath.trimStart('/')}"
        }
        return Result.success(fullUrl)
    }

    suspend fun getAiWorkspaceTerminalHistory(
        assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    ): Result<AiTerminalState> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiWorkspaceTerminal) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持工作区终端"))
        val payload = JSONObject().apply {
            put("assistantId", assistantId.ifBlank { AiAssistantIds.PRIMARY_ASSISTANT_ID })
        }
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiWorkspaceTerminalHistory",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取终端历史超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "拉取终端历史失败")))
        }
        return Result.success(AiAssistantCodec.decodeTerminalState(obj))
    }

    suspend fun execAiWorkspaceTerminalCommand(
        command: String,
        cwd: String = "",
        timeoutSec: Int = 20,
        assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    ): Result<AiTerminalCommandRecord> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiWorkspaceTerminal) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持工作区终端"))
        val payload = JSONObject().apply {
            put("assistantId", assistantId.ifBlank { AiAssistantIds.PRIMARY_ASSISTANT_ID })
            put("command", command)
            if (cwd.isNotBlank()) put("cwd", cwd)
            put("timeoutSec", timeoutSec.coerceIn(1, 60))
        }
        val obj = withTimeoutOrNull((timeoutSec.coerceIn(1, 60) + 10) * 1000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiWorkspaceTerminalExec",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("终端命令请求超时"))
        val rec = AiAssistantCodec.decodeTerminalCommandRecord(obj.optJSONObject("record"))
        if (rec != null) {
            return Result.success(rec)
        }
        return Result.failure(IllegalStateException(obj.optString("error", "执行命令失败")))
    }

    suspend fun killAiWorkspaceTerminalCommand(
        assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    ): Result<Boolean> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiWorkspaceTerminal) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持工作区终端"))
        val payload = JSONObject().apply {
            put("assistantId", assistantId.ifBlank { AiAssistantIds.PRIMARY_ASSISTANT_ID })
        }
        val obj = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiWorkspaceTerminalKill",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("中止命令超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "中止命令失败")))
        }
        return Result.success(obj.optBoolean("killed", false))
    }

    suspend fun clearAiWorkspaceTerminalHistory(
        assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    ): Result<AiTerminalState> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiWorkspaceTerminal) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持工作区终端"))
        val payload = JSONObject().apply {
            put("assistantId", assistantId.ifBlank { AiAssistantIds.PRIMARY_ASSISTANT_ID })
        }
        val obj = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiWorkspaceTerminalClear",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("清空终端记录超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "清空终端记录失败")))
        }
        return Result.success(AiAssistantCodec.decodeTerminalState(obj))
    }

    suspend fun regenerateAiAssistantRuntimeReply(messageId: String): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantRegenerate",
                    JSONObject().put("messageId", messageId),
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("请求重新生成超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "重新生成失败")))
        }
        return Result.success(Unit)
    }

    suspend fun stopAiAssistantRuntimeGeneration(): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val obj = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantStop",
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("停止生成超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "停止生成失败")))
        }
        return Result.success(Unit)
    }

    suspend fun performAiAssistantQueueAction(action: String, id: String = ""): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val payload = JSONObject().put("action", action).apply {
            if (id.isNotBlank()) put("id", id)
        }
        val obj = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantQueueAction",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("操作待发送队列超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "操作队列失败")))
        }
        return Result.success(Unit)
    }

    suspend fun triggerAiBriefingOnBridge(taskId: String, replaceMessageId: String? = null): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val payload = JSONObject().put("taskId", taskId).apply {
            if (!replaceMessageId.isNullOrBlank()) put("replaceMessageId", replaceMessageId)
        }
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiAssistantTriggerBriefing",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("触发服务端简报超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "触发简报失败")))
        }
        return Result.success(Unit)
    }

    suspend fun fetchBridgeAiSummaryStates(): Result<List<AiSummaryRoomState>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiSummaryGetStates",
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取服务端总结状态超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "拉取总结状态失败")))
        }
        val arr = obj.optJSONArray("states")
        val list = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    parseAiServerSummaryState(arr.optJSONObject(i))?.let(::add)
                }
            }
        }
        return Result.success(list)
    }

    suspend fun startAiSummaryOnBridge(
        roomId: Long,
        roomName: String,
        range: AiSummaryRange,
        detailLevel: AiSummaryDetailLevel,
        includeImages: Boolean,
        focusHint: String,
        customStartMs: Long?,
        customEndMs: Long?,
        customStartText: String,
        customEndText: String,
        unreadCount: Int? = null,
        unreadAnchorMessageId: String? = null,
    ): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val payload = JSONObject().apply {
            put("roomId", roomId)
            put("roomName", roomName)
            put("range", range.name)
            put("detailLevel", if (detailLevel == AiSummaryDetailLevel.DETAILED) "detailed" else "concise")
            put("includeImages", includeImages)
            put("focusHint", focusHint)
            if (customStartMs != null) put("customStartMs", customStartMs)
            if (customEndMs != null) put("customEndMs", customEndMs)
            put("customStartText", customStartText)
            put("customEndText", customEndText)
            if (unreadCount != null && unreadCount > 0) put("unreadCount", unreadCount)
            if (!unreadAnchorMessageId.isNullOrBlank()) put("unreadAnchorMessageId", unreadAnchorMessageId.trim())
        }
        val obj = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiSummaryStart",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("启动服务端消息总结超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "启动消息总结失败")))
        }
        return Result.success(Unit)
    }

    suspend fun stopAiSummaryOnBridge(roomId: Long): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiSummaryStop",
                    roomId,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        }
        return Result.success(Unit)
    }

    suspend fun fetchBridgeAiForwardSummaryStates(): Result<List<AiForwardSummaryState>> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val obj = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiForwardSummaryGetStates",
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("拉取服务端转发总结状态超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "拉取转发总结状态失败")))
        }
        val arr = obj.optJSONArray("states")
        val list = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    parseAiServerForwardSummaryState(arr.optJSONObject(i))?.let(::add)
                }
            }
        }
        return Result.success(list)
    }

    suspend fun startAiForwardSummaryOnBridge(
        card: ForwardCardInfo,
        sourceRoomId: Long,
        sourceRoomName: String,
        detailLevel: AiSummaryDetailLevel,
        includeImages: Boolean,
        focusHint: String,
    ): Result<String> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val summaryKey = AiForwardSummaryKey.of(card)
        val payload = JSONObject().apply {
            put("summaryKey", summaryKey)
            put("resId", card.resId.trim())
            put("fileName", card.fileName.trim().ifEmpty { "MultiMsg" })
            if (card.nestedFileName.isNotBlank()) put("nestedFileName", card.nestedFileName.trim())
            if (card.fallbackResId.isNotBlank()) put("fallbackResId", card.fallbackResId.trim())
            put("title", card.title.trim().ifEmpty { "聊天记录" })
            put("sourceRoomId", sourceRoomId)
            put("sourceRoomName", sourceRoomName)
            put("detailLevel", if (detailLevel == AiSummaryDetailLevel.DETAILED) "detailed" else "concise")
            put("includeImages", includeImages)
            put("focusHint", focusHint)
        }
        val obj = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiForwardSummaryStart",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("启动服务端合并转发总结超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "启动合并转发总结失败")))
        }
        return Result.success(obj.optString("summaryKey", summaryKey).ifBlank { summaryKey })
    }

    suspend fun stopAiForwardSummaryOnBridge(summaryKey: String): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiForwardSummaryStop",
                    summaryKey,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        }
        return Result.success(Unit)
    }

    suspend fun runAiSearchOnBridge(
        searchId: String,
        query: String,
        targetRoomIds: List<Long>,
    ): Result<AiServerSearchProgress> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!aiRuntime) return Result.failure(IllegalStateException("当前 Bifröst 暂不支持服务端 AI 运行时"))
        val payload = JSONObject().apply {
            put("searchId", searchId)
            put("query", query)
            put("targetRoomIds", JSONArray().apply { targetRoomIds.forEach { put(it) } })
        }
        val obj = withTimeoutOrNull(90_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "aiSearchRun",
                    payload,
                    createCancellableAck(cont) { ackArgs -> if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject) },
                )
            }
        } ?: return Result.failure(IllegalStateException("Bifröst AI 检索超时"))
        if (!obj.optBoolean("ok", false)) {
            return Result.failure(IllegalStateException(obj.optString("error", "AI 检索失败")))
        }
        val resObj = obj.optJSONObject("result") ?: JSONObject()
        resObj.put("searchId", searchId)
        resObj.put("query", query)
        resObj.put("phase", "COMPLETED")
        return Result.success(
            parseAiServerSearchProgress(resObj)
                ?: AiServerSearchProgress(searchId = searchId, query = query, phase = AiChatSearchPhase.COMPLETED),
        )
    }

    fun stopAiSearchOnBridge(searchId: String) {
        val s = socket?.takeIf { it.connected() } ?: return
        if (!aiRuntime) return
        s.emit("aiSearchStop", searchId)
    }

    private fun parseAiRuntimeState(obj: JSONObject): AiAssistantRuntimeStateSnapshot {
        fun parseFollowUps(arr: JSONArray?): List<AiPendingFollowUp> {
            if (arr == null || arr.length() == 0) return emptyList()
            return buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("id", "").trim()
                    if (id.isEmpty()) continue
                    val text = item.optString("text", "")
                    val imgCount = item.optInt("imageCount", 0)
                    val fileCount = item.optInt("fileCount", 0)
                    val display = text.ifBlank {
                        when {
                            fileCount > 0 -> "[$fileCount 个文件]"
                            imgCount > 0 -> "[$imgCount 张图片]"
                            else -> ""
                        }
                    }
                    add(
                        AiPendingFollowUp(
                            id = id,
                            text = display,
                            fileCount = fileCount,
                            createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                        ),
                    )
                }
            }
        }
        val runningIds = LinkedHashSet<String>()
        obj.optJSONArray("runningBriefingTaskIds")?.let { arr ->
            for (i in 0 until arr.length()) {
                val id = arr.optString(i, "").trim()
                if (id.isNotEmpty()) runningIds.add(id)
            }
        }
        val progressMap = LinkedHashMap<String, String>()
        obj.optJSONObject("briefingProgressByTaskId")?.let { pObj ->
            val keys = pObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                progressMap[k] = pObj.optString(k, "")
            }
        }
        val rawStreamId = if (obj.isNull("streamingMessageId")) "" else obj.optString("streamingMessageId", "").trim()
        return AiAssistantRuntimeStateSnapshot(
            assistantId = obj.optString("assistantId", "primary"),
            generating = obj.optBoolean("generating", false),
            streamingMessageId = rawStreamId.ifEmpty { null },
            streamingContent = obj.optString("streamingContent", ""),
            streamingModelLabel = obj.optString("streamingModelLabel", ""),
            streamingCreatedAt = obj.optLong("streamingCreatedAt", 0L),
            statusHint = obj.optString("statusHint", ""),
            toolTraces = AiAssistantCodec.decodeToolTraces(obj.optJSONArray("toolTraces")),
            queuedMessages = parseFollowUps(obj.optJSONArray("queuedMessages")),
            pendingSteerMessages = parseFollowUps(obj.optJSONArray("pendingSteerMessages")),
            runningBriefingTaskIds = runningIds,
            briefingProgressByTaskId = progressMap,
        )
    }

    private fun parseAiServerSummaryState(obj: JSONObject?): AiSummaryRoomState? {
        if (obj == null) return null
        val roomId = obj.optLong("roomId", 0L)
        if (roomId == 0L) return null
        val range = runCatching { AiSummaryRange.valueOf(obj.optString("range", "LAST_24_HOURS")) }
            .getOrDefault(AiSummaryRange.LAST_24_HOURS)
        val detail = if (obj.optString("detailLevel", "concise").equals("detailed", ignoreCase = true)) {
            AiSummaryDetailLevel.DETAILED
        } else {
            AiSummaryDetailLevel.CONCISE
        }
        val phase = runCatching { AiSummaryTaskPhase.valueOf(obj.optString("phase", "IDLE")) }
            .getOrDefault(AiSummaryTaskPhase.IDLE)
        val refMap = LinkedHashMap<Int, AiSummaryMessageRef>()
        obj.optJSONArray("refs")?.let { arr ->
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                val idx = r.optInt("index", 0)
                val mid = r.optString("messageId", "").trim()
                if (idx <= 0 || mid.isEmpty()) continue
                refMap[idx] = AiSummaryMessageRef(
                    index = idx,
                    messageId = mid,
                    senderName = r.optString("senderName", ""),
                    timeText = r.optString("timeText", ""),
                    snippet = r.optString("snippet", ""),
                    timeMs = r.optLong("timeMs", 0L),
                )
            }
        }
        val errRaw = if (obj.isNull("errorMessage")) null else obj.optString("errorMessage", "").takeIf { it.isNotBlank() }
        return AiSummaryRoomState(
            roomId = roomId,
            roomName = obj.optString("roomName", ""),
            range = range,
            detailLevel = detail,
            includeImages = obj.optBoolean("includeImages", false),
            focusHint = obj.optString("focusHint", ""),
            customStartText = obj.optString("customStartText", ""),
            customEndText = obj.optString("customEndText", ""),
            modelName = obj.optString("modelName", ""),
            phase = phase,
            statusDetail = obj.optString("statusDetail", ""),
            rawMarkdown = obj.optString("rawMarkdown", ""),
            refByIndex = refMap,
            messageCount = obj.optInt("messageCount", refMap.size),
            attachedImageCount = obj.optInt("attachedImageCount", 0),
            timeSpanLabel = obj.optString("timeSpanLabel", ""),
            errorMessage = errRaw,
            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
        )
    }

    private fun parseAiServerForwardSummaryState(obj: JSONObject?): AiForwardSummaryState? {
        if (obj == null) return null
        val resId = obj.optString("resId", "").trim()
        val fileName = obj.optString("fileName", "MultiMsg").trim().ifEmpty { "MultiMsg" }
        val summaryKey = obj.optString("summaryKey", "").trim().ifEmpty {
            if (resId.isEmpty()) "" else AiForwardSummaryKey.of(resId, fileName)
        }
        if (summaryKey.isEmpty() || resId.isEmpty()) return null
        val detail = if (obj.optString("detailLevel", "concise").equals("detailed", ignoreCase = true)) {
            AiSummaryDetailLevel.DETAILED
        } else {
            AiSummaryDetailLevel.CONCISE
        }
        val phase = runCatching { AiSummaryTaskPhase.valueOf(obj.optString("phase", "IDLE")) }
            .getOrDefault(AiSummaryTaskPhase.IDLE)
        val errRaw = if (obj.isNull("errorMessage")) null else obj.optString("errorMessage", "").takeIf { it.isNotBlank() }
        return AiForwardSummaryState(
            summaryKey = summaryKey,
            resId = resId,
            fileName = fileName,
            nestedFileName = obj.optString("nestedFileName", "").trim(),
            fallbackResId = obj.optString("fallbackResId", "").trim(),
            title = obj.optString("title", "聊天记录").trim().ifEmpty { "聊天记录" },
            sourceRoomId = obj.optLong("sourceRoomId", 0L),
            sourceRoomName = obj.optString("sourceRoomName", ""),
            detailLevel = detail,
            includeImages = obj.optBoolean("includeImages", false),
            focusHint = obj.optString("focusHint", ""),
            modelName = obj.optString("modelName", ""),
            phase = phase,
            statusDetail = obj.optString("statusDetail", ""),
            rawMarkdown = obj.optString("rawMarkdown", ""),
            messageCount = obj.optInt("messageCount", 0),
            nestedForwardCount = obj.optInt("nestedForwardCount", 0),
            maxDepth = obj.optInt("maxDepth", 0),
            attachedImageCount = obj.optInt("attachedImageCount", 0),
            timeSpanLabel = obj.optString("timeSpanLabel", ""),
            errorMessage = errRaw,
            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
        )
    }

    private fun parseAiServerSearchProgress(obj: JSONObject?): AiServerSearchProgress? {
        if (obj == null) return null
        val searchId = obj.optString("searchId", "").trim()
        if (searchId.isEmpty()) return null
        val phase = runCatching { AiChatSearchPhase.valueOf(obj.optString("phase", "PLANNING")) }
            .getOrDefault(AiChatSearchPhase.PLANNING)
        val keywords = buildList {
            obj.optJSONArray("keywords")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val kw = arr.optString(i, "").trim()
                    if (kw.isNotEmpty()) add(kw)
                }
            }
        }
        val matches = buildList {
            obj.optJSONArray("matches")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val rid = m.optLong("roomId", 0L)
                    val mid = m.optString("messageId", "").trim()
                    if (rid == 0L || mid.isEmpty()) continue
                    val score = m.optInt("relevance", 80)
                    val rel = when {
                        score >= 85 -> AiSearchRelevance.HIGH
                        score >= 60 -> AiSearchRelevance.MEDIUM
                        else -> AiSearchRelevance.LOW
                    }
                    val snippet = m.optString("snippet", "")
                    val reason = m.optString("reason", "")
                    add(
                        AiSearchMatchItem(
                            roomId = rid,
                            roomName = m.optString("roomName", ""),
                            isGroup = m.optBoolean("isGroup", rid < 0L),
                            messageId = mid,
                            senderName = m.optString("senderName", ""),
                            timeMs = m.optLong("timeMs", 0L),
                            timeText = m.optString("timeText", ""),
                            title = reason.ifBlank { snippet.take(32) },
                            reason = reason,
                            quote = snippet,
                            relevance = rel,
                        ),
                    )
                }
            }
        }
        val errRaw = if (obj.isNull("errorMessage")) null else obj.optString("errorMessage", "").takeIf { it.isNotBlank() }
        return AiServerSearchProgress(
            searchId = searchId,
            query = obj.optString("query", ""),
            phase = phase,
            statusDetail = obj.optString("statusDetail", ""),
            intent = obj.optString("intent", ""),
            keywords = keywords,
            candidateClusterCount = obj.optInt("candidateClusterCount", 0),
            totalHitCount = obj.optInt("totalHitCount", 0),
            searchSourceLabel = obj.optString("searchSourceLabel", "Bifröst 全文索引"),
            summary = obj.optString("summary", ""),
            matches = matches,
            errorMessage = errRaw,
        )
    }

    suspend fun fetchScheduledMessages(roomId: Long? = null): Result<ScheduledMessagesSnapshot> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!scheduledMessages) return Result.failure(IllegalStateException("当前 Bifröst 服务端暂不支持定时发送"))
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                val ack = createCancellableAck(cont) { ackArgs ->
                    if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                }
                if (roomId != null && roomId != 0L) {
                    s.emit("scheduledMessages:list", roomId, ack)
                } else {
                    s.emit("scheduledMessages:list", ack)
                }
            }
        } ?: return Result.failure(IllegalStateException("获取定时消息列表超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "获取定时消息列表失败" }
            return Result.failure(IllegalStateException(err))
        }
        val snapshot = ScheduledMessageCodec.parseSnapshot(obj)
            ?: return Result.failure(IllegalStateException("解析定时消息列表失败"))
        return Result.success(snapshot)
    }

    suspend fun scheduleTextMessage(
        roomId: Long,
        scheduledAt: Long,
        content: String,
        replyTo: Message?,
        atMentions: List<AtMention> = emptyList(),
    ): Result<ScheduledMessageItem> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!scheduledMessages) return Result.failure(IllegalStateException("当前 Bifröst 服务端暂不支持定时发送"))
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = roomId,
            content = content,
            replyTo = replyTo,
            atMentions = atMentions,
        ).apply {
            put("scheduledAt", scheduledAt)
        }
        return emitCreateScheduledMessage(s, payload)
    }

    suspend fun scheduleImageMessage(
        roomId: Long,
        scheduledAt: Long,
        imageBytes: ByteArray,
        mimeType: String,
        caption: String,
        replyTo: Message?,
        atMentions: List<AtMention> = emptyList(),
        sticker: Boolean = false,
        imageSummary: String? = null,
        original: Boolean = false,
    ): Result<ScheduledMessageItem> = scheduleMediaViaHttp(
        roomId = roomId,
        scheduledAt = scheduledAt,
        bytes = imageBytes,
        mimeType = mimeType,
        caption = caption,
        replyTo = replyTo,
        atMentions = atMentions,
        sticker = sticker,
        imageSummary = imageSummary,
        original = original,
        tooLargeMessage = if (sticker) "表情过大，无法定时发送" else "图片过大，无法定时发送",
        timeoutMessage = if (sticker) "获取表情上传 Token 超时" else "获取图片上传 Token 超时",
    )

    suspend fun scheduleAudioMessage(
        roomId: Long,
        scheduledAt: Long,
        audioBytes: ByteArray,
        mimeType: String,
        replyTo: Message?,
    ): Result<ScheduledMessageItem> = scheduleMediaViaHttp(
        roomId = roomId,
        scheduledAt = scheduledAt,
        bytes = audioBytes,
        mimeType = mimeType,
        caption = "",
        replyTo = replyTo,
        atMentions = emptyList(),
        sticker = false,
        imageSummary = null,
        original = false,
        tooLargeMessage = "语音过大，无法定时发送",
        timeoutMessage = "获取语音上传 Token 超时",
    )

    private suspend fun scheduleMediaViaHttp(
        roomId: Long,
        scheduledAt: Long,
        bytes: ByteArray,
        mimeType: String,
        caption: String,
        replyTo: Message?,
        atMentions: List<AtMention>,
        sticker: Boolean,
        imageSummary: String?,
        original: Boolean,
        tooLargeMessage: String,
        timeoutMessage: String,
    ): Result<ScheduledMessageItem> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!scheduledMessages) return Result.failure(IllegalStateException("当前 Bifröst 服务端暂不支持定时发送"))
        val token = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                s.emit(
                    "requestToken",
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull()?.toString())
                    },
                )
            }
        }?.takeIf { it.isNotBlank() } ?: return Result.failure(IllegalStateException(timeoutMessage))

        return withContext(Dispatchers.IO) {
            runCatching {
                val sentinel = newStreamingMediaSentinel()
                val payload = BridgeJsonMapper.buildSendMessagePayload(
                    roomId = roomId,
                    content = caption,
                    replyTo = replyTo,
                    mediaBase64 = listOf(sentinel to mimeType),
                    sticker = sticker,
                    atMentions = atMentions,
                    audioFileMeta = if (mimeType.startsWith("audio/", ignoreCase = true)) {
                        mimeType to bytes.size.toLong()
                    } else {
                        null
                    },
                    imageSummary = imageSummary,
                    originalImage = original,
                ).apply {
                    put("scheduledAt", scheduledAt)
                }
                val requestBody = createStreamingMediaJsonBody(
                    payloadTemplate = payload,
                    sentinel = sentinel,
                    mediaBytes = bytes,
                    mimeType = mimeType,
                )
                val request = buildMediaUploadPostRequest(
                    url = "${baseUrl.trimEnd('/')}/api/$token/scheduledMessages",
                    body = requestBody,
                )
                val activeUpload = if (BridgeHealthClient.isLocalAddress(baseUrl)) localUploadHttpClient else uploadHttpClient
                activeUpload.newCall(request).execute().use { response ->
                    val respBody = readBoundedStringOrThrow(
                        body = response.body,
                        maxBytes = MAX_HTTP_JSON_RESPONSE_BYTES,
                        tooLargeMessage = "定时消息响应体过大",
                    )
                    val obj = runCatching { JSONObject(respBody) }.getOrNull()
                    if (!response.isSuccessful) {
                        val errMsg = obj?.optString("error", "")?.takeIf { it.isNotBlank() }
                            ?: if (response.code == 413) tooLargeMessage else "HTTP ${response.code}"
                        throw IllegalStateException(errMsg)
                    }
                    if (obj == null || !obj.optBoolean("ok", false)) {
                        val errMsg = obj?.optString("error", "")?.takeIf { it.isNotBlank() } ?: "创建定时消息失败"
                        throw IllegalStateException(errMsg)
                    }
                    ScheduledMessageCodec.parseItem(obj.optJSONObject("item"))
                        ?: throw IllegalStateException("服务端未返回定时消息详情")
                }
            }
        }
    }

    suspend fun scheduleChunkedFileMessage(
        roomId: Long,
        scheduledAt: Long,
        fileName: String,
        file: File,
        mimeType: String = "application/octet-stream",
        asVideo: Boolean = false,
        videoWidth: Int? = null,
        videoHeight: Int? = null,
        videoDurationSec: Int? = null,
        onProgress: (Float) -> Unit = {},
    ): Result<ScheduledMessageItem> {
        if (!scheduledMessages) return Result.failure(IllegalStateException("当前 Bifröst 服务端暂不支持定时发送"))
        val totalSize = file.length()
        val fileHash = uploadFileToBridge(fileName, file, onProgress, null).getOrElse {
            return Result.failure(it)
        }
        val activeSocket = waitForSocketConnected(10_000L)
            ?: return Result.failure(IllegalStateException("Bifröst 连接已断开"))
        val effectiveMime = mimeType.ifBlank { "application/octet-stream" }
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = roomId,
            content = "",
            uploadedFile = Triple(fileHash, effectiveMime, totalSize),
            uploadedFileName = fileName,
            asVideo = asVideo,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            videoDurationSec = videoDurationSec,
        ).apply {
            put("scheduledAt", scheduledAt)
        }
        return emitCreateScheduledMessage(activeSocket, payload)
    }

    private suspend fun emitCreateScheduledMessage(
        s: Socket,
        payload: JSONObject,
    ): Result<ScheduledMessageItem> {
        val obj = withTimeoutOrNull(20_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "scheduledMessages:create",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("创建定时消息超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "创建定时消息失败" }
            return Result.failure(IllegalStateException(err))
        }
        val item = ScheduledMessageCodec.parseItem(obj.optJSONObject("item"))
            ?: return Result.failure(IllegalStateException("服务端未返回定时消息详情"))
        return Result.success(item)
    }

    suspend fun updateScheduledMessage(
        id: String,
        scheduledAt: Long? = null,
        content: String? = null,
        atMentions: List<AtMention>? = null,
    ): Result<ScheduledMessageItem> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!scheduledMessages) return Result.failure(IllegalStateException("当前 Bifröst 服务端暂不支持定时发送"))
        val payload = JSONObject().apply {
            put("id", id)
            if (scheduledAt != null) put("scheduledAt", scheduledAt)
            if (content != null) put("content", content)
            if (atMentions != null) {
                val atArr = JSONArray()
                for (m in atMentions) {
                    atArr.put(
                        JSONObject().apply {
                            if (m.isAll) put("id", "all") else if (m.userId != null) put("id", m.userId)
                            put("text", m.text)
                        },
                    )
                }
                put("at", atArr)
            }
        }
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "scheduledMessages:update",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("更新定时消息超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "更新定时消息失败" }
            return Result.failure(IllegalStateException(err))
        }
        val item = ScheduledMessageCodec.parseItem(obj.optJSONObject("item"))
            ?: return Result.failure(IllegalStateException("服务端未返回更新后的定时消息"))
        return Result.success(item)
    }

    suspend fun cancelScheduledMessage(id: String): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!scheduledMessages) return Result.failure(IllegalStateException("当前 Bifröst 服务端暂不支持定时发送"))
        val payload = JSONObject().put("id", id)
        val obj = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "scheduledMessages:cancel",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("取消定时消息超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "取消定时消息失败" }
            return Result.failure(IllegalStateException(err))
        }
        return Result.success(Unit)
    }

    suspend fun sendScheduledMessageNow(id: String): Result<Unit> {
        val s = socket?.takeIf { it.connected() } ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!scheduledMessages) return Result.failure(IllegalStateException("当前 Bifröst 服务端暂不支持定时发送"))
        val payload = JSONObject().put("id", id)
        val obj = withTimeoutOrNull(20_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                s.emit(
                    "scheduledMessages:sendNow",
                    payload,
                    createCancellableAck(cont) { ackArgs ->
                        if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                    },
                )
            }
        } ?: return Result.failure(IllegalStateException("立即发送定时消息超时"))
        if (!obj.optBoolean("ok", false)) {
            val err = obj.optString("error", "").ifBlank { "立即发送失败" }
            return Result.failure(IllegalStateException(err))
        }
        return Result.success(Unit)
    }

    private suspend fun emitVoiceAck(event: String, payload: JSONObject? = null, timeoutMs: Long = 12_000L): JSONObject? {
        val s = socket?.takeIf { it.connected() } ?: return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                val ack = createCancellableAck(cont) { ackArgs ->
                    if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                }
                if (payload != null) {
                    s.emit(event, payload, ack)
                } else {
                    s.emit(event, ack)
                }
            }
        }
    }

    fun createVoiceSignalingTransport(): VoiceSignalingTransport = object : VoiceSignalingTransport {
        override suspend fun getStatus(): VoiceSidecarStatus? {
            val obj = emitVoiceAck("voice:getStatus") ?: return null
            if (!obj.optBoolean("ok", false)) return null
            return VoiceCallJsonCodec.parseStatus(obj.optJSONObject("data"))
        }

        override suspend fun getIceServers(): List<VoiceIceServer> {
            val obj = emitVoiceAck("voice:getIceServers") ?: return listOf(
                VoiceIceServer(urls = listOf("stun:stun.miwifi.com:3478", "stun:stun.l.google.com:19302")),
            )
            val parsed = VoiceCallJsonCodec.parseIceServers(obj.optJSONArray("iceServers"))
            return parsed.ifEmpty {
                listOf(VoiceIceServer(urls = listOf("stun:stun.miwifi.com:3478", "stun:stun.l.google.com:19302")))
            }
        }

        override suspend fun getLoginQr(): Pair<Boolean, String?> {
            val res = getLoginQrDetailed(refresh = false)
            return res.loggedIn to res.qrBase64
        }

        override suspend fun getLoginQrDetailed(refresh: Boolean): VoiceLoginQrResult {
            val payload = if (refresh) JSONObject().put("refresh", true) else null
            val obj = emitVoiceAck("voice:getLoginQr", payload)
                ?: return VoiceLoginQrResult(loggedIn = false, error = "请求超时或未连接")
            val loggedIn = obj.optBoolean("loggedIn", false)
            val qr = obj.optString("qrBase64", "").takeIf { it.isNotEmpty() }
            val error = obj.optString("error", "").takeIf { it.isNotEmpty() }
            return VoiceLoginQrResult(loggedIn = loggedIn, qrBase64 = qr, error = error)
        }

        override suspend fun relogin(): VoiceLoginQrResult {
            val obj = emitVoiceAck("voice:relogin", timeoutMs = 16_000L)
                ?: return VoiceLoginQrResult(loggedIn = false, error = "请求超时或未连接")
            val loggedIn = obj.optBoolean("loggedIn", false)
            val qr = obj.optString("qrBase64", "").takeIf { it.isNotEmpty() }
            val error = obj.optString("error", "").takeIf { it.isNotEmpty() }
            val restarting = obj.optBoolean("restarting", false)
            return VoiceLoginQrResult(
                loggedIn = loggedIn,
                qrBase64 = qr,
                error = error,
                restarting = restarting,
            )
        }

        override suspend fun dial(peerUin: Long): Result<String> {
            val payload = JSONObject().put("peerUin", peerUin).put("mode", "audio")
            val obj = emitVoiceAck("voice:dial", payload)
                ?: return Result.failure(IllegalStateException("voice_dial_timeout"))
            if (!obj.optBoolean("ok", false)) {
                return Result.failure(IllegalStateException(obj.optString("error", "dial_failed")))
            }
            return Result.success(obj.optString("callId", ""))
        }

        override suspend fun accept(callId: String): Result<String> {
            val payload = JSONObject().put("callId", callId)
            val obj = emitVoiceAck("voice:accept", payload)
                ?: return Result.failure(IllegalStateException("voice_accept_timeout"))
            if (!obj.optBoolean("ok", false)) {
                return Result.failure(IllegalStateException(obj.optString("error", "accept_failed")))
            }
            return Result.success(obj.optString("callId", callId))
        }

        override suspend fun reject(callId: String): Result<Unit> {
            val payload = JSONObject().put("callId", callId)
            val obj = emitVoiceAck("voice:reject", payload)
                ?: return Result.failure(IllegalStateException("voice_reject_timeout"))
            return if (obj.optBoolean("ok", false)) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException(obj.optString("error", "reject_failed")))
            }
        }

        override suspend fun hangup(callId: String?): Result<Unit> {
            val payload = JSONObject().apply {
                if (!callId.isNullOrEmpty()) put("callId", callId)
            }
            val obj = emitVoiceAck("voice:hangup", payload)
                ?: return Result.failure(IllegalStateException("voice_hangup_timeout"))
            return if (obj.optBoolean("ok", false)) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException(obj.optString("error", "hangup_failed")))
            }
        }

        override suspend fun setMute(muted: Boolean): Result<Boolean> {
            val payload = JSONObject().put("muted", muted)
            val obj = emitVoiceAck("voice:setMute", payload)
                ?: return Result.failure(IllegalStateException("voice_mute_timeout"))
            return if (obj.optBoolean("ok", false)) {
                Result.success(obj.optBoolean("muted", muted))
            } else {
                Result.failure(IllegalStateException(obj.optString("error", "mute_failed")))
            }
        }

        override suspend fun sendSignal(signal: VoiceSignalMessage): Result<Unit> {
            val obj = emitVoiceAck("voice:webrtcSignal", VoiceCallJsonCodec.encodeSignal(signal), timeoutMs = 6_000L)
                ?: return Result.failure(IllegalStateException("voice_signal_timeout"))
            return if (obj.optBoolean("ok", false)) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException(obj.optString("error", "signal_failed")))
            }
        }

        override suspend fun getGroupStatuses(): List<VoiceGroupCallStatus> {
            val obj = emitVoiceAck("voice:getGroupStatuses") ?: return emptyList()
            if (!obj.optBoolean("ok", false)) return emptyList()
            return VoiceCallJsonCodec.parseGroupCallStatuses(obj.optJSONArray("data"))
        }

        override suspend fun joinGroup(groupCode: Long, groupName: String?): Result<String> {
            val payload = JSONObject().put("groupCode", groupCode).put("mode", "audio")
            if (!groupName.isNullOrBlank()) {
                payload.put("groupName", groupName)
            }
            val obj = emitVoiceAck("voice:groupJoin", payload, timeoutMs = 18_000L)
                ?: return Result.failure(IllegalStateException("voice_group_join_timeout"))
            if (!obj.optBoolean("ok", false)) {
                return Result.failure(IllegalStateException(obj.optString("error", "group_join_failed")))
            }
            return Result.success(obj.optString("callId", ""))
        }

        override suspend fun leaveGroup(callId: String?): Result<Unit> {
            val payload = JSONObject().apply {
                if (!callId.isNullOrEmpty()) put("callId", callId)
            }
            val obj = emitVoiceAck("voice:groupLeave", payload)
                ?: return Result.failure(IllegalStateException("voice_group_leave_timeout"))
            return if (obj.optBoolean("ok", false)) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException(obj.optString("error", "group_leave_failed")))
            }
        }
    }

    private suspend fun emitServerUpdateAck(
        event: String,
        payload: JSONObject,
        timeoutMs: Long,
        timeoutMessage: String,
    ): Result<JSONObject> {
        val s = socket?.takeIf { authenticated && isSocketConnected(it) }
            ?: return Result.failure(IllegalStateException("Bifröst 未连接"))
        if (!serverUpdate) {
            return Result.failure(IllegalStateException("当前 Bifröst 服务端暂不支持远程更新"))
        }
        val response = withTimeoutOrNull(timeoutMs.coerceAtLeast(1_000L)) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                val ack = createCancellableAck(cont) { ackArgs ->
                    if (cont.isActive) cont.resume(ackArgs.firstOrNull() as? JSONObject)
                }
                val accepted = emitVolatileIfAuthenticated(
                    event = event,
                    payload,
                    ack,
                    expectedSocket = s,
                    onRejected = {
                        if (cont.isActive) cont.resume(null)
                    },
                )
                if (!accepted && cont.isActive) {
                    cont.resume(null)
                }
            }
        }
        if (response == null) {
            val stillConnected = socket === s && authenticated && isSocketConnected(s)
            val errMsg = if (stillConnected) timeoutMessage else "与 Bifröst 的连接已断开"
            return Result.failure(IllegalStateException(errMsg))
        }
        return Result.success(response)
    }

    suspend fun fetchServerUpdateInfo(): Result<BridgeServerUpdateInfo> {
        val obj = emitServerUpdateAck(
            event = "serverUpdate:getInfo",
            payload = JSONObject(),
            timeoutMs = 15_000L,
            timeoutMessage = "获取 Bifröst 更新信息超时",
        ).getOrElse { return Result.failure(it) }
        return BridgeUpdateCodec.parseInfoEnvelope(obj)
    }

    suspend fun checkServerUpdate(force: Boolean = true): Result<BridgeServerUpdateInfo> {
        val obj = emitServerUpdateAck(
            event = "serverUpdate:check",
            payload = BridgeUpdateCodec.buildCheckPayload(force = force),
            timeoutMs = 25_000L,
            timeoutMessage = "检查 Bifröst 更新超时",
        ).getOrElse { return Result.failure(it) }
        return BridgeUpdateCodec.parseInfoEnvelope(obj, defaultError = "检查 Bifröst 更新失败")
    }

    suspend fun saveServerUpdateConfig(
        autoCheckEnabled: Boolean? = null,
        checkIntervalHours: Int? = null,
        checkIntervalMinutes: Int? = null,
        channel: BridgeUpdateChannel? = null,
    ): Result<BridgeServerUpdateInfo> {
        val obj = emitServerUpdateAck(
            event = "serverUpdate:updateConfig",
            payload = BridgeUpdateCodec.buildUpdateConfigPayload(
                autoCheckEnabled = autoCheckEnabled,
                checkIntervalHours = checkIntervalHours,
                checkIntervalMinutes = checkIntervalMinutes,
                channel = channel,
            ),
            timeoutMs = 15_000L,
            timeoutMessage = "保存 Bifröst 更新设置超时",
        ).getOrElse { return Result.failure(it) }
        return BridgeUpdateCodec.parseInfoEnvelope(obj, defaultError = "保存 Bifröst 更新设置失败")
    }

    suspend fun applyServerUpdate(
        targetCommitSha: String? = null,
        targetVersion: String? = null,
    ): Result<BridgeServerUpdateApplyResult> {
        val obj = emitServerUpdateAck(
            event = "serverUpdate:apply",
            payload = BridgeUpdateCodec.buildApplyPayload(
                targetCommitSha = targetCommitSha,
                targetVersion = targetVersion,
            ),
            timeoutMs = 30_000L,
            timeoutMessage = "启动 Bifröst 更新超时",
        ).getOrElse { return Result.failure(it) }
        return BridgeUpdateCodec.parseApplyEnvelope(obj)
    }

    suspend fun fetchServerUpdateLog(
        updateId: String? = null,
        maxLines: Int = 200,
    ): Result<BridgeServerUpdateLog> {
        val obj = emitServerUpdateAck(
            event = "serverUpdate:getLog",
            payload = BridgeUpdateCodec.buildGetLogPayload(
                updateId = updateId,
                maxLines = maxLines,
            ),
            timeoutMs = 15_000L,
            timeoutMessage = "获取 Bifröst 更新日志超时",
        ).getOrElse { return Result.failure(it) }
        return BridgeUpdateCodec.parseLogEnvelope(obj)
    }

    private fun JSONObject.optCleanHeaderString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        val raw = opt(key) ?: return ""
        if (raw == JSONObject.NULL) return ""
        val str = raw.toString().trim()
        return if (str.equals("null", ignoreCase = true)) "" else str
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val OCTET_STREAM_MEDIA_TYPE = "application/octet-stream".toMediaType()
        private const val STICKER_SYNC_MAX_FILE_BYTES = 15L * 1024L * 1024L
        private const val BASE64_CHUNK_RAW_BYTES = 49_152 // 48 KiB (exact multiple of 3 -> 64 KiB Base64 output)
        private val BASE64_ALPHABET: ByteArray =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toByteArray(StandardCharsets.US_ASCII)

        internal fun newStreamingMediaSentinel(): String =
            "__HIKARIA_STREAM_MEDIA_${java.util.UUID.randomUUID()}__"

        internal fun createStreamingMediaJsonBody(
            payloadTemplate: JSONObject,
            sentinel: String,
            mediaBytes: ByteArray,
            mimeType: String,
        ): RequestBody {
            val templateJson = payloadTemplate.toString()
            val quotedSentinel = "\"$sentinel\""
            val anchoredPattern = "\"b64\":$quotedSentinel"
            val anchoredIdx = templateJson.indexOf(anchoredPattern)
            require(anchoredIdx >= 0) { "Streaming media sentinel missing from payload template" }
            val sentinelStart = anchoredIdx + "\"b64\":".length
            val prefixBytes = templateJson.substring(0, sentinelStart).toByteArray(StandardCharsets.UTF_8)
            val suffixBytes = templateJson.substring(sentinelStart + quotedSentinel.length).toByteArray(StandardCharsets.UTF_8)
            val quotedPrefix = JSONObject.quote("data:$mimeType;base64,")
            // Strip trailing closing quote from JSONObject.quote(...) so we stream Base64 directly before closing '"'.
            val dataUriOpenBytes = quotedPrefix.substring(0, quotedPrefix.length - 1).toByteArray(StandardCharsets.UTF_8)
            val encodedB64Len = if (mediaBytes.isEmpty()) 0L else ((mediaBytes.size.toLong() + 2L) / 3L) * 4L
            val totalLength = prefixBytes.size.toLong() +
                dataUriOpenBytes.size.toLong() +
                encodedB64Len +
                1L +
                suffixBytes.size.toLong()

            return object : RequestBody() {
                override fun contentType(): MediaType = JSON_MEDIA_TYPE
                override fun contentLength(): Long = totalLength
                override fun isOneShot(): Boolean = false
                override fun writeTo(sink: BufferedSink) {
                    sink.write(prefixBytes)
                    sink.write(dataUriOpenBytes)
                    writeBase64Streaming(mediaBytes, sink)
                    sink.writeByte('"'.code)
                    sink.write(suffixBytes)
                }
            }
        }

        private fun writeBase64Streaming(src: ByteArray, sink: BufferedSink) {
            val len = src.size
            if (len == 0) return
            val table = BASE64_ALPHABET
            val outBuf = ByteArray(minOf(((len + 2) / 3) * 4, (BASE64_CHUNK_RAW_BYTES / 3) * 4))
            var offset = 0
            while (offset < len) {
                val chunkLen = minOf(BASE64_CHUNK_RAW_BYTES, len - offset)
                val fullTriplesEnd = offset + (chunkLen / 3) * 3
                var outPos = 0
                var i = offset
                while (i < fullTriplesEnd) {
                    val b0 = src[i].toInt() and 0xFF
                    val b1 = src[i + 1].toInt() and 0xFF
                    val b2 = src[i + 2].toInt() and 0xFF
                    val bits = (b0 shl 16) or (b1 shl 8) or b2
                    outBuf[outPos++] = table[(bits ushr 18) and 0x3F]
                    outBuf[outPos++] = table[(bits ushr 12) and 0x3F]
                    outBuf[outPos++] = table[(bits ushr 6) and 0x3F]
                    outBuf[outPos++] = table[bits and 0x3F]
                    i += 3
                }
                val rem = (offset + chunkLen) - fullTriplesEnd
                if (rem == 1) {
                    val b0 = src[fullTriplesEnd].toInt() and 0xFF
                    outBuf[outPos++] = table[b0 ushr 2]
                    outBuf[outPos++] = table[(b0 shl 4) and 0x3F]
                    outBuf[outPos++] = '='.code.toByte()
                    outBuf[outPos++] = '='.code.toByte()
                } else if (rem == 2) {
                    val b0 = src[fullTriplesEnd].toInt() and 0xFF
                    val b1 = src[fullTriplesEnd + 1].toInt() and 0xFF
                    outBuf[outPos++] = table[b0 ushr 2]
                    outBuf[outPos++] = table[((b0 shl 4) or (b1 ushr 4)) and 0x3F]
                    outBuf[outPos++] = table[(b1 shl 2) and 0x3F]
                    outBuf[outPos++] = '='.code.toByte()
                }
                sink.write(outBuf, 0, outPos)
                offset += chunkLen
            }
        }

        internal const val MAX_HTTP_JSON_RESPONSE_BYTES = 512L * 1024L

        /**
         * Wraps a Socket.IO [Ack] callback so cancelling or timing out [cont] immediately clears
         * the strong reference to [onAck] (and its captured continuation / coroutine frame / upload
         * buffers) even while Socket.IO keeps the [Ack] entry in `Socket.acks`.
         */
        internal fun createCancellableAck(
            cont: CancellableContinuation<*>,
            onAck: (Array<Any?>) -> Unit,
        ): Ack {
            val handlerRef = AtomicReference<((Array<Any?>) -> Unit)?>(onAck)
            cont.invokeOnCancellation { handlerRef.set(null) }
            return Ack { ackArgs ->
                val handler = handlerRef.getAndSet(null) ?: return@Ack
                handler(ackArgs)
            }
        }

        internal fun parseSendMessageConfirmed(obj: JSONObject?): ParsedSendMessageConfirmed? {
            if (obj == null) return null
            val clientMsgId = obj.optCleanIdString("clientMsgId")
                .ifEmpty { obj.optCleanIdString("client_msg_id") }
            if (clientMsgId.isEmpty()) return null
            val rawRoomId = obj.opt("roomId")
            val roomId = when (rawRoomId) {
                is Number -> rawRoomId.toLong()
                is String -> rawRoomId.trim().toLongOrNull() ?: 0L
                else -> 0L
            }
            if (roomId == 0L) return null
            val messageId = obj.optCleanIdString("messageId")
            if (messageId.isEmpty()) return null
            return ParsedSendMessageConfirmed(
                clientMsgId = clientMsgId,
                roomId = roomId,
                messageId = messageId,
            )
        }

        private fun JSONObject.optCleanIdString(key: String): String {
            if (!has(key) || isNull(key)) return ""
            val raw = opt(key) ?: return ""
            if (raw == JSONObject.NULL) return ""
            val str = raw.toString().trim()
            return if (str.isEmpty() || str.equals("null", ignoreCase = true)) "" else str
        }

        fun parseBridgeSendAck(obj: JSONObject?): BridgeSendAck? {
            if (obj == null) return null
            val rawStatus = obj.optString("status", "").trim().lowercase()
            val status = when (rawStatus) {
                "accepted" -> BridgeSendAckStatus.ACCEPTED
                "in_flight" -> BridgeSendAckStatus.IN_FLIGHT
                "already_sent" -> BridgeSendAckStatus.ALREADY_SENT
                "failed" -> BridgeSendAckStatus.FAILED
                else -> BridgeSendAckStatus.UNKNOWN
            }
            return BridgeSendAck(
                ok = obj.optBoolean("ok", status != BridgeSendAckStatus.FAILED),
                status = status,
                clientMsgId = obj.optString("clientMsgId", "").takeIf { it.isNotBlank() && it != "null" },
                messageId = obj.optString("messageId", "").takeIf { it.isNotBlank() && it != "null" },
                startedAt = obj.optLong("startedAt", 0L),
                error = obj.optString("error", "").takeIf { it.isNotBlank() && it != "null" },
            )
        }

        fun parseBridgeSendStatusResult(
            obj: JSONObject?,
            fallbackClientMsgId: String? = null,
        ): BridgeSendStatusResult {
            if (obj == null) {
                return BridgeSendStatusResult(status = BridgeSendStatus.UNKNOWN, clientMsgId = fallbackClientMsgId)
            }
            val rawStatus = obj.optString("status", "").trim().lowercase()
            val status = when (rawStatus) {
                "in_flight" -> BridgeSendStatus.IN_FLIGHT
                "sent" -> BridgeSendStatus.SENT
                "failed" -> BridgeSendStatus.FAILED
                else -> BridgeSendStatus.UNKNOWN
            }
            return BridgeSendStatusResult(
                status = status,
                clientMsgId = obj.optString("clientMsgId", "").takeIf { it.isNotBlank() && it != "null" }
                    ?: fallbackClientMsgId,
                roomId = obj.optLong("roomId", 0L),
                messageId = obj.optString("messageId", "").takeIf { it.isNotBlank() && it != "null" },
                startedAt = obj.optLong("startedAt", 0L),
                completedAt = obj.optLong("completedAt", 0L),
                error = obj.optString("error", "").takeIf { it.isNotBlank() && it != "null" },
            )
        }

        fun resolveSocketEndpoint(normalizedBaseUrl: String): BridgeSocketEndpoint? {
            val url = normalizedBaseUrl.toHttpUrlOrNull() ?: return null
            val host = url.host
            if (host.isBlank()) return null
            val formattedHost = if (host.contains(':') && !host.startsWith('[')) "[$host]" else host
            val portPart = if (url.port != HttpUrl.defaultPort(url.scheme)) ":${url.port}" else ""
            val origin = "${url.scheme}://$formattedHost$portPart"
            val basePath = url.encodedPath.trimEnd('/').let { if (it == "/") "" else it }
            val socketPath = if (basePath.isEmpty()) "/socket.io/" else "$basePath/socket.io/"
            return BridgeSocketEndpoint(origin = origin, socketPath = socketPath)
        }

        fun formatConnectError(rawArg: Any?): String {
            if (rawArg == null) return "无法连接到 Bifröst"
            val throwable = rawArg as? Throwable
            if (throwable == null) {
                return rawArg.toString().ifBlank { "无法连接到 Bifröst" }
            }
            var cursor: Throwable? = throwable
            var engineError: EngineIOException? = null
            var rootCause: Throwable = throwable
            var depth = 0
            while (cursor != null && depth < 8) {
                if (engineError == null && cursor is EngineIOException) {
                    engineError = cursor
                }
                rootCause = cursor
                when (cursor) {
                    is java.net.UnknownHostException ->
                        return "域名解析失败：${cursor.message ?: "请检查服务器地址"}"
                    is javax.net.ssl.SSLHandshakeException ->
                        return "TLS 证书或握手失败：${cursor.message ?: "请检查 HTTPS 证书"}"
                    is javax.net.ssl.SSLException ->
                        return "TLS 连接失败：${cursor.message ?: "请检查 HTTPS 配置"}"
                    is java.net.ConnectException ->
                        return "连接被拒绝：${cursor.message ?: "请确认 Bifröst 服务已启动且端口正确"}"
                    is java.net.SocketTimeoutException ->
                        return "连接超时：请检查网络、防火墙或反向代理"
                }
                cursor = cursor.cause
                depth++
            }
            val detail = rootCause.message?.takeIf { it.isNotBlank() }
                ?: engineError?.message?.takeIf { it.isNotBlank() }
                ?: rawArg.toString().takeIf { it.isNotBlank() }
                ?: "无法连接到 Bifröst"
            val codePart = engineError?.code?.let { " [code=$it]" }.orEmpty()
            return if (detail.contains("[code=")) detail else "$detail$codePart"
        }
    }
}
