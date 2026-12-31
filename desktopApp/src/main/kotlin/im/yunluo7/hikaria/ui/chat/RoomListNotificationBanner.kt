// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.RoomListEntry
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room

enum class RoomBannerDirection { UP, DOWN }

data class RoomUnreadSignature(
    val unreadCount: Int,
    val utime: Long,
    val mention: MentionType,
)

data class RoomListNotificationBanner(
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

/**
 * 追踪会话列表中“当前视口之外”的通知型未读会话，用于顶部提示条。
 * 纯逻辑，无 Compose 依赖。
 */
class RoomListNotificationTracker {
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
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    ): Boolean {
        // 搜索态下列表被过滤，不更新基线，避免退出搜索后误判为“新通知”
        if (searchActive) return false
        val candidates = collect(entries, prefs, notificationMode)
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
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    ): RoomListNotificationBanner? {
        if (searchActive || visibleRange.isEmpty() || entries.isEmpty()) return null
        val candidates = collect(entries, prefs, notificationMode)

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
        val target = group.minWith(TargetOrder)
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

    private fun collect(
        entries: List<RoomListEntry>,
        prefs: AppPreferencesState,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    ): List<NotifiableEntry> =
        entries.mapIndexedNotNull { index, entry ->
            when (entry) {
                is RoomListEntry.Conversation -> {
                    val room: Room = entry.room
                    if (!room.isCountedAsUnreadIn(
                            mode = notificationMode,
                            notifyPriority = prefs.notifyPriority,
                            disableAtAll = prefs.disableAtAll,
                            includeMutedInUnread = prefs.includeMutedInUnread,
                            requireUnreadCount = true,
                        )
                    ) {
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
                    val matched = entry.rooms.filter {
                        it.isCountedAsUnreadIn(
                            mode = notificationMode,
                            notifyPriority = prefs.notifyPriority,
                            disableAtAll = prefs.disableAtAll,
                            includeMutedInUnread = prefs.includeMutedInUnread,
                            requireUnreadCount = true,
                        )
                    }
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

fun formatRoomNotificationBannerText(banner: RoomListNotificationBanner): String = when {
    banner.hasMentionMe && banner.offscreenRoomCount == 1 -> "[有人@我] 有新消息"
    banner.hasMentionMe -> "[有人@我] ${banner.offscreenRoomCount} 个会话有新消息"
    banner.offscreenRoomCount == 1 -> "有新消息"
    else -> "${banner.offscreenRoomCount} 个会话有新消息"
}

internal const val ROOMS_TOP_ANCHOR_KEY = "rooms_top_anchor"
internal const val GROUP_ASSISTANT_TOP_ANCHOR_KEY = "group_assistant_top_anchor"
internal const val ROOMS_ENTRY_START_LAZY_INDEX = 1

/**
 * 将会话列表 LazyColumn 的可见 item 映射回 `entries` 的下标区间（忽略顶部锚点等非会话项）。
 * 使用内联索引回调避免滚动热路径分配临时列表。
 */
internal inline fun computeVisibleRoomEntryRange(
    visibleItemCount: Int,
    viewportStartOffset: Int,
    viewportEndOffset: Int,
    entryStartLazyIndex: Int,
    entryCount: Int,
    indexAt: (Int) -> Int,
    offsetAt: (Int) -> Int,
    sizeAt: (Int) -> Int,
): IntRange {
    if (entryCount <= 0 || visibleItemCount <= 0) return IntRange.EMPTY
    val endLazyIndex = entryStartLazyIndex + entryCount
    var firstAny = -1
    var lastAny = -1
    var firstMostly = -1
    var lastMostly = -1
    for (i in 0 until visibleItemCount) {
        val idx = indexAt(i)
        if (idx < entryStartLazyIndex || idx >= endLazyIndex) continue
        if (firstAny < 0) firstAny = idx
        lastAny = idx
        val offset = offsetAt(i)
        val size = sizeAt(i)
        val top = maxOf(offset, viewportStartOffset)
        val bottom = minOf(offset + size, viewportEndOffset)
        if (size > 0 && (bottom - top) * 3 >= size) {
            if (firstMostly < 0) firstMostly = idx
            lastMostly = idx
        }
    }
    if (firstAny < 0) return IntRange.EMPTY
    val rawFirst = if (firstMostly >= 0) firstMostly else firstAny
    val rawLast = if (firstMostly >= 0) lastMostly else lastAny
    val first = (rawFirst - entryStartLazyIndex).coerceIn(0, entryCount - 1)
    val last = (rawLast - entryStartLazyIndex).coerceIn(first, entryCount - 1)
    return first..last
}

/**
 * 计算点击通知跳转悬浮条后的 LazyColumn 目标下标：
 * - 定位到首条会话时直接滚回懒加载下标 0（顶部锚点），确保后续新消息顶入首行时视口继续固定在顶部；
 * - 向上跳转且上方仍有其他未读会保留顶部悬浮胶囊时，额外多向上滚一行，避免悬浮胶囊遮挡目标会话。
 */
internal fun computeRoomBannerJumpLazyIndex(
    targetEntryIndex: Int,
    entryCount: Int,
    direction: RoomBannerDirection,
    offscreenRoomCount: Int,
    entryStartLazyIndex: Int = ROOMS_ENTRY_START_LAZY_INDEX,
): Int {
    if (entryCount <= 0) return 0
    val clampedEntry = targetEntryIndex.coerceIn(0, entryCount - 1)
    if (clampedEntry == 0) return 0
    val lazyIdx = entryStartLazyIndex + clampedEntry
    if (direction == RoomBannerDirection.UP && offscreenRoomCount > 1) {
        return if (clampedEntry == 1) 0 else (lazyIdx - 1).coerceAtLeast(0)
    }
    return lazyIdx
}
