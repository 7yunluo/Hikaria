// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.AppTab
import im.yunluo7.hikaria.data.BridgePingResult
import im.yunluo7.hikaria.data.ChatDraft
import im.yunluo7.hikaria.data.DraftReplyRef
import im.yunluo7.hikaria.data.DraftSyncUpdateEvent
import im.yunluo7.hikaria.data.mergeUserProfile
import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.ConnectionState
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.HistorySyncProgress
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.MessageReactionUser
import im.yunluo7.hikaria.model.MessageReactionUsersResult
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomHistoryFetchProgress
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SelfProfile
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.model.UserProfile
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.protocol.CloudHistoryFetchMode
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.ReactionChoice
import im.yunluo7.hikaria.ui.components.AvatarRefreshState
import im.yunluo7.hikaria.ui.liquid.formatNavUnreadBadge
import im.yunluo7.hikaria.ui.media.PreparedOutgoingVideo
import im.yunluo7.hikaria.ui.screens.RoomListEntry
import im.yunluo7.hikaria.ui.screens.buildRoomListEntries
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class AppStoreTest {

    private fun createSeededStore(): AppStore {
        val store = AppStore()
        val groupRoomId = -98241021L
        val unreadGroupId = -77319044L
        val silentGroupId = -55102938L
        val assistantGroupId = -44910283L
        val dmRoomId = 104857601L
        val dmRoom2Id = 208819204L

        val rooms = listOf(
            Room(
                roomId = groupRoomId,
                roomName = "Icalingua++ 移动端开发群",
                index = 1,
                unreadCount = 4,
                priority = 4,
                utime = 1_795_748_200_000L,
                mention = MentionType.ME,
                memberCount = 128,
                lastMessage = LastMessage("测试最后一条", "10:52", "林澈", dmRoomId),
            ),
            Room(
                roomId = unreadGroupId,
                roomName = "晢珖输入法内测交流",
                index = 1,
                unreadCount = 12,
                priority = 3,
                utime = 1_795_747_900_000L,
                memberCount = 342,
                lastMessage = LastMessage("图片消息", "10:47", "暮雨", dmRoom2Id),
            ),
            Room(
                roomId = dmRoomId,
                roomName = "林澈",
                unreadCount = 1,
                priority = 5,
                utime = 1_795_746_800_000L,
                online = true,
                lastMessage = LastMessage("待会测试", "10:33", "林澈", dmRoomId),
            ),
            Room(
                roomId = silentGroupId,
                roomName = "Homelab & Docker 折腾组",
                priority = 2,
                notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
                utime = 1_795_741_000_000L,
                memberCount = 64,
                lastMessage = LastMessage("Node 24", "09:15", "ServerBot", 80001234L),
            ),
            Room(
                roomId = dmRoom2Id,
                roomName = "暮雨",
                priority = 3,
                utime = 1_795_734_000_000L,
                online = true,
                lastMessage = LastMessage("语音", "昨天", "暮雨", dmRoom2Id),
            ),
            Room(
                roomId = assistantGroupId,
                roomName = "Kotlin Compose 摸鱼茶室",
                unreadCount = 3,
                priority = 1,
                notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
                utime = 1_795_710_000_000L,
                memberCount = 88,
                lastMessage = LastMessage("群助手消息", "周三", "阿哲", 412908112L),
            ),
        )
        val messagesByRoom = mapOf(
            groupRoomId to listOf(
                Message(
                    id = "m-1",
                    roomId = groupRoomId,
                    senderId = dmRoomId,
                    username = "林澈",
                    content = "Bridge 连接测试消息",
                    timestamp = "10:50",
                    time = 1_795_748_100_000L,
                ),
                Message(
                    id = "m-2",
                    roomId = groupRoomId,
                    senderId = dmRoom2Id,
                    username = "暮雨",
                    content = "第二条测试消息",
                    timestamp = "10:51",
                    time = 1_795_748_150_000L,
                ),
                Message(
                    id = "m-3",
                    roomId = groupRoomId,
                    senderId = dmRoomId,
                    username = "林澈",
                    content = "第三条测试消息",
                    timestamp = "10:52",
                    time = 1_795_748_200_000L,
                ),
            ),
            dmRoomId to listOf(
                Message(
                    id = "dm-1",
                    roomId = dmRoomId,
                    senderId = dmRoomId,
                    username = "林澈",
                    content = "私聊消息",
                    timestamp = "10:33",
                    time = 1_795_746_800_000L,
                ),
            ),
        )
        store.seedStateForTest(
            rooms = rooms,
            messagesByRoom = messagesByRoom,
            lastKnownAccount = OnlineAccountInfo(uin = 296112343L, nick = "7yunluo"),
        )
        return store
    }

    @Test
    fun sendReplyReactionAndRecallFlow() {
        val store = createSeededStore()
        val roomId = -98241021L

        store.openRoom(roomId)
        val roomAfterOpen = store.rooms.first { it.roomId == roomId }
        assertEquals(0, roomAfterOpen.unreadCount)
        assertEquals(MentionType.NONE, roomAfterOpen.mention)

        val target = store.messagesFor(roomId).first { !it.system }
        store.startReply(target)
        assertTrue(store.sendMessage(roomId, "测试回复消息"))
        assertNull(store.replyingTo)

        val sent = store.messagesFor(roomId).last()
        assertEquals("测试回复消息", sent.content)
        assertEquals(target.id, sent.replyTo?.messageId)
        assertEquals(SendStatus.FAILED, sent.sendStatus)

        store.toggleReaction(roomId, sent.id, "👍")
        assertEquals(1, store.messagesFor(roomId).last().reactions.first { it.emoji == "👍" }.count)
        store.toggleReaction(roomId, sent.id, "👍")
        assertTrue(store.messagesFor(roomId).last().reactions.isEmpty())

        store.recallMessage(roomId, sent.id)
        assertTrue(store.messagesFor(roomId).none { it.id == sent.id })
    }

    @Test
    fun pinAndUnreadTogglesUpdateRoom() {
        val store = createSeededStore()
        val roomId = 104857601L
        val beforePin = store.rooms.first { it.roomId == roomId }.isPinned
        store.togglePinRoom(roomId)
        assertEquals(!beforePin, store.rooms.first { it.roomId == roomId }.isPinned)

        store.markRoomUnread(roomId)
        assertTrue(store.rooms.first { it.roomId == roomId }.unreadCount >= 1)
        store.markRoomRead(roomId)
        assertEquals(0, store.rooms.first { it.roomId == roomId }.unreadCount)
        assertFalse(store.sendMessage(roomId, "   "))
    }

    @Test
    fun draftPersistenceChatGroupsAndDisconnectedForwardGuardWork() {
        val store = createSeededStore()
        val groupRoomId = -98241021L
        val dmRoomId = 104857601L

        store.updateDraft(groupRoomId, "草稿内容 @某人 ")
        assertEquals("草稿内容 @某人 ", store.draftFor(groupRoomId))
        assertTrue(store.sendMessage(groupRoomId, store.draftFor(groupRoomId)))
        assertEquals("", store.draftFor(groupRoomId))

        assertTrue(store.createChatGroup("自建分组", includeAllPersonal = true, roomIds = listOf(groupRoomId)))
        store.selectFilter("自建分组")
        val filteredIds = store.filteredRooms().map { it.roomId }.toSet()
        assertTrue(groupRoomId in filteredIds)
        assertTrue(dmRoomId in filteredIds)

        store.toggleRoomInChatGroup("自建分组", groupRoomId)
        assertFalse(groupRoomId in store.chatGroups.first { it.name == "自建分组" }.rooms)

        assertTrue(
            store.updateChatGroup(
                originalName = "自建分组",
                newName = "更名分组",
                includeAllPersonal = false,
                roomIds = listOf(dmRoomId),
            ),
        )
        assertEquals("更名分组", store.selectedFilter)

        store.deleteChatGroup("更名分组")
        assertEquals("全部", store.selectedFilter)

        val msgToForward = store.messagesFor(groupRoomId).last { !it.system }
        assertFalse(store.forwardMessageToRoom(msgToForward, dmRoomId))
    }

    @Test
    fun unreadBannerAndDisconnectedMergedForwardGuardWork() {
        val store = createSeededStore()
        val groupRoomId = -98241021L
        val dmRoomId = 104857601L

        val initialUnread = store.rooms.first { it.roomId == groupRoomId }.unreadCount
        assertTrue(initialUnread > 0)
        store.openRoom(groupRoomId)
        assertEquals(initialUnread, store.roomEntryUnreadByRoom[groupRoomId]?.first)
        store.dismissRoomUnreadBanner(groupRoomId)
        assertNull(store.roomEntryUnreadByRoom[groupRoomId])

        val messages = store.messagesFor(groupRoomId)
        assertFalse(store.forwardMessagesMerged(messages.takeLast(2), groupRoomId, dmRoomId))
    }

    @Test
    fun multiTargetForwardGuardsAndTargetProvisioningWork() {
        val store = createSeededStore()
        val groupRoomId = -98241021L
        val dmRoomId = 104857601L
        val newTargetId = 200012345L
        val messages = store.messagesFor(groupRoomId).filterNot { it.system }
        val sample = messages.last()

        assertFalse(store.forwardMessageToRooms(sample, emptyList()))
        assertFalse(store.forwardMessagesIndividuallyToRooms(messages.takeLast(2), emptyList()))
        assertFalse(store.forwardMessagesMergedToRooms(messages.takeLast(2), groupRoomId, emptyList()))

        store.openRoom(groupRoomId)
        assertFalse(
            store.forwardMessageToRooms(
                sample,
                listOf(dmRoomId to "私聊对象", newTargetId to "新转发联系人", dmRoomId to "重复目标"),
            ),
        )
        assertTrue(store.rooms.any { it.roomId == newTargetId && it.roomName == "新转发联系人" })
        assertEquals(groupRoomId, store.selectedRoomId)

        assertFalse(
            store.forwardMessagesMergedToRooms(
                messages.takeLast(2),
                groupRoomId,
                listOf(dmRoomId to "私聊对象", newTargetId to "新转发联系人"),
            ),
        )
    }

    @Test
    fun openRoomCapturesGroupEntryMentionBeforeMarkReadAndIgnoresPrivateChats() {
        val store = createSeededStore()
        val groupRoomId = -98241021L
        val dmRoomId = 104857601L
        val seededRooms = store.rooms.map { room ->
            when (room.roomId) {
                groupRoomId -> room.copy(unreadCount = 5, mention = MentionType.ME, atMessageId = "at-target-1")
                dmRoomId -> room.copy(unreadCount = 2, mention = MentionType.ME, atMessageId = "pm-at-ignored")
                else -> room
            }
        }
        store.seedStateForTest(rooms = seededRooms)

        store.openRoom(groupRoomId)
        val capturedGroup = store.roomEntryMentionByRoom[groupRoomId]
        assertEquals(MentionType.ME, capturedGroup?.mentionType)
        assertEquals("at-target-1", capturedGroup?.atMessageId)
        assertEquals(5, capturedGroup?.priorUnreadCount)
        assertEquals(MentionType.NONE, store.rooms.first { it.roomId == groupRoomId }.mention)
        assertNull(store.rooms.first { it.roomId == groupRoomId }.atMessageId)

        store.dismissRoomEntryMention(groupRoomId)
        assertNull(store.roomEntryMentionByRoom[groupRoomId])

        store.openRoom(dmRoomId)
        assertNull(store.roomEntryMentionByRoom[dmRoomId])
    }

    @Test
    fun remarkIgnoreUnignoreAndLeaveGroupWork() {
        val store = createSeededStore()
        val dmRoomId = 104857601L
        val groupRoomId = -98241021L

        store.setRoomRemark(dmRoomId, "好友备注名")
        assertEquals("好友备注名", store.rooms.first { it.roomId == dmRoomId }.roomName)

        store.openRoom(dmRoomId)
        store.ignoreRoom(dmRoomId)
        assertNull(store.rooms.firstOrNull { it.roomId == dmRoomId })
        assertNull(store.selectedRoomId)
        assertTrue(store.ignoredChats.any { it.id == dmRoomId })

        store.unignoreChat(dmRoomId)
        assertFalse(store.ignoredChats.any { it.id == dmRoomId })

        store.openRoom(groupRoomId)
        store.leaveGroup(groupRoomId)
        assertNull(store.rooms.firstOrNull { it.roomId == groupRoomId })
        assertNull(store.selectedRoomId)
    }

    @Test
    fun messageDefaultSendStatusAndPendingDeleteWork() {
        val store = createSeededStore()
        val roomId = -98241021L
        val last = store.messagesFor(roomId).last()
        assertEquals(SendStatus.SENT, last.sendStatus)
        val countBefore = store.messagesFor(roomId).size
        store.deletePendingMessage(roomId, last.id)
        assertEquals(countBefore - 1, store.messagesFor(roomId).size)
    }

    @Test
    fun reconcileAndMergePendingMentionMessagesPreventDuplicates() {
        val store = AppStore()
        val roomId = -98241021L

        val pendingAlice = Message(
            id = "pending-2001",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "<IcaAt qq=123456>@北原李依</IcaAt>",
            timestamp = "14:41",
            time = 1700000001000L,
            isSelf = true,
            sendStatus = SendStatus.SENDING,
        )
        val pendingBob = Message(
            id = "pending-2002",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "<IcaAt qq=654321>@Bob</IcaAt> 在吗",
            timestamp = "14:41",
            time = 1700000002000L,
            isSelf = true,
            sendStatus = SendStatus.SENDING,
        )

        val incomingAlice = Message(
            id = "srv-msg-1",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "<IcaAt qq=123456>小依</IcaAt>",
            timestamp = "14:41:20",
            time = 1700000003000L,
            isSelf = true,
            sendStatus = SendStatus.SENT,
        )

        val afterReconcile = store.reconcileIncomingMessage(
            roomId = roomId,
            existing = listOf(pendingAlice, pendingBob),
            message = incomingAlice,
        )
        assertEquals(listOf("srv-msg-1", "pending-2002"), afterReconcile.map { it.id })

        val fetchedBob = Message(
            id = "srv-msg-2",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "<IcaAt qq=654321>Bob</IcaAt> 在吗",
            timestamp = "14:41:25",
            time = 1700000004000L,
            isSelf = true,
            sendStatus = SendStatus.SENT,
        )
        val pendingUnmatched = Message(
            id = "pending-2003",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "<IcaAt qq=999>@Charlie</IcaAt>",
            timestamp = "14:41",
            time = 1700000005000L,
            isSelf = true,
            sendStatus = SendStatus.SENDING,
        )

        val merged = store.mergeFetchedInitialMessages(
            roomId = roomId,
            existing = afterReconcile + pendingUnmatched,
            fetched = listOf(incomingAlice, fetchedBob),
        )
        assertEquals(listOf("srv-msg-1", "srv-msg-2", "pending-2003"), merged.map { it.id })
    }

    @Test
    fun sendMessageFormatsOptimisticMentions() {
        val store = createSeededStore()
        val roomId = -98241021L
        val mentions = listOf(AtMention(userId = 123456L, text = "@北原李依", isAll = false))

        assertTrue(store.sendMessage(roomId, "@北原李依 你好", mentions))
        val sent = store.messagesFor(roomId).last()
        assertEquals("<IcaAt qq=123456>@北原李依</IcaAt> 你好", sent.content)
        assertEquals(SendStatus.FAILED, sent.sendStatus)
    }

    @Test
    fun reconcileMatchesPendingImageStickerAndCaptionedImageWithoutCrossMatchingText() {
        val store = AppStore()
        val roomId = -98241021L

        val pendingSticker = Message(
            id = "pending-img-1",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "",
            timestamp = "14:50",
            time = 1700000010000L,
            isSelf = true,
            files = listOf(MessageFile(type = "image/png", url = "https://example.com/sticker.png", isFace = true)),
            sendStatus = SendStatus.SENDING,
        )
        val pendingCaptionedPhoto = Message(
            id = "pending-img-2",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "看这张图",
            timestamp = "14:50",
            time = 1700000011000L,
            isSelf = true,
            files = listOf(MessageFile(type = "image/jpeg", url = "file:///tmp/photo.jpg")),
            sendStatus = SendStatus.SENDING,
        )

        val incomingTextOnly = Message(
            id = "srv-text-1",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "",
            timestamp = "14:50:05",
            time = 1700000012000L,
            isSelf = true,
            files = emptyList(),
        )
        val afterText = store.reconcileIncomingMessage(
            roomId = roomId,
            existing = listOf(pendingSticker, pendingCaptionedPhoto),
            message = incomingTextOnly,
        )
        assertEquals(listOf("srv-text-1", "pending-img-1", "pending-img-2"), afterText.map { it.id })

        val incomingStickerEcho = Message(
            id = "srv-sticker-1",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "",
            timestamp = "14:50:06",
            time = 1700000013000L,
            isSelf = true,
            files = listOf(MessageFile(type = "image/jpeg", url = "https://gchat.qpic.cn/sticker.png", isFace = false, width = null, height = null)),
            clientMsgId = "pending-img-1",
        )
        val pendingStickerWithDims = pendingSticker.copy(
            files = listOf(MessageFile(type = "image/png", url = "https://example.com/sticker.png", width = 320, height = 240, isFace = true)),
        )
        val afterSticker = store.reconcileIncomingMessage(roomId, listOf(pendingStickerWithDims, pendingCaptionedPhoto), incomingStickerEcho)
        assertEquals(listOf("srv-sticker-1", "pending-img-2"), afterSticker.map { it.id })
        val reconciledSticker = afterSticker.first { it.id == "srv-sticker-1" }
        assertTrue(reconciledSticker.files[0].isFace)
        assertEquals(320, reconciledSticker.files[0].width)
        assertEquals(240, reconciledSticker.files[0].height)

        val pendingCaptionedWithDims = pendingCaptionedPhoto.copy(
            files = listOf(MessageFile(type = "image/jpeg", url = "file:///tmp/photo.jpg", width = 1080, height = 1920)),
        )
        val incomingCaptionedEcho = Message(
            id = "srv-photo-2",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "看这张图",
            timestamp = "14:50:08",
            time = 1700000014000L,
            isSelf = true,
            files = listOf(MessageFile(type = "image/jpeg", url = "https://gchat.qpic.cn/photo.jpg")),
            clientMsgId = "pending-img-2",
        )
        val merged = store.mergeFetchedInitialMessages(
            roomId = roomId,
            existing = listOf(pendingCaptionedWithDims, reconciledSticker),
            fetched = listOf(incomingTextOnly, incomingStickerEcho, incomingCaptionedEcho),
        )
        assertEquals(listOf("srv-text-1", "srv-sticker-1", "srv-photo-2"), merged.map { it.id })
        val mergedSticker = merged[1]
        assertTrue(mergedSticker.files[0].isFace)
        assertEquals(320, mergedSticker.files[0].width)
        assertEquals(240, mergedSticker.files[0].height)
        val mergedPhoto = merged.last()
        assertEquals(1080, mergedPhoto.files[0].width)
        assertEquals(1920, mergedPhoto.files[0].height)
    }

    @Test
    fun showSelfAvatarPreferenceAndSelfAccountWork() {
        val store = AppStore()
        assertTrue(store.rooms.isEmpty())
        assertTrue(store.messagesByRoom.isEmpty())
        assertTrue(store.contacts.isEmpty())
        assertNull(store.selfAccount)
        assertFalse(store.prefsState.showSelfAvatarInChat)

        store.setShowSelfAvatarInChat(true)
        assertTrue(store.prefsState.showSelfAvatarInChat)

        store.setShowSelfAvatarInChat(false)
        assertFalse(store.prefsState.showSelfAvatarInChat)

        val seeded = createSeededStore()
        assertEquals(296112343L, seeded.selfAccount?.uin)
        assertEquals("7yunluo", seeded.selfAccount?.nick)
    }

    @Test
    fun globalSearchJumpAndInMemoryFilterWork() {
        val store = createSeededStore()
        val groupRoomId = -98241021L
        val targetMsg = store.messagesFor(groupRoomId).first { !it.system }

        store.searchMessagesGlobal(targetMsg.content.take(4))
        assertTrue(store.globalSearchResults.isEmpty())

        store.clearGlobalSearch()
        assertTrue(store.globalSearchResults.isEmpty())

        // Jump to an existing room & consume target once
        store.openRoomAndJumpToMessage(groupRoomId, targetMsg.id)
        assertEquals(groupRoomId, store.selectedRoomId)
        assertEquals(targetMsg.id, store.consumePendingJumpTarget(groupRoomId))
        assertNull(store.consumePendingJumpTarget(groupRoomId))

        // Jump to an unseen historical room creates a lightweight placeholder room entry
        val unseenRoomId = -555444333L
        store.openRoomAndJumpToMessage(unseenRoomId, "hist-msg-1", roomNameHint = "历史老群")
        assertEquals(unseenRoomId, store.selectedRoomId)
        assertEquals("历史老群", store.rooms.first { it.roomId == unseenRoomId }.roomName)
        assertEquals("hist-msg-1", store.consumePendingJumpTarget(unseenRoomId))
    }

    @Test
    fun mergeFetchedInitialMessagesDropsStaleNonOverlappingCacheAndPreservesPending() {
        val store = AppStore()
        val roomId = -98241021L
        val stale1 = Message(
            id = "old-1",
            roomId = roomId,
            senderId = 100L,
            username = "A",
            content = "旧消息 1",
            timestamp = "09:00",
            time = 1_000L,
        )
        val stale2 = stale1.copy(id = "old-2", content = "旧消息 2", time = 2_000L)
        val unmatchedPending = Message(
            id = "pending-999",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "刚发的",
            timestamp = "12:00",
            time = 90_000L,
            isSelf = true,
            sendStatus = SendStatus.SENDING,
        )
        val fresh1 = stale1.copy(id = "new-1", content = "新消息 1", time = 80_000L)
        val fresh2 = stale1.copy(id = "new-2", content = "新消息 2", time = 81_000L)

        val merged = store.mergeFetchedInitialMessages(
            roomId = roomId,
            existing = listOf(stale1, stale2, unmatchedPending),
            fetched = listOf(fresh1, fresh2),
        )
        assertEquals(listOf("new-1", "new-2", "pending-999"), merged.map { it.id })
    }

    @Test
    fun cloudHistoryBackfillUpdatesWindowAndClearsFetchingState() {
        val store = AppStore()
        val roomId = -999888777L

        // Disconnected mode rejects cloud history backfill cleanly
        assertFalse(store.fetchRoomCloudHistory(roomId, CloudHistoryFetchMode.LATEST))
        assertTrue(store.fetchingCloudHistoryRoomIds.isEmpty())

        // Attached tail: receiving fewer messages than requestedLimit marks hasMoreOlder = false
        val partialBatch = (1..5).map { idx ->
            Message(
                id = "cloud-$idx",
                roomId = roomId,
                senderId = 100L,
                username = "Member",
                content = "msg-$idx",
                timestamp = "10:0$idx",
                time = idx * 1_000L,
            )
        }
        store.registerPendingCloudHistoryFetch(
            roomId = roomId,
            requestedLimit = 25,
            mode = CloudHistoryFetchMode.OLDER_FROM_EARLIEST,
            anchorMessageId = "cloud-1",
        )
        assertTrue(roomId in store.fetchingCloudHistoryRoomIds)
        store.applySetMessages(roomId, partialBatch)
        assertFalse(roomId in store.fetchingCloudHistoryRoomIds)
        assertFalse(store.windowStateFor(roomId).hasMoreOlder)
        assertEquals(partialBatch.map { it.id }, store.messagesFor(roomId).map { it.id })

        // Attached tail: receiving >= requestedLimit keeps hasMoreOlder = true
        val fullBatch = (1..25).map { idx ->
            Message(
                id = "full-$idx",
                roomId = roomId,
                senderId = 100L,
                username = "Member",
                content = "full-$idx",
                timestamp = "11:00",
                time = 100_000L + idx * 1_000L,
            )
        }
        store.registerPendingCloudHistoryFetch(
            roomId = roomId,
            requestedLimit = 25,
            mode = CloudHistoryFetchMode.OLDER_FROM_EARLIEST,
            anchorMessageId = "cloud-1",
        )
        store.applySetMessages(roomId, fullBatch)
        assertFalse(roomId in store.fetchingCloudHistoryRoomIds)
        assertTrue(store.windowStateFor(roomId).hasMoreOlder)
        assertEquals(25, store.messagesFor(roomId).size)

        // Larger existing in-memory list is preserved rather than truncated
        val smallReturned = listOf(fullBatch.last())
        store.registerPendingCloudHistoryFetch(
            roomId = roomId,
            requestedLimit = 40,
            mode = CloudHistoryFetchMode.LATEST,
            anchorMessageId = "anchor-latest",
        )
        store.applySetMessages(roomId, smallReturned)
        assertFalse(roomId in store.fetchingCloudHistoryRoomIds)
        assertEquals(25, store.messagesFor(roomId).size)
    }

    @Test
    fun antiRecallPreferenceAndRecallPreservesOriginalContent() {
        val store = createSeededStore()
        assertFalse(store.prefsState.antiRecallEnabled)

        store.setAntiRecallEnabled(true)
        assertTrue(store.prefsState.antiRecallEnabled)

        val roomId = -98241021L
        val selfUin = 296112343L
        val ownServerMsg = Message(
            id = "own-srv-anti",
            roomId = roomId,
            senderId = selfUin,
            username = "7yunluo",
            content = "需要自动删除的自撤回消息",
            timestamp = "15:00",
            time = 1_800_000_000_000L,
            isSelf = true,
        )
        store.applySetMessages(roomId, store.messagesFor(roomId) + ownServerMsg)
        store.recallMessage(roomId, ownServerMsg.id)
        assertTrue(store.messagesFor(roomId).none { it.id == ownServerMsg.id })
        val ownNotice = store.messagesFor(roomId).single { it.system && it.id.startsWith("recall-") }
        assertEquals("你撤回了一条消息", ownNotice.content)
        assertFalse(ownNotice.deleted)
        assertEquals("需要自动删除的自撤回消息", store.reEditableRecalledMessageFor(ownNotice.id)?.content)

        val peerMsg = store.messagesFor(roomId).first { !it.isSelf && !it.system }
        store.applyDeleteMessage(peerMsg.id)
        val recalledPeer = store.messagesFor(roomId).first { it.id == peerMsg.id }
        assertTrue(recalledPeer.deleted)
        assertEquals(peerMsg.content, recalledPeer.content)

        val secondPeerMsg = store.messagesFor(roomId).first { !it.isSelf && !it.system && !it.deleted }
        store.applyRenewMessage(
            roomId,
            secondPeerMsg.id,
            JSONObject()
                .put("deleted", true)
                .put("recallInfo", """{"time":1795771441354,"operator_id":"对方(${secondPeerMsg.senderId})"}"""),
        )
        val recalledSecondPeer = store.messagesFor(roomId).first { it.id == secondPeerMsg.id }
        assertTrue(recalledSecondPeer.deleted)
        assertEquals(secondPeerMsg.content, recalledSecondPeer.content)

        store.setAntiRecallEnabled(false)
        assertFalse(store.prefsState.antiRecallEnabled)
    }

    @Test
    fun revealMessageRevealsSingleRecalledMessageAndSurvivesRefresh() {
        val store = createSeededStore()
        assertFalse(store.prefsState.antiRecallEnabled)
        val roomId = -98241021L
        val target = Message(
            id = "peer-recalled-reveal",
            roomId = roomId,
            senderId = 123456L,
            username = "林澈",
            content = "单条展开的撤回内容",
            timestamp = "15:01",
            time = 1_800_000_001_000L,
            deleted = true,
            reveal = false,
            recallInfo = "林澈 撤回了一条消息",
        )
        store.applySetMessages(roomId, store.messagesFor(roomId) + target)
        store.revealMessage(roomId, target.id)

        assertFalse(store.prefsState.antiRecallEnabled)
        assertTrue(store.messagesFor(roomId).first { it.id == target.id }.reveal)

        // 模拟服务端快照未携带 reveal=true 刷新后仍保持展开状态
        store.applySetMessages(roomId, store.messagesFor(roomId).map { if (it.id == target.id) target else it })
        assertTrue(store.messagesFor(roomId).first { it.id == target.id }.reveal)
    }

    @Test
    fun toggleReactionByIdAndTypeHandlesQqFaceWithoutEmojiCollision() {
        val store = AppStore()
        val roomId = -98241021L
        val msgId = "reaction-collision-msg"
        val qqThumb = MessageReaction(id = "76", type = 1, emoji = "👍", count = 2, isClicked = false)
        val unicodeThumb = MessageReaction(id = "128077", type = 2, emoji = "👍", count = 1, isClicked = true)
        val qqFace297 = MessageReaction(id = "297", type = 1, emoji = "[拜谢]", count = 3, isClicked = false)

        store.applySetMessages(
            roomId,
            listOf(
                Message(
                    id = msgId,
                    roomId = roomId,
                    senderId = 100L,
                    username = "Alice",
                    content = "hello",
                    timestamp = "18:09:35",
                    time = 1000L,
                    reactions = listOf(qqThumb, unicodeThumb, qqFace297),
                ),
            ),
        )

        store.toggleReaction(roomId, msgId, qqFace297)
        val afterClick297 = store.messagesFor(roomId).first { it.id == msgId }.reactions
        val updated297 = afterClick297.first { it.id == "297" && it.type == 1 }
        assertEquals(4, updated297.count)
        assertTrue(updated297.isClicked)

        // Toggling unicodeThumb (type=2, id=128077) removes only it and does not touch qqThumb (type=1, id=76)
        store.toggleReaction(roomId, msgId, unicodeThumb)
        val afterRemoveUnicode = store.messagesFor(roomId).first { it.id == msgId }.reactions
        assertNull(afterRemoveUnicode.firstOrNull { it.id == "128077" && it.type == 2 })
        val untouchedQqThumb = afterRemoveUnicode.first { it.id == "76" && it.type == 1 }
        assertEquals(2, untouchedQqThumb.count)
        assertFalse(untouchedQqThumb.isClicked)

        // Toggling qqFace297 again decrements back to 3 and unclicks
        store.toggleReaction(roomId, msgId, updated297)
        val afterUnclick297 = store.messagesFor(roomId).first { it.id == msgId }.reactions
        val reverted297 = afterUnclick297.first { it.id == "297" && it.type == 1 }
        assertEquals(3, reverted297.count)
        assertFalse(reverted297.isClicked)
    }

    @Test
    fun toggleReactionChoiceRecordsSuperEmojiAndMovesRecentToFront() {
        val store = AppStore()
        val roomId = -98241021L
        val msgId = "super-reaction-msg"
        store.applySetMessages(
            roomId,
            listOf(
                Message(
                    id = msgId,
                    roomId = roomId,
                    senderId = 100L,
                    username = "Alice",
                    content = "hello",
                    timestamp = "18:09:35",
                    time = 1000L,
                ),
            ),
        )

        val superChoice = ReactionChoice("319", 1)
        val unicodeChoice = ReactionChoice("128525", 2)

        store.toggleReaction(roomId, msgId, superChoice)
        assertEquals(listOf("1:319"), store.prefsState.recentReactionKeys)
        val addedSuper = store.messagesFor(roomId).first { it.id == msgId }.reactions
        assertEquals(1, addedSuper.size)
        assertEquals("319", addedSuper[0].id)
        assertEquals(1, addedSuper[0].type)
        assertTrue(addedSuper[0].isClicked)

        store.toggleReaction(roomId, msgId, unicodeChoice)
        assertEquals(listOf("2:128525", "1:319"), store.prefsState.recentReactionKeys)

        store.toggleReaction(roomId, msgId, superChoice)
        assertEquals(listOf("2:128525", "1:319"), store.prefsState.recentReactionKeys)
        assertFalse(store.messagesFor(roomId).first { it.id == msgId }.reactions.any { it.id == "319" })

        store.toggleReaction(roomId, msgId, superChoice)
        assertEquals(listOf("1:319", "2:128525"), store.prefsState.recentReactionKeys)
    }

    @Test
    fun roomNotifyModeAndGroupAssistantFoldingWork() {
        val store = createSeededStore()
        val groupRoomId = -55102938L
        val unreadGroupId = -77319044L
        val dmRoomId = 104857601L

        // Seeded data includes -44910283L as GROUP_ASSISTANT; fold it out of flat "全部" list
        store.selectFilter("全部")
        store.updateRoomQuery("")
        assertFalse(store.filteredRooms().any { it.roomId == -44910283L })
        assertTrue(store.groupAssistantRooms().any { it.roomId == -44910283L })

        // Move groupRoomId into Group Assistant
        store.setRoomNotifyMode(groupRoomId, RoomNotifyMode.GROUP_ASSISTANT)
        assertEquals(RoomNotifyMode.GROUP_ASSISTANT, store.rooms.first { it.roomId == groupRoomId }.notifyMode)
        assertFalse(store.filteredRooms().any { it.roomId == groupRoomId })
        assertTrue(store.groupAssistantRooms().any { it.roomId == groupRoomId })

        // Searching reveals assistant groups in filteredRooms()
        store.updateRoomQuery("Homelab")
        assertTrue(store.filteredRooms().any { it.roomId == groupRoomId })
        store.updateRoomQuery("")

        // Blocking unreadGroupId excludes its unread count from totalUnreadCount()
        val beforeTotalUnread = store.totalUnreadCount()
        val targetUnread = store.rooms.first { it.roomId == unreadGroupId }.unreadCount
        assertTrue(targetUnread > 0)
        store.setRoomNotifyMode(unreadGroupId, RoomNotifyMode.BLOCK)
        assertEquals(beforeTotalUnread - targetUnread, store.totalUnreadCount())

        // Private chat coerces GROUP_ASSISTANT/BLOCK to RECEIVE_NO_NOTIFY
        store.setRoomNotifyMode(dmRoomId, RoomNotifyMode.GROUP_ASSISTANT)
        assertEquals(RoomNotifyMode.RECEIVE_NO_NOTIFY, store.rooms.first { it.roomId == dmRoomId }.notifyMode)
        store.setRoomNotifyMode(dmRoomId, RoomNotifyMode.NOTIFY)
        assertEquals(RoomNotifyMode.NOTIFY, store.rooms.first { it.roomId == dmRoomId }.notifyMode)
    }

    @Test
    fun contactSyncUpdatesRoomNamesAndAvatarRefreshStateTracksVersions() {
        val store = createSeededStore()
        val dmRoomId = 104857601L
        val groupRoomId = -98241021L
        val originalGroupName = store.rooms.first { it.roomId == groupRoomId }.roomName

        store.applyContactNamesToRooms(
            friends = listOf(
                ContactItem(id = dmRoomId, name = "林澈（新备注）", isGroup = false),
                ContactItem(id = 208819204L, name = "   ", isGroup = false),
            ),
            groups = listOf(
                ContactItem(id = groupRoomId, name = "Icalingua++ 开发新群名", isGroup = true, memberCount = 256),
            ),
        )

        assertEquals("林澈（新备注）", store.rooms.first { it.roomId == dmRoomId }.roomName)
        // Blank contact name does not overwrite existing roomName
        assertEquals("暮雨", store.rooms.first { it.roomId == 208819204L }.roomName)
        val updatedGroup = store.rooms.first { it.roomId == groupRoomId }
        assertEquals("Icalingua++ 开发新群名", updatedGroup.roomName)
        assertEquals(256, updatedGroup.memberCount)
        assertTrue(originalGroupName != updatedGroup.roomName)

        AvatarRefreshState.clear()
        assertEquals(0L, AvatarRefreshState.versionFor(dmRoomId))
        assertEquals(0L, AvatarRefreshState.versionFor(groupRoomId))
        AvatarRefreshState.bump(dmRoomId)
        AvatarRefreshState.bump(dmRoomId)
        assertEquals(2L, AvatarRefreshState.versionFor(dmRoomId))
        assertEquals(0L, AvatarRefreshState.versionFor(groupRoomId))
        AvatarRefreshState.clear()
    }

    @Test
    fun groupAssistantSortsWithNormalConversationsByLatestMessageTime() {
        val pinnedRoom = Room(
            roomId = 1001L,
            roomName = "置顶好友",
            index = 1,
            priority = 4,
            utime = 1000L,
        )
        val newerNormalRoom = Room(
            roomId = 1002L,
            roomName = "较新普通会话",
            index = 0,
            priority = 3,
            utime = 5000L,
        )
        val olderNormalRoom = Room(
            roomId = 1003L,
            roomName = "较旧普通会话",
            index = 0,
            priority = 3,
            utime = 2000L,
        )
        val assistantA = Room(
            roomId = -2001L,
            roomName = "助手群 A",
            notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
            unreadCount = 2,
            utime = 3000L,
            lastMessage = LastMessage("旧消息", "10:00", "Alice"),
        )
        val assistantB = Room(
            roomId = -2002L,
            roomName = "助手群 B",
            notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
            unreadCount = 5,
            mention = MentionType.ALL,
            utime = 4000L,
            lastMessage = LastMessage("新消息", "11:00", "Bob"),
        )

        val entries = buildRoomListEntries(
            rooms = listOf(pinnedRoom, newerNormalRoom, olderNormalRoom),
            assistantRooms = listOf(assistantA, assistantB),
        )
        // Expected order: pinned (1000) -> newerNormal (5000) -> GroupAssistant (4000) -> olderNormal (2000)
        assertEquals(
            listOf("room_1001", "room_1002", "group_assistant_entry", "room_1003"),
            entries.map { it.key },
        )
        val assistantEntry = entries[2] as RoomListEntry.GroupAssistant
        assertEquals(assistantB, assistantEntry.latestRoom)
        assertEquals(7, assistantEntry.totalUnread)
        assertFalse(assistantEntry.hasMentionMe)
        assertTrue(assistantEntry.hasMentionAll)

        // When a group inside Group Assistant receives a newer message (utime = 6000),
        // GroupAssistant floats above newerNormalRoom (5000) while remaining below pinnedRoom
        val updatedAssistantA = assistantA.copy(utime = 6000L, mention = MentionType.ME)
        val updatedEntries = buildRoomListEntries(
            rooms = listOf(pinnedRoom, newerNormalRoom, olderNormalRoom),
            assistantRooms = listOf(updatedAssistantA, assistantB),
        )
        assertEquals(
            listOf("room_1001", "group_assistant_entry", "room_1002", "room_1003"),
            updatedEntries.map { it.key },
        )
        val updatedAssistantEntry = updatedEntries[1] as RoomListEntry.GroupAssistant
        assertEquals(updatedAssistantA, updatedAssistantEntry.latestRoom)
        assertTrue(updatedAssistantEntry.hasMentionMe)
        assertFalse(updatedAssistantEntry.hasMentionAll)

        // Empty assistantRooms omits the Group Assistant entry completely
        val withoutAssistant = buildRoomListEntries(
            rooms = listOf(pinnedRoom, newerNormalRoom),
            assistantRooms = emptyList(),
        )
        assertEquals(listOf("room_1001", "room_1002"), withoutAssistant.map { it.key })
    }

    @Test
    fun openPrivateChatCreatesOrReusesRoomAndIgnoresNonPositiveIds() {
        val store = createSeededStore()
        val existingDmId = 104857601L
        val contactOnlyId = 309998887L
        val strangerId = 512345678L

        store.seedStateForTest(
            contacts = listOf(
                ContactItem(
                    id = contactOnlyId,
                    name = "备注小星",
                    remark = "备注小星",
                    signature = "昵称: 小星",
                    online = true,
                ),
            ),
        )
        store.selectTab(AppTab.CONTACTS)

        // Non-positive ID is ignored
        val initialRoomCount = store.rooms.size
        store.openPrivateChat(0L, "无效")
        store.openPrivateChat(-98241021L, "群聊")
        assertEquals(initialRoomCount, store.rooms.size)
        assertEquals(AppTab.CONTACTS, store.selectedTab)

        // Contact without an existing room creates a new room using contact's name and online state
        store.openPrivateChat(contactOnlyId, "回退名")
        assertEquals(AppTab.ROOMS, store.selectedTab)
        assertEquals(contactOnlyId, store.selectedRoomId)
        val createdFromContact = store.rooms.first { it.roomId == contactOnlyId }
        assertEquals("备注小星", createdFromContact.roomName)
        assertEquals(true, createdFromContact.online)

        // Non-contact user creates a room using fallbackName
        store.openPrivateChat(strangerId, "群友阿明")
        assertEquals(strangerId, store.selectedRoomId)
        val createdStranger = store.rooms.first { it.roomId == strangerId }
        assertEquals("群友阿明", createdStranger.roomName)

        // Existing room is reused without duplicating
        val countBeforeReuse = store.rooms.size
        store.openPrivateChat(existingDmId, "不应该覆盖")
        assertEquals(existingDmId, store.selectedRoomId)
        assertEquals(countBeforeReuse, store.rooms.size)
        assertEquals("林澈", store.rooms.first { it.roomId == existingDmId }.roomName)
    }

    @Test
    fun setRoomRemarkUpdatesBothRoomsAndContacts() {
        val store = createSeededStore()
        val uid = 104857601L
        store.seedStateForTest(
            contacts = listOf(
                ContactItem(id = uid, name = "林澈", remark = "", signature = ""),
            ),
        )

        store.setRoomRemark(uid, "林总")
        assertEquals("林总", store.rooms.first { it.roomId == uid }.roomName)
        assertEquals("林总", store.contacts.first { it.id == uid }.name)
        assertEquals("林总", store.contacts.first { it.id == uid }.remark)
        assertEquals("林总", store.friendRemarksByUserId[uid])
        assertEquals("林总", store.remarkForUser(uid))
    }

    @Test
    fun filteredRoomsMatchesContactRemarkOriginalNicknameAndRoomId() {
        val store = createSeededStore()
        val uid = 104857601L
        val gid = -98241021L
        store.seedStateForTest(
            rooms = listOf(
                Room(roomId = uid, roomName = "真实昵称", utime = 200L),
                Room(roomId = gid, roomName = "原群名称", utime = 100L),
            ),
            contacts = listOf(
                ContactItem(id = uid, name = "好友备注名", remark = "好友备注名", signature = "昵称: 真实昵称"),
                ContactItem(id = gid, name = "常用群备注", remark = "常用群备注", isGroup = true),
            ),
        )

        store.updateRoomQuery("好友备注")
        assertEquals(listOf(uid), store.filteredRooms().map { it.roomId })

        store.updateRoomQuery("真实昵称")
        assertEquals(listOf(uid), store.filteredRooms().map { it.roomId })

        store.updateRoomQuery("常用群备注")
        assertEquals(listOf(gid), store.filteredRooms().map { it.roomId })

        store.updateRoomQuery("98241021")
        assertEquals(listOf(gid), store.filteredRooms().map { it.roomId })
    }

    @Test
    fun buildsAndMergesUserProfileWithPriorityOrder() {
        val store = createSeededStore()
        val groupId = -98241021L
        val uid = 104857601L
        val selfUin = 296112343L

        store.seedStateForTest(
            contacts = listOf(
                ContactItem(
                    id = uid,
                    name = "好友备注林澈",
                    remark = "好友备注林澈",
                    signature = "昵称: 真实昵称",
                    online = true,
                ),
            ),
            groupMembersByRoom = mapOf(
                groupId to listOf(
                    GroupMember(
                        userId = uid,
                        nickname = "真实昵称",
                        card = "群名片林澈",
                        role = "admin",
                        title = "开发组",
                        sex = "male",
                        age = 24,
                        area = "上海",
                        level = "18",
                        joinTime = 1_700_000_000_000L,
                        lastSentTime = 1_795_748_200_000L,
                        shutupTime = 0L,
                    ),
                ),
            ),
            selfProfile = SelfProfile(
                uin = selfUin,
                nickname = "7yunluo",
                signature = "我的个性签名",
            ),
        )

        val initial = store.buildInitialUserProfile(
            UserProfileTarget(
                userId = uid,
                nameHint = "群名片林澈",
                sourceGroupId = groupId,
            ),
        )
        assertEquals("好友备注林澈", initial.primaryName)
        assertEquals("真实昵称", initial.nickname)
        assertEquals("群名片林澈", initial.card)
        assertEquals("admin", initial.role)
        assertEquals("开发组", initial.title)
        assertEquals("18", initial.level)
        assertEquals("Icalingua++ 移动端开发群", initial.sourceGroupName)
        assertTrue(initial.isFriend)
        assertFalse(initial.isSelf)

        val merged = mergeUserProfile(
            base = initial.copy(remark = "", sex = "unknown", area = "unknown", level = "1"),
            friend = UserProfile(
                userId = uid,
                nickname = "远端昵称",
                remark = "远端备注",
                sex = "unknown",
                birthday = "2002年7月22日",
                area = "unknown",
                signature = "远端签名",
                online = false,
                isFriend = true,
            ),
            member = GroupMember(
                userId = uid,
                nickname = "远端昵称",
                card = "新群名片",
                role = "owner",
                level = "25",
                shutupTime = 9_999_999_999_999L,
            ),
            self = null,
        )
        assertEquals("远端备注", merged.primaryName)
        assertEquals("新群名片", merged.card)
        assertEquals("owner", merged.role)
        assertEquals("25", merged.level)
        assertEquals("2002年7月22日", merged.birthday)
        assertEquals("", merged.sex)
        assertEquals("", merged.cleanArea)
        assertEquals("远端签名", merged.signature)
        assertEquals(false, merged.online)
        assertTrue(merged.isMutedInGroup(nowMs = 1_000L))

        val clearedLevel = mergeUserProfile(
            base = initial.copy(level = "1"),
            friend = null,
            member = GroupMember(
                userId = uid,
                nickname = "真实昵称",
                level = "",
            ),
            self = null,
        )
        assertEquals("", clearedLevel.level)

        val selfInitial = store.buildInitialUserProfile(
            UserProfileTarget(userId = selfUin, nameHint = "我"),
        )
        assertTrue(selfInitial.isSelf)
        assertEquals("我的个性签名", selfInitial.signature)
        assertEquals("7yunluo", selfInitial.primaryName)
    }

    @Test
    fun notifyUnreadSessionCountExcludesMutedAndFormatsBadge() {
        val store = createSeededStore()
        val groupRoomId = -98241021L // NOTIFY, unreadCount = 4
        val unreadGroupId = -77319044L // NOTIFY, unreadCount = 12
        val dmRoomId = 104857601L // NOTIFY, unreadCount = 1
        // Seeded data also has assistantGroupId (-44910283L, GROUP_ASSISTANT, unreadCount = 3)
        // which is muted and must not be counted.
        assertEquals(3, store.notifyUnreadSessionCount())

        // Muting an unread room (RECEIVE_NO_NOTIFY / GROUP_ASSISTANT / BLOCK) excludes it
        store.setRoomNotifyMode(unreadGroupId, RoomNotifyMode.RECEIVE_NO_NOTIFY)
        assertEquals(2, store.notifyUnreadSessionCount())

        store.setRoomNotifyMode(unreadGroupId, RoomNotifyMode.GROUP_ASSISTANT)
        assertEquals(2, store.notifyUnreadSessionCount())

        store.setRoomNotifyMode(unreadGroupId, RoomNotifyMode.BLOCK)
        assertEquals(2, store.notifyUnreadSessionCount())

        // Restoring to NOTIFY brings it back
        store.setRoomNotifyMode(unreadGroupId, RoomNotifyMode.NOTIFY)
        assertEquals(3, store.notifyUnreadSessionCount())

        // Marking a bright-badge room as read decrements the session count by 1
        store.openRoom(dmRoomId)
        assertEquals(2, store.notifyUnreadSessionCount())
        store.openRoom(groupRoomId)
        assertEquals(1, store.notifyUnreadSessionCount())

        assertNull(formatNavUnreadBadge(0))
        assertNull(formatNavUnreadBadge(-1))
        assertEquals("1", formatNavUnreadBadge(1))
        assertEquals("99", formatNavUnreadBadge(99))
        assertEquals("99+", formatNavUnreadBadge(100))
    }

    @Test
    fun includeMutedInUnreadControlsUnreadTabFirstRoomAndBadgesInBothModes() {
        val store = AppStore()
        val notifyGroup = Room(
            roomId = -201L,
            roomName = "正常群",
            unreadCount = 2,
            priority = 4,
            notifyMode = RoomNotifyMode.NOTIFY,
            utime = 3000L,
        )
        val mutedGroup = Room(
            roomId = -202L,
            roomName = "免打扰群",
            unreadCount = 5,
            priority = 2,
            notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
            utime = 6000L,
        )
        val mutedAtMeGroup = Room(
            roomId = -203L,
            roomName = "免打扰被@群",
            unreadCount = 1,
            priority = 2,
            notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
            mention = MentionType.ME,
            utime = 4000L,
        )
        val mutedAtAllGroup = Room(
            roomId = -204L,
            roomName = "免打扰@全体群",
            unreadCount = 3,
            priority = 2,
            notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
            mention = MentionType.ALL,
            utime = 5000L,
        )
        val blockedGroup = Room(
            roomId = -205L,
            roomName = "屏蔽群",
            unreadCount = 7,
            priority = 4,
            notifyMode = RoomNotifyMode.BLOCK,
            mention = MentionType.ME,
            utime = 7000L,
        )
        val assistantMuted = Room(
            roomId = -206L,
            roomName = "助手群",
            unreadCount = 4,
            priority = 2,
            notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
            utime = 2000L,
        )
        store.seedStateForTest(
            rooms = listOf(notifyGroup, mutedGroup, mutedAtMeGroup, mutedAtAllGroup, blockedGroup, assistantMuted),
        )
        store.setNotificationMode(NotificationMode.QQ_NATIVE)
        store.selectFilter("未读")

        // QQ 原生模式 + 默认不统计免打扰：排除 mutedAtAllGroup，仅保留 @我
        store.setDisableAtAll(false)
        assertEquals(3, store.totalUnreadCount()) // 2 + 1
        assertEquals(2, store.notifyUnreadSessionCount())
        assertEquals(listOf(-203L, -201L), store.filteredRooms().map { it.roomId })
        assertEquals(-203L, store.firstFilteredRoomId())

        store.setDisableAtAll(true)
        assertEquals(3, store.totalUnreadCount()) // 2 + 1
        assertEquals(2, store.notifyUnreadSessionCount())
        assertEquals(listOf(-203L, -201L), store.filteredRooms().map { it.roomId })
        assertEquals(-203L, store.firstFilteredRoomId())

        // 开启统计免打扰：含免打扰与助手群，仍排除屏蔽群
        store.setIncludeMutedInUnread(true)
        assertEquals(15, store.totalUnreadCount()) // 2 + 5 + 1 + 3 + 4
        assertEquals(5, store.notifyUnreadSessionCount())
        assertEquals(listOf(-202L, -204L, -203L, -201L), store.filteredRooms().map { it.roomId })
        assertEquals(-202L, store.firstFilteredRoomId())

        // 优先级模式（阈值 3）：排除 mutedAtAllGroup(p=2,@all)
        store.setNotificationMode(NotificationMode.PRIORITY)
        store.setNotifyPriority(3)
        store.setDisableAtAll(false)
        store.setIncludeMutedInUnread(false)
        assertEquals(10, store.totalUnreadCount()) // 7 + 1 + 2
        assertEquals(3, store.notifyUnreadSessionCount())
        assertEquals(listOf(-205L, -203L, -201L), store.filteredRooms().map { it.roomId })
        assertEquals(-205L, store.firstFilteredRoomId())

        // 阈值调到 5：仅保留带 @我 的会话
        store.setNotifyPriority(5)
        assertEquals(8, store.totalUnreadCount()) // 7 + 1
        assertEquals(2, store.notifyUnreadSessionCount())
        assertEquals(listOf(-205L, -203L), store.filteredRooms().map { it.roomId })
        assertEquals(-205L, store.firstFilteredRoomId())

        // 开启统计免打扰：包含所有会话
        store.setIncludeMutedInUnread(true)
        assertEquals(22, store.totalUnreadCount())
        assertEquals(6, store.notifyUnreadSessionCount())
        assertEquals(listOf(-205L, -202L, -204L, -203L, -201L, -206L), store.filteredRooms().map { it.roomId })
        assertEquals(-205L, store.firstFilteredRoomId())
    }

    @Test
    fun privateChatFilterReturnsOnlyPrivateRoomsAndIgnoresSameNamedCustomGroup() {
        val store = AppStore()
        val pinnedGroup = Room(roomId = -1001L, roomName = "置顶群", index = 1, utime = 9000L)
        val regularGroup = Room(roomId = -1002L, roomName = "普通群", utime = 8000L)
        val assistantGroup = Room(
            roomId = -1003L,
            roomName = "助手群",
            notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
            utime = 7000L,
        )
        val pinnedPrivate = Room(roomId = 2001L, roomName = "置顶私聊", index = 1, utime = 2000L)
        val regularPrivate = Room(roomId = 2002L, roomName = "普通私聊", utime = 3000L)
        store.seedStateForTest(
            rooms = listOf(pinnedGroup, regularGroup, assistantGroup, pinnedPrivate, regularPrivate),
            chatGroups = listOf(
                ChatGroup(name = "私聊", index = 0, rooms = listOf(-1001L, -1002L)),
            ),
        )

        store.selectFilter("私聊")
        val filtered = store.filteredRooms()
        assertEquals(listOf(2001L, 2002L), filtered.map { it.roomId })
        assertTrue(filtered.none { it.isGroup })
        assertEquals(2001L, store.firstFilteredRoomId())
    }

    @Test
    fun toggleReactionRejectsPrivateChatMessagesWithoutMutatingState() = runBlocking {
        val store = AppStore()
        val dmRoomId = 1437933815L
        val msgId = "dm-msg-1"
        var remoteCalled = false
        store.messageReactionSender = { _, _, _, _, _ ->
            remoteCalled = true
            Result.success(Unit)
        }
        store.applySetMessages(
            dmRoomId,
            listOf(
                Message(
                    id = msgId,
                    roomId = dmRoomId,
                    senderId = dmRoomId,
                    username = "北原李依",
                    content = "/续标识",
                    timestamp = "15:40",
                    time = 1000L,
                    sendStatus = SendStatus.SENT,
                ),
            ),
        )

        val toastDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(2_000L) { store.toastEvents.first() }
        }
        store.toggleReaction(dmRoomId, msgId, ReactionChoice("424", 1))

        assertEquals("仅群聊消息支持表情回应", toastDeferred.await())
        assertFalse(remoteCalled)
        assertTrue(store.messagesFor(dmRoomId).first { it.id == msgId }.reactions.isEmpty())
        assertTrue(store.prefsState.recentReactionKeys.isEmpty())
    }

    @Test
    fun toggleReactionRollsBackOptimisticAddAndRemoveOnRemoteFailure() = runBlocking {
        val store = AppStore()
        val groupRoomId = -1101652058L
        val msgId = "group-msg-1"
        val existingReaction = MessageReaction(id = "76", type = 1, emoji = "👍", count = 2, isClicked = true)
        store.applySetMessages(
            groupRoomId,
            listOf(
                Message(
                    id = msgId,
                    roomId = groupRoomId,
                    senderId = 100L,
                    username = "Alice",
                    content = "hello",
                    timestamp = "15:40",
                    time = 1000L,
                    reactions = listOf(existingReaction),
                    sendStatus = SendStatus.SENT,
                ),
            ),
        )

        store.messageReactionSender = { _, _, _, _, _ ->
            Result.failure(IllegalStateException("无法定位群消息"))
        }

        val addToast = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(2_000L) { store.toastEvents.first() }
        }
        store.toggleReaction(groupRoomId, msgId, ReactionChoice("424", 1))
        assertEquals("无法定位群消息", addToast.await())
        val afterFailedAdd = store.messagesFor(groupRoomId).first { it.id == msgId }.reactions
        assertEquals(listOf(existingReaction), afterFailedAdd)
        assertTrue(store.prefsState.recentReactionKeys.isEmpty())

        val removeToast = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(2_000L) { store.toastEvents.first() }
        }
        store.toggleReaction(groupRoomId, msgId, existingReaction)
        assertEquals("无法定位群消息", removeToast.await())
        val afterFailedRemove = store.messagesFor(groupRoomId).first { it.id == msgId }.reactions
        assertEquals(listOf(existingReaction), afterFailedRemove)
    }

    @Test
    fun toggleReactionFailureDoesNotClobberNewerServerRenewMessage() = runBlocking {
        val store = AppStore()
        val groupRoomId = -1101652058L
        val msgId = "group-msg-2"
        store.applySetMessages(
            groupRoomId,
            listOf(
                Message(
                    id = msgId,
                    roomId = groupRoomId,
                    senderId = 100L,
                    username = "Alice",
                    content = "hello",
                    timestamp = "15:40",
                    time = 1000L,
                    sendStatus = SendStatus.SENT,
                ),
            ),
        )

        val requestStarted = CompletableDeferred<Unit>()
        val finishRequest = CompletableDeferred<Result<Unit>>()
        store.messageReactionSender = { _, _, _, _, _ ->
            requestStarted.complete(Unit)
            finishRequest.await()
        }

        val toastDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(2_000L) { store.toastEvents.first() }
        }
        store.toggleReaction(groupRoomId, msgId, ReactionChoice("424", 1))
        withTimeout(2_000L) { requestStarted.await() }

        val renewPayload = JSONObject().put(
            "emoji_reactions",
            JSONArray().put(
                JSONObject()
                    .put("id", "424")
                    .put("type", 1)
                    .put("count", 3)
                    .put("is_clicked", true),
            ),
        )
        store.applyRenewMessage(groupRoomId, msgId, renewPayload)

        finishRequest.complete(Result.failure(IllegalStateException("操作超时")))
        assertEquals("操作超时", toastDeferred.await())

        val finalReactions = store.messagesFor(groupRoomId).first { it.id == msgId }.reactions
        assertEquals(
            listOf(
                MessageReaction(
                    id = "424",
                    type = 1,
                    emoji = ReactionChoice("424", 1).displayText,
                    count = 3,
                    isClicked = true,
                ),
            ),
            finalReactions,
        )
    }

    @Test
    fun reconcilesAndDedupesTimeDriftedOutgoingPrivateMessages() {
        fun encodePrivateId(peerId: Long, seq: Long, random: Long, time: Long, isSelf: Boolean = true): String {
            val buf = java.nio.ByteBuffer.allocate(17)
            buf.putInt(peerId.toInt())
            buf.putInt(seq.toInt())
            buf.putInt(random.toInt())
            buf.putInt(time.toInt())
            buf.put(if (isSelf) 1.toByte() else 0.toByte())
            return java.util.Base64.getEncoder().encodeToString(buf.array())
        }

        val store = AppStore()
        val roomId = 1437933815L
        val t0 = 1795958282L
        val syncId = encodePrivateId(roomId, 9897L, 600911420L, t0)
        val echoId = encodePrivateId(roomId, 9897L, 600911420L, t0 + 1L)

        val echoMsg = Message(
            id = echoId,
            roomId = roomId,
            senderId = 762300446L,
            username = "You",
            content = "额度锐减中...",
            timestamp = "21:18:03",
            time = (t0 + 1L) * 1000L,
            isSelf = true,
        )
        val syncMsg = Message(
            id = syncId,
            roomId = roomId,
            senderId = 762300446L,
            username = "北原七七",
            content = "额度锐减中...",
            timestamp = "21:18:02",
            time = t0 * 1000L,
            isSelf = true,
        )

        val reconciled = store.reconcileIncomingMessage(roomId, listOf(echoMsg), syncMsg)
        assertEquals(listOf(syncId), reconciled.map { it.id })

        val merged = store.mergeFetchedInitialMessages(roomId, emptyList(), listOf(syncMsg, echoMsg))
        assertEquals(listOf(syncId), merged.map { it.id })

        store.applySetMessages(roomId, listOf(echoMsg))
        store.applyRenewMessage(roomId, syncId, JSONObject().put("deleted", true))
        assertTrue(store.messagesFor(roomId).single().deleted)
    }

    @Test
    fun sendMessageReturningPendingIdMatchesOptimisticMessage() {
        val store = createSeededStore()
        val roomId = -98241021L
        store.openRoom(roomId)

        assertNull(store.sendMessageReturningPendingId(roomId, "   "))

        val pendingId = store.sendMessageReturningPendingId(roomId, "动画测试")
        assertTrue(pendingId != null && pendingId.startsWith("pending-"))
        val last = store.messagesFor(roomId).last()
        assertEquals(pendingId, last.id)
        assertEquals(pendingId, store.stableMessageKey(last))
    }

    @Test
    fun stableMessageKeyKeepsPendingKeyAfterServerEcho() {
        val store = createSeededStore()
        val roomId = -98241021L
        val pending = Message(
            id = "pending-3001",
            roomId = roomId,
            senderId = 1000L,
            username = "我",
            content = "你好",
            timestamp = "14:41",
            time = 1700000001000L,
            isSelf = true,
            sendStatus = SendStatus.SENDING,
        )
        val echo = pending.copy(
            id = "srv-msg-stable",
            timestamp = "14:41:02",
            time = 1700000002000L,
            sendStatus = SendStatus.SENT,
        )
        assertEquals("pending-3001", store.stableMessageKey(pending))
        assertEquals("srv-msg-stable", store.stableMessageKey(echo))

        val reconciled = store.reconcileIncomingMessage(roomId, listOf(pending), echo)
        assertEquals(listOf("srv-msg-stable"), reconciled.map { it.id })
        assertEquals("pending-3001", store.stableMessageKey(reconciled.single()))
    }

    @Test
    fun removeMessagesDeletesNormalRecalledSystemMessagesAndUpdatesLastMessage() {
        val store = createSeededStore()
        val roomId = -98241021L
        store.openRoom(roomId)
        val baseMsgs = store.messagesFor(roomId)
        assertTrue(baseMsgs.isNotEmpty())

        val sysMsg = Message(
            id = "sys-rm-1",
            roomId = roomId,
            senderId = 0L,
            username = "",
            content = "系统通知",
            timestamp = "15:00",
            time = 1800000001000L,
            system = true,
        )
        val recalledMsg = Message(
            id = "rec-rm-2",
            roomId = roomId,
            senderId = 1002L,
            username = "测试成员",
            content = "撤回内容",
            timestamp = "15:01",
            time = 1800000002000L,
            deleted = true,
            recallInfo = "测试成员撤回了一条消息",
        )
        val keepMsg = Message(
            id = "keep-msg-3",
            roomId = roomId,
            senderId = 1003L,
            username = "保留者",
            content = "保留的消息",
            timestamp = "15:02",
            time = 1800000003000L,
        )
        val latestMsg = Message(
            id = "latest-rm-4",
            roomId = roomId,
            senderId = 1004L,
            username = "最新发言者",
            content = "即将删除的最新消息",
            timestamp = "15:03",
            time = 1800000004000L,
        )
        store.applySetMessages(roomId, baseMsgs + listOf(sysMsg, recalledMsg, keepMsg, latestMsg))

        store.removeMessages(roomId, listOf(sysMsg.id, recalledMsg.id, latestMsg.id))
        val afterRemove = store.messagesFor(roomId)
        assertTrue(afterRemove.none { it.id in setOf(sysMsg.id, recalledMsg.id, latestMsg.id) })
        assertTrue(afterRemove.any { it.id == keepMsg.id })

        val updatedRoom = store.rooms.first { it.roomId == roomId }
        assertEquals("保留的消息", updatedRoom.lastMessage.content)
        assertEquals("保留者", updatedRoom.lastMessage.username)

        store.applyRemoveMessages(roomId, listOf(keepMsg.id))
        assertTrue(store.messagesFor(roomId).none { it.id == keepMsg.id })
    }

    @Test
    fun onRemoveMessagesUsesRegisteredInterceptorAndDefersRemovalUntilCommit() {
        val store = createSeededStore()
        val roomId = -98241021L
        store.openRoom(roomId)
        val initialMsgs = store.messagesFor(roomId)
        val target = initialMsgs.last()
        val expectedPrevContent = initialMsgs[initialMsgs.lastIndex - 1].content

        var interceptedIds: List<String>? = null
        var pendingCommit: (() -> Unit)? = null
        val unregister = store.registerMessageRemovalInterceptor(roomId) { _, ids, onCommit ->
            interceptedIds = ids
            pendingCommit = onCommit
            true
        }

        store.requestAnimatedRemoveMessages(roomId, listOf(target.id)) {
            store.applyRemoveMessages(roomId, listOf(target.id))
        }
        assertEquals(listOf(target.id), interceptedIds)
        assertTrue(store.messagesFor(roomId).any { it.id == target.id })

        pendingCommit!!.invoke()
        assertTrue(store.messagesFor(roomId).none { it.id == target.id })
        assertEquals(expectedPrevContent, store.rooms.first { it.roomId == roomId }.lastMessage.content)

        // Replacement notice stays deferred until commit, then replaces atomically with in-memory re-edit
        val ownLatest = Message(
            id = "own-replace-1",
            roomId = roomId,
            senderId = 296112343L,
            username = "7yunluo",
            content = "将被灰条替换",
            timestamp = "15:05",
            time = 1_800_000_005_000L,
            isSelf = true,
        )
        val replacement = Message(
            id = "recall-$roomId-abcdef0123456789",
            roomId = roomId,
            senderId = 296112343L,
            username = "",
            content = "你撤回了一条消息",
            timestamp = "15:05",
            time = 1_800_000_005_000L,
            system = true,
        )
        store.applySetMessages(roomId, store.messagesFor(roomId) + ownLatest)
        store.requestAnimatedRemoveMessages(roomId, listOf(ownLatest.id)) {
            store.applyRemoveMessages(roomId, listOf(ownLatest.id), replacement)
        }
        assertTrue(store.messagesFor(roomId).any { it.id == ownLatest.id })
        assertTrue(store.messagesFor(roomId).none { it.id == replacement.id })
        pendingCommit!!.invoke()
        assertTrue(store.messagesFor(roomId).none { it.id == ownLatest.id })
        assertTrue(store.messagesFor(roomId).any { it.id == replacement.id && it.system && !it.deleted })
        assertEquals("你撤回了一条消息", store.rooms.first { it.roomId == roomId }.lastMessage.content)
        assertEquals("将被灰条替换", store.reEditableRecalledMessageFor(replacement.id)?.content)

        // Manually deleting the recall pill prunes its in-memory re-edit target
        store.applyRemoveMessages(roomId, listOf(replacement.id))
        assertNull(store.reEditableRecalledMessageFor(replacement.id))

        // When interceptor returns false, removal commits immediately
        val secondTarget = store.messagesFor(roomId).last()
        unregister()
        var decliningCalls = 0
        val unregisterDeclining = store.registerMessageRemovalInterceptor(roomId) { _, _, _ ->
            decliningCalls++
            false
        }
        store.requestAnimatedRemoveMessages(roomId, listOf(secondTarget.id)) {
            store.applyRemoveMessages(roomId, listOf(secondTarget.id))
        }
        assertEquals(1, decliningCalls)
        assertTrue(store.messagesFor(roomId).none { it.id == secondTarget.id })

        // After unregistering, removal commits immediately
        unregisterDeclining()
        val thirdTarget = store.messagesFor(roomId).last()
        store.requestAnimatedRemoveMessages(roomId, listOf(thirdTarget.id)) {
            store.applyRemoveMessages(roomId, listOf(thirdTarget.id))
        }
        assertTrue(store.messagesFor(roomId).none { it.id == thirdTarget.id })
    }

    @Test
    fun connectedSelfRecallWaitsForBridgeAndOldBridgeFallbackAutoRemovesWithoutDeletedFlash() {
        val store = createSeededStore()
        val roomId = -98241021L
        val selfUin = 296112343L
        val ownMsg1 = Message(
            id = "self-srv-1",
            roomId = roomId,
            senderId = selfUin,
            username = "7yunluo",
            content = "发错了1",
            timestamp = "15:10",
            time = 1_800_000_010_000L,
            isSelf = true,
        )
        val ownMsg2 = Message(
            id = "self-srv-2",
            roomId = roomId,
            senderId = selfUin,
            username = "7yunluo",
            content = "",
            timestamp = "15:11",
            time = 1_800_000_011_000L,
            isSelf = true,
            files = listOf(MessageFile(type = "image/png", url = "https://example.com/p.png")),
        )
        store.applySetMessages(roomId, store.messagesFor(roomId) + listOf(ownMsg1, ownMsg2))
        store.bridgeConnectedOverrideForTest = true

        val commits = mutableListOf<() -> Unit>()
        val observedDeletedFlags = mutableListOf<Boolean>()
        val observedReplacements = mutableListOf<Message?>()
        val unregister = store.registerMessageRemovalInterceptor(roomId) { _, ids, replacementMessage, onCommit ->
            ids.forEach { id ->
                store.messagesFor(roomId).firstOrNull { it.id == id }?.let {
                    observedDeletedFlags.add(it.deleted)
                }
            }
            observedReplacements.add(replacementMessage)
            commits.add(onCommit)
            true
        }

        // Connected self-recall waits for Bridge confirmation
        store.recallMessage(roomId, ownMsg1.id)
        val stillPresent1 = store.messagesFor(roomId).firstOrNull { it.id == ownMsg1.id }
        assertNotNull(stillPresent1)
        assertFalse(stillPresent1!!.deleted)

        // Old-Bridge fallback via deleteMessage intercepts without flashing deleted=true
        store.applyDeleteMessage(ownMsg1.id)
        assertEquals(1, commits.size)
        assertEquals(listOf(false), observedDeletedFlags)
        assertNotNull(observedReplacements[0])
        assertEquals("你撤回了一条消息", observedReplacements[0]!!.content)
        assertTrue(observedReplacements[0]!!.system)
        val beforeCommit1 = store.messagesFor(roomId).first { it.id == ownMsg1.id }
        assertFalse(beforeCommit1.deleted)
        commits.removeAt(0).invoke()
        assertTrue(store.messagesFor(roomId).none { it.id == ownMsg1.id })
        val notice1 = store.messagesFor(roomId).first { it.system && it.id.startsWith("recall-") && it.time == ownMsg1.time }
        assertEquals("你撤回了一条消息", notice1.content)
        assertEquals("发错了1", store.reEditableRecalledMessageFor(notice1.id)?.content)

        // Old-Bridge fallback via renewMessage for image-only own message replaces with clean pill & no re-edit
        store.applyRenewMessage(
            roomId,
            ownMsg2.id,
            JSONObject()
                .put("deleted", true)
                .put("recallInfo", """{"time":1795771441354,"operator_id":"我自己($selfUin)"}"""),
        )
        assertEquals(1, commits.size)
        assertEquals(listOf(false, false), observedDeletedFlags)
        assertNotNull(observedReplacements[1])
        assertEquals("你撤回了一条消息", observedReplacements[1]!!.content)
        assertTrue(observedReplacements[1]!!.system)
        val beforeCommit2 = store.messagesFor(roomId).first { it.id == ownMsg2.id }
        assertFalse(beforeCommit2.deleted)
        commits.removeAt(0).invoke()
        assertTrue(store.messagesFor(roomId).none { it.id == ownMsg2.id })
        val notice2 = store.messagesFor(roomId).first { it.system && it.id.startsWith("recall-") && it.time == ownMsg2.time }
        assertEquals("你撤回了一条消息", notice2.content)
        assertTrue(notice2.files.isEmpty())
        assertNull(store.reEditableRecalledMessageFor(notice2.id))

        unregister()
        store.bridgeConnectedOverrideForTest = null
    }

    @Test
    fun adminRecallingOwnMessagePreservesRecordWhileSelfRecallingOthersAutoRemoves() {
        val store = createSeededStore()
        val roomId = -98241021L
        val selfUin = 296112343L
        val ownMsg = Message(
            id = "own-admin-recalled",
            roomId = roomId,
            senderId = selfUin,
            username = "7yunluo",
            content = "被管理员撤回的自发消息",
            timestamp = "15:20",
            time = 1_800_000_020_000L,
            isSelf = true,
        )
        val peerMsg1 = Message(
            id = "peer-self-recalled-1",
            roomId = roomId,
            senderId = 104857601L,
            username = "林澈",
            content = "我撤回的他人消息1",
            timestamp = "15:21",
            time = 1_800_000_021_000L,
            isSelf = false,
        )
        val peerMsg2 = Message(
            id = "peer-self-recalled-2",
            roomId = roomId,
            senderId = 104857601L,
            username = "林澈",
            content = "我撤回的他人消息2",
            timestamp = "15:22",
            time = 1_800_000_022_000L,
            isSelf = false,
        )
        val peerMsg3 = Message(
            id = "peer-self-recalled-3",
            roomId = roomId,
            senderId = 104857601L,
            username = "林澈",
            content = "我撤回的他人消息3",
            timestamp = "15:23",
            time = 1_800_000_023_000L,
            isSelf = false,
        )
        store.applySetMessages(roomId, store.messagesFor(roomId) + listOf(ownMsg, peerMsg1, peerMsg2, peerMsg3))

        // Admin recalling user's own message STILL preserves recall record
        val adminRecallInfo = """{"time":1795771441354,"operator_id":"管理员(999999)"}"""
        store.applyRenewMessage(
            roomId,
            ownMsg.id,
            JSONObject().put("deleted", true).put("recallInfo", adminRecallInfo),
        )
        val afterAdminRecall = store.messagesFor(roomId).first { it.id == ownMsg.id }
        assertTrue(afterAdminRecall.deleted)
        assertEquals(adminRecallInfo, afterAdminRecall.recallInfo)
        assertEquals("被管理员撤回的自发消息", afterAdminRecall.content)

        // Self recalling another member's message via cross-device renewMessage auto-removes without deleted flash
        val commits = mutableListOf<() -> Unit>()
        val unregister = store.registerMessageRemovalInterceptor(roomId) { _, _, onCommit ->
            commits.add(onCommit)
            true
        }
        val selfRecallInfo = """{"time":1795771441354,"operator_id":"我自己($selfUin)"}"""
        store.applyRenewMessage(
            roomId,
            peerMsg1.id,
            JSONObject().put("deleted", true).put("recallInfo", selfRecallInfo),
        )
        assertEquals(1, commits.size)
        assertFalse(store.messagesFor(roomId).first { it.id == peerMsg1.id }.deleted)
        commits.removeAt(0).invoke()
        assertTrue(store.messagesFor(roomId).none { it.id == peerMsg1.id })
        val peerNotice1 = store.messagesFor(roomId).first { it.system && it.time == peerMsg1.time }
        assertEquals("你撤回了 林澈 的一条消息", peerNotice1.content)
        assertNull(store.reEditableRecalledMessageFor(peerNotice1.id))

        // Connected self-recall of another member's message + Old-Bridge deleteMessage
        store.bridgeConnectedOverrideForTest = true
        store.recallMessage(roomId, peerMsg2.id)
        assertFalse(store.messagesFor(roomId).first { it.id == peerMsg2.id }.deleted)
        store.applyDeleteMessage(peerMsg2.id)
        assertEquals(1, commits.size)
        assertFalse(store.messagesFor(roomId).first { it.id == peerMsg2.id }.deleted)
        commits.removeAt(0).invoke()
        assertTrue(store.messagesFor(roomId).none { it.id == peerMsg2.id })
        val peerNotice2 = store.messagesFor(roomId).first { it.system && it.time == peerMsg2.time }
        assertEquals("你撤回了 林澈 的一条消息", peerNotice2.content)
        assertNull(store.reEditableRecalledMessageFor(peerNotice2.id))
        store.bridgeConnectedOverrideForTest = null
        unregister()

        // Offline recall of another member's message removes and leaves clean gray notice
        store.recallMessage(roomId, peerMsg3.id)
        assertTrue(store.messagesFor(roomId).none { it.id == peerMsg3.id })
        val peerNotice3 = store.messagesFor(roomId).first { it.system && it.time == peerMsg3.time }
        assertEquals("你撤回了 林澈 的一条消息", peerNotice3.content)
        assertNull(store.reEditableRecalledMessageFor(peerNotice3.id))
    }

    @Test
    fun applySetMessagesReconcilesStaleRoomPreviewAndMergesLargerWindow() {
        val store = AppStore()
        val roomId = 20001L
        val staleRoom = Room(
            roomId = roomId,
            roomName = "好友",
            utime = 1_700_000_000_000L,
            lastMessage = LastMessage(content = "断线前的旧消息", timestamp = "08:00", username = "好友", userId = roomId),
        )
        val existingHistory = (1..25).map { idx ->
            Message(
                id = "hist-$idx",
                roomId = roomId,
                senderId = roomId,
                username = "好友",
                content = "old-$idx",
                timestamp = "08:00",
                time = 1_699_999_000_000L + idx * 1_000L,
            )
        }
        store.seedStateForTest(
            rooms = listOf(staleRoom),
            messagesByRoom = mapOf(roomId to existingHistory),
        )

        val newerTail = listOf(
            Message(
                id = "new-1",
                roomId = roomId,
                senderId = roomId,
                username = "好友",
                content = "重连后同步的新消息",
                timestamp = "10:25:00",
                time = 1_700_008_700_000L,
            ),
        )
        store.applySetMessages(roomId, newerTail)

        val merged = store.messagesFor(roomId)
        assertEquals(26, merged.size)
        assertEquals("new-1", merged.last().id)

        val reconciledRoom = store.rooms.first { it.roomId == roomId }
        assertEquals(1_700_008_700_000L, reconciledRoom.utime)
        assertEquals("重连后同步的新消息", reconciledRoom.lastMessage.content)
        assertEquals("10:25", reconciledRoom.lastMessage.timestamp)
    }

    @Test
    fun historySyncAndRoomProgressStatesUpdateAndClearCleanly() {
        val store = AppStore()
        val roomId = -123456L

        store.applyHistorySyncProgress(
            HistorySyncProgress(
                active = true,
                phase = "scanning",
                reason = "reconnect",
                completedRooms = 0,
                totalRooms = 5,
                syncedMessages = 0,
            ),
        )
        assertNull(store.historySyncProgress)

        store.applyHistorySyncProgress(
            HistorySyncProgress(
                active = true,
                phase = "syncing",
                reason = "reconnect",
                completedRooms = 2,
                totalRooms = 5,
                syncedMessages = 14,
            ),
        )
        assertTrue(store.historySyncProgress?.active == true)
        assertEquals(2, store.historySyncProgress?.completedRooms)

        store.applyHistorySyncProgress(
            HistorySyncProgress(
                active = false,
                phase = "done",
                reason = "reconnect",
                completedRooms = 5,
                totalRooms = 5,
                syncedMessages = 20,
                updatedRooms = 3,
            ),
        )
        assertNull(store.historySyncProgress)

        store.applyRoomHistoryProgress(
            RoomHistoryFetchProgress(
                roomId = roomId,
                roomName = "群聊",
                active = true,
                phase = "fetching",
                fetchedCount = 0,
                scannedCount = 0,
                pages = 0,
            ),
        )
        assertFalse(roomId in store.fetchingCloudHistoryRoomIds)
        assertFalse(store.roomHistoryProgressByRoom.containsKey(roomId))

        store.applyRoomHistoryProgress(
            RoomHistoryFetchProgress(
                roomId = roomId,
                roomName = "群聊",
                active = true,
                phase = "fetching",
                fetchedCount = 12,
                scannedCount = 20,
                pages = 1,
            ),
        )
        assertTrue(roomId in store.fetchingCloudHistoryRoomIds)
        assertEquals(12, store.roomHistoryProgressByRoom[roomId]?.fetchedCount)

        store.applyRoomHistoryProgress(
            RoomHistoryFetchProgress(
                roomId = roomId,
                roomName = "群聊",
                active = false,
                phase = "done",
                fetchedCount = 12,
                scannedCount = 20,
                pages = 1,
            ),
        )
        assertFalse(roomId in store.fetchingCloudHistoryRoomIds)
        assertFalse(store.roomHistoryProgressByRoom.containsKey(roomId))
    }

    @Test
    fun stopHistorySyncAndRoomCloudHistoryTransitionAndClearCleanly() {
        val store = AppStore()
        val roomId = -654321L
        var batchStopCalls = 0
        var roomStopCalls = 0
        store.historySyncStopper = {
            batchStopCalls += 1
            true
        }
        store.roomHistoryStopper = { rid ->
            assertEquals(roomId, rid)
            roomStopCalls += 1
            true
        }

        store.applyHistorySyncProgress(
            HistorySyncProgress(
                active = true,
                phase = "syncing",
                reason = "manual",
                completedRooms = 1,
                totalRooms = 4,
                syncedMessages = 10,
            ),
        )
        assertTrue(store.historySyncProgress?.active == true)
        assertFalse(store.isStoppingHistorySync)

        store.stopHistorySync()
        assertEquals(1, batchStopCalls)
        assertTrue(store.isStoppingHistorySync)

        // Duplicate clicks while already stopping should be ignored.
        store.stopHistorySync()
        assertEquals(1, batchStopCalls)

        store.applyHistorySyncProgress(
            HistorySyncProgress(
                active = false,
                phase = "stopped",
                reason = "manual",
                completedRooms = 1,
                totalRooms = 4,
                syncedMessages = 10,
                updatedRooms = 1,
            ),
        )
        assertFalse(store.isStoppingHistorySync)
        assertNull(store.historySyncProgress)

        // Single-room cloud fetch cancel path.
        store.applyRoomHistoryProgress(
            RoomHistoryFetchProgress(
                roomId = roomId,
                roomName = "测试群",
                active = true,
                phase = "fetching",
                fetchedCount = 8,
                scannedCount = 20,
                pages = 1,
            ),
        )
        assertTrue(roomId in store.fetchingCloudHistoryRoomIds)
        assertFalse(roomId in store.stoppingCloudHistoryRoomIds)

        store.stopRoomCloudHistory(roomId)
        assertEquals(1, roomStopCalls)
        assertTrue(roomId in store.stoppingCloudHistoryRoomIds)

        // Duplicate stop click while stopping should be ignored.
        store.stopRoomCloudHistory(roomId)
        assertEquals(1, roomStopCalls)

        store.applyRoomHistoryProgress(
            RoomHistoryFetchProgress(
                roomId = roomId,
                roomName = "测试群",
                active = false,
                phase = "stopped",
                fetchedCount = 8,
                scannedCount = 20,
                pages = 1,
            ),
        )
        assertFalse(roomId in store.stoppingCloudHistoryRoomIds)
        assertFalse(roomId in store.fetchingCloudHistoryRoomIds)
        assertFalse(store.roomHistoryProgressByRoom.containsKey(roomId))

        // Disconnected/not-sent fallback clears local progress immediately.
        store.historySyncStopper = { false }
        store.applyHistorySyncProgress(
            HistorySyncProgress(
                active = true,
                phase = "syncing",
                reason = "reconnect",
                completedRooms = 2,
                totalRooms = 6,
                syncedMessages = 5,
            ),
        )
        store.stopHistorySync()
        assertFalse(store.isStoppingHistorySync)
        assertNull(store.historySyncProgress)
    }

    @Test
    fun sendVideoTasksRunsCompressedUploadWhenMainDispatcherIsAsynchronous() = runBlocking {
        val mainExecutor = Executors.newSingleThreadExecutor()
        val firstDispatch = AtomicBoolean(true)
        val tempFile = Files.createTempFile("hikaria-android-video-cmp-", ".mp4").toFile().apply {
            writeBytes(ByteArray(2048) { (it % 251).toByte() })
        }
        val store = AppStore(
            mainDispatcher = { block ->
                mainExecutor.execute {
                    if (firstDispatch.compareAndSet(true, false)) {
                        Thread.sleep(30L)
                    }
                    block()
                }
            },
        )
        try {
            val roomId = -98241021L
            val pendingId = "pending-video-cmp-1"
            val preparerCalled = CompletableDeferred<Boolean>()
            val uploadCalled = CompletableDeferred<Triple<String, Long, Boolean>>()
            val observedProgress = mutableListOf<Float>()

            store.videoTaskPreparer = { task, sendOriginal, onProgress ->
                onProgress("压缩中", 0.5f)
                preparerCalled.complete(sendOriginal)
                Result.success(
                    PreparedOutgoingVideo(
                        file = tempFile,
                        mimeType = "video/mp4",
                        fileName = task.displayName,
                        width = 720,
                        height = 1280,
                        durationMs = 3_000L,
                        posterFile = null,
                        wasCompressed = true,
                        cleanupTempFiles = emptyList(),
                    ),
                )
            }
            store.videoChunkSender = { _, fileName, file, _, asVideo, _, _, _, onProgress ->
                onProgress(0.5f)
                observedProgress += 0.5f
                onProgress(1.0f)
                observedProgress += 1.0f
                uploadCalled.complete(Triple(fileName, file.length(), asVideo))
                Result.success(Unit)
            }

            store.enqueueAndProcessVideoTasks(
                roomId = roomId,
                tasks = listOf(
                    AppStore.PendingVideoTask(
                        pendingId = pendingId,
                        uri = null,
                        uriString = tempFile.toURI().toString(),
                        displayName = tempFile.name,
                        mimeType = "video/mp4",
                        declaredSize = tempFile.length(),
                        width = 1080,
                        height = 1920,
                        durationMs = 3_000L,
                    ),
                ),
                sendOriginal = false,
            )

            assertFalse(withTimeout(5_000L) { preparerCalled.await() })
            val callArgs = withTimeout(5_000L) { uploadCalled.await() }
            assertEquals(tempFile.name, callArgs.first)
            assertEquals(tempFile.length(), callArgs.second)
            assertTrue(callArgs.third)
            assertEquals(listOf(0.5f, 1.0f), observedProgress)

            withTimeout(5_000L) {
                while (true) {
                    val state = CompletableDeferred<Pair<Boolean, SendStatus?>>()
                    mainExecutor.execute {
                        val msg = store.messagesFor(roomId).firstOrNull { it.id == pendingId }
                        state.complete(store.pendingVideoProgress.isEmpty() to msg?.sendStatus)
                    }
                    val (progressEmpty, status) = state.await()
                    if (progressEmpty && status != null) {
                        assertEquals(SendStatus.SENDING, status)
                        break
                    }
                    delay(20L)
                }
            }
        } finally {
            store.close()
            mainExecutor.shutdownNow()
            tempFile.delete()
        }
    }

    @Test
    fun sendVideoTasksRunsOriginalUploadWhenMainDispatcherIsAsynchronous() = runBlocking {
        val mainExecutor = Executors.newSingleThreadExecutor()
        val firstDispatch = AtomicBoolean(true)
        val tempFile = Files.createTempFile("hikaria-android-video-orig-", ".mp4").toFile().apply {
            writeBytes(ByteArray(2048) { (it % 239).toByte() })
        }
        val store = AppStore(
            mainDispatcher = { block ->
                mainExecutor.execute {
                    if (firstDispatch.compareAndSet(true, false)) {
                        Thread.sleep(30L)
                    }
                    block()
                }
            },
        )
        try {
            val roomId = -98241021L
            val pendingId = "pending-video-orig-1"
            val preparerCalled = CompletableDeferred<Boolean>()
            val uploadCalled = CompletableDeferred<Triple<String, Long, Boolean>>()

            store.videoTaskPreparer = { task, sendOriginal, onProgress ->
                onProgress("准备中", 1f)
                preparerCalled.complete(sendOriginal)
                Result.success(
                    PreparedOutgoingVideo(
                        file = tempFile,
                        mimeType = "video/mp4",
                        fileName = task.displayName,
                        width = 1080,
                        height = 1920,
                        durationMs = 3_000L,
                        posterFile = null,
                        wasCompressed = false,
                        cleanupTempFiles = emptyList(),
                    ),
                )
            }
            store.videoChunkSender = { _, fileName, file, _, asVideo, _, _, _, onProgress ->
                onProgress(1.0f)
                uploadCalled.complete(Triple(fileName, file.length(), asVideo))
                Result.success(Unit)
            }

            store.enqueueAndProcessVideoTasks(
                roomId = roomId,
                tasks = listOf(
                    AppStore.PendingVideoTask(
                        pendingId = pendingId,
                        uri = null,
                        uriString = tempFile.toURI().toString(),
                        displayName = tempFile.name,
                        mimeType = "video/mp4",
                        declaredSize = tempFile.length(),
                        width = 1080,
                        height = 1920,
                        durationMs = 3_000L,
                    ),
                ),
                sendOriginal = true,
            )

            assertTrue(withTimeout(5_000L) { preparerCalled.await() })
            val callArgs = withTimeout(5_000L) { uploadCalled.await() }
            assertEquals(tempFile.name, callArgs.first)
            assertEquals(tempFile.length(), callArgs.second)
            assertFalse(callArgs.third)

            withTimeout(5_000L) {
                while (true) {
                    val state = CompletableDeferred<Pair<Boolean, SendStatus?>>()
                    mainExecutor.execute {
                        val msg = store.messagesFor(roomId).firstOrNull { it.id == pendingId }
                        state.complete(store.pendingVideoProgress.isEmpty() to msg?.sendStatus)
                    }
                    val (progressEmpty, status) = state.await()
                    if (progressEmpty && status != null) {
                        assertEquals(SendStatus.SENDING, status)
                        break
                    }
                    delay(20L)
                }
            }
        } finally {
            store.close()
            mainExecutor.shutdownNow()
            tempFile.delete()
        }
    }

    @Test
    fun sendVideoTasksMarksPendingFailedWhenUnexpectedExceptionOccurs() = runBlocking {
        val mainExecutor = Executors.newSingleThreadExecutor()
        val firstDispatch = AtomicBoolean(true)
        val tempFile = Files.createTempFile("hikaria-android-video-crash-", ".mp4").toFile().apply {
            writeBytes(ByteArray(2048) { (it % 211).toByte() })
        }
        val store = AppStore(
            mainDispatcher = { block ->
                mainExecutor.execute {
                    if (firstDispatch.compareAndSet(true, false)) {
                        Thread.sleep(30L)
                    }
                    block()
                }
            },
        )
        try {
            val roomId = -98241021L
            val pendingId = "pending-video-crash-1"
            store.videoTaskPreparer = { task, _, _ ->
                Result.success(
                    PreparedOutgoingVideo(
                        file = tempFile,
                        mimeType = "video/mp4",
                        fileName = task.displayName,
                        width = 720,
                        height = 1280,
                        durationMs = 3_000L,
                        posterFile = null,
                        wasCompressed = true,
                        cleanupTempFiles = emptyList(),
                    ),
                )
            }
            store.videoChunkSender = { _, _, _, _, _, _, _, _, _ ->
                throw RuntimeException("simulated io crash")
            }

            store.enqueueAndProcessVideoTasks(
                roomId = roomId,
                tasks = listOf(
                    AppStore.PendingVideoTask(
                        pendingId = pendingId,
                        uri = null,
                        uriString = tempFile.toURI().toString(),
                        displayName = tempFile.name,
                        mimeType = "video/mp4",
                        declaredSize = tempFile.length(),
                        width = 1080,
                        height = 1920,
                        durationMs = 3_000L,
                    ),
                ),
                sendOriginal = false,
            )

            withTimeout(5_000L) {
                while (true) {
                    val state = CompletableDeferred<Pair<Boolean, SendStatus?>>()
                    mainExecutor.execute {
                        val msg = store.messagesFor(roomId).firstOrNull { it.id == pendingId }
                        state.complete(store.pendingVideoProgress.isEmpty() to msg?.sendStatus)
                    }
                    val (progressEmpty, status) = state.await()
                    if (progressEmpty && status == SendStatus.FAILED) {
                        break
                    }
                    delay(20L)
                }
            }
        } finally {
            store.close()
            mainExecutor.shutdownNow()
            tempFile.delete()
        }
    }

    @Test
    fun pendingMediaDoesNotFlyUpUnderClockSkewOrIncomingMessagesBeforeEchoSettles() {
        val store = createSeededStore()
        val roomId = -98241021L
        val existingMsgs = store.messagesFor(roomId)
        val latestServerTime = existingMsgs.maxOf { it.time }

        // Client wall clock 2 minutes behind server timestamps
        val skewedClientNow = latestServerTime - 120_000L
        val optimisticBase = store.nextOptimisticBaseTime(roomId, nowMs = skewedClientNow)
        assertTrue("Expected optimistic time > $latestServerTime, got $optimisticBase", optimisticBase > latestServerTime)

        // Even if a pending media bubble had an older local timestamp before initial fetch completed,
        // it must stay pinned at the bottom while SENDING and settle in-place once echoed.
        val pendingSticker = Message(
            id = "pending-skew-media-1",
            roomId = roomId,
            senderId = 296112343L,
            username = "我",
            content = "",
            timestamp = "10:50",
            time = skewedClientNow,
            isSelf = true,
            files = listOf(MessageFile(type = "image/png", url = "https://example.com/s.png", isFace = true)),
            sendStatus = SendStatus.SENDING,
        )

        val afterInitialMerge = store.mergeFetchedInitialMessages(
            roomId = roomId,
            existing = listOf(pendingSticker),
            fetched = existingMsgs,
        )
        assertEquals("pending-skew-media-1", afterInitialMerge.last().id)
        assertTrue(afterInitialMerge.last().time > latestServerTime)

        val peerIncomingWhileUploading = Message(
            id = "srv-peer-live-1",
            roomId = roomId,
            senderId = 888888L,
            username = "群友",
            content = "新消息插进来",
            timestamp = "10:53",
            time = latestServerTime + 5_000L,
            isSelf = false,
            sendStatus = SendStatus.SENT,
        )
        val duringUpload = store.reconcileIncomingMessage(
            roomId = roomId,
            existing = afterInitialMerge,
            message = peerIncomingWhileUploading,
            knownNotInExisting = true,
        )
        assertEquals("pending-skew-media-1", duringUpload.last().id)
        assertEquals("srv-peer-live-1", duringUpload[duringUpload.lastIndex - 1].id)

        val stickerEcho = Message(
            id = "srv-skew-media-echo-1",
            roomId = roomId,
            senderId = 296112343L,
            username = "我",
            content = "",
            timestamp = "10:53:02",
            time = latestServerTime + 7_000L,
            isSelf = true,
            files = listOf(MessageFile(type = "image/png", url = "https://gchat.qpic.cn/s.png", isFace = false)),
            sendStatus = SendStatus.SENT,
        )
        val afterEcho = store.reconcileIncomingMessage(
            roomId = roomId,
            existing = duringUpload,
            message = stickerEcho,
            knownNotInExisting = true,
        )
        assertEquals("srv-skew-media-echo-1", afterEcho.last().id)
        assertEquals("pending-skew-media-1", store.stableMessageKey(afterEcho.last()))
        assertTrue(afterEcho.none { it.id == "pending-skew-media-1" })
    }

    @Test
    fun mergeFetchedInitialMessagesDoesNotMatchOldSettledSelfMediaOrDoubleMatchSingleEcho() {
        val store = createSeededStore()
        val roomId = -98241021L
        val baseTime = 1_795_748_300_000L
        val oldSettledSelfImg = Message(
            id = "srv-old-self-img",
            roomId = roomId,
            senderId = 296112343L,
            username = "我",
            content = "",
            timestamp = "10:53",
            time = baseTime,
            isSelf = true,
            files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/old.jpg")),
            sendStatus = SendStatus.SENT,
        )
        val pendingImgA = Message(
            id = "pending-img-a",
            roomId = roomId,
            senderId = 296112343L,
            username = "我",
            content = "",
            timestamp = "10:53",
            time = baseTime + 5_000L,
            isSelf = true,
            files = listOf(MessageFile(type = "image/jpeg", url = "file:///a.jpg")),
            sendStatus = SendStatus.SENDING,
        )
        val pendingImgB = pendingImgA.copy(
            id = "pending-img-b",
            time = baseTime + 6_000L,
            files = listOf(MessageFile(type = "image/jpeg", url = "file:///b.jpg")),
        )

        val mergedWithOldOnly = store.mergeFetchedInitialMessages(
            roomId = roomId,
            existing = listOf(oldSettledSelfImg, pendingImgA, pendingImgB),
            fetched = listOf(oldSettledSelfImg),
        )
        assertTrue(mergedWithOldOnly.any { it.id == "pending-img-a" })
        assertTrue(mergedWithOldOnly.any { it.id == "pending-img-b" })

        val singleNewEcho = oldSettledSelfImg.copy(
            id = "srv-new-self-img-1",
            time = baseTime + 7_000L,
            files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/new1.jpg")),
        )
        val mergedWithOneEcho = store.mergeFetchedInitialMessages(
            roomId = roomId,
            existing = listOf(oldSettledSelfImg, pendingImgA, pendingImgB),
            fetched = listOf(oldSettledSelfImg, singleNewEcho),
        )
        val remainingPending = mergedWithOneEcho.filter { it.id.startsWith("pending-") }
        assertEquals(
            "One echo must consume at most one pending message, keeping the second",
            1,
            remainingPending.size,
        )
    }

    @Test
    fun applySetMessagesPreservesPendingMessagesAndRetryIgnoresNonFailed() {
        val store = createSeededStore()
        val roomId = -98241021L
        val baseTime = 1_795_748_400_000L
        val settled = Message(
            id = "srv-10",
            roomId = roomId,
            senderId = 104857601L,
            username = "林澈",
            content = "历史消息",
            timestamp = "10:55",
            time = baseTime,
        )
        val sendingPending = Message(
            id = "pending-still-uploading",
            roomId = roomId,
            senderId = 296112343L,
            username = "我",
            content = "发送中内容",
            timestamp = "10:55",
            time = baseTime + 1_000L,
            isSelf = true,
            sendStatus = SendStatus.SENDING,
        )
        val failedPending = Message(
            id = "pending-failed-one",
            roomId = roomId,
            senderId = 296112343L,
            username = "我",
            content = "失败内容",
            timestamp = "10:55",
            time = baseTime + 2_000L,
            isSelf = true,
            sendStatus = SendStatus.FAILED,
        )
        store.seedStateForTest(
            rooms = store.rooms,
            messagesByRoom = mapOf(roomId to listOf(settled, sendingPending, failedPending)),
            lastKnownAccount = OnlineAccountInfo(uin = 296112343L, nick = "7yunluo"),
        )

        store.applySetMessages(roomId, listOf(settled))
        val afterSet = store.messagesFor(roomId)
        assertTrue(afterSet.any { it.id == "pending-still-uploading" && it.sendStatus == SendStatus.SENDING })
        assertTrue(afterSet.any { it.id == "pending-failed-one" && it.sendStatus == SendStatus.FAILED })

        val countBeforeRetry = store.messagesFor(roomId).size
        store.retryPendingMessage(roomId, "pending-still-uploading")
        assertEquals(countBeforeRetry, store.messagesFor(roomId).size)
        assertEquals(SendStatus.SENDING, store.messagesFor(roomId).first { it.id == "pending-still-uploading" }.sendStatus)
    }

    @Test
    fun bridgeEndpointAddReplaceRemoveAndPrivateKeyPreserveStateCleanly() {
        val store = createSeededStore()
        try {
            assertEquals(listOf("http://127.0.0.1:6789"), store.prefsState.bridgeConfig.serverUrls)
            assertTrue(store.prefsState.bridgeConfig.autoSelectEndpoint)

            assertTrue(store.addBridgeEndpoint("http://").isFailure)
            assertTrue(store.addBridgeEndpoint("http://127.0.0.1:6789/").isFailure)

            val added = store.addBridgeEndpoint("https://bridge.example.com/").getOrThrow()
            assertEquals("https://bridge.example.com", added)
            assertEquals(
                listOf("http://127.0.0.1:6789", "https://bridge.example.com"),
                store.prefsState.bridgeConfig.serverUrls,
            )

            store.selectBridgeEndpoint("https://bridge.example.com")
            assertEquals("https://bridge.example.com", store.prefsState.bridgeConfig.pinnedServerUrl)

            val replaced = store.replaceBridgeEndpoint("https://bridge.example.com", "https://node2.example.com/").getOrThrow()
            assertEquals("https://node2.example.com", replaced)
            assertEquals("https://node2.example.com", store.prefsState.bridgeConfig.pinnedServerUrl)

            store.updateBridgePrivateKey("a".repeat(64), autoConnect = false)
            assertEquals("a".repeat(64), store.prefsState.bridgeConfig.privateKey)
            assertEquals(
                listOf("http://127.0.0.1:6789", "https://node2.example.com"),
                store.prefsState.bridgeConfig.serverUrls,
            )
            assertEquals("https://node2.example.com", store.prefsState.bridgeConfig.pinnedServerUrl)

            assertTrue(store.removeBridgeEndpoint("https://node2.example.com"))
            assertEquals(listOf("http://127.0.0.1:6789"), store.prefsState.bridgeConfig.serverUrls)
            assertTrue(store.prefsState.bridgeConfig.autoSelectEndpoint)
            assertFalse(store.removeBridgeEndpoint("http://127.0.0.1:6789"))
        } finally {
            store.close()
        }
    }

    @Test
    fun crossDeviceDraftSyncToggleRemoteUpdatesAndReplyRestorationWork() {
        val store = createSeededStore()
        try {
            val groupRoomId = -98241021L
            val dmRoomId = 104857601L
            assertTrue(store.prefsState.bridgeDraftSync)

            store.openRoom(groupRoomId)
            val revBefore = store.externalDraftRevisionFor(groupRoomId)

            // 远端推送包含文本、回复和 @ 提及的草稿 -> 同步到当前会话并恢复回复栏
            store.applyRemoteDraftUpdate(
                DraftSyncUpdateEvent(
                    revision = 2L,
                    record = ChatDraft(
                        roomId = groupRoomId,
                        text = "@林澈 等会开会",
                        replyTo = DraftReplyRef(
                            messageId = "msg-reply-1",
                            content = "几点开始",
                            senderId = dmRoomId,
                            username = "林澈",
                        ),
                        atMentions = listOf(AtMention(userId = dmRoomId, text = "@林澈")),
                        updatedAt = 2_000_000_000_000L,
                        deleted = false,
                    ),
                ),
            )
            assertEquals("@林澈 等会开会", store.draftFor(groupRoomId))
            assertEquals("msg-reply-1", store.replyingTo?.id)
            assertEquals(listOf(AtMention(userId = dmRoomId, text = "@林澈")), store.draftMentionsFor(groupRoomId))
            assertTrue(store.externalDraftRevisionFor(groupRoomId) > revBefore)

            // 切出再切回该会话应自动恢复回复草稿
            store.openRoom(dmRoomId)
            assertNull(store.replyingTo)
            store.openRoom(groupRoomId)
            assertEquals("msg-reply-1", store.replyingTo?.id)

            // 远端清空（例如另一设备已发送）-> 立即清除本地草稿与回复栏
            store.applyRemoteDraftUpdate(
                DraftSyncUpdateEvent(
                    revision = 3L,
                    record = ChatDraft(
                        roomId = groupRoomId,
                        text = "",
                        replyTo = null,
                        updatedAt = 2_000_000_005_000L,
                        deleted = true,
                    ),
                ),
            )
            assertEquals("", store.draftFor(groupRoomId))
            assertNull(store.draftRecordFor(groupRoomId))
            assertNull(store.replyingTo)

            // 关闭跨设备草稿同步开关后，忽略远端推送但保留本地草稿功能
            store.setBridgeDraftSyncEnabled(false)
            assertFalse(store.prefsState.bridgeDraftSync)
            store.updateDraft(dmRoomId, "仅本地草稿")
            store.applyRemoteDraftUpdate(
                DraftSyncUpdateEvent(
                    revision = 4L,
                    record = ChatDraft(
                        roomId = dmRoomId,
                        text = "不应覆盖的远端草稿",
                        updatedAt = 2_000_000_010_000L,
                        deleted = false,
                    ),
                ),
            )
            assertEquals("仅本地草稿", store.draftFor(dmRoomId))

            // 重新开启开关
            store.setBridgeDraftSyncEnabled(true)
            assertTrue(store.prefsState.bridgeDraftSync)
        } finally {
            store.close()
        }
    }

    @Test
    fun bridgeLoginDisconnectedErrorAndPrivateKeyNormalizationWork() {
        val store = createSeededStore()
        try {
            store.submitBridgeLogin(BridgeLoginForm(username = "12345678", password = ""))
            val setupState = store.activeLoginDialogState
            assertNotNull(setupState)
            assertFalse(setupState!!.isSubmitting)
            assertEquals("Bifröst 未连接，请先连接服务器", setupState.errorMessage)

            val extState = BridgeSessionState.NeedSetup(disableIdLogin = true)
            assertTrue(extState.disableIdLogin)
            assertFalse(BridgeSessionState.NeedSetup().disableIdLogin)

            store.submitBridgeLogin(BridgeLoginForm(username = "", password = ""))
            val afterEmpty = store.activeLoginDialogState
            assertNotNull(afterEmpty)
            assertFalse(afterEmpty!!.isSubmitting)
            assertEquals("Bifröst 未连接，请先连接服务器", afterEmpty.errorMessage)

            val rawKey = "  0X${"A".repeat(32)}\n${"b".repeat(32)}  "
            store.updateBridgePrivateKey(rawKey, autoConnect = false)
            assertEquals("a".repeat(32) + "b".repeat(32), store.prefsState.bridgeConfig.privateKey)
        } finally {
            store.close()
        }
    }

    @Test
    fun useHikariaMainTitleDefaultsFalseAndToggles() {
        val store = createSeededStore()
        try {
            assertFalse(store.prefsState.useHikariaMainTitle)
            store.setUseHikariaMainTitle(true)
            assertTrue(store.prefsState.useHikariaMainTitle)
            store.setUseHikariaMainTitle(false)
            assertFalse(store.prefsState.useHikariaMainTitle)
        } finally {
            store.close()
        }
    }

    private fun awaitCondition(timeoutMs: Long = 2_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(10L)
        }
        assertTrue("Condition was not met within ${timeoutMs}ms", predicate())
    }

    @Test
    fun liveAutoEndpointSwitchRespectsCooldownAndBypassesWhenUnreachable() = runBlocking {
        val wan = "https://wan.example.com"
        val lan = "http://192.168.1.10:6789"
        val key = "a".repeat(64)
        var nowMs = 1_000_000L
        val connectedUrls = java.util.concurrent.CopyOnWriteArrayList<String>()
        var currentResults = mapOf(
            wan to BridgePingResult(true, 10L, "ok"),
            lan to BridgePingResult(false, 0L, "timeout"),
        )
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.endpointClockMs = { nowMs }
            store.endpointMonitorForegroundIntervalMs = 60_000L
            store.endpointMonitorBackgroundIntervalMs = 60_000L
            store.endpointProbeOverride = { urls -> urls.associateWith { currentResults[it] ?: BridgePingResult(false, 0L, "miss") } }
            store.endpointConnectHandlerForTest = { url -> connectedUrls.add(url) }

            store.updateBridgeEndpoints(listOf(wan, lan), pinnedServerUrl = "", privateKey = key, autoConnect = true)
            awaitCondition { store.activeEndpoint == wan }
            store.bridgeConnectedOverrideForTest = true

            // Fast LAN appears -> passive re-evaluation switches immediately
            currentResults = mapOf(
                wan to BridgePingResult(true, 80L, "ok"),
                lan to BridgePingResult(true, 5L, "ok"),
            )
            assertTrue(store.reevaluateBridgeEndpoint(force = false, aggressive = false))
            assertEquals(lan, store.activeEndpoint)

            // Cooldown suppresses passive optimization switch back to faster WAN
            nowMs += 10_000L
            currentResults = mapOf(
                wan to BridgePingResult(true, 5L, "ok"),
                lan to BridgePingResult(true, 120L, "ok"),
            )
            assertFalse(store.reevaluateBridgeEndpoint(force = false, aggressive = false))
            assertEquals(lan, store.activeEndpoint)

            // Once current endpoint becomes unreachable, cooldown is bypassed immediately
            currentResults = mapOf(
                wan to BridgePingResult(true, 45L, "ok"),
                lan to BridgePingResult(false, 0L, "unreachable"),
            )
            assertTrue(store.reevaluateBridgeEndpoint(force = false, aggressive = false))
            assertEquals(wan, store.activeEndpoint)

            // After cooldown elapses, passive optimization switch works again
            nowMs += 65_000L
            currentResults = mapOf(
                wan to BridgePingResult(true, 90L, "ok"),
                lan to BridgePingResult(true, 5L, "ok"),
            )
            assertTrue(store.reevaluateBridgeEndpoint(force = false, aggressive = false))
            assertEquals(lan, store.activeEndpoint)
        } finally {
            store.close()
        }
    }

    @Test
    fun networkChangeTriggersLiveSwitchOrImmediateReconnectAndDeduplicatesSignatures() {
        val wan = "https://wan.example.com"
        val lan = "http://192.168.1.10:6789"
        val key = "b".repeat(64)
        val probeCalls = java.util.concurrent.atomic.AtomicInteger(0)
        var currentResults = mapOf(
            wan to BridgePingResult(true, 15L, "ok"),
            lan to BridgePingResult(false, 0L, "timeout"),
        )
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.endpointMonitorForegroundIntervalMs = 60_000L
            store.endpointMonitorBackgroundIntervalMs = 60_000L
            store.endpointProbeOverride = { urls ->
                probeCalls.incrementAndGet()
                urls.associateWith { currentResults[it] ?: BridgePingResult(false, 0L, "miss") }
            }
            store.endpointConnectHandlerForTest = {}

            store.updateBridgeEndpoints(listOf(wan, lan), pinnedServerUrl = "", privateKey = key, autoConnect = true)
            awaitCondition { store.activeEndpoint == wan }
            store.bridgeConnectedOverrideForTest = true
            val baselineProbes = probeCalls.get()

            // Initial signature registration does not trigger redundant probe
            store.onNetworkStateChanged(available = true, networkSignature = 101L)
            Thread.sleep(60L)
            assertEquals(baselineProbes, probeCalls.get())

            // Duplicate signature does not trigger probe
            store.onNetworkStateChanged(available = true, networkSignature = 101L)
            Thread.sleep(60L)
            assertEquals(baselineProbes, probeCalls.get())

            // Network change (e.g. 5G -> Wi-Fi) while connected silently re-probes and switches to LAN
            currentResults = mapOf(
                wan to BridgePingResult(true, 60L, "ok"),
                lan to BridgePingResult(true, 4L, "ok"),
            )
            store.onNetworkStateChanged(available = true, networkSignature = 202L)
            awaitCondition { store.activeEndpoint == lan }
            assertEquals(baselineProbes + 1, probeCalls.get())

            // Network change (e.g. Wi-Fi -> 5G) while disconnected cancels old attempt and re-probes immediately
            store.bridgeConnectedOverrideForTest = false
            currentResults = mapOf(
                wan to BridgePingResult(true, 35L, "ok"),
                lan to BridgePingResult(false, 0L, "unreachable"),
            )
            store.onNetworkStateChanged(available = true, networkSignature = 303L)
            awaitCondition { store.activeEndpoint == wan }
            assertTrue(probeCalls.get() >= baselineProbes + 2)
        } finally {
            store.close()
        }
    }

    @Test
    fun ensureConnectedFromBackgroundReprobesInAutoMode() {
        val wan = "https://wan.example.com"
        val lan = "http://192.168.1.10:6789"
        val key = "c".repeat(64)
        var currentResults = mapOf(
            wan to BridgePingResult(true, 20L, "ok"),
            lan to BridgePingResult(false, 0L, "timeout"),
        )
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.endpointProbeOverride = { urls -> urls.associateWith { currentResults[it] ?: BridgePingResult(false, 0L, "miss") } }
            store.endpointConnectHandlerForTest = {}
            store.updateBridgeEndpoints(listOf(wan, lan), pinnedServerUrl = "", privateKey = key, autoConnect = true)
            awaitCondition { store.activeEndpoint == wan }

            store.bridgeConnectedOverrideForTest = false
            store.setSessionStateForTest(BridgeSessionState.Disconnected)
            currentResults = mapOf(
                wan to BridgePingResult(true, 90L, "ok"),
                lan to BridgePingResult(true, 3L, "ok"),
            )
            store.ensureConnectedFromBackground()
            awaitCondition { store.activeEndpoint == lan }
        } finally {
            store.close()
        }
    }

    @Test
    fun testBridgeConnectionSelectAutoAndAddEndpointSwitchAppropriately() = runBlocking {
        val wan = "https://wan.example.com"
        val lan = "http://192.168.1.10:6789"
        val lan2 = "http://192.168.1.20:6789"
        val key = "d".repeat(64)
        var currentResults = mapOf(
            wan to BridgePingResult(true, 50L, "ok"),
            lan to BridgePingResult(true, 60L, "ok"),
            lan2 to BridgePingResult(true, 4L, "ok"),
        )
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.endpointMonitorForegroundIntervalMs = 60_000L
            store.endpointMonitorBackgroundIntervalMs = 60_000L
            store.endpointProbeOverride = { urls -> urls.associateWith { currentResults[it] ?: BridgePingResult(false, 0L, "miss") } }
            store.endpointConnectHandlerForTest = {}
            store.updateBridgeEndpoints(listOf(wan, lan), pinnedServerUrl = "", privateKey = key, autoConnect = true)
            awaitCondition { store.activeEndpoint == wan }
            store.bridgeConnectedOverrideForTest = true

            // Manual speed test in auto mode switches aggressively even on modest latency gain
            currentResults = mapOf(
                wan to BridgePingResult(true, 50L, "ok"),
                lan to BridgePingResult(true, 40L, "ok"),
                lan2 to BridgePingResult(true, 4L, "ok"),
            )
            store.testBridgeConnection()
            assertEquals(lan, store.activeEndpoint)
            assertTrue(store.connectionState is ConnectionState.Reachable)

            // Re-tapping auto mode when already in auto re-probes and switches aggressively
            currentResults = mapOf(
                wan to BridgePingResult(true, 30L, "ok"),
                lan to BridgePingResult(true, 40L, "ok"),
                lan2 to BridgePingResult(true, 4L, "ok"),
            )
            store.selectBridgeEndpoint("")
            awaitCondition { store.activeEndpoint == wan }

            // Adding a much faster endpoint triggers auto-switch
            assertTrue(store.addBridgeEndpoint(lan2).isSuccess)
            awaitCondition { store.activeEndpoint == lan2 }

            // Pinned mode never switches on manual testBridgeConnection
            store.selectBridgeEndpoint(wan)
            awaitCondition { store.activeEndpoint == wan }
            currentResults = mapOf(
                wan to BridgePingResult(true, 120L, "ok"),
                lan to BridgePingResult(true, 10L, "ok"),
                lan2 to BridgePingResult(true, 4L, "ok"),
            )
            store.testBridgeConnection()
            assertEquals(wan, store.activeEndpoint)
        } finally {
            store.close()
        }
    }

    @Test
    fun passiveAutoSwitchDefersDuringLoginDialog() = runBlocking {
        val wan = "https://wan.example.com"
        val lan = "http://192.168.1.10:6789"
        val key = "e".repeat(64)
        var currentResults = mapOf(
            wan to BridgePingResult(true, 40L, "ok"),
            lan to BridgePingResult(true, 80L, "ok"),
        )
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.endpointMonitorForegroundIntervalMs = 60_000L
            store.endpointMonitorBackgroundIntervalMs = 60_000L
            store.endpointProbeOverride = { urls -> urls.associateWith { currentResults[it] ?: BridgePingResult(false, 0L, "miss") } }
            store.endpointConnectHandlerForTest = {}
            store.updateBridgeEndpoints(listOf(wan, lan), pinnedServerUrl = "", privateKey = key, autoConnect = true)
            awaitCondition { store.activeEndpoint == wan }
            store.bridgeConnectedOverrideForTest = true
            store.setSessionStateForTest(
                BridgeSessionState.Connected(
                    account = OnlineAccountInfo(uin = 10001L, nick = "Test"),
                    bridgeVersion = "1.0.0",
                    protocolVersion = "2.26.10",
                    searchCursor = false,
                    historyCursor = false,
                ),
            )

            store.openLoginDialog()
            assertTrue(store.showLoginDialog)

            currentResults = mapOf(
                wan to BridgePingResult(true, 120L, "ok"),
                lan to BridgePingResult(true, 5L, "ok"),
            )
            assertFalse(store.reevaluateBridgeEndpoint(force = false, aggressive = false))
            assertEquals(wan, store.activeEndpoint)

            store.dismissLoginDialog()
            assertTrue(store.reevaluateBridgeEndpoint(force = false, aggressive = false))
            assertEquals(lan, store.activeEndpoint)
        } finally {
            store.close()
        }
    }

    @Test
    fun periodicEndpointMonitorSwitchesInForegroundAndBackgroundAndStopsOnDisconnect() {
        val wan = "https://wan.example.com"
        val lan = "http://192.168.1.10:6789"
        val key = "f".repeat(64)
        var nowMs = 2_000_000L
        val probeCalls = java.util.concurrent.atomic.AtomicInteger(0)
        var currentResults = mapOf(
            wan to BridgePingResult(true, 20L, "ok"),
            lan to BridgePingResult(false, 0L, "timeout"),
        )
        val store = AppStore(mainDispatcher = { it() })
        try {
            store.endpointClockMs = { nowMs }
            store.endpointMonitorForegroundIntervalMs = 40L
            store.endpointMonitorBackgroundIntervalMs = 40L
            store.endpointProbeOverride = { urls ->
                probeCalls.incrementAndGet()
                urls.associateWith { currentResults[it] ?: BridgePingResult(false, 0L, "miss") }
            }
            store.endpointConnectHandlerForTest = {}
            store.bridgeConnectedOverrideForTest = true
            store.setAppInForeground(true)
            store.updateBridgeEndpoints(listOf(wan, lan), pinnedServerUrl = "", privateKey = key, autoConnect = true)
            awaitCondition { store.activeEndpoint == wan }

            // Foreground periodic monitor switches to LAN
            currentResults = mapOf(
                wan to BridgePingResult(true, 90L, "ok"),
                lan to BridgePingResult(true, 4L, "ok"),
            )
            awaitCondition { store.activeEndpoint == lan }

            // Background periodic monitor switches back to WAN after cooldown
            store.setAppInForeground(false)
            nowMs += 65_000L
            currentResults = mapOf(
                wan to BridgePingResult(true, 5L, "ok"),
                lan to BridgePingResult(true, 110L, "ok"),
            )
            awaitCondition { store.activeEndpoint == wan }

            // Disconnecting stops the periodic monitor loop
            store.disconnectBridge()
            val probesAfterDisconnect = probeCalls.get()
            Thread.sleep(150L)
            assertEquals(probesAfterDisconnect, probeCalls.get())
        } finally {
            store.close()
        }
    }

    @Test
    fun onNetworkStateChangedTracksWifiState() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            assertFalse(store.isOnWifi)

            store.onNetworkStateChanged(available = true, networkSignature = 101L, isWifi = true)
            assertTrue(store.isOnWifi)

            store.onNetworkStateChanged(available = true, networkSignature = 202L, isWifi = false)
            assertFalse(store.isOnWifi)

            store.onNetworkStateChanged(available = true, networkSignature = 303L, isWifi = true)
            assertTrue(store.isOnWifi)

            store.onNetworkStateChanged(available = false, networkSignature = 0L)
            assertFalse(store.isOnWifi)
        } finally {
            store.close()
        }
    }

    @Test
    fun unsolicitedApplySetMessagesPreservesDetachedWindowAndRefreshesLiveTail() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            val roomId = -556677L
            val room = Room(
                roomId = roomId,
                roomName = "群聊",
                utime = 1_700_000_050_000L,
                lastMessage = LastMessage(content = "tail-50", timestamp = "10:00", username = "成员", userId = 100L),
            )
            val detachedWindow = (1..25).map { idx ->
                Message(
                    id = "win-$idx",
                    roomId = roomId,
                    senderId = 100L,
                    username = "成员",
                    content = "win-$idx",
                    timestamp = "09:00",
                    time = 1_700_000_000_000L + idx * 1_000L,
                )
            }
            val initialLiveTail = (41..50).map { idx ->
                Message(
                    id = "tail-$idx",
                    roomId = roomId,
                    senderId = 100L,
                    username = "成员",
                    content = "tail-$idx",
                    timestamp = "10:00",
                    time = 1_700_000_000_000L + idx * 1_000L,
                )
            }
            store.seedStateForTest(rooms = listOf(room))
            store.seedDetachedWindowForTest(
                roomId = roomId,
                windowMessages = detachedWindow,
                liveTail = initialLiveTail,
            )
            val beforeGen = store.windowStateFor(roomId).generation

            // Unsolicited Bridge setMessages (no pending manual cloud backfill) with 45 latest messages
            val broadcastLatest = (45..90).map { idx ->
                Message(
                    id = "tail-$idx",
                    roomId = roomId,
                    senderId = 101L,
                    username = "新成员",
                    content = "tail-$idx",
                    timestamp = "10:30:00",
                    time = 1_700_000_000_000L + idx * 1_000L,
                )
            }
            store.applySetMessages(roomId, broadcastLatest)

            // Detached window must remain untouched (no gap-stitching, no replacement, no generation bump)
            assertEquals(detachedWindow.map { it.id }, store.messagesFor(roomId).map { it.id })
            val winAfter = store.windowStateFor(roomId)
            assertTrue(winAfter.hasMoreNewer)
            assertEquals(beforeGen, winAfter.generation)

            // Live tail cache is refreshed and capped to last 40, and room preview tracks newest tail
            val refreshedTail = store.liveTailCacheForTest(roomId)
            assertEquals(40, refreshedTail.size)
            assertEquals("tail-51", refreshedTail.first().id)
            assertEquals("tail-90", refreshedTail.last().id)
            val updatedRoom = store.rooms.first { it.roomId == roomId }
            assertEquals("tail-90", updatedRoom.lastMessage.content)
        } finally {
            store.close()
        }
    }

    @Test
    fun unsolicitedApplySetMessagesPreservesInFlightJumpGeneration() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            val roomId = -556678L
            val existing = (1..10).map { idx ->
                Message(
                    id = "m-$idx",
                    roomId = roomId,
                    senderId = 100L,
                    username = "成员",
                    content = "m-$idx",
                    timestamp = "09:00",
                    time = 1_700_000_000_000L + idx * 1_000L,
                )
            }
            store.seedStateForTest(messagesByRoom = mapOf(roomId to existing))
            store.setWindowJumpingForTest(roomId, jumping = true)
            val genBefore = store.windowStateFor(roomId).generation

            val broadcast = listOf(
                Message(
                    id = "m-99",
                    roomId = roomId,
                    senderId = 100L,
                    username = "成员",
                    content = "m-99",
                    timestamp = "10:00",
                    time = 1_700_000_099_000L,
                ),
            )
            store.applySetMessages(roomId, broadcast)

            assertEquals(existing.map { it.id }, store.messagesFor(roomId).map { it.id })
            assertEquals(genBefore, store.windowStateFor(roomId).generation)
            assertTrue(store.windowStateFor(roomId).isJumping)
            assertEquals(listOf("m-99"), store.liveTailCacheForTest(roomId).map { it.id })
        } finally {
            store.close()
        }
    }

    @Test
    fun detachedAndJumpingWindowGuardsBlockInitialFetchAndDelayedOpenRefetch() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            val roomId = -556679L
            val room = Room(
                roomId = roomId,
                roomName = "群聊",
                utime = 1_700_000_050_000L,
                unreadCount = 30,
            )
            val cachedMsgs = (31..50).map { idx ->
                Message(
                    id = "m-$idx",
                    roomId = roomId,
                    senderId = 100L,
                    username = "成员",
                    content = "m-$idx",
                    timestamp = "10:00",
                    time = 1_700_000_000_000L + idx * 1_000L,
                )
            }
            val detachedMsgs = (1..20).map { idx ->
                Message(
                    id = "m-$idx",
                    roomId = roomId,
                    senderId = 100L,
                    username = "成员",
                    content = "m-$idx",
                    timestamp = "09:00",
                    time = 1_700_000_000_000L + idx * 1_000L,
                )
            }
            store.seedStateForTest(
                rooms = listOf(room),
                messagesByRoom = mapOf(roomId to cachedMsgs),
            )
            store.setSessionStateForTest(
                BridgeSessionState.Connected(
                    account = OnlineAccountInfo(uin = 10001L, nick = "Test"),
                    bridgeVersion = "1.0.0",
                    protocolVersion = "2.26.10",
                    searchCursor = false,
                    historyCursor = false,
                ),
            )

            // openRoom with cached messages schedules the 300ms delayed openRoomPostJob
            store.openRoom(roomId)
            assertFalse(store.windowStateFor(roomId).isInitialLoading)

            // User jumps to unread start within 300ms, entering a detached window
            store.seedDetachedWindowForTest(
                roomId = roomId,
                windowMessages = detachedMsgs,
                liveTail = cachedMsgs,
            )

            // Direct loadInitialMessages and delayed openRoomPostJob must NOT start an initial fetch
            store.loadInitialMessages(roomId)
            assertFalse(store.windowStateFor(roomId).isInitialLoading)
            Thread.sleep(420L)
            assertFalse(store.windowStateFor(roomId).isInitialLoading)
            assertTrue(store.windowStateFor(roomId).hasMoreNewer)
            assertEquals(detachedMsgs.map { it.id }, store.messagesFor(roomId).map { it.id })

            // Jumping guard also blocks loadInitialMessages even when hasMoreNewer is false
            val jumpingRoomId = -556680L
            store.seedStateForTest(
                rooms = listOf(room, room.copy(roomId = jumpingRoomId)),
                messagesByRoom = mapOf(roomId to detachedMsgs, jumpingRoomId to cachedMsgs),
            )
            store.setWindowJumpingForTest(jumpingRoomId, jumping = true)
            store.loadInitialMessages(jumpingRoomId)
            assertFalse(store.windowStateFor(jumpingRoomId).isInitialLoading)
        } finally {
            store.close()
        }
    }

    @Test
    fun toggleReactionUpdatesUserIdsAndRollsBackAndFetchMergesRemoteUsers() = runBlocking {
        val store = AppStore()
        try {
            val groupRoomId = -1101652099L
            val msgId = "group-msg-react-users"
            val selfUin = 1000L
            val existingReaction = MessageReaction(
                id = "76",
                type = 1,
                emoji = "👍",
                count = 1,
                isClicked = false,
                userIds = listOf(2001L),
            )
            store.seedStateForTest(
                lastKnownAccount = OnlineAccountInfo(uin = selfUin, nick = "Me", canSetMessageReaction = true),
                messagesByRoom = mapOf(
                    groupRoomId to listOf(
                        Message(
                            id = msgId,
                            roomId = groupRoomId,
                            senderId = 2001L,
                            username = "Alice",
                            content = "hello",
                            timestamp = "15:40",
                            time = 1000L,
                            reactions = listOf(existingReaction),
                            sendStatus = SendStatus.SENT,
                        ),
                    ),
                ),
            )

            // Failed toggle rolls back selfUin addition cleanly
            store.messageReactionSender = { _, _, _, _, _ ->
                Result.failure(IllegalStateException("fail"))
            }
            val toast = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(2_000L) { store.toastEvents.first() }
            }
            store.toggleReaction(groupRoomId, msgId, existingReaction)
            assertEquals("fail", toast.await())
            assertEquals(listOf(2001L), store.messagesFor(groupRoomId).first().reactions.first().userIds)

            // Successful toggle adds selfUin
            store.messageReactionSender = { _, _, _, _, _ -> Result.success(Unit) }
            store.toggleReaction(groupRoomId, msgId, existingReaction)
            awaitCondition(timeoutMs = 2_000L) {
                store.messagesFor(groupRoomId).first().reactions.first().userIds == listOf(2001L, selfUin)
            }

            // fetchMessageReactionUsers merges newly discovered IDs into in-memory MessageReaction.userIds
            store.messageReactionUsersFetcher = { _, _, _, _ ->
                Result.success(
                    MessageReactionUsersResult(
                        users = listOf(
                            MessageReactionUser(userId = 2002L, nickname = "Bob"),
                            MessageReactionUser(userId = 2001L, nickname = "Alice"),
                        ),
                        totalCount = 3,
                        isComplete = true,
                        source = "server",
                    ),
                )
            }
            val fetched = store.fetchMessageReactionUsers(groupRoomId, msgId, existingReaction)
            assertEquals("server", fetched.source)
            assertEquals(
                listOf(2001L, selfUin, 2002L),
                store.messagesFor(groupRoomId).first().reactions.first().userIds,
            )
        } finally {
            store.close()
        }
    }

    @Test
    fun matchIncomingFileForVideoEchoHandlesVideoMimeGenericFallbackAndAmbiguity() {
        val store = AppStore(mainDispatcher = { it() })
        try {
            val roomId = -98241021L
            fun msgWith(vararg files: MessageFile): Message = Message(
                id = "srv-match-1",
                roomId = roomId,
                senderId = 10001L,
                username = "Me",
                content = "",
                timestamp = "12:00",
                time = 10_000L,
                isSelf = true,
                files = files.toList(),
            )

            // Prefers explicit video/* file
            val vidFile = MessageFile(type = "video/mp4", url = "", name = "renamed.mp4")
            val otherFile = MessageFile(type = "application/pdf", url = "", name = "doc.pdf")
            assertEquals(vidFile, store.matchIncomingFileForVideoEcho(msgWith(otherFile, vidFile), "local.mp4"))

            // Matches generic application/octet-stream echo by exact filename
            val genericSameName = MessageFile(type = "application/octet-stream", url = "", name = "CLIP_RAW")
            assertEquals(
                genericSameName,
                store.matchIncomingFileForVideoEcho(msgWith(genericSameName), "clip_raw"),
            )

            // Matches generic application/octet-stream echo with video extension even when server renames it
            val genericRenamedMp4 = MessageFile(type = "application/octet-stream", url = "", name = "md5_renamed.mp4")
            assertEquals(
                genericRenamedMp4,
                store.matchIncomingFileForVideoEcho(msgWith(otherFile, genericRenamedMp4), "original_name.mp4"),
            )

            // Rejects ambiguous multi-file non-video message and image-only message
            val docA = MessageFile(type = "application/pdf", url = "", name = "a.pdf")
            val docB = MessageFile(type = "application/zip", url = "", name = "b.zip")
            assertNull(store.matchIncomingFileForVideoEcho(msgWith(docA, docB), "video.mp4"))
            val imgOnly = MessageFile(type = "image/jpeg", url = "https://example.com/a.jpg", name = "a.jpg")
            assertNull(store.matchIncomingFileForVideoEcho(msgWith(imgOnly), "video.mp4"))
        } finally {
            store.close()
        }
    }

    @Test
    fun outgoingVideoUsesUnifiedPendingVideoPrefixAndPreservesVisualMetaAcrossEchoAndUrlRenewal() = runBlocking {
        val tempFile = Files.createTempFile("hikaria_android_vid_echo_", ".mp4").toFile().apply {
            writeBytes(ByteArray(3072) { ((it * 7) and 0xFF).toByte() })
        }
        val store = AppStore(mainDispatcher = { it() })
        try {
            val roomId = -98241099L
            val pendingId = "pending-video-unified-1"
            val realMsgId = "srv-android-vid-505"
            val uploadCalled = CompletableDeferred<Unit>()
            store.seedStateForTest(
                rooms = listOf(Room(roomId = roomId, roomName = "Android视频群", utime = 1_000L)),
                messagesByRoom = mapOf(roomId to emptyList()),
                lastKnownAccount = OnlineAccountInfo(uin = 10001L, nick = "Me"),
            )
            store.videoTaskPreparer = { task, _, _ ->
                Result.success(
                    PreparedOutgoingVideo(
                        file = tempFile,
                        mimeType = "video/mp4",
                        fileName = task.displayName,
                        width = 1080,
                        height = 1920,
                        durationMs = 6_000L,
                        posterFile = null,
                        wasCompressed = true,
                        cleanupTempFiles = emptyList(),
                    ),
                )
            }
            store.videoChunkSender = { _, _, _, _, _, _, _, _, _ ->
                uploadCalled.complete(Unit)
                Result.success(Unit)
            }

            store.enqueueAndProcessVideoTasks(
                roomId = roomId,
                tasks = listOf(
                    AppStore.PendingVideoTask(
                        pendingId = pendingId,
                        uri = null,
                        uriString = tempFile.toURI().toString(),
                        displayName = tempFile.name,
                        mimeType = "video/mp4",
                        declaredSize = tempFile.length(),
                        width = 1080,
                        height = 1920,
                        durationMs = 6_000L,
                    ),
                ),
                sendOriginal = false,
            )
            withTimeout(5_000L) { uploadCalled.await() }

            // Unified "pending_video:" prefix must be populated (not legacy "pending_vid:")
            val pendingMeta = MediaVisualMetaCache.get("pending_video:$pendingId", null)
            assertNotNull("Expected MediaVisualMetaCache populated under unified pending_video: prefix", pendingMeta)
            assertEquals(1080, pendingMeta!!.width)
            assertEquals(1920, pendingMeta.height)

            // Reconcile server echo with blank URL & missing dimensions
            val echoedFile = MessageFile(
                type = "video/mp4",
                url = "",
                name = tempFile.name,
                size = tempFile.length(),
                order = 0,
            )
            val echoedMsg = Message(
                id = realMsgId,
                roomId = roomId,
                senderId = 10001L,
                username = "Me",
                content = "",
                timestamp = "12:10",
                time = System.currentTimeMillis() + 5_000L,
                isSelf = true,
                files = listOf(echoedFile),
                sendStatus = SendStatus.SENT,
                clientMsgId = pendingId,
            )
            val reconciled = store.reconcileIncomingMessage(roomId, store.messagesFor(roomId), echoedMsg)
            store.seedStateForTest(
                rooms = store.rooms,
                messagesByRoom = mapOf(roomId to reconciled),
                lastKnownAccount = OnlineAccountInfo(uin = 10001L, nick = "Me"),
            )
            val settled = store.messagesFor(roomId).single { it.id == realMsgId }
            assertEquals(1080, settled.files.single().width)
            assertEquals(1920, settled.files.single().height)
            assertEquals(6, settled.files.single().durationSec)

            // Applying a renewed NT video URL updates the message and bumps cacheRevision
            val revBefore = store.cacheRevision
            val renewedUrl =
                "https://multimedia.nt.qq.com.cn/download?appid=1415&format=origin&orgfmt=t264&spec=0&rkey=ANDROID_RKEY_1"
            store.applyRenewedUrlToMessage(roomId, realMsgId, renewedUrl, fileIndex = 0)
            assertEquals(renewedUrl, store.messagesFor(roomId).single { it.id == realMsgId }.files.single().url)
            assertTrue(store.cacheRevision > revBefore)
        } finally {
            store.close()
            tempFile.delete()
        }
    }

    @Test
    fun markdownRenderPreferencesDefaultEnabledAndToggleIndependently() {
        val store = AppStore()
        try {
            assertTrue(store.prefsState.markdownEnabled)
            assertTrue(store.prefsState.composerMarkdownEnabled)

            store.setComposerMarkdownEnabled(false)
            assertTrue(store.prefsState.markdownEnabled)
            assertFalse(store.prefsState.composerMarkdownEnabled)

            store.setMarkdownEnabled(false)
            assertFalse(store.prefsState.markdownEnabled)
            assertFalse(store.prefsState.composerMarkdownEnabled)

            store.setComposerMarkdownEnabled(true)
            assertFalse(store.prefsState.markdownEnabled)
            assertTrue(store.prefsState.composerMarkdownEnabled)

            store.setMarkdownEnabled(true)
            assertTrue(store.prefsState.markdownEnabled)
            assertTrue(store.prefsState.composerMarkdownEnabled)
        } finally {
            store.close()
        }
    }
}
