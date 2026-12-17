// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.data.UserSearchMatcher
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Room
import org.json.JSONObject
import kotlin.math.abs

data class SharedGroupCandidate(
    val roomId: Long,
    val groupId: Long,
    val groupName: String,
)

data class GroupInviteBatchResult(
    val succeededIds: List<Long> = emptyList(),
    val failedByUserId: Map<Long, String> = emptyMap(),
    val skippedAlreadyInGroupIds: List<Long> = emptyList(),
) {
    val totalRequested: Int
        get() = succeededIds.size + failedByUserId.size + skippedAlreadyInGroupIds.size

    val hasAnySuccess: Boolean
        get() = succeededIds.isNotEmpty()
}

sealed interface AddFriendValidation {
    data class Valid(
        val userId: Long,
        val groupId: Long,
        val comment: String,
    ) : AddFriendValidation

    data class Invalid(val reason: String) : AddFriendValidation
}

object SocialActionPolicy {
    const val MIN_QQ_NUMBER = 10_000L
    const val MAX_QQ_NUMBER = 9_999_999_999_999L
    const val MAX_VERIFY_COMMENT_LENGTH = 100

    fun parseValidQqNumber(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || !trimmed.all { it.isDigit() }) return null
        val parsed = trimmed.toLongOrNull() ?: return null
        return parsed.takeIf { it in MIN_QQ_NUMBER..MAX_QQ_NUMBER }
    }

    fun normalizeVerifyComment(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.length <= MAX_VERIFY_COMMENT_LENGTH) {
            trimmed
        } else {
            trimmed.substring(0, MAX_VERIFY_COMMENT_LENGTH)
        }
    }

    fun validateAddFriendRequest(
        targetUin: Long,
        selfUin: Long,
        existingFriendIds: Set<Long>,
        groupId: Long = 0L,
        comment: String = "",
    ): AddFriendValidation {
        if (targetUin !in MIN_QQ_NUMBER..MAX_QQ_NUMBER) {
            return AddFriendValidation.Invalid("请输入有效的 QQ 号")
        }
        if (selfUin > 0L && targetUin == selfUin) {
            return AddFriendValidation.Invalid("不能添加自己为好友")
        }
        if (targetUin in existingFriendIds) {
            return AddFriendValidation.Invalid("该用户已经是你的好友")
        }
        val normalizedGroupId = if (groupId != 0L) abs(groupId) else 0L
        return AddFriendValidation.Valid(
            userId = targetUin,
            groupId = normalizedGroupId,
            comment = normalizeVerifyComment(comment),
        )
    }

    fun resolveSharedGroupCandidates(
        targetUin: Long,
        rooms: List<Room>,
        contacts: List<ContactItem>,
        groupMembersByRoom: Map<Long, List<GroupMember>>,
    ): List<SharedGroupCandidate> {
        if (targetUin <= 0L) return emptyList()
        val roomNamesById = rooms
            .asSequence()
            .filter { it.isGroup }
            .associate { it.roomId to it.roomName }
        val contactNamesById = contacts
            .asSequence()
            .filter { it.isGroup }
            .associate { it.id to it.name }

        return groupMembersByRoom.entries
            .asSequence()
            .filter { (roomId, members) ->
                roomId < 0L && members.any { it.userId == targetUin }
            }
            .map { (roomId, _) ->
                val rawGroupId = abs(roomId)
                val name = roomNamesById[roomId]?.takeIf { it.isNotBlank() }
                    ?: contactNamesById[roomId]?.takeIf { it.isNotBlank() }
                    ?: "群 $rawGroupId"
                SharedGroupCandidate(
                    roomId = roomId,
                    groupId = rawGroupId,
                    groupName = name,
                )
            }
            .sortedBy { it.groupName.lowercase() }
            .toList()
    }

    fun filterInvitableFriends(
        contacts: List<ContactItem>,
        existingMemberIds: Set<Long>,
        selfUin: Long,
        query: String,
    ): List<ContactItem> {
        val cleanQuery = query.trim()
        return contacts
            .asSequence()
            .filter { contact ->
                !contact.isGroup &&
                    contact.id > 0L &&
                    contact.id != selfUin &&
                    contact.id !in existingMemberIds
            }
            .distinctBy { it.id }
            .filter { contact ->
                cleanQuery.isEmpty() || UserSearchMatcher.matchesTarget(
                    roomId = contact.id,
                    name = contact.name,
                    query = cleanQuery,
                    contact = contact,
                )
            }
            .sortedWith(
                compareBy<ContactItem>(
                    { it.name.lowercase() },
                    { it.id },
                ),
            )
            .toList()
    }

    fun filterInvitableGroups(
        contacts: List<ContactItem>,
        rooms: List<Room>,
        targetUserId: Long,
        groupMembersByRoom: Map<Long, List<GroupMember>>,
        query: String,
    ): List<Pair<ContactItem, Boolean>> {
        val cleanQuery = query.trim()
        val mergedById = LinkedHashMap<Long, ContactItem>()
        for (contact in contacts) {
            if (contact.isGroup && contact.id < 0L) {
                mergedById[contact.id] = contact
            }
        }
        for (room in rooms) {
            if (room.isGroup && room.roomId < 0L && !mergedById.containsKey(room.roomId)) {
                mergedById[room.roomId] = ContactItem(
                    id = room.roomId,
                    name = room.roomName.ifBlank { abs(room.roomId).toString() },
                    isGroup = true,
                    memberCount = room.memberCount,
                )
            }
        }
        return mergedById.values
            .asSequence()
            .filter { group ->
                cleanQuery.isEmpty() || UserSearchMatcher.matchesTarget(
                    roomId = group.id,
                    name = group.name,
                    query = cleanQuery,
                    contact = group,
                )
            }
            .map { group ->
                val alreadyInGroup = targetUserId > 0L &&
                    groupMembersByRoom[group.id]?.any { it.userId == targetUserId } == true
                group to alreadyInGroup
            }
            .sortedWith(
                compareBy<Pair<ContactItem, Boolean>>(
                    { it.second }, // 未在群中的排前面
                    { it.first.name.lowercase() },
                    { abs(it.first.id) },
                ),
            )
            .toList()
    }

    fun formatBatchInviteSummary(
        result: GroupInviteBatchResult,
        nameByUserId: Map<Long, String> = emptyMap(),
    ): String {
        val okCount = result.succeededIds.size
        val failCount = result.failedByUserId.size
        val skipCount = result.skippedAlreadyInGroupIds.size
        if (okCount > 0 && failCount == 0 && skipCount == 0) {
            return if (okCount == 1) {
                val uid = result.succeededIds.first()
                val label = nameByUserId[uid]?.takeIf { it.isNotBlank() } ?: uid.toString()
                "已发送群聊邀请给「$label」"
            } else {
                "已向 $okCount 位好友发送群聊邀请"
            }
        }
        if (okCount == 0 && failCount == 0 && skipCount > 0) {
            return if (skipCount == 1) "该好友已在群聊中" else "所选 $skipCount 位好友均已在群聊中"
        }
        if (okCount == 0 && failCount == 1 && skipCount == 0) {
            val firstError = result.failedByUserId.values.firstOrNull().orEmpty()
            return firstError.ifBlank { "邀请好友进群失败" }
        }
        val parts = buildList {
            if (okCount > 0) add("已邀请 $okCount 位")
            if (skipCount > 0) add("跳过已在群 $skipCount 位")
            if (failCount > 0) {
                val firstErr = result.failedByUserId.values.firstOrNull()?.takeIf { it.isNotBlank() }
                if (firstErr != null) {
                    add("失败 $failCount 位（$firstErr）")
                } else {
                    add("失败 $failCount 位")
                }
            }
        }
        return parts.joinToString("，").ifBlank { "未执行邀请操作" }
    }

    fun parseBridgeActionAck(raw: Any?, fallbackError: String): Result<Unit> {
        return when (raw) {
            is JSONObject -> {
                val hasOk = raw.has("ok") && !raw.isNull("ok")
                val hasRetcode = raw.has("retcode") && !raw.isNull("retcode")
                val statusStr = raw.optString("status", "").trim().lowercase()
                val isFailed = (hasOk && !raw.optBoolean("ok", true)) ||
                    (hasRetcode && raw.optInt("retcode", 0) != 0) ||
                    statusStr == "failed" ||
                    statusStr == "error"
                if (!isFailed) {
                    Result.success(Unit)
                } else {
                    val err = listOf("error", "wording", "message", "msg", "retmsg")
                        .asSequence()
                        .map { key -> raw.optString(key, "").trim() }
                        .firstOrNull { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                        ?: fallbackError
                    Result.failure(IllegalStateException(err))
                }
            }
            is Boolean -> {
                if (raw) Result.success(Unit) else Result.failure(IllegalStateException(fallbackError))
            }
            is String -> {
                val trimmed = raw.trim()
                if (trimmed.isEmpty() || trimmed.equals("ok", ignoreCase = true) || trimmed.equals("success", ignoreCase = true)) {
                    Result.success(Unit)
                } else {
                    Result.failure(IllegalStateException(trimmed))
                }
            }
            else -> Result.success(Unit)
        }
    }
}
