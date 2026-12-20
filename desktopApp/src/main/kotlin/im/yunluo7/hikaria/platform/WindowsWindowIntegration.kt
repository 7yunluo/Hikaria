// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.ComposeWindow
import com.sun.jna.CallbackReference
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.GDI32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HBRUSH
import com.sun.jna.platform.win32.WinDef.HDC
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
import java.awt.Canvas
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.Frame
import java.awt.Window
import java.awt.event.MouseEvent
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

internal const val WINDOW_CORNER_RADIUS_DP = 14

private const val DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19
private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
private const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
private const val DWMWCP_DEFAULT = 0
private const val DWMWCP_ROUND = 2

private const val WM_SIZE = 0x0005
private const val SIZE_MINIMIZED = 1L

internal const val WM_ERASEBKGND = 0x0014
private const val WM_GETMINMAXINFO = 0x0024
internal const val WM_NCCALCSIZE = 0x0083
internal const val WM_NCHITTEST = 0x0084
internal const val WM_NCPAINT = 0x0085
internal const val WM_NCACTIVATE = 0x0086
internal const val WM_SYSCOMMAND = 0x0112
internal const val WM_SIZING = 0x0214
internal const val WM_ENTERSIZEMOVE = 0x0231
internal const val WM_EXITSIZEMOVE = 0x0232
internal const val WM_APP_BEGIN_DRAG = 0x8051

internal const val SC_MOVE_CAPTION = 0xF012

private const val SM_SWAPBUTTON = 23
private const val VK_LBUTTON = 0x01
private const val VK_RBUTTON = 0x02

internal const val HTTRANSPARENT = -1
internal const val HTCLIENT = 1
internal const val HTCAPTION = 2
internal const val HTLEFT = 10
internal const val HTRIGHT = 11
internal const val HTTOP = 12
internal const val HTTOPLEFT = 13
internal const val HTTOPRIGHT = 14
internal const val HTBOTTOM = 15
internal const val HTBOTTOMLEFT = 16
internal const val HTBOTTOMRIGHT = 17

private const val GWL_STYLE = -16
private const val GWLP_WNDPROC = -4

internal const val WS_SYSMENU = 0x00080000
internal const val WS_MINIMIZEBOX = 0x00020000
internal const val WS_MAXIMIZEBOX = 0x00010000
internal const val WS_THICKFRAME = 0x00040000

private const val SWP_NOSIZE = 0x0001
private const val SWP_NOMOVE = 0x0002
private const val SWP_NOZORDER = 0x0004
private const val SWP_NOACTIVATE = 0x0010
private const val SWP_FRAMECHANGED = 0x0020

internal const val DEFAULT_MIN_WINDOW_WIDTH_DP = 820
internal const val DEFAULT_MIN_WINDOW_HEIGHT_DP = 560
private const val MIN_VALID_WORK_AREA_DP = 240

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

internal fun resolveWindowBackdropRgb(
    isSolidOrGradient: Boolean,
    primaryColorArgb: Int,
    fallbackRgb: Int,
): Int {
    val raw = if (isSolidOrGradient && primaryColorArgb != 0) primaryColorArgb else fallbackRgb
    return raw and 0x00FFFFFF
}

internal fun rgbToWin32ColorRef(red: Int, green: Int, blue: Int): Int =
    ((blue and 0xFF) shl 16) or ((green and 0xFF) shl 8) or (red and 0xFF)

internal fun unpackWin32SignedScreenPoint(lParamValue: Long): Pair<Int, Int> {
    val packed = lParamValue.toInt()
    val x = (packed shl 16) shr 16
    val y = packed shr 16
    return x to y
}

internal fun packWin32ScreenPointLParam(x: Int, y: Int): Long =
    (((y and 0xFFFF) shl 16) or (x and 0xFFFF)).toLong()

internal data class Win32ResizeBordersPx(
    val edgePx: Int,
    val topEdgePx: Int,
    val cornerPx: Int,
)

internal fun computeWin32ResizeBordersPx(scale: Double): Win32ResizeBordersPx {
    val safeScale = if (scale.isFinite() && scale > 0.0) scale else 1.0
    return Win32ResizeBordersPx(
        edgePx = (5.0 * safeScale).roundToInt().coerceIn(5, 9),
        topEdgePx = (4.0 * safeScale).roundToInt().coerceIn(4, 7),
        cornerPx = (12.0 * safeScale).roundToInt().coerceIn(12, 22),
    )
}

internal fun computeEffectiveWindowMinimumSizeDp(
    workWidthDp: Int?,
    workHeightDp: Int?,
    defaultMinWidthDp: Int = DEFAULT_MIN_WINDOW_WIDTH_DP,
    defaultMinHeightDp: Int = DEFAULT_MIN_WINDOW_HEIGHT_DP,
): Pair<Int, Int> {
    val effectiveW = if (workWidthDp != null && workWidthDp >= MIN_VALID_WORK_AREA_DP) {
        minOf(defaultMinWidthDp, workWidthDp)
    } else {
        defaultMinWidthDp
    }
    val effectiveH = if (workHeightDp != null && workHeightDp >= MIN_VALID_WORK_AREA_DP) {
        minOf(defaultMinHeightDp, workHeightDp)
    } else {
        defaultMinHeightDp
    }
    return effectiveW to effectiveH
}

internal fun computeWin32MinTrackSizePx(
    minWidthDp: Int?,
    minHeightDp: Int?,
    scaleX: Double,
    scaleY: Double,
): Pair<Int, Int> {
    val safeScaleX = if (scaleX.isFinite() && scaleX > 0.0) scaleX else 1.0
    val safeScaleY = if (scaleY.isFinite() && scaleY > 0.0) scaleY else 1.0
    val minW = maxOf(minWidthDp ?: 0, DEFAULT_MIN_WINDOW_WIDTH_DP)
    val minH = maxOf(minHeightDp ?: 0, DEFAULT_MIN_WINDOW_HEIGHT_DP)
    return (minW * safeScaleX).roundToInt() to (minH * safeScaleY).roundToInt()
}

internal fun clampWin32MinTrackSizeToWorkArea(
    minWidthPx: Int,
    minHeightPx: Int,
    workWidthPx: Int,
    workHeightPx: Int,
): Pair<Int, Int> {
    val clampedW = when {
        minWidthPx <= 0 -> 0
        workWidthPx > 0 -> minOf(minWidthPx, workWidthPx)
        else -> minWidthPx
    }
    val clampedH = when {
        minHeightPx <= 0 -> 0
        workHeightPx > 0 -> minOf(minHeightPx, workHeightPx)
        else -> minHeightPx
    }
    return clampedW to clampedH
}

internal fun classifyWin32ResizeHitTest(
    cursorX: Int,
    cursorY: Int,
    left: Int,
    top: Int,
    right: Int,
    bottom: Int,
    edgePx: Int,
    cornerPx: Int,
    topEdgePx: Int = edgePx,
): Int? {
    if (right <= left || bottom <= top || edgePx <= 0 || topEdgePx <= 0) return null
    if (cursorX < left || cursorX >= right || cursorY < top || cursorY >= bottom) return null

    val nearLeft = cursorX < left + edgePx
    val nearRight = cursorX >= right - edgePx
    val nearTop = cursorY < top + topEdgePx
    val nearBottom = cursorY >= bottom - edgePx
    if (!nearLeft && !nearRight && !nearTop && !nearBottom) return null

    val safeCorner = maxOf(cornerPx, edgePx, topEdgePx)
    val inTopCorner = cursorY < top + safeCorner
    val inBottomCorner = cursorY >= bottom - safeCorner
    val inLeftCorner = cursorX < left + safeCorner
    val inRightCorner = cursorX >= right - safeCorner

    return when {
        (nearLeft && inTopCorner) || (nearTop && inLeftCorner) -> HTTOPLEFT
        (nearRight && inTopCorner) || (nearTop && inRightCorner) -> HTTOPRIGHT
        (nearLeft && inBottomCorner) || (nearBottom && inLeftCorner) -> HTBOTTOMLEFT
        (nearRight && inBottomCorner) || (nearBottom && inRightCorner) -> HTBOTTOMRIGHT
        nearLeft -> HTLEFT
        nearRight -> HTRIGHT
        nearTop -> HTTOP
        else -> HTBOTTOM
    }
}

/**
 * Enables native Win32 resizing, maximize/minimize animations, and system menu
 * without adding WS_CAPTION (which would cause classic titlebar GDI flicker).
 */
internal fun resolveFramelessWindowStyle(currentStyle: Int): Int =
    currentStyle or WS_THICKFRAME or WS_MAXIMIZEBOX or WS_MINIMIZEBOX or WS_SYSMENU

internal fun clampRectToWorkArea(
    rectLeft: Int,
    rectTop: Int,
    rectRight: Int,
    rectBottom: Int,
    workLeft: Int,
    workTop: Int,
    workRight: Int,
    workBottom: Int,
): IntArray = intArrayOf(
    maxOf(rectLeft, workLeft),
    maxOf(rectTop, workTop),
    minOf(rectRight, workRight),
    minOf(rectBottom, workBottom),
)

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

private class TopLevelWindowHookEntry(
    val hwndValue: Long,
    val hwnd: HWND,
    val isUndecorated: Boolean,
    val windowRef: WeakReference<Window>,
    @Volatile var originalWndProc: Pointer?,
    val callback: WinUser.WindowProc,
    @Volatile var detached: Boolean = false,
    @Volatile var nativeResizeEnabled: Boolean = false,
    @Volatile var inSizeMove: Boolean = false,
    @Volatile var isLiveResizing: Boolean = false,
    @Volatile var resizeCanvas: HWND? = null,
    @Volatile var pendingNativeDragRelease: Boolean = false,
    @Volatile var cachedScaleX: Double = 1.0,
    @Volatile var cachedScaleY: Double = 1.0,
    @Volatile var minTrackWidthPx: Int = DEFAULT_MIN_WINDOW_WIDTH_DP,
    @Volatile var minTrackHeightPx: Int = DEFAULT_MIN_WINDOW_HEIGHT_DP,
    @Volatile var bgColorRef: Int = -1,
    @Volatile var bgBrush: HBRUSH? = null,
    val brushLock: Any = Any(),
    @Volatile var onLiveResizeChanged: ((Boolean) -> Unit)? = null,
    @Volatile var onSizeMoveFinished: (() -> Unit)? = null,
    val childCanvasHwnds: MutableSet<Long> = ConcurrentHashMap.newKeySet(),
)

private class ChildCanvasHookEntry(
    val hwndValue: Long,
    val hwnd: HWND,
    val parentEntry: TopLevelWindowHookEntry,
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

private interface Win32WindowApi : StdCallLibrary {
    fun ReleaseCapture(): Boolean
    fun PostMessageW(hwnd: HWND, msg: Int, wParam: WPARAM, lParam: LPARAM): Boolean
    fun SendMessageW(hwnd: HWND, msg: Int, wParam: WPARAM, lParam: LPARAM): LRESULT
    fun GetAsyncKeyState(vKey: Int): Short
    fun GetSystemMetrics(nIndex: Int): Int
    fun GetCursorPos(point: POINT): Boolean
    fun IsIconic(hwnd: HWND): Boolean
    fun IsZoomed(hwnd: HWND): Boolean
    fun GetClientRect(hwnd: HWND, rect: RECT): Boolean
    fun FillRect(hdc: HDC, lprc: RECT, hbr: HBRUSH): Int
    fun SetWindowPos(
        hwnd: HWND,
        hwndInsertAfter: HWND?,
        x: Int,
        y: Int,
        cx: Int,
        cy: Int,
        uFlags: Int,
    ): Boolean
    fun GetWindowLongW(hwnd: HWND, nIndex: Int): Int
    fun SetWindowLongW(hwnd: HWND, nIndex: Int, dwNewLong: Int): Int
}

private object LazyWin32WindowApi {
    val instance: Win32WindowApi by lazy {
        Native.load("user32", Win32WindowApi::class.java, W32APIOptions.UNICODE_OPTIONS)
    }
}

private interface Win32GdiApi : StdCallLibrary {
    fun CreateSolidBrush(crColor: Int): HBRUSH?
}

private object LazyWin32GdiApi {
    val instance: Win32GdiApi by lazy {
        Native.load("gdi32", Win32GdiApi::class.java, W32APIOptions.DEFAULT_OPTIONS)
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
    private val topLevelHooks = ConcurrentHashMap<Long, TopLevelWindowHookEntry>()
    private val childCanvasHooks = ConcurrentHashMap<Long, ChildCanvasHookEntry>()
    private val pendingResizeRenders = ConcurrentHashMap.newKeySet<Long>()
    private val retiredTopLevelHooks = ConcurrentHashMap.newKeySet<TopLevelWindowHookEntry>()
    private val retiredChildCanvasHooks = ConcurrentHashMap.newKeySet<ChildCanvasHookEntry>()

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

    /**
     * Installs top-level and child canvas WNDPROC hooks for:
     * - WM_ERASEBKGND theme-colored fill (eliminates white edges while enlarging)
     * - Undecorated native Win32 resizing (WS_THICKFRAME + WM_NCCALCSIZE + WM_NCHITTEST)
     * - Undecorated maximize work-area clamping (WM_GETMINMAXINFO + WM_NCCALCSIZE)
     * - Native size/move state tracking (WM_ENTERSIZEMOVE / WM_SIZING / WM_EXITSIZEMOVE)
     */
    fun installMaximizeWorkAreaHook(window: Window) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        val hwndValue = Pointer.nativeValue(ptr)
        val isUndecorated = (window as? Frame)?.isUndecorated == true
        val entry = attachTopLevelHook(window, HWND(ptr), hwndValue, isUndecorated) ?: return
        syncEntryMetricsFromWindow(entry, window)
        if (window.background != null) {
            updateEntryBackgroundBrush(entry, window.background)
        }
        attachChildCanvasHooks(window, entry)
    }

    /**
     * Caches DPI scale and minimum track size as volatile primitives from the EDT so
     * the AWT-Windows WNDPROC never acquires Component$AWTTreeLock (preventing resize deadlocks).
     */
    fun syncWindowMetrics(window: Window) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        val entry = topLevelHooks[Pointer.nativeValue(ptr)] ?: return
        syncEntryMetricsFromWindow(entry, window)
    }

    private fun syncEntryMetricsFromWindow(entry: TopLevelWindowHookEntry, window: Window) {
        val gcTransform = runCatching { window.graphicsConfiguration?.defaultTransform }.getOrNull()
        val scaleX = gcTransform?.scaleX?.takeIf { it.isFinite() && it > 0.0 } ?: entry.cachedScaleX
        val scaleY = gcTransform?.scaleY?.takeIf { it.isFinite() && it > 0.0 } ?: entry.cachedScaleY
        val minSize = runCatching { window.minimumSize }.getOrNull()
        val (minW, minH) = computeWin32MinTrackSizePx(
            minWidthDp = minSize?.width,
            minHeightDp = minSize?.height,
            scaleX = scaleX,
            scaleY = scaleY,
        )
        entry.cachedScaleX = scaleX
        entry.cachedScaleY = scaleY
        entry.minTrackWidthPx = minW
        entry.minTrackHeightPx = minH
    }

    fun uninstallMaximizeWorkAreaHook(window: Window) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        val entry = topLevelHooks[Pointer.nativeValue(ptr)] ?: return
        detachTopLevelHook(entry)
    }

    fun syncWindowBackground(window: Window, awtColor: Color) {
        val opaque = Color(awtColor.red, awtColor.green, awtColor.blue)
        runCatching {
            window.background = opaque
            if (window is JFrame) {
                window.rootPane?.background = opaque
                window.contentPane?.background = opaque
                window.layeredPane?.background = opaque
            }
            applyBackgroundRecursively(window, opaque)
        }
        if (!WindowsNativeTray.isWindowsOs()) return
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        val entry = topLevelHooks[Pointer.nativeValue(ptr)] ?: return
        syncEntryMetricsFromWindow(entry, window)
        updateEntryBackgroundBrush(entry, opaque)
        attachChildCanvasHooks(window, entry)
    }

    fun isNativeFramelessResizeActive(window: Window): Boolean {
        if (!WindowsNativeTray.isWindowsOs()) return false
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return false
        val entry = topLevelHooks[Pointer.nativeValue(ptr)] ?: return false
        return entry.isUndecorated && entry.nativeResizeEnabled && !entry.detached
    }

    fun isInNativeSizeMove(window: Window): Boolean {
        if (!WindowsNativeTray.isWindowsOs()) return false
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return false
        val entry = topLevelHooks[Pointer.nativeValue(ptr)] ?: return false
        return entry.inSizeMove
    }

    fun setSizeMoveCallbacks(
        window: Window,
        onLiveResizeChanged: (Boolean) -> Unit,
        onSizeMoveFinished: () -> Unit,
    ) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return
        val entry = topLevelHooks[Pointer.nativeValue(ptr)] ?: return
        entry.onLiveResizeChanged = onLiveResizeChanged
        entry.onSizeMoveFinished = onSizeMoveFinished
    }

    fun beginNativeWindowDrag(window: Window): Boolean {
        if (!WindowsNativeTray.isWindowsOs()) return false
        val ptr = runCatching { Native.getComponentPointer(window) }.getOrNull() ?: return false
        val hwndValue = Pointer.nativeValue(ptr)
        val entry = topLevelHooks[hwndValue] ?: return false
        if (entry.detached) return false
        val cursor = POINT()
        val api = LazyWin32WindowApi.instance
        val hasCursor = runCatching { api.GetCursorPos(cursor) }.getOrDefault(false)
        val lParamValue = if (hasCursor) packWin32ScreenPointLParam(cursor.x, cursor.y) else 0L
        entry.pendingNativeDragRelease = true
        // ReleaseCapture() is thread-local in Win32; dispatch to the AWT-Windows WNDPROC thread
        // so it releases AWT's capture and enters the native SC_MOVE|HTCAPTION modal drag loop.
        val posted = runCatching {
            api.PostMessageW(
                hwnd = entry.hwnd,
                msg = WM_APP_BEGIN_DRAG,
                wParam = WPARAM(0L),
                lParam = LPARAM(lParamValue),
            )
        }.getOrDefault(false)
        if (!posted) {
            entry.pendingNativeDragRelease = false
        }
        return posted
    }

    private fun applyBackgroundRecursively(component: Component, color: Color) {
        runCatching { component.background = color }
        if (component is Container) {
            for (i in 0 until component.componentCount) {
                val child = component.getComponent(i) ?: continue
                applyBackgroundRecursively(child, color)
            }
        }
    }

    private fun updateEntryBackgroundBrush(entry: TopLevelWindowHookEntry, color: Color) {
        val nextColorRef = rgbToWin32ColorRef(color.red, color.green, color.blue)
        synchronized(entry.brushLock) {
            if (entry.detached || entry.bgColorRef == nextColorRef) return
            val nextBrush = runCatching { LazyWin32GdiApi.instance.CreateSolidBrush(nextColorRef) }.getOrNull()
                ?: return
            val oldBrush = entry.bgBrush
            entry.bgBrush = nextBrush
            entry.bgColorRef = nextColorRef
            if (oldBrush != null) {
                runCatching { GDI32.INSTANCE.DeleteObject(oldBrush) }
            }
        }
    }

    private fun disposeEntryBackgroundBrush(entry: TopLevelWindowHookEntry) {
        synchronized(entry.brushLock) {
            val oldBrush = entry.bgBrush
            entry.bgBrush = null
            entry.bgColorRef = -1
            if (oldBrush != null) {
                runCatching { GDI32.INSTANCE.DeleteObject(oldBrush) }
            }
        }
    }

    private fun fillBackgroundWithEntryBrush(entry: TopLevelWindowHookEntry, hwnd: HWND, wParam: WPARAM): Boolean {
        val hdcValue = wParam.toLong()
        if (hdcValue == 0L) return false
        synchronized(entry.brushLock) {
            val brush = entry.bgBrush ?: return false
            val rect = RECT()
            val api = LazyWin32WindowApi.instance
            if (!api.GetClientRect(hwnd, rect)) return false
            api.FillRect(HDC(Pointer(hdcValue)), rect, brush)
            return true
        }
    }

    private fun attachTopLevelHook(
        window: Window,
        hwnd: HWND,
        hwndValue: Long,
        isUndecorated: Boolean,
    ): TopLevelWindowHookEntry? {
        topLevelHooks[hwndValue]?.let { existing ->
            if (!existing.detached) {
                if (isUndecorated && !existing.nativeResizeEnabled) {
                    enableNativeFramelessResizeStyle(existing)
                }
                return existing
            }
        }
        val initialProc = runCatching {
            User32.INSTANCE.GetWindowLongPtr(hwnd, GWLP_WNDPROC)?.toPointer()
        }.getOrNull() ?: return null

        lateinit var entry: TopLevelWindowHookEntry
        val wndProc = WinUser.WindowProc { msgHwnd, uMsg, wParam, lParam ->
            handleTopLevelMessage(entry, msgHwnd, uMsg, wParam, lParam)
        }
        entry = TopLevelWindowHookEntry(
            hwndValue = hwndValue,
            hwnd = hwnd,
            isUndecorated = isUndecorated,
            windowRef = WeakReference(window),
            originalWndProc = initialProc,
            callback = wndProc,
        )

        val callbackPtr = CallbackReference.getFunctionPointer(wndProc)
        topLevelHooks.putIfAbsent(hwndValue, entry)?.let { existing ->
            return existing
        }

        val prevProc = runCatching {
            User32.INSTANCE.SetWindowLongPtr(hwnd, GWLP_WNDPROC, callbackPtr)
        }.getOrNull()
        if (prevProc == null || Pointer.nativeValue(prevProc) == 0L) {
            topLevelHooks.remove(hwndValue, entry)
            return null
        }
        entry.originalWndProc = prevProc
        if (isUndecorated) {
            enableNativeFramelessResizeStyle(entry)
        }
        return entry
    }

    private fun enableNativeFramelessResizeStyle(entry: TopLevelWindowHookEntry) {
        val ok = runCatching {
            val api = LazyWin32WindowApi.instance
            val currentStyle = api.GetWindowLongW(entry.hwnd, GWL_STYLE)
            val targetStyle = resolveFramelessWindowStyle(currentStyle)
            if (targetStyle != currentStyle) {
                api.SetWindowLongW(entry.hwnd, GWL_STYLE, targetStyle)
            }
            api.SetWindowPos(
                hwnd = entry.hwnd,
                hwndInsertAfter = null,
                x = 0,
                y = 0,
                cx = 0,
                cy = 0,
                uFlags = SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE or SWP_FRAMECHANGED,
            )
            true
        }.getOrDefault(false)
        if (ok) {
            entry.nativeResizeEnabled = true
        }
    }

    private fun attachChildCanvasHooks(window: Window, parentEntry: TopLevelWindowHookEntry) {
        val primaryLayer = WindowsImeBridge.findPrimarySkiaLayer(window)
        val canvases = ArrayList<Canvas>(4)
        collectCanvases(window, canvases)
        for (canvas in canvases) {
            if (!canvas.isDisplayable) continue
            val ptr = runCatching { Native.getComponentPointer(canvas) }.getOrNull() ?: continue
            val childHwndValue = Pointer.nativeValue(ptr)
            if (childHwndValue == 0L || childHwndValue == parentEntry.hwndValue) continue
            val childHwnd = HWND(ptr)
            attachChildCanvasHook(childHwnd, childHwndValue, parentEntry)
            if (canvas === primaryLayer?.canvas && User32.INSTANCE.GetParent(childHwnd) == parentEntry.hwnd) {
                parentEntry.resizeCanvas = childHwnd
            }
        }
    }

    private fun collectCanvases(component: Component, out: MutableList<Canvas>) {
        if (component is Canvas) {
            out.add(component)
        }
        if (component is Container) {
            for (i in 0 until component.componentCount) {
                val child = component.getComponent(i) ?: continue
                collectCanvases(child, out)
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun requestResizeRender(entry: TopLevelWindowHookEntry) {
        val window = entry.windowRef.get() ?: return
        if (!pendingResizeRenders.add(entry.hwndValue)) return
        SwingUtilities.invokeLater {
            pendingResizeRenders.remove(entry.hwndValue)
            if (entry.detached || !window.isDisplayable) return@invokeLater
            runCatching {
                val transform = window.graphicsConfiguration?.defaultTransform
                val scaleX = transform?.scaleX?.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
                val scaleY = transform?.scaleY?.takeIf { it.isFinite() && it > 0.0 } ?: scaleX
                val client = RECT()
                val clientWidth = LazyWin32WindowApi.instance.GetClientRect(entry.hwnd, client)
                    .takeIf { it }?.let { client.right }
                val clientHeight = LazyWin32WindowApi.instance.GetClientRect(entry.hwnd, client)
                    .takeIf { it }?.let { client.bottom }
                val logicalWidth = clientWidth?.let { (it / scaleX).roundToInt() }
                val logicalHeight = clientHeight?.let { (it / scaleY).roundToInt() }
                val content = (window as? JFrame)?.contentPane
                if (logicalWidth != null && logicalHeight != null && logicalWidth > 0 && logicalHeight > 0 && content != null) {
                    content.setBounds(0, 0, logicalWidth, logicalHeight)
                    content.components.forEach { child ->
                        if (child.x == 0 && child.y == 0) {
                            child.setBounds(0, 0, logicalWidth, logicalHeight)
                        }
                    }
                }
                window.validate()
                content?.doLayout()
                WindowsImeBridge.findPrimarySkiaLayer(window)?.let { layer ->
                    layer.doLayout()
                    layer.needRender(true)
                }
                (window as? ComposeWindow)?.renderImmediately()
            }
        }
    }

    private fun resizeNativeCanvas(entry: TopLevelWindowHookEntry) {
        val canvas = entry.resizeCanvas ?: return
        val rect = RECT()
        val api = LazyWin32WindowApi.instance
        if (!api.GetClientRect(entry.hwnd, rect) || rect.right <= 0 || rect.bottom <= 0) return
        val flags = SWP_NOMOVE or SWP_NOZORDER or SWP_NOACTIVATE
        if (!api.SetWindowPos(canvas, null, 0, 0, rect.right, rect.bottom, flags)) return
        requestResizeRender(entry)
    }

    private fun attachChildCanvasHook(
        childHwnd: HWND,
        childHwndValue: Long,
        parentEntry: TopLevelWindowHookEntry,
    ) {
        if (childCanvasHooks.containsKey(childHwndValue)) return
        val initialProc = runCatching {
            User32.INSTANCE.GetWindowLongPtr(childHwnd, GWLP_WNDPROC)?.toPointer()
        }.getOrNull() ?: return

        lateinit var childEntry: ChildCanvasHookEntry
        val wndProc = WinUser.WindowProc { msgHwnd, uMsg, wParam, lParam ->
            handleChildCanvasMessage(childEntry, msgHwnd, uMsg, wParam, lParam)
        }
        childEntry = ChildCanvasHookEntry(
            hwndValue = childHwndValue,
            hwnd = childHwnd,
            parentEntry = parentEntry,
            originalWndProc = initialProc,
            callback = wndProc,
        )
        val callbackPtr = CallbackReference.getFunctionPointer(wndProc)
        if (childCanvasHooks.putIfAbsent(childHwndValue, childEntry) != null) return

        val prevProc = runCatching {
            User32.INSTANCE.SetWindowLongPtr(childHwnd, GWLP_WNDPROC, callbackPtr)
        }.getOrNull()
        if (prevProc == null || Pointer.nativeValue(prevProc) == 0L) {
            childCanvasHooks.remove(childHwndValue, childEntry)
            return
        }
        childEntry.originalWndProc = prevProc
        parentEntry.childCanvasHwnds.add(childHwndValue)
    }

    private fun handleTopLevelMessage(
        entry: TopLevelWindowHookEntry,
        hwnd: HWND,
        uMsg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): LRESULT {
        if (uMsg == WM_NCDESTROY) {
            detachTopLevelHook(entry, destroying = true)
            return callOriginalProc(entry.originalWndProc, hwnd, uMsg, wParam, lParam)
        }
        if (entry.detached) {
            return callOriginalProc(entry.originalWndProc, hwnd, uMsg, wParam, lParam)
        }

        when (uMsg) {
            WM_SIZE -> {
                if (wParam.toLong() != SIZE_MINIMIZED) {
                    runCatching { resizeNativeCanvas(entry) }
                }
            }

            WM_ERASEBKGND -> {
                val filled = runCatching { fillBackgroundWithEntryBrush(entry, hwnd, wParam) }.getOrDefault(false)
                if (filled) return LRESULT(1)
            }

            WM_NCCALCSIZE -> {
                if (entry.isUndecorated && entry.nativeResizeEnabled) {
                    if (wParam.toLong() != 0L) {
                        runCatching { clampMaximizedNcCalcSize(hwnd, lParam) }
                    }
                    return LRESULT(0)
                }
            }

            WM_NCHITTEST -> {
                if (entry.isUndecorated && entry.nativeResizeEnabled) {
                    val hit = resolveResizeHitTest(entry, lParam)
                    if (hit != null) return LRESULT(hit.toLong())
                }
            }

            WM_NCPAINT -> {
                // Suppress classic Win32 non-client frame painting on WS_THICKFRAME frameless windows.
                if (entry.isUndecorated && entry.nativeResizeEnabled) {
                    return LRESULT(0)
                }
            }

            WM_NCACTIVATE -> {
                // Prevent DefWindowProc from flashing a classic 4-edge border on focus gain/loss.
                // Minimized windows pass through so taskbar state updates normally.
                if (entry.isUndecorated && entry.nativeResizeEnabled) {
                    val isMinimized = runCatching { LazyWin32WindowApi.instance.IsIconic(hwnd) }.getOrDefault(false)
                    if (!isMinimized) {
                        return LRESULT(1)
                    }
                }
            }

            WM_APP_BEGIN_DRAG -> {
                val api = LazyWin32WindowApi.instance
                val primaryPressed = runCatching {
                    val vk = if (api.GetSystemMetrics(SM_SWAPBUTTON) != 0) VK_RBUTTON else VK_LBUTTON
                    (api.GetAsyncKeyState(vk).toInt() and 0x8000) != 0
                }.getOrDefault(true)
                if (primaryPressed) {
                    runCatching {
                        api.ReleaseCapture()
                        api.SendMessageW(
                            hwnd = hwnd,
                            msg = WM_SYSCOMMAND,
                            wParam = WPARAM(SC_MOVE_CAPTION.toLong()),
                            lParam = lParam,
                        )
                    }
                }
                if (entry.pendingNativeDragRelease) {
                    entry.pendingNativeDragRelease = false
                    val window = entry.windowRef.get()
                    if (window != null) {
                        SwingUtilities.invokeLater { dispatchBenignPointerReset(window) }
                    }
                }
                return LRESULT(0)
            }

            WM_ENTERSIZEMOVE -> {
                entry.inSizeMove = true
            }

            WM_SIZING -> {
                entry.inSizeMove = true
                if (!entry.isLiveResizing) {
                    entry.isLiveResizing = true
                    val cb = entry.onLiveResizeChanged
                    if (cb != null) {
                        SwingUtilities.invokeLater { cb(true) }
                    }
                }
            }

            WM_EXITSIZEMOVE -> {
                val result = callOriginalProc(entry.originalWndProc, hwnd, uMsg, wParam, lParam)
                val wasLiveResizing = entry.isLiveResizing
                val wasInSizeMove = entry.inSizeMove
                val needsDragRelease = entry.pendingNativeDragRelease
                entry.isLiveResizing = false
                entry.inSizeMove = false
                entry.pendingNativeDragRelease = false

                if (wasLiveResizing || wasInSizeMove || needsDragRelease) {
                    val liveCb = entry.onLiveResizeChanged
                    val finishCb = entry.onSizeMoveFinished
                    val window = entry.windowRef.get()
                    SwingUtilities.invokeLater {
                        if (wasLiveResizing) {
                            liveCb?.invoke(false)
                        }
                        if (wasInSizeMove) {
                            finishCb?.invoke()
                        }
                        if (needsDragRelease && window != null) {
                            dispatchBenignPointerReset(window)
                        }
                    }
                }
                return result
            }
        }

        val result = callOriginalProc(entry.originalWndProc, hwnd, uMsg, wParam, lParam)
        if (uMsg == WM_GETMINMAXINFO) {
            if (entry.isUndecorated) {
                runCatching { applyWorkAreaMaximizeBounds(entry, hwnd, lParam) }
            } else {
                runCatching { clampMinTrackSizeToWorkArea(hwnd, lParam) }
            }
        }
        return result
    }

    private fun handleChildCanvasMessage(
        childEntry: ChildCanvasHookEntry,
        hwnd: HWND,
        uMsg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): LRESULT {
        if (uMsg == WM_NCDESTROY) {
            detachChildCanvasHook(childEntry, destroying = true)
            return callOriginalProc(childEntry.originalWndProc, hwnd, uMsg, wParam, lParam)
        }
        val parent = childEntry.parentEntry
        if (childEntry.detached || parent.detached) {
            return callOriginalProc(childEntry.originalWndProc, hwnd, uMsg, wParam, lParam)
        }

        when (uMsg) {
            WM_ERASEBKGND -> {
                // Suppress AWT's GDI background clear without painting over DXGI D3D12 flip-model swapchains.
                return LRESULT(1)
            }

            WM_NCHITTEST -> {
                if (parent.isUndecorated && parent.nativeResizeEnabled) {
                    val hit = resolveResizeHitTest(parent, lParam)
                    if (hit != null) return LRESULT(HTTRANSPARENT.toLong())
                }
            }
        }

        return callOriginalProc(childEntry.originalWndProc, hwnd, uMsg, wParam, lParam)
    }

    private fun resolveResizeHitTest(entry: TopLevelWindowHookEntry, lParam: LPARAM): Int? {
        return runCatching {
            if (LazyWin32WindowApi.instance.IsZoomed(entry.hwnd)) return@runCatching null
            val rect = RECT()
            if (!User32.INSTANCE.GetWindowRect(entry.hwnd, rect)) return@runCatching null
            val (cursorX, cursorY) = unpackWin32SignedScreenPoint(lParam.toLong())
            val borders = computeWin32ResizeBordersPx(entry.cachedScaleX)
            classifyWin32ResizeHitTest(
                cursorX = cursorX,
                cursorY = cursorY,
                left = rect.left,
                top = rect.top,
                right = rect.right,
                bottom = rect.bottom,
                edgePx = borders.edgePx,
                cornerPx = borders.cornerPx,
                topEdgePx = borders.topEdgePx,
            )
        }.getOrNull()
    }

    private fun clampMaximizedNcCalcSize(hwnd: HWND, lParam: LPARAM) {
        if (!LazyWin32WindowApi.instance.IsZoomed(hwnd)) return
        val paramsPtr = Pointer(lParam.toLong())
        val monitor = User32.INSTANCE.MonitorFromWindow(hwnd, WinUser.MONITOR_DEFAULTTONEAREST) ?: return
        val monitorInfo = WinUser.MONITORINFO().apply { cbSize = size() }
        if (!User32.INSTANCE.GetMonitorInfo(monitor, monitorInfo).booleanValue()) return
        val clamped = clampRectToWorkArea(
            rectLeft = paramsPtr.getInt(0L),
            rectTop = paramsPtr.getInt(4L),
            rectRight = paramsPtr.getInt(8L),
            rectBottom = paramsPtr.getInt(12L),
            workLeft = monitorInfo.rcWork.left,
            workTop = monitorInfo.rcWork.top,
            workRight = monitorInfo.rcWork.right,
            workBottom = monitorInfo.rcWork.bottom,
        )
        paramsPtr.setInt(0L, clamped[0])
        paramsPtr.setInt(4L, clamped[1])
        paramsPtr.setInt(8L, clamped[2])
        paramsPtr.setInt(12L, clamped[3])
    }

    private fun applyWorkAreaMaximizeBounds(entry: TopLevelWindowHookEntry, hwnd: HWND, lParam: LPARAM): Boolean {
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

        val rawMinW = if (entry.minTrackWidthPx > 0) entry.minTrackWidthPx else info.ptMinTrackSize.x
        val rawMinH = if (entry.minTrackHeightPx > 0) entry.minTrackHeightPx else info.ptMinTrackSize.y
        val (minW, minH) = clampWin32MinTrackSizeToWorkArea(
            minWidthPx = rawMinW,
            minHeightPx = rawMinH,
            workWidthPx = bounds.width,
            workHeightPx = bounds.height,
        )
        if (minW > 0 && minH > 0) {
            info.ptMinTrackSize.x = minW
            info.ptMinTrackSize.y = minH
        }
        info.write()
        return true
    }

    private fun clampMinTrackSizeToWorkArea(hwnd: HWND, lParam: LPARAM): Boolean {
        val monitor = User32.INSTANCE.MonitorFromWindow(
            hwnd,
            WinUser.MONITOR_DEFAULTTONEAREST,
        ) ?: return false
        val monitorInfo = WinUser.MONITORINFO().apply { cbSize = size() }
        if (!User32.INSTANCE.GetMonitorInfo(monitor, monitorInfo).booleanValue()) return false
        val workWidth = monitorInfo.rcWork.right - monitorInfo.rcWork.left
        val workHeight = monitorInfo.rcWork.bottom - monitorInfo.rcWork.top
        if (workWidth <= 0 || workHeight <= 0) return false

        val info = Win32MinMaxInfo(Pointer(lParam.toLong()))
        val (clampedW, clampedH) = clampWin32MinTrackSizeToWorkArea(
            minWidthPx = info.ptMinTrackSize.x,
            minHeightPx = info.ptMinTrackSize.y,
            workWidthPx = workWidth,
            workHeightPx = workHeight,
        )
        if (clampedW != info.ptMinTrackSize.x || clampedH != info.ptMinTrackSize.y) {
            info.ptMinTrackSize.x = clampedW
            info.ptMinTrackSize.y = clampedH
            info.write()
            return true
        }
        return false
    }

    private fun dispatchBenignPointerReset(window: Window) {
        val canvases = ArrayList<Canvas>(4)
        collectCanvases(window, canvases)
        val target: Component = canvases.firstOrNull { it.isShowing } ?: window
        val now = System.currentTimeMillis()
        runCatching {
            target.dispatchEvent(
                MouseEvent(
                    target,
                    MouseEvent.MOUSE_RELEASED,
                    now,
                    0,
                    -1,
                    -1,
                    0,
                    false,
                    MouseEvent.BUTTON1,
                ),
            )
            target.dispatchEvent(
                MouseEvent(
                    target,
                    MouseEvent.MOUSE_MOVED,
                    now + 1L,
                    0,
                    -1,
                    -1,
                    0,
                    false,
                ),
            )
        }
    }

    private fun detachTopLevelHook(entry: TopLevelWindowHookEntry, destroying: Boolean = false) {
        entry.detached = true
        pendingResizeRenders.remove(entry.hwndValue)
        entry.onLiveResizeChanged = null
        entry.onSizeMoveFinished = null
        topLevelHooks.remove(entry.hwndValue, entry)
        appliedCornerStates.remove(entry.hwndValue)

        for (childHwndValue in entry.childCanvasHwnds.toList()) {
            val childEntry = childCanvasHooks[childHwndValue] ?: continue
            detachChildCanvasHook(childEntry, destroying = destroying)
        }
        entry.childCanvasHwnds.clear()
        disposeEntryBackgroundBrush(entry)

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
            retiredTopLevelHooks.remove(entry)
        } else {
            retiredTopLevelHooks.add(entry)
        }
    }

    private fun detachChildCanvasHook(entry: ChildCanvasHookEntry, destroying: Boolean = false) {
        entry.detached = true
        if (entry.parentEntry.resizeCanvas == entry.hwnd) {
            entry.parentEntry.resizeCanvas = null
        }
        childCanvasHooks.remove(entry.hwndValue, entry)
        entry.parentEntry.childCanvasHwnds.remove(entry.hwndValue)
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
            retiredChildCanvasHooks.remove(entry)
        } else {
            retiredChildCanvasHooks.add(entry)
        }
    }

    private fun callOriginalProc(
        orig: Pointer?,
        hwnd: HWND,
        uMsg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): LRESULT {
        val target = orig ?: return LRESULT(0)
        return User32.INSTANCE.CallWindowProc(target, hwnd, uMsg, wParam, lParam)
    }
}
