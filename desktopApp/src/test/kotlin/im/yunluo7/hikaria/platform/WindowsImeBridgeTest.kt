// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowsImeBridgeTest {

    @Test
    fun win32ImmStructuresMatchExpectedAbiSizes() {
        assertEquals(28, Win32CompositionForm().size())
        assertEquals(32, Win32CandidateForm().size())
        assertEquals(36, Win32ImeCharPosition().size())
    }

    @Test
    fun queryCharPositionRequestMatchesExactMessageAndParams() {
        assertTrue(isQueryCharPositionRequest(WM_IME_REQUEST, IMR_QUERYCHARPOSITION.toLong(), 0x1234L))
        assertFalse(isQueryCharPositionRequest(WM_IME_REQUEST, IMR_QUERYCHARPOSITION.toLong(), 0L))
        assertFalse(isQueryCharPositionRequest(WM_IME_REQUEST, 0x0001L, 0x1234L))
        assertFalse(isQueryCharPositionRequest(WM_IME_NOTIFY, IMR_QUERYCHARPOSITION.toLong(), 0x1234L))
    }

    @Test
    fun windowsNativeImmAndCaretLibrariesLoadOnWindows() {
        if (!WindowsNativeTray.isWindowsOs()) return
        val imm = LazyWin32Imm32.instance
        val caretUser32 = LazyWin32CaretUser32.instance
        assertNotNull(imm)
        assertNotNull(caretUser32)
        // 验证每个 JNA 绑定方法都能真实解析且不抛 UnsatisfiedLinkError / TypeMapper 异常
        caretUser32!!.GetFocus()
        val desktop = com.sun.jna.platform.win32.User32.INSTANCE.GetDesktopWindow()
        val pt = com.sun.jna.platform.win32.WinDef.POINT(10, 20)
        assertTrue(caretUser32.ClientToScreen(desktop, pt))
        assertTrue(caretUser32.ScreenToClient(desktop, pt))
        assertEquals(10, pt.x)
        assertEquals(20, pt.y)
        val himc = imm!!.ImmGetContext(desktop)
        if (himc != null) {
            imm.ImmReleaseContext(desktop, himc)
        }
    }

    @Test
    fun isValidFocusedRootRectRejectsZeroAndNonFiniteRects() {
        assertFalse(isValidFocusedRootRect(null))
        assertFalse(isValidFocusedRootRect(Rect.Zero))
        assertFalse(isValidFocusedRootRect(Rect(10f, 20f, 10f, 20f)))
        assertFalse(isValidFocusedRootRect(Rect(Float.NaN, 0f, 2f, 20f)))
        assertFalse(isValidFocusedRootRect(Rect(0f, Float.POSITIVE_INFINITY, 2f, 20f)))

        // 零宽度垂直光标矩形（Compose TextField 常见）应判定有效
        assertTrue(isValidFocusedRootRect(Rect(120f, 400f, 120f, 424f)))
        assertTrue(isValidFocusedRootRect(Rect(120f, 400f, 124f, 424f)))
    }

    @Test
    fun buildFallbackCaretRectClampsHeightAndPreservesTopLeft() {
        assertNull(buildFallbackCaretRectFromFieldBounds(Rect.Zero))
        val fallback = buildFallbackCaretRectFromFieldBounds(Rect(100f, 500f, 600f, 680f))
        assertNotNull(fallback)
        assertEquals(100f, fallback!!.left, 0.01f)
        assertEquals(500f, fallback.top, 0.01f)
        assertEquals(102f, fallback.right, 0.01f)
        assertEquals(548f, fallback.bottom, 0.01f)
    }

    @Test
    fun computeWin32ImeCaretRectMapsHiDpiAndInvertsSceneOffset() {
        // 150% DPI：逻辑 1000x700，Win32 物理客户区 1500x1050
        val caret = computeWin32ImeCaretRect(
            rootRect = Rect(600f, 920f, 600f, 956f),
            clientWidth = 1500,
            clientHeight = 1050,
            componentWidth = 1000,
            componentHeight = 700,
            density = 1.5f,
        )
        assertEquals(Win32ImeCaretRect(left = 600, top = 920, right = 601, bottom = 956), caret)

        // 含 canvasOffset 与 sceneOrigin 时，与 computeSceneOffsetPx 互逆
        val scenePos = computeSceneOffsetPx(
            clientX = 480f,
            clientY = 720f,
            clientWidth = 1200,
            clientHeight = 900,
            componentWidth = 800,
            componentHeight = 600,
            density = 1.5f,
            canvasOffsetInContainerX = 10,
            canvasOffsetInContainerY = 20,
            sceneOriginX = 30f,
            sceneOriginY = 45f,
        )
        val roundTrip = computeWin32ImeCaretRect(
            rootRect = Rect(scenePos.x, scenePos.y, scenePos.x + 2f, scenePos.y + 30f),
            clientWidth = 1200,
            clientHeight = 900,
            componentWidth = 800,
            componentHeight = 600,
            density = 1.5f,
            canvasOffsetInContainerX = 10,
            canvasOffsetInContainerY = 20,
            sceneOriginX = 30f,
            sceneOriginY = 45f,
        )
        assertEquals(Win32ImeCaretRect(left = 480, top = 720, right = 482, bottom = 750), roundTrip)
    }

    @Test
    fun computeWin32ImeCaretRectHandlesTransientDpiMismatchAndClampsToClient() {
        // 混合 DPI 过渡态：clientWidth = 1200 但 componentWidth * density = 1500
        val scaled = computeWin32ImeCaretRect(
            rootRect = Rect(750f, 500f, 750f, 550f),
            clientWidth = 1200,
            clientHeight = 800,
            componentWidth = 1000,
            componentHeight = 667,
            density = 1.5f,
        )
        assertNotNull(scaled)
        assertEquals(600, scaled!!.left)
        assertTrue(scaled.bottom > scaled.top)

        // 超出客户区边界的坐标应安全钳制在客户区内
        val clamped = computeWin32ImeCaretRect(
            rootRect = Rect(-50f, 1200f, -48f, 1240f),
            clientWidth = 800,
            clientHeight = 600,
            componentWidth = 800,
            componentHeight = 600,
            density = 1f,
        )
        assertEquals(Win32ImeCaretRect(left = 0, top = 599, right = 1, bottom = 600), clamped)
    }

    @Test
    fun win32ImeMessageSyncTriggersAvoidRecursion() {
        assertTrue(shouldSyncImeBeforeOriginalProc(WM_IME_STARTCOMPOSITION, 0L))
        assertTrue(shouldSyncImeBeforeOriginalProc(WM_IME_COMPOSITION, 0L))
        assertTrue(shouldSyncImeBeforeOriginalProc(WM_IME_NOTIFY, IMN_OPENCANDIDATE.toLong()))
        assertTrue(shouldSyncImeBeforeOriginalProc(WM_IME_NOTIFY, IMN_CHANGECANDIDATE.toLong()))
        assertTrue(shouldSyncImeBeforeOriginalProc(WM_IME_NOTIFY, IMN_SETOPENSTATUS.toLong()))
        // IMN_SETCANDIDATEPOS (0x0009) 不应触发再次设置，避免递归
        assertFalse(shouldSyncImeBeforeOriginalProc(WM_IME_NOTIFY, 0x0009L))
        assertFalse(shouldSyncImeBeforeOriginalProc(WM_SETFOCUS, 0L))

        assertTrue(shouldSyncImeAfterOriginalProc(WM_SETFOCUS, 0L))
        assertTrue(shouldSyncImeAfterOriginalProc(WM_IME_SETCONTEXT, 1L))
        assertFalse(shouldSyncImeAfterOriginalProc(WM_IME_SETCONTEXT, 0L))
        assertFalse(shouldSyncImeAfterOriginalProc(WM_IME_STARTCOMPOSITION, 0L))
    }
}
