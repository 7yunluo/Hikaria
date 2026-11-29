// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.GroupHonorCategory
import im.yunluo7.hikaria.protocol.GroupHonorClient
import im.yunluo7.hikaria.protocol.GroupWebApiException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupHonorClientTest {

    @Test
    fun parseHonorHtmlExtractsInitialStateWithSemicolonsInStrings() {
        val html = """
            <!doctype html><html><head><script>
            window.__INITIAL_STATE__ = {"currentTalkative":{"uin":10001,"name":"龙王;测试","day_count":5,"avatar":"http://q.qlogo.cn/10001"},"talkativeList":[{"uin":10002,"name":"榜二","day_count":3,"desc":"连任 3 天"}]};
            </script></head><body></body></html>
        """.trimIndent()

        val result = GroupHonorClient.parseHonorHtml(html, GroupHonorCategory.TALKATIVE)
        assertTrue(result.isSuccess)
        val board = result.getOrThrow()
        assertNotNull(board.currentTalkative)
        assertEquals(10001L, board.currentTalkative?.userId)
        assertEquals("龙王;测试", board.currentTalkative?.nickname)
        assertEquals("连续获得 5 天", board.currentTalkative?.description)
        assertEquals(1, board.members.size)
        assertEquals("榜二", board.members.first().nickname)
    }

    @Test
    fun parseHonorHtmlParsesActorListCategoriesAndAuthErrors() {
        val html = """
            <script>window.__INITIAL_STATE__={"actorList":[{"uin":20001,"name":"火焰成员","desc":"群聊之火"}]};</script>
        """.trimIndent()
        val performer = GroupHonorClient.parseHonorHtml(html, GroupHonorCategory.PERFORMER).getOrThrow()
        assertNull(performer.currentTalkative)
        assertEquals(1, performer.members.size)
        assertEquals("群聊之火", performer.members.first().description)

        val loginRedirect = """<html><script>location.href='https://xui.ptlogin2.qq.com/'</script></html>"""
        val errResult = GroupHonorClient.parseHonorHtml(loginRedirect, GroupHonorCategory.LEGEND)
        assertTrue(errResult.isFailure)
        assertTrue((errResult.exceptionOrNull() as GroupWebApiException).isAuthError)
    }

    @Test
    fun parseOnebotHonorJsonMapsAllCategories() {
        val json = JSONObject(
            """
            {
              "current_talkative": { "user_id": 111, "nickname": "King", "day_count": 7 },
              "talkative_list": [{ "user_id": 112, "nickname": "T2", "description": "2天" }],
              "performer_list": [{ "user_id": 201, "nickname": "P1", "description": "活跃" }],
              "legend_list": [{ "user_id": 301, "nickname": "L1", "description": "炽焰" }],
              "strong_newbie_list": [{ "user_id": 401, "nickname": "N1", "description": "新秀" }],
              "emotion_list": [{ "user_id": 501, "nickname": "E1", "description": "快乐源泉" }]
            }
            """.trimIndent(),
        )
        assertEquals(111L, GroupHonorClient.parseOnebotHonorJson(json, GroupHonorCategory.TALKATIVE).currentTalkative?.userId)
        assertEquals("P1", GroupHonorClient.parseOnebotHonorJson(json, GroupHonorCategory.PERFORMER).members.first().nickname)
        assertEquals("L1", GroupHonorClient.parseOnebotHonorJson(json, GroupHonorCategory.LEGEND).members.first().nickname)
        assertEquals("N1", GroupHonorClient.parseOnebotHonorJson(json, GroupHonorCategory.STRONG_NEWBIE).members.first().nickname)
        assertEquals("E1", GroupHonorClient.parseOnebotHonorJson(json, GroupHonorCategory.EMOTION).members.first().nickname)
    }
}
