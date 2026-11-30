// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.LocalCacheCodec
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.platform.DesktopVoiceRecorder
import im.yunluo7.hikaria.platform.PcmTimeStretcher
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.VOICE_SAMPLE_RATE
import im.yunluo7.hikaria.protocol.VoicePlaybackSpeed
import im.yunluo7.hikaria.protocol.VoiceRecordingMode
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class VoiceLogicTest {

    @Test
    fun wavEncodeAndParseRoundtripMonoAndUnknownChunks() {
        val sampleCount = VOICE_SAMPLE_RATE // 1 second
        val samples = ShortArray(sampleCount) { i ->
            (12000.0 * sin(2.0 * PI * 440.0 * i / VOICE_SAMPLE_RATE)).roundToInt().toShort()
        }
        val pcmBytes = VoiceWaveformCodec.pcm16ShortsToBytes(samples)
        val wav = VoiceWaveformCodec.encodePcm16MonoWav(pcmBytes, VOICE_SAMPLE_RATE)

        assertTrue(VoiceWaveformCodec.isWavHeader(wav))
        val decoded = VoiceWaveformCodec.parseWavPcm16(wav)
        assertNotNull(decoded)
        assertEquals(VOICE_SAMPLE_RATE, decoded!!.sampleRate)
        assertEquals(1000L, decoded.durationMs)
        assertArrayEquals(samples, decoded.samples)

        // Inject an unknown LIST chunk before data chunk and verify parser skips it
        val listPayload = byteArrayOf(1, 2, 3, 4, 5, 6)
        val out = ByteArrayOutputStream()
        out.write(wav, 0, 36) // RIFF + fmt
        out.write("LIST".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(6, 0, 0, 0))
        out.write(listPayload)
        out.write(wav, 36, wav.size - 36)
        val modifiedWav = out.toByteArray()
        val decodedWithExtraChunk = VoiceWaveformCodec.parseWavPcm16(modifiedWav)
        assertNotNull(decodedWithExtraChunk)
        assertArrayEquals(samples, decodedWithExtraChunk!!.samples)
    }

    @Test
    fun wavParseDownmixesStereoToMono() {
        val frames = 100
        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        val dataSize = frames * 4
        val riffSize = 36 + dataSize
        out.write(byteArrayOf((riffSize and 0xFF).toByte(), ((riffSize ushr 8) and 0xFF).toByte(), 0, 0))
        out.write("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(16, 0, 0, 0)) // PCM chunk size
        out.write(byteArrayOf(1, 0)) // PCM format
        out.write(byteArrayOf(2, 0)) // stereo
        out.write(byteArrayOf(0xC0.toByte(), 0x5D, 0, 0)) // 24000 Hz
        out.write(byteArrayOf(0, 0, 0, 0)) // byte rate (unused by parser)
        out.write(byteArrayOf(4, 0)) // block align
        out.write(byteArrayOf(16, 0)) // 16-bit
        out.write("data".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf((dataSize and 0xFF).toByte(), ((dataSize ushr 8) and 0xFF).toByte(), 0, 0))
        for (i in 0 until frames) {
            // L = 1000, R = 3000 -> mono = 2000
            out.write(byteArrayOf(0xE8.toByte(), 0x03, 0xB8.toByte(), 0x0B))
        }
        val parsed = VoiceWaveformCodec.parseWavPcm16(out.toByteArray())
        assertNotNull(parsed)
        assertEquals(frames, parsed!!.samples.size)
        assertEquals(2000.toShort(), parsed.samples[0])
    }

    @Test
    fun waveformComputesSilenceDotsAndSpeechPeaks() {
        val total = VOICE_SAMPLE_RATE * 2
        val samples = ShortArray(total) { idx ->
            if (idx < VOICE_SAMPLE_RATE / 2) {
                20 // quiet intro -> silence dots (0)
            } else {
                (16000.0 * sin(2.0 * PI * 320.0 * idx / VOICE_SAMPLE_RATE)).roundToInt().toShort()
            }
        }
        val wave = VoiceWaveformCodec.computeWaveformFromPcm16(samples, barCount = 100)
        assertEquals(100, wave.size)
        assertTrue(wave.take(20).all { it == 0 })
        assertTrue(wave.drop(30).any { it in 10..31 })
        assertTrue(wave.all { it in 0..31 })

        val resampled = VoiceWaveformCodec.resampleWaveform(wave, 40)
        assertEquals(40, resampled.size)
        assertTrue(resampled.take(6).all { it == 0f })
        assertTrue(resampled.drop(15).any { it > 0.3f })
    }

    @Test
    fun formattingAndSpeedHelpersBehaveAsExpected() {
        assertEquals("00:00", VoiceWaveformCodec.formatVoiceDuration(0L))
        assertEquals("00:02", VoiceWaveformCodec.formatVoiceDuration(2100L))
        assertEquals("01:05", VoiceWaveformCodec.formatVoiceDuration(65_000L))
        assertEquals("1:01:05", VoiceWaveformCodec.formatVoiceDuration(3_665_000L))

        assertEquals("0:00.0", VoiceWaveformCodec.formatRecordingTimer(0L))
        assertEquals("0:02.4", VoiceWaveformCodec.formatRecordingTimer(2450L))

        val wShort = VoiceWaveformCodec.computeVoiceWaveformWidthDp(1_000L)
        val wMid = VoiceWaveformCodec.computeVoiceWaveformWidthDp(16_000L)
        val wLong = VoiceWaveformCodec.computeVoiceWaveformWidthDp(60_000L)
        assertEquals(136f, wShort, 0.01f)
        assertTrue(wMid > wShort && wMid < wLong)
        assertEquals(216f, wLong, 0.01f)

        assertEquals(VoicePlaybackSpeed.X1_5, VoicePlaybackSpeed.X1.next())
        assertEquals(VoicePlaybackSpeed.X2, VoicePlaybackSpeed.X1_5.next())
        assertEquals(VoicePlaybackSpeed.X1, VoicePlaybackSpeed.X2.next())
    }

    @Test
    fun findNextVoiceMessageMatchesConsecutiveOnly() {
        val v1 = Message(
            id = "1",
            roomId = 1L,
            senderId = 10L,
            username = "A",
            content = "",
            timestamp = "07:00",
            time = 1000L,
            files = listOf(MessageFile(type = "audio/ogg", url = "https://a/1.ogg")),
        )
        val sys = Message(
            id = "sys",
            roomId = 1L,
            senderId = 0L,
            username = "",
            content = "sys",
            timestamp = "07:01",
            time = 1500L,
            system = true,
        )
        val v2 = Message(
            id = "2",
            roomId = 1L,
            senderId = 10L,
            username = "A",
            content = "",
            timestamp = "07:02",
            time = 2000L,
            files = listOf(MessageFile(type = "audio/ogg", url = "https://a/2.ogg")),
        )
        val text = Message(
            id = "3",
            roomId = 1L,
            senderId = 10L,
            username = "A",
            content = "hello",
            timestamp = "07:03",
            time = 3000L,
        )
        val v3 = Message(
            id = "4",
            roomId = 1L,
            senderId = 10L,
            username = "A",
            content = "",
            timestamp = "07:04",
            time = 4000L,
            files = listOf(MessageFile(type = "audio/ogg", url = "decoding")),
        )

        val msgs = listOf(v1, sys, v2, text, v3)
        val afterV1 = VoiceWaveformCodec.findNextVoiceMessage(msgs, "1")
        assertNotNull(afterV1)
        assertEquals("2", afterV1!!.first.id)

        // Stops at text message (non-consecutive)
        assertNull(VoiceWaveformCodec.findNextVoiceMessage(msgs, "2"))
        // Stops if next voice is still decoding
        assertNull(VoiceWaveformCodec.findNextVoiceMessage(listOf(v2, v3), "2"))
    }

    @Test
    fun bridgeAudioPayloadIncludesFileMetaWithoutPathAndPreservesRenewWaveform() {
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -12345L,
            content = "",
            mediaBase64 = listOf("data:audio/wav;base64,AAAA" to "audio/wav"),
            audioFileMeta = "audio/wav" to 4096L,
        )
        val media = payload.getJSONArray("media")
        assertEquals(1, media.length())
        assertEquals("audio/wav", media.getJSONObject(0).getString("type"))
        val fileObj = payload.getJSONObject("file")
        assertEquals("audio/wav", fileObj.getString("type"))
        assertEquals(4096L, fileObj.getLong("size"))
        assertFalse(fileObj.has("path"))

        val existing = Message(
            id = "m1",
            roomId = 1L,
            senderId = 2L,
            username = "U",
            content = "[语音解码中]",
            timestamp = "07:47",
            time = 1000L,
            files = listOf(
                MessageFile(
                    type = "audio/ogg",
                    url = "decoding",
                    fid = "f1",
                    durationSec = 2,
                    waveform = listOf(0, 5, 18, 29),
                ),
            ),
        )
        val renewPartial = JSONObject().apply {
            put("content", "")
            put(
                "file",
                JSONObject().apply {
                    put("type", "audio/ogg")
                    put("url", "abc.ogg")
                    put("fid", "f1")
                },
            )
        }
        val merged = BridgeJsonMapper.mergeRenewMessage(existing, renewPartial, "https://bridge.local")
        assertEquals("https://bridge.local/records/abc.ogg", merged.files[0].url)
        assertEquals(2, merged.files[0].durationSec)
        assertEquals(listOf(0, 5, 18, 29), merged.files[0].waveform)
    }

    @Test
    fun localCacheCodecPreservesMessageFileWaveformAndDuration() {
        val original = Message(
            id = "v100",
            roomId = -10L,
            senderId = 99L,
            username = "Alice",
            content = "",
            timestamp = "07:47",
            time = 123456L,
            isSelf = true,
            files = listOf(
                MessageFile(
                    type = "audio/wav",
                    url = "https://example.com/v100.wav",
                    durationSec = 4,
                    waveform = listOf(0, 0, 7, 19, 31, 12),
                ),
            ),
        )
        val encoded = LocalCacheCodec.encodeMessage(original)
        val decoded = LocalCacheCodec.decodeMessage(encoded)
        assertNotNull(decoded)
        assertEquals(4, decoded!!.files[0].durationSec)
        assertEquals(listOf(0, 0, 7, 19, 31, 12), decoded.files[0].waveform)
    }

    @Test
    fun wsolaTimeStretcherProducesExpectedSpeedRatios() {
        val samples = ShortArray(VOICE_SAMPLE_RATE * 2) { i ->
            (10000.0 * sin(2.0 * PI * 300.0 * i / VOICE_SAMPLE_RATE)).roundToInt().toShort()
        }
        val x1 = PcmTimeStretcher.stretch(samples, 1.0f)
        val x15 = PcmTimeStretcher.stretch(samples, 1.5f)
        val x2 = PcmTimeStretcher.stretch(samples, 2.0f)

        assertEquals(samples.size, x1.size)
        val ratio15 = x15.size.toDouble() / samples.size.toDouble()
        val ratio2 = x2.size.toDouble() / samples.size.toDouble()
        assertTrue("1.5x ratio was $ratio15", ratio15 in 0.58..0.75)
        assertTrue("2.0x ratio was $ratio2", ratio2 in 0.42..0.58)

        val stream = PcmTimeStretcher.StreamProcessor(VOICE_SAMPLE_RATE)
        val buf = ByteArray(stream.hopOut * 2)
        var cursor = 0
        var totalOutBytes = 0
        while (cursor < samples.size) {
            val (written, next) = stream.step(samples, cursor, 1.5f, buf)
            assertTrue(next > cursor)
            totalOutBytes += written
            cursor = next
        }
        val streamRatio = (totalOutBytes / 2).toDouble() / samples.size.toDouble()
        assertTrue("Stream 1.5x ratio was $streamRatio", streamRatio in 0.58..0.75)
    }

    @Test
    fun desktopVoiceRecorderStandbyStateTransitionsDoNotCaptureUntilStart() {
        val recorder = DesktopVoiceRecorder()
        assertEquals(VoiceRecordingMode.IDLE, recorder.mode)
        assertFalse(recorder.isRecording)

        recorder.enterReady()
        assertEquals(VoiceRecordingMode.READY, recorder.mode)
        assertFalse(recorder.isRecording)
        assertEquals(0L, recorder.elapsedMs)

        recorder.discardToReady()
        assertEquals(VoiceRecordingMode.READY, recorder.mode)
        assertFalse(recorder.isRecording)

        val tooShort = recorder.finishForSend()
        assertTrue(tooShort.isFailure)
        assertEquals("录音时间太短", tooShort.exceptionOrNull()?.message)
        assertEquals(VoiceRecordingMode.READY, recorder.mode)
        assertFalse(recorder.isRecording)

        recorder.cancel()
        assertEquals(VoiceRecordingMode.IDLE, recorder.mode)
        assertFalse(recorder.isRecording)
    }
}
