// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import com.sun.jna.Native
import com.sun.jna.platform.win32.GDI32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.RECT
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.Window

internal const val WINDOW_CORNER_RADIUS_DP = 14

private const val DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19
private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
private const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
private const val DWMWCP_DEFAULT = 0
private const val DWMWCP_ROUND = 2

internal fun computeRoundRectArcPx(
    widthPx: Int,
    heightPx: Int,
    radiusDp: Int = WINDOW_CORNER_RADIUS_DP,
    scale: Double = 1.0,
): Int? {
    if (widthPx <= 0 || heightPx <= 0 || radiusDp <= 0) return null
    val safeScale = if (scale.isFinite() && scale > 0.0) scale else 1.0
    val desiredArc = (radiusDp * 2.0 * safeScale).toInt().coerceAtLeast(2)
    return desiredArc.coerceAtMost(minOf(widthPx, heightPx))
}

private interface DwmApi : StdCallLibrary {
    fun DwmSetWindowAttribute(
        hwnd: HWND,
        dwAttribute: Int,
        pvAttribute: IntByReference,
        cbAttribute: Int,
    ): Int
}

private object LazyDwmApi {
    val instance: DwmApi by lazy {
        Native.load("dwmapi", DwmApi::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }
}

object WindowsWindowIntegration {
    fun applyWindowAppearance(
        window: Window,
        isDark: Boolean,
        roundedCorners: Boolean,
    ) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        val hwnd = HWND(ptr)
        val darkValue = IntByReference(if (isDark) 1 else 0)
        runCatching {
            val hr = LazyDwmApi.instance.DwmSetWindowAttribute(
                hwnd = hwnd,
                dwAttribute = DWMWA_USE_IMMERSIVE_DARK_MODE,
                pvAttribute = darkValue,
                cbAttribute = Int.SIZE_BYTES,
            )
            if (hr != 0) {
                LazyDwmApi.instance.DwmSetWindowAttribute(
                    hwnd = hwnd,
                    dwAttribute = DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1,
                    pvAttribute = darkValue,
                    cbAttribute = Int.SIZE_BYTES,
                )
            }
        }
        val cornerValue = IntByReference(if (roundedCorners) DWMWCP_ROUND else DWMWCP_DEFAULT)
        val cornerHr = runCatching {
            LazyDwmApi.instance.DwmSetWindowAttribute(
                hwnd = hwnd,
                dwAttribute = DWMWA_WINDOW_CORNER_PREFERENCE,
                pvAttribute = cornerValue,
                cbAttribute = Int.SIZE_BYTES,
            )
        }.getOrDefault(-1)

        if (cornerHr == 0) {
            runCatching { User32.INSTANCE.SetWindowRgn(hwnd, null, true) }
        } else {
            applyWindows10RoundedRegion(window, hwnd, roundedCorners)
        }
    }

    fun applyWindowCornerRegion(
        window: Window,
        roundedCorners: Boolean,
    ) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        val hwnd = HWND(ptr)
        val cornerValue = IntByReference(if (roundedCorners) DWMWCP_ROUND else DWMWCP_DEFAULT)
        val cornerHr = runCatching {
            LazyDwmApi.instance.DwmSetWindowAttribute(
                hwnd = hwnd,
                dwAttribute = DWMWA_WINDOW_CORNER_PREFERENCE,
                pvAttribute = cornerValue,
                cbAttribute = Int.SIZE_BYTES,
            )
        }.getOrDefault(-1)
        if (cornerHr == 0) {
            runCatching { User32.INSTANCE.SetWindowRgn(hwnd, null, true) }
        } else {
            applyWindows10RoundedRegion(window, hwnd, roundedCorners)
        }
    }

    private fun applyWindows10RoundedRegion(
        window: Window,
        hwnd: HWND,
        roundedCorners: Boolean,
    ) {
        if (!roundedCorners) {
            runCatching { User32.INSTANCE.SetWindowRgn(hwnd, null, true) }
            return
        }
        runCatching {
            val rect = RECT()
            if (!User32.INSTANCE.GetWindowRect(hwnd, rect)) return@runCatching
            val w = rect.right - rect.left
            val h = rect.bottom - rect.top
            val scale = window.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0
            val arc = computeRoundRectArcPx(w, h, WINDOW_CORNER_RADIUS_DP, scale) ?: return@runCatching
            val rgn = GDI32.INSTANCE.CreateRoundRectRgn(0, 0, w + 1, h + 1, arc, arc) ?: return@runCatching
            val applied = User32.INSTANCE.SetWindowRgn(hwnd, rgn, true)
            if (applied == 0) {
                GDI32.INSTANCE.DeleteObject(rgn)
            }
        }
    }
}
