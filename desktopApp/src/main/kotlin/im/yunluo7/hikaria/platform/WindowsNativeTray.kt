// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import com.sun.jna.platform.win32.BaseTSD
import com.sun.jna.platform.win32.GDI32
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HBITMAP
import com.sun.jna.platform.win32.WinDef.HICON
import com.sun.jna.platform.win32.WinDef.HINSTANCE
import com.sun.jna.platform.win32.WinDef.HMENU
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LPARAM
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.POINT
import com.sun.jna.platform.win32.WinDef.WPARAM
import com.sun.jna.platform.win32.WinGDI
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.image.BufferedImage
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

// ---------------------------------------------------------------------------------------------
// Win32 常量
// ---------------------------------------------------------------------------------------------

private const val WM_NULL = 0x0000
private const val WM_DESTROY = 0x0002
private const val WM_SETTINGCHANGE = 0x001A
private const val WM_CONTEXTMENU = 0x007B
private const val WM_TIMER = 0x0113
private const val WM_LBUTTONUP = 0x0202
private const val WM_RBUTTONUP = 0x0205
private const val NIN_BALLOONUSERCLICK = 0x0405
private const val WM_APP_TRAY_CALLBACK = 0x8001
private const val WM_APP_UPDATE = 0x8002
private const val WM_APP_NOTIFY = 0x8003
private const val WM_APP_CLOSE = 0x8004

private const val TIMER_RETRY_ADD_ICON_ID = 1L
private const val INITIAL_ADD_ATTEMPTS = 4
private const val INITIAL_ADD_RETRY_DELAY_MS = 200L
private const val DEFERRED_RETRY_INTERVAL_MS = 2_000
private const val MAX_DEFERRED_RETRY_ATTEMPTS = 30

private const val NIM_ADD = 0x00000000
private const val NIM_MODIFY = 0x00000001
private const val NIM_DELETE = 0x00000002
private const val NIF_MESSAGE = 0x00000001
private const val NIF_ICON = 0x00000002
private const val NIF_TIP = 0x00000004
private const val NIF_INFO = 0x00000010
internal const val NIIF_INFO = 0x00000001
internal const val NIIF_USER = 0x00000004
internal const val NIIF_LARGE_ICON = 0x00000020

internal const val MIIM_STATE = 0x00000001
internal const val MIIM_ID = 0x00000002
internal const val MIIM_SUBMENU = 0x00000004
internal const val MIIM_STRING = 0x00000040
internal const val MIIM_FTYPE = 0x00000100

internal const val MFT_STRING = 0x00000000
internal const val MFT_RADIOCHECK = 0x00000200
internal const val MFT_SEPARATOR = 0x00000800

internal const val MFS_ENABLED = 0x00000000
internal const val MFS_DISABLED = 0x00000003
internal const val MFS_CHECKED = 0x00000008
internal const val MFS_UNCHECKED = 0x00000000
internal const val MFS_DEFAULT = 0x00001000

internal const val TPM_LEFTALIGN = 0x0000
internal const val TPM_RIGHTALIGN = 0x0008
internal const val TPM_TOPALIGN = 0x0000
internal const val TPM_BOTTOMALIGN = 0x0020
internal const val TPM_RIGHTBUTTON = 0x0002
internal const val TPM_NONOTIFY = 0x0080
internal const val TPM_RETURNCMD = 0x0100

private const val SM_CXICON = 11
private const val SM_MENUDROPALIGNMENT = 40
private const val SM_CXSMICON = 49
private const val MONITOR_DEFAULTTONEAREST = 0x00000002
private const val WS_EX_TOOLWINDOW = 0x00000080
private const val BI_RGB = 0
private const val DIB_RGB_COLORS = 0

private const val TRAY_ICON_ID = 1
private const val TOOLTIP_MAX_CHARS = 127

// ---------------------------------------------------------------------------------------------
// 纯逻辑（可在任意平台单元测试）
// ---------------------------------------------------------------------------------------------

/** 通知气泡点击动作：若关联了有效会话则打开对应聊天，否则打开主窗口。 */
internal fun resolveNotificationClickAction(roomId: Long): TrayAction =
    if (roomId != 0L) TrayAction.OpenRoom(roomId) else TrayAction.ShowWindow

internal fun resolveBalloonInfoFlags(hasCustomIcon: Boolean): Int =
    if (hasCustomIcon) NIIF_USER or NIIF_LARGE_ICON else NIIF_INFO

/** Win32 菜单中 `&` 为助记符前缀，字面量 `&` 必须写成 `&&`。 */
internal fun escapeWin32MenuLabel(label: String): String = label.replace("&", "&&")

/** 将文本复制到定长 UTF-16 缓冲区，保证以 NUL 结尾，剩余位置清零。 */
internal fun copyToFixedWCharBuffer(text: String, dest: CharArray) {
    if (dest.isEmpty()) return
    val count = minOf(text.length, dest.size - 1)
    for (i in 0 until count) dest[i] = text[i]
    for (i in count until dest.size) dest[i] = '\u0000'
}

/** NOTIFYICONDATAW.szTip 最长 127 个 UTF-16 字符。 */
internal fun formatWin32Tooltip(snapshot: TraySnapshot): String {
    val tooltip = DesktopTrayMenuBuilder.buildTooltip(snapshot)
    val full = "${tooltip.title}\n${tooltip.description}"
    return if (full.length <= TOOLTIP_MAX_CHARS) full else full.take(TOOLTIP_MAX_CHARS - 1) + "…"
}

internal fun resolvePopupAlignmentFlags(
    cursorY: Int,
    monitorTop: Int,
    monitorBottom: Int,
    rightDropAlignment: Boolean,
): Int {
    val vertical = if (cursorY >= (monitorTop + monitorBottom) / 2) TPM_BOTTOMALIGN else TPM_TOPALIGN
    val horizontal = if (rightDropAlignment) TPM_RIGHTALIGN else TPM_LEFTALIGN
    return vertical or horizontal or TPM_RIGHTBUTTON or TPM_NONOTIFY or TPM_RETURNCMD
}

internal data class Win32MenuItemSpec(
    val id: Int,
    val fMask: Int,
    val fType: Int,
    val fState: Int,
    val label: String?,
    val children: List<Win32MenuItemSpec> = emptyList(),
)

internal data class Win32MenuBuildResult(
    val items: List<Win32MenuItemSpec>,
    val actions: Map<Int, TrayAction>,
)

internal fun buildWin32MenuSpecs(nodes: List<TrayMenuNode>): Win32MenuBuildResult {
    val actions = linkedMapOf<Int, TrayAction>()
    val textMask = MIIM_ID or MIIM_FTYPE or MIIM_STATE or MIIM_STRING

    fun convert(list: List<TrayMenuNode>): List<Win32MenuItemSpec> = list.map { node ->
        when (node) {
            is TrayMenuNode.Item -> {
                val action = node.action
                val enabled = node.enabled && action != null
                if (enabled) actions[node.id] = action
                val state = (if (enabled) MFS_ENABLED else MFS_DISABLED) or
                    (if (node.action == TrayAction.ShowWindow) MFS_DEFAULT else 0)
                Win32MenuItemSpec(node.id, textMask, MFT_STRING, state, escapeWin32MenuLabel(node.label))
            }

            is TrayMenuNode.Checkbox -> {
                if (node.enabled) actions[node.id] = node.action
                val state = (if (node.checked) MFS_CHECKED else MFS_UNCHECKED) or
                    (if (node.enabled) MFS_ENABLED else MFS_DISABLED)
                Win32MenuItemSpec(node.id, textMask, MFT_STRING, state, escapeWin32MenuLabel(node.label))
            }

            is TrayMenuNode.Radio -> {
                if (node.enabled) actions[node.id] = node.action
                val state = (if (node.checked) MFS_CHECKED else MFS_UNCHECKED) or
                    (if (node.enabled) MFS_ENABLED else MFS_DISABLED)
                Win32MenuItemSpec(
                    node.id,
                    textMask,
                    MFT_STRING or MFT_RADIOCHECK,
                    state,
                    escapeWin32MenuLabel(node.label),
                )
            }

            is TrayMenuNode.Submenu -> {
                val children = convert(node.children)
                val state = if (node.enabled && children.isNotEmpty()) MFS_ENABLED else MFS_DISABLED
                Win32MenuItemSpec(
                    id = node.id,
                    fMask = MIIM_SUBMENU or MIIM_FTYPE or MIIM_STATE or MIIM_STRING,
                    fType = MFT_STRING,
                    fState = state,
                    label = escapeWin32MenuLabel(node.label),
                    children = children,
                )
            }

            is TrayMenuNode.Separator -> Win32MenuItemSpec(node.id, MIIM_FTYPE, MFT_SEPARATOR, 0, null)
        }
    }

    return Win32MenuBuildResult(convert(nodes), actions)
}

// ---------------------------------------------------------------------------------------------
// JNA 结构体（精确匹配 MSVC ABI：NOTIFYICONDATAW 64 位 976 字节，MENUITEMINFOW 64 位 80 字节）
// ---------------------------------------------------------------------------------------------

@Structure.FieldOrder(
    "cbSize",
    "hWnd",
    "uID",
    "uFlags",
    "uCallbackMessage",
    "hIcon",
    "szTip",
    "dwState",
    "dwStateMask",
    "szInfo",
    "uTimeoutOrVersion",
    "szInfoTitle",
    "dwInfoFlags",
    "guidItem",
    "hBalloonIcon",
)
internal open class NOTIFYICONDATAW : Structure() {
    @JvmField var cbSize: Int = 0
    @JvmField var hWnd: HWND? = null
    @JvmField var uID: Int = 0
    @JvmField var uFlags: Int = 0
    @JvmField var uCallbackMessage: Int = 0
    @JvmField var hIcon: HICON? = null
    @JvmField var szTip: CharArray = CharArray(128)
    @JvmField var dwState: Int = 0
    @JvmField var dwStateMask: Int = 0
    @JvmField var szInfo: CharArray = CharArray(256)
    @JvmField var uTimeoutOrVersion: Int = 0
    @JvmField var szInfoTitle: CharArray = CharArray(64)
    @JvmField var dwInfoFlags: Int = 0
    @JvmField var guidItem: ByteArray = ByteArray(16)
    @JvmField var hBalloonIcon: HICON? = null

    init {
        cbSize = size()
    }
}

@Structure.FieldOrder(
    "cbSize",
    "fMask",
    "fType",
    "fState",
    "wID",
    "hSubMenu",
    "hbmpChecked",
    "hbmpUnchecked",
    "dwItemData",
    "dwTypeData",
    "cch",
    "hbmpItem",
)
internal open class MENUITEMINFOW : Structure() {
    @JvmField var cbSize: Int = 0
    @JvmField var fMask: Int = 0
    @JvmField var fType: Int = 0
    @JvmField var fState: Int = 0
    @JvmField var wID: Int = 0
    @JvmField var hSubMenu: HMENU? = null
    @JvmField var hbmpChecked: HBITMAP? = null
    @JvmField var hbmpUnchecked: HBITMAP? = null
    @JvmField var dwItemData: BaseTSD.ULONG_PTR? = null
    @JvmField var dwTypeData: WString? = null
    @JvmField var cch: Int = 0
    @JvmField var hbmpItem: HBITMAP? = null

    init {
        cbSize = size()
    }
}

// ---------------------------------------------------------------------------------------------
// 原生 API 绑定（全部延迟加载，避免在 Linux / macOS 上触发 UnsatisfiedLinkError）
// ---------------------------------------------------------------------------------------------

private interface Shell32TrayApi : StdCallLibrary {
    fun Shell_NotifyIconW(dwMessage: Int, lpData: NOTIFYICONDATAW): Boolean
}

private interface User32TrayApi : StdCallLibrary {
    fun CreatePopupMenu(): HMENU?
    fun InsertMenuItemW(hMenu: HMENU, item: Int, fByPosition: Boolean, lpmi: MENUITEMINFOW): Boolean
    fun DestroyMenu(hMenu: HMENU): Boolean
    fun TrackPopupMenuEx(hMenu: HMENU, uFlags: Int, x: Int, y: Int, hWnd: HWND, lptpm: Pointer?): Int
    fun CreateIconIndirect(piconinfo: WinGDI.ICONINFO): HICON?
    fun SetTimer(hWnd: HWND, nIDEvent: BaseTSD.ULONG_PTR, uElapse: Int, lpTimerFunc: Pointer?): BaseTSD.ULONG_PTR?
    fun KillTimer(hWnd: HWND, uIDEvent: BaseTSD.ULONG_PTR): Boolean
}

private interface Gdi32TrayApi : StdCallLibrary {
    fun CreateBitmap(nWidth: Int, nHeight: Int, nPlanes: Int, nBitCount: Int, lpBits: Pointer?): HBITMAP?
}

private object Win32TrayApis {
    val shell32: Shell32TrayApi by lazy {
        Native.load("shell32", Shell32TrayApi::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }
    val user32: User32TrayApi by lazy {
        Native.load("user32", User32TrayApi::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }
    val gdi32: Gdi32TrayApi by lazy {
        Native.load("gdi32", Gdi32TrayApi::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }
}

/** 让系统菜单跟随系统深浅色主题（uxtheme 未公开序号 135 / 136，失败时静默忽略）。 */
private object UxThemeMenuSupport {
    private const val ORDINAL_SET_PREFERRED_APP_MODE = 135
    private const val ORDINAL_FLUSH_MENU_THEMES = 136
    private const val APP_MODE_ALLOW_DARK = 1

    private val setPreferredAppMode: Function? by lazy { resolve(ORDINAL_SET_PREFERRED_APP_MODE) }
    private val flushMenuThemesFn: Function? by lazy { resolve(ORDINAL_FLUSH_MENU_THEMES) }

    private fun resolve(ordinal: Int): Function? = runCatching {
        val module = Kernel32.INSTANCE.LoadLibraryEx("uxtheme.dll", null, 0) ?: return@runCatching null
        val pointer = Kernel32.INSTANCE.GetProcAddress(module, ordinal) ?: return@runCatching null
        Function.getFunction(pointer, Function.ALT_CONVENTION)
    }.getOrNull()

    fun enableAllowDarkMode() {
        runCatching { setPreferredAppMode?.invoke(Int::class.javaPrimitiveType, arrayOf<Any>(APP_MODE_ALLOW_DARK)) }
        flushMenuThemes()
    }

    fun flushMenuThemes() {
        runCatching { flushMenuThemesFn?.invoke(Void.TYPE, emptyArray<Any>()) }
    }
}

// ---------------------------------------------------------------------------------------------
// Windows 原生托盘：Shell_NotifyIconW + 原生弹出菜单（UTF-16，中文不会出现豆腐块）
// ---------------------------------------------------------------------------------------------

class WindowsNativeTray {

    private data class PendingNotification(
        val title: String,
        val body: String,
        val iconPath: String?,
    )

    private val ready = CountDownLatch(1)
    private val started = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val menuOpen = AtomicBoolean(false)
    private val updatePending = AtomicBoolean(false)
    private val pendingNotification = AtomicReference<PendingNotification?>(null)
    private val lastNotificationRoomId = AtomicLong(0L)

    @Volatile
    private var hwnd: HWND? = null

    @Volatile
    private var snapshot: TraySnapshot? = null

    @Volatile
    private var onAction: (TrayAction) -> Unit = {}

    private var thread: Thread? = null

    // 以下状态仅在托盘消息线程上访问
    private var wndProc: WinUser.WindowProc? = null
    private var currentIcon: HICON? = null
    private var currentBalloonIcon: HICON? = null
    private var currentHasUnread = false
    private var currentTooltip = ""
    private var taskbarCreatedMessage = 0
    private var iconSize = 32
    private var iconAdded = false
    private var retryTimerActive = false
    private var deferredRetryCount = 0

    fun start(initialSnapshot: TraySnapshot, onAction: (TrayAction) -> Unit): Boolean {
        if (!isWindowsOs()) return false
        if (thread != null) return started.get()
        closed.set(false)
        this.snapshot = initialSnapshot
        this.onAction = onAction
        val t = Thread({ runMessageLoop(initialSnapshot) }, "hikaria-win-tray").apply {
            isDaemon = true
            start()
        }
        thread = t
        val ok = ready.await(3, TimeUnit.SECONDS) && started.get()
        if (!ok) close()
        return ok
    }

    fun update(snapshot: TraySnapshot) {
        this.snapshot = snapshot
        val window = hwnd ?: return
        if (updatePending.compareAndSet(false, true)) {
            runCatching { User32.INSTANCE.PostMessage(window, WM_APP_UPDATE, WPARAM(0L), LPARAM(0L)) }
        }
    }

    fun showNotification(title: String, body: String, roomId: Long = 0L, iconPath: String? = null) {
        val window = hwnd ?: return
        lastNotificationRoomId.set(roomId)
        pendingNotification.set(PendingNotification(title, body, iconPath))
        runCatching { User32.INSTANCE.PostMessage(window, WM_APP_NOTIFY, WPARAM(0L), LPARAM(0L)) }
    }

    fun close() {
        closed.set(true)
        val window = hwnd
        val t = thread
        hwnd = null
        thread = null
        started.set(false)
        if (window != null) {
            runCatching { User32.INSTANCE.PostMessage(window, WM_APP_CLOSE, WPARAM(0L), LPARAM(0L)) }
        }
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(1500L) }
        }
    }

    private fun runMessageLoop(initial: TraySnapshot) {
        val user32 = User32.INSTANCE
        val className = "HikariaTrayWindow_${ProcessHandle.current().pid()}"
        var instance: HINSTANCE? = null
        var classRegistered = false
        var createdWindow: HWND? = null
        var loopReady = false
        try {
            val module = Kernel32.INSTANCE.GetModuleHandle(null)
            instance = HINSTANCE().apply { pointer = module?.pointer }

            val proc = object : WinUser.WindowProc {
                override fun callback(hWnd: HWND?, uMsg: Int, wParam: WPARAM?, lParam: LPARAM?): LRESULT =
                    handleMessage(hWnd, uMsg, wParam, lParam)
            }
            wndProc = proc

            val windowClass = WinUser.WNDCLASSEX().apply {
                cbSize = size()
                lpfnWndProc = proc
                hInstance = instance
                lpszClassName = className
            }
            classRegistered = user32.RegisterClassEx(windowClass).toInt() != 0
            if (!classRegistered) return

            val window = user32.CreateWindowEx(
                WS_EX_TOOLWINDOW,
                className,
                "HikariaTray",
                WinUser.WS_POPUP,
                0, 0, 0, 0,
                null,
                null,
                instance,
                null,
            )
            if (window == null || window.pointer == null) return
            createdWindow = window

            UxThemeMenuSupport.enableAllowDarkMode()
            taskbarCreatedMessage = user32.RegisterWindowMessage("TaskbarCreated")
            iconSize = user32.GetSystemMetrics(SM_CXSMICON).takeIf { it > 0 }?.coerceIn(16, 64) ?: 32
            currentHasUnread = initial.totalUnread > 0
            currentTooltip = formatWin32Tooltip(initial)
            currentIcon = createIcon(currentHasUnread)

            var added = false
            for (attempt in 0 until INITIAL_ADD_ATTEMPTS) {
                if (closed.get()) break
                if (addTrayIcon(window)) {
                    added = true
                    break
                }
                if (attempt + 1 < INITIAL_ADD_ATTEMPTS) {
                    runCatching { Thread.sleep(INITIAL_ADD_RETRY_DELAY_MS) }
                }
            }
            if (!closed.get()) {
                if (!added) {
                    // 开机自启阶段任务栏通知区域可能尚未初始化完成，保持消息循环并定时重试 + 监听 TaskbarCreated
                    startDeferredAddRetryTimer(window)
                }
                loopReady = true
                hwnd = window
                started.set(true)
            }
        } catch (t: Throwable) {
            System.err.println("[HikariaTray] Failed to start Windows tray: ${t::class.java.simpleName}: ${t.message}")
        } finally {
            ready.countDown()
        }

        try {
            if (loopReady && createdWindow != null) {
                val message = WinUser.MSG()
                while (user32.GetMessage(message, null, 0, 0) > 0) {
                    user32.TranslateMessage(message)
                    user32.DispatchMessage(message)
                }
            }
        } finally {
            hwnd = null
            started.set(false)
            if (createdWindow != null) {
                stopDeferredAddRetryTimer(createdWindow)
                runCatching { removeTrayIcon(createdWindow) }
                runCatching {
                    if (user32.IsWindow(createdWindow)) {
                        user32.DestroyWindow(createdWindow)
                    }
                }
            }
            destroyCurrentIcon()
            destroyCurrentBalloonIcon()
            if (classRegistered) {
                runCatching { user32.UnregisterClass(className, instance) }
            }
            wndProc = null
        }
    }

    private fun startDeferredAddRetryTimer(window: HWND) {
        if (retryTimerActive) return
        deferredRetryCount = 0
        val timerId = runCatching {
            Win32TrayApis.user32.SetTimer(
                window,
                BaseTSD.ULONG_PTR(TIMER_RETRY_ADD_ICON_ID),
                DEFERRED_RETRY_INTERVAL_MS,
                null,
            )
        }.getOrNull()
        retryTimerActive = timerId != null && timerId.toLong() != 0L
    }

    private fun stopDeferredAddRetryTimer(window: HWND?) {
        if (!retryTimerActive || window == null) return
        retryTimerActive = false
        runCatching {
            Win32TrayApis.user32.KillTimer(window, BaseTSD.ULONG_PTR(TIMER_RETRY_ADD_ICON_ID))
        }
    }

    private fun handleMessage(hWnd: HWND?, msg: Int, wParam: WPARAM?, lParam: LPARAM?): LRESULT {
        val window = hWnd ?: return LRESULT(0)
        val user32 = User32.INSTANCE
        return when {
            msg == WM_APP_TRAY_CALLBACK -> {
                val event = (lParam?.toLong() ?: 0L).toInt() and 0xFFFF
                when (event) {
                    WM_LBUTTONUP -> dispatch(TrayAction.ShowWindow)
                    NIN_BALLOONUSERCLICK -> dispatch(resolveNotificationClickAction(lastNotificationRoomId.get()))
                    WM_RBUTTONUP, WM_CONTEXTMENU -> runCatching { showPopupMenu(window) }
                }
                LRESULT(0)
            }

            msg == WM_APP_UPDATE -> {
                updatePending.set(false)
                runCatching { applySnapshot(window) }
                LRESULT(0)
            }

            msg == WM_APP_NOTIFY -> {
                runCatching { applyNotification(window) }
                LRESULT(0)
            }

            msg == WM_TIMER && (wParam?.toLong() ?: 0L) == TIMER_RETRY_ADD_ICON_ID -> {
                if (iconAdded) {
                    stopDeferredAddRetryTimer(window)
                } else if (runCatching { addTrayIcon(window) }.getOrDefault(false)) {
                    stopDeferredAddRetryTimer(window)
                    runCatching { applySnapshot(window) }
                } else {
                    deferredRetryCount += 1
                    if (deferredRetryCount >= MAX_DEFERRED_RETRY_ATTEMPTS) {
                        stopDeferredAddRetryTimer(window)
                    }
                }
                LRESULT(0)
            }

            msg == WM_APP_CLOSE -> {
                stopDeferredAddRetryTimer(window)
                runCatching { removeTrayIcon(window) }
                user32.DestroyWindow(window)
                LRESULT(0)
            }

            msg == WM_DESTROY -> {
                user32.PostQuitMessage(0)
                LRESULT(0)
            }

            msg == WM_SETTINGCHANGE -> {
                UxThemeMenuSupport.flushMenuThemes()
                user32.DefWindowProc(window, msg, wParam, lParam)
            }

            taskbarCreatedMessage != 0 && msg == taskbarCreatedMessage -> {
                // explorer.exe 重启或开机阶段任务栏就绪后，重新添加托盘图标
                iconAdded = false
                if (runCatching { addTrayIcon(window) }.getOrDefault(false)) {
                    stopDeferredAddRetryTimer(window)
                    runCatching { applySnapshot(window) }
                } else {
                    startDeferredAddRetryTimer(window)
                }
                LRESULT(0)
            }

            else -> user32.DefWindowProc(window, msg, wParam, lParam)
        }
    }

    private fun dispatch(action: TrayAction) {
        val handler = onAction
        SwingUtilities.invokeLater { handler(action) }
    }

    private fun newIconData(window: HWND?): NOTIFYICONDATAW = NOTIFYICONDATAW().apply {
        hWnd = window
        uID = TRAY_ICON_ID
    }

    private fun addTrayIcon(window: HWND): Boolean {
        val data = newIconData(window).apply {
            uFlags = NIF_MESSAGE or NIF_ICON or NIF_TIP
            uCallbackMessage = WM_APP_TRAY_CALLBACK
            hIcon = currentIcon
            copyToFixedWCharBuffer(currentTooltip, szTip)
        }
        val ok = Win32TrayApis.shell32.Shell_NotifyIconW(NIM_ADD, data)
        iconAdded = ok
        return ok
    }

    private fun removeTrayIcon(window: HWND?) {
        if (window == null || !iconAdded) return
        val data = newIconData(window)
        Win32TrayApis.shell32.Shell_NotifyIconW(NIM_DELETE, data)
        iconAdded = false
    }

    private fun applySnapshot(window: HWND) {
        val snap = snapshot ?: return
        var changed = false
        val hasUnread = snap.totalUnread > 0
        if (hasUnread != currentHasUnread) {
            val newIcon = createIcon(hasUnread)
            if (newIcon != null) {
                val old = currentIcon
                currentIcon = newIcon
                currentHasUnread = hasUnread
                if (old != null) runCatching { User32.INSTANCE.DestroyIcon(old) }
                changed = true
            }
        }
        val tooltip = formatWin32Tooltip(snap)
        if (tooltip != currentTooltip) {
            currentTooltip = tooltip
            changed = true
        }
        if (!changed || !iconAdded) return
        val data = newIconData(window).apply {
            uFlags = NIF_ICON or NIF_TIP
            hIcon = currentIcon
            copyToFixedWCharBuffer(currentTooltip, szTip)
        }
        Win32TrayApis.shell32.Shell_NotifyIconW(NIM_MODIFY, data)
    }

    private fun applyNotification(window: HWND) {
        val notif = pendingNotification.getAndSet(null) ?: return
        if (!iconAdded) return
        val balloonSize = maxOf(User32.INSTANCE.GetSystemMetrics(SM_CXICON), 64).coerceAtMost(128)
        val avatarImage = TrayIconRenderer.renderNotificationAvatarIcon(notif.iconPath, size = balloonSize)
        val newBalloonIcon = createHIconFromImage(avatarImage)
        val oldBalloonIcon = currentBalloonIcon
        currentBalloonIcon = newBalloonIcon
        if (oldBalloonIcon != null) {
            runCatching { User32.INSTANCE.DestroyIcon(oldBalloonIcon) }
        }
        val data = newIconData(window).apply {
            uFlags = NIF_INFO
            dwInfoFlags = resolveBalloonInfoFlags(newBalloonIcon != null)
            hBalloonIcon = newBalloonIcon
            copyToFixedWCharBuffer(notif.title, szInfoTitle)
            copyToFixedWCharBuffer(notif.body, szInfo)
        }
        Win32TrayApis.shell32.Shell_NotifyIconW(NIM_MODIFY, data)
    }

    private fun destroyCurrentIcon() {
        val icon = currentIcon ?: return
        currentIcon = null
        runCatching { User32.INSTANCE.DestroyIcon(icon) }
    }

    private fun destroyCurrentBalloonIcon() {
        val icon = currentBalloonIcon ?: return
        currentBalloonIcon = null
        runCatching { User32.INSTANCE.DestroyIcon(icon) }
    }

    private fun createIcon(hasUnread: Boolean): HICON? =
        createHIconFromImage(TrayIconRenderer.renderIcon(size = iconSize, hasUnread = hasUnread))

    /** 由 32 位 ARGB 位图创建带 alpha 通道的 HICON，GDI 临时位图在创建后立即释放。 */
    private fun createHIconFromImage(image: BufferedImage): HICON? {
        val width = image.width
        val height = image.height
        var colorBitmap: HBITMAP? = null
        var maskBitmap: HBITMAP? = null
        return try {
            val info = WinGDI.BITMAPINFO().apply {
                bmiHeader.biSize = 40
                bmiHeader.biWidth = width
                bmiHeader.biHeight = -height // 负值表示自上而下
                bmiHeader.biPlanes = 1
                bmiHeader.biBitCount = 32
                bmiHeader.biCompression = BI_RGB
            }
            val bits = PointerByReference()
            colorBitmap = GDI32.INSTANCE.CreateDIBSection(null, info, DIB_RGB_COLORS, bits, null, 0)
            val bitsPointer = bits.value
            if (colorBitmap == null || bitsPointer == null) return null
            val pixels = IntArray(width * height)
            image.getRGB(0, 0, width, height, pixels, 0, width)
            bitsPointer.write(0, pixels, 0, pixels.size)

            maskBitmap = Win32TrayApis.gdi32.CreateBitmap(width, height, 1, 1, null)
            val iconInfo = WinGDI.ICONINFO().apply {
                fIcon = true
                xHotspot = 0
                yHotspot = 0
                hbmMask = maskBitmap
                hbmColor = colorBitmap
            }
            Win32TrayApis.user32.CreateIconIndirect(iconInfo)
        } finally {
            colorBitmap?.let { runCatching { GDI32.INSTANCE.DeleteObject(it) } }
            maskBitmap?.let { runCatching { GDI32.INSTANCE.DeleteObject(it) } }
        }
    }

    private fun showPopupMenu(owner: HWND) {
        if (!menuOpen.compareAndSet(false, true)) return
        try {
            val snap = snapshot ?: return
            UxThemeMenuSupport.flushMenuThemes()
            val result = buildWin32MenuSpecs(DesktopTrayMenuBuilder.buildMenu(snap))
            val menu = Win32TrayApis.user32.CreatePopupMenu() ?: return
            try {
                populateMenu(menu, result.items)

                val user32 = User32.INSTANCE
                val cursor = POINT()
                user32.GetCursorPos(cursor)
                val monitor = user32.MonitorFromPoint(POINT.ByValue(cursor.x, cursor.y), MONITOR_DEFAULTTONEAREST)
                val monitorInfo = WinUser.MONITORINFO().apply { cbSize = size() }
                val hasMonitorInfo = monitor != null && user32.GetMonitorInfo(monitor, monitorInfo).booleanValue()
                val top = if (hasMonitorInfo) monitorInfo.rcMonitor.top else 0
                val bottom = if (hasMonitorInfo) monitorInfo.rcMonitor.bottom else cursor.y * 2
                val flags = resolvePopupAlignmentFlags(
                    cursorY = cursor.y,
                    monitorTop = top,
                    monitorBottom = bottom,
                    rightDropAlignment = user32.GetSystemMetrics(SM_MENUDROPALIGNMENT) != 0,
                )

                user32.SetForegroundWindow(owner)
                val command = Win32TrayApis.user32.TrackPopupMenuEx(menu, flags, cursor.x, cursor.y, owner, null)
                user32.PostMessage(owner, WM_NULL, WPARAM(0L), LPARAM(0L))
                if (command != 0) {
                    result.actions[command]?.let(::dispatch)
                }
            } finally {
                runCatching { Win32TrayApis.user32.DestroyMenu(menu) }
            }
        } finally {
            menuOpen.set(false)
        }
    }

    private fun populateMenu(menu: HMENU, specs: List<Win32MenuItemSpec>) {
        specs.forEachIndexed { index, spec ->
            val info = MENUITEMINFOW().apply {
                fMask = spec.fMask
                fType = spec.fType
                fState = spec.fState
                wID = spec.id
                if (spec.label != null) {
                    dwTypeData = WString(spec.label)
                    cch = spec.label.length
                }
            }
            if (spec.children.isNotEmpty()) {
                val submenu = Win32TrayApis.user32.CreatePopupMenu()
                if (submenu != null) {
                    populateMenu(submenu, spec.children)
                    info.hSubMenu = submenu
                    info.fMask = info.fMask or MIIM_SUBMENU
                }
            }
            Win32TrayApis.user32.InsertMenuItemW(menu, index, true, info)
        }
    }

    companion object {
        fun isWindowsOs(): Boolean = System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)
    }
}
