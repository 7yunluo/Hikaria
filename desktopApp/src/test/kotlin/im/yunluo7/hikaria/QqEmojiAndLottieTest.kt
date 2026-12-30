// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqSuperEmojiLottiePaths
import im.yunluo7.hikaria.ui.media.computeAspectFitRect
import im.yunluo7.hikaria.ui.media.computeSkottieRestingTimeSec
import im.yunluo7.hikaria.ui.media.loadBundledLottieJsonBytes
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceAnimation
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceBitmap
import im.yunluo7.hikaria.ui.media.parseSkottieAnimation
import im.yunluo7.hikaria.ui.media.peekBundledQqFaceBitmap
import im.yunluo7.hikaria.ui.media.prewarmBundledQqFaceBitmaps
import im.yunluo7.hikaria.ui.media.quantizeSkottieClampedTimeSec
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import org.jetbrains.skia.skottie.Animation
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
        for (faceId in listOf(0, 14, 178, 311, 434, 443, 471, 508, 514, 524, 538, 539, 540)) {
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

        assertEquals("马可波罗", QqFaceCatalog.displayName(508))
        assertEquals("王者连招", QqFaceCatalog.displayName(514))
        assertEquals("朵莉亚", QqFaceCatalog.displayName(524))
        assertNotNull(QqFaceCatalog.assetUri(538))
        assertNotNull(QqFaceCatalog.assetUri(539))
        assertNotNull(QqFaceCatalog.assetUri(540))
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
            514 to (1..6),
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
    fun allBundledSuperEmojiLottiesRenderVisiblePixelsAtSettledFrame() {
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

            val checkedPaths = LinkedHashSet<String>()
            for (spec in QqFaceCatalog.superEmojiSpecs) {
                val paths = QqFaceCatalog.resolveSuperEmojiLottiePaths(spec.faceId, null)!!
                checkedPaths.add(paths.primaryAssetPath)
                val max = spec.randomMax
                if (max != null) {
                    for (resultId in 1..max) {
                        val variantPaths = QqFaceCatalog.resolveSuperEmojiLottiePaths(spec.faceId, resultId)!!
                        checkedPaths.add(variantPaths.primaryAssetPath)
                        variantPaths.resultAssetPath?.let { checkedPaths.add(it) }
                    }
                }
            }

            for (assetPath in checkedPaths) {
                val bytes = loadBundledLottieJsonBytes(assetPath)
                assertNotNull("Missing qlottie asset $assetPath", bytes)
                parseSkottieAnimation(bytes!!)!!.use { anim ->
                    val restingOverride = QqFaceCatalog.superEmojiRestingProgress(assetPath)
                    val settledTime = if (restingOverride != null) {
                        computeSkottieRestingTimeSec(anim, restingOverride)
                    } else {
                        quantizeSkottieClampedTimeSec(anim.duration, anim.duration, anim.fPS)
                    }
                    val visiblePixels = countVisiblePixels(anim, settledTime)
                    assertTrue(
                        "Super emoji $assetPath rendered blank/near-blank ($visiblePixels px) at settledTime=$settledTime",
                        visiblePixels >= 80,
                    )
                }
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
