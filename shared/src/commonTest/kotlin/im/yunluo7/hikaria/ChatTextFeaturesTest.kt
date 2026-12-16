// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.FormattedSegment
import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.protocol.MarkdownInline
import im.yunluo7.hikaria.protocol.MediaContentHashCache
import im.yunluo7.hikaria.protocol.MediaContentHashLookup
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageRepeatPolicy
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.PanguFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            sendStatus: SendStatus = SendStatus.SENT,
        ) = Message(
            id = id,
            roomId = -1001L,
            senderId = senderId,
            username = if (isSelf) "我" else "U$senderId",
            content = content,
            timestamp = "12:00",
            time = 1000L,
            isSelf = isSelf,
            deleted = deleted,
            system = system,
            files = files,
            sendStatus = sendStatus,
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

        // Self repeats last -> +1 continues on self, then moves to subsequent repeaters
        assertEquals(
            setOf("m3"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 1L, "复读"), msg("m2", 2L, "复读"), msg("m3", 999L, "复读", isSelf = true)),
            ),
        )
        assertEquals(
            setOf("m4"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("m1", 1L, "复读"),
                    msg("m2", 2L, "复读"),
                    msg("m3", 999L, "复读", isSelf = true),
                    msg("m4", 4L, "复读"),
                ),
            ),
        )

        // Self sends first, then friend repeats -> +1 on friend
        assertEquals(
            setOf("m2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 999L, "复读", isSelf = true), msg("m2", 2L, "复读")),
            ),
        )

        // Same-sender spam guard: [Self, Self], [Self(0), Self(999)], [A, Self], [A, B, B]
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 999L, "复读", isSelf = true), msg("m2", 999L, "复读", isSelf = true)),
            ),
        )
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 0L, "复读", isSelf = true), msg("m2", 999L, "复读", isSelf = true)),
            ),
        )
        assertEquals(
            setOf("m2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 1L, "复读"), msg("m2", 999L, "复读", isSelf = true)),
            ),
        )
        assertEquals(
            setOf("m3"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 1L, "复读"), msg("m2", 2L, "复读"), msg("m3", 2L, "复读")),
            ),
        )

        // Tail-only & detached-history rules
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 1L, "复读"), msg("m2", 2L, "复读"), msg("m3", 3L, "打断")),
            ),
        )
        assertEquals(
            setOf("m4"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 1L, "A"), msg("m2", 2L, "A"), msg("m3", 3L, "B"), msg("m4", 4L, "B")),
            ),
        )
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(msg("m1", 1L, "复读"), msg("m2", 2L, "复读")),
                isAtLiveTail = false,
            ),
        )

        // Pending outgoing states: SENDING continues +1; FAILED is skipped; local content:// SENDING is blocked
        assertEquals(
            setOf("pending-101"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("m1", 1L, "复读"),
                    msg("m2", 2L, "复读"),
                    msg("pending-101", 0L, "复读", isSelf = true, sendStatus = SendStatus.SENDING),
                ),
            ),
        )
        assertEquals(
            setOf("m2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("m1", 1L, "复读"),
                    msg("m2", 2L, "复读"),
                    msg("pending-102", 0L, "复读", isSelf = true, sendStatus = SendStatus.FAILED),
                ),
            ),
        )
        val localImg = MessageFile(type = "image/png", url = "content://media/external/images/media/42")
        val remoteImg = MessageFile(type = "image/png", url = "https://example.com/42.png")
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("m1", 1L, "", files = listOf(remoteImg)),
                    msg("m2", 2L, "", files = listOf(remoteImg)),
                    msg("pending-103", 0L, "", isSelf = true, files = listOf(localImg), sendStatus = SendStatus.SENDING),
                ),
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
    fun plusOneNormalizesTextAndMatchesMediaAcrossNtFileIdsAndHashes() {
        fun msg(
            id: String,
            senderId: Long,
            content: String,
            isSelf: Boolean = false,
            files: List<MessageFile> = emptyList(),
        ) = Message(
            id = id,
            roomId = -2002L,
            senderId = senderId,
            username = if (isSelf) "我" else "U$senderId",
            content = content,
            timestamp = "12:00",
            time = 1000L,
            isSelf = isSelf,
            files = files,
        )

        // Text normalization: CRLF/CR, NBSP/zero-width chars, [Face: 14], [QLottie], mentions
        assertEquals(
            setOf("t2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("t1", 1L, "第一行\r\n第二行\u00A0[Face: 14]\u200B"),
                    msg("t2", 2L, "第一行\n第二行 [Face:14]"),
                ),
            ),
        )
        assertEquals(
            setOf("ql2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("ql1", 1L, "[QLottie: 1, 281, 3]"),
                    msg("ql2", 2L, "[QLottie:1,281,3]"),
                ),
            ),
        )
        assertEquals(
            setOf("at2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("at1", 1L, "<IcaAt qq=123>@群名片A</IcaAt> 开会"),
                    msg("at2", 2L, "<IcaAt qq=123>@昵称B</IcaAt> 开会"),
                ),
            ),
        )
        assertEquals(
            setOf("all2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("all1", 1L, "<IcaAt qq=1>@全体成员</IcaAt> 请注意"),
                    msg("all2", 2L, "<IcaAt qq=all>@所有人</IcaAt> 请注意"),
                ),
            ),
        )
        assertEquals(
            setOf("leg2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("leg1", 1L, "<IcalinguaAt qq=456>%E5%BC%A0%E4%B8%89</IcalinguaAt> hi"),
                    msg("leg2", 2L, "<IcaAt qq=456>@张三</IcaAt> hi"),
                ),
            ),
        )

        // Image with MD5 file.name + nt:fileId matches sibling with null file.name + same nt:fileId
        val fWithMd5Name = MessageFile(
            type = "image/jpeg",
            name = "0123456789abcdef0123456789abcdef.jpg",
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EhQSameId&spec=0&rkey=A",
        )
        val fWithoutName = MessageFile(
            type = "image/jpeg",
            name = null,
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EhQSameId&spec=0&rkey=B",
        )
        assertEquals(
            setOf("n2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("n1", 1L, "", files = listOf(fWithMd5Name)),
                    msg("n2", 2L, "", files = listOf(fWithoutName)),
                ),
            ),
        )

        // Transitive partial-metadata chain across distinct NT fileIds via shared MD5 name
        val fOtherFileIdSameMd5 = MessageFile(
            type = "image/jpeg",
            name = "0123456789abcdef0123456789abcdef.jpg",
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EhQOtherId&spec=0&rkey=C",
        )
        assertEquals(
            setOf("chain3"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("chain1", 1L, "", files = listOf(fOtherFileIdSameMd5)),
                    msg("chain2", 2L, "", files = listOf(fWithMd5Name)),
                    msg("chain3", 3L, "", files = listOf(fWithoutName)),
                ),
            ),
        )

        // Distinct NT fileIds matched via cached original MD5 and cached thumbnail MD5
        val diffNt1 = MessageFile(
            type = "image/png",
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EhQUserA&spec=0&rkey=1",
            isFace = true,
        )
        val diffNt2 = MessageFile(
            type = "image/png",
            url = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EhQUserB&spec=0&rkey=2",
            isFace = true,
            summary = "猫猫",
        )
        val origHashLookup = object : MediaContentHashLookup {
            private val md5 = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
            override fun getOriginalMd5(cacheKey: String?, url: String?): String? =
                if (url?.contains("EhQUserA") == true || url?.contains("EhQUserB") == true) md5 else null
            override fun getThumbnailMd5(cacheKey: String?, url: String?): String? = null
        }
        assertEquals(
            setOf("s2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("s1", 1L, "", files = listOf(diffNt1)),
                    msg("s2", 2L, "[动画表情]", files = listOf(diffNt2)),
                ),
                hashLookup = origHashLookup,
            ),
        )
        assertEquals(
            setOf("s3"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("s1", 1L, "", files = listOf(diffNt1)),
                    msg("s2", 2L, "猫猫", files = listOf(diffNt2)),
                    msg("s3", 3L, "", files = listOf(diffNt1)),
                ),
                hashLookup = origHashLookup,
            ),
        )

        // Distinct real captions on the same image do NOT match
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("c1", 1L, "图A", files = listOf(diffNt1)),
                    msg("c2", 2L, "图B", files = listOf(diffNt2)),
                ),
                hashLookup = origHashLookup,
            ),
        )

        // Thumbnail MD5 fallback matches across distinct NT fileIds
        val thumbHashLookup = object : MediaContentHashLookup {
            private val thumbMd5 = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
            override fun getOriginalMd5(cacheKey: String?, url: String?): String? = null
            override fun getThumbnailMd5(cacheKey: String?, url: String?): String? =
                if (url?.contains("EhQUserA") == true || url?.contains("EhQUserB") == true) thumbMd5 else null
        }
        assertEquals(
            setOf("th2"),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("th1", 1L, "", files = listOf(diffNt1)),
                    msg("th2", 2L, "", files = listOf(diffNt2)),
                ),
                hashLookup = thumbHashLookup,
            ),
        )

        // 40-char SHA1 filename must NOT match a 32-char MD5 slice
        val sha1File = MessageFile(
            type = "image/png",
            name = "0123456789abcdef0123456789abcdef01234567.png",
            url = "https://example.com/a.png",
        )
        val md5File = MessageFile(
            type = "image/png",
            name = "0123456789abcdef0123456789abcdef.png",
            url = "https://example.com/b.png",
        )
        assertEquals(
            emptySet<String>(),
            MessageRepeatPolicy.computePlusOneMessageIds(
                listOf(
                    msg("sh1", 1L, "", files = listOf(sha1File)),
                    msg("sh2", 2L, "", files = listOf(md5File)),
                ),
            ),
        )

        // MediaContentHashCache alias & revisionFlow only bump when values change; tailImageMessagesNeedingHash helper
        try {
            MediaContentHashCache.clear()
            val rev0 = MediaContentHashCache.revisionFlow.value
            val key1 = MediaCacheKey.forMessageFile(-2002L, "h1", diffNt1)
            val key2 = MediaCacheKey.forMessageFile(-2002L, "h2", diffNt2)
            val md5Hex = "0123456789abcdef0123456789abcdef"
            MediaContentHashCache.putOriginalMd5(key1, diffNt1.url, md5Hex)
            val rev1 = MediaContentHashCache.revisionFlow.value
            assertTrue(rev1 > rev0)
            MediaContentHashCache.putOriginalMd5(key1, diffNt1.url, md5Hex)
            assertEquals(rev1, MediaContentHashCache.revisionFlow.value)
            MediaContentHashCache.alias(key1, diffNt1.url, key2, diffNt2.url)
            assertTrue(MediaContentHashCache.revisionFlow.value > rev1)
            assertEquals(md5Hex, MediaContentHashCache.getOriginalMd5(key2, diffNt2.url))
            assertFalse(MediaContentHashCache.hasThumbnailMd5(key2, diffNt2.url))

            val tailCandidates = MessageRepeatPolicy.tailImageMessagesNeedingHash(
                listOf(
                    msg("old_img", 1L, "", files = listOf(diffNt1)),
                    msg("txt_break", 2L, "hello"),
                    msg("tail_1", 3L, "", files = listOf(diffNt1)),
                    msg("tail_2", 4L, "", files = listOf(diffNt2)),
                ),
            )
            assertEquals(listOf("tail_2", "tail_1"), tailCandidates.map { it.id })
        } finally {
            MediaContentHashCache.clear()
        }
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
