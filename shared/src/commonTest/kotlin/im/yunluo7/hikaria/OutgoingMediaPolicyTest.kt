// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.OutgoingImageAction
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.protocol.OutgoingVideoAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutgoingMediaPolicyTest {

    @Test
    fun decidesOriginalAndStandardImageActionsCorrectly() {
        // GIF always passes through
        assertEquals(
            OutgoingImageAction.PASSTHROUGH,
            OutgoingMediaPolicy.decideImageAction("image/gif", "image/gif", 3_000_000, 1200, sendOriginal = false),
        )
        assertEquals(
            OutgoingImageAction.PASSTHROUGH,
            OutgoingMediaPolicy.decideImageAction("image/gif", "image/gif", 10_000_000, 2400, sendOriginal = true),
        )

        // Large JPEG compresses under standard mode, passes through untouched under original mode (<= 28 MB)
        assertEquals(
            OutgoingImageAction.REENCODE_STANDARD,
            OutgoingMediaPolicy.decideImageAction("image/jpeg", "image/jpeg", 4_500_000, 4000, sendOriginal = false),
        )
        assertEquals(
            OutgoingImageAction.PASSTHROUGH,
            OutgoingMediaPolicy.decideImageAction("image/jpeg", "image/jpeg", 4_500_000, 4000, sendOriginal = true),
        )
        assertEquals(
            OutgoingImageAction.PASSTHROUGH,
            OutgoingMediaPolicy.decideImageAction("image/png", "image/png", 12_000_000, 5000, sendOriginal = true),
        )

        // Original image > 28 MB falls back to standard reencode
        assertEquals(
            OutgoingImageAction.REENCODE_STANDARD,
            OutgoingMediaPolicy.decideImageAction(
                "image/jpeg",
                "image/jpeg",
                OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES + 1,
                8000,
                sendOriginal = true,
            ),
        )

        // HEIC/HEIF reencodes at full resolution when sendOriginal=true, compressed when false
        assertEquals(
            OutgoingImageAction.REENCODE_ORIGINAL_HEIF,
            OutgoingMediaPolicy.decideImageAction("image/heic", "image/heif", 3_000_000, 4032, sendOriginal = true),
        )
        assertEquals(
            OutgoingImageAction.REENCODE_STANDARD,
            OutgoingMediaPolicy.decideImageAction("image/heic", "image/heif", 3_000_000, 4032, sendOriginal = false),
        )

        // Small JPEG/PNG <= 800KB and <= 2048px passes through even in standard mode
        assertEquals(
            OutgoingImageAction.PASSTHROUGH,
            OutgoingMediaPolicy.decideImageAction("image/jpeg", "image/jpeg", 500_000, 1600, sendOriginal = false),
        )

        // Sniffed container MIME takes precedence over caller-declared MIME
        assertEquals(
            OutgoingImageAction.REENCODE_STANDARD,
            OutgoingMediaPolicy.decideImageAction("image/jpeg", "image/bmp", 1_500_000, 1000, sendOriginal = true),
        )
        assertEquals(
            OutgoingImageAction.PASSTHROUGH,
            OutgoingMediaPolicy.decideImageAction("image/bmp", "image/jpeg", 1_500_000, 1000, sendOriginal = true),
        )

        // Animated HEIF/AVIF still reencodes rather than passing unsupported container bytes raw
        assertEquals(
            OutgoingImageAction.REENCODE_ORIGINAL_HEIF,
            OutgoingMediaPolicy.decideImageAction(
                "image/heif",
                "image/heif",
                2_000_000,
                3000,
                sendOriginal = true,
                isAnimated = true,
            ),
        )
        assertEquals(
            OutgoingImageAction.REENCODE_STANDARD,
            OutgoingMediaPolicy.decideImageAction("image/avif", "image/heif", 2_000_000, 3000, sendOriginal = false),
        )
    }

    @Test
    fun computesScaledPendingUploadTimeoutsForImagesAndVideos() {
        assertEquals(
            45_000L,
            OutgoingMediaPolicy.computePendingUploadTimeoutMs(
                byteSize = 512L * 1024L,
                isVideo = false,
                isOriginal = false,
            ),
        )
        assertEquals(
            90_000L,
            OutgoingMediaPolicy.computePendingUploadTimeoutMs(
                byteSize = 3L * 1024L * 1024L,
                isVideo = false,
                isOriginal = true,
            ),
        )
        assertEquals(
            180_000L,
            OutgoingMediaPolicy.computePendingUploadTimeoutMs(
                byteSize = 35L * 1024L * 1024L,
                isVideo = false,
                isOriginal = true,
            ),
        )
        assertEquals(
            60_000L,
            OutgoingMediaPolicy.computePendingUploadTimeoutMs(
                byteSize = 2L * 1024L * 1024L,
                isVideo = true,
                isOriginal = false,
            ),
        )
        assertEquals(
            300_000L,
            OutgoingMediaPolicy.computePendingUploadTimeoutMs(
                byteSize = 95L * 1024L * 1024L,
                isVideo = true,
                isOriginal = true,
            ),
        )
    }

    @Test
    fun normalizesVideoMimesFileNamesAndDurations() {
        assertEquals("video/mp4", OutgoingMediaPolicy.normalizeVideoMimeType("video/mp4; codecs=avc1", "clip.mp4"))
        assertEquals("video/quicktime", OutgoingMediaPolicy.normalizeVideoMimeType("application/octet-stream", "clip.MOV"))
        assertEquals("video/x-matroska", OutgoingMediaPolicy.normalizeVideoMimeType(null, "movie.mkv"))
        assertEquals("video/webm", OutgoingMediaPolicy.normalizeVideoMimeType("", "a.webm"))

        assertEquals("clip.mov", OutgoingMediaPolicy.ensureVideoFileName("clip.mov", "video/quicktime"))
        assertEquals("VID_123.mp4", OutgoingMediaPolicy.ensureVideoFileName("VID_123", "video/mp4"))

        assertEquals("00:08", OutgoingMediaPolicy.formatDurationClock(8_500L))
        assertEquals("01:23", OutgoingMediaPolicy.formatDurationClock(83_000L))
        assertEquals("1:02:05", OutgoingMediaPolicy.formatDurationClock(3_725_000L))
    }

    @Test
    fun decidesVideoActionComputesDimensionsAndDetectsRedundantCaptions() {
        assertEquals(
            OutgoingVideoAction.PASSTHROUGH,
            OutgoingMediaPolicy.decideVideoAction("video/mp4", 20_000_000L, 1920, 1080, sendOriginal = true),
        )
        assertEquals(
            OutgoingVideoAction.PASSTHROUGH,
            OutgoingMediaPolicy.decideVideoAction("video/mp4", 3_000_000L, 1280, 720, sendOriginal = false),
        )
        assertEquals(
            OutgoingVideoAction.COMPRESS,
            OutgoingMediaPolicy.decideVideoAction("video/mp4", 12_000_000L, 1920, 1080, sendOriginal = false),
        )
        assertEquals(
            OutgoingVideoAction.COMPRESS,
            OutgoingMediaPolicy.decideVideoAction("video/quicktime", 2_000_000L, 1280, 720, sendOriginal = false),
        )

        assertEquals(1280 to 720, OutgoingMediaPolicy.computeCompressedVideoDimensions(1920, 1080))
        assertEquals(720 to 1280, OutgoingMediaPolicy.computeCompressedVideoDimensions(1080, 1920))
        assertEquals(854 to 480, OutgoingMediaPolicy.computeCompressedVideoDimensions(854, 480))
        assertEquals(0 to 0, OutgoingMediaPolicy.computeCompressedVideoDimensions(0, 480))

        val vid = MessageFile(type = "video/mp4", url = "https://example.com/a.mp4", name = "VID_01.mp4")
        assertTrue(OutgoingMediaPolicy.isRedundantVideoFileNameContent("", listOf(vid)))
        assertTrue(OutgoingMediaPolicy.isRedundantVideoFileNameContent("  vid_01.mp4  ", listOf(vid)))
        assertFalse(OutgoingMediaPolicy.isRedundantVideoFileNameContent("看看这个视频", listOf(vid)))
    }
}
