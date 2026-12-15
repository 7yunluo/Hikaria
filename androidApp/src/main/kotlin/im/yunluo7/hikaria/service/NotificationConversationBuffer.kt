// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.service

import im.yunluo7.hikaria.data.LEGACY_ACCOUNT_ID

data class AccountRoomKey(
    val accountId: String,
    val roomId: Long,
)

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
    val accountId: String = LEGACY_ACCOUNT_ID,
)

class NotificationConversationBuffer(
    private val maxMessagesPerRoom: Int = MAX_MESSAGES_PER_ROOM,
) {
    private val lock = Any()
    private val entriesByRoom = linkedMapOf<AccountRoomKey, MutableList<NotifiedMessageEntry>>()

    fun append(entry: NotifiedMessageEntry): List<NotifiedMessageEntry> = synchronized(lock) {
        val key = AccountRoomKey(entry.accountId, entry.roomId)
        val list = entriesByRoom.getOrPut(key) { mutableListOf() }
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
    ): Boolean = updateMessageImages(LEGACY_ACCOUNT_ID, roomId, messageId, images)

    fun updateMessageImages(
        accountId: String,
        roomId: Long,
        messageId: String,
        images: List<NotifiedImageAttachment>,
    ): Boolean {
        if (messageId.isBlank()) return false
        return synchronized(lock) {
            val list = entriesByRoom[AccountRoomKey(accountId, roomId)] ?: return false
            val idx = list.indexOfFirst { it.messageId == messageId }
            if (idx < 0) return false
            val existing = list[idx]
            if (existing.images == images) return false
            list[idx] = existing.copy(images = images)
            true
        }
    }

    fun removeMessage(messageId: String): Set<Long> =
        removeMessageForKeys(messageId).mapTo(linkedSetOf()) { it.roomId }

    fun removeMessageForKeys(messageId: String, accountId: String? = null): Set<AccountRoomKey> {
        if (messageId.isBlank()) return emptySet()
        return synchronized(lock) {
            val affected = linkedSetOf<AccountRoomKey>()
            val iter = entriesByRoom.entries.iterator()
            while (iter.hasNext()) {
                val (key, list) = iter.next()
                if (accountId != null && key.accountId != accountId) continue
                if (list.removeAll { it.messageId == messageId }) {
                    affected.add(key)
                    if (list.isEmpty()) {
                        iter.remove()
                    }
                }
            }
            affected
        }
    }

    fun clearRoom(roomId: Long) = clearRoom(LEGACY_ACCOUNT_ID, roomId)

    fun clearRoom(accountId: String, roomId: Long) {
        synchronized(lock) {
            entriesByRoom.remove(AccountRoomKey(accountId, roomId))
        }
    }

    fun clearAccount(accountId: String): Set<Long> = synchronized(lock) {
        val removedRooms = linkedSetOf<Long>()
        val iter = entriesByRoom.entries.iterator()
        while (iter.hasNext()) {
            val (key, _) = iter.next()
            if (key.accountId == accountId) {
                removedRooms.add(key.roomId)
                iter.remove()
            }
        }
        removedRooms
    }

    fun messagesFor(roomId: Long): List<NotifiedMessageEntry> =
        messagesFor(LEGACY_ACCOUNT_ID, roomId)

    fun messagesFor(accountId: String, roomId: Long): List<NotifiedMessageEntry> = synchronized(lock) {
        entriesByRoom[AccountRoomKey(accountId, roomId)]?.toList().orEmpty()
    }

    fun activeRoomIds(): Set<Long> = synchronized(lock) {
        entriesByRoom.keys.mapTo(linkedSetOf()) { it.roomId }
    }

    fun activeKeys(): Set<AccountRoomKey> = synchronized(lock) {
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
