// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.protocol.MediaContentHashCache
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.Proxy
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException
import javax.swing.SwingUtilities
import kotlin.math.abs

internal class SingleFlightDownloadCoordinator(
    private val scope: CoroutineScope,
) {
    private data class Entry(
        val deferred: CompletableDeferred<Result<File>> = CompletableDeferred(),
        val listeners: CopyOnWriteArrayList<(Float) -> Unit> = CopyOnWriteArrayList(),
    )

    private val inFlight = ConcurrentHashMap<String, Entry>()

    suspend fun run(
        key: String,
        onProgress: ((Float) -> Unit)? = null,
        block: suspend (listeners: CopyOnWriteArrayList<(Float) -> Unit>) -> Result<File>,
    ): Result<File> {
        if (!scope.isActive) {
            return Result.failure(CancellationException("缓存管理器已关闭"))
        }
        val created = Entry()
        val existing = inFlight.putIfAbsent(key, created)
        val active = existing ?: created
        if (onProgress != null) {
            active.listeners.add(onProgress)
        }

        if (existing == null) {
            val job = scope.launch {
                var result: Result<File> = Result.failure(IOException("下载被取消"))
                try {
                    result = block(created.listeners)
                } catch (t: Throwable) {
                    result = Result.failure(t)
                } finally {
                    inFlight.remove(key, created)
                    created.listeners.clear()
                    created.deferred.complete(result)
                }
            }
            job.invokeOnCompletion { cause ->
                if (!created.deferred.isCompleted) {
                    inFlight.remove(key, created)
                    created.listeners.clear()
                    created.deferred.complete(Result.failure(cause ?: CancellationException("下载被取消")))
                }
            }
        }

        return try {
            active.deferred.await()
        } finally {
            if (onProgress != null) {
                active.listeners.remove(onProgress)
            }
        }
    }
}

class MediaCacheManager(
    private val cacheRootDir: File,
    private val store: LocalCacheStore,
    private val onClearExternalImageCache: () -> Unit = {},
    mediaRootDirOverride: File? = null,
    onCacheKeysInvalidated: ((Set<String>) -> Unit)? = null,
) {
    val mediaRootDir: File = mediaRootDirOverride ?: File(cacheRootDir, "media_cache")

    private data class VerifiedFileMeta(
        val file: File,
        val sizeBytes: Long,
        val verifiedAtMs: Long,
    )

    private val httpClientInitialized = AtomicBoolean(false)

    private val defaultHttpClient: OkHttpClient by lazy {
        httpClientInitialized.set(true)
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 12
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val localHttpClient: OkHttpClient by lazy {
        defaultHttpClient.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .build()
    }

    private val indexLock = Any()
    private val nonImageMessageToCacheKeys = HashMap<Pair<Long, String>, Any>(64)
    private val localPathRefCounts = HashMap<String, Int>(64)
    private val memoryIndex = object : LinkedHashMap<String, MediaCacheEntry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaCacheEntry>?): Boolean {
            if (size <= MAX_MEMORY_INDEX_ENTRIES) return false
            eldest?.value?.let { evicted ->
                decrementLocalPathRefLocked(evicted.localPath)
                unindexNonImageMessageLocked(evicted)
                if (evicted.sourceUrl.isNotBlank() && urlToCacheKey[evicted.sourceUrl] == evicted.cacheKey) {
                    urlToCacheKey.remove(evicted.sourceUrl)
                }
            }
            return true
        }
    }
    private val urlToCacheKey = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > MAX_URL_INDEX_ENTRIES
    }
    private val verifiedFiles = ConcurrentHashMap<String, VerifiedFileMeta>()
    private val avatarWriteLocks = Array(AVATAR_WRITE_LOCK_STRIPES) { Any() }
    private val inFlightNtRefreshes = ConcurrentHashMap<String, CompletableDeferred<String?>>()
    private val resolvedNtUrlCache = ConcurrentHashMap<String, Pair<String, Long>>()
    private val activeProgress = ConcurrentHashMap<String, Float>()
    private val progressBus = MutableSharedFlow<Pair<String, Float?>>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    @Volatile
    var ntPicUrlRefresher: (suspend (fileId: String, appid: String) -> String?)? = null

    @Volatile
    var onMediaUrlRefreshed: ((roomId: Long, messageId: String, oldUrl: String, newUrl: String) -> Unit)? = null

    @Volatile
    var onCacheKeysInvalidated: ((Set<String>) -> Unit)? = onCacheKeysInvalidated

    internal var fileMoverForTest: ((sourceFile: File, targetFile: File, catDir: File, keepSource: Boolean) -> Boolean)? = null

    internal var isUiThreadProvider: () -> Boolean = {
        runCatching { SwingUtilities.isEventDispatchThread() }.getOrDefault(false)
    }

    private fun notifyCacheKeysInvalidated(keys: Set<String>) {
        if (keys.isEmpty()) return
        runCatching { onCacheKeysInvalidated?.invoke(keys) }
    }

    @Volatile
    private var initialWarmDone = false
    private val removedBeforeWarm = ConcurrentHashMap.newKeySet<String>()
    private val pendingDeletedKeys = HashMap<String, Long>()
    private var deleteTokenSeq = 0L
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadCoordinator = SingleFlightDownloadCoordinator(bgScope)

    init {
        bgScope.launch { warmRecentIndex() }
    }

    private fun isNonImageMessageEntry(entry: MediaCacheEntry): Boolean =
        entry.roomId != 0L && entry.messageId.isNotBlank() && entry.category in NON_IMAGE_MESSAGE_CATEGORIES

    private fun indexNonImageMessageLocked(entry: MediaCacheEntry) {
        if (!isNonImageMessageEntry(entry)) return
        val msgKey = entry.roomId to entry.messageId
        when (val existing = nonImageMessageToCacheKeys[msgKey]) {
            null -> nonImageMessageToCacheKeys[msgKey] = entry.cacheKey
            is String -> if (existing != entry.cacheKey) {
                nonImageMessageToCacheKeys[msgKey] = LinkedHashSet<String>(4).apply {
                    add(existing)
                    add(entry.cacheKey)
                }
            }
            is MutableSet<*> -> @Suppress("UNCHECKED_CAST") (existing as MutableSet<String>).add(entry.cacheKey)
        }
    }

    private fun unindexNonImageMessageLocked(entry: MediaCacheEntry) {
        if (!isNonImageMessageEntry(entry)) return
        val msgKey = entry.roomId to entry.messageId
        val existing = nonImageMessageToCacheKeys[msgKey] ?: return
        when (existing) {
            is String -> if (existing == entry.cacheKey) {
                nonImageMessageToCacheKeys.remove(msgKey)
            }
            is MutableSet<*> -> {
                @Suppress("UNCHECKED_CAST")
                val set = existing as MutableSet<String>
                set.remove(entry.cacheKey)
                if (set.isEmpty()) {
                    nonImageMessageToCacheKeys.remove(msgKey)
                } else if (set.size == 1) {
                    nonImageMessageToCacheKeys[msgKey] = set.first()
                }
            }
        }
    }

    private fun incrementLocalPathRefLocked(localPath: String) {
        if (localPath.isBlank()) return
        localPathRefCounts[localPath] = (localPathRefCounts[localPath] ?: 0) + 1
    }

    private fun decrementLocalPathRefLocked(localPath: String) {
        if (localPath.isBlank()) return
        val next = (localPathRefCounts[localPath] ?: 0) - 1
        if (next <= 0) {
            localPathRefCounts.remove(localPath)
        } else {
            localPathRefCounts[localPath] = next
        }
    }

    private fun trimLruMapsLocked(maxEntries: Int) {
        val safeMax = maxEntries.coerceAtLeast(0)
        if (memoryIndex.size > safeMax) {
            val it = memoryIndex.entries.iterator()
            while (memoryIndex.size > safeMax && it.hasNext()) {
                val evicted = it.next().value
                it.remove()
                decrementLocalPathRefLocked(evicted.localPath)
                unindexNonImageMessageLocked(evicted)
                if (evicted.sourceUrl.isNotBlank() && urlToCacheKey[evicted.sourceUrl] == evicted.cacheKey) {
                    urlToCacheKey.remove(evicted.sourceUrl)
                }
            }
        }
        if (urlToCacheKey.size > safeMax) {
            val it = urlToCacheKey.entries.iterator()
            while (urlToCacheKey.size > safeMax && it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }

    fun trimTransientCaches(aggressive: Boolean = false) {
        val now = System.currentTimeMillis()
        synchronized(indexLock) {
            trimLruMapsLocked(if (aggressive) AGGRESSIVE_MEMORY_INDEX_ENTRIES else MODERATE_MEMORY_INDEX_ENTRIES)
        }
        if (aggressive) {
            verifiedFiles.clear()
            resolvedNtUrlCache.clear()
        } else {
            val verifiedCutoff = now - VERIFIED_FILE_TTL_MS
            verifiedFiles.entries.removeIf { it.value.verifiedAtMs < verifiedCutoff }
            if (verifiedFiles.size > MODERATE_VERIFIED_FILE_CACHE_ENTRIES) {
                verifiedFiles.clear()
            }
            val ntCutoff = now - NT_URL_CACHE_TTL_MS
            resolvedNtUrlCache.entries.removeIf { it.value.second < ntCutoff }
        }
        if (httpClientInitialized.get()) {
            runCatching { defaultHttpClient.connectionPool.evictAll() }
        }
    }

    fun close() {
        runCatching { store.flushPendingMediaTouches() }
        bgScope.cancel()
        synchronized(indexLock) {
            memoryIndex.clear()
            urlToCacheKey.clear()
            nonImageMessageToCacheKeys.clear()
            localPathRefCounts.clear()
            pendingDeletedKeys.clear()
        }
        verifiedFiles.clear()
        resolvedNtUrlCache.clear()
        if (httpClientInitialized.get()) {
            runCatching { defaultHttpClient.dispatcher.cancelAll() }
            runCatching { defaultHttpClient.connectionPool.evictAll() }
            runCatching { defaultHttpClient.dispatcher.executorService.shutdown() }
        }
        ntPicUrlRefresher = null
        onMediaUrlRefreshed = null
        onCacheKeysInvalidated = null
    }

    private fun warmRecentIndex() {
        if (initialWarmDone) return
        val recent = runCatching { store.listRecentMediaEntries(INITIAL_WARM_INDEX_ENTRIES) }.getOrDefault(emptyList())
        synchronized(indexLock) {
            if (!initialWarmDone) {
                // Insert oldest-first so the most recently accessed entries sit at the MRU tail.
                for (i in recent.lastIndex downTo 0) {
                    val entry = recent[i]
                    if (entry.cacheKey in removedBeforeWarm ||
                        entry.cacheKey in pendingDeletedKeys ||
                        memoryIndex.containsKey(entry.cacheKey)
                    ) {
                        continue
                    }
                    trackMemoryEntryLocked(entry)
                }
                removedBeforeWarm.clear()
                initialWarmDone = true
            }
        }
    }

    private fun trackMemoryEntryLocked(entry: MediaCacheEntry) {
        pendingDeletedKeys.remove(entry.cacheKey)
        val cleanUrl = sanitizeSourceUrl(entry.sourceUrl)
        val tracked = if (cleanUrl == entry.sourceUrl) entry else entry.copy(sourceUrl = cleanUrl)
        val previous = memoryIndex.put(tracked.cacheKey, tracked)
        if (previous != null) {
            if (previous.localPath != tracked.localPath) {
                decrementLocalPathRefLocked(previous.localPath)
                incrementLocalPathRefLocked(tracked.localPath)
            }
            if (previous.sourceUrl.isNotBlank() && previous.sourceUrl != cleanUrl) {
                if (urlToCacheKey[previous.sourceUrl] == tracked.cacheKey) {
                    urlToCacheKey.remove(previous.sourceUrl)
                }
            }
            if (previous.roomId != tracked.roomId ||
                previous.messageId != tracked.messageId ||
                previous.category != tracked.category
            ) {
                unindexNonImageMessageLocked(previous)
            }
        } else {
            incrementLocalPathRefLocked(tracked.localPath)
        }
        indexNonImageMessageLocked(tracked)
        if (cleanUrl.isNotBlank()) {
            if (!isDerivedPreviewCacheKey(tracked.cacheKey) || !urlToCacheKey.containsKey(cleanUrl)) {
                urlToCacheKey[cleanUrl] = tracked.cacheKey
            }
        }
    }

    private fun trackMemoryEntry(entry: MediaCacheEntry) {
        synchronized(indexLock) {
            if (!initialWarmDone) {
                removedBeforeWarm.remove(entry.cacheKey)
            }
            trackMemoryEntryLocked(entry)
        }
    }

    private fun untrackMemoryEntryLocked(cacheKey: String) {
        if (!initialWarmDone) {
            removedBeforeWarm.add(cacheKey)
        }
        val removed = memoryIndex.remove(cacheKey)
        if (removed != null) {
            decrementLocalPathRefLocked(removed.localPath)
            unindexNonImageMessageLocked(removed)
            if (removed.sourceUrl.isNotBlank() && urlToCacheKey[removed.sourceUrl] == cacheKey) {
                urlToCacheKey.remove(removed.sourceUrl)
            }
        }
    }

    private fun untrackMemoryEntry(cacheKey: String) {
        synchronized(indexLock) {
            untrackMemoryEntryLocked(cacheKey)
        }
    }

    private fun markPendingDelete(cacheKey: String): Long = synchronized(indexLock) {
        val token = ++deleteTokenSeq
        pendingDeletedKeys[cacheKey] = token
        untrackMemoryEntryLocked(cacheKey)
        token
    }

    private fun clearPendingDelete(cacheKey: String, token: Long) {
        synchronized(indexLock) {
            if (pendingDeletedKeys[cacheKey] == token) {
                pendingDeletedKeys.remove(cacheKey)
            }
        }
    }

    private fun peekMemoryByKey(cacheKey: String): MediaCacheEntry? = synchronized(indexLock) {
        if (cacheKey in pendingDeletedKeys) null else memoryIndex[cacheKey]
    }

    private fun peekMemoryByUrl(url: String, excludeDerived: Boolean = false): MediaCacheEntry? = synchronized(indexLock) {
        val key = urlToCacheKey[url] ?: return null
        if (key in pendingDeletedKeys) return null
        val entry = memoryIndex[key] ?: return null
        if (excludeDerived && isDerivedPreviewCacheKey(entry.cacheKey)) null else entry
    }

    private fun lookupByKey(
        cacheKey: String,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): MediaCacheEntry? {
        if (cacheKey.isBlank()) return null
        val memHit = synchronized(indexLock) {
            if (cacheKey in pendingDeletedKeys) return null
            memoryIndex[cacheKey]
        }
        if (memHit != null) return memHit
        if (!allowDbLookup) return null
        val fromDb = store.getMediaEntry(cacheKey) ?: return null
        synchronized(indexLock) {
            if (cacheKey in pendingDeletedKeys) return null
            memoryIndex[cacheKey]?.let { return it }
            if (!initialWarmDone) {
                removedBeforeWarm.remove(fromDb.cacheKey)
            }
            trackMemoryEntryLocked(fromDb)
        }
        return fromDb
    }

    private fun lookupByUrl(
        url: String,
        excludeDerived: Boolean = false,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): MediaCacheEntry? {
        if (url.isBlank() || isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) return null
        peekMemoryByUrl(url, excludeDerived = excludeDerived)?.let { return it }
        if (!allowDbLookup) return null
        val fromDb = if (excludeDerived) {
            store.getNonDerivedMediaEntryByUrl(url)
        } else {
            store.getMediaEntryByUrl(url)
        } ?: return null
        synchronized(indexLock) {
            if (fromDb.cacheKey in pendingDeletedKeys) return null
            memoryIndex[fromDb.cacheKey]?.let { return it }
            if (!initialWarmDone) {
                removedBeforeWarm.remove(fromDb.cacheKey)
            }
            trackMemoryEntryLocked(fromDb)
        }
        return fromDb
    }

    internal fun memoryIndexSizeForTest(): Int = synchronized(indexLock) { memoryIndex.size }

    internal fun urlIndexSizeForTest(): Int = synchronized(indexLock) { urlToCacheKey.size }

    internal fun nonImageMessageIndexSizeForTest(): Int = synchronized(indexLock) { nonImageMessageToCacheKeys.size }

    internal fun localPathRefCountForTest(localPath: String): Int = synchronized(indexLock) { localPathRefCounts[localPath] ?: 0 }

    internal fun maxMemoryIndexEntriesForTest(): Int = MAX_MEMORY_INDEX_ENTRIES

    private fun recordVerifiedFile(localPath: String, file: File, sizeBytes: Long, nowMs: Long = System.currentTimeMillis()) {
        if (sizeBytes <= 0L) {
            verifiedFiles.remove(localPath)
            return
        }
        if (verifiedFiles.size >= MAX_VERIFIED_FILE_CACHE_ENTRIES) {
            val cutoff = nowMs - VERIFIED_FILE_TTL_MS
            verifiedFiles.entries.removeIf { it.value.verifiedAtMs < cutoff }
            if (verifiedFiles.size >= MAX_VERIFIED_FILE_CACHE_ENTRIES) {
                verifiedFiles.clear()
            }
        }
        verifiedFiles[localPath] = VerifiedFileMeta(file = file, sizeBytes = sizeBytes, verifiedAtMs = nowMs)
    }

    private fun readRegularFileSize(file: File): Long {
        val attrs = runCatching {
            Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        }.getOrNull() ?: return -1L
        return if (attrs.isRegularFile) attrs.size() else -1L
    }

    fun resolveLocalFile(localPath: String): File = File(mediaRootDir, localPath)

    fun getCachedFile(
        cacheKey: String,
        touchAccess: Boolean = true,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): File? {
        val entry = lookupByKey(cacheKey, allowDbLookup = allowDbLookup) ?: return null
        val now = System.currentTimeMillis()
        val cachedMeta = verifiedFiles[entry.localPath]
        val fastPathFile = if (cachedMeta != null && now - cachedMeta.verifiedAtMs < VERIFIED_FILE_TTL_MS) {
            val sizeMatchesMeta = entry.sizeBytes <= 0L || cachedMeta.sizeBytes == entry.sizeBytes
            if (sizeMatchesMeta) {
                if (isUiThreadProvider()) {
                    cachedMeta.file
                } else {
                    val diskLen = cachedMeta.file.length()
                    if (diskLen > 0L && diskLen == cachedMeta.sizeBytes) {
                        cachedMeta.file
                    } else {
                        null
                    }
                }
            } else {
                null
            }
        } else {
            null
        }
        val file = if (fastPathFile != null) {
            fastPathFile
        } else {
            val resolved = resolveLocalFile(entry.localPath)
            val size = readRegularFileSize(resolved)
            if (size <= 0L) {
                verifiedFiles.remove(entry.localPath)
                val deleteToken = markPendingDelete(cacheKey)
                notifyCacheKeysInvalidated(setOf(cacheKey))
                val performMissingCleanup = {
                    try {
                        store.deleteMediaEntries(listOf(cacheKey))
                    } finally {
                        clearPendingDelete(cacheKey, deleteToken)
                    }
                }
                if (isUiThreadProvider()) {
                    bgScope.launch { performMissingCleanup() }
                } else {
                    performMissingCleanup()
                }
                return null
            }
            if (entry.sizeBytes > 0L && size != entry.sizeBytes) {
                verifiedFiles.remove(entry.localPath)
                val deleteToken = markPendingDelete(cacheKey)
                notifyCacheKeysInvalidated(setOf(cacheKey))
                invalidateDerivedThumbnailIfBaseKey(cacheKey, allowDbCheck = !isUiThreadProvider())
                val performMismatchCleanup = {
                    try {
                        store.deleteMediaEntries(listOf(cacheKey))
                        val referencedByValid = hasValidLocalPathReference(
                            localPath = entry.localPath,
                            actualFileSize = size,
                            excludingCacheKey = cacheKey,
                        )
                        if (!referencedByValid) {
                            verifiedFiles.remove(entry.localPath)
                            runCatching { resolved.delete() }
                        } else {
                            recordVerifiedFile(entry.localPath, resolved, size, now)
                        }
                    } finally {
                        clearPendingDelete(cacheKey, deleteToken)
                    }
                }
                if (isUiThreadProvider()) {
                    bgScope.launch { performMismatchCleanup() }
                } else {
                    performMismatchCleanup()
                }
                return null
            }
            recordVerifiedFile(entry.localPath, resolved, size, now)
            resolved
        }
        if (touchAccess) {
            if (now - entry.lastAccessedAt > TOUCH_THROTTLE_MS) {
                val shouldPersistTouch = synchronized(indexLock) {
                    val current = memoryIndex[cacheKey]
                    if (current != null && now - current.lastAccessedAt > TOUCH_THROTTLE_MS) {
                        memoryIndex[cacheKey] = current.copy(lastAccessedAt = now)
                        true
                    } else {
                        false
                    }
                }
                if (shouldPersistTouch) {
                    bgScope.launch { store.touchMediaEntry(cacheKey, now) }
                }
            }
        }
        return file
    }

    fun getCachedFileByUrl(
        url: String,
        touchAccess: Boolean = true,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): File? {
        val entry = lookupByUrl(url, excludeDerived = false, allowDbLookup = allowDbLookup) ?: return null
        return getCachedFile(entry.cacheKey, touchAccess = touchAccess, allowDbLookup = allowDbLookup)
    }

    private fun isDerivedPreviewCacheKey(cacheKey: String): Boolean =
        cacheKey.endsWith(":thumb720") || cacheKey.endsWith(":vposter")

    private fun getCachedOriginalFileByUrl(
        url: String,
        touchAccess: Boolean = false,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): File? {
        val entry = lookupByUrl(url, excludeDerived = true, allowDbLookup = allowDbLookup) ?: return null
        return getCachedFile(entry.cacheKey, touchAccess = touchAccess, allowDbLookup = allowDbLookup)
    }

    fun getCachedOriginalFile(
        cacheKey: String?,
        url: String,
        touchAccess: Boolean = false,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): File? {
        cacheKey?.takeIf { it.isNotBlank() && !isDerivedPreviewCacheKey(it) }?.let { key ->
            getCachedFile(key, touchAccess = touchAccess, allowDbLookup = allowDbLookup)?.let { return it }
        }
        val orig = QqImageUrlPolicy.toOriginalUrl(url)
        if (orig != url) {
            getCachedOriginalFileByUrl(orig, touchAccess = touchAccess, allowDbLookup = allowDbLookup)?.let { return it }
            return null
        }
        getCachedOriginalFileByUrl(url, touchAccess = touchAccess, allowDbLookup = allowDbLookup)?.let { return it }
        return null
    }

    suspend fun getCachedFileOffMain(
        cacheKey: String,
        touchAccess: Boolean = true,
    ): File? = withContext(Dispatchers.IO) {
        getCachedFile(cacheKey, touchAccess = touchAccess, allowDbLookup = true)
    }

    suspend fun getCachedFileForMessageFileOffMain(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        resolvedUrl: String = file.url,
        touchAccess: Boolean = true,
    ): File? = withContext(Dispatchers.IO) {
        getCachedFileForMessageFile(
            roomId = roomId,
            messageId = messageId,
            file = file,
            resolvedUrl = resolvedUrl,
            touchAccess = touchAccess,
            allowDbLookup = true,
        )
    }

    fun getCachedThumbnailFile(cacheKey: String?, url: String, touchAccess: Boolean = false): File? {
        cacheKey?.takeIf { it.isNotBlank() }?.let { key ->
            getCachedFile(MediaCacheKey.thumbnailKeyFor(key), touchAccess = touchAccess)?.let { return it }
        }
        val thumb = QqImageUrlPolicy.toThumbnailUrl(url)
        if (thumb != url) {
            getCachedFileByUrl(thumb, touchAccess = touchAccess)?.let { return it }
        }
        return null
    }

    fun hasCachedOriginal(cacheKey: String?, url: String): Boolean =
        getCachedOriginalFile(cacheKey, url, touchAccess = false) != null

    fun getCachedEntryByUrl(url: String): MediaCacheEntry? {
        if (url.isBlank() || isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) return null
        val allowDb = !isUiThreadProvider()
        lookupByUrl(url, excludeDerived = false, allowDbLookup = allowDb)?.let { return it }
        val orig = QqImageUrlPolicy.toOriginalUrl(url)
        if (orig != url) {
            lookupByUrl(orig, excludeDerived = false, allowDbLookup = allowDb)?.let { return it }
        }
        return null
    }

    private fun exactMessageEntriesFor(
        roomId: Long,
        messageId: String,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): List<MediaCacheEntry> {
        if (roomId == 0L || messageId.isBlank()) return emptyList()
        val byKey = LinkedHashMap<String, MediaCacheEntry>(4)
        synchronized(indexLock) {
            when (val indexed = nonImageMessageToCacheKeys[roomId to messageId]) {
                is String -> {
                    if (indexed !in pendingDeletedKeys) {
                        memoryIndex[indexed]?.let { byKey[it.cacheKey] = it }
                    }
                }
                is Set<*> -> {
                    for (rawKey in indexed) {
                        val key = rawKey as? String ?: continue
                        if (key !in pendingDeletedKeys) {
                            memoryIndex[key]?.let { byKey[it.cacheKey] = it }
                        }
                    }
                }
            }
        }
        if (!allowDbLookup) {
            return byKey.values.toList()
        }
        val dbEntries = store.listMediaEntriesByMessage(roomId, messageId)
        for (entry in dbEntries) {
            if (byKey.containsKey(entry.cacheKey)) continue
            val isTombstoned = synchronized(indexLock) {
                if (entry.cacheKey in pendingDeletedKeys) {
                    true
                } else {
                    if (!memoryIndex.containsKey(entry.cacheKey)) {
                        if (!initialWarmDone) removedBeforeWarm.remove(entry.cacheKey)
                        trackMemoryEntryLocked(entry)
                    }
                    false
                }
            }
            if (!isTombstoned) {
                byKey[entry.cacheKey] = entry
            }
        }
        return byKey.values.toList()
    }

    private fun duplicateMessageEntriesFor(
        roomId: Long,
        messageId: String,
        categories: Set<MediaCacheCategory>,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): List<MediaCacheEntry> {
        if (roomId == 0L || messageId.isBlank() || categories.isEmpty()) return emptyList()
        val byKey = LinkedHashMap<String, MediaCacheEntry>(4)
        synchronized(indexLock) {
            if (categories.all { it in NON_IMAGE_MESSAGE_CATEGORIES }) {
                for ((msgKey, indexed) in nonImageMessageToCacheKeys) {
                    if (msgKey.first != roomId ||
                        msgKey.second == messageId ||
                        !MessageIdMatcher.isDuplicateMessageId(msgKey.second, messageId)
                    ) {
                        continue
                    }
                    when (indexed) {
                        is String -> {
                            if (indexed !in pendingDeletedKeys) {
                                val entry = memoryIndex[indexed]
                                if (entry != null && entry.category in categories) {
                                    byKey[entry.cacheKey] = entry
                                }
                            }
                        }
                        is Set<*> -> {
                            for (rawKey in indexed) {
                                val key = rawKey as? String ?: continue
                                if (key !in pendingDeletedKeys) {
                                    val entry = memoryIndex[key]
                                    if (entry != null && entry.category in categories) {
                                        byKey[entry.cacheKey] = entry
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                for (entry in memoryIndex.values) {
                    if (entry.roomId == roomId &&
                        entry.category in categories &&
                        entry.messageId != messageId &&
                        entry.messageId.isNotBlank() &&
                        entry.cacheKey !in pendingDeletedKeys &&
                        MessageIdMatcher.isDuplicateMessageId(entry.messageId, messageId)
                    ) {
                        byKey[entry.cacheKey] = entry
                    }
                }
            }
        }
        if (!allowDbLookup) {
            return byKey.values.toList()
        }
        val roomEntries = store.listRecentMediaEntriesByRoomAndCategories(
            roomId = roomId,
            categories = categories,
            limit = DUPLICATE_MESSAGE_FALLBACK_SCAN_LIMIT,
        )
        for (entry in roomEntries) {
            if (byKey.containsKey(entry.cacheKey)) continue
            if (entry.messageId != messageId &&
                entry.messageId.isNotBlank() &&
                MessageIdMatcher.isDuplicateMessageId(entry.messageId, messageId)
            ) {
                val tombstoned = synchronized(indexLock) { entry.cacheKey in pendingDeletedKeys }
                if (!tombstoned) {
                    byKey[entry.cacheKey] = entry
                }
            }
        }
        return byKey.values.toList()
    }

    fun getCachedFileForMessageFile(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        resolvedUrl: String = file.url,
        touchAccess: Boolean = true,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): File? {
        val primaryKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        getCachedFile(primaryKey, touchAccess = touchAccess, allowDbLookup = allowDbLookup)?.let { return it }

        val cleanResolved = resolvedUrl.trim()
        if (cleanResolved.isNotBlank() && cleanResolved != file.url) {
            val resolvedKey = MediaCacheKey.forMessageFile(roomId, messageId, file.copy(url = cleanResolved))
            if (resolvedKey != primaryKey) {
                getCachedFile(resolvedKey, touchAccess = touchAccess, allowDbLookup = allowDbLookup)?.let { cached ->
                    if (roomId != 0L && messageId.isNotBlank()) {
                        aliasCachedEntry(resolvedKey, primaryKey, roomId, messageId, cleanResolved, allowDbLookup = allowDbLookup)
                        if (file.isVideo) {
                            aliasCachedEntry(
                                MediaCacheKey.videoPosterKeyFor(resolvedKey),
                                MediaCacheKey.videoPosterKeyFor(primaryKey),
                                roomId,
                                messageId,
                                "",
                                allowDbLookup = allowDbLookup,
                            )
                        }
                    }
                    return cached
                }
            }
        }

        if (cleanResolved.startsWith("http://", ignoreCase = true) ||
            cleanResolved.startsWith("https://", ignoreCase = true)
        ) {
            getCachedOriginalFileByUrl(cleanResolved, touchAccess = touchAccess, allowDbLookup = allowDbLookup)?.let { return it }
        }
        if (file.url.isNotBlank() &&
            file.url != cleanResolved &&
            (file.url.startsWith("http://", ignoreCase = true) || file.url.startsWith("https://", ignoreCase = true))
        ) {
            getCachedOriginalFileByUrl(file.url, touchAccess = touchAccess, allowDbLookup = allowDbLookup)?.let { return it }
        }

        if (roomId == 0L || messageId.isBlank() || file.isImage) return null
        val matched = MediaCacheKey.selectMatchingMessageMediaEntry(
            entries = exactMessageEntriesFor(roomId, messageId, allowDbLookup = allowDbLookup),
            roomId = roomId,
            messageId = messageId,
            file = file,
        ) ?: MediaCacheKey.selectMatchingMessageMediaEntry(
            entries = duplicateMessageEntriesFor(
                roomId = roomId,
                messageId = messageId,
                categories = if (file.isVideo) VIDEO_ONLY_CATEGORIES else NON_IMAGE_MESSAGE_CATEGORIES,
                allowDbLookup = allowDbLookup,
            ),
            roomId = roomId,
            messageId = messageId,
            file = file,
        ) ?: return null
        trackMemoryEntry(matched)
        val cached = getCachedFile(matched.cacheKey, touchAccess = touchAccess, allowDbLookup = allowDbLookup) ?: return null
        if (matched.cacheKey != primaryKey) {
            val targetUrl = cleanResolved.takeIf {
                it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
            }.orEmpty()
            aliasCachedEntry(
                fromKey = matched.cacheKey,
                toKey = primaryKey,
                roomId = roomId,
                messageId = messageId,
                sourceUrl = targetUrl,
                allowDbLookup = allowDbLookup,
            )
            if (file.isVideo) {
                aliasCachedEntry(
                    fromKey = MediaCacheKey.videoPosterKeyFor(matched.cacheKey),
                    toKey = MediaCacheKey.videoPosterKeyFor(primaryKey),
                    roomId = roomId,
                    messageId = messageId,
                    sourceUrl = "",
                    allowDbLookup = allowDbLookup,
                )
            }
        }
        return cached
    }

    fun getCachedPosterForMessageVideo(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        touchAccess: Boolean = false,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): File? {
        val videoKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        val posterKey = MediaCacheKey.videoPosterKeyFor(videoKey)
        getCachedFile(posterKey, touchAccess = touchAccess, allowDbLookup = allowDbLookup)?.let { return it }
        if (roomId == 0L || messageId.isBlank() || !file.isVideo) return null
        fun findPoster(entries: List<MediaCacheEntry>): MediaCacheEntry? =
            MediaCacheKey.selectMatchingMessageMediaEntry(entries, roomId, messageId, file)
                ?.let { matchedVideo ->
                    lookupByKey(MediaCacheKey.videoPosterKeyFor(matchedVideo.cacheKey), allowDbLookup = allowDbLookup)
                }
                ?: MediaCacheKey.selectMatchingMessageVideoPosterEntry(entries, roomId, messageId, file)

        val matchedPoster = findPoster(exactMessageEntriesFor(roomId, messageId, allowDbLookup = allowDbLookup))
            ?: findPoster(duplicateMessageEntriesFor(roomId, messageId, VIDEO_ONLY_CATEGORIES, allowDbLookup = allowDbLookup))
            ?: return null
        trackMemoryEntry(matchedPoster)
        val cached = getCachedFile(matchedPoster.cacheKey, touchAccess = touchAccess, allowDbLookup = allowDbLookup) ?: return null
        if (matchedPoster.cacheKey != posterKey) {
            aliasCachedEntry(
                fromKey = matchedPoster.cacheKey,
                toKey = posterKey,
                roomId = roomId,
                messageId = messageId,
                sourceUrl = "",
                allowDbLookup = allowDbLookup,
            )
        }
        return cached
    }

    fun isCached(cacheKey: String): Boolean {
        if (cacheKey.isBlank()) return false
        if (peekMemoryByKey(cacheKey) != null) return true
        if (isUiThreadProvider()) return false
        return lookupByKey(cacheKey, allowDbLookup = true) != null
    }

    private fun buildUniqueCollisionFallbackName(baseFileName: String): String {
        val dotIdx = baseFileName.lastIndexOf('.')
        val stem = if (dotIdx > 0) baseFileName.substring(0, dotIdx) else baseFileName
        val extWithDot = if (dotIdx > 0) baseFileName.substring(dotIdx) else ""
        val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
        // Preserve MediaCacheKey.matchesOwnedLocalFileName prefix contract:
        // "<hash8>_<stem>_<suffix>.<ext>" or "<hash20>.<suffix>.<ext>".
        return if (stem.length > 8 && stem[8] == '_') {
            "${stem}_$suffix$extWithDot"
        } else {
            "$stem.$suffix$extWithDot"
        }
    }

    private fun resolveWritableTargetFile(
        category: MediaCacheCategory,
        catDir: File,
        cacheKey: String,
        desiredFileName: String,
        secondaryExcludeKey: String? = null,
        allowDbLookup: Boolean = true,
    ): Pair<String, File> {
        val desiredRelPath = "${category.dirName}/$desiredFileName"
        val desiredFile = File(catDir, desiredFileName)
        val hasDesiredConflict = isLocalPathReferencedByOtherKey(
            localPath = desiredRelPath,
            cacheKey = cacheKey,
            secondaryExcludeKey = secondaryExcludeKey,
            allowDbLookup = allowDbLookup,
        ) || (!allowDbLookup && desiredFile.exists() && synchronized(indexLock) {
            memoryIndex[cacheKey]?.localPath != desiredRelPath
        })
        if (!hasDesiredConflict) {
            return desiredFileName to desiredFile
        }
        repeat(16) {
            val candidateName = buildUniqueCollisionFallbackName(desiredFileName)
            val candidateRelPath = "${category.dirName}/$candidateName"
            val candidateFile = File(catDir, candidateName)
            val conflict = candidateFile.exists() || isLocalPathReferencedByOtherKey(
                localPath = candidateRelPath,
                cacheKey = cacheKey,
                secondaryExcludeKey = secondaryExcludeKey,
                allowDbLookup = allowDbLookup,
            )
            if (!conflict) {
                return candidateName to candidateFile
            }
        }
        val fallbackName = buildUniqueCollisionFallbackName(desiredFileName)
        return fallbackName to File(catDir, fallbackName)
    }

    private fun moveBackingFileToTarget(
        sourceFile: File,
        targetFile: File,
        catDir: File,
        keepSource: Boolean,
    ): Boolean {
        if (!keepSource && sourceFile.renameTo(targetFile)) {
            return targetFile.isFile && targetFile.length() > 0L
        }
        val tmpFile = File.createTempFile("${targetFile.name}.", ".tmp", catDir)
        return try {
            sourceFile.inputStream().buffered().use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        output.write(buffer, 0, read)
                    }
                }
            }
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
            targetFile.isFile && targetFile.length() > 0L
        } catch (_: Throwable) {
            runCatching { tmpFile.delete() }
            false
        }
    }

    private fun invalidateDerivedThumbnailIfBaseKey(
        cacheKey: String,
        allowDbCheck: Boolean = true,
    ) {
        if (cacheKey.isBlank() || isDerivedPreviewCacheKey(cacheKey)) return
        val thumbKey = MediaCacheKey.thumbnailKeyFor(cacheKey)
        val existsInMemory = peekMemoryByKey(thumbKey) != null
        val existsInStore = !existsInMemory && allowDbCheck && store.getMediaEntry(thumbKey) != null
        if (existsInMemory || existsInStore) {
            invalidateCacheEntry(thumbKey)
        }
    }

    private fun applyAliasEntry(
        existing: MediaCacheEntry,
        fromKey: String,
        toKey: String,
        roomId: Long,
        messageId: String,
        sourceUrl: String,
        persistSynchronously: Boolean,
    ): Boolean {
        val safeUrl = sanitizeSourceUrl(sourceUrl).ifBlank { sanitizeSourceUrl(existing.sourceUrl) }
        val shouldMove = MediaCacheKey.isPendingCacheKey(fromKey) && fromKey != toKey
        val allowDbCheck = persistSynchronously || !isUiThreadProvider()
        var finalLocalPath = existing.localPath
        var finalFileName = existing.fileName
        var finalSizeBytes = existing.sizeBytes
        if (shouldMove) {
            val oldLocalPath = existing.localPath
            val oldFile = resolveLocalFile(oldLocalPath)
            val actualSize = readRegularFileSize(oldFile)
            if (actualSize <= 0L) {
                verifiedFiles.remove(oldLocalPath)
                invalidateCacheEntry(fromKey)
                return false
            }
            if (existing.sizeBytes > 0L && actualSize != existing.sizeBytes) {
                verifiedFiles.remove(oldLocalPath)
                invalidateCacheEntry(fromKey)
                return false
            }
            finalSizeBytes = actualSize
            val catDir = File(mediaRootDir, existing.category.dirName).apply { mkdirs() }
            val oldBaseName = oldLocalPath.substringAfterLast('/').substringAfterLast('\\')
            val oldExt = oldBaseName
                .substringAfterLast('.', missingDelimiterValue = "")
                .filter { it.isLetterOrDigit() }
                .lowercase(Locale.US)
                .take(10)
            val suggestedForBuild = existing.fileName.takeIf { it.isNotBlank() && it != oldBaseName }
            var desiredFileName = MediaCacheKey.buildLocalFileName(
                cacheKey = toKey,
                suggestedName = suggestedForBuild,
                mimeType = existing.mimeType,
                url = safeUrl,
            )
            if (oldExt.isNotEmpty()) {
                desiredFileName = MediaCacheKey.replaceFileExtension(desiredFileName, oldExt)
            }
            val (targetFileName, targetFile) = resolveWritableTargetFile(
                category = existing.category,
                catDir = catDir,
                cacheKey = toKey,
                desiredFileName = desiredFileName,
                secondaryExcludeKey = fromKey,
                allowDbLookup = allowDbCheck,
            )
            val targetRelPath = "${existing.category.dirName}/$targetFileName"
            if (targetRelPath != oldLocalPath) {
                val oldReferencedByOther = isLocalPathReferencedByOtherKey(
                    localPath = oldLocalPath,
                    cacheKey = fromKey,
                    secondaryExcludeKey = toKey,
                    allowDbLookup = allowDbCheck,
                )
                val moved = runCatching {
                    val customMover = fileMoverForTest
                    if (customMover != null) {
                        customMover(oldFile, targetFile, catDir, oldReferencedByOther)
                    } else {
                        moveBackingFileToTarget(
                            sourceFile = oldFile,
                            targetFile = targetFile,
                            catDir = catDir,
                            keepSource = oldReferencedByOther,
                        )
                    }
                }.getOrDefault(false)
                if (!moved) {
                    invalidateCacheEntry(fromKey)
                    return false
                }
                finalLocalPath = targetRelPath
                finalFileName = suggestedForBuild ?: targetFileName
                val nowMs = System.currentTimeMillis()
                recordVerifiedFile(targetRelPath, targetFile, actualSize, nowMs)
                if (!oldReferencedByOther && oldFile.exists() && !isLocalPathReferencedByOtherKey(
                        localPath = oldLocalPath,
                        cacheKey = fromKey,
                        secondaryExcludeKey = toKey,
                        allowDbLookup = allowDbCheck,
                    )
                ) {
                    runCatching { oldFile.delete() }
                }
                if (!oldFile.exists()) {
                    verifiedFiles.remove(oldLocalPath)
                }
            }
        }
        val aliased = existing.copy(
            cacheKey = toKey,
            roomId = roomId,
            messageId = messageId,
            localPath = finalLocalPath,
            fileName = finalFileName,
            sourceUrl = safeUrl,
            sizeBytes = finalSizeBytes,
            lastAccessedAt = System.currentTimeMillis(),
        )
        val deleteToken = synchronized(indexLock) {
            if (!initialWarmDone) {
                removedBeforeWarm.remove(aliased.cacheKey)
            }
            trackMemoryEntryLocked(aliased)
            if (shouldMove) {
                val token = ++deleteTokenSeq
                pendingDeletedKeys[fromKey] = token
                untrackMemoryEntryLocked(fromKey)
                token
            } else {
                0L
            }
        }
        if (shouldMove) {
            notifyCacheKeysInvalidated(setOf(fromKey))
        }
        MediaContentHashCache.alias(fromKey, existing.sourceUrl, toKey, safeUrl)
        if (isHashIndexedImageCategory(existing.category) && !MediaContentHashCache.hasAnyMd5(toKey, safeUrl)) {
            scheduleLazyContentHash(toKey, safeUrl, resolveLocalFile(aliased.localPath))
        }
        if (persistSynchronously) {
            try {
                store.upsertMediaEntry(aliased)
                if (shouldMove) {
                    store.deleteMediaEntries(listOf(fromKey))
                }
            } finally {
                if (shouldMove) {
                    clearPendingDelete(fromKey, deleteToken)
                }
            }
        } else {
            bgScope.launch {
                try {
                    store.upsertMediaEntry(aliased)
                    if (shouldMove) {
                        store.deleteMediaEntries(listOf(fromKey))
                    }
                } finally {
                    if (shouldMove) {
                        clearPendingDelete(fromKey, deleteToken)
                    }
                }
            }
        }
        invalidateDerivedThumbnailIfBaseKey(toKey, allowDbCheck = allowDbCheck)
        return true
    }

    fun aliasCachedEntryInMemory(
        fromKey: String,
        toKey: String,
        roomId: Long,
        messageId: String,
        sourceUrl: String,
    ): Boolean {
        val existing = peekMemoryByKey(fromKey) ?: return false
        return applyAliasEntry(
            existing = existing,
            fromKey = fromKey,
            toKey = toKey,
            roomId = roomId,
            messageId = messageId,
            sourceUrl = sourceUrl,
            persistSynchronously = false,
        )
    }

    fun aliasCachedEntry(
        fromKey: String,
        toKey: String,
        roomId: Long,
        messageId: String,
        sourceUrl: String,
        allowDbLookup: Boolean = !isUiThreadProvider(),
    ): Boolean {
        val existing = lookupByKey(fromKey, allowDbLookup = allowDbLookup) ?: return false
        return applyAliasEntry(
            existing = existing,
            fromKey = fromKey,
            toKey = toKey,
            roomId = roomId,
            messageId = messageId,
            sourceUrl = sourceUrl,
            persistSynchronously = allowDbLookup,
        )
    }

    fun materializeInlineDataUri(
        cacheKey: String,
        roomId: Long,
        messageId: String,
        category: MediaCacheCategory,
        dataUri: String,
        suggestedName: String? = null,
        fallbackMimeType: String = "image/jpeg",
    ): File? {
        if (!isInlineDataUri(dataUri)) return null
        getCachedFile(cacheKey, touchAccess = false)?.let { return it }
        val commaIdx = dataUri.indexOf(',')
        if (commaIdx <= 5) return null
        val header = dataUri.substring(5, commaIdx)
        if (!header.contains(";base64", ignoreCase = true)) return null
        val parsedMime = header.substringBefore(';').trim().takeIf { it.isNotBlank() } ?: fallbackMimeType
        val payload = dataUri.substring(commaIdx + 1)
        val bytes = runCatching { Base64.getMimeDecoder().decode(payload) }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        return putBytes(
            cacheKey = cacheKey,
            roomId = roomId,
            messageId = messageId,
            category = category,
            bytes = bytes,
            suggestedName = suggestedName,
            mimeType = parsedMime,
            sourceUrl = "",
        )
    }

    fun sanitizeMessage(message: Message): Message {
        val hasInlineDirect = message.files.any { isInlineDataUri(it.url) }
        val hasInlineReply = message.replyTo?.files?.any { isInlineDataUri(it.url) } == true
        if (!hasInlineDirect && !hasInlineReply) return message

        val sanitizedFiles = if (hasInlineDirect) {
            sanitizeFileList(message.roomId, message.id, message.files)
        } else {
            message.files
        }
        val sanitizedReply = message.replyTo?.let { reply ->
            if (hasInlineReply) {
                reply.copy(files = sanitizeFileList(message.roomId, reply.messageId, reply.files))
            } else {
                reply
            }
        }
        return message.copy(files = sanitizedFiles, replyTo = sanitizedReply)
    }

    fun sanitizeMessages(messages: List<Message>): List<Message> {
        if (messages.isEmpty()) return messages
        var hasAnyInline = false
        for (msg in messages) {
            if (msg.files.any { isInlineDataUri(it.url) } || msg.replyTo?.files?.any { isInlineDataUri(it.url) } == true) {
                hasAnyInline = true
                break
            }
        }
        if (!hasAnyInline) return messages
        return messages.map(::sanitizeMessage)
    }

    private fun sanitizeFileList(
        roomId: Long,
        messageId: String,
        files: List<MessageFile>,
    ): List<MessageFile> {
        if (files.none { isInlineDataUri(it.url) }) return files
        return files.map { file ->
            if (!isInlineDataUri(file.url)) {
                file
            } else {
                val cacheKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
                val cachedFile = materializeInlineDataUri(
                    cacheKey = cacheKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = MediaCacheKey.categoryForFile(file),
                    dataUri = file.url,
                    suggestedName = file.name,
                    fallbackMimeType = file.type.ifBlank { "image/jpeg" },
                )
                file.copy(url = cachedFile?.let { "file://${it.absolutePath}" } ?: "")
            }
        }
    }

    fun observeDownloadProgress(cacheKey: String): Flow<Float?> = flow {
        emit(activeProgress[cacheKey])
        progressBus.collect { (key, value) ->
            if (key == cacheKey) emit(value)
        }
    }

    fun invalidateCacheEntry(cacheKey: String) {
        if (cacheKey.isBlank()) return
        val cached = peekMemoryByKey(cacheKey)
        val deleteToken = markPendingDelete(cacheKey)
        activeProgress.remove(cacheKey)
        progressBus.tryEmit(cacheKey to null)
        notifyCacheKeysInvalidated(setOf(cacheKey))
        val performDiskCleanup = {
            try {
                val removed = cached ?: store.getMediaEntry(cacheKey)
                if (removed != null) {
                    store.deleteMediaEntries(listOf(cacheKey))
                    if (!isLocalPathStillReferenced(removed.localPath)) {
                        verifiedFiles.remove(removed.localPath)
                        runCatching { resolveLocalFile(removed.localPath).delete() }
                    }
                }
            } finally {
                clearPendingDelete(cacheKey, deleteToken)
            }
        }
        if (isUiThreadProvider()) {
            bgScope.launch { performDiskCleanup() }
        } else {
            performDiskCleanup()
        }
    }

    private fun lookupFreshNtUrl(url: String, roomId: Long): String {
        val defaultAppId = if (roomId > 0L) "1406" else "1407"
        val params = BridgeJsonMapper.extractNtPicParams(url, defaultAppId = defaultAppId) ?: return url
        val key = "${params.appid}:${params.fileId}"
        val cached = resolvedNtUrlCache[key] ?: return url
        val now = System.currentTimeMillis()
        if (now - cached.second >= NT_URL_CACHE_TTL_MS || cached.first.isBlank()) {
            resolvedNtUrlCache.remove(key, cached)
            return url
        }
        return cached.first
    }

    private suspend fun refreshNtPicUrl(fileId: String, appid: String): String? {
        val refresher = ntPicUrlRefresher ?: return null
        val key = "$appid:$fileId"
        val now = System.currentTimeMillis()
        resolvedNtUrlCache[key]?.let { (cachedUrl, cachedAt) ->
            if (now - cachedAt < NT_URL_CACHE_TTL_MS && cachedUrl.isNotBlank()) {
                return cachedUrl
            }
            resolvedNtUrlCache.remove(key, cachedUrl to cachedAt)
        }
        val created = CompletableDeferred<String?>()
        val existing = inFlightNtRefreshes.putIfAbsent(key, created)
        if (existing != null) {
            return existing.await()
        }
        return try {
            val fresh = refresher(fileId, appid)?.trim()?.takeIf {
                it.isNotBlank() &&
                    it != "error" &&
                    it != "null" &&
                    !BridgeJsonMapper.isMissingNtDownloadRkey(it)
            }
            if (fresh != null) {
                if (resolvedNtUrlCache.size > 200) {
                    val cutoff = System.currentTimeMillis() - NT_URL_CACHE_TTL_MS
                    resolvedNtUrlCache.entries.removeIf { it.value.second < cutoff }
                }
                resolvedNtUrlCache[key] = fresh to System.currentTimeMillis()
            }
            created.complete(fresh)
            fresh
        } catch (_: Throwable) {
            created.complete(null)
            null
        } finally {
            inFlightNtRefreshes.remove(key, created)
        }
    }

    suspend fun downloadAndCache(
        cacheKey: String,
        roomId: Long,
        messageId: String,
        category: MediaCacheCategory,
        url: String,
        suggestedName: String? = null,
        mimeType: String = "",
        preferThumbnail: Boolean = false,
        refreshUrlOnFailure: (suspend (failedUrl: String, error: Throwable) -> String?)? = null,
        onProgress: ((Float) -> Unit)? = null,
    ): Result<File> {
        val existing = getCachedFileOffMain(cacheKey, touchAccess = true)
        if (existing != null) {
            if (isHashIndexedImageCategory(category)) {
                scheduleLazyContentHash(cacheKey, url, existing)
            }
            onProgress?.invoke(1f)
            return Result.success(existing)
        }
        if (url.isBlank()) {
            return Result.failure(IllegalArgumentException("媒体地址为空"))
        }
        if (isInlineDataUri(url)) {
            val materialized = withContext(Dispatchers.IO) {
                materializeInlineDataUri(
                    cacheKey = cacheKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = category,
                    dataUri = url,
                    suggestedName = suggestedName,
                    fallbackMimeType = mimeType.ifBlank { "image/jpeg" },
                )
            }
            return if (materialized != null) {
                onProgress?.invoke(1f)
                Result.success(materialized)
            } else {
                Result.failure(IOException("无法解析内联图片数据"))
            }
        }

        val useThumb = preferThumbnail && QqImageUrlPolicy.shouldUseThumbnail(
            url = url,
            category = category,
            mimeType = mimeType,
            fileName = suggestedName,
            loadOriginalByDefault = false,
        )
        val defaultAppId = if (roomId > 0L) "1406" else "1407"
        val isImageCategory = category == MediaCacheCategory.PHOTOS ||
            category == MediaCacheCategory.STICKERS ||
            category == MediaCacheCategory.AVATARS
        if (!useThumb) {
            val initialUrl = if (isImageCategory) lookupFreshNtUrl(url, roomId) else url
            val originalUrl = if (isImageCategory && QqImageUrlPolicy.supportsThumbnailVariant(initialUrl)) {
                QqImageUrlPolicy.toOriginalUrl(initialUrl)
            } else {
                initialUrl
            }
            return downloadCoordinator.run(
                key = cacheKey,
                onProgress = onProgress,
            ) { listeners ->
                activeProgress[cacheKey] = 0f
                progressBus.tryEmit(cacheKey to 0f)
                val progressObserver: (Float) -> Unit = { ratio ->
                    activeProgress[cacheKey] = ratio
                    progressBus.tryEmit(cacheKey to ratio)
                }
                listeners.add(progressObserver)
                try {
                    var result = executeDownload(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = messageId,
                        category = category,
                        url = originalUrl,
                        suggestedName = suggestedName,
                        mimeType = mimeType,
                        listeners = listeners,
                    )
                    if (result.isFailure && originalUrl != initialUrl) {
                        result = executeDownload(
                            cacheKey = cacheKey,
                            roomId = roomId,
                            messageId = messageId,
                            category = category,
                            url = initialUrl,
                            suggestedName = suggestedName,
                            mimeType = mimeType,
                            listeners = listeners,
                        )
                    }
                    if (result.isFailure && isImageCategory && ntPicUrlRefresher != null) {
                        val ntParams = BridgeJsonMapper.extractNtPicParams(initialUrl, defaultAppId = defaultAppId)
                            ?: BridgeJsonMapper.extractNtPicParams(url, defaultAppId = defaultAppId)
                        if (ntParams != null) {
                            val freshUrl = refreshNtPicUrl(ntParams.fileId, ntParams.appid)
                            if (!freshUrl.isNullOrBlank() && freshUrl != initialUrl && freshUrl != url) {
                                val normalizedFreshUrl = if (QqImageUrlPolicy.supportsThumbnailVariant(freshUrl)) {
                                    QqImageUrlPolicy.toOriginalUrl(freshUrl)
                                } else {
                                    freshUrl
                                }
                                result = executeDownload(
                                    cacheKey = cacheKey,
                                    roomId = roomId,
                                    messageId = messageId,
                                    category = category,
                                    url = normalizedFreshUrl,
                                    suggestedName = suggestedName,
                                    mimeType = mimeType,
                                    listeners = listeners,
                                )
                                if (result.isSuccess) {
                                    onMediaUrlRefreshed?.invoke(roomId, messageId, url, normalizedFreshUrl)
                                }
                            }
                        }
                    } else if (result.isSuccess && originalUrl != url) {
                        onMediaUrlRefreshed?.invoke(roomId, messageId, url, originalUrl)
                    }
                    if (result.isFailure && refreshUrlOnFailure != null) {
                        val failedErr = result.exceptionOrNull()
                        if (failedErr != null) {
                            val freshUrl = runCatching { refreshUrlOnFailure(initialUrl, failedErr) }
                                .getOrNull()
                                ?.trim()
                                ?.takeIf {
                                    it.isNotBlank() &&
                                        it != "error" &&
                                        it != "null" &&
                                        it != initialUrl &&
                                        it != url &&
                                        !BridgeJsonMapper.isMissingNtDownloadRkey(it)
                                }
                            if (freshUrl != null) {
                                result = executeDownload(
                                    cacheKey = cacheKey,
                                    roomId = roomId,
                                    messageId = messageId,
                                    category = category,
                                    url = freshUrl,
                                    suggestedName = suggestedName,
                                    mimeType = mimeType,
                                    listeners = listeners,
                                )
                                if (result.isSuccess) {
                                    onMediaUrlRefreshed?.invoke(roomId, messageId, url, freshUrl)
                                }
                            }
                        }
                    }
                    result
                } finally {
                    listeners.remove(progressObserver)
                    activeProgress.remove(cacheKey)
                    progressBus.tryEmit(cacheKey to null)
                }
            }
        }

        val thumbKey = MediaCacheKey.thumbnailKeyFor(cacheKey)
        val existingThumb = getCachedFileOffMain(thumbKey, touchAccess = true)
        if (existingThumb != null) {
            if (isHashIndexedImageCategory(category)) {
                scheduleLazyContentHash(thumbKey, url, existingThumb)
            }
            onProgress?.invoke(1f)
            return Result.success(existingThumb)
        }

        val baseOriginalUrl = lookupFreshNtUrl(url, roomId)
        val initialThumbUrl = QqImageUrlPolicy.toThumbnailUrl(baseOriginalUrl)
        return downloadCoordinator.run(
            key = thumbKey,
            onProgress = onProgress,
        ) { listeners ->
            activeProgress[thumbKey] = 0f
            progressBus.tryEmit(thumbKey to 0f)
            val progressObserver: (Float) -> Unit = { ratio ->
                activeProgress[thumbKey] = ratio
                progressBus.tryEmit(thumbKey to ratio)
            }
            listeners.add(progressObserver)
            try {
                var effectiveOriginalUrl = baseOriginalUrl
                var result = executeDownload(
                    cacheKey = thumbKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = category,
                    url = initialThumbUrl,
                    suggestedName = suggestedName,
                    mimeType = mimeType,
                    listeners = listeners,
                )
                if (result.isFailure && ntPicUrlRefresher != null) {
                    val ntParams = BridgeJsonMapper.extractNtPicParams(baseOriginalUrl, defaultAppId = defaultAppId)
                        ?: BridgeJsonMapper.extractNtPicParams(url, defaultAppId = defaultAppId)
                    if (ntParams != null) {
                        val freshUrl = refreshNtPicUrl(ntParams.fileId, ntParams.appid)
                        if (!freshUrl.isNullOrBlank() && freshUrl != baseOriginalUrl && freshUrl != url) {
                            effectiveOriginalUrl = freshUrl
                            val freshThumbUrl = QqImageUrlPolicy.toThumbnailUrl(freshUrl)
                            result = executeDownload(
                                cacheKey = thumbKey,
                                roomId = roomId,
                                messageId = messageId,
                                category = category,
                                url = freshThumbUrl,
                                suggestedName = suggestedName,
                                mimeType = mimeType,
                                listeners = listeners,
                            )
                            if (result.isSuccess) {
                                onMediaUrlRefreshed?.invoke(roomId, messageId, url, freshUrl)
                            }
                        }
                    }
                } else if (result.isSuccess && baseOriginalUrl != url) {
                    onMediaUrlRefreshed?.invoke(roomId, messageId, url, baseOriginalUrl)
                }
                if (result.isFailure) {
                    val fallbackOriginalUrl = if (QqImageUrlPolicy.supportsThumbnailVariant(effectiveOriginalUrl)) {
                        QqImageUrlPolicy.toOriginalUrl(effectiveOriginalUrl)
                    } else {
                        effectiveOriginalUrl
                    }
                    result = executeDownload(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = messageId,
                        category = category,
                        url = fallbackOriginalUrl,
                        suggestedName = suggestedName,
                        mimeType = mimeType,
                        listeners = listeners,
                    )
                    if (result.isSuccess && fallbackOriginalUrl != url) {
                        onMediaUrlRefreshed?.invoke(roomId, messageId, url, fallbackOriginalUrl)
                    }
                }
                result
            } finally {
                listeners.remove(progressObserver)
                activeProgress.remove(thumbKey)
                progressBus.tryEmit(thumbKey to null)
            }
        }
    }

    suspend fun refreshAvatar(entityId: Long, url: String): Boolean {
        if (entityId == 0L || url.isBlank()) return false
        val cacheKey = MediaCacheKey.forAvatar(entityId, url)
        val existingFile = getCachedFileOffMain(cacheKey, touchAccess = false)
        return withContext(Dispatchers.IO) {
            runCatching {
                val catDir = File(mediaRootDir, MediaCacheCategory.AVATARS.dirName).apply { mkdirs() }
                val fileName = MediaCacheKey.buildLocalFileName(
                    cacheKey = cacheKey,
                    suggestedName = null,
                    mimeType = "image/jpeg",
                    url = url,
                )
                val targetFile = existingFile ?: File(catDir, fileName)
                val request = Request.Builder()
                    .url(url)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()
                val bytes = defaultHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching false
                    val body = response.body ?: return@runCatching false
                    body.bytes()
                }
                if (bytes.isEmpty()) return@runCatching false
                writeAvatarBytesIfChanged(
                    cacheKey = cacheKey,
                    url = url,
                    existingFile = existingFile,
                    targetFile = targetFile,
                    catDir = catDir,
                    bytes = bytes,
                )
            }.getOrDefault(false)
        }
    }

    suspend fun saveAvatarBytes(entityId: Long, url: String, bytes: ByteArray): Boolean {
        if (entityId == 0L || url.isBlank() || bytes.isEmpty()) return false
        val cacheKey = MediaCacheKey.forAvatar(entityId, url)
        val existingFile = withContext(Dispatchers.IO) { getCachedFile(cacheKey, touchAccess = false) }
        return withContext(Dispatchers.IO) {
            runCatching {
                val catDir = File(mediaRootDir, MediaCacheCategory.AVATARS.dirName).apply { mkdirs() }
                val fileName = MediaCacheKey.buildLocalFileName(
                    cacheKey = cacheKey,
                    suggestedName = null,
                    mimeType = "image/jpeg",
                    url = url,
                )
                val targetFile = existingFile ?: File(catDir, fileName)
                writeAvatarBytesIfChanged(
                    cacheKey = cacheKey,
                    url = url,
                    existingFile = existingFile,
                    targetFile = targetFile,
                    catDir = catDir,
                    bytes = bytes,
                )
            }.getOrDefault(false)
        }
    }

    private fun avatarWriteLockFor(cacheKey: String): Any =
        avatarWriteLocks[(cacheKey.hashCode() and Int.MAX_VALUE) % avatarWriteLocks.size]

    private fun writeAvatarBytesIfChanged(
        cacheKey: String,
        url: String,
        existingFile: File?,
        targetFile: File,
        catDir: File,
        bytes: ByteArray,
    ): Boolean {
        val lock = avatarWriteLockFor(cacheKey)
        synchronized(lock) {
            val currentFile = existingFile?.takeIf { it.exists() } ?: targetFile.takeIf { it.exists() }
            if (currentFile != null && currentFile.length() == bytes.size.toLong()) {
                if (currentFile.readBytes().contentEquals(bytes)) {
                    val now = System.currentTimeMillis()
                    val currentEntry = lookupByKey(cacheKey, allowDbLookup = true)
                    if (currentEntry != null) {
                        val touched = currentEntry.copy(lastAccessedAt = now)
                        store.upsertMediaEntry(touched)
                        trackMemoryEntry(touched)
                    }
                    return false
                }
            }
            val tmpFile = File.createTempFile("${targetFile.name}.", ".tmp", catDir)
            try {
                FileOutputStream(tmpFile).use { output ->
                    output.write(bytes)
                }
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
            } catch (t: Throwable) {
                tmpFile.delete()
                throw t
            }
            val now = System.currentTimeMillis()
            val relPath = "${MediaCacheCategory.AVATARS.dirName}/${targetFile.name}"
            val writtenSize = bytes.size.toLong()
            val entry = MediaCacheEntry(
                cacheKey = cacheKey,
                roomId = 0L,
                messageId = "",
                category = MediaCacheCategory.AVATARS,
                localPath = relPath,
                fileName = targetFile.name,
                mimeType = "image/jpeg",
                sourceUrl = sanitizeSourceUrl(url),
                sizeBytes = writtenSize,
                createdAt = now,
                lastAccessedAt = now,
            )
            store.upsertMediaEntry(entry)
            trackMemoryEntry(entry)
            recordVerifiedFile(relPath, targetFile, writtenSize, now)
            return true
        }
    }

    private fun isHashIndexedImageCategory(category: MediaCacheCategory): Boolean =
        category == MediaCacheCategory.PHOTOS || category == MediaCacheCategory.STICKERS

    private fun recordCachedContentHash(cacheKey: String, url: String, md5Hex: String) {
        if (cacheKey.endsWith(":thumb720")) {
            MediaContentHashCache.putThumbnailMd5(cacheKey.removeSuffix(":thumb720"), url, md5Hex)
        } else if (!cacheKey.endsWith(":vposter")) {
            MediaContentHashCache.putOriginalMd5(cacheKey, url, md5Hex)
        }
    }

    private fun scheduleLazyContentHash(
        cacheKey: String,
        url: String,
        file: File,
    ) {
        val isThumb = cacheKey.endsWith(":thumb720")
        val baseKey = if (isThumb) cacheKey.removeSuffix(":thumb720") else cacheKey
        val alreadyIndexed = if (isThumb) {
            MediaContentHashCache.hasThumbnailMd5(baseKey, url)
        } else {
            MediaContentHashCache.hasOriginalMd5(baseKey, url)
        }
        if (alreadyIndexed) return
        bgScope.launch {
            if (!file.exists() || !file.isFile) return@launch
            val stillMissing = if (isThumb) {
                !MediaContentHashCache.hasThumbnailMd5(baseKey, url)
            } else {
                !MediaContentHashCache.hasOriginalMd5(baseKey, url)
            }
            if (!stillMissing) return@launch
            val md5Hex = MediaContentHashCache.computeFileMd5Hex(file) ?: return@launch
            recordCachedContentHash(cacheKey, url, md5Hex)
        }
    }

    fun ensureImageContentHashIndexed(cacheKey: String, url: String) {
        if (MediaContentHashCache.hasOriginalMd5(cacheKey, url)) return
        val origFile = getCachedOriginalFile(cacheKey, url, touchAccess = false)
        if (origFile != null) {
            MediaContentHashCache.computeFileMd5Hex(origFile)?.let { md5Hex ->
                MediaContentHashCache.putOriginalMd5(cacheKey, url, md5Hex)
            }
            return
        }
        if (MediaContentHashCache.hasThumbnailMd5(cacheKey, url)) return
        val thumbFile = getCachedThumbnailFile(cacheKey, url, touchAccess = false)
        if (thumbFile != null) {
            MediaContentHashCache.computeFileMd5Hex(thumbFile)?.let { md5Hex ->
                MediaContentHashCache.putThumbnailMd5(cacheKey, url, md5Hex)
            }
        }
    }

    private fun executeDownload(
        cacheKey: String,
        roomId: Long,
        messageId: String,
        category: MediaCacheCategory,
        url: String,
        suggestedName: String?,
        mimeType: String,
        listeners: CopyOnWriteArrayList<(Float) -> Unit>,
    ): Result<File> = runCatching {
        val catDir = File(mediaRootDir, category.dirName).apply { mkdirs() }
        val isImageCategory = category == MediaCacheCategory.PHOTOS ||
            category == MediaCacheCategory.STICKERS ||
            category == MediaCacheCategory.AVATARS

        fun executeRequest(targetUrl: String): Response {
            val client = if (BridgeHealthClient.isLocalAddress(targetUrl)) localHttpClient else defaultHttpClient
            val requestBuilder = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", BROWSER_USER_AGENT)
                .get()
            if (isImageCategory) {
                requestBuilder.header("Accept", IMAGE_ACCEPT_HEADER)
                QqImageUrlPolicy.resolveImageReferer(targetUrl)?.let { referer ->
                    requestBuilder.header("Referer", referer)
                }
            }
            return client.newCall(requestBuilder.build()).execute()
        }

        val response = try {
            executeRequest(url)
        } catch (sslErr: SSLException) {
            val fallbackUrl = QqImageUrlPolicy.toHttpFallbackOnSslError(url) ?: throw sslErr
            executeRequest(fallbackUrl)
        }

        response.use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("下载失败 (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IOException("响应内容为空")
            val headerMime = resp.header("Content-Type")
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase()
                .orEmpty()
            if (isImageCategory && isLikelyInvalidImageContentType(headerMime)) {
                throw IOException("非图片响应 ($headerMime)")
            }
            if (category == MediaCacheCategory.VIDEOS && isLikelyInvalidImageContentType(headerMime)) {
                throw IOException("非视频响应 ($headerMime)")
            }
            val effectiveMime = mimeType.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                ?: headerMime.ifBlank { mimeType.ifBlank { "application/octet-stream" } }

            val fileName = MediaCacheKey.buildLocalFileName(
                cacheKey = cacheKey,
                suggestedName = suggestedName,
                mimeType = effectiveMime,
                url = url,
            )
            val targetFile = File(catDir, fileName)
            val tmpFile = File.createTempFile("$fileName.", ".tmp", catDir)

            try {
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastEmitted = -1f
                val buffer = ByteArray(32 * 1024)
                val md5Digest = if (isHashIndexedImageCategory(category)) MessageDigest.getInstance("MD5") else null
                // Capture image header prefix in memory during download so we never reopen & reread tmpFile
                val headBuf = if (isImageCategory) ByteArray(32) else null
                var headLen = 0
                var containerPrefixBuf: ByteArray? = null
                var containerPrefixLen = 0
                var containerChecked = false

                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            output.write(buffer, 0, read)
                            md5Digest?.update(buffer, 0, read)
                            if (headBuf != null) {
                                if (headLen < headBuf.size) {
                                    val take = minOf(read, headBuf.size - headLen)
                                    System.arraycopy(buffer, 0, headBuf, headLen, take)
                                    headLen += take
                                }
                                if (!containerChecked && headLen >= 12) {
                                    containerChecked = true
                                    if (downloadedBytes == 0L &&
                                        (ImageContainerInspector.isPngHeader(headBuf, headLen) ||
                                            ImageContainerInspector.isWebpHeader(headBuf, headLen))
                                    ) {
                                        val cap = 64 * 1024
                                        val buf = ByteArray(cap)
                                        val copied = minOf(read, cap)
                                        System.arraycopy(buffer, 0, buf, 0, copied)
                                        containerPrefixLen = copied
                                        containerPrefixBuf = buf
                                    }
                                } else if (containerPrefixBuf != null && containerPrefixLen < containerPrefixBuf.size) {
                                    val take = minOf(read, containerPrefixBuf.size - containerPrefixLen)
                                    System.arraycopy(buffer, 0, containerPrefixBuf, containerPrefixLen, take)
                                    containerPrefixLen += take
                                }
                            }
                            downloadedBytes += read
                            if (totalBytes > 0L) {
                                val ratio = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                if (ratio - lastEmitted >= 0.02f || ratio >= 1f) {
                                    lastEmitted = ratio
                                    listeners.forEach { it(ratio) }
                                }
                            }
                        }
                    }
                }

                if (downloadedBytes <= 0L) {
                    throw IOException("下载文件为空")
                }

                var finalFileName = fileName
                var finalTargetFile = targetFile
                var finalMime = effectiveMime
                if (isImageCategory && headBuf != null) {
                    if (isLikelyInvalidImageBytes(headBuf, headLen)) {
                        throw IOException("无效图片内容")
                    }
                    val inspectBytes = if (containerPrefixBuf != null &&
                        (downloadedBytes <= containerPrefixLen.toLong() || containerPrefixLen == containerPrefixBuf.size)
                    ) {
                        containerPrefixBuf.copyOf(containerPrefixLen)
                    } else if (ImageContainerInspector.isPngHeader(headBuf, headLen) ||
                        ImageContainerInspector.isWebpHeader(headBuf, headLen)
                    ) {
                        ImageContainerInspector.readFilePrefix(tmpFile, 64 * 1024)
                    } else {
                        headBuf.copyOf(headLen.coerceAtLeast(0))
                    }
                    val (resolvedMime, canonicalExt) = ImageContainerInspector.resolveDownloadedImageMeta(
                        headerBytes = inspectBytes,
                        headerLength = inspectBytes.size,
                        headerMime = headerMime,
                        callerMime = mimeType,
                    )
                    finalMime = resolvedMime
                    if (canonicalExt != null) {
                        val corrected = MediaCacheKey.replaceFileExtension(fileName, canonicalExt)
                        if (corrected != fileName) {
                            finalFileName = corrected
                            finalTargetFile = File(catDir, corrected)
                        }
                    }
                }

                val previousLocalPath = peekMemoryByKey(cacheKey)?.localPath
                val (resolvedFileName, resolvedTargetFile) = resolveWritableTargetFile(
                    category = category,
                    catDir = catDir,
                    cacheKey = cacheKey,
                    desiredFileName = finalFileName,
                    allowDbLookup = true,
                )
                finalFileName = resolvedFileName
                finalTargetFile = resolvedTargetFile

                if (!tmpFile.renameTo(finalTargetFile)) {
                    tmpFile.copyTo(finalTargetFile, overwrite = true)
                    tmpFile.delete()
                }

                val now = System.currentTimeMillis()
                val relPath = "${category.dirName}/$finalFileName"
                val entry = MediaCacheEntry(
                    cacheKey = cacheKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = category,
                    localPath = relPath,
                    fileName = suggestedName?.takeIf { it.isNotBlank() } ?: finalFileName,
                    mimeType = finalMime,
                    sourceUrl = sanitizeSourceUrl(url),
                    sizeBytes = downloadedBytes,
                    createdAt = now,
                    lastAccessedAt = now,
                )
                store.upsertMediaEntry(entry)
                trackMemoryEntry(entry)
                recordVerifiedFile(relPath, finalTargetFile, downloadedBytes, now)
                if (previousLocalPath != null && previousLocalPath != relPath && !isLocalPathStillReferenced(previousLocalPath)) {
                    verifiedFiles.remove(previousLocalPath)
                    runCatching { resolveLocalFile(previousLocalPath).delete() }
                }
                if (previousLocalPath != null) {
                    notifyCacheKeysInvalidated(setOf(cacheKey))
                }
                invalidateDerivedThumbnailIfBaseKey(cacheKey, allowDbCheck = true)
                md5Digest?.let { recordCachedContentHash(cacheKey, url, Ed25519Auth.bytesToHex(it.digest())) }
                listeners.forEach { it(1f) }
                finalTargetFile
            } catch (t: Throwable) {
                tmpFile.delete()
                throw t
            }
        }
    }

    /**
     * Streams a local [sourceFile] into the disk media cache using a fixed 64 KiB buffer
     * so large media files (such as videos) never get loaded into a heap ByteArray.
     */
    fun putFile(
        cacheKey: String,
        roomId: Long,
        messageId: String,
        category: MediaCacheCategory,
        sourceFile: File,
        suggestedName: String? = sourceFile.name,
        mimeType: String = "application/octet-stream",
        sourceUrl: String = "",
    ): File {
        require(sourceFile.exists() && sourceFile.isFile) { "源文件不存在: ${sourceFile.absolutePath}" }
        val catDir = File(mediaRootDir, category.dirName).apply { mkdirs() }
        val desiredFileName = MediaCacheKey.buildLocalFileName(
            cacheKey = cacheKey,
            suggestedName = suggestedName,
            mimeType = mimeType,
            url = sourceUrl,
        )
        val previousLocalPath = peekMemoryByKey(cacheKey)?.localPath
        val (fileName, targetFile) = resolveWritableTargetFile(
            category = category,
            catDir = catDir,
            cacheKey = cacheKey,
            desiredFileName = desiredFileName,
            allowDbLookup = true,
        )
        val tmpFile = File.createTempFile("$fileName.", ".tmp", catDir)
        val md5Digest = if (isHashIndexedImageCategory(category)) MessageDigest.getInstance("MD5") else null
        try {
            var writtenBytes = 0L
            sourceFile.inputStream().buffered().use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        output.write(buffer, 0, read)
                        md5Digest?.update(buffer, 0, read)
                        writtenBytes += read
                    }
                }
            }
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
            val now = System.currentTimeMillis()
            val relPath = "${category.dirName}/$fileName"
            val entry = MediaCacheEntry(
                cacheKey = cacheKey,
                roomId = roomId,
                messageId = messageId,
                category = category,
                localPath = relPath,
                fileName = suggestedName?.takeIf { it.isNotBlank() } ?: fileName,
                mimeType = mimeType.ifBlank { "application/octet-stream" },
                sourceUrl = sourceUrl.takeIf { it.isNotBlank() }?.let(::sanitizeSourceUrl).orEmpty(),
                sizeBytes = writtenBytes,
                createdAt = now,
                lastAccessedAt = now,
            )
            store.upsertMediaEntry(entry)
            trackMemoryEntry(entry)
            recordVerifiedFile(relPath, targetFile, writtenBytes, now)
            if (previousLocalPath != null && previousLocalPath != relPath && !isLocalPathStillReferenced(previousLocalPath)) {
                verifiedFiles.remove(previousLocalPath)
                runCatching { resolveLocalFile(previousLocalPath).delete() }
            }
            if (previousLocalPath != null) {
                notifyCacheKeysInvalidated(setOf(cacheKey))
            }
            invalidateDerivedThumbnailIfBaseKey(cacheKey, allowDbCheck = true)
            md5Digest?.let { recordCachedContentHash(cacheKey, sourceUrl, Ed25519Auth.bytesToHex(it.digest())) }
            return targetFile
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        }
    }

    fun putBytes(
        cacheKey: String,
        roomId: Long,
        messageId: String,
        category: MediaCacheCategory,
        bytes: ByteArray,
        suggestedName: String?,
        mimeType: String,
        sourceUrl: String = "",
    ): File? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val catDir = File(mediaRootDir, category.dirName).apply { mkdirs() }
            val desiredFileName = MediaCacheKey.buildLocalFileName(
                cacheKey = cacheKey,
                suggestedName = suggestedName,
                mimeType = mimeType,
                url = sourceUrl,
            )
            val previousLocalPath = peekMemoryByKey(cacheKey)?.localPath
            val (fileName, targetFile) = resolveWritableTargetFile(
                category = category,
                catDir = catDir,
                cacheKey = cacheKey,
                desiredFileName = desiredFileName,
                allowDbLookup = true,
            )
            val tmpFile = File.createTempFile("$fileName.", ".tmp", catDir)
            try {
                FileOutputStream(tmpFile).use { output ->
                    output.write(bytes)
                }
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
            } catch (t: Throwable) {
                tmpFile.delete()
                throw t
            }
            val now = System.currentTimeMillis()
            val relPath = "${category.dirName}/$fileName"
            val writtenBytes = bytes.size.toLong()
            val entry = MediaCacheEntry(
                cacheKey = cacheKey,
                roomId = roomId,
                messageId = messageId,
                category = category,
                localPath = relPath,
                fileName = suggestedName?.takeIf { it.isNotBlank() } ?: fileName,
                mimeType = mimeType.ifBlank { "application/octet-stream" },
                sourceUrl = sanitizeSourceUrl(sourceUrl),
                sizeBytes = writtenBytes,
                createdAt = now,
                lastAccessedAt = now,
            )
            store.upsertMediaEntry(entry)
            trackMemoryEntry(entry)
            recordVerifiedFile(relPath, targetFile, writtenBytes, now)
            if (previousLocalPath != null && previousLocalPath != relPath && !isLocalPathStillReferenced(previousLocalPath)) {
                verifiedFiles.remove(previousLocalPath)
                runCatching { resolveLocalFile(previousLocalPath).delete() }
            }
            if (previousLocalPath != null) {
                notifyCacheKeysInvalidated(setOf(cacheKey))
            }
            invalidateDerivedThumbnailIfBaseKey(cacheKey, allowDbCheck = true)
            if (isHashIndexedImageCategory(category)) {
                recordCachedContentHash(cacheKey, sourceUrl, MediaContentHashCache.computeBytesMd5Hex(bytes))
            }
            targetFile
        }.getOrNull()
    }

    fun resolveMediaUri(file: File): String = file.toURI().toString()

    fun computeStorageUsage(rooms: List<Room>): StorageUsageSummary {
        val allEntries = store.listAllMediaEntries()
        val staleKeys = mutableListOf<String>()
        val categoryBytes = mutableMapOf<MediaCacheCategory, Long>()
        val categoryCounts = mutableMapOf<MediaCacheCategory, Int>()

        data class RoomBucket(
            var totalBytes: Long = 0L,
            var fileCount: Int = 0,
            val byCatBytes: MutableMap<MediaCacheCategory, Long> = mutableMapOf(),
            val byCatCounts: MutableMap<MediaCacheCategory, Int> = mutableMapOf(),
            val countedPaths: HashSet<String> = HashSet(),
        )

        val roomBuckets = mutableMapOf<Long, RoomBucket>()
        val countedPaths = HashSet<String>(allEntries.size)
        val pathSizeMemo = HashMap<String, Long>(allEntries.size)
        val nowMs = System.currentTimeMillis()

        for (entry in allEntries) {
            val size = pathSizeMemo.getOrPut(entry.localPath) {
                val file = resolveLocalFile(entry.localPath)
                val measured = readRegularFileSize(file)
                if (measured > 0L) {
                    recordVerifiedFile(entry.localPath, file, measured, nowMs)
                } else {
                    verifiedFiles.remove(entry.localPath)
                }
                measured
            }
            if (size < 0L) {
                staleKeys.add(entry.cacheKey)
                continue
            }
            if (countedPaths.add(entry.localPath)) {
                categoryBytes[entry.category] = (categoryBytes[entry.category] ?: 0L) + size
                categoryCounts[entry.category] = (categoryCounts[entry.category] ?: 0) + 1
            }

            if (entry.roomId != 0L) {
                val bucket = roomBuckets.getOrPut(entry.roomId) { RoomBucket() }
                if (bucket.countedPaths.add(entry.localPath)) {
                    bucket.totalBytes += size
                    bucket.fileCount += 1
                    bucket.byCatBytes[entry.category] = (bucket.byCatBytes[entry.category] ?: 0L) + size
                    bucket.byCatCounts[entry.category] = (bucket.byCatCounts[entry.category] ?: 0) + 1
                }
            }
        }

        if (staleKeys.isNotEmpty()) {
            staleKeys.forEach { untrackMemoryEntry(it) }
            store.deleteMediaEntries(staleKeys)
        }

        val (coilBytes, coilFiles) = measureDirectory(File(cacheRootDir, "image_cache"))
        val (cameraBytes, cameraFiles) = measureDirectory(File(cacheRootDir, "camera"))
        val otherExtraBytes = coilBytes + cameraBytes
        val otherExtraFiles = coilFiles + cameraFiles
        if (otherExtraBytes > 0L || otherExtraFiles > 0) {
            categoryBytes[MediaCacheCategory.OTHER] = (categoryBytes[MediaCacheCategory.OTHER] ?: 0L) + otherExtraBytes
            categoryCounts[MediaCacheCategory.OTHER] = (categoryCounts[MediaCacheCategory.OTHER] ?: 0) + otherExtraFiles
        }

        val byCategory = MediaCacheCategory.entries.associateWith { cat ->
            CategoryStorageInfo(
                category = cat,
                bytes = categoryBytes[cat] ?: 0L,
                fileCount = categoryCounts[cat] ?: 0,
            )
        }

        val roomMap = rooms.associateBy { it.roomId }
        val byRoom = roomBuckets.entries
            .map { (rid, bucket) ->
                val known = roomMap[rid]
                val isGroup = rid < 0L
                val name = known?.roomName ?: if (isGroup) "群聊 ${abs(rid)}" else "会话 $rid"
                val roomCatMap = bucket.byCatBytes.keys.associateWith { cat ->
                    CategoryStorageInfo(
                        category = cat,
                        bytes = bucket.byCatBytes[cat] ?: 0L,
                        fileCount = bucket.byCatCounts[cat] ?: 0,
                    )
                }
                RoomStorageUsage(
                    roomId = rid,
                    roomName = name,
                    isGroup = isGroup,
                    totalBytes = bucket.totalBytes,
                    fileCount = bucket.fileCount,
                    byCategory = roomCatMap,
                )
            }
            .sortedByDescending { it.totalBytes }

        val totalMediaBytes = byCategory.values.sumOf { it.bytes }
        val dbStats = store.databaseStats()

        return StorageUsageSummary(
            totalMediaBytes = totalMediaBytes,
            byCategory = byCategory,
            byRoom = byRoom,
            databaseStats = dbStats,
            computedAtMs = System.currentTimeMillis(),
        )
    }

    private fun hasMemoryLocalPathReference(
        localPath: String,
        excludingCacheKey: String? = null,
        secondaryExcludingCacheKey: String? = null,
    ): Boolean = synchronized(indexLock) {
        val total = localPathRefCounts[localPath] ?: 0
        if (total <= 0) return false
        var excludedCount = 0
        if (!excludingCacheKey.isNullOrBlank() && memoryIndex[excludingCacheKey]?.localPath == localPath) {
            excludedCount++
        }
        if (!secondaryExcludingCacheKey.isNullOrBlank() &&
            secondaryExcludingCacheKey != excludingCacheKey &&
            memoryIndex[secondaryExcludingCacheKey]?.localPath == localPath
        ) {
            excludedCount++
        }
        total > excludedCount
    }

    private fun isLocalPathStillReferenced(
        localPath: String,
        excludingCacheKey: String? = null,
    ): Boolean =
        hasMemoryLocalPathReference(localPath, excludingCacheKey = excludingCacheKey) ||
            store.hasMediaEntryWithLocalPath(localPath, excludingCacheKey = excludingCacheKey)

    private fun isLocalPathReferencedByOtherKey(
        localPath: String,
        cacheKey: String,
        secondaryExcludeKey: String? = null,
        allowDbLookup: Boolean = true,
    ): Boolean {
        if (localPath.isBlank()) return false
        if (hasMemoryLocalPathReference(
                localPath = localPath,
                excludingCacheKey = cacheKey,
                secondaryExcludingCacheKey = secondaryExcludeKey,
            )
        ) {
            return true
        }
        if (!allowDbLookup) return false
        return store.hasMediaEntryWithLocalPathExcluding(
            localPath = localPath,
            excludingCacheKey = cacheKey,
            secondaryExcludingCacheKey = secondaryExcludeKey,
        )
    }

    private fun hasValidMemoryLocalPathReference(
        localPath: String,
        actualFileSize: Long,
        excludingCacheKey: String? = null,
    ): Boolean = synchronized(indexLock) {
        if ((localPathRefCounts[localPath] ?: 0) <= 0) return false
        memoryIndex.values.any { entry ->
            entry.localPath == localPath &&
                entry.cacheKey != excludingCacheKey &&
                (entry.sizeBytes <= 0L || entry.sizeBytes == actualFileSize)
        }
    }

    private fun hasValidLocalPathReference(
        localPath: String,
        actualFileSize: Long,
        excludingCacheKey: String? = null,
    ): Boolean =
        hasValidMemoryLocalPathReference(
            localPath = localPath,
            actualFileSize = actualFileSize,
            excludingCacheKey = excludingCacheKey,
        ) || store.hasValidMediaEntryWithLocalPath(
            localPath = localPath,
            actualSizeBytes = actualFileSize,
            excludingCacheKey = excludingCacheKey,
        )

    fun enforcePolicy(
        keepMedia: KeepMediaPeriod,
        maxCacheSize: CacheSizeLimit,
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        val entries = store.listAllMediaEntries()
        cleanupTempAndOrphans(nowMs, entries)
        val staleKeys = mutableListOf<String>()
        val validEntries = ArrayList<MediaCacheEntry>(entries.size)
        val pathSizeMemo = HashMap<String, Long>(entries.size)
        for (entry in entries) {
            val size = pathSizeMemo.getOrPut(entry.localPath) {
                val file = resolveLocalFile(entry.localPath)
                val measured = readRegularFileSize(file)
                if (measured > 0L) {
                    recordVerifiedFile(entry.localPath, file, measured, nowMs)
                } else {
                    verifiedFiles.remove(entry.localPath)
                }
                measured
            }
            if (size > 0L) {
                validEntries.add(entry)
            } else {
                staleKeys.add(entry.cacheKey)
            }
        }
        if (staleKeys.isNotEmpty()) {
            staleKeys.forEach { untrackMemoryEntry(it) }
            store.deleteMediaEntries(staleKeys)
        }

        val (coilBytes, _) = measureDirectory(File(cacheRootDir, "image_cache"))
        val toEvict = CacheRetentionPolicy.selectEntriesToEvict(
            entries = validEntries,
            keepMedia = keepMedia,
            maxSizeBytes = maxCacheSize.maxBytes,
            nowMs = nowMs,
            externalCacheBytes = coilBytes,
        )

        if (toEvict.isNotEmpty()) {
            val keys = toEvict.map { it.cacheKey }
            for (entry in toEvict) {
                untrackMemoryEntry(entry.cacheKey)
            }
            store.deleteMediaEntries(keys)
            val evictedPaths = toEvict.mapTo(HashSet()) { it.localPath }
            for (path in evictedPaths) {
                if (!isLocalPathStillReferenced(path)) {
                    verifiedFiles.remove(path)
                    runCatching { resolveLocalFile(path).delete() }
                }
            }
        }

        val maxBytes = maxCacheSize.maxBytes
        if (maxBytes != null) {
            val remainingMediaBytes = validEntries.sumOf { it.sizeBytes } - toEvict.sumOf { it.sizeBytes }
            if (remainingMediaBytes + coilBytes > maxBytes) {
                runCatching { onClearExternalImageCache() }
            }
        }
        return toEvict.size
    }

    fun clearCategories(categories: Set<MediaCacheCategory>) {
        if (categories.isEmpty()) return
        val entries = store.listMediaEntriesByCategories(categories)
        for (entry in entries) {
            untrackMemoryEntry(entry.cacheKey)
        }
        store.deleteMediaEntries(entries.map { it.cacheKey })
        val removedPaths = entries.mapTo(HashSet()) { it.localPath }
        for (path in removedPaths) {
            if (!isLocalPathStillReferenced(path)) {
                verifiedFiles.remove(path)
                runCatching { resolveLocalFile(path).delete() }
            }
        }

        if (MediaCacheCategory.PHOTOS in categories ||
            MediaCacheCategory.STICKERS in categories ||
            MediaCacheCategory.AVATARS in categories ||
            MediaCacheCategory.OTHER in categories
        ) {
            runCatching { onClearExternalImageCache() }
        }
        if (MediaCacheCategory.OTHER in categories) {
            runCatching { onClearExternalImageCache() }
            deleteDirectoryContents(File(cacheRootDir, "camera"))
            val otherDir = File(mediaRootDir, MediaCacheCategory.OTHER.dirName)
            deleteDirectoryContents(otherDir)
        }
    }

    fun clearRoomCache(roomId: Long, categories: Set<MediaCacheCategory>? = null) {
        val entries = store.listMediaEntriesByRoom(roomId, categories)
        for (entry in entries) {
            untrackMemoryEntry(entry.cacheKey)
        }
        store.deleteMediaEntries(entries.map { it.cacheKey })
        val removedPaths = entries.mapTo(HashSet()) { it.localPath }
        for (path in removedPaths) {
            if (!isLocalPathStillReferenced(path)) {
                verifiedFiles.remove(path)
                runCatching { resolveLocalFile(path).delete() }
            }
        }
        runCatching { onClearExternalImageCache() }
    }

    fun clearAllMediaCache() {
        synchronized(indexLock) {
            memoryIndex.clear()
            urlToCacheKey.clear()
            nonImageMessageToCacheKeys.clear()
            localPathRefCounts.clear()
            pendingDeletedKeys.clear()
            removedBeforeWarm.clear()
            initialWarmDone = true
        }
        verifiedFiles.clear()
        store.clearAllMediaEntries()
        deleteDirectoryContents(mediaRootDir)
        deleteDirectoryContents(File(cacheRootDir, "camera"))
        runCatching { onClearExternalImageCache() }
    }

    private fun cleanupTempAndOrphans(nowMs: Long, entries: List<MediaCacheEntry>) {
        val knownPaths = entries.mapTo(HashSet(entries.size)) { it.localPath }
        val rootPath = mediaRootDir.toPath()
        if (Files.isDirectory(rootPath)) {
            runCatching {
                Files.walkFileTree(
                    rootPath,
                    object : SimpleFileVisitor<Path>() {
                        override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                            if (!attrs.isRegularFile) return FileVisitResult.CONTINUE
                            val age = nowMs - attrs.lastModifiedTime().toMillis()
                            if (age <= TEMP_FILE_TTL_MS) return FileVisitResult.CONTINUE
                            val fileName = path.fileName?.toString().orEmpty()
                            if (fileName.endsWith(".tmp")) {
                                runCatching { Files.deleteIfExists(path) }
                            } else {
                                val rel = runCatching {
                                    rootPath.relativize(path).toString().replace('\\', '/')
                                }.getOrNull()
                                if (rel != null && rel !in knownPaths) {
                                    verifiedFiles.remove(rel)
                                    runCatching { Files.deleteIfExists(path) }
                                }
                            }
                            return FileVisitResult.CONTINUE
                        }

                        override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult =
                            FileVisitResult.CONTINUE
                    },
                )
            }
        }
        val cameraPath = File(cacheRootDir, "camera").toPath()
        if (Files.isDirectory(cameraPath)) {
            runCatching {
                Files.newDirectoryStream(cameraPath).use { stream ->
                    for (child in stream) {
                        val attrs = runCatching {
                            Files.readAttributes(child, BasicFileAttributes::class.java)
                        }.getOrNull() ?: continue
                        if (attrs.isRegularFile && nowMs - attrs.lastModifiedTime().toMillis() > TEMP_FILE_TTL_MS) {
                            runCatching { Files.deleteIfExists(child) }
                        }
                    }
                }
            }
        }
    }

    private fun measureDirectory(dir: File): Pair<Long, Int> {
        val rootPath = dir.toPath()
        if (!Files.exists(rootPath)) return 0L to 0
        var total = 0L
        var count = 0
        runCatching {
            Files.walkFileTree(
                rootPath,
                object : SimpleFileVisitor<Path>() {
                    override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                        if (attrs.isRegularFile) {
                            total += attrs.size()
                            count += 1
                        }
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult =
                        FileVisitResult.CONTINUE
                },
            )
        }
        return total to count
    }

    private fun deleteDirectoryContents(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                child.deleteRecursively()
            } else {
                child.delete()
            }
        }
    }

    companion object {
        private const val INITIAL_WARM_INDEX_ENTRIES = 1_024
        private const val MAX_MEMORY_INDEX_ENTRIES = 4_096
        private const val MAX_URL_INDEX_ENTRIES = 4_096
        private const val MODERATE_MEMORY_INDEX_ENTRIES = 2_048
        private const val AGGRESSIVE_MEMORY_INDEX_ENTRIES = 512
        private const val DUPLICATE_MESSAGE_FALLBACK_SCAN_LIMIT = 256
        private val VIDEO_ONLY_CATEGORIES = setOf(MediaCacheCategory.VIDEOS)
        private val NON_IMAGE_MESSAGE_CATEGORIES = setOf(
            MediaCacheCategory.VIDEOS,
            MediaCacheCategory.VOICE,
            MediaCacheCategory.FILES,
            MediaCacheCategory.OTHER,
        )
        private const val TOUCH_THROTTLE_MS = 60_000L
        private const val VERIFIED_FILE_TTL_MS = 30_000L
        private const val MAX_VERIFIED_FILE_CACHE_ENTRIES = 1_024
        private const val MODERATE_VERIFIED_FILE_CACHE_ENTRIES = 256
        private const val AVATAR_WRITE_LOCK_STRIPES = 32
        private const val TEMP_FILE_TTL_MS = 3600_000L
        private const val NT_URL_CACHE_TTL_MS = 60_000L
        const val MAX_SOURCE_URL_LENGTH = 4096
        const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val IMAGE_ACCEPT_HEADER = "image/webp,image/apng,image/png,image/jpeg,image/*,*/*;q=0.8"

        fun isInlineDataUri(url: String): Boolean = url.startsWith("data:", ignoreCase = true)

        fun sanitizeSourceUrl(url: String): String =
            if (isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) "" else url

        internal fun isLikelyInvalidImageContentType(mimeType: String): Boolean {
            val normalized = mimeType.substringBefore(';').trim().lowercase()
            if (normalized.isBlank()) return false
            if (normalized == "image/svg+xml") return false
            return normalized.startsWith("text/") ||
                normalized == "application/json" ||
                normalized == "application/xml" ||
                normalized == "application/xhtml+xml" ||
                normalized == "application/javascript"
        }

        internal fun isLikelyInvalidImageBytes(header: ByteArray, length: Int): Boolean {
            val n = length.coerceAtMost(header.size)
            if (n <= 0) return true
            if (n >= 3 && header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
                return false
            }
            if (n >= 4 &&
                header[0] == 0x89.toByte() &&
                header[1] == 0x50.toByte() &&
                header[2] == 0x4E.toByte() &&
                header[3] == 0x47.toByte()
            ) {
                return false
            }
            if (n >= 4 &&
                header[0] == 'G'.code.toByte() &&
                header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() &&
                header[3] == '8'.code.toByte()
            ) {
                return false
            }
            if (n >= 12 &&
                header[0] == 'R'.code.toByte() &&
                header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() &&
                header[3] == 'F'.code.toByte() &&
                header[8] == 'W'.code.toByte() &&
                header[9] == 'E'.code.toByte() &&
                header[10] == 'B'.code.toByte() &&
                header[11] == 'P'.code.toByte()
            ) {
                return false
            }
            if (n >= 2 && header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) {
                return false
            }
            if (n >= 8 &&
                header[4] == 'f'.code.toByte() &&
                header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() &&
                header[7] == 'p'.code.toByte()
            ) {
                return false
            }
            if (n >= 4 &&
                header[0] == 0x00.toByte() &&
                header[1] == 0x00.toByte() &&
                header[2] == 0x01.toByte() &&
                header[3] == 0x00.toByte()
            ) {
                return false
            }
            var start = 0
            if (n >= 3 &&
                header[0] == 0xEF.toByte() &&
                header[1] == 0xBB.toByte() &&
                header[2] == 0xBF.toByte()
            ) {
                start = 3
            }
            while (start < n &&
                (header[start] == ' '.code.toByte() ||
                    header[start] == '\t'.code.toByte() ||
                    header[start] == '\r'.code.toByte() ||
                    header[start] == '\n'.code.toByte())
            ) {
                start++
            }
            if (start >= n) return false
            val text = String(header, start, n - start, Charsets.UTF_8).lowercase()
            if (text.startsWith("<svg")) return false
            return text.startsWith("<html") ||
                text.startsWith("<!doc") ||
                text.startsWith("<?xml") ||
                text.startsWith("{") ||
                text.startsWith("[")
        }
    }
}
