// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.core.content.FileProvider
import coil3.annotation.ExperimentalCoilApi
import coil3.imageLoader
import im.yunluo7.hikaria.HikariaApplication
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.Proxy
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantReadWriteLock
import javax.net.ssl.SSLException
import kotlin.math.abs

/**
 * Shared OkHttp pool/dispatcher across Coil 3, MediaCacheManager, Sticker downloads,
 * and Group Web API clients so they reuse TCP/TLS connections and avoid spawning
 * redundant connection pools and thread pools on cold start.
 */
internal object SharedHttpClients {
    private val baseClientLazy = lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 12
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val baseClient: OkHttpClient
        get() = baseClientLazy.value

    fun evictIdleConnections() {
        if (baseClientLazy.isInitialized()) {
            runCatching { baseClientLazy.value.connectionPool.evictAll() }
        }
    }

    val mediaClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    val localMediaClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    val localQuickClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .build()
    }

    val groupApiClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}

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

class GifAutoDownloadSkippedException(
    val contentLengthBytes: Long?,
    message: String = if (contentLengthBytes != null && contentLengthBytes > 0L) {
        "GIF 大小 ${formatStorageSize(contentLengthBytes)} 超过自动下载限制"
    } else {
        "GIF 超过自动下载大小限制"
    },
) : IOException(message)

internal enum class ProbeHttpOutcome {
    DEFINITIVE,
    RETRY_URL_REFRESH,
    TRANSIENT_FAILURE,
}

internal data class RemoteProbeHttpResult(
    val outcome: ProbeHttpOutcome,
    val isGif: Boolean = false,
    val contentLengthBytes: Long? = null,
)

internal class CompactMessageKeyIndex {
    private data class MessageLookupKey(
        val roomId: Long,
        val messageId: String,
    )

    private val entries = ConcurrentHashMap<MessageLookupKey, Any>()

    fun add(roomId: Long, messageId: String, cacheKey: String) {
        if (roomId == 0L || messageId.isBlank() || cacheKey.isBlank()) return
        val key = MessageLookupKey(roomId, messageId)
        entries.compute(key) { _, existing ->
            when (existing) {
                null -> cacheKey
                is String -> if (existing == cacheKey) existing else arrayOf(existing, cacheKey)
                is Array<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    val arr = existing as Array<String>
                    if (cacheKey in arr) arr else arr + cacheKey
                }
                else -> cacheKey
            }
        }
    }

    fun remove(roomId: Long, messageId: String, cacheKey: String) {
        if (roomId == 0L || messageId.isBlank()) return
        val key = MessageLookupKey(roomId, messageId)
        entries.computeIfPresent(key) { _, existing ->
            when (existing) {
                is String -> if (existing == cacheKey) null else existing
                is Array<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    val arr = existing as Array<String>
                    val idx = arr.indexOf(cacheKey)
                    if (idx < 0) {
                        arr
                    } else {
                        when (arr.size) {
                            1 -> null
                            2 -> arr[1 - idx]
                            else -> Array(arr.size - 1) { i -> arr[if (i < idx) i else i + 1] }
                        }
                    }
                }
                else -> null
            }
        }
    }

    fun forEachExact(roomId: Long, messageId: String, action: (String) -> Unit) {
        if (roomId == 0L || messageId.isBlank()) return
        val raw = entries[MessageLookupKey(roomId, messageId)] ?: return
        when (raw) {
            is String -> action(raw)
            is Array<*> -> {
                @Suppress("UNCHECKED_CAST")
                val arr = raw as Array<String>
                for (k in arr) action(k)
            }
        }
    }

    fun forEachDuplicateMessage(
        roomId: Long,
        messageId: String,
        action: (String) -> Unit,
    ) {
        if (roomId == 0L || messageId.isBlank()) return
        for ((lookupKey, raw) in entries) {
            if (lookupKey.roomId == roomId &&
                lookupKey.messageId != messageId &&
                MessageIdMatcher.isDuplicateMessageId(lookupKey.messageId, messageId)
            ) {
                when (raw) {
                    is String -> action(raw)
                    is Array<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        val arr = raw as Array<String>
                        for (k in arr) action(k)
                    }
                }
            }
        }
    }

    fun clear() {
        entries.clear()
    }

    fun size(): Int = entries.size

    internal fun isSingleStringBackingForTest(roomId: Long, messageId: String): Boolean =
        entries[MessageLookupKey(roomId, messageId)] is String
}

internal interface MediaCacheIndexStore {
    fun upsertMediaEntry(entry: MediaCacheEntry)
    fun getMediaEntry(cacheKey: String): MediaCacheEntry?
    fun getMediaEntryByUrl(url: String): MediaCacheEntry?
    fun getNonDerivedMediaEntryByUrl(url: String): MediaCacheEntry?
    fun hasOtherMediaEntryForLocalPath(localPath: String, excludeCacheKey: String? = null): Boolean
    fun listMediaEntriesByLocalPath(localPath: String): List<MediaCacheEntry>
    fun touchMediaEntry(cacheKey: String, nowMs: Long)
    fun touchMediaEntriesBatch(touches: Map<String, Long>)
    fun deleteMediaEntries(cacheKeys: Collection<String>)
    fun listAllMediaEntries(): List<MediaCacheEntry>
    fun listMediaEntriesByCategories(categories: Set<MediaCacheCategory>): List<MediaCacheEntry>
    fun listMediaEntriesByRoom(roomId: Long, categories: Set<MediaCacheCategory>? = null): List<MediaCacheEntry>
    fun clearAllMediaEntries()
    fun upsertMediaProbe(info: RemoteImageProbeInfo)
    fun getMediaProbe(identity: String): RemoteImageProbeInfo?
    fun listAllMediaProbes(limit: Int): List<RemoteImageProbeInfo>
    fun pruneMediaProbesIfNeeded()
    fun databaseStats(): DatabaseStats
}

private class LocalCacheStoreMediaIndexAdapter(
    private val store: LocalCacheStore,
) : MediaCacheIndexStore {
    override fun upsertMediaEntry(entry: MediaCacheEntry) = store.upsertMediaEntry(entry)
    override fun getMediaEntry(cacheKey: String): MediaCacheEntry? = store.getMediaEntry(cacheKey)
    override fun getMediaEntryByUrl(url: String): MediaCacheEntry? = store.getMediaEntryByUrl(url)
    override fun getNonDerivedMediaEntryByUrl(url: String): MediaCacheEntry? = store.getNonDerivedMediaEntryByUrl(url)
    override fun hasOtherMediaEntryForLocalPath(localPath: String, excludeCacheKey: String?): Boolean =
        store.hasOtherMediaEntryForLocalPath(localPath, excludeCacheKey)
    override fun listMediaEntriesByLocalPath(localPath: String): List<MediaCacheEntry> =
        store.listMediaEntriesByLocalPath(localPath)
    override fun touchMediaEntry(cacheKey: String, nowMs: Long) = store.touchMediaEntry(cacheKey, nowMs)
    override fun touchMediaEntriesBatch(touches: Map<String, Long>) = store.touchMediaEntriesBatch(touches)
    override fun deleteMediaEntries(cacheKeys: Collection<String>) = store.deleteMediaEntries(cacheKeys)
    override fun listAllMediaEntries(): List<MediaCacheEntry> = store.listAllMediaEntries()
    override fun listMediaEntriesByCategories(categories: Set<MediaCacheCategory>): List<MediaCacheEntry> =
        store.listMediaEntriesByCategories(categories)
    override fun listMediaEntriesByRoom(roomId: Long, categories: Set<MediaCacheCategory>?): List<MediaCacheEntry> =
        store.listMediaEntriesByRoom(roomId, categories)
    override fun clearAllMediaEntries() = store.clearAllMediaEntries()
    override fun upsertMediaProbe(info: RemoteImageProbeInfo) = store.upsertMediaProbe(info)
    override fun getMediaProbe(identity: String): RemoteImageProbeInfo? = store.getMediaProbe(identity)
    override fun listAllMediaProbes(limit: Int): List<RemoteImageProbeInfo> = store.listAllMediaProbes(limit)
    override fun pruneMediaProbesIfNeeded() = store.pruneMediaProbesIfNeeded()
    override fun databaseStats(): DatabaseStats = store.databaseStats()
}

class MediaCacheManager private constructor(
    private val appContext: Context?,
    private val store: MediaCacheIndexStore,
    val mediaRootDir: File,
    eagerLoadIndex: Boolean,
    private val cacheDirOverride: File? = null,
    private val mainThreadProvider: (() -> Boolean)? = null,
    onCacheKeysInvalidated: ((Set<String>) -> Unit)? = null,
) {
    constructor(
        context: Context,
        store: LocalCacheStore,
        mediaRootDir: File = File(context.applicationContext.cacheDir, "media_cache"),
        eagerLoadIndex: Boolean = false,
        onCacheKeysInvalidated: ((Set<String>) -> Unit)? = null,
    ) : this(
        appContext = context.applicationContext,
        store = LocalCacheStoreMediaIndexAdapter(store),
        mediaRootDir = mediaRootDir,
        eagerLoadIndex = eagerLoadIndex,
        onCacheKeysInvalidated = onCacheKeysInvalidated,
    )

    internal constructor(
        store: MediaCacheIndexStore,
        mediaRootDir: File,
        eagerLoadIndex: Boolean = false,
        cacheDirForTests: File? = mediaRootDir.parentFile,
        mainThreadProvider: (() -> Boolean)? = null,
        onCacheKeysInvalidated: ((Set<String>) -> Unit)? = null,
    ) : this(
        appContext = null,
        store = store,
        mediaRootDir = mediaRootDir,
        eagerLoadIndex = eagerLoadIndex,
        cacheDirOverride = cacheDirForTests,
        mainThreadProvider = mainThreadProvider,
        onCacheKeysInvalidated = onCacheKeysInvalidated,
    )

    private data class VerifiedFileMeta(
        val sizeBytes: Long,
        val verifiedAtMs: Long,
    )

    private data class AllocatedTarget(
        val fileName: String,
        val relPath: String,
        val targetFile: File,
    )

    private val baseCacheDir: File?
        get() = cacheDirOverride ?: appContext?.cacheDir

    private val defaultHttpClient: OkHttpClient
        get() = SharedHttpClients.mediaClient

    private val localHttpClient: OkHttpClient
        get() = SharedHttpClients.localMediaClient

    private val memoryIndex = ConcurrentHashMap<String, MediaCacheEntry>()
    private val urlToCacheKey = ConcurrentHashMap<String, String>()
    // Compact representation: single String when 1 key (95%+ of messages), immutable Array<String> when >1.
    private val messageToCacheKeys = CompactMessageKeyIndex()
    private val originalIdentityToCacheKey = ConcurrentHashMap<String, String>()
    private val thumbnailIdentityToCacheKey = ConcurrentHashMap<String, String>()
    private val probeCache = ConcurrentHashMap<String, RemoteImageProbeInfo>()
    private val inFlightProbes = ConcurrentHashMap<String, CompletableDeferred<RemoteImageProbeInfo?>>()
    private val inFlightAutoGifUpgrades = ConcurrentHashMap<String, Job>()
    private val localPathRefCounts = ConcurrentHashMap<String, Int>()
    private val verifiedFilePaths = ConcurrentHashMap<String, VerifiedFileMeta>()
    private val pendingTouchUpdates = ConcurrentHashMap<String, Long>()
    private val touchFlushLock = Any()
    private var touchFlushJob: Job? = null
    private val targetPathAllocLock = Any()
    private val inFlightTargetPaths = ConcurrentHashMap.newKeySet<String>()
    // Fixed-size striped lock table prevents unbounded per-avatar lock retention.
    private val avatarWriteLocks = Array(32) { Any() }
    private val inFlightNtRefreshes = ConcurrentHashMap<String, CompletableDeferred<String?>>()
    private val resolvedNtUrlCache = ConcurrentHashMap<String, Pair<String, Long>>()
    private val activeProgress = ConcurrentHashMap<String, Float>()
    private val progressBus = MutableSharedFlow<Pair<String, Float?>>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val originalCachedBus = MutableSharedFlow<Pair<String, String>>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val probeUpdatedBus = MutableSharedFlow<String>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    @Volatile
    var ntPicUrlRefresher: (suspend (fileId: String, appid: String) -> String?)? = null

    @Volatile
    var onMediaUrlRefreshed: ((roomId: Long, messageId: String, oldUrl: String, newUrl: String) -> Unit)? = null

    @Volatile
    var onCacheKeysInvalidated: ((Set<String>) -> Unit)? = onCacheKeysInvalidated

    internal var renameFileForMove: (File, File) -> Boolean = { src, dst -> src.renameTo(dst) }

    internal var dbDrainTimeoutMsForTest: Long = DB_DRAIN_TIMEOUT_MS

    @Volatile
    private var indexLoaded = false
    private val indexLifecycleEpoch = AtomicLong(0L)
    private val indexRwLock = ReentrantReadWriteLock()
    // Lock order invariant: indexRwLock -> indexScanLock -> indexLoadLock.
    // indexScanLock serializes only the full-table SQLite scan so single-row
    // trackMemoryEntry/untrackMemoryEntry calls on indexLoadLock never convoy-block.
    private val indexScanLock = Any()
    private val indexLoadLock = Any()
    private val removedBeforeIndexLoad = ConcurrentHashMap.newKeySet<String>()
    // Tombstones for keys whose async SQLite delete is in flight; preserved across unloadIndexForBackground().
    private val pendingDeletedKeys = ConcurrentHashMap<String, Long>()
    private var deleteTokenSeq = 0L
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val dbWriteDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val dbWriteScope = CoroutineScope(SupervisorJob() + dbWriteDispatcher)
    private val dbWriteQueueLock = Any()
    private var lastDbWriteJob: Job? = null
    private val inDbWriteLane = ThreadLocal<Boolean>()
    private val downloadCoordinator = SingleFlightDownloadCoordinator(bgScope)

    init {
        if (eagerLoadIndex) {
            bgScope.launch { ensureIndexLoaded() }
        }
    }

    fun currentIndexLifecycleEpoch(): Long = indexLifecycleEpoch.get()

    /**
     * Lock-free main-thread-safe epoch bump that invalidates any stale background
     * [unloadIndexForBackground] before chaining SQLite mmap restore + index warm.
     */
    fun markForegroundWarmRequested(): Long = indexLifecycleEpoch.incrementAndGet()

    /**
     * Runs on a caller-owned IO coroutine (e.g. strictly after `LocalCacheStore.restoreMmapSize()`)
     * to warm the in-memory index without blocking concurrent single-row avatar/image lookups.
     */
    fun warmIndexBlockingIfCurrent(expectedEpoch: Long? = null) {
        if (expectedEpoch != null && indexLifecycleEpoch.get() != expectedEpoch) return
        indexRwLock.readLock().lock()
        try {
            if (expectedEpoch != null && indexLifecycleEpoch.get() != expectedEpoch) return
            ensureIndexLoadedHoldingReadLock()
        } finally {
            indexRwLock.readLock().unlock()
        }
    }

    /**
     * Pre-warms the in-memory media index off the main thread when the UI attaches.
     * Bumps [indexLifecycleEpoch] synchronously to cancel any stale background unload
     * and acquires [indexRwLock]'s read lock before checking [indexLoaded] so a
     * concurrently executing [unloadIndexForBackground] cannot leave the index empty.
     */
    fun warmIndexAsync() {
        val epoch = markForegroundWarmRequested()
        if (!bgScope.isActive) return
        bgScope.launch {
            warmIndexBlockingIfCurrent(expectedEpoch = epoch)
        }
    }

    fun trimTransientCaches(aggressive: Boolean = false) {
        if (aggressive) {
            verifiedFilePaths.clear()
            resolvedNtUrlCache.clear()
            trimProbeCacheToLimit(MAX_PROBES_AFTER_AGGRESSIVE_TRIM)
        } else {
            val now = System.currentTimeMillis()
            val fileCutoff = now - FILE_VERIFY_TTL_MS
            verifiedFilePaths.entries.removeIf { it.value.verifiedAtMs < fileCutoff }
            val ntCutoff = now - NT_URL_CACHE_TTL_MS
            resolvedNtUrlCache.entries.removeIf { it.value.second < ntCutoff }
        }
    }

    internal fun trimProbeCacheToLimit(maxEntries: Int = MAX_PROBES_AFTER_AGGRESSIVE_TRIM) {
        val safeMax = maxEntries.coerceAtLeast(0)
        if (probeCache.size <= safeMax) return
        if (safeMax == 0) {
            probeCache.clear()
            return
        }
        val toRemove = probeCache.entries
            .sortedByDescending { it.value.updatedAtMs }
            .drop(safeMax)
        for ((k, v) in toRemove) {
            probeCache.remove(k, v)
        }
    }

    /**
     * Releases the full in-memory media index while the process remains alive in
     * headless background/foreground-service mode. Flushes pending access updates
     * and acquires the exclusive write lock so concurrent index mutations and
     * reference-counted file deletions cannot observe a half-cleared state.
     * If [expectedEpoch] is provided and no longer matches [indexLifecycleEpoch]
     * (because [warmIndexAsync] was called on UI reopen), aborts without clearing.
     */
    fun unloadIndexForBackground(expectedEpoch: Long? = null) {
        if (expectedEpoch != null && indexLifecycleEpoch.get() != expectedEpoch) return
        val initialPending = drainPendingTouchUpdates()
        if (initialPending.isNotEmpty()) {
            enqueueDbWrite { store.touchMediaEntriesBatch(initialPending) }
        }
        drainPendingDbWrites()
        var finalPending: Map<String, Long> = emptyMap()
        indexRwLock.writeLock().lock()
        try {
            synchronized(indexLoadLock) {
                if (expectedEpoch != null && indexLifecycleEpoch.get() != expectedEpoch) {
                    return
                }
                finalPending = drainPendingTouchUpdates()
                memoryIndex.clear()
                urlToCacheKey.clear()
                messageToCacheKeys.clear()
                originalIdentityToCacheKey.clear()
                thumbnailIdentityToCacheKey.clear()
                localPathRefCounts.clear()
                verifiedFilePaths.clear()
                resolvedNtUrlCache.clear()
                probeCache.clear()
                removedBeforeIndexLoad.clear()
                // Preserve pendingDeletedKeys across unload so in-flight async deletes cannot
                // be resurrected if ensureIndexLoaded() runs before the delete lands in SQLite.
                indexLoaded = false
            }
        } finally {
            indexRwLock.writeLock().unlock()
        }
        if (finalPending.isNotEmpty()) {
            enqueueDbWrite { store.touchMediaEntriesBatch(finalPending) }
        }
    }

    private fun putProbeInMemory(identity: String, info: RemoteImageProbeInfo): RemoteImageProbeInfo? {
        val prev = probeCache.put(identity, info)
        if (probeCache.size > MAX_IN_MEMORY_PROBES) {
            trimProbeCacheToLimit(MAX_IN_MEMORY_PROBES * 3 / 4)
        }
        return prev
    }

    private fun putProbeInMemoryIfAbsent(identity: String, info: RemoteImageProbeInfo) {
        if (probeCache.putIfAbsent(identity, info) == null && probeCache.size > MAX_IN_MEMORY_PROBES) {
            trimProbeCacheToLimit(MAX_IN_MEMORY_PROBES * 3 / 4)
        }
    }

    internal fun isIndexLoadedForTest(): Boolean = indexLoaded

    internal fun probeCacheSizeForTest(): Int = probeCache.size

    internal fun messageIndexSizeForTest(): Int = messageToCacheKeys.size()

    internal fun verifiedPathCacheSizeForTest(): Int = verifiedFilePaths.size

    internal fun pendingDeletedKeysSizeForTest(): Int = pendingDeletedKeys.size

    internal fun localPathRefCountForTest(localPath: String): Int = localPathRefCounts[localPath] ?: 0

    private fun enqueueDbWrite(block: () -> Unit): Job = synchronized(dbWriteQueueLock) {
        if (!dbWriteScope.isActive) {
            return@synchronized CompletableDeferred(Unit)
        }
        val job = dbWriteScope.launch {
            inDbWriteLane.set(true)
            try {
                runCatching { block() }
            } finally {
                inDbWriteLane.remove()
            }
        }
        lastDbWriteJob = job
        job
    }

    internal fun drainPendingDbWrites(timeoutMs: Long = dbDrainTimeoutMsForTest) {
        if (inDbWriteLane.get() == true) return
        val deadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs.coerceAtLeast(1L))
        while (true) {
            val targetJob = synchronized(dbWriteQueueLock) { lastDbWriteJob } ?: return
            if (targetJob.isCompleted) return
            val remainingNs = deadlineNs - System.nanoTime()
            if (remainingNs <= 0L) return
            val latch = CountDownLatch(1)
            targetJob.invokeOnCompletion { latch.countDown() }
            if (!targetJob.isCompleted) {
                runCatching { latch.await(remainingNs, TimeUnit.NANOSECONDS) }
            }
            val nextJob = synchronized(dbWriteQueueLock) { lastDbWriteJob }
            if (nextJob == null || nextJob === targetJob || nextJob.isCompleted) return
        }
    }

    fun close() {
        val pendingTouches = drainPendingTouchUpdates()
        synchronized(touchFlushLock) {
            touchFlushJob?.cancel()
            touchFlushJob = null
        }
        bgScope.cancel()
        if (pendingTouches.isNotEmpty()) {
            if (dbWriteScope.isActive) {
                enqueueDbWrite { store.touchMediaEntriesBatch(pendingTouches) }
            } else {
                runCatching { store.touchMediaEntriesBatch(pendingTouches) }
            }
        }
        drainPendingDbWrites()
        dbWriteScope.cancel()
        ntPicUrlRefresher = null
        onMediaUrlRefreshed = null
        onCacheKeysInvalidated = null
    }

    private fun notifyCacheKeysInvalidated(keys: Set<String>) {
        if (keys.isEmpty()) return
        val cb = onCacheKeysInvalidated ?: return
        runCatching { cb(keys) }
    }

    private fun notifyCacheKeyInvalidated(cacheKey: String) {
        if (cacheKey.isBlank()) return
        notifyCacheKeysInvalidated(setOf(cacheKey))
    }

    private fun isOnMainThread(): Boolean {
        if (inDbWriteLane.get() == true) return false
        mainThreadProvider?.let { return it() }
        return runCatching {
            val main = Looper.getMainLooper()
            main != null && Looper.myLooper() === main
        }.getOrDefault(false)
    }

    private fun incrementLocalPathRef(localPath: String) {
        if (localPath.isEmpty()) return
        localPathRefCounts.compute(localPath) { _, current -> (current ?: 0) + 1 }
    }

    private fun decrementLocalPathRef(localPath: String) {
        if (localPath.isEmpty()) return
        localPathRefCounts.compute(localPath) { _, current ->
            val next = (current ?: 0) - 1
            if (next <= 0) null else next
        }
    }

    private fun enqueueTouchUpdate(cacheKey: String, nowMs: Long) {
        pendingTouchUpdates[cacheKey] = nowMs
        synchronized(touchFlushLock) {
            if (touchFlushJob?.isActive == true) return
            touchFlushJob = bgScope.launch {
                delay(TOUCH_FLUSH_DEBOUNCE_MS)
                val batch = drainPendingTouchUpdates()
                if (batch.isNotEmpty()) {
                    enqueueDbWrite { store.touchMediaEntriesBatch(batch) }
                }
            }
        }
    }

    private fun drainPendingTouchUpdates(): Map<String, Long> {
        if (pendingTouchUpdates.isEmpty()) return emptyMap()
        val drained = HashMap<String, Long>(pendingTouchUpdates.size)
        val iter = pendingTouchUpdates.entries.iterator()
        while (iter.hasNext()) {
            val (k, v) = iter.next()
            if (pendingTouchUpdates.remove(k, v)) {
                drained[k] = v
            }
        }
        return drained
    }

    private fun stableIdentityForUrl(url: String): String {
        if (url.isBlank() || isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) return ""
        return MediaCacheKey.strictUrlIdentity(url)
    }

    private fun indexEntryByIdentity(entry: MediaCacheEntry) {
        if (!isHashIndexedImageCategory(entry.category)) return
        val identity = stableIdentityForUrl(entry.sourceUrl)
        if (identity.isEmpty()) return
        if (entry.cacheKey.endsWith(":thumb720")) {
            thumbnailIdentityToCacheKey[identity] = entry.cacheKey
        } else if (!entry.cacheKey.endsWith(":vposter")) {
            originalIdentityToCacheKey[identity] = entry.cacheKey
        }
    }

    private fun unindexEntryByIdentity(entry: MediaCacheEntry) {
        if (!isHashIndexedImageCategory(entry.category)) return
        val identity = stableIdentityForUrl(entry.sourceUrl)
        if (identity.isEmpty()) return
        if (entry.cacheKey.endsWith(":thumb720")) {
            thumbnailIdentityToCacheKey.remove(identity, entry.cacheKey)
        } else if (!entry.cacheKey.endsWith(":vposter")) {
            originalIdentityToCacheKey.remove(identity, entry.cacheKey)
        }
    }

    private fun recordUrlMapping(cleanUrl: String, cacheKey: String) {
        if (cleanUrl.isBlank()) return
        if (!isDerivedPreviewCacheKey(cacheKey)) {
            urlToCacheKey[cleanUrl] = cacheKey
        } else {
            urlToCacheKey.putIfAbsent(cleanUrl, cacheKey)
        }
    }

    private fun indexEntryByMessage(entry: MediaCacheEntry) {
        messageToCacheKeys.add(entry.roomId, entry.messageId, entry.cacheKey)
    }

    private fun unindexEntryByMessage(entry: MediaCacheEntry) {
        messageToCacheKeys.remove(entry.roomId, entry.messageId, entry.cacheKey)
    }

    private fun ensureIndexLoaded() {
        if (indexLoaded) return
        indexRwLock.readLock().lock()
        try {
            ensureIndexLoadedHoldingReadLock()
        } finally {
            indexRwLock.readLock().unlock()
        }
    }

    private fun ensureIndexLoadedHoldingReadLock() {
        if (indexLoaded) return
        synchronized(indexScanLock) {
            if (indexLoaded) return
            // Execute full-table SQLite reads OUTSIDE indexLoadLock so concurrent single-row
            // avatar/image hits calling trackMemoryEntry() return in <1ms without lock convoy.
            val entries = store.listAllMediaEntries()
            val probes = store.listAllMediaProbes(limit = INITIAL_IN_MEMORY_PROBE_LIMIT)
            synchronized(indexLoadLock) {
                if (indexLoaded) return
                for (entry in entries) {
                    // 避免启动异步加载的旧 SQLite 快照复活已删除或正在异步删除的条目，或覆盖更新的内存状态
                    if (entry.cacheKey in removedBeforeIndexLoad ||
                        pendingDeletedKeys.containsKey(entry.cacheKey) ||
                        memoryIndex.containsKey(entry.cacheKey)
                    ) {
                        continue
                    }
                    trackMemoryEntryUnlockedWithPrevious(entry)
                }
                for (probe in probes) {
                    if (probe.identity.isNotBlank()) {
                        probeCache.putIfAbsent(probe.identity, probe)
                    }
                }
                removedBeforeIndexLoad.clear()
                indexLoaded = true
            }
        }
    }

    private fun trackMemoryEntryUnlockedWithPrevious(entry: MediaCacheEntry): Pair<MediaCacheEntry, MediaCacheEntry?> {
        val cleanUrl = sanitizeSourceUrl(entry.sourceUrl)
        val canonicalMime = internCommonMimeType(entry.mimeType)
        val tracked = if (cleanUrl == entry.sourceUrl && canonicalMime === entry.mimeType) {
            entry
        } else {
            entry.copy(sourceUrl = cleanUrl, mimeType = canonicalMime)
        }
        val previous = memoryIndex.put(tracked.cacheKey, tracked)
        if (previous == null) {
            incrementLocalPathRef(tracked.localPath)
        } else if (previous.localPath != tracked.localPath) {
            decrementLocalPathRef(previous.localPath)
            incrementLocalPathRef(tracked.localPath)
        }
        if (previous != null && (previous.roomId != tracked.roomId || previous.messageId != tracked.messageId)) {
            unindexEntryByMessage(previous)
        }
        indexEntryByMessage(tracked)
        if (previous != null && previous.sourceUrl != cleanUrl) {
            if (previous.sourceUrl.isNotBlank()) {
                urlToCacheKey.remove(previous.sourceUrl, tracked.cacheKey)
            }
            unindexEntryByIdentity(previous)
        }
        recordUrlMapping(cleanUrl, tracked.cacheKey)
        indexEntryByIdentity(tracked)
        return tracked to previous
    }

    private fun emitPostTrackNotifications(tracked: MediaCacheEntry) {
        val cleanUrl = tracked.sourceUrl
        if (!tracked.cacheKey.endsWith(":thumb720") && !tracked.cacheKey.endsWith(":vposter")) {
            val identity = stableIdentityForUrl(cleanUrl)
            if (identity.isNotEmpty() && isHashIndexedImageCategory(tracked.category)) {
                val isGif = tracked.mimeType.equals("image/gif", ignoreCase = true)
                val existingProbe = probeCache[identity]
                val resolvedSize = tracked.sizeBytes.takeIf { it > 0L } ?: existingProbe?.contentLengthBytes
                val resolvedExceeds = QqImageUrlPolicy.exceedsAutoDownloadGifLimit(resolvedSize)
                if (isGif && (existingProbe == null ||
                        !existingProbe.isGif ||
                        existingProbe.contentLengthBytes != resolvedSize ||
                        existingProbe.exceedsAutoDownloadGifLimit != resolvedExceeds)
                ) {
                    val updated = RemoteImageProbeInfo(
                        identity = identity,
                        isGif = true,
                        contentLengthBytes = resolvedSize,
                        exceedsAutoDownloadGifLimit = resolvedExceeds,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    putProbeInMemory(identity, updated)
                    enqueueDbWrite { store.upsertMediaProbe(updated) }
                    probeUpdatedBus.tryEmit(identity)
                }
            }
            originalCachedBus.tryEmit(tracked.cacheKey to tracked.sourceUrl)
        }
    }

    private fun trackMemoryEntry(entry: MediaCacheEntry): MediaCacheEntry? {
        val tracked: MediaCacheEntry
        val previous: MediaCacheEntry?
        indexRwLock.readLock().lock()
        try {
            synchronized(indexLoadLock) {
                if (!indexLoaded) {
                    removedBeforeIndexLoad.remove(entry.cacheKey)
                }
                pendingDeletedKeys.remove(entry.cacheKey)
                val pair = trackMemoryEntryUnlockedWithPrevious(entry)
                tracked = pair.first
                previous = pair.second
            }
        } finally {
            indexRwLock.readLock().unlock()
        }
        emitPostTrackNotifications(tracked)
        return previous
    }

    private fun trackLoadedDbEntryIfLive(entry: MediaCacheEntry): MediaCacheEntry? {
        indexRwLock.readLock().lock()
        try {
            synchronized(indexLoadLock) {
                if (pendingDeletedKeys.containsKey(entry.cacheKey)) return null
                if (!indexLoaded && entry.cacheKey in removedBeforeIndexLoad) return null
                memoryIndex[entry.cacheKey]?.let { return it }
                return trackMemoryEntryUnlockedWithPrevious(entry).first
            }
        } finally {
            indexRwLock.readLock().unlock()
        }
    }

    private fun untrackMemoryEntryUnlocked(cacheKey: String) {
        val removed = memoryIndex.remove(cacheKey)
        pendingTouchUpdates.remove(cacheKey)
        if (removed != null) {
            decrementLocalPathRef(removed.localPath)
            unindexEntryByMessage(removed)
            if (removed.sourceUrl.isNotBlank()) {
                urlToCacheKey.remove(removed.sourceUrl, cacheKey)
            }
            unindexEntryByIdentity(removed)
        }
    }

    private fun untrackMemoryEntry(cacheKey: String) {
        indexRwLock.readLock().lock()
        try {
            synchronized(indexLoadLock) {
                if (!indexLoaded) {
                    removedBeforeIndexLoad.add(cacheKey)
                }
                untrackMemoryEntryUnlocked(cacheKey)
            }
        } finally {
            indexRwLock.readLock().unlock()
        }
    }

    private fun markPendingDelete(cacheKey: String): Long {
        indexRwLock.readLock().lock()
        try {
            synchronized(indexLoadLock) {
                val token = ++deleteTokenSeq
                pendingDeletedKeys[cacheKey] = token
                if (!indexLoaded) {
                    removedBeforeIndexLoad.add(cacheKey)
                }
                untrackMemoryEntryUnlocked(cacheKey)
                return token
            }
        } finally {
            indexRwLock.readLock().unlock()
        }
    }

    private fun clearPendingDelete(cacheKey: String, token: Long) {
        synchronized(indexLoadLock) {
            if (pendingDeletedKeys.remove(cacheKey, token) && !indexLoaded) {
                removedBeforeIndexLoad.add(cacheKey)
            }
        }
    }

    private fun isPendingDeleted(cacheKey: String): Boolean = pendingDeletedKeys.containsKey(cacheKey)

    private fun peekLiveMemoryEntry(cacheKey: String): MediaCacheEntry? {
        if (cacheKey.isBlank() || pendingDeletedKeys.containsKey(cacheKey)) return null
        return memoryIndex[cacheKey]
    }

    private fun hasOtherLiveEntryMatchingFileSize(
        localPath: String,
        actualSizeBytes: Long,
        excludeCacheKey: String,
    ): Boolean {
        if (localPath.isBlank()) return false
        if (localPath in inFlightTargetPaths) return true
        val loaded: Boolean
        val matchedInMem: Boolean
        indexRwLock.readLock().lock()
        try {
            synchronized(indexLoadLock) {
                loaded = indexLoaded
                matchedInMem = (localPathRefCounts[localPath] ?: 0) > 0 && memoryIndex.values.any { entry ->
                    entry.cacheKey != excludeCacheKey &&
                        !pendingDeletedKeys.containsKey(entry.cacheKey) &&
                        entry.localPath == localPath &&
                        (entry.sizeBytes <= 0L || entry.sizeBytes == actualSizeBytes)
                }
            }
        } finally {
            indexRwLock.readLock().unlock()
        }
        if (matchedInMem) return true
        if (!loaded) {
            val dbEntries = store.listMediaEntriesByLocalPath(localPath)
            return dbEntries.any { entry ->
                entry.cacheKey != excludeCacheKey &&
                    !isPendingDeleted(entry.cacheKey) &&
                    (entry.sizeBytes <= 0L || entry.sizeBytes == actualSizeBytes)
            }
        }
        return false
    }

    private fun verifyEntryFileOffMain(cacheKey: String, localPath: String, expectedSizeBytes: Long) {
        val current = peekLiveMemoryEntry(cacheKey)
        if (current == null || current.localPath != localPath || current.sizeBytes != expectedSizeBytes) {
            return
        }
        val file = resolveLocalFile(localPath)
        val actualSize = if (file.exists() && file.isFile) file.length() else -1L
        if (actualSize > 0L && (expectedSizeBytes <= 0L || actualSize == expectedSizeBytes)) {
            verifiedFilePaths[localPath] = VerifiedFileMeta(actualSize, System.currentTimeMillis())
            return
        }
        val latest = peekLiveMemoryEntry(cacheKey)
        if (latest == null || latest.localPath != localPath || latest.sizeBytes != expectedSizeBytes) {
            return
        }
        val deleteToken = markPendingDelete(cacheKey)
        notifyCacheKeyInvalidated(cacheKey)
        val shouldDeleteDisk = actualSize > 0L && !hasOtherLiveEntryMatchingFileSize(
            localPath = localPath,
            actualSizeBytes = actualSize,
            excludeCacheKey = cacheKey,
        )
        if (actualSize <= 0L || shouldDeleteDisk) {
            verifiedFilePaths.remove(localPath)
            if (shouldDeleteDisk) {
                runCatching { file.delete() }
            }
        } else {
            verifiedFilePaths[localPath] = VerifiedFileMeta(actualSize, System.currentTimeMillis())
        }
        enqueueDbWrite {
            try {
                store.deleteMediaEntries(listOf(cacheKey))
            } finally {
                clearPendingDelete(cacheKey, deleteToken)
            }
        }
    }

    fun resolveLocalFile(localPath: String): File = File(mediaRootDir, localPath)

    fun getCachedFile(cacheKey: String, touchAccess: Boolean = true): File? {
        if (cacheKey.isBlank()) return null
        val onMain = isOnMainThread()
        val entry = peekLiveMemoryEntry(cacheKey) ?: if (!indexLoaded && !onMain && !isPendingDeleted(cacheKey)) {
            store.getMediaEntry(cacheKey)?.let(::trackLoadedDbEntryIfLive)
        } else {
            null
        } ?: return null
        val file = resolveLocalFile(entry.localPath)
        val now = System.currentTimeMillis()
        val cachedMeta = verifiedFilePaths[entry.localPath]
        val verifiedFresh = cachedMeta != null && now - cachedMeta.verifiedAtMs < FILE_VERIFY_TTL_MS
        val cachedSizeMismatch = verifiedFresh && entry.sizeBytes > 0L && cachedMeta!!.sizeBytes != entry.sizeBytes
        if (!verifiedFresh || cachedSizeMismatch) {
            if (onMain && entry.sizeBytes > 0L && !cachedSizeMismatch) {
                // Avoid blocking the UI thread with synchronous stat() syscalls; verify lazily off-thread
                bgScope.launch {
                    verifyEntryFileOffMain(cacheKey, entry.localPath, entry.sizeBytes)
                }
            } else if (onMain && cachedSizeMismatch) {
                val deleteToken = markPendingDelete(cacheKey)
                notifyCacheKeyInvalidated(cacheKey)
                enqueueDbWrite {
                    try {
                        val actualSize = if (file.exists() && file.isFile) file.length() else -1L
                        store.deleteMediaEntries(listOf(cacheKey))
                        if (actualSize > 0L && !hasOtherLiveEntryMatchingFileSize(entry.localPath, actualSize, cacheKey)) {
                            verifiedFilePaths.remove(entry.localPath)
                            runCatching { file.delete() }
                        } else if (actualSize <= 0L) {
                            verifiedFilePaths.remove(entry.localPath)
                        }
                    } finally {
                        clearPendingDelete(cacheKey, deleteToken)
                    }
                }
                return null
            } else {
                val actualSize = if (file.exists() && file.isFile) file.length() else -1L
                if (actualSize <= 0L) {
                    verifiedFilePaths.remove(entry.localPath)
                    val deleteToken = markPendingDelete(cacheKey)
                    notifyCacheKeyInvalidated(cacheKey)
                    enqueueDbWrite {
                        try {
                            store.deleteMediaEntries(listOf(cacheKey))
                        } finally {
                            clearPendingDelete(cacheKey, deleteToken)
                        }
                    }
                    return null
                }
                if (entry.sizeBytes > 0L && actualSize != entry.sizeBytes) {
                    val deleteToken = markPendingDelete(cacheKey)
                    notifyCacheKeyInvalidated(cacheKey)
                    val shouldDeleteDiskFile = !hasOtherLiveEntryMatchingFileSize(
                        localPath = entry.localPath,
                        actualSizeBytes = actualSize,
                        excludeCacheKey = cacheKey,
                    )
                    if (shouldDeleteDiskFile) {
                        verifiedFilePaths.remove(entry.localPath)
                        runCatching { file.delete() }
                    } else {
                        verifiedFilePaths[entry.localPath] = VerifiedFileMeta(actualSize, now)
                    }
                    enqueueDbWrite {
                        try {
                            store.deleteMediaEntries(listOf(cacheKey))
                        } finally {
                            clearPendingDelete(cacheKey, deleteToken)
                        }
                    }
                    return null
                }
                verifiedFilePaths[entry.localPath] = VerifiedFileMeta(actualSize, now)
            }
        }
        if (touchAccess && now - entry.lastAccessedAt > TOUCH_THROTTLE_MS) {
            if (memoryIndex.replace(cacheKey, entry, entry.copy(lastAccessedAt = now))) {
                enqueueTouchUpdate(cacheKey, now)
            }
        }
        return file
    }

    fun getCachedFileByUrl(url: String, touchAccess: Boolean = true): File? {
        if (url.isBlank() || isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) return null
        val onMain = isOnMainThread()
        val memHit = urlToCacheKey[url]?.let(::peekLiveMemoryEntry)
        val entry = memHit ?: if (!indexLoaded && !onMain) {
            store.getMediaEntryByUrl(url)?.let(::trackLoadedDbEntryIfLive)
        } else {
            null
        } ?: return null
        return getCachedFile(entry.cacheKey, touchAccess = touchAccess)
    }

    private fun isDerivedPreviewCacheKey(cacheKey: String): Boolean =
        cacheKey.endsWith(":thumb720") || cacheKey.endsWith(":vposter")

    internal fun getCachedOriginalFileByUrl(url: String, touchAccess: Boolean = false): File? {
        if (url.isBlank() || isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) return null
        val onMain = isOnMainThread()
        val memHit = urlToCacheKey[url]?.let(::peekLiveMemoryEntry)?.takeUnless { isDerivedPreviewCacheKey(it.cacheKey) }
            ?: stableIdentityForUrl(url).takeIf { it.isNotEmpty() }
                ?.let { originalIdentityToCacheKey[it] }
                ?.let(::peekLiveMemoryEntry)
                ?.takeUnless { isDerivedPreviewCacheKey(it.cacheKey) }
        val entry = memHit ?: if (!indexLoaded && !onMain) {
            store.getNonDerivedMediaEntryByUrl(url)
                ?.takeUnless { isDerivedPreviewCacheKey(it.cacheKey) }
                ?.let(::trackLoadedDbEntryIfLive)
        } else {
            null
        } ?: return null
        return getCachedFile(entry.cacheKey, touchAccess = touchAccess)
    }

    private fun findCachedOriginalEntryByUrl(url: String): MediaCacheEntry? {
        if (url.isBlank() || isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) return null
        ensureIndexLoaded()
        val orig = QqImageUrlPolicy.toOriginalUrl(url)
        val candidates = if (orig != url) listOf(orig, url) else listOf(url)
        for (candidate in candidates) {
            val hit = urlToCacheKey[candidate]?.let(::peekLiveMemoryEntry)
                ?.takeUnless { isDerivedPreviewCacheKey(it.cacheKey) }
                ?.takeIf { isHashIndexedImageCategory(it.category) }
            if (hit != null && getCachedFile(hit.cacheKey, touchAccess = false) != null) {
                return hit
            }
        }
        val identity = stableIdentityForUrl(url)
        if (identity.isNotEmpty()) {
            val idHit = originalIdentityToCacheKey[identity]?.let(::peekLiveMemoryEntry)
                ?.takeUnless { isDerivedPreviewCacheKey(it.cacheKey) }
                ?.takeIf { isHashIndexedImageCategory(it.category) }
            if (idHit != null && getCachedFile(idHit.cacheKey, touchAccess = false) != null) {
                return idHit
            }
        }
        return null
    }

    private fun findCachedThumbnailEntryByUrl(url: String): MediaCacheEntry? {
        if (url.isBlank() || isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) return null
        ensureIndexLoaded()
        val thumb = QqImageUrlPolicy.toThumbnailUrl(url)
        if (thumb != url) {
            val hit = urlToCacheKey[thumb]?.let(::peekLiveMemoryEntry)
                ?.takeIf { isHashIndexedImageCategory(it.category) }
            if (hit != null && getCachedFile(hit.cacheKey, touchAccess = false) != null) {
                return hit
            }
        }
        val identity = stableIdentityForUrl(url)
        if (identity.isNotEmpty()) {
            val idHit = thumbnailIdentityToCacheKey[identity]?.let(::peekLiveMemoryEntry)
                ?.takeIf { isHashIndexedImageCategory(it.category) }
            if (idHit != null && getCachedFile(idHit.cacheKey, touchAccess = false) != null) {
                return idHit
            }
        }
        return null
    }

    fun getCachedOriginalFile(cacheKey: String?, url: String, touchAccess: Boolean = false): File? {
        cacheKey?.takeIf { it.isNotBlank() && !isDerivedPreviewCacheKey(it) }?.let { key ->
            getCachedFile(key, touchAccess = touchAccess)?.let { return it }
        }
        val orig = QqImageUrlPolicy.toOriginalUrl(url)
        if (orig != url) {
            getCachedOriginalFileByUrl(orig, touchAccess = touchAccess)?.let { return it }
            return null
        }
        getCachedOriginalFileByUrl(url, touchAccess = touchAccess)?.let { return it }
        return null
    }

    fun getCachedThumbnailFile(cacheKey: String?, url: String, touchAccess: Boolean = false): File? {
        cacheKey?.takeIf { it.isNotBlank() }?.let { key ->
            getCachedFile(MediaCacheKey.thumbnailKeyFor(key), touchAccess = touchAccess)?.let { return it }
        }
        val thumb = QqImageUrlPolicy.toThumbnailUrl(url)
        if (thumb != url) {
            getCachedFileByUrl(thumb, touchAccess = touchAccess)?.let { return it }
        }
        val identity = stableIdentityForUrl(url)
        if (identity.isNotEmpty()) {
            val onMain = isOnMainThread()
            if (!onMain) ensureIndexLoaded()
            val idKey = thumbnailIdentityToCacheKey[identity]
            if (idKey != null) {
                getCachedFile(idKey, touchAccess = touchAccess)?.let { return it }
            }
        }
        return null
    }

    fun hasCachedOriginal(cacheKey: String?, url: String): Boolean =
        getCachedOriginalFile(cacheKey, url, touchAccess = false) != null

    fun peekHasCachedOriginal(cacheKey: String?, url: String): Boolean {
        cacheKey?.takeIf { it.isNotBlank() && !isDerivedPreviewCacheKey(it) }?.let { key ->
            val entry = peekLiveMemoryEntry(key)
            if (entry != null && entry.sizeBytes > 0L) return true
        }
        val targetUrl = QqImageUrlPolicy.toOriginalUrl(url).ifBlank { url }
        if (targetUrl.isBlank() || isInlineDataUri(targetUrl) || targetUrl.length > MAX_SOURCE_URL_LENGTH) {
            return false
        }
        val entry = urlToCacheKey[targetUrl]?.let(::peekLiveMemoryEntry)
            ?: stableIdentityForUrl(targetUrl).takeIf { it.isNotEmpty() }
                ?.let { originalIdentityToCacheKey[it] }
                ?.let(::peekLiveMemoryEntry)
            ?: return false
        return !isDerivedPreviewCacheKey(entry.cacheKey) && entry.sizeBytes > 0L
    }

    fun peekCachedEntryByUrl(url: String): MediaCacheEntry? {
        if (url.isBlank() || isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) return null
        urlToCacheKey[url]?.let(::peekLiveMemoryEntry)?.let { return it }
        val orig = QqImageUrlPolicy.toOriginalUrl(url)
        if (orig != url) {
            urlToCacheKey[orig]?.let(::peekLiveMemoryEntry)?.let { return it }
        }
        val identity = stableIdentityForUrl(url)
        if (identity.isNotEmpty()) {
            originalIdentityToCacheKey[identity]?.let(::peekLiveMemoryEntry)?.let { return it }
            thumbnailIdentityToCacheKey[identity]?.let(::peekLiveMemoryEntry)?.let { return it }
        }
        return null
    }

    fun peekCachedEntry(cacheKey: String): MediaCacheEntry? = peekLiveMemoryEntry(cacheKey)

    fun peekProbeInfo(url: String): RemoteImageProbeInfo? {
        val identity = stableIdentityForUrl(url)
        if (identity.isEmpty()) return null
        return probeCache[identity]
    }

    fun getProbeInfo(url: String): RemoteImageProbeInfo? {
        val identity = stableIdentityForUrl(url)
        if (identity.isEmpty()) return null
        probeCache[identity]?.let { return it }
        val fromDb = store.getMediaProbe(identity) ?: return null
        putProbeInMemoryIfAbsent(identity, fromDb)
        return fromDb
    }

    fun observeProbeUpdated(url: String): Flow<Unit> = flow {
        val targetIdentity = stableIdentityForUrl(url)
        if (targetIdentity.isEmpty()) return@flow
        probeUpdatedBus.collect { updatedIdentity ->
            if (updatedIdentity == targetIdentity) {
                emit(Unit)
            }
        }
    }

    private fun recordProbeInfo(
        url: String,
        isGif: Boolean,
        contentLengthBytes: Long?,
        exceedsAutoDownloadGifLimit: Boolean,
    ): RemoteImageProbeInfo? {
        val identity = stableIdentityForUrl(url)
        if (identity.isEmpty()) return null
        val info = RemoteImageProbeInfo(
            identity = identity,
            isGif = isGif,
            contentLengthBytes = contentLengthBytes?.takeIf { it > 0L },
            exceedsAutoDownloadGifLimit = exceedsAutoDownloadGifLimit,
            updatedAtMs = System.currentTimeMillis(),
        )
        val prev = putProbeInMemory(identity, info)
        if (prev == null ||
            prev.isGif != info.isGif ||
            prev.contentLengthBytes != info.contentLengthBytes ||
            prev.exceedsAutoDownloadGifLimit != info.exceedsAutoDownloadGifLimit
        ) {
            enqueueDbWrite { store.upsertMediaProbe(info) }
            probeUpdatedBus.tryEmit(identity)
        }
        return info
    }

    fun getCachedEntryByUrl(url: String): MediaCacheEntry? {
        if (url.isBlank() || isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) return null
        ensureIndexLoaded()
        val direct = urlToCacheKey[url]?.let(::peekLiveMemoryEntry)
        if (direct != null) return direct
        val orig = QqImageUrlPolicy.toOriginalUrl(url)
        if (orig != url) {
            urlToCacheKey[orig]?.let(::peekLiveMemoryEntry)?.let { return it }
        }
        val identity = stableIdentityForUrl(url)
        if (identity.isNotEmpty()) {
            originalIdentityToCacheKey[identity]?.let(::peekLiveMemoryEntry)?.let { return it }
            thumbnailIdentityToCacheKey[identity]?.let(::peekLiveMemoryEntry)?.let { return it }
        }
        return if (!indexLoaded) {
            store.getMediaEntryByUrl(url)?.let(::trackLoadedDbEntryIfLive)
                ?: orig.takeIf { it != url }?.let { store.getMediaEntryByUrl(it)?.let(::trackLoadedDbEntryIfLive) }
        } else {
            null
        }
    }

    fun getCachedEntry(cacheKey: String): MediaCacheEntry? {
        if (cacheKey.isBlank() || isPendingDeleted(cacheKey)) return null
        ensureIndexLoaded()
        return peekLiveMemoryEntry(cacheKey) ?: if (!indexLoaded) {
            store.getMediaEntry(cacheKey)?.let(::trackLoadedDbEntryIfLive)
        } else {
            null
        }
    }

    private fun exactMessageEntriesFor(roomId: Long, messageId: String): List<MediaCacheEntry> {
        if (roomId == 0L || messageId.isBlank()) return emptyList()
        val result = ArrayList<MediaCacheEntry>(2)
        messageToCacheKeys.forEachExact(roomId, messageId) { k ->
            peekLiveMemoryEntry(k)?.let(result::add)
        }
        return result
    }

    private fun duplicateMessageEntriesFor(roomId: Long, messageId: String): List<MediaCacheEntry> {
        if (roomId == 0L || messageId.isBlank()) return emptyList()
        val fallback = ArrayList<MediaCacheEntry>(2)
        messageToCacheKeys.forEachDuplicateMessage(roomId, messageId) { k ->
            peekLiveMemoryEntry(k)?.let(fallback::add)
        }
        return fallback
    }

    fun peekCachedFileForMessageFile(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        resolvedUrl: String = file.url,
    ): MediaCacheEntry? {
        val primaryKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        peekLiveMemoryEntry(primaryKey)?.takeIf { it.sizeBytes > 0L }?.let { return it }
        val cleanResolved = resolvedUrl.trim()
        if (cleanResolved.isNotBlank() && cleanResolved != file.url) {
            val resolvedKey = MediaCacheKey.forMessageFile(roomId, messageId, file.copy(url = cleanResolved))
            peekLiveMemoryEntry(resolvedKey)?.takeIf { it.sizeBytes > 0L }?.let { return it }
        }
        if (cleanResolved.startsWith("http://", ignoreCase = true) ||
            cleanResolved.startsWith("https://", ignoreCase = true)
        ) {
            urlToCacheKey[cleanResolved]?.let(::peekLiveMemoryEntry)
                ?.takeIf { !isDerivedPreviewCacheKey(it.cacheKey) && it.sizeBytes > 0L }
                ?.let { return it }
        }
        if (roomId == 0L || messageId.isBlank() || file.isImage) return null
        return MediaCacheKey.selectMatchingMessageMediaEntry(
            entries = exactMessageEntriesFor(roomId, messageId),
            roomId = roomId,
            messageId = messageId,
            file = file,
        ) ?: MediaCacheKey.selectMatchingMessageMediaEntry(
            entries = duplicateMessageEntriesFor(roomId, messageId),
            roomId = roomId,
            messageId = messageId,
            file = file,
        )
    }

    fun getCachedFileForMessageFile(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        resolvedUrl: String = file.url,
        touchAccess: Boolean = true,
    ): File? {
        val primaryKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        getCachedFile(primaryKey, touchAccess = touchAccess)?.let { return it }

        val cleanResolved = resolvedUrl.trim()
        if (cleanResolved.isNotBlank() && cleanResolved != file.url) {
            val resolvedKey = MediaCacheKey.forMessageFile(roomId, messageId, file.copy(url = cleanResolved))
            if (resolvedKey != primaryKey) {
                getCachedFile(resolvedKey, touchAccess = touchAccess)?.let { cached ->
                    if (roomId != 0L && messageId.isNotBlank()) {
                        aliasCachedEntry(resolvedKey, primaryKey, roomId, messageId, cleanResolved)
                        if (file.isVideo) {
                            aliasCachedEntry(
                                MediaCacheKey.videoPosterKeyFor(resolvedKey),
                                MediaCacheKey.videoPosterKeyFor(primaryKey),
                                roomId,
                                messageId,
                                "",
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
            getCachedOriginalFileByUrl(cleanResolved, touchAccess = touchAccess)?.let { return it }
        }
        if (file.url.isNotBlank() &&
            file.url != cleanResolved &&
            (file.url.startsWith("http://", ignoreCase = true) || file.url.startsWith("https://", ignoreCase = true))
        ) {
            getCachedOriginalFileByUrl(file.url, touchAccess = touchAccess)?.let { return it }
        }

        if (roomId == 0L || messageId.isBlank() || file.isImage) return null
        if (!isOnMainThread()) ensureIndexLoaded()
        val matched = MediaCacheKey.selectMatchingMessageMediaEntry(
            entries = exactMessageEntriesFor(roomId, messageId),
            roomId = roomId,
            messageId = messageId,
            file = file,
        ) ?: MediaCacheKey.selectMatchingMessageMediaEntry(
            entries = duplicateMessageEntriesFor(roomId, messageId),
            roomId = roomId,
            messageId = messageId,
            file = file,
        ) ?: return null
        val cached = getCachedFile(matched.cacheKey, touchAccess = touchAccess) ?: return null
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
            )
            if (file.isVideo) {
                aliasCachedEntry(
                    fromKey = MediaCacheKey.videoPosterKeyFor(matched.cacheKey),
                    toKey = MediaCacheKey.videoPosterKeyFor(primaryKey),
                    roomId = roomId,
                    messageId = messageId,
                    sourceUrl = "",
                )
            }
        }
        return cached
    }

    fun peekCachedPosterForMessageVideo(
        roomId: Long,
        messageId: String,
        file: MessageFile,
    ): MediaCacheEntry? {
        val videoKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        val posterKey = MediaCacheKey.videoPosterKeyFor(videoKey)
        peekLiveMemoryEntry(posterKey)?.takeIf { it.sizeBytes > 0L }?.let { return it }
        if (roomId == 0L || messageId.isBlank() || !file.isVideo) return null
        fun findPoster(entries: List<MediaCacheEntry>): MediaCacheEntry? =
            MediaCacheKey.selectMatchingMessageMediaEntry(entries, roomId, messageId, file)
                ?.let { matchedVideo -> peekLiveMemoryEntry(MediaCacheKey.videoPosterKeyFor(matchedVideo.cacheKey)) }
                ?.takeIf { it.sizeBytes > 0L }
                ?: MediaCacheKey.selectMatchingMessageVideoPosterEntry(entries, roomId, messageId, file)

        return findPoster(exactMessageEntriesFor(roomId, messageId))
            ?: findPoster(duplicateMessageEntriesFor(roomId, messageId))
    }

    fun getCachedPosterForMessageVideo(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        touchAccess: Boolean = false,
    ): File? {
        val videoKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        val posterKey = MediaCacheKey.videoPosterKeyFor(videoKey)
        getCachedFile(posterKey, touchAccess = touchAccess)?.let { return it }
        if (roomId == 0L || messageId.isBlank() || !file.isVideo) return null
        if (!isOnMainThread()) ensureIndexLoaded()
        fun findPoster(entries: List<MediaCacheEntry>): MediaCacheEntry? =
            MediaCacheKey.selectMatchingMessageMediaEntry(entries, roomId, messageId, file)
                ?.let { matchedVideo -> peekLiveMemoryEntry(MediaCacheKey.videoPosterKeyFor(matchedVideo.cacheKey)) }
                ?: MediaCacheKey.selectMatchingMessageVideoPosterEntry(entries, roomId, messageId, file)

        val matchedPoster = findPoster(exactMessageEntriesFor(roomId, messageId))
            ?: findPoster(duplicateMessageEntriesFor(roomId, messageId))
            ?: return null
        val cached = getCachedFile(matchedPoster.cacheKey, touchAccess = touchAccess) ?: return null
        if (matchedPoster.cacheKey != posterKey) {
            aliasCachedEntry(
                fromKey = matchedPoster.cacheKey,
                toKey = posterKey,
                roomId = roomId,
                messageId = messageId,
                sourceUrl = "",
            )
        }
        return cached
    }

    fun isCached(cacheKey: String): Boolean = peekLiveMemoryEntry(cacheKey) != null

    private fun appendCollisionSuffix(baseFileName: String, suffix: String): String {
        val dotIdx = baseFileName.lastIndexOf('.')
        val stem = if (dotIdx > 0) baseFileName.substring(0, dotIdx) else baseFileName
        val extPart = if (dotIdx > 0) baseFileName.substring(dotIdx) else ""
        // Preserve MediaCacheKey.matchesOwnedLocalFileName invariants:
        // "<hash8>_<stem>.<ext>" -> "<hash8>_<stem>_<suffix>.<ext>"
        // "<hash20>.<ext>"       -> "<hash20>.<suffix>.<ext>"
        val sep = if (stem.contains('_')) "_" else "."
        return "$stem$sep$suffix$extPart"
    }

    private fun isLocalPathReferencedByOther(
        localPath: String,
        excludeCacheKey: String,
        secondExcludeKey: String? = null,
        allowStoreLookup: Boolean = true,
    ): Boolean {
        if (localPath.isBlank()) return false
        val loaded: Boolean
        val referencedInMem: Boolean
        indexRwLock.readLock().lock()
        try {
            synchronized(indexLoadLock) {
                loaded = indexLoaded
                val refCount = localPathRefCounts[localPath] ?: 0
                if (refCount <= 0) {
                    referencedInMem = false
                } else {
                    var selfCount = 0
                    if (memoryIndex[excludeCacheKey]?.localPath == localPath) selfCount++
                    if (secondExcludeKey != null &&
                        secondExcludeKey != excludeCacheKey &&
                        memoryIndex[secondExcludeKey]?.localPath == localPath
                    ) {
                        selfCount++
                    }
                    referencedInMem = refCount > selfCount
                }
            }
        } finally {
            indexRwLock.readLock().unlock()
        }
        if (referencedInMem) return true
        if (!loaded && allowStoreLookup) {
            if (secondExcludeKey == null || secondExcludeKey == excludeCacheKey) {
                return store.hasOtherMediaEntryForLocalPath(localPath, excludeCacheKey)
            }
            return store.listMediaEntriesByLocalPath(localPath).any { entry ->
                entry.cacheKey != excludeCacheKey &&
                    entry.cacheKey != secondExcludeKey &&
                    !isPendingDeleted(entry.cacheKey)
            }
        }
        return false
    }

    private fun isLocalPathReferencedByAny(
        localPath: String,
        allowStoreLookup: Boolean = true,
    ): Boolean {
        if (localPath.isBlank()) return false
        if (localPath in inFlightTargetPaths) return true
        val loaded: Boolean
        val referencedInMem: Boolean
        indexRwLock.readLock().lock()
        try {
            synchronized(indexLoadLock) {
                loaded = indexLoaded
                referencedInMem = (localPathRefCounts[localPath] ?: 0) > 0
            }
        } finally {
            indexRwLock.readLock().unlock()
        }
        if (referencedInMem) return true
        if (!loaded && allowStoreLookup) {
            return store.listMediaEntriesByLocalPath(localPath).any { !isPendingDeleted(it.cacheKey) }
        }
        return false
    }

    private fun allocateCollisionSafeTarget(
        cacheKey: String,
        dirName: String,
        baseFileName: String,
        catDir: File,
        allowStoreLookup: Boolean,
        additionalForbiddenPath: String? = null,
    ): AllocatedTarget = synchronized(targetPathAllocLock) {
        fun isPathTaken(relPath: String, file: File): Boolean {
            if (additionalForbiddenPath != null && relPath == additionalForbiddenPath) return true
            if (relPath in inFlightTargetPaths) return true
            if (isLocalPathReferencedByOther(
                    localPath = relPath,
                    excludeCacheKey = cacheKey,
                    allowStoreLookup = allowStoreLookup,
                )
            ) {
                return true
            }
            if (!indexLoaded && !allowStoreLookup && file.exists()) {
                val selfOwns = peekLiveMemoryEntry(cacheKey)?.localPath == relPath
                if (!selfOwns) return true
            }
            return false
        }

        val initialRel = "$dirName/$baseFileName"
        val initialFile = File(catDir, baseFileName)
        if (!isPathTaken(initialRel, initialFile)) {
            inFlightTargetPaths.add(initialRel)
            return@synchronized AllocatedTarget(baseFileName, initialRel, initialFile)
        }

        repeat(32) {
            val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
            val candidateName = appendCollisionSuffix(baseFileName, suffix)
            val candidateRel = "$dirName/$candidateName"
            val candidateFile = File(catDir, candidateName)
            if (!candidateFile.exists() && !isPathTaken(candidateRel, candidateFile)) {
                inFlightTargetPaths.add(candidateRel)
                return@synchronized AllocatedTarget(candidateName, candidateRel, candidateFile)
            }
        }
        val fallbackSuffix = UUID.randomUUID().toString().replace("-", "")
        val fallbackName = appendCollisionSuffix(baseFileName, fallbackSuffix)
        val fallbackRel = "$dirName/$fallbackName"
        inFlightTargetPaths.add(fallbackRel)
        AllocatedTarget(fallbackName, fallbackRel, File(catDir, fallbackName))
    }

    private fun copyFileAtomically(srcFile: File, targetFile: File, catDir: File) {
        val tmpFile = File.createTempFile("${targetFile.name}.", ".tmp", catDir)
        try {
            srcFile.inputStream().use { input ->
                BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (n > 0) output.write(buf, 0, n)
                    }
                    output.flush()
                }
            }
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        }
    }

    private fun cleanupReplacedLocalPathIfUnreferenced(
        previousEntry: MediaCacheEntry?,
        newRelPath: String,
        allowStoreLookup: Boolean = !isOnMainThread(),
    ) {
        val oldPath = previousEntry?.localPath ?: return
        if (oldPath.isBlank() || oldPath == newRelPath) return
        if (!allowStoreLookup && isOnMainThread()) {
            enqueueDbWrite {
                if (!isLocalPathReferencedByAny(oldPath, allowStoreLookup = true)) {
                    verifiedFilePaths.remove(oldPath)
                    runCatching { resolveLocalFile(oldPath).delete() }
                }
            }
            return
        }
        if (!isLocalPathReferencedByAny(oldPath, allowStoreLookup = allowStoreLookup)) {
            verifiedFilePaths.remove(oldPath)
            runCatching { resolveLocalFile(oldPath).delete() }
        }
    }

    private fun invalidateDerivedThumbnailIfPresent(baseCacheKey: String) {
        if (baseCacheKey.isBlank() || isDerivedPreviewCacheKey(baseCacheKey)) return
        val thumbKey = MediaCacheKey.thumbnailKeyFor(baseCacheKey)
        val hasThumbInMem = peekLiveMemoryEntry(thumbKey) != null
        val hasThumbInStore = !hasThumbInMem &&
            !indexLoaded &&
            !isOnMainThread() &&
            !isPendingDeleted(thumbKey) &&
            store.getMediaEntry(thumbKey) != null
        if (hasThumbInMem || hasThumbInStore) {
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
        offloadedToWorker: Boolean = false,
    ): Boolean {
        if (fromKey.isBlank() || toKey.isBlank()) return false
        val safeUrl = sanitizeSourceUrl(sourceUrl).ifBlank { sanitizeSourceUrl(existing.sourceUrl) }
        val shouldMove = MediaCacheKey.isPendingCacheKey(fromKey) && fromKey != toKey
        val now = System.currentTimeMillis()
        val onMain = !offloadedToWorker && isOnMainThread()

        // Avoid blocking the Android Main thread with synchronous stat()/mkdirs()/renameTo()/copyFileAtomically().
        // Dispatch the physical move + atomic index/DB swap onto the serialized dbWriteScope worker lane.
        if (shouldMove && onMain) {
            enqueueDbWrite {
                if (isPendingDeleted(fromKey)) return@enqueueDbWrite
                if (peekLiveMemoryEntry(toKey) != null) {
                    invalidateCacheEntry(fromKey)
                    return@enqueueDbWrite
                }
                val latest = peekLiveMemoryEntry(fromKey)
                    ?: store.getMediaEntry(fromKey)?.let(::trackLoadedDbEntryIfLive)
                    ?: return@enqueueDbWrite
                applyAliasEntry(
                    existing = latest,
                    fromKey = fromKey,
                    toKey = toKey,
                    roomId = roomId,
                    messageId = messageId,
                    sourceUrl = sourceUrl,
                    persistSynchronously = true,
                    offloadedToWorker = true,
                )
            }
            return true
        }

        var finalLocalPath = existing.localPath
        var finalSizeBytes = existing.sizeBytes
        var oldLocalPathToMaybeDelete: String? = null
        var reservedTargetPath: String? = null

        try {
            if (shouldMove) {
                val srcFile = resolveLocalFile(existing.localPath)
                val srcLen = if (srcFile.exists() && srcFile.isFile) srcFile.length() else -1L
                if (srcLen <= 0L || (existing.sizeBytes > 0L && srcLen != existing.sizeBytes)) {
                    val deleteToken = markPendingDelete(fromKey)
                    notifyCacheKeyInvalidated(fromKey)
                    if (srcLen <= 0L) {
                        verifiedFilePaths.remove(existing.localPath)
                    }
                    val cleanupBlock = {
                        try {
                            store.deleteMediaEntries(listOf(fromKey))
                        } finally {
                            clearPendingDelete(fromKey, deleteToken)
                        }
                    }
                    if (persistSynchronously && !onMain) {
                        drainPendingDbWrites()
                        cleanupBlock()
                    } else {
                        enqueueDbWrite(cleanupBlock)
                    }
                    return false
                }
                finalSizeBytes = srcLen

                val dirName = existing.localPath
                    .substringBeforeLast('/', missingDelimiterValue = existing.category.dirName)
                    .ifBlank { existing.category.dirName }
                val catDir = File(mediaRootDir, dirName).apply { mkdirs() }
                val existingDiskName = existing.localPath.substringAfterLast('/').substringAfterLast('\\')
                val existingExt = existingDiskName
                    .substringAfterLast('.', missingDelimiterValue = "")
                    .filter { it.isLetterOrDigit() }
                    .lowercase()
                    .take(10)
                val suggestedForTarget = existing.fileName.takeIf { it.isNotBlank() && it != existingDiskName }
                var targetBaseName = MediaCacheKey.buildLocalFileName(
                    cacheKey = toKey,
                    suggestedName = suggestedForTarget,
                    mimeType = existing.mimeType,
                    url = safeUrl,
                )
                if (existingExt.isNotEmpty()) {
                    targetBaseName = MediaCacheKey.replaceFileExtension(targetBaseName, existingExt)
                }

                if (persistSynchronously && !onMain) {
                    drainPendingDbWrites()
                }
                val allocation = allocateCollisionSafeTarget(
                    cacheKey = toKey,
                    dirName = dirName,
                    baseFileName = targetBaseName,
                    catDir = catDir,
                    allowStoreLookup = !onMain,
                    additionalForbiddenPath = existing.localPath,
                )
                reservedTargetPath = allocation.relPath
                val targetFile = allocation.targetFile

                val oldPathSharedByOther = isLocalPathReferencedByOther(
                    localPath = existing.localPath,
                    excludeCacheKey = fromKey,
                    secondExcludeKey = toKey,
                    allowStoreLookup = !onMain,
                )
                val moveSucceeded = runCatching {
                    if (!oldPathSharedByOther) {
                        if (renameFileForMove(srcFile, targetFile)) {
                            true
                        } else {
                            copyFileAtomically(srcFile, targetFile, catDir)
                            oldLocalPathToMaybeDelete = existing.localPath
                            true
                        }
                    } else {
                        copyFileAtomically(srcFile, targetFile, catDir)
                        true
                    }
                }.getOrDefault(false)

                if (!moveSucceeded || !targetFile.exists() || targetFile.length() != srcLen) {
                    runCatching { targetFile.delete() }
                    val deleteToken = markPendingDelete(fromKey)
                    notifyCacheKeyInvalidated(fromKey)
                    val cleanupBlock = {
                        try {
                            store.deleteMediaEntries(listOf(fromKey))
                            if (!isLocalPathReferencedByAny(existing.localPath, allowStoreLookup = true)) {
                                verifiedFilePaths.remove(existing.localPath)
                                runCatching { resolveLocalFile(existing.localPath).delete() }
                            }
                        } finally {
                            clearPendingDelete(fromKey, deleteToken)
                        }
                    }
                    if (persistSynchronously && !onMain) {
                        drainPendingDbWrites()
                        cleanupBlock()
                    } else {
                        enqueueDbWrite(cleanupBlock)
                    }
                    return false
                }
                finalLocalPath = allocation.relPath
            }

            val aliased = existing.copy(
                cacheKey = toKey,
                roomId = roomId,
                messageId = messageId,
                localPath = finalLocalPath,
                sourceUrl = safeUrl,
                sizeBytes = finalSizeBytes,
                lastAccessedAt = now,
            )

            var deleteToken = 0L
            val tracked: MediaCacheEntry
            val previousToEntry: MediaCacheEntry?
            indexRwLock.readLock().lock()
            try {
                synchronized(indexLoadLock) {
                    if (!indexLoaded) {
                        removedBeforeIndexLoad.remove(toKey)
                    }
                    pendingDeletedKeys.remove(toKey)
                    val pair = trackMemoryEntryUnlockedWithPrevious(aliased)
                    tracked = pair.first
                    previousToEntry = pair.second
                    if (shouldMove) {
                        deleteToken = ++deleteTokenSeq
                        pendingDeletedKeys[fromKey] = deleteToken
                        if (!indexLoaded) {
                            removedBeforeIndexLoad.add(fromKey)
                        }
                        untrackMemoryEntryUnlocked(fromKey)
                    }
                }
            } finally {
                indexRwLock.readLock().unlock()
            }

            if (shouldMove) {
                verifiedFilePaths[finalLocalPath] = VerifiedFileMeta(finalSizeBytes, now)
                if (existing.localPath != finalLocalPath) {
                    verifiedFilePaths.remove(existing.localPath)
                }
            }
            cleanupReplacedLocalPathIfUnreferenced(previousToEntry, finalLocalPath, allowStoreLookup = !onMain)
            emitPostTrackNotifications(tracked)
            if (!isDerivedPreviewCacheKey(toKey)) {
                invalidateDerivedThumbnailIfPresent(toKey)
            }

            MediaContentHashCache.alias(fromKey, existing.sourceUrl, toKey, safeUrl)
            if (isHashIndexedImageCategory(existing.category) && !MediaContentHashCache.hasAnyMd5(toKey, safeUrl)) {
                scheduleLazyContentHash(toKey, safeUrl, resolveLocalFile(aliased.localPath))
            }

            val oldPathForCleanup = oldLocalPathToMaybeDelete
            val persistBlock = {
                try {
                    store.upsertMediaEntry(aliased)
                    if (shouldMove) {
                        store.deleteMediaEntries(listOf(fromKey))
                    }
                    if (oldPathForCleanup != null && oldPathForCleanup != finalLocalPath) {
                        if (!isLocalPathReferencedByAny(oldPathForCleanup, allowStoreLookup = true)) {
                            verifiedFilePaths.remove(oldPathForCleanup)
                            runCatching { resolveLocalFile(oldPathForCleanup).delete() }
                        }
                    }
                } finally {
                    if (shouldMove) {
                        clearPendingDelete(fromKey, deleteToken)
                    }
                }
            }
            if (persistSynchronously && !onMain) {
                drainPendingDbWrites()
                persistBlock()
            } else {
                enqueueDbWrite(persistBlock)
            }
            return true
        } finally {
            reservedTargetPath?.let { inFlightTargetPaths.remove(it) }
        }
    }

    fun aliasCachedEntryInMemory(
        fromKey: String,
        toKey: String,
        roomId: Long,
        messageId: String,
        sourceUrl: String,
    ): Boolean {
        val existing = peekLiveMemoryEntry(fromKey) ?: return false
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
    ): Boolean {
        val onMain = isOnMainThread()
        val persistSync = !onMain
        peekLiveMemoryEntry(fromKey)?.let { existing ->
            return applyAliasEntry(
                existing = existing,
                fromKey = fromKey,
                toKey = toKey,
                roomId = roomId,
                messageId = messageId,
                sourceUrl = sourceUrl,
                persistSynchronously = persistSync,
            )
        }
        if (isPendingDeleted(fromKey)) return false
        if (onMain) {
            if (MediaCacheKey.isPendingCacheKey(fromKey) && fromKey != toKey) {
                enqueueDbWrite {
                    if (isPendingDeleted(fromKey)) return@enqueueDbWrite
                    if (peekLiveMemoryEntry(toKey) != null) {
                        invalidateCacheEntry(fromKey)
                        return@enqueueDbWrite
                    }
                    ensureIndexLoaded()
                    val existing = peekLiveMemoryEntry(fromKey)
                        ?: store.getMediaEntry(fromKey)?.let(::trackLoadedDbEntryIfLive)
                        ?: return@enqueueDbWrite
                    applyAliasEntry(
                        existing = existing,
                        fromKey = fromKey,
                        toKey = toKey,
                        roomId = roomId,
                        messageId = messageId,
                        sourceUrl = sourceUrl,
                        persistSynchronously = true,
                        offloadedToWorker = true,
                    )
                }
                return true
            }
            return false
        }
        ensureIndexLoaded()
        val existing = peekLiveMemoryEntry(fromKey)
            ?: store.getMediaEntry(fromKey)?.let(::trackLoadedDbEntryIfLive)
            ?: return false
        return applyAliasEntry(
            existing = existing,
            fromKey = fromKey,
            toKey = toKey,
            roomId = roomId,
            messageId = messageId,
            sourceUrl = sourceUrl,
            persistSynchronously = persistSync,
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

    fun sanitizeMessages(messages: List<Message>): List<Message> =
        if (messages.isEmpty()) messages else messages.map(::sanitizeMessage)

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

    fun observeOriginalCached(cacheKey: String, url: String): Flow<Unit> = flow {
        val cleanUrl = sanitizeSourceUrl(url)
        val origUrl = QqImageUrlPolicy.toOriginalUrl(cleanUrl)
        val targetIdentity = stableIdentityForUrl(cleanUrl)
        originalCachedBus.collect { (cachedKey, cachedUrl) ->
            val cachedIdentity = if (targetIdentity.isNotEmpty() && cachedUrl.isNotBlank()) {
                stableIdentityForUrl(cachedUrl)
            } else {
                ""
            }
            if (cachedKey == cacheKey ||
                (cachedUrl.isNotBlank() && (cachedUrl == cleanUrl || cachedUrl == origUrl)) ||
                (targetIdentity.isNotEmpty() && cachedIdentity == targetIdentity)
            ) {
                emit(Unit)
            }
        }
    }

    fun invalidateCacheEntry(cacheKey: String) {
        if (cacheKey.isBlank()) return
        val cached = peekLiveMemoryEntry(cacheKey)
        val deleteToken = markPendingDelete(cacheKey)
        notifyCacheKeyInvalidated(cacheKey)
        activeProgress.remove(cacheKey)
        progressBus.tryEmit(cacheKey to null)
        val performCleanup = {
            try {
                val removed = cached ?: store.getMediaEntry(cacheKey)
                store.deleteMediaEntries(listOf(cacheKey))
                if (removed != null && !isLocalPathStillReferenced(removed.localPath)) {
                    verifiedFilePaths.remove(removed.localPath)
                    runCatching { resolveLocalFile(removed.localPath).delete() }
                }
            } finally {
                clearPendingDelete(cacheKey, deleteToken)
            }
        }
        if (isOnMainThread()) {
            enqueueDbWrite(performCleanup)
        } else {
            drainPendingDbWrites()
            performCleanup()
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

    private suspend fun probeOriginalImageMeta(
        url: String,
        roomId: Long,
        autoDownloadGifMaxBytes: Long?,
    ): RemoteImageProbeInfo? {
        val identity = stableIdentityForUrl(url)
        if (identity.isEmpty()) return null
        probeCache[identity]?.let { return it }
        withContext(Dispatchers.IO) { store.getMediaProbe(identity) }?.let { fromDb ->
            putProbeInMemoryIfAbsent(identity, fromDb)
            return fromDb
        }

        val created = CompletableDeferred<RemoteImageProbeInfo?>()
        val existing = inFlightProbes.putIfAbsent(identity, created)
        if (existing != null) {
            return existing.await()
        }

        return try {
            val resolved = withContext(Dispatchers.IO) {
                val defaultAppId = if (roomId > 0L) "1406" else "1407"
                val initialUrl = lookupFreshNtUrl(url, roomId)
                val targetUrl = if (QqImageUrlPolicy.supportsThumbnailVariant(initialUrl)) {
                    QqImageUrlPolicy.toOriginalUrl(initialUrl)
                } else {
                    initialUrl
                }
                var probeRes = probeRemoteImageFormat(
                    client = if (BridgeHealthClient.isLocalAddress(targetUrl)) localHttpClient else defaultHttpClient,
                    url = targetUrl,
                )
                if (probeRes.outcome == ProbeHttpOutcome.RETRY_URL_REFRESH && ntPicUrlRefresher != null) {
                    val ntParams = BridgeJsonMapper.extractNtPicParams(initialUrl, defaultAppId = defaultAppId)
                        ?: BridgeJsonMapper.extractNtPicParams(url, defaultAppId = defaultAppId)
                    if (ntParams != null) {
                        val freshUrl = refreshNtPicUrl(ntParams.fileId, ntParams.appid)
                        if (!freshUrl.isNullOrBlank() && freshUrl != initialUrl && freshUrl != url) {
                            val freshOrig = if (QqImageUrlPolicy.supportsThumbnailVariant(freshUrl)) {
                                QqImageUrlPolicy.toOriginalUrl(freshUrl)
                            } else {
                                freshUrl
                            }
                            probeRes = probeRemoteImageFormat(
                                client = if (BridgeHealthClient.isLocalAddress(freshOrig)) localHttpClient else defaultHttpClient,
                                url = freshOrig,
                            )
                        }
                    }
                }
                if (probeRes.outcome == ProbeHttpOutcome.DEFINITIVE) {
                    val recordLimit = autoDownloadGifMaxBytes ?: QqImageUrlPolicy.MAX_AUTO_DOWNLOAD_GIF_BYTES
                    val exceeds = probeRes.isGif &&
                        QqImageUrlPolicy.exceedsAutoDownloadGifLimit(probeRes.contentLengthBytes, recordLimit)
                    recordProbeInfo(
                        url = url,
                        isGif = probeRes.isGif,
                        contentLengthBytes = probeRes.contentLengthBytes,
                        exceedsAutoDownloadGifLimit = exceeds,
                    )
                } else {
                    null
                }
            }
            created.complete(resolved)
            resolved
        } catch (ce: CancellationException) {
            inFlightProbes.remove(identity, created)
            created.complete(null)
            throw ce
        } catch (_: Throwable) {
            created.complete(null)
            null
        } finally {
            inFlightProbes.remove(identity, created)
        }
    }

    fun scheduleBackgroundGifUpgradeIfNeeded(
        cacheKey: String,
        roomId: Long,
        messageId: String,
        category: MediaCacheCategory,
        url: String,
        suggestedName: String? = null,
        mimeType: String = "",
        autoDownloadGifMaxBytes: Long? = QqImageUrlPolicy.MAX_AUTO_DOWNLOAD_GIF_BYTES,
        fileSizeBytes: Long? = null,
    ) {
        if (!bgScope.isActive) return
        if (url.isBlank() || isInlineDataUri(url)) return
        if (!QqImageUrlPolicy.supportsThumbnailVariant(url)) return
        if (peekHasCachedOriginal(cacheKey, url)) return
        val identity = stableIdentityForUrl(url)
        if (identity.isEmpty()) return
        val cachedProbe = probeCache[identity]
        if (cachedProbe != null && (!cachedProbe.isGif || cachedProbe.exceedsAutoDownloadGifLimitFor(autoDownloadGifMaxBytes))) {
            return
        }
        if (inFlightAutoGifUpgrades.containsKey(identity)) return

        val job = bgScope.launch {
            try {
                if (hasCachedOriginal(cacheKey, url)) return@launch
                if (autoDownloadGifMaxBytes != null &&
                    fileSizeBytes != null &&
                    fileSizeBytes > autoDownloadGifMaxBytes &&
                    QqImageUrlPolicy.isLikelyGifHint(url = url, mimeType = mimeType, fileName = suggestedName)
                ) {
                    recordProbeInfo(
                        url = url,
                        isGif = true,
                        contentLengthBytes = fileSizeBytes,
                        exceedsAutoDownloadGifLimit = true,
                    )
                    return@launch
                }
                val probe = getProbeInfo(url)
                    ?: probeOriginalImageMeta(
                        url = url,
                        roomId = roomId,
                        autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
                    )
                    ?: return@launch
                if (!probe.isGif || probe.exceedsAutoDownloadGifLimitFor(autoDownloadGifMaxBytes)) return@launch
                if (!QqImageUrlPolicy.shouldAutoDownloadGifOriginal(probe.contentLengthBytes, autoDownloadGifMaxBytes)) {
                    recordProbeInfo(
                        url = url,
                        isGif = true,
                        contentLengthBytes = probe.contentLengthBytes,
                        exceedsAutoDownloadGifLimit = true,
                    )
                    return@launch
                }
                downloadAndCache(
                    cacheKey = cacheKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = category,
                    url = url,
                    suggestedName = suggestedName,
                    mimeType = "image/gif",
                    preferThumbnail = false,
                    autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
                    probeOriginalForGif = false,
                    fileSizeBytes = probe.contentLengthBytes ?: fileSizeBytes,
                )
            } finally {
                inFlightAutoGifUpgrades.remove(identity)
            }
        }
        val prev = inFlightAutoGifUpgrades.putIfAbsent(identity, job)
        if (prev != null) {
            job.cancel()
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
        autoDownloadGifMaxBytes: Long? = null,
        probeOriginalForGif: Boolean = false,
        fileSizeBytes: Long? = null,
        fallbackThumbnailUrl: String? = null,
        refreshUrlOnFailure: (suspend (failedUrl: String, error: Throwable) -> String?)? = null,
        onProgress: ((Float) -> Unit)? = null,
    ): Result<File> {
        val existing = getCachedFile(cacheKey, touchAccess = true)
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

        val allowCrossMessageDedup = isHashIndexedImageCategory(category)

        // Reuse any already-cached original image matching this URL or strict URL identity (across messages / rotated rkeys).
        if (allowCrossMessageDedup) {
            val existingOriginalEntry = withContext(Dispatchers.IO) {
                findCachedOriginalEntryByUrl(url)
            }
            if (existingOriginalEntry != null) {
                val existingOriginalFile = getCachedFile(existingOriginalEntry.cacheKey, touchAccess = true)
                if (existingOriginalFile != null) {
                    if (existingOriginalEntry.cacheKey != cacheKey) {
                        aliasCachedEntry(
                            fromKey = existingOriginalEntry.cacheKey,
                            toKey = cacheKey,
                            roomId = roomId,
                            messageId = messageId,
                            sourceUrl = url,
                        )
                    }
                    scheduleLazyContentHash(cacheKey, url, existingOriginalFile)
                    onProgress?.invoke(1f)
                    return Result.success(existingOriginalFile)
                }
            }
        }

        val identity = if (allowCrossMessageDedup) stableIdentityForUrl(url) else ""
        var useThumb = preferThumbnail && QqImageUrlPolicy.shouldUseThumbnail(
            url = url,
            category = category,
            mimeType = mimeType,
            fileName = suggestedName,
            loadOriginalByDefault = false,
            fileSizeBytes = fileSizeBytes,
            maxAutoDownloadGifBytes = autoDownloadGifMaxBytes,
        )

        if ((autoDownloadGifMaxBytes != null || (useThumb && probeOriginalForGif)) && isHashIndexedImageCategory(category)) {
            val knownProbe = withContext(Dispatchers.IO) { getProbeInfo(url) }
            if (knownProbe != null && knownProbe.isGif) {
                if (knownProbe.exceedsAutoDownloadGifLimitFor(autoDownloadGifMaxBytes)) {
                    return downloadFallbackThumbnailOrSkip(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = messageId,
                        category = category,
                        url = url,
                        suggestedName = suggestedName,
                        mimeType = mimeType,
                        fallbackThumbnailUrl = fallbackThumbnailUrl,
                        skippedSizeBytes = knownProbe.contentLengthBytes,
                        onProgress = onProgress,
                    )
                } else {
                    useThumb = false
                }
            } else if (knownProbe == null &&
                autoDownloadGifMaxBytes != null &&
                fileSizeBytes != null &&
                fileSizeBytes > autoDownloadGifMaxBytes &&
                QqImageUrlPolicy.isLikelyGifHint(url = url, mimeType = mimeType, fileName = suggestedName)
            ) {
                recordProbeInfo(
                    url = url,
                    isGif = true,
                    contentLengthBytes = fileSizeBytes,
                    exceedsAutoDownloadGifLimit = true,
                )
                return downloadFallbackThumbnailOrSkip(
                    cacheKey = cacheKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = category,
                    url = url,
                    suggestedName = suggestedName,
                    mimeType = mimeType,
                    fallbackThumbnailUrl = fallbackThumbnailUrl,
                    skippedSizeBytes = fileSizeBytes,
                    onProgress = onProgress,
                )
            } else if (useThumb && probeOriginalForGif && knownProbe == null && QqImageUrlPolicy.supportsThumbnailVariant(url)) {
                val probed = probeOriginalImageMeta(
                    url = url,
                    roomId = roomId,
                    autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
                )
                if (probed != null && probed.isGif && !probed.exceedsAutoDownloadGifLimitFor(autoDownloadGifMaxBytes)) {
                    useThumb = false
                }
            }
        }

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
            val flightKey = if (allowCrossMessageDedup && identity.isNotEmpty()) "orig:$identity" else cacheKey
            val waiterProgressObserver: (Float) -> Unit = { ratio ->
                activeProgress[cacheKey] = ratio
                progressBus.tryEmit(cacheKey to ratio)
                onProgress?.invoke(ratio)
            }
            val originalResult = try {
                activeProgress[cacheKey] = 0f
                progressBus.tryEmit(cacheKey to 0f)
                downloadCoordinator.run(
                    key = flightKey,
                    onProgress = waiterProgressObserver,
                ) { listeners ->
                    // Re-check cache in case an earlier flight for the same identity just completed.
                    if (allowCrossMessageDedup) {
                        findCachedOriginalEntryByUrl(url)?.let { alreadyEntry ->
                            getCachedFile(alreadyEntry.cacheKey, touchAccess = true)?.let { alreadyFile ->
                                listeners.forEach { it(1f) }
                                return@run Result.success(alreadyFile)
                            }
                        }
                    }
                    var result = executeDownload(
                        cacheKey = cacheKey,
                        roomId = roomId,
                        messageId = messageId,
                        category = category,
                        url = originalUrl,
                        suggestedName = suggestedName,
                        mimeType = mimeType,
                        autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
                        listeners = listeners,
                    )
                    if (result.isFailure && result.exceptionOrNull() !is GifAutoDownloadSkippedException && originalUrl != initialUrl) {
                        result = executeDownload(
                            cacheKey = cacheKey,
                            roomId = roomId,
                            messageId = messageId,
                            category = category,
                            url = initialUrl,
                            suggestedName = suggestedName,
                            mimeType = mimeType,
                            autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
                            listeners = listeners,
                        )
                    }
                    if (result.isFailure &&
                        result.exceptionOrNull() !is GifAutoDownloadSkippedException &&
                        isImageCategory &&
                        ntPicUrlRefresher != null
                    ) {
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
                                    autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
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
                    if (result.isFailure &&
                        result.exceptionOrNull() !is GifAutoDownloadSkippedException &&
                        refreshUrlOnFailure != null
                    ) {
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
                                    autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
                                    listeners = listeners,
                                )
                                if (result.isSuccess) {
                                    onMediaUrlRefreshed?.invoke(roomId, messageId, url, freshUrl)
                                }
                            }
                        }
                    }
                    result
                }
            } finally {
                activeProgress.remove(cacheKey)
                progressBus.tryEmit(cacheKey to null)
            }

            if (originalResult.isSuccess) {
                // If another message's flight downloaded this identity, alias our cacheKey to share the same localPath.
                if (allowCrossMessageDedup && peekLiveMemoryEntry(cacheKey) == null) {
                    val canonical = findCachedOriginalEntryByUrl(url)
                    if (canonical != null && canonical.cacheKey != cacheKey) {
                        aliasCachedEntry(
                            fromKey = canonical.cacheKey,
                            toKey = cacheKey,
                            roomId = roomId,
                            messageId = messageId,
                            sourceUrl = url,
                        )
                    }
                }
                return originalResult
            }

            val skipped = originalResult.exceptionOrNull() as? GifAutoDownloadSkippedException
            if (skipped != null) {
                recordProbeInfo(
                    url = url,
                    isGif = true,
                    contentLengthBytes = skipped.contentLengthBytes,
                    exceedsAutoDownloadGifLimit = true,
                )
                return downloadFallbackThumbnailOrSkip(
                    cacheKey = cacheKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = category,
                    url = url,
                    suggestedName = suggestedName,
                    mimeType = mimeType,
                    fallbackThumbnailUrl = fallbackThumbnailUrl,
                    skippedSizeBytes = skipped.contentLengthBytes,
                    onProgress = onProgress,
                )
            }
            return originalResult
        }

        return downloadThumbnailVariant(
            cacheKey = cacheKey,
            roomId = roomId,
            messageId = messageId,
            category = category,
            url = url,
            suggestedName = suggestedName,
            mimeType = mimeType,
            autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
            allowOriginalFallback = true,
            onProgress = onProgress,
        )
    }

    private suspend fun downloadFallbackThumbnailOrSkip(
        cacheKey: String,
        roomId: Long,
        messageId: String,
        category: MediaCacheCategory,
        url: String,
        suggestedName: String?,
        mimeType: String,
        fallbackThumbnailUrl: String?,
        skippedSizeBytes: Long?,
        onProgress: ((Float) -> Unit)?,
    ): Result<File> {
        if (QqImageUrlPolicy.supportsThumbnailVariant(url)) {
            val thumbRes = downloadThumbnailVariant(
                cacheKey = cacheKey,
                roomId = roomId,
                messageId = messageId,
                category = category,
                url = url,
                suggestedName = suggestedName,
                mimeType = mimeType,
                autoDownloadGifMaxBytes = null,
                allowOriginalFallback = false,
                onProgress = onProgress,
            )
            if (thumbRes.isSuccess) return thumbRes
        }
        val cleanFallback = fallbackThumbnailUrl?.trim()?.takeIf { it.isNotEmpty() && it != url }
        if (cleanFallback != null) {
            val thumbKey = MediaCacheKey.thumbnailKeyFor(cacheKey)
            val existingFallback = getCachedFile(thumbKey, touchAccess = true)
                ?: getCachedOriginalFile(null, cleanFallback, touchAccess = true)
            if (existingFallback != null) {
                onProgress?.invoke(1f)
                return Result.success(existingFallback)
            }
            val fallbackIdentity = if (isHashIndexedImageCategory(category)) stableIdentityForUrl(cleanFallback) else ""
            val flightKey = if (fallbackIdentity.isNotEmpty()) "thumb720:$fallbackIdentity" else thumbKey
            val fallbackRes = downloadCoordinator.run(
                key = flightKey,
                onProgress = onProgress,
            ) { listeners ->
                executeDownload(
                    cacheKey = thumbKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = category,
                    url = cleanFallback,
                    suggestedName = suggestedName,
                    mimeType = "image/jpeg",
                    autoDownloadGifMaxBytes = null,
                    listeners = listeners,
                )
            }
            if (fallbackRes.isSuccess) return fallbackRes
        }
        return Result.failure(GifAutoDownloadSkippedException(skippedSizeBytes))
    }

    private suspend fun downloadThumbnailVariant(
        cacheKey: String,
        roomId: Long,
        messageId: String,
        category: MediaCacheCategory,
        url: String,
        suggestedName: String?,
        mimeType: String,
        autoDownloadGifMaxBytes: Long?,
        allowOriginalFallback: Boolean,
        onProgress: ((Float) -> Unit)?,
    ): Result<File> {
        val allowCrossMessageDedup = isHashIndexedImageCategory(category)
        val thumbKey = MediaCacheKey.thumbnailKeyFor(cacheKey)
        val existingThumb = getCachedFile(thumbKey, touchAccess = true)
        if (existingThumb != null) {
            if (allowCrossMessageDedup) {
                scheduleLazyContentHash(thumbKey, url, existingThumb)
            }
            onProgress?.invoke(1f)
            return Result.success(existingThumb)
        }
        if (allowCrossMessageDedup) {
            val existingThumbEntry = withContext(Dispatchers.IO) {
                findCachedThumbnailEntryByUrl(url)
            }
            if (existingThumbEntry != null) {
                val existingThumbFile = getCachedFile(existingThumbEntry.cacheKey, touchAccess = true)
                if (existingThumbFile != null) {
                    if (existingThumbEntry.cacheKey != thumbKey) {
                        aliasCachedEntry(
                            fromKey = existingThumbEntry.cacheKey,
                            toKey = thumbKey,
                            roomId = roomId,
                            messageId = messageId,
                            sourceUrl = QqImageUrlPolicy.toThumbnailUrl(url),
                        )
                    }
                    scheduleLazyContentHash(thumbKey, url, existingThumbFile)
                    onProgress?.invoke(1f)
                    return Result.success(existingThumbFile)
                }
            }
        }

        val defaultAppId = if (roomId > 0L) "1406" else "1407"
        val identity = if (allowCrossMessageDedup) stableIdentityForUrl(url) else ""
        val baseOriginalUrl = lookupFreshNtUrl(url, roomId)
        val initialThumbUrl = QqImageUrlPolicy.toThumbnailUrl(baseOriginalUrl)
        val thumbFlightKey = if (allowCrossMessageDedup && identity.isNotEmpty()) "thumb720:$identity" else thumbKey
        val waiterProgressObserver: (Float) -> Unit = { ratio ->
            activeProgress[thumbKey] = ratio
            progressBus.tryEmit(thumbKey to ratio)
            onProgress?.invoke(ratio)
        }
        val thumbResult = try {
            activeProgress[thumbKey] = 0f
            progressBus.tryEmit(thumbKey to 0f)
            downloadCoordinator.run(
                key = thumbFlightKey,
                onProgress = waiterProgressObserver,
            ) { listeners ->
                if (allowCrossMessageDedup) {
                    findCachedThumbnailEntryByUrl(url)?.let { alreadyEntry ->
                        getCachedFile(alreadyEntry.cacheKey, touchAccess = true)?.let { alreadyFile ->
                            listeners.forEach { it(1f) }
                            return@run Result.success(alreadyFile)
                        }
                    }
                }
                var effectiveOriginalUrl = baseOriginalUrl
                var result = executeDownload(
                    cacheKey = thumbKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = category,
                    url = initialThumbUrl,
                    suggestedName = suggestedName,
                    mimeType = mimeType,
                    autoDownloadGifMaxBytes = null,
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
                                autoDownloadGifMaxBytes = null,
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
                if (result.isFailure && allowOriginalFallback) {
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
                        autoDownloadGifMaxBytes = autoDownloadGifMaxBytes,
                        listeners = listeners,
                    )
                    if (result.isSuccess && fallbackOriginalUrl != url) {
                        onMediaUrlRefreshed?.invoke(roomId, messageId, url, fallbackOriginalUrl)
                    } else if (result.exceptionOrNull() is GifAutoDownloadSkippedException) {
                        val ex = result.exceptionOrNull() as GifAutoDownloadSkippedException
                        recordProbeInfo(
                            url = url,
                            isGif = true,
                            contentLengthBytes = ex.contentLengthBytes,
                            exceedsAutoDownloadGifLimit = true,
                        )
                    }
                }
                result
            }
        } finally {
            activeProgress.remove(thumbKey)
            progressBus.tryEmit(thumbKey to null)
        }

        if (allowCrossMessageDedup && thumbResult.isSuccess && peekLiveMemoryEntry(thumbKey) == null) {
            val canonical = findCachedThumbnailEntryByUrl(url)
            if (canonical != null && canonical.cacheKey != thumbKey) {
                aliasCachedEntry(
                    fromKey = canonical.cacheKey,
                    toKey = thumbKey,
                    roomId = roomId,
                    messageId = messageId,
                    sourceUrl = initialThumbUrl,
                )
            }
        }
        return thumbResult
    }

    suspend fun refreshAvatar(entityId: Long, url: String): Boolean {
        if (entityId == 0L || url.isBlank()) return false
        ensureIndexLoaded()
        val cacheKey = MediaCacheKey.forAvatar(entityId, url)
        val existingFile = getCachedFile(cacheKey, touchAccess = false)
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
        ensureIndexLoaded()
        val cacheKey = MediaCacheKey.forAvatar(entityId, url)
        val existingFile = getCachedFile(cacheKey, touchAccess = false)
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

    private fun fileMatchesBytes(file: File, expected: ByteArray): Boolean {
        if (file.length() != expected.size.toLong()) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val buf = ByteArray(minOf(expected.size, 8192).coerceAtLeast(1))
                var offset = 0
                while (offset < expected.size) {
                    val read = input.read(buf, 0, minOf(buf.size, expected.size - offset))
                    if (read <= 0) return@use false
                    for (i in 0 until read) {
                        if (buf[i] != expected[offset + i]) return@use false
                    }
                    offset += read
                }
                input.read() < 0
            }
        }.getOrDefault(false)
    }

    private fun writeAvatarBytesIfChanged(
        cacheKey: String,
        url: String,
        existingFile: File?,
        targetFile: File,
        catDir: File,
        bytes: ByteArray,
    ): Boolean {
        val lock = avatarWriteLocks[cacheKey.hashCode() and 31]
        synchronized(lock) {
            val currentFile = existingFile?.takeIf { it.exists() } ?: targetFile.takeIf { it.exists() }
            if (currentFile != null && fileMatchesBytes(currentFile, bytes)) {
                val now = System.currentTimeMillis()
                val currentEntry = peekLiveMemoryEntry(cacheKey)
                if (currentEntry != null) {
                    verifiedFilePaths[currentEntry.localPath] = VerifiedFileMeta(bytes.size.toLong(), now)
                    if (now - currentEntry.lastAccessedAt > TOUCH_THROTTLE_MS) {
                        if (memoryIndex.replace(cacheKey, currentEntry, currentEntry.copy(lastAccessedAt = now))) {
                            enqueueTouchUpdate(cacheKey, now)
                        }
                    }
                }
                return false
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
            val entry = MediaCacheEntry(
                cacheKey = cacheKey,
                roomId = 0L,
                messageId = "",
                category = MediaCacheCategory.AVATARS,
                localPath = relPath,
                fileName = targetFile.name,
                mimeType = "image/jpeg",
                sourceUrl = sanitizeSourceUrl(url),
                sizeBytes = bytes.size.toLong(),
                createdAt = now,
                lastAccessedAt = now,
            )
            drainPendingDbWrites()
            verifiedFilePaths[relPath] = VerifiedFileMeta(bytes.size.toLong(), now)
            store.upsertMediaEntry(entry)
            trackMemoryEntry(entry)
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
        autoDownloadGifMaxBytes: Long? = null,
        listeners: CopyOnWriteArrayList<(Float) -> Unit>,
    ): Result<File> = runCatching {
        val catDir = File(mediaRootDir, category.dirName).apply { mkdirs() }
        val isImageCategory = category == MediaCacheCategory.PHOTOS ||
            category == MediaCacheCategory.STICKERS ||
            category == MediaCacheCategory.AVATARS

        fun executeRequest(targetUrl: String): Pair<Call, Response> {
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
            val call = client.newCall(requestBuilder.build())
            return call to call.execute()
        }

        val (activeCall, response) = try {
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
            val totalBytes = body.contentLength()
            val headerIsGif = headerMime == "image/gif"
            if (isImageCategory &&
                autoDownloadGifMaxBytes != null &&
                headerIsGif &&
                totalBytes > autoDownloadGifMaxBytes
            ) {
                activeCall.cancel()
                throw GifAutoDownloadSkippedException(totalBytes)
            }

            val effectiveMime = mimeType.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                ?: headerMime.ifBlank { mimeType.ifBlank { "application/octet-stream" } }

            val fileName = MediaCacheKey.buildLocalFileName(
                cacheKey = cacheKey,
                suggestedName = suggestedName,
                mimeType = effectiveMime,
                url = url,
            )
            val tmpFile = File.createTempFile("$fileName.", ".tmp", catDir)
            var reservedRelPath: String? = null

            try {
                var downloadedBytes = 0L
                var lastEmitted = -1f
                val buffer = ByteArray(32 * 1024)
                val md5Digest = if (isHashIndexedImageCategory(category)) MessageDigest.getInstance("MD5") else null
                // Capture image header / prefix during streaming to avoid reopening tmpFile from disk
                val headBuf = if (isImageCategory) ByteArray(32) else null
                var headLen = 0
                var prefixBuf: ByteArray? = null
                var prefixLen = 0
                var checkedPrefixNeed = false
                var detectedGifStream = headerIsGif

                body.byteStream().use { input ->
                    BufferedOutputStream(FileOutputStream(tmpFile), 32 * 1024).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            if (headBuf != null) {
                                if (headLen < headBuf.size) {
                                    val copyHead = minOf(read, headBuf.size - headLen)
                                    System.arraycopy(buffer, 0, headBuf, headLen, copyHead)
                                    headLen += copyHead
                                }
                                if (!detectedGifStream && headLen >= 6 && ImageContainerInspector.isGifHeader(headBuf, headLen)) {
                                    detectedGifStream = true
                                }
                                if (detectedGifStream &&
                                    autoDownloadGifMaxBytes != null &&
                                    (totalBytes > autoDownloadGifMaxBytes || downloadedBytes + read > autoDownloadGifMaxBytes)
                                ) {
                                    activeCall.cancel()
                                    throw GifAutoDownloadSkippedException(totalBytes.takeIf { it > 0L })
                                }
                                if (!checkedPrefixNeed && headLen >= 12) {
                                    checkedPrefixNeed = true
                                    if (ImageContainerInspector.isPngHeader(headBuf, headLen) ||
                                        ImageContainerInspector.isWebpHeader(headBuf, headLen)
                                    ) {
                                        val allocated = ByteArray(IMAGE_INSPECT_PREFIX_BYTES)
                                        prefixBuf = allocated
                                        val priorBytes = downloadedBytes.toInt()
                                        if (priorBytes > 0) {
                                            System.arraycopy(headBuf, 0, allocated, 0, priorBytes)
                                        }
                                        val copyCur = minOf(read, allocated.size - priorBytes)
                                        System.arraycopy(buffer, 0, allocated, priorBytes, copyCur)
                                        prefixLen = priorBytes + copyCur
                                    }
                                } else {
                                    val pBuf = prefixBuf
                                    if (pBuf != null && prefixLen < pBuf.size) {
                                        val copyPrefix = minOf(read, pBuf.size - prefixLen)
                                        System.arraycopy(buffer, 0, pBuf, prefixLen, copyPrefix)
                                        prefixLen += copyPrefix
                                    }
                                }
                            }
                            output.write(buffer, 0, read)
                            md5Digest?.update(buffer, 0, read)
                            downloadedBytes += read
                            if (totalBytes > 0L) {
                                val ratio = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                if (ratio - lastEmitted >= 0.02f || ratio >= 1f) {
                                    lastEmitted = ratio
                                    listeners.forEach { it(ratio) }
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (downloadedBytes <= 0L) {
                    throw IOException("下载文件为空")
                }

                var finalFileName = fileName
                var finalMime = effectiveMime
                if (isImageCategory && headBuf != null) {
                    if (isLikelyInvalidImageBytes(headBuf, headLen)) {
                        throw IOException("无效图片内容")
                    }
                    val inspectBytes: ByteArray
                    val inspectLen: Int
                    val capturedPrefix = prefixBuf
                    if (capturedPrefix != null && prefixLen > 0) {
                        inspectBytes = capturedPrefix
                        inspectLen = prefixLen
                    } else if (ImageContainerInspector.isPngHeader(headBuf, headLen) ||
                        ImageContainerInspector.isWebpHeader(headBuf, headLen)
                    ) {
                        val fallbackPrefix = ImageContainerInspector.readFilePrefix(tmpFile, IMAGE_INSPECT_PREFIX_BYTES)
                        inspectBytes = fallbackPrefix
                        inspectLen = fallbackPrefix.size
                    } else {
                        inspectBytes = headBuf
                        inspectLen = headLen
                    }
                    val (resolvedMime, canonicalExt) = ImageContainerInspector.resolveDownloadedImageMeta(
                        headerBytes = inspectBytes,
                        headerLength = inspectLen,
                        headerMime = headerMime,
                        callerMime = mimeType,
                    )
                    finalMime = resolvedMime
                    if (canonicalExt != null) {
                        val corrected = MediaCacheKey.replaceFileExtension(fileName, canonicalExt)
                        if (corrected != fileName) {
                            finalFileName = corrected
                        }
                    }
                }

                drainPendingDbWrites()
                val allocation = allocateCollisionSafeTarget(
                    cacheKey = cacheKey,
                    dirName = category.dirName,
                    baseFileName = finalFileName,
                    catDir = catDir,
                    allowStoreLookup = true,
                )
                reservedRelPath = allocation.relPath
                finalFileName = allocation.fileName
                val finalTargetFile = allocation.targetFile
                val relPath = allocation.relPath

                if (!tmpFile.renameTo(finalTargetFile)) {
                    tmpFile.copyTo(finalTargetFile, overwrite = true)
                    tmpFile.delete()
                }

                val now = System.currentTimeMillis()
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
                verifiedFilePaths[relPath] = VerifiedFileMeta(downloadedBytes, now)
                store.upsertMediaEntry(entry)
                val previousEntry = trackMemoryEntry(entry)
                cleanupReplacedLocalPathIfUnreferenced(previousEntry, relPath, allowStoreLookup = true)
                if (!isDerivedPreviewCacheKey(cacheKey)) {
                    invalidateDerivedThumbnailIfPresent(cacheKey)
                }
                md5Digest?.let { recordCachedContentHash(cacheKey, url, Ed25519Auth.bytesToHex(it.digest())) }
                listeners.forEach { it(1f) }
                finalTargetFile
            } catch (t: Throwable) {
                tmpFile.delete()
                throw t
            } finally {
                reservedRelPath?.let { inFlightTargetPaths.remove(it) }
            }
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
            val baseFileName = MediaCacheKey.buildLocalFileName(
                cacheKey = cacheKey,
                suggestedName = suggestedName,
                mimeType = mimeType,
                url = sourceUrl,
            )
            drainPendingDbWrites()
            val allocation = allocateCollisionSafeTarget(
                cacheKey = cacheKey,
                dirName = category.dirName,
                baseFileName = baseFileName,
                catDir = catDir,
                allowStoreLookup = true,
            )
            val fileName = allocation.fileName
            val relPath = allocation.relPath
            val targetFile = allocation.targetFile
            val tmpFile = File.createTempFile("$fileName.", ".tmp", catDir)
            try {
                FileOutputStream(tmpFile).use { output ->
                    output.write(bytes)
                }
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                val now = System.currentTimeMillis()
                val writtenSize = bytes.size.toLong()
                val entry = MediaCacheEntry(
                    cacheKey = cacheKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = category,
                    localPath = relPath,
                    fileName = suggestedName?.takeIf { it.isNotBlank() } ?: fileName,
                    mimeType = mimeType.ifBlank { "application/octet-stream" },
                    sourceUrl = sanitizeSourceUrl(sourceUrl),
                    sizeBytes = writtenSize,
                    createdAt = now,
                    lastAccessedAt = now,
                )
                verifiedFilePaths[relPath] = VerifiedFileMeta(writtenSize, now)
                store.upsertMediaEntry(entry)
                val previousEntry = trackMemoryEntry(entry)
                cleanupReplacedLocalPathIfUnreferenced(previousEntry, relPath, allowStoreLookup = true)
                if (!isDerivedPreviewCacheKey(cacheKey)) {
                    invalidateDerivedThumbnailIfPresent(cacheKey)
                }
                if (isHashIndexedImageCategory(category)) {
                    recordCachedContentHash(cacheKey, sourceUrl, MediaContentHashCache.computeBytesMd5Hex(bytes))
                }
                targetFile
            } catch (t: Throwable) {
                tmpFile.delete()
                throw t
            } finally {
                inFlightTargetPaths.remove(relPath)
            }
        }.getOrNull()
    }

    fun putFile(
        cacheKey: String,
        roomId: Long,
        messageId: String,
        category: MediaCacheCategory,
        sourceFile: File,
        suggestedName: String?,
        mimeType: String,
        sourceUrl: String = "",
    ): File? {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) return null
        return runCatching {
            val catDir = File(mediaRootDir, category.dirName).apply { mkdirs() }
            val baseFileName = MediaCacheKey.buildLocalFileName(
                cacheKey = cacheKey,
                suggestedName = suggestedName,
                mimeType = mimeType,
                url = sourceUrl,
            )
            drainPendingDbWrites()
            val allocation = allocateCollisionSafeTarget(
                cacheKey = cacheKey,
                dirName = category.dirName,
                baseFileName = baseFileName,
                catDir = catDir,
                allowStoreLookup = true,
            )
            val fileName = allocation.fileName
            val relPath = allocation.relPath
            val targetFile = allocation.targetFile
            val tmpFile = File.createTempFile("$fileName.", ".tmp", catDir)
            val md5Digest = if (isHashIndexedImageCategory(category)) MessageDigest.getInstance("MD5") else null
            var copiedBytes = 0L
            try {
                sourceFile.inputStream().use { input ->
                    BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            if (n > 0) {
                                output.write(buf, 0, n)
                                md5Digest?.update(buf, 0, n)
                                copiedBytes += n
                            }
                        }
                        output.flush()
                    }
                }
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                val now = System.currentTimeMillis()
                val entry = MediaCacheEntry(
                    cacheKey = cacheKey,
                    roomId = roomId,
                    messageId = messageId,
                    category = category,
                    localPath = relPath,
                    fileName = suggestedName?.takeIf { it.isNotBlank() } ?: fileName,
                    mimeType = mimeType.ifBlank { "application/octet-stream" },
                    sourceUrl = sanitizeSourceUrl(sourceUrl),
                    sizeBytes = copiedBytes,
                    createdAt = now,
                    lastAccessedAt = now,
                )
                verifiedFilePaths[relPath] = VerifiedFileMeta(copiedBytes, now)
                store.upsertMediaEntry(entry)
                val previousEntry = trackMemoryEntry(entry)
                cleanupReplacedLocalPathIfUnreferenced(previousEntry, relPath, allowStoreLookup = true)
                if (!isDerivedPreviewCacheKey(cacheKey)) {
                    invalidateDerivedThumbnailIfPresent(cacheKey)
                }
                md5Digest?.let { recordCachedContentHash(cacheKey, sourceUrl, Ed25519Auth.bytesToHex(it.digest())) }
                targetFile
            } catch (t: Throwable) {
                tmpFile.delete()
                throw t
            } finally {
                inFlightTargetPaths.remove(relPath)
            }
        }.getOrNull()
    }

    fun getFileProviderUri(file: File): Uri {
        val ctx = requireNotNull(appContext) { "Context unavailable" }
        return FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
    }

    fun computeStorageUsage(rooms: List<Room>): StorageUsageSummary {
        ensureIndexLoaded()
        val allEntries = memoryIndex.values.toList()
        val diskFileSizes = scanMediaRootFileSizes()
        val nowMs = System.currentTimeMillis()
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

        for (entry in allEntries) {
            val size = diskFileSizes[entry.localPath]
            if (size == null) {
                verifiedFilePaths.remove(entry.localPath)
                staleKeys.add(entry.cacheKey)
                continue
            }
            if (size > 0L) {
                verifiedFilePaths[entry.localPath] = VerifiedFileMeta(size, nowMs)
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
            notifyCacheKeysInvalidated(staleKeys.toSet())
            store.deleteMediaEntries(staleKeys)
        }

        val (coilBytes, coilFiles) = baseCacheDir?.let { measureDirectory(File(it, "image_cache")) } ?: (0L to 0)
        val (cameraBytes, cameraFiles) = baseCacheDir?.let { measureDirectory(File(it, "camera")) } ?: (0L to 0)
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

    private fun isLocalPathStillReferenced(localPath: String): Boolean =
        isLocalPathReferencedByAny(localPath, allowStoreLookup = true)

    private fun deleteUnreferencedLocalFiles(entries: List<MediaCacheEntry>) {
        if (entries.isEmpty()) return
        val pathsToDelete = ArrayList<String>(entries.size)
        indexRwLock.readLock().lock()
        try {
            ensureIndexLoadedHoldingReadLock()
            val seen = HashSet<String>(entries.size)
            for (entry in entries) {
                val path = entry.localPath
                if ((localPathRefCounts[path] ?: 0) <= 0 && path !in inFlightTargetPaths && seen.add(path)) {
                    verifiedFilePaths.remove(path)
                    pathsToDelete.add(path)
                }
            }
        } finally {
            indexRwLock.readLock().unlock()
        }
        for (path in pathsToDelete) {
            runCatching { resolveLocalFile(path).delete() }
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    fun enforcePolicy(
        keepMedia: KeepMediaPeriod,
        maxCacheSize: CacheSizeLimit,
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        ensureIndexLoaded()
        val entries = memoryIndex.values.toList()
        val diskFileSizes = cleanupTempAndOrphansAndCollectSizes(nowMs, entries)
        val staleKeys = mutableListOf<String>()
        val validEntries = ArrayList<MediaCacheEntry>(entries.size)
        for (entry in entries) {
            val size = diskFileSizes[entry.localPath]
            if (size != null && size > 0L && (entry.sizeBytes <= 0L || size == entry.sizeBytes)) {
                verifiedFilePaths[entry.localPath] = VerifiedFileMeta(size, nowMs)
                validEntries.add(entry)
            } else {
                verifiedFilePaths.remove(entry.localPath)
                staleKeys.add(entry.cacheKey)
            }
        }
        if (staleKeys.isNotEmpty()) {
            staleKeys.forEach { untrackMemoryEntry(it) }
            notifyCacheKeysInvalidated(staleKeys.toSet())
            store.deleteMediaEntries(staleKeys)
        }

        val (coilBytes, _) = baseCacheDir?.let { measureDirectory(File(it, "image_cache")) } ?: (0L to 0)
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
            notifyCacheKeysInvalidated(keys.toSet())
            deleteUnreferencedLocalFiles(toEvict)
            store.deleteMediaEntries(keys)
        }

        val maxBytes = maxCacheSize.maxBytes
        if (maxBytes != null) {
            val remainingMediaBytes = validEntries.sumOf { it.sizeBytes } - toEvict.sumOf { it.sizeBytes }
            if (remainingMediaBytes + coilBytes > maxBytes) {
                val ctx = appContext
                if (ctx != null && (ctx as? HikariaApplication)?.isImageLoaderCreated != false) {
                    runCatching { ctx.imageLoader.diskCache?.clear() }
                } else {
                    baseCacheDir?.let { deleteDirectoryContents(File(it, "image_cache")) }
                }
            }
        }
        store.pruneMediaProbesIfNeeded()
        return toEvict.size
    }

    @OptIn(ExperimentalCoilApi::class)
    fun clearCategories(categories: Set<MediaCacheCategory>) {
        if (categories.isEmpty()) return
        drainPendingDbWrites()
        ensureIndexLoaded()
        val entries = store.listMediaEntriesByCategories(categories)
        for (entry in entries) {
            untrackMemoryEntry(entry.cacheKey)
        }
        deleteUnreferencedLocalFiles(entries)
        store.deleteMediaEntries(entries.map { it.cacheKey })

        val ctx = appContext
        val coilLoaded = ctx != null && (ctx as? HikariaApplication)?.isImageLoaderCreated != false
        if (coilLoaded &&
            (MediaCacheCategory.PHOTOS in categories ||
                MediaCacheCategory.STICKERS in categories ||
                MediaCacheCategory.AVATARS in categories ||
                MediaCacheCategory.OTHER in categories)
        ) {
            runCatching { ctx!!.imageLoader.memoryCache?.clear() }
        }
        if (MediaCacheCategory.OTHER in categories) {
            if (coilLoaded) {
                runCatching { ctx!!.imageLoader.diskCache?.clear() }
            } else {
                baseCacheDir?.let { deleteDirectoryContents(File(it, "image_cache")) }
            }
            baseCacheDir?.let { deleteDirectoryContents(File(it, "camera")) }
            val otherDir = File(mediaRootDir, MediaCacheCategory.OTHER.dirName)
            deleteDirectoryContents(otherDir)
        }
    }

    fun clearRoomCache(roomId: Long, categories: Set<MediaCacheCategory>? = null) {
        drainPendingDbWrites()
        ensureIndexLoaded()
        val entries = store.listMediaEntriesByRoom(roomId, categories)
        for (entry in entries) {
            untrackMemoryEntry(entry.cacheKey)
        }
        deleteUnreferencedLocalFiles(entries)
        store.deleteMediaEntries(entries.map { it.cacheKey })
        val ctx = appContext
        if (ctx != null && (ctx as? HikariaApplication)?.isImageLoaderCreated != false) {
            runCatching { ctx.imageLoader.memoryCache?.clear() }
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    fun clearAllMediaCache() {
        drainPendingDbWrites()
        indexRwLock.writeLock().lock()
        try {
            synchronized(indexLoadLock) {
                memoryIndex.clear()
                urlToCacheKey.clear()
                messageToCacheKeys.clear()
                originalIdentityToCacheKey.clear()
                thumbnailIdentityToCacheKey.clear()
                probeCache.clear()
                localPathRefCounts.clear()
                verifiedFilePaths.clear()
                pendingTouchUpdates.clear()
                removedBeforeIndexLoad.clear()
                pendingDeletedKeys.clear()
                store.clearAllMediaEntries()
                indexLoaded = true
            }
        } finally {
            indexRwLock.writeLock().unlock()
        }
        deleteDirectoryContents(mediaRootDir)
        baseCacheDir?.let { deleteDirectoryContents(File(it, "camera")) }
        val ctx = appContext
        if (ctx != null && (ctx as? HikariaApplication)?.isImageLoaderCreated != false) {
            runCatching {
                ctx.imageLoader.memoryCache?.clear()
                ctx.imageLoader.diskCache?.clear()
            }
        } else {
            baseCacheDir?.let { deleteDirectoryContents(File(it, "image_cache")) }
        }
    }

    private fun scanMediaRootFileSizes(): HashMap<String, Long> {
        val sizes = HashMap<String, Long>(memoryIndex.size)
        if (!mediaRootDir.exists()) return sizes
        val topChildren = mediaRootDir.listFiles() ?: return sizes
        for (child in topChildren) {
            if (child.isDirectory) {
                val dirPrefix = "${child.name}/"
                child.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        sizes["$dirPrefix${file.name}"] = file.length()
                    }
                }
            } else if (child.isFile) {
                sizes[child.name] = child.length()
            }
        }
        return sizes
    }

    private fun cleanupTempAndOrphansAndCollectSizes(
        nowMs: Long,
        entries: List<MediaCacheEntry>,
    ): HashMap<String, Long> {
        val knownPaths = entries.mapTo(HashSet(entries.size)) { it.localPath }
        val sizes = HashMap<String, Long>(entries.size)
        if (mediaRootDir.exists()) {
            mediaRootDir.walkTopDown().forEach { file ->
                if (!file.isFile) return@forEach
                val rel = runCatching { file.relativeTo(mediaRootDir).invariantSeparatorsPath }.getOrNull()
                if (file.name.endsWith(".tmp")) {
                    if (nowMs - file.lastModified() > TEMP_FILE_TTL_MS) {
                        file.delete()
                    }
                } else if (rel != null) {
                    if (rel in knownPaths) {
                        sizes[rel] = file.length()
                    } else if (nowMs - file.lastModified() > TEMP_FILE_TTL_MS) {
                        file.delete()
                    }
                }
            }
        }
        val cameraDir = baseCacheDir?.let { File(it, "camera") }
        if (cameraDir != null && cameraDir.exists()) {
            cameraDir.listFiles()?.forEach { file ->
                if (file.isFile && nowMs - file.lastModified() > TEMP_FILE_TTL_MS) {
                    file.delete()
                }
            }
        }
        return sizes
    }

    private fun measureDirectory(dir: File): Pair<Long, Int> {
        if (!dir.exists()) return 0L to 0
        var total = 0L
        var count = 0
        dir.walkTopDown().forEach { file ->
            if (file.isFile) {
                total += file.length()
                count += 1
            }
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
        private const val TOUCH_THROTTLE_MS = 60_000L
        private const val TOUCH_FLUSH_DEBOUNCE_MS = 3_000L
        private const val DB_DRAIN_TIMEOUT_MS = 3_000L
        private const val FILE_VERIFY_TTL_MS = 30_000L
        private const val IMAGE_INSPECT_PREFIX_BYTES = 64 * 1024
        private const val TEMP_FILE_TTL_MS = 3600_000L
        private const val NT_URL_CACHE_TTL_MS = 60_000L
        private const val INITIAL_IN_MEMORY_PROBE_LIMIT = 512
        internal const val MAX_IN_MEMORY_PROBES = 1024
        internal const val MAX_PROBES_AFTER_AGGRESSIVE_TRIM = 256
        const val MAX_SOURCE_URL_LENGTH = 4096
        const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val IMAGE_ACCEPT_HEADER = "image/webp,image/apng,image/png,image/jpeg,image/*,*/*;q=0.8"

        fun isInlineDataUri(url: String): Boolean = url.startsWith("data:", ignoreCase = true)

        fun sanitizeSourceUrl(url: String): String =
            if (isInlineDataUri(url) || url.length > MAX_SOURCE_URL_LENGTH) "" else url

        private fun internCommonMimeType(mime: String): String = when (mime) {
            "image/jpeg" -> "image/jpeg"
            "image/png" -> "image/png"
            "image/gif" -> "image/gif"
            "image/webp" -> "image/webp"
            "video/mp4" -> "video/mp4"
            "audio/mpeg" -> "audio/mpeg"
            "audio/wav" -> "audio/wav"
            "audio/amr" -> "audio/amr"
            "application/octet-stream" -> "application/octet-stream"
            "" -> ""
            else -> mime
        }

        internal fun probeRemoteImageFormat(
            client: OkHttpClient,
            url: String,
        ): RemoteProbeHttpResult {
            fun buildBaseRequest(targetUrl: String): Request.Builder {
                val builder = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Accept", IMAGE_ACCEPT_HEADER)
                QqImageUrlPolicy.resolveImageReferer(targetUrl)?.let { referer ->
                    builder.header("Referer", referer)
                }
                return builder
            }

            fun executeWithSslFallback(builderFactory: (String) -> Request): Pair<Call, Response> {
                return try {
                    val call = client.newCall(builderFactory(url))
                    call to call.execute()
                } catch (sslErr: SSLException) {
                    val fallbackUrl = QqImageUrlPolicy.toHttpFallbackOnSslError(url) ?: throw sslErr
                    val call = client.newCall(builderFactory(fallbackUrl))
                    call to call.execute()
                }
            }

            val rangeRes = runCatching {
                val (call, resp) = executeWithSslFallback { target ->
                    buildBaseRequest(target)
                        .header("Range", "bytes=0-31")
                        .get()
                        .build()
                }
                resp.use { r ->
                    when (r.code) {
                        206, 200 -> {
                            val headerMime = r.header("Content-Type")
                                ?.substringBefore(';')
                                ?.trim()
                                ?.lowercase()
                                .orEmpty()
                            if (isLikelyInvalidImageContentType(headerMime)) {
                                if (r.code == 200) call.cancel()
                                return@use RemoteProbeHttpResult(ProbeHttpOutcome.TRANSIENT_FAILURE)
                            }
                            val body = r.body
                            val buf = ByteArray(32)
                            var readTotal = 0
                            if (body != null) {
                                body.byteStream().use { input ->
                                    while (readTotal < buf.size) {
                                        val n = input.read(buf, readTotal, buf.size - readTotal)
                                        if (n <= 0) break
                                        readTotal += n
                                    }
                                }
                            }
                            if (r.code == 200) {
                                call.cancel()
                            }
                            if (readTotal <= 0 || isLikelyInvalidImageBytes(buf, readTotal)) {
                                return@use RemoteProbeHttpResult(ProbeHttpOutcome.TRANSIENT_FAILURE)
                            }
                            val isGif = ImageContainerInspector.isGifHeader(buf, readTotal)
                            val totalLength = if (r.code == 206) {
                                QqImageUrlPolicy.parseContentRangeTotalLength(r.header("Content-Range"))
                            } else {
                                body?.contentLength()?.takeIf { it > 0L }
                            }
                            RemoteProbeHttpResult(
                                outcome = ProbeHttpOutcome.DEFINITIVE,
                                isGif = isGif,
                                contentLengthBytes = totalLength,
                            )
                        }
                        403, 404, 410 -> RemoteProbeHttpResult(ProbeHttpOutcome.RETRY_URL_REFRESH)
                        else -> null
                    }
                }
            }.getOrNull()

            if (rangeRes != null) {
                return rangeRes
            }

            // Fallback to HEAD when a server rejects Range requests (e.g. HTTP 400/405/416/501).
            return runCatching {
                val (_, resp) = executeWithSslFallback { target ->
                    buildBaseRequest(target).head().build()
                }
                resp.use { r ->
                    when {
                        r.isSuccessful -> {
                            val headerMime = r.header("Content-Type")
                                ?.substringBefore(';')
                                ?.trim()
                                ?.lowercase()
                                .orEmpty()
                            val contentLength = r.header("Content-Length")?.trim()?.toLongOrNull()?.takeIf { it > 0L }
                            when {
                                headerMime == "image/gif" -> RemoteProbeHttpResult(
                                    outcome = ProbeHttpOutcome.DEFINITIVE,
                                    isGif = true,
                                    contentLengthBytes = contentLength,
                                )
                                headerMime == "image/jpeg" ||
                                    headerMime == "image/jpg" ||
                                    headerMime == "image/png" ||
                                    headerMime == "image/webp" ||
                                    headerMime == "image/bmp" ||
                                    headerMime == "image/heif" ||
                                    headerMime == "image/heic" ||
                                    headerMime == "image/avif" -> RemoteProbeHttpResult(
                                    outcome = ProbeHttpOutcome.DEFINITIVE,
                                    isGif = false,
                                    contentLengthBytes = contentLength,
                                )
                                else -> RemoteProbeHttpResult(ProbeHttpOutcome.TRANSIENT_FAILURE)
                            }
                        }
                        r.code == 400 && BridgeJsonMapper.isNtMultimediaDownloadUrl(url) ->
                            RemoteProbeHttpResult(ProbeHttpOutcome.RETRY_URL_REFRESH)
                        r.code == 403 || r.code == 404 || r.code == 410 ->
                            RemoteProbeHttpResult(ProbeHttpOutcome.RETRY_URL_REFRESH)
                        else -> RemoteProbeHttpResult(ProbeHttpOutcome.TRANSIENT_FAILURE)
                    }
                }
            }.getOrDefault(RemoteProbeHttpResult(ProbeHttpOutcome.TRANSIENT_FAILURE))
        }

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
