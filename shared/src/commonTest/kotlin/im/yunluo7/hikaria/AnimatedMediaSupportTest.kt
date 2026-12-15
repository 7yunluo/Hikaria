// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.ApngCodec
import im.yunluo7.hikaria.data.ApngDisposeOp
import im.yunluo7.hikaria.data.GifStreamSanitizer
import im.yunluo7.hikaria.data.ImageContainerInspector
import im.yunluo7.hikaria.data.ImageContainerKind
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.protocol.OutgoingImageAction
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

class AnimatedMediaSupportTest {

    @Test
    fun inspectsGifAnimatedWebpApngAndStaticFormatsAccurately() {
        assertEquals(ImageContainerKind.GIF, ImageContainerInspector.inspectBytes("GIF89a...".toByteArray()))
        assertEquals(ImageContainerKind.GIF, ImageContainerInspector.inspectBytes("GIF87a...".toByteArray()))

        val animWebp = "RIFF\u0020\u0000\u0000\u0000WEBPVP8X\u000a\u0000\u0000\u0000\u0002\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
        assertEquals(ImageContainerKind.ANIMATED_WEBP, ImageContainerInspector.inspectBytes(animWebp))
        assertTrue(ImageContainerInspector.isAnimatedImageBytes(animWebp))

        val staticWebp = "RIFF\u0020\u0000\u0000\u0000WEBPVP8X\u000a\u0000\u0000\u0000\u0000\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
        assertEquals(ImageContainerKind.STATIC_WEBP, ImageContainerInspector.inspectBytes(staticWebp))
        assertFalse(ImageContainerInspector.isAnimatedImageBytes(staticWebp))

        val apng = buildMinimalTwoFrameApng()
        assertEquals(ImageContainerKind.APNG, ImageContainerInspector.inspectBytes(apng))
        assertTrue(ImageContainerInspector.isApngBytes(apng))
        assertTrue(ImageContainerInspector.isAnimatedImageBytes(apng))

        val staticPng = buildSingleFramePng()
        assertEquals(ImageContainerKind.STATIC_PNG, ImageContainerInspector.inspectBytes(staticPng))
        assertFalse(ImageContainerInspector.isApngBytes(staticPng))
    }

    @Test
    fun apngCodecExtractsStandaloneValidFramesAndNormalizesDelays() {
        val apng = buildMinimalTwoFrameApng(delayNum0 = 0, delayDen0 = 100, delayNum1 = 15, delayDen1 = 100)
        val seq = ApngCodec.extractFrames(apng)
        assertNotNull(seq)
        seq!!
        assertEquals(2, seq.canvasWidth)
        assertEquals(2, seq.canvasHeight)
        assertEquals(2, seq.frames.size)
        // Frame 0 has 0ms raw delay -> normalized to 100ms
        assertEquals(100L, seq.frames[0].delayMs)
        // Frame 1 has 15/100s = 150ms delay and BACKGROUND dispose op
        assertEquals(150L, seq.frames[1].delayMs)
        assertEquals(ApngDisposeOp.BACKGROUND, seq.frames[1].disposeOp)
        assertEquals(ImageContainerKind.STATIC_PNG, ImageContainerInspector.inspectBytes(seq.frames[0].pngBytes))
        assertEquals(ImageContainerKind.STATIC_PNG, ImageContainerInspector.inspectBytes(seq.frames[1].pngBytes))

        assertNull(ApngCodec.extractFrames(buildSingleFramePng()))
    }

    @Test
    fun gifStreamSanitizerRepairsMissingTrailerAndTruncatedTrailingFrame() {
        val intactGif = buildGifBytes(frameCount = 2, includeTrailer = true, truncateLastFrame = false)
        assertNull(GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(intactGif))

        val noTrailer = buildGifBytes(frameCount = 2, includeTrailer = false, truncateLastFrame = false)
        val repairedTrailer = GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(noTrailer)
        assertNotNull(repairedTrailer)
        repairedTrailer!!
        assertEquals(noTrailer.size + 1, repairedTrailer.size)
        assertEquals(0x3B.toByte(), repairedTrailer.last())

        val truncatedThird = buildGifBytes(frameCount = 3, includeTrailer = false, truncateLastFrame = true)
        val repairedTruncated = GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(truncatedThird)
        assertNotNull(repairedTruncated)
        repairedTruncated!!
        assertEquals(0x3B.toByte(), repairedTruncated.last())
        // Re-running on repaired bytes should now report already clean (null)
        assertNull(GifStreamSanitizer.sanitizeTruncatedOrMissingTrailer(repairedTruncated))
    }

    @Test
    fun imageUrlPolicyAndOutgoingPolicyPreserveAnimatedImages() {
        val ntDownload = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=abc&spec=0"
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = "$ntDownload&fmt=gif",
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/jpeg",
                loadOriginalByDefault = false,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntDownload,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/webp",
                loadOriginalByDefault = false,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntDownload,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/png",
                fileName = "sticker.apng",
                loadOriginalByDefault = false,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntDownload,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/jpeg",
                loadOriginalByDefault = false,
                width = 480,
                height = 360,
            ),
        )
        assertFalse(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntDownload,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/jpeg",
                loadOriginalByDefault = false,
                width = 720,
                height = 720,
            ),
        )
        assertTrue(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntDownload,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/jpeg",
                loadOriginalByDefault = false,
                width = 1920,
                height = 1080,
            ),
        )
        assertTrue(
            QqImageUrlPolicy.shouldUseThumbnail(
                url = ntDownload,
                category = MediaCacheCategory.PHOTOS,
                mimeType = "image/jpeg",
                loadOriginalByDefault = false,
                width = null,
                height = null,
            ),
        )
        assertEquals("image/gif", QqImageUrlPolicy.inferImageMimeFromUrl("https://gchat.qpic.cn/download?fmt=gif"))
        assertEquals("image/webp", QqImageUrlPolicy.inferImageMimeFromUrl("https://cdn.example.com/a.webp?t=1"))

        assertEquals(
            OutgoingImageAction.PASSTHROUGH,
            OutgoingMediaPolicy.decideImageAction(
                mimeType = "image/webp",
                probedMime = "image/webp",
                byteSize = 3_000_000,
                maxEdgePx = 400,
                sendOriginal = false,
                isAnimated = true,
            ),
        )
        assertEquals(
            OutgoingImageAction.PASSTHROUGH,
            OutgoingMediaPolicy.decideImageAction(
                mimeType = "image/png",
                probedMime = "image/png",
                byteSize = 2_000_000,
                maxEdgePx = 512,
                sendOriginal = false,
                isAnimated = true,
            ),
        )
        assertEquals("abc.gif", MediaCacheKey.replaceFileExtension("abc.jpg", "gif"))
    }

    @Test
    fun animatedWebpInspectionContinuesPastZeroLengthRiffChunks() {
        val webpWithZeroChunkBeforeAnim = ByteArrayOutputStream().apply {
            write("RIFF".toByteArray(Charsets.US_ASCII))
            write(byteArrayOf(28, 0, 0, 0))
            write("WEBP".toByteArray(Charsets.US_ASCII))
            // 0-byte ancillary chunk before ANIM
            write("JUNK".toByteArray(Charsets.US_ASCII))
            write(byteArrayOf(0, 0, 0, 0))
            write("ANIM".toByteArray(Charsets.US_ASCII))
            write(byteArrayOf(6, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        }.toByteArray()
        assertEquals(
            ImageContainerKind.ANIMATED_WEBP,
            ImageContainerInspector.inspectBytes(webpWithZeroChunkBeforeAnim),
        )
    }

    private fun buildSingleFramePng(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        writePngChunk(out, "IHDR", byteArrayOf(0, 0, 0, 2, 0, 0, 0, 2, 8, 6, 0, 0, 0))
        writePngChunk(out, "IDAT", compressScanlines(2, 2, 0xFF.toByte(), 0x00, 0x00))
        writePngChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun buildMinimalTwoFrameApng(
        delayNum0: Int = 10,
        delayDen0: Int = 100,
        delayNum1: Int = 10,
        delayDen1: Int = 100,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        writePngChunk(out, "IHDR", byteArrayOf(0, 0, 0, 2, 0, 0, 0, 2, 8, 6, 0, 0, 0))
        writePngChunk(out, "acTL", byteArrayOf(0, 0, 0, 2, 0, 0, 0, 0))
        writePngChunk(
            out,
            "fcTL",
            buildFctlPayload(seq = 0, w = 2, h = 2, x = 0, y = 0, delayNum = delayNum0, delayDen = delayDen0, disposeOp = 0, blendOp = 0),
        )
        val idat0 = compressScanlines(2, 2, 0xFF.toByte(), 0x00, 0x00)
        writePngChunk(out, "IDAT", idat0)
        writePngChunk(
            out,
            "fcTL",
            buildFctlPayload(seq = 1, w = 1, h = 1, x = 0, y = 0, delayNum = delayNum1, delayDen = delayDen1, disposeOp = 1, blendOp = 1),
        )
        val idat1 = compressScanlines(1, 1, 0x00, 0xFF.toByte(), 0x00)
        val fdat = ByteArray(4 + idat1.size)
        fdat[3] = 2
        System.arraycopy(idat1, 0, fdat, 4, idat1.size)
        writePngChunk(out, "fdAT", fdat)
        writePngChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun buildFctlPayload(
        seq: Int,
        w: Int,
        h: Int,
        x: Int,
        y: Int,
        delayNum: Int,
        delayDen: Int,
        disposeOp: Int,
        blendOp: Int,
    ): ByteArray = byteArrayOf(
        ((seq ushr 24) and 0xFF).toByte(), ((seq ushr 16) and 0xFF).toByte(), ((seq ushr 8) and 0xFF).toByte(), (seq and 0xFF).toByte(),
        ((w ushr 24) and 0xFF).toByte(), ((w ushr 16) and 0xFF).toByte(), ((w ushr 8) and 0xFF).toByte(), (w and 0xFF).toByte(),
        ((h ushr 24) and 0xFF).toByte(), ((h ushr 16) and 0xFF).toByte(), ((h ushr 8) and 0xFF).toByte(), (h and 0xFF).toByte(),
        ((x ushr 24) and 0xFF).toByte(), ((x ushr 16) and 0xFF).toByte(), ((x ushr 8) and 0xFF).toByte(), (x and 0xFF).toByte(),
        ((y ushr 24) and 0xFF).toByte(), ((y ushr 16) and 0xFF).toByte(), ((y ushr 8) and 0xFF).toByte(), (y and 0xFF).toByte(),
        ((delayNum ushr 8) and 0xFF).toByte(), (delayNum and 0xFF).toByte(),
        ((delayDen ushr 8) and 0xFF).toByte(), (delayDen and 0xFF).toByte(),
        disposeOp.toByte(),
        blendOp.toByte(),
    )

    private fun compressScanlines(w: Int, h: Int, r: Byte, g: Byte, b: Byte): ByteArray {
        val raw = ByteArrayOutputStream()
        for (row in 0 until h) {
            raw.write(0)
            for (col in 0 until w) {
                raw.write(r.toInt() and 0xFF)
                raw.write(g.toInt() and 0xFF)
                raw.write(b.toInt() and 0xFF)
                raw.write(0xFF)
            }
        }
        val compressed = ByteArrayOutputStream()
        DeflaterOutputStream(compressed).use { it.write(raw.toByteArray()) }
        return compressed.toByteArray()
    }

    private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val len = data.size
        out.write((len ushr 24) and 0xFF)
        out.write((len ushr 16) and 0xFF)
        out.write((len ushr 8) and 0xFF)
        out.write(len and 0xFF)
        out.write(typeBytes)
        out.write(data)
        val crc = CRC32()
        crc.update(typeBytes)
        crc.update(data)
        val crcVal = crc.value.toInt()
        out.write((crcVal ushr 24) and 0xFF)
        out.write((crcVal ushr 16) and 0xFF)
        out.write((crcVal ushr 8) and 0xFF)
        out.write(crcVal and 0xFF)
    }

    private fun buildGifBytes(frameCount: Int, includeTrailer: Boolean, truncateLastFrame: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(2, 0, 2, 0, 0x80.toByte(), 0, 0))
        out.write(byteArrayOf(0, 0, 0, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11))
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(3, 1, 0, 0, 0))
        for (i in 0 until frameCount) {
            out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x04, 10, 0, 0, 0))
            out.write(byteArrayOf(0x2C, 0, 0, 0, 0, 2, 0, 2, 0, 0))
            if (truncateLastFrame && i == frameCount - 1) {
                out.write(byteArrayOf(2, 2, 0x84.toByte(), 0x00))
            } else {
                out.write(byteArrayOf(2, 4, 0x84.toByte(), 0x8F.toByte(), 0xA9.toByte(), 0x05, 0))
            }
        }
        if (includeTrailer) out.write(0x3B)
        return out.toByteArray()
    }
}
