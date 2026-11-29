// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform.macos

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import java.awt.Desktop
import java.awt.desktop.AppReopenedListener
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

object MacOsKeyboardPolicy {
    fun shouldSwitchRoomWithTab(
        isMacOs: Boolean,
        isCtrlPressed: Boolean,
        isMetaPressed: Boolean,
    ): Boolean = if (isMacOs) {
        // On macOS, Cmd+Tab (Meta+Tab) belongs to the system app switcher and must never be intercepted
        isCtrlPressed && !isMetaPressed
    } else {
        isCtrlPressed || isMetaPressed
    }

    fun isMacCloseWindowShortcut(
        isMacOs: Boolean,
        isMetaPressed: Boolean,
        isCtrlPressed: Boolean,
        isAltPressed: Boolean,
        key: Key,
    ): Boolean = isMacOs && isMetaPressed && !isCtrlPressed && !isAltPressed && key == Key.W

    fun isMacMinimizeWindowShortcut(
        isMacOs: Boolean,
        isMetaPressed: Boolean,
        isCtrlPressed: Boolean,
        isAltPressed: Boolean,
        key: Key,
    ): Boolean = isMacOs && isMetaPressed && !isCtrlPressed && !isAltPressed && key == Key.M

    fun isMacHideAppShortcut(
        isMacOs: Boolean,
        isMetaPressed: Boolean,
        isCtrlPressed: Boolean,
        isAltPressed: Boolean,
        key: Key,
    ): Boolean = isMacOs && isMetaPressed && !isCtrlPressed && !isAltPressed && key == Key.H

    fun isMacFullscreenShortcut(
        isMacOs: Boolean,
        isMetaPressed: Boolean,
        isCtrlPressed: Boolean,
        isShiftPressed: Boolean,
        key: Key,
    ): Boolean = isMacOs && isMetaPressed && isCtrlPressed && !isShiftPressed && key == Key.F
}

enum class MacOsLoginItemState(val code: Int) {
    UNAVAILABLE(-1),
    NOT_REGISTERED(0),
    ENABLED(1),
    REQUIRES_APPROVAL(2),
    ;

    companion object {
        fun fromNativeCode(code: Int): MacOsLoginItemState =
            entries.firstOrNull { it.code == code } ?: UNAVAILABLE
    }
}

object MacOsLoginItemManager {
    fun isSupported(): Boolean =
        MacOsNativeBridge.isAvailable() && MacOsNativeBridge.hasBundleIdentifier()

    fun currentStatus(): MacOsLoginItemState {
        if (!isSupported()) return MacOsLoginItemState.UNAVAILABLE
        return MacOsLoginItemState.fromNativeCode(MacOsNativeBridge.loginItemStatus())
    }

    fun setEnabled(enabled: Boolean): Result<MacOsLoginItemState> {
        if (!isSupported()) {
            return Result.failure(IllegalStateException("仅在 .app 打包运行态支持 macOS 登录项管理"))
        }
        val code = MacOsNativeBridge.loginItemSet(enabled)
        if (code == -2) {
            return Result.failure(IllegalStateException("更新 macOS 登录项失败"))
        }
        val state = MacOsLoginItemState.fromNativeCode(code)
        if (state == MacOsLoginItemState.UNAVAILABLE) {
            return Result.failure(IllegalStateException("当前 macOS 版本不支持 SMAppService 登录项"))
        }
        return Result.success(state)
    }
}

object MacOsAppLifecycle {
    private val handlersRegistered = AtomicBoolean(false)

    fun configurePreLaunchSystemProperties() {
        if (!MacOsNativeBridge.isMacOs()) return
        System.setProperty("apple.laf.useScreenMenuBar", "true")
        System.setProperty("apple.awt.application.name", "Hikaria 琉光")
        System.setProperty("apple.awt.application.appearance", "system")
    }

    fun registerDesktopHandlers(
        onReopen: () -> Unit,
        onQuit: () -> Unit,
        onPreferences: () -> Unit,
        onAbout: () -> Unit,
    ) {
        if (!MacOsNativeBridge.isMacOs()) return
        if (!handlersRegistered.compareAndSet(false, true)) return
        if (!Desktop.isDesktopSupported()) return
        val desktop = Desktop.getDesktop()

        if (desktop.isSupported(Desktop.Action.APP_EVENT_REOPENED)) {
            runCatching {
                desktop.addAppEventListener(
                    AppReopenedListener {
                        SwingUtilities.invokeLater { onReopen() }
                    },
                )
            }
        }

        if (desktop.isSupported(Desktop.Action.APP_PREFERENCES)) {
            runCatching {
                desktop.setPreferencesHandler {
                    SwingUtilities.invokeLater { onPreferences() }
                }
            }
        }

        if (desktop.isSupported(Desktop.Action.APP_ABOUT)) {
            runCatching {
                desktop.setAboutHandler {
                    SwingUtilities.invokeLater { onAbout() }
                }
            }
        }

        if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
            runCatching {
                desktop.setQuitHandler { _, response ->
                    SwingUtilities.invokeLater {
                        runCatching { onQuit() }
                        response.performQuit()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FrameWindowScope.MacOsApplicationMenuBar(
    hasSelectedRoom: Boolean,
    isRightPanelExpanded: Boolean,
    onGlobalSearch: () -> Unit,
    onToggleSessionSearch: () -> Unit,
    onMarkAllRead: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomReset: () -> Unit,
    onToggleRightPanel: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onPreviousRoom: () -> Unit,
    onNextRoom: () -> Unit,
    onMinimizeWindow: () -> Unit,
    onZoomWindow: () -> Unit,
    onCloseWindow: () -> Unit,
) {
    MenuBar {
        Menu(text = "文件", mnemonic = 'F') {
            Item(
                text = "全局搜索",
                shortcut = KeyShortcut(Key.F, meta = true, shift = true),
                onClick = onGlobalSearch,
            )
            Item(
                text = "会话内搜索",
                enabled = hasSelectedRoom,
                shortcut = KeyShortcut(Key.F, meta = true),
                onClick = onToggleSessionSearch,
            )
            Separator()
            Item(
                text = "全部标为已读",
                onClick = onMarkAllRead,
            )
        }
        Menu(text = "视图", mnemonic = 'V') {
            Item(
                text = "放大界面",
                shortcut = KeyShortcut(Key.Equals, meta = true),
                onClick = onZoomIn,
            )
            Item(
                text = "缩小界面",
                shortcut = KeyShortcut(Key.Minus, meta = true),
                onClick = onZoomOut,
            )
            Item(
                text = "跟随系统缩放",
                shortcut = KeyShortcut(Key.Zero, meta = true),
                onClick = onZoomReset,
            )
            Separator()
            Item(
                text = if (isRightPanelExpanded) "折叠右侧栏" else "展开右侧栏",
                shortcut = KeyShortcut(Key.Backslash, meta = true),
                onClick = onToggleRightPanel,
            )
            Item(
                text = "切换全屏",
                shortcut = KeyShortcut(Key.F, meta = true, ctrl = true),
                onClick = onToggleFullscreen,
            )
        }
        Menu(text = "会话", mnemonic = 'C') {
            Item(
                text = "上一个会话",
                shortcut = KeyShortcut(Key.DirectionUp, alt = true),
                onClick = onPreviousRoom,
            )
            Item(
                text = "下一个会话",
                shortcut = KeyShortcut(Key.DirectionDown, alt = true),
                onClick = onNextRoom,
            )
        }
        Menu(text = "窗口", mnemonic = 'W') {
            Item(
                text = "最小化",
                shortcut = KeyShortcut(Key.M, meta = true),
                onClick = onMinimizeWindow,
            )
            Item(
                text = "缩放",
                onClick = onZoomWindow,
            )
            Separator()
            Item(
                text = "关闭窗口",
                shortcut = KeyShortcut(Key.W, meta = true),
                onClick = onCloseWindow,
            )
        }
    }
}
