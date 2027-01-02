// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class PendingSendIsolationTest {

    private class InMemoryMediaIndexStore : MediaCacheIndexStore {
        private val entries = ConcurrentHashMap<String, MediaCacheEntry>()
        private val probes = ConcurrentHashMap<String, RemoteImageProbeInfo>()

        override fun upsertMediaEntry(entry: MediaCacheEntry) {
            entries[entry.cacheKey] = entry
        }

        override fun getMediaEntry(cacheKey: String): MediaCacheEntry? = entries[cacheKey]

        override fun getMediaEntryByUrl(url: String): MediaCacheEntry? =
            entries.values.filter { it.sourceUrl == url }.maxByOrNull { it.lastAccessedAt }

        override fun getNonDerivedMediaEntryByUrl(url: String): MediaCacheEntry? =
            entries.values
                .filter { it.sourceUrl == url && !it.cacheKey.endsWith(":thumb720") && !it.cacheKey.endsWith(":vposter") }
                .maxByOrNull { it.lastAccessedAt }

        override fun hasOtherMediaEntryForLocalPath(localPath: String, excludeCacheKey: String?): Boolean =
            entries.values.any { it.localPath == localPath && (excludeCacheKey.isNullOrBlank() || it.cacheKey != excludeCacheKey) }

        override fun listMediaEntriesByLocalPath(localPath: String): List<MediaCacheEntry> =
            entries.values.filter { it.localPath == localPath }

        override fun touchMediaEntry(cacheKey: String, nowMs: Long) {
            entries.computeIfPresent(cacheKey) { _, cur -> cur.copy(lastAccessedAt = nowMs) }
        }

        override fun touchMediaEntriesBatch(touches: Map<String, Long>) {
            touches.forEach { (k, ts) -> touchMediaEntry(k, ts) }
        }

        override fun deleteMediaEntries(cacheKeys: Collection<String>) {
            cacheKeys.forEach { entries.remove(it) }
        }

        override fun listAllMediaEntries(): List<MediaCacheEntry> = entries.values.toList()

        override fun listMediaEntriesByCategories(categories: Set<MediaCacheCategory>): List<MediaCacheEntry> =
            entries.values.filter { it.category in categories }

        override fun listMediaEntriesByRoom(
            roomId: Long,
            categories: Set<MediaCacheCategory>?,
        ): List<MediaCacheEntry> = entries.values.filter {
            it.roomId == roomId && (categories.isNullOrEmpty() || it.category in categories)
        }

        override fun clearAllMediaEntries() {
            entries.clear()
            probes.clear()
        }

        override fun upsertMediaProbe(info: RemoteImageProbeInfo) {
            probes[info.identity] = info
        }

        override fun getMediaProbe(identity: String): RemoteImageProbeInfo? = probes[identity]

        override fun listAllMediaProbes(limit: Int): List<RemoteImageProbeInfo> =
            probes.values.sortedByDescending { it.updatedAtMs }.take(limit)

        override fun pruneMediaProbesIfNeeded() = Unit

        override fun databaseStats(): DatabaseStats = DatabaseStats(0L, 0, 0)
    }

    private fun pngStub(tag: String): ByteArray =
        byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + tag.toByteArray(Charsets.UTF_8)

    private val roomId = -98241021L
    private val selfUin = 296112343L
    private val sessionScopedPendingRegex = Regex("^pending-[0-9a-f]{12}-\\d+$")

    private fun createConnectedStore(
        mediaCache: MediaCacheManager? = null,
        nowMs: () -> Long = { 1_795_748_500_000L },
    ): AppStore {
        val store = AppStore(injectedMediaCache = mediaCache)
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
                        content = "基线消息",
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
    fun pendingSessionTokenProducesUniqueFormattedIdsAcrossStoreInstances() {
        val storeA = createConnectedStore()
        val storeB = createConnectedStore()
        try {
            val a1 = storeA.nextPendingMessageId()
            val a2 = storeA.nextPendingMessageId()
            val b1 = storeB.nextPendingMessageId()
            val b2 = storeB.nextPendingMessageId()

            assertTrue("Expected session-scoped pending ID, got $a1", sessionScopedPendingRegex.matches(a1))
            assertTrue("Expected session-scoped pending ID, got $a2", sessionScopedPendingRegex.matches(a2))
            assertTrue("Expected session-scoped pending ID, got $b1", sessionScopedPendingRegex.matches(b1))
            assertTrue("Expected session-scoped pending ID, got $b2", sessionScopedPendingRegex.matches(b2))

            val partsA1 = a1.split("-")
            val partsA2 = a2.split("-")
            val partsB1 = b1.split("-")
            assertEquals(partsA1[1], partsA2[1])
            assertEquals(partsA1[2].toInt() + 1, partsA2[2].toInt())
            assertNotEquals(
                "Separate AppStore sessions must never share pendingSessionToken",
                partsA1[1],
                partsB1[1],
            )
            assertNotEquals(a1, b1)

            storeA.textMessageSenderForTest = { _, _, _, _, _ -> true }
            storeA.stickerMessageSenderForTest = { _, _, _, _, _ -> true }
            storeA.imageMessageSenderForTest = { _, _, _, _, _, _, _, _, _, _, _ -> Result.success(Unit) }

            val textPendingId = storeA.sendMessageReturningPendingId(roomId, "会话隔离测试")
            assertNotNull(textPendingId)
            assertTrue(sessionScopedPendingRegex.matches(textPendingId!!))
            assertEquals(partsA1[1], textPendingId.split("-")[1])

            assertTrue(storeA.sendSticker(roomId, "https://gchat.qpic.cn/gchatpic_new/0/0-0-112233/0"))
            val stickerPendingId = storeA.messagesFor(roomId).last().id
            assertTrue(sessionScopedPendingRegex.matches(stickerPendingId))

            storeA.sendImage(
                roomId = roomId,
                imageBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
                mimeType = "image/png",
                asSticker = true,
            )
            val imagePendingId = storeA.messagesFor(roomId).last().id
            assertTrue(sessionScopedPendingRegex.matches(imagePendingId))
        } finally {
            storeA.close()
            storeB.close()
        }
    }

    @Test
    fun aspectRatioHelperRejectsObviousSwapsAndPreservesUnknownFallback() {
        assertFalse(
            "Portrait sticker vs landscape card must be rejected",
            isPendingImageAspectRatioCompatible(400, 600, 900, 450),
        )
        assertFalse(
            "Landscape photo vs portrait photo must be rejected",
            isPendingImageAspectRatioCompatible(1920, 1080, 1080, 1920),
        )
        assertTrue(
            "Server rescaling with identical ratio must pass",
            isPendingImageAspectRatioCompatible(1080, 1920, 720, 1280),
        )
        assertTrue(
            "Minor re-encode ratio drift within 25% must pass",
            isPendingImageAspectRatioCompatible(1000, 1000, 1240, 1000),
        )
        assertFalse(
            "Divergence > 25% must be rejected",
            isPendingImageAspectRatioCompatible(1000, 1000, 1260, 1000),
        )
        assertFalse(
            "Divergence check must be symmetric",
            isPendingImageAspectRatioCompatible(1260, 1000, 1000, 1000),
        )
        assertTrue(
            "Null incoming dimensions must keep fallback match",
            isPendingImageAspectRatioCompatible(400, 600, null, null),
        )
        assertTrue(
            "Zero incoming dimensions must keep fallback match",
            isPendingImageAspectRatioCompatible(400, 600, 0, 0),
        )
        assertTrue(
            "Unknown pending dimensions must keep fallback match",
            isPendingImageAspectRatioCompatible(null, null, 900, 450),
        )
        assertTrue(
            "Non-positive pending dimensions must keep fallback match",
            isPendingImageAspectRatioCompatible(0, 600, 900, 450),
        )
    }

    @Test
    fun reconcileRejectsMismatchedAspectRatioAndMatchesCompatibleOrUnknownDimensions() {
        val store = createConnectedStore()
        try {
            val aliasHits = CopyOnWriteArrayList<String>()
            store.aliasPendingMediaObserverForTest = { _, msgId -> aliasHits.add(msgId) }

            val pendingId = store.nextPendingMessageId()
            store.seedPendingImageMetaForTest(
                pendingId = pendingId,
                asSticker = true,
                width = 400,
                height = 600,
            )
            val pendingPortrait = Message(
                id = pendingId,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = 1_795_748_500_000L,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "file:///tmp/pending_portrait.png",
                        width = 400,
                        height = 600,
                        isFace = true,
                        picSubType = MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER,
                    ),
                ),
                sendStatus = SendStatus.SENDING,
            )

            val incomingLandscape = Message(
                id = "srv-landscape-other",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = 1_795_748_501_000L,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://gchat.qpic.cn/gchatpic_new/0/0-0-LANDSCAPE/0",
                        width = 960,
                        height = 420,
                    ),
                ),
            )

            val afterMismatch = store.reconcileIncomingMessage(
                roomId = roomId,
                existing = listOf(pendingPortrait),
                message = incomingLandscape,
            )
            assertTrue(
                "Landscape echo must NOT claim portrait pending sticker",
                afterMismatch.any { it.id == pendingId },
            )
            assertTrue(afterMismatch.any { it.id == "srv-landscape-other" })
            assertTrue("Must not alias on aspect-ratio rejection", aliasHits.isEmpty())

            val incomingCompatible = Message(
                id = "srv-portrait-match",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = 1_795_748_502_000L,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://gchat.qpic.cn/gchatpic_new/0/0-0-PORTRAIT/0",
                        width = 300,
                        height = 450,
                        isFace = false,
                    ),
                ),
            )
            val afterMatch = store.reconcileIncomingMessage(
                roomId = roomId,
                existing = afterMismatch,
                message = incomingCompatible,
            )
            assertFalse(afterMatch.any { it.id == pendingId })
            val settled = afterMatch.first { it.id == "srv-portrait-match" }
            assertFalse(
                "Unconfirmed heuristic SENDING match must NOT copy pending isFace metadata",
                settled.files[0].isFace,
            )
            assertTrue(
                "Unconfirmed heuristic SENDING match must NEVER alias pending bytes",
                aliasHits.isEmpty(),
            )
        } finally {
            MediaVisualMetaCache.clear()
            store.close()
        }
    }

    @Test
    fun unconfirmedSendingHeuristicMatchNeverAliasesBytesOrEnrichesMetadataAcrossAllPaths() {
        verifyUnconfirmedSendingNonAliasing("reconcileIncomingMessage") { store, echo ->
            store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), echo)
        }
        verifyUnconfirmedSendingNonAliasing("mergeFetchedInitialMessages") { store, echo ->
            store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(echo))
        }
        verifyUnconfirmedSendingNonAliasing("applySetMessages") { store, echo ->
            store.applySetMessages(roomId, listOf(echo))
            store.messagesFor(roomId)
        }
    }

    private fun verifyUnconfirmedSendingNonAliasing(
        pathName: String,
        reconcile: (AppStore, Message) -> List<Message>,
    ) {
        val root = Files.createTempDirectory("hikaria_unconfirmed_sending_").toFile()
        val mediaRoot = File(root, "media_cache")
        val indexStore = InMemoryMediaIndexStore()
        val mgr = MediaCacheManager(
            store = indexStore,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { false },
        )
        var now = 1_795_748_500_000L
        val store = createConnectedStore(nowMs = { now }, mediaCache = mgr)
        try {
            val aliasCount = AtomicInteger(0)
            val invalidatedKeys = CopyOnWriteArrayList<String>()
            store.aliasPendingMediaObserverForTest = { _, _ -> aliasCount.incrementAndGet() }
            store.pendingCacheInvalidatedObserverForTest = { key -> invalidatedKeys.add(key) }

            val pendingId = store.nextPendingMessageId()
            val pendingCacheKey = "pending_img:$pendingId"
            val pendingBytes = pngStub("local-image-B-$pathName")
            val pendingFile = mgr.putBytes(
                cacheKey = pendingCacheKey,
                roomId = roomId,
                messageId = pendingId,
                category = MediaCacheCategory.STICKERS,
                bytes = pendingBytes,
                suggestedName = null,
                mimeType = "image/png",
            )!!
            val pendingLocalUrl = "file://${pendingFile.absolutePath}"
            MediaVisualMetaCache.put(
                cacheKey = pendingCacheKey,
                url = pendingLocalUrl,
                meta = DecodedMediaMeta(width = 400, height = 600, isAnimated = false, isSticker = true),
            )
            store.seedPendingImageMetaForTest(
                pendingId = pendingId,
                pendingCacheKey = pendingCacheKey,
                asSticker = true,
                width = 400,
                height = 600,
            )
            store.registerPendingTrackingForTest(
                roomId = roomId,
                pendingId = pendingId,
                dispatched = true,
                existingMessages = store.messagesFor(roomId),
            )
            val sendingPending = Message(
                id = pendingId,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = pendingLocalUrl,
                        width = 400,
                        height = 600,
                        isFace = true,
                        picSubType = MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER,
                        summary = "本地表情摘要",
                    ),
                ),
                sendStatus = SendStatus.SENDING,
            )
            store.seedStateForTest(
                rooms = store.rooms,
                messagesByRoom = mapOf(roomId to (store.messagesFor(roomId) + sendingPending)),
            )

            now += 1_000L
            // Exact matching aspect ratio (400x600 == 2:3) and SENDING status, but NO clientMsgId & NO confirmedServerId!
            val echoUrl = "https://gchat.qpic.cn/gchatpic_new/0/0-0-HEURISTIC_${pathName.uppercase()}/0"
            val incomingEcho = Message(
                id = "srv-heuristic-$pathName",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/jpeg",
                        url = echoUrl,
                        width = 400,
                        height = 600,
                        isFace = false,
                        picSubType = null,
                        summary = null,
                    ),
                ),
            )

            val result = reconcile(store, incomingEcho)
            assertFalse("$pathName must drop matched heuristic SENDING pending", result.any { it.id == pendingId })
            val settled = result.first { it.id == incomingEcho.id }
            assertEquals("$pathName must NOT alias pending bytes on unconfirmed SENDING match", 0, aliasCount.get())

            val settledFile = settled.files.single()
            assertEquals(echoUrl, settledFile.url)
            assertFalse("$pathName must NOT copy isFace on unconfirmed SENDING match", settledFile.isFace)
            assertNull("$pathName must NOT copy summary on unconfirmed SENDING match", settledFile.summary)
            assertNull("$pathName must NOT copy picSubType on unconfirmed SENDING match", settledFile.picSubType)

            val settledKey = MediaCacheKey.forMessageFile(roomId, settled.id, settledFile)
            assertNull(
                "$pathName must NOT alias pending bytes into MediaCacheManager for unconfirmed match",
                mgr.getCachedFile(settledKey, touchAccess = false),
            )
            assertNull(
                "$pathName must NOT pollute MediaVisualMetaCache for unconfirmed match",
                MediaVisualMetaCache.get(settledKey, echoUrl),
            )
            assertTrue(
                "$pathName must invalidate dropped pending cache key",
                pendingCacheKey in invalidatedKeys,
            )
            waitUntil { !mgr.isCached(pendingCacheKey) && indexStore.getMediaEntry(pendingCacheKey) == null }
        } finally {
            MediaVisualMetaCache.clear()
            store.close()
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun authoritativeClientMsgIdAndSendMessageConfirmedAliasAndMovePendingBytesAcrossPaths() {
        verifyAuthoritativeAliasing("reconcile_clientMsgId", useClientMsgId = true) { store, echo ->
            store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), echo)
        }
        verifyAuthoritativeAliasing("merge_clientMsgId", useClientMsgId = true) { store, echo ->
            store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(echo))
        }
        verifyAuthoritativeAliasing("applySet_clientMsgId", useClientMsgId = true) { store, echo ->
            store.applySetMessages(roomId, listOf(echo))
            store.messagesFor(roomId)
        }
        verifyAuthoritativeAliasing("reconcile_confirmedEvent", useClientMsgId = false) { store, echo ->
            store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), echo)
        }
        verifyAuthoritativeAliasing("merge_confirmedEvent", useClientMsgId = false) { store, echo ->
            store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(echo))
        }
        verifyAuthoritativeAliasing("applySet_confirmedEvent", useClientMsgId = false) { store, echo ->
            store.applySetMessages(roomId, listOf(echo))
            store.messagesFor(roomId)
        }
    }

    private fun verifyAuthoritativeAliasing(
        caseName: String,
        useClientMsgId: Boolean,
        reconcile: (AppStore, Message) -> List<Message>,
    ) {
        val root = Files.createTempDirectory("hikaria_auth_alias_").toFile()
        val mediaRoot = File(root, "media_cache")
        val indexStore = InMemoryMediaIndexStore()
        val mgr = MediaCacheManager(
            store = indexStore,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { false },
        )
        var now = 1_795_748_500_000L
        val store = createConnectedStore(nowMs = { now }, mediaCache = mgr)
        try {
            val aliasHits = CopyOnWriteArrayList<String>()
            store.aliasPendingMediaObserverForTest = { _, msgId -> aliasHits.add(msgId) }

            val pendingId = store.nextPendingMessageId()
            val pendingCacheKey = "pending_img:$pendingId"
            val expectedBytes = pngStub("authoritative-bytes-$caseName")
            val pendingDiskFile = mgr.putBytes(
                cacheKey = pendingCacheKey,
                roomId = roomId,
                messageId = pendingId,
                category = MediaCacheCategory.STICKERS,
                bytes = expectedBytes,
                suggestedName = null,
                mimeType = "image/png",
            )!!
            store.seedPendingImageMetaForTest(
                pendingId = pendingId,
                pendingCacheKey = pendingCacheKey,
                asSticker = true,
                width = 360,
                height = 360,
            )
            store.registerPendingTrackingForTest(
                roomId = roomId,
                pendingId = pendingId,
                dispatched = true,
                existingMessages = store.messagesFor(roomId),
            )
            val pendingMsg = Message(
                id = pendingId,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "file://${pendingDiskFile.absolutePath}",
                        width = 360,
                        height = 360,
                        isFace = true,
                        picSubType = MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER,
                    ),
                ),
                sendStatus = SendStatus.SENDING,
            )
            store.seedStateForTest(
                rooms = store.rooms,
                messagesByRoom = mapOf(roomId to (store.messagesFor(roomId) + pendingMsg)),
            )

            val serverId = "srv-auth-$caseName"
            if (!useClientMsgId) {
                store.onSendMessageConfirmedForTest(
                    clientMsgId = pendingId,
                    roomId = roomId,
                    messageId = serverId,
                )
            }

            now += 1_000L
            val echoUrl = "https://gchat.qpic.cn/gchatpic_new/0/0-0-${caseName.uppercase()}/0"
            val incomingEcho = Message(
                id = serverId,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = echoUrl,
                        width = null,
                        height = null,
                        isFace = false,
                    ),
                ),
                clientMsgId = if (useClientMsgId) pendingId else null,
            )

            val result = reconcile(store, incomingEcho)
            assertFalse("$caseName must drop matched pending", result.any { it.id == pendingId })
            val settled = result.first { it.id == serverId }
            assertEquals("$caseName must alias pending media", listOf(serverId), aliasHits.toList())
            assertTrue("$caseName must enrich isFace on authoritative match", settled.files.single().isFace)
            assertEquals("$caseName must enrich width on authoritative match", 360, settled.files.single().width)
            assertEquals("$caseName must enrich height on authoritative match", 360, settled.files.single().height)

            mgr.drainPendingDbWrites()
            val settledKey = MediaCacheKey.forMessageFile(roomId, settled.id, settled.files.single())
            val movedFile = mgr.getCachedFile(settledKey, touchAccess = false)
            assertNotNull("$caseName must move pending_img bytes onto msg:* key", movedFile)
            assertArrayEquals(expectedBytes, movedFile!!.readBytes())
            val settledEntry = indexStore.getMediaEntry(settledKey)!!
            assertTrue(
                "$caseName settled entry must own its disk filename",
                MediaCacheKey.matchesOwnedLocalFileName(settledKey, settledEntry.localPath),
            )
            assertFalse("$caseName old pending disk file must be moved away", pendingDiskFile.exists())
            assertNull("$caseName pending key must be removed from store", indexStore.getMediaEntry(pendingCacheKey))
        } finally {
            MediaVisualMetaCache.clear()
            store.close()
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun mismatchedNonBlankClientMsgIdNeverMatchesDifferentPendingItem() {
        val store = createConnectedStore()
        try {
            val pendingId = store.nextPendingMessageId()
            store.seedPendingImageMetaForTest(pendingId = pendingId, asSticker = false, width = 800, height = 600)
            store.registerPendingTrackingForTest(roomId = roomId, pendingId = pendingId, dispatched = true)
            val pendingMsg = Message(
                id = pendingId,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:10",
                time = 1_795_748_500_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/jpeg", url = "file:///tmp/a.jpg", width = 800, height = 600)),
                sendStatus = SendStatus.SENDING,
            )
            store.seedStateForTest(
                rooms = store.rooms,
                messagesByRoom = mapOf(roomId to (store.messagesFor(roomId) + pendingMsg)),
            )

            val otherEcho = Message(
                id = "srv-other-client-msg",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:10",
                time = 1_795_748_501_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/other.jpg", width = 800, height = 600)),
                clientMsgId = "pending-other-device-999",
            )

            val afterReconcile = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), otherEcho)
            assertTrue("reconcile must NOT let mismatched clientMsgId steal pending", afterReconcile.any { it.id == pendingId })

            val afterMerge = store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(otherEcho))
            assertTrue("mergeFetched must NOT let mismatched clientMsgId steal pending", afterMerge.any { it.id == pendingId })

            store.applySetMessages(roomId, listOf(otherEcho))
            assertTrue("applySetMessages must NOT let mismatched clientMsgId steal pending", store.messagesFor(roomId).any { it.id == pendingId })
        } finally {
            store.close()
        }
    }

    @Test
    fun undispatchedSendingPendingItemIsNotMatchedHeuristicallyUntilDispatched() {
        val store = createConnectedStore()
        try {
            val pendingId = store.nextPendingMessageId()
            store.seedPendingImageMetaForTest(pendingId = pendingId, asSticker = false, width = 600, height = 800)
            val attemptToken = store.registerPendingTrackingForTest(
                roomId = roomId,
                pendingId = pendingId,
                dispatched = false,
                existingMessages = store.messagesFor(roomId),
            )
            assertTrue(attemptToken > 0L)
            val pendingMsg = Message(
                id = pendingId,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:10",
                time = 1_795_748_500_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/jpeg", url = "file:///tmp/batch2.jpg", width = 600, height = 800)),
                sendStatus = SendStatus.SENDING,
            )
            val incomingEcho = Message(
                id = "srv-other-device-portrait",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:10",
                time = 1_795_748_501_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/other_portrait.jpg", width = 600, height = 800)),
            )

            val afterUndispatched = store.reconcileIncomingMessage(roomId, listOf(pendingMsg), incomingEcho)
            assertTrue(
                "Undispatched SENDING pending must NOT be matched heuristically",
                afterUndispatched.any { it.id == pendingId },
            )
            assertTrue(afterUndispatched.any { it.id == incomingEcho.id })

            val afterMergeUndispatched = store.mergeFetchedInitialMessages(roomId, listOf(pendingMsg), listOf(incomingEcho))
            assertTrue(
                "mergeFetched must NOT match undispatched SENDING pending heuristically",
                afterMergeUndispatched.any { it.id == pendingId },
            )

            // Once dispatched, heuristic matching settles it (still without aliasing).
            store.registerPendingTrackingForTest(roomId = roomId, pendingId = pendingId, dispatched = true)
            val afterDispatched = store.reconcileIncomingMessage(roomId, listOf(pendingMsg), incomingEcho)
            assertFalse(
                "Dispatched SENDING pending should settle on compatible heuristic echo",
                afterDispatched.any { it.id == pendingId },
            )
        } finally {
            store.close()
        }
    }

    @Test
    fun retriedSendingPendingRejectsStaleSelfMessageOutsideWindowAcrossAllPaths() {
        var now = 1_795_748_500_000L
        val store = createConnectedStore(nowMs = { now })
        try {
            val pendingId = store.nextPendingMessageId()
            store.seedPendingImageMetaForTest(pendingId = pendingId, asSticker = true, width = 400, height = 400)
            // Simulate attempt #1 dispatched -> ambiguous timeout -> resumed in-flight as SENDING (hadAmbiguousFailureOrRetry == true).
            store.markPendingAmbiguousFailedForTest(
                roomId = roomId,
                pendingId = pendingId,
                existingMessages = store.messagesFor(roomId),
            )
            val pendingMsg = Message(
                id = pendingId,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:10",
                time = now,
                isSelf = true,
                files = listOf(MessageFile(type = "image/png", url = "file:///tmp/retry.png", width = 400, height = 400, isFace = true)),
                sendStatus = SendStatus.FAILED,
            )
            store.seedStateForTest(
                rooms = store.rooms,
                messagesByRoom = mapOf(roomId to (store.messagesFor(roomId) + pendingMsg)),
            )
            // Retry with IN_FLIGHT bridge response so pending transitions back to SendStatus.SENDING with hadAmbiguousFailureOrRetry == true.
            store.querySendStatusForRetryOverrideForTest = { cid ->
                Result.success(
                    im.yunluo7.hikaria.protocol.BridgeSendStatusResult(
                        status = im.yunluo7.hikaria.protocol.BridgeSendStatus.IN_FLIGHT,
                        clientMsgId = cid,
                    ),
                )
            }
            store.retryPendingMessage(roomId, pendingId)
            waitUntil {
                store.hasDispatchedCurrentAttemptForTest(pendingId) &&
                    store.messagesFor(roomId).any { it.id == pendingId && it.sendStatus == SendStatus.SENDING }
            }

            // A stale historical self-image NOT in existingRealIds (older than baseline/dispatch window) must NEVER settle the retried SENDING item!
            val staleSelfImage = Message(
                id = "srv-stale-old-sticker-99",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "10:00",
                time = now - 600_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/png", url = "https://gchat.qpic.cn/gchatpic_new/0/0-0-STALE/0", width = 400, height = 400)),
            )

            val afterReconcile = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), staleSelfImage)
            assertTrue(
                "reconcileIncomingMessage must reject stale self-message for retried SENDING pending",
                afterReconcile.any { it.id == pendingId },
            )

            val afterMerge = store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(staleSelfImage))
            assertTrue(
                "mergeFetchedInitialMessages must reject stale self-message for retried SENDING pending",
                afterMerge.any { it.id == pendingId },
            )

            store.applySetMessages(roomId, listOf(staleSelfImage))
            assertTrue(
                "applySetMessages must reject stale self-message for retried SENDING pending",
                store.messagesFor(roomId).any { it.id == pendingId },
            )
        } finally {
            store.close()
        }
    }

    @Test
    fun singleImagePendingRejectsMultiImageIncomingHeuristically() {
        val store = createConnectedStore()
        try {
            val imgPendingId = store.nextPendingMessageId()
            store.seedPendingImageMetaForTest(pendingId = imgPendingId, asSticker = false, width = 400, height = 600)
            store.registerPendingTrackingForTest(roomId = roomId, pendingId = imgPendingId, dispatched = true)
            val singleImgPending = Message(
                id = imgPendingId,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:10",
                time = 1_795_748_500_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/jpeg", url = "file:///tmp/portrait.jpg", width = 400, height = 600)),
                sendStatus = SendStatus.SENDING,
            )

            val multiImageIncoming = Message(
                id = "srv-multi-img-album",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:10",
                time = 1_795_748_501_000L,
                isSelf = true,
                files = listOf(
                    MessageFile(type = "image/jpeg", url = "https://example.com/land.jpg", width = 900, height = 450),
                    MessageFile(type = "image/jpeg", url = "https://example.com/port.jpg", width = 400, height = 600),
                ),
            )

            val afterImg = store.reconcileIncomingMessage(roomId, listOf(singleImgPending), multiImageIncoming)
            assertTrue(
                "Single-image PendingOutgoingPayload.Image must reject multi-image incoming echo",
                afterImg.any { it.id == imgPendingId },
            )

            // Also verify single-image Repeat (fallback matcher) rejects multi-image incoming echo.
            val fallbackSingleImgPending = singleImgPending.copy(id = store.nextPendingMessageId())
            val afterFallback = store.reconcileIncomingMessage(roomId, listOf(fallbackSingleImgPending), multiImageIncoming)
            assertTrue(
                "Single-image fallback/Repeat pending must reject multi-image incoming echo",
                afterFallback.any { it.id == fallbackSingleImgPending.id },
            )
        } finally {
            store.close()
        }
    }

    @Test
    fun mediaRepeatMessageSerializesBehindInFlightSendImageOnMutex() {
        val store = createConnectedStore()
        try {
            val imageStarted = CompletableDeferred<Unit>()
            val imageGate = CompletableDeferred<Unit>()
            val events = CopyOnWriteArrayList<String>()

            store.imageMessageSenderForTest = { _, _, _, _, _, _, _, _, _, _, _ ->
                events.add("image_start")
                imageStarted.complete(Unit)
                imageGate.await()
                events.add("image_end")
                Result.success(Unit)
            }
            store.plusOneMessageSenderForTest = { _, _, _, _ ->
                events.add("repeat_send")
                true
            }

            store.sendImage(roomId, pngStub("first-upload"), "image/png", asSticker = true)
            waitUntil { imageStarted.isCompleted }

            val mediaSource = Message(
                id = "srv-repeat-src",
                roomId = roomId,
                senderId = 10001L,
                username = "群友",
                content = "",
                timestamp = "19:10",
                time = 1_795_748_400_000L,
                files = listOf(MessageFile(type = "image/png", url = "https://gchat.qpic.cn/gchatpic_new/0/0-0-REPEAT1/0")),
            )
            assertTrue(store.repeatMessage(roomId, mediaSource))
            Thread.sleep(80L)
            assertEquals(
                "Media repeatMessage must wait for in-flight image upload mutex before emitting",
                listOf("image_start"),
                events.toList(),
            )

            imageGate.complete(Unit)
            waitUntil { events.size == 3 }
            assertEquals(listOf("image_start", "image_end", "repeat_send"), events.toList())
        } finally {
            store.close()
        }
    }

    @Test
    fun ambiguousFailedImageMatchSkipsAliasAndEnrichmentAcrossAllReconciliationPaths() {
        verifyAmbiguousFailedNonAliasing("reconcileIncomingMessage") { store, echo ->
            store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), echo)
        }
        verifyAmbiguousFailedNonAliasing("mergeFetchedInitialMessages") { store, echo ->
            store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(echo))
        }
        verifyAmbiguousFailedNonAliasing("applySetMessages") { store, echo ->
            store.applySetMessages(roomId, listOf(echo))
            store.messagesFor(roomId)
        }
    }

    private fun verifyAmbiguousFailedNonAliasing(
        pathName: String,
        reconcile: (AppStore, Message) -> List<Message>,
    ) {
        var now = 1_795_748_500_000L
        val store = createConnectedStore(nowMs = { now })
        try {
            val aliasCount = AtomicInteger(0)
            val invalidatedKeys = CopyOnWriteArrayList<String>()
            store.aliasPendingMediaObserverForTest = { _, _ -> aliasCount.incrementAndGet() }
            store.pendingCacheInvalidatedObserverForTest = { key -> invalidatedKeys.add(key) }

            val pendingId = store.nextPendingMessageId()
            val pendingCacheKey = "pending_img:$pendingId"
            val pendingLocalUrl = "file:///tmp/$pendingId.png"
            MediaVisualMetaCache.put(
                cacheKey = pendingCacheKey,
                url = pendingLocalUrl,
                meta = DecodedMediaMeta(width = 400, height = 400, isAnimated = false, isSticker = true),
            )
            store.seedPendingImageMetaForTest(
                pendingId = pendingId,
                pendingCacheKey = pendingCacheKey,
                asSticker = true,
                width = 400,
                height = 400,
            )
            store.markPendingAmbiguousFailedForTest(
                roomId = roomId,
                pendingId = pendingId,
                existingMessages = store.messagesFor(roomId),
            )
            val failedPending = Message(
                id = pendingId,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = pendingLocalUrl,
                        width = 400,
                        height = 400,
                        isFace = true,
                        picSubType = MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER,
                        summary = "待发本地摘要",
                    ),
                ),
                sendStatus = SendStatus.FAILED,
            )
            store.seedStateForTest(
                rooms = store.rooms,
                messagesByRoom = mapOf(roomId to (store.messagesFor(roomId) + failedPending)),
            )

            now += 2_000L
            val echoUrl = "https://gchat.qpic.cn/gchatpic_new/0/0-0-${pathName.uppercase()}/0"
            val incomingEcho = Message(
                id = "srv-echo-$pathName",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/jpeg",
                        url = echoUrl,
                        width = null,
                        height = null,
                        isFace = false,
                        picSubType = null,
                        summary = null,
                    ),
                ),
            )

            val result = reconcile(store, incomingEcho)
            assertFalse("$pathName must drop matched ambiguous FAILED pending", result.any { it.id == pendingId })
            val settled = result.firstOrNull { it.id == incomingEcho.id }
            assertNotNull("$pathName must retain settled server message", settled)
            assertEquals("$pathName must NOT alias pending bytes onto ambiguous FAILED match", 0, aliasCount.get())

            val settledFile = settled!!.files.single()
            assertEquals(echoUrl, settledFile.url)
            assertFalse("$pathName must NOT copy pending isFace onto ambiguous FAILED match", settledFile.isFace)
            assertNull("$pathName must NOT copy pending width onto ambiguous FAILED match", settledFile.width)
            assertNull("$pathName must NOT copy pending height onto ambiguous FAILED match", settledFile.height)
            assertNull("$pathName must NOT copy pending summary onto ambiguous FAILED match", settledFile.summary)

            val settledKey = MediaCacheKey.forMessageFile(roomId, settled.id, settledFile)
            assertNull(
                "$pathName must NOT pollute MediaVisualMetaCache for ambiguous FAILED match",
                MediaVisualMetaCache.get(settledKey, echoUrl),
            )
            assertTrue(
                "$pathName must invalidate dropped ambiguous pending cache key",
                pendingCacheKey in invalidatedKeys,
            )
        } finally {
            MediaVisualMetaCache.clear()
            store.close()
        }
    }

    @Test
    fun confirmedServerMessageIdTakesPriorityOverEarlierSendingPending() {
        val store = createConnectedStore()
        try {
            val pending1Id = store.nextPendingMessageId()
            val pending2Id = store.nextPendingMessageId()
            store.seedPendingImageMetaForTest(pendingId = pending1Id, asSticker = false)
            store.seedPendingImageMetaForTest(pendingId = pending2Id, asSticker = false)
            store.recordConfirmedServerMessageIdForTest(pending2Id, "srv-img-2")

            val pending1 = Message(
                id = pending1Id,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = 1_795_748_500_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/jpeg", url = "file:///tmp/1.jpg")),
                sendStatus = SendStatus.SENDING,
            )
            val pending2 = pending1.copy(
                id = pending2Id,
                time = 1_795_748_501_000L,
                files = listOf(MessageFile(type = "image/jpeg", url = "file:///tmp/2.jpg")),
            )
            val echoOther = Message(
                id = "srv-img-other",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = 1_795_748_501_500L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/jpeg", url = "https://gchat.qpic.cn/gchatpic_new/0/0-0-OTHER/0")),
            )
            val afterOther = store.reconcileIncomingMessage(roomId, listOf(pending2), echoOther)
            assertTrue(
                "Pending with confirmed server ID srv-img-2 must NOT match unrelated srv-img-other",
                afterOther.any { it.id == pending2Id },
            )
            assertTrue(afterOther.any { it.id == "srv-img-other" })

            val echo2 = Message(
                id = "srv-img-2",
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:09",
                time = 1_795_748_502_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/jpeg", url = "https://gchat.qpic.cn/gchatpic_new/0/0-0-TWO/0")),
            )

            val after = store.reconcileIncomingMessage(roomId, listOf(pending1, pending2), echo2)
            assertTrue("Earlier unconfirmed pending1 must stay SENDING", after.any { it.id == pending1Id })
            assertFalse("Confirmed pending2 must be matched first", after.any { it.id == pending2Id })
            assertTrue(after.any { it.id == "srv-img-2" })
        } finally {
            store.close()
        }
    }

    @Test
    fun rapidSendImageCallsExecuteStrictlyInSerialOrder() {
        val store = createConnectedStore()
        try {
            val firstStarted = CompletableDeferred<Unit>()
            val firstGate = CompletableDeferred<Unit>()
            val startOrder = CopyOnWriteArrayList<String>()
            val finishOrder = CopyOnWriteArrayList<String>()

            store.imageMessageSenderForTest = { _, _, _, caption, _, _, _, _, _, _, _ ->
                startOrder.add(caption)
                if (caption == "first") {
                    firstStarted.complete(Unit)
                    firstGate.await()
                }
                finishOrder.add(caption)
                Result.success(Unit)
            }

            val pngStub = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            store.sendImage(roomId, pngStub, "image/png", caption = "first", asSticker = true)
            store.sendImage(roomId, pngStub, "image/png", caption = "second", asSticker = true)

            waitUntil { firstStarted.isCompleted }
            Thread.sleep(80L)
            assertEquals(
                "Second image upload must wait for first upload to finish",
                listOf("first"),
                startOrder.toList(),
            )

            firstGate.complete(Unit)
            waitUntil { finishOrder.size == 2 }
            assertEquals(listOf("first", "second"), startOrder.toList())
            assertEquals(listOf("first", "second"), finishOrder.toList())
        } finally {
            store.close()
        }
    }

    @Test
    fun deletePendingMessageInvalidatesAssociatedPendingCacheKeys() {
        val keys = pendingMediaCacheKeysFor(
            pendingId = "pending-aabbccddeeff-1001",
            explicitPendingCacheKey = "pending_video:custom-key",
        )
        assertTrue("pending_img:pending-aabbccddeeff-1001" in keys)
        assertTrue("pending_voice:pending-aabbccddeeff-1001" in keys)
        assertTrue("pending_video:pending-aabbccddeeff-1001" in keys)
        assertTrue("pending_video:pending-aabbccddeeff-1001:vposter" in keys)
        assertTrue("pending_file:pending-aabbccddeeff-1001" in keys)
        assertTrue("pending_video:custom-key" in keys)
        assertTrue("pending_video:custom-key:vposter" in keys)

        val store = createConnectedStore()
        try {
            val invalidated = CopyOnWriteArrayList<String>()
            store.pendingCacheInvalidatedObserverForTest = { key -> invalidated.add(key) }
            val pendingId = store.nextPendingMessageId()
            store.seedPendingImageMetaForTest(pendingId = pendingId, pendingCacheKey = "pending_img:$pendingId")
            val pendingMsg = Message(
                id = pendingId,
                roomId = roomId,
                senderId = selfUin,
                username = "我",
                content = "",
                timestamp = "19:10",
                time = 1_795_748_500_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/png", url = "file:///tmp/x.png")),
                sendStatus = SendStatus.FAILED,
            )
            store.seedStateForTest(
                rooms = store.rooms,
                messagesByRoom = mapOf(roomId to (store.messagesFor(roomId) + pendingMsg)),
            )

            store.deletePendingMessage(roomId, pendingId)

            assertFalse(store.messagesFor(roomId).any { it.id == pendingId })
            assertTrue("pending_img:$pendingId" in invalidated)
            assertTrue("pending_voice:$pendingId" in invalidated)
            assertTrue("pending_video:$pendingId" in invalidated)
            assertTrue("pending_video:$pendingId:vposter" in invalidated)
            assertTrue("pending_file:$pendingId" in invalidated)
        } finally {
            store.close()
        }
    }

    @Test
    fun sendVoiceDoesNotEagerlySetPendingCacheKeyBeforePutBytesSucceeds() {
        val store = createConnectedStore()
        try {
            val pendingId = store.sendVoiceReturningPendingId(
                roomId = roomId,
                audioBytes = ByteArray(16) { 1 },
                mimeType = "audio/wav",
                durationMs = 2_000L,
            )
            assertNotNull(pendingId)
            assertTrue(sessionScopedPendingRegex.matches(pendingId!!))
            assertNull(
                "sendVoice must not populate pendingCacheKey before putBytes succeeds",
                store.pendingCacheKeyForTest(pendingId),
            )
        } finally {
            store.close()
        }
    }

    @Test
    fun stickerAliasCandidateKeysPreferForStickerWithForUrlFallback() {
        val url = "https://gchat.qpic.cn/gchatpic_new/0/0-0-ABCDEF123456/0"
        val candidates = stickerAliasCandidateKeys(url)
        assertEquals(
            listOf(
                MediaCacheKey.forSticker(url),
                MediaCacheKey.forUrl(url),
            ),
            candidates,
        )
        assertTrue(stickerAliasCandidateKeys("   ").isEmpty())
    }

    @Test
    fun authoritativeCorrelationAndNonAliasingHelpersFollowIroncladRule() {
        val pendingId = "pending-aabbccddeeff-1001"
        val echoWithMatchingClientId = Message(
            id = "srv-1",
            roomId = roomId,
            senderId = selfUin,
            username = "我",
            content = "",
            timestamp = "19:10",
            time = 1_795_748_500_000L,
            isSelf = true,
            clientMsgId = pendingId,
        )
        val echoWithWrongClientId = echoWithMatchingClientId.copy(clientMsgId = "pending-other-999")
        val echoWithoutClientId = echoWithMatchingClientId.copy(clientMsgId = null)

        assertTrue(isAuthoritativelyCorrelatedPendingMatch(pendingId, echoWithMatchingClientId, null))
        assertFalse(isAuthoritativelyCorrelatedPendingMatch(pendingId, echoWithWrongClientId, "srv-1"))
        assertTrue(isAuthoritativelyCorrelatedPendingMatch(pendingId, echoWithoutClientId, "srv-1"))
        assertFalse(isAuthoritativelyCorrelatedPendingMatch(pendingId, echoWithoutClientId, "srv-other"))
        assertFalse(isAuthoritativelyCorrelatedPendingMatch(pendingId, echoWithoutClientId, null))

        assertFalse(shouldSkipMediaAliasingForPendingMatch(isAuthoritativelyCorrelated = true))
        assertTrue(shouldSkipMediaAliasingForPendingMatch(isAuthoritativelyCorrelated = false))
    }
}
