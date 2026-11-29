// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import java.io.File
import java.util.Locale

class DesktopPaths(
    val configDir: File,
    val dataDir: File,
    val cacheDir: File,
) {
    val prefsFile: File get() = File(configDir, "preferences.json")
    val cacheDbFile: File get() = File(dataDir, "hikaria_cache.db")
    val mediaCacheDir: File get() = File(cacheDir, "media_cache")
    val wallpapersDir: File get() = File(dataDir, "wallpapers")
    val stickersDir: File get() = File(dataDir, "local_stickers")
    val stickerStateFile: File get() = File(dataDir, "local_sticker_state.json")
    val stickerSyncBaselineFile: File get() = File(dataDir, "local_sticker_sync_baseline.json")

    fun ensureDirectories() {
        configDir.mkdirs()
        dataDir.mkdirs()
        cacheDir.mkdirs()
        mediaCacheDir.mkdirs()
        wallpapersDir.mkdirs()
        // 兼容用户将 stickersDir 软链接到 Icalingua 等外部目录，已存在时不覆盖或重建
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
