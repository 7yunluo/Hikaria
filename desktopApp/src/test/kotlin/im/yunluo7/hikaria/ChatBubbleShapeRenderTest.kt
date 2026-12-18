// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.ui.components.ChatBubbleShape
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatBubbleShapeRenderTest {

    private val bgColor = Color(0xFF101010)
    private val bubbleFill = Color(0xFF242E39)
    private val borderColor = Color(0xFFFF0000)

    @Test
    fun incomingNonTailGroupedBubblesRenderCleanBorderWithoutRightCrescent() {
        val cases = listOf(
            "top-grouped" to ChatBubbleShape(isSelf = false, isTopNear = false, isBottomNear = true, hasTail = false),
            "middle-grouped" to ChatBubbleShape(isSelf = false, isTopNear = true, isBottomNear = true, hasTail = false),
            "uniform-no-tail" to ChatBubbleShape(isSelf = false, isTopNear = false, isBottomNear = false, hasTail = false),
        )
        for ((label, shape) in cases) {
            val bitmap = renderBubble(shape)
            val midY = 36 // middle of 36.dp (72px) bubble at 2x density

            // Tail margin on the left [0..10] (tailWidth = 6.dp = 12px) must stay pure background.
            for (x in 0..10) {
                assertRgbEquals("$label left margin x=$x", 0x10, 0x10, 0x10, bitmap.getColor(x, midY))
            }

            // Left body edge at x=12..13 must actually carry the red border.
            val leftBorderMaxRed = (12..14).maxOf { red(bitmap.getColor(it, midY)) }
            assertTrue(
                "$label expected red border on left body edge (x=12..14), got maxRed=$leftBorderMaxRed",
                leftBorderMaxRed > 200,
            )

            // Interior near the right edge [184..195] (4..16px inside x=200) must be pure bubble fill,
            // NOT painted with a tailWidth-wide border crescent.
            for (x in 184..195) {
                assertRgbEquals("$label right interior x=$x", 0x24, 0x2E, 0x39, bitmap.getColor(x, midY))
            }

            // Right body edge at x=197..199 must carry the thin red border.
            val rightBorderMaxRed = (197..199).maxOf { red(bitmap.getColor(it, midY)) }
            assertTrue(
                "$label expected red border on right body edge (x=197..199), got maxRed=$rightBorderMaxRed",
                rightBorderMaxRed > 200,
            )
        }
    }

    @Test
    fun outgoingNonTailBubblesRenderCleanBorderAlignedToBodyBounds() {
        val cases = listOf(
            "top-grouped" to ChatBubbleShape(isSelf = true, isTopNear = false, isBottomNear = true, hasTail = false),
            "middle-grouped" to ChatBubbleShape(isSelf = true, isTopNear = true, isBottomNear = true, hasTail = false),
            "uniform-no-tail" to ChatBubbleShape(isSelf = true, isTopNear = false, isBottomNear = false, hasTail = false),
        )
        for ((label, shape) in cases) {
            val bitmap = renderBubble(shape)
            val midY = 36 // middle of 36.dp (72px) bubble at 2x density

            // Left body edge at x=0..2 must carry the red border.
            val leftBorderMaxRed = (0..2).maxOf { red(bitmap.getColor(it, midY)) }
            assertTrue(
                "$label expected red border on left body edge (x=0..2), got maxRed=$leftBorderMaxRed",
                leftBorderMaxRed > 200,
            )

            // Interior near both edges [4..183] must be pure bubble fill.
            for (x in 5..183) {
                assertRgbEquals("$label interior x=$x", 0x24, 0x2E, 0x39, bitmap.getColor(x, midY))
            }

            // Right body edge at x=185..187 (bodyRight = 200 - 12 = 188) must carry the red border.
            val rightBorderMaxRed = (185..187).maxOf { red(bitmap.getColor(it, midY)) }
            assertTrue(
                "$label expected red border on right body edge (x=185..187), got maxRed=$rightBorderMaxRed",
                rightBorderMaxRed > 200,
            )

            // Tail margin on the right [190..199] must stay pure background.
            for (x in 190..199) {
                assertRgbEquals("$label right margin x=$x", 0x10, 0x10, 0x10, bitmap.getColor(x, midY))
            }
        }
    }

    private fun renderBubble(shape: ChatBubbleShape): Bitmap {
        val scene = ImageComposeScene(
            width = 200,
            height = 72,
            density = Density(2f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 100.dp, height = 36.dp)
                        .clip(shape)
                        .background(bubbleFill)
                        .border(1.dp, borderColor, shape),
                )
            }
        }
        return try {
            scene.render(0L)
            val image = scene.render(16_000_000L)
            val bitmap = Bitmap()
            bitmap.allocPixels(ImageInfo(200, 72, ColorType.N32, ColorAlphaType.PREMUL))
            check(image.readPixels(bitmap, 0, 0)) { "Failed to read rendered pixels" }
            bitmap
        } finally {
            scene.close()
        }
    }

    private fun red(argb: Int): Int = (argb ushr 16) and 0xFF
    private fun green(argb: Int): Int = (argb ushr 8) and 0xFF
    private fun blue(argb: Int): Int = argb and 0xFF

    private fun assertRgbEquals(label: String, expectedR: Int, expectedG: Int, expectedB: Int, actualArgb: Int) {
        assertEquals(
            "$label RGB mismatch: expected=($expectedR,$expectedG,$expectedB) actual=(${red(actualArgb)},${green(actualArgb)},${blue(actualArgb)})",
            (expectedR shl 16) or (expectedG shl 8) or expectedB,
            actualArgb and 0x00FFFFFF,
        )
    }
}
