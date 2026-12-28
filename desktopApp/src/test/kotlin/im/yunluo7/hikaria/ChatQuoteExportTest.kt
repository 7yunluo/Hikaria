// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.graphics.asComposeImageBitmap
import im.yunluo7.hikaria.ui.dialogs.stitchDesktopQuoteSlicesToPng
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Color
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image as SkiaImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatQuoteExportTest {

    private fun makeSlice(width: Int, height: Int, fillColor: Int): Bitmap =
        Bitmap().apply {
            allocN32Pixels(width, height)
            erase(Color.TRANSPARENT)
            erase(fillColor, IRect.makeXYWH(10, 10, width - 20, height - 20))
        }

    @Test
    fun stitchDesktopQuoteSlicesProducesTransparentLeftAlignedPng() {
        val sliceA = makeSlice(320, 120, Color.makeARGB(255, 0x2E, 0x27, 0x39)).asComposeImageBitmap()
        val sliceB = makeSlice(180, 90, Color.makeARGB(255, 0x35, 0x2D, 0x42)).asComposeImageBitmap()

        val rawBytes = stitchDesktopQuoteSlicesToPng(
            slices = listOf(sliceA, sliceB),
            outerPaddingPx = 8,
            groupGapPx = 12,
        )
        assertNotNull(rawBytes)
        val pngBytes = requireNotNull(rawBytes)
        assertTrue(pngBytes.size > 8)
        assertEquals(0x89.toByte(), pngBytes[0])
        assertEquals(0x50.toByte(), pngBytes[1])
        assertEquals(0x4E.toByte(), pngBytes[2])
        assertEquals(0x47.toByte(), pngBytes[3])

        SkiaImage.makeFromEncoded(pngBytes).use { img ->
            assertTrue("Expected width in 512..1024, got ${img.width}", img.width in 512..1024)
            val outBmp = Bitmap()
            outBmp.allocN32Pixels(img.width, img.height)
            assertTrue(img.readPixels(outBmp, 0, 0))

            // Outer top-left pixel must remain transparent
            assertEquals(0, Color.getA(outBmp.getColor(0, 0)))
            // Outer top-right pixel must also remain transparent
            assertEquals(0, Color.getA(outBmp.getColor(img.width - 1, 0)))

            // Second slice is narrower than the first and must be left-aligned (transparent on the right side of its row)
            val bottomRowY = img.height - (img.height / 4)
            val rightSampleX = img.width - 20
            assertEquals(0, Color.getA(outBmp.getColor(rightSampleX, bottomRowY)))
            // Left inner area of second slice must be opaque
            val leftInnerX = (img.width * 0.15f).toInt()
            assertEquals(255, Color.getA(outBmp.getColor(leftInnerX, bottomRowY)))
        }
    }
}
