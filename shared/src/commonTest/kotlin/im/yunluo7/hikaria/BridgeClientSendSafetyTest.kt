// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.BridgeCallbacks
import im.yunluo7.hikaria.protocol.BridgeClient
import im.yunluo7.hikaria.protocol.BridgeSendAckStatus
import im.yunluo7.hikaria.protocol.BridgeSendStatus
import io.socket.client.Ack
import io.socket.client.IO
import okhttp3.Request
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class BridgeClientSendSafetyTest {

    private open class BaseNoopBridgeCallbacks : BridgeCallbacks {
        override fun onConnecting() = Unit
        override fun onAuthenticating(protocolVersion: String) = Unit
        override fun onNeedSetup(savedForm: BridgeLoginForm) = Unit
        override fun onQrCodeReceived(dataUri: String) = Unit
        override fun onSliderCaptcha(url: String) = Unit
        override fun onDeviceVerify(url: String, deviceJson: String) = Unit
        override fun onSmsVerifyRequired(phone: String, url: String) = Unit
        override fun onLoginError(message: String) = Unit
        override fun onOnlineData(
            account: OnlineAccountInfo,
            bridgeVersion: String,
            protocolVersion: String,
            searchCursor: Boolean,
            historyCursor: Boolean,
        ) = Unit
        override fun onSetAllRooms(rooms: List<Room>) = Unit
        override fun onUpdateRoom(room: Room, markRead: Boolean) = Unit
        override fun onSetAllChatGroups(groups: List<ChatGroup>) = Unit
        override fun onAddMessage(roomId: Long, message: Message) = Unit
        override fun onSetMessages(roomId: Long, messages: List<Message>) = Unit
        override fun onDeleteMessage(messageId: String) = Unit
        override fun onRenewMessage(roomId: Long, messageId: String, partialObj: JSONObject) = Unit
        override fun onRenewMessageUrl(messageId: String, url: String) = Unit
        override fun onSyncRead(roomId: Long) = Unit
        override fun onOnlineStateChanged(online: Boolean, offlineReason: String?) = Unit
        override fun onServerNotice(text: String, isError: Boolean) = Unit
        override fun onAuthFailed(reason: String) = Unit
        override fun onConnectionError(reason: String) = Unit
        override fun onDisconnected() = Unit
    }

    private fun noopCallbacks(): BridgeCallbacks = BaseNoopBridgeCallbacks()

    @Test
    fun uploadHttpClientsDisableRetryOnConnectionFailure() {
        val client = BridgeClient(noopCallbacks())
        assertFalse(
            "Non-idempotent media upload POST clients must disable retryOnConnectionFailure",
            client.uploadRetryOnConnectionFailureForTest(),
        )
        assertFalse(
            "Non-idempotent media upload POST clients must not share baseHttpClient's keep-alive pool",
            client.uploadClientsShareBaseConnectionPoolForTest(),
        )
        assertTrue(
            "Idempotent sticker sync clients must retain retryOnConnectionFailure",
            client.stickerSyncRetryOnConnectionFailureForTest(),
        )
        val req = client.buildMediaUploadPostRequest(
            url = "http://127.0.0.1:6789/api/test-token/sendMessage",
            jsonBody = """{"roomId":1}""",
        )
        assertEquals("close", req.header("Connection"))
    }

    @Test
    fun mediaUploadPostNeverReusesClosedKeepAliveSocketFromBasePoolOrPriorUpload() {
        val client = BridgeClient(noopCallbacks())
        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val acceptedConnections = AtomicInteger(0)
        val observedConnectionHeaders = CopyOnWriteArrayList<String>()
        val firstSocketClosed = CountDownLatch(1)

        val serverThread = thread(isDaemon = true, name = "test-keepalive-close-server") {
            repeat(3) { index ->
                val socket = runCatching { server.accept() }.getOrNull() ?: return@thread
                acceptedConnections.incrementAndGet()
                socket.soTimeout = 3_000
                try {
                    val input = BufferedInputStream(socket.getInputStream())
                    val headerBytes = ByteArray(8192)
                    var len = 0
                    while (len < headerBytes.size) {
                        val b = input.read()
                        if (b < 0) break
                        headerBytes[len++] = b.toByte()
                        if (len >= 4 &&
                            headerBytes[len - 4] == '\r'.code.toByte() &&
                            headerBytes[len - 3] == '\n'.code.toByte() &&
                            headerBytes[len - 2] == '\r'.code.toByte() &&
                            headerBytes[len - 1] == '\n'.code.toByte()
                        ) {
                            break
                        }
                    }
                    val headerText = String(headerBytes, 0, len, StandardCharsets.US_ASCII)
                    val contentLength = headerText
                        .lineSequence()
                        .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                        ?.substringAfter(':')
                        ?.trim()
                        ?.toIntOrNull()
                        ?: 0
                    var remaining = contentLength
                    val drainBuf = ByteArray(1024)
                    while (remaining > 0) {
                        val read = input.read(drainBuf, 0, minOf(drainBuf.size, remaining))
                        if (read <= 0) break
                        remaining -= read
                    }
                    val connHeader = headerText
                        .lineSequence()
                        .firstOrNull { it.startsWith("Connection:", ignoreCase = true) }
                        ?.substringAfter(':')
                        ?.trim()
                        .orEmpty()
                    if (index > 0) {
                        observedConnectionHeaders.add(connHeader.lowercase())
                    }
                    val response = if (index == 0) {
                        // Simulate Socket.IO polling keeping the socket alive in baseHttpClient's pool,
                        // followed by Node.js closing it after keepAliveTimeout (< OkHttp's 10s check threshold).
                        "HTTP/1.1 200 OK\r\nConnection: keep-alive\r\nContent-Length: 2\r\n\r\nok"
                    } else {
                        val body = """{"ok":true,"status":"accepted"}"""
                        "HTTP/1.1 202 Accepted\r\nConnection: close\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\n\r\n$body"
                    }
                    socket.getOutputStream().write(response.toByteArray(StandardCharsets.US_ASCII))
                    socket.getOutputStream().flush()
                    if (index == 0) {
                        // Wait briefly so OkHttp returns the socket to baseHttpClient's ConnectionPool,
                        // then close from server side (simulating Node.js 5s keepAliveTimeout).
                        Thread.sleep(50L)
                    }
                } finally {
                    runCatching { socket.close() }
                    if (index == 0) firstSocketClosed.countDown()
                }
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.localPort}"

            // 1. Seed baseHttpClient's pool with a keep-alive connection (like Socket.IO polling).
            val pollReq = Request.Builder().url("$baseUrl/socket.io/?EIO=4&transport=polling").get().build()
            client.baseHttpClientForTest().newCall(pollReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("ok", resp.body?.string())
            }
            assertTrue("Server should have closed the idle keep-alive socket", firstSocketClosed.await(2, TimeUnit.SECONDS))
            // Give OS loopback stack a moment to deliver FIN while still well inside OkHttp's 10s blind spot.
            Thread.sleep(50L)

            // 2. Send two consecutive media upload POSTs; neither may reuse the closed pooled socket.
            val uploadClient = client.uploadHttpClientForTest(local = true)
            repeat(2) { attempt ->
                val postReq = client.buildMediaUploadPostRequest(
                    url = "$baseUrl/api/tok-$attempt/sendMessage",
                    jsonBody = """{"roomId":-100,"clientMsgId":"pending-$attempt"}""",
                )
                uploadClient.newCall(postReq).execute().use { resp ->
                    assertEquals(202, resp.code)
                    assertTrue(resp.body?.string().orEmpty().contains("accepted"))
                }
            }

            serverThread.join(3_000L)
            assertEquals("Polling + 2 uploads must each use a distinct TCP connection", 3, acceptedConnections.get())
            assertEquals(listOf("close", "close"), observedConnectionHeaders.toList())
            assertEquals(
                "Upload pool must retain zero idle connections",
                0,
                uploadClient.connectionPool.idleConnectionCount(),
            )
        } finally {
            runCatching { server.close() }
            serverThread.join(1_000L)
        }
    }

    @Test
    fun sendTextAndMediaEventsRejectWhenConnectedButNotAuthenticated() {
        val client = BridgeClient(noopCallbacks())
        val socket = IO.socket("http://127.0.0.1:1")
        val emitted = AtomicInteger(0)
        client.socketConnectedOverrideForTest = { true }
        client.volatileEmitExecutorForTest = { it.run() }
        client.volatileEmitHookForTest = { _, _, _ -> emitted.incrementAndGet() }

        // Raw socket connected before authSucceed -> isConnected=true, isAuthenticated=false
        client.setSocketAuthStateForTest(socket, isAuthed = false)
        assertTrue(client.isConnected)
        assertFalse(client.isAuthenticated)

        assertFalse(client.sendTextMessage(roomId = -100L, content = "hi", replyTo = null))
        assertFalse(client.sendStickerMessage(roomId = -100L, stickerUrl = "https://example.com/s.png", replyTo = null))
        assertFalse(client.sendForwardCopy(targetRoomId = -100L, content = "fwd"))
        assertFalse(
            client.emitUploadedFileMessage(
                targetRoomId = -100L,
                fileHash = "a".repeat(64),
                fileName = "doc.pdf",
                fileSize = 1024L,
            ),
        )
        assertEquals(0, emitted.get())

        // After authSucceed -> emits cleanly
        client.setSocketAuthStateForTest(socket, isAuthed = true)
        assertTrue(client.isAuthenticated)
        assertTrue(client.sendTextMessage(roomId = -100L, content = "hi", replyTo = null))
        assertEquals(1, emitted.get())
    }

    @Test
    fun toctouDisconnectBeforeEventThreadDropsEmitAndInvokesOnRejectedWithoutQueuingSendBuffer() {
        val client = BridgeClient(noopCallbacks())
        val socket = IO.socket("http://127.0.0.1:1")
        var fakeConnected = true
        val queuedTasks = mutableListOf<Runnable>()
        val emitted = AtomicInteger(0)
        val rejected = AtomicInteger(0)

        client.socketConnectedOverrideForTest = { fakeConnected }
        client.volatileEmitExecutorForTest = { queuedTasks.add(it) }
        client.volatileEmitHookForTest = { _, _, _ -> emitted.incrementAndGet() }
        client.setSocketAuthStateForTest(socket, isAuthed = true)

        // Caller thread sees authenticated + connected -> schedules volatile emit on EventThread
        assertTrue(
            client.sendTextMessage(
                roomId = -100L,
                content = "race-msg",
                replyTo = null,
                onRejected = { rejected.incrementAndGet() },
            ),
        )
        assertEquals(1, queuedTasks.size)

        // Disconnect happens BEFORE EventThread executes the runnable
        fakeConnected = false
        queuedTasks.removeAt(0).run()

        assertEquals("Packet must NOT be emitted after TOCTOU disconnect", 0, emitted.get())
        assertEquals("onRejected must fire so caller can clear deliveryAmbiguous & fail immediately", 1, rejected.get())
    }

    @Test
    fun epochBumpBeforeEventThreadRejectsQueuedEmitAcrossFastReconnect() {
        val client = BridgeClient(noopCallbacks())
        val socket = IO.socket("http://127.0.0.1:1")
        val queuedTasks = mutableListOf<Runnable>()
        val emitted = AtomicInteger(0)
        val rejected = AtomicInteger(0)

        client.socketConnectedOverrideForTest = { true }
        client.volatileEmitExecutorForTest = { queuedTasks.add(it) }
        client.volatileEmitHookForTest = { _, _, _ -> emitted.incrementAndGet() }
        client.setSocketAuthStateForTest(socket, isAuthed = true)
        val initialEpoch = client.currentConnectionEpoch

        assertTrue(
            client.sendTextMessage(
                roomId = -100L,
                content = "stale-epoch-msg",
                replyTo = null,
                onRejected = { rejected.incrementAndGet() },
            ),
        )
        assertEquals(1, queuedTasks.size)

        // Simulate fast disconnect + auto-reconnect + authSucceed on the same Socket instance
        client.setSocketAuthStateForTest(socket, isAuthed = false)
        client.setSocketAuthStateForTest(socket, isAuthed = true)
        assertTrue(client.currentConnectionEpoch > initialEpoch)

        queuedTasks.removeAt(0).run()

        assertEquals("Queued emit from prior connectionEpoch must NOT fire on new epoch", 0, emitted.get())
        assertEquals("onRejected must fire when connectionEpoch changed before EventThread ran", 1, rejected.get())
    }

    @Test
    fun disconnectClearsAuthenticationState() {
        val client = BridgeClient(noopCallbacks())
        val socket = IO.socket("http://127.0.0.1:1")
        client.socketConnectedOverrideForTest = { true }
        client.setSocketAuthStateForTest(socket, isAuthed = true)
        assertTrue(client.isAuthenticated)

        client.disconnect()
        assertFalse(client.isConnected)
        assertFalse(client.isAuthenticated)
        assertFalse(client.sendTextMessage(roomId = -100L, content = "after-disconnect", replyTo = null))
    }

    @Test
    fun sendTextAttachesClientMsgIdAndOnlyAttachesAckWhenDedupSupported() {
        val client = BridgeClient(noopCallbacks())
        val socket = IO.socket("http://127.0.0.1:1")
        val capturedArgs = mutableListOf<Array<out Any?>>()
        var ackReceivedStatus: BridgeSendAckStatus? = null

        client.socketConnectedOverrideForTest = { true }
        client.volatileEmitExecutorForTest = { it.run() }
        client.volatileEmitHookForTest = { _, _, args -> capturedArgs.add(args) }
        client.setSocketAuthStateForTest(socket, isAuthed = true)

        // Legacy Bridge (sendMessageDedup = false): carries clientMsgId in payload, omits Ack arg
        client.setSendMessageDedupForTest(false)
        assertTrue(
            client.sendTextMessage(
                roomId = -734220204L,
                content = "hello",
                replyTo = null,
                clientMsgId = "pending-101",
                onAck = { ackReceivedStatus = it.status },
            ),
        )
        assertEquals(1, capturedArgs.size)
        assertEquals(1, capturedArgs[0].size)
        assertEquals("pending-101", (capturedArgs[0][0] as JSONObject).optString("clientMsgId"))

        // Upgraded Bridge (sendMessageDedup = true): attaches Ack arg and parses in_flight response
        client.setSendMessageDedupForTest(true)
        assertTrue(
            client.sendTextMessage(
                roomId = -734220204L,
                content = "hello",
                replyTo = null,
                clientMsgId = "pending-101",
                onAck = { ackReceivedStatus = it.status },
            ),
        )
        assertEquals(2, capturedArgs.size)
        assertEquals(2, capturedArgs[1].size)
        val ack = capturedArgs[1][1] as? Ack
        assertNotNull(ack)
        ack!!.call(JSONObject().put("ok", true).put("status", "in_flight").put("clientMsgId", "pending-101"))
        assertEquals(BridgeSendAckStatus.IN_FLIGHT, ackReceivedStatus)
    }

    @Test
    fun parseBridgeSendAckAndStatusResultHandleAllStates() {
        val ackInFlight = BridgeClient.parseBridgeSendAck(
            JSONObject().put("ok", true).put("status", "in_flight").put("clientMsgId", "pending-1").put("startedAt", 1234L),
        )
        assertNotNull(ackInFlight)
        assertEquals(BridgeSendAckStatus.IN_FLIGHT, ackInFlight!!.status)
        assertEquals("pending-1", ackInFlight.clientMsgId)
        assertEquals(1234L, ackInFlight.startedAt)

        val ackAlreadySent = BridgeClient.parseBridgeSendAck(
            JSONObject().put("ok", true).put("status", "already_sent").put("messageId", "srv-9"),
        )
        assertEquals(BridgeSendAckStatus.ALREADY_SENT, ackAlreadySent?.status)
        assertEquals("srv-9", ackAlreadySent?.messageId)

        val statusInFlight = BridgeClient.parseBridgeSendStatusResult(
            JSONObject().put("status", "in_flight").put("roomId", -734220204L).put("startedAt", 5000L),
            fallbackClientMsgId = "pending-2",
        )
        assertEquals(BridgeSendStatus.IN_FLIGHT, statusInFlight.status)
        assertEquals("pending-2", statusInFlight.clientMsgId)
        assertEquals(-734220204L, statusInFlight.roomId)

        val statusSent = BridgeClient.parseBridgeSendStatusResult(
            JSONObject().put("status", "sent").put("messageId", "srv-10"),
        )
        assertEquals(BridgeSendStatus.SENT, statusSent.status)
        assertEquals("srv-10", statusSent.messageId)

        val statusFailed = BridgeClient.parseBridgeSendStatusResult(
            JSONObject().put("status", "failed").put("error", "qsign timeout"),
        )
        assertEquals(BridgeSendStatus.FAILED, statusFailed.status)
        assertEquals("qsign timeout", statusFailed.error)
    }

    @Test
    fun parseAndDispatchSendMessageConfirmedHandlesStringNumericAndInvalidPayloads() {
        val parsedStandard = BridgeClient.parseSendMessageConfirmed(
            JSONObject()
                .put("clientMsgId", "  pending-sess-101  ")
                .put("roomId", -734220204L)
                .put("messageId", "  b64-srv-msg-1  "),
        )
        assertNotNull(parsedStandard)
        assertEquals("pending-sess-101", parsedStandard!!.clientMsgId)
        assertEquals(-734220204L, parsedStandard.roomId)
        assertEquals("b64-srv-msg-1", parsedStandard.messageId)

        val parsedNumericAndStringRoom = BridgeClient.parseSendMessageConfirmed(
            JSONObject()
                .put("clientMsgId", "pending-sess-102")
                .put("roomId", "296112343")
                .put("messageId", 987654321L),
        )
        assertNotNull(parsedNumericAndStringRoom)
        assertEquals("pending-sess-102", parsedNumericAndStringRoom!!.clientMsgId)
        assertEquals(296112343L, parsedNumericAndStringRoom.roomId)
        assertEquals("987654321", parsedNumericAndStringRoom.messageId)

        assertNull(BridgeClient.parseSendMessageConfirmed(null))
        assertNull(
            BridgeClient.parseSendMessageConfirmed(
                JSONObject().put("clientMsgId", "  ").put("roomId", -100L).put("messageId", "m1"),
            ),
        )
        assertNull(
            BridgeClient.parseSendMessageConfirmed(
                JSONObject().put("clientMsgId", "p1").put("roomId", 0L).put("messageId", "m1"),
            ),
        )
        assertNull(
            BridgeClient.parseSendMessageConfirmed(
                JSONObject().put("clientMsgId", "p1").put("roomId", -100L).put("messageId", JSONObject.NULL),
            ),
        )
        assertNull(
            BridgeClient.parseSendMessageConfirmed(
                JSONObject().put("clientMsgId", "p1").put("roomId", -100L).put("messageId", "null"),
            ),
        )

        val received = CopyOnWriteArrayList<Triple<String, Long, String>>()
        val latch = CountDownLatch(2)
        val callbacks = object : BaseNoopBridgeCallbacks() {
            override fun onSendMessageConfirmed(clientMsgId: String, roomId: Long, messageId: String) {
                received.add(Triple(clientMsgId, roomId, messageId))
                latch.countDown()
            }
        }
        val client = BridgeClient(callbacks)
        val socket = IO.socket("http://127.0.0.1:1")
        try {
            client.registerSocketListenersForTest(socket)
            val listeners = socket.listeners("sendMessageConfirmed")
            assertEquals(1, listeners.size)
            val listener = listeners.single()

            // Invalid payload must be ignored
            listener.call(JSONObject().put("clientMsgId", "p-invalid").put("roomId", 0L).put("messageId", "srv-0"))
            // Valid string and numeric payloads must both fire onSendMessageConfirmed in order
            listener.call(
                JSONObject()
                    .put("clientMsgId", "pending-sess-201")
                    .put("roomId", -734220204L)
                    .put("messageId", "srv-201"),
            )
            listener.call(
                JSONObject()
                    .put("clientMsgId", "pending-sess-202")
                    .put("roomId", "123456")
                    .put("messageId", 424242),
            )
            assertTrue("Expected sendMessageConfirmed callbacks to arrive", latch.await(3, TimeUnit.SECONDS))
            assertEquals(
                listOf(
                    Triple("pending-sess-201", -734220204L, "srv-201"),
                    Triple("pending-sess-202", 123456L, "424242"),
                ),
                received.toList(),
            )
        } finally {
            client.disconnect()
        }
    }
}
