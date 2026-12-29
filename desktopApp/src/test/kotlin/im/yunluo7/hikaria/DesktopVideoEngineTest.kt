// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.graphics.asSkiaBitmap
import im.yunluo7.hikaria.platform.DesktopVideoEngine
import im.yunluo7.hikaria.platform.DesktopVideoInfo
import im.yunluo7.hikaria.platform.DesktopVideoPlaybackSession
import im.yunluo7.hikaria.platform.FramePacingDecision
import im.yunluo7.hikaria.platform.PcmFrameAligner
import im.yunluo7.hikaria.platform.PlaybackQualityTier
import im.yunluo7.hikaria.platform.VideoFramePacer
import im.yunluo7.hikaria.platform.VideoPlaybackClock
import im.yunluo7.hikaria.ui.chat.clampVideoSeekTargetMs
import im.yunluo7.hikaria.ui.chat.formatDesktopVideoSpeedLabel
import im.yunluo7.hikaria.ui.chat.nextDesktopVideoSpeed
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class DesktopVideoEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseFfprobeJsonHandlesNormalRotatedAndAudioFreeStreams() {
        val landscapeJson = """
            {
              "streams": [
                {
                  "codec_type": "video",
                  "width": 1920,
                  "height": 1080,
                  "avg_frame_rate": "30000/1001",
                  "duration": "12.500"
                },
                {
                  "codec_type": "audio",
                  "codec_name": "aac"
                }
              ],
              "format": {
                "duration": "12.520",
                "size": "4567890"
              }
            }
        """.trimIndent()
        val normal = DesktopVideoEngine.parseFfprobeJson(landscapeJson)
        assertNotNull(normal)
        assertEquals(1920, normal!!.width)
        assertEquals(1080, normal.height)
        assertEquals(12_500L, normal.durationMs)
        assertEquals(29.97, normal.fps, 0.05)
        assertTrue(normal.hasAudio)
        assertEquals(4_567_890L, normal.fileSizeBytes)

        val rotatedSideDataJson = """
            {
              "streams": [
                {
                  "codec_type": "video",
                  "width": 1920,
                  "height": 1080,
                  "r_frame_rate": "60/1",
                  "side_data_list": [
                    { "side_data_type": "Display Matrix", "rotation": -90 }
                  ]
                }
              ],
              "format": {
                "duration": "4.0",
                "size": "12345"
              }
            }
        """.trimIndent()
        val portrait = DesktopVideoEngine.parseFfprobeJson(rotatedSideDataJson)
        assertNotNull(portrait)
        assertEquals(1080, portrait!!.width)
        assertEquals(1920, portrait.height)
        assertFalse(portrait.hasAudio)
        assertEquals(60.0, portrait.fps, 0.01)
        assertEquals(4_000L, portrait.durationMs)

        val legacyTagRotateJson = """
            {
              "streams": [
                {
                  "codec_type": "video",
                  "width": 1280,
                  "height": 720,
                  "tags": { "rotate": "270" }
                }
              ],
              "format": { "duration": "2.0" }
            }
        """.trimIndent()
        val tagRotated = DesktopVideoEngine.parseFfprobeJson(legacyTagRotateJson)
        assertNotNull(tagRotated)
        assertEquals(720, tagRotated!!.width)
        assertEquals(1280, tagRotated.height)

        assertNull(DesktopVideoEngine.parseFfprobeJson("{broken-json"))
        assertNull(DesktopVideoEngine.parseFfprobeJson("""{"streams":[{"codec_type":"audio"}]}"""))
    }

    @Test
    fun parseFfmpegProbeStderrHandlesNormalRotatedAndAudioFreeStreams() {
        val landscapeStderr = """
            Input #0, mov,mp4,m4a,3gp,3g2,mj2, from 'sample.mp4':
              Duration: 00:00:12.50, start: 0.000000, bitrate: 2923 kb/s
              Stream #0:0[0x1](und): Video: h264 (High) (avc1 / 0x31637661), yuv420p(progressive), 1920x1080 [SAR 1:1 DAR 16:9], 2790 kb/s, 29.97 fps, 29.97 tbr, 30k tbn
              Stream #0:1[0x2](und): Audio: aac (LC) (mp4a / 0x6134706D), 44100 Hz, stereo, fltp, 128 kb/s
            At least one output file must be specified
        """.trimIndent()
        val normal = DesktopVideoEngine.parseFfmpegProbeStderr(landscapeStderr)
        assertNotNull(normal)
        assertEquals(1920, normal!!.width)
        assertEquals(1080, normal.height)
        assertEquals(12_500L, normal.durationMs)
        assertEquals(29.97, normal.fps, 0.05)
        assertTrue(normal.hasAudio)

        val portraitStderr = """
            Input #0, mov,mp4, from 'vertical.mp4':
              Duration: 00:00:04.00, start: 0.000000, bitrate: 1500 kb/s
              Stream #0:0[0x1]: Video: hevc (Main), yuv420p(tv), 1920x1080, 60 fps, 60 tbr
                Side data:
                  displaymatrix: rotation of -90.00 degrees
        """.trimIndent()
        val portrait = DesktopVideoEngine.parseFfmpegProbeStderr(portraitStderr)
        assertNotNull(portrait)
        assertEquals(1080, portrait!!.width)
        assertEquals(1920, portrait.height)
        assertEquals(4_000L, portrait.durationMs)
        assertEquals(60.0, portrait.fps, 0.01)
        assertFalse(portrait.hasAudio)

        val legacyTagStderr = """
            Input #0, mov,mp4, from 'legacy.mp4':
              Duration: 00:00:02.00, start: 0.000000
              Stream #0:0(und): Video: h264, yuv420p, 1280x720, 24 tbr
                Metadata:
                  rotate          : 270
        """.trimIndent()
        val legacy = DesktopVideoEngine.parseFfmpegProbeStderr(legacyTagStderr)
        assertNotNull(legacy)
        assertEquals(720, legacy!!.width)
        assertEquals(1280, legacy.height)
        assertEquals(24.0, legacy.fps, 0.01)

        assertNull(DesktopVideoEngine.parseFfmpegProbeStderr("no streams here"))
        assertNull(
            DesktopVideoEngine.parseFfmpegProbeStderr(
                "Stream #0:0: Audio: aac, 44100 Hz, stereo",
            ),
        )
    }

    @Test
    fun clampAtempoAndPlaybackDimensionAndViewerHelpersWorkCorrectly() {
        assertEquals("atempo=1.0", DesktopVideoEngine.clampAtempoFilter(1.0f))
        assertEquals("atempo=0.500", DesktopVideoEngine.clampAtempoFilter(0.5f))
        assertEquals("atempo=1.500", DesktopVideoEngine.clampAtempoFilter(1.5f))
        assertEquals("atempo=2.000", DesktopVideoEngine.clampAtempoFilter(2.0f))
        assertEquals("atempo=0.500,atempo=0.500", DesktopVideoEngine.clampAtempoFilter(0.25f))
        assertEquals("atempo=2.000,atempo=2.000", DesktopVideoEngine.clampAtempoFilter(4.0f))

        assertEquals(1280 to 720, DesktopVideoEngine.computePlaybackDimensions(1920, 1080))
        assertEquals(720 to 1280, DesktopVideoEngine.computePlaybackDimensions(1080, 1920))
        assertEquals(854 to 480, DesktopVideoEngine.computePlaybackDimensions(854, 480))
        assertEquals(640 to 360, DesktopVideoEngine.computePlaybackDimensions(0, 0))

        assertEquals(0L, clampVideoSeekTargetMs(-500L, 10_000L))
        assertEquals(6_000L, clampVideoSeekTargetMs(6_000L, 10_000L))
        assertEquals(10_000L, clampVideoSeekTargetMs(15_000L, 10_000L))

        assertEquals(1.25f, nextDesktopVideoSpeed(1.0f), 0.01f)
        assertEquals(0.5f, nextDesktopVideoSpeed(2.0f), 0.01f)
        assertEquals("1.25x", formatDesktopVideoSpeedLabel(1.25f))
        assertEquals("2x", formatDesktopVideoSpeedLabel(2.0f))
    }

    @Test
    fun ffmpegSmokeTestProbesExtractsPosterAndCompressesSyntheticVideo() = runBlocking {
        val ffmpeg = DesktopVideoEngine.findExecutable("ffmpeg") ?: return@runBlocking

        val src = File(tempFolder.root, "synthetic.mp4")
        val genProc = ProcessBuilder(
            ffmpeg,
            "-y",
            "-f", "lavfi",
            "-i", "testsrc=size=1920x1080:rate=24:duration=1",
            "-c:v", "libx264",
            "-pix_fmt", "yuv420p",
            src.absolutePath,
        ).redirectErrorStream(true).start()
        genProc.inputStream.readBytes()
        if (!genProc.waitFor(15, TimeUnit.SECONDS) || genProc.exitValue() != 0 || !src.exists()) {
            return@runBlocking
        }

        val info = DesktopVideoEngine.probeVideo(src.absolutePath)
        assertNotNull(info)
        assertEquals(1920, info!!.width)
        assertEquals(1080, info.height)
        assertTrue(info.durationMs in 700L..1400L)

        val posterFile = File(tempFolder.root, "poster.jpg")
        assertTrue(DesktopVideoEngine.extractPosterJpeg(src.absolutePath, posterFile, maxEdge = 720))
        assertTrue(posterFile.exists() && posterFile.length() > 0L)

        val compressed = File(tempFolder.root, "compressed.mp4")
        val compRes = DesktopVideoEngine.compressVideo(src, compressed, totalDurationMs = info.durationMs)
        assertTrue(compRes.isSuccess)
        assertTrue(compressed.exists() && compressed.length() > 0L)

        val compInfo = DesktopVideoEngine.probeVideo(compressed.absolutePath)
        assertNotNull(compInfo)
        assertEquals(1280, compInfo!!.width)
        assertEquals(720, compInfo.height)
    }

    @Test
    fun pcmFrameAlignerPreservesCompleteStereoFramesAcrossOddAndUnalignedReads() {
        val aligner = PcmFrameAligner(frameSize = 4)
        val source = ByteArray(24) { (it + 1).toByte() }
        val chunkSizes = listOf(1, 2, 3, 5, 6, 7) // sum = 24, hits mod 4 == 1, 2, 3, 0
        val emitted = java.io.ByteArrayOutputStream()
        val outBuf = ByteArray(32)
        var offset = 0
        for (size in chunkSizes) {
            val chunk = source.copyOfRange(offset, offset + size)
            offset += size
            val alignedLen = aligner.alignInto(chunk, chunk.size, outBuf)
            assertEquals("Emitted bytes must be whole 4-byte stereo frames", 0, alignedLen % 4)
            if (alignedLen > 0) {
                emitted.write(outBuf, 0, alignedLen)
            }
        }
        assertTrue(
            "Concatenated aligned frames must match source byte-for-byte",
            source.contentEquals(emitted.toByteArray()),
        )
    }

    @Test
    fun windowsBundledFfmpegInAppResourcesBinTakesPrecedenceOverPathAndDetectsBundled() {
        val resDir = tempFolder.newFolder("win-app-resources")
        val binDir = File(resDir, "bin").apply { mkdirs() }
        val bundledFfmpeg = File(binDir, "ffmpeg.exe").apply {
            writeBytes(byteArrayOf(0x4D, 0x5A))
            setExecutable(true)
        }
        val bundledFfprobe = File(binDir, "ffprobe.exe").apply {
            writeBytes(byteArrayOf(0x4D, 0x5A))
            setExecutable(true)
        }
        val customDir = tempFolder.newFolder("custom-ffmpeg")
        val customFfmpeg = File(customDir, "ffmpeg.exe").apply {
            writeBytes(byteArrayOf(0x4D, 0x5A))
            setExecutable(true)
        }
        val customFfprobe = File(customDir, "ffprobe.exe").apply {
            writeBytes(byteArrayOf(0x4D, 0x5A))
            setExecutable(true)
        }

        val resolvedFfmpeg = DesktopVideoEngine.findExecutableInPaths(
            bin = "ffmpeg",
            osName = "Windows 11",
            customPath = null,
            appResourcesDir = resDir.absolutePath,
            pathLookup = { "C:\\System\\ffmpeg.exe" },
        )
        val resolvedFfprobe = DesktopVideoEngine.findExecutableInPaths(
            bin = "ffprobe",
            osName = "Windows 11",
            customPath = null,
            appResourcesDir = resDir.absolutePath,
            pathLookup = { "C:\\System\\ffprobe.exe" },
        )
        assertEquals(bundledFfmpeg.absolutePath, resolvedFfmpeg)
        assertEquals(bundledFfprobe.absolutePath, resolvedFfprobe)
        assertTrue(DesktopVideoEngine.isBundledExecutable(resolvedFfmpeg, resDir.absolutePath))
        assertFalse(DesktopVideoEngine.isBundledExecutable(customFfmpeg.absolutePath, resDir.absolutePath))

        // Custom path still overrides bundled binaries
        val overriddenFfmpeg = DesktopVideoEngine.findExecutableInPaths(
            bin = "ffmpeg",
            osName = "Windows 11",
            customPath = customFfmpeg.absolutePath,
            appResourcesDir = resDir.absolutePath,
            pathLookup = { null },
        )
        val overriddenFfprobe = DesktopVideoEngine.findExecutableInPaths(
            bin = "ffprobe",
            osName = "Windows 11",
            customPath = customFfmpeg.absolutePath,
            appResourcesDir = resDir.absolutePath,
            pathLookup = { null },
        )
        assertEquals(customFfmpeg.absolutePath, overriddenFfmpeg)
        assertEquals(customFfprobe.absolutePath, overriddenFfprobe)
    }

    @Test
    fun computeEffectivePlaybackFpsAndFallbackTiersHandle60FpsAndSpeedScaling() {
        assertEquals(60.0, DesktopVideoEngine.computeEffectivePlaybackFps(60.0, 1.0f), 0.001)
        assertEquals(59.94, DesktopVideoEngine.computeEffectivePlaybackFps(60000.0 / 1001.0, 1.0f), 0.001)
        assertEquals(40.0, DesktopVideoEngine.computeEffectivePlaybackFps(60.0, 1.5f), 0.001)
        assertEquals(30.0, DesktopVideoEngine.computeEffectivePlaybackFps(60.0, 2.0f), 0.001)
        assertEquals(60.0, DesktopVideoEngine.computeEffectivePlaybackFps(60.0, 0.5f), 0.001)
        assertEquals(60.0, DesktopVideoEngine.computeEffectivePlaybackFps(120.0, 1.0f), 0.001)
        assertEquals(30.0, DesktopVideoEngine.computeEffectivePlaybackFps(30.0, 1.0f), 0.001)
        assertEquals(30.0, DesktopVideoEngine.computeEffectivePlaybackFps(60.0, 1.0f, maxDisplayFps = 30.0), 0.001)
        assertEquals(30.0, DesktopVideoEngine.computeEffectivePlaybackFps(Double.NaN, 1.0f), 0.001)
        assertEquals(30.0, DesktopVideoEngine.computeEffectivePlaybackFps(0.0, 1.0f), 0.001)

        val tier0 = PlaybackQualityTier()
        val tier1 = tier0.nextFallbackOrNull(sourceFps = 60.0, speed = 1.0f, videoWidth = 1920, videoHeight = 1080)
        assertEquals(PlaybackQualityTier(maxDisplayFps = 30.0, maxEdgePx = 1280), tier1)
        val tier2 = tier1!!.nextFallbackOrNull(sourceFps = 60.0, speed = 1.0f, videoWidth = 1920, videoHeight = 1080)
        assertEquals(PlaybackQualityTier(maxDisplayFps = 30.0, maxEdgePx = 720), tier2)
        assertNull(tier2!!.nextFallbackOrNull(sourceFps = 60.0, speed = 1.0f, videoWidth = 1920, videoHeight = 1080))

        // 30fps at 1.0x skips redundant 60->30fps step and reduces resolution directly.
        val tier30 = tier0.nextFallbackOrNull(sourceFps = 30.0, speed = 1.0f, videoWidth = 1920, videoHeight = 1080)
        assertEquals(PlaybackQualityTier(maxDisplayFps = 30.0, maxEdgePx = 720), tier30)
        assertNull(tier0.nextFallbackOrNull(sourceFps = 30.0, speed = 1.0f, videoWidth = 640, videoHeight = 360))
    }

    @Test
    fun videoPlaybackClockTracksAudioHardwareInterpolatesAndFallsBackCleanly() {
        val clock = VideoPlaybackClock(sampleRateHz = 48_000.0, maxAudioStallBeforeWallFallbackMs = 500.0)
        val t0 = 1_000_000_000L
        clock.start(t0)

        // Before audio frames advance, clock tracks monotonic wall time.
        assertEquals(20.0, clock.currentRealMs(t0 + 20_000_000L, audioFramesPlayed = 0L, audioActive = true), 0.05)

        // Audio hardware reports 100ms played (4800 frames @ 48 kHz) -> clock locks immediately.
        assertEquals(100.0, clock.currentRealMs(t0 + 30_000_000L, audioFramesPlayed = 4_800L, audioActive = true), 0.05)

        // Between driver position updates, smoothly interpolates forward with wall nanos.
        assertEquals(115.0, clock.currentRealMs(t0 + 45_000_000L, audioFramesPlayed = 4_800L, audioActive = true), 0.05)

        // Never jumps backward even if audio driver lags slightly behind interpolated value.
        assertEquals(115.0, clock.currentRealMs(t0 + 50_000_000L, audioFramesPlayed = 5_280L, audioActive = true), 0.05)

        // Advances cleanly when audio hardware moves ahead of last returned position (140ms = 6720 frames).
        assertEquals(140.0, clock.currentRealMs(t0 + 70_000_000L, audioFramesPlayed = 6_720L, audioActive = true), 0.05)

        // If driver frame position freezes past 500ms, falls back to wall clock without freezing video.
        assertEquals(540.0, clock.currentRealMs(t0 + 470_000_000L, audioFramesPlayed = 6_720L, audioActive = true), 0.05)
        assertEquals(690.0, clock.currentRealMs(t0 + 620_000_000L, audioFramesPlayed = 6_720L, audioActive = true), 0.05)

        // When audio track finishes early (audioActive = false), continues smoothly from last anchor.
        assertEquals(740.0, clock.currentRealMs(t0 + 670_000_000L, audioFramesPlayed = 6_720L, audioActive = false), 0.05)
    }

    @Test
    fun videoFramePacerKeeps60FpsInSyncByDroppingLateFramesWithoutSlowMotion() {
        val fps = 60.0
        val pacer = VideoFramePacer(effectiveMediaFps = fps, speed = 1.0f)
        var simulatedClockMs = 0.0
        var lastRenderedExpectedMs = 0.0
        val totalFrames = 120 // 2.0 seconds of 60fps video

        // Simulate a host where full Skia render costs 26ms (>16.67ms budget) while dropping costs 3ms.
        for (frameIndex in 0 until totalFrames) {
            val expectedRealMs = (frameIndex * 1000.0) / fps
            val decision = pacer.evaluate(
                frameIndex = frameIndex.toLong(),
                expectedRealMs = expectedRealMs,
                clockRealMs = simulatedClockMs,
                hasNewerQueuedFrame = true,
            )
            when (decision) {
                is FramePacingDecision.Drop -> simulatedClockMs += 3.0
                is FramePacingDecision.WaitThenRender -> {
                    simulatedClockMs = expectedRealMs + 26.0
                    lastRenderedExpectedMs = expectedRealMs
                }
                is FramePacingDecision.RenderNow -> {
                    simulatedClockMs += 26.0
                    lastRenderedExpectedMs = expectedRealMs
                }
            }
        }

        assertTrue("Expected late frames to be dropped at 60fps", pacer.totalDroppedFrames > 0L)
        assertTrue("Expected periodic frames to still render", pacer.totalRenderedFrames >= 30L)
        assertTrue(
            "Playback must stay near real-time 2000ms instead of slow-motion (~3120ms); actual=$simulatedClockMs",
            simulatedClockMs in 1900.0..2150.0,
        )
        assertTrue(
            "Rendered video position must track audio clock closely",
            abs(lastRenderedExpectedMs - simulatedClockMs) <= 60.0,
        )

        // Healthy 60fps pipeline (6ms/frame) drops zero frames and never requests fallback.
        val healthyPacer = VideoFramePacer(effectiveMediaFps = 60.0, speed = 1.0f)
        var healthyClockMs = 0.0
        for (i in 0 until 60) {
            val expectedMs = (i * 1000.0) / 60.0
            val decision = healthyPacer.evaluate(i.toLong(), expectedMs, healthyClockMs, hasNewerQueuedFrame = false)
            assertFalse("Healthy 60fps pipeline should not drop frame $i", decision is FramePacingDecision.Drop)
            healthyClockMs = maxOf(healthyClockMs, expectedMs) + 6.0
        }
        assertEquals(0L, healthyPacer.totalDroppedFrames)
        assertFalse(healthyPacer.shouldFallbackAndResync)

        // Transient lag spike that recovers does not trigger fallback; sustained decoder overload does.
        val overloadPacer = VideoFramePacer(effectiveMediaFps = 60.0, speed = 1.0f)
        overloadPacer.evaluate(frameIndex = 1L, expectedRealMs = 100.0, clockRealMs = 500.0, hasNewerQueuedFrame = false)
        assertFalse(overloadPacer.shouldFallbackAndResync)
        // Recovers below 120ms -> resets sustained window.
        overloadPacer.evaluate(frameIndex = 2L, expectedRealMs = 550.0, clockRealMs = 600.0, hasNewerQueuedFrame = false)
        assertFalse(overloadPacer.shouldFallbackAndResync)
        // Now sustains >350ms lag for >=600ms -> triggers fallback & resync.
        overloadPacer.evaluate(frameIndex = 3L, expectedRealMs = 600.0, clockRealMs = 1000.0, hasNewerQueuedFrame = false)
        assertFalse(overloadPacer.shouldFallbackAndResync)
        overloadPacer.evaluate(frameIndex = 4L, expectedRealMs = 1000.0, clockRealMs = 1650.0, hasNewerQueuedFrame = false)
        assertTrue(overloadPacer.shouldFallbackAndResync)
    }

    @Test
    fun createFrameImageBitmapCopiesPixelsIndependentlyOfSourceBuffer() {
        val (pixFmt, colorType) = DesktopVideoEngine.resolveNativeVideoPixelFormat()
        val width = 4
        val height = 4
        val rowBytes = width * 4
        val pixels = ByteArray(width * height * 4)
        // Fill every pixel with R=0x12, G=0x34, B=0x56, A=0xFF in the resolved native byte order.
        for (i in 0 until width * height) {
            val base = i * 4
            if (colorType == ColorType.RGBA_8888) {
                assertEquals("rgba", pixFmt)
                pixels[base] = 0x12
                pixels[base + 1] = 0x34
                pixels[base + 2] = 0x56
                pixels[base + 3] = 0xFF.toByte()
            } else {
                assertEquals("bgra", pixFmt)
                assertEquals(ColorType.BGRA_8888, colorType)
                pixels[base] = 0x56
                pixels[base + 1] = 0x34
                pixels[base + 2] = 0x12
                pixels[base + 3] = 0xFF.toByte()
            }
        }

        val info = ImageInfo(width, height, colorType, ColorAlphaType.OPAQUE)
        val imageBitmap = DesktopVideoEngine.createFrameImageBitmap(info, pixels, rowBytes)
        // Mutate the pooled source buffer immediately after creating the bitmap.
        pixels.fill(0)

        assertEquals(width, imageBitmap.width)
        assertEquals(height, imageBitmap.height)
        val argb = imageBitmap.asSkiaBitmap().getColor(2, 2)
        assertEquals(0xFF123456.toInt(), argb)
    }

    @Test
    fun parseProbeOutputsPreferMainVideoStreamOverAttachedPicAndRejectTimebaseFps() {
        val ffprobeWithCoverAndTimebase = """
            {
              "streams": [
                {
                  "codec_type": "video",
                  "width": 512,
                  "height": 512,
                  "r_frame_rate": "90000/1",
                  "disposition": { "attached_pic": 1 }
                },
                {
                  "codec_type": "video",
                  "width": 1920,
                  "height": 1080,
                  "avg_frame_rate": "1000/1",
                  "r_frame_rate": "60/1",
                  "duration": "6.0"
                },
                {
                  "codec_type": "audio",
                  "codec_name": "aac"
                }
              ],
              "format": { "duration": "6.0", "size": "999999" }
            }
        """.trimIndent()
        val parsedJson = DesktopVideoEngine.parseFfprobeJson(ffprobeWithCoverAndTimebase)
        assertNotNull(parsedJson)
        assertEquals(1920, parsedJson!!.width)
        assertEquals(1080, parsedJson.height)
        assertEquals(60.0, parsedJson.fps, 0.01)
        assertTrue(parsedJson.hasAudio)

        val stderrWithCover = """
            Input #0, mov,mp4, from 'with_cover.mp4':
              Duration: 00:00:06.00, start: 0.000000, bitrate: 4000 kb/s
              Stream #0:0[0x1]: Video: mjpeg, yuvj420p, 512x512, 90k tbr (attached pic)
              Stream #0:1[0x2](und): Video: h264 (High), yuv420p, 1920x1080, 60 fps, 60 tbr, 15360 tbn
              Stream #0:2[0x3](und): Audio: aac, 48000 Hz, stereo, fltp
        """.trimIndent()
        val parsedStderr = DesktopVideoEngine.parseFfmpegProbeStderr(stderrWithCover)
        assertNotNull(parsedStderr)
        assertEquals(1920, parsedStderr!!.width)
        assertEquals(1080, parsedStderr.height)
        assertEquals(60.0, parsedStderr.fps, 0.01)
        assertTrue(parsedStderr.hasAudio)
    }

    @Test
    fun ffmpeg60FpsPlaybackSessionMaintainsRealTimeProgressAndCleansUp() = runBlocking {
        val ffmpeg = DesktopVideoEngine.findExecutable("ffmpeg") ?: return@runBlocking

        val src = File(tempFolder.root, "synthetic_60fps.mp4")
        val genProc = ProcessBuilder(
            ffmpeg,
            "-y",
            "-f", "lavfi",
            "-i", "testsrc2=size=1280x720:rate=60:duration=1.5",
            "-f", "lavfi",
            "-i", "sine=frequency=440:sample_rate=48000:duration=1.5",
            "-c:v", "libx264",
            "-preset", "ultrafast",
            "-pix_fmt", "yuv420p",
            "-c:a", "aac",
            "-shortest",
            src.absolutePath,
        ).redirectErrorStream(true).start()
        genProc.inputStream.readBytes()
        if (!genProc.waitFor(20, TimeUnit.SECONDS) || genProc.exitValue() != 0 || !src.exists()) {
            return@runBlocking
        }

        val info = DesktopVideoEngine.probeVideo(src.absolutePath)
            ?: DesktopVideoInfo(1280, 720, 1_500L, 60.0, true, src.length())
        assertEquals(60.0, info.fps, 0.5)

        val session = DesktopVideoPlaybackSession(src, info)
        try {
            session.updateMuted(true)
            session.start(autoPlay = true)

            val deadlineMs = System.currentTimeMillis() + 6_000L
            var firstFrameWallMs = 0L
            while (System.currentTimeMillis() < deadlineMs && !session.isEnded && session.playbackError == null) {
                if (firstFrameWallMs == 0L && session.currentFrame != null) {
                    firstFrameWallMs = System.currentTimeMillis()
                }
                delay(25L)
            }
            val finishedWallMs = System.currentTimeMillis()

            assertNull("Unexpected playback error: ${session.playbackError}", session.playbackError)
            assertNotNull("Expected rendered frame from 60fps playback", session.currentFrame)
            assertTrue("Expected 1.5s 60fps video to finish in real time", session.isEnded)
            assertTrue("Expected playback duration near 1.5s", session.positionMs >= 1_200L)
            if (firstFrameWallMs > 0L) {
                val playSpanMs = finishedWallMs - firstFrameWallMs
                assertTrue(
                    "60fps playback must not slow down significantly (playSpanMs=$playSpanMs)",
                    playSpanMs in 900L..2_400L,
                )
            }
        } finally {
            session.release()
        }
    }
}
