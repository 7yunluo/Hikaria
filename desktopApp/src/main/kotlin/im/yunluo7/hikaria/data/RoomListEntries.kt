// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room

@Immutable
sealed interface RoomListEntry {
    val sortPinned: Boolean
    val sortUtime: Long
    val key: String

    @Immutable
    data class Conversation(val room: Room) : RoomListEntry {
        override val sortPinned: Boolean get() = room.isPinned
        override val sortUtime: Long get() = room.utime
        override val key: String get() = "room_${room.roomId}"
    }

    @Immutable
    data class GroupAssistant(
        val rooms: List<Room>,
        val latestRoom: Room?,
        val totalUnread: Int,
        val hasMentionMe: Boolean,
        val hasMentionAll: Boolean,
    ) : RoomListEntry {
        override val sortPinned: Boolean get() = false
        override val sortUtime: Long get() = latestRoom?.utime ?: 0L
        override val key: String get() = "group_assistant_entry"
    }
}

fun filterAssistantRoomsForList(
    assistantRooms: List<Room>,
    selectedFilter: String,
    roomQuery: String,
    notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    notifyPriority: Int = 3,
    disableAtAll: Boolean = false,
    includeMutedInUnread: Boolean = false,
): List<Room> {
    if (assistantRooms.isEmpty() || roomQuery.isNotBlank() || (selectedFilter != "全部" && selectedFilter != "未读")) {
        return emptyList()
    }
    val unreadOnly = selectedFilter == "未读"
    val out = ArrayList<Room>(assistantRooms.size)
    for (room in assistantRooms) {
        if (room.isPinned) continue
        if (!unreadOnly || room.isCountedAsUnreadIn(
                mode = notificationMode,
                notifyPriority = notifyPriority,
                disableAtAll = disableAtAll,
                includeMutedInUnread = includeMutedInUnread,
                requireUnreadCount = false,
            )
        ) {
            out.add(room)
        }
    }
    return out
}

fun buildRoomListEntries(
    rooms: List<Room>,
    assistantRooms: List<Room>,
): List<RoomListEntry> {
    val entries = ArrayList<RoomListEntry>(rooms.size + if (assistantRooms.isNotEmpty()) 1 else 0)
    for (room in rooms) {
        entries.add(RoomListEntry.Conversation(room))
    }
    if (assistantRooms.isNotEmpty()) {
        var latest: Room? = null
        var totalUnread = 0
        var hasMentionMe = false
        var hasMentionAll = false
        for (room in assistantRooms) {
            if (latest == null || room.utime > latest.utime) latest = room
            totalUnread += room.unreadCount
            when (room.mention) {
                MentionType.ME -> hasMentionMe = true
                MentionType.ALL -> hasMentionAll = true
                MentionType.NONE -> Unit
            }
        }
        entries.add(
            RoomListEntry.GroupAssistant(
                rooms = assistantRooms,
                latestRoom = latest,
                totalUnread = totalUnread,
                hasMentionMe = hasMentionMe,
                hasMentionAll = !hasMentionMe && hasMentionAll,
            ),
        )
    }
    entries.sortWith(ROOM_LIST_ENTRY_ORDER)
    return entries
}

private val ROOM_LIST_ENTRY_ORDER = Comparator<RoomListEntry> { a, b ->
    val pinCmp = b.sortPinned.compareTo(a.sortPinned)
    if (pinCmp != 0) pinCmp else b.sortUtime.compareTo(a.sortUtime)
}
