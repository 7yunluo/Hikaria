// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

enum class GifInspectStatus {
    NOT_GIF,
    VALID,
    NEEDS_REPAIR,
    UNREPAIRABLE,
}

@Immutable
data class GifInspectResult(
    val status: GifInspectStatus,
    val completeFrames: Int,
    val lastValidEndOffset: Long,
)

/**
 * Repairs common real-world GIF stream truncation issues (missing 0x3B trailer or an
 * incomplete trailing frame/sub-block sequence) so native decoders such as Skia Codec
 * and Android ImageDecoder can still play all intact frames instead of failing or freezing.
 */
object GifStreamSanitizer {
    private const val STREAM_BUFFER_SIZE = 16 * 1024

    /**
     * Streaming file inspector using a fixed 16 KB heap buffer (zero full-file `readBytes()`).
     * Mirrors the exact structural checks of [sanitizeTruncatedOrMissingTrailer].
     */
    fun inspectFile(file: File): GifInspectResult {
        if (!file.exists() || !file.isFile) {
            return GifInspectResult(GifInspectStatus.NOT_GIF, 0, 0L)
        }
        return FileInputStream(file).use { raw ->
            val reader = BufferedChunkReader(raw, STREAM_BUFFER_SIZE)
            val header = ByteArray(13)
            val headerRead = reader.readInto(header, 13)
            if (headerRead < 6 || !ImageContainerInspector.isGifHeader(header, headerRead)) {
                return@use GifInspectResult(GifInspectStatus.NOT_GIF, 0, 0L)
            }
            if (headerRead < 13) {
                return@use GifInspectResult(GifInspectStatus.UNREPAIRABLE, 0, 0L)
            }

            var pos = 13L
            val lsdPacked = header[10].toInt() and 0xFF
            if ((lsdPacked and 0x80) != 0) {
                val gctSize = 3L * (1 shl ((lsdPacked and 0x07) + 1))
                if (!reader.skipExact(gctSize)) {
                    return@use GifInspectResult(GifInspectStatus.UNREPAIRABLE, 0, 0L)
                }
                pos += gctSize
            }

            var completeFrames = 0
            var lastValidEnd = pos
            var sawTrailer = false
            var truncated = false
            val descScratch = ByteArray(9)

            while (true) {
                val intro = reader.readByte()
                if (intro < 0) break
                pos += 1L
                when (intro) {
                    0x3B -> {
                        sawTrailer = true
                        break
                    }
                    0x21 -> {
                        // Extension block: 0x21 + label(1) + sub-blocks
                        if (reader.readByte() < 0) {
                            truncated = true
                            break
                        }
                        pos += 1L
                        val subBytes = reader.skipSubBlocks()
                        if (subBytes < 0L) {
                            truncated = true
                            break
                        }
                        pos += subBytes
                    }
                    0x2C -> {
                        // Image Descriptor (9 remaining bytes after 0x2C): left(2)+top(2)+w(2)+h(2)+packed(1)
                        if (reader.readInto(descScratch, 9) < 9) {
                            truncated = true
                            break
                        }
                        pos += 9L
                        val imgPacked = descScratch[8].toInt() and 0xFF
                        if ((imgPacked and 0x80) != 0) {
                            val lctSize = 3L * (1 shl ((imgPacked and 0x07) + 1))
                            if (!reader.skipExact(lctSize)) {
                                truncated = true
                                break
                            }
                            pos += lctSize
                        }
                        // LZW minimum code size (1 byte) + image data sub-blocks
                        if (reader.readByte() < 0) {
                            truncated = true
                            break
                        }
                        pos += 1L
                        val subBytes = reader.skipSubBlocks()
                        if (subBytes < 0L) {
                            truncated = true
                            break
                        }
                        pos += subBytes
                        completeFrames++
                        lastValidEnd = pos
                    }
                    else -> {
                        truncated = true
                        break
                    }
                }
            }

            when {
                completeFrames <= 0 -> GifInspectResult(GifInspectStatus.UNREPAIRABLE, 0, 0L)
                sawTrailer && !truncated -> GifInspectResult(GifInspectStatus.VALID, completeFrames, lastValidEnd)
                else -> GifInspectResult(GifInspectStatus.NEEDS_REPAIR, completeFrames, lastValidEnd)
            }
        }
    }

    /**
     * Streams intact GIF bytes up to the last complete frame from [source] to [dest] with a
     * trailing `0x3B` byte via a sibling temporary file + atomic move (safe when `dest == source`).
     *
     * Returns `true` if [source] needed repair and was successfully written to [dest], or `false`
     * if [source] is already valid or unrepairable.
     */
    @JvmOverloads
    fun repairFileTo(
        source: File,
        dest: File,
        precomputedInspect: GifInspectResult? = null,
    ): Boolean {
        val inspect = precomputedInspect ?: inspectFile(source)
        if (inspect.status != GifInspectStatus.NEEDS_REPAIR || inspect.lastValidEndOffset <= 0L) {
            return false
        }
        val parentDir = dest.parentFile ?: source.parentFile ?: File(".")
        parentDir.mkdirs()
        val tmpFile = File(parentDir, "${dest.name}.${System.nanoTime()}.gifrepair.tmp")
        var moved = false
        try {
            val copyBuf = ByteArray(STREAM_BUFFER_SIZE)
            var remaining = inspect.lastValidEndOffset
            FileInputStream(source).use { input ->
                FileOutputStream(tmpFile).use { output ->
                    while (remaining > 0L) {
                        val toRead = minOf(copyBuf.size.toLong(), remaining).toInt()
                        val read = input.read(copyBuf, 0, toRead)
                        if (read < 0) break
                        if (read == 0) continue
                        output.write(copyBuf, 0, read)
                        remaining -= read.toLong()
                    }
                    if (remaining != 0L) {
                        return false
                    }
                    output.write(0x3B)
                    output.flush()
                }
            }
            try {
                Files.move(
                    tmpFile.toPath(),
                    dest.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Throwable) {
                Files.move(
                    tmpFile.toPath(),
                    dest.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            moved = true
            return true
        } finally {
            if (!moved) {
                runCatching { tmpFile.delete() }
            }
        }
    }

    private class BufferedChunkReader(
        private val input: InputStream,
        bufferSize: Int,
    ) {
        private val buf = ByteArray(bufferSize)
        private var pos = 0
        private var limit = 0

        private fun refill(): Boolean {
            pos = 0
            limit = 0
            while (true) {
                val n = input.read(buf, 0, buf.size)
                if (n < 0) return false
                if (n > 0) {
                    limit = n
                    return true
                }
            }
        }

        fun readByte(): Int {
            if (pos >= limit && !refill()) return -1
            return buf[pos++].toInt() and 0xFF
        }

        fun readInto(dst: ByteArray, length: Int): Int {
            var copied = 0
            while (copied < length) {
                if (pos >= limit && !refill()) break
                val avail = minOf(limit - pos, length - copied)
                System.arraycopy(buf, pos, dst, copied, avail)
                pos += avail
                copied += avail
            }
            return copied
        }

        fun skipExact(count: Long): Boolean {
            var remaining = count
            while (remaining > 0L) {
                val avail = limit - pos
                if (avail > 0) {
                    val take = minOf(avail.toLong(), remaining).toInt()
                    pos += take
                    remaining -= take.toLong()
                } else {
                    if (!refill()) return false
                }
            }
            return true
        }

        fun skipSubBlocks(): Long {
            var total = 0L
            while (true) {
                val blockSize = readByte()
                if (blockSize < 0) return -1L
                total += 1L
                if (blockSize == 0) return total
                if (!skipExact(blockSize.toLong())) return -1L
                total += blockSize.toLong()
            }
        }
    }

    /**
     * If [bytes] is a valid GIF missing its trailing 0x3B byte or containing an incomplete
     * trailing image/extension block after >= 1 complete frame, returns a repaired copy
     * truncated cleanly after the last complete image frame with 0x3B appended.
     * Returns null when [bytes] is already structurally terminated (or not a repairable GIF).
     */
    fun sanitizeTruncatedOrMissingTrailer(bytes: ByteArray): ByteArray? {
        if (!ImageContainerInspector.isGifHeader(bytes, bytes.size)) return null
        val len = bytes.size
        if (len < 13) return null

        var pos = 6
        // Logical Screen Descriptor (7 bytes)
        val lsdPacked = bytes[pos + 4].toInt() and 0xFF
        pos += 7
        if ((lsdPacked and 0x80) != 0) {
            val gctSize = 3 * (1 shl ((lsdPacked and 0x07) + 1))
            if (pos + gctSize > len) return null
            pos += gctSize
        }

        var completeFrames = 0
        var lastValidEnd = pos
        var sawTrailer = false
        var truncated = false

        while (pos < len) {
            val intro = bytes[pos].toInt() and 0xFF
            when (intro) {
                0x3B -> {
                    sawTrailer = true
                    break
                }
                0x21 -> {
                    // Extension block: 0x21 + label(1) + sub-blocks
                    if (pos + 2 > len) {
                        truncated = true
                        break
                    }
                    pos += 2
                    val nextPos = skipSubBlocks(bytes, pos, len)
                    if (nextPos < 0) {
                        truncated = true
                        break
                    }
                    pos = nextPos
                    // Application extensions & comments can terminate safely before any frames;
                    // Graphics Control Extensions (0xF9) should precede an image descriptor.
                }
                0x2C -> {
                    // Image Descriptor (10 bytes): 0x2C + left(2)+top(2)+w(2)+h(2)+packed(1)
                    if (pos + 10 > len) {
                        truncated = true
                        break
                    }
                    val imgPacked = bytes[pos + 9].toInt() and 0xFF
                    pos += 10
                    if ((imgPacked and 0x80) != 0) {
                        val lctSize = 3 * (1 shl ((imgPacked and 0x07) + 1))
                        if (pos + lctSize > len) {
                            truncated = true
                            break
                        }
                        pos += lctSize
                    }
                    // LZW minimum code size (1 byte) + image data sub-blocks
                    if (pos >= len) {
                        truncated = true
                        break
                    }
                    pos += 1
                    val nextPos = skipSubBlocks(bytes, pos, len)
                    if (nextPos < 0) {
                        truncated = true
                        break
                    }
                    pos = nextPos
                    completeFrames++
                    lastValidEnd = pos
                }
                else -> {
                    truncated = true
                    break
                }
            }
        }

        if (completeFrames <= 0) return null
        if (sawTrailer && !truncated) return null

        val out = ByteArray(lastValidEnd + 1)
        System.arraycopy(bytes, 0, out, 0, lastValidEnd)
        out[lastValidEnd] = 0x3B
        return out
    }

    private fun skipSubBlocks(bytes: ByteArray, start: Int, len: Int): Int {
        var pos = start
        while (pos < len) {
            val blockSize = bytes[pos].toInt() and 0xFF
            pos++
            if (blockSize == 0) {
                return pos
            }
            if (pos + blockSize > len) {
                return -1
            }
            pos += blockSize
        }
        return -1
    }
}
