// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.service

data class NotifiedImageAttachment(
    val contentUri: String,
    val mimeType: String,
    val fallbackLabel: String,
)

data class NotifiedMessageEntry(
    val messageId: String,
    val roomId: Long,
    val senderId: Long,
    val senderName: String,
    val text: String,
    val timestampMs: Long,
    val isSelf: Boolean = false,
    val captionText: String = "",
    val images: List<NotifiedImageAttachment> = emptyList(),
)

class NotificationConversationBuffer(
    private val maxMessagesPerRoom: Int = MAX_MESSAGES_PER_ROOM,
) {
    private val lock = Any()
    private val entriesByRoom = linkedMapOf<Long, MutableList<NotifiedMessageEntry>>()

    fun append(entry: NotifiedMessageEntry): List<NotifiedMessageEntry> = synchronized(lock) {
        val list = entriesByRoom.getOrPut(entry.roomId) { mutableListOf() }
        if (entry.messageId.isNotBlank()) {
            val existingIdx = list.indexOfFirst { it.messageId == entry.messageId }
            if (existingIdx >= 0) {
                list[existingIdx] = entry
                return list.toList()
            }
        }
        list.add(entry)
        while (list.size > maxMessagesPerRoom) {
            list.removeAt(0)
        }
        list.toList()
    }

    fun updateMessageImages(
        roomId: Long,
        messageId: String,
        images: List<NotifiedImageAttachment>,
    ): Boolean {
        if (messageId.isBlank()) return false
        return synchronized(lock) {
            val list = entriesByRoom[roomId] ?: return false
            val idx = list.indexOfFirst { it.messageId == messageId }
            if (idx < 0) return false
            val existing = list[idx]
            if (existing.images == images) return false
            list[idx] = existing.copy(images = images)
            true
        }
    }

    fun removeMessage(messageId: String): Set<Long> {
        if (messageId.isBlank()) return emptySet()
        return synchronized(lock) {
            val affected = linkedSetOf<Long>()
            val iter = entriesByRoom.entries.iterator()
            while (iter.hasNext()) {
                val (roomId, list) = iter.next()
                if (list.removeAll { it.messageId == messageId }) {
                    affected.add(roomId)
                    if (list.isEmpty()) {
                        iter.remove()
                    }
                }
            }
            affected
        }
    }

    fun clearRoom(roomId: Long) {
        synchronized(lock) {
            entriesByRoom.remove(roomId)
        }
    }

    fun messagesFor(roomId: Long): List<NotifiedMessageEntry> = synchronized(lock) {
        entriesByRoom[roomId]?.toList().orEmpty()
    }

    fun activeRoomIds(): Set<Long> = synchronized(lock) {
        entriesByRoom.keys.toSet()
    }

    fun clearAll() {
        synchronized(lock) {
            entriesByRoom.clear()
        }
    }

    companion object {
        const val MAX_MESSAGES_PER_ROOM = 8
    }
}
