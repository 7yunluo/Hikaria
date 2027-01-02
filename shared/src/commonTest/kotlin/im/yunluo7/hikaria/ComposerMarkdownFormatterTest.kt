// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.ComposerFormatAction
import im.yunluo7.hikaria.protocol.ComposerMarkdownFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComposerMarkdownFormatterTest {

    @Test
    fun togglesInlineFormattingAndKeepsInnerSelectionForStacking() {
        val base = "早上好世界"
        // Select "早上好" (0..3) -> Bold
        val bolded = ComposerMarkdownFormatter.applyAction(base, 0, 3, ComposerFormatAction.BOLD)
        assertEquals("**早上好**世界", bolded.text)
        assertEquals("早上好", bolded.text.substring(bolded.selectionStart, bolded.selectionEnd))
        assertTrue(ComposerMarkdownFormatter.hasFormatting(bolded.text, bolded.selectionStart, bolded.selectionEnd))

        // Stack Italic on top of Bold -> ***早上好***
        val boldItalic = ComposerMarkdownFormatter.applyAction(
            bolded.text,
            bolded.selectionStart,
            bolded.selectionEnd,
            ComposerFormatAction.ITALIC,
        )
        assertEquals("***早上好***世界", boldItalic.text)
        assertEquals("早上好", boldItalic.text.substring(boldItalic.selectionStart, boldItalic.selectionEnd))

        // Toggle Italic off -> **早上好**
        val backToBold = ComposerMarkdownFormatter.applyAction(
            boldItalic.text,
            boldItalic.selectionStart,
            boldItalic.selectionEnd,
            ComposerFormatAction.ITALIC,
        )
        assertEquals("**早上好**世界", backToBold.text)

        // Toggle Bold off -> 早上好世界
        val plain = ComposerMarkdownFormatter.applyAction(
            backToBold.text,
            backToBold.selectionStart,
            backToBold.selectionEnd,
            ComposerFormatAction.BOLD,
        )
        assertEquals(base, plain.text)
        assertFalse(ComposerMarkdownFormatter.hasFormatting(plain.text, plain.selectionStart, plain.selectionEnd))
    }

    @Test
    fun formatsUnderlineStrikethroughSpoilerHighlightMonospaceMathQuoteAndLink() {
        val u = ComposerMarkdownFormatter.applyAction("hello", 0, 5, ComposerFormatAction.UNDERLINE)
        assertEquals("<u>hello</u>", u.text)

        val s = ComposerMarkdownFormatter.applyAction("hello", 0, 5, ComposerFormatAction.STRIKETHROUGH)
        assertEquals("~~hello~~", s.text)

        val sp = ComposerMarkdownFormatter.applyAction("秘密", 0, 2, ComposerFormatAction.SPOILER)
        assertEquals("||秘密||", sp.text)

        val hl = ComposerMarkdownFormatter.applyAction("重点", 0, 2, ComposerFormatAction.HIGHLIGHT)
        assertEquals("==重点==", hl.text)

        val inlineCode = ComposerMarkdownFormatter.applyAction("val x = 1", 0, 9, ComposerFormatAction.MONOSPACE)
        assertEquals("`val x = 1`", inlineCode.text)

        val multiCode = ComposerMarkdownFormatter.applyAction("a\nb", 0, 3, ComposerFormatAction.MONOSPACE)
        assertEquals("```\na\nb\n```", multiCode.text)

        val inlineMath = ComposerMarkdownFormatter.applyAction("E=mc^2", 0, 6, ComposerFormatAction.MATH)
        assertEquals("\$E=mc^2\$", inlineMath.text)

        val blockMath = ComposerMarkdownFormatter.applyAction("a=1\nb=2", 0, 7, ComposerFormatAction.MATH)
        assertEquals("\$\$\na=1\nb=2\n\$\$", blockMath.text)

        val quoted = ComposerMarkdownFormatter.applyAction("line1\nline2", 0, 11, ComposerFormatAction.QUOTE)
        assertEquals("> line1\n> line2", quoted.text)
        val unquoted = ComposerMarkdownFormatter.applyAction(quoted.text, quoted.selectionStart, quoted.selectionEnd, ComposerFormatAction.QUOTE)
        assertEquals("line1\nline2", unquoted.text)

        val linked = ComposerMarkdownFormatter.applyAction("文档", 0, 2, ComposerFormatAction.LINK, linkUrl = "example.com/doc")
        assertEquals("[文档](https://example.com/doc)", linked.text)
        assertNull(ComposerMarkdownFormatter.normalizeLinkUrl("javascript:alert(1)"))
    }

    @Test
    fun clearsNestedAndSurroundingFormattingCleanly() {
        val wrapped = ComposerMarkdownFormatter.applyAction("早上好", 0, 3, ComposerFormatAction.BOLD)
        val clearedSurrounding = ComposerMarkdownFormatter.applyAction(
            wrapped.text,
            wrapped.selectionStart,
            wrapped.selectionEnd,
            ComposerFormatAction.CLEAR_FORMATTING,
        )
        assertEquals("早上好", clearedSurrounding.text)

        val mixed = "**加粗** <u>下划线</u> ~~删除~~ ||遮罩|| ==高亮== `code` [链接](https://example.com)"
        assertTrue(ComposerMarkdownFormatter.hasFormatting(mixed, 0, mixed.length))
        val clearedMixed = ComposerMarkdownFormatter.applyAction(mixed, 0, mixed.length, ComposerFormatAction.CLEAR_FORMATTING)
        assertEquals("加粗 下划线 删除 遮罩 高亮 code 链接", clearedMixed.text)
        assertFalse(ComposerMarkdownFormatter.hasFormatting(clearedMixed.text, 0, clearedMixed.text.length))
    }

    @Test
    fun formatsMultiLineFourLineParagraphAndParsesEveryLineAsItalic() {
        val fourLines = """
            Is there a thing which is superior to love in this world?
            A man is living with loving someone and then being loved by others.
            We are standing here as true as we were born on this earth.
            The moment of yesterday when we lived is never waste.
        """.trimIndent()

        val italic = ComposerMarkdownFormatter.applyAction(fourLines, 0, fourLines.length, ComposerFormatAction.ITALIC)
        assertEquals("*$fourLines*", italic.text)
        assertEquals(fourLines, italic.text.substring(italic.selectionStart, italic.selectionEnd))

        // Verify parser renders ALL 4 lines as Italic without literal '*'
        assertTrue(im.yunluo7.hikaria.protocol.MessageMarkdownParser.hasMarkdownSyntax(italic.text))
        val para = im.yunluo7.hikaria.protocol.MessageMarkdownParser.parse(italic.text).single() as im.yunluo7.hikaria.protocol.MarkdownBlock.Paragraph
        assertEquals(4, para.lines.size)
        para.lines.forEach { line ->
            assertTrue(line.single() is im.yunluo7.hikaria.protocol.MarkdownInline.Italic)
        }

        // Toggling off restores original text cleanly
        val unwrapped = ComposerMarkdownFormatter.applyAction(
            italic.text,
            italic.selectionStart,
            italic.selectionEnd,
            ComposerFormatAction.ITALIC,
        )
        assertEquals(fourLines, unwrapped.text)
    }

    @Test
    fun trimsOuterWhitespaceAndFormatsMultiParagraphAndBlockPrefixedSelections() {
        // Leading/trailing spaces stay outside markers so CommonMark emphasis is never broken
        val padded = ComposerMarkdownFormatter.applyAction("  hello world  ", 0, 15, ComposerFormatAction.ITALIC)
        assertEquals("  *hello world*  ", padded.text)
        assertEquals("hello world", padded.text.substring(padded.selectionStart, padded.selectionEnd))

        val blankOnly = ComposerMarkdownFormatter.applyAction("   \n  ", 0, 6, ComposerFormatAction.BOLD)
        assertEquals("   \n  ", blankOnly.text)

        // Multi-paragraph selection wraps each paragraph independently and toggles off cleanly
        val multiPara = "第一段第一行\n第一段第二行\n\n第二段正文"
        val formattedMulti = ComposerMarkdownFormatter.applyAction(multiPara, 0, multiPara.length, ComposerFormatAction.ITALIC)
        assertEquals("*第一段第一行\n第一段第二行*\n\n*第二段正文*", formattedMulti.text)

        val unformattedMulti = ComposerMarkdownFormatter.applyAction(
            formattedMulti.text,
            formattedMulti.selectionStart,
            formattedMulti.selectionEnd,
            ComposerFormatAction.ITALIC,
        )
        assertEquals(multiPara, unformattedMulti.text)

        // Partial already-formatted multi-paragraph wraps only the unwrapped paragraph
        val partial = "*第一段*\n\n第二段"
        val completed = ComposerMarkdownFormatter.applyAction(partial, 0, partial.length, ComposerFormatAction.ITALIC)
        assertEquals("*第一段*\n\n*第二段*", completed.text)

        // Block-prefixed lines format content AFTER prefixes and skip structural lines/code fences
        val mixedBlocks = """
            # 标题
            > 引用一
            > 引用二
            - 列表项
            - [ ] 待办任务
            1. 有序项
            ---
            ```kotlin
            val keep = 1
            ```
            普通正文
        """.trimIndent()
        val formattedMixed = ComposerMarkdownFormatter.applyAction(mixedBlocks, 0, mixedBlocks.length, ComposerFormatAction.BOLD)
        assertTrue(formattedMixed.text.contains("# **标题**"))
        assertTrue(formattedMixed.text.contains("> **引用一**"))
        assertTrue(formattedMixed.text.contains("> **引用二**"))
        assertTrue(formattedMixed.text.contains("- **列表项**"))
        assertTrue(formattedMixed.text.contains("- [ ] **待办任务**"))
        assertTrue(formattedMixed.text.contains("1. **有序项**"))
        assertTrue(formattedMixed.text.contains("\n---\n"))
        assertTrue(formattedMixed.text.contains("val keep = 1"))
        assertTrue(formattedMixed.text.contains("\n**普通正文**"))

        // Toggling off restores mixedBlocks identically
        val restoredMixed = ComposerMarkdownFormatter.applyAction(
            formattedMixed.text,
            formattedMixed.selectionStart,
            formattedMixed.selectionEnd,
            ComposerFormatAction.BOLD,
        )
        assertEquals(mixedBlocks, restoredMixed.text)
    }

    @Test
    fun handlesAsymmetricHiddenDelimiterSelectionsAndMultiLineClearFormatting() {
        // Asymmetric left: "**hello" followed by "**"
        val unwrapLeft = ComposerMarkdownFormatter.applyAction("**hello**", 0, 7, ComposerFormatAction.BOLD)
        assertEquals("hello", unwrapLeft.text)

        // Asymmetric right: "hello**" preceded by "**"
        val unwrapRight = ComposerMarkdownFormatter.applyAction("**hello**", 2, 9, ComposerFormatAction.BOLD)
        assertEquals("hello", unwrapRight.text)

        // Stacking Italic onto asymmetric "**hello" snaps inside "**" -> "***hello***"
        val stacked = ComposerMarkdownFormatter.applyAction("**hello**", 0, 7, ComposerFormatAction.ITALIC)
        assertEquals("***hello***", stacked.text)
        assertEquals("hello", stacked.text.substring(stacked.selectionStart, stacked.selectionEnd))

        // Multi-line clear formatting handles multi-line italic, ++underline++, headings, and fenced code
        val multiFormatted = "# 标题\n*第一行\n第二行*\n++下划线++\n```kt\nval a = 1\n```"
        assertTrue(ComposerMarkdownFormatter.hasFormatting(multiFormatted, 0, multiFormatted.length))
        val cleared = ComposerMarkdownFormatter.applyAction(multiFormatted, 0, multiFormatted.length, ComposerFormatAction.CLEAR_FORMATTING)
        assertEquals("标题\n第一行\n第二行\n下划线\nval a = 1", cleared.text)

        // Emoticon should not be flagged as blockquote formatting
        assertFalse(ComposerMarkdownFormatter.hasFormatting("> _ <", 0, 5))
    }

    @Test
    fun handlesMultiParagraphAsymmetricLiveSelectionsForToggleStackAndClear() {
        val multiItalic = "*Line 1*\n\n*Line 2*"
        // inner-outer: (1, 18) -> "Line 1*\n\n*Line 2*"
        val unwrapInnerOuter = ComposerMarkdownFormatter.applyAction(multiItalic, 1, 18, ComposerFormatAction.ITALIC)
        assertEquals("Line 1\n\nLine 2", unwrapInnerOuter.text)

        // outer-inner: (0, 17) -> "*Line 1*\n\n*Line 2"
        val unwrapOuterInner = ComposerMarkdownFormatter.applyAction(multiItalic, 0, 17, ComposerFormatAction.ITALIC)
        assertEquals("Line 1\n\nLine 2", unwrapOuterInner.text)

        // inner-inner: (1, 17) -> "Line 1*\n\n*Line 2"
        val unwrapInnerInner = ComposerMarkdownFormatter.applyAction(multiItalic, 1, 17, ComposerFormatAction.ITALIC)
        assertEquals("Line 1\n\nLine 2", unwrapInnerInner.text)

        // Stacking Bold on asymmetric inner-inner multi-paragraph italic produces clean ***...***
        val stackedMulti = ComposerMarkdownFormatter.applyAction(multiItalic, 1, 17, ComposerFormatAction.BOLD)
        assertEquals("***Line 1***\n\n***Line 2***", stackedMulti.text)

        // Clear formatting on asymmetric inner-inner multi-paragraph italic strips all markers cleanly
        val clearedMulti = ComposerMarkdownFormatter.applyAction(multiItalic, 1, 17, ComposerFormatAction.CLEAR_FORMATTING)
        assertEquals("Line 1\n\nLine 2", clearedMulti.text)

        // Asymmetric multi-paragraph bold (2-char delimiter)
        val multiBold = "**Line 1**\n\n**Line 2**"
        val unwrapBold = ComposerMarkdownFormatter.applyAction(multiBold, 2, 20, ComposerFormatAction.BOLD)
        assertEquals("Line 1\n\nLine 2", unwrapBold.text)

        // Asymmetric quoted multi-line italic: "> *Line 1*\n> *Line 2*" selected as (3, 20)
        val quotedItalic = "> *Line 1*\n> *Line 2*"
        val unwrapQuoted = ComposerMarkdownFormatter.applyAction(quotedItalic, 3, 20, ComposerFormatAction.ITALIC)
        assertEquals("> Line 1\n> Line 2", unwrapQuoted.text)

        // Asymmetric multi-paragraph HTML underline
        val multiUnderline = "<u>Line 1</u>\n\n<u>Line 2</u>"
        val unwrapUnderline = ComposerMarkdownFormatter.applyAction(multiUnderline, 3, multiUnderline.length - 4, ComposerFormatAction.UNDERLINE)
        assertEquals("Line 1\n\nLine 2", unwrapUnderline.text)
    }
}
