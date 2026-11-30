// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import kotlin.math.roundToLong

enum class ApngDisposeOp(val code: Int) {
    NONE(0),
    BACKGROUND(1),
    PREVIOUS(2),
    ;

    companion object {
        fun fromCode(code: Int): ApngDisposeOp =
            entries.firstOrNull { it.code == code } ?: NONE
    }
}

enum class ApngBlendOp(val code: Int) {
    SOURCE(0),
    OVER(1),
    ;

    companion object {
        fun fromCode(code: Int): ApngBlendOp =
            entries.firstOrNull { it.code == code } ?: SOURCE
    }
}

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

    private val SHARED_ANCILLARY_TYPES = setOf(
        "PLTE",
        "tRNS",
        "gAMA",
        "cHRM",
        "sRGB",
        "iCCP",
        "sBIT",
        "bKGD",
        "pHYs",
    )

    private data class RawChunk(
        val type: String,
        val data: ByteArray,
    )

    private data class MutableFrameBuilder(
        val width: Int,
        val height: Int,
        val xOffset: Int,
        val yOffset: Int,
        val delayMs: Long,
        val disposeOp: ApngDisposeOp,
        val blendOp: ApngBlendOp,
        val idatPayloads: MutableList<ByteArray> = mutableListOf(),
    )

    fun extractFrames(
        bytes: ByteArray,
        maxFrames: Int = 120,
    ): ApngSequence? {
        if (!ImageContainerInspector.isPngHeader(bytes, bytes.size)) return null
        var ihdrData: ByteArray? = null
        var numFramesDeclared = 0
        var numPlays = 0
        val sharedChunks = mutableListOf<RawChunk>()
        val frameBuilders = mutableListOf<MutableFrameBuilder>()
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
            val type = String(bytes, pos + 4, 4, Charsets.US_ASCII)

            when (type) {
                "IHDR" -> {
                    if (len == 13) {
                        ihdrData = bytes.copyOfRange(dataStart, dataStart + len)
                    } else {
                        return null
                    }
                }
                "acTL" -> {
                    if (len >= 8) {
                        numFramesDeclared = ImageContainerInspector.readUInt32BE(bytes, dataStart).toInt()
                        numPlays = ImageContainerInspector.readUInt32BE(bytes, dataStart + 4).toInt()
                    }
                }
                "fcTL" -> {
                    if (len >= 26) {
                        val canvasW = ihdrData?.let { readInt32BE(it, 0) } ?: 0
                        val canvasH = ihdrData?.let { readInt32BE(it, 4) } ?: 0
                        val fw = readInt32BE(bytes, dataStart + 4)
                        val fh = readInt32BE(bytes, dataStart + 8)
                        val fx = readInt32BE(bytes, dataStart + 12)
                        val fy = readInt32BE(bytes, dataStart + 16)
                        if (canvasW <= 0 ||
                            canvasH <= 0 ||
                            fw <= 0 ||
                            fh <= 0 ||
                            fx < 0 ||
                            fy < 0 ||
                            fx.toLong() + fw.toLong() > canvasW.toLong() ||
                            fy.toLong() + fh.toLong() > canvasH.toLong()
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
                "IDAT" -> {
                    sawIdat = true
                    // Only attach IDAT when an fcTL preceded it (standard APNG spec).
                    val active = currentFrame
                    if (active != null && frameBuilders.size == 1) {
                        active.idatPayloads.add(bytes.copyOfRange(dataStart, dataStart + len))
                    }
                }
                "fdAT" -> {
                    val active = currentFrame
                    if (active != null && len > 4) {
                        active.idatPayloads.add(bytes.copyOfRange(dataStart + 4, dataStart + len))
                    }
                }
                "IEND" -> break
                else -> {
                    if (!sawIdat && type in SHARED_ANCILLARY_TYPES) {
                        sharedChunks.add(RawChunk(type, bytes.copyOfRange(dataStart, dataStart + len)))
                    }
                }
            }
            if (stoppedByLimit) break
            pos = chunkEnd.toInt()
        }

        val header = ihdrData ?: return null
        if (numFramesDeclared <= 1 || frameBuilders.size <= 1) return null
        val canvasWidth = readInt32BE(header, 0)
        val canvasHeight = readInt32BE(header, 4)
        if (canvasWidth <= 0 || canvasHeight <= 0) return null

        val completedFrames = frameBuilders.mapNotNull { fb ->
            if (fb.idatPayloads.isEmpty()) return@mapNotNull null
            val pngBytes = buildStandalonePng(header, sharedChunks, fb)
            ApngFrame(
                width = fb.width,
                height = fb.height,
                xOffset = fb.xOffset,
                yOffset = fb.yOffset,
                delayMs = fb.delayMs,
                disposeOp = fb.disposeOp,
                blendOp = fb.blendOp,
                pngBytes = pngBytes,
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

    private fun buildStandalonePng(
        baseIhdr: ByteArray,
        sharedChunks: List<RawChunk>,
        frame: MutableFrameBuilder,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(PNG_SIGNATURE)
        val frameIhdr = baseIhdr.copyOf()
        writeInt32BE(frameIhdr, 0, frame.width)
        writeInt32BE(frameIhdr, 4, frame.height)
        writePngChunk(out, "IHDR", frameIhdr)
        for (chunk in sharedChunks) {
            writePngChunk(out, chunk.type, chunk.data)
        }
        for (idat in frame.idatPayloads) {
            writePngChunk(out, "IDAT", idat)
        }
        writePngChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        writeStreamInt32BE(out, data.size)
        out.write(typeBytes)
        out.write(data)
        val crc = CRC32()
        crc.update(typeBytes)
        crc.update(data)
        writeStreamInt32BE(out, crc.value.toInt())
    }

    private fun writeStreamInt32BE(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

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
