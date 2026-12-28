// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.DesktopAccountRegistryStore
import im.yunluo7.hikaria.data.DesktopPreferences
import im.yunluo7.hikaria.data.LEGACY_ACCOUNT_ID
import im.yunluo7.hikaria.data.LocalCacheStore
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.platform.DesktopPaths
import im.yunluo7.hikaria.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DesktopMultiAccountTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createBasePaths(): DesktopPaths = DesktopPaths(
        configDir = File(tempFolder.root, "cfg"),
        dataDir = File(tempFolder.root, "data"),
        cacheDir = File(tempFolder.root, "cache"),
    ).apply { ensureDirectories() }

    @Test
    fun desktopPathsIsolatesLegacyAndNewAccounts() {
        val base = createBasePaths()
        val legacy = base.forAccount(LEGACY_ACCOUNT_ID)
        val alt = base.forAccount("a0123456789")

        assertTrue(legacy.isLegacyAccount)
        assertFalse(alt.isLegacyAccount)
        assertEquals(File(base.configDir, "preferences.json"), legacy.prefsFile)
        assertEquals(File(base.configDir, "preferences-a0123456789.json"), alt.prefsFile)
        assertEquals(File(base.dataDir, "hikaria_cache.db"), legacy.cacheDbFile)
        assertEquals(File(base.dataDir, "hikaria_cache_a0123456789.db"), alt.cacheDbFile)
        assertEquals(File(base.cacheDir, "media_cache"), legacy.mediaCacheDir)
        assertEquals(File(base.cacheDir, "media_cache_a0123456789"), alt.mediaCacheDir)
        assertNotEquals(legacy.wallpapersDir, alt.wallpapersDir)
        assertNotEquals(legacy.stickersDir, alt.stickersDir)
        assertNotEquals(legacy.stickerStateFile, alt.stickerStateFile)
        assertNotEquals(legacy.stickerSyncBaselineFile, alt.stickerSyncBaselineFile)
    }

    @Test
    fun desktopPreferencesSplitsGlobalAndScopedFieldsSafely() {
        val base = createBasePaths()
        val legacyPaths = base.forAccount(LEGACY_ACCOUNT_ID).apply { ensureDirectories() }
        val altPaths = base.forAccount("a0123456789").apply { ensureDirectories() }

        val legacyPrefs = DesktopPreferences(legacyPaths.prefsFile, legacyPaths.globalPrefsFile)
        val altPrefs = DesktopPreferences(altPaths.prefsFile, altPaths.globalPrefsFile)

        legacyPrefs.save(
            AppPreferencesState(
                themeMode = ThemeMode.DARK,
                uiScale = 1.25f,
                windowWidthDp = 1320f,
                quoteEnabled = true,
                autoCheckUpdates = false,
                bridgeConfig = BridgeConfig(serverUrl = "https://legacy.example", privateKey = "a".repeat(64)),
                antiRecallEnabled = true,
                blockedWords = listOf("spoiler"),
                customMessageSummaryEnabled = true,
                customMessageSummary = "[主账号外显]",
                playedVoiceIds = setOf("v1"),
                roomChatWallpapers = mapOf(
                    100L to ChatWallpaper(type = ChatWallpaperType.SOLID, primaryColor = 0xFF112233.toInt()),
                ),
            ),
        )

        val altInitial = altPrefs.load()
        // Global appearance & window settings are inherited from global preferences.json
        assertEquals(ThemeMode.DARK, altInitial.themeMode)
        assertEquals(1.25f, altInitial.uiScale, 0.001f)
        assertEquals(1320f, altInitial.windowWidthDp, 0.001f)
        assertTrue(altInitial.quoteEnabled)
        assertFalse(altInitial.autoCheckUpdates)
        // Account-scoped settings start isolated/clean
        assertEquals("", altInitial.bridgeConfig.privateKey)
        assertFalse(altInitial.antiRecallEnabled)
        assertTrue(altInitial.blockedWords.isEmpty())
        assertFalse(altInitial.customMessageSummaryEnabled)
        assertEquals("", altInitial.customMessageSummary)
        assertTrue(altInitial.playedVoiceIds.isEmpty())
        assertTrue(altInitial.roomChatWallpapers.isEmpty())

        altPrefs.save(
            altInitial.copy(
                themeMode = ThemeMode.LIGHT,
                bridgeConfig = BridgeConfig(serverUrl = "https://alt.example", privateKey = "b".repeat(64)),
                blockedWords = listOf("ads"),
                antiRecallEnabled = false,
            ),
        )

        // Saving account B propagates global themeMode to legacy A without clobbering A's scoped data
        val legacyReloaded = legacyPrefs.load()
        assertEquals(ThemeMode.LIGHT, legacyReloaded.themeMode)
        assertEquals("https://legacy.example", legacyReloaded.bridgeConfig.serverUrl)
        assertEquals("a".repeat(64), legacyReloaded.bridgeConfig.privateKey)
        assertTrue(legacyReloaded.antiRecallEnabled)
        assertEquals(listOf("spoiler"), legacyReloaded.blockedWords)
        assertTrue(legacyReloaded.customMessageSummaryEnabled)
        assertEquals("[主账号外显]", legacyReloaded.customMessageSummary)
        assertEquals(setOf("v1"), legacyReloaded.playedVoiceIds)
        assertEquals(1, legacyReloaded.roomChatWallpapers.size)

        val altReloaded = altPrefs.load()
        assertEquals("https://alt.example", altReloaded.bridgeConfig.serverUrl)
        assertEquals("b".repeat(64), altReloaded.bridgeConfig.privateKey)
        assertEquals(listOf("ads"), altReloaded.blockedWords)
    }

    @Test
    fun registryStoreMigratesLegacyServerUrlAndDeleteCleansNonLegacyFiles() {
        val base = createBasePaths()
        val legacyPrefs = DesktopPreferences(base.globalPrefsFile)
        legacyPrefs.save(
            AppPreferencesState(
                bridgeConfig = BridgeConfig(serverUrl = "https://my-bridge.example", privateKey = "c".repeat(64)),
            ),
        )

        val registryStore = DesktopAccountRegistryStore(base.accountsRegistryFile)
        val migrated = registryStore.load(legacyPrefs)
        assertEquals(listOf(LEGACY_ACCOUNT_ID), migrated.accounts.map { it.id })
        assertEquals("https://my-bridge.example", migrated.active.serverUrl)
        assertTrue(base.accountsRegistryFile.exists())

        val altPaths = base.forAccount("a9999999999").apply { ensureDirectories() }
        altPaths.prefsFile.writeText("{}")
        altPaths.cacheDbFile.writeText("db")
        File(altPaths.mediaCacheDir, "item.bin").writeText("media")

        base.deleteAccountStorage("a9999999999")
        assertFalse(altPaths.prefsFile.exists())
        assertFalse(altPaths.cacheDbFile.exists())
        assertFalse(altPaths.mediaCacheDir.exists())
        assertTrue(base.globalPrefsFile.exists())
        assertTrue(base.accountsRegistryFile.exists())
    }

    @Test
    fun multipleAppStoreInstancesKeepStateAndDatabaseIsolatedAndCloseSafely() {
        val base = createBasePaths()
        val p1 = base.forAccount(LEGACY_ACCOUNT_ID).apply { ensureDirectories() }
        val p2 = base.forAccount("a1111111111").apply { ensureDirectories() }

        val cache1 = LocalCacheStore(p1.cacheDbFile).apply {
            saveRooms(listOf(Room(roomId = 1001L, roomName = "Account1Room", lastMessage = LastMessage("hi", "10:00", "A"))))
        }
        val cache2 = LocalCacheStore(p2.cacheDbFile).apply {
            saveRooms(listOf(Room(roomId = 2002L, roomName = "Account2Room", lastMessage = LastMessage("yo", "10:01", "B"))))
        }

        val store1 = AppStore(
            prefs = DesktopPreferences(p1.prefsFile, p1.globalPrefsFile),
            paths = p1,
            injectedCacheStore = cache1,
            accountId = p1.accountId,
            mainDispatcher = { it() },
        )
        val store2 = AppStore(
            prefs = DesktopPreferences(p2.prefsFile, p2.globalPrefsFile),
            paths = p2,
            injectedCacheStore = cache2,
            accountId = p2.accountId,
            mainDispatcher = { it() },
        )

        store1.updateRoomQuery("alpha")
        store2.updateRoomQuery("beta")
        assertEquals("alpha", store1.roomQuery)
        assertEquals("beta", store2.roomQuery)
        assertEquals(listOf(1001L), cache1.loadSnapshot().rooms.map { it.roomId })
        assertEquals(listOf(2002L), cache2.loadSnapshot().rooms.map { it.roomId })

        store1.close()
        store1.close() // idempotent
        store2.close()
        store2.close()
    }
}
