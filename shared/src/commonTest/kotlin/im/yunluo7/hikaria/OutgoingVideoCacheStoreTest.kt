// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.OutgoingVideoCacheStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class OutgoingVideoCacheStoreTest {

    @Test
    fun buildsDeterministicCacheKeyAndComputesSha256() {
        val dir = Files.createTempDirectory("hikaria-vid-cache-hash-").toFile()
        try {
            val file = File(dir, "input.mp4").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
            val h1 = OutgoingVideoCacheStore.computeFileSha256Hex(file)
            val h2 = OutgoingVideoCacheStore.computeFileSha256Hex(file)
            assertEquals(64, h1.length)
            assertEquals(h1, h2)
            assertEquals(
                "${OutgoingVideoCacheStore.PROFILE_VERSION}_$h1",
                OutgoingVideoCacheStore.buildCacheKey(h1),
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun cachesCompressedVideoAndEvictsLruEntriesByCountAndBytes() {
        val dir = Files.createTempDirectory("hikaria-vid-cache-lru-").toFile()
        try {
            val cacheDir = File(dir, "cache")
            val store = OutgoingVideoCacheStore(
                cacheDir = cacheDir,
                maxEntries = 3,
                maxTotalBytes = 250L,
            )

            val src1 = File(dir, "c1.mp4").apply { writeBytes(ByteArray(100) { 1 }) }
            val src2 = File(dir, "c2.mp4").apply { writeBytes(ByteArray(100) { 2 }) }
            val src3 = File(dir, "c3.mp4").apply { writeBytes(ByteArray(100) { 3 }) }

            val key1 = OutgoingVideoCacheStore.buildCacheKey("a".repeat(64))
            val key2 = OutgoingVideoCacheStore.buildCacheKey("b".repeat(64))
            val key3 = OutgoingVideoCacheStore.buildCacheKey("c".repeat(64))

            val p1 = store.putCompressedFile(key1, src1)
            Thread.sleep(20L)
            val p2 = store.putCompressedFile(key2, src2)
            p1.setLastModified(System.currentTimeMillis() - 5000L)
            p2.setLastModified(System.currentTimeMillis() - 4000L)

            // Touch key1 so key2 becomes oldest
            val hit1 = store.getCachedFile(key1)
            assertNotNull(hit1)
            hit1!!.setLastModified(System.currentTimeMillis() - 100L)

            val p3 = store.putCompressedFile(key3, src3)
            assertTrue(p3.exists())
            assertArrayEquals(ByteArray(100) { 3 }, p3.readBytes())

            // 3 * 100 = 300 > 250 maxTotalBytes => oldest (key2) evicted
            assertNull(store.getCachedFile(key2))
            assertNotNull(store.getCachedFile(key1))
            assertNotNull(store.getCachedFile(key3))

            // Corrupt 0-byte file should return null
            File(cacheDir, "$key1.mp4").writeBytes(ByteArray(0))
            assertNull(store.getCachedFile(key1))
        } finally {
            dir.deleteRecursively()
        }
    }
}
