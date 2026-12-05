// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.media.MAX_ADAPTIVE_VIEWER_SCALE
import im.yunluo7.hikaria.ui.media.TileKey
import im.yunluo7.hikaria.ui.media.TileRect
import im.yunluo7.hikaria.ui.media.computeTileSampleSize
import im.yunluo7.hikaria.ui.media.computeViewerZoomPolicy
import im.yunluo7.hikaria.ui.media.computeVisibleTiles
import im.yunluo7.hikaria.ui.media.mapOrientedRectToRaw
import im.yunluo7.hikaria.ui.media.orientedDimensionsForExif
import im.yunluo7.hikaria.ui.media.shouldUseTiledDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageViewerTilingMathTest {

    @Test
    fun computeViewerZoomPolicyAdaptsToNormalHighResAndLongScreenshots() {
        // Invalid dimensions fall back safely
        val fallback = computeViewerZoomPolicy(0f, 1000f, 1080f, 1920f)
        assertEquals(3.0f, fallback.doubleTapScale, 0.01f)
        assertEquals(4.0f, fallback.maxSettledScale, 0.01f)

        // Normal 4:3 photo (1200x900) on 1080x2400 mobile screen keeps base 3.0x double-tap
        val normal = computeViewerZoomPolicy(1080f, 2400f, 1200f, 900f)
        assertEquals(3.0f, normal.doubleTapScale, 0.01f)
        assertEquals(4.0f, normal.maxSettledScale, 0.01f)

        // High-res 4K photo (4000x3000) on 1080x2400 unlocks higher max zoom
        val ultraHd = computeViewerZoomPolicy(1080f, 2400f, 4000f, 3000f)
        assertEquals(3.0f, ultraHd.doubleTapScale, 0.01f)
        assertTrue(ultraHd.nativePixelScale > 3.5f)
        assertTrue(ultraHd.maxSettledScale > 9.0f)

        // Mobile long screenshot (1080x12000 on 1080x2400) zooms to full screen width (5.0x)
        val longMobile = computeViewerZoomPolicy(1080f, 2400f, 1080f, 12000f)
        assertEquals(5.0f, longMobile.nativePixelScale, 0.01f)
        assertEquals(5.0f, longMobile.fillViewportScale, 0.01f)
        assertEquals(5.0f, longMobile.doubleTapScale, 0.01f)
        assertEquals(12.5f, longMobile.maxSettledScale, 0.01f)
        assertTrue(longMobile.maxPinchScale > longMobile.maxSettledScale)

        // Extreme mobile long screenshot (1080x20000 on 1080x2400)
        val extremeMobile = computeViewerZoomPolicy(1080f, 2400f, 1080f, 20000f)
        assertEquals(20000f / 2400f, extremeMobile.doubleTapScale, 0.02f)
        assertEquals((20000f / 2400f) * 2.5f, extremeMobile.maxSettledScale, 0.02f)

        // 720x8000 screenshot on 1080x2400 screen fills width cleanly without excessive blur
        val narrowLong = computeViewerZoomPolicy(1080f, 2400f, 720f, 8000f)
        assertEquals(5.0f, narrowLong.fillViewportScale, 0.01f)
        assertEquals(5.0f, narrowLong.doubleTapScale, 0.01f)

        // Desktop long screenshot (1080x12000 on 1368x788 stage) targets 1:1 native pixels (~15.23x)
        val longDesktop = computeViewerZoomPolicy(1368f, 788f, 1080f, 12000f)
        assertEquals(12000f / 788f, longDesktop.nativePixelScale, 0.02f)
        assertEquals(longDesktop.nativePixelScale, longDesktop.doubleTapScale, 0.02f)
        assertTrue(longDesktop.maxSettledScale in 35f..MAX_ADAPTIVE_VIEWER_SCALE)

        // Rotated -90 degrees on desktop swaps visual fit for fillViewportScale
        val rotatedDesktop = computeViewerZoomPolicy(1368f, 788f, 1080f, 12000f, rotationDeg = -90f)
        assertTrue(rotatedDesktop.fillViewportScale < rotatedDesktop.nativePixelScale)
        assertEquals(rotatedDesktop.fillViewportScale, rotatedDesktop.doubleTapScale, 0.02f)

        // Wide panorama (12000x1080 on 1080x2400) targets native pixels (11.11x)
        val panorama = computeViewerZoomPolicy(1080f, 2400f, 12000f, 1080f)
        assertEquals(12000f / 1080f, panorama.nativePixelScale, 0.02f)
        assertEquals(panorama.nativePixelScale, panorama.doubleTapScale, 0.02f)
    }

    @Test
    fun shouldUseTiledDetailAndSampleSizeBehaveCorrectly() {
        assertFalse(shouldUseTiledDetail(0f, 100f, 100, 100, 1000, 1000))
        assertFalse(shouldUseTiledDetail(500f, 500f, 1000, 1000, 1000, 1000))
        assertFalse(shouldUseTiledDetail(235f, 2600f, 230, 2560, 1080, 12000))
        assertTrue(shouldUseTiledDetail(1080f, 12000f, 230, 2560, 1080, 12000))

        assertEquals(1, computeTileSampleSize(Float.NaN))
        assertEquals(1, computeTileSampleSize(1.0f))
        assertEquals(1, computeTileSampleSize(1.9f))
        assertEquals(2, computeTileSampleSize(2.0f))
        assertEquals(2, computeTileSampleSize(3.9f))
        assertEquals(4, computeTileSampleSize(4.0f))
        assertEquals(8, computeTileSampleSize(8.5f))
        assertEquals(16, computeTileSampleSize(20f))
        assertEquals(32, computeTileSampleSize(64f))
    }

    @Test
    fun computeVisibleTilesCoversViewportSortsCenterFirstAndRespectsMaxTiles() {
        assertTrue(
            computeVisibleTiles(
                viewportWidth = 0f,
                viewportHeight = 2400f,
                stageWidth = 1080f,
                stageHeight = 2400f,
                imageWidth = 1080,
                imageHeight = 12000,
                scale = 5f,
                offsetX = 0f,
                offsetY = 0f,
            ).isEmpty(),
        )

        // 1080x12000 at 5x on 1080x2400 centered at offset 0 shows y in [4800..7200], x in [0..1080]
        val tiles = computeVisibleTiles(
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            stageWidth = 1080f,
            stageHeight = 2400f,
            imageWidth = 1080,
            imageHeight = 12000,
            scale = 5f,
            offsetX = 0f,
            offsetY = 0f,
        )
        assertTrue(tiles.isNotEmpty())
        assertTrue(tiles.all { it.key.sampleSize == 1 })
        assertEquals(0, tiles.minOf { it.srcLeft })
        assertEquals(1080, tiles.maxOf { it.srcRight })
        assertTrue(tiles.minOf { it.srcTop } <= 4800)
        assertTrue(tiles.maxOf { it.srcBottom } >= 7200)
        // Center row (around y=6000 -> row 11) should be scheduled before outer rows (9 or 14)
        val firstTileCenterY = (tiles.first().srcTop + tiles.first().srcBottom) * 0.5f
        val lastTileCenterY = (tiles.last().srcTop + tiles.last().srcBottom) * 0.5f
        assertTrue(kotlin.math.abs(firstTileCenterY - 6000f) <= kotlin.math.abs(lastTileCenterY - 6000f))

        // Rotated desktop viewport still detects visible tiles properly
        val rotatedTiles = computeVisibleTiles(
            viewportWidth = 1440f,
            viewportHeight = 900f,
            stageWidth = 1368f,
            stageHeight = 788f,
            imageWidth = 1080,
            imageHeight = 12000,
            scale = 15f,
            offsetX = 0f,
            offsetY = 0f,
            rotationDeg = -90f,
        )
        assertTrue(rotatedTiles.isNotEmpty())

        // Very large image with tight maxTiles budget increases sampleSize cleanly
        val capped = computeVisibleTiles(
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            stageWidth = 1080f,
            stageHeight = 2400f,
            imageWidth = 20000,
            imageHeight = 20000,
            scale = 2f,
            offsetX = 0f,
            offsetY = 0f,
            maxTiles = 16,
        )
        assertTrue(capped.isNotEmpty())
        assertTrue(capped.size <= 16)
        assertTrue(capped.first().key.sampleSize >= 4)
    }

    @Test
    fun exifDimensionsAndRectMappingCoverAllEightOrientations() {
        val rawW = 100
        val rawH = 200

        for (orientation in 0..4) {
            assertEquals(rawW to rawH, orientedDimensionsForExif(rawW, rawH, orientation))
        }
        for (orientation in 5..8) {
            assertEquals(rawH to rawW, orientedDimensionsForExif(rawW, rawH, orientation))
        }

        // Non-swapped orientations with rect (10, 20, 40, 60)
        val rectNormal = TileRect(10, 20, 40, 60)
        assertEquals(TileRect(10, 20, 40, 60), mapOrientedRectToRaw(rectNormal, rawW, rawH, 1))
        assertEquals(TileRect(60, 20, 90, 60), mapOrientedRectToRaw(rectNormal, rawW, rawH, 2))
        assertEquals(TileRect(60, 140, 90, 180), mapOrientedRectToRaw(rectNormal, rawW, rawH, 3))
        assertEquals(TileRect(10, 140, 40, 180), mapOrientedRectToRaw(rectNormal, rawW, rawH, 4))

        // Swapped orientations: oriented size is 200x100, test rect (10, 20, 50, 40)
        val rectSwapped = TileRect(10, 20, 50, 40)
        assertEquals(TileRect(20, 10, 40, 50), mapOrientedRectToRaw(rectSwapped, rawW, rawH, 5))
        assertEquals(TileRect(20, 150, 40, 190), mapOrientedRectToRaw(rectSwapped, rawW, rawH, 6))
        assertEquals(TileRect(60, 150, 80, 190), mapOrientedRectToRaw(rectSwapped, rawW, rawH, 7))
        assertEquals(TileRect(60, 10, 80, 50), mapOrientedRectToRaw(rectSwapped, rawW, rawH, 8))

        // Out-of-bounds input clamps cleanly
        assertEquals(TileRect(0, 0, rawW, rawH), mapOrientedRectToRaw(TileRect(-50, -50, 500, 500), rawW, rawH, 1))
        assertEquals(TileRect(0, 0, 0, 0), mapOrientedRectToRaw(rectNormal, 0, rawH, 1))
    }
}
