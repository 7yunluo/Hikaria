// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.VoiceHoldReleaseAction
import im.yunluo7.hikaria.protocol.VoiceRecordingGesturePolicy
import im.yunluo7.hikaria.protocol.VoiceRecordingMode
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class VoiceRecordingPolicyTest {

    @Test
    fun recordingModePropertiesClassifyReadyAndCapturingCorrectly() {
        assertFalse(VoiceRecordingMode.IDLE.isActiveSession)
        assertFalse(VoiceRecordingMode.IDLE.isCapturing)

        assertTrue(VoiceRecordingMode.READY.isActiveSession)
        assertFalse(VoiceRecordingMode.READY.isCapturing)

        assertTrue(VoiceRecordingMode.HOLD_RECORDING.isActiveSession)
        assertTrue(VoiceRecordingMode.HOLD_RECORDING.isCapturing)

        assertTrue(VoiceRecordingMode.LOCKED.isActiveSession)
        assertTrue(VoiceRecordingMode.LOCKED.isCapturing)

        assertTrue(VoiceRecordingMode.PAUSED_PREVIEW.isActiveSession)
        assertFalse(VoiceRecordingMode.PAUSED_PREVIEW.isCapturing)
    }

    @Test
    fun evaluateDragTracksCancelLockDiagonalAndClamping() {
        val idle = VoiceRecordingGesturePolicy.evaluateDrag(
            dragX = 0f,
            dragY = 0f,
            cancelThresholdPx = 100f,
            lockThresholdPx = 60f,
        )
        assertEquals(0f, idle.cancelFraction)
        assertEquals(0f, idle.lockFraction)
        assertFalse(idle.inCancelZone)
        assertFalse(idle.shouldLockNow)

        val positive = VoiceRecordingGesturePolicy.evaluateDrag(
            dragX = 80f,
            dragY = 40f,
            cancelThresholdPx = 100f,
            lockThresholdPx = 60f,
        )
        assertEquals(0f, positive.cancelFraction)
        assertEquals(0f, positive.lockFraction)
        assertFalse(positive.inCancelZone)
        assertFalse(positive.shouldLockNow)

        val cancelSwipe = VoiceRecordingGesturePolicy.evaluateDrag(
            dragX = -110f,
            dragY = -20f,
            cancelThresholdPx = 100f,
            lockThresholdPx = 60f,
        )
        assertEquals(1f, cancelSwipe.cancelFraction)
        assertTrue(cancelSwipe.inCancelZone)
        assertFalse(cancelSwipe.shouldLockNow)

        val lockSwipe = VoiceRecordingGesturePolicy.evaluateDrag(
            dragX = -15f,
            dragY = -75f,
            cancelThresholdPx = 100f,
            lockThresholdPx = 60f,
        )
        assertEquals(1f, lockSwipe.lockFraction)
        assertFalse(lockSwipe.inCancelZone)
        assertTrue(lockSwipe.shouldLockNow)

        // Diagonal tie-break: when upDist >= leftDist and both reach threshold, lock wins
        val diagonalUpWins = VoiceRecordingGesturePolicy.evaluateDrag(
            dragX = -100f,
            dragY = -100f,
            cancelThresholdPx = 100f,
            lockThresholdPx = 60f,
        )
        assertTrue(diagonalUpWins.shouldLockNow)
        assertFalse(diagonalUpWins.inCancelZone)

        // When leftDist > upDist and both reach threshold, cancel wins
        val diagonalLeftWins = VoiceRecordingGesturePolicy.evaluateDrag(
            dragX = -120f,
            dragY = -100f,
            cancelThresholdPx = 100f,
            lockThresholdPx = 60f,
        )
        assertTrue(diagonalLeftWins.inCancelZone)
        assertFalse(diagonalLeftWins.shouldLockNow)
    }

    @Test
    fun resolveReleaseHandlesTapHoldBoundarySlopAndCancel() {
        assertEquals(
            VoiceHoldReleaseAction.LOCK_FOR_HANDS_FREE,
            VoiceRecordingGesturePolicy.resolveRelease(
                heldDurationMs = 279L,
                dragDistancePx = 5f,
                tapSlopPx = 24f,
                inCancelZone = false,
            ),
        )

        assertEquals(
            VoiceHoldReleaseAction.SEND,
            VoiceRecordingGesturePolicy.resolveRelease(
                heldDurationMs = 280L,
                dragDistancePx = 5f,
                tapSlopPx = 24f,
                inCancelZone = false,
            ),
        )

        assertEquals(
            VoiceHoldReleaseAction.SEND,
            VoiceRecordingGesturePolicy.resolveRelease(
                heldDurationMs = 150L,
                dragDistancePx = 25f,
                tapSlopPx = 24f,
                inCancelZone = false,
            ),
        )

        assertEquals(
            VoiceHoldReleaseAction.CANCEL_TO_READY,
            VoiceRecordingGesturePolicy.resolveRelease(
                heldDurationMs = 100L,
                dragDistancePx = 0f,
                tapSlopPx = 24f,
                inCancelZone = true,
            ),
        )
    }

    @Test
    fun parseWavPcm16HandlesStreamingSentinelChunkSize() {
        val samples = shortArrayOf(1000, -1000, 2000, -2000)
        val wav = VoiceWaveformCodec.encodePcm16MonoWav(
            VoiceWaveformCodec.pcm16ShortsToBytes(samples),
            sampleRate = 24_000,
        )
        for (offset in listOf(4, 40)) {
            wav[offset] = 0xFF.toByte()
            wav[offset + 1] = 0xFF.toByte()
            wav[offset + 2] = 0xFF.toByte()
            wav[offset + 3] = 0xFF.toByte()
        }
        val parsed = VoiceWaveformCodec.parseWavPcm16(wav)
        assertNotNull(parsed)
        assertEquals(4, parsed.samples.size)
        assertEquals(1000.toShort(), parsed.samples[0])
        assertEquals((-2000).toShort(), parsed.samples[3])
    }

    @Test
    fun streamingResamplerPreservesContinuousChunkTiming() {
        val samples = ShortArray(4_410) { index ->
            ((index * 37) % 20_000 - 10_000).toShort()
        }
        val expected = VoiceWaveformCodec.resamplePcm16Mono(samples, fromRate = 44_100, toRate = 24_000)
        val resampler = VoiceWaveformCodec.StreamingPcm16MonoResampler(44_100, 24_000)
        val actual = ArrayList<Short>(expected.size)
        var offset = 0
        while (offset < samples.size) {
            val end = (offset + 441).coerceAtMost(samples.size)
            resampler.process(samples.copyOfRange(offset, end)).forEach(actual::add)
            offset = end
        }
        resampler.finish().forEach(actual::add)

        val actualArray = actual.toShortArray()
        val firstDifferent = expected.indices.firstOrNull { it >= actualArray.size || expected[it] != actualArray[it] } ?:
            actualArray.indices.firstOrNull { it >= expected.size }
        assertTrue(
            expected.contentEquals(actualArray),
            "expected=${expected.size}, actual=${actualArray.size}, firstDifferent=$firstDifferent",
        )
    }

    @Test
    fun streamingResamplerHandlesUpsamplingAndIrregularChunks() {
        val rates = listOf(16_000, 48_000, 44_100)
        val chunkPattern = intArrayOf(1, 2, 1, 7, 13, 64, 1, 255)
        for (fromRate in rates) {
            val samples = ShortArray(2_003) { index ->
                (((index * 91) % 30_000) - 15_000).toShort()
            }
            val expected = VoiceWaveformCodec.resamplePcm16Mono(samples, fromRate = fromRate, toRate = 24_000)
            val resampler = VoiceWaveformCodec.StreamingPcm16MonoResampler(fromRate, 24_000)
            val actual = ArrayList<Short>(expected.size)
            var offset = 0
            var patternIdx = 0
            while (offset < samples.size) {
                val len = chunkPattern[patternIdx % chunkPattern.size].coerceAtMost(samples.size - offset)
                patternIdx++
                // Pad chunk buffer with sentinel values beyond sampleCount to verify sampleCount bounds.
                val padded = ShortArray(len + 3) { i ->
                    if (i < len) samples[offset + i] else Short.MAX_VALUE
                }
                resampler.process(padded, sampleCount = len).forEach(actual::add)
                offset += len
            }
            resampler.finish().forEach(actual::add)

            val actualArray = actual.toShortArray()
            assertEquals(expected.size, actualArray.size, "rate=$fromRate size mismatch")
            for (i in expected.indices) {
                val diff = kotlin.math.abs(expected[i].toInt() - actualArray[i].toInt())
                assertTrue(diff <= 1, "rate=$fromRate idx=$i expected=${expected[i]} actual=${actualArray[i]}")
            }
        }
    }
}
