// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room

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

internal fun isRoomNotifiableUnread(
    room: Room,
    disableAtAll: Boolean,
    notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    notifyPriority: Int = 3,
    includeMutedInUnread: Boolean = false,
): Boolean = room.isCountedAsUnreadIn(
    mode = notificationMode,
    notifyPriority = notifyPriority,
    disableAtAll = disableAtAll,
    includeMutedInUnread = includeMutedInUnread,
    requireUnreadCount = true,
)

internal fun isRoomNotifiableUnread(
    room: Room,
    prefs: AppPreferencesState,
    notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
): Boolean = isRoomNotifiableUnread(
    room = room,
    disableAtAll = prefs.disableAtAll,
    notificationMode = notificationMode,
    notifyPriority = prefs.notifyPriority,
    includeMutedInUnread = prefs.includeMutedInUnread,
)

/**
 * 追踪会话列表中“当前视口之外”的通知型未读会话，用于顶部悬浮跳转胶囊。
 * 纯逻辑，无 Compose/Android 依赖。
 */
internal class RoomListNotificationTracker {
    private var initialized = false
    private val previousSignatures = HashMap<String, RoomUnreadSignature>()
    private val pendingBelow = LinkedHashMap<String, RoomUnreadSignature>()
    private val dismissed = HashMap<String, RoomUnreadSignature>()

    private var cachedEntriesRef: List<RoomListEntry>? = null
    private var cachedDisableAtAll: Boolean = false
    private var cachedNotificationMode: NotificationMode = NotificationMode.QQ_NATIVE
    private var cachedNotifyPriority: Int = 3
    private var cachedIncludeMutedInUnread: Boolean = false
    private var cachedCandidates: List<NotifiableEntry> = emptyList()

    private fun candidatesFor(
        entries: List<RoomListEntry>,
        disableAtAll: Boolean,
        notificationMode: NotificationMode,
        notifyPriority: Int,
        includeMutedInUnread: Boolean,
    ): List<NotifiableEntry> {
        val normPriority = notifyPriority.coerceIn(1, 5)
        if (cachedEntriesRef === entries &&
            cachedDisableAtAll == disableAtAll &&
            cachedNotificationMode == notificationMode &&
            cachedNotifyPriority == normPriority &&
            cachedIncludeMutedInUnread == includeMutedInUnread
        ) {
            return cachedCandidates
        }
        val fresh = collect(entries, disableAtAll, notificationMode, normPriority, includeMutedInUnread)
        cachedEntriesRef = entries
        cachedDisableAtAll = disableAtAll
        cachedNotificationMode = notificationMode
        cachedNotifyPriority = normPriority
        cachedIncludeMutedInUnread = includeMutedInUnread
        cachedCandidates = fresh
        return fresh
    }

    /** @return 内部状态（待提示 / 已关闭）是否发生变化，调用方据此触发重算 */
    fun observe(
        entries: List<RoomListEntry>,
        prefs: AppPreferencesState,
        visibleRange: IntRange,
        searchActive: Boolean,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    ): Boolean = observe(
        entries = entries,
        disableAtAll = prefs.disableAtAll,
        visibleRange = visibleRange,
        searchActive = searchActive,
        notificationMode = notificationMode,
        notifyPriority = prefs.notifyPriority,
        includeMutedInUnread = prefs.includeMutedInUnread,
    )

    fun observe(
        entries: List<RoomListEntry>,
        disableAtAll: Boolean,
        visibleRange: IntRange,
        searchActive: Boolean,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
        notifyPriority: Int = 3,
        includeMutedInUnread: Boolean = false,
    ): Boolean {
        if (searchActive) return false
        val candidates = candidatesFor(entries, disableAtAll, notificationMode, notifyPriority, includeMutedInUnread)
        val byKey = if (dismissed.isNotEmpty() || pendingBelow.isNotEmpty()) {
            candidates.associateBy { it.key }
        } else {
            emptyMap()
        }
        val hasViewport = !visibleRange.isEmpty()
        var changed = false

        if (dismissed.isNotEmpty()) {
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
        }

        if (pendingBelow.isNotEmpty()) {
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
        }

        if (initialized && hasViewport) {
            for (i in candidates.indices) {
                val c = candidates[i]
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
            for (i in candidates.indices) {
                val c = candidates[i]
                previousSignatures[c.key] = c.signature
            }
            initialized = true
        }
        return changed
    }

    fun resolve(
        entries: List<RoomListEntry>,
        prefs: AppPreferencesState,
        visibleRange: IntRange,
        searchActive: Boolean,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    ): RoomListNotificationBanner? = resolve(
        entries = entries,
        disableAtAll = prefs.disableAtAll,
        visibleRange = visibleRange,
        searchActive = searchActive,
        notificationMode = notificationMode,
        notifyPriority = prefs.notifyPriority,
        includeMutedInUnread = prefs.includeMutedInUnread,
    )

    fun resolve(
        entries: List<RoomListEntry>,
        disableAtAll: Boolean,
        visibleRange: IntRange,
        searchActive: Boolean,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
        notifyPriority: Int = 3,
        includeMutedInUnread: Boolean = false,
    ): RoomListNotificationBanner? {
        if (searchActive || visibleRange.isEmpty() || entries.isEmpty()) return null
        val candidates = candidatesFor(entries, disableAtAll, notificationMode, notifyPriority, includeMutedInUnread)
        if (candidates.isEmpty()) return null

        var above: ArrayList<NotifiableEntry>? = null
        for (i in candidates.indices) {
            val c = candidates[i]
            if (c.index < visibleRange.first && dismissed[c.key] != c.signature) {
                if (above == null) above = ArrayList()
                above.add(c)
            }
        }
        if (above != null) {
            return buildBanner(above, RoomBannerDirection.UP)
        }
        if (pendingBelow.isEmpty()) return null
        var below: ArrayList<NotifiableEntry>? = null
        for (i in candidates.indices) {
            val c = candidates[i]
            if (c.index > visibleRange.last && pendingBelow.containsKey(c.key) && dismissed[c.key] != c.signature) {
                if (below == null) below = ArrayList()
                below.add(c)
            }
        }
        if (below != null) {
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
        var target = group[0]
        var totalUnread = 0
        var hasMentionMe = false
        val signatures = LinkedHashMap<String, RoomUnreadSignature>(group.size * 2)
        for (i in group.indices) {
            val item = group[i]
            if (i > 0 && TargetOrder.compare(item, target) < 0) {
                target = item
            }
            totalUnread += item.signature.unreadCount
            if (item.signature.mention == MentionType.ME) {
                hasMentionMe = true
            }
            signatures[item.key] = item.signature
        }
        return RoomListNotificationBanner(
            targetEntryKey = target.key,
            targetIndex = target.index,
            targetLabel = target.label,
            targetRoomId = target.roomId,
            direction = direction,
            offscreenRoomCount = group.size,
            totalUnreadCount = totalUnread,
            hasMentionMe = hasMentionMe,
            candidateSignatures = signatures,
        )
    }

    private fun isNewerThan(cur: RoomUnreadSignature, prev: RoomUnreadSignature?): Boolean {
        if (prev == null) return true
        return cur.unreadCount > prev.unreadCount ||
            cur.utime > prev.utime ||
            (cur.mention == MentionType.ME && prev.mention != MentionType.ME) ||
            (cur.mention == MentionType.ALL && prev.mention == MentionType.NONE)
    }

    private fun collect(
        entries: List<RoomListEntry>,
        disableAtAll: Boolean,
        notificationMode: NotificationMode,
        notifyPriority: Int,
        includeMutedInUnread: Boolean,
    ): List<NotifiableEntry> {
        val result = ArrayList<NotifiableEntry>()
        for (index in entries.indices) {
            when (val entry = entries[index]) {
                is RoomListEntry.Conversation -> {
                    val room = entry.room
                    if (isRoomNotifiableUnread(room, disableAtAll, notificationMode, notifyPriority, includeMutedInUnread)) {
                        result.add(
                            NotifiableEntry(
                                key = entry.key,
                                index = index,
                                roomId = room.roomId,
                                label = room.roomName.ifBlank { room.roomId.toString() },
                                signature = RoomUnreadSignature(room.unreadCount, room.utime, room.effectiveMention),
                            ),
                        )
                    }
                }

                is RoomListEntry.GroupAssistant -> {
                    var matchedCount = 0
                    var singleMatched: Room? = null
                    var unreadSum = 0
                    var maxUtime = Long.MIN_VALUE
                    var hasMe = false
                    var hasAll = false
                    for (rIdx in entry.rooms.indices) {
                        val r = entry.rooms[rIdx]
                        if (isRoomNotifiableUnread(r, disableAtAll, notificationMode, notifyPriority, includeMutedInUnread)) {
                            matchedCount += 1
                            if (matchedCount == 1) singleMatched = r
                            unreadSum += r.unreadCount
                            if (r.utime > maxUtime) maxUtime = r.utime
                            if (r.mention == MentionType.ME) hasMe = true
                            else if (r.mention == MentionType.ALL) hasAll = true
                        }
                    }
                    if (matchedCount > 0) {
                        val mention = when {
                            hasMe -> MentionType.ME
                            hasAll -> MentionType.ALL
                            else -> MentionType.NONE
                        }
                        val label = if (matchedCount == 1 && singleMatched != null) {
                            singleMatched.roomName.ifBlank { singleMatched.roomId.toString() }
                        } else {
                            "群助手"
                        }
                        result.add(
                            NotifiableEntry(
                                key = entry.key,
                                index = index,
                                roomId = null,
                                label = label,
                                signature = RoomUnreadSignature(
                                    unreadCount = unreadSum,
                                    utime = maxUtime,
                                    mention = mention,
                                ),
                            ),
                        )
                    }
                }
            }
        }
        return result
    }
}

internal fun formatRoomNotificationBannerText(banner: RoomListNotificationBanner): String = when {
    banner.hasMentionMe && banner.offscreenRoomCount == 1 -> "[有人@我] 有新消息"
    banner.hasMentionMe -> "[有人@我] ${banner.offscreenRoomCount} 个会话有新消息"
    banner.offscreenRoomCount == 1 -> "有新消息"
    else -> "${banner.offscreenRoomCount} 个会话有新消息"
}
