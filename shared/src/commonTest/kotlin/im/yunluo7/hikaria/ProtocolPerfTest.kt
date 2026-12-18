// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.protocol.AnimatedEmojiCatalog
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.CloudHistoryPolicy
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.FormattedSegment
import im.yunluo7.hikaria.protocol.GroupAnnouncementClient
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.ImageVisualKind
import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.protocol.MarkdownInline
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageRepeatPolicy
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.PanguFormatter
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import im.yunluo7.hikaria.protocol.ReplyMediaKind
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import im.yunluo7.hikaria.protocol.RoomPreviewReconciler
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.protocol.VoiceAnalysisResult
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.protocol.VoiceWaveformCodec
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.system.measureNanoTime

class ProtocolPerfTest {

    // Exact original 28-regex reference implementation for differential testing.
    private object ReferencePangu {
        private const val CJK =
            "\u2E80-\u2EFF\u2F00-\u2FDF\u3040-\u309F\u30A0-\u30FA\u30FC-\u30FF\u3100-\u312F\u3200-\u32FF\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF"
        private val ANY_CJK = Regex("[$CJK]")
        private val R1 = Regex("([$CJK])[ ]*([:]+|\\.)[ ]*([$CJK])")
        private val R2 = Regex("([$CJK])[ ]*([~!;?,]+)[ ]*")
        private val R3 = Regex("([.]{2,}|\u2026)([$CJK])")
        private val R4 = Regex("([$CJK]):([A-Z0-9()])")
        private val R5 = Regex("([$CJK])([`\"\u05F4])")
        private val R6 = Regex("([`\"\u05F4])([$CJK])")
        private val R7 = Regex("([`\"\u05F4]+)[ ]*(.+?)[ ]*([`\"\u05F4]+)")
        private val R8 = Regex("([$CJK])('[^s])")
        private val R9 = Regex("(')([$CJK])")
        private val R10 = Regex("([A-Za-z0-9$CJK])( )('s)")
        private val R11 = Regex("([$CJK])(#)([$CJK]+)(#)([$CJK])")
        private val R12 = Regex("([$CJK])(#([^ ]))")
        private val R13 = Regex("(([^ ])#)([$CJK])")
        private val R14 = Regex("([$CJK])([+\\-*/=&|<>])([A-Za-z0-9])")
        private val R15 = Regex("([A-Za-z0-9])([+\\-*/=&|<>])([$CJK])")
        private val R16 = Regex("(/)[ ]([a-z\\-_./]+)")
        private val R17 = Regex("([/.])([A-Za-z\\-_./]+) (/)")
        private val R18 = Regex("([$CJK])([(\\[{<>\u201C])")
        private val R19 = Regex("([)\\]}<>\u201D])([$CJK])")
        private val R20 = Regex("([(\\[{<\u201C]+)[ ]*(.+?)[ ]*([)\\]}>\u201D]+)")
        private val R21 = Regex("([A-Za-z0-9$CJK])[ ]*(\u201C)([A-Za-z0-9$CJK\\-_ ]+)(\u201D)")
        private val R22 = Regex("(\u201C)([A-Za-z0-9$CJK\\-_ ]+)(\u201D)[ ]*([A-Za-z0-9$CJK])")
        private val R23 = Regex("([A-Za-z0-9])([(\\[{])")
        private val R24 = Regex("([)\\]}])([A-Za-z0-9])")
        private val R25 = Regex("([$CJK])([A-Za-z\u0370-\u03FF0-9@\\$%\\^&\\*\\-\\+\\\\=\\|/\u00A1-\u00FF\u2150-\u218F\u2700-\u27BF])")
        private val R26 = Regex("([A-Za-z\u0370-\u03FF0-9~\\$%\\^&\\*\\-\\+\\\\=\\|/!;:,\\.?\\u00A1-\\u00FF\u2150-\u218F\u2700-\u27BF])([$CJK])")
        private val R27 = Regex("(%)([A-Za-z])")
        private val R28 = Regex("([ ]*)([\u00B7\u2022\u2027])([ ]*)")

        fun spacing(text: String): String {
            if (text.length <= 1 || !ANY_CJK.containsMatchIn(text)) return text
            var s = text
            s = R1.replace(s) { "${it.groupValues[1]}${PanguFormatter.convertToFullwidth(it.groupValues[2])}${it.groupValues[3]}" }
            s = R2.replace(s) { "${it.groupValues[1]}${PanguFormatter.convertToFullwidth(it.groupValues[2])}" }
            s = R3.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R4.replace(s) { "${it.groupValues[1]}：${it.groupValues[2]}" }
            s = R5.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R6.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R7.replace(s) { "${it.groupValues[1]}${it.groupValues[2]}${it.groupValues[3]}" }
            s = R8.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R9.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R10.replace(s) { "${it.groupValues[1]}'s" }
            s = R11.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}${it.groupValues[3]}${it.groupValues[4]} ${it.groupValues[5]}" }
            s = R12.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R13.replace(s) { "${it.groupValues[1]} ${it.groupValues[3]}" }
            s = R14.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]} ${it.groupValues[3]}" }
            s = R15.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]} ${it.groupValues[3]}" }
            s = R16.replace(s) { "${it.groupValues[1]}${it.groupValues[2]}" }
            s = R17.replace(s) { "${it.groupValues[1]}${it.groupValues[2]}${it.groupValues[3]}" }
            s = R18.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R19.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R20.replace(s) { "${it.groupValues[1]}${it.groupValues[2]}${it.groupValues[3]}" }
            s = R21.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}${it.groupValues[3]}${it.groupValues[4]}" }
            s = R22.replace(s) { "${it.groupValues[1]}${it.groupValues[2]}${it.groupValues[3]} ${it.groupValues[4]}" }
            s = R23.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R24.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R25.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R26.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R27.replace(s) { "${it.groupValues[1]} ${it.groupValues[2]}" }
            s = R28.replace(s) { "・" }
            return s
        }
    }

    @Test
    fun panguFormatterMatchesReferenceExactlyAcrossEdgeCasesAndAccelerates() {
        val samples = listOf(
            "",
            "a",
            "中",
            "Hello, world!",
            "你好世界今天天气真好，我们去吃饭吧！",
            "你好Hello世界123",
            "你好,世界!这是测试?真的:是的;结束~",
            "中文:ABC",
            "中文:123",
            "中文:(测试)",
            "中文:abc",
            "中文.英文",
            "中文.中文",
            "中文..中文",
            "中文...中文",
            "中文…中文",
            "中文+1",
            "1+中文",
            "中文-1*2/3=4&5|6<7>8中文",
            "路径/usr/local/bin正常",
            "路径 /usr/local/bin/ 正常",
            "中文(test)中文",
            "中文[test]中文",
            "中文{test}中文",
            "中文<test>中文",
            "中文<文",
            "中文<>中文",
            "中文( test )中文",
            "test(123)test中文",
            "中文\"quote\"中文",
            "中文\" quote \"中文",
            "中文`code`中文",
            "中文\u201C引号\u201D中文",
            "中文 \u201C引号\u201D 中文",
            "abc\u201Ctest_1-2\u201D中文",
            "中文's测试",
            "中文'hello'测试",
            "Alice 's 中文",
            "中文#标签#中文",
            "中文#tag中文",
            "中 · 文",
            "中 · · 文",
            "中•文‧字",
            "a · b",
            "涨幅50%abc中文",
            "价格\$100元",
            "希腊α中文β测试",
            "符号©中文½测试✂结束",
            "中文@用户123测试",
            "中a中b文",
            "日本語テスト123カタカナABC",
            "第一行ABC\n第二行123",
        )

        for (sample in samples) {
            val expected = ReferencePangu.spacing(sample)
            val actual = PanguFormatter.spacing(sample)
            assertEquals("Pangu mismatch for input: [$sample]", expected, actual)
            // Repeat call hits cache and must still match identically.
            assertEquals("Pangu cached mismatch for input: [$sample]", expected, PanguFormatter.spacing(sample))
        }

        // Microbenchmark: compare uncached-style diverse corpus + hot-loop scrolling.
        val pureCjkCorpus = List(400) { i -> "今天天气真好啊，大家一起去吃午饭吧，第${'零' + (i % 10)}条纯中文消息！" }
        val mixedCorpus = List(400) { i -> "这是第${i}条Kotlin 2.4消息，包含Compose性能测试与Android渲染" }

        // Warmup
        repeat(20) {
            for (s in pureCjkCorpus) PanguFormatter.spacing(s)
            for (s in mixedCorpus) PanguFormatter.spacing(s)
            for (s in mixedCorpus) ReferencePangu.spacing(s)
        }

        val refPureNs = measureNanoTime {
            repeat(10) { for (s in pureCjkCorpus) ReferencePangu.spacing(s) }
        }
        val optPureNs = measureNanoTime {
            repeat(10) { for (s in pureCjkCorpus) PanguFormatter.spacing(s) }
        }
        val refMixedNs = measureNanoTime {
            repeat(10) { for (s in mixedCorpus) ReferencePangu.spacing(s) }
        }
        val optMixedNs = measureNanoTime {
            repeat(10) { for (s in mixedCorpus) PanguFormatter.spacing(s) }
        }
        // Also benchmark cold/uncached unique inputs (100% cache misses) to verify raw algorithmic speedup.
        val coldMixedCorpus = List(2000) { i -> "冷启动测试第${i}条Kotlin消息与Compose组件${i * 7}结束" }
        val refColdNs = measureNanoTime {
            for (s in coldMixedCorpus) ReferencePangu.spacing(s)
        }
        val optColdNs = measureNanoTime {
            for (s in coldMixedCorpus) PanguFormatter.spacing(s)
        }
        println(
            "PanguFormatter perf: pureCJK ref=${refPureNs / 1_000_000.0}ms opt=${optPureNs / 1_000_000.0}ms " +
                "(${String.format(Locale.US, "%.1f", refPureNs.toDouble() / optPureNs.coerceAtLeast(1L))}x), " +
                "mixed(cached) ref=${refMixedNs / 1_000_000.0}ms opt=${optMixedNs / 1_000_000.0}ms " +
                "(${String.format(Locale.US, "%.1f", refMixedNs.toDouble() / optMixedNs.coerceAtLeast(1L))}x), " +
                "mixed(cold-miss) ref=${refColdNs / 1_000_000.0}ms opt=${optColdNs / 1_000_000.0}ms " +
                "(${String.format(Locale.US, "%.1f", refColdNs.toDouble() / optColdNs.coerceAtLeast(1L))}x)",
        )
        assertTrue("Expected optimized Pangu pureCJK to beat reference", optPureNs < refPureNs)
        assertTrue("Expected optimized Pangu mixed to beat reference", optMixedNs < refMixedNs)
        assertTrue("Expected cold-miss optimized Pangu to beat reference", optColdNs < refColdNs)
    }

    @Test
    fun markdownParserFastPathsAndCachingPreserveExactAst() {
        val plain = "这是一条没有任何特殊符号的普通文本消息"
        val plainBlocks = MessageMarkdownParser.parse(plain)
        assertEquals(1, plainBlocks.size)
        val para = plainBlocks[0] as MarkdownBlock.Paragraph
        assertEquals(listOf(MarkdownInline.Text(plain)), para.lines.single())

        val richMd = """
            [](%7B%22version%22%3A2%7D)
            # 性能报告
            > **核心指标**与 `inline` 代码和 ~~旧方案~~
            - 第一项 [文档](https://example.com/doc)
            - 第二项 $\textcolor{#2E7D32}{\textbf{通过}}$
            
            | 模块 | 状态 |
            | --- | :---: |
            | 协议 | OK |
            
            ```kotlin
            val ok = true
            ```
        """.trimIndent()

        val first = MessageMarkdownParser.parse(richMd)
        val second = MessageMarkdownParser.parse(richMd)
        assertSame("Expected cached Markdown AST reuse", first, second)
        assertEquals(first, second)
        assertTrue(MessageMarkdownParser.isSafeTexColor("#E8F5E9"))
        assertTrue(MessageMarkdownParser.isSafeTexColor("red"))
        assertFalse(MessageMarkdownParser.isSafeTexColor("javascript:alert(1)"))
        assertFalse(MessageMarkdownParser.isSafeTexColor("#12345"))

        val cachedNs = measureNanoTime {
            repeat(5_000) {
                MessageMarkdownParser.parse(richMd)
                MessageMarkdownParser.toPlainText(richMd)
            }
        }
        println("MessageMarkdownParser cached 5000x parse+toPlainText: ${cachedNs / 1_000_000.0}ms")
        assertTrue("Cached markdown parse should complete quickly", cachedNs < TimeUnit.SECONDS.toNanos(2))
    }

    @Test
    fun messageTextPostProcessorCachesBlockedRegexAndPreservesIdentityWhenUnchanged() {
        val optsSingle = ChatTextDisplayOptions(panguEnabled = false, blockedWords = listOf("广告"))
        assertEquals("正常消息内容", MessageTextPostProcessor.processPlainText("正常消息内容", optsSingle))
        assertEquals("正常消息内容", MessageTextPostProcessor.processPlainText("正常广告消息广告内容", optsSingle))

        val optsMulti = ChatTextDisplayOptions(panguEnabled = true, blockedWords = listOf("敏感词", "敏感词长"))
        assertEquals("今天 Kotlin 真好用", MessageTextPostProcessor.processPlainText("今天Kotlin敏感词长真好用", optsMulti))

        // Copy-on-write: unchanged segments and markdown AST return the exact same list reference.
        val unchangedSegments = listOf(
            FormattedSegment.Plain("纯中文没有屏蔽词"),
            FormattedSegment.Face(14, "微笑"),
        )
        val afterSegments = MessageTextPostProcessor.processRichSegments(unchangedSegments, optsMulti)
        assertSame(unchangedSegments, afterSegments)

        val unchangedBlocks = MessageMarkdownParser.parse("# 纯中文标题\n\n纯中文段落")
        val afterBlocks = MessageTextPostProcessor.processMarkdownBlocks(unchangedBlocks, optsMulti)
        assertSame(unchangedBlocks, afterBlocks)

        val ns = measureNanoTime {
            repeat(10_000) {
                MessageTextPostProcessor.removeBlockedWords("这是一条普通聊天记录没有任何敏感内容", optsMulti.blockedWords)
            }
        }
        println("MessageTextPostProcessor cached regex 10000x: ${ns / 1_000_000.0}ms")
        assertTrue("Cached blocked-words scan should be fast", ns < TimeUnit.SECONDS.toNanos(2))
    }

    @Test
    fun messageFormatterHotPathsTimestampsAndCatalogsAreExactAndFast() {
        // Dense face catalog lookup matches public maps/sets for all IDs.
        for (id in QqFaceCatalog.availableAssetIds) {
            assertEquals(
                "file:///android_asset/faces/${id.toString().padStart(3, '0')}.webp",
                QqFaceCatalog.assetUri(id),
            )
            assertSame(QqFaceCatalog.assetUri(id), QqFaceCatalog.assetUri(id))
        }
        assertNull(QqFaceCatalog.assetUri(9999))
        assertEquals("[微笑]", MessageFormatter.formatFaceId(14))

        // Standalone face zero-regex parser
        val multiFace = MessageFormatter.parseStandaloneFaceContent("  [Face: 14] [Face:76]  ")
        assertTrue(multiFace is StandaloneFaceContent.Faces)
        assertEquals(listOf(14, 76), (multiFace as StandaloneFaceContent.Faces).faces.map { it.id })
        assertNull(MessageFormatter.parseStandaloneFaceContent("[Face: 14][Face: 14][Face: 14][Face: 14]"))
        assertNull(MessageFormatter.parseStandaloneFaceContent("[Face: 14] extra"))

        // Animated emoji fast-path skips plain CJK and resolves real emojis accurately.
        val plainSegs = MessageFormatter.tokenizeRichText("纯中文聊天消息没有任何表情", tokenizeUnicodeEmoji = true)
        assertEquals(listOf(FormattedSegment.Plain("纯中文聊天消息没有任何表情")), plainSegs)
        val emojiSegs = MessageFormatter.tokenizeRichText("太棒了🔥😂👍", tokenizeUnicodeEmoji = true)
        assertEquals(4, emojiSegs.size)
        assertTrue(emojiSegs[1] is FormattedSegment.UnicodeEmoji)
        assertEquals("1f525", (emojiSegs[1] as FormattedSegment.UnicodeEmoji).codepoint)
        assertFalse(AnimatedEmojiCatalog.containsAnimatedEmoji("© 2026 Hikaria"))

        // XML entity fast paths
        assertSame("plain text", MessageFormatter.encodeXmlEntities("plain text"))
        assertSame("plain text", MessageFormatter.decodeXmlEntities("plain text"))
        assertEquals("a < b & \"c\"", MessageFormatter.decodeXmlEntities("a &lt; b &amp; &quot;c&quot;"))

        // Placeholder localization fast path
        val unchangedTag = "[微笑] 今天不错"
        assertSame(unchangedTag, MessageFormatter.localizePreviewPlaceholders(unchangedTag))
        assertEquals("[图片] [视频] [卡片] 标题", MessageFormatter.localizePreviewPlaceholders("[Image] [Video] [JSON] 标题"))

        // Timestamp formatting parity including custom sub-minute ZoneOffset
        val customZone = ZoneOffset.ofHoursMinutesSeconds(1, 0, 35)
        val sampleMs = 1_765_987_654_000L
        val expectedHms = Instant.ofEpochMilli(sampleMs).atZone(customZone)
            .format(DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US))
        assertEquals(
            expectedHms,
            MessageFormatter.formatMessageTimestamp("", sampleMs, showSeconds = true, zoneId = customZone),
        )
        assertEquals("09:05", MessageFormatter.formatMessageTimestamp("09:05:30", 0L, showSeconds = false))
        assertEquals("09:05:30", MessageFormatter.formatMessageTimestamp("09:05:30", 0L, showSeconds = true))

        val shanghai = ZoneId.of("Asia/Shanghai")
        val tsNs = measureNanoTime {
            repeat(10_000) { i ->
                MessageFormatter.formatRoomListTimestamp(
                    utime = sampleMs - (i % 64) * 3_600_000L,
                    is24Hour = (i and 1) == 0,
                    nowEpochMs = sampleMs,
                    zoneId = shanghai,
                )
            }
        }
        println("MessageFormatter.formatRoomListTimestamp 10000x: ${tsNs / 1_000_000.0}ms")
        assertTrue("Timestamp formatting should be very fast", tsNs < TimeUnit.SECONDS.toNanos(2))
    }

    @Test
    fun replyRecallVisualClassifierAndPoliciesPreserveBehavior() {
        val reply = ReplyPreview(
            messageId = "r1",
            username = "Alice",
            content = "第一行\n  第二行\t测试",
        )
        val r1 = ReplyPreviewFormatter.resolve(reply)
        val r2 = ReplyPreviewFormatter.resolve(reply)
        assertSame("Expected ReplyPreviewFormatter cache hit", r1, r2)
        assertEquals("第一行 第二行 测试", r1.text)
        assertEquals(ReplyMediaKind.NONE, r1.mediaKind)

        val recallJson = """{"operator_id":"Alice(123456)","time":1700000000000}"""
        val p1 = RecallInfoFormatter.parse(recallJson)
        val p2 = RecallInfoFormatter.parse(recallJson)
        assertSame("Expected RecallInfoFormatter cache hit", p1, p2)
        assertEquals("Alice", p1?.operatorName)
        assertEquals("123456", p1?.operatorQq)
        assertTrue(RecallInfoFormatter.isRawRecallInfoJson(recallJson))
        assertFalse(RecallInfoFormatter.isRawRecallInfoJson("{\"foo\":1}"))

        // Visual meta cache dual-map check
        try {
            MediaVisualMetaCache.clear()
            val meta = DecodedMediaMeta(width = 300, height = 300, isAnimated = true, isSticker = true)
            MediaVisualMetaCache.put("k1", "https://example.com/a.gif", meta)
            assertEquals(meta, MediaVisualMetaCache.get("k1", null))
            assertEquals(meta, MediaVisualMetaCache.get(null, "https://example.com/a.gif"))
            val photoFile = MessageFile(type = "image/jpeg", url = "https://example.com/a.jpg", picSubType = 0)
            assertEquals(ImageVisualKind.PHOTO, MessageVisualClassifier.classifyMessageFile(photoFile, 300, 300, true))
        } finally {
            MediaVisualMetaCache.clear()
        }

        // GroupManagementPolicy.extractGroupMessageSeq shares MessageIdMatcher cache
        val groupBytes = ByteArray(21)
        val gid = 123456L
        val seq = 98765L
        groupBytes[0] = ((gid ushr 24) and 0xFF).toByte()
        groupBytes[1] = ((gid ushr 16) and 0xFF).toByte()
        groupBytes[2] = ((gid ushr 8) and 0xFF).toByte()
        groupBytes[3] = (gid and 0xFF).toByte()
        groupBytes[8] = ((seq ushr 24) and 0xFF).toByte()
        groupBytes[9] = ((seq ushr 16) and 0xFF).toByte()
        groupBytes[10] = ((seq ushr 8) and 0xFF).toByte()
        groupBytes[11] = (seq and 0xFF).toByte()
        val encodedId = Base64.getEncoder().encodeToString(groupBytes)
        assertTrue(MessageIdMatcher.isBase64MessageId(encodedId))
        assertEquals(seq, GroupManagementPolicy.extractGroupMessageSeq(encodedId, -gid))
        assertNull(GroupManagementPolicy.extractGroupMessageSeq(encodedId, -(gid + 1)))

        // CloudHistoryPolicy O(N) anchor selection
        val msgs = listOf(
            Message(id = "pending-1", roomId = -1L, senderId = 1L, username = "u", content = "a", timestamp = "10:00", time = 100L),
            Message(id = "sys-1", roomId = -1L, senderId = 0L, username = "", content = "s", timestamp = "10:00", time = 200L, system = true),
            Message(id = "real-2", roomId = -1L, senderId = 2L, username = "u2", content = "b", timestamp = "10:01", time = 400L),
            Message(id = "real-1", roomId = -1L, senderId = 2L, username = "u2", content = "c", timestamp = "10:00", time = 300L),
        )
        assertEquals("real-1", CloudHistoryPolicy.selectOldestAnchorMessageId(msgs))
        assertEquals("10:00", RoomPreviewReconciler.formatShortTimestamp(msgs[0]))

        // GroupAnnouncementClient fast path + decoding
        val plainAnnounce = "普通群公告内容没有任何实体"
        assertSame(plainAnnounce, GroupAnnouncementClient.decodeAnnouncementText(plainAnnounce))
        assertEquals("第一行\n第二行 & \"引号\"", GroupAnnouncementClient.decodeAnnouncementText("第一行<br/>第二行 &amp; &quot;引号&quot;"))
    }

    @Test
    fun bridgeJsonMapperBatchParseAndUrlExtractorsAreExactAndFast() {
        val ntUrl = "https://multimedia.nt.qq.com.cn/download?appid=1407&fileid=EhQTest%2B123&spec=0&rkey=XYZ#frag"
        val ntParams = BridgeJsonMapper.extractNtPicParams(ntUrl)
        assertNotNull(ntParams)
        assertEquals("EhQTest+123", ntParams?.fileId)
        assertEquals("1407", ntParams?.appid)
        assertEquals("EhQTest+123", BridgeJsonMapper.extractNtFileId(ntUrl))
        assertTrue(QqImageUrlPolicy.supportsThumbnailVariant(ntUrl))
        assertEquals("https://h5.qzone.qq.com/", QqImageUrlPolicy.resolveImageReferer("https://group.store.qq.com/test.jpg"))
        assertNull(QqImageUrlPolicy.resolveImageReferer("https://example.com/test.jpg"))

        // Repeat policy fast path + hex32 scanner
        assertEquals("hello world", MessageRepeatPolicy.normalizeTextForRepeat("  hello world  "))

        val batch = JSONArray()
        for (i in 0 until 1000) {
            val obj = JSONObject()
                .put("_id", "msg-$i")
                .put("roomId", -10001L)
                .put("senderId", 10000L + (i % 50))
                .put("username", "User${i % 50}")
                .put("content", if (i % 5 == 0) "[Face: 14] 你好 Kotlin $i" else "普通聊天内容测试 $i")
                .put("timestamp", "12:34:56")
                .put("time", 1_765_987_000_000L + i * 1000L)
            if (i % 4 == 0) {
                obj.put(
                    "files",
                    JSONArray().put(
                        JSONObject()
                            .put("type", "image/jpeg")
                            .put("url", ntUrl)
                            .put("width", 1080)
                            .put("height", 1920)
                            .put("picSubType", if (i % 8 == 0) 1 else 0),
                    ),
                )
            }
            batch.put(obj)
        }

        val parseNs = measureNanoTime {
            val parsed = BridgeJsonMapper.parseMessagesArray(batch, -10001L, 99999L, "http://127.0.0.1:6789")
            assertEquals(1000, parsed.size)
            assertTrue(parsed[0].files.single().isFace)
            assertFalse(parsed[4].files.single().isFace)
            assertTrue(parsed[1].files.isEmpty())
        }
        println("BridgeJsonMapper.parseMessagesArray 1000 messages: ${parseNs / 1_000_000.0}ms")
        assertTrue("Batch parse of 1000 messages should complete quickly", parseNs < TimeUnit.SECONDS.toNanos(2))
    }

    @Test
    fun voiceWaveformCodecDecodesWavAndPartialChunksCleanly() {
        val pcmSamples = ShortArray(2400) { i -> ((i % 200) * 100).toShort() }
        val pcmBytes = VoiceWaveformCodec.pcm16ShortsToBytes(pcmSamples)
        val wavBytes = VoiceWaveformCodec.encodePcm16MonoWav(pcmBytes, sampleRate = 24_000)
        val decoded = VoiceWaveformCodec.parseWavPcm16(wavBytes)
        assertNotNull(decoded)
        assertEquals(24_000, decoded!!.sampleRate)
        assertEquals(pcmSamples.size, decoded.samples.size)
        assertEquals(pcmSamples[123], decoded.samples[123])

        // Partial read without copying oversized capture buffer
        val oversized = ByteArray(pcmBytes.size + 1024)
        System.arraycopy(pcmBytes, 0, oversized, 0, pcmBytes.size)
        val captured = VoiceWaveformCodec.decodeRawCapturedChunkTo24kMonoBytes(
            rawBytes = oversized,
            bytesRead = pcmBytes.size,
            sampleRate = 24_000,
            channels = 1,
        )
        assertEquals(pcmBytes.size, captured.size)

        try {
            VoiceMetadataCache.clear()
            val res = VoiceAnalysisResult(durationMs = 4500L, waveform = listOf(1, 5, 10))
            VoiceMetadataCache.put("vk1", "https://example.com/v.amr", res)
            assertEquals(res, VoiceMetadataCache.get("vk1", null))
            assertEquals(res, VoiceMetadataCache.get(null, "https://example.com/v.amr"))
        } finally {
            VoiceMetadataCache.clear()
        }
    }

    @Test
    fun cachesAreThreadSafeUnderConcurrentEviction() {
        val pool = Executors.newFixedThreadPool(8)
        try {
            val tasks = (0 until 8).map { workerId ->
                Callable {
                    for (i in 0 until 800) {
                        val text = "线程${workerId}测试Kotlin${i % 300}消息"
                        assertEquals("线程 $workerId 测试 Kotlin${i % 300} 消息", PanguFormatter.spacing(text))
                        val segs = MessageFormatter.tokenizeRichText("消息$workerId [Face: 14] $i", tokenizeUnicodeEmoji = true)
                        assertEquals(3, segs.size)
                        val blocks = MessageMarkdownParser.parse("# 标题$workerId\n正文**$i**")
                        assertEquals(2, blocks.size)
                    }
                    true
                }
            }
            val futures = pool.invokeAll(tasks)
            for (f in futures) {
                assertTrue(f.get(30, TimeUnit.SECONDS))
            }
        } finally {
            pool.shutdownNow()
        }
    }
}
