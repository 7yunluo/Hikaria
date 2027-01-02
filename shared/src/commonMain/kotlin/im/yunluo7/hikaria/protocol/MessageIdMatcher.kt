// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import java.util.Base64
import kotlin.math.abs

/**
 * 对齐 Bridge / StorageProvider 的消息 ID 等效匹配器。
 * Milky 回复消息构造的 ID 可能将发送者、时间或私聊 isSelf 置零，跳转定位时按协议核心字段等效比对。
 */
object MessageIdMatcher {

    const val PRIVATE_DEDUP_MAX_TIME_DRIFT_SEC: Long = 5L
    internal const val NO_EQUIVALENCE_BUCKET: Long = Long.MIN_VALUE
    private const val MAX_DECODE_CACHE_SIZE = 2048
    private val decodeCache = NullableBoundedLruCache<String, DecodedId>(MAX_DECODE_CACHE_SIZE)

    internal fun trimCaches(aggressive: Boolean) {
        decodeCache.trim(aggressive)
    }

    internal fun computeEquivalenceBucket(rawId: String): Long {
        return when (val parsed = decode(rawId)) {
            is DecodedId.Group -> {
                val h = (1L shl 62) xor
                    (parsed.groupId * 0x9E3779B97F4A7C15UL.toLong()) xor
                    (parsed.messageSeq shl 8) xor
                    parsed.pktnum.toLong()
                if (h == NO_EQUIVALENCE_BUCKET) 1L else h
            }
            is DecodedId.Private -> {
                val h = (2L shl 62) xor
                    (parsed.peerId * 0x9E3779B97F4A7C15UL.toLong()) xor
                    parsed.messageSeq
                if (h == NO_EQUIVALENCE_BUCKET) 2L else h
            }
            null -> NO_EQUIVALENCE_BUCKET
        }
    }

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

    internal fun extractCachedGroupMessageSeq(messageId: String?, roomId: Long? = null): Long? {
        val group = decode(messageId) as? DecodedId.Group ?: return null
        if (roomId != null && roomId < 0L && group.groupId != (abs(roomId) and 0xFFFFFFFFL)) {
            return null
        }
        return group.messageSeq.takeIf { it > 0L }
    }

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
        if (left === right || left == right) return true
        val sigLeft = privateDedupSignature(left) ?: return false
        val sigRight = privateDedupSignature(right) ?: return false
        return sigLeft.key == sigRight.key && abs(sigLeft.timeSec - sigRight.timeSec) <= maxTimeDriftSec
    }

    fun isEquivalent(left: String?, right: String?): Boolean {
        if (left.isNullOrBlank() || right.isNullOrBlank()) return false
        if (left === right || left == right) return true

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
        if (rawId == null || rawId.length < 22) return null
        val trimmed = if (rawId[0] > ' ' && rawId[rawId.lastIndex] > ' ') rawId else rawId.trim()
        // 17 字节私聊 ID 的 Base64 长度为 23..24，21 字节群聊 ID 为 28；快速排除 pending-/数字 ID
        if (trimmed.length !in 22..28 || trimmed.startsWith("pending-")) return null
        return decodeCache.getOrPut(trimmed) {
            // 使用 java.util.Base64 保证 JVM 单元测试环境无需 Robolectric 即可运行
            val bytes = runCatching { Base64.getDecoder().decode(trimmed) }.getOrNull()
            when (bytes?.size) {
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
        }
    }

    private fun readUInt32BE(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)
}
