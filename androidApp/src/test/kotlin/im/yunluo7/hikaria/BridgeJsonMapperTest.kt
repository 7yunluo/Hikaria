// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeJsonMapperTest {

    @Test
    fun parsesRoomAndMentionFlags() {
        val roomObj = JSONObject(
            """
            {
              "roomId": -1001,
              "roomName": "测试群",
              "index": 1,
              "unreadCount": 3,
              "priority": 4,
              "utime": 1700000000000,
              "at": "all",
              "lastMessage": {
                "content": "hello",
                "timestamp": "12:00",
                "username": "Alice",
                "userId": 12345
              }
            }
            """.trimIndent(),
        )
        val room = BridgeJsonMapper.parseRoom(roomObj)
        assertEquals(-1001L, room.roomId)
        assertTrue(room.isPinned)
        assertEquals(MentionType.ALL, room.mention)
        assertEquals(3, room.unreadCount)
        assertEquals("Alice", room.lastMessage.username)
    }

    @Test
    fun parsesMessageFilesReactionsAndRelativeRecordUrl() {
        val msgObj = JSONObject(
            """
            {
              "_id": "msg-abc",
              "senderId": 999,
              "username": "You",
              "content": "看下附件",
              "timestamp": "12:05:00",
              "time": 1700000100000,
              "files": [
                { "type": "audio/mp3", "url": "/records/voice.mp3", "name": "voice.mp3" }
              ],
              "replyMessage": {
                "_id": "msg-001",
                "username": "Bob",
                "content": "原消息",
                "senderId": 888
              },
              "emoji_reactions": [
                { "id": "76", "type": 1, "count": 2, "is_clicked": true }
              ]
            }
            """.trimIndent(),
        )
        val msg = BridgeJsonMapper.parseMessage(msgObj, fallbackRoomId = -1001L, selfUin = 999L, serverBaseUrl = "http://10.0.0.2:6789")
        assertTrue(msg.isSelf)
        assertEquals(1, msg.files.size)
        assertEquals("http://10.0.0.2:6789/records/voice.mp3", msg.files[0].url)
        assertNotNull(msg.replyTo)
        assertEquals("msg-001", msg.replyTo?.messageId)
        assertEquals("👍", msg.reactions[0].emoji)
        assertEquals(2, msg.reactions[0].count)
    }

    @Test
    fun buildsSendMessagePayloadWithReplyAndMedia() {
        val baseMsg = BridgeJsonMapper.parseMessage(
            JSONObject("""{"_id":"r-1","senderId":123,"username":"Alice","content":"hi","files":[]}"""),
            fallbackRoomId = 123L,
            selfUin = 999L,
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = 123L,
            content = "回复图",
            replyTo = baseMsg,
            mediaBase64 = listOf("data:image/png;base64,AAAA" to "image/png"),
        )
        assertEquals(123L, payload.getLong("roomId"))
        assertEquals("r-1", payload.getJSONObject("replyMessage").getString("_id"))
        assertEquals("image/png", payload.getJSONArray("media").getJSONObject(0).getString("type"))
        assertEquals(0, payload.getJSONArray("at").length())
    }

    @Test
    fun parsesFriendsAndGroups() {
        val friend = BridgeJsonMapper.parseFriend(JSONObject("""{"user_id":10001,"nickname":"小王","remark":"老王"}"""))
        assertEquals(10001L, friend.id)
        assertEquals("老王", friend.name)

        val group = BridgeJsonMapper.parseGroup(JSONObject("""{"group_id":555666,"group_name":"开发群","member_count":42}"""))
        assertEquals(-555666L, group.id)
        assertTrue(group.isGroup)
        assertEquals(42, group.memberCount)
    }

    @Test
    fun parsesSliderCaptchaCallbackUrls() {
        val valid = "jsbridge://captcha/onVerifyCAPTCHA?p=%7B%22result%22%3A0%2C%22ticket%22%3A%22t123%22%2C%22randstr%22%3A%22r456%22%7D#1"
        assertEquals("t123,r456", BridgeJsonMapper.parseSliderCaptchaCallback(valid))

        val failed = "jsbridge://captcha/onVerifyCAPTCHA?p=%7B%22result%22%3A2%2C%22ticket%22%3A%22t123%22%2C%22randstr%22%3A%22r456%22%7D"
        assertNull(BridgeJsonMapper.parseSliderCaptchaCallback(failed))

        assertNull(BridgeJsonMapper.parseSliderCaptchaCallback("https://ti.qq.com/safe/tools/captcha"))
    }

    @Test
    fun buildsLoginPayloadWithMd5PasswordAndBlankQrPassword() {
        val qrPayload = BridgeJsonMapper.buildLoginPayload(BridgeLoginForm(username = "762300446", password = ""))
        assertEquals(762300446L, qrPayload.getLong("username"))
        assertEquals("", qrPayload.getString("password"))
        assertEquals(64, qrPayload.getInt("protocol"))
        assertTrue(qrPayload.getBoolean("useNT"))

        val plainPayload = BridgeJsonMapper.buildLoginPayload(BridgeLoginForm(username = "762300446", password = "secret"))
        assertEquals("5ebe2294ecd0e0f08eab7690d2a6ee69", plainPayload.getString("password"))

        val md5 = "5EBE2294ECD0E0F08EAB7690D2A6EE69"
        val preHashed = BridgeJsonMapper.buildLoginPayload(BridgeLoginForm(username = "762300446", password = md5))
        assertEquals("5ebe2294ecd0e0f08eab7690d2a6ee69", preHashed.getString("password"))
    }

    @Test
    fun roundTripsAdvancedSetupAccountFieldsWithoutDroppingSignConfig() {
        val rawSetup = JSONObject(
            """
            {
              "username": 762300446,
              "password": "5ebe2294ecd0e0f08eab7690d2a6ee69",
              "protocol": 66,
              "autologin": true,
              "onlineStatus": 11,
              "storageType": "sqlite",
              "mdbConnStr": "mongodb://localhost",
              "useNT": true,
              "signAPIAddress": "https://qsignexp.dml.moe/9.3.50",
              "signAPIKey": "icalingua",
              "forceAlgoT544": true,
              "forceWt": false,
              "apkInfo": "{\"ver\":\"9.3.50\"}",
              "rdsHost": "redis://localhost",
              "sqlHost": "127.0.0.1",
              "sqlUsername": "root",
              "sqlPassword": "pw",
              "sqlDatabase": "hikaria"
            }
            """.trimIndent(),
        )
        val parsed = BridgeJsonMapper.parseSetupAccount(rawSetup)
        assertEquals(66, parsed.protocol)
        assertEquals("https://qsignexp.dml.moe/9.3.50", parsed.signAPIAddress)
        assertEquals("icalingua", parsed.signAPIKey)
        assertEquals(true, parsed.forceAlgoT544)
        assertEquals(false, parsed.forceWt)
        assertEquals("{\"ver\":\"9.3.50\"}", parsed.apkInfo)
        assertEquals("redis://localhost", parsed.rdsHost)
        assertEquals("127.0.0.1", parsed.sqlHost)
        assertEquals("root", parsed.sqlUsername)
        assertEquals("pw", parsed.sqlPassword)
        assertEquals("hikaria", parsed.sqlDatabase)

        val rebuilt = BridgeJsonMapper.buildLoginPayload(parsed)
        assertEquals("https://qsignexp.dml.moe/9.3.50", rebuilt.getString("signAPIAddress"))
        assertEquals("icalingua", rebuilt.getString("signAPIKey"))
        assertTrue(rebuilt.getBoolean("forceAlgoT544"))
        assertFalse(rebuilt.getBoolean("forceWt"))
        assertEquals("{\"ver\":\"9.3.50\"}", rebuilt.getString("apkInfo"))
        assertEquals("redis://localhost", rebuilt.getString("rdsHost"))
        assertEquals("127.0.0.1", rebuilt.getString("sqlHost"))
        assertEquals("root", rebuilt.getString("sqlUsername"))
        assertEquals("pw", rebuilt.getString("sqlPassword"))
        assertEquals("hikaria", rebuilt.getString("sqlDatabase"))

        // Omitted optional fields stay absent instead of injecting nulls/empty strings
        val minimal = BridgeJsonMapper.parseSetupAccount(JSONObject("""{"username":762300446,"protocol":66}"""))
        assertNull(minimal.signAPIAddress)
        assertNull(minimal.signAPIKey)
        assertNull(minimal.forceAlgoT544)
        val minimalPayload = BridgeJsonMapper.buildLoginPayload(minimal)
        assertFalse(minimalPayload.has("signAPIAddress"))
        assertFalse(minimalPayload.has("signAPIKey"))
        assertFalse(minimalPayload.has("forceAlgoT544"))
    }

    @Test
    fun mergesRenewMessageFilesAndReactions() {
        val initial = BridgeJsonMapper.parseMessage(
            JSONObject("""{"_id":"v-1","senderId":100,"username":"Alice","content":"","files":[{"type":"audio/silk","url":"","name":"rec.silk"}]}"""),
            fallbackRoomId = -1001L,
            selfUin = 999L,
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        assertEquals("", initial.files[0].url)

        val partial = JSONObject(
            """
            {
              "files": [{ "type": "audio/mp3", "url": "/records/decoded.mp3", "name": "decoded.mp3" }],
              "emoji_reactions": [{ "id": "66", "type": 1, "count": 3, "is_clicked": false }]
            }
            """.trimIndent(),
        )
        val merged = BridgeJsonMapper.mergeRenewMessage(initial, partial, "http://10.0.0.2:6789")
        assertEquals("http://10.0.0.2:6789/records/decoded.mp3", merged.files[0].url)
        assertEquals("audio/mp3", merged.files[0].type)
        assertEquals(1, merged.reactions.size)
        assertEquals("❤️", merged.reactions[0].emoji)
        assertEquals(3, merged.reactions[0].count)
    }

    @Test
    fun buildsSendMessageWithAtMentionsAndUploadedFile() {
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -2002L,
            content = "@全体成员 @Alice 请看文件",
            atMentions = listOf(
                AtMention(userId = null, text = "@全体成员", isAll = true),
                AtMention(userId = 123456L, text = "@Alice", isAll = false),
            ),
            uploadedFile = Triple("deadbeef", "application/octet-stream", 4096L),
        )
        val atArr = payload.getJSONArray("at")
        assertEquals(2, atArr.length())
        assertEquals("all", atArr.getJSONObject(0).getString("id"))
        assertEquals(123456L, atArr.getJSONObject(1).getLong("id"))
        val fileObj = payload.getJSONObject("file")
        assertEquals("deadbeef", fileObj.getString("path"))
        assertEquals(4096L, fileObj.getLong("size"))
    }

    @Test
    fun parsesGroupMemberAndSha256Hex() {
        val member = BridgeJsonMapper.parseGroupMember(
            JSONObject("""{"user_id":555,"nickname":"Bob","card":"群名片Bob","role":"admin"}"""),
        )
        assertEquals(555L, member.userId)
        assertEquals("群名片Bob", member.displayName)
        assertEquals("admin", member.role)
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            BridgeJsonMapper.sha256LowerHex("hello".toByteArray()),
        )
    }

    @Test
    fun parsesStampsSearchAndStickerPayload() {
        val stamps = BridgeJsonMapper.parseRoamingStamps(
            JSONArray("""[{"id":0,"url":"https://example.com/s1.png"},{"id":1,"url":"https://example.com/s2.gif"}]"""),
        )
        assertEquals(2, stamps.size)
        assertEquals("https://example.com/s1.png", stamps[0].url)

        val searchRes = BridgeJsonMapper.parseEmoticonSearchPage(
            JSONObject("""{"items":[{"url":"https://example.com/big.png","thumbnail":"https://example.com/thumb.png"}],"nextCursor":"c2"}"""),
        )
        assertTrue(searchRes.isSuccess)
        val (items, cursor) = searchRes.getOrThrow()
        assertEquals(1, items.size)
        assertEquals("https://example.com/thumb.png", items[0].thumbnailUrl)
        assertEquals("c2", cursor)

        val stickerPayload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -1001L,
            content = "",
            mediaUrls = listOf("https://example.com/s1.png" to "image/png"),
            sticker = true,
        )
        assertTrue(stickerPayload.getBoolean("sticker"))
        assertEquals("https://example.com/s1.png", stickerPayload.getJSONArray("media").getJSONObject(0).getString("url"))
    }

    @Test
    fun parsesSqliteIntegerBooleansAndNullableRoomUsername() {
        val sysMsgObj = JSONObject(
            """
            {
              "_id": "poke-1795751415000-1042422561-762300446",
              "roomId": -1042422561,
              "system": 1,
              "deleted": 0,
              "senderId": "839827911",
              "username": "",
              "content": "拍了拍你的头",
              "files": [{"type": "image/jpeg", "url": "https://example.com/f.jpg", "isFace": 1}]
            }
            """.trimIndent(),
        )
        val parsed = BridgeJsonMapper.parseMessage(sysMsgObj, -1042422561L, 762300446L, "http://10.0.0.2:6789")
        assertTrue(parsed.system)
        assertTrue(!parsed.deleted)
        assertTrue(parsed.files[0].isFace)

        val roomObj = JSONObject(
            """
            {
              "roomId": "-1042422561",
              "roomName": "测试群",
              "utime": 1700000000000,
              "at": 1,
              "lastMessage": {
                "content": "拍了拍你的头",
                "username": null,
                "timestamp": "12:00"
              }
            }
            """.trimIndent(),
        )
        val room = BridgeJsonMapper.parseRoom(roomObj)
        assertEquals(-1042422561L, room.roomId)
        assertEquals("", room.lastMessage.username)
        assertEquals(MentionType.ME, room.mention)
    }

    @Test
    fun parsesSystemRequestsAndSerializesChatGroup() {
        val rawMap = JSONObject(
            """
            {
              "flag-1": {
                "flag": "flag-1",
                "request_type": "friend",
                "sub_type": "add",
                "user_id": 123456,
                "nickname": "小明",
                "source": "QQ群",
                "comment": "你好",
                "time": 1700000100
              },
              "flag-2": {
                "request_type": "group",
                "sub_type": "invite",
                "user_id": 654321,
                "nickname": "小红",
                "group_id": 998877,
                "group_name": "测试大群",
                "time": 1700000200000
              }
            }
            """.trimIndent(),
        )
        val parsed = BridgeJsonMapper.parseSystemRequestsMap(rawMap)
        assertEquals(2, parsed.size)
        assertEquals("flag-2", parsed[0].flag)
        assertEquals(1700000200000L, parsed[0].time)
        assertEquals("group", parsed[0].requestType)
        assertEquals("invite", parsed[0].subType)
        assertEquals("flag-1", parsed[1].flag)
        assertEquals(1700000100000L, parsed[1].time)
        assertEquals("QQ群", parsed[1].source)

        val groupJson = BridgeJsonMapper.buildChatGroupObject(
            im.yunluo7.hikaria.model.ChatGroup(
                name = "常用群",
                index = 1,
                rooms = listOf(-100L, 200L),
                includeAllPersonal = true,
            ),
        )
        assertEquals("常用群", groupJson.getString("name"))
        assertEquals(1, groupJson.getInt("index"))
        assertTrue(groupJson.getBoolean("includeAllPersonal"))
        assertEquals(2, groupJson.getJSONArray("rooms").length())
    }

    @Test
    fun buildsFakeMessagesArrayForMergedForward() {
        val m1 = im.yunluo7.hikaria.model.Message(
            id = "2",
            roomId = -100L,
            senderId = 2001L,
            username = "张三",
            content = "你好[Face: 178]世界",
            timestamp = "12:01",
            time = 1700000002000L,
        )
        val m2 = im.yunluo7.hikaria.model.Message(
            id = "1",
            roomId = -100L,
            senderId = 2002L,
            username = "李四",
            content = "",
            timestamp = "12:00",
            time = 1700000001000L,
            files = listOf(im.yunluo7.hikaria.model.MessageFile(type = "image/png", url = "https://example.com/a.png")),
        )
        val arr = BridgeJsonMapper.buildFakeMessagesArray(listOf(m1, m2))
        assertEquals(2, arr.length())
        // Sorted ascending by time -> m2 first
        assertEquals(2002L, arr.getJSONObject(0).getLong("user_id"))
        assertEquals("image", arr.getJSONObject(0).getJSONArray("message").getJSONObject(0).getString("type"))
        // m1 second: text + face + text
        val segs = arr.getJSONObject(1).getJSONArray("message")
        assertEquals(3, segs.length())
        assertEquals("text", segs.getJSONObject(0).getString("type"))
        assertEquals("你好", segs.getJSONObject(0).getJSONObject("data").getString("text"))
        assertEquals("face", segs.getJSONObject(1).getString("type"))
        assertEquals(178, segs.getJSONObject(1).getJSONObject("data").getInt("id"))
        assertEquals("世界", segs.getJSONObject(2).getJSONObject("data").getString("text"))
    }

    @Test
    fun parsesIgnoredChatsArray() {
        val parsed = BridgeJsonMapper.parseIgnoredChatsArray(
            JSONArray("""[{"id":-1001,"name":"广告群"},{"id":2002,"name":"路人"}]"""),
        )
        assertEquals(2, parsed.size)
        assertEquals(-1001L, parsed[0].id)
        assertEquals("广告群", parsed[0].name)
        assertEquals(2002L, parsed[1].id)
        assertEquals("路人", parsed[1].name)
    }

    @Test
    fun infersGroupRequestTypeWhenMissingInSystemRequest() {
        val groupObj = JSONObject(
            """
            {
              "flag": "milky_group_join:123:998877:false",
              "sub_type": "add",
              "group_id": 998877,
              "group_name": "测试群",
              "user_id": 3870506675,
              "nickname": "Vampire.",
              "comment": "朋友给我推的！"
            }
            """.trimIndent(),
        )
        val parsed = BridgeJsonMapper.parseSystemRequest(groupObj)
        assertEquals("group", parsed.requestType)
        assertEquals(998877L, parsed.groupId)

        val friendObj = JSONObject(
            """
            {
              "flag": "abc123",
              "user_id": 112233,
              "nickname": "好友"
            }
            """.trimIndent(),
        )
        assertEquals("friend", BridgeJsonMapper.parseSystemRequest(friendObj).requestType)
    }

    @Test
    fun parsesStickerFlagsAndPreservesIsFaceOnRenew() {
        val asFaceMsg = BridgeJsonMapper.parseMessage(
            JSONObject(
                """
                {
                  "_id": "m-s1",
                  "senderId": 100,
                  "username": "A",
                  "content": "",
                  "files": [
                    { "type": "image/jpeg", "url": "https://example.com/1.jpg", "asface": true },
                    { "type": "image/png", "url": "https://example.com/2.png", "sub_type": "sticker" },
                    { "type": "image/gif", "url": "https://example.com/3.gif", "sub_type": 1 }
                  ]
                }
                """.trimIndent(),
            ),
            fallbackRoomId = 100L,
            selfUin = 999L,
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        assertEquals(3, asFaceMsg.files.size)
        assertTrue(asFaceMsg.files.all { it.isFace })

        val renewed = BridgeJsonMapper.mergeRenewMessage(
            existing = asFaceMsg,
            partialObj = JSONObject(
                """
                {
                  "files": [
                    { "type": "image/jpeg", "url": "https://example.com/1-new.jpg" },
                    { "type": "image/png", "url": "https://example.com/2-new.png" },
                    { "type": "image/gif", "url": "https://example.com/3-new.gif" }
                  ]
                }
                """.trimIndent(),
            ),
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        assertTrue(renewed.files.all { it.isFace })
        assertEquals("https://example.com/1-new.jpg", renewed.files[0].url)
    }

    @Test
    fun buildsPlusOnePayloadForTextStickerImageAudioAndCard() {
        val textMsg = im.yunluo7.hikaria.model.Message(
            id = "m-1",
            roomId = -1001L,
            senderId = 123L,
            username = "Alice",
            content = "你好[Face: 14]",
            timestamp = "12:00",
            time = 1L,
        )
        val textPayload = BridgeJsonMapper.buildPlusOnePayload(-1001L, textMsg)
        assertEquals(-1001L, textPayload.getLong("roomId"))
        assertEquals("你好[Face: 14]", textPayload.getString("content"))
        assertTrue(!textPayload.has("sticker"))

        val stickerMsg = im.yunluo7.hikaria.model.Message(
            id = "m-2",
            roomId = -1001L,
            senderId = 123L,
            username = "Alice",
            content = "",
            timestamp = "12:01",
            time = 2L,
            files = listOf(im.yunluo7.hikaria.model.MessageFile(type = "image/jpeg", url = "https://example.com/s.jpg", isFace = true)),
        )
        val stickerPayload = BridgeJsonMapper.buildPlusOnePayload(-1001L, stickerMsg)
        assertTrue(stickerPayload.getBoolean("sticker"))
        assertEquals("https://example.com/s.jpg", stickerPayload.getJSONArray("media").getJSONObject(0).getString("url"))

        val imageMsg = im.yunluo7.hikaria.model.Message(
            id = "m-3",
            roomId = -1001L,
            senderId = 123L,
            username = "Alice",
            content = "看图",
            timestamp = "12:02",
            time = 3L,
            files = listOf(im.yunluo7.hikaria.model.MessageFile(type = "image/png", url = "https://example.com/p.png", order = 2)),
        )
        val imagePayload = BridgeJsonMapper.buildPlusOnePayload(-1001L, imageMsg)
        assertTrue(!imagePayload.has("sticker"))
        assertEquals(2, imagePayload.getJSONArray("media").getJSONObject(0).getInt("order"))

        val audioMsg = im.yunluo7.hikaria.model.Message(
            id = "m-4",
            roomId = -1001L,
            senderId = 123L,
            username = "Alice",
            content = "",
            timestamp = "12:03",
            time = 4L,
            files = listOf(im.yunluo7.hikaria.model.MessageFile(type = "audio/ogg", url = "/records/a.ogg", fid = "pb-fid-1")),
        )
        val audioPayload = BridgeJsonMapper.buildPlusOnePayload(-1001L, audioMsg)
        assertEquals("pb-fid-1", audioPayload.getJSONArray("media").getJSONObject(0).getString("fid"))

        val cardMsg = im.yunluo7.hikaria.model.Message(
            id = "m-5",
            roomId = -1001L,
            senderId = 123L,
            username = "Alice",
            content = "[JSON] card",
            code = """{"app":"com.tencent.structmsg","prompt":"分享"}""",
            timestamp = "12:04",
            time = 5L,
        )
        val cardPayload = BridgeJsonMapper.buildPlusOnePayload(-1001L, cardMsg)
        assertEquals("json", cardPayload.getString("messageType"))
        assertEquals("""{"app":"com.tencent.structmsg","prompt":"分享"}""", cardPayload.getString("content"))

        val docMsg = im.yunluo7.hikaria.model.Message(
            id = "m-6",
            roomId = -1001L,
            senderId = 123L,
            username = "Alice",
            content = "",
            timestamp = "12:05",
            time = 6L,
            files = listOf(im.yunluo7.hikaria.model.MessageFile(type = "application/pdf", url = "https://example.com/a.pdf", name = "a.pdf")),
        )
        assertTrue(!BridgeJsonMapper.canRepeatMessage(docMsg))
    }

    @Test
    fun parsesOptionalNullableOnlineStatusForRoomAndFriend() {
        val roomWithoutOnline = BridgeJsonMapper.parseRoom(
            JSONObject("""{"roomId":1001,"roomName":"好友A"}"""),
        )
        org.junit.Assert.assertNull(roomWithoutOnline.online)

        val roomWithNullOnline = BridgeJsonMapper.parseRoom(
            JSONObject("""{"roomId":1002,"roomName":"好友B","online":null}"""),
        )
        org.junit.Assert.assertNull(roomWithNullOnline.online)

        val roomOnlineTrue = BridgeJsonMapper.parseRoom(
            JSONObject("""{"roomId":1003,"roomName":"好友C","online":true}"""),
        )
        assertEquals(true, roomOnlineTrue.online)

        val roomOnlineFalse = BridgeJsonMapper.parseRoom(
            JSONObject("""{"roomId":1004,"roomName":"好友D","online":false}"""),
        )
        assertEquals(false, roomOnlineFalse.online)

        val friendWithoutOnline = BridgeJsonMapper.parseFriend(
            JSONObject("""{"user_id":2001,"nickname":"小王"}"""),
        )
        org.junit.Assert.assertNull(friendWithoutOnline.online)

        val friendOnlineTrue = BridgeJsonMapper.parseFriend(
            JSONObject("""{"user_id":2002,"nickname":"小李","online":true}"""),
        )
        assertEquals(true, friendOnlineTrue.online)

        val friendOnlineFalse = BridgeJsonMapper.parseFriend(
            JSONObject("""{"user_id":2003,"nickname":"小张","online":false}"""),
        )
        assertEquals(false, friendOnlineFalse.online)
    }

    @Test
    fun parsesGroupTitleAndResolvesSenderBadges() {
        val msg = BridgeJsonMapper.parseMessage(
            JSONObject(
                """
                {
                  "_id": "m-title-1",
                  "senderId": 1001,
                  "username": "LongName",
                  "role": "member",
                  "title": "大水怪",
                  "content": "hi"
                }
                """.trimIndent(),
            ),
            fallbackRoomId = -100L,
            selfUin = 999L,
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        assertEquals("member", msg.role)
        assertEquals("大水怪", msg.title)

        val renewPayload = BridgeJsonMapper.buildRenewMessagePayload(msg)
        assertEquals("大水怪", renewPayload.getString("title"))

        val member = BridgeJsonMapper.parseGroupMember(
            JSONObject("""{"user_id":1001,"nickname":"Nick","card":"Card","role":"admin","title":"摸鱼专员"}"""),
        )
        assertEquals("admin", member.role)
        assertEquals("摸鱼专员", member.title)

        org.junit.Assert.assertNull(im.yunluo7.hikaria.model.resolveSenderBadge("member", null))
        org.junit.Assert.assertNull(im.yunluo7.hikaria.model.resolveSenderBadge("member", "  "))

        val memberTitle = im.yunluo7.hikaria.model.resolveSenderBadge("member", "大水怪")
        assertEquals("大水怪", memberTitle?.text)
        assertEquals(im.yunluo7.hikaria.model.SenderBadgeKind.TITLE, memberTitle?.kind)

        val ownerDefault = im.yunluo7.hikaria.model.resolveSenderBadge("owner", null)
        assertEquals("群主", ownerDefault?.text)
        assertEquals(im.yunluo7.hikaria.model.SenderBadgeKind.OWNER, ownerDefault?.kind)

        val ownerCustom = im.yunluo7.hikaria.model.resolveSenderBadge("owner", "首席摸鱼官")
        assertEquals("首席摸鱼官", ownerCustom?.text)
        assertEquals(im.yunluo7.hikaria.model.SenderBadgeKind.OWNER, ownerCustom?.kind)

        val adminDefault = im.yunluo7.hikaria.model.resolveSenderBadge("admin", "")
        assertEquals("管理员", adminDefault?.text)
        assertEquals(im.yunluo7.hikaria.model.SenderBadgeKind.ADMIN, adminDefault?.kind)

        val adminCustom = im.yunluo7.hikaria.model.resolveSenderBadge("admin", "禁言机器")
        assertEquals("禁言机器", adminCustom?.text)
        assertEquals(im.yunluo7.hikaria.model.SenderBadgeKind.ADMIN, adminCustom?.kind)

        val anon = im.yunluo7.hikaria.model.resolveSenderBadge("member", "匿名")
        assertEquals("匿名", anon?.text)
        assertEquals(im.yunluo7.hikaria.model.SenderBadgeKind.ANONYMOUS, anon?.kind)
    }

    @Test
    fun extractsNtFileIdFromUrlsSafely() {
        assertEquals(
            "CgoyMzQ1Njc4OTAx",
            BridgeJsonMapper.extractNtFileId("https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=CgoyMzQ1Njc4OTAx&rkey=abc"),
        )
        assertEquals(
            "abc+def/123=",
            BridgeJsonMapper.extractNtFileId("https://gchat.qpic.cn/gchatpic_new/0?fileid=abc%2Bdef%2F123%3D#frag"),
        )
        assertNull(BridgeJsonMapper.extractNtFileId("https://example.com/pic.png?rkey=xyz"))
        assertNull(BridgeJsonMapper.extractNtFileId("not a url ?broken"))
        assertNull(BridgeJsonMapper.extractNtFileId(""))
    }

    @Test
    fun extractsNtPicParamsWithAppIdAndDomainValidation() {
        assertEquals(
            BridgeJsonMapper.NtPicUrlParams("CgoyMzQ1Njc4OTAx", "1407"),
            BridgeJsonMapper.extractNtPicParams(
                "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=CgoyMzQ1Njc4OTAx&rkey=abc",
            ),
        )
        assertEquals(
            BridgeJsonMapper.NtPicUrlParams("abc+def/123=", "1406"),
            BridgeJsonMapper.extractNtPicParams(
                "https://gchat.qpic.cn/download?fileid=abc%2Bdef%2F123%3D#frag",
                defaultAppId = "1406",
            ),
        )
        assertEquals(
            BridgeJsonMapper.NtPicUrlParams("xyz", "1407"),
            BridgeJsonMapper.extractNtPicParams("https://gchat.qpic.cn/download?fileid=xyz"),
        )
        assertNull(BridgeJsonMapper.extractNtPicParams("https://gchat.qpic.cn/gchatpic_new/0?fileid=abc"))
        assertNull(BridgeJsonMapper.extractNtPicParams("https://example.com/download?fileid=abc&appid=1407"))
        assertNull(BridgeJsonMapper.extractNtPicParams("https://multimedia.nt.qq.com.cn/download?appid=1407"))
        assertNull(BridgeJsonMapper.extractNtPicParams(""))
        // NT video appids (1413/1415) must NOT match extractNtPicParams, but still match extractNtDownloadParams
        val groupVideoUrl = "https://multimedia.nt.qq.com.cn/download?appid=1415&fileid=VID_GRP_1&rkey=abc"
        val privateVideoUrl = "https://multimedia.nt.qq.com.cn/download?appid=1413&fileid=VID_C2C_1&rkey=xyz"
        assertNull(BridgeJsonMapper.extractNtPicParams(groupVideoUrl))
        assertNull(BridgeJsonMapper.extractNtPicParams(privateVideoUrl))
        assertEquals(
            BridgeJsonMapper.NtPicUrlParams("VID_GRP_1", "1415"),
            BridgeJsonMapper.extractNtDownloadParams(groupVideoUrl),
        )
        assertEquals(
            BridgeJsonMapper.NtPicUrlParams("VID_C2C_1", "1413"),
            BridgeJsonMapper.extractNtDownloadParams(privateVideoUrl),
        )
        assertTrue(BridgeJsonMapper.isMissingNtDownloadRkey("https://multimedia.nt.qq.com.cn/download?appid=1415&fileid=VID_GRP_1&spec=0"))
        assertFalse(BridgeJsonMapper.isMissingNtDownloadRkey(groupVideoUrl))
        assertFalse(BridgeJsonMapper.isMissingNtDownloadRkey("https://example.com/video.mp4"))
    }

    @Test
    fun parsesAndSortsGfsEntries() {
        val raw = JSONArray(
            """
            [
              {
                "fid": "f-old",
                "pid": "/",
                "name": "report.pdf",
                "is_dir": 0,
                "size": 204800,
                "create_time": 1700000100,
                "modify_time": 1700000200,
                "download_times": 5,
                "user_id": 1001,
                "user_name": "Alice(1001)"
              },
              {
                "fid": "f-new",
                "pid": "/",
                "name": "notes.txt",
                "is_dir": false,
                "size": 1024,
                "create_time": 1700000300000,
                "modify_time": 1700000400000,
                "download_times": 1,
                "user_id": 1002,
                "user_name": "Bob"
              },
              {
                "fid": "/dir-1",
                "pid": "/",
                "name": "资料文件夹",
                "is_dir": 1,
                "file_count": 12,
                "create_time": 1700000000,
                "modify_time": 1700000050
              }
            ]
            """.trimIndent(),
        )
        val parsed = BridgeJsonMapper.parseGfsEntries(raw)
        assertEquals(3, parsed.size)
        // Folder comes first regardless of older timestamp
        assertEquals("/dir-1", parsed[0].fid)
        assertTrue(parsed[0].isDir)
        assertEquals(12, parsed[0].fileCount)
        assertEquals(1700000050000L, parsed[0].modifyTime)
        // Newer file second
        assertEquals("f-new", parsed[1].fid)
        assertTrue(!parsed[1].isDir)
        assertEquals(1700000400000L, parsed[1].modifyTime)
        // Older file last
        assertEquals("f-old", parsed[2].fid)
        assertEquals(1700000200000L, parsed[2].modifyTime)
        assertEquals(5, parsed[2].downloadTimes)
    }

    @Test
    fun parsesButtonRowsMarkdownAndRoomNameMetadata() {
        val msgObj = JSONObject(
            """
            {
              "_id": "bot-msg-1",
              "roomId": -9001,
              "_roomName": "机器人测试群",
              "senderId": 10000,
              "username": "Bot",
              "content": "# 菜单",
              "markdown": 1,
              "button_rows": [
                [
                  { "label": "点我执行", "visited_label": "已点击", "url": "mqqapi://aio/inlinecmd?command=%2Fhelp&reply=true" },
                  { "label": "官网", "url": "https://example.com/docs" }
                ]
              ]
            }
            """.trimIndent(),
        )
        val msg = BridgeJsonMapper.parseMessage(msgObj, fallbackRoomId = 0L, selfUin = 999L, serverBaseUrl = "http://10.0.0.2:6789")
        assertTrue(msg.isMarkdown)
        assertEquals(-9001L, msg.roomId)
        assertEquals("机器人测试群", msg.roomName)
        assertEquals(1, msg.buttonRows.size)
        assertEquals(2, msg.buttonRows[0].size)
        assertEquals("点我执行", msg.buttonRows[0][0].label)
        assertEquals("已点击", msg.buttonRows[0][0].visitedLabel)
        assertEquals("https://example.com/docs", msg.buttonRows[0][1].url)
    }

    @Test
    fun parsesRichReplyMessageFilesCodeDeletedAndRefreshesRkeyUrl() {
        val msgObj = JSONObject(
            """
            {
              "_id": "msg-reply-rich",
              "senderId": 1001,
              "username": "Alice",
              "content": "看看这个",
              "replyMessage": {
                "_id": "orig-1",
                "senderId": 999,
                "username": "You",
                "content": "",
                "file": {
                  "type": "image/jpeg",
                  "url": "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=FILEID1&rkey=FRESH"
                },
                "files": [
                  {
                    "type": "image/jpeg",
                    "url": "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=FILEID1&rkey=STALE",
                    "width": 800,
                    "height": 600
                  }
                ],
                "code": "{\"app\":\"com.tencent.structmsg\",\"prompt\":\"分享\"}",
                "deleted": false
              }
            }
            """.trimIndent(),
        )
        val parsed = BridgeJsonMapper.parseMessage(
            msgObj,
            fallbackRoomId = -1001L,
            selfUin = 999L,
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        val reply = parsed.replyTo
        assertNotNull(reply)
        assertEquals("orig-1", reply!!.messageId)
        assertEquals("我", reply.username)
        assertEquals(1, reply.files.size)
        assertEquals(
            "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=FILEID1&rkey=FRESH",
            reply.files[0].url,
        )
        assertEquals(800, reply.files[0].width)
        assertEquals("""{"app":"com.tencent.structmsg","prompt":"分享"}""", reply.code)
        assertTrue(!reply.deleted)

        val deletedReplyMsg = BridgeJsonMapper.parseMessage(
            JSONObject(
                """
                {
                  "_id": "msg-reply-del",
                  "senderId": 1002,
                  "username": "Bob",
                  "content": "啊？",
                  "replyMessage": {
                    "_id": "orig-del",
                    "senderId": 1003,
                    "username": "",
                    "content": "",
                    "deleted": 1,
                    "file": { "type": "image/png", "url": "/pics/1.png" }
                  }
                }
                """.trimIndent(),
            ),
            fallbackRoomId = -1001L,
            selfUin = 999L,
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        val delReply = deletedReplyMsg.replyTo!!
        assertEquals("1003", delReply.username)
        assertTrue(delReply.deleted)
        assertEquals("http://10.0.0.2:6789/pics/1.png", delReply.files[0].url)
    }

    @Test
    fun preservesOriginalContentAndAvoidsInjectingRecallInfoJson() {
        val recallJson = """{"time":1795771441354,"operator_id":"世界手法最糖之人(2549858354)"}"""
        val recalledTextObj = JSONObject(
            """
            {
              "_id": "recalled-text-1",
              "roomId": -1001,
              "senderId": 2549858354,
              "username": "世界手法最糖之人",
              "content": "原消息内容",
              "deleted": true,
              "recallInfo": ${JSONObject.quote(recallJson)}
            }
            """.trimIndent(),
        )
        val parsedText = BridgeJsonMapper.parseMessage(recalledTextObj, -1001L, 999L, "http://10.0.0.2:6789")
        assertTrue(parsedText.deleted)
        assertEquals("原消息内容", parsedText.content)
        assertEquals(recallJson, parsedText.recallInfo)

        val recalledImageObj = JSONObject(
            """
            {
              "_id": "recalled-img-1",
              "roomId": -1001,
              "senderId": 2549858354,
              "username": "世界手法最糖之人",
              "content": "",
              "deleted": true,
              "recallInfo": ${JSONObject.quote(recallJson)},
              "files": [{"type": "image/jpeg", "url": "/pics/recalled.jpg"}],
              "replyMessage": {
                "_id": "orig-2",
                "senderId": 1001,
                "username": "Alice",
                "content": "",
                "deleted": true,
                "recallInfo": ${JSONObject.quote(recallJson)}
              }
            }
            """.trimIndent(),
        )
        val parsedImg = BridgeJsonMapper.parseMessage(recalledImageObj, -1001L, 999L, "http://10.0.0.2:6789")
        assertTrue(parsedImg.deleted)
        assertEquals("", parsedImg.content)
        assertEquals(recallJson, parsedImg.recallInfo)
        assertEquals(1, parsedImg.files.size)
        assertEquals("", parsedImg.replyTo!!.content)

        val existingText = BridgeJsonMapper.parseMessage(
            JSONObject("""{"_id":"live-1","senderId":1001,"username":"Alice","content":"别撤回我"}"""),
            -1001L,
            999L,
            "http://10.0.0.2:6789",
        )
        val renewedText = BridgeJsonMapper.mergeRenewMessage(
            existing = existingText,
            partialObj = JSONObject("""{"deleted":true,"recallInfo":${JSONObject.quote(recallJson)}}"""),
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        assertTrue(renewedText.deleted)
        assertEquals("别撤回我", renewedText.content)
        assertEquals(recallJson, renewedText.recallInfo)

        val existingImg = BridgeJsonMapper.parseMessage(
            JSONObject("""{"_id":"live-2","senderId":1001,"username":"Alice","content":"","files":[{"type":"image/png","url":"/pics/a.png"}]}"""),
            -1001L,
            999L,
            "http://10.0.0.2:6789",
        )
        val renewedImg = BridgeJsonMapper.mergeRenewMessage(
            existing = existingImg,
            partialObj = JSONObject("""{"deleted":true,"recallInfo":${JSONObject.quote(recallJson)}}"""),
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        assertTrue(renewedImg.deleted)
        assertEquals("", renewedImg.content)
        assertEquals(recallJson, renewedImg.recallInfo)
    }

    @Test
    fun parsesQqFaceAndUnicodeReactionsWithAssetResolution() {
        val reactions = BridgeJsonMapper.parseReactions(
            JSONArray(
                """
                [
                  { "id": "297", "type": 1, "count": 3, "is_clicked": false },
                  { "id": "76", "type": 1, "count": 2, "is_clicked": true },
                  { "id": "128077", "type": 2, "count": 1, "is_clicked": false },
                  { "id": "99999", "type": 1, "count": 1, "is_clicked": false }
                ]
                """.trimIndent(),
            ),
        )
        assertEquals(4, reactions.size)

        assertEquals("297", reactions[0].id)
        assertEquals(1, reactions[0].type)
        assertEquals("[拜谢]", reactions[0].emoji)
        assertEquals(3, reactions[0].count)
        assertEquals("file:///android_asset/faces/297.webp", QqFaceCatalog.reactionAssetUri(reactions[0].id, reactions[0].type))
        assertEquals("拜谢", QqFaceCatalog.reactionContentDescription(reactions[0].id, reactions[0].type, reactions[0].emoji))

        assertEquals("76", reactions[1].id)
        assertEquals(1, reactions[1].type)
        assertEquals("👍", reactions[1].emoji)
        assertEquals("file:///android_asset/faces/076.webp", QqFaceCatalog.reactionAssetUri(reactions[1].id, reactions[1].type))

        assertEquals("128077", reactions[2].id)
        assertEquals(2, reactions[2].type)
        assertEquals("👍", reactions[2].emoji)
        assertNull(QqFaceCatalog.reactionAssetUri(reactions[2].id, reactions[2].type))

        assertEquals("99999", reactions[3].id)
        assertEquals(1, reactions[3].type)
        assertEquals("[99999]", reactions[3].emoji)
        assertNull(QqFaceCatalog.reactionAssetUri(reactions[3].id, reactions[3].type))
    }

    @Test
    fun parsesRoomNotifyModeAndFallsBackFromLegacyPriority() {
        val assistantGroup = BridgeJsonMapper.parseRoom(
            JSONObject("""{"roomId":-2001,"roomName":"折叠群","priority":1,"notifyMode":2}"""),
        )
        assertEquals(RoomNotifyMode.GROUP_ASSISTANT, assistantGroup.notifyMode)

        val blockedGroup = BridgeJsonMapper.parseRoom(
            JSONObject("""{"roomId":-2002,"roomName":"屏蔽群","priority":1,"notifyMode":3}"""),
        )
        assertEquals(RoomNotifyMode.BLOCK, blockedGroup.notifyMode)

        // Private room coerces group-only modes (2/3) to RECEIVE_NO_NOTIFY
        val coercedDm = BridgeJsonMapper.parseRoom(
            JSONObject("""{"roomId":10086,"roomName":"好友","priority":4,"notifyMode":2}"""),
        )
        assertEquals(RoomNotifyMode.RECEIVE_NO_NOTIFY, coercedDm.notifyMode)

        // Legacy Bridge without notifyMode falls back from priority
        val legacyMuted = BridgeJsonMapper.parseRoom(
            JSONObject("""{"roomId":-2003,"roomName":"旧版静音群","priority":1}"""),
        )
        assertEquals(RoomNotifyMode.RECEIVE_NO_NOTIFY, legacyMuted.notifyMode)

        val legacyNotify = BridgeJsonMapper.parseRoom(
            JSONObject("""{"roomId":10087,"roomName":"旧版好友","priority":4}"""),
        )
        assertEquals(RoomNotifyMode.NOTIFY, legacyNotify.notifyMode)
    }

    @Test
    fun buildsSendMessagePayloadWithStickerFlagForBase64Sticker() {
        val payload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -1001L,
            content = "",
            mediaBase64 = listOf("data:image/webp;base64,AAAA" to "image/webp"),
            sticker = true,
        )
        assertTrue(payload.getBoolean("sticker"))
        val media = payload.getJSONArray("media")
        assertEquals(1, media.length())
        assertEquals("data:image/webp;base64,AAAA", media.getJSONObject(0).getString("b64"))
        assertEquals("image/webp", media.getJSONObject(0).getString("type"))
    }

    @Test
    fun resolvesBareBridgeVoiceFilenamesAndPreservesDecodingPlaceholder() {
        val server = "http://10.0.0.2:6789"
        val bareOgg = "5ae83e5a44d8631d2d6fc0db13e7be40.ogg"
        assertEquals(
            "$server/records/$bareOgg",
            BridgeJsonMapper.resolveBridgeAssetUrl(bareOgg, server, "audio/ogg"),
        )
        assertEquals(
            "$server/records/$bareOgg",
            BridgeJsonMapper.resolveBridgeAssetUrl(bareOgg, "$server/", ""),
        )
        assertEquals(
            "decoding",
            BridgeJsonMapper.resolveBridgeAssetUrl("decoding", server, "audio/ogg"),
        )
        assertEquals(
            "$server/records/abc.ogg",
            BridgeJsonMapper.resolveBridgeAssetUrl("records/abc.ogg", server, "audio/ogg"),
        )
        assertEquals(
            "$server/records/abc.ogg",
            BridgeJsonMapper.resolveBridgeAssetUrl("/records/abc.ogg", server, "audio/ogg"),
        )
        assertEquals(
            "https://cdn.example.com/voice.ogg",
            BridgeJsonMapper.resolveBridgeAssetUrl("https://cdn.example.com/voice.ogg", server, "audio/ogg"),
        )

        val msgObj = JSONObject(
            """
            {
              "_id": "voice-1",
              "senderId": 1001,
              "username": "Alice",
              "content": "",
              "files": [
                { "type": "audio/ogg", "url": "$bareOgg", "name": "$bareOgg" }
              ]
            }
            """.trimIndent(),
        )
        val parsed = BridgeJsonMapper.parseMessage(msgObj, fallbackRoomId = -1001L, selfUin = 999L, serverBaseUrl = server)
        assertEquals("$server/records/$bareOgg", parsed.files[0].url)
    }

    @Test
    fun ignoresExplicitJsonNullsWithoutProducingLiteralNull() {
        val room = BridgeJsonMapper.parseRoom(
            JSONObject(
                """
                {
                  "roomId": 12345,
                  "roomName": null,
                  "atMessageId": null,
                  "lastMessage": {
                    "content": null,
                    "timestamp": null,
                    "username": null
                  }
                }
                """.trimIndent(),
            ),
        )
        assertEquals("12345", room.roomName)
        assertNull(room.atMessageId)
        assertEquals("", room.lastMessage.content)
        assertEquals("", room.lastMessage.timestamp)
        assertEquals("", room.lastMessage.username)

        val friend = BridgeJsonMapper.parseFriend(
            JSONObject("""{"uin": 456, "nick": null, "remark": null}"""),
        )
        assertEquals("456", friend.name)
        assertEquals("", friend.remark)

        val group = BridgeJsonMapper.parseGroup(
            JSONObject("""{"group_id": 789, "group_name": null, "group_remark": null}"""),
        )
        assertEquals("789", group.name)
        assertEquals("", group.remark)

        val member = BridgeJsonMapper.parseGroupMember(
            JSONObject("""{"user_id": 1001, "nickname": null, "card": null, "role": null}"""),
        )
        assertEquals("", member.nickname)
        assertEquals("", member.card)
        assertEquals("member", member.role)

        val message = BridgeJsonMapper.parseMessage(
            JSONObject(
                """
                {
                  "_id": "null-test-1",
                  "senderId": 1001,
                  "username": null,
                  "content": null,
                  "code": null,
                  "role": null,
                  "files": [
                    { "type": "image/png", "url": null, "name": null }
                  ]
                }
                """.trimIndent(),
            ),
            fallbackRoomId = -789L,
            selfUin = 999L,
            serverBaseUrl = "http://10.0.0.2:6789",
        )
        assertEquals("", message.username)
        assertEquals("", message.content)
        assertNull(message.code)
        assertNull(message.role)
        assertEquals("", message.files[0].url)
        assertNull(message.files[0].name)
    }

    @Test
    fun parsesGroupMemberExtendedFieldsAndNormalizesSeconds() {
        val member = BridgeJsonMapper.parseGroupMember(
            JSONObject(
                """
                {
                  "user_id": 1970225123,
                  "nickname": "Maplef",
                  "card": "群名片枫叶",
                  "role": "admin",
                  "title": "摸鱼达人",
                  "sex": "female",
                  "age": 20,
                  "area": "广东",
                  "level": 42,
                  "join_time": 1700000000,
                  "last_sent_time": 1700500000,
                  "shutup_time": 1700600000
                }
                """.trimIndent(),
            ),
        )
        assertEquals(1970225123L, member.userId)
        assertEquals("Maplef", member.nickname)
        assertEquals("群名片枫叶", member.card)
        assertEquals("admin", member.role)
        assertEquals("摸鱼达人", member.title)
        assertEquals("female", member.sex)
        assertEquals(20, member.age)
        assertEquals("广东", member.area)
        assertEquals("42", member.level)
        assertEquals(1_700_000_000_000L, member.joinTime)
        assertEquals(1_700_500_000_000L, member.lastSentTime)
        assertEquals(1_700_600_000_000L, member.shutupTime)
    }

    @Test
    fun parsesFriendProfileAndReturnsNullForInvalidId() {
        val profile = BridgeJsonMapper.parseFriendProfile(
            JSONObject(
                """
                {
                  "user_id": 1970225123,
                  "nickname": "Maplef",
                  "remark": "小枫",
                  "sex": "male",
                  "age": 22,
                  "area": "深圳",
                  "bio": "只要还有一双真诚的眼睛与我一同哭泣",
                  "online": true
                }
                """.trimIndent(),
            ),
        )
        assertNotNull(profile)
        assertEquals(1970225123L, profile!!.userId)
        assertEquals("Maplef", profile.nickname)
        assertEquals("小枫", profile.remark)
        assertEquals("小枫", profile.primaryName)
        assertEquals("男", profile.normalizedSexLabel)
        assertEquals(22, profile.age)
        assertEquals("深圳", profile.area)
        assertEquals("只要还有一双真诚的眼睛与我一同哭泣", profile.signature)
        assertEquals(true, profile.online)
        assertTrue(profile.isFriend)

        assertNull(BridgeJsonMapper.parseFriendProfile(JSONObject("""{"user_id": 0, "nickname": "Invalid"}""")))
        assertNull(BridgeJsonMapper.parseFriendProfile(JSONObject("""{"nickname": "MissingId"}""")))
    }

    @Test
    fun parsesUserProfileSanitizesUnknownAndParsesBirthday() {
        val memberWithUnknown = BridgeJsonMapper.parseGroupMember(
            JSONObject(
                """
                {
                  "user_id": 1437933815,
                  "nickname": "北原李依",
                  "sex": "unknown",
                  "area": "unknown",
                  "level": 0
                }
                """.trimIndent(),
            ),
        )
        assertEquals("", memberWithUnknown.sex)
        assertEquals("", memberWithUnknown.area)
        assertEquals("", memberWithUnknown.level)

        val userProfile = BridgeJsonMapper.parseUserProfile(
            JSONObject(
                """
                {
                  "user_id": 1437933815,
                  "nickname": "北原李依",
                  "remark": "李依",
                  "sex": "female",
                  "age": 21,
                  "birthday": "2005年7月22日",
                  "area": "unknown",
                  "signature": "今天也要元气满满",
                  "isFriend": true
                }
                """.trimIndent(),
            ),
        )
        assertNotNull(userProfile)
        assertEquals(1437933815L, userProfile!!.userId)
        assertEquals("女", userProfile.normalizedSexLabel)
        assertEquals(21, userProfile.age)
        assertEquals("2005年7月22日", userProfile.birthday)
        assertEquals("", userProfile.cleanArea)
        assertEquals("今天也要元气满满", userProfile.signature)
        assertTrue(userProfile.isFriend)
    }

    @Test
    fun localizesYouUsernameInParsedRoomLastMessage() {
        val room = BridgeJsonMapper.parseRoom(
            JSONObject(
                """
                {
                  "roomId": -1001,
                  "roomName": "测试群",
                  "lastMessage": {
                    "content": "[Image]",
                    "timestamp": "12:00",
                    "username": "You"
                  }
                }
                """.trimIndent(),
            ),
        )
        assertEquals("您", room.lastMessage.username)
    }

    @Test
    fun parsesGroupProfileAndClampsProfileDialogWidth() {
        val parsed = BridgeJsonMapper.parseGroupProfile(
            JSONObject(
                """
                {
                  "group_id": 123456789,
                  "group_name": "琉光测试群",
                  "group_remark": "null",
                  "member_count": 42,
                  "max_member_count": 500,
                  "active_member_count": 18,
                  "owner_id": 987654321,
                  "grade": 5,
                  "create_time": 1700000000,
                  "shutup_time_whole": 2000000000,
                  "shutup_time_me": 0
                }
                """.trimIndent(),
            ),
        )
        assertNotNull(parsed)
        assertEquals(-123456789L, parsed!!.roomId)
        assertEquals(123456789L, parsed.groupId)
        assertEquals("琉光测试群", parsed.groupName)
        assertEquals("", parsed.remark)
        assertEquals("琉光测试群", parsed.primaryName)
        assertEquals(42, parsed.memberCount)
        assertEquals(500, parsed.maxMemberCount)
        assertEquals(18, parsed.activeMemberCount)
        assertEquals(987654321L, parsed.ownerId)
        assertEquals(5, parsed.grade)
        assertEquals(1_700_000_000_000L, parsed.createTime)
        assertTrue(parsed.isWholeMuted(nowMs = 1_900_000_000_000L))
        assertFalse(parsed.isSelfMuted(nowMs = 1_900_000_000_000L))

        val withRemark = parsed.copy(remark = "工作群")
        assertEquals("工作群", withRemark.primaryName)
        assertNull(BridgeJsonMapper.parseGroupProfile(JSONObject("""{"group_id": 0, "group_name": "Invalid"}""")))

        assertEquals(358, im.yunluo7.hikaria.ui.screens.resolveProfileDialogWidthDp(390))
        assertEquals(490, im.yunluo7.hikaria.ui.screens.resolveProfileDialogWidthDp(600))
        assertEquals(490, im.yunluo7.hikaria.ui.screens.resolveProfileDialogWidthDp(1000))
    }

    @Test
    fun stripsAtMentionMetadataForPrivateChatsWhilePreservingGroupChats() {
        val dmRoom = BridgeJsonMapper.parseRoom(
            JSONObject(
                """
                {
                  "roomId": 123456,
                  "roomName": "好友",
                  "unreadCount": 1,
                  "at": true,
                  "atMessageId": "m-reply-1",
                  "lastMessage": {"content": "回复你的话", "username": "好友"}
                }
                """.trimIndent(),
            ),
        )
        assertEquals(MentionType.NONE, dmRoom.mention)
        assertNull(dmRoom.atMessageId)

        val dmMessage = BridgeJsonMapper.parseMessage(
            JSONObject(
                """
                {
                  "_id": "m-reply-1",
                  "roomId": 123456,
                  "senderId": 123456,
                  "username": "好友",
                  "content": "回复你",
                  "at": true
                }
                """.trimIndent(),
            ),
            fallbackRoomId = 123456L,
            selfUin = 999L,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertEquals(MentionType.NONE, dmMessage.mention)

        val dmNotify = BridgeJsonMapper.parseNotifyEvent(
            JSONObject(
                """
                {
                  "roomId": 123456,
                  "name": "好友",
                  "body": "回复你",
                  "isAt": true,
                  "msgId": "m-reply-1",
                  "senderId": 123456
                }
                """.trimIndent(),
            ),
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertNotNull(dmNotify)
        assertEquals(MentionType.NONE, dmNotify!!.mention)

        val groupRoom = BridgeJsonMapper.parseRoom(
            JSONObject(
                """
                {
                  "roomId": -987654,
                  "roomName": "测试群",
                  "unreadCount": 1,
                  "at": true,
                  "atMessageId": "m-group-1",
                  "lastMessage": {"content": "@你", "username": "群友"}
                }
                """.trimIndent(),
            ),
        )
        assertEquals(MentionType.ME, groupRoom.mention)
        assertEquals("m-group-1", groupRoom.atMessageId)
    }
}
