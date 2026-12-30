// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.BridgeSendStatus
import im.yunluo7.hikaria.protocol.BridgeSendStatusResult
import im.yunluo7.hikaria.ui.media.PreparedOutgoingVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class OutgoingRetryDedupTest {

    private val roomId = -98241021L
    private val selfUin = 296112343L

    private fun createStore(nowMs: () -> Long = { 1_795_748_500_000L }): AppStore {
        val store = AppStore()
        val room = Room(
            roomId = roomId,
            roomName = "测试群聊",
            utime = 1_795_748_200_000L,
            lastMessage = LastMessage("历史消息", "10:50", "对方", 10001L),
        )
        val selfAccount = OnlineAccountInfo(uin = selfUin, nick = "测试用户")
        store.seedStateForTest(
            rooms = listOf(room),
            messagesByRoom = mapOf(
                roomId to listOf(
                    Message(
                        id = "srv-baseline-1",
                        roomId = roomId,
                        senderId = selfUin,
                        username = "我",
                        content = "你好",
                        timestamp = "10:50",
                        time = 1_795_748_200_000L,
                        isSelf = true,
                    ),
                ),
            ),
            lastKnownAccount = selfAccount,
        )
        store.setSessionStateForTest(
            BridgeSessionState.Connected(
                account = selfAccount,
                bridgeVersion = "1.0.0",
                protocolVersion = "2.26.10",
                searchCursor = true,
                historyCursor = true,
            ),
        )
        store.bridgeConnectedOverrideForTest = true
        store.outgoingClockMsForTest = nowMs
        store.retryStallGraceMsOverrideForTest = 0L
        return store
    }

    private fun waitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(10L)
        }
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", predicate())
    }

    @Test
    fun timedOutMessageSettledByLateAddMessageEchoPreventsDuplicateOnRetry() {
        var now = 1_795_748_500_000L
        val store = createStore { now }
        try {
            val sendCount = AtomicInteger(0)
            store.pendingTimeoutMsOverrideForTest = 30L
            store.textMessageSenderForTest = { _, _, _, _, _ ->
                sendCount.incrementAndGet()
                true
            }

            val pendingId = store.sendMessageReturningPendingId(roomId, "你好")
            assertNotNull(pendingId)
            assertEquals(1, sendCount.get())

            waitUntil {
                store.messagesFor(roomId).any { it.id == pendingId && it.sendStatus == SendStatus.FAILED }
            }

            now += 1_000L
            val lateEcho = Message(
                id = "srv-late-echo-1",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "你好",
                timestamp = "10:55",
                time = now,
                isSelf = true,
            )
            val reconciled = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), lateEcho)
            store.seedStateForTest(
                rooms = store.rooms,
                messagesByRoom = mapOf(roomId to reconciled),
            )

            assertFalse(
                "Late echo must settle ambiguous FAILED pending message",
                store.messagesFor(roomId).any { it.id == pendingId },
            )
            assertTrue(store.messagesFor(roomId).any { it.id == "srv-late-echo-1" })

            store.retryPendingMessage(roomId, pendingId!!)
            assertEquals(1, sendCount.get())
        } finally {
            store.close()
        }
    }

    @Test
    fun retryOfAmbiguousFailedMessageChecksServerFirstAndSkipsSendWhenAlreadyDelivered() {
        val now = 1_795_748_500_000L
        val store = createStore { now }
        try {
            val sendCount = AtomicInteger(0)
            val fetchCount = AtomicInteger(0)
            store.pendingTimeoutMsOverrideForTest = 30L
            store.textMessageSenderForTest = { _, _, _, _, _ ->
                sendCount.incrementAndGet()
                true
            }

            val pendingId = store.sendMessageReturningPendingId(roomId, "网络波动消息")!!
            assertEquals(1, sendCount.get())
            waitUntil {
                store.messagesFor(roomId).any { it.id == pendingId && it.sendStatus == SendStatus.FAILED }
            }

            val deliveredEcho = Message(
                id = "srv-already-delivered-1",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "网络波动消息",
                timestamp = "10:55",
                time = now + 500L,
                isSelf = true,
            )
            store.fetchMessagesForRetryOverrideForTest = {
                fetchCount.incrementAndGet()
                Result.success(listOf(deliveredEcho))
            }

            store.retryPendingMessage(roomId, pendingId)

            waitUntil {
                store.messagesFor(roomId).any { it.id == "srv-already-delivered-1" } &&
                    store.messagesFor(roomId).none { it.id == pendingId }
            }
            assertEquals(1, fetchCount.get())
            assertEquals("Must NOT emit a second copy when server already has the message", 1, sendCount.get())
        } finally {
            store.close()
        }
    }

    @Test
    fun retryOfAmbiguousFailedMessageAbortsWithoutDuplicateWhenLinkProbeFails() {
        val now = 1_795_748_500_000L
        val store = createStore { now }
        try {
            val sendCount = AtomicInteger(0)
            store.pendingTimeoutMsOverrideForTest = 30L
            store.textMessageSenderForTest = { _, _, _, _, _ ->
                sendCount.incrementAndGet()
                true
            }
            val pendingId = store.sendMessageReturningPendingId(roomId, "半开连接消息")!!
            waitUntil {
                store.messagesFor(roomId).any { it.id == pendingId && it.sendStatus == SendStatus.FAILED }
            }

            val probeFailed = CompletableDeferred<Unit>()
            store.fetchMessagesForRetryOverrideForTest = {
                probeFailed.complete(Unit)
                Result.failure(IllegalStateException("拉取消息超时"))
            }

            store.retryPendingMessage(roomId, pendingId)
            waitUntil {
                probeFailed.isCompleted &&
                    store.messagesFor(roomId).any { it.id == pendingId && it.sendStatus == SendStatus.FAILED }
            }
            assertEquals(1, sendCount.get())
        } finally {
            store.close()
        }
    }

    @Test
    fun retryOfAmbiguousFailedMessageSendsOnceWhenServerConfirmsNotDeliveredAndBlocksDoubleTap() {
        val now = 1_795_748_500_000L
        val store = createStore { now }
        try {
            val sendCount = AtomicInteger(0)
            val probeGate = CompletableDeferred<Unit>()
            val probeEntered = CompletableDeferred<Unit>()
            store.pendingTimeoutMsOverrideForTest = 30L
            store.textMessageSenderForTest = { _, _, _, _, _ ->
                sendCount.incrementAndGet()
                true
            }

            val pendingId = store.sendMessageReturningPendingId(roomId, "确实未发出")!!
            waitUntil {
                store.messagesFor(roomId).any { it.id == pendingId && it.sendStatus == SendStatus.FAILED }
            }

            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.fetchMessagesForRetryOverrideForTest = {
                probeEntered.complete(Unit)
                probeGate.await()
                Result.success(
                    listOf(
                        Message(
                            id = "srv-baseline-1",
                            roomId = roomId,
                            senderId = selfUin,
                            username = "我",
                            content = "你好",
                            timestamp = "10:50",
                            time = 1_795_748_200_000L,
                            isSelf = true,
                        ),
                    ),
                )
            }

            store.retryPendingMessage(roomId, pendingId)
            store.retryPendingMessage(roomId, pendingId)
            waitUntil { probeEntered.isCompleted }
            store.retryPendingMessage(roomId, pendingId)

            probeGate.complete(Unit)
            waitUntil { sendCount.get() == 2 }
            Thread.sleep(60L)
            assertEquals("Original attempt + exactly ONE retry send", 2, sendCount.get())
        } finally {
            store.close()
        }
    }

    @Test
    fun offlineLocalFailureRetriesImmediatelyWithoutFalseEchoSwallowing() {
        val now = 1_795_748_500_000L
        val store = createStore { now }
        try {
            val sendCount = AtomicInteger(0)
            val fetchCount = AtomicInteger(0)
            store.bridgeConnectedOverrideForTest = false
            store.textMessageSenderForTest = { _, _, _, _, _ ->
                sendCount.incrementAndGet()
                true
            }
            store.fetchMessagesForRetryOverrideForTest = {
                fetchCount.incrementAndGet()
                Result.success(emptyList())
            }

            val pendingId = store.sendMessageReturningPendingId(roomId, "离线消息")!!
            assertEquals(0, sendCount.get())
            assertEquals(SendStatus.FAILED, store.messagesFor(roomId).first { it.id == pendingId }.sendStatus)

            val otherEcho = Message(
                id = "srv-other-1",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "离线消息",
                timestamp = "10:56",
                time = now + 1_000L,
                isSelf = true,
            )
            val afterEcho = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), otherEcho)
            assertTrue(afterEcho.any { it.id == pendingId && it.sendStatus == SendStatus.FAILED })

            store.bridgeConnectedOverrideForTest = true
            store.retryPendingMessage(roomId, pendingId)
            store.retryPendingMessage(roomId, pendingId)
            assertEquals(1, sendCount.get())
            assertEquals(0, fetchCount.get())
        } finally {
            store.close()
        }
    }

    @Test
    fun mergeAndSetMessagesKeepSendingPriorityAndPreventOneEchoSettlingTwoPendingItems() {
        var now = 1_795_748_500_000L
        val store = createStore { now }
        try {
            store.pendingTimeoutMsOverrideForTest = 30L
            store.textMessageSenderForTest = { _, _, _, _, _ -> true }

            val pFailed = store.sendMessageReturningPendingId(roomId, "你好")!!
            waitUntil {
                store.messagesFor(roomId).any { it.id == pFailed && it.sendStatus == SendStatus.FAILED }
            }

            store.pendingTimeoutMsOverrideForTest = 60_000L
            now += 1_000L
            val pSending = store.sendMessageReturningPendingId(roomId, "你好")!!

            val baseline = store.messagesFor(roomId).first { it.id == "srv-baseline-1" }
            val singleNewEcho = Message(
                id = "srv-new-hello-1",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "你好",
                timestamp = "10:56",
                time = now + 500L,
                isSelf = true,
            )
            val merged = store.mergeFetchedInitialMessages(
                roomId = roomId,
                existing = store.messagesFor(roomId),
                fetched = listOf(baseline, singleNewEcho),
            )
            assertFalse("SENDING pending must claim the single new echo first", merged.any { it.id == pSending })
            assertTrue("FAILED pending must NOT be swallowed by baseline or already-claimed echo", merged.any { it.id == pFailed && it.sendStatus == SendStatus.FAILED })

            store.seedStateForTest(rooms = store.rooms, messagesByRoom = mapOf(roomId to merged))
            store.applySetMessages(roomId, listOf(baseline, singleNewEcho))
            assertTrue(
                "Already-claimed server echo must never settle a second pending message on subsequent applySetMessages",
                store.messagesFor(roomId).any { it.id == pFailed && it.sendStatus == SendStatus.FAILED },
            )
        } finally {
            store.close()
        }
    }

    @Test
    fun androidInFlightVideoUploadIsCancelledOnDeleteAndProtectedFromUnmappedHashFailure() {
        val store = createStore()
        try {
            val uploadGate = CompletableDeferred<Unit>()
            val uploadStarted = CompletableDeferred<Unit>()
            val uploadCancelled = AtomicBoolean(false)
            val tmpVideo = Files.createTempFile("hikaria_android_retry_vid_", ".mp4").toFile()
            tmpVideo.writeBytes(ByteArray(2048) { 2 })
            try {
                store.videoTaskPreparer = { task, _, _ ->
                    Result.success(
                        PreparedOutgoingVideo(
                            file = tmpVideo,
                            fileName = task.displayName,
                            mimeType = "video/mp4",
                            width = 720,
                            height = 1280,
                            durationMs = 3_000L,
                            posterFile = null,
                            wasCompressed = false,
                            cleanupTempFiles = emptyList(),
                        ),
                    )
                }
                store.videoChunkSender = { _, _, _, _, _, _, _, _, _ ->
                    uploadStarted.complete(Unit)
                    try {
                        uploadGate.await()
                        Result.success(Unit)
                    } catch (ce: CancellationException) {
                        uploadCancelled.set(true)
                        throw ce
                    }
                }

                val pendingId = "pending-vid-cancel-1"
                store.enqueueAndProcessVideoTasks(
                    roomId = roomId,
                    tasks = listOf(
                        AppStore.PendingVideoTask(
                            pendingId = pendingId,
                            uri = null,
                            uriString = tmpVideo.toURI().toString(),
                            displayName = "clip.mp4",
                            mimeType = "video/mp4",
                            declaredSize = tmpVideo.length(),
                            width = 720,
                            height = 1280,
                            durationMs = 3_000L,
                        ),
                    ),
                    sendOriginal = true,
                )
                waitUntil { uploadStarted.isCompleted }

                // Stale explicit hash & null hash MUST NOT flip actively uploading video to FAILED
                store.handleSendMessageFailed(roomId, "e".repeat(64), "stale hash")
                store.handleSendMessageFailed(roomId, null, "null hash")
                assertEquals(
                    SendStatus.SENDING,
                    store.messagesFor(roomId).first { it.id == pendingId }.sendStatus,
                )

                // Deleting the pending video MUST cancel its tracked pendingSendJobs coroutine!
                store.deletePendingMessage(roomId, pendingId)
                waitUntil { uploadCancelled.get() }
                assertTrue("Android in-flight video upload job must be cancelled on delete", uploadCancelled.get())
                assertTrue(store.messagesFor(roomId).none { it.id == pendingId })
            } finally {
                tmpVideo.delete()
            }
        } finally {
            store.close()
        }
    }

    @Test
    fun volatileEmitRejectionClearsAmbiguityAndAllowsImmediateCleanRetry() {
        val store = createStore()
        try {
            val sendCount = AtomicInteger(0)
            var capturedReject: (() -> Unit)? = null
            val fetchCount = AtomicInteger(0)
            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.textMessageSenderForTest = { _, _, _, _, onRejected ->
                sendCount.incrementAndGet()
                capturedReject = onRejected
                true
            }
            store.fetchMessagesForRetryOverrideForTest = {
                fetchCount.incrementAndGet()
                Result.success(emptyList())
            }

            val pendingId = store.sendMessageReturningPendingId(roomId, "断连瞬间消息")!!
            assertNotNull(capturedReject)
            assertEquals(SendStatus.SENDING, store.messagesFor(roomId).first { it.id == pendingId }.sendStatus)

            capturedReject!!.invoke()
            assertEquals(SendStatus.FAILED, store.messagesFor(roomId).first { it.id == pendingId }.sendStatus)

            store.retryPendingMessage(roomId, pendingId)
            assertEquals(2, sendCount.get())
            assertEquals(0, fetchCount.get())
        } finally {
            store.close()
        }
    }

    @Test
    fun staleSendMessageFailedDuringUndispatchedRetryProbeDoesNotCancelOrUnlockRetry() {
        val store = createStore()
        try {
            val sendCount = AtomicInteger(0)
            val fetchCount = AtomicInteger(0)
            val probeStarted = CompletableDeferred<Unit>()
            val probeGate = CompletableDeferred<Result<List<Message>>>()
            store.pendingTimeoutMsOverrideForTest = 60L
            store.retryStallGraceMsOverrideForTest = 0L
            store.textMessageSenderForTest = { _, _, _, _, _ ->
                sendCount.incrementAndGet()
                true
            }
            store.fetchMessagesForRetryOverrideForTest = {
                fetchCount.incrementAndGet()
                probeStarted.complete(Unit)
                probeGate.await()
            }

            val pendingId = store.sendMessageReturningPendingId(roomId, "重试防串扰测试")!!
            waitUntil {
                store.messagesFor(roomId).firstOrNull { it.id == pendingId }?.sendStatus == SendStatus.FAILED
            }

            val staleHash = "c".repeat(64)
            store.registerPendingUploadHash(staleHash, roomId, pendingId)
            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.retryPendingMessage(roomId, pendingId)
            waitUntil { probeStarted.isCompleted }

            store.handleSendMessageFailed(roomId, staleHash, "stale attempt #1 failure")
            assertEquals(
                SendStatus.SENDING,
                store.messagesFor(roomId).first { it.id == pendingId }.sendStatus,
            )

            store.retryPendingMessage(roomId, pendingId)
            assertEquals(1, fetchCount.get())

            probeGate.complete(Result.success(emptyList()))
            waitUntil { sendCount.get() == 2 }
            assertEquals(2, sendCount.get())
        } finally {
            store.close()
        }
    }

    @Test
    fun retryWhenBridgeReportsStillInFlightResumesWaitingWithoutDuplicateSend() {
        var now = 1_795_748_500_000L
        val store = createStore { now }
        try {
            val sendCount = AtomicInteger(0)
            val statusQueryCount = AtomicInteger(0)
            val fetchCount = AtomicInteger(0)
            val queriedIds = mutableListOf<String>()
            store.pendingTimeoutMsOverrideForTest = 30L
            store.textMessageSenderForTest = { _, _, _, _, _ ->
                sendCount.incrementAndGet()
                true
            }
            store.fetchMessagesForRetryOverrideForTest = {
                fetchCount.incrementAndGet()
                Result.success(emptyList())
            }

            val pendingId = store.sendMessageReturningPendingId(roomId, "签名拥堵中的消息")!!
            assertEquals(pendingId, store.lastSentClientMsgIdForTest)
            assertEquals(1, sendCount.get())
            waitUntil {
                store.messagesFor(roomId).any { it.id == pendingId && it.sendStatus == SendStatus.FAILED }
            }

            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.querySendStatusForRetryOverrideForTest = { cid ->
                statusQueryCount.incrementAndGet()
                queriedIds.add(cid)
                Result.success(
                    BridgeSendStatusResult(
                        status = BridgeSendStatus.IN_FLIGHT,
                        clientMsgId = cid,
                    ),
                )
            }

            store.retryPendingMessage(roomId, pendingId)
            waitUntil {
                statusQueryCount.get() == 1 &&
                    store.messagesFor(roomId).any { it.id == pendingId && it.sendStatus == SendStatus.SENDING }
            }
            Thread.sleep(60L)
            assertEquals(listOf(pendingId), queriedIds)
            assertEquals("Must NOT emit a duplicate send while Bridge reports IN_FLIGHT", 1, sendCount.get())
            assertEquals("IN_FLIGHT status should skip history fetch fallback", 0, fetchCount.get())

            now += 1_000L
            val lateEcho = Message(
                id = "srv-inflight-settled-1",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "签名拥堵中的消息",
                timestamp = "10:56",
                time = now,
                isSelf = true,
            )
            val reconciled = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), lateEcho)
            store.seedStateForTest(rooms = store.rooms, messagesByRoom = mapOf(roomId to reconciled))
            assertFalse(store.messagesFor(roomId).any { it.id == pendingId })
            assertTrue(store.messagesFor(roomId).any { it.id == "srv-inflight-settled-1" })
        } finally {
            store.close()
        }
    }

    @Test
    fun retryWhenBridgeReportsSentReconcilesFromHistoryWithoutDuplicateSend() {
        val now = 1_795_748_500_000L
        val store = createStore { now }
        try {
            val sendCount = AtomicInteger(0)
            val fetchCount = AtomicInteger(0)
            store.pendingTimeoutMsOverrideForTest = 30L
            store.textMessageSenderForTest = { _, _, _, _, _ ->
                sendCount.incrementAndGet()
                true
            }
            val pendingId = store.sendMessageReturningPendingId(roomId, "服务端已发出的消息")!!
            waitUntil {
                store.messagesFor(roomId).any { it.id == pendingId && it.sendStatus == SendStatus.FAILED }
            }

            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.querySendStatusForRetryOverrideForTest = { cid ->
                Result.success(
                    BridgeSendStatusResult(
                        status = BridgeSendStatus.SENT,
                        clientMsgId = cid,
                        messageId = "srv-sent-99",
                    ),
                )
            }
            store.fetchMessagesForRetryOverrideForTest = {
                fetchCount.incrementAndGet()
                Result.success(
                    listOf(
                        Message(
                            id = "srv-sent-99",
                            roomId = roomId,
                            senderId = selfUin,
                            username = "我",
                            content = "服务端已发出的消息",
                            timestamp = "10:56",
                            time = now + 500L,
                            isSelf = true,
                        ),
                    ),
                )
            }

            store.retryPendingMessage(roomId, pendingId)
            waitUntil {
                store.messagesFor(roomId).any { it.id == "srv-sent-99" } &&
                    store.messagesFor(roomId).none { it.id == pendingId }
            }
            assertEquals(1, fetchCount.get())
            assertEquals("Must NOT resend when Bridge reports SENT", 1, sendCount.get())
        } finally {
            store.close()
        }
    }

    @Test
    fun retryWhenBridgeReportsFailedResendsOnceWithSameClientMsgId() {
        val store = createStore()
        try {
            val sendCount = AtomicInteger(0)
            val fetchCount = AtomicInteger(0)
            store.pendingTimeoutMsOverrideForTest = 30L
            store.textMessageSenderForTest = { _, _, _, _, _ ->
                sendCount.incrementAndGet()
                true
            }
            store.fetchMessagesForRetryOverrideForTest = {
                fetchCount.incrementAndGet()
                Result.success(emptyList())
            }

            val pendingId = store.sendMessageReturningPendingId(roomId, "服务端明确失败消息")!!
            waitUntil {
                store.messagesFor(roomId).any { it.id == pendingId && it.sendStatus == SendStatus.FAILED }
            }

            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.lastSentClientMsgIdForTest = null
            store.querySendStatusForRetryOverrideForTest = { cid ->
                Result.success(
                    BridgeSendStatusResult(
                        status = BridgeSendStatus.FAILED,
                        clientMsgId = cid,
                        error = "QSign timeout",
                    ),
                )
            }

            store.retryPendingMessage(roomId, pendingId)
            waitUntil { sendCount.get() == 2 }
            assertEquals("Retry must reuse the exact same pendingId as clientMsgId", pendingId, store.lastSentClientMsgIdForTest)
            assertEquals("Authoritative FAILED status skips fallback history probe", 0, fetchCount.get())
        } finally {
            store.close()
        }
    }

    @Test
    fun authoritativeClientMsgIdFailureMarksTextPendingFailedAndAllowsImmediateRetry() {
        val store = createStore()
        try {
            val sendCount = AtomicInteger(0)
            val statusQueryCount = AtomicInteger(0)
            val fetchCount = AtomicInteger(0)
            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.textMessageSenderForTest = { _, _, _, _, _ ->
                sendCount.incrementAndGet()
                true
            }
            store.querySendStatusForRetryOverrideForTest = { cid ->
                statusQueryCount.incrementAndGet()
                Result.success(BridgeSendStatusResult(status = BridgeSendStatus.UNKNOWN, clientMsgId = cid))
            }
            store.fetchMessagesForRetryOverrideForTest = {
                fetchCount.incrementAndGet()
                Result.success(emptyList())
            }

            val pendingId = store.sendMessageReturningPendingId(roomId, "文本发送失败回调测试")!!
            assertEquals(SendStatus.SENDING, store.messagesFor(roomId).first { it.id == pendingId }.sendStatus)

            store.handleSendMessageFailed(roomId, null, "签名超时", clientMsgId = pendingId)
            assertEquals(SendStatus.FAILED, store.messagesFor(roomId).first { it.id == pendingId }.sendStatus)

            store.retryPendingMessage(roomId, pendingId)
            assertEquals(2, sendCount.get())
            assertEquals(pendingId, store.lastSentClientMsgIdForTest)
            assertEquals(0, statusQueryCount.get())
            assertEquals(0, fetchCount.get())
        } finally {
            store.close()
        }
    }
}
