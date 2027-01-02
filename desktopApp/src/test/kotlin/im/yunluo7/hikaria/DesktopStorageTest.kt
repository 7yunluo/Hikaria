// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.DEFAULT_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.DesktopPreferences
import im.yunluo7.hikaria.data.LocalCacheStore
import im.yunluo7.hikaria.data.MAX_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.MAX_EMOJI_PANEL_WIDTH_DP
import im.yunluo7.hikaria.data.MIN_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.MIN_EMOJI_PANEL_WIDTH_DP
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheEntry
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.VideoPlaybackMode
import im.yunluo7.hikaria.data.sanitizeEmojiPanelHeightDp
import im.yunluo7.hikaria.data.sanitizeEmojiPanelWidthDp
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.ChatDateFormatter
import im.yunluo7.hikaria.platform.DesktopPaths
import im.yunluo7.hikaria.ui.chat.applyDesktopEmojiPanelWidthDrag
import im.yunluo7.hikaria.ui.chat.computeDesktopMaxEmojiPanelHeightDp
import im.yunluo7.hikaria.ui.chat.computeDesktopMaxEmojiPanelWidthDp
import im.yunluo7.hikaria.ui.chat.finalizeDesktopEmojiPanelWidthForPersistence
import im.yunluo7.hikaria.ui.chat.resolveDesktopEmojiPanelWidthDp
import im.yunluo7.hikaria.ui.chat.shouldAutoCloseEmojiPanelAfterSend
import im.yunluo7.hikaria.ui.media.DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MAX_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MIN_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DesktopStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun desktopPathsResolvesXdgAndSubdirectories() {
        val paths = DesktopPaths.default(
            osName = "Linux",
            userHome = "/home/tester",
            env = mapOf(
                "XDG_CONFIG_HOME" to "/tmp/xdg-cfg",
                "XDG_DATA_HOME" to "/tmp/xdg-data",
                "XDG_CACHE_HOME" to "/tmp/xdg-cache",
            ),
        )
        assertEquals(File("/tmp/xdg-cfg/hikaria-desktop/preferences.json"), paths.prefsFile)
        assertEquals(File("/tmp/xdg-data/hikaria-desktop/hikaria_cache.db"), paths.cacheDbFile)
        assertEquals(File("/tmp/xdg-cache/hikaria-desktop/media_cache"), paths.mediaCacheDir)
        assertEquals(File("/tmp/xdg-data/hikaria-desktop/wallpapers"), paths.wallpapersDir)
        assertEquals(File("/tmp/xdg-data/hikaria-desktop/local_stickers"), paths.stickersDir)
        assertEquals(File("/tmp/xdg-data/hikaria-desktop/local_sticker_state.json"), paths.stickerStateFile)
        assertEquals(File("/tmp/xdg-data/hikaria-desktop/local_sticker_sync_baseline.json"), paths.stickerSyncBaselineFile)
    }

    @Test
    fun desktopPreferencesRoundTripsClampsAndFallsBackOnCorruptJson() {
        val prefsFile = File(tempFolder.root, "cfg/preferences.json")
        val prefs = DesktopPreferences(prefsFile)

        // Missing file returns defaults
        val initial = prefs.load()
        assertEquals(1.0f, initial.uiScale, 0.001f)
        assertEquals(DEFAULT_CHAT_MEDIA_PREVIEW_SCALE, initial.chatMediaPreviewScale, 0.001f)
        assertTrue(initial.followSystemUiScale)
        assertTrue(initial.enterToSend)
        assertTrue(initial.closeToTray)
        assertTrue(initial.showMessageSeconds)
        assertEquals("", initial.composerPlaceholder)
        assertEquals("输入消息…", initial.effectiveComposerPlaceholder)
        assertFalse(initial.panguEnabled)
        assertTrue(initial.blockedWords.isEmpty())
        assertFalse(initial.customMessageSummaryEnabled)
        assertEquals("", initial.customMessageSummary)
        assertNull(initial.effectiveCustomMessageSummary)
        assertFalse(initial.quoteEnabled)
        assertTrue(initial.autoCheckUpdates)
        assertEquals(VideoPlaybackMode.INTERNAL, initial.videoPlaybackMode)

        // Out-of-range values are clamped on save & load
        prefs.save(
            AppPreferencesState(
                themeMode = ThemeMode.DARK,
                bridgeConfig = BridgeConfig(
                    serverUrl = "https://bridge.example.com",
                    privateKey = "a".repeat(64),
                    extraServerUrls = listOf("https://backup.example.com", "https://slow.example.com"),
                    pinnedServerUrl = "https://backup.example.com",
                ),
                uiScale = 3.5f,
                followSystemUiScale = false,
                chatFontSizeSp = 40f,
                chatMediaPreviewScale = 2.5f,
                enterToSend = false,
                closeToTray = false,
                videoPlaybackMode = VideoPlaybackMode.EXTERNAL,
                bridgeStickerSync = true,
                showMessageSeconds = false,
                composerPlaceholder = "说点什么…\n换行",
                panguEnabled = true,
                blockedWords = listOf(" 可惜 ", "可惜", "", "违禁词\n"),
                customMessageSummaryEnabled = true,
                customMessageSummary = "  [外显]\n${"x".repeat(80)}  ",
                quoteEnabled = true,
                autoCheckUpdates = false,
            ),
        )
        val loaded = prefs.load()
        assertEquals(ThemeMode.DARK, loaded.themeMode)
        assertEquals("https://bridge.example.com", loaded.bridgeConfig.serverUrl)
        assertEquals("a".repeat(64), loaded.bridgeConfig.privateKey)
        assertEquals(
            listOf("https://bridge.example.com", "https://backup.example.com", "https://slow.example.com"),
            loaded.bridgeConfig.serverUrls,
        )
        assertEquals("https://backup.example.com", loaded.bridgeConfig.pinnedServerUrl)
        assertFalse(loaded.bridgeConfig.autoSelectEndpoint)
        assertEquals(2.0f, loaded.uiScale, 0.001f)
        assertFalse(loaded.followSystemUiScale)
        assertEquals(22f, loaded.chatFontSizeSp, 0.001f)
        assertEquals(MAX_CHAT_MEDIA_PREVIEW_SCALE, loaded.chatMediaPreviewScale, 0.001f)
        assertEquals(false, loaded.enterToSend)
        assertEquals(false, loaded.closeToTray)
        assertEquals(VideoPlaybackMode.EXTERNAL, loaded.videoPlaybackMode)
        assertTrue(loaded.bridgeStickerSync)
        assertFalse(loaded.showMessageSeconds)
        assertEquals("说点什么…换行", loaded.composerPlaceholder)
        assertEquals("说点什么…换行", loaded.effectiveComposerPlaceholder)
        assertTrue(loaded.panguEnabled)
        assertEquals(listOf("可惜", "违禁词"), loaded.blockedWords)
        assertTrue(loaded.customMessageSummaryEnabled)
        assertEquals(60, loaded.customMessageSummary.length)
        assertEquals(loaded.customMessageSummary.trim(), loaded.effectiveCustomMessageSummary)
        assertTrue(loaded.quoteEnabled)
        assertFalse(loaded.autoCheckUpdates)

        // Legacy JSON without follow_system_ui_scale infers default vs custom scale
        prefsFile.writeText("""{"ui_scale": 1.0}""")
        val legacyDefault = prefs.load()
        assertTrue(legacyDefault.followSystemUiScale)
        assertEquals(listOf(BridgeConfig.DEFAULT_BRIDGE_URL), legacyDefault.bridgeConfig.serverUrls)
        assertTrue(legacyDefault.bridgeConfig.autoSelectEndpoint)

        prefsFile.writeText("""{"ui_scale": 1.75}""")
        val legacyCustom = prefs.load()
        assertFalse(legacyCustom.followSystemUiScale)
        assertEquals(1.75f, legacyCustom.uiScale, 0.001f)

        // Corrupt JSON falls back safely
        prefsFile.writeText("{not-valid-json")
        val recovered = prefs.load()
        assertEquals(ThemeMode.SYSTEM, recovered.themeMode)
        assertEquals(1.0f, recovered.uiScale, 0.001f)
        assertEquals(DEFAULT_CHAT_MEDIA_PREVIEW_SCALE, recovered.chatMediaPreviewScale, 0.001f)

        // Low out-of-range and valid chat media preview scales clamp/round-trip cleanly
        prefs.save(AppPreferencesState(chatMediaPreviewScale = 0.10f))
        assertEquals(MIN_CHAT_MEDIA_PREVIEW_SCALE, prefs.load().chatMediaPreviewScale, 0.001f)
        prefs.save(AppPreferencesState(chatMediaPreviewScale = 1.25f))
        assertEquals(1.25f, prefs.load().chatMediaPreviewScale, 0.001f)
        assertTrue(recovered.followSystemUiScale)
        assertEquals(VideoPlaybackMode.INTERNAL, recovered.videoPlaybackMode)
        assertEquals(DEFAULT_EMOJI_PANEL_HEIGHT_DP, recovered.emojiPanelHeightDp, 0.001f)
        assertNull(recovered.emojiPanelWidthDp)
        assertFalse(recovered.emojiPanelPinned)
    }

    @Test
    fun desktopEmojiPanelPinPersistsAndControlsAutoClose() {
        val prefsFile = File(tempFolder.root, "emoji-pin-prefs.json")
        val prefs = DesktopPreferences(prefsFile)
        assertFalse(prefs.load().emojiPanelPinned)

        prefs.save(AppPreferencesState(emojiPanelPinned = true))
        assertTrue(prefs.load().emojiPanelPinned)

        prefs.save(AppPreferencesState(emojiPanelPinned = false))
        assertFalse(prefs.load().emojiPanelPinned)

        assertTrue(shouldAutoCloseEmojiPanelAfterSend(isPinned = false))
        assertFalse(shouldAutoCloseEmojiPanelAfterSend(isPinned = true))
    }

    @Test
    fun desktopEmojiPanelHeightPersistsClampedAndBoundsByViewport() {
        val prefsFile = File(tempFolder.root, "emoji-height-prefs.json")
        val prefs = DesktopPreferences(prefsFile)
        assertEquals(DEFAULT_EMOJI_PANEL_HEIGHT_DP, prefs.load().emojiPanelHeightDp, 0.001f)

        prefs.save(AppPreferencesState(emojiPanelHeightDp = 460f))
        assertEquals(460f, prefs.load().emojiPanelHeightDp, 0.001f)

        prefs.save(AppPreferencesState(emojiPanelHeightDp = 999f))
        assertEquals(MAX_EMOJI_PANEL_HEIGHT_DP, prefs.load().emojiPanelHeightDp, 0.001f)

        prefs.save(AppPreferencesState(emojiPanelHeightDp = 120f))
        assertEquals(MIN_EMOJI_PANEL_HEIGHT_DP, prefs.load().emojiPanelHeightDp, 0.001f)

        assertEquals(DEFAULT_EMOJI_PANEL_HEIGHT_DP, sanitizeEmojiPanelHeightDp(Float.NaN), 0.001f)
        assertEquals(MAX_EMOJI_PANEL_HEIGHT_DP, computeDesktopMaxEmojiPanelHeightDp(900f), 0.001f)
        assertEquals(452f, computeDesktopMaxEmojiPanelHeightDp(500f), 0.001f)
        assertEquals(MIN_EMOJI_PANEL_HEIGHT_DP, computeDesktopMaxEmojiPanelHeightDp(250f), 0.001f)
    }

    @Test
    fun desktopEmojiPanelWidthDefaultsToFullChatWidthPersistsClampedAndSnapsBackToFullWidth() {
        val prefsFile = File(tempFolder.root, "emoji-width-prefs.json")
        val prefs = DesktopPreferences(prefsFile)
        assertNull(prefs.load().emojiPanelWidthDp)

        prefs.save(AppPreferencesState(emojiPanelWidthDp = 540f))
        assertEquals(540f, prefs.load().emojiPanelWidthDp!!, 0.001f)

        prefs.save(AppPreferencesState(emojiPanelWidthDp = 120f))
        assertEquals(MIN_EMOJI_PANEL_WIDTH_DP, prefs.load().emojiPanelWidthDp!!, 0.001f)

        prefs.save(AppPreferencesState(emojiPanelWidthDp = 9999f))
        assertEquals(MAX_EMOJI_PANEL_WIDTH_DP, prefs.load().emojiPanelWidthDp!!, 0.001f)

        prefs.save(AppPreferencesState(emojiPanelWidthDp = null))
        assertNull(prefs.load().emojiPanelWidthDp)

        // Split-mode account + global prefs also clears saved width when reset to null.
        val globalFile = File(tempFolder.root, "global-emoji-width.json")
        val accountFile = File(tempFolder.root, "account-emoji-width.json")
        val splitPrefs = DesktopPreferences(accountFile, globalFile)
        splitPrefs.save(AppPreferencesState(emojiPanelWidthDp = 580f))
        assertEquals(580f, splitPrefs.load().emojiPanelWidthDp!!, 0.001f)
        splitPrefs.save(AppPreferencesState(emojiPanelWidthDp = null))
        assertNull(splitPrefs.load().emojiPanelWidthDp)

        assertNull(sanitizeEmojiPanelWidthDp(null))
        assertNull(sanitizeEmojiPanelWidthDp(Float.NaN))
        assertNull(sanitizeEmojiPanelWidthDp(0f))

        assertEquals(880f, computeDesktopMaxEmojiPanelWidthDp(900f), 0.001f)
        assertEquals(0f, computeDesktopMaxEmojiPanelWidthDp(0f), 0.001f)

        assertEquals(880f, resolveDesktopEmojiPanelWidthDp(preferredWidthDp = null, maxWidthDp = 880f)!!, 0.001f)
        assertEquals(500f, resolveDesktopEmojiPanelWidthDp(preferredWidthDp = 500f, maxWidthDp = 880f)!!, 0.001f)
        assertEquals(500f, resolveDesktopEmojiPanelWidthDp(preferredWidthDp = 700f, maxWidthDp = 500f)!!, 0.001f)
        assertEquals(260f, resolveDesktopEmojiPanelWidthDp(preferredWidthDp = null, maxWidthDp = 260f)!!, 0.001f)

        assertEquals(760f, applyDesktopEmojiPanelWidthDrag(currentPreferredWidthDp = null, deltaDp = -120f, maxWidthDp = 880f), 0.001f)
        assertEquals(
            MIN_EMOJI_PANEL_WIDTH_DP,
            applyDesktopEmojiPanelWidthDrag(currentPreferredWidthDp = 350f, deltaDp = -100f, maxWidthDp = 880f),
            0.001f,
        )
        assertEquals(
            880f,
            applyDesktopEmojiPanelWidthDrag(currentPreferredWidthDp = 840f, deltaDp = 120f, maxWidthDp = 880f),
            0.001f,
        )

        assertNull(finalizeDesktopEmojiPanelWidthForPersistence(draggedWidthDp = 877f, maxWidthDp = 880f))
        assertEquals(620f, finalizeDesktopEmojiPanelWidthForPersistence(draggedWidthDp = 620f, maxWidthDp = 880f)!!, 0.001f)
    }

    @Test
    fun localCacheStorePersistsRoomsMessagesSearchAndMediaIndex() {
        val dbFile = File(tempFolder.root, "data/hikaria_cache.db")
        val store = LocalCacheStore(dbFile)
        try {
            val room = Room(
                roomId = -10001L,
                roomName = "测试交流群",
                unreadCount = 2,
                utime = 2000L,
                lastMessage = LastMessage("hello", "12:00", "Alice", 101L),
            )
            store.saveRooms(listOf(room))

            val msgs = (1..5).map { idx ->
                Message(
                    id = "m-$idx",
                    roomId = -10001L,
                    senderId = 100L + idx,
                    username = "User$idx",
                    content = if (idx == 3) "keyword 琉光测试" else "message $idx",
                    timestamp = "12:0$idx",
                    time = idx * 1000L,
                )
            }
            store.upsertRoomMessages(-10001L, msgs)

            val recent = store.loadRecentMessages(-10001L, limit = 3)
            assertEquals(listOf("m-3", "m-4", "m-5"), recent.map { it.id })

            val before = store.loadMessagesBefore(-10001L, beforeTime = 4000L, beforeId = "m-4", limit = 10)
            assertEquals(listOf("m-1", "m-2", "m-3"), before.map { it.id })

            val after = store.loadMessagesAfter(-10001L, afterTime = 2000L, afterId = "m-2", limit = 10)
            assertEquals(listOf("m-3", "m-4", "m-5"), after.map { it.id })

            val around = store.loadMessagesAround(-10001L, "m-3", before = 1, after = 1)
            assertEquals(listOf("m-2", "m-3", "m-4"), around.map { it.id })

            val found = store.searchMessagesLocal(-10001L, "琉光")
            assertEquals(listOf("m-3"), found.map { it.id })

            val media = MediaCacheEntry(
                cacheKey = "k-1",
                roomId = -10001L,
                messageId = "m-1",
                category = MediaCacheCategory.PHOTOS,
                localPath = "photos/a.jpg",
                fileName = "a.jpg",
                mimeType = "image/jpeg",
                sourceUrl = "https://example.com/a.jpg",
                sizeBytes = 1024L,
                createdAt = 1000L,
                lastAccessedAt = 1000L,
            )
            store.upsertMediaEntry(media)
            assertNotNull(store.getMediaEntry("k-1"))
            assertEquals("k-1", store.getMediaEntryByUrl("https://example.com/a.jpg")?.cacheKey)

            store.deleteMediaEntries(listOf("k-1"))
            assertNull(store.getMediaEntry("k-1"))

            val stats = store.databaseStats()
            assertEquals(5, stats.messageCount)
            assertEquals(1, stats.roomCount)
            assertTrue(stats.dbBytes > 0L)

            val snapshot = store.loadSnapshot()
            assertEquals(1, snapshot.rooms.size)
            assertEquals("测试交流群", snapshot.rooms.first().roomName)
        } finally {
            store.close()
        }
    }

    @Test
    fun aliasCachedEntryMovesAllPendingKindsAndDistinctPendingKeysDoNotCollide() {
        val dbFile = File(tempFolder.root, "data/hikaria_cache.db")
        val cacheRoot = File(tempFolder.root, "cache")
        val store = LocalCacheStore(dbFile)
        try {
            val manager = MediaCacheManager(cacheRoot, store)

            val img1Bytes = byteArrayOf(1, 2, 3, 4)
            val img2Bytes = byteArrayOf(5, 6, 7, 8, 9)
            val pendingImgKey1 = "pending_img:pending-sessionA-1000"
            val pendingImgKey2 = "pending_img:pending-sessionB-1000"
            val file1 = manager.putBytes(
                cacheKey = pendingImgKey1,
                roomId = -10001L,
                messageId = "pending-sessionA-1000",
                category = MediaCacheCategory.PHOTOS,
                bytes = img1Bytes,
                suggestedName = null,
                mimeType = "image/jpeg",
            )
            val realImgKey1 = "msg:-10001:srv-1:ord_0"
            assertNotNull(file1)
            assertTrue(manager.aliasCachedEntry(pendingImgKey1, realImgKey1, -10001L, "srv-1", "https://example.com/1.jpg"))
            assertNull(manager.getCachedFile(pendingImgKey1, touchAccess = false))
            val movedFile1 = manager.getCachedFile(realImgKey1, touchAccess = false)
            assertNotNull(movedFile1)
            assertNotEquals(file1!!.absolutePath, movedFile1!!.absolutePath)
            assertTrue(
                MediaCacheKey.matchesOwnedLocalFileName(
                    realImgKey1,
                    store.getMediaEntry(realImgKey1)!!.localPath,
                ),
            )

            val file2 = manager.putBytes(
                cacheKey = pendingImgKey2,
                roomId = -10001L,
                messageId = "pending-sessionB-1000",
                category = MediaCacheCategory.PHOTOS,
                bytes = img2Bytes,
                suggestedName = null,
                mimeType = "image/jpeg",
            )
            assertNotNull(file2)
            assertNotEquals(movedFile1.absolutePath, file2!!.absolutePath)
            assertTrue(movedFile1.readBytes().contentEquals(img1Bytes))
            assertTrue(file2.readBytes().contentEquals(img2Bytes))

            val pendingVoiceKey = "pending_voice:pending-sessionA-1001"
            val realVoiceKey = "msg:-10001:srv-2:ord_0"
            assertNotNull(
                manager.putBytes(
                    cacheKey = pendingVoiceKey,
                    roomId = -10001L,
                    messageId = "pending-sessionA-1001",
                    category = MediaCacheCategory.VOICE,
                    bytes = byteArrayOf(10, 11, 12),
                    suggestedName = null,
                    mimeType = "audio/wav",
                ),
            )
            assertTrue(manager.aliasCachedEntry(pendingVoiceKey, realVoiceKey, -10001L, "srv-2", "https://example.com/v.amr"))
            assertNull(manager.getCachedFile(pendingVoiceKey, touchAccess = false))
            assertNotNull(manager.getCachedFile(realVoiceKey, touchAccess = false))

            val pendingVideoKey = "pending_video:pending-sessionA-1002"
            val realVideoKey = "msg:-10001:srv-3:ord_0"
            assertNotNull(
                manager.putBytes(
                    cacheKey = pendingVideoKey,
                    roomId = -10001L,
                    messageId = "pending-sessionA-1002",
                    category = MediaCacheCategory.VIDEOS,
                    bytes = byteArrayOf(13, 14, 15),
                    suggestedName = "clip.mp4",
                    mimeType = "video/mp4",
                ),
            )
            assertTrue(manager.aliasCachedEntry(pendingVideoKey, realVideoKey, -10001L, "srv-3", "https://example.com/v.mp4"))
            assertNull(manager.getCachedFile(pendingVideoKey, touchAccess = false))
            assertNotNull(manager.getCachedFile(realVideoKey, touchAccess = false))
        } finally {
            store.close()
        }
    }

    @Test
    fun localCacheStoreStripsPrivateChatMentionsOnReload() {
        val dbFile = File(tempFolder.root, "data/private_mention_cache.db")
        val store = LocalCacheStore(dbFile)
        try {
            val privateRoom = Room(
                roomId = 10001L,
                roomName = "好友A",
                unreadCount = 1,
                utime = 1000L,
                mention = MentionType.ME,
                atMessageId = "m-1",
            )
            val groupRoom = Room(
                roomId = -20002L,
                roomName = "群B",
                unreadCount = 1,
                utime = 2000L,
                mention = MentionType.ME,
                atMessageId = "m-2",
            )
            store.saveRooms(listOf(privateRoom, groupRoom))
            val reloadedRooms = store.loadSnapshot().rooms.associateBy { it.roomId }
            assertEquals(MentionType.NONE, reloadedRooms[10001L]?.mention)
            assertNull(reloadedRooms[10001L]?.atMessageId)
            assertEquals(MentionType.ME, reloadedRooms[-20002L]?.mention)
            assertEquals("m-2", reloadedRooms[-20002L]?.atMessageId)

            store.upsertRoomMessages(
                10001L,
                listOf(
                    Message(
                        id = "pm-1",
                        roomId = 10001L,
                        senderId = 10001L,
                        username = "好友A",
                        content = "引用回复",
                        timestamp = "12:00",
                        time = 1000L,
                        mention = MentionType.ME,
                    ),
                ),
            )
            val reloadedMsgs = store.loadRecentMessages(10001L, limit = 10)
            assertEquals(MentionType.NONE, reloadedMsgs.single().mention)
        } finally {
            store.close()
        }
    }

    @Test
    fun deleteAccountStorageRemovesLinkedDirectoryWithoutDeletingExternalTarget() {
        val root = tempFolder.newFolder("acct-symlink-safe")
        val basePaths = DesktopPaths(
            configDir = File(root, "cfg"),
            dataDir = File(root, "data"),
            cacheDir = File(root, "cache"),
        )
        val accountId = "a1122334455"
        val acctPaths = basePaths.forAccount(accountId)
        acctPaths.ensureDirectories()
        acctPaths.stickersDir.delete()

        val externalTarget = tempFolder.newFolder("external-stickers-target")
        val sentinelFile = File(externalTarget, "keep_me.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        var linkCreated = runCatching {
            java.nio.file.Files.createSymbolicLink(acctPaths.stickersDir.toPath(), externalTarget.toPath())
            true
        }.getOrDefault(false)
        if (!linkCreated && System.getProperty("os.name").orEmpty().lowercase().contains("win")) {
            // Windows without Developer Mode still allows unprivileged NTFS directory junctions
            val proc = ProcessBuilder(
                "cmd",
                "/c",
                "mklink",
                "/J",
                acctPaths.stickersDir.absolutePath,
                externalTarget.absolutePath,
            ).redirectErrorStream(true).start()
            proc.inputStream.readBytes()
            linkCreated = proc.waitFor() == 0 && acctPaths.stickersDir.exists()
        }
        org.junit.Assume.assumeTrue("Could not create symlink or junction in test environment", linkCreated)

        basePaths.deleteAccountStorage(accountId)

        assertFalse("Account directory must be deleted", File(basePaths.dataDir, "accounts/$accountId").exists())
        assertTrue("External target directory must remain intact", externalTarget.isDirectory)
        assertTrue("Sentinel file inside external target must NOT be deleted", sentinelFile.isFile)
    }

    @Test
    fun localCacheStoreLoadMessagesAroundMatchesEquivalentMilkyBase64Id() {
        val dbFile = File(tempFolder.root, "data/milky_around_cache.db")
        val store = LocalCacheStore(dbFile)
        try {
            val roomId = -30001L
            // Two 21-byte base64 Milky group IDs: same groupId & messageSeq, reply ID has senderId = 0
            val storedBytes = ByteArray(21).apply {
                this[3] = 1 // groupId = 1
                this[7] = 42 // senderId = 42
                this[11] = 100 // messageSeq = 100
                this[20] = 0 // pktnum = 0
            }
            val queryBytes = storedBytes.copyOf().apply {
                this[7] = 0 // Milky reply ID zeroes senderId
            }
            val storedId = java.util.Base64.getEncoder().encodeToString(storedBytes)
            val queryId = java.util.Base64.getEncoder().encodeToString(queryBytes)
            val baseTime = 1_700_000_000_000L
            store.upsertRoomMessages(
                roomId,
                listOf(
                    Message(id = "before-1", roomId = roomId, senderId = 1L, username = "A", content = "b", timestamp = "10:00", time = baseTime - 2000L),
                    Message(id = storedId, roomId = roomId, senderId = 1L, username = "A", content = "target", timestamp = "10:01", time = baseTime),
                    Message(id = "after-1", roomId = roomId, senderId = 1L, username = "A", content = "a", timestamp = "10:02", time = baseTime + 2000L),
                ),
            )
            val window = store.loadMessagesAround(roomId, queryId, before = 5, after = 5)
            assertEquals(listOf("before-1", storedId, "after-1"), window.map { it.id })
        } finally {
            store.close()
        }
    }

    @Test
    fun mediaCacheManagerClearRoomDeletesDiskFilesEvenBeforeIndexLoadedAndDeduplicatesUsage() {
        val dbFile = File(tempFolder.root, "data/media_clear_cold.db")
        val cacheRoot = File(tempFolder.root, "cache_cold")
        val db = LocalCacheStore(dbFile)
        try {
            val writer = MediaCacheManager(cacheRoot, db)
            val saved = writer.putBytes(
                cacheKey = "msg:-500:m1:ord_0",
                roomId = -500L,
                messageId = "m1",
                category = MediaCacheCategory.PHOTOS,
                bytes = byteArrayOf(1, 2, 3, 4, 5, 6),
                suggestedName = "a.jpg",
                mimeType = "image/jpeg",
            )
            assertNotNull(saved)
            assertTrue(saved!!.isFile)
            // Create an alias pointing to the same physical file in the same room
            assertTrue(
                writer.aliasCachedEntry(
                    fromKey = "msg:-500:m1:ord_0",
                    toKey = "msg:-500:m1:alias",
                    roomId = -500L,
                    messageId = "m1",
                    sourceUrl = "https://example.com/a.jpg",
                ),
            )
            writer.close()

            // Fresh instance with cold indexLoaded == false
            val cold = MediaCacheManager(cacheRoot, db)
            try {
                val usage = cold.computeStorageUsage(
                    rooms = listOf(Room(roomId = -500L, roomName = "群500", utime = 1L)),
                )
                val roomBucket = usage.byRoom.single { it.roomId == -500L }
                assertEquals("Shared localPath must be counted once per room", 6L, roomBucket.totalBytes)

                cold.clearRoomCache(-500L)
                assertFalse("Disk file must be deleted even when clearRoomCache runs before indexLoaded", saved.exists())
            } finally {
                cold.close()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun localCacheStoreCalendarAggregationAndRangeLookupWork() {
        val dbFile = File(tempFolder.root, "data/calendar_cache.db")
        val store = LocalCacheStore(dbFile)
        try {
            val roomId = -901L
            val day1 = java.time.LocalDate.of(2026, 12, 16).toEpochDay()
            val day2 = java.time.LocalDate.of(2026, 12, 18).toEpochDay()
            val (day1Start, day1End) = ChatDateFormatter.dayBoundsMs(day1)
            val (day2Start, day2End) = ChatDateFormatter.dayBoundsMs(day2)
            store.upsertRoomMessages(
                roomId,
                listOf(
                    Message(
                        id = "d1-first",
                        roomId = roomId,
                        senderId = 1L,
                        username = "Alice",
                        content = "hello",
                        timestamp = "09:00",
                        time = day1Start + 60_000L,
                    ),
                    Message(
                        id = "d1-photo",
                        roomId = roomId,
                        senderId = 2L,
                        username = "Bob",
                        content = "",
                        timestamp = "12:00",
                        time = day1Start + 3_600_000L,
                        files = listOf(MessageFile("image/jpeg", "https://example.com/day1.jpg", fid = "fid-d1")),
                    ),
                    Message(
                        id = "d1-deleted",
                        roomId = roomId,
                        senderId = 1L,
                        username = "Alice",
                        content = "recalled",
                        timestamp = "08:00",
                        time = day1Start + 10_000L,
                        deleted = true,
                    ),
                    Message(
                        id = "d2-only",
                        roomId = roomId,
                        senderId = 1L,
                        username = "Alice",
                        content = "today",
                        timestamp = "10:00",
                        time = day2Start + 60_000L,
                    ),
                ),
            )
            val days = store.loadMessageCalendarDaysLocal(roomId)
            assertEquals(2, days.size)
            assertEquals(day1, days[0].epochDay)
            assertEquals("d1-first", days[0].firstMessageId)
            assertEquals(2, days[0].count)
            assertEquals("https://example.com/day1.jpg", days[0].previewImageUrl)
            assertEquals("d1-photo", days[0].previewMessageId)
            assertEquals("fid-d1", days[0].previewFileId)

            assertEquals(day2, days[1].epochDay)
            assertEquals("d2-only", days[1].firstMessageId)
            assertEquals(1, days[1].count)
            assertNull(days[1].previewImageUrl)

            assertEquals("d1-first", store.findFirstMessageIdInRangeLocal(roomId, day1Start, day1End))
            assertEquals("d2-only", store.findFirstMessageIdInRangeLocal(roomId, day2Start, day2End))
            assertNull(store.findFirstMessageIdInRangeLocal(roomId, day1End + 1L, day2Start - 1L))
        } finally {
            store.close()
        }
    }

    @Test
    fun outgoingVideoCacheSurvivesUrlRkeyFidDriftAndRestartPersistence() {
        val dbFile = File(tempFolder.root, "data/outgoing_video_persist.db")
        val cacheRoot = File(tempFolder.root, "cache_outgoing_video").apply { mkdirs() }
        val videoBytes = ByteArray(4096) { ((it * 31) and 0xFF).toByte() }
        val posterBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
        val sourceVideo = File(tempFolder.root, "local_clip.mp4").apply { writeBytes(videoBytes) }
        val roomId = -202601L
        val realMessageId = "srv-video-8848"
        val pendingVideoKey = "pending_video:pending-local-1"
        val pendingPosterKey = MediaCacheKey.videoPosterKeyFor(pendingVideoKey)

        // Echo arrives with blank URL and no fid (e.g. original/file upload or pre-resolved NT video)
        val echoedFile = MessageFile(
            type = "video/mp4",
            url = "",
            name = "local_clip.mp4",
            size = videoBytes.size.toLong(),
            order = 0,
        )
        val initialRealKey = MediaCacheKey.forMessageFile(roomId, realMessageId, echoedFile)
        val initialPosterKey = MediaCacheKey.videoPosterKeyFor(initialRealKey)

        val store1 = LocalCacheStore(dbFile)
        val mgr1 = MediaCacheManager(cacheRootDir = cacheRoot, store = store1)
        try {
            val cachedVideo = mgr1.putFile(
                cacheKey = pendingVideoKey,
                roomId = roomId,
                messageId = "pending-local-1",
                category = MediaCacheCategory.VIDEOS,
                sourceFile = sourceVideo,
                suggestedName = "local_clip.mp4",
                mimeType = "video/mp4",
            )
            assertTrue(cachedVideo.exists())
            assertNotNull(
                mgr1.putBytes(
                    cacheKey = pendingPosterKey,
                    roomId = roomId,
                    messageId = "pending-local-1",
                    category = MediaCacheCategory.VIDEOS,
                    bytes = posterBytes,
                    suggestedName = "poster.jpg",
                    mimeType = "image/jpeg",
                ),
            )

            // Synchronous in-memory fast-path alias leaves zero race window and removes pending_* keys
            assertTrue(mgr1.aliasCachedEntryInMemory(pendingVideoKey, initialRealKey, roomId, realMessageId, echoedFile.url))
            assertTrue(mgr1.aliasCachedEntryInMemory(pendingPosterKey, initialPosterKey, roomId, realMessageId, ""))
            assertFalse(mgr1.isCached(pendingVideoKey))
            assertFalse(mgr1.isCached(pendingPosterKey))
            assertTrue(mgr1.isCached(initialRealKey))
            assertTrue(mgr1.isCached(initialPosterKey))

            // Later URL resolution / rkey rotation / fid update still hits cached local video & poster
            val rotatedUrlFile = echoedFile.copy(
                url = "https://multimedia.nt.qq.com.cn/download?appid=1415&format=origin&orgfmt=t264&spec=0&rkey=ROTATED_1",
                fid = "server-fid-after-refresh",
            )
            val rotatedKey = MediaCacheKey.forMessageFile(roomId, realMessageId, rotatedUrlFile)
            assertNotEquals(initialRealKey, rotatedKey)

            val resolvedVideo = mgr1.getCachedFileForMessageFile(
                roomId = roomId,
                messageId = realMessageId,
                file = rotatedUrlFile,
                resolvedUrl = rotatedUrlFile.url,
                touchAccess = true,
            )
            assertNotNull(resolvedVideo)
            assertTrue(resolvedVideo!!.readBytes().contentEquals(videoBytes))
            assertTrue(mgr1.isCached(rotatedKey))

            val resolvedPoster = mgr1.getCachedPosterForMessageVideo(
                roomId = roomId,
                messageId = realMessageId,
                file = rotatedUrlFile,
                touchAccess = true,
            )
            assertNotNull(resolvedPoster)
            assertTrue(resolvedPoster!!.readBytes().contentEquals(posterBytes))

            // Wait briefly for async SQLite upsert before simulating app restart
            val deadline = System.currentTimeMillis() + 3_000L
            while (System.currentTimeMillis() < deadline &&
                (store1.getMediaEntry(rotatedKey) == null || store1.getMediaEntry(pendingVideoKey) != null)
            ) {
                Thread.sleep(15L)
            }
            assertNotNull(store1.getMediaEntry(rotatedKey))
            assertNull(store1.getMediaEntry(pendingVideoKey))
        } finally {
            mgr1.close()
            store1.close()
        }

        // Reopen fresh LocalCacheStore + MediaCacheManager (simulating cold app restart) with another rkey rotation
        val store2 = LocalCacheStore(dbFile)
        val mgr2 = MediaCacheManager(cacheRootDir = cacheRoot, store = store2)
        try {
            val restartedFile = MessageFile(
                type = "video/mp4",
                url = "https://multimedia.nt.qq.com.cn/download?appid=1415&format=origin&orgfmt=t264&spec=0&rkey=ROTATED_AFTER_RESTART",
                name = "local_clip.mp4",
                size = videoBytes.size.toLong(),
                order = 0,
            )
            val hitAfterRestart = mgr2.getCachedFileForMessageFile(
                roomId = roomId,
                messageId = realMessageId,
                file = restartedFile,
                resolvedUrl = restartedFile.url,
                touchAccess = true,
            )
            assertNotNull(hitAfterRestart)
            assertTrue(hitAfterRestart!!.readBytes().contentEquals(videoBytes))

            val posterAfterRestart = mgr2.getCachedPosterForMessageVideo(
                roomId = roomId,
                messageId = realMessageId,
                file = restartedFile,
                touchAccess = false,
            )
            assertNotNull(posterAfterRestart)
            assertTrue(posterAfterRestart!!.readBytes().contentEquals(posterBytes))

            // Legacy Android-style "pending_vid:" prefix is also moved cleanly on alias
            val legacyPendingKey = "pending_vid:legacy-1"
            val legacyTargetKey = "msg:$roomId:srv-legacy:ord_0"
            assertNotNull(
                mgr2.putBytes(
                    cacheKey = legacyPendingKey,
                    roomId = roomId,
                    messageId = "legacy-1",
                    category = MediaCacheCategory.VIDEOS,
                    bytes = byteArrayOf(7, 8, 9),
                    suggestedName = "legacy.mp4",
                    mimeType = "video/mp4",
                ),
            )
            assertTrue(mgr2.aliasCachedEntry(legacyPendingKey, legacyTargetKey, roomId, "srv-legacy", ""))
            assertFalse(mgr2.isCached(legacyPendingKey))
            assertNotNull(mgr2.getCachedFile(legacyTargetKey, touchAccess = false))
        } finally {
            mgr2.close()
            store2.close()
        }
    }

    @Test
    fun duplicatePrivateMessageIdLookupDoesNotShortCircuitOnUnrelatedExactEntries() {
        fun encodePrivateMessageId(peerId: Long, seq: Long, random: Long, timeSec: Long, flag: Int = 1): String {
            val buf = java.nio.ByteBuffer.allocate(17)
            buf.putInt(peerId.toInt())
            buf.putInt(seq.toInt())
            buf.putInt(random.toInt())
            buf.putInt(timeSec.toInt())
            buf.put(flag.toByte())
            return java.util.Base64.getEncoder().encodeToString(buf.array())
        }

        val dbFile = File(tempFolder.root, "data/dup_id_video.db")
        val cacheRoot = File(tempFolder.root, "cache_dup_id_video").apply { mkdirs() }
        val roomId = 104857601L
        val msgIdA = encodePrivateMessageId(peerId = roomId, seq = 42L, random = 9999L, timeSec = 1_770_000_000L)
        val msgIdB = encodePrivateMessageId(peerId = roomId, seq = 42L, random = 9999L, timeSec = 1_770_000_002L)
        assertNotEquals(msgIdA, msgIdB)

        val videoBytes = ByteArray(2048) { (it and 0xFF).toByte() }
        val posterBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 9, 8, 7)
        val videoFileA = MessageFile(type = "video/mp4", url = "", name = "dm_clip.mp4", size = videoBytes.size.toLong())
        val videoFileB = videoFileA.copy(
            url = "https://multimedia.nt.qq.com.cn/download?appid=1413&rkey=DUP_RKEY&spec=0",
        )
        val videoKeyA = MediaCacheKey.forMessageFile(roomId, msgIdA, videoFileA)
        val posterKeyA = MediaCacheKey.videoPosterKeyFor(videoKeyA)

        val store = LocalCacheStore(dbFile)
        val mgr = MediaCacheManager(cacheRootDir = cacheRoot, store = store)
        try {
            assertNotNull(
                mgr.putBytes(
                    cacheKey = videoKeyA,
                    roomId = roomId,
                    messageId = msgIdA,
                    category = MediaCacheCategory.VIDEOS,
                    bytes = videoBytes,
                    suggestedName = "dm_clip.mp4",
                    mimeType = "video/mp4",
                ),
            )
            assertNotNull(
                mgr.putBytes(
                    cacheKey = posterKeyA,
                    roomId = roomId,
                    messageId = msgIdA,
                    category = MediaCacheCategory.VIDEOS,
                    bytes = posterBytes,
                    suggestedName = "dm_clip_poster.jpg",
                    mimeType = "image/jpeg",
                ),
            )
            // Put an unrelated non-video entry under msgIdB so messageToCacheKeys[roomId to msgIdB] is non-empty
            assertNotNull(
                mgr.putBytes(
                    cacheKey = "msg:$roomId:$msgIdB:img_0",
                    roomId = roomId,
                    messageId = msgIdB,
                    category = MediaCacheCategory.PHOTOS,
                    bytes = byteArrayOf(1, 2, 3, 4),
                    suggestedName = "sidecar.jpg",
                    mimeType = "image/jpeg",
                ),
            )

            // Must NOT short-circuit on msgIdB's exact entries; must fall back to duplicate msgIdA and hit cache
            val hitVideo = mgr.getCachedFileForMessageFile(
                roomId = roomId,
                messageId = msgIdB,
                file = videoFileB,
                resolvedUrl = videoFileB.url,
                touchAccess = true,
            )
            assertNotNull(hitVideo)
            assertTrue(hitVideo!!.readBytes().contentEquals(videoBytes))

            val hitPoster = mgr.getCachedPosterForMessageVideo(
                roomId = roomId,
                messageId = msgIdB,
                file = videoFileB,
                touchAccess = true,
            )
            assertNotNull(hitPoster)
            assertTrue(hitPoster!!.readBytes().contentEquals(posterBytes))
        } finally {
            mgr.close()
            store.close()
        }
    }

    @Test
    fun aliasCachedEntryDuringStartupIndexLoadDoesNotResurrectPendingKey() {
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        repeat(30) { i ->
            val iterRoot = File(tempFolder.root, "startup-race-$i")
            val store = LocalCacheStore(File(iterRoot, "data/hikaria_cache.db"))
            val manager = MediaCacheManager(File(iterRoot, "cache"), store)
            try {
                val pendingKey = "pending_img:pending-race-$i"
                val realKey = "msg:-10001:srv-race-$i:ord_0"
                val file = manager.putBytes(
                    cacheKey = pendingKey,
                    roomId = -10001L,
                    messageId = "pending-race-$i",
                    category = MediaCacheCategory.PHOTOS,
                    bytes = payload,
                    suggestedName = null,
                    mimeType = "image/jpeg",
                )
                assertNotNull(file)
                assertTrue(manager.aliasCachedEntry(pendingKey, realKey, -10001L, "srv-race-$i", "https://example.com/race-$i.jpg"))
                assertNull("Iteration $i resurrected pending key", manager.getCachedFile(pendingKey, touchAccess = false))
                val moved = manager.getCachedFile(realKey, touchAccess = false)
                assertNotNull("Iteration $i lost moved real key", moved)
                assertTrue("Iteration $i bytes mismatch", moved!!.readBytes().contentEquals(payload))
            } finally {
                manager.close()
                store.close()
            }
        }
    }
}
