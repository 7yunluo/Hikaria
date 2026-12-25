// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class FontContainerFormat(val extension: String) {
    TTF("ttf"),
    OTF("otf"),
    TTC("ttc"),
}

data class InspectedFontFace(
    val ttcIndex: Int,
    val canonicalFamilyName: String,
    val localizedFamilyName: String?,
    val subfamilyName: String,
    val fullName: String,
    val weight: Int,
    val isItalic: Boolean,
    val supportsCjk: Boolean,
    val supportsLatin: Boolean,
    val isColorFont: Boolean,
    val hasWghtAxis: Boolean,
    val minWght: Float,
    val maxWght: Float,
) {
    val displayFamilyName: String
        get() = localizedFamilyName?.takeIf { it.isNotBlank() } ?: canonicalFamilyName
}

sealed interface FontInspectionResult {
    data class Valid(
        val format: FontContainerFormat,
        val faces: List<InspectedFontFace>,
    ) : FontInspectionResult

    data object UnsupportedWebFont : FontInspectionResult
    data object ArchiveFile : FontInspectionResult
    data class Invalid(val reason: String) : FontInspectionResult
}

/**
 * Lightweight, zero-dependency binary OpenType / TrueType / TTC inspector.
 *
 * Uses [RandomAccessFile] seeking so inspecting large CJK font collections (20–40 MB)
 * only reads a few kilobytes of table metadata.
 */
object SfntFontInspector {

    private const val TAG_TTCF = 0x74746366 // "ttcf"
    private const val TAG_SFNT_TRUETYPE = 0x00010000
    private const val TAG_SFNT_OTTO = 0x4F54544F // "OTTO"
    private const val TAG_SFNT_TRUE = 0x74727565 // "true"
    private const val TAG_SFNT_TYP1 = 0x74797031 // "typ1"
    private const val TAG_WOFF = 0x774F4646 // "wOFF"
    private const val TAG_WOFF2 = 0x774F4632 // "wOF2"
    private const val TAG_ZIP_LOCAL = 0x504B0304 // "PK\x03\x04"

    private const val MAX_TTC_FACES = 64
    private const val MAX_TABLES = 128
    private const val MAX_NAME_RECORDS = 512
    private const val MAX_NAME_STRING_BYTES = 1024
    private const val MAX_CMAP_SUBTABLES = 64
    private const val MAX_CMAP4_BYTES = 512 * 1024
    private const val MAX_FVAR_AXES = 32

    private const val PLATFORM_UNICODE = 0
    private const val PLATFORM_MACINTOSH = 1
    private const val PLATFORM_WINDOWS = 3

    private const val LANG_EN_US = 0x0409
    private const val LANG_ZH_CN = 0x0804
    private const val LANG_ZH_SG = 0x1004
    private const val LANG_ZH_TW = 0x0404
    private const val LANG_ZH_HK = 0x0C04

    private const val NAME_ID_FAMILY = 1
    private const val NAME_ID_SUBFAMILY = 2
    private const val NAME_ID_FULL = 4
    private const val NAME_ID_TYPOGRAPHIC_FAMILY = 16
    private const val NAME_ID_TYPOGRAPHIC_SUBFAMILY = 17

    private val COLOR_FONT_TABLES = setOf("CBDT", "CBLC", "COLR", "sbix", "SVG ")

    private val PROBE_LATIN = intArrayOf('A'.code, 'a'.code)
    private val PROBE_CJK = intArrayOf(0x4E2D, 0x7684) // '中', '的'

    fun inspectFile(
        file: File,
        onlyTtcIndex: Int? = null,
        fallbackName: String = file.nameWithoutExtension,
    ): FontInspectionResult {
        if (!file.isFile || !file.canRead()) {
            return FontInspectionResult.Invalid("无法读取字体文件")
        }
        val fileLen = file.length()
        if (fileLen < 12L) {
            return FontInspectionResult.Invalid("文件过小，不是有效的字体文件")
        }
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                inspectRandomAccessFile(raf, fileLen, onlyTtcIndex, fallbackName)
            }
        }.getOrElse { error ->
            FontInspectionResult.Invalid(error.message ?: "解析字体文件失败")
        }
    }

    private fun inspectRandomAccessFile(
        raf: RandomAccessFile,
        fileLen: Long,
        onlyTtcIndex: Int?,
        fallbackName: String,
    ): FontInspectionResult {
        raf.seek(0L)
        val magic = raf.readInt()
        when (magic) {
            TAG_WOFF, TAG_WOFF2 -> return FontInspectionResult.UnsupportedWebFont
            TAG_ZIP_LOCAL -> return FontInspectionResult.ArchiveFile
        }

        val format: FontContainerFormat
        val faceEntries: List<Pair<Int, Long>>
        if (magic == TAG_TTCF) {
            format = FontContainerFormat.TTC
            if (fileLen < 16L) {
                return FontInspectionResult.Invalid("TTC 字体集合文件头损坏")
            }
            raf.skipBytes(4) // majorVersion + minorVersion
            val rawNumFonts = raf.readUnsignedInt()
            if (rawNumFonts <= 0L) {
                return FontInspectionResult.Invalid("TTC 字体集合中不包含有效字体")
            }
            val numFonts = rawNumFonts.coerceAtMost(MAX_TTC_FACES.toLong()).toInt()
            if (12L + numFonts.toLong() * 4L > fileLen) {
                return FontInspectionResult.Invalid("TTC 字体偏移表不完整")
            }
            val offsets = LongArray(numFonts) { raf.readUnsignedInt() }
            faceEntries = if (onlyTtcIndex != null) {
                if (onlyTtcIndex !in 0 until numFonts) {
                    return FontInspectionResult.Invalid("TTC 索引超出范围")
                }
                listOf(onlyTtcIndex to offsets[onlyTtcIndex])
            } else {
                offsets.mapIndexed { idx, off -> idx to off }
            }
        } else if (isValidSfntVersion(magic)) {
            format = if (magic == TAG_SFNT_OTTO) FontContainerFormat.OTF else FontContainerFormat.TTF
            if (onlyTtcIndex != null && onlyTtcIndex != 0) {
                return FontInspectionResult.Invalid("非 TTC 文件不支持非零索引")
            }
            faceEntries = listOf(0 to 0L)
        } else {
            return FontInspectionResult.Invalid("所选文件不是有效的 TTF / OTF / TTC 字体文件")
        }

        val faces = ArrayList<InspectedFontFace>(faceEntries.size)
        for ((ttcIndex, offset) in faceEntries) {
            parseSfntFace(raf, fileLen, offset, ttcIndex, fallbackName)?.let { faces.add(it) }
        }
        if (faces.isEmpty()) {
            return FontInspectionResult.Invalid("字体文件缺少必要的字形或表结构")
        }
        return FontInspectionResult.Valid(format = format, faces = faces)
    }

    private fun isValidSfntVersion(version: Int): Boolean =
        version == TAG_SFNT_TRUETYPE ||
            version == TAG_SFNT_OTTO ||
            version == TAG_SFNT_TRUE ||
            version == TAG_SFNT_TYP1

    private data class TableRange(val offset: Long, val length: Long)

    private fun parseSfntFace(
        raf: RandomAccessFile,
        fileLen: Long,
        faceOffset: Long,
        ttcIndex: Int,
        fallbackName: String,
    ): InspectedFontFace? {
        if (faceOffset < 0L || faceOffset + 12L > fileLen) return null
        raf.seek(faceOffset)
        val sfntVersion = raf.readInt()
        if (!isValidSfntVersion(sfntVersion)) return null
        val numTables = raf.readUnsignedShort()
        if (numTables <= 0 || numTables > MAX_TABLES) return null
        raf.skipBytes(6) // searchRange, entrySelector, rangeShift

        val tableDirEnd = faceOffset + 12L + numTables.toLong() * 16L
        if (tableDirEnd > fileLen) return null

        val tables = HashMap<String, TableRange>(numTables)
        val tagBytes = ByteArray(4)
        for (i in 0 until numTables) {
            raf.readFully(tagBytes)
            val tag = String(tagBytes, StandardCharsets.US_ASCII)
            raf.skipBytes(4) // checksum
            val offset = raf.readUnsignedInt()
            val length = raf.readUnsignedInt()
            if (offset < fileLen && length > 0L) {
                val safeLen = length.coerceAtMost(fileLen - offset)
                tables[tag] = TableRange(offset, safeLen)
            }
        }

        // Valid SFNT fonts must have at least head + maxp + cmap (or glyf/CFF)
        if (!tables.containsKey("head") || !tables.containsKey("maxp")) return null
        val isColorFont = COLOR_FONT_TABLES.any { tables.containsKey(it) }

        val parsedNames = tables["name"]?.let { parseNameTable(raf, it) } ?: ParsedNames()
        val (os2Weight, os2Italic) = tables["OS/2"]?.let { parseOs2Table(raf, it) } ?: (null to null)
        val (headBold, headItalic) = tables["head"]?.let { parseHeadStyle(raf, it) } ?: (false to false)
        val fvarWght = tables["fvar"]?.let { parseFvarWghtAxis(raf, it) }
        val (supportsLatin, supportsCjk) = tables["cmap"]?.let { parseCmapCoverage(raf, it) } ?: (false to false)

        val cleanedFallback = fallbackName
            .replace('_', ' ')
            .trim()
            .ifBlank { "Custom Font" }

        val canonicalFamily = parsedNames.canonicalFamily
            ?.takeIf { it.isNotBlank() }
            ?: parsedNames.localizedFamily?.takeIf { it.isNotBlank() }
            ?: cleanedFallback
        val localizedFamily = parsedNames.localizedFamily
            ?.takeIf { it.isNotBlank() && !it.equals(canonicalFamily, ignoreCase = true) }
        val subfamily = parsedNames.subfamily?.takeIf { it.isNotBlank() } ?: "Regular"
        val fullName = parsedNames.fullName?.takeIf { it.isNotBlank() } ?: canonicalFamily

        val inferredWeight = os2Weight
            ?: inferWeightFromSubfamily(subfamily)
            ?: if (headBold) 700 else 400
        val inferredItalic = os2Italic
            ?: (headItalic || subfamily.contains("italic", ignoreCase = true) || subfamily.contains("oblique", ignoreCase = true))

        return InspectedFontFace(
            ttcIndex = ttcIndex,
            canonicalFamilyName = canonicalFamily,
            localizedFamilyName = localizedFamily,
            subfamilyName = subfamily,
            fullName = fullName,
            weight = inferredWeight.coerceIn(100, 900),
            isItalic = inferredItalic,
            supportsCjk = supportsCjk,
            supportsLatin = supportsLatin,
            isColorFont = isColorFont,
            hasWghtAxis = fvarWght != null,
            minWght = fvarWght?.first ?: inferredWeight.toFloat(),
            maxWght = fvarWght?.second ?: inferredWeight.toFloat(),
        )
    }

    private data class ParsedNames(
        val canonicalFamily: String? = null,
        val localizedFamily: String? = null,
        val subfamily: String? = null,
        val fullName: String? = null,
    )

    private fun parseNameTable(raf: RandomAccessFile, table: TableRange): ParsedNames {
        if (table.length < 6L) return ParsedNames()
        raf.seek(table.offset)
        raf.readUnsignedShort() // format
        val rawCount = raf.readUnsignedShort()
        val stringOffset = raf.readUnsignedShort().toLong()
        val count = rawCount.coerceAtMost(MAX_NAME_RECORDS)
        val storageStart = table.offset + stringOffset
        val tableEnd = table.offset + table.length
        if (storageStart >= tableEnd) return ParsedNames()

        var canonicalFamily: String? = null
        var canonicalFamilyRank = Int.MIN_VALUE
        var localizedFamily: String? = null
        var localizedFamilyRank = Int.MIN_VALUE
        var subfamily: String? = null
        var subfamilyRank = Int.MIN_VALUE
        var fullName: String? = null
        var fullNameRank = Int.MIN_VALUE

        val recordsStart = table.offset + 6L
        val recordCountSafe = ((tableEnd - recordsStart) / 12L).toInt().coerceAtMost(count)
        if (recordCountSafe <= 0) return ParsedNames()

        val recordBuf = ByteArray(recordCountSafe * 12)
        raf.seek(recordsStart)
        raf.readFully(recordBuf)

        for (i in 0 until recordCountSafe) {
            val base = i * 12
            val platformId = readU16(recordBuf, base)
            val encodingId = readU16(recordBuf, base + 2)
            val languageId = readU16(recordBuf, base + 4)
            val nameId = readU16(recordBuf, base + 6)
            val strLen = readU16(recordBuf, base + 8)
            val strOff = readU16(recordBuf, base + 10)

            if (nameId != NAME_ID_FAMILY &&
                nameId != NAME_ID_SUBFAMILY &&
                nameId != NAME_ID_FULL &&
                nameId != NAME_ID_TYPOGRAPHIC_FAMILY &&
                nameId != NAME_ID_TYPOGRAPHIC_SUBFAMILY
            ) {
                continue
            }
            if (strLen <= 0 || strLen > MAX_NAME_STRING_BYTES) continue
            val absOff = storageStart + strOff.toLong()
            if (absOff + strLen.toLong() > tableEnd) continue

            val decoded = readAndDecodeNameString(raf, absOff, strLen, platformId, encodingId)
                ?.replace("\u0000", "")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: continue

            when (nameId) {
                NAME_ID_TYPOGRAPHIC_FAMILY, NAME_ID_FAMILY -> {
                    val isTypo = nameId == NAME_ID_TYPOGRAPHIC_FAMILY
                    val cRank = canonicalRank(platformId, languageId, isTypo)
                    if (cRank > canonicalFamilyRank) {
                        canonicalFamilyRank = cRank
                        canonicalFamily = decoded
                    }
                    val zRank = chineseRank(platformId, languageId, isTypo)
                    if (zRank > localizedFamilyRank) {
                        localizedFamilyRank = zRank
                        localizedFamily = decoded
                    }
                }

                NAME_ID_TYPOGRAPHIC_SUBFAMILY, NAME_ID_SUBFAMILY -> {
                    val isTypo = nameId == NAME_ID_TYPOGRAPHIC_SUBFAMILY
                    val sRank = canonicalRank(platformId, languageId, isTypo)
                    if (sRank > subfamilyRank) {
                        subfamilyRank = sRank
                        subfamily = decoded
                    }
                }

                NAME_ID_FULL -> {
                    val fRank = canonicalRank(platformId, languageId, isTypo = false)
                    if (fRank > fullNameRank) {
                        fullNameRank = fRank
                        fullName = decoded
                    }
                }
            }
        }

        return ParsedNames(
            canonicalFamily = canonicalFamily,
            localizedFamily = localizedFamily,
            subfamily = subfamily,
            fullName = fullName,
        )
    }

    private fun canonicalRank(platformId: Int, languageId: Int, isTypo: Boolean): Int {
        val base = when {
            platformId == PLATFORM_WINDOWS && languageId == LANG_EN_US -> 400
            platformId == PLATFORM_WINDOWS && (languageId and 0xFF) == 0x09 -> 350
            platformId == PLATFORM_UNICODE -> 300
            platformId == PLATFORM_WINDOWS -> 200
            platformId == PLATFORM_MACINTOSH && languageId == 0 -> 150
            platformId == PLATFORM_MACINTOSH -> 100
            else -> 0
        }
        return base + if (isTypo) 50 else 0
    }

    private fun chineseRank(platformId: Int, languageId: Int, isTypo: Boolean): Int {
        if (platformId != PLATFORM_WINDOWS) return Int.MIN_VALUE
        val base = when (languageId) {
            LANG_ZH_CN -> 400
            LANG_ZH_SG -> 350
            LANG_ZH_TW -> 250
            LANG_ZH_HK -> 200
            else -> return Int.MIN_VALUE
        }
        return base + if (isTypo) 50 else 0
    }

    private fun readAndDecodeNameString(
        raf: RandomAccessFile,
        offset: Long,
        length: Int,
        platformId: Int,
        encodingId: Int,
    ): String? {
        val bytes = ByteArray(length)
        raf.seek(offset)
        raf.readFully(bytes)
        return when (platformId) {
            PLATFORM_WINDOWS, PLATFORM_UNICODE -> String(bytes, StandardCharsets.UTF_16BE)
            PLATFORM_MACINTOSH -> {
                if (encodingId == 0) String(bytes, StandardCharsets.ISO_8859_1) else null
            }
            else -> null
        }
    }

    private fun parseOs2Table(raf: RandomAccessFile, table: TableRange): Pair<Int?, Boolean?> {
        if (table.length < 6L) return null to null
        raf.seek(table.offset + 4L)
        val rawWeight = raf.readUnsignedShort()
        val weight = when {
            rawWeight in 100..900 -> rawWeight
            rawWeight in 1..9 -> rawWeight * 100
            else -> null
        }
        val italic = if (table.length >= 64L) {
            raf.seek(table.offset + 62L)
            val fsSelection = raf.readUnsignedShort()
            (fsSelection and 0x0001) != 0 || (fsSelection and 0x0200) != 0
        } else {
            null
        }
        return weight to italic
    }

    private fun parseHeadStyle(raf: RandomAccessFile, table: TableRange): Pair<Boolean, Boolean> {
        if (table.length < 46L) return false to false
        raf.seek(table.offset + 44L)
        val macStyle = raf.readUnsignedShort()
        return ((macStyle and 0x0001) != 0) to ((macStyle and 0x0002) != 0)
    }

    private fun parseFvarWghtAxis(raf: RandomAccessFile, table: TableRange): Pair<Float, Float>? {
        if (table.length < 16L) return null
        raf.seek(table.offset)
        val major = raf.readUnsignedShort()
        if (major != 1) return null
        raf.readUnsignedShort() // minor
        val axesArrayOffset = raf.readUnsignedShort().toLong()
        raf.readUnsignedShort() // reserved
        val axisCount = raf.readUnsignedShort().coerceAtMost(MAX_FVAR_AXES)
        val axisSize = raf.readUnsignedShort()
        if (axisCount <= 0 || axisSize < 20) return null
        val axesStart = table.offset + axesArrayOffset
        val tableEnd = table.offset + table.length
        if (axesStart + axisCount.toLong() * axisSize.toLong() > tableEnd) return null

        val tagBuf = ByteArray(4)
        for (i in 0 until axisCount) {
            val pos = axesStart + i.toLong() * axisSize.toLong()
            raf.seek(pos)
            raf.readFully(tagBuf)
            val tag = String(tagBuf, StandardCharsets.US_ASCII)
            if (tag == "wght") {
                val minFixed = raf.readInt() / 65536f
                raf.readInt() // defaultValue
                val maxFixed = raf.readInt() / 65536f
                if (minFixed.isFinite() && maxFixed.isFinite() && maxFixed > minFixed) {
                    val safeMin = minFixed.coerceIn(1f, 1000f)
                    val safeMax = maxFixed.coerceIn(safeMin, 1000f)
                    if (safeMax > safeMin) {
                        return safeMin to safeMax
                    }
                }
            }
        }
        return null
    }

    private fun parseCmapCoverage(raf: RandomAccessFile, table: TableRange): Pair<Boolean, Boolean> {
        if (table.length < 4L) return false to false
        val tableEnd = table.offset + table.length
        raf.seek(table.offset)
        raf.readUnsignedShort() // version
        val numSubtables = raf.readUnsignedShort().coerceAtMost(MAX_CMAP_SUBTABLES)
        if (table.offset + 4L + numSubtables.toLong() * 8L > tableEnd) return false to false

        var bestFormat12Offset: Long? = null
        var bestFormat4Offset: Long? = null

        for (i in 0 until numSubtables) {
            val recPos = table.offset + 4L + i.toLong() * 8L
            raf.seek(recPos)
            val platformId = raf.readUnsignedShort()
            val encodingId = raf.readUnsignedShort()
            val subOffset = raf.readUnsignedInt()
            val absSubOffset = table.offset + subOffset
            if (absSubOffset + 4L > tableEnd) continue

            val isUnicodeFull = (platformId == PLATFORM_WINDOWS && encodingId == 10) ||
                (platformId == PLATFORM_UNICODE && encodingId == 4)
            val isUnicodeBmp = (platformId == PLATFORM_WINDOWS && encodingId == 1) ||
                (platformId == PLATFORM_UNICODE && (encodingId == 3 || encodingId == 0))
            if (!isUnicodeFull && !isUnicodeBmp) continue

            raf.seek(absSubOffset)
            val format = raf.readUnsignedShort()
            if (format == 12 && bestFormat12Offset == null) {
                bestFormat12Offset = absSubOffset
            } else if (format == 4 && bestFormat4Offset == null) {
                bestFormat4Offset = absSubOffset
            }
        }

        if (bestFormat12Offset != null) {
            return probeCmapFormat12(raf, bestFormat12Offset, tableEnd)
        }
        if (bestFormat4Offset != null) {
            return probeCmapFormat4(raf, bestFormat4Offset, tableEnd)
        }
        return false to false
    }

    private fun probeCmapFormat12(raf: RandomAccessFile, subOffset: Long, tableEnd: Long): Pair<Boolean, Boolean> {
        if (subOffset + 16L > tableEnd) return false to false
        raf.seek(subOffset + 12L)
        val numGroups = raf.readUnsignedInt()
        val groupsStart = subOffset + 16L
        val maxPossible = (tableEnd - groupsStart) / 12L
        val safeGroups = numGroups.coerceAtMost(maxPossible).toInt()
        if (safeGroups <= 0) return false to false

        fun hasCodepoint(cp: Int): Boolean {
            var lo = 0
            var hi = safeGroups - 1
            val target = cp.toLong() and 0xFFFFFFFFL
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                raf.seek(groupsStart + mid.toLong() * 12L)
                val startChar = raf.readUnsignedInt()
                val endChar = raf.readUnsignedInt()
                val startGlyph = raf.readUnsignedInt()
                when {
                    target < startChar -> hi = mid - 1
                    target > endChar -> lo = mid + 1
                    else -> return (startGlyph + (target - startChar)) != 0L
                }
            }
            return false
        }

        val latin = PROBE_LATIN.all { hasCodepoint(it) }
        val cjk = PROBE_CJK.all { hasCodepoint(it) }
        return latin to cjk
    }

    private fun probeCmapFormat4(raf: RandomAccessFile, subOffset: Long, tableEnd: Long): Pair<Boolean, Boolean> {
        if (subOffset + 14L > tableEnd) return false to false
        raf.seek(subOffset + 2L)
        val declaredLen = raf.readUnsignedShort()
        val subLen = declaredLen.toLong().coerceAtMost(tableEnd - subOffset).toInt()
        if (subLen < 16 || subLen > MAX_CMAP4_BYTES) return false to false

        val buf = ByteArray(subLen)
        raf.seek(subOffset)
        raf.readFully(buf)

        val segCountX2 = readU16(buf, 6)
        val segCount = segCountX2 / 2
        val endCodesOff = 14
        val startCodesOff = endCodesOff + segCountX2 + 2
        val idDeltaOff = startCodesOff + segCountX2
        val idRangeOffsetOff = idDeltaOff + segCountX2
        if (segCount <= 0 || idRangeOffsetOff + segCountX2 > subLen) return false to false

        fun hasCodepoint(cp: Int): Boolean {
            if (cp !in 0..0xFFFF) return false
            var lo = 0
            var hi = segCount - 1
            var foundIdx = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val endCode = readU16(buf, endCodesOff + mid * 2)
                if (endCode >= cp) {
                    foundIdx = mid
                    hi = mid - 1
                } else {
                    lo = mid + 1
                }
            }
            if (foundIdx < 0) return false
            val startCode = readU16(buf, startCodesOff + foundIdx * 2)
            if (cp < startCode) return false
            val idDelta = readS16(buf, idDeltaOff + foundIdx * 2)
            val rangeOffPos = idRangeOffsetOff + foundIdx * 2
            val rangeOff = readU16(buf, rangeOffPos)
            val glyphId = if (rangeOff == 0) {
                (cp + idDelta) and 0xFFFF
            } else {
                val glyphPos = rangeOffPos + rangeOff + (cp - startCode) * 2
                if (glyphPos + 2 > subLen) return false
                val raw = readU16(buf, glyphPos)
                if (raw == 0) 0 else (raw + idDelta) and 0xFFFF
            }
            return glyphId != 0
        }

        val latin = PROBE_LATIN.all { hasCodepoint(it) }
        val cjk = PROBE_CJK.all { hasCodepoint(it) }
        return latin to cjk
    }

    private fun inferWeightFromSubfamily(subfamily: String): Int? {
        val lower = subfamily.lowercase(Locale.ROOT)
        return when {
            lower.contains("thin") || lower.contains("hairline") -> 100
            lower.contains("extralight") || lower.contains("ultralight") -> 200
            lower.contains("light") -> 300
            lower.contains("medium") -> 500
            lower.contains("semibold") || lower.contains("demibold") -> 600
            lower.contains("extrabold") || lower.contains("ultrabold") -> 800
            lower.contains("black") || lower.contains("heavy") -> 900
            lower.contains("bold") -> 700
            lower.contains("regular") || lower.contains("normal") || lower.contains("book") -> 400
            else -> null
        }
    }

    private fun RandomAccessFile.readUnsignedInt(): Long = readInt().toLong() and 0xFFFFFFFFL

    private fun readU16(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun readS16(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() shl 8) or (buf[offset + 1].toInt() and 0xFF)
}
