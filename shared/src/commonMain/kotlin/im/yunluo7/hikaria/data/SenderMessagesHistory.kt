// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message

@Immutable
data class SenderMessagesPageState(
    val messages: List<Message> = emptyList(),
    val fetchedOffset: Int = 0,
    val hasMore: Boolean = true,
)

/**
 * Shared chronological merge + pagination reducer for the "only view this sender's messages" sub-screen.
 *
 * Online Bridge storage returns each page in oldest-to-newest order (page 0 = latest 20, page 1 = previous 20),
 * while offline local cache queries return newest-to-oldest order. Normalizing through
 * [MessageWindowReducer.MESSAGE_ORDER] guarantees strictly ascending chronological order (oldest at index 0,
 * newest at lastIndex) so both Android and Desktop can render with `LazyColumn(reverseLayout = true)` just like
 * the main chat view.
 */
object SenderMessagesHistory {
    const val DEFAULT_PAGE_SIZE = 20

    fun mergePage(
        current: SenderMessagesPageState,
        fetched: List<Message>,
        reset: Boolean,
        pageSize: Int = DEFAULT_PAGE_SIZE,
    ): SenderMessagesPageState {
        val base = if (reset) emptyList() else current.messages
        val byId = LinkedHashMap<String, Message>(base.size + fetched.size)
        val blankIdMessages = mutableListOf<Message>()
        val existingIds = HashSet<String>(base.size * 2)

        for (msg in base) {
            if (msg.id.isNotBlank()) {
                byId[msg.id] = msg
                existingIds.add(msg.id)
            } else {
                blankIdMessages.add(msg)
            }
        }

        var newlyAdded = 0
        for (msg in fetched) {
            if (msg.id.isNotBlank()) {
                if (existingIds.add(msg.id)) {
                    newlyAdded++
                }
                byId[msg.id] = msg
            } else {
                blankIdMessages.add(msg)
                newlyAdded++
            }
        }

        val combined = ArrayList<Message>(byId.size + blankIdMessages.size)
        combined.addAll(byId.values)
        combined.addAll(blankIdMessages)
        if (combined.size > 1) {
            combined.sortWith(MessageWindowReducer.MESSAGE_ORDER)
        }

        val nextOffset = if (reset) fetched.size else current.fetchedOffset + fetched.size
        val hasMore = if (reset) {
            fetched.size >= pageSize
        } else {
            fetched.size >= pageSize && newlyAdded > 0
        }

        return SenderMessagesPageState(
            messages = combined,
            fetchedOffset = nextOffset,
            hasMore = hasMore,
        )
    }

    fun resolveDisplayName(
        senderId: Long,
        senderName: String,
        member: GroupMember?,
        selfUin: Long,
        selfNick: String,
    ): String {
        return member?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: senderName.trim().takeIf { it.isNotBlank() }
            ?: (if (selfUin > 0L && senderId == selfUin) selfNick.trim().takeIf { it.isNotBlank() } else null)
            ?: senderId.toString()
    }

    fun formatSubtitle(
        isSelf: Boolean,
        messageCount: Int,
        isInitialLoading: Boolean,
        hasMore: Boolean,
        roomName: String = "",
    ): String {
        val prefix = if (isSelf) "只看我的发言" else "只看TA的发言"
        val roomHint = roomName.trim().takeIf { it.isNotBlank() }
        return when {
            isInitialLoading && messageCount == 0 -> "$prefix · 加载中…"
            messageCount == 0 -> if (roomHint != null) "$prefix · $roomHint" else prefix
            hasMore -> "$prefix · 已加载 $messageCount 条"
            else -> "$prefix · 共 $messageCount 条"
        }
    }
}
