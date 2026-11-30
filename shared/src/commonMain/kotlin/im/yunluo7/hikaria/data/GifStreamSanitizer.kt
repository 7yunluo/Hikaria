// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

/**
 * Repairs common real-world GIF stream truncation issues (missing 0x3B trailer or an
 * incomplete trailing frame/sub-block sequence) so native decoders such as Skia Codec
 * and Android ImageDecoder can still play all intact frames instead of failing or freezing.
 */
object GifStreamSanitizer {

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
