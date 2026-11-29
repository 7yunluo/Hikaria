// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Room

sealed interface RoomListEntry {
    val sortPinned: Boolean
    val sortUtime: Long
    val key: String

    data class Conversation(val room: Room) : RoomListEntry {
        override val sortPinned: Boolean get() = room.isPinned
        override val sortUtime: Long get() = room.utime
        override val key: String get() = "room_${room.roomId}"
    }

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
): List<Room> {
    if (roomQuery.isNotBlank() || (selectedFilter != "全部" && selectedFilter != "未读")) {
        return emptyList()
    }
    return assistantRooms
        .filterNot { it.isPinned }
        .let { list ->
            if (selectedFilter == "未读") {
                list.filter { it.unreadCount > 0 || it.mention != MentionType.NONE }
            } else {
                list
            }
        }
}

fun buildRoomListEntries(
    rooms: List<Room>,
    assistantRooms: List<Room>,
): List<RoomListEntry> {
    val entries = ArrayList<RoomListEntry>(rooms.size + if (assistantRooms.isNotEmpty()) 1 else 0)
    rooms.forEach { entries.add(RoomListEntry.Conversation(it)) }
    if (assistantRooms.isNotEmpty()) {
        val latest = assistantRooms.maxByOrNull { it.utime }
        val totalUnread = assistantRooms.sumOf { it.unreadCount }
        val hasMentionMe = assistantRooms.any { it.mention == MentionType.ME }
        val hasMentionAll = !hasMentionMe && assistantRooms.any { it.mention == MentionType.ALL }
        entries.add(
            RoomListEntry.GroupAssistant(
                rooms = assistantRooms,
                latestRoom = latest,
                totalUnread = totalUnread,
                hasMentionMe = hasMentionMe,
                hasMentionAll = hasMentionAll,
            ),
        )
    }
    return entries.sortedWith(
        compareByDescending<RoomListEntry> { it.sortPinned }
            .thenByDescending { it.sortUtime },
    )
}
