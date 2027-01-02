// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

const val VOICE_SAMPLE_RATE = 24_000
const val MIN_VOICE_RECORD_MS = 600L
const val MAX_VOICE_RECORD_MS = 300_000L

enum class VoiceRecordingMode {
    IDLE,
    READY,
    HOLD_RECORDING,
    LOCKED,
    PAUSED_PREVIEW,
    ;

    val isCapturing: Boolean
        get() = this == HOLD_RECORDING || this == LOCKED

    val isActiveSession: Boolean
        get() = this != IDLE
}

enum class VoiceHoldReleaseAction {
    LOCK_FOR_HANDS_FREE,
    SEND,
    CANCEL_TO_READY,
}

data class VoiceHoldDragFeedback(
    val cancelFraction: Float,
    val lockFraction: Float,
    val inCancelZone: Boolean,
    val shouldLockNow: Boolean,
)

object VoiceRecordingGesturePolicy {
    const val TAP_TO_LOCK_MAX_DURATION_MS = 280L
    const val TAP_MAX_SLOP_DP = 24f
    const val CANCEL_SWIPE_THRESHOLD_DP = 84f
    const val LOCK_SWIPE_THRESHOLD_DP = 56f

    fun evaluateDrag(
        dragX: Float,
        dragY: Float,
        cancelThresholdPx: Float,
        lockThresholdPx: Float,
    ): VoiceHoldDragFeedback {
        val leftDist = if (dragX < 0f) -dragX else 0f
        val upDist = if (dragY < 0f) -dragY else 0f
        val safeCancel = cancelThresholdPx.coerceAtLeast(1f)
        val safeLock = lockThresholdPx.coerceAtLeast(1f)
        val cancelFraction = (leftDist / safeCancel).coerceIn(0f, 1f)
        val lockFraction = (upDist / safeLock).coerceIn(0f, 1f)
        val inCancelZone = leftDist >= safeCancel && leftDist > upDist
        val shouldLockNow = upDist >= safeLock && upDist >= leftDist
        return VoiceHoldDragFeedback(
            cancelFraction = cancelFraction,
            lockFraction = lockFraction,
            inCancelZone = inCancelZone,
            shouldLockNow = shouldLockNow,
        )
    }

    fun resolveRelease(
        heldDurationMs: Long,
        dragDistancePx: Float,
        tapSlopPx: Float,
        inCancelZone: Boolean,
    ): VoiceHoldReleaseAction = when {
        inCancelZone -> VoiceHoldReleaseAction.CANCEL_TO_READY
        heldDurationMs < TAP_TO_LOCK_MAX_DURATION_MS && dragDistancePx <= tapSlopPx ->
            VoiceHoldReleaseAction.LOCK_FOR_HANDS_FREE
        else -> VoiceHoldReleaseAction.SEND
    }
}

data class DecodedPcm(
    val samples: ShortArray,
    val sampleRate: Int,
    val durationMs: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedPcm) return false
        return sampleRate == other.sampleRate &&
            durationMs == other.durationMs &&
            samples.contentEquals(other.samples)
    }

    override fun hashCode(): Int {
        var result = samples.contentHashCode()
        result = 31 * result + sampleRate
        result = 31 * result + durationMs.hashCode()
        return result
    }
}

/**
 * Compact `List<Int>` backed by a single [ByteArray] (values `0..255`), saving ~73% heap
 * compared to `ArrayList<Int>` for voice waveform bars (`0..31`) while preserving standard
 * [List] equality and `hashCode()` semantics.
 */
@Immutable
class CompactWaveformList(
    private val bars: ByteArray,
) : AbstractList<Int>(), RandomAccess {
    override val size: Int get() = bars.size
    override fun get(index: Int): Int = bars[index].toInt() and 0xFF
}

@Immutable
data class VoiceAnalysisResult(
    val durationMs: Long,
    val waveform: List<Int>,
)

class RecordedVoicePayload @JvmOverloads constructor(
    val wavBytes: ByteArray,
    val mimeType: String,
    val durationMs: Long,
    val waveform: List<Int>,
    pcm: DecodedPcm? = null,
) {
    /**
     * When [wavBytes] already contains a valid WAV container, any redundant [pcm] `ShortArray`
     * passed by callers is dropped to avoid holding 2× audio bytes in RAM; reading [pcm] decodes
     * directly from [wavBytes] on demand.
     */
    private val explicitPcm: DecodedPcm? =
        if (pcm != null && !VoiceWaveformCodec.isWavHeader(wavBytes)) pcm else null

    val pcm: DecodedPcm
        get() = explicitPcm
            ?: VoiceWaveformCodec.parseWavPcm16(wavBytes)
            ?: DecodedPcm(ShortArray(0), VOICE_SAMPLE_RATE, durationMs)

    fun copy(
        wavBytes: ByteArray = this.wavBytes,
        mimeType: String = this.mimeType,
        durationMs: Long = this.durationMs,
        waveform: List<Int> = this.waveform,
        pcm: DecodedPcm? = this.explicitPcm,
    ): RecordedVoicePayload = RecordedVoicePayload(
        wavBytes = wavBytes,
        mimeType = mimeType,
        durationMs = durationMs,
        waveform = waveform,
        pcm = pcm,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecordedVoicePayload) return false
        return mimeType == other.mimeType &&
            durationMs == other.durationMs &&
            waveform == other.waveform &&
            explicitPcm == other.explicitPcm &&
            wavBytes.contentEquals(other.wavBytes)
    }

    override fun hashCode(): Int {
        var result = wavBytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + waveform.hashCode()
        if (explicitPcm != null) {
            result = 31 * result + explicitPcm.hashCode()
        }
        return result
    }

    override fun toString(): String =
        "RecordedVoicePayload(wavBytes=${wavBytes.size}B, mimeType=$mimeType, durationMs=$durationMs, waveformSize=${waveform.size})"
}

enum class VoicePlaybackSpeed(
    val rate: Float,
    val label: String,
) {
    X1(1.0f, "1x"),
    X1_5(1.5f, "1.5x"),
    X2(2.0f, "2x"),
    ;

    fun next(): VoicePlaybackSpeed = when (this) {
        X1 -> X1_5
        X1_5 -> X2
        X2 -> X1
    }

    companion object {
        fun fromRate(rate: Float): VoicePlaybackSpeed = when {
            rate >= 1.75f -> X2
            rate >= 1.25f -> X1_5
            else -> X1
        }
    }
}

object VoiceWaveformCodec {
    private const val SILENCE_RMS_THRESHOLD = 220.0
    private const val MIN_REF_PEAK_RMS = 2400.0

    fun encodePcm16MonoWav(
        pcmBytes: ByteArray,
        sampleRate: Int = VOICE_SAMPLE_RATE,
    ): ByteArray {
        val evenSize = pcmBytes.size and 1.inv()
        val byteRate = sampleRate * 2
        val totalDataLen = 36 + evenSize
        val out = ByteArray(44 + evenSize)

        // RIFF header
        out[0] = 'R'.code.toByte()
        out[1] = 'I'.code.toByte()
        out[2] = 'F'.code.toByte()
        out[3] = 'F'.code.toByte()
        writeIntLE(out, 4, totalDataLen)
        out[8] = 'W'.code.toByte()
        out[9] = 'A'.code.toByte()
        out[10] = 'V'.code.toByte()
        out[11] = 'E'.code.toByte()

        // fmt subchunk
        out[12] = 'f'.code.toByte()
        out[13] = 'm'.code.toByte()
        out[14] = 't'.code.toByte()
        out[15] = ' '.code.toByte()
        writeIntLE(out, 16, 16) // PCM subchunk size
        writeShortLE(out, 20, 1) // AudioFormat = 1 (PCM)
        writeShortLE(out, 22, 1) // NumChannels = 1
        writeIntLE(out, 24, sampleRate)
        writeIntLE(out, 28, byteRate)
        writeShortLE(out, 32, 2) // BlockAlign = 2
        writeShortLE(out, 34, 16) // BitsPerSample = 16

        // data subchunk
        out[36] = 'd'.code.toByte()
        out[37] = 'a'.code.toByte()
        out[38] = 't'.code.toByte()
        out[39] = 'a'.code.toByte()
        writeIntLE(out, 40, evenSize)
        if (evenSize > 0) {
            System.arraycopy(pcmBytes, 0, out, 44, evenSize)
        }
        return out
    }

    fun isWavHeader(bytes: ByteArray): Boolean =
        bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()

    fun parseWavPcm16(wavBytes: ByteArray): DecodedPcm? {
        if (!isWavHeader(wavBytes)) return null
        var pos = 12
        var audioFormat = 0
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0

        while (pos + 8 <= wavBytes.size) {
            val chunkTag = readIntLE(wavBytes, pos)
            val chunkSize = readIntLE(wavBytes, pos + 4).toLong() and 0xFFFFFFFFL
            val chunkStart = pos + 8
            if (chunkStart > wavBytes.size) break
            val available = wavBytes.size - chunkStart
            val clampedSize = minOf(chunkSize, available.toLong()).toInt()

            when (chunkTag) {
                WAV_TAG_FMT -> {
                    if (clampedSize >= 16) {
                        audioFormat = readUShortLE(wavBytes, chunkStart)
                        channels = readUShortLE(wavBytes, chunkStart + 2)
                        sampleRate = readIntLE(wavBytes, chunkStart + 4)
                        bitsPerSample = readUShortLE(wavBytes, chunkStart + 14)
                    }
                    if (dataOffset >= 0) break
                }
                WAV_TAG_DATA -> {
                    dataOffset = chunkStart
                    dataSize = clampedSize
                    if (audioFormat != 0) break
                }
            }
            val step = chunkSize + (chunkSize and 1L)
            val nextPos = chunkStart.toLong() + step
            if (nextPos <= pos.toLong() || nextPos > wavBytes.size.toLong()) break
            pos = nextPos.toInt()
        }

        if (audioFormat != 1 || channels !in 1..2 || sampleRate <= 0 || dataOffset < 0) {
            return null
        }
        if (bitsPerSample != 8 && bitsPerSample != 16) {
            return null
        }

        val bytesPerSample = bitsPerSample / 8
        val frameStride = bytesPerSample * channels
        if (frameStride <= 0) return null
        val frameCount = dataSize / frameStride
        if (frameCount <= 0) {
            return DecodedPcm(ShortArray(0), sampleRate, 0L)
        }

        val mono = ShortArray(frameCount)
        var offset = dataOffset
        // Hoist bit-depth and channel branches outside the inner PCM decode loop.
        if (bitsPerSample == 16) {
            if (channels == 1) {
                for (i in 0 until frameCount) {
                    mono[i] = readShortLE(wavBytes, offset)
                    offset += 2
                }
            } else {
                for (i in 0 until frameCount) {
                    val left = readShortLE(wavBytes, offset).toInt()
                    val right = readShortLE(wavBytes, offset + 2).toInt()
                    mono[i] = ((left + right) / 2).toShort()
                    offset += 4
                }
            }
        } else {
            // 8-bit unsigned PCM
            if (channels == 1) {
                for (i in 0 until frameCount) {
                    val u = wavBytes[offset].toInt() and 0xFF
                    mono[i] = ((u - 128) shl 8).toShort()
                    offset += 1
                }
            } else {
                for (i in 0 until frameCount) {
                    val l = ((wavBytes[offset].toInt() and 0xFF) - 128) shl 8
                    val r = ((wavBytes[offset + 1].toInt() and 0xFF) - 128) shl 8
                    mono[i] = ((l + r) / 2).toShort()
                    offset += 2
                }
            }
        }

        val durationMs = (frameCount.toLong() * 1000L) / sampleRate.toLong()
        return DecodedPcm(samples = mono, sampleRate = sampleRate, durationMs = durationMs)
    }

    fun pcm16BytesToShorts(pcmBytes: ByteArray, length: Int = pcmBytes.size): ShortArray {
        val count = min(length, pcmBytes.size) / 2
        if (count <= 0) return ShortArray(0)
        val out = ShortArray(count)
        for (i in 0 until count) {
            out[i] = readShortLE(pcmBytes, i * 2)
        }
        return out
    }

    fun resamplePcm16Mono(
        samples: ShortArray,
        fromRate: Int,
        toRate: Int = VOICE_SAMPLE_RATE,
    ): ShortArray {
        if (samples.isEmpty() || fromRate <= 0 || toRate <= 0 || fromRate == toRate) {
            return samples
        }
        val outLen = ((samples.size.toLong() * toRate) / fromRate).toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        val ratio = fromRate.toDouble() / toRate.toDouble()
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, samples.lastIndex)
            val idx1 = (idx0 + 1).coerceAtMost(samples.lastIndex)
            val frac = (srcPos - idx0).toFloat()
            val v = samples[idx0] * (1f - frac) + samples[idx1] * frac
            out[i] = v.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Keeps the fractional resampling position across captured audio chunks.
     * Per-chunk resampling rounds every chunk independently and can accumulate
     * timing drift when the input device does not provide 24 kHz PCM.
     */
    class StreamingPcm16MonoResampler(
        private val fromRate: Int,
        private val toRate: Int = VOICE_SAMPLE_RATE,
    ) {
        private var totalInputSamples = 0L
        private var nextOutputIndex = 0L
        private var previousSample = 0
        private var hasPreviousSample = false
        private var finished = false

        fun process(samples: ShortArray, sampleCount: Int = samples.size): ShortArray {
            if (finished || sampleCount <= 0 || samples.isEmpty()) return ShortArray(0)
            val count = sampleCount.coerceIn(0, samples.size)
            if (count == 0) return ShortArray(0)
            if (fromRate <= 0 || toRate <= 0 || fromRate == toRate) {
                totalInputSamples += count.toLong()
                previousSample = samples[count - 1].toInt()
                hasPreviousSample = true
                return if (count == samples.size) samples else samples.copyOf(count)
            }

            val chunkStart = totalInputSamples
            val chunkEnd = chunkStart + count
            val from = fromRate.toLong()
            val to = toRate.toLong()
            val limit = (chunkEnd - 1L) * to
            val startNumerator = nextOutputIndex * from
            val exactCount = if (startNumerator < limit) {
                val endOutputIndex = (limit + from - 1L) / from
                (endOutputIndex - nextOutputIndex).coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            } else {
                0
            }
            val output = if (exactCount > 0) ShortArray(exactCount) else ShortArray(0)
            var outputCount = 0
            while (outputCount < exactCount && nextOutputIndex * from < limit) {
                val sourceNumerator = nextOutputIndex * from
                val sourceIndex = sourceNumerator / to
                val fractionNumerator = sourceNumerator % to
                val left = sampleAt(samples, count, chunkStart, sourceIndex)
                val right = sampleAt(samples, count, chunkStart, sourceIndex + 1L)
                val fraction = fractionNumerator.toDouble() / toRate.toDouble()
                val interpolated = (left * (1.0 - fraction) + right * fraction).roundToInt()
                output[outputCount++] = interpolated.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                nextOutputIndex++
            }
            totalInputSamples = chunkEnd
            previousSample = samples[count - 1].toInt()
            hasPreviousSample = true
            return if (outputCount == output.size) output else output.copyOf(outputCount)
        }

        fun finish(): ShortArray {
            if (finished) return ShortArray(0)
            finished = true
            if (totalInputSamples <= 0L || fromRate <= 0 || toRate <= 0 || fromRate == toRate) {
                return ShortArray(0)
            }
            val targetCount = totalInputSamples * toRate.toLong() / fromRate.toLong()
            val remaining = (targetCount - nextOutputIndex).coerceAtLeast(0L)
            if (remaining == 0L || !hasPreviousSample) return ShortArray(0)
            val output = ShortArray(remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            for (i in output.indices) {
                output[i] = previousSample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                nextOutputIndex++
            }
            return output
        }

        private fun sampleAt(samples: ShortArray, count: Int, chunkStart: Long, sourceIndex: Long): Int {
            if (sourceIndex < chunkStart) {
                return previousSample
            }
            val offset = (sourceIndex - chunkStart).toInt()
            return samples[offset.coerceIn(0, count - 1)].toInt()
        }
    }

    fun pcm16ShortsToBytes(samples: ShortArray): ByteArray {
        val out = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            writeShortLE(out, i * 2, samples[i].toInt())
        }
        return out
    }

    fun computeWaveformFromPcm16(
        samples: ShortArray,
        sampleCount: Int = samples.size,
        barCount: Int = 100,
    ): List<Int> {
        val count = min(sampleCount, samples.size)
        if (barCount <= 0) return emptyList()
        if (count <= 0) {
            return CompactWaveformList(ByteArray(barCount))
        }
        val rmsList = DoubleArray(barCount)
        for (bar in 0 until barCount) {
            val start = ((bar.toLong() * count) / barCount).toInt().coerceIn(0, count - 1)
            val end = (((bar + 1).toLong() * count) / barCount).toInt().coerceIn(start + 1, count)
            var sumSq = 0.0
            for (i in start until end) {
                val s = samples[i].toDouble()
                sumSq += s * s
            }
            rmsList[bar] = sqrt(sumSq / (end - start).coerceAtLeast(1))
        }
        return rmsToCompactWaveform(rmsList)
    }

    /**
     * Computes waveform bars directly from little-endian 16-bit mono PCM bytes without
     * allocating an intermediate [ShortArray].
     */
    fun computeWaveformFromPcm16Bytes(
        pcmBytes: ByteArray,
        byteLength: Int = pcmBytes.size,
        barCount: Int = 100,
    ): List<Int> {
        if (barCount <= 0) return emptyList()
        val count = min(byteLength, pcmBytes.size) / 2
        if (count <= 0) {
            return CompactWaveformList(ByteArray(barCount))
        }
        val rmsList = DoubleArray(barCount)
        for (bar in 0 until barCount) {
            val start = ((bar.toLong() * count) / barCount).toInt().coerceIn(0, count - 1)
            val end = (((bar + 1).toLong() * count) / barCount).toInt().coerceIn(start + 1, count)
            var sumSq = 0.0
            for (i in start until end) {
                val s = readShortLE(pcmBytes, i * 2).toDouble()
                sumSq += s * s
            }
            rmsList[bar] = sqrt(sumSq / (end - start).coerceAtLeast(1))
        }
        return rmsToCompactWaveform(rmsList)
    }

    /**
     * Streams a PCM WAV file in fixed 32 KB chunks to compute duration and waveform bars with
     * zero full-file `ByteArray` or `ShortArray` allocation. Supports 8/16-bit mono/stereo PCM WAV
     * identically to [parseWavPcm16] + [computeWaveformFromPcm16].
     */
    fun analyzeWavFile(
        file: File,
        barCount: Int = 100,
    ): VoiceAnalysisResult? {
        if (!file.exists() || !file.isFile) return null
        val fileLen = file.length()
        if (fileLen < 12L) return null

        return try {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(16)
                if (raf.read(header, 0, 12) < 12 || !isWavHeader(header)) return@use null

                var pos = 12L
                var audioFormat = 0
                var channels = 0
                var sampleRate = 0
                var bitsPerSample = 0
                var dataOffset = -1L
                var dataSize = 0L

                while (pos + 8L <= fileLen) {
                    raf.seek(pos)
                    if (raf.read(header, 0, 8) < 8) break
                    val chunkTag = readIntLE(header, 0)
                    val chunkSize = readIntLE(header, 4).toLong() and 0xFFFFFFFFL
                    val chunkStart = pos + 8L
                    if (chunkStart > fileLen) break
                    val available = fileLen - chunkStart
                    val clampedSize = minOf(chunkSize, available)

                    when (chunkTag) {
                        WAV_TAG_FMT -> {
                            if (clampedSize >= 16L) {
                                if (raf.read(header, 0, 16) < 16) break
                                audioFormat = readUShortLE(header, 0)
                                channels = readUShortLE(header, 2)
                                sampleRate = readIntLE(header, 4)
                                bitsPerSample = readUShortLE(header, 14)
                            }
                            if (dataOffset >= 0L) break
                        }
                        WAV_TAG_DATA -> {
                            dataOffset = chunkStart
                            dataSize = clampedSize
                            if (audioFormat != 0) break
                        }
                    }
                    val step = chunkSize + (chunkSize and 1L)
                    val nextPos = chunkStart + step
                    if (nextPos <= pos || nextPos > fileLen) break
                    pos = nextPos
                }

                if (audioFormat != 1 || channels !in 1..2 || sampleRate <= 0 || dataOffset < 0L) {
                    return@use null
                }
                if (bitsPerSample != 8 && bitsPerSample != 16) {
                    return@use null
                }

                val bytesPerSample = bitsPerSample / 8
                val frameStride = bytesPerSample * channels
                if (frameStride <= 0) return@use null
                val frameCount = dataSize / frameStride.toLong()
                if (frameCount <= 0L) {
                    return@use VoiceAnalysisResult(
                        durationMs = 0L,
                        waveform = if (barCount > 0) CompactWaveformList(ByteArray(barCount)) else emptyList(),
                    )
                }

                val durationMs = (frameCount * 1000L) / sampleRate.toLong()
                if (barCount <= 0) {
                    return@use VoiceAnalysisResult(durationMs = durationMs, waveform = emptyList())
                }

                if (frameCount < barCount.toLong()) {
                    // Tiny audio (< barCount samples): read exact few bytes to preserve overlapping-bar parity.
                    val byteLen = (frameCount * frameStride.toLong()).toInt()
                    val tinyBytes = ByteArray(byteLen)
                    raf.seek(dataOffset)
                    raf.readFully(tinyBytes)
                    val mono = decodeWavFramesToMonoShorts(tinyBytes, frameCount.toInt(), bitsPerSample, channels)
                    return@use VoiceAnalysisResult(
                        durationMs = durationMs,
                        waveform = computeWaveformFromPcm16(mono, mono.size, barCount),
                    )
                }

                val readBuf = ByteArray(32 * 1024)
                var carryLen = 0
                var bytesRemaining = frameCount * frameStride.toLong()
                var sampleIndex = 0L
                var currentBar = 0
                var barEnd = frameCount / barCount.toLong()
                var sumSq = 0.0
                var barSamples = 0L
                val rmsList = DoubleArray(barCount)

                raf.seek(dataOffset)
                while (bytesRemaining > 0L && currentBar < barCount) {
                    val toRead = minOf((readBuf.size - carryLen).toLong(), bytesRemaining).toInt()
                    val n = raf.read(readBuf, carryLen, toRead)
                    if (n <= 0) break
                    bytesRemaining -= n.toLong()
                    val validBytes = carryLen + n
                    val framesInBuf = validBytes / frameStride
                    val consumedBytes = framesInBuf * frameStride

                    var off = 0
                    if (bitsPerSample == 16) {
                        if (channels == 1) {
                            for (f in 0 until framesInBuf) {
                                val s = readShortLE(readBuf, off).toDouble()
                                off += 2
                                sumSq += s * s
                                barSamples++
                                sampleIndex++
                                if (sampleIndex == barEnd) {
                                    rmsList[currentBar] = sqrt(sumSq / barSamples.coerceAtLeast(1L))
                                    currentBar++
                                    sumSq = 0.0
                                    barSamples = 0L
                                    if (currentBar >= barCount) break
                                    barEnd = ((currentBar + 1L) * frameCount) / barCount.toLong()
                                }
                            }
                        } else {
                            for (f in 0 until framesInBuf) {
                                val left = readShortLE(readBuf, off).toInt()
                                val right = readShortLE(readBuf, off + 2).toInt()
                                off += 4
                                val s = ((left + right) / 2).toShort().toDouble()
                                sumSq += s * s
                                barSamples++
                                sampleIndex++
                                if (sampleIndex == barEnd) {
                                    rmsList[currentBar] = sqrt(sumSq / barSamples.coerceAtLeast(1L))
                                    currentBar++
                                    sumSq = 0.0
                                    barSamples = 0L
                                    if (currentBar >= barCount) break
                                    barEnd = ((currentBar + 1L) * frameCount) / barCount.toLong()
                                }
                            }
                        }
                    } else {
                        if (channels == 1) {
                            for (f in 0 until framesInBuf) {
                                val u = readBuf[off].toInt() and 0xFF
                                off += 1
                                val s = ((u - 128) shl 8).toShort().toDouble()
                                sumSq += s * s
                                barSamples++
                                sampleIndex++
                                if (sampleIndex == barEnd) {
                                    rmsList[currentBar] = sqrt(sumSq / barSamples.coerceAtLeast(1L))
                                    currentBar++
                                    sumSq = 0.0
                                    barSamples = 0L
                                    if (currentBar >= barCount) break
                                    barEnd = ((currentBar + 1L) * frameCount) / barCount.toLong()
                                }
                            }
                        } else {
                            for (f in 0 until framesInBuf) {
                                val l = ((readBuf[off].toInt() and 0xFF) - 128) shl 8
                                val r = ((readBuf[off + 1].toInt() and 0xFF) - 128) shl 8
                                off += 2
                                val s = ((l + r) / 2).toShort().toDouble()
                                sumSq += s * s
                                barSamples++
                                sampleIndex++
                                if (sampleIndex == barEnd) {
                                    rmsList[currentBar] = sqrt(sumSq / barSamples.coerceAtLeast(1L))
                                    currentBar++
                                    sumSq = 0.0
                                    barSamples = 0L
                                    if (currentBar >= barCount) break
                                    barEnd = ((currentBar + 1L) * frameCount) / barCount.toLong()
                                }
                            }
                        }
                    }

                    carryLen = validBytes - consumedBytes
                    if (carryLen > 0) {
                        System.arraycopy(readBuf, consumedBytes, readBuf, 0, carryLen)
                    }
                }
                if (currentBar < barCount && barSamples > 0L) {
                    rmsList[currentBar] = sqrt(sumSq / barSamples)
                }

                VoiceAnalysisResult(
                    durationMs = durationMs,
                    waveform = rmsToCompactWaveform(rmsList),
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeWavFramesToMonoShorts(
        data: ByteArray,
        frameCount: Int,
        bitsPerSample: Int,
        channels: Int,
    ): ShortArray {
        val mono = ShortArray(frameCount)
        var off = 0
        if (bitsPerSample == 16) {
            if (channels == 1) {
                for (i in 0 until frameCount) {
                    mono[i] = readShortLE(data, off)
                    off += 2
                }
            } else {
                for (i in 0 until frameCount) {
                    val l = readShortLE(data, off).toInt()
                    val r = readShortLE(data, off + 2).toInt()
                    mono[i] = ((l + r) / 2).toShort()
                    off += 4
                }
            }
        } else {
            if (channels == 1) {
                for (i in 0 until frameCount) {
                    val u = data[off].toInt() and 0xFF
                    mono[i] = ((u - 128) shl 8).toShort()
                    off += 1
                }
            } else {
                for (i in 0 until frameCount) {
                    val l = ((data[off].toInt() and 0xFF) - 128) shl 8
                    val r = ((data[off + 1].toInt() and 0xFF) - 128) shl 8
                    mono[i] = ((l + r) / 2).toShort()
                    off += 2
                }
            }
        }
        return mono
    }

    private fun rmsToCompactWaveform(rmsList: DoubleArray): List<Int> {
        val barCount = rmsList.size
        if (barCount <= 0) return emptyList()
        val sorted = rmsList.sortedArray()
        val p95 = sorted[(sorted.size * 95 / 100).coerceIn(0, sorted.lastIndex)]
        val refPeak = maxOf(p95, MIN_REF_PEAK_RMS)
        val bars = ByteArray(barCount)
        for (idx in 0 until barCount) {
            val rms = rmsList[idx]
            bars[idx] = if (rms < SILENCE_RMS_THRESHOLD) {
                0
            } else {
                val norm = ((rms - SILENCE_RMS_THRESHOLD) / (refPeak - SILENCE_RMS_THRESHOLD)).coerceIn(0.0, 1.0)
                val curved = norm.pow(0.75)
                ((curved * 30.0).roundToInt().coerceIn(0, 30) + 1).toByte()
            }
        }
        return CompactWaveformList(bars)
    }

    fun computeRmsNormalized(pcmBytes: ByteArray, length: Int = pcmBytes.size): Float {
        val sampleCount = min(length, pcmBytes.size) / 2
        if (sampleCount <= 0) return 0f
        var sumSq = 0.0
        for (i in 0 until sampleCount) {
            val s = readShortLE(pcmBytes, i * 2).toDouble()
            sumSq += s * s
        }
        val rms = sqrt(sumSq / sampleCount)
        if (rms < SILENCE_RMS_THRESHOLD) return 0f
        val norm = ((rms - SILENCE_RMS_THRESHOLD) / 9000.0).coerceIn(0.0, 1.0)
        return norm.pow(0.68).toFloat().coerceIn(0f, 1f)
    }

    fun resampleWaveform(samples: List<Int>, targetBars: Int): FloatArray {
        if (targetBars <= 0) return FloatArray(0)
        if (samples.isEmpty()) return FloatArray(targetBars)
        val out = FloatArray(targetBars)
        val srcCount = samples.size
        for (i in 0 until targetBars) {
            val start = ((i.toLong() * srcCount) / targetBars).toInt().coerceIn(0, srcCount - 1)
            val end = (((i + 1).toLong() * srcCount) / targetBars).toInt().coerceIn(start + 1, srcCount)
            var peak = 0
            for (j in start until end) {
                val v = samples[j].coerceIn(0, 31)
                if (v > peak) peak = v
            }
            out[i] = if (peak <= 0) 0f else peak / 31f
        }
        return out
    }

    fun fallbackWaveformForSeed(seed: String, barCount: Int = 48): List<Int> {
        if (barCount <= 0) return emptyList()
        var h = seed.hashCode().toLong() and 0xFFFFFFFFL
        if (h == 0L) h = 0x9E3779B9L
        val bars = ByteArray(barCount)
        for (idx in 0 until barCount) {
            h = (h * 1664525L + 1013904223L) and 0xFFFFFFFFL
            val raw = ((h ushr 16) and 0x1F).toInt()
            bars[idx] = (if (idx < 3 || idx > barCount - 2) 0 else (raw % 16) + 3).toByte()
        }
        return CompactWaveformList(bars)
    }

    fun formatVoiceDuration(durationMs: Long): String {
        val totalSec = ((durationMs.coerceAtLeast(0L) + 500L) / 1000L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        val mm = minutes.toString().padStart(2, '0')
        val ss = seconds.toString().padStart(2, '0')
        return if (hours > 0L) "$hours:$mm:$ss" else "$mm:$ss"
    }

    fun formatRecordingTimer(elapsedMs: Long): String {
        val clamped = elapsedMs.coerceAtLeast(0L)
        val totalTenths = clamped / 100L
        val tenths = totalTenths % 10L
        val totalSec = totalTenths / 10L
        val minutes = totalSec / 60L
        val seconds = (totalSec % 60L).toString().padStart(2, '0')
        return "$minutes:$seconds.$tenths"
    }

    fun computeVoiceWaveformWidthDp(
        durationMs: Long,
        minWidthDp: Float = 136f,
        maxWidthDp: Float = 216f,
    ): Float {
        if (durationMs <= 2_000L) return minWidthDp
        val t = ((durationMs - 2_000L).toFloat() / 28_000f).coerceIn(0f, 1f)
        return minWidthDp + (maxWidthDp - minWidthDp) * t
    }

    fun findNextVoiceMessage(
        messages: List<Message>,
        currentMessageId: String,
    ): Pair<Message, MessageFile>? {
        val currentIdx = messages.indexOfFirst { it.id == currentMessageId }
        if (currentIdx < 0) return null
        for (i in (currentIdx + 1) until messages.size) {
            val nextMsg = messages[i]
            if (nextMsg.system || nextMsg.deleted) continue
            val audioFile = nextMsg.files.firstOrNull { it.isAudio }
            if (audioFile == null) {
                return null
            }
            val cleanUrl = audioFile.url.trim()
            if (cleanUrl.isBlank() || cleanUrl.equals("decoding", ignoreCase = true)) {
                return null
            }
            return nextMsg to audioFile
        }
        return null
    }

    fun decodeRawCapturedChunkTo24kMonoBytes(
        rawBytes: ByteArray,
        bytesRead: Int,
        sampleRate: Int,
        channels: Int,
    ): ByteArray {
        val validBytes = min(bytesRead, rawBytes.size)
        if (validBytes <= 1) return ByteArray(0)
        val mono = decodeRawCapturedChunkToMonoPcm16(rawBytes, validBytes, channels)
        if (mono.isEmpty()) return ByteArray(0)
        val resampled = resamplePcm16Mono(mono, fromRate = sampleRate, toRate = VOICE_SAMPLE_RATE)
        return pcm16ShortsToBytes(resampled)
    }

    fun decodeRawCapturedChunkToMonoPcm16(
        rawBytes: ByteArray,
        bytesRead: Int,
        channels: Int,
    ): ShortArray {
        val validBytes = min(bytesRead, rawBytes.size)
        if (validBytes <= 1) return ShortArray(0)
        val clampedChannels = channels.coerceIn(1, 2)
        val frameSize = 2 * clampedChannels
        val frames = validBytes / frameSize
        if (frames <= 0) return ShortArray(0)
        val mono = ShortArray(frames)
        if (clampedChannels == 1) {
            var off = 0
            for (i in 0 until frames) {
                mono[i] = readShortLE(rawBytes, off)
                off += 2
            }
        } else {
            var off = 0
            for (i in 0 until frames) {
                val l = readShortLE(rawBytes, off).toInt()
                val r = readShortLE(rawBytes, off + 2).toInt()
                mono[i] = ((l + r) / 2).toShort()
                off += 4
            }
        }
        return mono
    }

    private const val WAV_TAG_FMT = 0x20746D66 // "fmt " little-endian
    private const val WAV_TAG_DATA = 0x61746164 // "data" little-endian

    private fun readShortLE(buf: ByteArray, offset: Int): Short {
        val lo = buf[offset].toInt() and 0xFF
        val hi = buf[offset + 1].toInt()
        return ((hi shl 8) or lo).toShort()
    }

    private fun readUShortLE(buf: ByteArray, offset: Int): Int {
        val lo = buf[offset].toInt() and 0xFF
        val hi = buf[offset + 1].toInt() and 0xFF
        return (hi shl 8) or lo
    }

    private fun readIntLE(buf: ByteArray, offset: Int): Int {
        val b0 = buf[offset].toInt() and 0xFF
        val b1 = buf[offset + 1].toInt() and 0xFF
        val b2 = buf[offset + 2].toInt() and 0xFF
        val b3 = buf[offset + 3].toInt() and 0xFF
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    private fun writeIntLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}

object VoiceMetadataCache {
    private const val MAX_ENTRIES = 500
    private const val MAX_BYTES_PER_MAP = 512L * 1024L
    internal const val AGGRESSIVE_RETAIN_ENTRIES = 96
    private val byKey = BoundedLruCache<String, VoiceAnalysisResult>(
        maxEntries = MAX_ENTRIES,
        maxWeightBytes = MAX_BYTES_PER_MAP,
        weightOf = { k, v ->
            val waveBytes = if (v.waveform is CompactWaveformList) 32L + v.waveform.size.toLong() else v.waveform.size.toLong() * 20L
            96L + estimateStringBytes(k) + waveBytes
        },
    )
    private val byUrl = BoundedLruCache<String, VoiceAnalysisResult>(
        maxEntries = MAX_ENTRIES,
        maxWeightBytes = MAX_BYTES_PER_MAP,
        weightOf = { k, v ->
            val waveBytes = if (v.waveform is CompactWaveformList) 32L + v.waveform.size.toLong() else v.waveform.size.toLong() * 20L
            96L + estimateStringBytes(k) + waveBytes
        },
    )
    private val revisionLock = Any()

    var revision by mutableIntStateOf(0)
        private set

    fun get(cacheKey: String?, url: String?): VoiceAnalysisResult? {
        if (!cacheKey.isNullOrBlank()) {
            byKey.get(cacheKey)?.let { return it }
        }
        val normUrl = url?.trim()?.takeIf { it.isNotBlank() && !it.equals("decoding", ignoreCase = true) }
        if (normUrl != null) {
            byUrl.get(normUrl)?.let { return it }
        }
        return null
    }

    fun put(cacheKey: String?, url: String?, result: VoiceAnalysisResult) {
        if (result.durationMs <= 0L && result.waveform.isEmpty()) return
        var changed = false
        if (!cacheKey.isNullOrBlank()) {
            if (byKey.get(cacheKey) != result) {
                byKey.put(cacheKey, result)
                changed = true
            }
        }
        val normUrl = url?.trim()?.takeIf { it.isNotBlank() && !it.equals("decoding", ignoreCase = true) }
        if (normUrl != null) {
            if (byUrl.get(normUrl) != result) {
                byUrl.put(normUrl, result)
                changed = true
            }
        }
        if (changed) {
            bumpRevision()
        }
    }

    fun alias(fromKey: String?, fromUrl: String?, toKey: String?, toUrl: String?) {
        val existing = get(fromKey, fromUrl) ?: return
        put(toKey, toUrl, existing)
    }

    @JvmOverloads
    fun trim(aggressive: Boolean = false) {
        if (aggressive) {
            // Retain hot compact waveforms (~15–25 KiB) across minimize/background trims so visible
            // voice bubbles never flash fallback waveforms or re-spawn decoders on resume.
            // Use clear() for full 100% wipe (e.g. account switch).
            byKey.trimRetainingAtMost(AGGRESSIVE_RETAIN_ENTRIES)
            byUrl.trimRetainingAtMost(AGGRESSIVE_RETAIN_ENTRIES)
        } else {
            byKey.trim(aggressive = false)
            byUrl.trim(aggressive = false)
        }
    }

    internal fun estimatedEntriesForTest(): Int =
        maxOf(byKey.estimatedEntries(), byUrl.estimatedEntries())

    fun clear() {
        byKey.clear()
        byUrl.clear()
        bumpRevision()
    }

    private fun bumpRevision() {
        synchronized(revisionLock) {
            runCatching {
                Snapshot.withMutableSnapshot {
                    revision += 1
                }
            }
        }
    }
}
