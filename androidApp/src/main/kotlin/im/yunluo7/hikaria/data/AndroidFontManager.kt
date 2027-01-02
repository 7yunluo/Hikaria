// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontStyle as AndroidNativeFontStyle
import android.graphics.fonts.FontVariationAxis
import android.graphics.fonts.SystemFonts
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

sealed interface FontImportResult {
    data class Success(
        val entry: ImportedFontEntry,
        val selection: AppFontSelection,
        val alreadyExisted: Boolean,
    ) : FontImportResult

    data class Failure(val message: String) : FontImportResult
}

private object HikariaFontTypefaceLoader : AndroidFont.TypefaceLoader {
    override fun loadBlocking(context: Context, font: AndroidFont): Typeface? {
        val fileFont = font as? HikariaAndroidFileFont ?: return null
        return AndroidFontManager.loadSingleFaceTypeface(fileFont)
    }

    override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? =
        withContext(Dispatchers.IO) {
            loadBlocking(context, font)
        }
}

/**
 * Custom public [AndroidFont] backed by a system or imported `.ttf` / `.otf` / `.ttc` file.
 *
 * Supports:
 * - TrueType Collection (`ttcIndex`)
 * - Variable font `wght` axis via [FontVariationAxis]
 * - Automatic system CJK & Emoji fallback (`Typeface.CustomFallbackBuilder(...).setSystemFallback("sans-serif")`)
 * - Compose-native weight/style matching and bold/italic synthesis for single-weight fonts
 */
internal class HikariaAndroidFileFont(
    val filePath: String,
    val ttcIndex: Int,
    override val weight: FontWeight,
    override val style: FontStyle,
    val wghtAxisValue: Float? = null,
    val systemFallbackName: String = "sans-serif",
) : AndroidFont(
    loadingStrategy = FontLoadingStrategy.Blocking,
    typefaceLoader = HikariaFontTypefaceLoader,
    variationSettings = FontVariation.Settings(),
) {
    val nativeCacheKey: String = buildString {
        append(filePath)
        append('#')
        append(ttcIndex)
        append(':')
        append(weight.weight)
        append(':')
        append(if (style == FontStyle.Italic) 'i' else 'u')
        if (wghtAxisValue != null) {
            append(":w")
            append(wghtAxisValue.roundToInt())
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HikariaAndroidFileFont) return false
        return filePath == other.filePath &&
            ttcIndex == other.ttcIndex &&
            weight == other.weight &&
            style == other.style &&
            wghtAxisValue == other.wghtAxisValue &&
            systemFallbackName == other.systemFallbackName
    }

    override fun hashCode(): Int {
        var result = filePath.hashCode()
        result = 31 * result + ttcIndex
        result = 31 * result + weight.hashCode()
        result = 31 * result + style.hashCode()
        result = 31 * result + (wghtAxisValue?.hashCode() ?: 0)
        result = 31 * result + systemFallbackName.hashCode()
        return result
    }
}

object AndroidFontManager {

    private const val FONTS_DIR_NAME = "custom_fonts"
    private const val MANIFEST_FILE_NAME = "manifest.json"
    private const val MAX_IMPORTED_FONT_BYTES = 64L * 1024L * 1024L // 64 MB (supports full CJK .ttc/.ttf)
    private const val PREVIEW_CACHE_SIZE = 48
    private const val NATIVE_TYPEFACE_CACHE_SIZE = 96

    private val VARIABLE_WEIGHT_STOPS = intArrayOf(300, 400, 500, 600, 700, 800)

    private val EXTRA_SYSTEM_FONT_DIRS = listOf(
        "/system/fonts",
        "/product/fonts",
        "/system_ext/fonts",
        "/vendor/fonts",
        "/oem/fonts",
        "/data/fonts/files",
        "/data/system/theme/fonts",
    )

    private val SUPPORTED_FONT_EXTENSIONS = setOf("ttf", "otf", "ttc", "otc")

    private val manifestLock = Any()
    private val activeFontCache = ConcurrentHashMap<String, FontFamily>()
    private val previewFontCache = object : LruCache<String, FontFamily>(PREVIEW_CACHE_SIZE) {}
    private val nativeTypefaceCache = object : LruCache<String, Typeface>(NATIVE_TYPEFACE_CACHE_SIZE) {}

    @Volatile
    private var cachedDeviceFonts: List<DeviceFontFamily>? = null

    fun trimCaches(activeCacheKey: String? = null, aggressive: Boolean = false) {
        synchronized(previewFontCache) {
            previewFontCache.evictAll()
        }
        cachedDeviceFonts = null
        synchronized(nativeTypefaceCache) {
            if (aggressive) {
                nativeTypefaceCache.trimToSize(12)
            } else {
                nativeTypefaceCache.trimToSize(24)
            }
        }
        if (aggressive) {
            if (activeCacheKey.isNullOrBlank()) {
                activeFontCache.clear()
            } else {
                activeFontCache.keys.removeIf { it != activeCacheKey }
            }
        }
    }

    fun fontsDir(context: Context): File =
        File(context.applicationContext.filesDir, FONTS_DIR_NAME)

    fun importedFontFile(context: Context, entry: ImportedFontEntry): File =
        File(fontsDir(context), entry.fileName)

    /**
     * Resolves an [AppFontSelection] into a Compose [FontFamily] suitable for the app theme.
     * Uses cached [AppFontSelection.faces] for fast zero-scan cold startup.
     */
    fun resolveFontFamily(context: Context, selection: AppFontSelection): FontFamily {
        if (selection.isSystemDefault) return FontFamily.Default
        return when (selection.source) {
            AppFontSource.SYSTEM_DEFAULT -> FontFamily.Default
            AppFontSource.GENERIC -> resolveGenericFontFamily(selection.value)
            AppFontSource.SYSTEM_FONT, AppFontSource.IMPORTED_FILE -> {
                val key = selection.cacheKey
                activeFontCache[key]?.let { return it }
                val effectiveFaces = resolveExistingFaces(context, selection)
                val built = buildComposeFontFamily(effectiveFaces, includeAllWeights = true) ?: FontFamily.Default
                if (built !== FontFamily.Default) {
                    activeFontCache[key] = built
                }
                built
            }
        }
    }

    /**
     * Retrieves a cached preview [FontFamily] for a font picker row without I/O.
     */
    fun getCachedPreviewFontFamily(cacheKey: String): FontFamily? =
        synchronized(previewFontCache) { previewFontCache.get(cacheKey) }

    /**
     * Builds, pre-warms on [Dispatchers.IO], and caches a lightweight preview [FontFamily] for a picker row.
     */
    suspend fun loadPreviewFontFamily(
        cacheKey: String,
        faces: List<AppFontFaceSpec>,
    ): FontFamily? {
        getCachedPreviewFontFamily(cacheKey)?.let { return it }
        return withContext(Dispatchers.IO) {
            getCachedPreviewFontFamily(cacheKey)?.let { return@withContext it }
            val previewFace = faces.minByOrNull { face ->
                kotlin.math.abs(face.weight - 400) + if (face.isItalic) 500 else 0
            } ?: return@withContext null
            val fileFont = createFileFontForFace(previewFace) ?: return@withContext null
            // Warm the native Typeface on IO thread so Compose's loadBlocking hits memory instantly.
            loadSingleFaceTypeface(fileFont) ?: return@withContext null
            val built = FontFamily(listOf(fileFont))
            synchronized(previewFontCache) {
                previewFontCache.put(cacheKey, built)
            }
            built
        }
    }

    internal fun loadSingleFaceTypeface(fileFont: HikariaAndroidFileFont): Typeface? {
        val key = fileFont.nativeCacheKey
        synchronized(nativeTypefaceCache) {
            nativeTypefaceCache.get(key)?.let { return it }
        }
        val file = File(fileFont.filePath)
        if (!file.isFile) return null
        val slant = if (fileFont.style == FontStyle.Italic) {
            AndroidNativeFontStyle.FONT_SLANT_ITALIC
        } else {
            AndroidNativeFontStyle.FONT_SLANT_UPRIGHT
        }
        val weight = fileFont.weight.weight.coerceIn(1, 1000)
        val built = runCatching {
            val fb = Font.Builder(file)
                .setTtcIndex(fileFont.ttcIndex)
                .setWeight(weight)
                .setSlant(slant)
            fileFont.wghtAxisValue?.let { wght ->
                fb.setFontVariationSettings(arrayOf(FontVariationAxis("wght", wght)))
            }
            val nativeFont = fb.build()
            val nativeFamily = android.graphics.fonts.FontFamily.Builder(nativeFont).build()
            Typeface.CustomFallbackBuilder(nativeFamily)
                .setSystemFallback(fileFont.systemFallbackName)
                .build()
        }.getOrNull() ?: return null

        synchronized(nativeTypefaceCache) {
            nativeTypefaceCache.put(key, built)
        }
        return built
    }

    /**
     * Discovers all selectable text fonts installed on the Android device.
     */
    suspend fun loadDeviceFontFamilies(forceRefresh: Boolean = false): List<DeviceFontFamily> {
        if (!forceRefresh) {
            cachedDeviceFonts?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                cachedDeviceFonts?.let { return@withContext it }
            }
            val inspected = ArrayList<Pair<String, InspectedFontFace>>()
            val seenFaceKeys = HashSet<String>()
            val seenPaths = HashSet<String>()

            // 1. Primary source: Android SystemFonts API (API 29+, includes updatable /data/fonts)
            val systemFonts = runCatching { SystemFonts.getAvailableFonts() }.getOrDefault(emptySet())
            for (sysFont in systemFonts) {
                val file = sysFont.file ?: continue
                if (!file.isFile || !file.canRead()) continue
                val canonicalPath = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                seenPaths.add(canonicalPath)
                val ttcIndex = sysFont.ttcIndex
                val faceKey = "$canonicalPath#$ttcIndex"
                if (!seenFaceKeys.add(faceKey)) continue

                val result = SfntFontInspector.inspectFile(
                    file = file,
                    onlyTtcIndex = ttcIndex,
                    fallbackName = file.nameWithoutExtension,
                )
                if (result is FontInspectionResult.Valid) {
                    val face = result.faces.firstOrNull() ?: continue
                    val nativeStyle = sysFont.style
                    val mergedWeight = nativeStyle.weight.takeIf { it in 100..900 } ?: face.weight
                    val mergedItalic = nativeStyle.slant == AndroidNativeFontStyle.FONT_SLANT_ITALIC || face.isItalic
                    inspected.add(
                        canonicalPath to face.copy(
                            weight = mergedWeight,
                            isItalic = mergedItalic,
                        ),
                    )
                }
            }

            // 2. Secondary source: extra readable OEM / theme font files not listed in SystemFonts
            for (dirPath in EXTRA_SYSTEM_FONT_DIRS) {
                val dir = File(dirPath)
                if (!dir.isDirectory || !dir.canRead()) continue
                val files = runCatching { dir.listFiles() }.getOrNull() ?: continue
                for (file in files) {
                    if (!file.isFile || !file.canRead()) continue
                    val ext = file.extension.lowercase(Locale.ROOT)
                    if (ext !in SUPPORTED_FONT_EXTENSIONS) continue
                    val canonicalPath = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (!seenPaths.add(canonicalPath)) continue
                    val result = SfntFontInspector.inspectFile(
                        file = file,
                        onlyTtcIndex = null,
                        fallbackName = file.nameWithoutExtension,
                    )
                    if (result is FontInspectionResult.Valid) {
                        for (face in result.faces) {
                            val faceKey = "$canonicalPath#${face.ttcIndex}"
                            if (seenFaceKeys.add(faceKey)) {
                                inspected.add(canonicalPath to face)
                            }
                        }
                    }
                }
            }

            val grouped = AppFontCatalogPolicy.groupDeviceFonts(inspected)
            cachedDeviceFonts = grouped
            grouped
        }
    }

    /**
     * Loads the persisted list of user-imported font entries, automatically dropping missing files.
     */
    fun loadImportedFonts(context: Context): List<ImportedFontEntry> = synchronized(manifestLock) {
        val dir = fontsDir(context)
        val manifestFile = File(dir, MANIFEST_FILE_NAME)
        if (!manifestFile.isFile) return@synchronized emptyList()
        val raw = runCatching { manifestFile.readText(Charsets.UTF_8) }.getOrNull() ?: return@synchronized emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return@synchronized emptyList()
        val valid = ArrayList<ImportedFontEntry>(arr.length())
        var dirty = false
        for (i in 0 until arr.length()) {
            val entry = ImportedFontEntry.fromJson(arr.optJSONObject(i))
            if (entry == null) {
                dirty = true
                continue
            }
            val file = File(dir, entry.fileName)
            if (!file.isFile || file.length() <= 0L) {
                dirty = true
                continue
            }
            valid.add(entry)
        }
        if (dirty) {
            writeManifestLocked(manifestFile, valid)
        }
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith(".tmp")) {
                runCatching { f.delete() }
            }
        }
        valid.sortedByDescending { it.importedAtMs }
    }

    /**
     * Imports a user-selected font document URI into app-private storage, validates it,
     * deduplicates identical files by SHA-256, and returns an [AppFontSelection] ready to apply.
     */
    suspend fun importFontFromUri(context: Context, uri: Uri): FontImportResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val dir = fontsDir(appContext)
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext FontImportResult.Failure("无法创建字体存储目录")
        }

        val (originalFileName, declaredSize) = queryDisplayNameAndSize(appContext, uri)
        if (declaredSize > MAX_IMPORTED_FONT_BYTES) {
            return@withContext FontImportResult.Failure("字体文件过大（超过 64 MB）")
        }

        val tmpFile = File(dir, "import_${UUID.randomUUID()}.tmp")
        try {
            val (copiedBytes, sha256) = copyUriWithHash(appContext, uri, tmpFile)
                ?: return@withContext FontImportResult.Failure("无法读取所选文件，请检查文件访问权限")
            if (copiedBytes <= 0L) {
                return@withContext FontImportResult.Failure("所选文件为空")
            }
            if (copiedBytes > MAX_IMPORTED_FONT_BYTES) {
                return@withContext FontImportResult.Failure("字体文件过大（超过 64 MB）")
            }

            val fallbackName = originalFileName
                .substringBeforeLast('.')
                .ifBlank { "自定义字体" }
            val inspection = SfntFontInspector.inspectFile(tmpFile, onlyTtcIndex = null, fallbackName = fallbackName)
            val valid = when (inspection) {
                is FontInspectionResult.Valid -> inspection
                FontInspectionResult.UnsupportedWebFont -> {
                    return@withContext FontImportResult.Failure(
                        "暂不支持 WOFF / WOFF2 网页字体，请导入 .ttf / .otf / .ttc 字体文件",
                    )
                }
                FontInspectionResult.ArchiveFile -> {
                    return@withContext FontImportResult.Failure(
                        "所选文件是压缩包，请先解压后再导入其中的 .ttf / .otf / .ttc 字体文件",
                    )
                }
                is FontInspectionResult.Invalid -> {
                    return@withContext FontImportResult.Failure(inspection.reason)
                }
            }

            val chosen = AppFontCatalogPolicy.selectPrimaryImportGroup(tmpFile.absolutePath, valid.faces)
                ?: return@withContext FontImportResult.Failure("该字体不包含可用的文本字形（可能是纯表情或图标字体）")
            val (representative, tmpFaces) = chosen

            // Verify Android's native font engine can load the primary face cleanly before persisting
            val verifyFont = createFileFontForFace(tmpFaces.first())
                ?: return@withContext FontImportResult.Failure("系统无法加载此字体文件，可能已损坏或格式不兼容")
            verifyNativeFontReadable(verifyFont)
                ?: return@withContext FontImportResult.Failure("系统无法加载此字体文件，可能已损坏或格式不兼容")

            synchronized(manifestLock) {
                val existingList = loadImportedFonts(appContext)
                val duplicate = existingList.firstOrNull { it.sha256.equals(sha256, ignoreCase = true) }
                if (duplicate != null) {
                    val dupFile = File(dir, duplicate.fileName)
                    if (dupFile.isFile) {
                        tmpFile.delete()
                        return@withContext FontImportResult.Success(
                            entry = duplicate,
                            selection = duplicate.toSelection(dupFile.absolutePath),
                            alreadyExisted = true,
                        )
                    }
                }

                val id = sha256.take(16)
                val targetFileName = "font_$id.${valid.format.extension}"
                val targetFile = File(dir, targetFileName)
                if (targetFile.exists()) {
                    targetFile.delete()
                }
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }

                val finalFaces = tmpFaces.map { it.copy(filePath = targetFile.absolutePath) }
                val entry = ImportedFontEntry(
                    id = id,
                    displayName = representative.displayFamilyName.ifBlank { fallbackName },
                    canonicalName = representative.canonicalFamilyName.ifBlank { fallbackName },
                    fileName = targetFileName,
                    originalFileName = originalFileName.ifBlank { targetFileName },
                    fileSizeBytes = copiedBytes,
                    sha256 = sha256,
                    importedAtMs = System.currentTimeMillis(),
                    supportsCjk = valid.faces.any { it.supportsCjk },
                    supportsLatin = valid.faces.any { it.supportsLatin },
                    isVariable = finalFaces.any { it.hasWghtAxis },
                    faces = finalFaces,
                )
                val updated = listOf(entry) + existingList.filterNot { it.id == entry.id }
                writeManifestLocked(File(dir, MANIFEST_FILE_NAME), updated)
                FontImportResult.Success(
                    entry = entry,
                    selection = entry.toSelection(targetFile.absolutePath),
                    alreadyExisted = false,
                )
            }
        } catch (t: Throwable) {
            FontImportResult.Failure("导入字体失败：${t.message ?: t.javaClass.simpleName}")
        } finally {
            if (tmpFile.exists()) {
                runCatching { tmpFile.delete() }
            }
        }
    }

    /**
     * Deletes an imported font entry and its backing file from app-private storage.
     */
    suspend fun deleteImportedFont(context: Context, id: String): List<ImportedFontEntry> =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            synchronized(manifestLock) {
                val dir = fontsDir(appContext)
                val current = loadImportedFonts(appContext)
                val removed = current.firstOrNull { it.id == id }
                val remaining = current.filterNot { it.id == id }
                if (removed != null) {
                    runCatching { File(dir, removed.fileName).delete() }
                    writeManifestLocked(File(dir, MANIFEST_FILE_NAME), remaining)
                    activeFontCache.keys.removeIf { it.startsWith("imported:$id:") }
                    synchronized(previewFontCache) {
                        previewFontCache.evictAll()
                    }
                    synchronized(nativeTypefaceCache) {
                        nativeTypefaceCache.evictAll()
                    }
                }
                remaining
            }
        }

    /**
     * Re-resolves faces if a cached system font file path changed after an OS update.
     */
    suspend fun healSelectionIfNeeded(context: Context, selection: AppFontSelection): AppFontSelection? {
        if (selection.source != AppFontSource.SYSTEM_FONT) return null
        if (selection.faces.any { File(it.filePath).isFile }) return null
        val devices = loadDeviceFontFamilies(forceRefresh = true)
        val matched = devices.firstOrNull {
            it.canonicalName.equals(selection.value, ignoreCase = true) ||
                it.displayName.equals(selection.displayName, ignoreCase = true)
        } ?: return null
        return matched.toSelection()
    }

    private fun resolveGenericFontFamily(id: String): FontFamily = when (GenericFontOption.fromId(id)) {
        GenericFontOption.SANS_SERIF -> FontFamily.SansSerif
        GenericFontOption.SERIF -> FontFamily.Serif
        GenericFontOption.MONOSPACE -> FontFamily.Monospace
        GenericFontOption.CURSIVE -> FontFamily.Cursive
        null -> FontFamily.Default
    }

    private fun resolveExistingFaces(context: Context, selection: AppFontSelection): List<AppFontFaceSpec> {
        val existingDirect = selection.faces.filter { File(it.filePath).isFile }
        if (existingDirect.isNotEmpty()) return existingDirect

        if (selection.source == AppFontSource.IMPORTED_FILE) {
            val imported = loadImportedFonts(context).firstOrNull { it.id == selection.value }
            if (imported != null) {
                val file = importedFontFile(context, imported)
                if (file.isFile) {
                    return if (imported.faces.isNotEmpty()) {
                        imported.faces.map { it.copy(filePath = file.absolutePath) }
                    } else {
                        listOf(AppFontFaceSpec(filePath = file.absolutePath))
                    }
                }
            }
        }
        return emptyList()
    }

    private fun buildComposeFontFamily(
        faces: List<AppFontFaceSpec>,
        includeAllWeights: Boolean,
    ): FontFamily? {
        val validFaces = faces.filter { File(it.filePath).isFile }
        if (validFaces.isEmpty()) return null

        val composeFonts = ArrayList<HikariaAndroidFileFont>()
        val seenStyles = HashSet<Pair<Int, FontStyle>>()

        for (face in validFaces) {
            val composeStyle = if (face.isItalic) FontStyle.Italic else FontStyle.Normal
            if (face.hasWghtAxis && includeAllWeights) {
                for (stopWeight in VARIABLE_WEIGHT_STOPS) {
                    if (!seenStyles.add(stopWeight to composeStyle)) continue
                    val clampedAxis = stopWeight.toFloat().coerceIn(face.minWght, face.maxWght)
                    composeFonts.add(
                        HikariaAndroidFileFont(
                            filePath = face.filePath,
                            ttcIndex = face.ttcIndex,
                            weight = FontWeight(stopWeight),
                            style = composeStyle,
                            wghtAxisValue = clampedAxis,
                        ),
                    )
                }
            } else {
                val clampedWeight = face.weight.coerceIn(1, 1000)
                if (!seenStyles.add(clampedWeight to composeStyle)) continue
                createFileFontForFace(face)?.let { composeFonts.add(it) }
            }
        }

        if (composeFonts.isEmpty()) return null
        // Verify at least the primary face loads cleanly so a corrupted file falls back to Default
        val primary = composeFonts.minByOrNull {
            kotlin.math.abs(it.weight.weight - 400) + if (it.style == FontStyle.Italic) 500 else 0
        } ?: composeFonts.first()
        if (loadSingleFaceTypeface(primary) == null) return null
        return FontFamily(composeFonts)
    }

    private fun createFileFontForFace(face: AppFontFaceSpec): HikariaAndroidFileFont? {
        if (!File(face.filePath).isFile) return null
        val composeStyle = if (face.isItalic) FontStyle.Italic else FontStyle.Normal
        val weight = if (face.hasWghtAxis) {
            400f.coerceIn(face.minWght, face.maxWght).roundToInt().coerceIn(1, 1000)
        } else {
            face.weight.coerceIn(1, 1000)
        }
        return HikariaAndroidFileFont(
            filePath = face.filePath,
            ttcIndex = face.ttcIndex,
            weight = FontWeight(weight),
            style = composeStyle,
            wghtAxisValue = if (face.hasWghtAxis) weight.toFloat() else null,
        )
    }

    private fun verifyNativeFontReadable(fileFont: HikariaAndroidFileFont): Typeface? {
        val file = File(fileFont.filePath)
        if (!file.isFile) return null
        val slant = if (fileFont.style == FontStyle.Italic) {
            AndroidNativeFontStyle.FONT_SLANT_ITALIC
        } else {
            AndroidNativeFontStyle.FONT_SLANT_UPRIGHT
        }
        return runCatching {
            val fb = Font.Builder(file)
                .setTtcIndex(fileFont.ttcIndex)
                .setWeight(fileFont.weight.weight.coerceIn(1, 1000))
                .setSlant(slant)
            fileFont.wghtAxisValue?.let { wght ->
                fb.setFontVariationSettings(arrayOf(FontVariationAxis("wght", wght)))
            }
            val nativeFont = fb.build()
            val nativeFamily = android.graphics.fonts.FontFamily.Builder(nativeFont).build()
            Typeface.CustomFallbackBuilder(nativeFamily)
                .setSystemFallback(fileFont.systemFallbackName)
                .build()
        }.getOrNull()
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        val queriedName = cursor.getString(nameIdx)?.trim()
                        if (!queriedName.isNullOrEmpty()) name = queriedName
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        return name to size
    }

    private fun copyUriWithHash(context: Context, uri: Uri, dest: File): Pair<Long, String>? {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read.toLong()
                    if (total > MAX_IMPORTED_FONT_BYTES) {
                        return total to ""
                    }
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
                output.fd.sync()
            }
        } ?: return null
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        return total to hex
    }

    private fun writeManifestLocked(manifestFile: File, entries: List<ImportedFontEntry>) {
        manifestFile.parentFile?.mkdirs()
        val arr = JSONArray().apply { entries.forEach { put(it.toJson()) } }
        val tmp = File(manifestFile.parentFile, "${manifestFile.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(arr.toString(2).toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            if (!tmp.renameTo(manifestFile)) {
                tmp.copyTo(manifestFile, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }
}
