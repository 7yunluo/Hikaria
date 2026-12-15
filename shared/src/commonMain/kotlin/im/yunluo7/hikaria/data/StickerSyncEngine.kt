// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class StickerSyncFileMeta(
    val path: String,
    val sha256: String,
    val size: Long,
    val mtime: Long,
)

data class StickerSyncManifest(
    val revision: Long,
    val files: List<StickerSyncFileMeta>,
    val dirs: List<String>,
)

data class StickerSyncBaselineFile(
    val sha256: String,
    val size: Long,
    val mtime: Long,
)

data class StickerSyncBaseline(
    val bridgeKey: String = "",
    val files: Map<String, StickerSyncBaselineFile> = emptyMap(),
    val dirs: List<String> = emptyList(),
)

data class StickerSyncPlan(
    val createLocalDirs: List<String>,
    val createRemoteDirs: List<String>,
    val uploadFiles: List<StickerSyncFileMeta>,
    val downloadFiles: List<StickerSyncFileMeta>,
    val deleteLocalFiles: List<String>,
    val deleteRemoteFiles: List<String>,
    val deleteLocalDirs: List<String>,
    val deleteRemoteDirs: List<String>,
)

data class StickerSyncResult(
    val ok: Boolean,
    val uploaded: Int = 0,
    val downloaded: Int = 0,
    val deletedLocal: Int = 0,
    val deletedRemote: Int = 0,
    val error: String? = null,
)

data class DownloadedStickerPayload(
    val bytes: ByteArray,
    val mtime: Long?,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DownloadedStickerPayload) return false
        return bytes.contentEquals(other.bytes) && mtime == other.mtime
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + (mtime?.hashCode() ?: 0)
        return result
    }
}

interface StickerSyncTransport {
    suspend fun requestToken(): Result<String>
    suspend fun fetchManifest(): Result<StickerSyncManifest>
    suspend fun createDirs(dirs: List<String>): Result<Unit>
    suspend fun deleteEntries(paths: List<String>, dirs: List<String>): Result<Unit>
    suspend fun downloadFile(token: String, relPath: String): Result<DownloadedStickerPayload>
    suspend fun uploadFile(token: String, relPath: String, bytes: ByteArray, mtime: Long): Result<StickerSyncFileMeta>
}

private const val SYNC_MAX_STICKER_BYTES = 15L * 1024L * 1024L
private val SYNC_SUPPORTED_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif")
private val SYNC_FORBIDDEN_CHARS = Regex("[<>:\"|?*\\u0000-\\u001F]")

internal fun normalizeBridgeSyncKey(serverUrl: String): String =
    serverUrl.trim().trimEnd('/')

private fun isIgnoredSyncEntryName(name: String): Boolean =
    name.isBlank() ||
        name.startsWith(".") ||
        name.startsWith("~syncthing~") ||
        name.lowercase(Locale.US).endsWith(".tmp")

private fun isValidSyncSegment(segment: String): Boolean {
    if (segment.isBlank() || segment == "." || segment == "..") return false
    if (isIgnoredSyncEntryName(segment)) return false
    if (segment.contains('/') || segment.contains('\\') || segment.contains('\u0000')) return false
    if (SYNC_FORBIDDEN_CHARS.containsMatchIn(segment)) return false
    return true
}

internal fun normalizeSafeStickerPath(rawPath: String): String? {
    if (rawPath.isBlank() ||
        rawPath.startsWith("/") ||
        rawPath.endsWith("/") ||
        rawPath.contains('\\') ||
        rawPath.contains('\u0000')
    ) {
        return null
    }
    val parts = rawPath.split('/')
    if (parts.isEmpty() || parts.size > 2) return null
    if (parts.any { !isValidSyncSegment(it) }) return null
    return parts.joinToString("/")
}

private fun isEligibleRemoteSticker(meta: StickerSyncFileMeta): Boolean {
    val safePath = normalizeSafeStickerPath(meta.path) ?: return false
    if (meta.size <= 0L || meta.size > SYNC_MAX_STICKER_BYTES) return false
    val fileName = safePath.substringAfterLast('/')
    if (!fileName.contains('.')) return true
    val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").trim().lowercase(Locale.US)
    return ext in SYNC_SUPPORTED_EXTENSIONS
}

internal fun normalizeSafeStickerDir(rawDir: String): String? =
    if (isValidSyncSegment(rawDir)) rawDir else null

internal object StickerSyncBaselineCodec {
    fun encode(baseline: StickerSyncBaseline): String {
        val root = JSONObject()
        root.put("bridgeKey", baseline.bridgeKey)
        val filesObj = JSONObject()
        baseline.files.toSortedMap().forEach { (relPath, meta) ->
            val obj = JSONObject()
            obj.put("sha256", meta.sha256)
            obj.put("size", meta.size)
            obj.put("mtime", meta.mtime)
            filesObj.put(relPath, obj)
        }
        root.put("files", filesObj)
        val dirsArr = JSONArray()
        baseline.dirs.distinct().sorted().forEach { dirsArr.put(it) }
        root.put("dirs", dirsArr)
        return root.toString()
    }

    fun decode(raw: String, expectedBridgeKey: String): StickerSyncBaseline {
        if (raw.isBlank()) return StickerSyncBaseline(bridgeKey = expectedBridgeKey)
        return runCatching {
            val root = JSONObject(raw)
            val storedKey = root.optString("bridgeKey", "")
            if (storedKey != expectedBridgeKey) {
                return StickerSyncBaseline(bridgeKey = expectedBridgeKey)
            }
            val filesObj = root.optJSONObject("files")
            val files = LinkedHashMap<String, StickerSyncBaselineFile>()
            if (filesObj != null) {
                val keys = filesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val safePath = normalizeSafeStickerPath(key) ?: continue
                    val entry = filesObj.optJSONObject(key) ?: continue
                    val sha = entry.optString("sha256", "").trim()
                    if (sha.isEmpty()) continue
                    files[safePath] = StickerSyncBaselineFile(
                        sha256 = sha,
                        size = entry.optLong("size", 0L),
                        mtime = entry.optLong("mtime", 0L),
                    )
                }
            }
            val dirsArr = root.optJSONArray("dirs")
            val dirs = buildList {
                if (dirsArr != null) {
                    for (i in 0 until dirsArr.length()) {
                        val safeDir = normalizeSafeStickerDir(dirsArr.optString(i, "")) ?: continue
                        if (!contains(safeDir)) add(safeDir)
                    }
                }
            }
            StickerSyncBaseline(
                bridgeKey = expectedBridgeKey,
                files = files,
                dirs = dirs,
            )
        }.getOrElse { StickerSyncBaseline(bridgeKey = expectedBridgeKey) }
    }
}

internal fun planStickerSync(
    localFiles: List<StickerSyncFileMeta>,
    localDirs: List<String>,
    remoteFiles: List<StickerSyncFileMeta>,
    remoteDirs: List<String>,
    baseline: StickerSyncBaseline,
): StickerSyncPlan {
    val localMap = localFiles.associateBy { it.path }
    val remoteMap = remoteFiles.associateBy { it.path }
    val baseFiles = baseline.files
    val allPaths = (localMap.keys + remoteMap.keys + baseFiles.keys).toSortedSet()

    val uploadFiles = mutableListOf<StickerSyncFileMeta>()
    val downloadFiles = mutableListOf<StickerSyncFileMeta>()
    val deleteLocalFiles = mutableListOf<String>()
    val deleteRemoteFiles = mutableListOf<String>()
    val survivingDirs = HashSet<String>()

    fun recordParent(relPath: String) {
        val idx = relPath.indexOf('/')
        if (idx > 0) survivingDirs.add(relPath.substring(0, idx))
    }

    for (relPath in allPaths) {
        val l = localMap[relPath]
        val r = remoteMap[relPath]
        val b = baseFiles[relPath]

        when {
            l != null && r != null -> {
                recordParent(relPath)
                if (l.sha256 == r.sha256) continue
                val localMatchesBase = b != null && l.sha256 == b.sha256
                val remoteMatchesBase = b != null && r.sha256 == b.sha256
                when {
                    localMatchesBase && !remoteMatchesBase -> downloadFiles.add(r)
                    !localMatchesBase && remoteMatchesBase -> uploadFiles.add(l)
                    l.mtime >= r.mtime -> uploadFiles.add(l)
                    else -> downloadFiles.add(r)
                }
            }
            l != null && r == null -> {
                if (b != null && l.sha256 == b.sha256) {
                    deleteLocalFiles.add(relPath)
                } else {
                    uploadFiles.add(l)
                    recordParent(relPath)
                }
            }
            l == null && r != null -> {
                if (b != null && r.sha256 == b.sha256) {
                    deleteRemoteFiles.add(relPath)
                } else {
                    downloadFiles.add(r)
                    recordParent(relPath)
                }
            }
        }
    }

    val localDirSet = localDirs.toSet()
    val remoteDirSet = remoteDirs.toSet()
    val baseDirSet = baseline.dirs.toSet()
    val allDirs = (localDirSet + remoteDirSet + baseDirSet).toSortedSet()

    val createLocalDirs = mutableListOf<String>()
    val createRemoteDirs = mutableListOf<String>()
    val deleteLocalDirs = mutableListOf<String>()
    val deleteRemoteDirs = mutableListOf<String>()

    for (dir in allDirs) {
        val hasLocal = dir in localDirSet
        val hasRemote = dir in remoteDirSet
        val inBase = dir in baseDirSet
        val hasFiles = dir in survivingDirs
        if (hasLocal && !hasRemote) {
            if (inBase && !hasFiles) deleteLocalDirs.add(dir) else createRemoteDirs.add(dir)
        } else if (!hasLocal && hasRemote) {
            if (inBase && !hasFiles) deleteRemoteDirs.add(dir) else createLocalDirs.add(dir)
        }
    }

    return StickerSyncPlan(
        createLocalDirs = createLocalDirs,
        createRemoteDirs = createRemoteDirs,
        uploadFiles = uploadFiles,
        downloadFiles = downloadFiles,
        deleteLocalFiles = deleteLocalFiles,
        deleteRemoteFiles = deleteRemoteFiles,
        deleteLocalDirs = deleteLocalDirs,
        deleteRemoteDirs = deleteRemoteDirs,
    )
}

internal object LocalStickerScanner {
    fun scan(
        rootDir: File,
        baselineFiles: Map<String, StickerSyncBaselineFile> = emptyMap(),
    ): Pair<List<StickerSyncFileMeta>, List<String>> {
        if (!rootDir.exists() || !rootDir.isDirectory) {
            return emptyList<StickerSyncFileMeta>() to emptyList()
        }
        val files = mutableListOf<StickerSyncFileMeta>()
        val dirs = mutableListOf<String>()

        val children = rootDir.listFiles()?.toList().orEmpty()
        for (entry in children) {
            if (isIgnoredSyncEntryName(entry.name) || !isValidSyncSegment(entry.name)) continue
            if (entry.isDirectory) {
                dirs.add(entry.name)
                val subChildren = entry.listFiles()?.toList().orEmpty()
                for (sub in subChildren) {
                    if (!sub.isFile || isIgnoredSyncEntryName(sub.name) || !isValidSyncSegment(sub.name)) continue
                    val size = sub.length()
                    if (size <= 0L || size > SYNC_MAX_STICKER_BYTES) continue
                    if (!isStickerFile(sub)) continue
                    val relPath = "${entry.name}/${sub.name}"
                    val mtime = sub.lastModified()
                    val cached = baselineFiles[relPath]
                    val sha = if (cached != null && cached.size == size && cached.mtime == mtime) {
                        cached.sha256
                    } else {
                        computeSha256(sub)
                    }
                    files.add(StickerSyncFileMeta(relPath, sha, size, mtime))
                }
            } else if (entry.isFile) {
                val size = entry.length()
                if (size <= 0L || size > SYNC_MAX_STICKER_BYTES) continue
                if (!isStickerFile(entry)) continue
                val relPath = entry.name
                val mtime = entry.lastModified()
                val cached = baselineFiles[relPath]
                val sha = if (cached != null && cached.size == size && cached.mtime == mtime) {
                    cached.sha256
                } else {
                    computeSha256(entry)
                }
                files.add(StickerSyncFileMeta(relPath, sha, size, mtime))
            }
        }

        files.sortBy { it.path }
        dirs.sort()
        return files to dirs
    }

    private fun isStickerFile(file: File): Boolean {
        val ext = file.name.substringAfterLast('.', missingDelimiterValue = "").trim().lowercase(Locale.US)
        if (ext in SYNC_SUPPORTED_EXTENSIONS) return true
        if (!file.name.contains('.')) {
            val head = runCatching {
                FileInputStream(file).use { input ->
                    val buf = ByteArray(12)
                    val n = input.read(buf)
                    if (n <= 0) null else buf.copyOf(n)
                }
            }.getOrNull()
            return head != null && hasImageMagic(head)
        }
        return false
    }

    internal fun hasImageMagic(bytes: ByteArray): Boolean {
        if (bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) return true
        if (bytes.size >= 6 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte()
        ) return true
        if (bytes.size >= 12 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) return true
        if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) return true
        return false
    }

    internal fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (n > 0) digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun sha256Bytes(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

class StickerSyncCoordinator(
    private val rootDir: File,
    private val baselineFile: File,
) {
    private val mutex = Mutex()

    suspend fun syncOnce(
        bridgeUrl: String,
        transport: StickerSyncTransport,
    ): StickerSyncResult = mutex.withLock {
        val bridgeKey = normalizeBridgeSyncKey(bridgeUrl)
        if (bridgeKey.isEmpty()) {
            return StickerSyncResult(ok = false, error = "Bridge 地址为空")
        }

        val baseline = readBaseline(bridgeKey)
        rootDir.mkdirs()
        val (localFiles, localDirs) = LocalStickerScanner.scan(rootDir, baseline.files)
        val remote = transport.fetchManifest().getOrElse { err ->
            return StickerSyncResult(ok = false, error = err.message ?: "获取远端表情清单失败")
        }

        val safeRemoteFiles = remote.files.filter(::isEligibleRemoteSticker)
        val safeRemoteDirs = remote.dirs.mapNotNull(::normalizeSafeStickerDir)
        val plan = planStickerSync(localFiles, localDirs, safeRemoteFiles, safeRemoteDirs, baseline)

        val nextFiles = LinkedHashMap(baseline.files)
        val nextDirs = LinkedHashSet(baseline.dirs)

        val localMap = localFiles.associateBy { it.path }
        val remoteMap = safeRemoteFiles.associateBy { it.path }
        val localDirSet = localDirs.toSet()
        val remoteDirSet = safeRemoteDirs.toSet()
        // Prune tombstones for entries already gone from both sides so re-adding them later is not treated as a deletion.
        nextFiles.keys.removeAll { it !in localMap && it !in remoteMap }
        nextDirs.removeAll { it !in localDirSet && it !in remoteDirSet }
        for ((path, l) in localMap) {
            val r = remoteMap[path]
            if (r != null && l.sha256 == r.sha256) {
                nextFiles[path] = StickerSyncBaselineFile(l.sha256, l.size, l.mtime)
            }
        }
        for (dir in safeRemoteDirs) {
            if (dir in localDirSet) nextDirs.add(dir)
        }

        for (dir in plan.createLocalDirs) {
            val safeDir = normalizeSafeStickerDir(dir) ?: continue
            File(rootDir, safeDir).mkdirs()
            nextDirs.add(safeDir)
        }

        if (plan.createRemoteDirs.isNotEmpty()) {
            transport.createDirs(plan.createRemoteDirs).onFailure { err ->
                writeBaseline(StickerSyncBaseline(bridgeKey, nextFiles, nextDirs.sorted()))
                return StickerSyncResult(ok = false, error = err.message ?: "创建远端目录失败")
            }
            nextDirs.addAll(plan.createRemoteDirs)
        }

        val needTransfer = plan.uploadFiles.isNotEmpty() || plan.downloadFiles.isNotEmpty()
        val token = if (needTransfer) {
            transport.requestToken().getOrElse { err ->
                writeBaseline(StickerSyncBaseline(bridgeKey, nextFiles, nextDirs.sorted()))
                return StickerSyncResult(ok = false, error = err.message ?: "获取同步凭证失败")
            }
        } else {
            ""
        }

        var uploaded = 0
        var downloaded = 0
        var deletedLocal = 0
        var deletedRemote = 0
        var firstError: String? = null
        val stateLock = Any()
        val semaphore = Semaphore(4)

        coroutineScope {
            plan.uploadFiles.map { meta ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val safePath = normalizeSafeStickerPath(meta.path) ?: return@withPermit
                        val file = File(rootDir, safePath)
                        val bytes = runCatching { file.readBytes() }.getOrElse { err ->
                            synchronized(stateLock) {
                                if (firstError == null) firstError = err.message ?: "读取本地表情失败"
                            }
                            return@withPermit
                        }
                        transport.uploadFile(token, safePath, bytes, meta.mtime).onSuccess {
                            synchronized(stateLock) {
                                nextFiles[safePath] = StickerSyncBaselineFile(meta.sha256, meta.size, meta.mtime)
                                uploaded += 1
                            }
                        }.onFailure { err ->
                            synchronized(stateLock) {
                                if (firstError == null) firstError = err.message ?: "上传表情失败"
                            }
                        }
                    }
                }
            }.awaitAll()

            plan.downloadFiles.map { meta ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val safePath = normalizeSafeStickerPath(meta.path) ?: return@withPermit
                        val payload = transport.downloadFile(token, safePath).getOrElse { err ->
                            synchronized(stateLock) {
                                if (firstError == null) firstError = err.message ?: "下载表情失败"
                            }
                            return@withPermit
                        }
                        runCatching {
                            val targetFile = File(rootDir, safePath)
                            if (payload.bytes.isEmpty() || payload.bytes.size.toLong() > SYNC_MAX_STICKER_BYTES) {
                                return@runCatching
                            }
                            if (!targetFile.name.contains('.') && !LocalStickerScanner.hasImageMagic(payload.bytes)) {
                                return@runCatching
                            }
                            val parentDir = targetFile.parentFile ?: rootDir
                            parentDir.mkdirs()
                            val tmpFile = File(parentDir, ".sticker_sync_${UUID.randomUUID().toString().take(8)}.tmp")
                            try {
                                FileOutputStream(tmpFile).use { out ->
                                    out.write(payload.bytes)
                                    out.fd.sync()
                                }
                                val mtimeMs = payload.mtime?.takeIf { it > 0L } ?: meta.mtime
                                if (mtimeMs > 0L) {
                                    tmpFile.setLastModified(mtimeMs)
                                }
                                if (!tmpFile.renameTo(targetFile)) {
                                    tmpFile.copyTo(targetFile, overwrite = true)
                                    tmpFile.delete()
                                    if (mtimeMs > 0L) targetFile.setLastModified(mtimeMs)
                                }
                            } catch (t: Throwable) {
                                tmpFile.delete()
                                throw t
                            }
                            val sha = LocalStickerScanner.sha256Bytes(payload.bytes)
                            synchronized(stateLock) {
                                nextFiles[safePath] = StickerSyncBaselineFile(
                                    sha256 = sha,
                                    size = targetFile.length(),
                                    mtime = targetFile.lastModified(),
                                )
                                downloaded += 1
                            }
                        }.onFailure { err ->
                            synchronized(stateLock) {
                                if (firstError == null) firstError = err.message ?: "写入表情失败"
                            }
                        }
                    }
                }
            }.awaitAll()
        }

        for (relPath in plan.deleteLocalFiles) {
            val safePath = normalizeSafeStickerPath(relPath) ?: continue
            val target = File(rootDir, safePath)
            if (!target.exists() || target.delete()) {
                nextFiles.remove(safePath)
                deletedLocal += 1
            } else if (firstError == null) {
                firstError = "删除本地表情失败: $safePath"
            }
        }

        if (plan.deleteRemoteFiles.isNotEmpty() || plan.deleteRemoteDirs.isNotEmpty()) {
            transport.deleteEntries(plan.deleteRemoteFiles, plan.deleteRemoteDirs).onSuccess {
                for (relPath in plan.deleteRemoteFiles) {
                    nextFiles.remove(relPath)
                    deletedRemote += 1
                }
                for (dir in plan.deleteRemoteDirs) {
                    nextDirs.remove(dir)
                }
            }.onFailure { err ->
                if (firstError == null) firstError = err.message ?: "删除远端表情失败"
            }
        }

        for (dir in plan.deleteLocalDirs) {
            val safeDir = normalizeSafeStickerDir(dir) ?: continue
            val targetDir = File(rootDir, safeDir)
            if (!targetDir.exists()) {
                nextDirs.remove(safeDir)
                continue
            }
            val remaining = targetDir.listFiles()?.filter { !isIgnoredSyncEntryName(it.name) }.orEmpty()
            if (remaining.isEmpty() && targetDir.deleteRecursively()) {
                nextDirs.remove(safeDir)
            }
        }

        writeBaseline(StickerSyncBaseline(bridgeKey, nextFiles, nextDirs.sorted()))

        return StickerSyncResult(
            ok = firstError == null,
            uploaded = uploaded,
            downloaded = downloaded,
            deletedLocal = deletedLocal,
            deletedRemote = deletedRemote,
            error = firstError,
        )
    }

    private fun readBaseline(bridgeKey: String): StickerSyncBaseline {
        if (!baselineFile.exists() || !baselineFile.isFile) {
            return StickerSyncBaseline(bridgeKey = bridgeKey)
        }
        val raw = runCatching { baselineFile.readText(Charsets.UTF_8) }.getOrDefault("")
        return StickerSyncBaselineCodec.decode(raw, bridgeKey)
    }

    private fun writeBaseline(baseline: StickerSyncBaseline) {
        baselineFile.parentFile?.mkdirs()
        val tmp = File(baselineFile.parentFile, "${baselineFile.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(StickerSyncBaselineCodec.encode(baseline).toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            if (!tmp.renameTo(baselineFile)) {
                tmp.copyTo(baselineFile, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }
}
