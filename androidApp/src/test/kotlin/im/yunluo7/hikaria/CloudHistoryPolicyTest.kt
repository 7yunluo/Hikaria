// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.CloudHistoryPolicy
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class CloudHistoryPolicyTest {

    private fun msg(
        id: String,
        time: Long,
        system: Boolean = false,
    ) = Message(
        id = id,
        roomId = -10001L,
        senderId = 12345L,
        username = "Tester",
        content = "msg-$id",
        timestamp = "12:00",
        time = time,
        system = system,
    )

    @Test
    fun isValidCloudAnchorMessageIdFiltersSyntheticAndBlankIds() {
        assertTrue(CloudHistoryPolicy.isValidCloudAnchorMessageId("AQIDBAUGBwgJCgsMDQ4PEA=="))
        assertTrue(CloudHistoryPolicy.isValidCloudAnchorMessageId("1234567890"))

        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId(""))
        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId("   "))
        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId("id with space"))
        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId("pending-1001"))
        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId("PENDING-1002"))
        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId("local-1"))
        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId("poke-99"))
        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId("system-tip"))
        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId("recall-42"))
        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId("notice-5"))
        assertFalse(CloudHistoryPolicy.isValidCloudAnchorMessageId("temp-7"))
    }

    @Test
    fun selectOldestAnchorMessageIdPrefersOldestNonSystemValidMessage() {
        assertNull(CloudHistoryPolicy.selectOldestAnchorMessageId(emptyList()))
        assertNull(
            CloudHistoryPolicy.selectOldestAnchorMessageId(
                listOf(msg("pending-1", 100L), msg("poke-2", 200L), msg("local-3", 300L)),
            ),
        )

        val candidates = listOf(
            msg("real-newer", 5_000L),
            msg("pending-0", 500L),
            msg("sys-valid", 1_000L, system = true),
            msg("poke-1", 1_500L, system = true),
            msg("real-oldest", 2_000L),
        )
        assertEquals("real-oldest", CloudHistoryPolicy.selectOldestAnchorMessageId(candidates))

        val onlySystemValid = listOf(
            msg("pending-0", 500L),
            msg("sys-valid-2", 2_000L, system = true),
            msg("sys-valid-1", 1_000L, system = true),
        )
        assertEquals("sys-valid-1", CloudHistoryPolicy.selectOldestAnchorMessageId(onlySystemValid))
    }

    @Test
    fun buildLatestHistoryAnchorEncodesGroupAndLargePrivateRoomIds() {
        assertEquals("", CloudHistoryPolicy.buildLatestHistoryAnchor(0L))

        val groupAnchor = CloudHistoryPolicy.buildLatestHistoryAnchor(-98241021L)
        val groupBytes = Base64.getDecoder().decode(groupAnchor)
        assertEquals(21, groupBytes.size)
        val expectedGroupHeader = byteArrayOf(0x05, 0xDB.toByte(), 0x09, 0xFD.toByte())
        assertArrayEquals(expectedGroupHeader, groupBytes.copyOfRange(0, 4))
        assertTrue(groupBytes.drop(4).all { it == 0.toByte() })

        // QQ UIN > Int.MAX_VALUE (3_500_000_000 == 0xD09DC300)
        val largePrivateAnchor = CloudHistoryPolicy.buildLatestHistoryAnchor(3_500_000_000L)
        val privateBytes = Base64.getDecoder().decode(largePrivateAnchor)
        assertEquals(17, privateBytes.size)
        val expectedPrivateHeader = byteArrayOf(0xD0.toByte(), 0x9D.toByte(), 0xC3.toByte(), 0x00)
        assertArrayEquals(expectedPrivateHeader, privateBytes.copyOfRange(0, 4))
        assertTrue(privateBytes.drop(4).all { it == 0.toByte() })
    }

    @Test
    fun computeBridgeLoadedCountExcludesPendingAndCapsAtMax() {
        val mixed = listOf(
            msg("real-1", 1_000L),
            msg("pending-1", 2_000L),
            msg("real-2", 3_000L),
        )
        assertEquals(2, CloudHistoryPolicy.computeBridgeLoadedCount(mixed))

        val oversized = (1..250).map { msg("real-$it", it.toLong()) } + listOf(msg("pending-999", 999L))
        assertEquals(CloudHistoryPolicy.MAX_BRIDGE_LOADED_COUNT, CloudHistoryPolicy.computeBridgeLoadedCount(oversized))
    }

    @Test
    fun resolveBackfillHasMoreOlderChecksRequestedThreshold() {
        assertFalse(CloudHistoryPolicy.resolveBackfillHasMoreOlder(receivedCount = 0, requestedLimit = 0))
        assertFalse(CloudHistoryPolicy.resolveBackfillHasMoreOlder(receivedCount = 19, requestedLimit = 20))
        assertTrue(CloudHistoryPolicy.resolveBackfillHasMoreOlder(receivedCount = 20, requestedLimit = 20))
        assertTrue(CloudHistoryPolicy.resolveBackfillHasMoreOlder(receivedCount = 35, requestedLimit = 20))
    }
}
