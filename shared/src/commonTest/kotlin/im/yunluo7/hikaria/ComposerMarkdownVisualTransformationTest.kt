// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.protocol.MarkdownAlertKind
import im.yunluo7.hikaria.ui.components.ComposerMarkdownBlockDecoration
import im.yunluo7.hikaria.ui.components.ComposerMarkdownInlineDecoration
import im.yunluo7.hikaria.ui.components.ComposerMarkdownOutputTransformation
import im.yunluo7.hikaria.ui.components.ComposerMarkdownTransformPlan
import im.yunluo7.hikaria.ui.components.ComposerMarkdownTransformer
import im.yunluo7.hikaria.ui.components.ComposerMarkdownVisualStyle
import im.yunluo7.hikaria.ui.components.ComposerMarkdownVisualTransformation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComposerMarkdownVisualTransformationTest {

    private val defaultStyle = ComposerMarkdownVisualStyle(
        textColor = Color(0xFF1A1A1A),
        accentColor = Color(0xFF2563EB),
    )

    /**
     * Exhaustively verifies ALL mathematical invariants of [ComposerMarkdownTransformPlan],
     * [ComposerMarkdownVisualTransformation], and [ComposerMarkdownOutputTransformation]:
     * 1. Edits are strictly sorted, non-overlapping, in-bounds, and never split surrogate pairs.
     * 2. Span styles are strictly within `[0, transformed.length]` with `start < end`.
     * 3. `originalToTransformed` is defined for every offset `0..original.length`, in-bounds,
     *    monotonically non-decreasing, maps `0 -> 0` and `original.length -> transformed.length`,
     *    and clamps out-of-range inputs safely.
     * 4. `transformedToOriginal` is defined for every offset `0..transformed.length`, in-bounds,
     *    monotonically non-decreasing, maps `transformed.length -> original.length`, and clamps
     *    out-of-range inputs safely.
     * 5. Applying [ComposerMarkdownOutputTransformation] on a live [TextFieldState] produces
     *    the exact same transformed text without throwing.
     */
    private fun assertAllInvariants(source: String): ComposerMarkdownTransformPlan {
        val plan = ComposerMarkdownTransformer.buildPlan(source, defaultStyle)
        val origLen = source.length
        val transLen = plan.transformedText.length

        // 1. Edits strictly sorted, non-overlapping, in bounds, never split UTF-16 surrogate pairs
        var prevEnd = 0
        for (edit in plan.edits) {
            assertTrue(edit.originalStart in 0..origLen, "edit start out of bounds: $edit for '$source'")
            assertTrue(edit.originalEnd in edit.originalStart..origLen, "edit end out of bounds: $edit for '$source'")
            assertTrue(edit.originalStart >= prevEnd, "overlapping edits: prevEnd=$prevEnd, edit=$edit for '$source'")
            if (edit.originalStart in 1 until origLen) {
                assertFalse(
                    source[edit.originalStart - 1].isHighSurrogate() && source[edit.originalStart].isLowSurrogate(),
                    "edit start splits surrogate pair at ${edit.originalStart} in '$source'",
                )
            }
            if (edit.originalEnd in 1 until origLen) {
                assertFalse(
                    source[edit.originalEnd - 1].isHighSurrogate() && source[edit.originalEnd].isLowSurrogate(),
                    "edit end splits surrogate pair at ${edit.originalEnd} in '$source'",
                )
            }
            prevEnd = edit.originalEnd
        }

        // 2. Span styles strictly in bounds
        for (span in plan.spanStyles) {
            assertTrue(span.start in 0 until transLen, "span start out of bounds: $span (len=$transLen)")
            assertTrue(span.end in (span.start + 1)..transLen, "span end out of bounds: $span (len=$transLen)")
        }

        // 2b. Paragraph styles strictly in bounds, strictly sorted, non-overlapping, and single-line
        var prevParaEnd = -1
        for (para in plan.paragraphStyles) {
            assertTrue(para.start in 0 until transLen, "para start out of bounds: $para (len=$transLen) for '$source'")
            assertTrue(para.end in (para.start + 1)..transLen, "para end out of bounds: $para (len=$transLen) for '$source'")
            assertTrue(para.start > prevParaEnd, "overlapping/unsorted paragraph spans: prevEnd=$prevParaEnd, para=$para for '$source'")
            assertFalse(
                plan.transformedText.substring(para.start, para.end).contains('\n'),
                "paragraph style crosses newline: $para for '$source'",
            )
            prevParaEnd = para.end
        }

        // 2c. Block & inline decorations strictly in transformed bounds
        for (block in plan.blockDecorations) {
            when (block) {
                is ComposerMarkdownBlockDecoration.Alert -> {
                    assertTrue(block.startOffset in 0..transLen, "alert start out of bounds: $block")
                    assertTrue(block.endOffset in block.startOffset..transLen, "alert end out of bounds: $block")
                    assertTrue(block.headerLineOffset in 0..transLen, "alert header out of bounds: $block")
                }
                is ComposerMarkdownBlockDecoration.BlockQuote -> {
                    assertTrue(block.depth >= 1, "quote depth must be >= 1: $block")
                    assertTrue(block.startOffset in 0..transLen, "quote start out of bounds: $block")
                    assertTrue(block.endOffset in block.startOffset..transLen, "quote end out of bounds: $block")
                }
                is ComposerMarkdownBlockDecoration.Details -> {
                    assertTrue(block.startOffset in 0..transLen, "details start out of bounds: $block")
                    assertTrue(block.endOffset in block.startOffset..transLen, "details end out of bounds: $block")
                    assertTrue(block.summaryEndOffset in block.startOffset..block.endOffset, "details summaryEnd out of bounds: $block")
                }
                is ComposerMarkdownBlockDecoration.CodeBlock -> {
                    assertTrue(block.startOffset in 0..transLen, "code start out of bounds: $block")
                    assertTrue(block.endOffset in block.startOffset..transLen, "code end out of bounds: $block")
                    assertTrue(block.headerEndOffset in block.startOffset..block.endOffset, "code headerEnd out of bounds: $block")
                }
                is ComposerMarkdownBlockDecoration.DisplayMath -> {
                    assertTrue(block.startOffset in 0..transLen, "math start out of bounds: $block")
                    assertTrue(block.endOffset in block.startOffset..transLen, "math end out of bounds: $block")
                }
                is ComposerMarkdownBlockDecoration.HeadingUnderline -> {
                    assertTrue(block.lineOffset in 0..transLen, "heading underline offset out of bounds: $block")
                }
                is ComposerMarkdownBlockDecoration.HorizontalRule -> {
                    assertTrue(block.lineOffset in 0..transLen, "hr offset out of bounds: $block")
                }
                is ComposerMarkdownBlockDecoration.TaskCheckbox -> {
                    assertTrue(block.lineOffset in 0..transLen, "task checkbox offset out of bounds: $block")
                    assertTrue(block.indentLevel >= 0, "task indent negative: $block")
                }
                is ComposerMarkdownBlockDecoration.Table -> {
                    assertTrue(block.startOffset in 0..transLen, "table start out of bounds: $block")
                    assertTrue(block.endOffset in block.startOffset..transLen, "table end out of bounds: $block")
                    assertTrue(block.headerEndOffset in block.startOffset..block.endOffset, "table headerEnd out of bounds: $block")
                }
            }
        }
        for (inline in plan.inlineDecorations) {
            assertTrue(inline.start in 0 until transLen, "inline decoration start out of bounds: $inline (len=$transLen)")
            assertTrue(inline.end in (inline.start + 1)..transLen, "inline decoration end out of bounds: $inline (len=$transLen)")
        }

        // 3. VisualTransformation matches plan and OffsetMapping is monotonic + bounds-safe
        val vt = ComposerMarkdownVisualTransformation(defaultStyle)
        val transformed = vt.filter(AnnotatedString(source))
        assertEquals(plan.transformedText, transformed.text.text)

        val mapping = transformed.offsetMapping
        assertEquals(0, mapping.originalToTransformed(0), "origToTrans(0) must be 0 for '$source'")
        assertEquals(transLen, mapping.originalToTransformed(origLen), "origToTrans(end) must be transLen for '$source'")
        var lastMappedT = 0
        for (o in 0..origLen) {
            val mapped = mapping.originalToTransformed(o)
            assertTrue(mapped in 0..transLen, "origToTrans($o)=$mapped out of 0..$transLen for '$source'")
            assertTrue(mapped >= lastMappedT, "origToTrans not monotonic at $o: $mapped < $lastMappedT for '$source'")
            lastMappedT = mapped
        }
        // Out-of-bounds clamp safety
        assertEquals(0, mapping.originalToTransformed(-10))
        assertEquals(transLen, mapping.originalToTransformed(origLen + 10))

        // 4. transformedToOriginal is monotonic + bounds-safe
        var lastMappedO = 0
        for (t in 0..transLen) {
            val mapped = mapping.transformedToOriginal(t)
            assertTrue(mapped in 0..origLen, "transToOrig($t)=$mapped out of 0..$origLen for '$source'")
            assertTrue(mapped >= lastMappedO, "transToOrig not monotonic at $t: $mapped < $lastMappedO for '$source'")
            lastMappedO = mapped
        }
        assertEquals(origLen, mapping.transformedToOriginal(transLen), "transToOrig(end) must be origLen for '$source'")
        assertTrue(mapping.transformedToOriginal(-10) in 0..origLen)
        assertEquals(origLen, mapping.transformedToOriginal(transLen + 10))

        // 5. OutputTransformation on real Compose BTF2 TextFieldState matches transformed text cleanly
        val outputTx = ComposerMarkdownOutputTransformation(defaultStyle)
        val state = TextFieldState(initialText = source)
        state.edit {
            with(outputTx) { transformOutput() }
        }
        assertEquals(plan.transformedText, state.text.toString(), "OutputTransformation mismatch for '$source'")

        return plan
    }

    @Test
    fun rendersMultiLineScreenshotItalicAndHidesRawDelimiters() {
        val fourLineItalic = """
            *Is there a thing which is superior to love in this world?
            A man is living with loving someone and then being loved by others.
            We are standing here as true as we were born on this earth.
            The moment of yesterday when we lived is never waste.*
        """.trimIndent()

        val plan = assertAllInvariants(fourLineItalic)
        assertFalse(plan.transformedText.contains('*'))
        assertTrue(plan.transformedText.startsWith("Is there a thing"))
        assertTrue(plan.transformedText.endsWith("never waste."))
        assertTrue(
            plan.spanStyles.any {
                it.start == 0 &&
                    it.end == plan.transformedText.length &&
                    it.spanStyle.fontStyle == FontStyle.Italic
            },
        )
    }

    @Test
    fun hidesInlineDelimitersAndAppliesMatchingSpanStyles() {
        val boldPlan = assertAllInvariants("你好 **世界** 呀")
        assertEquals("你好 世界 呀", boldPlan.transformedText)
        assertTrue(boldPlan.spanStyles.any { it.start == 3 && it.end == 5 && it.spanStyle.fontWeight == FontWeight.Bold })

        val biPlan = assertAllInvariants("***粗斜体***")
        assertEquals("粗斜体", biPlan.transformedText)
        assertTrue(
            biPlan.spanStyles.any {
                it.start == 0 && it.end == 3 &&
                    it.spanStyle.fontWeight == FontWeight.Bold &&
                    it.spanStyle.fontStyle == FontStyle.Italic
            },
        )

        val strikePlan = assertAllInvariants("~~删除线~~")
        assertEquals("删除线", strikePlan.transformedText)
        assertTrue(strikePlan.spanStyles.any { it.spanStyle.textDecoration == TextDecoration.LineThrough })

        val underlineHtmlPlan = assertAllInvariants("<u>下划线</u> 与 ++双加下划线++")
        assertEquals("下划线 与 双加下划线", underlineHtmlPlan.transformedText)
        assertEquals(2, underlineHtmlPlan.spanStyles.count { it.spanStyle.textDecoration == TextDecoration.Underline })

        val codePlan = assertAllInvariants("运行 `gradle test` 命令")
        assertEquals("运行 gradle test 命令", codePlan.transformedText)
        assertTrue(
            codePlan.spanStyles.any {
                it.start == 3 && it.end == 14 &&
                    it.spanStyle.fontFamily == FontFamily.Monospace &&
                    it.spanStyle.background == Color.Unspecified
            },
        )
        assertTrue(codePlan.inlineDecorations.contains(ComposerMarkdownInlineDecoration.InlineCode(3, 14)))

        val kbdPlan = assertAllInvariants("按下 <kbd>Ctrl+C</kbd>")
        assertEquals("按下 Ctrl+C", kbdPlan.transformedText)
        assertTrue(kbdPlan.inlineDecorations.contains(ComposerMarkdownInlineDecoration.KeyboardKey(3, 9)))
        assertTrue(kbdPlan.spanStyles.none { it.spanStyle.background != Color.Unspecified })

        val spoilerHighlightPlan = assertAllInvariants("||剧透|| 和 ==高亮== 与 <mark>标记</mark>")
        assertEquals("剧透 和 高亮 与 标记", spoilerHighlightPlan.transformedText)
        assertTrue(spoilerHighlightPlan.spanStyles.none { it.spanStyle.background != Color.Unspecified })
        assertTrue(spoilerHighlightPlan.spanStyles.any { it.start == 0 && it.end == 2 && it.spanStyle.color == defaultStyle.spoilerTextColor })
        assertTrue(spoilerHighlightPlan.inlineDecorations.contains(ComposerMarkdownInlineDecoration.Spoiler(0, 2)))
        assertTrue(spoilerHighlightPlan.inlineDecorations.contains(ComposerMarkdownInlineDecoration.Highlight(5, 7)))
        assertTrue(spoilerHighlightPlan.inlineDecorations.contains(ComposerMarkdownInlineDecoration.Highlight(10, 12)))

        val linkPlan = assertAllInvariants("点击 [官方文档](https://example.com/docs) 查看")
        assertEquals("点击 官方文档 查看", linkPlan.transformedText)
        assertTrue(
            linkPlan.spanStyles.any {
                it.start == 3 && it.end == 7 &&
                    it.spanStyle.color == defaultStyle.accentColor &&
                    it.spanStyle.textDecoration == TextDecoration.Underline
            },
        )
    }

    @Test
    fun rendersAlertsWithContinuationLinesAndZeroFakeBarGlyphs() {
        val alertSource = "> [!CAUTION]\n> 第一行警告\n> \n> 第二行警告"
        val plan = assertAllInvariants(alertSource)
        assertEquals("Caution\n第一行警告\n\u200B\n第二行警告", plan.transformedText)
        assertFalse(plan.transformedText.contains('▎'))

        val alertDecs = plan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.Alert>()
        assertEquals(1, alertDecs.size)
        assertEquals(MarkdownAlertKind.CAUTION, alertDecs[0].kind)
        assertEquals(0, alertDecs[0].startOffset)
        assertEquals(plan.transformedText.length, alertDecs[0].endOffset)
        assertEquals(0, alertDecs[0].headerLineOffset)
        assertTrue(plan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.BlockQuote>().isEmpty())

        // Header line gets icon-aware 34.sp first-line indent; body + ZWSP empty line get 13.sp indent
        assertEquals(4, plan.paragraphStyles.size)
        assertEquals(34.sp, plan.paragraphStyles[0].paragraphStyle.textIndent?.firstLine)
        assertEquals(13.sp, plan.paragraphStyles[0].paragraphStyle.textIndent?.restLine)
        assertEquals(13.sp, plan.paragraphStyles[1].paragraphStyle.textIndent?.firstLine)
        assertEquals(13.sp, plan.paragraphStyles[2].paragraphStyle.textIndent?.firstLine)
        assertEquals(13.sp, plan.paragraphStyles[3].paragraphStyle.textIndent?.firstLine)

        // All 5 GitHub alert kinds map accurately
        val expectedKinds = listOf(
            "NOTE" to MarkdownAlertKind.NOTE,
            "TIP" to MarkdownAlertKind.TIP,
            "IMPORTANT" to MarkdownAlertKind.IMPORTANT,
            "WARNING" to MarkdownAlertKind.WARNING,
            "CAUTION" to MarkdownAlertKind.CAUTION,
        )
        for ((tag, kind) in expectedKinds) {
            val p = assertAllInvariants("> [!$tag]\n> 内容")
            assertFalse(p.transformedText.contains('▎'))
            val dec = p.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.Alert>().single()
            assertEquals(kind, dec.kind)
        }
    }

    @Test
    fun rendersHeadingsQuotesDetailsListsMermaidCodeMathTablesAndRulesCleanly() {
        val headingPlan = assertAllInvariants("# 一级标题\n## 二级标题 *斜体*")
        assertEquals("一级标题\n二级标题 斜体", headingPlan.transformedText)
        assertTrue(headingPlan.spanStyles.any { it.start == 0 && it.end == 4 && it.spanStyle.fontWeight == FontWeight.Bold })
        assertTrue(headingPlan.spanStyles.any { it.spanStyle.fontStyle == FontStyle.Italic })
        val underlines = headingPlan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.HeadingUnderline>()
        assertEquals(listOf(ComposerMarkdownBlockDecoration.HeadingUnderline(0)), underlines)

        // Multi-line italic blockquote & nested blockquote with ZWSP empty line anchor (ZERO fake `▎`)
        val quotePlan = assertAllInvariants("> *引用第一行\n> 引用第二行*")
        assertEquals("引用第一行\n引用第二行", quotePlan.transformedText)
        assertFalse(quotePlan.transformedText.contains('▎'))
        assertTrue(quotePlan.spanStyles.any { it.spanStyle.fontStyle == FontStyle.Italic })
        assertEquals(
            listOf(ComposerMarkdownBlockDecoration.BlockQuote(depth = 1, startOffset = 0, endOffset = quotePlan.transformedText.length)),
            quotePlan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.BlockQuote>(),
        )
        assertEquals(2, quotePlan.paragraphStyles.size)
        assertEquals(12.sp, quotePlan.paragraphStyles[0].paragraphStyle.textIndent?.firstLine)

        val nestedQuotePlan = assertAllInvariants("> 外层\n> > 嵌套引用\n> \n> 恢复外层")
        assertEquals("外层\n嵌套引用\n\u200B\n恢复外层", nestedQuotePlan.transformedText)
        assertFalse(nestedQuotePlan.transformedText.contains('▎'))
        val nestedQuotes = nestedQuotePlan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.BlockQuote>()
        assertTrue(nestedQuotes.any { it.depth == 1 && it.startOffset == 0 && it.endOffset == nestedQuotePlan.transformedText.length })
        assertTrue(nestedQuotes.any { it.depth == 2 && it.startOffset == 3 && it.endOffset == 7 })
        assertEquals(24.sp, nestedQuotePlan.paragraphStyles[1].paragraphStyle.textIndent?.firstLine)
        assertEquals(12.sp, nestedQuotePlan.paragraphStyles[2].paragraphStyle.textIndent?.firstLine)

        // Collapsible <details>/<summary> block
        val detailsPlan = assertAllInvariants("<details>\n<summary>点击查看</summary>\n折叠正文 **加粗**\n</details>")
        assertEquals("点击查看\n折叠正文 加粗", detailsPlan.transformedText)
        val detailsDec = detailsPlan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.Details>().single()
        assertEquals(0, detailsDec.startOffset)
        assertEquals(detailsPlan.transformedText.length, detailsDec.endOffset)
        assertEquals(4, detailsDec.summaryEndOffset)
        assertEquals(24.sp, detailsPlan.paragraphStyles[0].paragraphStyle.textIndent?.firstLine)
        assertEquals(11.sp, detailsPlan.paragraphStyles[1].paragraphStyle.textIndent?.firstLine)
        assertTrue(detailsPlan.spanStyles.any { it.spanStyle.fontWeight == FontWeight.Bold })
        assertAllInvariants("<details><summary>单行标题</summary>单行内容</details>")
        assertAllInvariants("<details>无标题内容</details>")

        // Task lists + nested bullets + ordered list
        val listPlan = assertAllInvariants("- 第一项\n  - 子项\n    - 孙项\n- [ ] 待办\n  - [x] 已完成\n1. 有序")
        assertEquals("• 第一项\n◦ 子项\n▪ 孙项\n待办\n已完成\n1. 有序", listPlan.transformedText)
        val checkboxes = listPlan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.TaskCheckbox>()
        assertEquals(2, checkboxes.size)
        assertFalse(checkboxes[0].checked)
        assertEquals(0, checkboxes[0].indentLevel)
        assertTrue(checkboxes[1].checked)
        assertEquals(1, checkboxes[1].indentLevel)
        assertEquals(22.sp, listPlan.paragraphStyles[3].paragraphStyle.textIndent?.firstLine)
        assertEquals(36.sp, listPlan.paragraphStyles[4].paragraphStyle.textIndent?.firstLine)

        // Mermaid & fenced code blocks: hidden closing fence (no literal "───") + syntax highlighting
        val mermaidPlan = assertAllInvariants("```mermaid\nflowchart TD\nA --> B\n```")
        assertEquals("Mermaid\nflowchart TD\nA --> B", mermaidPlan.transformedText)
        assertFalse(mermaidPlan.transformedText.contains("───"))
        assertTrue(mermaidPlan.spanStyles.any { it.start == 0 && it.end == 7 && it.spanStyle.color == defaultStyle.accentColor })
        val mermaidDec = mermaidPlan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.CodeBlock>().single()
        assertTrue(mermaidDec.isMermaid)
        assertEquals("mermaid", mermaidDec.language)
        assertEquals(0, mermaidDec.startOffset)
        assertEquals(7, mermaidDec.headerEndOffset)
        assertEquals(mermaidPlan.transformedText.length, mermaidDec.endOffset)
        assertTrue(mermaidDec.hasHeader)

        val codeFencePlan = assertAllInvariants("```kotlin\nval **raw** = 1\n```")
        assertEquals("kotlin\nval **raw** = 1", codeFencePlan.transformedText)
        assertFalse(codeFencePlan.transformedText.contains("───"))
        val codeDec = codeFencePlan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.CodeBlock>().single()
        assertFalse(codeDec.isMermaid)
        assertEquals("kotlin", codeDec.language)
        assertEquals(6, codeDec.headerEndOffset)
        // Syntax highlighter emits keyword (`val`) and number (`1`) spans inside body
        assertTrue(codeFencePlan.spanStyles.any { it.start == 7 && it.end == 10 && it.spanStyle.fontWeight == FontWeight.Medium })
        assertTrue(codeFencePlan.spanStyles.any { it.start == 21 && it.end == 22 })

        // Empty code fences, unlabeled code fences, and blank lines inside code blocks
        val emptyMermaid = assertAllInvariants("```mermaid\n```")
        assertEquals("Mermaid", emptyMermaid.transformedText)
        val unlabeledCode = assertAllInvariants("```\nhello\n```")
        assertEquals("代码\nhello", unlabeledCode.transformedText)
        assertAllInvariants("```kt\nval a = 1\n\nval b = 2\n```")

        // Horizontal rule -> ZWSP anchor + HorizontalRule decoration
        val hrPlan = assertAllInvariants("上半段\n---\n下半段")
        assertEquals("上半段\n\u200B\n下半段", hrPlan.transformedText)
        assertEquals(
            listOf(ComposerMarkdownBlockDecoration.HorizontalRule(4)),
            hrPlan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.HorizontalRule>(),
        )

        // Display math block
        val mathPlan = assertAllInvariants("$$\nE = mc^2\n$$")
        assertEquals("E = mc^2", mathPlan.transformedText)
        val mathDec = mathPlan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.DisplayMath>().single()
        assertEquals(0, mathDec.startOffset)
        assertEquals(8, mathDec.endOffset)
        assertEquals(11.sp, mathPlan.paragraphStyles.single().paragraphStyle.textIndent?.firstLine)

        // Pipe table
        val tablePlan = assertAllInvariants("| 名称 | 值 |\n| --- | --- |\n| **A** | `1` |")
        assertEquals("| 名称 | 值 |\n| --- | --- |\n| A | 1 |", tablePlan.transformedText)
        val tableDec = tablePlan.blockDecorations.filterIsInstance<ComposerMarkdownBlockDecoration.Table>().single()
        assertEquals(0, tableDec.startOffset)
        assertEquals(tablePlan.transformedText.length, tableDec.endOffset)
        assertEquals(10, tableDec.headerEndOffset)
        assertTrue(tablePlan.inlineDecorations.any { it is ComposerMarkdownInlineDecoration.InlineCode })
        assertEquals(8.sp, tablePlan.paragraphStyles.first().paragraphStyle.textIndent?.firstLine)
    }

    @Test
    fun keepsUnclosedEmptyEscapedEmojiAndFalsePositiveInputsSafe() {
        // Unclosed markers MUST remain visible as plain text while typing
        val unclosedCases = listOf(
            "",
            "*",
            "**",
            "***",
            "****",
            "**正在输入粗体",
            "*正在输入斜体",
            "~~未闭合删除线",
            "`未闭合代码",
            "||未闭合遮罩",
            "==未闭合高亮",
            "[链接文字](https://exam",
            "# ",
            "- ",
            "```",
            "---",
            "___",
        )
        for (sample in unclosedCases) {
            val plan = assertAllInvariants(sample)
            assertEquals(sample, plan.transformedText, "Unclosed/empty marker should stay visible verbatim: '$sample'")
        }

        // Escaped markers hide only the backslash and keep the literal symbol
        val escaped = assertAllInvariants("""\*不是斜体\* 和 \\反斜杠""")
        assertEquals("""*不是斜体* 和 \反斜杠""", escaped.transformedText)

        // Surrogate pair emoji inside and around formatting
        val emojiPlan = assertAllInvariants("🎉 **你好🚀世界** ✨ *🌈测试*")
        assertEquals("🎉 你好🚀世界 ✨ 🌈测试", emojiPlan.transformedText)

        // Common chat false positives must stay untouched
        val falsePositives = listOf(
            "snake_case_var and foo__bar__baz and __init__",
            "2 * 3 * 4 = 24 and 1920*1080*60 and a*b*c",
            "^_^ =_= T_T *_* >_< > _ <",
            "C++ and i++ and a++ + b++",
            "这件衣服 \$50，那件 \$80",
            """C:\Users\demo\file.txt""",
            "<IcaAt qq=12345>@foo_bar</IcaAt> [Face: 178]",
            "https://example.com/a_b_c/d*e*f",
        )
        for (sample in falsePositives) {
            val plan = assertAllInvariants(sample)
            assertEquals(sample, plan.transformedText, "Plain chat text must not lose characters: '$sample'")
        }
    }

    @Test
    fun passesExhaustiveStressInvariantsAcrossNestedCrlfAndIncrementalTyping() {
        val stressCorpus = listOf(
            "**bold *and italic* ~~and strike~~**",
            "***bold** and italic* / ***italic* and bold**",
            "这是*斜体*文字，这是_斜体_文字，这是__粗下划线__文字",
            "行1\r\n**跨行\r\n粗体**\r\n行4",
            "> > 嵌套引用 **加粗**\n> 普通行",
            "上半段\n---\n下半段",
            "公式 \$x^2 + y^2\$ 和 \$\$E = mc^2\$\$ 与 \\(\\alpha + \\beta\\)",
            "[**加粗链接**](https://example.com/a_(b)) ![封面](https://example.com/a.png) ![](https://example.com/empty.png)",
            "<u>**嵌套HTML**</u> <kbd>Ctrl</kbd> H<sub>2</sub>O 2<sup>10</sup>",
            "********************",
            "*a**b***c****d*****",
            "`*` *hello `*` world* `*`",
        )
        for (sample in stressCorpus) {
            assertAllInvariants(sample)
        }

        // Simulate incremental character-by-character typing and backspacing across a complex message
        val fullTyped = buildString {
            append("# 标题\n")
            append("> [!CAUTION]\n> 第一行\n> \n> 第二行\n\n")
            append("> *引用第一行\n> 引用第二行*\n\n")
            append("<details>\n<summary>展开</summary>\n正文\n</details>\n\n")
            append("- [ ] 待办\n- [x] 完成\n---\n")
            append("| A | B |\n| - | - |\n| 1 | `2` |\n\n")
            append("```kotlin\nval x = 1\n```\n")
            append("**加粗 *嵌套*** 和 [链接](https://example.com) 🎉 `code` ==高亮== ||剧透||")
        }
        for (prefixLen in 0..fullTyped.length) {
            // Avoid splitting a surrogate pair mid-codepoint in our test prefix slice
            if (prefixLen in 1 until fullTyped.length &&
                fullTyped[prefixLen - 1].isHighSurrogate() &&
                fullTyped[prefixLen].isLowSurrogate()
            ) {
                continue
            }
            assertAllInvariants(fullTyped.substring(0, prefixLen))
        }

        // Compose stability: equals / hashCode
        val out1 = ComposerMarkdownOutputTransformation(defaultStyle)
        val out2 = ComposerMarkdownOutputTransformation(defaultStyle.copy())
        assertEquals(out1, out2)
        assertEquals(out1.hashCode(), out2.hashCode())

        val vt1 = ComposerMarkdownVisualTransformation(defaultStyle)
        val vt2 = ComposerMarkdownVisualTransformation(defaultStyle.copy())
        assertEquals(vt1, vt2)
        assertEquals(vt1.hashCode(), vt2.hashCode())
    }
}
