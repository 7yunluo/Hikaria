// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.PendingUploadHashTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingUploadHashTrackerTest {

    @Test
    fun isolatesIdenticalHashesAcrossRoomsAndPreservesFifoWithinRoom() {
        val tracker = PendingUploadHashTracker()
        tracker.register("samehash", 101L, "pending-1")
        tracker.register("samehash", 202L, "pending-2")
        tracker.register("samehash", 101L, "pending-3")

        assertEquals("pending-2", tracker.consume(202L, "samehash"))
        assertNull(tracker.consume(202L, "samehash"))

        assertEquals("pending-1", tracker.consume(101L, "samehash"))
        assertEquals("pending-3", tracker.consume(101L, "samehash"))
        assertNull(tracker.consume(101L, "samehash"))
    }

    @Test
    fun removeByPendingIdCleansOnlyTargetedEntry() {
        val tracker = PendingUploadHashTracker()
        tracker.register("h1", 10L, "p1")
        tracker.register("h1", 10L, "p2")
        tracker.register("h1", 20L, "p3")

        tracker.removeByPendingId("p1")
        assertEquals("p2", tracker.consume(10L, "h1"))
        assertEquals("p3", tracker.consume(20L, "h1"))
    }
}
