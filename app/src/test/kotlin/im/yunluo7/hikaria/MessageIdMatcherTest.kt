// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.MessageIdMatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.util.Base64

class MessageIdMatcherTest {

    private fun encodeGroupId(
        groupId: Long,
        senderId: Long,
        seq: Long,
        random: Long = 0L,
        time: Long = 0L,
        pktnum: Int = 1,
    ): String {
        val buf = ByteBuffer.allocate(21)
        buf.putInt(groupId.toInt())
        buf.putInt(senderId.toInt())
        buf.putInt(seq.toInt())
        buf.putInt(random.toInt())
        buf.putInt(time.toInt())
        buf.put(pktnum.toByte())
        return Base64.getEncoder().encodeToString(buf.array())
    }

    private fun encodePrivateId(
        peerId: Long,
        seq: Long,
        random: Long = 0L,
        time: Long = 0L,
        isSelf: Boolean = false,
    ): String {
        val buf = ByteBuffer.allocate(17)
        buf.putInt(peerId.toInt())
        buf.putInt(seq.toInt())
        buf.putInt(random.toInt())
        buf.putInt(time.toInt())
        buf.put(if (isSelf) 1.toByte() else 0.toByte())
        return Base64.getEncoder().encodeToString(buf.array())
    }

    @Test
    fun matchesEquivalentGroupMessageIdsRegardlessOfZeroSenderTimeOrRandom() {
        val storedId = encodeGroupId(groupId = 123456L, senderId = 888888L, seq = 42L, random = 999L, time = 1700000000L)
        val milkyReplyId = encodeGroupId(groupId = 123456L, senderId = 0L, seq = 42L, random = 0L, time = 0L)
        val otherSeqId = encodeGroupId(groupId = 123456L, senderId = 0L, seq = 43L, random = 0L, time = 0L)
        val otherSenderId = encodeGroupId(groupId = 123456L, senderId = 777777L, seq = 42L, random = 0L, time = 0L)

        assertTrue(MessageIdMatcher.isEquivalent(storedId, milkyReplyId))
        assertTrue(MessageIdMatcher.isEquivalent(milkyReplyId, storedId))
        assertFalse(MessageIdMatcher.isEquivalent(storedId, otherSeqId))
        assertFalse(MessageIdMatcher.isEquivalent(storedId, otherSenderId))
    }

    @Test
    fun matchesEquivalentPrivateMessageIdsWhenEitherSideIsMilky() {
        val storedSelfId = encodePrivateId(peerId = 555555L, seq = 99L, random = 0L, time = 0L, isSelf = true)
        val milkyReplyId = encodePrivateId(peerId = 555555L, seq = 99L, random = 0L, time = 0L, isSelf = false)
        val oicqSelfId = encodePrivateId(peerId = 555555L, seq = 99L, random = 123L, time = 1700000000L, isSelf = true)
        val oicqPeerId = encodePrivateId(peerId = 555555L, seq = 99L, random = 456L, time = 1700000005L, isSelf = false)

        assertTrue(MessageIdMatcher.isEquivalent(storedSelfId, milkyReplyId))
        assertTrue(MessageIdMatcher.isEquivalent(oicqSelfId, milkyReplyId))
        assertFalse(MessageIdMatcher.isEquivalent(oicqSelfId, oicqPeerId))
    }
}
