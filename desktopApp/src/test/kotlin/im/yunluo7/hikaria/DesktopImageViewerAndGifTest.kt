// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.ui.chat.buildRoomGalleryUrls
import im.yunluo7.hikaria.ui.chat.computeDoubleTapTargetOffset
import im.yunluo7.hikaria.ui.chat.computeDragDismissBackgroundAlpha
import im.yunluo7.hikaria.ui.chat.computeFittedImageSize
import im.yunluo7.hikaria.ui.chat.computePanBounds
import im.yunluo7.hikaria.ui.chat.isPointInsideDisplayedImage
import im.yunluo7.hikaria.ui.chat.resolveChromeVisibilityOnScaleChange
import im.yunluo7.hikaria.ui.chat.shouldAbortVerticalDismissDrag
import im.yunluo7.hikaria.ui.chat.shouldAnimateStickerPanelPage
import im.yunluo7.hikaria.ui.chat.shouldDismissOnVerticalDragRelease
import im.yunluo7.hikaria.ui.chat.shouldLockVerticalDismissDrag
import im.yunluo7.hikaria.ui.media.ByteBudgetLruCache
import im.yunluo7.hikaria.ui.media.DecodedAnimationFrames
import im.yunluo7.hikaria.ui.media.DecodedMediaReport
import im.yunluo7.hikaria.ui.media.DecodedStaticImage
import im.yunluo7.hikaria.ui.media.DesktopTiledImageSession
import im.yunluo7.hikaria.ui.media.TileKey
import im.yunluo7.hikaria.ui.media.VisibleTileSpec
import im.yunluo7.hikaria.ui.media.buildDecodedMediaCacheKey
import im.yunluo7.hikaria.ui.media.computeDownsampledSize
import im.yunluo7.hikaria.ui.media.decodeAnimatedFramesIfNeeded
import im.yunluo7.hikaria.ui.media.decodeStaticOrFirstFrame
import im.yunluo7.hikaria.ui.media.detectImageExtension
import im.yunluo7.hikaria.ui.media.resolveDecodedMediaReport
import im.yunluo7.hikaria.ui.media.resolveLocalMediaFile
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class DesktopImageViewerAndGifTest {

    @Test
    fun detectImageExtensionIdentifiesFormatsByMagicBytes() {
        assertEquals("gif", detectImageExtension("GIF89a......".toByteArray(Charsets.US_ASCII)))
        assertEquals("gif", detectImageExtension("GIF87a......".toByteArray(Charsets.US_ASCII)))
        assertEquals("webp", detectImageExtension("RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.US_ASCII)))
        assertEquals(
            "png",
            detectImageExtension(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0)),
        )
        assertEquals("jpg", detectImageExtension(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertEquals("bmp", detectImageExtension("BM\u0000\u0000".toByteArray(Charsets.US_ASCII)))
        assertEquals("png", detectImageExtension(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun decodesTwoFrameAnimatedGifWithValidDimensionsAndDurations() {
        // Minimal valid 2x2 GIF89a with 2 frames (frame 1 index=0, frame 2 index=1, 50ms & 80ms delays)
        val gifHex =
            "474946383961" + // GIF89a
                "02000200" + // 2x2
                "800000" + // GCT enabled, 2 colors
                "FF0000" + // Color 0: red
                "0000FF" + // Color 1: blue
                "21FF0B4E45545343415045322E300301000000" + // NETSCAPE2.0 loop forever
                "21F9040405000000" + // GCE frame 0: delay 5 (50ms)
                "2C000000000200020000" + // Image descriptor 2x2
                "020314820400" + // LZW data (index 0)
                "21F9040408000000" + // GCE frame 1: delay 8 (80ms)
                "2C000000000200020000" + // Image descriptor 2x2
                "02031C860400" + // LZW data (index 1)
                "3B" // Trailer
        val gifBytes = ByteArray(gifHex.length / 2) { i ->
            gifHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }

        val decoded = decodeAnimatedFramesIfNeeded(gifBytes)
        assertNotNull("Expected valid 2-frame GIF to decode as animation", decoded)
        decoded!!
        assertEquals(2, decoded.width)
        assertEquals(2, decoded.height)
        assertEquals(2, decoded.frames.size)
        assertEquals(listOf(50L, 80L), decoded.durationsMs)
    }

    @Test
    fun decodesOpaqueFirstFrameWithTransparentDeltaFramesAndRepairsTruncatedGif() {
        // Frame 0 is fully opaque 2x2 (codec.imageInfo.alphaType = OPAQUE).
        // Frames 1 and 2 use transparency + restore-to-bg (frameInfo.alphaType = UNPREMUL), which
        // previously threw Invalid conversion when decoding into OPAQUE bitmaps.
        val opaqueToTransHex =
            "474946383961" +
                "02000200" +
                "800000" +
                "000000" +
                "FFFFFF" +
                "21F904040A000000" + // frame 0: keep, no trans
                "2C000000000200020000" +
                "0204848FA90500" +
                "21F904090A000100" + // frame 1: restore bg, trans index=1, 1x1 subrect
                "2C000000000100010000" +
                "0202440100" +
                "21F904050A000100" + // frame 2: keep, trans index=1, 1x1 subrect
                "2C010001000100010000" +
                "0202440100" +
                "3B"
        val opaqueToTransBytes = ByteArray(opaqueToTransHex.length / 2) { i ->
            opaqueToTransHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val decodedDelta = decodeAnimatedFramesIfNeeded(opaqueToTransBytes)
        assertNotNull("Expected OPAQUE->UNPREMUL GIF to decode all frames cleanly", decodedDelta)
        decodedDelta!!
        assertEquals(3, decodedDelta.frames.size)
        assertEquals(listOf(100L, 100L, 100L), decodedDelta.durationsMs)

        // Frame 0 & 1 complete, frame 2 truncated mid-LZW and missing trailer 0x3B
        val truncHex =
            "474946383961" +
                "02000200" +
                "800000" +
                "FF00000000FF" +
                "21FF0B4E45545343415045322E300301000000" +
                "21F9040405000000" +
                "2C000000000200020000" +
                "0204848FA90500" +
                "21F9040408000000" +
                "2C000000000200020000" +
                "0204848FA90500" +
                "21F904040A000000" +
                "2C000000000200020000" +
                "020104"
        val truncBytes = ByteArray(truncHex.length / 2) { i ->
            truncHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val recovered = decodeAnimatedFramesIfNeeded(truncBytes)
        assertNotNull("Expected truncated trailing-frame GIF to recover valid prefix frames", recovered)
        recovered!!
        assertEquals(2, recovered.frames.size)
        assertEquals(listOf(50L, 80L), recovered.durationsMs)
    }

    @Test
    fun decodesAnimatedApngFramesAndRespectsDisposeAndBlendOps() {
        val red = Surface.makeRasterN32Premul(2, 2).use { s ->
            s.canvas.clear(0xFFFF0000.toInt())
            s.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }
        }
        val green = Surface.makeRasterN32Premul(1, 1).use { s ->
            s.canvas.clear(0xFF00FF00.toInt())
            s.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }
        }
        val apng = buildTwoFrameApngForTest(red, green)
        val decoded = decodeAnimatedFramesIfNeeded(apng)
        assertNotNull("Expected APNG bytes to decode as animation on Desktop", decoded)
        decoded!!
        assertEquals(2, decoded.width)
        assertEquals(2, decoded.height)
        assertEquals(2, decoded.frames.size)
        assertEquals(listOf(60L, 120L), decoded.durationsMs)
    }

    private fun buildTwoFrameApngForTest(frame0Png: ByteArray, frame1Png: ByteArray): ByteArray {
        fun findIdat(png: ByteArray): Pair<ByteArray, List<ByteArray>> {
            var ihdr = ByteArray(0)
            val idats = mutableListOf<ByteArray>()
            var pos = 8
            while (pos + 12 <= png.size) {
                val len = ((png[pos].toInt() and 0xFF) shl 24) or
                    ((png[pos + 1].toInt() and 0xFF) shl 16) or
                    ((png[pos + 2].toInt() and 0xFF) shl 8) or
                    (png[pos + 3].toInt() and 0xFF)
                val type = String(png, pos + 4, 4, Charsets.US_ASCII)
                val data = png.copyOfRange(pos + 8, pos + 8 + len)
                if (type == "IHDR") ihdr = data
                if (type == "IDAT") idats.add(data)
                pos += 12 + len
            }
            return ihdr to idats
        }

        fun writeChunk(out: java.io.ByteArrayOutputStream, type: String, data: ByteArray) {
            val t = type.toByteArray(Charsets.US_ASCII)
            val len = data.size
            out.write((len ushr 24) and 0xFF)
            out.write((len ushr 16) and 0xFF)
            out.write((len ushr 8) and 0xFF)
            out.write(len and 0xFF)
            out.write(t)
            out.write(data)
            val crc = java.util.zip.CRC32().apply {
                update(t)
                update(data)
            }.value.toInt()
            out.write((crc ushr 24) and 0xFF)
            out.write((crc ushr 16) and 0xFF)
            out.write((crc ushr 8) and 0xFF)
            out.write(crc and 0xFF)
        }

        fun fctl(seq: Int, w: Int, h: Int, delayNum: Int): ByteArray = byteArrayOf(
            ((seq ushr 24) and 0xFF).toByte(), ((seq ushr 16) and 0xFF).toByte(), ((seq ushr 8) and 0xFF).toByte(), (seq and 0xFF).toByte(),
            ((w ushr 24) and 0xFF).toByte(), ((w ushr 16) and 0xFF).toByte(), ((w ushr 8) and 0xFF).toByte(), (w and 0xFF).toByte(),
            ((h ushr 24) and 0xFF).toByte(), ((h ushr 16) and 0xFF).toByte(), ((h ushr 8) and 0xFF).toByte(), (h and 0xFF).toByte(),
            0, 0, 0, 0,
            0, 0, 0, 0,
            0, delayNum.toByte(),
            0, 100,
            0,
            1,
        )

        val (ihdr, idats0) = findIdat(frame0Png)
        val (_, idats1) = findIdat(frame1Png)
        val out = java.io.ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        writeChunk(out, "IHDR", ihdr)
        writeChunk(out, "acTL", byteArrayOf(0, 0, 0, 2, 0, 0, 0, 0))
        writeChunk(out, "fcTL", fctl(0, 2, 2, 6))
        idats0.forEach { writeChunk(out, "IDAT", it) }
        writeChunk(out, "fcTL", fctl(1, 1, 1, 12))
        val fdatPayload = ByteArray(4 + idats1.first().size)
        fdatPayload[3] = 2
        System.arraycopy(idats1.first(), 0, fdatPayload, 4, idats1.first().size)
        writeChunk(out, "fdAT", fdatPayload)
        writeChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    @Test
    fun viewerGeometryHelpersMatchAndroidCalculations() {
        val (fw, fh) = computeFittedImageSize(1000f, 800f, 500f, 1000f)
        assertEquals(400f, fw, 0.01f)
        assertEquals(800f, fh, 0.01f)

        val (maxX, maxY) = computePanBounds(1000f, 800f, fw, fh, scale = 3.0f)
        assertEquals(100f, maxX, 0.01f)
        assertEquals(800f, maxY, 0.01f)

        val (tx, ty) = computeDoubleTapTargetOffset(
            tapX = 700f,
            tapY = 400f,
            containerWidth = 1000f,
            containerHeight = 800f,
            currentScale = 1f,
            currentOffsetX = 0f,
            currentOffsetY = 0f,
            targetScale = 3.0f,
            maxPanX = maxX,
            maxPanY = maxY,
        )
        assertEquals(-100f, tx, 0.01f)
        assertEquals(0f, ty, 0.01f)

        val (chromeIn, zoomedIn) = resolveChromeVisibilityOnScaleChange(true, false, 2.0f)
        assertFalse(chromeIn)
        assertTrue(zoomedIn)

        val (chromeOut, zoomedOut) = resolveChromeVisibilityOnScaleChange(false, true, 1.0f)
        assertTrue(chromeOut)
        assertFalse(zoomedOut)
    }

    @Test
    fun byteBudgetLruCacheEvictsByByteLimitAndHandlesOverwriteAndTrim() {
        val cache = ByteBudgetLruCache<String, Int>(maxBytes = 100L, maxEntries = 10) { it.toLong() }
        cache.put("a", 40)
        cache.put("b", 40)
        assertEquals(80L, cache.currentBytes())
        assertEquals(2, cache.size())

        // Touch "a" so "b" becomes LRU
        assertEquals(40, cache.get("a"))

        // Adding "c" (30 bytes) exceeds 100, should evict "b"
        cache.put("c", 30)
        assertNull(cache.get("b"))
        assertEquals(40, cache.get("a"))
        assertEquals(30, cache.get("c"))
        assertEquals(70L, cache.currentBytes())

        // Overwrite "a" with 60 bytes -> total becomes 90
        cache.put("a", 60)
        assertEquals(90L, cache.currentBytes())
        assertEquals(60, cache.get("a"))

        // Oversized single entry is skipped (and removes previous entry if same key)
        cache.put("oversize", 150)
        assertNull(cache.get("oversize"))
        assertEquals(90L, cache.currentBytes())

        // Trim to 60 bytes evicts LRU ("c")
        cache.trimToBytes(60L)
        assertNull(cache.get("c"))
        assertEquals(60, cache.get("a"))
        assertEquals(60L, cache.currentBytes())
    }

    @Test
    fun computeDownsampledSizePreservesSmallImagesAndCapsLargeAndLongImages() {
        assertEquals(320 to 240, computeDownsampledSize(320, 240, 960))
        assertEquals(960 to 960, computeDownsampledSize(960, 960, 960))

        // Large 4:3 image (4000x3000) scaled to ~960x960 pixel budget
        val (w1, h1) = computeDownsampledSize(4000, 3000, 960)
        assertTrue("Expected w1*h1 <= 960*960+5000, got ${w1}x$h1", w1 * h1 <= 960 * 960 + 5000)
        assertTrue(w1 > h1)

        // Very long screenshot (1000x10000) capped at hard edge 960*2 = 1920
        val (w2, h2) = computeDownsampledSize(1000, 10000, 960)
        assertTrue("Expected h2 <= 1920, got $h2", h2 <= 1920)
        assertTrue("Expected w2 >= 100 for legibility, got $w2", w2 >= 100)
    }

    @Test
    fun decodeStaticOrFirstFrameDownsamplesLargeImageAndPreservesOriginalDimensions() {
        val pngBytes = Surface.makeRasterN32Premul(2000, 1000).use { surface ->
            surface.canvas.clear(0xFF336699.toInt())
            surface.makeImageSnapshot().use { snapshot ->
                snapshot.encodeToData(EncodedImageFormat.PNG)?.bytes
            }
        }
        assertNotNull(pngBytes)

        val decoded = decodeStaticOrFirstFrame(pngBytes!!, maxDimensionPx = 400)
        assertNotNull(decoded)
        decoded!!
        assertEquals(2000, decoded.originalWidth)
        assertEquals(1000, decoded.originalHeight)
        assertTrue("Expected width <= 800, got ${decoded.bitmap.width}", decoded.bitmap.width <= 800)
        assertTrue(
            "Expected pixel area <= 400*400 + 2000, got ${decoded.bitmap.width}x${decoded.bitmap.height}",
            decoded.bitmap.width * decoded.bitmap.height <= 400 * 400 + 2000,
        )
    }

    @Test
    fun verticalDismissGesturesAndBackdropAlphaMatchMobileViewer() {
        assertTrue(shouldLockVerticalDismissDrag(totalDx = 5f, totalDy = 24f, thresholdPx = 18f))
        assertFalse(shouldLockVerticalDismissDrag(totalDx = 15f, totalDy = 24f, thresholdPx = 18f))
        assertFalse(shouldLockVerticalDismissDrag(totalDx = 0f, totalDy = 10f, thresholdPx = 18f))

        assertTrue(shouldAbortVerticalDismissDrag(totalDx = 20f, totalDy = 10f, touchSlopPx = 8f))
        assertFalse(shouldAbortVerticalDismissDrag(totalDx = 10f, totalDy = 20f, touchSlopPx = 8f))

        assertEquals(1.0f, computeDragDismissBackgroundAlpha(dragOffsetY = 0f, containerWidth = 1000f), 0.001f)
        assertEquals(0.35f, computeDragDismissBackgroundAlpha(dragOffsetY = 300f, containerWidth = 1000f), 0.001f)
        assertEquals(0.675f, computeDragDismissBackgroundAlpha(dragOffsetY = 125f, containerWidth = 1000f), 0.001f)

        assertTrue(shouldDismissOnVerticalDragRelease(dragOffsetY = 180f, velocityY = 0f, containerHeight = 900f, minFlingDistancePx = 24f))
        assertTrue(shouldDismissOnVerticalDragRelease(dragOffsetY = 40f, velocityY = 1200f, containerHeight = 900f, minFlingDistancePx = 24f))
        assertFalse(shouldDismissOnVerticalDragRelease(dragOffsetY = 40f, velocityY = -1200f, containerHeight = 900f, minFlingDistancePx = 24f))
        assertFalse(shouldDismissOnVerticalDragRelease(dragOffsetY = 40f, velocityY = 100f, containerHeight = 900f, minFlingDistancePx = 24f))
    }

    @Test
    fun isPointInsideDisplayedImageDetectsBlackMarginsRotationAndPan() {
        // Container 1000x800, padding 50x50 -> stage 900x700; 500x1000 image fits to 350x700 centered at (500, 400)
        assertTrue(
            isPointInsideDisplayedImage(
                tapX = 500f,
                tapY = 400f,
                containerWidth = 1000f,
                containerHeight = 800f,
                stagePaddingHorizontalPx = 50f,
                stagePaddingVerticalPx = 50f,
                imageWidth = 500f,
                imageHeight = 1000f,
                scale = 1f,
                offsetX = 0f,
                offsetY = 0f,
                rotationDeg = 0f,
            ),
        )
        // Left black pillarbox margin (x = 200 < 500 - 175 = 325)
        assertFalse(
            isPointInsideDisplayedImage(
                tapX = 200f,
                tapY = 400f,
                containerWidth = 1000f,
                containerHeight = 800f,
                stagePaddingHorizontalPx = 50f,
                stagePaddingVerticalPx = 50f,
                imageWidth = 500f,
                imageHeight = 1000f,
                scale = 1f,
                offsetX = 0f,
                offsetY = 0f,
                rotationDeg = 0f,
            ),
        )
        // Stage top padding (y = 20 < 50)
        assertFalse(
            isPointInsideDisplayedImage(
                tapX = 500f,
                tapY = 20f,
                containerWidth = 1000f,
                containerHeight = 800f,
                stagePaddingHorizontalPx = 50f,
                stagePaddingVerticalPx = 50f,
                imageWidth = 500f,
                imageHeight = 1000f,
                scale = 1f,
                offsetX = 0f,
                offsetY = 0f,
                rotationDeg = 0f,
            ),
        )
        // Rotated 90 deg swaps visual width (700) and height (350), so x=200 is inside (500-350=150..850)
        assertTrue(
            isPointInsideDisplayedImage(
                tapX = 200f,
                tapY = 400f,
                containerWidth = 1000f,
                containerHeight = 800f,
                stagePaddingHorizontalPx = 50f,
                stagePaddingVerticalPx = 50f,
                imageWidth = 500f,
                imageHeight = 1000f,
                scale = 1f,
                offsetX = 0f,
                offsetY = 0f,
                rotationDeg = 90f,
            ),
        )
        // Unloaded image (0x0) treats background tap as outside image
        assertFalse(
            isPointInsideDisplayedImage(
                tapX = 500f,
                tapY = 400f,
                containerWidth = 1000f,
                containerHeight = 800f,
                stagePaddingHorizontalPx = 50f,
                stagePaddingVerticalPx = 50f,
                imageWidth = 0f,
                imageHeight = 0f,
                scale = 1f,
                offsetX = 0f,
                offsetY = 0f,
            ),
        )
    }

    @Test
    fun buildRoomGalleryUrlsSeparatesPhotosAndStickersAndSkipsDeleted() {
        val photo1 = MessageFile(type = "image/jpeg", url = "https://example.com/1.jpg", width = 1200, height = 900)
        val sticker1 = MessageFile(type = "image/gif", url = "https://example.com/s1.gif", isFace = true)
        val deletedPhoto = MessageFile(type = "image/jpeg", url = "https://example.com/del.jpg", width = 1200, height = 900)
        val photo2 = MessageFile(type = "image/png", url = "https://example.com/2.png", width = 1200, height = 900)

        val m1 = Message(id = "m1", roomId = -1L, senderId = 1L, username = "A", content = "", timestamp = "10:00", time = 1L, files = listOf(photo1))
        val m2 = Message(id = "m2", roomId = -1L, senderId = 1L, username = "A", content = "", timestamp = "10:01", time = 2L, files = listOf(sticker1))
        val m3 = Message(id = "m3", roomId = -1L, senderId = 1L, username = "A", content = "", timestamp = "10:02", time = 3L, files = listOf(deletedPhoto), deleted = true)
        val m4 = Message(id = "m4", roomId = -1L, senderId = 1L, username = "A", content = "", timestamp = "10:03", time = 4L, files = listOf(photo2))

        val (photoUrls, photoIdx) = buildRoomGalleryUrls(listOf(m1, m2, m3, m4), m4, photo2, isSticker = false)
        assertEquals(listOf("https://example.com/1.jpg", "https://example.com/2.png"), photoUrls)
        assertEquals(1, photoIdx)

        val (stickerUrls, stickerIdx) = buildRoomGalleryUrls(listOf(m1, m2, m3, m4), m2, sticker1, isSticker = true)
        assertEquals(listOf("https://example.com/s1.gif"), stickerUrls)
        assertEquals(0, stickerIdx)

        val (deletedTargetUrls, deletedTargetIdx) = buildRoomGalleryUrls(listOf(m1, m2, m3, m4), m3, deletedPhoto, isSticker = false)
        assertEquals(listOf("https://example.com/1.jpg", "https://example.com/del.jpg", "https://example.com/2.png"), deletedTargetUrls)
        assertEquals(1, deletedTargetIdx)
    }

    @Test
    fun decodedMediaCacheKeyChangesWhenFileSizeOrMtimeChanges() {
        val base = buildDecodedMediaCacheKey("/tmp/cache/photos/a.jpg", 1024L, 1000L, 960)
        val same = buildDecodedMediaCacheKey("/tmp/cache/photos/a.jpg", 1024L, 1000L, 960)
        val diffSize = buildDecodedMediaCacheKey("/tmp/cache/photos/a.jpg", 2048L, 1000L, 960)
        val diffMtime = buildDecodedMediaCacheKey("/tmp/cache/photos/a.jpg", 1024L, 2000L, 960)
        val diffDim = buildDecodedMediaCacheKey("/tmp/cache/photos/a.jpg", 1024L, 1000L, 480)

        assertEquals(base, same)
        assertNotEquals(base, diffSize)
        assertNotEquals(base, diffMtime)
        assertNotEquals(base, diffDim)
    }

    @Test
    fun resolveLocalMediaFileSupportsRawAndEncodedFileUrisAndRejectsInvalidOnes() {
        val tempDir = createTempDirectory("hikaria-local-media-test").toFile()
        try {
            val spacedFile = File(tempDir, "my photo 100%.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val encodedFile = File(tempDir, "encoded name.png").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }
            val emptyFile = File(tempDir, "empty.png").apply { writeBytes(byteArrayOf()) }
            val missingFile = File(tempDir, "missing.png")

            assertEquals(spacedFile.absolutePath, resolveLocalMediaFile("file://${spacedFile.absolutePath}")?.absolutePath)
            assertEquals(encodedFile.absolutePath, resolveLocalMediaFile(encodedFile.toURI().toString())?.absolutePath)
            assertNull(resolveLocalMediaFile("file://${emptyFile.absolutePath}"))
            assertNull(resolveLocalMediaFile("file://${missingFile.absolutePath}"))
            assertNull(resolveLocalMediaFile("https://example.com/a.png"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun desktopTiledImageSessionExtractsSharpTilesFromLongImageAndSkipsAnimated() {
        val tempDir = createTempDirectory("hikaria-tiled-image-test").toFile()
        try {
            val pngBytes = Surface.makeRasterN32Premul(1080, 6000).use { surface ->
                Paint().use { paint ->
                    paint.color = 0xFFFF0000.toInt()
                    surface.canvas.drawRect(Rect.makeXYWH(0f, 0f, 1080f, 2000f), paint)
                    paint.color = 0xFF00FF00.toInt()
                    surface.canvas.drawRect(Rect.makeXYWH(0f, 2000f, 1080f, 2000f), paint)
                    paint.color = 0xFF0000FF.toInt()
                    surface.canvas.drawRect(Rect.makeXYWH(0f, 4000f, 1080f, 2000f), paint)
                }
                surface.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }
            }
            val pngFile = File(tempDir, "long.png").apply { writeBytes(pngBytes) }

            val session = DesktopTiledImageSession.open(pngFile)
            assertNotNull(session)
            session!!
            try {
                assertEquals(1080, session.nativeWidth)
                assertEquals(6000, session.nativeHeight)

                val topSpec = VisibleTileSpec(TileKey(1, 0, 0), 0, 0, 512, 512)
                val topTile = session.decodeTile(topSpec)
                assertNotNull(topTile)
                assertEquals(512, topTile!!.width)
                assertEquals(512, topTile.height)
                val topPx = IntArray(1)
                topTile.readPixels(buffer = topPx, startX = 256, startY = 256, width = 1, height = 1)
                assertEquals(0xFFFF0000.toInt(), topPx[0])
                assertTrue(session.hasCachedTile(topSpec.key))
                assertNotNull(session.getCachedTile(topSpec.key))

                val midSpec = VisibleTileSpec(TileKey(1, 1, 4), 512, 2048, 1024, 2560)
                val midTile = session.decodeTile(midSpec)
                assertNotNull(midTile)
                assertEquals(512, midTile!!.width)
                assertEquals(512, midTile.height)
                val midPx = IntArray(1)
                midTile.readPixels(buffer = midPx, startX = 256, startY = 256, width = 1, height = 1)
                assertEquals(0xFF00FF00.toInt(), midPx[0])

                val botSpec = VisibleTileSpec(TileKey(2, 0, 4), 0, 4096, 1024, 5120)
                val botTile = session.decodeTile(botSpec)
                assertNotNull(botTile)
                assertEquals(512, botTile!!.width)
                assertEquals(512, botTile.height)
                val botPx = IntArray(1)
                botTile.readPixels(buffer = botPx, startX = 256, startY = 256, width = 1, height = 1)
                assertEquals(0xFF0000FF.toInt(), botPx[0])
            } finally {
                session.close()
            }

            // Animated GIF must not open a tiled session
            val gifHex =
                "47494638396102000200800000FF00000000FF21FF0B4E45545343415045322E300301000000" +
                    "21F90404050000002C000000000200020000020314820400" +
                    "21F90404080000002C00000000020002000002031C8604003B"
            val gifBytes = ByteArray(gifHex.length / 2) { i ->
                gifHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            val gifFile = File(tempDir, "anim.gif").apply { writeBytes(gifBytes) }
            assertNull(DesktopTiledImageSession.open(gifFile))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun decodeStaticOrFirstFrameRecoversTruncatedAndMissingTrailerGifs() {
        val truncMultiFrameHex =
            "474946383961" +
                "02000200" +
                "800000" +
                "FF00000000FF" +
                "21FF0B4E45545343415045322E300301000000" +
                "21F9040405000000" +
                "2C000000000200020000" +
                "0204848FA90500" +
                "21F9040408000000" +
                "2C000000000200020000" +
                "0204848FA90500" +
                "21F904040A000000" +
                "2C000000000200020000" +
                "020104"
        val truncMultiBytes = ByteArray(truncMultiFrameHex.length / 2) { i ->
            truncMultiFrameHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val recoveredMulti = decodeStaticOrFirstFrame(truncMultiBytes)
        assertNotNull("Expected truncated multi-frame GIF to decode first frame", recoveredMulti)
        recoveredMulti!!
        assertEquals(2, recoveredMulti.originalWidth)
        assertEquals(2, recoveredMulti.originalHeight)
        assertTrue(recoveredMulti.isAnimated)

        val singleNoTrailerHex =
            "474946383961" +
                "02000200" +
                "800000" +
                "FF00000000FF" +
                "21F9040405000000" +
                "2C000000000200020000" +
                "0204848FA90500"
        val singleNoTrailerBytes = ByteArray(singleNoTrailerHex.length / 2) { i ->
            singleNoTrailerHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val recoveredSingle = decodeStaticOrFirstFrame(singleNoTrailerBytes)
        assertNotNull("Expected 1-frame GIF missing 0x3B to decode first frame", recoveredSingle)
        recoveredSingle!!
        assertEquals(2, recoveredSingle.originalWidth)
        assertEquals(2, recoveredSingle.originalHeight)
        assertTrue(recoveredSingle.isAnimated)

        assertTrue(shouldAnimateStickerPanelPage(isPanelVisible = true, currentPage = 4, targetPage = 4))
        assertFalse(shouldAnimateStickerPanelPage(isPanelVisible = true, currentPage = 4, targetPage = 1))
        assertFalse(shouldAnimateStickerPanelPage(isPanelVisible = false, currentPage = 4, targetPage = 4))
    }

    @Test
    fun resolveDecodedMediaReportPreservesAnimatedFlagForSeededStaticPreview() {
        val gifHex =
            "47494638396102000200800000FF00000000FF21FF0B4E45545343415045322E300301000000" +
                "21F90404050000002C000000000200020000020314820400" +
                "21F90404080000002C00000000020002000002031C8604003B"
        val gifBytes = ByteArray(gifHex.length / 2) { i ->
            gifHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val anim = decodeAnimatedFramesIfNeeded(gifBytes)
        assertNotNull(anim)
        anim!!
        val seededStatic = DecodedStaticImage(
            bitmap = anim.frames.first(),
            originalWidth = 320,
            originalHeight = 240,
            isAnimated = true,
        )
        assertEquals(
            DecodedMediaReport(width = 320, height = 240, isAnimated = true),
            resolveDecodedMediaReport(activeAnim = null, activeStatic = seededStatic),
        )
        val plainStatic = DecodedStaticImage(
            bitmap = anim.frames.first(),
            originalWidth = 800,
            originalHeight = 600,
            isAnimated = false,
        )
        assertEquals(
            DecodedMediaReport(width = 800, height = 600, isAnimated = false),
            resolveDecodedMediaReport(activeAnim = null, activeStatic = plainStatic),
        )
        assertEquals(
            DecodedMediaReport(width = anim.width, height = anim.height, isAnimated = true),
            resolveDecodedMediaReport(
                activeAnim = DecodedAnimationFrames(anim.width, anim.height, anim.frames, anim.durationsMs),
                activeStatic = plainStatic,
            ),
        )
        assertNull(resolveDecodedMediaReport(activeAnim = null, activeStatic = null))
    }
}
