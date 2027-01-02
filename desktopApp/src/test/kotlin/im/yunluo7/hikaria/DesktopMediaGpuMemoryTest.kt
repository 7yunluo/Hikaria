// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.platform.DesktopVideoEngine
import im.yunluo7.hikaria.platform.DesktopVideoPlaybackSession
import im.yunluo7.hikaria.platform.DesktopVideoPosterManager
import im.yunluo7.hikaria.platform.LocalWindowHibernating
import im.yunluo7.hikaria.platform.VideoFrameRingBuffer
import im.yunluo7.hikaria.platform.VideoSeekCoalescer
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.protocol.MentionDisplayLookup
import im.yunluo7.hikaria.ui.chat.STICKER_PANEL_IDLE_UNMOUNT_MS
import im.yunluo7.hikaria.ui.chat.STICKER_PANEL_PREWARM_FACE_COUNT
import im.yunluo7.hikaria.ui.chat.buildInlineAnnotatedStringCached
import im.yunluo7.hikaria.ui.chat.computeViewerBaseMaxDimensionPx
import im.yunluo7.hikaria.ui.chat.markdownAnnotatedCacheSizeForTest
import im.yunluo7.hikaria.ui.chat.markdownBlocksCacheSizeForTest
import im.yunluo7.hikaria.ui.chat.parseAndProcessMarkdownBlocksCached
import im.yunluo7.hikaria.ui.chat.resolveQqFaceCellTargetSizePx
import im.yunluo7.hikaria.ui.chat.trimMarkdownUiCaches
import im.yunluo7.hikaria.ui.components.WALLPAPER_COVER_MAX_DIM_PX
import im.yunluo7.hikaria.ui.components.blurImageBitmapOnce
import im.yunluo7.hikaria.ui.components.computePreBlurTargetSize
import im.yunluo7.hikaria.ui.components.computeWallpaperBlurSigmaForContainerPx
import im.yunluo7.hikaria.ui.components.computeWallpaperBlurSigmaPx
import im.yunluo7.hikaria.ui.components.computeWallpaperDecodeMaxDimensionPx
import im.yunluo7.hikaria.ui.liquid.CachedCombinedRegionBackdrop
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.LocalBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalPreBlurredPanelSnapshot
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.PopupWindowAlignedBackdrop
import im.yunluo7.hikaria.ui.liquid.SinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.StaticPanelWallpaperSnapshot
import im.yunluo7.hikaria.ui.liquid.convertBlurRadiusToSigma
import im.yunluo7.hikaria.ui.liquid.liquidChatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.liuliBackdropBlur
import im.yunluo7.hikaria.ui.liquid.rememberSinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.singlePassLayerBackdrop
import im.yunluo7.hikaria.ui.media.ANIMATED_FRAMES_CACHE_MAX_BYTES
import im.yunluo7.hikaria.ui.media.ByteBudgetLruCache
import im.yunluo7.hikaria.ui.media.DesktopAnimatedEmojiView
import im.yunluo7.hikaria.ui.media.DesktopAnimatedMediaStream
import im.yunluo7.hikaria.ui.media.DesktopMediaDecodeClock
import im.yunluo7.hikaria.ui.media.DesktopSuperEmojiView
import im.yunluo7.hikaria.ui.media.DesktopTiledImageSession
import im.yunluo7.hikaria.ui.media.MAX_DESKTOP_RASTER_PIXELS
import im.yunluo7.hikaria.ui.media.MAX_DESKTOP_TILE_CACHE_BYTES
import im.yunluo7.hikaria.ui.media.MAX_IDLE_SKOTTIE_ANIMATIONS
import im.yunluo7.hikaria.ui.media.MODERATE_TRIM_IDLE_SKOTTIE_ANIMATIONS
import im.yunluo7.hikaria.ui.media.STATIC_BITMAP_CACHE_MAX_BYTES
import im.yunluo7.hikaria.ui.media.STREAMING_ANIMATION_SAMPLING_MODE
import im.yunluo7.hikaria.ui.media.SkottieAnimationPool
import im.yunluo7.hikaria.ui.media.StreamingDisplayRingBuffer
import im.yunluo7.hikaria.ui.media.TINY_STATIC_PRESERVE_MAX_BYTES
import im.yunluo7.hikaria.ui.media.TileKey
import im.yunluo7.hikaria.ui.media.VisibleTileSpec
import im.yunluo7.hikaria.ui.media.animatedStreamDispatcher
import im.yunluo7.hikaria.ui.media.decodeAnimatedFramesIfNeeded
import im.yunluo7.hikaria.ui.media.loadBundledAnimatedEmojiJsonBytes
import im.yunluo7.hikaria.ui.media.loadBundledLottieJsonBytes
import im.yunluo7.hikaria.ui.media.loadBundledQqFaceBitmap
import im.yunluo7.hikaria.ui.media.peekBundledQqFaceBitmap
import im.yunluo7.hikaria.ui.media.prewarmBundledQqFaceBitmaps
import im.yunluo7.hikaria.ui.media.pruneDataUriImageCacheDir
import im.yunluo7.hikaria.ui.media.quantizeDecodeDimensionPx
import im.yunluo7.hikaria.ui.media.quantizeQqFaceDimensionPx
import im.yunluo7.hikaria.ui.media.selectAnimationScaleSamplingMode
import im.yunluo7.hikaria.ui.media.staticDecodeDispatcher
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.HikariaDesktopTheme
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.CRC32
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

class DesktopMediaGpuMemoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        SkottieAnimationPool.clear()
    }

    private fun readSkiaImagePixel(image: SkiaImage, x: Int, y: Int): Int {
        val bmp = Bitmap()
        try {
            bmp.allocPixels(ImageInfo.makeN32Premul(image.width, image.height))
            check(image.readPixels(bmp, 0, 0)) { "Failed to read SkiaImage pixels" }
            return bmp.getColor(x, y)
        } finally {
            bmp.close()
        }
    }

    private fun buildThreeFrameApngWithPreviousAndBackgroundDispose(): ByteArray {
        fun solidPng(w: Int, h: Int, argb: Int): ByteArray =
            Surface.makeRasterN32Premul(w, h).use { s ->
                s.canvas.clear(argb)
                s.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }
            }

        fun extractIhdrAndIdats(png: ByteArray): Pair<ByteArray, List<ByteArray>> {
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

        fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
            val t = type.toByteArray(Charsets.US_ASCII)
            val len = data.size
            out.write((len ushr 24) and 0xFF)
            out.write((len ushr 16) and 0xFF)
            out.write((len ushr 8) and 0xFF)
            out.write(len and 0xFF)
            out.write(t)
            out.write(data)
            val crc = CRC32().apply {
                update(t)
                update(data)
            }.value.toInt()
            out.write((crc ushr 24) and 0xFF)
            out.write((crc ushr 16) and 0xFF)
            out.write((crc ushr 8) and 0xFF)
            out.write(crc and 0xFF)
        }

        fun fctl(
            seq: Int,
            w: Int,
            h: Int,
            x: Int,
            y: Int,
            delayNum: Int,
            disposeOp: Int,
            blendOp: Int,
        ): ByteArray = byteArrayOf(
            ((seq ushr 24) and 0xFF).toByte(), ((seq ushr 16) and 0xFF).toByte(), ((seq ushr 8) and 0xFF).toByte(), (seq and 0xFF).toByte(),
            ((w ushr 24) and 0xFF).toByte(), ((w ushr 16) and 0xFF).toByte(), ((w ushr 8) and 0xFF).toByte(), (w and 0xFF).toByte(),
            ((h ushr 24) and 0xFF).toByte(), ((h ushr 16) and 0xFF).toByte(), ((h ushr 8) and 0xFF).toByte(), (h and 0xFF).toByte(),
            ((x ushr 24) and 0xFF).toByte(), ((x ushr 16) and 0xFF).toByte(), ((x ushr 8) and 0xFF).toByte(), (x and 0xFF).toByte(),
            ((y ushr 24) and 0xFF).toByte(), ((y ushr 16) and 0xFF).toByte(), ((y ushr 8) and 0xFF).toByte(), (y and 0xFF).toByte(),
            0, delayNum.toByte(),
            0, 100,
            disposeOp.toByte(),
            blendOp.toByte(),
        )

        // Frame 0: 4x4 red, dispose=NONE, blend=SOURCE
        val f0 = solidPng(4, 4, 0xFFFF0000.toInt())
        // Frame 1: 2x2 green at (0,0), dispose=PREVIOUS (must restore red for frame 2!), blend=OVER
        val f1 = solidPng(2, 2, 0xFF00FF00.toInt())
        // Frame 2: 2x2 blue at (2,2), dispose=BACKGROUND, blend=SOURCE
        val f2 = solidPng(2, 2, 0xFF0000FF.toInt())

        val (ihdr, idats0) = extractIhdrAndIdats(f0)
        val (_, idats1) = extractIhdrAndIdats(f1)
        val (_, idats2) = extractIhdrAndIdats(f2)

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        writeChunk(out, "IHDR", ihdr)
        writeChunk(out, "acTL", byteArrayOf(0, 0, 0, 3, 0, 0, 0, 0))
        writeChunk(out, "fcTL", fctl(seq = 0, w = 4, h = 4, x = 0, y = 0, delayNum = 5, disposeOp = 0, blendOp = 0))
        idats0.forEach { writeChunk(out, "IDAT", it) }

        writeChunk(out, "fcTL", fctl(seq = 1, w = 2, h = 2, x = 0, y = 0, delayNum = 7, disposeOp = 2, blendOp = 1))
        val fdat1 = ByteArray(4 + idats1.first().size).apply {
            this[3] = 2
            System.arraycopy(idats1.first(), 0, this, 4, idats1.first().size)
        }
        writeChunk(out, "fdAT", fdat1)

        writeChunk(out, "fcTL", fctl(seq = 3, w = 2, h = 2, x = 2, y = 2, delayNum = 9, disposeOp = 1, blendOp = 0))
        val fdat2 = ByteArray(4 + idats2.first().size).apply {
            this[3] = 4
            System.arraycopy(idats2.first(), 0, this, 4, idats2.first().size)
        }
        writeChunk(out, "fdAT", fdat2)

        writeChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    @Test
    fun streamingApngMatchesEagerFramesAcrossDisposeOpsAndTwoLoopRingBuffer() {
        val apng = buildThreeFrameApngWithPreviousAndBackgroundDispose()
        val eager = decodeAnimatedFramesIfNeeded(apng)
        assertNotNull("Expected eager APNG decode to succeed", eager)
        eager!!
        assertEquals(3, eager.frames.size)
        assertEquals(listOf(50L, 70L, 90L), eager.durationsMs)

        val stream = DesktopAnimatedMediaStream.open(apng, maxFrames = 90, maxDimensionPx = 480)
        assertNotNull("Expected streaming APNG to open cleanly", stream)
        stream!!
        val ring = StreamingDisplayRingBuffer()
        try {
            assertEquals(4, stream.originalWidth)
            assertEquals(4, stream.originalHeight)
            assertEquals(3, stream.frameCount)
            assertEquals(listOf(50L, 70L, 90L), stream.durationsMs.toList())

            var totalPushed = 0L
            // Run 2 complete animation cycles to verify loop wraparound and 2-frame slot disposal.
            for (cycle in 0 until 2) {
                for (i in 0 until 3) {
                    val decoded = stream.decodeFrame(i)
                    assertNotNull("Expected APNG frame $i (cycle $cycle)", decoded)
                    decoded!!
                    assertEquals(eager.durationsMs[i], decoded.delayMs)

                    // Verify pixel-for-pixel parity with eager APNG decode at all 4 quadrants.
                    val eagerBmp = eager.frames[i].asSkiaBitmap()
                    for ((px, py) in listOf(0 to 0, 3 to 0, 0 to 3, 3 to 3)) {
                        assertEquals(
                            "APNG pixel mismatch at frame=$i cycle=$cycle ($px,$py)",
                            eagerBmp.getColor(px, py),
                            readSkiaImagePixel(decoded.image, px, py),
                        )
                    }

                    // Specifically assert frame 2 saw frame 1's PREVIOUS restore at (0,0) -> red!
                    if (i == 2) {
                        assertEquals(0xFFFF0000.toInt(), readSkiaImagePixel(decoded.image, 0, 0))
                        assertEquals(0xFF0000FF.toInt(), readSkiaImagePixel(decoded.image, 3, 3))
                    }

                    ring.swapOnUiThread(decoded.image)
                    totalPushed += 1L
                    assertTrue(
                        "2-frame display ring must hold <= 2 live slots, had ${ring.liveSlotCount()}",
                        ring.liveSlotCount() <= 2,
                    )
                }
            }

            // Ring holds 2 slots, so (totalPushed - 2) frames must already be closed.
            assertEquals(totalPushed - 2L, ring.closedCount)
            ring.clearOnUiThread()
            assertEquals(0, ring.liveSlotCount())
            assertEquals(totalPushed, ring.closedCount)
        } finally {
            ring.clearOnUiThread()
            stream.close()
        }

        // Idempotent close and safe null return after close
        assertTrue(stream.isClosed)
        stream.close()
        assertNull(stream.decodeFrame(0))
    }

    @Test
    fun streamingGifMatchesEagerFramesPreservesPreviousSlotPixelsAndHandlesTruncation() {
        // 3-frame OPAQUE -> transparent delta GIF
        val gifHex =
            "474946383961" +
                "02000200" +
                "800000" +
                "FF0000" +
                "0000FF" +
                "21F9040405000000" +
                "2C000000000200020000" +
                "020314820400" +
                "21F9040408000000" +
                "2C000000000200020000" +
                "02031C860400" +
                "3B"
        val gifBytes = ByteArray(gifHex.length / 2) { i ->
            gifHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val eager = decodeAnimatedFramesIfNeeded(gifBytes)!!
        val stream = DesktopAnimatedMediaStream.open(gifBytes)!!
        try {
            val frame0 = stream.decodeFrame(0)!!
            val frame1 = stream.decodeFrame(1)!!
            try {
                // Verify frame0's immutable SkiaImage pixels were NOT mutated when frame1 decoded into workBmp!
                assertEquals(
                    "Frame 0 image must stay immutable after frame 1 decodes",
                    eager.frames[0].asSkiaBitmap().getColor(0, 0),
                    readSkiaImagePixel(frame0.image, 0, 0),
                )
                assertEquals(
                    "Frame 1 image must match eager decode",
                    eager.frames[1].asSkiaBitmap().getColor(0, 0),
                    readSkiaImagePixel(frame1.image, 0, 0),
                )
                assertEquals(50L, frame0.delayMs)
                assertEquals(80L, frame1.delayMs)
            } finally {
                frame0.image.close()
                frame1.image.close()
            }
        } finally {
            stream.close()
        }
    }

    @Test
    fun videoFrameRingBufferCapsLiveSlotsClosesNMinus2AndClearsOnRelease() {
        val (_, colorType) = DesktopVideoEngine.resolveNativeVideoPixelFormat()
        val width = 8
        val height = 8
        val rowBytes = width * 4
        val info = ImageInfo(width, height, colorType, ColorAlphaType.OPAQUE)

        fun makeSolidVideoFrame(r: Int, g: Int, b: Int): SkiaImage {
            val pixels = ByteArray(width * height * 4)
            for (i in 0 until width * height) {
                val base = i * 4
                if (colorType == ColorType.RGBA_8888) {
                    pixels[base] = r.toByte()
                    pixels[base + 1] = g.toByte()
                    pixels[base + 2] = b.toByte()
                    pixels[base + 3] = 0xFF.toByte()
                } else {
                    pixels[base] = b.toByte()
                    pixels[base + 1] = g.toByte()
                    pixels[base + 2] = r.toByte()
                    pixels[base + 3] = 0xFF.toByte()
                }
            }
            val img = DesktopVideoEngine.createFrameSkiaImage(info, pixels, rowBytes)
            // Mutate source buffer immediately to prove raster SkiaImage owns an independent copy.
            pixels.fill(0)
            return img
        }

        // 1) Active UI draw path: 2-slot lag ring closes frame N-2 strictly on UI draw swap.
        val ring = VideoFrameRingBuffer()
        Surface.makeRasterN32Premul(width, height).use { surface ->
            val outBmp = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(width, height)) }
            try {
                for (i in 0 until 25) {
                    val r = (i * 10) and 0xFF
                    val frame = makeSolidVideoFrame(r = r, g = 0x40, b = 0x80)
                    assertTrue(ring.publishFromDecoder(frame))
                    assertTrue(ring.drawCurrentOnUiThread(surface.canvas, width.toFloat(), height.toFloat()))
                    assertTrue(
                        "Active UI draw ring must cap live slots at <= 2 (was ${ring.liveSlotCount()})",
                        ring.liveSlotCount() <= 2,
                    )
                    surface.readPixels(outBmp, 0, 0)
                    val expectedArgb = (0xFF shl 24) or (r shl 16) or (0x40 shl 8) or 0x80
                    assertEquals(expectedArgb, outBmp.getColor(4, 4))
                }
                assertEquals(23L, ring.closedFrameCount())
            } finally {
                outBmp.close()
            }
        }
        ring.release()
        assertEquals(0, ring.liveSlotCount())
        assertEquals(25L, ring.closedFrameCount())
        assertNull(ring.peekLatest())

        // Late frame arriving after release() must be rejected and immediately closed.
        val lateFrame = makeSolidVideoFrame(0x11, 0x22, 0x33)
        assertFalse(ring.publishFromDecoder(lateFrame))
        assertTrue(lateFrame.isClosed)
        assertEquals(26L, ring.closedFrameCount())

        // 2) Headless / UI-stalled path: unconsumed frames are closed immediately on overwrite.
        val headlessRing = VideoFrameRingBuffer()
        for (i in 0 until 20) {
            assertTrue(headlessRing.publishFromDecoder(makeSolidVideoFrame(i, 0x10, 0x20)))
            assertEquals("Headless ring should retain strictly 1 latest frame", 1, headlessRing.liveSlotCount())
        }
        assertEquals(19L, headlessRing.closedFrameCount())
        headlessRing.release()
        assertEquals(0, headlessRing.liveSlotCount())
        assertEquals(20L, headlessRing.closedFrameCount())
    }

    @Test
    fun hidpiSizingBucketsPreservePhysicalResolutionAcrossDensities() {
        val allowedFaceBuckets = setOf(32, 48, 64, 96, 128)
        for (dp in listOf(16f, 18f, 20f, 28f, 36f, 48f, 88f)) {
            for (density in listOf(1.0f, 1.25f, 1.5f, 2.0f, 3.0f)) {
                val bucket = quantizeQqFaceDimensionPx(dp, density)
                assertTrue("Unexpected QQ face bucket $bucket", bucket in allowedFaceBuckets)
                val required = ceil((dp * density).toDouble()).toInt().coerceAtMost(128)
                assertTrue(
                    "Bucket $bucket must be >= physical px $required for ${dp}dp @ ${density}x",
                    bucket >= required,
                )
            }
        }
        assertEquals(32, quantizeQqFaceDimensionPx(16f, 1.0f))
        assertEquals(32, quantizeQqFaceDimensionPx(16f, 2.0f))
        assertEquals(48, quantizeQqFaceDimensionPx(16f, 3.0f))
        assertEquals(96, quantizeQqFaceDimensionPx(88f, 1.0f))
        assertEquals(128, quantizeQqFaceDimensionPx(88f, 2.0f))

        // Verify actual bundled QQ face decodes cleanly at both quantized 32px and full 128px.
        val smallFace = loadBundledQqFaceBitmap(14, targetSizePx = 32)
        val fullFace = loadBundledQqFaceBitmap(14, targetSizePx = 128)
        assertNotNull(smallFace)
        assertNotNull(fullFace)
        assertEquals(32, smallFace!!.width)
        assertEquals(32, smallFace.height)
        assertEquals(128, fullFace!!.width)
        assertEquals(128, fullFace.height)

        // Wallpaper decode preserves cover-crop 2560px headroom and fits physical edge when fitCover = false
        assertEquals(WALLPAPER_COVER_MAX_DIM_PX, computeWallpaperDecodeMaxDimensionPx(1920, 1080, 1.0, 1.0, fitCover = true))
        assertEquals(1920, computeWallpaperDecodeMaxDimensionPx(1920, 1080, 1.0, 1.0, fitCover = false))
        assertEquals(1366, computeWallpaperDecodeMaxDimensionPx(1366, 768, 1.0, 1.0, fitCover = false))
        assertEquals(1280, computeWallpaperDecodeMaxDimensionPx(1024, 768, 1.0, 1.0, fitCover = false))
        assertEquals(2560, computeWallpaperDecodeMaxDimensionPx(1440, 900, 2.0, 2.0, fitCover = false))
        assertEquals(2560, computeWallpaperDecodeMaxDimensionPx(3840, 2160, 1.0, 1.0, fitCover = false))

        // Pre-blur wallpaper preserves full 1280 / 1280x800 resolution across all blur levels (no 640px banding)
        assertEquals(4 to 4, computePreBlurTargetSize(ChatWallpaperType.SOLID, 0, 0, 24f))
        assertEquals(1280 to 800, computePreBlurTargetSize(ChatWallpaperType.GRADIENT, 0, 0, 18f))
        assertEquals(1280 to 800, computePreBlurTargetSize(ChatWallpaperType.GRADIENT, 0, 0, 8f))
        assertEquals(1280 to 720, computePreBlurTargetSize(ChatWallpaperType.IMAGE, 1920, 1080, 18f))
        assertEquals(1280 to 720, computePreBlurTargetSize(ChatWallpaperType.IMAGE, 1920, 1080, 8f))

        // ImageViewer baseMaxDimensionPx keeps full 2560 when original is ready for razor-sharp 1x->1.8x zoom
        assertEquals(1280, computeViewerBaseMaxDimensionPx(false, 2560, 1440, 1.0f))
        assertEquals(2560, computeViewerBaseMaxDimensionPx(true, 1280, 720, 1.0f))
        assertEquals(2560, computeViewerBaseMaxDimensionPx(true, 1920, 1080, 1.0f))
        assertEquals(2560, computeViewerBaseMaxDimensionPx(true, 2880, 1800, 2.0f))

        // Calendar ContentScale.Crop cell keeps short-edge headroom across 16:9 and 9:20 photos
        assertEquals(96, quantizeDecodeDimensionPx(96f, 1.0f, minPx = 96, maxPx = 192))
        assertEquals(192, quantizeDecodeDimensionPx(96f, 1.5f, minPx = 96, maxPx = 192))
        assertEquals(192, quantizeDecodeDimensionPx(96f, 2.0f, minPx = 96, maxPx = 192))

        // Offline wallpaper blur sigma scales consistently with density and bitmap-to-display ratio
        val sigma1xPreview = computeWallpaperBlurSigmaPx(
            blurDp = 12f,
            density = 1.0f,
            bitmapMaxEdgePx = 480,
            renderedMaxEdgePx = 480f,
        )
        val sigma2xPreview = computeWallpaperBlurSigmaPx(
            blurDp = 12f,
            density = 2.0f,
            bitmapMaxEdgePx = 960,
            renderedMaxEdgePx = 960f,
        )
        val sigmaSmallSrcOn2x = computeWallpaperBlurSigmaPx(
            blurDp = 12f,
            density = 2.0f,
            bitmapMaxEdgePx = 480,
            renderedMaxEdgePx = 960f,
        )
        // Relative blur (sigma / bitmapWidth) stays consistent across 1x, 2x, and downscaled bitmaps
        assertEquals(sigma1xPreview / 480f, sigma2xPreview / 960f, 0.002f)
        assertEquals(sigma2xPreview / 960f, sigmaSmallSrcOn2x / 480f, 0.001f)
        assertEquals(0f, computeWallpaperBlurSigmaPx(0.2f, 1.0f, 480, 480f), 0.0001f)
    }

    @Test
    fun singlePassLayerBackdropClearsRecordedContentOnDisableAndHibernation() {
        var backdropEnabled by mutableStateOf(true)
        var hibernating by mutableStateOf(false)
        var capturedBackdrop: SinglePassLayerBackdrop? = null

        val scene = ImageComposeScene(
            width = 320,
            height = 200,
            density = Density(1f),
        ) {
            CompositionLocalProvider(LocalWindowHibernating provides hibernating) {
                HikariaDesktopTheme(
                    themeMode = ThemeMode.DARK,
                    liquidGlassEnabled = true,
                    wallpaper = ChatWallpaper(type = ChatWallpaperType.SOLID, primaryColor = 0xFF1A2B3C.toInt()),
                    glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.FROSTED),
                ) {
                    val backdrop = rememberSinglePassLayerBackdrop()
                    capturedBackdrop = backdrop
                    CompositionLocalProvider(LocalRootBackdrop provides backdrop) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .singlePassLayerBackdrop(
                                        backdrop = backdrop,
                                        enabledProvider = { backdropEnabled },
                                    )
                                    .background(Color(0xFF1F2D3D)),
                            )
                            GlassPanel(
                                role = GlassPanelRole.CAPSULE,
                                modifier = Modifier.size(120.dp, 40.dp),
                            ) {}
                        }
                    }
                }
            }
        }
        try {
            scene.render(0L)
            val bd = capturedBackdrop!!
            assertTrue("Expected backdrop to record when enabled", bd.hasRecordedOnce)
            val clearsBeforeDisable = bd.clearRecordCount

            // Simulates closing a right-click popup (enabled: true -> false)
            backdropEnabled = false
            scene.render(16_000_000L)
            assertFalse("Expected backdrop RenderNode to clear when disabled", bd.hasRecordedOnce)
            assertTrue("Expected clearRecordCount to increment on disable", bd.clearRecordCount > clearsBeforeDisable)

            // Re-enable cleanly
            backdropEnabled = true
            scene.render(32_000_000L)
            assertTrue("Expected backdrop to re-record cleanly after re-enable", bd.hasRecordedOnce)
            val clearsBeforeHibernate = bd.clearRecordCount

            // Hibernate window (minimize / tray)
            hibernating = true
            scene.render(48_000_000L)
            assertFalse("Expected backdrop RenderNode to clear on hibernation", bd.hasRecordedOnce)
            assertTrue("Expected clearRecordCount to increment on hibernation", bd.clearRecordCount > clearsBeforeHibernate)

            // Wake window and verify seamless rendering
            hibernating = false
            val wokenImg = scene.render(64_000_000L)
            assertTrue("Expected backdrop to re-record cleanly on wake", bd.hasRecordedOnce)
            val png = wokenImg.encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue("Expected valid non-empty PNG after wake", (png?.size ?: 0) > 200)
        } finally {
            scene.close()
        }
    }

    @Test
    fun skottiePoolLeasesReleaseCompletelyOnWindowHibernation(): Unit = runBlocking {
        SkottieAnimationPool.clear()
        // Pre-populate the pool so remember() synchronously hits cached animations in headless composition.
        val emojiAnim = SkottieAnimationPool.acquire("aemoji:1f60a") {
            loadBundledAnimatedEmojiJsonBytes("1f60a")
        }
        val superAnim = SkottieAnimationPool.acquire("super:qlottie/1/7/7.json.gz") {
            loadBundledLottieJsonBytes("qlottie/1/7/7.json.gz")
        }
        assertNotNull(emojiAnim)
        assertNotNull(superAnim)
        SkottieAnimationPool.release("aemoji:1f60a", emojiAnim!!)
        SkottieAnimationPool.release("super:qlottie/1/7/7.json.gz", superAnim!!)
        assertEquals(0, SkottieAnimationPool.activeCount())
        assertEquals(2, SkottieAnimationPool.idleCount())

        var hibernating by mutableStateOf(false)
        val scene = ImageComposeScene(
            width = 200,
            height = 200,
            density = Density(1f),
        ) {
            CompositionLocalProvider(LocalWindowHibernating provides hibernating) {
                Column {
                    DesktopAnimatedEmojiView(
                        codepoint = "1f60a",
                        fallbackEmoji = "😊",
                        modifier = Modifier.size(48.dp),
                    )
                    DesktopSuperEmojiView(
                        faceId = 317,
                        resultId = null,
                        label = "超级表情",
                        modifier = Modifier.size(64.dp),
                    )
                }
            }
        }
        try {
            scene.render(0L)
            assertEquals("Active Skottie leases should be held while visible", 2, SkottieAnimationPool.activeCount())

            // Hibernate -> composables drop SkottiePoolLeases so clear() closes 100% of native animations.
            hibernating = true
            scene.render(16_000_000L)
            assertEquals("All Skottie leases must be released on hibernation", 0, SkottieAnimationPool.activeCount())
            SkottieAnimationPool.clear()
            assertEquals(0, SkottieAnimationPool.activeCount())
            assertEquals(0, SkottieAnimationPool.idleCount())

            // Wake cleanly without crash
            hibernating = false
            scene.render(32_000_000L)
        } finally {
            scene.close()
        }
    }

    @Test
    fun blurImageBitmapOnceProducesBlurredBitmapWithoutClosingSource() {
        val source = Surface.makeRasterN32Premul(64, 64).use { s ->
            s.canvas.clear(0xFF3366CC.toInt())
            s.makeImageSnapshot().use { it.toComposeImageBitmap() }
        }
        val blurred = blurImageBitmapOnce(source, blurSigma = 8f)
        assertNotNull(blurred)
        assertEquals(64, blurred!!.width)
        assertEquals(64, blurred.height)
        assertFalse("Cached source bitmap must NOT be closed by one-shot blur", source.asSkiaBitmap().isClosed)
    }

    @Test
    fun pruneDataUriImageCacheDirRemovesExpiredOverBudgetAndAllEntries() {
        val dir = tempFolder.newFolder("hikaria_data_images_test")
        val now = System.currentTimeMillis()
        val oldFile = File(dir, "old.png").apply {
            writeBytes(ByteArray(1024))
            setLastModified(now - 48L * 60L * 60L * 1000L)
        }
        val midFile = File(dir, "mid.png").apply {
            writeBytes(ByteArray(4096))
            setLastModified(now - 60_000L)
        }
        val freshFile = File(dir, "fresh.png").apply {
            writeBytes(ByteArray(4096))
            setLastModified(now)
        }

        val pruned = pruneDataUriImageCacheDir(
            deleteAll = false,
            maxAgeMs = 24L * 60L * 60L * 1000L,
            maxTotalBytes = 5000L,
            dirOverride = dir,
        )
        assertEquals(2, pruned)
        assertFalse("Expired file should be deleted", oldFile.exists())
        assertFalse("Oldest over-budget file should be deleted", midFile.exists())
        assertTrue("Newest within-budget file should survive", freshFile.exists())

        val cleared = pruneDataUriImageCacheDir(deleteAll = true, dirOverride = dir)
        assertEquals(1, cleared)
        assertFalse(freshFile.exists())
    }

    @Test
    fun streamingOpenFileUsesApngFileStreamAndStreamingGifRepairWithExactParity() {
        // 1) File-backed APNG via ApngCodec.parseStream(File) / FileChannel
        val apngBytes = buildThreeFrameApngWithPreviousAndBackgroundDispose()
        val apngFile = File(tempFolder.root, "stream_test.png").apply { writeBytes(apngBytes) }
        val eagerApng = decodeAnimatedFramesIfNeeded(apngBytes)!!
        val fileApngStream = DesktopAnimatedMediaStream.openFile(apngFile)
        assertNotNull("Expected file-backed APNG stream to open", fileApngStream)
        fileApngStream!!
        try {
            assertEquals(3, fileApngStream.frameCount)
            assertEquals(listOf(50L, 70L, 90L), fileApngStream.durationsMs.toList())
            for (i in 0 until 3) {
                val frame = fileApngStream.decodeFrame(i)!!
                try {
                    assertEquals(
                        eagerApng.frames[i].asSkiaBitmap().getColor(0, 0),
                        readSkiaImagePixel(frame.image, 0, 0),
                    )
                    assertEquals(
                        eagerApng.frames[i].asSkiaBitmap().getColor(3, 3),
                        readSkiaImagePixel(frame.image, 3, 3),
                    )
                } finally {
                    frame.image.close()
                }
            }
        } finally {
            fileApngStream.close()
        }
        assertTrue(fileApngStream.isClosed)
        // Verify file descriptor was released cleanly so the file can be deleted on Windows.
        assertTrue("ApngFileStream must close its FileChannel on stream.close()", apngFile.delete())

        // 2) Truncated trailing-frame GIF repaired via streaming GifStreamSanitizer.inspectFile/repairFileTo
        val truncGifHex =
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
        val truncGifBytes = ByteArray(truncGifHex.length / 2) { i ->
            truncGifHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val gifFile = File(tempFolder.root, "trunc_anim.gif").apply { writeBytes(truncGifBytes) }
        val fileGifStream = DesktopAnimatedMediaStream.openFile(gifFile)
        assertNotNull("Expected truncated multi-frame GIF file to repair and stream", fileGifStream)
        fileGifStream!!
        try {
            assertEquals(2, fileGifStream.frameCount)
            assertEquals(listOf(50L, 80L), fileGifStream.durationsMs.toList())
            val f0 = fileGifStream.decodeFrame(0)!!
            val f1 = fileGifStream.decodeFrame(1)!!
            f0.image.close()
            f1.image.close()
        } finally {
            fileGifStream.close()
        }
    }

    @Test
    fun lockFreeVideoFrameRingBufferHandlesConcurrentDecoderPublishUiDrawAndRelease(): Unit = runBlocking {
        val (_, colorType) = DesktopVideoEngine.resolveNativeVideoPixelFormat()
        val info = ImageInfo(16, 16, colorType, ColorAlphaType.OPAQUE)
        val rowBytes = 16 * 4
        val ring = VideoFrameRingBuffer()
        val totalToPublish = 120
        val startGate = CountDownLatch(1)
        val published = AtomicLong(0L)

        val producer = async(Dispatchers.Default) {
            startGate.await(5, TimeUnit.SECONDS)
            val pixels = ByteArray(16 * 16 * 4)
            for (i in 0 until totalToPublish) {
                pixels.fill((i and 0xFF).toByte())
                val img = DesktopVideoEngine.createFrameSkiaImage(info, pixels, rowBytes)
                ring.publishFromDecoder(img)
                published.incrementAndGet()
            }
        }
        val consumer = async(Dispatchers.Default) {
            startGate.await(5, TimeUnit.SECONDS)
            Surface.makeRasterN32Premul(16, 16).use { surface ->
                repeat(80) {
                    ring.drawCurrentOnUiThread(surface.canvas, 16f, 16f)
                    Thread.yield()
                }
            }
        }

        startGate.countDown()
        producer.await()
        consumer.await()
        ring.release()

        assertEquals(0, ring.liveSlotCount())
        assertEquals(totalToPublish.toLong(), published.get())
        assertEquals(
            "Every published SkiaImage must be closed exactly once with zero leaks",
            totalToPublish.toLong(),
            ring.closedFrameCount(),
        )
    }

    @Test
    fun videoSeekCoalescerCoalescesRapidScrubsPreemptsCommitAndSetsSmoothBudgets(): Unit = runBlocking {
        val fakeClockMs = AtomicLong(1_000L)
        val coalescer = VideoSeekCoalescer(
            previewThrottleMs = 100L,
            clockMsProvider = { fakeClockMs.get() },
        )

        // 100 rapid drag events collapse to strictly 1 latest-wins preview seek!
        for (i in 1..100) {
            coalescer.submit(targetMs = i * 500L, previewOnly = true)
        }
        assertTrue(coalescer.hasPending())
        val first = coalescer.awaitNextReady { false }
        assertNotNull(first)
        assertEquals(50_000L, first!!.targetMs)
        assertTrue(first.previewOnly)
        assertFalse(coalescer.hasPending())

        // Drag event within throttle window followed immediately by full commit -> commit wakes immediately!
        fakeClockMs.addAndGet(20L)
        coalescer.submit(targetMs = 52_000L, previewOnly = true)
        val waiter = async(Dispatchers.Default) {
            coalescer.awaitNextReady { false }
        }
        // Full drag-end commit preempts the preview throttle window!
        coalescer.submit(targetMs = 55_000L, previewOnly = false)
        val committed = waiter.await()
        assertNotNull(committed)
        assertEquals(55_000L, committed!!.targetMs)
        assertFalse("Commit seek must not be previewOnly", committed.previewOnly)

        // Verify Wave 3 video buffer cushion & poster cache budgets
        assertEquals(4, DesktopVideoPlaybackSession.FRAME_BUFFER_POOL_SIZE)
        assertEquals(250L, DesktopVideoPlaybackSession.SEEK_BUFFERING_SPINNER_DELAY_MS)
        assertEquals(24L * 1024L * 1024L, DesktopVideoPosterManager.MAX_MEM_BYTES)
        assertEquals(12L * 1024L * 1024L, DesktopVideoPosterManager.MODERATE_TRIM_BYTES)
    }

    @Test
    fun desktopTiledImageSessionUses64MpRaster64MiBCacheAndProtectsCenterTiles() {
        assertEquals(64_000_000L, MAX_DESKTOP_RASTER_PIXELS)
        assertEquals(64L * 1024L * 1024L, MAX_DESKTOP_TILE_CACHE_BYTES)
        assertEquals(64, DesktopTiledImageSession.MAX_CACHED_TILES)

        val pngBytes = Surface.makeRasterN32Premul(256, 256).use { s ->
            s.canvas.clear(0xFF224466.toInt())
            s.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }
        }
        val file = File(tempFolder.root, "tiled_center_protection.png").apply { writeBytes(pngBytes) }

        val session = DesktopTiledImageSession.openForTest(
            file = file,
            maxCacheBytes = 64L * 1024L * 1024L,
            maxCachedTiles = 3,
        )
        assertNotNull(session)
        session!!
        try {
            val offscreenKey = TileKey(sampleSize = 1, col = 9, row = 9)
            val centerSpec = VisibleTileSpec(TileKey(sampleSize = 1, col = 1, row = 1), 64, 64, 128, 128)
            val midSpec = VisibleTileSpec(TileKey(sampleSize = 1, col = 1, row = 0), 64, 0, 128, 64)
            val outer1Spec = VisibleTileSpec(TileKey(sampleSize = 1, col = 0, row = 0), 0, 0, 64, 64)
            val outer2Spec = VisibleTileSpec(TileKey(sampleSize = 1, col = 2, row = 2), 128, 128, 192, 192)

            // Seed an off-screen tile first
            val offscreenBmp = Surface.makeRasterN32Premul(64, 64).use { s ->
                s.makeImageSnapshot().use { it.toComposeImageBitmap() }
            }
            session.putCachedTile(offscreenKey, offscreenBmp)
            assertTrue(session.hasCachedTile(offscreenKey))

            // Pin visible order from center outward (center = rank 0, outer2 = rank 3)
            session.updateVisibleTilePriority(
                listOf(centerSpec.key, midSpec.key, outer1Spec.key, outer2Spec.key),
            )
            assertNotNull(session.decodeTile(centerSpec))
            assertNotNull(session.decodeTile(midSpec))
            assertNotNull(session.decodeTile(outer1Spec))
            // Off-screen tile must be evicted first when visible tiles fill the 3-slot cache!
            assertFalse("Off-screen tile must be evicted before visible tiles", session.hasCachedTile(offscreenKey))
            assertTrue(session.hasCachedTile(centerSpec.key))
            assertTrue(session.hasCachedTile(midSpec.key))
            assertTrue(session.hasCachedTile(outer1Spec.key))

            // Now decode outer2 (rank 3 > all cached ranks 0..2): center & mid MUST NOT be evicted!
            assertNotNull(session.decodeTile(outer2Spec))
            assertTrue("Focal center tile (rank 0) must NEVER be evicted by outer tile", session.hasCachedTile(centerSpec.key))
            assertTrue("Near-center tile (rank 1) must survive outer tile decode", session.hasCachedTile(midSpec.key))
            assertEquals(3, session.currentCachedTileCountForTest())
        } finally {
            session.close()
        }
    }

    @Test
    fun streamingAnimationMipmapsMitchellDownscaleDispatcherIsolationAndSmoothCacheBudgets() {
        // StreamingAnimationPainter must use trilinear mipmap sampling (matching FilterQuality.Medium)
        assertEquals(
            FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR),
            STREAMING_ANIMATION_SAMPLING_MODE,
        )

        // >2x downscale switches to Mitchell; <=2x stays Linear
        assertEquals(SamplingMode.MITCHELL, selectAnimationScaleSamplingMode(1200, 1200, 480, 480))
        assertEquals(SamplingMode.MITCHELL, selectAnimationScaleSamplingMode(1000, 400, 400, 400))
        assertEquals(SamplingMode.LINEAR, selectAnimationScaleSamplingMode(800, 800, 400, 400))
        assertEquals(SamplingMode.LINEAR, selectAnimationScaleSamplingMode(600, 600, 480, 480))

        // Static and animated decode dispatchers must be strictly isolated
        assertNotSame(staticDecodeDispatcher, animatedStreamDispatcher)

        // Smooth Wave 3 desktop cache budgets
        assertEquals(40L * 1024L * 1024L, STATIC_BITMAP_CACHE_MAX_BYTES)
        assertEquals(8L * 1024L * 1024L, ANIMATED_FRAMES_CACHE_MAX_BYTES)
        assertEquals(24, MAX_IDLE_SKOTTIE_ANIMATIONS)
        assertEquals(12, MODERATE_TRIM_IDLE_SKOTTIE_ANIMATIONS)
        assertEquals(120_000L, STICKER_PANEL_IDLE_UNMOUNT_MS)
        assertEquals(64, STICKER_PANEL_PREWARM_FACE_COUNT)
    }

    @Test
    fun qqFaceCellQuantizationSharesCacheKeysWithPrewarmAndChatBubbles(): Unit = runBlocking {
        for (density in listOf(1.0f, 1.25f, 1.5f, 2.0f, 3.0f)) {
            val cellPx = resolveQqFaceCellTargetSizePx(28f, density)
            val facePx = quantizeQqFaceDimensionPx(28f, density)
            assertEquals("QqFaceCell must share exact quantized cache bucket with BundledQqFace", facePx, cellPx)
        }
        assertEquals(32, resolveQqFaceCellTargetSizePx(28f, 1.0f))
        assertEquals(48, resolveQqFaceCellTargetSizePx(28f, 1.5f))
        assertEquals(64, resolveQqFaceCellTargetSizePx(28f, 2.0f))
        assertEquals(96, resolveQqFaceCellTargetSizePx(28f, 3.0f))

        val targetPx = resolveQqFaceCellTargetSizePx(28f, 2.0f)
        prewarmBundledQqFaceBitmaps(listOf(14), targetSizePx = targetPx)
        val cached = peekBundledQqFaceBitmap(14, targetSizePx = targetPx)
        assertNotNull("Prewarmed QQ face at quantized size must hit QqFaceCell cache key", cached)
        assertEquals(targetPx, cached!!.width)
    }

    @Test
    fun streamingMarkdownBypassesUiCachesAndPreservesSettledEntries() {
        trimMarkdownUiCaches(aggressive = true)
        val options = ChatTextDisplayOptions()
        val settled = "Hello **settled** world with `inline code`."
        val settledBlocks = parseAndProcessMarkdownBlocksCached(settled, options, isStreaming = false)
        assertTrue(settledBlocks.isNotEmpty())
        val para = settledBlocks.filterIsInstance<MarkdownBlock.Paragraph>().first()
        buildInlineAnnotatedStringCached(
            lines = para.lines,
            textColor = Color.White,
            linkColor = Color.Cyan,
            mentionLookup = MentionDisplayLookup.Empty,
            selfUin = 0L,
            mentionAtMeBg = Color.Yellow,
            mentionAtMeFg = Color.Black,
            baseFontSizeSp = 14f,
            previewMode = false,
            isStreaming = false,
            onLinkClick = {},
            onClickMention = { _, _ -> },
        )
        val blocksCountBefore = markdownBlocksCacheSizeForTest()
        val annotatedCountBefore = markdownAnnotatedCacheSizeForTest()
        assertEquals(1, blocksCountBefore)
        assertEquals(1, annotatedCountBefore)

        // Simulate 200 streaming AI prefix ticks: neither UI cache may grow or evict settled items!
        val builder = StringBuilder()
        for (tick in 1..200) {
            builder.append("token").append(tick).append(' ')
            val streamingBlocks = parseAndProcessMarkdownBlocksCached(
                content = builder.toString(),
                textOptions = options,
                isStreaming = true,
            )
            val streamPara = streamingBlocks.filterIsInstance<MarkdownBlock.Paragraph>().first()
            buildInlineAnnotatedStringCached(
                lines = streamPara.lines,
                textColor = Color.White,
                linkColor = Color.Cyan,
                mentionLookup = MentionDisplayLookup.Empty,
                selfUin = 0L,
                mentionAtMeBg = Color.Yellow,
                mentionAtMeFg = Color.Black,
                baseFontSizeSp = 14f,
                previewMode = false,
                isStreaming = true,
                onLinkClick = {},
                onClickMention = { _, _ -> },
            )
        }
        assertEquals(blocksCountBefore, markdownBlocksCacheSizeForTest())
        assertEquals(annotatedCountBefore, markdownAnnotatedCacheSizeForTest())
        trimMarkdownUiCaches(aggressive = true)
    }

    @Test
    fun tier2DeepTrimPreservesTinyStaticEntriesAndContainerBlurSigmaMatchesContentScale() {
        // 1) ByteBudgetLruCache.trimToBytesEvictingLargeFirst drops heavy photos while retaining <=96px avatars
        val cache = ByteBudgetLruCache<String, Long>(maxBytes = 10L * 1024L * 1024L, maxEntries = 32) { it }
        val tinyAvatarBytes = 64L * 64L * 4L // 16 KiB (<= 96x96x4 = 36 KiB)
        val heavyPhotoBytes = 1024L * 1024L * 4L // 4 MiB
        cache.put("avatar_1", tinyAvatarBytes)
        cache.put("photo_1", heavyPhotoBytes)
        cache.put("avatar_2", tinyAvatarBytes)
        cache.put("photo_2", heavyPhotoBytes)

        cache.trimToBytesEvictingLargeFirst(
            targetBytes = 2L * 1024L * 1024L,
            smallEntryMaxBytes = TINY_STATIC_PRESERVE_MAX_BYTES,
        )
        assertNull("Heavy photo 1 must be evicted on Tier 2 deep trim", cache.get("photo_1"))
        assertNull("Heavy photo 2 must be evicted on Tier 2 deep trim", cache.get("photo_2"))
        assertNotNull("Tiny avatar 1 must stay warm on Tier 2 deep trim", cache.get("avatar_1"))
        assertNotNull("Tiny avatar 2 must stay warm on Tier 2 deep trim", cache.get("avatar_2"))
        assertEquals(tinyAvatarBytes * 2L, cache.currentBytes())

        // 2) Settings preview blur sigma scales inversely with ContentScale drawScale (Crop vs Fit)
        val blurDp = 10f
        val density = 2.0f
        val targetDisplaySigma = convertBlurRadiusToSigma(blurDp * density)
        // Landscape 960x540 bitmap rendered inside 960x224 (@2x 480x112dp) card:
        val cropDrawScale = max(960f / 960f, 224f / 540f) // 1.0
        val fitDrawScale = min(960f / 960f, 224f / 540f) // ~0.4148
        val cropSigma = computeWallpaperBlurSigmaForContainerPx(blurDp, density, 960, 540, 960f, 224f, fitCover = true)
        val fitSigma = computeWallpaperBlurSigmaForContainerPx(blurDp, density, 960, 540, 960f, 224f, fitCover = false)
        assertEquals(targetDisplaySigma, cropSigma * cropDrawScale, 0.05f)
        assertEquals(targetDisplaySigma, fitSigma * fitDrawScale, 0.05f)
        assertTrue("Fit preview needs larger bitmap-space sigma to match on-screen blur after downscale", fitSigma > cropSigma * 2f)
    }

    @Test
    fun cachedRegionBackdropRefreshesAfterScrollBypassSettleInsideOwnedLayerWithoutStaleLockIn() {
        var bgColor by mutableStateOf(Color(0xFFFF1744)) // Pre-scroll red sticker
        var scrollOffset by mutableIntStateOf(0)
        var scrolling by mutableStateOf(false)
        var hoverTick by mutableIntStateOf(0)
        var cachedBackdropRef: CachedCombinedRegionBackdrop? = null
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF101010.toInt(),
            secondaryColor = 0xFF101010.toInt(),
        )
        val scene = ImageComposeScene(
            width = 360,
            height = 280,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
            ) {
                val rootLayer = rememberSinglePassLayerBackdrop()
                val chatLayer = rememberSinglePassLayerBackdrop()
                val panelCoordsRef = remember { arrayOf<LayoutCoordinates?>(null) }
                val cachedBackdrop = remember(rootLayer, chatLayer) {
                    CachedCombinedRegionBackdrop(
                        first = rootLayer,
                        second = chatLayer,
                        contentKeyProvider = { scrollOffset },
                        bypassCacheProvider = { scrolling },
                        snapshotPaddingPx = 48,
                        anchorRegionCoordsProvider = { panelCoordsRef[0] },
                    )
                }
                cachedBackdropRef = cachedBackdrop
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(rootLayer, staticContentKey = "solid-root")
                            .background(Color(0xFF101010)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(chatLayer)
                            .background(bgColor),
                    )
                    CompositionLocalProvider(
                        LocalLiquidBackdrop provides cachedBackdrop,
                        LocalLiquidRootBackdrop provides rootLayer,
                    ) {
                        // Child OwnedLayer (.graphicsLayer) mirrors ChatStickerPanelHost / DropletGlassMorphContainer
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer { translationY = 0f },
                        ) {
                            GlassPanel(
                                role = GlassPanelRole.POPOVER,
                                elevated = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .size(width = 200.dp, height = 120.dp)
                                    .onPlaced { if (it.isAttached) panelCoordsRef[0] = it }
                                    .drawBehind {
                                        @Suppress("UNUSED_EXPRESSION")
                                        hoverTick
                                    },
                            ) {
                                Box(modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            val stepNs = 16_000_000L
            scene.render(nowNs)
            nowNs += stepNs
            var img = scene.render(nowNs)
            val bd = cachedBackdropRef!!
            assertEquals("Initial settled state should capture once", 1, bd.snapshotCaptureCount)
            val r0 = (readSkiaImagePixel(img, 180, 140) ushr 16) and 0xFF
            val g0 = (readSkiaImagePixel(img, 180, 140) ushr 8) and 0xFF
            assertTrue("Initial glass must show blurred red backdrop (r=$r0, g=$g0)", r0 > g0 + 20)

            // Active scrolling inside child OwnedLayer across multiple frames must track live updates
            scrolling = true
            scrollOffset = 50
            bgColor = Color(0xFF00E676)
            nowNs += stepNs
            scene.render(nowNs)

            scrollOffset = 120
            bgColor = Color(0xFF2979FF)
            nowNs += stepNs
            img = scene.render(nowNs)
            val bLive = readSkiaImagePixel(img, 180, 140) and 0xFF
            val rLive = (readSkiaImagePixel(img, 180, 140) ushr 16) and 0xFF
            assertTrue("Mid-scroll glass inside OwnedLayer must NOT freeze on scroll Frame 1 (r=$rLive, b=$bLive)", bLive > rLive + 20)

            // Stop scrolling AND settle onto final GREEN background on the exact same transition frame:
            // OwnedLayer updates BEFORE chatLayer records green — must NEVER lock pre-settle BLUE!
            scrolling = false
            scrollOffset = 200
            bgColor = Color(0xFF00E676)
            nowNs += stepNs
            scene.render(nowNs)
            nowNs += stepNs
            img = scene.render(nowNs)

            val settledArgb = readSkiaImagePixel(img, 180, 140)
            val settledR = (settledArgb ushr 16) and 0xFF
            val settledG = (settledArgb ushr 8) and 0xFF
            val settledB = settledArgb and 0xFF
            assertTrue(
                "Post-scroll settled glass MUST display fresh green pixels, never frozen red/blue (r=$settledR, g=$settledG, b=$settledB)",
                settledG > settledR + 20 && settledG > settledB + 20,
            )
            val capturesAfterSettle = bd.snapshotCaptureCount
            assertTrue("Settled glass should capture fresh post-scroll snapshot (caps=$capturesAfterSettle)", capturesAfterSettle >= 2)

            // Subsequent hover redraws must reuse the settled green snapshot with zero extra captures
            for (i in 1..5) {
                hoverTick += 1
                nowNs += stepNs
                img = scene.render(nowNs)
            }
            assertEquals("Idle/hover redraws after settle must NOT re-capture", capturesAfterSettle, bd.snapshotCaptureCount)
            val steadyArgb = readSkiaImagePixel(img, 180, 140)
            val steadyG = (steadyArgb ushr 8) and 0xFF
            val steadyB = steadyArgb and 0xFF
            assertTrue("Steady-state glass must remain green (g=$steadyG, b=$steadyB)", steadyG > steadyB + 20)
        } finally {
            scene.close()
        }
    }

    @Test
    fun cachedRegionBackdropMultiSiblingPanelsAndCursorBlinkNeverLockStalePixels() {
        var bgColor by mutableStateOf(Color(0xFFFF1744))
        var contentVersion by mutableIntStateOf(1)
        var chatBlinkTick by mutableIntStateOf(0)
        var siblingHoverTick by mutableIntStateOf(0)
        var cachedBackdropRef: CachedCombinedRegionBackdrop? = null
        var chatLayerRef: SinglePassLayerBackdrop? = null
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF101010.toInt(),
            secondaryColor = 0xFF101010.toInt(),
        )
        val scene = ImageComposeScene(
            width = 360,
            height = 240,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
            ) {
                val rootLayer = rememberSinglePassLayerBackdrop()
                val chatLayer = rememberSinglePassLayerBackdrop()
                chatLayerRef = chatLayer
                val containerCoordsRef = remember { arrayOf<LayoutCoordinates?>(null) }
                val cachedBackdrop = remember(rootLayer, chatLayer) {
                    CachedCombinedRegionBackdrop(
                        first = rootLayer,
                        second = chatLayer,
                        contentKeyProvider = { contentVersion },
                        bypassCacheProvider = { false },
                        snapshotPaddingPx = 48,
                        anchorRegionCoordsProvider = { containerCoordsRef[0] },
                    )
                }
                cachedBackdropRef = cachedBackdrop
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(rootLayer, staticContentKey = "solid-root")
                            .background(Color(0xFF101010)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(chatLayer)
                            .drawBehind {
                                @Suppress("UNUSED_EXPRESSION")
                                chatBlinkTick
                                drawRect(bgColor)
                            },
                    )
                    CompositionLocalProvider(
                        LocalLiquidBackdrop provides cachedBackdrop,
                        LocalLiquidRootBackdrop provides rootLayer,
                    ) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer { translationY = 0f }
                                .onPlaced { if (it.isAttached) containerCoordsRef[0] = it }
                                .drawBehind {
                                    @Suppress("UNUSED_EXPRESSION")
                                    siblingHoverTick
                                },
                        ) {
                            // Sibling #1 (CAPSULE) and Sibling #2 (POPOVER) share one CachedCombinedRegionBackdrop
                            GlassPanel(
                                role = GlassPanelRole.CAPSULE,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.size(width = 160.dp, height = 100.dp),
                            ) {
                                Box(modifier = Modifier.fillMaxSize())
                            }
                            GlassPanel(
                                role = GlassPanelRole.POPOVER,
                                elevated = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.size(width = 160.dp, height = 100.dp),
                            ) {
                                Box(modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            val stepNs = 16_000_000L
            scene.render(nowNs)
            nowNs += stepNs
            scene.render(nowNs)
            val bd = cachedBackdropRef!!
            val chatBd = chatLayerRef!!
            val capsAfterInit = bd.snapshotCaptureCount
            assertTrue("Both blur buckets should capture initially (caps=$capsAfterInit)", capsAfterInit in 1..2)

            // Simulate 10 idle cursor-blink redraws of chatLayer (advancing recordVersion while contentKey is unchanged)
            val verBeforeBlinks = chatBd.recordVersion
            for (i in 1..10) {
                chatBlinkTick += 1
                nowNs += stepNs
                scene.render(nowNs)
            }
            assertTrue("Cursor blinks should advance chatLayer.recordVersion", chatBd.recordVersion >= verBeforeBlinks + 10)
            assertEquals("Idle cursor blinks must NOT re-capture snapshots", capsAfterInit, bd.snapshotCaptureCount)

            // Now change content from RED to BLUE: neither Sibling #1 nor Sibling #2 may lock stale RED!
            bgColor = Color(0xFF2979FF)
            contentVersion = 2
            nowNs += stepNs
            scene.render(nowNs)
            nowNs += stepNs
            var img = scene.render(nowNs)

            val sib1Argb = readSkiaImagePixel(img, 100, 120)
            val sib2Argb = readSkiaImagePixel(img, 260, 120)
            assertTrue(
                "Sibling #1 must refresh to blue (r=${(sib1Argb ushr 16) and 0xFF}, b=${sib1Argb and 0xFF})",
                (sib1Argb and 0xFF) > ((sib1Argb ushr 16) and 0xFF) + 20,
            )
            assertTrue(
                "Sibling #2 must refresh to blue without locking stale red (r=${(sib2Argb ushr 16) and 0xFF}, b=${sib2Argb and 0xFF})",
                (sib2Argb and 0xFF) > ((sib2Argb ushr 16) and 0xFF) + 20,
            )

            val capsAfterRefresh = bd.snapshotCaptureCount
            for (i in 1..5) {
                siblingHoverTick += 1
                nowNs += stepNs
                img = scene.render(nowNs)
            }
            assertEquals("Post-refresh sibling hovers must hit fresh cache", capsAfterRefresh, bd.snapshotCaptureCount)
            val sib2Steady = readSkiaImagePixel(img, 260, 120)
            assertTrue(
                "Sibling #2 must remain blue on subsequent cache hits",
                (sib2Steady and 0xFF) > ((sib2Steady ushr 16) and 0xFF) + 20,
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun desktopMediaDecodeClockBumpIsSnapshotObservableAndRefreshesGlassWithoutManualRedraw(): Unit = runBlocking {
        val backingColor = AtomicReference(Color(0xFFFF1744))
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF101010.toInt(),
            secondaryColor = 0xFF101010.toInt(),
        )
        val scene = ImageComposeScene(
            width = 320,
            height = 240,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
            ) {
                val rootLayer = rememberSinglePassLayerBackdrop()
                val chatLayer = rememberSinglePassLayerBackdrop()
                val cachedBackdrop = remember(rootLayer, chatLayer) {
                    CachedCombinedRegionBackdrop(
                        first = rootLayer,
                        second = chatLayer,
                        contentKeyProvider = { DesktopMediaDecodeClock.version },
                        bypassCacheProvider = { false },
                        snapshotPaddingPx = 32,
                    )
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(rootLayer, staticContentKey = "solid-root")
                            .background(Color(0xFF101010)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(chatLayer)
                            .drawBehind { drawRect(backingColor.get()) },
                    )
                    CompositionLocalProvider(
                        LocalLiquidBackdrop provides cachedBackdrop,
                        LocalLiquidRootBackdrop provides rootLayer,
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer { translationY = 0f },
                        ) {
                            GlassPanel(
                                role = GlassPanelRole.POPOVER,
                                elevated = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(width = 180.dp, height = 100.dp),
                            ) {
                                Box(modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            val stepNs = 16_000_000L
            scene.render(nowNs)
            nowNs += stepNs
            var img = scene.render(nowNs)
            val initArgb = readSkiaImagePixel(img, 160, 120)
            assertTrue("Initial glass must show red placeholder", ((initArgb ushr 16) and 0xFF) > ((initArgb ushr 8) and 0xFF) + 20)

            // Mirror real UI-thread CachedMediaImage lifecycle: async worker finishes decoding on Dispatchers.IO,
            // resumes on UI thread, assigns decoded content state, and ONLY THEN bumps DesktopMediaDecodeClock.
            // Also verify prewarming/loading bundled QQ faces off-UI does NOT fire spurious clock bumps!
            val verBeforePrewarm = DesktopMediaDecodeClock.version
            withContext(Dispatchers.IO) {
                loadBundledQqFaceBitmap(14, targetSizePx = 64)
            }
            assertEquals(
                "Background QQ face prewarm must NOT fire spurious DesktopMediaDecodeClock bumps",
                verBeforePrewarm,
                DesktopMediaDecodeClock.version,
            )

            val decodedColor = withContext(Dispatchers.IO) { Color(0xFF00E676) }
            val verBefore = DesktopMediaDecodeClock.version
            backingColor.set(decodedColor)
            DesktopMediaDecodeClock.bump()
            assertTrue("DesktopMediaDecodeClock.version must advance monotonically", DesktopMediaDecodeClock.version > verBefore)

            nowNs += stepNs
            scene.render(nowNs)
            nowNs += stepNs
            img = scene.render(nowNs)
            val freshArgb = readSkiaImagePixel(img, 160, 120)
            val r = (freshArgb ushr 16) and 0xFF
            val g = (freshArgb ushr 8) and 0xFF
            assertTrue("UI-thread DesktopMediaDecodeClock.bump() must refresh glass to green (r=$r, g=$g)", g > r + 20)
        } finally {
            scene.close()
        }
    }

    @Test
    fun staticRootBackdropVersionWakesOwnedLayerGlassWhenAsyncWallpaperDecodeCompletes() {
        var wallpaperKey by mutableStateOf("loading-solid")
        var wallpaperColor by mutableStateOf(Color(0xFF101010))
        var rootLayerRef: SinglePassLayerBackdrop? = null
        var cachedBackdropRef: CachedCombinedRegionBackdrop? = null
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF101010.toInt(),
            secondaryColor = 0xFF101010.toInt(),
        )
        val scene = ImageComposeScene(
            width = 320,
            height = 220,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
            ) {
                val rootLayer = rememberSinglePassLayerBackdrop()
                val chatLayer = rememberSinglePassLayerBackdrop()
                rootLayerRef = rootLayer
                val cachedBackdrop = remember(rootLayer, chatLayer) {
                    CachedCombinedRegionBackdrop(
                        first = rootLayer,
                        second = chatLayer,
                        contentKeyProvider = { rootLayer.staticRecordVersion },
                        bypassCacheProvider = { false },
                        snapshotPaddingPx = 32,
                    )
                }
                cachedBackdropRef = cachedBackdrop
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(rootLayer, staticContentKey = wallpaperKey)
                            .background(wallpaperColor),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(chatLayer),
                    )
                    CompositionLocalProvider(
                        LocalLiquidBackdrop provides cachedBackdrop,
                        LocalLiquidRootBackdrop provides rootLayer,
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer { translationY = 0f },
                        ) {
                            GlassPanel(
                                role = GlassPanelRole.POPOVER,
                                elevated = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(width = 180.dp, height = 100.dp),
                            ) {
                                Box(modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            val stepNs = 16_000_000L
            repeat(3) {
                scene.render(nowNs)
                nowNs += stepNs
            }
            val rootBd = rootLayerRef!!
            val bd = cachedBackdropRef!!
            assertEquals(1L, rootBd.staticRecordVersion)
            assertEquals(1, bd.snapshotCaptureCount)

            // Async wallpaper image finishes decoding -> staticContentKey updates -> staticRecordVersion wakes OwnedLayer glass!
            wallpaperKey = "decoded-wallpaper"
            wallpaperColor = Color(0xFF00E676)
            var img = scene.render(nowNs)
            repeat(3) {
                nowNs += stepNs
                img = scene.render(nowNs)
            }
            assertEquals(2L, rootBd.staticRecordVersion)
            val argb = readSkiaImagePixel(img, 160, 110)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            assertTrue("OwnedLayer glass must wake and refresh to green wallpaper (r=$r, g=$g)", g > r + 20)

            // Idle frames after wallpaper swap must NOT bump staticRecordVersion or re-capture!
            val capsAfterSwap = bd.snapshotCaptureCount
            for (i in 1..5) {
                nowNs += stepNs
                scene.render(nowNs)
            }
            assertEquals(2L, rootBd.staticRecordVersion)
            assertEquals(capsAfterSwap, bd.snapshotCaptureCount)
        } finally {
            scene.close()
        }
    }

    @Test
    fun cachedEdgeBlurOverlayRefreshesAfterBypassAndPopupFallbackSupportsLiquidRootBackdrop() {
        // 1) CachedEdgeBlurOverlayNode inside child OwnedLayer refreshes cleanly after bypass true -> false
        var bgColor by mutableStateOf(Color(0xFFFF1744))
        var keyVersion by mutableIntStateOf(1)
        var bypass by mutableStateOf(false)
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF00E676.toInt(),
            secondaryColor = 0xFF00E676.toInt(),
        )
        val edgeScene = ImageComposeScene(
            width = 320,
            height = 200,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
            ) {
                val chatLayer = rememberSinglePassLayerBackdrop()
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(chatLayer)
                            .background(bgColor),
                    )
                    // Opaque blocker between chatLayer and edgeOverlay so pixel readback at (160, 30)
                    // measures strictly what CachedEdgeBlurOverlayNode draws (never underlying chatLayer).
                    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF101010)))
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(64.dp)
                            .graphicsLayer { translationY = 0f }
                            .liquidChatMessageEdgeBlurOverlay(
                                contentBackdrop = chatLayer,
                                fromTop = true,
                                contentKeyProvider = { keyVersion },
                                bypassCacheProvider = { bypass },
                            ),
                    )
                }
            }
        }
        try {
            var nowNs = 0L
            val stepNs = 16_000_000L
            edgeScene.render(nowNs)
            nowNs += stepNs
            edgeScene.render(nowNs)

            bypass = true
            bgColor = Color(0xFF2979FF)
            keyVersion = 2
            nowNs += stepNs
            edgeScene.render(nowNs)

            bypass = false
            bgColor = Color(0xFF00E676)
            keyVersion = 3
            nowNs += stepNs
            edgeScene.render(nowNs)
            nowNs += stepNs
            val img = edgeScene.render(nowNs)
            val edgeArgb = readSkiaImagePixel(img, 160, 30)
            val g = (edgeArgb ushr 8) and 0xFF
            val b = edgeArgb and 0xFF
            val r = (edgeArgb ushr 16) and 0xFF
            assertTrue("Edge blur overlay must reflect fresh green after bypass settle (r=$r, g=$g, b=$b)", g > b + 20 && g > r + 20)
        } finally {
            edgeScene.close()
        }

        // 2) PopupWindowAlignedBackdrop Frame-0 fallback in LIQUID mode uses LocalLiquidRootBackdrop (when LocalRootBackdrop == null)
        val popupScene = ImageComposeScene(
            width = 320,
            height = 220,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
            ) {
                val rootLayer = rememberSinglePassLayerBackdrop()
                val unrecordedSceneLayer = rememberSinglePassLayerBackdrop()
                val popupBackdrop = remember(unrecordedSceneLayer) {
                    PopupWindowAlignedBackdrop(
                        delegate = unrecordedSceneLayer,
                        popupWindowOriginProvider = { IntOffset.Zero },
                    )
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .singlePassLayerBackdrop(rootLayer, staticContentKey = "green-root")
                            .background(Color(0xFF00E676)),
                    )
                    CompositionLocalProvider(
                        LocalRootBackdrop provides null,
                        LocalLiquidRootBackdrop provides rootLayer,
                        LocalLiquidBackdrop provides popupBackdrop,
                    ) {
                        GlassPanel(
                            role = GlassPanelRole.POPOVER,
                            elevated = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(width = 180.dp, height = 100.dp),
                        ) {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        try {
            val img = popupScene.render(0L)
            val argb = readSkiaImagePixel(img, 160, 110)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            assertTrue(
                "Liquid-mode Frame-0 Popup fallback must sample LocalLiquidRootBackdrop green (r=$r, g=$g)",
                g > r + 20,
            )
        } finally {
            popupScene.close()
        }
    }

    @Test
    fun staticWallpaperSnapshotBackdropUpdatesSampledPixelsWhenScrolledInsideOwnedLayer() {
        // Split wallpaper bitmap: top half RED, bottom half BLUE
        val splitWallpaperBmp = Surface.makeRasterN32Premul(200, 200).use { s ->
            org.jetbrains.skia.Paint().use { p ->
                p.color = 0xFFFF1744.toInt()
                s.canvas.drawRect(org.jetbrains.skia.Rect.makeXYWH(0f, 0f, 200f, 100f), p)
                p.color = 0xFF2979FF.toInt()
                s.canvas.drawRect(org.jetbrains.skia.Rect.makeXYWH(0f, 100f, 200f, 100f), p)
            }
            s.makeImageSnapshot().use { it.toComposeImageBitmap() }
        }
        var bubbleOffsetYDp by mutableFloatStateOf(10f)
        val wallpaper = ChatWallpaper(
            type = ChatWallpaperType.SOLID,
            primaryColor = 0xFF101010.toInt(),
            secondaryColor = 0xFF101010.toInt(),
        )
        val scene = ImageComposeScene(
            width = 200,
            height = 200,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
            ) {
                val rootCoordsRef = remember { arrayOf<LayoutCoordinates?>(null) }
                val staticSnapshot = remember(splitWallpaperBmp) {
                    StaticPanelWallpaperSnapshot(
                        bitmap = splitWallpaperBmp,
                        fitCover = true,
                        rootCoordsProvider = { rootCoordsRef[0] },
                    )
                }
                CompositionLocalProvider(
                    LocalPreBlurredPanelSnapshot provides staticSnapshot,
                    LocalBackdrop provides null,
                    LocalLiquidBackdrop provides null,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF101010))
                            .onPlaced { if (it.isAttached) rootCoordsRef[0] = it },
                    ) {
                        // Bubble wrapped in child OwnedLayer (.graphicsLayer), matching ChatMessageListItem (L_item_k)
                        Box(
                            modifier = Modifier
                                .offset(x = 40.dp, y = bubbleOffsetYDp.dp)
                                .graphicsLayer { alpha = 1f }
                                .size(width = 120.dp, height = 60.dp)
                                .liuliBackdropBlur(shape = RoundedCornerShape(12.dp)),
                        )
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            val imgTop = scene.render(nowNs)
            val topArgb = readSkiaImagePixel(imgTop, 100, 40)
            val topR = (topArgb ushr 16) and 0xFF
            val topB = topArgb and 0xFF
            assertTrue("Bubble in top half must sample red wallpaper (r=$topR, b=$topB)", topR > topB + 25)

            // Translate bubble into bottom half (simulating LazyColumn scrolling L_item_k)
            bubbleOffsetYDp = 120f
            nowNs += 16_000_000L
            val imgBottom = scene.render(nowNs)
            val botArgb = readSkiaImagePixel(imgBottom, 100, 150)
            val botR = (botArgb ushr 16) and 0xFF
            val botB = botArgb and 0xFF
            assertTrue("Scrolled bubble in bottom half must sample blue wallpaper, never frozen red (r=$botR, b=$botB)", botB > botR + 25)
        } finally {
            scene.close()
        }
    }
}
