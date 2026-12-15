// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.LEGACY_ACCOUNT_ID
import im.yunluo7.hikaria.service.AccountRoomKey
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.service.NotificationConversationBuffer
import im.yunluo7.hikaria.service.NotifiedMessageEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiAccountTest {

    @Test
    fun notificationIdsAreAccountScopedAndPreserveLegacyHash() {
        val roomId = -10086L
        val legacyId = BridgeNotificationManager.notificationIdForRoom(roomId)
        assertEquals(legacyId, BridgeNotificationManager.notificationIdForRoom(roomId, LEGACY_ACCOUNT_ID))

        val alt1 = BridgeNotificationManager.notificationIdForRoom(roomId, "a0123456789")
        val alt2 = BridgeNotificationManager.notificationIdForRoom(roomId, "a9876543210")
        assertNotEquals(legacyId, alt1)
        assertNotEquals(alt1, alt2)

        assertNotEquals(
            BridgeNotificationManager.replyFailedNotificationIdForRoom(roomId, LEGACY_ACCOUNT_ID),
            BridgeNotificationManager.replyFailedNotificationIdForRoom(roomId, "a0123456789"),
        )
    }

    @Test
    fun shortcutUriParsingSupportsAccountScopedAndLegacyFormats() {
        val scopedUri = BridgeNotificationManager.buildRoomShortcutUri(-555L, "a1234567890")
        assertEquals("hikaria://account/a1234567890/room/-555", scopedUri)
        assertEquals("a1234567890" to -555L, BridgeNotificationManager.parseShortcutUri(scopedUri))
        assertEquals(-555L, BridgeNotificationManager.parseRoomIdFromShortcutUri(scopedUri))

        assertEquals(null to 12345L, BridgeNotificationManager.parseShortcutUri("hikaria://room/12345"))
        assertEquals(12345L, BridgeNotificationManager.parseRoomIdFromShortcutUri("hikaria://room/12345"))

        assertNull(BridgeNotificationManager.parseShortcutUri("hikaria://account/../room/123"))
        assertNull(BridgeNotificationManager.parseShortcutUri("hikaria://account/Bad Id/room/123"))
        assertNull(BridgeNotificationManager.parseShortcutUri("hikaria://room/0"))
        assertNull(BridgeNotificationManager.parseShortcutUri("https://example.com"))
    }

    @Test
    fun notificationConversationBufferIsolatesSameRoomAcrossAccounts() {
        val buffer = NotificationConversationBuffer()
        val roomId = -20001L

        buffer.append(
            NotifiedMessageEntry(
                messageId = "m-default",
                roomId = roomId,
                senderId = 1L,
                senderName = "Alice",
                text = "from default",
                timestampMs = 1000L,
                accountId = LEGACY_ACCOUNT_ID,
            ),
        )
        buffer.append(
            NotifiedMessageEntry(
                messageId = "m-alt",
                roomId = roomId,
                senderId = 2L,
                senderName = "Bob",
                text = "from alt",
                timestampMs = 2000L,
                accountId = "a0123456789",
            ),
        )

        assertEquals(1, buffer.messagesFor(LEGACY_ACCOUNT_ID, roomId).size)
        assertEquals("from default", buffer.messagesFor(LEGACY_ACCOUNT_ID, roomId).single().text)
        assertEquals(1, buffer.messagesFor("a0123456789", roomId).size)
        assertEquals("from alt", buffer.messagesFor("a0123456789", roomId).single().text)
        assertEquals(
            setOf(
                AccountRoomKey(LEGACY_ACCOUNT_ID, roomId),
                AccountRoomKey("a0123456789", roomId),
            ),
            buffer.activeKeys(),
        )

        val cleared = buffer.clearAccount("a0123456789")
        assertEquals(setOf(roomId), cleared)
        assertTrue(buffer.messagesFor("a0123456789", roomId).isEmpty())
        assertEquals(1, buffer.messagesFor(LEGACY_ACCOUNT_ID, roomId).size)
    }

    @Test
    fun notificationConversationBufferRemoveMessageIsAccountScoped() {
        val buffer = NotificationConversationBuffer()
        val roomId = -20002L
        val sharedMsgId = "same-msg-id-42"

        buffer.append(
            NotifiedMessageEntry(
                messageId = sharedMsgId,
                roomId = roomId,
                senderId = 1L,
                senderName = "Alice",
                text = "default account copy",
                timestampMs = 1000L,
                accountId = LEGACY_ACCOUNT_ID,
            ),
        )
        buffer.append(
            NotifiedMessageEntry(
                messageId = sharedMsgId,
                roomId = roomId,
                senderId = 1L,
                senderName = "Alice",
                text = "alt account copy",
                timestampMs = 1000L,
                accountId = "a0123456789",
            ),
        )

        val affected = buffer.removeMessageForKeys(sharedMsgId, accountId = "a0123456789")
        assertEquals(setOf(AccountRoomKey("a0123456789", roomId)), affected)
        assertTrue(buffer.messagesFor("a0123456789", roomId).isEmpty())
        assertEquals(1, buffer.messagesFor(LEGACY_ACCOUNT_ID, roomId).size)
    }

    @Test
    fun multipleAndroidAppStoreInstancesAreIsolatedAndCloseIdempotently() {
        val storeA = AppStore(accountId = LEGACY_ACCOUNT_ID)
        val storeB = AppStore(accountId = "a0123456789")

        storeA.updateRoomQuery("query-a")
        storeB.updateRoomQuery("query-b")

        assertEquals("query-a", storeA.roomQuery)
        assertEquals("query-b", storeB.roomQuery)
        assertEquals(LEGACY_ACCOUNT_ID, storeA.accountId)
        assertEquals("a0123456789", storeB.accountId)

        storeA.close()
        storeA.close()
        storeB.close()
        storeB.close()
    }
}
