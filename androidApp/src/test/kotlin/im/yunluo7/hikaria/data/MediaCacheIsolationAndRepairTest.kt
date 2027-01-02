// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import com.sun.net.httpserver.HttpServer
import im.yunluo7.hikaria.shouldEvictCoilMemoryCacheKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class MediaCacheIsolationAndRepairTest {

    private class FakeMediaCacheIndexStore : MediaCacheIndexStore {
        private val entries = ConcurrentHashMap<String, MediaCacheEntry>()
        private val probes = ConcurrentHashMap<String, RemoteImageProbeInfo>()

        @Volatile
        var onDeleteHook: ((Collection<String>) -> Unit)? = null

        @Volatile
        var onUpsertHook: ((MediaCacheEntry) -> Unit)? = null

        val nonDerivedUrlQueryCount = AtomicInteger(0)
        val hasOtherPathQueryCount = AtomicInteger(0)

        fun seed(entry: MediaCacheEntry) {
            entries[entry.cacheKey] = entry
        }

        override fun upsertMediaEntry(entry: MediaCacheEntry) {
            onUpsertHook?.invoke(entry)
            entries[entry.cacheKey] = entry
        }

        override fun getMediaEntry(cacheKey: String): MediaCacheEntry? = entries[cacheKey]

        override fun getMediaEntryByUrl(url: String): MediaCacheEntry? =
            entries.values
                .filter { it.sourceUrl == url }
                .maxByOrNull { it.lastAccessedAt }

        override fun getNonDerivedMediaEntryByUrl(url: String): MediaCacheEntry? {
            nonDerivedUrlQueryCount.incrementAndGet()
            return entries.values
                .filter {
                    it.sourceUrl == url &&
                        !it.cacheKey.endsWith(":thumb720") &&
                        !it.cacheKey.endsWith(":vposter")
                }
                .maxByOrNull { it.lastAccessedAt }
        }

        override fun hasOtherMediaEntryForLocalPath(localPath: String, excludeCacheKey: String?): Boolean {
            hasOtherPathQueryCount.incrementAndGet()
            return entries.values.any { entry ->
                entry.localPath == localPath && (excludeCacheKey.isNullOrBlank() || entry.cacheKey != excludeCacheKey)
            }
        }

        override fun listMediaEntriesByLocalPath(localPath: String): List<MediaCacheEntry> =
            entries.values.filter { it.localPath == localPath }

        override fun touchMediaEntry(cacheKey: String, nowMs: Long) {
            entries.computeIfPresent(cacheKey) { _, current -> current.copy(lastAccessedAt = nowMs) }
        }

        override fun touchMediaEntriesBatch(touches: Map<String, Long>) {
            for ((key, ts) in touches) {
                touchMediaEntry(key, ts)
            }
        }

        override fun deleteMediaEntries(cacheKeys: Collection<String>) {
            onDeleteHook?.invoke(cacheKeys)
            for (k in cacheKeys) {
                entries.remove(k)
            }
        }

        override fun listAllMediaEntries(): List<MediaCacheEntry> = entries.values.toList()

        override fun listMediaEntriesByCategories(categories: Set<MediaCacheCategory>): List<MediaCacheEntry> =
            entries.values.filter { it.category in categories }

        override fun listMediaEntriesByRoom(
            roomId: Long,
            categories: Set<MediaCacheCategory>?,
        ): List<MediaCacheEntry> = entries.values.filter { entry ->
            entry.roomId == roomId && (categories.isNullOrEmpty() || entry.category in categories)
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

        override fun databaseStats(): DatabaseStats = DatabaseStats(dbBytes = 0L, messageCount = 0, roomCount = 0)
    }

    private fun pngBytes(tag: String, extraLength: Int = 0): ByteArray {
        val header = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        )
        val body = tag.toByteArray(Charsets.UTF_8)
        val pad = ByteArray(extraLength) { idx -> ((idx * 17 + 3) and 0xFF).toByte() }
        return header + body + pad
    }

    private fun createTempRoot(prefix: String): File =
        Files.createTempDirectory(prefix).toFile()

    @Test
    fun applyAliasEntryMovesPendingFileToOwnedPathAndIsolatesSubsequentReuseOfPendingKey() {
        val root = createTempRoot("hikaria_alias_iso_")
        val mediaRoot = File(root, "media_cache")
        val store = FakeMediaCacheIndexStore()
        val mgr = MediaCacheManager(
            store = store,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { false },
        )
        try {
            val imageABytes = pngBytes("purple-cat-A", extraLength = 64)
            val imageBBytes = pngBytes("quote-card-B", extraLength = 180)
            val pendingKey = "pending_img:pending-1001"
            val settledKeyA = "msg:10001:mA:fid_aaa"
            val urlA = "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=FILE_A&rkey=R1&spec=0"

            val pendingFileA = mgr.putBytes(
                cacheKey = pendingKey,
                roomId = 10001L,
                messageId = "pending-1001",
                category = MediaCacheCategory.STICKERS,
                bytes = imageABytes,
                suggestedName = null,
                mimeType = "image/png",
                sourceUrl = "",
            )
            assertNotNull(pendingFileA)
            val oldPendingEntry = store.getMediaEntry(pendingKey)!!
            assertTrue(MediaCacheKey.matchesOwnedLocalFileName(pendingKey, oldPendingEntry.localPath))

            val aliasedOk = mgr.aliasCachedEntry(
                fromKey = pendingKey,
                toKey = settledKeyA,
                roomId = 10001L,
                messageId = "mA",
                sourceUrl = urlA,
            )
            assertTrue(aliasedOk)

            val settledEntry = store.getMediaEntry(settledKeyA)
            assertNotNull(settledEntry)
            settledEntry!!
            assertNotEquals(oldPendingEntry.localPath, settledEntry.localPath)
            assertTrue(settledEntry.localPath.startsWith("stickers/"))
            assertTrue(settledEntry.localPath.endsWith(".png"))
            assertTrue(
                "Settled entry must own its disk filename",
                MediaCacheKey.matchesOwnedLocalFileName(settledKeyA, settledEntry.localPath),
            )
            assertNull("Pending key must be deleted from store", store.getMediaEntry(pendingKey))
            assertFalse("Pending key must be removed from memory", mgr.isCached(pendingKey))
            assertEquals(0, mgr.localPathRefCountForTest(oldPendingEntry.localPath))
            assertEquals(1, mgr.localPathRefCountForTest(settledEntry.localPath))
            assertFalse("Old pending disk file should be moved away", pendingFileA!!.exists())

            val settledFile = mgr.getCachedFile(settledKeyA, touchAccess = false)
            assertNotNull(settledFile)
            assertArrayEquals(imageABytes, settledFile!!.readBytes())

            // Reusing the exact same pendingKey after a simulated restart must NOT touch settledKeyA's bytes.
            val pendingFileB = mgr.putBytes(
                cacheKey = pendingKey,
                roomId = -99999L,
                messageId = "pending-1001",
                category = MediaCacheCategory.STICKERS,
                bytes = imageBBytes,
                suggestedName = null,
                mimeType = "image/png",
                sourceUrl = "",
            )
            assertNotNull(pendingFileB)
            assertArrayEquals(imageBBytes, pendingFileB!!.readBytes())
            assertArrayEquals(imageABytes, mgr.getCachedFile(settledKeyA, touchAccess = false)!!.readBytes())
        } finally {
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun applyAliasEntryCopyFallbackDeletesUnreferencedOldFileAndPreservesSharedOldFile() {
        val root = createTempRoot("hikaria_alias_fallback_")
        val mediaRoot = File(root, "media_cache")
        val store = FakeMediaCacheIndexStore()
        val mgr = MediaCacheManager(
            store = store,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { false },
        )
        try {
            // Force renameTo failure to verify copy-to-temp + rename fallback.
            mgr.renameFileForMove = { _, _ -> false }

            val bytesA = pngBytes("fallback-A", extraLength = 32)
            val pendingKey1 = "pending_img:pending-2001"
            val settledKey1 = "msg:10:m1:fid_1"
            val srcFile1 = mgr.putBytes(
                cacheKey = pendingKey1,
                roomId = 10L,
                messageId = "pending-2001",
                category = MediaCacheCategory.PHOTOS,
                bytes = bytesA,
                suggestedName = "photo.png",
                mimeType = "image/png",
            )!!
            val oldPath1 = store.getMediaEntry(pendingKey1)!!.localPath

            assertTrue(mgr.aliasCachedEntry(pendingKey1, settledKey1, 10L, "m1", "https://example.com/1.png"))
            val settled1 = store.getMediaEntry(settledKey1)!!
            assertTrue(MediaCacheKey.matchesOwnedLocalFileName(settledKey1, settled1.localPath))
            assertTrue(settled1.localPath.endsWith(".png"))
            assertFalse("Unreferenced old file must be deleted after copy fallback", srcFile1.exists())
            assertArrayEquals(bytesA, mgr.resolveLocalFile(settled1.localPath).readBytes())
            assertEquals(0, mgr.localPathRefCountForTest(oldPath1))

            // Now test when another live entry still shares the old pending path: old file MUST survive.
            val bytesShared = pngBytes("shared-B", extraLength = 48)
            val pendingKey2 = "pending_img:pending-2002"
            val otherKey = "msg:20:mOther:fid_other"
            val settledKey2 = "msg:20:m2:fid_2"
            val srcFile2 = mgr.putBytes(
                cacheKey = pendingKey2,
                roomId = 20L,
                messageId = "pending-2002",
                category = MediaCacheCategory.STICKERS,
                bytes = bytesShared,
                suggestedName = null,
                mimeType = "image/png",
            )!!
            val sharedOldPath = store.getMediaEntry(pendingKey2)!!.localPath
            store.seed(
                MediaCacheEntry(
                    cacheKey = otherKey,
                    roomId = 20L,
                    messageId = "mOther",
                    category = MediaCacheCategory.STICKERS,
                    localPath = sharedOldPath,
                    fileName = "other.png",
                    mimeType = "image/png",
                    sourceUrl = "https://example.com/other.png",
                    sizeBytes = bytesShared.size.toLong(),
                    createdAt = 100L,
                    lastAccessedAt = 100L,
                ),
            )
            // Load index so memory refCount also tracks otherKey.
            mgr.warmIndexBlockingIfCurrent()
            assertEquals(2, mgr.localPathRefCountForTest(sharedOldPath))

            assertTrue(mgr.aliasCachedEntry(pendingKey2, settledKey2, 20L, "m2", "https://example.com/2.png"))
            val settled2 = store.getMediaEntry(settledKey2)!!
            assertNotEquals(sharedOldPath, settled2.localPath)
            assertTrue(MediaCacheKey.matchesOwnedLocalFileName(settledKey2, settled2.localPath))
            assertTrue("Shared source file must NOT be deleted while otherKey references it", srcFile2.exists())
            assertEquals(1, mgr.localPathRefCountForTest(sharedOldPath))
            assertEquals(1, mgr.localPathRefCountForTest(settled2.localPath))
            assertArrayEquals(bytesShared, srcFile2.readBytes())
            assertArrayEquals(bytesShared, mgr.resolveLocalFile(settled2.localPath).readBytes())
        } finally {
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun putBytesAndPutFileAvoidOverwritingPathReferencedByAnotherKeyAndInvalidateDerivedThumb() {
        val root = createTempRoot("hikaria_collision_")
        val mediaRoot = File(root, "media_cache")
        val store = FakeMediaCacheIndexStore()
        val mgr = MediaCacheManager(
            store = store,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { false },
        )
        try {
            // Simulate an unloaded DB where an existing settled row still points at pendingKey's deterministic filename.
            val pendingKey = "pending_img:pending-1001"
            val collidingFileName = MediaCacheKey.buildLocalFileName(pendingKey, null, "image/png", "")
            val collidingRelPath = "stickers/$collidingFileName"
            val existingDiskFile = File(mediaRoot, collidingRelPath).apply {
                parentFile?.mkdirs()
                writeBytes(pngBytes("victim-A", extraLength = 20))
            }
            val victimBytes = existingDiskFile.readBytes()
            val victimKey = "msg:100:mVictim:fid_v"
            store.seed(
                MediaCacheEntry(
                    cacheKey = victimKey,
                    roomId = 100L,
                    messageId = "mVictim",
                    category = MediaCacheCategory.STICKERS,
                    localPath = collidingRelPath,
                    fileName = collidingFileName,
                    mimeType = "image/png",
                    sourceUrl = "https://example.com/victim.png",
                    sizeBytes = victimBytes.size.toLong(),
                    createdAt = 1000L,
                    lastAccessedAt = 1000L,
                ),
            )
            assertFalse("Index should still be unloaded", mgr.isIndexLoadedForTest())

            val newBytes = pngBytes("new-B", extraLength = 90)
            val writtenByPutBytes = mgr.putBytes(
                cacheKey = pendingKey,
                roomId = 200L,
                messageId = "pending-1001",
                category = MediaCacheCategory.STICKERS,
                bytes = newBytes,
                suggestedName = null,
                mimeType = "image/png",
            )
            assertNotNull(writtenByPutBytes)
            assertTrue("Unloaded store collision helper must be queried", store.hasOtherPathQueryCount.get() > 0)
            val newEntry = store.getMediaEntry(pendingKey)!!
            assertNotEquals("Must allocate a distinct path instead of clobbering victim", collidingRelPath, newEntry.localPath)
            assertTrue(MediaCacheKey.matchesOwnedLocalFileName(pendingKey, newEntry.localPath))
            assertArrayEquals("Victim disk file must remain untouched", victimBytes, existingDiskFile.readBytes())
            assertArrayEquals(newBytes, writtenByPutBytes!!.readBytes())

            // Now test putFile collision safety with indexLoaded == true + derived :thumb720 invalidation.
            mgr.warmIndexBlockingIfCurrent()
            val baseKey = "msg:300:mBase:fid_b"
            val thumbKey = MediaCacheKey.thumbnailKeyFor(baseKey)
            val baseTargetName = MediaCacheKey.buildLocalFileName(baseKey, "clip.png", "image/png", "")
            val baseTargetRel = "photos/$baseTargetName"
            val otherHolderFile = File(mediaRoot, baseTargetRel).apply {
                parentFile?.mkdirs()
                writeBytes(pngBytes("other-holder", extraLength = 15))
            }
            val otherHolderBytes = otherHolderFile.readBytes()
            val otherHolderKey = "msg:300:mOtherHolder:fid_oh"
            store.seed(
                MediaCacheEntry(
                    cacheKey = otherHolderKey,
                    roomId = 300L,
                    messageId = "mOtherHolder",
                    category = MediaCacheCategory.PHOTOS,
                    localPath = baseTargetRel,
                    fileName = "clip.png",
                    mimeType = "image/png",
                    sourceUrl = "https://example.com/other_holder.png",
                    sizeBytes = otherHolderBytes.size.toLong(),
                    createdAt = 1000L,
                    lastAccessedAt = 1000L,
                ),
            )
            // Reload so memory index sees otherHolderKey.
            mgr.unloadIndexForBackground()
            mgr.warmIndexBlockingIfCurrent()

            val staleThumbFile = mgr.putBytes(
                cacheKey = thumbKey,
                roomId = 300L,
                messageId = "mBase",
                category = MediaCacheCategory.PHOTOS,
                bytes = pngBytes("stale-thumb", extraLength = 10),
                suggestedName = null,
                mimeType = "image/png",
                sourceUrl = "https://example.com/base_thumb.png",
            )!!
            assertTrue(staleThumbFile.exists())
            assertTrue(mgr.isCached(thumbKey))

            val sourceUploadFile = File(root, "upload_src.png").apply {
                writeBytes(pngBytes("fresh-original-file", extraLength = 120))
            }
            val writtenByPutFile = mgr.putFile(
                cacheKey = baseKey,
                roomId = 300L,
                messageId = "mBase",
                category = MediaCacheCategory.PHOTOS,
                sourceFile = sourceUploadFile,
                suggestedName = "clip.png",
                mimeType = "image/png",
                sourceUrl = "https://example.com/base.png",
            )!!

            val baseEntry = store.getMediaEntry(baseKey)!!
            assertNotEquals(baseTargetRel, baseEntry.localPath)
            assertTrue(MediaCacheKey.matchesOwnedLocalFileName(baseKey, baseEntry.localPath))
            assertArrayEquals("Colliding holder file must remain untouched", otherHolderBytes, otherHolderFile.readBytes())
            assertArrayEquals(sourceUploadFile.readBytes(), writtenByPutFile.readBytes())
            assertFalse("Derived :thumb720 must be invalidated when base key is written", mgr.isCached(thumbKey))
            assertNull("Derived :thumb720 must be deleted from store", store.getMediaEntry(thumbKey))
            assertFalse("Unreferenced stale thumb file must be deleted", staleThumbFile.exists())
        } finally {
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun executeDownloadAvoidsCollisionAndInvalidatesPreExistingThumbnail() = runBlocking {
        val root = createTempRoot("hikaria_dl_collision_")
        val mediaRoot = File(root, "media_cache")
        val store = FakeMediaCacheIndexStore()
        val mgr = MediaCacheManager(
            store = store,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { false },
        )
        val payloadBytes = pngBytes("downloaded-fresh", extraLength = 256)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/fresh.png") { ex ->
            ex.responseHeaders.add("Content-Type", "image/png")
            ex.sendResponseHeaders(200, payloadBytes.size.toLong())
            ex.responseBody.use { it.write(payloadBytes) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/fresh.png"
            val targetKey = "msg:500:mDl:fid_dl"
            val thumbKey = MediaCacheKey.thumbnailKeyFor(targetKey)

            // Seed another key occupying targetKey's natural localPath.
            val collidingName = MediaCacheKey.buildLocalFileName(targetKey, null, "image/png", url)
            val collidingRel = "photos/$collidingName"
            val protectedBytes = pngBytes("protected-other", extraLength = 40)
            val protectedFile = File(mediaRoot, collidingRel).apply {
                parentFile?.mkdirs()
                writeBytes(protectedBytes)
            }
            store.seed(
                MediaCacheEntry(
                    cacheKey = "msg:500:mProtected:fid_p",
                    roomId = 500L,
                    messageId = "mProtected",
                    category = MediaCacheCategory.PHOTOS,
                    localPath = collidingRel,
                    fileName = collidingName,
                    mimeType = "image/png",
                    sourceUrl = "https://example.com/protected.png",
                    sizeBytes = protectedBytes.size.toLong(),
                    createdAt = 1000L,
                    lastAccessedAt = 1000L,
                ),
            )

            // Seed a stale derived thumbnail for targetKey.
            val staleThumb = mgr.putBytes(
                cacheKey = thumbKey,
                roomId = 500L,
                messageId = "mDl",
                category = MediaCacheCategory.PHOTOS,
                bytes = pngBytes("stale-dl-thumb", extraLength = 12),
                suggestedName = null,
                mimeType = "image/png",
                sourceUrl = "https://example.com/stale_thumb.png",
            )!!
            assertTrue(staleThumb.exists())

            val result = mgr.downloadAndCache(
                cacheKey = targetKey,
                roomId = 500L,
                messageId = "mDl",
                category = MediaCacheCategory.PHOTOS,
                url = url,
                suggestedName = null,
                mimeType = "image/png",
            )
            assertTrue("Download should succeed: ${result.exceptionOrNull()}", result.isSuccess)
            val downloadedFile = result.getOrThrow()
            val entry = store.getMediaEntry(targetKey)!!
            assertNotEquals(collidingRel, entry.localPath)
            assertTrue(MediaCacheKey.matchesOwnedLocalFileName(targetKey, entry.localPath))
            assertArrayEquals(payloadBytes, downloadedFile.readBytes())
            assertArrayEquals("Protected file must not be overwritten", protectedBytes, protectedFile.readBytes())
            assertNull("Stale :thumb720 must be invalidated", store.getMediaEntry(thumbKey))
            assertFalse(staleThumb.exists())
        } finally {
            server.stop(0)
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun getCachedFileSelfHealsSizeBytesMismatchWhilePreservingValidSharedFile() {
        val root = createTempRoot("hikaria_size_heal_")
        val mediaRoot = File(root, "media_cache")
        val store = FakeMediaCacheIndexStore()
        val mgr = MediaCacheManager(
            store = store,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { false },
        )
        try {
            val bytesB = pngBytes("actual-B-on-disk", extraLength = 200)
            val sharedRel = "stickers/legacy_pending_hash.png"
            val sharedFile = File(mediaRoot, sharedRel).apply {
                parentFile?.mkdirs()
                writeBytes(bytesB)
            }
            val keyA = "msg:1:mA:fid_a"
            val keyB = "msg:2:mB:fid_b"
            store.seed(
                MediaCacheEntry(
                    cacheKey = keyA,
                    roomId = 1L,
                    messageId = "mA",
                    category = MediaCacheCategory.STICKERS,
                    localPath = sharedRel,
                    fileName = "a.png",
                    mimeType = "image/png",
                    sourceUrl = "https://example.com/a.png",
                    sizeBytes = 64L, // Mismatches actual disk length!
                    createdAt = 1000L,
                    lastAccessedAt = 1000L,
                ),
            )
            store.seed(
                MediaCacheEntry(
                    cacheKey = keyB,
                    roomId = 2L,
                    messageId = "mB",
                    category = MediaCacheCategory.STICKERS,
                    localPath = sharedRel,
                    fileName = "b.png",
                    mimeType = "image/png",
                    sourceUrl = "https://example.com/b.png",
                    sizeBytes = bytesB.size.toLong(), // Matches actual disk length!
                    createdAt = 2000L,
                    lastAccessedAt = 2000L,
                ),
            )

            // Verify keyB first (warms verifiedFilePaths with bytesB.size); keyA MUST STILL detect mismatch!
            val fileForB = mgr.getCachedFile(keyB, touchAccess = false)
            assertNotNull(fileForB)
            assertEquals(sharedFile.absolutePath, fileForB!!.absolutePath)

            val fileForA = mgr.getCachedFile(keyA, touchAccess = false)
            assertNull("Size-mismatched entry must self-heal and return null", fileForA)
            mgr.drainPendingDbWrites()
            assertNull("Stale keyA must be deleted from store", store.getMediaEntry(keyA))
            assertFalse("Stale keyA must be untracked from memory", mgr.isCached(keyA))
            assertTrue("Shared file must stay on disk because live keyB matches its size", sharedFile.exists())
            assertNotNull("Live keyB must continue resolving cleanly", mgr.getCachedFile(keyB, touchAccess = false))

            // Now test a standalone mismatched entry with NO other matching live entry: disk file MUST be deleted.
            val loneRel = "stickers/lone_corrupt.png"
            val loneFile = File(mediaRoot, loneRel).apply {
                parentFile?.mkdirs()
                writeBytes(pngBytes("corrupt-payload", extraLength = 150))
            }
            val loneKey = "msg:3:mLone:fid_lone"
            store.seed(
                MediaCacheEntry(
                    cacheKey = loneKey,
                    roomId = 3L,
                    messageId = "mLone",
                    category = MediaCacheCategory.STICKERS,
                    localPath = loneRel,
                    fileName = "lone.png",
                    mimeType = "image/png",
                    sourceUrl = "https://example.com/lone.png",
                    sizeBytes = 42L,
                    createdAt = 3000L,
                    lastAccessedAt = 3000L,
                ),
            )
            assertNull(mgr.getCachedFile(loneKey, touchAccess = false))
            mgr.drainPendingDbWrites()
            assertNull(store.getMediaEntry(loneKey))
            assertFalse("Corrupt disk file with no matching live entry must be deleted", loneFile.exists())
        } finally {
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun pendingDeletedKeysPreventsResurrectionAcrossUnloadAndDrainPersistsOnUnloadAndClose() {
        val root = createTempRoot("hikaria_tombstone_")
        val mediaRoot = File(root, "media_cache")
        val store = FakeMediaCacheIndexStore()
        val mgr = MediaCacheManager(
            store = store,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { false },
        )
        try {
            val pendingKey = "pending_img:pending-9001"
            val settledKey = "msg:99:m99:fid_99"
            val url = "https://example.com/99.png"
            mgr.putBytes(
                cacheKey = pendingKey,
                roomId = 99L,
                messageId = "pending-9001",
                category = MediaCacheCategory.STICKERS,
                bytes = pngBytes("tombstone-img", extraLength = 30),
                suggestedName = null,
                mimeType = "image/png",
            )

            // Block async deleteMediaEntries so it stays in flight across unloadIndexForBackground + ensureIndexLoaded.
            val deleteStarted = CountDownLatch(1)
            val allowDeleteFinish = CountDownLatch(1)
            store.onDeleteHook = { keys ->
                if (pendingKey in keys) {
                    deleteStarted.countDown()
                    allowDeleteFinish.await(5, TimeUnit.SECONDS)
                }
            }

            assertTrue(mgr.aliasCachedEntryInMemory(pendingKey, settledKey, 99L, "m99", url))
            assertTrue("Async DB delete should have started", deleteStarted.await(3, TimeUnit.SECONDS))
            assertEquals(1, mgr.pendingDeletedKeysSizeForTest())

            // Simulate Tier-2 background unload while async delete is still blocked.
            mgr.dbDrainTimeoutMsForTest = 40L
            mgr.unloadIndexForBackground()
            assertFalse(mgr.isIndexLoadedForTest())
            assertEquals("pendingDeletedKeys must survive unloadIndexForBackground", 1, mgr.pendingDeletedKeysSizeForTest())

            // Reload full index from store BEFORE the blocked delete removes pendingKey from store!
            assertNotNull("Store still has pendingKey while delete is blocked", store.getMediaEntry(pendingKey))
            mgr.warmIndexBlockingIfCurrent()
            assertTrue(mgr.isIndexLoadedForTest())
            assertFalse("Tombstoned pendingKey must NOT be resurrected by ensureIndexLoaded", mgr.isCached(pendingKey))
            assertNull(mgr.getCachedEntry(pendingKey))
            assertNull(mgr.getCachedFile(pendingKey, touchAccess = false))
            assertNotNull("Settled entry must be loaded and valid", mgr.getCachedFile(settledKey, touchAccess = false))

            // Let async delete complete and verify clean tombstone release.
            allowDeleteFinish.countDown()
            mgr.dbDrainTimeoutMsForTest = 3_000L
            mgr.drainPendingDbWrites()
            assertNull("Pending key must now be deleted from store", store.getMediaEntry(pendingKey))
            assertEquals(0, mgr.pendingDeletedKeysSizeForTest())

            // Verify close() drains pending async DB writes cleanly instead of cancelling them mid-flight.
            val pendingKey2 = "pending_img:pending-9002"
            val settledKey2 = "msg:99:m100:fid_100"
            mgr.putBytes(
                cacheKey = pendingKey2,
                roomId = 99L,
                messageId = "pending-9002",
                category = MediaCacheCategory.STICKERS,
                bytes = pngBytes("close-drain-img", extraLength = 24),
                suggestedName = null,
                mimeType = "image/png",
            )
            val delayedWriteExecuted = AtomicBoolean(false)
            store.onDeleteHook = { keys ->
                if (pendingKey2 in keys) {
                    Thread.sleep(60L)
                    delayedWriteExecuted.set(true)
                }
            }
            assertTrue(mgr.aliasCachedEntryInMemory(pendingKey2, settledKey2, 99L, "m100", "https://example.com/100.png"))
            mgr.close()
            assertTrue("close() must drain queued DB delete before cancelling scope", delayedWriteExecuted.get())
            assertNull(store.getMediaEntry(pendingKey2))
            assertNotNull(store.getMediaEntry(settledKey2))
        } finally {
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun getCachedOriginalFileByUrlQueriesNonDerivedStoreEntryWhenIndexNotLoaded() {
        val root = createTempRoot("hikaria_nonderived_")
        val mediaRoot = File(root, "media_cache")
        val store = FakeMediaCacheIndexStore()
        val mgr = MediaCacheManager(
            store = store,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { false },
        )
        try {
            val url = "https://example.com/shared_photo.jpg"
            val origBytes = pngBytes("original-full", extraLength = 100)
            val thumbBytes = pngBytes("thumb-720", extraLength = 20)
            val posterBytes = pngBytes("poster-frame", extraLength = 10)

            val origFile = File(mediaRoot, "photos/orig.png").apply {
                parentFile?.mkdirs()
                writeBytes(origBytes)
            }
            File(mediaRoot, "photos/thumb.png").writeBytes(thumbBytes)
            File(mediaRoot, "videos/poster.png").apply {
                parentFile?.mkdirs()
                writeBytes(posterBytes)
            }

            store.seed(
                MediaCacheEntry(
                    cacheKey = "msg:1:m1:ord_0",
                    roomId = 1L,
                    messageId = "m1",
                    category = MediaCacheCategory.PHOTOS,
                    localPath = "photos/orig.png",
                    fileName = "orig.png",
                    mimeType = "image/png",
                    sourceUrl = url,
                    sizeBytes = origBytes.size.toLong(),
                    createdAt = 1000L,
                    lastAccessedAt = 1000L,
                ),
            )
            // Derived entries have NEWER lastAccessedAt so legacy getMediaEntryByUrl would pick them first!
            store.seed(
                MediaCacheEntry(
                    cacheKey = "msg:1:m1:ord_0:thumb720",
                    roomId = 1L,
                    messageId = "m1",
                    category = MediaCacheCategory.PHOTOS,
                    localPath = "photos/thumb.png",
                    fileName = "thumb.png",
                    mimeType = "image/png",
                    sourceUrl = url,
                    sizeBytes = thumbBytes.size.toLong(),
                    createdAt = 2000L,
                    lastAccessedAt = 9000L,
                ),
            )
            store.seed(
                MediaCacheEntry(
                    cacheKey = "msg:1:m1:ord_0:vposter",
                    roomId = 1L,
                    messageId = "m1",
                    category = MediaCacheCategory.VIDEOS,
                    localPath = "videos/poster.png",
                    fileName = "poster.png",
                    mimeType = "image/png",
                    sourceUrl = url,
                    sizeBytes = posterBytes.size.toLong(),
                    createdAt = 3000L,
                    lastAccessedAt = 9500L,
                ),
            )

            assertFalse(mgr.isIndexLoadedForTest())
            val resolved = mgr.getCachedOriginalFile(cacheKey = null, url = url, touchAccess = false)
            assertNotNull("Must resolve non-derived original even when derived rows are newer", resolved)
            assertEquals(origFile.absolutePath, resolved!!.absolutePath)
            assertTrue(store.nonDerivedUrlQueryCount.get() >= 1)

            // Verify SQL constant filters out both derived suffixes.
            assertTrue(LocalCacheStore.SQL_GET_NON_DERIVED_MEDIA_BY_URL.contains("NOT LIKE '%:thumb720'"))
            assertTrue(LocalCacheStore.SQL_GET_NON_DERIVED_MEDIA_BY_URL.contains("NOT LIKE '%:vposter'"))
        } finally {
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun v9RepairMigrationCleansOrphansSizeMismatchesPoisonedAndUnownedHttpMessagesWhilePreservingValidRows() {
        assertEquals(9, LocalCacheStore.DB_VERSION)

        val root = createTempRoot("hikaria_v9_repair_")
        val mediaRoot = File(root, "media_cache").apply { mkdirs() }
        try {
            fun writeDisk(relPath: String, content: ByteArray): File =
                File(mediaRoot, relPath).apply {
                    parentFile?.mkdirs()
                    writeBytes(content)
                }

            // (a) Orphaned pending_* rows
            val orphanPendingKey = "pending_img:pending-1001"
            val orphanPendingPath = "stickers/${MediaCacheKey.buildLocalFileName(orphanPendingKey, null, "image/png", "")}"
            val orphanPendingBytes = pngBytes("orphan-pending", extraLength = 10)
            val orphanPendingFile = writeDisk(orphanPendingPath, orphanPendingBytes)

            val orphanPendingPosterKey = "pending_video:pending-1002:vposter"
            val orphanPendingPosterPath = "videos/${MediaCacheKey.buildLocalFileName(orphanPendingPosterKey, null, "image/jpeg", "")}"
            val orphanPendingPosterBytes = pngBytes("orphan-poster", extraLength = 12)
            val orphanPendingPosterFile = writeDisk(orphanPendingPosterPath, orphanPendingPosterBytes)

            // (b) Missing file & sizeBytes mismatch rows
            val missingKey = "msg:1:mMissing:ord_0"
            val missingPath = "photos/${MediaCacheKey.buildLocalFileName(missingKey, null, "image/png", "")}"

            val sizeMismatchKey = "msg:1:mSizeBad:ord_0"
            val sizeMismatchPath = "photos/${MediaCacheKey.buildLocalFileName(sizeMismatchKey, null, "image/png", "")}"
            val sizeMismatchFile = writeDisk(sizeMismatchPath, pngBytes("wrong-size-on-disk", extraLength = 100))

            // (c)+(d) Same-size Bug 1 collision on unowned pending_img path
            val bug1UnownedPath = "stickers/${MediaCacheKey.buildLocalFileName("pending_img:pending-1005", null, "image/png", "")}"
            val bug1Bytes = pngBytes("same-size-bug1", extraLength = 40)
            val bug1File = writeDisk(bug1UnownedPath, bug1Bytes)
            val bug1KeyA = "msg:10:mBug1A:fid_1a"
            val bug1KeyB = "msg:20:mBug1B:fid_1b"

            // (d) Single-row Bug 2 mis-alias: HTTP-backed msg:* pointing at unowned pending_img file with matching size
            val bug2UnownedPath = "stickers/${MediaCacheKey.buildLocalFileName("pending_img:pending-1006", null, "image/png", "")}"
            val bug2Bytes = pngBytes("single-row-bug2", extraLength = 50)
            val bug2File = writeDisk(bug2UnownedPath, bug2Bytes)
            val bug2Key = "msg:10:mBug2:fid_2a"

            // (d) Unowned HTTP-backed video + its unowned :vposter (empty sourceUrl)
            val poisonedVidKey = "msg:10:mVidBad:fid_vbad"
            val poisonedVidPosterKey = MediaCacheKey.videoPosterKeyFor(poisonedVidKey)
            val poisonedVidPath = "videos/${MediaCacheKey.buildLocalFileName("pending_video:pending-1007", null, "video/mp4", "")}"
            val poisonedVidPosterPath = "videos/${MediaCacheKey.buildLocalFileName("pending_video:pending-1007:vposter", null, "image/jpeg", "")}"
            val poisonedVidBytes = pngBytes("poison-vid", extraLength = 70)
            val poisonedVidPosterBytes = pngBytes("poison-vid-poster", extraLength = 14)
            val poisonedVidFile = writeDisk(poisonedVidPath, poisonedVidBytes)
            val poisonedVidPosterFile = writeDisk(poisonedVidPosterPath, poisonedVidPosterBytes)

            // Valid owned row -> MUST survive
            val goodOwnedKey = "msg:10:mGood:fid_good"
            val goodOwnedPath = "photos/${MediaCacheKey.buildLocalFileName(goodOwnedKey, null, "image/png", "")}"
            val goodOwnedBytes = pngBytes("legit-owned", extraLength = 35)
            val goodOwnedFile = writeDisk(goodOwnedPath, goodOwnedBytes)

            // Valid owned cross-message dedup pair (same canonical QQ fileid, matching size) -> BOTH MUST survive
            val dedupOwnerKey = "msg:10:mDedup1:fid_d1"
            val dedupAliasKey = "msg:20:mDedup2:fid_d2"
            val dedupPath = "photos/${MediaCacheKey.buildLocalFileName(dedupOwnerKey, null, "image/png", "")}"
            val dedupBytes = pngBytes("legit-dedup", extraLength = 45)
            val dedupFile = writeDisk(dedupPath, dedupBytes)

            // Local-only non-HTTP msg:* sharing path with an orphaned pending key -> pending deleted, local msg & file survive!
            val sharedPendingKey = "pending_img:pending-1009"
            val localOnlyMsgKey = "msg:10:mLocalOnly:ord_0"
            val localOnlyPath = "photos/${MediaCacheKey.buildLocalFileName(sharedPendingKey, null, "image/png", "")}"
            val localOnlyBytes = pngBytes("local-inline-only", extraLength = 25)
            val localOnlyFile = writeDisk(localOnlyPath, localOnlyBytes)

            // Valid avatar & sticker rows -> MUST survive
            val avatarKey = MediaCacheKey.forAvatar(12345L, "https://q1.qlogo.cn/g?b=qq&nk=12345&s=640")
            val avatarPath = "avatars/${MediaCacheKey.buildLocalFileName(avatarKey, null, "image/jpeg", "")}"
            val avatarBytes = pngBytes("avatar-ok", extraLength = 18)
            val avatarFile = writeDisk(avatarPath, avatarBytes)

            val entries = listOf(
                entry(orphanPendingKey, MediaCacheCategory.STICKERS, orphanPendingPath, "", orphanPendingBytes.size.toLong()),
                entry(orphanPendingPosterKey, MediaCacheCategory.VIDEOS, orphanPendingPosterPath, "", orphanPendingPosterBytes.size.toLong()),
                entry(missingKey, MediaCacheCategory.PHOTOS, missingPath, "https://example.com/missing.png", 100L),
                entry(sizeMismatchKey, MediaCacheCategory.PHOTOS, sizeMismatchPath, "https://example.com/sizebad.png", 16L),
                entry(
                    bug1KeyA,
                    MediaCacheCategory.STICKERS,
                    bug1UnownedPath,
                    "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=BUG1_A&rkey=R1&spec=0",
                    bug1Bytes.size.toLong(),
                ),
                entry(
                    bug1KeyB,
                    MediaCacheCategory.STICKERS,
                    bug1UnownedPath,
                    "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=BUG1_B&rkey=R2&spec=0",
                    bug1Bytes.size.toLong(),
                ),
                entry(
                    bug2Key,
                    MediaCacheCategory.STICKERS,
                    bug2UnownedPath,
                    "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=BUG2_A&rkey=R3&spec=0",
                    bug2Bytes.size.toLong(),
                ),
                entry(
                    poisonedVidKey,
                    MediaCacheCategory.VIDEOS,
                    poisonedVidPath,
                    "https://multimedia.nt.qq.com.cn/download?appid=1415&fileid=VID_BAD&rkey=RV",
                    poisonedVidBytes.size.toLong(),
                ),
                entry(
                    poisonedVidPosterKey,
                    MediaCacheCategory.VIDEOS,
                    poisonedVidPosterPath,
                    "",
                    poisonedVidPosterBytes.size.toLong(),
                ),
                entry(
                    goodOwnedKey,
                    MediaCacheCategory.PHOTOS,
                    goodOwnedPath,
                    "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=GOOD_1&rkey=RG&spec=0",
                    goodOwnedBytes.size.toLong(),
                ),
                entry(
                    dedupOwnerKey,
                    MediaCacheCategory.PHOTOS,
                    dedupPath,
                    "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=DEDUP_SAME&rkey=RD1&spec=0",
                    dedupBytes.size.toLong(),
                ),
                entry(
                    dedupAliasKey,
                    MediaCacheCategory.PHOTOS,
                    dedupPath,
                    "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=DEDUP_SAME&rkey=RD2&spec=0",
                    dedupBytes.size.toLong(),
                ),
                entry(sharedPendingKey, MediaCacheCategory.PHOTOS, localOnlyPath, "", localOnlyBytes.size.toLong()),
                entry(localOnlyMsgKey, MediaCacheCategory.PHOTOS, localOnlyPath, "", localOnlyBytes.size.toLong()),
                entry(avatarKey, MediaCacheCategory.AVATARS, avatarPath, "https://q1.qlogo.cn/g?b=qq&nk=12345&s=640", avatarBytes.size.toLong()),
            )

            val plan = LocalCacheStore.planMediaCacheV9Repair(entries, mediaRoot)
            val expectedDeletedKeys = setOf(
                orphanPendingKey,
                orphanPendingPosterKey,
                missingKey,
                sizeMismatchKey,
                bug1KeyA,
                bug1KeyB,
                bug2Key,
                poisonedVidKey,
                poisonedVidPosterKey,
                sharedPendingKey,
            )
            assertEquals(expectedDeletedKeys, plan.keysToDelete)
            assertFalse("Local-only non-HTTP row must not be deleted", localOnlyMsgKey in plan.keysToDelete)
            assertFalse("Owned row must not be deleted", goodOwnedKey in plan.keysToDelete)
            assertFalse("Dedup owner must not be deleted", dedupOwnerKey in plan.keysToDelete)
            assertFalse("Dedup alias with owned owner must not be deleted", dedupAliasKey in plan.keysToDelete)
            assertFalse("Avatar row must not be deleted", avatarKey in plan.keysToDelete)

            // Shared path still referenced by surviving localOnlyMsgKey MUST NOT be scheduled for disk deletion.
            assertFalse(localOnlyPath in plan.unreferencedPathsToDelete)

            val deletedCount = LocalCacheStore.deleteUnreferencedRepairFiles(mediaRoot, plan.unreferencedPathsToDelete)
            assertEquals(7, deletedCount)

            assertFalse(orphanPendingFile.exists())
            assertFalse(orphanPendingPosterFile.exists())
            assertFalse(sizeMismatchFile.exists())
            assertFalse(bug1File.exists())
            assertFalse(bug2File.exists())
            assertFalse(poisonedVidFile.exists())
            assertFalse(poisonedVidPosterFile.exists())

            assertTrue(goodOwnedFile.exists())
            assertTrue(dedupFile.exists())
            assertTrue(localOnlyFile.exists())
            assertTrue(avatarFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun onCacheKeysInvalidatedFiresOnInvalidateDerivedThumbAndSizeMismatchSelfHealing() {
        val root = createTempRoot("hikaria_inval_cb_")
        val mediaRoot = File(root, "media_cache")
        val store = FakeMediaCacheIndexStore()
        val invalidated = CopyOnWriteArrayList<Set<String>>()
        val mgr = MediaCacheManager(
            store = store,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { false },
            onCacheKeysInvalidated = { keys -> invalidated.add(keys) },
        )
        try {
            // 1. Direct invalidateCacheEntry fires callback.
            val directKey = "msg:1:mDirect:fid_1"
            mgr.putBytes(
                cacheKey = directKey,
                roomId = 1L,
                messageId = "mDirect",
                category = MediaCacheCategory.PHOTOS,
                bytes = pngBytes("direct-img", extraLength = 20),
                suggestedName = null,
                mimeType = "image/png",
            )
            mgr.invalidateCacheEntry(directKey)
            assertTrue(
                "invalidateCacheEntry must notify onCacheKeysInvalidated",
                invalidated.any { directKey in it },
            )

            // 2. Writing a base key invalidates derived :thumb720 and fires callback for thumbKey.
            invalidated.clear()
            val baseKey = "msg:1:mBase:fid_2"
            val thumbKey = MediaCacheKey.thumbnailKeyFor(baseKey)
            mgr.putBytes(
                cacheKey = thumbKey,
                roomId = 1L,
                messageId = "mBase",
                category = MediaCacheCategory.PHOTOS,
                bytes = pngBytes("stale-thumb", extraLength = 12),
                suggestedName = null,
                mimeType = "image/png",
            )
            mgr.putBytes(
                cacheKey = baseKey,
                roomId = 1L,
                messageId = "mBase",
                category = MediaCacheCategory.PHOTOS,
                bytes = pngBytes("fresh-original", extraLength = 80),
                suggestedName = null,
                mimeType = "image/png",
            )
            assertTrue(
                "Derived :thumb720 invalidation must notify onCacheKeysInvalidated",
                invalidated.any { thumbKey in it },
            )

            // 3. getCachedFile size-mismatch self-healing fires callback.
            invalidated.clear()
            val corruptKey = "msg:1:mCorrupt:fid_3"
            val corruptRel = "stickers/corrupt_self_heal.png"
            File(mediaRoot, corruptRel).apply {
                parentFile?.mkdirs()
                writeBytes(pngBytes("actual-longer-bytes", extraLength = 160))
            }
            store.seed(
                MediaCacheEntry(
                    cacheKey = corruptKey,
                    roomId = 1L,
                    messageId = "mCorrupt",
                    category = MediaCacheCategory.STICKERS,
                    localPath = corruptRel,
                    fileName = "corrupt.png",
                    mimeType = "image/png",
                    sourceUrl = "https://example.com/corrupt.png",
                    sizeBytes = 32L,
                    createdAt = 1_000L,
                    lastAccessedAt = 1_000L,
                ),
            )
            assertNull(mgr.getCachedFile(corruptKey, touchAccess = false))
            assertTrue(
                "getCachedFile size-mismatch self-healing must notify onCacheKeysInvalidated",
                invalidated.any { corruptKey in it },
            )

            // 4. Coil MemoryCache key eviction matcher covers exact, :thumb720, :gifcap*, :vposter, avatar @-keys,
            // and never false-matches keys without separator.
            val targetSet = setOf("msg:1:mBase:fid_2", "avatar:12345")
            assertTrue(shouldEvictCoilMemoryCacheKey("msg:1:mBase:fid_2", targetSet))
            assertTrue(shouldEvictCoilMemoryCacheKey("msg:1:mBase:fid_2:thumb720", targetSet))
            assertTrue(shouldEvictCoilMemoryCacheKey("msg:1:mBase:fid_2:gifcap10485760", targetSet))
            assertTrue(shouldEvictCoilMemoryCacheKey("msg:1:mBase:fid_2:vposter", targetSet))
            assertTrue(shouldEvictCoilMemoryCacheKey("avatar:12345@128#e1v2", targetSet))
            assertFalse(shouldEvictCoilMemoryCacheKey("msg:1:mBase:fid_20", targetSet))
            assertFalse(shouldEvictCoilMemoryCacheKey("msg:1:mOther:fid_9", targetSet))
        } finally {
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun applyAliasEntryOffloadsPendingDiskMoveOffMainThreadAndCompletesAtomically() {
        val root = createTempRoot("hikaria_offmain_move_")
        val mediaRoot = File(root, "media_cache")
        val store = FakeMediaCacheIndexStore()
        val callerIsMain = AtomicBoolean(false)
        val mgr = MediaCacheManager(
            store = store,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { callerIsMain.get() },
        )
        val allowMoveFinishLatch = CountDownLatch(1)
        try {
            val payloadBytes = pngBytes("offmain-move-payload", extraLength = 96)
            val pendingKey = "pending_img:pending-aabbccddeeff-5001"
            val settledKey = "msg:77:m5001:fid_5001"
            val url = "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=OFFMAIN_5001&rkey=R1&spec=0"

            val pendingFile = mgr.putBytes(
                cacheKey = pendingKey,
                roomId = 77L,
                messageId = "pending-aabbccddeeff-5001",
                category = MediaCacheCategory.STICKERS,
                bytes = payloadBytes,
                suggestedName = null,
                mimeType = "image/png",
            )!!

            val mainThread = Thread.currentThread()
            val moveExecutedOnThread = AtomicReference<Thread?>()
            val moveStartedLatch = CountDownLatch(1)
            mgr.renameFileForMove = { src, dst ->
                moveExecutedOnThread.set(Thread.currentThread())
                moveStartedLatch.countDown()
                allowMoveFinishLatch.await(5, TimeUnit.SECONDS)
                src.renameTo(dst)
            }

            // Simulate calling aliasCachedEntryInMemory from the Android Main thread.
            callerIsMain.set(true)
            val accepted = mgr.aliasCachedEntryInMemory(
                fromKey = pendingKey,
                toKey = settledKey,
                roomId = 77L,
                messageId = "m5001",
                sourceUrl = url,
            )
            assertTrue("Main-thread pending alias must return true without blocking on disk I/O", accepted)
            // Must return immediately while allowMoveFinishLatch is still blocked!
            assertTrue("Disk move should run asynchronously on background worker", moveStartedLatch.await(3, TimeUnit.SECONDS))
            assertNotEquals(
                "Physical file move must NOT execute on Main thread",
                mainThread,
                moveExecutedOnThread.get(),
            )

            allowMoveFinishLatch.countDown()
            mgr.drainPendingDbWrites()

            callerIsMain.set(false)
            val settledEntry = store.getMediaEntry(settledKey)
            assertNotNull("Settled entry must be persisted after off-main move", settledEntry)
            assertTrue(
                "Settled entry must own its disk filename",
                MediaCacheKey.matchesOwnedLocalFileName(settledKey, settledEntry!!.localPath),
            )
            assertFalse("Old pending disk file must be moved away", pendingFile.exists())
            assertNull("Pending entry must be removed from store", store.getMediaEntry(pendingKey))
            assertFalse("Pending key must be removed from memory", mgr.isCached(pendingKey))
            val resolvedFile = mgr.getCachedFile(settledKey, touchAccess = false)
            assertNotNull(resolvedFile)
            assertArrayEquals(payloadBytes, resolvedFile!!.readBytes())
        } finally {
            allowMoveFinishLatch.countDown()
            mgr.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun applyAliasEntryCleansUpPendingEntryAndNotifiesOnOffMainMoveFailure() {
        val root = createTempRoot("hikaria_offmain_move_fail_")
        val mediaRoot = File(root, "media_cache")
        val store = FakeMediaCacheIndexStore()
        val callerIsMain = AtomicBoolean(false)
        val invalidated = CopyOnWriteArrayList<Set<String>>()
        val mgr = MediaCacheManager(
            store = store,
            mediaRootDir = mediaRoot,
            eagerLoadIndex = false,
            cacheDirForTests = root,
            mainThreadProvider = { callerIsMain.get() },
            onCacheKeysInvalidated = { keys -> invalidated.add(keys) },
        )
        try {
            val payloadBytes = pngBytes("offmain-fail-payload", extraLength = 64)
            val pendingKey = "pending_img:pending-aabbccddeeff-5002"
            val settledKey = "msg:77:m5002:fid_5002"
            val url = "https://multimedia.nt.qq.com.cn/download?appid=1406&fileid=OFFMAIN_5002&rkey=R1&spec=0"

            val pendingFile = mgr.putBytes(
                cacheKey = pendingKey,
                roomId = 77L,
                messageId = "pending-aabbccddeeff-5002",
                category = MediaCacheCategory.STICKERS,
                bytes = payloadBytes,
                suggestedName = null,
                mimeType = "image/png",
            )!!

            mgr.renameFileForMove = { _, _ -> throw java.io.IOException("simulated move failure") }
            callerIsMain.set(true)
            assertTrue(
                mgr.aliasCachedEntryInMemory(
                    fromKey = pendingKey,
                    toKey = settledKey,
                    roomId = 77L,
                    messageId = "m5002",
                    sourceUrl = url,
                ),
            )
            mgr.drainPendingDbWrites()

            callerIsMain.set(false)
            assertNull("Failed move must NOT bind settledKey to unmoved pending file", store.getMediaEntry(settledKey))
            assertNull("Failed move must delete orphaned pendingKey from store", store.getMediaEntry(pendingKey))
            assertFalse("Failed move must untrack pendingKey from memory", mgr.isCached(pendingKey))
            assertFalse("Unreferenced pending disk file must be cleaned up on move failure", pendingFile.exists())
            assertTrue(
                "Failed move must notify onCacheKeysInvalidated for pendingKey",
                invalidated.any { pendingKey in it },
            )
        } finally {
            mgr.close()
            root.deleteRecursively()
        }
    }

    private fun entry(
        key: String,
        category: MediaCacheCategory,
        localPath: String,
        sourceUrl: String,
        sizeBytes: Long,
    ): MediaCacheEntry = MediaCacheEntry(
        cacheKey = key,
        roomId = 10L,
        messageId = key,
        category = category,
        localPath = localPath,
        fileName = localPath.substringAfterLast('/'),
        mimeType = "image/png",
        sourceUrl = sourceUrl,
        sizeBytes = sizeBytes,
        createdAt = 1_000L,
        lastAccessedAt = 1_000L,
    )
}
