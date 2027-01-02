// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.MarkdownAlertKind
import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.protocol.MarkdownCodeHighlighter
import im.yunluo7.hikaria.protocol.MarkdownCodeTokenKind
import im.yunluo7.hikaria.protocol.MarkdownInline
import im.yunluo7.hikaria.protocol.MarkdownTableAlignment
import im.yunluo7.hikaria.protocol.MarkdownTableLayoutMath
import im.yunluo7.hikaria.protocol.MarkdownTexAccent
import im.yunluo7.hikaria.protocol.MarkdownTexMatrixAlignment
import im.yunluo7.hikaria.protocol.MarkdownTexNode
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageMarkdownParserTest {

    @Test
    fun parsesQqMarkdownCardAndHidesVersionMetadataLine() {
        val source = """
            [](%7B%22version%22%3A2%7D)
            # 邦邦咔邦，老师您好
              > ![img #480px #270px](https://example.com/card.png)
              > ➢ [🎶心奈唱歌表情包](mqqapi://aio/inlinecmd?command=%2F%E5%BF%83%E5%A5%88%E5%94%B1%E6%AD%8C&enter=false&reply=true)
        """.trimIndent()

        val blocks = MessageMarkdownParser.parse(source)
        assertEquals(2, blocks.size)

        val heading = blocks[0] as MarkdownBlock.Heading
        assertEquals(1, heading.level)
        assertEquals(listOf(MarkdownInline.Text("邦邦咔邦，老师您好")), heading.inlines)

        val quote = blocks[1] as MarkdownBlock.BlockQuote
        assertEquals(1, quote.blocks.size)
        val para = quote.blocks[0] as MarkdownBlock.Paragraph
        assertEquals(2, para.lines.size)

        val img = para.lines[0].single() as MarkdownInline.Image
        assertEquals("img", img.alt)
        assertEquals("https://example.com/card.png", img.url)
        assertEquals(480, img.widthPx)
        assertEquals(270, img.heightPx)

        val link = para.lines[1].last() as MarkdownInline.Link
        assertEquals(
            "mqqapi://aio/inlinecmd?command=%2F%E5%BF%83%E5%A5%88%E5%94%B1%E6%AD%8C&enter=false&reply=true",
            link.url,
        )
        assertEquals(listOf(MarkdownInline.Text("🎶心奈唱歌表情包")), link.label)
        assertFalse(MessageMarkdownParser.toPlainText(source).contains("version"))
    }

    @Test
    fun parsesAllSupportedInlineFormattingAndEscapes() {
        val source = """
            # 一级标题
            ## 二级标题
            **加粗** __下划线加粗__ _斜体_ *星号斜体* ***加粗斜体*** ~~删除线~~ `inline` \*转义\*
            <https://doc.qq.com>
            ***
        """.trimIndent()

        val blocks = MessageMarkdownParser.parse(source)
        assertEquals(4, blocks.size)
        assertEquals(1, (blocks[0] as MarkdownBlock.Heading).level)
        assertEquals(2, (blocks[1] as MarkdownBlock.Heading).level)
        assertTrue(blocks[3] is MarkdownBlock.HorizontalRule)

        val para = blocks[2] as MarkdownBlock.Paragraph
        assertEquals(2, para.lines.size)
        val firstLine = para.lines[0]
        assertTrue(firstLine.any { it is MarkdownInline.Bold && it.children == listOf(MarkdownInline.Text("加粗")) })
        assertTrue(firstLine.any { it is MarkdownInline.BoldUnderline && it.children == listOf(MarkdownInline.Text("下划线加粗")) })
        assertTrue(firstLine.any { it is MarkdownInline.Italic && it.children == listOf(MarkdownInline.Text("斜体")) })
        assertTrue(firstLine.any { it is MarkdownInline.Italic && it.children == listOf(MarkdownInline.Text("星号斜体")) })
        assertTrue(firstLine.any { it is MarkdownInline.BoldItalic && it.children == listOf(MarkdownInline.Text("加粗斜体")) })
        assertTrue(firstLine.any { it is MarkdownInline.Strikethrough && it.children == listOf(MarkdownInline.Text("删除线")) })
        assertTrue(firstLine.any { it is MarkdownInline.Code && it.code == "inline" })
        assertTrue(firstLine.any { it is MarkdownInline.Text && it.text.contains("*转义*") })

        val autolink = para.lines[1].single() as MarkdownInline.Link
        assertEquals("https://doc.qq.com", autolink.url)
    }

    @Test
    fun parsesOrderedUnorderedNestedListsAndContinuationLines() {
        val source = """
            1. 第一项
                续行内容
                - 子项一
                - 子项二
            2. 第二项
                1. 有序子项
        """.trimIndent()

        val blocks = MessageMarkdownParser.parse(source)
        assertEquals(1, blocks.size)
        val list = blocks[0] as MarkdownBlock.BulletList
        assertTrue(list.ordered)
        assertEquals(1, list.startNumber)
        assertEquals(2, list.items.size)

        val firstItem = list.items[0]
        assertEquals(2, firstItem.lines.size)
        assertEquals(listOf(MarkdownInline.Text("第一项")), firstItem.lines[0])
        assertEquals(listOf(MarkdownInline.Text("续行内容")), firstItem.lines[1])
        assertEquals(1, firstItem.nestedLists.size)
        assertFalse(firstItem.nestedLists[0].ordered)
        assertEquals(2, firstItem.nestedLists[0].items.size)

        val secondItem = list.items[1]
        assertEquals(1, secondItem.nestedLists.size)
        assertTrue(secondItem.nestedLists[0].ordered)
        assertEquals(listOf(MarkdownInline.Text("有序子项")), secondItem.nestedLists[0].items[0].lines[0])
    }

    @Test
    fun rendersMarkdownForRevealedRecalledMessageWithoutGlobalAntiRecall() {
        val recalledMarkdown = Message(
            id = "md-recalled",
            roomId = -1001L,
            senderId = 42L,
            username = "Alice",
            content = "# 标题\n**加粗**",
            timestamp = "12:00",
            time = 1000L,
            deleted = true,
            reveal = false,
            recallInfo = "Alice 撤回了一条消息",
            isMarkdown = true,
        )
        assertFalse(MessageMarkdownParser.canRenderMessageAsMarkdown(recalledMarkdown, antiRecallEnabled = false))
        assertTrue(MessageMarkdownParser.canRenderMessageAsMarkdown(recalledMarkdown.copy(reveal = true), antiRecallEnabled = false))
        assertTrue(MessageMarkdownParser.canRenderMessageAsMarkdown(recalledMarkdown, antiRecallEnabled = true))
    }

    @Test
    fun parsesFencedCodeBlocksPreservingIndentationAndIgnoringInnerMarkdown() {
        val backtickSource = "```ts\nfunction example() {\n\tconst value = \"<tag>\"\n    return **value**\n}\n```"
        val backtickBlocks = MessageMarkdownParser.parse(backtickSource)
        assertEquals(1, backtickBlocks.size)
        val codeBlock = backtickBlocks[0] as MarkdownBlock.CodeBlock
        assertEquals("ts", codeBlock.language)
        assertEquals("function example() {\n\tconst value = \"<tag>\"\n    return **value**\n}", codeBlock.code)

        val tildeSource = "~~~\n# not a heading\n~~~"
        val tildeBlocks = MessageMarkdownParser.parse(tildeSource)
        assertEquals(1, tildeBlocks.size)
        val tildeCode = tildeBlocks[0] as MarkdownBlock.CodeBlock
        assertEquals("", tildeCode.language)
        assertEquals("# not a heading", tildeCode.code)
    }

    @Test
    fun parsesPipeTables() {
        val source = """
            | 名称 | **状态** | 说明 |
            | --- | :---: | ---: |
            | A | `OK` | 第一行 |
            | B | 失败 | 第二行 |
        """.trimIndent()

        val blocks = MessageMarkdownParser.parse(source)
        assertEquals(1, blocks.size)
        val table = blocks[0] as MarkdownBlock.Table
        assertEquals(3, table.headers.size)
        assertEquals(listOf(MarkdownInline.Text("名称")), table.headers[0])
        assertEquals(listOf(MarkdownInline.Bold(listOf(MarkdownInline.Text("状态")))), table.headers[1])
        assertEquals(2, table.rows.size)
        assertEquals(listOf(MarkdownInline.Code("OK")), table.rows[0][1])
        assertEquals(listOf(MarkdownInline.Text("第二行")), table.rows[1][2])
    }

    @Test
    fun parsesQqTexColorsBoldTinyDisplayAndInlineMath() {
        val source = """
            [](%7B%22version%22%3A2%7D)
            $$\colorbox{#E8F5E9}{\textcolor{#2E7D32}{\textbf{ 🎣 已收竿 }}}$$
            抛竿14次 | $\textcolor{#2E7D32}{\textbf{✅钓获14条}}$ | 状态:$$\colorbox{#F5F5F5}{\textcolor{#424242}{\textbf{⏸ 空闲}}}$$
            $\tiny{小字}$ / $\tiny 后续小字$
            行内 $\frac{-b \pm \sqrt{b^2-4ac}}{2a}$ 与 \(\alpha_1^2 + \beta^2\)
            \[
            S_n = \sum_{i=1}^{n} i
            \]
        """.trimIndent()

        val blocks = MessageMarkdownParser.parse(source)
        val display0 = blocks[0] as MarkdownBlock.DisplayMath
        val outerBox = display0.nodes.single() as MarkdownTexNode.Styled
        assertEquals("#E8F5E9", outerBox.backgroundColor)
        val innerColor = outerBox.children.single() as MarkdownTexNode.Styled
        assertEquals("#2E7D32", innerColor.textColor)
        val innerBold = innerColor.children.single() as MarkdownTexNode.Styled
        assertTrue(innerBold.bold)
        assertEquals("🎣 已收竿", MessageMarkdownParser.texNodesToPlainText(innerBold.children).trim())

        val para = blocks[1] as MarkdownBlock.Paragraph
        assertEquals(3, para.lines.size)
        val line1Maths = para.lines[0].filterIsInstance<MarkdownInline.InlineMath>()
        assertEquals(2, line1Maths.size)
        assertEquals("✅钓获14条", MessageMarkdownParser.texNodesToPlainText(line1Maths[0].nodes))
        assertEquals("⏸ 空闲", MessageMarkdownParser.texNodesToPlainText(line1Maths[1].nodes).trim())

        val line2Maths = para.lines[1].filterIsInstance<MarkdownInline.InlineMath>()
        assertEquals(2, line2Maths.size)
        val tinyGrouped = line2Maths[0].nodes.single() as MarkdownTexNode.Styled
        assertEquals(0.72f, tinyGrouped.sizeScale)
        assertEquals("小字", MessageMarkdownParser.texNodesToPlainText(tinyGrouped.children))
        val tinyDecl = line2Maths[1].nodes.single() as MarkdownTexNode.Styled
        assertEquals(0.72f, tinyDecl.sizeScale)
        assertEquals("后续小字", MessageMarkdownParser.texNodesToPlainText(tinyDecl.children))

        val line3Maths = para.lines[2].filterIsInstance<MarkdownInline.InlineMath>()
        assertEquals(2, line3Maths.size)
        val quadPlain = MessageMarkdownParser.texNodesToPlainText(line3Maths[0].nodes)
        assertTrue(quadPlain.contains("±"))
        assertTrue(quadPlain.contains("√("))
        val greekPlain = MessageMarkdownParser.texNodesToPlainText(line3Maths[1].nodes)
        assertTrue(greekPlain.contains("α₁²"))
        assertTrue(greekPlain.contains("β²"))

        val displayEnd = blocks[2] as MarkdownBlock.DisplayMath
        val sumPlain = MessageMarkdownParser.texNodesToPlainText(displayEnd.nodes)
        assertTrue(sumPlain.contains("∑"))
        assertTrue(sumPlain.contains("Sₙ"))
    }

    @Test
    fun keepsUnmatchedDoubleDollarAndRejectsUnsafeTexAndUrls() {
        val unmatchedInput = "状态:\$\$未完成"
        val unmatched = MessageMarkdownParser.parse(unmatchedInput)
        val unmatchedPara = unmatched.single() as MarkdownBlock.Paragraph
        assertEquals(listOf(MarkdownInline.Text(unmatchedInput)), unmatchedPara.lines[0])

        val unsafeTex = MessageMarkdownParser.parse(
            """$\textcolor{javascript:alert(1)}{安全文本}$ $\href{javascript:alert(1)}{危险链接}$""",
        )
        val unsafeTexPara = unsafeTex.single() as MarkdownBlock.Paragraph
        val texMaths = unsafeTexPara.lines[0].filterIsInstance<MarkdownInline.InlineMath>()
        assertEquals(2, texMaths.size)
        assertTrue(texMaths[0].nodes.none { it is MarkdownTexNode.Styled && it.textColor != null })
        assertEquals("安全文本", MessageMarkdownParser.texNodesToPlainText(texMaths[0].nodes))
        assertEquals("危险链接", MessageMarkdownParser.texNodesToPlainText(texMaths[1].nodes))

        val unsafeLinks = MessageMarkdownParser.parse(
            """[危险](javascript:alert(1)) ![图片](data:image/svg+xml,bad)""",
        )
        val linkPara = unsafeLinks.single() as MarkdownBlock.Paragraph
        assertTrue(linkPara.lines[0].none { it is MarkdownInline.Link || it is MarkdownInline.Image })
        assertEquals("危险 图片", MessageMarkdownParser.toPlainText("[危险](javascript:alert(1)) ![图片](data:image/svg+xml,bad)"))
        assertNull(MessageMarkdownParser.sanitizeUrl("javascript:alert(1)", imageOnly = false))
        assertNull(MessageMarkdownParser.sanitizeUrl("data:image/png;base64,abc", imageOnly = true))
    }

    @Test
    fun formatsPlainPreviewTextForMarkdownAndMetadataLines() {
        val mdSource = """
            [](%7B%22version%22%3A2%7D)
            # 每日战报
            > ![封面 #400px #200px](https://example.com/a.png)
            **状态**：$\textcolor{#2E7D32}{\textbf{正常}}$ [查看详情](https://example.com)
        """.trimIndent()

        val preview = MessageFormatter.toPlainPreviewText(mdSource, isMarkdown = true)
        assertFalse(preview.contains("version"))
        assertFalse(preview.contains("**"))
        assertFalse(preview.contains("\\textcolor"))
        assertTrue(preview.contains("每日战报"))
        assertTrue(preview.contains("[封面]"))
        assertTrue(preview.contains("状态：正常 查看详情"))

        // Non-markdown messages still strip QQ metadata lines without stripping literal asterisks
        assertEquals(
            "*保留星号*",
            MessageFormatter.toPlainPreviewText("[](%7B%22version%22%3A2%7D)\n*保留星号*", isMarkdown = false),
        )
    }

    @Test
    fun fixesBalancedBracketsIntrawordUnderscoresSqrtIndexAndMetadataFastPath() {
        // Unlinked [图片] before real markdown link should stay plain text rather than greedily spanning across brackets
        val photoThenLink = MessageMarkdownParser.parse("[图片] [查看](https://example.com)")
        val para1 = photoThenLink.single() as MarkdownBlock.Paragraph
        assertEquals(
            listOf(
                MarkdownInline.Text("[图片] "),
                MarkdownInline.Link(listOf(MarkdownInline.Text("查看")), "https://example.com"),
            ),
            para1.lines[0],
        )

        // Nested image link inside outer link must balance inner [] instead of stopping early
        val nested = MessageMarkdownParser.parse("[![img](https://example.com/a.png)](https://example.com/b)")
        val para2 = nested.single() as MarkdownBlock.Paragraph
        assertTrue(para2.lines[0].any { it is MarkdownInline.Link && it.url == "https://example.com/b" })

        // CommonMark intraword underscores should remain literal text, not italics
        val intraword = MessageMarkdownParser.parse("snake_case_var and foo__bar__baz")
        val para3 = intraword.single() as MarkdownBlock.Paragraph
        assertEquals(listOf(MarkdownInline.Text("snake_case_var and foo__bar__baz")), para3.lines[0])

        // Non-numeric \sqrt[k]{x} index should preserve 'k' rather than rendering "null"
        val sqrtMath = MessageMarkdownParser.parse("""$\sqrt[k]{x}$""")
        val sqrtInline = (sqrtMath.single() as MarkdownBlock.Paragraph).lines[0].single() as MarkdownInline.InlineMath
        val sqrtPlain = MessageMarkdownParser.texNodesToPlainText(sqrtInline.nodes)
        assertFalse(sqrtPlain.contains("null"))
        assertTrue(sqrtPlain.contains("k"))

        // stripMetadataLines fast path when no "](" is present returns identical string
        val plain = "第一行普通消息\n第二行没有链接"
        assertEquals(plain, MessageMarkdownParser.stripMetadataLines(plain))
    }

    @Test
    fun parsesTableAlignmentsCodePipesShortDashesAndTaskLists() {
        val source = """
            | 项 | 读数 | 数值 |
            | -- | :---: | ---: |
            | 管道 | `a | b` | 42 |
            - [ ] 待办任务
            - [x] 已完成任务
        """.trimIndent()

        val blocks = MessageMarkdownParser.parse(source)
        assertEquals(2, blocks.size)

        val table = blocks[0] as MarkdownBlock.Table
        assertEquals(
            listOf(
                MarkdownTableAlignment.LEFT,
                MarkdownTableAlignment.CENTER,
                MarkdownTableAlignment.RIGHT,
            ),
            table.alignments,
        )
        assertEquals(1, table.rows.size)
        assertEquals(listOf(MarkdownInline.Code("a | b")), table.rows[0][1])
        assertEquals(listOf(MarkdownInline.Text("42")), table.rows[0][2])

        val list = blocks[1] as MarkdownBlock.BulletList
        assertEquals(2, list.items.size)
        assertEquals(false, list.items[0].checked)
        assertEquals(true, list.items[1].checked)
        assertEquals(listOf(MarkdownInline.Text("待办任务")), list.items[0].lines[0])
        assertTrue(MessageMarkdownParser.toPlainText(source).contains("☑ 已完成任务"))
        assertTrue(MessageMarkdownParser.toPlainText(source).contains("☐ 待办任务"))
    }

    @Test
    fun computesAdaptiveTableColumnWidthsAndCodeHighlightTokens() {
        // Tiny table stays compact without over-stretching
        val tiny = MarkdownTableLayoutMath.computeColumnWidths(
            naturalWidthsPx = intArrayOf(60, 70),
            availableInnerWidthPx = 640,
            minColumnWidthPx = 52,
            softMinColumnWidthPx = 104,
            maxScrollColumnWidthPx = 360,
        )
        assertEquals(60, tiny[0])
        assertEquals(70, tiny[1])

        // Medium key-value table fills available bubble width while keeping label column compact
        val cpuTable = MarkdownTableLayoutMath.computeColumnWidths(
            naturalWidthsPx = intArrayOf(58, 380),
            availableInnerWidthPx = 640,
            minColumnWidthPx = 52,
            softMinColumnWidthPx = 104,
            maxScrollColumnWidthPx = 360,
        )
        assertEquals(640, cpuTable.sum())
        assertTrue("compact label column should stay narrow", cpuTable[0] < 120)
        assertTrue("value column should absorb remaining width", cpuTable[1] > 500)

        // Mobile narrow screen fits 2-column table without forcing horizontal scroll
        val mobile = MarkdownTableLayoutMath.computeColumnWidths(
            naturalWidthsPx = intArrayOf(56, 380),
            availableInnerWidthPx = 290,
            minColumnWidthPx = 48,
            softMinColumnWidthPx = 88,
            maxScrollColumnWidthPx = 260,
        )
        assertEquals(290, mobile.sum())
        assertEquals(56, mobile[0])
        assertEquals(234, mobile[1])

        // Many-column wide table falls back to readable scroll column widths
        val wideMulti = MarkdownTableLayoutMath.computeColumnWidths(
            naturalWidthsPx = intArrayOf(120, 140, 150, 160, 170),
            availableInnerWidthPx = 300,
            minColumnWidthPx = 48,
            softMinColumnWidthPx = 88,
            maxScrollColumnWidthPx = 260,
        )
        assertTrue(wideMulti.sum() > 300)
        assertEquals(120, wideMulti[0])

        // Syntax highlighter classifies keywords, strings, comments, numbers, and JSON keys
        val ktTokens = MarkdownCodeHighlighter.tokenize("val count = 42 // ok\n@Composable fun Test() = \"hi\"", "kotlin")
        assertTrue(ktTokens.any { it.kind == MarkdownCodeTokenKind.KEYWORD })
        assertTrue(ktTokens.any { it.kind == MarkdownCodeTokenKind.NUMBER })
        assertTrue(ktTokens.any { it.kind == MarkdownCodeTokenKind.COMMENT })
        assertTrue(ktTokens.any { it.kind == MarkdownCodeTokenKind.TYPE_OR_ANNOTATION })
        assertTrue(ktTokens.any { it.kind == MarkdownCodeTokenKind.STRING })

        val jsonTokens = MarkdownCodeHighlighter.tokenize("""{"name": "hikaria", "ok": true, "n": 3}""", "json")
        assertTrue(jsonTokens.any { it.kind == MarkdownCodeTokenKind.PROPERTY })
        assertTrue(jsonTokens.any { it.kind == MarkdownCodeTokenKind.STRING })
        assertTrue(jsonTokens.any { it.kind == MarkdownCodeTokenKind.KEYWORD })
        assertTrue(jsonTokens.any { it.kind == MarkdownCodeTokenKind.NUMBER })
    }

    @Test
    fun detectsTrueMarkdownSyntaxAndRejectsCommonChatFalsePositives() {
        val truePositives = listOf(
            "# 标题",
            "## 二级标题\n正文内容",
            "```kotlin\nval x = 1\n```",
            "~~~\nhello()\n~~~",
            "请运行 `npm test`",
            "这是 **加粗** 文字",
            "***加粗斜体***",
            "这是 ~~删除线~~ 测试",
            "这是 __下划线加粗__ 测试",
            "这是 *斜体* 文字",
            "hello _world_!",
            "查看 [文档](https://example.com)",
            "![封面](https://example.com/a.png)",
            "<https://example.com>",
            "> 这是一段引用内容",
            "- 第一项\n- 第二项",
            "1. 第一步\n2. 第二步",
            "- [ ] 待办事项",
            "- [x] 已完成",
            "| 名称 | 值 |\n| --- | --- |\n| A | 1 |",
            "$$ E = mc^2 $$",
            """行内公式 $\frac{a}{b}$""",
            """公式 \(x^2 + y^2\)""",
            "上半段\n---\n下半段",
            "<IcaAt qq=12345>@小明</IcaAt> 请看 **重点** [Face: 178]",
        )
        for (sample in truePositives) {
            assertTrue("Expected Markdown detection for: $sample", MessageMarkdownParser.hasMarkdownSyntax(sample))
        }

        val falsePositives = listOf(
            "",
            "你好呀，今天吃什么？",
            "Hello world! How are you?",
            "2026-01-01",
            "snake_case_variable",
            "foo_bar_baz",
            "__init__",
            "__main__",
            "foo__bar__baz",
            """C:\Users\demo\file.txt""",
            "v1.2.3",
            "2 * 3 * 4 = 24",
            "1920*1080*60",
            "a*b*c",
            "a * b + c * d",
            "+ 1",
            "- 5",
            "* 2",
            "1. 好的",
            "- 没什么",
            "这件衣服 \$50，那件 \$80",
            "预算 \$100 - \$200",
            "花了\$100，还剩\$50",
            "状态:\$\$未完成",
            "好的~~~",
            "~~~~",
            "~~~",
            "~~",
            "好啦~~",
            "***",
            "****",
            "---",
            "___",
            ">_<",
            ">w<",
            "> <",
            "> _ <",
            "> 3 <",
            ">>>",
            ">= 10",
            "=_= 真的吗 =_=",
            "^_^ 开心 ^_^",
            "T_T 呜呜 T_T",
            "*_*",
            "** **",
            "#日常# 今天天气真好",
            "#123",
            "###",
            "https://example.com/a_b_c/d*e*f",
            "https://example.com/_foo_bar_",
            "看看这个 https://github.com/user/repo",
            "<IcaAt qq=12345>@user_a_b</IcaAt> 你好",
            "<IcaAt qq=12345>@*star*</IcaAt> 你好",
            "[Face: 178] 哈哈 [Face: 179]",
            "[](%7B%22version%22%3A2%7D)\n普通文字",
            "```",
            "[没有链接](not a url)",
            """\*转义星号\*""",
        )
        for (sample in falsePositives) {
            assertFalse("Unexpected Markdown false positive for: $sample", MessageMarkdownParser.hasMarkdownSyntax(sample))
        }
    }

    @Test
    fun parsesQqMentionsFacesAndBareUrlsInsideMarkdownWhileKeepingCurrencyAndMathSafe() {
        val source = "<IcaAt qq=12345>@小明</IcaAt> **账单** \$50 和 \$80，尺寸 2 * 3 * 4，看 https://example.com/a_b [Face: 178]"
        val blocks = MessageMarkdownParser.parse(source)
        val line = (blocks.single() as MarkdownBlock.Paragraph).lines.single()

        assertTrue(line.any { it is MarkdownInline.Mention && it.qq == 12345L && it.display == "@小明" })
        assertTrue(line.any { it is MarkdownInline.Bold && it.children == listOf(MarkdownInline.Text("账单")) })
        assertTrue(line.any { it is MarkdownInline.Link && it.url == "https://example.com/a_b" })
        assertTrue(line.any { it is MarkdownInline.Face && it.id == 178 })
        assertTrue(line.none { it is MarkdownInline.InlineMath })
        assertTrue(line.none { it is MarkdownInline.Italic })

        val plain = MessageMarkdownParser.toPlainText(source)
        assertTrue(plain.contains("@小明"))
        assertTrue(plain.contains("\$50"))
        assertTrue(plain.contains("2 * 3 * 4"))
        assertTrue(plain.contains("https://example.com/a_b"))
    }

    @Test
    fun buildsFallbackPlainTextAndOutgoingHikariaMarkdownPayload() {
        val md = "<IcaAt qq=12345>@小明</IcaAt> 请看\n# 周报\n- **完成** [文档](https://example.com/doc) [Face: 178]\n- 运行 `npm test`"

        val fallback = MessageMarkdownParser.toFallbackPlainText(md)
        assertFalse(fallback.contains("**"))
        assertFalse(fallback.contains("# 周报"))
        assertFalse(fallback.contains("`"))
        assertTrue(fallback.contains("@小明"))
        assertTrue(fallback.contains("周报"))
        assertTrue(fallback.contains("文档 (https://example.com/doc)"))
        assertTrue(fallback.contains("[Face: 178]"))
        assertTrue(fallback.contains("npm test"))

        // Supported OICQ bridge generates both fallback plain text and private markdown source
        val outgoing = MessageMarkdownParser.buildOutgoingHikariaMarkdown(
            rawContent = md,
            supportsPrivateProtocol = true,
        )
        assertTrue(outgoing != null)
        assertEquals(fallback, outgoing!!.fallbackContent)
        assertEquals(md, outgoing.hikariaMarkdown)

        // Legacy / unsupported bridge does not strip Markdown
        assertNull(
            MessageMarkdownParser.buildOutgoingHikariaMarkdown(
                rawContent = md,
                supportsPrivateProtocol = false,
            ),
        )

        // Plain non-Markdown messages never attach private protocol payload
        assertNull(
            MessageMarkdownParser.buildOutgoingHikariaMarkdown(
                rawContent = "普通聊天消息 2026-01-01",
                supportsPrivateProtocol = true,
            ),
        )

        // Inline mid-text media offsets skip fallback rewrite to avoid shifting image orders
        assertNull(
            MessageMarkdownParser.buildOutgoingHikariaMarkdown(
                rawContent = md,
                supportsPrivateProtocol = true,
                hasInlineMidTextMedia = true,
            ),
        )

        // Message with mirai.hikaria markdown resolves effective markdown body & renderability
        val hikariaMsg = Message(
            id = "m-hikaria-1",
            roomId = -1001L,
            senderId = 10001L,
            username = "Alice",
            content = "周报\n完成",
            hikariaMarkdown = "# 周报\n**完成**",
            timestamp = "12:00",
            time = 1000L,
            isMarkdown = false,
        )
        assertTrue(MessageMarkdownParser.canRenderMessageAsMarkdown(hikariaMsg))
        assertEquals(
            "# 周报\n**完成**",
            MessageMarkdownParser.resolveEffectiveMarkdownBody(hikariaMsg, hikariaMsg.content),
        )
    }

    @Test
    fun parsesStructuredLatexFractionsRootsScriptsMatricesAccentsAndDelimiters() {
        val quadNodes = MessageMarkdownParser.parseTexNodes("""\frac{-b \pm \sqrt[3]{b^2 - 4ac}}{2a}""", displayMode = true)
        val frac = quadNodes.single() as MarkdownTexNode.Fraction
        assertTrue(frac.showBar)
        assertTrue(frac.numerator.any { it is MarkdownTexNode.Radical && it.index != null })
        assertTrue(MessageMarkdownParser.hasStructuralTexNodes(quadNodes))

        val binomNodes = MessageMarkdownParser.parseTexNodes("""\binom{n}{k}""", displayMode = true)
        val binom = binomNodes.single() as MarkdownTexNode.Fraction
        assertFalse(binom.showBar)
        assertEquals("(", binom.openDelimiter)
        assertEquals(")", binom.closeDelimiter)

        val sumNodes = MessageMarkdownParser.parseTexNodes("""\sum_{i=1}^{n} x_i^2""", displayMode = true)
        val sumScript = sumNodes.first() as MarkdownTexNode.Script
        assertTrue(sumScript.limitsStyle)
        assertEquals("∑", MessageMarkdownParser.texNodesToPlainText(sumScript.base))
        assertEquals("i=1", MessageMarkdownParser.texNodesToPlainText(sumScript.subscript!!))
        assertEquals("n", MessageMarkdownParser.texNodesToPlainText(sumScript.superscript!!))

        val matrixNodes = MessageMarkdownParser.parseTexNodes(
            """\begin{pmatrix} 1 & 0 \\ 0 & 1 \end{pmatrix}""",
            displayMode = true,
        )
        val matrix = matrixNodes.single() as MarkdownTexNode.Matrix
        assertEquals("(", matrix.openDelimiter)
        assertEquals(")", matrix.closeDelimiter)
        assertEquals(2, matrix.rows.size)
        assertEquals(2, matrix.rows[0].size)

        val casesNodes = MessageMarkdownParser.parseTexNodes(
            """f(x) = \begin{cases} x^2 & x \ge 0 \\ -x & x < 0 \end{cases}""",
            displayMode = true,
        )
        val casesMatrix = casesNodes.filterIsInstance<MarkdownTexNode.Matrix>().single()
        assertEquals("{", casesMatrix.openDelimiter)
        assertEquals(MarkdownTexMatrixAlignment.LEFT, casesMatrix.alignment)
        assertEquals(2, casesMatrix.rows.size)

        val alignedNodes = MessageMarkdownParser.parseTexNodes(
            """\begin{aligned} a &= b + c \\ d &= e \end{aligned}""",
            displayMode = true,
        )
        val aligned = alignedNodes.single() as MarkdownTexNode.Matrix
        assertEquals(MarkdownTexMatrixAlignment.ALIGNED, aligned.alignment)
        assertEquals(2, aligned.rows.size)

        val delimNodes = MessageMarkdownParser.parseTexNodes("""\left( \frac{x}{y} \right)""", displayMode = true)
        val delim = delimNodes.single() as MarkdownTexNode.Delimited
        assertEquals("(", delim.open)
        assertEquals(")", delim.close)
        assertTrue(delim.children.single() is MarkdownTexNode.Fraction)

        val accentNodes = MessageMarkdownParser.parseTexNodes("""\vec{v} + \overline{AB} + \overbrace{a+b}^{n}""")
        val accents = accentNodes.filterIsInstance<MarkdownTexNode.Accent>()
        assertEquals(3, accents.size)
        assertEquals(MarkdownTexAccent.VEC, accents[0].accent)
        assertEquals(MarkdownTexAccent.OVERLINE, accents[1].accent)
        assertEquals(MarkdownTexAccent.OVERBRACE, accents[2].accent)
        assertEquals("n", MessageMarkdownParser.texNodesToPlainText(accents[2].annotation!!))

        val mathFonts = MessageMarkdownParser.texNodesToPlainText(
            MessageMarkdownParser.parseTexNodes("""\mathbb{R} \cup \mathbb{N} \in \mathcal{L}"""),
        )
        assertTrue(mathFonts.contains("ℝ"))
        assertTrue(mathFonts.contains("ℕ"))
        assertTrue(mathFonts.contains("ℒ"))
    }

    @Test
    fun parsesGitHubAlertsDetailsFootnotesReferenceLinksHtmlInlinesHighlightAndSpoilers() {
        val source = """
            > [!TIP]
            > 使用 <kbd>Ctrl</kbd> + <kbd>K</kbd> 创建链接，支持 ==高亮==、||秘密内容||、H<sub>2</sub>O、2<sup>10</sup>、<u>下划线</u>[^1]。

            <details open>
            <summary>查看 **详细说明**</summary>

            参考 [官方文档][docs] 或联系 <dev@example.com><br/>第二行。
            </details>

            [docs]: https://docs.example.com
            [^1]: 这是脚注说明内容。
        """.trimIndent()

        assertTrue(MessageMarkdownParser.hasMarkdownSyntax(source))
        val blocks = MessageMarkdownParser.parse(source)

        val alert = blocks.filterIsInstance<MarkdownBlock.Alert>().single()
        assertEquals(MarkdownAlertKind.TIP, alert.kind)
        val alertLine = (alert.blocks.single() as MarkdownBlock.Paragraph).lines.single()
        assertTrue(alertLine.any { it is MarkdownInline.KeyboardKey && it.text == "Ctrl" })
        assertTrue(alertLine.any { it is MarkdownInline.Highlight })
        assertTrue(alertLine.any { it is MarkdownInline.Spoiler })
        assertTrue(alertLine.any { it is MarkdownInline.Subscript })
        assertTrue(alertLine.any { it is MarkdownInline.Superscript })
        assertTrue(alertLine.any { it is MarkdownInline.Underline })
        assertTrue(alertLine.any { it is MarkdownInline.FootnoteRef && it.label == "1" && it.displayIndex == 1 })

        val details = blocks.filterIsInstance<MarkdownBlock.Details>().single()
        assertTrue(details.initiallyOpen)
        assertTrue(details.summary.any { it is MarkdownInline.Bold })
        val detailsLine = (details.blocks.single() as MarkdownBlock.Paragraph).lines.single()
        assertTrue(detailsLine.any { it is MarkdownInline.Link && it.url == "https://docs.example.com" })
        assertTrue(detailsLine.any { it is MarkdownInline.Link && it.url == "mailto:dev@example.com" })
        assertTrue(detailsLine.any { it === MarkdownInline.LineBreak })

        val footnotes = blocks.filterIsInstance<MarkdownBlock.FootnoteSection>().single()
        assertEquals(1, footnotes.items.size)
        assertEquals("1", footnotes.items[0].label)
        assertEquals(1, footnotes.items[0].displayIndex)

        val fallback = MessageMarkdownParser.toFallbackPlainText(source)
        assertTrue(fallback.contains("[Tip]"))
        assertTrue(fallback.contains("[Ctrl]"))
        assertTrue(fallback.contains("高亮"))
        assertTrue(fallback.contains("秘密内容"))
        assertTrue(fallback.contains("[1] 这是脚注说明内容。"))

        // Post-processor handles all new block/inline types without crashing
        val postProcessed = MessageTextPostProcessor.processMarkdownBlocks(
            blocks,
            ChatTextDisplayOptions(panguEnabled = true, blockedWords = listOf("秘密")),
        )
        assertEquals(blocks.size, postProcessed.size)
    }

    @Test
    fun avoidsFalsePositivesForExtendedHighlightSpoilerAndUndefinedFootnotes() {
        val falsePositives = listOf(
            "x==1 && y==2",
            "a == b == c",
            "====",
            "a || b || c",
            "|||",
            "x||y||z",
            "好开心 [^_^] 今天",
            "[提示]: 明天放假",
        )
        for (sample in falsePositives) {
            assertFalse("Unexpected Markdown false positive for: $sample", MessageMarkdownParser.hasMarkdownSyntax(sample))
        }

        val truePositives = listOf(
            "这是 ==重点高亮== 内容",
            "剧透预警：||最终结局||",
            "> [!WARNING]\n> 注意风险",
            "按下 <kbd>Enter</kbd> 发送",
            "水的化学式是 H<sub>2</sub>O",
            "标题\n===",
            "<details><summary>展开</summary>\n内容\n</details>",
            "联系 <admin@example.com>",
        )
        for (sample in truePositives) {
            assertTrue("Expected Markdown detection for: $sample", MessageMarkdownParser.hasMarkdownSyntax(sample))
        }
    }

    @Test
    fun parsesMultiLineEmphasisFromUserReportAndNestedMultiLineSpans() {
        val fourLineItalic = """
            *Is there a thing which is superior to love in this world?
            A man is living with loving someone and then being loved by others.
            We are standing here as true as we were born on this earth.
            The moment of yesterday when we lived is never waste.*
        """.trimIndent()

        assertTrue(MessageMarkdownParser.hasMarkdownSyntax(fourLineItalic))
        val blocks = MessageMarkdownParser.parse(fourLineItalic)
        assertEquals(1, blocks.size)
        val para = blocks[0] as MarkdownBlock.Paragraph
        assertEquals(4, para.lines.size)
        for (lineIdx in 0..3) {
            val italic = para.lines[lineIdx].single() as MarkdownInline.Italic
            val text = (italic.children.single() as MarkdownInline.Text).text
            assertFalse("Line $lineIdx should not retain literal asterisk: $text", text.contains('*'))
        }
        assertEquals("Is there a thing which is superior to love in this world?", MessageMarkdownParser.toPlainText(fourLineItalic).lines().first())
        assertEquals("The moment of yesterday when we lived is never waste.", MessageMarkdownParser.toPlainText(fourLineItalic).lines().last())

        val outgoing = MessageMarkdownParser.buildOutgoingHikariaMarkdown(fourLineItalic, supportsPrivateProtocol = true)
        assertTrue(outgoing != null)
        assertFalse(outgoing!!.fallbackContent.contains('*'))

        // Nested multi-line bold + italic + quote + list continuation
        val nestedMultiLine = """
            **第一行加粗
            包含 *跨行斜体
            继续斜体* 结尾**

            > *引用第一行
            > 引用第二行*

            - *列表项第一行
              列表项续行*
        """.trimIndent()
        assertTrue(MessageMarkdownParser.hasMarkdownSyntax(nestedMultiLine))
        val nestedBlocks = MessageMarkdownParser.parse(nestedMultiLine)
        val boldPara = nestedBlocks[0] as MarkdownBlock.Paragraph
        assertEquals(3, boldPara.lines.size)
        assertTrue(boldPara.lines[0].single() is MarkdownInline.Bold)
        val midBold = boldPara.lines[1].single() as MarkdownInline.Bold
        assertTrue(midBold.children.any { it is MarkdownInline.Italic })
        val endBold = boldPara.lines[2].single() as MarkdownInline.Bold
        assertTrue(endBold.children.any { it is MarkdownInline.Italic })

        val quoteBlock = nestedBlocks.filterIsInstance<MarkdownBlock.BlockQuote>().single()
        val quotePara = quoteBlock.blocks.single() as MarkdownBlock.Paragraph
        assertEquals(2, quotePara.lines.size)
        assertTrue(quotePara.lines[0].single() is MarkdownInline.Italic)
        assertTrue(quotePara.lines[1].single() is MarkdownInline.Italic)

        val listBlock = nestedBlocks.filterIsInstance<MarkdownBlock.BulletList>().single()
        assertEquals(2, listBlock.items[0].lines.size)
        assertTrue(listBlock.items[0].lines[0].single() is MarkdownInline.Italic)
        assertTrue(listBlock.items[0].lines[1].single() is MarkdownInline.Italic)
    }

    @Test
    fun parsesCjkBoundariesEscapesCodeInsideEmphasisAsymmetricStarsAndUnderline() {
        // CJK boundaries without spaces for *, _, __, ++
        val cjkSource = "这是*斜体*文字，这是_下划线斜体_文字，这是__粗下划线__文字，这是++双加下划线++文字，hello*中文斜体*world"
        assertTrue(MessageMarkdownParser.hasMarkdownSyntax(cjkSource))
        val cjkLine = (MessageMarkdownParser.parse(cjkSource).single() as MarkdownBlock.Paragraph).lines.single()
        assertEquals(3, cjkLine.filterIsInstance<MarkdownInline.Italic>().size)
        assertEquals(1, cjkLine.filterIsInstance<MarkdownInline.BoldUnderline>().size)
        assertEquals(1, cjkLine.filterIsInstance<MarkdownInline.Underline>().size)

        // Escaped delimiter inside emphasis, inline code delimiter inside emphasis, Windows path preserved
        val escapedSource = """*hello \* world* 和 *foo `*` bar* 与 **C:\Users\demo\file.txt**"""
        val escapedLine = (MessageMarkdownParser.parse(escapedSource).single() as MarkdownBlock.Paragraph).lines.single()
        val italics = escapedLine.filterIsInstance<MarkdownInline.Italic>()
        assertEquals(2, italics.size)
        assertEquals(listOf(MarkdownInline.Text("hello * world")), italics[0].children)
        assertTrue(italics[1].children.any { it is MarkdownInline.Code && it.code == "*" })
        val boldPath = escapedLine.filterIsInstance<MarkdownInline.Bold>().single()
        assertEquals(listOf(MarkdownInline.Text("""C:\Users\demo\file.txt""")), boldPath.children)

        // Asymmetric nested star combinations
        val bThenI = (MessageMarkdownParser.parse("**bold *italic***").single() as MarkdownBlock.Paragraph).lines.single().single() as MarkdownInline.Bold
        assertTrue(bThenI.children.any { it is MarkdownInline.Italic })

        val iThenB = (MessageMarkdownParser.parse("*italic **bold***").single() as MarkdownBlock.Paragraph).lines.single().single() as MarkdownInline.Italic
        assertTrue(iThenB.children.any { it is MarkdownInline.Bold })

        val iWrapB = (MessageMarkdownParser.parse("*italic **bold** more*").single() as MarkdownBlock.Paragraph).lines.single().single() as MarkdownInline.Italic
        assertTrue(iWrapB.children.any { it is MarkdownInline.Bold })

        val tripleOpenBoldFirst = (MessageMarkdownParser.parse("***bold** and italic*").single() as MarkdownBlock.Paragraph).lines.single().single() as MarkdownInline.Italic
        assertTrue(tripleOpenBoldFirst.children.first() is MarkdownInline.Bold)

        val tripleOpenItalicFirst = (MessageMarkdownParser.parse("***italic* and bold**").single() as MarkdownBlock.Paragraph).lines.single().single() as MarkdownInline.Bold
        assertTrue(tripleOpenItalicFirst.children.first() is MarkdownInline.Italic)

        // False positive guards for ++, *_*, multiplication expressions, and multi-line currency
        val extraFalsePositives = listOf(
            "C++ and i++",
            "a++ + b++",
            "++++",
            "2 * 3 * 4 = 24 and 1920*1080*60 and a*b*c",
            "a*b and c*d",
            "这件衣服 \$50\n那件衣服 \$80",
            "*注：第一条\n*注：第二条",
        )
        for (sample in extraFalsePositives) {
            assertFalse("Unexpected false positive for: $sample", MessageMarkdownParser.hasMarkdownSyntax(sample))
        }
        val emoticonLine = (MessageMarkdownParser.parse("*_*").single() as MarkdownBlock.Paragraph).lines.single()
        assertEquals(listOf(MarkdownInline.Text("*_*")), emoticonLine)
    }

    @Test
    fun parsesMermaidFencedBlocksIncludingTildeAttributesAndStreamingUnclosed() {
        val backtickMermaid = """
            ```mermaid
            flowchart TD
                A[Start] --> B[End]
            ```
        """.trimIndent()
        assertTrue(MessageMarkdownParser.hasMarkdownSyntax(backtickMermaid))
        val btBlocks = MessageMarkdownParser.parse(backtickMermaid)
        val diagram = btBlocks.single() as MarkdownBlock.MermaidDiagram
        assertEquals("flowchart TD\n    A[Start] --> B[End]", diagram.code)
        assertTrue(MessageMarkdownParser.toPlainText(backtickMermaid).contains("flowchart TD"))
        assertTrue(MessageMarkdownParser.toFallbackPlainText(backtickMermaid).contains("A[Start] --> B[End]"))

        // Tilde fence + case-insensitive + trailing info string attributes
        val tildeMermaid = "~~~Mermaid title=\"Seq\"\nsequenceDiagram\n    Alice->>Bob: Hi\n~~~"
        assertTrue(MessageMarkdownParser.hasMarkdownSyntax(tildeMermaid))
        val tildeDiagram = MessageMarkdownParser.parse(tildeMermaid).single() as MarkdownBlock.MermaidDiagram
        assertEquals("sequenceDiagram\n    Alice->>Bob: Hi", tildeDiagram.code)

        // Unclosed streaming mermaid fence
        val streamingMermaid = "```mmd\ngraph LR\n    X --> Y"
        assertTrue(MessageMarkdownParser.hasMarkdownSyntax(streamingMermaid))
        val streamDiagram = MessageMarkdownParser.parse(streamingMermaid).single() as MarkdownBlock.MermaidDiagram
        assertEquals("graph LR\n    X --> Y", streamDiagram.code)

        // Post-processor preserves MermaidDiagram untouched
        val processed = MessageTextPostProcessor.processMarkdownBlocks(
            btBlocks,
            ChatTextDisplayOptions(panguEnabled = true, blockedWords = listOf("Start")),
        )
        assertEquals(btBlocks, processed)

        // Mermaid syntax highlighting helper
        assertTrue(MarkdownCodeHighlighter.isMermaidLanguage("mermaid"))
        assertTrue(MarkdownCodeHighlighter.isMermaidLanguage("MERMAID"))
        assertTrue(MarkdownCodeHighlighter.isMermaidLanguage("mmd"))
        assertFalse(MarkdownCodeHighlighter.isMermaidLanguage("kotlin"))
        val mermaidTokens = MarkdownCodeHighlighter.tokenize("%% comment\nflowchart TD\nA --> B", "mermaid")
        assertTrue(mermaidTokens.any { it.kind == MarkdownCodeTokenKind.COMMENT })
        assertTrue(mermaidTokens.any { it.kind == MarkdownCodeTokenKind.KEYWORD })
    }
}
