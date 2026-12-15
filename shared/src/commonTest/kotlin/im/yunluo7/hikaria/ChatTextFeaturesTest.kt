// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.FormattedSegment
import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.protocol.MarkdownInline
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageRepeatPolicy
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.PanguFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTextFeaturesTest {

    @Test
    fun panguFormatterFollowsStandardRules() {
        assertEquals("你好 Hello 世界 123", PanguFormatter.spacing("你好Hello世界123"))
        assertEquals("你好，世界！这是测试？真的：是的", PanguFormatter.spacing("你好,世界!这是测试?真的:是的"))
        assertEquals("中文：ABC", PanguFormatter.spacing("中文:ABC"))
        assertEquals("中文 + 1", PanguFormatter.spacing("中文+1"))
        assertEquals("1 + 中文", PanguFormatter.spacing("1+中文"))
        assertEquals("路径 /usr/local/bin 正常", PanguFormatter.spacing("路径/usr/local/bin正常"))
        assertEquals("中文 (test) 中文", PanguFormatter.spacing("中文(test)中文"))
        assertEquals("中文 \"quote\" 中文", PanguFormatter.spacing("中文\"quote\"中文"))
        assertEquals("中文's 测试", PanguFormatter.spacing("中文's测试"))
        assertEquals("中・文", PanguFormatter.spacing("中 · 文"))
        assertEquals("a · b", PanguFormatter.spacing("a · b"))
        assertEquals("第一行 ABC\n第二行 123", PanguFormatter.spacing("第一行ABC\n第二行123"))
        assertEquals("Hello, world!", PanguFormatter.spacing("Hello, world!"))
        assertEquals("价格 \$100 元", PanguFormatter.spacing("价格\$100元"))
        assertEquals("你好——世界", PanguFormatter.spacing("你好——世界"))
    }

    @Test
    fun blockedWordsStripFromChatTextBeforePangu() {
        val opts = ChatTextDisplayOptions(
            panguEnabled = false,
            blockedWords = listOf("可惜"),
        )
        assertEquals("那真的很了", MessageTextPostProcessor.processPlainText("那真的很可惜了", opts))

        val overlapping = ChatTextDisplayOptions(
            panguEnabled = false,
            blockedWords = listOf("可惜", "可惜了"),
        )
        assertEquals("那真的很", MessageTextPostProcessor.processPlainText("那真的很可惜了", overlapping))

        val combined = ChatTextDisplayOptions(
            panguEnabled = true,
            blockedWords = listOf("可惜"),
        )
        assertEquals("今天 Kotlin 真好用", MessageTextPostProcessor.processPlainText("今天Kotlin可惜真好用", combined))
    }

    @Test
    fun richSegmentsAndMarkdownPreserveSpecialTokensAndCode() {
        val opts = ChatTextDisplayOptions(
            panguEnabled = true,
            blockedWords = listOf("bad"),
        )
        val segments = MessageFormatter.tokenizeRichText(
            "看看<IcaAt qq=12345>Alice</IcaAt>发的bad链接https://example.com/bad?q=1和[Face: 76]",
        )
        val processed = MessageTextPostProcessor.processRichSegments(segments, opts)
        assertEquals(6, processed.size)
        assertEquals("看看", (processed[0] as FormattedSegment.Plain).text)
        assertEquals("@Alice", (processed[1] as FormattedSegment.Mention).display)
        assertEquals("发的链接", (processed[2] as FormattedSegment.Plain).text)
        assertEquals("https://example.com/bad?q=1", (processed[3] as FormattedSegment.Link).url)
        assertEquals("和", (processed[4] as FormattedSegment.Plain).text)
        assertEquals(76, (processed[5] as FormattedSegment.Face).id)

        val md = "这是bad文本 `badCode` [链接bad](https://example.com/bad)\n\n```kotlin\nval bad = 1\n```"
        val blocks = MessageTextPostProcessor.processMarkdownBlocks(MessageMarkdownParser.parse(md), opts)
        val para = blocks.filterIsInstance<MarkdownBlock.Paragraph>().first()
        val line = para.lines.first()
        assertEquals("这是文本 ", (line[0] as MarkdownInline.Text).text)
        assertEquals("badCode", (line[1] as MarkdownInline.Code).code)
        val link = line[3] as MarkdownInline.Link
        assertEquals("链接", (link.label.first() as MarkdownInline.Text).text)
        assertEquals("https://example.com/bad", link.url)
        val codeBlock = blocks.filterIsInstance<MarkdownBlock.CodeBlock>().first()
        assertTrue(codeBlock.code.contains("val bad = 1"))
    }

    @Test
    fun plusOneDetectsConsecutiveRepeatsFromDistinctSenders() {
        fun msg(
            id: String,
            senderId: Long,
            content: String,
            isSelf: Boolean = false,
            deleted: Boolean = false,
            system: Boolean = false,
            files: List<MessageFile> = emptyList(),
        ) = Message(
            id = id,
            roomId = -1001L,
            senderId = senderId,
            username = "U$senderId",
            content = content,
            timestamp = "12:00",
            time = 1000L,
            isSelf = isSelf,
            deleted = deleted,
            system = system,
            files = files,
        )

        // Single message -> no +1
        assertEquals(emptySet<String>(), MessageRepeatPolicy.computePlusOneMessageIds(listOf(msg("m1", 1L, "复读"))))

        // Two distinct non-self senders -> +1 on latest
        assertEquals(
            setOf("m2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 1L, "复读"), msg("m2", 2L, "复读")),
            ),
        )

        // Three consecutive repeats -> +1 on latest only
        assertEquals(
            setOf("m3"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 1L, "复读"), msg("m2", 2L, "复读"), msg("m3", 3L, "复读")),
            ),
        )

        // Same sender twice -> no +1
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 1L, "复读"), msg("m2", 1L, "复读")),
            ),
        )

        // Self repeats last -> no +1 on self and previous m2 loses +1
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 1L, "复读"), msg("m2", 2L, "复读"), msg("m3", 999L, "复读", isSelf = true)),
            ),
        )

        // Self sends first, then friend repeats -> +1 on friend
        assertEquals(
            setOf("m2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 999L, "复读", isSelf = true), msg("m2", 2L, "复读")),
            ),
        )

        // Image repeat with same NT fileId but different rkey query parameters
        val img1 = MessageFile(
            type = "image/png",
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EhQ12345&spec=0&rkey=AAA",
        )
        val img2 = MessageFile(
            type = "image/png",
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EhQ12345&spec=0&rkey=BBB",
        )
        assertEquals(
            setOf("img2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("img1", 1L, "", files = listOf(img1)),
                    msg("img2", 2L, "", files = listOf(img2)),
                ),
            ),
        )

        // System / deleted message breaks streak
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("m1", 1L, "复读"),
                    msg("sys", 0L, "某人撤回了一条消息", system = true),
                    msg("m2", 2L, "复读"),
                ),
            ),
        )

        // Unrepeatable video message -> no +1
        val vid = MessageFile(type = "video/mp4", url = "https://example.com/a.mp4")
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("v1", 1L, "", files = listOf(vid)),
                    msg("v2", 2L, "", files = listOf(vid)),
                ),
            ),
        )
    }

    @Test
    fun messageFormatterTreatsBridgeAllMentionSentinelOneAsAtAll() {
        val segments = MessageFormatter.tokenizeRichText("<IcaAt qq=1>@全体成员</IcaAt> hello")
        assertTrue(segments.firstOrNull() is FormattedSegment.Mention)
        val mentionSeg = segments.first() as FormattedSegment.Mention
        assertEquals(0L, mentionSeg.qq)
        assertEquals("@全体成员", mentionSeg.display)

        val (editable, mentions) = MessageFormatter.extractEditableTextAndMentions("<IcaAt qq=1>@全体成员</IcaAt> 请注意")
        assertEquals("@全体成员 请注意", editable)
        assertEquals(1, mentions.size)
        assertTrue(mentions[0].isAll)
        assertEquals(null, mentions[0].userId)

        assertTrue(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "<IcaAt qq=all>@所有人</IcaAt> 开会",
                incomingContent = "<IcaAt qq=1>@全体成员</IcaAt> 开会",
            ),
        )
    }

    @Test
    fun stripAtMarkupWithOrderShiftDoesNotRescanDecodedNicknames() {
        val raw = "<IcaAt qq=999>&lt;IcaAt qq=1&gt;x&lt;/IcaAt&gt;</IcaAt> hi"
        val (plain, shifted) = MessageFormatter.stripAtMarkupWithOrderShift(raw, listOf(raw.length))
        assertEquals("@<IcaAt qq=1>x</IcaAt> hi", plain)
        assertEquals(listOf(plain.length), shifted)
    }
}
