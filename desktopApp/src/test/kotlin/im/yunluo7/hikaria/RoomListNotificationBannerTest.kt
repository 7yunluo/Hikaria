// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.RoomListEntry
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.ui.chat.ROOMS_ENTRY_START_LAZY_INDEX
import im.yunluo7.hikaria.ui.chat.ROOMS_TOP_ANCHOR_KEY
import im.yunluo7.hikaria.ui.chat.RoomBannerDirection
import im.yunluo7.hikaria.ui.chat.RoomListNotificationBanner
import im.yunluo7.hikaria.ui.chat.RoomListNotificationTracker
import im.yunluo7.hikaria.ui.chat.computeRoomBannerJumpLazyIndex
import im.yunluo7.hikaria.ui.chat.computeVisibleRoomEntryRange
import im.yunluo7.hikaria.ui.chat.formatRoomNotificationBannerText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomListNotificationBannerTest {

    private val prefs = AppPreferencesState()

    private fun room(
        id: Long,
        name: String = "room$id",
        unread: Int = 0,
        utime: Long = 0L,
        priority: Int = 3,
        mode: RoomNotifyMode = RoomNotifyMode.NOTIFY,
        mention: MentionType = MentionType.NONE,
    ) = Room(
        roomId = id,
        roomName = name,
        unreadCount = unread,
        priority = priority,
        utime = utime,
        notifyMode = mode,
        mention = mention,
    )

    private fun conv(room: Room): RoomListEntry = RoomListEntry.Conversation(room)

    private fun assistant(vararg rooms: Room): RoomListEntry = RoomListEntry.GroupAssistant(
        rooms = rooms.toList(),
        latestRoom = rooms.maxByOrNull { it.utime },
        totalUnread = rooms.sumOf { it.unreadCount },
        hasMentionMe = rooms.any { it.mention == MentionType.ME },
        hasMentionAll = rooms.any { it.mention == MentionType.ALL },
    )

    private fun readFiller(from: Long, count: Int): List<RoomListEntry> =
        (0 until count).map { conv(room(from + it)) }

    @Test
    fun upBannerPicksNewestThenMentionMeThenLowestIndex() {
        val tracker = RoomListNotificationTracker()
        val entries = listOf(
            conv(room(1, unread = 1, utime = 100)),
            conv(room(2, unread = 2, utime = 300)),
        ) + readFiller(10, 4)
        val banner = tracker.resolve(entries, prefs, 2..5, searchActive = false)
        assertNotNull(banner)
        assertEquals(RoomBannerDirection.UP, banner!!.direction)
        assertEquals("room_2", banner.targetEntryKey)
        assertEquals(2, banner.offscreenRoomCount)
        assertEquals(3, banner.totalUnreadCount)

        val tie = listOf(
            conv(room(-1, unread = 1, utime = 500)),
            conv(room(-2, unread = 1, utime = 500, mention = MentionType.ME)),
            conv(room(-3, unread = 1, utime = 500)),
        ) + readFiller(10, 4)
        assertEquals("room_-2", tracker.resolve(tie, prefs, 3..6, false)!!.targetEntryKey)

        val tie2 = listOf(
            conv(room(1, unread = 1, utime = 500)),
            conv(room(3, unread = 1, utime = 500)),
        ) + readFiller(10, 4)
        assertEquals("room_1", tracker.resolve(tie2, prefs, 2..5, false)!!.targetEntryKey)
    }

    @Test
    fun mutedAndBlockedFollowNotificationPolicy() {
        val tracker = RoomListNotificationTracker()
        val filler = readFiller(10, 4)
        val muted = listOf(conv(room(-1, unread = 3, utime = 1, mode = RoomNotifyMode.RECEIVE_NO_NOTIFY))) + filler
        assertNull(tracker.resolve(muted, prefs, 1..4, false))

        val blocked = listOf(
            conv(room(-1, unread = 3, utime = 1, mode = RoomNotifyMode.BLOCK, mention = MentionType.ME)),
        ) + filler
        assertNull(tracker.resolve(blocked, prefs, 1..4, false))

        val mutedAtMe = listOf(
            conv(room(-1, unread = 3, utime = 1, mode = RoomNotifyMode.RECEIVE_NO_NOTIFY, mention = MentionType.ME)),
        ) + filler
        assertTrue(tracker.resolve(mutedAtMe, prefs, 1..4, false)!!.hasMentionMe)

        val mutedAtAll = listOf(
            conv(room(-1, unread = 3, utime = 1, mode = RoomNotifyMode.RECEIVE_NO_NOTIFY, mention = MentionType.ALL)),
        ) + filler
        // @全体成员 不再穿透免打扰，无论 disableAtAll 取值如何均不触发胶囊
        assertNull(tracker.resolve(mutedAtAll, prefs.copy(disableAtAll = true), 1..4, false))
        assertNull(tracker.resolve(mutedAtAll, prefs.copy(disableAtAll = false), 1..4, false))
        assertNotNull(tracker.resolve(mutedAtAll, prefs.copy(includeMutedInUnread = true), 1..4, false))
    }

    @Test
    fun includeMutedAndPriorityModeWorkForBanner() {
        val tracker = RoomListNotificationTracker()
        val filler = readFiller(10, 4)

        // QQ 原生模式：includeMutedInUnread = true 包含免打扰与群助手，仍排除屏蔽群
        val muted = listOf(conv(room(-1, unread = 3, utime = 1, mode = RoomNotifyMode.RECEIVE_NO_NOTIFY))) + filler
        val blocked = listOf(conv(room(-2, unread = 3, utime = 1, mode = RoomNotifyMode.BLOCK, mention = MentionType.ME))) + filler
        val assistantNoMention = listOf(assistant(room(-3, "A", unread = 2, utime = 10, mode = RoomNotifyMode.GROUP_ASSISTANT))) + filler
        assertNotNull(tracker.resolve(muted, prefs.copy(includeMutedInUnread = true), 1..4, false))
        assertNull(tracker.resolve(blocked, prefs.copy(includeMutedInUnread = true), 1..4, false))
        assertNotNull(tracker.resolve(assistantNoMention, prefs.copy(includeMutedInUnread = true), 1..4, false))

        // 优先级模式：低优先级普通未读在 includeMutedInUnread = false 时不提示
        val lowPriority = listOf(conv(room(-10, unread = 2, utime = 100, priority = 2, mode = RoomNotifyMode.NOTIFY))) + filler
        val lowAtMe = listOf(conv(room(-11, unread = 2, utime = 100, priority = 2, mode = RoomNotifyMode.NOTIFY, mention = MentionType.ME))) + filler
        val lowAtAll = listOf(conv(room(-12, unread = 2, utime = 100, priority = 2, mode = RoomNotifyMode.NOTIFY, mention = MentionType.ALL))) + filler
        val priorityPrefs = prefs.copy(notifyPriority = 3, includeMutedInUnread = false)

        assertNull(tracker.resolve(lowPriority, priorityPrefs, 1..4, false, NotificationMode.PRIORITY))
        assertTrue(tracker.resolve(lowAtMe, priorityPrefs, 1..4, false, NotificationMode.PRIORITY)!!.hasMentionMe)
        assertNull(tracker.resolve(lowAtAll, priorityPrefs.copy(disableAtAll = false), 1..4, false, NotificationMode.PRIORITY))
        assertNull(tracker.resolve(lowAtAll, priorityPrefs.copy(disableAtAll = true), 1..4, false, NotificationMode.PRIORITY))
        assertNotNull(tracker.resolve(lowAtAll, priorityPrefs.copy(includeMutedInUnread = true), 1..4, false, NotificationMode.PRIORITY))
        // includeMutedInUnread = true 时低优先级普通未读也提示
        assertNotNull(tracker.resolve(lowPriority, priorityPrefs.copy(includeMutedInUnread = true), 1..4, false, NotificationMode.PRIORITY))
        // 阈值调低后也提示
        assertNotNull(tracker.resolve(lowPriority, priorityPrefs.copy(notifyPriority = 2), 1..4, false, NotificationMode.PRIORITY))
    }

    @Test
    fun bannerHidesWhenVisibleAndSwitchesToNextCandidate() {
        val tracker = RoomListNotificationTracker()
        val entries = listOf(
            conv(room(1, unread = 1, utime = 100)),
            conv(room(2, unread = 1, utime = 300)),
        ) + readFiller(10, 4)

        assertEquals("room_2", tracker.resolve(entries, prefs, 2..5, false)!!.targetEntryKey)
        val next = tracker.resolve(entries, prefs, 1..5, false)
        assertEquals("room_1", next!!.targetEntryKey)
        assertEquals(1, next.offscreenRoomCount)
        assertNull(tracker.resolve(entries, prefs, 0..5, false))
    }

    @Test
    fun groupAssistantEntryTriggersOnlyWithMention() {
        val tracker = RoomListNotificationTracker()
        val filler = readFiller(10, 4)
        val withMention = listOf(
            assistant(
                room(-1, "A", unread = 2, utime = 10, mode = RoomNotifyMode.GROUP_ASSISTANT, mention = MentionType.ME),
                room(-2, "B", unread = 5, utime = 20, mode = RoomNotifyMode.GROUP_ASSISTANT),
            ),
        ) + filler
        val banner = tracker.resolve(withMention, prefs, 1..4, false)
        assertNotNull(banner)
        assertEquals("group_assistant_entry", banner!!.targetEntryKey)
        assertEquals("A", banner.targetLabel)
        assertNull(banner.targetRoomId)
        assertEquals(2, banner.totalUnreadCount)

        val noMention = listOf(
            assistant(room(-1, "A", unread = 2, utime = 10, mode = RoomNotifyMode.GROUP_ASSISTANT)),
        ) + filler
        assertNull(tracker.resolve(noMention, prefs, 1..4, false))
    }

    @Test
    fun searchSuppressesBanner() {
        val tracker = RoomListNotificationTracker()
        val entries = listOf(conv(room(1, unread = 1, utime = 100))) + readFiller(10, 4)
        assertNotNull(tracker.resolve(entries, prefs, 1..4, false))
        assertNull(tracker.resolve(entries, prefs, 1..4, true))
    }

    @Test
    fun dismissHidesUntilNewMessageArrives() {
        val tracker = RoomListNotificationTracker()
        val filler = readFiller(10, 4)
        val entries = listOf(conv(room(1, unread = 1, utime = 100))) + filler
        val banner = tracker.resolve(entries, prefs, 1..4, false)!!
        tracker.dismiss(banner)
        assertNull(tracker.resolve(entries, prefs, 1..4, false))
        tracker.observe(entries, prefs, 1..4, false)
        assertNull(tracker.resolve(entries, prefs, 1..4, false))

        val updated = listOf(conv(room(1, unread = 2, utime = 200))) + filler
        tracker.observe(updated, prefs, 1..4, false)
        assertNotNull(tracker.resolve(updated, prefs, 1..4, false))
    }

    @Test
    fun downBannerOnlyForMessagesArrivingAfterBaseline() {
        val tracker = RoomListNotificationTracker()
        val top = readFiller(10, 4)
        val initial = top + listOf(conv(room(1, unread = 1, utime = 100)))
        tracker.observe(initial, prefs, 0..2, false)
        assertNull(tracker.resolve(initial, prefs, 0..2, false))

        val updated = top + listOf(conv(room(1, unread = 2, utime = 200)))
        assertTrue(tracker.observe(updated, prefs, 0..2, false))
        val banner = tracker.resolve(updated, prefs, 0..2, false)
        assertNotNull(banner)
        assertEquals(RoomBannerDirection.DOWN, banner!!.direction)
        assertEquals("room_1", banner.targetEntryKey)

        tracker.observe(updated, prefs, 2..4, false)
        assertNull(tracker.resolve(updated, prefs, 2..4, false))
    }

    @Test
    fun formatsBannerText() {
        fun banner(
            direction: RoomBannerDirection = RoomBannerDirection.UP,
            count: Int = 1,
            mention: Boolean = false,
        ) = RoomListNotificationBanner(
            targetEntryKey = "room_1",
            targetIndex = 0,
            targetLabel = "月之嘬面",
            targetRoomId = 1L,
            direction = direction,
            offscreenRoomCount = count,
            totalUnreadCount = count,
            hasMentionMe = mention,
            candidateSignatures = emptyMap(),
        )
        assertEquals("有新消息", formatRoomNotificationBannerText(banner()))
        assertEquals("3 个会话有新消息", formatRoomNotificationBannerText(banner(RoomBannerDirection.DOWN, 3)))
        assertEquals("[有人@我] 有新消息", formatRoomNotificationBannerText(banner(mention = true)))
        assertEquals("[有人@我] 2 个会话有新消息", formatRoomNotificationBannerText(banner(count = 2, mention = true)))
        assertFalse(formatRoomNotificationBannerText(banner()).isBlank())
    }

    @Test
    fun privateChatMentionIsTreatedAsNormalMessage() {
        val tracker = RoomListNotificationTracker()
        val filler = readFiller(10, 4)

        // Private chat (positive roomId) with mention=ME must NOT show [有人@我]
        val privateNotify = listOf(
            conv(room(10001L, name = "好友", unread = 1, utime = 500, mode = RoomNotifyMode.NOTIFY, mention = MentionType.ME)),
        ) + filler
        val banner = tracker.resolve(privateNotify, prefs, 1..4, false)
        assertNotNull(banner)
        assertFalse(banner!!.hasMentionMe)
        assertEquals("有新消息", formatRoomNotificationBannerText(banner))

        // Muted private chat with mention=ME must NOT bypass RECEIVE_NO_NOTIFY
        val privateMuted = listOf(
            conv(
                room(
                    10002L,
                    name = "免打扰好友",
                    unread = 1,
                    utime = 600,
                    mode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
                    mention = MentionType.ME,
                ),
            ),
        ) + filler
        assertNull(tracker.resolve(privateMuted, prefs, 1..4, false))
    }

    @Test
    fun computeVisibleRoomEntryRangeIgnoresTopAnchorAndMapsIndices() {
        // Lazy index 0 is the 0dp top anchor; lazy indices 1..4 correspond to entries 0..3
        val indices = intArrayOf(0, 1, 2, 3, 4)
        val offsets = intArrayOf(0, 2, 62, 122, 182)
        val sizes = intArrayOf(0, 58, 58, 58, 58)

        val range = computeVisibleRoomEntryRange(
            visibleItemCount = indices.size,
            viewportStartOffset = 0,
            viewportEndOffset = 200,
            entryStartLazyIndex = ROOMS_ENTRY_START_LAZY_INDEX,
            entryCount = 10,
            indexAt = { indices[it] },
            offsetAt = { offsets[it] },
            sizeAt = { sizes[it] },
        )
        // Item at lazy index 4 has visible height 200 - 182 = 18; 18 * 3 = 54 < 58, so excluded.
        assertEquals(0..2, range)

        // When only the anchor is visible, return empty.
        val onlyAnchor = computeVisibleRoomEntryRange(
            visibleItemCount = 1,
            viewportStartOffset = 0,
            viewportEndOffset = 200,
            entryStartLazyIndex = ROOMS_ENTRY_START_LAZY_INDEX,
            entryCount = 10,
            indexAt = { 0 },
            offsetAt = { 0 },
            sizeAt = { 0 },
        )
        assertTrue(onlyAnchor.isEmpty())
    }

    @Test
    fun computeRoomBannerJumpLazyIndexReengagesTopAnchorAndAvoidsOverlayOcclusion() {
        // Jumping to entry 0 lands on lazy index 0 (top anchor)
        assertEquals(
            0,
            computeRoomBannerJumpLazyIndex(
                targetEntryIndex = 0,
                entryCount = 20,
                direction = RoomBannerDirection.UP,
                offscreenRoomCount = 1,
            ),
        )
        // Jumping UP to entry 1 when another unread exists above lands on lazy index 0 to show both
        assertEquals(
            0,
            computeRoomBannerJumpLazyIndex(
                targetEntryIndex = 1,
                entryCount = 20,
                direction = RoomBannerDirection.UP,
                offscreenRoomCount = 2,
            ),
        )
        // Jumping UP to entry 5 when more unreads stay above scrolls one extra row up for overlay clearance
        assertEquals(
            5,
            computeRoomBannerJumpLazyIndex(
                targetEntryIndex = 5,
                entryCount = 20,
                direction = RoomBannerDirection.UP,
                offscreenRoomCount = 3,
            ),
        )
        // Jumping UP to entry 5 as the only offscreen unread clears the banner, so exact lazy index is used
        assertEquals(
            6,
            computeRoomBannerJumpLazyIndex(
                targetEntryIndex = 5,
                entryCount = 20,
                direction = RoomBannerDirection.UP,
                offscreenRoomCount = 1,
            ),
        )
        // Jumping DOWN targets the exact lazy index (entryStart + entryIdx)
        assertEquals(
            16,
            computeRoomBannerJumpLazyIndex(
                targetEntryIndex = 15,
                entryCount = 20,
                direction = RoomBannerDirection.DOWN,
                offscreenRoomCount = 2,
            ),
        )
    }

    @Test
    fun topAnchorKeepsNewTopMessageVisibleAndOverlayDoesNotPushListDown() {
        val listState = LazyListState()
        val entriesState = mutableStateOf(
            (1L..15L).map { id ->
                conv(room(id = id, name = "Room $id", unread = 0, utime = 1000L - id))
            },
        )
        val showOverlayState = mutableStateOf(false)
        var listTopPx = -1f

        val scene = ImageComposeScene(
            width = 300,
            height = 400,
            density = Density(1f),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            listTopPx = coords.boundsInRoot().top
                        },
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item(
                        key = ROOMS_TOP_ANCHOR_KEY,
                        contentType = ROOMS_TOP_ANCHOR_KEY,
                    ) {
                        Spacer(modifier = Modifier.height(0.dp))
                    }
                    items(
                        items = entriesState.value,
                        key = { it.key },
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(56.dp))
                    }
                }
                if (showOverlayState.value) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .height(32.dp)
                            .fillMaxWidth(),
                    )
                }
            }
        }
        try {
            scene.render(0L)
            assertEquals(0, listState.firstVisibleItemIndex)
            assertEquals(0, listState.firstVisibleItemScrollOffset)
            assertEquals(0f, listTopPx, 0.01f)

            val tracker = RoomListNotificationTracker()
            val initialVisible = computeVisibleRoomEntryRange(
                visibleItemCount = listState.layoutInfo.visibleItemsInfo.size,
                viewportStartOffset = listState.layoutInfo.viewportStartOffset,
                viewportEndOffset = listState.layoutInfo.viewportEndOffset,
                entryStartLazyIndex = ROOMS_ENTRY_START_LAZY_INDEX,
                entryCount = entriesState.value.size,
                indexAt = { listState.layoutInfo.visibleItemsInfo[it].index },
                offsetAt = { listState.layoutInfo.visibleItemsInfo[it].offset },
                sizeAt = { listState.layoutInfo.visibleItemsInfo[it].size },
            )
            assertEquals(0, initialVisible.first)
            tracker.observe(entriesState.value, prefs, initialVisible, searchActive = false)

            // Room 15 receives a new message and moves to index 0 (ahead of Room 1).
            val updatedEntries = listOf(
                conv(room(id = 15L, name = "Room 15", unread = 1, utime = 5000L)),
            ) + (1L..14L).map { id ->
                conv(room(id = id, name = "Room $id", unread = 0, utime = 1000L - id))
            }
            entriesState.value = updatedEntries
            scene.render(16_000_000L)
            scene.render(32_000_000L)

            // Top anchor must keep viewport pinned to top so the new message at entry 0 is visible immediately.
            assertEquals(0, listState.firstVisibleItemIndex)
            assertEquals(0, listState.firstVisibleItemScrollOffset)
            val afterVisible = computeVisibleRoomEntryRange(
                visibleItemCount = listState.layoutInfo.visibleItemsInfo.size,
                viewportStartOffset = listState.layoutInfo.viewportStartOffset,
                viewportEndOffset = listState.layoutInfo.viewportEndOffset,
                entryStartLazyIndex = ROOMS_ENTRY_START_LAZY_INDEX,
                entryCount = updatedEntries.size,
                indexAt = { listState.layoutInfo.visibleItemsInfo[it].index },
                offsetAt = { listState.layoutInfo.visibleItemsInfo[it].offset },
                sizeAt = { listState.layoutInfo.visibleItemsInfo[it].size },
            )
            assertEquals(0, afterVisible.first)
            tracker.observe(updatedEntries, prefs, afterVisible, searchActive = false)
            assertNull(tracker.resolve(updatedEntries, prefs, afterVisible, searchActive = false))

            // Even when the notification overlay appears, the LazyColumn top Y coordinate must not shift down.
            showOverlayState.value = true
            scene.render(48_000_000L)
            assertEquals(0f, listTopPx, 0.01f)
        } finally {
            scene.close()
        }
    }

    @Test
    fun scrolledDownNewTopMessageTriggersUpBannerAndJumpReengagesTopAnchor() {
        val listState = LazyListState(firstVisibleItemIndex = ROOMS_ENTRY_START_LAZY_INDEX + 5)
        val entriesState = mutableStateOf(
            (1L..20L).map { id ->
                conv(room(id = id, name = "Room $id", unread = 0, utime = 1000L - id))
            },
        )

        val scene = ImageComposeScene(
            width = 300,
            height = 400,
            density = Density(1f),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(
                    key = ROOMS_TOP_ANCHOR_KEY,
                    contentType = ROOMS_TOP_ANCHOR_KEY,
                ) {
                    Spacer(modifier = Modifier.height(0.dp))
                }
                items(
                    items = entriesState.value,
                    key = { it.key },
                ) {
                    Spacer(modifier = Modifier.fillMaxWidth().height(56.dp))
                }
            }
        }
        try {
            scene.render(0L)
            val tracker = RoomListNotificationTracker()
            val initialVisible = computeVisibleRoomEntryRange(
                visibleItemCount = listState.layoutInfo.visibleItemsInfo.size,
                viewportStartOffset = listState.layoutInfo.viewportStartOffset,
                viewportEndOffset = listState.layoutInfo.viewportEndOffset,
                entryStartLazyIndex = ROOMS_ENTRY_START_LAZY_INDEX,
                entryCount = entriesState.value.size,
                indexAt = { listState.layoutInfo.visibleItemsInfo[it].index },
                offsetAt = { listState.layoutInfo.visibleItemsInfo[it].offset },
                sizeAt = { listState.layoutInfo.visibleItemsInfo[it].size },
            )
            assertEquals(5, initialVisible.first)
            tracker.observe(entriesState.value, prefs, initialVisible, searchActive = false)

            // Room 20 receives a new message and moves to index 0 while user is browsing Room 6 (index 5).
            val updatedEntries = listOf(
                conv(room(id = 20L, name = "Room 20", unread = 1, utime = 5000L)),
            ) + (1L..19L).map { id ->
                conv(room(id = id, name = "Room $id", unread = 0, utime = 1000L - id))
            }
            entriesState.value = updatedEntries
            scene.render(16_000_000L)
            scene.render(32_000_000L)

            val afterVisible = computeVisibleRoomEntryRange(
                visibleItemCount = listState.layoutInfo.visibleItemsInfo.size,
                viewportStartOffset = listState.layoutInfo.viewportStartOffset,
                viewportEndOffset = listState.layoutInfo.viewportEndOffset,
                entryStartLazyIndex = ROOMS_ENTRY_START_LAZY_INDEX,
                entryCount = updatedEntries.size,
                indexAt = { listState.layoutInfo.visibleItemsInfo[it].index },
                offsetAt = { listState.layoutInfo.visibleItemsInfo[it].offset },
                sizeAt = { listState.layoutInfo.visibleItemsInfo[it].size },
            )
            // Room 6 (now index 6) stays anchored in view, and UP banner points to Room 20 at entry 0.
            assertEquals(6, afterVisible.first)
            tracker.observe(updatedEntries, prefs, afterVisible, searchActive = false)
            val banner = tracker.resolve(updatedEntries, prefs, afterVisible, searchActive = false)
            assertNotNull(banner)
            assertEquals(RoomBannerDirection.UP, banner!!.direction)
            assertEquals("room_20", banner.targetEntryKey)

            val jumpLazyIdx = computeRoomBannerJumpLazyIndex(
                targetEntryIndex = banner.targetIndex,
                entryCount = updatedEntries.size,
                direction = banner.direction,
                offscreenRoomCount = banner.offscreenRoomCount,
            )
            assertEquals(0, jumpLazyIdx)
            listState.requestScrollToItem(jumpLazyIdx)
            scene.render(48_000_000L)

            assertEquals(0, listState.firstVisibleItemIndex)
            val topVisible = computeVisibleRoomEntryRange(
                visibleItemCount = listState.layoutInfo.visibleItemsInfo.size,
                viewportStartOffset = listState.layoutInfo.viewportStartOffset,
                viewportEndOffset = listState.layoutInfo.viewportEndOffset,
                entryStartLazyIndex = ROOMS_ENTRY_START_LAZY_INDEX,
                entryCount = updatedEntries.size,
                indexAt = { listState.layoutInfo.visibleItemsInfo[it].index },
                offsetAt = { listState.layoutInfo.visibleItemsInfo[it].offset },
                sizeAt = { listState.layoutInfo.visibleItemsInfo[it].size },
            )
            assertEquals(0, topVisible.first)
            assertNull(tracker.resolve(updatedEntries, prefs, topVisible, searchActive = false))
        } finally {
            scene.close()
        }
    }
}
