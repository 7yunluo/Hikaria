// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.GroupEssenceSegmentKind
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.GroupEssenceClient
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.GroupWebApiException
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
