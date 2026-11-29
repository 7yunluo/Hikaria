// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.GroupAnnouncement
import im.yunluo7.hikaria.model.GroupAnnouncementDraft
import im.yunluo7.hikaria.model.GroupAnnouncementImage
import im.yunluo7.hikaria.model.GroupAnnouncementSettings
import im.yunluo7.hikaria.protocol.GroupAnnouncementApiException
import im.yunluo7.hikaria.protocol.GroupAnnouncementClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupAnnouncementClientTest {

    @Test
    fun computeBknFromCookiesUsesSkeyOrFallbackPskey() {
        val skeyCookies = "uin=o123456; skey=@AbCdEf123; p_skey=zzzzzzzzzzzzzzzz"
        // Expected 5381 hash for "@AbCdEf123"
        var expectedSkey = 5381
        for (c in "@AbCdEf123") {
            expectedSkey += (expectedSkey shl 5) + c.code
        }
        assertEquals((expectedSkey and 0x7fffffff).toLong(), GroupAnnouncementClient.computeBknFromCookies(skeyCookies))

        val pskeyOnly = "uin=o123456; p_skey=1234567890abcdef"
        var expectedPskey = 5381
        for (c in "1234567890") {
            expectedPskey += (expectedPskey shl 5) + c.code
        }
        assertEquals((expectedPskey and 0x7fffffff).toLong(), GroupAnnouncementClient.computeBknFromCookies(pskeyOnly))

        assertEquals(4242L, GroupAnnouncementClient.computeBknFromCookies("uin=o123", fallbackBkn = 4242L))
        assertEquals(0L, GroupAnnouncementClient.computeBknFromCookies("", fallbackBkn = -1L))
    }

    @Test
    fun decodeAnnouncementTextDecodesEntitiesOnceAndNormalizesBreaks() {
        val raw = "Hello&nbsp;World&lt;br&gt;<br/>Line2&#10;Line3&amp;lt;tag&amp;gt;&#39;ok&#39;&quot;hi&quot;"
        val decoded = GroupAnnouncementClient.decodeAnnouncementText(raw)
        assertEquals("Hello World<br>\nLine2\nLine3&lt;tag&gt;'ok'\"hi\"", decoded)
    }

    @Test
    fun parseListResponseMergesInstAndFeedsDeduplicatesAndSorts() {
        val json = """
            {
              "ec": 0,
              "role": 2,
              "sta": 0,
              "next_index": 20,
              "ui": {
                "10001": { "n": "群主&nbsp;A" },
                "10002": { "n": "管理&amp;B" }
              },
              "inst": [
                {
                  "fid": "fid-inst",
                  "u": 10001,
                  "pubt": 1700000100,
                  "type": 20,
                  "pinned": 0,
                  "read_num": 5,
                  "is_read": 1,
                  "msg": {
                    "text": "新人必看&lt;br&gt;<br>欢迎入群",
                    "pics": [
                      { "id": "pic-inst", "w": 640, "h": 480 }
                    ]
                  },
                  "settings": {
                    "is_show_edit_card": 1,
                    "tip_window_type": 1,
                    "confirm_required": 1
                  }
                }
              ],
              "feeds": [
                {
                  "fid": "fid-inst",
                  "u": 10001,
                  "pubt": 1700000100,
                  "type": 20,
                  "pinned": 0,
                  "read_num": 5,
                  "msg": { "text": "重复条目" }
                },
                {
                  "fid": "fid-old",
                  "u": 10002,
                  "pubt": 1700000050,
                  "type": 1,
                  "pinned": 0,
                  "vn": 12,
                  "msg": { "text_face": "普通公告" },
                  "settings": { "is_show_edit_card": 0, "tip_window_type": 0, "confirm_required": 0 }
                },
                {
                  "fid": "fid-pinned",
                  "u": 10002,
                  "pubt": 1700000010,
                  "type": 1,
                  "pinned": 1,
                  "read_num": 30,
                  "msg": { "text": "置顶公告" },
                  "settings": { "is_show_edit_card": 0, "tip_window_type": 1, "confirm_required": 1 }
                }
              ]
            }
        """.trimIndent()

        val result = GroupAnnouncementClient.parseListResponse(json, startIndex = -1, pageSize = 20)
        assertTrue(result.isSuccess)
        val page = result.getOrThrow()
        assertTrue(page.canEdit)
        assertEquals(2, page.role)
        assertTrue(page.hasMore)
        assertEquals(20, page.nextIndex)
        assertEquals(3, page.items.size)

        // Pinned first, then newest pubt
        assertEquals("fid-pinned", page.items[0].fid)
        assertTrue(page.items[0].pinned)
        assertEquals("管理&B", page.items[0].senderName)
        assertEquals(30, page.items[0].readCount)

        assertEquals("fid-inst", page.items[1].fid)
        assertTrue(page.items[1].isNewMemberNotice)
        assertEquals("群主 A", page.items[1].senderName)
        assertEquals("新人必看<br>\n欢迎入群", page.items[1].text)
        assertTrue(page.items[1].isRead)
        assertTrue(page.items[1].settings.isShowEditCard)
        assertTrue(page.items[1].settings.confirmRequired)
        assertEquals(1, page.items[1].images.size)
        assertEquals("pic-inst", page.items[1].images[0].id)
        assertEquals("https://gdynamic.qpic.cn/gdynamic/pic-inst/628", page.items[1].images[0].previewUrl)
        assertEquals("https://gdynamic.qpic.cn/gdynamic/pic-inst/0", page.items[1].images[0].originalUrl)

        assertEquals("fid-old", page.items[2].fid)
        assertEquals(12, page.items[2].readCount)
        assertFalse(page.items[2].settings.confirmRequired)
    }

    @Test
    fun parseListResponseReturnsApiExceptionOnNonZeroEc() {
        val json = """{"ec": 35, "em": "no&nbsp;permission"}"""
        val result = GroupAnnouncementClient.parseListResponse(json, startIndex = -1, pageSize = 20)
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue(ex is GroupAnnouncementApiException)
        assertEquals(35, (ex as GroupAnnouncementApiException).ec)
        assertTrue(ex.message!!.contains("没有权限"))
    }

    @Test
    fun parseUploadImageResponseHandlesEscapedAndPlainFormats() {
        val escaped = """{"ec":0,"id":"{&quot;id&quot;:&quot;img-123&quot;,&quot;w&quot;:800}"}"""
        val r1 = GroupAnnouncementClient.parseUploadImageResponse(escaped, width = 800, height = 600)
        assertEquals("img-123", r1.getOrThrow().id)
        assertEquals(800, r1.getOrThrow().width)
        assertEquals(600, r1.getOrThrow().height)

        val plainJson = """{"ec":0,"id":"{\"id\":\"img-456\"}"}"""
        assertEquals("img-456", GroupAnnouncementClient.parseUploadImageResponse(plainJson, 100, 100).getOrThrow().id)

        val rawId = """{"ec":0,"id":"img-raw-789"}"""
        assertEquals("img-raw-789", GroupAnnouncementClient.parseUploadImageResponse(rawId, 100, 100).getOrThrow().id)
    }

    @Test
    fun resolveSaveEndpointMatchesQqPublishRules() {
        val baseOriginal = GroupAnnouncement(
            fid = "f1",
            senderUin = 1000L,
            text = "原始公告",
            images = listOf(GroupAnnouncementImage("pic1", 100, 100)),
            pinned = false,
            isNewMemberNotice = false,
            settings = GroupAnnouncementSettings(isShowEditCard = false, tipWindowType = 1, confirmRequired = true),
        )

        // Create new normal & new-member notices
        assertEquals(
            GroupAnnouncementClient.SaveEndpoint.ADD_QUN_NOTICE,
            GroupAnnouncementClient.resolveSaveEndpoint(
                GroupAnnouncementDraft(text = "新公告", isNewMemberNotice = false),
                original = null,
                normalizedText = "新公告",
            ),
        )
        assertEquals(
            GroupAnnouncementClient.SaveEndpoint.ADD_QUN_INSTRUCTION,
            GroupAnnouncementClient.resolveSaveEndpoint(
                GroupAnnouncementDraft(text = "入群须知", isNewMemberNotice = true),
                original = null,
                normalizedText = "入群须知",
            ),
        )

        // Edit only metadata (pin / tipWindow / editCard) -> ANNOUNCE_SET
        assertEquals(
            GroupAnnouncementClient.SaveEndpoint.ANNOUNCE_SET,
            GroupAnnouncementClient.resolveSaveEndpoint(
                GroupAnnouncementDraft(
                    fid = "f1",
                    text = "原始公告",
                    pinned = true,
                    isNewMemberNotice = false,
                    settings = GroupAnnouncementSettings(isShowEditCard = true, tipWindowType = 0, confirmRequired = true),
                    existingImage = baseOriginal.images.first(),
                ),
                original = baseOriginal,
                normalizedText = "原始公告",
            ),
        )

        // Edit text -> ADD_QUN_NOTICE
        assertEquals(
            GroupAnnouncementClient.SaveEndpoint.ADD_QUN_NOTICE,
            GroupAnnouncementClient.resolveSaveEndpoint(
                GroupAnnouncementDraft(
                    fid = "f1",
                    text = "修改后公告",
                    existingImage = baseOriginal.images.first(),
                ),
                original = baseOriginal,
                normalizedText = "修改后公告",
            ),
        )

        // Switch to new-member notice -> ADD_QUN_INSTRUCTION
        assertEquals(
            GroupAnnouncementClient.SaveEndpoint.ADD_QUN_INSTRUCTION,
            GroupAnnouncementClient.resolveSaveEndpoint(
                GroupAnnouncementDraft(
                    fid = "f1",
                    text = "原始公告",
                    isNewMemberNotice = true,
                    existingImage = baseOriginal.images.first(),
                ),
                original = baseOriginal,
                normalizedText = "原始公告",
            ),
        )

        // Remove image or change confirmRequired -> ADD_QUN_NOTICE
        assertEquals(
            GroupAnnouncementClient.SaveEndpoint.ADD_QUN_NOTICE,
            GroupAnnouncementClient.resolveSaveEndpoint(
                GroupAnnouncementDraft(
                    fid = "f1",
                    text = "原始公告",
                    removedExistingImage = true,
                ),
                original = baseOriginal,
                normalizedText = "原始公告",
            ),
        )
        assertEquals(
            GroupAnnouncementClient.SaveEndpoint.ADD_QUN_NOTICE,
            GroupAnnouncementClient.resolveSaveEndpoint(
                GroupAnnouncementDraft(
                    fid = "f1",
                    text = "原始公告",
                    settings = GroupAnnouncementSettings(confirmRequired = false),
                    existingImage = baseOriginal.images.first(),
                ),
                original = baseOriginal,
                normalizedText = "原始公告",
            ),
        )
        assertNull(GroupAnnouncementClient.extractCookieValue("", "skey"))
    }
}
