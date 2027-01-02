// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshots.Snapshot
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLongArray

object AvatarRefreshState {
    private const val STRIPE_COUNT = 16
    private const val MAX_TRACKED_BUMPED_IDS = 512

    private val mapLock = Any()
    private val atomicStripeEpochs = AtomicLongArray(STRIPE_COUNT)
    private val stripeEpochs = Array(STRIPE_COUNT) { mutableLongStateOf(0L) }
    private val versions = ConcurrentHashMap<Long, Long>()
    private val lruOrder = LinkedHashMap<Long, Unit>(16, 0.75f, true)

    private fun stripeIndex(entityId: Long): Int =
        ((entityId xor (entityId ushr 32)).toInt() and Int.MAX_VALUE) % STRIPE_COUNT

    fun versionFor(entityId: Long): Long {
        // Subscribe to one of 16 striped epochs so cold reads allocate zero per-ID state
        // and single-user bumps avoid invalidating unrelated avatars in other stripes.
        @Suppress("UNUSED_EXPRESSION")
        stripeEpochs[stripeIndex(entityId)].longValue
        return versions[entityId] ?: 0L
    }

    fun bump(entityId: Long) {
        if (entityId == 0L) return
        synchronized(mapLock) {
            val next = (versions[entityId] ?: 0L) + 1L
            versions[entityId] = next
            lruOrder[entityId] = Unit
            while (versions.size > MAX_TRACKED_BUMPED_IDS) {
                val eldest = lruOrder.keys.firstOrNull() ?: break
                lruOrder.remove(eldest)
                if (eldest != entityId) {
                    versions.remove(eldest)
                }
            }
        }
        // Mutate Compose snapshot state outside mapLock and inside a mutable snapshot so
        // off-EDT IO callers publish apply notifications safely without lock-order inversion.
        val idx = stripeIndex(entityId)
        val nextEpoch = atomicStripeEpochs.incrementAndGet(idx)
        writeStripeEpochSafely(idx, nextEpoch)
    }

    fun clear() {
        val hadEntries = synchronized(mapLock) {
            val nonEmpty = versions.isNotEmpty()
            versions.clear()
            lruOrder.clear()
            nonEmpty
        }
        if (hadEntries) {
            val nextEpochs = LongArray(STRIPE_COUNT) { i -> atomicStripeEpochs.incrementAndGet(i) }
            runCatching {
                Snapshot.withMutableSnapshot {
                    for (i in 0 until STRIPE_COUNT) {
                        stripeEpochs[i].longValue = nextEpochs[i]
                    }
                }
            }.onFailure {
                for (i in 0 until STRIPE_COUNT) {
                    stripeEpochs[i].longValue = nextEpochs[i]
                }
            }
        }
    }

    private fun writeStripeEpochSafely(index: Int, value: Long) {
        runCatching {
            Snapshot.withMutableSnapshot {
                stripeEpochs[index].longValue = value
            }
        }.onFailure {
            stripeEpochs[index].longValue = value
        }
    }

    internal fun trackedCount(): Int = versions.size
}
