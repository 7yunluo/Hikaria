// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

/**
 * Thread-safe tracker mapping (roomId, fileHash) -> FIFO queue of pending message IDs,
 * preventing collisions when the same content is sent concurrently to multiple rooms.
 */
class PendingUploadHashTracker {
    private val lock = Any()
    private val entries = HashMap<Pair<Long, String>, ArrayDeque<String>>()
    private val pendingIdToKeys = LinkedHashMap<String, MutableList<Pair<Long, String>>>()

    fun register(fileHash: String, roomId: Long, pendingId: String) {
        if (fileHash.isBlank() || pendingId.isBlank()) return
        synchronized(lock) {
            val key = roomId to fileHash
            val queue = entries.getOrPut(key) { ArrayDeque() }
            if (!queue.contains(pendingId)) {
                queue.addLast(pendingId)
                pendingIdToKeys.getOrPut(pendingId) { ArrayList(1) }.add(key)
            }
            while (pendingIdToKeys.size > MAX_TRACKED_PENDING) {
                val oldestId = pendingIdToKeys.keys.iterator().next()
                if (oldestId == pendingId) break
                removeByPendingIdLocked(oldestId)
            }
        }
    }

    fun consume(roomId: Long, fileHash: String?): String? {
        if (fileHash.isNullOrBlank()) return null
        synchronized(lock) {
            val key = roomId to fileHash
            val queue = entries[key] ?: return null
            val id = queue.removeFirstOrNull()
            if (queue.isEmpty()) {
                entries.remove(key)
            }
            if (id != null) {
                val keys = pendingIdToKeys[id]
                if (keys != null) {
                    keys.remove(key)
                    if (keys.isEmpty()) {
                        pendingIdToKeys.remove(id)
                    }
                }
            }
            return id
        }
    }

    fun removeByPendingId(pendingId: String) {
        if (pendingId.isBlank()) return
        synchronized(lock) {
            removeByPendingIdLocked(pendingId)
        }
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            pendingIdToKeys.clear()
        }
    }

    internal fun trackedPendingCountForTest(): Int = synchronized(lock) { pendingIdToKeys.size }

    private fun removeByPendingIdLocked(pendingId: String) {
        val keys = pendingIdToKeys.remove(pendingId) ?: return
        for (i in keys.indices) {
            val key = keys[i]
            val queue = entries[key] ?: continue
            queue.remove(pendingId)
            if (queue.isEmpty()) {
                entries.remove(key)
            }
        }
    }

    companion object {
        private const val MAX_TRACKED_PENDING = 256
    }
}
