// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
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
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import org.jetbrains.skiko.SkiaLayer
import java.awt.AWTEvent
import java.awt.Component
import java.awt.KeyboardFocusManager
import java.awt.Point
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.AWTEventListener
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.awt.event.InputMethodEvent
import java.awt.event.InputMethodListener
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.font.TextHitInfo
import java.awt.im.InputMethodRequests
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JComponent
import javax.swing.JLayeredPane
import javax.swing.JPanel
import javax.swing.JRootPane
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

internal const val WM_SETFOCUS = 0x0007
internal const val WM_KILLFOCUS = 0x0008
internal const val WM_IME_STARTCOMPOSITION = 0x010D
internal const val WM_IME_ENDCOMPOSITION = 0x010E
internal const val WM_IME_COMPOSITION = 0x010F
internal const val WM_IME_SETCONTEXT = 0x0281
internal const val WM_IME_NOTIFY = 0x0282
internal const val WM_IME_REQUEST = 0x0288
internal const val WM_APP_SYNC_IME = 0x8417

internal const val IMN_CHANGECANDIDATE = 0x0003
internal const val IMN_OPENCANDIDATE = 0x0005
internal const val IMN_SETOPENSTATUS = 0x0008

internal const val IMR_QUERYCHARPOSITION = 0x0006

internal const val CFS_POINT = 0x0002
internal const val CFS_FORCE_POSITION = 0x0020
internal const val CFS_CANDIDATEPOS = 0x0040
internal const val CFS_EXCLUDE = 0x0080

private const val GWLP_WNDPROC = -4
private const val IME_RECOVERY_COOLDOWN_MS = 250L
private const val FALLBACK_CARET_HEIGHT_PX = 24f

val LocalHostAwtWindow = staticCompositionLocalOf<Window?> { null }

internal data class Win32ImeCaretRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(1)
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

internal fun isValidFocusedRootRect(rect: Rect?): Boolean {
    if (rect == null) return false
    if (!rect.left.isFinite() || !rect.top.isFinite() || !rect.right.isFinite() || !rect.bottom.isFinite()) {
        return false
    }
    val w = rect.right - rect.left
    val h = rect.bottom - rect.top
    return w > 0.5f || h > 0.5f
}

internal fun buildFallbackCaretRectFromFieldBounds(fieldRect: Rect?): Rect? {
    if (!isValidFocusedRootRect(fieldRect)) return null
    val r = fieldRect!!
    val caretHeight = (r.bottom - r.top).coerceIn(1f, FALLBACK_CARET_HEIGHT_PX * 2f)
    return Rect(
        left = r.left,
        top = r.top,
        right = (r.left + 2f).coerceAtMost(r.right.coerceAtLeast(r.left + 1f)),
        bottom = r.top + caretHeight,
    )
}

internal fun computeWin32ImeCaretRect(
    rootRect: Rect,
    clientWidth: Int,
    clientHeight: Int,
    componentWidth: Int,
    componentHeight: Int,
    density: Float,
    canvasOffsetInContainerX: Int = 0,
    canvasOffsetInContainerY: Int = 0,
    sceneOriginX: Float = 0f,
    sceneOriginY: Float = 0f,
): Win32ImeCaretRect? {
    if (!isValidFocusedRootRect(rootRect)) return null
    val safeDensity = if (density.isFinite() && density > 0f) density else 1f
    val scaleX = if (clientWidth > 0 && componentWidth > 0) {
        clientWidth.toFloat() / (componentWidth * safeDensity)
    } else {
        1f
    }
    val scaleY = if (clientHeight > 0 && componentHeight > 0) {
        clientHeight.toFloat() / (componentHeight * safeDensity)
    } else {
        1f
    }
    val rawLeft = ((rootRect.left + sceneOriginX - canvasOffsetInContainerX * safeDensity) * scaleX).roundToInt()
    val rawTop = ((rootRect.top + sceneOriginY - canvasOffsetInContainerY * safeDensity) * scaleY).roundToInt()
    val rawRight = ((rootRect.right + sceneOriginX - canvasOffsetInContainerX * safeDensity) * scaleX).roundToInt()
    val rawBottom = ((rootRect.bottom + sceneOriginY - canvasOffsetInContainerY * safeDensity) * scaleY).roundToInt()

    val left = if (clientWidth > 0) rawLeft.coerceIn(0, (clientWidth - 1).coerceAtLeast(0)) else rawLeft
    val top = if (clientHeight > 0) rawTop.coerceIn(0, (clientHeight - 1).coerceAtLeast(0)) else rawTop
    val minRight = left + 1
    val minBottom = top + 1
    val right = if (clientWidth > 0) {
        maxOf(rawRight, minRight).coerceAtMost(clientWidth.coerceAtLeast(minRight))
    } else {
        maxOf(rawRight, minRight)
    }
    val bottom = if (clientHeight > 0) {
        maxOf(rawBottom, minBottom).coerceAtMost(clientHeight.coerceAtLeast(minBottom))
    } else {
        maxOf(rawBottom, minBottom)
    }
    return Win32ImeCaretRect(left = left, top = top, right = right, bottom = bottom)
}

internal fun shouldSyncImeBeforeOriginalProc(uMsg: Int, wParam: Long): Boolean =
    when (uMsg) {
        WM_IME_STARTCOMPOSITION,
        WM_IME_COMPOSITION,
        -> true

        WM_IME_NOTIFY -> {
            val command = wParam.toInt()
            command == IMN_OPENCANDIDATE ||
                command == IMN_CHANGECANDIDATE ||
                command == IMN_SETOPENSTATUS
        }

        else -> false
    }

internal fun shouldSyncImeAfterOriginalProc(uMsg: Int, wParam: Long): Boolean =
    when (uMsg) {
        WM_SETFOCUS -> true
        WM_IME_SETCONTEXT -> wParam != 0L
        else -> false
    }

internal fun isQueryCharPositionRequest(uMsg: Int, wParam: Long, lParam: Long): Boolean =
    uMsg == WM_IME_REQUEST && wParam.toInt() == IMR_QUERYCHARPOSITION && lParam != 0L

internal fun isStrandedFocusOwner(
    focusOwner: Component?,
    window: Window,
    canvas: Component,
): Boolean {
    if (focusOwner === canvas) return false
    if (focusOwner == null) return true
    if (focusOwner === window) return true
    if (focusOwner is JRootPane || focusOwner is JLayeredPane) return true
    val className = focusOwner.javaClass.name
    if (className.endsWith("ComposeSceneMediator\$InvisibleComponent")) return true
    if (focusOwner is JPanel && focusOwner.parent is JRootPane) return true
    return false
}

@Structure.FieldOrder("dwStyle", "ptCurrentPos", "rcArea")
internal open class Win32CompositionForm : Structure() {
    @JvmField var dwStyle: Int = 0
    @JvmField var ptCurrentPos: POINT = POINT()
    @JvmField var rcArea: RECT = RECT()
}

@Structure.FieldOrder("dwIndex", "dwStyle", "ptCurrentPos", "rcArea")
internal open class Win32CandidateForm : Structure() {
    @JvmField var dwIndex: Int = 0
    @JvmField var dwStyle: Int = 0
    @JvmField var ptCurrentPos: POINT = POINT()
    @JvmField var rcArea: RECT = RECT()
}

@Structure.FieldOrder("dwSize", "dwCharPos", "pt", "cLineHeight", "rcDocument")
internal open class Win32ImeCharPosition : Structure {
    @JvmField var dwSize: Int = 0
    @JvmField var dwCharPos: Int = 0
    @JvmField var pt: POINT = POINT()
    @JvmField var cLineHeight: Int = 0
    @JvmField var rcDocument: RECT = RECT()

    constructor() : super() {
        dwSize = size()
    }

    constructor(pointer: Pointer) : super(pointer) {
        read()
    }
}

internal interface Win32Imm32 : StdCallLibrary {
    fun ImmGetContext(hwnd: HWND): Pointer?
    fun ImmReleaseContext(hwnd: HWND, himc: Pointer): Boolean
    fun ImmSetCompositionWindow(himc: Pointer, lpCompForm: Win32CompositionForm): Boolean
    fun ImmSetCandidateWindow(himc: Pointer, lpCandidate: Win32CandidateForm): Boolean
}

internal interface Win32CaretUser32 : StdCallLibrary {
    fun CreateCaret(hwnd: HWND, hBitmap: Pointer?, nWidth: Int, nHeight: Int): Boolean
    fun SetCaretPos(x: Int, y: Int): Boolean
    fun DestroyCaret(): Boolean
    fun GetFocus(): HWND?
    fun ClientToScreen(hwnd: HWND, pt: POINT): Boolean
    fun ScreenToClient(hwnd: HWND, pt: POINT): Boolean
}

internal object LazyWin32Imm32 {
    val instance: Win32Imm32? by lazy {
        runCatching {
            Native.load("imm32", Win32Imm32::class.java)
        }.getOrNull()
    }
}

internal object LazyWin32CaretUser32 {
    val instance: Win32CaretUser32? by lazy {
        runCatching {
            Native.load("user32", Win32CaretUser32::class.java)
        }.getOrNull()
    }
}

/**
 * Windows CUAS (TSF <-> IMM32) 输入法定位与焦点同步桥接：
 *
 * 1. 解决首次输入候选框错位 / 需二次输入才定位的问题：
 *    - 多数 TSF 输入法（含原生 TSF TIP 经 CUAS 桥接至 AWT）在首次按键 `OnTestKeyDown`（组合尚未开始前）
 *      会先调用 `ITfContextView::GetTextExt()`（CUAS 同步发送 `WM_IME_REQUEST(IMR_QUERYCHARPOSITION)`），
 *      失败后再读取 `GetGUIThreadInfo().rcCaret`（依赖 Win32 线程级 `CreateCaret` / `SetCaretPos`）。
 *    - OpenJDK `awt.dll` 既不响应 `WM_IME_REQUEST(IMR_QUERYCHARPOSITION)`，也不维护 Win32 Caret，
 *      仅在 `WM_IME_STARTCOMPOSITION` 后异步向 EDT 投递 `ImmSetCandidateWindow(CFS_CANDIDATEPOS)`，
 *      导致首键候选框落到窗口左上角或旧输入框位置，第二次输入才修正。
 *    - 本桥接将最新物理客户端像素级光标矩形通过 `WM_APP_SYNC_IME` 投递到 **AWT-Windows GUI 所属线程** 执行：
 *      (a) 在聚焦的 `HardwareLayer` HWND 上维护隐藏的 Win32 Caret（`CreateCaret` + `SetCaretPos`，不调用 `ShowCaret`），
 *          使 `GetGUIThreadInfo().rcCaret` 在聚焦瞬间及首次按键前即刻准确；
 *      (b) 在 `WNDPROC` 中同步响应 `WM_IME_REQUEST(IMR_QUERYCHARPOSITION)`，直接向 CUAS 返回屏幕物理坐标；
 *      (c) 在 GUI 所属线程同步写入 `ImmSetCompositionWindow(CFS_FORCE_POSITION)` 与 `ImmSetCandidateWindow(CFS_EXCLUDE)`。
 *
 * 2. 解决特定操作后输入框或输入法失效的问题：
 *    当弹窗/菜单关闭、窗口激活或焦点快速切换导致 AWT 焦点滞留在 `JFrame` / `InvisibleComponent`，
 *    或 `WInputMethod.disableNativeIME` 提前分离了 HWND 的 `HIMC` 时，主动恢复 `SkiaLayer.canvas` 焦点与原生 IME 绑定。
 */
object WindowsImeBridge {
    private val installed = AtomicBoolean(false)
    private val pendingRescan = AtomicBoolean(false)
    private val hooks = ConcurrentHashMap<Long, ImeHookEntry>()
    private val layerToHwnd = ConcurrentHashMap<SkiaLayer, Long>()
    private val retiredHooks = ConcurrentHashMap.newKeySet<ImeHookEntry>()

    private class ImeHookEntry(
        val hwndValue: Long,
        val hwnd: HWND,
        val canvasHwnd: HWND?,
        @Volatile var layer: SkiaLayer?,
        @Volatile var originalWndProc: Pointer?,
        val callback: WinUser.WindowProc,
        @Volatile var hasActiveInput: Boolean = false,
        @Volatile var cachedCaretRect: Win32ImeCaretRect? = null,
        @Volatile var fallbackFieldRectInRoot: Rect? = null,
        @Volatile var lastImeRecoveryAtMs: Long = 0L,
        @Volatile var detached: Boolean = false,
        // 仅在 AWT-Windows GUI 线程内读写
        var caretOwned: Boolean = false,
        var lastCaretHeight: Int = 0,
        val edtSyncQueued: AtomicBoolean = AtomicBoolean(false),
        val postStartCompQueued: AtomicBoolean = AtomicBoolean(false),
        val nativeSyncQueued: AtomicBoolean = AtomicBoolean(false),
        @Volatile var focusListener: FocusAdapter? = null,
        @Volatile var keyListener: KeyAdapter? = null,
        @Volatile var mouseListener: MouseAdapter? = null,
        @Volatile var inputMethodListener: InputMethodListener? = null,
        @Volatile var componentListener: ComponentAdapter? = null,
    )

    fun install() {
        if (!WindowsNativeTray.isWindowsOs()) return
        if (!installed.compareAndSet(false, true)) return
        if (LazyWin32Imm32.instance == null || LazyWin32CaretUser32.instance == null) return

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
        if (LazyWin32Imm32.instance == null || LazyWin32CaretUser32.instance == null) return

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

    fun syncWindowOnEdt(
        window: Window?,
        fallbackFieldRectInRoot: Rect? = null,
        allowImeRecovery: Boolean = false,
    ) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val targetWindow = window ?: return
        val runnable = Runnable {
            if (!targetWindow.isDisplayable || !targetWindow.isShowing) return@Runnable
            attachToHierarchy(targetWindow)
            val layer = findPrimarySkiaLayer(targetWindow) ?: return@Runnable
            val entry = resolveEntryForLayer(layer) ?: return@Runnable
            if (fallbackFieldRectInRoot != null && isValidFocusedRootRect(fallbackFieldRectInRoot)) {
                entry.fallbackFieldRectInRoot = fallbackFieldRectInRoot
            }
            syncEntryOnEdt(entry, allowImeRecovery = allowImeRecovery)
        }
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run()
        } else {
            SwingUtilities.invokeLater(runnable)
        }
    }

    private fun attachSkiaLayer(layer: SkiaLayer): Boolean {
        if (!layer.isDisplayable) return false
        val hwndValue = resolveImeTargetHwnd(layer)
        if (hwndValue == 0L) return false
        if (hooks.containsKey(hwndValue)) {
            layerToHwnd[layer] = hwndValue
            return true
        }

        val user32 = User32.INSTANCE
        val hwnd = HWND(Pointer.createConstant(hwndValue))
        val canvasHwndValue = resolveCanvasHwnd(layer)
        val canvasHwnd = if (canvasHwndValue != 0L) HWND(Pointer.createConstant(canvasHwndValue)) else null
        val initialProc = runCatching {
            user32.GetWindowLongPtr(hwnd, GWLP_WNDPROC)?.toPointer()
        }.getOrNull() ?: return false

        lateinit var entry: ImeHookEntry
        val wndProc = WinUser.WindowProc { msgHwnd, uMsg, wParam, lParam ->
            handleWindowMessage(entry, msgHwnd, uMsg, wParam, lParam)
        }
        entry = ImeHookEntry(
            hwndValue = hwndValue,
            hwnd = hwnd,
            canvasHwnd = canvasHwnd,
            layer = layer,
            originalWndProc = initialProc,
            callback = wndProc,
        )

        val callbackPtr = CallbackReference.getFunctionPointer(wndProc)
        if (hooks.putIfAbsent(hwndValue, entry) != null) {
            layerToHwnd[layer] = hwndValue
            return true
        }

        val prevProc = runCatching {
            user32.SetWindowLongPtr(hwnd, GWLP_WNDPROC, callbackPtr)
        }.getOrNull()
        if (prevProc == null || Pointer.nativeValue(prevProc) == 0L) {
            hooks.remove(hwndValue, entry)
            return false
        }
        entry.originalWndProc = prevProc
        layerToHwnd[layer] = hwndValue
        installAwtSyncListeners(entry)
        scheduleEdtSync(entry, allowImeRecovery = false)
        return true
    }

    private fun installAwtSyncListeners(entry: ImeHookEntry) {
        val canvas = entry.layer?.canvas ?: return
        val focusListener = object : FocusAdapter() {
            override fun focusGained(e: FocusEvent?) {
                scheduleEdtSync(entry, allowImeRecovery = true)
            }

            override fun focusLost(e: FocusEvent?) {
                if (e?.isTemporary != true) {
                    scheduleEdtSync(entry, allowImeRecovery = false)
                }
            }
        }
        val keyListener = object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent?) {
                scheduleEdtSync(entry, allowImeRecovery = false)
            }

            override fun keyReleased(e: KeyEvent?) {
                scheduleEdtSync(entry, allowImeRecovery = false)
            }
        }
        val mouseListener = object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent?) {
                scheduleEdtSync(entry, allowImeRecovery = false)
            }

            override fun mouseReleased(e: MouseEvent?) {
                scheduleEdtSync(entry, allowImeRecovery = true)
            }
        }
        val inputMethodListener = object : InputMethodListener {
            override fun inputMethodTextChanged(event: InputMethodEvent?) {
                scheduleEdtSync(entry, allowImeRecovery = false)
            }

            override fun caretPositionChanged(event: InputMethodEvent?) {
                scheduleEdtSync(entry, allowImeRecovery = false)
            }
        }
        val componentListener = object : ComponentAdapter() {
            override fun componentMoved(e: ComponentEvent?) {
                scheduleEdtSync(entry, allowImeRecovery = false)
            }

            override fun componentResized(e: ComponentEvent?) {
                scheduleEdtSync(entry, allowImeRecovery = false)
            }
        }
        entry.focusListener = focusListener
        entry.keyListener = keyListener
        entry.mouseListener = mouseListener
        entry.inputMethodListener = inputMethodListener
        entry.componentListener = componentListener
        canvas.addFocusListener(focusListener)
        canvas.addKeyListener(keyListener)
        canvas.addMouseListener(mouseListener)
        canvas.addInputMethodListener(inputMethodListener)
        canvas.addComponentListener(componentListener)
    }

    private fun uninstallAwtSyncListeners(entry: ImeHookEntry, layer: SkiaLayer?) {
        val canvas = layer?.canvas
        val fl = entry.focusListener.also { entry.focusListener = null }
        val kl = entry.keyListener.also { entry.keyListener = null }
        val ml = entry.mouseListener.also { entry.mouseListener = null }
        val iml = entry.inputMethodListener.also { entry.inputMethodListener = null }
        val cl = entry.componentListener.also { entry.componentListener = null }
        if (canvas != null) {
            if (fl != null) runCatching { canvas.removeFocusListener(fl) }
            if (kl != null) runCatching { canvas.removeKeyListener(kl) }
            if (ml != null) runCatching { canvas.removeMouseListener(ml) }
            if (iml != null) runCatching { canvas.removeInputMethodListener(iml) }
            if (cl != null) runCatching { canvas.removeComponentListener(cl) }
        }
    }

    private fun handleWindowMessage(
        entry: ImeHookEntry,
        hwnd: HWND,
        uMsg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): LRESULT {
        if (uMsg == WM_NCDESTROY) {
            destroyNativeCaretOnGuiThread(entry)
            uninstallHook(entry, destroying = true)
            return callOriginal(entry, hwnd, uMsg, wParam, lParam)
        }
        if (entry.detached) {
            return callOriginal(entry, hwnd, uMsg, wParam, lParam)
        }

        if (uMsg == WM_APP_SYNC_IME) {
            entry.nativeSyncQueued.set(false)
            applyCaretAndImmOnGuiThread(entry, hwnd)
            return LRESULT(0)
        }

        if (uMsg == WM_KILLFOCUS) {
            destroyNativeCaretOnGuiThread(entry)
            return callOriginal(entry, hwnd, uMsg, wParam, lParam)
        }

        val wParamLong = wParam.toLong()
        val lParamLong = lParam.toLong()

        // CUAS (msctf.dll) 在 ITfContextView::GetTextExt 中同步发送 WM_IME_REQUEST(IMR_QUERYCHARPOSITION)
        if (isQueryCharPositionRequest(uMsg, wParamLong, lParamLong)) {
            if (handleQueryCharPosition(entry, hwnd, lParamLong)) {
                return LRESULT(1)
            }
        }

        if (shouldSyncImeBeforeOriginalProc(uMsg, wParamLong)) {
            applyCaretAndImmOnGuiThread(entry, hwnd)
        }

        val result = callOriginal(entry, hwnd, uMsg, wParam, lParam)

        if (shouldSyncImeAfterOriginalProc(uMsg, wParamLong)) {
            applyCaretAndImmOnGuiThread(entry, hwnd)
            scheduleEdtSync(entry, allowImeRecovery = uMsg == WM_SETFOCUS)
        } else if (uMsg == WM_IME_STARTCOMPOSITION) {
            // 在 OpenJDK 的异步 WInputMethod$1 之后再次刷新一次，避免其用旧坐标或 CFS_CANDIDATEPOS 覆盖 CFS_EXCLUDE
            schedulePostStartCompositionSync(entry)
        }

        return result
    }

    private fun handleQueryCharPosition(entry: ImeHookEntry, hwnd: HWND, lParamLong: Long): Boolean {
        if (!entry.hasActiveInput) return false
        val caret = entry.cachedCaretRect ?: return false
        val user32Ext = LazyWin32CaretUser32.instance ?: return false
        return runCatching {
            val icp = Win32ImeCharPosition(Pointer(lParamLong))
            val ptScreen = POINT(caret.left, caret.top)
            if (!user32Ext.ClientToScreen(hwnd, ptScreen)) return@runCatching false

            val clientRect = RECT()
            val hasClient = User32.INSTANCE.GetClientRect(hwnd, clientRect)
            val docTopLeft = POINT(if (hasClient) clientRect.left else 0, if (hasClient) clientRect.top else 0)
            val docBottomRight = POINT(
                if (hasClient) clientRect.right else caret.right,
                if (hasClient) clientRect.bottom else caret.bottom,
            )
            user32Ext.ClientToScreen(hwnd, docTopLeft)
            user32Ext.ClientToScreen(hwnd, docBottomRight)

            icp.pt.x = ptScreen.x
            icp.pt.y = ptScreen.y
            icp.cLineHeight = caret.height
            icp.rcDocument.left = docTopLeft.x
            icp.rcDocument.top = docTopLeft.y
            icp.rcDocument.right = docBottomRight.x
            icp.rcDocument.bottom = docBottomRight.y
            icp.write()
            true
        }.getOrDefault(false)
    }

    private fun applyCaretAndImmOnGuiThread(entry: ImeHookEntry, hwnd: HWND) {
        val caret = if (entry.hasActiveInput) entry.cachedCaretRect else null
        if (caret == null) {
            destroyNativeCaretOnGuiThread(entry)
            return
        }
        updateHiddenNativeCaretOnGuiThread(entry, hwnd, caret)
        applyImePositionOnGuiThread(hwnd, caret)
    }

    private fun updateHiddenNativeCaretOnGuiThread(
        entry: ImeHookEntry,
        hwnd: HWND,
        caret: Win32ImeCaretRect,
    ) {
        val user32Ext = LazyWin32CaretUser32.instance ?: return
        val focusedHwnd = runCatching { user32Ext.GetFocus() }.getOrNull()
        val isHwndFocused = focusedHwnd != null &&
            Pointer.nativeValue(focusedHwnd.pointer) == entry.hwndValue
        if (!isHwndFocused) {
            return
        }
        val height = caret.height.coerceIn(1, 256)
        if (!entry.caretOwned || entry.lastCaretHeight != height) {
            val created = runCatching { user32Ext.CreateCaret(hwnd, null, 1, height) }.getOrDefault(false)
            if (created) {
                entry.caretOwned = true
                entry.lastCaretHeight = height
            }
        }
        if (entry.caretOwned) {
            // 不调用 ShowCaret，避免在 Skia 画布上叠绘系统闪烁光标；GetGUIThreadInfo().rcCaret 仍会返回精确位置
            runCatching { user32Ext.SetCaretPos(caret.left, caret.top) }
        }
    }

    private fun destroyNativeCaretOnGuiThread(entry: ImeHookEntry) {
        if (!entry.caretOwned) return
        entry.caretOwned = false
        entry.lastCaretHeight = 0
        val user32Ext = LazyWin32CaretUser32.instance ?: return
        runCatching { user32Ext.DestroyCaret() }
    }

    private fun postNativeSyncToGuiThread(entry: ImeHookEntry) {
        if (entry.detached) return
        if (!entry.nativeSyncQueued.compareAndSet(false, true)) return
        val posted = runCatching {
            User32.INSTANCE.PostMessage(entry.hwnd, WM_APP_SYNC_IME, WPARAM(0), LPARAM(0))
            true
        }.getOrDefault(false)
        if (!posted) {
            entry.nativeSyncQueued.set(false)
        }
    }

    private fun schedulePostStartCompositionSync(entry: ImeHookEntry) {
        if (entry.detached) return
        if (!entry.postStartCompQueued.compareAndSet(false, true)) return
        SwingUtilities.invokeLater {
            entry.postStartCompQueued.set(false)
            if (!entry.detached) {
                syncEntryOnEdt(entry, allowImeRecovery = false)
            }
        }
    }

    private fun scheduleEdtSync(entry: ImeHookEntry, allowImeRecovery: Boolean) {
        if (entry.detached) return
        if (!entry.edtSyncQueued.compareAndSet(false, true)) return
        SwingUtilities.invokeLater {
            entry.edtSyncQueued.set(false)
            if (!entry.detached) {
                syncEntryOnEdt(entry, allowImeRecovery = allowImeRecovery)
            }
        }
    }

    private fun syncEntryOnEdt(entry: ImeHookEntry, allowImeRecovery: Boolean) {
        val layer = entry.layer ?: return
        if (!layer.isDisplayable || !layer.isShowing) return
        val activeRequests = runCatching { layer.inputMethodRequests }.getOrNull()
        if (activeRequests == null) {
            if (entry.hasActiveInput || entry.cachedCaretRect != null) {
                entry.hasActiveInput = false
                entry.cachedCaretRect = null
                postNativeSyncToGuiThread(entry)
            }
            return
        }
        entry.hasActiveInput = true

        if (allowImeRecovery) {
            recoverDetachedNativeImeIfNeeded(entry, layer)
        }

        val resolved = resolveCaretRectInClientPx(entry, layer, activeRequests) ?: return
        entry.cachedCaretRect = resolved
        postNativeSyncToGuiThread(entry)
    }

    private fun recoverDetachedNativeImeIfNeeded(entry: ImeHookEntry, layer: SkiaLayer) {
        val imm32 = LazyWin32Imm32.instance ?: return
        val window = SwingUtilities.getWindowAncestor(layer) ?: return
        if (!window.isActive) return
        val canvas = layer.canvas
        if (!canvas.isFocusOwner) return

        val himc = runCatching { imm32.ImmGetContext(entry.hwnd) }.getOrNull()
        if (himc != null) {
            runCatching { imm32.ImmReleaseContext(entry.hwnd, himc) }
            return
        }

        // Compose 输入会话已开启且 canvas 持有焦点，但 Win32 HIMC 仍被 AWT WInputMethod 分离：
        // 触发一次去抖后的 resetFocus 让 AWT InputContext 重新激活原生 IME。
        val now = System.currentTimeMillis()
        if (now - entry.lastImeRecoveryAtMs < IME_RECOVERY_COOLDOWN_MS) return
        entry.lastImeRecoveryAtMs = now

        runCatching { layer.enableInputMethods(true) }
        val mediator = SkiaLayerTouchTarget.resolveMediator(layer) ?: return
        runCatching {
            val resetFocusMethod = mediator.javaClass.getDeclaredMethod("resetFocus").apply {
                isAccessible = true
            }
            resetFocusMethod.invoke(mediator)
        }
    }

    private fun resolveCaretRectInClientPx(
        entry: ImeHookEntry,
        layer: SkiaLayer,
        requests: InputMethodRequests,
    ): Win32ImeCaretRect? {
        val canvas = layer.canvas
        val sourceHwnd = entry.canvasHwnd ?: entry.hwnd
        val clientRect = RECT()
        val hasClientRect = runCatching { User32.INSTANCE.GetClientRect(sourceHwnd, clientRect) }.getOrDefault(false)
        val clientWidth = if (hasClientRect) (clientRect.right - clientRect.left).coerceAtLeast(0) else 0
        val clientHeight = if (hasClientRect) (clientRect.bottom - clientRect.top).coerceAtLeast(0) else 0
        val componentWidth = canvas.width.takeIf { it > 0 } ?: layer.width
        val componentHeight = canvas.height.takeIf { it > 0 } ?: layer.height
        val density = resolveLayerDensity(layer)

        val mediator = SkiaLayerTouchTarget.resolveMediator(layer)
        val container = mediator?.let { resolveMediatorContainer(it) }
        val canvasOffset = if (container != null) {
            runCatching { SwingUtilities.convertPoint(canvas, Point(0, 0), container) }.getOrNull() ?: Point(0, 0)
        } else {
            Point(0, 0)
        }
        val sceneOrigin = mediator?.let { resolveMediatorSceneBounds(it)?.topLeft }

        val rootRect = extractComposeRootCaretRect(requests)
            ?: buildFallbackCaretRectFromFieldBounds(entry.fallbackFieldRectInRoot)

        val canvasCaret = if (rootRect != null) {
            computeWin32ImeCaretRect(
                rootRect = rootRect,
                clientWidth = clientWidth,
                clientHeight = clientHeight,
                componentWidth = componentWidth,
                componentHeight = componentHeight,
                density = density,
                canvasOffsetInContainerX = canvasOffset.x,
                canvasOffsetInContainerY = canvasOffset.y,
                sceneOriginX = sceneOrigin?.x ?: 0f,
                sceneOriginY = sceneOrigin?.y ?: 0f,
            )
        } else {
            // 兜底：通过标准 InputMethodRequests.getTextLocation 推算客户端像素坐标
            val awtRect = runCatching { requests.getTextLocation(TextHitInfo.leading(0)) }.getOrNull() ?: return null
            val compLoc = runCatching { layer.locationOnScreen }.getOrNull() ?: return null
            val relLogicalX = awtRect.x - compLoc.x
            val relLogicalY = awtRect.y - compLoc.y
            if (relLogicalX == 0 && relLogicalY == 0 && awtRect.width <= 0 && awtRect.height <= 0) {
                return null
            }
            val syntheticRoot = Rect(
                left = relLogicalX * density,
                top = relLogicalY * density,
                right = (relLogicalX + awtRect.width.coerceAtLeast(1)) * density,
                bottom = (relLogicalY + awtRect.height.coerceAtLeast(16)) * density,
            )
            computeWin32ImeCaretRect(
                rootRect = syntheticRoot,
                clientWidth = clientWidth,
                clientHeight = clientHeight,
                componentWidth = componentWidth,
                componentHeight = componentHeight,
                density = density,
                canvasOffsetInContainerX = canvasOffset.x,
                canvasOffsetInContainerY = canvasOffset.y,
                sceneOriginX = sceneOrigin?.x ?: 0f,
                sceneOriginY = sceneOrigin?.y ?: 0f,
            )
        } ?: return null

        return translateClientCaretToTargetHwnd(sourceHwnd, entry.hwnd, canvasCaret)
    }

    private fun translateClientCaretToTargetHwnd(
        sourceHwnd: HWND,
        targetHwnd: HWND,
        caret: Win32ImeCaretRect,
    ): Win32ImeCaretRect {
        if (Pointer.nativeValue(sourceHwnd.pointer) == Pointer.nativeValue(targetHwnd.pointer)) {
            return caret
        }
        val user32Ext = LazyWin32CaretUser32.instance ?: return caret
        return runCatching {
            val tl = POINT(caret.left, caret.top)
            val br = POINT(caret.right, caret.bottom)
            if (!user32Ext.ClientToScreen(sourceHwnd, tl) || !user32Ext.ClientToScreen(sourceHwnd, br)) {
                return@runCatching caret
            }
            if (!user32Ext.ScreenToClient(targetHwnd, tl) || !user32Ext.ScreenToClient(targetHwnd, br)) {
                return@runCatching caret
            }
            Win32ImeCaretRect(
                left = tl.x,
                top = tl.y,
                right = maxOf(br.x, tl.x + 1),
                bottom = maxOf(br.y, tl.y + 1),
            )
        }.getOrDefault(caret)
    }

    private fun extractComposeRootCaretRect(requests: InputMethodRequests): Rect? {
        val className = requests.javaClass.name
        // 1. Compose Desktop 1.8+ / 1.12 DesktopTextInputService2 -> InputMethodSession
        if (className == "androidx.compose.ui.platform.InputMethodSession") {
            val requestObj = runCatching {
                val field = SkiaLayerTouchTarget.findField(requests.javaClass, "request") ?: return@runCatching null
                field.isAccessible = true
                field.get(requests)
            }.getOrNull() ?: return null

            val focusedRect = invokeRectProvider(requestObj, "getFocusedRectInRoot")
            if (isValidFocusedRootRect(focusedRect)) {
                return focusedRect
            }
            val textFieldRect = invokeRectProvider(requestObj, "getTextFieldRectInRoot")
            return buildFallbackCaretRectFromFieldBounds(textFieldRect)
        }

        // 2. Legacy DesktopTextInputService -> methodRequestsForInput$1
        if (className.startsWith("androidx.compose.ui.platform.DesktopTextInputService\$")) {
            val currentInput = runCatching {
                val field = SkiaLayerTouchTarget.findField(requests.javaClass, "\$input") ?: return@runCatching null
                field.isAccessible = true
                field.get(requests)
            }.getOrNull() ?: return null
            val focusedRect = runCatching {
                val getter = currentInput.javaClass.getMethod("getFocusedRect")
                getter.isAccessible = true
                getter.invoke(currentInput) as? Rect
            }.getOrNull()
            if (isValidFocusedRootRect(focusedRect)) {
                return focusedRect
            }
        }
        return null
    }

    private fun invokeRectProvider(target: Any, getterName: String): Rect? = runCatching {
        val getter = target.javaClass.getMethod(getterName)
        getter.isAccessible = true
        val provider = getter.invoke(target) as? Function0<*> ?: return@runCatching null
        provider.invoke() as? Rect
    }.getOrNull()

    private fun applyImePositionOnGuiThread(hwnd: HWND, caret: Win32ImeCaretRect): Boolean {
        val imm32 = LazyWin32Imm32.instance ?: return false
        val himc = runCatching { imm32.ImmGetContext(hwnd) }.getOrNull() ?: return false
        return try {
            val compForm = Win32CompositionForm().apply {
                dwStyle = CFS_FORCE_POSITION
                ptCurrentPos.x = caret.left
                ptCurrentPos.y = caret.top
                rcArea.left = caret.left
                rcArea.top = caret.top
                rcArea.right = caret.right
                rcArea.bottom = caret.bottom
                write()
            }
            val compOk = runCatching { imm32.ImmSetCompositionWindow(himc, compForm) }.getOrDefault(false)

            val candForm = Win32CandidateForm().apply {
                dwIndex = 0
                dwStyle = CFS_EXCLUDE
                ptCurrentPos.x = caret.left
                ptCurrentPos.y = caret.bottom
                rcArea.left = caret.left
                rcArea.top = caret.top
                rcArea.right = caret.right
                rcArea.bottom = caret.bottom
                write()
            }
            val candOk = runCatching { imm32.ImmSetCandidateWindow(himc, candForm) }.getOrDefault(false)
            compOk || candOk
        } finally {
            runCatching { imm32.ImmReleaseContext(hwnd, himc) }
        }
    }

    private fun uninstallHook(entry: ImeHookEntry, destroying: Boolean = false) {
        entry.detached = true
        val oldLayer = entry.layer
        entry.layer = null
        uninstallAwtSyncListeners(entry, oldLayer)
        hooks.remove(entry.hwndValue, entry)
        if (oldLayer != null) {
            layerToHwnd.remove(oldLayer, entry.hwndValue)
        }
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
    }

    private fun callOriginal(
        entry: ImeHookEntry,
        hwnd: HWND,
        uMsg: Int,
        wParam: WPARAM,
        lParam: LPARAM,
    ): LRESULT {
        val orig = entry.originalWndProc ?: return LRESULT(0)
        return User32.INSTANCE.CallWindowProc(orig, hwnd, uMsg, wParam, lParam)
    }

    private fun resolveEntryForLayer(layer: SkiaLayer): ImeHookEntry? {
        val cachedHwnd = layerToHwnd[layer]
        if (cachedHwnd != null) {
            hooks[cachedHwnd]?.let { return it }
        }
        val hwndValue = resolveImeTargetHwnd(layer)
        if (hwndValue == 0L) return null
        return hooks[hwndValue]?.also { layerToHwnd[layer] = hwndValue }
    }

    /**
     * OpenJDK Windows AWT 仅让顶层 `SunAwtFrame` / `SunAwtDialog` 持有真正的 Win32 键盘焦点（`GetFocus()`）、
     * `HIMC` 与 `WM_IME_*` / `WM_IME_REQUEST` 消息路由，子 `SunAwtCanvas` 不持有 Win32 焦点。
     * 因此 IME 与隐藏 Win32 Caret 必须挂接在顶层窗口 HWND 上。
     */
    private fun resolveImeTargetHwnd(layer: SkiaLayer): Long {
        val window = SwingUtilities.getWindowAncestor(layer)
        if (window != null && window.isDisplayable) {
            val winPtr = runCatching { Native.getComponentPointer(window) }.getOrNull()
            val winHandle = if (winPtr != null) Pointer.nativeValue(winPtr) else 0L
            if (winHandle != 0L) return winHandle
        }
        val windowHandle = runCatching { layer.windowHandle }.getOrDefault(0L)
        if (windowHandle != 0L) return windowHandle
        return resolveCanvasHwnd(layer)
    }

    private fun resolveCanvasHwnd(layer: SkiaLayer): Long {
        val contentHandle = runCatching { layer.contentHandle }.getOrDefault(0L)
        if (contentHandle != 0L) return contentHandle
        val canvasPtr = runCatching { Native.getComponentPointer(layer.canvas) }.getOrNull()
        return if (canvasPtr != null) Pointer.nativeValue(canvasPtr) else 0L
    }

    private fun resolveLayerDensity(layer: SkiaLayer): Float {
        val contentScale = runCatching { layer.contentScale }.getOrDefault(1f)
        if (contentScale.isFinite() && contentScale > 0f) return contentScale
        val gcScale = runCatching {
            layer.graphicsConfiguration?.defaultTransform?.scaleX?.toFloat()
        }.getOrNull()
        if (gcScale != null && gcScale.isFinite() && gcScale > 0f) return gcScale
        return 1f
    }

    private fun resolveMediatorContainer(mediator: Any): JComponent? {
        val field = SkiaLayerTouchTarget.findField(mediator.javaClass, "container") ?: return null
        return runCatching {
            field.isAccessible = true
            field.get(mediator) as? JComponent
        }.getOrNull()
    }

    private fun resolveMediatorSceneBounds(mediator: Any): Rect? {
        val field = SkiaLayerTouchTarget.findField(mediator.javaClass, "sceneBoundsInPx") ?: return null
        return runCatching {
            field.isAccessible = true
            field.get(mediator) as? Rect
        }.getOrNull()
    }

    internal fun findPrimarySkiaLayer(root: Component): SkiaLayer? {
        var found: SkiaLayer? = null
        DesktopTouchBridge.traverseComponents(root) { comp ->
            if (found == null && comp is SkiaLayer && comp.isDisplayable) {
                found = comp
            }
        }
        return found
    }
}

/**
 * 跨平台桌面输入框焦点与 IME 协调工具：
 * 统一处理 AWT `SkiaLayer.canvas` 焦点落点、Windows CUAS 候选框同步与安全结束残留组合输入。
 */
object DesktopInputFocusBridge {
    fun install() {
        WindowsImeBridge.install()
    }

    fun attachToWindow(window: Window) {
        WindowsImeBridge.attachToHierarchy(window)
    }

    fun resolveTargetWindow(explicitWindow: Window? = null): Window? {
        val active = runCatching {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
        }.getOrNull()
        if (active != null && active.isShowing) {
            return active
        }
        return explicitWindow?.takeIf { it.isShowing } ?: active ?: explicitWindow
    }

    fun focusComposeWindow(window: Window) {
        val runnable = Runnable {
            if (!window.isDisplayable || !window.isShowing) return@Runnable
            val layer = WindowsImeBridge.findPrimarySkiaLayer(window)
            val canvas = layer?.canvas
            if (canvas != null && canvas.isDisplayable && canvas.isFocusable) {
                if (!window.isFocused) {
                    runCatching { window.requestFocus() }
                }
                if (!canvas.isFocusOwner) {
                    runCatching { canvas.requestFocusInWindow() }
                }
                SwingUtilities.invokeLater {
                    if (window.isShowing && window.isActive && canvas.isDisplayable && !canvas.isFocusOwner) {
                        val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
                        if (isStrandedFocusOwner(owner, window, canvas)) {
                            runCatching { canvas.requestFocusInWindow() }
                        }
                    }
                    WindowsImeBridge.syncWindowOnEdt(window, allowImeRecovery = true)
                }
            } else {
                runCatching { window.requestFocus() }
            }
        }
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run()
        } else {
            SwingUtilities.invokeLater(runnable)
        }
    }

    fun ensureCanvasFocusedAndImeReady(
        window: Window? = null,
        fallbackFieldRectInRoot: Rect? = null,
    ) {
        val runnable = Runnable {
            val targetWindow = resolveTargetWindow(window) ?: return@Runnable
            if (!targetWindow.isDisplayable || !targetWindow.isShowing || !targetWindow.isActive) return@Runnable
            val layer = WindowsImeBridge.findPrimarySkiaLayer(targetWindow) ?: return@Runnable
            val canvas = layer.canvas
            val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
            if (canvas.isDisplayable && canvas.isFocusable && isStrandedFocusOwner(owner, targetWindow, canvas)) {
                runCatching { canvas.requestFocusInWindow() }
            }
            WindowsImeBridge.syncWindowOnEdt(
                window = targetWindow,
                fallbackFieldRectInRoot = fallbackFieldRectInRoot,
                allowImeRecovery = true,
            )
        }
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run()
        } else {
            SwingUtilities.invokeLater(runnable)
        }
    }

    fun syncFocusedFieldCaret(
        window: Window? = null,
        fallbackFieldRectInRoot: Rect? = null,
    ) {
        if (!WindowsNativeTray.isWindowsOs()) return
        val targetWindow = resolveTargetWindow(window) ?: return
        WindowsImeBridge.syncWindowOnEdt(
            window = targetWindow,
            fallbackFieldRectInRoot = fallbackFieldRectInRoot,
            allowImeRecovery = false,
        )
    }

    fun endActiveComposition(window: Window? = null) {
        val runnable = Runnable {
            val targetWindow = resolveTargetWindow(window) ?: return@Runnable
            val layer = WindowsImeBridge.findPrimarySkiaLayer(targetWindow) ?: return@Runnable
            runCatching { layer.inputContext?.endComposition() }
        }
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run()
        } else {
            SwingUtilities.invokeLater(runnable)
        }
    }
}
