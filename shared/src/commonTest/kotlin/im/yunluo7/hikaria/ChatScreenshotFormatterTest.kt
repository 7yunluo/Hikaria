// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.protocol.ANONYMOUS_SELF_SENDER_ID
import im.yunluo7.hikaria.protocol.ChatScreenshotFormatter
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import im.yunluo7.hikaria.protocol.ScreenshotSliceSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatScreenshotFormatterTest {

    @Test
    fun alphabetLabelForIndex_generatesExcelStyleLabels() {
        assertEquals("A", ChatScreenshotFormatter.alphabetLabelForIndex(0))
        assertEquals("B", ChatScreenshotFormatter.alphabetLabelForIndex(1))
        assertEquals("Z", ChatScreenshotFormatter.alphabetLabelForIndex(25))
        assertEquals("AA", ChatScreenshotFormatter.alphabetLabelForIndex(26))
        assertEquals("AB", ChatScreenshotFormatter.alphabetLabelForIndex(27))
        assertEquals("A", ChatScreenshotFormatter.alphabetLabelForIndex(-3))
    }

    @Test
    fun prepare_withoutAnonymize_preservesRoomNameAndSenders() {
        val orig = Message(
            id = "m0",
            roomId = -100L,
            senderId = 10001L,
            username = "张三",
            content = "原消息",
            timestamp = "10:00",
            time = 1000L,
        )
        val m1 = Message(
            id = "m1",
            roomId = -100L,
            senderId = 10002L,
            username = "李四",
            content = "回复你",
            timestamp = "10:01",
            time = 2000L,
            replyTo = ReplyPreview(messageId = "m0", username = "张三", content = "原消息"),
        )
        val model = ChatScreenshotFormatter.prepare(
            messages = listOf(m1),
            allMessagesById = mapOf("m0" to orig, "m1" to m1),
            roomName = "测试群",
            isGroup = true,
            selfUin = 99999L,
            selfNick = "我自己",
            anonymize = false,
        )

        assertEquals("测试群", model.headerTitle)
        assertEquals(99999L, model.effectiveSelfUin)
        assertEquals("我自己", model.effectiveSelfNick)
        assertEquals("李四", model.messages.single().username)
        assertEquals(orig, model.originalReplyByMessageId["m1"])
    }

    @Test
    fun prepare_withAnonymize_hidesHeaderAndMapsParticipantsToABC() {
        val mExt = Message(
            id = "ext",
            roomId = -100L,
            senderId = 30003L,
            username = "王五",
            content = "未选中的前置消息",
            timestamp = "09:58",
            time = 500L,
        )
        val m1 = Message(
            id = "m1",
            roomId = -100L,
            senderId = 10001L,
            username = "张三",
            content = "你好 @李四 和 @我自己，发个邮箱 test@张三.com 和 @全体成员",
            timestamp = "10:00",
            time = 1000L,
            role = "admin",
            title = "群头衔",
            roomName = "秘密群",
            recallInfo = "{\"operator_id\":\"10001\"}",
            files = listOf(MessageFile(fid = "f1", name = "pic.png", type = "image/png", url = "https://example.com/1.png")),
        )
        val m2 = Message(
            id = "m2",
            roomId = -100L,
            senderId = 99999L,
            username = "我自己",
            content = "@张三 收到",
            timestamp = "10:01",
            time = 2000L,
            isSelf = true,
            replyTo = ReplyPreview(messageId = "m1", username = "张三", content = "你好 @李四"),
        )
        val m3 = Message(
            id = "m3",
            roomId = -100L,
            senderId = 10002L,
            username = "李四",
            content = "引用群外成员",
            timestamp = "10:02",
            time = 3000L,
            replyTo = ReplyPreview(messageId = "ext", username = "王五", content = "未选中的前置消息"),
        )
        val m4 = Message(
            id = "m4",
            roomId = -100L,
            senderId = 10001L,
            username = "张三",
            content = "引用自己",
            timestamp = "10:03",
            time = 4000L,
            replyTo = ReplyPreview(messageId = "m2", username = "我自己", content = "@张三 收到"),
        )

        val allMap = listOf(mExt, m1, m2, m3, m4).associateBy { it.id }
        val model = ChatScreenshotFormatter.prepare(
            messages = listOf(m1, m2, m3, m4),
            allMessagesById = allMap,
            roomName = "秘密群",
            isGroup = true,
            selfUin = 99999L,
            selfNick = "我自己",
            anonymize = true,
            senderDisplayNameByUin = mapOf(10001L to "张三备注"),
        )

        assertNull(model.headerTitle)
        assertEquals(0L, model.effectiveSelfUin)
        assertEquals("我", model.effectiveSelfNick)

        val out = model.messages
        // m1 -> A
        assertEquals("A", out[0].username)
        assertEquals(1L, out[0].senderId)
        assertNull(out[0].role)
        assertNull(out[0].title)
        assertNull(out[0].roomName)
        assertNull(out[0].recallInfo)
        assertEquals(-100L, out[0].roomId)
        assertEquals("m1", out[0].id)
        assertEquals(1, out[0].files.size)
        assertEquals("你好 @B 和 @我，发个邮箱 test@张三.com 和 @全体成员", out[0].content)

        // m2 -> self
        assertEquals("我", out[1].username)
        assertEquals(ANONYMOUS_SELF_SENDER_ID, out[1].senderId)
        assertEquals("@A 收到", out[1].content)
        assertEquals("A", out[1].replyTo?.username)
        assertEquals(1L, out[1].replyTo?.senderId)
        assertEquals("你好 @B", out[1].replyTo?.content)
        assertEquals("A", model.originalReplyByMessageId["m2"]?.username)

        // m3 -> B, reply to unselected 王五 -> C
        assertEquals("B", out[2].username)
        assertEquals(2L, out[2].senderId)
        assertEquals("C", out[2].replyTo?.username)
        assertEquals(3L, out[2].replyTo?.senderId)
        assertEquals("C", model.originalReplyByMessageId["m3"]?.username)

        // m4 -> A, reply to self -> 我
        assertEquals("A", out[3].username)
        assertEquals(1L, out[3].senderId)
        assertEquals("我", out[3].replyTo?.username)
        assertEquals(ANONYMOUS_SELF_SENDER_ID, out[3].replyTo?.senderId)
    }

    @Test
    fun prepare_withAnonymize_sanitizesStructuredIcaAtLegacyAtAndUnlinkedReplies() {
        val m1 = Message(
            id = "m1",
            roomId = -100L,
            senderId = 10001L,
            username = "张三名片",
            content = "<IcaAt qq=10002>@李四</IcaAt> <IcaAt qq=99999>@我自己</IcaAt> " +
                "<IcalinguaAt qq=40004>%40%E8%B5%B5%E5%85%AD</IcalinguaAt> <IcaAt qq=all>@全体成员</IcaAt>",
            timestamp = "10:00",
            time = 1000L,
        )
        val m2 = Message(
            id = "m2",
            roomId = -100L,
            senderId = 10002L,
            username = "李四",
            content = "<IcaAt qq=10001>@张三真名</IcaAt> 你好@张三真名(@老昵称) @张三真名@李四 " +
                "https://example.com/@user test@bar.com <IcaAt qq=1>@全体成员</IcaAt>",
            timestamp = "10:01",
            time = 2000L,
            // 无 senderId 且 orig 不在 allMessagesById 中的回复，按昵称/群名片匹配同一人
            replyTo = ReplyPreview(
                messageId = "missing_id_1",
                username = "张三真名",
                content = "<IcaAt qq=40004>@赵六</IcaAt> 看看这个",
                senderId = null,
            ),
        )
        val m3 = Message(
            id = "m3",
            roomId = -100L,
            senderId = 10001L,
            username = "张三名片",
            content = "回复自己",
            timestamp = "10:02",
            time = 3000L,
            replyTo = ReplyPreview(
                messageId = "missing_self",
                username = "You",
                content = "我的消息",
                senderId = null,
            ),
        )

        val model = ChatScreenshotFormatter.prepare(
            messages = listOf(m1, m2, m3),
            allMessagesById = mapOf("m1" to m1, "m2" to m2, "m3" to m3),
            roomName = "研发群",
            isGroup = true,
            selfUin = 99999L,
            selfNick = "我自己",
            anonymize = true,
            knownMemberNamesByUin = mapOf(
                10001L to listOf("张三名片", "张三真名"),
                10002L to listOf("李四"),
                40004L to listOf("赵六"),
            ),
        )

        val out1 = model.messages[0]
        val plain1 = MessageFormatter.toPlainPreviewText(out1.content)
        assertFalse(plain1.contains("李四"))
        assertFalse(plain1.contains("我自己"))
        assertFalse(plain1.contains("赵六"))
        assertEquals("@B @我 @C @全体成员", plain1)
        // 验证生成的 <IcaAt qq=...> 不使用 0 或 1（防止触发全体/高亮判断）
        assertFalse(out1.content.contains("qq=0>") || out1.content.contains("qq=1>"))

        val out2 = model.messages[1]
        // 张三真名（uid 10001 -> A）与赵六（uid 40004 -> C）均已先登记，所以未知 @老昵称 顺延为 D
        assertEquals("A", out2.replyTo?.username)
        assertEquals("@C 看看这个", ReplyPreviewFormatter.resolve(out2.replyTo!!).text)
        val plain2 = MessageFormatter.toPlainPreviewText(out2.content)
        assertEquals("@A 你好@A(@D) @A@B https://example.com/@user test@bar.com @全体成员", plain2)

        val out3 = model.messages[2]
        assertEquals("我", out3.replyTo?.username)
    }

    @Test
    fun prepare_withAnonymize_sanitizesForwardCardAndSystemNotice() {
        val fwdJson = """{"app":"com.tencent.multimsg","meta":{"detail":{"resid":"r1","uniseq":"MultiMsg","source":"秘密群聊的聊天记录","summary":"查看 2 条转发消息","news":[{"text":"张三: 找 @李四 聊聊"},{"text":"李四: 好的"}]}}}"""
        val m1 = Message(
            id = "m1",
            roomId = -100L,
            senderId = 10001L,
            username = "张三",
            content = "[Forward: r1]",
            timestamp = "10:00",
            time = 1000L,
            code = fwdJson,
        )
        val m2 = Message(
            id = "m2",
            roomId = -100L,
            senderId = 10002L,
            username = "李四",
            content = "张三 拍了拍 李四",
            timestamp = "10:01",
            time = 2000L,
            system = true,
        )

        val model = ChatScreenshotFormatter.prepare(
            messages = listOf(m1, m2),
            allMessagesById = mapOf("m1" to m1, "m2" to m2),
            roomName = "秘密群聊",
            isGroup = true,
            selfUin = 99999L,
            selfNick = "我自己",
            anonymize = true,
        )

        val card = MessageFormatter.parseForwardCard(model.messages[0].content, model.messages[0].code)
        assertNotNull(card)
        assertEquals("聊天记录", card.title)
        assertEquals(listOf("A: 找 @B 聊聊", "B: 好的"), card.previewLines)

        assertEquals("A 拍了拍 B", model.messages[1].content)
    }

    @Test
    fun prepare_withAnonymize_doesNotChainReplaceAliasesMatchingOtherMemberNames() {
        val m1 = Message(
            id = "m1",
            roomId = -100L,
            senderId = 10001L,
            username = "Alice",
            content = "@Alice 和 @A 都在",
            timestamp = "10:00",
            time = 1000L,
        )
        val m2 = Message(
            id = "m2",
            roomId = -100L,
            senderId = 10002L,
            username = "A",
            content = "收到 @Alice",
            timestamp = "10:01",
            time = 2000L,
        )
        val model = ChatScreenshotFormatter.prepare(
            messages = listOf(m1, m2),
            allMessagesById = mapOf("m1" to m1, "m2" to m2),
            roomName = "测试群",
            isGroup = true,
            selfUin = 99999L,
            selfNick = "我",
            anonymize = true,
        )
        // Alice -> A, A -> B; @Alice must stay @A and @A must become @B without chaining @Alice -> @A -> @B.
        assertEquals("@A 和 @B 都在", model.messages[0].content)
        assertEquals("收到 @A", model.messages[1].content)
    }

    @Test
    fun computeStitchPlan_handlesEmptyNormalAndOversizedInputs() {
        assertNull(ChatScreenshotFormatter.computeStitchPlan(emptyList(), 10, 10))
        assertNull(ChatScreenshotFormatter.computeStitchPlan(listOf(ScreenshotSliceSize(0, 100)), 10, 10))

        val normal = ChatScreenshotFormatter.computeStitchPlan(
            slices = listOf(ScreenshotSliceSize(400, 100), ScreenshotSliceSize(420, 200)),
            topPaddingPx = 12,
            bottomPaddingPx = 14,
        )
        assertNotNull(normal)
        assertEquals(1f, normal.scale)
        assertEquals(420, normal.outputWidth)
        assertEquals(326, normal.outputHeight)
        assertEquals(12, normal.sliceRects[0].top)
        assertEquals(10, normal.sliceRects[0].left)
        assertEquals(112, normal.sliceRects[1].top)
        assertEquals(0, normal.sliceRects[1].left)

        val oversized = ChatScreenshotFormatter.computeStitchPlan(
            slices = List(30) { ScreenshotSliceSize(1000, 1000) },
            topPaddingPx = 0,
            bottomPaddingPx = 0,
            maxHeightPx = 15_000,
            maxTotalPixels = 36_000_000L,
        )
        assertNotNull(oversized)
        assertTrue(oversized.scale < 1f)
        assertTrue(oversized.outputHeight <= 15_000)
        assertTrue(oversized.outputWidth.toLong() * oversized.outputHeight.toLong() <= 36_000_000L)
    }

    @Test
    fun buildScreenshotFileName_respectsAnonymizeFlag() {
        assertEquals(
            "hikaria_chat_123456.png",
            ChatScreenshotFormatter.buildScreenshotFileName("秘密群/测试", anonymize = true, timestampMs = 123456L),
        )
        assertEquals(
            "hikaria_测试群_名_123456.png",
            ChatScreenshotFormatter.buildScreenshotFileName("测试群/名", anonymize = false, timestampMs = 123456L),
        )
    }
}
