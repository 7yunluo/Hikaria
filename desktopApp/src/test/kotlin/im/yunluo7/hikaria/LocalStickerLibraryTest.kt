// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.DEFAULT_LOCAL_STICKER_PACK_ID
import im.yunluo7.hikaria.data.DEFAULT_LOCAL_STICKER_PACK_NAME
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_LOCAL_EMPTY
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_PACK_PREFIX
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_QQ_FACE
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_RECENT
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_ROAMING
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_SEARCH
import im.yunluo7.hikaria.data.LocalStickerPack
import im.yunluo7.hikaria.data.LocalStickerLibrary
import im.yunluo7.hikaria.data.LocalStickerState
import im.yunluo7.hikaria.data.LocalStickerStateCodec
import im.yunluo7.hikaria.data.RecentStickerEntry
import im.yunluo7.hikaria.data.deleteLastComposerToken
import im.yunluo7.hikaria.data.extensionForStickerMime
import im.yunluo7.hikaria.data.guessStickerMimeType
import im.yunluo7.hikaria.data.isSupportedStickerExtension
import im.yunluo7.hikaria.data.normalizePackName
import im.yunluo7.hikaria.data.recordRecentFaceId
import im.yunluo7.hikaria.data.recordRecentStickerEntry
import im.yunluo7.hikaria.ui.chat.applyComposerBackspace
import im.yunluo7.hikaria.ui.chat.encodeEmojiPanelTabKey
import im.yunluo7.hikaria.ui.chat.resolveEmojiPanelPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LocalStickerLibraryTest {

    private fun newTestLibrary(tempDir: File): Pair<File, LocalStickerLibrary> {
        val stickersDir = File(tempDir, "stickers")
        val stateFile = File(tempDir, "local_sticker_state.json")
        return stickersDir to LocalStickerLibrary(stickersDir, stateFile)
    }

    @Test
    fun stateCodecRoundTripsIncludingRootPackRecentsAndHandlesMalformedJson() {
        val sample = LocalStickerState(
            recentFaceIds = listOf(14, 109, 66),
            recentStickers = listOf(
                RecentStickerEntry.Remote(url = "https://example.com/a.gif", thumbnailUrl = "https://example.com/a_t.png", usedAt = 200L),
                RecentStickerEntry.Local(packId = DEFAULT_LOCAL_STICKER_PACK_ID, stickerId = "root.webp", fileName = "root.webp", mimeType = "image/webp", usedAt = 150L),
                RecentStickerEntry.Local(packId = "猫猫表情", stickerId = "s1.webp", fileName = "s1.webp", mimeType = "image/webp", usedAt = 100L),
            ),
            lastPanelTabKey = EMOJI_PANEL_TAB_RECENT,
            packOrder = listOf(DEFAULT_LOCAL_STICKER_PACK_ID, "猫猫表情"),
        )
        val encoded = LocalStickerStateCodec.encode(sample)
        val decoded = LocalStickerStateCodec.decode(encoded)
        assertEquals(sample, decoded)

        assertEquals(LocalStickerState(), LocalStickerStateCodec.decode(""))
        assertEquals(LocalStickerState(), LocalStickerStateCodec.decode("{bad json"))
    }

    @Test
    fun deleteLastComposerTokenRemovesQqFaceTokensAndUnicodeCodePoints() {
        assertEquals("", deleteLastComposerToken(""))
        assertEquals("hello ", deleteLastComposerToken("hello [Face: 14]"))
        assertEquals("", deleteLastComposerToken("[Face: 109]"))
        assertEquals("[Face: 14]", deleteLastComposerToken("[Face: 14][Face: 109]"))
        assertEquals("hi ", deleteLastComposerToken("hi 👍"))
        assertEquals("ab", deleteLastComposerToken("abc"))
    }

    @Test
    fun recentFaceRecordingDeduplicatesMovesToFrontAndCaps() {
        var recents = emptyList<Int>()
        for (i in 1..25) {
            recents = recordRecentFaceId(recents, i, maxSize = 21)
        }
        assertEquals(21, recents.size)
        assertEquals(25, recents.first())
        assertEquals(5, recents.last())

        val bumped = recordRecentFaceId(recents, 10, maxSize = 21)
        assertEquals(21, bumped.size)
        assertEquals(10, bumped.first())
        assertEquals(1, bumped.count { it == 10 })
    }

    @Test
    fun extensionMimeAndPackNameHelpersWork() {
        assertTrue(isSupportedStickerExtension("cat.PNG"))
        assertTrue(isSupportedStickerExtension("dance.webp"))
        assertTrue(isSupportedStickerExtension("meme.gif"))
        assertFalse(isSupportedStickerExtension("readme.txt"))

        assertEquals("image/gif", guessStickerMimeType("a.gif"))
        assertEquals("image/webp", guessStickerMimeType("a.webp"))
        assertEquals("image/jpeg", guessStickerMimeType("unknown", "image/jpg"))

        assertEquals(".gif", extensionForStickerMime("image/gif"))
        assertEquals(".webp", extensionForStickerMime("image/webp"))
        assertEquals(".jpg", extensionForStickerMime("image/jpeg"))

        assertEquals("本地表情", normalizePackName("   "))
        assertEquals("FunBox 表情包", normalizePackName("  FunBox   表情包 "))
        assertEquals("a_b_c", normalizePackName("a/b:c"))
        assertEquals(24, normalizePackName("a".repeat(40)).length)
    }

    @Test
    fun localStickerLibraryCrudPersistsAsIcalinguaDirectoriesWithoutIndexJson() {
        val tempDir = Files.createTempDirectory("local_sticker_test_").toFile()
        try {
            val (stickersDir, lib) = newTestLibrary(tempDir)
            val (_, pack1) = lib.createPack("第一组")
            val (_, pack2) = lib.createPack("第二组")
            assertEquals("第一组", pack1.id)
            assertEquals("第二组", pack2.id)
            assertTrue(File(stickersDir, "第一组").isDirectory)
            assertTrue(File(stickersDir, "第二组").isDirectory)

            val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            val (_, entry) = lib.saveBytesToPack(
                bytes = pngHeader,
                fileNameHint = "smile.png",
                mimeType = "image/png",
                targetPackId = pack1.id,
            )
            assertTrue(lib.stickerFile(pack1.id, entry.fileName).exists())

            lib.renamePack("第一组", "日常表情")
            assertFalse(File(stickersDir, "第一组").exists())
            assertTrue(File(stickersDir, "日常表情").isDirectory)

            lib.movePack("第二组", -1)
            lib.recordRecentFace(66)
            lib.recordRecentLocalSticker("日常表情", entry)

            // stickers 目录内绝不能有 index.json 或状态文件，避免 Syncthing 冲突
            assertFalse(File(stickersDir, "index.json").exists())
            assertFalse(File(stickersDir, "local_sticker_state.json").exists())
            assertFalse(File(stickersDir, "packs").exists())

            val reloaded = LocalStickerLibrary(stickersDir, File(tempDir, "local_sticker_state.json")).loadIndex()
            assertEquals(listOf(66), reloaded.recentFaceIds)
            assertEquals(listOf("第二组", "日常表情"), reloaded.packs.map { it.id })
            assertEquals("日常表情", reloaded.packs[1].name)
            assertEquals(1, reloaded.packs[1].stickers.size)

            lib.deleteSticker("日常表情", entry.id)
            assertFalse(lib.stickerFile("日常表情", entry.fileName).exists())
            assertEquals(0, lib.loadIndex().packs.first { it.id == "日常表情" }.stickers.size)

            lib.deletePack("第二组")
            assertFalse(File(stickersDir, "第二组").exists())
            assertEquals(listOf("日常表情"), lib.loadIndex().packs.map { it.id })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun readsIcalinguaDirectoryLayoutDirectlyAndProtectsDefaultRootPack() {
        val tempDir = Files.createTempDirectory("icalingua_layout_test_").toFile()
        try {
            val (stickersDir, lib) = newTestLibrary(tempDir)
            stickersDir.mkdirs()

            val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            val gif = "GIF89a123".toByteArray()
            val webp = "RIFF1234WEBP".toByteArray()

            // Icalingua++ 根目录默认表情 + 无扩展名早期表情 + Syncthing/系统隐藏文件
            File(stickersDir, "root_newer.png").apply {
                writeBytes(png)
                setLastModified(20_000L)
            }
            File(stickersDir, "legacy_no_ext").apply {
                writeBytes(gif)
                setLastModified(10_000L)
            }
            File(stickersDir, ".DS_Store").writeBytes(png)
            File(stickersDir, ".nomedia").writeText("")
            File(stickersDir, ".stignore").writeText("*.tmp")
            File(stickersDir, ".syncthing.abc.tmp").writeBytes(png)
            File(stickersDir, "~syncthing~root_newer.png.tmp").writeBytes(png)
            File(stickersDir, "notes.txt").writeText("ignored")
            File(stickersDir, ".stfolder").mkdirs()

            // Icalingua++ 命名子目录
            val catDir = File(stickersDir, "猫猫").apply { mkdirs() }
            File(catDir, "cat.webp").writeBytes(webp)
            File(catDir, ".DS_Store").writeBytes(png)
            val emptyDir = File(stickersDir, "空分组").apply { mkdirs() }
            assertTrue(emptyDir.isDirectory)

            val loaded = lib.loadIndex()
            assertEquals(listOf("", "猫猫", "空分组"), loaded.packs.map { it.id })
            assertEquals(DEFAULT_LOCAL_STICKER_PACK_NAME, loaded.packs[0].name)
            assertEquals(listOf("root_newer.png", "legacy_no_ext"), loaded.packs[0].stickers.map { it.fileName })
            assertEquals("image/gif", loaded.packs[0].stickers[1].mimeType)
            assertEquals(listOf("cat.webp"), loaded.packs[1].stickers.map { it.fileName })

            // 默认分组保存到根目录，支持记录最近使用并重载保留
            val (afterSave, savedRoot) = lib.saveBytesToPack(png, "added.png", "image/png", targetPackId = null, prepend = true)
            assertTrue(File(stickersDir, savedRoot.fileName).exists())
            assertEquals(savedRoot.fileName, afterSave.packs[0].stickers.first().fileName)
            lib.recordRecentLocalSticker(DEFAULT_LOCAL_STICKER_PACK_ID, savedRoot)
            val afterRecent = LocalStickerLibrary(stickersDir, File(tempDir, "local_sticker_state.json")).loadIndex()
            assertEquals(1, afterRecent.recentStickers.size)

            // 默认分组不可重命名
            var renameFailed = false
            runCatching { lib.renamePack(DEFAULT_LOCAL_STICKER_PACK_ID, "新名字") }
                .onFailure { renameFailed = true }
            assertTrue(renameFailed)

            // 删除默认分组仅清理根目录图片文件，不得删除子目录或 .stfolder/.stignore
            val afterDeleteDefault = lib.deletePack(DEFAULT_LOCAL_STICKER_PACK_ID)
            assertEquals(listOf("猫猫", "空分组"), afterDeleteDefault.packs.map { it.id })
            assertTrue(File(stickersDir, "猫猫/cat.webp").exists())
            assertTrue(File(stickersDir, ".stfolder").isDirectory)
            assertTrue(File(stickersDir, ".stignore").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun worksThroughSymlinkedStickersDir() {
        val tempDir = Files.createTempDirectory("symlink_sticker_test_").toFile()
        try {
            val externalIcalinguaDir = File(tempDir, "icalingua_stickers").apply { mkdirs() }
            val animeDir = File(externalIcalinguaDir, "番剧").apply { mkdirs() }
            val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            File(animeDir, "01.png").writeBytes(png)

            val symlinkPath = File(tempDir, "hikaria_local_stickers").toPath()
            var linkCreated = runCatching {
                Files.createSymbolicLink(symlinkPath, externalIcalinguaDir.toPath())
                true
            }.getOrDefault(false)
            if (!linkCreated && System.getProperty("os.name").orEmpty().lowercase().contains("win")) {
                val proc = ProcessBuilder(
                    "cmd",
                    "/c",
                    "mklink",
                    "/J",
                    symlinkPath.toFile().absolutePath,
                    externalIcalinguaDir.absolutePath,
                ).redirectErrorStream(true).start()
                proc.inputStream.readBytes()
                linkCreated = proc.waitFor() == 0 && symlinkPath.toFile().exists()
            }
            org.junit.Assume.assumeTrue("Could not create symlink or junction in test environment", linkCreated)

            val lib = LocalStickerLibrary(symlinkPath.toFile(), File(tempDir, "local_sticker_state.json"))
            val idx = lib.loadIndex()
            assertEquals(listOf("番剧"), idx.packs.map { it.id })
            assertEquals(listOf("01.png"), idx.packs[0].stickers.map { it.fileName })

            val (_, saved) = lib.saveBytesToPack(png, "02.png", "image/png", targetPackId = "番剧", prepend = true)
            assertTrue(File(animeDir, saved.fileName).exists())
            assertFalse(File(externalIcalinguaDir, "index.json").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun migratesLegacyIndexJsonAndPacksIntoIcalinguaDirectories() {
        val tempDir = Files.createTempDirectory("legacy_migrate_test_").toFile()
        try {
            val (stickersDir, lib) = newTestLibrary(tempDir)
            val legacyPacks = File(stickersDir, "packs").apply { mkdirs() }
            val packDir = File(legacyPacks, "uuidpack01").apply { mkdirs() }
            val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            File(packDir, "a1.png").writeBytes(png)
            File(packDir, "a2.png").writeBytes(png)

            val legacyJson = """
                {
                  "recentFaceIds": [14, 66],
                  "recentStickers": [
                    {"type": "local", "packId": "uuidpack01", "stickerId": "s1", "fileName": "a1.png", "mimeType": "image/png", "usedAt": 500}
                  ],
                  "packs": [
                    {
                      "id": "uuidpack01",
                      "name": "老版本合集",
                      "createdAt": 1000,
                      "updatedAt": 2000,
                      "stickers": [
                        {"id": "s1", "fileName": "a1.png", "mimeType": "image/png", "addedAt": 1100},
                        {"id": "s2", "fileName": "a2.png", "mimeType": "image/png", "addedAt": 1200}
                      ]
                    }
                  ],
                  "lastPanelTabKey": "pack:uuidpack01"
                }
            """.trimIndent()
            File(stickersDir, "index.json").writeText(legacyJson)

            val migrated = lib.loadIndex()
            assertFalse(File(stickersDir, "index.json").exists())
            assertFalse(File(stickersDir, "packs").exists())
            assertTrue(File(stickersDir, "老版本合集/a1.png").exists())
            assertTrue(File(stickersDir, "老版本合集/a2.png").exists())
            assertEquals(listOf("老版本合集"), migrated.packs.map { it.id })
            assertEquals(listOf("a1.png", "a2.png"), migrated.packs[0].stickers.map { it.fileName })
            assertEquals(listOf(14, 66), migrated.recentFaceIds)
            assertEquals("${EMOJI_PANEL_TAB_PACK_PREFIX}老版本合集", migrated.lastPanelTabKey)
            val localRecent = migrated.recentStickers.single() as RecentStickerEntry.Local
            assertEquals("老版本合集", localRecent.packId)
            assertEquals("a1.png", localRecent.stickerId)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun saveBytesToPackSupportsPrependToHeadAndNewPackCreation() {
        val tempDir = Files.createTempDirectory("local_sticker_prepend_test_").toFile()
        try {
            val (_, lib) = newTestLibrary(tempDir)
            val (_, pack) = lib.createPack("合集A")
            val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

            val (_, first) = lib.saveBytesToPack(pngHeader, "1.png", "image/png", targetPackId = pack.id, prepend = false)
            val (_, second) = lib.saveBytesToPack(pngHeader, "2.png", "image/png", targetPackId = pack.id, prepend = false)
            val (_, headEntry) = lib.saveBytesToPack(pngHeader, "3.png", "image/png", targetPackId = pack.id, prepend = true)

            val loadedPack = lib.loadIndex().packs.first { it.id == pack.id }
            assertEquals(listOf(headEntry.id, first.id, second.id), loadedPack.stickers.map { it.id })

            val (afterNewPack, createdEntry) = lib.saveBytesToPack(
                bytes = pngHeader,
                fileNameHint = "4.png",
                mimeType = "image/png",
                targetPackId = null,
                newPackName = "新合集",
                prepend = true,
            )
            val newPack = afterNewPack.packs.firstOrNull { it.name == "新合集" }
            assertTrue(newPack != null)
            assertEquals(listOf(createdEntry.id), newPack!!.stickers.map { it.id })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun emojiPanelTabResolutionRoundTripsAndFallsBackWhenPackMissing() {
        val packs = listOf(
            LocalStickerPack("p1", "Pack-1", 100L, 100L, emptyList()),
            LocalStickerPack("p2", "Pack-2", 100L, 100L, emptyList()),
        )

        listOf(
            EMOJI_PANEL_TAB_QQ_FACE to 0,
            EMOJI_PANEL_TAB_ROAMING to 1,
            EMOJI_PANEL_TAB_RECENT to 2,
            EMOJI_PANEL_TAB_SEARCH to 3,
            "${EMOJI_PANEL_TAB_PACK_PREFIX}p1" to 4,
            "${EMOJI_PANEL_TAB_PACK_PREFIX}p2" to 5,
        ).forEach { (key, expectedPage) ->
            val page = resolveEmojiPanelPage(key, packs)
            assertEquals(expectedPage, page)
            assertEquals(key, encodeEmojiPanelTabKey(page, packs))
        }

        assertEquals(0, resolveEmojiPanelPage("${EMOJI_PANEL_TAB_PACK_PREFIX}deleted", packs))
        assertEquals(4, resolveEmojiPanelPage(EMOJI_PANEL_TAB_LOCAL_EMPTY, emptyList()))
        assertEquals(EMOJI_PANEL_TAB_LOCAL_EMPTY, encodeEmojiPanelTabKey(4, emptyList()))
    }

    @Test
    fun recentStickersCodecAndLibraryCrudAndPruningWork() {
        val sample = LocalStickerState(
            recentFaceIds = listOf(14),
            recentStickers = listOf(
                RecentStickerEntry.Remote(url = "https://example.com/a.gif", thumbnailUrl = "https://example.com/a_t.png", usedAt = 200L),
                RecentStickerEntry.Local(packId = "p1", stickerId = "s1.webp", fileName = "s1.webp", mimeType = "image/webp", usedAt = 100L),
            ),
            lastPanelTabKey = EMOJI_PANEL_TAB_RECENT,
        )
        assertEquals(sample, LocalStickerStateCodec.decode(LocalStickerStateCodec.encode(sample)))

        var recents = emptyList<RecentStickerEntry>()
        for (i in 1..5) {
            recents = recordRecentStickerEntry(
                recents,
                RecentStickerEntry.Remote("https://example.com/$i.png"),
                maxSize = 3,
            )
        }
        assertEquals(3, recents.size)
        assertEquals("remote:https://example.com/5.png", recents.first().key)
        recents = recordRecentStickerEntry(recents, RecentStickerEntry.Remote("https://example.com/3.png"), maxSize = 3)
        assertEquals(3, recents.size)
        assertEquals("remote:https://example.com/3.png", recents.first().key)

        val tempDir = Files.createTempDirectory("local_recent_sticker_test_").toFile()
        try {
            val (_, lib) = newTestLibrary(tempDir)
            val (_, pack1) = lib.createPack("合集1")
            val (_, pack2) = lib.createPack("合集2")
            val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            val (_, e1) = lib.saveBytesToPack(png, "1.png", "image/png", targetPackId = pack1.id)
            val (_, e2) = lib.saveBytesToPack(png, "2.png", "image/png", targetPackId = pack2.id)

            lib.recordRecentRemoteSticker("https://example.com/r1.png")
            lib.recordRecentLocalSticker(pack1.id, e1)
            lib.recordRecentLocalSticker(pack2.id, e2)
            assertEquals(3, lib.loadIndex().recentStickers.size)

            lib.deleteSticker(pack1.id, e1.id)
            assertEquals(
                listOf("local:${pack2.id}:${e2.id}", "remote:https://example.com/r1.png"),
                lib.loadIndex().recentStickers.map { it.key },
            )

            lib.deletePack(pack2.id)
            assertEquals(
                listOf("remote:https://example.com/r1.png"),
                lib.loadIndex().recentStickers.map { it.key },
            )

            lib.removeRecentSticker("remote:https://example.com/r1.png")
            assertTrue(lib.loadIndex().recentStickers.isEmpty())

            lib.recordRecentRemoteSticker("https://example.com/r2.png")
            assertEquals(1, lib.loadIndex().recentStickers.size)
            lib.clearRecentStickers()
            assertTrue(lib.loadIndex().recentStickers.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun applyComposerBackspaceRespectsCursorSelectionAndFaceTokens() {
        assertEquals("" to 0, applyComposerBackspace("", 0, 0))
        assertEquals("abc" to 0, applyComposerBackspace("abc", 0, 0))
        assertEquals("hello " to 6, applyComposerBackspace("hello [Face: 14]", 16, 16))
        assertEquals("hi  there" to 3, applyComposerBackspace("hi [Face: 109] there", 14, 14))
        assertEquals("hi " to 3, applyComposerBackspace("hi 👍", 5, 5))
        assertEquals("ac" to 1, applyComposerBackspace("abc", 1, 2))
    }

    @Test
    fun importImagesFromFilesImportsValidImagesAndSkipsNonImages() {
        val tempDir = Files.createTempDirectory("local_sticker_files_test_").toFile()
        val srcDir = Files.createTempDirectory("local_sticker_src_").toFile()
        try {
            val (_, lib) = newTestLibrary(tempDir)
            val png = File(srcDir, "a.png").apply {
                writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
            }
            val gif = File(srcDir, "b.gif").apply {
                writeBytes("GIF89a...".toByteArray())
            }
            val txt = File(srcDir, "notes.txt").apply {
                writeText("not an image")
            }

            val res1 = lib.importImagesFromFiles(listOf(png, gif, txt), newPackName = "自选表情")
            assertEquals(2, res1.importedCount)
            assertEquals(1, res1.skippedCount)
            assertEquals("自选表情", res1.pack.name)
            assertEquals(2, res1.pack.stickers.size)

            val webp = File(srcDir, "c.webp").apply {
                writeBytes("RIFF1234WEBP".toByteArray())
            }
            val res2 = lib.importImagesFromFiles(listOf(webp), targetPackId = res1.pack.id)
            assertEquals(1, res2.importedCount)
            assertEquals(3, res2.pack.stickers.size)
        } finally {
            tempDir.deleteRecursively()
            srcDir.deleteRecursively()
        }
    }

    @Test
    fun importFromZipFileImportsImagesAndSkipsJunkEntries() {
        val tempDir = Files.createTempDirectory("local_sticker_zip_test_").toFile()
        val zipFile = File.createTempFile("funbox_test_", ".zip")
        try {
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(ZipEntry("sub/cat.png"))
                zos.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("__MACOSX/._cat.png"))
                zos.write(byteArrayOf(1, 2, 3))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry(".DS_Store"))
                zos.write(byteArrayOf(1, 2, 3))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("readme.md"))
                zos.write("hello".toByteArray())
                zos.closeEntry()
            }

            val (_, lib) = newTestLibrary(tempDir)
            val res = lib.importFromZipFile(zipFile, newPackName = "压缩包表情")
            assertEquals("压缩包表情", res.pack.name)
            assertEquals(1, res.importedCount)
            assertEquals(1, res.skippedCount)
            assertEquals(1, res.pack.stickers.size)
        } finally {
            zipFile.delete()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun importFromDirectoryImportsNestedImagesAndSkipsHiddenAndNonImages() {
        val tempDir = Files.createTempDirectory("local_sticker_dir_lib_").toFile()
        val sourceDir = Files.createTempDirectory("我的表情包").toFile()
        try {
            File(sourceDir, "01.png").writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
            File(sourceDir, "nested").apply { mkdirs() }
            File(sourceDir, "nested/02.gif").writeBytes("GIF89a...".toByteArray())
            File(sourceDir, ".hidden").apply { mkdirs() }
            File(sourceDir, ".hidden/03.png").writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
            File(sourceDir, "ignore.txt").writeText("ignored")

            val (_, lib) = newTestLibrary(tempDir)
            val res = lib.importFromDirectory(sourceDir)
            assertEquals(2, res.importedCount)
            assertEquals(1, res.skippedCount)
            assertEquals(2, res.pack.stickers.size)
        } finally {
            sourceDir.deleteRecursively()
            tempDir.deleteRecursively()
        }
    }
}
