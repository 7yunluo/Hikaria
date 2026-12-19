// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowsWindowIntegrationTest {

    @Test
    fun rgbToWin32ColorRefEncodesBgrOrder() {
        assertEquals(0x000000FF, rgbToWin32ColorRef(red = 0xFF, green = 0x00, blue = 0x00))
        assertEquals(0x0000FF00, rgbToWin32ColorRef(red = 0x00, green = 0xFF, blue = 0x00))
        assertEquals(0x00FF0000, rgbToWin32ColorRef(red = 0x00, green = 0x00, blue = 0xFF))
        assertEquals(0x00241814, rgbToWin32ColorRef(red = 0x14, green = 0x18, blue = 0x24))
    }

    @Test
    fun signedScreenPointPackAndUnpackHandleNegativeMultiMonitorCoords() {
        val cases = listOf(
            0 to 0,
            1920 to 1080,
            -1920 to -120,
            -1 to 500,
            2560 to -1440,
            Short.MIN_VALUE.toInt() to Short.MAX_VALUE.toInt(),
        )
        for ((x, y) in cases) {
            val packed = packWin32ScreenPointLParam(x, y)
            assertEquals(x to y, unpackWin32SignedScreenPoint(packed))
        }
    }

    @Test
    fun classifyWin32ResizeHitTestDetectsAllEdgesCornersAndInterior() {
        val left = 100
        val top = 50
        val right = 900
        val bottom = 650
        val edge = 8
        val corner = 16

        assertEquals(HTTOPLEFT, classifyWin32ResizeHitTest(102, 52, left, top, right, bottom, edge, corner))
        assertEquals(HTTOPLEFT, classifyWin32ResizeHitTest(112, 52, left, top, right, bottom, edge, corner))
        assertEquals(HTTOPLEFT, classifyWin32ResizeHitTest(102, 62, left, top, right, bottom, edge, corner))

        assertEquals(HTTOPRIGHT, classifyWin32ResizeHitTest(898, 52, left, top, right, bottom, edge, corner))
        assertEquals(HTBOTTOMLEFT, classifyWin32ResizeHitTest(102, 648, left, top, right, bottom, edge, corner))
        assertEquals(HTBOTTOMRIGHT, classifyWin32ResizeHitTest(898, 648, left, top, right, bottom, edge, corner))

        assertEquals(HTLEFT, classifyWin32ResizeHitTest(102, 300, left, top, right, bottom, edge, corner))
        assertEquals(HTRIGHT, classifyWin32ResizeHitTest(898, 300, left, top, right, bottom, edge, corner))
        assertEquals(HTTOP, classifyWin32ResizeHitTest(500, 52, left, top, right, bottom, edge, corner))
        assertEquals(HTBOTTOM, classifyWin32ResizeHitTest(500, 648, left, top, right, bottom, edge, corner))

        // 内部客户区与窗口外部返回 null
        assertNull(classifyWin32ResizeHitTest(500, 300, left, top, right, bottom, edge, corner))
        assertNull(classifyWin32ResizeHitTest(99, 300, left, top, right, bottom, edge, corner))
        assertNull(classifyWin32ResizeHitTest(900, 300, left, top, right, bottom, edge, corner))
        assertNull(classifyWin32ResizeHitTest(500, 49, left, top, right, bottom, edge, corner))
        assertNull(classifyWin32ResizeHitTest(500, 650, left, top, right, bottom, edge, corner))

        // 顶部热区收窄时，上方拖动条（top + 6px）留给标题栏拖动而非 HTTOP
        assertEquals(HTTOP, classifyWin32ResizeHitTest(500, 52, left, top, right, bottom, edgePx = 8, cornerPx = 16, topEdgePx = 4))
        assertNull(classifyWin32ResizeHitTest(500, 56, left, top, right, bottom, edgePx = 8, cornerPx = 16, topEdgePx = 4))
    }

    @Test
    fun win32ResizeBordersAndMinTrackSizeScaleSafelyWithoutAwtLock() {
        val borders100 = computeWin32ResizeBordersPx(1.0)
        assertEquals(5, borders100.edgePx)
        assertEquals(4, borders100.topEdgePx)
        assertEquals(12, borders100.cornerPx)

        val borders150 = computeWin32ResizeBordersPx(1.5)
        assertEquals(8, borders150.edgePx)
        assertEquals(6, borders150.topEdgePx)
        assertEquals(18, borders150.cornerPx)

        val bordersInvalid = computeWin32ResizeBordersPx(Double.NaN)
        assertEquals(borders100, bordersInvalid)

        assertEquals(1230 to 840, computeWin32MinTrackSizePx(820, 560, 1.5, 1.5))
        assertEquals(820 to 560, computeWin32MinTrackSizePx(null, 200, 0.0, Double.POSITIVE_INFINITY))
        assertEquals(0xF012, SC_MOVE_CAPTION)
        assertEquals(0x8051, WM_APP_BEGIN_DRAG)
        assertEquals(0x0085, WM_NCPAINT)
        assertEquals(0x0086, WM_NCACTIVATE)
    }

    @Test
    fun resolveFramelessWindowStyleAddsResizeFlagsWithoutWsCaption() {
        val wsCaption = 0x00C00000
        val updated = resolveFramelessWindowStyle(0)
        assertTrue((updated and WS_THICKFRAME) != 0)
        assertTrue((updated and WS_MAXIMIZEBOX) != 0)
        assertTrue((updated and WS_MINIMIZEBOX) != 0)
        assertTrue((updated and WS_SYSMENU) != 0)
        assertEquals(0, updated and wsCaption)
    }

    @Test
    fun clampRectToWorkAreaPreventsOverflowPastTaskbar() {
        val clamped = clampRectToWorkArea(
            rectLeft = -8,
            rectTop = -8,
            rectRight = 2568,
            rectBottom = 1560,
            workLeft = 0,
            workTop = 0,
            workRight = 2560,
            workBottom = 1528,
        )
        assertArrayEquals(intArrayOf(0, 0, 2560, 1528), clamped)
    }

    @Test
    fun resolveWindowBackdropRgbUsesPrimaryColorForSolidAndGradientWallpapers() {
        assertEquals(
            0x1F3B73,
            resolveWindowBackdropRgb(
                isSolidOrGradient = true,
                primaryColorArgb = 0xFF1F3B73.toInt(),
                fallbackRgb = 0xFF141824.toInt(),
            ),
        )
        assertEquals(
            0x141824,
            resolveWindowBackdropRgb(
                isSolidOrGradient = true,
                primaryColorArgb = 0,
                fallbackRgb = 0xFF141824.toInt(),
            ),
        )
        assertEquals(
            0xF2F4F8,
            resolveWindowBackdropRgb(
                isSolidOrGradient = false,
                primaryColorArgb = 0xFF1F3B73.toInt(),
                fallbackRgb = 0xFFF2F4F8.toInt(),
            ),
        )
    }
}
