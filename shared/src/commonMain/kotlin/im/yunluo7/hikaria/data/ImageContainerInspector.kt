// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import java.io.File
import java.io.FileInputStream

enum class ImageContainerKind(
    val canonicalExtension: String,
    val canonicalMimeType: String,
    val isAnimated: Boolean,
    val mayBeAnimated: Boolean,
) {
    GIF("gif", "image/gif", isAnimated = true, mayBeAnimated = true),
    ANIMATED_WEBP("webp", "image/webp", isAnimated = true, mayBeAnimated = true),
    STATIC_WEBP("webp", "image/webp", isAnimated = false, mayBeAnimated = true),
    APNG("png", "image/png", isAnimated = true, mayBeAnimated = true),
    STATIC_PNG("png", "image/png", isAnimated = false, mayBeAnimated = false),
    JPEG("jpg", "image/jpeg", isAnimated = false, mayBeAnimated = false),
    BMP("bmp", "image/bmp", isAnimated = false, mayBeAnimated = false),
    ANIMATED_HEIF("heif", "image/heif", isAnimated = true, mayBeAnimated = true),
    HEIF("heif", "image/heif", isAnimated = false, mayBeAnimated = false),
    UNKNOWN("", "", isAnimated = false, mayBeAnimated = false),
}

object ImageContainerInspector {
    private const val FAST_HEADER_PROBE_BYTES = 512
    private const val MAX_HEADER_PROBE_BYTES = 64 * 1024
    private val EMPTY_BYTES = ByteArray(0)

    private const val TAG_ANIM = 0x414E494D // "ANIM"
    private const val TAG_ACTL = 0x6163544C // "acTL"
    private const val TAG_IDAT = 0x49444154 // "IDAT"
    private const val TAG_IEND = 0x49454E44 // "IEND"

    private const val PNG_STATUS_STATIC = 0
    private const val PNG_STATUS_APNG = 1
    private const val PNG_STATUS_INCONCLUSIVE = 2

    fun readFilePrefix(file: File, maxBytes: Int = MAX_HEADER_PROBE_BYTES): ByteArray {
        if (!file.exists() || !file.isFile || maxBytes <= 0) return EMPTY_BYTES
        val fileLen = file.length()
        val targetSize = if (fileLen > 0L) minOf(fileLen, maxBytes.toLong()).toInt() else maxBytes
        if (targetSize <= 0) return EMPTY_BYTES
        val buf = ByteArray(targetSize)
        val n = runCatching {
            FileInputStream(file).use { input ->
                var total = 0
                while (total < buf.size) {
                    val read = input.read(buf, total, buf.size - total)
                    if (read <= 0) break
                    total += read
                }
                total
            }
        }.getOrDefault(0)
        if (n <= 0) return EMPTY_BYTES
        return if (n == buf.size) buf else buf.copyOf(n)
    }

    fun inspectFile(file: File): ImageContainerKind {
        if (!file.exists() || !file.isFile) return ImageContainerKind.UNKNOWN
        val fileLen = file.length()
        val fastSize = if (fileLen > 0L) minOf(fileLen, FAST_HEADER_PROBE_BYTES.toLong()).toInt() else FAST_HEADER_PROBE_BYTES
        if (fastSize <= 0) return ImageContainerKind.UNKNOWN
        val fastBuf = ByteArray(fastSize)
        val fastRead = runCatching {
            FileInputStream(file).use { input ->
                var total = 0
                while (total < fastBuf.size) {
                    val read = input.read(fastBuf, total, fastBuf.size - total)
                    if (read <= 0) break
                    total += read
                }
                total
            }
        }.getOrDefault(0)
        if (fastRead <= 0) return ImageContainerKind.UNKNOWN
        val readWholeFile = fileLen in 1L..FAST_HEADER_PROBE_BYTES.toLong() || fastRead < FAST_HEADER_PROBE_BYTES

        if (isPngHeader(fastBuf, fastRead)) {
            return when (probePngApngStatus(fastBuf, fastRead)) {
                PNG_STATUS_APNG -> ImageContainerKind.APNG
                PNG_STATUS_STATIC -> ImageContainerKind.STATIC_PNG
                else -> if (readWholeFile) {
                    ImageContainerKind.STATIC_PNG
                } else {
                    val fullPrefix = readFilePrefix(file, MAX_HEADER_PROBE_BYTES)
                    if (fullPrefix.isEmpty()) ImageContainerKind.STATIC_PNG
                    else if (hasApngAnimationControl(fullPrefix, fullPrefix.size)) ImageContainerKind.APNG
                    else ImageContainerKind.STATIC_PNG
                }
            }
        }
        if (isWebpHeader(fastBuf, fastRead)) {
            if (isAnimatedWebpHeader(fastBuf, fastRead)) {
                return ImageContainerKind.ANIMATED_WEBP
            }
            if (readWholeFile) {
                return ImageContainerKind.STATIC_WEBP
            }
            val fullPrefix = readFilePrefix(file, MAX_HEADER_PROBE_BYTES)
            return if (fullPrefix.isNotEmpty() && isAnimatedWebpHeader(fullPrefix, fullPrefix.size)) {
                ImageContainerKind.ANIMATED_WEBP
            } else {
                ImageContainerKind.STATIC_WEBP
            }
        }
        return inspectBytes(fastBuf, fastRead)
    }

    fun inspectBytes(bytes: ByteArray, length: Int = bytes.size): ImageContainerKind {
        val n = length.coerceAtMost(bytes.size)
        if (n <= 0) return ImageContainerKind.UNKNOWN

        if (isGifHeader(bytes, n)) {
            return ImageContainerKind.GIF
        }
        if (isWebpHeader(bytes, n)) {
            return if (isAnimatedWebpHeader(bytes, n)) {
                ImageContainerKind.ANIMATED_WEBP
            } else {
                ImageContainerKind.STATIC_WEBP
            }
        }
        if (isPngHeader(bytes, n)) {
            return if (hasApngAnimationControl(bytes, n)) {
                ImageContainerKind.APNG
            } else {
                ImageContainerKind.STATIC_PNG
            }
        }
        if (n >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return ImageContainerKind.JPEG
        }
        if (n >= 2 && bytes[0] == 0x42.toByte() && bytes[1] == 0x4D.toByte()) {
            return ImageContainerKind.BMP
        }
        if (n >= 12 &&
            bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
        ) {
            val brand = readLowerFourCC(bytes, 8)
            return when (brand) {
                0x6D736631, // "msf1"
                0x68657663, // "hevc"
                0x68657678, // "hevx"
                -> ImageContainerKind.ANIMATED_HEIF
                0x68656963, // "heic"
                0x68656978, // "heix"
                0x6D696631, // "mif1"
                0x61766966, // "avif"
                -> ImageContainerKind.HEIF
                else -> ImageContainerKind.UNKNOWN
            }
        }
        return ImageContainerKind.UNKNOWN
    }

    fun isGifHeader(bytes: ByteArray, length: Int = bytes.size): Boolean {
        val n = length.coerceAtMost(bytes.size)
        if (n < 6) return false
        return (bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == '8'.code.toByte() &&
            (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
            bytes[5] == 'a'.code.toByte())
    }

    fun isWebpHeader(bytes: ByteArray, length: Int = bytes.size): Boolean {
        val n = length.coerceAtMost(bytes.size)
        if (n < 12) return false
        return bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
    }

    fun isPngHeader(bytes: ByteArray, length: Int = bytes.size): Boolean {
        val n = length.coerceAtMost(bytes.size)
        if (n < 8) return false
        return bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
    }

    fun isApngBytes(bytes: ByteArray, length: Int = bytes.size): Boolean =
        inspectBytes(bytes, length) == ImageContainerKind.APNG

    fun isAnimatedImageBytes(bytes: ByteArray, length: Int = bytes.size): Boolean =
        inspectBytes(bytes, length).isAnimated

    fun sniffMimeType(bytes: ByteArray, length: Int = bytes.size): String? =
        inspectBytes(bytes, length).canonicalMimeType.takeIf { it.isNotEmpty() }

    fun sniffFileMimeType(file: File): String? =
        inspectFile(file).canonicalMimeType.takeIf { it.isNotEmpty() }

    fun resolveDownloadedImageMeta(
        headerBytes: ByteArray,
        headerLength: Int,
        headerMime: String,
        callerMime: String,
    ): Pair<String, String?> {
        val kind = inspectBytes(headerBytes, headerLength)
        val fallbackMime = callerMime.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: headerMime.ifBlank { callerMime.ifBlank { "application/octet-stream" } }
        return when (kind) {
            ImageContainerKind.APNG -> "image/apng" to "png"
            ImageContainerKind.GIF,
            ImageContainerKind.ANIMATED_WEBP,
            ImageContainerKind.STATIC_WEBP,
            ImageContainerKind.STATIC_PNG,
            ImageContainerKind.JPEG,
            ImageContainerKind.BMP,
            -> kind.canonicalMimeType to kind.canonicalExtension
            ImageContainerKind.ANIMATED_HEIF,
            ImageContainerKind.HEIF,
            -> kind.canonicalMimeType to null
            ImageContainerKind.UNKNOWN -> fallbackMime to null
        }
    }

    fun isAnimatedMime(mimeType: String?): Boolean {
        if (mimeType.isNullOrEmpty()) return false
        var end = mimeType.indexOf(';')
        if (end < 0) end = mimeType.length
        var start = 0
        while (start < end && mimeType[start] <= ' ') start++
        while (end > start && mimeType[end - 1] <= ' ') end--
        val len = end - start
        return (len == 9 && mimeType.regionMatches(start, "image/gif", 0, 9, ignoreCase = true)) ||
            (len == 10 && mimeType.regionMatches(start, "image/apng", 0, 10, ignoreCase = true))
    }

    private fun isAnimatedWebpHeader(bytes: ByteArray, n: Int): Boolean {
        if (n >= 21 &&
            bytes[12] == 'V'.code.toByte() &&
            bytes[13] == 'P'.code.toByte() &&
            bytes[14] == '8'.code.toByte() &&
            bytes[15] == 'X'.code.toByte()
        ) {
            if ((bytes[20].toInt() and 0x02) != 0) return true
        }
        // Fallback scan of initial RIFF chunks in case chunk ordering is non-standard.
        var pos = 12
        while (pos + 8 <= n) {
            if (readInt32BE(bytes, pos) == TAG_ANIM) return true
            val chunkSize = readUInt32LE(bytes, pos + 4)
            if (chunkSize < 0) break
            val step = 8L + chunkSize + (chunkSize and 1L)
            if (step < 8L || pos + step > n) break
            pos += step.toInt()
        }
        return false
    }

    private fun probePngApngStatus(bytes: ByteArray, n: Int): Int {
        var pos = 8
        while (pos + 12 <= n) {
            val len = readUInt32BE(bytes, pos)
            if (len < 0) return PNG_STATUS_STATIC
            val tag = readInt32BE(bytes, pos + 4)
            val dataStart = pos + 8
            if (tag == TAG_ACTL) {
                return if (dataStart + 4 <= n) {
                    if (readUInt32BE(bytes, dataStart) > 1L) PNG_STATUS_APNG else PNG_STATUS_STATIC
                } else {
                    PNG_STATUS_INCONCLUSIVE
                }
            }
            if (tag == TAG_IDAT || tag == TAG_IEND) {
                return PNG_STATUS_STATIC
            }
            val next = dataStart.toLong() + len + 4L
            if (next <= pos) return PNG_STATUS_STATIC
            if (next > n) return PNG_STATUS_INCONCLUSIVE
            pos = next.toInt()
        }
        return PNG_STATUS_INCONCLUSIVE
    }

    private fun hasApngAnimationControl(bytes: ByteArray, n: Int): Boolean =
        probePngApngStatus(bytes, n) == PNG_STATUS_APNG

    private fun readInt32BE(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)

    private fun readLowerFourCC(bytes: ByteArray, offset: Int): Int {
        fun lowerByte(b: Byte): Int {
            val v = b.toInt() and 0xFF
            return if (v in 65..90) v + 32 else v
        }
        return (lowerByte(bytes[offset]) shl 24) or
            (lowerByte(bytes[offset + 1]) shl 16) or
            (lowerByte(bytes[offset + 2]) shl 8) or
            lowerByte(bytes[offset + 3])
    }

    internal fun readUInt32BE(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)

    private fun readUInt32LE(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
}
