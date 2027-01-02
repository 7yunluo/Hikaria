// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.ui.text.TextRange
import im.yunluo7.hikaria.ui.components.ComposerMarkdownDeletionEngine
import im.yunluo7.hikaria.ui.components.ComposerMarkdownEditingEngine
import im.yunluo7.hikaria.ui.components.ComposerMarkdownInputTransformation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComposerMarkdownInputTransformationTest {

    private fun pressBackspace(
        state: TextFieldState,
        tx: ComposerMarkdownInputTransformation = ComposerMarkdownInputTransformation(),
    ) {
        val sel = state.selection
        if (sel.collapsed) {
            if (sel.start == 0) return
            val delStart = if (sel.start >= 2 &&
                state.text[sel.start - 2].isHighSurrogate() &&
                state.text[sel.start - 1].isLowSurrogate()
            ) {
                sel.start - 2
            } else {
                sel.start - 1
            }
            state.edit {
                delete(delStart, sel.start)
                selection = TextRange(delStart)
                with(tx) { transformInput() }
            }
        } else {
            state.edit {
                delete(sel.min, sel.max)
                selection = TextRange(sel.min)
                with(tx) { transformInput() }
            }
        }
    }

    private fun pressForwardDelete(
        state: TextFieldState,
        tx: ComposerMarkdownInputTransformation = ComposerMarkdownInputTransformation(),
    ) {
        val sel = state.selection
        if (sel.collapsed) {
            if (sel.start >= state.text.length) return
            val delEnd = if (sel.start + 1 < state.text.length &&
                state.text[sel.start].isHighSurrogate() &&
                state.text[sel.start + 1].isLowSurrogate()
            ) {
                sel.start + 2
            } else {
                sel.start + 1
            }
            state.edit {
                delete(sel.start, delEnd)
                selection = TextRange(sel.start)
                with(tx) { transformInput() }
            }
        } else {
            state.edit {
                delete(sel.min, sel.max)
                selection = TextRange(sel.min)
                with(tx) { transformInput() }
            }
        }
    }

    @Test
    fun backspacingHighlightFromScreenshotRemovesWholeFormatWithoutHalfMarker() {
        val state = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(12))

        // Backspace 1: removes entire ==...== atomically, never leaves ==Markdown=
        pressBackspace(state)
        assertEquals("Markdown", state.text.toString())
        assertEquals(TextRange(8), state.selection)

        // Backspace 2: deletes normal character 'n'
        pressBackspace(state)
        assertEquals("Markdow", state.text.toString())
        assertEquals(TextRange(7), state.selection)
    }

    @Test
    fun peelsNestedFormatsOneLayerAtATimeInReverseApplicationOrder() {
        // Bold wrapping Highlight: **==Markdown==** -> ==Markdown== -> Markdown -> Markdow
        val boldHighlight = TextFieldState(initialText = "**==Markdown==**", initialSelection = TextRange(16))
        pressBackspace(boldHighlight)
        assertEquals("==Markdown==", boldHighlight.text.toString())
        assertEquals(TextRange(12), boldHighlight.selection)

        pressBackspace(boldHighlight)
        assertEquals("Markdown", boldHighlight.text.toString())
        assertEquals(TextRange(8), boldHighlight.selection)

        pressBackspace(boldHighlight)
        assertEquals("Markdow", boldHighlight.text.toString())
        assertEquals(TextRange(7), boldHighlight.selection)

        // Highlight wrapping Bold: ==**Markdown**== -> **Markdown** -> Markdown -> Markdow
        val highlightBold = TextFieldState(initialText = "==**Markdown**==", initialSelection = TextRange(16))
        pressBackspace(highlightBold)
        assertEquals("**Markdown**", highlightBold.text.toString())
        assertEquals(TextRange(12), highlightBold.selection)

        pressBackspace(highlightBold)
        assertEquals("Markdown", highlightBold.text.toString())
        assertEquals(TextRange(8), highlightBold.selection)

        pressBackspace(highlightBold)
        assertEquals("Markdow", highlightBold.text.toString())
        assertEquals(TextRange(7), highlightBold.selection)

        // Triple star ***Markdown*** -> **Markdown** -> Markdown -> Markdow
        val tripleStar = TextFieldState(initialText = "***Markdown***", initialSelection = TextRange(14))
        pressBackspace(tripleStar)
        assertEquals("**Markdown**", tripleStar.text.toString())
        assertEquals(TextRange(12), tripleStar.selection)

        pressBackspace(tripleStar)
        assertEquals("Markdown", tripleStar.text.toString())
        assertEquals(TextRange(8), tripleStar.selection)

        pressBackspace(tripleStar)
        assertEquals("Markdow", tripleStar.text.toString())
        assertEquals(TextRange(7), tripleStar.selection)

        // Triple underscore ___Markdown___ -> __Markdown__ -> Markdown -> Markdow
        val tripleUnder = TextFieldState(initialText = "___Markdown___", initialSelection = TextRange(14))
        pressBackspace(tripleUnder)
        assertEquals("__Markdown__", tripleUnder.text.toString())
        assertEquals(TextRange(12), tripleUnder.selection)

        pressBackspace(tripleUnder)
        assertEquals("Markdown", tripleUnder.text.toString())
        assertEquals(TextRange(8), tripleUnder.selection)

        pressBackspace(tripleUnder)
        assertEquals("Markdow", tripleUnder.text.toString())
        assertEquals(TextRange(7), tripleUnder.selection)

        // Asymmetric nested stars: **bold *italic*** -> bold *italic* -> bold italic -> bold itali
        val boldThenItalic = TextFieldState(initialText = "**bold *italic***", initialSelection = TextRange(17))
        pressBackspace(boldThenItalic)
        assertEquals("bold *italic*", boldThenItalic.text.toString())
        assertEquals(TextRange(13), boldThenItalic.selection)

        pressBackspace(boldThenItalic)
        assertEquals("bold italic", boldThenItalic.text.toString())
        assertEquals(TextRange(11), boldThenItalic.selection)

        pressBackspace(boldThenItalic)
        assertEquals("bold itali", boldThenItalic.text.toString())
        assertEquals(TextRange(10), boldThenItalic.selection)

        // Asymmetric nested stars: *italic **bold*** -> italic **bold** -> italic bold
        val italicThenBold = TextFieldState(initialText = "*italic **bold***", initialSelection = TextRange(17))
        pressBackspace(italicThenBold)
        assertEquals("italic **bold**", italicThenBold.text.toString())
        assertEquals(TextRange(15), italicThenBold.selection)

        pressBackspace(italicThenBold)
        assertEquals("italic bold", italicThenBold.text.toString())
        assertEquals(TextRange(11), italicThenBold.selection)
    }

    @Test
    fun removesAllInlinePairedFormatsLinksHtmlCodeMathAndEscapesAtomically() {
        val singleStepPairs = listOf(
            "**bold**" to "bold",
            "*italic*" to "italic",
            "__boldUnder__" to "boldUnder",
            "_underItalic_" to "underItalic",
            "~~strike~~" to "strike",
            "||spoiler||" to "spoiler",
            "++underline++" to "underline",
            "`inlineCode`" to "inlineCode",
            "``code ` tick``" to "code ` tick",
            "\$x^2 + 1\$" to "x^2 + 1",
            "\$\$E = mc^2\$\$" to "E = mc^2",
            """\(a + b\)""" to "a + b",
            "[官方文档](https://example.com/docs)" to "官方文档",
            "![封面](https://example.com/a.png)" to "封面",
            "<u>下划线</u>" to "下划线",
            "<kbd>Ctrl</kbd>" to "Ctrl",
            "<https://example.com>" to "https://example.com",
        )
        for ((raw, expected) in singleStepPairs) {
            val backState = TextFieldState(initialText = raw, initialSelection = TextRange(raw.length))
            pressBackspace(backState)
            assertEquals(expected, backState.text.toString(), "Backspace failed on '$raw'")
            assertEquals(TextRange(expected.length), backState.selection, "Backspace caret mismatch on '$raw'")

            val fwdState = TextFieldState(initialText = raw, initialSelection = TextRange(0))
            pressForwardDelete(fwdState)
            assertEquals(expected, fwdState.text.toString(), "Forward delete failed on '$raw'")
            assertEquals(TextRange(0), fwdState.selection, "Forward delete caret mismatch on '$raw'")
        }

        // Backspace right after opening delimiter removes whole wrapper and keeps content
        val openBackState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(2))
        pressBackspace(openBackState)
        assertEquals("Markdown", openBackState.text.toString())
        assertEquals(TextRange(0), openBackState.selection)

        // Forward delete right before closing delimiter removes whole wrapper and keeps content
        val closeFwdState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(10))
        pressForwardDelete(closeFwdState)
        assertEquals("Markdown", closeFwdState.text.toString())
        assertEquals(TextRange(8), closeFwdState.selection)

        // Escaped punctuation deletes both backslash and symbol atomically
        val escaped = TextFieldState(initialText = """hello \* world""", initialSelection = TextRange(8))
        pressBackspace(escaped)
        assertEquals("hello  world", escaped.text.toString())
        assertEquals(TextRange(6), escaped.selection)

        // Backspacing a plain '*' after escaped '\\' leaves '\\' intact
        val escapedBackslashThenStar = TextFieldState(initialText = """\\*""", initialSelection = TextRange(3))
        pressBackspace(escapedBackslashThenStar)
        assertEquals("""\\""", escapedBackslashThenStar.text.toString())
        pressBackspace(escapedBackslashThenStar)
        assertEquals("", escapedBackslashThenStar.text.toString())
    }

    @Test
    fun removesBlockPrefixesAndFencedCodeMermaidBlocksAtomically() {
        val prefixCases = listOf(
            Triple("# Title", 2, "Title"),
            Triple("### Heading", 4, "Heading"),
            Triple("> quote text", 2, "quote text"),
            Triple("> [!TIP]\n> body", 8, "\n> body"),
            Triple("- list item", 2, "list item"),
            Triple("- [ ] todo", 6, "todo"),
            Triple("- [x] done", 6, "done"),
            Triple("1. first item", 3, "first item"),
        )
        for ((raw, caretPos, expected) in prefixCases) {
            val state = TextFieldState(initialText = raw, initialSelection = TextRange(caretPos))
            pressBackspace(state)
            assertEquals(expected, state.text.toString(), "Block prefix backspace failed for '$raw'")
            assertEquals(TextRange(0), state.selection)
        }

        // Nested blockquote peels one level at a time
        val nestedQuote = TextFieldState(initialText = "> > nested", initialSelection = TextRange(4))
        pressBackspace(nestedQuote)
        assertEquals("> nested", nestedQuote.text.toString())
        assertEquals(TextRange(2), nestedQuote.selection)
        pressBackspace(nestedQuote)
        assertEquals("nested", nestedQuote.text.toString())
        assertEquals(TextRange(0), nestedQuote.selection)

        // Closed Mermaid fence: backspacing at closing fence removes both fences and preserves body
        val mermaid = "```mermaid\nflowchart TD\nA --> B\n```"
        val mermaidState = TextFieldState(initialText = mermaid, initialSelection = TextRange(mermaid.length))
        pressBackspace(mermaidState)
        assertEquals("flowchart TD\nA --> B", mermaidState.text.toString())
        assertEquals(TextRange("flowchart TD\nA --> B".length), mermaidState.selection)

        // Closed fenced code block: backspacing inside body edits body normally
        val code = "```kt\nval x = 1\n```"
        val codeInside = TextFieldState(initialText = code, initialSelection = TextRange(15)) // after '1'
        pressBackspace(codeInside)
        assertEquals("```kt\nval x = \n```", codeInside.text.toString())
        assertEquals(TextRange(14), codeInside.selection)

        // Horizontal rule deletes all 3 dashes atomically
        val hr = TextFieldState(initialText = "top\n---\nbottom", initialSelection = TextRange(7))
        pressBackspace(hr)
        assertEquals("top\n\nbottom", hr.text.toString())
        assertEquals(TextRange(4), hr.selection)
    }

    @Test
    fun preservesNormalContentBackspacingAndCollapsesNowEmptyWrappers() {
        // Plain text passes through completely untouched
        assertNull(ComposerMarkdownDeletionEngine.transformDeletion("hello world", 11, 11, 10, 11))

        // Backspacing in the middle of formatted content keeps format intact
        val mid = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(6)) // ==Mark|down==
        pressBackspace(mid)
        assertEquals("==Mardown==", mid.text.toString())
        assertEquals(TextRange(5), mid.selection)

        // Backspacing the last char inside formatted content (caret before closing ==) keeps format intact
        val innerEnd = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(10)) // ==Markdown|==
        pressBackspace(innerEnd)
        assertEquals("==Markdow==", innerEnd.text.toString())
        assertEquals(TextRange(9), innerEnd.selection)

        // Deleting the very last remaining char collapses single & nested wrappers cleanly (no empty ==== / ****)
        val singleChar = TextFieldState(initialText = "==M==", initialSelection = TextRange(3))
        pressBackspace(singleChar)
        assertEquals("", singleChar.text.toString())
        assertEquals(TextRange(0), singleChar.selection)

        val nestedSingleChar = TextFieldState(initialText = "**==M==**", initialSelection = TextRange(5))
        pressBackspace(nestedSingleChar)
        assertEquals("", nestedSingleChar.text.toString())
        assertEquals(TextRange(0), nestedSingleChar.selection)

        val emojiSingleChar = TextFieldState(initialText = "==🎉==", initialSelection = TextRange(4))
        pressBackspace(emojiSingleChar)
        assertEquals("", emojiSingleChar.text.toString())
        assertEquals(TextRange(0), emojiSingleChar.selection)

        val linkSingleChar = TextFieldState(initialText = "[a](https://example.com)", initialSelection = TextRange(2))
        pressBackspace(linkSingleChar)
        assertEquals("", linkSingleChar.text.toString())
        assertEquals(TextRange(0), linkSingleChar.selection)

        // Multi-line formatted paragraph: in-content backspace keeps italic, closing-delimiter backspace unwraps all lines
        val multiLine = "*Line 1\nLine 2\nLine 3*"
        val multiInside = TextFieldState(initialText = multiLine, initialSelection = TextRange(7)) // *Line 1|\n...
        pressBackspace(multiInside)
        assertEquals("*Line \nLine 2\nLine 3*", multiInside.text.toString())

        val multiEnd = TextFieldState(initialText = multiLine, initialSelection = TextRange(multiLine.length))
        pressBackspace(multiEnd)
        assertEquals("Line 1\nLine 2\nLine 3", multiEnd.text.toString())
    }

    @Test
    fun handlesPartialFullAndCrossBoundarySelectionDeletionsCleanly() {
        // Partial suffix selection where visual end extends over closing == (`[7, 12)`): preserves closing ==
        val suffixSel = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(7, 12))
        pressBackspace(suffixSel)
        assertEquals("==Markd==", suffixSel.text.toString())
        assertEquals(TextRange(7), suffixSel.selection)

        // Partial prefix selection where visual start extends over opening == (`[0, 5)`): preserves opening ==
        val prefixSel = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(0, 5))
        pressBackspace(prefixSel)
        assertEquals("==kdown==", prefixSel.text.toString())
        assertEquals(TextRange(2), prefixSel.selection)

        // Nested partial suffix selection (`**==Markdown==**`, raw `[9, 16)`): preserves BOTH == and **
        val nestedSuffix = TextFieldState(initialText = "**==Markdown==**", initialSelection = TextRange(9, 16))
        pressBackspace(nestedSuffix)
        assertEquals("**==Markd==**", nestedSuffix.text.toString())
        assertEquals(TextRange(9), nestedSuffix.selection)

        // Nested partial prefix selection (`**==Markdown==**`, raw `[0, 7)`): preserves BOTH ** and ==
        val nestedPrefix = TextFieldState(initialText = "**==Markdown==**", initialSelection = TextRange(0, 7))
        pressBackspace(nestedPrefix)
        assertEquals("**==kdown==**", nestedPrefix.text.toString())
        assertEquals(TextRange(4), nestedPrefix.selection)

        // Full visible content selection (inner `[2, 10)`, asymmetric `[0, 10)` / `[2, 12)`, outer `[0, 12)`) -> ""
        for ((s, e) in listOf(2 to 10, 0 to 10, 2 to 12, 0 to 12)) {
            val full = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(s, e))
            pressBackspace(full)
            assertEquals("", full.text.toString(), "Full delete ($s, $e) should clear entire span")
            assertEquals(TextRange(0), full.selection)
        }

        // Full visible content selection inside nested wrappers -> ""
        val nestedFull = TextFieldState(initialText = "**==Markdown==**", initialSelection = TextRange(4, 12))
        pressBackspace(nestedFull)
        assertEquals("", nestedFull.text.toString())

        // Cross-boundary selection preserves delimiter on surviving text
        val crossLeft = TextFieldState(initialText = "hello ==Markdown==", initialSelection = TextRange(3, 12))
        pressBackspace(crossLeft)
        assertEquals("hel==down==", crossLeft.text.toString())

        val crossRight = TextFieldState(initialText = "==Markdown== world", initialSelection = TextRange(6, 15))
        pressBackspace(crossRight)
        assertEquals("==Mark==rld", crossRight.text.toString())
    }

    @Test
    fun respectsImeCompositionAndIgnoresInsertions() {
        // Active IME composition bypasses atomic deletion completely
        var composing = true
        val imeTx = ComposerMarkdownInputTransformation(hasActiveComposition = { composing })
        val state = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(12))
        pressBackspace(state, imeTx)
        assertEquals("==Markdown=", state.text.toString())

        // Once composition finishes, atomic deletion works normally
        composing = false
        val state2 = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(12))
        pressBackspace(state2, imeTx)
        assertEquals("Markdown", state2.text.toString())

        // Normal typing / insertion never mutates text
        val typingState = TextFieldState(initialText = "==Markdown==", initialSelection = TextRange(12))
        typingState.edit {
            insert(12, "!")
            selection = TextRange(13)
            with(imeTx) { transformInput() }
        }
        assertEquals("==Markdown==!", typingState.text.toString())

        // Equality stability
        assertEquals(ComposerMarkdownInputTransformation(), ComposerMarkdownInputTransformation())
        assertEquals(ComposerMarkdownInputTransformation().hashCode(), ComposerMarkdownInputTransformation().hashCode())
    }

    @Test
    fun handlesRealBtf2WedgeExpandedBackspaceForwardDeleteAdjacentPlainTextAndLine2Prefixes() {
        // 1. BTF2 wedge-expanded collapsed Backspace at closeEnd (`==Markdown==|` -> origRange [9, 12))
        val wedgeSingle = ComposerMarkdownDeletionEngine.transformDeletion("==Markdown==", 12, 12, 9, 12)
        assertEquals("Markdown", wedgeSingle?.text)
        assertEquals(8, wedgeSingle?.selectionStart)

        // Nested BTF2 wedge-expanded Backspace (`**==Markdown==**|` -> origRange [11, 16) -> peels ** -> == -> n)
        val step1 = ComposerMarkdownDeletionEngine.transformDeletion("**==Markdown==**", 16, 16, 11, 16)
        assertEquals("==Markdown==", step1?.text)
        assertEquals(12, step1?.selectionStart)
        val step2 = ComposerMarkdownDeletionEngine.transformDeletion(step1!!.text, 12, 12, 9, 12)
        assertEquals("Markdown", step2?.text)
        assertEquals(8, step2?.selectionStart)
        assertNull(ComposerMarkdownDeletionEngine.transformDeletion(step2!!.text, 8, 8, 7, 8))

        // Triple star BTF2 wedge-expanded Backspace (`***Markdown***|` -> origRange [10, 14) -> **Markdown** -> Markdown)
        val tri1 = ComposerMarkdownDeletionEngine.transformDeletion("***Markdown***", 14, 14, 10, 14)
        assertEquals("**Markdown**", tri1?.text)
        assertEquals(12, tri1?.selectionStart)
        val tri2 = ComposerMarkdownDeletionEngine.transformDeletion(tri1!!.text, 12, 12, 9, 12)
        assertEquals("Markdown", tri2?.text)
        assertEquals(8, tri2?.selectionStart)

        // Collapsed INSIDE at contentEnd (`==Markdown|==`, caret 10) with wedge origRange [9, 12):
        // deletes only 'n' and preserves highlight!
        val insideEnd = ComposerMarkdownDeletionEngine.transformDeletion("==Markdown==", 10, 10, 9, 12)
        assertEquals("==Markdow==", insideEnd?.text)
        assertEquals(9, insideEnd?.selectionStart)

        // Collapsed INSIDE at contentEnd of 1-char span (`==M|==`, caret 3) with wedge [2, 5): collapses empty wrapper
        val insideOneChar = ComposerMarkdownDeletionEngine.transformDeletion("==M==", 3, 3, 2, 5)
        assertEquals("", insideOneChar?.text)
        assertEquals(0, insideOneChar?.selectionStart)

        // Ctrl+Backspace word delete at `==Markdown==|` (`[2, 12)`) deletes whole word + wrapper instead of just peeling
        val wordDelete = ComposerMarkdownDeletionEngine.transformDeletion("==Markdown==", 12, 12, 2, 12)
        assertEquals("", wordDelete?.text)

        // 2. BTF2 wedge-expanded collapsed Forward Delete at openStart (`|==Markdown==` -> origRange [0, 3))
        val fwdSingle = ComposerMarkdownDeletionEngine.transformDeletion("==Markdown==", 0, 0, 0, 3)
        assertEquals("Markdown", fwdSingle?.text)
        assertEquals(0, fwdSingle?.selectionStart)

        val fwdNested1 = ComposerMarkdownDeletionEngine.transformDeletion("**==Markdown==**", 0, 0, 0, 5)
        assertEquals("==Markdown==", fwdNested1?.text)
        assertEquals(0, fwdNested1?.selectionStart)
        val fwdNested2 = ComposerMarkdownDeletionEngine.transformDeletion(fwdNested1!!.text, 0, 0, 0, 3)
        assertEquals("Markdown", fwdNested2?.text)
        assertEquals(0, fwdNested2?.selectionStart)

        // Collapsed INSIDE at openEnd (`==|Markdown==`, caret 2) with Forward Delete wedge [0, 3):
        // deletes only 'M' and preserves highlight!
        val fwdInside = ComposerMarkdownDeletionEngine.transformDeletion("==Markdown==", 2, 2, 0, 3)
        assertEquals("==arkdown==", fwdInside?.text)
        assertEquals(2, fwdInside?.selectionStart)

        // 3. Adjacent plain-text deletion protection
        // `"hi |==Markdown=="` (caret 3) + Backspace wedge [2, 5) -> deletes ONLY ' ', keeps ==Markdown==
        val adjBack = ComposerMarkdownDeletionEngine.transformDeletion("hi ==Markdown==", 3, 3, 2, 5)
        assertEquals("hi==Markdown==", adjBack?.text)
        assertEquals(2, adjBack?.selectionStart)

        // `"==Markdown==| hi"` (caret 12) + Forward Delete wedge [10, 13) -> deletes ONLY ' ', keeps ==Markdown==
        val adjFwd = ComposerMarkdownDeletionEngine.transformDeletion("==Markdown== hi", 12, 12, 10, 13)
        assertEquals("==Markdown==hi", adjFwd?.text)
        assertEquals(12, adjFwd?.selectionStart)

        // `"hi ==|Markdown=="` (caret 5, inside) + Backspace wedge [2, 5) -> peels == cleanly (no broken half-marker)
        val adjInsideBack = ComposerMarkdownDeletionEngine.transformDeletion("hi ==Markdown==", 5, 5, 2, 5)
        assertEquals("hi Markdown", adjInsideBack?.text)
        assertEquals(3, adjInsideBack?.selectionStart)

        // `"==Markdown|== hi"` (caret 10, inside) + Forward Delete wedge [10, 13) -> peels == cleanly
        val adjInsideFwd = ComposerMarkdownDeletionEngine.transformDeletion("==Markdown== hi", 10, 10, 10, 13)
        assertEquals("Markdown hi", adjInsideFwd?.text)
        assertEquals(8, adjInsideFwd?.selectionStart)

        // 4. Line 2+ block prefix Backspace (`"hello\n# |Title"`, caret 8, wedge [5, 8)) -> removes ONLY "# "
        val line2Heading = ComposerMarkdownDeletionEngine.transformDeletion("hello\n# Title", 8, 8, 5, 8)
        assertEquals("hello\nTitle", line2Heading?.text)
        assertEquals(6, line2Heading?.selectionStart)

        // CRLF line 2+ block prefix Backspace (`"hello\r\n# |Title"`, caret 9, wedge [5, 9))
        val crlfHeading = ComposerMarkdownDeletionEngine.transformDeletion("hello\r\n# Title", 9, 9, 5, 9)
        assertEquals("hello\r\nTitle", crlfHeading?.text)
        assertEquals(7, crlfHeading?.selectionStart)

        // Caret BEFORE line 2 heading (`"hello\n|# Title"`, caret 6, wedge [5, 8)) -> deletes ONLY '\n'
        val beforeLine2Heading = ComposerMarkdownDeletionEngine.transformDeletion("hello\n# Title", 6, 6, 5, 8)
        assertEquals("hello# Title", beforeLine2Heading?.text)
        assertEquals(5, beforeLine2Heading?.selectionStart)

        // 5. Visual-offset-0 Backspace helper (`handleCollapsedBackspaceAtVisualStart`)
        val vis0Heading = ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart("# Title", 2)
        assertEquals("Title", vis0Heading?.text)
        assertEquals(0, vis0Heading?.selectionStart)

        val vis0Highlight = ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart("==Markdown==", 2)
        assertEquals("Markdown", vis0Highlight?.text)
        assertEquals(0, vis0Highlight?.selectionStart)

        val vis0Nested1 = ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart("**==Markdown==**", 4)
        assertEquals("**Markdown**", vis0Nested1?.text)
        assertEquals(2, vis0Nested1?.selectionStart)
        val vis0Nested2 = ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart(vis0Nested1!!.text, 2)
        assertEquals("Markdown", vis0Nested2?.text)
        assertEquals(0, vis0Nested2?.selectionStart)

        // Blockquote `> ` and task `- [ ] ` prefixes are now truly hidden -> visual offset 0 Backspace strips prefix
        val vis0Quote = ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart("> quote", 2)
        assertEquals("quote", vis0Quote?.text)
        assertEquals(0, vis0Quote?.selectionStart)

        val vis0Task = ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart("- [ ] todo", 6)
        assertEquals("todo", vis0Task?.text)
        assertEquals(0, vis0Task?.selectionStart)

        // Returns null when caret is 0 or when visual offset > 0 (e.g. inside text or after visible ordered-list number)
        assertNull(ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart("# Title", 0))
        assertNull(ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart("# Title", 3))
        assertNull(ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart("1. item", 3))
        assertNull(ComposerMarkdownDeletionEngine.handleCollapsedBackspaceAtVisualStart("plain", 2))
    }

    @Test
    fun handlesWave3BlockDeletionsAlertEmptyContinuationDetailsAndHiddenClosingFence() {
        // 1. Empty Alert / BlockQuote continuation line anchored by ZWSP (`"> [!CAUTION]\n> "` at caret 15)
        val alertEmpty = "> [!CAUTION]\n> "
        // Direct 1-char backspace `[14, 15)`
        val directEmpty = ComposerMarkdownDeletionEngine.transformDeletion(alertEmpty, 15, 15, 14, 15)
        assertEquals("> [!CAUTION]\n", directEmpty?.text)
        assertEquals(13, directEmpty?.selectionStart)
        // BTF2 ZWSP replacement deletion `[13, 15)`
        val zwspEmpty = ComposerMarkdownDeletionEngine.transformDeletion(alertEmpty, 15, 15, 13, 15)
        assertEquals("> [!CAUTION]\n", zwspEmpty?.text)
        assertEquals(13, zwspEmpty?.selectionStart)
        // BTF2 wedge across preceding newline `[12, 15)`
        val wedgeEmpty = ComposerMarkdownDeletionEngine.transformDeletion(alertEmpty, 15, 15, 12, 15)
        assertEquals("> [!CAUTION]\n", wedgeEmpty?.text)
        assertEquals(13, wedgeEmpty?.selectionStart)

        // 2. Closed Mermaid fence with hidden closing `\n``` `:
        //    - Wedge-expanded Backspace at end (`[30, 35)`, caret 35) unwraps both fences cleanly
        //    - Collapsed inside before hidden closing fence (`[30, 35)`, caret 31) deletes ONLY `'B'`
        val mermaid = "```mermaid\nflowchart TD\nA --> B\n```"
        val unwrapWedge = ComposerMarkdownDeletionEngine.transformDeletion(mermaid, 35, 35, 30, 35)
        assertEquals("flowchart TD\nA --> B", unwrapWedge?.text)
        assertEquals(20, unwrapWedge?.selectionStart)

        val insideCodeEnd = ComposerMarkdownDeletionEngine.transformDeletion(mermaid, 31, 31, 30, 35)
        assertEquals("```mermaid\nflowchart TD\nA --> \n```", insideCodeEnd?.text)
        assertEquals(30, insideCodeEnd?.selectionStart)

        // 3. Collapsible <details> block: Backspace at end (direct & wedge) peels outer <details> tags cleanly
        val details = "<details>\n<summary>Title</summary>\nBody\n</details>"
        val detailsDirect = ComposerMarkdownDeletionEngine.transformDeletion(details, details.length, details.length, details.length - 1, details.length)
        assertEquals("<summary>Title</summary>\nBody", detailsDirect?.text)
        val detailsWedge = ComposerMarkdownDeletionEngine.transformDeletion(details, details.length, details.length, 38, details.length)
        assertEquals("<summary>Title</summary>\nBody", detailsWedge?.text)
    }

    @Test
    fun detectsMarkdownPasteWithoutMutatingTextAndSkipsPlainSingleCharOrIme() {
        val detected = ArrayList<String>()
        var composing = false
        val pasteCallback: (String) -> Unit = { detected.add(it) }
        val tx = ComposerMarkdownInputTransformation(
            hasActiveComposition = { composing },
            onMarkdownPasteDetected = pasteCallback,
        )

        // Multi-char Markdown pastes trigger callback without mutating text
        val state = TextFieldState(initialText = "")
        state.edit {
            insert(0, "**加粗** 与 `code`")
            selection = TextRange(length)
            with(tx) { transformInput() }
        }
        assertEquals("**加粗** 与 `code`", state.text.toString())
        assertEquals(listOf("**加粗** 与 `code`"), detected)

        val alertPaste = TextFieldState(initialText = "")
        alertPaste.edit {
            insert(0, "> [!CAUTION]\n> 警告内容")
            selection = TextRange(length)
            with(tx) { transformInput() }
        }
        assertEquals(2, detected.size)
        assertEquals("> [!CAUTION]\n> 警告内容", detected.last())

        // Plain multi-char paste does NOT trigger callback
        val plainState = TextFieldState(initialText = "")
        plainState.edit {
            insert(0, "这是一段普通聊天文本")
            selection = TextRange(length)
            with(tx) { transformInput() }
        }
        assertEquals(2, detected.size)

        // Single-char typing never triggers callback
        val singleState = TextFieldState(initialText = "*")
        singleState.edit {
            insert(1, "*")
            selection = TextRange(2)
            with(tx) { transformInput() }
        }
        assertEquals(2, detected.size)

        // Active IME composition never triggers paste callback
        composing = true
        val imeState = TextFieldState(initialText = "")
        imeState.edit {
            insert(0, "**IME输入**")
            selection = TextRange(length)
            with(tx) { transformInput() }
        }
        assertEquals(2, detected.size)

        // Equality / hashCode accounts for paste callback
        val txSame = ComposerMarkdownInputTransformation(
            hasActiveComposition = null,
            onMarkdownPasteDetected = pasteCallback,
        )
        val txSame2 = ComposerMarkdownInputTransformation(
            hasActiveComposition = null,
            onMarkdownPasteDetected = pasteCallback,
        )
        val txOther = ComposerMarkdownInputTransformation(
            hasActiveComposition = null,
            onMarkdownPasteDetected = {},
        )
        assertEquals(txSame, txSame2)
        assertEquals(txSame.hashCode(), txSame2.hashCode())
        assertNotEquals(txSame, txOther)
    }

    @Test
    fun smartNewlineEngineContinuesAndExitsBlocksCleanly() {
        // 1. Alert header continues onto `> ` body line
        val alertCont = ComposerMarkdownEditingEngine.handleNewline("> [!CAUTION]", 12)
        assertEquals("> [!CAUTION]\n> ", alertCont?.text)
        assertEquals(15, alertCont?.selectionStart)

        // 2. Blockquote continuation, nested blockquote, mid-line split, and empty-line exit
        val quoteCont = ComposerMarkdownEditingEngine.handleNewline("> 第一行", 5)
        assertEquals("> 第一行\n> ", quoteCont?.text)
        assertEquals(8, quoteCont?.selectionStart)

        val nestedCont = ComposerMarkdownEditingEngine.handleNewline("> > 嵌套", 6)
        assertEquals("> > 嵌套\n> > ", nestedCont?.text)
        assertEquals(11, nestedCont?.selectionStart)

        val midQuoteSplit = ComposerMarkdownEditingEngine.handleNewline("> hello world", 7)
        assertEquals("> hello\n>  world", midQuoteSplit?.text)
        assertEquals(10, midQuoteSplit?.selectionStart)

        val alertExit = ComposerMarkdownEditingEngine.handleNewline("> [!CAUTION]\n> 正文\n> ", 20)
        assertEquals("> [!CAUTION]\n> 正文\n", alertExit?.text)
        assertEquals(18, alertExit?.selectionStart)

        val bareQuoteExit = ComposerMarkdownEditingEngine.handleNewline("> ", 2)
        assertEquals("", bareQuoteExit?.text)
        assertEquals(0, bareQuoteExit?.selectionStart)

        // 3. Task lists always continue unchecked (`- [ ] `) and exit cleanly on empty task prefix
        val taskFromChecked = ComposerMarkdownEditingEngine.handleNewline("- [x] 已完成", 9)
        assertEquals("- [x] 已完成\n- [ ] ", taskFromChecked?.text)
        assertEquals(16, taskFromChecked?.selectionStart)

        val taskIndented = ComposerMarkdownEditingEngine.handleNewline("  - [ ] 子任务", 11)
        assertEquals("  - [ ] 子任务\n  - [ ] ", taskIndented?.text)
        assertEquals(20, taskIndented?.selectionStart)

        val taskExit = ComposerMarkdownEditingEngine.handleNewline("- [ ] ", 6)
        assertEquals("", taskExit?.text)
        assertEquals(0, taskExit?.selectionStart)

        // 4. Unordered lists continue & exit, while skipping HRs and numeric expressions
        val ulCont = ComposerMarkdownEditingEngine.handleNewline("- 第一项", 5)
        assertEquals("- 第一项\n- ", ulCont?.text)
        assertEquals(8, ulCont?.selectionStart)

        val ulExit = ComposerMarkdownEditingEngine.handleNewline("- ", 2)
        assertEquals("", ulExit?.text)
        assertEquals(0, ulExit?.selectionStart)

        assertNull(ComposerMarkdownEditingEngine.handleNewline("---", 3))
        assertNull(ComposerMarkdownEditingEngine.handleNewline("+ 100", 5))

        // 5. Ordered lists auto-increment and exit on empty prefix
        val olCont = ComposerMarkdownEditingEngine.handleNewline("1. 第一步", 6)
        assertEquals("1. 第一步\n2. ", olCont?.text)
        assertEquals(10, olCont?.selectionStart)

        val olNineToTen = ComposerMarkdownEditingEngine.handleNewline("  9. 第九步", 8)
        assertEquals("  9. 第九步\n  10. ", olNineToTen?.text)
        assertEquals(15, olNineToTen?.selectionStart)

        val olExit = ComposerMarkdownEditingEngine.handleNewline("2. ", 3)
        assertEquals("", olExit?.text)
        assertEquals(0, olExit?.selectionStart)

        // 6. Open fenced code blocks suppress continuation; lines after closed fences resume continuation
        assertNull(ComposerMarkdownEditingEngine.handleNewline("```kt\n> keep", 12))
        assertNull(ComposerMarkdownEditingEngine.handleNewline("~~~mermaid\n- keep", 17))
        val afterClosedFence = ComposerMarkdownEditingEngine.handleNewline("```kt\ncode\n```\n> quote", 22)
        assertTrue(afterClosedFence != null)
        assertEquals("```kt\ncode\n```\n> quote\n> ", afterClosedFence.text)

        // 7. Emoticons, headings, plain text, and caret inside prefix return null
        assertNull(ComposerMarkdownEditingEngine.handleNewline(">_<", 3))
        assertNull(ComposerMarkdownEditingEngine.handleNewline(">= 10", 5))
        assertNull(ComposerMarkdownEditingEngine.handleNewline("# 标题", 4))
        assertNull(ComposerMarkdownEditingEngine.handleNewline("普通文本", 4))
        assertNull(ComposerMarkdownEditingEngine.handleNewline("> quote", 1))
        assertNull(ComposerMarkdownEditingEngine.handleNewline("", 0))
    }
}
