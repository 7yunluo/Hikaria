// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import com.sun.jna.CallbackReference
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.GDI32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LPARAM
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.POINT
import com.sun.jna.platform.win32.WinDef.RECT
import com.sun.jna.platform.win32.WinDef.WPARAM
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.Frame
import java.awt.Window
import java.util.concurrent.ConcurrentHashMap

internal const val WINDOW_CORNER_RADIUS_DP = 14

private const val DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19
private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
private const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
private const val DWMWCP_DEFAULT = 0
private const val DWMWCP_ROUND = 2
private const val WM_GETMINMAXINFO = 0x0024
private const val GWLP_WNDPROC = -4

internal data class Win32MaximizeBounds(
    val offsetX: Int,
    val offsetY: Int,
    val width: Int,
    val height: Int,
)

internal fun computeWin32MaximizeBounds(
    monitorLeft: Int,
    monitorTop: Int,
    workLeft: Int,
    workTop: Int,
    workRight: Int,
    workBottom: Int,
): Win32MaximizeBounds? {
    val width = workRight - workLeft
    val height = workBottom - workTop
    if (width <= 0 || height <= 0) return null
    return Win32MaximizeBounds(
        offsetX = workLeft - monitorLeft,
        offsetY = workTop - monitorTop,
        width = width,
        height = height,
    )
}

@Structure.FieldOrder(
    "ptReserved",
    "ptMaxSize",
    "ptMaxPosition",
    "ptMinTrackSize",
    "ptMaxTrackSize",
)
internal class Win32MinMaxInfo(pointer: Pointer) : Structure(pointer) {
    @JvmField var ptReserved: POINT = POINT()
    @JvmField var ptMaxSize: POINT = POINT()
    @JvmField var ptMaxPosition: POINT = POINT()
    @JvmField var ptMinTrackSize: POINT = POINT()
    @JvmField var ptMaxTrackSize: POINT = POINT()

    init {
        read()
    }
}

private class MaximizeWorkAreaHookEntry(
    val hwndValue: Long,
    val hwnd: HWND,
    @Volatile var originalWndProc: Pointer?,
    val callback: WinUser.WindowProc,
    @Volatile var detached: Boolean = false,
)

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
    private data class AppliedCornerState(
        val dwmSupported: Boolean,
        val roundedCorners: Boolean,
        val widthPx: Int = -1,
        val heightPx: Int = -1,
    )

    private val appliedCornerStates = ConcurrentHashMap<Long, AppliedCornerState>()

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
        applyCornerPreferenceForHwnd(window, hwnd, Pointer.nativeValue(ptr), roundedCorners, forceDwm = true)
    }

    fun applyWindowCornerRegion(
        window: Window,
        roundedCorners: Boolean,
    ) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        val hwndValue = Pointer.nativeValue(ptr)
        val cached = appliedCornerStates[hwndValue]
        // Windows 11 原生 DWM 圆角在窗口缩放时自动保持，无需在每次 componentResized 重复调用 DWM/SetWindowRgn
        if (cached != null && cached.dwmSupported && cached.roundedCorners == roundedCorners) {
            return
        }
        applyCornerPreferenceForHwnd(window, HWND(ptr), hwndValue, roundedCorners, forceDwm = false)
    }

    private fun applyCornerPreferenceForHwnd(
        window: Window,
        hwnd: HWND,
        hwndValue: Long,
        roundedCorners: Boolean,
        forceDwm: Boolean,
    ) {
        val cached = appliedCornerStates[hwndValue]
        val tryDwm = forceDwm || cached == null || cached.dwmSupported
        val cornerHr = if (tryDwm) {
            val cornerValue = IntByReference(if (roundedCorners) DWMWCP_ROUND else DWMWCP_DEFAULT)
            runCatching {
                LazyDwmApi.instance.DwmSetWindowAttribute(
                    hwnd = hwnd,
                    dwAttribute = DWMWA_WINDOW_CORNER_PREFERENCE,
                    pvAttribute = cornerValue,
                    cbAttribute = Int.SIZE_BYTES,
                )
            }.getOrDefault(-1)
        } else {
            -1
        }

        if (cornerHr == 0) {
            if (cached == null || !cached.dwmSupported || cached.roundedCorners != roundedCorners) {
                runCatching { User32.INSTANCE.SetWindowRgn(hwnd, null, true) }
            }
            appliedCornerStates[hwndValue] = AppliedCornerState(
                dwmSupported = true,
                roundedCorners = roundedCorners,
            )
        } else {
            applyWindows10RoundedRegion(window, hwnd, hwndValue, roundedCorners)
        }
    }

    private fun applyWindows10RoundedRegion(
        window: Window,
        hwnd: HWND,
        hwndValue: Long,
        roundedCorners: Boolean,
    ) {
        val prev = appliedCornerStates[hwndValue]
        if (!roundedCorners) {
            if (prev == null || prev.roundedCorners) {
                runCatching { User32.INSTANCE.SetWindowRgn(hwnd, null, true) }
            }
            appliedCornerStates[hwndValue] = AppliedCornerState(
                dwmSupported = false,
                roundedCorners = false,
            )
            return
        }
        runCatching {
            val rect = RECT()
            if (!User32.INSTANCE.GetWindowRect(hwnd, rect)) return@runCatching
            val w = rect.right - rect.left
            val h = rect.bottom - rect.top
            if (prev != null && !prev.dwmSupported && prev.roundedCorners && prev.widthPx == w && prev.heightPx == h) {
                return@runCatching
            }
            val scale = window.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0
            val arc = computeRoundRectArcPx(w, h, WINDOW_CORNER_RADIUS_DP, scale) ?: return@runCatching
            val rgn = GDI32.INSTANCE.CreateRoundRectRgn(0, 0, w + 1, h + 1, arc, arc) ?: return@runCatching
            val applied = User32.INSTANCE.SetWindowRgn(hwnd, rgn, true)
            if (applied == 0) {
                GDI32.INSTANCE.DeleteObject(rgn)
            } else {
                appliedCornerStates[hwndValue] = AppliedCornerState(
                    dwmSupported = false,
                    roundedCorners = true,
                    widthPx = w,
                    heightPx = h,
                )
            }
        }
    }

    private val maximizeWorkAreaHooks = ConcurrentHashMap<Long, MaximizeWorkAreaHookEntry>()
    // 当窗口已被其他子类继续挂接而暂时无法安全摘除 WNDPROC 时，保留对 JNA 回调的强引用直至 WM_NCDESTROY
    private val retiredMaximizeWorkAreaHooks = ConcurrentHashMap.newKeySet<MaximizeWorkAreaHookEntry>()

    // 为无边框窗口挂接系统最大化消息处理，使最大化尺寸贴合当前显示器的工作区
    fun installMaximizeWorkAreaHook(window: Window) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val frame = window as? Frame ?: return
        if (!frame.isUndecorated) return
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        attachMaximizeWorkAreaHook(HWND(ptr))
    }

    fun uninstallMaximizeWorkAreaHook(window: Window) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        val entry = maximizeWorkAreaHooks[Pointer.nativeValue(ptr)] ?: return
        detachMaximizeWorkAreaHook(entry)
    }

    private fun attachMaximizeWorkAreaHook(hwnd: HWND): Boolean {
        val hwndValue = Pointer.nativeValue(hwnd.pointer)
        if (maximizeWorkAreaHooks.containsKey(hwndValue)) return true
        val initialProc = runCatching {
            User32.INSTANCE.GetWindowLongPtr(hwnd, GWLP_WNDPROC)?.toPointer()
        }.getOrNull() ?: return false

        lateinit var entry: MaximizeWorkAreaHookEntry
        val wndProc = WinUser.WindowProc { msgHwnd, uMsg, wParam, lParam ->
            handleMaximizeWorkAreaMessage(entry, msgHwnd, uMsg, wParam, lParam)
        }
        entry = MaximizeWorkAreaHookEntry(
            hwndValue = hwndValue,
            hwnd = hwnd,
            originalWndProc = initialProc,
            callback = wndProc,
        )

        val callbackPtr = CallbackReference.getFunctionPointer(wndProc)
        if (maximizeWorkAreaHooks.putIfAbsent(hwndValue, entry) != null) return true

        val prevProc = runCatching {
            User32.INSTANCE.SetWindowLongPtr(hwnd, GWLP_WNDPROC, callbackPtr)
        }.getOrNull()
        if (prevProc == null || Pointer.nativeValue(prevProc) == 0L) {
            maximizeWorkAreaHooks.remove(hwndValue, entry)
            return false
        }
        entry.originalWndProc = prevProc
        return true
    }

    private fun handleMaximizeWorkAreaMessage(
        entry: MaximizeWorkAreaHookEntry,
        hwnd: HWND,
        uMsg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): LRESULT {
        if (uMsg == WM_NCDESTROY) {
            detachMaximizeWorkAreaHook(entry, destroying = true)
            return callOriginalMaximizeWorkAreaProc(entry, hwnd, uMsg, wParam, lParam)
        }
        if (entry.detached) {
            return callOriginalMaximizeWorkAreaProc(entry, hwnd, uMsg, wParam, lParam)
        }
        val result = callOriginalMaximizeWorkAreaProc(entry, hwnd, uMsg, wParam, lParam)
        if (uMsg == WM_GETMINMAXINFO) {
            runCatching { applyWorkAreaMaximizeBounds(hwnd, lParam) }
        }
        return result
    }

    private fun applyWorkAreaMaximizeBounds(hwnd: HWND, lParam: LPARAM): Boolean {
        val monitor = User32.INSTANCE.MonitorFromWindow(
            hwnd,
            WinUser.MONITOR_DEFAULTTONEAREST,
        ) ?: return false
        val monitorInfo = WinUser.MONITORINFO().apply { cbSize = size() }
        if (!User32.INSTANCE.GetMonitorInfo(monitor, monitorInfo).booleanValue()) return false
        val bounds = computeWin32MaximizeBounds(
            monitorLeft = monitorInfo.rcMonitor.left,
            monitorTop = monitorInfo.rcMonitor.top,
            workLeft = monitorInfo.rcWork.left,
            workTop = monitorInfo.rcWork.top,
            workRight = monitorInfo.rcWork.right,
            workBottom = monitorInfo.rcWork.bottom,
        ) ?: return false

        val info = Win32MinMaxInfo(Pointer(lParam.toLong()))
        info.ptMaxPosition.x = bounds.offsetX
        info.ptMaxPosition.y = bounds.offsetY
        info.ptMaxSize.x = bounds.width
        info.ptMaxSize.y = bounds.height
        info.write()
        return true
    }

    private fun detachMaximizeWorkAreaHook(entry: MaximizeWorkAreaHookEntry, destroying: Boolean = false) {
        entry.detached = true
        maximizeWorkAreaHooks.remove(entry.hwndValue, entry)
        appliedCornerStates.remove(entry.hwndValue)
        val orig = entry.originalWndProc
        var restored = false
        if (orig != null) {
            runCatching {
                val current = User32.INSTANCE.GetWindowLongPtr(entry.hwnd, GWLP_WNDPROC)?.toPointer()
                val mine = CallbackReference.getFunctionPointer(entry.callback)
                if (current != null && Pointer.nativeValue(current) == Pointer.nativeValue(mine)) {
                    User32.INSTANCE.SetWindowLongPtr(entry.hwnd, GWLP_WNDPROC, orig)
                    restored = true
                }
            }
        }
        if (destroying || restored) {
            retiredMaximizeWorkAreaHooks.remove(entry)
        } else {
            retiredMaximizeWorkAreaHooks.add(entry)
        }
    }

    private fun callOriginalMaximizeWorkAreaProc(
        entry: MaximizeWorkAreaHookEntry,
        hwnd: HWND,
        uMsg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): LRESULT {
        val orig = entry.originalWndProc ?: return LRESULT(0)
        return User32.INSTANCE.CallWindowProc(orig, hwnd, uMsg, wParam, lParam)
    }
}
