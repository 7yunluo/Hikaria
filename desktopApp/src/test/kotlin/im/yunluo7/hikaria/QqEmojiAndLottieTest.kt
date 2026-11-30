// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqSuperEmojiLottiePaths
import im.yunluo7.hikaria.ui.media.computeAspectFitRect
import im.yunluo7.hikaria.ui.media.loadBundledLottieJsonBytes
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceAnimation
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceBitmap
import im.yunluo7.hikaria.ui.media.parseSkottieAnimation
import im.yunluo7.hikaria.ui.media.peekBundledQqFaceBitmap
import im.yunluo7.hikaria.ui.media.prewarmBundledQqFaceBitmaps
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QqEmojiAndLottieTest {

    @Test
    fun resolvesSuperEmojiLottiePathsAcrossLottieTypes() {
        assertEquals(
            QqSuperEmojiLottiePaths(
                primaryAssetPath = "qlottie/1/7/7.json.gz",
                resultAssetPath = null,
            ),
            QqFaceCatalog.resolveSuperEmojiLottiePaths(317, null),
        )
        assertEquals(
            QqSuperEmojiLottiePaths(
                primaryAssetPath = "qlottie/1/33/33.json.gz",
                resultAssetPath = "qlottie/1/33/33_4.json.gz",
            ),
            QqFaceCatalog.resolveSuperEmojiLottiePaths(358, 4),
        )
        assertEquals(
            QqSuperEmojiLottiePaths(
                primaryAssetPath = "qlottie/1/34/34.json.gz",
                resultAssetPath = "qlottie/1/34/34_2.json.gz",
            ),
            QqFaceCatalog.resolveSuperEmojiLottiePaths(359, 2),
        )
        assertEquals(
            QqSuperEmojiLottiePaths(
                primaryAssetPath = "qlottie/1/40/40_1.json.gz",
                resultAssetPath = null,
            ),
            QqFaceCatalog.resolveSuperEmojiLottiePaths(394, 1),
        )
        assertNull(QqFaceCatalog.resolveSuperEmojiLottiePaths(14, null))
    }

    @Test
    fun bundledAnimatedAndStaticQqFacesDecodeAtExpectedResolution() {
        for (faceId in listOf(0, 14, 178, 311)) {
            val anim = loadBundledQqFaceAnimation(faceId)
            assertNotNull("Expected animated face $faceId to decode multiple frames", anim)
            anim!!
            assertTrue("Expected >1 frames for face $faceId", anim.frames.size > 1)
            assertEquals(128, anim.width)
            assertEquals(128, anim.height)
            assertEquals(anim.frames.size, anim.durationsMs.size)
            assertTrue("Expected durations >= 20ms for face $faceId", anim.durationsMs.all { it >= 20L })
        }

        val staticBmp = loadBundledQqFaceBitmap(358)
        assertNotNull("Expected static face 358 to decode", staticBmp)
        assertEquals(128, staticBmp!!.width)
        assertEquals(128, staticBmp.height)
    }

    @Test
    fun allBundledSuperEmojiLottiesLoadAndParseInSkottie() {
        for (spec in QqFaceCatalog.superEmojiSpecs) {
            val paths = QqFaceCatalog.resolveSuperEmojiLottiePaths(spec.faceId, null)
            assertNotNull("Missing spec path for face ${spec.faceId}", paths)
            val bytes = loadBundledLottieJsonBytes(paths!!.primaryAssetPath)
            assertNotNull("Missing gzipped Lottie resource ${paths.primaryAssetPath}", bytes)
            val anim = parseSkottieAnimation(bytes!!)
            assertNotNull("Skottie failed to parse ${paths.primaryAssetPath}", anim)
            anim!!.use {
                assertTrue("Invalid width for ${paths.primaryAssetPath}", it.width > 0f)
                assertTrue("Invalid height for ${paths.primaryAssetPath}", it.height > 0f)
                assertTrue("Invalid duration for ${paths.primaryAssetPath}", it.duration > 0f)
            }
        }

        val variantChecks = listOf(
            114 to (1..5),
            358 to (1..6),
            359 to (1..3),
            394 to (1..6),
        )
        for ((faceId, range) in variantChecks) {
            for (resultId in range) {
                val paths = QqFaceCatalog.resolveSuperEmojiLottiePaths(faceId, resultId)!!
                val targetPath = paths.resultAssetPath ?: paths.primaryAssetPath
                val bytes = loadBundledLottieJsonBytes(targetPath)
                assertNotNull("Missing variant Lottie $targetPath", bytes)
                val anim = parseSkottieAnimation(bytes!!)
                assertNotNull("Skottie failed to parse $targetPath", anim)
                anim!!.use {
                    assertTrue(it.width > 0f)
                    assertTrue(it.height > 0f)
                }
            }
        }

        // Render one sample frame onto a raster Skia surface to verify runtime rendering
        val sampleBytes = loadBundledLottieJsonBytes("qlottie/1/7/7.json.gz")!!
        val sampleAnim = parseSkottieAnimation(sampleBytes)!!
        sampleAnim.use { anim ->
            Surface.makeRasterN32Premul(256, 256).use { surface ->
                val rect = computeAspectFitRect(anim.width, anim.height, 256f, 256f)
                anim.seekFrameTime(anim.duration * 0.5f)
                anim.render(surface.canvas, rect)
            }
        }
    }

    @Test
    fun computeAspectFitRectPreservesAspectRatioAndCenters() {
        val square = computeAspectFitRect(512f, 512f, 256f, 256f)
        assertEquals(0f, square.left, 0.01f)
        assertEquals(0f, square.top, 0.01f)
        assertEquals(256f, square.width, 0.01f)
        assertEquals(256f, square.height, 0.01f)

        val tall = computeAspectFitRect(550f, 1180f, 200f, 200f)
        assertEquals(200f, tall.height, 0.01f)
        assertTrue(tall.width < 200f)
        assertEquals((200f - tall.width) / 2f, tall.left, 0.01f)

        val wide = computeAspectFitRect(512f, 245f, 200f, 200f)
        assertEquals(200f, wide.width, 0.01f)
        assertTrue(wide.height < 200f)
        assertEquals((200f - wide.height) / 2f, wide.top, 0.01f)
    }

    @Test
    fun prewarmBundledQqFaceBitmapsPopulatesCache() = runBlocking {
        val targetIds = QqFaceCatalog.prewarmPickerFaceIds(
            recentFaceIds = listOf(14, 1, -1),
            limit = 16,
        )
        assertEquals(16, targetIds.size)
        prewarmBundledQqFaceBitmaps(targetIds)
        for (faceId in targetIds) {
            val cached = peekBundledQqFaceBitmap(faceId)
            assertNotNull("Expected prewarmed bitmap in cache for face $faceId", cached)
        }
    }
}
