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
}
