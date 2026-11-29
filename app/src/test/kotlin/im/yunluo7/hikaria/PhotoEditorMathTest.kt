// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.media.CropAspectPreset
import im.yunluo7.hikaria.ui.media.CropHandle
import im.yunluo7.hikaria.ui.media.NormalizedPoint
import im.yunluo7.hikaria.ui.media.NormalizedRect
import im.yunluo7.hikaria.ui.media.PhotoAdjustmentState
import im.yunluo7.hikaria.ui.media.PhotoBrushType
import im.yunluo7.hikaria.ui.media.PhotoCropState
import im.yunluo7.hikaria.ui.media.PhotoEditState
import im.yunluo7.hikaria.ui.media.PhotoEditorMath
import im.yunluo7.hikaria.ui.media.PhotoEditorUndoStack
import im.yunluo7.hikaria.ui.media.PhotoShapeEntity
import im.yunluo7.hikaria.ui.media.PhotoShapeType
import im.yunluo7.hikaria.ui.media.PhotoStroke
import im.yunluo7.hikaria.ui.media.PhotoTextEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class PhotoEditorMathTest {

    @Test
    fun straightenCoverScaleCoversOrientedBoundsAtAllAngles() {
        val w = 1600f
        val h = 900f
        assertEquals(1f, PhotoEditorMath.computeStraightenCoverScale(w, h, 0f), 1e-4f)

        for (deg in listOf(-45f, -23.5f, -10f, 10f, 23.5f, 45f)) {
            val scale = PhotoEditorMath.computeStraightenCoverScale(w, h, deg)
            assertTrue("Scale for $deg should be >= 1f", scale >= 1f)
            // Verify inverse transform of all 4 output corners falls inside [0..w, 0..h]
            val transform = PhotoEditorMath.buildSourceToOutputTransform(
                srcW = w,
                srcH = h,
                crop = PhotoCropState(straightenDegrees = deg),
                dstW = w,
                dstH = h,
                applyCrop = false,
            )
            val inv = transform.invert()
            assertNotNull(inv)
            for ((cx, cy) in listOf(0f to 0f, w to 0f, 0f to h, w to h)) {
                val (sx, sy) = inv!!.mapPoint(cx, cy)
                assertTrue("sx=$sx out of [0,$w] at deg=$deg", sx >= -0.5f && sx <= w + 0.5f)
                assertTrue("sy=$sy out of [0,$h] at deg=$deg", sy >= -0.5f && sy <= h + 0.5f)
            }
        }
    }

    @Test
    fun affineTransformRoundTripWithRotationMirrorStraightenAndSubCrop() {
        val srcW = 1200f
        val srcH = 800f
        val dstW = 540f
        val dstH = 540f
        val crop = PhotoCropState(
            cropRect = NormalizedRect(0.15f, 0.1f, 0.85f, 0.8f),
            rotationSteps90 = 1,
            straightenDegrees = 12f,
            mirroredHorizontal = true,
        )
        val transform = PhotoEditorMath.buildSourceToOutputTransform(
            srcW = srcW,
            srcH = srcH,
            crop = crop,
            dstW = dstW,
            dstH = dstH,
            applyCrop = true,
        )
        val inverse = transform.invert()
        assertNotNull(inverse)

        val testPoints = listOf(100f to 200f, 600f to 400f, 950f to 650f)
        for ((x, y) in testPoints) {
            val (ox, oy) = transform.mapPoint(x, y)
            val (rx, ry) = inverse!!.mapPoint(ox, oy)
            assertEquals(x, rx, 0.02f)
            assertEquals(y, ry, 0.02f)
        }
    }

    @Test
    fun outputDimensionsRespectRotationCropAndMaxEdge() {
        val crop = PhotoCropState(
            cropRect = NormalizedRect(0f, 0f, 0.5f, 1f),
            rotationSteps90 = 1,
        )
        // 4000x2000 rotated 90 deg -> 2000x4000, cropped width 0.5 -> 1000x4000, capped at 2048 -> 512x2048
        val (outW, outH) = PhotoEditorMath.computeOutputDimensions(
            srcW = 4000,
            srcH = 2000,
            crop = crop,
            maxEdgePx = 2048,
        )
        assertEquals(512, outW)
        assertEquals(2048, outH)
    }

    @Test
    fun cropRectConstrainResizeAndMoveStayInBoundsAndAspect() {
        val orientedAspect = 16f / 9f
        val lockedSquare = PhotoEditorMath.resolveLockedAspectRatio(
            preset = CropAspectPreset.SQUARE_1_1,
            orientedW = 1600f,
            orientedH = 900f,
            portrait = false,
        )
        assertEquals(1f, lockedSquare!!, 1e-4f)

        val constrained = PhotoEditorMath.constrainCropRect(
            rect = NormalizedRect(),
            lockedAspect = lockedSquare,
            orientedAspect = orientedAspect,
        )
        val pixelAspect = (constrained.width * orientedAspect) / constrained.height
        assertEquals(1f, pixelAspect, 0.01f)
        assertTrue(constrained.left >= 0f && constrained.right <= 1f)
        assertTrue(constrained.top >= 0f && constrained.bottom <= 1f)

        val resized = PhotoEditorMath.resizeCropRect(
            start = constrained,
            handle = CropHandle.BOTTOM_RIGHT,
            dx = -0.15f,
            dy = -0.05f,
            lockedAspect = lockedSquare,
            orientedAspect = orientedAspect,
        )
        val resizedAspect = (resized.width * orientedAspect) / resized.height
        assertEquals(1f, resizedAspect, 0.01f)
        assertTrue(resized.width < constrained.width)

        val moved = PhotoEditorMath.moveCropRect(resized, dx = 2f, dy = -2f)
        assertEquals(1f, moved.right, 1e-4f)
        assertEquals(0f, moved.top, 1e-4f)
        assertEquals(resized.width, moved.width, 1e-4f)
        assertEquals(resized.height, moved.height, 1e-4f)
    }

    @Test
    fun colorMatrixAndToneLutBehaveAsExpected() {
        val identity = PhotoEditorMath.buildColorMatrixValues(PhotoAdjustmentState())
        assertEquals(20, identity.size)
        assertEquals(1f, identity[0], 1e-4f)
        assertEquals(0f, identity[1], 1e-4f)
        assertEquals(1f, identity[6], 1e-4f)
        assertEquals(1f, identity[12], 1e-4f)
        assertEquals(1f, identity[18], 1e-4f)
        assertEquals(0f, identity[4], 1e-4f)

        val warmContrast = PhotoEditorMath.buildColorMatrixValues(
            PhotoAdjustmentState(warmth = 0.5f, fade = 0.5f, exposure = 0.2f),
        )
        assertTrue(warmContrast[0] > warmContrast[12])
        assertTrue(warmContrast[4] > 0f)

        val neutralLut = PhotoEditorMath.buildToneLut(0f, 0f)
        assertEquals(0, neutralLut[0])
        assertEquals(128, neutralLut[128])
        assertEquals(255, neutralLut[255])

        val liftedShadowLut = PhotoEditorMath.buildToneLut(highlights = -0.6f, shadows = 0.8f)
        assertTrue(liftedShadowLut.all { it in 0..255 })
        assertTrue(liftedShadowLut[48] > 48)
        assertTrue(liftedShadowLut[210] < 210)
    }

    @Test
    fun undoStackAndEditDirtyFlagsTrackAllCategories() {
        val initial = PhotoEditState()
        assertFalse(initial.hasEdits)
        val stack = PhotoEditorUndoStack(initial, maxHistory = 3)
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)

        val s1 = initial.copy(
            strokes = listOf(
                PhotoStroke(1L, PhotoBrushType.PEN, 0xFFFF0000.toInt(), 0.01f, listOf(NormalizedPoint(0.2f, 0.2f))),
            ),
        )
        assertTrue(s1.hasDrawEdits)
        assertTrue(s1.hasEdits)
        stack.push(s1)

        val s2 = s1.copy(
            shapes = listOf(PhotoShapeEntity(2L, PhotoShapeType.CIRCLE)),
            texts = listOf(PhotoTextEntity(3L, "Hello")),
            adjustments = PhotoAdjustmentState(contrast = 0.3f),
        )
        assertTrue(s2.hasTextEdits)
        assertTrue(s2.hasAdjustEdits)
        stack.push(s2)

        assertTrue(stack.canUndo)
        assertEquals(s1, stack.undo())
        assertTrue(stack.canRedo)
        assertEquals(s2, stack.redo())

        // Branching after undo clears redo history
        stack.undo()
        val s3 = s1.copy(crop = PhotoCropState(rotationSteps90 = 1))
        assertTrue(s3.hasCropEdits)
        stack.push(s3)
        assertFalse(stack.canRedo)
        assertEquals(s3, stack.current)

        // Max history cap
        stack.push(s3.copy(crop = PhotoCropState(rotationSteps90 = 2)))
        stack.push(s3.copy(crop = PhotoCropState(rotationSteps90 = 3)))
        var undoCount = 0
        while (stack.canUndo) {
            stack.undo()
            undoCount++
        }
        assertEquals(2, undoCount)
    }

    @Test
    fun cleanupFilePolicyHandlesOriginalEditedAndCameraFiles() {
        val cameraFile = File("/tmp/cam.jpg")
        val editedFile = File("/tmp/edited.jpg")

        // Unedited gallery image
        assertNull(PhotoEditorMath.activeUriCleanupFile(null, null))
        assertNull(PhotoEditorMath.unusedSourceCleanupFile(null, null))
        assertEquals(emptyList<File>(), PhotoEditorMath.allCleanupFiles(null, null, null))

        // Unedited camera image
        assertEquals(cameraFile, PhotoEditorMath.activeUriCleanupFile(cameraFile, null))
        assertNull(PhotoEditorMath.unusedSourceCleanupFile(cameraFile, null))
        assertEquals(listOf(cameraFile), PhotoEditorMath.allCleanupFiles(cameraFile, cameraFile, null))

        // Edited camera image: editedFile is sent & cleaned by AppStore, cameraFile is unused and cleaned immediately
        assertEquals(editedFile, PhotoEditorMath.activeUriCleanupFile(cameraFile, editedFile))
        assertEquals(cameraFile, PhotoEditorMath.unusedSourceCleanupFile(cameraFile, editedFile))
        assertEquals(
            listOf(editedFile, cameraFile),
            PhotoEditorMath.allCleanupFiles(editedFile, cameraFile, editedFile),
        )

        // Contrast foreground check
        assertEquals(0xFF111318.toInt(), PhotoEditorMath.contrastForegroundFor(0xFFFFFFFF.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), PhotoEditorMath.contrastForegroundFor(0xFF000000.toInt()))
        assertFalse(abs(PhotoEditorMath.computeStraightenCoverScale(100f, 100f, 0f) - 1f) > 1e-5f)
    }
}
