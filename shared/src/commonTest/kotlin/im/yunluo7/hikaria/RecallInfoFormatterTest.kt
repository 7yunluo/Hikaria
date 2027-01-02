// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecallInfoFormatterTest {

    private fun fakeMessage(
        senderId: Long = 2549858354L,
        username: String = "世界手法最糖之人",
        content: String = "原始内容",
        isSelf: Boolean = false,
        deleted: Boolean = true,
        recallInfo: String? = null,
        files: List<MessageFile> = emptyList(),
        code: String? = null,
        replyTo: ReplyPreview? = null,
    ): Message = Message(
        id = "msg-1",
        roomId = -1001L,
        senderId = senderId,
        username = username,
        content = content,
        timestamp = "17:23",
        time = 1795771441000L,
        isSelf = isSelf,
        files = files,
        replyTo = replyTo,
        deleted = deleted,
        recallInfo = recallInfo,
        code = code,
    )

    @Test
    fun parsesAndFormatsBridgeJsonRecallInfoWithoutExposingRawJson() {
        val raw = """{"time":1795771441354,"operator_id":"世界手法最糖之人(2549858354)"}"""
        val parsed = RecallInfoFormatter.parse(raw)
        assertNotNull(parsed)
        assertEquals("世界手法最糖之人", parsed!!.operatorName)
        assertEquals("2549858354", parsed.operatorQq)
        assertEquals(1795771441354L, parsed.timeMs)
        assertNull(parsed.rawPlainText)

        val msg = fakeMessage(recallInfo = raw)
        val notice = RecallInfoFormatter.formatRecallNotice(msg, selfUin = 10000L)
        assertEquals("世界手法最糖之人 撤回了一条消息", notice)
        assertFalse(notice.contains("{"))
        assertFalse(notice.contains("operator_id"))
    }

    @Test
    fun formatsSelfRecallNoticeWhenOperatorMatchesSelfUin() {
        val raw = """{"time":1795771441354,"operator_id":"我自己(762300446)"}"""
        val msg = fakeMessage(
            senderId = 762300446L,
            username = "我",
            isSelf = true,
            recallInfo = raw,
        )
        assertEquals("你撤回了一条消息", RecallInfoFormatter.formatRecallNotice(msg, selfUin = 762300446L))
        assertEquals("此消息已撤回", RecallInfoFormatter.formatAntiRecallBadge(msg, selfUin = 762300446L))
    }

    @Test
    fun formatsAdminRecallingAnotherMemberMessage() {
        val raw = """{"time":1795771441354,"operator_id":"管理员(999999)"}"""
        val msg = fakeMessage(
            senderId = 123456L,
            username = "成员",
            recallInfo = raw,
        )
        assertEquals("管理员 撤回了 成员 的一条消息", RecallInfoFormatter.formatRecallNotice(msg, selfUin = 762300446L))
        assertEquals("此消息已被 管理员 撤回", RecallInfoFormatter.formatAntiRecallBadge(msg, selfUin = 762300446L))
    }

    @Test
    fun formatsSameSenderAntiRecallBadgeAsDefaultText() {
        val raw = """{"time":1795771441354,"operator_id":"世界手法最糖之人(2549858354)"}"""
        val msg = fakeMessage(
            senderId = 2549858354L,
            username = "世界手法最糖之人",
            recallInfo = raw,
        )
        assertEquals("此消息已撤回", RecallInfoFormatter.formatAntiRecallBadge(msg, selfUin = 10000L))
    }

    @Test
    fun handlesPlainTextMalformedJsonAndNullRecallInfoFallbacks() {
        val plainMsg = fakeMessage(recallInfo = "千羽 撤回了一条消息")
        assertEquals("千羽 撤回了一条消息", RecallInfoFormatter.formatRecallNotice(plainMsg, selfUin = 10000L))
        assertEquals("此消息已撤回", RecallInfoFormatter.formatAntiRecallBadge(plainMsg, selfUin = 10000L))

        val brokenJsonMsg = fakeMessage(senderId = 123L, username = "张三", recallInfo = """{"time":1795,"operator_id":""")
        assertEquals("张三 撤回了一条消息", RecallInfoFormatter.formatRecallNotice(brokenJsonMsg, selfUin = 10000L))
        assertEquals("此消息已撤回", RecallInfoFormatter.formatAntiRecallBadge(brokenJsonMsg, selfUin = 10000L))

        val brokenClosedJsonMsg = fakeMessage(senderId = 123L, username = "张三", recallInfo = """{"time":1795,"operator_id":}""")
        assertEquals("张三 撤回了一条消息", RecallInfoFormatter.formatRecallNotice(brokenClosedJsonMsg, selfUin = 10000L))
        assertEquals("此消息已撤回", RecallInfoFormatter.formatAntiRecallBadge(brokenClosedJsonMsg, selfUin = 10000L))

        val nullSelfMsg = fakeMessage(senderId = 10000L, username = "", isSelf = true, recallInfo = null)
        assertEquals("你撤回了一条消息", RecallInfoFormatter.formatRecallNotice(nullSelfMsg, selfUin = 10000L))

        val nullAnonMsg = fakeMessage(senderId = 0L, username = "", isSelf = false, recallInfo = null)
        assertEquals("消息已撤回", RecallInfoFormatter.formatRecallNotice(nullAnonMsg, selfUin = 10000L))
    }

    @Test
    fun detectsPreservedContentAndSanitizesLegacyRawJsonBodies() {
        val normalText = fakeMessage(content = "有撅狗的聊天记录", recallInfo = """{"time":1795771441354,"operator_id":"张三(123)"}""")
        assertTrue(RecallInfoFormatter.hasPreservedContent(normalText))
        assertEquals("有撅狗的聊天记录", RecallInfoFormatter.sanitizePreservedBody(normalText))

        val legacyImageWithJson = fakeMessage(
            content = """{"time":1795771441354,"operator_id":"张三(123)"}""",
            recallInfo = """{"time":1795771441354,"operator_id":"张三(123)"}""",
            files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/pic.jpg")),
        )
        assertTrue(RecallInfoFormatter.hasPreservedContent(legacyImageWithJson))
        assertEquals("", RecallInfoFormatter.sanitizePreservedBody(legacyImageWithJson))

        val placeholderOnly = fakeMessage(content = "消息已撤回", recallInfo = """{"time":1795771441354,"operator_id":"张三(123)"}""")
        assertFalse(RecallInfoFormatter.hasPreservedContent(placeholderOnly))
        assertEquals("", RecallInfoFormatter.sanitizePreservedBody(placeholderOnly))

        val emptyRecalled = fakeMessage(content = "", recallInfo = null)
        assertFalse(RecallInfoFormatter.hasPreservedContent(emptyRecalled))
        assertEquals("", RecallInfoFormatter.sanitizePreservedBody(emptyRecalled))
    }

    @Test
    fun evaluatesWhetherRecalledMessageCanBeReEdited() {
        val selfText = fakeMessage(
            senderId = 762300446L,
            username = "我",
            content = "撤回前打字错了一点",
            isSelf = true,
            deleted = true,
            recallInfo = """{"time":1795771441354,"operator_id":"我自己(762300446)"}""",
        )
        assertTrue(RecallInfoFormatter.canReEditRecalledMessage(selfText, selfUin = 762300446L))

        val selfPlainRecallInfo = fakeMessage(
            senderId = 762300446L,
            content = "撤回内容",
            isSelf = true,
            deleted = true,
            recallInfo = "你撤回了一条消息",
        )
        assertTrue(RecallInfoFormatter.canReEditRecalledMessage(selfPlainRecallInfo, selfUin = 762300446L))

        val adminRecalledOwn = fakeMessage(
            senderId = 762300446L,
            content = "被管理员撤回的发言",
            isSelf = true,
            deleted = true,
            recallInfo = """{"time":1795771441354,"operator_id":"管理员(999999)"}""",
        )
        assertFalse(RecallInfoFormatter.canReEditRecalledMessage(adminRecalledOwn, selfUin = 762300446L))

        val otherUserRecalled = fakeMessage(
            senderId = 123456L,
            content = "别人的消息",
            isSelf = false,
            deleted = true,
            recallInfo = """{"time":1795771441354,"operator_id":"别人(123456)"}""",
        )
        assertFalse(RecallInfoFormatter.canReEditRecalledMessage(otherUserRecalled, selfUin = 762300446L))

        val pureImageRecalled = fakeMessage(
            senderId = 762300446L,
            content = "",
            isSelf = true,
            deleted = true,
            files = listOf(MessageFile(type = "image/png", url = "https://example.com/a.png")),
        )
        assertFalse(RecallInfoFormatter.canReEditRecalledMessage(pureImageRecalled, selfUin = 762300446L))

        val placeholderRecalled = fakeMessage(
            senderId = 762300446L,
            content = "你撤回了一条消息",
            isSelf = true,
            deleted = true,
            recallInfo = "你撤回了一条消息",
        )
        assertFalse(RecallInfoFormatter.canReEditRecalledMessage(placeholderRecalled, selfUin = 762300446L))

        val rawJsonFallbackRecalled = fakeMessage(
            senderId = 762300446L,
            content = """{"time":1795771441354,"operator_id":"我自己(762300446)"}""",
            isSelf = true,
            deleted = true,
            recallInfo = """{"time":1795771441354,"operator_id":"我自己(762300446)"}""",
        )
        assertFalse(RecallInfoFormatter.canReEditRecalledMessage(rawJsonFallbackRecalled, selfUin = 762300446L))

        val activeOwnMessage = selfText.copy(deleted = false)
        assertFalse(RecallInfoFormatter.canReEditRecalledMessage(activeOwnMessage, selfUin = 762300446L))
    }

    @Test
    fun detectsAnyMessageRecalledBySelfAccurately() {
        val selfUin = 762300446L
        val ownMsg = fakeMessage(
            senderId = selfUin,
            username = "我",
            content = "发错啦",
            isSelf = true,
            deleted = false,
        )

        // JSON name(qq)
        assertTrue(
            RecallInfoFormatter.isRecalledBySelf(
                ownMsg,
                recallInfo = """{"time":1795771441354,"operator_id":"我自己(762300446)"}""",
                selfUin = selfUin,
            ),
        )
        // JSON pure qq
        assertTrue(
            RecallInfoFormatter.isRecalledBySelf(
                ownMsg,
                recallInfo = """{"time":1795771441354,"operator_id":"762300446"}""",
                selfUin = selfUin,
            ),
        )
        // Plain text
        assertTrue(
            RecallInfoFormatter.isRecalledBySelf(
                ownMsg,
                recallInfo = "你撤回了一条消息",
                selfUin = selfUin,
            ),
        )
        // Admin recalling own message -> false
        assertFalse(
            RecallInfoFormatter.isRecalledBySelf(
                ownMsg,
                recallInfo = """{"time":1795771441354,"operator_id":"管理员(999999)"}""",
                selfUin = selfUin,
            ),
        )
        // Self admin recalling another member's message -> true
        val peerMsg = fakeMessage(
            senderId = 123456L,
            username = "成员",
            content = "别人发的消息",
            isSelf = false,
            deleted = false,
        )
        assertTrue(
            RecallInfoFormatter.isRecalledBySelf(
                peerMsg,
                recallInfo = """{"time":1795771441354,"operator_id":"我自己(762300446)"}""",
                selfUin = selfUin,
            ),
        )
        assertTrue(
            RecallInfoFormatter.isRecalledBySelf(
                peerMsg,
                recallInfo = "你撤回了 成员 的一条消息",
                selfUin = selfUin,
            ),
        )
        // Peer recalling peer's message -> false
        assertFalse(
            RecallInfoFormatter.isRecalledBySelf(
                peerMsg,
                recallInfo = """{"time":1795771441354,"operator_id":"成员(123456)"}""",
                selfUin = selfUin,
            ),
        )
        // Null/empty recallInfo -> false
        assertFalse(RecallInfoFormatter.isRecalledBySelf(ownMsg, recallInfo = null, selfUin = selfUin))
        assertFalse(RecallInfoFormatter.isRecalledBySelf(ownMsg, recallInfo = "", selfUin = selfUin))
        // System message -> false
        assertFalse(
            RecallInfoFormatter.isRecalledBySelf(
                ownMsg.copy(system = true),
                recallInfo = "你撤回了一条消息",
                selfUin = selfUin,
            ),
        )
    }

    @Test
    fun checksReEditOriginalMessageAndBuildsCleanSelfRecallNotice() {
        val selfUin = 762300446L
        val ownText = fakeMessage(
            senderId = selfUin,
            username = "我",
            content = "撤回前原文",
            isSelf = true,
            deleted = false,
        )
        val ownImageOnly = fakeMessage(
            senderId = selfUin,
            username = "我",
            content = "",
            isSelf = true,
            deleted = false,
            files = listOf(MessageFile(type = "image/png", url = "https://example.com/a.png")),
        )
        val peerText = fakeMessage(
            senderId = 123456L,
            username = "成员",
            content = "他人消息",
            isSelf = false,
            deleted = false,
        )

        assertTrue(RecallInfoFormatter.canReEditOriginalMessage(ownText, selfUin))
        assertFalse(RecallInfoFormatter.canReEditOriginalMessage(ownImageOnly, selfUin))
        assertFalse(RecallInfoFormatter.canReEditOriginalMessage(peerText, selfUin))
        assertFalse(RecallInfoFormatter.canReEditOriginalMessage(ownText.copy(system = true), selfUin))

        val ownNotice = RecallInfoFormatter.buildSelfRecallNoticeMessage(-1001L, ownText.copy(code = "{\"k\":1}"), selfUin)
        assertTrue(ownNotice.id.startsWith("recall--1001-"))
        assertTrue(ownNotice.system)
        assertFalse(ownNotice.deleted)
        assertEquals("你撤回了一条消息", ownNotice.content)
        assertEquals(ownText.time, ownNotice.time)
        assertTrue(ownNotice.files.isEmpty())
        assertNull(ownNotice.code)
        assertNull(ownNotice.replyTo)

        val peerNotice = RecallInfoFormatter.buildSelfRecallNoticeMessage(-1001L, peerText, selfUin)
        assertTrue(peerNotice.id.startsWith("recall--1001-"))
        assertTrue(peerNotice.system)
        assertFalse(peerNotice.deleted)
        assertEquals("你撤回了 成员 的一条消息", peerNotice.content)
        assertEquals(peerText.time, peerNotice.time)
        assertTrue(peerNotice.files.isEmpty())
        assertNull(peerNotice.code)
        assertNull(peerNotice.replyTo)
    }

    @Test
    fun evaluatesPerMessageRevealVisibilityAndPreservesState() {
        val hiddenRecalled = fakeMessage(
            content = "撤回前的内容",
            deleted = true,
            recallInfo = "成员 撤回了一条消息",
        )
        val revealedRecalled = hiddenRecalled.copy(reveal = true)
        val emptyRecalled = fakeMessage(
            content = "消息已撤回",
            deleted = true,
            recallInfo = "消息已撤回",
        )
        val systemNotice = fakeMessage(
            content = "你撤回了一条消息",
            deleted = true,
            recallInfo = "你撤回了一条消息",
        ).copy(system = true)

        assertFalse(RecallInfoFormatter.isRecalledContentVisible(hiddenRecalled, antiRecallEnabled = false))
        assertTrue(RecallInfoFormatter.isRecalledContentVisible(hiddenRecalled, antiRecallEnabled = true))
        assertTrue(RecallInfoFormatter.isRecalledContentVisible(revealedRecalled, antiRecallEnabled = false))
        assertFalse(RecallInfoFormatter.isRecalledContentVisible(emptyRecalled.copy(reveal = true), antiRecallEnabled = true))
        assertFalse(RecallInfoFormatter.isRecalledContentVisible(systemNotice.copy(reveal = true), antiRecallEnabled = true))

        assertTrue(RecallInfoFormatter.canRevealRecalledMessage(hiddenRecalled, antiRecallEnabled = false))
        assertFalse(RecallInfoFormatter.canRevealRecalledMessage(hiddenRecalled, antiRecallEnabled = true))
        assertFalse(RecallInfoFormatter.canRevealRecalledMessage(revealedRecalled, antiRecallEnabled = false))
        assertFalse(RecallInfoFormatter.canRevealRecalledMessage(emptyRecalled, antiRecallEnabled = false))
        assertFalse(RecallInfoFormatter.canRevealRecalledMessage(systemNotice, antiRecallEnabled = false))

        assertTrue(RecallInfoFormatter.preserveRevealedState(hiddenRecalled, revealedRecalled).reveal)
        assertFalse(RecallInfoFormatter.preserveRevealedState(hiddenRecalled, hiddenRecalled.copy(deleted = false, reveal = true)).reveal)
    }
}
