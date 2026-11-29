// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.GroupEssenceMessage
import im.yunluo7.hikaria.model.GroupEssenceSegmentKind
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.GroupEssenceClient
import im.yunluo7.hikaria.protocol.GroupEssenceIndex
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.GroupWebApiException
import im.yunluo7.hikaria.protocol.MessageEssenceState
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.util.Base64

class GroupEssenceClientTest {

    @Test
    fun parseDigestListResponseParsesAllSegmentTypesAndPagination() {
        val json = """
            {
              "retcode": 0,
              "data": {
                "is_end": false,
                "msg_list": [
                  {
                    "msg_seq": 12345,
                    "msg_random": 67890,
                    "sender_uin": 10001,
                    "sender_nick": "发送者&nbsp;A",
                    "sender_time": 1700000100,
                    "add_digest_uin": 10002,
                    "add_digest_nick": "管理员&amp;B",
                    "add_digest_time": 1700000200,
                    "can_be_removed": true,
                    "msg_content": [
                      { "msg_type": 1, "text": "Hello&nbsp;World" },
                      { "msg_type": 2, "face_index": 14, "face_text": "[微笑]" },
                      { "msg_type": 3, "image_url": "http://gchat.qpic.cn/gchatpic_new/abc/0" },
                      {
                        "msg_type": 4,
                        "share_title": "文档标题",
                        "share_url": "https://docs.qq.com/doc/123",
                        "share_summary": "摘要信息",
                        "share_image": "http://p.qpic.cn/cover.jpg"
                      },
                      {
                        "msg_type": 5,
                        "video_url": "https://example.com/v.mp4",
                        "image_url": "http://p.qpic.cn/thumb.jpg",
                        "text": "视频标题"
                      }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val result = GroupEssenceClient.parseDigestListResponse(json, pageStart = 0, pageLimit = 20)
        assertTrue(result.isSuccess)
        val page = result.getOrThrow()
        assertTrue(page.hasMore)
        assertEquals(1, page.nextPageStart)
        assertTrue(page.canManage)
        assertEquals(1, page.items.size)

        val item = page.items.first()
        assertEquals(12345L, item.msgSeq)
        assertEquals(67890L, item.msgRandom)
        assertEquals("发送者 A", item.senderNick)
        assertEquals("管理员&B", item.addDigestNick)
        assertTrue(item.canRemove)
        assertEquals(5, item.segments.size)

        assertEquals(GroupEssenceSegmentKind.TEXT, item.segments[0].kind)
        assertEquals("Hello World", item.segments[0].text)

        assertEquals(GroupEssenceSegmentKind.FACE, item.segments[1].kind)
        assertEquals(14, item.segments[1].faceId)

        assertEquals(GroupEssenceSegmentKind.IMAGE, item.segments[2].kind)
        assertEquals("https://gchat.qpic.cn/gchatpic_new/abc/0", item.segments[2].imageUrl)

        assertEquals(GroupEssenceSegmentKind.SHARE, item.segments[3].kind)
        assertEquals("文档标题", item.segments[3].title)
        assertEquals("https://docs.qq.com/doc/123", item.segments[3].url)
        assertEquals("https://p.qpic.cn/cover.jpg", item.segments[3].imageUrl)

        assertEquals(GroupEssenceSegmentKind.VIDEO, item.segments[4].kind)
        assertEquals("视频标题", item.segments[4].title)
        assertEquals("https://p.qpic.cn/thumb.jpg", item.segments[4].imageUrl)
    }

    @Test
    fun parseDigestListResponseMarksAuthFailure() {
        val json = """{"retcode": 100000, "retmsg": "not login"}"""
        val result = GroupEssenceClient.parseDigestListResponse(json, pageStart = 0, pageLimit = 20)
        assertTrue(result.isFailure)
        val err = result.exceptionOrNull() as GroupWebApiException
        assertEquals(100000, err.code)
        assertTrue(err.isAuthError)
    }

    @Test
    fun parseBridgeEssenceResponseHandlesMilkyAndOnebotSegments() {
        val arr = JSONArray(
            """
            [
              {
                "message_seq": 555,
                "sender_id": 20001,
                "sender_name": "MilkyUser",
                "operator_id": 20002,
                "operator_name": "Admin",
                "segments": [
                  { "type": "text", "data": { "text": "测试" } },
                  { "type": "mention", "data": { "name": "Alice" } },
                  { "type": "image", "data": { "temp_url": "http://gchat.qpic.cn/x.png" } }
                ]
              }
            ]
            """.trimIndent(),
        )
        val page = GroupEssenceClient.parseBridgeEssenceResponse(arr, isEnd = true, pageIndex = 0, pageSize = 20)
        assertFalse(page.hasMore)
        assertEquals(1, page.items.size)
        val segs = page.items.first().segments
        assertEquals(3, segs.size)
        assertEquals("测试", segs[0].text)
        assertEquals("@Alice ", segs[1].text)
        assertEquals("https://gchat.qpic.cn/x.png", segs[2].imageUrl)
        assertEquals("", page.items.first().rawMessageId)

        val onebotArr = JSONArray(
            """
            [
              {
                "message_id": 987654,
                "sender_id": 20001,
                "operator_id": 20002,
                "content": [{ "type": "text", "data": { "text": "onebot" } }]
              }
            ]
            """.trimIndent(),
        )
        val onebotPage = GroupEssenceClient.parseBridgeEssenceResponse(onebotArr, isEnd = true, pageIndex = 0, pageSize = 20)
        assertEquals("987654", onebotPage.items.first().rawMessageId)
    }

    private fun encodeGroupMessageId(groupId: Long, senderId: Long, msgSeq: Long, timeSec: Long): String {
        val buf = ByteBuffer.allocate(21)
        buf.putInt(groupId.toInt())
        buf.putInt(senderId.toInt())
        buf.putInt(msgSeq.toInt())
        buf.putInt(0)
        buf.putInt(timeSec.toInt())
        buf.put(1.toByte())
        return Base64.getEncoder().encodeToString(buf.array())
    }

    @Test
    fun extractGroupMessageSeqParsesValidIdsAndRejectsInvalidOrMismatched() {
        val encoded = encodeGroupMessageId(groupId = 123456L, senderId = 10001L, msgSeq = 7890L, timeSec = 1700000000L)
        assertEquals(7890L, GroupManagementPolicy.extractGroupMessageSeq(encoded, roomId = -123456L))
        assertEquals(7890L, GroupManagementPolicy.extractGroupMessageSeq(encoded, roomId = null))
        assertNull(GroupManagementPolicy.extractGroupMessageSeq(encoded, roomId = -654321L))
        assertNull(GroupManagementPolicy.extractGroupMessageSeq("not-base64!", roomId = -123456L))
        assertNull(GroupManagementPolicy.extractGroupMessageSeq("AAECAw==", roomId = -123456L))
        assertNull(GroupManagementPolicy.extractGroupMessageSeq("987654321", roomId = -123456L))
    }

    @Test
    fun parseEssenceNoticeMessageParsesMilkyAndOicqNotices() {
        val milkySet = Message(
            id = "essence-1700000000000-123456-4567",
            roomId = -123456L,
            senderId = 10001L,
            username = "",
            content = "管理员 设置了一条精华消息",
            timestamp = "12:00:00",
            time = 1700000000000L,
            system = true,
        )
        val milkyRemove = milkySet.copy(
            id = "essence-1700000001000-123456-4567",
            content = "管理员 移除了一条精华消息",
        )
        val oicqSet = milkySet.copy(
            id = "essence-1700000002000-123456-10002-8888",
            content = "张三 (10002) 的消息被 管理员 (10001) 设为精华消息",
        )
        val oicqRemove = milkySet.copy(
            id = "essence-1700000003000-123456-10002-8888",
            content = "张三 (10002) 的消息被 管理员 (10001) 移出精华消息",
        )

        val p1 = GroupManagementPolicy.parseEssenceNoticeMessage(milkySet)
        assertEquals(4567L, p1?.msgSeq)
        assertEquals(true, p1?.isSet)

        val p2 = GroupManagementPolicy.parseEssenceNoticeMessage(milkyRemove)
        assertEquals(4567L, p2?.msgSeq)
        assertEquals(false, p2?.isSet)

        val p3 = GroupManagementPolicy.parseEssenceNoticeMessage(oicqSet)
        assertEquals(8888L, p3?.msgSeq)
        assertEquals(true, p3?.isSet)

        val p4 = GroupManagementPolicy.parseEssenceNoticeMessage(oicqRemove)
        assertEquals(8888L, p4?.msgSeq)
        assertEquals(false, p4?.isSet)

        assertNull(GroupManagementPolicy.parseEssenceNoticeMessage(milkySet.copy(system = false)))
        assertNull(GroupManagementPolicy.parseEssenceNoticeMessage(milkySet.copy(id = "mute-123-456")))
    }

    @Test
    fun resolveMessageEssenceStateHandlesCompletePartialFailedAndMutations() {
        val roomId = -123456L
        val msgIdInEssence = encodeGroupMessageId(123456L, 10001L, 101L, 1700000100L)
        val msgIdNotInEssence = encodeGroupMessageId(123456L, 10002L, 102L, 1700000200L)
        val msgInEssence = Message(
            id = msgIdInEssence,
            roomId = roomId,
            senderId = 10001L,
            username = "A",
            content = "hi",
            timestamp = "12:00",
            time = 1700000100_000L,
        )
        val msgNotInEssence = msgInEssence.copy(id = msgIdNotInEssence, senderId = 10002L, time = 1700000200_000L)

        // Null index -> UNKNOWN
        assertEquals(MessageEssenceState.UNKNOWN, GroupManagementPolicy.resolveMessageEssenceState(roomId, msgInEssence, null))

        // Complete index matching msgSeq -> ESSENCE / NOT_ESSENCE
        val completeIndex = GroupManagementPolicy.buildEssenceIndex(
            items = listOf(
                GroupEssenceMessage(id = "101_0_1700000100_0", msgSeq = 101L, senderUin = 10001L, senderTimeSec = 1700000100L),
            ),
            isComplete = true,
        )
        assertEquals(MessageEssenceState.ESSENCE, GroupManagementPolicy.resolveMessageEssenceState(roomId, msgInEssence, completeIndex))
        assertEquals(MessageEssenceState.NOT_ESSENCE, GroupManagementPolicy.resolveMessageEssenceState(roomId, msgNotInEssence, completeIndex))

        // OneBot rawMessageId matching
        val onebotMsgIn = msgInEssence.copy(id = "90001")
        val onebotMsgOut = msgNotInEssence.copy(id = "90002")
        val onebotIndex = GroupManagementPolicy.buildEssenceIndex(
            items = listOf(GroupEssenceMessage(id = "90001", msgSeq = 0L, rawMessageId = "90001")),
            isComplete = true,
        )
        assertEquals(MessageEssenceState.ESSENCE, GroupManagementPolicy.resolveMessageEssenceState(roomId, onebotMsgIn, onebotIndex))
        assertEquals(MessageEssenceState.NOT_ESSENCE, GroupManagementPolicy.resolveMessageEssenceState(roomId, onebotMsgOut, onebotIndex))

        // OneBot numeric ID + web digest list (msgSeq only, no rawMessageId) fallback via (senderId, senderTimeSec)
        assertEquals(MessageEssenceState.ESSENCE, GroupManagementPolicy.resolveMessageEssenceState(roomId, onebotMsgIn, completeIndex))
        assertEquals(MessageEssenceState.NOT_ESSENCE, GroupManagementPolicy.resolveMessageEssenceState(roomId, onebotMsgOut, completeIndex))

        // Failed / incomplete index -> UNKNOWN for unmatched, exact after local mutations
        val failedIndex = GroupEssenceIndex(isComplete = false, failed = true, loadedAtMs = 1L)
        assertEquals(MessageEssenceState.UNKNOWN, GroupManagementPolicy.resolveMessageEssenceState(roomId, msgNotInEssence, failedIndex))
        val afterSet = GroupManagementPolicy.applyEssenceMutation(failedIndex, roomId, msgIdNotInEssence, isSet = true)
        assertEquals(MessageEssenceState.ESSENCE, GroupManagementPolicy.resolveMessageEssenceState(roomId, msgNotInEssence, afterSet))
        val afterUnset = GroupManagementPolicy.applyEssenceMutation(afterSet, roomId, msgIdNotInEssence, isSet = false)
        assertEquals(MessageEssenceState.NOT_ESSENCE, GroupManagementPolicy.resolveMessageEssenceState(roomId, msgNotInEssence, afterUnset))
        val afterReSet = GroupManagementPolicy.applyEssenceMutation(afterUnset, roomId, msgIdNotInEssence, isSet = true)
        assertEquals(MessageEssenceState.ESSENCE, GroupManagementPolicy.resolveMessageEssenceState(roomId, msgNotInEssence, afterReSet))
    }

    @Test
    fun canManageEssenceChecksRoleAndMessageValidity() {
        val normalMsg = Message(
            id = "AAECAw==",
            roomId = -100L,
            senderId = 123L,
            username = "U",
            content = "hi",
            timestamp = "12:00",
            time = 1000L,
        )
        assertTrue(GroupManagementPolicy.canManageEssence(true, normalMsg, GroupRoleRank.ADMIN))
        assertTrue(GroupManagementPolicy.canManageEssence(true, normalMsg, GroupRoleRank.OWNER))
        assertFalse(GroupManagementPolicy.canManageEssence(true, normalMsg, GroupRoleRank.MEMBER))
        assertFalse(GroupManagementPolicy.canManageEssence(false, normalMsg, GroupRoleRank.OWNER))
        assertFalse(
            GroupManagementPolicy.canManageEssence(
                true,
                normalMsg.copy(id = "essence-123"),
                GroupRoleRank.OWNER,
            ),
        )
        assertFalse(
            GroupManagementPolicy.canManageEssence(
                true,
                normalMsg.copy(deleted = true),
                GroupRoleRank.OWNER,
            ),
        )
        assertFalse(
            GroupManagementPolicy.canManageEssence(
                true,
                normalMsg.copy(system = true),
                GroupRoleRank.OWNER,
            ),
        )
    }
}
