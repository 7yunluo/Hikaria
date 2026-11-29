// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform.macos

import javax.swing.SwingUtilities

enum class MacOsMicAuthStatus(val code: Int) {
    UNAVAILABLE(-1),
    NOT_DETERMINED(0),
    RESTRICTED(1),
    DENIED(2),
    AUTHORIZED(3),
    ;

    companion object {
        fun fromNativeCode(code: Int): MacOsMicAuthStatus =
            entries.firstOrNull { it.code == code } ?: UNAVAILABLE
    }
}

object MacOsAudioPermission {
    private const val PRIVACY_MIC_URL =
        "x-apple.systempreferences:com.apple.preference.security?Privacy_Microphone"

    fun checkStatus(): MacOsMicAuthStatus {
        if (!MacOsNativeBridge.isAvailable()) return MacOsMicAuthStatus.UNAVAILABLE
        return MacOsMicAuthStatus.fromNativeCode(MacOsNativeBridge.micAuthStatus())
    }

    fun requestAccess(onResult: (Boolean) -> Unit) {
        if (!MacOsNativeBridge.isAvailable()) {
            SwingUtilities.invokeLater { onResult(true) }
            return
        }
        val started = MacOsNativeBridge.micRequestAccess { granted ->
            SwingUtilities.invokeLater { onResult(granted) }
        }
        if (!started) {
            SwingUtilities.invokeLater { onResult(false) }
        }
    }

    fun openMicrophoneSettings(): Boolean {
        if (!MacOsNativeBridge.isMacOs()) return false
        if (MacOsNativeBridge.isAvailable() && MacOsNativeBridge.openMicSettings()) {
            return true
        }
        return runCatching {
            ProcessBuilder("open", PRIVACY_MIC_URL).start()
            true
        }.getOrDefault(false)
    }
}
