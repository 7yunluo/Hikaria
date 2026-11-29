// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.Message
import java.util.Base64
import kotlin.math.abs

enum class CloudHistoryFetchMode {
    LATEST,
    OLDER_FROM_EARLIEST,
    FROM_MESSAGE,
}

object CloudHistoryPolicy {
    const val MAX_BRIDGE_LOADED_COUNT = 200
    const val BRIDGE_FETCH_EXTRA_COUNT = 20

    private val SYNTHETIC_ID_PREFIXES = listOf(
        "pending-",
        "local-",
        "poke-",
        "system-",
        "recall-",
        "notice-",
        "temp-",
    )

    fun isValidCloudAnchorMessageId(id: String): Boolean {
        val trimmed = id.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
        val lower = trimmed.lowercase()
        return SYNTHETIC_ID_PREFIXES.none { lower.startsWith(it) }
    }

    fun selectOldestAnchorMessageId(messages: List<Message>): String? {
        if (messages.isEmpty()) return null
        val sortedCandidates = messages
            .asSequence()
            .filter { isValidCloudAnchorMessageId(it.id) }
            .sortedWith(compareBy<Message>({ it.time }, { it.id }))
            .toList()
        return sortedCandidates.firstOrNull { !it.system }?.id?.trim()
            ?: sortedCandidates.firstOrNull()?.id?.trim()
    }

    fun buildLatestHistoryAnchor(roomId: Long): String {
        if (roomId == 0L) return ""
        val uid = abs(roomId)
        val bytes = ByteArray(if (roomId < 0L) 21 else 17)
        bytes[0] = ((uid ushr 24) and 0xFFL).toByte()
        bytes[1] = ((uid ushr 16) and 0xFFL).toByte()
        bytes[2] = ((uid ushr 8) and 0xFFL).toByte()
        bytes[3] = (uid and 0xFFL).toByte()
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun computeBridgeLoadedCount(messages: List<Message>): Int =
        messages.count { !it.id.startsWith("pending-") }
            .coerceIn(0, MAX_BRIDGE_LOADED_COUNT)

    fun resolveBackfillHasMoreOlder(receivedCount: Int, requestedLimit: Int): Boolean =
        receivedCount >= requestedLimit.coerceAtLeast(1)
}
