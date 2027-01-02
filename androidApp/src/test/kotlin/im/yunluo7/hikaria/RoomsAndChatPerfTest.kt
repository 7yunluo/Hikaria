// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.ui.screens.classifyMessageRowContentType
import im.yunluo7.hikaria.ui.screens.computeRoomsEntryStartLazyIndex
import im.yunluo7.hikaria.ui.screens.shouldHandleSearchBack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomsAndChatPerfTest {

    private fun sampleMessage(
        id: String,
        roomId: Long = 1001L,
        time: Long = 1_700_000_000_000L,
        content: String = "hello",
        system: Boolean = false,
        deleted: Boolean = false,
        reveal: Boolean = false,
        recallInfo: String? = null,
        isMarkdown: Boolean = false,
        replyTo: ReplyPreview? = null,
        files: List<MessageFile> = emptyList(),
    ): Message = Message(
        id = id,
        roomId = roomId,
        senderId = 10001L,
        username = "Alice",
        content = content,
        timestamp = "12:00",
        time = time,
        system = system,
        deleted = deleted,
        reveal = reveal,
        recallInfo = recallInfo,
        isMarkdown = isMarkdown,
        replyTo = replyTo,
        files = files,
    )

    @Test
    fun computeRoomsEntryStartLazyIndexAccountsForAllBanners() {
        assertEquals(3, computeRoomsEntryStartLazyIndex(showQqOfflineBanner = false, showHistorySyncBanner = false))
        assertEquals(4, computeRoomsEntryStartLazyIndex(showQqOfflineBanner = true, showHistorySyncBanner = false))
        assertEquals(4, computeRoomsEntryStartLazyIndex(showQqOfflineBanner = false, showHistorySyncBanner = true))
        assertEquals(5, computeRoomsEntryStartLazyIndex(showQqOfflineBanner = true, showHistorySyncBanner = true))
        assertEquals(
            6,
            computeRoomsEntryStartLazyIndex(
                showQqOfflineBanner = true,
                showHistorySyncBanner = true,
                showAiSummaryNoticeBanner = true,
            ),
        )
    }

    @Test
    fun shouldHandleSearchBackRespectsOverlayAndSearchStates() {
        assertFalse(shouldHandleSearchBack(searchEnabled = true, isSearchActive = false, searchFieldFocused = false))
        assertTrue(shouldHandleSearchBack(searchEnabled = true, isSearchActive = true, searchFieldFocused = false))
        assertTrue(shouldHandleSearchBack(searchEnabled = true, isSearchActive = false, searchFieldFocused = true))
        assertTrue(shouldHandleSearchBack(searchEnabled = true, isSearchActive = true, searchFieldFocused = true))
        assertFalse(shouldHandleSearchBack(searchEnabled = false, isSearchActive = true, searchFieldFocused = true))
    }

    @Test
    fun classifyMessageRowContentTypeDistinguishesRowShapes() {
        assertEquals("text", classifyMessageRowContentType(sampleMessage("m1"), antiRecallEnabled = false))
        assertEquals(
            "reply_text",
            classifyMessageRowContentType(
                sampleMessage("m2", replyTo = ReplyPreview("m1", "Alice", "hello")),
                antiRecallEnabled = false,
            ),
        )
        assertEquals("markdown", classifyMessageRowContentType(sampleMessage("m3", isMarkdown = true), antiRecallEnabled = false))
        assertEquals(
            "markdown",
            classifyMessageRowContentType(sampleMessage("m3_auto", content = "# 标题\n**重点**"), antiRecallEnabled = false),
        )
        assertEquals(
            "text",
            classifyMessageRowContentType(
                sampleMessage("m3_raw", content = "# 标题\n**重点**"),
                antiRecallEnabled = false,
                showRawMarkdown = true,
            ),
        )
        assertEquals("system", classifyMessageRowContentType(sampleMessage("m4", system = true), antiRecallEnabled = false))
        assertEquals("system", classifyMessageRowContentType(sampleMessage("m5", deleted = true), antiRecallEnabled = false))
        assertEquals(
            "text",
            classifyMessageRowContentType(
                sampleMessage("m5_revealed", content = "撤回前文本", deleted = true, recallInfo = "Alice 撤回了一条消息", reveal = true),
                antiRecallEnabled = false,
            ),
        )
        assertEquals(
            "voice",
            classifyMessageRowContentType(
                sampleMessage("m6", files = listOf(MessageFile(type = "audio/mp4", url = "u"))),
                antiRecallEnabled = false,
            ),
        )
        assertEquals(
            "video",
            classifyMessageRowContentType(
                sampleMessage("m7", files = listOf(MessageFile(type = "video/mp4", url = "u"))),
                antiRecallEnabled = false,
            ),
        )
        assertEquals(
            "sticker",
            classifyMessageRowContentType(
                sampleMessage("m8", files = listOf(MessageFile(type = "image/webp", url = "u", isFace = true))),
                antiRecallEnabled = false,
            ),
        )
        assertEquals(
            "photo",
            classifyMessageRowContentType(
                sampleMessage("m9", files = listOf(MessageFile(type = "image/jpeg", url = "u"))),
                antiRecallEnabled = false,
            ),
        )
        assertEquals(
            "album",
            classifyMessageRowContentType(
                sampleMessage(
                    "m10",
                    files = listOf(
                        MessageFile(type = "image/jpeg", url = "u1"),
                        MessageFile(type = "image/jpeg", url = "u2"),
                    ),
                ),
                antiRecallEnabled = false,
            ),
        )
        assertEquals(
            "file",
            classifyMessageRowContentType(
                sampleMessage("m11", files = listOf(MessageFile(type = "application/pdf", url = "u"))),
                antiRecallEnabled = false,
            ),
        )
    }

    @Test
    fun firstFilteredRoomIdMatchesTopSortedFilteredRoom() {
        val store = AppStore()
        val olderPinned = Room(
            roomId = 10L,
            roomName = "Alpha Pinned",
            utime = 100L,
            index = 1,
            lastMessage = LastMessage("hi"),
        )
        val newestNormal = Room(
            roomId = -20L,
            roomName = "Beta Group",
            utime = 999L,
            index = 0,
            unreadCount = 2,
        )
        val newerPinned = Room(
            roomId = 30L,
            roomName = "Gamma Pinned",
            utime = 200L,
            index = 1,
            unreadCount = 1,
            mention = MentionType.ME,
        )
        store.seedStateForTest(rooms = listOf(olderPinned, newestNormal, newerPinned))

        assertEquals(30L, store.firstFilteredRoomId())
        assertEquals(store.filteredRooms().firstOrNull()?.roomId, store.firstFilteredRoomId())

        store.selectFilter("群聊")
        assertEquals(-20L, store.firstFilteredRoomId())
        assertEquals(store.filteredRooms().firstOrNull()?.roomId, store.firstFilteredRoomId())

        store.selectFilter("私聊")
        assertEquals(30L, store.firstFilteredRoomId())
        assertEquals(store.filteredRooms().firstOrNull()?.roomId, store.firstFilteredRoomId())

        store.selectFilter("全部")
        store.updateRoomQuery("alpha")
        assertEquals(10L, store.firstFilteredRoomId())
        assertEquals(store.filteredRooms().firstOrNull()?.roomId, store.firstFilteredRoomId())

        store.updateRoomQuery("nonexistent-room")
        assertNull(store.firstFilteredRoomId())
    }

    @Test
    fun openRoomAndJumpToMessageUsesZeroTimestampForSyntheticRoom() {
        val store = AppStore()
        store.openRoomAndJumpToMessage(roomId = 999001L, messageId = "target-1", roomNameHint = "Test User")
        val synthetic = store.rooms.first { it.roomId == 999001L }
        assertEquals(0L, synthetic.utime)
        assertEquals("Test User", synthetic.roomName)
        assertEquals(999001L to "target-1", store.pendingJumpTarget)
    }

    @Test
    fun returnToLatestRestoresCachedLiveTailImmediately() = runBlocking {
        val store = AppStore()
        val roomId = 5001L
        val oldWindow = listOf(sampleMessage("old-1", roomId = roomId, time = 1000L))
        val liveTail = listOf(sampleMessage("tail-1", roomId = roomId, time = 5000L))
        val deferred = listOf(sampleMessage("def-1", roomId = roomId, time = 6000L))
        store.seedDetachedWindowForTest(
            roomId = roomId,
            windowMessages = oldWindow,
            liveTail = liveTail,
            deferred = deferred,
        )

        assertTrue(store.windowStateFor(roomId).hasMoreNewer)
        assertTrue(store.returnToLatest(roomId))

        val winAfter = store.windowStateFor(roomId)
        assertFalse(winAfter.hasMoreNewer)
        assertFalse(winAfter.isJumping)
        assertEquals(0, winAfter.deferredIncomingCount)
        assertEquals(listOf("tail-1", "def-1"), store.messagesFor(roomId).map { it.id })
    }

    @Test
    fun bridgeConnectedFlowTracksSessionTransitionsAndClose() {
        val store = AppStore()
        assertFalse(store.bridgeConnectedFlow.value)

        store.setSessionStateForTest(
            BridgeSessionState.Connected(
                account = OnlineAccountInfo(uin = 12345L, nick = "Bot", online = true),
            ),
        )
        assertTrue(store.bridgeConnectedFlow.value)

        store.setSessionStateForTest(BridgeSessionState.Disconnected)
        assertFalse(store.bridgeConnectedFlow.value)

        store.setSessionStateForTest(
            BridgeSessionState.Connected(
                account = OnlineAccountInfo(uin = 12345L, nick = "Bot", online = true),
            ),
        )
        assertTrue(store.bridgeConnectedFlow.value)

        store.close()
        assertFalse(store.bridgeConnectedFlow.value)
    }
}
