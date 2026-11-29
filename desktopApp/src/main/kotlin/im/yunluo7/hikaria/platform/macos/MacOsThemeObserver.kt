// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform.macos

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

object MacOsThemeObserver {

    internal fun parseMacOsInterfaceStyleOutput(output: String?): Boolean =
        output?.trim()?.equals("Dark", ignoreCase = true) == true

    fun detectDarkTheme(): Boolean? {
        if (!MacOsNativeBridge.isMacOs()) return null
        MacOsNativeBridge.isDarkTheme()?.let { return it }

        return runCatching {
            val proc = ProcessBuilder("defaults", "read", "-g", "AppleInterfaceStyle")
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val out = proc.inputStream.bufferedReader(StandardCharsets.UTF_8).readText()
            if (proc.waitFor(1500L, TimeUnit.MILLISECONDS) && proc.exitValue() == 0) {
                parseMacOsInterfaceStyleOutput(out)
            } else {
                false
            }
        }.getOrNull()
    }

    fun observeDarkThemeFlow(): Flow<Boolean> = callbackFlow {
        detectDarkTheme()?.let { trySend(it) }
        val registered = if (MacOsNativeBridge.isAvailable()) {
            MacOsNativeBridge.observeThemeChanges { isDark ->
                trySend(isDark)
            }
        } else {
            false
        }
        awaitClose {
            if (registered) {
                MacOsNativeBridge.unobserveThemeChanges()
            }
        }
    }
}
