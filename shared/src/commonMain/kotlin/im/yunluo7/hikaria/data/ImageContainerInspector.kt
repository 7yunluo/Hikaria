// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import java.io.File
import java.io.FileInputStream
import java.util.Locale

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
    private const val MAX_HEADER_PROBE_BYTES = 64 * 1024

    fun readFilePrefix(file: File, maxBytes: Int = MAX_HEADER_PROBE_BYTES): ByteArray {
        if (!file.exists() || !file.isFile || maxBytes <= 0) return ByteArray(0)
        val buf = ByteArray(maxBytes)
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
        if (n <= 0) return ByteArray(0)
        return if (n == buf.size) buf else buf.copyOf(n)
    }

    fun inspectFile(file: File): ImageContainerKind {
        val prefix = readFilePrefix(file, MAX_HEADER_PROBE_BYTES)
        if (prefix.isEmpty()) return ImageContainerKind.UNKNOWN
        return inspectBytes(prefix, prefix.size)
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
            val brand = String(bytes, 8, 4, Charsets.US_ASCII).lowercase(Locale.US)
            return if (brand == "msf1" || brand == "hevc" || brand == "hevx") {
                ImageContainerKind.ANIMATED_HEIF
            } else if (brand == "heic" || brand == "heix" || brand == "mif1" || brand == "avif") {
                ImageContainerKind.HEIF
            } else {
                ImageContainerKind.UNKNOWN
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
        val clean = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        return clean == "image/gif" || clean == "image/apng"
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
            val tag = String(bytes, pos, 4, Charsets.US_ASCII)
            if (tag == "ANIM") return true
            val chunkSize = readUInt32LE(bytes, pos + 4)
            if (chunkSize < 0) break
            val step = 8L + chunkSize + (chunkSize and 1L)
            if (step <= 8L || pos + step > n) break
            pos += step.toInt()
        }
        return false
    }

    private fun hasApngAnimationControl(bytes: ByteArray, n: Int): Boolean {
        var pos = 8
        while (pos + 12 <= n) {
            val len = readUInt32BE(bytes, pos)
            if (len < 0) return false
            val type = String(bytes, pos + 4, 4, Charsets.US_ASCII)
            val dataStart = pos + 8
            if (type == "acTL") {
                if (dataStart + 4 <= n) {
                    val numFrames = readUInt32BE(bytes, dataStart)
                    return numFrames > 1L
                }
                return false
            }
            if (type == "IDAT" || type == "IEND") {
                return false
            }
            val next = dataStart.toLong() + len + 4L
            if (next <= pos || next > n) return false
            pos = next.toInt()
        }
        return false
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
