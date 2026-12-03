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

    fun register(fileHash: String, roomId: Long, pendingId: String) {
        if (fileHash.isBlank() || pendingId.isBlank()) return
        synchronized(lock) {
            val queue = entries.getOrPut(roomId to fileHash) { ArrayDeque() }
            if (!queue.contains(pendingId)) {
                queue.addLast(pendingId)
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
            return id
        }
    }

    fun removeByPendingId(pendingId: String) {
        if (pendingId.isBlank()) return
        synchronized(lock) {
            val it = entries.iterator()
            while (it.hasNext()) {
                val entry = it.next()
                entry.value.removeAll { it == pendingId }
                if (entry.value.isEmpty()) {
                    it.remove()
                }
            }
        }
    }
}
