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

    @Test
    fun isDuplicateMessageIdDetectsTimeDriftedPrivateIdsWithinWindow() {
        val t0 = 1795958282L
        val syncId = encodePrivateId(peerId = 1437933815L, seq = 9897L, random = 600911420L, time = t0, isSelf = true)
        val echoId = encodePrivateId(peerId = 1437933815L, seq = 9897L, random = 600911420L, time = t0 + 1L, isSelf = true)
        val beyondDrift = encodePrivateId(peerId = 1437933815L, seq = 9897L, random = 600911420L, time = t0 + 6L, isSelf = true)
        val diffRandom = encodePrivateId(peerId = 1437933815L, seq = 9897L, random = 600911421L, time = t0 + 1L, isSelf = true)
        val diffSeq = encodePrivateId(peerId = 1437933815L, seq = 9898L, random = 600911420L, time = t0 + 1L, isSelf = true)
        val diffFlag = encodePrivateId(peerId = 1437933815L, seq = 9897L, random = 600911420L, time = t0 + 1L, isSelf = false)
        val milkyId = encodePrivateId(peerId = 1437933815L, seq = 9897L, random = 0L, time = 0L, isSelf = true)
        val groupId = encodeGroupId(groupId = 1001L, senderId = 762300446L, seq = 10L, random = 20L, time = t0)
        val groupIdDrift = encodeGroupId(groupId = 1001L, senderId = 762300446L, seq = 10L, random = 20L, time = t0 + 1L)

        assertTrue(MessageIdMatcher.isDuplicateMessageId(syncId, echoId))
        assertTrue(MessageIdMatcher.isDuplicateMessageId(echoId, syncId))
        assertFalse(MessageIdMatcher.isDuplicateMessageId(syncId, beyondDrift))
        assertFalse(MessageIdMatcher.isDuplicateMessageId(syncId, diffRandom))
        assertFalse(MessageIdMatcher.isDuplicateMessageId(syncId, diffSeq))
        assertFalse(MessageIdMatcher.isDuplicateMessageId(syncId, diffFlag))
        assertFalse(MessageIdMatcher.isDuplicateMessageId(syncId, milkyId))
        assertFalse(MessageIdMatcher.isDuplicateMessageId(groupId, groupIdDrift))
        assertTrue(MessageIdMatcher.isDuplicateMessageId(groupId, groupId))
    }

    @Test
    fun fastPathSkipsNonPackedAndPendingIdsAndCachesRepeatedLookups() {
        assertTrue(MessageIdMatcher.isEquivalent("pending-1001", "pending-1001"))
        assertFalse(MessageIdMatcher.isEquivalent("pending-1001", "pending-1002"))
        assertFalse(MessageIdMatcher.isEquivalent("pending-1234567890123456", "srv-msg-1"))
        assertFalse(MessageIdMatcher.isEquivalent("short-id", "another-short-id"))
        assertFalse(MessageIdMatcher.isEquivalent("this-id-is-way-too-long-to-be-packed-base64", "srv-2"))

        val packedA = encodeGroupId(groupId = 987654L, senderId = 111222L, seq = 77L, random = 55L, time = 1700000100L)
        val packedB = encodeGroupId(groupId = 987654L, senderId = 0L, seq = 77L, random = 0L, time = 0L)
        // Call twice to validate cache hit consistency
        assertTrue(MessageIdMatcher.isEquivalent(packedA, packedB))
        assertTrue(MessageIdMatcher.isEquivalent(packedA, packedB))
        assertFalse(MessageIdMatcher.isDuplicateMessageId(packedA, "pending-$packedB"))
    }
}
