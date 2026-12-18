// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lock-free-read, bounded two-generation cache for pure immutable protocol/formatting results.
 *
 * Total retained entries across hot + cold generations stays bounded around [maxEntries] without
 * suffering whole-cache clear cliffs or read-path lock contention across UI and IO threads.
 */
internal class BoundedLruCache<K : Any, V : Any>(
    maxEntries: Int,
) {
    private val generationLimit: Int = (maxEntries / 2).coerceAtLeast(16)
    private val initialCapacity: Int = (generationLimit / 2).coerceIn(16, 256)
    private val rotateLock = Any()

    @Volatile
    private var hot: ConcurrentHashMap<K, V> = ConcurrentHashMap(initialCapacity)

    @Volatile
    private var cold: ConcurrentHashMap<K, V> = ConcurrentHashMap(16)

    private val hotSize = AtomicInteger(0)

    fun get(key: K): V? {
        val currentHot = hot
        currentHot[key]?.let { return it }
        val found = cold[key] ?: return null
        put(key, found)
        return found
    }

    fun put(key: K, value: V) {
        val currentHot = hot
        val previous = currentHot.put(key, value)
        if (previous == null && hotSize.incrementAndGet() >= generationLimit) {
            rotateIfNeeded(currentHot)
        }
    }

    inline fun getOrPut(key: K, compute: () -> V): V {
        get(key)?.let { return it }
        val computed = compute()
        put(key, computed)
        return computed
    }

    fun clear() {
        synchronized(rotateLock) {
            hot = ConcurrentHashMap(initialCapacity)
            cold = ConcurrentHashMap(16)
            hotSize.set(0)
        }
    }

    private fun rotateIfNeeded(observedHot: ConcurrentHashMap<K, V>) {
        synchronized(rotateLock) {
            if (hot === observedHot && hotSize.get() >= generationLimit) {
                cold = hot
                hot = ConcurrentHashMap(initialCapacity)
                hotSize.set(0)
            }
        }
    }
}

/**
 * Variant of [BoundedLruCache] that also memoizes `null` outcomes via an internal sentinel.
 */
internal class NullableBoundedLruCache<K : Any, V : Any>(
    maxEntries: Int,
) {
    internal val backing = BoundedLruCache<K, Any>(maxEntries)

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

    fun clear() {
        backing.clear()
    }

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
 * Shared OkHttpClient for QQ Group Web API clients so they reuse one connection pool and dispatcher
 * rather than spawning isolated pools per client instance.
 */
internal object SharedGroupWebHttpClient {
    val client: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 8
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
