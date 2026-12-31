// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.MarkdownBlock
import im.yunluo7.hikaria.protocol.MarkdownCodeHighlighter
import im.yunluo7.hikaria.protocol.MarkdownCodeTokenKind
import im.yunluo7.hikaria.protocol.MarkdownInline
import im.yunluo7.hikaria.protocol.MarkdownTableAlignment
import im.yunluo7.hikaria.protocol.MarkdownTableLayoutMath
import im.yunluo7.hikaria.protocol.MarkdownTexNode
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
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
}
