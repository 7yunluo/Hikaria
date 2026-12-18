// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

const val DEFAULT_LOCAL_STICKER_PACK_ID = ""
const val DEFAULT_LOCAL_STICKER_PACK_NAME = "默认"

@Immutable
data class LocalStickerEntry(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val addedAt: Long,
)

@Immutable
data class LocalStickerPack(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val stickers: List<LocalStickerEntry>,
)

const val EMOJI_PANEL_TAB_QQ_FACE = "qq_face"
const val EMOJI_PANEL_TAB_ROAMING = "roaming"
const val EMOJI_PANEL_TAB_RECENT = "recent"
const val EMOJI_PANEL_TAB_SEARCH = "search"
const val EMOJI_PANEL_TAB_LOCAL_EMPTY = "local_empty"
const val EMOJI_PANEL_TAB_PACK_PREFIX = "pack:"

@Immutable
sealed interface RecentStickerEntry {
    val key: String
    val usedAt: Long

    @Immutable
    data class Remote(
        val url: String,
        val thumbnailUrl: String = url,
        override val usedAt: Long = 0L,
    ) : RecentStickerEntry {
        override val key: String get() = "remote:$url"
    }

    @Immutable
    data class Local(
        val packId: String,
        val stickerId: String,
        val fileName: String,
        val mimeType: String,
        override val usedAt: Long = 0L,
    ) : RecentStickerEntry {
        override val key: String get() = "local:$packId:$stickerId"
    }
}

@Immutable
data class LocalStickerIndex(
    val recentFaceIds: List<Int> = emptyList(),
    val recentStickers: List<RecentStickerEntry> = emptyList(),
    val packs: List<LocalStickerPack> = emptyList(),
    val lastPanelTabKey: String = EMOJI_PANEL_TAB_QQ_FACE,
)

internal data class LocalStickerState(
    val recentFaceIds: List<Int> = emptyList(),
    val recentStickers: List<RecentStickerEntry> = emptyList(),
    val lastPanelTabKey: String = EMOJI_PANEL_TAB_QQ_FACE,
    val packOrder: List<String> = emptyList(),
)

data class StickerImportResult(
    val index: LocalStickerIndex,
    val pack: LocalStickerPack,
    val importedCount: Int,
    val skippedCount: Int,
)

private val SUPPORTED_STICKER_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif")
private val TRAILING_FACE_TOKEN_REGEX = Regex("\\[Face: \\d+\\]$")
private val UNSAFE_FS_CHAR_REGEX = Regex("[<>:\"/\\\\|?*\\u0000-\\u001F]")
private val WHITESPACE_REGEX = Regex("\\s+")
private val STICKER_ENTRY_ORDER = Comparator<LocalStickerEntry> { a, b ->
    val timeCmp = b.addedAt.compareTo(a.addedAt)
    if (timeCmp != 0) timeCmp else a.fileName.compareTo(b.fileName)
}
private const val MAX_STICKER_BYTES = 15 * 1024 * 1024
private const val MAX_ZIP_ENTRIES = 500
private const val MAX_RECENT_FACES = 21
private const val MAX_RECENT_STICKERS = 60

internal fun isSupportedStickerExtension(fileName: String): Boolean {
    val ext = fileName.substringAfterLast('.', missingDelimiterValue = "")
        .trim()
        .lowercase(Locale.US)
    return ext in SUPPORTED_STICKER_EXTENSIONS
}

internal fun guessStickerMimeType(fileName: String, fallbackMime: String? = null): String {
    val ext = fileName.substringAfterLast('.', missingDelimiterValue = "")
        .trim()
        .lowercase(Locale.US)
    when (ext) {
        "png" -> return "image/png"
        "webp" -> return "image/webp"
        "gif" -> return "image/gif"
        "jpg", "jpeg" -> return "image/jpeg"
    }
    val cleanFallback = fallbackMime?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
    return when {
        cleanFallback == "image/png" ||
            cleanFallback == "image/webp" ||
            cleanFallback == "image/gif" ||
            cleanFallback == "image/jpeg" -> cleanFallback
        cleanFallback == "image/jpg" -> "image/jpeg"
        else -> "image/png"
    }
}

internal fun extensionForStickerMime(mimeType: String, fallbackName: String? = null): String {
    val cleanMime = mimeType.substringBefore(';').trim().lowercase(Locale.US)
    return when (cleanMime) {
        "image/gif" -> ".gif"
        "image/webp" -> ".webp"
        "image/jpeg", "image/jpg" -> ".jpg"
        "image/png" -> ".png"
        else -> {
            val ext = fallbackName?.substringAfterLast('.', missingDelimiterValue = "")
                ?.trim()
                ?.lowercase(Locale.US)
                .orEmpty()
            when (ext) {
                "gif" -> ".gif"
                "webp" -> ".webp"
                "jpg", "jpeg" -> ".jpg"
                else -> ".png"
            }
        }
    }
}

internal fun normalizePackName(raw: String, fallback: String = "本地表情"): String {
    val collapsed = raw.trim()
        .replace(WHITESPACE_REGEX, " ")
        .replace(UNSAFE_FS_CHAR_REGEX, "_")
        .trimStart('.')
        .trimEnd('.', ' ')
        .take(24)
        .trimEnd('.', ' ')
    if (collapsed.isBlank() || collapsed == "." || collapsed == "..") return fallback
    return collapsed
}

internal fun sanitizeStickerFileName(rawName: String?, resolvedMime: String, fallbackStem: String): String {
    val ext = extensionForStickerMime(resolvedMime, rawName)
    val baseRaw = rawName?.substringAfterLast('/')?.substringAfterLast('\\').orEmpty()
    val stemRaw = baseRaw.substringBeforeLast('.', missingDelimiterValue = baseRaw)
    val cleanedStem = stemRaw.trim()
        .replace(WHITESPACE_REGEX, " ")
        .replace(UNSAFE_FS_CHAR_REGEX, "_")
        .trimStart('.')
        .trimEnd('.', ' ')
        .take(48)
        .trimEnd('.', ' ')
    val stem = if (cleanedStem.isBlank() || cleanedStem == "." || cleanedStem == "..") {
        fallbackStem
    } else {
        cleanedStem
    }
    return "$stem$ext"
}

internal fun recordRecentFaceId(
    recentIds: List<Int>,
    faceId: Int,
    maxSize: Int = MAX_RECENT_FACES,
): List<Int> {
    if (maxSize <= 0) return emptyList()
    return buildList {
        add(faceId)
        for (id in recentIds) {
            if (id != faceId && size < maxSize) {
                add(id)
            }
        }
    }
}

internal fun recordRecentStickerEntry(
    recent: List<RecentStickerEntry>,
    entry: RecentStickerEntry,
    maxSize: Int = MAX_RECENT_STICKERS,
): List<RecentStickerEntry> {
    if (maxSize <= 0) return emptyList()
    return buildList {
        add(entry)
        for (item in recent) {
            if (item.key != entry.key && size < maxSize) {
                add(item)
            }
        }
    }
}

internal fun deleteLastComposerToken(draft: String): String {
    if (draft.isEmpty()) return ""
    val faceMatch = TRAILING_FACE_TOKEN_REGEX.find(draft)
    if (faceMatch != null) {
        return draft.substring(0, faceMatch.range.first)
    }
    val prevIndex = Character.offsetByCodePoints(draft, draft.length, -1)
    return draft.substring(0, prevIndex)
}

internal object LocalStickerStateCodec {

    fun encode(state: LocalStickerState): String {
        val root = JSONObject()
        val recentArray = JSONArray()
        state.recentFaceIds.forEach { recentArray.put(it) }
        root.put("recentFaceIds", recentArray)

        val recentStickersArray = JSONArray()
        state.recentStickers.forEach { entry ->
            val obj = JSONObject()
            when (entry) {
                is RecentStickerEntry.Remote -> {
                    obj.put("type", "remote")
                    obj.put("url", entry.url)
                    obj.put("thumbnailUrl", entry.thumbnailUrl)
                    obj.put("usedAt", entry.usedAt)
                }
                is RecentStickerEntry.Local -> {
                    obj.put("type", "local")
                    obj.put("packId", entry.packId)
                    obj.put("stickerId", entry.stickerId)
                    obj.put("fileName", entry.fileName)
                    obj.put("mimeType", entry.mimeType)
                    obj.put("usedAt", entry.usedAt)
                }
            }
            recentStickersArray.put(obj)
        }
        root.put("recentStickers", recentStickersArray)
        root.put("lastPanelTabKey", state.lastPanelTabKey)

        val packOrderArray = JSONArray()
        state.packOrder.forEach { packOrderArray.put(it) }
        root.put("packOrder", packOrderArray)

        return root.toString()
    }

    fun decode(raw: String): LocalStickerState {
        if (raw.isBlank()) return LocalStickerState()
        return runCatching {
            val root = JSONObject(raw)
            val recentIds = decodeRecentFaceIds(root.optJSONArray("recentFaceIds"))
            val recentStickers = decodeRecentStickers(root.optJSONArray("recentStickers"))
            val lastTabKey = root.optString("lastPanelTabKey").trim().ifBlank { EMOJI_PANEL_TAB_QQ_FACE }
            val packOrderArray = root.optJSONArray("packOrder")
            val seenOrder = HashSet<String>()
            val packOrder = buildList {
                if (packOrderArray != null) {
                    for (i in 0 until packOrderArray.length()) {
                        val id = packOrderArray.optString(i, "")
                        if (seenOrder.add(id)) {
                            add(id)
                        }
                    }
                }
            }
            LocalStickerState(
                recentFaceIds = recentIds,
                recentStickers = recentStickers,
                lastPanelTabKey = lastTabKey,
                packOrder = packOrder,
            )
        }.getOrElse { LocalStickerState() }
    }
}

private fun decodeRecentFaceIds(recentArray: JSONArray?): List<Int> =
    buildList {
        if (recentArray != null) {
            for (i in 0 until recentArray.length()) {
                val id = recentArray.optInt(i, -1)
                if (id >= 0 && !contains(id)) {
                    add(id)
                }
            }
        }
    }.take(MAX_RECENT_FACES)

private fun decodeRecentStickers(recentStickersArray: JSONArray?): List<RecentStickerEntry> {
    val seenRecentKeys = HashSet<String>()
    return buildList {
        if (recentStickersArray != null) {
            for (i in 0 until recentStickersArray.length()) {
                if (size >= MAX_RECENT_STICKERS) break
                val obj = recentStickersArray.optJSONObject(i) ?: continue
                val usedAt = obj.optLong("usedAt", 0L)
                val parsed: RecentStickerEntry? = when (obj.optString("type").trim()) {
                    "remote" -> {
                        val url = obj.optString("url").trim()
                        val thumb = obj.optString("thumbnailUrl").trim().ifBlank { url }
                        if (url.isNotEmpty()) {
                            RecentStickerEntry.Remote(url = url, thumbnailUrl = thumb, usedAt = usedAt)
                        } else {
                            null
                        }
                    }
                    "local" -> {
                        // 允许 packId == ""（根目录默认分组），仅校验 stickerId 与 fileName 非空
                        val packId = obj.optString("packId")
                        val stickerId = obj.optString("stickerId").trim()
                        val fileName = obj.optString("fileName").trim()
                        if (stickerId.isNotEmpty() && fileName.isNotEmpty()) {
                            RecentStickerEntry.Local(
                                packId = packId,
                                stickerId = stickerId,
                                fileName = fileName,
                                mimeType = obj.optString("mimeType").ifBlank {
                                    guessStickerMimeType(fileName)
                                },
                                usedAt = usedAt,
                            )
                        } else {
                            null
                        }
                    }
                    else -> null
                }
                if (parsed != null && seenRecentKeys.add(parsed.key)) {
                    add(parsed)
                }
            }
        }
    }
}

class LocalStickerLibrary(
    private val rootDir: File,
    private val stateFile: File,
) {

    private data class CachedStateSnapshot(
        val state: LocalStickerState,
        val lastModified: Long,
        val length: Long,
    )

    private data class SniffedFileKey(
        val path: String,
        val lastModified: Long,
        val size: Long,
    )

    private val lock = Any()
    private var legacyMigrationChecked = false
    private var cachedState: CachedStateSnapshot? = null
    private var cachedPacks: List<LocalStickerPack>? = null
    private val extensionlessMimeCache = HashMap<SniffedFileKey, String>()

    val rootDirectory: File get() = rootDir

    fun packDirectory(packId: String): File {
        if (packId == DEFAULT_LOCAL_STICKER_PACK_ID) return rootDir
        requireSafeSingleSegment(packId, "无效的表情包目录")
        return File(rootDir, packId)
    }

    fun stickerFile(packId: String, fileName: String): File {
        requireSafeSingleSegment(fileName, "无效的表情文件名")
        return File(packDirectory(packId), fileName)
    }

    fun loadIndex(): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        buildIndexLocked(readStateLocked(), forceRescan = true)
    }

    fun recordRecentFace(faceId: Int): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        val current = readStateLocked()
        val updated = current.copy(recentFaceIds = recordRecentFaceId(current.recentFaceIds, faceId))
        writeStateLocked(updated)
        buildIndexLocked(updated, forceRescan = false)
    }

    fun recordRecentRemoteSticker(url: String, thumbnailUrl: String = url): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return buildIndexLocked(readStateLocked(), forceRescan = false)
        val cleanThumb = thumbnailUrl.trim().ifBlank { cleanUrl }
        val current = readStateLocked()
        val entry = RecentStickerEntry.Remote(
            url = cleanUrl,
            thumbnailUrl = cleanThumb,
            usedAt = System.currentTimeMillis(),
        )
        val updated = current.copy(recentStickers = recordRecentStickerEntry(current.recentStickers, entry))
        writeStateLocked(updated)
        buildIndexLocked(updated, forceRescan = false)
    }

    fun recordRecentLocalSticker(packId: String, entry: LocalStickerEntry): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        val current = readStateLocked()
        val recent = RecentStickerEntry.Local(
            packId = packId,
            stickerId = entry.id,
            fileName = entry.fileName,
            mimeType = entry.mimeType,
            usedAt = System.currentTimeMillis(),
        )
        val updated = current.copy(recentStickers = recordRecentStickerEntry(current.recentStickers, recent))
        writeStateLocked(updated)
        buildIndexLocked(updated, forceRescan = false)
    }

    fun removeRecentSticker(key: String): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        val current = readStateLocked()
        val filtered = current.recentStickers.filterNot { it.key == key }
        if (filtered.size == current.recentStickers.size) return buildIndexLocked(current, forceRescan = false)
        val updated = current.copy(recentStickers = filtered)
        writeStateLocked(updated)
        buildIndexLocked(updated, forceRescan = false)
    }

    fun clearRecentStickers(): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        val current = readStateLocked()
        if (current.recentStickers.isEmpty()) return buildIndexLocked(current, forceRescan = false)
        val updated = current.copy(recentStickers = emptyList())
        writeStateLocked(updated)
        buildIndexLocked(updated, forceRescan = false)
    }

    fun updateLastPanelTab(tabKey: String): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        val clean = tabKey.trim().ifBlank { EMOJI_PANEL_TAB_QQ_FACE }
        val current = readStateLocked()
        if (current.lastPanelTabKey == clean) return buildIndexLocked(current, forceRescan = false)
        val updated = current.copy(lastPanelTabKey = clean)
        writeStateLocked(updated)
        buildIndexLocked(updated, forceRescan = false)
    }

    fun createPack(name: String): Pair<LocalStickerIndex, LocalStickerPack> = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        rootDir.mkdirs()
        val dirName = nextUniquePackDirName(normalizePackName(name))
        val packDir = File(rootDir, dirName).apply { mkdirs() }
        val current = readStateLocked()
        val updatedState = if (current.packOrder.isNotEmpty() && dirName !in current.packOrder) {
            current.copy(packOrder = current.packOrder + dirName).also(::writeStateLocked)
        } else {
            current
        }
        val index = buildIndexLocked(updatedState, forceRescan = true)
        val pack = index.packs.firstOrNull { it.id == dirName } ?: LocalStickerPack(
            id = dirName,
            name = dirName,
            createdAt = packDir.lastModified(),
            updatedAt = packDir.lastModified(),
            stickers = emptyList(),
        )
        index to pack
    }

    fun renamePack(packId: String, newName: String): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        require(packId != DEFAULT_LOCAL_STICKER_PACK_ID) { "默认分组不支持重命名" }
        val sourceDir = packDirectory(packId)
        require(sourceDir.exists() && sourceDir.isDirectory) { "表情包目录不存在" }

        val targetName = normalizePackName(newName)
        if (targetName == packId) {
            return buildIndexLocked(readStateLocked(), forceRescan = false)
        }
        val targetDir = File(rootDir, targetName)
        val sameCanonical = runCatching { sourceDir.canonicalFile == targetDir.canonicalFile }.getOrDefault(false)
        if (targetDir.exists() && !sameCanonical) {
            throw IllegalArgumentException("已存在同名表情包「$targetName」")
        }

        renameDirectorySafely(sourceDir, targetDir, sameCanonical)

        val current = readStateLocked()
        val updatedRecents = current.recentStickers.map { item ->
            if (item is RecentStickerEntry.Local && item.packId == packId) {
                item.copy(packId = targetName)
            } else {
                item
            }
        }
        val updatedTab = if (current.lastPanelTabKey == "$EMOJI_PANEL_TAB_PACK_PREFIX$packId") {
            "$EMOJI_PANEL_TAB_PACK_PREFIX$targetName"
        } else {
            current.lastPanelTabKey
        }
        val updatedOrder = current.packOrder.map { if (it == packId) targetName else it }.distinct()
        val updatedState = current.copy(
            recentStickers = updatedRecents,
            lastPanelTabKey = updatedTab,
            packOrder = updatedOrder,
        )
        if (updatedState != current) {
            writeStateLocked(updatedState)
        }
        buildIndexLocked(updatedState, forceRescan = true)
    }

    fun movePack(packId: String, delta: Int): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        val currentState = readStateLocked()
        val currentIndex = buildIndexLocked(currentState, forceRescan = false)
        val currentIds = currentIndex.packs.map { it.id }
        val idx = currentIds.indexOf(packId)
        val targetIdx = idx + delta
        if (idx < 0 || targetIdx !in currentIds.indices || delta == 0) {
            return currentIndex
        }
        val mutable = currentIds.toMutableList()
        val item = mutable.removeAt(idx)
        mutable.add(targetIdx, item)
        val updatedState = currentState.copy(packOrder = mutable)
        writeStateLocked(updatedState)
        buildIndexLocked(updatedState, forceRescan = false)
    }

    fun deletePack(packId: String): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        if (packId == DEFAULT_LOCAL_STICKER_PACK_ID) {
            // 根目录是其他表情包目录与同步元数据的父目录，删除默认分组时只删除直属表情图片文件
            listStickerFiles(rootDir).forEach { file ->
                runCatching { file.delete() }
            }
        } else {
            val dir = packDirectory(packId)
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }

        val current = readStateLocked()
        val updatedState = current.copy(
            recentStickers = current.recentStickers.filterNot {
                it is RecentStickerEntry.Local && it.packId == packId
            },
            packOrder = current.packOrder.filterNot { it == packId },
            lastPanelTabKey = if (current.lastPanelTabKey == "$EMOJI_PANEL_TAB_PACK_PREFIX$packId") {
                EMOJI_PANEL_TAB_QQ_FACE
            } else {
                current.lastPanelTabKey
            },
        )
        if (updatedState != current) {
            writeStateLocked(updatedState)
        }
        buildIndexLocked(updatedState, forceRescan = true)
    }

    fun deleteSticker(packId: String, stickerId: String): LocalStickerIndex = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        runCatching { stickerFile(packId, stickerId).delete() }
        val current = readStateLocked()
        val filtered = current.recentStickers.filterNot {
            it is RecentStickerEntry.Local &&
                it.packId == packId &&
                (it.stickerId == stickerId || it.fileName == stickerId)
        }
        val updatedState = if (filtered.size != current.recentStickers.size) {
            current.copy(recentStickers = filtered).also(::writeStateLocked)
        } else {
            current
        }
        buildIndexLocked(updatedState, forceRescan = true)
    }

    fun saveBytesToPack(
        bytes: ByteArray,
        fileNameHint: String? = null,
        mimeType: String? = null,
        targetPackId: String? = null,
        defaultPackName: String = DEFAULT_LOCAL_STICKER_PACK_NAME,
        newPackName: String? = null,
        prepend: Boolean = false,
    ): Pair<LocalStickerIndex, LocalStickerEntry> = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        require(bytes.isNotEmpty()) { "图片内容为空" }
        require(bytes.size <= MAX_STICKER_BYTES) { "单张表情不能超过 15 MB" }

        rootDir.mkdirs()
        val now = System.currentTimeMillis()
        val resolvedMime = sniffImageMime(bytes, fileNameHint, mimeType)
        val ext = extensionForStickerMime(resolvedMime, fileNameHint)

        val cleanNewPackName = newPackName?.trim()?.takeIf { it.isNotEmpty() }
        val targetPackIdResolved = when {
            targetPackId != null -> targetPackId
            cleanNewPackName != null -> normalizePackName(cleanNewPackName, fallback = defaultPackName)
            else -> DEFAULT_LOCAL_STICKER_PACK_ID
        }
        val targetDir = packDirectory(targetPackIdResolved).apply { mkdirs() }
        val existingFiles = listStickerFiles(targetDir)
        val targetMtime = if (prepend) {
            val maxExisting = existingFiles.maxOfOrNull { it.lastModified() } ?: 0L
            maxOf(now, maxExisting + 1000L)
        } else {
            val minExisting = existingFiles.minOfOrNull { it.lastModified() }
            if (minExisting != null) (minExisting - 1000L).coerceAtLeast(1000L) else now
        }

        val fileName = nextUniqueFileName(targetDir, "${now}_${newShortId().take(6)}$ext")
        val outFile = File(targetDir, fileName)
        outFile.writeBytes(bytes)
        outFile.setLastModified(targetMtime)

        val currentState = readStateLocked()
        val updatedState = if (
            targetPackIdResolved.isNotEmpty() &&
            currentState.packOrder.isNotEmpty() &&
            targetPackIdResolved !in currentState.packOrder
        ) {
            currentState.copy(packOrder = currentState.packOrder + targetPackIdResolved).also(::writeStateLocked)
        } else {
            currentState
        }

        val entry = LocalStickerEntry(
            id = fileName,
            fileName = fileName,
            mimeType = resolvedMime,
            addedAt = outFile.lastModified(),
        )
        buildIndexLocked(updatedState) to entry
    }

    fun importImagesFromFiles(
        files: List<File>,
        targetPackId: String? = null,
        newPackName: String? = null,
    ): StickerImportResult {
        val candidates = files.distinctBy { it.absolutePath }
        val fallbackName = normalizePackName(newPackName.orEmpty(), fallback = "本地表情")
        return importWithPackTarget(targetPackId = targetPackId, packName = fallbackName) { packDir ->
            val added = mutableListOf<LocalStickerEntry>()
            var skipped = 0
            val baseTime = nextImportBaseTimestamp(packDir)
            for (file in candidates) {
                if (!file.exists() || !file.isFile) {
                    skipped++
                    continue
                }
                val bytes = runCatching {
                    FileInputStream(file).use { readLimitedBytes(it, MAX_STICKER_BYTES) }
                }.getOrNull()
                if (bytes == null || bytes.isEmpty()) {
                    skipped++
                    continue
                }
                if (!hasKnownImageMagic(bytes) && !isSupportedStickerExtension(file.name)) {
                    skipped++
                    continue
                }
                val mime = sniffImageMime(bytes, file.name, null)
                val timestamp = (baseTime - added.size * 1000L).coerceAtLeast(1000L)
                added.add(persistEntryBytes(packDir, bytes, mime, file.name, timestamp))
            }
            added to skipped
        }
    }

    fun importFromZipFile(
        zipFile: File,
        targetPackId: String? = null,
        newPackName: String? = null,
    ): StickerImportResult {
        val zipName = zipFile.nameWithoutExtension
        val packName = normalizePackName(
            newPackName?.takeIf { it.isNotBlank() } ?: zipName,
            fallback = "ZIP表情包",
        )
        return importWithPackTarget(targetPackId = targetPackId, packName = packName) { packDir ->
            val added = mutableListOf<LocalStickerEntry>()
            var skipped = 0
            val baseTime = nextImportBaseTimestamp(packDir)
            FileInputStream(zipFile).use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    var entriesSeen = 0
                    while (entriesSeen < MAX_ZIP_ENTRIES) {
                        val entry = zis.nextEntry ?: break
                        entriesSeen++
                        try {
                            if (entry.isDirectory) continue
                            val rawPath = entry.name.replace('\\', '/')
                            if (rawPath.contains("__MACOSX/")) continue
                            val baseName = rawPath.substringAfterLast('/')
                            if (baseName.isBlank() || baseName.startsWith(".")) continue
                            if (!isSupportedStickerExtension(baseName)) {
                                skipped++
                                continue
                            }
                            val bytes = readLimitedBytes(zis, MAX_STICKER_BYTES)
                            if (bytes == null || bytes.isEmpty()) {
                                skipped++
                                continue
                            }
                            val mime = sniffImageMime(bytes, baseName, null)
                            val timestamp = (baseTime - added.size * 1000L).coerceAtLeast(1000L)
                            added.add(persistEntryBytes(packDir, bytes, mime, baseName, timestamp))
                        } finally {
                            zis.closeEntry()
                        }
                    }
                }
            }
            added to skipped
        }
    }

    fun importFromDirectory(
        dir: File,
        targetPackId: String? = null,
        newPackName: String? = null,
    ): StickerImportResult {
        val packName = normalizePackName(
            newPackName?.takeIf { it.isNotBlank() } ?: dir.name,
            fallback = "本地目录",
        )
        return importWithPackTarget(targetPackId = targetPackId, packName = packName) { packDir ->
            val added = mutableListOf<LocalStickerEntry>()
            var skipped = 0
            val baseTime = nextImportBaseTimestamp(packDir)
            val files = dir.walkTopDown()
                .onEnter { subDir ->
                    subDir == dir || (!subDir.name.startsWith(".") && subDir.name != "__MACOSX")
                }
                .filter { it.isFile && !it.name.startsWith(".") }
                .sortedBy { it.relativeTo(dir).path }
                .take(MAX_ZIP_ENTRIES)
                .toList()
            for (file in files) {
                if (!isSupportedStickerExtension(file.name)) {
                    skipped++
                    continue
                }
                val bytes = runCatching {
                    FileInputStream(file).use { readLimitedBytes(it, MAX_STICKER_BYTES) }
                }.getOrNull()
                if (bytes == null || bytes.isEmpty()) {
                    skipped++
                    continue
                }
                val mime = sniffImageMime(bytes, file.name, null)
                val timestamp = (baseTime - added.size * 1000L).coerceAtLeast(1000L)
                added.add(persistEntryBytes(packDir, bytes, mime, file.name, timestamp))
            }
            added to skipped
        }
    }

    private inline fun importWithPackTarget(
        targetPackId: String?,
        packName: String,
        block: (packDir: File) -> Pair<List<LocalStickerEntry>, Int>,
    ): StickerImportResult = synchronized(lock) {
        migrateLegacyLayoutIfNeededLocked()
        rootDir.mkdirs()

        val createdNewDir: File?
        val resolvedPackId: String
        val targetDir: File
        if (targetPackId != null) {
            resolvedPackId = targetPackId
            targetDir = packDirectory(targetPackId).apply { mkdirs() }
            createdNewDir = null
        } else {
            resolvedPackId = nextUniquePackDirName(packName)
            targetDir = File(rootDir, resolvedPackId).apply { mkdirs() }
            createdNewDir = targetDir
        }

        val (added, skippedCount) = block(targetDir)
        if (added.isEmpty() && createdNewDir != null) {
            createdNewDir.deleteRecursively()
            val index = buildIndexLocked(readStateLocked())
            val emptyPack = LocalStickerPack(
                id = resolvedPackId,
                name = resolvedPackId,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                stickers = emptyList(),
            )
            return StickerImportResult(
                index = index,
                pack = emptyPack,
                importedCount = 0,
                skippedCount = skippedCount,
            )
        }

        val currentState = readStateLocked()
        val updatedState = if (
            createdNewDir != null &&
            currentState.packOrder.isNotEmpty() &&
            resolvedPackId !in currentState.packOrder
        ) {
            currentState.copy(packOrder = currentState.packOrder + resolvedPackId).also(::writeStateLocked)
        } else {
            currentState
        }

        val updatedIndex = buildIndexLocked(updatedState)
        val resultPack = updatedIndex.packs.firstOrNull { it.id == resolvedPackId } ?: LocalStickerPack(
            id = resolvedPackId,
            name = if (resolvedPackId == DEFAULT_LOCAL_STICKER_PACK_ID) DEFAULT_LOCAL_STICKER_PACK_NAME else resolvedPackId,
            createdAt = targetDir.lastModified(),
            updatedAt = targetDir.lastModified(),
            stickers = added,
        )
        StickerImportResult(
            index = updatedIndex,
            pack = resultPack,
            importedCount = added.size,
            skippedCount = skippedCount,
        )
    }

    private fun nextImportBaseTimestamp(packDir: File): Long {
        val now = System.currentTimeMillis()
        val minExisting = listStickerFiles(packDir).minOfOrNull { it.lastModified() }
        return if (minExisting != null) {
            (minExisting - 1000L).coerceAtLeast(1000L)
        } else {
            now
        }
    }

    private fun persistEntryBytes(
        packDir: File,
        bytes: ByteArray,
        mimeType: String,
        nameHint: String?,
        timestampMs: Long,
    ): LocalStickerEntry {
        val candidate = sanitizeStickerFileName(nameHint, mimeType, newShortId())
        val fileName = nextUniqueFileName(packDir, candidate)
        val outFile = File(packDir, fileName)
        outFile.writeBytes(bytes)
        outFile.setLastModified(timestampMs)
        return LocalStickerEntry(
            id = fileName,
            fileName = fileName,
            mimeType = mimeType,
            addedAt = outFile.lastModified(),
        )
    }

    private fun readLimitedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun buildIndexLocked(state: LocalStickerState, forceRescan: Boolean = true): LocalStickerIndex {
        val discovered = if (!forceRescan && cachedPacks != null) {
            cachedPacks!!
        } else {
            scanPacksLocked().also { cachedPacks = it }
        }
        val orderedPacks = orderPacks(discovered, state.packOrder)
        return LocalStickerIndex(
            recentFaceIds = state.recentFaceIds,
            recentStickers = state.recentStickers,
            packs = orderedPacks,
            lastPanelTabKey = state.lastPanelTabKey,
        )
    }

    private fun scanPacksLocked(): List<LocalStickerPack> {
        val rootPath = rootDir.toPath()
        val rootAttrs = runCatching { Files.readAttributes(rootPath, BasicFileAttributes::class.java) }.getOrNull()
        if (rootAttrs == null || !rootAttrs.isDirectory) return emptyList()

        val rootStickers = ArrayList<LocalStickerEntry>()
        val subdirs = ArrayList<Pair<File, Long>>()

        runCatching {
            Files.newDirectoryStream(rootPath).use { stream ->
                for (childPath in stream) {
                    val name = childPath.fileName?.toString() ?: continue
                    val attrs = runCatching {
                        Files.readAttributes(childPath, BasicFileAttributes::class.java)
                    }.getOrNull() ?: continue
                    if (attrs.isDirectory) {
                        if (!name.startsWith(".")) {
                            subdirs.add(childPath.toFile() to attrs.lastModifiedTime().toMillis())
                        }
                    } else if (attrs.isRegularFile) {
                        val file = childPath.toFile()
                        resolveStickerMimeSinglePass(file, name, attrs)?.let { mime ->
                            rootStickers.add(
                                LocalStickerEntry(
                                    id = name,
                                    fileName = name,
                                    mimeType = mime,
                                    addedAt = attrs.lastModifiedTime().toMillis(),
                                ),
                            )
                        }
                    }
                }
            }
        }

        val result = ArrayList<LocalStickerPack>(subdirs.size + 1)
        if (rootStickers.isNotEmpty()) {
            rootStickers.sortWith(STICKER_ENTRY_ORDER)
            result.add(
                LocalStickerPack(
                    id = DEFAULT_LOCAL_STICKER_PACK_ID,
                    name = DEFAULT_LOCAL_STICKER_PACK_NAME,
                    createdAt = rootAttrs.lastModifiedTime().toMillis(),
                    updatedAt = rootStickers.first().addedAt,
                    stickers = rootStickers,
                ),
            )
        }

        subdirs.sortBy { it.first.name }
        for ((dir, dirMtime) in subdirs) {
            val entries = scanPackEntriesLocked(dir)
            val updatedAt = entries.firstOrNull()?.addedAt ?: dirMtime
            result.add(
                LocalStickerPack(
                    id = dir.name,
                    name = dir.name,
                    createdAt = dirMtime,
                    updatedAt = updatedAt,
                    stickers = entries,
                ),
            )
        }
        return result
    }

    private fun scanPackEntriesLocked(dir: File): List<LocalStickerEntry> {
        val entries = ArrayList<LocalStickerEntry>()
        runCatching {
            Files.newDirectoryStream(dir.toPath()).use { stream ->
                for (childPath in stream) {
                    val name = childPath.fileName?.toString() ?: continue
                    val attrs = runCatching {
                        Files.readAttributes(childPath, BasicFileAttributes::class.java)
                    }.getOrNull() ?: continue
                    if (!attrs.isRegularFile) continue
                    val file = childPath.toFile()
                    resolveStickerMimeSinglePass(file, name, attrs)?.let { mime ->
                        entries.add(
                            LocalStickerEntry(
                                id = name,
                                fileName = name,
                                mimeType = mime,
                                addedAt = attrs.lastModifiedTime().toMillis(),
                            ),
                        )
                    }
                }
            }
        }
        if (entries.size > 1) {
            entries.sortWith(STICKER_ENTRY_ORDER)
        }
        return entries
    }

    private fun resolveStickerMimeSinglePass(
        file: File,
        name: String,
        attrs: BasicFileAttributes,
    ): String? {
        if (name.startsWith(".") || name.startsWith("~syncthing~") || name.endsWith(".tmp", ignoreCase = true)) {
            return null
        }
        if (isSupportedStickerExtension(name)) {
            return guessStickerMimeType(name)
        }
        if (!name.contains('.')) {
            val cacheKey = SniffedFileKey(file.absolutePath, attrs.lastModifiedTime().toMillis(), attrs.size())
            extensionlessMimeCache[cacheKey]?.let { cached ->
                return cached.takeIf { it.isNotEmpty() }
            }
            val head = readHeaderMagic(file)
            val resolved = if (head != null && hasKnownImageMagic(head)) {
                sniffImageMime(head, name, null)
            } else {
                ""
            }
            if (extensionlessMimeCache.size > 2048) {
                extensionlessMimeCache.clear()
            }
            extensionlessMimeCache[cacheKey] = resolved
            return resolved.takeIf { it.isNotEmpty() }
        }
        return null
    }

    private fun orderPacks(discovered: List<LocalStickerPack>, packOrder: List<String>): List<LocalStickerPack> {
        if (packOrder.isEmpty() || discovered.size <= 1) return discovered
        val byId = discovered.associateBy { it.id }.toMutableMap()
        val ordered = mutableListOf<LocalStickerPack>()
        for (id in packOrder) {
            byId.remove(id)?.let(ordered::add)
        }
        val remaining = byId.values.sortedWith(
            compareBy<LocalStickerPack> { if (it.id == DEFAULT_LOCAL_STICKER_PACK_ID) 0 else 1 }
                .thenBy { it.id },
        )
        val defaultRemaining = remaining.firstOrNull { it.id == DEFAULT_LOCAL_STICKER_PACK_ID }
        if (defaultRemaining != null) {
            ordered.add(0, defaultRemaining)
            ordered.addAll(remaining.filterNot { it.id == DEFAULT_LOCAL_STICKER_PACK_ID })
        } else {
            ordered.addAll(remaining)
        }
        return ordered
    }

    private fun listStickerFiles(dir: File): List<File> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && isStickerImageFile(it) }
            .orEmpty()
    }

    private fun isStickerImageFile(file: File): Boolean {
        val name = file.name
        if (name.startsWith(".") || name.startsWith("~syncthing~") || name.endsWith(".tmp", ignoreCase = true)) {
            return false
        }
        if (isSupportedStickerExtension(name)) return true
        // 兼容无扩展名的早期 Icalingua 表情文件，通过文件头魔数识别图片
        if (!name.contains('.')) {
            return readHeaderMagic(file)?.let(::hasKnownImageMagic) == true
        }
        return false
    }

    private fun toStickerEntry(file: File): LocalStickerEntry {
        val mime = if (isSupportedStickerExtension(file.name)) {
            guessStickerMimeType(file.name)
        } else {
            val head = readHeaderMagic(file)
            if (head != null) sniffImageMime(head, file.name, null) else "image/png"
        }
        return LocalStickerEntry(
            id = file.name,
            fileName = file.name,
            mimeType = mime,
            addedAt = file.lastModified(),
        )
    }

    private fun readHeaderMagic(file: File): ByteArray? = runCatching {
        FileInputStream(file).use { input ->
            val buf = ByteArray(12)
            val read = input.read(buf)
            if (read <= 0) null else buf.copyOf(read)
        }
    }.getOrNull()

    private fun hasKnownImageMagic(bytes: ByteArray): Boolean {
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        ) {
            return true
        }
        if (bytes.size >= 6 &&
            bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte()
        ) {
            return true
        }
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return true
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return true
        }
        return false
    }

    private fun sniffImageMime(bytes: ByteArray, fileNameHint: String?, fallbackMime: String?): String {
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        ) {
            return "image/png"
        }
        if (bytes.size >= 6 &&
            bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte()
        ) {
            return "image/gif"
        }
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return "image/jpeg"
        }
        return guessStickerMimeType(fileNameHint.orEmpty(), fallbackMime)
    }

    private fun migrateLegacyLayoutIfNeededLocked() {
        if (legacyMigrationChecked) return
        if (!rootDir.exists()) return
        legacyMigrationChecked = true
        val legacyIndexFile = File(rootDir, "index.json")
        if (!legacyIndexFile.exists() || !legacyIndexFile.isFile) return

        val legacyRaw = runCatching { legacyIndexFile.readText(Charsets.UTF_8) }.getOrDefault("")
        val legacy = decodeLegacyIndex(legacyRaw)
        val legacyPacksDir = File(rootDir, "packs")
        val idMapping = LinkedHashMap<String, String>()
        val migratedOrder = mutableListOf<String>()

        // 先将 packs/<oldId> 迁移到临时目录外或唯一目标目录名，避免旧包名本身叫 "packs" 时发生路径冲突
        val stagedPacks = mutableListOf<Pair<LegacyPack, File>>()
        if (legacyPacksDir.exists() && legacyPacksDir.isDirectory) {
            for (pack in legacy.packs) {
                val srcPackDir = File(legacyPacksDir, pack.id)
                if (!srcPackDir.exists() || !srcPackDir.isDirectory) continue
                val baseName = normalizePackName(pack.name)
                val targetName = nextUniquePackDirName(baseName, excludeDirNames = setOf("packs"))
                val targetDir = File(rootDir, targetName).apply { mkdirs() }
                idMapping[pack.id] = targetName
                migratedOrder.add(targetName)
                stagedPacks.add(pack to targetDir)

                val knownNames = pack.stickers.map { it.fileName }.toSet()
                val baseTime = System.currentTimeMillis()
                pack.stickers.forEachIndexed { idx, entry ->
                    val srcFile = File(srcPackDir, entry.fileName)
                    if (srcFile.exists() && srcFile.isFile) {
                        val destName = nextUniqueFileName(targetDir, entry.fileName)
                        val destFile = File(targetDir, destName)
                        moveFileSafely(srcFile, destFile)
                        // 按原 index.json 中的先后顺序倒序赋时间戳，保持展示顺序不变
                        val orderTs = (baseTime - idx * 1000L).coerceAtLeast(1000L)
                        destFile.setLastModified(orderTs)
                    }
                }
                srcPackDir.listFiles()?.forEach { extra ->
                    if (extra.isFile && extra.name !in knownNames && isStickerImageFile(extra)) {
                        val destFile = File(targetDir, nextUniqueFileName(targetDir, extra.name))
                        moveFileSafely(extra, destFile)
                    }
                }
                srcPackDir.deleteRecursively()
            }
            if (legacyPacksDir.listFiles().isNullOrEmpty()) {
                legacyPacksDir.delete()
            }
        }

        if (!stateFile.exists()) {
            val migratedRecents = legacy.recentStickers.mapNotNull { entry ->
                when (entry) {
                    is RecentStickerEntry.Remote -> entry
                    is RecentStickerEntry.Local -> {
                        val newPackId = idMapping[entry.packId] ?: return@mapNotNull null
                        entry.copy(packId = newPackId, stickerId = entry.fileName)
                    }
                }
            }
            val migratedTab = if (legacy.lastPanelTabKey.startsWith(EMOJI_PANEL_TAB_PACK_PREFIX)) {
                val oldId = legacy.lastPanelTabKey.removePrefix(EMOJI_PANEL_TAB_PACK_PREFIX)
                val newId = idMapping[oldId]
                if (newId != null) "$EMOJI_PANEL_TAB_PACK_PREFIX$newId" else EMOJI_PANEL_TAB_QQ_FACE
            } else {
                legacy.lastPanelTabKey
            }
            writeStateLocked(
                LocalStickerState(
                    recentFaceIds = legacy.recentFaceIds,
                    recentStickers = migratedRecents,
                    lastPanelTabKey = migratedTab,
                    packOrder = migratedOrder,
                ),
            )
        }

        legacyIndexFile.delete()
        File(rootDir, "index.json.tmp").delete()
    }

    private fun readStateLocked(): LocalStickerState {
        val attrs = runCatching { Files.readAttributes(stateFile.toPath(), BasicFileAttributes::class.java) }.getOrNull()
        if (attrs == null || !attrs.isRegularFile) {
            cachedState = null
            return LocalStickerState()
        }
        val mtime = attrs.lastModifiedTime().toMillis()
        val len = attrs.size()
        cachedState?.let { snap ->
            if (snap.lastModified == mtime && snap.length == len) {
                return snap.state
            }
        }
        val raw = runCatching { stateFile.readText(Charsets.UTF_8) }.getOrDefault("")
        val decoded = LocalStickerStateCodec.decode(raw)
        cachedState = CachedStateSnapshot(decoded, mtime, len)
        return decoded
    }

    private fun writeStateLocked(state: LocalStickerState) {
        stateFile.parentFile?.mkdirs()
        val tmp = File(stateFile.parentFile, "${stateFile.name}.tmp")
        try {
            val encoded = LocalStickerStateCodec.encode(state).toByteArray(Charsets.UTF_8)
            FileOutputStream(tmp).use { out ->
                out.write(encoded)
            }
            if (!tmp.renameTo(stateFile)) {
                tmp.copyTo(stateFile, overwrite = true)
                tmp.delete()
            }
            val attrs = runCatching { Files.readAttributes(stateFile.toPath(), BasicFileAttributes::class.java) }.getOrNull()
            cachedState = if (attrs != null) {
                CachedStateSnapshot(state, attrs.lastModifiedTime().toMillis(), attrs.size())
            } else {
                null
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun nextUniquePackDirName(baseName: String, excludeDirNames: Set<String> = emptySet()): String {
        if (baseName !in excludeDirNames && !File(rootDir, baseName).exists()) return baseName
        var suffix = 2
        while (true) {
            val suffixTag = " ($suffix)"
            val candidate = "${baseName.take(24 - suffixTag.length).trimEnd('.', ' ')}$suffixTag"
            if (candidate !in excludeDirNames && !File(rootDir, candidate).exists()) {
                return candidate
            }
            suffix++
        }
    }

    private fun nextUniqueFileName(dir: File, desiredName: String): String {
        if (!File(dir, desiredName).exists()) return desiredName
        val dot = desiredName.lastIndexOf('.')
        val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""
        var suffix = 2
        while (true) {
            val candidate = "${stem}_$suffix$ext"
            if (!File(dir, candidate).exists()) return candidate
            suffix++
        }
    }

    private fun renameDirectorySafely(sourceDir: File, targetDir: File, caseOnlyRename: Boolean) {
        if (caseOnlyRename) {
            val tempDir = File(rootDir, ".rename_tmp_${newShortId()}")
            check(sourceDir.renameTo(tempDir)) { "重命名表情包目录失败" }
            if (!tempDir.renameTo(targetDir)) {
                tempDir.renameTo(sourceDir)
                error("重命名表情包目录失败")
            }
            return
        }
        if (sourceDir.renameTo(targetDir)) return
        targetDir.mkdirs()
        sourceDir.listFiles()?.forEach { child ->
            if (child.isFile) {
                moveFileSafely(child, File(targetDir, child.name))
            }
        }
        sourceDir.deleteRecursively()
    }

    private fun moveFileSafely(src: File, dst: File) {
        val mtime = src.lastModified()
        if (src.renameTo(dst)) {
            if (mtime > 0L) dst.setLastModified(mtime)
            return
        }
        src.copyTo(dst, overwrite = true)
        if (mtime > 0L) dst.setLastModified(mtime)
        src.delete()
    }

    private fun requireSafeSingleSegment(segment: String, message: String) {
        require(
            segment.isNotEmpty() &&
                segment != "." &&
                segment != ".." &&
                !segment.contains('/') &&
                !segment.contains('\\') &&
                !segment.contains('\u0000'),
        ) { message }
    }

    private fun newShortId(): String = UUID.randomUUID().toString().replace("-", "").take(12)

    private data class LegacyStickerEntry(val fileName: String)
    private data class LegacyPack(val id: String, val name: String, val stickers: List<LegacyStickerEntry>)
    private data class LegacyIndex(
        val recentFaceIds: List<Int> = emptyList(),
        val recentStickers: List<RecentStickerEntry> = emptyList(),
        val packs: List<LegacyPack> = emptyList(),
        val lastPanelTabKey: String = EMOJI_PANEL_TAB_QQ_FACE,
    )

    private fun decodeLegacyIndex(raw: String): LegacyIndex {
        if (raw.isBlank()) return LegacyIndex()
        return runCatching {
            val root = JSONObject(raw)
            val recentIds = decodeRecentFaceIds(root.optJSONArray("recentFaceIds"))
            val recentStickers = decodeRecentStickers(root.optJSONArray("recentStickers"))
            val lastTabKey = root.optString("lastPanelTabKey").trim().ifBlank { EMOJI_PANEL_TAB_QQ_FACE }
            val packsArray = root.optJSONArray("packs")
            val packs = buildList {
                if (packsArray != null) {
                    for (i in 0 until packsArray.length()) {
                        val packObj = packsArray.optJSONObject(i) ?: continue
                        val id = packObj.optString("id").trim()
                        if (id.isEmpty()) continue
                        val name = packObj.optString("name").ifBlank { id }
                        val stickersArray = packObj.optJSONArray("stickers")
                        val stickers = buildList {
                            if (stickersArray != null) {
                                for (j in 0 until stickersArray.length()) {
                                    val sObj = stickersArray.optJSONObject(j) ?: continue
                                    val fileName = sObj.optString("fileName").trim()
                                    if (fileName.isNotEmpty()) {
                                        add(LegacyStickerEntry(fileName = fileName))
                                    }
                                }
                            }
                        }
                        add(LegacyPack(id = id, name = name, stickers = stickers))
                    }
                }
            }
            LegacyIndex(
                recentFaceIds = recentIds,
                recentStickers = recentStickers,
                packs = packs,
                lastPanelTabKey = lastTabKey,
            )
        }.getOrElse { LegacyIndex() }
    }
}
