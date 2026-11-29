// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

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

data class StickerImportResult(
    val index: LocalStickerIndex,
    val pack: LocalStickerPack,
    val importedCount: Int,
    val skippedCount: Int,
)

private val SUPPORTED_STICKER_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif")
private val TRAILING_FACE_TOKEN_REGEX = Regex("\\[Face: \\d+\\]$")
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
    val collapsed = raw.trim().replace(Regex("\\s+"), " ")
    if (collapsed.isBlank()) return fallback
    return collapsed.take(24)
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

internal object LocalStickerIndexCodec {

    fun encode(index: LocalStickerIndex): String {
        val root = JSONObject()
        val recentArray = JSONArray()
        index.recentFaceIds.forEach { recentArray.put(it) }
        root.put("recentFaceIds", recentArray)

        val recentStickersArray = JSONArray()
        index.recentStickers.forEach { entry ->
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

        val packsArray = JSONArray()
        index.packs.forEach { pack ->
            val packObj = JSONObject()
            packObj.put("id", pack.id)
            packObj.put("name", pack.name)
            packObj.put("createdAt", pack.createdAt)
            packObj.put("updatedAt", pack.updatedAt)

            val stickersArray = JSONArray()
            pack.stickers.forEach { entry ->
                val stickerObj = JSONObject()
                stickerObj.put("id", entry.id)
                stickerObj.put("fileName", entry.fileName)
                stickerObj.put("mimeType", entry.mimeType)
                stickerObj.put("addedAt", entry.addedAt)
                stickersArray.put(stickerObj)
            }
            packObj.put("stickers", stickersArray)
            packsArray.put(packObj)
        }
        root.put("packs", packsArray)
        root.put("lastPanelTabKey", index.lastPanelTabKey)
        return root.toString()
    }

    fun decode(raw: String): LocalStickerIndex {
        if (raw.isBlank()) return LocalStickerIndex()
        return runCatching {
            val root = JSONObject(raw)
            val recentArray = root.optJSONArray("recentFaceIds")
            val recentIds = buildList {
                if (recentArray != null) {
                    for (i in 0 until recentArray.length()) {
                        val id = recentArray.optInt(i, -1)
                        if (id >= 0 && !contains(id)) {
                            add(id)
                        }
                    }
                }
            }.take(MAX_RECENT_FACES)

            val packsArray = root.optJSONArray("packs")
            val packs = buildList {
                if (packsArray != null) {
                    for (i in 0 until packsArray.length()) {
                        val packObj = packsArray.optJSONObject(i) ?: continue
                        val id = packObj.optString("id").trim()
                        if (id.isEmpty()) continue
                        val name = normalizePackName(packObj.optString("name"))
                        val createdAt = packObj.optLong("createdAt", 0L)
                        val updatedAt = packObj.optLong("updatedAt", createdAt)
                        val stickersArray = packObj.optJSONArray("stickers")
                        val stickers = buildList {
                            if (stickersArray != null) {
                                for (j in 0 until stickersArray.length()) {
                                    val sObj = stickersArray.optJSONObject(j) ?: continue
                                    val sId = sObj.optString("id").trim()
                                    val fileName = sObj.optString("fileName").trim()
                                    if (sId.isEmpty() || fileName.isEmpty()) continue
                                    add(
                                        LocalStickerEntry(
                                            id = sId,
                                            fileName = fileName,
                                            mimeType = sObj.optString("mimeType").ifBlank {
                                                guessStickerMimeType(fileName)
                                            },
                                            addedAt = sObj.optLong("addedAt", 0L),
                                        ),
                                    )
                                }
                            }
                        }
                        add(
                            LocalStickerPack(
                                id = id,
                                name = name,
                                createdAt = createdAt,
                                updatedAt = updatedAt,
                                stickers = stickers,
                            ),
                        )
                    }
                }
            }
            val lastTabKey = root.optString("lastPanelTabKey").trim().ifBlank { EMOJI_PANEL_TAB_QQ_FACE }
            val recentStickersArray = root.optJSONArray("recentStickers")
            val seenRecentKeys = HashSet<String>()
            val recentStickers = buildList {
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
                                val packId = obj.optString("packId").trim()
                                val stickerId = obj.optString("stickerId").trim()
                                val fileName = obj.optString("fileName").trim()
                                if (packId.isNotEmpty() && stickerId.isNotEmpty() && fileName.isNotEmpty()) {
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
            LocalStickerIndex(
                recentFaceIds = recentIds,
                recentStickers = recentStickers,
                packs = packs,
                lastPanelTabKey = lastTabKey,
            )
        }.getOrElse { LocalStickerIndex() }
    }
}

class LocalStickerLibrary(private val rootDir: File) {

    constructor(context: Context) : this(File(context.applicationContext.filesDir, "local_stickers"))

    private val lock = Any()
    private val indexFile: File = File(rootDir, "index.json")
    private val packsDir: File = File(rootDir, "packs")

    fun stickerFile(packId: String, fileName: String): File =
        File(File(packsDir, packId), fileName)

    fun loadIndex(): LocalStickerIndex = synchronized(lock) {
        readIndexLocked()
    }

    fun recordRecentFace(faceId: Int): LocalStickerIndex = synchronized(lock) {
        val current = readIndexLocked()
        val updated = current.copy(recentFaceIds = recordRecentFaceId(current.recentFaceIds, faceId))
        writeIndexLocked(updated)
        updated
    }

    fun recordRecentRemoteSticker(url: String, thumbnailUrl: String = url): LocalStickerIndex = synchronized(lock) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return readIndexLocked()
        val cleanThumb = thumbnailUrl.trim().ifBlank { cleanUrl }
        val current = readIndexLocked()
        val entry = RecentStickerEntry.Remote(
            url = cleanUrl,
            thumbnailUrl = cleanThumb,
            usedAt = System.currentTimeMillis(),
        )
        val updated = current.copy(recentStickers = recordRecentStickerEntry(current.recentStickers, entry))
        writeIndexLocked(updated)
        updated
    }

    fun recordRecentLocalSticker(packId: String, entry: LocalStickerEntry): LocalStickerIndex = synchronized(lock) {
        val current = readIndexLocked()
        val recent = RecentStickerEntry.Local(
            packId = packId,
            stickerId = entry.id,
            fileName = entry.fileName,
            mimeType = entry.mimeType,
            usedAt = System.currentTimeMillis(),
        )
        val updated = current.copy(recentStickers = recordRecentStickerEntry(current.recentStickers, recent))
        writeIndexLocked(updated)
        updated
    }

    fun removeRecentSticker(key: String): LocalStickerIndex = synchronized(lock) {
        val current = readIndexLocked()
        val filtered = current.recentStickers.filterNot { it.key == key }
        if (filtered.size == current.recentStickers.size) return current
        val updated = current.copy(recentStickers = filtered)
        writeIndexLocked(updated)
        updated
    }

    fun clearRecentStickers(): LocalStickerIndex = synchronized(lock) {
        val current = readIndexLocked()
        if (current.recentStickers.isEmpty()) return current
        val updated = current.copy(recentStickers = emptyList())
        writeIndexLocked(updated)
        updated
    }

    fun updateLastPanelTab(tabKey: String): LocalStickerIndex = synchronized(lock) {
        val clean = tabKey.trim().ifBlank { EMOJI_PANEL_TAB_QQ_FACE }
        val current = readIndexLocked()
        if (current.lastPanelTabKey == clean) return current
        val updated = current.copy(lastPanelTabKey = clean)
        writeIndexLocked(updated)
        updated
    }

    fun createPack(name: String): Pair<LocalStickerIndex, LocalStickerPack> = synchronized(lock) {
        val current = readIndexLocked()
        val now = System.currentTimeMillis()
        val pack = LocalStickerPack(
            id = newShortId(),
            name = normalizePackName(name),
            createdAt = now,
            updatedAt = now,
            stickers = emptyList(),
        )
        File(packsDir, pack.id).mkdirs()
        val updated = current.copy(packs = current.packs + pack)
        writeIndexLocked(updated)
        updated to pack
    }

    fun renamePack(packId: String, newName: String): LocalStickerIndex = synchronized(lock) {
        val current = readIndexLocked()
        val cleanName = normalizePackName(newName)
        val now = System.currentTimeMillis()
        val updated = current.copy(
            packs = current.packs.map { pack ->
                if (pack.id == packId) pack.copy(name = cleanName, updatedAt = now) else pack
            },
        )
        writeIndexLocked(updated)
        updated
    }

    fun movePack(packId: String, delta: Int): LocalStickerIndex = synchronized(lock) {
        val current = readIndexLocked()
        val idx = current.packs.indexOfFirst { it.id == packId }
        val targetIdx = idx + delta
        if (idx < 0 || targetIdx !in current.packs.indices || delta == 0) {
            return current
        }
        val mutable = current.packs.toMutableList()
        val item = mutable.removeAt(idx)
        mutable.add(targetIdx, item)
        val updated = current.copy(packs = mutable)
        writeIndexLocked(updated)
        updated
    }

    fun deletePack(packId: String): LocalStickerIndex = synchronized(lock) {
        val current = readIndexLocked()
        val updated = current.copy(
            packs = current.packs.filterNot { it.id == packId },
            recentStickers = current.recentStickers.filterNot {
                it is RecentStickerEntry.Local && it.packId == packId
            },
        )
        writeIndexLocked(updated)
        File(packsDir, packId).deleteRecursively()
        updated
    }

    fun deleteSticker(packId: String, stickerId: String): LocalStickerIndex = synchronized(lock) {
        val current = readIndexLocked()
        val now = System.currentTimeMillis()
        var removedFileName: String? = null
        val updated = current.copy(
            packs = current.packs.map { pack ->
                if (pack.id != packId) {
                    pack
                } else {
                    val remaining = pack.stickers.filter { entry ->
                        if (entry.id == stickerId) {
                            removedFileName = entry.fileName
                            false
                        } else {
                            true
                        }
                    }
                    pack.copy(stickers = remaining, updatedAt = now)
                }
            },
            recentStickers = current.recentStickers.filterNot {
                it is RecentStickerEntry.Local && it.packId == packId && it.stickerId == stickerId
            },
        )
        writeIndexLocked(updated)
        removedFileName?.let { fileName ->
            runCatching { stickerFile(packId, fileName).delete() }
        }
        updated
    }

    fun saveBytesToPack(
        bytes: ByteArray,
        fileNameHint: String? = null,
        mimeType: String? = null,
        targetPackId: String? = null,
        defaultPackName: String = "默认收藏",
        newPackName: String? = null,
        prepend: Boolean = false,
    ): Pair<LocalStickerIndex, LocalStickerEntry> = synchronized(lock) {
        require(bytes.isNotEmpty()) { "图片内容为空" }
        require(bytes.size <= MAX_STICKER_BYTES) { "单张表情不能超过 15 MB" }
        val current = readIndexLocked()
        val now = System.currentTimeMillis()
        val resolvedMime = sniffImageMime(bytes, fileNameHint, mimeType)
        val ext = extensionForStickerMime(resolvedMime, fileNameHint)
        val entryId = newShortId()
        val fileName = "${entryId}$ext"

        val cleanNewPackName = newPackName?.trim()?.takeIf { it.isNotEmpty() }
        val existingPack = when {
            targetPackId != null -> current.packs.firstOrNull { it.id == targetPackId }
            cleanNewPackName != null -> null
            else -> current.packs.firstOrNull { it.name == defaultPackName }
                ?: current.packs.firstOrNull()
        }

        val targetPack = existingPack ?: LocalStickerPack(
            id = newShortId(),
            name = normalizePackName(cleanNewPackName ?: defaultPackName),
            createdAt = now,
            updatedAt = now,
            stickers = emptyList(),
        )

        val packDir = File(packsDir, targetPack.id).apply { mkdirs() }
        File(packDir, fileName).writeBytes(bytes)

        val entry = LocalStickerEntry(
            id = entryId,
            fileName = fileName,
            mimeType = resolvedMime,
            addedAt = now,
        )
        val updatedStickers = if (prepend) {
            listOf(entry) + targetPack.stickers
        } else {
            targetPack.stickers + entry
        }
        val updatedPack = targetPack.copy(
            updatedAt = now,
            stickers = updatedStickers,
        )
        val updatedPacks = if (existingPack != null) {
            current.packs.map { if (it.id == targetPack.id) updatedPack else it }
        } else {
            current.packs + updatedPack
        }
        val updatedIndex = current.copy(packs = updatedPacks)
        writeIndexLocked(updatedIndex)
        updatedIndex to entry
    }

    fun importImagesFromUris(
        contentResolver: ContentResolver,
        uris: List<Uri>,
        targetPackId: String? = null,
        newPackName: String? = null,
    ): StickerImportResult {
        val candidates = uris.distinct()
        val fallbackName = normalizePackName(newPackName.orEmpty(), fallback = "本地表情")
        return importWithPackTarget(targetPackId = targetPackId, packName = fallbackName) { packId, existingStickers ->
            val added = mutableListOf<LocalStickerEntry>()
            var skipped = 0
            val packDir = File(packsDir, packId).apply { mkdirs() }
            for (uri in candidates) {
                val info = queryUriMeta(contentResolver, uri)
                val bytes = runCatching {
                    contentResolver.openInputStream(uri)?.use { readLimitedBytes(it, MAX_STICKER_BYTES) }
                }.getOrNull()
                if (bytes == null || bytes.isEmpty()) {
                    skipped++
                    continue
                }
                val mime = sniffImageMime(bytes, info.first, info.second)
                val entry = persistEntryBytes(packDir, bytes, mime, info.first)
                added.add(entry)
            }
            existingStickers + added to (added.size to skipped)
        }
    }

    fun importFromZipUri(
        contentResolver: ContentResolver,
        zipUri: Uri,
        targetPackId: String? = null,
        newPackName: String? = null,
    ): StickerImportResult {
        val zipName = queryUriMeta(contentResolver, zipUri).first
            ?.substringBeforeLast('.')
            .orEmpty()
        val packName = normalizePackName(
            newPackName?.takeIf { it.isNotBlank() } ?: zipName,
            fallback = "ZIP表情包",
        )
        return importWithPackTarget(targetPackId = targetPackId, packName = packName) { packId, existingStickers ->
            val added = mutableListOf<LocalStickerEntry>()
            var skipped = 0
            val packDir = File(packsDir, packId).apply { mkdirs() }
            contentResolver.openInputStream(zipUri)?.use { rawIn ->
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
                            added.add(persistEntryBytes(packDir, bytes, mime, baseName))
                        } finally {
                            zis.closeEntry()
                        }
                    }
                }
            } ?: error("无法打开 ZIP 文件")
            existingStickers + added to (added.size to skipped)
        }
    }

    fun importFromDirectoryTreeUri(
        contentResolver: ContentResolver,
        treeUri: Uri,
        targetPackId: String? = null,
        newPackName: String? = null,
    ): StickerImportResult {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val folderDisplayName = runCatching {
            contentResolver.query(
                rootDocUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: treeDocId.substringAfterLast(':').substringAfterLast('/')

        val packName = normalizePackName(
            newPackName?.takeIf { it.isNotBlank() } ?: folderDisplayName,
            fallback = "本地目录",
        )
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

        return importWithPackTarget(targetPackId = targetPackId, packName = packName) { packId, existingStickers ->
            val added = mutableListOf<LocalStickerEntry>()
            var skipped = 0
            val packDir = File(packsDir, packId).apply { mkdirs() }
            contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else continue
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val docMime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    if (docMime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    if (displayName.startsWith(".")) continue
                    if (!isSupportedStickerExtension(displayName) && !docMime.startsWith("image/")) {
                        skipped++
                        continue
                    }
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val bytes = runCatching {
                        contentResolver.openInputStream(docUri)?.use { readLimitedBytes(it, MAX_STICKER_BYTES) }
                    }.getOrNull()
                    if (bytes == null || bytes.isEmpty()) {
                        skipped++
                        continue
                    }
                    val mime = sniffImageMime(bytes, displayName, docMime)
                    added.add(persistEntryBytes(packDir, bytes, mime, displayName))
                }
            } ?: error("无法读取所选文件夹")
            existingStickers + added to (added.size to skipped)
        }
    }

    private inline fun importWithPackTarget(
        targetPackId: String?,
        packName: String,
        block: (packId: String, existing: List<LocalStickerEntry>) -> Pair<List<LocalStickerEntry>, Pair<Int, Int>>,
    ): StickerImportResult = synchronized(lock) {
        val current = readIndexLocked()
        val now = System.currentTimeMillis()
        val existingPack = targetPackId?.let { id -> current.packs.firstOrNull { it.id == id } }
        val basePack = existingPack ?: LocalStickerPack(
            id = newShortId(),
            name = packName,
            createdAt = now,
            updatedAt = now,
            stickers = emptyList(),
        )
        val (mergedStickers, counts) = block(basePack.id, basePack.stickers)
        val (importedCount, skippedCount) = counts
        if (importedCount == 0 && existingPack == null) {
            File(packsDir, basePack.id).deleteRecursively()
            return StickerImportResult(
                index = current,
                pack = basePack,
                importedCount = 0,
                skippedCount = skippedCount,
            )
        }
        val updatedPack = basePack.copy(
            updatedAt = now,
            stickers = mergedStickers,
        )
        val updatedPacks = if (existingPack != null) {
            current.packs.map { if (it.id == basePack.id) updatedPack else it }
        } else {
            current.packs + updatedPack
        }
        val updatedIndex = current.copy(packs = updatedPacks)
        writeIndexLocked(updatedIndex)
        StickerImportResult(
            index = updatedIndex,
            pack = updatedPack,
            importedCount = importedCount,
            skippedCount = skippedCount,
        )
    }

    private fun persistEntryBytes(
        packDir: File,
        bytes: ByteArray,
        mimeType: String,
        nameHint: String?,
    ): LocalStickerEntry {
        val id = newShortId()
        val ext = extensionForStickerMime(mimeType, nameHint)
        val fileName = "$id$ext"
        File(packDir, fileName).writeBytes(bytes)
        return LocalStickerEntry(
            id = id,
            fileName = fileName,
            mimeType = mimeType,
            addedAt = System.currentTimeMillis(),
        )
    }

    private fun queryUriMeta(contentResolver: ContentResolver, uri: Uri): Pair<String?, String?> {
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
        val displayName = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
        return displayName to mime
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

    private fun readIndexLocked(): LocalStickerIndex {
        if (!indexFile.exists()) return LocalStickerIndex()
        val raw = runCatching { indexFile.readText() }.getOrDefault("")
        return LocalStickerIndexCodec.decode(raw)
    }

    private fun writeIndexLocked(index: LocalStickerIndex) {
        rootDir.mkdirs()
        packsDir.mkdirs()
        val tmp = File(rootDir, "index.json.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(LocalStickerIndexCodec.encode(index).toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            if (!tmp.renameTo(indexFile)) {
                tmp.copyTo(indexFile, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun newShortId(): String = UUID.randomUUID().toString().replace("-", "").take(12)
}
