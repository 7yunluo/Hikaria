// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import im.yunluo7.hikaria.model.Message

data class ChatJumpOrigin(
    val anchorMessageId: String?,
    val firstVisibleIndex: Int,
    val firstVisibleOffset: Int,
    val wasAtBottom: Boolean,
)

class ChatJumpNavigator(
    private val maxDepth: Int = 20,
) {
    private val jumpStack = ArrayDeque<ChatJumpOrigin>()
    private val unreadBelowIds = LinkedHashSet<String>()

    val jumpDepth: Int get() = jumpStack.size
    val hasJumpBack: Boolean get() = jumpStack.isNotEmpty()
    val unreadBelowCount: Int get() = unreadBelowIds.size

    fun peekJumpOrigin(): ChatJumpOrigin? = jumpStack.lastOrNull()

    fun pushOrigin(origin: ChatJumpOrigin) {
        val top = jumpStack.lastOrNull()
        if (top != null) {
            if (origin.wasAtBottom && top.wasAtBottom) return
            if (!origin.anchorMessageId.isNullOrBlank() && origin.anchorMessageId == top.anchorMessageId) return
        }
        if (jumpStack.size >= maxDepth) {
            jumpStack.removeFirst()
        }
        jumpStack.addLast(origin)
    }

    fun popOrigin(): ChatJumpOrigin? = if (jumpStack.isEmpty()) null else jumpStack.removeLast()

    fun clearJumpStack() {
        jumpStack.clear()
    }

    fun onIncomingMessages(newMessages: List<Message>, isAtBottom: Boolean) {
        if (isAtBottom) {
            unreadBelowIds.clear()
            return
        }
        for (msg in newMessages) {
            if (!msg.isSelf && !msg.system && !msg.deleted && msg.id.isNotBlank()) {
                unreadBelowIds.add(msg.id)
            }
        }
    }

    fun onViewportAdvanced(displayedMessages: List<Message>, lastVisibleMessageIndex: Int) {
        if (displayedMessages.isEmpty() || lastVisibleMessageIndex >= displayedMessages.lastIndex) {
            unreadBelowIds.clear()
            return
        }
        if (lastVisibleMessageIndex < 0 || unreadBelowIds.isEmpty()) return
        val maxIdx = lastVisibleMessageIndex.coerceAtMost(displayedMessages.lastIndex)
        for (i in 0..maxIdx) {
            unreadBelowIds.remove(displayedMessages[i].id)
        }
    }

    fun clearAll() {
        jumpStack.clear()
        unreadBelowIds.clear()
    }

    fun formatBadgeText(extraUnreadCount: Int = 0): String? {
        val totalUnread = unreadBelowCount + extraUnreadCount.coerceAtLeast(0)
        return when {
            totalUnread > 0 -> if (totalUnread > 999) "999+" else totalUnread.toString()
            jumpDepth > 1 -> "↩$jumpDepth"
            jumpDepth == 1 -> "↩"
            else -> null
        }
    }
}

class UnreadAboveTracker {
    private var sessionUnreadCount: Int = 0
    private var targetMessageId: String? = null
    private var baselineTailMessageId: String? = null
    private var minRemainingCount: Int = 0
    private var dismissed: Boolean = false

    private var cachedAnchorMessagesRef: List<Message>? = null
    private var cachedAnchorMessagesSize: Int = -1
    private var cachedAnchorTargetId: String? = null
    private var cachedAnchorBaselineId: String? = null
    private var cachedAnchorSessionUnread: Int = -1
    private var cachedAnchorResult: Int? = null

    private fun invalidateAnchorCache() {
        cachedAnchorMessagesRef = null
        cachedAnchorMessagesSize = -1
        cachedAnchorResult = null
    }

    val isDismissed: Boolean get() = dismissed
    val currentTargetMessageId: String? get() = targetMessageId

    fun configure(
        unreadCount: Int,
        targetMsgId: String?,
        displayedMessages: List<Message>,
        allowCaptureBaseline: Boolean,
    ) {
        if (unreadCount <= 0) {
            clear()
            return
        }
        val cleanTarget = targetMsgId?.takeIf { it.isNotBlank() }
        val isNewSession = unreadCount != sessionUnreadCount ||
            (cleanTarget != null && targetMessageId != null && cleanTarget != targetMessageId)
        if (isNewSession) {
            sessionUnreadCount = unreadCount
            targetMessageId = cleanTarget
            baselineTailMessageId = if (allowCaptureBaseline) displayedMessages.lastOrNull()?.id else null
            minRemainingCount = unreadCount
            dismissed = false
            invalidateAnchorCache()
        } else {
            if (cleanTarget != null && targetMessageId == null) {
                targetMessageId = cleanTarget
                invalidateAnchorCache()
            }
            if (baselineTailMessageId == null && allowCaptureBaseline) {
                baselineTailMessageId = displayedMessages.lastOrNull()?.id
                invalidateAnchorCache()
            }
        }
    }

    fun resolveAnchorIndex(displayedMessages: List<Message>): Int? {
        if (sessionUnreadCount <= 0 || dismissed || displayedMessages.isEmpty()) return null
        if (cachedAnchorMessagesRef === displayedMessages &&
            cachedAnchorMessagesSize == displayedMessages.size &&
            cachedAnchorTargetId == targetMessageId &&
            cachedAnchorBaselineId == baselineTailMessageId &&
            cachedAnchorSessionUnread == sessionUnreadCount
        ) {
            return cachedAnchorResult
        }
        val explicitId = targetMessageId
        val resolved = if (!explicitId.isNullOrBlank()) {
            val exactIdx = displayedMessages.indexOfFirst { it.id == explicitId }
            if (exactIdx >= 0) {
                exactIdx
            } else {
                val tailIdx = baselineTailMessageId?.let { id ->
                    displayedMessages.indexOfFirst { it.id == id }.takeIf { it >= 0 }
                } ?: displayedMessages.lastIndex
                tailIdx - sessionUnreadCount + 1
            }
        } else {
            val tailIdx = baselineTailMessageId?.let { id ->
                displayedMessages.indexOfFirst { it.id == id }.takeIf { it >= 0 }
            } ?: displayedMessages.lastIndex
            tailIdx - sessionUnreadCount + 1
        }
        cachedAnchorMessagesRef = displayedMessages
        cachedAnchorMessagesSize = displayedMessages.size
        cachedAnchorTargetId = targetMessageId
        cachedAnchorBaselineId = baselineTailMessageId
        cachedAnchorSessionUnread = sessionUnreadCount
        cachedAnchorResult = resolved
        return resolved
    }

    fun resolveTargetMessageId(displayedMessages: List<Message>): String? {
        targetMessageId?.takeIf { it.isNotBlank() }?.let { return it }
        val anchorIdx = resolveAnchorIndex(displayedMessages) ?: return null
        if (displayedMessages.isEmpty()) return null
        return displayedMessages[anchorIdx.coerceIn(0, displayedMessages.lastIndex)].id
    }

    fun peekRemaining(
        displayedMessages: List<Message>,
        firstVisibleMessageIndex: Int,
    ): Int {
        if (sessionUnreadCount <= 0 || dismissed) return 0
        if (displayedMessages.isEmpty()) return minRemainingCount
        val anchorIdx = resolveAnchorIndex(displayedMessages) ?: return 0
        val raw = (firstVisibleMessageIndex - anchorIdx).coerceIn(0, sessionUnreadCount)
        return minOf(minRemainingCount, raw)
    }

    fun onViewportUpdated(
        displayedMessages: List<Message>,
        firstVisibleMessageIndex: Int,
    ): Int {
        if (sessionUnreadCount <= 0 || dismissed || displayedMessages.isEmpty()) {
            return if (dismissed) 0 else minRemainingCount
        }
        val next = peekRemaining(displayedMessages, firstVisibleMessageIndex)
        if (next < minRemainingCount) {
            minRemainingCount = next
        }
        if (minRemainingCount <= 0) {
            dismissed = true
            return 0
        }
        return minRemainingCount
    }

    fun dismiss() {
        dismissed = true
        minRemainingCount = 0
        invalidateAnchorCache()
    }

    fun clear() {
        sessionUnreadCount = 0
        targetMessageId = null
        baselineTailMessageId = null
        minRemainingCount = 0
        dismissed = false
        invalidateAnchorCache()
    }

    fun formatBannerText(remainingCount: Int, isLoading: Boolean = false): String? {
        if (isLoading) return "定位未读中…"
        if (remainingCount <= 0) return null
        val countText = if (remainingCount > 999) "999+" else remainingCount.toString()
        return "↑ $countText 条未读"
    }
}
