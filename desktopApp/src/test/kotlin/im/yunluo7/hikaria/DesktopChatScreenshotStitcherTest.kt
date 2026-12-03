// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.graphics.asComposeImageBitmap
import im.yunluo7.hikaria.ui.dialogs.stitchScreenshotBitmapsToPng
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopChatScreenshotStitcherTest {

    private fun solidSlice(width: Int, height: Int, argb: Int) = Bitmap().apply {
        allocN32Pixels(width, height)
        Canvas(this).clear(argb)
    }.asComposeImageBitmap()

    @Test
    fun stitchScreenshotBitmapsToPng_returnsNullForEmptySlices() {
        assertNull(
            stitchScreenshotBitmapsToPng(
                slices = emptyList(),
                backgroundColorArgb = 0xFFFFFFFF.toInt(),
                topPaddingPx = 10,
                bottomPaddingPx = 10,
            ),
        )
    }

    @Test
    fun stitchScreenshotBitmapsToPng_combinesSlicesWithPaddingAndBackground() {
        val bgArgb = 0xFF102030.toInt()
        val redArgb = 0xFFE03030.toInt()
        val greenArgb = 0xFF20B050.toInt()

        val pngBytes = stitchScreenshotBitmapsToPng(
            slices = listOf(
                solidSlice(width = 100, height = 20, argb = redArgb),
                solidSlice(width = 120, height = 30, argb = greenArgb),
            ),
            backgroundColorArgb = bgArgb,
            topPaddingPx = 8,
            bottomPaddingPx = 12,
        )
        assertNotNull(pngBytes)

        val decoded = Image.makeFromEncoded(pngBytes!!)
        try {
            assertEquals(120, decoded.width)
            assertEquals(70, decoded.height)

            val outBitmap = Bitmap()
            outBitmap.allocN32Pixels(decoded.width, decoded.height)
            decoded.readPixels(outBitmap, 0, 0)
            try {
                // 顶部留白为背景色
                assertEquals(bgArgb, outBitmap.getColor(60, 2))
                // 第一块切片在 top=8..27 区间（宽 100，水平居中于 120 -> left=10）
                assertEquals(bgArgb, outBitmap.getColor(2, 15))
                assertEquals(redArgb, outBitmap.getColor(60, 15))
                // 第二块切片紧接在 top=28..57 区间
                assertEquals(greenArgb, outBitmap.getColor(60, 40))
                // 底部留白为背景色
                assertEquals(bgArgb, outBitmap.getColor(60, 65))
            } finally {
                outBitmap.close()
            }
        } finally {
            decoded.close()
        }
    }
}
