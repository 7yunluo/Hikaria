// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

/**
 * Thread-safe, byte-budgeted LRU cache shared across Desktop and Android.
 *
 * - Enforces [maxBytes] on [put] / [getOrPut], while respecting [minEntries] so a single large
 *   item does not immediately thrash when `minEntries >= 1`.
 * - Caches each entry's computed weight at insertion time so byte accounting never drifts on
 *   overwrite, removal, or eviction.
 * - Invokes [onEvicted] strictly outside the internal lock to prevent lock-ordering deadlocks.
 * - Supports explicit memory-pressure trimming via [trimToBytes] and [clear].
 */
class ByteBudgetLruCache<K : Any, V : Any>(
    val maxBytes: Long,
    val minEntries: Int = 0,
    private val sizeOf: (K, V) -> Long,
    private val onEvicted: ((K, V) -> Unit)? = null,
    val maxEntries: Int = Int.MAX_VALUE,
) {
    init {
        require(maxBytes >= 0L) { "maxBytes must be >= 0 (was $maxBytes)" }
        require(minEntries >= 0) { "minEntries must be >= 0 (was $minEntries)" }
        require(maxEntries >= 0) { "maxEntries must be >= 0 (was $maxEntries)" }
    }

    private class Entry<V>(
        val value: V,
        val bytes: Long,
    )

    private val lock = Any()
    private val map = LinkedHashMap<K, Entry<V>>(16, 0.75f, true)
    private var totalBytes: Long = 0L

    fun get(key: K): V? = synchronized(lock) {
        map[key]?.value
    }

    fun containsKey(key: K): Boolean = synchronized(lock) {
        map.containsKey(key)
    }

    fun size(): Int = synchronized(lock) {
        map.size
    }

    fun currentBytes(): Long = synchronized(lock) {
        totalBytes
    }

    fun keysSnapshot(): Set<K> = synchronized(lock) {
        LinkedHashSet(map.keys)
    }

    fun put(key: K, value: V): V? {
        val entryBytes = sizeOf(key, value).coerceAtLeast(1L)
        var previousValue: V? = null
        var evicted: ArrayList<Pair<K, V>>? = null
        val trackEviction = onEvicted != null

        synchronized(lock) {
            if (minEntries == 0 && (entryBytes > maxBytes || maxEntries == 0)) {
                // Reject oversized entry without wiping existing cached entries.
                val prev = map.remove(key)
                if (prev != null) {
                    totalBytes = (totalBytes - prev.bytes).coerceAtLeast(0L)
                    previousValue = prev.value
                    if (trackEviction && prev.value !== value) {
                        evicted = ArrayList<Pair<K, V>>(1).apply { add(key to prev.value) }
                    }
                }
            } else {
                val prev = map.put(key, Entry(value, entryBytes))
                if (prev != null) {
                    totalBytes -= prev.bytes
                    previousValue = prev.value
                    if (trackEviction && prev.value !== value) {
                        evicted = ArrayList<Pair<K, V>>(4).apply { add(key to prev.value) }
                    }
                }
                totalBytes += entryBytes
                evicted = trimLocked(
                    targetBytes = maxBytes,
                    minKeepEntries = minEntries,
                    maxKeepEntries = maxEntries,
                    trackEviction = trackEviction,
                    collector = evicted,
                )
            }
        }

        notifyEvicted(evicted)
        return previousValue
    }

    /**
     * Returns the cached value for [key] if present; otherwise computes [compute] outside the lock
     * and inserts the result if another thread did not populate [key] concurrently.
     */
    inline fun getOrPut(key: K, compute: () -> V): V {
        get(key)?.let { return it }
        val computed = compute()
        return putIfAbsentOrGetExisting(key, computed)
    }

    @PublishedApi
    internal fun putIfAbsentOrGetExisting(key: K, computed: V): V {
        val entryBytes = sizeOf(key, computed).coerceAtLeast(1L)
        var evicted: ArrayList<Pair<K, V>>? = null
        val trackEviction = onEvicted != null
        val result: V

        synchronized(lock) {
            val existing = map[key]
            if (existing != null) {
                result = existing.value
            } else if (minEntries == 0 && (entryBytes > maxBytes || maxEntries == 0)) {
                // Return computed value without inserting or evicting existing cache entries.
                result = computed
            } else {
                map[key] = Entry(computed, entryBytes)
                totalBytes += entryBytes
                evicted = trimLocked(
                    targetBytes = maxBytes,
                    minKeepEntries = minEntries,
                    maxKeepEntries = maxEntries,
                    trackEviction = trackEviction,
                    collector = null,
                )
                result = computed
            }
        }

        notifyEvicted(evicted)
        return result
    }

    fun remove(key: K): V? {
        var removedValue: V? = null
        synchronized(lock) {
            val removed = map.remove(key)
            if (removed != null) {
                totalBytes = (totalBytes - removed.bytes).coerceAtLeast(0L)
                removedValue = removed.value
            }
        }
        if (removedValue != null) {
            onEvicted?.invoke(key, removedValue)
        }
        return removedValue
    }

    /**
     * Evicts least-recently-used entries until [currentBytes] is `<= targetBytes`.
     * Passing `0L` evicts every entry.
     */
    fun trimToBytes(targetBytes: Long) {
        val safeTarget = targetBytes.coerceAtLeast(0L)
        val trackEviction = onEvicted != null
        val evicted: ArrayList<Pair<K, V>>? = synchronized(lock) {
            trimLocked(
                targetBytes = safeTarget,
                minKeepEntries = 0,
                maxKeepEntries = maxEntries,
                trackEviction = trackEviction,
                collector = null,
            )
        }
        notifyEvicted(evicted)
    }

    fun clear() {
        val trackEviction = onEvicted != null
        val evicted: ArrayList<Pair<K, V>>? = synchronized(lock) {
            if (map.isEmpty()) {
                totalBytes = 0L
                null
            } else {
                val collected = if (trackEviction) {
                    ArrayList<Pair<K, V>>(map.size).apply {
                        for ((k, entry) in map) {
                            add(k to entry.value)
                        }
                    }
                } else {
                    null
                }
                map.clear()
                totalBytes = 0L
                collected
            }
        }
        notifyEvicted(evicted)
    }

    private fun trimLocked(
        targetBytes: Long,
        minKeepEntries: Int,
        maxKeepEntries: Int,
        trackEviction: Boolean,
        collector: ArrayList<Pair<K, V>>?,
    ): ArrayList<Pair<K, V>>? {
        if ((totalBytes <= targetBytes && map.size <= maxKeepEntries) || map.size <= minKeepEntries) {
            return collector
        }
        var out = collector
        val iterator = map.entries.iterator()
        while (iterator.hasNext() && (totalBytes > targetBytes || map.size > maxKeepEntries) && map.size > minKeepEntries) {
            val oldest = iterator.next()
            iterator.remove()
            totalBytes = (totalBytes - oldest.value.bytes).coerceAtLeast(0L)
            if (trackEviction) {
                val list = out ?: ArrayList<Pair<K, V>>(4).also { out = it }
                list.add(oldest.key to oldest.value.value)
            }
        }
        if (map.isEmpty()) {
            totalBytes = 0L
        }
        return out
    }

    private fun notifyEvicted(evicted: ArrayList<Pair<K, V>>?) {
        val callback = onEvicted ?: return
        if (evicted == null) return
        for (i in evicted.indices) {
            val (k, v) = evicted[i]
            callback(k, v)
        }
    }
}
