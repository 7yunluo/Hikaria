// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.zip.CRC32
import kotlin.math.roundToLong

enum class ApngDisposeOp(val code: Int) {
    NONE(0),
    BACKGROUND(1),
    PREVIOUS(2),
    ;

    companion object {
        fun fromCode(code: Int): ApngDisposeOp = when (code) {
            0 -> NONE
            1 -> BACKGROUND
            2 -> PREVIOUS
            else -> NONE
        }
    }
}

enum class ApngBlendOp(val code: Int) {
    SOURCE(0),
    OVER(1),
    ;

    companion object {
        fun fromCode(code: Int): ApngBlendOp = when (code) {
            0 -> SOURCE
            1 -> OVER
            else -> SOURCE
        }
    }
}

@Immutable
data class ApngFrameMeta(
    val width: Int,
    val height: Int,
    val xOffset: Int,
    val yOffset: Int,
    val delayMs: Long,
    val disposeOp: ApngDisposeOp,
    val blendOp: ApngBlendOp,
)

@Immutable
data class ApngFrame(
    val width: Int,
    val height: Int,
    val xOffset: Int,
    val yOffset: Int,
    val delayMs: Long,
    val disposeOp: ApngDisposeOp,
    val blendOp: ApngBlendOp,
    val pngBytes: ByteArray,
)

@Immutable
data class ApngSequence(
    val canvasWidth: Int,
    val canvasHeight: Int,
    val numPlays: Int,
    val frames: List<ApngFrame>,
)

/**
 * Lightweight, offset-indexed APNG reader that holds zero per-frame PNG byte duplicates.
 *
 * Callers can materialize one frame at a time into a single reusable [ByteArray] buffer via
 * [writeFramePng] or [ApngCodec.forEachFrame], or extract individual frames on demand via
 * [extractFramePng] for streaming playback.
 */
class ApngStream internal constructor(
    private val sourceBytes: ByteArray,
    val canvasWidth: Int,
    val canvasHeight: Int,
    val numPlays: Int,
    private val ihdrTemplate: ByteArray,
    private val sharedBlock: ByteArray,
    private val frameMetas: Array<ApngFrameMeta>,
    private val payloadCounts: IntArray,
    private val payloadOffsets: Array<IntArray>,
    private val payloadLengths: Array<IntArray>,
    private val totalPayloadBytes: IntArray,
) {
    val frameCount: Int get() = frameMetas.size

    val maxFramePngBytes: Int by lazy(LazyThreadSafetyMode.NONE) {
        var max = 0
        for (i in 0 until frameCount) {
            val sz = framePngSize(i)
            if (sz > max) max = sz
        }
        max
    }

    fun frameMeta(index: Int): ApngFrameMeta = frameMetas[index]

    fun framePngSize(index: Int): Int {
        if (index !in 0 until frameCount) {
            throw IndexOutOfBoundsException("APNG frame index $index out of bounds ($frameCount)")
        }
        return ApngCodec.PNG_SIGNATURE_SIZE +
            ApngCodec.IHDR_CHUNK_SIZE +
            sharedBlock.size +
            (payloadCounts[index] * 12 + totalPayloadBytes[index]) +
            ApngCodec.IEND_CHUNK_SIZE
    }

    @PublishedApi
    internal fun copyIhdrTemplate(): ByteArray = ihdrTemplate.copyOf()

    /**
     * Serializes standalone PNG bytes for frame [index] into [dst] starting at offset 0 and
     * returns the exact number of bytes written (equal to [framePngSize]).
     */
    fun writeFramePng(
        index: Int,
        dst: ByteArray,
        crc: CRC32 = CRC32(),
        ihdrScratch: ByteArray = ihdrTemplate.copyOf(),
    ): Int {
        val required = framePngSize(index)
        require(dst.size >= required) { "Destination buffer too small: ${dst.size} < $required" }
        val meta = frameMetas[index]
        return ApngCodec.writeStandalonePngInto(
            src = sourceBytes,
            dst = dst,
            frameIhdr = ihdrScratch,
            sharedBlock = sharedBlock,
            width = meta.width,
            height = meta.height,
            payloadCount = payloadCounts[index],
            payloadOffsets = payloadOffsets[index],
            payloadLengths = payloadLengths[index],
            crc = crc,
        )
    }

    /**
     * Extracts a newly allocated standalone PNG [ByteArray] for frame [index].
     */
    fun extractFramePng(index: Int, crc: CRC32 = CRC32()): ByteArray {
        val out = ByteArray(framePngSize(index))
        writeFramePng(index = index, dst = out, crc = crc)
        return out
    }
}

/**
 * File-backed, offset-indexed APNG reader that retains zero compressed image bytes in heap.
 *
 * Frame payloads are streamed directly from the backing [FileChannel] into the caller's reusable
 * scratch buffer on demand. Callers must [close] this stream (e.g., via `use { ... }`) when done.
 */
class ApngFileStream internal constructor(
    private val raf: RandomAccessFile,
    private val channel: FileChannel,
    val canvasWidth: Int,
    val canvasHeight: Int,
    val numPlays: Int,
    private val ihdrTemplate: ByteArray,
    private val sharedBlock: ByteArray,
    private val frameMetas: Array<ApngFrameMeta>,
    private val payloadCounts: IntArray,
    private val payloadOffsets: Array<LongArray>,
    private val payloadLengths: Array<IntArray>,
    private val totalPayloadBytes: IntArray,
) : Closeable {
    private val ioLock = Any()

    @Volatile
    private var closed = false

    val frameCount: Int get() = frameMetas.size

    val maxFramePngBytes: Int by lazy(LazyThreadSafetyMode.NONE) {
        var max = 0
        for (i in 0 until frameCount) {
            val sz = framePngSize(i)
            if (sz > max) max = sz
        }
        max
    }

    fun frameMeta(index: Int): ApngFrameMeta = frameMetas[index]

    fun framePngSize(index: Int): Int {
        if (index !in 0 until frameCount) {
            throw IndexOutOfBoundsException("APNG frame index $index out of bounds ($frameCount)")
        }
        return ApngCodec.PNG_SIGNATURE_SIZE +
            ApngCodec.IHDR_CHUNK_SIZE +
            sharedBlock.size +
            (payloadCounts[index] * 12 + totalPayloadBytes[index]) +
            ApngCodec.IEND_CHUNK_SIZE
    }

    @PublishedApi
    internal fun copyIhdrTemplate(): ByteArray = ihdrTemplate.copyOf()

    /**
     * Streams standalone PNG bytes for frame [index] directly from disk into [dst] starting at
     * offset 0 and returns the exact number of bytes written (equal to [framePngSize]).
     */
    fun writeFramePng(
        index: Int,
        dst: ByteArray,
        crc: CRC32 = CRC32(),
        ihdrScratch: ByteArray = ihdrTemplate.copyOf(),
    ): Int {
        val required = framePngSize(index)
        require(dst.size >= required) { "Destination buffer too small: ${dst.size} < $required" }
        val meta = frameMetas[index]
        return synchronized(ioLock) {
            check(!closed) { "ApngFileStream is closed" }
            ApngCodec.writeStandalonePngFromChannelInto(
                channel = channel,
                dst = dst,
                frameIhdr = ihdrScratch,
                sharedBlock = sharedBlock,
                width = meta.width,
                height = meta.height,
                payloadCount = payloadCounts[index],
                payloadOffsets = payloadOffsets[index],
                payloadLengths = payloadLengths[index],
                crc = crc,
            )
        }
    }

    /**
     * Extracts a newly allocated standalone PNG [ByteArray] for frame [index].
     */
    fun extractFramePng(index: Int, crc: CRC32 = CRC32()): ByteArray {
        val out = ByteArray(framePngSize(index))
        writeFramePng(index = index, dst = out, crc = crc)
        return out
    }

    override fun close() {
        synchronized(ioLock) {
            if (closed) return
            closed = true
            runCatching { channel.close() }
            runCatching { raf.close() }
        }
    }
}

object ApngCodec {
    internal const val PNG_SIGNATURE_SIZE = 8
    internal const val IHDR_CHUNK_SIZE = 12 + 13
    internal const val IEND_CHUNK_SIZE = 12

    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(),
        0x50,
        0x4E,
        0x47,
        0x0D,
        0x0A,
        0x1A,
        0x0A,
    )

    private val IHDR_TYPE_BYTES = byteArrayOf('I'.code.toByte(), 'H'.code.toByte(), 'D'.code.toByte(), 'R'.code.toByte())
    private val IDAT_TYPE_BYTES = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), 'A'.code.toByte(), 'T'.code.toByte())

    // Precomputed 12-byte PNG IEND chunk: length(0) + "IEND" + CRC32("IEND" = 0xAE426082)
    private val IEND_CHUNK = byteArrayOf(
        0, 0, 0, 0,
        'I'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte(),
        0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
    )

    private const val TAG_IHDR = 0x49484452 // "IHDR"
    private const val TAG_ACTL = 0x6163544C // "acTL"
    private const val TAG_FCTL = 0x6663544C // "fcTL"
    private const val TAG_IDAT = 0x49444154 // "IDAT"
    private const val TAG_FDAT = 0x66644154 // "fdAT"
    private const val TAG_IEND = 0x49454E44 // "IEND"

    private const val TAG_PLTE = 0x504C5445 // "PLTE"
    private const val TAG_TRNS = 0x74524E53 // "tRNS"
    private const val TAG_GAMA = 0x67414D41 // "gAMA"
    private const val TAG_CHRM = 0x6348524D // "cHRM"
    private const val TAG_SRGB = 0x73524742 // "sRGB"
    private const val TAG_ICCP = 0x69434350 // "iCCP"
    private const val TAG_SBIT = 0x73424954 // "sBIT"
    private const val TAG_BKGD = 0x624B4744 // "bKGD"
    private const val TAG_PHYS = 0x70485973 // "pHYs"

    private fun isSharedAncillaryTag(tag: Int): Boolean = when (tag) {
        TAG_PLTE, TAG_TRNS, TAG_GAMA, TAG_CHRM, TAG_SRGB, TAG_ICCP, TAG_SBIT, TAG_BKGD, TAG_PHYS -> true
        else -> false
    }

    private class ChunkSlice(
        val typeOffset: Int,
        val dataOffset: Int,
        val dataLength: Int,
    )

    private class FileChunkSlice(
        val typeTag: Int,
        val dataOffset: Long,
        val dataLength: Int,
    )

    private class MutableFileFrameBuilder(
        val width: Int,
        val height: Int,
        val xOffset: Int,
        val yOffset: Int,
        val delayMs: Long,
        val disposeOp: ApngDisposeOp,
        val blendOp: ApngBlendOp,
    ) {
        var payloadCount: Int = 0
        var payloadOffsets: LongArray = LongArray(4)
        var payloadLengths: IntArray = IntArray(4)
        var totalPayloadBytes: Int = 0

        fun addPayloadSlice(offset: Long, length: Int) {
            if (payloadCount == payloadOffsets.size) {
                val nextCap = payloadOffsets.size * 2
                payloadOffsets = payloadOffsets.copyOf(nextCap)
                payloadLengths = payloadLengths.copyOf(nextCap)
            }
            payloadOffsets[payloadCount] = offset
            payloadLengths[payloadCount] = length
            payloadCount++
            totalPayloadBytes += length
        }
    }

    private class MutableFrameBuilder(
        val width: Int,
        val height: Int,
        val xOffset: Int,
        val yOffset: Int,
        val delayMs: Long,
        val disposeOp: ApngDisposeOp,
        val blendOp: ApngBlendOp,
    ) {
        // Store (offset, length) pairs directly into source bytes to avoid intermediate copyOfRange allocations.
        var payloadCount: Int = 0
        var payloadOffsets: IntArray = IntArray(4)
        var payloadLengths: IntArray = IntArray(4)
        var totalPayloadBytes: Int = 0

        fun addPayloadSlice(offset: Int, length: Int) {
            if (payloadCount == payloadOffsets.size) {
                val nextCap = payloadOffsets.size * 2
                payloadOffsets = payloadOffsets.copyOf(nextCap)
                payloadLengths = payloadLengths.copyOf(nextCap)
            }
            payloadOffsets[payloadCount] = offset
            payloadLengths[payloadCount] = length
            payloadCount++
            totalPayloadBytes += length
        }
    }

    /**
     * Parses APNG frame chunk offsets without allocating per-frame PNG byte arrays.
     * Returns `null` when [bytes] is not a valid multi-frame APNG.
     */
    fun parseStream(
        bytes: ByteArray,
        maxFrames: Int = 120,
    ): ApngStream? {
        if (!ImageContainerInspector.isPngHeader(bytes, bytes.size)) return null
        var ihdrOffset = -1
        var canvasWidth = 0
        var canvasHeight = 0
        var numFramesDeclared = 0
        var numPlays = 0
        var sharedSlices: ArrayList<ChunkSlice>? = null
        val frameBuilders = ArrayList<MutableFrameBuilder>(16)
        var currentFrame: MutableFrameBuilder? = null
        var sawIdat = false
        var stoppedByLimit = false

        var pos = 8
        while (pos + 12 <= bytes.size) {
            val lenLong = ImageContainerInspector.readUInt32BE(bytes, pos)
            if (lenLong < 0L || lenLong > Int.MAX_VALUE) break
            val len = lenLong.toInt()
            val dataStart = pos + 8
            val chunkEnd = dataStart.toLong() + len.toLong() + 4L
            if (chunkEnd > bytes.size) break
            val tag = readInt32BE(bytes, pos + 4)

            when (tag) {
                TAG_IHDR -> {
                    if (len == 13) {
                        ihdrOffset = dataStart
                        canvasWidth = readInt32BE(bytes, dataStart)
                        canvasHeight = readInt32BE(bytes, dataStart + 4)
                    } else {
                        return null
                    }
                }
                TAG_ACTL -> {
                    if (len >= 8) {
                        numFramesDeclared = ImageContainerInspector.readUInt32BE(bytes, dataStart).toInt()
                        numPlays = ImageContainerInspector.readUInt32BE(bytes, dataStart + 4).toInt()
                    }
                }
                TAG_FCTL -> {
                    if (len >= 26) {
                        val fw = readInt32BE(bytes, dataStart + 4)
                        val fh = readInt32BE(bytes, dataStart + 8)
                        val fx = readInt32BE(bytes, dataStart + 12)
                        val fy = readInt32BE(bytes, dataStart + 16)
                        if (ihdrOffset < 0 ||
                            canvasWidth <= 0 ||
                            canvasHeight <= 0 ||
                            fw <= 0 ||
                            fh <= 0 ||
                            fx < 0 ||
                            fy < 0 ||
                            fx.toLong() + fw.toLong() > canvasWidth.toLong() ||
                            fy.toLong() + fh.toLong() > canvasHeight.toLong()
                        ) {
                            return null
                        }
                        if (frameBuilders.size >= maxFrames) {
                            stoppedByLimit = true
                            break
                        }
                        val delayNum = readUInt16BE(bytes, dataStart + 20)
                        val delayDenRaw = readUInt16BE(bytes, dataStart + 22)
                        val delayDen = if (delayDenRaw == 0) 100 else delayDenRaw
                        val rawMs = ((delayNum.toDouble() * 1000.0) / delayDen.toDouble()).roundToLong()
                        val delayMs = if (rawMs < 20L) 100L else rawMs
                        val disposeOp = ApngDisposeOp.fromCode(bytes[dataStart + 24].toInt() and 0xFF)
                        val blendOp = ApngBlendOp.fromCode(bytes[dataStart + 25].toInt() and 0xFF)

                        val builder = MutableFrameBuilder(
                            width = fw,
                            height = fh,
                            xOffset = fx,
                            yOffset = fy,
                            delayMs = delayMs,
                            disposeOp = disposeOp,
                            blendOp = blendOp,
                        )
                        frameBuilders.add(builder)
                        currentFrame = builder
                    }
                }
                TAG_IDAT -> {
                    sawIdat = true
                    // Only attach IDAT when an fcTL preceded it (standard APNG spec).
                    val active = currentFrame
                    if (active != null && frameBuilders.size == 1) {
                        active.addPayloadSlice(dataStart, len)
                    }
                }
                TAG_FDAT -> {
                    val active = currentFrame
                    if (active != null && len > 4) {
                        active.addPayloadSlice(dataStart + 4, len - 4)
                    }
                }
                TAG_IEND -> break
                else -> {
                    if (!sawIdat && isSharedAncillaryTag(tag)) {
                        val list = sharedSlices ?: ArrayList<ChunkSlice>(4).also { sharedSlices = it }
                        list.add(ChunkSlice(typeOffset = pos + 4, dataOffset = dataStart, dataLength = len))
                    }
                }
            }
            if (stoppedByLimit) break
            pos = chunkEnd.toInt()
        }

        if (ihdrOffset < 0 || numFramesDeclared <= 1 || frameBuilders.size <= 1) return null
        if (canvasWidth <= 0 || canvasHeight <= 0) return null

        var validCount = 0
        for (i in frameBuilders.indices) {
            if (frameBuilders[i].payloadCount > 0) validCount++
        }
        if (validCount <= 1) return null

        val crc = CRC32()
        // Pre-serialize shared ancillary chunks (with fresh CRCs) once instead of per frame.
        val sharedBlock = buildSharedChunksBlock(bytes, sharedSlices, crc)
        val ihdrTemplate = ByteArray(13)
        System.arraycopy(bytes, ihdrOffset, ihdrTemplate, 0, 13)

        val metas = arrayOfNulls<ApngFrameMeta>(validCount)
        val counts = IntArray(validCount)
        val offsetsArr = arrayOfNulls<IntArray>(validCount)
        val lengthsArr = arrayOfNulls<IntArray>(validCount)
        val totals = IntArray(validCount)
        var outIdx = 0
        for (i in frameBuilders.indices) {
            val fb = frameBuilders[i]
            if (fb.payloadCount == 0) continue
            metas[outIdx] = ApngFrameMeta(
                width = fb.width,
                height = fb.height,
                xOffset = fb.xOffset,
                yOffset = fb.yOffset,
                delayMs = fb.delayMs,
                disposeOp = fb.disposeOp,
                blendOp = fb.blendOp,
            )
            counts[outIdx] = fb.payloadCount
            offsetsArr[outIdx] = if (fb.payloadCount == fb.payloadOffsets.size) fb.payloadOffsets else fb.payloadOffsets.copyOf(fb.payloadCount)
            lengthsArr[outIdx] = if (fb.payloadCount == fb.payloadLengths.size) fb.payloadLengths else fb.payloadLengths.copyOf(fb.payloadCount)
            totals[outIdx] = fb.totalPayloadBytes
            outIdx++
        }

        @Suppress("UNCHECKED_CAST")
        return ApngStream(
            sourceBytes = bytes,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            numPlays = numPlays,
            ihdrTemplate = ihdrTemplate,
            sharedBlock = sharedBlock,
            frameMetas = metas as Array<ApngFrameMeta>,
            payloadCounts = counts,
            payloadOffsets = offsetsArr as Array<IntArray>,
            payloadLengths = lengthsArr as Array<IntArray>,
            totalPayloadBytes = totals,
        )
    }

    /**
     * Parses APNG frame chunk offsets directly from [file] using positional [FileChannel] reads,
     * retaining zero compressed image bytes in heap.
     *
     * Returns `null` when [file] is missing or not a valid multi-frame APNG (closing all file
     * descriptors before returning). Callers own and must [ApngFileStream.close] a non-null result.
     */
    fun parseStream(
        file: File,
        maxFrames: Int = 120,
    ): ApngFileStream? {
        if (!file.exists() || !file.isFile) return null
        val fileLen = file.length()
        if (fileLen < 33L) return null

        val raf = try {
            RandomAccessFile(file, "r")
        } catch (_: Throwable) {
            return null
        }
        val channel = raf.channel
        var transferred = false
        try {
            val sigBuf = ByteArray(8)
            if (!readFullyAt(channel, 0L, sigBuf, 0, 8) || !ImageContainerInspector.isPngHeader(sigBuf, 8)) {
                return null
            }

            var hasIhdr = false
            val ihdrTemplate = ByteArray(13)
            var canvasWidth = 0
            var canvasHeight = 0
            var numFramesDeclared = 0
            var numPlays = 0
            var sharedSlices: ArrayList<FileChunkSlice>? = null
            var sharedBytesTotal = 0L
            val frameBuilders = ArrayList<MutableFileFrameBuilder>(16)
            var currentFrame: MutableFileFrameBuilder? = null
            var sawIdat = false
            var stoppedByLimit = false
            val headerBuf = ByteArray(8)
            val metaScratch = ByteArray(26)

            var pos = 8L
            while (pos + 12L <= fileLen) {
                if (!readFullyAt(channel, pos, headerBuf, 0, 8)) break
                val lenLong = ImageContainerInspector.readUInt32BE(headerBuf, 0)
                if (lenLong < 0L || lenLong > Int.MAX_VALUE) break
                val len = lenLong.toInt()
                val dataStart = pos + 8L
                val chunkEnd = dataStart + lenLong + 4L
                if (chunkEnd > fileLen) break
                val tag = readInt32BE(headerBuf, 4)

                when (tag) {
                    TAG_IHDR -> {
                        if (len == 13 && readFullyAt(channel, dataStart, ihdrTemplate, 0, 13)) {
                            hasIhdr = true
                            canvasWidth = readInt32BE(ihdrTemplate, 0)
                            canvasHeight = readInt32BE(ihdrTemplate, 4)
                        } else {
                            return null
                        }
                    }
                    TAG_ACTL -> {
                        if (len >= 8 && readFullyAt(channel, dataStart, metaScratch, 0, 8)) {
                            numFramesDeclared = ImageContainerInspector.readUInt32BE(metaScratch, 0).toInt()
                            numPlays = ImageContainerInspector.readUInt32BE(metaScratch, 4).toInt()
                        }
                    }
                    TAG_FCTL -> {
                        if (len >= 26 && readFullyAt(channel, dataStart, metaScratch, 0, 26)) {
                            val fw = readInt32BE(metaScratch, 4)
                            val fh = readInt32BE(metaScratch, 8)
                            val fx = readInt32BE(metaScratch, 12)
                            val fy = readInt32BE(metaScratch, 16)
                            if (!hasIhdr ||
                                canvasWidth <= 0 ||
                                canvasHeight <= 0 ||
                                fw <= 0 ||
                                fh <= 0 ||
                                fx < 0 ||
                                fy < 0 ||
                                fx.toLong() + fw.toLong() > canvasWidth.toLong() ||
                                fy.toLong() + fh.toLong() > canvasHeight.toLong()
                            ) {
                                return null
                            }
                            if (frameBuilders.size >= maxFrames) {
                                stoppedByLimit = true
                                break
                            }
                            val delayNum = readUInt16BE(metaScratch, 20)
                            val delayDenRaw = readUInt16BE(metaScratch, 22)
                            val delayDen = if (delayDenRaw == 0) 100 else delayDenRaw
                            val rawMs = ((delayNum.toDouble() * 1000.0) / delayDen.toDouble()).roundToLong()
                            val delayMs = if (rawMs < 20L) 100L else rawMs
                            val disposeOp = ApngDisposeOp.fromCode(metaScratch[24].toInt() and 0xFF)
                            val blendOp = ApngBlendOp.fromCode(metaScratch[25].toInt() and 0xFF)

                            val builder = MutableFileFrameBuilder(
                                width = fw,
                                height = fh,
                                xOffset = fx,
                                yOffset = fy,
                                delayMs = delayMs,
                                disposeOp = disposeOp,
                                blendOp = blendOp,
                            )
                            frameBuilders.add(builder)
                            currentFrame = builder
                        }
                    }
                    TAG_IDAT -> {
                        sawIdat = true
                        val active = currentFrame
                        if (active != null && frameBuilders.size == 1) {
                            active.addPayloadSlice(dataStart, len)
                        }
                    }
                    TAG_FDAT -> {
                        val active = currentFrame
                        if (active != null && len > 4) {
                            active.addPayloadSlice(dataStart + 4L, len - 4)
                        }
                    }
                    TAG_IEND -> break
                    else -> {
                        if (!sawIdat && isSharedAncillaryTag(tag)) {
                            // Guard against malformed huge ancillary chunks.
                            if (sharedBytesTotal + lenLong + 12L <= MAX_SHARED_ANCILLARY_BYTES) {
                                val list = sharedSlices ?: ArrayList<FileChunkSlice>(4).also { sharedSlices = it }
                                list.add(FileChunkSlice(typeTag = tag, dataOffset = dataStart, dataLength = len))
                                sharedBytesTotal += lenLong + 12L
                            }
                        }
                    }
                }
                if (stoppedByLimit) break
                pos = chunkEnd
            }

            if (!hasIhdr || numFramesDeclared <= 1 || frameBuilders.size <= 1) return null
            if (canvasWidth <= 0 || canvasHeight <= 0) return null

            var validCount = 0
            for (i in frameBuilders.indices) {
                if (frameBuilders[i].payloadCount > 0) validCount++
            }
            if (validCount <= 1) return null

            val crc = CRC32()
            val sharedBlock = buildSharedChunksBlockFromChannel(channel, sharedSlices, crc) ?: return null

            val metas = arrayOfNulls<ApngFrameMeta>(validCount)
            val counts = IntArray(validCount)
            val offsetsArr = arrayOfNulls<LongArray>(validCount)
            val lengthsArr = arrayOfNulls<IntArray>(validCount)
            val totals = IntArray(validCount)
            var outIdx = 0
            for (i in frameBuilders.indices) {
                val fb = frameBuilders[i]
                if (fb.payloadCount == 0) continue
                metas[outIdx] = ApngFrameMeta(
                    width = fb.width,
                    height = fb.height,
                    xOffset = fb.xOffset,
                    yOffset = fb.yOffset,
                    delayMs = fb.delayMs,
                    disposeOp = fb.disposeOp,
                    blendOp = fb.blendOp,
                )
                counts[outIdx] = fb.payloadCount
                offsetsArr[outIdx] = if (fb.payloadCount == fb.payloadOffsets.size) fb.payloadOffsets else fb.payloadOffsets.copyOf(fb.payloadCount)
                lengthsArr[outIdx] = if (fb.payloadCount == fb.payloadLengths.size) fb.payloadLengths else fb.payloadLengths.copyOf(fb.payloadCount)
                totals[outIdx] = fb.totalPayloadBytes
                outIdx++
            }

            @Suppress("UNCHECKED_CAST")
            val stream = ApngFileStream(
                raf = raf,
                channel = channel,
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                numPlays = numPlays,
                ihdrTemplate = ihdrTemplate,
                sharedBlock = sharedBlock,
                frameMetas = metas as Array<ApngFrameMeta>,
                payloadCounts = counts,
                payloadOffsets = offsetsArr as Array<LongArray>,
                payloadLengths = lengthsArr as Array<IntArray>,
                totalPayloadBytes = totals,
            )
            transferred = true
            return stream
        } finally {
            if (!transferred) {
                runCatching { channel.close() }
                runCatching { raf.close() }
            }
        }
    }

    /**
     * Streams every frame of a valid multi-frame APNG [file] through [onFrame] using a single
     * reusable PNG scratch buffer and zero retained compressed file bytes in heap.
     */
    inline fun forEachFrame(
        file: File,
        maxFrames: Int = 120,
        onHeader: (canvasWidth: Int, canvasHeight: Int, numPlays: Int, frameCount: Int) -> Unit = { _, _, _, _ -> },
        onFrame: (index: Int, meta: ApngFrameMeta, pngBytes: ByteArray, pngLength: Int) -> Unit,
    ): Boolean {
        val stream = parseStream(file, maxFrames = maxFrames) ?: return false
        return stream.use { s ->
            onHeader(s.canvasWidth, s.canvasHeight, s.numPlays, s.frameCount)
            val crc = CRC32()
            var scratch = ByteArray(s.maxFramePngBytes)
            val ihdrScratch = s.copyIhdrTemplate()
            for (i in 0 until s.frameCount) {
                val needed = s.framePngSize(i)
                if (scratch.size < needed) {
                    scratch = ByteArray(needed)
                }
                val written = s.writeFramePng(index = i, dst = scratch, crc = crc, ihdrScratch = ihdrScratch)
                onFrame(i, s.frameMeta(i), scratch, written)
            }
            true
        }
    }

    /**
     * Streams every frame of a valid multi-frame APNG through [onFrame] using a single reusable
     * PNG scratch buffer (`pngBytes[0 until pngLength]`).
     *
     * Note: [pngBytes] is reused across invocations of [onFrame]; callers must consume/decode it
     * within the callback (or copy `pngBytes.copyOf(pngLength)` if retaining it).
     *
     * Returns `true` if [bytes] was a valid multi-frame APNG, `false` otherwise.
     */
    inline fun forEachFrame(
        bytes: ByteArray,
        maxFrames: Int = 120,
        onHeader: (canvasWidth: Int, canvasHeight: Int, numPlays: Int, frameCount: Int) -> Unit = { _, _, _, _ -> },
        onFrame: (index: Int, meta: ApngFrameMeta, pngBytes: ByteArray, pngLength: Int) -> Unit,
    ): Boolean {
        val stream = parseStream(bytes, maxFrames = maxFrames) ?: return false
        onHeader(stream.canvasWidth, stream.canvasHeight, stream.numPlays, stream.frameCount)
        val crc = CRC32()
        var scratch = ByteArray(stream.maxFramePngBytes)
        val ihdrScratch = stream.copyIhdrTemplate()
        for (i in 0 until stream.frameCount) {
            val needed = stream.framePngSize(i)
            if (scratch.size < needed) {
                scratch = ByteArray(needed)
            }
            val written = stream.writeFramePng(index = i, dst = scratch, crc = crc, ihdrScratch = ihdrScratch)
            onFrame(i, stream.frameMeta(i), scratch, written)
        }
        return true
    }

    fun extractFrames(
        bytes: ByteArray,
        maxFrames: Int = 120,
    ): ApngSequence? {
        val stream = parseStream(bytes, maxFrames = maxFrames) ?: return null
        val crc = CRC32()
        val completedFrames = ArrayList<ApngFrame>(stream.frameCount)
        for (i in 0 until stream.frameCount) {
            val meta = stream.frameMeta(i)
            val pngBytes = stream.extractFramePng(i, crc)
            completedFrames.add(
                ApngFrame(
                    width = meta.width,
                    height = meta.height,
                    xOffset = meta.xOffset,
                    yOffset = meta.yOffset,
                    delayMs = meta.delayMs,
                    disposeOp = meta.disposeOp,
                    blendOp = meta.blendOp,
                    pngBytes = pngBytes,
                ),
            )
        }
        return ApngSequence(
            canvasWidth = stream.canvasWidth,
            canvasHeight = stream.canvasHeight,
            numPlays = stream.numPlays,
            frames = completedFrames,
        )
    }

    private fun buildSharedChunksBlock(
        src: ByteArray,
        sharedSlices: List<ChunkSlice>?,
        crc: CRC32,
    ): ByteArray {
        if (sharedSlices.isNullOrEmpty()) return EMPTY_BYTES
        var totalSize = 0
        for (i in sharedSlices.indices) {
            totalSize += 12 + sharedSlices[i].dataLength
        }
        val out = ByteArray(totalSize)
        var cursor = 0
        for (i in sharedSlices.indices) {
            val slice = sharedSlices[i]
            val len = slice.dataLength
            writeInt32BE(out, cursor, len)
            System.arraycopy(src, slice.typeOffset, out, cursor + 4, 4)
            if (len > 0) {
                System.arraycopy(src, slice.dataOffset, out, cursor + 8, len)
            }
            crc.reset()
            crc.update(src, slice.typeOffset, 4)
            if (len > 0) {
                crc.update(src, slice.dataOffset, len)
            }
            writeInt32BE(out, cursor + 8 + len, crc.value.toInt())
            cursor += 12 + len
        }
        return out
    }

    internal fun writeStandalonePngInto(
        src: ByteArray,
        dst: ByteArray,
        frameIhdr: ByteArray,
        sharedBlock: ByteArray,
        width: Int,
        height: Int,
        payloadCount: Int,
        payloadOffsets: IntArray,
        payloadLengths: IntArray,
        crc: CRC32,
    ): Int {
        var cursor = 0

        System.arraycopy(PNG_SIGNATURE, 0, dst, cursor, PNG_SIGNATURE.size)
        cursor += PNG_SIGNATURE.size

        writeInt32BE(frameIhdr, 0, width)
        writeInt32BE(frameIhdr, 4, height)
        cursor = writePngChunk(dst, cursor, IHDR_TYPE_BYTES, frameIhdr, 0, 13, crc)

        if (sharedBlock.isNotEmpty()) {
            System.arraycopy(sharedBlock, 0, dst, cursor, sharedBlock.size)
            cursor += sharedBlock.size
        }

        for (i in 0 until payloadCount) {
            cursor = writePngChunk(dst, cursor, IDAT_TYPE_BYTES, src, payloadOffsets[i], payloadLengths[i], crc)
        }

        System.arraycopy(IEND_CHUNK, 0, dst, cursor, IEND_CHUNK.size)
        cursor += IEND_CHUNK.size
        return cursor
    }

    private fun writePngChunk(
        dst: ByteArray,
        offset: Int,
        typeBytes: ByteArray,
        dataSrc: ByteArray,
        dataOffset: Int,
        dataLength: Int,
        crc: CRC32,
    ): Int {
        writeInt32BE(dst, offset, dataLength)
        System.arraycopy(typeBytes, 0, dst, offset + 4, 4)
        if (dataLength > 0) {
            System.arraycopy(dataSrc, dataOffset, dst, offset + 8, dataLength)
        }
        crc.reset()
        crc.update(typeBytes, 0, 4)
        if (dataLength > 0) {
            crc.update(dataSrc, dataOffset, dataLength)
        }
        writeInt32BE(dst, offset + 8 + dataLength, crc.value.toInt())
        return offset + 12 + dataLength
    }

    internal fun writeStandalonePngFromChannelInto(
        channel: FileChannel,
        dst: ByteArray,
        frameIhdr: ByteArray,
        sharedBlock: ByteArray,
        width: Int,
        height: Int,
        payloadCount: Int,
        payloadOffsets: LongArray,
        payloadLengths: IntArray,
        crc: CRC32,
    ): Int {
        var cursor = 0

        System.arraycopy(PNG_SIGNATURE, 0, dst, cursor, PNG_SIGNATURE.size)
        cursor += PNG_SIGNATURE.size

        writeInt32BE(frameIhdr, 0, width)
        writeInt32BE(frameIhdr, 4, height)
        cursor = writePngChunk(dst, cursor, IHDR_TYPE_BYTES, frameIhdr, 0, 13, crc)

        if (sharedBlock.isNotEmpty()) {
            System.arraycopy(sharedBlock, 0, dst, cursor, sharedBlock.size)
            cursor += sharedBlock.size
        }

        for (i in 0 until payloadCount) {
            val len = payloadLengths[i]
            writeInt32BE(dst, cursor, len)
            System.arraycopy(IDAT_TYPE_BYTES, 0, dst, cursor + 4, 4)
            if (len > 0) {
                if (!readFullyAt(channel, payloadOffsets[i], dst, cursor + 8, len)) {
                    throw IOException("Unexpected EOF while reading APNG frame payload")
                }
            }
            crc.reset()
            crc.update(IDAT_TYPE_BYTES, 0, 4)
            if (len > 0) {
                crc.update(dst, cursor + 8, len)
            }
            writeInt32BE(dst, cursor + 8 + len, crc.value.toInt())
            cursor += 12 + len
        }

        System.arraycopy(IEND_CHUNK, 0, dst, cursor, IEND_CHUNK.size)
        cursor += IEND_CHUNK.size
        return cursor
    }

    private fun buildSharedChunksBlockFromChannel(
        channel: FileChannel,
        sharedSlices: List<FileChunkSlice>?,
        crc: CRC32,
    ): ByteArray? {
        if (sharedSlices.isNullOrEmpty()) return EMPTY_BYTES
        var totalSize = 0
        for (i in sharedSlices.indices) {
            totalSize += 12 + sharedSlices[i].dataLength
        }
        val out = ByteArray(totalSize)
        var cursor = 0
        for (i in sharedSlices.indices) {
            val slice = sharedSlices[i]
            val len = slice.dataLength
            writeInt32BE(out, cursor, len)
            writeInt32BE(out, cursor + 4, slice.typeTag)
            if (len > 0 && !readFullyAt(channel, slice.dataOffset, out, cursor + 8, len)) {
                return null
            }
            crc.reset()
            crc.update(out, cursor + 4, 4 + len)
            writeInt32BE(out, cursor + 8 + len, crc.value.toInt())
            cursor += 12 + len
        }
        return out
    }

    private fun readFullyAt(
        channel: FileChannel,
        position: Long,
        dst: ByteArray,
        offset: Int,
        length: Int,
    ): Boolean {
        if (length <= 0) return true
        val buf = ByteBuffer.wrap(dst, offset, length)
        var pos = position
        while (buf.hasRemaining()) {
            val read = channel.read(buf, pos)
            if (read < 0) return false
            pos += read.toLong()
        }
        return true
    }

    private const val MAX_SHARED_ANCILLARY_BYTES = 4L * 1024L * 1024L

    private val EMPTY_BYTES = ByteArray(0)

    private fun writeInt32BE(dst: ByteArray, offset: Int, value: Int) {
        dst[offset] = ((value ushr 24) and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        dst[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        dst[offset + 3] = (value and 0xFF).toByte()
    }

    private fun readInt32BE(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)

    private fun readUInt16BE(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or
            (bytes[offset + 1].toInt() and 0xFF)
}
