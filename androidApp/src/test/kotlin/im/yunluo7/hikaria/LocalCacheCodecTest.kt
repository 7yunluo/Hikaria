// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.LocalCacheCodec
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageButton
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.StickerItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCacheCodecTest {

    @Test
    fun roundTripsRoomsGroupsAndContacts() {
        val rooms = listOf(
            Room(
                roomId = -1001L,
                roomName = "测试群",
                index = 1,
                unreadCount = 4,
                priority = 5,
                notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
                utime = 1700000123L,
                mention = MentionType.ME,
                atMessageId = "m-at-1",
                lastMessage = LastMessage(content = "收到", timestamp = "12:01", username = "Alice", userId = 100L),
                memberCount = 32,
                online = true,
            ),
        )
        val decodedRooms = LocalCacheCodec.decodeRooms(LocalCacheCodec.encodeRooms(rooms))
        assertEquals(rooms, decodedRooms)

        val groups = listOf(ChatGroup(name = "常用群", index = 0, rooms = listOf(-1001L), includeAllPersonal = true))
        assertEquals(groups, LocalCacheCodec.decodeChatGroups(LocalCacheCodec.encodeChatGroups(groups)))

        val contacts = listOf(ContactItem(id = 888L, name = "小王", remark = "老王", category = "好友", online = false))
        assertEquals(contacts, LocalCacheCodec.decodeContacts(LocalCacheCodec.encodeContacts(contacts)))
    }

    @Test
    fun roundTripsMessagesWithFilesReplyReactionsAndCode() {
        val messages = listOf(
            Message(
                id = "msg-1",
                roomId = -1001L,
                senderId = 100L,
                username = "Alice",
                content = "[Forward: res-1] 看记录",
                timestamp = "12:10",
                date = "2026/11/27",
                time = 1700000999L,
                isSelf = false,
                role = "admin",
                title = "摸鱼专员",
                files = listOf(
                    MessageFile(type = "image/png", url = "https://example.com/1.png", name = "1.png", width = 800, height = 600),
                ),
                replyTo = ReplyPreview(messageId = "msg-0", username = "Bob", content = "上一句", senderId = 101L),
                reactions = listOf(
                    MessageReaction(
                        id = "76",
                        type = 1,
                        emoji = "👍",
                        count = 3,
                        isClicked = true,
                        userIds = listOf(1001L, 1002L),
                    ),
                ),
                deleted = false,
                system = false,
                recallInfo = null,
                code = """{"meta":{"detail":{"resid":"res-1"}}}""",
                buttonRows = listOf(
                    listOf(MessageButton(label = "确定", visitedLabel = "已确认", url = "https://example.com")),
                ),
                isMarkdown = true,
                hikariaMarkdown = "# 缓存标题\n**缓存正文**",
                roomName = "测试群",
            ),
        )
        val decoded = LocalCacheCodec.decodeMessages(LocalCacheCodec.encodeMessages(messages))
        assertEquals(1, decoded.size)
        assertEquals(messages[0], decoded[0])
        assertTrue(decoded[0].files[0].isImage)

        val singleDecoded = LocalCacheCodec.decodeMessage(LocalCacheCodec.encodeMessage(messages[0]))
        assertEquals(messages[0], singleDecoded)
    }

    @Test
    fun roundTripsDraftsAndRoamingStamps() {
        val drafts = mapOf(
            -1001L to "未发送的群聊草稿",
            888L to "私聊草稿",
        )
        assertEquals(drafts, LocalCacheCodec.decodeDrafts(LocalCacheCodec.encodeDrafts(drafts)))

        val stamps = listOf(
            StickerItem(url = "https://example.com/s1.gif", thumbnailUrl = "https://example.com/s1_thumb.png"),
            StickerItem(url = "https://example.com/s2.png"),
        )
        assertEquals(stamps, LocalCacheCodec.decodeStamps(LocalCacheCodec.encodeStamps(stamps)))
    }

    @Test
    fun roundTripsRichReplyPreviewAndDecodesLegacyReplyRows() {
        val richMessage = Message(
            id = "msg-rich-reply",
            roomId = -1001L,
            senderId = 100L,
            username = "Alice",
            content = "这张图真不错",
            timestamp = "12:15",
            time = 1700001000L,
            replyTo = ReplyPreview(
                messageId = "orig-img-1",
                username = "Bob",
                content = "",
                senderId = 101L,
                files = listOf(
                    MessageFile(
                        type = "image/png",
                        url = "https://example.com/orig.png",
                        width = 640,
                        height = 480,
                        isFace = true,
                        summary = "我是小猫",
                    ),
                ),
                code = """{"app":"com.tencent.structmsg"}""",
                deleted = true,
            ),
        )
        val decoded = LocalCacheCodec.decodeMessage(LocalCacheCodec.encodeMessage(richMessage))
        assertEquals(richMessage, decoded)

        val legacyJson = """
            {
              "id": "msg-legacy-reply",
              "roomId": -1001,
              "senderId": 100,
              "username": "Alice",
              "content": "收到",
              "timestamp": "12:00",
              "time": 1700000000,
              "replyTo": {
                "messageId": "orig-0",
                "username": "Bob",
                "content": "旧文本",
                "senderId": 101
              },
              "files": [],
              "reactions": []
            }
        """.trimIndent()
        val legacyDecoded = LocalCacheCodec.decodeMessage(legacyJson)!!
        assertEquals("orig-0", legacyDecoded.replyTo?.messageId)
        assertEquals("Bob", legacyDecoded.replyTo?.username)
        assertEquals("旧文本", legacyDecoded.replyTo?.content)
        assertTrue(legacyDecoded.replyTo?.files?.isEmpty() == true)
        assertEquals(null, legacyDecoded.replyTo?.code)
        assertTrue(legacyDecoded.replyTo?.deleted == false)

        val legacyReactionJson = """
            {
              "id": "legacy-reaction-msg",
              "roomId": -1001,
              "senderId": 100,
              "username": "Alice",
              "content": "hi",
              "timestamp": "12:00",
              "time": 1700000000,
              "files": [],
              "reactions": [
                {"id": "76", "type": 1, "emoji": "👍", "count": 2, "isClicked": false}
              ]
            }
        """.trimIndent()
        val legacyReactionDecoded = LocalCacheCodec.decodeMessage(legacyReactionJson)!!
        assertEquals(1, legacyReactionDecoded.reactions.size)
        assertEquals("76", legacyReactionDecoded.reactions[0].id)
        assertEquals(2, legacyReactionDecoded.reactions[0].count)
        assertTrue(legacyReactionDecoded.reactions[0].userIds.isEmpty())
    }

    @Test
    fun roundTripsMessageMentionFlag() {
        for (mention in listOf(MentionType.NONE, MentionType.ME, MentionType.ALL)) {
            val original = Message(
                id = "mention-${mention.name}",
                roomId = -1001L,
                senderId = 100L,
                username = "Alice",
                content = "hello",
                timestamp = "12:00",
                time = 1700000000L,
                mention = mention,
            )
            val decoded = LocalCacheCodec.decodeMessage(LocalCacheCodec.encodeMessage(original))
            assertEquals(mention, decoded?.mention)
        }
    }

    @Test
    fun stripsAtMentionMetadataForPrivateChatsOnDecode() {
        val encodedDmRoom = LocalCacheCodec.encodeRooms(
            listOf(
                Room(
                    roomId = 123456L,
                    roomName = "好友",
                    unreadCount = 1,
                    mention = MentionType.ME,
                    atMessageId = "m-1",
                ),
            ),
        )
        val decodedDmRoom = LocalCacheCodec.decodeRooms(encodedDmRoom).single()
        assertEquals(MentionType.NONE, decodedDmRoom.mention)
        assertNull(decodedDmRoom.atMessageId)

        val encodedDmMsg = LocalCacheCodec.encodeMessage(
            Message(
                id = "m-dm",
                roomId = 123456L,
                senderId = 123456L,
                username = "好友",
                content = "回复",
                timestamp = "12:00",
                time = 1700000000L,
                mention = MentionType.ME,
            ),
        )
        val decodedDmMsg = LocalCacheCodec.decodeMessage(encodedDmMsg)!!
        assertEquals(MentionType.NONE, decodedDmMsg.mention)
    }
}
