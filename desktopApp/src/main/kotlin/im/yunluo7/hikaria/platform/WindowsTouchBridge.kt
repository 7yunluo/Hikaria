// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.ui.input.pointer.PointerType
import com.sun.jna.CallbackReference
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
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
import org.jetbrains.skiko.SkiaLayer
import java.awt.AWTEvent
import java.awt.Component
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

internal const val WM_NCDESTROY = 0x0082
internal const val WM_POINTERUPDATE = 0x0245
internal const val WM_POINTERDOWN = 0x0246
internal const val WM_POINTERUP = 0x0247
internal const val WM_POINTERENTER = 0x0249
internal const val WM_POINTERLEAVE = 0x024A
internal const val WM_POINTERCAPTURECHANGED = 0x024C

internal const val PT_TOUCH = 2
internal const val POINTER_FLAG_INCONTACT = 0x00000004
internal const val POINTER_FLAG_CANCELED = 0x00008000
private const val GWLP_WNDPROC = -4

internal enum class Win32TouchAction {
    DOWN,
    MOVE,
    UP,
    CANCEL,
    SWALLOW_ONLY,
}

internal fun extractWin32PointerId(wParam: Long): Int = (wParam and 0xFFFFL).toInt()

internal fun extractSignedLowWord(lParam: Long): Int = (lParam and 0xFFFFL).toShort().toInt()

internal fun extractSignedHighWord(lParam: Long): Int = ((lParam ushr 16) and 0xFFFFL).toShort().toInt()

internal fun classifyWin32PointerMessage(
    uMsg: Int,
    pointerType: Int,
    pointerFlags: Int,
    wasTrackedAsTouch: Boolean,
): Win32TouchAction? {
    val isTouch = pointerType == PT_TOUCH || wasTrackedAsTouch
    if (!isTouch) return null
    val canceled = (pointerFlags and POINTER_FLAG_CANCELED) != 0
    return when (uMsg) {
        WM_POINTERDOWN -> if (pointerType == PT_TOUCH) Win32TouchAction.DOWN else null
        WM_POINTERUPDATE -> when {
            canceled -> Win32TouchAction.CANCEL
            (pointerFlags and POINTER_FLAG_INCONTACT) != 0 -> Win32TouchAction.MOVE
            else -> Win32TouchAction.SWALLOW_ONLY
        }

        WM_POINTERUP -> if (canceled) Win32TouchAction.CANCEL else Win32TouchAction.UP
        WM_POINTERCAPTURECHANGED -> Win32TouchAction.CANCEL
        WM_POINTERENTER, WM_POINTERLEAVE -> Win32TouchAction.SWALLOW_ONLY
        else -> null
    }
}

@Structure.FieldOrder(
    "pointerType",
    "pointerId",
    "frameId",
    "pointerFlags",
    "sourceDevice",
    "hwndTarget",
    "ptPixelLocation",
    "ptHimetricLocation",
    "ptPixelLocationRaw",
    "ptHimetricLocationRaw",
    "dwTime",
    "historyCount",
    "InputData",
    "dwKeyStates",
    "PerformanceCount",
    "ButtonChangeType",
)
internal open class Win32PointerInfo : Structure() {
    @JvmField var pointerType: Int = 0
    @JvmField var pointerId: Int = 0
    @JvmField var frameId: Int = 0
    @JvmField var pointerFlags: Int = 0
    @JvmField var sourceDevice: Pointer? = null
    @JvmField var hwndTarget: HWND? = null
    @JvmField var ptPixelLocation: POINT = POINT()
    @JvmField var ptHimetricLocation: POINT = POINT()
    @JvmField var ptPixelLocationRaw: POINT = POINT()
    @JvmField var ptHimetricLocationRaw: POINT = POINT()
    @JvmField var dwTime: Int = 0
    @JvmField var historyCount: Int = 0
    @JvmField var InputData: Int = 0
    @JvmField var dwKeyStates: Int = 0
    @JvmField var PerformanceCount: Long = 0L
    @JvmField var ButtonChangeType: Int = 0
}

private interface Win32PointerUser32 : StdCallLibrary {
    fun GetPointerInfo(pointerId: Int, pointerInfo: Win32PointerInfo): Boolean
    fun GetPointerType(pointerId: Int, pointerType: IntByReference): Boolean
    fun ScreenToClient(hwnd: HWND, point: POINT): Boolean
}

private object LazyWin32PointerUser32 {
    val instance: Win32PointerUser32? by lazy {
        runCatching {
            Native.load("user32", Win32PointerUser32::class.java, W32APIOptions.DEFAULT_OPTIONS)
        }.getOrNull()
    }
}

/**
 * Windows 原生触控桥接：
 * 通过挂接 SkiaLayer 底层 Win32 HWND 的 `WNDPROC`，直接拦截 `WM_POINTERDOWN/UPDATE/UP/CAPTURECHANGED`
 * 并将 `PT_TOUCH` 触控点转为真正的 [PointerType.Touch] 注入 ComposeScene，同时返回 `0` 阻止
 * `DefWindowProc` 将触控降级为模拟鼠标事件。
 */
object WindowsTouchBridge {
    private val installed = AtomicBoolean(false)
    private val pendingRescan = AtomicBoolean(false)
    private val hooks = ConcurrentHashMap<Long, HookEntry>()
    // 若无法立即从 WNDPROC 链摘除，保留强引用避免 JNA 回调在窗口销毁前被 GC 回收导致原生崩溃
    private val retiredHooks = ConcurrentHashMap.newKeySet<HookEntry>()

    private class HookEntry(
        val hwndValue: Long,
        val hwnd: HWND,
        @Volatile var target: SkiaLayerTouchTarget?,
        @Volatile var originalWndProc: Pointer?,
        val callback: WinUser.WindowProc,
        val activePointerIds: MutableSet<Int> = ConcurrentHashMap.newKeySet(),
        @Volatile var detached: Boolean = false,
    )

    fun install() {
        if (!WindowsNativeTray.isWindowsOs()) return
        if (!installed.compareAndSet(false, true)) return
        if (LazyWin32PointerUser32.instance == null) return

        runCatching {
            val mask = AWTEvent.WINDOW_EVENT_MASK or
                AWTEvent.COMPONENT_EVENT_MASK or
                AWTEvent.HIERARCHY_EVENT_MASK
            Toolkit.getDefaultToolkit().addAWTEventListener(
                AWTEventListener { event ->
                    val source = event.source as? Component ?: return@AWTEventListener
                    val root = SwingUtilities.getWindowAncestor(source) ?: source
                    attachToHierarchy(root)
                },
                mask,
            )
        }
    }

    fun attachToHierarchy(root: Component) {
        if (!WindowsNativeTray.isWindowsOs()) return
        if (LazyWin32PointerUser32.instance == null) return

        var foundUnattached = false
        DesktopTouchBridge.traverseComponents(root) { component ->
            if (component is SkiaLayer) {
                if (!attachSkiaLayer(component)) {
                    foundUnattached = true
                }
            }
        }
        if (foundUnattached && pendingRescan.compareAndSet(false, true)) {
            SwingUtilities.invokeLater {
                try {
                    DesktopTouchBridge.traverseComponents(root) { component ->
                        if (component is SkiaLayer) {
                            attachSkiaLayer(component)
                        }
                    }
                } finally {
                    pendingRescan.set(false)
                }
            }
        }
    }

    private fun attachSkiaLayer(layer: SkiaLayer): Boolean {
        if (!layer.isDisplayable) return false
        val hwndValue = resolveLayerHwnd(layer)
        if (hwndValue == 0L) return false
        if (hooks.containsKey(hwndValue)) return true

        val user32 = User32.INSTANCE
        val hwnd = HWND(Pointer.createConstant(hwndValue))
        val target = SkiaLayerTouchTarget(layer)
        val initialProc = runCatching {
            user32.GetWindowLongPtr(hwnd, GWLP_WNDPROC)?.toPointer()
        }.getOrNull() ?: return false

        lateinit var entry: HookEntry
        val wndProc = WinUser.WindowProc { msgHwnd, uMsg, wParam, lParam ->
            handleWindowMessage(entry, msgHwnd, uMsg, wParam, lParam)
        }
        entry = HookEntry(
            hwndValue = hwndValue,
            hwnd = hwnd,
            target = target,
            originalWndProc = initialProc,
            callback = wndProc,
        )

        val callbackPtr = CallbackReference.getFunctionPointer(wndProc)
        if (hooks.putIfAbsent(hwndValue, entry) != null) return true

        val prevProc = runCatching {
            user32.SetWindowLongPtr(hwnd, GWLP_WNDPROC, callbackPtr)
        }.getOrNull()

        if (prevProc == null || Pointer.nativeValue(prevProc) == 0L) {
            hooks.remove(hwndValue, entry)
            return false
        }
        entry.originalWndProc = prevProc
        return true
    }

    private fun handleWindowMessage(
        entry: HookEntry,
        hwnd: HWND,
        uMsg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): LRESULT {
        if (uMsg == WM_NCDESTROY) {
            uninstallHook(entry, destroying = true)
            return callOriginal(entry, hwnd, uMsg, wParam, lParam)
        }
        if (entry.detached) {
            return callOriginal(entry, hwnd, uMsg, wParam, lParam)
        }

        if (isPointerMessage(uMsg)) {
            val handled = runCatching {
                processPointerMessage(entry, hwnd, uMsg, wParam, lParam)
            }.getOrDefault(false)
            if (handled) {
                return LRESULT(0)
            }
        }

        return callOriginal(entry, hwnd, uMsg, wParam, lParam)
    }

    private fun isPointerMessage(uMsg: Int): Boolean =
        uMsg == WM_POINTERDOWN ||
            uMsg == WM_POINTERUPDATE ||
            uMsg == WM_POINTERUP ||
            uMsg == WM_POINTERENTER ||
            uMsg == WM_POINTERLEAVE ||
            uMsg == WM_POINTERCAPTURECHANGED

    private fun processPointerMessage(
        entry: HookEntry,
        hwnd: HWND,
        uMsg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): Boolean {
        val pointerApi = LazyWin32PointerUser32.instance ?: return false
        val pointerId = extractWin32PointerId(wParam.toLong())
        val wasTracked = entry.activePointerIds.contains(pointerId)

        var pointerType = 0
        var pointerFlags = 0
        var screenX = extractSignedLowWord(lParam.toLong())
        var screenY = extractSignedHighWord(lParam.toLong())

        val pointerInfo = Win32PointerInfo()
        val hasInfo = runCatching { pointerApi.GetPointerInfo(pointerId, pointerInfo) }.getOrDefault(false)
        if (hasInfo) {
            pointerType = pointerInfo.pointerType
            pointerFlags = pointerInfo.pointerFlags
            screenX = pointerInfo.ptPixelLocation.x
            screenY = pointerInfo.ptPixelLocation.y
        } else {
            val typeRef = IntByReference(0)
            if (runCatching { pointerApi.GetPointerType(pointerId, typeRef) }.getOrDefault(false)) {
                pointerType = typeRef.value
            }
        }

        val decision = classifyWin32PointerMessage(
            uMsg = uMsg,
            pointerType = pointerType,
            pointerFlags = pointerFlags,
            wasTrackedAsTouch = wasTracked,
        ) ?: return false

        when (decision) {
            Win32TouchAction.SWALLOW_ONLY -> return true
            Win32TouchAction.DOWN -> entry.activePointerIds.add(pointerId)
            Win32TouchAction.MOVE -> entry.activePointerIds.add(pointerId)
            Win32TouchAction.UP, Win32TouchAction.CANCEL -> entry.activePointerIds.remove(pointerId)
        }

        val clientPt = POINT(screenX, screenY)
        pointerApi.ScreenToClient(hwnd, clientPt)
        val clientRect = RECT()
        val hasRect = User32.INSTANCE.GetClientRect(hwnd, clientRect)
        val clientWidth = if (hasRect) (clientRect.right - clientRect.left).coerceAtLeast(0) else 0
        val clientHeight = if (hasRect) (clientRect.bottom - clientRect.top).coerceAtLeast(0) else 0

        val nativeAction = when (decision) {
            Win32TouchAction.DOWN -> NativeTouchAction.DOWN
            Win32TouchAction.MOVE -> NativeTouchAction.MOVE
            Win32TouchAction.UP -> NativeTouchAction.UP
            Win32TouchAction.CANCEL -> NativeTouchAction.CANCEL
            Win32TouchAction.SWALLOW_ONLY -> return true
        }

        val target = entry.target ?: return false
        target.dispatchOnEdt(
            NativeTouchSample(
                pointerId = pointerId.toLong(),
                action = nativeAction,
                clientX = clientPt.x.toFloat(),
                clientY = clientPt.y.toFloat(),
                clientWidth = clientWidth,
                clientHeight = clientHeight,
                timeMillis = System.currentTimeMillis(),
                pressure = if (nativeAction == NativeTouchAction.UP || nativeAction == NativeTouchAction.CANCEL) 0f else 1f,
                pointerType = PointerType.Touch,
            ),
        )
        return true
    }

    private fun uninstallHook(entry: HookEntry, destroying: Boolean = false) {
        entry.detached = true
        val oldTarget = entry.target
        entry.target = null
        hooks.remove(entry.hwndValue, entry)
        entry.activePointerIds.clear()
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
            retiredHooks.remove(entry)
        } else {
            retiredHooks.add(entry)
        }
        if (oldTarget != null) {
            SwingUtilities.invokeLater { oldTarget.reset() }
        }
    }

    private fun callOriginal(
        entry: HookEntry,
        hwnd: HWND,
        uMsg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): LRESULT {
        val orig = entry.originalWndProc ?: return LRESULT(0)
        return User32.INSTANCE.CallWindowProc(orig, hwnd, uMsg, wParam, lParam)
    }

    private fun resolveLayerHwnd(layer: SkiaLayer): Long {
        val contentHandle = runCatching { layer.contentHandle }.getOrDefault(0L)
        if (contentHandle != 0L) return contentHandle
        val canvasPtr = runCatching { Native.getComponentPointer(layer.canvas) }.getOrNull()
        val canvasHandle = if (canvasPtr != null) Pointer.nativeValue(canvasPtr) else 0L
        if (canvasHandle != 0L) return canvasHandle
        return runCatching { layer.windowHandle }.getOrDefault(0L)
    }
}
