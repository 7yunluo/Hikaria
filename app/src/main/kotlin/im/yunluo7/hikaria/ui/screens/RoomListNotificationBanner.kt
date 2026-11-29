// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode

internal enum class RoomBannerDirection { UP, DOWN }

internal data class RoomUnreadSignature(
    val unreadCount: Int,
    val utime: Long,
    val mention: MentionType,
)

internal data class RoomListNotificationBanner(
    val targetEntryKey: String,
    val targetIndex: Int,
    val targetLabel: String,
    val targetRoomId: Long?,
    val direction: RoomBannerDirection,
    val offscreenRoomCount: Int,
    val totalUnreadCount: Int,
    val hasMentionMe: Boolean,
    val candidateSignatures: Map<String, RoomUnreadSignature>,
)

private data class NotifiableEntry(
    val key: String,
    val index: Int,
    val roomId: Long?,
    val label: String,
    val signature: RoomUnreadSignature,
)

private val TargetOrder: Comparator<NotifiableEntry> =
    compareByDescending<NotifiableEntry> { it.signature.utime }
        .thenByDescending { it.signature.mention == MentionType.ME }
        .thenBy { it.index }

internal fun isRoomNotifiableUnread(room: Room, prefs: AppPreferencesState): Boolean {
    if (room.unreadCount <= 0) return false
    return when (room.effectiveNotifyMode) {
        RoomNotifyMode.BLOCK -> false
        RoomNotifyMode.NOTIFY -> true
        RoomNotifyMode.RECEIVE_NO_NOTIFY, RoomNotifyMode.GROUP_ASSISTANT -> when (room.effectiveMention) {
            MentionType.ME -> true
            MentionType.ALL -> !prefs.disableAtAll
            MentionType.NONE -> false
        }
    }
}

/**
 * 追踪会话列表中“当前视口之外”的通知型未读会话，用于顶部悬浮跳转胶囊。
 * 纯逻辑，无 Compose/Android 依赖。
 */
internal class RoomListNotificationTracker {
    private var initialized = false
    private val previousSignatures = HashMap<String, RoomUnreadSignature>()
    private val pendingBelow = LinkedHashMap<String, RoomUnreadSignature>()
    private val dismissed = HashMap<String, RoomUnreadSignature>()

    /** @return 内部状态（待提示 / 已关闭）是否发生变化，调用方据此触发重算 */
    fun observe(
        entries: List<RoomListEntry>,
        prefs: AppPreferencesState,
        visibleRange: IntRange,
        searchActive: Boolean,
    ): Boolean {
        if (searchActive) return false
        val candidates = collect(entries, prefs)
        val byKey = candidates.associateBy { it.key }
        val hasViewport = !visibleRange.isEmpty()
        var changed = false

        val dismissedIt = dismissed.entries.iterator()
        while (dismissedIt.hasNext()) {
            val e = dismissedIt.next()
            val c = byKey[e.key]
            val nowVisible = c != null && hasViewport && c.index in visibleRange
            if (c == null || c.signature != e.value || nowVisible) {
                dismissedIt.remove()
                changed = true
            }
        }

        val pendingIt = pendingBelow.entries.iterator()
        while (pendingIt.hasNext()) {
            val e = pendingIt.next()
            val c = byKey[e.key]
            val stillBelow = c != null && hasViewport && c.index > visibleRange.last
            val isDismissed = c != null && dismissed[e.key] == c.signature
            if (c == null || !stillBelow || isDismissed) {
                pendingIt.remove()
                changed = true
            }
        }

        if (initialized && hasViewport) {
            for (c in candidates) {
                if (c.index <= visibleRange.last) continue
                if (dismissed[c.key] == c.signature) continue
                val prev = previousSignatures[c.key]
                if (isNewerThan(c.signature, prev)) {
                    if (pendingBelow.put(c.key, c.signature) != c.signature) changed = true
                }
            }
        }

        if (entries.isNotEmpty()) {
            previousSignatures.clear()
            candidates.forEach { previousSignatures[it.key] = it.signature }
            initialized = true
        }
        return changed
    }

    fun resolve(
        entries: List<RoomListEntry>,
        prefs: AppPreferencesState,
        visibleRange: IntRange,
        searchActive: Boolean,
    ): RoomListNotificationBanner? {
        if (searchActive || visibleRange.isEmpty() || entries.isEmpty()) return null
        val candidates = collect(entries, prefs)

        val above = candidates.filter { it.index < visibleRange.first && dismissed[it.key] != it.signature }
        if (above.isNotEmpty()) {
            return buildBanner(above, RoomBannerDirection.UP)
        }
        val below = candidates.filter {
            it.index > visibleRange.last && pendingBelow.containsKey(it.key) && dismissed[it.key] != it.signature
        }
        if (below.isNotEmpty()) {
            return buildBanner(below, RoomBannerDirection.DOWN)
        }
        return null
    }

    fun dismiss(banner: RoomListNotificationBanner) {
        banner.candidateSignatures.forEach { (key, signature) ->
            dismissed[key] = signature
            pendingBelow.remove(key)
        }
    }

    private fun buildBanner(group: List<NotifiableEntry>, direction: RoomBannerDirection): RoomListNotificationBanner {
        val target = group.sortedWith(TargetOrder).first()
        return RoomListNotificationBanner(
            targetEntryKey = target.key,
            targetIndex = target.index,
            targetLabel = target.label,
            targetRoomId = target.roomId,
            direction = direction,
            offscreenRoomCount = group.size,
            totalUnreadCount = group.sumOf { it.signature.unreadCount },
            hasMentionMe = group.any { it.signature.mention == MentionType.ME },
            candidateSignatures = group.associate { it.key to it.signature },
        )
    }

    private fun isNewerThan(cur: RoomUnreadSignature, prev: RoomUnreadSignature?): Boolean {
        if (prev == null) return true
        return cur.unreadCount > prev.unreadCount ||
            cur.utime > prev.utime ||
            (cur.mention == MentionType.ME && prev.mention != MentionType.ME) ||
            (cur.mention == MentionType.ALL && prev.mention == MentionType.NONE)
    }

    private fun collect(entries: List<RoomListEntry>, prefs: AppPreferencesState): List<NotifiableEntry> =
        entries.mapIndexedNotNull { index, entry ->
            when (entry) {
                is RoomListEntry.Conversation -> {
                    val room = entry.room
                    if (!isRoomNotifiableUnread(room, prefs)) {
                        null
                    } else {
                        NotifiableEntry(
                            key = entry.key,
                            index = index,
                            roomId = room.roomId,
                            label = room.roomName.ifBlank { room.roomId.toString() },
                            signature = RoomUnreadSignature(room.unreadCount, room.utime, room.effectiveMention),
                        )
                    }
                }

                is RoomListEntry.GroupAssistant -> {
                    val matched = entry.rooms.filter { isRoomNotifiableUnread(it, prefs) }
                    if (matched.isEmpty()) {
                        null
                    } else {
                        val mention = when {
                            matched.any { it.mention == MentionType.ME } -> MentionType.ME
                            matched.any { it.mention == MentionType.ALL } -> MentionType.ALL
                            else -> MentionType.NONE
                        }
                        val label = matched.singleOrNull()?.let { it.roomName.ifBlank { it.roomId.toString() } }
                            ?: "群助手"
                        NotifiableEntry(
                            key = entry.key,
                            index = index,
                            roomId = null,
                            label = label,
                            signature = RoomUnreadSignature(
                                unreadCount = matched.sumOf { it.unreadCount },
                                utime = matched.maxOf { it.utime },
                                mention = mention,
                            ),
                        )
                    }
                }
            }
        }
}

internal fun formatRoomNotificationBannerText(banner: RoomListNotificationBanner): String = when {
    banner.hasMentionMe && banner.offscreenRoomCount == 1 -> "[有人@我] 有新消息"
    banner.hasMentionMe -> "[有人@我] ${banner.offscreenRoomCount} 个会话有新消息"
    banner.offscreenRoomCount == 1 -> "有新消息"
    else -> "${banner.offscreenRoomCount} 个会话有新消息"
}
