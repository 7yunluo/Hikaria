// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import com.sun.net.httpserver.HttpServer
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.ui.media.DesktopImageLoaderHolder
import im.yunluo7.hikaria.ui.media.loadCachedLocalStaticBitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.sql.DriverManager
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO

class DesktopMediaCacheIsolationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun encodePng(width: Int, height: Int, rgb: Int): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) {
            for (x in 0 until width) {
                img.setRGB(x, y, rgb)
            }
        }
        return ByteArrayOutputStream().use { out ->
            ImageIO.write(img, "png", out)
            out.toByteArray()
        }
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
    fun applyAliasEntryMovesPendingBackingFileToOwnedPathAndUpdatesRefCounts() {
        val dbFile = File(tempFolder.root, "alias_move.db")
        val cacheRoot = File(tempFolder.root, "alias_move_cache")
        val store = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val mgr = MediaCacheManager(cacheRoot, store)
        try {
            val pngBytesA = encodePng(16, 24, 0xFF8844CC.toInt())
            val pendingKey = "pending_img:pending-sess1-1001"
            val realKey = "msg:-10001:srv-1:ord_0"

            val pendingFile = mgr.putBytes(
                cacheKey = pendingKey,
                roomId = -10001L,
                messageId = "pending-sess1-1001",
                category = MediaCacheCategory.STICKERS,
                bytes = pngBytesA,
                suggestedName = null,
                mimeType = "image/png",
            )
            assertNotNull(pendingFile)
            val oldRelPath = store.getMediaEntry(pendingKey)!!.localPath
            assertEquals(1, mgr.localPathRefCountForTest(oldRelPath))

            assertTrue(
                mgr.aliasCachedEntry(
                    fromKey = pendingKey,
                    toKey = realKey,
                    roomId = -10001L,
                    messageId = "srv-1",
                    sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=FILE_A",
                ),
            )

            assertNull(mgr.getCachedFile(pendingKey, touchAccess = false))
            assertNull(store.getMediaEntry(pendingKey))

            val settledEntry = store.getMediaEntry(realKey)
            assertNotNull(settledEntry)
            assertNotEquals(oldRelPath, settledEntry!!.localPath)
            assertTrue(
                "Settled entry must own its localPath: ${settledEntry.localPath}",
                MediaCacheKey.matchesOwnedLocalFileName(realKey, settledEntry.localPath),
            )
            assertFalse("Unreferenced old pending file must be removed after move", pendingFile!!.exists())
            assertEquals(0, mgr.localPathRefCountForTest(oldRelPath))
            assertEquals(1, mgr.localPathRefCountForTest(settledEntry.localPath))

            val settledFile = mgr.getCachedFile(realKey, touchAccess = false)
            assertNotNull(settledFile)
            assertArrayEquals(pngBytesA, settledFile!!.readBytes())

            // When another key still references the old pending file path, move must copy and keep old file intact.
            val pngBytesB = encodePng(20, 20, 0xFF22AA44.toInt())
            val sharedPendingKey = "pending_img:pending-sess1-1002"
            val otherHolderKey = "msg:-10001:srv-holder:ord_0"
            val realKey2 = "msg:-10001:srv-2:ord_0"
            val sharedPendingFile = mgr.putBytes(
                cacheKey = sharedPendingKey,
                roomId = -10001L,
                messageId = "pending-sess1-1002",
                category = MediaCacheCategory.STICKERS,
                bytes = pngBytesB,
                suggestedName = null,
                mimeType = "image/png",
            )!!
            val sharedOldRelPath = store.getMediaEntry(sharedPendingKey)!!.localPath
            store.upsertMediaEntry(
                MediaCacheEntry(
                    cacheKey = otherHolderKey,
                    roomId = -10001L,
                    messageId = "srv-holder",
                    category = MediaCacheCategory.STICKERS,
                    localPath = sharedOldRelPath,
                    fileName = sharedPendingFile.name,
                    mimeType = "image/png",
                    sourceUrl = "https://example.invalid/holder.png",
                    sizeBytes = pngBytesB.size.toLong(),
                    createdAt = System.currentTimeMillis(),
                    lastAccessedAt = System.currentTimeMillis(),
                ),
            )

            assertTrue(
                mgr.aliasCachedEntry(
                    fromKey = sharedPendingKey,
                    toKey = realKey2,
                    roomId = -10001L,
                    messageId = "srv-2",
                    sourceUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=FILE_B",
                ),
            )
            assertTrue("Old file must survive when still referenced by another key", sharedPendingFile.exists())
            val movedFile2 = mgr.getCachedFile(realKey2, touchAccess = false)
            assertNotNull(movedFile2)
            assertNotEquals(sharedPendingFile.absolutePath, movedFile2!!.absolutePath)
            assertArrayEquals(pngBytesB, movedFile2.readBytes())
        } finally {
            mgr.close()
            store.close()
        }
    }

    @Test
    fun applyAliasEntryAllocatesUniqueOwnedFallbackWhenTargetPathReferencedByAnotherKey() {
        val dbFile = File(tempFolder.root, "alias_collision.db")
        val cacheRoot = File(tempFolder.root, "alias_collision_cache")
        val store = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val mgr = MediaCacheManager(cacheRoot, store)
        try {
            val pendingKey = "pending_img:pending-sess1-2001"
            val targetKey = "msg:-10001:srv-2001:ord_0"
            val otherKey = "msg:-10001:srv-other:ord_0"
            val otherBytes = encodePng(12, 12, 0xFFCC2222.toInt())
            val pendingBytes = encodePng(18, 26, 0xFF2244CC.toInt())

            // Pre-occupy targetKey's canonical filename via another cacheKey in SQLite.
            val canonicalName = MediaCacheKey.buildLocalFileName(
                cacheKey = targetKey,
                suggestedName = null,
                mimeType = "image/png",
                url = "https://example.invalid/target.png",
            )
            val occupiedRelPath = "${MediaCacheCategory.STICKERS.dirName}/$canonicalName"
            val occupiedFile = mgr.resolveLocalFile(occupiedRelPath).apply {
                parentFile?.mkdirs()
                writeBytes(otherBytes)
            }
            store.upsertMediaEntry(
                MediaCacheEntry(
                    cacheKey = otherKey,
                    roomId = -10001L,
                    messageId = "srv-other",
                    category = MediaCacheCategory.STICKERS,
                    localPath = occupiedRelPath,
                    fileName = canonicalName,
                    mimeType = "image/png",
                    sourceUrl = "https://example.invalid/other.png",
                    sizeBytes = otherBytes.size.toLong(),
                    createdAt = System.currentTimeMillis(),
                    lastAccessedAt = System.currentTimeMillis(),
                ),
            )

            assertNotNull(
                mgr.putBytes(
                    cacheKey = pendingKey,
                    roomId = -10001L,
                    messageId = "pending-sess1-2001",
                    category = MediaCacheCategory.STICKERS,
                    bytes = pendingBytes,
                    suggestedName = null,
                    mimeType = "image/png",
                ),
            )
            assertTrue(
                mgr.aliasCachedEntry(
                    fromKey = pendingKey,
                    toKey = targetKey,
                    roomId = -10001L,
                    messageId = "srv-2001",
                    sourceUrl = "https://example.invalid/target.png",
                ),
            )

            // Other key's disk bytes must remain untouched.
            assertArrayEquals(otherBytes, occupiedFile.readBytes())
            val settledEntry = store.getMediaEntry(targetKey)!!
            assertNotEquals(occupiedRelPath, settledEntry.localPath)
            assertTrue(
                "Collision fallback path must remain owned by targetKey: ${settledEntry.localPath}",
                MediaCacheKey.matchesOwnedLocalFileName(targetKey, settledEntry.localPath),
            )
            assertArrayEquals(pendingBytes, mgr.getCachedFile(targetKey, touchAccess = false)!!.readBytes())
        } finally {
            mgr.close()
            store.close()
        }
    }

    @Test
    fun putBytesPutFileAndDownloadRefuseOverwriteOfReferencedPathAndInvalidateThumb720() = runBlocking {
        val dbFile = File(tempFolder.root, "overwrite_guard.db")
        val cacheRoot = File(tempFolder.root, "overwrite_guard_cache")
        val mediaRoot = File(cacheRoot, "media_cache")
        val store = LocalCacheStore(dbFile, mediaCacheDir = mediaRoot)
        try {
            // 1. Seed a SQLite-only entry occupying keyB's canonical path (simulating cold index / evicted LRU).
            val keyB = "pending_img:pending-1001"
            val holderKey = "msg:-10001:srv-settled-A:ord_0"
            val bytesA = encodePng(16, 16, 0xFF9933CC.toInt())
            val bytesB = encodePng(32, 16, 0xFF3399CC.toInt())
            val canonicalNameB = MediaCacheKey.buildLocalFileName(keyB, null, "image/png", "")
            val canonicalRelPathB = "${MediaCacheCategory.STICKERS.dirName}/$canonicalNameB"
            val canonicalFileB = File(mediaRoot, canonicalRelPathB).apply {
                parentFile?.mkdirs()
                writeBytes(bytesA)
            }
            store.upsertMediaEntry(
                MediaCacheEntry(
                    cacheKey = holderKey,
                    roomId = -10001L,
                    messageId = "srv-settled-A",
                    category = MediaCacheCategory.STICKERS,
                    localPath = canonicalRelPathB,
                    fileName = canonicalNameB,
                    mimeType = "image/png",
                    sourceUrl = "https://example.invalid/a.png",
                    sizeBytes = bytesA.size.toLong(),
                    createdAt = 1_000L,
                    lastAccessedAt = 1_000L,
                ),
            )

            val mgr = MediaCacheManager(cacheRoot, store)
            try {
                // Pre-seed a derived :thumb720 for keyB so we verify invalidation on base write.
                val thumbKeyB = MediaCacheKey.thumbnailKeyFor(keyB)
                val thumbFileB = mgr.putBytes(
                    cacheKey = thumbKeyB,
                    roomId = -10001L,
                    messageId = "pending-1001",
                    category = MediaCacheCategory.STICKERS,
                    bytes = encodePng(8, 8, 0xFF111111.toInt()),
                    suggestedName = null,
                    mimeType = "image/png",
                )!!
                assertTrue(thumbFileB.exists())

                val writtenB = mgr.putBytes(
                    cacheKey = keyB,
                    roomId = -20002L,
                    messageId = "pending-1001",
                    category = MediaCacheCategory.STICKERS,
                    bytes = bytesB,
                    suggestedName = null,
                    mimeType = "image/png",
                )
                assertNotNull(writtenB)
                assertNotEquals(canonicalFileB.absolutePath, writtenB!!.absolutePath)
                assertArrayEquals("Existing referenced file must NOT be overwritten", bytesA, canonicalFileB.readBytes())
                assertArrayEquals(bytesB, writtenB.readBytes())
                assertTrue(MediaCacheKey.matchesOwnedLocalFileName(keyB, store.getMediaEntry(keyB)!!.localPath))
                assertNull("Pre-existing :thumb720 must be invalidated on base putBytes", mgr.getCachedFile(thumbKeyB, touchAccess = false))
                assertFalse("Invalidated :thumb720 file should be deleted", thumbFileB.exists())

                // 2. Same protection for putFile + :thumb720 invalidation.
                val fileKey = "msg:-10001:srv-putfile:ord_0"
                val fileHolderKey = "msg:-10001:srv-putfile-holder:ord_0"
                val fileCanonicalName = MediaCacheKey.buildLocalFileName(fileKey, "sample.png", "image/png", "")
                val fileCanonicalRel = "${MediaCacheCategory.PHOTOS.dirName}/$fileCanonicalName"
                val fileCanonicalTarget = File(mediaRoot, fileCanonicalRel).apply {
                    parentFile?.mkdirs()
                    writeBytes(bytesA)
                }
                store.upsertMediaEntry(
                    MediaCacheEntry(
                        cacheKey = fileHolderKey,
                        roomId = -10001L,
                        messageId = "srv-putfile-holder",
                        category = MediaCacheCategory.PHOTOS,
                        localPath = fileCanonicalRel,
                        fileName = "sample.png",
                        mimeType = "image/png",
                        sourceUrl = "https://example.invalid/holder2.png",
                        sizeBytes = bytesA.size.toLong(),
                        createdAt = 1_000L,
                        lastAccessedAt = 1_000L,
                    ),
                )
                val thumbFileKey = MediaCacheKey.thumbnailKeyFor(fileKey)
                val thumbForPutFile = mgr.putBytes(
                    cacheKey = thumbFileKey,
                    roomId = -10001L,
                    messageId = "srv-putfile",
                    category = MediaCacheCategory.PHOTOS,
                    bytes = encodePng(8, 8, 0xFF222222.toInt()),
                    suggestedName = null,
                    mimeType = "image/png",
                )!!
                val sourceOnDisk = File(tempFolder.root, "source_putfile.png").apply { writeBytes(bytesB) }
                val writtenPutFile = mgr.putFile(
                    cacheKey = fileKey,
                    roomId = -10001L,
                    messageId = "srv-putfile",
                    category = MediaCacheCategory.PHOTOS,
                    sourceFile = sourceOnDisk,
                    suggestedName = "sample.png",
                    mimeType = "image/png",
                )
                assertNotEquals(fileCanonicalTarget.absolutePath, writtenPutFile.absolutePath)
                assertArrayEquals(bytesA, fileCanonicalTarget.readBytes())
                assertArrayEquals(bytesB, writtenPutFile.readBytes())
                assertTrue(MediaCacheKey.matchesOwnedLocalFileName(fileKey, store.getMediaEntry(fileKey)!!.localPath))
                assertNull(mgr.getCachedFile(thumbFileKey, touchAccess = false))
                assertFalse(thumbForPutFile.exists())

                // 3. Same protection for executeDownload via local HttpServer + :thumb720 invalidation.
                val downloadBytes = encodePng(24, 18, 0xFF44AA88.toInt())
                val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
                server.createContext("/img.png") { exchange ->
                    exchange.responseHeaders.add("Content-Type", "image/png")
                    exchange.sendResponseHeaders(200, downloadBytes.size.toLong())
                    exchange.responseBody.use { it.write(downloadBytes) }
                }
                server.start()
                try {
                    val downloadUrl = "http://127.0.0.1:${server.address.port}/img.png"
                    val dlKey = "msg:-10001:srv-dl-1:ord_0"
                    val dlHolderKey = "msg:-10001:srv-dl-holder:ord_0"
                    val dlCanonicalName = MediaCacheKey.buildLocalFileName(dlKey, null, "image/png", downloadUrl)
                    val dlCanonicalRel = "${MediaCacheCategory.PHOTOS.dirName}/$dlCanonicalName"
                    val dlCanonicalTarget = File(mediaRoot, dlCanonicalRel).apply {
                        parentFile?.mkdirs()
                        writeBytes(bytesA)
                    }
                    store.upsertMediaEntry(
                        MediaCacheEntry(
                            cacheKey = dlHolderKey,
                            roomId = -10001L,
                            messageId = "srv-dl-holder",
                            category = MediaCacheCategory.PHOTOS,
                            localPath = dlCanonicalRel,
                            fileName = dlCanonicalName,
                            mimeType = "image/png",
                            sourceUrl = "https://example.invalid/dl_holder.png",
                            sizeBytes = bytesA.size.toLong(),
                            createdAt = 1_000L,
                            lastAccessedAt = 1_000L,
                        ),
                    )
                    val dlThumbKey = MediaCacheKey.thumbnailKeyFor(dlKey)
                    val dlThumbFile = mgr.putBytes(
                        cacheKey = dlThumbKey,
                        roomId = -10001L,
                        messageId = "srv-dl-1",
                        category = MediaCacheCategory.PHOTOS,
                        bytes = encodePng(8, 8, 0xFF333333.toInt()),
                        suggestedName = null,
                        mimeType = "image/png",
                    )!!

                    val dlResult = mgr.downloadAndCache(
                        cacheKey = dlKey,
                        roomId = -10001L,
                        messageId = "srv-dl-1",
                        category = MediaCacheCategory.PHOTOS,
                        url = downloadUrl,
                        mimeType = "image/png",
                        preferThumbnail = false,
                    )
                    assertTrue("Download should succeed: ${dlResult.exceptionOrNull()}", dlResult.isSuccess)
                    val dlFile = dlResult.getOrThrow()
                    assertNotEquals(dlCanonicalTarget.absolutePath, dlFile.absolutePath)
                    assertArrayEquals(bytesA, dlCanonicalTarget.readBytes())
                    assertArrayEquals(downloadBytes, dlFile.readBytes())
                    assertTrue(MediaCacheKey.matchesOwnedLocalFileName(dlKey, store.getMediaEntry(dlKey)!!.localPath))
                    assertNull(mgr.getCachedFile(dlThumbKey, touchAccess = false))
                    assertFalse(dlThumbFile.exists())
                } finally {
                    server.stop(0)
                }
            } finally {
                mgr.close()
            }
        } finally {
            store.close()
        }
    }

    @Test
    fun getCachedFileSelfHealsSizeBytesMismatchWithoutDeletingFileReferencedByValidEntry() {
        val dbFile = File(tempFolder.root, "size_heal.db")
        val cacheRoot = File(tempFolder.root, "size_heal_cache")
        val store = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val mgr = MediaCacheManager(cacheRoot, store)
        try {
            // Case 1: Solo entry whose backing file is externally overwritten with a different size.
            val soloKey = "msg:-10001:srv-solo:ord_0"
            val originalBytes = ByteArray(64) { (it + 1).toByte() }
            val corruptedBytes = ByteArray(128) { (it + 7).toByte() }
            val soloFile = mgr.putBytes(
                cacheKey = soloKey,
                roomId = -10001L,
                messageId = "srv-solo",
                category = MediaCacheCategory.PHOTOS,
                bytes = originalBytes,
                suggestedName = null,
                mimeType = "image/jpeg",
                sourceUrl = "https://example.invalid/solo.jpg",
            )!!
            assertNotNull(mgr.getCachedFile(soloKey, touchAccess = false))

            soloFile.writeBytes(corruptedBytes)
            assertNull("getCachedFile must reject sizeBytes mismatch immediately", mgr.getCachedFile(soloKey, touchAccess = false))
            assertNull("Stale index row must be removed on sizeBytes mismatch", store.getMediaEntry(soloKey))
            assertFalse("Unreferenced mismatched disk file must be deleted", soloFile.exists())

            // Case 2: Shared file where validKey matches disk size, while staleKey recorded an older size.
            val sharedRelPath = "${MediaCacheCategory.STICKERS.dirName}/shared_valid.png"
            val validBytes = ByteArray(96) { (it + 3).toByte() }
            val sharedFile = mgr.resolveLocalFile(sharedRelPath).apply {
                parentFile?.mkdirs()
                writeBytes(validBytes)
            }
            val staleKey = "msg:-10001:srv-stale:ord_0"
            val validKey = "msg:-10001:srv-valid:ord_0"
            store.upsertMediaEntry(
                MediaCacheEntry(
                    cacheKey = staleKey,
                    roomId = -10001L,
                    messageId = "srv-stale",
                    category = MediaCacheCategory.STICKERS,
                    localPath = sharedRelPath,
                    fileName = "shared_valid.png",
                    mimeType = "image/png",
                    sourceUrl = "https://example.invalid/stale.png",
                    sizeBytes = 32L,
                    createdAt = 1_000L,
                    lastAccessedAt = 1_000L,
                ),
            )
            store.upsertMediaEntry(
                MediaCacheEntry(
                    cacheKey = validKey,
                    roomId = -10001L,
                    messageId = "srv-valid",
                    category = MediaCacheCategory.STICKERS,
                    localPath = sharedRelPath,
                    fileName = "shared_valid.png",
                    mimeType = "image/png",
                    sourceUrl = "https://example.invalid/valid.png",
                    sizeBytes = validBytes.size.toLong(),
                    createdAt = 2_000L,
                    lastAccessedAt = 2_000L,
                ),
            )

            assertNull(mgr.getCachedFile(staleKey, touchAccess = false))
            assertNull(store.getMediaEntry(staleKey))
            assertTrue("File still referenced by valid entry must NOT be deleted", sharedFile.exists())
            val validHit = mgr.getCachedFile(validKey, touchAccess = false)
            assertNotNull(validHit)
            assertArrayEquals(validBytes, validHit!!.readBytes())
        } finally {
            mgr.close()
            store.close()
        }
    }

    @Test
    fun localCacheStoreV5MigrationRepairsPendingMissingSizeMismatchPoisonedAndUnownedHttpRows() {
        val dbFile = File(tempFolder.root, "migrate_v4_to_v5.db")
        val mediaDir = File(tempFolder.root, "migrate_media_cache").apply { mkdirs() }

        // Seed a v4 schema database directly via JDBC.
        val pendingFileRel = "stickers/${MediaCacheKey.buildLocalFileName("pending_img:pending-old-1", null, "image/png", "")}"
        val pendingFile = File(mediaDir, pendingFileRel).apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(20) { 1 })
        }

        val sizeMismatchKey = "msg:-100:m-size:ord_0"
        val sizeMismatchRel = "photos/${MediaCacheKey.buildLocalFileName(sizeMismatchKey, null, "image/jpeg", "")}"
        val sizeMismatchFile = File(mediaDir, sizeMismatchRel).apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(50) { 2 })
        }

        val ownerKey = "msg:-100:m-owner:ord_0"
        val poisonedAliasKey = "msg:-100:m-poisoned:ord_0"
        val ownerRel = "photos/${MediaCacheKey.buildLocalFileName(ownerKey, null, "image/jpeg", "")}"
        val ownerFile = File(mediaDir, ownerRel).apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(40) { 3 })
        }

        val unownedHttpKey = "msg:-100:m-unowned-http:ord_0"
        val unownedPendingRel = "stickers/${MediaCacheKey.buildLocalFileName("pending_img:pending-legacy-9", null, "image/png", "")}"
        val unownedHttpFile = File(mediaDir, unownedPendingRel).apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(60) { 4 })
        }

        val validOwnedKey = "msg:-100:m-valid-owned:ord_0"
        val validOwnedRel = "photos/${MediaCacheKey.buildLocalFileName(validOwnedKey, null, "image/jpeg", "")}"
        val validOwnedFile = File(mediaDir, validOwnedRel).apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(70) { 5 })
        }

        val localOnlyKey = "msg:-100:m-local-only:ord_0"
        val localOnlyRel = "files/legacy_unowned_local.bin"
        val localOnlyFile = File(mediaDir, localOnlyRel).apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(30) { 6 })
        }

        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.execute(
                    """
                    CREATE TABLE media_cache_index (
                        cache_key TEXT PRIMARY KEY,
                        room_id INTEGER NOT NULL DEFAULT 0,
                        message_id TEXT NOT NULL DEFAULT '',
                        category TEXT NOT NULL,
                        local_path TEXT NOT NULL,
                        file_name TEXT NOT NULL DEFAULT '',
                        mime_type TEXT NOT NULL DEFAULT '',
                        source_url TEXT NOT NULL DEFAULT '',
                        size_bytes INTEGER NOT NULL DEFAULT 0,
                        created_at INTEGER NOT NULL,
                        last_accessed_at INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                st.execute("PRAGMA user_version = 4")
            }
            val insertSql =
                "INSERT INTO media_cache_index (cache_key, room_id, message_id, category, local_path, file_name, mime_type, source_url, size_bytes, created_at, last_accessed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
            fun insertRow(
                key: String,
                msgId: String,
                category: MediaCacheCategory,
                localPath: String,
                sourceUrl: String,
                sizeBytes: Long,
                createdAt: Long,
            ) {
                conn.prepareStatement(insertSql).use { ps ->
                    ps.setString(1, key)
                    ps.setLong(2, -100L)
                    ps.setString(3, msgId)
                    ps.setString(4, category.id)
                    ps.setString(5, localPath)
                    ps.setString(6, localPath.substringAfterLast('/'))
                    ps.setString(7, "image/png")
                    ps.setString(8, sourceUrl)
                    ps.setLong(9, sizeBytes)
                    ps.setLong(10, createdAt)
                    ps.setLong(11, createdAt)
                    ps.executeUpdate()
                }
            }

            // (a) Orphaned pending_* row
            insertRow("pending_img:pending-old-1", "pending-old-1", MediaCacheCategory.STICKERS, pendingFileRel, "", 20L, 1_000L)
            // (b1) Missing disk file row
            insertRow("msg:-100:m-missing:ord_0", "m-missing", MediaCacheCategory.PHOTOS, "photos/does_not_exist.jpg", "https://example.invalid/missing.jpg", 123L, 1_100L)
            // (b2) Size mismatch row (recorded 10 vs actual 50)
            insertRow(sizeMismatchKey, "m-size", MediaCacheCategory.PHOTOS, sizeMismatchRel, "https://example.invalid/size.jpg", 10L, 1_200L)
            // (c) Poisoned alias row sharing owner's file with non-canonical differing query URL
            insertRow(ownerKey, "m-owner", MediaCacheCategory.PHOTOS, ownerRel, "https://cdn.example.invalid/file?id=1", 40L, 1_300L)
            insertRow(poisonedAliasKey, "m-poisoned", MediaCacheCategory.PHOTOS, ownerRel, "https://cdn.example.invalid/file?id=2", 40L, 1_400L)
            // (d) Unowned HTTP-backed msg:* row (e.g. legacy alias from pending_img:)
            insertRow(
                unownedHttpKey,
                "m-unowned-http",
                MediaCacheCategory.STICKERS,
                unownedPendingRel,
                "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=UNOWNED_A",
                60L,
                1_500L,
            )
            // Valid owned HTTP row (must survive)
            insertRow(
                validOwnedKey,
                "m-valid-owned",
                MediaCacheCategory.PHOTOS,
                validOwnedRel,
                "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=OWNED_OK",
                70L,
                1_600L,
            )
            // Valid local-only non-HTTP row (must survive even if unowned)
            insertRow(localOnlyKey, "m-local-only", MediaCacheCategory.FILES, localOnlyRel, "", 30L, 1_700L)
        }

        val store = LocalCacheStore(dbFile, mediaCacheDir = mediaDir)
        try {
            // Trigger connection open & v4 -> v5 migration.
            val remainingKeys = store.listAllMediaEntries().map { it.cacheKey }.toSet()

            assertFalse("Orphaned pending_* row must be deleted", "pending_img:pending-old-1" in remainingKeys)
            assertFalse("Orphaned pending file must be deleted from disk", pendingFile.exists())

            assertFalse("Missing-file row must be deleted", "msg:-100:m-missing:ord_0" in remainingKeys)

            assertFalse("sizeBytes-mismatch row must be deleted", sizeMismatchKey in remainingKeys)
            assertFalse("Unreferenced size-mismatched file must be deleted", sizeMismatchFile.exists())

            assertTrue("Owner row must be preserved", ownerKey in remainingKeys)
            assertFalse("Poisoned alias row must be deleted", poisonedAliasKey in remainingKeys)
            assertTrue("Owner file must survive after poisoned alias removal", ownerFile.exists())

            assertFalse("Unowned HTTP-backed msg:* row must be self-healed", unownedHttpKey in remainingKeys)
            assertFalse("Unreferenced unowned file must be deleted", unownedHttpFile.exists())

            assertTrue("Valid owned HTTP row must survive", validOwnedKey in remainingKeys)
            assertTrue("Valid owned file must survive", validOwnedFile.exists())

            assertTrue("Local-only non-HTTP row must survive", localOnlyKey in remainingKeys)
            assertTrue("Local-only file must survive", localOnlyFile.exists())
        } finally {
            store.close()
        }

        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeQuery("PRAGMA user_version").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(5, rs.getInt(1))
                }
            }
        }
    }

    @Test
    fun aspectRatioGuardAndConfirmedServerIdPreferenceHardenPendingMatching() {
        // Pure aspect-ratio checks
        assertFalse(hasCompatibleImageAspectRatio(300, 400, 800, 260))
        assertFalse(hasCompatibleImageAspectRatio(300, 400, 400, 400))
        assertTrue(hasCompatibleImageAspectRatio(1080, 1920, 720, 1280))
        assertTrue(hasCompatibleImageAspectRatio(400, 400, 500, 400))
        assertTrue(hasCompatibleImageAspectRatio(300, 400, null, null))
        assertTrue(hasCompatibleImageAspectRatio(300, 400, 0, 0))

        val store = AppStore(mainDispatcher = { it() })
        try {
            val roomId = -90010L
            val portraitPending = Message(
                id = "pending-sess-1",
                roomId = roomId,
                senderId = 10001L,
                username = "Me",
                content = "",
                timestamp = "19:09",
                time = 1_700_000_000_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/png", url = "file:///tmp/p.png", width = 300, height = 400, isFace = true)),
                sendStatus = SendStatus.SENDING,
            )
            val landscapeIncoming = Message(
                id = "srv-landscape-1",
                roomId = roomId,
                senderId = 10001L,
                username = "Me",
                content = "",
                timestamp = "19:09",
                time = 1_700_000_001_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/png", url = "https://gchat.qpic.cn/b.png", width = 800, height = 260)),
            )
            val afterMismatch = store.reconcileIncomingMessage(roomId, listOf(portraitPending), landscapeIncoming)
            assertEquals(
                "Aspect-ratio mismatch (>25%) must NOT reconcile portrait pending against landscape incoming",
                listOf("srv-landscape-1", "pending-sess-1"),
                afterMismatch.map { it.id },
            )

            // Fallback must remain intact when incoming dimensions are 0 / unknown.
            val unknownDimIncoming = landscapeIncoming.copy(
                id = "srv-unknown-dim-1",
                files = listOf(MessageFile(type = "image/png", url = "https://gchat.qpic.cn/u.png", width = 0, height = 0)),
            )
            val afterUnknown = store.reconcileIncomingMessage(roomId, listOf(portraitPending), unknownDimIncoming)
            assertEquals(listOf("srv-unknown-dim-1"), afterUnknown.map { it.id })

            // Prefer confirmed server messageId (from clientMsgId Ack) over FIFO heuristic order,
            // and never let a pending message with a known server ID steal an unrelated incoming image.
            val pendingFirst = portraitPending.copy(id = "pending-sess-first", time = 1_700_000_010_000L)
            val pendingSecond = portraitPending.copy(id = "pending-sess-second", time = 1_700_000_011_000L)
            store.recordPendingAckServerMessageIdForTest("pending-sess-second", "srv-ack-second")
            val unrelatedEcho = Message(
                id = "srv-unrelated-99",
                roomId = roomId,
                senderId = 10001L,
                username = "Me",
                content = "",
                timestamp = "19:10",
                time = 1_700_000_011_500L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/png", url = "https://gchat.qpic.cn/other.png", width = 300, height = 400)),
            )
            val afterUnrelated = store.reconcileIncomingMessage(roomId, listOf(pendingSecond), unrelatedEcho)
            assertEquals(
                "Pending with known confirmed server ID must NOT match an unrelated incoming image",
                listOf("srv-unrelated-99", "pending-sess-second"),
                afterUnrelated.map { it.id },
            )
            val ackEcho = Message(
                id = "srv-ack-second",
                roomId = roomId,
                senderId = 10001L,
                username = "Me",
                content = "",
                timestamp = "19:10",
                time = 1_700_000_012_000L,
                isSelf = true,
                files = listOf(MessageFile(type = "image/png", url = "https://gchat.qpic.cn/second.png", width = 300, height = 400)),
            )
            val afterAckMatch = store.reconcileIncomingMessage(roomId, listOf(pendingFirst, pendingSecond), ackEcho)
            assertEquals(
                "Confirmed server ID must settle pending-sess-second rather than FIFO pending-sess-first",
                listOf("srv-ack-second", "pending-sess-first"),
                afterAckMatch.map { it.id },
            )
        } finally {
            store.close()
        }
    }

    @Test
    fun failedAmbiguousPendingImageMatchDoesNotAliasCacheOrCopyMetadataAndDeletePendingInvalidatesCache() {
        val dbFile = File(tempFolder.root, "failed_alias_guard.db")
        val cacheRoot = File(tempFolder.root, "failed_alias_cache")
        val prefsFile = File(tempFolder.root, "failed_alias_prefs.json")
        val cacheStore = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val mediaCache = MediaCacheManager(cacheRoot, cacheStore)
        val store = AppStore(
            prefs = DesktopPreferences(prefsFile),
            injectedCacheStore = cacheStore,
            injectedMediaCache = mediaCache,
            mainDispatcher = { it() },
        )
        try {
            val roomId = -98241021L
            val selfUin = 296112343L
            val selfAccount = OnlineAccountInfo(uin = selfUin, nick = "Tester")
            var now = 1_795_748_500_000L
            store.outgoingClockMsForTest = { now }
            store.seedStateForTest(
                rooms = listOf(
                    Room(
                        roomId = roomId,
                        roomName = "测试群",
                        utime = now - 5_000L,
                        lastMessage = LastMessage("hi", "19:00"),
                    ),
                ),
                messagesByRoom = mapOf(roomId to emptyList()),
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

            val quoteBytesB = encodePng(30, 40, 0xFFDD4422.toInt())

            // Helper to send a sticker image that dispatches HTTP POST and then fails ambiguously.
            fun createAmbiguousFailedPendingImage(): String {
                store.imageMessageSenderForTest = { _, _, _, _, _, _, _, _, _, _, onHttpPostStarted ->
                    onHttpPostStarted?.invoke()
                    Result.failure(IOException("simulated network timeout after dispatch"))
                }
                store.sendImage(
                    roomId = roomId,
                    imageBytes = quoteBytesB,
                    mimeType = "image/png",
                    asSticker = true,
                )
                waitUntil {
                    store.messagesFor(roomId).any {
                        it.id.startsWith("pending-") && it.sendStatus == SendStatus.FAILED
                    }
                }
                val pendingId = store.messagesFor(roomId).last {
                    it.id.startsWith("pending-") && it.sendStatus == SendStatus.FAILED
                }.id
                assertNotNull(
                    "Pending image should be cached under pending_img:$pendingId before echo",
                    mediaCache.getCachedFile("pending_img:$pendingId", touchAccess = false),
                )
                return pendingId
            }

            // 1. Live reconcileIncomingMessage against FAILED/deliveryAmbiguous pending sticker.
            val failedPending1 = createAmbiguousFailedPendingImage()
            now += 1_000L
            val serverFile1 = MessageFile(
                type = "image/png",
                url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REAL_A_1",
                width = 300,
                height = 400,
                isFace = false,
            )
            val serverEcho1 = Message(
                id = "srv-real-a-1",
                roomId = roomId,
                senderId = selfUin,
                username = "Tester",
                content = "",
                timestamp = "19:09",
                time = now,
                isSelf = true,
                files = listOf(serverFile1),
            )
            val afterReconcile = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), serverEcho1)
            store.seedStateForTest(rooms = store.rooms, messagesByRoom = mapOf(roomId to afterReconcile))
            assertFalse("Ambiguous FAILED pending should be dropped on echo", afterReconcile.any { it.id == failedPending1 })
            val settled1 = afterReconcile.single { it.id == "srv-real-a-1" }
            assertEquals(serverFile1.url, settled1.files.single().url)
            assertFalse("Must NOT copy isFace from FAILED pending onto settled server message", settled1.files.single().isFace)
            val realKey1 = MediaCacheKey.forMessageFile(roomId, "srv-real-a-1", settled1.files.single())
            assertNull("Must NOT alias FAILED/deliveryAmbiguous pending image onto settled server message", mediaCache.getCachedFile(realKey1, touchAccess = false))
            assertNull("Dropped FAILED pending_img cache entry should be invalidated", mediaCache.getCachedFile("pending_img:$failedPending1", touchAccess = false))

            // 2. mergeFetchedInitialMessages against FAILED/deliveryAmbiguous pending sticker.
            val failedPending2 = createAmbiguousFailedPendingImage()
            now += 1_000L
            val serverFile2 = MessageFile(
                type = "image/png",
                url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REAL_A_2",
                width = 300,
                height = 400,
                isFace = false,
            )
            val serverEcho2 = serverEcho1.copy(id = "srv-real-a-2", time = now, files = listOf(serverFile2))
            val merged = store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(settled1, serverEcho2))
            store.seedStateForTest(rooms = store.rooms, messagesByRoom = mapOf(roomId to merged))
            assertFalse(merged.any { it.id == failedPending2 })
            val settled2 = merged.single { it.id == "srv-real-a-2" }
            assertFalse(settled2.files.single().isFace)
            val realKey2 = MediaCacheKey.forMessageFile(roomId, "srv-real-a-2", settled2.files.single())
            assertNull(mediaCache.getCachedFile(realKey2, touchAccess = false))
            assertNull(mediaCache.getCachedFile("pending_img:$failedPending2", touchAccess = false))

            // 3. applySetMessages against FAILED/deliveryAmbiguous pending sticker.
            val failedPending3 = createAmbiguousFailedPendingImage()
            now += 1_000L
            val serverFile3 = MessageFile(
                type = "image/png",
                url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REAL_A_3",
                width = 300,
                height = 400,
                isFace = false,
            )
            val serverEcho3 = serverEcho1.copy(id = "srv-real-a-3", time = now, files = listOf(serverFile3))
            store.applySetMessages(roomId, listOf(settled1, settled2, serverEcho3))
            val afterSet = store.messagesFor(roomId)
            assertFalse(afterSet.any { it.id == failedPending3 })
            val settled3 = afterSet.single { it.id == "srv-real-a-3" }
            assertFalse(settled3.files.single().isFace)
            val realKey3 = MediaCacheKey.forMessageFile(roomId, "srv-real-a-3", settled3.files.single())
            assertNull(mediaCache.getCachedFile(realKey3, touchAccess = false))
            assertNull(mediaCache.getCachedFile("pending_img:$failedPending3", touchAccess = false))

            // 3b. Undispatched ambiguous retry (retryPendingMessage flips status back to SENDING during server fetch)
            // must ALSO skip image aliasing & enrichment when reconciled from fetched history.
            val failedPending4 = createAmbiguousFailedPendingImage()
            now += 1_000L
            val serverFile4 = MessageFile(
                type = "image/png",
                url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REAL_A_4",
                width = 300,
                height = 400,
                isFace = false,
            )
            val serverEcho4 = serverEcho1.copy(id = "srv-real-a-4", time = now, files = listOf(serverFile4))
            store.retryStallGraceMsOverrideForTest = 0L
            store.fetchMessagesForRetryOverrideForTest = {
                Result.success(listOf(settled1, settled2, settled3, serverEcho4))
            }
            store.retryPendingMessage(roomId, failedPending4)
            waitUntil {
                store.messagesFor(roomId).any { it.id == "srv-real-a-4" } &&
                    store.messagesFor(roomId).none { it.id == failedPending4 }
            }
            val settled4 = store.messagesFor(roomId).single { it.id == "srv-real-a-4" }
            assertFalse("Undispatched ambiguous retry must NOT copy isFace onto settled server message", settled4.files.single().isFace)
            val realKey4 = MediaCacheKey.forMessageFile(roomId, "srv-real-a-4", settled4.files.single())
            assertNull("Undispatched ambiguous retry must NOT alias pending image onto settled server message", mediaCache.getCachedFile(realKey4, touchAccess = false))
            assertNull("Settled undispatched retry pending_img cache entry should be invalidated", mediaCache.getCachedFile("pending_img:$failedPending4", touchAccess = false))

            // 4. deletePendingMessage must invalidate all associated pending_* cache entries & backing files.
            val pendingIdToDelete = "pending-delete-test-99"
            val imgKey = "pending_img:$pendingIdToDelete"
            val voiceKey = "pending_voice:$pendingIdToDelete"
            val videoKey = "pending_video:$pendingIdToDelete"
            val videoPosterKey = MediaCacheKey.videoPosterKeyFor(videoKey)
            val fileKey = "pending_file:$pendingIdToDelete"

            val fImg = mediaCache.putBytes(imgKey, roomId, pendingIdToDelete, MediaCacheCategory.PHOTOS, byteArrayOf(1, 2, 3), null, "image/png")!!
            val fVoice = mediaCache.putBytes(voiceKey, roomId, pendingIdToDelete, MediaCacheCategory.VOICE, byteArrayOf(4, 5, 6), "v.wav", "audio/wav")!!
            val fVideo = mediaCache.putBytes(videoKey, roomId, pendingIdToDelete, MediaCacheCategory.VIDEOS, byteArrayOf(7, 8, 9), "v.mp4", "video/mp4")!!
            val fPoster = mediaCache.putBytes(videoPosterKey, roomId, pendingIdToDelete, MediaCacheCategory.VIDEOS, byteArrayOf(10, 11, 12), "p.jpg", "image/jpeg")!!
            val fDoc = mediaCache.putBytes(fileKey, roomId, pendingIdToDelete, MediaCacheCategory.FILES, byteArrayOf(13, 14, 15), "d.pdf", "application/pdf")!!

            store.seedStateForTest(
                rooms = store.rooms,
                messagesByRoom = mapOf(
                    roomId to (store.messagesFor(roomId) + Message(
                        id = pendingIdToDelete,
                        roomId = roomId,
                        senderId = selfUin,
                        username = "Tester",
                        content = "",
                        timestamp = "19:15",
                        time = now + 5_000L,
                        isSelf = true,
                        sendStatus = SendStatus.FAILED,
                    )),
                ),
            )
            store.deletePendingMessage(roomId, pendingIdToDelete)

            assertFalse(store.messagesFor(roomId).any { it.id == pendingIdToDelete })
            for (key in listOf(imgKey, voiceKey, videoKey, videoPosterKey, fileKey)) {
                assertNull("Expected $key to be invalidated from memory/cache", mediaCache.getCachedFile(key, touchAccess = false))
                assertNull("Expected $key to be deleted from SQLite", cacheStore.getMediaEntry(key))
            }
            for (diskFile in listOf(fImg, fVoice, fVideo, fPoster, fDoc)) {
                assertFalse("Expected backing file ${diskFile.name} to be deleted", diskFile.exists())
            }
        } finally {
            store.close()
            mediaCache.close()
            cacheStore.close()
        }
    }

    @Test
    fun unconfirmedSendingHeuristicMatchNeverAliasesPendingBytesOrEnrichesMetadataAcrossAllThreePaths() {
        val dbFile = File(tempFolder.root, "unconfirmed_sending.db")
        val cacheRoot = File(tempFolder.root, "unconfirmed_sending_cache")
        val prefsFile = File(tempFolder.root, "unconfirmed_sending_prefs.json")
        val cacheStore = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val mediaCache = MediaCacheManager(cacheRoot, cacheStore)
        val store = AppStore(
            prefs = DesktopPreferences(prefsFile),
            injectedCacheStore = cacheStore,
            injectedMediaCache = mediaCache,
            mainDispatcher = { it() },
        )
        try {
            val roomId = -98241031L
            val selfUin = 296112343L
            val selfAccount = OnlineAccountInfo(uin = selfUin, nick = "Tester")
            var now = 1_795_749_000_000L
            store.outgoingClockMsForTest = { now }
            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.seedStateForTest(
                rooms = listOf(Room(roomId = roomId, roomName = "群聊", utime = now - 5_000L)),
                messagesByRoom = mapOf(roomId to emptyList()),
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

            val stickerBytes = encodePng(30, 40, 0xFFEE5511.toInt())

            fun sendDispatchedSendingSticker(): String {
                val dispatched = CompletableDeferred<Unit>()
                store.imageMessageSenderForTest = { _, _, _, _, _, _, _, _, _, _, onHttpPostStarted ->
                    onHttpPostStarted?.invoke()
                    dispatched.complete(Unit)
                    Result.success(Unit)
                }
                store.sendImage(
                    roomId = roomId,
                    imageBytes = stickerBytes,
                    mimeType = "image/png",
                    asSticker = true,
                )
                waitUntil { dispatched.isCompleted }
                val pendingId = store.messagesFor(roomId).last {
                    it.id.startsWith("pending-") && it.sendStatus == SendStatus.SENDING
                }.id
                assertNotNull(mediaCache.getCachedFile("pending_img:$pendingId", touchAccess = false))
                return pendingId
            }

            // 1. Live reconcileIncomingMessage with unconfirmed echo (no clientMsgId, no confirmedServerId).
            val pending1 = sendDispatchedSendingSticker()
            now += 1_000L
            val echo1 = Message(
                id = "srv-unconfirmed-1",
                roomId = roomId,
                senderId = selfUin,
                username = "Tester",
                content = "",
                timestamp = "19:10",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=UNCONFIRMED_1",
                        width = null,
                        height = null,
                        isFace = false,
                    ),
                ),
            )
            val afterReconcile = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), echo1)
            store.seedStateForTest(rooms = store.rooms, messagesByRoom = mapOf(roomId to afterReconcile))
            assertFalse("Unconfirmed heuristic match should still drop pending bubble", afterReconcile.any { it.id == pending1 })
            val settled1 = afterReconcile.single { it.id == "srv-unconfirmed-1" }
            assertFalse("Unconfirmed SENDING match must NOT copy isFace", settled1.files.single().isFace)
            assertNull("Unconfirmed SENDING match must NOT copy width", settled1.files.single().width)
            assertNull("Unconfirmed SENDING match must NOT copy height", settled1.files.single().height)
            val realKey1 = MediaCacheKey.forMessageFile(roomId, "srv-unconfirmed-1", settled1.files.single())
            assertNull("Unconfirmed SENDING match must NOT alias pending_img bytes onto msg:*", mediaCache.getCachedFile(realKey1, touchAccess = false))
            assertNull("Unconfirmed SENDING match must invalidate dropped pending_img key", mediaCache.getCachedFile("pending_img:$pending1", touchAccess = false))

            // 2. mergeFetchedInitialMessages with unconfirmed echo.
            val pending2 = sendDispatchedSendingSticker()
            now += 1_000L
            val echo2 = echo1.copy(
                id = "srv-unconfirmed-2",
                time = now,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=UNCONFIRMED_2",
                        width = null,
                        height = null,
                        isFace = false,
                    ),
                ),
            )
            val merged = store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(settled1, echo2))
            store.seedStateForTest(rooms = store.rooms, messagesByRoom = mapOf(roomId to merged))
            assertFalse(merged.any { it.id == pending2 })
            val settled2 = merged.single { it.id == "srv-unconfirmed-2" }
            assertFalse(settled2.files.single().isFace)
            assertNull(settled2.files.single().width)
            assertNull(settled2.files.single().height)
            val realKey2 = MediaCacheKey.forMessageFile(roomId, "srv-unconfirmed-2", settled2.files.single())
            assertNull(mediaCache.getCachedFile(realKey2, touchAccess = false))
            assertNull(mediaCache.getCachedFile("pending_img:$pending2", touchAccess = false))

            // 3. applySetMessages with unconfirmed echo.
            val pending3 = sendDispatchedSendingSticker()
            now += 1_000L
            val echo3 = echo1.copy(
                id = "srv-unconfirmed-3",
                time = now,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=UNCONFIRMED_3",
                        width = null,
                        height = null,
                        isFace = false,
                    ),
                ),
            )
            store.applySetMessages(roomId, listOf(settled1, settled2, echo3))
            val afterSet = store.messagesFor(roomId)
            assertFalse(afterSet.any { it.id == pending3 })
            val settled3 = afterSet.single { it.id == "srv-unconfirmed-3" }
            assertFalse(settled3.files.single().isFace)
            assertNull(settled3.files.single().width)
            assertNull(settled3.files.single().height)
            val realKey3 = MediaCacheKey.forMessageFile(roomId, "srv-unconfirmed-3", settled3.files.single())
            assertNull(mediaCache.getCachedFile(realKey3, touchAccess = false))
            assertNull(mediaCache.getCachedFile("pending_img:$pending3", touchAccess = false))
        } finally {
            store.close()
            mediaCache.close()
            cacheStore.close()
        }
    }

    @Test
    fun authoritativeCorrelationAliasesOwnedBytesAndRejectsMismatchedClientMsgId() {
        val sampleEcho = Message(
            id = "srv-100",
            roomId = -10001L,
            senderId = 1L,
            username = "Me",
            content = "",
            timestamp = "12:00",
            time = 1_000L,
            isSelf = true,
        )
        assertTrue(isAuthoritativelyCorrelatedPendingMatch("pending-a", sampleEcho.copy(clientMsgId = "pending-a"), null))
        assertTrue(isAuthoritativelyCorrelatedPendingMatch(" pending-a ", sampleEcho.copy(clientMsgId = " pending-a "), null))
        assertFalse(isAuthoritativelyCorrelatedPendingMatch("pending-a", sampleEcho.copy(clientMsgId = "pending-b"), "srv-100"))
        assertTrue(isAuthoritativelyCorrelatedPendingMatch("pending-a", sampleEcho, "srv-100"))
        assertTrue(isAuthoritativelyCorrelatedPendingMatch("pending-a", sampleEcho, " srv-100 "))
        assertFalse(isAuthoritativelyCorrelatedPendingMatch("pending-a", sampleEcho, "srv-999"))
        assertFalse(isAuthoritativelyCorrelatedPendingMatch("pending-a", sampleEcho, null))

        val dbFile = File(tempFolder.root, "authoritative_alias.db")
        val cacheRoot = File(tempFolder.root, "authoritative_alias_cache")
        val prefsFile = File(tempFolder.root, "authoritative_alias_prefs.json")
        val cacheStore = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val mediaCache = MediaCacheManager(cacheRoot, cacheStore)
        val store = AppStore(
            prefs = DesktopPreferences(prefsFile),
            injectedCacheStore = cacheStore,
            injectedMediaCache = mediaCache,
            mainDispatcher = { it() },
        )
        try {
            val roomId = -98241032L
            val selfUin = 296112343L
            val selfAccount = OnlineAccountInfo(uin = selfUin, nick = "Tester")
            var now = 1_795_750_000_000L
            store.outgoingClockMsForTest = { now }
            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.seedStateForTest(
                rooms = listOf(Room(roomId = roomId, roomName = "权威校验群", utime = now - 5_000L)),
                messagesByRoom = mapOf(roomId to emptyList()),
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

            fun sendStickerBytes(bytes: ByteArray): String {
                val dispatched = CompletableDeferred<Unit>()
                store.imageMessageSenderForTest = { _, _, _, _, _, _, _, _, _, _, onHttpPostStarted ->
                    onHttpPostStarted?.invoke()
                    dispatched.complete(Unit)
                    Result.success(Unit)
                }
                store.sendImage(
                    roomId = roomId,
                    imageBytes = bytes,
                    mimeType = "image/png",
                    asSticker = true,
                )
                waitUntil { dispatched.isCompleted }
                val pendingId = store.messagesFor(roomId).last {
                    it.id.startsWith("pending-") && it.sendStatus == SendStatus.SENDING
                }.id
                assertNotNull(mediaCache.getCachedFile("pending_img:$pendingId", touchAccess = false))
                return pendingId
            }

            // 1. Authoritative incoming.clientMsgId == pending.id aliases & moves bytes to owned msg:* path.
            val pngA = encodePng(30, 40, 0xFF3366CC.toInt())
            val pendingA = sendStickerBytes(pngA)
            now += 1_000L
            val echoA = Message(
                id = "srv-auth-a",
                roomId = roomId,
                senderId = selfUin,
                username = "Tester",
                content = "",
                timestamp = "19:11",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=AUTH_A",
                        width = null,
                        height = null,
                        isFace = false,
                    ),
                ),
                clientMsgId = pendingA,
            )
            val afterA = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), echoA)
            store.seedStateForTest(rooms = store.rooms, messagesByRoom = mapOf(roomId to afterA))
            assertFalse(afterA.any { it.id == pendingA })
            val settledA = afterA.single { it.id == "srv-auth-a" }
            assertTrue("Authoritative clientMsgId match must enrich isFace", settledA.files.single().isFace)
            assertEquals(30, settledA.files.single().width)
            assertEquals(40, settledA.files.single().height)
            val keyA = MediaCacheKey.forMessageFile(roomId, "srv-auth-a", settledA.files.single())
            waitUntil { cacheStore.getMediaEntry(keyA) != null }
            val cachedA = mediaCache.getCachedFile(keyA, touchAccess = false)
            assertNotNull(cachedA)
            assertArrayEquals(pngA, cachedA!!.readBytes())
            assertTrue(MediaCacheKey.matchesOwnedLocalFileName(keyA, cacheStore.getMediaEntry(keyA)!!.localPath))
            assertNull(mediaCache.getCachedFile("pending_img:$pendingA", touchAccess = false))

            // 2. Authoritative onSendMessageConfirmed (recorded server messageId) aliases & moves bytes to owned msg:* path.
            val pngB = encodePng(24, 32, 0xFF22AA66.toInt())
            val pendingB = sendStickerBytes(pngB)
            store.recordConfirmedPendingServerMessageId(pendingB, "srv-auth-b")
            now += 1_000L
            val echoB = Message(
                id = "srv-auth-b",
                roomId = roomId,
                senderId = selfUin,
                username = "Tester",
                content = "",
                timestamp = "19:12",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=AUTH_B",
                        width = null,
                        height = null,
                        isFace = false,
                    ),
                ),
                clientMsgId = null,
            )
            val afterB = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), echoB)
            store.seedStateForTest(rooms = store.rooms, messagesByRoom = mapOf(roomId to afterB))
            assertFalse(afterB.any { it.id == pendingB })
            val settledB = afterB.single { it.id == "srv-auth-b" }
            assertTrue("Authoritative onSendMessageConfirmed match must enrich isFace", settledB.files.single().isFace)
            assertEquals(24, settledB.files.single().width)
            assertEquals(32, settledB.files.single().height)
            val keyB = MediaCacheKey.forMessageFile(roomId, "srv-auth-b", settledB.files.single())
            waitUntil { cacheStore.getMediaEntry(keyB) != null }
            val cachedB = mediaCache.getCachedFile(keyB, touchAccess = false)
            assertNotNull(cachedB)
            assertArrayEquals(pngB, cachedB!!.readBytes())
            assertTrue(MediaCacheKey.matchesOwnedLocalFileName(keyB, cacheStore.getMediaEntry(keyB)!!.localPath))
            assertNull(mediaCache.getCachedFile("pending_img:$pendingB", touchAccess = false))

            // 3. Mismatched non-blank incoming.clientMsgId NEVER matches another pending item across all 3 paths.
            val pngC = encodePng(30, 40, 0xFFAA4488.toInt())
            val pendingC = sendStickerBytes(pngC)
            now += 1_000L
            val otherDeviceEcho = Message(
                id = "srv-other-device-c",
                roomId = roomId,
                senderId = selfUin,
                username = "Tester",
                content = "",
                timestamp = "19:13",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=OTHER_C",
                        width = 30,
                        height = 40,
                    ),
                ),
                clientMsgId = "pending-other-device-999",
            )
            val afterReconcileMismatch = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), otherDeviceEcho)
            assertTrue("Mismatched clientMsgId must NOT consume pendingC in reconcileIncomingMessage", afterReconcileMismatch.any { it.id == pendingC })
            val afterMergeMismatch = store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(settledA, settledB, otherDeviceEcho))
            assertTrue("Mismatched clientMsgId must NOT consume pendingC in mergeFetchedInitialMessages", afterMergeMismatch.any { it.id == pendingC })
            store.applySetMessages(roomId, listOf(settledA, settledB, otherDeviceEcho))
            assertTrue("Mismatched clientMsgId must NOT consume pendingC in applySetMessages", store.messagesFor(roomId).any { it.id == pendingC })
            assertNotNull("Untouched pendingC cache entry must remain intact", mediaCache.getCachedFile("pending_img:$pendingC", touchAccess = false))
        } finally {
            store.close()
            mediaCache.close()
            cacheStore.close()
        }
    }

    @Test
    fun undispatchedSendingAndMultiImageIncomingAreRejectedHeuristically() {
        val dbFile = File(tempFolder.root, "heuristic_guards.db")
        val cacheRoot = File(tempFolder.root, "heuristic_guards_cache")
        val prefsFile = File(tempFolder.root, "heuristic_guards_prefs.json")
        val cacheStore = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val mediaCache = MediaCacheManager(cacheRoot, cacheStore)
        val store = AppStore(
            prefs = DesktopPreferences(prefsFile),
            injectedCacheStore = cacheStore,
            injectedMediaCache = mediaCache,
            mainDispatcher = { it() },
        )
        val uploadGate = CompletableDeferred<Unit>()
        try {
            val roomId = -98241033L
            val selfUin = 296112343L
            val selfAccount = OnlineAccountInfo(uin = selfUin, nick = "Tester")
            var now = 1_795_751_000_000L
            store.outgoingClockMsForTest = { now }
            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.seedStateForTest(
                rooms = listOf(Room(roomId = roomId, roomName = "守卫测试群", utime = now - 5_000L)),
                messagesByRoom = mapOf(roomId to emptyList()),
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

            // 1. Undispatched SENDING pending item (before onHttpPostStarted) must NOT match heuristically.
            val enteredSender = CompletableDeferred<Unit>()
            var capturedOnHttpStarted: (() -> Unit)? = null
            store.imageMessageSenderForTest = { _, _, _, _, _, _, _, _, _, _, onHttpPostStarted ->
                capturedOnHttpStarted = onHttpPostStarted
                enteredSender.complete(Unit)
                uploadGate.await()
                Result.success(Unit)
            }
            store.sendImage(
                roomId = roomId,
                imageBytes = encodePng(30, 40, 0xFF6644CC.toInt()),
                mimeType = "image/png",
                asSticker = true,
            )
            waitUntil { enteredSender.isCompleted }
            val undispatchedPendingId = store.messagesFor(roomId).single { it.id.startsWith("pending-") }.id

            now += 1_000L
            val singleEcho = Message(
                id = "srv-while-undispatched",
                roomId = roomId,
                senderId = selfUin,
                username = "Tester",
                content = "",
                timestamp = "19:14",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=WHILE_UNDISPATCHED",
                        width = 30,
                        height = 40,
                    ),
                ),
            )
            val afterReconcileUndispatched = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), singleEcho)
            assertTrue("Undispatched SENDING pending must NOT match in reconcileIncomingMessage", afterReconcileUndispatched.any { it.id == undispatchedPendingId })
            val afterMergeUndispatched = store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(singleEcho))
            assertTrue("Undispatched SENDING pending must NOT match in mergeFetchedInitialMessages", afterMergeUndispatched.any { it.id == undispatchedPendingId })
            store.applySetMessages(roomId, listOf(singleEcho))
            assertTrue("Undispatched SENDING pending must NOT match in applySetMessages", store.messagesFor(roomId).any { it.id == undispatchedPendingId })

            // 2. Now mark it dispatched -> multi-image incoming (files.size > 1) must STILL be rejected heuristically.
            capturedOnHttpStarted?.invoke()
            uploadGate.complete(Unit)
            now += 1_000L
            val multiImageIncoming = Message(
                id = "srv-multi-image-2",
                roomId = roomId,
                senderId = selfUin,
                username = "Tester",
                content = "",
                timestamp = "19:15",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/jpeg",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=MULTI_0",
                        width = 800,
                        height = 260,
                    ),
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=MULTI_1",
                        width = 300,
                        height = 400,
                    ),
                ),
            )
            val afterMultiReconcile = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), multiImageIncoming)
            assertTrue("Single-image pending must NOT match multi-image incoming in reconcileIncomingMessage", afterMultiReconcile.any { it.id == undispatchedPendingId })
            val afterMultiMerge = store.mergeFetchedInitialMessages(roomId, store.messagesFor(roomId), listOf(singleEcho, multiImageIncoming))
            assertTrue("Single-image pending must NOT match multi-image incoming in mergeFetchedInitialMessages", afterMultiMerge.any { it.id == undispatchedPendingId })
            store.applySetMessages(roomId, listOf(singleEcho, multiImageIncoming))
            assertTrue("Single-image pending must NOT match multi-image incoming in applySetMessages", store.messagesFor(roomId).any { it.id == undispatchedPendingId })

            // 3. Single-image Sticker and Repeat pending items must also reject multi-image incoming echoes.
            val stickerSent = CompletableDeferred<Unit>()
            store.stickerMessageSenderForTest = { _, _, _, _, _ ->
                stickerSent.complete(Unit)
                true
            }
            assertTrue(store.sendSticker(roomId, "https://example.invalid/roam_sticker.png"))
            waitUntil { stickerSent.isCompleted }
            Thread.sleep(30L)
            val pendingStickerId = store.messagesFor(roomId).last { it.id.startsWith("pending-") }.id
            val afterStickerMulti = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), multiImageIncoming.copy(id = "srv-multi-sticker"))
            assertTrue("Single-image Sticker pending must NOT match multi-image incoming", afterStickerMulti.any { it.id == pendingStickerId })
            val afterStickerSingle = store.reconcileIncomingMessage(
                roomId,
                listOf(store.messagesFor(roomId).first { it.id == pendingStickerId }),
                singleEcho.copy(id = "srv-single-sticker-ok", time = now + 2_000L),
            )
            assertFalse("Dispatched Sticker pending should still match single-image echo", afterStickerSingle.any { it.id == pendingStickerId })

            val repeatSource = Message(
                id = "srv-repeat-src-1",
                roomId = roomId,
                senderId = 20002L,
                username = "Peer",
                content = "",
                timestamp = "19:10",
                time = now - 500L,
                isSelf = false,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=REPEAT_SRC",
                        width = 300,
                        height = 400,
                    ),
                ),
            )
            val repeatSent = CompletableDeferred<Unit>()
            store.plusOneMessageSenderForTest = { _, _, _, _ ->
                repeatSent.complete(Unit)
                true
            }
            assertTrue(store.repeatMessage(roomId, repeatSource))
            waitUntil { repeatSent.isCompleted }
            Thread.sleep(30L)
            val pendingRepeatId = store.messagesFor(roomId).last { it.id.startsWith("pending-") }.id
            val afterRepeatMulti = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), multiImageIncoming.copy(id = "srv-multi-repeat"))
            assertTrue("Single-image Repeat pending must NOT match multi-image incoming", afterRepeatMulti.any { it.id == pendingRepeatId })
            val afterRepeatSingle = store.reconcileIncomingMessage(
                roomId,
                listOf(store.messagesFor(roomId).first { it.id == pendingRepeatId }),
                singleEcho.copy(id = "srv-single-repeat-ok", time = now + 3_000L),
            )
            assertFalse("Dispatched Repeat pending should still match single-image echo", afterRepeatSingle.any { it.id == pendingRepeatId })
        } finally {
            if (!uploadGate.isCompleted) uploadGate.complete(Unit)
            store.close()
            mediaCache.close()
            cacheStore.close()
        }
    }

    @Test
    fun onCacheKeysInvalidatedFiresOnInvalidationAndSizeMismatchSelfHealingAndEvictsLoaderMemoryCache() = runBlocking {
        val dbFile = File(tempFolder.root, "invalidation_hook.db")
        val cacheRoot = File(tempFolder.root, "invalidation_hook_cache")
        val prefsFile = File(tempFolder.root, "invalidation_hook_prefs.json")
        val store = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val recordedInvalidations = CopyOnWriteArrayList<Set<String>>()
        val mgr = MediaCacheManager(
            cacheRootDir = cacheRoot,
            store = store,
            onCacheKeysInvalidated = { keys -> recordedInvalidations.add(keys) },
        )
        val appStore = AppStore(
            prefs = DesktopPreferences(prefsFile),
            injectedCacheStore = store,
            injectedMediaCache = mgr,
            mainDispatcher = { it() },
        )
        DesktopImageLoaderHolder.clearAll()
        try {
            val baseKey = "msg:-10001:srv-evict-1:ord_0"
            val thumbKey = MediaCacheKey.thumbnailKeyFor(baseKey)
            val pngA = encodePng(32, 32, 0xFF33AA55.toInt())
            val pngThumb = encodePng(16, 16, 0xFF112233.toInt())

            val baseFile = mgr.putBytes(
                cacheKey = baseKey,
                roomId = -10001L,
                messageId = "srv-evict-1",
                category = MediaCacheCategory.PHOTOS,
                bytes = pngA,
                suggestedName = null,
                mimeType = "image/png",
            )!!
            assertNotNull(
                mgr.putBytes(
                    cacheKey = thumbKey,
                    roomId = -10001L,
                    messageId = "srv-evict-1",
                    category = MediaCacheCategory.PHOTOS,
                    bytes = pngThumb,
                    suggestedName = null,
                    mimeType = "image/png",
                ),
            )

            // Decode baseFile into DesktopMediaLoader's staticBitmapCache.
            val decoded = loadCachedLocalStaticBitmap(baseFile.absolutePath, maxDimensionPx = 64)
            assertNotNull(decoded)
            assertTrue("Decoded bitmap should occupy DesktopMediaLoader staticBitmapCache", DesktopImageLoaderHolder.currentStaticBitmapCacheBytes() > 0L)

            // 1. Direct invalidateCacheEntry must fire callback AND evict DesktopMediaLoader staticBitmapCache via AppStore wiring.
            recordedInvalidations.clear()
            mgr.invalidateCacheEntry(baseKey)
            assertTrue(
                "invalidateCacheEntry must notify onCacheKeysInvalidated with $baseKey",
                recordedInvalidations.any { baseKey in it },
            )
            assertEquals(
                "DesktopImageLoaderHolder.evictCacheKeys wired by AppStore must evict invalidated owned bitmap",
                0L,
                DesktopImageLoaderHolder.currentStaticBitmapCacheBytes(),
            )

            // 2. Writing baseKey when a derived :thumb720 exists must notify onCacheKeysInvalidated for :thumb720.
            recordedInvalidations.clear()
            val rewrittenBaseFile = mgr.putBytes(
                cacheKey = baseKey,
                roomId = -10001L,
                messageId = "srv-evict-1",
                category = MediaCacheCategory.PHOTOS,
                bytes = pngA,
                suggestedName = null,
                mimeType = "image/png",
            )!!
            assertTrue(
                "Derived thumbnail invalidation must notify onCacheKeysInvalidated with $thumbKey",
                recordedInvalidations.any { thumbKey in it },
            )

            // 3. getCachedFile size-mismatch self-healing must fire onCacheKeysInvalidated AND evict loader memory cache.
            assertNotNull(loadCachedLocalStaticBitmap(rewrittenBaseFile.absolutePath, maxDimensionPx = 64))
            assertTrue(DesktopImageLoaderHolder.currentStaticBitmapCacheBytes() > 0L)
            recordedInvalidations.clear()
            val corruptedBytes = ByteArray(pngA.size + 64) { ((it * 17) and 0xFF).toByte() }
            rewrittenBaseFile.writeBytes(corruptedBytes)
            assertNull(mgr.getCachedFile(baseKey, touchAccess = false))
            assertTrue(
                "getCachedFile size-mismatch self-healing must notify onCacheKeysInvalidated with $baseKey",
                recordedInvalidations.any { baseKey in it },
            )
            assertEquals(
                "Size-mismatch self-healing must evict stale bitmap from DesktopMediaLoader",
                0L,
                DesktopImageLoaderHolder.currentStaticBitmapCacheBytes(),
            )

            // 4. Evicting a base key via DesktopImageLoaderHolder.evictCacheKeys must ALSO evict derived :thumb720 owned bitmaps
            // even when resolvedFileIndex does not hold the base key.
            val derivedThumbFile = mgr.putBytes(
                cacheKey = thumbKey,
                roomId = -10001L,
                messageId = "srv-evict-1",
                category = MediaCacheCategory.PHOTOS,
                bytes = pngThumb,
                suggestedName = null,
                mimeType = "image/png",
            )!!
            assertNotNull(loadCachedLocalStaticBitmap(derivedThumbFile.absolutePath, maxDimensionPx = 64))
            assertTrue(DesktopImageLoaderHolder.currentStaticBitmapCacheBytes() > 0L)
            DesktopImageLoaderHolder.evictCacheKeys(setOf(baseKey))
            assertEquals(
                "Evicting base key must also evict derived :thumb720 owned bitmap from staticBitmapCache",
                0L,
                DesktopImageLoaderHolder.currentStaticBitmapCacheBytes(),
            )
        } finally {
            DesktopImageLoaderHolder.clearAll()
            appStore.close()
            mgr.close()
            store.close()
        }
    }

    @Test
    fun applyAliasEntryRejectsMissingOrZeroByteSourceAndFailedMoveWithoutLeavingToKeyOnOldPath() {
        val dbFile = File(tempFolder.root, "alias_strict_fail.db")
        val cacheRoot = File(tempFolder.root, "alias_strict_fail_cache")
        val store = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val invalidated = CopyOnWriteArrayList<Set<String>>()
        val mgr = MediaCacheManager(
            cacheRootDir = cacheRoot,
            store = store,
            onCacheKeysInvalidated = { invalidated.add(it) },
        )
        try {
            val pngBytes = encodePng(16, 16, 0xFF4488EE.toInt())

            // Case 1: Missing backing file (actualSize <= 0L).
            val missingFromKey = "pending_img:pending-missing-1"
            val missingToKey = "msg:-10001:srv-missing:ord_0"
            val missingFile = mgr.putBytes(
                cacheKey = missingFromKey,
                roomId = -10001L,
                messageId = "pending-missing-1",
                category = MediaCacheCategory.STICKERS,
                bytes = pngBytes,
                suggestedName = null,
                mimeType = "image/png",
            )!!
            assertTrue(missingFile.delete())
            invalidated.clear()
            assertFalse(
                "applyAliasEntry must return false when source file is missing (actualSize <= 0L)",
                mgr.aliasCachedEntry(
                    fromKey = missingFromKey,
                    toKey = missingToKey,
                    roomId = -10001L,
                    messageId = "srv-missing",
                    sourceUrl = "https://example.invalid/missing.png",
                ),
            )
            assertNull("toKey must NOT be created when source file is missing", store.getMediaEntry(missingToKey))
            assertNull(mgr.getCachedFile(missingToKey, touchAccess = false))
            assertNull("Stale fromKey must be cleaned up", store.getMediaEntry(missingFromKey))
            assertTrue(invalidated.any { missingFromKey in it })

            // Case 2: Zero-byte backing file (actualSize == 0L).
            val zeroFromKey = "pending_img:pending-zero-2"
            val zeroToKey = "msg:-10001:srv-zero:ord_0"
            val zeroFile = mgr.putBytes(
                cacheKey = zeroFromKey,
                roomId = -10001L,
                messageId = "pending-zero-2",
                category = MediaCacheCategory.STICKERS,
                bytes = pngBytes,
                suggestedName = null,
                mimeType = "image/png",
            )!!
            zeroFile.writeBytes(ByteArray(0))
            assertEquals(0L, zeroFile.length())
            invalidated.clear()
            assertFalse(
                "applyAliasEntry must return false when source file is 0 bytes",
                mgr.aliasCachedEntry(
                    fromKey = zeroFromKey,
                    toKey = zeroToKey,
                    roomId = -10001L,
                    messageId = "srv-zero",
                    sourceUrl = "https://example.invalid/zero.png",
                ),
            )
            assertNull(store.getMediaEntry(zeroToKey))
            assertNull(mgr.getCachedFile(zeroToKey, touchAccess = false))
            assertNull(store.getMediaEntry(zeroFromKey))
            assertTrue(invalidated.any { zeroFromKey in it })

            // Case 3: moveBackingFileToTarget returns false -> must return false & never bind toKey to oldLocalPath.
            val failFromKey = "pending_img:pending-movefail-3"
            val failToKey = "msg:-10001:srv-movefail:ord_0"
            assertNotNull(
                mgr.putBytes(
                    cacheKey = failFromKey,
                    roomId = -10001L,
                    messageId = "pending-movefail-3",
                    category = MediaCacheCategory.STICKERS,
                    bytes = pngBytes,
                    suggestedName = null,
                    mimeType = "image/png",
                ),
            )
            mgr.fileMoverForTest = { _, _, _, _ -> false }
            invalidated.clear()
            assertFalse(
                "applyAliasEntry must return false when file move returns false",
                mgr.aliasCachedEntry(
                    fromKey = failFromKey,
                    toKey = failToKey,
                    roomId = -10001L,
                    messageId = "srv-movefail",
                    sourceUrl = "https://example.invalid/movefail.png",
                ),
            )
            assertNull("toKey must NOT point at unmoved oldLocalPath", store.getMediaEntry(failToKey))
            assertNull(mgr.getCachedFile(failToKey, touchAccess = false))
            assertNull("fromKey should be invalidated on move failure", store.getMediaEntry(failFromKey))
            assertTrue(invalidated.any { failFromKey in it })

            // Case 4: moveBackingFileToTarget throws IOException -> must return false cleanly.
            val throwFromKey = "pending_img:pending-movethrow-4"
            val throwToKey = "msg:-10001:srv-movethrow:ord_0"
            assertNotNull(
                mgr.putBytes(
                    cacheKey = throwFromKey,
                    roomId = -10001L,
                    messageId = "pending-movethrow-4",
                    category = MediaCacheCategory.STICKERS,
                    bytes = pngBytes,
                    suggestedName = null,
                    mimeType = "image/png",
                ),
            )
            mgr.fileMoverForTest = { _, _, _, _ -> throw IOException("simulated disk move failure") }
            invalidated.clear()
            assertFalse(
                "applyAliasEntry must return false when file move throws",
                mgr.aliasCachedEntry(
                    fromKey = throwFromKey,
                    toKey = throwToKey,
                    roomId = -10001L,
                    messageId = "srv-movethrow",
                    sourceUrl = "https://example.invalid/movethrow.png",
                ),
            )
            assertNull(store.getMediaEntry(throwToKey))
            assertNull(mgr.getCachedFile(throwToKey, touchAccess = false))
            assertNull(store.getMediaEntry(throwFromKey))
            assertTrue(invalidated.any { throwFromKey in it })
        } finally {
            mgr.fileMoverForTest = null
            mgr.close()
            store.close()
        }
    }

    @Test
    fun outgoingImageSendMutexSerializesConcurrentDesktopSendImageCalls() {
        val dbFile = File(tempFolder.root, "mutex_serial.db")
        val cacheRoot = File(tempFolder.root, "mutex_serial_cache")
        val prefsFile = File(tempFolder.root, "mutex_serial_prefs.json")
        val cacheStore = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val mediaCache = MediaCacheManager(cacheRoot, cacheStore)
        val store = AppStore(
            prefs = DesktopPreferences(prefsFile),
            injectedCacheStore = cacheStore,
            injectedMediaCache = mediaCache,
            mainDispatcher = { it() },
        )
        val firstUploadGate = CompletableDeferred<Unit>()
        try {
            val roomId = -98241034L
            val selfUin = 296112343L
            val selfAccount = OnlineAccountInfo(uin = selfUin, nick = "Tester")
            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.seedStateForTest(
                rooms = listOf(Room(roomId = roomId, roomName = "并发测试群", utime = 1_000L)),
                messagesByRoom = mapOf(roomId to emptyList()),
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

            val activeUploads = AtomicInteger(0)
            val maxConcurrentUploads = AtomicInteger(0)
            val startedCount = AtomicInteger(0)
            val firstStarted = CompletableDeferred<Unit>()
            val secondFinished = CompletableDeferred<Unit>()

            store.imageMessageSenderForTest = { _, _, _, _, _, _, _, _, _, _, onHttpPostStarted ->
                val cur = activeUploads.incrementAndGet()
                maxConcurrentUploads.accumulateAndGet(cur, ::maxOf)
                val order = startedCount.incrementAndGet()
                onHttpPostStarted?.invoke()
                try {
                    if (order == 1) {
                        firstStarted.complete(Unit)
                        firstUploadGate.await()
                    }
                    Result.success(Unit)
                } finally {
                    activeUploads.decrementAndGet()
                    if (order == 2) {
                        secondFinished.complete(Unit)
                    }
                }
            }

            store.sendImage(roomId, encodePng(20, 20, 0xFF112233.toInt()), "image/png", asSticker = true)
            store.sendImage(roomId, encodePng(20, 20, 0xFF445566.toInt()), "image/png", asSticker = true)

            waitUntil { firstStarted.isCompleted }
            Thread.sleep(60L)
            assertEquals("Second sendImage must NOT enter upload while first holds outgoingImageSendMutex", 1, startedCount.get())
            assertEquals(1, maxConcurrentUploads.get())

            firstUploadGate.complete(Unit)
            waitUntil { secondFinished.isCompleted }
            assertEquals(2, startedCount.get())
            assertEquals("Concurrent sendImage calls must never overlap", 1, maxConcurrentUploads.get())
        } finally {
            if (!firstUploadGate.isCompleted) firstUploadGate.complete(Unit)
            store.close()
            mediaCache.close()
            cacheStore.close()
        }
    }

    @Test
    fun earlyAddMessageBeforeSendMessageConfirmedAndAuthoritativeMergeAgainstSettledIdsSettlePendingCleanly() {
        val dbFile = File(tempFolder.root, "early_echo_confirm.db")
        val cacheRoot = File(tempFolder.root, "early_echo_confirm_cache")
        val prefsFile = File(tempFolder.root, "early_echo_confirm_prefs.json")
        val cacheStore = LocalCacheStore(dbFile, mediaCacheDir = File(cacheRoot, "media_cache"))
        val mediaCache = MediaCacheManager(cacheRoot, cacheStore)
        val store = AppStore(
            prefs = DesktopPreferences(prefsFile),
            injectedCacheStore = cacheStore,
            injectedMediaCache = mediaCache,
            mainDispatcher = { it() },
        )
        val uploadGate = CompletableDeferred<Unit>()
        try {
            val roomId = -98241035L
            val selfUin = 296112343L
            val selfAccount = OnlineAccountInfo(uin = selfUin, nick = "Tester")
            var now = 1_795_752_000_000L
            store.outgoingClockMsForTest = { now }
            store.pendingTimeoutMsOverrideForTest = 60_000L
            store.seedStateForTest(
                rooms = listOf(Room(roomId = roomId, roomName = "时序竞态群", utime = now - 5_000L)),
                messagesByRoom = mapOf(roomId to emptyList()),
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

            // Case 1: Live early addMessage arrives BEFORE sendMessageConfirmed while pending is undispatched.
            val pngEarly = encodePng(30, 40, 0xFF2288EE.toInt())
            val enteredSender = CompletableDeferred<Unit>()
            store.imageMessageSenderForTest = { _, _, _, _, _, _, _, _, _, _, _ ->
                enteredSender.complete(Unit)
                uploadGate.await()
                Result.success(Unit)
            }
            store.sendImage(
                roomId = roomId,
                imageBytes = pngEarly,
                mimeType = "image/png",
                asSticker = true,
            )
            waitUntil { enteredSender.isCompleted }
            val pendingEarlyId = store.messagesFor(roomId).single { it.id.startsWith("pending-") }.id

            now += 1_000L
            val earlyServerEcho = Message(
                id = "srv-early-arrived-1",
                roomId = roomId,
                senderId = selfUin,
                username = "Tester",
                content = "",
                timestamp = "19:20",
                time = now,
                isSelf = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EARLY_1",
                        width = null,
                        height = null,
                        isFace = false,
                    ),
                ),
                clientMsgId = null,
            )
            val afterEarlyEcho = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), earlyServerEcho)
            store.seedStateForTest(rooms = store.rooms, messagesByRoom = mapOf(roomId to afterEarlyEcho))
            assertTrue("Early echo before dispatch leaves pending present until confirmation", store.messagesFor(roomId).any { it.id == pendingEarlyId })
            assertTrue(store.messagesFor(roomId).any { it.id == "srv-early-arrived-1" })

            // Now sendMessageConfirmed arrives -> must immediately settle stranded pendingEarlyId against srv-early-arrived-1!
            store.applySendMessageConfirmed(pendingEarlyId, roomId, "srv-early-arrived-1")
            uploadGate.complete(Unit)

            val afterConfirm = store.messagesFor(roomId)
            assertFalse("applySendMessageConfirmed must remove stranded pending bubble", afterConfirm.any { it.id == pendingEarlyId })
            val settledEarly = afterConfirm.single { it.id == "srv-early-arrived-1" }
            assertTrue("Late sendMessageConfirmed settlement must enrich isFace", settledEarly.files.single().isFace)
            assertEquals(30, settledEarly.files.single().width)
            assertEquals(40, settledEarly.files.single().height)
            val earlyKey = MediaCacheKey.forMessageFile(roomId, "srv-early-arrived-1", settledEarly.files.single())
            waitUntil { cacheStore.getMediaEntry(earlyKey) != null }
            assertArrayEquals(pngEarly, mediaCache.getCachedFile(earlyKey, touchAccess = false)!!.readBytes())
            assertTrue(MediaCacheKey.matchesOwnedLocalFileName(earlyKey, cacheStore.getMediaEntry(earlyKey)!!.localPath))
            assertNull(mediaCache.getCachedFile("pending_img:$pendingEarlyId", touchAccess = false))

            // Case 2: Tier 1/2 authoritative settling against already-settled existingSettledIds in mergeFetchedInitialMessages
            // and applySetMessages, preserving merged metadata/reveal state in byId.
            val pngMerge = encodePng(24, 32, 0xFF9944DD.toInt())
            val dispatched2 = CompletableDeferred<Unit>()
            store.imageMessageSenderForTest = { _, _, _, _, _, _, _, _, _, _, onHttpPostStarted ->
                onHttpPostStarted?.invoke()
                dispatched2.complete(Unit)
                Result.success(Unit)
            }
            store.sendImage(
                roomId = roomId,
                imageBytes = pngMerge,
                mimeType = "image/png",
                asSticker = true,
            )
            waitUntil { dispatched2.isCompleted }
            val pendingMergeId = store.messagesFor(roomId).last { it.id.startsWith("pending-") }.id
            now += 1_000L
            val existingAlreadySettled = Message(
                id = "srv-already-in-window-2",
                roomId = roomId,
                senderId = selfUin,
                username = "Tester",
                content = "",
                timestamp = "19:21",
                time = now,
                isSelf = true,
                deleted = true,
                reveal = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=ALREADY_IN_WIN_2",
                        width = null,
                        height = null,
                        isFace = false,
                    ),
                ),
            )
            val fetchedCopyWithoutReveal = existingAlreadySettled.copy(
                reveal = false,
                clientMsgId = pendingMergeId,
            )
            val mergedWithSettled = store.mergeFetchedInitialMessages(
                roomId = roomId,
                existing = listOf(existingAlreadySettled, store.messagesFor(roomId).first { it.id == pendingMergeId }),
                fetched = listOf(fetchedCopyWithoutReveal),
            )
            assertFalse("Tier 1 authoritative match must settle pending even when server ID is in existingSettledIds", mergedWithSettled.any { it.id == pendingMergeId })
            val settledMerged = mergedWithSettled.single { it.id == "srv-already-in-window-2" }
            assertTrue("Must preserve byId reveal=true state from existing settled message", settledMerged.reveal)
            assertTrue("Must enrich isFace from authoritative pending match", settledMerged.files.single().isFace)
            assertEquals(24, settledMerged.files.single().width)
            assertEquals(32, settledMerged.files.single().height)
            val mergedKey = MediaCacheKey.forMessageFile(roomId, "srv-already-in-window-2", settledMerged.files.single())
            waitUntil { cacheStore.getMediaEntry(mergedKey) != null }
            assertArrayEquals(pngMerge, mediaCache.getCachedFile(mergedKey, touchAccess = false)!!.readBytes())

            // Same check for applySetMessages with FAILED pending (Tier 2 authoritative match against existingSettledIds).
            val pngSet = encodePng(20, 28, 0xFF44AA22.toInt())
            val failedDispatched = CompletableDeferred<Unit>()
            store.imageMessageSenderForTest = { _, _, _, _, _, _, _, _, _, _, onHttpPostStarted ->
                onHttpPostStarted?.invoke()
                failedDispatched.complete(Unit)
                Result.failure(IOException("simulated timeout"))
            }
            store.sendImage(
                roomId = roomId,
                imageBytes = pngSet,
                mimeType = "image/png",
                asSticker = true,
            )
            waitUntil {
                failedDispatched.isCompleted &&
                    store.messagesFor(roomId).any { it.id.startsWith("pending-") && it.sendStatus == SendStatus.FAILED }
            }
            val pendingFailedId = store.messagesFor(roomId).last { it.id.startsWith("pending-") && it.sendStatus == SendStatus.FAILED }.id
            now += 1_000L
            val existingAlreadySettled3 = Message(
                id = "srv-already-in-window-3",
                roomId = roomId,
                senderId = selfUin,
                username = "Tester",
                content = "",
                timestamp = "19:22",
                time = now,
                isSelf = true,
                deleted = true,
                reveal = true,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=ALREADY_IN_WIN_3",
                        width = null,
                        height = null,
                        isFace = false,
                    ),
                ),
            )
            store.seedStateForTest(
                rooms = store.rooms,
                messagesByRoom = mapOf(roomId to listOf(existingAlreadySettled3, store.messagesFor(roomId).first { it.id == pendingFailedId })),
            )
            store.recordConfirmedPendingServerMessageId(pendingFailedId, "srv-already-in-window-3")
            store.applySetMessages(roomId, listOf(existingAlreadySettled3.copy(reveal = false)))
            val afterSet3 = store.messagesFor(roomId)
            assertFalse("Tier 2 authoritative FAILED match must settle even when server ID is in existingSettledIds", afterSet3.any { it.id == pendingFailedId })
            val settledSet3 = afterSet3.single { it.id == "srv-already-in-window-3" }
            assertTrue("applySetMessages must preserve byId reveal=true state", settledSet3.reveal)
            assertTrue("applySetMessages must enrich isFace from authoritative FAILED match", settledSet3.files.single().isFace)
            assertEquals(20, settledSet3.files.single().width)
            assertEquals(28, settledSet3.files.single().height)
            val setKey3 = MediaCacheKey.forMessageFile(roomId, "srv-already-in-window-3", settledSet3.files.single())
            waitUntil { cacheStore.getMediaEntry(setKey3) != null }
            assertArrayEquals(pngSet, mediaCache.getCachedFile(setKey3, touchAccess = false)!!.readBytes())
        } finally {
            if (!uploadGate.isCompleted) uploadGate.complete(Unit)
            store.close()
            mediaCache.close()
            cacheStore.close()
        }
    }
}
