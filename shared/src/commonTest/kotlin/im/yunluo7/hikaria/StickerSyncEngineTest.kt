// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.DownloadedStickerPayload
import im.yunluo7.hikaria.data.LocalStickerScanner
import im.yunluo7.hikaria.data.StickerSyncBaseline
import im.yunluo7.hikaria.data.StickerSyncBaselineCodec
import im.yunluo7.hikaria.data.StickerSyncBaselineFile
import im.yunluo7.hikaria.data.StickerSyncCoordinator
import im.yunluo7.hikaria.data.StickerSyncFileMeta
import im.yunluo7.hikaria.data.StickerSyncManifest
import im.yunluo7.hikaria.data.StickerSyncTransport
import im.yunluo7.hikaria.data.normalizeSafeStickerPath
import im.yunluo7.hikaria.data.planStickerSync
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StickerSyncEngineTest {

    @Test
    fun pathNormalizationRejectsTraversalAndHiddenFiles() {
        assertEquals("a.png", normalizeSafeStickerPath("a.png"))
        assertEquals("猫猫/b.webp", normalizeSafeStickerPath("猫猫/b.webp"))

        listOf(
            "",
            "/a.png",
            "a/",
            "../a.png",
            "a/../b.png",
            ".hidden.png",
            "a/.DS_Store",
            "a/b/c.png",
            "a\\b.png",
            "x.tmp",
            "~syncthing~x.png",
        ).forEach { bad ->
            assertNull("Expected reject for $bad", normalizeSafeStickerPath(bad))
        }
    }

    @Test
    fun baselineCodecResetsWhenBridgeUrlChanges() {
        val sample = StickerSyncBaseline(
            bridgeKey = "https://bridge-a.example.com",
            files = mapOf("猫猫/a.png" to StickerSyncBaselineFile("sha1", 10L, 1000L)),
            dirs = listOf("猫猫"),
        )
        val encoded = StickerSyncBaselineCodec.encode(sample)
        assertEquals(sample, StickerSyncBaselineCodec.decode(encoded, "https://bridge-a.example.com"))

        val switched = StickerSyncBaselineCodec.decode(encoded, "https://bridge-b.example.com")
        assertEquals("https://bridge-b.example.com", switched.bridgeKey)
        assertTrue(switched.files.isEmpty())
        assertTrue(switched.dirs.isEmpty())
    }

    @Test
    fun threeWaySyncPlansInitialMergeConflictAndDeletionPropagation() {
        val emptyBase = StickerSyncBaseline(bridgeKey = "http://bridge:6789")
        val initial = planStickerSync(
            localFiles = listOf(
                StickerSyncFileMeta("local_only.png", "h1", 10L, 1000L),
                StickerSyncFileMeta("conflict.png", "h_l", 10L, 2000L),
            ),
            localDirs = listOf("本地目录"),
            remoteFiles = listOf(
                StickerSyncFileMeta("remote_only.png", "h2", 10L, 1000L),
                StickerSyncFileMeta("conflict.png", "h_r", 10L, 3000L),
            ),
            remoteDirs = listOf("远端目录"),
            baseline = emptyBase,
        )
        assertEquals(listOf("local_only.png"), initial.uploadFiles.map { it.path })
        assertEquals(listOf("conflict.png", "remote_only.png"), initial.downloadFiles.map { it.path })
        assertTrue(initial.deleteLocalFiles.isEmpty())
        assertTrue(initial.deleteRemoteFiles.isEmpty())
        assertEquals(listOf("本地目录"), initial.createRemoteDirs)
        assertEquals(listOf("远端目录"), initial.createLocalDirs)

        val base = StickerSyncBaseline(
            bridgeKey = "http://bridge:6789",
            files = mapOf(
                "del_l.png" to StickerSyncBaselineFile("h_dl", 10L, 1000L),
                "del_r.png" to StickerSyncBaselineFile("h_dr", 10L, 1000L),
                "mod_vs_del.png" to StickerSyncBaselineFile("h_old", 10L, 1000L),
            ),
            dirs = listOf("dir_del_l", "dir_del_r"),
        )
        val next = planStickerSync(
            localFiles = listOf(
                StickerSyncFileMeta("del_r.png", "h_dr", 10L, 1000L),
                StickerSyncFileMeta("mod_vs_del.png", "h_new", 12L, 2000L),
            ),
            localDirs = listOf("dir_del_r"),
            remoteFiles = listOf(
                StickerSyncFileMeta("del_l.png", "h_dl", 10L, 1000L),
            ),
            remoteDirs = listOf("dir_del_l"),
            baseline = base,
        )
        assertEquals(listOf("del_l.png"), next.deleteRemoteFiles)
        assertEquals(listOf("del_r.png"), next.deleteLocalFiles)
        assertEquals(listOf("mod_vs_del.png"), next.uploadFiles.map { it.path })
        assertEquals(listOf("dir_del_l"), next.deleteRemoteDirs)
        assertEquals(listOf("dir_del_r"), next.deleteLocalDirs)
    }

    @Test
    fun coordinatorSyncsTwoClientsEndToEndAndPropagatesDeletions() = runBlocking {
        val tmp = Files.createTempDirectory("shared_sync_e2e_").toFile()
        try {
            val c1Dir = File(tmp, "c1_stickers")
            val c1Base = File(tmp, "c1_baseline.json")
            val c2Dir = File(tmp, "c2_stickers")
            val c2Base = File(tmp, "c2_baseline.json")

            val pngA = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1)
            val pngB = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 2)

            File(c1Dir, "猫猫").mkdirs()
            File(c1Dir, "猫猫/a.png").writeBytes(pngA)
            c2Dir.mkdirs()
            File(c2Dir, "b.png").writeBytes(pngB)

            val remoteFiles = LinkedHashMap<String, Pair<ByteArray, Long>>()
            val remoteDirs = LinkedHashSet<String>()
            var revision = 1L

            val transport = object : StickerSyncTransport {
                override suspend fun requestToken(): Result<String> = Result.success("tok")

                override suspend fun fetchManifest(): Result<StickerSyncManifest> {
                    val files = remoteFiles.entries.map { (p, v) ->
                        StickerSyncFileMeta(
                            path = p,
                            sha256 = LocalStickerScanner.sha256Bytes(v.first),
                            size = v.first.size.toLong(),
                            mtime = v.second,
                        )
                    }
                    return Result.success(StickerSyncManifest(revision, files, remoteDirs.toList()))
                }

                override suspend fun createDirs(dirs: List<String>): Result<Unit> {
                    remoteDirs.addAll(dirs)
                    revision++
                    return Result.success(Unit)
                }

                override suspend fun deleteEntries(paths: List<String>, dirs: List<String>): Result<Unit> {
                    paths.forEach { remoteFiles.remove(it) }
                    dirs.forEach { remoteDirs.remove(it) }
                    revision++
                    return Result.success(Unit)
                }

                override suspend fun downloadFile(token: String, relPath: String): Result<DownloadedStickerPayload> {
                    val item = remoteFiles[relPath] ?: return Result.failure(IllegalStateException("missing $relPath"))
                    return Result.success(DownloadedStickerPayload(item.first, item.second))
                }

                override suspend fun uploadFile(
                    token: String,
                    relPath: String,
                    bytes: ByteArray,
                    mtime: Long,
                ): Result<StickerSyncFileMeta> {
                    val slash = relPath.indexOf('/')
                    if (slash > 0) remoteDirs.add(relPath.substring(0, slash))
                    remoteFiles[relPath] = bytes.copyOf() to mtime
                    revision++
                    return Result.success(
                        StickerSyncFileMeta(
                            path = relPath,
                            sha256 = LocalStickerScanner.sha256Bytes(bytes),
                            size = bytes.size.toLong(),
                            mtime = mtime,
                        ),
                    )
                }
            }

            val coord1 = StickerSyncCoordinator(c1Dir, c1Base)
            val coord2 = StickerSyncCoordinator(c2Dir, c2Base)

            val r1 = coord1.syncOnce("http://bridge:6789/", transport)
            assertTrue(r1.ok)
            assertEquals(1, r1.uploaded)
            assertFalse(File(c1Dir, "local_sticker_sync_baseline.json").exists())

            val r2 = coord2.syncOnce("http://bridge:6789", transport)
            assertTrue(r2.ok)
            assertEquals(1, r2.uploaded)
            assertEquals(1, r2.downloaded)
            assertTrue(File(c2Dir, "猫猫/a.png").exists())

            val r1b = coord1.syncOnce("http://bridge:6789", transport)
            assertTrue(r1b.ok)
            assertEquals(1, r1b.downloaded)
            assertTrue(File(c1Dir, "b.png").exists())

            // C2 删除 猫猫/a.png -> 同步传播到远端与 C1
            assertTrue(File(c2Dir, "猫猫/a.png").delete())
            val r2del = coord2.syncOnce("http://bridge:6789", transport)
            assertTrue(r2del.ok)
            assertEquals(1, r2del.deletedRemote)
            assertFalse("猫猫/a.png" in remoteFiles)

            val r1del = coord1.syncOnce("http://bridge:6789", transport)
            assertTrue(r1del.ok)
            assertEquals(1, r1del.deletedLocal)
            assertFalse(File(c1Dir, "猫猫/a.png").exists())
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun prunesStaleTombstonesAndIgnoresUnsupportedRemoteFiles() = runBlocking {
        val tmp = Files.createTempDirectory("shared_sync_tombstone_").toFile()
        try {
            val localDir = File(tmp, "stickers")
            val baseFile = File(tmp, "baseline.json")
            val pngA = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 7)

            File(localDir, "猫猫").mkdirs()
            File(localDir, "猫猫/a.png").writeBytes(pngA)

            val remoteFiles = LinkedHashMap<String, Pair<ByteArray, Long>>()
            val remoteDirs = LinkedHashSet<String>()
            val deletedRemotePaths = mutableListOf<String>()

            val transport = object : StickerSyncTransport {
                override suspend fun requestToken(): Result<String> = Result.success("tok")

                override suspend fun fetchManifest(): Result<StickerSyncManifest> {
                    val files = remoteFiles.entries.map { (p, v) ->
                        StickerSyncFileMeta(
                            path = p,
                            sha256 = LocalStickerScanner.sha256Bytes(v.first),
                            size = v.first.size.toLong(),
                            mtime = v.second,
                        )
                    }
                    return Result.success(StickerSyncManifest(1L, files, remoteDirs.toList()))
                }

                override suspend fun createDirs(dirs: List<String>): Result<Unit> {
                    remoteDirs.addAll(dirs)
                    return Result.success(Unit)
                }

                override suspend fun deleteEntries(paths: List<String>, dirs: List<String>): Result<Unit> {
                    deletedRemotePaths.addAll(paths)
                    paths.forEach { remoteFiles.remove(it) }
                    dirs.forEach { remoteDirs.remove(it) }
                    return Result.success(Unit)
                }

                override suspend fun downloadFile(token: String, relPath: String): Result<DownloadedStickerPayload> {
                    val item = remoteFiles[relPath] ?: return Result.failure(IllegalStateException("missing $relPath"))
                    return Result.success(DownloadedStickerPayload(item.first, item.second))
                }

                override suspend fun uploadFile(
                    token: String,
                    relPath: String,
                    bytes: ByteArray,
                    mtime: Long,
                ): Result<StickerSyncFileMeta> {
                    remoteFiles[relPath] = bytes.copyOf() to mtime
                    return Result.success(
                        StickerSyncFileMeta(relPath, LocalStickerScanner.sha256Bytes(bytes), bytes.size.toLong(), mtime),
                    )
                }
            }

            val coord = StickerSyncCoordinator(localDir, baseFile)
            assertTrue(coord.syncOnce("http://bridge:6789", transport).ok)

            // Remote contains an unsupported .txt file: must not be downloaded or later deleted remotely.
            remoteFiles["notes.txt"] = "hello".toByteArray() to 1000L
            assertTrue(coord.syncOnce("http://bridge:6789", transport).ok)
            assertTrue(coord.syncOnce("http://bridge:6789", transport).ok)
            assertTrue("notes.txt" in remoteFiles)
            assertFalse("notes.txt" in deletedRemotePaths)

            // Delete both locally and remotely, then sync -> baseline tombstone must be pruned.
            assertTrue(File(localDir, "猫猫/a.png").delete())
            assertTrue(File(localDir, "猫猫").delete())
            remoteFiles.remove("猫猫/a.png")
            remoteDirs.remove("猫猫")
            assertTrue(coord.syncOnce("http://bridge:6789", transport).ok)

            // Re-adding the same folder and identical sticker later must upload instead of deleting locally.
            File(localDir, "猫猫").mkdirs()
            File(localDir, "猫猫/a.png").writeBytes(pngA)
            val readd = coord.syncOnce("http://bridge:6789", transport)
            assertTrue(readd.ok)
            assertEquals(1, readd.uploaded)
            assertEquals(0, readd.deletedLocal)
            assertTrue(File(localDir, "猫猫/a.png").exists())
            assertTrue("猫猫/a.png" in remoteFiles)
        } finally {
            tmp.deleteRecursively()
        }
    }
}
