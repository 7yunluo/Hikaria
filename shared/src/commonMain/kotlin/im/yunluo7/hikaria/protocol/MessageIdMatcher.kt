// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * 对齐 Bridge / StorageProvider 的消息 ID 等效匹配器。
 * Milky 回复消息构造的 ID 可能将发送者、时间或私聊 isSelf 置零，跳转定位时按协议核心字段等效比对。
 */
object MessageIdMatcher {

    const val PRIVATE_DEDUP_MAX_TIME_DRIFT_SEC: Long = 5L
    private const val MAX_DECODE_CACHE_SIZE = 4096
    private val NULL_SENTINEL = Any()
    private val decodeCache = ConcurrentHashMap<String, Any>(256)

    data class PrivateDedupSignature(
        val key: String,
        val timeSec: Long,
    )

    private sealed interface DecodedId {
        data class Group(
            val groupId: Long,
            val senderId: Long,
            val messageSeq: Long,
            val pktnum: Int,
        ) : DecodedId

        data class Private(
            val peerId: Long,
            val messageSeq: Long,
            val random: Long,
            val time: Long,
            val flag: Int,
            val dedupKey: String = "c2c:$peerId:$messageSeq:$random:$flag",
        ) : DecodedId
    }

    fun isBase64MessageId(id: String?): Boolean = decode(id) != null

    fun privateDedupSignature(rawId: String?): PrivateDedupSignature? {
        val parsed = decode(rawId) as? DecodedId.Private ?: return null
        if (parsed.time <= 0L) return null
        return PrivateDedupSignature(
            key = parsed.dedupKey,
            timeSec = parsed.time,
        )
    }

    fun isDuplicateMessageId(
        left: String?,
        right: String?,
        maxTimeDriftSec: Long = PRIVATE_DEDUP_MAX_TIME_DRIFT_SEC,
    ): Boolean {
        if (left.isNullOrBlank() || right.isNullOrBlank()) return false
        if (left == right) return true
        val sigLeft = privateDedupSignature(left) ?: return false
        val sigRight = privateDedupSignature(right) ?: return false
        return sigLeft.key == sigRight.key && abs(sigLeft.timeSec - sigRight.timeSec) <= maxTimeDriftSec
    }

    fun isEquivalent(left: String?, right: String?): Boolean {
        if (left.isNullOrBlank() || right.isNullOrBlank()) return false
        if (left == right) return true

        val parsedLeft = decode(left) ?: return false
        val parsedRight = decode(right) ?: return false

        return when {
            parsedLeft is DecodedId.Group && parsedRight is DecodedId.Group -> {
                parsedLeft.groupId == parsedRight.groupId &&
                    (parsedLeft.senderId == 0L || parsedRight.senderId == 0L || parsedLeft.senderId == parsedRight.senderId) &&
                    parsedLeft.messageSeq == parsedRight.messageSeq &&
                    parsedLeft.pktnum == parsedRight.pktnum
            }
            parsedLeft is DecodedId.Private && parsedRight is DecodedId.Private -> {
                val isMilkyLeft = parsedLeft.time == 0L && parsedLeft.random == 0L
                val isMilkyRight = parsedRight.time == 0L && parsedRight.random == 0L
                parsedLeft.peerId == parsedRight.peerId &&
                    parsedLeft.messageSeq == parsedRight.messageSeq &&
                    (isMilkyLeft || isMilkyRight || parsedLeft.flag == parsedRight.flag)
            }
            else -> false
        }
    }

    private fun decode(rawId: String?): DecodedId? {
        val trimmed = rawId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // 17 字节私聊 ID 的 Base64 长度为 23..24，21 字节群聊 ID 为 28；快速排除 pending-/数字 ID
        if (trimmed.length !in 22..28 || trimmed.startsWith("pending-")) return null
        val cached = decodeCache[trimmed]
        if (cached != null) {
            return cached as? DecodedId
        }
        // 使用 java.util.Base64 保证 JVM 单元测试环境无需 Robolectric 即可运行
        val bytes = runCatching { Base64.getDecoder().decode(trimmed) }.getOrNull()
        val decoded: DecodedId? = when (bytes?.size) {
            21 -> DecodedId.Group(
                groupId = readUInt32BE(bytes, 0),
                senderId = readUInt32BE(bytes, 4),
                messageSeq = readUInt32BE(bytes, 8),
                pktnum = bytes[20].toInt() and 0xFF,
            )
            17 -> DecodedId.Private(
                peerId = readUInt32BE(bytes, 0),
                messageSeq = readUInt32BE(bytes, 4),
                random = readUInt32BE(bytes, 8),
                time = readUInt32BE(bytes, 12),
                flag = bytes[16].toInt() and 0xFF,
            )
            else -> null
        }
        if (decodeCache.size >= MAX_DECODE_CACHE_SIZE) {
            decodeCache.clear()
        }
        decodeCache[trimmed] = decoded ?: NULL_SENTINEL
        return decoded
    }

    private fun readUInt32BE(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)
}
