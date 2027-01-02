// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.net.Proxy
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Conservative heap-size estimate for cached strings (header + UTF-16 char array upper bound).
 */
internal fun estimateStringBytes(s: String?): Long =
    if (s == null) 0L else 48L + s.length.toLong() * 2L

/**
 * Lock-free-read, bounded two-generation cache for pure immutable protocol/formatting results.
 *
 * Enforces both entry count ([maxEntries]) and optional byte-weight ([maxWeightBytes]) budgets
 * across hot + cold generations without suffering whole-cache clear cliffs or read-path lock
 * contention across UI and IO threads. Supports memory-pressure trimming via [trim].
 */
internal class BoundedLruCache<K : Any, V : Any>(
    maxEntries: Int,
    maxWeightBytes: Long = Long.MAX_VALUE,
    private val weightOf: ((K, V) -> Long)? = null,
) {
    private val generationLimit: Int = (maxEntries / 2).coerceAtLeast(16)
    private val generationWeightLimit: Long = if (maxWeightBytes == Long.MAX_VALUE) {
        Long.MAX_VALUE
    } else {
        (maxWeightBytes / 2L).coerceAtLeast(1024L)
    }
    private val initialCapacity: Int = (generationLimit / 2).coerceIn(16, 128)
    private val rotateLock = Any()

    @Volatile
    private var hot: ConcurrentHashMap<K, V> = ConcurrentHashMap(16)

    @Volatile
    private var cold: ConcurrentHashMap<K, V> = ConcurrentHashMap(16)

    private val hotSize = AtomicInteger(0)
    private val hotWeight = AtomicLong(0L)

    fun get(key: K): V? {
        val currentHot = hot
        currentHot[key]?.let { return it }
        val found = cold[key] ?: return null
        put(key, found)
        return found
    }

    fun put(key: K, value: V) {
        val entryWeight = weightOf?.invoke(key, value)?.coerceAtLeast(1L) ?: 0L
        // Never pin a single oversized item beyond the generation weight ceiling.
        if (entryWeight > 0L && entryWeight > generationWeightLimit) return
        val currentHot = hot
        val previous = currentHot.put(key, value)
        if (previous == null) {
            val nextCount = hotSize.incrementAndGet()
            val nextWeight = if (entryWeight > 0L) hotWeight.addAndGet(entryWeight) else 0L
            if (nextCount >= generationLimit ||
                (generationWeightLimit != Long.MAX_VALUE && nextWeight >= generationWeightLimit)
            ) {
                rotateIfNeeded(currentHot)
            }
        } else if (entryWeight > 0L && previous !== value) {
            val prevWeight = weightOf?.invoke(key, previous)?.coerceAtLeast(1L) ?: 0L
            val delta = entryWeight - prevWeight
            if (delta != 0L) {
                val nextWeight = hotWeight.addAndGet(delta)
                if (generationWeightLimit != Long.MAX_VALUE && nextWeight >= generationWeightLimit) {
                    rotateIfNeeded(currentHot)
                }
            }
        }
    }

    inline fun getOrPut(key: K, compute: () -> V): V {
        get(key)?.let { return it }
        val computed = compute()
        put(key, computed)
        return computed
    }

    fun remove(key: K): V? {
        val removedHot = hot.remove(key)
        val removedCold = cold.remove(key)
        val removed = removedHot ?: removedCold
        if (removedHot != null) {
            hotSize.updateAndGet { (it - 1).coerceAtLeast(0) }
            val w = weightOf?.invoke(key, removedHot)?.coerceAtLeast(1L) ?: 0L
            if (w > 0L) {
                hotWeight.updateAndGet { (it - w).coerceAtLeast(0L) }
            }
        }
        return removed
    }

    /**
     * Trims cached entries under memory pressure.
     * - `aggressive = false`: drops the cold generation; if cold was already empty and hot is
     *   substantially populated, demotes hot to empty/half to reclaim memory immediately.
     * - `aggressive = true`: drops both hot and cold generations with minimal initial table size.
     */
    fun trim(aggressive: Boolean) {
        synchronized(rotateLock) {
            if (aggressive) {
                hot = ConcurrentHashMap(16)
                cold = ConcurrentHashMap(16)
                hotSize.set(0)
                hotWeight.set(0L)
                return
            }
            val hadCold = cold.isNotEmpty()
            if (hadCold) {
                cold = ConcurrentHashMap(16)
            } else if (hotSize.get() > (generationLimit / 4).coerceAtLeast(8) ||
                (generationWeightLimit != Long.MAX_VALUE && hotWeight.get() > generationWeightLimit / 4L)
            ) {
                val currentHot = hot
                val targetRemove = (currentHot.size / 2).coerceAtLeast(1)
                var removed = 0
                var removedWeight = 0L
                val it = currentHot.entries.iterator()
                while (it.hasNext() && removed < targetRemove) {
                    val entry = it.next()
                    val w = weightOf?.invoke(entry.key, entry.value)?.coerceAtLeast(1L) ?: 0L
                    it.remove()
                    removed++
                    removedWeight += w
                }
                hotSize.updateAndGet { (it - removed).coerceAtLeast(0) }
                if (removedWeight > 0L) {
                    hotWeight.updateAndGet { (it - removedWeight).coerceAtLeast(0L) }
                }
            }
        }
    }

    /**
     * Trims cached entries down to at most [maxKeepEntries] hot entries (dropping the cold
     * generation first, topping up from cold only when hot has fewer than [maxKeepEntries]
     * entries right after a generation rotation). Passing `0` clears the cache completely.
     */
    fun trimRetainingAtMost(maxKeepEntries: Int) {
        val keepLimit = maxKeepEntries.coerceAtLeast(0)
        if (keepLimit == 0) {
            trim(aggressive = true)
            return
        }
        synchronized(rotateLock) {
            val currentHot = hot
            val currentCold = cold
            if (currentHot.size <= keepLimit && currentCold.isEmpty()) {
                return
            }
            val kept = ConcurrentHashMap<K, V>(keepLimit.coerceAtMost(128))
            var count = 0
            var weight = 0L
            for ((k, v) in currentHot) {
                if (count >= keepLimit) break
                kept[k] = v
                count++
                weight += weightOf?.invoke(k, v)?.coerceAtLeast(1L) ?: 0L
            }
            if (count < keepLimit && currentCold.isNotEmpty()) {
                for ((k, v) in currentCold) {
                    if (count >= keepLimit) break
                    if (kept.putIfAbsent(k, v) == null) {
                        count++
                        weight += weightOf?.invoke(k, v)?.coerceAtLeast(1L) ?: 0L
                    }
                }
            }
            hot = kept
            cold = ConcurrentHashMap(16)
            hotSize.set(count)
            hotWeight.set(weight)
        }
    }

    fun clear() {
        trim(aggressive = true)
    }

    internal fun estimatedEntries(): Int = hot.size + cold.size

    internal fun estimatedHotWeightBytes(): Long = hotWeight.get()

    internal fun isEmpty(): Boolean = hot.isEmpty() && cold.isEmpty()

    private fun rotateIfNeeded(observedHot: ConcurrentHashMap<K, V>) {
        synchronized(rotateLock) {
            if (hot === observedHot && (
                    hotSize.get() >= generationLimit ||
                        (generationWeightLimit != Long.MAX_VALUE && hotWeight.get() >= generationWeightLimit)
                    )
            ) {
                cold = hot
                hot = ConcurrentHashMap(initialCapacity)
                hotSize.set(0)
                hotWeight.set(0L)
            }
        }
    }
}

/**
 * Variant of [BoundedLruCache] that also memoizes `null` outcomes via an internal sentinel.
 */
internal class NullableBoundedLruCache<K : Any, V : Any>(
    maxEntries: Int,
    maxWeightBytes: Long = Long.MAX_VALUE,
    weightOf: ((K, V?) -> Long)? = null,
) {
    internal val backing = BoundedLruCache<K, Any>(
        maxEntries = maxEntries,
        maxWeightBytes = maxWeightBytes,
        weightOf = weightOf?.let { fn ->
            @Suppress("UNCHECKED_CAST")
            { k, raw -> fn(k, if (raw === NULL_SENTINEL) null else raw as V) }
        },
    )

    @Suppress("UNCHECKED_CAST")
    inline fun getOrPut(key: K, compute: () -> V?): V? {
        val cached = backing.get(key)
        if (cached != null) {
            return if (cached === NULL_SENTINEL) null else cached as V
        }
        val computed = compute()
        backing.put(key, computed ?: NULL_SENTINEL)
        return computed
    }

    fun trim(aggressive: Boolean) {
        backing.trim(aggressive)
    }

    fun clear() {
        backing.clear()
    }

    internal fun estimatedEntries(): Int = backing.estimatedEntries()

    internal companion object {
        internal val NULL_SENTINEL = Any()
    }
}

/**
 * Thread-local [MessageDigest] pool to avoid repeated JCA provider lookup overhead on hot hash paths.
 */
internal object ThreadLocalDigests {
    private val md5Local = ThreadLocal.withInitial { MessageDigest.getInstance("MD5") }
    private val sha256Local = ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }

    fun md5(): MessageDigest = (md5Local.get() ?: MessageDigest.getInstance("MD5")).apply { reset() }

    fun sha256(): MessageDigest = (sha256Local.get() ?: MessageDigest.getInstance("SHA-256")).apply { reset() }
}

/**
 * Consolidated OkHttpClient base for `:shared` HTTP/WebSocket clients so they share one
 * [Dispatcher] and [ConnectionPool] instead of allocating isolated pools & thread executors per
 * client class or per instance.
 */
internal object SharedHttpClients {
    private val initialized = AtomicBoolean(false)

    val baseClient: OkHttpClient by lazy {
        initialized.set(true)
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 12
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .build()
    }

    val baseNoProxyClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .build()
    }

    fun evictIdleConnections() {
        if (initialized.get()) {
            runCatching { baseClient.connectionPool.evictAll() }
        }
    }
}

/**
 * Shared OkHttpClient for QQ Group Web API clients deriving from [SharedHttpClients.baseClient]
 * so they reuse the shared connection pool and dispatcher.
 */
internal object SharedGroupWebHttpClient {
    val client: OkHttpClient by lazy {
        SharedHttpClients.baseClient.newBuilder()
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
