// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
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

object ApngCodec {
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

    fun extractFrames(
        bytes: ByteArray,
        maxFrames: Int = 120,
    ): ApngSequence? {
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

        val crc = CRC32()
        // Pre-serialize shared ancillary chunks (with fresh CRCs) once instead of per frame.
        val sharedBlock = buildSharedChunksBlock(bytes, sharedSlices, crc)
        val frameIhdrScratch = ByteArray(13)
        System.arraycopy(bytes, ihdrOffset, frameIhdrScratch, 0, 13)

        val completedFrames = ArrayList<ApngFrame>(frameBuilders.size)
        for (i in frameBuilders.indices) {
            val fb = frameBuilders[i]
            if (fb.payloadCount == 0) continue
            val pngBytes = buildStandalonePng(bytes, frameIhdrScratch, sharedBlock, fb, crc)
            completedFrames.add(
                ApngFrame(
                    width = fb.width,
                    height = fb.height,
                    xOffset = fb.xOffset,
                    yOffset = fb.yOffset,
                    delayMs = fb.delayMs,
                    disposeOp = fb.disposeOp,
                    blendOp = fb.blendOp,
                    pngBytes = pngBytes,
                ),
            )
        }
        if (completedFrames.size <= 1) return null
        return ApngSequence(
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            numPlays = numPlays,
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

    private fun buildStandalonePng(
        src: ByteArray,
        frameIhdr: ByteArray,
        sharedBlock: ByteArray,
        frame: MutableFrameBuilder,
        crc: CRC32,
    ): ByteArray {
        val totalSize = PNG_SIGNATURE.size +
            (12 + 13) +
            sharedBlock.size +
            (frame.payloadCount * 12 + frame.totalPayloadBytes) +
            IEND_CHUNK.size
        val out = ByteArray(totalSize)
        var cursor = 0

        System.arraycopy(PNG_SIGNATURE, 0, out, cursor, PNG_SIGNATURE.size)
        cursor += PNG_SIGNATURE.size

        writeInt32BE(frameIhdr, 0, frame.width)
        writeInt32BE(frameIhdr, 4, frame.height)
        cursor = writePngChunk(out, cursor, IHDR_TYPE_BYTES, frameIhdr, 0, 13, crc)

        if (sharedBlock.isNotEmpty()) {
            System.arraycopy(sharedBlock, 0, out, cursor, sharedBlock.size)
            cursor += sharedBlock.size
        }

        val offsets = frame.payloadOffsets
        val lengths = frame.payloadLengths
        for (i in 0 until frame.payloadCount) {
            cursor = writePngChunk(out, cursor, IDAT_TYPE_BYTES, src, offsets[i], lengths[i], crc)
        }

        System.arraycopy(IEND_CHUNK, 0, out, cursor, IEND_CHUNK.size)
        return out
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
