// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import im.yunluo7.hikaria.data.DesktopPreferences
import im.yunluo7.hikaria.data.LEGACY_ACCOUNT_ID
import im.yunluo7.hikaria.data.isValidAccountId
import java.io.File
import java.util.Locale

class DesktopPaths(
    val configDir: File,
    val dataDir: File,
    val cacheDir: File,
    val accountId: String = LEGACY_ACCOUNT_ID,
) {
    init {
        require(isValidAccountId(accountId)) { "Invalid account id: $accountId" }
    }

    val isLegacyAccount: Boolean get() = accountId == LEGACY_ACCOUNT_ID

    val accountsRegistryFile: File get() = File(configDir, "accounts.json")
    val globalPrefsFile: File get() = File(configDir, "preferences.json")
    val accountDataDir: File get() = if (isLegacyAccount) dataDir else File(dataDir, "accounts/$accountId")

    val prefsFile: File
        get() = if (isLegacyAccount) globalPrefsFile else File(configDir, "preferences-$accountId.json")
    val cacheDbFile: File
        get() = if (isLegacyAccount) File(dataDir, "hikaria_cache.db") else File(dataDir, "hikaria_cache_$accountId.db")
    val mediaCacheDir: File
        get() = if (isLegacyAccount) File(cacheDir, "media_cache") else File(cacheDir, "media_cache_$accountId")
    val wallpapersDir: File get() = File(accountDataDir, "wallpapers")
    val stickersDir: File get() = File(accountDataDir, "local_stickers")
    val stickerStateFile: File get() = File(accountDataDir, "local_sticker_state.json")
    val stickerSyncBaselineFile: File get() = File(accountDataDir, "local_sticker_sync_baseline.json")

    fun forAccount(id: String): DesktopPaths {
        require(isValidAccountId(id)) { "Invalid account id: $id" }
        return DesktopPaths(
            configDir = configDir,
            dataDir = dataDir,
            cacheDir = cacheDir,
            accountId = id,
        )
    }

    fun deleteAccountStorage(id: String) {
        require(isValidAccountId(id)) { "Invalid account id: $id" }
        val target = forAccount(id)
        runCatching { target.cacheDbFile.delete() }
        runCatching { File("${target.cacheDbFile.absolutePath}-wal").delete() }
        runCatching { File("${target.cacheDbFile.absolutePath}-shm").delete() }
        runCatching { target.mediaCacheDir.deleteRecursively() }
        if (!target.isLegacyAccount) {
            runCatching { target.prefsFile.delete() }
            runCatching { File("${target.prefsFile.absolutePath}.tmp").delete() }
            runCatching { File(dataDir, "accounts/$id").deleteRecursively() }
        } else {
            runCatching { target.wallpapersDir.deleteRecursively() }
            runCatching { target.stickerStateFile.delete() }
            runCatching { target.stickerSyncBaselineFile.delete() }
            runCatching { DesktopPreferences.stripAccountScopedKeys(globalPrefsFile) }
        }
    }

    fun ensureDirectories() {
        configDir.mkdirs()
        dataDir.mkdirs()
        cacheDir.mkdirs()
        mediaCacheDir.mkdirs()
        wallpapersDir.mkdirs()
        stickerStateFile.parentFile?.mkdirs()
        // 兼容用户将 stickersDir 软链接到外部目录，已存在时不覆盖或重建
        if (!stickersDir.exists()) {
            stickersDir.mkdirs()
        }
    }

    companion object {
        private const val APP_DIR_NAME = "hikaria-desktop"

        fun default(
            osName: String = System.getProperty("os.name").orEmpty(),
            userHome: String = System.getProperty("user.home").orEmpty(),
            env: Map<String, String> = System.getenv(),
        ): DesktopPaths {
            val lowerOs = osName.lowercase(Locale.US)
            val homeDir = File(userHome.ifBlank { "." })

            return when {
                lowerOs.contains("mac") || lowerOs.contains("darwin") -> {
                    val appSupport = File(homeDir, "Library/Application Support/$APP_DIR_NAME")
                    val caches = File(homeDir, "Library/Caches/$APP_DIR_NAME")
                    DesktopPaths(
                        configDir = appSupport,
                        dataDir = appSupport,
                        cacheDir = caches,
                    )
                }

                lowerOs.contains("win") -> {
                    val appData = env["APPDATA"]?.takeIf { it.isNotBlank() }?.let(::File)
                        ?: File(homeDir, "AppData/Roaming")
                    val localAppData = env["LOCALAPPDATA"]?.takeIf { it.isNotBlank() }?.let(::File)
                        ?: File(homeDir, "AppData/Local")
                    DesktopPaths(
                        configDir = File(appData, APP_DIR_NAME),
                        dataDir = File(appData, APP_DIR_NAME),
                        cacheDir = File(localAppData, "$APP_DIR_NAME/Cache"),
                    )
                }

                else -> {
                    val xdgConfig = env["XDG_CONFIG_HOME"]?.takeIf { it.isNotBlank() }?.let(::File)
                        ?: File(homeDir, ".config")
                    val xdgData = env["XDG_DATA_HOME"]?.takeIf { it.isNotBlank() }?.let(::File)
                        ?: File(homeDir, ".local/share")
                    val xdgCache = env["XDG_CACHE_HOME"]?.takeIf { it.isNotBlank() }?.let(::File)
                        ?: File(homeDir, ".cache")
                    DesktopPaths(
                        configDir = File(xdgConfig, APP_DIR_NAME),
                        dataDir = File(xdgData, APP_DIR_NAME),
                        cacheDir = File(xdgCache, APP_DIR_NAME),
                    )
                }
            }
        }
    }
}
