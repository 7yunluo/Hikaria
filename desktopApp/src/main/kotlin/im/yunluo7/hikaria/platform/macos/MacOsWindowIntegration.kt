// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform.macos

import com.sun.jna.Native
import im.yunluo7.hikaria.ui.theme.ThemeMode
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import java.awt.Frame
import java.awt.Window
import javax.swing.RootPaneContainer

data class MacOsSafeInsets(
    val topRowPaddingDp: Int,
    val trafficLightDragStripDp: Int,
    val isFusedTitleBar: Boolean,
)

object MacOsWindowIntegration {

    fun resolveTrafficLightSafeInsets(
        isMacOs: Boolean,
        titleBarMode: WindowTitleBarMode,
        isFullscreen: Boolean,
    ): MacOsSafeInsets {
        val fused = isMacOs && titleBarMode == WindowTitleBarMode.NATIVE
        if (!fused) {
            return MacOsSafeInsets(
                topRowPaddingDp = 8,
                trafficLightDragStripDp = 0,
                isFusedTitleBar = false,
            )
        }
        if (isFullscreen) {
            return MacOsSafeInsets(
                topRowPaddingDp = 8,
                trafficLightDragStripDp = 0,
                isFusedTitleBar = true,
            )
        }
        return MacOsSafeInsets(
            topRowPaddingDp = 30,
            trafficLightDragStripDp = 30,
            isFusedTitleBar = true,
        )
    }

    fun applyWindowAppearance(
        window: Window,
        titleBarMode: WindowTitleBarMode,
        themeMode: ThemeMode,
        isDark: Boolean,
        onFullscreenChanged: (Boolean) -> Unit,
    ) {
        if (!MacOsNativeBridge.isMacOs()) return

        val isFused = titleBarMode == WindowTitleBarMode.NATIVE
        if (window is RootPaneContainer) {
            val rootPane = window.rootPane
            rootPane.putClientProperty("apple.awt.fullWindowContent", isFused)
            rootPane.putClientProperty("apple.awt.transparentTitleBar", isFused)
            rootPane.putClientProperty("apple.awt.windowTitleVisible", !isFused)
        }

        val nativePtr = runCatching { Native.getComponentPointer(window) }
            .getOrNull()
            ?.let { PointerValueHelper.toLong(it) }
            ?: 0L

        MacOsNativeBridge.windowConfigure(
            nsWindowPtr = nativePtr,
            titleBarMode = if (isFused) 0 else 1,
            isDark = isDark,
            followSystemTheme = themeMode == ThemeMode.SYSTEM,
            onFullscreenChanged = onFullscreenChanged,
        )
    }

    fun performZoom(window: Window) {
        if (MacOsNativeBridge.isAvailable()) {
            val nativePtr = runCatching { Native.getComponentPointer(window) }
                .getOrNull()
                ?.let { PointerValueHelper.toLong(it) }
                ?: 0L
            MacOsNativeBridge.windowPerformZoom(nativePtr)
            return
        }
        val frame = window as? Frame ?: return
        frame.extendedState = if ((frame.extendedState and Frame.MAXIMIZED_BOTH) != 0) {
            frame.extendedState and Frame.MAXIMIZED_BOTH.inv()
        } else {
            frame.extendedState or Frame.MAXIMIZED_BOTH
        }
    }

    fun toggleFullscreen(window: Window) {
        if (MacOsNativeBridge.isAvailable()) {
            val nativePtr = runCatching { Native.getComponentPointer(window) }
                .getOrNull()
                ?.let { PointerValueHelper.toLong(it) }
                ?: 0L
            MacOsNativeBridge.windowToggleFullscreen(nativePtr)
        } else {
            performZoom(window)
        }
    }
}

private object PointerValueHelper {
    fun toLong(pointer: com.sun.jna.Pointer): Long = com.sun.jna.Pointer.nativeValue(pointer)
}
