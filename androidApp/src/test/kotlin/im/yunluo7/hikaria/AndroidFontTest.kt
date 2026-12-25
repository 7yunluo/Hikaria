// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppFontCatalogPolicy
import im.yunluo7.hikaria.data.AppFontFaceSpec
import im.yunluo7.hikaria.data.AppFontSelection
import im.yunluo7.hikaria.data.AppFontSource
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.FontContainerFormat
import im.yunluo7.hikaria.data.FontInspectionResult
import im.yunluo7.hikaria.data.GenericFontOption
import im.yunluo7.hikaria.data.ImportedFontEntry
import im.yunluo7.hikaria.data.InspectedFontFace
import im.yunluo7.hikaria.data.SfntFontInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import kotlin.io.path.createTempDirectory

class AndroidFontTest {

    @Test
    fun sfntInspectorParsesVariableCjkTrueTypeFont() {
        val tempDir = createTempDirectory("sfnt_ttf_test").toFile()
        try {
            val fontFile = File(tempDir, "TestSansVF.ttf")
            fontFile.writeBytes(
                buildSyntheticSfnt(
                    sfntVersion = 0x00010000,
                    enFamily = "Test Sans",
                    zhCnFamily = "测试黑体",
                    subfamily = "Medium Italic",
                    os2Weight = 500,
                    os2Italic = true,
                    cmapCodepoints = listOf('A'.code, 'a'.code, 0x4E2D, 0x7684),
                    wghtRange = 100f to 900f,
                ),
            )

            val result = SfntFontInspector.inspectFile(fontFile)
            assertTrue("Expected Valid inspection result, got $result", result is FontInspectionResult.Valid)
            val valid = result as FontInspectionResult.Valid
            assertEquals(FontContainerFormat.TTF, valid.format)
            assertEquals(1, valid.faces.size)

            val face = valid.faces.first()
            assertEquals(0, face.ttcIndex)
            assertEquals("Test Sans", face.canonicalFamilyName)
            assertEquals("测试黑体", face.localizedFamilyName)
            assertEquals("测试黑体", face.displayFamilyName)
            assertEquals(500, face.weight)
            assertTrue(face.isItalic)
            assertTrue(face.supportsLatin)
            assertTrue(face.supportsCjk)
            assertFalse(face.isColorFont)
            assertTrue(face.hasWghtAxis)
            assertEquals(100f, face.minWght, 0.01f)
            assertEquals(900f, face.maxWght, 0.01f)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun sfntInspectorParsesTtcCollectionAndPrefersSimplifiedChineseFamily() {
        val tempDir = createTempDirectory("sfnt_ttc_test").toFile()
        try {
            val faceJp = buildSyntheticSfnt(
                sfntVersion = 0x4F54544F, // OTTO
                enFamily = "Demo CJK JP",
                zhCnFamily = null,
                subfamily = "Regular",
                os2Weight = 400,
                os2Italic = false,
                cmapCodepoints = listOf('A'.code, 'a'.code, 0x4E2D, 0x7684),
            )
            val faceScRegular = buildSyntheticSfnt(
                sfntVersion = 0x4F54544F,
                enFamily = "Demo CJK SC",
                zhCnFamily = "示例黑体 简体",
                subfamily = "Regular",
                os2Weight = 400,
                os2Italic = false,
                cmapCodepoints = listOf('A'.code, 'a'.code, 0x4E2D, 0x7684),
            )
            val faceScBold = buildSyntheticSfnt(
                sfntVersion = 0x4F54544F,
                enFamily = "Demo CJK SC",
                zhCnFamily = "示例黑体 简体",
                subfamily = "Bold",
                os2Weight = 700,
                os2Italic = false,
                cmapCodepoints = listOf('A'.code, 'a'.code, 0x4E2D, 0x7684),
            )

            val ttcFile = File(tempDir, "DemoCJK.ttc")
            ttcFile.writeBytes(buildSyntheticTtc(listOf(faceJp, faceScRegular, faceScBold)))

            val allResult = SfntFontInspector.inspectFile(ttcFile) as FontInspectionResult.Valid
            assertEquals(FontContainerFormat.TTC, allResult.format)
            assertEquals(3, allResult.faces.size)
            assertEquals("Demo CJK JP", allResult.faces[0].canonicalFamilyName)
            assertEquals("Demo CJK SC", allResult.faces[1].canonicalFamilyName)
            assertEquals(700, allResult.faces[2].weight)

            val singleResult = SfntFontInspector.inspectFile(ttcFile, onlyTtcIndex = 1) as FontInspectionResult.Valid
            assertEquals(1, singleResult.faces.size)
            assertEquals("示例黑体 简体", singleResult.faces.first().displayFamilyName)

            val selected = AppFontCatalogPolicy.selectPrimaryImportGroup(ttcFile.absolutePath, allResult.faces)
            assertNotNull(selected)
            val (rep, specs) = selected!!
            assertEquals("Demo CJK SC", rep.canonicalFamilyName)
            assertEquals(400, rep.weight)
            assertEquals(2, specs.size)
            assertEquals(listOf(400, 700), specs.map { it.weight }.sorted())
            assertEquals(listOf(1, 2), specs.map { it.ttcIndex }.sorted())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun sfntInspectorHandlesFormat12CmapAndRejectsNonTextOrUnsupportedFormats() {
        val tempDir = createTempDirectory("sfnt_edge_test").toFile()
        try {
            val latinOnlyOtf = File(tempDir, "LatinOnly.otf")
            latinOnlyOtf.writeBytes(
                buildSyntheticSfnt(
                    sfntVersion = 0x4F54544F,
                    enFamily = "Latin Display",
                    zhCnFamily = null,
                    subfamily = "Regular",
                    os2Weight = 400,
                    os2Italic = false,
                    cmapCodepoints = listOf('A'.code, 'a'.code),
                    useFormat12Cmap = true,
                ),
            )
            val latinRes = SfntFontInspector.inspectFile(latinOnlyOtf) as FontInspectionResult.Valid
            assertEquals(FontContainerFormat.OTF, latinRes.format)
            assertTrue(latinRes.faces.first().supportsLatin)
            assertFalse(latinRes.faces.first().supportsCjk)

            val emojiFont = File(tempDir, "ColorEmoji.ttf")
            emojiFont.writeBytes(
                buildSyntheticSfnt(
                    sfntVersion = 0x00010000,
                    enFamily = "Color Emoji",
                    zhCnFamily = null,
                    subfamily = "Regular",
                    os2Weight = 400,
                    os2Italic = false,
                    cmapCodepoints = listOf('A'.code, 'a'.code),
                    extraTableTags = listOf("COLR"),
                ),
            )
            val emojiRes = SfntFontInspector.inspectFile(emojiFont) as FontInspectionResult.Valid
            assertTrue(emojiRes.faces.first().isColorFont)
            assertFalse(AppFontCatalogPolicy.isSelectableSystemFont(emojiRes.faces.first()))

            val woff2 = File(tempDir, "web.woff2").apply { writeBytes(byteArrayOf(0x77, 0x4F, 0x46, 0x32, 0, 0, 0, 0, 0, 0, 0, 0)) }
            assertEquals(FontInspectionResult.UnsupportedWebFont, SfntFontInspector.inspectFile(woff2))

            val zip = File(tempDir, "fonts.zip").apply { writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0, 0, 0, 0, 0, 0, 0)) }
            assertEquals(FontInspectionResult.ArchiveFile, SfntFontInspector.inspectFile(zip))

            val garbage = File(tempDir, "broken.ttf").apply { writeText("not a font file at all") }
            assertTrue(SfntFontInspector.inspectFile(garbage) is FontInspectionResult.Invalid)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun appFontSelectionAndImportedEntryJsonRoundTripAndCatalogGrouping() {
        val systemSelection = AppFontSelection(
            source = AppFontSource.SYSTEM_FONT,
            value = "MiSans",
            displayName = "小米兰亭",
            faces = listOf(
                AppFontFaceSpec(
                    filePath = "/system/fonts/MiSansVF.ttf",
                    ttcIndex = 0,
                    weight = 400,
                    isItalic = false,
                    hasWghtAxis = true,
                    minWght = 100f,
                    maxWght = 900f,
                ),
            ),
        )
        val decodedSystem = AppFontSelection.decode(systemSelection.toJson().toString())
        assertEquals(systemSelection, decodedSystem)
        assertFalse(decodedSystem.isSystemDefault)
        assertEquals("小米兰亭", decodedSystem.effectiveDisplayName)

        val genericSelection = AppFontSelection.generic(GenericFontOption.SERIF)
        assertEquals(genericSelection, AppFontSelection.decode(genericSelection.toJson().toString()))
        assertEquals(AppFontSelection.DEFAULT, AppFontSelection.decode(""))
        assertEquals(AppFontSelection.DEFAULT, AppFontSelection.decode("{invalid json"))

        val imported = ImportedFontEntry(
            id = "abcd1234ef567890",
            displayName = "霞鹜文楷",
            canonicalName = "LXGW WenKai",
            fileName = "font_abcd1234ef567890.ttf",
            originalFileName = "LXGWWenKai-Regular.ttf",
            fileSizeBytes = 12_345_678L,
            sha256 = "abcd1234ef567890",
            importedAtMs = 1_700_000_000_000L,
            supportsCjk = true,
            supportsLatin = true,
            isVariable = false,
            faces = listOf(AppFontFaceSpec(filePath = "/data/files/custom_fonts/font_abcd1234ef567890.ttf")),
        )
        assertEquals(imported, ImportedFontEntry.fromJson(imported.toJson()))
        assertTrue(imported.matchesQuery("文楷"))
        assertTrue(imported.matchesQuery("lxgw"))
        assertTrue(imported.matchesQuery("regular.ttf"))
        assertFalse(imported.matchesQuery("roboto"))

        val grouped = AppFontCatalogPolicy.groupDeviceFonts(
            listOf(
                "/system/fonts/Roboto-Regular.ttf" to InspectedFontFace(
                    ttcIndex = 0,
                    canonicalFamilyName = "Roboto",
                    localizedFamilyName = null,
                    subfamilyName = "Regular",
                    fullName = "Roboto Regular",
                    weight = 400,
                    isItalic = false,
                    supportsCjk = false,
                    supportsLatin = true,
                    isColorFont = false,
                    hasWghtAxis = false,
                    minWght = 400f,
                    maxWght = 400f,
                ),
                "/system/fonts/Roboto-Bold.ttf" to InspectedFontFace(
                    ttcIndex = 0,
                    canonicalFamilyName = "Roboto",
                    localizedFamilyName = null,
                    subfamilyName = "Bold",
                    fullName = "Roboto Bold",
                    weight = 700,
                    isItalic = false,
                    supportsCjk = false,
                    supportsLatin = true,
                    isColorFont = false,
                    hasWghtAxis = false,
                    minWght = 700f,
                    maxWght = 700f,
                ),
                "/system/fonts/MiSansVF.ttf" to InspectedFontFace(
                    ttcIndex = 0,
                    canonicalFamilyName = "MiSans",
                    localizedFamilyName = "小米兰亭",
                    subfamilyName = "Regular",
                    fullName = "MiSans",
                    weight = 400,
                    isItalic = false,
                    supportsCjk = true,
                    supportsLatin = true,
                    isColorFont = false,
                    hasWghtAxis = true,
                    minWght = 150f,
                    maxWght = 700f,
                ),
                "/system/fonts/AndroidClock.ttf" to InspectedFontFace(
                    ttcIndex = 0,
                    canonicalFamilyName = "AndroidClock",
                    localizedFamilyName = null,
                    subfamilyName = "Regular",
                    fullName = "AndroidClock",
                    weight = 400,
                    isItalic = false,
                    supportsCjk = false,
                    supportsLatin = true,
                    isColorFont = false,
                    hasWghtAxis = false,
                    minWght = 400f,
                    maxWght = 400f,
                ),
                "/system/fonts/NotoSansBengali.ttf" to InspectedFontFace(
                    ttcIndex = 0,
                    canonicalFamilyName = "Noto Sans Bengali",
                    localizedFamilyName = null,
                    subfamilyName = "Regular",
                    fullName = "Noto Sans Bengali",
                    weight = 400,
                    isItalic = false,
                    supportsCjk = false,
                    supportsLatin = false,
                    isColorFont = false,
                    hasWghtAxis = false,
                    minWght = 400f,
                    maxWght = 400f,
                ),
            ),
        )
        assertEquals(2, grouped.size)
        // CJK family sorted ahead of Latin-only family
        assertEquals("MiSans", grouped[0].canonicalName)
        assertEquals("小米兰亭", grouped[0].displayName)
        assertTrue(grouped[0].isVariable)
        assertEquals("Roboto", grouped[1].canonicalName)
        assertEquals(2, grouped[1].faces.size)
    }

    @Test
    fun appStoreUpdatesAndResetsAppFontSelection() {
        val store = AppStore()
        assertEquals(AppFontSelection.DEFAULT, store.prefsState.appFont)
        assertTrue(store.prefsState.appFont.isSystemDefault)

        val serif = AppFontSelection.generic(GenericFontOption.SERIF)
        store.setAppFont(serif)
        assertEquals(serif, store.prefsState.appFont)

        val importedSel = AppFontSelection(
            source = AppFontSource.IMPORTED_FILE,
            value = "abc123",
            displayName = "自定义字体",
            faces = listOf(AppFontFaceSpec("/tmp/font_abc123.ttf")),
        )
        store.setAppFont(importedSel)
        assertEquals(importedSel, store.prefsState.appFont)

        store.setAppFont(AppFontSelection.DEFAULT)
        assertTrue(store.prefsState.appFont.isSystemDefault)
    }

    // ---- Synthetic binary SFNT/TTC builders for deterministic JVM unit tests ----

    private fun buildSyntheticSfnt(
        sfntVersion: Int,
        enFamily: String,
        zhCnFamily: String?,
        subfamily: String,
        os2Weight: Int,
        os2Italic: Boolean,
        cmapCodepoints: List<Int>,
        wghtRange: Pair<Float, Float>? = null,
        useFormat12Cmap: Boolean = false,
        extraTableTags: List<String> = emptyList(),
    ): ByteArray {
        val tables = LinkedHashMap<String, ByteArray>()
        tables["head"] = ByteArray(54)
        tables["maxp"] = ByteArray(6)
        tables["name"] = buildNameTable(enFamily, zhCnFamily, subfamily)
        tables["OS/2"] = buildOs2Table(os2Weight, os2Italic)
        tables["cmap"] = if (useFormat12Cmap) {
            buildCmapFormat12Table(cmapCodepoints)
        } else {
            buildCmapFormat4Table(cmapCodepoints)
        }
        if (wghtRange != null) {
            tables["fvar"] = buildFvarTable(wghtRange.first, wghtRange.second)
        }
        for (tag in extraTableTags) {
            tables[tag] = ByteArray(8)
        }
        return assembleSfnt(sfntVersion, tables, baseOffset = 0)
    }

    private fun buildSyntheticTtc(facesBytes: List<ByteArray>): ByteArray {
        // Re-pack each single SFNT with relocated absolute table offsets inside the TTC
        val headerSize = 12 + facesBytes.size * 4
        val out = ByteArrayOutputStream()
        val dos = DataOutputStream(out)
        dos.writeInt(0x74746366) // "ttcf"
        dos.writeShort(1)
        dos.writeShort(0)
        dos.writeInt(facesBytes.size)

        var cursor = headerSize
        val faceOffsets = IntArray(facesBytes.size)
        for (i in facesBytes.indices) {
            faceOffsets[i] = cursor
            cursor += facesBytes[i].size
        }
        faceOffsets.forEach { dos.writeInt(it) }

        for (i in facesBytes.indices) {
            val relocated = relocateSfntOffsets(facesBytes[i], faceOffsets[i])
            dos.write(relocated)
        }
        dos.flush()
        return out.toByteArray()
    }

    private fun relocateSfntOffsets(sfnt: ByteArray, delta: Int): ByteArray {
        val copy = sfnt.copyOf()
        val numTables = ((copy[4].toInt() and 0xFF) shl 8) or (copy[5].toInt() and 0xFF)
        for (i in 0 until numTables) {
            val offPos = 12 + i * 16 + 8
            val oldOff = ((copy[offPos].toInt() and 0xFF) shl 24) or
                ((copy[offPos + 1].toInt() and 0xFF) shl 16) or
                ((copy[offPos + 2].toInt() and 0xFF) shl 8) or
                (copy[offPos + 3].toInt() and 0xFF)
            val newOff = oldOff + delta
            copy[offPos] = (newOff ushr 24).toByte()
            copy[offPos + 1] = (newOff ushr 16).toByte()
            copy[offPos + 2] = (newOff ushr 8).toByte()
            copy[offPos + 3] = newOff.toByte()
        }
        return copy
    }

    private fun assembleSfnt(sfntVersion: Int, tables: Map<String, ByteArray>, baseOffset: Int): ByteArray {
        val sorted = tables.entries.sortedBy { it.key }
        val numTables = sorted.size
        val dirSize = 12 + numTables * 16
        val out = ByteArrayOutputStream()
        val dos = DataOutputStream(out)
        dos.writeInt(sfntVersion)
        dos.writeShort(numTables)
        dos.writeShort(0)
        dos.writeShort(0)
        dos.writeShort(0)

        var dataOffset = baseOffset + dirSize
        for ((tag, bytes) in sorted) {
            val tagBytes = tag.padEnd(4, ' ').toByteArray(StandardCharsets.US_ASCII)
            dos.write(tagBytes, 0, 4)
            dos.writeInt(0) // checksum
            dos.writeInt(dataOffset)
            dos.writeInt(bytes.size)
            dataOffset += (bytes.size + 3) and -4
        }
        for ((_, bytes) in sorted) {
            dos.write(bytes)
            val pad = ((bytes.size + 3) and -4) - bytes.size
            repeat(pad) { dos.writeByte(0) }
        }
        dos.flush()
        return out.toByteArray()
    }

    private fun buildNameTable(enFamily: String, zhCnFamily: String?, subfamily: String): ByteArray {
        data class Record(val platform: Int, val encoding: Int, val lang: Int, val nameId: Int, val bytes: ByteArray)
        val records = mutableListOf<Record>()
        records += Record(3, 1, 0x0409, 1, enFamily.toByteArray(StandardCharsets.UTF_16BE))
        records += Record(3, 1, 0x0409, 16, enFamily.toByteArray(StandardCharsets.UTF_16BE))
        records += Record(3, 1, 0x0409, 2, subfamily.toByteArray(StandardCharsets.UTF_16BE))
        if (zhCnFamily != null) {
            records += Record(3, 1, 0x0804, 16, zhCnFamily.toByteArray(StandardCharsets.UTF_16BE))
        }
        val stringOffset = 6 + records.size * 12
        val out = ByteArrayOutputStream()
        val dos = DataOutputStream(out)
        dos.writeShort(0)
        dos.writeShort(records.size)
        dos.writeShort(stringOffset)
        var strPos = 0
        for (r in records) {
            dos.writeShort(r.platform)
            dos.writeShort(r.encoding)
            dos.writeShort(r.lang)
            dos.writeShort(r.nameId)
            dos.writeShort(r.bytes.size)
            dos.writeShort(strPos)
            strPos += r.bytes.size
        }
        for (r in records) {
            dos.write(r.bytes)
        }
        dos.flush()
        return out.toByteArray()
    }

    private fun buildOs2Table(weight: Int, italic: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        val dos = DataOutputStream(out)
        dos.writeShort(4) // version
        dos.writeShort(0) // xAvgCharWidth
        dos.writeShort(weight)
        repeat(56) { dos.writeByte(0) }
        dos.writeShort(if (italic) 0x0001 else 0x0040) // fsSelection at offset 62
        dos.flush()
        return out.toByteArray()
    }

    private fun buildFvarTable(minWght: Float, maxWght: Float): ByteArray {
        val out = ByteArrayOutputStream()
        val dos = DataOutputStream(out)
        dos.writeShort(1) // major
        dos.writeShort(0) // minor
        dos.writeShort(16) // axesArrayOffset
        dos.writeShort(2) // reserved
        dos.writeShort(1) // axisCount
        dos.writeShort(20) // axisSize
        dos.writeShort(0) // instanceCount
        dos.writeShort(0) // instanceSize
        dos.write("wght".toByteArray(StandardCharsets.US_ASCII))
        dos.writeInt((minWght * 65536f).toInt())
        dos.writeInt((400f * 65536f).toInt())
        dos.writeInt((maxWght * 65536f).toInt())
        dos.writeShort(0) // flags
        dos.writeShort(256) // axisNameID
        dos.flush()
        return out.toByteArray()
    }

    private fun buildCmapFormat4Table(codepoints: List<Int>): ByteArray {
        val sorted = codepoints.distinct().sorted()
        val segCount = sorted.size + 1 // + sentinel 0xFFFF
        val subOut = ByteArrayOutputStream()
        val subDos = DataOutputStream(subOut)
        val subLen = 14 + segCount * 8 + 2
        subDos.writeShort(4) // format
        subDos.writeShort(subLen)
        subDos.writeShort(0) // language
        subDos.writeShort(segCount * 2) // segCountX2
        subDos.writeShort(0)
        subDos.writeShort(0)
        subDos.writeShort(0)
        // endCode[]
        sorted.forEach { subDos.writeShort(it) }
        subDos.writeShort(0xFFFF)
        subDos.writeShort(0) // reservedPad
        // startCode[]
        sorted.forEach { subDos.writeShort(it) }
        subDos.writeShort(0xFFFF)
        // idDelta[] -> map each codepoint to glyphId = (index + 1)
        sorted.forEachIndexed { idx, cp -> subDos.writeShort(((idx + 1) - cp) and 0xFFFF) }
        subDos.writeShort(1)
        // idRangeOffset[] -> 0
        repeat(segCount) { subDos.writeShort(0) }
        subDos.flush()
        val subBytes = subOut.toByteArray()

        val out = ByteArrayOutputStream()
        val dos = DataOutputStream(out)
        dos.writeShort(0) // version
        dos.writeShort(1) // numSubtables
        dos.writeShort(3) // Windows
        dos.writeShort(1) // Unicode BMP
        dos.writeInt(12) // subtable offset
        dos.write(subBytes)
        dos.flush()
        return out.toByteArray()
    }

    private fun buildCmapFormat12Table(codepoints: List<Int>): ByteArray {
        val sorted = codepoints.distinct().sorted()
        val subOut = ByteArrayOutputStream()
        val subDos = DataOutputStream(subOut)
        val subLen = 16 + sorted.size * 12
        subDos.writeShort(12)
        subDos.writeShort(0)
        subDos.writeInt(subLen)
        subDos.writeInt(0)
        subDos.writeInt(sorted.size)
        sorted.forEachIndexed { idx, cp ->
            subDos.writeInt(cp)
            subDos.writeInt(cp)
            subDos.writeInt(idx + 1)
        }
        subDos.flush()
        val subBytes = subOut.toByteArray()

        val out = ByteArrayOutputStream()
        val dos = DataOutputStream(out)
        dos.writeShort(0)
        dos.writeShort(1)
        dos.writeShort(3) // Windows
        dos.writeShort(10) // Unicode Full
        dos.writeInt(12)
        dos.write(subBytes)
        dos.flush()
        return out.toByteArray()
    }
}
