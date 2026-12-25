// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class AppFontSource(val id: String) {
    SYSTEM_DEFAULT("system_default"),
    GENERIC("generic"),
    SYSTEM_FONT("system_font"),
    IMPORTED_FILE("imported_file"),
    ;

    companion object {
        fun fromId(id: String?): AppFontSource =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SYSTEM_DEFAULT
    }
}

enum class GenericFontOption(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    SANS_SERIF("SansSerif", "系统无衬线体", "Sans-serif · 现代清晰"),
    SERIF("Serif", "系统衬线体", "Serif · 典雅阅读感"),
    MONOSPACE("Monospace", "系统等宽字体", "Monospace · 字符等宽对齐"),
    CURSIVE("Cursive", "系统手写体", "Cursive · 轻盈装饰风格"),
    ;

    companion object {
        fun fromId(id: String?): GenericFontOption? =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
    }
}

@Immutable
data class AppFontFaceSpec(
    val filePath: String,
    val ttcIndex: Int = 0,
    val weight: Int = 400,
    val isItalic: Boolean = false,
    val hasWghtAxis: Boolean = false,
    val minWght: Float = 400f,
    val maxWght: Float = 400f,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("filePath", filePath)
        put("ttcIndex", ttcIndex)
        put("weight", weight)
        put("isItalic", isItalic)
        put("hasWghtAxis", hasWghtAxis)
        put("minWght", minWght.toDouble())
        put("maxWght", maxWght.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject?): AppFontFaceSpec? {
            if (obj == null) return null
            val path = obj.optString("filePath", "").trim()
            if (path.isEmpty()) return null
            val weight = obj.optInt("weight", 400).coerceIn(100, 900)
            val minW = obj.optDouble("minWght", weight.toDouble()).toFloat()
                .takeIf { it.isFinite() }?.coerceIn(1f, 1000f) ?: weight.toFloat()
            val maxW = obj.optDouble("maxWght", weight.toDouble()).toFloat()
                .takeIf { it.isFinite() }?.coerceIn(minW, 1000f) ?: minW
            return AppFontFaceSpec(
                filePath = path,
                ttcIndex = obj.optInt("ttcIndex", 0).coerceAtLeast(0),
                weight = weight,
                isItalic = obj.optBoolean("isItalic", false),
                hasWghtAxis = obj.optBoolean("hasWghtAxis", false) && maxW > minW,
                minWght = minW,
                maxWght = maxW,
            )
        }
    }
}

@Immutable
data class AppFontSelection(
    val source: AppFontSource = AppFontSource.SYSTEM_DEFAULT,
    val value: String = "",
    val displayName: String = "",
    val faces: List<AppFontFaceSpec> = emptyList(),
) {
    val isSystemDefault: Boolean
        get() = source == AppFontSource.SYSTEM_DEFAULT || value.isBlank()

    val effectiveDisplayName: String
        get() = when (source) {
            AppFontSource.SYSTEM_DEFAULT -> "系统默认"
            AppFontSource.GENERIC -> {
                GenericFontOption.fromId(value)?.label ?: displayName.ifBlank { value.ifBlank { "系统默认" } }
            }
            AppFontSource.SYSTEM_FONT, AppFontSource.IMPORTED_FILE -> {
                displayName.ifBlank { value.ifBlank { "系统默认" } }
            }
        }

    val cacheKey: String
        get() = when (source) {
            AppFontSource.SYSTEM_DEFAULT -> "default"
            AppFontSource.GENERIC -> "generic:${value.lowercase(Locale.ROOT)}"
            AppFontSource.SYSTEM_FONT -> "system:$value:${faces.joinToString("|") { "${it.filePath}#${it.ttcIndex}" }}"
            AppFontSource.IMPORTED_FILE -> "imported:$value:${faces.firstOrNull()?.filePath.orEmpty()}"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("source", source.id)
        put("value", value)
        put("displayName", displayName)
        if (faces.isNotEmpty()) {
            put("faces", JSONArray().apply { faces.forEach { put(it.toJson()) } })
        }
    }

    companion object {
        val DEFAULT = AppFontSelection()

        fun generic(option: GenericFontOption): AppFontSelection = AppFontSelection(
            source = AppFontSource.GENERIC,
            value = option.id,
            displayName = option.label,
        )

        fun fromJson(obj: JSONObject?): AppFontSelection {
            if (obj == null) return DEFAULT
            val source = AppFontSource.fromId(obj.optString("source", AppFontSource.SYSTEM_DEFAULT.id))
            val value = obj.optString("value", "").trim()
            if (source == AppFontSource.SYSTEM_DEFAULT || value.isEmpty()) return DEFAULT
            if (source == AppFontSource.GENERIC) {
                val opt = GenericFontOption.fromId(value) ?: return DEFAULT
                return generic(opt)
            }
            val displayName = obj.optString("displayName", "").trim()
            val facesArray = obj.optJSONArray("faces")
            val faces = buildList {
                if (facesArray != null) {
                    for (i in 0 until facesArray.length().coerceAtMost(16)) {
                        AppFontFaceSpec.fromJson(facesArray.optJSONObject(i))?.let { add(it) }
                    }
                }
            }
            return AppFontSelection(
                source = source,
                value = value,
                displayName = displayName.ifBlank { value },
                faces = faces,
            )
        }

        fun decode(raw: String?): AppFontSelection {
            if (raw.isNullOrBlank()) return DEFAULT
            return runCatching { fromJson(JSONObject(raw)) }.getOrDefault(DEFAULT)
        }
    }
}

@Immutable
data class DeviceFontFamily(
    val canonicalName: String,
    val displayName: String,
    val supportsCjk: Boolean,
    val supportsLatin: Boolean,
    val isVariable: Boolean,
    val faces: List<AppFontFaceSpec>,
) {
    fun toSelection(): AppFontSelection = AppFontSelection(
        source = AppFontSource.SYSTEM_FONT,
        value = canonicalName,
        displayName = displayName,
        faces = faces,
    )

    fun matchesQuery(queryLower: String): Boolean {
        if (queryLower.isEmpty()) return true
        return displayName.lowercase(Locale.ROOT).contains(queryLower) ||
            canonicalName.lowercase(Locale.ROOT).contains(queryLower)
    }
}

@Immutable
data class ImportedFontEntry(
    val id: String,
    val displayName: String,
    val canonicalName: String,
    val fileName: String,
    val originalFileName: String,
    val fileSizeBytes: Long,
    val sha256: String,
    val importedAtMs: Long,
    val supportsCjk: Boolean,
    val supportsLatin: Boolean,
    val isVariable: Boolean,
    val faces: List<AppFontFaceSpec>,
) {
    fun toSelection(resolvedFilePath: String): AppFontSelection = AppFontSelection(
        source = AppFontSource.IMPORTED_FILE,
        value = id,
        displayName = displayName,
        faces = faces.map { it.copy(filePath = resolvedFilePath) },
    )

    fun matchesQuery(queryLower: String): Boolean {
        if (queryLower.isEmpty()) return true
        return displayName.lowercase(Locale.ROOT).contains(queryLower) ||
            canonicalName.lowercase(Locale.ROOT).contains(queryLower) ||
            originalFileName.lowercase(Locale.ROOT).contains(queryLower)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("displayName", displayName)
        put("canonicalName", canonicalName)
        put("fileName", fileName)
        put("originalFileName", originalFileName)
        put("fileSizeBytes", fileSizeBytes)
        put("sha256", sha256)
        put("importedAtMs", importedAtMs)
        put("supportsCjk", supportsCjk)
        put("supportsLatin", supportsLatin)
        put("isVariable", isVariable)
        put("faces", JSONArray().apply { faces.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject?): ImportedFontEntry? {
            if (obj == null) return null
            val id = obj.optString("id", "").trim()
            val fileName = obj.optString("fileName", "").trim()
            if (id.isEmpty() || fileName.isEmpty()) return null
            val displayName = obj.optString("displayName", "").trim().ifBlank { fileName }
            val canonicalName = obj.optString("canonicalName", "").trim().ifBlank { displayName }
            val facesArr = obj.optJSONArray("faces")
            val faces = buildList {
                if (facesArr != null) {
                    for (i in 0 until facesArr.length().coerceAtMost(16)) {
                        AppFontFaceSpec.fromJson(facesArr.optJSONObject(i))?.let { add(it) }
                    }
                }
            }
            return ImportedFontEntry(
                id = id,
                displayName = displayName,
                canonicalName = canonicalName,
                fileName = fileName,
                originalFileName = obj.optString("originalFileName", fileName).trim().ifBlank { fileName },
                fileSizeBytes = obj.optLong("fileSizeBytes", 0L).coerceAtLeast(0L),
                sha256 = obj.optString("sha256", "").trim(),
                importedAtMs = obj.optLong("importedAtMs", 0L).coerceAtLeast(0L),
                supportsCjk = obj.optBoolean("supportsCjk", false),
                supportsLatin = obj.optBoolean("supportsLatin", true),
                isVariable = obj.optBoolean("isVariable", false),
                faces = faces,
            )
        }
    }
}

/**
 * Pure helper utilities for filtering, grouping, and selecting font faces (unit-testable on JVM).
 */
object AppFontCatalogPolicy {

    private val NON_TEXT_NAME_KEYWORDS = listOf(
        "emoji",
        "symbol",
        "androidclock",
        "clock",
        "lastresort",
        "barcode",
        "braille",
        "music",
        "signwriting",
        "math",
        "notodef",
    )

    fun isSelectableSystemFont(face: InspectedFontFace): Boolean {
        if (face.isColorFont) return false
        if (!face.supportsLatin && !face.supportsCjk) return false
        val lowerCanonical = face.canonicalFamilyName.lowercase(Locale.ROOT)
        if (NON_TEXT_NAME_KEYWORDS.any { lowerCanonical.contains(it) }) return false
        return true
    }

    /**
     * Groups raw inspected system font faces into logical families with deduplicated weights.
     */
    fun groupDeviceFonts(
        items: List<Pair<String, InspectedFontFace>>,
    ): List<DeviceFontFamily> {
        data class MutableGroup(
            var canonicalName: String,
            var localizedName: String?,
            var supportsCjk: Boolean,
            var supportsLatin: Boolean,
            val faces: MutableList<AppFontFaceSpec>,
        )

        val groups = LinkedHashMap<String, MutableGroup>()
        for ((filePath, face) in items) {
            if (!isSelectableSystemFont(face)) continue
            val key = face.canonicalFamilyName.trim().lowercase(Locale.ROOT)
            if (key.isEmpty()) continue
            val spec = AppFontFaceSpec(
                filePath = filePath,
                ttcIndex = face.ttcIndex,
                weight = face.weight,
                isItalic = face.isItalic,
                hasWghtAxis = face.hasWghtAxis,
                minWght = face.minWght,
                maxWght = face.maxWght,
            )
            val group = groups.getOrPut(key) {
                MutableGroup(
                    canonicalName = face.canonicalFamilyName.trim(),
                    localizedName = face.localizedFamilyName?.trim(),
                    supportsCjk = face.supportsCjk,
                    supportsLatin = face.supportsLatin,
                    faces = mutableListOf(),
                )
            }
            if (group.localizedName.isNullOrBlank() && !face.localizedFamilyName.isNullOrBlank()) {
                group.localizedName = face.localizedFamilyName.trim()
            }
            group.supportsCjk = group.supportsCjk || face.supportsCjk
            group.supportsLatin = group.supportsLatin || face.supportsLatin
            group.faces.add(spec)
        }

        return groups.values.mapNotNull { group ->
            val dedupedFaces = deduplicateFamilyFaces(group.faces)
            if (dedupedFaces.isEmpty()) return@mapNotNull null
            DeviceFontFamily(
                canonicalName = group.canonicalName,
                displayName = group.localizedName?.takeIf { it.isNotBlank() } ?: group.canonicalName,
                supportsCjk = group.supportsCjk,
                supportsLatin = group.supportsLatin,
                isVariable = dedupedFaces.any { it.hasWghtAxis },
                faces = dedupedFaces,
            )
        }.sortedWith(
            compareByDescending<DeviceFontFamily> { it.supportsCjk }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayName },
        )
    }

    /**
     * For an imported `.ttc` / `.ttf` / `.otf` file containing one or more faces,
     * selects the primary family (preferring Simplified Chinese for multi-region CJK collections
     * like PingFang.ttc or NotoSansCJK.ttc) and returns all deduplicated weights for that family.
     */
    fun selectPrimaryImportGroup(
        filePath: String,
        faces: List<InspectedFontFace>,
    ): Pair<InspectedFontFace, List<AppFontFaceSpec>>? {
        val usable = faces.filter { !it.isColorFont }
        if (usable.isEmpty()) return null
        val grouped = usable.groupBy { it.canonicalFamilyName.trim().lowercase(Locale.ROOT) }
        val chosenList = grouped.values.maxWithOrNull(
            compareBy<List<InspectedFontFace>>(
                { list -> if (list.any { isSimplifiedChineseName(it) }) 1 else 0 },
                { list -> if (list.any { it.supportsCjk }) 1 else 0 },
                { list -> if (list.any { it.supportsLatin }) 1 else 0 },
                { list -> list.size },
            ),
        ) ?: return null

        val representative = chosenList.minByOrNull { face ->
            val weightDist = kotlin.math.abs(face.weight - 400)
            val italicPenalty = if (face.isItalic) 500 else 0
            weightDist + italicPenalty
        } ?: chosenList.first()

        val specs = deduplicateFamilyFaces(
            chosenList.map { face ->
                AppFontFaceSpec(
                    filePath = filePath,
                    ttcIndex = face.ttcIndex,
                    weight = face.weight,
                    isItalic = face.isItalic,
                    hasWghtAxis = face.hasWghtAxis,
                    minWght = face.minWght,
                    maxWght = face.maxWght,
                )
            },
        )
        if (specs.isEmpty()) return null
        return representative to specs
    }

    internal fun deduplicateFamilyFaces(faces: List<AppFontFaceSpec>): List<AppFontFaceSpec> {
        if (faces.isEmpty()) return emptyList()
        val variableBySlant = LinkedHashMap<Boolean, AppFontFaceSpec>()
        val staticByStyle = LinkedHashMap<Pair<Int, Boolean>, AppFontFaceSpec>()

        for (face in faces) {
            if (face.hasWghtAxis) {
                val existing = variableBySlant[face.isItalic]
                if (existing == null || (face.maxWght - face.minWght) > (existing.maxWght - existing.minWght)) {
                    variableBySlant[face.isItalic] = face
                }
            } else {
                staticByStyle.putIfAbsent(face.weight to face.isItalic, face)
            }
        }

        // If we have a variable face for upright (or italic), prefer it for that slant so every weight renders natively.
        val out = ArrayList<AppFontFaceSpec>(12)
        variableBySlant[false]?.let { out.add(it) }
        variableBySlant[true]?.let { out.add(it) }
        for ((style, face) in staticByStyle) {
            if (variableBySlant.containsKey(style.second)) continue
            out.add(face)
        }
        return out
            .sortedWith(compareBy<AppFontFaceSpec> { it.isItalic }.thenBy { kotlin.math.abs(it.weight - 400) }.thenBy { it.weight })
            .take(12)
    }

    private fun isSimplifiedChineseName(face: InspectedFontFace): Boolean {
        val combined = "${face.canonicalFamilyName} ${face.localizedFamilyName.orEmpty()} ${face.fullName}"
            .lowercase(Locale.ROOT)
        return combined.contains(" sc") ||
            combined.contains("-sc") ||
            combined.contains(" cn") ||
            combined.contains("-cn") ||
            combined.contains("hans") ||
            combined.contains("简体") ||
            combined.contains("-简")
    }
}
