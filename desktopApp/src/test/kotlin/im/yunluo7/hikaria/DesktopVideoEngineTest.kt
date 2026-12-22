// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.platform.DesktopVideoEngine
import im.yunluo7.hikaria.platform.PcmFrameAligner
import im.yunluo7.hikaria.ui.chat.clampVideoSeekTargetMs
import im.yunluo7.hikaria.ui.chat.formatDesktopVideoSpeedLabel
import im.yunluo7.hikaria.ui.chat.nextDesktopVideoSpeed
import kotlinx.coroutines.runBlocking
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
}
