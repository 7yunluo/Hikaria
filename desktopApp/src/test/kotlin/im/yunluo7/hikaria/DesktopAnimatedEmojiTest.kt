// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.DesktopPreferences
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.ui.chat.MessageVisualMode
import im.yunluo7.hikaria.ui.chat.classifyMessageVisualMode
import im.yunluo7.hikaria.ui.media.computeAspectFitRect
import im.yunluo7.hikaria.ui.media.computeSkottieRestingTimeSec
import im.yunluo7.hikaria.ui.media.loadBundledAnimatedEmojiJsonBytes
import im.yunluo7.hikaria.ui.media.parseSkottieAnimation
import im.yunluo7.hikaria.ui.media.quantizeSkottieClampedTimeSec
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import org.jetbrains.skia.skottie.Animation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopAnimatedEmojiTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun allBundledAnimatedEmojisLoadAndParseInSkottie() {
        assertEquals(881, AnimatedEmojiCatalog.allCodepoints.size)
        for (cp in AnimatedEmojiCatalog.allCodepoints) {
            val bytes = loadBundledAnimatedEmojiJsonBytes(cp)
            assertNotNull("Missing animated emoji asset for $cp", bytes)
            val anim = parseSkottieAnimation(bytes!!)
            assertNotNull("Skottie failed to parse animated emoji $cp", anim)
            anim!!.use {
                assertTrue("Invalid width for $cp", it.width > 0f)
                assertTrue("Invalid height for $cp", it.height > 0f)
                assertTrue("Invalid duration for $cp", it.duration > 0f)
            }
        }

        val sampleBytes = loadBundledAnimatedEmojiJsonBytes("2764_fe0f")!!
        parseSkottieAnimation(sampleBytes)!!.use { anim ->
            Surface.makeRasterN32Premul(128, 128).use { surface ->
                val rect = computeAspectFitRect(anim.width, anim.height, 128f, 128f)
                anim.seekFrameTime(anim.duration * 0.5f)
                anim.render(surface.canvas, rect)
            }
        }
    }

    @Test
    fun allBundledAnimatedEmojisRenderVisiblePixelsAtRestingFrame() {
        val size = 48
        Surface.makeRasterN32Premul(size, size).use { surface ->
            val bmp = Bitmap()
            bmp.allocPixels(ImageInfo.makeN32Premul(size, size))

            fun countVisiblePixels(anim: Animation, timeSec: Float): Int {
                val rect = computeAspectFitRect(anim.width, anim.height, size.toFloat(), size.toFloat())
                surface.canvas.clear(0)
                anim.seekFrameTime(timeSec)
                anim.render(surface.canvas, rect)
                surface.readPixels(bmp, 0, 0)
                val pixels = bmp.readPixels(bmp.imageInfo, bmp.rowBytes, 0, 0) ?: return 0
                var count = 0
                var i = 3
                while (i < pixels.size) {
                    if ((pixels[i].toInt() and 0xFF) > 12) count++
                    i += 4
                }
                return count
            }

            for (cp in AnimatedEmojiCatalog.allCodepoints) {
                val bytes = loadBundledAnimatedEmojiJsonBytes(cp)!!
                parseSkottieAnimation(bytes)!!.use { anim ->
                    val restingProgress = AnimatedEmojiCatalog.restingProgress(cp)
                    val restingTime = computeSkottieRestingTimeSec(anim, restingProgress)
                    val restingPixels = countVisiblePixels(anim, restingTime)
                    assertTrue(
                        "Animated emoji $cp rendered blank/near-blank ($restingPixels px) at restingProgress=$restingProgress",
                        restingPixels >= 80,
                    )

                    val maxLoopProgress = AnimatedEmojiCatalog.maxLoopProgress(cp)
                    if (maxLoopProgress != null) {
                        val loopEndTime = computeSkottieRestingTimeSec(anim, maxLoopProgress)
                        val loopEndPixels = countVisiblePixels(anim, loopEndTime)
                        assertTrue(
                            "Animated emoji $cp rendered blank ($loopEndPixels px) at maxLoopProgress=$maxLoopProgress",
                            loopEndPixels >= 80,
                        )
                    }
                }
            }

            // Clamped Skottie end time must stay strictly before exclusive composition out-points
            for (cp in listOf("1f30d", "1f916", "1f92a", "1f9be")) {
                val bytes = loadBundledAnimatedEmojiJsonBytes(cp)!!
                parseSkottieAnimation(bytes)!!.use { anim ->
                    val clampedEnd = quantizeSkottieClampedTimeSec(anim.duration, anim.duration, anim.fPS)
                    val minFrameMargin = 0.5f / anim.fPS
                    assertTrue(
                        "Expected $cp clamped end ($clampedEnd) to stay safely before duration (${anim.duration})",
                        anim.duration - clampedEnd >= minFrameMargin,
                    )
                    val clampedPixels = countVisiblePixels(anim, clampedEnd)
                    assertTrue(
                        "Expected $cp to remain visible at clamped Skottie end ($clampedPixels px)",
                        clampedPixels >= 200,
                    )
                }
            }
        }
    }

    @Test
    fun desktopPreferencesDefaultAndPersistAnimatedEmojiToggle() {
        assertTrue(AppPreferencesState().animatedEmojiEnabled)
        val prefs = DesktopPreferences(tempFolder.newFile("prefs.json"))
        assertTrue(prefs.load().animatedEmojiEnabled)

        prefs.save(AppPreferencesState(animatedEmojiEnabled = false))
        assertFalse(prefs.load().animatedEmojiEnabled)

        prefs.save(AppPreferencesState(animatedEmojiEnabled = true))
        assertTrue(prefs.load().animatedEmojiEnabled)
    }

    @Test
    fun standaloneUnicodeEmojisClassifyAsFramelessStickerWhenEnabled() {
        val msg = Message(
            id = "100",
            roomId = 1L,
            senderId = 2L,
            username = "Tester",
            content = "❤️",
            timestamp = "12:00",
            time = 1000L,
        )
        val standalone = MessageFormatter.parseStandaloneFaceContent(msg.content, allowUnicodeEmoji = true)
        assertEquals(
            MessageVisualMode.FRAMELESS_STICKER,
            classifyMessageVisualMode(message = msg, hasCard = false, standaloneFace = standalone),
        )
        val disabledStandalone = MessageFormatter.parseStandaloneFaceContent(msg.content, allowUnicodeEmoji = false)
        assertEquals(
            MessageVisualMode.STANDARD_BUBBLE,
            classifyMessageVisualMode(message = msg, hasCard = false, standaloneFace = disabledStandalone),
        )
    }
}
