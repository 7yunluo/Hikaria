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
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class BridgeClientSendSafetyTest {

    private fun noopCallbacks(): BridgeCallbacks = object : BridgeCallbacks {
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

    @Test
    fun uploadHttpClientsDisableRetryOnConnectionFailure() {
        val client = BridgeClient(noopCallbacks())
        assertFalse(
            "Non-idempotent media upload POST clients must disable retryOnConnectionFailure",
            client.uploadRetryOnConnectionFailureForTest(),
        )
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
}
